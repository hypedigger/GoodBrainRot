package com.goodbrainrot.app.ui.sling

import com.goodbrainrot.app.ui.garden.SN
import com.goodbrainrot.app.ui.garden.TAU
import com.goodbrainrot.app.ui.garden.mixf
import com.goodbrainrot.app.ui.garden.sstep
import com.goodbrainrot.app.ui.island.IB
import com.goodbrainrot.app.ui.island.IMesh
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// Le lance-pastèque — formes : cubes, fruits, fronde, et les quatre décors. Tout est construit une fois, hors du fil de
// rendu, et gardé pour tout le processus ([SlingMeshes.world] ne prépare un décor qu'à sa première visite).
// ===========================================================================

/** Géométrie d'un cube : coin (±1), décalage de l'arrondi, normale — les arrondis gardent leur taille quel que soit le cube. */
internal class BlockGeo(val v: FloatArray, val ix: ShortArray) { companion object { const val STRIDE = 9 } }

/** Un décor : ses maillages fixes, ses brins d'herbe (x, z, hauteur, angle, r, g, b, penché). */
internal class WorldGeo(val near: List<IMesh>, val far: List<IMesh>, val grass: FloatArray)

internal object SlingMeshes {
    private const val PI_F = PI.toFloat()

    // ------------------------------------------------------------------ cubes
    private class Raw { val v = ArrayList<Float>(); val ix = ArrayList<Short>(); val n get() = v.size / BlockGeo.STRIDE
        fun add(cx: Float, cy: Float, cz: Float, ox: Float, oy: Float, oz: Float, nx: Float, ny: Float, nz: Float) { v.add(cx); v.add(cy); v.add(cz); v.add(ox); v.add(oy); v.add(oz); v.add(nx); v.add(ny); v.add(nz) }
        fun tri(a: Int, b: Int, c: Int) { ix.add(a.toShort()); ix.add(b.toShort()); ix.add(c.toShort()) }
        fun build() = BlockGeo(v.toFloatArray(), ix.toShortArray())
    }

    /** Une bille un peu aplatie, posée sur la face avant d'un cube (les yeux) : son centre est repéré par rapport à celui du cube. */
    val bead: BlockGeo by lazy {
        val g = Raw(); val a = 28; val b = 13
        for (i in 0..b) for (j in 0..a) { val u = PI_F * i / b; val w = 2f * PI_F * j / a; val x = sin(u) * cos(w); val y = sin(u) * sin(w); val z = cos(u); val l = sqrt(x * x + y * y + 4f * z * z); g.add(1f, 1f, 1f, x, y, z * 0.5f, x / l, y / l, 2f * z / l) }
        for (i in 0 until b) for (j in 0 until a) { val p = i * (a + 1) + j; val q = p + a + 1; g.tri(p, q, p + 1); g.tri(p + 1, q, q + 1) }
        g.build()
    }

    private fun rounded(r: Float, n: Int): BlockGeo {
        val g = Raw(); val m = 2 * (n + 1)
        val sg = FloatArray(m); val q = FloatArray(m)
        for (k in 0..n) { val a = PI_F / 2f * k / n; sg[k] = -1f; q[k] = -tanSafe(a); sg[m - 1 - k] = 1f; q[m - 1 - k] = tanSafe(a) }
        for (face in 0 until 6) {
            val ax = face / 2; val s = if (face % 2 == 0) 1f else -1f
            val base = g.n
            for (i in 0 until m) for (j in 0 until m) {
                // direction de l'arrondi, de l'arête (k = 0) jusqu'au plat (k = n)
                val u = q[j]; val w = q[i]
                val l = 1f / sqrt(u * u + w * w + 1f)
                val c = FloatArray(3); val d = FloatArray(3)
                val a1 = (ax + 1) % 3; val a2 = (ax + 2) % 3
                c[ax] = s; c[a1] = sg[j]; c[a2] = sg[i]
                d[ax] = s * l; d[a1] = u * l; d[a2] = w * l
                g.add(c[0], c[1], c[2], (d[0] - c[0]) * r, (d[1] - c[1]) * r, (d[2] - c[2]) * r, d[0], d[1], d[2])
            }
            for (i in 0 until m - 1) for (j in 0 until m - 1) {
                val a = base + i * m + j; val b = a + 1; val c = a + m + 1; val d = a + m
                if (s > 0f) { g.tri(a, b, c); g.tri(a, c, d) } else { g.tri(a, c, b); g.tri(a, d, c) }
            }
        }
        return g.build()
    }
    /** 1 à l'arête (les trois faces se rejoignent à 45°), 0 au bord du plat. */
    private fun tanSafe(a: Float): Float { val t = kotlin.math.tan((PI_F / 2f - a) / 2f); return t }

    val wood by lazy { rounded(0.10f, 2) }
    val jelly by lazy { rounded(0.24f, 3) }
    val ice by lazy { rounded(0.06f, 1) }

    /** Tenon rond et doux, posé sur le dessus d'un cube de bois. */
    val stud by lazy {
        val g = Raw(); val seg = 14
        val rs = floatArrayOf(0.30f, 0.30f, 0.265f, 0.0f); val ys = floatArrayOf(-0.03f, 0.10f, 0.14f, 0.14f)
        val nr = floatArrayOf(1f, 0.92f, 0.38f, 0f); val ny = floatArrayOf(0f, 0.38f, 0.92f, 1f)
        for (i in rs.indices) for (j in 0..seg) { val a = j * TAU / seg; g.add(1f, 1f, 1f, cos(a) * rs[i], ys[i], sin(a) * rs[i], cos(a) * nr[i], ny[i], sin(a) * nr[i]) }
        for (i in 0 until rs.size - 1) for (j in 0 until seg) { val a = i * (seg + 1) + j; val b = a + 1; val c = b + seg + 1; val d = a + seg + 1; g.tri(a, c, b); g.tri(a, d, c) }
        g.build()
    }

    /** Cube gonflé comme un ballon, avec son nœud. */
    val balloon by lazy {
        val g = Raw(); val lat = 14; val lon = 22; val e = 0.62f
        fun p(c: Float, k: Float) = if (c >= 0f) c.pow(k) else -(-c).pow(k)
        for (i in 0..lat) for (j in 0..lon) {
            val f = -PI_F / 2f + PI_F * i / lat; val t = j * TAU / lon
            val cf = cos(f).coerceAtLeast(0f); val sf = sin(f); val ct = cos(t); val s = sin(t)
            g.add(p(cf, e) * p(ct, e), p(sf, e), p(cf, e) * p(s, e), 0f, 0f, 0f, p(cf, 2f - e) * p(ct, 2f - e), p(sf, 2f - e), p(cf, 2f - e) * p(s, 2f - e))
        }
        for (i in 0 until lat) for (j in 0 until lon) { val a = i * (lon + 1) + j; val b = a + 1; val c = b + lon + 1; val d = a + lon + 1; g.tri(a, c, b); g.tri(a, d, c) }
        g.build()
    }

    // ------------------------------------------------------------------ fruits (rayon 1)
    private const val SKIN = 1f; private const val FLESH = 2f
    private fun IB.stem(h: Float) { mat(0.1f, 0f, 0f); hex(0x6E7D35); tube(0f, 0.95f, 0f, 0.08f, 0.95f + h, 0.03f, 0.075f, 0.05f, 8) }

