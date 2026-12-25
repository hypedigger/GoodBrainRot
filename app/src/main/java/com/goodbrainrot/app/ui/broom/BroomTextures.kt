package com.goodbrainrot.app.ui.broom

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// ===========================================================================
// « Balai volant » — les matières, calculées une fois pendant que l'écran s'ouvre ; chaque trame se raccorde à elle-même.
// Rouge : clair et foncé ; vert : creux et salissures ; bleu et alpha : pente du relief (la normale, à la lumière rasante).
// ===========================================================================
internal object BroomTextures {
    const val T = 512
    @Volatile var layers: Array<ByteBuffer>? = null; private set

    private fun hash(x: Int, y: Int, s: Int): Float { var h = x * 374761393 + y * 668265263 + s * 974711; h = (h xor (h ushr 13)) * 1274126177; return ((h xor (h ushr 16)) and 0xFFFF) / 65535f }
    /** Bruit doux qui se répète tous les ([px], [py]) carreaux. */
    private fun noise(x: Float, y: Float, px: Int, py: Int, s: Int): Float {
        val ix = floor(x).toInt(); val iy = floor(y).toInt(); val fx = x - ix; val fy = y - iy; val u = fx * fx * (3 - 2 * fx); val v = fy * fy * (3 - 2 * fy); val x0 = Math.floorMod(ix, px); val x1 = (x0 + 1) % px; val y0 = Math.floorMod(iy, py); val y1 = (y0 + 1) % py
        val a = hash(x0, y0, s); val b = hash(x1, y0, s); val c = hash(x0, y1, s); val d = hash(x1, y1, s); return a + (b - a) * u + (c - a) * v + (a - b - c + d) * u * v
    }
    private fun fbm(u: Float, v: Float, px: Int, py: Int, s: Int, oct: Int): Float { var a = 0f; var k = 0.5f; var w = 0f; var f = 1; for (i in 0 until oct) { a += k * noise(u * px * f, v * py * f, px * f, py * f, s + i * 7); w += k; k *= 0.5f; f *= 2 }; return a / w }
    /** Cellules : distance au point le plus proche et au suivant, et numéro de la cellule. */
    private fun cells(u: Float, v: Float, p: Int, s: Int, o: FloatArray) {
        val x = u * p; val y = v * p; val ix = floor(x).toInt(); val iy = floor(y).toInt(); var a = 9f; var b = 9f; var id = 0f
        for (j in -1..1) for (i in -1..1) { val cx = Math.floorMod(ix + i, p); val cy = Math.floorMod(iy + j, p); val dx = ix + i + 0.15f + 0.7f * hash(cx, cy, s) - x; val dy = iy + j + 0.15f + 0.7f * hash(cx, cy, s + 1) - y; val d = dx * dx + dy * dy; if (d < a) { b = a; a = d; id = hash(cx, cy, s + 2) } else if (d < b) b = d }
        o[0] = sqrt(a); o[1] = sqrt(b); o[2] = id
    }

    @Synchronized fun forget() { layers = null }
    @Synchronized fun build() {
        if (layers != null) return; val out = arrayOfNulls<ByteBuffer>(Tex.COUNT); val next = java.util.concurrent.atomic.AtomicInteger()
        val th = List(min(4, max(2, Runtime.getRuntime().availableProcessors() - 2))) { k -> Thread({ while (true) { val l = next.getAndIncrement(); if (l >= Tex.COUNT) break; out[l] = layer(l) } }, "broom-tex-$k").apply { priority = Thread.NORM_PRIORITY - 1; start() } }
        th.forEach { it.join() }; layers = Array(Tex.COUNT) { out[it]!! }
    }

