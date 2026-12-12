"""Hexfall - The Hollow Choir: an ancient ruin of three floating floors over the void."""
import math

import kit
from volume import Volume

LONG, SHORT = 11, 7              # each floor: an 23x15 and a 15x23 rectangle crossed
GAP = 8                          # vertical distance between floors
FLOORS = [  # (y, main block, rune block, edge block)
    (-1, "calcite", "sea_lantern", "smooth_quartz"),
    (-1 - GAP, "dark_prismarine", "prismarine_bricks", "prismarine"),
    (-1 - 2 * GAP, "polished_deepslate", "amethyst_block", "deepslate_tiles"),
]


def in_cross(x, z):
    return (abs(x) <= LONG and abs(z) <= SHORT) or (abs(x) <= SHORT and abs(z) <= LONG)


def build():
    v = Volume(20, 30, 14, 20)
    regions = []
    for i, (y, main, rune, edge) in enumerate(FLOORS):
        v.box(-LONG, y, -SHORT, LONG, y, SHORT, main)
        v.box(-SHORT, y, -LONG, SHORT, y, LONG, main)
        # rim of the cross in the edge block, so every floor's outline reads from above
        for x in range(-LONG, LONG + 1):
            for z in range(-LONG, LONG + 1):
                if in_cross(x, z) and not (in_cross(x + 1, z) and in_cross(x - 1, z) and in_cross(x, z + 1)
                                           and in_cross(x, z - 1)):
                    v.set(x, y, z, edge)
        # runes: a ring and four glyph arms (they are floor too and fall like any tile)
        v.disc(y, 4.5, rune, r_in=3.6)
        for k in range(4):
            for t in range(6, 10):
                v.r4_one(k, 0, y, t, rune)
            v.r4_one(k, -1, y, 8, rune)
            v.r4_one(k, 1, y, 8, rune)
        v.set(0, y, 0, rune if i else "sea_lantern")
        regions.append([-LONG, y, -SHORT, LONG, y, SHORT])
        regions.append([-SHORT, y, -LONG, SHORT, y, LONG])
        # hanging lights under each floor's corners so the floors below are lit (not floor blocks)
        if i < 2:
            for k in range(4):
                v.r4_one(k, SHORT - 1, y - 1, SHORT - 1, kit.lantern_hanging(soul=True))

    # --- four broken pillars through the empty corners of the cross ----------------------------
    tops = [12, 7, 10, 5]
    for k in range(4):
        cx, cz = 10, 10
        for y in range(-28, tops[k] + 1):
            for dx in (0, 1):
                for dz in (0, 1):
                    block = "deepslate_bricks" if (y // 3) % 2 else "cracked_deepslate_bricks"
                    if y in (FLOORS[0][0], FLOORS[1][0], FLOORS[2][0]):
                        block = "chiseled_deepslate"
                    v.r4_one(k, cx + dx - 1, y, cz + dz - 1, block)
        # crumbled capital
        v.r4_one(k, 9, tops[k] + 1, 10, "deepslate_brick_slab[type=bottom,waterlogged=false]")
        v.r4_one(k, 10, tops[k] + 1, 9, "cobbled_deepslate")
        # glowing rune bands
        for y in (3, -5, -13, -21):
            v.r4_one(k, 9, y, 9, "verdant_froglight")
        # roots of rubble under the bottom floor
        for y in range(-30, -26):
            v.r4_one(k, 9 + (y % 2), y, 9, "cobbled_deepslate")

    # --- a broken arch over the top floor, from pillar to pillar, with hanging chains ------------
    for x in range(-9, 10):
        h = 12 - round((x / 9.0) ** 2 * 3)
        if -2 <= x <= 1:
            continue                                   # the keystone fell long ago
        v.set(x, h, -9, "deepslate_bricks")
        v.set(x, h + 1, -9, "deepslate_brick_slab[type=bottom,waterlogged=false]")
        if x % 4 == 0:
            kit.chain(v, x, -9, h - 1, 3, end=kit.lantern_hanging(soul=True))
    for z in range(-9, 10):
        h = 9 - round((z / 9.0) ** 2 * 2)
        if 2 <= z <= 4:
            continue
        v.set(9, h, z, "deepslate_bricks")
        if z % 4 == 2:
            kit.chain(v, 9, z, h - 1, 2, end=kit.lantern_hanging(soul=True))

    # --- floating rubble around the ruin ------------------------------------------------------
    rubble = [(16, 2, 4, 2), (-15, -4, 9, 2), (5, -12, -16, 2), (-12, -20, -13, 2), (14, -18, 12, 1), (-17, 6, -6, 1)]
    for x, y, z, r in rubble:
        v.sphere(x, y, z, r, "cobbled_deepslate")
        v.set(x, y + r, z, "deepslate_tiles")
        v.set(x, y - r - 1, z, "pointed_dripstone[thickness=tip,vertical_direction=down,waterlogged=false]")

    # --- spectator balcony on the north side, just above the top floor ----------------------------
    v.box(-3, 4, -16, 3, 4, -13, "deepslate_tiles")
    v.box(-3, 5, -16, 3, 5, -16, "deepslate_brick_wall")
    v.box(-3, 5, -16, -3, 5, -13, "deepslate_brick_wall")
    v.box(3, 5, -16, 3, 5, -13, "deepslate_brick_wall")
    for y in range(-2, 4):
        v.set(0, y, -15, "deepslate_bricks")
    v.set(0, 3, -14, "verdant_froglight")

    kit.connect(v)

    bottom = FLOORS[-1][0]
    setup = {
        "id": "hexfall_01", "game": "hexfall",
        "bounds": (-LONG, bottom - 4, -LONG, LONG, 6, LONG),
        "spectator": (0, 5, -14),
        "regions": {"layers": regions},
    }
    info = {
        "name": "The Hollow Choir", "game_name": "Hexfall",
        "tagline": "Three floors of an older world, held up by memory alone.",
        "theme": "Ancient floating ruin over the void: calcite, prismarine, deepslate, glowing runes, soul lanterns",
        "players": "2-40",
        "enclosure": "Open void, framed by broken pillars and an arch",
        "description": (
            "Three cross-shaped floors hang eight blocks apart over nothing. Each has its own stone so you always "
            "know where you are: a pale calcite floor with quartz runes on top, a deep teal prismarine floor in the "
            "middle and a polished deepslate floor with amethyst runes at the bottom - all in sharp contrast to the "
            "red terracotta tiles crack into. Four broken pillars rise through the empty corners of the cross, a "
            "fallen arch spans the top with soul lanterns on chains, and rubble islands drift around the ruin."),
        "notes": [
            "Each floor is one block thick and made of two full rectangles (23×15 and 15×23): every block is a tile, "
            "with no air inside a region, as Hexfall expects.",
            "Eight blocks between floors: a clean drop with time to look down and pick a landing spot.",
            "The pillars and arch stand outside the floors; nothing blocks the drop between layers.",
            "Players are out three blocks below the bottom floor.",
        ],
        "setup_notes": [
            "Floor layers: the six regions in `setup.yml` (two per floor; Hexfall allows up to eight).",
            "Centre: the sea lantern rune in the middle of the top floor (players spawn on the top floor).",
            "Spectator spawn: the balcony north of the top floor.",
        ],
        "plan_top": 0,
    }
    return v, setup, info
