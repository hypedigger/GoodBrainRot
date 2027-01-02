# -*- coding: utf-8 -*-
"""
Les logos des jeux : de vraies lettres en relief, dans la matière du monde de chaque jeu (pierre, or, métal peint), en cinq langues.
Chaque logo sort en deux images : la matière éclairée, et ce qui brille tout seul (fissures, étincelles), que l'appli fait vivre.

    python scripts/make_title_logos.py --fonts DOSSIER --out DOSSIER [--only dino] [--lang fr]
Polices sous licence OFL : Seymour One, Russo One, Cinzel, Cormorant Garamond ; Ice.ttf vient de make_ice_font.py.
"""
import argparse
from pathlib import Path

import cv2
import numpy as np
from PIL import Image, ImageDraw, ImageFont

W, SS = 1200, 2                 # largeur finale, et calcul deux fois plus fin
F = np.float32


def fbm(h, w, scale, seed, octaves=5, gain=.5):
    r = np.random.default_rng(seed); out = np.zeros((h, w), F); a = 1; tot = 0
    for o in range(octaves):
        s = max(2, scale / 2 ** o); gh, gw = int(h / s) + 3, int(w / s) + 3; n = r.standard_normal((gh, gw)).astype(F)
        out += a * cv2.resize(n, (int(gw * s), int(gh * s)), interpolation=cv2.INTER_CUBIC)[:h, :w]; tot += a; a *= gain
    return out / tot


def blur(x, s): return cv2.GaussianBlur(x, (0, 0), s)
def mix(a, b, t): t = t[..., None] if np.ndim(t) == 2 else t; return a * (1 - t) + b * t
def step(a, b, x): t = np.clip((x - a) / (b - a), 0, 1); return t * t * (3 - 2 * t)
def rgb(x): return np.array([(x >> 16 & 255), (x >> 8 & 255), x & 255], F) / 255
def lin(x): return rgb(x) ** 2.2


def font(path, size, wght=None):
    f = ImageFont.truetype(str(path), size)
    if wght: f.set_variation_by_axes([wght])
    return f


def line(H, WW, text, f, cx, base, track=0, wob=None, seed=1, fit=None):
    """Une ligne de lettres, une par une (chacune peut pencher ou sauter), et la boîte de chacune."""
    x = 0; pos = []
    for i, c in enumerate(text):
        k = f.getlength(text[i:i + 2]) - f.getlength(text[i + 1:i + 2]) if i + 1 < len(text) else f.getlength(c); pos.append(x); x += k + track
    total = x - track; r = np.random.default_rng(seed); m = np.zeros((H, WW), np.uint8); boxes = []
    if fit and total > fit: return line(H, WW, text, f.font_variant(size=int(f.size * fit / total)), cx, base, track * fit / total, wob, seed) if not getattr(f, "_w", None) else None
    for i, c in enumerate(text):
        if c == " ": continue
        im = Image.new("L", (WW, H), 0); d = ImageDraw.Draw(im); px = cx - total / 2 + pos[i]; d.text((px, base), c, font=f, fill=255, anchor="ls")
        a = np.array(im); b = im.getbbox()
        if not b: continue
        if wob:
            rot, dy, sc = (r.uniform(-1, 1) * wob[0], r.uniform(-1, 1) * wob[1], 1 + r.uniform(-1, 1) * wob[2])
            M = cv2.getRotationMatrix2D(((b[0] + b[2]) / 2, (b[1] + b[3]) / 2), rot, sc); M[1, 2] += dy; a = cv2.warpAffine(a, M, (WW, H), flags=cv2.INTER_CUBIC)
        m = np.maximum(m, a); boxes.append(b)
    return m.astype(F) / 255


def relief(mask, bevel, kind="round"):
    d = cv2.distanceTransform((mask > .5).astype(np.uint8), cv2.DIST_L2, 5).astype(F); t = np.clip(d / bevel, 0, 1)
    return (np.sqrt(np.clip(1 - (1 - t) ** 2, 0, 1)) if kind == "round" else t) * bevel, d


def normals(h, k=1.0):
    h = h.astype(F)
    gx = cv2.Sobel(h, cv2.CV_32F, 1, 0, ksize=3) / 8 * k; gy = cv2.Sobel(h, cv2.CV_32F, 0, 1, ksize=3) / 8 * k; n = np.stack([-gx, -gy, np.ones_like(h)], -1); return n / np.linalg.norm(n, axis=-1, keepdims=True)


def dirv(x, y, z): v = np.array([x, y, z], F); return v / np.linalg.norm(v)


def side(mask, depth, dx, dy, shrink):
    """L'épaisseur : pour chaque point, à quelle profondeur on voit la tranche (0 : la face ; -1 : rien), et vers où elle regarde."""
    H, WW = mask.shape; z = np.full((H, WW), -1, F); hard = mask
    for k in range(depth, 0, -1):
        s = 1 - shrink * k; M = np.array([[s, 0, (1 - s) * WW / 2 + dx * k], [0, s, (1 - s) * H * .5 + dy * k]], F); m = cv2.warpAffine(hard, M, (WW, H)); z[m > .5] = k / depth
    g = blur(mask, 3.0 * SS); n = normals(g * 60); return z, n


def over(dst, a, col, alpha):
    """[col] (couleur linéaire) posé sur l'image prémultipliée dst, a."""
    al = alpha[..., None]; return col * al + dst * (1 - al), alpha + a * (1 - alpha)


