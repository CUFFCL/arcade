"""Prints (or appends) the arenas.yml entry for a map pasted at a position.

    python maps/tools/place.py <map folder> <world> <x> <y> <z> [--write plugins/Arcade/arenas.yml]

(x, y, z) is the block you stood on when you ran //paste: the arena centre at feet height, so the floor
is at y - 1. With --write the entry is appended to the file's `arenas:` section (stop the server first;
an existing arena with the same id is refused). Without it the entry is only printed.
"""
import re
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent


def parse_setup(path):
    """Reads the small YAML subset the generator writes (no external YAML dependency)."""
    data, section, key = {}, None, None
    for raw in path.read_text(encoding="utf-8").splitlines():
        line = raw.split("#", 1)[0].rstrip()
        if not line.strip():
            continue
        indent = len(line) - len(line.lstrip())
        text = line.strip()
        if indent == 0 and ":" in text:
            name, value = [t.strip() for t in text.split(":", 1)]
            if value:
                data[name] = eval(value, {}, {}) if value.startswith("[") else value
                section = None
            else:
                data[name] = {}
                section, key = name, None
        elif indent == 2 and text.endswith(":") and section:
            key = text[:-1]
            data[section][key] = []
        elif indent == 2 and section and ":" in text:
            name, value = [t.strip() for t in text.split(":", 1)]
            data[section][name] = float(value)
        elif text.startswith("- ") and section and key:
            data[section][key].append(eval(text[2:], {}, {}))
    return data


def point(p, dx, dy, dz):
    yaw = p[3] if len(p) > 3 else 0.0
    pitch = p[4] if len(p) > 4 else 0.0
    return f"{p[0] + dx + 0.5:.3f},{p[1] + dy:.3f},{p[2] + dz + 0.5:.3f},{yaw},{pitch}"


def region(r, dx, dy, dz):
    return f"{r[0] + dx},{r[1] + dy},{r[2] + dz},{r[3] + dx},{r[4] + dy},{r[5] + dz}"


def entry(folder, world, x, y, z, enabled=True):
    """One `arenas:` entry in the exact layout the plugin writes (ids at 2 spaces, list items level with their key)."""
    s = parse_setup(HERE.parent / folder / "setup.yml")
    arena_id = s["arena-id"]
    lines = [f"  {arena_id}:", f"    game: {s['game']}", f"    world: {world}", f"    enabled: {str(enabled).lower()}",
             f"    center: {point(s['center'], x, y, z)}"]
    b = s["bounds"]
    lines.append(f"    bounds: {b[0] + x},{b[1] + y},{b[2] + z},{b[3] + x},{b[4] + y},{b[5] + z}")
    lines.append(f"    spectator: {point(s['spectator'], x, y, z)}")
    if s.get("points"):
        lines.append("    points:")
        for key, pts in s["points"].items():
            lines.append(f"      {key}:")
            lines += [f"      - {point(p, x, y, z)}" for p in pts]
    if s.get("regions"):
        lines.append("    regions:")
        for key, regs in s["regions"].items():
            lines.append(f"      {key}:")
            lines += [f"      - {region(r, x, y, z)}" for r in regs]
    if s.get("options"):
        lines.append("    options:")
        lines += [f"      {k}: {v}" for k, v in s["options"].items()]
    return arena_id, "\n".join(lines) + "\n"


def main(argv):
    if len(argv) < 5:
        sys.exit(__doc__)
    folder, world, x, y, z = argv[0], argv[1], int(argv[2]), int(argv[3]), int(argv[4])
    arena_id, text = entry(folder, world, x, y, z)
    if "--write" in argv:
        path = Path(argv[argv.index("--write") + 1])
        existing = path.read_text(encoding="utf-8")
        if re.search(rf"^  {re.escape(arena_id)}:", existing, re.M):
            sys.exit(f"{arena_id} already exists in {path}")
        if "arenas:" not in existing:
            existing = existing.rstrip("\n") + "\narenas:\n"
        path.write_text(existing.rstrip("\n") + "\n" + text, encoding="utf-8", newline="\n")
        print(f"added {arena_id} to {path}")
    else:
        print(text)


if __name__ == "__main__":
    main(sys.argv[1:])
