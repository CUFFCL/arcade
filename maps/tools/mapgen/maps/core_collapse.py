"""Core Collapse - Containment Cell Omega: a round chamber around a failing energy core."""
import math

import kit
from volume import Volume

FLOOR_R = 18


def build():
    v = Volume(26, 6, 27, 26)

    # --- floor: dark, flat, with flush red-orange rings that mark wave distance ------------------
    v.cyl(-6, -2, 25.4, "polished_deepslate")
    v.disc(-1, FLOOR_R + 0.4, "deepslate_tiles")
    v.disc(-2, FLOOR_R + 0.4, "shroomlight")                         # light bed under the glass rings
    for r in (6, 10, 14, 17):                                        # a ring every four blocks
        v.disc(-1, r + 0.5, "orange_stained_glass", r_in=r - 0.5)
    for k in range(12):                                              # radial seams
        a = k * math.pi / 6
        for r10 in range(35, FLOOR_R * 10, 5):
            r = r10 / 10
            x, z = round(r * math.cos(a)), round(r * math.sin(a))
            if v.get(x, -1, z) != "minecraft:orange_stained_glass":
                v.set(x, -1, z, "polished_deepslate")
    for k in range(7):                                               # cracked patches
        a = k * 2 * math.pi / 7 + 0.4
        for t in range(3):
            v.set(round((12 + t * 1.7) * math.cos(a)), -1, round((12 + t * 1.7) * math.sin(a)), "cracked_deepslate_tiles")
    # the emitter plate under the core
    v.disc(-1, 3.4, "obsidian")
    v.disc(-1, 2.5, "crying_obsidian")
    v.disc(-1, 1.5, "respawn_anchor[charges=4]")
    v.set(0, -1, 0, "sea_lantern")

    # --- edge: a flush obsidian lip (readable edge, no step to catch a jump) ----------------------
    v.disc(-1, FLOOR_R + 1.4, "obsidian", r_in=FLOOR_R + 0.4)
    v.cyl(0, 0, FLOOR_R + 1.9, "polished_blackstone_bricks", r_in=FLOOR_R + 0.9)

    # --- containment wall: ribs, red warning bands, and recessed capacitor bays ------------------
    v.cyl(-1, 24, 25.4, "deepslate_bricks", r_in=22.4)
    v.cyl(3, 3, 25.4, "polished_blackstone", r_in=22.4)
    v.cyl(4, 4, 22.4, "red_stained_glass", r_in=21.4)
    v.cyl(8, 8, 25.4, "polished_blackstone", r_in=22.4)
    for k in range(12):
        a = k * math.pi / 6
        for dx in (-1, 0, 1):
            tx, tz = -math.sin(a), math.cos(a)
            for depth in (22, 23):
                x = round(depth * math.cos(a) + dx * tx)
                z = round(depth * math.sin(a) + dx * tz)
                for y in range(0, 8):
                    v.set(x, y, z, "air" if depth == 23 or y < 7 else "polished_blackstone")
        gx, gz = round(22.5 * math.cos(a)), round(22.5 * math.sin(a))
        for y in range(1, 6):
            v.set(gx, y, gz, "red_stained_glass")
        v.set(round(23.5 * math.cos(a)), 3, round(23.5 * math.sin(a)), "shroomlight")
        px, pz = round(21.9 * math.cos(a + math.pi / 12)), round(21.9 * math.sin(a + math.pi / 12))
        kit.pillar(v, px, pz, 0, 20, "polished_blackstone", cap="chiseled_polished_blackstone")
        for y in (5, 6, 12, 13):
            v.set(px, y, pz, "crying_obsidian")

    # --- spectator walkway above the bays ------------------------------------------------------
    v.disc(9, 25.4, "polished_blackstone_bricks", r_in=19.9)
    v.cyl(10, 10, 20.9, "iron_bars", r_in=19.9)
    for x, z in kit.ring_points(12, 24):
        v.set(x, 9, z, "sea_lantern")

    # --- the reactor housing hanging from the ceiling, far above the floor core ------------------
    for i in range(8):                                                # vaulted dome
        v.disc(21 + i, 25.4 - i * 2.6, "deepslate_tiles", r_in=max(-1, 25.4 - i * 2.6 - 1.4))
    v.disc(28, 6.4, "obsidian", r_in=-1)
    v.cyl(15, 20, 8.4, "air")
    # cage: ring girders and eight struts converging on the housing
    for y in (14, 18, 22):
        v.disc(y, 9.4 if y != 22 else 8.4, "polished_blackstone", r_in=7.9 if y != 22 else 6.9)
    for k in range(8):
        a = k * math.pi / 4
        for y in range(14, 23):
            r = 8.9 if y in (14, 18) else 8.9
            v.set(round(r * math.cos(a)), y, round(r * math.sin(a)), "chiseled_polished_blackstone" if y % 4 == 2 else "polished_blackstone")
        v.set(round(7 * math.cos(a)), 14, round(7 * math.sin(a)), "crying_obsidian")
    v.sphere(0, 18, 0, 5.4, "purple_stained_glass")
    v.sphere(0, 18, 0, 4.4, "air")
    v.sphere(0, 18, 0, 3.4, "magenta_stained_glass")
    v.sphere(0, 18, 0, 2.4, "sea_lantern")
    for k in range(4):                                                # failing arcs
        a = k * math.pi / 2 + math.pi / 4
        v.line(0, 14, 0, round(6 * math.cos(a)), 9, round(6 * math.sin(a)), "end_rod")
    for k in range(4):
        a = k * math.pi / 2
        kit.chain(v, round(10 * math.cos(a)), round(10 * math.sin(a)), 27, 8)
    # the support column down from the dome apex
    for y in range(23, 28):
        v.cyl(y, y, 2.4, "chiseled_polished_blackstone")

    kit.connect(v)

    setup = {
        "id": "core_collapse_01", "game": "core_collapse",
        "bounds": (-FLOOR_R, -2, -FLOOR_R, FLOOR_R, 10, FLOOR_R),
        "spectator": (0, 10, -22),
        "options": {"floor-radius": float(FLOOR_R)},
        "circles": {"floor": FLOOR_R},
    }
    info = {
        "name": "Containment Cell Omega", "game_name": "Core Collapse",
        "tagline": "Containment is failing. The core knows.",
        "theme": "Dark sci-fi reactor containment: obsidian, blackstone, crying obsidian, red warning bands, orange light-rings",
        "players": "2-40",
        "enclosure": "Fully enclosed circular chamber with a vaulted dome",
        "description": (
            "A perfectly round 37-block floor of dark deepslate tiles with a flush glass ring every four blocks "
            "- each ring lights up orange from below, so a wave's progress is readable at a glance. The core "
            "floats over an obsidian emitter plate in the centre. Twelve capacitor bays line the containment wall "
            "between red-banded ribs; a spectator walkway circles above them, and under the dome a caged reactor "
            "housing of purple glass and a sea-lantern heart hangs on chains - the part that is going to go wrong."),
        "notes": [
            "The floor is perfectly flat and unbroken from the centre to radius 18: no step, slab or stair for a "
            "shockwave or a jump to catch on.",
            "Rings every 4 blocks (r = 6, 10, 14, 17) give constant distance cues; radial seams are the same height as the floor.",
            "The core (radius 2.5) floats at y+1.6 over the emitter plate; the reactor housing is 14+ blocks up and never in the way.",
            "Walls and bays begin at radius 22, four blocks outside the lip, so nobody can hide in a recess.",
        ],
        "setup_notes": [
            "Floor radius: 18 (`options.floor-radius`).",
            "Centre: the sea lantern in the middle of the emitter plate.",
            "Spectator spawn: the walkway on the north side.",
        ],
        "roof": 10,
        "plan_top": 1,
    }
    return v, setup, info