def save(name, out, rgbp, a, glow):
    def small(x): return cv2.resize(x, (W, int(x.shape[0] * W / x.shape[1])), interpolation=cv2.INTER_AREA)
    rgbp, a, glow = small(rgbp), small(a), small(glow); ys = np.where((a.max(1) > .02) | (glow.max((1, 2)) > .03))[0]; y0, y1 = max(0, ys[0] - 4), ys[-1] + 5
    c = np.clip(rgbp / np.maximum(a, 1e-4)[..., None], 0, 1) ** (1 / 2.2); im = np.dstack([c, np.clip(a, 0, 1)])[y0:y1]; Image.fromarray((im * 255 + .5).astype(np.uint8)).save(out / f"{name}.webp", quality=90, method=6)
    g = np.clip(glow, 0, 1)[y0:y1]; ga = g.max(-1); gc = np.clip(g / np.maximum(ga, 1e-4)[..., None], 0, 1) ** (1 / 2.2); Image.fromarray((np.dstack([gc, ga ** (1 / 1.6)]) * 255 + .5).astype(np.uint8)).resize((W // 2, (y1 - y0) // 2)).save(out / f"{name}_glow.webp", quality=86, method=6)


# ------------------------------------------------------------------------------------------------- Dino aux trousses : la pierre griffée
DINO = {"fr": ("DINO", "AUX TROUSSES"), "en": ("DINO", "ON MY HEELS"), "it": ("DINO", "ALLE CALCAGNA"), "es": ("DINO", "EN LOS TALONES"), "ru": ("ДИНО", "НА ХВОСТЕ")}


def dino(fonts, lang):
    big, small = DINO[lang]; H, WW = 760 * SS, W * SS; fp = fonts / "SeymourOne.ttf"
    m = line(H, WW, big, font(fp, 352 * SS), WW / 2, 400 * SS, -6 * SS, (3.2, 9 * SS, .05), 3, 1130 * SS); m2 = line(H, WW, small, font(fp, 124 * SS), WW / 2, 556 * SS, 3 * SS, (1.6, 3 * SS, .03), 8, 1010 * SS)
    # contours rongés : la lettre est taillée à coups d'outil
    yy, xx = np.mgrid[0:H, 0:WW].astype(F); wx = fbm(H, WW, 46 * SS, 1, 4) * 7 * SS; wy = fbm(H, WW, 46 * SS, 2, 4) * 7 * SS
    chip = lambda q, k: np.clip((blur(cv2.remap(q, xx + wx * k, yy + wy * k, cv2.INTER_LINEAR), 2.2 * SS) - .5 - .10 * fbm(H, WW, 20 * SS, 5, 4) * k) * 7 + .5, 0, 1)
    A, B = chip(m, 1), chip(m2, .45); body = np.maximum(A, B)
    ha, da = relief(A, 26 * SS); hb, db = relief(B, 12 * SS); h = np.maximum(ha, hb)
    # facettes taillées, grain, et de grandes fissures
    r = np.random.default_rng(4); pts = np.stack([r.uniform(0, WW, 420), r.uniform(0, H, 420)], 1).astype(F); tilt = r.uniform(-1, 1, (420, 2)).astype(F); sm = 4; gy, gx = np.mgrid[0:H:sm, 0:WW:sm].astype(F); gx = gx + wx[::sm, ::sm] * 2; gy = gy + wy[::sm, ::sm] * 2
    D = (gx[..., None] - pts[:, 0]) ** 2 + (gy[..., None] - pts[:, 1]) ** 2; near = D.argmin(-1); fac = ((gx - pts[near, 0]) * tilt[near, 0] + (gy - pts[near, 1]) * tilt[near, 1]) * .16; fac = cv2.resize(blur(fac.astype(F), 1.3), (WW, H)); rough = fbm(H, WW, 30 * SS, 7, 6, .62)
    crack = np.zeros((H, WW), F)
    for k in range(13):
        x, y = r.uniform(.06, .94) * WW, r.uniform(120, 420) * SS; a = r.uniform(0, 6.28); p = [(x, y)]
        for _ in range(int(r.integers(9, 20))): a += r.normal(0, .55); x += np.cos(a) * 15 * SS; y += np.sin(a) * 15 * SS; p.append((x, y))
        for i in range(len(p) - 1): cv2.line(crack, tuple(int(v) for v in p[i]), tuple(int(v) for v in p[i + 1]), 1, max(1, int((1 - i / len(p)) * 4 * SS)), cv2.LINE_AA)
    # trois coups de griffe en travers du grand mot
    claw = np.zeros((H, WW), F)
    for k in range(3):
        x0 = (610 + 92 * k) * SS; n = 60
        for i in range(n): t = i / (n - 1); x = x0 - 150 * SS * t + 26 * SS * np.sin(t * 2.6); y = (112 + 14 * k) * SS + 330 * SS * t; cv2.circle(claw, (int(x), int(y)), int(max(1, 15 * SS * np.sin(np.pi * min(1, .06 + t * .97)) ** .7)), 1, -1, cv2.LINE_AA)
    claw = np.clip((blur(cv2.remap(claw, xx + wx * .5, yy + wy * .5, cv2.INTER_LINEAR), 1.5 * SS) - .5) * 5 + .5, 0, 1); dc = cv2.distanceTransform((claw > .5).astype(np.uint8), cv2.DIST_L2, 5)
    h = h + np.clip(fac, -6 * SS, 6 * SS) * .5 * step(0, 14 * SS, np.maximum(da, db)) + rough * 3.0 * SS - blur(crack, 1.0 * SS) * 9 * SS - np.minimum(dc, 16 * SS) * 1.9
    n = normals(h, 1.25); key, rim = dirv(-.45, -.75, .55), dirv(.75, .55, .30); dif = np.clip(n @ key, 0, 1); ao = np.clip(1 + (h - blur(h, 9 * SS)) * .030 / SS, .25, 1.25) * np.clip(1 + (h - blur(h, 3 * SS)) * .05 / SS, .4, 1.3)
    tone = np.clip(.5 + .33 * fbm(H, WW, 120 * SS, 11, 4) + .25 * rough, 0, 1); col = mix(lin(0x6B6254), lin(0xC4B598), tone)
    moss = step(.10, .75, -n[..., 1] * 1.15 + .55 * fbm(H, WW, 60 * SS, 21, 5)) * step(.25, 1.0, .8 + fbm(H, WW, 90 * SS, 22, 3)); col = mix(col, mix(lin(0x3E5A22), lin(0x7E9638), np.clip(.5 + rough * .6, 0, 1)), moss * .8)
    hv = dirv(-.45, -.75, 1.55); spec = np.clip(n @ hv, 0, 1) ** 26
    lit = col * (dif[..., None] * np.array([1.75, 1.58, 1.28], F) + np.array([.16, .22, .26], F)) * ao[..., None] + spec[..., None] * np.array([.20, .18, .14], F) * ao[..., None] + (np.clip(n @ rim, 0, 1) ** 1.5)[..., None] * np.array([.03, .42, .38], F) * .9 * (.5 + col)
    deep = np.clip(dc / (9 * SS), 0, 1) * (claw > .5); lit = lit * (1 - .86 * deep[..., None])
    # la tranche, sombre, léchée par la lumière des cristaux
    z, sn = side(body, 40 * SS, 0, .95, .0011 / SS); vis = (z > 0).astype(F); cs = mix(lin(0x4A4236), lin(0x15120F), np.clip(z, 0, 1)) * (1 + .5 * rough)[..., None]; cs = cs + np.array([.0, .30, .27], F) * (np.clip(sn[..., 0], 0, 1) * .55 * (1 - z * .6))[..., None]
    img = np.zeros((H, WW, 3), F); a = np.zeros((H, WW), F); base = np.maximum(body, blur(vis, .8 * SS)); sh = np.clip(blur(cv2.dilate(base, np.ones((9 * SS, 9 * SS), np.uint8)), 15 * SS) * .85, 0, 1); img, a = over(img, a, np.zeros(3, F), sh); img, a = over(img, a, cs, np.clip(blur(vis, .7 * SS) * 1.0, 0, 1)); img, a = over(img, a, np.clip(lit, 0, 1), body)
    # ce qui luit : le fond des griffures et quelques fissures, d'un vert de cristal
    core = body * np.maximum(step(3 * SS, 12 * SS, dc) * 1.0, blur(crack, .9 * SS) * (fbm(H, WW, 160 * SS, 31, 2) > .15) * .9); col_g = lin(0x49FFE0); g = core[..., None] * (col_g * .9 + .1) + (blur(core, 9 * SS) * .8 * np.maximum(a, .3))[..., None] * col_g * .8
    return img, a, g


# ------------------------------------------------------------------------------------------------- Balai volant : l'or du grimoire
BROOM = {"fr": ("Balai", "volant"), "en": ("Broom", "Flight"), "it": ("Scopa", "volante"), "es": ("Escoba", "voladora"), "ru": ("ЛЕТУЧАЯ", "МЕТЛА")}


def gold_env(ny, nx):
    """Ce que l'or reflète : un ciel clair en haut, un horizon net, un sol chaud et sombre."""
    t = np.clip(.5 - ny * .62 + nx * .10, 0, 1); k = np.array([0, .30, .47, .52, .66, .84, 1], F); c = np.stack([lin(v) for v in (0x3A1503, 0x9A5410, 0x5B2A06, 0xE2A02C, 0xFFD873, 0xFFF6CF, 0xFFE9A0)]); return np.stack([np.interp(t, k, c[:, i]) for i in range(3)], -1).astype(F)


def broom(fonts, lang):
    l1, l2 = BROOM[lang]; H, WW = 820 * SS, W * SS
    if lang == "ru": f = lambda s: font(fonts / "CormorantGaramond[wght].ttf", s, 700)
    else: f = lambda s: font(fonts / "Cinzel[wght].ttf", s, 900)
    def put(t, size, cx, base, wide):
        while True:
            g = f(int(size)); 
            if g.getlength(t) <= wide: return line(H, WW, t, g, cx, base, 0, (1.4, 4 * SS, .02), 5)
            size *= .96
    m1 = put(l1, 320 * SS, 570 * SS, 330 * SS, 950 * SS); m2 = put(l2, 265 * SS, 640 * SS, 570 * SS, 960 * SS); m = np.maximum(m1, m2)
    if lang == "ru": m = np.clip((blur(m, 3 * SS) - .28) * 6, 0, 1)
    # le balai : un manche qui ondule sous le titre, et sa gerbe de paille
    b = np.zeros((H, WW), F); xs = np.linspace(330, 1120, 400); yc = lambda x: 668 - 46 * np.sin((x - 330) / 790 * np.pi * .96) + 10 * np.sin(x / 90)
    for x in xs: cv2.circle(b, (int(x * SS), int(yc(x) * SS)), int((8.5 + 2.2 * np.sin(x / 47) ** 8) * SS), 1, -1, cv2.LINE_AA)
    r = np.random.default_rng(2)
    for k in range(64):
        u = r.uniform(-1, 1); L = r.uniform(190, 262) * (1 - .22 * abs(u)); p = []
        for i in range(26): t = i / 25; p.append((338 - L * t, yc(338) + u * (13 + 62 * np.sin(min(1, t * 1.15) * np.pi * .62)) + 26 * t * t + r.normal(0, .5)))
        for i in range(25): cv2.line(b, (int(p[i][0] * SS), int(p[i][1] * SS)), (int(p[i + 1][0] * SS), int(p[i + 1][1] * SS)), 1, max(1, int((5.2 - 3.6 * i / 25) * SS)), cv2.LINE_AA)
    straw = b.copy()
    for q in (322, 300): cv2.ellipse(b, (int(q * SS), int((yc(330) + 2) * SS)), (int(7 * SS), int((20 + (322 - q) * .5) * SS)), 0, 0, 360, 1, -1, cv2.LINE_AA)
    body = np.maximum(m, b); h1, d1 = relief(m, 15 * SS); h2, _ = relief(b, 9 * SS); lines = blur(straw * fbm(H, WW, 3 * SS, 9, 2), .8 * SS); H1 = blur(np.maximum(h1, h2), 1.1 * SS) + fbm(H, WW, 90 * SS, 3, 3) * 2.2 * SS + fbm(H, WW, 14 * SS, 4, 3) * .10 * SS + lines * 2
    # un filet gravé à l'intérieur des lettres
    groove = np.exp(-((d1 - 15 * SS) / (1.7 * SS)) ** 2) * (d1 > 0); H1 = H1 - groove * 2.2 * SS
    n = normals(H1, 1.25); env = gold_env(n[..., 1], n[..., 0]); key = dirv(-.4, -.8, .6); dif = np.clip(n @ key, 0, 1); spec = np.clip(n @ dirv(-.4, -.8, 1.6), 0, 1) ** 60; ao = np.clip(1 + (H1 - blur(H1, 7 * SS)) * .045 / SS, .3, 1.2)
    yy = np.linspace(0, 1, H, dtype=F)[:, None]; lit = env * (.55 + .75 * dif)[..., None] * ao[..., None] * (1.08 - .22 * yy)[..., None] + spec[..., None] * np.array([1., .93, .7], F) * .9
    z, sn = side(body, 15 * SS, 0, 1.0, .0006 / SS); vis = (z > 0).astype(F); cs = mix(lin(0x8A4A10), lin(0x2A0F05), np.clip(z, 0, 1)); cs = cs + np.array([.05, .20, .24], F) * (np.clip(sn[..., 0], 0, 1) * .5)[..., None]
    img = np.zeros((H, WW, 3), F); a = np.zeros((H, WW), F); base = np.maximum(body, vis)
    sh = np.clip(blur(cv2.dilate(base, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (17 * SS, 17 * SS))), 13 * SS) * .95, 0, 1); img, a = over(img, a, lin(0x07121C), sh * .9)
    img, a = over(img, a, cs, blur(vis, .7 * SS)); img, a = over(img, a, np.clip(lit, 0, 1), body)
    g = np.zeros((H, WW, 3), F)
    for k in range(46):
        t = r.uniform(0, 1) ** 1.3; x = (96 - 60 * t + r.normal(0, 40)) * SS if k < 20 else r.uniform(60, 1140) * SS; y = (700 + r.normal(0, 46)) * SS if k < 20 else r.uniform(70, 690) * SS; s = r.uniform(2.0, 7.0) * SS * (1.4 if k % 9 == 0 else 1)
        X = int(x); Y = int(y); R = int(s * 5)
        if X - R < 0 or Y - R < 0 or X + R >= WW or Y + R >= H: continue
        v, u = np.mgrid[-R:R + 1, -R:R + 1].astype(F); q = np.exp(-(u * u + v * v) / (s * .55) ** 2) + .8 * np.exp(-np.abs(u) / (s * 1.1)) * np.exp(-(v / (s * .16)) ** 2) + .8 * np.exp(-np.abs(v) / (s * 1.1)) * np.exp(-(u / (s * .16)) ** 2); g[Y - R:Y + R + 1, X - R:X + R + 1] += q[..., None] * lin(0xFFE38A) * r.uniform(.5, 1)
    return img, a, g


# ------------------------------------------------------------------------------------------------- L'arène des copains : le logo de tournoi
ARENA = {"fr": ("L’ARÈNE", "DES COPAINS"), "en": ("BUDDY", "ARENA"), "it": ("L’ARENA", "DEGLI AMICI"), "es": ("LA ARENA", "DE LOS AMIGOS"), "ru": ("АРЕНА", "ДРУЗЕЙ")}


def arena(fonts, lang):
    l1, l2 = ARENA[lang]; H, WW = 800 * SS, W * SS; fp = fonts / "RussoOne.ttf"; yy, xx = np.mgrid[0:H, 0:WW].astype(F); u = (xx / WW - .5) * 2; v = yy / SS
    size = 300; f = font(fp, size * SS)
    while f.getlength(l1) > 940 * SS: size -= 6; f = font(fp, size * SS)
    flat = line(H, WW, l1, f, WW / 2, 400 * SS, 0)
    # lettres qui grandissent vers les bords et montent en biais, comme un cri
    sc = 1 + .34 * u * u; my = (400 - (400 - (v + 46 * u * 1.0)) / sc) * SS; mx = xx + (v - 300) * .20 * SS; m = cv2.remap(flat, mx, my.astype(F), cv2.INTER_CUBIC); m = np.clip((blur(m, 1.0 * SS) - .5) * 4 + .5, 0, 1)
    # le ruban
    top = lambda q: 470 - 46 * q - 16 * (1 - q * q); hb = 132; rib = ((np.abs(u) < .80) & (v > top(u)) & (v < top(u) + hb)).astype(F); rib = blur(rib, .8 * SS)
    tails = np.zeros((H, WW), F)
    for s in (-1, 1):
        t0 = top(s * .74) + 34; P = [(s * .70, t0), (s * .97, t0 - 46 * s * .25 - 4), (s * .90, t0 + hb / 2 - 10 * s), (s * .97, t0 + hb - 46 * s * .25 - 4), (s * .70, t0 + hb)]; cv2.fillPoly(tails, [np.array([((q / 2 + .5) * WW, w * SS) for q, w in P], np.int32)], 1, cv2.LINE_AA)
    size = 104; g2 = font(fp, size * SS)
    while g2.getlength(l2) + 8 * SS * len(l2) > 830 * SS: size -= 3; g2 = font(fp, size * SS)
    fl2 = line(H, WW, l2, g2, WW / 2, (hb / 2 + 500 + size * .36) * SS, 7 * SS); m2 = cv2.remap(fl2, xx + (v - 520) * .12 * SS, ((v - top(u) + 500) * SS).astype(F), cv2.INTER_CUBIC)
    h, d = relief(m, 9 * SS, "chamfer"); h = blur(h, .9 * SS); n = normals(h, 1.5); flatf = step(7.5 * SS, 10 * SS, d)
    grad = step(150, 430, v + 46 * u); face = mix(mix(lin(0xFFF3A8), lin(0xFFC21F), step(0, .45, grad)), lin(0xF0560F), step(.45, 1, grad)); scratch = np.clip(fbm(H, WW, 90 * SS, 3, 2) * .0 + cv2.resize(np.random.default_rng(1).standard_normal((H // 3, 40)).astype(F), (WW, H)) * .035, -.1, .1); face = face * (1 + scratch)[..., None]
    key = dirv(-.45, -.8, .5); dif = np.clip(n @ key, 0, 1); bev = mix(lin(0x8E2206), lin(0xFFF8D8), np.clip(dif * 1.25 - .06, 0, 1)); lit = mix(bev, face, flatf)
    halfl = step(-2, 2, (top(u) - 470 + 292) - v + 14 * np.sin(u * 9)) ; lit = lit + (flatf * halfl * .10)[..., None]
    z, sn = side(m, 34 * SS, 0, .95, .0012 / SS); vis = (z > 0).astype(F); cs = mix(lin(0xA32A0C), lin(0x3A0A10), np.clip(z, 0, 1)) * (1 + .5 * np.clip(-sn[..., 0], -1, 1))[..., None]
    solid = np.maximum(m, vis); E = lambda q, k: np.clip(blur(cv2.dilate(q, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (2 * k * SS + 1, 2 * k * SS + 1))), .8 * SS), 0, 1)
    img = np.zeros((H, WW, 3), F); a = np.zeros((H, WW), F); allb = np.maximum(np.maximum(solid, rib), tails); img, a = over(img, a, np.zeros(3, F), np.clip(blur(E(allb, 10), 14 * SS) * .8, 0, 1))
    dark = lin(0x1D0B14); img, a = over(img, a, dark, np.maximum(E(tails, 7), 0)); fold = lin(0x7C1020); img, a = over(img, a, np.broadcast_to(fold, (H, WW, 3)) * (.75 + .25 * np.sin(v / 9))[..., None], tails)
    img, a = over(img, a, dark, E(solid, 11)); img, a = over(img, a, cs, blur(vis, .7 * SS)); img, a = over(img, a, lin(0xFFF6E0), E(m, 3)); img, a = over(img, a, np.clip(lit, 0, 1), m)
    img, a = over(img, a, np.zeros(3, F), np.clip(blur(rib, 9 * SS) * .55, 0, 1) * (a > .5)); img, a = over(img, a, dark, E(rib, 7)); q = (v - top(u)) / hb; cr = mix(lin(0xE8323C), lin(0xA0122A), step(0, 1, q)) * (1 + .20 * np.exp(-((q - .16) / .10) ** 2) - .12 * step(.74, .78, np.abs(u)))[..., None]; stitch = ((np.abs(q - .085) < .018) | (np.abs(q - .915) < .018)) & (np.sin(xx / SS * .30) > -.35); cr = mix(cr, lin(0xFFD27A), stitch.astype(F) * .85); img, a = over(img, a, cr, rib)
    img, a = over(img, a, lin(0x5A0816), np.clip(cv2.warpAffine(m2, np.array([[1, 0, 0], [0, 1, 6 * SS]], F), (WW, H)), 0, 1) * rib); img, a = over(img, a, mix(lin(0xFFFFFF), lin(0xFFE2A8), step(.25, .85, q)), np.clip(m2, 0, 1))
    g = np.zeros((H, WW, 3), F); r = np.random.default_rng(6)
    for k in range(70):
        an = r.uniform(-np.pi, 0) + (np.pi if k % 4 == 0 else 0); rd = r.uniform(.80, 1.12); x = (.5 + .47 * rd * np.cos(an)) * WW; y = (330 + 270 * rd * np.sin(an)) * SS; L = r.uniform(8, 34) * SS; p2 = (int(x + np.cos(an) * L), int(y + np.sin(an) * L)); tmp = np.zeros((H, WW), F) if False else None; cv2.line(g, (int(x), int(y)), p2, tuple(float(c) for c in lin(0xFFB23A)), max(1, int(r.uniform(1.2, 3.4) * SS)), cv2.LINE_AA)
    g = g + blur(g, 5 * SS) * 1.2; return img, a, g


# ------------------------------------------------------------------------------------------------- Le lancer du yéti : un bloc de glace taillé, sous la neige
YETI = {"fr": ("LE LANCER DU", "YÉTI", ""), "en": ("", "YETI", "THROW"), "it": ("IL LANCIO DELLO", "YETI", ""), "es": ("EL LANZAMIENTO DEL", "YETI", ""), "ru": ("БРОСОК", "ЙЕТИ", "")}


def runs(m, up=True):
    """Pour chaque point du masque, combien de points pleins au-dessus (ou au-dessous) de lui."""
    b = (m > .5) if up else (m > .5)[::-1]; out = np.zeros(b.shape, F); c = np.zeros(b.shape[1], F)
    for y in range(b.shape[0]): c = (c + 1) * b[y]; out[y] = c
    return out if up else out[::-1]


def yeti(fonts, lang):
    l1, big, l3 = YETI[lang]; H, WW = 900 * SS, W * SS; fp = fonts / "Ice.ttf"; r = np.random.default_rng(12); yy, xx = np.mgrid[0:H, 0:WW].astype(F)
    def put(t, size, base, wide, track, wob, seed):
        while font(fp, int(size)).getlength(t) + track * len(t) > wide: size *= .97
        return line(H, WW, t, font(fp, int(size)), WW / 2, base, track, wob, seed)
    y2 = (600 if l1 else 470) * SS; m = put(big, 452 * SS, y2, 1120 * SS, 2 * SS, (1.8, 7 * SS, .03), 4); s = np.zeros((H, WW), F)
    if l1: s = put(l1, 128 * SS, 150 * SS, (900 if lang == "fr" else 1080) * SS, 4 * SS, (1.2, 2.5 * SS, .02), 9)
    if l3: s = put(l3, 214 * SS, 690 * SS, 820 * SS, 6 * SS, (1.6, 4 * SS, .03), 9)
    # des stalactites sous le grand mot
    low = runs(m, False); foot = (low > 0) & (low < 2); hang = np.zeros((H, WW), F); xs = np.where(foot[int(y2 - 40 * SS):int(y2 + 30 * SS)].any(0))[0]; x = xs.min() + 20 * SS
    while x < xs.max():
        w = r.uniform(9, 21) * SS; L = w * r.uniform(1.6, 4.4) * (1.5 if r.random() < .25 else 1); c = np.where(m[:, int(x)] > .5)[0]
        if len(c) and c.max() > y2 - 40 * SS and m[int(c.max()) - 4, int(min(WW - 1, x + w))] > .5 and m[int(c.max()) - 4, int(x - w)] > .5:
            b = c.max(); cv2.fillPoly(hang, [np.array([(x - w, b - 9 * SS), (x + w, b - 9 * SS), (x + w * .34, b + L * .45), (x + r.normal(0, 1.5) * SS, b + L), (x - w * .40, b + L * .42)], np.int32)], 1, cv2.LINE_AA)
        x += w * r.uniform(1.5, 4.2)
    ice = np.maximum(m, hang); body = np.maximum(ice, s)
    # la taille : de grands éclats plats, chacun penché à sa façon
    ha, da = relief(ice, 24 * SS, "chamfer"); hb, db = relief(s, 9 * SS, "chamfer"); h = np.maximum(ha, hb); d = np.maximum(da, db)
    N = 300; pts = np.stack([r.uniform(0, WW, N), r.uniform(0, H, N)], 1).astype(F); tilt = r.uniform(-1, 1, (N, 2)).astype(F); sm = 4; gy, gx = np.mgrid[0:H:sm, 0:WW:sm].astype(F)
    D = (gx[..., None] - pts[:, 0]) ** 2 + ((gy[..., None] - pts[:, 1]) * .72) ** 2; near = D.argmin(-1); two = np.partition(D, 1, -1); edge = np.sqrt(two[..., 1]) - np.sqrt(two[..., 0])
    fac = (gx - pts[near, 0]) * tilt[near, 0] + (gy - pts[near, 1]) * tilt[near, 1]; fac = cv2.resize(blur(fac.astype(F), .8), (WW, H)) * .17; tone = cv2.resize(blur(r.uniform(-1, 1, N).astype(F)[near], .8), (WW, H)); edge = cv2.resize(edge.astype(F), (WW, H))
    inner = step(6 * SS, 26 * SS, da) + .35 * step(3 * SS, 9 * SS, db) * (s > .5); h = blur(h + np.clip(fac, -9 * SS, 9 * SS) * inner + fbm(H, WW, 20 * SS, 4, 4) * .8 * SS, .8 * SS); n = normals(h, 1.3)
    key = dirv(-.45, -.8, .5); dif = np.clip(n @ key, 0, 1); spec = np.clip(n @ dirv(-.45, -.8, 1.5), 0, 1) ** 70; back = np.clip(n @ dirv(.7, .6, .35), 0, 1) ** 2
    v = np.clip((yy - (y2 - 330 * SS)) / (350 * SS), 0, 1); v = np.where(s > .5, .10, v); veil = np.clip(fbm(H, WW, 150 * SS, 8, 5) * 1.3 + .1, 0, 1) ** 1.5
    col = mix(mix(lin(0xC9F1FF), lin(0x4DB4F2), step(0, .55, v)), lin(0x1459B8), step(.42, 1, v)); col = col * (1 + .34 * tone * inner)[..., None]; col = mix(col, lin(0xE9FBFF), veil * .55 * inner); col = mix(col, lin(0xEAFBFF), (np.exp(-(edge / (2.2 * SS)) ** 2) * inner) * .45)
    lit = col * (.34 + 1.05 * dif)[..., None] + spec[..., None] * 1.1 + back[..., None] * lin(0x6FE0FF) * .55 + np.exp(-(d / (2.6 * SS)) ** 2)[..., None] * lin(0xBDEBFF) * .35
    # la neige, posée partout où la lettre fait une marche
    def snow(q, deep, puff, crown=False):
        u = runs(q); u = u * (np.cumsum((q > .5) & (np.roll(q, 1, 0) <= .5), 0) <= 1) if crown else u; wave = np.clip(fbm(1, WW, 52 * SS, 17, 3)[0] * .9 + .55, .12, 1.5); wide = blur(((u > 0) & (u < 3 * SS)).astype(F), 9 * SS); S = (u > 0) & (u < deep * wave[None, :]) & (wide > .085)
        k = cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (2 * puff + 1, 2 * puff + 1)); S = blur(cv2.dilate(S.astype(F), k), .62 * puff); return np.clip((S - .46) * 6 + .5, 0, 1)
    sn1 = np.maximum(snow(m, 46 * SS, 13 * SS), snow(s, 11 * SS, 5 * SS, True)); hs, ds = relief(sn1, 20 * SS); hs = blur(hs, 3 * SS) + fbm(H, WW, 16 * SS, 6, 3) * .9 * SS; ns = normals(hs, 1.15); ks = np.clip(ns @ key, 0, 1)
    sl = mix(lin(0x8FB6EE), lin(0xFFFFFF), np.clip(ks * 1.35 + .12, 0, 1)) + (np.random.default_rng(3).random((H, WW)) > .9985).astype(F)[..., None] * .3
    # l'épaisseur du bloc, bleu nuit, puis le contour qui le détache de la neige comme du ciel
    z, sd = side(body, 30 * SS, 0, .95, .0010 / SS); vis = (z > 0).astype(F); cs = mix(lin(0x1C66C4), lin(0x07245C), np.clip(z * 1.1, 0, 1)) * (1 + .5 * np.clip(-sd[..., 0], -1, 1))[..., None]
    E = lambda q, k: np.clip(blur(cv2.dilate(q, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (2 * k * SS + 1, 2 * k * SS + 1))), .8 * SS), 0, 1)
    solid = np.maximum(np.maximum(body, vis), sn1); img = np.zeros((H, WW, 3), F); a = np.zeros((H, WW), F); img, a = over(img, a, lin(0x06204F), np.clip(blur(E(solid, 12), 17 * SS) * .75, 0, 1)); img, a = over(img, a, np.broadcast_to(lin(0x082A63), (H, WW, 3)), E(solid, 9))
    img, a = over(img, a, cs, blur(vis, .7 * SS)); img, a = over(img, a, np.clip(lit, 0, 1), body); sh = np.clip(blur(np.roll(sn1, 9 * SS, 0), 6 * SS), 0, 1) * body * (1 - sn1); img, a = over(img, a, lin(0x0B3F8F), sh * .55); img, a = over(img, a, np.clip(sl, 0, 1), sn1)
    # ce qui luit : le coeur du bloc, et des éclats de givre
    core = blur(ice, 30 * SS) * ice * (1 - sn1) * step(.35, 1, v); g = core[..., None] * lin(0x2FB6FF) * .42
    for k in range(40):
        c = np.where(body[:, int(r.uniform(60, 1140) * SS)] > .5)[0]
        X = int(r.uniform(60, 1140) * SS); c = np.where(body[:, X] > .5)[0]
        if not len(c): continue
        Y = int(c[int(r.integers(len(c)))]); z0 = r.uniform(2.0, 6.0) * SS * (1.6 if k % 7 == 0 else 1); R = int(z0 * 5)
        if X - R < 0 or Y - R < 0 or X + R >= WW or Y + R >= H: continue
        w, u = np.mgrid[-R:R + 1, -R:R + 1].astype(F); q = np.exp(-(u * u + w * w) / (z0 * .55) ** 2) + .8 * np.exp(-np.abs(u) / (z0 * 1.1)) * np.exp(-(w / (z0 * .16)) ** 2) + .8 * np.exp(-np.abs(w) / (z0 * 1.1)) * np.exp(-(u / (z0 * .16)) ** 2); g[Y - R:Y + R + 1, X - R:X + R + 1] += q[..., None] * lin(0xE6FAFF)
    return img, a, g


# ------------------------------------------------------------------------------------------------- La grenouille sauteuse : un écusson de mission spatiale
FROG = {"fr": ("LA GRENOUILLE", "SAUTEUSE"), "en": ("JUMPING", "FROG"), "it": ("LA RANA", "SALTELLANTE"), "es": ("LA RANA", "SALTARINA"), "ru": ("ЛЯГУШКА-", "ПОПРЫГУШКА")}


def chrome_env(ny, nx):
    """Ce que le chrome reflète : un ciel pâle, un horizon net, une nuit violette, et la lueur de la tour de lancement en bas."""
    t = np.clip(.5 - ny * .60 + nx * .12, 0, 1); k = np.array([0, .22, .44, .50, .62, .82, 1], F); c = np.stack([lin(v) for v in (0xFF9AC8, 0x6B3F9E, 0x1B1440, 0x8C86C8, 0xDCE6FF, 0xFFFFFF, 0xBFD2FF)]); return np.stack([np.interp(t, k, c[:, i]) for i in range(3)], -1).astype(F)


def frog(fonts, lang):
    l1, l2 = FROG[lang]; H, WW = 860 * SS, W * SS; fp = fonts / "RussoOne.ttf"; yy, xx = np.mgrid[0:H, 0:WW].astype(F); u = (xx / WW - .5) * 2; r = np.random.default_rng(21)
    def put(t, size, base, wide, track):
        while font(fp, int(size)).getlength(t) + track * len(t) > wide: size *= .97
        return line(H, WW, t, font(fp, int(size)), WW / 2, base, track, None, 1), size
    big2 = len(l2) > 5; f1, s1 = put(l1, (190 if big2 else 250) * SS, 300 * SS, 900 * SS, 6 * SS); f2, s2 = put(l2, (290 if big2 else 400) * SS, 600 * SS, 1060 * SS, 3 * SS)
    # le bond : les mots suivent l'arc d'un saut, et les lettres du milieu sont les plus hautes
    def leap(q, base, lift, grow):
        sc = 1 + grow * (1 - u * u); my = base - (base - (yy + lift * (1 - u * u) * SS - lift * .35 * SS)) / sc; return np.clip((blur(cv2.remap(q, xx, my.astype(F), cv2.INTER_CUBIC), 1.0 * SS) - .5) * 4 + .5, 0, 1)
    m2 = leap(f2, 600 * SS, 78, .22); m1 = leap(f1, 300 * SS, 92, .0); free = min((int(np.argmax(m2[:, q] > .5)) - (H - 1 - int(np.argmax(m1[::-1, q] > .5))) for q in range(0, WW, 8) if m1[:, q].max() > .5 and m2[:, q].max() > .5), default=60 * SS); m1 = np.roll(m1, int(free - 50 * SS), 0); m = np.maximum(m1, m2)
    ink = np.where(m.max(1) > .5)[0]; mid = (ink.min() + ink.max()) / 2 / SS
    E = lambda q, k: np.clip(blur(cv2.dilate(q, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (2 * k * SS + 1, 2 * k * SS + 1))), .8 * SS), 0, 1)
    # le chrome : une monture bombée autour de chaque lettre ; l'émail, au creux, poli comme un miroir
    rim = np.maximum(E(m2, 10), E(m1, 6)); h, d = relief(rim, 9 * SS); inner = np.clip((blur(cv2.erode(m, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (3 * SS, 3 * SS))), .9 * SS) - .5) * 4 + .5, 0, 1); hi, di = relief(inner, 30 * SS)
    hc = blur(h - 7 * SS * inner, 1.0 * SS); n = normals(hc, 1.25); key = dirv(-.4, -.8, .6); spec = np.clip(n @ dirv(-.4, -.8, 1.6), 0, 1) ** 70; ao = np.clip(1 + (hc - blur(hc, 6 * SS)) * .05 / SS, .35, 1.2)
    chrome = chrome_env(n[..., 1], n[..., 0]) * ((.50 + .70 * np.clip(n @ key, 0, 1)) * ao)[..., None] + spec[..., None] * .9
    v = np.clip((yy / SS - 130) / 520, 0, 1); neb = np.clip(.5 + .9 * fbm(H, WW, 210 * SS, 5, 5), 0, 1); neb2 = np.clip(.45 + .9 * fbm(H, WW, 160 * SS, 9, 5), 0, 1)
    ext = lambda q: np.where(q.max(1) > .5)[0][[0, -1]]; (a1, b1), (a2, b2) = ext(m1), ext(m2); w = np.where(E(m1, 3) > .5, np.clip((yy - a1) / (b1 - a1), 0, 1), np.clip((yy - a2) / (b2 - a2), 0, 1)); en = mix(mix(lin(0x16105C), lin(0x3A2CC4), step(0, .55, w)), lin(0xE0489C), step(.45, 1.02, w)); en = mix(en, lin(0x2FB4E8), step(.58, .95, neb2) * .50 * (1 - w)); en = mix(en, lin(0xFF8FB8), step(.62, 1.0, neb) * .45 * w)
    ne = normals(blur(hi, 3 * SS), .9); win = np.exp(-((ne[..., 1] + .34) / .16) ** 2) * (ne[..., 0] < .25); gloss = step(.0, 1, np.clip(1 - di / (34 * SS), 0, 1)) * np.clip(-ne[..., 1] * 1.3, 0, 1)
    en = en * (1 - .55 * np.exp(-(di / (4 * SS)) ** 2))[..., None] + (gloss * .10)[..., None] * lin(0xCFE0FF)
    dust = (np.random.default_rng(4).random((H // 2, WW // 2)) > .9972).astype(F); dust = cv2.resize(dust, (WW, H), interpolation=cv2.INTER_LINEAR) * (.4 + .6 * neb); en = en + dust[..., None] * .8
    # l'orbite : un trait d'or qui passe derrière les mots en haut, devant en bas, et finit en étoile
    def orbit(front):
        q = np.zeros((H, WW), F); cx, cy, rx, ry, rot = 590, mid + 22, 535, 236, -.20; A = np.linspace(.10 * np.pi, .97 * np.pi, 420) if front else np.linspace(1.02 * np.pi, 1.86 * np.pi, 420); P = []
        for a in A: x, y = rx * np.cos(a), ry * np.sin(a); P.append((cx + x * np.cos(rot) - y * np.sin(rot), cy + x * np.sin(rot) + y * np.cos(rot)))
        for i, (x, y) in enumerate(P): t = i / (len(P) - 1); w = (1.5 + 8.5 * (1 - t) ** .8) if front else 2.6 + 2.0 * t; cv2.circle(q, (int(x * SS), int(y * SS)), max(1, int(w * SS)), 1, -1, cv2.LINE_AA)
        return q, P
    ob, _ = orbit(False); of, pf = orbit(True); sx, sy = pf[0]; star = np.zeros((H, WW), F); pts = []
    for k in range(10): a = -np.pi / 2 + k * np.pi / 5 + .18; R = 66 if k % 2 == 0 else 29; pts.append(((sx + R * np.cos(a)) * SS, (sy + R * np.sin(a)) * SS))
    cv2.fillPoly(star, [np.array(pts, np.int32)], 1, cv2.LINE_AA); star = np.clip((blur(star, 3 * SS) - .42) * 6, 0, 1)
    def gold(q, bev): hq, _ = relief(q, bev); nq = normals(blur(hq, .9 * SS), 1.25); return gold_env(nq[..., 1], nq[..., 0]) * (.6 + .7 * np.clip(nq @ key, 0, 1))[..., None] + (np.clip(nq @ dirv(-.4, -.8, 1.6), 0, 1) ** 60)[..., None] * np.array([1., .93, .7], F) * .8
    z, sd = side(rim, 17 * SS, 0, .95, .0010 / SS); vis = (z > 0).astype(F); cs = mix(lin(0x3C3488), lin(0x0B0724), np.clip(z * 1.3, 0, 1)) * (1 + .5 * np.clip(-sd[..., 0], -1, 1))[..., None]
    img = np.zeros((H, WW, 3), F); a = np.zeros((H, WW), F); solid = np.maximum(np.maximum(rim, vis), np.maximum(star, np.maximum(ob, of)))
    img, a = over(img, a, lin(0x12082E), np.clip(blur(E(solid, 8), 15 * SS) * .82, 0, 1)); img, a = over(img, a, lin(0x1A1040), E(ob, 3)); img, a = over(img, a, np.clip(gold(ob, 4 * SS), 0, 1), ob)
    img, a = over(img, a, lin(0x150B36), E(np.maximum(rim, vis), 5)); img, a = over(img, a, cs, blur(vis, .7 * SS)); img, a = over(img, a, np.clip(chrome, 0, 1), rim); img, a = over(img, a, np.clip(en, 0, 1), inner)
    fr = np.maximum(of, star); img, a = over(img, a, np.zeros(3, F), np.clip(blur(np.roll(fr, 8 * SS, 0), 6 * SS), 0, 1) * a * .55); img, a = over(img, a, lin(0x3A1A10), E(fr, 4)); img, a = over(img, a, np.clip(gold(of, 7 * SS), 0, 1), of); img, a = over(img, a, np.clip(gold(star, 22 * SS), 0, 1), star)
    # ce qui luit : les étoiles prises dans l'émail, et celle de l'orbite
    g = np.zeros((H, WW, 3), F); g += (blur(star, 26 * SS) * .55)[..., None] * lin(0xFFC860); n0 = 0
    while n0 < 46:
        X, Y = int(r.uniform(40, 1160) * SS), int(r.uniform(60, 760) * SS)
        if inner[min(H - 1, Y), X] < .5: continue
        n0 += 1; z0 = r.uniform(2.0, 5.2) * SS * (1.9 if n0 % 7 == 0 else 1); R = int(z0 * 5)
        if X - R < 0 or Y - R < 0 or X + R >= WW or Y + R >= H: continue
        w, q0 = np.mgrid[-R:R + 1, -R:R + 1].astype(F); q = np.exp(-(q0 * q0 + w * w) / (z0 * .55) ** 2) + .8 * np.exp(-np.abs(q0) / (z0 * 1.1)) * np.exp(-(w / (z0 * .16)) ** 2) + .8 * np.exp(-np.abs(w) / (z0 * 1.1)) * np.exp(-(q0 / (z0 * .16)) ** 2); g[Y - R:Y + R + 1, X - R:X + R + 1] += q[..., None] * lin(0xEAF0FF)
    return img, a, g


# ------------------------------------------------------------------------------------------------- Boa glouton : des lettres en peau de serpent, posées sur le sable
BOA = {"fr": ("BOA", "GLOUTON"), "en": ("GREEDY", "BOA"), "it": ("BOA", "GOLOSONE"), "es": ("BOA", "GLOTONA"), "ru": ("УДАВ", "ОБЖОРА")}


def boa(fonts, lang):
    l1, l2 = BOA[lang]; H, WW = 940 * SS, W * SS; fp = fonts / "SeymourOne.ttf"; yy, xx = np.mgrid[0:H, 0:WW].astype(F); u = (xx / WW - .5) * 2
    def put(t, size, base, wide, track, seed):
        while font(fp, int(size)).getlength(t) + track * len(t) > wide: size *= .97
        return line(H, WW, t, font(fp, int(size)), WW / 2, base, track, (2.2, 7 * SS, .03), seed), size
    first = len(l1) <= 4; m1, s1 = put(l1, (330 if first else 250) * SS, 380 * SS, 1000 * SS, 4 * SS, 7); m2, s2 = put(l2, (250 if first else 380) * SS, 690 * SS, 1060 * SS, 2 * SS, 3)
    free = min((int(np.argmax(m2[:, q] > .5)) - (H - 1 - int(np.argmax(m1[::-1, q] > .5))) for q in range(0, WW, 8) if m1[:, q].max() > .5 and m2[:, q].max() > .5), default=40 * SS); m1 = np.roll(m1, int(free - 20 * SS), 0); m = np.maximum(m1, m2)
    m = np.clip((blur(m, 4 * SS) - .46) * 7 + .5, 0, 1); E = lambda q, k: np.clip(blur(cv2.dilate(q, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (2 * k * SS + 1, 2 * k * SS + 1))), .8 * SS), 0, 1)
    # le corps : bombé comme un serpent, d'un bord à l'autre de la lettre
    h, d = relief(m, 40 * SS); h = blur(h, 5 * SS) * .95
    # les écailles : en losange, qui se chevauchent, plus larges au milieu du corps
    wx, wy = fbm(H, WW, 260 * SS, 5, 2) * 16 * SS, fbm(H, WW, 260 * SS, 6, 2) * 16 * SS; c = 17.5 * SS; a = (xx + wx + (yy + wy) * .62) / c; b = (-(xx + wx) + (yy + wy) * .62) / c; fa, fb = a - np.floor(a) - .5, b - np.floor(b) - .5; ia, ib = np.floor(a).astype(int), np.floor(b).astype(int)
    edge = .5 - np.maximum(np.abs(fa), np.abs(fb)); dome = np.sqrt(np.clip(1 - ((np.abs(fa) * 2) ** 3.2 + (np.abs(fb) * 2) ** 3.2) * .80, 0, 1)); tip = (fa + fb) * .55; rnd = np.random.default_rng(8).uniform(-1, 1, (64, 64)).astype(F)[ia % 64, ib % 64]; body = step(2 * SS, 12 * SS, d)
    hh = h + (dome * 5.6 + tip * 3.4) * SS * (.45 + .55 * body); hh = blur(hh, .7 * SS); n = normals(hh, 1.2)
    # la robe : orangé, avec de grandes selles brun-rouge cerclées de noir, écaille par écaille
    sx = (ia - ib) * c / 2; sy = (ia + ib) * c / 1.24; q = fbm(H, WW, 190 * SS, 13, 3) * .10; per = 168 * SS; ph = (sx * .96 + sy * .28) / per; cell = np.abs(ph - np.floor(ph) - .5) * 2; back = np.abs(((sy * .96 - sx * .20) / (150 * SS)) % 1 - .5) * 2; spot = cell * .95 + back * .62 + q + rnd * .035
    base = mix(lin(0xFF7E14), lin(0xDE3F0A), np.clip(.5 + .5 * (yy / H * 2 - 1) + rnd * .35, 0, 1)); saddle = mix(lin(0xB3200F), lin(0x7C0F0C), np.clip(.5 + rnd * .5, 0, 1)); col = mix(base, lin(0x1D0806), step(.70, .68, spot)); col = mix(col, saddle, step(.52, .50, spot)); col = mix(col, lin(0xFFB43A), np.clip(step(.98, 1.12, spot), 0, 1) * .7)
    col = col * (1 + .16 * rnd)[..., None]; groove = step(.0, .11, edge); col = col * (.30 + .70 * groove)[..., None]
    key = dirv(-.45, -.8, .55); dif = np.clip(n @ key, 0, 1); spec = np.clip(n @ dirv(-.45, -.8, 1.5), 0, 1) ** 46; ns = normals(h, 1.1); sheen = np.clip(ns @ dirv(-.35, -.85, .9), 0, 1) ** 9; ao = np.clip(1 + (h - blur(h, 16 * SS)) * .022 / SS, .35, 1.1); warm = np.clip(ns @ dirv(.5, .8, .25), 0, 1) ** 1.6
    lit = col * (np.array([1.62, 1.50, 1.30], F) * dif[..., None] + np.array([.20, .17, .20], F)) * ao[..., None] + (spec * .62 + sheen * .10)[..., None] * np.array([1., .95, .85], F) * ao[..., None] + warm[..., None] * np.array([.42, .24, .10], F) * (.25 + col)
    z, sd = side(m, 20 * SS, 0, .95, .0008 / SS); vis = (z > 0).astype(F); cs = mix(lin(0x8A3A12), lin(0x260A06), np.clip(z * 1.2, 0, 1))
    img = np.zeros((H, WW, 3), F); al = np.zeros((H, WW), F); solid = np.maximum(m, vis); sh = np.clip(blur(cv2.warpAffine(E(solid, 2), np.array([[1, 0, 20 * SS], [0, 1, 26 * SS]], F), (WW, H)), 11 * SS) * .62, 0, 1); img, al = over(img, al, lin(0x1A0C08), sh)
    img, al = over(img, al, lin(0x1A0806), np.clip(blur(E(solid, 9), 8 * SS) * .9, 0, 1)); img, al = over(img, al, lin(0x1D0906), E(solid, 6)); img, al = over(img, al, cs, blur(vis, .7 * SS)); img, al = over(img, al, np.clip(lit, 0, 1), m)
    # ce qui luit : le soleil qui glisse sur les écailles
    r = np.random.default_rng(5); g = ((spec * 1.1 + sheen * .16) * m * (.25 + .75 * (rnd > .35)))[..., None] * lin(0xFFC98A) * .7; return img, al, g


# ------------------------------------------------------------------------------------------------- La machine à billes : du bois découpé, une rigole creusée où court une bille d'acier
MARBLE = {"fr": ("LA MACHINE", "À BILLES"), "en": ("MARBLE", "MACHINE"), "it": ("LA MACCHINA", "DELLE BIGLIE"), "es": ("LA MÁQUINA", "DE CANICAS"), "ru": ("МАШИНА", "ДЛЯ ШАРИКОВ")}


def marble(fonts, lang):
    l1, l2 = MARBLE[lang]; H, WW = 860 * SS, W * SS; fp = fonts / "SeymourOne.ttf"; yy, xx = np.mgrid[0:H, 0:WW].astype(F); r = np.random.default_rng(31)
    def put(t, size, base, wide, track, seed):
        while font(fp, int(size)).getlength(t) + track * len(t) > wide: size *= .97
        return line(H, WW, t, font(fp, int(size)), WW / 2, base, track, (2.6, 6 * SS, .02), seed)
    m1 = put(l1, 220 * SS, 300 * SS, 1040 * SS, 5 * SS, 4); m2 = put(l2, 250 * SS, 640 * SS, 1060 * SS, 5 * SS, 9)
    free = min((int(np.argmax(m2[:, q] > .5)) - (H - 1 - int(np.argmax(m1[::-1, q] > .5))) for q in range(0, WW, 8) if m1[:, q].max() > .5 and m2[:, q].max() > .5), default=40 * SS); m1 = np.roll(m1, int(free - 46 * SS), 0); m = np.maximum(m1, m2)
    E = lambda q, k: np.clip(blur(cv2.dilate(q, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (2 * k * SS + 1, 2 * k * SS + 1))), .8 * SS), 0, 1)
    # chaque lettre est sciée dans sa planche : sa teinte, le sens de son fil, ses noeuds
    lab = cv2.connectedComponents((m > .5).astype(np.uint8))[1]; cnt = lab.max() + 1; hue = r.permutation(np.linspace(0, 1, cnt))[lab]; ang = r.uniform(-.16, .16, cnt)[lab].astype(F); off = r.uniform(0, 4000, cnt)[lab].astype(F)
    gx, gy = xx * np.cos(ang) + yy * np.sin(ang), -xx * np.sin(ang) + yy * np.cos(ang); warp = fbm(H, WW, 420 * SS, 3, 3) * 40 * SS + fbm(H, WW, 120 * SS, 4, 3) * 4 * SS; ring = (gy + warp + off) / (8.5 * SS); ringv = ring - np.floor(ring); late = step(.45, .96, ringv) * (1 - step(.96, 1.0, ringv)); fib = cv2.resize(r.standard_normal((H // 2, 60)).astype(F), (WW, H), interpolation=cv2.INTER_CUBIC); pore = (cv2.resize(r.random((H // 2, 150)).astype(F), (WW, H), interpolation=cv2.INTER_LINEAR) > .93).astype(F)
    tone = lambda a, b, c: mix(mix(lin(a), lin(b), np.clip(hue * 2, 0, 1)), lin(c), np.clip(hue * 2 - 1, 0, 1)); light = tone(0xF3C98A, 0xD98F4C, 0xB4602C); dark = tone(0xC98B48, 0x9C5424, 0x6E3014); col = mix(light, dark, np.clip(late * .62 + fib * .06 + pore * .34, 0, 1)); col = col * (1 + .10 * fbm(H, WW, 120 * SS, 9, 3))[..., None]
    h, d = relief(m, 9 * SS); h = blur(h, 1.0 * SS) - late * .10 * SS - pore * .16 * SS; n = normals(h, 1.25); key = dirv(-.45, -.8, .6); dif = np.clip(n @ key, 0, 1); spec = np.clip(n @ dirv(-.45, -.8, 1.5), 0, 1) ** 34; ao = np.clip(1 + (h - blur(h, 7 * SS)) * .05 / SS, .4, 1.15)
    lit = col * (np.array([1.40, 1.30, 1.14], F) * dif[..., None] + np.array([.24, .24, .27], F)) * ao[..., None] + spec[..., None] * np.array([1., .94, .84], F) * .12
    # des chevilles de laiton
    pegs = np.zeros((H, WW), F); cc = cv2.connectedComponentsWithStats((m > .5).astype(np.uint8)); dd = cv2.distanceTransform((m > .5).astype(np.uint8), cv2.DIST_L2, 5)
    for k in range(1, cc[0]):
        x0, y0, w0, h0, ar = cc[2][k]
        if ar < 5000 * SS * SS: continue
        for fx, fy in ((.12, .12), (.88, .88)):
            sub = (cc[1] == k) * dd; yyy, xxx = np.mgrid[y0:y0 + h0, x0:x0 + w0]; cost = np.hypot((xxx - x0 - fx * w0), (yyy - y0 - fy * h0)) + (sub[y0:y0 + h0, x0:x0 + w0] < 17 * SS) * 1e6; j = np.unravel_index(cost.argmin(), cost.shape)
            if cost[j] < 1e6: cv2.circle(pegs, (int(x0 + j[1]), int(y0 + j[0])), int(7.5 * SS), 1, -1, cv2.LINE_AA)
    hp, dp = relief(pegs, 7 * SS); np_ = normals(blur(hp, .8 * SS), 1.3); brass = gold_env(np_[..., 1], np_[..., 0]) * (.5 + .8 * np.clip(np_ @ key, 0, 1))[..., None] + (np.clip(np_ @ dirv(-.45, -.8, 1.5), 0, 1) ** 50)[..., None] * .8
    # la tranche, plus claire : on y voit la coupe de la scie
    z, sd = side(m, 30 * SS, 0, .95, .0008 / SS); vis = (z > 0).astype(F); cs = mix(lin(0x9A5A28), lin(0x35180A), np.clip(z * 1.15, 0, 1)) * (1 + .16 * np.sin(xx / SS * .9 + fib * 2) + .35 * np.clip(-sd[..., 0], -1, 1))[..., None]
    # la rigole qui porte les mots, avec son arrondi ; la bille d'acier attend en haut à gauche
    solid = np.maximum(m, vis); ry = lambda x, b, sl: b + sl * (x - 600); img = np.zeros((H, WW, 3), F); a = np.zeros((H, WW), F); base = np.where(m2.max(1) > .5)[0].max() / SS
    rail = np.zeros((H, WW), F); X = np.linspace(40, 1160, 700); Y = base + 30 + 46 * (X - 40) / 1120 + 10 * np.sin((X - 40) / 1120 * np.pi)
    for x, y in zip(X, Y): cv2.circle(rail, (int(x * SS), int(y * SS)), int(15 * SS), 1, -1, cv2.LINE_AA)
    hr, dr = relief(rail, 17 * SS); gro = np.exp(-((dr - 17 * SS) / (6.5 * SS)) ** 2) * rail; hr = blur(hr, SS) - gro * 11 * SS; nr = normals(hr, 1.2); cr = mix(lin(0xC4472C), lin(0x8E2A18), np.clip(late * .5 + fib * .08, 0, 1)) * (.24 + 1.25 * np.clip(nr @ key, 0, 1))[..., None] + (np.clip(nr @ dirv(-.45, -.8, 1.5), 0, 1) ** 40)[..., None] * .35
    bx, by = 66, float(np.interp(66, X, Y)) - 30; ball = np.zeros((H, WW), F); cv2.circle(ball, (int(bx * SS), int(by * SS)), 32 * SS, 1, -1, cv2.LINE_AA); qx, qy = (xx / SS - bx) / 32, (yy / SS - by) / 32; qz = np.sqrt(np.clip(1 - qx * qx - qy * qy, 0, 1)); nb = np.stack([qx, qy, qz], -1); t = np.clip(.5 - (2 * qz * nb[..., 1]) * .5, 0, 1); k = np.array([0, .30, .46, .52, .70, 1], F); c = np.stack([lin(v) for v in (0x6B4426, 0xB98652, 0x3A2A22, 0xB9C4CC, 0xF4F8FC, 0x9FB0BE)]); steel = np.stack([np.interp(t, k, c[:, i]) for i in range(3)], -1).astype(F) * (.45 + .6 * qz)[..., None] + (np.clip(nb @ (dirv(-.45, -.8, 1.3)), 0, 1) ** 90)[..., None]
    alls = np.maximum(np.maximum(solid, rail), ball); img, a = over(img, a, lin(0x140A05), np.clip(blur(cv2.warpAffine(E(alls, 3), np.array([[1, 0, 9 * SS], [0, 1, 15 * SS]], F), (WW, H)), 12 * SS) * .72, 0, 1)); img, a = over(img, a, lin(0x24110A), E(rail, 4)); img, a = over(img, a, np.clip(cr, 0, 1), rail)
    img, a = over(img, a, lin(0x1E0D06), E(solid, 5)); img, a = over(img, a, np.clip(cs, 0, 1), blur(vis, .7 * SS)); img, a = over(img, a, np.clip(lit, 0, 1), m); img, a = over(img, a, lin(0x1E0D06), E(pegs, 2) * m * .8); img, a = over(img, a, np.clip(brass, 0, 1), pegs)
    img, a = over(img, a, lin(0x1E0D06), E(ball, 2)); img, a = over(img, a, np.clip(steel, 0, 1), ball)
    g = ((spec * m * .5)[..., None] * lin(0xFFE2B0) + (np.clip(np_ @ dirv(-.45, -.8, 1.5), 0, 1) ** 50 * pegs)[..., None] * lin(0xFFE0A0) + (np.clip(nb @ dirv(-.45, -.8, 1.3), 0, 1) ** 40 * ball)[..., None]) * .9; return img, a, g.astype(F)


# ------------------------------------------------------------------------------------------------- Le vol du dragon : l'acier d'une armure, et deux ailes derrière
DRAGON = {"fr": ("LE VOL DU", "DRAGON"), "en": ("DRAGON", "FLIGHT"), "it": ("IL VOLO DEL", "DRAGO"), "es": ("EL VUELO DEL", "DRAGÓN"), "ru": ("ПОЛЁТ", "ДРАКОНА")}


def steel_env(ny, nx):
    """Ce que l'acier reflète : un ciel d'aube en haut, les crêtes sombres à l'horizon, et la braise en bas."""
    t = np.clip(.5 - ny * .62 + nx * .12, 0, 1); k = np.array([0, .16, .34, .50, .56, .70, .86, 1], F); c = np.stack([lin(v) for v in (0xFFB04A, 0xC4501A, 0x2A2226, 0x22303C, 0x7FA6BC, 0xDCEFF6, 0xFFFFFF, 0x9CC4D6)]); return np.stack([np.interp(t, k, c[:, i]) for i in range(3)], -1).astype(F)


def dragon(fonts, lang):
    l1, l2 = DRAGON[lang]; H, WW = 860 * SS, W * SS; yy, xx = np.mgrid[0:H, 0:WW].astype(F); ru = lang == "ru"; f = (lambda s: font(fonts / "CormorantGaramond[wght].ttf", s, 700)) if ru else (lambda s: font(fonts / "Cinzel[wght].ttf", s, 900))
    def put(t, size, base, wide, track):
        while True:
            g = f(int(size))
            if g.getlength(t) + track * len(t) <= wide: return line(H, WW, t, g, WW / 2, base, track, None, 1)
            size *= .96
    big = l1 if lang == "en" else l2; flip = lang == "en"; mb = put(big, 330 * SS, (440 if flip else 560) * SS, 1010 * SS, 2 * SS); ms = put(l2 if flip else l1, (150 if flip else 108) * SS, (610 if flip else 318) * SS, 720 * SS, 12 * SS)
    thick = lambda q, k: np.clip((blur(cv2.dilate(q, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (2 * k + 1, 2 * k + 1))), 1.0 * SS) - .5) * 4 + .5, 0, 1); mb = thick(mb, 5 * SS if ru else 3 * SS); ms = thick(ms, 2 * SS); E = lambda q, k: np.clip(blur(cv2.dilate(q, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (2 * k * SS + 1, 2 * k * SS + 1))), .8 * SS), 0, 1)
    # les ailes : un bras, quatre doigts, la membrane tendue entre eux, usée au bord
    cy = 430 if flip else 500; wing = np.zeros((H, WW), F); bone = np.zeros((H, WW), F); fold = np.zeros((H, WW), F); P = lambda q: (int(q[0] * SS), int(q[1] * SS))
    for s in (-1, 1):
        S = lambda x, y: (600 + s * x, cy + y); root = S(150, 40); elbow = S(300, -235); wrist = S(420, -372); tips = [S(590, -330), S(588, -130), S(556, 60), S(470, 190), S(330, 236)]
        out = [root, elbow, wrist, tips[0]]
        for a, b in zip(tips, tips[1:]):
            for t in np.linspace(.08, 1, 10): mx, my = (a[0] + b[0]) / 2, (a[1] + b[1]) / 2; hx, hy = mx + (wrist[0] - mx) * .30, my + (wrist[1] - my) * .30; out.append(((1 - t) ** 2 * a[0] + 2 * t * (1 - t) * hx + t * t * b[0], (1 - t) ** 2 * a[1] + 2 * t * (1 - t) * hy + t * t * b[1]))
        cv2.fillPoly(wing, [np.array([P(q) for q in out], np.int32)], 1, cv2.LINE_AA)
        def limb(a, b, w0, w1, bend):
            for t in np.linspace(0, 1, 700): x = a[0] + (b[0] - a[0]) * t + s * bend * np.sin(np.pi * t) * .5; y = a[1] + (b[1] - a[1]) * t - bend * np.sin(np.pi * t); cv2.circle(bone, P((x, y)), max(1, int((w0 + (w1 - w0) * t) * SS)), 1, -1, cv2.LINE_AA)
        limb(root, elbow, 15, 12, 10); limb(elbow, wrist, 13, 10, 8)
        for q in tips: limb(wrist, q, 8, 2.4, 22)
        cv2.fillPoly(bone, [np.array([P((wrist[0] - s * 10, wrist[1] + 6)), P((wrist[0] + s * 12, wrist[1] + 4)), P((wrist[0] + s * 16, wrist[1] - 52))], np.int32)], 1, cv2.LINE_AA)
    db = cv2.distanceTransform((bone < .5).astype(np.uint8), cv2.DIST_L2, 5); sag = np.minimum(db, 46 * SS) * .62; hw = -blur(sag, 5 * SS) + fbm(H, WW, 60 * SS, 3, 4) * 3.4 * SS + np.abs(fbm(H, WW, 130 * SS, 12, 3)) * 8 * SS; nw = normals(hw, 1.1); key = dirv(-.4, -.8, .6); kw = np.clip(nw @ key, 0, 1); v = np.clip((yy / SS - (cy - 380)) / 620, 0, 1)
    mem = mix(mix(lin(0x0E5560), lin(0x12343F), v), lin(0xC2481A), step(.35, 1.0, v) * .85); mem = mem * (.30 + 1.15 * kw)[..., None] * (1 + .12 * fbm(H, WW, 22 * SS, 8, 3))[..., None]
    hb, _ = relief(bone, 12 * SS); nb = normals(blur(hb, 1.2 * SS), 1.25); bo = mix(lin(0x1C4B52), lin(0x6B2A14), v * .8) * (.25 + 1.3 * np.clip(nb @ key, 0, 1))[..., None] + (np.clip(nb @ dirv(-.4, -.8, 1.5), 0, 1) ** 30)[..., None] * lin(0xBFEFF6) * .45
    # l'acier : un biseau net, une gorge dorée, un martelage discret au plat
    m = np.maximum(mb, ms); ha, da = relief(mb, 21 * SS, "chamfer"); hs, ds = relief(ms, 8 * SS, "chamfer"); h = np.maximum(ha, hs); flat = step(19 * SS, 22 * SS, da); gr = np.exp(-((da - 11 * SS) / (1.5 * SS)) ** 2); h = blur(h, .9 * SS) + fbm(H, WW, 26 * SS, 5, 3) * .55 * SS - gr * 1.6 * SS; n = normals(h, 1.35); dif = np.clip(n @ key, 0, 1); spec = np.clip(n @ dirv(-.4, -.8, 1.6), 0, 1) ** 60; ao = np.clip(1 + (h - blur(h, 7 * SS)) * .045 / SS, .35, 1.2)
    st = steel_env(n[..., 1] + fbm(H, WW, 200 * SS, 7, 3) * .06, n[..., 0]) * (.55 + .70 * dif)[..., None]; st = mix(st, lin(0xFFC85A) * (.35 + .9 * dif)[..., None], gr * .9); gs = gold_env(n[..., 1], n[..., 0]) * (.6 + .75 * dif)[..., None]; face = np.where((ms > mb)[..., None], gs, st) * ao[..., None] + spec[..., None] * np.array([1., .96, .88], F) * .8
    z, sd = side(m, 17 * SS, 0, .95, .0009 / SS); vis = (z > 0).astype(F); cs = mix(lin(0x2C4450), lin(0x070B10), np.clip(z * 1.2, 0, 1)); cs = cs + lin(0xE0641E) * (np.clip(sd[..., 1], 0, 1) * .30 * (1 - z * .6))[..., None]
    img = np.zeros((H, WW, 3), F); a = np.zeros((H, WW), F); w0 = np.maximum(wing, bone); img, a = over(img, a, lin(0x05080C), np.clip(blur(E(w0, 7), 13 * SS) * .7, 0, 1)); img, a = over(img, a, lin(0x060C10), E(w0, 4)); img, a = over(img, a, np.clip(mem, 0, 1), wing); img, a = over(img, a, lin(0x081014), E(bone, 2) * a); img, a = over(img, a, np.clip(bo, 0, 1), bone)
    solid = np.maximum(m, vis); img, a = over(img, a, lin(0x04070B), np.clip(blur(E(solid, 11), 13 * SS) * .92, 0, 1)); img, a = over(img, a, lin(0x070B10), E(solid, 6)); img, a = over(img, a, np.clip(cs, 0, 1), blur(vis, .7 * SS)); img, a = over(img, a, np.clip(face, 0, 1), m)
    # ce qui luit : la braise qui monte derrière les lettres, et ses escarbilles
    r = np.random.default_rng(9); rimg = np.clip(blur(E(solid, 2), 15 * SS) - solid, 0, 1) * step(-.1, .9, v) * (a > .05); g = rimg[..., None] * lin(0xFF6A1C) * 1.1 + (gr * mb * .55)[..., None] * lin(0xFF9A3A)
    sp = np.zeros((H, WW, 3), F)
    for k in range(80): x, y = r.uniform(60, 1140), r.uniform(120, 800); q = r.uniform(1.2, 3.6); dx = r.normal(3, 3); cv2.line(sp, P((x, y)), P((x + dx, y - r.uniform(3, 13))), tuple(float(c) for c in lin(0xFFB04A)), max(1, int(q * SS)), cv2.LINE_AA)
    return img, a, (g + sp + blur(sp, 5 * SS) * 1.1).astype(F)


# ------------------------------------------------------------------------------------------------- Mine de rien : la roche fendue comme une géode, l'agate au bord, les cristaux au coeur
MINE = {"fr": ("MINE", "DE RIEN"), "en": ("MINER", "WONDERS"), "it": ("MINIERA", "DI SORPRESE"), "es": ("MINA", "DE SORPRESAS"), "ru": ("ЧУДО", "ШАХТА")}


def mine(fonts, lang):
    l1, l2 = MINE[lang]; H, WW = 960 * SS, W * SS; fp = fonts / "SeymourOne.ttf"; yy, xx = np.mgrid[0:H, 0:WW].astype(F); r = np.random.default_rng(12); E = lambda q, k: np.clip(blur(cv2.dilate(q, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (2 * k * SS + 1, 2 * k * SS + 1))), .8 * SS), 0, 1)
    def put(t, size, base, wide, track, seed):
        while font(fp, int(size)).getlength(t) + track * len(t) > wide: size *= .97
        return line(H, WW, t, font(fp, int(size)), WW / 2, base, track, (3.0, 8 * SS, .03), seed)
    m1 = put(l1, 360 * SS, 400 * SS, 1030 * SS, 10 * SS, 6); m2 = put(l2, 270 * SS, 740 * SS, 1060 * SS, 10 * SS, 2)
    free = min((int(np.argmax(m2[:, q] > .5)) - (H - 1 - int(np.argmax(m1[::-1, q] > .5))) for q in range(0, WW, 8) if m1[:, q].max() > .5 and m2[:, q].max() > .5), default=40 * SS); m1 = np.roll(m1, int(free - 50 * SS), 0); m = np.maximum(m1, m2); cut = (np.where(m1.max(1) > .5)[0].max() + np.where(m2.max(1) > .5)[0].min()) / 2; tall = lambda q: np.ptp(np.where(q.max(1) > .5)[0]) / SS; f1, f2 = (float(np.clip((tall(q) / 215) ** 1.3, .30, 1)) for q in (m1, m2)); fin = np.where(yy > cut, f2, f1).astype(F)
    # la roche : un bord cassé à coups de pioche
    br = cv2.remap(E(m, 5), xx + fbm(H, WW, 46 * SS, 3, 3) * 6 * SS * fin, yy + fbm(H, WW, 46 * SS, 4, 3) * 6 * SS * fin, cv2.INTER_LINEAR); br = np.clip((br - .5) * 3 + .5, 0, 1); d = cv2.distanceTransform((br > .5).astype(np.uint8), cv2.DIST_L2, 5); big = blur(cv2.dilate(d, np.ones((3, 3))), 20 * SS)
    rim = (11 * SS + fbm(H, WW, 70 * SS, 8, 3) * 4 * SS) * fin; hole = np.clip((d - rim) / SS + .5, 0, 1); di = np.maximum(d - rim, 0)
    def cells(n, seed, sy=1.0):
        g = np.random.default_rng(seed); pts = np.ones((H, WW), np.uint8); px, py = g.integers(0, WW, n), g.integers(0, H, n); pts[py, px] = 0; dist, lb = cv2.distanceTransformWithLabels(pts, cv2.DIST_L2, 5, labelType=cv2.DIST_LABEL_PIXEL); k = lb.max() + 1; cx, cy = np.zeros(k, F), np.zeros(k, F); cx[lb[py, px]], cy[lb[py, px]] = px, py; return dist, lb, cx[lb], cy[lb], g, k
    # les éclats de la roche
    _, lr, _, _, g, k = cells(2600, 21); ax, ay = g.normal(0, .34, k).astype(F)[lr], g.normal(0, .34, k).astype(F)[lr]; h = np.minimum(d, rim) * 1.25 + fbm(H, WW, 20 * SS, 9, 4) * 2.2 * SS; nr = normals(h, 1.1) + np.stack([ax, ay, 0 * ax], -1); nr /= np.linalg.norm(nr, axis=-1, keepdims=True); key = dirv(-.45, -.8, .6)
    rock = mix(lin(0x8C7F7A), lin(0x4C4450), np.clip(.5 + g.normal(0, .3, k).astype(F)[lr] + fbm(H, WW, 90 * SS, 2, 3) * .4, 0, 1)) * (np.array([1.32, 1.18, 1.0], F) * np.clip(nr @ key, 0, 1)[..., None] + np.array([.16, .16, .24], F)); rock = rock * np.clip(.45 + d / (10 * SS), 0, 1)[..., None]
    # l'agate : trois filets clairs entre la roche et le creux
    ag = di / SS / fin + fbm(H, WW, 40 * SS, 15, 2) * 1.2; band = step(8.5, 7.5, ag); ring = .5 + .5 * np.sin(ag * 2.0); agate = mix(mix(lin(0xFFF0DC), lin(0xE9A64E), ring), lin(0x8C4FC0), step(4.5, 7.5, ag))
    # les cristaux : des pointes à six pans, tournées vers le fond
    inn = np.maximum(di - 8 * SS * fin, 0) / fin; dv, lc, cx, cy, g, k = cells(5200, 33); th = g.uniform(0, 2 * np.pi, k).astype(F)[lc]; tx, ty = g.normal(0, .30, k).astype(F)[lc], g.normal(0, .30, k).astype(F)[lc]; a = np.arctan2(yy - cy - ty * 9 * SS, xx - cx - tx * 9 * SS) - th; s6 = np.floor(a / (np.pi / 3)) * (np.pi / 3) + np.pi / 6 + th
    nc = np.stack([np.cos(s6) * .74 + tx, np.sin(s6) * .74 + ty, np.full_like(s6, .62)], -1); nc /= np.linalg.norm(nc, axis=-1, keepdims=True); lum = np.clip(nc @ key, 0, 1); hot = np.clip(nc @ dirv(-.45, -.8, 1.1), 0, 1) ** 16; deep = np.clip(inn / np.maximum(big - 21 * SS, 6 * SS), 0, 1); tint = g.uniform(0, 1, k).astype(F)[lc]; e1 = np.abs(((a / (np.pi / 3)) % 1) - .5) * 2
    cr = mix(mix(lin(0x4A12A0), lin(0x9A3CF0), lum * 1.1), lin(0xF0B4FF), np.clip(lum * 1.5 - .95 + tint * .16, 0, 1)) * (.42 + .95 * lum)[..., None]; cr = cr + (hot * (.35 + .65 * (tint > .6)))[..., None] * np.array([1., .92, 1.], F) * .9 + (step(.90, 1.0, e1) * .10)[..., None] * lin(0xF6CFFF)
    shade = np.clip(.38 + inn / (15 * SS), 0, 1); up = np.roll(hole, 7 * SS, 0); shade = shade * np.clip(.35 + .65 * blur(up, 5 * SS), 0, 1); cr = cr * shade[..., None] + lin(0xC65CFF) * (deep ** 2 * .22)[..., None]
    face = mix(rock, mix(cr, agate * (.45 + .75 * np.clip(.5 - normals(blur(hole, 3 * SS) * 18 * SS, 1)[..., 1] * .6, 0, 1))[..., None], band), hole)
    z, sd = side(br, 24 * SS, 0, .95, .0008 / SS); vis = (z > 0).astype(F); cs = mix(lin(0x4A4048), lin(0x120D16), np.clip(z * 1.2, 0, 1)) * (.75 + .6 * np.clip(nr[..., 0] * .5 + .5, 0, 1))[..., None]; solid = np.maximum(br, vis)
    img = np.zeros((H, WW, 3), F); al = np.zeros((H, WW), F); img, al = over(img, al, lin(0x08050C), np.clip(blur(cv2.warpAffine(E(solid, 4), np.array([[1, 0, 0], [0, 1, 14 * SS]], F), (WW, H)), 13 * SS) * .85, 0, 1)); img, al = over(img, al, lin(0x0E0914), E(solid, 5)); img, al = over(img, al, np.clip(cs, 0, 1), blur(vis, .7 * SS)); img, al = over(img, al, np.clip(face, 0, 1), br)
    # ce qui luit : le coeur des cristaux, et quelques éclats en croix
    gl = (hole * (1 - band) * (hot * (tint > .45) * .9 + deep ** 2 * .16))[..., None] * lin(0xDE8CFF) + blur(hole * (1 - band), 14 * SS)[..., None] * lin(0x9A3CF0) * .22; ys, xs = np.where((hole > .9) & (band < .1) & (hot > .8)); st = np.zeros((H, WW, 3), F)
    for j in r.choice(len(xs), min(16, len(xs)), replace=False):
        x, y, q = int(xs[j]), int(ys[j]), int(r.uniform(9, 22) * SS)
        for dx, dy in ((1, 0), (0, 1)): cv2.line(st, (x - dx * q, y - dy * q), (x + dx * q, y + dy * q), (1., .86, 1.), max(1, SS), cv2.LINE_AA)
    return img, al, (gl + st * .8 + blur(st, 4 * SS) * 1.6).astype(F)


# ------------------------------------------------------------------------------------------------- Badaboum Pastèque : des lettres taillées dans le fruit, l'écorce sur la tranche, le jus qui gicle
SLING = {"fr": ("BADABOUM", "PASTÈQUE"), "en": ("WATERMELON", "WALLOP"), "it": ("PATAPUM", "ANGURIA"), "es": ("CATAPÚN", "SANDÍA"), "ru": ("БУМ", "АРБУЗ")}


def melon(fonts, lang):
    l1, l2 = SLING[lang]; H, WW = 940 * SS, W * SS; fp = fonts / "SeymourOne.ttf"; yy, xx = np.mgrid[0:H, 0:WW].astype(F); r = np.random.default_rng(14); E = lambda q, k: np.clip(blur(cv2.dilate(q, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (2 * k * SS + 1, 2 * k * SS + 1))), .8 * SS), 0, 1)
    def put(t, size, base, wide, track, seed):
        while font(fp, int(size)).getlength(t) + track * len(t) > wide: size *= .97
        return line(H, WW, t, font(fp, int(size)), WW / 2, base, track, (5.0, 13 * SS, .05), seed)
    m1 = put(l1, 330 * SS, 380 * SS, 1030 * SS, 6 * SS, 11); m2 = put(l2, 330 * SS, 740 * SS, 1030 * SS, 6 * SS, 5)
    def tall(q, top):   # les mots longs grandissent en hauteur, pour remplir l'écran
        rows = np.where(q.max(1) > .5)[0]; c = q[rows[0] - 4:rows[-1] + 4]; c = cv2.resize(c, (WW, int(len(c) * 1.34)), interpolation=cv2.INTER_CUBIC); o = np.zeros_like(q); o[top * SS:top * SS + len(c)] = c; return np.clip(o, 0, 1)
    m1, m2 = tall(m1, 110), tall(m2, 520); free = min((int(np.argmax(m2[:, q] > .5)) - (H - 1 - int(np.argmax(m1[::-1, q] > .5))) for q in range(0, WW, 8) if m1[:, q].max() > .5 and m2[:, q].max() > .5), default=40 * SS); m1 = np.roll(m1, int(free - 50 * SS), 0); m = np.maximum(m1, m2); m = np.clip((blur(m, 4 * SS) - .47) * 7 + .5, 0, 1)
    d = cv2.distanceTransform((m > .5).astype(np.uint8), cv2.DIST_L2, 5) / SS; w = d + fbm(H, WW, 40 * SS, 3, 2) * 1.1; h, _ = relief(m, 7 * SS); grain = fbm(H, WW, 7 * SS, 5, 3); fibre = fbm(H, WW, 46 * SS, 6, 4); h = blur(h, 1.1 * SS) + grain * .30 * SS + fibre * 1.3 * SS; key = dirv(-.45, -.8, .6)
    # les pépins, rangés en suivant le bord, jamais collés
    seeds = np.zeros((H, WW), F); got = []; ys, xs = np.where((d > 15) & (d < 26)); gx, gy = cv2.Sobel(blur(d, 3 * SS), cv2.CV_32F, 1, 0), cv2.Sobel(blur(d, 3 * SS), cv2.CV_32F, 0, 1)
    for j in r.permutation(len(xs))[:60000]:
        x, y = int(xs[j]), int(ys[j])
        if all((x - a) ** 2 + (y - b) ** 2 > (46 * SS) ** 2 for a, b in got): got.append((x, y)); cv2.ellipse(seeds, (x, y), (int(8.5 * SS), int(5.2 * SS)), float(np.degrees(np.arctan2(gy[y, x], gx[y, x])) + r.normal(0, 14)), 0, 360, 1, -1, cv2.LINE_AA)
    pit = E(seeds, 2); hs, _ = relief(seeds, 5 * SS); h = h - blur(pit, 1.5 * SS) * 4 * SS; n = normals(h, 1.15); dif = np.clip(n @ key, 0, 1); wet = np.clip(n @ dirv(-.45, -.8, 1.4), 0, 1) ** 40; drops = np.clip(n @ dirv(.3, -.5, 1.2), 0, 1) ** 60
    flesh = mix(lin(0xFF4A4E), lin(0xD3122C), np.clip(d / 34 + fibre * .5, 0, 1)); flesh = mix(flesh, lin(0xFF9C92), np.clip(grain * .30 - .06, 0, .3)); flesh = mix(lin(0xFFC4AE), flesh, step(5.0, 9.5, w)); flesh = mix(lin(0xF6F5D4), flesh, step(3.8, 6.2, w)); flesh = mix(lin(0x9CCB5A), flesh, step(1.8, 3.4, w)); flesh = mix(lin(0x1F6B2C), flesh, step(.5, 1.7, w))
    lit = flesh * (np.array([1.30, 1.24, 1.12], F) * dif[..., None] + np.array([.30, .24, .26], F)) * np.clip(1 - (pit - seeds).clip(0) * .55, 0, 1)[..., None] + lin(0xFF5A4A) * (step(10, 26, d) * .10)[..., None] + (wet * .55 + drops * .20)[..., None]
    ns = normals(blur(hs, .8 * SS), 1.3); sd_ = mix(lin(0x2A140C), lin(0x0A0504), np.clip(1 - ns @ key, 0, 1)) + (np.clip(ns @ dirv(-.45, -.8, 1.4), 0, 1) ** 30)[..., None] * .85
    # l'écorce : ses rayures en zigzag sur la tranche
    z, sd = side(m, 34 * SS, 0, .95, .0008 / SS); vis = (z > 0).astype(F); u = (xx / SS + np.sin(yy / SS * .32 + np.floor(xx / SS / 30) * 1.7) * 3.2 + fbm(H, WW, 20 * SS, 9, 2) * 9) / 30; stripe = np.abs(u - np.floor(u) - .5) * 2; rind = mix(lin(0x8FCB4A), lin(0x12571F), step(.62, .40, stripe)) * np.clip(1.08 - z * .85, .15, 1)[..., None]; rind = rind + (np.exp(-((z - .28) / .09) ** 2) * .22)[..., None]
    # le jus : des gouttes qui partent du choc, et des coulures sous les lettres
    juice = np.zeros((H, WW), F); solid = np.maximum(m, vis)
    rows = np.where(m.max(1) > .5)[0] / SS; y0, y1 = rows[0], rows[-1]; near = cv2.distanceTransform((solid < .5).astype(np.uint8), cv2.DIST_L2, 5) / SS
    for k in range(150):
        a = r.uniform(0, 2 * np.pi); q = r.uniform(.80, 1.10); x, y = 600 + np.cos(a) * 560 * q, (y0 + y1) / 2 + np.sin(a) * (y1 - y0) * .60 * q
        if not (20 < x < 1180 and 20 < y < H / SS - 20) or not 9 < near[int(y * SS), int(x * SS)] < 44: continue
        w0 = r.uniform(2.2, 8.5); ln = w0 * r.uniform(1, 2.6)
        for t in np.linspace(0, 1, 18): cv2.circle(juice, (int((x + np.cos(a) * ln * t) * SS), int((y + np.sin(a) * ln * t) * SS)), max(1, int(w0 * (1 - .75 * (1 - t)) * SS)), 1, -1, cv2.LINE_AA)
    hj, _ = relief(juice, 7 * SS); nj = normals(blur(hj, 1.0 * SS), 1.3); ju = mix(lin(0xB70E22), lin(0xFF5A50), np.clip(nj @ dirv(.3, .7, .6), 0, 1)) * (.55 + .6 * np.clip(nj @ key, 0, 1))[..., None] + (np.clip(nj @ dirv(-.45, -.8, 1.4), 0, 1) ** 34)[..., None]
    img = np.zeros((H, WW, 3), F); al = np.zeros((H, WW), F); img, al = over(img, al, lin(0x5A0A12), E(juice, 2) * .9); img, al = over(img, al, np.clip(ju, 0, 1), juice)
    img, al = over(img, al, lin(0x0A1A08), np.clip(blur(cv2.warpAffine(E(solid, 3), np.array([[1, 0, 8 * SS], [0, 1, 16 * SS]], F), (WW, H)), 12 * SS) * .6, 0, 1)); img, al = over(img, al, lin(0x0C2A10), E(solid, 6)); img, al = over(img, al, np.clip(rind, 0, 1), blur(vis, .7 * SS)); img, al = over(img, al, np.clip(lit, 0, 1), m); img, al = over(img, al, np.clip(sd_, 0, 1), seeds)
    g = ((wet * .8 + drops * .5) * m)[..., None] * lin(0xFFE6DE) * .8 + (np.clip(nj @ dirv(-.45, -.8, 1.4), 0, 1) ** 34 * juice)[..., None] * .5; return img, al, g.astype(F)


