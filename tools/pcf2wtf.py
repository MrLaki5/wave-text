#!/usr/bin/env python3
"""Converts X11 "misc-fixed" PCF fonts (public domain) to WaveText's column-bitmap text format.

Output: a `rows=N` line, then one `<hex codepoint> <hex column>,<hex column>...` line per glyph.
Bit 0 of a column is the top row. Blank side columns are trimmed so text is proportional.

Usage: pcf2wtf.py in.pcf.gz rows drop_top out.txt
  drop_top: rows removed from the top of the source cell. Accents that sit there are merged into
  the row below, so accented capitals stay distinguishable.
"""
import gzip
import struct
import sys

KEEP = [(0x20, 0x7E), (0xA0, 0x17F), (0x218, 0x21B), (0x37E, 0x3CE), (0x400, 0x45F), (0x490, 0x491),
        (0x2013, 0x2014), (0x2018, 0x201A), (0x201C, 0x201E), (0x2022, 0x2022), (0x2026, 0x2026),
        (0x20AC, 0x20AC), (0x2190, 0x2193), (0x2660, 0x2666), (0x266A, 0x266B)]


def parse(path):
    d = gzip.open(path).read()
    count = struct.unpack_from("<I", d, 4)[0]
    tables = {}
    for i in range(count):
        kind, _, _, off = struct.unpack_from("<IIII", d, 8 + 16 * i)
        tables[kind] = off

    def begin(kind):
        off = tables[kind]
        fmt = struct.unpack_from("<I", d, off)[0]
        return off + 4, fmt, ">" if fmt & 4 else "<"

    off, fmt, e = begin(4)  # metrics: left, right, width, ascent, descent
    if fmt & 0x100:
        n = struct.unpack_from(e + "H", d, off)[0]
        metrics = [tuple(b - 128 for b in d[off + 2 + 5 * i:off + 7 + 5 * i]) for i in range(n)]
    else:
        n = struct.unpack_from(e + "I", d, off)[0]
        metrics = [struct.unpack_from(e + "5h", d, off + 4 + 12 * i) for i in range(n)]

    off, fmt, e = begin(8)  # bitmaps
    n = struct.unpack_from(e + "I", d, off)[0]
    offsets = struct.unpack_from(e + "%dI" % n, d, off + 4)
    data = off + 4 + 4 * n + 16
    pad, unit, msb = 1 << (fmt & 3), 1 << (fmt >> 4 & 3), bool(fmt & 8)
    lsb_bytes = not fmt & 4

    off, _, e = begin(2)  # accelerators
    ascent, descent = struct.unpack_from(e + "ii", d, off + 8)

    off, _, e = begin(32)  # encodings
    c0, c1, r0, r1, _ = struct.unpack_from(e + "5H", d, off)
    glyphs = {}
    for row in range(r0, r1 + 1):
        for col in range(c0, c1 + 1):
            idx = struct.unpack_from(e + "H", d, off + 10 + 2 * ((row - r0) * (c1 - c0 + 1) + col - c0))[0]
            if idx == 0xFFFF:
                continue
            left, right, width, asc, desc = metrics[idx]
            stride = ((right - left + 7) // 8 + pad - 1) // pad * pad
            cols = [0] * max(width, right)
            for y in range(asc + desc):
                for x in range(right - left):
                    b = x // 8
                    if msb == lsb_bytes:  # byte order differs from bit order: swap inside scan units
                        b ^= unit - 1
                    byte = d[data + offsets[idx] + y * stride + b]
                    if byte >> (7 - x % 8 if msb else x % 8) & 1:
                        cols[left + x] |= 1 << (ascent - asc + y)
            glyphs[row << 8 | col] = cols
    return ascent + descent, glyphs


def main():
    src, rows, drop, out = sys.argv[1], int(sys.argv[2]), int(sys.argv[3]), sys.argv[4]
    height, glyphs = parse(src)
    assert height - drop <= rows, height
    lines = ["rows=%d" % rows]
    for cp in sorted(glyphs):
        if not any(a <= cp <= b for a, b in KEEP):
            continue
        cols = [(c >> drop) | (1 if c & ((1 << drop) - 1) else 0) for c in glyphs[cp]]
        while cols and not cols[0]:
            cols.pop(0)
        while cols and not cols[-1]:
            cols.pop()
        cols = cols or [0] * 3
        lines.append("%x %s" % (cp, ",".join("%x" % c for c in cols)))
    open(out, "w").write("\n".join(lines) + "\n")
    print(out, len(lines) - 1, "glyphs")


main()
