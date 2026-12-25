# -*- coding: utf-8 -*-
"""Material textures for the little laboratory (pure maths, no source picture).
bench.jpg: the top of the workbench, colour. bench_n.jpg: R, G = slope, B = how matte. The others are tiles of 512:
R, G = slope of the relief (0.5 = flat), B = height / shade. JPEG without chroma subsampling.
Usage: python scripts/make_lab_textures.py [out folder] [names...]"""
import sys, os
import numpy as np
from PIL import Image
from scipy import ndimage as ndi

OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "assets", "lab")
ONLY = sys.argv[2:]
rng = np.random.default_rng

def fade(a): return a * a * a * (a * (a * 6 - 15) + 10)
def grad(u, v, pu, pv, seed):
    """Tileable gradient noise: pu x pv cells over the unit square."""
    an = rng(seed).random((pv, pu)) * 2 * np.pi; gx = np.cos(an); gy = np.sin(an); x = (u % 1) * pu; y = (v % 1) * pv; i = np.floor(x).astype(int); j = np.floor(y).astype(int); a = x - i; b = y - j; i %= pu; j %= pv; i1 = (i + 1) % pu; j1 = (j + 1) % pv; s = fade(a); t = fade(b)
    n = lambda J, I, da, db: gx[J, I] * da + gy[J, I] * db
    return ((n(j, i, a, b) * (1 - s) + n(j, i1, a - 1, b) * s) * (1 - t) + (n(j1, i, a, b - 1) * (1 - s) + n(j1, i1, a - 1, b - 1) * s) * t) * 1.5
def fbm(u, v, pu, pv, oct, seed, gain=0.5, ridge=False):
    s = 0; a = 1.0; tot = 0
    for o in range(oct):
        n = grad(u, v, pu << o, pv << o, seed + o); n = 1 - 2 * np.abs(n) if ridge else n; s = s + a * n; tot += a; a *= gain
    return s / tot
def cells(u, v, per, seed, jit=0.9):
    g = rng(seed).random((per, per, 3)); x = (u % 1) * per; y = (v % 1) * per; i = np.floor(x).astype(int); j = np.floor(y).astype(int); f1 = np.full(x.shape, 9.0); f2 = f1.copy(); idv = np.zeros(x.shape)
    for dj in (-1, 0, 1):
        for di in (-1, 0, 1):
            ci = (i + di) % per; cj = (j + dj) % per; d = np.hypot(i + di + 0.5 + (g[cj, ci, 0] - 0.5) * jit - x, j + dj + 0.5 + (g[cj, ci, 1] - 0.5) * jit - y); near = d < f1; f2 = np.where(near, f1, np.minimum(f2, d)); idv = np.where(near, g[cj, ci, 2], idv); f1 = np.where(near, d, f1)
    return f1, f2, idv
