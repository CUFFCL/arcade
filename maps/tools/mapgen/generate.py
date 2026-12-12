"""Builds every Arcade map: schematic, setup data, README and previews.

    python maps/tools/mapgen/generate.py            # all maps
    python maps/tools/mapgen/generate.py hexfall     # one map (folder name)
"""
import importlib
import math
import sys
from pathlib import Path

import numpy as np

import render
import rules
import schem

HERE = Path(__file__).resolve().parent
MAPS_DIR = HERE.parents[1]
sys.path.insert(0, str(HERE))

MAPS = ["hot_potato", "blastball", "pulse_tiles", "hexfall", "beacon_blitz", "core_collapse", "meteor_panic",
        "simon_says", "void_gaze", "rift_run", "time_bomb"]

# Limits enforced by the plugin's setup wizard and validator.
MAX_SIZE = (256, 128, 256)
MIN_SIZE = (5, 3, 5)
SPECTATOR_MARGIN = 48

# Flat arenas must keep a clear cylinder above the floor: (radius, height above the floor).
CLEAR = {"hot_potato": (11, 8), "blastball": (15, 8), "pulse_tiles": (12, 8), "core_collapse": (18, 8),
         "meteor_panic": (15, 8), "simon_says": (13, 7), "rift_run": (15, 7)}


def yaw_towards(frm, to):
    dx, dz = to[0] - frm[0], to[2] - frm[2]
    return round(math.degrees(math.atan2(-dx, dz)), 1)


def fmt_point(p):
    yaw = p[3] if len(p) > 3 else 0.0
    pitch = p[4] if len(p) > 4 else 0.0
    return f"[{p[0]}, {p[1]}, {p[2]}, {yaw}, {pitch}]"


def setup_yaml(info, setup, file_name, size):
    b = setup["bounds"]
    lines = [
        f"# {info['name']} - setup data for Arcade ({setup['game']})",
        "# Coordinates are block coordinates relative to the paste origin: the arena centre at feet height,",
        "# i.e. where you stand when you run //paste. Points are [x, y, z, yaw, pitch] (stand on that block),",
        "# regions are [x1, y1, z1, x2, y2, z2] (inclusive). To get an arenas.yml entry for a pasted copy:",
        f"#   python maps/tools/place.py {setup['folder']} <world> <x> <y> <z>   (the block you pasted at)",
        f"arena-id: {setup['id']}",
        f"game: {setup['game']}",
        f"schematic: {file_name}",
        f"size: [{size['width']}, {size['height']}, {size['length']}]   # width (x), height (y), length (z)",
        "origin: [0, 0, 0]",
        f"center: {fmt_point((0, 0, 0))}",
        f"bounds: [{b[0]}, {b[1]}, {b[2]}, {b[3]}, {b[4]}, {b[5]}]",
        f"spectator: {fmt_point(setup['spectator'])}",
    ]
    if setup.get("points"):
        lines.append("points:")
        for key, pts in setup["points"].items():
            lines.append(f"  {key}:")
            lines += [f"    - {fmt_point(p)}" for p in pts]
    if setup.get("regions"):
        lines.append("regions:")
        for key, regs in setup["regions"].items():
            lines.append(f"  {key}:")
            lines += [f"    - [{', '.join(str(v) for v in r)}]" for r in regs]
    if setup.get("options"):
        lines.append("options:")
        lines += [f"  {k}: {v}" for k, v in setup["options"].items()]
    lines.append("# Wizard: /minigame setup create " + setup["game"] + " " + setup["id"]
                 + " - then follow the steps using the points above.")
    return "\n".join(lines) + "\n"