    val fruits: List<IMesh> by lazy {
        listOf(
            IB().apply { ao = 1f; mat(1f, 0f, SKIN); sphere(0f, 0f, 0f, 1f, 26, 40); stem(0.22f) }.build(),
            IB().apply {
                mat(0.6f, 0f, SKIN)
                blobRibs(); mat(0.1f, 0f, 0f); hex(0x8A7B45); tube(0f, 0.93f, 0f, 0f, 1.16f, 0f, 0.09f, 0.11f, 8)
            }.build(),
            IB().apply {
                // la grappe : des rangs de grains, de plus en plus serrés vers le bas
                mat(1.2f, 0f, SKIN)
                val rows = arrayOf(floatArrayOf(0.52f, 6f, 0.52f), floatArrayOf(0.10f, 6f, 0.60f), floatArrayOf(-0.30f, 5f, 0.46f), floatArrayOf(-0.66f, 3f, 0.27f))
                for ((ri, r) in rows.withIndex()) for (i in 0 until r[1].toInt()) { val a = (i + ri * 0.5f) * TAU / r[1]; sphere(cos(a) * r[2], r[0], sin(a) * r[2], 0.36f, 10, 14) }
                sphere(0f, 0.72f, 0f, 0.36f, 10, 14); sphere(0f, 0f, 0f, 0.4f, 8, 10); sphere(0f, -1.0f, 0f, 0.3f, 10, 14)
                mat(0.1f, 0f, 0f); hex(0x7A6A32); tube(0f, 0.9f, 0f, 0.1f, 1.45f, 0f, 0.07f, 0.06f, 8)
                hex(0x5DA83A); push(); translate(0.32f, 1.12f, 0.1f); rotate(-25f, 0f, 0f, 1f); scale(0.42f, 0.05f, 0.34f); sphere(0f, 0f, 0f, 1f, 8, 14); pop()
            }.build(),
            IB().apply {
                push(); scale(0.86f, 1.12f, 0.86f); mat(0.9f, 0f, SKIN); sphere(0f, 0f, 0f, 1f, 24, 36); pop()
                // la couronne : trois rangs de feuilles arquées
                for (ring in 0 until 3) for (i in 0 until 7) {
                    val a = (i + ring * 0.5f) * 360f / 7f; val len = 0.62f + ring * 0.22f; val out = 0.62f - ring * 0.22f
                    push(); translate(0f, 0.98f, 0f); rotate(a, 0f, 1f, 0f); leaf(len, out, 0.17f - ring * 0.02f, ring); pop()
                }
            }.build(),
            IB().apply { ao = 1f; mat(0.4f, 0f, SKIN); sphere(0f, 0f, 0f, 1f, 22, 32); mat(0f, 0f, 0f); hex(0xB08A55); for (i in 0 until 9) { val a = i * TAU / 9; tube(cos(a) * 0.08f, 0.95f, sin(a) * 0.08f, cos(a) * 0.26f, 1.18f, sin(a) * 0.26f, 0.04f, 0.01f, 5) } }.build(),
            banana()
        )
    }

    private fun IB.blobRibs() {
        val lat = 24; val lon = 60; val p = FloatArray((lat + 1) * (lon + 1) * 3); val ref = FloatArray(p.size)
        for (i in 0..lat) for (j in 0..lon) {
            val f = PI_F * i / lat; val t = j * TAU / lon
            val rib = 1f + 0.035f * cos(t * 10f) * sin(f); val x = sin(f) * cos(t); val y = -cos(f); val z = sin(f) * sin(t)
            val k = (i * (lon + 1) + j) * 3
            p[k] = x * rib; p[k + 1] = y * 0.96f; p[k + 2] = z * rib; ref[k] = x; ref[k + 1] = y; ref[k + 2] = z
        }
        grid(lat + 1, lon + 1, p, ref, null, true)
    }

    /** Feuille arquée partant de l'origine vers +x et le haut. */
    private fun IB.leaf(len: Float, out: Float, w: Float, shade: Int) {
        val rows = 6; val p = FloatArray(rows * 3 * 3); val ref = FloatArray(p.size); val at = FloatArray(rows * 3 * 7)
        for (i in 0 until rows) for (j in 0 until 3) {
            val t = i / (rows - 1f); val k = i * 3 + j
            val x = out * t * t * len + 0.12f * (1f - t) ; val y = len * (t - 0.18f * t * t); val ww = w * (1f - t * t) * (j - 1)
            p[k * 3] = x + (if (j == 1) 0.03f else 0f); p[k * 3 + 1] = y; p[k * 3 + 2] = ww
            ref[k * 3] = -1f; ref[k * 3 + 1] = 0.6f; ref[k * 3 + 2] = 0f
            val c = 0.75f + 0.35f * t; at[k * 7] = (0.28f + 0.10f * shade) * c; at[k * 7 + 1] = 0.60f * c; at[k * 7 + 2] = 0.24f * c; at[k * 7 + 3] = 0.6f + 0.4f * t; at[k * 7 + 4] = 0.35f
        }
        grid(rows, 3, p, ref, at, false)
        // l'envers
        for (k in ref.indices) ref[k] = -ref[k]
        grid(rows, 3, p, ref, at, false)
    }

    private fun banana(): IMesh = IB().apply {
        val rows = 26; val seg = 14; val cols = seg + 1
        val p = FloatArray(rows * cols * 3); val ref = FloatArray(p.size); val at = FloatArray(rows * cols * 7)
        for (i in 0 until rows) {
            val t = i / (rows - 1f); val a = mixf(-1.15f, 1.15f, t); val big = 1.35f
            val cx = sin(a) * big; val cy = -cos(a) * big + 0.95f
            var r = 0.40f * (1f - (2f * t - 1f).pow(4)).pow(0.5f) * (0.9f + 0.1f * sin(t * 3.14f)) + 0.07f
            if (t > 0.94f) r = 0.12f; if (i == 0 || i == rows - 1) r = 0.001f
            val tip = max(sstep(0.10f, 0.02f, t), sstep(0.93f, 0.985f, t))
            for (j in 0 until cols) {
                val th = j * TAU / seg
                // section un peu à pans, comme une vraie
                val rr = r * (1f + 0.05f * cos(th * 5f)); val nx = sin(a) * -cos(th); val ny = cos(a) * cos(th); val nz = sin(th)
                val k = i * cols + j
                p[k * 3] = cx + nx * rr; p[k * 3 + 1] = cy + ny * rr; p[k * 3 + 2] = nz * rr; ref[k * 3] = nx; ref[k * 3 + 1] = ny; ref[k * 3 + 2] = nz
                val g = 0.5f + 0.5f * SN.fbm3(nx * 2f, t * 6f, nz * 2f, 3, 5)
                at[k * 7] = mixf(1f, 0.36f, tip); at[k * 7 + 1] = mixf(0.80f + 0.08f * g, 0.24f, tip); at[k * 7 + 2] = mixf(0.14f, 0.12f, tip); at[k * 7 + 3] = 1f; at[k * 7 + 4] = 0.8f
            }
        }
        grid(rows, cols, p, ref, at, true)
    }.build()

    val grape: IMesh by lazy { IB().apply { mat(1.2f, 0f, SKIN); sphere(0f, 0f, 0f, 1f, 14, 20) }.build() }

    /** Demi-pastèque : la coque d'un côté, la chair de l'autre (face vers +z). */
    val half: IMesh by lazy {
        IB().apply {
            mat(1f, 0f, SKIN)
            val lat = 12; val lon = 40; val p = FloatArray((lat + 1) * (lon + 1) * 3); val ref = FloatArray(p.size)
            for (i in 0..lat) for (j in 0..lon) { val f = PI_F / 2f * i / lat; val t = j * TAU / lon; val k = (i * (lon + 1) + j) * 3; p[k] = cos(f) * cos(t); p[k + 1] = cos(f) * sin(t); p[k + 2] = -sin(f); ref[k] = p[k]; ref[k + 1] = p[k + 1]; ref[k + 2] = p[k + 2] }
            grid(lat + 1, lon + 1, p, ref, null, true)
            mat(1f, 0f, FLESH); ao = 1f
            push(); rotate(90f, 1f, 0f, 0f); disc(1f, 40, 0f); pop()
        }.build()
    }

    // ------------------------------------------------------------------ la fronde
    /** Tige à section carrée adoucie le long de [path] (x, y, demi-largeur, demi-épaisseur), dans le plan z = 0. */
    private fun IB.limb(path: List<FloatArray>) {
        val rows = path.size + 4; val seg = 20; val cols = seg + 1
        val p = FloatArray(rows * cols * 3); val ref = FloatArray(p.size)
        fun sq(c: Float) = if (c >= 0f) c.pow(0.5f) else -(-c).pow(0.5f)
        for (i in 0 until rows) {
            val q = (i - 2).coerceIn(0, path.size - 1); val a = path[q]; val b0 = path[max(0, q - 1)]; val b1 = path[min(path.size - 1, q + 1)]
            var tx = b1[0] - b0[0]; var ty = b1[1] - b0[1]; val l = sqrt(tx * tx + ty * ty); tx /= l; ty /= l
            // les deux bouts sont arrondis
            val cap = if (i == 0 || i == rows - 1) 0.02f else if (i == 1 || i == rows - 2) 0.82f else 1f
            val push = when (i) { 0, 1 -> -a[2] * (if (i == 0) 0.55f else 0.42f); rows - 1, rows - 2 -> a[2] * (if (i == rows - 1) 0.55f else 0.42f); else -> 0f }
            for (j in 0 until cols) {
                val th = j * TAU / seg; val u = sq(cos(th)) * a[2] * cap; val w = sq(sin(th)) * a[3] * cap; val k = (i * cols + j) * 3
                p[k] = a[0] - ty * u + tx * push; p[k + 1] = a[1] + tx * u + ty * push; p[k + 2] = w
                ref[k] = -ty * cos(th) + tx * push * 3f; ref[k + 1] = tx * cos(th) + ty * push * 3f; ref[k + 2] = sin(th)
            }
        }
        grid(rows, cols, p, ref, null, true)
    }

