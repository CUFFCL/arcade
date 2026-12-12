"""A block volume in arena-local coordinates.

(0, 0, 0) is the arena centre at feet height: the floor under the centre is y = -1. x grows east,
z grows south, y up. Every placement goes through ``set`` so maps can mirror and rotate freely.
"""
import math
import re

import numpy as np

AIR = "minecraft:air"

_FACING_CW = {"north": "east", "east": "south", "south": "west", "west": "north"}
_FACING_MIRROR = {"north": "west", "west": "north", "south": "east", "east": "south"}


def norm(block):
    if block is None:
        return AIR
    return block if block.startswith("minecraft:") else "minecraft:" + block


def rotate_state(block, quarter_turns):
    """Rotates facing/axis/rotation properties clockwise (seen from above) by 90 degrees per turn."""
    k = quarter_turns % 4
    if k == 0 or "[" not in block:
        return block

    def facing(m):
        value = m.group(1)
        for _ in range(k):
            value = _FACING_CW.get(value, value)
        return "facing=" + value

    def axis(m):
        value = m.group(1)
        if k % 2 == 1 and value in ("x", "z"):
            value = "z" if value == "x" else "x"
        return "axis=" + value

    block = re.sub(r"facing=(\w+)", facing, block)
    block = re.sub(r"axis=(\w+)", axis, block)
    return _rotate_sides(block, k)


def _rotate_sides(block, k):
    """Rotates boolean side properties of walls, panes, bars and fences (north=true ...)."""
    match = re.search(r"\[(.*)\]", block)
    if not match:
        return block
    props = dict(p.split("=", 1) for p in match.group(1).split(","))
    sides = {s: props[s] for s in ("north", "east", "south", "west") if s in props}
    if not sides:
        return block
    rotated = {}
    for side, value in sides.items():
        target = side
        for _ in range(k):
            target = _FACING_CW[target]
        rotated[target] = value
    props.update({s: v for s, v in rotated.items()})
    for s in sides:
        if s not in rotated:
            props.pop(s, None)
    return block[:match.start()] + "[" + ",".join(f"{a}={b}" for a, b in props.items()) + "]"


def mirror_state(block):
    """Mirror across the x = z diagonal (swaps north/west and south/east, x/z axes)."""
    if "[" not in block:
        return block
    block = re.sub(r"facing=(\w+)", lambda m: "facing=" + _FACING_MIRROR.get(m.group(1), m.group(1)), block)
    block = re.sub(r"axis=([xz])", lambda m: "axis=" + ("z" if m.group(1) == "x" else "x"), block)
    match = re.search(r"\[(.*)\]", block)
    props = dict(p.split("=", 1) for p in match.group(1).split(","))
    swapped = {}
    for side in ("north", "east", "south", "west"):
        if side in props:
            swapped[_FACING_MIRROR[side]] = props[side]
    if swapped:
        for side in ("north", "east", "south", "west"):
            props.pop(side, None)
        props.update(swapped)
        block = block[:match.start()] + "[" + ",".join(f"{a}={b}" for a, b in props.items()) + "]"
    return block


