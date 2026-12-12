"""Void Gaze - The Unblinking Sanctum: a forbidden temple built around a watching eye."""
import math

import kit
from volume import Volume

H = 15
W = 19
TOP = 17
EYE_Y = 8


def build():
    v = Volume(W + 2, 4, TOP + 3, W + 2)

    # --- shell and floor ---------------------------------------------------------------------
    v.box(-W - 1, -4, -W - 1, W + 1, TOP + 1, W + 1, "blackstone")
    v.box(-W, 0, -W, W, TOP, W, "air")
    for x in range(-W, W + 1):
        for z in range(-W, W + 1):
            v.set(x, -1, z, "deepslate_tiles" if (x + z) % 2 == 0 else "polished_deepslate")
    # concentric sigils in the floor (flush): a violet ring and radial lines under the eye
    v.disc(-1, 12.5, "obsidian", r_in=11.6)
    v.disc(-1, 7.5, "crying_obsidian", r_in=6.6)
    v.disc(-1, 3.5, "obsidian")
    v.disc(-1, 2.5, "purple_stained_glass")
    v.disc(-2, 3.5, "sea_lantern")
    v.set(0, -1, 0, "sea_lantern")
    for k in range(8):
        a = k * math.pi / 4 + math.pi / 8
        for r10 in range(40, 120, 4):
            r = r10 / 10
            x, z = round(r * math.cos(a)), round(r * math.sin(a))
            if v.get(x, -1, z) in ("minecraft:deepslate_tiles", "minecraft:polished_deepslate"):
                v.set(x, -1, z, "amethyst_block" if r10 % 8 == 0 else "polished_blackstone")
    # outer edge: obsidian band so the region reads clearly
    for x in range(-H - 1, H + 2):
        for z in range(-H - 1, H + 2):
            if max(abs(x), abs(z)) == H + 1:
                v.set(x, -1, z, "obsidian")
                v.set(x, 0, z, "polished_blackstone_wall")

    # --- cover: tall obelisks and walls; every piece is 4+ high so it hides a standing player ------
    # 1. four great obelisks at the diagonals (3x3 base tapering)
    for sx in (-1, 1):
        for sz in (-1, 1):
            cx, cz = sx * 8, sz * 8
            for y in range(0, 6):
                half = 1 if y < 4 else 0
                for dx in range(-half, half + 1):
                    for dz in range(-half, half + 1):
                        v.set(cx + dx, y, cz + dz, "polished_blackstone_bricks" if y % 2 else "chiseled_polished_blackstone")
            v.set(cx, 6, cz, "amethyst_cluster[facing=up,waterlogged=false]")
            for dx, dz in ((1, 1), (-1, 1), (1, -1), (-1, -1)):
                v.set(cx + dx, 0, cz + dz, "crying_obsidian")
    # 2. four curved shield walls on the cardinal axes (5 wide, 4 high, with a window slit)
    for k in range(4):
        for t in range(-2, 3):
            for y in range(0, 4):
                block = "deepslate_bricks"
                if y == 3:
                    block = "polished_deepslate"
                if t == 0 and y in (1, 2):
                    block = "purple_stained_glass"
                v.r4_one(k, t, y, -11, block)
        for y in range(0, 4):
            v.r4_one(k, -3, y, -10, "deepslate_bricks")
            v.r4_one(k, 3, y, -10, "deepslate_bricks")
        v.r4_one(k, 0, 4, -11, "soul_lantern[hanging=false,waterlogged=false]")
    # 3. an inner ring of eight thin pillars (peek cover)
    for k in range(8):
        a = k * math.pi / 4
        px, pz = round(5 * math.cos(a)), round(5 * math.sin(a))
        kit.pillar(v, px, pz, 0, 3, "polished_blackstone", cap="chiseled_polished_blackstone")
        v.set(px, 4, pz, "end_rod[facing=up]")

    # --- walls: tall gothic bays with purple glass, ribs in crying obsidian ------------------------------
    for y in range(0, TOP + 1):
        for t in range(-W, W + 1):
            bay = t % 6 == 0
            for wall in range(4):
                block = "deepslate_bricks"
                if bay:
                    block = "polished_blackstone" if y < TOP - 3 else "crying_obsidian"
                elif 5 <= y <= 12 and abs((t % 6) - 3) <= 1 and (abs((t % 6) - 3) == 0 or y <= 10):
                    block = "purple_stained_glass"
                elif y in (0, 4):
                    block = "polished_blackstone_bricks"
                v.r4_one(wall, t, y, -W, block)
                if block == "purple_stained_glass":
                    v.r4_one(wall, t, y, -W - 1, "sea_lantern")
    for t in range(-W + 3, W, 6):
        for wall in range(4):
            v.r4_one(wall, t, 2, -W + 1, "polished_blackstone_bricks")          # bracket the lantern stands on
            v.r4_one(wall, t, 3, -W + 1, "soul_lantern[hanging=false,waterlogged=false]")

    # --- the great eye mural on the north wall: sclera, iris, pupil -----------------------------------
    cx, cy, z0 = 0, 9, -W + 1
    for x in range(-8, 9):
        for y in range(5, 14):
            d = (x / 8.0) ** 2 + ((y - cy) / 4.0) ** 2
            if d <= 1.0:
                block = "calcite"
                if d > 0.78:
                    block = "obsidian"
                elif math.hypot(x / 1.0, (y - cy) * 1.4) <= 4.8:
                    block = "amethyst_block"
                    if math.hypot(x, (y - cy) * 1.4) <= 2.6:
                        block = "black_concrete"
                v.set(x, y, z0, block)
    v.set(-1, cy + 1, z0, "end_rod[facing=south]")
    # lashes
    for x in range(-7, 8, 2):
        v.set(x, 14 if abs(x) < 5 else 13, z0, "obsidian")

    # --- the eye itself: a socket and chains at the plugin's eye position (kept clear of cover) ---------------------
    v.cyl(TOP - 3, TOP - 1, 4.4, "crying_obsidian", r_in=2.6)
    v.disc(TOP, 4.4, "obsidian")
    for k in range(4):
        a = k * math.pi / 2 + math.pi / 4
        kit.chain(v, round(3.5 * math.cos(a)), round(3.5 * math.sin(a)), TOP - 4, 3)
        v.set(round(3.5 * math.cos(a)), TOP - 7, round(3.5 * math.sin(a)), "amethyst_block")
        v.set(round(3.5 * math.cos(a)), TOP - 8, round(3.5 * math.sin(a)), "amethyst_cluster[facing=down,waterlogged=false]")
    # a flat halo above the eye (nothing at or below eye height near it)
    v.disc(EYE_Y + 3, 4.4, "polished_blackstone", r_in=3.5)

    # --- vaulted ceiling with ribs -------------------------------------------------------------------------------
    for x in range(-W, W + 1):
        for z in range(-W, W + 1):
            v.set(x, TOP, z, "deepslate_tiles")
    for t in range(-W, W + 1, 6):
        for z in range(-W, W + 1):
            v.set(t, TOP - 1, z, "crying_obsidian" if abs(z) % 6 == 0 else "polished_blackstone")
            v.set(z, TOP - 1, t, "crying_obsidian" if abs(z) % 6 == 0 else "polished_blackstone")

    # --- spectator niche: north-east corner balcony over the floor ---------------------------------------------------------
    v.box(-5, 5, -W, 5, 5, -W + 3, "polished_blackstone_bricks")
    for x in range(-5, 6):
        v.set(x, 6, -W + 3, "iron_bars")
    for y in range(0, 5):
        for x in (-5, 5):
            v.set(x, y, -W + 2, "polished_blackstone")

    kit.connect(v)

    def sight_check(vol):
        """Rays from the eye to head and chest of every floor cell: only designated cover (y <= 6) may block,
        and cover must hide a meaningful but not overwhelming share of the floor, evenly across quadrants."""
        problems, seen, total = [], {}, {}
        for x in range(-H + 1, H):
            for z in range(-H + 1, H):
                if not vol.is_air(x, 0, z) or vol.is_air(x, -1, z):
                    continue
                hidden = True
                for h in (1.6, 1.0):
                    n, ok = 64, True
                    for i in range(1, n):
                        t = i / n
                        px, py, pz = t * (x + 0.5), EYE_Y + t * (h - EYE_Y), t * (z + 0.5)
                        bx, by, bz = int(px // 1), int(py // 1), int(pz // 1)
                        if (bx, bz) == (x, z) and by <= 2:
                            continue
                        if not vol.is_air(bx, by, bz):
                            ok = False
                            if by > 6:
                                problems.append(f"decoration at {bx},{by},{bz} blocks the eye's view of {x},{z}")
                            break
                    if ok:
                        hidden = False
                q = (x > 0, z > 0)
                total[q] = total.get(q, 0) + 1
                seen[q] = seen.get(q, 0) + (0 if hidden else 1)
        share = sum(seen.values()) / sum(total.values())
        if not 0.5 <= share <= 0.9:
            problems.append(f"{share:.0%} of the floor is visible from the eye (want 50-90%)")
        quads = [seen[q] / total[q] for q in total]
        if max(quads) - min(quads) > 0.03:
            problems.append(f"quadrants differ in exposure: {quads}")
        print(f"   void_gaze: {share:.0%} of the floor is exposed to the eye; quadrants {[round(q, 3) for q in quads]}")
        return problems[:5]

    setup = {
        "checks": [sight_check],
        "id": "void_gaze_01", "game": "void_gaze",
        "bounds": (-H, -2, -H, H, 14, H),
        "spectator": (0, 6, -W + 2),
        "points": {"eye": [(0, EYE_Y, 0)]},
        "circles": {"inner sigil": 7},
    }
    info = {
        "name": "The Unblinking Sanctum", "game_name": "Void Gaze",
        "tagline": "It opens. It looks. It does not forgive.",
        "theme": "Forbidden eye temple: obsidian, deepslate, crying obsidian, amethyst, soul-lantern light, purple glass",
        "players": "2-30",
        "enclosure": "Fully enclosed vaulted temple",
        "description": (
            "A 31×31 temple floor of dark tiles with violet sigils inlaid around a glowing core, under a ribbed "
            "vault. Gothic bays of purple glass line the walls and the north wall carries the great eye: a "
            "calcite eye with an amethyst iris and a black pupil. The real eye hangs eight blocks above the "
            "centre, held in a halo of crying obsidian on chains. Four tapering obelisks stand at the "
            "diagonals, four shield walls with a window slit guard the cardinal lanes and eight thin pillars "
            "ring the middle."),
        "notes": [
            "Three tiers of cover, all at least four blocks high: obelisks (big, hard), shield walls (medium, with "
            "a window to risk a look) and thin pillars (peek-or-die).",
            "Open lanes along the axes and diagonals: any player can run to the next cover in a few seconds.",
            "The eye (y+8) has clear space around it: the halo sits above it at y+11 and the hanging crystals end at "
            "y+9 on chains at radius 3.5, so no sightline to the floor is ever blocked by the decoration (checked in "
            "the map validator).",
            "Cover is symmetrical, so no corner is safer than any other.",
        ],
        "setup_notes": [
            "Eye position: 8 blocks above the centre (`points.eye`).",
            "Centre: the sea lantern at the middle of the sigil.",
            "Spectator spawn: the balcony on the north wall, under the great eye.",
        ],
        "roof": 15,
        "plan_top": 5,
    }
    return v, setup, info
