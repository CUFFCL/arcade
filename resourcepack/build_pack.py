"""Builds the Arcade resource pack from the files in resourcepack/.

    python resourcepack/build_pack.py                    # validate, write sounds.json, report, zip
    python resourcepack/build_pack.py --check            # validate and report only (no files written)
    python resourcepack/build_pack.py --config <sounds.yml>  # also check a server's own sounds.yml

Adding a sound needs no code: put a mono .ogg in assets/arcade/sounds/<folder>/<name>.ogg, refer to
it in sounds.yml as arcade:<folder>.<name> and run this script (see docs/RESOURCE_PACK.md).

  * every .ogg becomes the sound event <folder>.<name>; files named <name>__2.ogg, <name>__3.ogg...
    are random variants of the same event;
  * files are checked: lower-case names, a real Ogg Vorbis stream, mono (positional sounds must be
    mono), a sane length; broken files fail the build, they are never skipped silently;
  * every arcade:* key the plugin uses (built-in defaults in SoundIds.java and the bundled
    sounds.yml, plus --config) must exist (missing = build fails); files nothing refers to are
    listed as unused;
  * old event names (arcade.*, simon.*, potato.*, core.*) are kept as aliases of the new ones, so a
    sounds.yml written for an earlier pack keeps working;
  * sound-index.json (event -> length in ticks) is written for the plugin, which uses real clip
    lengths to pace Simon's voice and to show what the pack provides in /minigame qa sounds.

The zip and its SHA-1 are written to build/resourcepack/.
"""
import hashlib
import json
import math
import re
import struct
import sys
import zipfile
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parent
ASSETS = ROOT / "assets" / "arcade"
SOUNDS = ASSETS / "sounds"
REPO = ROOT.parent
OUT = REPO / "build" / "resourcepack"
PACK_FORMAT = 75  # Minecraft 1.21.11
NAME = re.compile(r"^[a-z0-9_]+$")
MAX_SECONDS = 12.0

# Folder per game (and global). Other folders are allowed but reported.
FOLDERS = ["global", "hot_potato", "blast_ball", "pulse_tiles", "hexfall", "beacon_blitz", "core_collapse",
           "meteor_panic", "simon_says", "simon_voice", "void_gaze", "rift_run", "time_bomb"]
# Simon's lines (written by the plugin's SimonVoiceLibrary): every one must be in the pack.
VOICE_LINES = ROOT / "simon-voice-lines.json"
VOICE_MIN_SECONDS, VOICE_MAX_SECONDS = 0.15, 8.0

# Earlier pack event names -> current events (kept as aliases).
LEGACY = {
    "arcade.invite": "global.invite", "arcade.countdown": "global.countdown", "arcade.go": "global.go",
    "arcade.stinger": "global.cinematic_start", "arcade.overtime": "global.overtime",
    "arcade.victory": "global.victory", "potato.explode": "hot_potato.explode", "core.charge": "core_collapse.charge",
    "simon.correct": "simon_says.correct",
}
LEGACY_PREFIX = {"simon.": "simon_says."}

SUBTITLES = {
    "global.invite": "Arcade event invitation", "global.countdown": "Countdown", "global.go": "GO!",
    "global.cinematic_start": "Intro begins", "global.overtime": "Overtime", "global.victory": "Victory fanfare",
    "global.elimination": "Player eliminated", "global.loading_done": "Everyone is ready",
    "global.return_home": "Returning home", "global.final_phase": "Final phase",
}

def load_voice_lines():
    """Simon's lines; a duplicate line name is an error (JSON would silently keep the last one)."""
    def no_duplicates(pairs):
        seen = {}
        for k, v in pairs:
            if k in seen:
                raise SystemExit(f"{VOICE_LINES.name}: line '{k}' appears twice")
            seen[k] = v
        return seen
    return json.loads(VOICE_LINES.read_text(encoding="utf-8"), object_pairs_hook=no_duplicates)["lines"]


VOICE_TEXT = load_voice_lines()


# ------------------------------------------------------------------ validation


def ogg_info(path):
    """(channels, rate, seconds) of an Ogg Vorbis file, or raises ValueError."""
    data = path.read_bytes()
    if len(data) < 64 or data[:4] != b"OggS":
        raise ValueError("not an Ogg file")
    i = data.find(b"\x01vorbis")
    if i < 0:
        raise ValueError("not Vorbis audio (Minecraft only plays Ogg Vorbis)")
    channels = data[i + 11]
    rate = struct.unpack_from("<I", data, i + 12)[0]
    # last granule position = total samples
    last = data.rfind(b"OggS")
    granule = struct.unpack_from("<q", data, last + 6)[0]
    seconds = granule / rate if rate else 0
    return channels, rate, seconds


