"""Draws the reward chest, coin and star of the celebration layer (ui/fx/Celebration.kt).

Everything is modelled here with distance functions and rendered by a small path tracer: no downloaded model, no
generated picture. Needs numpy, numba and Pillow.

    python scripts/make_celebration_art.py --preview     one small picture of each, in .tmp/fete/
    python scripts/make_celebration_art.py               the files of res/drawable-nodpi (a few minutes)
"""
import argparse, math, os, time
os.environ.setdefault("NUMBA_NUM_THREADS", "8")
import numpy as np
from numba import njit, prange
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, "..", "app", "src", "main", "res", "drawable-nodpi")
TMP = os.path.join(HERE, "..", ".tmp", "fete")

# the chest: half width, half depth, height of the box, radius of the lid; hinge at the back of the top edge
HX, HZ, HB = 0.92, 0.62, 0.78
WOOD, GOLD, COIN, STAR, DARK = 1, 2, 3, 4, 5
CHEST, ONECOIN, ONESTAR = 0, 1, 2


@njit(fastmath=True, inline="always")
def smin(a, b, k):
    h = max(k - abs(a - b), 0.0) / k
    return min(a, b) - h * h * k * 0.25


@njit(fastmath=True, inline="always")
def rbox(x, y, z, bx, by, bz, r):
    qx = abs(x) - bx + r; qy = abs(y) - by + r; qz = abs(z) - bz + r
    ox = max(qx, 0.0); oy = max(qy, 0.0); oz = max(qz, 0.0)
    return math.sqrt(ox * ox + oy * oy + oz * oz) + min(max(qx, max(qy, qz)), 0.0) - r


@njit(fastmath=True, inline="always")
def frame(x, y, z, bx, by, bz, e, r):
    """The twelve edges of a box, rounded."""
    px = abs(x) - bx; py = abs(y) - by; pz = abs(z) - bz
    qx = abs(px + e) - e; qy = abs(py + e) - e; qz = abs(pz + e) - e
    def_l = 1e9
    for k in range(3):
        if k == 0: a, b, c = px, qy, qz
        elif k == 1: a, b, c = qx, py, qz
        else: a, b, c = qx, qy, pz
        a += r; b += r; c += r
        oa = max(a, 0.0); ob = max(b, 0.0); oc = max(c, 0.0)
        d = math.sqrt(oa * oa + ob * ob + oc * oc) + min(max(a, max(b, c)), 0.0) - r
        if d < def_l: def_l = d
    return def_l


@njit(fastmath=True, inline="always")
def star2(x, y, r, rf):
    """Five-pointed star (distance), pointing up."""
    k1x, k1y = 0.809016994375, -0.587785252292
    x = abs(x)
    m = 2.0 * max(k1x * x + k1y * y, 0.0); x -= m * k1x; y -= m * k1y
    m = 2.0 * max(-k1x * x + k1y * y, 0.0); x += m * k1x; y -= m * k1y
    x = abs(x); y -= r
    bax = rf * 0.587785252292; bay = rf * 0.809016994375 - 1.0
    h = min(max((x * bax + y * bay) / (bax * bax + bay * bay), 0.0), r)
    dx = x - bax * h; dy = y - bay * h
    s = y * bax - x * bay
    d = math.sqrt(dx * dx + dy * dy)
    return d if s > 0 else -d


@njit(fastmath=True, inline="always")
def coin_sd(x, y, z, r):
    """Coin lying in the xz plane: thick rim, sunk field, raised star on both faces."""
    q = math.sqrt(x * x + z * z); ay = abs(y); t = r * 0.115
    a = q - r + 0.03 * r; b = ay - t + 0.03 * r
    body = math.sqrt(max(a, 0.0) ** 2 + max(b, 0.0) ** 2) + min(max(a, b), 0.0) - 0.03 * r
    if body > 0.22 * r: return body - 0.11 * r      # (the star stands a little proud of the rim)
    dome = 0.055 * r * max(1 - (q / (0.80 * r)) ** 2, 0.0)          # a slightly bulging face catches the light
    dish = max(q - r * 0.80, t * 0.34 + dome - ay)
    d = -smin(-body, dish, 0.05 * r)
    s = star2(x, z, r * 0.56, 0.50)
    e = max(s, 0.0); g = ay - t * 0.88 - dome
    st = math.sqrt(e * e + max(g, 0.0) ** 2) + min(max(s, g), 0.0) - 0.02 * r
    d = smin(d, st, 0.05 * r)
    # reeded edge
    if ay < t * 0.72 and q > r * 0.9: d += 0.007 * r * math.cos(math.atan2(z, x) * 44) * min(1.0, (t * 0.72 - ay) / (0.02 * r))
    return d * 0.8


