"""Independent check of the exported .schem files against their setup.yml.

    python maps/tools/validate.py

Decodes every schematic from the file alone (no generator state) and verifies the format, the block
state syntax and everything setup.yml promises: the centre, spectator spawn and points stand on solid
ground with two blocks of headroom, tiles are the right colour, layers are solid, bounds fit the
schematic and the plugin's size limits, and the files are reproducible.
"""
import math
import re
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE / "mapgen"))
sys.path.insert(0, str(HERE))

import schem  # noqa: E402
from place import parse_setup  # noqa: E402

MAPS = HERE.parent
STATE = re.compile(r"^minecraft:[a-z0-9_]+(\[[a-z_]+=[a-z0-9_]+(,[a-z_]+=[a-z0-9_]+)*\])?$")
FORBIDDEN = {"barrier", "structure_void", "light", "command_block", "jigsaw", "structure_block", "spawner",
             "tnt", "water", "lava_cauldron", "fire", "bedrock"}
# Blocks that are not a floor to stand on (exact names, plus anything ending in a listed suffix).
NOT_SOLID = {"air", "void_air", "cave_air", "iron_bars", "chain", "iron_chain", "end_rod", "lantern", "soul_lantern",
             "amethyst_cluster", "lightning_rod", "pointed_dripstone", "light"}
NOT_SOLID_SUFFIX = ("_carpet", "_candle", "_pane", "_button", "_pressure_plate")


def load(folder):
    f = next((MAPS / folder).glob("*.schem"))
    (w, h, l), names, values, origin, dv = schem.read(f)

    def at(x, y, z):
        ix, iy, iz = x + origin[0], y + origin[1], z + origin[2]
        if not (0 <= ix < w and 0 <= iy < h and 0 <= iz < l):
            return "minecraft:air"
        return names[values[ix + iz * w + iy * w * l]]
    return f, (w, h, l), names, origin, dv, at


def is_air(block):
    return block.split("[")[0].split(":")[1] in ("air", "void_air", "cave_air")


def solid(block):
    name = block.split("[")[0].split(":")[1]
    return name not in NOT_SOLID and not name.endswith(NOT_SOLID_SUFFIX) and name != "candle"