def scan():
    """Audio files grouped into events, plus problems found."""
    events = {}
    problems = []
    notes = []
    for path in sorted(SOUNDS.rglob("*")):
        if path.is_dir():
            continue
        rel = path.relative_to(SOUNDS)
        if path.suffix != ".ogg":
            problems.append(f"{rel}: not an .ogg file (convert it: ffmpeg -i in.wav -ac 1 -c:a libvorbis out.ogg)")
            continue
        parts = rel.with_suffix("").parts
        if len(parts) != 2:
            problems.append(f"{rel}: put sounds directly in sounds/<folder>/ (one level)")
            continue
        folder, stem = parts
        base, _, variant = stem.partition("__")
        if not NAME.match(folder) or not NAME.match(base) or (variant and not variant.isdigit()):
            problems.append(f"{rel}: names may only use a-z, 0-9 and _ (variants: name__2.ogg)")
            continue
        if folder not in FOLDERS:
            notes.append(f"{rel}: folder '{folder}' is not one of the game folders")
        try:
            channels, rate, seconds = ogg_info(path)
        except (ValueError, struct.error) as ex:
            problems.append(f"{rel}: {ex}")
            continue
        if channels != 1:
            problems.append(f"{rel}: {channels} channels; use mono (stereo sounds cannot be positional)")
        if seconds <= 0.01 or seconds > MAX_SECONDS:
            problems.append(f"{rel}: length {seconds:.2f}s (allowed 0.01-{MAX_SECONDS:.0f}s)")
        if folder == "simon_voice" and not VOICE_MIN_SECONDS <= seconds <= VOICE_MAX_SECONDS:
            problems.append(f"{rel}: a voice line of {seconds:.2f}s (allowed {VOICE_MIN_SECONDS}-{VOICE_MAX_SECONDS}s)")
        event = f"{folder}.{base}"
        events.setdefault(event, []).append((rel.with_suffix("").as_posix(), seconds))
    return events, problems, notes


def referenced(extra_configs):
    """arcade:* keys the plugin refers to: built-in defaults and sounds.yml files."""
    keys = set()
    src = (REPO / "src/main/java/com/cuffcl/arcade/fx/SoundIds.java").read_text(encoding="utf-8")
    keys |= {k for k in re.findall(r'"arcade:([a-z0-9_.]+)"', src) if not k.endswith(".")}
    keys |= set(re.findall(r'\.custom\("([a-z0-9_.]+)"\)', src))
    keys |= {"simon_voice." + line for line in VOICE_TEXT}
    for cfg in [REPO / "src/main/resources/sounds.yml", *extra_configs]:
        # YAML comments hold examples, not references
        lines = Path(cfg).read_text(encoding="utf-8").splitlines()
        text = " ".join(line.split("#", 1)[0] for line in lines)
        keys |= set(re.findall(r"arcade:([a-z0-9_.]+)", text))
    return keys


def resolve(key, events):
    if key in events:
        return key
    if key in LEGACY:
        return LEGACY[key]
    for old, new in LEGACY_PREFIX.items():
        if key.startswith(old) and new + key[len(old):] in events:
            return new + key[len(old):]
    if key.startswith("simon_says.") and "simon_voice." + key[len("simon_says."):] in events:
        return "simon_voice." + key[len("simon_says."):]
    return None


# ------------------------------------------------------------------ output


def subtitle(event):
    folder, name = event.split(".", 1)
    if folder == "simon_voice" and name in VOICE_TEXT:
        return "Simon: " + VOICE_TEXT[name]
    return SUBTITLES.get(event, folder.replace("_", " ").title() + ": " + name.replace("_", " "))