@njit(fastmath=True, inline="always")
def lid_profile(y, z):
    """Cross-section of the lid, seen from the side: a flattened half disc, centre on the top edge of the box."""
    k = 1.16
    yy = y * k; q = math.sqrt(yy * yy + z * z)
    return q


@njit(fastmath=True)
def scene(x, y, z, kind, ca, sa, heap, nheap, out):
    """Distance to the scene; out[0] = material."""
    if kind == ONECOIN:
        out[0] = COIN; return coin_sd(x, y, z, 1.0)
    if kind == ONESTAR:
        s = star2(x, y, 0.80, 0.52); puff = 0.30 - 0.18 * min(max(1.0 + s * 1.5, 0.0), 1.0) ** 2
        g = abs(z) - puff
        d = math.sqrt(max(s, 0.0) ** 2 + max(g, 0.0) ** 2) + min(max(s, g), 0.0) - 0.13
        out[0] = STAR; return d * 0.62
    best = 1e9; m = 0
    cy = y - HB * 0.5
    # --- the box: planks outside, hollow
    outer = rbox(x, cy, z, HX, HB * 0.5, HZ, 0.03)
    if outer < 0.5:
        w = outer
        gy = (y - 0.13) / 0.205; gy = abs(gy - math.floor(gy + 0.5)) * 0.205       # joints between the planks
        w += 0.020 * math.exp(-(gy / 0.011) ** 2)
        inner = rbox(x, y - 0.55, z, HX - 0.10, 0.47, HZ - 0.10, 0.03)
        w = max(w, -inner)
        if w < best: best = w; m = WOOD if inner > 0.02 else DARK
        f = frame(x, cy, z, HX + 0.035, HB * 0.5 + 0.03, HZ + 0.035, 0.066, 0.022)
        f = max(f, -rbox(x, y - 0.70, z, HX - 0.10, 0.40, HZ - 0.10, 0.02))
        # corner pieces at the feet
        ax = abs(x) - (HX - 0.03); az = abs(z) - (HZ - 0.03)
        f = smin(f, rbox(ax, y - 0.03, az, 0.12, 0.085, 0.12, 0.035), 0.03)
        # rivets along the frame
        rz = HZ + 0.035; rx = HX + 0.035
        u = x / 0.262; u = (u - math.floor(u + 0.5)) * 0.262
        if abs(x) < HX + 0.02:
          for yy in (0.045, HB - 0.045):
            f = smin(f, math.sqrt(u * u + (y - yy) ** 2 + (abs(z) - rz) ** 2) - 0.030, 0.012)
        v = (y - HB * 0.5) / 0.20; v = (v - math.floor(v + 0.5)) * 0.20
        if abs(cy) < 0.31:
            f = smin(f, math.sqrt((abs(x) - HX + 0.01) ** 2 + v * v + (abs(z) - rz) ** 2) - 0.030, 0.012)
            f = smin(f, math.sqrt((abs(z) - HZ + 0.01) ** 2 + v * v + (abs(x) - rx) ** 2) - 0.030, 0.012)
        # the lock plate and its keyhole
        lk = rbox(x, y - 0.60, z - HZ - 0.06, 0.165, 0.165, 0.06, 0.05)
        lk = min(lk, max(math.sqrt(x * x + (y - 0.60) ** 2) - 0.115, abs(z - HZ - 0.115) - 0.022))
        key = min(math.sqrt(x * x + (y - 0.625) ** 2) - 0.036, max(abs(x) - 0.017, abs(y - 0.575) - 0.05))
        lk = max(lk, -max(key, HZ + 0.07 - z))
        f = min(f, lk)
        if f < best: best = f; m = GOLD
    elif outer < best: best = outer * 0.9
    # --- the lid, turned around the hinge
    ly = y - HB - 0.035; lz = z + HZ
    yy = ca * ly + sa * lz; zz = -sa * ly + ca * lz
    yy2 = yy; zz2 = zz - HZ                      # back to the middle of the box
    q = lid_profile(yy2, zz2)
    b = abs(x)
    bound = max(max((q - HZ - 0.05) / 1.16, b - HX - 0.05), -yy2 - 0.02)
    if bound < 0.4:
        sh = max(max((q - HZ) / 1.16, b - HX), -yy2)
        inn = max(max((q - HZ + 0.10) / 1.16, b - HX + 0.10), -yy2 - 0.2)
        a = math.atan2(yy2 * 1.16, zz2); g = a / (math.pi / 7); g = abs(g - math.floor(g + 0.5)) * (math.pi / 7) * HZ
        wd = sh + 0.018 * math.exp(-(g / 0.011) ** 2)
        wd = max(wd, -inn)
        if wd < best: best = wd; m = WOOD if inn > 0.02 else DARK
        # hoops: both ends and the rim
        e1 = max(b - HX - 0.035, HX - 0.10 - b)
        hoop = max(max((q - HZ - 0.035) / 1.16, -yy2), max(e1, -max(max((q - HZ + 0.10) / 1.16, b - HX + 0.10), -yy2 - 0.2)))
        rim = max(rbox(x, yy2 - 0.055, zz2, HX + 0.035, 0.058, HZ + 0.035, 0.02), -rbox(x, yy2 - 0.05, zz2, HX - 0.10, 0.3, HZ - 0.10, 0.02))
        g2 = smin(hoop + 0.012, rim, 0.02) - 0.004
        ra = a / (math.pi / 6); ra = (ra - math.floor(ra + 0.5)) * (math.pi / 6) * HZ
        if yy2 > 0.09: g2 = smin(g2, math.sqrt(ra * ra + (q - HZ - 0.03) ** 2 + (b - HX + 0.03) ** 2) - 0.032, 0.012)
        # hasp over the lock
        g2 = min(g2, rbox(x, yy2 - 0.05, zz2 - HZ - 0.075, 0.105, 0.14, 0.035, 0.03))
        g2 = min(g2, math.sqrt((math.sqrt(x * x + (yy2 - 0.13) ** 2) - 0.06) ** 2 + (zz2 - HZ - 0.115) ** 2) - 0.02)
        if g2 < best: best = g2; m = GOLD
    elif bound < best: best = bound * 0.9
    # --- the heap of coins (rotation matrices in heap)
    if nheap > 0:
        hb = rbox(x, y - 0.72, z, HX - 0.05, 0.34, HZ - 0.05, 0.1)
        if hb < 0.25:
            for i in range(nheap):
                h = heap[i]
                dx = x - h[0]; dy = y - h[1]; dz = z - h[2]; r = h[3]
                l2 = dx * dx + dy * dy + dz * dz
                if l2 > (r + best) ** 2: continue
                u = h[4] * dx + h[5] * dy + h[6] * dz; v = h[7] * dx + h[8] * dy + h[9] * dz; w = h[10] * dx + h[11] * dy + h[12] * dz
                d = coin_sd(u, v, w, r)
                if d < best: best = d; m = COIN
        elif hb < best: best = hb
    out[0] = m
    return best * 0.86


