# -*- coding: utf-8 -*-
"""Sculpts the great creatures met at the end of a dragon flight (distance fields and surfaces: no downloaded model).
Head towards -z, y up, x to the right. Usage: python scripts/make_dragon_giants.py [out folder]
Materials: 0 skin, 1 claw or beak, 2 eye, 4 mouth, 6 shell, 7 rock, 8 moss, 9 leaves, 10 falling water, 12 bark, 3 scales, 5 fins, 11 coral, 13 feathers, 14 plumage, 15 eye that looks ahead"""
import sys, os, math
import numpy as np
from numba import njit, prange
from skimage.measure import marching_cubes
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import make_dragon_model as D
from make_dragon_model import Clay, Model, prim, net, grid, steps, sides, bezier, tube, smooth_normals

@njit(cache=True, fastmath=True)
def finish(P, V, nb, right, tau, size):
    """Normal, hollows and bones of every vertex, for a body [size] times larger than the dragon."""
    n = len(V); N = np.empty((n, 3)); A = np.empty(n); B = np.zeros((n, 4), np.int32); W = np.zeros((n, 4))
    for i in range(n):
        x, y, z = V[i]; N[i] = D.slope(P, x, y, z, 0.0); g = N[i]; a = 0.0; w = 1.0
        for s in range(1, 7): h = (0.022 * s * s * 0.55 + 0.012) * size; a += w * max(0.0, h - D.field(P, x + g[0] * h, y + g[1] * h, z + g[2] * h, 0.0)) / h; w *= 0.80
        A[i] = max(0.0, 1.0 - a * 0.36); acc = np.zeros(nb); near = 1e9
        for q in P:
            if q[3] == 0: near = min(near, prim(q, abs(x), y, z))
        for q in P:
            if q[3] == 0:
                d = prim(q, abs(x), y, z) - near
                if d < tau * 10: b = int(q[1]); acc[right[b] if x < 0 else b] += math.exp(-d / tau)
        t = 0.0
        for k in range(4): b = int(np.argmax(acc)); B[i, k] = b; W[i, k] = acc[b]; t += acc[b]; acc[b] = 0.0
        W[i] /= t
    return N, A, B, W

def melt(c, X, Y, Z, nb, right, tau, size):
    P = c.arr(); v = grid(P, X, Y, Z, 0.0); pts, ix = net(P, v, X, Y, Z, 0.0); V = np.array(pts); T = np.array(ix)[:, ::-1]; return (V, T) + finish(P, V, nb, right, tau, size)
def one(n, b): B = np.zeros((n, 4), int); B[:, 0] = b; return B, np.tile([1., 0, 0, 0], (n, 1))
def put(M, V, N, T, bone, mat, ao=1.0, tint=0.0, al=0.0): B, W = one(len(V), bone); M.add(V, N, ao, tint, mat, B, W, al, T)
def flip(V, N, T, s): return (V, N, T) if s > 0 else (V * (-1, 1, 1), N * (-1, 1, 1), T[:, ::-1])
def ball(c, r, lat=14, lon=20):
    v = [(math.sin(math.pi * i / lat) * math.cos(2 * math.pi * j / lon), math.cos(math.pi * i / lat), math.sin(math.pi * i / lat) * math.sin(2 * math.pi * j / lon)) for i in range(lat + 1) for j in range(lon + 1)]; t = []
    for i in range(lat):
        for j in range(lon): a = i * (lon + 1) + j; t += [(a, a + 1, a + lon + 1), (a + 1, a + lon + 2, a + lon + 1)]
    S = np.array(v); return S * r + np.array(c), S, np.array(t)
def carve(f, lo, hi, step):
    """Surface of a field given as a function of (x, y, z) arrays, with its smooth normals."""
    g = [np.arange(a, b + step, step) for a, b in zip(lo, hi)]; X, Y, Z = np.meshgrid(*g, indexing="ij"); d = f(X, Y, Z); V, T, _, _ = marching_cubes(d, 0.0, spacing=(step,) * 3); V = V + np.array(lo); e = step * .5; q = lambda *o: f(V[:, 0] + o[0], V[:, 1] + o[1], V[:, 2] + o[2]); N = np.stack([q(e, 0, 0) - q(-e, 0, 0), q(0, e, 0) - q(0, -e, 0), q(0, 0, e) - q(0, 0, -e)], 1); N /= np.linalg.norm(N, axis=1, keepdims=True) + 1e-9
    f0 = np.cross(V[T[:, 1]] - V[T[:, 0]], V[T[:, 2]] - V[T[:, 0]]); T = T if (f0 * N[T[:, 0]]).sum() > 0 else T[:, ::-1]; return V, N, T

# ------------------------------------------------------------------ the mountain tortoise
RX, RZ, RIM = 4.05, 4.95, .86
SEEDS = [(0, -.70), (0, -.36), (0, 0), (0, .36), (0, .70), (.47, -.56), (.57, -.19), (.57, .19), (.47, .56)]
def dome(s):
    """Profile of the shell: distance from the axis (1: at the edge) and height, from the top (0) to the lip (1)."""
    s = np.asarray(s, float); u = np.clip(s / RIM, 0, 1); a = u * math.pi / 2 * .80; r = .97 * np.sin(a) / math.sin(math.pi / 2 * .80); y = 3.35 + 4.1 * np.cos(a) ** .92; w = np.clip((s - RIM) / (1 - RIM), 0, 1); return r + .17 * w ** 1.15, y - 1.02 * w ** .80
def plate(s, a):
    """Distance to the nearest groove between two plates, in plate units."""
    x = np.abs(s * np.sin(a)); z = s * np.cos(a); q = np.stack([np.hypot(x - i, z - j) for i, j in SEEDS]); o = np.argsort(q, 0)[:2]; S = np.array(SEEDS); d1 = np.take_along_axis(q, o[:1], 0)[0]; d2 = np.take_along_axis(q, o[1:2], 0)[0]; w = np.linalg.norm(S[o[0]] - S[o[1]], axis=-1); e = np.minimum((d2 ** 2 - d1 ** 2) / (2 * w), (RIM - s)); f = (a / (2 * math.pi) * 26) % 1; m = np.minimum(np.minimum(f, 1 - f) * .22, s - RIM); return np.where(s > RIM, m, e)
