# -*- coding: utf-8 -*-
"""Sculpts the dragon, its rider and the sky whale (distance fields: no downloaded model) and writes the model files read by the game.
Head towards -z, y up, x to the right. Usage: python scripts/make_dragon_model.py [out folder]"""
import sys, os, struct, math
import numpy as np
from numba import njit, prange

OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "assets", "dragon")

# ------------------------------------------------------------------ fields
ELL, CONE = 0, 1
class Clay:
    """A list of shapes melted together. op: 0 add, 1 carve. Only the right side is described, the other one is mirrored."""
    def __init__(s): s.p = []
    def ell(s, bone, k, c, r, op=0, tilt=0.0): s.p.append([ELL, bone, k, op, *c, *r, tilt, 0]); return s
    def cone(s, bone, k, a, b, r0, r1, op=0): s.p.append([CONE, bone, k, op, *a, *b, r0, r1]); return s
    def chain(s, bones, k, pts, rad):
        for i in range(len(pts) - 1): s.cone(bones[min(i, len(bones) - 1)], k, pts[i], pts[i + 1], rad[i], rad[i + 1])
        return s
    def arr(s): return np.array([list(map(float, q)) for q in s.p])

@njit(cache=True, fastmath=True)
def prim(q, x, y, z):
    if q[0] == 0:
        px, py, pz = x - q[4], y - q[5], z - q[6]; c, n = math.cos(q[10]), math.sin(q[10]); py, pz = c * py - n * pz, n * py + c * pz
        a, b, d = px / q[7], py / q[8], pz / q[9]; k0 = math.sqrt(a * a + b * b + d * d); a /= q[7]; b /= q[8]; d /= q[9]
        return k0 * (k0 - 1.0) / (math.sqrt(a * a + b * b + d * d) + 1e-9)
    ax, ay, az = q[4], q[5], q[6]; bx, by, bz = q[7] - ax, q[8] - ay, q[9] - az; px, py, pz = x - ax, y - ay, z - az
    h = (px * bx + py * by + pz * bz) / (bx * bx + by * by + bz * bz + 1e-12); h = min(1.0, max(0.0, h)); dx, dy, dz = px - h * bx, py - h * by, pz - h * bz
    return math.sqrt(dx * dx + dy * dy + dz * dz) - (q[10] + (q[11] - q[10]) * h)

@njit(cache=True, fastmath=True)
def field(P, x, y, z, cut):
    x = abs(x); d = 1e9
    for i in range(P.shape[0]):
        q = P[i]; e = prim(q, x, y, z); k = q[2]
        if q[3] == 0:
            h = max(k - abs(d - e), 0.0); d = min(d, e) - h * h * 0.25 / k
        else:
            e = -e; h = max(k - abs(d - e), 0.0); d = max(d, e) + h * h * 0.25 / k
    if cut != 0.0:      # the mouth: upper head (+1) or jaw (-1)
        m = MOUTH_Y + (z - MOUTH_Z) * MOUTH_S - 0.018 * math.exp(-((z + 4.02) / 0.10) ** 2)
        e = (m - y) if cut > 0 else (y - m + 0.010)
        if z < MOUTH_Z + 0.02 or cut < 0:
            k = 0.022; h = max(k - abs(d - e), 0.0); d = max(d, e) + h * h * 0.25 / k
    return d

@njit(parallel=True, cache=True, fastmath=True)
def grid(P, X, Y, Z, cut):
    v = np.empty((len(Z), len(Y), len(X)), np.float32)
    for k in prange(len(Z)):
        for j in range(len(Y)):
            for i in range(len(X)): v[k, j, i] = field(P, X[i], Y[j], Z[k], cut)
    return v

@njit(cache=True, fastmath=True)
def slope(P, x, y, z, cut):
    e = 0.004; a = field(P, x + e, y - e, z - e, cut); b = field(P, x - e, y - e, z + e, cut); c = field(P, x - e, y + e, z - e, cut); d = field(P, x + e, y + e, z + e, cut)
    gx, gy, gz = a - b - c + d, -a - b + c + d, -a + b - c + d; l = 1.0 / (math.sqrt(gx * gx + gy * gy + gz * gz) + 1e-12); return gx * l, gy * l, gz * l

@njit(cache=True, fastmath=True)
def net(P, v, X, Y, Z, cut):
    """Surface nets on an uneven grid: one vertex per crossed cell, pulled onto the surface."""
    nz, ny, nx = v.shape; ids = -np.ones((nz, ny, nx), np.int32); pts = []; ix = []
    for k in range(nz - 1):
        for j in range(ny - 1):
            for i in range(nx - 1):
                ins = 0
                for c in range(8):
                    if v[k + (c >> 2), j + ((c >> 1) & 1), i + (c & 1)] < 0: ins += 1
                if ins == 0 or ins == 8: continue
                sx = sy = sz = 0.0; n = 0
                for ax in range(3):
                    for q in range(4):
                        a = q & 1; b = q >> 1; i0 = 0 if ax == 0 else a; j0 = 0 if ax == 1 else (a if ax == 0 else b); k0 = 0 if ax == 2 else b
                        d0 = v[k + k0, j + j0, i + i0]; d1 = v[k + k0 + (ax == 2), j + j0 + (ax == 1), i + i0 + (ax == 0)]
                        if (d0 < 0) == (d1 < 0): continue
                        t = d0 / (d0 - d1); n += 1; sx += i0 + (t if ax == 0 else 0); sy += j0 + (t if ax == 1 else 0); sz += k0 + (t if ax == 2 else 0)
                x = X[i] + (X[i + 1] - X[i]) * sx / n; y = Y[j] + (Y[j + 1] - Y[j]) * sy / n; z = Z[k] + (Z[k + 1] - Z[k]) * sz / n; lim = 0.6 * min(X[i + 1] - X[i], Y[j + 1] - Y[j])
                for r in range(3):
                    d = min(lim, max(-lim, field(P, x, y, z, cut))); g = slope(P, x, y, z, cut); x -= g[0] * d * 0.9; y -= g[1] * d * 0.9; z -= g[2] * d * 0.9
                ids[k, j, i] = len(pts); pts.append((x, y, z))
    for k in range(1, nz - 1):
        for j in range(1, ny - 1):
            for i in range(1, nx - 1):
                s = v[k, j, i] < 0
                for ax in range(3):
                    if ax == 0: t = v[k, j, i + 1] < 0; q = (ids[k - 1, j - 1, i], ids[k - 1, j, i], ids[k, j, i], ids[k, j - 1, i])
                    elif ax == 1: t = v[k, j + 1, i] < 0; q = (ids[k - 1, j, i - 1], ids[k, j, i - 1], ids[k, j, i], ids[k - 1, j, i])
                    else: t = v[k + 1, j, i] < 0; q = (ids[k, j - 1, i - 1], ids[k, j - 1, i], ids[k, j, i], ids[k, j, i - 1])
                    if s == t or min(q) < 0: continue
                    if s: ix.append((q[0], q[2], q[1])); ix.append((q[0], q[3], q[2]))
                    else: ix.append((q[0], q[1], q[2])); ix.append((q[0], q[2], q[3]))
    return pts, ix