@njit(fastmath=True, inline="always")
def hash1(n):
    s = math.sin(n * 127.1) * 43758.5453
    return s - math.floor(s)


@njit(fastmath=True)
def noise2(x, y):
    ix = math.floor(x); iy = math.floor(y); fx = x - ix; fy = y - iy
    fx = fx * fx * (3 - 2 * fx); fy = fy * fy * (3 - 2 * fy)
    n = ix + iy * 57.0
    a = hash1(n); b = hash1(n + 1); c = hash1(n + 57); d = hash1(n + 58)
    return (a + (b - a) * fx) * (1 - fy) + (c + (d - c) * fx) * fy


@njit(fastmath=True)
def sky(dx, dy, dz, out):
    """Photo studio: warm floor, a big soft box above left, a strip on the right, a rim light behind."""
    t = max(dy, 0.0); r = 0.34 + 0.50 * t; g = 0.29 + 0.50 * t; b = 0.27 + 0.56 * t
    if dy < 0: r = 0.34 + 0.34 * -dy; g = 0.29 + 0.14 * -dy; b = 0.27 - 0.06 * -dy
    k = max(-0.52 * dx + 0.70 * dy + 0.49 * dz, 0.0); k = 1 / (1 + math.exp(-(k - 0.87) * 45)); r += 4.4 * k; g += 4.1 * k; b += 3.7 * k
    k = max(0.93 * dx + 0.18 * dy + 0.32 * dz, 0.0); k = 1 / (1 + math.exp(-(k - 0.93) * 60)); r += 2.0 * k; g += 1.8 * k; b += 2.2 * k
    k = max(-0.10 * dx + 0.10 * dy + 0.99 * dz, 0.0); k = 1 / (1 + math.exp(-(k - 0.86) * 22)); r += 0.95 * k; g += 0.90 * k; b += 0.80 * k
    k = max(0.30 * dx + 0.55 * dy - 0.78 * dz, 0.0); k = 1 / (1 + math.exp(-(k - 0.88) * 60)); r += 3.0 * k; g += 2.2 * k; b += 1.7 * k
    out[0] = r; out[1] = g; out[2] = b