def onshell(s, a, up=0.0):
    r, y = dome(s); k = .004 if s < .99 else -.004; r2, y2 = dome(s + k); t = np.array([(r2 - r) * RX * math.sin(a), y2 - y, (r2 - r) * RZ * math.cos(a)]) / k; w = np.array([RX * math.cos(a), 0, -RZ * math.sin(a)]); n = np.cross(w, t); n = n / np.linalg.norm(n); n = n if n[1] > 0 else -n; return np.array([r * RX * math.sin(a), y, r * RZ * math.cos(a)]) + n * up, n

def tortoise():
    M = Model(); BODY, NECK, HEAD, JAW, TAIL, FU, FL, FF, HU, HL, HF = 0, 1, 5, 6, 7, 9, 10, 11, 12, 13, 14; PER = 6; n = 21
    neck = [(0, 3.75, -3.9), (0, 3.95, -5.2), (0, 4.75, -6.3), (0, 5.85, -7.0)]; hd = np.array([0, 6.75, -7.55]); js = np.zeros((n, 3)); par = np.zeros(n, int); par[0] = -1; js[0] = (0, 4.0, 0)
    for i in range(4): js[NECK + i] = neck[i]; par[NECK + i] = 0 if i == 0 else NECK + i - 1
    js[HEAD] = hd; par[HEAD] = NECK + 3; js[JAW] = hd + (0, -.35, -.25); par[JAW] = HEAD; js[TAIL] = (0, 3.2, 4.4); par[TAIL] = 0; js[TAIL + 1] = (0, 2.7, 5.4); par[TAIL + 1] = TAIL
    leg = {FU: (2.35, 3.6, -2.7), FL: (3.25, 2.25, -3.2), FF: (3.25, .70, -3.45), HU: (2.3, 3.5, 2.9), HL: (3.05, 2.15, 3.35), HF: (3.05, .65, 3.55)}
    for b, p in leg.items(): js[b] = p; js[b + PER] = (-p[0], p[1], p[2]); par[b] = 0 if b in (FU, HU) else b - 1; par[b + PER] = 0 if b in (FU, HU) else b + PER - 1
    right = np.arange(n); right[9:15] += PER
    # ---- body without the head
    c = Clay(); c.ell(BODY, .3, (0, 3.45, 0), (3.55, 1.05, 4.35)).ell(BODY, .5, (0, 3.75, -3.2), (2.0, 1.15, 1.5))
    rn = [1.30, 1.10, .96, .84, .66]; pn = neck + [tuple(hd + (0, -.12, .12))]
    for i in range(4): c.cone(NECK + i, .35, pn[i], pn[i + 1], rn[i], rn[i + 1])
    for i in range(4): p = np.array(pn[i]) * .5 + np.array(pn[i + 1]) * .5; c.ell(NECK + i, .20, (0, p[1] - rn[i] * .62, p[2] - .12), (.42, .55, .62))              # the loose throat
    c.cone(TAIL, .4, js[TAIL], js[TAIL + 1], .80, .46).cone(TAIL + 1, .2, js[TAIL + 1], (0, 2.05, 6.35), .46, .12)
    for u, l, f, r in ((FU, FL, FF, 1.0), (HU, HL, HF, .94)):
        a, b, d = np.array(js[u]), np.array(js[l]), np.array(js[f]); c.cone(u, .45, a, b, 1.22 * r, 1.08 * r).cone(l, .30, b, d, 1.04 * r, .92 * r).ell(l, .25, b + (.14, .10, -.12), (.98 * r, .86 * r, 1.0 * r)).cone(f, .25, d, d + (0, -.28, -.12), .96 * r, 1.02 * r).ell(f, .20, d + (0, -.42, -.30), (1.04 * r, .34, 1.14 * r))
        for j in (-1, 0, 1): c.ell(f, .16, d + (j * .58, -.46, -1.12 * r + abs(j) * .20), (.32, .28, .36))
    X = sides(steps([(0, 1.5, .17), (1.5, 4.8, .18)])); Y = steps([(-.1, 5.0, .18), (5.0, 7.0, .16)]); Z = steps([(-8.3, -5.0, .16), (-5.0, 6.7, .19)]); V, T, N, A, B, W = melt(c, X, Y, Z, n, right, .16, 4.0)
    tan = lambda V: .82 * np.clip((-V[:, 2] - 6.95) / .85, 0, 1) * np.clip((V[:, 1] - 5.45) / .55, 0, 1); s = np.where(B[:, 0] <= HEAD, -V[:, 2] + V[:, 1] * .8, V[:, 1]); u, inv = np.unique(T, return_inverse=True)
    M.add(V[u], N[u], A[u], tan(V[u]), 0, B[u], W[u], s[u], inv.reshape(-1, 3))
    # ---- head: a broad calm skull, a short beak, heavy brows
    H = lambda x, y, z: tuple(hd + np.array([x, y, z])); c = Clay(); c.ell(HEAD, .2, H(0, .18, -.35), (.92, .78, 1.02)).ell(HEAD, .28, H(0, .10, -1.10), (.74, .56, .82)).ell(HEAD, .16, H(0, -.02, -1.66), (.50, .42, .46)).cone(HEAD, .22, H(.52, .56, -1.02), H(.70, .50, -.36), .20, .26).ell(HEAD, .22, H(.62, -.20, -.30), (.42, .46, .56)).cone(HEAD, .14, H(.60, -.28, -.62), H(.30, -.30, -1.72), .20, .15).ell(HEAD, .10, H(0, .30, -1.62), (.30, .16, .34))
    c.ell(HEAD, .08, H(.80, .22, -.98), (.25, .31, .36), 1).ell(HEAD, .04, H(.17, .24, -2.02), (.060, .055, .11), 1)
    X = sides(steps([(0, 1.25, .080)])); Y = steps([(5.7, 7.9, .078)]); Z = steps([(-9.8, -6.55, .086)]); V, T, N, A, B, W = melt(c, X, Y, Z, n, right, .10, 2.6); lip = np.clip((hd[1] - .10 - V[:, 1]) / .18, 0, 1) * np.clip((hd[2] - .95 - V[:, 2]) / .30, 0, 1); under = (N[:, 1] < -.55) & (V[:, 2] < hd[2] - .5) & (np.abs(V[:, 0]) < .44) & (V[:, 2] > hd[2] - 1.62); mat = np.where(under[T].all(1), 4, 0)
    for m in (0, 4): t = T[mat == m]; u, inv = np.unique(t, return_inverse=True); M.add(V[u], N[u], A[u], tan(V[u]) + .15 * lip[u], m, B[u], W[u], (-V[:, 2] + V[:, 1] * .8)[u], inv.reshape(-1, 3))
    c = Clay(); c.ell(JAW, .1, H(0, -.50, -.62), (.72, .30, .86)).ell(JAW, .2, H(0, -.44, -1.36), (.46, .20, .50)); X = sides(steps([(0, 1.0, .095)])); Y = steps([(5.75, 6.75, .080)]); Z = steps([(-9.6, -6.6, .100)]); V, T, N, A, B, W = melt(c, X, Y, Z, n, right, .10, 2.6); top = (N[:, 1] > .55) & (np.abs(V[:, 0]) < .46) & (V[:, 2] < hd[2] - .35) & (V[:, 2] > hd[2] - 1.55); mat = np.where(top[T].all(1), 4, 0)
    for m in (0, 4): t = T[mat == m]; u, inv = np.unique(t, return_inverse=True); M.add(V[u], N[u], A[u], tan(V[u]) + .1, m, B[u], W[u], (-V[:, 2] + V[:, 1] * .8)[u], inv.reshape(-1, 3))
    # ---- claws
    for f, r in ((FF, 1.0), (HF, .94)):
        for j in (-1.5, -.5, .5, 1.5):
            a = np.array(js[f]) + (j * .44, -.44, -1.22 * r + abs(j) * .20); uu = np.linspace(0, 1, 9); V, N, T = tube(bezier([a + (0, .05, .2), a + (j * .03, -.02, -.24), a + (j * .06, -.22, -.44)], 9), .21 * (1 - uu) ** .6 + .02, 9); al = np.concatenate([np.repeat(uu, 9), [1.]])
            for sg in (1, -1): v, nn, t = flip(V, N, T, sg); put(M, v, nn, t, f if sg > 0 else f + PER, 1, .55 + .45 * np.clip(al * 3, 0, 1), al, al)
    # ---- the shell
    ns, na = 44, 130; ss = np.concatenate([np.linspace(0, RIM, 34), np.linspace(RIM, 1, ns - 33)[1:]]); an = np.arange(na) * 2 * math.pi / na; S, AA = np.meshgrid(ss, an, indexing="ij"); r, y = dome(S); P = np.stack([r * RX * np.sin(AA), y, r * RZ * np.cos(AA)], -1); e = plate(S, AA)
    T = []
    for i in range(ns - 1):
        for j in range(na): a, b, cc, d = i * na + j, i * na + (j + 1) % na, (i + 1) * na + j, (i + 1) * na + (j + 1) % na; T += [(a, cc, b), (b, cc, d)]
    T = np.array(T); V = P.reshape(-1, 3); N = smooth_normals(V, T); N[:na] = (0, 1, 0); h = np.where(S.ravel() > RIM, .10 * (1 - np.exp(-np.clip(e.ravel(), 0, 1) / .02)), .20 * (1 - np.exp(-np.clip(e.ravel(), 0, 1) / .055))) - .03; V = V + N * h[:, None]; V[:na] = V[:na].mean(0); N = smooth_normals(V, T); N[:na] = (0, 1, 0); ao = np.clip(.62 + e.ravel() * 12, 0, 1); put(M, V, N, T, 0, 6, ao, np.zeros(len(V)), S.ravel())
    # its lip, seen from below
    pts = []; T = []
    for k, (q, yy) in enumerate(((1.13, 0), (1.10, -.20), (1.00, -.16), (.86, .02))): pts.append(np.stack([q * RX * np.sin(an), np.full(na, float(dome(1.0)[1]) + yy + .06), q * RZ * np.cos(an)], 1))
    pts[0] = V[-na:]
    for i in range(3):
        for j in range(na): a, b, cc, d = i * na + j, i * na + (j + 1) % na, (i + 1) * na + j, (i + 1) * na + (j + 1) % na; T += [(a, cc, b), (b, cc, d)]
    v = np.concatenate(pts); T = np.array(T); put(M, v, smooth_normals(v, T), T, 0, 1, .55, .35, 0.0)
    M.part()
    # ---- eyes
    for sg in (1, -1): V, N, T = ball(H(.70 * sg, .24, -.98), .275, 16, 22); put(M, V, N, T[:, ::-1] if False else T, HEAD, 2)
    M.part()
    # ---- the mountain it carries
    rg = np.random.default_rng(11); rocks = [((.05, 8.3, .75), (1.45, 2.75, 1.25), 1), ((-1.25, 7.45, .35), (.95, 1.65, .90), 2), ((1.35, 7.35, 1.05), (.92, 1.45, .92), 3), ((.30, 7.3, -.55), (.74, .95, .55), 4), ((-.55, 7.4, 1.85), (.80, 1.05, .60), 5), ((-1.95, 6.85, .9), (.50, .75, .50), 6), ((1.75, 6.85, .0), (.46, .70, .46), 7)]; planes = []
    for cc, rr, sd in rocks:
        g = np.random.default_rng(sd * 7 + 1); L = []
        for k in range(13): a = (k + g.random() * .8) * 2 * math.pi / 13 * 2.2; el = .10 + g.random() * .50; d = np.array([math.cos(a) * math.cos(el), math.sin(el), math.sin(a) * math.cos(el)]); d /= np.linalg.norm(d); L.append((d, .74 + .26 * g.random()))
        L.append((np.array([.10 * (g.random() - .5), 1, .16 * (g.random() - .5)]), 1.0)); planes.append((np.array(cc), np.array(rr), L))
    def rock(x, y, z):
        out = np.full(np.shape(x), 9.0)
        for cc, rr, L in planes:
            p = [(x - cc[0]) / rr[0], (y - cc[1]) / rr[1], (z - cc[2]) / rr[2]]; q = np.stack([(p[0] * d[0] + p[1] * d[1] + p[2] * d[2]) - h for d, h in L]); m = q.max(0); m = m + .025 * np.log(np.exp((q - m) / .025).sum(0)); d = m * rr.min(); hh = np.clip(.5 + .5 * (out - d) / .10, 0, 1); out = out * (1 - hh) + d * hh - .10 * hh * (1 - hh)
        return out + .030 * np.sin(x * 5.1 + y * 2.3) * np.sin(z * 4.7 - y * 3.1)
    V, N, T = carve(rock, (-2.7, 6.1, -1.4), (2.6, 11.3, 2.8), .125); ao = np.clip(.45 + (V[:, 1] - 6.9) * .5, 0, 1); d = rock(*(V + N * .30).T); ao = ao * np.clip(.35 + d / .30 * .65, 0, 1); put(M, V, N, T, 0, 7, ao)
    # moss: cushions on the plates and on the ledges
    spots = [(.80, 2.2, .52), (.70, 2.45, .38), (.86, 1.95, .34), (.62, 4.1, .46), (.84, 4.35, .50), (.90, 4.65, .32), (.50, .9, .44), (.74, .55, .52), (.88, 5.6, .42), (.60, 3.2, .36), (.93, 1.1, .34), (.93, 3.6, .40)]; ms = []
    for i, (s0, a0, q) in enumerate(spots):
        g = np.random.default_rng(i + 60)
        for k in range(6): p, nn = onshell(min(.98, s0 + (g.random() - .5) * q * .32), a0 + (g.random() - .5) * q * .9); ms.append((p, nn, q * (.34 + .34 * g.random())))
    for p, q in (((.05, 11.02, .75), .62), ((.55, 10.96, .55), .40), ((-.45, 10.94, 1.0), .42), ((-1.15, 9.05, .35), .42), ((1.25, 8.75, 1.05), .44), ((.30, 8.20, -.6), .40), ((-.55, 8.40, 1.85), .46)): ms.append((np.array(p), np.array([0., 1, 0]), q))
    def moss(x, y, z):
        out = np.full(np.shape(x), 9.0)
        for p, nn, q in ms:
            dx, dy, dz = x - p[0], y - p[1], z - p[2]; h = dx * nn[0] + dy * nn[1] + dz * nn[2]; l = np.sqrt(np.maximum(dx * dx + dy * dy + dz * dz - h * h, 0)); d = (np.sqrt((l / q) ** 2 + (h / (.40 * q)) ** 2) - 1) * .40 * q; hh = np.clip(.5 + .5 * (out - d) / .12, 0, 1); out = out * (1 - hh) + d * hh - .12 * hh * (1 - hh)
        return out + .018 * np.sin(x * 17) * np.sin(z * 19 + y * 13)
    V, N, T = carve(moss, (-4.9, 2.9, -5.8), (4.9, 11.5, 5.8), .17); put(M, V, N, T, 0, 8, np.clip(.55 + .45 * N[:, 1], 0, 1))
    # pines, bushes
    def pine(p, h, sd):
        g = np.random.default_rng(sd); p = np.array(p); V, N, T = tube([p - (0, .15, 0), p + (0, h * .5, 0), p + (0, h * .9, 0)], [h * .055, h * .04, h * .01], 6); put(M, V, N, T, 0, 12, .7); nl = 6
        for l in range(nl):
            u = l / nl; y0 = p[1] + h * (.20 + .74 * u); r = h * .30 * (1 - u) ** .85 + h * .035; seg = 14; a0 = g.random() * 6; top = p * (1, 0, 1) + (0, y0 + h * .20 * (1 - u * .4), 0); v = [top]; q = [0.]
            for ring, (k, dy) in enumerate(((.55, .5), (1.0, 0.0))):
                for j in range(seg): a = a0 + j * 2 * math.pi / seg; jag = 1 + (.16 if j % 2 else -.13) * ring + .08 * (g.random() - .5); v.append(p * (1, 0, 1) + (math.cos(a) * r * k * jag, y0 + h * .11 * dy - (h * .035 * ring if j % 2 else 0), math.sin(a) * r * k * jag)); q.append(k)
            t = [(0, 1 + (j + 1) % seg, 1 + j) for j in range(seg)] + [x for j in range(seg) for x in ((1 + j, 1 + (j + 1) % seg, 1 + seg + j), (1 + (j + 1) % seg, 1 + seg + (j + 1) % seg, 1 + seg + j))]; under = len(v); v.append(p * (1, 0, 1) + (0, y0 + h * .07, 0)); q.append(-.3); t += [(under, 1 + seg + j, 1 + seg + (j + 1) % seg) for j in range(seg)]
            v = np.array(v); t = np.array(t); put(M, v, smooth_normals(v, t), t, 0, 9, .35 + .65 * np.clip(np.array(q), 0, 1), .10 + .35 * np.clip(np.array(q), 0, 1), 0.0)
    for i, (s0, a0, h) in enumerate(((.42, 2.55, 1.9), (.52, 2.05, 1.35), (.34, 3.35, 1.25), (.50, 3.9, 1.75), (.60, 4.35, 1.3), (.42, 4.9, 2.1), (.54, 5.4, 1.4), (.44, .55, 1.6), (.56, .15, 1.2), (.46, 1.25, 2.0), (.60, 1.6, 1.25), (.62, 2.9, 1.0))): pine(onshell(s0, a0, .15)[0], h, i)
    for i, (s0, a0, q) in enumerate(((.36, 2.95, .34), (.48, 2.3, .30), (.58, 4.1, .28), (.40, 5.75, .36), (.66, 1.4, .28), (.52, .85, .34), (.70, 3.05, .26))):
        p, nn = onshell(s0, a0, .2); g = np.random.default_rng(i + 5); L = [(p + (g.random(3) - .5) * q * 1.3 * (1, .5, 1) + (0, q * .5, 0), q * (.55 + .4 * g.random())) for _ in range(6)]
        def bush(x, y, z, L=L): return np.min(np.stack([np.sqrt((x - a[0]) ** 2 + (y - a[1]) ** 2 + (z - a[2]) ** 2) - b for a, b in L]), 0) + .03 * np.sin(x * 21) * np.sin(y * 23) * np.sin(z * 19)
        V, N, T = carve(bush, p - 1.1, p + 1.1, .13); put(M, V, N, T, 0, 9, np.clip(.4 + (V[:, 1] - p[1]) * 1.2, .2, 1), .95)
    # springs that run down the plates and leap from the edge
    for a0, w, s0, wob in ((1.95, .26, .34, .10), (4.52, .30, .34, -.12), (3.42, .20, .40, .07)):
        q = []; nn = []
        for u in np.linspace(0, 1, 26): p, k = onshell(s0 + (1.0 - s0) * u, a0 + wob * math.sin(u * 5), .42); q.append(p); nn.append(k)
        o = np.array([math.sin(a0), 0, math.cos(a0)]); e0 = q[-1]
        for u in np.linspace(.12, 1, 9): q.append(e0 + o * .55 * u ** .6 + (0, -3.9 * u * u - .1, 0)); nn.append(o)
        q = np.array(q); L = np.concatenate([[0], np.cumsum(np.linalg.norm(np.diff(q, axis=0), axis=1))]); v = []; al = []; ac = []; no = []; across = np.array([math.cos(a0), 0, -math.sin(a0)])
        for i in range(len(q)):
            ww = w * (.75 + .5 * i / len(q))
            for j in range(5): f = j / 2 - 1; v.append(q[i] + across * f * ww + np.array(nn[i]) * .07 * (1 - f * f)); no.append(np.array(nn[i]) + across * f * .5); al.append(L[i]); ac.append(j / 4)
        t = [x for i in range(len(q) - 1) for j in range(4) for x in ((i * 5 + j, i * 5 + j + 1, i * 5 + j + 5), (i * 5 + j + 1, i * 5 + j + 6, i * 5 + j + 5))]; put(M, np.array(v), np.array(no), np.array(t), 0, 10, 1.0, np.array(ac), np.array(al))
    M.part(); M.write("tortoise.bin", js, par, 12.0)