@njit(cache=True, fastmath=True)
def finish(P, V, cut, nb, right, tau):
    """Normal, hollows and bones of every vertex."""
    n = len(V); N = np.empty((n, 3)); A = np.empty(n); B = np.zeros((n, 4), np.int32); W = np.zeros((n, 4))
    for i in range(n):
        x, y, z = V[i]; g = slope(P, x, y, z, cut); N[i] = g; a = 0.0; w = 1.0
        for s in range(1, 7): h = 0.022 * s * s * 0.55 + 0.012; a += w * max(0.0, h - field(P, x + g[0] * h, y + g[1] * h, z + g[2] * h, 0.0 if cut == 0 else cut)) / h; w *= 0.80
        A[i] = max(0.0, 1.0 - a * 0.36); acc = np.zeros(nb); near = 1e9
        for q in P:
            if q[3] == 0: near = min(near, prim(q, abs(x), y, z))
        for q in P:
            if q[3] == 0:
                d = prim(q, abs(x), y, z) - near
                if d < 0.6: b = int(q[1]); acc[right[b] if x < 0 else b] += math.exp(-d / tau)
        t = 0.0
        for k in range(4): b = int(np.argmax(acc)); B[i, k] = b; W[i, k] = acc[b]; t += acc[b]; acc[b] = 0.0
        W[i] /= t
    return N, A, B, W

def steps(spec):
    """Uneven grid lines from (start, end, step) runs."""
    o = [spec[0][0]]
    for a, b, h in spec: n = max(1, round((b - a) / h)); o += list(a + (b - a) * (np.arange(n) + 1) / n)
    return np.array(o)
def sides(s): return np.concatenate([-s[::-1][:-1], s]) if s[0] == 0 else np.concatenate([-s[::-1], s])

