package com.goodbrainrot.app.ui.marble

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// ===========================================================================
// « La machine à billes » — de quoi tourner, plier et raboter les pièces : balayage d'un profil le long d'un chemin, tournage,
// blocs aux arêtes adoucies, tiges. Un sommet : position, normale, fil du bois, couleur et matière, ombre de creux.
// ===========================================================================
internal enum class Mat { BEECH, PAINT, BRASS, STEEL, BOARD, TABLE, WALL, FELT, COPPER }

internal class Mesh(val verts: ByteBuffer, val index: ByteBuffer, val nv: Int, val ni: Int, val x0: Float, val y0: Float, val z0: Float, val x1: Float, val y1: Float, val z1: Float) { companion object { const val STRIDE = 32 } }

internal class Turner {
    private var f = FloatArray(4096); private var c = IntArray(1024); private var n = 0; private var ix = IntArray(4096); private var ni = 0
    /** Couleur, matière et décalage du fil du bois des prochains sommets. */
    var color = 0xE2BE90; var mat = Mat.BEECH; var u0 = 0f; var w0 = 0f; var ao = 1f
    /** Décalage appliqué aux prochaines formes. */
    var ox = 0f; var oy = 0f; var oz = 0f
    val empty get() = ni == 0
    fun ink(rgb: Int, m: Mat = Mat.PAINT): Turner { color = rgb; mat = m; ao = 1f; return this }

    fun v(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, w: Float, a: Float = ao): Int {
        if ((n + 1) * 9 > f.size) f = f.copyOf(f.size * 2); if ((n + 1) * 2 > c.size) c = c.copyOf(c.size * 2); val o = n * 9
        f[o] = x + ox; f[o + 1] = y + oy; f[o + 2] = z + oz; f[o + 3] = nx; f[o + 4] = ny; f[o + 5] = nz; f[o + 6] = u + u0; f[o + 7] = w + w0; f[o + 8] = a; c[n * 2] = color; c[n * 2 + 1] = mat.ordinal; return n++
    }
    fun tri(a: Int, b: Int, d: Int) { if (ni + 3 > ix.size) ix = ix.copyOf(ix.size * 2); ix[ni++] = a; ix[ni++] = b; ix[ni++] = d }
    fun quad(a: Int, b: Int, d: Int, e: Int) { tri(a, b, d); tri(a, d, e) }

    /** Un point de profil : de côté, de haut, sa normale, son ombre ; [cut] : l'arête suivante commence ici. */
    class P(val s: Float, val h: Float, val ns: Float, val nh: Float, val a: Float = 1f, val rgb: Int = -1, val m: Mat? = null)

