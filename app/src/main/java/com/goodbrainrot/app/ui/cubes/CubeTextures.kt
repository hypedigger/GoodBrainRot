package com.goodbrainrot.app.ui.cubes

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// « Cubidou » — les matières des cubes, calculées une fois pour toutes, hors du fil de rendu. Pas de pixels ni d'images :
// chaque matière est un petit relief modelé (planches, galets, briques, herbe qui déborde) dont on tire les reflets.
//
// Deux paquets de couches : couleur + creux (A), et pente du relief (RG) + brillance (B) + vernis (A).
// ===========================================================================
internal object CubeTextures {
    const val T = 256
    const val PLAIN = 0; const val GRASS = 1; const val GRASS_SIDE = 2; const val EARTH = 3; const val STONE = 4; const val WOOD = 5
    const val BRICK = 6; const val SAND = 7; const val SNOW = 8; const val SNOW_SIDE = 9; const val ROCK = 10; const val TILES = 11
    const val LAYERS = 12

    class Layer { val color: ByteBuffer = ByteBuffer.allocateDirect(T * T * 4).order(ByteOrder.nativeOrder()); val bump: ByteBuffer = ByteBuffer.allocateDirect(T * T * 4).order(ByteOrder.nativeOrder()) }
    val layers = arrayOfNulls<Layer>(LAYERS)
    @Volatile var ready = false; private set
    @Synchronized fun forget() { ready = false; layers.fill(null) }
    @Synchronized fun build() {
        if (ready) return
        val pool = java.util.concurrent.Executors.newFixedThreadPool(3)
        (0 until LAYERS).map { k -> pool.submit { layers[k] = make(k) } }.forEach { it.get() }
        pool.shutdown(); ready = true
    }

