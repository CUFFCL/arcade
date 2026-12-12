"""Balley - The Ion Dome: a neon reactor dome."""
import math

import kit
from volume import Volume

FLOOR_R = 15


def build():
    v = Volume(21, 4, 21, 21)

    # --- floor: matte black with flush neon lines (glass over light) -----------------------
    v.cyl(-4, -2, 20.4, "polished_deepslate")
    v.disc(-1, FLOOR_R + 0.4, "black_concrete")
    v.disc(-2, FLOOR_R + 0.4, "sea_lantern")              # light bed under the glass lines
    v.disc(-1, 8.5, "cyan_stained_glass", r_in=7.6)           # inner ring
    v.disc(-1, 13.5, "cyan_stained_glass", r_in=12.6)         # outer ring
    for k in range(8):                                        # magenta spokes between the rings
        a = k * math.pi / 4 + math.pi / 8
        for r10 in range(90, 121):
            r = r10 / 10
            v.set(round(r * math.cos(a)), -1, round(r * math.sin(a)), "magenta_stained_glass")
    # centre plate: where the ball appears
    v.disc(-1, 3.4, "gray_concrete")
    v.disc(-1, 2.5, "cyan_terracotta")
    v.disc(-1, 1.5, "light_blue_stained_glass")
    v.set(0, -1, 0, "sea_lantern")
    # outer apron between floor and barrier
    v.disc(-1, 17.4, "polished_blackstone", r_in=FLOOR_R + 0.4)

    # --- barrier: a low plinth and a two-block glass ring -----------------------------------
    v.cyl(0, 0, 16.9, "polished_blackstone_bricks", r_in=FLOOR_R + 0.4)
    v.cyl(1, 2, 16.9, "light_blue_stained_glass", r_in=FLOOR_R + 0.4)
    v.cyl(3, 3, 16.9, "polished_deepslate", r_in=FLOOR_R + 0.4)

    # --- dome ---------------------------------------------------------------------------
    v.cyl(-1, 4, 20.4, "polished_deepslate", r_in=19.4)       # drum
    v.cyl(2, 2, 20.4, "cyan_concrete", r_in=19.4)             # neon band
    v.dome(4, 20, "black_stained_glass", thickness=1.2)
    for k in range(16):                                       # ribs
        a = k * math.pi / 8
        for t in range(0, 91, 2):
            phi = math.radians(t)
            r = 20 * math.cos(phi)
            y = 4 + round(20 * math.sin(phi))
            v.set(round(r * math.cos(a)), y, round(r * math.sin(a)), "polished_deepslate" if k % 2 else "gray_concrete")
    v.dome(4, 20, "polished_deepslate", thickness=1.2, where=lambda x, y, z: y >= 22)
    for y in range(20, 24):
        v.disc(y, 3.4, "polished_deepslate")

    # pylons around the drum with neon tips
    for k in range(8):
        a = k * math.pi / 4 + math.pi / 8
        px, pz = round(18.4 * math.cos(a)), round(18.4 * math.sin(a))
        for y in range(0, 8):
            v.set(px, y, pz, "polished_deepslate" if y % 3 else "magenta_stained_glass")
        v.set(px, 8, pz, "sea_lantern")
        v.set(px, 9, pz, kit.end_rod("up"))

    # --- the energy core: hangs from the apex, far above the ball's flight path -----------------
    core_y = 15
    v.sphere(0, core_y, 0, 2.6, "light_blue_stained_glass")
    v.sphere(0, core_y, 0, 1.6, "sea_lantern")
    v.disc(core_y, 3.6, "amethyst_block", r_in=2.6)
    v.disc(core_y, 4.6, "polished_deepslate", r_in=3.6, where=lambda x, z: (x + z) % 2 == 0)
    for y in range(core_y + 3, 20):
        v.set(0, y, 0, "iron_chain[axis=y,waterlogged=false]")
    for k in range(4):
        a = k * math.pi / 2
        kit.chain(v, round(4 * math.cos(a)), round(4 * math.sin(a)), 21, 6)
    v.set(0, core_y - 3, 0, kit.end_rod("down"))

    # --- spectator catwalk ---------------------------------------------------------------
    v.disc(8, 18.4, "polished_deepslate", r_in=15.9)
    v.cyl(9, 9, 16.4, "cyan_stained_glass", r_in=15.4)
    for x, z in kit.ring_points(16, 18.4):
        v.set(x, 7, z, "sea_lantern")

    kit.connect(v)

    setup = {
        "id": "blastball_01", "game": "balley",
        "bounds": (-15, -2, -15, 15, 12, 15),
        "spectator": (0, 9, -17),
        "circles": {"floor": FLOOR_R},
    }
    info = {
        "name": "The Ion Dome", "game_name": "Balley",
        "tagline": "A reactor dome built to contain one thing: the ball.",
        "theme": "Neon cyber reactor: matte black floor, cyan and magenta light-lines, black glass dome, hanging energy core",
        "players": "2-24",
        "enclosure": "Enclosed glass dome",
        "description": (
            "A matte black disc 31 blocks across, cut by two cyan rings and eight magenta spokes that glow from "
            "below. The ball appears over the pale centre plate. A two-block glass ring holds players in without "
            "hiding anything, and a black glass dome with alternating ribs closes overhead. The energy core - a "
            "lantern sphere in amethyst and glass - hangs 15 blocks up from the apex, well clear of the ball, while "
            "neon pylons stand behind the glass."),
        "notes": [
            "Nothing stands on the floor: every deflection has a clean sightline, and the black floor makes the "
            "red-glowing ball and the red glow of its target pop.",
            "The light-lines are flush glass blocks - no edges to trip over.",
            "The core hangs at y+15 and its lowest point (an end rod) at y+12; the ball spawns at y+2.5 and flies at chest height.",
            "The glass barrier is two blocks high on a one-block plinth; spectators watch from the catwalk at y+8.",
        ],
        "setup_notes": [
            "Centre: the sea lantern in the middle of the centre plate.",
            "Playable region: the floor disc (radius 15) up to 13 blocks high.",
            "Spectator spawn: the catwalk on the north side.",
            "Balley needs no extra points.",
        ],
        "roof": 12,
        "plan_top": 2,
    }
    return v, setup, info