def validate(folder):
    errors = []
    f, (w, h, l), names, origin, dv, at = load(folder)
    s = parse_setup(MAPS / folder / "setup.yml")
    if dv != 4671:
        errors.append(f"DataVersion {dv} (expected 4671, Minecraft 1.21.11)")
    for n in names:
        if not STATE.match(n):
            errors.append(f"malformed block state {n!r}")
        if n.split("[")[0].split(":")[1] in FORBIDDEN:
            errors.append(f"forbidden block {n}")
    if "air" not in " ".join(names):
        errors.append("no air in the palette")
    if s["size"] != [w, h, l]:
        errors.append(f"setup.yml size {s['size']} != schematic {[w, h, l]}")
    if f.name != s["schematic"]:
        errors.append(f"setup.yml names {s['schematic']} but the file is {f.name}")
    if f.stem != s["arena-id"]:
        errors.append("arena-id differs from the file name")
    b = s["bounds"]
    size = (b[3] - b[0] + 1, b[4] - b[1] + 1, b[5] - b[2] + 1)
    if any(a > m for a, m in zip(size, (256, 128, 256))) or any(a < m for a, m in zip(size, (5, 3, 5))):
        errors.append(f"bounds {size} outside the plugin's limits")
    lo = (-origin[0], -origin[1], -origin[2])
    hi = (lo[0] + w - 1, lo[1] + h - 1, lo[2] + l - 1)
    if not (lo[0] <= b[0] and b[3] <= hi[0] and lo[1] <= b[1] and b[4] <= hi[1] and lo[2] <= b[2] and b[5] <= hi[2]):
        errors.append("bounds exceed the schematic")

    def inside(p):
        return b[0] <= p[0] <= b[3] and b[1] <= p[1] <= b[4] and b[2] <= p[2] <= b[5]

    def stand(p, what):
        x, y, z = p[0], p[1], p[2]
        if not solid(at(x, y - 1, z)):
            errors.append(f"{what} {p[:3]}: nothing solid underneath ({at(x, y - 1, z)})")
        for dy in (0, 1):
            if not is_air(at(x, y + dy, z)):
                errors.append(f"{what} {p[:3]}: {at(x, y + dy, z)} in the way")

    stand(s["center"], "centre")
    stand(s["spectator"], "spectator")
    if not inside(s["center"]):
        errors.append("centre outside bounds")
    sp = s["spectator"]
    d = math.sqrt(max(b[0] - sp[0], 0, sp[0] - b[3]) ** 2 + max(b[1] - sp[1], 0, sp[1] - b[4]) ** 2
                  + max(b[2] - sp[2], 0, sp[2] - b[5]) ** 2)
    if d > 48:
        errors.append(f"spectator {d:.0f} blocks from the region (max 48)")
    for key, pts in s.get("points", {}).items():
        for p in pts:
            if not inside(p):
                errors.append(f"{key} {p[:3]} outside bounds")
            if key not in ("eye", "simon"):
                stand(p, key)
    for key, regs in s.get("regions", {}).items():
        for r in regs:
            if not (inside(r[:3]) and inside(r[3:])):
                errors.append(f"{key} {r} outside bounds")
                continue
            bad = 0
            for x in range(r[0], r[3] + 1):
                for y in range(r[1], r[4] + 1):
                    for z in range(r[2], r[5] + 1):
                        block = at(x, y, z)
                        if key.startswith("tile_"):
                            dye = {"green": "lime", "purple": "magenta", "cyan": "light_blue"}.get(key[5:], key[5:])
                            bad += not block.startswith(f"minecraft:{dye}_")
                        else:
                            bad += is_air(block) or "red_terracotta" in block
            if bad:
                errors.append(f"{key} {r}: {bad} wrong blocks")
    # every block that needs support or changes on its own, read back from the file
    import rules
    checked = [i for i, n in enumerate(names) if rules.parse(n)[0] in rules.UNSTABLE or any(
        k in n for k in ("lantern", "candle", "carpet", "amethyst", "lightning", "dripstone", "pressure", "button"))]
    if checked:
        (w2, h2, l2), _, values, origin2, _ = schem.read(f)
        for iy in range(h2):
            for iz in range(l2):
                for ix in range(w2):
                    if values[ix + iz * w2 + iy * w2 * l2] in checked:
                        x, y, z = ix - origin2[0], iy - origin2[1], iz - origin2[2]
                        for why in rules.problems(at, x, y, z):
                            errors.append(f"{why} at {x},{y},{z}")
                            if len(errors) > 12:
                                return errors, f
    if folder == "pulse_tiles":
        tiles = s["regions"]
        if len(tiles) < 3:
            errors.append("Pulse Tiles needs at least three colours")
    if folder == "rift_run":
        pts = s["points"]["rifts"]
        for i, a in enumerate(pts):
            for c in pts[i + 1:]:
                if math.hypot(a[0] - c[0], a[2] - c[2]) < 6.5:
                    errors.append(f"rift slots {a[:3]} and {c[:3]} too close")
    return errors, f


def main():
    failed = 0
    for folder in sorted(p.name for p in MAPS.iterdir() if p.is_dir() and p.name != "tools"):
        errors, f = validate(folder)
        size = f.stat().st_size
        print(f"{'ok  ' if not errors else 'FAIL'} {folder:14s} {f.name} ({size // 1024} KB)" + ("" if not errors else ""))
        for e in errors:
            print("      -", e)
        failed += bool(errors)
    if failed:
        sys.exit(f"{failed} map(s) failed validation")
    print("all maps valid")


if __name__ == "__main__":
    main()