    private fun bez(a: Float, b: Float, c: Float, d: Float, t: Float): Float { val u = 1f - t; return u * u * u * a + 3f * u * u * t * b + 3f * u * t * t * c + t * t * t * d }

    val sling: IMesh by lazy {
        IB().apply {
            ao = 1f; hex(0xE39A55); mat(0.75f, 0f, 3f)
            limb((0..6).map { floatArrayOf(0f, 0.14f + it * 0.2f, 0.27f - 0.02f * sin(it / 6f * 3.14f), 0.24f) })
            for (s in listOf(-1f, 1f)) {
                hex(if (s < 0f) 0xE09650 else 0xE59F5A)
                limb((0..14).map { val t = it / 14f; floatArrayOf(s * bez(0.10f, 0.10f, 0.98f, 0.86f, t), bez(0.95f, 1.75f, 1.65f, 3.02f, t), 0.22f - 0.03f * t, 0.215f - 0.02f * t) })
                // corde enroulée au bout de la branche
                mat(0.2f, 0f, 0f); hex(0xE2BE82)
                for (k in 0 until 4) { push(); translate(s * 0.865f, 2.66f + k * 0.075f, 0f); lathe(floatArrayOf(-0.045f, -0.02f, 0.02f, 0.045f), floatArrayOf(0.20f, 0.248f, 0.248f, 0.20f), 18); pop() }
                mat(0.8f, 0f, 4f); hex(0xC4CAD2); for (z in listOf(-1f, 1f)) sphere(s * 0.862f, 2.98f, z * 0.175f, 0.075f, 8, 12)
                mat(0.75f, 0f, 3f)
            }
            mat(0.8f, 0f, 4f); hex(0xC4CAD2)
            for (z in listOf(-1f, 1f)) { sphere(0f, 0.55f, z * 0.22f, 0.07f, 8, 12); sphere(0f, 1.05f, z * 0.22f, 0.07f, 8, 12) }
            // socle de caoutchouc
            mat(0.35f, 0f, 0f); hex(0x2B2F3A)
            lathe(floatArrayOf(0f, 0.02f, 0.14f, 0.19f, 0.19f), floatArrayOf(0.62f, 0.66f, 0.60f, 0.50f, 0f), 28)
        }.build()
    }

    // ------------------------------------------------------------------ petites fabriques de décor
    private fun IB.tree(x: Float, z: Float, s: Float, seed: Int, leaf: Int, leaf2: Int, y: Float = 0f) {
        val r = Random(seed.toLong())
        mat(0.05f, 0f, 0f); hex(0x8A5A34); ao = 0.85f
        tube(x, y - 0.2f, z, x + 0.1f * s, y + 1.7f * s, z, 0.24f * s, 0.15f * s, 9)
        for (i in 0 until 6) {
            val a = i * 1.26f + r.nextFloat(); val d = if (i == 0) 0f else 0.75f * s; val h = (if (i == 0) 3.0f else 2.0f + 0.7f * r.nextFloat()) * s; val q = (if (i == 0) 1.15f else 0.8f + 0.25f * r.nextFloat()) * s
            blob(x + cos(a) * d, y + h, z + sin(a) * d, q, q * 0.9f, q, seed + i, 0.10f, 9, 13) { _, dy, _, n ->
                val t = (0.5f + 0.5f * dy); val c = if (n > 0.52f) leaf else leaf2; hex(c, 0.72f + 0.38f * t); ao = 0.55f + 0.45f * t; mat(0.12f, 0.012f * s, 0f)
            }
        }
        ao = 1f
    }

    private fun IB.pine(x: Float, z: Float, s: Float, seed: Int) {
        mat(0.05f, 0f, 0f); hex(0x6B452C); ao = 0.8f; tube(x, -0.2f, z, x, 0.9f * s, z, 0.2f * s, 0.16f * s, 8)
        for (i in 0 until 4) {
            val y = (0.6f + i * 0.85f) * s; val r = (1.35f - i * 0.30f) * s; val h = 1.25f * s
            push(); translate(x, y, z); rotate(SN.hash(seed, i, 3) * 360f, 0f, 1f, 0f)
            lathe(floatArrayOf(0f, 0.05f * h, 0.35f * h, 0.7f * h, h), floatArrayOf(r * 0.72f, r, r * 0.66f, r * 0.30f, 0.01f), 14) { u, v, _ ->
                val snow = v + 0.22f * sin(u * TAU * 5f + i) > 0.30f
                if (snow) { hex(0xF4F9FF, 0.96f); mat(0.1f, 0.004f, 0f) } else { hex(0x2F7A62, 0.85f + 0.2f * v); mat(0.08f, 0.004f, 0f) }
                ao = if (v < 0.1f) 0.55f else 1f
            }
            pop()
        }
        ao = 1f
    }

    private fun IB.cloud(x: Float, y: Float, z: Float, s: Float, seed: Int, tint: Int = 0xFFFFFF) {
        val r = Random(seed.toLong()); hex(tint); mat(0f, 0f, 5f); ao = 1f
        for (i in 0 until 7) {
            val u = (i - 3) / 3f; val q = s * (1.05f - 0.55f * abs(u)) * (0.8f + 0.35f * r.nextFloat())
            blob(x + u * s * 1.9f, y + q * 0.45f, z + (r.nextFloat() - 0.5f) * s * 0.8f, q, q * 0.82f, q, seed + i, 0.09f, 11, 16, flatBottom = -0.35f)
        }
    }

    private fun IB.pebble(x: Float, z: Float, s: Float, c: Int, seed: Int) { hex(c); mat(0.25f, 0f, 0f); blob(x, s * 0.28f, z, s, s * 0.6f, s * 0.85f, seed, 0.14f, 7, 10) }

    private fun IB.flower(x: Float, z: Float, h: Float, c: Int, seed: Int, y: Float = 0f) {
        val a = seed * 1.7f; val tx = x + 0.06f * cos(a); val tz = z + 0.06f * sin(a)
        mat(0.05f, 0f, 0f); hex(0x3F8F2E); tube(x, y, z, tx, y + h, tz, 0.018f, 0.014f, 5, false)
        push(); translate(tx, y + h, tz); rotate(18f, cos(a), 0f, sin(a)); mat(0.3f, 0f, 0f); hex(c)
        for (i in 0 until 6) { push(); rotate(i * 60f, 0f, 1f, 0f); translate(0.085f, 0f, 0f); scale(0.08f, 0.022f, 0.052f); sphere(0f, 0f, 0f, 1f, 5, 8); pop() }
        hex(0xFFC928); push(); scale(0.05f, 0.04f, 0.05f); sphere(0f, 0.4f, 0f, 1f, 6, 8); pop(); pop()
    }

    private fun IB.mushroom(x: Float, z: Float, s: Float, y: Float = 0f) {
        push(); translate(x, y, z); scale(s); mat(0.15f, 0f, 0f); hex(0xFFF3DC)
        lathe(floatArrayOf(0f, 0.15f, 0.5f), floatArrayOf(0.17f, 0.13f, 0.12f), 10)
        hex(0xF0453A); mat(0.9f, 0f, 0f); lathe(floatArrayOf(0.42f, 0.44f, 0.56f, 0.70f, 0.80f, 0.83f), floatArrayOf(0.10f, 0.40f, 0.42f, 0.32f, 0.15f, 0f), 18)
        hex(0xFFFFFF); mat(0.4f, 0f, 0f); for (i in 0 until 6) { val a = i * TAU / 6 + 0.3f; sphere(cos(a) * 0.30f, 0.69f, sin(a) * 0.30f, 0.055f, 5, 8) }; sphere(0f, 0.82f, 0f, 0.07f, 5, 8); pop()
    }

