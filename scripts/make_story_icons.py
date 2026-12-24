"""Draws the two menu icons of the story corner (pop-up books, evening story) in the sticker style of the other icons.

    python scripts/make_story_icons.py
Needs Pillow. Everything is drawn here: no picture is loaded.
"""
import math
from pathlib import Path
from PIL import Image, ImageChops, ImageDraw, ImageFilter

S = 1024                     # drawn large, then reduced to 256
INK = (36, 28, 84, 255)
OUT = Path(__file__).resolve().parent.parent / "app/src/main/res/drawable-nodpi"


def bez(a, b, c, n=24):
    return [tuple((1 - t) ** 2 * p + 2 * t * (1 - t) * q + t * t * r for p, q, r in zip(a, b, c)) for t in (i / n for i in range(n + 1))]


class Pic:
    def __init__(self):
        self.im = Image.new("RGBA", (S, S), (0, 0, 0, 0)); self.d = ImageDraw.Draw(self.im)

    def shape(self, pts, fill, w=26):
        """Filled shape with a round-cornered dark outline."""
        self.d.polygon(pts, fill=fill)
        if w: self.line(pts + [pts[0]], w)

    def line(self, pts, w=26, color=INK):
        self.d.line(pts, fill=color, width=w, joint="curve")
        for x, y in pts: self.d.ellipse((x - w / 2, y - w / 2, x + w / 2, y + w / 2), fill=color)

    def dot(self, x, y, r, fill): self.d.ellipse((x - r, y - r, x + r, y + r), fill=fill)

    def save(self, name):
        a = self.im.getchannel("A")
        # white sticker border all round
        edge = a.filter(ImageFilter.GaussianBlur(15)).point(lambda v: 255 if v > 10 else 0).filter(ImageFilter.GaussianBlur(3))
        s = Image.new("RGBA", (S, S), (255, 255, 255, 0)); s.putalpha(ImageChops.lighter(edge, a)); s.alpha_composite(self.im)
        s.resize((256, 256), Image.LANCZOS).save(OUT / name, quality=92, method=6)


def star(cx, cy, r, turn=0.0):
    return [(cx + math.sin(turn + i * math.pi / 5) * (r if i % 2 == 0 else r * 0.52), cy - math.cos(turn + i * math.pi / 5) * (r if i % 2 == 0 else r * 0.52)) for i in range(10)]


def book(p, y, cover, page, shade):
    """Open book seen from the front, spine at the middle; y = top of the spine."""
    m = S / 2
    for k in (-1, 1):
        p.shape([(m, y + 60), (m + k * 420, y + 20), (m + k * 420, y + 250), (m, y + 290)], cover)
    for k in (-1, 1):
        top = bez((m, y + 20), (m + k * 190, y - 70), (m + k * 375, y - 10)); low = bez((m + k * 375, y + 195), (m + k * 190, y + 135), (m, y + 235))
        p.shape(top + low, page)
        p.d.polygon([(m + k * 13, y + 40), (m + k * 70, y + 6), (m + k * 70, y + 188), (m + k * 13, y + 214)], fill=shade)


def popup():
    p = Pic(); blue = (126, 178, 255, 255); wall = (236, 226, 255, 255); roof = (255, 158, 190, 255)
    def tower(x, w, top, foot, h):
        p.shape([(x - w, top), (x + w, top), (x + w, foot), (x - w, foot)], wall)
        p.shape([(x - w - 34, top), (x, top - h), (x + w + 34, top)], roof)
    tower(512, 92, 330, 650, 190)
    tower(322, 66, 440, 650, 140); tower(702, 66, 440, 650, 140)
    p.shape([(256, 540), (768, 540), (768, 690), (256, 690)], wall)
    p.shape([(446, 700)] + [(512 - math.cos(math.pi * i / 16) * 66, 610 - math.sin(math.pi * i / 16) * 66) for i in range(17)] + [(578, 700)], (255, 206, 92, 255))
    for x, y in ((512, 420), (322, 505), (702, 505)): p.dot(x, y, 25, INK)
    p.line([(512, 140), (512, 74)], 20); p.shape([(512, 74), (596, 104), (512, 134)], (255, 206, 92, 255), 18)
    book(p, 660, blue, (255, 251, 238, 255), (232, 222, 206, 255))
    p.save("ic_story_popup.webp")


def evening():
    p = Pic(); gold = (255, 222, 116, 255)
    # crescent: outer arc, then the inner one back
    c, r = (500, 330), 250
    o = [(c[0] + math.cos(a) * r, c[1] + math.sin(a) * r) for a in (math.radians(20 + i * 4) for i in range(66))]
    a, b = o[-1], o[0]; inner = bez(a, (c[0] + 20, c[1] + 190), b)[1:-1]
    mid = (c[0] + 105, c[1] - 75); ri = math.hypot(a[0] - mid[0], a[1] - mid[1]); rb = math.hypot(b[0] - mid[0], b[1] - mid[1])
    t0 = math.atan2(a[1] - mid[1], a[0] - mid[0]); t1 = math.atan2(b[1] - mid[1], b[0] - mid[0])
    while t0 < t1: t0 += 2 * math.pi
    inner = [(mid[0] + math.cos(t0 + (t1 - t0) * i / 40) * (ri + (rb - ri) * i / 40), mid[1] + math.sin(t0 + (t1 - t0) * i / 40) * (ri + (rb - ri) * i / 40)) for i in range(1, 40)]
    p.shape(o + inner, gold)
    p.shape(star(650, 250, 92, 0.2), (255, 246, 206, 255), 22); p.shape(star(858, 372, 62, -0.2), (255, 246, 206, 255), 20); p.shape(star(170, 520, 56, 0.1), (255, 246, 206, 255), 20)
    book(p, 660, (150, 126, 236, 255), (255, 247, 226, 255), (232, 218, 200, 255))
    p.save("ic_story_evening.webp")


popup(); evening()