    /** Balaie des bandes de profil le long d'un chemin ([r], ou une partie). [caps] : bouts fermés (1 : le début, 2 : la fin). Chaque bande est lisse ; entre deux bandes, une arête vive. */
    fun sweep(r: Rail3, strips: List<List<P>>, from: Int = 0, to: Int = r.n - 1, step: Int = 1, caps: Int = 3, squash: Float = 1f) {
        val ks = ArrayList<Int>(); var k = from; while (k < to) { ks += k; k += step }; ks += to; val keepC = color; val keepM = mat
        for (st in strips) {
            var prev = -1; var per = 0f
            for (k2 in ks) {
                val i = k2 * 3; val tx = r.t[i]; val ty = r.t[i + 1]; val tz = r.t[i + 2]; val ux = r.up[i]; val uy = r.up[i + 1]; val uz = r.up[i + 2]; var sx = ty * uz - tz * uy; var sy = tz * ux - tx * uz; var sz = tx * uy - ty * ux; val sl = max(1e-5f, sqrt(sx * sx + sy * sy + sz * sz)); sx /= sl; sy /= sl; sz /= sl
                val first = n; per = 0f
                for ((j, p) in st.withIndex()) { if (j > 0) per += hypot(p.s - st[j - 1].s, p.h - st[j - 1].h); if (p.rgb >= 0) color = p.rgb; if (p.m != null) mat = p.m
                    val s = p.s * squash; v(r.p[i] + sx * s + ux * p.h, r.p[i + 1] + sy * s + uy * p.h, r.p[i + 2] + sz * s + uz * p.h, sx * p.ns + ux * p.nh, sy * p.ns + uy * p.nh, sz * p.ns + uz * p.nh, k2 * r.step, per + st[0].s, p.a) }
                if (prev >= 0) for (j in 0 until st.size - 1) quad(prev + j, first + j, first + j + 1, prev + j + 1); prev = first
            }
        }
        for (e in 0..1) { if (caps shr e and 1 == 0) continue
            val i = ks[if (e == 0) 0 else ks.size - 1] * 3; val g = if (e == 0) -1f else 1f; val tx = r.t[i]; val ty = r.t[i + 1]; val tz = r.t[i + 2]; val ux = r.up[i]; val uy = r.up[i + 1]; val uz = r.up[i + 2]; val sx = ty * uz - tz * uy; val sy = tz * ux - tx * uz; val sz = tx * uy - ty * ux
            color = keepC; mat = keepM; val all = strips.flatten(); val ring = ArrayList<Int>(); for (p in all) ring += v(r.p[i] + sx * p.s * squash + ux * p.h, r.p[i + 1] + sy * p.s * squash + uy * p.h, r.p[i + 2] + sz * p.s * squash + uz * p.h, tx * g, ty * g, tz * g, p.h * 0.5f, p.s, 0.9f)
            // le bout : un éventail depuis le milieu du dessous
            val mid = v(r.p[i] - ux * 0.13f, r.p[i + 1] - uy * 0.13f, r.p[i + 2] - uz * 0.13f, tx * g, ty * g, tz * g, 0f, 0f, 0.9f)
            for (j in ring.indices) { val a = ring[j]; val b = ring[(j + 1) % ring.size]; if (e == 0) tri(mid, a, b) else tri(mid, b, a) }
        }
        color = keepC; mat = keepM
    }

    /** Tourne un profil (rayon, hauteur) autour d'un axe qui passe par (x, y, z). [ax] : 0 = x, 1 = y, 2 = z. Une arête vive à chaque point répété. */
    fun lathe(x: Float, y: Float, z: Float, ax: Int, least: Int, vararg rh: Float) {
        // assez de côtés pour rester rond de tout près : d'autant plus que le rayon est grand
        var big = 0f; for (i in rh.indices step 2) big = max(big, rh[i]); val seg = max(least, if (big > 0.5f) 60 else if (big > 0.13f) 44 else if (big > 0.07f) 28 else if (big > 0.04f) 18 else 0)
        val m = rh.size / 2; var from = 0
        for (e in 1..m) if (e == m || (rh[e * 2] == rh[e * 2 - 2] && rh[e * 2 + 1] == rh[e * 2 - 1])) {
            val to = e - 1; val base = n
            for (k in from..to) {
                val a = max(from, k - 1); val b = min(to, k + 1); val dr = rh[b * 2] - rh[a * 2]; val dh = rh[b * 2 + 1] - rh[a * 2 + 1]; val l = max(1e-6f, hypot(dr, dh)); val nr = dh / l; val nh = -dr / l; val rr = rh[k * 2]; val hh = rh[k * 2 + 1]
                for (s in 0..seg) { val t = 2f * PIF * s / seg; val cc = cs(t); val ss = sn(t); val w = t * max(0.08f, rr); when (ax) { 0 -> v(x + hh, y + rr * cc, z + rr * ss, nh, nr * cc, nr * ss, hh, w); 1 -> v(x + rr * ss, y + hh, z + rr * cc, nr * ss, nh, nr * cc, hh, w); else -> v(x + rr * cc, y + rr * ss, z + hh, nr * cc, nr * ss, nh, hh, w) } }
            }
            for (k in 0 until to - from) for (s in 0 until seg) { val a = base + k * (seg + 1) + s; quad(a, a + 1, a + seg + 2, a + seg + 1) }
            from = e
        }
    }
    /** Comme [lathe], pour une pièce toute en rondeurs : une courbe passe par les points du profil. */
    fun turned(x: Float, y: Float, z: Float, ax: Int, seg: Int, vararg rh: Float) {
        val m = rh.size / 2; val o = FloatArray(((m - 1) * 4 + 1) * 2); var j = 0; fun at(i: Int, c: Int) = rh[i.coerceIn(0, m - 1) * 2 + c]
        for (i in 0 until m - 1) for (q in 0 until 4) { val u = q / 4f; for (c in 0..1) { val a = at(i - 1, c); val b = at(i, c); val d = at(i + 1, c); val e = at(i + 2, c); o[j++] = max(if (c == 0) 0f else -99f, 0.5f * (2f * b + (d - a) * u + (2f * a - 5f * b + 4f * d - e) * u * u + (3f * b - a - 3f * d + e) * u * u * u)) } }
        o[j++] = at(m - 1, 0); o[j] = at(m - 1, 1); lathe(x, y, z, ax, seg, *o)
    }
    /** Tige droite le long d'un axe, aux bouts adoucis. */
    fun rod(x: Float, y: Float, z: Float, ax: Int, r: Float, l: Float, seg: Int = 14) { val b = min(r * 0.35f, 0.03f); lathe(x, y, z, ax, seg, 0f, 0f, r - b, 0f, r, b, r, l - b, r - b, l, 0f, l) }

