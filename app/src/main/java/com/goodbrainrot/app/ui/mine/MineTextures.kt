package com.goodbrainrot.app.ui.mine

import com.goodbrainrot.app.ui.broom.BroomTextures
import com.goodbrainrot.app.ui.broom.Tex
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Matières de la mine : numéro porté par chaque sommet (voir [mt]), le shader en tire la trame et la façon de prendre la lumière. */
internal object Mat {
    const val ROCK = 0; const val DIRT = 1; const val WOOD = 2; const val WOOD_Y = 3; const val WOOD_Z = 4; const val CLOTH = 5; const val LEATHER = 6; const val SKIN = 7; const val METAL = 8; const val BONE = 9; const val CRYSTAL = 10; const val PAINT = 11; const val LAMP = 12; const val GEM = 13; const val IRON = 14
    /** La roche mère : les murs, que rien ne casse. Lisse, sombre et froide, à l'opposé des blocs. */
    const val BED = 15
}

// ===========================================================================
// « Mine de rien » — les trames, calculées une fois pendant que l'écran s'ouvre ; chacune se raccorde à elle-même.
// Rouge : clair et foncé ; vert : creux ; bleu et alpha : pente du relief. Le bois, la toile, le cuir et la peau viennent du balai volant.
// ===========================================================================
internal object MineTextures {
    const val T = 512
    const val ROCK = 0; const val DIRT = 1; const val WOOD = 2; const val CLOTH = 3; const val LEATHER = 4; const val SKIN = 5; const val METAL = 6; const val BONE = 7; const val CRACK = 8; const val COUNT = 9
    @Volatile var layers: Array<ByteBuffer>? = null; private set