    private fun IB.deco(x: Float, z: Float, yaw: Float, c: Int, w: Float = 1f) {
        // cube oublié dans l'herbe, avec ses tenons
        push(); translate(x, 0.32f, z); rotate(yaw, 0f, 1f, 0f); hex(c); mat(0.95f, 0f, 0f); ao = 0.92f; rbox(0.42f * w, 0.32f, 0.36f, 0.07f, 2)
        for (i in 0 until 2) { push(); translate((i - 0.5f) * 0.42f * w, 0.32f, 0f); lathe(floatArrayOf(0f, 0.07f, 0.10f, 0.10f), floatArrayOf(0.14f, 0.14f, 0.115f, 0f), 12); pop() }; pop(); ao = 1f
    }

    /** Relief au loin : anneau de [r0] à [r1] ; [h] donne la hauteur, [c] règle la couleur. */
    private fun IB.hills(r0: Float, r1: Float, rows: Int, cols: Int, cz: Float, h: (Float, Float) -> Float, c: (Float, Float, Float) -> Unit) {
        val p = FloatArray(rows * (cols + 1) * 3); val ref = FloatArray(p.size); val at = FloatArray(rows * (cols + 1) * 7)
        for (i in 0 until rows) for (j in 0..cols) {
            val r = r0 * (r1 / r0).pow(i / (rows - 1f)); val a = j * TAU / cols; val x = sin(a) * r; val z = cz + cos(a) * r; val y = h(x, z) * sstep(r0, r0 * 1.7f, r)
            val k = i * (cols + 1) + j; p[k * 3] = x; p[k * 3 + 1] = y - 0.02f; p[k * 3 + 2] = z; ref[k * 3 + 1] = 1f
            c(x, y, z); at[k * 7] = cr; at[k * 7 + 1] = cg; at[k * 7 + 2] = cb; at[k * 7 + 3] = ao; at[k * 7 + 4] = fuzz; at[k * 7 + 6] = paint
        }
        grid(rows, cols + 1, p, ref, at, true)
    }

    private fun lerpHex(a: Int, b: Int, t: Float): Int {
        val u = t.coerceIn(0f, 1f); fun m(s: Int) = (((a shr s) and 255) * (1f - u) + ((b shr s) and 255) * u).toInt()
        return (m(16) shl 16) or (m(8) shl 8) or m(0)
    }

    // ------------------------------------------------------------------ chariots, étagères, cachettes et balançoires
    /** Un support mobile : [body] suit son corps (repère : milieu du dessus), [fixed] reste (repère du décor), [wheels] : x, y, z, rayon de chaque roue. */
    class RideGeo(val body: IMesh, val fixed: IMesh?, val wheels: FloatArray)
    private val rides = java.util.IdentityHashMap<Ride, RideGeo>()
    fun ride(r: Ride): RideGeo = synchronized(rides) { rides.getOrPut(r) { buildRide(r) } }

    /** Veines du bois : debout, ou couchées le long de x. */
    private const val UPRIGHT = 3f; private const val LYING = 3.4f; private const val STEEL = 4f
    private val OAK = intArrayOf(0xD9A066, 0xCB9058, 0xE0AA70, 0xC98C52)
    private fun IB.piece(x: Float, y: Float, z: Float, hx: Float, hy: Float, hz: Float, c: Int, vein: Float, r: Float = 0.04f) {
        push(); translate(x, y, z); hex(c); mat(if (vein == STEEL) 0.5f else 0.22f, 0f, vein); rbox(hx, hy, hz, r); pop()
    }
    /** Un plancher de quatre lames : son dessus est en y = 0. */
    private fun IB.planks(w: Float, d: Float, h: Float) { val n = 4; val hz = d / (2 * n); for (i in 0 until n) piece(0f, -h / 2, -d / 2 + hz * (2 * i + 1), w / 2, h / 2, hz - 0.018f, OAK[i], LYING) }

    private fun buildRide(r: Ride): RideGeo {
        val b = IB(); b.ao = 1f; var wheels = FloatArray(0); val hw = r.w / 2; val hd = r.d / 2
        when (r.kind) {
            Ride.ROLL -> {
                val wx = hw - 0.72f; val ax = Ride.WHEEL - r.y; val wz = hd + 0.10f
                b.planks(r.w, r.d, 0.16f)
                // longerons peints, traverses, essieux
                for (s in -1..1 step 2) { b.piece(0f, -0.29f, s * (hd - 0.20f), hw - 0.10f, 0.13f, 0.09f, 0xB4553C, LYING); b.piece(s * (hw - 0.16f), -0.29f, 0f, 0.09f, 0.12f, hd - 0.30f, 0xA2703F, UPRIGHT) }
                for (s in -1..1 step 2) { b.hex(0x6D7078); b.mat(0.4f, 0f, STEEL); b.tube(s * wx, ax, -wz, s * wx, ax, wz, 0.065f, 0.065f, 12); for (q in -1..1 step 2) b.piece(s * wx, (ax - 0.16f) / 2 - 0.04f, q * (hd - 0.20f), 0.13f, 0.17f, 0.10f, 0xA2703F, UPRIGHT) }
                wheels = floatArrayOf(-wx, ax, wz, Ride.WHEEL, wx, ax, wz, Ride.WHEEL, -wx, ax, -wz, Ride.WHEEL, wx, ax, -wz, Ride.WHEEL)
            }
            Ride.SLIDE -> {
                b.planks(r.w, r.d, Ride.BOARD); b.piece(0f, -0.15f, hd + 0.03f, hw, 0.13f, 0.045f, 0x3E86A8, LYING)
                val a = ArrayList<Float>(); for (s in -1..1 step 2) for (x in floatArrayOf(-0.34f, 0.34f)) a.addAll(listOf(x * r.w, -Ride.BOARD - 0.10f, s * 0.24f, 0.17f)); wheels = a.toFloatArray()
            }
            Ride.LIFT -> {
                // un coffre de planches debout, cerclé, qui sort du sol
                val h = r.thick; val n = 4; val hx = hw / n
                b.piece(0f, -0.07f, 0f, hw + 0.05f, 0.07f, hd + 0.05f, 0xE0AA70, LYING)
                for (s in -1..1 step 2) for (i in 0 until n) b.piece(-hw + hx * (2 * i + 1), -h / 2 - 0.07f, s * (hd - 0.07f), hx - 0.012f, h / 2 - 0.07f, 0.06f, OAK[(i + s + 1) % 4], UPRIGHT)
                for (s in -1..1 step 2) b.piece(s * (hw - 0.07f), -h / 2 - 0.07f, 0f, 0.055f, h / 2 - 0.07f, hd - 0.13f, OAK[1], UPRIGHT)
                for (s in -1..1 step 2) b.piece(0f, -0.42f, s * (hd + 0.01f), hw + 0.01f, 0.09f, 0.035f, 0xB4553C, LYING)
            }
            else -> {
                b.planks(r.w, r.d, Ride.BOARD - 0.08f)
                for (s in -1..1 step 2) { b.piece(s * (hw - 0.25f), -Ride.BOARD + 0.05f, 0f, 0.10f, 0.05f, hd - 0.04f, 0xA2703F, UPRIGHT)
                    // la corde passe dans la planche : un nœud dessus, un dessous
                    for (q in -1..1 step 2) { b.hex(0xD8B47C); b.mat(0.1f, 0f, 0f); b.sphere(s * (hw - 0.12f), 0.05f, q * (hd - 0.16f), 0.095f, 8, 12); b.sphere(s * (hw - 0.12f), -Ride.BOARD - 0.02f, q * (hd - 0.16f), 0.105f, 8, 12) } }
            }
        }
        val f = r.fixed; if (f.isEmpty() && r.kind != Ride.LIFT) return RideGeo(b.build(), null, wheels)
        val g = IB(); g.ao = 1f
        for (i in f.indices step 6) { val lie = f[i + 3] > f[i + 4]; g.piece(f[i], f[i + 1], f[i + 2], f[i + 3], f[i + 4], f[i + 5], if (lie) 0xC98C52 else OAK[(i / 6) % 4], if (lie) LYING else UPRIGHT, 0.05f) }
        when (r.kind) {
            // pieds et jambes de force du portique, colliers de corde sur la poutre
            Ride.SWING -> for (s in -1..1 step 2) {
                g.piece(s * r.frame, 0.10f, r.z, 0.15f, 0.10f, 0.95f, 0xA2703F, UPRIGHT, 0.05f)
                for (q in -1..1 step 2) { g.push(); g.translate(s * r.frame, 0.62f, r.z + q * 0.40f); g.rotate(-q * 36f, 1f, 0f, 0f); g.piece(0f, 0f, 0f, 0.075f, 0.62f, 0.075f, 0xCB9058, UPRIGHT); g.pop() }
                g.push(); g.translate(s * (r.frame - 0.42f), r.beamY - 0.42f, r.z); g.rotate(s * 45f, 0f, 0f, 1f); g.piece(0f, 0f, 0f, 0.075f, 0.58f, 0.075f, 0xCB9058, UPRIGHT); g.pop()
            }
            Ride.LIFT -> for (s in -1..1 step 2) { g.piece(r.x, 0.05f, r.z + s * (r.d / 2 + 0.17f), r.w / 2 + 0.26f, 0.07f, 0.10f, 0xA2703F, LYING); g.piece(r.x + s * (r.w / 2 + 0.17f), 0.05f, r.z, 0.10f, 0.068f, r.d / 2 + 0.08f, 0xA2703F, UPRIGHT) }
        }
        return RideGeo(b.build(), g.build(), wheels)
    }

