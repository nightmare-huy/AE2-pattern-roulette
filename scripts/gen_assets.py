#!/usr/bin/env python3
"""Generates binary assets for AE2: Pattern Roulette using only the Python standard library.

- 16x16 PNG placeholder textures for the five pattern packs
- an empty 3x3x3 structure template used by the GameTests (data/ae2patternroulette/structure/empty.nbt)

Run from the repository root:  python3 scripts/gen_assets.py
"""
import gzip
import os
import struct
import zlib

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
MODID = "ae2patternroulette"

# (item id, base colour, accent colour)
PACKS = [
    ("furnace_pattern_pack", (120, 120, 120), (255, 140, 40)),
    ("molecular_pattern_pack", (60, 150, 170), (200, 255, 255)),
    ("inscriber_pattern_pack", (140, 110, 60), (230, 210, 120)),
    ("crusher_pattern_pack", (110, 90, 130), (200, 170, 230)),
    ("universal_pattern_pack", (50, 50, 60), (255, 215, 0)),
]


def png(width, height, pixels):
    """pixels: list of rows, each row is list of (r, g, b, a)."""
    raw = b"".join(b"\x00" + bytes(c for px in row for c in px) for row in pixels)

    def chunk(tag, data):
        body = tag + data
        return struct.pack(">I", len(data)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)

    header = struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)  # 8-bit RGBA
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header) + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b"")


def texture(base, accent):
    size = 16
    rows = []
    for y in range(size):
        row = []
        for x in range(size):
            border = x in (0, size - 1) or y in (0, size - 1)
            paper = 3 <= x <= 12 and 2 <= y <= 13
            if border:
                row.append((30, 30, 30, 255))
            elif paper and (y in (5, 8, 11)) and 5 <= x <= 10:
                row.append((*accent, 255))  # "pattern" lines
            elif paper:
                row.append((*base, 255))
            else:
                row.append((*base, 255))
        rows.append(row)
    return png(size, size, rows)


def tag_compound(entries):
    """Serialises a list of (name, tag_type, payload_bytes) as a named compound body."""
    out = b""
    for name, tag_type, payload in entries:
        encoded = name.encode("utf-8")
        out += bytes([tag_type]) + struct.pack(">H", len(encoded)) + encoded + payload
    return out + b"\x00"  # TAG_End


def nbt_int(v):
    return struct.pack(">i", v)


def nbt_string(s):
    b = s.encode("utf-8")
    return struct.pack(">H", len(b)) + b


def nbt_int_list(values):
    return b"\x03" + struct.pack(">i", len(values)) + b"".join(nbt_int(v) for v in values)


def nbt_compound_list(items):
    # TAG_List of TAG_Compound; items are already-serialised compound bodies (including TAG_End).
    return b"\x0a" + struct.pack(">i", len(items)) + b"".join(items)


def empty_structure():
    palette = tag_compound([("Name", 8, nbt_string("minecraft:air"))])
    body = tag_compound([
        ("DataVersion", 3, nbt_int(3955)),  # 1.21.1
        ("size", 9, nbt_int_list([3, 3, 3])),
        ("palette", 9, b"\x0a" + struct.pack(">i", 1) + palette),
        ("blocks", 9, b"\x0a" + struct.pack(">i", 0)),
        ("entities", 9, b"\x0a" + struct.pack(">i", 0)),
    ])
    # Root compound with empty name, as Minecraft expects.
    root = b"\x0a" + struct.pack(">H", 0) + body
    return gzip.compress(root)


def write(path, data):
    full = os.path.join(ROOT, path)
    os.makedirs(os.path.dirname(full), exist_ok=True)
    mode = "wb"
    with open(full, mode) as f:
        f.write(data)
    print("wrote", path)


def main():
    for item, base, accent in PACKS:
        write(f"src/main/resources/assets/{MODID}/textures/item/{item}.png", texture(base, accent))
    write(f"src/main/resources/data/{MODID}/structure/empty.nbt", empty_structure())


if __name__ == "__main__":
    main()
