package com.goodbrainrot.app.ui.toss

import com.goodbrainrot.app.R
import com.goodbrainrot.app.ui.toybox.Look
import com.goodbrainrot.app.ui.toybox.Sculpt
import com.goodbrainrot.app.ui.toybox.ToyMesh
import com.goodbrainrot.app.ui.toybox.ToyParts
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Où le yéti lance. Chaque lieu a son sol, sa lumière et ses choses sur la piste ; les règles restent les mêmes, sauf la pesanteur
 * ([g]) : sur la Lune, tout vole plus haut et plus longtemps. [long] : jusqu'où il y a quelque chose sur la piste. [dust] : ce qui
 * s'envole quand la boule touche le sol.
 */
internal enum class TossPlace(val key: String, val label: Int, val g: Float, val long: Float, val dust: FloatArray) {
    SNOW("snow", R.string.toss_snow, 12f, 190f, floatArrayOf(1f, 1f, 1f)),
    FLOE("floe", R.string.toss_floe, 12f, 190f, floatArrayOf(1f, 0.96f, 0.97f)),
    BEACH("beach", R.string.toss_beach, 12f, 190f, floatArrayOf(0.97f, 0.84f, 0.62f)),
    MOON("moon", R.string.toss_moon, 5.2f, 330f, floatArrayOf(0.74f, 0.74f, 0.80f));

    /** Le tableau des records de ce lieu ; celui de la neige garde son nom d'avant. */
    fun board(small: Boolean): String = (if (small) "toss_small" else "toss") + if (this == SNOW) "" else "_$key"
    companion object { fun of(key: String?) = entries.firstOrNull { it.key == key } ?: SNOW }
}