    /** Roue de bois de rayon 1, axe le long de z : jante cerclée de fer, six rayons, moyeu. */
    val wheel: IMesh by lazy {
        IB().apply {
            ao = 1f
            push(); rotate(90f, 1f, 0f, 0f)
            hex(0x5B5E66); mat(0.35f, 0f, 0f); lathe(floatArrayOf(-0.17f, -0.17f, -0.17f, 0.17f, 0.17f, 0.17f), floatArrayOf(0.90f, 1f, 1f, 1f, 1f, 0.90f), 36)
            hex(0xC98C52); mat(0.22f, 0f, UPRIGHT); lathe(floatArrayOf(-0.19f, -0.19f, -0.19f, 0.19f, 0.19f, 0.19f, 0.19f, -0.19f), floatArrayOf(0.70f, 0.93f, 0.93f, 0.93f, 0.93f, 0.70f, 0.70f, 0.70f), 36)
            pop()
            for (k in 0 until 6) { push(); rotate(k * 60f, 0f, 0f, 1f); piece(0f, 0.42f, 0f, 0.085f, 0.34f, 0.10f, if (k == 0) 0xB4553C else 0xDDA76E, UPRIGHT); pop() }
            hex(0xA2703F); mat(0.22f, 0f, UPRIGHT); push(); rotate(90f, 1f, 0f, 0f); lathe(floatArrayOf(-0.27f, -0.25f, 0.25f, 0.27f), floatArrayOf(0f, 0.21f, 0.21f, 0f), 20); pop()
            hex(0x6D7078); mat(0.4f, 0f, STEEL); for (s in -1..1 step 2) sphere(0f, 0f, s * 0.26f, 0.09f, 8, 12)
        }.build()
    }

    // ------------------------------------------------------------------ les quatre décors
    private val cache = arrayOfNulls<WorldGeo>(Worlds.COUNT)
    fun world(w: Int): WorldGeo = synchronized(cache) { cache[w] ?: when (w) { Worlds.BEACH -> beach(); Worlds.SNOW -> snow(); Worlds.SKY -> sky(); else -> meadow() }.also { for (t in Towers.of(w)) for (r in t.rides) ride(r); wheel.count; cache[w] = it } }
    fun ready(w: Int): Boolean = cache[w] != null

    /** Les formes communes à tous les décors et le bruit sont calculés : le rendu peut les envoyer sans attendre. */
    @Volatile var warm = false; private set
    fun warmUp() { noise.size; wood; stud; jelly; ice; balloon; fruits.size; grape.count; half.count; sling.count; warm = true }

    private fun blades(n: Int, seed: Long, inside: (Float, Float) -> Float, col: (Float, Random) -> Int): FloatArray {
        val r = Random(seed); val out = FloatArray(n * 8); var k = 0; var guard = 0
        while (k < n && guard < n * 12) {
            guard++
            val x = (r.nextFloat() * 2f - 1f) * 15f; val z = -11f + r.nextFloat() * 31f
            val h = inside(x, z); if (h <= 0f) continue
            val q = SN.fbm(x * 0.5f + 40f, z * 0.5f + 40f, 3, 9); if (r.nextFloat() > 0.35f + q * 1.1f) continue
            val c = col(q, r); val o = k * 8
            out[o] = x; out[o + 1] = z; out[o + 2] = h * (0.55f + 0.75f * r.nextFloat()) * (0.7f + 0.6f * q); out[o + 3] = r.nextFloat() * TAU
            out[o + 4] = ((c shr 16) and 255) / 255f; out[o + 5] = ((c shr 8) and 255) / 255f; out[o + 6] = (c and 255) / 255f; out[o + 7] = r.nextFloat(); k++
        }
        return out.copyOf(k * 8)
    }

    private fun meadow(): WorldGeo {
        val near = IB().apply {
            val r = Random(3)
            for (i in 0 until 46) {
                val x = (r.nextFloat() * 2f - 1f) * 12f; val z = -9f + r.nextFloat() * 24f
                if (abs(x) < 3.6f + (if (z < 8f) 2f else 0f)) continue
                flower(x, z, 0.28f + 0.22f * r.nextFloat(), intArrayOf(0xFFFFFF, 0xFF7FB2, 0xFFD23C, 0xB78CFF, 0xFF5D5D)[i % 5], i)
            }
            mushroom(-5.6f, 8.2f, 1.0f); mushroom(-6.5f, 7.4f, 0.7f); mushroom(6.4f, 1.2f, 1.1f); mushroom(7.2f, 2.0f, 0.65f)
            deco(-4.4f, 12.6f, 24f, 0xF4F1E8); deco(5.2f, 10.0f, -32f, 0xF0343C, 1.3f); deco(-7.4f, 3.0f, 60f, 0x1F7BF2); deco(8.2f, -3.2f, 12f, 0xFFC81E); deco(-8.6f, -4.2f, -20f, 0x2DB552, 1.4f)
            for (i in 0 until 12) pebble((r.nextFloat() * 2f - 1f) * 11f, -10f + r.nextFloat() * 26f, 0.12f + 0.16f * r.nextFloat(), intArrayOf(0xD8D2C4, 0xBDB6AA, 0xE6DDCB)[i % 3], i)
            // barrière blanche derrière la tour
            mat(0.5f, 0f, 0f); hex(0xFFF9EE)
            for (i in 0 until 21) { val x = (i - 10) * 1.55f; val z = -13f - 0.02f * x * x; push(); translate(x, 0.72f, z); rbox(0.17f, 0.78f, 0.07f, 0.06f, 2); pop() }
            for (y in listOf(0.5f, 1.05f)) for (i in 0 until 20) { val x = (i - 9.5f) * 1.55f; push(); translate(x, y, -13f - 0.02f * x * x - 0.08f); rotate(atanDeg(0.04f * x), 0f, 1f, 0f); rbox(0.80f, 0.10f, 0.05f, 0.04f, 1); pop() }
        }.build()
        val far = IB().apply {
            val hill = { x: Float, z: Float -> 3.6f + 5f * SN.fbm(x * 0.03f + 60f, z * 0.03f + 60f, 3, 4) + 0.06f * sqrt(x * x + z * z) - (if (z > 10f) 3f else 0f) }
            hills(26f, 150f, 16, 64, 4f, hill) { x, y, z -> hex(lerpHex(0x6FA838, 0xA8D25A, SN.fbm(x * 0.05f + 30f, z * 0.05f + 30f, 3, 8) * 1.3f - 0.15f)); mat(0f, 0f, 0f); ao = 1f }
            val r = Random(11)
            for (i in 0 until 30) { val a = -1.9f + 3.8f * i / 29f + 0.08f * r.nextFloat(); val d = 24f + 32f * r.nextFloat(); val x = sin(a) * d; val z = 4f - cos(a) * d; val h = hill(x, z) * sstep(26f, 44f, sqrt(x * x + (z - 4f) * (z - 4f))); tree(x, z, 1.0f + 0.9f * r.nextFloat(), i, 0x7DBB3C, 0x5FA033, h - 0.1f) }
        }.build()
        val sky = IB().apply { cloud(-42f, 13f, -88f, 11f, 1); cloud(48f, 16f, -92f, 13f, 2); cloud(6f, 26f, -110f, 9f, 3); cloud(-80f, 30f, -60f, 10f, 4); cloud(86f, 26f, -40f, 10f, 5); cloud(-30f, 30f, 90f, 12f, 6); cloud(50f, 24f, 90f, 12f, 7) }.build()
        val grass = blades(7600, 5, { x, z ->
            // plus court là où l'on joue, haut et dru sur les bords et devant la fronde
            val lane = sstep(2.2f, 6.5f, abs(x)); val front = sstep(15.8f, 18.5f, z); 0.20f + 0.26f * max(lane, front * 0.9f)
        }) { q, r -> lerpHex(0x5B9A28, 0xA5D648, q * 1.2f - 0.1f + (r.nextFloat() - 0.5f) * 0.4f) }
        return WorldGeo(listOf(near), listOf(far, sky), grass)
    }