# ------------------------------------------------------------------ the sea serpent
SPINE, GAP = 40, 1.1
def girth(z): return np.interp(z, [-1, 0, 2, 7, 14, 24, 34, 40, 44], [.70, .74, .80, 1.0, 1.10, 1.02, .66, .30, .04])
def serpent():
    """Laid out straight along +z: the game bends it along the line it swims. Bones: 0 head, 1 jaw, then the spine, one every GAP."""
    M = Model(); n = SPINE + 2; js = np.zeros((n, 3)); par = np.arange(n) - 1; par[1] = 0; par[2] = 0
    js[1] = (0, -.20, -.10)
    for i in range(SPINE): js[2 + i] = (0, 0, i * GAP)
    right = np.arange(n); L = SPINE * GAP
    def bones(z):
        f = np.clip(np.asarray(z, float) / GAP, 0, SPINE - 1.001); i = f.astype(int); u = f - i; u = u * u * (3 - 2 * u); B = np.zeros((len(f), 4), int); W = np.zeros((len(f), 4)); B[:, 0] = 2 + i; B[:, 1] = 3 + i; W[:, 0] = 1 - u; W[:, 1] = u; return B, W
    # body: taller than wide, with a flat belly
    zs = np.concatenate([np.linspace(-.55, L - 4, 250), np.linspace(L - 4, L - .1, 30)[1:]]); seg = 32; V = []; tint = []; al = []; ao = []
    for z in zs:
        r = float(girth(z))
        for j in range(seg): a = 2 * math.pi * j / seg; c, s0 = math.cos(a), math.sin(a); y = c * 1.10 if c > 0 else -(abs(c) ** 1.12) * .92; V.append((s0 * r * .96, y * r, z)); tint.append(abs(((a + math.pi) % (2 * math.pi)) - math.pi) / math.pi); al.append(z / 4); ao.append(.80 + .20 * c)
    T = [];
    for i in range(len(zs) - 1):
        for j in range(seg): a, b = i * seg + j, i * seg + (j + 1) % seg; T += [(a, a + seg, b), (b, a + seg, b + seg)]
    V = np.array(V); T = np.array(T); N = smooth_normals(V, T); T = T if (N[:, :2] * V[:, :2]).sum() > 0 else T[:, ::-1]; N = smooth_normals(V, T); B, W = bones(V[:, 2]); M.add(V, N, ao, tint, 3, B, W, al, T)
    # crest: swept sails, tall on the arches
    def blade(z, h, w, lean, side=0.0, y0=None, thick=.055):
        k = 7; m = 5; v = []; t = []; q = []; rr = []; r = float(girth(z))
        for sd in (1, -1):
            for i in range(k):
                u = i / (k - 1); cz = z + lean * h * u ** 1.5; ww = w * (1 - u) ** .62 + .02
                for j in range(m): f = j / (m - 1); x = sd * thick * (1 - u) * math.sin(math.pi * f); yy = r * 1.04 + h * (u ** .9) - .10; v.append((x, yy, cz + (f - .35) * ww)); q.append(u); rr.append(f * .42)
            o = 0 if sd > 0 else k * m
            for i in range(k - 1):
                for j in range(m - 1): a, b, c, d = o + i * m + j, o + i * m + j + 1, o + (i + 1) * m + j, o + (i + 1) * m + j + 1; t += [(a, c, b), (b, c, d)] if sd > 0 else [(a, b, c), (b, d, c)]
        v = np.array(v); t = np.array(t); nn = smooth_normals(v, t); nn = nn if (nn[:, 0] * v[:, 0]).sum() > 0 else -nn
        if (np.cross(v[t[0][1]] - v[t[0][0]], v[t[0][2]] - v[t[0][0]])[0]) < 0: t = t[:, ::-1]
        if side: c, s0 = math.cos(side), math.sin(side); rot = np.array([[c, -s0, 0], [s0, c, 0], [0, 0, 1]]); v = v @ rot.T; nn = nn @ rot.T
        b, wt = bones(np.full(len(v), z)); M.add(v, nn, .55 + .45 * np.array(q), np.array(q), 5, b, wt, rr, t)
    z = .3; i = 0
    while z < L - 2.0: g = float(girth(z)); blade(z, g * (.62 + .30 * math.sin(i * .9) ** 2), g * .95, .85); z += .62 + .22 * g; i += 1
    for z, sg in ((3.2, 1), (3.2, -1)): blade(z, 2.0, 1.5, 1.05, -sg * 1.95)
    for sg in (.42, -.42): blade(L - 2.2, 2.1, 1.8, 1.1, sg)
    M.part()
    # head: a long wedge, broad cheeks, a kind heavy brow
    H = lambda x, y, z: (x, y + .12, z); c = Clay()
    c.ell(0, .3, H(0, .05, -.55), (.92, .72, 1.05)).ell(0, .35, H(0, .02, -1.65), (.70, .46, 1.05)).ell(0, .25, H(0, -.02, -2.75), (.52, .33, .72)).ell(0, .16, H(0, .12, -3.10), (.34, .22, .34)).cone(0, .22, H(.50, .46, -1.75), H(.74, .52, -.75), .15, .24).ell(0, .25, H(.74, -.12, -.35), (.34, .44, .72)).cone(0, .16, H(.52, -.16, -2.6), H(.72, -.20, -.9), .15, .18)
    c.ell(0, .08, H(.76, .26, -1.32), (.24, .30, .34), 1).ell(0, .05, H(.20, .30, -3.30), (.07, .07, .13), 1)
    X = sides(steps([(0, 1.4, .085)])); Y = steps([(-.75, 1.2, .080)]); Z = steps([(-3.8, .75, .095)]); V, T, N, A, B, W = melt(c, X, Y, Z, n, right, .10, 2.6); B[:] = 0; W[:] = (1, 0, 0, 0); under = (N[:, 1] < -.55) & (V[:, 2] < -.6) & (np.abs(V[:, 0]) < .55); mat = np.where(under[T].all(1), 4, 0); lip = np.clip((.10 - V[:, 1]) / .16, 0, 1) * np.clip((-.2 - V[:, 2]) / .5, 0, 1)
    for m in (0, 4): t = T[mat == m]; u, inv = np.unique(t, return_inverse=True); M.add(V[u], N[u], A[u], .95 * lip[u], m, B[u], W[u], V[u][:, 2] / 4, inv.reshape(-1, 3))
    c = Clay(); c.ell(1, .2, H(0, -.44, -.75), (.80, .30, .95)).ell(1, .3, H(0, -.40, -1.9), (.58, .20, .95)).ell(1, .2, H(0, -.38, -2.75), (.42, .16, .60)); X = sides(steps([(0, 1.2, .095)])); Y = steps([(-.75, .15, .075)]); Z = steps([(-3.6, .4, .11)]); V, T, N, A, B, W = melt(c, X, Y, Z, n, right, .10, 2.6); B[:] = 0; B[:, 0] = 1; W[:] = (1, 0, 0, 0); top = (N[:, 1] > .55) & (V[:, 2] < -.5) & (np.abs(V[:, 0]) < .55); mat = np.where(top[T].all(1), 4, 0)
    for m in (0, 4): t = T[mat == m]; u, inv = np.unique(t, return_inverse=True); M.add(V[u], N[u], A[u], .95, m, B[u], W[u], V[u][:, 2] / 4, inv.reshape(-1, 3))
    # coral antlers, whiskers, cheek fins
    def horn(pts, r, bone=0, mat=11, k=14, seg=8, pw=.7):
        uu = np.linspace(0, 1, k); V, N, T = tube(bezier(pts, k), r * (1 - uu) ** pw + .012, seg); al = np.concatenate([np.repeat(uu, seg), [1.]])
        for sg in (1, -1): v, nn, t = flip(V, N, T, sg); put(M, v, nn, t, bone, mat, .6 + .4 * np.clip(al * 3, 0, 1), al, al)
    horn([(.42, .72, -.55), (.62, 1.25, -.10), (.78, 1.75, .55), (.98, 2.05, 1.35)], .17, pw=.55); horn([(.62, 1.22, -.06), (.92, 1.66, -.22), (1.12, 2.02, -.46)], .088); horn([(.76, 1.66, .44), (.58, 2.12, .55), (.46, 2.45, .82)], .09); horn([(.84, 1.84, .80), (1.20, 2.10, .72), (1.44, 2.42, .95)], .085)
    horn([(.36, -.02, -3.05), (.95, -.25, -2.95), (1.30, -.95, -2.25), (1.20, -1.65, -1.35)], .065, 0, 1, 18, 7, .55)
    M.part()
    for sg in (1, -1): V, N, T = ball((.70 * sg, .38, -1.32), .29, 16, 22); put(M, V, N, T, 0, 2)
    M.part(); M.write("serpent.bin", js, par, 46.0)

