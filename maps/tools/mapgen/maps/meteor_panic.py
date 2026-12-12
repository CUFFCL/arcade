"""Meteor Panic - The Last Observatory: a shattered sky platform under a broken dome."""
import math

import kit
from volume import Volume

R = 16


def octagon_where(r):
    return lambda x, z: abs(x) <= r and abs(z) <= r and abs(x) + abs(z) <= round(r * 1.5)


def build():
    v = Volume(24, 14, 26, 24)

    # --- the platform: a thick slab of obsidian and basalt with a brass star chart --------------
    inside = octagon_where(R)
    for y in range(-13, -1):
        shrink = (y + 13) // 3                      # tapers downwards, like a broken chunk of sky
        r = max(5, R - 2 - shrink * 2)
        for x in range(-R - 1, R + 2):
            for z in range(-R - 1, R + 2):
                if abs(x) <= r and abs(z) <= r and abs(x) + abs(z) <= round(r * 1.5):
                    v.set(x, y, z, "blackstone" if (x * 7 + z * 13 + y) % 5 else "basalt")
    for x in range(-R - 1, R + 2):
        for z in range(-R - 1, R + 2):
            if inside(x, z):
                v.set(x, -1, z, "smooth_basalt" if (x + z) % 2 == 0 else "polished_basalt")
                v.set(x, -2, z, "blackstone")
    # outline: obsidian lip, flush
    for x in range(-R - 1, R + 2):
        for z in range(-R - 1, R + 2):
            if inside(x, z) and not (octagon_where(R - 1)(x, z)):
                v.set(x, -1, z, "obsidian")
    # astrolabe inlay (flush): concentric brass rings and a compass star
    v.disc(-1, 13.5, "waxed_cut_copper", r_in=12.6)
    v.disc(-1, 8.5, "waxed_cut_copper", r_in=7.6)
    v.disc(-1, 3.5, "gold_block", r_in=2.6)
    v.disc(-1, 1.5, "waxed_oxidized_cut_copper")
    v.set(0, -1, 0, "sea_lantern")
    for k in range(8):                                  # eight rays, alternating long and short
        a = k * math.pi / 4
        length = 12 if k % 2 == 0 else 9
        for r10 in range(35, length * 10, 5):
            r = r10 / 10
            x, z = round(r * math.cos(a)), round(r * math.sin(a))
            if v.get(x, -1, z) in ("minecraft:smooth_basalt", "minecraft:polished_basalt"):
                v.set(x, -1, z, "waxed_exposed_cut_copper")
    for k in range(4):
        v.r4_one(k, 0, -1, 14, "gilded_blackstone")     # cardinal markers
    # fractures: cracked blocks and a few holes that are only decoration at the rim
    for x, z in ((-12, 9), (-11, 10), (-11, 9), (13, -7), (12, -7), (12, -8), (6, 14), (-5, -14), (-5, -13), (4, -14)):
        if inside(x, z):
            v.set(x, -1, z, "cracked_deepslate_tiles")

    # --- ring of eight iron-and-brass braces holding the dome (outside the playfield) -----------
    for k in range(8):
        a = k * math.pi / 4 + math.pi / 8
        bx, bz = round(17.4 * math.cos(a)), round(17.4 * math.sin(a))
        kit.pillar(v, bx, bz, -1, 9, "polished_blackstone", cap="chiseled_polished_blackstone")
        v.set(bx, 4, bz, "waxed_cut_copper")
        v.set(bx, 5, bz, "waxed_cut_copper")
        v.set(bx, 10, bz, "waxed_lightning_rod[facing=up,powered=false,waterlogged=false]")

    # --- broken dome ribs: only above the north-west half, topping out unevenly ------------------
    for k in range(10):
        a = math.radians(95 + k * 18)                   # 95..257 degrees: the dome that is left
        broken = 18 - (k * 7) % 11
        for t in range(0, 91, 2):
            phi = math.radians(t)
            r = 17.4 * math.cos(phi)
            y = round(17.4 * math.sin(phi))
            if y > broken or y < 0:
                continue
            x, z = round(r * math.cos(a)), round(r * math.sin(a))
            v.set(x, y, z, "polished_blackstone" if k % 2 else "waxed_cut_copper")
            if y == broken or (t > 80):
                v.set(x, y + 1, z, "iron_chain[axis=y,waterlogged=false]")
    for y in (6, 11):                                    # ring beams where ribs survive
        for deg in range(95, 258, 3):
            r = 17.4 * math.cos(math.asin(y / 17.4))
            v.set(round(r * math.cos(math.radians(deg))), y, round(r * math.sin(math.radians(deg))), "polished_blackstone_bricks")

    # --- the telescope: a brass barrel pointing at the sky from the north edge ---------------------
    for i in range(14):
        x = round(-3 + i * 0.3)
        v.set(x, 6 + i // 2, -22 + i // 3, "waxed_copper_block")
        v.set(x + 1, 6 + i // 2, -22 + i // 3, "waxed_cut_copper")
        v.set(x, 5 + i // 2, -22 + i // 3, "waxed_cut_copper")
    v.box(-5, -1, -24, 5, 3, -19, "polished_blackstone_bricks")                     # telescope plinth
    v.box(-4, 4, -23, 4, 4, -20, "deepslate_tiles")
    v.set(0, 5, -21, "lodestone")
    for x, z in ((-3, -22), (3, -22), (-3, -20), (3, -20)):
        v.set(x, 5, z, "iron_bars")

    # --- spectator balcony: attached to the plinth, looking over the field -----------------------
    v.box(-4, 3, -19, 4, 3, -17, "polished_blackstone_bricks")
    for x in range(-4, 5):
        v.set(x, 4, -17, "iron_bars")
    v.set(-4, 4, -18, "iron_bars")
    v.set(4, 4, -18, "iron_bars")
    for y in range(0, 3):
        v.set(0, y, -18, "polished_blackstone_bricks")

    # --- floating shards around the platform with amethyst crystal seams -----------------------------
    shards = [(-21, 6, -3, 3), (20, 10, 6, 2), (-14, 14, 20, 2), (9, 4, -23, 2), (22, -8, -14, 3), (-22, -10, 14, 3),
              (14, 20, -16, 2), (-8, 18, -12, 1)]
    for x, y, z, r in shards:
        v.sphere(x, y, z, r, "blackstone")
        v.sphere(x, y + 1, z, max(1, r - 1), "basalt")
        v.set(x, y + r + 1, z, "amethyst_cluster[facing=up,waterlogged=false]")
        v.set(x + 1, y + r, z, "amethyst_block")

    # --- impact scars on the field: shallow scorches that are part of the floor ---------------------
    for cx, cz, r in ((7, 6, 2.5), (-8, -4, 2.5), (-3, 9, 2), (10, -8, 2)):
        v.disc(-1, r, "magma_block", cx=cx, cz=cz, where=lambda x, z, cx=cx, cz=cz: (x + z) % 2 == 0)
        v.disc(-1, r + 1, "blackstone", r_in=r, cx=cx, cz=cz)

    kit.connect(v)

    setup = {
        "id": "meteor_panic_01", "game": "meteor_panic",
        "bounds": (-R, -3, -R, R, 12, R),
        "spectator": (0, 4, -18),
        "circles": {"astrolabe": 13},
    }
    info = {
        "name": "The Last Observatory", "game_name": "Meteor Panic",
        "tagline": "They built it to watch the sky fall. It was always going to fall here.",
        "theme": "Doomsday observatory on a shattered sky platform: obsidian, basalt, brass, amethyst, a broken dome",
        "players": "2-30",
        "enclosure": "Partially enclosed: half a dome of ribs over the north-west, open sky elsewhere",
        "description": (
            "A 33-block octagonal slab of basalt and obsidian torn out of the world and left hanging, with a brass "
            "astrolabe inlaid flush in the floor. The north-west half still has the ribs of its dome (some topping "
            "out in snapped chains); the rest is open to a sky of floating amethyst-veined shards. A brass "
            "telescope on its plinth points hopefully upwards from the north edge, from where spectators watch "
            "the field, and scorched impact scars from earlier meteors dot the floor."),
        "notes": [
            "The whole field is one flat, unbroken basalt floor: Meteor Panic samples it for impact markers, so "
            "there are no steps, walls or overhangs on it (the dome ribs stand outside the field or far overhead).",
            "Dark floor with bright brass inlay makes the red ground marker and the orange impact flare read clearly.",
            "Cracked tiles and scars are flush decoration; magma-scar patches are scorched floor, not hazards.",
            "The shattered edge drops away under the platform; players are put back at the lip.",
        ],
        "setup_notes": [
            "Centre: the sea lantern at the middle of the astrolabe.",
            "Playable region: the octagon's bounding square, up to 12 blocks high.",
            "Spectator spawn: the balcony on the telescope plinth, north.",
            "Meteor Panic needs no extra points.",
        ],
        "roof": 18,
        "plan_top": 1,
    }
    return v, setup, info
