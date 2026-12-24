package com.goodbrainrot.app.ui.dragon

import java.nio.Buffer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// L'atelier : les formes sont montées par le calcul (tours, voûtes, troncs, voiles…). Un sommet : position, normale, couleur
// (alpha : part « feuillage » ou « lumière » selon le programme), matière, creux, échelle de la matière, souplesse.
// ===========================================================================
internal class Mesh(val data: ByteBuffer, val index: Buffer, val count: Int, val verts: Int, val wide: Boolean, val lo: FloatArray, val hi: FloatArray) {
    val radius = sqrt(max(lo[0] * lo[0], hi[0] * hi[0]) + max(lo[1] * lo[1], hi[1] * hi[1]) + max(lo[2] * lo[2], hi[2] * hi[2]))
    companion object { const val STRIDE = 24 }
}

/** Matières (couches de la texture commune). */
internal object Mat { const val ROCK = 0; const val GRASS = 1; const val SNOW = 2; const val STONE = 3; const val SCALE = 4; const val SKIN = 5; const val BARK = 6; const val ROOF = 7
    /** Au-delà : sans texture, lumineux, étoffe. */
    const val PLAIN = 8; const val GLOWS = 9; const val CLOTH = 10; const val GOLD = 11; const val ICE = 12; const val DARK = 13; const val FOAM = 14 }

