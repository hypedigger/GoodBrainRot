# -*- coding: utf-8 -*-
"""Tileable material textures for the dragon game (pure maths, no source picture).
Each picture: R, G = slope of the relief (0.5 = flat), B = height / shade. Written as JPEG without chroma subsampling.
Usage: python scripts/make_dragon_textures.py [out folder]"""
import sys, os
import numpy as np
from PIL import Image
from scipy import ndimage as ndi

N = 512
OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "assets", "dragon")
yy, xx = np.mgrid[0:N, 0:N] / N

def lattice(per, seed, dim=1):
    r = np.random.default_rng(seed); return r.random((per, per, dim)) if dim > 1 else r.random((per, per))

def value(per, seed, u=xx, v=yy):
    g = lattice(per, seed); x = (u % 1) * per; y = (v % 1) * per; i = np.floor(x).astype(int); j = np.floor(y).astype(int); a = x - i; b = y - j
    a = a * a * a * (a * (a * 6 - 15) + 10); b = b * b * b * (b * (b * 6 - 15) + 10); i %= per; j %= per; i1 = (i + 1) % per; j1 = (j + 1) % per
    return (g[j, i] * (1 - a) + g[j, i1] * a) * (1 - b) + (g[j1, i] * (1 - a) + g[j1, i1] * a) * b

def grad(per, seed, u=xx, v=yy):
    an = lattice(per, seed) * 2 * np.pi; gx = np.cos(an); gy = np.sin(an); x = (u % 1) * per; y = (v % 1) * per; i = np.floor(x).astype(int); j = np.floor(y).astype(int); a = x - i; b = y - j; i %= per; j %= per; i1 = (i + 1) % per; j1 = (j + 1) % per
    s = a * a * a * (a * (a * 6 - 15) + 10); t = b * b * b * (b * (b * 6 - 15) + 10)
    n00 = gx[j, i] * a + gy[j, i] * b; n10 = gx[j, i1] * (a - 1) + gy[j, i1] * b; n01 = gx[j1, i] * a + gy[j1, i] * (b - 1); n11 = gx[j1, i1] * (a - 1) + gy[j1, i1] * (b - 1)
    return ((n00 * (1 - s) + n10 * s) * (1 - t) + (n01 * (1 - s) + n11 * s) * t) * 1.5

def fbm(per, oct, seed, u=xx, v=yy, ridge=False, gain=0.5):
    s = 0; a = 1; tot = 0
    for o in range(oct):
        n = grad(per * 2 ** o, seed + o, u, v); n = 1 - 2 * np.abs(n) if ridge else n; s = s + a * n; tot += a; a *= gain
    return s / tot

def cells(per, seed, u=xx, v=yy, jit=0.9):
    g = lattice(per, seed, 2); x = (u % 1) * per; y = (v % 1) * per; i = np.floor(x).astype(int); j = np.floor(y).astype(int)
    f1 = np.full(x.shape, 9.0); f2 = np.full(x.shape, 9.0); idv = np.zeros(x.shape)
    for dj in (-1, 0, 1):
        for di in (-1, 0, 1):
            ci = (i + di) % per; cj = (j + dj) % per; px = i + di + 0.5 + (g[cj, ci, 0] - 0.5) * jit; py = j + dj + 0.5 + (g[cj, ci, 1] - 0.5) * jit; d = np.hypot(px - x, py - y)
            near = d < f1; f2 = np.where(near, f1, np.minimum(f2, d)); idv = np.where(near, (g[cj, ci, 0] * 7.13 + g[cj, ci, 1] * 3.7) % 1, idv); f1 = np.where(near, d, f1)
    return f1, f2, idv