# ------------------------------------------------------------------------------------------------- Les Gommimaux : de la gomme translucide, la lumière dedans, le sucre dessus
JELLY = {"fr": ("LES", "GOMMIMAUX"), "en": ("THE", "GUMBEASTIES"), "it": ("I", "GOMMANIMALI"), "es": ("LOS", "GOMINIMALES"), "ru": ("", "МАРМЕЗВЕРЯТА")}


def gummy(fonts, lang):
    l1, l2 = JELLY[lang]; H, WW = 860 * SS, W * SS; fp = fonts / "SeymourOne.ttf"; yy, xx = np.mgrid[0:H, 0:WW].astype(F); r = np.random.default_rng(3); E = lambda q, k: np.clip(blur(cv2.dilate(q, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (2 * k * SS + 1, 2 * k * SS + 1))), .8 * SS), 0, 1)
    # un mot très long se coupe en deux rangées, pour que les lettres restent grosses
    cut = {"fr": ("GOMMI", "MAUX"), "en": ("GUM", "BEASTIES"), "it": ("GOMM", "ANIMALI"), "es": ("GOMINI", "MALES"), "ru": ("МАРМЕ", "ЗВЕРЯТА")}[lang]
    def put(t, size, base, wide, track, seed, x=WW / 2):
        while font(fp, int(size)).getlength(t) + track * len(t) > wide: size *= .97
        return line(H, WW, t, font(fp, int(size)), x, base, track, (5.0, 12 * SS, .05), seed)
    size = lambda q: float(np.clip(np.ptp(np.where(q.max(1) > .5)[0]) / SS / 215, .25, 1)); fat = lambda q, k: np.clip((blur(E(q, int(round(k * size(q) ** 3))), 6 * SS * size(q)) - .47) * 7 + .5, 0, 1); ma, mb = put(cut[0], 300 * SS, 400 * SS, 960 * SS, 12 * SS, 3), put(cut[1], 300 * SS, 700 * SS, 1000 * SS, 12 * SS, 8); ma, mb = fat(ma, 5), fat(mb, 5)
    free = min((int(np.argmax(mb[:, q] > .5)) - (H - 1 - int(np.argmax(ma[::-1, q] > .5))) for q in range(0, WW, 8) if ma[:, q].max() > .5 and mb[:, q].max() > .5), default=40 * SS); ma = np.roll(ma, int(free - 30 * SS), 0); top = int(np.where(ma.max(1) > .5)[0].min()); m = np.maximum(ma, mb)
    ms = np.zeros_like(m)
    if l1: ms = fat(put(l1, 96 * SS, top - 34 * SS, 500 * SS, 12 * SS, 2), 0)
    m = np.maximum(m, ms); key = dirv(-.4, -.85, .55); d = cv2.distanceTransform((m > .5).astype(np.uint8), cv2.DIST_L2, 5)
    # une seule gomme, à deux couches comme les vraies : cerise en haut, orange en bas, rangée par rangée
    v = np.zeros((H, WW), F)
    for q in (ms, ma, mb):
        if q.max() > .5: ys = np.where(q.max(1) > .5)[0]; v = np.where(E(q, 12) > .05, np.clip((yy - ys[0]) / (ys[-1] - ys[0]), 0, 1), v)
    w = step(.40, .66, v + fbm(H, WW, 120 * SS, 4, 2) * .10); two = lambda a, b: mix(lin(a), lin(b), w); core = two(0xE0163C, 0xFF7A12); deep = two(0x6A0420, 0xA83204); glow = two(0xFF6A7C, 0xFFD060)
    h, _ = relief(m, 20 * SS); h = blur(h, 3.2 * SS) * 1.15 + fbm(H, WW, 60 * SS, 9, 3) * 2.2 * SS; n = normals(h, 1.0); dif = np.clip(n @ key, 0, 1); k = np.clip(d / (30 * SS), 0, 1)
    # la lumière entre par le haut et ressort en bas : c'est ce qui fait la gomme
    through = np.clip(n @ dirv(.35, .85, .35), 0, 1) ** 1.3; body = mix(deep, core, np.clip(.10 + .62 * k + dif * .25, 0, 1)); body = body * (.50 + .52 * dif)[..., None] + glow * (through * .55)[..., None]
    bub = np.zeros((H, WW), F); ys, xs = np.where(d > 14 * SS)
    for j in r.choice(len(xs), 260, replace=False): cv2.circle(bub, (int(xs[j]), int(ys[j])), max(2, int(r.uniform(1.0, 3.6) * SS)), 1, -1, cv2.LINE_AA)
    hb, _ = relief(bub, 3 * SS); nb = normals(blur(hb, .6 * SS), 1.0); body = body + glow * (bub * (np.clip(nb @ dirv(.3, .8, .4), 0, 1) * .45 - .10))[..., None] + (bub * np.clip(nb @ dirv(-.4, -.85, 1.2), 0, 1) ** 20 * .7)[..., None]
    win = np.clip(n @ dirv(-.35, -.9, .95), 0, 1); spec = win ** 60 * .55 * step(3 * SS, 9 * SS, d)
    # le sucre, en grains, sur le haut des lettres
    sug = np.zeros((H, WW), F); wt = (.16 + np.clip(-n[..., 1], 0, 1)) * (d > 2.5 * SS) * (.4 + .6 * (fbm(H, WW, 50 * SS, 22, 2) > -.1)); ys, xs = np.where(wt > .05); pr = wt[ys, xs]; idx = r.choice(len(xs), 5200, replace=False, p=pr / pr.sum())
    for j in idx: q = r.uniform(.9, 2.3) * SS; a = r.uniform(0, 3.14); cv2.fillPoly(sug, [np.array([[xs[j] + q * np.cos(a + t), ys[j] + q * np.sin(a + t)] for t in (0, 1.57, 3.14, 4.71)], np.int32)], 1, cv2.LINE_AA)
    ns = normals(blur(sug, .7 * SS) * 3 * SS, 1.0); grain = (.55 + .6 * np.clip(ns @ key, 0, 1)); sugar = mix(glow, lin(0xFFFFFF), .6) * grain[..., None]
    z, sd = side(m, 16 * SS, 0, .96, .0006 / SS); vis = (z > 0).astype(F); cs = mix(mix(deep, core, .30), deep * .40, np.clip(z * 1.3, 0, 1)) + glow * (np.exp(-((z - .75) / .22) ** 2) * .14)[..., None]; solid = np.maximum(m, vis)
    img = np.zeros((H, WW, 3), F); al = np.zeros((H, WW), F); cast = np.clip(blur(cv2.warpAffine(E(solid, 2), np.array([[1, 0, 14 * SS], [0, 1, 24 * SS]], F), (WW, H)), 11 * SS) * .50, 0, 1); img, al = over(img, al, lin(0x4A1426), cast); img, al = over(img, al, lin(0x3A0618), np.clip(E(solid, 4), 0, 1)); img, al = over(img, al, np.clip(cs, 0, 1), blur(vis, .7 * SS)); img, al = over(img, al, np.clip(body + spec[..., None], 0, 1), m); img, al = over(img, al, np.clip(sugar, 0, 1), sug * m * .92)
    g = glow * (through * m * .30)[..., None] + (spec * m * .35)[..., None] + (sug * m * (r.random((H, WW)) > .5) * .25)[..., None]; return img, al, g.astype(F)


