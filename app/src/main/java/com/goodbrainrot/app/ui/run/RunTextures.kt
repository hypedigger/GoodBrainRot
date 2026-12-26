package com.goodbrainrot.app.ui.run

import com.goodbrainrot.app.ui.broom.BroomTextures
import com.goodbrainrot.app.ui.broom.Tex
import com.goodbrainrot.app.ui.broom.lerp
import com.goodbrainrot.app.ui.broom.step01
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Les matières de la mine : une couche de trame chacune. Rouge : ton ; vert : creux ; bleu et alpha : pente du relief. */
internal object TexR { const val WOOD = 0; const val STONE = 1; const val CLOTH = 2; const val METAL = 3; const val MOSS = 4; const val CRAG = 5; const val WAVE = 6; const val SKIN = 7; const val COUNT = 8
    /** Pas des trames : une façon de prendre la lumière (voir les shaders). */
    const val GEM = 8; const val LAMP = 9; const val GOLD = 10 }

/** Calculées une fois pendant que l'écran s'ouvre ; chaque trame se raccorde à elle-même. */
internal object RunTextures {
    const val T = 512
    @Volatile var layers: Array<ByteBuffer>? = null; private set
    /** Le duvet : un cube de poils (rouge : 1 au cœur du poil ; vert : son numéro) qui se raccorde dans les trois sens. */
    @Volatile var down: ByteBuffer? = null; private set
    const val D = 64

    @Synchronized fun build() {
        if (layers != null) return; val out = arrayOfNulls<ByteBuffer>(TexR.COUNT + 1); val next = java.util.concurrent.atomic.AtomicInteger()
        val th = List(min(4, max(2, Runtime.getRuntime().availableProcessors() - 2))) { k -> Thread({ while (true) { val l = next.getAndIncrement(); if (l > TexR.COUNT) break; out[l] = if (l == TexR.COUNT) fluff() else layer(l) } }, "run-tex-$k").apply { priority = Thread.NORM_PRIORITY - 1; start() } }
        th.forEach { it.join() }; down = out[TexR.COUNT]; layers = Array(TexR.COUNT) { out[it]!! }
    }
    private fun layer(l: Int) = when (l) { TexR.WOOD -> BroomTextures.layer(Tex.WOOD, T); TexR.STONE -> BroomTextures.layer(Tex.STONE, T); TexR.CLOTH -> BroomTextures.layer(Tex.CLOTH, T); TexR.MOSS -> BroomTextures.layer(Tex.MOSS, T); TexR.SKIN -> BroomTextures.layer(Tex.SKIN, T); else -> own(l) }

    private fun hash(x: Int, y: Int, s: Int) = Haze.hash(x, y, s)
    private fun noise(x: Float, y: Float, px: Int, py: Int, s: Int): Float { val ix = floor(x).toInt(); val iy = floor(y).toInt(); val fx = x - ix; val fy = y - iy; val u = fx * fx * fx * (fx * (fx * 6f - 15f) + 10f); val v = fy * fy * fy * (fy * (fy * 6f - 15f) + 10f); val x0 = Math.floorMod(ix, px); val x1 = (x0 + 1) % px; val y0 = Math.floorMod(iy, py); val y1 = (y0 + 1) % py; return lerp(lerp(hash(x0, y0, s), hash(x1, y0, s), u), lerp(hash(x0, y1, s), hash(x1, y1, s), u), v) }
    private fun fbm(u: Float, v: Float, px: Int, py: Int, s: Int, oct: Int): Float { var a = 0f; var k = 0.5f; var w = 0f; var f = 1; for (i in 0 until oct) { a += k * noise(u * px * f, v * py * f, px * f, py * f, s + i * 7); w += k; k *= 0.5f; f *= 2 }; return a / w }
    private fun cells(x: Float, y: Float, px: Int, py: Int, s: Int, o: FloatArray) { val ix = floor(x).toInt(); val iy = floor(y).toInt(); var a = 9f; var b = 9f; var id = 0f
        for (j in -1..1) for (i in -1..1) { val cx = Math.floorMod(ix + i, px); val cy = Math.floorMod(iy + j, py); val dx = ix + i + 0.1f + 0.8f * hash(cx, cy, s) - x; val dy = iy + j + 0.1f + 0.8f * hash(cx, cy, s + 1) - y; val d = dx * dx + dy * dy; if (d < a) { b = a; a = d; id = hash(cx, cy, s + 2) } else if (d < b) b = d }
        o[0] = sqrt(a); o[1] = sqrt(b); o[2] = id }