    private fun atanDeg(s: Float) = kotlin.math.atan(s) * 57.29578f

    private fun IB.palm(x: Float, z: Float, h: Float, lean: Float, seed: Int, y0: Float = 0f) {
        mat(0.1f, 0f, 0f); var px = x; var py = y0 - 0.2f; val n = 9
        for (i in 1..n) { val t = i / n.toFloat(); val nx = x + lean * t * t; val ny = y0 + h * t; hex(if (i % 2 == 0) 0xB98A56 else 0xA67846); tube(px, py, z, nx, ny, z, 0.27f - 0.12f * t + 0.03f, 0.25f - 0.12f * t, 9, false); px = nx; py = ny }
        hex(0x7A4A2A); for (i in 0 until 3) sphere(px + 0.22f * cos(i * 2.1f), py - 0.16f, z + 0.22f * sin(i * 2.1f), 0.18f, 8, 10)
        for (i in 0 until 9) {
            val a = i * 40f + seed * 13f; val rows = 9; val len = 2.5f + 0.5f * SN.hash(seed, i, 2)
            val p = FloatArray(rows * 3 * 3); val ref = FloatArray(p.size); val at = FloatArray(rows * 3 * 7)
            for (q in 0 until rows) for (j in 0 until 3) {
                val t = q / (rows - 1f); val k = q * 3 + j; val w = 0.42f * sin(min(1f, t * 1.15f + 0.08f) * PI_F).coerceAtLeast(0f) * (if (q % 2 == 1) 0.78f else 1f)
                p[k * 3] = t * len; p[k * 3 + 1] = 0.55f * t - 1.75f * t * t - (if (j != 1) 0.16f * w * 2f else 0f); p[k * 3 + 2] = (j - 1) * w; ref[k * 3 + 1] = 1f
                val c = 0.7f + 0.4f * t; at[k * 7] = 0.36f * c; at[k * 7 + 1] = 0.72f * c; at[k * 7 + 2] = 0.24f * c; at[k * 7 + 3] = 0.6f + 0.4f * t; at[k * 7 + 4] = 0.35f; at[k * 7 + 5] = 0.05f + 0.08f * t
            }
            push(); translate(px, py, z); rotate(a, 0f, 1f, 0f); grid(rows, 3, p, ref, at, false); pop()
        }
        sway = 0f; ao = 1f
    }

    private fun beach(): WorldGeo {
        val near = IB().apply {
            val r = Random(8)
            palm(-9.4f, -5.5f, 6.4f, 1.6f, 1); palm(-11.6f, -2.5f, 5.2f, -1.2f, 2); palm(10.6f, -7f, 6.8f, -1.8f, 3); palm(-9.8f, 9f, 5.6f, 1.2f, 4)
            // parasol rayé et sa serviette
            push(); translate(7.4f, 0f, 1.6f); rotate(-9f, 0f, 0f, 1f); mat(0.6f, 0f, 0f); hex(0xFFFFFF); tube(0f, 0f, 0f, 0f, 3.6f, 0f, 0.06f, 0.06f, 8)
            lathe(floatArrayOf(2.75f, 2.80f, 3.12f, 3.42f, 3.60f, 3.64f), floatArrayOf(2.05f, 2.06f, 1.62f, 0.98f, 0.30f, 0f), 32) { u, _, _ -> hex(if ((u * 8f).toInt() % 2 == 0) 0xFF5A5F else 0xFFF6E8); mat(0.35f, 0f, 0f) }
            hex(0xFFC81E); sphere(0f, 3.7f, 0f, 0.12f, 8, 10); pop()
            mat(0.05f, 0f, 0f); push(); translate(7.0f, 0.03f, 3.4f); rotate(14f, 0f, 1f, 0f); for (i in 0 until 6) { hex(if (i % 2 == 0) 0x35B6E8 else 0xFFFFFF); push(); translate((i - 2.5f) * 0.42f, 0f, 0f); rbox(0.21f, 0.03f, 1.5f, 0.02f, 1); pop() }; pop()
            // ballon de plage
            push(); translate(-6.4f, 0.72f, 4.6f); rotate(28f, 1f, 0f, 0.4f); mat(1.1f, 0f, 0f)
            val lat = 14; val lon = 36; lathe(FloatArray(lat + 1) { -cos(it * PI_F / lat) * 0.72f }, FloatArray(lat + 1) { sin(it * PI_F / lat) * 0.72f }, lon) { u, _, _ -> hex(intArrayOf(0xF0343C, 0xFFFFFF, 0x1F7BF2, 0xFFFFFF, 0xFFC81E, 0xFFFFFF)[(u * 5.999f).toInt()]) }; pop()
            // seau, pelle et château
            push(); translate(5.0f, 0f, 9.2f); mat(1f, 0f, 0f); hex(0x1FA7F2); lathe(floatArrayOf(0f, 0.02f, 0.74f, 0.80f, 0.80f, 0.70f, 0.1f), floatArrayOf(0f, 0.34f, 0.46f, 0.50f, 0.45f, 0.42f, 0.32f), 24)
            hex(0xFFF6E8); for (i in 0..12) { val a0 = PI_F * i / 13f; val a1 = PI_F * (i + 1) / 13f; tube(-cos(a0) * 0.48f, 0.76f + sin(a0) * 0.42f, 0f, -cos(a1) * 0.48f, 0.76f + sin(a1) * 0.42f, 0f, 0.03f, 0.03f, 6, false) }; pop()
            push(); translate(6.1f, 0.12f, 9.9f); rotate(38f, 0f, 1f, 0f); mat(1f, 0f, 0f); hex(0xFF8420); tube(0f, 0f, 0f, 0.95f, 0.08f, 0f, 0.05f, 0.05f, 8); push(); translate(1.2f, 0.05f, 0f); rbox(0.3f, 0.05f, 0.24f, 0.05f, 2); pop(); pop()
            for (i in 0 until 16) {
                val x = (r.nextFloat() * 2f - 1f) * 11f; val z = -9f + r.nextFloat() * 24f; if (abs(x) < 3.4f) continue
                if (i % 3 == 0) star(x, z, 0.32f, if (i % 2 == 0) 0xFF8A5C else 0xFFC04A, i) else pebble(x, z, 0.12f + 0.14f * r.nextFloat(), intArrayOf(0xFFF1E0, 0xF6C9B0, 0xD9CFC0)[i % 3], i)
            }
            for (i in 0 until 7) { val a = i * 0.9f; pebble(-13f + 3f * cos(a), -9.5f + 2f * sin(a), 0.6f + 0.8f * r.nextFloat(), 0xA9A39C, i + 30) }
        }.build()
        val far = IB().apply {
            for ((k, q) in listOf(floatArrayOf(-58f, -92f, 13f), floatArrayOf(44f, -118f, 18f), floatArrayOf(98f, -72f, 12f)).withIndex()) {
                hex(0x6FB45A); mat(0f, 0f, 0f); blob(q[0], -1f, q[1], q[2], q[2] * 0.45f, q[2] * 0.7f, 50 + k, 0.22f, 12, 20) { _, dy, _, n -> if (dy < 0.12f) hex(0xF0D9A0) else hex(lerpHex(0x4F9B47, 0x8CCB5E, n)) }
            }
            // voilier
            push(); translate(17f, 0f, -52f); rotate(-24f, 0f, 1f, 0f); mat(0.8f, 0f, 0f); hex(0xF0343C); push(); translate(0f, 0.35f, 0f); scale(2.4f, 0.6f, 0.8f); sphere(0f, 0f, 0f, 1f, 8, 14); pop()
            hex(0xFFFFFF); tube(0f, 0.6f, 0f, 0f, 5.4f, 0f, 0.07f, 0.05f, 6); for (q in listOf(1f, -1f)) { hex(if (q > 0f) 0xFFFFFF else 0xFFC81E); val a = vtx(q * 0.15f, 1.1f, 0f, 0f, 0f, 1f); val b = vtx(q * (if (q > 0f) 2.3f else 1.6f), 1.15f, 0.1f, 0f, 0f, 1f); val c = vtx(q * 0.12f, 5.1f, 0f, 0f, 0f, 1f); if (q > 0f) tri(a, b, c) else tri(a, c, b) }; pop()
            cloud(-50f, 14f, -120f, 13f, 21); cloud(40f, 20f, -130f, 12f, 22); cloud(0f, 32f, -130f, 8f, 23); cloud(100f, 26f, -60f, 12f, 24); cloud(-100f, 24f, -50f, 12f, 25); cloud(20f, 26f, 100f, 14f, 26)
            hills(40f, 140f, 10, 48, 60f, { x, z -> if (z > 30f) 5f * SN.fbm(x * 0.03f + 9f, z * 0.03f + 9f, 3, 3) else -3f }) { _, _, _ -> hex(0xF1D7A0); mat(0f, 0f, 0f); ao = 1f }
        }.build()
        val grass = blades(700, 9, { x, z -> val d = min((x + 10f) * (x + 10f) + (z + 4f) * (z + 4f), (x - 10.6f) * (x - 10.6f) + (z + 7f) * (z + 7f)); if (d < 5f) 0.7f else 0f }) { q, _ -> lerpHex(0x8DB04A, 0xC9D870, q) }
        return WorldGeo(listOf(near), listOf(far), grass)
    }

