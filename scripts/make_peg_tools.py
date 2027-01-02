# -*- coding: utf-8 -*-
"""
Le lanceur et le panier du jeu de billes, pour chaque monde : de vrais volumes calculés (champs de distance), éclairés
comme en studio, en bronze patiné, en laiton poli ou en nacre. Fond transparent, aucune image extérieure.

    python scripts/make_peg_tools.py --out app/src/main/res/drawable-nodpi [--only dome_gun]
"""
import argparse
from pathlib import Path

import numpy as np
from PIL import Image

F = np.float32
def length(*v): return np.sqrt(sum(x * x for x in v))
def smin(a, b, k): h = np.clip(.5 + .5 * (b - a) / k, 0, 1); return b * (1 - h) + a * h - k * h * (1 - h)
def ring(x, y, z, at, r, t): return length(length(x, z) - r, y - at) - t                 # un tore autour de l'axe y
def tube(x, y, z, a, b, r0, r1):                                                         # un fût creusé, évasé de r0 (a) à r1 (b)
    k = np.clip((y - a) / (b - a), 0, 1); q = length(x, z); return np.maximum(np.abs(y - (a + b) / 2) - (b - a) / 2, q - (r0 + (r1 - r0) * k * k * (3 - 2 * k))) * .8
def noise(x, y, z): return np.sin(7.1 * x + 1.3 * np.sin(5.3 * z + 2)) * np.sin(6.7 * y + 1.7 * np.sin(4.9 * x)) * np.sin(7.9 * z + 1.1 * np.sin(6.1 * y))


def gun(w):
    """Le lanceur, bouche vers le bas ; l'axe de rotation est en (0, 0), la bouche à .80."""
    def f(x, y, z):
        ball = length(x, y * 1.04, z) - .56; d = smin(ball, tube(x, y, z, .05, .80, .27, .33 if w == "dome" else .37), .10)
        d = smin(d, ring(x, y, z, .76, .335 if w == "dome" else .385, .065), .025); d = smin(d, ring(x, y, z, .50, .30, .032), .015)
        d = np.minimum(d, length(np.maximum(np.abs(length(x, y) - .60) - .055, 0), np.maximum(np.abs(z) - .10, 0)) - .03)      # l'anneau de la monture
        for i in range(8 if w != "reef" else 0): an = i * np.pi / 4 + np.pi / 8; d = np.minimum(d, length(x - .60 * np.cos(an), y - .60 * np.sin(an), z - .13) - .036)
        if w == "reef": d = d - .030 * np.sin(12 * np.arctan2(y, x)) * np.clip((length(x, y) - .50) / .1, 0, 1) * np.clip(1 - (y - .30) * 5, 0, 1) - .016 * np.sin(9 * np.arctan2(x, z + .2)) * np.clip((.56 - length(x, y)) * 8, 0, 1)   # une coquille : des côtes, un bord festonné
        if w == "lanterns": d = d - .010 * np.sin(5 * np.arctan2(y, x)) * np.exp(-((length(x, y) - .34) / .10) ** 2) - .006 * noise(x * 2, y * 2, z * 2)
        return np.maximum(d, np.where(y > .56, .24 - length(x, z), -1))
    return f


def cup(w):
    """Le panier, vu de trois quarts haut ; ouvert vers le haut."""
    def f(x, y, z):
        if w == "reef":                                                                  # une grande coquille ondulée
            a = np.arctan2(z * 1.5, x); q = length(x, z * 1.5); wav = .05 * np.cos(11 * a) * np.clip(q / 1.2, 0, 1); d = length(x, (y + .50) * 2.2, z * 1.5) - 1.22 - wav
            return np.maximum(np.abs(d * .42) - .035, -(y + .50) - .0 - wav * 1.3)
        if w == "lanterns":                                                              # une barque : la coque relevée aux deux bouts, une lanterne à chacun
            lift = .26 * (np.abs(x) / 1.25) ** 3; yy = y + .26 + lift; d = length(x * .93, yy * 2.5, z * 3.0) - 1.16; h = np.maximum(np.abs(d * .34) - .030, -yy)
            h = np.minimum(h, np.maximum(np.maximum(np.abs(np.abs(x) - .42) - .05, np.abs(yy - .07) - .018), length(x * .93, z * 3.0) - 1.08))
            for s in (-1, 1): h = np.minimum(h, np.minimum(length((x - s * 1.00), (y + .60) * .86, z) - .125, np.maximum(length(x - s * 1.00, z) - .020, np.abs(y + .42) - .16)))
            return h
        d = length(x, (y + .42) * 1.75, z * 1.35) - 1.18; h = np.maximum(np.abs(d * .48) - .032, -(y + .42))                   # une coupe de laiton, son ourlet, son pied
        h = smin(h, (length(length(x, z * 1.35) - 1.18, (y + .42) * 1.2) - .062) * .8, .02); return np.minimum(h, np.maximum(np.abs(y - .30) - .055, length(x, z * 1.35) - .42) * .8)
    return f


LOOK = {  # clair, sombre, poli, reflet chaud, reflet froid
    "lanterns": ((.50, .24, .10), (.06, .09, .08), .55, (1.5, .72, .28), (.25, .42, .75)),
    "dome": ((.92, .56, .17), (.20, .08, .02), .88, (1.5, .95, .50), (.40, .45, .75)),
    "reef": ((.62, .70, .74), (.10, .22, .34), .42, (1.2, .80, .95), (.25, .95, 1.1))}