# ------------------------------------------------------------------------------------------------- Cubidou : chaque lettre est une île du jeu, l'herbe qui déborde, la terre en blocs, la pierre dessous
CUBES = {"fr": "CUBIDOU", "en": "CUBIDOO", "it": "CUBIDÙ", "es": "CUBIDÚ", "ru": "КУБИДУ"}


def cubes(fonts, lang):
    t = CUBES[lang]; H, WW = 760 * SS, W * SS; fp = fonts / "SeymourOne.ttf"; yy, xx = np.mgrid[0:H, 0:WW].astype(F); r = np.random.default_rng(6); E = lambda q, k: np.clip(blur(cv2.dilate(q, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (2 * k * SS + 1, 2 * k * SS + 1))), .8 * SS), 0, 1); size = 360 * SS
    while font(fp, int(size)).getlength(t) + 4 * SS * len(t) > 1060 * SS: size *= .97
    m = line(H, WW, t, font(fp, int(size)), WW / 2, 380 * SS, 4 * SS, (3.0, 7 * SS, .03), 5); rows = np.where(m.max(1) > .5)[0]; c = cv2.resize(m[rows[0] - 4:rows[-1] + 4], (WW, int((np.ptp(rows) + 9) * 1.55)), interpolation=cv2.INTER_CUBIC); m = np.zeros((H, WW), F); m[150 * SS:150 * SS + len(c)] = np.clip(c, 0, 1); m = np.clip((blur(m, 3 * SS) - .48) * 6 + .5, 0, 1)
    solid = m > .5; idx = np.arange(H)[:, None]; last = np.maximum.accumulate(np.where(solid, 0, idx), 0); v = blur((idx - last).astype(F) * solid, 1.2 * SS) / SS; d = cv2.distanceTransform(solid.astype(np.uint8), cv2.DIST_L2, 5) / SS; key = dirv(-.45, -.8, .6); ang = xx / SS
    # les blocs : un joint creux tous les 44, comme dans la grille du jeu
    g = 44.0; top = np.where(solid.any(1))[0].min() / SS; gu, gv = (xx / SS + 7) / g, (yy / SS - top) / g; iu, iv = np.floor(gu).astype(int), np.floor(gv).astype(int); eu = np.minimum(gu % 1, 1 - gu % 1) * g; ev = np.minimum(gv % 1, 1 - gv % 1) * g; seam = np.minimum(eu, ev); tone = r.normal(0, 1, (64, 64)).astype(F)[iv % 64, iu % 64]
    soft = fbm(H, WW, 36 * SS, 2, 4); fine = fbm(H, WW, 8 * SS, 3, 3); drip = 34 + 9 * np.sin(ang * .21 + 1.5 * np.sin(ang * .047)) + 6 * np.sin(ang * .47 + 1) + 4 * soft; gr = step(1.2, -1.2, v - drip) * m; shade = step(20, -1, v - drip) * (1 - gr)
    blade = cv2.resize(r.standard_normal((H // 6, WW // (2 * SS))).astype(F), (WW, H), interpolation=cv2.INTER_CUBIC); grass = mix(mix(lin(0xB4F04A), lin(0x4FB224), np.clip(v / 34, 0, 1)), lin(0x2E8A1E), np.clip(soft * .6 + blade * .10, 0, .6)); earth = mix(lin(0xB8743A), lin(0x7C4420), np.clip(.45 + soft * .7 + tone * .16, 0, 1))
    pb = np.zeros((H, WW), F); ys, xs = np.where((v > 52) & (d > 10)); got = []
    for j in r.permutation(len(xs))[:40000]:
        x, y = int(xs[j]), int(ys[j])
        if all((x - a_) ** 2 + (y - b_) ** 2 > (40 * SS) ** 2 for a_, b_ in got): got.append((x, y)); cv2.ellipse(pb, (x, y), (int(r.uniform(4, 9) * SS), int(r.uniform(3, 6) * SS)), r.uniform(-30, 30), 0, 360, 1, -1, cv2.LINE_AA)
    hp, _ = relief(pb, 6 * SS); h, _ = relief(m, 15 * SS); h = blur(h, 2.4 * SS) - (1 - gr) * step(3.4, 0, seam) * 4.5 * SS + fine * .8 * SS + soft * 2 * SS + hp * 1.0 + blur(gr, 2.2 * SS) * 9 * SS + gr * blade * .35 * SS; n = normals(blur(h, .8 * SS), 1.1); dif = np.clip(n @ key, 0, 1)
    face = mix(mix(earth, lin(0xC9BFB2), pb), grass, gr) * (1 - .55 * shade)[..., None]; lit = face * (np.array([1.42, 1.34, 1.16], F) * dif[..., None] + np.array([.24, .25, .30], F)); rim = np.clip(n @ dirv(-.3, -.95, .25), 0, 1) ** 5 * gr; lit = lit + rim[..., None] * lin(0xE8FF9A) * .30
    # le dessous de l'île : deux rangs de pierres
    z, sd = side(m, 27 * SS, 0, .95, .0008 / SS); vis = (z > 0).astype(F); wob = np.floor(yy / SS / 18); su = (xx / SS + wob * 17 + 3 * np.sin(yy / SS * .2)) / 31; ss = np.minimum(np.minimum(su % 1, 1 - su % 1) * 31, np.minimum(yy / SS / 18 % 1, 1 - yy / SS / 18 % 1) * 18); st = r.normal(0, 1, (64, 64)).astype(F)[wob.astype(int) % 64, np.floor(su).astype(int) % 64]
    cs = mix(lin(0x9AA0AC), lin(0x626876), np.clip(.5 + st * .28 + soft * .3, 0, 1)) * np.clip(ss / 3.4, .25, 1)[..., None] * np.clip(1.02 - z * .75, .2, 1)[..., None] * (1 - .25 * np.clip(sd[..., 0], 0, 1))[..., None]; al_ = np.maximum(m, vis)
    img = np.zeros((H, WW, 3), F); al = np.zeros((H, WW), F); img, al = over(img, al, lin(0x0C2A38), np.clip(blur(cv2.warpAffine(E(al_, 2), np.array([[1, 0, 10 * SS], [0, 1, 22 * SS]], F), (WW, H)), 13 * SS) * .50, 0, 1)); img, al = over(img, al, lin(0x23150E), E(al_, 5)); img, al = over(img, al, np.clip(cs, 0, 1), blur(vis, .7 * SS)); img, al = over(img, al, np.clip(lit, 0, 1), m)
    # des fleurs au bord des lettres, comme dans la prairie
    ty, tx = np.where(solid & ~np.roll(solid, 1, 0)); ok = np.where(d[np.minimum(ty + 14 * SS, H - 1), tx] > 11)[0]; put = []
    for j in r.permutation(ok):
        x, y = int(tx[j]), int(ty[j])
        if len(put) > 12 or any(abs(x - q) < 52 * SS for q in put): continue
        put.append(x); k = r.uniform(.8, 1.15) * SS; y += 5 * SS; x2, y2 = x + r.uniform(-4, 4) * SS, y - 24 * k; s1 = np.zeros((H, WW), F); cv2.line(s1, (x, y), (int(x2), int(y2)), 1, int(3 * k), cv2.LINE_AA); pe, ce = np.zeros((H, WW), F), np.zeros((H, WW), F)
        for q in range(5): cv2.circle(pe, (int(x2 + 6.6 * k * np.cos(q * 1.257 - 1.57)), int(y2 + 6.6 * k * np.sin(q * 1.257 - 1.57))), int(5.0 * k), 1, -1, cv2.LINE_AA)
        cv2.circle(ce, (int(x2), int(y2)), int(3.8 * k), 1, -1, cv2.LINE_AA); img, al = over(img, al, lin(0x23150E), E(np.maximum(s1, pe), 2)); img, al = over(img, al, lin(0x3E9A1C), s1); img, al = over(img, al, lin(int(r.choice([0xFFFFFF, 0xFFA9CC, 0xFF6A5A]))), pe); img, al = over(img, al, lin(0xFFC02E), ce)
    return img, al, ((rim * m * .45)[..., None] * lin(0xF0FFB0)).astype(F)


# ------------------------------------------------------------------------------------------------- Turbo Bateau : la coque d'un hors-bord, laque rouge, filet blanc, chrome, et l'écume au ras de l'eau
BOAT = {"fr": ("TURBO", "BATEAU"), "en": ("TURBO", "BOAT"), "it": ("TURBO", "BARCA"), "es": ("TURBO", "LANCHA"), "ru": ("ТУРБО", "ЛОДКА")}


def boat(fonts, lang):
    l1, l2 = BOAT[lang]; H, WW = 980 * SS, W * SS; fp = fonts / "RussoOne.ttf"; yy, xx = np.mgrid[0:H, 0:WW].astype(F); r = np.random.default_rng(17); E = lambda q, k: np.clip(blur(cv2.dilate(q, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (2 * k * SS + 1, 2 * k * SS + 1))), .8 * SS), 0, 1)
    def put(t, size, base, wide):
        while font(fp, int(size)).getlength(t) + 2 * SS * len(t) > wide: size *= .97
        return line(H, WW, t, font(fp, int(size)), WW / 2, base, 2 * SS, None, 1)
    m1, m2 = put(l1, 300 * SS, 400 * SS, 800 * SS), put(l2, 330 * SS, 700 * SS, 900 * SS); free = min((int(np.argmax(m2[:, q] > .5)) - (H - 1 - int(np.argmax(m1[::-1, q] > .5))) for q in range(0, WW, 8) if m1[:, q].max() > .5 and m2[:, q].max() > .5), default=40 * SS); m1 = np.roll(m1, int(free - 34 * SS), 0)
    # penché par la vitesse, et la proue qui se lève
    cx, cy = WW / 2, 560 * SS; A = np.array([[1, -.26, .26 * cy], [-.085, 1, .085 * cx]], F); warp_ = lambda q: np.clip(cv2.warpAffine(q, A, (WW, H), flags=cv2.INTER_CUBIC), 0, 1); m1, m2 = warp_(m1), warp_(m2); m = np.maximum(m1, m2); key = dirv(-.4, -.85, .55)
    d = cv2.distanceTransform((m > .5).astype(np.uint8), cv2.DIST_L2, 5) / SS; rim = step(9.5, 8, d) * m; h, _ = relief(m, 7 * SS); hin = np.clip((d - 9) / 9, 0, 1); hin = np.sqrt(np.clip(1 - (1 - hin) ** 2, 0, 1)) * 7 * SS; h = blur(h * 1.0 + hin - step(1.2, 0, np.abs(d - 9)) * 3 * SS, .9 * SS); n = normals(h, 1.25); dif = np.clip(n @ key, 0, 1); spec = np.clip(n @ dirv(-.4, -.85, 1.5), 0, 1) ** 70
    v = np.zeros((H, WW), F); skew = yy + .085 * (xx - cx)
    for q in (m1, m2): on = q > .5; lo, hi = np.percentile(skew[on], 1), np.percentile(skew[on], 99); v = np.where(E(q, 10) > .05, np.clip((skew - lo) / (hi - lo), 0, 1), v)
    # la laque : rouge profond, un filet blanc, l'horizon qui se reflète dessus
    lac = mix(lin(0xFF5A1E), lin(0xC20A18), step(.05, .55, v)); lac = mix(lac, lin(0x5E0414), step(.60, 1.0, v)); hz = v + .035 * np.sin(xx / SS * .013) + n[..., 1] * .10; lac = lac + (step(.20, .44, hz) * step(.465, .455, hz) * .42)[..., None] * lin(0xFFE2C8); st = step(.655, .665, v) * step(.785, .775, v); lac = mix(lac, lin(0xF8F4EC) * (1 - .25 * v)[..., None], st * .97); st2 = step(.815, .825, v) * step(.865, .855, v); lac = mix(lac, lin(0xF8F4EC) * .8, st2 * .97)
    face = mix(lac * (.60 + .62 * dif)[..., None], chrome_env(n[..., 1], n[..., 0]) * (.62 + .55 * dif)[..., None], rim) + spec[..., None] * .8
    z, sd = side(m, 24 * SS, 0, .95, .0008 / SS); vis = (z > 0).astype(F); cs = mix(lin(0x7E0C18), lin(0x16040C), np.clip(z * 1.25, 0, 1)) + (np.exp(-((z - .5) / .07) ** 2) * .28)[..., None]; solid = np.maximum(m, vis)
    img = np.zeros((H, WW, 3), F); al = np.zeros((H, WW), F)
    # la gerbe, derrière puis devant : l'eau déchirée par la coque, plus haute vers l'arrière
    bot = np.where(m2.max(1) > .5)[0].max() / SS; base = bot + 6 - .085 * (xx / SS - 600); tear = fbm(H, WW, 60 * SS, 4, 5) + .55 * np.abs(fbm(H, WW, 150 * SS, 9, 4)); u = xx / WW
    def wave(amp, off, seed, lean):
        q = cv2.remap(tear if seed == 0 else np.roll(tear[:, ::-1], 230 * SS, 1).copy(), (xx + (yy - base * SS) * lean).astype(F), (yy * .8 + seed * 300 * SS).astype(F), cv2.INTER_LINEAR, borderMode=cv2.BORDER_WRAP); up = base - yy / SS + off; lim = amp * (1.25 - .9 * u) * (.35 + .65 * np.clip(.5 + q * 1.1, 0, 1)); ends = step(.02, .13, u + q * .05) * step(.985, .88, u + q * .05); return np.clip((lim * ends - up) / 5 + .5, 0, 1) * np.clip((up + 44 * ends + q * 16) / 5 + .5, 0, 1) * (ends > .02), q, up
    def paint(img, al, amp, off, seed, lean):
        w, q, up = wave(amp, off, seed, lean); bubble = fbm(H, WW, 9 * SS, 31 + seed, 3); hw = blur(q * 15 * SS + bubble * 1.6 * SS + np.minimum(cv2.distanceTransform((w > .5).astype(np.uint8), cv2.DIST_L2, 5), 14 * SS), 1.6 * SS); nw = normals(hw, 1.0); foam = np.clip(.24 + up / 75 + q * 1.5 + bubble * .35, 0, 1); col = mix(mix(lin(0x0C6C9C), lin(0x2FC2DC), np.clip(.5 + q, 0, 1)), lin(0xF6FDFF), step(.22, .74, foam)); lw = np.clip(.18 + 1.0 * np.clip(nw @ key, 0, 1), 0, 1); col = col * mix(lin(0x9FD6EE), lin(0xFFFFFF), lw) * (.80 + .28 * lw)[..., None] + (np.clip(nw @ dirv(-.4, -.85, 1.4), 0, 1) ** 26 * .5)[..., None]; img, al = over(img, al, lin(0x0A3A58), np.clip(blur(E(w, 2), 3 * SS) * .7, 0, 1)); return *over(img, al, np.clip(col, 0, 1), w), w
    img, al, w0 = paint(img, al, 210, 0, 1, .9)
    img, al = over(img, al, lin(0x05101E), np.clip(blur(E(solid, 4), 11 * SS) * .75, 0, 1)); img, al = over(img, al, lin(0x0C0A18), E(solid, 6)); img, al = over(img, al, np.clip(cs, 0, 1), blur(vis, .7 * SS)); img, al = over(img, al, np.clip(face, 0, 1), m); img, al, w1 = paint(img, al, 40, -12, 0, .7)
    dr = np.zeros((H, WW), F)
    for k in range(190):
        x = 1200 * r.beta(1.1, 2.0); up = min(r.gamma(2.0, 50), 330) * (1.15 - x / 1200); y = bot + 6 - .085 * (x - 600) - up; q = r.uniform(1.2, 5.5) * np.exp(-up / 420)
        if 14 < x < 1186 and y > 12: cv2.ellipse(dr, (int(x * SS), int(y * SS)), (max(1, int(q * 1.7 * SS)), max(1, int(q * SS))), 28, 0, 360, 1, -1, cv2.LINE_AA)
    hd, _ = relief(dr, 5 * SS); nd = normals(blur(hd, .7 * SS), 1.3); dc = mix(lin(0x5CCBE6), lin(0xFFFFFF), np.clip(nd @ key, 0, 1)) + (np.clip(nd @ dirv(-.4, -.85, 1.4), 0, 1) ** 20)[..., None] * .4; img, al = over(img, al, lin(0x0A3A58), E(dr, 1) * .5); img, al = over(img, al, np.clip(dc, 0, 1), dr)
    return img, al, ((spec * m * .8 + rim * dif ** 6 * .35)[..., None] * lin(0xFFEBD8) + (w1 * .08)[..., None] * lin(0xBFF4FF)).astype(F)


# ------------------------------------------------------------------------------------------------- Le village aux cerbères : la pierre noire d'une forge, et la braise qui couve dans ses fentes
VILLAGE = {"fr": ("LE VILLAGE AUX", "CERBÈRES"), "en": ("CERBERUS", "VILLAGE"), "it": ("IL VILLAGGIO DEI", "CERBERI"), "es": ("LA ALDEA DE LOS", "CERBEROS"), "ru": ("ДЕРЕВНЯ", "ЦЕРБЕРОВ")}


def embers(fonts, lang):
    l1, l2 = VILLAGE[lang]; flip = lang == "en"; H, WW = 820 * SS, W * SS; yy, xx = np.mgrid[0:H, 0:WW].astype(F); ru = lang == "ru"; f = (lambda s: font(fonts / "CormorantGaramond[wght].ttf", s, 700)) if ru else (lambda s: font(fonts / "Cinzel[wght].ttf", s, 900)); E = lambda q, k: np.clip(blur(cv2.dilate(q, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (2 * k * SS + 1, 2 * k * SS + 1))), .8 * SS), 0, 1)
    def put(t, size, base, wide, track):
        while True:
            g = f(int(size))
            if g.getlength(t) + track * len(t) <= wide: return line(H, WW, t, g, WW / 2, base, track, None, 1)
            size *= .96
    big = l1 if flip else l2; small = l2 if flip else l1; mb = put(big, 330 * SS, 520 * SS, 1060 * SS, 12 * SS); rows = np.where(mb.max(1) > .5)[0]; c = cv2.resize(mb[rows[0] - 4:rows[-1] + 4], (WW, int((np.ptp(rows) + 9) * 1.22)), interpolation=cv2.INTER_CUBIC); mb = np.zeros((H, WW), F); mb[280 * SS:280 * SS + len(c)] = np.clip(c, 0, 1); bot = (280 * SS + len(c)) / SS; ms = put(small, 120 * SS, (bot + 150 if flip else 228 if ru else 250) * SS, 800 * SS, 12 * SS)
    mb, ms = E(mb, 5 if ru else 2), E(ms, 2); wob = lambda q, k: np.clip((cv2.remap(q, xx + fbm(H, WW, 30 * SS, 3, 4) * k * SS, yy + fbm(H, WW, 30 * SS, 4, 4) * k * SS, cv2.INTER_LINEAR) - .5) * 3 + .5, 0, 1); mb = wob(mb, 4); key = dirv(-.4, -.8, .6); v = np.clip((yy / SS - 280) / (bot - 280), 0, 1)
    d = cv2.distanceTransform((mb > .5).astype(np.uint8), cv2.DIST_L2, 5) / SS
    # les plaques : des cassures où l'on voit le feu, plus larges vers le bas
    r = np.random.default_rng(23); pts = np.ones((H, WW), np.uint8); q = 420; pts[r.integers(0, H, q), r.integers(0, WW, q)] = 0; wx, wy = (xx + fbm(H, WW, 44 * SS, 11, 4) * 20 * SS).astype(F), (yy + fbm(H, WW, 44 * SS, 12, 4) * 20 * SS).astype(F); lb = cv2.distanceTransformWithLabels(pts, cv2.DIST_L2, 5, labelType=cv2.DIST_LABEL_PIXEL)[1]; lb = cv2.remap(lb.astype(F), wx, wy, cv2.INTER_NEAREST, borderMode=cv2.BORDER_REFLECT).astype(int)
    edge = np.zeros((H, WW), np.uint8); edge[:-1] |= lb[1:] != lb[:-1]; edge[:, :-1] |= lb[:, 1:] != lb[:, :-1]; gap = cv2.distanceTransform(1 - edge, cv2.DIST_L2, 5) / SS; wide = (.15 + 2.1 * step(.05, 1.0, v + .5 * fbm(H, WW, 150 * SS, 14, 2))); crack = step(wide + 1.3, wide - .5, gap); tone = r.normal(0, 1, lb.max() + 1).astype(F)[lb]; lev = r.uniform(0, 1, lb.max() + 1).astype(F)[lb]
    h, _ = relief(mb, 12 * SS, "chamfer"); h = blur(h, 1.2 * SS) + np.minimum(gap, 7) * .85 * SS + lev * 3 * SS + fbm(H, WW, 16 * SS, 6, 4) * 2.4 * SS + fbm(H, WW, 90 * SS, 7, 3) * 3 * SS; n = normals(h, 1.3); dif = np.clip(n @ key, 0, 1); spec = np.clip(n @ dirv(-.4, -.8, 1.4), 0, 1) ** 22; ao = np.clip(.55 + gap / 9, 0, 1)
    rock = mix(lin(0x5E5864), lin(0x2A252E), np.clip(.5 + tone * .25 + fbm(H, WW, 50 * SS, 8, 3) * .5, 0, 1)); rock = rock * (np.array([1.30, 1.22, 1.20], F) * dif[..., None] + np.array([.12, .11, .16], F)) * ao[..., None] + spec[..., None] * np.array([.9, .92, 1.], F) * .16
    near = np.exp(-gap / (5 + 7 * v)) * step(-.15, .8, v); under = np.clip(n @ dirv(0, .9, .25), 0, 1); rock = rock + lin(0xFF5A14) * (near * .20 + under * v ** 2 * .30)[..., None]
    heat = np.clip(1.15 - gap / np.maximum(wide, .6) * .75 + .35 * fbm(H, WW, 26 * SS, 19, 3), 0, 1); lava = mix(mix(lin(0x9C1404), lin(0xFF6A10), step(.15, .6, heat)), lin(0xFFE27A), step(.62, 1.0, heat)); face = mix(rock, lava, crack)
    # la petite ligne : du fer forgé, chaud sur ses arêtes
    hs, ds = relief(ms, 7 * SS, "chamfer"); ns = normals(blur(hs, .8 * SS) + fbm(H, WW, 14 * SS, 30, 3) * .5 * SS, 1.3); iron = gold_env(ns[..., 1], ns[..., 0]) * (.5 + .75 * np.clip(ns @ key, 0, 1))[..., None] + (np.clip(ns @ dirv(-.4, -.8, 1.5), 0, 1) ** 50 * .7)[..., None]
    zb, _ = side(mb, 26 * SS, 0, .95, .0008 / SS); zs, _ = side(ms, 11 * SS, 0, .95, .0006 / SS); vb, vs = (zb > 0).astype(F), (zs > 0).astype(F); cb = mix(lin(0x3A2A2C), lin(0x0C0709), np.clip(zb * 1.2, 0, 1)) * (.8 + .5 * np.clip(n[..., 0] + .5, 0, 1))[..., None] + lin(0xFF4A0C) * (np.clip(zb, 0, 1) ** 3 * .16 + crack * (1 - np.clip(zb, 0, 1)) * .30)[..., None]; cs = mix(lin(0x5A2E0C), lin(0x150904), np.clip(zs * 1.2, 0, 1))
    img = np.zeros((H, WW, 3), F); al = np.zeros((H, WW), F); all_ = np.maximum(np.maximum(mb, vb), np.maximum(ms, vs)); img, al = over(img, al, lin(0x0A0506), np.clip(blur(E(all_, 9), 13 * SS) * .80, 0, 1)); img, al = over(img, al, lin(0x0D0708), E(all_, 5)); img, al = over(img, al, np.clip(cb, 0, 1), blur(vb, .7 * SS)); img, al = over(img, al, np.clip(face, 0, 1), mb); img, al = over(img, al, cs, blur(vs, .7 * SS)); img, al = over(img, al, np.clip(iron, 0, 1), ms)
    # la lueur : les fentes, la chaleur qui monte, quelques étincelles
    fire = (crack * heat * mb)[..., None] * lava; g = fire * .55 + blur(fire, 6 * SS) * .75 + blur(fire, 20 * SS) * .45; sp = np.zeros((H, WW, 3), F)
    for k in range(70): x, y = r.uniform(80, 1120), 280 + (bot - 250) * r.beta(1.3, 1.3); q = r.uniform(1.0, 2.8); cv2.line(sp, (int(x * SS), int(y * SS)), (int((x + r.normal(2, 3)) * SS), int((y - r.uniform(3, 12)) * SS)), tuple(float(c) for c in lin(0xFFB04A)), max(1, int(q * SS)), cv2.LINE_AA)
    return img, al, (g + sp + blur(sp, 5 * SS) * 1.1).astype(F)


# ------------------------------------------------------------------------------------------------- Le trou gourmand : la ville vue d'en haut, chaque lettre est un immeuble, et le O est le trou
HOLE = {"fr": ("LE TR@U", "GOURMAND"), "en": ("THE HUNGRY", "H@LE"), "it": ("IL BUC@", "GOLOSO"), "es": ("EL AGUJER@", "TRAGÓN"), "ru": ("ЯМКА", "@БЖОРКА")}


def hole(fonts, lang):
    L = HOLE[lang]; H, WW = 900 * SS, W * SS; fp = fonts / "SeymourOne.ttf"; yy, xx = np.mgrid[0:H, 0:WW].astype(F); r = np.random.default_rng(19); E = lambda q, k: np.clip(blur(cv2.dilate(q, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (2 * k * SS + 1, 2 * k * SS + 1))), .8 * SS), 0, 1)
    def lay(t, size, base, wide):
        t = t.replace("@", "O")
        while font(fp, int(size)).getlength(t) + 8 * SS * len(t) > wide: size *= .97
        g = font(fp, int(size)); x = WW / 2 - (g.getlength(t) + 8 * SS * (len(t) - 1)) / 2; out = []
        for c in t: w = g.getlength(c); out.append((c, x, base, g, w)); x += w + 8 * SS
        return out
    a, b = lay(L[0], 290 * SS, 360 * SS, 1020 * SS), lay(L[1], 290 * SS, 680 * SS, 1020 * SS); k = 0 if "@" in L[0] else 1; row = (a, b)[k]; i = L[k].index("@"); _, x, base, g, w = row[i]; bb = g.getbbox("O", anchor="ls"); cap = bb[3] - bb[1]
    if k == 0: gap = b[0][2] - b[0][3].getbbox("H", anchor="ls")[3] + b[0][3].getbbox("H", anchor="ls")[1] - a[0][2]; b = [(c, q, y - gap + 62 * SS, g_, w_) for c, q, y, g_, w_ in b]
    else: gap = b[0][2] + b[0][3].getbbox("H", anchor="ls")[1] - a[0][2]; b = [(c, q, y - gap + 62 * SS, g_, w_) for c, q, y, g_, w_ in b]
    row = (a, b)[k]; _, x, base, g, w = row[i]; hx, hy, R = x + w / 2, base - cap / 2, cap * .68
    # les immeubles penchent vers le trou, d'autant plus qu'ils en sont près
    m = np.zeros((H, WW), F); who = np.zeros((H, WW), np.int32); n_ = 0
    for q, l in enumerate((a, b)):
        for j, (c, x, base, g, w) in enumerate(l):
            if c == " " or (q == k and j == i): continue
            im = Image.new("L", (WW, H), 0); ImageDraw.Draw(im).text((x, base), c, font=g, fill=255, anchor="ls"); px, py = x + w / 2, base - cap / 2; dx, dy = hx - px, hy - py; dist = np.hypot(dx, dy); pull = np.exp(-(dist / (190 * SS)) ** 2); M = cv2.getRotationMatrix2D((px, py), float(np.sign(-dx) * (q == k) * 15 * pull + r.uniform(-1.5, 1.5)), 1 - .05 * pull); M[0, 2] += dx * .05 * pull; M[1, 2] += dy * .05 * pull + 10 * SS * pull; z = cv2.warpAffine(np.array(im), M, (WW, H), flags=cv2.INTER_CUBIC).astype(F) / 255; n_ += 1; who[z > .3] = n_; m = np.maximum(m, z)
    rr = np.hypot(xx - hx, (yy - hy) * 1.04); m = m * (rr > R + 2 * SS); d = cv2.distanceTransform((m > .5).astype(np.uint8), cv2.DIST_L2, 5) / SS; key = dirv(-.45, -.8, .6); who2 = cv2.dilate(who.astype(np.uint8), np.ones((5, 5))).astype(int)
    roofs = np.stack([lin(v) for v in (0xF2E6D0, 0xEAD9C0, 0xF6EBDD, 0xE7DDD0)]); walls = np.stack([lin(v) for v in (0xC8553D, 0x2F7F8C, 0xD98A2B, 0x6A5AA0, 0x3F8A5A)]); pick = r.permutation(n_ + 1)
    # le toit : un parapet, du gravier clair, des trappes et des bouches d'air
    par = step(7.5, 6.2, d) * m; h = blur(step(0, 2.4, d) * 3 * SS + par * 7 * SS, .8 * SS); un = np.zeros((H, WW), F); ys, xs = np.where(d > 19); got = []
    for j in r.permutation(len(xs))[:30000]:
        x, y = int(xs[j]), int(ys[j])
        if len(got) < 26 and all((x - p_) ** 2 + (y - q_) ** 2 > (78 * SS) ** 2 for p_, q_ in got):
            got.append((x, y)); u = int(r.uniform(6, 9) * SS); cv2.rectangle(un, (x - u, y - u), (x + u, y + u), 1, -1)
    hu, _ = relief(un, 2.2 * SS); slat = un * (np.sin(yy / SS * 1.9) > 0); h = h + blur(hu * 2.6 - slat * 1.2 * SS, .6 * SS) + fbm(H, WW, 5 * SS, 3, 2) * .16 * SS; n = normals(h, 1.15); dif = np.clip(n @ key, 0, 1); roof = roofs[pick[who2] % 4]; roof = roof * (1 + .10 * fbm(H, WW, 60 * SS, 5, 3))[..., None]; roof = mix(roof, walls[pick[who2] % 5], (1 - par) * .30); roof = mix(roof, lin(0xFFFFFF), par * .62); roof = mix(roof, lin(0xB9C4CE), un); cast = np.clip(np.roll(np.roll(par, 7 * SS, 0), 5 * SS, 1) * (1 - par) + np.roll(np.roll(un, 6 * SS, 0), 4 * SS, 1) * (1 - un), 0, 1) * m; roof = roof * (1 - .34 * blur(cast, 1.2 * SS))[..., None]
    top = roof * (np.array([1.42, 1.34, 1.18], F) * dif[..., None] + np.array([.22, .23, .28], F))
    # la façade : des étages de fenêtres, certaines allumées
    z, sd = side(m, 46 * SS, 0, .95, .0012 / SS); vis = (z > 0).astype(F); kz = np.clip(z, 0, 1) * 46 * SS; sz = 1 - .0012 / SS * kz; own = cv2.remap(who2.astype(F), ((xx - (1 - sz) * WW / 2) / sz).astype(F), ((yy - (1 - sz) * H * .5 - .95 * kz) / sz).astype(F), cv2.INTER_NEAREST).astype(int); fl = np.clip(z, 0, 1) * 46 / 11.5; cu = xx / SS / 13.5; wx, wy = cu % 1, fl % 1; win = step(.20, .26, wx) * step(.80, .74, wx) * step(.24, .32, wy) * step(.86, .78, wy) * (fl > .25); lit = (r.random((64, 128)) < .42)[np.floor(fl).astype(int) % 64, np.floor(cu).astype(int) % 128]
    wall = walls[pick[own] % 5] * (1.05 - .55 * np.clip(z, 0, 1))[..., None] * (.72 + .28 * np.clip(-sd[..., 0] * 1.4 + .6, 0, 1))[..., None]; fac = mix(wall, np.where(lit[..., None], lin(0xFFD873), lin(0x1C2C40)), win)
    # le trou : le bitume craquelé au bord, les parois qui plongent, le noir, et une lueur violette
    ang = np.arctan2(yy - hy, xx - hx); wob = fbm(H, WW, 50 * SS, 8, 3) * 7 * SS; rim = np.clip((R + 12 * SS + wob - rr) / SS, 0, 1); pit = np.clip((R - rr) / SS, 0, 1); u = np.clip(rr / R, 0, 1); rx = np.hypot(xx - hx, (yy - hy - R * .13) * 1.04) / (R * .93); wallk = np.clip((rx - 1) / .22, 0, 1); hr = blur(rim * 5 * SS + fbm(H, WW, 12 * SS, 9, 3) * 1.6 * SS, 1 * SS); nr = normals(hr, 1.2); road = lin(0x5A5F6C) * (.35 + .95 * np.clip(nr @ key, 0, 1))[..., None] * (1 - .35 * (np.abs(np.sin(ang * 11 + wob * .02)) < .06))[..., None]; swirl = .5 + .5 * np.sin(ang * 3 + 9 * u - 1); deep = mix(lin(0x120820), lin(0x3A1766), np.clip(u ** 2.2 * .75 * (.6 + .4 * swirl), 0, 1)); deep = mix(deep, lin(0x8A5A3A) * (.55 + .5 * np.clip(-np.sin(ang), -1, 1) * .6 + .25 * np.sin(rx * 60) * .3)[..., None], wallk * (yy < hy + R * .2))
    edge_ = np.exp(-((rr - R) / (2.4 * SS)) ** 2); deep = deep * np.clip(.25 + .75 * u, 0, 1)[..., None]
    solid = np.maximum(m, vis); all_ = np.maximum(solid, rim); img = np.zeros((H, WW, 3), F); al = np.zeros((H, WW), F); img, al = over(img, al, lin(0x0A0E18), np.clip(blur(cv2.warpAffine(E(all_, 3), np.array([[1, 0, 16 * SS], [0, 1, 16 * SS]], F), (WW, H)), 11 * SS) * .62, 0, 1)); img, al = over(img, al, lin(0x141824), E(all_, 5)); img, al = over(img, al, np.clip(road, 0, 1), rim); img, al = over(img, al, np.clip(deep, 0, 1), pit)
    img, al = over(img, al, np.clip(fac, 0, 1), blur(vis, .7 * SS) * (1 - pit * (rr < R * .97))); img, al = over(img, al, np.clip(top, 0, 1), m); img = img + (edge_ * .55 * al)[..., None] * lin(0xB77CFF)
    # des miettes qui tombent dedans
    cr = np.zeros((H, WW), F); cc = np.zeros((H, WW, 3), F)
    for j in range(26):
        t = r.uniform(0, 2 * np.pi); q = R * r.uniform(.30, 1.10); u_ = (2.0 + 7 * (q / R) * r.uniform(.5, 1)) * SS; x, y = hx + q * np.cos(t), hy + q * np.sin(t); th = r.uniform(0, 1.57); P = np.array([[x + u_ * np.cos(th + v) , y + u_ * np.sin(th + v)] for v in (0, 1.57, 3.14, 4.71)], np.int32); cv2.fillPoly(cr, [P], 1, cv2.LINE_AA); cv2.fillPoly(cc, [P], tuple(float(v) for v in (walls[j % 5] if j % 2 else roofs[j % 4]) * (.25 + .75 * q / R)))
    img, al = over(img, al, cc, cr); g_ = (win * lit * vis * (1 - m))[..., None] * lin(0xFFC850) * .8; return img, al, (g_ + blur(g_, 5 * SS) * .9 + (edge_ + blur(edge_, 9 * SS) * .8)[..., None] * lin(0x9A4CFF) * .75).astype(F)


