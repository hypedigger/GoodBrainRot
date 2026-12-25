package com.goodbrainrot.app.ui.broom

import com.goodbrainrot.app.ui.toybox.Look
import com.goodbrainrot.app.ui.toybox.Sculpt
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

// ===========================================================================
// « Balai volant » — l'enfant sorcier et son balai. Un personnage à nous : cheveux bruns bouclés, taches de rousseur, chapeau de
// feutre dont la pointe s'enroule en croissant de lune, cape de morceaux cousus, balai tordu et sa lanterne.
//
// Le balai avance vers +x ; l'origine est la selle. Le corps est rigide sur le balai ; la tête, le chapeau, la cape, les crins et
// la lanterne suivent le mouvement avec leur propre poids.
// ===========================================================================
internal object Hero {
    private val SKIN = Look.of(0xC4906C, 0.34f, sss = 0.5f); private val BLUSH = Look.of(0xC0765A, 0.30f, sss = 0.5f); private val HAIR = Look.of(0x3B2419, 0.42f, sss = 0.5f); private val KNIT = Look.of(0x9C8A66, 0.10f, sss = 0f); private val CUFF = Look.of(0x7A3B34, 0.10f, sss = 0f); private val PANTS = Look.of(0x54463A, 0.10f, sss = 0f); private val BOOT = Look.of(0x6A4026, 0.45f, sss = 0.33f); private val SOLE = Look.of(0x2E1C14, 0.2f, sss = 0f); private val SOCK1 = Look.of(0xA8542E, 0.1f, sss = 0f); private val SOCK2 = Look.of(0x4E7A62, 0.1f, sss = 0f)

