package com.goodbrainrot.app.ui.marble

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

// ===========================================================================
// « La machine à billes » — les matières, calculées une fois au lancement : hêtre, chêne, noyer, enduit. Chaque texture se
// raccorde à elle-même. Rouge et vert : clair et foncé du bois ; bleu : ses pores ; alpha : son relief (et le brossé du métal).
// ===========================================================================
internal object MarbleTextures {
    const val T = 512; const val LAYERS = 4
    @Volatile var layers: Array<ByteBuffer>? = null; private set

    private fun hash(x: Int, y: Int, s: Int): Float { var h = x * 374761393 + y * 668265263 + s * 974711; h = (h xor (h ushr 13)) * 1274126177; return ((h xor (h ushr 16)) and 0xFFFF) / 65535f }
    /** Bruit doux qui se répète tous les ([px], [py]) carreaux. */
    private fun noise(x: Float, y: Float, px: Int, py: Int, s: Int): Float {
        val ix = floor(x).toInt(); val iy = floor(y).toInt(); val fx = x - ix; val fy = y - iy; val u = fx * fx * (3 - 2 * fx); val v = fy * fy * (3 - 2 * fy); val x0 = Math.floorMod(ix, px); val x1 = (x0 + 1) % px; val y0 = Math.floorMod(iy, py); val y1 = (y0 + 1) % py
        val a = hash(x0, y0, s); val b = hash(x1, y0, s); val c = hash(x0, y1, s); val d = hash(x1, y1, s); return a + (b - a) * u + (c - a) * v + (a - b - c + d) * u * v
    }
    private fun fbm(x: Float, y: Float, px: Int, py: Int, s: Int, oct: Int): Float { var a = 0f; var k = 0.5f; var f = 1; for (i in 0 until oct) { a += k * noise(x * f, y * f, px * f, py * f, s + i * 7); k *= 0.5f; f *= 2 }; return a / (1f - 2f * k * 0.5f) }

    @Synchronized fun forget() { layers = null }
    @Synchronized fun build() {
        if (layers != null) return; val out = arrayOfNulls<ByteBuffer>(LAYERS)
        val th = List(LAYERS) { l -> Thread({ out[l] = if (l == 3) plaster() else wood(l) }, "marble-wood-$l").apply { priority = Thread.NORM_PRIORITY - 1; start() } }; th.forEach { it.join() }; layers = Array(LAYERS) { out[it]!! }
    }
    /** Fil du bois le long de u. [k] : 0 hêtre (fin, petites mailles), 1 chêne (veines et pores longs), 2 noyer (flammé). */
    private fun wood(k: Int): ByteBuffer {
        val b = ByteBuffer.allocateDirect(T * T * 4).order(ByteOrder.nativeOrder()); val rings = floatArrayOf(7f, 9f, 6f)[k]; val warp = floatArrayOf(0.9f, 1.7f, 2.3f)[k]; val s = 11 + k * 31
        for (y in 0 until T) { val v = y / T.toFloat(); for (x in 0 until T) {
            val u = x / T.toFloat(); val bend = fbm(u * 2f, v * 3f, 2, 3, s, 3) - 0.5f; val r = v * rings + bend * warp + 0.12f * (noise(u * 6f, v * 24f, 6, 24, s + 3) - 0.5f); val f = r - floor(r)
            // un cerne : clair au printemps, il fonce puis s'arrête presque net
            val stop = ((1f - f) / 0.16f).coerceIn(0f, 1f); val ring = (f * f * 0.75f + 0.25f * exp(-((1f - f) * 9f))) * stop * stop * (3f - 2f * stop); val fine = noise(u * 3f, v * 96f, 3, 96, s + 5); val fiber = noise(u * 5f, v * 210f, 5, 210, s + 9); val cloud = fbm(u * 3f, v * 2f, 3, 2, s + 13, 3)
            var pore = 0f
            when (k) {
                0 -> { val cx = u * 11f; val cy = v * 74f; val h = hash(Math.floorMod(floor(cx).toInt(), 11), Math.floorMod(floor(cy).toInt(), 74), s + 17); if (h > 0.62f) { val dx = (cx - floor(cx) - 0.5f) / 0.46f; val dy = (cy - floor(cy) - 0.5f) / 0.22f; pore = max(0f, 1f - dx * dx - dy * dy) * (h - 0.4f) * 0.9f } }
                1 -> { val cy = v * 120f; val row = floor(cy).toInt(); val cx = u * 4f + hash(row % 120, 3, s) * 4f; val h = hash(Math.floorMod(floor(cx).toInt(), 4), row % 120, s + 19); if (h > 0.45f) { val dx = (cx - floor(cx) - 0.5f) / (0.24f + 0.25f * h); val dy = (cy - floor(cy) - 0.5f) / 0.36f; pore = max(0f, 1f - dx * dx - dy * dy) * (0.35f + 0.65f * ring) } }
                else -> { val cy = v * 110f; val row = floor(cy).toInt(); val cx = u * 5f + hash(row % 110, 5, s) * 5f; val h = hash(Math.floorMod(floor(cx).toInt(), 5), row % 110, s + 23); if (h > 0.62f) { val dx = (cx - floor(cx) - 0.5f) / 0.42f; val dy = (cy - floor(cy) - 0.5f) / 0.28f; pore = max(0f, 1f - dx * dx - dy * dy) * 0.75f } }
            }
            val tone = floatArrayOf(0.60f, 0.62f, 0.56f)[k] - ring * floatArrayOf(0.17f, 0.30f, 0.38f)[k] + (fine - 0.5f) * floatArrayOf(0.13f, 0.17f, 0.17f)[k] + (fiber - 0.5f) * 0.05f + (cloud - 0.5f) * floatArrayOf(0.12f, 0.20f, 0.34f)[k]
            val rel = 0.55f - pore * 0.30f + (fine - 0.5f) * 0.30f + (fiber - 0.5f) * 0.14f - ring * 0.1f
            put(b, tone, ring, pore, rel)
        } }
        b.position(0); return b
    }
    private fun plaster(): ByteBuffer {
        val b = ByteBuffer.allocateDirect(T * T * 4).order(ByteOrder.nativeOrder())
        for (y in 0 until T) for (x in 0 until T) { val u = x / T.toFloat(); val v = y / T.toFloat(); val a = fbm(u * 5f, v * 5f, 5, 5, 71, 5); val g = fbm(u * 60f, v * 60f, 60, 60, 91, 3); val st = abs(noise(u * 14f + a * 3f, v * 14f, 14, 14, 77) - 0.5f) * 2f; put(b, 0.5f + (a - 0.5f) * 0.35f + (g - 0.5f) * 0.25f, a, min(1f, st), 0.5f + (g - 0.5f) * 0.9f + (a - 0.5f) * 0.5f) }
        b.position(0); return b
    }
    private fun put(b: ByteBuffer, r: Float, g: Float, bl: Float, a: Float) { for (c in floatArrayOf(r, g, bl, a)) b.put((c.coerceIn(0f, 1f) * 255f).toInt().toByte()) }
}