@njit(parallel=True)
def render(W, H, spp, kind, cam, ang, heap, nheap, glow, seed):
    """cam = eye(3), right(3), up(3), forward(3), scale, cx, cy. Returns rgb (linear, premultiplied), alpha, body mask."""
    img = np.zeros((H, W, 5))
    for j in prange(H): row(img, j, W, H, spp, kind, cam, ang, heap, nheap, glow, seed)
    return img


@njit(fastmath=True)
def row(img, j, W, H, spp, kind, cam, ang, heap, nheap, glow, seed):
        ca = math.cos(ang); sa = math.sin(ang)
        mat = np.zeros(1); env = np.zeros(3); s = (seed * 7919 + j * 104729 + 12345) & 0x7fffffff
        for i in range(W):
            ar = ag = ab = aa = am = 0.0
            for k in range(spp):
                s = (s * 1103515245 + 12345) & 0x7fffffff; u1 = ((s >> 8) & 0xffff) / 65536.0
                s = (s * 1103515245 + 12345) & 0x7fffffff; u2 = ((s >> 8) & 0xffff) / 65536.0
                sx = ((i + u1) / W * 2 - 1) * cam[12] + cam[13]
                sy = (1 - (j + u2) / H * 2) * cam[12] * H / W + cam[14]
                dx = cam[9] + sx * cam[3] + sy * cam[6]; dy = cam[10] + sx * cam[4] + sy * cam[7]; dz = cam[11] + sx * cam[5] + sy * cam[8]
                l = 1 / math.sqrt(dx * dx + dy * dy + dz * dz); dx *= l; dy *= l; dz *= l
                x = cam[0]; y = cam[1]; z = cam[2]
                tr = tg = tb = 1.0; r = g = b = 0.0; hit0 = False
                for bounce in range(4):
                    t = 0.0; hit = False
                    far = 14.0 if bounce == 0 else 5.0
                    for _ in range(110):
                        d = scene(x + dx * t, y + dy * t, z + dz * t, kind, ca, sa, heap, nheap, mat)
                        if d < 0.0009: hit = True; break
                        t += d
                        if t > far: break
                    if not hit:
                        if bounce == 0: break
                        sky(dx, dy, dz, env); r += tr * env[0]; g += tg * env[1]; b += tb * env[2]
                        break
                    x += dx * t; y += dy * t; z += dz * t; m = int(mat[0])
                    if bounce == 0:
                        hit0 = True
                        # what stands in front of the coins as they leave: the front and sides of the box
                        if kind == CHEST and y < HB + 0.03 and (z > HZ - 0.02 or abs(x) > HX - 0.02): am += 1
                    e = 0.0012
                    n0 = scene(x + e, y - e, z - e, kind, ca, sa, heap, nheap, mat); n1 = scene(x - e, y - e, z + e, kind, ca, sa, heap, nheap, mat)
                    n2 = scene(x - e, y + e, z - e, kind, ca, sa, heap, nheap, mat); n3 = scene(x + e, y + e, z + e, kind, ca, sa, heap, nheap, mat)
                    nx = n0 - n1 - n2 + n3; ny = -n0 - n1 + n2 + n3; nz = -n0 + n1 - n2 + n3
                    l = 1 / max(math.sqrt(nx * nx + ny * ny + nz * nz), 1e-9); nx *= l; ny *= l; nz *= l
                    # materials: colour, metal, roughness
                    metal = True; rough = 0.20; cr, cg, cb = 1.0, 0.75, 0.20
                    if m == GOLD: cr, cg, cb = 1.0, 0.70, 0.24; rough = 0.26
                    elif m == STAR: cr, cg, cb = 1.0, 0.74, 0.16; rough = 0.22
                    elif m == WOOD or m == DARK:
                        metal = False; rough = 0.22
                        side = abs(nx) > 0.75
                        uu = z if side else x
                        ring = noise2(uu * 2.2 + 7.0 * math.floor(y / 0.205), y * 26.0 + 3.0 * noise2(uu * 3.0, y * 5.0))
                        fine = noise2(uu * 9.0, y * 90.0)
                        q = 0.62 + 0.50 * ring + 0.16 * fine
                        cr, cg, cb = 0.225 * q, 0.092 * q, 0.040 * q
                        if m == DARK: cr *= 0.75; cg *= 0.7; cb *= 0.7
                    # the light that comes out of the open chest
                    if glow > 0.0 and kind == CHEST:
                        lx = -x * 0.6; lyy = 0.98 - y; lzz = -z * 0.8 - 0.02; l2 = lx * lx + lyy * lyy + lzz * lzz + 0.03
                        nl = (nx * lx + ny * lyy + nz * lzz) / math.sqrt(l2)
                        inside = 1.0 if (abs(x) < HX - 0.04 and abs(z) < HZ + 0.5 and (m == DARK or m == COIN)) else 0.0
                        if inside > 0.0:
                            f = glow * (0.35 + max(nl, 0.0)) * 0.42 / (0.12 + l2)
                            r += tr * cr * f * 1.0; g += tg * cg * f * 0.86; b += tb * cb * f * 0.55
                    s = (s * 1103515245 + 12345) & 0x7fffffff; u1 = ((s >> 8) & 0xffff) / 65536.0
                    s = (s * 1103515245 + 12345) & 0x7fffffff; u2 = ((s >> 8) & 0xffff) / 65536.0
                    s = (s * 1103515245 + 12345) & 0x7fffffff; u3 = ((s >> 8) & 0xffff) / 65536.0
                    ph = 6.2831853 * u1; ct = 1 - 2 * u2; st = math.sqrt(max(1 - ct * ct, 0.0))
                    ox = st * math.cos(ph); oy = st * math.sin(ph); oz = ct
                    dn = dx * nx + dy * ny + dz * nz
                    fr = 0.04 + 0.96 * max(1 + dn, 0.0) ** 5
                    if not metal and bounce == 0:
                        k2 = 0.10
                        sky(dx - 2 * dn * nx + ox * k2, dy - 2 * dn * ny + oy * k2, dz - 2 * dn * nz + oz * k2, env)
                        up = 0.35 + 0.65 * min(max(1.2 + ny - 2 * dn * 0.2, 0.0), 1.0)
                        r += tr * fr * env[0] * up; g += tg * fr * env[1] * up; b += tb * fr * env[2] * up
                    if metal:
                        dx -= 2 * dn * nx; dy -= 2 * dn * ny; dz -= 2 * dn * nz
                        k2 = rough * (0.55 if metal else 0.35)
                        dx += ox * k2; dy += oy * k2; dz += oz * k2
                        if dx * nx + dy * ny + dz * nz < 0.02: dx += nx * 0.3; dy += ny * 0.3; dz += nz * 0.3
                        if metal:
                            f = max(1 + dn, 0.0) ** 5
                            tr *= cr + (1 - cr) * f; tg *= cg + (1 - cg) * f; tb *= cb + (1 - cb) * f
                    else:
                        dx = nx + ox * 0.999; dy = ny + oy * 0.999; dz = nz + oz * 0.999
                        tr *= cr; tg *= cg; tb *= cb
                    l = 1 / max(math.sqrt(dx * dx + dy * dy + dz * dz), 1e-9); dx *= l; dy *= l; dz *= l
                    x += nx * 0.004; y += ny * 0.004; z += nz * 0.004
                if hit0:
                    ar += min(r, 6.0); ag += min(g, 6.0); ab += min(b, 6.0); aa += 1
            img[j, i, 0] = ar / spp; img[j, i, 1] = ag / spp; img[j, i, 2] = ab / spp; img[j, i, 3] = aa / spp; img[j, i, 4] = am / spp