# ------------------------------------------------------------------ the model being gathered
# materials: 0 scales, 1 horn, 2 eye, 3 membrane, 4 mouth, 5 cloth, 6 leather, 7 hair, 8 skin, 9 black, 10 brass, 11 scarf
class Model:
    def __init__(s): s.v = []; s.i = []; s.n = 0; s.parts = []
    def add(s, pos, nor, ao, belly, mat, B, W, along, tris):
        n = len(pos); s.v.append((np.asarray(pos, float), np.asarray(nor, float), np.broadcast_to(np.asarray(ao, float), n).copy(), np.broadcast_to(np.asarray(belly, float), n).copy(), np.full(n, mat), np.asarray(B, int), np.asarray(W, float), np.broadcast_to(np.asarray(along, float), n).copy())); s.i.append(np.asarray(tris, int) + s.n); s.n += n
    def part(s): s.parts.append(sum(len(t) for t in s.i) * 3)
    def write(s, name, joints, parent, scale):
        cat = lambda k: np.concatenate([v[k] for v in s.v]); P = cat(0); N = cat(1); ix = np.concatenate(s.i).astype(np.int64); L = np.linalg.norm(N, axis=1, keepdims=True); N = N / np.maximum(L, 1e-9)
        rec = np.zeros(len(P), dtype=[("p", "<i2", 3), ("s", "<i2"), ("n", "i1", 4), ("m", "u1", 4), ("b", "u1", 4), ("w", "u1", 4)])
        rec["p"] = np.round(P / scale * 32767); rec["s"] = np.round(np.clip(cat(7) / 16, -1, 1) * 32767); rec["n"][:, :3] = np.round(N * 127); rec["m"][:, 0] = np.clip(cat(3), 0, 1) * 255; rec["m"][:, 1] = np.clip(cat(2), 0, 1) * 255; rec["m"][:, 2] = cat(4) * 16
        B = cat(5); W = cat(6); w = np.round(W * 255).astype(int); w[:, 0] += 255 - w.sum(1); rec["b"] = B; rec["w"] = np.clip(w, 0, 255)
        with open(os.path.join(OUT, name), "wb") as f:
            f.write(struct.pack("<iiiif", len(P), ix.size, len(joints), len(s.parts), scale)); f.write(struct.pack("<%di" % len(s.parts), *s.parts)); f.write(np.asarray(parent, "<i4").tobytes()); f.write(np.asarray(joints, "<f4").tobytes()); f.write(rec.tobytes()); f.write(ix.astype("<u4" if len(P) > 65535 else "<u2").tobytes())
        print(name, len(P), "vertices", ix.size // 3, "triangles", os.path.getsize(os.path.join(OUT, name)) // 1024, "KB", "parts", s.parts)

def smooth_normals(P, T):
    n = np.zeros_like(P); f = np.cross(P[T[:, 1]] - P[T[:, 0]], P[T[:, 2]] - P[T[:, 0]])
    for k in range(3): np.add.at(n, T[:, k], f)
    return n / np.maximum(np.linalg.norm(n, axis=1, keepdims=True), 1e-12)
def bezier(pts, n):
    """Smooth line through points (Catmull-Rom)."""
    p = np.asarray(pts, float); p = np.vstack([2 * p[0] - p[1], p, 2 * p[-1] - p[-2]]); o = []
    for t in np.linspace(0, len(pts) - 1, n):
        i = min(int(t), len(pts) - 2); u = t - i; a, b, c, d = p[i], p[i + 1], p[i + 2], p[i + 3]; o.append(0.5 * (2 * b + (c - a) * u + (2 * a - 5 * b + 4 * c - d) * u * u + (3 * b - a - 3 * c + d) * u ** 3))
    return np.array(o)
def tube(pts, rad, seg, flat=1.0, up=(0, 1, 0), tip=True):
    """Tapered tube; flat < 1 squeezes it across `up` x direction (a blade)."""
    P = np.asarray(pts, float); R = np.asarray(rad, float); n = len(P); V = []; T = []; side = None
    for i in range(n):
        d = P[min(i + 1, n - 1)] - P[max(i - 1, 0)]; d /= np.linalg.norm(d) + 1e-12; s = np.cross(d, up) if side is None else side - d * np.dot(side, d); s /= np.linalg.norm(s) + 1e-12; side = s; u = np.cross(s, d)
        for j in range(seg): a = 2 * math.pi * j / seg; V.append(P[i] + s * math.cos(a) * R[i] * flat + u * math.sin(a) * R[i])
    for i in range(n - 1):
        for j in range(seg): a = i * seg + j; b = i * seg + (j + 1) % seg; T += [(a, b, a + seg), (b, b + seg, a + seg)]
    if tip: V.append(P[-1] + (P[-1] - P[-2]) * 0.3); q = len(V) - 1; T += [((n - 1) * seg + j, (n - 1) * seg + (j + 1) % seg, q) for j in range(seg)]
    V = np.array(V); T = np.array(T); return V, smooth_normals(V, T), T

# ------------------------------------------------------------------ skeleton of the dragon
HK = 1.28; HC = np.array([0, 1.10, -3.12])                         # the head of a young one: larger
def hd(x, y, z): return tuple(HC + (np.array([x, y, z]) - HC) * HK)
MOUTH_Z = float(hd(0, 0, -3.13)[2]); MOUTH_Y = float(hd(0, 0.985, 0)[1]); MOUTH_S = 0.035
CHEST, HIPS, NECK, HEAD, JAW, TAIL, SIDE, PER = 0, 1, 2, 7, 8, 9, 18, 18
W_ARM, W_FORE, W_HAND, W_F, F_UP, F_LOW, F_PAW, H_UP, H_LOW, H_PAW, EAR = 0, 1, 2, 3, 11, 12, 13, 14, 15, 16, 17
def R(b): return SIDE + b                                            # right side (x > 0); left = + PER
neck = [(0, .12, -1.10), (0, .33, -1.58), (0, .60, -1.98), (0, .85, -2.36), (0, 1.00, -2.76), (0, 1.10, -3.12)]
tail = [(0, .00, 1.35 + 0.0)] + [(0, .00 - 0.05 * math.sin(i * 0.5), 1.35 + 0.60 * i) for i in range(1, 10)]
SH, EL, WR = (.40, .40, -.72), (1.62, .66, -.18), (2.95, .74, -1.02)
TIPS = [(6.35, .66, -.10), (5.75, .52, 1.75), (4.25, .42, 2.70), (2.55, .36, 2.75)]
joints = np.zeros((SIDE + 2 * PER, 3)); parent = np.zeros(SIDE + 2 * PER, int)
joints[CHEST] = (0, .05, -.60); parent[CHEST] = -1; joints[HIPS] = (0, .05, .45); parent[HIPS] = CHEST
for i in range(5): joints[NECK + i] = neck[i]; parent[NECK + i] = CHEST if i == 0 else NECK + i - 1
joints[HEAD] = neck[5]; parent[HEAD] = NECK + 4; joints[JAW] = hd(0, .99, -3.10); parent[JAW] = HEAD
for i in range(9): joints[TAIL + i] = tail[i]; parent[TAIL + i] = HIPS if i == 0 else TAIL + i - 1
def J(b, p, par):
    joints[R(b)] = p; parent[R(b)] = par; joints[R(b) + PER] = (-p[0], p[1], p[2]); parent[R(b) + PER] = par + PER if par >= SIDE else par
J(W_ARM, SH, CHEST); J(W_FORE, EL, R(W_ARM)); J(W_HAND, WR, R(W_FORE))
def mid(a, b, u, dy=0.0, out=0.0): a, b = np.array(a), np.array(b); return a + (b - a) * u + np.array([0, dy, -out])
MIDS = [mid(WR, TIPS[k], 0.46, 0.10, (0.36, 0.10, -0.02, -0.10)[k]) for k in range(4)]
for k in range(4): J(W_F + 2 * k, WR, R(W_HAND)); J(W_F + 2 * k + 1, tuple(MIDS[k]), R(W_F + 2 * k))
FS, FE, FW, FT = (.40, -.26, -.98), (.60, -.66, -.62), (.52, -.80, -1.06), (.50, -.92, -1.34)
HS, HK2, HA, HT = (.36, -.10, .92), (.60, -.50, .62), (.50, -.52, 1.30), (.44, -.60, 1.78)
J(F_UP, FS, CHEST); J(F_LOW, FE, R(F_UP)); J(F_PAW, FW, R(F_LOW)); J(H_UP, HS, HIPS); J(H_LOW, HK2, R(H_UP)); J(H_PAW, HA, R(H_LOW)); J(EAR, hd(.165, 1.10, -2.98), HEAD)
right = np.arange(len(joints)); right[SIDE:SIDE + PER] += PER
# the child: larger than life so that it reads from afar; body, head, two arms, and a scarf in three pieces
RIDE = SIDE + 2 * PER; R_BODY, R_HEAD, R_ARM, L_ARM, SCARF = RIDE, RIDE + 1, RIDE + 2, RIDE + 3, RIDE + 4
RY, RZ, RK = .56, -.34, 1.26
def big(p): c = np.array([0, RY - .16, RZ]); return c + (np.asarray(p, float) - c) * RK
SCARF_AT = [(.045, RY + .455, RZ + .115), (.075, RY + .50, RZ + .36), (.085, RY + .515, RZ + .62), (.10, RY + .50, RZ + .92)]
joints = np.vstack([joints] + [big(p) for p in ((0, RY + .06, RZ + .02), (0, RY + .46, RZ - .02), (.135, RY + .325, RZ - .055), (-.135, RY + .325, RZ - .055), SCARF_AT[0], SCARF_AT[1], SCARF_AT[2])])
parent = np.concatenate([parent, [CHEST, R_BODY, R_BODY, R_BODY, R_BODY, SCARF, SCARF + 1]])

def along(P):
    """Distance along the back, 0 at the chest, negative towards the head."""
    line = np.array(neck[::-1] + [(0, .05, -.6), (0, .04, .4)] + tail); seg = np.linalg.norm(np.diff(line, axis=0), axis=1); c = np.concatenate([[0], np.cumsum(seg)]); best = np.full(len(P), 1e9); s = np.zeros(len(P)); at = np.zeros((len(P), 3))
    for i in range(len(seg)):
        a, b = line[i], line[i + 1]; h = np.clip(((P - a) @ (b - a)) / seg[i] ** 2, 0, 1); q = a + h[:, None] * (b - a); d = np.linalg.norm(P - q, axis=1); m = d < best; best = np.where(m, d, best); s = np.where(m, c[i] + h * seg[i], s); at = np.where(m[:, None], q, at)
    return s - c[6], at, best

def flesh():
    """The shapes of the body without its jaw, and those of the jaw."""
    c = Clay()
    # trunk
    c.ell(CHEST, .10, (0, -.04, -.72), (.50, .56, .82)).ell(CHEST, .25, (0, -.05, -.10), (.44, .47, .85)).ell(HIPS, .25, (0, .00, .72), (.38, .40, .78)).ell(HIPS, .22, (0, .02, 1.12), (.38, .38, .60))
    c.ell(CHEST, .16, (0, -.44, -.86), (.17, .20, .52)).ell(CHEST, .18, (.30, .30, -.62), (.30, .24, .46)).ell(CHEST, .15, (.31, -.20, -.86), (.27, .34, .42)).ell(HIPS, .14, (.30, .12, .92), (.20, .26, .44))
    c.cone(CHEST, .10, (0, .46, -.95), (0, .40, .10), .12, .09).cone(HIPS, .10, (0, .40, .10), (0, .32, 1.3), .09, .08); c.cone(CHEST, .14, (.36, .16, -.35), (.33, -.02, .35), .15, .10)
    # neck and tail
    nr = [.385, .315, .265, .235, .215, .205]
    for i in range(5): c.cone(NECK + i, .14, neck[i], neck[i + 1], nr[i], nr[i + 1])
    c.cone(NECK, .12, (0, -.10, -1.15), (0, .14, -1.62), .28, .20).cone(NECK + 1, .10, (.10, .30, -1.45), (.07, .72, -2.15), .16, .13)
    tr = [.38, .335, .285, .238, .195, .155, .118, .086, .058, .030]
    for i in range(9): c.cone(TAIL + i, .10, tail[i], tail[i + 1], tr[i], tr[i + 1])
    # head
    def e(b, k, p, r, op=0, tilt=0.0): c.ell(b, k, hd(*p), tuple(HK * q for q in r), op, tilt)
    def k_(b, k, p, q, r0, r1, op=0): c.cone(b, k, hd(*p), hd(*q), r0 * HK, r1 * HK, op)
    e(HEAD, .10, (0, 1.13, -3.17), (.175, .165, .24)); k_(HEAD, .09, (0, 1.085, -3.30), (0, 1.02, -3.74), .135, .088); e(HEAD, .05, (0, 1.035, -3.78), (.088, .062, .085)); k_(HEAD, .04, (0, 1.18, -3.26), (0, 1.085, -3.74), .055, .035)
    k_(HEAD, .035, (.070, 1.225, -3.44), (.150, 1.235, -3.12), .030, .046); e(HEAD, .06, (.135, 1.03, -3.10), (.075, .10, .15)); k_(HEAD, .04, (.105, 1.03, -3.20), (.070, 1.000, -3.72), .046, .030); k_(HEAD, .03, (.060, 1.085, -3.80), (.040, 1.10, -3.70), .026, .018)
    e(HEAD, .025, (.158, 1.150, -3.335), (.060, .055, .078), 1); e(HEAD, .015, (.052, 1.070, -3.855), (.016, .013, .026), 1, 0.5)
    jaw0 = len(c.p); e(JAW, .06, (0, .955, -3.16), (.120, .075, .17)); k_(JAW, .06, (0, .945, -3.20), (0, .930, -3.72), .092, .060); k_(JAW, .03, (.070, .955, -3.25), (.045, .945, -3.70), .045, .032); e(JAW, .04, (0, .905, -3.72), (.035, .035, .05))
    jaw1 = len(c.p)
    # legs
    U = R(F_UP); c.ell(U, .12, (.44, -.34, -.90), (.16, .25, .24)).cone(U, .08, FS, FE, .155, .098).cone(R(F_LOW), .05, FE, FW, .100, .060).ell(R(F_LOW), .05, (.585, -.70, -.76), (.080, .085, .17)).ell(R(F_PAW), .04, (.51, -.85, -1.16), (.085, .055, .12))
    U = R(H_UP); c.ell(U, .14, (.45, -.20, .86), (.23, .37, .42)).cone(U, .08, HS, HK2, .20, .115).cone(R(H_LOW), .05, HK2, HA, .118, .062).ell(R(H_LOW), .06, (.575, -.50, .82), (.095, .10, .22)).cone(R(H_PAW), .04, HA, HT, .064, .052).ell(R(H_PAW), .04, (.44, -.61, 1.70), (.080, .050, .13))
    # wing arms
    c.cone(R(W_ARM), .12, SH, EL, .175, .098).ell(R(W_ARM), .10, (.92, .56, -.50), (.36, .125, .15)).cone(R(W_FORE), .05, EL, WR, .104, .062).ell(R(W_FORE), .06, (2.02, .69, -.42), (.36, .085, .11), 0, 0).ell(R(W_HAND), .04, WR, (.10, .075, .10))
    P = c.arr(); return np.concatenate([P[:jaw0], P[jaw1:]]), P[jaw0:jaw1]

def dragon(kind=0):
    """kind 0: the child's dragon and its rider; 1: the ivory rival (feathered mane and tail); 2: the copper rival (curled horns, a ball at the tip of the tail)."""
    M = Model(); wide = 1.0 if kind == 0 else 1.40
    up, lo = flesh()
    q = wide; X = sides(steps([(0, .34, .026 * q), (.34, .75, .042 * q), (.75, 3.15, .065 * q)])); Y = steps([(-1.02, -.62, .036 * q), (-.62, .55, .046 * q), (.55, 1.02, .032 * q), (1.02, 1.50, .020 * q)]); Z = steps([(-4.22, -2.92, .025 * q), (-2.92, -1.2, .055 * q), (-1.2, 1.9, .060 * q), (1.9, 6.85, .095 * q)])
    pal = Clay()
    for part, cut in ((up, 1.0), (lo, -1.0)):
        zz = Z if cut > 0 else steps([(-4.1, -2.85, .020)]); xx = X if cut > 0 else sides(steps([(0, .26, .019)])); yy = Y if cut > 0 else steps([(.72, 1.08, .016)])
        v = grid(part, xx, yy, zz, cut); pts, ix = net(part, v, xx, yy, zz, cut); V = np.array(pts); T = np.array(ix) if kind == 0 else np.array(ix)[:, ::-1]; N, A, B, W = finish(part, V, cut, len(joints), right, .055)
        s, at, dist = along(V); rel = V - at; ang = rel[:, 1] / (np.linalg.norm(rel[:, :2], axis=1) + 1e-6); trunk = np.isin(B[:, 0], list(range(0, SIDE)))
        belly = np.where(trunk, np.clip((-ang - 0.28) / 0.40, 0, 1), 0); hz = V[:, 2] < hd(0, 0, -3.02)[2]; belly = np.where(hz, 0, belly); belly = np.where((V[:, 1] < hd(0, .955, 0)[1]) & hz, .95, belly)
        mouth = np.abs(V[:, 1] - (MOUTH_Y + (V[:, 2] - MOUTH_Z) * MOUTH_S)) < 0.022; inner = mouth & (np.abs(N[:, 1]) > .8) & (V[:, 2] < MOUTH_Z)
        for mat, sel in ((0, ~inner[T].all(1)), (4, inner[T].all(1))):
            if not sel.any(): continue
            t = T[sel]; u, inv = np.unique(t, return_inverse=True); M.add(V[u], N[u], A[u], belly[u], mat, B[u], W[u], s[u], inv.reshape(-1, 3))
    def rigid(V, N, T, bone, mat, ao=1.0, belly=0.0, al=None, mirror=True, vary=None):
        for sg in ((1, -1) if mirror else (1,)):
            b = right[bone] if sg < 0 else bone; p = V * (sg, 1, 1); n = N * (sg, 1, 1); t = T if sg > 0 else T[:, ::-1]; k = len(V); M.add(p, n, ao, belly, mat, np.tile([b, 0, 0, 0], (k, 1)), np.tile([1., 0, 0, 0], (k, 1)), along(p)[0] if al is None else al, t)
    # horns, cheek spikes, brow points
    def horn(bone, pts, r, seg=10, n=12, flat=1.0, mirror=True, base=0.35):
        p = bezier(pts, n); u = np.linspace(0, 1, n); V, N, T = tube(p, r * (1 - u) ** 0.72 + 0.004, seg, flat); al = np.concatenate([np.repeat(u, seg), [1.0]]); rigid(V, N, T, bone, 1, 0.45 + 0.55 * np.clip(al * 3, 0, 1), al, al, mirror)
    beamh = [hd(.095, 1.235, -3.10), hd(.165, 1.390, -2.96), hd(.265, 1.500, -2.74), hd(.345, 1.570, -2.46), hd(.355, 1.690, -2.22)]
    if kind == 1:
        horn(HEAD, [hd(.10, 1.225, -3.08), hd(.17, 1.36, -2.92), hd(.25, 1.44, -2.62), hd(.27, 1.46, -2.28), hd(.22, 1.53, -2.00)], .058 * HK, 10, 14); horn(HEAD, [hd(.155, 1.17, -2.98), hd(.245, 1.22, -2.82), hd(.30, 1.22, -2.62)], .034 * HK, 8, 8)
    elif kind == 2:
        horn(HEAD, [hd(.10, 1.21, -3.06), hd(.25, 1.34, -2.90), hd(.40, 1.32, -2.76), hd(.50, 1.16, -2.80), hd(.50, 1.02, -2.98), hd(.44, .98, -3.14)], .086 * HK, 12, 20); horn(HEAD, [hd(.06, 1.27, -3.18), hd(.08, 1.36, -3.10), hd(.09, 1.42, -2.98)], .032 * HK, 8, 6)
    else:
      horn(HEAD, beamh, .050 * HK, 12, 18); horn(HEAD, [hd(.150, 1.370, -2.98), hd(.150, 1.480, -3.02), hd(.175, 1.590, -2.98)], .030 * HK, 8, 8); horn(HEAD, [hd(.270, 1.500, -2.73), hd(.300, 1.620, -2.72), hd(.300, 1.745, -2.64)], .029 * HK, 8, 8); horn(HEAD, [hd(.335, 1.560, -2.50), hd(.430, 1.600, -2.42), hd(.500, 1.660, -2.30)], .024 * HK, 8, 8)
    horn(HEAD, [hd(0, 1.10, -3.72), hd(0, 1.165, -3.70), hd(0, 1.205, -3.655)], .026 * HK, 8, 6, 0.8, False)
    for (a, b, d, r) in (((.090, .955, -3.12), (.130, .905, -3.00), (.150, .885, -2.86), .024), ((.060, .925, -3.40), (.085, .885, -3.33), (.095, .868, -3.25), .017)): horn(JAW, [hd(*a), hd(*b), hd(*d)], r * HK, 7, 6)
    # crest along the back
    line = np.array(neck[::-1] + [(0, .05, -.6), (0, .04, .4)] + tail); seg = np.linalg.norm(np.diff(line, axis=0), axis=1); cu = np.concatenate([[0], np.cumsum(seg)]); s = .20
    while s < cu[-1] - .30:
        i = int(np.searchsorted(cu, s) - 1); q = line[i] + (line[i + 1] - line[i]) * (s - cu[i]) / seg[i]; d = (line[i + 1] - line[i]) / seg[i]; n = np.array([0, d[2], -d[1]]); n = n if n[1] > 0 else -n; y = 0.0
        for _ in range(60):
            if field(up, *(q + n * y), 1.0) > 0: break
            y += .012
        u = s / cu[-1]; big = (.40 * math.exp(-((u - .30) / .26) ** 2) + .13) * (1 - u ** 4 * .75); big *= .55 if -1.45 < q[2] < 0 else .62 if q[2] > .2 else 1.0           # shorter where the rider sits
        if kind == 0 and -.98 < q[2] < .16: s += .1; continue
        if kind == 1:                                                   # a mane of feathers lying in rows, gold at the tips
            L = (.50 * math.exp(-((u - .20) / .20) ** 2) + .17) * (1 - u ** 3 * .6); k = 7; uu = np.linspace(0, 1, k); al = np.concatenate([np.repeat(uu, 7), [1.0]]); bb = NECK + 4 - i if i < 5 else CHEST if i == 5 or (i == 6 and s - cu[6] < .5) else HIPS if i in (6, 7) else TAIL + i - 8
            for sd in (0, .55, 1.05, 1.5) if u < .40 else (0, .6):
                m = np.array([math.sin(sd), n[1] * math.cos(sd), n[2] * math.cos(sd)]); y = 0.0
                for _ in range(60):
                    if field(up, *(q + m * y), 1.0) > 0: break
                    y += .012
                l = L * (1 - .22 * sd); o = q + m * (y - .03); V, N, T = tube(bezier([o, o + d * l * .45 + m * l * .30, o + d * l * 1.05 + m * l * .34], k), (np.sin(np.pi * np.clip(uu * .90 + .08, 0, 1) ** .8) * l * .24 + .004), 7, .22, up=tuple(np.cross(d, m) + 1e-6)); rigid(V, N, T, bb, 1, .45 + .55 * np.clip(al * 2, 0, 1), np.clip(al * 1.1 - .1, 0, 1) if sd < 1 else al * .5, al, sd > 0)
            s += .10 + L * .34; continue
        if kind == 2: big *= 1.0 if u < .4 else 1.35
        k = 9; uu = np.linspace(0, 1, k); L = big * (1.55 if u < .34 else 1.0); wd = np.sin(np.pi * np.clip(uu * .93 + .06, 0, 1) ** .72) * L * .30 + .004; V, N, T = tube(bezier([q + n * (y - .05), q + n * (y + L * .42) + d * L * .16, q + n * (y + L * .72) + d * L * .56, q + n * (y + L * .84) + d * L * 1.05], k), wd, 8, .30, up=tuple(d)); al = np.concatenate([np.repeat(uu, 8), [1.0]])
        bb = NECK + 4 - i if i < 5 else CHEST if i == 5 else HIPS if i in (6, 7) else TAIL + i - 8; bb = CHEST if i == 6 and s - cu[6] < .5 else bb; rigid(V, N, T, bb, 1, .5 + .5 * np.clip(al * 2.5, 0, 1), al * .9, al, False); s += .13 + big * .62
    # claws
    for paw, tip, f in ((R(F_PAW), FT, -1), (R(H_PAW), HT, 1)):
        for j in (-1, 0, 1): a = np.array(tip) + (j * .058, .035, -.10 * f + abs(j) * .03 * -f); horn(paw, [a, a + (j * .012, -.005, .11 * f), a + (j * .016, -.055, .18 * f)], .030, 7, 6)
    horn(R(W_HAND), [np.array(WR) + (.02, .02, -.04), np.array(WR) + (.10, .10, -.20), np.array(WR) + (.20, .08, -.32)], .040, 8, 8)
    # teeth, tongue
    for z, r, l in ((-3.80, .010, .040), (-3.70, .013, .055), (-3.58, .009, .034), (-3.48, .008, .030)): x = .070 + (-3.70 - z) * -.10; a = np.array(hd(x, .990, z)); horn(HEAD, [a + (0, .02, 0), a - (0, l * .5 * HK, 0), a - (0.004, l * HK, -.012)], r * HK, 6, 5)
    M.part()
    # eyes
    lat, lon = 14, 20; vv = []; tt = []
    for i in range(lat + 1):
        for j in range(lon + 1): a = math.pi * i / lat; b = 2 * math.pi * j / lon; vv.append((math.sin(a) * math.cos(b), math.cos(a), math.sin(a) * math.sin(b)))
    for i in range(lat):
        for j in range(lon): a = i * (lon + 1) + j; tt += [(a, a + 1, a + lon + 1), (a + 1, a + lon + 2, a + lon + 1)]
    S = np.array(vv); T = np.array(tt); ec = np.array(hd(.118, 1.148, -3.335)); er = .057 * HK; gaze = np.array([.80, .14, -.58]); gaze /= np.linalg.norm(gaze); rigid(S * er + ec, S, T, HEAD, 2, 1.0, 0.0, np.arccos(np.clip(S @ gaze, -1, 1)))
    # lids: a slice of a slightly larger ball, closed by the program
    M.part()
    # ------------------------------------------------ wings
    def finger(k):
        a, m, t = np.array(WR), MIDS[k], np.array(TIPS[k]); return bezier([a, m, t], 15)
    F = [finger(k) for k in range(4)]
    for k in range(4):
        u = np.linspace(0, 1, 15); r = (.050 if k == 0 else .040) * (1 - u) ** .6 + .010 + .012 * np.exp(-((u - .46) / .05) ** 2); V, N, T = tube(F[k], r, 7); uu = np.concatenate([np.repeat(u, 7), [1.0]]); f = np.clip((uu - .38) / .16, 0, 1); f = f * f * (3 - 2 * f); hand = np.clip(1 - uu / .10, 0, 1) * .5
        for sg in (1, -1): o = 0 if sg > 0 else PER; M.add(V * (sg, 1, 1), N * (sg, 1, 1), 1.0, .35, 0, np.tile([R(W_F + 2 * k) + o, R(W_F + 2 * k + 1) + o, R(W_HAND) + o, 0], (len(V), 1)), np.stack([(1 - f) * (1 - hand), f * (1 - hand), hand, 0 * f], 1), uu, T if sg > 0 else T[:, ::-1])
        e = F[k][-1]; d = F[k][-1] - F[k][-2]; d /= np.linalg.norm(d)
        if k < 3: V, N, T = tube(bezier([e - d * .02, e + d * .10, e + d * .20 + (0, -.05, 0)], 5), np.array([.026, .022, .016, .010, .003]), 6); rigid(V, N, T, R(W_F + 2 * k + 1), 1, 1.0, .6, .5)
    M.part()
    def sheet(a, b, wa, wb, scallop, sag, nu=9, phase=0.0, end=1.0):
        """Skin stretched between two lines a and b (points along v), hollowed at its free edge."""
        nv = len(a); V = []; W = []; al = []; rim = []
        for i in range(nv):
            v = i / (nv - 1)
            for j in range(nu + 1):
                u = j / nu; bow = 4 * u * (1 - u); vv = v * (1 - scallop * bow * v ** 1.5); x = vv * (nv - 1); i0 = min(int(x), nv - 2); f = x - i0; pa = a[i0] + (a[i0 + 1] - a[i0]) * f; pb = b[i0] + (b[i0 + 1] - b[i0]) * f; p = pa + (pb - pa) * u; p = p + np.array([0, -sag * bow * math.sin(math.pi * min(1, .15 + .85 * v)), 0]); V.append(p)
                wt = {}
                for bl, k in ((wa(vv), 1 - u), (wb(vv), u)):
                    for bone, q in bl: wt[bone] = wt.get(bone, 0) + q * k
                W.append(sorted(wt.items(), key=lambda t: -t[1])[:4]); al.append(phase + u); rim.append(v)
        T = []
        for i in range(nv - 1):
            for j in range(nu): q = i * (nu + 1) + j; T += [(q, q + 1, q + nu + 1), (q + 1, q + nu + 2, q + nu + 1)]
        V = np.array(V); T = np.array(T); N = smooth_normals(V, T); N *= np.sign(N[:, 1:2] + 1e-9); Bi = np.zeros((len(V), 4), int); Wi = np.zeros((len(V), 4))
        for i, l in enumerate(W):
            t = sum(q for _, q in l)
            for j, (bone, q) in enumerate(l): Bi[i, j] = bone; Wi[i, j] = q / t
        for sg in (1, -1): M.add(V * (sg, 1, 1), N * (sg, 1, 1), 1.0, np.array(rim), 3, Bi if sg > 0 else right[Bi], Wi, np.array(al), T if sg > 0 else T[:, ::-1])
    def fw(k):
        def f(v): q = min(1, max(0, (v - .38) / .16)); q = q * q * (3 - 2 * q); h = .5 * max(0, 1 - v / .10); return [(R(W_F + 2 * k), (1 - q) * (1 - h)), (R(W_F + 2 * k + 1), q * (1 - h)), (R(W_HAND), h)]
        return f
    for k in range(3): sheet(F[k], F[k + 1], fw(k), fw(k + 1), (.20, .24, .22)[k], .10, 10, k)
    # from the last finger to the flank, hung from the arm
    nv = 15; arm = bezier([WR, EL, SH], nv); a = F[3]; hip = np.array((.27, .20, 1.45)); flank = bezier([SH, (.42, .34, .15), (.34, .26, .90), hip], nv)
    # the arm is the upper edge: a two-way sheet between the finger (outer side), the arm (front) and the flank (inner side)
    nu = 13; V = []; W = []; al = []; rim = []
    for i in range(nv):
        v = i / (nv - 1)
        for j in range(nu + 1):
            u = j / nu; bow = 4 * u * (1 - u); vv = v * (1 - .26 * bow * v ** 1.5); top = arm[0] * 0; x = u * (nv - 1); i0 = min(int(x), nv - 2); top = arm[i0] + (arm[i0 + 1] - arm[i0]) * (x - i0); y = vv * (nv - 1); j0 = min(int(y), nv - 2); fa = a[j0] + (a[j0 + 1] - a[j0]) * (y - j0); fl = flank[j0] + (flank[j0 + 1] - flank[j0]) * (y - j0)
            low = a[-1] + (hip - a[-1]) * u; p = (1 - u) * fa + u * fl + (1 - vv) * top + vv * low - ((1 - u) * (1 - vv) * a[0] + u * (1 - vv) * flank[0] + (1 - u) * vv * a[-1] + u * vv * hip); p = p + np.array([0, -.16 * bow * math.sin(math.pi * min(1, v)), 0]); V.append(p)
            e = min(1, max(0, (u - .42) / .16)); e = e * e * (3 - 2 * e); wt = {}
            for bone, q in fw(3)(vv): wt[bone] = wt.get(bone, 0) + q * (1 - u) * vv
            wt[R(W_FORE)] = (1 - vv) * (1 - e) + .30 * vv * bow * (1 - u); wt[R(W_ARM)] = (1 - vv) * e * (1 - max(0, u - .85) * 4) + .30 * vv * bow * u; wt[CHEST] = u * vv * (1 - vv) + (1 - vv) * max(0, u - .85) * 4 * e; wt[HIPS] = u * vv * vv
            W.append(sorted(wt.items(), key=lambda t: -t[1])[:4]); al.append(3 + u); rim.append(v)
    T = []
    for i in range(nv - 1):
        for j in range(nu): q = i * (nu + 1) + j; T += [(q, q + 1, q + nu + 1), (q + 1, q + nu + 2, q + nu + 1)]
    V = np.array(V); T = np.array(T); N = smooth_normals(V, T); N *= np.sign(N[:, 1:2] + 1e-9); Bi = np.zeros((len(V), 4), int); Wi = np.zeros((len(V), 4))
    for i, l in enumerate(W):
        t = sum(max(0, q) for _, q in l)
        for j, (bone, q) in enumerate(l): Bi[i, j] = bone; Wi[i, j] = max(0, q) / t
    for sg in (1, -1): M.add(V * (sg, 1, 1), N * (sg, 1, 1), 1.0, np.array(rim), 3, Bi if sg > 0 else right[Bi], Wi, np.array(al), T if sg > 0 else T[:, ::-1])
    # the small skin in front of the arm
    lead = bezier([np.array(SH) + (.06, .06, -.30), (1.55, .70, -.92), np.array(WR) + (-.02, .0, -.05)], 15); arm2 = bezier([SH, EL, WR], 15)
    def aw(v): e = min(1, max(0, (v - .42) / .16)); return [(R(W_ARM), 1 - e), (R(W_FORE), e)]
    sheet(arm2, lead, aw, lambda v: [(CHEST, max(0, 1 - v * 5) * .7), (R(W_ARM), max(0, 1 - v * 1.2)), (R(W_FORE), min(1, v * 1.2))], 0.0, .02, 4, 4.0)
    # ears: a fan of three rays
    rays = [bezier([hd(.150, 1.12, -3.00), hd(.250, 1.200, -2.86), hd(.350, 1.245, -2.68)], 8), bezier([hd(.155, 1.08, -2.99), hd(.275, 1.105, -2.83), hd(.390, 1.105, -2.63)], 8), bezier([hd(.150, 1.03, -3.00), hd(.250, 1.000, -2.86), hd(.330, .965, -2.72)], 8)]
    for k in range(2): sheet(rays[k], rays[k + 1], lambda v: [(R(EAR), 1.0)], lambda v: [(R(EAR), 1.0)], .22, .012, 5, 5.0 + k)
    # what the tail ends with
    if kind == 1:
        te = np.array(tail[9]); k = 11; uu = np.linspace(0, 1, k)
        for j, (ax, ay, l) in enumerate(((0, .10, 2.3), (.20, .04, 2.1), (.42, 0, 1.75), (.66, -.03, 1.35), (.95, -.05, .95))):
            d = np.array([math.sin(ax), ay, math.cos(ax)]); o = te + (0, .02 * j, -.9 + .10 * j); V, N, T = tube(bezier([o, o + d * l * .5 + (0, .05, 0), o + d * l], k), np.sin(np.pi * np.clip(uu * .92 + .06, 0, 1) ** .75) * l * .135 + .005, 8, .16, up=(1, 0, 0)); T = T; al = np.concatenate([np.repeat(uu, 8), [1.0]]); rigid(V, N, T, TAIL + 8, 1, .6 + .4 * np.clip(al * 2, 0, 1), al * .9 + .05, al, j > 0)
    elif kind == 2:
        te = np.array(tail[9]); lat, lon = 14, 20; T = np.array(tt); V = S * .34 + te + (0, 0, .16); rigid(V, S, T, TAIL + 8, 1, .8, .55, S[:, 1] * .2, False)
        for q in (0, 1, 2): a = 2 * math.pi * q / 3; o = te + (0, 0, -.10 - .001 * q); V, N, T = tube([o + (0, 0, -.12), o + (0, 0, .02)], [.17, .20], 14); rigid(V, N, T, TAIL + 8, 1, .7, .2, .5, False) if q == 0 else None
    te = np.array(tail[9]); out = bezier([te + (.0, 0, -1.25), te + (.42, .02, -.62), te + (.70, .03, .10), te + (1.02, .02, 1.15), te + (1.10, .0, 2.05)], 17); inn = bezier([te + (0, .01, -1.25), te + (.02, .02, -.55), te + (.06, .02, .02), te + (.52, .02, .72), te + (1.09, .0, 2.04)], 17)
    def tw(v): q = min(1, max(0, (v - .05) / .25)); return [(TAIL + 7, 1 - q), (TAIL + 8, q)]
    if kind == 0: sheet(inn, out, tw, tw, 0.0, -.012, 5, 7.0)
    tl = lambda k, r: tube(out if k else inn[:9], r * (1 - np.linspace(0, 1, 17 if k else 9)) ** .5 + .006, 6)
    M.part()
    for k in range(3): V, N, T = tube(rays[k], .017 * (1 - np.linspace(0, 1, 8)) ** .6 + .005, 6); rigid(V, N, T, R(EAR), 0, .9, .3)
    if kind == 0: V, N, T = tl(1, .022); rigid(V, N, T, TAIL + 8, 0, .95, .3); M.part(); rider(M)      # (the last part is the first rider: not drawn when another one flies)
    M.part(); M.write("dragon.bin" if kind == 0 else "rival%d.bin" % kind, joints, parent, 9.6)

def rider(M):
    """A child in a short travelling cloak, tousled hair, a long pale scarf. The saddle and the legs hold to the dragon, the rest moves."""
    y = RY; z = RZ
    def put(clay, mat, X, Y, Z, bel=0.0, al=0.0, bone=CHEST):
        P = clay.arr(); X = sides(X); v = grid(P, X, Y, Z, 0.0); pts, ix = net(P, v, X, Y, Z, 0.0); V = np.array(pts); N, A, B, W = finish(P, V, 0.0, 1, np.zeros(1, int), .1); Bi = np.zeros((len(V), 4), int); Bi[:, 0] = np.where(V[:, 0] >= 0, bone, bone + (1 if bone == R_ARM else 0)); M.add(big(V), N, .55 + .45 * A if mat == 7 else A, bel, mat, Bi, np.tile([1., 0, 0, 0], (len(V), 1)), (V[:, 1] - y) if al is None else al, np.array(ix))
    s5 = lambda a, b: steps([(a, b, .038)])
    # tunic and a short cloak lifted by the wind
    c = Clay(); c.cone(0, .06, (0, y + .10, z + .02), (0, y + .36, z - .02), .150, .115).cone(0, .05, (.08, y + .36, z - .02), (.155, y + .26, z - .10), .070, .060).cone(0, .05, (0, y + .40, z + .07), (0, y + .27, z + .30), .125, .110).cone(0, .06, (.05, y + .28, z + .28), (.08, y + .24, z + .66), .10, .035).cone(0, .04, (0, y + .41, z - .05), (0, y + .44, z + .02), .095, .090)
    put(c, 5, s5(0, .27), s5(y - .08, y + .60), s5(z - .22, z + .76), bone=R_BODY)
    # head: large, as a child's; ears, nose
    hy = y + .635; hz = z - .045; f = steps([(0, .17, .024)]); fy = steps([(hy - .20, hy + .22, .025)]); fz = steps([(hz - .24, hz + .22, .025)])
    c = Clay(); c.ell(0, .02, (0, hy, hz), (.128, .140, .135)).ell(0, .03, (0, hy - .055, hz - .045), (.098, .085, .095)).ell(0, .02, (.128, hy - .02, hz + .005), (.020, .034, .024)).ell(0, .02, (0, hy - .035, hz - .140), (.017, .015, .018)); put(c, 8, f, fy, fz, bone=R_HEAD)
    c = Clay(); c.ell(0, .012, (.048, hy - .002, hz - .130), (.0155, .024, .014)); put(c, 9, steps([(.02, .08, .010)]), steps([(hy - .04, hy + .04, .010)]), steps([(hz - .16, hz - .10, .010)]), bone=R_HEAD)
    # a small smile
    xs = np.linspace(-.036, .036, 9); q = np.stack([xs, hy - .098 + 14 * xs ** 2, hz - .045 - .097 * np.sqrt(np.clip(1 - ((.043 - 14 * xs ** 2) / .088) ** 2 - (xs / .098) ** 2, 0, 1))], 1); V, N, T = tube(q, np.array([.003, .006, .0068, .007, .007, .007, .0068, .006, .003]), 6); Bi = np.zeros((len(V), 4), int); Bi[:, 0] = R_HEAD; M.add(big(V), N, .8, 0.0, 4, Bi, np.tile([1., 0, 0, 0], (len(V), 1)), 0.0, T)
    # tousled hair
    c = Clay(); c.ell(0, .04, (0, hy + .040, hz + .030), (.150, .150, .150)); r = np.random.default_rng(3)
    for i in range(16): a = r.random() * 3.14 - 1.57; e = r.random() * 1.5 - .2; q = np.array([abs(math.sin(a)) * math.cos(e) * .150, math.sin(e) * .150 + .045, math.cos(a) * math.cos(e) * .150 + .035]); c.cone(0, .03, tuple(np.array([0, hy, hz]) + q * .8), tuple(np.array([0, hy, hz]) + q * 1.18 + (0, .012, .055)), .042, .012)
    c.ell(0, .03, (0, hy - .045, hz - .125), (.118, .098, .085), 1); put(c, 7, steps([(0, .24, .024)]), steps([(hy - .16, hy + .27, .025)]), steps([(hz - .19, hz + .28, .025)]), bone=R_HEAD)
    # the scarf: a thick round at the neck, then a long end in the wind
    c = Clay(); c.cone(0, .05, (0, y + .425, z - .125), (.115, y + .44, z - .02), .058, .056).cone(0, .05, (.115, y + .44, z - .02), (0, y + .475, z + .130), .058, .080); put(c, 11, steps([(0, .20, .026)]), steps([(y + .33, y + .59, .026)]), steps([(z - .21, z + .24, .026)]), bone=R_BODY)
    for sd, ln in ((1, 1.0), (-1, .70)):
        n = 25; u = np.linspace(0, 1, n); line = bezier([np.array(q) * (1, 1, 1) if sd > 0 else np.array(SCARF_AT[0]) + (np.array(q) - SCARF_AT[0]) * ln + (-.055 - .05 * k, -.035 * k, 0) for k, q in enumerate(SCARF_AT)], n)
        V, N, T = tube(line, .040 + .038 * u ** .7, 10, .24, up=(1, 0, 0), tip=False); q = np.repeat(u * 3 * (1 if sd > 0 else .8), 10); Bi = np.zeros((len(V), 4), int); Wi = np.zeros((len(V), 4)); k = np.clip(np.floor(q - .5).astype(int), 0, 1); f = np.clip(q - .5 - k, 0, 1); Bi[:, 0] = SCARF + k; Bi[:, 1] = SCARF + k + 1; Wi[:, 0] = 1 - f; Wi[:, 1] = f
        M.add(big(V), N, 1.0, np.repeat((u * 9 % 1.0 > .82).astype(float), 10), 11, Bi, Wi, np.repeat(u, 10), T)
    # arms to the handle, legs, small boots
    c = Clay(); c.cone(0, .02, (.155, y + .28, z - .08), (.185, y + .19, z - .20), .050, .042).cone(0, .02, (.185, y + .19, z - .20), (.085, y + .175, z - .335), .042, .034); put(c, 5, s5(0, .28), s5(y + .08, y + .40), s5(z - .42, z + .0), bone=R_ARM)
    c = Clay(); c.ell(0, .01, (.075, y + .175, z - .355), (.036, .032, .036)); put(c, 8, steps([(.02, .13, .018)]), steps([(y + .12, y + .23, .018)]), steps([(z - .41, z - .30, .018)]), bone=R_ARM)
    c = Clay(); c.cone(0, .04, (.09, y + .04, z - .02), (.27, y - .03, z - .17), .078, .064).cone(0, .04, (.27, y - .03, z - .17), (.355, y - .25, z - .06), .060, .048); put(c, 6, s5(0, .45), s5(y - .36, y + .14), s5(z - .28, z + .10))
    c = Clay(); c.cone(0, .04, (.352, y - .22, z - .07), (.375, y - .33, z - .04), .062, .058).ell(0, .03, (.378, y - .365, z - .085), (.052, .042, .092)); put(c, 6, steps([(.24, .48, .030)]), steps([(y - .44, y - .12, .030)]), steps([(z - .22, z + .06, .030)]), bel=1.0)
    # saddle: a high back, a front handle, a strap across the lap, stirrup straps
    c = Clay(); c.ell(0, .05, (0, y - .06, z + .02), (.26, .10, .38)).ell(0, .05, (0, y + .08, z + .22), (.19, .20, .060)).cone(0, .03, (0, y + .00, z - .34), (0, y + .15, z - .37), .055, .035).cone(0, .02, (0, y + .165, z - .37), (.12, y + .165, z - .365), .024, .024).cone(0, .03, (.26, y - .10, z), (.415, y - .36, z - .02), .050, .032).cone(0, .02, (.0, y + .165, z - .145), (.13, y + .10, z - .10), .024, .024).cone(0, .02, (.13, y + .10, z - .10), (.20, y - .02, z + .02), .024, .026); put(c, 6, s5(0, .50), s5(y - .46, y + .36), s5(z - .46, z + .48), bel=1.0)
    c = Clay(); c.ell(0, .01, (0, y + .175, z - .160), (.034, .030, .018)); put(c, 10, steps([(0, .06, .014)]), steps([(y + .13, y + .22, .014)]), steps([(z - .20, z - .12, .014)]))

def whale():
    """The whale of the clouds: long throat grooves, wide fins like sails."""
    M = Model(); js = np.zeros((9, 3)); par = [-1, 0, 1, 2, 3, 0, 0, 5, 6]; js[0] = (0, 0, -1.2); js[1] = (0, 0, 1.6); js[2] = (0, .05, 3.2); js[3] = (0, .1, 4.6); js[4] = (0, .12, 5.8); js[5] = (1.0, -.5, -1.6); js[6] = (-1.0, -.5, -1.6); js[7] = (2.6, -.8, -.6); js[8] = (-2.6, -.8, -.6)
    c = Clay(); c.ell(0, .3, (0, 0, -1.6), (1.28, 1.12, 2.7)).ell(0, .5, (0, -.38, -2.1), (1.12, .95, 2.1)).cone(0, .6, (0, .1, -.4), (0, .1, 1.8), 1.05, .82).cone(1, .4, (0, .1, 1.8), (0, .1, 3.3), .82, .50).cone(2, .3, (0, .1, 3.3), (0, .12, 4.7), .50, .25).cone(3, .2, (0, .12, 4.7), (0, .14, 5.8), .25, .13)
    c.cone(5, .25, (.9, -.55, -1.7), (2.5, -.8, -.7), .34, .20).cone(7, .15, (2.5, -.8, -.7), (3.9, -.75, .5), .20, .05).cone(5, .2, (1.0, -.6, -1.4), (2.4, -.8, -.2), .22, .12).cone(4, .15, (.1, .14, 5.75), (1.05, .18, 6.45), .15, .07).cone(4, .12, (.1, .14, 5.95), (.75, .17, 6.55), .13, .05).cone(4, .1, (1.05, .18, 6.45), (1.55, .2, 6.95), .07, .02).cone(1, .2, (0, .75, 1.7), (0, 1.12, 2.35), .16, .03).ell(0, .2, (.72, .02, -3.0), (.30, .24, .42))
    P = c.arr(); X = sides(steps([(0, 1.5, .11), (1.5, 4.1, .13)])); Y = steps([(-1.5, 1.4, .10)]); Z = steps([(-4.6, 7.2, .14)]); rt = np.array([0, 1, 2, 3, 4, 6, 6, 8, 8]); v = grid(P, X, Y, Z, 0.0); pts, ix = net(P, v, X, Y, Z, 0.0); V = np.array(pts); N, A, B, W = finish(P, V, 0.0, 9, rt, .22); belly = np.clip((-N[:, 1] - .05) / .5, 0, 1) * (np.abs(V[:, 0]) < 1.35)
    M.add(V, N, A, belly, 0, B, W, V[:, 2], np.array(ix)); M.part(); M.write("whale.bin", js, par, 8.0)

if __name__ == "__main__": os.makedirs(OUT, exist_ok=True); dragon(); dragon(1); dragon(2); whale()
