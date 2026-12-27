package com.goodbrainrot.app.ui.boa

import com.goodbrainrot.app.ui.broom.BroomTextures
import com.goodbrainrot.app.ui.broom.Tex
import com.goodbrainrot.app.ui.broom.step01
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// ===========================================================================
// « Boa glouton » — les matières, calculées pendant que l'écran s'ouvre ; chaque trame se raccorde à elle-même.
// Rouge : clair et foncé ; vert : creux ; bleu et alpha : pente du relief.
// ===========================================================================
internal object BoaTex { const val SAND = 0; const val ROCK = 1; const val MOSS = 2; const val WOOD = 3; const val BARK = 4; const val PLASTER = 5; const val LEAF = 6; const val FRUIT = 7; const val COUNT = 8 }

internal object BoaTextures {
    const val T = 512
    @Volatile var layers: Array<ByteBuffer>? = null; private set

    private fun hash(x: Int, y: Int, s: Int): Float { var h = x * 374761393 + y * 668265263 + s * 974711; h = (h xor (h ushr 13)) * 1274126177; return ((h xor (h ushr 16)) and 0xFFFF) / 65535f }
    private fun noise(x: Float, y: Float, px: Int, py: Int, s: Int): Float {
        val ix = floor(x).toInt(); val iy = floor(y).toInt(); val fx = x - ix; val fy = y - iy; val u = fx * fx * (3 - 2 * fx); val v = fy * fy * (3 - 2 * fy); val x0 = Math.floorMod(ix, px); val x1 = (x0 + 1) % px; val y0 = Math.floorMod(iy, py); val y1 = (y0 + 1) % py
        val a = hash(x0, y0, s); val b = hash(x1, y0, s); val c = hash(x0, y1, s); val d = hash(x1, y1, s); return a + (b - a) * u + (c - a) * v + (a - b - c + d) * u * v
    }
    private fun fbm(u: Float, v: Float, px: Int, py: Int, s: Int, oct: Int): Float { var a = 0f; var k = 0.5f; var w = 0f; var f = 1; for (i in 0 until oct) { a += k * noise(u * px * f, v * py * f, px * f, py * f, s + i * 7); w += k; k *= 0.5f; f *= 2 }; return a / w }
    private fun cells(u: Float, v: Float, p: Int, s: Int, o: FloatArray) {
        val x = u * p; val y = v * p; val ix = floor(x).toInt(); val iy = floor(y).toInt(); var a = 9f; var b = 9f; var id = 0f
        for (j in -1..1) for (i in -1..1) { val cx = Math.floorMod(ix + i, p); val cy = Math.floorMod(iy + j, p); val dx = ix + i + 0.03f + 0.94f * hash(cx, cy, s) - x; val dy = iy + j + 0.03f + 0.94f * hash(cx, cy, s + 1) - y; val d = dx * dx + dy * dy; if (d < a) { b = a; a = d; id = hash(cx, cy, s + 2) } else if (d < b) b = d }
        o[0] = sqrt(a); o[1] = sqrt(b); o[2] = id
    }

    @Synchronized fun forget() { layers = null }
    @Synchronized fun build() {
        if (layers != null) return; val out = arrayOfNulls<ByteBuffer>(BoaTex.COUNT); val next = java.util.concurrent.atomic.AtomicInteger()
        val th = List(min(4, max(2, Runtime.getRuntime().availableProcessors() - 2))) { k -> Thread({ while (true) { val l = next.getAndIncrement(); if (l >= BoaTex.COUNT) break; out[l] = layer(l) } }, "boa-tex-$k").apply { priority = Thread.NORM_PRIORITY - 1; start() } }
        th.forEach { it.join() }; layers = Array(BoaTex.COUNT) { out[it]!! }
    }

