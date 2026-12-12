"""Sponge schematic (version 2) export, readable by WorldEdit 7.2+ and FastAsyncWorldEdit.

The clipboard origin is the arena centre at feet height. Like WorldEdit, the file stores the minimum
corner relative to that origin (`Offset` and `Metadata.WEOffset*` = min - origin, i.e. negative numbers),
so `//schem load` then `//paste` puts the arena centre exactly where the player stands.
"""
import numpy as np

import nbt

DATA_VERSION_1_21_11 = 4671


def _varints(values):
    out = bytearray()
    for v in values:
        v = int(v)
        while True:
            if v & ~0x7F:
                out.append((v & 0x7F) | 0x80)
                v >>= 7
            else:
                out.append(v)
                break
    return bytes(out)


def write(volume, path, name, author="Arcade", data_version=DATA_VERSION_1_21_11):
    width, height, length = volume.blocks.shape
    # Sponge order: index = x + z * width + y * width * length (x fastest, then z, then y).
    ordered = np.transpose(volume.blocks, (1, 2, 0)).ravel()
    used = sorted(set(int(i) for i in np.unique(ordered)) | {0})
    remap = {old: new for new, old in enumerate(used)}
    lookup = np.zeros(len(volume.palette), dtype=np.int32)
    for old, new in remap.items():
        lookup[old] = new
    data = _varints(lookup[ordered])
    palette = {volume.palette[old]: nbt.Int(new) for old, new in remap.items()}
    root = {
        "Version": nbt.Int(2),
        "DataVersion": nbt.Int(data_version),
        "Width": nbt.Short(width),
        "Height": nbt.Short(height),
        "Length": nbt.Short(length),
        "Offset": nbt.IntArray([-volume.rx, -volume.y_down, -volume.rz]),
        "PaletteMax": nbt.Int(len(palette)),
        "Palette": palette,
        "BlockData": nbt.ByteArray(data),
        "BlockEntities": nbt.List_(nbt.COMPOUND, []),
        "Metadata": {
            "Name": name,
            "Author": author,
            "WEOffsetX": nbt.Int(-volume.rx),
            "WEOffsetY": nbt.Int(-volume.y_down),
            "WEOffsetZ": nbt.Int(-volume.rz),
        },
    }
    nbt.write_file(path, "Schematic", root)
    return {"width": width, "height": height, "length": length, "palette": len(palette), "bytes": len(data)}


def read(path):
    """Decodes a version 2 schematic back into (shape, palette list, flat ids, origin) and checks
    every structural rule of the format."""
    name, root = nbt.read_file(path)
    assert name == "Schematic", name
    assert root["Version"] == 2, root["Version"]
    w, h, l = root["Width"], root["Height"], root["Length"]
    palette = root["Palette"]
    assert root["PaletteMax"] == len(palette)
    ids = sorted(palette.values())
    assert ids == list(range(len(ids))), "palette ids must be dense"
    names = [None] * len(ids)
    for block, i in palette.items():
        names[i] = block
    data = root["BlockData"]
    values, pos, v, shift = [], 0, 0, 0
    for byte in data:
        b = byte & 0xFF
        v |= (b & 0x7F) << shift
        if b & 0x80:
            shift += 7
        else:
            values.append(v)
            v, shift = 0, 0
    assert len(values) == w * h * l, f"{len(values)} blocks for {w}x{h}x{l}"
    assert max(values) < len(names)
    offset = root["Offset"]
    meta = root.get("Metadata", {})
    assert [meta.get("WEOffsetX"), meta.get("WEOffsetY"), meta.get("WEOffsetZ")] == list(offset), "WE offset must match"
    origin = (-offset[0], -offset[1], -offset[2])          # origin relative to the minimum corner
    return (w, h, l), names, values, origin, root["DataVersion"]