def look(eye, at, fov, cx=0.0, cy=0.0):
    eye = np.array(eye, float); f = np.array(at, float) - eye; f /= np.linalg.norm(f)
    r = np.cross(f, [0, 1, 0]); r /= np.linalg.norm(r); u = np.cross(r, f)
    return np.concatenate([eye, r, u, f, [math.tan(math.radians(fov) / 2), cx, cy]])


def rot(ax, ay, az):
    cx, sx, cy, sy, cz, sz = math.cos(ax), math.sin(ax), math.cos(ay), math.sin(ay), math.cos(az), math.sin(az)
    X = np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]]); Y = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]]); Z = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]])
    return Y @ X @ Z


def heap_of(n=46):
    rnd = np.random.default_rng(11); out = []
    for i in range(n):
        x = rnd.uniform(-0.68, 0.68); z = rnd.uniform(-0.40, 0.40); r = 0.175
        top = 0.70 + 0.20 * (1 - (x / 0.8) ** 2) * (1 - (z / 0.62) ** 2)
        y = top - 0.10 * (i % 4)
        a = rnd.uniform(0.12, 0.75) * (1 if i % 4 else 0.8)
        m = rot(a * math.cos(i * 2.4) + 0.25, rnd.uniform(0, 6.28), a * math.sin(i * 2.4))
        out.append([x, y, z, r, *m.T.flatten()])
    return np.array(out)