def env(x, y, z, soft, warm, cool):
    """Un studio : une grande boîte à lumière en haut à gauche, un liseré chaud à droite, un froid à gauche, un sol sombre."""
    def box(dx, dy, dz, sharp): n = length(dx, dy, dz); return np.clip((x * dx + y * dy + z * dz) / n, 0, 1)[..., None] ** sharp
    k = 1 + 34 * soft; o = .02 + .07 * np.clip(.5 - .5 * y, 0, 1)[..., None] * np.ones(3, F)
    o = o + 1.75 * box(-.55, -.85, .62, k * .55) * np.array((1, .97, .92), F) + 1.0 * box(.95, -.10, .12, k * .8) * np.array(warm, F) + .8 * box(-.98, .18, .05, k * .9) * np.array(cool, F)
    return o + .30 * np.clip(1 - np.abs(y + .12) * 7, 0, 1)[..., None] * soft


def render(f, w, box, tilt, px, inner):
    x0, x1, y0, y1 = box; W = int(px * 2); H = int(W * (y1 - y0) / (x1 - x0)); u, v = np.meshgrid(np.linspace(x0, x1, W, dtype=F), np.linspace(y0, y1, H, dtype=F)); c, s = np.cos(tilt), np.sin(tilt)
    # l'oeil est loin devant (z > 0), un peu au-dessus ; y vers le bas, comme à l'écran
    def at(t): z = 2.4 - t; return u, v * c - z * s, v * s + z * c
    t = np.zeros_like(u); near = np.full_like(u, 9.)
    for _ in range(150): d = f(*at(t)); near = np.minimum(near, d); t = np.minimum(t + np.clip(d, -.05, .25) * .75, 5)
    hit = f(*at(t)) < .006; X, Y, Z = at(t); e = .004
    n = np.stack([f(X + e, Y, Z) - f(X - e, Y, Z), f(X, Y + e, Z) - f(X, Y - e, Z), f(X, Y, Z + e) - f(X, Y, Z - e)], -1); n /= np.maximum(1e-6, np.linalg.norm(n, axis=-1, keepdims=True))
    view = np.array((0, -s, c), F); nv = np.clip((n * view).sum(-1), 0, 1)[..., None]; r = 2 * nv * n - view
    ao = np.ones_like(u)
    for h in (.04, .10, .22, .40): ao -= np.clip(h - f(X + n[..., 0] * h, Y + n[..., 1] * h, Z + n[..., 2] * h), 0, 1) * (.55 if h < .2 else .32) / h * .5
    ao = np.clip(ao, .08, 1)[..., None]
    light, dark, polish, warm, cool = LOOK[w]; light, dark = np.array(light, F), np.array(dark, F); cave = np.clip(1.5 * ao - .25, 0, 1); pat = (.5 + .5 * noise(X * 1.7 + 3, Y * 1.7, Z * 1.7))[..., None]
    base = dark * (1 - cave) + light * cave; base = base * (1 - .30 * pat * (1 - polish)) + dark * .30 * pat * (1 - polish) * 1.2
    fres = base + (1 - base) * (1 - nv) ** 5; wide = env(*np.moveaxis(n, -1, 0), .05, warm, cool)
    if w == "reef":                                                                      # la nacre : mate, et irisée selon l'angle
        ph = (nv[..., 0] * 5.5 + .7 * X + .5 * Y)[..., None]; iris = .5 + .5 * np.cos(ph * np.array((1., 1.15, 1.35), F) + np.array((0, 2., 4.), F)); base = base * (.72 + .45 * iris); col = base * wide * 1.05 + .30 * env(*np.moveaxis(r, -1, 0), .55, warm, cool) * (.4 + .6 * iris)
    else: col = fres * (env(*np.moveaxis(r, -1, 0), polish, warm, cool) * 1.15 + .35 * wide)
    col *= .25 + .75 * ao
    if inner is not None: col = inner(col, X, Y, Z, n)
    col = np.clip(1 - np.exp(-1.25 * col), 0, 1) ** (1 / 2.2); al = np.where(hit, 1., 0.)
    a = np.dstack([col * al[..., None], al]); a = a[:H // 2 * 2, :W // 2 * 2].reshape(H // 2, 2, W // 2, 2, 4).mean((1, 3)); rgb = a[..., :3] / np.maximum(a[..., 3:], 1e-3)
    return Image.fromarray((np.clip(np.dstack([rgb, a[..., 3]]), 0, 1) * 255).astype(np.uint8), "RGBA")


def muzzle(col, x, y, z, n):  # le fond du canon : noir, avec une lueur
    k = np.clip((length(x, z) < .262) * (y > .55), 0, 1)[..., None]; return col * (1 - .85 * k)
def lamps(col, x, y, z, n):   # les deux lanternes de la barque brillent
    k = (np.minimum(length(x - 1.00, (y + .60) * .86, z), length(x + 1.00, (y + .60) * .86, z)) < .14)[..., None]; return np.where(k, np.array((1.9, .80, .22), F) * (.55 + .75 * np.clip(n[..., 2:], 0, 1)), col)


def main():
    p = argparse.ArgumentParser(); p.add_argument("--out", type=Path, required=True); p.add_argument("--only"); a = p.parse_args()
    for w in LOOK:
        for k in ("gun", "cup"):
            if a.only and a.only not in f"{w}_{k}": continue
            im = render(gun(w), w, (-.95, .95, -.80, 1.10), .16, 360, None if w == "reef" else muzzle) if k == "gun" else render(cup(w), w, (-1.36, 1.36, -1.10, .62), .30, 560, lamps if w == "lanterns" else None)
            if k == "cup": b = im.getchannel("A").getbbox(); im = im.crop((0, b[1], im.width, b[3]))
            im.save(a.out / f"pg_{w}_{k}.webp", quality=93, method=6); print(w, k, im.size)


if __name__ == "__main__": main()