# ------------------------------------------------------------------------------------------------- Roulacolle : une colle épaisse comme du miel, et tout ce qu'elle a ramassé en roulant
BALL = {"fr": ("ROULA", "COLLE"), "en": ("ROLLY", "STICKY"), "it": ("ROTOLA", "COLLA"), "es": ("RUEDA", "PEGA"), "ru": ("КАТИ", "ЛИПНИ")}


def sticky(fonts, lang):
    l1, l2 = BALL[lang]; H, WW = 900 * SS, W * SS; fp = fonts / "SeymourOne.ttf"; yy, xx = np.mgrid[0:H, 0:WW].astype(F); r = np.random.default_rng(41); E = lambda q, k: np.clip(blur(cv2.dilate(q, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (2 * k * SS + 1, 2 * k * SS + 1))), .8 * SS), 0, 1)
    def put(t, size, base, wide, seed):
        while font(fp, int(size)).getlength(t) + 4 * SS * len(t) > wide: size *= .97
        return line(H, WW, t, font(fp, int(size)), WW / 2, base, 4 * SS, (5, 10 * SS, .04), seed)
    m1, m2 = put(l1, 320 * SS, 360 * SS, 960 * SS, 4), put(l2, 320 * SS, 680 * SS, 960 * SS, 7); free = min((int(np.argmax(m2[:, q] > .5)) - (H - 1 - int(np.argmax(m1[::-1, q] > .5))) for q in range(0, WW, 8) if m1[:, q].max() > .5 and m2[:, q].max() > .5), default=40 * SS); m1 = np.roll(m1, int(free - 34 * SS), 0); m0 = np.maximum(m1, m2); key = dirv(-.42, -.82, .55)
    # la colle : elle arrondit tout, et elle coule
    g = np.clip((blur(E(m0, 3), 6 * SS) - .46) * 6 + .5, 0, 1); ys, xs = np.where((g > .5) & (np.roll(g, -1, 0) <= .5)); drip = np.zeros((H, WW), F); got = []
    for j in r.permutation(len(xs)):
        x, y = int(xs[j]), int(ys[j])
        if len(got) > 20 or any(abs(x - a) < 26 * SS and abs(y - b) < 120 * SS for a, b in got) or g[max(0, y - 20 * SS), x] < .5: continue
        got.append((x, y)); ln = r.gamma(2.2, 13) + 10; w = r.uniform(5, 9)
        for t in np.linspace(0, 1, 60): cv2.circle(drip, (x, int(y + (t * ln - 8) * SS)), int(w * SS * (1.5 - 1.5 * t if t < .4 else .9 if t < .72 else .9 + .5 * np.sin((t - .72) / .28 * np.pi))), 1, -1, cv2.LINE_AA)
    g = np.clip((blur(np.maximum(g, drip), 4 * SS) - .46) * 6 + .5, 0, 1); d = cv2.distanceTransform((g > .5).astype(np.uint8), cv2.DIST_L2, 5)
    hg, _ = relief(g, 22 * SS); hg = blur(hg, 4 * SS) * 1.1 + fbm(H, WW, 80 * SS, 6, 2) * 5 * SS
    # les objets : une teinte, un relief et un masque chacun, tournés au hasard
    ob, oh, oc, oe = np.zeros((H, WW), F), np.zeros((H, WW), F), np.zeros((H, WW, 3), F), np.zeros((H, WW), F); ys, xs = np.where(d > 7 * SS); got = []; kinds = ["button", "coin", "die", "pencil", "candy", "brick", "star", "marble", "button", "brick", "candy", "screw"]; tint = [0xE0342E, 0x2E7BD6, 0xF2B01E, 0x36A852, 0x8A4FC8, 0xF06A2A, 0x22A7B0, 0xE85A9A]; order = 0
    for j in r.permutation(len(xs))[:60000]:
        x, y = int(xs[j]), int(ys[j])
        if len(got) > 84 or not all((x - a) ** 2 + (y - b) ** 2 > ((ra + 17) * SS) ** 2 for a, b, ra in got): continue
        k = kinds[order % len(kinds)]; order += 1; R = r.uniform(17, 23) * SS; got.append((x, y, R / SS * (1.15 if k in ("pencil", "screw") else .92))); S = int(R * 2.2); q = np.mgrid[-S:S + 1, -S:S + 1].astype(F); th = r.uniform(0, 2 * np.pi) if k not in ("die", "brick") else r.uniform(-.7, .7); u, v = (q[1] * np.cos(th) + q[0] * np.sin(th)) / R, (-q[1] * np.sin(th) + q[0] * np.cos(th)) / R; rr = np.hypot(u, v); aa = 1.2 / R * SS; c = lin(tint[int(r.integers(len(tint)))]); col = np.broadcast_to(c, (*u.shape, 3)).copy(); disc = lambda dd: np.clip(-dd / aa + .5, 0, 1)
        if k == "button": mk = disc(rr - .95); ho = np.maximum.reduce([disc(np.hypot(u - a, v - b) - .13) for a in (-.24, .24) for b in (-.24, .24)]); he = np.where(rr > .68, .34, .20) * 1.0 - ho * .2; col = col * (1 - .8 * ho)[..., None]
        elif k == "coin": mk = disc(rr - .92); st = np.cos(5 * np.arctan2(v, u)) * .12 + .42; he = np.where(rr > .78, .26, .16) + .10 * disc(rr - st); col[:] = lin(0xF2B83A)
        elif k == "die": bx = np.maximum(np.abs(u), np.abs(v)); mk = disc(np.maximum(bx, rr * .80) - .78); he = .55 * np.clip((.80 - bx) / .2, 0, 1) ** .5; do = np.maximum.reduce([disc(np.hypot(u - a, v - b) - .13) for a, b in ((-.4, -.4), (.4, .4), (0, 0), (-.4, .4), (.4, -.4))]); col = mix(np.broadcast_to(lin(0xFAF6EC), col.shape), lin(0x26222A), do); he = he - do * .08
        elif k == "pencil": mk = disc(np.maximum(np.abs(v) - .24 * np.clip((1.55 - u) / .45, 0, 1), np.abs(u) - 1.5)); he = .30 * np.clip(1 - (v / .26) ** 2, 0, 1) ** .5; col = np.where((u > 1.1)[..., None], lin(0xF0CFA0), col); col = np.where((u > 1.38)[..., None], c * .6, col); col = np.where((u < -1.2)[..., None], lin(0xE98A9A), np.where((u < -1.02)[..., None], lin(0xB8BEC4), col))
        elif k == "candy": mk = disc(rr - .86); he = .50 * np.clip(1 - rr ** 2, 0, 1) ** .5; col = mix(np.broadcast_to(lin(0xFFF8F0), col.shape), c, step(-.15, .15, np.sin(np.arctan2(v, u) * 5 + rr * 5)))
        elif k == "brick": mk = disc(np.maximum(np.abs(u) - 1.05, np.abs(v) - .58)); he = .34 + .16 * np.maximum(disc(np.hypot(u - .5, v) - .32), disc(np.hypot(u + .5, v) - .32))
        elif k == "star": a = np.arctan2(v, u); lim = .52 + .40 * (np.abs(((a / (2 * np.pi / 5)) % 1) - .5) * 2) ** 1.4; mk = disc((rr - lim) * .8); he = .46 * np.clip((lim - rr) / lim, 0, 1) ** .7; col[:] = lin(0xFFC928)
        elif k == "marble": mk = disc(rr - .80); he = .78 * np.clip(.64 - rr ** 2, 0, 1) ** .5; col = mix(col * .8 + .1, lin(0xFFFFFF), step(.10, .0, np.abs(v + .25 * np.sin(u * 4)) - .08) * .8)
        else: hd = np.hypot(u - .9, v); mk = np.maximum(disc(np.maximum(np.abs(v) - .15 - .035 * np.sin(u * 26), np.abs(u) - 1.0)), disc(hd - .40)); he = np.where(hd < .40, .34 - .14 * disc(np.abs(v) - .07), .20 * np.clip(1 - (v / .2) ** 2, 0, 1) ** .5); col[:] = lin(0xC4CAD2)
        y0, x0 = y - S, x - S
        if y0 < 0 or x0 < 0 or y0 + 2 * S + 1 > H or x0 + 2 * S + 1 > WW: continue
        sl = np.s_[y0:y0 + 2 * S + 1, x0:x0 + 2 * S + 1]; oc[sl] = mix(oc[sl], col, mk); oh[sl] = oh[sl] * (1 - mk) + mk * (he * R + 5 * SS); ob[sl] = np.maximum(ob[sl], mk); oe[sl] = np.where(mk > .5, r.uniform(-.06, .30), oe[sl])
    # chacun s'enfonce un peu : la colle remonte sur ses bords
    out = cv2.distanceTransform((ob < .5).astype(np.uint8), cv2.DIST_L2, 5); ins = cv2.distanceTransform((ob > .5).astype(np.uint8), cv2.DIST_L2, 5); lip = np.exp(-out / (6 * SS)) * (1 - ob); hg = hg + lip * 6 * SS; n = normals(blur(hg, .8 * SS), 1.15); dif = np.clip(n @ key, 0, 1); k = np.clip(d / (26 * SS), 0, 1); thr = np.clip(n @ dirv(.35, .85, .4), 0, 1) ** 1.4
    gl = mix(lin(0xFFB52E), lin(0xC25A06), np.clip(k * .9 + .1 - lip * .3, 0, 1)) * (.48 + .62 * dif)[..., None] + lin(0xFFD45A) * (thr * .55)[..., None]; cast = blur(np.roll(np.roll(ob, 7 * SS, 0), 4 * SS, 1), 3 * SS) * (1 - ob); gl = gl * (1 - .48 * cast)[..., None]; sp = np.clip(n @ dirv(-.42, -.82, 1.25), 0, 1) ** 60; sp2 = np.clip(n @ dirv(.25, -.6, 1.3), 0, 1) ** 90; gl = gl + (sp * .95 + sp2 * .35)[..., None]
    no = normals(blur(oh, .7 * SS), 1.15); do = np.clip(no @ key, 0, 1); so = np.clip(no @ dirv(-.42, -.82, 1.35), 0, 1) ** 36; wet = step(7 * SS, 0, ins); ol = oc * (np.array([1.34, 1.28, 1.14], F) * do[..., None] + np.array([.24, .24, .28], F)) + (so * .50)[..., None]; ol = mix(ol, gl * .55 + ol * .45, wet * .55)
    z, sd = side(g, 20 * SS, 0, .95, .0006 / SS); vis = (z > 0).astype(F); cs = mix(lin(0xB85406), lin(0x4A1C04), np.clip(z * 1.2, 0, 1)) + (np.exp(-((z - .6) / .16) ** 2) * .16)[..., None] * lin(0xFFC04A); al_ = np.maximum(np.maximum(g, vis), ob)
    img = np.zeros((H, WW, 3), F); al = np.zeros((H, WW), F); img, al = over(img, al, lin(0x1E0E04), np.clip(blur(cv2.warpAffine(E(al_, 2), np.array([[1, 0, 9 * SS], [0, 1, 20 * SS]], F), (WW, H)), 11 * SS) * .55, 0, 1)); img, al = over(img, al, lin(0x3A1604), E(al_, 5)); img, al = over(img, al, np.clip(cs, 0, 1), blur(vis, .7 * SS)); img, al = over(img, al, np.clip(gl, 0, 1), g); img, al = over(img, al, np.clip(ol, 0, 1), ob)
    return img, al, ((sp * g * (1 - ob) * .6)[..., None] * lin(0xFFF0C0) + (thr * g * (1 - ob) * .22)[..., None] * lin(0xFFB83A)).astype(F)