def tone(img):
    """Linear, premultiplied -> 8-bit straight alpha, with a soft shoulder."""
    a = np.clip(img[..., 3:4], 0, 1); c = img[..., :3] / np.maximum(a, 1e-4)
    c = c * 1.12; m = c.max(-1, keepdims=True); c = c * np.where(m > 0.55, (0.55 + 0.45 * (1 - np.exp(-(m - 0.55) / 0.75))) / np.maximum(m, 1e-4), 1.0)
    c = np.clip(c, 0, 1) ** (1 / 2.2)
    hot = np.clip((img[..., :3].max(-1, keepdims=True) / np.maximum(a, 1e-4) - 1.7) / 4, 0, 1); c = c + (1 - c) * hot * 0.75     # highlights go white
    g = c.mean(-1, keepdims=True); c = np.clip(g + (c - g) * 1.06, 0, 1)
    return np.concatenate([c, a], -1)


def denoise(img, it=2):
    """Small edge-keeping blur (the noise of the tracer, not the drawing)."""
    out = img.copy()
    for step in range(1, it + 1):
        acc = np.zeros_like(out); wsum = np.zeros(out.shape[:2] + (1,))
        for dy in (-step, 0, step):
            for dx in (-step, 0, step):
                q = np.roll(out, (dy, dx), (0, 1))
                d = ((np.sqrt(np.maximum(q[..., :3], 0)) - np.sqrt(np.maximum(out[..., :3], 0))) ** 2).sum(-1, keepdims=True) + ((q[..., 3:4] - out[..., 3:4]) ** 2) * 9
                w = np.exp(-d / 0.012) * (1.0 if dx == 0 and dy == 0 else 0.7)
                acc += q * w; wsum += w
        out = acc / wsum
    return out


def to_image(rgba):
    return Image.fromarray((np.clip(rgba, 0, 1) * 255 + 0.5).astype(np.uint8), "RGBA")


CAM = look((2.15, 2.10, 4.75), (0.0, 0.86, -0.12), 34.0)
OPEN = 1.92                                   # lid angle once open (radians)


def chest(w, h, spp, u, heap):
    a = OPEN * u
    return denoise(render(w, h, spp, CHEST, CAM, -a, heap, len(heap) if u > 0.02 else 0, 2.6 * min(1.0, u * 1.5), 1 + int(u * 100)))


