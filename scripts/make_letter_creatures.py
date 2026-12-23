# -*- coding: utf-8 -*-
"""
Animaux des lettres qui prennent vie (drawn_*.webp) : ceux que les autocollants de l'appli n'ont pas.

Dessinés entièrement par ce script (ronds, courbes et traits), dans la famille des autres autocollants : contour sombre,
liseré blanc, petits yeux ronds, joues roses. Aucune image extérieure, aucune génération.

Usage (depuis la racine du dépôt) : python scripts/make_letter_creatures.py [--sheet fichier.png]
"""
import math
import sys
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFilter

RES = Path(__file__).resolve().parent.parent / "app/src/main/res/drawable-nodpi"
S, K = 256, 4                    # taille finale, et on dessine quatre fois plus grand
INK = (58, 34, 40)
W = 5.2                          # épaisseur du contour
BLUSH = (255, 158, 158)


def bez(*pts, n=26):
    """Points d'une suite de courbes : p0, puis (c1, c2, p) à chaque fois."""
    out = [pts[0]]
    for i in range(1, len(pts), 3):
        a, b, c, d = out[-1], pts[i], pts[i + 1], pts[i + 2]
        for k in range(1, n + 1):
            u = k / n; v = 1 - u
            out.append(tuple(v ** 3 * a[j] + 3 * v * v * u * b[j] + 3 * v * u * u * c[j] + u ** 3 * d[j] for j in (0, 1)))
    return out


def oval(cx, cy, rx, ry, rot=0, a0=0, a1=360, n=90):
    r = math.radians(rot); out = []
    for k in range(n + 1):
        t = math.radians(a0 + (a1 - a0) * k / n); x, y = rx * math.cos(t), ry * math.sin(t)
        out.append((cx + x * math.cos(r) - y * math.sin(r), cy + x * math.sin(r) + y * math.cos(r)))
    return out


def smooth(pts, n=14):
    """Courbe fermée lisse qui passe par les points."""
    m = len(pts); out = []
    for i in range(m):
        p0, p1, p2, p3 = pts[i - 1], pts[i], pts[(i + 1) % m], pts[(i + 2) % m]
        for k in range(n):
            t = k / n
            out.append(tuple(0.5 * (2 * p1[j] + (p2[j] - p0[j]) * t + (2 * p0[j] - 5 * p1[j] + 4 * p2[j] - p3[j]) * t * t + (3 * p1[j] - p0[j] - 3 * p2[j] + p3[j]) * t ** 3) for j in (0, 1)))
    return out