    /** Le corps, assis en selle, penché vers l'avant, les deux mains sur le manche. */
    val body = Kind("body", bend = 7, hero = true) {
        val s = Sculpt(sharp = 0.012f); s.limb(-0.20f, 0.16f, 0f, 0.02f, 0.58f, 0f, 0.155f, 0.125f, KNIT, 0.05f); s.egg(-0.17f, 0.17f, 0f, 0.205f, 0.115f, 0.200f, KNIT, 0.05f, az = -12f); s.ring(-0.175f, 0.115f, 0f, 0.175f, 0.036f, CUFF, k = 0.02f, az = -12f); s.limb(-0.02f, 0.60f, -0.09f, -0.02f, 0.60f, 0.09f, 0.085f, 0.085f, KNIT, 0.06f); s.limb(0.04f, 0.66f, 0f, 0.09f, 0.78f, 0f, 0.075f, 0.068f, SKIN, 0.03f); s.ring(0.05f, 0.675f, 0f, 0.082f, 0.034f, CUFF, k = 0.02f, az = -20f)
        for (g in intArrayOf(-1, 1)) { val z = g.toFloat(); val f = if (g > 0) 0.05f else -0.07f
            s.limb(0.0f, 0.60f, 0.15f * z, 0.20f, 0.36f, 0.21f * z, 0.068f, 0.056f, KNIT, 0.05f); s.limb(0.20f, 0.36f, 0.21f * z, 0.44f + f, 0.215f, 0.08f * z, 0.058f, 0.080f, KNIT, 0.03f); s.limb(0.445f + f, 0.212f, 0.08f * z, 0.475f + f, 0.195f, 0.072f * z, 0.088f, 0.086f, CUFF, 0.010f)
            s.egg(0.535f + f, 0.155f, 0.045f * z, 0.062f, 0.052f, 0.055f, SKIN, 0.025f); s.limb(0.50f + f, 0.165f, 0.055f * z, 0.585f + f, 0.09f, 0.058f * z, 0.028f, 0.024f, SKIN, 0.02f); s.limb(0.53f + f, 0.145f, 0.07f * z, 0.545f + f, 0.055f, 0.055f * z, 0.026f, 0.022f, SKIN, 0.015f); s.limb(0.565f + f, 0.145f, 0.06f * z, 0.585f + f, 0.05f, 0.045f * z, 0.024f, 0.021f, SKIN, 0.015f)
            s.limb(-0.17f, 0.13f, 0.08f * z, 0.16f, -0.02f, 0.19f * z, 0.105f, 0.080f, PANTS, 0.05f); s.limb(0.16f, -0.02f, 0.19f * z, -0.06f, -0.27f, 0.165f * z, 0.080f, 0.066f, PANTS, 0.045f); s.limb(-0.055f, -0.265f, 0.165f * z, -0.10f, -0.32f, 0.162f * z, 0.074f, 0.072f, PANTS, 0.01f)
            val k = if (g > 0) SOCK1 else SOCK2; s.limb(-0.10f, -0.32f, 0.162f * z, -0.17f, -0.41f, 0.16f * z, 0.050f, 0.048f, k, 0.01f); s.limb(-0.155f, -0.39f, 0.16f * z, -0.20f, -0.45f, 0.16f * z, 0.068f, 0.066f, BOOT, 0.012f); s.egg(-0.185f, -0.525f, 0.165f * z, 0.10f, 0.062f, 0.066f, BOOT, 0.045f, az = -38f); s.limb(-0.265f, -0.50f, 0.165f * z, -0.13f, -0.605f, 0.165f * z, 0.040f, 0.040f, SOLE, 0.012f) }
        ink(0xFFFFFF, Tex.CLOTH, 0.42f); skin(s, 0.025f, 0.12f)
        // la broche de la cape, un croissant de laiton, et deux boutons
        ink(0xC08A3A, Tex.PLASTER, 0.5f, 0.62f); at(0.128f, 0.640f, 0f, az = -62f) { val p = FloatArray(39); for (i in 0..12) { val u = -2.2f + 4.4f * i / 12f; p[i * 3] = 0.036f * cs(u); p[i * 3 + 1] = 0f; p[i * 3 + 2] = 0.036f * sn(u) }; tube(p, 8) { 0.003f + 0.013f * sn(it * PIF) } }
        ink(0x5C3118, Tex.PLASTER, 1f, 0.6f); for (i in 0..1) at(0.115f - 0.055f * i, 0.47f - 0.14f * i, 0f, az = -62f) { lathe(10, 0f, 0.020f, 0.016f, 0.018f, 0.022f, 0.010f, 0.022f, 0f) }
    }
    /** La tête, tournée vers +x ; l'origine est la nuque. */
    val head = Kind("head", hero = true) {
        val s = Sculpt(sharp = 0.007f); s.egg(0.035f, 0.225f, 0f, 0.215f, 0.225f, 0.220f, SKIN, 0.05f); s.egg(0.105f, 0.135f, 0f, 0.150f, 0.105f, 0.160f, SKIN, 0.09f); for (g in intArrayOf(-1, 1)) { val z = g.toFloat(); s.egg(0.150f, 0.140f, 0.090f * z, 0.075f, 0.062f, 0.066f, SKIN, 0.055f); s.egg(-0.01f, 0.205f, 0.222f * z, 0.044f, 0.058f, 0.022f, SKIN, 0.02f); s.carve(0.004f, 0.206f, 0.245f * z, 0.022f, 0.034f, 0.014f, 0.015f, BLUSH)
            // l'orbite, à peine creusée
            s.carve(0.262f, 0.232f, 0.088f * z, 0.040f, 0.056f, 0.048f, 0.035f) }
        s.ball(0.268f, 0.172f, 0f, 0.030f, SKIN, 0.030f); s.egg(0.248f, 0.200f, 0f, 0.020f, 0.030f, 0.018f, SKIN, 0.03f)
        // le sourire : un pli creusé, la lèvre dessous
        for (i in -5..5) { val t = i / 5f; s.carve(0.247f - 0.030f * t * t, 0.098f + 0.026f * t * t, 0.064f * t, 0.020f, 0.0085f, 0.012f, 0.006f) }; s.egg(0.236f, 0.074f, 0f, 0.020f, 0.013f, 0.036f, Look.of(0xB8705A, 0.4f, sss = 0.5f), 0.02f)
        // sourcils
        for (g in intArrayOf(-1, 1)) { val z = g.toFloat(); s.limb(0.243f, 0.318f, 0.050f * z, 0.226f, 0.330f, 0.096f * z, 0.012f, 0.014f, HAIR, 0.004f); s.limb(0.226f, 0.330f, 0.096f * z, 0.196f, 0.318f, 0.138f * z, 0.014f, 0.008f, HAIR, 0.004f) }
        // boucles : la masse derrière, puis des mèches en spirale autour du visage
        s.egg(-0.050f, 0.245f, 0f, 0.205f, 0.215f, 0.232f, HAIR, 0.02f); val r = java.util.Random(7)
        for (i in 0 until 58) { val a = PIF * (0.40f + 1.20f * r.nextFloat()); val y = 0.02f + 0.36f * r.nextFloat(); val k = sqrt(max(0.05f, 1f - ((y - 0.22f) / 0.27f).pow(2))); val rr = 0.030f + 0.026f * r.nextFloat(); s.ball(cs(a) * 0.235f * k - 0.030f, y, sn(a) * 0.245f * k * (if (i % 2 == 0) 1f else -1f).let { 1f }, rr * 1.12f, HAIR, 0.028f) }
        for (g in intArrayOf(-1, 1)) for (i in 0 until 9) { val t = i / 8f; val z = g.toFloat(); s.ball(0.150f - 0.12f * t + 0.022f * sn(t * 9f), 0.375f - 0.31f * t, (0.150f + 0.095f * sn(min(1f, t * 1.4f) * PIF * 0.5f) + 0.012f * cs(t * 9f)) * z, 0.036f - 0.010f * t, HAIR, 0.022f) }
        for (i in 0 until 7) { val z = -0.12f + 0.04f * i; s.ball(0.205f - z * z * 2.2f, 0.385f + 0.012f * sn(i * 2.4f), z, 0.034f, HAIR, 0.022f) }
        for (g in intArrayOf(-1, 1)) { s.dab(0.215f, 0.142f, 0.122f * g, 0.050f, 0.034f, 0.040f, BLUSH, 1.5f); for (i in 0 until 6) s.dab(0.255f - 0.010f * (i % 3), 0.178f - 0.016f * (i % 2) - 0.004f * i, (0.050f + 0.018f * (i % 3) + 0.008f * i) * g, 0.02f, 0.0062f, 0.0062f, Look.of(0x94593C, 0.3f, sss = 0.5f), 0.8f) }
        ink(0xFFFFFF, Tex.PLASTER, 0.9f); skin(s, 0.0135f, 0.09f) { x, y, z, o -> if (x > 0.2f && abs(z) < 0.075f) { val c = 0.098f + 0.026f * (z / 0.064f).pow(2); val d = abs(y - c); val w = step01(0.013f, 0.004f, d) * step01(0.074f, 0.060f, abs(z)); o[0] = lerp(o[0], 0.36f, w); o[1] = lerp(o[1], 0.13f, w); o[2] = lerp(o[2], 0.11f, w); o[3] = lerp(o[3], 0.15f, w) }
            if (o[0] < 0.34f && y > 0f) { val k = 0.82f + 0.36f * (0.5f + 0.5f * sn(y * 120f + 18f * sn(z * 22f) + 20f * x)); for (c in 0..2) o[c] *= k } }
    }
    /** L'œil regarde vers +x. */
    val eye = Kind("eye", cast = false, hero = true) {
        dye = { x, y, z, _ -> val r = sqrt(y * y + z * z); if (x < 0f) 0xF4ECE2 else if (r < 0.0175f) 0x140C0A else if (r < 0.0345f) Loom.mix(0x5A3413, 0xB47A2C, ((r - 0.0175f) / 0.017f) * (if (y < 0f) 1f else 0.45f)) else if (r < 0.0385f) 0x2A180E else 0xF4ECE2 }
        ink(0xFFFFFF, Tex.PLASTER, 6f, 0.98f); at(0f, 0f, 0f, az = -90f) { val p = FloatArray(44); for (i in 0..21) { val a = -PIF / 2f + PIF * i / 21f; p[i * 2] = 0.060f * cs(a); p[i * 2 + 1] = 0.050f * sn(a) }; dye = { x, y, z, _ -> val r = sqrt(x * x + z * z); if (y < 0f) 0xF4ECE2 else if (r < 0.0175f) 0x140C0A else if (r < 0.0345f) Loom.mix(0x5A3413, 0xB98236, ((r - 0.0175f) / 0.017f) * (if (x > 0f) 1f else 0.4f)) else if (r < 0.0385f) 0x2A180E else 0xF4ECE2 }; val hi = FloatArray(90); for (i in 0..44) { val a = -PIF / 2f + PIF * i / 44f; hi[i * 2] = max(0f, 0.060f * cs(a)); hi[i * 2 + 1] = 0.050f * sn(a) }; lathe(26, *hi) }; dye = null
        ink(0xFFFFFF, Tex.PLASTER, 6f, 0.9f, glow = 0.55f); at(0.0495f, 0.020f, 0.012f, az = -90f) { lathe(8, 0f, -0.003f, 0.0075f, -0.001f, 0.0055f, 0.004f, 0f, 0.005f) }
    }
    /** La paupière : une calotte de peau qui descend devant l'œil. */
    val lid = Kind("lid", cast = false, hero = true) { ink(0xBC7C55, Tex.PLASTER, 1f, 0.3f); at(0f, 0f, 0f) { val p = FloatArray(26); for (i in 0..12) { val a = PIF / 2f * i / 12f; p[i * 2] = max(0f, 0.0655f * cs(a)); p[i * 2 + 1] = 0.0655f * sn(a) }; lathe(22, *p) }; ink(0x2B1710, Tex.PLASTER, 1f, 0.3f); at(0f, 0f, 0f) { lathe(22, 0.0655f, 0.004f, 0.0685f, 0f, 0.0655f, -0.004f) } }

