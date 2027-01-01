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


LOGOS = {"dino": (dino, DINO), "broom": (broom, BROOM), "arena": (arena, ARENA), "yeti": (yeti, YETI), "lantern": (lantern, {"all": 0})}
if __name__ == "__main__":
    p = argparse.ArgumentParser(); p.add_argument("--fonts", required=True); p.add_argument("--out", required=True); p.add_argument("--only"); p.add_argument("--lang"); q = p.parse_args(); out = Path(q.out); out.mkdir(parents=True, exist_ok=True)
    for k, (f, names) in LOGOS.items():
        if q.only and k not in q.only.split(","): continue
        for l in names:
            if q.lang and l not in q.lang.split(","): continue
            save(f"logo_{k}_{l}", out, *f(Path(q.fonts), l)); print(k, l, flush=True)