class Volume:
    def __init__(self, rx, y_down, y_up, rz):
        self.rx, self.y_down, self.y_up, self.rz = rx, y_down, y_up, rz
        self.palette = [AIR]
        self.index = {AIR: 0}
        self.blocks = np.zeros((2 * rx + 1, y_down + y_up + 1, 2 * rz + 1), dtype=np.int32)

    # ------------------------------------------------------------------ basics

    def _id(self, block):
        block = norm(block)
        if block not in self.index:
            self.index[block] = len(self.palette)
            self.palette.append(block)
        return self.index[block]

    def inside(self, x, y, z):
        return -self.rx <= x <= self.rx and -self.y_down <= y <= self.y_up and -self.rz <= z <= self.rz

    def set(self, x, y, z, block):
        if self.inside(x, y, z):
            self.blocks[x + self.rx, y + self.y_down, z + self.rz] = self._id(block)

    def get(self, x, y, z):
        if not self.inside(x, y, z):
            return AIR
        return self.palette[self.blocks[x + self.rx, y + self.y_down, z + self.rz]]

    def is_air(self, x, y, z):
        return self.get(x, y, z) == AIR

    def box(self, x1, y1, z1, x2, y2, z2, block, hollow=False):
        if hollow:
            for x in range(min(x1, x2), max(x1, x2) + 1):
                for y in range(min(y1, y2), max(y1, y2) + 1):
                    for z in range(min(z1, z2), max(z1, z2) + 1):
                        if x in (x1, x2) or y in (y1, y2) or z in (z1, z2):
                            self.set(x, y, z, block)
            return
        xa, xb = max(min(x1, x2), -self.rx), min(max(x1, x2), self.rx)
        ya, yb = max(min(y1, y2), -self.y_down), min(max(y1, y2), self.y_up)
        za, zb = max(min(z1, z2), -self.rz), min(max(z1, z2), self.rz)
        if xa > xb or ya > yb or za > zb:
            return
        self.blocks[xa + self.rx:xb + self.rx + 1, ya + self.y_down:yb + self.y_down + 1,
                    za + self.rz:zb + self.rz + 1] = self._id(block)

    def replace(self, x1, y1, z1, x2, y2, z2, old, new):
        old = norm(old)
        for x in range(min(x1, x2), max(x1, x2) + 1):
            for y in range(min(y1, y2), max(y1, y2) + 1):
                for z in range(min(z1, z2), max(z1, z2) + 1):
                    if self.get(x, y, z) == old:
                        self.set(x, y, z, new)

    # ------------------------------------------------------------------ round shapes

    @staticmethod
    def dist(x, z, cx=0.0, cz=0.0):
        return math.hypot(x - cx, z - cz)

    def disc(self, y, r, block, r_in=-1.0, cx=0, cz=0, where=None):
        """Filled disc (or ring when r_in >= 0) of blocks whose centres lie within r of (cx, cz)."""
        ri = int(math.ceil(r)) + 1
        for x in range(cx - ri, cx + ri + 1):
            for z in range(cz - ri, cz + ri + 1):
                d = math.hypot(x - cx, z - cz)
                if r_in < d <= r + 0.5 and (where is None or where(x, z)):
                    self.set(x, y, z, block)

    def cyl(self, y1, y2, r, block, r_in=-1.0, cx=0, cz=0, where=None):
        for y in range(y1, y2 + 1):
            self.disc(y, r, block, r_in, cx, cz, where)

    def octagon(self, y, r, block, r_in=-1, cx=0, cz=0):
        """Regular-ish octagon: |x|,|z| <= r and |x|+|z| <= r*1.41 (ring when r_in >= 0)."""
        def inside(x, z, rr):
            return abs(x) <= rr and abs(z) <= rr and abs(x) + abs(z) <= round(rr * 1.414)
        for x in range(-r - 1, r + 2):
            for z in range(-r - 1, r + 2):
                if inside(x, z, r) and not (r_in >= 0 and inside(x, z, r_in)):
                    self.set(cx + x, y, cz + z, block)

    def dome(self, cy, r, block, thickness=1.0, cx=0, cz=0, y_min=None, where=None):
        """Upper hemisphere shell centred at (cx, cy, cz)."""
        ri = int(math.ceil(r)) + 1
        for x in range(cx - ri, cx + ri + 1):
            for z in range(cz - ri, cz + ri + 1):
                for y in range(cy, cy + ri + 1):
                    if y_min is not None and y < y_min:
                        continue
                    d = math.sqrt((x - cx) ** 2 + (y - cy) ** 2 + (z - cz) ** 2)
                    if r - thickness < d <= r + 0.5 and (where is None or where(x, y, z)):
                        self.set(x, y, z, block)

    def sphere(self, cx, cy, cz, r, block):
        ri = int(math.ceil(r))
        for x in range(cx - ri, cx + ri + 1):
            for y in range(cy - ri, cy + ri + 1):
                for z in range(cz - ri, cz + ri + 1):
                    if (x - cx) ** 2 + (y - cy) ** 2 + (z - cz) ** 2 <= r * r + 0.3:
                        self.set(x, y, z, block)

    def line(self, x1, y1, z1, x2, y2, z2, block):
        n = max(abs(x2 - x1), abs(y2 - y1), abs(z2 - z1), 1)
        for i in range(n + 1):
            t = i / n
            self.set(round(x1 + (x2 - x1) * t), round(y1 + (y2 - y1) * t), round(z1 + (z2 - z1) * t), block)

    # ------------------------------------------------------------------ symmetry

    def r4(self, x, y, z, block):
        """Places a block and its three 90 degree rotations around the centre."""
        for k in range(4):
            rx, rz = x, z
            for _ in range(k):
                rx, rz = -rz, rx
            self.set(rx, y, rz, rotate_state(norm(block), k))

    def r4_one(self, k, x, y, z, block):
        """Places one block rotated k quarter turns around the centre."""
        rx, rz = x, z
        for _ in range(k % 4):
            rx, rz = -rz, rx
        self.set(rx, y, rz, rotate_state(norm(block), k))

    def r8(self, x, y, z, block):
        """Four rotations plus the mirror across the x = z diagonal (eight-fold symmetry)."""
        self.r4(x, y, z, block)
        self.r4(z, y, x, mirror_state(norm(block)))

    def box4(self, x1, y1, z1, x2, y2, z2, block):
        for x in range(min(x1, x2), max(x1, x2) + 1):
            for y in range(min(y1, y2), max(y1, y2) + 1):
                for z in range(min(z1, z2), max(z1, z2) + 1):
                    self.r4(x, y, z, block)

    def box8(self, x1, y1, z1, x2, y2, z2, block):
        for x in range(min(x1, x2), max(x1, x2) + 1):
            for y in range(min(y1, y2), max(y1, y2) + 1):
                for z in range(min(z1, z2), max(z1, z2) + 1):
                    self.r8(x, y, z, block)

    def mirror_x(self, x, y, z, block):
        """Places at x and -x (east/west mirror)."""
        self.set(x, y, z, block)
        b = norm(block)
        if "facing=east" in b:
            b = b.replace("facing=east", "facing=west")
        elif "facing=west" in b:
            b = b.replace("facing=west", "facing=east")
        self.set(-x, y, z, b)

    # ------------------------------------------------------------------ stats

    def count(self):
        return int(np.count_nonzero(self.blocks))

    def bounds_of(self, predicate):
        xs, ys, zs = [], [], []
        for idx, name in enumerate(self.palette):
            if idx and predicate(name):
                pos = np.argwhere(self.blocks == idx)
                xs += list(pos[:, 0]); ys += list(pos[:, 1]); zs += list(pos[:, 2])
        return xs, ys, zs