    /** Le chapeau : l'origine est le milieu du bandeau. */
    val hat = Kind("hat", bend = 6, hero = true) {
        val felt = 0x343B5C; val gold = 0xF2CB78; flex = { _, y, _ -> max(0f, (y - 0.02f) / 1.0f).pow(1.25f) }
        // le bord, un peu gondolé
        ink(felt, Tex.CLOTH, 0.5f, 0.08f); shade = { x, y, z -> val r = sqrt(x * x + z * z); if (y < 0.02f && r < 0.36f) 0.55f + 0.45f * step01(0.24f, 0.36f, r) else 1f }
        for (side in 0..1) sheet(48, 7, 2.4f, 0.24f, flip = side == 1) { u, w, o -> val a = u * 2f * PIF; val r = lerp(0.225f, 0.445f, w); val th = 0.016f * (1f - w * w); o[0] = cs(a) * r * 1.02f; o[2] = sn(a) * r; o[1] = -0.055f * w + 0.075f * w * w * cs(a * 2f) + 0.022f * w * sn(a * 3f + 1f) + (if (side == 0) th else -th) }
        shade = null
        // la calotte s'étrangle, puis s'enroule en croissant
        val p = Loom.curve(46, 0.00f, -0.02f, 0f, -0.012f, 0.16f, 0f, -0.050f, 0.36f, 0.01f, -0.125f, 0.52f, 0f, -0.215f, 0.66f, -0.01f, -0.250f, 0.83f, 0f, -0.175f, 0.99f, 0f, -0.030f, 1.06f, 0f, 0.105f, 1.01f, 0f)
        fun rad(t: Float): Float = when { t < 0.44f -> lerp(0.235f, 0.080f, (t / 0.44f).pow(0.82f)) + 0.010f * sn(t * 46f) * step01(0.05f, 0.2f, t); else -> { val k = (t - 0.44f) / 0.56f; 0.070f * (1f - k * 0.4f) * (1f - k) + 0.118f * sn(PIF * k.pow(0.80f)).coerceAtLeast(0f).pow(0.9f) * (1f - 0.35f * k) + 0.004f } }
        dye = { _, y, _, c -> if (c == felt) Loom.mix(felt, gold, step01(0.60f, 0.70f, y)) else c }; ink(felt, Tex.CLOTH, 0.5f, 0.10f); tube(p, 26) { rad(it) }; dye = null
        // le galon et sa boucle, une étoile cousue, des points de couture
        ink(0xA8562B, Tex.CLOTH, 0.3f, 0.12f); lathe(30, 0.236f, 0.004f, 0.247f, 0.012f, 0.240f, 0.060f, 0.226f, 0.068f); ink(0xE0B25A, Tex.PLASTER, 0.5f, 0.55f); at(0.243f, 0.038f, 0f, az = -6f) { box(0f, 0.028f, 0f, 0.010f, 0.007f, 0.040f, 0.004f); box(0f, -0.028f, 0f, 0.010f, 0.007f, 0.040f, 0.004f); box(0f, 0f, 0.034f, 0.010f, 0.030f, 0.007f, 0.004f); box(0f, 0f, -0.034f, 0.010f, 0.030f, 0.007f, 0.004f) }
        val st = FloatArray(20); for (i in 0..9) { val a = PIF / 2f + i * PIF / 5f; val r = if (i % 2 == 0) 0.052f else 0.024f; st[i * 2] = cs(a) * r; st[i * 2 + 1] = sn(a) * r }; ink(gold, Tex.CLOTH, 0.3f, 0.1f); at(0.050f, 0.245f, 0.150f, ay = 17f, ax = -23f) { cutout(st, 0.007f, 0.004f) }; at(0.02f, 0.37f, -0.120f, ay = 187f, ax = -23f, sx = 0.7f) { cutout(st, 0.009f, 0.004f) }
    }
    /** Le balai tordu : manche noueux, ligatures, crins. */
    val broom = Kind("broom", bend = 5, hero = true) {
        ink(0x8A5A34, Tex.WOOD, 0.9f, 0.30f); val p = Loom.curve(40, -0.86f, 0.035f, 0f, -0.45f, 0.045f, 0.012f, -0.05f, 0.005f, -0.01f, 0.36f, 0.02f, 0.012f, 0.70f, 0.085f, 0f, 0.98f, 0.055f, -0.02f, 1.20f, 0.135f, 0f, 1.33f, 0.245f, 0.01f)
        tube(p, 14) { t -> 0.040f + 0.006f * sn(t * 23f) + 0.010f * (1f - t) + 0.013f * kotlin.math.exp(-((t - 0.74f) / 0.025f).pow(2)) + 0.010f * kotlin.math.exp(-((t - 0.45f) / 0.02f).pow(2)) - 0.008f * step01(0.9f, 1f, t) }; tube(Loom.curve(6, 0.92f, 0.07f, 0.02f, 0.99f, 0.125f, 0.06f, 1.01f, 0.17f, 0.065f), 7) { 0.016f * (1f - it * 0.5f) }
        // la selle : une couverture sanglée
        ink(0x7A2F3E, Tex.CLOTH, 0.35f, 0.1f); at(-0.17f, 0.035f, 0f) { sheet(14, 14, 0.5f, 0.6f, both = true) { u, w, o -> val a = (w - 0.5f) * 3.7f; val r = 0.075f + 0.012f * cs(u * 2f * PIF); o[0] = (u - 0.5f) * 0.42f; o[1] = r * cs(a); o[2] = r * sn(a) } }
        // les crins : des brindilles serrées par la corde, qui s'évasent
        for (i in 0 until 170) { val a = i * 2.399963f; val k = sqrt((i + 0.5f) / 170f); val r0 = 0.062f * k; val sp = 0.200f * k + 0.02f * rnd(i, 3); val l = 0.80f + 0.22f * rnd(i, 4) - 0.18f * k * k; val dy = cs(a); val dz = sn(a); val q = Loom.curve(5, -0.78f, 0.035f + dy * r0 * 0.7f, dz * r0 * 0.7f, -0.92f, 0.035f + dy * r0, dz * r0, -0.92f - l * 0.45f, 0.030f + dy * sp * 0.92f, dz * sp * 0.92f, -0.92f - l, 0.0f + dy * (sp * 0.80f) + 0.05f * (rnd(i, 6) - 0.6f), dz * sp * 0.80f + 0.05f * (rnd(i, 7) - 0.5f))
            flex = { x, _, _ -> ((-0.92f - x) / 0.9f).coerceIn(0f, 1f) }; shade = { x, _, _ -> lerp(0.55f, 0.35f + 0.65f * k, step01(-0.9f, -1.3f, x)) }; ink(Loom.mix(0x9C6A2E, 0xE0B469, rnd(i, 5)), Tex.WOOD, 0.4f, 0.2f); tube(q, 5, cap = false) { t -> 0.0125f * (1f - 0.55f * t) } }
        flex = null; shade = null; ink(0x6B3A1E, Tex.CLOTH, 0.12f, 0.2f); for (x in floatArrayOf(-0.84f, -0.875f, -0.91f)) at(x, 0.035f, 0f, az = 90f) { lathe(18, 0.060f, -0.019f, 0.082f, -0.010f, 0.084f, 0f, 0.082f, 0.010f, 0.060f, 0.019f) }
    }
    /** La lanterne : l'origine est son crochet. */
    val lantern = Kind("lantern", hero = true) {
        ink(0x9A6B2C, Tex.PLASTER, 0.4f, 0.62f); at(0f, -0.045f, 0f, ax = 90f) { val r = FloatArray(39); for (i in 0..12) { val a = i / 12f * 2f * PIF; r[i * 3] = 0.032f * cs(a); r[i * 3 + 1] = 0.006f * sn(a) * 0f; r[i * 3 + 2] = 0.032f * sn(a) }; tube(r, 6, cap = false) { 0.007f } }
        at(0f, -0.30f, 0f) { lathe(6, 0f, 0.232f, 0.022f, 0.225f, 0.030f, 0.205f, 0.030f, 0.205f, 0.082f, 0.165f, 0.088f, 0.150f, 0.088f, 0.150f, 0.070f, 0.146f); lathe(6, 0.066f, 0f, 0.086f, -0.004f, 0.086f, -0.024f, 0.060f, -0.034f, 0f, -0.034f); for (i in 0 until 6) { val a = i * PIF / 3f; at(sn(a) * 0.068f, 0.072f, cs(a) * 0.068f) { box(0f, 0f, 0f, 0.0065f, 0.078f, 0.0065f, 0.002f) } } }
        ink(0xFFC36A, Tex.PLASTER, 0.5f, 0.5f, glow = 0.62f); at(0f, -0.30f, 0f) { lathe(6, 0.060f, 0.002f, 0.062f, 0.146f) }
    }
    val star = Kind("charm", hero = true) { val st = FloatArray(20); for (i in 0..9) { val a = PIF / 2f + i * PIF / 5f; val r = if (i % 2 == 0) 0.050f else 0.023f; st[i * 2] = cs(a) * r; st[i * 2 + 1] = sn(a) * r }; ink(0xD9C9A0, Tex.CLOTH, 0.1f, 0.2f); box(0f, -0.055f, 0f, 0.0028f, 0.055f, 0.0028f, 0.001f); ink(0xF6C24E, Tex.PLASTER, 0.4f, 0.55f, glow = 0.05f); at(0f, -0.150f, 0f) { cutout(st, 0.013f, 0.008f) } }
    val ALL = listOf(body, head, eye, lid, hat, broom, lantern, star)
}