class Pic:
    def __init__(self):
        self.im = Image.new("RGBA", (S * K, S * K), (0, 0, 0, 0)); self.d = ImageDraw.Draw(self.im)

    def line(self, pts, w=W, c=INK, im=None):
        d = ImageDraw.Draw(im) if im else self.d
        q = [(x * K, y * K) for x, y in pts]; r = w * K / 2
        # une suite de ronds très serrés : ni fente ni angle dans les courbes épaisses
        for (x0, y0), (x1, y1) in zip(q, q[1:]):
            n = max(1, math.ceil(math.hypot(x1 - x0, y1 - y0) / max(1.0, r * 0.12)))
            for k in range(n + 1):
                x = x0 + (x1 - x0) * k / n; y = y0 + (y1 - y0) * k / n
                d.ellipse((x - r, y - r, x + r, y + r), fill=c)

    def mask(self, pts):
        m = Image.new("L", self.im.size, 0); ImageDraw.Draw(m).polygon([(x * K, y * K) for x, y in pts], fill=255)
        return m

    def fill(self, pts, c, edge=True, inside=None, shade=True):
        """Forme pleine ; [inside] : dessine des motifs qui ne débordent pas."""
        m = self.mask(pts); lay = Image.new("RGBA", self.im.size, c + (255,))
        if inside:
            inside(ImageDraw.Draw(lay), lay)
        if shade:      # le bas un peu plus soutenu, comme les autres autocollants
            low = ImageChops.subtract(m, ImageChops.offset(m, 0, round(-7 * K)))
            lay.alpha_composite(Image.merge("RGBA", [Image.new("L", m.size, v) for v in INK] + [low.point(lambda v: v * 26 // 255)]))
        self.im.paste(lay, (0, 0), m); self.d = ImageDraw.Draw(self.im)
        if edge:
            self.line(pts + pts[:2])

    def dot(self, x, y, r, c=INK, ry=None):
        ry = ry or r
        self.d.ellipse(((x - r) * K, (y - ry) * K, (x + r) * K, (y + ry) * K), fill=c)

    def blush(self, x, y, r=12):
        lay = Image.new("RGBA", self.im.size, (0, 0, 0, 0))
        ImageDraw.Draw(lay).ellipse(((x - r) * K, (y - r * 0.72) * K, (x + r) * K, (y + r * 0.72) * K), fill=BLUSH + (150,))
        self.im.alpha_composite(lay); self.d = ImageDraw.Draw(self.im)

    def face(self, x, y, gap=25, eye=6.6, mouth=True, cheeks=True, my=7, cg=None):
        for s in (-1, 1):
            self.dot(x + s * gap, y, eye); self.dot(x + s * gap - eye * 0.3, y - eye * 0.38, eye * 0.32, (255, 255, 255))
            if cheeks:
                self.blush(x + s * (cg or gap + 15), y + 14)
        if mouth:
            for s in (-1, 1):
                self.line(oval(x + s * 4.6, y + my, 4.6, 4.2, 0, 0, 180, 20), 3.4)

    def save(self, name):
        box = self.im.getbbox(); im = self.im
        a = im.getchannel("A"); b = 6
        fat = a.filter(ImageFilter.GaussianBlur(b * K * 0.55)).point(lambda v: 255 if v > 26 else 0).filter(ImageFilter.GaussianBlur(K * 0.6))
        out = Image.new("RGBA", im.size, (255, 255, 255, 0)); out.putalpha(ImageChops.lighter(fat, a)); out.alpha_composite(im)
        box = out.getbbox(); side = max(box[2] - box[0], box[3] - box[1]); sq = Image.new("RGBA", (side, side), (0, 0, 0, 0))
        sq.paste(out.crop(box), ((side - box[2] + box[0]) // 2, (side - box[3] + box[1]) // 2))
        sq = sq.resize((S, S), Image.LANCZOS); sq.save(RES / f"drawn_{name}.webp", quality=92, method=6)
        return sq


def poly(d, pts, c):
    d.polygon([(x * K, y * K) for x, y in pts], fill=c + (255,))


def ell(d, x, y, rx, ry, c):
    d.ellipse(((x - rx) * K, (y - ry) * K, (x + rx) * K, (y + ry) * K), fill=c + (255,))


HEAD = [(128, 62), (178, 72), (210, 112), (212, 158), (184, 196), (128, 206), (72, 196), (44, 158), (46, 112), (78, 72)]


def ears(p, c, inner, x=66, y=66, rx=20, ry=30, rot=-28):
    for s in (-1, 1):
        cx = 128 + s * (128 - x)
        p.fill(oval(cx, y, rx, ry, -s * rot), c); p.fill(oval(cx, y + 3, rx * 0.52, ry * 0.58, -s * rot), inner, edge=False, shade=False)


def zebra():
    p = Pic(); ears(p, (255, 255, 255), (255, 200, 205), x=70, y=62)
    def stripes(d, lay):
        dark = (74, 66, 84)
        poly(d, [(112, 50), (144, 50), (128, 116)], dark); poly(d, [(78, 60), (98, 56), (100, 100)], dark); poly(d, [(178, 60), (158, 56), (156, 100)], dark)
        for s in (-1, 1):
            for y, l in ((116, 34), (142, 24)):
                poly(d, [(128 + s * 90, y - 11), (128 + s * 90, y + 9), (128 + s * (90 - l), y + 4)], dark)
        ell(d, 128, 204, 50, 36, (108, 98, 120))
    p.fill(smooth(HEAD), (255, 255, 255), inside=stripes)
    p.fill(smooth([(110, 66), (104, 36), (120, 44), (128, 24), (138, 44), (152, 36), (146, 66)]), (74, 66, 84))
    p.face(128, 138, 32, mouth=False); p.dot(116, 182, 4.5); p.dot(140, 182, 4.5)
    return p.save("zebra")


def yak():
    p = Pic()
    for s in (-1, 1):
        p.fill(bez((128 + s * 62, 88), (128 + s * 104, 92), (128 + s * 112, 60), (128 + s * 98, 34), (128 + s * 96, 58), (128 + s * 84, 68), (128 + s * 58, 66)), (250, 232, 200))
        p.fill(oval(128 + s * 88, 118, 25, 13, s * 24), (146, 100, 74))
    p.fill(smooth(HEAD), (166, 116, 86), inside=lambda d, l: ell(d, 128, 190, 52, 34, (240, 212, 186)))
    p.face(128, 142, 34, mouth=False); p.dot(114, 176, 4.6); p.dot(142, 176, 4.6)
    p.line(oval(128, 184, 9, 6, 0, 0, 180, 20), 3.4)
    fringe = [(74, 82), (92, 54), (128, 44), (164, 54), (182, 82), (178, 112), (164, 104), (156, 124), (142, 108), (128, 128), (114, 108), (100, 124), (92, 104), (78, 112)]
    p.fill(smooth(fringe, 8), (122, 80, 58))
    return p.save("yak")


def giraffe():
    p = Pic()
    for s in (-1, 1):
        p.line([(128 + s * 24, 76), (128 + s * 28, 38)], 15); p.line([(128 + s * 24, 76), (128 + s * 28, 42)], 6, (255, 216, 122)); p.fill(oval(128 + s * 29, 32, 12, 12), (150, 92, 58))
    ears(p, (255, 216, 122), (255, 190, 170), x=50, y=94, rx=15, ry=29, rot=-62)
    def spots(d, l):
        for x, y, r in ((92, 78, 15), (164, 76, 14), (62, 122, 13), (196, 124, 12), (128, 88, 12)):
            ell(d, x, y, r, r * 0.85, (214, 142, 76))
        ell(d, 128, 192, 58, 36, (255, 240, 212))
    p.fill(smooth(HEAD), (255, 216, 122), inside=spots)
    p.face(128, 138, 34, mouth=False); p.dot(115, 172, 4.4); p.dot(141, 172, 4.4)
    p.line(oval(128, 180, 10, 7, 0, 0, 180, 20), 3.4)
    return p.save("giraffe")


def jaguar():
    p = Pic()
    for s in (-1, 1):
        p.fill(oval(128 + s * 62, 74, 24, 24), (255, 186, 84)); p.fill(oval(128 + s * 62, 76, 12, 12), (112, 70, 58), edge=False, shade=False)
    def spots(d, l):
        for x, y, r in ((98, 86, 11), (128, 78, 11), (158, 86, 11), (62, 116, 11), (194, 116, 11), (60, 152, 9), (196, 152, 9), (112, 106, 7), (144, 106, 7)):
            ell(d, x, y, r, r * 0.9, (112, 70, 58)); ell(d, x, y, r * 0.45, r * 0.4, (240, 158, 62))
        ell(d, 128, 190, 48, 32, (255, 246, 226))
    p.fill(smooth(HEAD), (255, 186, 84), inside=spots)
    p.face(128, 140, 33, my=32); p.fill(oval(128, 162, 9, 6), (112, 70, 58), shade=False)
    return p.save("jaguar")


def iguana():
    p = Pic()
    tail = bez((172, 176), (214, 186), (236, 160), (222, 132), (218, 122), (204, 126), (208, 138), (214, 156), (196, 160), (176, 148))
    p.fill(tail, (120, 206, 128))
    for x, y, r in ((82, 204, 1), (164, 206, 1)):
        p.fill(oval(x, y, 21, 12), (104, 190, 114))
    spikes = [(96, 78), (112, 40), (128, 72), (150, 48), (152, 84), (182, 68), (174, 102), (206, 98), (188, 128), (208, 140), (186, 152)]
    p.fill(spikes + [(130, 140)], (255, 158, 96))
    p.fill(smooth([(110, 92), (150, 96), (184, 124), (192, 168), (170, 202), (120, 208), (78, 198), (70, 164)]), (132, 216, 138), inside=lambda d, l: ell(d, 104, 188, 36, 32, (226, 248, 200)))
    p.fill(smooth([(84, 62), (124, 66), (146, 96), (138, 130), (98, 144), (52, 138), (30, 114), (44, 80)]), (132, 216, 138))
    p.dot(66, 98, 7); p.dot(63.5, 95, 2.3, (255, 255, 255)); p.dot(108, 98, 7); p.dot(105.5, 95, 2.3, (255, 255, 255))
    p.blush(48, 116, 10); p.blush(122, 116, 10); p.line(oval(84, 112, 15, 10, 0, 15, 165, 20), 3.6)
    return p.save("iguana")


def narwhal():
    p = Pic()
    horn = [(60, 92), (14, 26), (78, 74)]
    p.fill(horn, (255, 240, 200))
    for t in (0.3, 0.52, 0.72):
        p.line([(60 + (14 - 60) * t, 92 + (26 - 92) * t), (78 + (14 - 78) * t, 74 + (26 - 74) * t)], 3, (222, 176, 110))
    p.fill(bez((204, 150), (214, 126), (208, 104), (190, 92), (214, 88), (228, 98), (230, 112), (236, 98), (250, 98), (252, 112), (246, 136), (232, 160), (212, 172)), (146, 176, 224))
    body = bez((40, 132), (42, 78), (112, 62), (154, 92), (182, 112), (196, 140), (222, 142), (220, 186), (162, 214), (112, 212), (64, 210), (38, 176), (40, 132))
    p.fill(body, (164, 192, 236), inside=lambda d, l: ell(d, 96, 206, 84, 46, (246, 250, 255)))
    for x, y, r in ((132, 100, 6), (150, 116, 5), (118, 90, 4), (170, 134, 4)):
        p.dot(x, y, r, (120, 150, 206))
    p.fill(bez((122, 176), (140, 182), (150, 202), (142, 220), (122, 218), (108, 200), (110, 184), (113, 178), (117, 176), (122, 176)), (146, 176, 224))
    p.dot(66, 136, 7); p.dot(63.5, 133, 2.3, (255, 255, 255)); p.dot(106, 136, 7); p.dot(103.5, 133, 2.3, (255, 255, 255))
    p.blush(52, 154, 10); p.blush(122, 154, 10); p.line(oval(85, 148, 9, 7, 0, 0, 180, 20), 3.6)
    return p.save("narwhal")


def snail():
    p = Pic()
    for x, dx in ((60, -10), (84, 8)):
        p.line([(x, 112), (x + dx, 66)], 12); p.line([(x, 112), (x + dx, 68)], 3.4, (255, 226, 176)); p.fill(oval(x + dx, 60, 9.5, 9.5), (255, 226, 176))
    body = bez((44, 120), (46, 92), (100, 92), (100, 124), (102, 160), (124, 180), (160, 184), (204, 186), (226, 192), (238, 206), (240, 214), (232, 216), (224, 216), (180, 216), (120, 218), (86, 214), (52, 210), (40, 160), (44, 120))
    p.fill(body, (255, 226, 176))
    p.fill(oval(156, 132, 62, 60), (255, 152, 168))
    spiral = [(156 + 2 + (50 - 46 * k / 100) * math.cos(math.radians(80 + 7.6 * k)), 134 + (47 - 44 * k / 100) * math.sin(math.radians(80 + 7.6 * k))) for k in range(0, 101)]
    p.line(spiral, 8, (255, 206, 128)); p.line(spiral, 2.6, (214, 96, 118))
    p.face(72, 134, 14, 5.6, cheeks=False, my=7); p.blush(50, 148, 7); p.blush(92, 148, 7)
    return p.save("snail")


def turtle():
    p = Pic()
    for x, y, r in ((106, 200, 14), (188, 200, -14)):
        p.fill(oval(x, y, 20, 17, r), (150, 214, 142))
    p.fill([(226, 176), (248, 190), (222, 194)], (150, 214, 142))
    def scutes(d, l):
        for x, y, r in ((146, 118, 25), (100, 150, 17), (194, 150, 17), (146, 172, 18)):
            pts = [(x + r * math.cos(math.radians(60 * k + 30)), y + r * 0.88 * math.sin(math.radians(60 * k + 30))) for k in range(6)]; poly(d, pts, (255, 214, 130))
    p.fill(bez((78, 186), (70, 116), (106, 72), (150, 72), (198, 72), (230, 120), (226, 186), (190, 202), (112, 202), (78, 186)), (236, 160, 96), inside=scutes)
    p.line(bez((76, 180), (110, 200), (190, 200), (227, 180)), 13); p.line(bez((78, 180), (112, 199), (190, 199), (225, 180)), 6, (255, 232, 176))
    p.fill(oval(60, 136, 42, 40), (166, 226, 154))
    p.face(58, 136, 17, 6.2, my=6, cg=26)
    return p.save("turtle")


def jellyfish():
    p = Pic()
    for i, x in enumerate((78, 104, 130, 156, 180)):
        s = 1 if i % 2 else -1; L = 74 if i % 2 else 60
        q = [(x + s * 9 * math.sin(k / 24 * 2 * math.pi), 146 + L * k / 24) for k in range(25)]
        p.line(q, 17); p.line(q, 8, (214, 176, 255) if i % 2 else (255, 184, 218))
    dome = bez((44, 144), (34, 72), (86, 34), (128, 34), (172, 34), (222, 72), (212, 144), (208, 164), (190, 164), (184, 152), (178, 168), (152, 168), (146, 154), (140, 170), (116, 170), (110, 154), (104, 168), (78, 168), (72, 152), (66, 164), (48, 164), (44, 144))
    p.fill(dome, (240, 178, 232), inside=lambda d, l: [ell(d, x, y, r, r * .8, (255, 214, 244)) for x, y, r in ((82, 72, 13), (112, 54, 8), (176, 76, 10))])
    p.face(128, 112, 27)
    return p.save("jellyfish")


def butterfly():
    p = Pic()
    for s in (-1, 1):
        m = lambda x, y: (128 + s * x, y)
        p.fill(bez(m(8, 124), m(18, 60), m(74, 28), m(100, 56), m(118, 82), m(98, 128), m(8, 138)), (255, 168, 100), inside=lambda d, l: (ell(d, *m(68, 82), 21, 21, (255, 222, 130)), ell(d, *m(68, 82), 9, 9, (255, 132, 150))))
        p.fill(bez(m(8, 134), m(60, 126), m(92, 150), m(82, 182), m(72, 212), m(26, 204), m(8, 158)), (255, 142, 168), inside=lambda d, l: ell(d, *m(52, 170), 13, 13, (255, 222, 130)))
        p.line(bez(m(6, 88), m(8, 66), m(20, 52), m(32, 50)), 4.6); p.dot(*m(33, 50), 6)
    p.fill(oval(128, 154, 13, 48), (126, 92, 128)); p.fill(oval(128, 104, 25, 24), (255, 226, 190))
    p.face(128, 104, 10.5, 4.8, cheeks=False, my=6); p.blush(110, 113, 5); p.blush(146, 113, 5)
    return p.save("butterfly")


def flamingo(name="flamingo", pink=(255, 164, 190), deep=(236, 112, 146), leg=(255, 132, 150), beak=(255, 236, 214)):
    p = Pic()
    for x, k in ((140, 0), (164, 1)):
        q = [(x, 168), (x, 226)] if not k else [(x, 168), (x + 16, 196), (x - 14, 206)]
        p.line(q, 10); p.line(q, 3.2, leg)
    p.line([(132, 228), (150, 228)], 7)
    neck = bez((112, 154), (66, 142), (78, 108), (98, 92), (112, 80), (112, 62), (96, 52))
    p.line(neck, 32)
    p.fill(bez((92, 142), (100, 108), (160, 98), (196, 118), (214, 116), (230, 118), (240, 130), (226, 160), (190, 182), (146, 182), (112, 180), (88, 166), (92, 142)), pink)
    p.line(neck, 21.6, pink)
    p.fill(oval(86, 54, 33, 29), pink); p.line(bez((108, 76), (112, 70), (112, 66), (110, 62)), 15, pink)
    p.fill(bez((58, 50), (36, 48), (22, 62), (28, 84), (40, 78), (54, 74), (62, 66)), beak); p.fill(bez((32, 66), (24, 74), (26, 80), (28, 84), (36, 80), (42, 78), (46, 74)), INK, shade=False)
    p.dot(80, 50, 6.4); p.dot(77.8, 47.5, 2.1, (255, 255, 255)); p.blush(92, 64, 8)
    p.line(bez((132, 138), (150, 154), (180, 152), (200, 136)), 4.4, deep); p.line(bez((146, 156), (162, 166), (180, 162), (192, 154)), 4.4, deep)
    if name == "heron":      # la longue plume noire derrière la tête
        p.line(bez((88, 30), (112, 22), (128, 30), (140, 46)), 6)
    return p.save(name)


def heron():
    return flamingo("heron", (176, 200, 226), (104, 132, 172), (240, 170, 96), (255, 206, 112))


def raccoon():
    p = Pic(); grey = (178, 182, 198); dark = (92, 88, 108)
    ears(p, grey, (255, 226, 226), x=68, y=68, rx=22, ry=28)
    def mask_(d, l):
        poly(d, [(128, 40), (150, 60), (138, 128), (118, 128), (106, 60)], (150, 154, 172))
        for s in (-1, 1):
            ell(d, 128 + s * 40, 136, 38, 21, dark); ell(d, 128 + s * 42, 108, 30, 9, (255, 255, 255))
        ell(d, 128, 188, 58, 34, (255, 255, 255))
    p.fill(smooth(HEAD), grey, inside=mask_)
    for s in (-1, 1):
        p.dot(128 + s * 34, 137, 9, (255, 255, 255))
    p.face(128, 137, 34, my=31, cg=54); p.fill(oval(128, 160, 9, 6.4), INK, shade=False)
    return p.save("raccoon")


def shark():
    p = Pic(); blue = (142, 178, 214)
    p.fill(bez((120, 82), (128, 44), (158, 30), (176, 34), (164, 58), (168, 84), (176, 102)), blue)
    p.fill(bez((204, 134), (214, 104), (228, 84), (246, 78), (242, 104), (238, 122), (232, 136), (242, 146), (248, 162), (246, 178), (226, 176), (212, 168), (202, 158)), blue)
    p.fill(bez((20, 134), (40, 84), (104, 72), (146, 84), (178, 94), (196, 126), (222, 138), (222, 158), (186, 194), (132, 204), (72, 206), (28, 180), (20, 134)), blue, inside=lambda d, l: ell(d, 84, 202, 100, 46, (248, 251, 255)))
    p.fill(bez((116, 176), (136, 182), (156, 204), (152, 226), (128, 224), (104, 206), (104, 186), (107, 179), (111, 177), (116, 176)), blue)
    for x in (152, 162, 172):
        p.line(oval(x - 10, 142, 12, 17, 0, -50, 50, 20), 3.6)
    for x in (54, 98):
        p.dot(x, 130, 7); p.dot(x - 2.4, 127, 2.3, (255, 255, 255))
    p.blush(38, 150, 10); p.blush(116, 150, 10)
    q = oval(76, 146, 24, 15, 0, 10, 170, 40); p.line(q, 3.8)
    for x in (62, 76, 90):
        p.fill([(x - 5, 159), (x + 5, 159), (x, 167)], (255, 255, 255), shade=False)
    return p.save("shark")


def spider():
    p = Pic(); c = (150, 124, 190)
    for s in (-1, 1):
        for y0, mx, my, ex, ey in ((108, 92, 64, 104, 112), (122, 104, 92, 116, 146), (140, 104, 130, 112, 184), (154, 86, 164, 88, 214)):
            q = bez((128 + s * 50, y0), (128 + s * mx * 0.8, my), (128 + s * mx, my), (128 + s * ex, ey)); p.line(q, 13); p.line(q, 5, (176, 150, 214))
    p.fill(smooth([(128, 62), (172, 74), (196, 112), (190, 158), (160, 188), (96, 188), (66, 158), (60, 112), (84, 74)]), c, inside=lambda d, l: [ell(d, x, y, r, r * .85, (184, 160, 222)) for x, y, r in ((98, 88, 11), (120, 76, 6), (164, 92, 8))])
    p.face(128, 134, 28)
    return p.save("spider")


def hedgehog():
    p = Pic()
    pts = []
    for k in range(27):
        a = math.radians(150 + k * 9.6); r = 92 if k % 2 else 73
        pts.append((138 + r * math.cos(a), 140 + r * 0.95 * math.sin(a)))
    for x in (104, 166):
        p.fill(oval(x, 212, 17, 10), (255, 214, 176))
    p.fill(pts + [(140, 206)], (150, 108, 90)); p.fill(oval(142, 146, 68, 63), (150, 108, 90), edge=False, shade=False)
    for x, y in ((150, 88), (182, 108), (196, 142), (168, 130), (186, 172), (158, 164)):
        p.line([(x, y), (x + 9, y - 11)], 4, (112, 76, 66))
    p.fill(smooth([(98, 98), (124, 106), (136, 140), (134, 184), (108, 208), (68, 200), (50, 176), (28, 164), (30, 150), (52, 142), (66, 110)]), (255, 228, 194))
    p.fill(oval(31, 156, 10, 9), INK, shade=False); p.fill(oval(116, 104, 13, 13), (255, 206, 176))
    p.dot(70, 146, 6.8); p.dot(67.6, 143.4, 2.2, (255, 255, 255)); p.dot(104, 148, 6.8); p.dot(101.6, 145.4, 2.2, (255, 255, 255))
    p.blush(62, 168, 9); p.blush(116, 170, 10); p.line(oval(80, 166, 9, 6.5, 0, 0, 180, 20), 3.6)
    return p.save("hedgehog")


def octopus():
    p = Pic(); c = (255, 150, 128)
    for x, dx in ((58, -30), (88, -16), (168, 16), (198, 30)):
        q = bez((x, 150), (x, 190), (x + dx * 0.4, 208), (x + dx, 202)); p.line(q, 30)
    for x, dx in ((58, -30), (88, -16), (168, 16), (198, 30)):
        q = bez((x, 150), (x, 190), (x + dx * 0.4, 208), (x + dx, 202)); p.line(q, 20, c)
    q = bez((128, 160), (128, 190), (124, 206), (128, 212)); p.line(q, 32); p.line(q, 22, c)
    p.fill(smooth([(128, 34), (180, 50), (206, 98), (196, 146), (164, 172), (92, 172), (60, 146), (50, 98), (76, 50)]), c, inside=lambda d, l: [ell(d, x, y, r, r * .85, (255, 188, 164)) for x, y, r in ((88, 72, 12), (112, 56, 7), (174, 78, 9))])
    p.face(128, 122, 29)
    return p.save("octopus")


if __name__ == "__main__":
    all_ = [f() for f in (zebra, yak, giraffe, jaguar, iguana, narwhal, snail, turtle, jellyfish, butterfly, flamingo, hedgehog, octopus, heron, raccoon, shark, spider)]
    if "--sheet" in sys.argv:
        sh = Image.new("RGB", (5 * 262, 4 * 262), (60, 58, 140))
        for i, im in enumerate(all_):
            sh.paste(im, (i % 5 * 262 + 3, i // 5 * 262 + 3), im)
        sh.save(sys.argv[sys.argv.index("--sheet") + 1])