# ------------------------------------------------------------------------------------------------- Le Goulu des mots : des biscuits trempés dans le chocolat, et on a déjà commencé
WORDS = {"fr": ("LE GOULU", "DES MOTS"), "en": ("THE WORD", "GOBBLER"), "it": ("IL PAPPA", "PAROLE"), "es": ("EL ZAMPA", "PALABRAS"), "ru": ("СЛОВО", "ГЛОТ")}


def biscuit(fonts, lang):
    L = WORDS[lang]; H, WW = 900 * SS, W * SS; fp = fonts / "SeymourOne.ttf"; yy, xx = np.mgrid[0:H, 0:WW].astype(F); r = np.random.default_rng(23); E = lambda q, k: np.clip(blur(cv2.dilate(q, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (2 * k * SS + 1, 2 * k * SS + 1))), .8 * SS), 0, 1)
    def put(t, size, base, wide, seed):
        while font(fp, int(size)).getlength(t) + 9 * SS * len(t) > wide: size *= .97
        g = font(fp, int(size)); cap = g.getbbox("H", anchor="ls"); return line(H, WW, t, g, WW / 2, base, 9 * SS, (3.5, 5 * SS, .02), seed), cap[3] - cap[1]
    (m1, c1), (m2, c2) = put(L[0], 290 * SS, 360 * SS, 1040 * SS, 3), put(L[1], 290 * SS, 680 * SS, 1040 * SS, 8); up = int(680 * SS - c2 - 360 * SS - 66 * SS); m1 = np.roll(m1, up, 0); b1, b2 = 360 * SS + up, 680 * SS
    # la pâte gonfle au four : les coins s'arrondissent, le bord est cranté
    def bake(m): g = np.clip((blur(E(m, 3), 5 * SS) - .46) * 7 + .5, 0, 1); e = fbm(H, WW, 9 * SS, 3, 2); return np.clip((blur(g, 2.2 * SS) + e * .05 - .48) * 6 + .5, 0, 1)
    m = np.maximum(bake(m1), bake(m2))
    # les bouchées : un coin en haut à droite, un autre en bas à gauche
    bit = np.zeros((H, WW), F); ys, xs = np.where(m > .5); a = np.argmax(xs - 1.3 * ys); b = np.argmin(xs - 1.3 * ys); R0 = .30 * c1
    for (cx, cy, R, t0) in ((xs[a] + .10 * R0, ys[a] - .10 * R0, R0 * 1.28, 2.2), (xs[b] - .15 * R0, ys[b] + .15 * R0, R0 * 1.0, -1.0)):
        for t in np.arange(0, 2 * np.pi, .56): cv2.circle(bit, (int(cx + R * np.cos(t + t0)), int(cy + R * np.sin(t + t0))), int(R * .34), 1, -1, cv2.LINE_AA)
        cv2.circle(bit, (int(cx), int(cy)), int(R * 1.06), 1, -1, cv2.LINE_AA)
    full = m.copy(); m = m * (1 - bit); d = cv2.distanceTransform((m > .5).astype(np.uint8), cv2.DIST_L2, 5) / SS; df = cv2.distanceTransform((full > .5).astype(np.uint8), cv2.DIST_L2, 5) / SS; gone = cv2.distanceTransform((bit < .5).astype(np.uint8), cv2.DIST_L2, 5) / SS; key = dirv(-.42, -.82, .58)
    # le chocolat : il monte jusqu'au tiers, en vague, et il nappe
    wave = (np.sin(xx / SS / 37) * 9 + np.sin(xx / SS / 17 + 1) * 5 + fbm(H, WW, 60 * SS, 9, 2) * 9) * SS; mid = (b1 + b2 - c2) / 2; top = np.where(yy < mid, b1 - c1 * .40, b2 - c2 * .40) + wave; ch = np.clip((yy - top) / (1.4 * SS), 0, 1) * step(1.5, 4.0, d + np.where(gone < 8, 9, 0)) * m; ch = np.clip((blur(ch, 2.4 * SS) - .46) * 6 + .5, 0, 1) * m; dc = cv2.distanceTransform((ch > .5).astype(np.uint8), cv2.DIST_L2, 5) / SS
    dock = np.zeros((H, WW), F); got = []; ys, xs = np.where((df > 17) & (ch < .1) & (m > .5))
    for j in r.permutation(len(xs))[:40000]:
        x, y = int(xs[j]), int(ys[j])
        if len(got) < 90 and all((x - p_) ** 2 + (y - q_) ** 2 > (31 * SS) ** 2 for p_, q_ in got): got.append((x, y)); cv2.circle(dock, (x, y), int(3.6 * SS), 1, -1, cv2.LINE_AA)
    crumb = fbm(H, WW, 7 * SS, 5, 3); tooth = step(11, 0, gone) * m; dome = np.sqrt(np.clip(1 - (1 - np.clip(d / 16, 0, 1)) ** 2, 0, 1)) * 15 * SS; h = dome - blur(dock, 1.2 * SS) * 7 * SS + crumb * (1.0 + 3.2 * tooth) * SS - tooth * 8 * SS; hc = np.sqrt(np.clip(1 - (1 - np.clip(dc / 9, 0, 1)) ** 2, 0, 1)) * 9 * SS + fbm(H, WW, 46 * SS, 12, 2) * 2.2 * SS; n = normals(blur(h, .9 * SS), 1.15); nc = normals(blur(h * .25 + hc, 1.6 * SS), 1.2); dif, dic = np.clip(n @ key, 0, 1), np.clip(nc @ key, 0, 1)
    tan = np.clip(1 - d / 17, 0, 1) ** 1.5 * (1 - tooth); dough = mix(lin(0xF6C77A), lin(0xC9782A), np.clip(tan + .22 * fbm(H, WW, 44 * SS, 2, 3), 0, 1)); dough = mix(dough, lin(0xFCE5B4), tooth * .85) * (1 - .40 * blur(dock, .8 * SS))[..., None]; lit = dough * (np.array([1.38, 1.28, 1.10], F) * dif[..., None] + np.array([.24, .22, .22], F)); sh = blur(np.roll(np.roll(ch, -3 * SS, 0), 0, 1), 3 * SS) * (1 - ch); lit = lit * (1 - .30 * sh)[..., None]
    coco = lin(0x5A2A14) * (.55 + 1.35 * dic)[..., None] + lin(0xFFE9D2) * (np.clip(nc @ dirv(-.42, -.82, 1.25), 0, 1) ** 46 * .80 + np.clip(nc @ dirv(.30, .50, 1.1), 0, 1) ** 20 * .12)[..., None]
    # des éclats de noisette et du sucre sur le chocolat
    nut = np.zeros((H, WW), F); nh = np.zeros((H, WW), F); ncol = np.zeros((H, WW, 3), F); ys, xs = np.where(dc > 8); got = []
    for j in r.permutation(len(xs))[:40000]:
        x, y = int(xs[j]), int(ys[j])
        if len(got) > 150 or not all((x - p_) ** 2 + (y - q_) ** 2 > (19 * SS) ** 2 for p_, q_ in got): continue
        got.append((x, y)); u = r.uniform(3.4, 6.2) * SS; t = np.sort(r.uniform(0, 2 * np.pi, 6)); P = np.stack([x + u * np.cos(t), y + u * np.sin(t)], 1).astype(np.int32); cv2.fillPoly(nut, [P], 1, cv2.LINE_AA); cv2.fillPoly(ncol, [P], tuple(float(v) for v in lin((0xF3D9A4, 0xE0AE62, 0xFBEBCB)[j % 3])))
    hn, _ = relief(nut, 3 * SS); nn = normals(blur(hn * 1.5, .5 * SS), 1.15); ncol = ncol * (1.45 * np.clip(nn @ key, 0, 1) + .26)[..., None]; cast = blur(np.roll(np.roll(nut, 3 * SS, 0), 2 * SS, 1), 1.4 * SS) * (1 - nut); coco = coco * (1 - .5 * cast)[..., None]
    z, sd = side(m, 26 * SS, 0, .95, .0006 / SS); vis = (z > 0).astype(F); edge = np.where(yy < mid, b1 - c1 * .40, b2 - c2 * .40) + wave + z * 24 * SS; cs = mix(lin(0xC07A30), lin(0x6E3A12), np.clip(z * 1.2, 0, 1)) * (.86 + .2 * crumb)[..., None]; cs = mix(cs, lin(0x3A190B), (yy > edge).astype(F))
    al_ = np.maximum(m, vis); img = np.zeros((H, WW, 3), F); al = np.zeros((H, WW), F); img, al = over(img, al, lin(0x0E0602), np.clip(blur(cv2.warpAffine(E(al_, 2), np.array([[1, 0, 9 * SS], [0, 1, 20 * SS]], F), (WW, H)), 11 * SS) * .62, 0, 1)); img, al = over(img, al, lin(0x2A1006), E(al_, 5)); img, al = over(img, al, np.clip(cs, 0, 1), blur(vis, .7 * SS)); img, al = over(img, al, np.clip(lit, 0, 1), m); img, al = over(img, al, np.clip(coco, 0, 1), ch); img, al = over(img, al, np.clip(ncol, 0, 1), nut)
    # les miettes, près des bouchées
    cr = np.zeros((H, WW), F); cc = np.zeros((H, WW, 3), F); ys, xs = np.where((bit > .5) & (full > .5))
    for j in range(34):
        k = int(r.integers(len(xs))); x, y = xs[k] + r.normal(0, 30) * SS, ys[k] + r.normal(0, 30) * SS
        if not (0 < x < WW - 1 and 0 < y < H - 1) or m[int(y), int(x)] > .1: continue
        u = r.uniform(1.6, 5.4) * SS; t = np.sort(r.uniform(0, 2 * np.pi, 6)); P = np.stack([x + u * np.cos(t), y + u * np.sin(t)], 1).astype(np.int32); cv2.fillPoly(cr, [P], 1, cv2.LINE_AA); cv2.fillPoly(cc, [P], tuple(float(v) for v in lin((0xF2C277, 0xD99543, 0xFBE2AE, 0x6A3318)[j % 4])))
    img, al = over(img, al, lin(0x2A1006), E(cr, 2) * .8); img, al = over(img, al, cc, cr)
    sp = np.clip(nc @ dirv(-.42, -.82, 1.25), 0, 1) ** 46 * ch * (1 - nut); return img, al, (sp[..., None] * lin(0xFFE0B8) * .7 + (np.clip(n @ key, 0, 1) ** 3 * m * (1 - ch))[..., None] * lin(0xFFC060) * .22).astype(F)


