"""Vanilla attachment and stability rules for blocks the maps use.

A pasted map is block-updated by the server (WorldEdit does it, and so does the first neighbouring change), so
anything that is not supported pops off as an item, and anything that changes with random ticks drifts away from
the schematic. `problems(at, positions)` returns a description for every violation.
"""

# Blocks that change on their own over time or without power.
UNSTABLE = {
    "budding_amethyst": "grows crystals on random ticks",
    "redstone_lamp": "lit=true turns off without power",
    "lightning_rod": "oxidises on random ticks (use waxed_lightning_rod)",
    "copper_block": "oxidises (use the waxed variant)", "cut_copper": "oxidises (use the waxed variant)",
    "exposed_cut_copper": "oxidises (use the waxed variant)", "weathered_cut_copper": "oxidises (use the waxed variant)",
    "copper_grate": "oxidises (use the waxed variant)", "chiseled_copper": "oxidises (use the waxed variant)",
    "grass_block": "spreads", "moss_block": "spreads", "vine": "spreads", "sculk": "spreads",
    "tnt": "explosive", "water": "flows", "fire": "burns",
}
CARPET_LIKE = ("_carpet", "_pressure_plate", "_button")


def parse(block):
    name = block.split(":", 1)[1] if ":" in block else block
    props = {}
    if "[" in name:
        name, rest = name.split("[", 1)
        props = dict(p.split("=", 1) for p in rest.rstrip("]").split(","))
    return name, props


def is_air(block):
    return block.split(":", 1)[-1].split("[")[0] in ("air", "void_air", "cave_air")


NOT_FULL_FACE_SUFFIX = ("_slab", "_stairs", "_wall", "_pane", "_carpet", "_button", "_fence", "_candle", "_bars", "_chain",
                        "_rod", "_cluster", "_bud", "_lantern", "dripstone")
NOT_FULL_FACE = {"chain", "iron_chain", "iron_bars", "lantern", "soul_lantern", "end_rod", "candle", "pointed_dripstone"}


def full_face(block):
    """Approximation of Block.isFaceSturdy: a solid, full block (not air, a chain, bars, a wall, a slab...)."""
    if is_air(block):
        return False
    name = parse(block)[0]
    return name not in NOT_FULL_FACE and not name.endswith(NOT_FULL_FACE_SUFFIX)


def problems(at, x, y, z):
    """Support problems for the block at (x, y, z), or an empty list."""
    name, props = parse(at(x, y, z))
    out = []
    below, above = at(x, y - 1, z), at(x, y + 1, z)
    if name in ("lantern", "soul_lantern"):
        if props.get("hanging") == "true" and is_air(above):
            out.append("hanging lantern with nothing above")
        if props.get("hanging") == "false" and is_air(below):
            out.append("standing lantern with nothing below")
    elif name.endswith("candle") and is_air(below):
        out.append("candle with nothing below")
    elif name.endswith(CARPET_LIKE) and is_air(below):
        out.append(f"{name} with nothing below")
    elif name == "amethyst_cluster" or name.endswith("_amethyst_bud"):
        face = props.get("facing", "up")
        support = {"up": at(x, y - 1, z), "down": at(x, y + 1, z), "north": at(x, y, z + 1), "south": at(x, y, z - 1),
                   "east": at(x - 1, y, z), "west": at(x + 1, y, z)}[face]
        if not full_face(support):
            out.append(f"{name} facing {face} with no solid block to grow from")
    elif name in ("lightning_rod", "waxed_lightning_rod") or name.endswith("lightning_rod"):
        face = props.get("facing", "up")
        support = {"up": at(x, y - 1, z), "down": at(x, y + 1, z), "north": at(x, y, z + 1), "south": at(x, y, z - 1),
                   "east": at(x - 1, y, z), "west": at(x + 1, y, z)}[face]
        if not full_face(support):
            out.append(f"lightning rod facing {face} with no solid block behind it")
    elif name == "pointed_dripstone":
        up = props.get("vertical_direction") == "up"
        if not full_face(at(x, y - 1, z) if up else at(x, y + 1, z)):
            out.append("pointed dripstone with no solid block to grow from")
    if name in UNSTABLE:
        out.append(f"{name}: {UNSTABLE[name]}")
    return out
