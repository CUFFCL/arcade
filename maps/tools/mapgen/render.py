"""Preview images: an isometric cut-away and a top-down gameplay plan with the setup data drawn on."""
import math

import numpy as np
from PIL import Image, ImageDraw

# Approximate map colours of the blocks the arenas use (base block names).
COLORS = {
    "air": None,
    "stone": (125, 125, 125), "smooth_stone": (160, 160, 160), "stone_bricks": (120, 120, 120),
    "polished_andesite": (132, 134, 133), "andesite": (136, 136, 136), "calcite": (223, 224, 220),
    "deepslate": (80, 80, 82), "cobbled_deepslate": (77, 77, 80), "polished_deepslate": (72, 72, 73),
    "deepslate_bricks": (70, 70, 71), "deepslate_tiles": (54, 54, 55), "chiseled_deepslate": (54, 54, 54),
    "cracked_deepslate_bricks": (64, 64, 65), "cracked_deepslate_tiles": (52, 52, 52),
    "blackstone": (42, 36, 41), "polished_blackstone": (53, 48, 56), "polished_blackstone_bricks": (48, 42, 49),
    "chiseled_polished_blackstone": (53, 48, 56), "gilded_blackstone": (78, 58, 30),
    "cracked_polished_blackstone_bricks": (44, 37, 43),
    "basalt": (80, 81, 86), "polished_basalt": (99, 98, 100), "smooth_basalt": (72, 72, 78),
    "obsidian": (15, 10, 24), "crying_obsidian": (32, 10, 60), "tuff": (108, 109, 102), "polished_tuff": (98, 103, 98),
    "tuff_bricks": (98, 102, 95), "chiseled_tuff_bricks": (98, 102, 95),
    "quartz_block": (235, 229, 222), "smooth_quartz": (235, 229, 222), "quartz_pillar": (235, 230, 224),
    "quartz_bricks": (234, 229, 221), "chiseled_quartz_block": (231, 226, 218),
    "iron_block": (220, 220, 220), "gold_block": (246, 208, 61), "raw_gold_block": (221, 169, 46),
    "copper_block": (192, 107, 79), "cut_copper": (191, 106, 80), "exposed_cut_copper": (154, 121, 101),
    "weathered_cut_copper": (109, 145, 107), "oxidized_cut_copper": (79, 153, 126), "chiseled_copper": (184, 100, 73),
    "copper_grate": (192, 107, 79), "exposed_copper_grate": (161, 125, 103), "weathered_copper_grate": (108, 153, 110),
    "oxidized_copper_grate": (82, 162, 132), "copper_bulb": (230, 160, 90), "waxed_copper_bulb": (230, 160, 90),
    "waxed_cut_copper": (191, 106, 80), "waxed_exposed_cut_copper": (154, 121, 101),
    "waxed_weathered_cut_copper": (109, 145, 107), "waxed_oxidized_cut_copper": (79, 153, 126),
    "waxed_copper_grate": (192, 107, 79), "waxed_oxidized_copper_grate": (82, 162, 132),
    "waxed_weathered_copper_grate": (108, 153, 110), "waxed_exposed_copper_grate": (161, 125, 103),
    "waxed_chiseled_copper": (184, 100, 73), "waxed_copper_block": (192, 107, 79),
    "prismarine": (99, 156, 151), "prismarine_bricks": (99, 171, 158), "dark_prismarine": (51, 91, 75),
    "sea_lantern": (172, 199, 190), "glowstone": (171, 131, 84), "shroomlight": (240, 146, 70),
    "ochre_froglight": (250, 245, 206), "verdant_froglight": (229, 244, 228), "pearlescent_froglight": (245, 240, 239),
    "magma_block": (142, 63, 31), "lava": (207, 92, 15), "end_rod": (240, 236, 220), "lantern": (106, 91, 83),
    "soul_lantern": (73, 99, 105), "iron_chain": (60, 64, 72), "iron_bars": (136, 139, 135),
    "amethyst_block": (133, 97, 191), "budding_amethyst": (132, 96, 186), "amethyst_cluster": (163, 126, 207),
    "purpur_block": (169, 125, 169), "purpur_pillar": (171, 129, 171), "end_stone_bricks": (218, 224, 162),
    "end_stone": (219, 222, 158), "lightning_rod": (192, 107, 79), "waxed_lightning_rod": (192, 107, 79), "tinted_glass": (44, 38, 46),
    "glass": (200, 220, 230), "mud_bricks": (137, 103, 79), "packed_mud": (142, 106, 79),
    "netherite_block": (66, 61, 63), "lodestone": (147, 149, 152), "respawn_anchor": (40, 20, 70),
    "nether_bricks": (44, 21, 26), "red_nether_bricks": (69, 7, 9), "chiseled_nether_bricks": (47, 23, 28),
    "cracked_nether_bricks": (40, 20, 24), "anvil": (70, 70, 70), "heavy_core": (80, 80, 90),
    "redstone_block": (175, 24, 5), "lapis_block": (31, 67, 140), "diamond_block": (98, 237, 228),
    "emerald_block": (42, 203, 87), "crimson_hyphae": (92, 25, 29), "warped_wart_block": (22, 119, 121),
    "mossy_stone_bricks": (115, 121, 105), "cracked_stone_bricks": (118, 117, 118), "chiseled_stone_bricks": (119, 118, 119),
    "candle": (220, 200, 160), "black_candle": (40, 40, 40), "purple_candle": (110, 50, 160),
    "sculk": (12, 29, 36), "sculk_catalyst": (15, 32, 38), "reinforced_deepslate": (80, 82, 78),
    "beacon": (117, 220, 215), "conduit": (160, 140, 110), "target": (226, 170, 158), "barrel": (110, 80, 50),
    "dark_oak_planks": (66, 43, 20), "spruce_planks": (114, 84, 48), "crimson_planks": (101, 48, 70),
    "warped_planks": (43, 104, 99), "pale_oak_planks": (227, 217, 216),
    "polished_granite": (154, 106, 89), "dripstone_block": (134, 107, 92), "pointed_dripstone": (129, 102, 89),
    "honeycomb_block": (229, 148, 29), "bone_block": (229, 225, 207), "hay_block": (166, 136, 38),
    "mangrove_roots": (74, 59, 38), "cut_red_sandstone": (186, 99, 29), "smooth_red_sandstone": (181, 97, 31),
    "crimson_stairs": (101, 48, 70), "redstone_lamp": (190, 120, 60), "crimson_slab": (101, 48, 70),
    "light": None, "barrier": None, "structure_void": None,
}
DYES = {"white": (233, 236, 236), "orange": (240, 118, 19), "magenta": (189, 68, 179), "light_blue": (58, 175, 217),
        "yellow": (248, 197, 39), "lime": (112, 185, 25), "pink": (237, 141, 172), "gray": (62, 68, 71),
        "light_gray": (142, 142, 134), "cyan": (21, 137, 145), "purple": (121, 42, 172), "blue": (53, 57, 157),
        "brown": (114, 71, 40), "green": (84, 109, 27), "red": (161, 39, 34), "black": (20, 21, 25)}