def spin(w, spp, kind, k, n):
    """Coin or star turning on itself: n pictures over half a turn (both faces are alike)."""
    a = math.pi * k / n
    d = 6.0
    if kind == ONECOIN:
        # the coin's axis goes round: seen from the front, then on its edge
        eye = (d * math.sin(a) * 0.985, d * math.cos(a), d * 0.17); 
        cam = look_up(eye, (0, 0, 0), 21.0, (0, 0, 1))
    else:
        cam = look_up((d * math.sin(a), 0.35, d * math.cos(a)), (0, 0.03, 0), 23.0, (0, 1, 0))
    return denoise(render(w, w, spp, kind, cam, 0.0, np.zeros((1, 13)), 0, 0.0, 5 + k), 1)


def look_up(eye, at, fov, up):
    eye = np.array(eye, float); f = np.array(at, float) - eye; f /= np.linalg.norm(f)
    r = np.cross(f, up); r /= np.linalg.norm(r); u = np.cross(r, f)
    return np.concatenate([eye, r, u, f, [math.tan(math.radians(fov) / 2), 0, 0]])


def main():
    ap = argparse.ArgumentParser(); ap.add_argument("--preview", action="store_true"); ap.add_argument("--out", default=None); o = ap.parse_args()
    os.makedirs(TMP, exist_ok=True)
    heap = heap_of()
    if o.preview:
        t = time.time(); ims = []
        for u in (0.0, 0.4, 1.0): ims.append(to_image(tone(chest(330, 363, 24, u, heap))))
        for k in (0, 2, 4, 6, 7): ims.append(to_image(tone(spin(180, 32, ONECOIN, k, 8))))
        for k in (0, 2, 3): ims.append(to_image(tone(spin(180, 32, ONESTAR, k, 8))))
        s = Image.new("RGB", (1000, 730), (150, 120, 130))
        for i, im in enumerate(ims): s.paste(im, (i * 332, 0) if i < 3 else ((i - 3) % 5 * 190, 363 + (i - 3) // 5 * 182), im)
        s.save(os.path.join(TMP, "preview.png")); print("preview", round(time.time() - t), "s"); return
    out = o.out or RES
    n = 11; w, h = 600, 660
    for k in range(n):
        t = time.time(); u = k / (n - 1); raw = chest(w, h, 72, u, heap)
        im = tone(raw); to_image(im).save(os.path.join(out, f"fx_chest_{k}.webp"), quality=88, method=6)
        if k == n - 1:
            f = im.copy(); f[..., 3] = np.clip(raw[..., 4], 0, 1); to_image(f).save(os.path.join(out, "fx_chest_front.webp"), quality=88, method=6)
        print("chest", k, round(time.time() - t), "s", flush=True)
    for name, kind, m in (("fx_coin", ONECOIN, 16), ("fx_star", ONESTAR, 16)):
        c = 176; s = Image.new("RGBA", (c * 4, c * 4))
        for k in range(m): s.paste(to_image(tone(spin(c, 110, kind, k, m))), (k % 4 * c, k // 4 * c))
        s.save(os.path.join(out, f"{name}.webp"), quality=90, method=6); print(name, flush=True)
    # the big coins that pass close to the eye are out of focus
    sheet = Image.open(os.path.join(out, "fx_coin.webp")).convert("RGBA"); c = 176; q = 112; s = Image.new("RGBA", (q * 4, q))
    for i, k in enumerate((1, 4, 6, 12)):
        big = Image.new("RGBA", (c * 5 // 4, c * 5 // 4)); big.paste(sheet.crop((k % 4 * c, k // 4 * c, k % 4 * c + c, k // 4 * c + c)), (c // 8, c // 8))
        a = np.asarray(big, np.float64) / 255; a = np.concatenate([a[..., :3] * a[..., 3:], a[..., 3:]], -1)
        g = np.exp(-(np.arange(-24, 25) / 9.0) ** 2 / 2); g /= g.sum()
        for axis in (0, 1): a = np.apply_along_axis(lambda v: np.convolve(v, g, "same"), axis, a)
        a = np.concatenate([a[..., :3] / np.maximum(a[..., 3:], 1e-3), a[..., 3:]], -1)
        s.paste(to_image(a).resize((q, q), Image.LANCZOS), (i * q, 0))
    s.save(os.path.join(out, "fx_coin_blur.webp"), quality=86, method=6)


if __name__ == "__main__": main()