    /** Bloc aux arêtes adoucies, centre et demi-tailles, tourné de [rot] dans le plan du panneau. */
    fun block(cx: Float, cy: Float, cz: Float, hx: Float, hy: Float, hz: Float, bev: Float = 0.03f, rot: Float = 0f) {
        val c0 = cs(rot); val s0 = sn(rot); val h = floatArrayOf(hx, hy, hz); val long = if (hx >= hy && hx >= hz) 0 else if (hy >= hz) 1 else 2; val b = min(bev, min(hx, min(hy, hz)) * 0.9f)
        fun put(p: FloatArray, q: FloatArray): Int { val x = p[0] * c0 - p[1] * s0; val y = p[0] * s0 + p[1] * c0; val nx = q[0] * c0 - q[1] * s0; val ny = q[0] * s0 + q[1] * c0; val u = p[long]; val w = p[(long + 1) % 3] + p[(long + 2) % 3]; return v(cx + x, cy + y, cz + p[2], nx, ny, q[2], u, w) }
        val g = Array(3) { Array(2) { IntArray(4) } }
        for (a in 0..2) for (e in 0..1) { val sg = if (e == 0) -1f else 1f; val i = (a + 1) % 3; val j = (a + 2) % 3
            for (k in 0..3) { val si = if (k == 0 || k == 3) -1f else 1f; val sj = if (k < 2) -1f else 1f; val p = FloatArray(3); p[a] = sg * h[a]; p[i] = si * (h[i] - b); p[j] = sj * (h[j] - b); val q = FloatArray(3); q[a] = sg; g[a][e][k] = put(p, q) }
            val f = g[a][e]; if (e == 1) quad(f[0], f[1], f[2], f[3]) else quad(f[0], f[3], f[2], f[1]) }
        // arêtes : la normale tourne d'une face à l'autre
        fun corner(a: Int, sa: Int, i: Int, si: Int, j: Int, sj: Int): Int { val k = if (si == 0) (if (sj == 0) 0 else 3) else (if (sj == 0) 1 else 2); return if ((a + 1) % 3 == i) g[a][sa][k] else g[a][sa][if (sj == 0) (if (si == 0) 0 else 3) else (if (si == 0) 1 else 2)] }
        for (a in 0..2) { val i = (a + 1) % 3; val j = (a + 2) % 3; for (sa in 0..1) for (si in 0..1) { val p0 = corner(a, sa, i, si, j, 0); val p1 = corner(a, sa, i, si, j, 1); val q0 = corner(i, si, j, 0, a, sa); val q1 = corner(i, si, j, 1, a, sa); if (sa == si) quad(p0, q0, q1, p1) else quad(p0, p1, q1, q0) } }
        for (sx in 0..1) for (sy in 0..1) for (sz in 0..1) { val a = corner(0, sx, 1, sy, 2, sz); val b1 = corner(1, sy, 2, sz, 0, sx); val d = corner(2, sz, 0, sx, 1, sy); if ((sx + sy + sz) % 2 == 1) tri(a, b1, d) else tri(a, d, b1) }
    }