/** La cape : une toile de fils et de poids, simulée dans le repère qui avance avec le balai (hauteurs du monde). */
internal class Cape {
    private val p = FloatArray(NU * NV * 3); private val o = FloatArray(NU * NV * 3); private var born = false; private var lastY = 0f
    val verts: FloatBuffer = ByteBuffer.allocateDirect(MU * MV * 32).order(ByteOrder.nativeOrder()).asFloatBuffer(); private val out = FloatArray(MU * MV * 8)
    val index: ByteBuffer = ByteBuffer.allocateDirect((MU - 1) * (MV - 1) * 24).order(ByteOrder.nativeOrder()).also { b -> for (j in 0 until MV - 1) for (i in 0 until MU - 1) { val a = j * MU + i; for (k in intArrayOf(a, a + MU + 1, a + 1, a, a + MU, a + MU + 1)) b.putInt(k) }; b.position(0) }
    private val fine = FloatArray(MU * MV * 3); private val mid = FloatArray(NV * MU * 3); private val pin = FloatArray(NU * 3)
    fun reset() { born = false }

    /** [f] place un point du repère du balai dans le monde. [wind] : vitesse de l'air, vers l'arrière. */
    /** [lean] : le buste, tourné autour des hanches. */
    fun step(dt: Float, time: Float, f: Frame3, wind: Float, lean: Float = 0f) {
        val q = FloatArray(3); val lc = cs(lean); val ls = sn(lean); fun bust(x: Float, y: Float, z: Float, o: FloatArray) { val a = x + 0.17f; val b = y - 0.14f; val k = step01(0.14f, 0.60f, y); if (k > 0.99f) f.at(-0.17f + a * lc - b * ls, 0.14f + a * ls + b * lc, z, o) else { val c = cs(lean * k); val s = sn(lean * k); f.at(-0.17f + a * c - b * s, 0.14f + a * s + b * c, z, o) } }
        for (i in 0 until NU) { val a = lerp(-1f, 1f, i / (NU - 1f)); val t = a * 2.35f; bust(0.030f - 0.120f * cs(t), 0.700f - 0.075f * abs(sn(t)) - 0.02f * cs(t), 0.165f * sn(t), q); for (k in 0..2) pin[i * 3 + k] = q[k] }
        if (!born) { born = true; for (j in 0 until NV) for (i in 0 until NU) { val n = (j * NU + i) * 3; val a = lerp(-1f, 1f, i / (NU - 1f)); p[n] = pin[i * 3] - j * LV * 0.9f; p[n + 1] = pin[i * 3 + 1] - j * LV * 0.35f; p[n + 2] = pin[i * 3 + 2] + a * j * 0.045f }; p.copyInto(o) }
        // la toile suit une part des montées et des descentes : elle flotte sans se retourner sur la tête
        val dy = (f.y - lastY) * 0.62f; lastY = f.y; if (abs(dy) < 0.5f) for (n in 0 until NU * NV) { p[n * 3 + 1] += dy; o[n * 3 + 1] += dy }
        val steps = if (dt > 0.02f) 3 else 2; val h = dt / steps
        repeat(steps) {
            for (j in 0 until NV) for (i in 0 until NU) { val n = (j * NU + i) * 3; if (j == 0) { for (k in 0..2) { p[n + k] = pin[i * 3 + k]; o[n + k] = p[n + k] }; continue }
                val x = p[n]; val y = p[n + 1]; val z = p[n + 2]; val gust = sn(time * 5.2f + x * 3.4f + z * 2f) * 0.6f + sn(time * 8.7f - x * 5f + i * 0.8f) * 0.4f; val w = j / (NV - 1f)
                val ax = -wind * (1.0f + 0.25f * gust); val ay = -10.5f + (2.2f + 1.9f * w) * gust + wind * 0.10f; val az = 2.4f * w * sn(time * 4.1f + x * 2.7f + 1.3f) + 0.8f * (i / (NU - 1f) - 0.5f) * wind * 0.12f; val d = 0.982f
                p[n] = x + (x - o[n]) * d + ax * h * h; p[n + 1] = y + (y - o[n + 1]) * d + ay * h * h; p[n + 2] = z + (z - o[n + 2]) * d + az * h * h; o[n] = x; o[n + 1] = y; o[n + 2] = z }
            repeat(5) { for (j in 0 until NV) for (i in 0 until NU) { val a = j * NU + i; val wide = 0.060f + 0.062f * (j / (NV - 1f)); if (i < NU - 1) pull(a, a + 1, wide, j == 0, j == 0); if (j < NV - 1) pull(a, a + NU, LV, j == 0, false); if (j < NV - 2) far(a, a + 2 * NU, LV * 1.7f, j == 0); if (i < NU - 2) far(a, a + 2, wide * 1.65f, j == 0) } }
            // le corps, le balai : la toile reste dehors
            for (b in 0 until BODY.size / 4) { bust(BODY[b * 4], BODY[b * 4 + 1], BODY[b * 4 + 2], q); val r = BODY[b * 4 + 3]; for (n in NU until NU * NV) { val x = p[n * 3] - q[0]; val y = p[n * 3 + 1] - q[1]; val z = p[n * 3 + 2] - q[2]; val l = x * x + y * y + z * z; if (l < r * r && l > 1e-6f) { val k = r / sqrt(l); p[n * 3] = q[0] + x * k; p[n * 3 + 1] = q[1] + y * k; p[n * 3 + 2] = q[2] + z * k } } }
        }
        mesh()
    }
    private fun pull(a: Int, b: Int, l: Float, fa: Boolean, fb: Boolean) { val i = a * 3; val j = b * 3; val x = p[j] - p[i]; val y = p[j + 1] - p[i + 1]; val z = p[j + 2] - p[i + 2]; val d = sqrt(x * x + y * y + z * z).coerceAtLeast(1e-5f); val k = (d - l) / d; if (fa && fb) return; val wa = if (fa) 0f else if (fb) 1f else 0.5f; val wb = 1f - wa; p[i] += x * k * wa; p[i + 1] += y * k * wa; p[i + 2] += z * k * wa; p[j] -= x * k * wb; p[j + 1] -= y * k * wb; p[j + 2] -= z * k * wb }
    /** Raideur : deux points éloignés ne se rapprochent pas trop. */
    private fun far(a: Int, b: Int, l: Float, fa: Boolean) { val i = a * 3; val j = b * 3; val x = p[j] - p[i]; val y = p[j + 1] - p[i + 1]; val z = p[j + 2] - p[i + 2]; val d = sqrt(x * x + y * y + z * z).coerceAtLeast(1e-5f); if (d >= l) return; val k = (d - l) / d * 0.35f; val wa = if (fa) 0f else 0.5f; val wb = 1f - wa; p[i] += x * k * wa; p[i + 1] += y * k * wa; p[i + 2] += z * k * wa; p[j] -= x * k * wb; p[j + 1] -= y * k * wb; p[j + 2] -= z * k * wb }