# ------------------------------------------------------------------------------------------------- Soleil contre Lune : l'or qui brûle, la pierre de lune, et l'éclair qui les sépare
DUEL = {"fr": ("SOLEIL", "CONTRE", "LUNE"), "en": ("SUN", "VERSUS", "MOON"), "it": ("SOLE", "CONTRO", "LUNA"), "es": ("SOL", "CONTRA", "LUNA"), "ru": ("СОЛНЦЕ", "ПРОТИВ", "ЛУНЫ")}


def duel(fonts, lang):
    L = DUEL[lang]; H, WW = 900 * SS, W * SS; fp = fonts / "RussoOne.ttf"; yy, xx = np.mgrid[0:H, 0:WW].astype(F); r = np.random.default_rng(31); E = lambda q, k: np.clip(blur(cv2.dilate(q, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (2 * k * SS + 1, 2 * k * SS + 1))), .8 * SS), 0, 1)
    def put(t, size, base, wide, tr, cx):
        while font(fp, int(size)).getlength(t) + tr * SS * len(t) > wide: size *= .97
        g = font(fp, int(size)); b = g.getbbox("H", anchor="ls"); cap = b[3] - b[1]; m = line(H, WW, t, g, WW / 2 + cx * SS, base, tr * SS); M = np.array([[1, -.16, .16 * (base - cap / 2)], [0, 1, 0]], F); return cv2.warpAffine(m, M, (WW, H), flags=cv2.INTER_CUBIC).clip(0, 1), cap
    a, ca = put(L[0], 330 * SS, 360 * SS, 980 * SS, 8, -16); c, cc_ = put(L[2], 360 * SS * min(1, ca * 1.10 / (font(fp, int(360 * SS)).getbbox('H', anchor='ls')[3] - font(fp, int(360 * SS)).getbbox('H', anchor='ls')[1])), 360 * SS, 980 * SS, 10, 16); v, cv_ = put(L[1], 118 * SS, 360 * SS, 560 * SS, 16, 0); ya = 380 * SS; yv = ya + 64 * SS + cv_; yc = yv + 62 * SS + cc_; a, v, c = np.roll(a, int(ya - 360 * SS), 0), np.roll(v, int(yv - 360 * SS), 0), np.roll(c, int(yc - 360 * SS), 0); ym = yv - cv_ / 2; key = dirv(-.42, -.82, .55)
    def parts(m, bev):
        h, d = relief(m, bev * SS); return h, d / SS, side(m, 26 * SS, 0, .95, .0006 / SS)
    # le soleil : de l'or poli, et la couronne qui flambe
    ha, da, (za, sa) = parts(a, 11); na = normals(blur(ha, 1.2 * SS), 1.1); ta = np.clip((yy - (ya - ca)) / ca, 0, 1); env = .5 + .5 * np.sin(na[..., 1] * 5.5 + ta * 7 + .6 * np.sin(xx / SS / 90)); gold = mix(mix(lin(0xFFF3B0), lin(0xFFB91E), step(.0, .55, ta)), lin(0xF0640A), step(.5, 1, ta)); ga = gold * (.42 + .86 * np.clip(na @ key, 0, 1))[..., None] + lin(0xFFF6CE) * (.34 * step(.82, 1, env) + .9 * np.clip(na @ dirv(-.42, -.82, 1.2), 0, 1) ** 40)[..., None]; csa = mix(lin(0xC2410A), lin(0x5A1204), np.clip(za * 1.2, 0, 1)); va = (za > 0).astype(F)
    solid = np.maximum(a, va); wx, wy = fbm(H, WW, 70 * SS, 2, 4) * 20 * SS, fbm(H, WW, 90 * SS, 3, 4) * 20 * SS; out = cv2.distanceTransform((solid < .5).astype(np.uint8), cv2.DIST_L2, 5); up = cv2.remap(out, (xx + wx).astype(F), (yy + wy + 16 * SS).astype(F), cv2.INTER_LINEAR, borderMode=cv2.BORDER_REPLICATE) / SS; tongue = fbm(H, WW, 46 * SS, 4, 3); fire = np.clip(1 - up / np.clip(30 + 20 * tongue, 10, 62), 0, 1) * step(64, 44, out / SS); af = step(.02, .16, fire); cf = mix(mix(lin(0xD9230A), lin(0xFF7A12), step(.08, .42, fire)), lin(0xFFE27A), step(.38, .85, fire))
    # la lune : une pierre gris-bleu, creusée de cratères
    hc, dc, (zc, sc) = parts(c, 9); cr = np.zeros((H, WW), F); ys, xs = np.where(c > .5); got = []
    for j in r.permutation(len(xs))[:6000]:
        x, y = int(xs[j]), int(ys[j]); q = r.choice([5, 8, 12, 19, 27], p=[.34, .28, .20, .12, .06]) * r.uniform(.85, 1.15) * SS
        if len(got) > 120 or not all(np.hypot(x - p_, y - q_) > q + w_ + 2 * SS for p_, q_, w_ in got): continue
        got.append((x, y, q)); S = int(q * 1.7); y0, x0 = max(0, y - S), max(0, x - S); sl = np.s_[y0:y + S, x0:x + S]; rr = np.hypot(xx[sl] - x, yy[sl] - y) / q; cr[sl] += np.where(rr < 1, -.34 * (1 - rr ** 4), 0) * q + .17 * q * np.exp(-((rr - 1.04) / .17) ** 2)
    hm = blur(hc + cr, .9 * SS) + fbm(H, WW, 26 * SS, 6, 5) * 2.0 * SS; nc = normals(hm, 1.15); dm = np.clip(nc @ key, 0, 1); rock = mix(lin(0xE6EDFB), lin(0x8FA3CF), step(-.2, .9, fbm(H, WW, 120 * SS, 7, 4) + .5 * np.clip((yy - yc + cc_) / cc_, 0, 1))); gc = rock * (np.array([1.22, 1.24, 1.30], F) * dm[..., None] + np.array([.16, .19, .30], F)) + (np.clip(nc @ dirv(.5, .75, .35), 0, 1) ** 3 * .30)[..., None] * lin(0x8FB4FF); csc = mix(lin(0x5567A4), lin(0x1A2150), np.clip(zc * 1.2, 0, 1)); vc = (zc > 0).astype(F)
    # l'éclair, d'un bord à l'autre, et le mot au milieu
    X = np.linspace(40 * SS, WW - 40 * SS, 15); J = np.array([0, 1, -1, 1, -1, .6, -.3, 0, .3, -.6, 1, -1, 1, -1, 0]) * 21 * SS; J += r.normal(0, 3, 15) * SS; top, bot = [], []
    for k, (x, j) in enumerate(zip(X, J)): w_ = (1 - abs(k - 7) / 7.6) ** .55 * 30 * SS + (26 * SS if 3 < k < 11 else 0); yb = ym + j + (k - 7) * -3.2 * SS; top.append((x + 9 * SS, yb - w_)); bot.append((x - 9 * SS, yb + w_))
    P = np.array(top + bot[::-1], np.int32); bolt = np.zeros((H, WW), F); cv2.fillPoly(bolt, [P], 1, cv2.LINE_AA); tb = np.clip((yy - ym) / (60 * SS) * .5 + .5, 0, 1); db = cv2.distanceTransform((bolt > .5).astype(np.uint8), cv2.DIST_L2, 5) / SS; cb = mix(mix(lin(0xFF9A1E), lin(0x2B1B54), step(.20, .44, tb)), lin(0x5B7DFF), step(.60, .90, tb)); rim = np.exp(-((db - 2.5) / 2.2) ** 2); cb = mix(cb, np.where((yy < ym)[..., None], lin(0xFFE9A0), lin(0xD6E6FF)), rim)
    hv, _ = relief(v, 4 * SS); nv = normals(blur(hv, .6 * SS), 1.1); gv = lin(0xFFFFFF) * (.48 + .66 * np.clip(nv @ key, 0, 1))[..., None]
    al_ = np.maximum.reduce([solid, c, vc, bolt]); img = np.zeros((H, WW, 3), F); al = np.zeros((H, WW), F); img, al = over(img, al, lin(0x05060F), np.clip(blur(cv2.warpAffine(E(al_, 3), np.array([[1, 0, 6 * SS], [0, 1, 18 * SS]], F), (WW, H)), 12 * SS) * .60, 0, 1))
    img, al = over(img, al, cf, af); img, al = over(img, al, lin(0x3A0A04), E(solid, 4)); img, al = over(img, al, lin(0x0C1130), E(np.maximum(c, vc), 5)); img, al = over(img, al, np.clip(csa, 0, 1), blur(va, .7 * SS)); img, al = over(img, al, np.clip(ga, 0, 1), a); img, al = over(img, al, np.clip(csc, 0, 1), blur(vc, .7 * SS)); img, al = over(img, al, np.clip(gc, 0, 1), c); img, al = over(img, al, lin(0x140C2E), E(bolt, 4)); img, al = over(img, al, np.clip(cb, 0, 1), bolt); img, al = over(img, al, lin(0x120A26), E(v, 3)); img, al = over(img, al, np.clip(gv, 0, 1), v)
    gl = (fire ** 1.4 * af * (1 - solid))[..., None] * lin(0xFF9A2A) * .8 + (rim * bolt)[..., None] * lin(0xFFF0C8) * .9 + (a * env ** 6)[..., None] * lin(0xFFC040) * .25; return img, al, (gl + blur(gl, 7 * SS) * .8).astype(F)


