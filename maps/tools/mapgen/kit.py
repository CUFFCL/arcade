"""Shared building helpers for the arena maps."""
import math

import numpy as np

from volume import AIR, norm

_SIDES = {"north": (0, -1), "east": (1, 0), "south": (0, 1), "west": (-1, 0)}
_PARTIAL = ("_slab", "_stairs", "lantern", "end_rod", "_chain", "lightning_rod", "candle", "_carpet",
            "amethyst_cluster", "pointed_dripstone", "_button", "torch")


def _connector(name):
    base = name.split("[", 1)[0]
    if base.endswith("_bars") or base.endswith("glass_pane") or base == "minecraft:glass_pane":
        return "pane"
    if base.endswith("_wall"):
        return "wall"
    if base.endswith("_fence"):
        return "fence"
    return None


def _solid_neighbour(block):
    if block == AIR:
        return False
    base = block.split("[", 1)[0]
    return not any(p in base for p in _PARTIAL)


def _wall_up(sides, above):
    """WallBlock.shouldRaisePost: the post is raised on ends, bends and lone walls (not on straight runs or plus
    junctions), unless a tall run goes straight through, and always under a raised wall post."""
    n, e, s, w = (sides[k] != "none" for k in ("north", "east", "south", "west"))
    if above is not None and above[0].endswith("_wall") and above[1].get("up") == "true":
        return True
    if (not (n or e or s or w)) or n != s or e != w:
        return True
    return False


def connect(v):
    """Sets the side states of bars, panes, walls and fences from their neighbours, as the game would after a
    block update (pastes are block-updated by WorldEdit and by the first neighbouring change, so the file
    should already hold what the server computes). Walls are done from the top down: a wall's post depends on
    the wall above it."""
    from rules import parse
    jobs = []
    for idx, name in list(enumerate(v.palette)):
        kind = _connector(name)
        if not kind:
            continue
        base = name.split("[", 1)[0]
        for pos in np.argwhere(v.blocks == idx):
            jobs.append((int(pos[1]) - v.y_down, int(pos[0]) - v.rx, int(pos[2]) - v.rz, kind, base))
    jobs.sort(key=lambda j: -j[0])
    for y, x, z, kind, base in jobs:
        props = {}
        above = v.get(x, y + 1, z)
        above_state = parse(above) if above != AIR else None
        for side, (dx, dz) in _SIDES.items():
            n = v.get(x + dx, y, z + dz)
            hit = _solid_neighbour(n) or _connector(n) == kind
            if kind == "wall":
                tall = False
                if hit and above_state is not None:
                    a_name, a_props = above_state
                    tall = a_props.get(side, "none") != "none" if a_name.endswith("_wall") else _solid_neighbour(above)
                props[side] = ("tall" if tall else "low") if hit else "none"
            else:
                props[side] = "true" if hit else "false"
        props["waterlogged"] = "false"
        if kind == "wall":
            props["up"] = "true" if _wall_up(props, above_state) else "false"
        v.set(x, y, z, base + "[" + ",".join(f"{k}={val}" for k, val in sorted(props.items())) + "]")


def ring_points(n, r, offset=0.0):
    return [(round(r * math.cos(offset + i * 2 * math.pi / n)), round(r * math.sin(offset + i * 2 * math.pi / n)))
            for i in range(n)]


def stairs(material, facing, half="bottom", shape="straight"):
    return f"{material}_stairs[facing={facing},half={half},shape={shape},waterlogged=false]"


def slab(material, kind="bottom"):
    return f"{material}_slab[type={kind},waterlogged=false]"


def pillar(v, x, z, y1, y2, block, cap=None, base=None):
    for y in range(y1, y2 + 1):
        v.set(x, y, z, block)
    if base:
        v.set(x, y1, z, base)
    if cap:
        v.set(x, y2, z, cap)


def chain(v, x, z, y_top, length, end=None):
    for i in range(length):
        v.set(x, y_top - i, z, "iron_chain[axis=y,waterlogged=false]")
    if end:
        v.set(x, y_top - length, z, end)


def lantern_hanging(soul=False):
    return ("soul_lantern" if soul else "lantern") + "[hanging=true,waterlogged=false]"


def end_rod(facing="up"):
    return f"end_rod[facing={facing}]"
