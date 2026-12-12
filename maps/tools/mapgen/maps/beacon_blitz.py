"""Beacon Blitz - Generator Hall 7: an abandoned power station with raised capture decks."""
import math

import kit
from volume import Volume

HX, HZ = 23, 19          # hall interior half sizes
TOP = 15                 # wall height
DECK_Y = 2               # top block of the raised decks (stand at y = 3)


def stripes(v, x1, z1, x2, z2, y=-1):
    """Yellow/black hazard stripes on a floor rectangle edge."""
    for x in range(min(x1, x2), max(x1, x2) + 1):
        for z in range(min(z1, z2), max(z1, z2) + 1):
            v.set(x, y, z, "yellow_concrete" if (x + z) % 4 < 2 else "black_concrete")


def capture_plate(v, x, y, z):
    v.disc(y, 3.4, "waxed_oxidized_copper_grate", cx=x, cz=z)
    v.disc(y, 3.4, "waxed_cut_copper", r_in=2.6, cx=x, cz=z)
    v.set(x, y, z, "sea_lantern")


def build():
    v = Volume(26, 4, 19, 22)

    # --- shell -------------------------------------------------------------------------
    v.box(-HX - 1, -4, -HZ - 1, HX + 1, TOP + 1, HZ + 1, "polished_andesite")
    v.box(-HX, 0, -HZ, HX, TOP, HZ, "air")
    # floor: smooth stone slabs in a grid of andesite
    for x in range(-HX, HX + 1):
        for z in range(-HZ, HZ + 1):
            v.set(x, -1, z, "polished_andesite" if x % 6 == 0 or z % 6 == 0 else "smooth_stone")
    # walls: stone bricks below, tuff above, pilasters every 6
    for x in range(-HX - 1, HX + 2):
        for z in (-HZ - 1, HZ + 1):
            for y in range(0, TOP + 1):
                v.set(x, y, z, "stone_bricks" if y < 6 else "tuff_bricks")
                if (y + x) % 7 == 0 and y < 6:
                    v.set(x, y, z, "cracked_stone_bricks")
    for z in range(-HZ - 1, HZ + 2):
        for x in (-HX - 1, HX + 1):
            for y in range(0, TOP + 1):
                v.set(x, y, z, "stone_bricks" if y < 6 else "tuff_bricks")
                if (y + z) % 7 == 0 and y < 6:
                    v.set(x, y, z, "mossy_stone_bricks")
    for t in range(-HX, HX + 1, 6):
        for y in range(0, TOP + 1):
            v.set(t, y, -HZ, "polished_tuff")
            v.set(t, y, HZ, "polished_tuff")
    for t in range(-HZ + 1, HZ, 6):
        for y in range(0, TOP + 1):
            v.set(-HX, y, t, "polished_tuff")
            v.set(HX, y, t, "polished_tuff")
    # high windows with warm light behind the bars
    for x in range(-HX + 3, HX - 2, 6):
        for z in (-HZ - 1, HZ + 1):
            for y in range(8, 13):
                v.set(x, y, z, "iron_bars")
                v.set(x, y, z - 1 if z < 0 else z + 1, "ochre_froglight")
    v.box(-HX - 2, 7, -HZ - 2, HX + 2, 13, -HZ - 2, "polished_andesite")
    v.box(-HX - 2, 7, HZ + 2, HX + 2, 13, HZ + 2, "polished_andesite")

    # --- roof: girders, half collapsed -------------------------------------------------------
    for x in range(-HX, HX + 1):
        for z in range(-HZ, HZ + 1):
            if x % 6 == 0:
                v.set(x, TOP, z, "polished_basalt[axis=z]")
            elif (x > 6 and z < -4) or (x < -10 and z > 8):
                continue                                    # collapsed bays: open to the dark
            else:
                v.set(x, TOP + 1, z, "gray_concrete" if (x + z) % 9 else "tuff")
    for x in range(-HX, HX + 1, 6):
        for z in (-HZ, HZ):
            v.set(x, TOP - 1, z, "polished_basalt[axis=y]")
    # copper pipes along the long walls
    for x in range(-HX, HX + 1):
        for z in (-HZ, HZ):
            v.set(x, 6, z + (1 if z < 0 else -1), "waxed_weathered_cut_copper")
        if x % 5 == 0:
            for z in (-HZ, HZ):
                v.set(x, 5, z + (1 if z < 0 else -1), "waxed_weathered_copper_grate")

    # --- four raised corner decks with stair access, joined by catwalks -------------------------
    beacons = []
    for sx in (-1, 1):
        for sz in (-1, 1):
            x1, x2 = sorted((sx * 12, sx * 20))
            z1, z2 = sorted((sz * 8, sz * 16))
            v.box(x1, 0, z1, x2, DECK_Y, z2, "polished_deepslate")
            v.box(x1, DECK_Y, z1, x2, DECK_Y, z2, "smooth_stone")
            cx, cz = sx * 16, sz * 12
            capture_plate(v, cx, DECK_Y, cz)
            beacons.append((cx, DECK_Y + 1, cz))
            stripes(v, x1, sz * 8, x2, sz * 8, DECK_Y)
            # stairs down towards the centre (3 wide)
            facing = "east" if sx > 0 else "west"
            for i, x in enumerate((sx * 9, sx * 10, sx * 11)):
                for z in (cz - 1, cz, cz + 1):
                    for y in range(0, i):
                        v.set(x, y, z, "polished_deepslate")
                    v.set(x, i, z, kit.stairs("polished_deepslate", facing))
            # deck railing on the outer edges
            for x in range(x1, x2 + 1):
                v.set(x, DECK_Y + 1, sz * 16, "iron_bars")
            for z in range(z1, z2 + 1):
                v.set(sx * 20, DECK_Y + 1, z, "iron_bars")
            # a lamp post on the outer corner of each deck
            for y in range(DECK_Y + 1, DECK_Y + 6):
                v.set(sx * 20, y, sz * 16, "polished_basalt[axis=y]")
            v.set(sx * 20, DECK_Y + 6, sz * 16, "sea_lantern")
    for sz in (-1, 1):
        # catwalk between the two decks of a long side (3 wide), walkable underneath
        v.box(-11, DECK_Y, sz * 11, 11, DECK_Y, sz * 13, "waxed_exposed_copper_grate")
        for x in range(-11, 12):
            v.set(x, DECK_Y, sz * 14, "waxed_exposed_cut_copper")
            v.set(x, DECK_Y + 1, sz * 14, "iron_bars")
        for x in (-6, 0, 6):
            for y in range(0, DECK_Y):
                v.set(x, y, sz * 12, "polished_basalt[axis=y]")

    # --- side bays at floor level (north and south) ----------------------------------------------
    for sz in (-1, 1):
        capture_plate(v, 0, -1, sz * 16)
        beacons.append((0, 0, sz * 16))
        stripes(v, -5, sz * 19, 5, sz * 19)

    # --- the centre: golden beacon under a dead turbine -----------------------------------------
    v.disc(-1, 5.4, "yellow_concrete", r_in=4.4)
    v.disc(-1, 5.4, "black_concrete", r_in=4.4, where=lambda x, z: (round(math.degrees(math.atan2(z, x))) // 20) % 2 == 0)
    v.disc(-1, 3.4, "gold_block")
    v.disc(-1, 2.4, "waxed_cut_copper")
    v.set(0, -1, 0, "sea_lantern")
    v.cyl(9, 12, 5.4, "iron_block", r_in=4.4)
    v.cyl(9, 12, 4.4, "polished_deepslate", r_in=1.4)
    v.disc(9, 4.4, "polished_deepslate")
    for k in range(6):
        a = k * math.pi / 3
        v.line(0, 10, 0, round(4 * math.cos(a)), 10, round(4 * math.sin(a)), "waxed_weathered_cut_copper")
    v.cyl(13, 14, 1.4, "iron_block")
    for x, z in ((5, 0), (-5, 0), (0, 5), (0, -5)):
        kit.chain(v, x, z, 14, 2)
    v.set(0, 8, 0, "ochre_froglight")

    # dead generators on the short walls, between the decks
    for sx in (-1, 1):
        for z in range(-5, 6):
            for y in range(0, 5):
                r = math.hypot(z / 1.2, y - 2)
                if r <= 2.7:
                    v.set(sx * 22, y, z, "iron_block" if r > 1.8 else "waxed_copper_block")
                    v.set(sx * 21, y, z, "polished_deepslate" if r > 1.8 else "ochre_froglight")
        stripes(v, sx * 18, -6, sx * 18, 6)

    # --- control room gallery for spectators (north wall) ----------------------------------------
    v.box(-7, 9, -HZ, 7, 9, -HZ + 3, "polished_deepslate")
    v.box(-7, 10, -HZ + 3, 7, 10, -HZ + 3, "light_gray_stained_glass")
    v.box(-7, 13, -HZ, 7, 13, -HZ + 3, "polished_deepslate")
    for x in (-6, 0, 6):
        v.set(x, 12, -HZ + 1, "sea_lantern")

    kit.connect(v)

    setup = {
        "id": "beacon_blitz_01", "game": "beacon_blitz",
        "bounds": (-HX, -2, -HZ, HX, 12, HZ),
        "spectator": (0, 10, -HZ + 1),
        "points": {"beacons": beacons, "golden": [(0, 0, 0)]},
        "options": {"capture-radius": 3.0},
        "circles": {},
    }
    info = {
        "name": "Generator Hall 7", "game_name": "Beacon Blitz",
        "tagline": "The power went out decades ago. Somebody still fights over the switches.",
        "theme": "Abandoned power station: stone and tuff walls, copper pipes, hazard stripes, steel girders, raised decks",
        "players": "2-30",
        "enclosure": "Enclosed hall with a half-collapsed roof",
        "description": (
            "A 47×39 turbine hall. Four raised corner decks, each with a copper capture plate, are reached by "
            "stairs from the floor and joined in pairs by catwalks you can also run under. Two floor-level bays "
            "sit in the middle of the long walls, and the golden beacon waits under a dead turbine in the centre. "
            "Dead generators glow on the short walls, copper pipes run along the long ones, warm light falls "
            "through barred windows and half the roof has fallen in between steel girders."),
        "notes": [
            "Six capture points plus the golden centre. Every deck is the same distance from the centre, and both "
            "side bays sit between a pair of decks - relocations always leave someone close.",
            "Three routes between neighbouring points: across the catwalk, under the catwalk, or across the open floor.",
            "Capture plates are copper grates seven blocks across - exactly the capture circle (radius 3).",
            "Decks are three blocks high with three-wide stairs; railings only on the outer edges.",
        ],
        "setup_notes": [
            "Beacon points: four decks and two bays (see `setup.yml`); golden beacon: the centre.",
            "Capture radius: 3.",
            "Spectator spawn: the control room gallery on the north wall.",
        ],
        "roof": 13,
        "plan_top": 3,
    }
    return v, setup, info