    /** [o] reçoit ton, creux et hauteur. */
    private fun point(l: Int, u: Float, v: Float, o: FloatArray, w: FloatArray) {
        when (l) {
            // gros sable : des grains distincts, quelques petits cailloux clairs ou sombres, des creux doux
            BoaTex.SAND -> {
                val a = fbm(u, v, 4, 4, 11, 4); val m = fbm(u, v, 22, 22, 13, 3); cells(u, v, 128, 17, w); val g = 1f - (w[0] * 1.5f).coerceIn(0f, 1f); val id = w[2]; val f = noise(u * 256f, v * 256f, 256, 256, 23); cells(u, v, 40, 29, w); val peb = step01(0.30f, 0.16f, w[0]) * (if (w[2] > 0.80f) 1f else 0f); val pt = w[2]
                o[0] = 0.50f + (id - 0.5f) * 0.34f + (g - 0.4f) * 0.20f + (a - 0.5f) * 0.30f + (m - 0.5f) * 0.26f + (f - 0.5f) * 0.16f + peb * (if (pt > 0.9f) 0.22f else -0.24f); o[1] = 0.55f + 0.45f * g + peb * 0.2f; o[2] = g * 0.75f + (f - 0.5f) * 0.3f + (m - 0.5f) * 2.2f + (a - 0.5f) * 2.6f + peb * 1.1f
            }
            // roche fendue : grands plans, veines, éclats
            BoaTex.ROCK -> {
                val wx = fbm(u, v, 5, 5, 31, 3) - 0.5f; cells(u + wx * 0.09f, v + wx * 0.07f, 9, 37, w); val e = (w[1] - w[0]).coerceIn(0f, 1f); val id = w[2]; val crack = step01(0.07f, 0f, e); val st = noise(u * 7f + wx * 5f, v * 44f + wx * 9f, 7, 44, 41); val a = fbm(u, v, 7, 7, 43, 5); val g = noise(u * 170f, v * 170f, 170, 170, 47); val vein = step01(0.035f, 0.0f, abs(fbm(u, v, 4, 6, 53, 4) - 0.5f))
                o[0] = 0.40f + (id - 0.5f) * 0.10f + (a - 0.5f) * 0.70f + (st - 0.5f) * 0.26f + (g - 0.5f) * 0.20f - crack * 0.06f + vein * 0.20f; o[1] = 1f - crack * 0.2f; o[2] = (id - 0.5f) * 2.2f + (a - 0.5f) * 4.5f + (st - 0.5f) * 2.0f + (g - 0.5f) * 0.6f - crack * 0.3f
            }
            // mousse : coussins serrés, brins, terre brune entre deux
            BoaTex.MOSS -> {
                val a = fbm(u, v, 5, 5, 61, 4); cells(u, v, 22, 67, w); val t = 1f - w[0].coerceIn(0f, 1f); cells(u, v, 84, 71, w); val q = 1f - w[0].coerceIn(0f, 1f); val g = noise(u * 230f, v * 230f, 230, 230, 73)
                o[0] = 0.12f + 0.24f * t + 0.30f * q + (a - 0.5f) * 0.6f + (g - 0.5f) * 0.30f; o[1] = 0.25f + 0.40f * t + 0.35f * q; o[2] = t * 2.0f + q * 1.3f + (a - 0.5f) * 3.4f + (g - 0.5f) * 0.8f
            }
            // feuille : fines nervures de travers
            BoaTex.LEAF -> { val a = fbm(u, v, 6, 6, 81, 4); val n = abs(noise(u * 40f + a * 6f, v * 12f, 40, 12, 83) - 0.5f) * 2f; val b = noise(u * 120f, v * 120f, 120, 120, 87); o[0] = 0.5f + (a - 0.5f) * 0.7f + (b - 0.5f) * 0.14f - step01(0.2f, 0f, n) * 0.14f; o[1] = 1f; o[2] = (a - 0.5f) * 1.6f - step01(0.25f, 0f, n) * 0.6f }
            // kaki : peau mate, fines gerçures sombres vers le haut, pruine
            else -> { val a = fbm(u, v, 5, 5, 91, 4); val c = abs(fbm(u, v, 24, 9, 93, 4) - 0.5f); val b = noise(u * 150f, v * 150f, 150, 150, 97); val k = step01(0.030f, 0f, c) * step01(0.52f, 0.68f, a); o[0] = 0.5f + (a - 0.5f) * 0.42f + (b - 0.5f) * 0.10f - k * 0.30f; o[1] = 1f - k * 0.3f; o[2] = (a - 0.5f) * 1.0f + (b - 0.5f) * 0.22f - k * 0.4f }
        }
    }
    private fun layer(l: Int, n: Int = T): ByteBuffer {
        when (l) { BoaTex.WOOD -> return BroomTextures.layer(Tex.WOOD); BoaTex.BARK -> return BroomTextures.layer(Tex.BARK); BoaTex.PLASTER -> return BroomTextures.layer(Tex.PLASTER) }
        val h = FloatArray(n * n); val tone = FloatArray(n * n); val cav = FloatArray(n * n); val o = FloatArray(3); val w = FloatArray(3)
        for (y in 0 until n) for (x in 0 until n) { point(l, x / n.toFloat(), y / n.toFloat(), o, w); val i = y * n + x; tone[i] = o[0]; cav[i] = o[1]; h[i] = o[2] }
        val b = ByteBuffer.allocateDirect(n * n * 4).order(ByteOrder.nativeOrder()); fun p(a: Float) { b.put((a.coerceIn(0f, 1f) * 255f).toInt().toByte()) }; val k = 0.42f
        for (y in 0 until n) for (x in 0 until n) { val i = y * n + x; val dx = h[y * n + (x + 1) % n] - h[y * n + (x + n - 1) % n]; val dy = h[((y + 1) % n) * n + x] - h[((y + n - 1) % n) * n + x]; p(tone[i]); p(cav[i]); p(0.5f - dx * k); p(0.5f - dy * k) }
        b.position(0); return b
    }
}