MISSING = set()


def base_name(block):
    name = block.split(":", 1)[-1]
    return name.split("[", 1)[0]


def color_of(block):
    name = base_name(block)
    if name in COLORS:
        return COLORS[name]
    for suffix in ("_stairs", "_slab", "_wall"):
        if name.endswith(suffix):
            stem = name[: -len(suffix)]
            for candidate in (stem, stem + "s", stem + "_block", stem.replace("_brick", "_bricks"),
                              stem.replace("_tile", "_tiles")):
                if candidate in COLORS:
                    return COLORS[candidate]
    for dye, rgb in DYES.items():
        if name.startswith(dye + "_"):
            rest = name[len(dye) + 1:]
            if rest in ("concrete", "wool", "terracotta", "glazed_terracotta", "carpet", "concrete_powder"):
                if rest == "terracotta":
                    return tuple(int(c * 0.7 + 60 * 0.3) for c in rgb)
                return rgb
            if rest.startswith("stained_glass"):
                return rgb
            if rest == "candle":
                return rgb
    if name == "terracotta":
        return (152, 94, 67)
    MISSING.add(name)
    return (255, 0, 255)


def _palette_colors(volume):
    cols = []
    for block in volume.palette:
        c = color_of(block)
        cols.append(c)
    return cols


def isometric(volume, path, cut=True, scale=4, floor_y=0, roof=None):
    """Isometric view from the south-east; the front quarter above the floor is cut away."""
    cols = _palette_colors(volume)
    blocks = volume.blocks.copy()
    transparent = np.array([c is None for c in cols])
    solid = ~transparent[blocks]
    if cut:
        sx, sy, sz = blocks.shape
        x0 = volume.rx + 2
        z0 = volume.rz + 2
        y0 = volume.y_down + floor_y
        solid[x0:, y0:, z0:] = False
    if roof is not None:
        solid[:, volume.y_down + roof + 1:, :] = False
    sx, sy, sz = solid.shape
    pad = np.pad(solid, 1, constant_values=False)
    top = solid & ~pad[1:-1, 2:, 1:-1]
    east = solid & ~pad[2:, 1:-1, 1:-1]
    south = solid & ~pad[1:-1, 1:-1, 2:]
    visible = top | east | south
    xs, ys, zs = np.nonzero(visible)
    order = np.lexsort((ys, xs + zs))
    a = scale
    width = int((sx + sz) * a * 2 + 20)
    height = int((sx + sz) * a + sy * a * 2 + 20)
    img = Image.new("RGB", (width, height), (16, 17, 22))
    draw = ImageDraw.Draw(img)
    ox = sz * a * 2 + 10
    oy = sy * a * 2 + 10

    def project(x, y, z):
        return ox + (x - z) * a * 2, oy + (x + z) * a - y * a * 2

    for i in order:
        x, y, z = int(xs[i]), int(ys[i]), int(zs[i])
        c = cols[blocks[x, y, z]]
        if c is None:
            continue
        shade_y = 0.75 + 0.25 * (y / max(1, sy))
        if top[x, y, z]:
            p = [project(x, y + 1, z), project(x + 1, y + 1, z), project(x + 1, y + 1, z + 1), project(x, y + 1, z + 1)]
            draw.polygon(p, fill=tuple(int(min(255, ch * shade_y)) for ch in c))
        if east[x, y, z]:
            p = [project(x + 1, y + 1, z), project(x + 1, y + 1, z + 1), project(x + 1, y, z + 1), project(x + 1, y, z)]
            draw.polygon(p, fill=tuple(int(ch * 0.62 * shade_y) for ch in c))
        if south[x, y, z]:
            p = [project(x, y + 1, z + 1), project(x + 1, y + 1, z + 1), project(x + 1, y, z + 1), project(x, y, z + 1)]
            draw.polygon(p, fill=tuple(int(ch * 0.8 * shade_y) for ch in c))
    bbox = img.getbbox()
    if bbox:
        img = img.crop((max(0, bbox[0] - 8), max(0, bbox[1] - 8), min(width, bbox[2] + 8), min(height, bbox[3] + 8)))
    img.save(path)