    /** [o] reçoit ton, creux et hauteur du point. */
    private fun point(l: Int, u: Float, v: Float, o: FloatArray, w: FloatArray) {
        when (l) {
            Tex.WOOD -> {
                val bend = fbm(u, v, 2, 3, 11, 3) - 0.5f; val r = v * 8f + bend * 1.9f + 0.12f * (noise(u * 6f, v * 24f, 6, 24, 14) - 0.5f); val f = r - floor(r); val stop = ((1f - f) / 0.16f).coerceIn(0f, 1f); val ring = f * f * stop * stop * (3f - 2f * stop)
                val fine = noise(u * 3f, v * 96f, 3, 96, 16); val fiber = noise(u * 5f, v * 200f, 5, 200, 20); val cloud = fbm(u, v, 3, 2, 24, 3); val cy = v * 110f; val row = floor(cy).toInt(); val cx = u * 5f + hash(row % 110, 5, 7) * 5f; val h = hash(Math.floorMod(floor(cx).toInt(), 5), row % 110, 34); var pore = 0f
                if (h > 0.5f) { val dx = (cx - floor(cx) - 0.5f) / 0.42f; val dy = (cy - floor(cy) - 0.5f) / 0.34f; pore = max(0f, 1f - dx * dx - dy * dy) * 0.9f }
                o[0] = 0.60f - ring * 0.34f + (fine - 0.5f) * 0.20f + (fiber - 0.5f) * 0.06f + (cloud - 0.5f) * 0.34f - pore * 0.12f; o[1] = 1f - pore * 0.6f - ring * 0.25f; o[2] = (fine - 0.5f) * 0.55f + (fiber - 0.5f) * 0.3f - pore * 0.7f - ring * 0.35f + (cloud - 0.5f) * 1.5f
            }
            Tex.STONE -> {
                val a = fbm(u, v, 4, 4, 41, 5); val b = fbm(u, v, 12, 12, 47, 4); val g = noise(u * 180f, v * 180f, 180, 180, 53); cells(u, v, 20, 57, w); val pit = step01(0.26f, 0.08f, w[0]) * (if (w[2] > 0.62f) 1f else 0f); val vein = abs(fbm(u, v, 5, 5, 61, 4) - 0.5f) * 2f
                o[0] = 0.5f + (a - 0.5f) * 0.75f + (b - 0.5f) * 0.35f + (g - 0.5f) * 0.16f - pit * 0.18f - step01(0.05f, 0f, vein) * 0.10f; o[1] = 1f - pit * 0.6f - step01(0.05f, 0f, vein) * 0.3f; o[2] = (a - 0.5f) * 4.5f + (b - 0.5f) * 2.2f + (g - 0.5f) * 0.32f - pit * 1.0f - step01(0.05f, 0f, vein) * 0.5f
            }
            Tex.CLOTH -> {
                // toile : fils passés dessus dessous, un peu irréguliers
                val n = 88; val wob = (noise(u * 9f, v * 9f, 9, 9, 71) - 0.5f) * 0.5f; val x = u * n + wob; val y = v * n + wob * 0.7f; val i = floor(x).toInt(); val j = floor(y).toInt(); val fx = x - i - 0.5f; val fy = y - j - 0.5f; val over = (i + j) and 1 == 0
                val th = if (over) (1f - 3.4f * fx * fx) * (1f - 1.2f * fy * fy) else (1f - 3.4f * fy * fy) * (1f - 1.2f * fx * fx); val yarn = if (over) hash(Math.floorMod(i, n), 3, 73) else hash(Math.floorMod(j, n), 5, 79); val c = fbm(u, v, 3, 3, 83, 4); val fuzz = noise(u * 230f, v * 230f, 230, 230, 89)
                o[0] = 0.40f + 0.18f * th + (yarn - 0.5f) * 0.14f + (c - 0.5f) * 0.42f + (fuzz - 0.5f) * 0.14f; o[1] = 0.5f + 0.5f * th; o[2] = th * 0.62f + (c - 0.5f) * 3.4f + (fuzz - 0.5f) * 0.35f
            }
            Tex.PAPER -> {
                // cuir et vieux papier : fines cellules, coins usés
                cells(u, v, 46, 97, w); val e = (w[1] - w[0]).coerceIn(0f, 1f); val a = fbm(u, v, 3, 3, 101, 5); val g = noise(u * 160f, v * 160f, 160, 160, 103); val scuff = step01(0.60f, 0.78f, fbm(u, v, 9, 9, 107, 3))
                o[0] = 0.46f + (a - 0.5f) * 0.62f + e * 0.12f + (g - 0.5f) * 0.10f + scuff * 0.16f; o[1] = 0.55f + 0.45f * step01(0f, 0.25f, e); o[2] = step01(0f, 0.35f, e) * 0.55f + (a - 0.5f) * 2.6f + (g - 0.5f) * 0.2f
            }
            Tex.PLASTER -> {
                val a = fbm(u, v, 4, 4, 111, 5); val g = fbm(u, v, 48, 48, 113, 3); val s = noise(u * 210f, v * 210f, 210, 210, 117)
                o[0] = 0.5f + (a - 0.5f) * 0.42f + (g - 0.5f) * 0.22f + (s - 0.5f) * 0.10f; o[1] = 0.75f + 0.25f * g; o[2] = (a - 0.5f) * 2.4f + (g - 0.5f) * 1.1f + (s - 0.5f) * 0.25f
            }
            Tex.SKIN -> { val a = fbm(u, v, 5, 5, 171, 3); val g = fbm(u, v, 110, 110, 173, 2); o[0] = 0.5f + (a - 0.5f) * 0.16f + (g - 0.5f) * 0.10f; o[1] = 1f; o[2] = (a - 0.5f) * 0.4f + (g - 0.5f) * 0.42f }
            Tex.BARK -> {
                // écorce : longues plaques fendues, dans le sens de v
                val wx = (fbm(u, v, 3, 5, 121, 3) - 0.5f) * 0.22f; val r = abs(noise((u + wx) * 9f, v * 3f, 9, 3, 127) - 0.5f) * 2f; val r2 = abs(noise((u + wx) * 19f, v * 7f, 19, 7, 131) - 0.5f) * 2f; val f = fbm(u, v, 40, 12, 137, 3); val c = fbm(u, v, 3, 3, 139, 4); val deep = min(step01(0f, 0.34f, r), 0.35f + 0.65f * step01(0f, 0.3f, r2))
                o[0] = 0.24f + 0.36f * deep + (f - 0.5f) * 0.36f + (c - 0.5f) * 0.30f; o[1] = 0.25f + 0.75f * deep; o[2] = deep * 3.6f + (f - 0.5f) * 1.7f
            }
            Tex.MOSS -> {
                val a = fbm(u, v, 5, 5, 141, 4); cells(u, v, 34, 149, w); val t = 1f - w[0].coerceIn(0f, 1f); val g = fbm(u, v, 90, 90, 151, 2)
                o[0] = 0.22f + 0.42f * t + (a - 0.5f) * 0.55f + (g - 0.5f) * 0.36f; o[1] = 0.35f + 0.65f * t; o[2] = t * 1.5f + (a - 0.5f) * 3.6f + (g - 0.5f) * 1.2f
            }
            else -> {
                // pierres taillées : quatre rangs en quinconce, joints creux, chaque pierre a son ton
                val y = v * 4f; val j = floor(y).toInt(); val x = u * 2f + (if (j and 1 == 0) 0f else 0.5f) + (hash(j, 1, 157) - 0.5f) * 0.2f; val i = floor(x).toInt(); val fx = x - i; val fy = y - j; val id = hash(Math.floorMod(i, 2), Math.floorMod(j, 4), 163); val wa = (fbm(u, v, 8, 8, 167, 3) - 0.5f) * 0.07f
                val e = min(min(fx, 1f - fx) * 2f, min(fy, 1f - fy)) + wa; val s = step01(0.012f, 0.075f, e); val a = fbm(u, v, 6, 6, 173, 5); val g = noise(u * 150f, v * 150f, 150, 150, 179); cells(u, v, 24, 181, w); val pit = step01(0.24f, 0.05f, w[0]) * (if (w[2] > 0.7f) 1f else 0f)
                o[0] = lerp(0.24f, 0.44f + id * 0.22f + (a - 0.5f) * 0.52f + (g - 0.5f) * 0.12f, s) - pit * 0.10f; o[1] = 0.2f + 0.8f * s; o[2] = s * 2.6f + (a - 0.5f) * 3.2f * s + (g - 0.5f) * 0.28f - pit * 0.7f
            }
        }
    }
    /** Une trame, de [n] points de côté. */
    internal fun layer(l: Int, n: Int = T): ByteBuffer {
        val h = FloatArray(n * n); val tone = FloatArray(n * n); val cav = FloatArray(n * n); val o = FloatArray(3); val w = FloatArray(3)
        // (l'écorce se fend dans le sens de u, comme le fil du bois)
        for (y in 0 until n) for (x in 0 until n) { if (l == Tex.BARK) point(l, y / n.toFloat(), x / n.toFloat(), o, w) else point(l, x / n.toFloat(), y / n.toFloat(), o, w); val i = y * n + x; tone[i] = o[0]; cav[i] = o[1]; h[i] = o[2] }
        val b = ByteBuffer.allocateDirect(n * n * 4).order(ByteOrder.nativeOrder()); fun p(a: Float) { b.put((a.coerceIn(0f, 1f) * 255f).toInt().toByte()) }; val k = 0.55f * n / T
        for (y in 0 until n) for (x in 0 until n) { val i = y * n + x; val dx = h[y * n + (x + 1) % n] - h[y * n + (x + n - 1) % n]; val dy = h[((y + 1) % n) * n + x] - h[((y + n - 1) % n) * n + x]; p(tone[i]); p(cav[i]); p(0.5f - dx * k); p(0.5f - dy * k) }
        b.position(0); return b
    }
}
