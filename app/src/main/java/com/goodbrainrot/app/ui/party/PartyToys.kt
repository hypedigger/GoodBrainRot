package com.goodbrainrot.app.ui.party

import com.goodbrainrot.app.ui.mascot.MascotGeo.len2
import com.goodbrainrot.app.ui.mascot.MascotGeo.smooth
import com.goodbrainrot.app.ui.clay.Toy
import com.goodbrainrot.app.ui.clay.clay
import com.goodbrainrot.app.ui.clay.palette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Les objets de la fête, modelés par le calcul. */
internal object PartyToys {
    private const val TAU = 2f * PI.toFloat()
    /** Dessus du gâteau, au-dessus de son socle. */
    const val CAKE_TOP = 0.83f

    val CAKE = Toy("party_cake") {
        clay(0.030f) {
            cyl(0, 0f, 0.035f, 0f, 0.46f, 0.035f, 0.02f, top = 0.22f); cyl(0, 0f, 0.10f, 0f, 0.20f, 0.06f, 0.02f, blend = 0.04f)
            cyl(0, 0f, 0.165f, 0f, 1.00f, 0.030f, 0.028f, blend = 0.04f); ring(0, 0f, 0.19f, 0f, 0.97f, 0.032f, blend = 0.02f)
            cyl(1, 0f, 0.32f, 0f, 0.76f, 0.125f, 0.05f)
            for (k in 0 until 20) { val a = k * TAU / 20; ball(2, 0.745f * cos(a), 0.455f, 0.745f * sin(a), 0.085f, 0.062f, 0.085f, blend = 0.03f) }
            cyl(2, 0f, 0.455f, 0f, 0.74f, 0.045f, 0.03f, blend = 0.03f)
            cyl(1, 0f, 0.58f, 0f, 0.75f, 0.11f, 0.05f)
            // le glaçage : une nappe épaisse qui coule plus ou moins bas
            cyl(3, 0f, 0.745f, 0f, 0.80f, 0.075f, 0.07f)
            for (k in 0 until 15) { val a = k * TAU / 15 + 0.1f; val l = 0.07f + 0.13f * abs(sin(k * 2.3f)); rod(3, 0.755f * cos(a), 0.73f, 0.755f * sin(a), 0.775f * cos(a), 0.70f - l, 0.775f * sin(a), 0.062f, 0.070f, blend = 0.055f) }
            // la couronne : une fraise ronde, un chou de crème, et ainsi de suite
            for (k in 0 until 16) { val a = k * TAU / 16; val x = 0.655f * cos(a); val z = 0.655f * sin(a)
                if (k % 2 == 0) ball(4, x, 0.885f, z, 0.088f) else { ball(2, x, 0.850f, z, 0.092f, 0.060f, 0.092f, blend = 0.03f); ball(2, x, 0.905f, z, 0.050f, 0.055f, 0.050f, blend = 0.04f) } }
        }
    }
    val CAKE_PAL = palette(0xF6F2FA to 1.3f, 0xE9B26A to 0.35f, 0xFFF9F0 to 0.75f, 0xFF9CC0 to 1.25f, 0xE8274B to 1.7f)

    val CANDLE = Toy("party_candle") {
        clay(0.0150f) {
            for (k in 0 until 6) cyl(k % 2, 0f, 0.035f + k * 0.058f, 0f, 0.050f, 0.034f, 0.010f, roll = 0.32f, blend = 0.004f)
            rod(2, 0f, 0.34f, 0f, 0.004f, 0.415f, 0f, 0.0125f)
        }
    }
    val CANDLE_PALS = listOf(0xFF5C8A, 0x4FA8F5, 0xFFC02E, 0x56C77A, 0xA777F0).map { palette(it to 0.9f, 0xFFFFFF to 0.9f, 0x4A3A44 to 0.1f) }
    const val WICK = 0.43f

