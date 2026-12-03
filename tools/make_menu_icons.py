#!/usr/bin/env python3
"""Generates the extra menu icons (rounded gradient tile + white glyph) into res/drawable-nodpi."""
import sys
from PIL import Image, ImageDraw, ImageFont
from fontTools.ttLib import TTFont

FONT = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
OUT = sys.argv[1] if len(sys.argv) > 1 else "."
S = 4
W = 96 * S
cmap = TTFont(FONT).getBestCmap()

ICONS = {  # name: (top colour, bottom colour, glyph)
    "folder_messaging": ((70, 150, 230), (25, 90, 180), "✉"),
    "folder_organiser": ((120, 190, 60), (60, 130, 30), "☑"),
    "folder_media": ((235, 120, 160), (180, 50, 100), "♫"),
    "folder_apps": ((150, 110, 220), (90, 60, 170), "❖"),
    "folder_web": ((60, 140, 230), (20, 80, 170), "◎"),
    "folder_store": ((240, 150, 40), (200, 90, 10), "✚"),
    "sms": ((100, 190, 90), (40, 130, 50), "SMS"),
    "mms": ((240, 150, 40), (200, 90, 10), "MMS"),
    "chat": ((70, 170, 160), (20, 110, 110), "☻"),
    "groups": ((90, 160, 220), (40, 100, 170), "☻☻"),
    "speed": ((235, 90, 90), (170, 40, 50), "★"),
    "calls": ((90, 190, 120), (30, 130, 70), "☎"),
    "duration": ((150, 110, 220), (90, 60, 170), "◷"),
    "data": ((60, 140, 230), (20, 80, 170), "⇅"),
    "profiles": ((240, 170, 50), (200, 110, 10), "☼"),
    "themes": ((220, 100, 170), (160, 40, 110), "✿"),
    "display": ((90, 100, 120), (40, 50, 70), "▣"),
    "time": ((50, 170, 200), (20, 100, 150), "◔"),
    "connect": ((70, 130, 230), (30, 70, 170), "⇄"),
    "video": ((200, 60, 70), (140, 20, 40), "▶"),
    "bookmarks": ((230, 190, 50), (190, 130, 10), "⚑"),
    "store": ((240, 150, 40), (200, 90, 10), "✚"),
    "tones": ((150, 110, 220), (90, 60, 170), "♪"),
    "graphics": ((70, 190, 150), (20, 130, 100), "✦"),
    "facebook": ((70, 110, 190), (30, 60, 140), "f"),
    "security": ((110, 120, 140), (50, 60, 80), "✖"),
    "enhance": ((120, 190, 60), (60, 130, 30), "✚"),
    "config": ((90, 100, 120), (40, 50, 70), "☰"),
    "restore": ((235, 90, 90), (170, 40, 50), "↺"),
    "shortcuts": ((240, 170, 50), (200, 110, 10), "➤"),
    "homescreen": ((70, 150, 230), (25, 90, 180), "⌂"),
    "sync": ((70, 190, 150), (20, 130, 100), "⇅"),
}


def tile(c1, c2):
    g = Image.new("RGBA", (W, W))
    d = ImageDraw.Draw(g)
    for y in range(W):
        t = y / W
        d.line([(0, y), (W, y)], fill=tuple(int(c1[i] * (1 - t) + c2[i] * t) for i in range(3)) + (255,))
    m = Image.new("L", (W, W), 0)
    ImageDraw.Draw(m).rounded_rectangle([6 * S, 6 * S, 90 * S, 90 * S], radius=20 * S, fill=255)
    im = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    im.paste(g, (0, 0), m)
    return im


for name, (c1, c2, glyph) in ICONS.items():
    im = tile(c1, c2)
    for ch in glyph:
        if ord(ch) > 127 and ord(ch) not in cmap:
            print("missing glyph", name, hex(ord(ch)))
    size = (44 if len(glyph) > 2 else 38 if len(glyph) == 2 else 58) * S
    if len(glyph) == 3 and glyph.isalpha():
        size = 30 * S
    font = ImageFont.truetype(FONT, size)
    d = ImageDraw.Draw(im)
    bb = d.textbbox((0, 0), glyph, font=font)
    x = (W - (bb[2] - bb[0])) // 2 - bb[0]
    y = (W - (bb[3] - bb[1])) // 2 - bb[1]
    d.text((x, y), glyph, font=font, fill=(255, 255, 255, 255))
    im.resize((96, 96), Image.LANCZOS).save("%s/ic_menu_%s.png" % (OUT, name))
print("ok", len(ICONS))