# ------------------------------------------------------------------ the storm owl
def owl():
    """Spread wings along x. Bones: 0 body, 1 head, 2 tail, 3 leg, 4 foot, 5 arm, 6 forearm, 7 hand, 8..11 feather groups; left +9 from 3."""
    M = Model(); n = 21; PER = 9; js = np.zeros((n, 3)); par = np.zeros(n, int); par[0] = -1
    js[1] = (0, .62, -1.75); js[2] = (0, .05, 2.05); J = {3: (.55, -.95, .75), 4: (.62, -1.85, .60), 5: (.95, .62, -.85), 6: (2.75, .92, -.10), 7: (4.55, 1.02, -.95), 8: (1.6, .72, -.1), 9: (3.5, .95, -.4), 10: (4.85, 1.02, -.85), 11: (5.35, 1.02, -.75)}; P = {3: 0, 4: 3, 5: 0, 6: 5, 7: 6, 8: 5, 9: 6, 10: 7, 11: 7}
    for b, p in J.items(): js[b] = p; js[b + PER] = (-p[0], p[1], p[2]); par[b] = P[b]; par[b + PER] = P[b] + PER if P[b] else 0
    right = np.arange(n); right[3:12] += PER; far = 1.0
    along = lambda V: np.clip((V[:, 2] + 3.6) / 7.2, 0, 1) * .98
    c = Clay(); c.ell(0, .4, (0, 0, -.35), (1.28, 1.22, 1.60)).ell(0, .5, (0, -.10, .75), (1.02, .92, 1.45)).ell(0, .4, (0, -.02, 1.85), (.62, .48, .80)).ell(0, .5, (0, .42, -1.35), (1.02, .95, .75))
    c.cone(3, .30, (.52, -.70, .70), (.60, -1.62, .62), .46, .30).cone(4, .15, (.60, -1.60, .62), (.62, -1.98, .52), .28, .22)
    c.cone(5, .35, (.80, .55, -.80), js[6], .56, .34).cone(6, .22, js[6], js[7], .33, .24).cone(7, .16, js[7], (5.75, 1.0, -.72), .23, .08)
    X = sides(steps([(0, 1.6, .105), (1.6, 6.1, .125)])); Y = steps([(-2.4, 1.7, .10)]); Z = steps([(-2.4, 3.0, .11)]); V, T, N, A, B, W = melt(c, X, Y, Z, n, right, .14, 3.0); M.add(V, N, A, 0.0, 14, B, W, along(V), T)
    # head: round, a pale disc hollowed around each eye, two ear tufts
    h = np.array([0, .78, -2.35]); H = lambda x, y, z: tuple(h + np.array([x, y, z])); c = Clay(); c.ell(1, .3, H(0, 0, 0), (1.18, 1.08, 1.02)).ell(1, .3, H(0, -.35, .30), (1.05, .90, .95)).ell(1, .12, H(.47, .02, -.70), (.62, .70, .34)).cone(1, .16, H(.12, .20, -1.0), H(.66, .62, -.78), .13, .15).ell(1, .12, H(0, -.12, -.94), (.20, .42, .22)).ell(1, .10, H(.46, .05, -1.10), (.36, .36, .26), 1)
    X = sides(steps([(0, 1.5, .075)])); Y = steps([(-.75, 2.1, .078)]); Z = steps([(-3.75, -1.0, .078)]); V, T, N, A, B, W = melt(c, X, Y, Z, n, right, .10, 2.4); B[:] = 0; B[:, 0] = 1; W[:] = (1, 0, 0, 0); q = np.minimum(np.hypot((np.abs(V[:, 0]) - .46) / .74, (V[:, 1] - h[1] + .02) / .86), 9); q = np.where(V[:, 2] < h[2] - .45, q, 9.0); tint = np.where(q < 1.0, .80, 0.0) + np.clip(1.25 - np.abs(q - 1.0) / .13, 0, 1) * np.where(q < 1, .19, .97); M.add(V, N, A, np.clip(tint, 0, 1), 14, B, W, along(V), T)
    for sg in (1, -1):
        for a0, ln, w0 in ((0, 1.15, .22), (.16, .85, .17)):
            uu = np.linspace(0, 1, 12); V, N, T = tube(bezier([h + (.62 + a0, .72, -.55), h + (.86 + a0, 1.02, -.42), h + (1.05 + a0 * 1.4, 1.05 + ln * .5, .02)], 12), w0 * np.sin(math.pi * (.18 + .82 * uu)) ** .8 + .012, 9, .55); v, nn, t = flip(V, N, T, sg); al = np.concatenate([np.repeat(uu, 9), [1.]]); put(M, v, nn, t, 1, 14, .8, 1.0, along(v))
    # beak, talons
    uu = np.linspace(0, 1, 12); V, N, T = tube(bezier([h + (0, .02, -1.02), h + (0, -.10, -1.30), h + (0, -.36, -1.36), h + (0, -.60, -1.24)], 12), .19 * (1 - uu) ** .6 + .015, 12, .72); al = np.concatenate([np.repeat(uu, 12), [1.]]); put(M, V, N, T, 1, 1, .8, .25 + .3 * (1 - al), al)
    for sg in (1, -1):
        for x, z0, z1 in ((-.24, .30, -.42), (0, .26, -.56), (.24, .30, -.40), (0, .66, 1.05)):
            uu = np.linspace(0, 1, 12); f = js[4] + (0, -.10, 0); V, N, T = tube(bezier([f + (x * .4, 0, z0 - .50), f + (x, -.16, (z0 + z1) / 2 - .30), f + (x * 1.15, -.22, z1 - .15), f + (x * 1.2, -.52, z1 - .22)], 12), .135 * (1 - uu ** 2) ** .7 + .012, 9); al = np.concatenate([np.repeat(uu, 9), [1.]]); v, nn, t = flip(V, N, T, sg); put(M, v, nn, t, 4 if sg > 0 else 4 + PER, 1, .75, np.where(al < .6, .85, .15), al)
    M.part()
    for sg in (1, -1): V, N, T = ball(h + (.44 * sg, .05, -.90), .315, 18, 26); put(M, V, N, T, 1, 15)
    M.part(); idn = [0]
    # feathers: root, direction, length, width, droop
    def feather(root, d, ln, w, bone, kind, up=0.0, droop=.10, curl=0.0, nup=(0, 1, 0)):
        root = np.array(root, float); d = np.array(d, float); d /= np.linalg.norm(d); s = np.cross(d, nup); s /= np.linalg.norm(s); nn = np.cross(s, d); k = 10; v = []; al = []; ac = []; ident = (idn[0] % 5) * 3 + kind; idn[0] += 1
        for i in range(k):
            u = i / (k - 1); ww = w * (min(1, .30 + u * 4.0)) * (1 - max(0, (u - .72) / .28) ** 2.4 * .93); p = root + d * ln * u + s * curl * ln * u * u - nn * droop * ln * u * u + nn * up
            for f in (-1, -.5, 0, .5, 1): v.append(p + s * f * ww * .5 - nn * abs(f) ** 1.5 * w * .10); al.append(ident + .02 + .95 * u); ac.append(f * .5 + .5)
        t = [x for i in range(k - 1) for j in range(4) for x in ((i * 5 + j, i * 5 + j + 1, i * 5 + j + 5), (i * 5 + j + 1, i * 5 + j + 6, i * 5 + j + 5))]; v = np.array(v); t = np.array(t); no = smooth_normals(v, t); no = no if (no @ nn).sum() > 0 else -no
        for sg in (1, -1):
            V, N, T = (v, no, t) if sg > 0 else (v * (-1, 1, 1), no * (-1, 1, 1), t[:, ::-1]); aa = np.tile([.72, .92, 1, .92, .72], k) * np.repeat(np.linspace(.62, 1, k), 5)
            if bone < 3: B, W = one(len(V), bone)
            else: a, b, f = (bone if isinstance(bone, tuple) else (bone, bone, 0.0)); o = 0 if sg > 0 else PER; B = np.zeros((len(V), 4), int); W = np.zeros((len(V), 4)); B[:, 0] = a + o; B[:, 1] = b + o; W[:, 0] = 1 - f; W[:, 1] = f
            M.add(V, N, aa, ac, 13, B, W, al, T)
            if bone == 2 and abs(root[0]) < 1e-6: break
    arm = [np.array(js[5]), np.array(js[6]), np.array(js[7]), np.array((5.75, 1.0, -.72))]
    # primaries fan out from the hand, secondaries hang from the forearm, tertials close the gap to the body
    for i in range(10): u = i / 9; a = math.radians(8 + 74 * u ** .9); r = arm[3] * (1 - u) + arm[2] * u; feather(r, (math.cos(a), .03, math.sin(a)), 3.55 - .75 * abs(u - .25) - .55 * u, .56, 11 if i < 4 else 10, 2, up=-.012 * i, droop=-.05, curl=.05)
    for i in range(12): u = i / 11; r = arm[2] * (1 - u) + arm[1] * u; a = math.radians(83 + 9 * u); feather(r, (math.cos(a), .0, math.sin(a)), 2.70 - .10 * u, .58, 9, 2, up=-.13 - .012 * i, droop=.06)
    for i in range(8): u = i / 7; r = arm[1] * (1 - u) + (arm[0] + (0, 0, .1)) * u; a = math.radians(92 + 10 * u); feather(r, (math.cos(a), -.03, math.sin(a)), 2.60 - .35 * u, .60, 8, 1, up=-.27 - .012 * i, droop=.08)
    # coverts, three rows above and one below
    line = lambda u: (arm[3] * (1 - u * 5) + arm[2] * u * 5) if u < .2 else (arm[2] * (1 - (u - .2) / .4) + arm[1] * (u - .2) / .4) if u < .6 else (arm[1] * (1 - (u - .6) / .4) + arm[0] * (u - .6) / .4)
    grp = lambda u: 10 if u < .2 else 9 if u < .6 else 8
    for row, (ln, w, y0, m) in enumerate(((1.65, .46, .10, 26), (1.10, .38, .20, 28), (.66, .32, .28, 30))):
        for i in range(m): u = (i + .5 * (row % 2)) / m; a = math.radians(30 + 62 * min(1, u / .28)); r = line(min(u, .999)); feather(r + (0, 0, -.12), (math.cos(a), -.04 - .05 * row, math.sin(a)), ln * (.80 + .3 * math.sin(math.pi * min(1, u + .1))), w, grp(u), 1 if row == 0 else 0, up=y0 - .003 * i, droop=.13)
    for i in range(24): u = i / 24; a = math.radians(28 + 64 * min(1, u / .28)); r = line(u); feather(r + (0, 0, -.05), (math.cos(a), -.02, math.sin(a)), 1.25, .44, grp(u), 0, up=-.34 - .002 * i, droop=-.06)
    # tail
    for i in range(6): a = math.radians(4 + 40 * i / 5) if i else 0.0; feather((.10 * i, .06 - .025 * i, 2.0), (math.sin(a), -.10, math.cos(a)), 2.35 - .10 * i, .62, 2, 2, droop=.08)
    for i in range(4): a = math.radians(3 + 34 * i / 3) if i else 0.0; feather((.14 * i, .20 - .03 * i, 1.75), (math.sin(a), -.12, math.cos(a)), 1.15, .50, 2, 0, droop=.12)
    M.part(); M.write("owl.bin", js, par, 10.0)

if __name__ == "__main__":
    os.makedirs(D.OUT, exist_ok=True); tortoise(); serpent(); owl()