def readme(info, setup, file_name, size):
    b = setup["bounds"]
    out = [f"# {info['name']}", "", f"*{info['tagline']}*", "",
           f"![Cut-away view](preview.png) ![Exterior](exterior.png)", "",
           "| | |", "|---|---|",
           f"| Game | {info['game_name']} (`{setup['game']}`) |",
           f"| Theme | {info['theme']} |",
           f"| Schematic | `{file_name}` |",
           f"| Size | {size['width']} × {size['height']} × {size['length']} (x × y × z) |",
           f"| Playable region | {b[3] - b[0] + 1} × {b[4] - b[1] + 1} × {b[5] - b[2] + 1} |",
           f"| Players | {info['players']} |",
           f"| Enclosure | {info['enclosure']} |",
           "", "## The arena", ""]
    out += [info["description"], "", "## Gameplay notes", ""]
    out += [f"- {n}" for n in info["notes"]]
    out += ["", "## Setup", "", f"![Plan](plan.png)", "",
            "The plan shows the playable region (white frame), the centre (cross), the spectator spawn "
            "(cyan diamond) and the game data. All coordinates in [`setup.yml`](setup.yml) are relative to the "
            "paste origin (the arena centre at feet height).", ""]
    out += [f"- {s}" for s in info["setup_notes"]]
    out += ["", "## Paste and register", "",
            "1. Stand where the arena centre should be (in a void world such as `arcade`), then:",
            f"   `//schem load {file_name}` (with the `.schem` extension) and `//paste` (WorldEdit 7.2+ or FAWE; copy the file to "
            "`plugins/WorldEdit/schematics/` or `plugins/FastAsyncWorldEdit/schematics/`).",
            f"2. `python maps/tools/place.py {setup['folder']} <world> <x> <y> <z>` with the block you stood on when "
            "pasting (your feet position) prints the `arenas.yml` entry; add it while the server is stopped. Or walk "
            "through `/minigame setup create` with the coordinates from `setup.yml`.",
            f"3. `/minigame setup validate {setup['id']}`.", ""]
    return "\n".join(out)


def check(volume, setup):
    """Static gameplay checks: returns a list of problems (empty when the map is fine)."""
    problems = []
    b = setup["bounds"]
    size = (b[3] - b[0] + 1, b[4] - b[1] + 1, b[5] - b[2] + 1)
    if any(s > m for s, m in zip(size, MAX_SIZE)) or any(s < m for s, m in zip(size, MIN_SIZE)):
        problems.append(f"bounds size {size}")
    if not (b[0] >= -volume.rx and b[3] <= volume.rx and b[2] >= -volume.rz and b[5] <= volume.rz
            and b[1] >= -volume.y_down and b[4] <= volume.y_up):
        problems.append("bounds exceed the schematic")

    def standable(p, what):
        x, y, z = p[0], p[1], p[2]
        if volume.is_air(x, y - 1, z):
            problems.append(f"{what} {p[:3]}: no block underneath")
        for dy in (0, 1):
            if not volume.is_air(x, y + dy, z):
                problems.append(f"{what} {p[:3]}: {volume.get(x, y + dy, z)} in the way")

    def inside(p):
        return b[0] <= p[0] <= b[3] and b[1] <= p[1] <= b[4] and b[2] <= p[2] <= b[5]

    standable((0, 0, 0), "centre")
    if not inside((0, 0, 0)):
        problems.append("centre outside bounds")
    sp = setup["spectator"]
    if volume.is_air(sp[0], sp[1] - 1, sp[2]) and not (setup.get("flying_spectator")):
        problems.append(f"spectator {sp[:3]}: no block underneath (set flying_spectator for a hover point)")
    for dy in (0, 1):
        if not volume.is_air(sp[0], sp[1] + dy, sp[2]):
            problems.append(f"spectator {sp[:3]}: {volume.get(sp[0], sp[1] + dy, sp[2])} in the way")
    dx = max(b[0] - sp[0], 0, sp[0] - b[3])
    dy = max(b[1] - sp[1], 0, sp[1] - b[4])
    dz = max(b[2] - sp[2], 0, sp[2] - b[5])
    if math.sqrt(dx * dx + dy * dy + dz * dz) > SPECTATOR_MARGIN:
        problems.append("spectator too far from the region")
    for key, pts in setup.get("points", {}).items():
        for p in pts:
            if not inside(p):
                problems.append(f"{key} {p[:3]} outside bounds")
            if key not in ("eye", "simon"):
                standable(p, key)
    for key, regs in setup.get("regions", {}).items():
        for r in regs:
            if not (inside(r[:3]) and inside(r[3:])):
                problems.append(f"{key} {r} outside bounds")
            for x in range(r[0], r[3] + 1):
                for y in range(r[1], r[4] + 1):
                    for z in range(r[2], r[5] + 1):
                        block = volume.get(x, y, z)
                        if key.startswith("tile_"):
                            color = key[len("tile_"):]
                            dye = {"green": "lime", "purple": "magenta", "cyan": "light_blue"}.get(color, color)  # the plugin's GREEN is lime concrete
                            if not block.startswith("minecraft:" + dye + "_"):
                                problems.append(f"{key} {r}: {block} at {x},{y},{z}")
                                break
                        elif key == "layers" and (volume.is_air(x, y, z) or "red_terracotta" in block):
                            problems.append(f"layer {r}: {block} at {x},{y},{z}")
                            break
    unsupported = []
    for idx, name in enumerate(volume.palette):
        if rules.parse(name)[0] in rules.UNSTABLE or any(k in name for k in ("lantern", "candle", "carpet", "amethyst",
                                                                          "lightning", "dripstone", "pressure", "button")):
            for pos in np.argwhere(volume.blocks == idx):
                x, y, z = int(pos[0]) - volume.rx, int(pos[1]) - volume.y_down, int(pos[2]) - volume.rz
                for why in rules.problems(volume.get, x, y, z):
                    unsupported.append((x, y, z, why))
    if unsupported:
        kinds = sorted({u[3] for u in unsupported})
        problems.append(f"{len(unsupported)} unstable or unsupported blocks ({'; '.join(kinds)}), e.g. {unsupported[:3]}")
    if setup["folder"] in CLEAR:
        r, h = CLEAR[setup["folder"]]
        bad = []
        for x in range(-int(r) - 1, int(r) + 2):
            for z in range(-int(r) - 1, int(r) + 2):
                if math.hypot(x, z) <= r:
                    for y in range(0, h + 1):
                        if not volume.is_air(x, y, z):
                            bad.append((x, y, z, volume.get(x, y, z)))
        if bad:
            problems.append(f"{len(bad)} obstructing blocks in the clear play volume (r={r}, h={h}), e.g. {bad[:3]}")
    for extra in setup.get("checks", []):
        problems += extra(volume)
    return problems