    fun hash(x: Int, y: Int, s: Int): Float { var h = x * 374761393 + y * 668265263 + s * 974711; h = (h xor (h ushr 13)) * 1274126177; return ((h xor (h ushr 16)) and 0xFFFF) / 65535f }
    private fun noise(x: Float, y: Float, p: Int, q: Int, s: Int): Float {
        val ix = floor(x).toInt(); val iy = floor(y).toInt(); val fx = x - ix; val fy = y - iy; val u = fx * fx * (3 - 2 * fx); val v = fy * fy * (3 - 2 * fy); val x0 = Math.floorMod(ix, p); val x1 = (x0 + 1) % p; val y0 = Math.floorMod(iy, q); val y1 = (y0 + 1) % q
        val a = hash(x0, y0, s); val b = hash(x1, y0, s); val c = hash(x0, y1, s); val d = hash(x1, y1, s); return a + (b - a) * u + (c - a) * v + (a - b - c + d) * u * v
    }
    private fun fbm(u: Float, v: Float, p: Int, s: Int, oct: Int): Float { var a = 0f; var k = 0.5f; var w = 0f; var f = 1; for (i in 0 until oct) { a += k * noise(u * p * f, v * p * f, p * f, p * f, s + i * 7); w += k; k *= 0.5f; f *= 2 }; return a / w }
    /** Cellules : [o] reçoit la distance au point le plus proche, au suivant, et le numéro de la cellule. */
    private fun cells(u: Float, v: Float, p: Int, s: Int, o: FloatArray) {
        val x = u * p; val y = v * p; val ix = floor(x).toInt(); val iy = floor(y).toInt(); var a = 9f; var b = 9f; var id = 0f
        for (j in -1..1) for (i in -1..1) { val cx = Math.floorMod(ix + i, p); val cy = Math.floorMod(iy + j, p); val dx = ix + i + 0.1f + 0.8f * hash(cx, cy, s) - x; val dy = iy + j + 0.1f + 0.8f * hash(cx, cy, s + 1) - y; val d = dx * dx + dy * dy; if (d < a) { b = a; a = d; id = hash(cx, cy, s + 2) } else if (d < b) b = d }
        o[0] = sqrt(a); o[1] = sqrt(b); o[2] = id
    }
    private fun st(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3f - 2f * t) }

    /** [o] reçoit ton, creux et hauteur du point. */
    private fun point(l: Int, u: Float, v: Float, o: FloatArray, w: FloatArray) {
        when (l) {
            ROCK -> {
                // roche éclatée : facettes, strates, grain et petits trous
                val wx = (fbm(u, v, 4, 5, 3) - 0.5f) * 0.10f; val wy = (fbm(u, v, 4, 9, 3) - 0.5f) * 0.10f; cells(u + wx, v + wy, 7, 13, w); val e = w[1] - w[0]; val plate = w[2]; val edge = st(0f, 0.10f, e)
                val a = fbm(u, v, 5, 17, 5); val b = fbm(u, v, 14, 23, 4); val g = noise(u * 190f, v * 190f, 190, 190, 29); val r = 1f - abs(fbm(u, v, 9, 31, 4) - 0.5f) * 2f; val ridge = st(0.90f, 1f, r)
                cells(u, v, 26, 37, w); val pit = st(0.30f, 0.06f, w[0]) * (if (w[2] > 0.7f) 1f else 0f)
                o[0] = 0.50f + (a - 0.5f) * 0.46f + (b - 0.5f) * 0.36f + (plate - 0.5f) * 0.10f + (g - 0.5f) * 0.14f - ridge * 0.09f - pit * 0.05f - (1f - edge) * 0.05f
                o[1] = 1f - ridge * 0.35f - pit * 0.25f - (1f - edge) * 0.22f
                o[2] = (a - 0.5f) * 5.2f + (b - 0.5f) * 3.0f + plate * 0.8f * edge + (g - 0.5f) * 0.42f - ridge * 0.7f - pit * 0.6f
            }
            DIRT -> {
                // terre battue : bosses douces, sable, gravillons enfoncés
                val a = fbm(u, v, 4, 41, 5); val b = fbm(u, v, 22, 43, 3); val g = noise(u * 220f, v * 220f, 220, 220, 47); cells(u, v, 30, 53, w); val big = w[2] > 0.80f; val r = 0.14f + 0.20f * ((w[2] * 37f) % 1f); val s = if (big) st(r, r * 0.72f, w[0]) else 0f; val dome = if (big) sqrt(max(0f, 1f - (w[0] / r) * (w[0] / r))) else 0f
                o[0] = 0.47f + (a - 0.5f) * 0.55f + (b - 0.5f) * 0.32f + (g - 0.5f) * 0.18f + s * (0.10f + 0.16f * ((w[2] * 91f) % 1f)); o[1] = 1f - (if (big) st(r * 1.45f, r, w[0]) * (1f - s) * 0.5f else 0f) - (1f - b) * 0.10f
                o[2] = (a - 0.5f) * 3.6f + (b - 0.5f) * 1.6f + (g - 0.5f) * 0.40f + dome * 1.5f
            }
            METAL -> {
                // cuivre martelé, un peu usé
                cells(u, v, 20, 61, w); val dent = min(1f, w[0] / 0.55f); val a = fbm(u, v, 5, 67, 4); val sc = noise(u * 12f, v * 180f, 12, 180, 71); val spot = st(0.60f, 0.74f, fbm(u, v, 11, 73, 3))
                o[0] = 0.52f + (a - 0.5f) * 0.46f + (sc - 0.5f) * 0.10f - spot * 0.16f; o[1] = 1f - spot * 0.45f; o[2] = dent * dent * 0.55f + (a - 0.5f) * 0.9f + (sc - 0.5f) * 0.08f
            }
            BONE -> {
                val a = fbm(u, v, 4, 81, 4); val b = fbm(u, v, 18, 83, 3); val f = noise(u * 8f, v * 110f, 8, 110, 87); cells(u, v, 40, 89, w); val p = st(0.22f, 0.05f, w[0]) * (if (w[2] > 0.78f) 1f else 0f)
                o[0] = 0.54f + (a - 0.5f) * 0.42f + (b - 0.5f) * 0.18f + (f - 0.5f) * 0.10f - p * 0.18f; o[1] = 1f - p * 0.55f - st(0.55f, 0.75f, a) * 0.10f; o[2] = (a - 0.5f) * 2.0f + (b - 0.5f) * 1.2f + (f - 0.5f) * 0.30f - p * 0.8f
            }
            else -> {
                // fentes : une ou deux grandes fissures par face, des cheveux qui en partent. Rouge : distance à la fente, comptée en largeurs de fente (6 au
                // plus) ; vert : à quel moment de la casse elle s'ouvre ; la pente du relief est celle des lèvres.
                val wx = (fbm(u, v, 7, 91, 4) - 0.5f) * 0.22f; val wy = (fbm(u, v, 7, 95, 4) - 0.5f) * 0.22f; cells(u + wx, v + wy, 3, 97, w); val a = w[1] - w[0]; val ca = w[2]; cells(u + wx * 1.2f, v + wy * 1.2f, 8, 101, w); val b = w[1] - w[0]; val cb = w[2]
                val n1 = fbm(u, v, 10, 107, 3); val n2 = fbm(u, v, 13, 113, 3); val wide = 0.026f + 0.052f * st(0.36f, 0.72f, n1); val hair = 0.030f + 0.030f * st(0.45f, 0.75f, n2)
                val far = st(0.04f, 0.62f, a); val m = a / wide; val h = b / hair + 3f * st(0.58f, 0.74f, n2 * 0.5f + cb * 0.5f); val d = min(m, h)
                o[0] = d / 6f; o[1] = if (m < h) 0.02f + 0.34f * st(0.25f, 0.75f, fbm(u, v, 3, 117, 2)) + 0.06f * ca else 0.34f + 0.52f * far + 0.12f * cb; o[2] = 0.75f * st(0.2f, 1.9f, d)
            }
        }
    }
    private fun layer(l: Int, n: Int): ByteBuffer {
        val h = FloatArray(n * n); val tone = FloatArray(n * n); val cav = FloatArray(n * n); val o = FloatArray(3); val w = FloatArray(3)
        for (y in 0 until n) for (x in 0 until n) { point(l, x / n.toFloat(), y / n.toFloat(), o, w); val i = y * n + x; tone[i] = o[0]; cav[i] = o[1]; h[i] = o[2] }
        val b = ByteBuffer.allocateDirect(n * n * 4).order(ByteOrder.nativeOrder()); fun p(a: Float) { b.put((a.coerceIn(0f, 1f) * 255f).toInt().toByte()) }; val k = 0.55f * n / T
        for (y in 0 until n) for (x in 0 until n) { val i = y * n + x; val dx = h[y * n + (x + 1) % n] - h[y * n + (x + n - 1) % n]; val dy = h[((y + 1) % n) * n + x] - h[((y + n - 1) % n) * n + x]; p(tone[i]); p(cav[i]); p(0.5f - dx * k); p(0.5f - dy * k) }
        b.position(0); return b
    }

    private var fine = false
    @Synchronized fun forget() { layers = null; fine = false }
    /** Une première version, plus douce et quatre fois plus vite faite : l'écran s'ouvre avec elle. */
    @Synchronized fun build() { if (layers == null) layers = all(T / 2) }
    /** Puis la version définitive, qui prend sa place dès qu'elle est prête. */
    @Synchronized fun refine() { if (layers == null || fine) return; layers = all(T); fine = true }
    private fun all(n: Int): Array<ByteBuffer> {
        val out = arrayOfNulls<ByteBuffer>(COUNT); val next = java.util.concurrent.atomic.AtomicInteger()
        val from = mapOf(WOOD to Tex.WOOD, CLOTH to Tex.CLOTH, LEATHER to Tex.PAPER, SKIN to Tex.SKIN)
        val th = List(min(4, max(2, Runtime.getRuntime().availableProcessors() - 2))) { k -> Thread({ while (true) { val l = next.getAndIncrement(); if (l >= COUNT) break; out[l] = grown(from[l]?.let { BroomTextures.layer(it, n) } ?: layer(l, n), n) } }, "mine-tex-$k").apply { priority = Thread.NORM_PRIORITY - 1; start() } }
        th.forEach { it.join() }; return Array(COUNT) { out[it]!! }
    }
    /** Agrandit une trame de moitié de taille, en douceur. */
    private fun grown(a: ByteBuffer, n: Int): ByteBuffer {
        if (n == T) return a; val s = ByteArray(n * n * 4); a.position(0); a.get(s); val d = ByteArray(T * T * 4); var o = 0
        for (y in 0 until T) { val y0 = y / 2; val y1 = (y0 + (y and 1)) % n; for (x in 0 until T) { val x0 = x / 2; val x1 = (x0 + (x and 1)) % n; for (c in 0..3) d[o++] = (((s[(y0 * n + x0) * 4 + c].toInt() and 255) + (s[(y0 * n + x1) * 4 + c].toInt() and 255) + (s[(y1 * n + x0) * 4 + c].toInt() and 255) + (s[(y1 * n + x1) * 4 + c].toInt() and 255) + 2) / 4).toByte() } }
        return ByteBuffer.allocateDirect(d.size).order(ByteOrder.nativeOrder()).apply { put(d); position(0) }
    }
}