    private fun cr(a: Float, b: Float, c: Float, d: Float, u: Float) = 0.5f * (2f * b + (c - a) * u + (2f * a - 5f * b + 4f * c - d) * u * u + (3f * b - a - 3f * c + d) * u * u * u)
    /** Maille fine : une courbe douce passe par les points simulés. */
    private fun mesh() {
        for (j in 0 until NV) for (i in 0 until MU) { val t = i * (NU - 1f) / (MU - 1f); val a = min(NU - 2, t.toInt()); val u = t - a; for (k in 0..2) mid[(j * MU + i) * 3 + k] = cr(p[(j * NU + max(0, a - 1)) * 3 + k], p[(j * NU + a) * 3 + k], p[(j * NU + a + 1) * 3 + k], p[(j * NU + min(NU - 1, a + 2)) * 3 + k], u) }
        for (j in 0 until MV) { val t = j * (NV - 1f) / (MV - 1f); val a = min(NV - 2, t.toInt()); val u = t - a; for (i in 0 until MU) for (k in 0..2) fine[(j * MU + i) * 3 + k] = cr(mid[(max(0, a - 1) * MU + i) * 3 + k], mid[(a * MU + i) * 3 + k], mid[((a + 1) * MU + i) * 3 + k], mid[(min(NV - 1, a + 2) * MU + i) * 3 + k], u) }
        for (j in 0 until MV) for (i in 0 until MU) { val n = j * MU + i; val l = (j * MU + max(0, i - 1)) * 3; val r = (j * MU + min(MU - 1, i + 1)) * 3; val t = (max(0, j - 1) * MU + i) * 3; val b = (min(MV - 1, j + 1) * MU + i) * 3; val ux = fine[r] - fine[l]; val uy = fine[r + 1] - fine[l + 1]; val uz = fine[r + 2] - fine[l + 2]; val vx = fine[b] - fine[t]; val vy = fine[b + 1] - fine[t + 1]; val vz = fine[b + 2] - fine[t + 2]
            val nx = uy * vz - uz * vy; val ny = uz * vx - ux * vz; val nz = ux * vy - uy * vx; val q = 1f / sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-9f); val e = n * 8; for (k in 0..2) out[e + k] = fine[n * 3 + k]; out[e + 3] = -nx * q; out[e + 4] = -ny * q; out[e + 5] = -nz * q; out[e + 6] = i / (MU - 1f) * 2f; out[e + 7] = j / (MV - 1f) * 2f }
        verts.position(0); verts.put(out).position(0)
    }
    companion object { const val NU = 13; const val NV = 14; const val MU = 37; const val MV = 40; const val LV = 0.092f
        /** Le dos, les épaules, la croupe et le manche : boules (place, rayon) dans le repère du balai. */
        private val BODY = floatArrayOf(-0.03f, 0.56f, 0f, 0.165f, -0.10f, 0.40f, 0f, 0.185f, -0.18f, 0.22f, 0f, 0.20f, -0.01f, 0.60f, 0.13f, 0.10f, -0.01f, 0.60f, -0.13f, 0.10f, -0.42f, 0.05f, 0f, 0.09f, -0.62f, 0.05f, 0f, 0.09f, -0.80f, 0.05f, 0f, 0.10f, -1.0f, 0.04f, 0f, 0.13f, -1.2f, 0.03f, 0f, 0.18f, 0.09f, 0.95f, 0f, 0.215f) }
}

