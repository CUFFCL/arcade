"""Hot Potato - The Crucible: an underground magma foundry."""
import math

import kit
from volume import Volume

FLOOR_R = 11


def build():
    v = Volume(17, 7, 19, 17)

    # --- foundation and floor ------------------------------------------------------------
    v.cyl(-7, -2, 16.5, "blackstone")
    v.disc(-1, FLOOR_R + 0.4, "polished_blackstone")
    # concentric bands: bricks ring at r 7, gilded rim just inside the curb
    v.disc(-1, 7.5, "polished_blackstone_bricks", r_in=6.5)
    v.disc(-1, FLOOR_R + 0.4, "chiseled_polished_blackstone", r_in=FLOOR_R - 0.6)
    # eight warm spokes from the centre plate to the brick band
    for k in range(8):
        a = k * math.pi / 4
        for r10 in range(25, 66):
            r = r10 / 10
            v.set(round(r * math.cos(a)), -1, round(r * math.sin(a)), "orange_terracotta")
    # the centre: a glowing shroomlight inside a gilded cross - everyone starts on this block
    v.box(-1, -1, -1, 1, -1, 1, "gilded_blackstone")
    v.r4(1, -1, 1, "polished_blackstone_bricks")
    v.set(0, -1, 0, "shroomlight")

    # --- the curb: a 2-high edge players cannot cross, readable from anywhere -------------
    v.cyl(0, 0, 13.4, "polished_blackstone_bricks", r_in=FLOOR_R + 0.4)
    v.cyl(1, 1, 13.4, "polished_blackstone", r_in=FLOOR_R + 0.4)
    v.disc(-1, 13.4, "polished_blackstone_bricks", r_in=FLOOR_R + 0.4)

    # --- the furnace wall ---------------------------------------------------------------
    v.cyl(-1, 12, 16.4, "deepslate_bricks", r_in=13.4)
    v.cyl(2, 2, 16.4, "polished_deepslate", r_in=13.4)          # plinth line
    v.cyl(9, 9, 16.4, "polished_deepslate", r_in=13.4)          # gallery line
    # vertical buttresses with magma veins (far behind the curb, never reachable)
    for k in range(16):
        a = k * math.pi / 8 + math.pi / 16
        bx, bz = round(14.3 * math.cos(a)), round(14.3 * math.sin(a))
        kit.pillar(v, bx, bz, -1, 12, "polished_blackstone", cap="chiseled_polished_blackstone")
        if k % 2 == 0:
            for y in (4, 5, 6):
                v.set(bx, y, bz, "magma_block")

    # four sealed lava falls behind iron grilles (north, east, south, west), magma vents between
    for k in range(4):
        def at(depth, side, y, block, k=k):
            v.r4_one(k, side, y, -depth, block)
        for side in range(-2, 3):
            for depth in range(13, 18):
                for y in range(-1, 12):
                    edge = abs(side) == 2 or depth == 17 or y in (-1, 11)
                    at(depth, side, y, "nether_bricks" if edge else "air")
        for side in (-1, 0, 1):
            for y in range(0, 11):
                at(13, side, y, "iron_bars")
            at(14, side, -1, "magma_block")
            at(15, side, -1, "magma_block")
            at(16, side, -1, "magma_block")
        at(15, 0, 10, "lava")
        at(14, 0, 10, "nether_bricks")
        at(16, 0, 10, "nether_bricks")
        at(15, -1, 10, "nether_bricks")
        at(15, 1, 10, "nether_bricks")
        at(13, 0, 11, "chiseled_polished_blackstone")
    for k in range(4):
        a = math.pi / 4 + k * math.pi / 2
        vx, vz = round(14.2 * math.cos(a)), round(14.2 * math.sin(a))
        for y in range(3, 7):
            v.set(vx, y, vz, "magma_block")

    # copper steam pipes running round the hall above the plinth
    v.cyl(7, 7, 13.9, "waxed_weathered_cut_copper", r_in=13.0)
    v.cyl(8, 8, 13.9, "waxed_exposed_copper_grate", r_in=13.0, where=lambda x, z: (x + z) % 3 == 0)

    # --- spectator gallery ----------------------------------------------------------------
    v.disc(9, 13.4, "polished_blackstone_bricks", r_in=11.9)
    v.cyl(10, 10, 12.4, "polished_blackstone_brick_wall", r_in=11.4)
    for x, z in kit.ring_points(8, 12.6, math.pi / 8):
        v.set(x, 8, z, "shroomlight")

    # --- vaulted ceiling with a chimney ----------------------------------------------------
    for i, r in enumerate((16.4, 15, 13.5, 12, 10.5, 9)):
        v.disc(13 + i, r, "deepslate_tiles", r_in=3.4)
        v.disc(13 + i, r, "polished_deepslate", r_in=r - 1.2)
    v.cyl(13, 19, 3.4, "air")
    v.cyl(13, 19, 4.4, "polished_blackstone", r_in=3.4)
    for x, z in kit.ring_points(8, 7.5):
        v.set(x, 15, z, "shroomlight")
        kit.chain(v, x, z, 14, 3, end=kit.lantern_hanging())
    for x, z in kit.ring_points(4, 11, math.pi / 4):
        v.set(x, 13, z, "magma_block")
    # crucible over the centre (far above the launch arcs)
    v.disc(13, 2.4, "netherite_block")
    v.disc(13, 1.4, "magma_block")
    v.set(0, 12, 0, "shroomlight")
    for x, z in ((2, 0), (-2, 0), (0, 2), (0, -2)):
        kit.chain(v, x, z, 18, 4)

    kit.connect(v)

    setup = {
        "id": "hot_potato_01", "game": "hot_potato",
        "bounds": (-12, -2, -12, 12, 10, 12),
        "spectator": (7, 10, -11),
        "circles": {"floor": FLOOR_R},
    }
    info = {
        "name": "The Crucible", "game_name": "Hot Potato",
        "tagline": "A foundry pit under the mountain. Pass the heat or melt with it.",
        "theme": "Underground magma furnace: blackstone, deepslate, weathered copper, lava falls behind iron grilles",
        "players": "2-20 (tight on purpose)",
        "enclosure": "Fully enclosed vault with a chimney",
        "description": (
            "A round foundry floor of polished blackstone, 23 blocks across, ringed by a two-block curb. The "
            "centre is a glowing shroomlight block inside a gilded cross - the block every player is stacked on "
            "before the GO launch - and eight warm terracotta spokes lead the eye straight to it. Behind the curb, "
            "eight lava falls pour down behind iron grilles between magma-veined buttresses, copper steam pipes "
            "circle the hall and a stepped vault closes over a crucible hanging above the centre."),
        "notes": [
            "Round, flat floor (radius 11) with no corners and no obstacles: passes and chases circulate freely.",
            "The curb (two solid blocks high) is the hard edge; the GO launch measures the floor and "
            "never throws anyone past it.",
            "All lava is behind iron bars and outside the curb; magma blocks are only used where players cannot stand.",
            "The crucible hangs 13 blocks up, far above any launch arc.",
        ],
        "setup_notes": [
            "Centre: the shroomlight block at the origin (players stack here).",
            "Playable region: the floor and curb up to 11 blocks high.",
            "Spectator spawn: the gallery on the north-east side, looking down.",
            "Hot Potato needs no extra points.",
        ],
        "plan_top": 2,
        "roof": 11,
    }
    return v, setup, info