ROWS = {}


def build(folder):
    module = importlib.import_module("maps." + folder)
    volume, setup, info = module.build()
    setup["folder"] = folder
    out_dir = MAPS_DIR / folder
    out_dir.mkdir(parents=True, exist_ok=True)
    file_name = f"{setup['id']}.schem"
    sp = setup["spectator"]
    if len(sp) == 3:
        setup["spectator"] = (sp[0], sp[1], sp[2], yaw_towards(sp, (0, 0, 0)), 25.0)
    problems = check(volume, setup)
    size = schem.write(volume, out_dir / file_name, info["name"])
    (out_dir / "setup.yml").write_text(setup_yaml(info, setup, file_name, size), encoding="utf-8", newline="\n")
    (out_dir / "README.md").write_text(readme(info, setup, file_name, size), encoding="utf-8", newline="\n")
    render.isometric(volume, out_dir / "preview.png", cut=info.get("cutaway", True), scale=info.get("iso_scale", 4),
                     roof=info.get("roof"))
    render.isometric(volume, out_dir / "exterior.png", cut=False, scale=info.get("iso_scale", 4))
    render.plan(volume, out_dir / "plan.png", setup, view_top=info.get("plan_top", 3))
    ROWS[folder] = (info, setup, file_name, size)
    print(f"{folder:14s} {size['width']}x{size['height']}x{size['length']} blocks={volume.count():6d} "
          f"palette={size['palette']:3d} -> {file_name}" + (f"  PROBLEMS: {problems}" if problems else "  ok"))
    return problems


INDEX_HEAD = """# Arcade maps

Eleven arenas, one per game, built block by block by a generator (`maps/tools/mapgen`) and exported as
Sponge schematics (`.schem`, version 2, Minecraft 1.21.11) for WorldEdit 7.2+ / FastAsyncWorldEdit.

| # | Map | Game | Theme | Size (x × y × z) | Schematic |
|---|---|---|---|---|---|
"""