    val BALLOON = Toy("party_balloon") {
        clay(0.050f) {
            form(0, 0f, 0f, 0f, 0.62f, 0.76f, 0.62f) { x, y, z ->
                val t = (y / 0.72f).coerceIn(-1f, 1f); val r = 0.60f * kotlin.math.sqrt(max(0f, 1f - t * t)) * (if (t < 0f) 1f - 0.22f * t * t else 1f)
                (len2(x, z) - r) * (0.55f + 0.45f * (1f - abs(t))) .let { if (abs(y) > 0.72f) max(it, 0.8f * (abs(y) - 0.72f) + 0.3f * len2(x, z)) else it }
            }
            cyl(0, 0f, -0.77f, 0f, 0.085f, 0.055f, 0.02f, top = 0.03f, blend = 0.05f)
        }
    }
    val FLAG = Toy("party_flag") {
        clay(0.030f) {
            form(0, 0f, -0.30f, 0f, 0.30f, 0.34f, 0.04f) { x, y, z ->
                val half = 0.27f * ((y + 0.30f) / 0.60f).coerceIn(0f, 1f); val e = max(abs(x) - half, abs(y) - 0.29f) * 0.90f
                val a = max(e, 0f); val b = max(abs(z) - 0.008f, 0f); len2(a, b) + minOf(max(e, abs(z) - 0.008f), 0f) - 0.020f
            }
            rod(1, -0.33f, 0f, 0f, 0.33f, 0f, 0f, 0.030f)
        }
    }
    val BOX = Toy("party_box") {
        clay(0.040f) { box(0, 0f, 0.40f, 0f, 0.46f, 0.40f, 0.46f, 0.05f); box(1, 0f, 0.40f, 0f, 0.105f, 0.41f, 0.475f, 0.02f); box(1, 0f, 0.40f, 0f, 0.475f, 0.41f, 0.105f, 0.02f)
            box(2, 0f, 0.80f, 0f, 0.38f, 0.10f, 0.38f, 0.02f, cut = true) }
    }
    val LID = Toy("party_lid") {
        clay(0.034f) {
            box(0, 0f, 0.07f, 0f, 0.52f, 0.075f, 0.52f, 0.05f); box(1, 0f, 0.075f, 0f, 0.105f, 0.085f, 0.535f, 0.02f); box(1, 0f, 0.075f, 0f, 0.535f, 0.085f, 0.105f, 0.02f)
            for (s in intArrayOf(-1, 1)) { form(1, s * 0.20f, 0.28f, 0f, 0.24f, 0.17f, 0.09f, roll = s * 0.45f) { x, y, z -> val a = len2(x / 1.45f, y) - 0.105f; len2(a, max(abs(z) - 0.055f, 0f)) - 0.030f }
                rod(1, 0f, 0.20f, 0.04f, s * 0.26f, 0.175f, 0.24f, 0.045f, 0.055f) }
            ball(1, 0f, 0.235f, 0f, 0.085f, 0.075f, 0.085f)
        }
    }
    val GIFT_PALS = listOf(palette(0xFFD9C2 to 0.5f, 0xF0527E to 1.3f, 0x8E4A5A to 0.1f), palette(0x8ED6D0 to 0.6f, 0xFFF6E6 to 1.2f, 0x3E6E6C to 0.1f), palette(0xB99AF2 to 0.6f, 0xFFD24D to 1.4f, 0x5B4592 to 0.1f))

    val STEP = Toy("party_step") { clay(0.055f) { cyl(0, 0f, 0.105f, 0f, 1.42f, 0.105f, 0.07f); ring(1, 0f, 0.195f, 0f, 1.33f, 0.045f, blend = 0.02f) } }
    val STEP_PAL = palette(0xFF9DB6 to 0.9f, 0xFFF2F4 to 1.2f)

    val COLORS = intArrayOf(0xFF6B8B, 0xFFA24A, 0xFFD23F, 0x5ED3A0, 0x58B4FF, 0xB486FF)
    val BALLOON_PALS = COLORS.map { palette(it to 1.9f) }
    val FLAG_PALS = COLORS.map { palette(it to 0.45f, 0xFFF7EC to 0.6f) }
    val ALL = listOf(CAKE, CANDLE, BALLOON, FLAG, BOX, LID, STEP)
    /** Douceur de départ et d'arrivée. */
    fun ease(x: Float) = smooth(x)
}