    // ------------------------------------------------------------------ outils
    private fun hash(x: Int, y: Int, s: Int): Float { var h = x * 374761393 + y * 668265263 + s * 1442695041; h = (h xor (h ushr 13)) * 1274126177; return ((h xor (h ushr 16)) and 0xFFFF) / 65535f }
    /** Nappe douce, raccordable tous les 1 ; [px] x [py] bosses. */
    private fun cloud(u: Float, v: Float, px: Int, py: Int, seed: Int): Float {
        val x = u * px; val y = v * py; val fx = floor(x); val fy = floor(y); val a = x - fx; val b = y - fy; val sx = a * a * (3f - 2f * a); val sy = b * b * (3f - 2f * b)
        val x0 = Math.floorMod(fx.toInt(), px); val x1 = (x0 + 1) % px; val y0 = Math.floorMod(fy.toInt(), py); val y1 = (y0 + 1) % py
        val p = hash(x0, y0, seed); val q = hash(x1, y0, seed); val r = hash(x0, y1, seed); val s = hash(x1, y1, seed)
        return p + (q - p) * sx + (r - p) * sy + (p - q - r + s) * sx * sy
    }
    private fun sm(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3f - 2f * t) }
    /** Galets : distance au bord de la pierre la plus proche, et son numéro. */
    private fun cells(u: Float, v: Float, n: Int, seed: Int, out: FloatArray) {
        val x = u * n; val y = v * n; val cx = floor(x).toInt(); val cy = floor(y).toInt(); var d1 = 9f; var d2 = 9f; var id = 0f
        for (j in -1..1) for (i in -1..1) {
            val a = cx + i; val b = cy + j; val ma = Math.floorMod(a, n); val mb = Math.floorMod(b, n)
            val dx = a + 0.22f + 0.56f * hash(ma, mb, seed) - x; val dy = b + 0.22f + 0.56f * hash(ma, mb, seed + 1) - y; val d = sqrt(dx * dx + dy * dy)
            if (d < d1) { d2 = d1; d1 = d; id = hash(ma, mb, seed + 2) } else if (d < d2) d2 = d
        }
        out[0] = d2 - d1; out[1] = id; out[2] = d1
    }

    /** Un point de matière : relief (0..1), couleur, brillance, vernis. */
    private class Pt { var h = 0f; var r = 0f; var g = 0f; var b = 0f; var gloss = 0.5f; var coat = 0.4f; val t = FloatArray(3)
        fun c(hex: Int, k: Float = 1f) { r = ((hex shr 16) and 255) / 255f * k; g = ((hex shr 8) and 255) / 255f * k; b = (hex and 255) / 255f * k }
        fun mix(hex: Int, k: Float) { if (k <= 0f) return; val q = min(1f, k); r += (((hex shr 16) and 255) / 255f - r) * q; g += (((hex shr 8) and 255) / 255f - g) * q; b += ((hex and 255) / 255f - b) * q }
        fun mul(k: Float) { r *= k; g *= k; b *= k }
    }

    private fun earth(p: Pt, u: Float, v: Float, dark: Boolean) {
        val n = cloud(u, v, 3, 3, 31) * 0.6f + cloud(u, v, 7, 7, 32) * 0.4f; p.c(if (dark) 0xB67A52 else 0xC08552); p.mix(if (dark) 0x99603F else 0xA56C40, sm(0.35f, 0.7f, n)); p.h = n * 0.35f; p.gloss = 0.36f; p.coat = 0.22f
        cells(u, v, 4, 33, p.t); if (p.t[1] > 0.62f) { val s = sm(0.34f, 0.18f, p.t[2]); p.mix(if (p.t[1] > 0.8f) 0xE3B183 else 0x8A5638, s * 0.85f); p.h += s * 0.42f }
    }
    /** Une couverture (herbe, neige) qui déborde sur le côté en grosses gouttes rondes ; vrai si le point est dedans. */
    private fun drip(p: Pt, u: Float, v: Float, top: Int, low: Int, seed: Int): Boolean {
        val n = 4; val x = u * n; val i = floor(x).toInt(); val f = x - i - 0.5f; val len = 0.20f + 0.15f * hash(Math.floorMod(i, n), 3, seed); val edge = len + 0.10f * sqrt(max(0f, 1f - 4f * f * f)) - 0.05f
        val d = edge - (1f - v)                                    // (dedans : positif)
        if (d <= 0f) { p.mul(1f - 0.42f * sm(-0.09f, 0f, d)); return false }
        val bulge = sm(0f, 0.09f, d); p.c(top); p.mix(low, 0.75f * sm(0.13f, 0f, d)); p.h = 0.5f + 0.5f * bulge; p.gloss = 0.5f; p.coat = 0.35f
        return true
    }

    private fun at(k: Int, u: Float, v: Float, p: Pt) {
        when (k) {
            PLAIN -> { // plastique laqué : un coussin, avec un sillon rond à peine marqué
                val x = 2f * u - 1f; val y = 2f * v - 1f; val m = (abs(x).let { it * it * it * it } + abs(y).let { it * it * it * it }).let { sqrt(sqrt(it)) }
                p.c(0xFFFFFF); p.h = 0.6f - 0.16f * m * m * m - 0.10f * sm(0.055f, 0f, abs(m - 0.70f)); p.mul(1f - 0.07f * sm(0.05f, 0f, abs(m - 0.70f))); p.gloss = 0.86f; p.coat = 0.85f
            }
            GRASS -> {
                val n = cloud(u, v, 4, 4, 11) * 0.5f + cloud(u, v, 9, 9, 12) * 0.3f + cloud(u, v, 21, 21, 13) * 0.2f; p.c(0x9CD468); p.mix(0x7FBE50, sm(0.3f, 0.7f, n)); p.h = n * 0.55f + 0.18f * cloud(u, v, 30, 30, 14); p.gloss = 0.42f; p.coat = 0.22f
            }
            GRASS_SIDE -> { earth(p, u, v, false); val n = cloud(u, v, 9, 9, 12); if (drip(p, u, v, 0x98D062, 0x66A844, 7)) { p.mul(0.96f + 0.08f * n); p.h += 0.05f * n } }
            EARTH -> earth(p, u, v, false)
            ROCK -> { cells(u, v, 2, 71, p.t); val n = cloud(u, v, 5, 5, 72); val s = sm(0f, 0.26f, p.t[0]); p.c(0xC98C60); p.mix(0xAD7049, p.t[1] * 0.7f + 0.3f * n); p.mul(0.72f + 0.28f * s); p.h = 0.85f * s + 0.12f * n; p.gloss = 0.40f; p.coat = 0.25f }
            STONE -> { cells(u, v, 3, 41, p.t); val s = sm(0.03f, 0.24f, p.t[0]); val n = cloud(u, v, 8, 8, 42); val id = p.t[1]; p.c(if (id < 0.34f) 0xC9CEDA else if (id < 0.67f) 0xB4BCCD else 0xD8D6D2); p.mul(0.95f + 0.1f * n); p.mix(0x7E8599, 1f - sm(0.0f, 0.10f, p.t[0])); p.h = s * 0.9f + 0.06f * n; p.gloss = 0.60f; p.coat = 0.42f }
            WOOD -> {
                val y = v * 3f; val i = floor(y).toInt(); val f = y - i; val e = min(f, 1f - f); val s = sm(0.0f, 0.13f, e)
                val warp = 0.12f * sin(6.283f * (u + 0.3f * i)) + 0.5f * cloud(u, v, 3, 9, 51); val grain = 0.5f + 0.5f * sin((f * 3.2f + warp * 1.7f + i * 2.1f) * 6.283f)
                p.c(if (i % 3 == 0) 0xD99A5B else if (i % 3 == 1) 0xCC8A4C else 0xE0A566); p.mix(0xB06F39, 0.34f * sm(0.45f, 1f, grain)); p.mix(0x8A5229, 1f - sm(0.0f, 0.07f, e)); p.h = 0.75f * s - 0.07f * grain; p.gloss = 0.62f; p.coat = 0.45f
                for (a in 0..1) { val dx = u - (if (a == 0) 0.11f else 0.89f); val dy = (f - 0.5f) / 3f; val d = sqrt(dx * dx + dy * dy); if (d < 0.034f) { val q = sm(0.034f, 0.018f, d); p.mix(0x7D4A26, q); p.h += 0.22f * q } }
            }
            BRICK -> {
                val y = v * 4f; val j = floor(y).toInt(); val x = u * 2f + 0.5f * (j % 2); val i = floor(x).toInt(); val fx = x - i; val fy = y - j; val e = min(min(fx, 1f - fx) / 2f, min(fy, 1f - fy) / 4f); val s = sm(0.012f, 0.05f, e); val id = hash(Math.floorMod(i, 2), j, 61); val n = cloud(u, v, 16, 16, 62)
                p.c(0xF3DCC4); p.mix(if (id < 0.4f) 0xE2694B else if (id < 0.75f) 0xD45A41 else 0xEE8258, sm(0.016f, 0.030f, e)); p.mul(0.96f + 0.08f * n); p.h = 0.9f * s + 0.05f * n; p.gloss = 0.55f; p.coat = 0.38f
            }
            SAND -> { val n = cloud(u, v, 4, 4, 81); val w = 0.5f + 0.5f * sin((v * 3f + 0.42f * sin(6.283f * u) + 0.5f * n) * 6.283f); p.c(0xFFE2A2); p.mix(0xF2C67A, 0.55f * w + 0.25f * n); p.h = 0.30f * w + 0.16f * cloud(u, v, 34, 34, 82); p.gloss = 0.26f; p.coat = 0.10f }
            SNOW -> { val n = cloud(u, v, 3, 3, 91) * 0.7f + cloud(u, v, 8, 8, 92) * 0.3f; p.c(0xFFFFFF); p.mix(0xDCEBFB, sm(0.65f, 0.3f, n)); p.h = n * 0.6f + 0.05f * cloud(u, v, 40, 40, 93); p.gloss = 0.45f; p.coat = 0.30f }
            SNOW_SIDE -> { earth(p, u, v, true); drip(p, u, v, 0xFFFFFF, 0xC6DBF5, 9) }
            TILES -> {
                val y = v * 4f; val j = floor(y).toInt(); val f = y - j; val x = u * 4f + 0.5f * (j % 2); val i = floor(x).toInt(); val a = x - i - 0.5f; val lip = 0.10f + 0.34f * 4f * a * a * 0.5f; val s = sm(lip - 0.02f, lip + 0.12f, f); val id = hash(Math.floorMod(i, 4), j, 95)
                p.c(if (id < 0.4f) 0xF0593F else if (id < 0.75f) 0xE24B38 else 0xFA7350); p.mul(0.62f + 0.38f * s); p.h = s * (0.95f - 0.45f * f) * (1f - 1.6f * a * a); p.gloss = 0.78f; p.coat = 0.62f
            }
        }
    }

    /** Force du relief de chaque matière. */
    private val DEEP = floatArrayOf(5.5f, 4.2f, 5.5f, 5f, 7f, 5.2f, 6.5f, 3.4f, 3.4f, 5.5f, 8f, 8f)

    private fun make(k: Int): Layer {
        val o = Layer(); val hs = FloatArray(T * T); val px = ByteArray(T * T * 4); val mat = ByteArray(T * T * 2); val p = Pt()
        fun b(f: Float) = (f.coerceIn(0f, 1f) * 255f + 0.5f).toInt().toByte()
        for (j in 0 until T) for (i in 0 until T) {
            p.h = 0f; at(k, (i + 0.5f) / T, (j + 0.5f) / T, p); val n = j * T + i; hs[n] = p.h
            px[n * 4] = b(p.r); px[n * 4 + 1] = b(p.g); px[n * 4 + 2] = b(p.b); mat[n * 2] = b(p.gloss); mat[n * 2 + 1] = b(p.coat)
        }
        // creux : ce qui est plus bas que son voisinage reçoit moins de lumière
        val near = blur(hs, 5); val bump = ByteArray(T * T * 4); val deep = DEEP[k]
        for (j in 0 until T) for (i in 0 until T) {
            val n = j * T + i; px[n * 4 + 3] = b(1f - 1.7f * max(0f, near[n] - hs[n]))
            val dx = hs[j * T + min(T - 1, i + 1)] - hs[j * T + max(0, i - 1)]; val dy = hs[min(T - 1, j + 1) * T + i] - hs[max(0, j - 1) * T + i]
            val x = -dx * deep; val y = -dy * deep; val l = 1f / sqrt(x * x + y * y + 1f)
            bump[n * 4] = b(x * l * 0.5f + 0.5f); bump[n * 4 + 1] = b(y * l * 0.5f + 0.5f); bump[n * 4 + 2] = mat[n * 2]; bump[n * 4 + 3] = mat[n * 2 + 1]
        }
        o.color.put(px).position(0); o.bump.put(bump).position(0)
        return o
    }
    private fun blur(a: FloatArray, r: Int): FloatArray {
        val t = FloatArray(T * T); val o = FloatArray(T * T); val k = 1f / (2 * r + 1)
        for (j in 0 until T) { var s = 0f; for (i in -r..r) s += a[j * T + (i and (T - 1))]; for (i in 0 until T) { t[j * T + i] = s * k; s += a[j * T + ((i + r + 1) and (T - 1))] - a[j * T + ((i - r) and (T - 1))] } }
        for (i in 0 until T) { var s = 0f; for (j in -r..r) s += t[(j and (T - 1)) * T + i]; for (j in 0 until T) { o[j * T + i] = s * k; s += t[((j + r + 1) and (T - 1)) * T + i] - t[((j - r) and (T - 1)) * T + i] } }
        return o
    }
}
