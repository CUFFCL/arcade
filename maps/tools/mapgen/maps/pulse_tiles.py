"""Pulse Tiles - Prism Lab 03: a white test chamber with a colour-coded drop floor."""
import kit
from volume import Volume

# (setup key, concrete colour, glass colour), the plugin's eight colours: GREEN is lime, PURPLE magenta and
# CYAN light blue (purple and cyan concrete are too close to blue to tell apart at a glance)
COLORS = [("red", "red", "red"), ("blue", "blue", "blue"), ("green", "lime", "lime"),
          ("yellow", "yellow", "yellow"), ("purple", "magenta", "magenta"), ("orange", "orange", "orange"),
          ("cyan", "light_blue", "light_blue"), ("white", "white", "white")]
TILE = 5
GRID = 5
HALF = TILE * GRID // 2          # 12: tiles cover -12..12


def build():
    v = Volume(18, 17, 14, 21)
    inner = HALF + 1              # walls at |x|, |z| = 13
    top = 11                      # ceiling height

    # --- shell ---------------------------------------------------------------------------
    v.box(-inner - 2, -17, -inner - 2, inner + 2, top + 2, inner + 2, "white_concrete")
    v.box(-inner, -16, -inner, inner, top, inner, "air")
    # pit below the floor: dark, with light strips falling away
    v.box(-inner, -16, -inner, inner, -16, inner, "gray_concrete")
    v.box(-inner - 1, -15, -inner - 1, inner + 1, -2, inner + 1, "light_gray_concrete", hollow=False)
    v.box(-inner, -15, -inner, inner, -2, inner, "air")
    for y in range(-15, -1):
        for k in range(-12, 13, 4):
            for wall in (-inner - 1, inner + 1):
                v.set(k, y, wall, "gray_concrete" if y % 2 else "sea_lantern")
                v.set(wall, y, k, "gray_concrete" if y % 2 else "sea_lantern")

    # --- the tile floor ---------------------------------------------------------------------
    regions = {}
    for row in range(GRID):
        for col in range(GRID):
            # eight colours over 25 tiles: +1 along a row and +3 down a column, so no two touching tiles
            # (sides or corners) share a colour and every colour appears three or four times, spread out
            key, dye, glass = COLORS[(row * 3 + col) % len(COLORS)]
            x0, z0 = -HALF + col * TILE, -HALF + row * TILE
            v.box(x0, -1, z0, x0 + TILE - 1, -1, z0 + TILE - 1, f"{dye}_concrete")
            v.set(x0 + 2, -1, z0 + 2, f"{dye}_stained_glass")       # the gem in the middle of each tile
            regions.setdefault(f"tile_{key}", []).append([x0, -1, z0, x0 + TILE - 1, -1, z0 + TILE - 1])

    # --- walls: quartz panels, light strips, a colour band at eye height ----------------------
    for side in range(4):
        for t in range(-inner, inner + 1):
            for y in range(-1, top + 1):
                block = "smooth_quartz"
                if y == -1:
                    block = "light_gray_concrete"
                elif t % 5 == 0 and y >= 0:
                    block = "quartz_pillar[axis=y]"
                elif t % 5 == 2 and 1 <= y <= 9:
                    block = "white_stained_glass" if y % 4 else "sea_lantern"
                elif y == 3:
                    key, dye, glass = COLORS[((t + 12) // 5) % len(COLORS)]
                    block = f"{dye}_concrete"
                elif y == top:
                    block = "quartz_bricks"
                v.r4_one(side, t, y, -inner - 1, block)

    # observation gallery on the north side behind a tinted window
    v.box(-8, 5, -inner - 6, 8, 10, -inner - 2, "white_concrete")
    v.box(-7, 6, -inner - 5, 7, 9, -inner - 1, "air")
    v.box(-7, 5, -inner - 5, 7, 5, -inner - 1, "light_gray_concrete")
    v.box(-7, 6, -inner - 1, 7, 9, -inner - 1, "light_blue_stained_glass")
    for x in (-6, -3, 0, 3, 6):
        v.set(x, 10, -inner - 3, "sea_lantern")
    v.box(-7, 6, -inner - 2, 7, 6, -inner - 2, "light_gray_concrete")

    # --- ceiling: light grid with a colour ring ------------------------------------------------
    v.box(-inner, top, -inner, inner, top, inner, "smooth_quartz")
    for x in range(-inner, inner + 1):
        for z in range(-inner, inner + 1):
            if x % 5 == 0 and z % 5 == 0:
                v.set(x, top, z, "sea_lantern")
            elif x % 5 == 0 or z % 5 == 0:
                v.set(x, top, z, "white_stained_glass")
    v.box(-inner, top + 1, -inner, inner, top + 1, inner, "sea_lantern")
    for i, (key, dye, glass) in enumerate(COLORS):
        v.set(-7 + 2 * i, top, 0, f"{glass}_stained_glass")

    kit.connect(v)

    setup = {
        "id": "pulse_tiles_01", "game": "pulse_tiles",
        "bounds": (-HALF, -3, -HALF, HALF, 9, HALF),
        "spectator": (0, 6, -inner - 3),
        "regions": regions,
    }
    info = {
        "name": "Prism Lab 03", "game_name": "Pulse Tiles",
        "tagline": "Test subjects will stand on the announced colour. Results are final.",
        "theme": "High-tech colour test chamber: white quartz panels, light strips, a floor of colour tiles over a lit pit",
        "players": "2-25",
        "enclosure": "Fully enclosed indoor chamber",
        "description": (
            "A clean white chamber whose whole floor is the game: 25 tiles of 5×5 concrete in all eight colours "
            "(red, blue, green, yellow, purple, orange, cyan, white), laid so that no two touching tiles share a "
            "colour and every colour appears three or four times across the floor - nobody is ever more than a "
            "few steps from a safe tile. A stained-glass gem marks the middle "
            "of each tile. Below the floor there is nothing but a pit lined with falling light strips. Quartz "
            "walls with light columns carry a colour band at eye height; a lit ceiling grid shows the eight colours "
            "over the centre, and observers watch through a tinted window."),
        "notes": [
            "No walkway, no grout lines: every floor block belongs to a tile, so the floor reads instantly from any "
            "angle and nobody can stand on an \"in between\" block.",
            "Tiles touch the walls; there is no ledge to hide on.",
            "The pit is 14 blocks deep; falling players leave the playable region two blocks below the floor.",
            "Black concrete is not used anywhere (the final pulse blacks out tiles in black).",
        ],
        "setup_notes": [
            "All eight colour steps (RED, BLUE, GREEN, YELLOW, PURPLE, ORANGE, CYAN, WHITE) with three or four "
            "5×5 tiles each - the regions in `setup.yml`. PURPLE tiles are magenta concrete and CYAN tiles light "
            "blue concrete, the blocks the plugin uses for those colours.",
            "Centre: the gem in the middle tile.",
            "Spectator spawn: the observation gallery behind the north window.",
        ],
        "roof": 10,
        "plan_top": 0,
    }
    return v, setup, info
