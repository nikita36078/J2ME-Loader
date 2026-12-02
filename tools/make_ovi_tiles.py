#!/usr/bin/env python3
"""Builds offline map tiles for the arigatoMe Maps app (Ovi Maps style).

Usage:  python3 make_ovi_tiles.py MIN_LAT MAX_LAT MIN_LON MAX_LON [zooms, e.g. 13,14,15]
Then copy the 'maps' folder into your emulator folder, so tiles are at <emulator folder>/maps/{z}/{x}/{y}.png
Example (Taytay):  python3 make_ovi_tiles.py 14.535 14.585 121.110 121.165 13,14,15
Needs: pip install pillow
Please respect the tile server's usage policy (small areas only).
"""
import math, os, sys, time, urllib.request
from PIL import Image, ImageEnhance

args = sys.argv[1:]
if len(args) < 4:
    print(__doc__)
    sys.exit(1)
MIN_LAT, MAX_LAT, MIN_LON, MAX_LON = map(float, args[:4])
ZOOMS = [int(z) for z in (args[4] if len(args) > 4 else "13,14,15").split(",")]
OUT = "maps"


def deg2num(lat, lon, z):
    n = 2.0 ** z
    x = int((lon + 180.0) / 360.0 * n)
    y = int((1.0 - math.asinh(math.tan(math.radians(lat))) / math.pi) / 2.0 * n)
    return x, y


def ovi_palette(img):
    r, g, b = img.convert("RGB").split()
    r = r.point(lambda i: min(255, int(i * 1.03)))
    g = g.point(lambda i: min(255, int(i * 1.01)))
    b = b.point(lambda i: int(i * 0.94))
    out = ImageEnhance.Contrast(Image.merge("RGB", (r, g, b))).enhance(0.92)
    return out.quantize(colors=128, method=Image.MEDIANCUT)


for z in ZOOMS:
    x1, y1 = deg2num(MAX_LAT, MIN_LON, z)
    x2, y2 = deg2num(MIN_LAT, MAX_LON, z)
    for x in range(min(x1, x2), max(x1, x2) + 1):
        for y in range(min(y1, y2), max(y1, y2) + 1):
            folder = os.path.join(OUT, str(z), str(x))
            os.makedirs(folder, exist_ok=True)
            path = os.path.join(folder, f"{y}.png")
            if os.path.exists(path):
                continue
            url = f"https://tile.openstreetmap.org/{z}/{x}/{y}.png"
            req = urllib.request.Request(url, headers={"User-Agent": "arigatoMe-tile-builder/1.0"})
            with urllib.request.urlopen(req) as resp:
                ovi_palette(Image.open(resp)).save(path, optimize=True)
            time.sleep(0.3)
print("Done. Copy the 'maps' folder into your emulator folder.")