INDEX_TAIL = """
Each folder holds `<id>.schem`, `README.md` (concept and gameplay notes), `setup.yml` (every coordinate
Arcade needs) and previews (`preview.png` cut-away, `exterior.png`, `plan.png` gameplay plan).

## Paste and register a map

1. Stand where the arena centre should be (feet height) in the arena world - a void world is best - and run
   `//schem load <id>.schem` (with the extension) then `//paste` (copy the `.schem` into `plugins/WorldEdit/schematics/` or
   `plugins/FastAsyncWorldEdit/schematics/` first). Do **not** use `-o`: the schematic's own origin is the arena centre.
2. Register the arena. Either walk through `/minigame setup create <game> <id>` using the coordinates in the
   map's `setup.yml`, or, with the server **stopped**, generate the `arenas.yml` entry from the block you
   pasted on:

   ```
   python maps/tools/place.py <folder> <world> <x> <y> <z> [--write plugins/Arcade/arenas.yml]
   ```

   `(x, y, z)` is the block you stood on (the arena centre at feet height; the floor is at `y - 1`). Without
   `--write` it only prints the entry.
3. `/minigame setup validate <id>`, then `/minigame setup test <id>`.

Several copies of one map are fine: paste each in its own place and register each under its own id.

## Tools

| Command | What it does |
|---|---|
| `python maps/tools/mapgen/generate.py [folder]` | Rebuilds the maps, schematics, setup files, READMEs and previews. The output is byte-identical for the same source. Needs Python 3 with `numpy` and `Pillow`. |
| `python maps/tools/validate.py` | Reads the `.schem` files back from disk (no generator state) and checks the format, block-state syntax and every promise in `setup.yml`. |
| `python maps/tools/place.py ...` | Prints / appends the `arenas.yml` entry for a pasted map. |

## Design rules every map follows

- **Gameplay before decoration.** Playable floors are flat and unobstructed; decoration is flush with the floor,
  outside the playable region or above head height. The generator checks a clear play volume for the flat arenas.
- **Readable against the game's own colours.** Floors are dark or neutral so the colours the games draw
  (red markers, coloured rifts, glowing players) stand out.
- **Stable under block updates.** A paste is block-updated (WorldEdit does it, and so does the first neighbouring
  change), so the generator refuses blocks that would pop off or change by themselves: unsupported lanterns,
  candles, crystals and rods, lit redstone lamps, budding amethyst and unwaxed copper. It also writes fence,
  pane and wall shapes exactly as the server computes them. Both `mapgen` and `validate.py` run these rules.
- **No block entities, no redstone.** The only fluid is the lava of Hot Potato's four furnace niches, sealed
  behind nether brick and iron bars outside the curb (it flows inside its niche only); light comes from sea
  lanterns, shroomlights, froglights and lanterns. A map is 2-30k blocks of plain blocks and loads instantly.
- **Symmetric where fairness needs it** (Void Gaze exposure is balanced across quadrants and checked).

## Limitations

- Previews are my own isometric renders (block colours are approximations); they are not Minecraft screenshots.
- Not yet looked at by a person in a real client: lighting, mood and how the maps feel in first person need a human eye.
- Verified with WorldEdit 7.4.2 on Paper 1.21.11: `//schem load` and `//paste` of every map equals the reference
  paste block for block (the only difference is Hot Potato's lava, which falls inside its sealed niches once
  block-updated). FAWE uses the same reader but was not run.
- **WorldEdit 7.4.x needs the file extension**: `//schem load hot_potato_01.schem`, not `hot_potato_01`.
- Block states are written for 1.21.11; older versions will refuse some blocks (copper grates, chains, ...).
"""


def write_index():
    rows = []
    for i, folder in enumerate(MAPS, 1):
        if folder not in ROWS:
            continue
        info, setup, file_name, size = ROWS[folder]
        rows.append(f"| {i} | [{info['name']}]({folder}/README.md) | {info['game_name']} | {info['theme'].split(':')[0]} | "
                    f"{size['width']} × {size['height']} × {size['length']} | [`{file_name}`]({folder}/{file_name}) |")
    text = INDEX_HEAD + "\n".join(rows) + "\n" + INDEX_TAIL
    (MAPS_DIR / "README.md").write_text(text, encoding="utf-8", newline="\n")


def main(names):
    failed = {}
    for folder in names or MAPS:
        problems = build(folder)
        if problems:
            failed[folder] = problems
    if not names:
        write_index()
    if render.MISSING:
        print("no preview colour for:", sorted(render.MISSING))
    if failed:
        sys.exit(f"{len(failed)} map(s) with problems: {sorted(failed)}")


if __name__ == "__main__":
    main(sys.argv[1:])
