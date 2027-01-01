# -*- coding: utf-8 -*-
"""
Les dix chiffres de glace du lancer du yéti, en volume : le contour vient de la police taillée (make_ice_font.py), la face
est fendue en éclats plats, les bords sont biseautés. Écrit IceDigits.kt.

    python scripts/make_ice_digits.py Ice.ttf SORTIE.kt
"""
import sys

import numpy as np
from fontTools.pens.recordingPen import DecomposingRecordingPen
from fontTools.ttLib import TTFont
from scipy.spatial import Delaunay

CH, DEEP = .070, .17          # largeur du biseau, demi-épaisseur


def contours(f, ch):
    gs = f.getGlyphSet(); pen = DecomposingRecordingPen(gs); gs[f.getBestCmap()[ord(ch)]].draw(pen); out = []
    for op, a in pen.value:
        if op == "moveTo": out.append([a[0]])
        elif op == "lineTo": out[-1].append(a[0])
    return [np.array(c, float) / 700 for c in out]


def inset(p, k):
    """Le contour rentré de [k] vers l'intérieur de la matière (à droite du sens de parcours d'une police TrueType)."""
    n = len(p); q = np.zeros_like(p)
    for i in range(n):
        u = p[i] - p[i - 1]; v = p[(i + 1) % n] - p[i]; u /= np.hypot(*u); v /= np.hypot(*v); a = np.array([u[1], -u[0]]); b = np.array([v[1], -v[0]]); m = a + b; q[i] = p[i] + m * (k / max(.45, 1 + a @ b))
    return q


def inside(cs, pts):
    w = np.zeros(len(pts), int)
    for c in cs:
        a = c; b = np.roll(c, -1, 0)
        for (x0, y0), (x1, y1) in zip(a, b):
            up = (y0 <= pts[:, 1]) & (y1 > pts[:, 1]); dn = (y0 > pts[:, 1]) & (y1 <= pts[:, 1]); s = (x1 - x0) * (pts[:, 1] - y0) - (pts[:, 0] - x0) * (y1 - y0); w += (up & (s > 0)).astype(int) - (dn & (s < 0)).astype(int)
    return w != 0


def dense(c, step):
    out = []
    for a, b in zip(c, np.roll(c, -1, 0)): n = max(1, int(np.ceil(np.hypot(*(b - a)) / step))); out += [a + (b - a) * i / n for i in range(n)]
    return np.array(out)


def digit(f, d):
    cs = contours(f, str(d)); x0 = min(c[:, 0].min() for c in cs); x1 = max(c[:, 0].max() for c in cs); mid = np.array([(x0 + x1) / 2, .5]); cs = [c - mid for c in cs]; r = np.random.default_rng(40 + d); tri = []; snow = []
    ins = [inset(c, CH) for c in cs]
    for c, i in zip(cs, ins):
        n = len(c)
        for k in range(n):
            a, b, p, q = c[k], c[(k + 1) % n], i[k], i[(k + 1) % n]; e = .03 * r.uniform(-1, 1)
            A, B, P, Q = (*a, DEEP * .45), (*b, DEEP * .45), (*p, DEEP), (*q, DEEP); A2, B2 = (*a, -DEEP), (*b, -DEEP)
            # contour horaire, matière à droite : le biseau, puis la tranche
            tri += [(A, P, B), (B, P, Q), (A, B, A2), (B, B2, A2)]
            # une marche presque plate, tournée vers le ciel : de la neige
            u = b - a; L = np.hypot(*u)
            if L > .13 and u[0] / L > .80: snow.append((*(a + u * .06), *(b - u * .06)))
    edge = [dense(i, .085) for i in ins]; P = [p for e in edge for p in e]; nb = len(P); E = np.vstack(edge)
    for _ in range(900):
        q = np.array([r.uniform(-.6, .6), r.uniform(-.6, .6)])
        if inside(ins, q[None])[0] and np.min(np.hypot(*(np.array(P) - q).T)) > .105 and np.min(np.hypot(*(E - q).T)) > .06: P.append(q)
    P = np.array(P); z = np.full(len(P), DEEP); z[nb:] += r.uniform(-.012, .050, len(P) - nb)
    for t in Delaunay(P).simplices:
        g = P[t].mean(0)
        a, b, c = P[t]; ar = (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0])
        if abs(ar) < 1e-5 or not inside(ins, g[None])[0]: continue
        if ar < 0: t = t[::-1]
        tri.append(tuple((*P[i], z[i]) for i in t))
    return np.array(tri), snow, x1 - x0


def main(src, out):
    f = TTFont(src); L = []
    for d in range(10):
        t, s, w = digit(f, d); print(d, len(t), "faces", len(s), "marches", round(w, 2)); v = np.round(t.reshape(-1) * 1000).astype(int) + 2048; assert v.min() >= 0 and v.max() < 4096
        A = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz-_"; code = "".join(A[q >> 6] + A[q & 63] for q in v)
        L.append((code, s, w))
    def chunks(c): return " +\n            ".join('"' + c[i:i + 1800] + '"' for i in range(0, len(c), 1800))
    body = ",\n".join("        " + chunks(c) for c, _, _ in L); snow = ",\n".join("        floatArrayOf(" + ", ".join(f"{v:.3f}f" for e in s for v in e) + ")" for _, s, _ in L)
    io = f'''package com.goodbrainrot.app.ui.toss

/** Écrit par scripts/make_ice_digits.py — les dix chiffres taillés dans la glace (hauts de 1, centrés), face vers z. */
internal object IceDigits {{
    /** Les triangles de chaque chiffre : neuf nombres de 0 à 4095 par triangle, deux caractères par nombre. */
    private val FACES = arrayOf(
{body}
    )
    /** Les marches tournées vers le ciel (x, y de chaque bout) : la neige s'y pose. */
    val STEPS = arrayOf(
{snow}
    )
    /** Largeur de chaque chiffre. */
    val WIDE = floatArrayOf({", ".join(f"{w:.3f}f" for _, _, w in L)})

    private fun six(c: Char): Int = when (c) {{ in '0'..'9' -> c - '0'; in 'A'..'Z' -> c - 'A' + 10; in 'a'..'z' -> c - 'a' + 36; '-' -> 62; else -> 63 }}
    /** Les sommets du chiffre [d], trois par triangle. */
    fun faces(d: Int): FloatArray {{ val s = FACES[d]; return FloatArray(s.length / 2) {{ ((six(s[it * 2]) shl 6) + six(s[it * 2 + 1]) - 2048) / 1000f }} }}
}}
'''
    open(out, "w", encoding="utf-8", newline="\n").write(io)


if __name__ == "__main__": main(sys.argv[1], sys.argv[2])