/** Un repère : place et rotation. */
internal class Frame3 {
    var x = 0f; var y = 0f; var z = 0f; val q = floatArrayOf(0f, 0f, 0f, 1f); var s = 1f
    fun at(px: Float, py: Float, pz: Float, o: FloatArray) { turn(q, px * s, py * s, pz * s, o); o[0] += x; o[1] += y; o[2] += z }
    /** Le repère d'une pièce posée en ([px], [py], [pz]) et tournée de [r] dans celui-ci. */
    fun child(px: Float, py: Float, pz: Float, r: FloatArray, o: Frame3, t: FloatArray) { at(px, py, pz, t); o.x = t[0]; o.y = t[1]; o.z = t[2]; o.s = s; mulQ(q, r, o.q) }
    companion object {
        fun turn(q: FloatArray, x: Float, y: Float, z: Float, o: FloatArray) { val cx = q[1] * z - q[2] * y + q[3] * x; val cy = q[2] * x - q[0] * z + q[3] * y; val cz = q[0] * y - q[1] * x + q[3] * z; o[0] = x + 2f * (q[1] * cz - q[2] * cy); o[1] = y + 2f * (q[2] * cx - q[0] * cz); o[2] = z + 2f * (q[0] * cy - q[1] * cx) }
        fun mulQ(a: FloatArray, b: FloatArray, o: FloatArray) { val x = a[3] * b[0] + a[0] * b[3] + a[1] * b[2] - a[2] * b[1]; val y = a[3] * b[1] - a[0] * b[2] + a[1] * b[3] + a[2] * b[0]; val z = a[3] * b[2] + a[0] * b[1] - a[1] * b[0] + a[2] * b[3]; val w = a[3] * b[3] - a[0] * b[0] - a[1] * b[1] - a[2] * b[2]; o[0] = x; o[1] = y; o[2] = z; o[3] = w }
        /** Lacet (y), puis tangage (z : le nez se lève), puis roulis (x). */
        fun euler(yaw: Float, pitch: Float, roll: Float, o: FloatArray) { val a = sn(yaw / 2f); val b = cs(yaw / 2f); val c = sn(pitch / 2f); val d = cs(pitch / 2f); val e = sn(roll / 2f); val f = cs(roll / 2f); val qx = a * c; val qy = a * d; val qz = b * c; val qw = b * d; o[0] = qw * e + qx * f; o[1] = qy * f + qz * e; o[2] = qz * f - qy * e; o[3] = qw * f - qx * e }
    }
}