internal class Shaper {
    private var v = FloatArray(8 * 4096); private var c = IntArray(4096); private var m = IntArray(4096); var n = 0; private set
    private var ix = IntArray(3 * 8192); var ni = 0; private set
    // ---- état courant
    var col = 0xFFFFFF; var alpha = 0; var mat = Mat.PLAIN; var ao = 255; var grain = 32; var soft = 0
    /** Repère courant (3 × 4, colonnes puis décalage). */
    private var t = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f); private val stack = ArrayDeque<FloatArray>()
    fun paint(c: Int, m: Int = mat, g: Int = grain): Shaper { col = c; mat = m; grain = g; return this }
    inline fun at(x: Float, y: Float, z: Float, yaw: Float = 0f, pitch: Float = 0f, roll: Float = 0f, sx: Float = 1f, sy: Float = sx, sz: Float = sx, f: Shaper.() -> Unit): Shaper { push(x, y, z, yaw, pitch, roll, sx, sy, sz); f(); pop(); return this }
    fun push(x: Float, y: Float, z: Float, yaw: Float, pitch: Float, roll: Float, sx: Float, sy: Float, sz: Float) {
        stack.addLast(t); val q = FloatArray(4); Q.euler(yaw, pitch, roll, q); val o = FloatArray(12); val r = FloatArray(3); val s = floatArrayOf(sx, sy, sz)
        for (k in 0..2) { Q.rot(q, 0, if (k == 0) s[0] else 0f, if (k == 1) s[1] else 0f, if (k == 2) s[2] else 0f, r, 0); for (i in 0..2) o[k * 3 + i] = t[i] * r[0] + t[3 + i] * r[1] + t[6 + i] * r[2] }
        for (i in 0..2) o[9 + i] = t[i] * x + t[3 + i] * y + t[6 + i] * z + t[9 + i]; t = o
    }
    fun pop() { t = stack.removeLast() }

    fun p(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, a: Int = ao, color: Int = col): Int {
        if (n * 8 + 8 > v.size) { v = v.copyOf(v.size * 2); c = c.copyOf(c.size * 2); m = m.copyOf(m.size * 2) }
        val o = n * 8; for (i in 0..2) { v[o + i] = t[i] * x + t[3 + i] * y + t[6 + i] * z + t[9 + i] }
        // (échelles inégales : la normale suit la matrice des cofacteurs)
        val a0 = t[0]; val a1 = t[1]; val a2 = t[2]; val b0 = t[3]; val b1 = t[4]; val b2 = t[5]; val c0 = t[6]; val c1 = t[7]; val c2 = t[8]
        val qx = (b1 * c2 - b2 * c1) * nx + (c1 * a2 - c2 * a1) * ny + (a1 * b2 - a2 * b1) * nz; val qy = (b2 * c0 - b0 * c2) * nx + (c2 * a0 - c0 * a2) * ny + (a2 * b0 - a0 * b2) * nz; val qz = (b0 * c1 - b1 * c0) * nx + (c0 * a1 - c1 * a0) * ny + (a0 * b1 - a1 * b0) * nz
        val l = 1f / sqrt(qx * qx + qy * qy + qz * qz).coerceAtLeast(1e-12f); v[o + 3] = qx * l; v[o + 4] = qy * l; v[o + 5] = qz * l
        c[n] = (color and 0xFFFFFF) or (alpha shl 24); m[n] = mat or (a.coerceIn(0, 255) shl 8) or (grain shl 16) or (soft shl 24); return n++
    }
    fun tri(a: Int, b: Int, d: Int) { if (ni + 3 > ix.size) ix = ix.copyOf(ix.size * 2); ix[ni++] = a; ix[ni++] = b; ix[ni++] = d }
    fun quad(a: Int, b: Int, d: Int, e: Int) { tri(a, b, d); tri(a, d, e) }

    /** Une facette plane, quatre coins dans le sens direct. */
    fun face(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, x2: Float, y2: Float, z2: Float, x3: Float, y3: Float, z3: Float, a0: Int = ao, a1: Int = ao, a2: Int = ao, a3: Int = ao) {
        val ux = x2 - x0; val uy = y2 - y0; val uz = z2 - z0; val wx = x3 - x1; val wy = y3 - y1; val wz = z3 - z1; val nx = uy * wz - uz * wy; val ny = uz * wx - ux * wz; val nz = ux * wy - uy * wx
        quad(p(x0, y0, z0, nx, ny, nz, a0), p(x1, y1, z1, nx, ny, nz, a1), p(x2, y2, z2, nx, ny, nz, a2), p(x3, y3, z3, nx, ny, nz, a3))
    }
    /** Pavé posé sur y = y0 ; [top] : part de la base qui reste en haut ; [foot] : creux au pied. */
    fun box(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, top: Float = 1f, foot: Int = ao, floor: Boolean = false) {
        val cx = (x0 + x1) / 2f; val cz = (z0 + z1) / 2f; val ax = cx + (x0 - cx) * top; val bx = cx + (x1 - cx) * top; val az = cz + (z0 - cz) * top; val bz = cz + (z1 - cz) * top
        face(x0, y0, z1, x1, y0, z1, bx, y1, bz, ax, y1, bz, foot, foot, ao, ao); face(x1, y0, z0, x0, y0, z0, ax, y1, az, bx, y1, az, foot, foot, ao, ao)
        face(x1, y0, z1, x1, y0, z0, bx, y1, az, bx, y1, bz, foot, foot, ao, ao); face(x0, y0, z0, x0, y0, z1, ax, y1, bz, ax, y1, az, foot, foot, ao, ao)
        face(ax, y1, bz, bx, y1, bz, bx, y1, az, ax, y1, az); if (floor) face(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, foot, foot, foot, foot)
    }
    /** Solide tourné : [pr] = rayon, hauteur, rayon, hauteur… ; [sharp] : arêtes vives entre les étages ; [sides] : pans. */
    fun lathe(sides: Int, pr: FloatArray, sharp: Boolean = false, flat: Boolean = false, foot: Int = ao, wob: Float = 0f, seed: Int = 0, from: Float = 0f, to: Float = TAU_F) {
        val k = pr.size / 2; val h0 = pr[1]; val h1 = pr[pr.size - 1]
        fun rad(j: Int, i: Int) = pr[i * 2] * (1f + if (wob > 0f) wob * (chance2(j % sides, i, seed) - 0.5f) else 0f)
        for (i in 0 until k - 1) {
            val ra = pr[i * 2]; val ya = pr[i * 2 + 1]; val rb = pr[i * 2 + 2]; val yb = pr[i * 2 + 3]
            fun nor(j: Int): Pair<Float, Float> { val r0 = pr[max(0, j - 1) * 2]; val y0 = pr[max(0, j - 1) * 2 + 1]; val r1 = pr[min(k - 1, j + 1) * 2]; val y1 = pr[min(k - 1, j + 1) * 2 + 1]; return Pair(y1 - y0, r0 - r1) }
            val na = if (sharp) Pair(yb - ya, ra - rb) else nor(i); val nb = if (sharp) na else nor(i + 1)
            val aa = mix(foot.toFloat(), ao.toFloat(), sat((ya - h0) / (h1 - h0 + 1e-4f) * 2.5f)).toInt(); val ab = mix(foot.toFloat(), ao.toFloat(), sat((yb - h0) / (h1 - h0 + 1e-4f) * 2.5f)).toInt()
            var pa = 0; var pb = 0
            for (j in 0..sides) {
                val a = from + (to - from) * j / sides; val ca = cos(a); val sa = sin(a)
                if (flat) { if (j < sides) { val b = from + (to - from) * (j + 1) / sides; val mm = (a + b) / 2f; val cm = cos(mm); val sm = sin(mm); val cb = cos(b); val sb = sin(b); val r0 = rad(j, i); val r1 = rad(j + 1, i); val r2 = rad(j + 1, i + 1); val r3 = rad(j, i + 1)
                    quad(p(ca * r0, ya, sa * r0, cm * na.first, na.second, sm * na.first, aa), p(ca * r3, yb, sa * r3, cm * nb.first, nb.second, sm * nb.first, ab), p(cb * r2, yb, sb * r2, cm * nb.first, nb.second, sm * nb.first, ab), p(cb * r1, ya, sb * r1, cm * na.first, na.second, sm * na.first, aa)) }; continue }
                val qa = p(ca * rad(j, i), ya, sa * rad(j, i), ca * na.first, na.second, sa * na.first, aa); val qb = p(ca * rad(j, i + 1), yb, sa * rad(j, i + 1), ca * nb.first, nb.second, sa * nb.first, ab)
                if (j > 0) quad(pa, pb, qb, qa); pa = qa; pb = qb
            }
        }
    }
    /** Ajoute [m] points entre deux, sur une courbe qui passe par tous. */
    fun bend(q: FloatArray, m: Int): FloatArray { val k = q.size / 4; val o = FloatArray(((k - 1) * m + 1) * 4); for (i in 0 until (k - 1) * m + 1) { val a = min(i / m, k - 2); val u = (i - a * m) / m.toFloat(); for (c in 0..3) { val p0 = q[max(0, a - 1) * 4 + c]; val p1 = q[a * 4 + c]; val p2 = q[(a + 1) * 4 + c]; val p3 = q[min(k - 1, a + 2) * 4 + c]; o[i * 4 + c] = 0.5f * (2f * p1 + (p2 - p0) * u + (2f * p0 - 5f * p1 + 4f * p2 - p3) * u * u + (3f * p1 - p0 - 3f * p2 + p3) * u * u * u) } }; return o }
    /** Tube le long de points (x, y, z, rayon). */
    fun tube(sides: Int, pt: FloatArray, foot: Int = ao, capped: Boolean = true) {
        val k = pt.size / 4; var ux = 0f; var uy = 0f; var uz = 1f; var prev = -1
        for (i in 0 until k) {
            val a = max(0, i - 1) * 4; val b = min(k - 1, i + 1) * 4; var dx = pt[b] - pt[a]; var dy = pt[b + 1] - pt[a + 1]; var dz = pt[b + 2] - pt[a + 2]; val l = 1f / sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-9f); dx *= l; dy *= l; dz *= l
            if (i == 0 && abs(dz) > 0.9f) { ux = 1f; uz = 0f }
            var d = ux * dx + uy * dy + uz * dz; ux -= dx * d; uy -= dy * d; uz -= dz * d; d = 1f / sqrt(ux * ux + uy * uy + uz * uz).coerceAtLeast(1e-9f); ux *= d; uy *= d; uz *= d
            val wx = dy * uz - dz * uy; val wy = dz * ux - dx * uz; val wz = dx * uy - dy * ux; val r = pt[i * 4 + 3]; val aa = mix(foot.toFloat(), ao.toFloat(), sat(i * 3f / k)).toInt(); val base = n
            for (j in 0..sides) { val t = j * TAU_F / sides; val c = cos(t); val s = sin(t); val nx = ux * c + wx * s; val ny = uy * c + wy * s; val nz = uz * c + wz * s; p(pt[i * 4] + nx * r, pt[i * 4 + 1] + ny * r, pt[i * 4 + 2] + nz * r, nx, ny, nz, aa) }
            if (prev >= 0) for (j in 0 until sides) quad(prev + j, prev + j + 1, base + j + 1, base + j)
            prev = base
            if (capped && i == k - 1) { val q = p(pt[i * 4] + dx * r * 0.6f, pt[i * 4 + 1] + dy * r * 0.6f, pt[i * 4 + 2] + dz * r * 0.6f, dx, dy, dz, aa); for (j in 0 until sides) tri(base + j, base + j + 1, q) }
        }
    }
    /** Boule bosselée (feuillage, rocher, dôme) ; normales douces. */
    fun blob(x: Float, y: Float, z: Float, rx: Float, ry: Float, rz: Float, rings: Int, seg: Int, bump: Float, seed: Int, noise: WingNoise, under: Int = ao, low: Float = -1f) {
        val base = n; val q = FloatArray((rings + 1) * (seg + 1))
        fun r(a: Float, b: Float): Float { val cx = cos(a) * cos(b); val cy = sin(b); val cz = sin(a) * cos(b); return 1f + bump * (noise.n(cx * 1.7f + seed * 3.1f + cy, cz * 1.7f + cy * 1.3f + seed) + 0.5f * noise.n(cx * 3.9f + cy * 2f, cz * 3.9f - cy * 2f + seed * 5f)) }
        for (i in 0..rings) for (j in 0..seg) {
            val b = mix(kotlin.math.asin(low.coerceIn(-1f, 1f)), PI_F / 2f, i.toFloat() / rings); val a = (j % seg) * TAU_F / seg; val rr = r(a, b); q[i * (seg + 1) + j] = rr; val e = 0.12f
            val da = (r(a + e, b) - r(a - e, b)) / (2f * e); val db = (r(a, min(b + e, 1.57f)) - r(a, max(b - e, -1.57f))) / (2f * e); val cb = cos(b).coerceAtLeast(0.05f)
            val nx = cos(a) * cos(b); val ny = sin(b); val nz = sin(a) * cos(b); val tx = -sin(a); val tz = cos(a); val ux = -cos(a) * sin(b); val uy = cos(b); val uz = -sin(a) * sin(b)
            p(x + nx * rr * rx, y + ny * rr * ry, z + nz * rr * rz, (nx - (tx * da / cb + ux * db) / rr) / rx, (ny - uy * db / rr) / ry, (nz - (tz * da / cb + uz * db) / rr) / rz, mix(under.toFloat(), ao.toFloat(), sat(ny * 0.7f + 0.55f)).toInt())
        }
        for (i in 0 until rings) for (j in 0 until seg) { val a = base + i * (seg + 1) + j; val b = a + seg + 1; if (i > 0 || low > -1f) tri(a, b, a + 1); if (i < rings - 1) tri(a + 1, b, b + 1) }
    }

    fun build(): Mesh {
        val d = ByteBuffer.allocateDirect(n * Mesh.STRIDE).order(ByteOrder.nativeOrder()); val lo = floatArrayOf(1e9f, 1e9f, 1e9f); val hi = floatArrayOf(-1e9f, -1e9f, -1e9f)
        for (i in 0 until n) { val o = i * 8; for (k in 0..2) { d.putFloat(v[o + k]); lo[k] = min(lo[k], v[o + k]); hi[k] = max(hi[k], v[o + k]) }; for (k in 3..5) d.put((v[o + k] * 127f).toInt().coerceIn(-127, 127).toByte()); d.put(0)
            d.put((c[i] shr 16).toByte()); d.put((c[i] shr 8).toByte()); d.put(c[i].toByte()); d.put((c[i] shr 24).toByte()); d.putInt(m[i]) }
        d.position(0); val wide = n > 65535
        val b: Buffer = if (wide) ByteBuffer.allocateDirect(ni * 4).order(ByteOrder.nativeOrder()).asIntBuffer().also { it.put(ix, 0, ni).position(0) } else ByteBuffer.allocateDirect(ni * 2).order(ByteOrder.nativeOrder()).asShortBuffer().also { s -> for (i in 0 until ni) s.put(ix[i].toShort()); s.position(0) }
        return Mesh(d, b, ni, n, wide, lo, hi)
    }
}

