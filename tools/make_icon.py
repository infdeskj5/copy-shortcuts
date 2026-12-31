"""Gera windows/icon.ico (PNG embutido, multi-tamanho) usando apenas a stdlib."""
import struct, zlib, sys, os

BLUE = (59, 111, 224)
LIGHT = (191, 211, 255)
WHITE = (255, 255, 255)

def rr(x, y, x0, y0, x1, y1, r):
    if x < x0 or x > x1 or y < y0 or y > y1:
        return False
    cx = min(max(x, x0 + r), x1 - r)
    cy = min(max(y, y0 + r), y1 - r)
    return (x - cx) ** 2 + (y - cy) ** 2 <= r * r

SHAPES = [  # (cor, x0, y0, x1, y1, raio) em coordenadas 0..1, desenhadas em ordem
    (BLUE, 0.04, 0.04, 0.96, 0.96, 0.20),
    (LIGHT, 0.22, 0.18, 0.62, 0.66, 0.06),
    (BLUE, 0.345, 0.305, 0.795, 0.835, 0.08),
    (WHITE, 0.38, 0.34, 0.76, 0.80, 0.06),
    (BLUE, 0.45, 0.45, 0.69, 0.50, 0.025),
    (BLUE, 0.45, 0.555, 0.69, 0.605, 0.025),
    (BLUE, 0.45, 0.66, 0.62, 0.71, 0.025),
]

def render(size, ss=4):
    rows = []
    for py in range(size):
        row = bytearray([0])
        for px in range(size):
            acc = [0, 0, 0, 0]
            for sy in range(ss):
                for sx in range(ss):
                    x = (px + (sx + 0.5) / ss) / size
                    y = (py + (sy + 0.5) / ss) / size
                    col = None
                    for c, *b in SHAPES:
                        if rr(x, y, *b):
                            col = c
                    if col:
                        acc[0] += col[0]; acc[1] += col[1]; acc[2] += col[2]; acc[3] += 1
            n = ss * ss
            if acc[3]:
                row += bytes([acc[0] // acc[3], acc[1] // acc[3], acc[2] // acc[3], 255 * acc[3] // n])
            else:
                row += b"\0\0\0\0"
        rows.append(bytes(row))
    raw = b"".join(rows)
    def chunk(t, d):
        return struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xFFFFFFFF)
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", size, size, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))

def main(out):
    sizes = [16, 24, 32, 48, 64, 128, 256]
    pngs = [render(s) for s in sizes]
    header = struct.pack("<HHH", 0, 1, len(sizes))
    offset = 6 + 16 * len(sizes)
    entries = b""
    for s, p in zip(sizes, pngs):
        entries += struct.pack("<BBBBHHII", s % 256, s % 256, 0, 0, 1, 32, len(p), offset)
        offset += len(p)
    with open(out, "wb") as f:
        f.write(header + entries + b"".join(pngs))

if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(__file__), "..", "windows", "icon.ico"))
