"""Simon Says - The Command Theatre: a sinister trial hall with a watching idol."""
import math

import kit
from volume import Volume

H = 14                  # playable half size
W = 20                  # hall half size
TOP = 15


def build():
    v = Volume(W + 2, 4, TOP + 3, W + 2)

    # --- shell ---------------------------------------------------------------------------
    v.box(-W - 1, -4, -W - 1, W + 1, TOP + 1, W + 1, "polished_blackstone")
    v.box(-W, 0, -W, W, TOP, W, "air")

    # --- stage floor: black marble, gold circuit lines, four colour zones -----------------------
    for x in range(-H, H + 1):
        for z in range(-H, H + 1):
            v.set(x, -1, z, "polished_blackstone" if (x + z) % 2 == 0 else "polished_blackstone_bricks")
    # the command circle (flush): gold ring radius 4 and an inner ring
    v.disc(-1, 4.5, "gold_block", r_in=3.6)
    v.disc(-1, 3.0, "black_concrete")
    v.disc(-1, 1.5, "red_concrete", r_in=0.8)
    v.set(0, -1, 0, "ochre_froglight")
    for k in range(4):                                       # gold spokes to the zones
        for t in range(5, 8):
            v.r4_one(k, t, -1, 0, "gilded_blackstone")
    # the four colour zones (5x5): bounds 8..12 like the plugin's own test layout
    zones = [("red", 1, 1, "red"), ("blue", -1, 1, "blue"), ("green", -1, -1, "lime"), ("yellow", 1, -1, "yellow")]
    regions = {}
    for key, sx, sz, dye in zones:
        x1, x2 = sorted((sx * 8, sx * 12))
        z1, z2 = sorted((sz * 8, sz * 12))
        v.box(x1, -1, z1, x2, -1, z2, f"{dye}_concrete")
        v.set(sx * 10, -1, sz * 10, f"{dye}_stained_glass")
        for x in range(x1 - 1, x2 + 2):
            for z in range(z1 - 1, z2 + 2):
                if v.get(x, -1, z) in ("minecraft:polished_blackstone", "minecraft:polished_blackstone_bricks") and \
                        (x in (x1 - 1, x2 + 1) or z in (z1 - 1, z2 + 1)):
                    v.set(x, -1, z, "gilded_blackstone")
        regions[f"tile_{key}"] = [[x1, -1, z1, x2, -1, z2]]
    # outer edge: a gold lip, then a low rail between stage and gallery
    for x in range(-H - 1, H + 2):
        for z in range(-H - 1, H + 2):
            if max(abs(x), abs(z)) == H + 1:
                v.set(x, -1, z, "gold_block")
                v.set(x, 0, z, "polished_blackstone_brick_wall")

    # --- gallery tiers on the east and west: three rows of dark seats behind the rail ---------------
    for sx in (-1, 1):
        for row in range(3):
            x = sx * (H + 3 + row)
            for z in range(-H, H + 1):
                for y in range(-1, row + 1):
                    v.set(x, y, z, "polished_blackstone_bricks")
                if z % 2 == 0:
                    v.set(x, row + 1, z, kit.stairs("crimson", "west" if sx > 0 else "east"))
        for z in range(-H, H + 1):
            v.set(sx * (H + 2), -1, z, "polished_blackstone")

    # --- walls: black piers, red velvet between them, gold trim ---------------------------------------
    for y in range(0, TOP + 1):
        for t in range(-W, W + 1):
            pier = t % 5 == 0
            for wall in range(4):
                if y == 0 or y == 7 or y == TOP - 1:
                    block = "gold_block" if y != 0 else "polished_blackstone_bricks"
                elif pier:
                    block = "polished_blackstone" if y < TOP - 2 else "chiseled_polished_blackstone"
                else:
                    block = "red_nether_bricks" if y % 2 else "nether_bricks"
                    if 3 <= y <= 5:
                        block = "red_nether_bricks"
                v.r4_one(wall, t, y, -W, block)
    # pier candles
    for t in range(-W + 5, W, 5):
        for wall in range(4):
            v.r4_one(wall, t, 2, -W + 1, "polished_blackstone_bricks")          # bracket the candles stand on
            v.r4_one(wall, t, 3, -W + 1, "black_candle[candles=4,lit=true,waterlogged=false]")
    # tall arched windows are blind: tinted glass with a warm glow behind
    for t in range(-W + 2, W, 5):
        for wall in range(4):
            for y in range(9, 13):
                v.r4_one(wall, t, y, -W, "tinted_glass")
            for y in range(9, 13):
                v.r4_one(wall, t, y, -W - 1, "ochre_froglight")

    # --- the idol: Simon's face on the north wall ---------------------------------------------------------
    v.box(-5, 0, -W, 5, 12, -W + 2, "polished_blackstone")
    for y in range(1, 12):
        for x in range(-4, 5):
            v.set(x, y, -W + 2, "obsidian" if abs(x) > 3 or y in (1, 11) else "polished_blackstone")
    for x in (-3, -2, 2, 3):                                        # eyes: two slits each, burning red
        v.set(x, 7, -W + 2, "red_stained_glass")
        v.set(x, 7, -W + 1, "shroomlight")
        v.set(x, 6, -W + 2, "shroomlight" if x in (-2, 2) else "red_stained_glass")
    v.box(-2, 3, -W + 2, 2, 4, -W + 2, "gold_block")                    # the grin: a slab of gold teeth
    for x in range(-2, 3, 2):
        v.set(x, 3, -W + 2, "black_concrete")
    v.set(0, 10, -W + 2, "gold_block")                               # crown point
    for x in (-3, 3):
        v.set(x, 10, -W + 2, "gold_block")
        v.set(x, 11, -W + 2, "gold_block")

    # --- ceiling: coffered, with chandeliers on chains ---------------------------------------------------------
    for x in range(-W, W + 1):
        for z in range(-W, W + 1):
            v.set(x, TOP, z, "deepslate_tiles" if (x % 5 and z % 5) else "polished_blackstone")
    for x in (-10, 0, 10):
        for z in (-10, 0, 10):
            if (x, z) == (0, 0):
                continue
            kit.chain(v, x, z, TOP - 1, 5)
            v.set(x, TOP - 6, z, "gold_block")
            v.set(x, TOP - 7, z, "lantern[hanging=true,waterlogged=false]")
            for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                v.set(x + dx, TOP - 6, z + dz, "gold_block")
                v.set(x + dx, TOP - 5, z + dz, "candle[candles=4,lit=true,waterlogged=false]")
    # four spotlights on the circle
    for x, z in ((4, 4), (-4, 4), (4, -4), (-4, -4)):
        v.set(x, TOP - 1, z, "sea_lantern")

    # --- observation box for spectators: north gallery above the idol's shoulders ----------------------------------
    v.box(-8, 5, -W + 3, 8, 5, -W + 6, "polished_blackstone_bricks")
    for x in range(-8, 9):
        v.set(x, 6, -W + 6, "iron_bars")
    for y in range(0, 5):
        for x in (-8, 8):
            v.set(x, y, -W + 3, "polished_blackstone")

    kit.connect(v)

    setup = {
        "id": "simon_says_01", "game": "simon_says",
        "bounds": (-H, -2, -H, H, 12, H),
        "spectator": (0, 6, -W + 4),
        "regions": regions,
        "points": {"simon": [(0, 7, 0)]},
        "options": {"circle-radius": 4.0},
        "circles": {"command circle": 4},
    }
    info = {
        "name": "The Command Theatre", "game_name": "Simon Says",
        "tagline": "Simon will see you now.",
        "theme": "Sinister theatre hall: black marble, red velvet, gold trim, candlelight, a watching idol",
        "players": "2-40",
        "enclosure": "Fully enclosed hall with a coffered ceiling",
        "description": (
            "A 29×29 black-marble stage under chandeliers, in a red-and-gold hall like an opera house that "
            "doubles as a court. A gold command circle is inlaid in the middle with a red heart; four gold-framed "
            "5×5 zones in red, blue, green and yellow sit at the corners. Three rows of crimson seats rise behind "
            "rails on either side, and on the north wall Simon's idol stares down - a face of obsidian and gold "
            "with burning red eyes. Spectators watch from a box above his shoulders."),
        "notes": [
            "The stage is one flat, even surface of dark marble: the four bright zones and the gold circle are the "
            "only colour, so every command target is obvious.",
            "The gold lip and low rail make the edge unmistakable; the seats are behind the rail and out of reach.",
            "Simon floats seven blocks over the centre, in the middle of the hall and in front of the idol's gaze.",
            "Candles and lanterns are overhead only: nothing on the floor can hide a player or a marker.",
        ],
        "setup_notes": [
            "Colour zones: RED, BLUE, GREEN, YELLOW tiles (regions in `setup.yml`); circle radius 4 (`options`).",
            "Simon position: 7 blocks above the centre (optional - this is also the default).",
            "Spectator spawn: the observation box on the north wall.",
        ],
        "roof": 14,
        "plan_top": 1,
    }
    return v, setup, info
