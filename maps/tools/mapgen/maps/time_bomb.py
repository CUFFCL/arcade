"""Time Bomb - The Chrono Vault: a clockwork time vault with routes between brass towers."""
import math

import kit
from volume import Volume

H = 16                  # playable half size
W = 19                  # room half size
TOP = 15


def in_oct(x, z, r):
    return abs(x) <= r and abs(z) <= r and abs(x) + abs(z) <= round(r * 1.5)


def build():
    v = Volume(W + 2, 5, TOP + 3, W + 2)

    # --- shell -------------------------------------------------------------------------------
    v.box(-W - 1, -5, -W - 1, W + 1, TOP + 1, W + 1, "deepslate_bricks")
    v.box(-W, 0, -W, W, TOP, W, "air")
    # octagonal room: fill the corners with solid wall
    for x in range(-W, W + 1):
        for z in range(-W, W + 1):
            if abs(x) + abs(z) > round(W * 1.5):
                for y in range(0, TOP + 1):
                    v.set(x, y, z, "deepslate_bricks")

    # --- floor: dark prismarine mosaic with a gold-and-copper central gear and hour studs -------------------------
    for x in range(-W, W + 1):
        for z in range(-W, W + 1):
            if in_oct(x, z, W):
                v.set(x, -1, z, "dark_prismarine" if (x + z) % 2 else "polished_deepslate")
    v.disc(-1, 15.5, "waxed_oxidized_cut_copper", r_in=14.6)          # outer ring
    v.disc(-1, 11.5, "gold_block", r_in=10.8)                            # route ring
    for k in range(12):                                                  # hour studs on the outer ring
        a = k * math.pi / 6
        v.set(round(13.2 * math.cos(a)), -1, round(13.2 * math.sin(a)), "gold_block" if k % 3 == 0 else "waxed_cut_copper")
    # the gear (flush): twelve teeth, a copper body and a gold hub
    for x in range(-8, 9):
        for z in range(-8, 9):
            d = math.hypot(x, z)
            a = math.atan2(z, x)
            tooth = 7.4 + (0.9 if math.cos(a * 12) > 0 else 0)
            if d <= tooth and d >= 4.2:
                v.set(x, -1, z, "waxed_cut_copper" if d < 6.2 else "waxed_exposed_cut_copper")
    v.disc(-1, 4.5, "gold_block", r_in=3.6)
    v.disc(-1, 2.5, "polished_blackstone")
    v.disc(-1, 1.5, "waxed_copper_block")
    v.set(0, -1, 0, "sea_lantern")
    # spokes of the route cross (flush gold lines): the four main routes into the centre
    for k in range(4):
        for t in range(8, 15):
            v.r4_one(k, 0, -1, t, "gold_block" if t % 2 else "waxed_cut_copper")
    # lip: copper and a low sill so the region edge is clear
    for x in range(-H - 1, H + 2):
        for z in range(-H - 1, H + 2):
            if in_oct(x, z, H + 1) and not in_oct(x, z, H):
                v.set(x, -1, z, "waxed_copper_block")
                v.set(x, 0, z, "polished_deepslate_wall")

    # --- the four brass towers (cover and route markers) ------------------------------------------------------------------
    for sx in (-1, 1):
        for sz in (-1, 1):
            for dx in (0, 1):
                for dz in (0, 1):
                    x, z = sx * 9 + (dx if sx > 0 else -dx), sz * 9 + (dz if sz > 0 else -dz)
                    for y in range(0, 6):
                        v.set(x, y, z, "waxed_exposed_cut_copper" if y % 2 == 0 else "waxed_cut_copper")
                    v.set(x, 6, z, "gold_block")
            cx, cz = sx * 9 + (0.5 * sx), sz * 9 + (0.5 * sz)
            v.set(round(cx), 7, round(cz), "ochre_froglight")
            v.set(round(cx + sx * 0.5), 7, round(cz + sz * 0.5), "ochre_froglight")

    # --- walls: gear reliefs, copper bands, deepslate pilasters --------------------------------------------------------------------
    for y in range(0, TOP + 1):
        for t in range(-W, W + 1):
            for wall in range(4):
                block = "deepslate_bricks"
                if y in (0, 7, TOP - 1):
                    block = "waxed_cut_copper"
                elif t % 6 == 0:
                    block = "polished_deepslate"
                elif y in (3, 4) and t % 6 in (2, 3, 4):
                    block = "dark_prismarine" if y == 3 else "prismarine_bricks"
                elif y in (9, 10, 11) and t % 6 in (2, 3, 4):
                    block = "tinted_glass" if (t % 6 == 3 and y == 10) else "deepslate_tiles"
                v.r4_one(wall, t, y, -W, block)
    for t in range(-W + 3, W, 6):
        for wall in range(4):
            v.r4_one(wall, t, 10, -W - 1, "ochre_froglight")
            v.r4_one(wall, t, 2, -W + 1, "polished_deepslate")                  # bracket the lantern stands on
            v.r4_one(wall, t, 3, -W + 1, "lantern[hanging=false,waterlogged=false]")

    # --- the great clock face on the north wall ------------------------------------------------------------------------------------------
    cz = -W + 1
    cy = 9
    for t in range(0, 360, 3):
        a = math.radians(t)
        v.set(round(7 * math.cos(a)), cy + round(7 * math.sin(a)), cz, "gold_block")
    for k in range(12):                                                  # hour markers
        a = math.radians(k * 30)
        v.set(round(5.5 * math.cos(a)), cy + round(5.5 * math.sin(a)), cz, "ochre_froglight" if k % 3 == 0 else "waxed_cut_copper")
    for x in range(-6, 7):
        for y in range(cy - 6, cy + 7):
            if math.hypot(x, y - cy) <= 6.4 and v.get(x, y, cz) == "minecraft:air":
                v.set(x, y, cz, "polished_blackstone")
    v.line(0, cy, cz, -3, cy + 4, cz, "gold_block")              # hour hand
    v.line(0, cy, cz, 5, cy - 2, cz, "gold_block")              # minute hand (ten past ten...)
    v.set(0, cy, cz, "ochre_froglight")
    v.set(0, cy, cz - 1, "sea_lantern")

    # --- ceiling: an overhead gear ring, pendulum and chains (all above y+9; the plugin's clock display floats at y+6) ----------
    for x in range(-W, W + 1):
        for z in range(-W, W + 1):
            v.set(x, TOP, z, "deepslate_tiles")
    for y in (TOP - 3, TOP - 4):
        v.disc(y, 8.4, "waxed_exposed_cut_copper", r_in=6.4)
    for k in range(12):
        a = k * math.pi / 6
        v.set(round(9.4 * math.cos(a)), TOP - 3, round(9.4 * math.sin(a)), "waxed_copper_block")
        v.set(round(9.4 * math.cos(a)), TOP - 4, round(9.4 * math.sin(a)), "waxed_copper_block")
    for k in range(4):
        a = k * math.pi / 2 + math.pi / 4
        for t in range(0, 7):
            v.set(round(t * math.cos(a)), TOP - 3, round(t * math.sin(a)), "waxed_cut_copper")
    for y in range(TOP - 5, TOP - 1):
        v.set(0, y, 0, "iron_chain[axis=y,waterlogged=false]")
    v.sphere(0, TOP - 7, 0, 1.8, "gold_block")
    v.sphere(0, TOP - 7, 0, 1.0, "sea_lantern")
    for x in (-10, 10):
        for z in (-10, 10):
            kit.chain(v, x, z, TOP - 1, 4, end="lantern[hanging=true,waterlogged=false]")

    # --- spectator gallery under the clock face -------------------------------------------------------------------------------------------------
    v.box(-8, 4, -W, 8, 4, -W + 3, "polished_deepslate")
    for x in range(-8, 9):
        v.set(x, 5, -W + 3, "iron_bars")
    for y in range(0, 4):
        for x in (-8, 8):
            v.set(x, y, -W + 2, "polished_deepslate")

    kit.connect(v)

    # --- fragment spots: routes of time pickups, symmetrical ---------------------------------------------------
    spots = []
    for k in range(8):                                                   # route ring
        a = k * math.pi / 4 + math.pi / 8
        spots.append((round(11 * math.cos(a)), 0, round(11 * math.sin(a))))
    for k in range(4):                                                   # spokes
        a = k * math.pi / 2
        spots.append((round(6 * math.cos(a)), 0, round(6 * math.sin(a))))
        spots.append((round(14 * math.cos(a)), 0, round(14 * math.sin(a))))
    for k in range(4):                                                   # the gear's diagonals
        a = k * math.pi / 2 + math.pi / 4
        spots.append((round(5 * math.cos(a)), 0, round(5 * math.sin(a))))
    for sx in (-1, 1):                                                   # either side of every tower
        for sz in (-1, 1):
            spots.append((sx * 6, 0, sz * 12))
            spots.append((sx * 12, 0, sz * 6))
    spots = list(dict.fromkeys(spots))

    def fragment_check(vol):
        problems = []
        for p in spots:
            if math.hypot(p[0], p[2]) > 15.5 or not in_oct(p[0], p[2], H):
                problems.append(f"fragment spot {p} outside the floor")
        return problems

    setup = {
        "id": "time_bomb_01", "game": "time_bomb",
        "bounds": (-H, -2, -H, H, 12, H),
        "spectator": (0, 5, -W + 2),
        "points": {"fragments": spots},
        "checks": [fragment_check],
        "circles": {"route ring": 11},
    }
    info = {
        "name": "The Chrono Vault", "game_name": "Time Bomb",
        "tagline": "Every second you hold is one someone else wants.",
        "theme": "Time vault: dark prismarine and deepslate, copper clockwork, gold, an overhead gear and a great clock face",
        "players": "2-30",
        "enclosure": "Fully enclosed octagonal vault",
        "description": (
            "A vault built inside a clock. The floor is a dark prismarine mosaic with a flush copper-and-gold gear "
            "in the middle, a gold route ring around it and a verdigris outer ring studded with twelve hour "
            "marks. Four brass towers stand on the diagonals as cover and landmarks, four gold spokes run to the "
            "walls, and a great clock face (stuck at ten past ten) hangs over the north gallery where spectators watch. "
            "Overhead a gear ring and a gold pendulum bob turn above the bomb clock."),
        "notes": [
            "Routes: the gold ring (r=11) is the fast lane, the four gold spokes cut through to the gear in the middle, "
            "and the verdigris outer ring is the long way round behind the towers.",
            f"{len(spots)} fragment spots on the routes (ring, spokes, gear diagonals, both sides of every tower), mirrored so no corner is richer.",
            "The towers are 2×2 and six blocks high: enough to break line of sight while chasing, never enough to trap.",
            "The plugin's bomb clock hovers six blocks over the centre; the gear and pendulum sit at y+11 and above.",
        ],
        "setup_notes": [
            f"Fragment spots: the {len(spots)} points in `setup.yml` (optional; without them fragments appear anywhere on the floor).",
            "Centre: the sea lantern in the gear's hub.",
            "Spectator spawn: the gallery under the clock face on the north wall.",
        ],
        "roof": 13,
        "plan_top": 2,
    }
    return v, setup, info
