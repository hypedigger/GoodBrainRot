# -*- coding: utf-8 -*-
"""
La police du yéti : les lettres de Rubik Black, retaillées à la hache. Chaque courbe devient quelques coups francs, chaque
coin est un peu ébréché ; rien de rond, rien de gonflé. Sert au logo, aux textes et aux chiffres en relief du jeu.

    python scripts/make_ice_font.py SORTIE.ttf
Rubik est sous licence OFL 1.1, sans nom réservé ; la police retaillée porte un autre nom.
"""
import sys
import zlib

import numpy as np
from fontTools import subset
from fontTools.pens.recordingPen import DecomposingRecordingPen
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.ttLib import TTFont

SRC = "app/src/main/res/font/rubik_black.ttf"
TEXT = "".join(chr(c) for c in range(32, 127)) + "ÀÁÂÇÈÉÊËÌÍÎÏÑÒÓÔÖÙÚÛÜàáâçèéêëìíîïñòóôöùúûü¡¿«»’‘“”–—…·×ŒœАБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯабвгдеёжзийклмнопрстуфхцчшщъыьэюя\u00a0\u202f"


def flat(rec):
    """Les contours, en points serrés."""
    out = []; cur = []
    for op, a in rec:
        if op == "moveTo": cur = [a[0]]
        elif op == "lineTo": cur.append(a[0])
        elif op == "qCurveTo":
            p0 = cur[-1]; pts = list(a)
            for i in range(len(pts) - 1):
                c = pts[i]; e = pts[i + 1] if i == len(pts) - 2 else ((pts[i][0] + pts[i + 1][0]) / 2, (pts[i][1] + pts[i + 1][1]) / 2)
                for t in np.linspace(0, 1, 9)[1:]: cur.append(((1 - t) ** 2 * p0[0] + 2 * t * (1 - t) * c[0] + t * t * e[0], (1 - t) ** 2 * p0[1] + 2 * t * (1 - t) * c[1] + t * t * e[1]))
                p0 = e
        elif op in ("closePath", "endPath"): out.append(np.array(cur, float))
    return out


def rdp(p, eps):
    if len(p) < 3: return p
    a, b = p[0], p[-1]; d = b - a; n = np.hypot(*d); q = p[1:-1] - a
    dist = np.hypot(q[:, 0], q[:, 1]) if n < 1e-6 else np.abs(d[0] * q[:, 1] - d[1] * q[:, 0]) / n
    i = int(dist.argmax()) + 1
    return np.vstack([rdp(p[:i + 1], eps)[:-1], rdp(p[i:], eps)]) if dist.max() > eps else np.vstack([a, b])


def area(p): x, y = p[:, 0], p[:, 1]; return .5 * float(np.sum(x * np.roll(y, -1) - np.roll(x, -1) * y))


def hew(p, r, eps, chip):
    """Quelques coups francs au lieu d'une courbe, puis les coins cassés."""
    if len(p) > 1 and np.allclose(p[0], p[-1]): p = p[:-1]
    i = int(np.argmin(p[:, 0] + p[:, 1])); p = np.roll(p, -i, 0); j = int(np.hypot(*(p - p[0]).T).argmax())
    q = np.vstack([rdp(p[:j + 1], eps)[:-1], rdp(np.vstack([p[j:], p[:1]]), eps)[:-1]])
    # deux points trop proches n'en font qu'un
    keep = [k for k in range(len(q)) if np.hypot(*(q[k] - q[k - 1])) > 20]; q = q[keep] if len(keep) >= 3 else q; n = len(q); out = []
    for k in range(n):
        a, b, c = q[k - 1], q[k], q[(k + 1) % n]; u, v = a - b, c - b; lu, lv = np.hypot(*u), np.hypot(*v); u, v = u / lu, v / lv; turn = float(u @ v)
        if turn > -.55 and min(lu, lv) > 60 and chip:    # un vrai coin : il saute, jamais deux fois pareil
            s = chip * r.uniform(.35, 1.25); w = s * r.uniform(.5, 1.5); out += [b + u * min(s, lu * .36), b + v * min(w, lv * .36)]
        else: out.append(b + r.normal(0, 3.2, 2))
    return np.array(out)


def build(out):
    f = TTFont(SRC); o = subset.Options(); o.layout_features = ["kern"]; o.name_IDs = ["*"]; o.notdef_outline = True; o.hinting = False
    s = subset.Subsetter(o); s.populate(text=TEXT); s.subset(f); gs = f.getGlyphSet(); glyf = f["glyf"]; new = {}
    for g in f.getGlyphOrder():
        pen = DecomposingRecordingPen(gs); gs[g].draw(pen); pen2 = TTGlyphPen(None)
        for k, p in enumerate(flat(pen.value)):
            if len(p) < 3: continue
            r = np.random.default_rng(zlib.crc32(g.encode()) + k); size = np.ptp(p, 0).max(); hole = area(p) > 0
            if hole and size < 190: c = (p.max(0) + p.min(0)) / 2; p = c + (p - c) * np.array([1.30, 1.42])   # les yeux du 6, du 8, du 9 restent ouverts en petit
            q = hew(p, r, (17 if hole else 26) if size > 260 else 11, 30 if size > 260 and not hole else 0); q = [(int(round(x)), int(round(y))) for x, y in q]
            if (area(np.array(q, float)) > 0) != hole: q = q[::-1]
            pen2.moveTo(q[0]); [pen2.lineTo(v) for v in q[1:]]; pen2.closePath()
        new[g] = pen2.glyph()
    for g, v in new.items(): glyf[g] = v; v.recalcBounds(glyf); f["hmtx"][g] = (f["hmtx"][g][0] + 6, getattr(v, "xMin", 0) if v.numberOfContours else 0)
    for n in f["name"].names:
        t = {1: "GoodBrainRot Ice", 3: "GoodBrainRot-Ice", 4: "GoodBrainRot Ice", 6: "GoodBrainRot-Ice", 16: "GoodBrainRot Ice"}.get(n.nameID)
        if t: n.string = t
    f.save(out); print(out, len(new), "lettres")


if __name__ == "__main__": build(sys.argv[1])