    private fun IB.star(x: Float, z: Float, s: Float, c: Int, seed: Int) {
        push(); translate(x, 0.05f, z); rotate(seed * 47f, 0f, 1f, 0f); hex(c); mat(0.3f, 0f, 0f)
        for (i in 0 until 5) { val a = i * TAU / 5; tube(0f, 0.03f, 0f, cos(a) * s, 0f, sin(a) * s, s * 0.32f, s * 0.12f, 8) }; pop()
    }

    private fun snow(): WorldGeo {
        val near = IB().apply {
            val r = Random(5)
            for (i in 0 until 12) { val s = if (i % 2 == 0) -1f else 1f; val x = s * (6.8f + 5f * r.nextFloat()); val z = -9f + i * 2.1f; hex(0xF2F8FF); mat(0.08f, 0f, 7f); blob(x, -0.15f, z, 1.2f + r.nextFloat(), 0.55f + 0.3f * r.nextFloat(), 1.1f, 60 + i, 0.10f, 8, 14) }
            // l'igloo
            push(); translate(-8.2f, 0f, -4.5f); mat(0.25f, 0f, 7f)
            lathe(FloatArray(12) { sin(it / 11f * PI_F / 2f) * 2.4f }, FloatArray(12) { cos(it / 11f * PI_F / 2f) * 2.5f }, 30) { u, v, _ -> val row = floor(v * 5.5f); val joint = fract(v * 5.5f) < 0.16f || fract(u * 12f + row * 0.5f) < 0.07f; hex(if (joint) 0xB9D2EC else 0xF0F7FF) }
            rotate(35f, 0f, 1f, 0f); translate(0f, 0f, 2.3f); hex(0xE6F1FC); for (k in 0 until 2) { push(); translate(0f, 0f, k * 0.45f); lathe2(1.0f, 0.75f); pop() }
            hex(0xFFB547); mat(0f, 0f, 6f); push(); translate(0f, 0.36f, 0.05f); scale(0.70f, 0.70f, 0.05f); sphere(0f, 0f, 0f, 1f, 10, 16); pop(); pop()
            // lanternes de neige : la lumière est au chaud dedans
            for (q in listOf(floatArrayOf(-4.8f, 9.6f), floatArrayOf(5.4f, 7.0f), floatArrayOf(7.6f, -2.4f), floatArrayOf(-6.0f, 2.4f))) {
                hex(0xFFC766); mat(0f, 0f, 6f); sphere(q[0], 0.36f, q[1], 0.17f, 8, 10); hex(0xF4F9FF); mat(0.2f, 0f, 7f)
                for (l in 0 until 3) { val n = 7 - l * 2; val rr = 0.46f - l * 0.14f; for (i in 0 until n) { val a = (i + l * 0.5f) * TAU / n; sphere(q[0] + cos(a) * rr, 0.16f + l * 0.26f, q[1] + sin(a) * rr, 0.185f, 7, 10) } }
                sphere(q[0], 0.98f, q[1], 0.17f, 7, 10)
            }
            // cristaux de glace
            for (i in 0 until 9) { val x = 9.5f + 1.6f * r.nextFloat(); val z = -8f + i * 0.7f; push(); translate(x, 0f, z); rotate(-22f + 44f * r.nextFloat(), 0f, 0f, 1f); rotate(r.nextFloat() * 90f, 0f, 1f, 0f); hex(lerpHex(0x9FE0FF, 0xE6FAFF, r.nextFloat())); mat(1.6f, 0f, 0f); val h = 0.9f + 1.9f * r.nextFloat(); lathe(floatArrayOf(-0.2f, h * 0.75f, h), floatArrayOf(0.24f, 0.30f, 0f), 6); pop() }
            deco(4.6f, 11.4f, 28f, 0xF0343C); deco(-5.6f, 12.4f, -18f, 0x1F7BF2, 1.3f)
        }.build()
        val far = IB().apply {
            val hill = { x: Float, z: Float -> 5f + 12f * SN.fbm(x * 0.035f + 20f, z * 0.035f + 20f, 4, 6).pow(1.4f) + (if (z < -20f) 6f else 0f) }
            hills(24f, 150f, 18, 72, 4f, hill) { x, y, z -> hex(lerpHex(0xC3D6F2, 0xFAFDFF, SN.fbm(x * 0.06f + 9f, z * 0.06f + 9f, 3, 2) * 1.2f)); mat(0f, 0f, 7f); ao = 1f }
            val r = Random(17)
            for (i in 0 until 34) { val a = -2.1f + 4.2f * i / 33f + 0.05f * r.nextFloat(); val d = 17f + 24f * r.nextFloat(); val x = sin(a) * d; val z = 4f - cos(a) * d; push(); translate(0f, hill(x, z) * sstep(24f, 40.8f, sqrt(x * x + (z - 4f) * (z - 4f))) - 0.1f, 0f); pine(x, z, 1.1f + 0.9f * r.nextFloat(), i); pop() }
        }.build()
        return WorldGeo(listOf(near), listOf(far), FloatArray(0))
    }

    private fun fract(x: Float) = x - floor(x)
    /** Arche d'entrée de l'igloo : demi-tuyau épais, ouvert vers +z. */
    private fun IB.lathe2(r1: Float, r0: Float) {
        val n = 16
        for (i in 0 until n) { val a0 = PI_F * i / n; val a1 = PI_F * (i + 1) / n; val rm = (r0 + r1) / 2; tube(cos(a0) * rm, sin(a0) * rm, 0f, cos(a1) * rm, sin(a1) * rm, 0f, (r1 - r0) * 0.9f, (r1 - r0) * 0.9f, 8, true) }
    }

    private fun IB.islet(x: Float, y: Float, z: Float, r: Float, depth: Float, seed: Int, top: Int, top2: Int) {
        // dessus plat herbeux, bord qui retombe, dessous de roche qui s'effile
        val rows = 16; val seg = 56; val p = FloatArray(rows * (seg + 1) * 3); val ref = FloatArray(p.size); val at = FloatArray(rows * (seg + 1) * 7)
        for (i in 0 until rows) for (j in 0..seg) {
            val a = (j % seg) * TAU / seg; val t = i / (rows - 1f)
            val edge = 1f + 0.05f * sin(a * 3f + seed) + 0.03f * sin(a * 7f + seed * 2f)
            val rr: Float; val yy: Float
            if (i < 6) { rr = r * edge * (i / 5f); yy = if (i == 5) -0.10f else 0f }
            else { val u = (i - 5) / (rows - 6f); val nz = SN.fbm(cos(a) * 2.2f + seed, sin(a) * 2.2f + u * 4f + 30f, 3, seed); rr = r * edge * (1f - u).pow(0.75f) * (1.03f - 0.35f * u + 0.5f * (nz - 0.5f) * sin(u * PI_F)); yy = -0.25f - depth * u * (0.85f + 0.5f * (nz - 0.5f)) }
            val k = i * (seg + 1) + j
            p[k * 3] = x + cos(a) * rr; p[k * 3 + 1] = y + yy; p[k * 3 + 2] = z + sin(a) * rr
            ref[k * 3] = if (i < 6) 0f else cos(a); ref[k * 3 + 1] = if (i < 6) 1f else -0.4f; ref[k * 3 + 2] = if (i < 6) 0f else sin(a)
            val c = if (i < 6) lerpHex(top, top2, SN.fbm(cos(a) * rr * 0.5f + 20f, sin(a) * rr * 0.5f + 20f, 3, 3) * 1.4f - 0.2f) else if (i == 6) 0x7FA23E else lerpHex(0xC79468, 0x9A7BA0, (i - 6) / 9f + 0.4f * sin(yy * 3f) * 0.3f)
            at[k * 7] = ((c shr 16) and 255) / 255f; at[k * 7 + 1] = ((c shr 8) and 255) / 255f; at[k * 7 + 2] = (c and 255) / 255f; at[k * 7 + 3] = if (i < 6) 1f else 0.85f - 0.25f * t
        }
        grid(rows, seg + 1, p, ref, at, true)
    }