def plan(volume, path, setup, view_top=3, scale=10):
    """Top-down plan of everything up to `view_top` above the floor, with setup data drawn on."""
    cols = _palette_colors(volume)
    sx, sy, sz = volume.blocks.shape
    top_index = min(sy - 1, volume.y_down + view_top)
    img = Image.new("RGB", (sx * scale, sz * scale), (10, 10, 14))
    px = img.load()
    for x in range(sx):
        for z in range(sz):
            for y in range(top_index, -1, -1):
                c = cols[volume.blocks[x, y, z]]
                if c is not None:
                    level = (y - volume.y_down) / 12.0
                    f = max(0.45, min(1.15, 0.85 + level))
                    rgb = tuple(int(min(255, ch * f)) for ch in c)
                    for i in range(scale):
                        for j in range(scale):
                            px[x * scale + i, z * scale + j] = rgb
                    break
    draw = ImageDraw.Draw(img)

    def screen(x, z):
        return (x + volume.rx) * scale, (z + volume.rz) * scale

    b = setup["bounds"]
    x1, z1 = screen(b[0], b[2])
    x2, z2 = screen(b[3] + 1, b[5] + 1)
    draw.rectangle([x1, z1, x2, z2], outline=(255, 255, 255), width=2)
    region_colors = {"red": (255, 60, 60), "blue": (70, 110, 255), "green": (60, 220, 90), "yellow": (255, 230, 60),
                     "purple": (190, 90, 255), "orange": (255, 150, 40), "cyan": (60, 230, 230), "white": (250, 250, 250)}
    for key, regions in setup.get("regions", {}).items():
        color = region_colors.get(key.replace("tile_", ""), (255, 255, 255))
        for r in regions:
            a1 = screen(r[0], r[2])
            a2 = screen(r[3] + 1, r[5] + 1)
            draw.rectangle([a1[0] + 1, a1[1] + 1, a2[0] - 1, a2[1] - 1], outline=color, width=2)
    point_colors = {"beacons": (90, 220, 255), "golden": (255, 210, 60), "rifts": (220, 120, 255),
                    "fragments": (255, 220, 120), "eye": (200, 60, 255), "simon": (255, 80, 80), "spawns": (120, 255, 120)}
    for key, points in setup.get("points", {}).items():
        color = point_colors.get(key, (255, 255, 255))
        for p in points:
            cx, cz = screen(p[0] + 0.5, p[2] + 0.5)
            r = scale * 0.6
            draw.ellipse([cx - r, cz - r, cx + r, cz + r], outline=color, width=3)
    for key, radius in setup.get("circles", {}).items():
        cx, cz = screen(0.5, 0.5)
        r = radius * scale
        draw.ellipse([cx - r, cz - r, cx + r, cz + r], outline=(255, 255, 255), width=1)
    cx, cz = screen(0.5, 0.5)
    draw.line([cx - scale, cz, cx + scale, cz], fill=(255, 255, 255), width=3)
    draw.line([cx, cz - scale, cx, cz + scale], fill=(255, 255, 255), width=3)
    sp = setup["spectator"]
    scx, scz = screen(sp[0] + 0.5, sp[2] + 0.5)
    draw.polygon([(scx, scz - scale), (scx + scale, scz), (scx, scz + scale), (scx - scale, scz)],
                 outline=(80, 240, 255), width=3)
    img.save(path)