def norm(h, lo=0.5, hi=99.5): a, b = np.percentile(h, lo), np.percentile(h, hi); return np.clip((h - a) / (b - a), 0, 1)
def st(a, b, x): t = np.clip((x - a) / (b - a), 0, 1); return t * t * (3 - 2 * t)
def slope(h, k): return 0.5 + (np.roll(h, -1, 1) - np.roll(h, 1, 1)) * 0.5 * k, 0.5 + (np.roll(h, -1, 0) - np.roll(h, 1, 0)) * 0.5 * k
def out(name, chans, q=90):
    im = np.stack(chans, -1); f = os.path.join(OUT, name + ".jpg"); Image.fromarray((np.clip(im, 0, 1) * 255 + 0.5).astype(np.uint8)).save(f, quality=q, subsampling=0); print(name, im.shape, os.path.getsize(f) // 1024, "KB", flush=True)
def tile(name, h, k, shade=None, q=90): g = slope(h, k); out(name, [g[0], g[1], h if shade is None else shade], q)
def grid(w, h): y, x = np.mgrid[0:h, 0:w]; return (x + 0.5) / w, (y + 0.5) / h

def lumber(X, Y, seed, pith, tilt, knots=()):
    """A board sawn out of a log. X along the grain, Y across, in decimetres. Returns ring shade 0..1 (1 = dark late wood), pores, fibres, wide tone."""
    r = rng(seed); ph = r.random(8) * 50
    def nz(x, y, s, oct=3):
        # value-like noise from sines of a hash lattice, not tileable: through map_coordinates on a random grid
        t = 0; a = 1.0; tot = 0
        for o in range(oct):
            g = rng(seed * 101 + s * 13 + o).random((256, 256)); t = t + a * (ndi.map_coordinates(g, [(y * 2 ** o) % 256, (x * 2 ** o) % 256], order=3, mode="grid-wrap") - 0.5); tot += a; a *= 0.5
        return t / tot * 2
    yy = Y + 0.10 * nz(X * 0.55 + ph[0], Y * 0.6 + ph[1], 1, 2) + 0.012 * nz(X * 3 + ph[2], Y * 9, 2, 3)
    kn = np.zeros_like(X); kd = np.full(X.shape, 9.0)
    for kx, ky, kr in knots:
        dx = (X - kx) * 0.62; dy = Y - ky; d = np.hypot(dx, dy); w = np.exp(-(d / (kr * 2.6)) ** 2); yy = yy + np.sign(dy) * w * kr * 0.95 * (1 - np.exp(-(np.abs(dy) / (kr * 0.5)) ** 1.0)); kd = np.minimum(kd, d / kr)
    z = pith[1] + tilt * X + 0.05 * nz(X * 0.35 + ph[3], Y * 0.3, 3, 2); rad = np.hypot(yy - pith[0], z)
    t = rad * 11.5 + 0.55 * nz(rad * 6 + ph[4], X * 0.10, 4, 2); f = t - np.floor(t); wid = rng(seed + 7).random(400)[(np.floor(t).astype(int)) % 400]; f = np.clip(f + 0.10 * nz(X * 5 + ph[1], Y * 40, 9, 3), 0, 1)
    late = st(0.30 + 0.25 * wid, 0.93, f) * (1 - st(0.955, 1.0, f)) * (0.55 + 0.45 * wid)
    por = nz(X * 7 + ph[5], Y * 210, 5, 2); por = st(0.30, 0.62, por) * (1 - st(0.15, 0.75, f)) ; fib = nz(X * 2.2 + ph[6], Y * 90, 6, 4); tone = nz(X * 0.5 + ph[7], Y * 1.2, 7, 3)
    if knots:
        k = 1 - st(0.75, 1.10, kd); kr2 = 0.5 + 0.5 * np.sin(kd * 22 + 3 * nz(X * 4, Y * 4, 8, 2)); late = late * (1 - k) + k * (0.75 + 0.35 * kr2); por = por * (1 - k); late = np.maximum(late, (1 - st(0.0, 0.16, np.abs(kd - 0.98))) * 0.95)
    return late, por, fib, tone

def mix(a, b, t): return a * (1 - t[..., None]) + b * t[..., None]
def bench():
    W, H = 2048, 1024; SX, SY = 10.24, 5.12; u, v = grid(W, H); X = u * SX - SX / 2; Y = v * SY
    # five boards; the back one is narrow
    cuts = [0, 0.62, 1.72, 2.94, 4.02, 5.12]; col = np.zeros((H, W, 3)); hgt = np.zeros((H, W)); rough = np.zeros((H, W))
    light = np.array([0.575, 0.392, 0.232]); dark = np.array([0.262, 0.146, 0.076]); red = np.array([0.430, 0.240, 0.128])
    kn = {1: [(2.6, 1.25, 0.06)], 2: [(-3.4, 2.62, 0.085)], 4: [(3.7, 4.50, 0.07)]}
    for b in range(5):
        m = (Y >= cuts[b]) & (Y < cuts[b + 1]); rows = np.where(m.any(1))[0]; s = slice(rows[0], rows[-1] + 1); x = X[s]; y = Y[s]; r = rng(50 + b)
        late, por, fib, tone = lumber(x, y, 60 + b, ((cuts[b] + cuts[b + 1]) / 2 + (r.random() - 0.5) * 1.3, 0.20 + 0.45 * r.random()), (r.random() - 0.5) * 0.07, kn.get(b, ()))
        c = mix(np.broadcast_to(light, late.shape + (3,)), np.broadcast_to(dark, late.shape + (3,)), np.clip(late * 0.62 + 0.05, 0, 1)); c = mix(c, np.broadcast_to(red, c.shape), np.clip(0.30 + 0.45 * tone, 0, 1) * 0.6)
        c = c * (1 + 0.16 * fib)[..., None] * (0.90 + 0.20 * r.random()) * (1 + 0.16 * tone)[..., None]; c = mix(c, c * 0.45, por * 0.75)
        e = np.minimum(y - cuts[b] if b else y * 0 + 9, cuts[b + 1] - y if b < 4 else y * 0 + 9) + 0.004 * np.sin(x * 9 + b) ; j = 1 - st(0.004, 0.022, e); c = c * (1 - 0.86 * j)[..., None]; near = 1 - st(0.02, 0.10, e); c = c * (1 - 0.18 * near)[..., None]
        col[s] = c; hgt[s] = -0.9 * j - 0.16 * near + 0.030 * late - 0.14 * por + 0.035 * fib; rough[s] = 0.52 + 0.10 * late + 0.22 * por + 0.06 * tone + 0.3 * j
    # a life of work: rings left by glasses, scratches, dents, a few old ink drops, wear where the hands go
    def ring(cx, cy, r0, w, k, a0, a1):
        d = np.hypot(X - cx, Y - cy); an = (np.arctan2(Y - cy, X - cx) - a0) % (2 * np.pi); wob = 0.012 * np.sin(an * 2 + cx); arc = st(0, 0.5, an) * (1 - st(a1 - 0.7, a1, an)); q = np.exp(-((d - r0 - wob * r0) / w) ** 2) * arc + 0.10 * (1 - st(r0 * 0.9, r0, d)) * arc; return q * k
    stain = ring(-3.15, 1.35, 0.36, 0.016, 0.55, 1.0, 5.4) + ring(-2.95, 1.62, 0.36, 0.013, 0.35, 3.0, 4.0) + ring(3.05, 2.55, 0.30, 0.014, 0.5, 5.0, 5.8) + ring(1.7, 4.45, 0.40, 0.016, 0.32, 0.2, 4.6)
    r = rng(9); ink = np.zeros((H, W))
    for k in range(17):
        cx, cy, rr = r.random() * 9.6 - 4.8, 0.3 + r.random() * 4.6, 0.012 + 0.03 * r.random() ** 3; ink = np.maximum(ink, (1 - st(rr * 0.8, rr * 1.1, np.hypot(X - cx, Y - cy) * (1 + 0.10 * np.sin(np.arctan2(Y - cy, X - cx) * 2 + k) + 0.05 * np.sin(np.arctan2(Y - cy, X - cx) * 3)))) * (0.3 + 0.4 * r.random()))
    scr = np.zeros((H, W))
    for k in range(110):
        cx, cy, a, L = r.random() * SX - SX / 2, r.random() * SY, r.normal(0, 0.5) + (np.pi / 2 if r.random() < 0.25 else 0), 0.10 + 0.75 * r.random() ** 3; dx, dy = np.cos(a), np.sin(a); i0 = max(0, int((cy - L) / SY * H)); i1 = min(H, int((cy + L) / SY * H) + 1); j0 = max(0, int((cx - L + SX / 2) / SX * W)); j1 = min(W, int((cx + L + SX / 2) / SX * W) + 1)
        if i1 <= i0 or j1 <= j0: continue
        q = X[i0:i1, j0:j1] - cx; p = Y[i0:i1, j0:j1] - cy; al = q * dx + p * dy; ac = -q * dy + p * dx + 0.05 * (al / L) ** 2; s = np.exp(-(ac / (0.004 + 0.003 * r.random())) ** 2) * (1 - st(0.6, 1.0, np.abs(al) / L)); scr[i0:i1, j0:j1] = np.maximum(scr[i0:i1, j0:j1], s * (0.15 + 0.60 * r.random() ** 2))
    col = col * (1 - 0.42 * np.clip(stain, 0, 1))[..., None]; col = mix(col, np.broadcast_to(np.array([0.05, 0.05, 0.10]), col.shape), ink * 0.75); col = col * (1 + 0.28 * scr)[..., None] + 0.018 * scr[..., None]
    wear = st(-0.1, 0.5, fbm(u, v, 5, 3, 4, 200)) ; col = col * (0.93 + 0.13 * wear)[..., None]; hgt = hgt - 0.20 * scr + 0.02 * ndi.gaussian_filter(r.standard_normal((H, W)), 1.2)
    hgt = hgt + 0.55 * ndi.gaussian_filter(fbm(u, v, 14, 9, 3, 210), 3); rough = rough - 0.10 * wear + 0.10 * scr - 0.10 * np.clip(stain, 0, 1)
    g = slope(ndi.gaussian_filter(hgt, 0.6), 2.4); out("bench", [col[..., k] for k in range(3)], 91); out("bench_n", [g[0], g[1], rough], 90)

def small():
    N = 512; u, v = grid(N, N)
    # wood for the small things, grain along u: rings as long tileable streaks
    def streak(pu, pv, oct, seed, u=u, v=v): return fbm(u, v, pu, pv, oct, seed)
    w = v + 0.030 * streak(2, 3, 2, 1) + 0.006 * streak(4, 12, 2, 5); t = w * 9 + 0.6 * fbm(u * 0 + 0.3, w, 1, 9, 2, 11); f = t % 1; late = st(0.35, 0.93, f) * (1 - st(0.95, 1, f)); por = st(0.10, 0.34, streak(9, 150, 2, 21)) * (1 - 0.75 * st(0.2, 0.7, f)); fib = streak(3, 96, 3, 31)
    h = 0.62 - 0.36 * late - 0.30 * por + 0.20 * fib; tile("wood", h, 1.5, np.clip(0.80 - 0.42 * late - 0.40 * por + 0.35 * fib, 0, 1))
    # brushed metal: long lines, crossed by a few scratches
    r = rng(3); h = norm(0.6 * streak(2, 128, 2, 41) + 0.5 * streak(5, 70, 2, 43) + 0.25 * r.standard_normal((N, 1)) * np.ones((1, N)) * 0.6); tile("steel", h, 1.4, 0.35 * h + 0.65 * norm(fbm(u, v, 4, 5, 5, 47)))
    # painted plaster rock: brush lines, lumps, pits and cracks
    a = fbm(u, v, 3, 3, 6, 61); q = u + 0.05 * a; p = v + 0.05 * fbm(u, v, 3, 3, 4, 71); rd = norm(fbm(q, p, 4, 4, 6, 81, ridge=True)); f1, f2, c = cells(q, p, 9, 5); pit = 1 - st(0.10, 0.35, cells(q, p, 34, 8)[0]); crack = 1 - st(0.0, 0.05, f2 - f1)
    h = norm(0.55 * rd + 0.32 * norm(a) + 0.16 * c + 0.22 * norm(fbm(u, v, 20, 20, 4, 91)) - 0.16 * pit - 0.10 * crack); tile("rock", h, 3.6)
    # paper / felt: crossed fibres
    F = np.zeros((N, N)); r = rng(12)
    for k in range(7):
        an = k * np.pi / 7 + 0.2; n = r.standard_normal((N, N)); ker = np.zeros((33, 33)); L = np.linspace(-15, 15, 90); ker[(16 + L * np.sin(an)).round().astype(int), (16 + L * np.cos(an)).round().astype(int)] = 1; F += ndi.convolve(n, ker / ker.sum(), mode="wrap")
    h = norm(F + 0.05 * r.standard_normal((N, N))); tile("fibre", ndi.gaussian_filter(h, 0.5, mode="wrap"), 1.5, 0.6 * h + 0.4 * norm(fbm(u, v, 4, 4, 5, 131)))
    # clay: finger marks, tiny pits, soft lumps
    r = rng(15); h = 0.6 * norm(fbm(u, v, 4, 4, 4, 141))
    for k in range(34):
        cx, cy, R, an = r.random(), r.random(), 0.05 + 0.05 * r.random(), r.random() * 6.28; X = (u - cx + 0.5) % 1 - 0.5; Y = (v - cy + 0.5) % 1 - 0.5; x = X * np.cos(an) + Y * np.sin(an); y = -X * np.sin(an) + Y * np.cos(an); d = np.hypot(x * 0.7, y) / R; m = np.exp(-d ** 4); rid = np.sin(np.hypot(x * 0.8 + R * 0.4, y) * 6.28 * 118 + 2 * np.sin(x * 60)); h = h - 0.10 * m + 0.030 * m * rid
    h = h + 0.05 * norm(fbm(u, v, 40, 40, 3, 151)) - 0.09 * (1 - st(0.08, 0.2, cells(u, v, 30, 16)[0])); tile("clay", norm(h, 0.1, 99.9), 5.0)
    # dust, wipes and fingermarks, for glass and lacquer: height hardly matters, B = how dirty
    d = norm(fbm(u + 0.08 * fbm(u, v, 2, 2, 3, 161), v, 3, 3, 6, 163)); wip = norm(fbm(u * 1.0, v + 0.06 * np.sin(u * 6.28), 2, 40, 3, 167)); spk = 1 - st(0.05, 0.16, cells(u, v, 44, 19)[0]); tile("dust", norm(0.5 * d + 0.3 * wip), 0.8, np.clip(0.55 * d + 0.30 * wip * d + 0.35 * spk, 0, 1))
    # moss: tufts
    t1, _, tc = cells(u, v, 30, 8); t2, _, td = cells(u, v, 71, 9); h = norm((1 - t1) * (0.6 + 0.4 * tc) + 0.7 * (1 - t2) * (0.5 + 0.5 * td) + 0.7 * norm(fbm(u, v, 6, 6, 5, 171))); tile("moss", h, 3.4, 0.6 * h + 0.4 * norm(fbm(u, v, 5, 5, 5, 177)))

def froth():
    """Real packed bubbles of mixed sizes: big ones first, smaller ones in what is left; each pixel belongs to the bubble that covers it best."""
    from scipy.spatial import cKDTree
    n = 1024; r = rng(211); free = np.full((n, n), 99.0); P = []; Q = []; yy, xx = np.mgrid[0:n, 0:n]
    for R, want in ((31, 5), (25, 12), (20, 34), (16, 80), (12.5, 190), (9.5, 480), (7.2, 1300), (5.4, 3600), (4.1, 9000)):
        for _ in range(want):
            for _t in range(14):
                x, y = int(r.integers(n)), int(r.integers(n))
                if free[y, x] > R * 0.93: break
            else: continue
            k = R * (0.9 + 0.2 * r.random()); P.append((x, y)); Q.append(k); w = int(k + 34); X = (np.arange(x - w, x + w + 1)) % n; Y = (np.arange(y - w, y + w + 1)) % n; d = np.hypot(np.arange(-w, w + 1)[None], np.arange(-w, w + 1)[:, None]) - k; ix = np.ix_(Y, X); free[ix] = np.minimum(free[ix], d)
    P = np.array(P, float); Q = np.array(Q); print("froth", len(P)); T = cKDTree(P, boxsize=n); d, i = T.query(np.stack([xx.ravel(), yy.ravel()], 1), k=14); w = d * d - (Q[i] * 1.12) ** 2; o = np.argsort(w, 1)[:, :2]; m = np.arange(n * n); b0 = i[m, o[:, 0]]; w0 = w[m, o[:, 0]]; w1 = w[m, o[:, 1]]; d0 = d[m, o[:, 0]]; R = Q[b0] * 1.12
    wall = np.clip((w1 - w0) / (2.2 * R * R) * 2.2, 0, 1).reshape(n, n); dome = np.sqrt(np.clip(1 - (d0 / (R * 1.25)) ** 2, 0, 1)).reshape(n, n); lift = R.reshape(n, n); H = lift * dome * 1.0 + 0.5 * lift * np.clip(wall * 3, 0, 1) ** 0.5; H = ndi.gaussian_filter(H, 0.7, mode="wrap"); g = slope(H, 0.62); B = np.clip(np.clip(wall * 2.4, 0, 1) ** 0.6 * (0.35 + 0.65 * dome), 0, 1); B = ndi.gaussian_filter(B, 0.5, mode="wrap")
    out("froth", [g[0], g[1], B], 90); q = np.stack([g[0], g[1], B], -1).reshape(512, 2, 512, 2, 3).mean((1, 3)); out("foam", [q[..., 0], q[..., 1], q[..., 2]], 90)

def billow():
    """Soft overlapping lumps, like whipped cream: the union of round domes of three sizes. R, G: slope, B: height."""
    n = 512; r = rng(307); H = np.zeros((n, n)); yy, xx = np.mgrid[0:n, 0:n]
    for R, want, up in ((74, 26, 1.0), (46, 70, 0.92), (27, 190, 0.80)):
        for _ in range(want):
            x, y, k = r.random() * n, r.random() * n, R * (0.8 + 0.45 * r.random()); dx = (xx - x + n / 2) % n - n / 2; dy = (yy - y + n / 2) % n - n / 2; d = np.hypot(dx, dy * (0.85 + 0.3 * r.random())) / k; h = up * (0.55 + 0.45 * k / 90) * np.sqrt(np.clip(1 - d * d, 0, 1)); H = np.maximum(H, h) + 0.05 * np.minimum(H, h)
    H = ndi.gaussian_filter(H, 3.2, mode="wrap"); H = norm(H, 0.2, 99.9); g = [(np.roll(H, -1, a) - np.roll(H, 1, a)) * 0.5 * n / 2.4 * 0.15 / 4 + 0.5 for a in (1, 0)]; print("billow slope", np.abs(g[0] - 0.5).max()); out("billow", [g[0], g[1], H], 92)

if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    if not ONLY or "bench" in ONLY: bench()
    if not ONLY or "small" in ONLY: small()
    if not ONLY or "froth" in ONLY: froth()
    if not ONLY or "billow" in ONLY: billow()