/** Les sculptures et les sols des nouveaux lieux. */
internal object PlaceArt {
    private const val TAU = 2f * PI.toFloat()
    private fun frac(x: Float) = x - floor(x)
    private fun sm(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3f - 2f * t) }
    private fun mix(o: FloatArray, r: Float, g: Float, b: Float, k: Float) { o[0] += (r - o[0]) * k; o[1] += (g - o[1]) * k; o[2] += (b - o[2]) * k }

    // ------------------------------------------------------------------ la banquise au lever du jour
    fun igloo(): Sculpt {
        val s = Sculpt(); val p = Look.of(0xF4B7BC, 0.14f, sss = 0.8f); val w = Look.of(0xFFF6F4, 0.14f, sss = 1f)
        s.egg(0f, 0f, 0f, 1.9f, 1.75f, 1.9f, p, 0.05f); s.limb(0.5f, 0.35f, 1.5f, 0.75f, 0.35f, 2.35f, 0.74f, 0.74f, p, 0.12f); s.carve(0.78f, 0.30f, 2.45f, 0.50f, 0.58f, 0.95f, 0.05f, Look.of(0x8E5560, 0.1f))
        s.egg(0f, 1.52f, 0f, 1.05f, 0.30f, 1.05f, w, 0.12f); for (i in 0..5) { val a = i * 1.05f; s.egg(cos(a) * 0.85f, 1.44f - 0.10f * (i % 2), sin(a) * 0.85f, 0.34f, 0.20f, 0.34f, w, 0.12f) }
        s.carve(0f, -1.5f, 0f, 4f, 1.25f, 4f, 0.05f); return s
    }
    /** Les joints entre les blocs de l'igloo, à peine creusés. */
    fun blocks(x: Float, y: Float, z: Float, o: FloatArray) { if (o[0] - o[1] < 0.12f) return; val row = floor(y / 0.42f); val v = abs(frac(y / 0.42f) - 0.5f) * 2f; val a = atan2(z, x) / TAU * 11f + 0.5f * (row % 2f); val u = abs(frac(a) - 0.5f) * 2f; val k = max(sm(0.86f, 0.98f, v), sm(0.90f, 0.985f, u)); mix(o, 0.80f, 0.55f, 0.62f, 0.45f * k) }
    /** Un bloc de banquise : des colonnes de glace turquoise, un plateau de neige. */
    fun shelf(seed: Int): Sculpt {
        val s = Sculpt(); val r = java.util.Random(seed.toLong()); val ice = Look.of(0x8FDDEB, 0.62f, sss = 1f); val w = Look.of(0xFFF7F5, 0.13f, sss = 1f)
        for (i in 0 until 9) { val a = i * 2.4f; val d = 1.55f * sqrt(i / 9f); val h = 1.5f + 0.5f * r.nextFloat(); val x = cos(a) * d * 1.35f; val z = sin(a) * d * 0.8f; s.limb(x, -0.5f, z, x, h, z, 0.74f, 0.70f, ice, 0.05f); s.egg(x, h + 0.50f, z, 0.86f, 0.24f, 0.84f, w, 0.12f) }
        return s
    }
    /** Au loin : un iceberg en table. */
    fun berg(seed: Int): Sculpt {
        val s = Sculpt(); val r = java.util.Random(seed.toLong()); val l = Look.of(0xB9CFE8, 0.2f, sss = 0.8f)
        for (i in 0 until 7) { val x = -3.6f + i * 1.2f; val h = 2.1f + 1.1f * r.nextFloat() + 0.7f * (1f - abs(i - 3) / 3f); s.box(x, h / 2f - 0.6f, 0.5f * sin(i * 2f), 0.95f, h / 2f + 0.6f, 1.5f, 0.28f, l, 0.25f, ay = 14f * sin(i * 1.7f)) }
        return s
    }
    fun bergTop(x: Float, y: Float, z: Float, o: FloatArray) { val e = 1.75f + 0.25f * sin(x * 1.9f) + 0.1f * sin(x * 5f); mix(o, 1f, 0.93f, 0.92f, sm(e, e + 0.35f, y)); mix(o, 0.60f, 0.76f, 0.90f, 0.5f * sm(0.9f, -0.2f, y)) }
    fun penguin(): Sculpt {
        val s = Sculpt(sharp = 0.03f); val d = Look.of(0x39404E, 0.35f, sss = 0.3f); val w = Look.of(0xFFFDF8, 0.3f, sss = 0.7f); val o = Look.of(0xF39A3E, 0.5f)
        s.egg(0f, 0.55f, 0f, 0.34f, 0.50f, 0.32f, d, 0.05f); s.ball(0f, 1.02f, 0.02f, 0.25f, d, 0.10f); s.egg(0f, 0.50f, 0.10f, 0.27f, 0.42f, 0.26f, w, 0.02f); s.egg(-0.09f, 1.02f, 0.14f, 0.11f, 0.13f, 0.12f, w, 0.03f); s.egg(0.09f, 1.02f, 0.14f, 0.11f, 0.13f, 0.12f, w, 0.03f)
        s.limb(0f, 0.98f, 0.22f, 0f, 0.95f, 0.38f, 0.055f, 0.02f, o, 0.02f); for (k in intArrayOf(-1, 1)) { s.limb(k * 0.30f, 0.78f, 0f, k * 0.42f, 0.36f, 0.04f, 0.075f, 0.05f, d, 0.03f); s.egg(k * 0.14f, 0.05f, 0.10f, 0.12f, 0.055f, 0.17f, o, 0.02f); s.ball(k * 0.085f, 1.07f, 0.235f, 0.030f, Look.of(0x14161C, 1f), 0.004f) }
        return s
    }
    fun rosy(seed: Int): Sculpt { val s = Sculpt(); val l = Look.of(0xFFF1F0, 0.12f, sss = 1f); val r = java.util.Random(seed.toLong()); for (i in 0..3) s.egg((i - 1.5f) * 0.55f, 0f, 0.25f * sin(i * 3f), 0.60f + 0.25f * r.nextFloat(), 0.30f + 0.22f * r.nextFloat(), 0.6f, l, 0.2f); return s }

    // ------------------------------------------------------------------ la plage
    fun palm(seed: Int): Sculpt {
        val s = Sculpt(sharp = 0.03f); val r = java.util.Random(seed.toLong()); val lean = if (seed % 2 == 0) 0.9f else -0.7f; var x = 0f; var y = -0.3f
        for (i in 0 until 11) { val k = i / 10f; val nx = lean * k * k; val ny = -0.3f + 4.5f * k; s.limb(x, y, 0f, nx, ny, 0f, 0.27f - 0.11f * k, 0.33f - 0.12f * k, Look.of(if (i % 2 == 0) 0xB9835A else 0xA6724C, 0.2f), 0.02f); x = nx; y = ny }
        for (i in 0 until 9) { val a = TAU * i / 9f + 0.2f * r.nextFloat(); val c = cos(a); val d = sin(a); val g = Look.of(if (i % 2 == 0) 0x4FA57C else 0x3F8F6C, 0.3f, sss = 0.6f); val u = 0.15f + 0.35f * r.nextFloat()
            s.limb(x, y + 0.05f, 0f, x + c * 0.95f, y + 0.55f + u * 0.4f, d * 0.95f, 0.12f, 0.20f, g, 0.05f); s.limb(x + c * 0.95f, y + 0.55f + u * 0.4f, d * 0.95f, x + c * 1.85f, y + 0.05f + u * 0.4f, d * 1.85f, 0.20f, 0.13f, g, 0.06f); s.limb(x + c * 1.85f, y + 0.05f + u * 0.4f, d * 1.85f, x + c * 2.25f, y - 0.65f, d * 2.25f, 0.13f, 0.05f, g, 0.05f) }
        for (i in 0..2) { val a = i * 2.1f; s.ball(x + cos(a) * 0.24f, y - 0.14f, sin(a) * 0.24f, 0.17f, Look.of(0x7A5236, 0.4f), 0.03f) }
        return s
    }
    fun parasol(): Sculpt {
        val s = Sculpt(sharp = 0.03f); s.limb(0f, -0.3f, 0f, 0.22f, 2.5f, 0f, 0.05f, 0.05f, Look.of(0xF6F1E6, 0.5f), 0.01f); s.egg(0.22f, 2.15f, 0f, 1.45f, 0.62f, 1.45f, Look.of(0xFFF7EC, 0.25f, sss = 0.8f), 0.02f); s.carve(0.22f, 1.72f, 0f, 1.75f, 0.68f, 1.75f, 0.03f); s.ball(0.22f, 2.82f, 0f, 0.09f, Look.of(0xE9574F, 0.5f), 0.02f); return s
    }
    fun stripes(x: Float, y: Float, z: Float, o: FloatArray) { if (y < 2.02f || hypot(x - 0.22f, z) < 0.12f) return; val k = ((atan2(z, x - 0.22f) / TAU + 1f) * 9f).toInt() % 3; if (k == 0) mix(o, 0.90f, 0.31f, 0.28f, 1f) else if (k == 1) mix(o, 0.20f, 0.44f, 0.72f, 1f) }
    fun castle(): Sculpt {
        val s = Sculpt(sharp = 0.02f); val l = Look.of(0xEBC588, 0.08f, sss = 0.5f); val d = Look.of(0x9C7443, 0.05f)
        fun tower(x: Float, z: Float, r: Float, h: Float) { s.limb(x, -0.2f, z, x, h, z, r * 1.12f, r, l, 0.03f); s.carve(x, h + r, z, r * 1.6f, r * 1.02f, r * 1.6f, 0.02f); for (i in 0..5) { val a = TAU * i / 6f; s.box(x + cos(a) * r * 0.80f, h + 0.08f, z + sin(a) * r * 0.80f, r * 0.24f, 0.11f, r * 0.24f, 0.03f, l, 0.02f) } }
        s.egg(0f, 0f, 0f, 1.25f, 0.22f, 0.95f, l, 0.1f); s.box(0f, 0.42f, 0.05f, 0.72f, 0.44f, 0.40f, 0.05f, l, 0.04f); for (i in -2..2) s.box(i * 0.27f, 0.90f, 0.38f, 0.075f, 0.08f, 0.07f, 0.02f, l, 0.02f)
        tower(-0.78f, 0.1f, 0.30f, 1.05f); tower(0.78f, 0.1f, 0.30f, 1.05f); tower(0f, -0.25f, 0.34f, 1.45f); s.carve(0f, 0.18f, 0.52f, 0.17f, 0.34f, 0.28f, 0.02f, d); s.carve(0f, 1.05f, 0.14f, 0.07f, 0.12f, 0.16f, 0.01f, d); return s
    }
    fun shell(): Sculpt {
        val s = Sculpt(sharp = 0.03f); val l = Look.of(0xF7C9B4, 0.4f, sss = 0.8f); for (i in -3..3) { val a = i * 0.33f; s.limb(0f, 0.10f, 0.30f, sin(a) * 0.52f, 0.20f, 0.30f - cos(a) * 0.62f, 0.06f, 0.125f, Look.of(if (i % 2 == 0) 0xF7C9B4 else 0xF0AF9B, 0.4f, sss = 0.8f), 0.03f) }; s.egg(0f, 0.08f, 0.34f, 0.20f, 0.09f, 0.10f, l, 0.04f); return s
    }
    fun beachBall(): Sculpt { val s = Sculpt(); s.ball(0f, 0f, 0f, 1f, Look.of(0xFFF8EE, 0.5f, sss = 0.5f)); return s }
    fun segments(x: Float, y: Float, z: Float, o: FloatArray) {
        if (abs(z) > 0.955f) { mix(o, 1f, 0.96f, 0.90f, 1f); return }; val a = (atan2(y, x) / TAU + 1f) * 6f; val k = a.toInt() % 6; val e = minOf(frac(a), 1f - frac(a)); val c = when (k) { 0 -> 0xE9574F; 2 -> 0x2F76B8; 4 -> 0xF4B942; else -> 0xFFF6EA }
        mix(o, ((c shr 16) and 255) / 255f, ((c shr 8) and 255) / 255f, (c and 255) / 255f, 1f); mix(o, 0.55f, 0.50f, 0.48f, 0.35f * (1f - sm(0f, 0.03f, e)))
    }
    /** Au loin : une île de sable et ses palmiers. */
    fun island(seed: Int): Sculpt {
        val s = Sculpt(); val l = Look.of(0xF0D5A4, 0.08f, sss = 0.5f); s.egg(0f, 0f, 0f, 5.2f, 1.25f, 2.4f, l, 0.3f); s.egg(-1.6f, 0.5f, 0f, 2.6f, 1.5f, 1.6f, Look.of(0x7FB08A, 0.1f, sss = 0.5f), 0.5f); s.egg(1.9f, 0.4f, 0.1f, 1.9f, 1.05f, 1.4f, Look.of(0x6FA57F, 0.1f, sss = 0.5f), 0.5f)
        val r = java.util.Random(seed.toLong()); for (i in 0..3) { val x = -2.6f + i * 1.7f; val h = 2.6f + r.nextFloat(); s.limb(x, 0.8f, 0.4f, x + 0.4f, h, 0.4f, 0.14f, 0.11f, Look.of(0x94694A, 0.1f), 0.05f); for (j in 0..5) { val a = j * 1.05f; s.limb(x + 0.4f, h, 0.4f, x + 0.4f + cos(a) * 0.95f, h - 0.1f, 0.4f + sin(a) * 0.95f, 0.16f, 0.09f, Look.of(0x4C9673, 0.1f), 0.06f) } }
        return s
    }
    fun dune(): Sculpt { val s = Sculpt(); val l = Look.of(0xF2D6A6, 0.07f, sss = 0.5f); s.egg(0f, 0f, 0f, 1.2f, 0.42f, 0.8f, l, 0.1f); s.egg(-0.7f, 0f, 0.15f, 0.7f, 0.26f, 0.6f, l, 0.3f); s.egg(0.8f, 0f, -0.1f, 0.8f, 0.30f, 0.6f, l, 0.3f); return s }

    // ------------------------------------------------------------------ la Lune
    fun crater(): Sculpt {
        val s = Sculpt(); val l = Look.of(0x87868F, 0.07f, sss = 0.1f); s.egg(0f, -0.05f, 0f, 1.45f, 0.50f, 1.30f, l, 0.1f); s.ring(0f, 0.34f, 0f, 0.92f, 0.17f, l, 1f, 0.15f); s.carve(0f, 0.95f, 0f, 0.86f, 0.78f, 0.80f, 0.10f, Look.of(0x62616C, 0.06f)); return s
    }
    fun rock(seed: Int): Sculpt { val s = Sculpt(sharp = 0.05f); val r = java.util.Random(seed.toLong()); val l = Look.of(0x77757F, 0.07f, sss = 0.1f); for (i in 0..4) s.box((r.nextFloat() - 0.5f) * 1.3f, 0.25f + 0.35f * r.nextFloat(), (r.nextFloat() - 0.5f) * 0.9f, 0.35f + 0.3f * r.nextFloat(), 0.30f + 0.35f * r.nextFloat(), 0.35f + 0.2f * r.nextFloat(), 0.16f, l, 0.16f, ax = 40f * r.nextFloat(), ay = 90f * r.nextFloat(), az = 40f * r.nextFloat()); return s }
    /** Un petit module posé là : une cabine blanche, sa jupe dorée, quatre pieds. */
    fun lander(): Sculpt {
        val s = Sculpt(sharp = 0.03f); val w = Look.of(0xF2F1EE, 0.35f, sss = 0.3f); val g = Look.of(0xD9A441, 0.95f); val d = Look.of(0x6E6F7C, 0.4f)
        s.limb(0f, 0.95f, 0f, 0f, 1.25f, 0f, 0.95f, 0.95f, g, 0.03f); s.carve(0f, 2.55f, 0f, 1.6f, 1.05f, 1.6f, 0.04f); s.carve(0f, -0.45f, 0f, 1.6f, 1.05f, 1.6f, 0.04f); s.egg(0f, 1.75f, 0f, 0.82f, 0.72f, 0.82f, w, 0.05f)
        for (i in 0..3) { val a = 0.785f + i * 1.571f; val c = cos(a); val e = sin(a); s.limb(c * 0.75f, 1.0f, e * 0.75f, c * 1.35f, 0.10f, e * 1.35f, 0.07f, 0.06f, d, 0.02f); s.egg(c * 1.38f, 0.05f, e * 1.38f, 0.24f, 0.07f, 0.24f, w, 0.02f) }
        for (k in -1..1) { s.ball(k * 0.46f, 1.82f, sqrt(0.66f - 0.21f * k * k) - 0.05f, 0.19f, w, 0.03f); s.ball(k * 0.49f, 1.83f, sqrt(0.66f - 0.24f * k * k) + 0.04f, 0.135f, Look.of(0x2C3A5E, 1f), 0.01f) }
        s.limb(0.25f, 2.35f, 0f, 0.35f, 2.95f, 0f, 0.03f, 0.025f, d, 0.01f); s.ball(0.35f, 3.0f, 0f, 0.07f, Look.of(0xE9574F, 0.6f, 0.4f), 0.01f); return s
    }
    fun hills(seed: Int): Sculpt { val s = Sculpt(); val r = java.util.Random(seed.toLong()); val l = Look.of(0x74737F, 0.05f, sss = 0.05f); for (i in 0 until 6) s.egg(-4.2f + i * 1.7f, 0f, 0.5f * sin(i * 2f), 2.1f + r.nextFloat(), 1.1f + 1.6f * r.nextFloat(), 1.8f, l, 0.6f); return s }
    fun earth(): Sculpt { val s = Sculpt(); s.ball(0f, 0f, 0f, 1f, Look.of(0x1F57A8, 0.5f, sss = 0.4f)); return s }
    private fun lump(x: Float, y: Float, z: Float) = sin(x * 3.1f + 1.7f * sin(y * 2.3f + 0.6f)) * cos(z * 2.7f + 1.3f * sin(x * 2.1f)) + 0.5f * sin(y * 5.3f + 2f * sin(z * 4.1f) + x * 3f) + 0.28f * sin(x * 11f + 2f * y) * sin(z * 9f + y * 7f)
    /** Des mers, des terres, des déserts, deux pôles, et des rubans de nuages. */
    fun lands(x: Float, y: Float, z: Float, o: FloatArray) {
        val n = lump(x, y, z); val k = sm(0.18f, 0.26f, n); mix(o, 0.10f, 0.30f, 0.62f, 0.6f * sm(-0.2f, 0.25f, n)); val dry = sm(0.15f, 0.6f, sin(x * 4f + y * 6f)); mix(o, 0.28f + 0.34f * dry, 0.46f + 0.04f * dry, 0.24f + 0.10f * dry, k); mix(o, 0.95f, 0.97f, 1f, sm(0.80f, 0.90f, abs(y)))
        val c = sin(y * 9f + 2.2f * sin(x * 2.4f + z * 1.7f)) * 0.5f + 0.45f * sin(x * 6f + y * 13f + 2f * sin(z * 5f)) + 0.25f * sin(z * 17f + x * 12f); mix(o, 1f, 1f, 1f, 0.88f * sm(0.42f, 0.80f, c)); o[3] = 0.25f
    }

    // ------------------------------------------------------------------ les sols
    private class Pit(val x: Float, val z: Float, val r: Float)
    /** Les cratères du paysage, loin de la piste, répétés comme elle. */
    private val pits: List<Pit> = ArrayList<Pit>().apply { val r = java.util.Random(5); var tries = 0; while (size < 20 && tries++ < 400) { val x = r.nextFloat() * TossWorld.PERIOD_X; val z = if (r.nextInt(4) == 0) 4.5f + r.nextFloat() * 6f else -5.0f - r.nextFloat() * 15f; val q = (0.7f + 1.5f * r.nextFloat() * r.nextFloat()) * (1f + abs(z) * 0.03f); if (abs(z) - q * 1.5f < 3.0f || x - q * 1.5f < 0f || x + q * 1.5f > TossWorld.PERIOD_X || any { hypot(it.x - x, it.z - z) < (it.r + q) * 1.45f }) continue; add(Pit(x, z, q)) } }
    fun moon(x: Float, z: Float): Float {
        var y = TossArt.height(x, z); val u = frac(x / TossWorld.PERIOD_X) * TossWorld.PERIOD_X
        for (p in pits) { val d = hypot(u - p.x, z - p.z) / p.r; if (d > 1.7f) continue; y += p.r * (0.20f * exp(-((d - 1f) / 0.22f) * ((d - 1f) / 0.22f)) - 0.30f * (1f - sm(0.35f, 0.95f, d))) }
        return y
    }
    /** La plage descend vers le lagon ; l'eau commence à [shore]. */
    fun shore(x: Float): Float { val a = x * TAU / TossWorld.PERIOD_X; return -7.2f + 1.3f * sin(a * 2f + 0.6f) + 0.5f * sin(a * 5f) }
    fun beach(x: Float, z: Float): Float { val g = TossWorld.ground(x); if (z > -3f) return TossArt.height(x, z); val e = z - shore(x); return g * sm(-0.4f, 3f, e) + SEA + (0f - SEA) * sm(0f, 2.6f, e) + if (e < 0f) 0.03f * sin(x * 1.9f + z * 2.6f) * sm(0f, -2f, e) else 0f }
    const val SEA = -0.10f
    /** Sable, sable mouillé, écume, puis l'eau de plus en plus bleue. [o] : rouge, vert, bleu, brillance. */
    fun sand(x: Float, z: Float, o: FloatArray) {
        o[0] = 0.955f; o[1] = 0.850f; o[2] = 0.665f; o[3] = 0.07f; if (z > -3f) return; val e = z - shore(x); val wet = sm(1.9f, 0.5f, e); mix(o, 0.80f, 0.66f, 0.47f, 0.75f * wet); o[3] += 0.35f * wet
        if (e < 0.35f) { val foam = sm(0.35f, 0.15f, e) * (1f - sm(-0.25f, -0.55f, e)); val q = sm(-0.2f, -0.55f, e); mix(o, 0.42f, 0.83f, 0.83f, q); mix(o, 0.13f, 0.60f, 0.74f, sm(-1f, -9f, e)); mix(o, 1f, 0.99f, 0.96f, foam); val r = sm(0.16f, 0.06f, abs(e + 1.75f + 0.35f * sin(x * 0.8f))); mix(o, 0.92f, 0.99f, 0.97f, 0.55f * r); o[3] = 0.07f + 0.75f * q }
    }

    /** Tout ce qui change d'un lieu à l'autre, dans l'ordre de [TMesh] ; le reste est commun. */
    fun swaps(p: TossPlace): Map<Int, () -> ToyMesh> = when (p) {
        TossPlace.SNOW -> emptyMap()
        TossPlace.FLOE -> mapOf(
            TMesh.FIR to { ToyMesh.sculpt(igloo(), 0.05f, 0.35f, ::blocks) }, TMesh.FIR + 1 to { ToyMesh.sculpt(shelf(3), 0.06f, 0.35f) }, TMesh.FAR_FIR to { ToyMesh.sculpt(igloo(), 0.09f, 0.35f) }, TMesh.FAR_FIR + 1 to { ToyMesh.sculpt(shelf(8), 0.09f, 0.35f) },
            TMesh.PEAK to { ToyMesh.sculpt(berg(4), 0.12f, 0.6f, ::bergTop) }, TMesh.STUMP to { ToyMesh.sculpt(penguin(), 0.024f, 0.1f) }, TMesh.HEAP to { ToyMesh.sculpt(rosy(5), 0.06f, 0.3f) },
            TMesh.GROUND to { ToyMesh.field(0f, TossWorld.PERIOD_X, -26f, 23f, 96, 78, 0xFFF0F0, TossArt::height) })
        TossPlace.BEACH -> mapOf(
            TMesh.FIR to { ToyMesh.sculpt(palm(2), 0.05f, 0.25f) }, TMesh.FIR + 1 to { ToyMesh.sculpt(parasol(), 0.035f, 0.25f, ::stripes) }, TMesh.FAR_FIR to { ToyMesh.sculpt(palm(7), 0.07f, 0.25f) }, TMesh.FAR_FIR + 1 to { ToyMesh.sculpt(palm(4), 0.07f, 0.25f) },
            TMesh.PEAK to { ToyMesh.sculpt(island(4), 0.13f, 0.5f) }, TMesh.STUMP to { ToyMesh.sculpt(shell(), 0.02f, 0.08f) }, TMesh.HEAP to { ToyMesh.sculpt(dune(), 0.06f, 0.3f) }, TMesh.MOUND to { ToyMesh.sculpt(castle(), 0.026f, 0.14f) },
            TMesh.BALL to { ToyMesh.sculpt(beachBall(), 0.045f, 0.1f, ::segments) }, TMesh.SIGN to { ToyMesh.sculpt(TossArt.sign(0xEBC588), 0.026f, 0.10f, TossArt::planks) },
            TMesh.GROUND to { ToyMesh.field(0f, TossWorld.PERIOD_X, -26f, 23f, 128, 168, 0xF3D9AA, ::beach, ::sand) })
        TossPlace.MOON -> mapOf(
            TMesh.FIR to { ToyMesh.sculpt(rock(2), 0.05f, 0.2f) }, TMesh.FIR + 1 to { ToyMesh.sculpt(rock(9), 0.05f, 0.2f) }, TMesh.FAR_FIR to { ToyMesh.sculpt(rock(4), 0.08f, 0.2f) }, TMesh.FAR_FIR + 1 to { ToyMesh.sculpt(rock(6), 0.08f, 0.2f) },
            TMesh.PEAK to { ToyMesh.sculpt(hills(4), 0.22f, 0.6f) }, TMesh.STUMP to { ToyMesh.sculpt(lander(), 0.032f, 0.14f) }, TMesh.HEAP to { ToyMesh.sculpt(rock(12), 0.05f, 0.2f) }, TMesh.MOUND to { ToyMesh.sculpt(rock(15), 0.045f, 0.2f) },
            TMesh.DRUM to { ToyMesh.sculpt(crater(), 0.04f, 0.3f) }, TMesh.SIGN to { ToyMesh.sculpt(TossArt.sign(0x87868F), 0.026f, 0.10f, TossArt::planks) }, TMesh.EXTRA to { ToyMesh.sculpt(earth(), 0.030f, 0.1f, ::lands) },
            TMesh.GROUND to { ToyMesh.field(0f, TossWorld.PERIOD_X, -26f, 23f, 192, 196, 0x8D8C97, ::moon) })
    }
    fun plain(): ToyMesh = ToyMesh.sculpt(ToyParts.star(0xFFFFFF, 0.3f), 0.2f, 0.2f)
}