/** Les arbres : un sapin et un feuillu, de près, à mi-distance et de loin. Hauteur : 12 m à l'échelle 1. */
internal object WingTrees {
    fun all(): Array<Mesh> { val nz = WingNoise(5); return Array(6) { if (it < 3) fir(it) else oak(it - 3, nz) } }

    /** Des rameaux tombants autour d'un cœur sombre ; de loin, des cônes en étoile. */
    private fun fir(lod: Int) = Shaper().apply {
        alpha = 0; paint(0x4A382A, Mat.BARK); if (lod == 0) lathe(6, floatArrayOf(0.34f, 0f, 0.20f, 5f), foot = 120)
        alpha = 255; val lay = if (lod == 0) 6 else 4; val seg = 6; val thin = if (lod == 2) 1f else 0.52f
        for (k in 0 until lay) {
            val u = k / (lay - 1f); val y0 = mix(1.7f, 9.6f, u); val r = mix(2.75f, 0.62f, u) * (0.92f + 0.16f * chance(k, 3)) * thin; val hh = mix(3.0f, 2.5f, u); val dark = lod < 2; val c = p(0f, y0 + hh, 0f, 0f, 1f, 0f, if (dark) 130 else 235, if (dark) 0x405040 else 0x90C080); var pr = -1; var f0 = 0
            for (j in 0..seg) { val a = (j % seg) * TAU_F / seg + k * 0.9f; val tip = r * (if (j % 2 == 0 || dark) 1f else 0.66f) * (0.86f + 0.28f * chance2(j % seg, k, 7)); val e = p(cos(a) * tip, y0 - 0.1f, sin(a) * tip, cos(a) * 0.86f, 0.62f, sin(a) * 0.86f, if (dark) 90 else if (j % 2 == 0) 235 else 150, if (dark) 0x304030 else if (j % 2 == 0) 0xB0F0A0 else 0x507050); if (j > 0) tri(pr, c, e) else f0 = e; pr = e }
        }
        if (lod < 2) { while (n % 4 != 0) p(0f, 0f, 0f, 0f, 1f, 0f); soft = 180; val rows = if (lod == 0) 11 else 7
            for (k in 0 until rows) { val u = k / (rows - 1f); val y0 = mix(1.5f, 10.6f, u); val r = mix(3.25f, 0.75f, u.pow(0.9f)); val m = if (lod == 0) (if (k < 7) 7 else 5) else (if (k < 4) 5 else 4)
                for (j in 0 until m) { val a = (j + 0.35f * chance2(k, j, 1)) * TAU_F / m + k * 1.13f; val l = r * (0.86f + 0.30f * chance2(k, j, 2)); val w = l * (if (lod == 0) 0.50f else 0.66f) + 0.15f; val dx = cos(a); val dz = sin(a); val drop = l * (0.30f - 0.42f * u + 0.16f * chance2(k, j, 3)); val g = if (chance2(k, j, 4) < 0.5f) 0x98D090 else 0x78B078; val dy = y0 + 0.35f * chance2(k, j, 5); val tilt = (chance2(k, j, 6) - 0.5f) * 0.5f * w
                    val q0 = p(-dz * w, dy + 0.25f + tilt, dx * w, dx * 0.45f - dz * 0.3f, 0.75f, dz * 0.45f + dx * 0.3f, 105, g); val q1 = p(dz * w, dy + 0.25f - tilt, -dx * w, dx * 0.45f + dz * 0.3f, 0.75f, dz * 0.45f - dx * 0.3f, 105, g); val q2 = p(dx * l + dz * w, dy - drop - tilt, dz * l - dx * w, dx * 0.8f + dz * 0.35f, 0.55f, dz * 0.8f - dx * 0.35f, 255, g); val q3 = p(dx * l - dz * w, dy - drop + tilt, dz * l + dx * w, dx * 0.8f - dz * 0.35f, 0.55f, dz * 0.8f + dx * 0.35f, 255, g); quad(q0, q1, q2, q3) } }; soft = 0 }
    }.build()