def norm(h): lo, hi = np.percentile(h, 0.5), np.percentile(h, 99.5); return np.clip((h - lo) / (hi - lo), 0, 1)
def save(name, h, k, shade=None, q=88):
    gx = (np.roll(h, -1, 1) - np.roll(h, 1, 1)) * 0.5; gy = (np.roll(h, -1, 0) - np.roll(h, 1, 0)) * 0.5
    im = np.stack([0.5 + gx * k, 0.5 + gy * k, h if shade is None else shade], -1); Image.fromarray((np.clip(im, 0, 1) * 255 + 0.5).astype(np.uint8)).save(os.path.join(OUT, name + ".jpg"), quality=q, subsampling=0); print(name, os.path.getsize(os.path.join(OUT, name + ".jpg")) // 1024, "KB")

def main():
    os.makedirs(OUT, exist_ok=True)
    # rock: upright ribs, broken ledges, cracks, fine grit
    w1 = fbm(4, 5, 11) * 0.16; w2 = fbm(4, 5, 23) * 0.13
    ribs = norm(fbm(3, 5, 31, xx * 3 + w1, yy + w2, ridge=True)); big = norm(fbm(3, 6, 37, xx + w1, yy + w2, ridge=True)); st = (yy * 7 + w2 * 9 + 1.6 * fbm(3, 4, 43)) % 1.0
    ledge = np.where(st < 0.80, st / 0.80, (1 - st) / 0.20) * norm(fbm(5, 3, 47)); f1, f2, c = cells(9, 5, xx * 1 + w1 * 1.4, yy + w2 * 1.4); crack = np.clip((f2 - f1) * 9, 0, 1)
    h = norm(0.42 * ribs + 0.36 * big + 0.22 * ledge + 0.13 * crack + 0.10 * norm(fbm(24, 4, 41)))
    save("rock", h, 5.0, np.clip(0.10 + 0.95 * h, 0, 1))
    # a spray of leaves: height 0 = nothing there
    r = np.random.default_rng(77); h = np.zeros((N, N)); gxx = np.zeros((N, N)); gyy = np.zeros((N, N))
    for i in range(380):
        a = r.random() * 6.283; d = 0.41 * np.sqrt((i + 1) / 380.0) * (0.75 + 0.3 * r.random()); cx = 0.5 + d * np.cos(a); cy = 0.5 + d * np.sin(a); t = a + (r.random() - 0.5) * 1.7; L = 0.046 * (0.75 + 0.5 * r.random()); u = (xx - cx) * np.cos(t) + (yy - cy) * np.sin(t); v = -(xx - cx) * np.sin(t) + (yy - cy) * np.cos(t); s = np.clip(u / L * 0.5 + 0.5, 0, 1)
        w = L * 0.40 * np.sin(np.pi * s ** 0.8) * ((u > -L) & (u < L)); ok = np.abs(v) < w; z = 0.45 + 0.55 * r.random(); f = v / np.maximum(w, 1e-6); h = np.where(ok, z * (0.80 + 0.20 * (1 - np.abs(f))), h); tx = (r.random() - 0.5) * 0.7 + f * 0.35; gxx = np.where(ok, tx * np.cos(t + 1.57), gxx); gyy = np.where(ok, tx * np.sin(t + 1.57), gyy)
    im = np.stack([0.5 + gxx * 0.5, 0.5 + gyy * 0.5, h], -1); Image.fromarray((np.clip(im, 0, 1) * 255 + 0.5).astype(np.uint8)).save(os.path.join(OUT, "leaf.jpg"), quality=88, subsampling=0); print("leaf")
    # meadow: tufts
    t1, _, tc = cells(40, 8); t2, _, td = cells(77, 9); h = norm((1 - t1) * (0.6 + 0.4 * tc) + 0.7 * (1 - t2) * (0.5 + 0.5 * td) + 0.8 * norm(fbm(6, 5, 51)))
    save("grass", h, 3.6, 0.55 * h + 0.45 * norm(fbm(4, 6, 57)))
    # snow / sand: long soft ripples and grain
    h = norm(fbm(3, 4, 61, xx + 0.05 * fbm(5, 2, 62), yy * 1.0) + 0.35 * fbm(8, 3, 63, xx, yy) + 0.10 * fbm(64, 2, 64)); save("snow", h, 7.0)
    # masonry: big fitted blocks, chipped edges
    rows = 8; r = np.floor(yy * rows); fy = yy * rows - r; rr = np.random.default_rng(71); off = rr.random(rows)[r.astype(int)]; per = 4
    ux = (xx + off) * per; i = np.floor(ux); fx = ux - i; e = np.minimum(np.minimum(fx, 1 - fx) * N / per, np.minimum(fy, 1 - fy) * N / rows) + 5 * fbm(16, 3, 72)
    idb = ((i % per) * 0.37 + r * 0.61 + off * 3.1) % 1; joint = np.clip((e - 1.2) / 5.5, 0, 1); joint = joint * joint * (3 - 2 * joint)
    h = norm(joint * (0.72 + 0.28 * idb) + 0.30 * norm(fbm(8, 5, 73, ridge=True)) * joint + 0.08 * norm(fbm(64, 2, 74))); save("stone", h, 4.2, np.clip(joint * (0.55 + 0.45 * idb) * (0.7 + 0.3 * h) + 0.06, 0, 1))
    # dragon scales, each one laid over the next, pointing to +v (the tail)
    rows = 20; per = 14; best = np.zeros((N, N)); tone = np.zeros((N, N)); edge = np.zeros((N, N))
    for k in range(3, -2, -1):
        rw = np.floor(yy * rows) - k + 0.0; shift = (rw % 2) * 0.5; u = xx * per + shift; ci = np.floor(u); fx = u - ci - 0.5; fy = yy * rows - rw        # fy: from the root (0) to the tip
        rid = ((ci % per) * 0.618 + (rw % rows) * 0.377) % 1; L = 1.75
        t = fy / L; half = 0.56 * np.sqrt(np.clip(1 - np.clip((t - 0.32) / 0.68, 0, 1) ** 2.1, 0, 1)); inside = (t >= 0) & (t <= 1) & (np.abs(fx) < half + 1e-6)
        keel = np.exp(-(fx / 0.085) ** 2) * 0.17 * np.clip(t * 1.6, 0, 1); dome = 0.34 * np.clip(1 - (fx / np.maximum(half, 1e-3)) ** 2, 0, 1) ** 0.6
        hh = 0.16 + 0.62 * t + dome * 0.42 + keel + 0.06 * rid; m = inside & (hh > best); best = np.where(m, hh, best); tone = np.where(m, rid, tone)
        edge = np.where(m, np.clip(np.minimum((half - np.abs(fx)) * 5.5, (1 - t) * 9), 0, 1), edge)
    h = norm(ndi.gaussian_filter(best, 0.7, mode="wrap") + 0.030 * norm(fbm(48, 3, 81))); ao = np.clip((best - ndi.gaussian_filter(best, 7, mode="wrap")) * 1.5 + 0.62, 0, 1); save("scale", h, 3.4, np.clip(ao * (0.72 + 0.28 * tone) * (0.62 + 0.38 * edge), 0, 1), 90)
    # wing membrane: branching veins and soft wrinkles
    wx = xx + 0.030 * fbm(5, 4, 91); wy = yy + 0.045 * fbm(4, 4, 92); vein = np.zeros((N, N))
    for per, a, w in ((5, 1.0, 0.045), (11, 0.65, 0.05), (23, 0.38, 0.06)):
        f1, f2, _ = cells(per, 93 + per, wx, wy * 0.999, 0.95); vein = np.maximum(vein, a * np.clip(1 - (f2 - f1) / (w * 3.2), 0, 1) ** 1.6)
    wr = norm(fbm(6, 5, 95, xx * 1.0, yy)); h = norm(0.8 * vein + 0.45 * wr); save("skin", h, 3.0, np.clip(0.80 * vein + 0.20 * wr, 0, 1))
    # bark / wood: long fibres
    u = xx + 0.025 * fbm(4, 4, 101); f1, f2, c = cells(12, 102, u, yy * 0.25); f = norm(fbm(24, 3, 103, u, yy * 0.125 * 1.0)); pl = np.clip((f2 - f1) * 3, 0, 1)
    # (stretched along v: made on a taller grid, then folded so that it still tiles)
    s = fbm(1, 1, 1) * 0
    for o, (p, a) in enumerate(((16, 0.5), (32, 0.3), (64, 0.2))):
        g = lattice(p, 110 + o); x = (u % 1) * p; i = np.floor(x).astype(int); aa = x - i; aa = aa * aa * (3 - 2 * aa); q = max(2, p // 8); y = yy * q; j = np.floor(y).astype(int); b = y - j; b = b * b * (3 - 2 * b)
        s = s + a * ((g[j % q, i % p] * (1 - aa) + g[j % q, (i + 1) % p] * aa) * (1 - b) + (g[(j + 1) % q, i % p] * (1 - aa) + g[(j + 1) % q, (i + 1) % p] * aa) * b)
    h = norm(1 - np.abs(norm(s) - 0.5) * 2 + 0.10 * fbm(64, 2, 104)); save("bark", h, 3.2)
    # roof: rows of rounded slates
    rows = 12; per = 10; r = np.floor(yy * rows); fy = yy * rows - r; u = xx * per + (r % 2) * 0.5; ci = np.floor(u); fx = u - ci - 0.5; rid = ((ci % per) * 0.618 + r * 0.377) % 1
    tip = fy > (0.80 + 0.2 * np.sqrt(np.clip(1 - (fx / 0.5) ** 2, 0, 1))); h = norm(np.where(tip, 0.1, 0.35 + 0.65 * fy) * np.clip((0.5 - np.abs(fx)) * 9, 0.25, 1) + 0.15 * rid + 0.12 * norm(fbm(32, 3, 121))); save("roof", h, 3.4, np.clip(h * (0.55 + 0.45 * rid), 0, 1))
main()