/** Le sorcier en vol : ce que le mouvement fait à son corps, à son chapeau, à sa cape et à sa lanterne. */
internal class Rider {
    val frame = Frame3(); val cape = Cape(); private val a = Frame3(); private val b = Frame3(); private val q = FloatArray(4); private val t = FloatArray(3)
    private var hatA = 0f; private var hatV = 0f; private var hatB = 0f; private var hatW = 0f; private var swing = 0f; private var swingV = 0f; private var charm = 0f; private var charmV = 0f; private var nod = 0f; private var gaze = 0f; private var gazeTo = 0f; private var gazeT = 0f; private var blink = 0f; private var nextBlink = 1.4f; private var lastVy = 0f; private var pitchNow = 0f; private var time = 0f
    /** Tête tournée vers nous (0..1), et joie : le regard s'éclaire. */
    var facing = 0.35f; var spin = 0f; var yaw = 0f; var roll = 0f
    val lamp = FloatArray(3)
    /** Où est la prochaine étoile, vue de la tête (angle), et combien elle l'attire (0..1). */
    var starUp = 0f; var starPull = 0f
    private var lean = 0f; private var leanV = 0f; private val leg = FloatArray(2); private val legV = FloatArray(2); private var look = 0f; private var lookUp = 0f; private val still = Frame3()