# ------------------------------------------------------------------------------------------------- Mille ricochets : du laiton creusé, serti de perles de lumière
PEGS = {"fr": ("MILLE", "RICOCHETS"), "en": ("A THOUSAND", "BOUNCES"), "it": ("MILLE", "RIMBALZI"), "es": ("MIL", "REBOTES"), "ru": ("ТЫСЯЧА", "ОТСКОКОВ")}


def beads(m, gap, edge, seed):
    """Des points à égale distance le long du milieu des lettres."""
    d = cv2.distanceTransform((m > .5).astype(np.uint8), cv2.DIST_L2, 5); d = blur(d, 1.2 * SS); k = cv2.dilate(d, np.ones((3, 3), np.uint8)); gx = cv2.Sobel(d, cv2.CV_32F, 1, 0, ksize=3) / 8; gy = cv2.Sobel(d, cv2.CV_32F, 0, 1, ksize=3) / 8
    ys, xs = np.where((np.hypot(gx, gy) < .42) & (d > edge)); pts = np.stack([xs, ys], 1).astype(F); out = []
    if not len(pts): return out
    # de proche en proche : le prochain point est toujours juste à la bonne distance de ceux déjà posés
    _, lab = cv2.connectedComponents((m > .5).astype(np.uint8)); ids = lab[ys, xs]
    for i in np.unique(ids):
        q = pts[ids == i]; p = q[np.argmin(q[:, 0] + q[:, 1] * .6)]; near = np.full(len(q), 1e9, F)
        while True:
            out.append((float(p[0]), float(p[1]))); near = np.minimum(near, np.hypot(q[:, 0] - p[0], q[:, 1] - p[1])); ok = near >= gap
            if not ok.any(): break
            z = np.where(ok)[0]; p = q[z[np.argmin(near[z])]]
    return out


def ricochet(fonts, lang):
    l1, l2 = PEGS[lang]; H, WW = 820 * SS, W * SS; fp = fonts / "SeymourOne.ttf"; yy, xx = np.mgrid[0:H, 0:WW].astype(F)
    def row(t, size, wide, base):
        while font(fp, size * SS).getlength(t) - 2 * SS * len(t) > wide * SS: size -= 4
        return line(H, WW, t, font(fp, size * SS), WW / 2, base * SS, -2 * SS), size
    m2, s2 = row(l2, 250, 1090, 640); m1, s1 = row(l1, 330 if len(l1) < 7 else 230, 860 if len(l1) < 7 else 1060, 640 - s2 * .74 - 62); m = np.clip((blur(np.maximum(m1, m2), 1.2 * SS) - .5) * 4 + .5, 0, 1)
    h, d = relief(m, 7 * SS); trough = step(9 * SS, 13 * SS, d); h = blur(h - trough * 9 * SS, 1.0 * SS) + fbm(H, WW, 90 * SS, 3, 3) * 1.3 * SS; n = normals(h, 1.3); dif = np.clip(n @ dirv(-.4, -.8, .6), 0, 1); spec = np.clip(n @ dirv(-.4, -.8, 1.6), 0, 1) ** 50; ao = np.clip(1 + (h - blur(h, 7 * SS)) * .05 / SS, .3, 1.25)
    brass = gold_env(n[..., 1], n[..., 0]) * ((.45 + .8 * dif) * ao)[..., None] + spec[..., None] * np.array([1., .92, .7], F) * .9
    q = np.clip((yy / SS - 200) / 460, 0, 1); brush = cv2.resize(np.random.default_rng(2).standard_normal((H // 2, 60)).astype(F), (WW, H)); pit = mix(lin(0x2A3B66), lin(0x141230), q) * (1 + .10 * brush)[..., None] * (.55 + .45 * step(9 * SS, 24 * SS, d))[..., None]; lit = mix(brass, pit, trough)
    z, sn = side(m, 30 * SS, 0, .95, .0011 / SS); vis = (z > 0).astype(F); cs = mix(lin(0x8A5A1E), lin(0x1C0F12), np.clip(z * 1.1, 0, 1)) * (1 + .6 * np.clip(-sn[..., 0], -1, 1))[..., None]
    img = np.zeros((H, WW, 3), F); a = np.zeros((H, WW), F); solid = np.maximum(m, vis); img, a = over(img, a, lin(0x05070F), np.clip(blur(cv2.dilate(solid, np.ones((15 * SS, 15 * SS), np.uint8)), 15 * SS) * .9, 0, 1)); img, a = over(img, a, cs, blur(vis, .7 * SS)); img, a = over(img, a, np.clip(lit, 0, 1), m)
    # les perles : du verre poli, chacune sa lumière
    g = np.zeros((H, WW, 3), F); r = np.random.default_rng(5); tint = [lin(0xFFC46B)] * 7 + [lin(0xFFD9A0)] * 4 + [lin(0xFF8A3C)] * 2
    def pearl(x, y, R, c, power):
        k = int(R * 5); sl = (slice(max(0, int(y) - k), int(y) + k), slice(max(0, int(x) - k), int(x) + k)); u = (xx[sl] - x) / R; v = (yy[sl] - y) / R; rr = np.hypot(u, v); al = np.clip((1 - rr) * R / 1.2 + .5, 0, 1); nz = np.sqrt(np.clip(1 - rr ** 2, 0, 1)); core = np.exp(-(rr / .55) ** 2)
        body = c * (.30 + .75 * nz)[..., None] + np.array([1, .96, .88], F) * (core * .55)[..., None] + (np.exp(-(((u + .36) / .17) ** 2 + ((v + .42) / .13) ** 2)) * .95)[..., None]
        img[sl], a[sl] = over(img[sl], a[sl], np.zeros(3, F), np.clip(np.exp(-(np.maximum(rr - .9, 0) / .30) ** 2) * .55, 0, 1) * (a[sl] > .3)); img[sl], a[sl] = over(img[sl], a[sl], np.clip(body, 0, 1), al); g[sl] += (c * (np.exp(-(rr / 1.15) ** 2) * .55 + np.clip(np.exp(-(rr / 2.4) ** 2) - .03, 0, 1) * .30)[..., None] + (core * .35)[..., None]) * power
    for mm, sz in ((m1, s1), (m2, s2)):
        R = sz * .037 * SS
        for x, y in beads(mm, R * 2.75, 9 * SS, 1): pearl(x, y, R, tint[int(r.integers(len(tint)))], r.uniform(.55, 1.1))
    # la bille, et le chemin de lumière de ses rebonds par-dessus le titre
    col = np.where(m1.max(0) > .5)[0]; lo, hi = col[0], col[-1]; roof = np.where(m1[:, lo:hi].max(1) > .5)[0][0]; wd = hi - lo; pts = [(lo - .13 * wd, roof + 70 * SS)] + [(lo + k * wd, roof) for k in (.10, .46, .82)] + [(min(hi + .15 * wd, WW * 1.035), roof + 40 * SS)]
    for i in range(len(pts) - 1):
        (xa, ya), (xb, yb) = pts[i], pts[i + 1]; up = (70, 108, 92, 62)[i] * SS; end = .72 if i == 3 else 1; cnt = max(5, int(np.hypot(xb - xa, up * 2) * end / (20 * SS)))
        for j in range(cnt + 1):
            t = end * j / cnt; x = xa + (xb - xa) * t; y = ya - 16 * SS + (yb - ya) * t - 4 * up * t * (1 - t); w = (i + t) / (len(pts) - 1)
            if j == cnt and i == 3: pearl(x, y, 26 * SS, np.array([.42, .58, .86], F), .55)
            elif j or not i: pearl(x, y, (1.8 + 3.6 * w) * SS, lin(0xFFF0C8), .35 + .5 * w)
    return img, a, np.clip(g, 0, 1.4)


def lantern(fonts, lang):
    """La lanterne des trois niveaux du balai : éteinte dans l'image, sa flamme dans la lueur."""
    H, WW = 1400 * SS, W * SS; P = lambda q: [np.array([(x * SS, y * SS) for x, y in q], np.int32)]; z8 = lambda: np.zeros((H, WW), F)
    sym = lambda q: q + [(1200 - x, y) for x, y in reversed(q)]; g = z8()
    cv2.fillPoly(g, P(sym([(500, 300), (420, 360), (330, 430), (300, 480), (900 - 600 + 4, 520)])), 1, cv2.LINE_AA)
    for a in ([(330, 500), (372, 500), (412, 1080), (372, 1080)], [(583, 500), (617, 500), (617, 1080), (583, 1080)]):
        cv2.fillPoly(g, P(a), 1, cv2.LINE_AA); cv2.fillPoly(g, P([(1200 - x, y) for x, y in a]), 1, cv2.LINE_AA)
    cv2.fillPoly(g, P(sym([(350, 1070), (330, 1110), (380, 1170), (440, 1215)])), 1, cv2.LINE_AA); cv2.fillPoly(g, P(sym([(560, 1210), (600, 1290)])), 1, cv2.LINE_AA); cv2.circle(g, (600 * SS, 1292 * SS), 26 * SS, 1, -1, cv2.LINE_AA)
    cv2.ellipse(g, (600 * SS, 196 * SS), (100 * SS, 108 * SS), 0, 0, 360, 1, 30 * SS, cv2.LINE_AA); cv2.fillPoly(g, P(sym([(540, 290), (500, 320)])), 1, cv2.LINE_AA)
    glass = z8(); cv2.fillPoly(glass, P([(336, 500), (864, 500), (826, 1086), (374, 1086)]), 1, cv2.LINE_AA)
    h, d = relief(g, 17 * SS); h = blur(h, 1.4 * SS) + fbm(H, WW, 130 * SS, 3, 2) * 2.0 * SS; n = normals(h, 1.25); dif = np.clip(n @ dirv(-.4, -.8, .6), 0, 1); spec = np.clip(n @ dirv(-.4, -.8, 1.6), 0, 1) ** 60; ao = np.clip(1 + (h - blur(h, 7 * SS)) * .045 / SS, .3, 1.2)
    lit = gold_env(n[..., 1], n[..., 0]) * ((.5 + .75 * dif) * ao)[..., None] + spec[..., None] * np.array([1., .93, .7], F) * .9
    img = np.zeros((H, WW, 3), F); a = z8(); al = np.maximum(g, glass); img, a = over(img, a, lin(0x07121C), np.clip(blur(cv2.dilate(al, np.ones((21 * SS, 21 * SS), np.uint8)), 20 * SS) * .8, 0, 1))
    yy, xx = np.mgrid[0:H, 0:WW].astype(F); yy /= SS; xx /= SS; sheen = np.exp(-((xx - 470 - (yy - 500) * .12) / 22) ** 2) * .30 + np.exp(-((xx - 720 - (yy - 500) * .12) / 12) ** 2) * .18
    img, a = over(img, a, mix(lin(0x20304A), lin(0x0E1626), np.clip((yy - 500) / 580, 0, 1)) + sheen[..., None] * lin(0xBFD8FF), glass); img, a = over(img, a, np.clip(lit, 0, 1), g)
    fl = lambda cx, w, y0, y1: np.exp(-((xx - cx - 10 * np.sin(yy / 40)) / (w * np.clip(np.sin(np.pi * np.clip((yy - y0) / (y1 - y0), 0, 1) ** .62), .02, 1))) ** 2) * (yy > y0) * (yy < y1)
    core = fl(600, 74, 620, 1000); inn = fl(600, 36, 740, 985); halo = np.exp(-(((xx - 600) / 330) ** 2 + ((yy - 830) / 360) ** 2)) * (.35 + .65 * glass); bars = 1 - .55 * g * (glass > .5)
    gl = (core[..., None] * lin(0xFF9A2A) * 1.1 + inn[..., None] * lin(0xFFF2B8) + halo[..., None] * lin(0xFFAE45) * .75) * bars[..., None] + (np.clip(blur(glass, 40 * SS), 0, 1) * .22)[..., None] * lin(0xFF9A3A); return img, a, gl


LOGOS = {"pegs": (ricochet, PEGS), "dino": (dino, DINO), "broom": (broom, BROOM), "arena": (arena, ARENA), "yeti": (yeti, YETI), "frog": (frog, FROG), "boa": (boa, BOA), "marble": (marble, MARBLE), "dragon": (dragon, DRAGON), "mine": (mine, MINE), "sling": (melon, SLING), "jelly": (gummy, JELLY), "cubes": (cubes, CUBES), "boat": (boat, BOAT), "village": (embers, VILLAGE), "hole": (hole, HOLE), "ball": (sticky, BALL), "words": (biscuit, WORDS), "duel": (duel, DUEL), "lantern": (lantern, {"all": 0})}
if __name__ == "__main__":
    p = argparse.ArgumentParser(); p.add_argument("--fonts", required=True); p.add_argument("--out", required=True); p.add_argument("--only"); p.add_argument("--lang"); q = p.parse_args(); out = Path(q.out); out.mkdir(parents=True, exist_ok=True)
    for k, (f, names) in LOGOS.items():
        if q.only and k not in q.only.split(","): continue
        for l in names:
            if q.lang and l not in q.lang.split(","): continue
            save(f"logo_{k}_{l}", out, *f(Path(q.fonts), l)); print(k, l, flush=True)
