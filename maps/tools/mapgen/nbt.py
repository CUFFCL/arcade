"""Minimal NBT (Named Binary Tag) reader and writer, enough for Sponge schematics and level.dat.

Values are plain Python objects wrapped in small tag classes where the type is ambiguous.
"""
import gzip
import io
import struct

END, BYTE, SHORT, INT, LONG, FLOAT, DOUBLE, BYTE_ARRAY, STRING, LIST, COMPOUND, INT_ARRAY, LONG_ARRAY = range(13)


class Tag:
    """A value with an explicit NBT type."""

    def __init__(self, kind, value):
        self.kind = kind
        self.value = value

    def __repr__(self):
        return f"Tag({self.kind}, {self.value!r})"


def Byte(v):
    return Tag(BYTE, v)


def Short(v):
    return Tag(SHORT, v)


def Int(v):
    return Tag(INT, v)


def Long(v):
    return Tag(LONG, v)


def ByteArray(v):
    return Tag(BYTE_ARRAY, bytes(v))


def IntArray(v):
    return Tag(INT_ARRAY, list(v))


def List_(kind, items):
    return Tag(LIST, (kind, list(items)))


def _kind_of(value):
    if isinstance(value, Tag):
        return value.kind
    if isinstance(value, bool):
        return BYTE
    if isinstance(value, int):
        return INT
    if isinstance(value, float):
        return DOUBLE
    if isinstance(value, str):
        return STRING
    if isinstance(value, dict):
        return COMPOUND
    if isinstance(value, (bytes, bytearray)):
        return BYTE_ARRAY
    raise TypeError(f"no NBT type for {type(value)}")


def _write_payload(out, kind, value):
    if isinstance(value, Tag):
        value = value.value
    if kind == BYTE:
        out.write(struct.pack(">b", int(value)))
    elif kind == SHORT:
        out.write(struct.pack(">h", value))
    elif kind == INT:
        out.write(struct.pack(">i", value))
    elif kind == LONG:
        out.write(struct.pack(">q", value))
    elif kind == FLOAT:
        out.write(struct.pack(">f", value))
    elif kind == DOUBLE:
        out.write(struct.pack(">d", value))
    elif kind == BYTE_ARRAY:
        out.write(struct.pack(">i", len(value)))
        out.write(value)
    elif kind == STRING:
        data = value.encode("utf-8")
        out.write(struct.pack(">H", len(data)))
        out.write(data)
    elif kind == LIST:
        item_kind, items = value
        out.write(struct.pack(">bi", item_kind if items else END, len(items)))
        for item in items:
            _write_payload(out, item_kind, item)
    elif kind == COMPOUND:
        for name, item in value.items():
            item_kind = _kind_of(item)
            out.write(struct.pack(">b", item_kind))
            _write_payload(out, STRING, name)
            _write_payload(out, item_kind, item)
        out.write(struct.pack(">b", END))
    elif kind == INT_ARRAY:
        out.write(struct.pack(">i", len(value)))
        out.write(struct.pack(f">{len(value)}i", *value))
    elif kind == LONG_ARRAY:
        out.write(struct.pack(">i", len(value)))
        out.write(struct.pack(f">{len(value)}q", *value))
    else:
        raise ValueError(kind)


def write_file(path, root_name, compound):
    out = io.BytesIO()
    out.write(struct.pack(">b", COMPOUND))
    _write_payload(out, STRING, root_name)
    _write_payload(out, COMPOUND, compound)
    # mtime=0 and no file name: the same map always produces byte-identical files (clean git diffs)
    with open(path, "wb") as raw:
        with gzip.GzipFile(filename="", mode="wb", fileobj=raw, mtime=0, compresslevel=9) as f:
            f.write(out.getvalue())


def _read_payload(data, pos, kind):
    if kind == BYTE:
        return struct.unpack_from(">b", data, pos)[0], pos + 1
    if kind == SHORT:
        return struct.unpack_from(">h", data, pos)[0], pos + 2
    if kind == INT:
        return struct.unpack_from(">i", data, pos)[0], pos + 4
    if kind == LONG:
        return struct.unpack_from(">q", data, pos)[0], pos + 8
    if kind == FLOAT:
        return struct.unpack_from(">f", data, pos)[0], pos + 4
    if kind == DOUBLE:
        return struct.unpack_from(">d", data, pos)[0], pos + 8
    if kind == BYTE_ARRAY:
        n = struct.unpack_from(">i", data, pos)[0]
        return bytes(data[pos + 4:pos + 4 + n]), pos + 4 + n
    if kind == STRING:
        n = struct.unpack_from(">H", data, pos)[0]
        return data[pos + 2:pos + 2 + n].decode("utf-8"), pos + 2 + n
    if kind == LIST:
        item_kind, n = struct.unpack_from(">bi", data, pos)
        pos += 5
        items = []
        for _ in range(n):
            item, pos = _read_payload(data, pos, item_kind)
            items.append(item)
        return items, pos
    if kind == COMPOUND:
        result = {}
        while True:
            item_kind = data[pos]
            pos += 1
            if item_kind == END:
                return result, pos
            name, pos = _read_payload(data, pos, STRING)
            result[name], pos = _read_payload(data, pos, item_kind)
    if kind == INT_ARRAY:
        n = struct.unpack_from(">i", data, pos)[0]
        return list(struct.unpack_from(f">{n}i", data, pos + 4)), pos + 4 + 4 * n
    if kind == LONG_ARRAY:
        n = struct.unpack_from(">i", data, pos)[0]
        return list(struct.unpack_from(f">{n}q", data, pos + 4)), pos + 4 + 8 * n
    raise ValueError(f"unknown tag {kind}")


def read_file(path):
    """Returns (root name, root compound as plain Python values)."""
    with open(path, "rb") as f:
        raw = f.read()
    data = gzip.decompress(raw) if raw[:2] == b"\x1f\x8b" else raw
    if data[0] != COMPOUND:
        raise ValueError("root is not a compound")
    name, pos = _read_payload(data, 1, STRING)
    value, _ = _read_payload(data, pos, COMPOUND)
    return name, value