    fun reset() { cape.reset(); hatA = 0f; hatV = 0f; swing = 0f; swingV = 0f; lean = 0f; leanV = 0f; leg.fill(0f); legV.fill(0f) }
    /** [x], [y] : la selle ; [vy] : vitesse verticale ; [pitch] : assiette ; [speed] : vitesse d'avance ; [size] : taille du balai. */
    fun step(dt: Float, x: Float, y: Float, z: Float, vy: Float, pitch: Float, speed: Float, size: Float) {
        time += dt; frame.x = 0f; frame.y = y; frame.z = z; frame.s = size; Frame3.euler(yaw, pitch, roll + spin, frame.q); val ay = if (dt > 0f) ((vy - lastVy) / dt).coerceIn(-30f, 30f) else 0f; lastVy = vy; pitchNow = pitch
        // chapeau : la pointe traîne derrière, monte quand on tombe
        val want = 0.16f + speed * 0.012f - vy * 0.055f; hatV += ((want - hatA) * 95f - hatV * 7.5f - ay * 0.22f) * dt; hatA += hatV * dt; hatW += ((0.10f * sn(time * 3.1f) - hatB) * 60f - hatW * 5f) * dt; hatB += hatW * dt
        swingV += ((-speed * 0.045f - pitch * 0.4f - swing) * 60f - swingV * 2.6f - ay * 0.35f) * dt; swing += swingV * dt; swing = swing.coerceIn(-1.2f, 1.2f); charmV += ((-0.5f - swing * 0.3f - charm) * 80f - charmV * 2.0f - ay * 0.6f) * dt; charm += charmV * dt; charm = charm.coerceIn(-1.7f, 1.7f)
        nod += ((pitch * 0.55f) - nod) * min(1f, dt * 9f); gazeT -= dt; if (gazeT < 0f) { gazeT = 0.8f + 2.2f * rnd((time * 100).toInt(), 3); gazeTo = (rnd((time * 100).toInt(), 5) - 0.5f) * 0.5f }; gaze += (gazeTo - gaze) * min(1f, dt * 14f); nextBlink -= dt; if (nextBlink < 0f) { blink = 1f; nextBlink = 1.6f + 3f * rnd((time * 90).toInt(), 8) }; blink = max(0f, blink - dt * 5.5f)
        // le buste part en arrière quand on grimpe, se couche sur le manche quand on plonge ; les jambes traînent, chacune à sa façon
        val to = (vy * (if (vy > 0f) 0.075f else 0.105f) - 0.05f - speed * 0.006f).coerceIn(-0.52f, 0.34f) + 0.035f * sn(time * 1.6f); leanV += ((to - lean) * 70f - leanV * 11f - ay * 0.10f) * dt; lean = (lean + leanV * dt).coerceIn(-0.62f, 0.44f)
        for (g in 0..1) { val rest = (-0.10f - speed * 0.045f - pitch * 0.45f + vy * 0.045f + 0.07f * sn(time * (2.3f + 0.5f * g) + g * 2f)).coerceIn(-0.95f, 0.30f); legV[g] += ((rest - leg[g]) * (55f - 14f * g) - legV[g] * (5.2f + g) + ay * 0.20f) * dt; leg[g] = (leg[g] + legV[g] * dt).coerceIn(-1.1f, 0.45f) }
        look += (starPull - look) * min(1f, dt * 5f); lookUp += (starUp - lookUp) * min(1f, dt * 6f)
        cape.step(dt, time, frame, 1.6f + speed * 1.15f + max(0f, -vy) * 0.5f, lean)
        // le monde avance : la cape est calculée autour de x = 0, on la replace ensuite
        frame.x = x; val v = cape.verts; for (i in 0 until Cape.MU * Cape.MV) v.put(i * 8, v.get(i * 8) + x)
    }
    fun emit(s: Shot, tint: Int = 0xFFFFFF) {
        fun put(k: Kind, f: Frame3, g: Float = 0f) = s.put(k, f.x, f.y, f.z, f.s, f.q[0], f.q[1], f.q[2], f.q[3], tint, glow = g, phase = 0f)
        s.cape = cape; s.pose[0] = lean; s.pose[1] = leg[0]; s.pose[2] = leg[1]; put(Hero.body, frame); put(Hero.broom, frame); s.tail[0] = -0.10f * (swing + 0.3f); s.tail[1] = 0.02f * sn(time * 2.3f)
        // la tête garde l'horizon et se tourne un peu vers nous
        val fc = facing * (1f - 0.45f * look); Frame3.euler(-fc * 1.15f, lerp(-nod + 0.05f + 0.03f * sn(time * 1.7f), lookUp - pitchNow, 0.75f * look), 0.05f * sn(time * 1.3f) - fc * 0.10f, q); val lc = cs(lean); val ls = sn(lean); frame.child(-0.17f + 0.25f * lc - 0.575f * ls, 0.14f + 0.25f * ls + 0.575f * lc, 0f, q, a, t); put(Hero.head, a)
        for (g in intArrayOf(-1, 1)) { Frame3.euler(-g * 0.30f - gaze - facing * 0.18f, 0.03f, 0f, q); a.child(0.196f, 0.232f, 0.090f * g, q, b, t); put(Hero.eye, b)
            val c = blink.let { if (it > 0.5f) (1f - it) * 2f else it * 2f }; Frame3.euler(-g * 0.34f, -(lerp(0.42f, 1.62f, c) - 1.05f) + 0.0f, 0f, q); val l = FloatArray(4); Frame3.euler(0f, 0.62f - 1.35f * c, 0f, l); val m = FloatArray(4); Frame3.euler(-g * 0.34f, 0f, 0f, q); Frame3.mulQ(q, l, m); a.child(0.194f, 0.232f, 0.090f * g, m, b, t); put(Hero.lid, b) }
        Frame3.euler(0f, 0.20f, 0.06f, q); a.child(-0.015f, 0.395f, 0f, q, b, t); put(Hero.hat, b); s.hat[0] = hatA; s.hat[1] = hatB; s.hat[2] = 0f; s.hat[3] = 0f
        // l'étoile pend au bout du croissant : on refait le pli du chapeau pour la trouver
        run { val px = 0.09f; val py = 1.0f; val c = cs(hatA); val d = sn(hatA); val x = px * c - py * d; var y = px * d + py * c; val z = y * sn(hatB); y *= cs(hatB); Frame3.euler(0f, 0f, 0f, q); b.child(x, y, z, q, a, t); val r = FloatArray(4); Frame3.euler(0f, charm * 0.8f, 0f, r); r.copyInto(a.q); put(Hero.star, a) }
        // la lanterne reste d'aplomb, balancée par le vol
        frame.at(1.315f, 0.215f, 0.01f, t); a.x = t[0]; a.y = t[1]; a.z = t[2]; a.s = frame.s; Frame3.euler(yaw, swing * 0.75f, 0.12f * sn(time * 2.1f), a.q); val f = 1f + 0.06f * sn(time * 11f) + 0.05f * sn(time * 17.3f); put(Hero.lantern, a, f - 1f); a.at(0f, -0.23f, 0f, t); t.copyInto(lamp); s.glowAt[0] = t[0]; s.glowAt[1] = t[1]; s.glowAt[2] = t[2]
    }
}