    private fun IB.hotAir(x: Float, y: Float, z: Float, s: Float, a: Int, b: Int) {
        push(); translate(x, y, z); scale(s); mat(0.45f, 0f, 0f)
        lathe(FloatArray(15) { val t = it / 14f; -1.35f + 2.5f * t }, FloatArray(15) { val t = it / 14f; if (it == 14) 0f else sin((0.10f + 0.90f * t).pow(1.25f) * PI_F).coerceAtLeast(0f).pow(0.7f) * 1.15f }, 32) { u, v, _ -> hex(if (v in 0.52f..0.64f) 0xFFF6E8 else if ((u * 10f).toInt() % 2 == 0) a else b); ao = 0.75f + 0.25f * v }
        ao = 1f; hex(0x8A5A34); push(); translate(0f, -1.95f, 0f); rbox(0.2f, 0.15f, 0.2f, 0.04f, 2); pop(); hex(0xE2BE82); for (i in 0 until 4) { val q = i * TAU / 4 + 0.78f; tube(cos(q) * 0.22f, -1.8f, sin(q) * 0.22f, cos(q) * 0.33f, -1.3f, sin(q) * 0.33f, 0.012f, 0.012f, 4, false) }; pop()
    }

    private fun sky(): WorldGeo {
        val near = IB().apply {
            islet(0f, 0f, 0f, 9.4f, 8.5f, 2, 0x8FC24A, 0xC2DE6A); islet(0f, 0f, 16.2f, 4.0f, 4.2f, 5, 0x8FC24A, 0xC2DE6A)
            val r = Random(4)
            for (i in 0 until 30) { val a = r.nextFloat() * TAU; val d = 6.6f + 2.2f * r.nextFloat(); flower(cos(a) * d, sin(a) * d, 0.25f + 0.18f * r.nextFloat(), intArrayOf(0xFFFFFF, 0xFF8FC0, 0xFFD23C, 0xC79BFF)[i % 4], i) }
            for (i in 0 until 9) { val a = 0.4f + i * 0.33f; flower(cos(a) * 3.1f, 16.2f + sin(a) * 3.1f, 0.26f, intArrayOf(0xFFFFFF, 0xFF8FC0, 0xFFD23C)[i % 3], i) }
            tree(-7.3f, -3.4f, 0.85f, 3, 0xFFB7D0, 0xFF8FB8); tree(7.0f, -4.4f, 0.75f, 4, 0xFFC7DA, 0xFF9AC0); mushroom(6.8f, 3.4f, 0.8f); mushroom(-2.6f, 17.2f, 0.6f)
        }.build()
        val far = IB().apply {
            val spots = listOf(floatArrayOf(-26f, 1f, -34f, 6.5f), floatArrayOf(27f, 5f, -44f, 7.5f), floatArrayOf(-48f, 10f, -70f, 9f), floatArrayOf(52f, -3f, -30f, 6f), floatArrayOf(-40f, -2f, 14f, 6f), floatArrayOf(44f, 6f, 26f, 7f), floatArrayOf(6f, 9f, -86f, 10f))
            for ((k, q) in spots.withIndex()) {
                mat(0f, 0f, 0f); islet(q[0], q[1], q[2], q[3], q[3] * 1.15f, 10 + k, 0x8FC24A, 0xC2DE6A)
                for (i in 0 until 4) { val a = i * 1.7f + k; tree(q[0] + cos(a) * q[3] * 0.5f, q[2] + sin(a) * q[3] * 0.5f, q[3] * 0.16f, k * 7 + i, if (k % 2 == 0) 0xFFB7D0 else 0x86C24A, if (k % 2 == 0) 0xFF8FB8 else 0x66A63C, q[1]) }
            }
            // une cascade tombe de la grande île de droite
            mat(0.6f, 0f, 8f); hex(0xBFEAFF); val x0 = 24.6f; val z0 = -36.9f
            for (i in 0 until 10) { val y1 = 5f - i * 1.6f; val a = vtx(x0 - 0.9f, y1, z0, 0f, 0f, 1f); val b = vtx(x0 + 0.9f, y1, z0, 0f, 0f, 1f); val c = vtx(x0 + 1.0f, y1 - 1.6f, z0 + 0.1f, 0f, 0f, 1f); val d = vtx(x0 - 1.0f, y1 - 1.6f, z0 + 0.1f, 0f, 0f, 1f); tri(a, c, b); tri(a, d, c) }
            hotAir(-15f, 12f, -40f, 2.6f, 0xF0343C, 0xFFC81E); hotAir(17f, 16f, -60f, 3.2f, 0x1F7BF2, 0xFFFFFF); hotAir(38f, 14f, -20f, 2.2f, 0x8E45E6, 0xFF8FC0); hotAir(-34f, 17f, 4f, 2.4f, 0x2DB552, 0xFFF1A0)
        }.build()
        val clouds = IB().apply {
            val t = 0xFFF1E4; val r = Random(9)
            for (i in 0 until 15) { val a = i * TAU / 15 + 0.2f * r.nextFloat(); val d = 24f + 46f * r.nextFloat(); cloud(sin(a) * d, -10.5f + 4f * r.nextFloat(), cos(a) * d, 4.5f + 4.5f * r.nextFloat(), 40 + i, t) }
            cloud(-60f, 22f, -100f, 10f, 71, t); cloud(66f, 28f, -100f, 11f, 72, t)
        }.build()
        val grass = blades(6000, 6, { x, z -> val d = sqrt(x * x + z * z); val e = sqrt(x * x + (z - 16.2f) * (z - 16.2f)); if (d < 8.7f) 0.15f + 0.22f * sstep(5f, 8f, d) else if (e < 3.6f) 0.16f + 0.18f * sstep(1.6f, 3.2f, e) else 0f }) { q, r -> lerpHex(0x7FB03A, 0xCFE373, q * 1.2f - 0.1f + (r.nextFloat() - 0.5f) * 0.4f) }
        return WorldGeo(listOf(near), listOf(far, clouds), grass)
    }

    // ------------------------------------------------------------------ bruit : nuages (r), nuages fins (v), toile (b), grain (a)
    const val NOISE_N = 256
    val noise: ByteArray by lazy {
        val n = NOISE_N; val out = ByteArray(n * n * 4); val r = Random(21); val pts = 56
        val qx = FloatArray(pts) { r.nextFloat() }; val qy = FloatArray(pts) { r.nextFloat() }
        fun st(v: Float, k: Float) = (((v - 0.5f) * k + 0.5f).coerceIn(0f, 1f) * 255f).toInt().toByte()
        for (j in 0 until n) for (i in 0 until n) {
            val u = i / n.toFloat(); val v = j / n.toFloat(); val o = (j * n + i) * 4
            var f1 = 9f; var f2 = 9f
            for (k in 0 until pts) { var dx = abs(u - qx[k]); if (dx > 0.5f) dx = 1f - dx; var dy = abs(v - qy[k]); if (dy > 0.5f) dy = 1f - dy; val d = dx * dx + dy * dy; if (d < f1) { f2 = f1; f1 = d } else if (d < f2) f2 = d }
            out[o] = st(SN.fbm(u * 4f, v * 4f, 4, 11, 4, 4), 1.7f)
            out[o + 1] = st(SN.fbm(u * 9f, v * 9f, 4, 12, 9, 9), 1.7f)
            out[o + 2] = (kotlin.math.exp(-(sqrt(f2) - sqrt(f1)) * 34f) * 255f).toInt().toByte()
            out[o + 3] = st(SN.fbm(u * 48f, v * 48f, 2, 13, 48, 48), 1.6f)
        }
        out
    }
}