    /** Tige courbe : une suite de points (x, y, z). */
    fun wire(r: Float, seg: Int, vararg p: Float) {
        val m = p.size / 3; var ux = 0f; var uy = 0f; var uz = 1f; var prev = -1; var len = 0f
        for (k in 0 until m) {
            val a = max(0, k - 1) * 3; val b = min(m - 1, k + 1) * 3; var tx = p[b] - p[a]; var ty = p[b + 1] - p[a + 1]; var tz = p[b + 2] - p[a + 2]; val l = sqrt(tx * tx + ty * ty + tz * tz); tx /= l; ty /= l; tz /= l
            if (k == 0 && abs(tz) > 0.8f) { ux = 0f; uy = 1f; uz = 0f }; val d = ux * tx + uy * ty + uz * tz; ux -= d * tx; uy -= d * ty; uz -= d * tz; val q = sqrt(ux * ux + uy * uy + uz * uz); ux /= q; uy /= q; uz /= q
            val sx = ty * uz - tz * uy; val sy = tz * ux - tx * uz; val sz = tx * uy - ty * ux; if (k > 0) len += hypot(hypot(p[k * 3] - p[k * 3 - 3], p[k * 3 + 1] - p[k * 3 - 2]), p[k * 3 + 2] - p[k * 3 - 1]); val first = n
            for (s in 0..seg) { val t = 2f * PIF * s / seg; val cc = cs(t); val ss = sn(t); val nx = ux * cc + sx * ss; val ny = uy * cc + sy * ss; val nz = uz * cc + sz * ss; v(p[k * 3] + nx * r, p[k * 3 + 1] + ny * r, p[k * 3 + 2] + nz * r, nx, ny, nz, len, t * r) }
            if (prev >= 0) for (s in 0 until seg) quad(prev + s, first + s, first + s + 1, prev + s + 1); prev = first
        }
        for (e in 0..1) { val i = if (e == 0) 0 else (m - 1) * 3; val j = if (e == 0) 3 else (m - 2) * 3; var nx = p[i] - p[j]; var ny = p[i + 1] - p[j + 1]; var nz = p[i + 2] - p[j + 2]; val l = sqrt(nx * nx + ny * ny + nz * nz); nx /= l; ny /= l; nz /= l; val o = v(p[i] + nx * r * 0.5f, p[i + 1] + ny * r * 0.5f, p[i + 2] + nz * r * 0.5f, nx, ny, nz, 0f, 0f); val b = if (e == 0) n - 1 - m * (seg + 1) else prev; for (s in 0 until seg) if (e == 0) tri(o, b + s + 1, b + s) else tri(o, b + s, b + s + 1) }
    }

    fun build(): Mesh {
        val b = ByteBuffer.allocateDirect(max(1, n) * Mesh.STRIDE).order(ByteOrder.nativeOrder()); var x0 = 9e9f; var y0 = 9e9f; var z0 = 9e9f; var x1 = -9e9f; var y1 = -9e9f; var z1 = -9e9f
        fun s8(a: Float) = (a.coerceIn(-1f, 1f) * 127f).toInt().toByte()
        for (i in 0 until n) { val o = i * 9; for (k in 0..2) b.putFloat(f[o + k]); x0 = min(x0, f[o]); x1 = max(x1, f[o]); y0 = min(y0, f[o + 1]); y1 = max(y1, f[o + 1]); z0 = min(z0, f[o + 2]); z1 = max(z1, f[o + 2])
            b.put(s8(f[o + 3])).put(s8(f[o + 4])).put(s8(f[o + 5])).put(0); b.putFloat(f[o + 6]); b.putFloat(f[o + 7]); val q = c[i * 2]; b.put((q shr 16).toByte()).put((q shr 8).toByte()).put(q.toByte()).put(c[i * 2 + 1].toByte()); b.put((f[o + 8].coerceIn(0f, 1f) * 255f).toInt().toByte()).put(0).put(0).put(0) }
        val d = ByteBuffer.allocateDirect(max(1, ni) * 4).order(ByteOrder.nativeOrder()); for (i in 0 until ni) d.putInt(ix[i]); b.position(0); d.position(0); return Mesh(b, d, n, ni, x0, y0, z0, x1, y1, z1)
    }
}