    private fun own(l: Int): ByteBuffer {
        val n = T; val tone = FloatArray(n * n); val cav = FloatArray(n * n); val h = FloatArray(n * n); val c = FloatArray(3)
        for (y in 0 until n) for (x in 0 until n) { val u = x / n.toFloat(); val v = y / n.toFloat(); val i = y * n + x
            when (l) {
                TexR.CRAG -> { // roche fendue en écailles hautes : grands pans, arêtes vives, fissures, grain
                    val wx = fbm(u, v, 4, 4, 11, 4) - 0.5f; val wy = fbm(u, v, 4, 4, 23, 4) - 0.5f; cells(u * 6f + wx * 1.3f, v * 3f + wy * 0.9f, 6, 3, 31, c); val e1 = c[1] - c[0]; val id = c[2]; cells(u * 17f + wx * 2.2f, v * 9f + wy * 1.8f, 17, 9, 47, c); val e2 = c[1] - c[0]
                    val a = fbm(u, v, 7, 5, 53, 5) - 0.5f; val g = fbm(u, v, 60, 60, 61, 3) - 0.5f; val vein = abs(fbm(u, v, 5, 3, 71, 4) - 0.5f) * 2f; val k1 = step01(0f, 0.16f, e1); val k2 = step01(0f, 0.20f, e2)
                    tone[i] = 0.30f + 0.17f * id + 0.10f * k1 + 0.05f * k2 + a * 0.55f + g * 0.26f - step01(0.05f, 0f, vein) * 0.12f; cav[i] = (0.35f + 0.45f * k1 + 0.20f * k2) * (1f - 0.3f * step01(0.05f, 0f, vein)); h[i] = min(e1, 0.5f) * 7f + min(e2, 0.4f) * 2.6f + a * 6f + g * 1.1f - step01(0.05f, 0f, vein) * 0.8f }
                TexR.METAL -> { val a = fbm(u, v, 5, 5, 83, 5) - 0.5f; val g = fbm(u, v, 70, 24, 89, 3) - 0.5f; val r = step01(0.50f, 0.66f, fbm(u, v, 9, 9, 97, 4)); tone[i] = 0.50f + a * 0.5f + g * 0.25f - r * 0.12f; cav[i] = 1f - r * 0.55f; h[i] = a * 1.6f + g * 0.6f - r * 0.5f }
                else -> { // vaguelettes : trois houles croisées
                    val w1 = fbm(u, v, 5, 5, 101, 3); val w2 = fbm(u + 0.37f, v, 9, 7, 103, 3); val cr = 1f - abs(2f * w1 - 1f); tone[i] = cr * cr; cav[i] = w2; h[i] = (w1 + 0.55f * w2) * 22f }
            } }
        val b = ByteBuffer.allocateDirect(n * n * 4).order(ByteOrder.nativeOrder()); fun p(a: Float) { b.put((a.coerceIn(0f, 1f) * 255f).toInt().toByte()) }; val k = 0.55f
        for (y in 0 until n) for (x in 0 until n) { val i = y * n + x; val dx = h[y * n + (x + 1) % n] - h[y * n + (x + n - 1) % n]; val dy = h[((y + 1) % n) * n + x] - h[((y + n - 1) % n) * n + x]; p(tone[i]); p(cav[i]); p(0.5f - dx * k); p(0.5f - dy * k) }
        b.position(0); return b
    }
    private fun fluff(): ByteBuffer {
        val n = D; val g = 16; val b = ByteBuffer.allocateDirect(n * n * n * 2).order(ByteOrder.nativeOrder()); val k = n / g
        for (z in 0 until n) for (y in 0 until n) for (x in 0 until n) { val fx = (x + 0.5f) / k; val fy = (y + 0.5f) / k; val fz = (z + 0.5f) / k; val ix = fx.toInt(); val iy = fy.toInt(); val iz = fz.toInt(); var best = 9f; var id = 0f
            for (c in -1..1) for (d in -1..1) for (e in -1..1) { val q = (Math.floorMod(iz + c, g) * g + Math.floorMod(iy + d, g)) * g + Math.floorMod(ix + e, g); val dx = ix + e + 0.12f + 0.76f * hash(q, 1, 7) - fx; val dy = iy + d + 0.12f + 0.76f * hash(q, 2, 7) - fy; val dz = iz + c + 0.12f + 0.76f * hash(q, 3, 7) - fz; val l = dx * dx + dy * dy + dz * dz; if (l < best) { best = l; id = hash(q, 4, 7) } }
            b.put(((1f - sqrt(best) / 0.80f).coerceIn(0f, 1f) * 255f).toInt().toByte()); b.put((id * 255f).toInt().toByte()) }
        b.position(0); return b
    }
}
