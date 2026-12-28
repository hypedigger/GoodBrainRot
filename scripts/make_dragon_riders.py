# -*- coding: utf-8 -*-
"""Sculpts the three riders of the dragon flight, their saddles and harness (distance fields and curved plates: no downloaded model).
1: the sky knight, 2: the rider of the north, 3: the rider of the runes. Same space as the dragon: head towards -z, y up, metres.
Usage: python scripts/make_dragon_riders.py [out folder] [numbers of the riders]"""
import sys, os, struct, math
import numpy as np
from numba import njit, prange
import make_dragon_model as D

OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "assets", "dragon")
WHO = [int(a) for a in sys.argv[2:]] or [3]          # 1 the knight of the sky, 2 the rider of the north, 3 the rune elf: the only one shipped
UP, _ = D.flesh()                                                     # the back of the dragon, on which everything is laid
V3 = lambda *a: np.array(a, float)
sm = lambda a, b, x: (lambda t: t * t * (3 - 2 * t))(np.clip((np.asarray(x, float) - a) / (b - a), 0, 1))
unit = lambda v: v / np.maximum(np.linalg.norm(v, axis=-1, keepdims=True), 1e-9)

# ------------------------------------------------------------------ bones: six of the dragon's own, then the rider's (see WingRider.kt)
CHEST, HIPS, NECK0, NECK1, WING_R, WING_L, TORSO, BUST, HEAD, ARM, FORE, HAND, ARM_L, FORE_L, HAND_L, TA, TB, C0, C1, GRIP, GRIP_L, NB = 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 19, 23, 28, 33, 34, 35
DRAGON = {D.CHEST: CHEST, D.HIPS: HIPS, D.NECK: NECK0, D.NECK + 1: NECK1, D.R(D.W_ARM): WING_R, D.R(D.W_ARM) + D.PER: WING_L}
MIR = np.arange(NB); MIR[[ARM, FORE, HAND, WING_R]] = [ARM_L, FORE_L, HAND_L, WING_L]; MIR[TA:TA + 4] = np.arange(TB, TB + 4)
PEL, SPI, NEK, HJ, HC = V3(0, .77, -.17), V3(0, .93, -.21), V3(0, 1.285, -.31), V3(0, 1.33, -.33), V3(0, 1.485, -.378)
SHO, ELB, WRI = V3(.200, 1.215, -.295), V3(.345, .985, -.41), V3(.125, .905, -.595)
HIP, KNEE, ANK, TOE = V3(.10, .755, -.17), V3(.395, .745, -.485), V3(.475, .505, -.085), V3(.485, .455, -.30)
BIG, BASE = 1.26, V3(0, .43, -.22)                                      # a little larger than life, so that the rider reads from afar; the feet and the seat stay where they are
grown = lambda P: BASE + (np.asarray(P, float) - BASE) * BIG
PARENT = [-1] * 7 + [TORSO, BUST, BUST, ARM, FORE, BUST, ARM_L, FORE_L] + [HEAD, TA, TA + 1, TA + 2, HEAD, TB, TB + 1, TB + 2] + [BUST] * 10 + [-1, -1]

# materials: 0 skin, 1 hair, 2 metal, 3 trim, 4 leather, 5 second leather, 6 cloth, 7 fur, 8 horn, 9 eye, 10 cape, 11 light, 12 second cloth, 13 dark, 14 engraved plate
SKIN, HAIR, METAL, TRIM, HIDE, HIDE2, CLOTH, FUR, HORN, EYE, CAPE, GLOW, CLOTH2, DARK, PLATE = range(15)

# ------------------------------------------------------------------ fields
def ell(P, c, r, tx=0., tz=0.):
    q = P - np.asarray(c, float); r = np.asarray(r, float)
    if tx: a, b = math.cos(tx), math.sin(tx); q = np.stack([q[..., 0], a * q[..., 1] - b * q[..., 2], b * q[..., 1] + a * q[..., 2]], -1)
    if tz: a, b = math.cos(tz), math.sin(tz); q = np.stack([a * q[..., 0] - b * q[..., 1], b * q[..., 0] + a * q[..., 1], q[..., 2]], -1)
    k0 = np.linalg.norm(q / r, axis=-1); return k0 * (k0 - 1) / (np.linalg.norm(q / (r * r), axis=-1) + 1e-9)
def cap(P, a, b, r0, r1):
    a = np.asarray(a, float); d = np.asarray(b, float) - a; q = P - a; h = np.clip((q @ d) / (d @ d), 0, 1); return np.linalg.norm(q - h[..., None] * d, axis=-1) - (r0 + (r1 - r0) * h)
def box(P, c, h, r=.01):
    q = np.abs(P - np.asarray(c, float)) - (np.asarray(h, float) - r); return np.linalg.norm(np.maximum(q, 0), axis=-1) + np.minimum(q.max(-1), 0) - r
def su(a, b, k): h = np.maximum(k - np.abs(a - b), 0); return np.minimum(a, b) - h * h * .25 / k
def si(a, b, k): return -su(-a, -b, k)
def cut(a, b, k): return si(a, -b, k)
def chain(P, pts, rad, k=.03):
    d = cap(P, pts[0], pts[1], rad[0], rad[1])
    for i in range(1, len(pts) - 1): d = su(d, cap(P, pts[i], pts[i + 1], rad[i], rad[i + 1]), k)
    return d
def flat(P): Q = P.copy(); Q[..., 0] = np.abs(Q[..., 0]); return Q

@njit(cache=True)
def nets(v, X, Y, Z):
    """Surface nets: one vertex per crossed cell."""
    nz, ny, nx = v.shape; ids = -np.ones((nz, ny, nx), np.int32); pts = []; ix = []
    for k in range(nz - 1):
        for j in range(ny - 1):
            for i in range(nx - 1):
                sx = sy = sz = 0.0; n = 0
                for ax in range(3):
                    for q in range(4):
                        a = q & 1; b = q >> 1; i0 = 0 if ax == 0 else a; j0 = 0 if ax == 1 else (a if ax == 0 else b); k0 = 0 if ax == 2 else b
                        d0 = v[k + k0, j + j0, i + i0]; d1 = v[k + k0 + (ax == 2), j + j0 + (ax == 1), i + i0 + (ax == 0)]
                        if (d0 < 0) == (d1 < 0): continue
                        t = d0 / (d0 - d1); n += 1; sx += i0 + (t if ax == 0 else 0); sy += j0 + (t if ax == 1 else 0); sz += k0 + (t if ax == 2 else 0)
                if n == 0: continue
                ids[k, j, i] = len(pts); pts.append((X[i] + (X[i + 1] - X[i]) * sx / n, Y[j] + (Y[j + 1] - Y[j]) * sy / n, Z[k] + (Z[k + 1] - Z[k]) * sz / n))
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
def slope(f, V, e=.002):
    g = np.stack([f(V + np.eye(3)[k] * e) - f(V - np.eye(3)[k] * e) for k in range(3)], -1); return unit(g)
def sculpt(f, lo, hi, h):
    """The surface of a field inside a box, as vertices, normals and triangles."""
    ax = [np.linspace(a - h * 1.5, b + h * 1.5, max(4, int(round((b - a) / h)) + 4)) for a, b in zip(lo, hi)]; z, y, x = np.meshgrid(ax[2], ax[1], ax[0], indexing="ij"); v = f(np.stack([x, y, z], -1)); pts, ix = nets(v, *ax); V = np.array(pts)
    for _ in range(3): V = V - slope(f, V) * np.clip(f(V), -h * .5, h * .5)[:, None] * .9
    return V, slope(f, V), np.array(ix)

@njit(parallel=True, cache=True)
def hide_at(P, V):
    o = np.empty(len(V))
    for i in prange(len(V)): o[i] = D.field(P, V[i, 0], V[i, 1], V[i, 2], 1.0)
    return o
def back(o, d, start=0.):
    """From points o along d: where the skin of the dragon is."""
    o = np.atleast_2d(o).astype(float); d = unit(np.broadcast_to(d, o.shape)); t = np.full(len(o), start)
    for _ in range(80): t += np.clip(-hide_at(UP, o + d * t[:, None]), -.03, .03) * .9
    return o + d * t[:, None]
def skin_bones(V):
    """The harness follows the skin of the dragon, bone for bone."""
    _, _, b, w = D.finish(UP, np.asarray(V, float), 1.0, len(D.joints), D.right, .055); B = np.vectorize(lambda q: DRAGON.get(int(q), CHEST))(b); return B, w