def write_files(events):
    sounds_json = {}
    lang = {}
    index = {}
    for event in sorted(events):
        files = sorted(events[event])
        key = "arcade.subtitle." + event
        sounds_json[event] = {"sounds": [{"name": "arcade:" + name} for name, _ in files], "subtitle": key}
        lang[key] = subtitle(event)
        index[event] = {"ticks": max(1, math.ceil(max(s for _, s in files) * 20)), "variants": len(files)}
    aliases = dict(LEGACY)
    for event in events:
        if event.startswith("simon_says."):
            aliases["simon." + event[len("simon_says."):]] = event
    # Simon's lines used to live in simon_says/; a sounds.yml written then still names them there
    for line in VOICE_TEXT:
        aliases.setdefault("simon_says." + line, "simon_voice." + line)
    for old, new in sorted(aliases.items()):
        if new in events and old not in events:
            sounds_json[old] = {"sounds": [{"name": "arcade:" + new, "type": "event"}]}
            index[old] = dict(index[new], alias=new)
    (ASSETS / "sounds.json").write_text(json.dumps(sounds_json, indent=2) + "\n", encoding="utf-8", newline="\n")
    (ASSETS / "lang").mkdir(parents=True, exist_ok=True)
    (ASSETS / "lang" / "en_us.json").write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n",
                                                 encoding="utf-8", newline="\n")
    # the description carries a short id of the content, so it is visible which pack a client has
    content = hashlib.sha1()
    for path in sorted(p for p in ASSETS.rglob("*.ogg")):
        content.update(path.relative_to(ASSETS).as_posix().encode())
        content.update(path.read_bytes())
    content.update(json.dumps(sounds_json, sort_keys=True).encode())
    mcmeta = {"pack": {"description": "Arcade sounds and Simon's voice • " + content.hexdigest()[:8],
                       "min_format": PACK_FORMAT, "max_format": PACK_FORMAT}}
    (ROOT / "pack.mcmeta").write_text(json.dumps(mcmeta, indent=2) + "\n", encoding="utf-8", newline="\n")
    (ROOT / "sound-index.json").write_text(json.dumps({"format": 1, "events": index}, indent=2, sort_keys=True) + "\n",
                                           encoding="utf-8", newline="\n")
    if not (ROOT / "pack.png").exists():
        write_icon(ROOT / "pack.png")
    return sounds_json


def write_icon(path, size=64):
    """A small orange-to-purple gradient icon with a light ring, written as a plain PNG."""
    rows = []
    for y in range(size):
        row = bytearray([0])
        for x in range(size):
            k = (x + y) / (2 * size - 2)
            r, g, b = int(255 * (1 - k) + 120 * k), int(150 * (1 - k) + 40 * k), int(30 * (1 - k) + 200 * k)
            if 18 <= math.hypot(x - size / 2 + 0.5, y - size / 2 + 0.5) <= 23:
                r, g, b = 255, 236, 180
            row += bytes((r, g, b, 255))
        rows.append(bytes(row))

    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xFFFFFFFF)
    png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", size, size, 8, 6, 0, 0, 0))
    png += chunk(b"IDAT", zlib.compress(b"".join(rows), 9)) + chunk(b"IEND", b"")
    path.write_bytes(png)


NEWLINE = chr(10)


def build_zip():
    OUT.mkdir(parents=True, exist_ok=True)
    target = OUT / "Arcade-ResourcePack.zip"
    members = [ROOT / "pack.mcmeta", ROOT / "pack.png"] + sorted(p for p in ASSETS.rglob("*") if p.is_file())
    with zipfile.ZipFile(target, "w", zipfile.ZIP_DEFLATED) as z:
        for path in members:
            info = zipfile.ZipInfo(path.relative_to(ROOT).as_posix(), date_time=(2026, 1, 1, 0, 0, 0))
            info.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(info, path.read_bytes())
    return target, hashlib.sha1(target.read_bytes()).hexdigest()


def main(argv):
    check_only = "--check" in argv
    configs = [argv[i + 1] for i, a in enumerate(argv) if a == "--config" and i + 1 < len(argv)]
    events, problems, notes = scan()
    refs = referenced(configs)
    missing = sorted(k for k in refs if resolve(k, events) is None)
    used = {resolve(k, events) for k in refs} - {None}
    unused = sorted(set(events) - used)
    files = sum(len(v) for v in events.values())
    print("Arcade Resource Pack Build\n")
    print(f"Custom sounds: {len(events)} events ({files} files)")
    print(f"Referenced:    {len(used)}")
    print(f"Unused:        {len(unused)}")
    print(f"Missing:       {len(missing)}")
    print(f"Invalid:       {len(problems)}")
    for line in notes:
        print("  note:    " + line)
    for event in unused:
        print("  unused:  arcade:" + event)
    for key in missing:
        print("  MISSING: arcade:" + key + " (referenced but no file in sounds/" + key.replace(".", "/", 1) + ".ogg)")
    for line in problems:
        print("  INVALID: " + line)
    if missing or problems:
        print("\nBUILD FAILED")
        return 1
    if check_only:
        print("\nCHECK OK")
        return 0
    write_files(events)
    target, sha1 = build_zip()
    # the plugin bundles this, so /minigame version can say whether the server's configured pack is this one
    content_id = json.loads((ROOT / "pack.mcmeta").read_text(encoding="utf-8"))["pack"]["description"].rsplit(" ", 1)[-1]
    (ROOT / "pack-id.json").write_text(json.dumps({"content": content_id, "zip_sha1": sha1}, indent=2) + NEWLINE,
                                       encoding="utf-8", newline=NEWLINE)
    shown = target.relative_to(REPO) if target.is_relative_to(REPO) else target
    print(f"\n{shown} ({target.stat().st_size // 1024} KiB)\nsha1 {sha1}")
    print("\nBUILD SUCCESS")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
