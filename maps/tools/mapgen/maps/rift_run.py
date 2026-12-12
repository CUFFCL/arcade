"""Rift Run - The Seam Chamber: an interdimensional portal hall."""
import math

import kit
from volume import Volume

FLOOR_R = 16
ROOM_R = 21
TOP = 18
RIFT_HALF = 2           # the plugin draws rifts as squares reaching 2 blocks from the slot (rift-radius: 2.0)


def slots():
    pts = [(round(5.5 * math.cos(k * math.pi / 2)), round(5.5 * math.sin(k * math.pi / 2))) for k in range(4)]
    pts += [(round(12 * math.cos(math.radians(22.5 + 45 * k))), round(12 * math.sin(math.radians(22.5 + 45 * k))))
            for k in range(8)]
    return pts


def build():
    v = Volume(ROOM_R + 2, 6, TOP + 3, ROOM_R + 2)
    pts = slots()

    # --- shell: a round chamber --------------------------------------------------------------------
    v.cyl(-6, TOP + 1, ROOM_R + 1.4, "obsidian")
    v.cyl(0, TOP, ROOM_R + 0.4, "air")
    v.cyl(-1, -1, ROOM_R + 0.4, "polished_blackstone")

    # --- floor: dark, with a flush arcane circle and neutral pads for the rifts ----------------------------------
    v.disc(-1, FLOOR_R + 0.4, "deepslate_tiles")
    v.disc(-1, FLOOR_R + 0.4, "polished_deepslate", where=lambda x, z: (x + z) % 2 == 0)
    v.disc(-1, 15.5, "crying_obsidian", r_in=14.6)
    v.disc(-1, 8.5, "amethyst_block", r_in=7.8)
    v.disc(-1, 2.5, "purpur_block")
    v.disc(-1, 1.5, "end_stone_bricks")
    v.set(0, -1, 0, "sea_lantern")
    for k in range(12):                                          # thin glowing seams between the pads
        a = k * math.pi / 6
        for r10 in range(30, 145, 5):
            r = r10 / 10
            x, z = round(r * math.cos(a)), round(r * math.sin(a))
            if v.get(x, -1, z) in ("minecraft:deepslate_tiles", "minecraft:polished_deepslate"):
                v.set(x, -1, z, "polished_blackstone")
    for x, z in pts:                                             # pad: 5x5 inlay with a lit corner at each corner
        for dx in range(-2, 3):
            for dz in range(-2, 3):
                edge = max(abs(dx), abs(dz)) == 2
                v.set(x + dx, -1, z + dz, ("obsidian" if (dx + dz) % 2 else "crying_obsidian") if edge else "polished_blackstone")
        v.set(x, -1, z, "end_stone_bricks")
        for dx, dz in ((2, 2), (-2, 2), (2, -2), (-2, -2)):
            v.set(x + dx, -1, z + dz, "sea_lantern")

    # --- the edge: a flush obsidian band and a ring of low amethyst studs -------------------------------------------
    v.disc(-1, FLOOR_R + 1.4, "obsidian", r_in=FLOOR_R + 0.4)
    v.disc(-1, ROOM_R, "polished_blackstone", r_in=FLOOR_R + 1.4)
    for x, z in kit.ring_points(24, FLOOR_R + 1.6):
        v.set(x, 0, z, "amethyst_cluster[facing=up,waterlogged=false]")

    # --- wall: purpur pillars, amethyst bands, tinted glass bays --------------------------------------------------------
    v.cyl(0, TOP, ROOM_R + 0.4, "purpur_block", r_in=ROOM_R - 1.4)
    for k in range(16):
        a = k * math.pi / 8
        for depth in (ROOM_R - 1, ROOM_R - 2):
            v.set(round(depth * math.cos(a)), 0, round(depth * math.sin(a)), "purpur_pillar[axis=y]")
        for y in range(0, TOP - 1):
            v.set(round((ROOM_R - 1) * math.cos(a)), y, round((ROOM_R - 1) * math.sin(a)),
                  "purpur_pillar[axis=y]" if y % 6 else "amethyst_block")
        # between pillars: tinted glass bays glowing cyan behind
        b = a + math.pi / 16
        for y in range(4, 13):
            gx, gz = round((ROOM_R - 0.6) * math.cos(b)), round((ROOM_R - 0.6) * math.sin(b))
            v.set(gx, y, gz, "tinted_glass" if y not in (8,) else "light_blue_stained_glass")
            v.set(round((ROOM_R + 0.6) * math.cos(b)), y, round((ROOM_R + 0.6) * math.sin(b)), "sea_lantern")
    for y in (4, 13):
        v.cyl(y, y, ROOM_R + 0.4, "obsidian", r_in=ROOM_R - 1.4)

    # --- dome and ceiling rift: ribs converging on a glowing seam --------------------------------------------------------------
    for i in range(6):
        v.disc(TOP + i - 4, ROOM_R - 1 - i * 3.2, "purpur_block", r_in=max(-1, ROOM_R - 3.2 - i * 3.2 - 1))
    v.cyl(TOP + 2, TOP + 2, 3.4, "crying_obsidian")
    for k in range(8):
        a = k * math.pi / 4
        for t in range(0, 18):
            r = ROOM_R - 2 - t
            y = TOP - 3 + round(t * 0.2)
            if r > 3.4:
                v.set(round(r * math.cos(a)), y, round(r * math.sin(a)), "polished_blackstone")
    v.cyl(TOP + 1, TOP + 1, 1.4, "sea_lantern")

    # --- the Seam: a vertical ring of crying obsidian standing at the north wall, far from the floor play ---------------------------------
    for t in range(0, 360, 4):
        a = math.radians(t)
        x = round(6 * math.cos(a))
        y = 12 + round(6 * math.sin(a))
        z = -ROOM_R + 3
        v.set(x, y, z, "crying_obsidian")
        v.set(x, y, z + 1, "amethyst_block" if t % 8 else "sea_lantern")
    for t in range(0, 360, 6):
        a = math.radians(t)
        v.set(round(4 * math.cos(a)), 12 + round(4 * math.sin(a)), -ROOM_R + 3, "magenta_stained_glass" if t % 12 else "light_blue_stained_glass")
    for x in range(-3, 4):
        for y in range(9, 16):
            if math.hypot(x, y - 12) <= 3.6:
                v.set(x, y, -ROOM_R + 3, "purple_stained_glass" if (x + y) % 2 else "cyan_stained_glass")
    for y in range(-1, 4):
        v.set(0, y, -ROOM_R + 3, "polished_blackstone")
    v.box(-3, -1, -ROOM_R + 2, 3, 2, -ROOM_R + 4, "polished_blackstone")     # plinth under the ring

    # --- spectators: a ledge in front of the ring, above the plinth (outside the clear play volume) ----------------
    v.box(-5, 3, -ROOM_R + 2, 5, 3, -ROOM_R + 5, "polished_blackstone_bricks")
    for x in range(-5, 6):
        v.set(x, 4, -ROOM_R + 5, "iron_bars")
    v.set(-5, 4, -ROOM_R + 4, "iron_bars")
    v.set(5, 4, -ROOM_R + 4, "iron_bars")
    for y in range(-1, 3):
        for x in (-5, 5):
            v.set(x, y, -ROOM_R + 4, "polished_blackstone_bricks")

    # floating shards over the floor edge, high enough to be pure scenery
    for k in range(8):
        a = k * math.pi / 4 + math.pi / 8
        sx, sz = round(17.5 * math.cos(a)), round(17.5 * math.sin(a))
        for y in range(9, 12):
            v.set(sx, y, sz, "amethyst_block" if y == 10 else "amethyst_cluster[facing=up,waterlogged=false]" if y == 11 else "purpur_pillar[axis=y]")
    kit.connect(v)

    def spacing(vol):
        problems = []
        for i, a in enumerate(pts):
            for b in pts[i + 1:]:
                gap = math.hypot(a[0] - b[0], a[1] - b[1])
                if gap < 2 * RIFT_HALF + 2.5:
                    problems.append(f"rift slots {a} and {b} are only {gap:.1f} apart")
        print(f"   rift_run: {len(pts)} slots, closest pair {min(math.hypot(a[0]-b[0], a[1]-b[1]) for i, a in enumerate(pts) for b in pts[i+1:]):.1f} blocks")
        return problems

    setup = {
        "id": "rift_run_01", "game": "rift_run",
        "bounds": (-FLOOR_R, -2, -FLOOR_R, FLOOR_R, 14, FLOOR_R),
        "spectator": (0, 4, -ROOM_R + 4),
        "points": {"rifts": [(x, 0, z) for x, z in pts]},
        "checks": [spacing],
        "circles": {"floor": FLOOR_R},
    }
    info = {
        "name": "The Seam Chamber", "game_name": "Rift Run",
        "tagline": "Reality has a join. This is where it shows.",
        "theme": "Interdimensional portal chamber: purpur, amethyst, obsidian, crying obsidian, cyan and magenta glass",
        "players": "2-30",
        "enclosure": "Fully enclosed round chamber under a dome",
        "description": (
            "A round hall of purpur pillars and amethyst bands, with cyan light behind tinted glass bays. The floor "
            "is dark tile cut by crying-obsidian and amethyst rings, with twelve identical neutral pads: four "
            "on the inner ring and eight on the outer. The rifts the game conjures are the only colour on the floor, "
            "so each reads instantly. On the north wall a vertical ring of crying obsidian stands behind the "
            "spectator ledge, and the dome closes in ribs on a glowing seam overhead."),
        "notes": [
            "Twelve rift slots, all at least 7 blocks apart (the validator requires more than the rift size plus a "
            "gap), so rifts never overlap even when they move between slots.",
            "Inner ring (4 slots) and outer ring (8) give both short hops and long runs; every outer slot is within "
            "one turn of two inner slots.",
            "The floor is clear and flat: nothing to hide a rift or block a path.",
            "Pads are neutral dark with lit corners - the plugin's coloured glass discs always contrast.",
        ],
        "setup_notes": [
            "Rift slots: the twelve points in `setup.yml` (Rift Run allows 4-24).",
            "Centre: the sea lantern at the middle of the purpur disc.",
            "Spectator spawn: the ledge in front of the north ring.",
        ],
        "roof": 15,
        "plan_top": 1,
    }
    return v, setup, info