    /** Des bouquets de feuilles autour de cœurs sombres ; de loin, une seule boule. */
    private fun oak(lod: Int, nz: WingNoise) = Shaper().apply {
        alpha = 0; paint(0x5A4632, Mat.BARK); if (lod == 0) { tube(6, floatArrayOf(0f, 0f, 0f, 0.42f, 0.1f, 2.4f, 0f, 0.30f, 0.3f, 5f, 0.2f, 0.2f), 120); tube(5, floatArrayOf(0.1f, 2.6f, 0f, 0.2f, 1.6f, 4.8f, 0.5f, 0.12f), 200) } else lathe(4, floatArrayOf(0.4f, 0f, 0.2f, 4f), foot = 120)
        alpha = 255; val list = if (lod == 0) arrayOf(floatArrayOf(0f, 7.0f, 0f, 3.0f), floatArrayOf(2.0f, 5.6f, 0.7f, 2.2f), floatArrayOf(-1.9f, 5.5f, 1.0f, 2.1f), floatArrayOf(-0.4f, 5.4f, -2.1f, 2.2f), floatArrayOf(0.7f, 8.9f, 0.4f, 2.0f), floatArrayOf(0.9f, 5.0f, 2.0f, 1.8f)) else if (lod == 1) arrayOf(floatArrayOf(0.2f, 7.4f, 0.1f, 2.9f), floatArrayOf(1.5f, 5.5f, 0.9f, 2.3f), floatArrayOf(-1.4f, 5.6f, -0.7f, 2.4f)) else arrayOf(floatArrayOf(0f, 6.7f, 0f, 3.5f))
        for ((i, b) in list.withIndex()) { val k = if (lod == 2) 1f else 0.70f; col = if (lod < 2) 0x506050 else 0x90D090; blob(b[0], b[1], b[2], b[3] * k, b[3] * 0.86f * k, b[3] * k, if (lod == 2) 5 else 4, if (lod == 1) 5 else 7, 0.30f, i + 1, nz, 70) }
        if (lod < 2) { while (n % 4 != 0) p(0f, 0f, 0f, 0f, 1f, 0f); soft = 255; val wide = if (lod == 0) 1f else 1.55f
            for ((i, b) in list.withIndex()) { val m = (b[3] * (if (lod == 0) 9f else 3.6f)).toInt(); for (j in 0 until m) { val u = 1f - 1.75f * (j + 0.5f) / m; val a = j * 2.39996f + i; val c = sqrt(max(0f, 1f - u * u)); val nx = c * cos(a); val nz2 = c * sin(a); val r = b[3] * (0.78f + 0.30f * chance2(i, j, 1)); val cx = b[0] + nx * r; val cy = b[1] + u * r * 0.86f; val cz = b[2] + nz2 * r; val s = (1.20f + 0.6f * chance2(i, j, 2)) * wide; val t = chance2(i, j, 3) * TAU_F
                // un plan presque tangent, basculé au hasard ; la lumière suit la rondeur de l'arbre, pas le plan
                var fx = nx + (chance2(i, j, 4) - 0.5f) * 1.5f; var fy = u + (chance2(i, j, 5) - 0.5f) * 1.5f; var fz = nz2 + (chance2(i, j, 6) - 0.5f) * 1.5f; var l = 1f / sqrt(fx * fx + fy * fy + fz * fz); fx *= l; fy *= l; fz *= l; var ux = -fz; var uz = fx; l = 1f / sqrt(ux * ux + uz * uz + 1e-6f); ux *= l; uz *= l; val vx = fy * uz; val vy = fz * ux - fx * uz; val vz = -fy * ux
                col = if (chance2(i, j, 7) < 0.5f) 0x98D898 else 0x78B878; val q = IntArray(4); for (k in 0..3) { val g = t + k * PI_F / 2f; val a1 = cos(g) * s; val a2 = sin(g) * s; val x = cx + ux * a1 + vx * a2; val y = cy + vy * a2; val z = cz + uz * a1 + vz * a2; val ox = x - b[0] * 0.5f; val oy = (y - 5.6f) * 1.1f + 0.6f; val oz = z - b[2] * 0.5f; val d = sqrt(ox * ox + oy * oy + oz * oz) + 0.01f; q[k] = p(x, y, z, ox / d + nx * 0.35f, oy / d + u * 0.35f, oz / d + nz2 * 0.35f, (mix(70f, 255f, sat((d - 1.2f) / 3.2f)) * mix(0.62f, 1f, sat((y - 3.4f) / 4.5f))).toInt()) }; quad(q[0], q[1], q[2], q[3]) } }; soft = 0 }
    }.build()
}