COARSE = {"face": 1.0, "hand": 1.25, "mantle": 1.05, "torso": 1.5, "leg": 1.5, "arm": 1.45, "seat": 1.5, "helmet": 1.38}
# ------------------------------------------------------------------ the model being gathered
class Model:
    def __init__(s): s.v = []; s.i = []; s.n = 0; s.sol = []; s.over = []; s.log = []
    def add(s, V, N, T, mat, w, x=0., y=0., al=0., ao=None, name="", raw=False):
        """w: a bone, or a function of the points giving (bones, weights). x, y: two free values of the material."""
        n = len(V); V = np.asarray(V, float); N = np.asarray(N, float); T = np.asarray(T, int)
        if mat != CAPE: g = np.cross(V[T[:, 1]] - V[T[:, 0]], V[T[:, 2]] - V[T[:, 0]]); m = (g * (N[T[:, 0]] + N[T[:, 1]] + N[T[:, 2]])).sum(1) < 0; T = T.copy(); T[m] = T[m][:, ::-1]      # every triangle looks the way its normals do
        if callable(w): B, W = w(V)
        else: B = np.zeros((n, 4), int); B[:, 0] = w; W = np.zeros((n, 4)); W[:, 0] = 1
        f = lambda q: np.broadcast_to(np.asarray(q(V) if callable(q) else q, float), n).copy()
        if mat != CAPE and w is not skin_bones and not raw: V = grown(V)
        s.v.append([V, N, None if ao is None else f(ao), f(x), f(y), np.full(n, mat), B, W, f(al)]); s.i.append(np.asarray(T, int) + s.n); s.n += n; s.log.append((name, n, len(T)))
    def both(s, V, N, T, mat, w, x=0., y=0., al=0., ao=None, name=""):
        """The same on the two sides."""
        s.add(V, N, T, mat, w, x, y, al, ao, name); s.add(V * (-1, 1, 1), N * (-1, 1, 1), np.asarray(T)[:, ::-1], mat, mirror(w), flipped(x), flipped(y), flipped(al), ao, name)
    def write(s, name, joints, scale):
        cat = lambda k: np.concatenate([v[k] for v in s.v]); P = cat(0); N = unit(cat(1)); ix = np.concatenate(s.i); s.shade(P, N); keep, ix = s.bare(P, ix, cat(5)); P = P[keep]; N = N[keep]; s.ao = [np.concatenate(s.ao)[keep]]; all_ = cat; cat = lambda k: all_(k)[keep]; rec = np.zeros(len(P), dtype=[("p", "<i2", 3), ("s", "<i2"), ("n", "i1", 4), ("m", "u1", 4), ("b", "u1", 4), ("w", "u1", 4)])
        rec["p"] = np.round(P / scale * 32767); rec["s"] = np.round(np.clip(cat(8) / 16, -1, 1) * 32767); rec["n"][:, :3] = np.round(N * 127); m = rec["m"]; m[:, 0] = np.round(np.clip(cat(3), 0, 1) * 255); m[:, 1] = np.round(np.clip(np.concatenate(s.ao), 0, 1) * 255); m[:, 2] = cat(5) * 16; m[:, 3] = np.round(np.clip(cat(4), 0, 1) * 255)
        B = cat(6); W = cat(7); w = np.round(W * 255).astype(int); w[:, 0] += 255 - w.sum(1); rec["b"] = B; rec["w"] = np.clip(w, 0, 255); assert len(P) < 65536
        with open(os.path.join(OUT, name), "wb") as f: f.write(struct.pack("<iiiif", len(P), ix.size, NB, 1, scale) + struct.pack("<i", ix.size) + np.asarray(PARENT, "<i4").tobytes() + np.asarray(joints, "<f4").tobytes() + rec.tobytes() + ix.astype("<u2").tobytes())
        print(name, len(P), "vertices", ix.size // 3, "triangles", os.path.getsize(os.path.join(OUT, name)) // 1024, "KB")
        if "-v" in os.environ.get("RIDERS", ""): print("  ".join("%s %d" % (a, b) for a, b, _ in s.log))
    def bare(s, P, ix, mat):
        """Leaves out what nobody can ever see: the body under the breastplate, the skull inside the helmet."""
        d = np.full(len(P), 1.); z = BASE + (P - BASE) / BIG; free = mat != CAPE
        for fs, k in ((s.over, .009), (s.sol, .034)):
            for f, lo, hi in fs:
                m = free & ((z > np.asarray(lo)) & (z < np.asarray(hi))).all(1)
                if m.any(): d[m] = np.minimum(d[m], f(z[m]) + k)
        ix = ix[~(d[ix] < 0).all(1)]; use = np.unique(ix); to = np.zeros(len(P), int); to[use] = np.arange(len(use)); return use, to[ix]
    def shade(s, P, N):
        """Hollows: how close the other shapes stand in front of each point."""
        a = np.zeros(len(P)); w = 1.0
        for h in (.012, .03, .06, .11, .18):
            q = P + N * h; d = hide_at(UP, q)
            z = BASE + (q - BASE) / BIG
            for f, lo, hi in s.sol:
                m = ((z > np.asarray(lo) - h) & (z < np.asarray(hi) + h)).all(1)
                if m.any(): d[m] = np.minimum(d[m], f(z[m]) * BIG)
            a += w * np.clip((h - d) / h, 0, 1.6); w *= .82
        auto = np.clip(1.06 - a * .27, .10, 1); s.ao = []; i = 0
        for v in s.v: n = len(v[0]); s.ao.append(auto[i:i + n] if v[2] is None else v[2]); i += n
    def clay(s, f, lo, hi, h, mat, w, x=0., y=0., al=0., two=False, solid=True, name=""):
        V, N, T = sculpt(f, lo, hi, h * COARSE.get(name, 1.32)); (s.both if two else s.add)(V, N, T, mat, w, x, y, al, None, name)
        if solid: s.sol.append((f, lo, hi))
        if solid and two: s.sol.append((lambda q, f=f: f(q * (-1, 1, 1)), (-hi[0], lo[1], lo[2]), (-lo[0], hi[1], hi[2])))
def mirror(w):
    if callable(w):
        def g(V): B, W = w(V * (-1, 1, 1)); return MIR[B], W
        return g
    return MIR[w]
def flipped(q): return (lambda V: q(V * (-1, 1, 1))) if callable(q) else q

def mix2(b0, b1, t):
    n = len(t); B = np.zeros((n, 4), int); W = np.zeros((n, 4)); B[:, 0] = b0; B[:, 1] = b1; W[:, 0] = 1 - t; W[:, 1] = t; return B, W
def w_torso(V):
    """The seat holds the hips, the back bends."""
    a = sm(.70, .84, V[:, 1]); b = sm(.86, 1.02, V[:, 1]); n = len(V); B = np.zeros((n, 4), int); W = np.zeros((n, 4)); B[:, 0] = CHEST; B[:, 1] = TORSO; B[:, 2] = BUST; W[:, 0] = 1 - a; W[:, 1] = a * (1 - b); W[:, 2] = a * b; return B, W
def w_arm(V):
    """From the shoulder to the wrist."""
    u = unit(ELB - SHO); v = unit(WRI - ELB); a = sm(-.07, .07, (V - SHO) @ u); n = unit(u + v); b = sm(-.045, .045, (V - ELB) @ n); c = sm(-.02, .03, (V - WRI) @ v); B = np.zeros((len(V), 4), int); W = np.zeros((len(V), 4)); B[:] = (BUST, ARM, FORE, HAND); W[:, 0] = 1 - a; W[:, 1] = a * (1 - b); W[:, 2] = a * b * (1 - c); W[:, 3] = a * b * c; return B, W
def w_shell(t): return lambda V: mix2(BUST, ARM, np.full(len(V), t))
def w_neck(V): return mix2(BUST, HEAD, sm(1.30, 1.40, V[:, 1]))

# ------------------------------------------------------------------ curved plates, tubes, straps
def plate(f, nu, nv, th=.008, side=1., away=None):
    """A shell of a given thickness over a surface f(u, v); gives also the two coordinates on the plate."""
    u, v = np.meshgrid(np.linspace(0, 1, nu + 1), np.linspace(0, 1, nv + 1)); P = f(u, v); e = 1e-3; du = f(np.clip(u + e, 0, 1), v) - f(np.clip(u - e, 0, 1), v); dv = f(u, np.clip(v + e, 0, 1)) - f(u, np.clip(v - e, 0, 1)); N = unit(np.cross(du, dv)) * side; w = nu + 1; k = (nu + 1) * (nv + 1)
    P = P.reshape(-1, 3); N = N.reshape(-1, 3)
    if away is not None and ((P - away) * N).sum() < 0: side = -side; N = -N
    I = P - N * th; T = []
    for j in range(nv):
        for i in range(nu): a = j * w + i; T += [(a, a + 1, a + w), (a + 1, a + w + 1, a + w)]
    T = np.array(T); T = T if side > 0 else T[:, ::-1]; rim = [i for i in range(w)] + [j * w + nu for j in range(1, nv + 1)] + [nv * w + i for i in range(nu - 1, -1, -1)] + [j * w for j in range(nv - 1, 0, -1)]; m = len(rim); R = np.array(rim); out = P[R] - P.mean(0); d = unit(P[np.roll(R, -1)] - P[np.roll(R, 1)]); RN = unit(np.cross(d, N[R])); RN *= np.sign((RN * out).sum(1).mean()) or 1
    V = np.concatenate([P, I, P[R], I[R]]); NN = np.concatenate([N, -N, RN, RN]); a = np.arange(m); b = np.roll(a, -1); o = 2 * k; q = np.concatenate([np.stack([o + a, o + b, o + m + a], 1), np.stack([o + b, o + m + b, o + m + a], 1)]); T = np.concatenate([T, T[:, ::-1] + k, q]); U = np.concatenate([u.ravel(), u.ravel(), u.ravel()[R], u.ravel()[R]]); VV = np.concatenate([v.ravel(), v.ravel(), v.ravel()[R], v.ravel()[R]]); AO = np.concatenate([np.ones(k), np.full(k, .25), np.full(2 * m, .9)]); return V, NN, T, U, VV, AO, P.reshape(nv + 1, nu + 1, 3), N.reshape(nv + 1, nu + 1, 3)
def tube(pts, rad, seg=6, flat=1., up=(0, 1, 0), tip=False):
    V, N, T = D.tube(pts, rad, seg, flat, up, tip); return V, N, T
def loop(pts, r, seg=6, close=True, n=None, flat=1., up=(0, 1, 0)):
    P = np.asarray(pts, float)
    if n: P = D.bezier(np.vstack([P, P[:1]]) if close else P, n)
    return tube(P, np.full(len(P), r), seg, flat, up)
def ball(c, r, nu=10, nv=7):
    a, b = np.meshgrid(np.linspace(0, 2 * np.pi, nu + 1), np.linspace(0, np.pi, nv + 1)); S = np.stack([np.sin(b) * np.cos(a), np.cos(b), np.sin(b) * np.sin(a)], -1).reshape(-1, 3); T = []
    for j in range(nv):
        for i in range(nu): q = j * (nu + 1) + i; T += [(q, q + 1, q + nu + 1), (q + 1, q + nu + 2, q + nu + 1)]
    r = np.asarray(r, float) * np.ones(3); return S * r + np.asarray(c, float), unit(S / r), np.array(T)
def disc(c, n, r, th, seg=16, dome=.3):
    """A round boss turned towards n."""
    n = unit(np.asarray(n, float)); a = unit(np.cross(n, (0, 1, .1))); b = np.cross(n, a); prof = [(0, th * (1 + dome)), (.45, th * (1 + dome * .8)), (.80, th * (1 + dome * .1)), (.84, th * 1.35), (.97, th * 1.35), (1, th), (1, 0)]; V = []; T = []
    for q, h in prof:
        for j in range(seg): t = 2 * math.pi * j / seg; V.append(np.asarray(c, float) + (a * math.cos(t) + b * math.sin(t)) * q * r + n * h)
    for i in range(len(prof) - 1):
        for j in range(seg): p = i * seg + j; q = i * seg + (j + 1) % seg; T += [(p, p + seg, q), (q, p + seg, q + seg)]
    V = np.array(V); T = np.array(T); N = D.smooth_normals(V, T); s = np.sign((N @ n).sum()) or 1; return V, N * s, T if s > 0 else T[:, ::-1]
def blade(pts, wide, nu=4, nv=8, th=.006, dome=.25, up=(0, 1, 0), point=1.):
    """A leaf or a feather along a line, wide(v), bulging towards up."""
    def f(u, v):
        n = v.shape[0]; L = D.bezier(pts, 41); t = np.clip(v, 0, 1) * 40; i = np.clip(t.astype(int), 0, 39); c = L[i] + (L[i + 1] - L[i]) * (t - i)[..., None]; d = unit(L[np.clip(i + 1, 0, 40)] - L[np.clip(i - 1, 0, 40)]); s = unit(np.cross(d, up)); m = np.cross(s, d); x = (u - .5) * 2; w = wide(v); return c + s * (x * w)[..., None] + m * ((1 - x * x) * w * dome)[..., None]
    return plate(f, nu, nv, th, -1.)

def strap(M, line, nor, width, th, mat, w, x=0., close=False, name="strap", studs=0, y=0.):
    """A flat band laid along a line, with its thickness."""
    L = np.asarray(line, float); n = len(L); N = unit(np.asarray(nor, float)); d = unit(np.roll(L, -1, 0) - np.roll(L, 1, 0)) if close else unit(np.gradient(L, axis=0)); s = np.cross(d, N); V = []; NN = []; T = []; al = np.concatenate([[0], np.cumsum(np.linalg.norm(np.diff(L, axis=0), axis=1))])
    prof = [(-1, 0, (-1, 0)), (-1, 1, (-.7, .7)), (-.72, 1.15, (0, 1)), (.72, 1.15, (0, 1)), (1, 1, (.7, .7)), (1, 0, (1, 0))]; k = len(prof)
    for i in range(n):
        for a, b, (p, q) in prof: V.append(L[i] + s[i] * a * width / 2 + N[i] * b * th); NN.append(s[i] * p + N[i] * q)
    for i in range(n if close else n - 1):
        for j in range(k - 1): a = i * k + j; b = ((i + 1) % n) * k + j; T += [(a, a + 1, b), (a + 1, b + 1, b)]
    T = np.array(T); V = np.array(V); g = np.cross(V[T[:, 1]] - V[T[:, 0]], V[T[:, 2]] - V[T[:, 0]]); T = T if (g * np.array(NN)[T[:, 0]]).sum() > 0 else T[:, ::-1]; xx = np.tile([1, .9, .1, .1, .9, 1], n); M.add(V, NN, T, mat, w, xx if x is None else x, y, np.repeat(al, k), None, name)
    for q in range(studs): i = int((q + .5) / studs * n); a, b, c = ball(L[i] + N[i] * th * 1.15, width * .20, 7, 4); M.add(a, b, c, TRIM, w, name="studs")

# ------------------------------------------------------------------ what the three have in common
def face(M, brow=.0, elf=False, war=False):
    """A young face, 12 to 15 years old: long enough not to be a doll's."""
    c = HC
    def f(P):
        Q = flat(P) - c; d = ell(Q, (0, .022, .016), (.086, .100, .104)); d = su(d, ell(Q, (0, -.036, -.032), (.066, .080, .068)), .04); d = su(d, ell(Q, (0, -.090, -.060), (.030, .024, .030)), .045); d = su(d, ell(Q, (.040, -.036, -.066), (.024, .024, .024)), .03)
        d = su(d, cap(Q, (.048, -.058, -.012), (.018, -.100, -.055), .022, .014), .03); d = su(d, cap(Q, (.012, .026, -.099), (.052, .024, -.080), .008, .007), .018); d = cut(d, ell(Q, (.034, .003, -.112), (.0245, .0165, .019)), .010)
        d = su(d, cap(Q, (0, .004, -.098), (0, -.029, -.110), .0080, .0100), .016); d = su(d, ell(Q, (.0085, -.036, -.106), (.0065, .0055, .008)), .006); S = Q - np.stack([0 * Q[..., 0], np.minimum(9. * Q[..., 0] ** 2, .006), 0 * Q[..., 0]], -1); d = su(d, ell(S, (0, -.0600, -.0950), (.026, .0050, .011)), .006); d = su(d, ell(S, (0, -.0715, -.0920), (.020, .0056, .010)), .006); d = cut(d, ell(S, (0, -.0655, -.1030), (.026, .0014, .008)), .0025)
        d = su(d, ell(Q, (.086, -.006, .012), (.010, .030, .019)), .012) if not elf else su(d, si(cap(Q, (.080, -.004, .010), (.206, .062, .076), .034, .002), np.abs((Q - V3(.080, -.004, .010)) @ unit(V3(-.42, -.10, .90))) - .0120, .008), .012); return d
    lips = lambda V: np.exp(-(((V - c)[:, 1] + .068) / .009) ** 2 - ((V - c)[:, 0] / .019) ** 2) * ((V - c)[:, 2] < -.08) * .9 + .32 * np.exp(-((np.abs((V - c)[:, 0]) - .045) / .020) ** 2 - (((V - c)[:, 1] + .036) / .020) ** 2) * ((V - c)[:, 2] < -.03)
    paint = (lambda V: ((V - c)[:, 1] < -.018 + .10 * (np.abs(V[:, 0]) - .03)) & ((V - c)[:, 1] > -.032 + .10 * (np.abs(V[:, 0]) - .03)) & (np.abs(V[:, 0]) > .024) & (np.abs(V[:, 0]) < .062) & ((V - c)[:, 2] < -.04)) if war else 0.
    M.clay(f, c + (-.10 if not elf else -.20, -.125, -.135), c + (.10 if not elf else .20, .13, .125), .0088, SKIN, HEAD, lips, paint, name="face"); M.clay(lambda P: cap(P, (0, 1.25, -.295), (0, 1.41, -.352), .055, .046), (-.06, 1.24, -.41), (.06, 1.41, -.24), .02, SKIN, w_neck, name="neck")
    g = unit(V3(.16, -.03, -1)); V, N, T = ball(c + (.0345, .0025, -.0805), .0212, 14, 10); M.both(V, N, T, EYE, HEAD, al=np.arccos(np.clip(N @ g, -1, 1)), ao=.95, name="eye")
    lid = D.bezier([c + (.0115, -.001, -.0985), c + (.023, .0125, -.1040), c + (.041, .0135, -.1010), c + (.0585, .001, -.0880)], 9); V, N, T = tube(lid, np.array([.0012, .0024, .0030, .0033, .0034, .0034, .0032, .0028, .0016]), 5); M.both(V, N, T, DARK, HEAD, ao=1., name="lash")
    br = D.bezier([c + (.0125, .0290, -.1045), c + (.034, .0380, -.1000), c + (.060, .0300, -.0800)], 8); V, N, T = tube(br, np.array([.0036, .0046, .0050, .0050, .0046, .0038, .0028, .0014]), 5, .7); M.both(V, N, T, HAIR, HEAD, ao=.8, al=.2, name="brow")

def limbs(M, arm, fore, hand, thigh, boot, ra=(.062, .050, .034), rl=(.092, .078, .056), bx=0.):
    """Arms to the reins, legs folded against the saddle, feet in the stirrups; the materials are given."""
    def fa(P): return su(ell(P, SHO + (.004, -.012, 0), (.074, .078, .076)), chain(P, [SHO, ELB, WRI], ra, .02), .05)
    lo = np.minimum(np.minimum(SHO, ELB), WRI) - .09; hi = np.maximum(np.maximum(SHO, ELB), WRI) + .09; M.clay(lambda P: si(fa(P), (P - ELB) @ unit(unit(ELB - SHO) + unit(WRI - ELB)) - .035, .01), lo, hi, .019, arm, w_arm, two=True, name="arm"); d = unit(WRI - ELB)
    def ff(P): return si(si(chain(P, [ELB - d * .02, ELB + d * .10, WRI], (.056, .057, .040), .02), -((P - ELB) @ d) - .010, .012), (P - WRI) @ d - .012, .01)
    M.clay(ff, np.minimum(ELB, WRI) - .07, np.maximum(ELB, WRI) + .07, .017, fore, w_arm, al=lambda V: (V - ELB) @ d, two=True, name="fore")
    # a closed hand on the rein: knuckles, four fingers, a thumb
    a = d; s = unit(np.cross((0, 1, 0), a)); u = np.cross(a, s); o = WRI
    def at(x, y, z): return o + s * x + u * y + a * z
    def fh(P):
        q = np.stack([(P - o) @ s, (P - o) @ u, (P - o) @ a], -1); r = su(cap(q, (0, 0, -.015), (0, .004, .040), .031, .034), box(q, (0, .006, .052), (.040, .020, .034), .016), .03)
        for i in range(4): x = -.031 + .0205 * i; r = su(r, chain(q, [(x, .012, .074), (x, -.012, .094), (x, -.036, .076)], (.0135, .0125, .011), .004), .008)
        return su(r, chain(q, [(-.034, -.004, .030), (-.046, -.026, .054), (-.024, -.040, .072)], (.014, .0125, .011), .006), .012)
    M.clay(fh, o - .12, o + .12, .0125, hand, HAND, two=True, name="hand")
    # legs
    M.clay(lambda P: chain(P, [HIP, HIP + (KNEE - HIP) * .5 + (0, .008, 0), KNEE, KNEE + (ANK - KNEE) * .45], (rl[0], rl[0] * .97, rl[1] * .92, rl[1] * .80), .03), (.0, .60, -.60), (.52, .87, -.05), .022, thigh, CHEST, two=True, name="leg")
    k = unit(ANK - KNEE); q0 = KNEE + (ANK - KNEE) * .24
    def fb(P):
        r = chain(P, [q0, KNEE + (ANK - KNEE) * .48 + (.004, -.008, .012), ANK, ANK + (0, -.02, .012)], (rl[1] * .98, rl[1] * 1.04, rl[2], rl[2] * .95), .03); r = su(r, chain(P, [ANK + (0, -.030, .010), ANK + (.003, -.044, -.095), TOE], (.048, .050, .036), .02), .035); return si(si(r, -((P - q0) @ k) - .01, .012), .418 - P[..., 1], .006)
    M.clay(fb, (.30, .41, -.42), (.58, .74, .02), .018, boot, CHEST, x=bx, al=lambda V: (V - q0) @ k, two=True, name="boot"); sole = lambda P: si(si(chain(P, [ANK + (0, -.045, .012), ANK + (.003, -.050, -.095), TOE + (0, -.006, 0)], (.055, .056, .042), .02), P[..., 1] - .430, .004), .408 - P[..., 1], .004); M.clay(sole, (.40, .40, -.36), (.56, .44, .02), .016, DARK, CHEST, two=True, name="sole")

def saddle(M, pad, leather, trim, cloth_edge=True, tall=.87, fur=False, rune=False):
    """A dragon saddle: a blanket cut to the back of the beast, a deep seat, a high cantle, girths, a collar, reins and stirrups."""
    def lay(x0, z0, z1, off, round_=0., slim=.62):
        def f(u, v):
            a = (u - .5) * 2; z = z0 + (z1 - z0) * v; w = x0 * (slim + (1 - slim) * sm(.0, .62, v)) * (1 - round_ * np.abs(2 * v - 1) ** 3); t = a * w; o = np.stack([np.zeros_like(z), np.full_like(z, .02), z], -1); d = np.stack([np.sin(t), np.cos(t), 0 * z], -1); return (back(o.reshape(-1, 3), d.reshape(-1, 3), .4) + unit(d.reshape(-1, 3)) * off).reshape(*u.shape, 3)
        return f
    V, N, T, u, v, ao, P, Q = plate(lay(1.18, -.60, .20, .014, .12), 22, 14, .018); M.add(V, N, T, pad, skin_bones, x=.5 if fur else u, y=.3 if fur else v, name="blanket")
    if fur: k = P.shape[0] * P.shape[1]; e = np.minimum(np.minimum(u, 1 - u) * 1.6, 1 - v)[:k]; tufts(M, V[:k], N[:k], (V[:k] - (0, .55, -.30)) * (1.2, 1, 1), .085, .024, skin_bones, 1, 4, mask=e < .15)
    else: e = np.concatenate([P[0], P[1:, -1], P[-1, -2::-1], P[-2:0:-1, 0]]); a, b, c = tube(np.vstack([e, e[:1]]) + (0, .004, 0), np.full(len(e) + 1, .011), 5); M.add(a, b, c, trim, skin_bones, name="blanket edge")
    V, N, T, u, v, ao, P, Q = plate(lay(.98, -.50, .10, .034, .28), 18, 10, .022); M.add(V, N, T, leather, skin_bones, x=np.minimum(np.minimum(u, 1 - u) * 1.6, np.minimum(v, 1 - v)) < .045, y=v, name="skirt")
    def seat(P):
        Q = flat(P); d = ell(Q, (0, .600, -.19), (.150, .085, .30)); d = su(d, ell(Q, (0, .650, .045), (.165, .075, .075)), .05); d = su(d, ell(Q, (0, .640, -.455), (.110, .070, .060)), .05); return cut(d, ell(Q, (0, .755, -.20), (.20, .080, .20)), .03)
    M.clay(seat, (-.19, .54, -.53), (.19, .74, .14), .022, leather, CHEST, name="seat")
    # cantle and pommel: two curved shields, rimmed
    def cantle(u, v): a = (u - .5) * 2; h = (tall - .62) * (1 - .55 * np.abs(a) ** 2.4); return np.stack([a * (.195 - .02 * v), .62 + h * v, .070 - .10 * a * a + .070 * v * v], -1)
    V, N, T, u, v, ao, P, Q = plate(cantle, 14, 6, .022, -1.); M.add(V, N, T, PLATE, CHEST, x=u, y=v, al=3., name="cantle"); e = np.concatenate([P[:, 0], P[-1, 1:], P[-2::-1, -1]]); a, b, c = tube(e + (0, 0, -.010), np.full(len(e), .015), 6); M.add(a, b, c, trim, CHEST, name="cantle rim")
    def pommel(u, v): a = (u - .5) * 2; h = .125 * (1 - .5 * np.abs(a) ** 2.2); return np.stack([a * .125, .63 + h * v, -.485 - .030 * v + .07 * a * a], -1)
    V, N, T, u, v, ao, P, Q = plate(pommel, 10, 4, .020, 1.); M.add(V, N, T, PLATE, CHEST, x=u, y=v, al=3., name="pommel"); e = np.concatenate([P[:, 0], P[-1, 1:], P[-2::-1, -1]]); a, b, c = tube(e, np.full(len(e), .013), 6); M.add(a, b, c, trim, CHEST, name="pommel rim")
    # girth round the body, behind the wings; collar round the neck; two straps between them
    def ring(z0, z1, y0, n, start, tilt=0.):
        t = np.linspace(0, 2 * np.pi, n, endpoint=False); d = np.stack([np.sin(t), np.cos(t), 0 * t], -1); o = np.tile((0, y0, 0), (n, 1)).astype(float); o[:, 2] = z0 + (z1 - z0) * (1 - np.cos(t)) / 2; return back(o, d, start), d
    L, n = ring(-.02, .16, .0, 44, .35); strap(M, L + n * .004, n, .070, .014, HIDE2, skin_bones, None, True, "girth", 0); i = [6, 38]; [M.add(*disc(L[k] + n[k] * .016, n[k], .034, .010, 12), TRIM, skin_bones, name="buckle") for k in i]
    L, n = ring(-1.34, -1.20, .21, 36, .2); strap(M, L + n * .004, n, .085, .016, HIDE2, skin_bones, None, True, "collar", 14)
    k = 4; a0 = L[k]; run = np.linspace(0, 1, 12)
    for sg in (1, -1):
        p = np.stack([sg * (a0[0] + (.17 - a0[0]) * run), np.full(12, .02), a0[2] + (-.50 - a0[2]) * run], -1); d = np.stack([p[:, 0] * 1.6, np.full(12, .5), 0 * run], -1); q = back(np.stack([0 * run, np.full(12, .05), p[:, 2]], -1), d, .3); nn = unit(d); strap(M, q + nn * .008, nn, .045, .012, HIDE2, skin_bones, None, False, "breast strap", 0)
    for sg in (1, -1):    # reins: from the fist to the rings of the collar, a little slack
        g = L[5 if sg > 0 else -5] + n[5 if sg > 0 else -5] * .03; M.add(*disc(g - n[5 if sg > 0 else -5] * .012, n[5 if sg > 0 else -5], .036, .012, 12), TRIM, skin_bones, name="rein ring"); h = grown(WRI * (sg, 1, 1) + unit(WRI - ELB) * (sg, 1, 1) * .062 + (0, -.012, 0)); m = D.bezier([h + (0, .002, .05), h, h * .62 + g * .38 + (0, -.030, 0), h * .28 + g * .72 + (0, -.018, 0), g], 15); w = np.linspace(0, 1, 15); r = np.concatenate([np.repeat(w, 6)]); t = np.clip((r - .14) / .80, 0, 1)
        def wr(V, t=t, sg=sg): B = np.zeros((len(V), 4), int); W = np.zeros((len(V), 4)); B[:, 0] = GRIP if sg > 0 else GRIP_L; B[:, 1] = NECK0; W[:, 0] = 1 - t; W[:, 1] = t; return B, W
        a, b, c = tube(m, np.full(15, .0125), 6, .55); M.add(a, b, c, HIDE2, wr, ao=1., name="rein", raw=True)
    # stirrups
    t = np.linspace(0, 2 * np.pi, 15); o = V3(.482, .470, -.185); e = np.stack([.066 * np.cos(t), .010 + .072 * np.sin(t), 0 * t], -1); e[:, 1] = np.maximum(e[:, 1], -.052); a, b, c = tube(o + e, np.full(15, .011), 6, up=(0, 0, 1)); M.both(a, b, c, TRIM, CHEST, name="stirrup")
    p = D.bezier([(.27, .575, -.215), (.375, .580, -.200), (.460, .585, -.190), (.482, .550, -.185)], 8); nn = np.tile(unit(V3(.35, 1, 0)), (8, 1)); [strap(M, p * (g, 1, 1), nn * (g, 1, 1), .040, .009, HIDE2, CHEST, None, False, "stirrup strap") for g in (1, -1)]

def tufts(M, P, N, flow, length, wide, w, seed=1, n=5, mask=None, lift=.35, mat=FUR, curl=.25, jitter=.35):
    """Locks of fur lying along the flow, each one a flat tapered leaf."""
    r = np.random.default_rng(seed); P, N, flow = np.asarray(P), unit(np.asarray(N, float)), np.asarray(flow, float)
    if mask is not None: P, N, flow = P[mask], N[mask], flow[mask]
    VV = []; NN = []; TT = []; al = []; k = 0; src = []
    for i in range(len(P)):
        f = flow[i] - N[i] * (flow[i] @ N[i]); f = unit(f + r.normal(0, jitter, 3) * .6); l = length * (.7 + .6 * r.random()); d0 = unit(f + N[i] * lift); d1 = unit(f - N[i] * curl); q = D.bezier([P[i] - N[i] * .012, P[i] + d0 * l * .5, P[i] + d0 * l * .55 + d1 * l * .5], n); u = np.linspace(0, 1, n); ww = wide * (.75 + .5 * r.random()) * (np.sin(np.pi * np.clip(u * .80 + .20, 0, 1)) ** .8 + .02); s = unit(np.cross(f, N[i])); m = np.cross(s, f); m = m * np.sign(m @ N[i])
        for j in range(n - 1):
            VV += [q[j] - s * ww[j], q[j] + N[i] * ww[j] * .55, q[j] + s * ww[j]]; NN += [unit(N[i] - s * .8 + f * .15), unit(N[i] + f * .1), unit(N[i] + s * .8 + f * .15)]; al += [u[j]] * 3
        VV.append(q[-1]); NN.append(unit(N[i] + f * .4)); al.append(1.); src += [i] * (3 * (n - 1) + 1)
        for j in range(n - 2): a = k + j * 3; TT += [(a, a + 1, a + 3), (a + 1, a + 4, a + 3), (a + 1, a + 2, a + 4), (a + 2, a + 5, a + 4)]
        a = k + (n - 2) * 3; TT += [(a, a + 1, a + 3), (a + 1, a + 2, a + 3)]; k += 3 * (n - 1) + 1
    src = np.array(src); base = P[src]; B, W = w(base) if callable(w) else (np.tile([w, 0, 0, 0], (k, 1)), np.tile([1., 0, 0, 0], (k, 1))); al = np.array(al); tone = r.random(len(P))[src]; M.add(np.array(VV), np.array(NN), np.array(TT), mat, lambda V: (B, W), x=al, y=tone, al=al, ao=.45 + .55 * np.clip(al * 1.6, 0, 1), name="tufts", raw=w is skin_bones)
def scatter(V, N, T, n, seed, keep=None):
    """Points spread evenly over a surface."""
    r = np.random.default_rng(seed); A = np.linalg.norm(np.cross(V[T[:, 1]] - V[T[:, 0]], V[T[:, 2]] - V[T[:, 0]]), axis=1); P = []; Q = []; d2 = (A.sum() / n) * .55; tries = 0
    while len(P) < n and tries < n * 40:
        tries += 1; t = T[r.choice(len(T), p=A / A.sum())]; a, b = r.random(2); a, b = (1 - a, 1 - b) if a + b > 1 else (a, b); p = V[t[0]] * (1 - a - b) + V[t[1]] * a + V[t[2]] * b; q = unit(N[t[0]] * (1 - a - b) + N[t[1]] * a + N[t[2]] * b)
        if keep is not None and not keep(p, q): continue
        if P and ((np.array(P) - p) ** 2).sum(1).min() < d2: continue
        P.append(p); Q.append(q)
    return np.array(P), np.array(Q)

def trail(line, side):
    """The joints of a lock that floats behind the head, and the bones of the points along it."""
    L = D.bezier(line, 60); J = np.array([L[0], L[15], L[30], L[45]]); b0 = TA if side > 0 else TB
    def w(t):
        def g(V):
            q = np.clip(t * 4 - .5, 0, 3); k = np.clip(np.floor(q).astype(int), 0, 2); f = np.clip(q - k, 0, 1); f = f * f * (3 - 2 * f); r = np.clip(1 - t * 9, 0, 1); B = np.zeros((len(V), 4), int); W = np.zeros((len(V), 4)); B[:, 0] = b0 + k; B[:, 1] = b0 + k + 1; B[:, 2] = HEAD; W[:, 0] = (1 - f) * (1 - r); W[:, 1] = f * (1 - r); W[:, 2] = r; return B, W
        return g
    return L, J, w
def lock(M, line, rad, wt, seg=6, n=16, flat_=.55, t0=0., t1=1., mat=HAIR, up=(0, 1, 0), y=.5, x=None):
    """A strand of hair. t0, t1: which part of the trail carries it."""
    p = D.bezier(line, n); u = np.linspace(0, 1, n); V, N, T = tube(p, rad(u), seg, flat_, up, True); a = np.concatenate([np.repeat(u, seg), [1.]]); t = t0 + (t1 - t0) * a; M.add(V, N, T, mat, wt(t) if wt else HEAD, x=a if x is None else x, y=y, al=a * 2, name="lock")
def tail_hair(M, sg, line, n, wide, fat, seed=5, y=.3):
    """Loose hair in the wind: many thin strands that part towards the tips."""
    L, J, wt = trail([np.array(p) * (sg, 1, 1) for p in line], sg); r = np.random.default_rng(seed + sg)
    for i in range(n):
        k = (i + .5) / n - .5; l = .68 + .30 * r.random(); h = .55 * wide * (r.random() - .5); q = [L[0] + (k * wide * .7, h * .6, -.02), L[int(18 * l)] + (k * wide, h, 0), L[int(38 * l)] + (k * wide * 1.15 + .010 * r.normal(), h * 1.1 + .008 * r.normal(), 0), L[int(59 * l)] + (k * wide * 1.35 + .012 * r.normal(), h * 1.4 + .012 * r.normal(), 0)]; lock(M, q, lambda u: fat * np.sin(np.pi * np.clip(u * .72 + .28, 0, 1)) ** .7 + .0008, wt, 5, 11, .6, 0, l, y=y + .5 * r.random())
    return J
def braid(M, L, wt, r0, r1, mat=HAIR):
    """Three strands that cross over one another, a ring and a tuft at the end."""
    n = 66; u = np.linspace(0, 1, n) * .90; i = u * 59; k = np.clip(i.astype(int), 0, 58); c = L[k] + (L[k + 1] - L[k]) * (i - k)[:, None]; d = unit(np.gradient(c, axis=0)); s = unit(np.cross(d, (0, 1, 0))); m = np.cross(s, d); r = r0 + (r1 - r0) * u
    for q in range(3): t = u * 2 * np.pi * 5.2 + q * 2 * np.pi / 3; p = c + s * (np.sin(t) * r * .95)[:, None] + m * (np.sin(2 * t) * r * .50)[:, None]; V, N, T = tube(p, r * .82, 6, .85); a = np.repeat(u, 6); M.add(V, N, T, mat, wt(a), x=.25 + .5 * a, y=.2 + .3 * q, al=np.repeat(t, 6) * .25, ao=np.clip(.62 + .5 * np.repeat(np.sin(2 * t), 6) * .5 + .15, .35, 1), name="braid")
    e = L[int(.90 * 59)]; f = unit(L[59] - L[50]); V, N, T = tube(np.array([e - f * .016, e - f * .010, e + f * .010, e + f * .016]), np.array([r1 * .9, r1 * 1.45, r1 * 1.45, r1 * .9]), 10); M.add(V, N, T, TRIM, wt(np.full(len(V), .90)), name="ring"); lock(M, [e, e + f * .045, e + f * .115 + (0, -.012, 0)], lambda q: r1 * (1.05 + .5 * np.sin(np.pi * q)) * (1 - q) ** .6 + .001, wt, 7, 8, .8, .90, 1.)

def cape(M, long, half, drop, back_, nu=26, nv=34, notch=0., curve=.10, point=0.):
    """A sheet whose shape is computed in the game; here, only its two coordinates (the hem is cut in the sheet) and where it is sewn."""
    u, v = np.meshgrid(np.linspace(0, 1, nu + 1), np.linspace(0, 1, nv + 1)); a = np.abs(2 * u - 1); e = 1 - curve * a ** 2.5 - notch * (1 - a) ** 1.15 + point * (1 - a); e = e / e.max(); V = np.stack([u, v * e, (1 - v) * e * long], -1).reshape(-1, 3); T = []; w = nu + 1
    for j in range(nv):
        for i in range(nu): q = j * w + i; T += [(q, q + w, q + 1), (q + 1, q + w, q + w + 1)]
    M.add(V, np.tile((0, 1., 0), (len(V), 1)), T, CAPE, CHEST, ao=1., name="cape")
    t = np.linspace(-1, 1, 5); r0 = np.stack([t * half, drop - .035 * np.abs(t) ** 2, back_ - .105 * np.abs(t) ** 2.2], -1); r1 = r0 + np.stack([t * .045, np.full(5, -.075) - .01 * np.abs(t), np.full(5, .060) + .015 * np.abs(t)], -1); return np.vstack([r0, r1])

def joints(trails, sew):
    J = np.zeros((NB, 3)); J[TORSO] = PEL; J[BUST] = SPI; J[HEAD] = HJ; J[ARM] = SHO; J[FORE] = ELB; J[HAND] = WRI; J[[ARM_L, FORE_L, HAND_L]] = J[[ARM, FORE, HAND]] * (-1, 1, 1); J[TA:TA + 4] = trails[0]; J[TB:TB + 4] = trails[1]; J[C0:C0 + 10] = sew; return grown(J)

def torso(M, mat, slim=1., x=0., grow=0., lo=.66, hi=1.36, h=.021, name="torso", w=w_torso, extra=None):
    def f(P):
        Q = flat(P); d = ell(Q, (0, .775, -.155), (.150 * slim, .100, .125)); d = su(d, cap(Q, (0, .80, -.165), (0, .98, -.215), .108 * slim, .112 * slim), .06); d = su(d, ell(Q, (0, 1.115, -.270), (.168 * slim, .160, .120)), .06); d = su(d, cap(Q, (.03, 1.225, -.295), (.165 * slim, 1.215, -.295), .066, .062), .05); d = su(d, cap(Q, (0, 1.24, -.295), (0, 1.31, -.320), .070, .062), .04) - grow; return extra(Q, d) if extra else d
    M.clay(f, (-.26, lo, -.43), (.26, hi, -.0), h, mat, w, x, name=name); return f


# ------------------------------------------------------------------ 1: the sky knight
def shoulder(P0, r, th0, th1, tip, flare, span=1.75):
    """One lame of a pauldron: a band around a pole that leans towards the neck."""
    p = unit(V3(-.42, .90, .02)); e1 = unit(V3(.90, .42, 0)); e2 = np.cross(e1, p)
    def f(u, v): a = (u - .5) * 2 * span; t = th0 + (th1 + tip * np.maximum(0, np.cos(a)) ** 3 - .12 * (np.abs(u - .5) * 2) ** 4 - th0) * v; q = r * (1 + flare * v ** 3); return P0 + ((np.cos(t) * q)[..., None] * p + (np.sin(t) * np.cos(a) * q)[..., None] * e1 + (np.sin(t) * np.sin(a) * q)[..., None] * e2 * 1.05)
    return f
def edge(P, sides="b"):
    """The rim of a plate: b bottom, a all round."""
    return P[-1] if sides == "b" else np.concatenate([P[0], P[1:, -1], P[-1, -2::-1], P[-2::-1, 0]])

def knight():
    M = Model(); face(M); limbs(M, CLOTH, METAL, HIDE, CLOTH, METAL, bx=1.); saddle(M, CLOTH2, HIDE, TRIM, tall=.92)
    torso(M, CLOTH)
    # breastplate with a ridge, laid over the padded coat; a gold line at the neck and at the waist
    def bp(Q, d): d = su(d - .016, cap(Q, (0, 1.19, -.385), (0, .98, -.345), .020, .012), .05); d = si(d, Q[..., 1] - 1.262 + 1.1 * np.maximum(0, .10 - Q[..., 0]) * (Q[..., 2] < -.28), .012); d = si(d, .945 - Q[..., 1] + .10 * Q[..., 0], .012); return cut(d, cap(Q, (.235, 1.20, -.50), (.235, 1.20, 0), .075, .075), .02)
    f = torso(M, METAL, lo=.90, hi=1.33, h=.0175, x=1., extra=bp, name="breastplate"); M.over.append(M.sol.pop())
    t = np.linspace(0, 2 * np.pi, 37)[:-1]
    def round_(y, r0, off, dy=0.):      # a line drawn round the body at a height
        d = np.stack([np.sin(t), 0 * t, -np.cos(t)], -1); o = np.stack([0 * t, y + dy * np.cos(t), np.full(36, -.26 if y > 1.1 else -.21)], -1); q = np.full(36, r0)
        for _ in range(60): q -= np.clip(f(o + d * q[:, None]), -.02, .02)
        return o + d * (q + off)[:, None], d
    L, n = round_(.957, .25, .002); strap(M, L, n, .050, .012, TRIM, w_torso, 0., True, "waist band"); V, N, T = disc(L[0] + n[0] * .010, n[0], .040, .014, 18); M.add(V, N, T, TRIM, w_torso, name="buckle"); V, N, T = ball(L[0] + n[0] * .024, (.018, .018, .010)); M.add(V, N, T, GLOW, w_torso, ao=1., name="gem")
    a, b, c = loop([(.0, 1.198, -.418), (.052, 1.242, -.392), (.094, 1.285, -.335), (.085, 1.296, -.270), (0, 1.296, -.232), (-.085, 1.296, -.270), (-.094, 1.285, -.335), (-.052, 1.242, -.392)], .0125, 6, n=40); M.add(a, b, c, TRIM, BUST, name="gorget rim"); M.clay(lambda P: ell(P, (0, 1.285, -.312), (.082, .036, .080)), (-.10, 1.24, -.41), (.10, 1.33, -.22), .018, METAL, BUST, name="gorget")
    # pauldrons: three lames each, edged with gold; the first one stands up beside the neck
    for i, (r, a0, a1, tip, fl) in enumerate(((.128, 1.52, 2.02, .16, .05), (.138, 1.08, 1.62, .18, .06), (.150, .22, 1.18, .24, .07))):
        V, N, T, u, v, ao, P, Q = plate(shoulder(SHO + (.012, -.004, .004), r, a0, a1, tip, fl), 18, 6 if i < 2 else 9, .009, away=SHO)
        w = w_shell((.75, .60, .42)[i]); M.both(V, N, T, PLATE, w, x=u, y=v, al=1. if i == 2 else 2., ao=ao, name="pauldron"); a, b, c = tube(edge(P), np.full(19, .0095), 5); M.both(a, b, c, TRIM, w, name="pauldron rim")
        if i == 2:
            def fin(u, v): a = (u - .5) * 2.0; return SHO + np.stack([-.045 - .012 * np.cos(a * 1.4) - .012 * v, .118 + (.075 * np.cos(a * 1.35) ** 2 + .008) * v, .012 + .105 * a], -1)
            V, N, T, u, v, ao, P2, Q = plate(fin, 12, 3, .008); M.both(V, N, T, PLATE, w, x=u, y=v, al=2., name="fin"); a, b, c = tube(P2[-1], np.full(13, .0085), 5); M.both(a, b, c, TRIM, w, name="fin rim")
    # elbow and knee caps with a small wing, flared cuffs, plates on the thighs, greaves
    e = unit(unit(ELB - SHO) - unit(WRI - ELB)); V, N, T = disc(ELB + e * .022, e, .070, .040, 20, .5); M.both(V, N, T, METAL, FORE, x=0., name="elbow"); d = unit(WRI - ELB); s = unit(np.cross(d, (0, 1, 0))); m = np.cross(s, d)
    def cuff(u, v): a = u * 2 * np.pi; r = .044 + .030 * (1 - v) ** 1.6; o = WRI - d * .012 - d * .135 * (1 - v)[..., None]; return o + s * (np.cos(a) * r)[..., None] + m * (np.sin(a) * r)[..., None]
    V, N, T, u, v, ao, P, Q = plate(cuff, 16, 5, .006, away=WRI - d * .08); M.both(V, N, T, PLATE, FORE, x=(u * 2) % 1, y=1 - v, al=2., ao=ao, name="cuff"); a, b, c = tube(P[0], np.full(17, .0085), 5); M.both(a, b, c, TRIM, FORE, name="cuff rim")
    kd = unit(unit(KNEE - HIP) - unit(ANK - KNEE)); V, N, T = disc(KNEE + kd * .048, kd, .080, .036, 18, .6); M.both(V, N, T, METAL, CHEST, x=0., name="knee"); V, N, T = disc(KNEE + kd * .096, kd, .026, .012, 12); M.both(V, N, T, TRIM, CHEST, name="knee boss")
    ax = unit(KNEE - HIP); o1 = unit(np.cross(ax, (0, 0, -1.))); o1 = o1 * np.sign(o1[1]); o2 = np.cross(ax, o1); o2 = o2 * np.sign(o2[0])
    for i, (l0, l1, r) in enumerate(((.20, .40, .100), (.03, .26, .112))):
        def tas(u, v): a = (u - .42) * 2.7; q = l0 + (l1 - l0 + .035 * np.cos(a * 1.3)) * v; return HIP + ax * q[..., None] + (o1 * np.cos(a)[..., None] + o2 * np.sin(a)[..., None]) * (r + .012 * v)[..., None]
        V, N, T, u, v, ao, P, Q = plate(tas, 10, 4, .008, away=HIP + ax * (l0 + l1) / 2); M.both(V, N, T, PLATE, CHEST, x=u, y=v, al=2., ao=ao, name="tasset"); a, b, c = tube(edge(P, "a"), np.full(len(edge(P, "a")), .0075), 5); M.both(a, b, c, TRIM, CHEST, name="tasset rim")
    # helmet: open face, a comb on top, a gold brow, wings of white enamel swept back
    c = HC
    def helm(P):
        Q = flat(P) - c; o = su(ell(Q, (0, .026, .018), (.112, .126, .132)), cap(Q, (0, -.045, .045), (0, -.085, .070), .098, .105), .05); o = su(o, cap(Q, (0, .120, -.060), (0, .118, .085), .020, .018), .04); d = o; face_ = box(Q, (0, -.055, -.125), (.066, .108, .105), .028); d = cut(d, face_, .006); return si(d, -.098 + .035 * sm(0, -.08, Q[..., 2]) - Q[..., 1], .006)
    M.clay(helm, c + (-.135, -.125, -.14), c + (.135, .165, .19), .0115, METAL, HEAD, lambda V: np.clip(((V - c)[:, 1] + .02) / .04, 0, 1), name="helmet"); M.over.append(M.sol[-1])
    b_ = [c + p for p in ((0, .062, -.128), (.040, .058, -.119), (.070, .036, -.092), (.074, -.010, -.076), (.066, -.060, -.066), (.058, -.080, -.060))]; q = D.bezier([p * (-1, 1, 1) for p in b_[:0:-1]] + b_, 31); a, b, t_ = tube(q, np.full(31, .0095), 6); M.add(a, b, t_, TRIM, HEAD, ao=1., name="brow rim"); a, b, t_ = tube(D.bezier([c + p for p in ((0, .060, -.134), (0, .112, -.110), (0, .163, -.040), (0, .165, .050), (0, .118, .130), (0, .030, .168), (0, -.060, .176))], 24), np.linspace(.013, .008, 24), 6); M.add(a, b, t_, TRIM, HEAD, ao=1., name="comb"); V, N, T = ball(c + (0, .070, -.138), (.015, .021, .012)); M.add(V, N, T, GLOW, HEAD, ao=1., name="gem")
    o = c + (.112, .020, -.005); V, N, T = disc(o, (1, .05, -.1), .036, .016, 16); M.both(V, N, T, TRIM, HEAD, name="wing boss")
    ribs = [D.bezier([o + (.010, .012, 0), o + (.045, .012, .0) + V3(0, math.sin(a), math.cos(a)) * l * .42, o + (.050 - .010 * k, .0, .0) + V3(0, math.sin(a - .20), math.cos(a - .20)) * l], 12) for k, (a, l) in enumerate(((1.12, .335), (.66, .300), (.20, .225), (-.24, .130)))]      # small dragon wings: four ribs and the skin between them
    for k in range(4): a, b, t_ = tube(ribs[k], np.linspace(.0115 - .0012 * k, .0030, 12), 6, tip=True); M.both(a, b, t_, TRIM, HEAD, ao=1., name="rib")
    for k in range(3):
        def web(u, v): bow = 4 * u * (1 - u); t = np.clip(v * (1 - .30 * bow * v ** 1.4), 0, 1) * 11; i = np.clip(t.astype(int), 0, 10); f = (t - i)[..., None]; A = ribs[k][i] * (1 - f) + ribs[k][i + 1] * f; B = ribs[k + 1][i] * (1 - f) + ribs[k + 1][i + 1] * f; return A + (B - A) * u[..., None] + np.stack([.012 * bow * v, 0 * u, 0 * u], -1)
        V, N, T, u, v, ao, P, Q = plate(web, 5, 8, .003); M.both(V, N, T, CLOTH2, HEAD, ao=np.clip(.55 + .5 * v, 0, 1), name="web")
    # a short tail of hair under the helmet
    tr = [tail_hair(M, sg, ((.026, 1.398, -.215), (.036, 1.372, -.110), (.044, 1.350, .040), (.050, 1.318, .200)), 9, .080, .0180) for sg in (1, -1)]
    for i, (x, l) in enumerate(((-.048, .040), (-.022, .052), (.006, .046), (.034, .050), (.056, .036))): q = [c + (x * .8, .062, -.112 + 2.2 * x * x), c + (x, .046 - .1 * abs(x), -.119 + 3 * x * x), c + (x * 1.12 + .006, .056 - l, -.112 + 4 * x * x)]; lock(M, q, lambda u: .0125 * (1 - u) ** .7 + .001, None, 5, 6, .5, y=.6)
    # cape: pinned under the pauldrons by two bosses and a chain
    sew = cape(M, 1.76, .205, 1.262, -.150, curve=.06)
    for sg in (1, -1): V, N, T = disc((sg * .118, 1.232, -.392), (sg * .3, .3, -1), .036, .014, 16); M.add(V, N, T, TRIM, BUST, name="clasp"); V, N, T = ball((sg * .122, 1.238, -.412), (.013, .013, .008)); M.add(V, N, T, GLOW, BUST, ao=1., name="gem")
    a, b, t_ = tube(D.bezier([(-.10, 1.222, -.408), (-.05, 1.192, -.428), (0, 1.182, -.436), (.05, 1.192, -.428), (.10, 1.222, -.408)], 17), .0062 + .0028 * (np.arange(17) % 2), 5); M.add(a, b, t_, TRIM, BUST, name="chain")
    M.write("rider1.bin", joints(tr, sew), 2.4)

# ------------------------------------------------------------------ 2: the rider of the north
def w_mantle(V): return (lambda t: (lambda B, W: (np.where(V[:, :1] < 0, MIR[B], B), W))(*mix2(BUST, ARM, t)))(.60 * sm(.13, .30, np.abs(V[:, 0])))
def girdle(f, y, off, dy=0., n=36, z=-.21):
    """A line drawn round the body at a height."""
    t = np.linspace(0, 2 * np.pi, n, endpoint=False); d = np.stack([np.sin(t), 0 * t, -np.cos(t)], -1); o = np.stack([0 * t, y + dy * np.cos(t), np.full(n, z)], -1); q = np.full(n, .30)
    for _ in range(70): q -= np.clip(f(o + d * q[:, None]), -.02, .02)
    return o + d * (q + off)[:, None], d

def north():
    M = Model(); c = HC; face(M, war=True); limbs(M, CLOTH, HIDE2, HIDE, CLOTH, HIDE, ra=(.066, .055, .040)); saddle(M, FUR, HIDE, TRIM, tall=.87, fur=True); torso(M, CLOTH, 1.02)
    # leather jerkin, a broad belt with a bronze plate, studded bands across the chest
    def jk(Q, d): d = su(d - .014, ell(Q, (.0, .80, -.165), (.170, .10, .150)), .05); d = si(d, Q[..., 1] - 1.250, .012); d = si(d, .748 - Q[..., 1], .010); return cut(d, cap(Q, (.245, 1.20, -.50), (.245, 1.20, 0), .080, .080), .02)
    f = torso(M, HIDE, 1.02, lo=.72, hi=1.31, h=.020, extra=jk, name="jerkin"); M.over.append(M.sol.pop()); L, n = girdle(f, .925, .001); strap(M, L, n, .085, .013, HIDE2, w_torso, None, True, "belt", 0); V, N, T = disc(L[0] + n[0] * .008, n[0], .056, .016, 22); M.add(V, N, T, TRIM, w_torso, name="buckle"); V, N, T = disc(L[0] + n[0] * .028, n[0], .022, .008, 12); M.add(V, N, T, METAL, w_torso, name="buckle")
    for i in (4, 8, 28, 32): V, N, T = disc(L[i] + n[i] * .012, n[i], .024, .007, 10); M.add(V, N, T, TRIM, w_torso, name="belt boss")
    for y in (1.02, 1.095):
        L, n = girdle(f, y, .001, z=-.24); k = 9; seg = np.r_[36 - k:36, 0:k + 1]; strap(M, L[seg], n[seg], .034, .010, HIDE2, w_torso, None, False, "chest band", 9)
    # the mantle: thick fur over the shoulders, lying back in the wind, a bronze brooch
    def fm(P): Q = flat(P); d = su(ell(Q, (0, 1.232, -.262), (.255, .080, .172)), ell(Q, (.222, 1.196, -.285), (.122, .108, .142)), .09); return cut(d, cap(Q, (0, 1.20, -.355), (0, 1.40, -.385), .060, .078), .04)
    lo, hi = (-.37, 1.05, -.47), (.37, 1.35, -.06); M.clay(fm, lo, hi, .030, FUR, w_mantle, x=.45, y=.3, name="mantle"); V, N, T = sculpt(fm, lo, hi, .03); P, Q = scatter(V, N, T, 430, 7, lambda p, q: q[1] > -.55 or abs(p[0]) > .25); fl = np.stack([P[:, 0] * 2.2, np.full(len(P), -.85), .55 + (P[:, 2] + .28) * 3.0], -1); tufts(M, P, Q, fl, .104, .0200, w_mantle, 3, 4, lift=.42)
    V, N, T = disc((.0, 1.196, -.432), (0, .25, -1), .044, .014, 20); M.add(V, N, T, TRIM, BUST, name="brooch"); V, N, T = ball((0, 1.200, -.450), (.018, .018, .010)); M.add(V, N, T, GLOW, BUST, ao=1., name="amber")
    # hood of leather lined with fur, an iron circle with rivets, two horns
    def hood(P):
        Q = flat(P) - c; o = su(ell(Q, (0, .024, .020), (.114, .130, .134)), cap(Q, (0, -.050, .040), (0, -.130, .045), .100, .108), .06); o = su(o, cap(Q, (0, .135, -.06), (0, .120, .10), .010, .012), .035); d = o; return si(cut(d, box(Q, (0, -.080, -.125), (.071, .134, .100), .045), .008), -.158 - Q[..., 1], .008)
    M.clay(hood, c + (-.135, -.17, -.145), c + (.135, .165, .18), .0135, HIDE, HEAD, name="hood"); M.over.append(M.sol[-1]); rim = D.bezier([c + p for p in ((-.072, -.150, -.070), (-.077, -.070, -.076), (-.074, .000, -.086), (-.050, .050, -.112), (0, .062, -.126), (.050, .050, -.112), (.074, .000, -.086), (.077, -.070, -.076), (.072, -.150, -.070))], 40); nn = unit(rim - (c + (0, -.03, -.02)) + (0, 0, -.06)); tufts(M, rim, nn, np.stack([rim[:, 0] * 6, (rim[:, 1] - c[1]) * 5, np.full(40, .55)], -1), .042, .0150, HEAD, 9, 4, lift=.6)
    a = np.linspace(0, 2 * np.pi, 33)[:-1]; b = c + np.stack([.121 * np.sin(a), .066 - .012 * np.cos(a) + 0 * a, .022 - .140 * np.cos(a)], -1); g = np.stack([np.sin(a), .25 + 0 * a, -np.cos(a)], -1); strap(M, b, g, .030, .008, METAL, HEAD, 0., True, "iron circle", 8); V, N, T = disc(b[0] + g[0] * .008, g[0] * (1, .2, 1), .022, .010, 12); M.add(V, N, T, TRIM, HEAD, name="brow boss")
    h = D.bezier([c + p for p in ((.098, .072, .012), (.168, .092, .030), (.236, .150, .040), (.262, .238, .010), (.244, .318, -.050))], 20); u = np.linspace(0, 1, 20); V, N, T = tube(h, .0370 * (1 - u) ** .62 + .0025, 11, tip=True); q = np.concatenate([np.repeat(u, 11), [1.]]); M.both(V, N, T, HORN, HEAD, x=1.05 - q * 1.1, al=q, ao=1., name="horn")
    for t, w_ in ((1, .046), (4, .039)): d = unit(h[t + 1] - h[t]); V, N, T = tube(np.array([h[t] - d * .012, h[t] - d * .007, h[t] + d * .007, h[t] + d * .012]), np.array([w_ * .90, w_, w_, w_ * .90]), 14); M.both(V, N, T, TRIM, HEAD, ao=1., name="horn ring")
    # two long braids, a few short locks on the brow
    tr = []
    for sg in (1, -1): L, J, wt = trail([np.array(p) * (sg, 1, 1) for p in ((.066, 1.420, -.432), (.120, 1.352, -.420), (.180, 1.345, -.270), (.212, 1.362, -.090), (.232, 1.350, .100), (.245, 1.315, .290))], sg); tr.append(J); braid(M, L, wt, .0255, .0165)
    for x, l in ((-.050, .034), (-.030, .044), (-.008, .036), (.016, .046), (.040, .038)): lock(M, [c + (x * .8, .064, -.110 + 2 * x * x), c + (x, .044, -.119 + 3 * x * x), c + (x * 1.15 + .008, .052 - l, -.113 + 4 * x * x)], lambda u: .0135 * (1 - u) ** .7 + .001, None, 5, 6, .5, y=.5)
    # fur at the wrists and round the boots, laces, bronze knees
    d = unit(WRI - ELB); s_ = unit(np.cross(d, (0, 1, 0))); m = np.cross(s_, d); a = np.linspace(0, 2 * np.pi, 15)[:-1]; o = ELB + d * .060; q = np.concatenate([o + d * k + s_ * (np.cos(a + k * 9) * .054)[:, None] + m * (np.sin(a + k * 9) * .054)[:, None] for k in (0., .028)]); g = np.concatenate([s_ * np.cos(a + k * 9)[:, None] + m * np.sin(a + k * 9)[:, None] for k in (0., .028)])
    for sg in (1, -1): z = V3(sg, 1, 1); tufts(M, q * z, g * z, np.tile(-d * z, (len(q), 1)), .062, .0180, FORE if sg > 0 else FORE_L, 11, 4, lift=.5)
    for t in (.40, .60, .80): L = WRI + (ELB - WRI) * (1 - t) * .8; k = .042 + .012 * (1 - t); e = np.stack([L + s_ * math.cos(x) * k + m * math.sin(x) * k for x in np.linspace(0, 2 * np.pi, 15)]); V, N, T = tube(e, np.full(15, .0060), 5, up=tuple(d)); M.both(V, N, T, HIDE, FORE, x=1., name="lace")
    k = unit(ANK - KNEE); s2 = unit(np.cross(k, (0, 0, 1.))); m2 = np.cross(s2, k); q0 = KNEE + (ANK - KNEE) * .30; q = np.concatenate([q0 + k * z + s2 * (np.cos(a + z * 9) * .083)[:, None] + m2 * (np.sin(a + z * 9) * .083)[:, None] for z in (0., .03)]); g = np.concatenate([s2 * np.cos(a + z * 9)[:, None] + m2 * np.sin(a + z * 9)[:, None] for z in (0., .03)])
    for sg in (1, -1): z = V3(sg, 1, 1); tufts(M, q * z, g * z, np.tile((k * .8 + V3(0, .2, .3)) * z, (len(q), 1)), .080, .0240, CHEST, 13, 4, lift=.5)
    for t in (.52, .68, .84): L = KNEE + (ANK - KNEE) * t; w_ = .080 - .022 * (t - .5) * 2; e = np.stack([L + s2 * math.cos(x) * w_ + m2 * math.sin(x) * w_ for x in np.linspace(0, 2 * np.pi, 17)]); V, N, T = tube(e, np.full(17, .0075), 5, up=tuple(k)); M.both(V, N, T, HIDE2, CHEST, name="boot lace")
    kd = unit(unit(KNEE - HIP) - unit(ANK - KNEE)); V, N, T = disc(KNEE + kd * .062, kd, .058, .022, 18, .6); M.both(V, N, T, TRIM, CHEST, name="knee")
    sew = cape(M, 1.52, .235, 1.225, -.135, curve=.05); M.write("rider2.bin", joints(tr, sew), 2.4)

# ------------------------------------------------------------------ 3: the rider of the runes
def runes():
    M = Model(); c = HC; face(M, elf=True); limbs(M, CLOTH, HIDE, HIDE, CLOTH, HIDE, ra=(.056, .046, .032), rl=(.086, .072, .052)); saddle(M, CLOTH2, HIDE, TRIM, tall=.86); torso(M, CLOTH, .93)
    # a fitted coat, a corselet of silver leaves, a sash with a light
    f = torso(M, HIDE2, .93, lo=.74, hi=1.33, h=.020, extra=lambda Q, d: si(si(d - .010, .780 - Q[..., 1], .01), Q[..., 1] - 1.215 + .9 * np.maximum(0, .11 - Q[..., 0]) * (Q[..., 2] < -.28), .01), name="coat"); M.over.append(M.sol.pop()); L, n = girdle(f, .940, .001); strap(M, L, n, .040, .010, TRIM, w_torso, 0., True, "sash")
    def leaf(p, wide, mat, w, nu=4, nv=8, up=(0, 0, -1), dome=.30, both=True, glow=True, s=2.):
        L = D.bezier(p, 41); wd = lambda v: wide * np.sin(np.pi * np.clip(v, 0, 1) ** .72) ** .85 + .0015; V, N, T, u, v, ao, P, Q = blade(p, wd, nu, nv, .006, dome, up); M.both(V, N, T, mat, w, x=.18 + .64 * u, y=.18 + .64 * v, al=s, ao=np.clip(ao * (.55 + .6 * v), 0, 1), name="leaf"); e = np.concatenate([P[:, 0], P[-2::-1, -1]]); a, b, t_ = tube(e, np.full(len(e), .0058), 5); M.both(a, b, t_, TRIM, w, ao=1., name="leaf rim")
        if glow: k = P[1:-1, nu // 2] + Q[1:-1, nu // 2] * .0035; a, b, t_ = tube(k, .0062 * np.sin(np.pi * np.linspace(.12, 1, len(k))) + .001, 5); M.both(a, b, t_, GLOW, w, ao=1., name="vein")
    for i in range(3): x = (.0, .062, .118)[i]; z = (-.408, -.395, -.355)[i]; leaf([(x * .55 + .010, .955, -.362 + .02 * i), (x + .010, 1.05, z + .008), (x * 1.08 + .012, 1.165 - .012 * i, z + .012 + .010 * i)], .040, PLATE, BUST, 4, 7, (0, 0, -1), .25, glow=i == 0)
    V, N, T = disc(L[0] + n[0] * .010, n[0], .032, .012, 16); M.add(V, N, T, TRIM, w_torso, name="clasp"); V, N, T = ball(L[0] + n[0] * .024, (.018, .018, .010)); M.add(V, N, T, GLOW, w_torso, ao=1., name="gem")
    # leaves on the shoulders, swept back like small wings
    for i, (dr, l, wd, y0) in enumerate(((V3(.52, .34, .78), .330, .070, .080), (V3(.80, .06, .60), .300, .074, .060), (V3(.86, -.36, .36), .245, .070, .030))):
        dr = unit(dr); o = SHO + V3(-.030 + .022 * i, y0, -.055 + .014 * i); up = unit(np.cross(np.cross(dr, V3(.2, 1, 0)), dr) + V3(.25 * i, 0, 0)); leaf([o, o + dr * l * .5 + up * .030, o + dr * l + up * (.010 + .014 * (2 - i))], wd, PLATE, w_shell((.30, .45, .60)[i]), 6, 11, tuple(up), .38)
    # forearms and shins: one long leaf each
    d = unit(WRI - ELB); m = unit(V3(.55, .75, -.1) - d * (V3(.55, .75, -.1) @ d)); leaf([WRI - d * .010 + m * .040, WRI - d * .12 + m * .060, ELB - d * .015 + m * .064], .046, PLATE, FORE, 4, 8, tuple(m), .45); k = unit(ANK - KNEE); m = unit(V3(.65, .55, -.45) - k * (V3(.65, .55, -.45) @ k)); leaf([ANK + m * .058, ANK - k * .20 + m * .078, KNEE + m * .086 - k * .02], .060, PLATE, CHEST, 4, 8, tuple(m), .45)
    # the skirts of the coat over the thighs
    ax = unit(KNEE - HIP); o1 = unit(np.cross(ax, (0, 0, -1.))); o1 = o1 * np.sign(o1[1]); o2 = np.cross(ax, o1); o2 = o2 * np.sign(o2[0])
    def skirt(u, v): a = (u - .46) * 3.0; q = -.02 + (.37 + .06 * np.cos(a * 1.2)) * v; return HIP + ax * q[..., None] + (o1 * np.cos(a)[..., None] + o2 * np.sin(a)[..., None]) * (.104 + .012 * v + .006 * np.sin(u * 19) * v)[..., None]
    V, N, T, u, v, ao, P, Q = plate(skirt, 16, 7, .006, away=HIP + ax * .15); M.both(V, N, T, CLOTH2, CHEST, x=u, y=v, ao=ao, name="skirt flap")
    # the hood, long and pointed, a silver line and a line of light along its edge
    def hood(P):
        Q = flat(P) - c; o = su(ell(Q, (0, .028, .024), (.120, .134, .138)), cap(Q, (0, .085, .080), (0, .080, .300), .080, .010), .09); o = su(o, cap(Q, (0, -.060, .035), (0, -.150, .055), .106, .112), .06); sh = ell(Q, (0, -.205, .100), (.215, .085, .165)); o = su(o, sh, .07); d = o; return cut(d, su(box(Q, (0, -.060, -.125), (.076, .122, .108), .055), cap(Q, (0, -.13, -.15), (0, -.26, -.17), .070, .090), .05), .008)
    M.clay(hood, c + (-.225, -.30, -.145), c + (.225, .17, .33), .0170, CLOTH2, lambda V: mix2(BUST, HEAD, sm(c[1] - .19, c[1] - .07, V[:, 1])), name="hood"); M.over.append(M.sol[-1]); fp = [(0, .072, -.122), (.042, .062, -.112), (.074, .020, -.084), (.081, -.050, -.070), (.072, -.118, -.066)]; e = D.bezier([c + V3(*p) * (-1, 1, 1) for p in fp[:0:-1]] + [c + V3(*p) for p in fp], 41); wh = lambda V: mix2(BUST, HEAD, sm(c[1] - .19, c[1] - .07, V[:, 1])); a, b, t_ = tube(e, np.full(41, .0085), 6); M.add(a, b, t_, TRIM, wh, ao=1., name="hood rim"); g = unit(e - c + (0, .02, .10)); a, b, t_ = tube(e + g * .017 + (0, 0, .016), np.maximum(.0048 * np.sin(np.linspace(0, np.pi, 41)) ** .5, .0006), 5); M.add(a, b, t_, GLOW, wh, ao=1., name="hood light")
    q = D.bezier([c + p for p in ((0, .044, -.136), (0, .078, -.133), (0, .100, -.120))], 6); a, b, t_ = tube(q, np.array([.003, .010, .0125, .0105, .006, .002]), 6, .8); M.add(a, b, t_, GLOW, HEAD, ao=1., name="brow light"); V, N, T = ball(c + (0, .060, -.128), (.014, .026, .008)); M.add(V, N, T, TRIM, HEAD, ao=1., name="brow")
    t = np.linspace(.35, 2.35, 26); o = c + (0, .030, .030); q = np.full(26, .30); g = np.stack([0 * t, np.sin(t + .0), -np.cos(t + .0)], -1)      # a line of light from the brow over the crown to the point
    for _ in range(90): q -= np.clip(hood(o + g * q[:, None]), -.015, .015)
    e = o + g * (q + .002)[:, None]; a, b, t_ = tube(e, .0062 * np.sin(np.linspace(.25, np.pi, 26)) ** .6 + .0005, 5); M.add(a, b, t_, GLOW, HEAD, ao=1., name="crown light")
    for x in (-.026, .026): z = e + (x, 0, 0); z[:, 1] -= .003; a, b, t_ = tube(z, .0040 * np.sin(np.linspace(.25, np.pi, 26)) ** .6 + .0005, 5); M.add(a, b, t_, TRIM, HEAD, ao=1., name="crown silver")
    # moon-pale hair, out of the hood and over the shoulders
    tr = [tail_hair(M, sg, ((.064, 1.500, -.455), (.088, 1.400, -.455), (.140, 1.345, -.340), (.178, 1.372, -.150), (.196, 1.375, .070), (.206, 1.345, .310)), 8, .050, .0125, 21, .35) for sg in (1, -1)]
    for x, l, k in ((-.060, .110, .010), (-.046, .075, .004), (-.024, .040, .010), (.012, .046, .012), (.040, .070, .012), (.060, .115, .004)): lock(M, [c + (x * .55, .076, -.110 + 1.5 * x * x), c + (x * .95, .050, -.116 + 3 * x * x), c + (x * 1.10 + k * .3, .060 - l * .6, -.112 + 5.5 * x * x), c + (x * 1.12 + k, .060 - l, -.100 + 6.5 * x * x)], lambda u: .0125 * np.sin(np.pi * np.clip(u * .75 + .25, 0, 1)) ** .7 + .0008, None, 5, 8, .5, y=.6)
    sew = cape(M, 2.00, .205, 1.262, -.128, nv=40, curve=.0, notch=.30); M.write("rider3.bin", joints(tr, sew), 2.4)

def engraving():
    """The scrolls cut in the armour: vines that turn on themselves, a tile that repeats. Red, green: slope; blue: height."""
    from PIL import Image
    from scipy.spatial import cKDTree
    from scipy import ndimage as ndi
    N = 512; pts = []; rad = []
    def curl(cx, cy, a0, turn, r0, w, leaf=True):
        t = np.linspace(0, 1, 260); a = a0 + turn * t; r = r0 * (1 - t) ** .85 + .006; x = cx + r * np.cos(a); y = cy + r * np.sin(a); pts.append(np.stack([x, y], 1)); rad.append(w * (1 - .45 * t)); pts.append(np.array([[cx, cy]])); rad.append(np.array([w * 1.7]))
        if leaf:
            for q, l in ((.12, .075), (.30, .062), (.48, .046)):
                i = int(q * 259); d = a[i] + (.55 if turn > 0 else -.55); u = np.linspace(0, 1, 40); lx = x[i] + np.cos(d) * l * u + np.cos(d + 1.57) * l * .25 * u * u; ly = y[i] + np.sin(d) * l * u + np.sin(d + 1.57) * l * .25 * u * u; pts.append(np.stack([lx, ly], 1)); rad.append(.017 * np.sin(np.pi * np.clip(u * .9 + .08, 0, 1)) * (l / .06))
    for cx, cy, s in ((.25, .25, 1), (.75, .25, -1), (.25, .75, -1), (.75, .75, 1)): curl(cx, cy, 1.57 * (1 if cy < .5 else -1), s * 9.6, .225, .0135)
    for x0 in (0, .5):
        t = np.linspace(0, 1, 300); pts.append(np.stack([x0 + .03 * np.sin(2 * np.pi * t * 2), t], 1)); rad.append(np.full(300, .012))
    P = np.minimum(np.concatenate(pts) % 1.0, 1 - 1e-9); R = np.concatenate(rad); tr = cKDTree(P, boxsize=1.0); yy, xx = np.mgrid[0:N, 0:N] / N; d, i = tr.query(np.stack([xx.ravel(), yy.ravel()], 1), k=12, workers=-1); h = np.clip((R[i] - d) / .0075, 0, 1).max(1).reshape(N, N); h = ndi.gaussian_filter(h, 1.6, mode="wrap"); g = np.random.default_rng(4).random((N, N)); g = ndi.gaussian_filter(g, 1.2, mode="wrap"); h = np.clip(h + (g - .5) * .35 * (1 - h), 0, 1)
    gx = (np.roll(h, -1, 1) - np.roll(h, 1, 1)) * .5; gy = (np.roll(h, -1, 0) - np.roll(h, 1, 0)) * .5; im = np.stack([.5 + gx * 3, .5 + gy * 3, h], -1); f = os.path.join(OUT, "engrave.jpg"); Image.fromarray((np.clip(im, 0, 1) * 255 + .5).astype(np.uint8)).save(f, quality=84, subsampling=0); print("engrave.jpg", os.path.getsize(f) // 1024, "KB")

if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    engraving()
    for k in WHO: (knight, north, runes)[k - 1]()
