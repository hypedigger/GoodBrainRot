package com.goodbrainrot.app.ui.lab

import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.max

/** Les objets de « flotte ou coule ». Chaque chose est posée sur y = 0. */
internal object TankProps {
    private fun lz(f: Shaper.() -> Unit) = lazy(LazyThreadSafetyMode.SYNCHRONIZED) { shape(f) }
    /** L'aquarium : demi-largeur [w], demi-profondeur [d], hauteur [h], niveau de l'eau [full]. */
    class Tank(val w: Float, val d: Float, val h: Float, val full: Float) {
        val stand by lz { look(0x8A5A34, Mat.WOOD, 0.45f, bump = 0.5f, tile = 0.6f); keep { move(0f, 0.045f, 0f); box(2 * w + 0.24f, 0.09f, 2 * d + 0.24f, 0.03f) }; look(0xC2B28E, Mat.DUST, 0.9f, bump = 0.35f, tile = 1.6f); keep { move(0f, 0.103f, 0f); box(2 * w - 0.02f, 0.026f, 2 * d - 0.02f, 0.004f) } }
        val glass by lz { look(0xEFFAF8, Mat.DUST, 0.05f, bump = 0f); val t = 0.035f; for (s in intArrayOf(-1, 1)) { keep { move(0f, FLOOR - 0.02f + (h - FLOOR) / 2, s * d); box(2 * w + t, h - FLOOR, t, 0.010f) }; keep { move(s * w, FLOOR - 0.02f + (h - FLOOR) / 2, 0f); box(t, h - FLOOR, 2 * d - t - 0.004f, 0.010f) } } }
    }
    const val FLOOR = 0.13f; val TALL = Tank(1.80f, 0.86f, 1.88f, 1.40f); val LOW = Tank(1.70f, 0.80f, 1.52f, 1.12f)
    /** L'eau : une boîte de côté 2, mise à ses mesures par la carte graphique ; le dessus est assez fin pour onduler. */
    val water by lz { look(0xFFFFFF, Mat.DUST, 0.05f, bump = 0f); sheet(72, 32) { u, v, o -> o[0] = 2 * u - 1; o[1] = 1f; o[2] = 2 * v - 1; o[3] = 1f; o[4] = 0f }
        for (k in 0..3) sheet(72, 1) { u, v, o -> val a = 2 * u - 1; o[0] = if (k == 0) a else if (k == 1) -a else if (k == 2) 1f else -1f; o[2] = if (k == 0) 1f else if (k == 1) -1f else if (k == 2) -a else a; o[1] = v; o[3] = 0f; o[4] = 0f } }

    val block by lz { look(0xD9A566, Mat.WOOD, 0.55f, bump = 0.55f, tile = 1.0f); keep { move(0f, 0.13f, 0f); box(0.62f, 0.26f, 0.36f, 0.035f) } }
    val cork by lz { look(0xC2945F, Mat.ROCK, 0.92f, bump = 0.55f, tile = 3f); lathe(0f, 0f, 0.128f, 0f, 0.138f, 0.014f, 0.158f, 0.31f, 0.146f, 0.33f, 0f, 0.333f, seg = 40) }
    val apple by lz {
        look(0xA8231C, Mat.DUST, 0.34f, bump = 0.10f, tile = 1.2f); paint = { x, y, z -> val a = kotlin.math.atan2(x, z); val s = noise(a * 9f, y * 3f, 5) * 0.5f + 0.5f; val top = ss(0.12f, 0.02f, hypot(x, z)) * ss(0.30f, 0.36f, y); blend(blend(0x8E1416, 0xB8502A, ss(0.55f, 0.95f, s) * 0.75f + 0.55f * ss(0.4f, 1f, noise(a * 1.3f, y * 2f, 8) * 0.5f + 0.5f)), 0x9A9A3C, top) }
        ao = { x, y, z -> val r = hypot(x, z); if (r < 0.10f) 0.5f + 5f * r else 1f }; val five = { a: Float, y: Float -> 1f + 0.022f * cs(a * 5) * ss(0.30f, 0.0f, y) }
        lathe(0f, 0.055f, 0.03f, 0.035f, 0.07f, 0.008f, 0.12f, 0f, 0.17f, 0.018f, 0.215f, 0.075f, 0.245f, 0.16f, 0.255f, 0.25f, 0.240f, 0.33f, 0.205f, 0.395f, 0.150f, 0.430f, 0.095f, 0.428f, 0.050f, 0.400f, 0.022f, 0.360f, 0f, 0.350f, seg = 72, wob = five); ao = null
        look(0x5B3B22, Mat.WOOD, 0.8f, bump = 0.5f, tile = 2f); tube(floatArrayOf(0f, 0.34f, 0f, 0.004f, 0.43f, 0f, 0.02f, 0.50f, 0.004f, 0.045f, 0.56f, 0.008f), 10, 18) { 0.013f + 0.007f * it * it }
    }
    val pebble by lz { crease = -1f; look(0x8C8983, Mat.CLAY, 0.72f, bump = 0.4f, tile = 1.4f); paint = { x, y, z -> val v = fbm(x * 7 + 3, z * 7 + y * 5, 4, 9); val band = ss(0.035f, 0.02f, kotlin.math.abs(x * 0.7f + y * 0.6f - 0.16f + 0.02f * noise(z * 9, x * 5, 2))); blend(blend(0x4E4D4C, 0x736E67, sat(0.5f + v)), 0xB9B3A6, band * 0.8f) }; keep { move(0f, 0.17f, 0f); ball(0.29f, 0.17f, 0.215f, 44) { x, y, z -> 1f + 0.10f * noise(x * 1.7f + 4, z * 1.9f + y * 1.4f, 6) } } }
    val marble by lz { crease = -1f; look(0xFFFFFF, Mat.DUST, 0.12f, bump = 0f); paint = { x, y, z -> val s = sn(x * 14f + noise(y * 9, z * 9, 3) * 2.2f + y * 8f); blend(0xFFFFFF, 0xC9C9C9, ss(0.3f, 0.75f, s)) }; keep { move(0f, 0.135f, 0f); ball(0.135f, 0.135f, 0.135f, 36) } }
    /** La même pâte à modeler, en boule ou en bateau (creux). Des traces de doigts sur les deux. */
    private fun Shaper.dough() { crease = -1f; look(0xD8663A, Mat.CLAY, 0.72f, bump = 0.45f, tile = 1.1f) }
    val lump by lz { dough(); keep { move(0f, 0.245f, 0f); ball(0.255f, 0.245f, 0.255f, 48) { x, y, z -> 1f + 0.05f * noise(x * 2.1f, z * 2.3f + y * 1.8f, 11) - 0.05f * ss(0.45f, 0.1f, hypot(x - 0.5f, y - 0.55f)) - 0.045f * ss(0.4f, 0.1f, hypot(x + 0.45f, z - 0.7f)) } } }
    const val LONG = 1.50f; const val WIDE = 0.40f; const val RIM = 0.36f
    val hull by lz {
        dough(); val p = floatArrayOf(0f, 0f, 0.14f, 0.002f, 0.24f, 0.030f, 0.32f, 0.10f, 0.375f, 0.20f, WIDE, 0.31f, 0.402f, 0.350f, 0.385f, 0.368f, 0.362f, 0.355f, 0.350f, 0.31f, 0.325f, 0.20f, 0.27f, 0.12f, 0.18f, 0.075f, 0f, 0.065f); val n = p.size / 2 - 1
        ao = { x, y, z -> val d = hypot(x / LONG, z); if (y > 0.05f && d < 0.345f) 0.50f + 0.45f * ss(0.06f, 0.34f, y) else 1f }
        sheet(72, n) { u, v, o -> val k = (v * n + 0.5f).toInt(); val a = u * TAU; val pinch = 1f + 0.10f * Math.pow(max(0f, sn(a)).toDouble(), 6.0).toFloat(); val b = 1f + 0.022f * noise(cs(a) * 3f + 7, sn(a) * 3f + k * 0.35f, 4); o[0] = sn(a) * p[2 * k] * LONG * pinch * b; o[1] = p[2 * k + 1] * (1f + (if (k in 4..10) 0.05f * noise(cs(a) * 2.4f, sn(a) * 2.4f, 9) + 0.12f * (pinch - 1f) * 5f else 0f)); o[2] = cs(a) * p[2 * k] * b; o[3] = u * 3f; o[4] = k * 0.11f }
    }
    /** Le couvercle invisible du creux : l'eau de l'aquarium ne se voit pas dans le bateau. */
    val lid by lz { look(0xFFFFFF, Mat.DUST, 1f); val n = 40; val c = point(0f, 0.335f, 0f, 0f, 0f); val b = here; for (k in 0..n) { val a = k * TAU / n; val pinch = 1f + 0.10f * Math.pow(max(0f, sn(a)).toDouble(), 6.0).toFloat(); point(sn(a) * 0.362f * LONG * pinch, 0.335f, cs(a) * 0.362f, 0f, 0f) }; for (k in 0 until n) tri(c, b + k, b + k + 1); done() }
    /** Une miniature pour l'étagère : une coupe d'eau et un petit bateau. */
    val bowl by lz { look(0xEFFAFA, Mat.DUST, 0.05f, bump = 0f); lathe(0.0000f, 0.0000f, 0.1200f, 0.0000f, 0.1552f, 0.0022f, 0.1852f, 0.0087f, 0.2127f, 0.0194f, 0.2379f, 0.0342f, 0.2607f, 0.0527f, 0.2810f, 0.0747f, 0.2986f, 0.0998f, 0.3133f, 0.1275f, 0.3249f, 0.1574f, 0.3332f, 0.1890f, 0.3383f, 0.2217f, 0.3400f, 0.2550f, 0.3410f, 0.2680f, 0.3360f, 0.2770f, 0.3280f, 0.2770f, 0.3230f, 0.2680f, 0.3214f, 0.2289f, 0.3168f, 0.1984f, 0.3090f, 0.1689f, 0.2984f, 0.1410f, 0.2848f, 0.1151f, 0.2686f, 0.0917f, 0.2499f, 0.0712f, 0.2288f, 0.0539f, 0.2055f, 0.0401f, 0.1801f, 0.0301f, 0.1525f, 0.0240f, 0.1200f, 0.0220f, 0.0000f, 0.0220f, seg = 72) }
    val sip by lz { look(0xFFFFFF, Mat.DUST, 0.05f, bump = 0f); lathe(0.0000f, 0.0260f, 0.1000f, 0.0260f, 0.1517f, 0.0280f, 0.1787f, 0.0341f, 0.2034f, 0.0441f, 0.2261f, 0.0579f, 0.2467f, 0.0752f, 0.2649f, 0.0957f, 0.2808f, 0.1191f, 0.2940f, 0.1450f, 0.3044f, 0.1729f, 0.3124f, 0.1900f, 0.0000f, 0.1900f, seg = 72) }
    fun warm() { TALL.stand; TALL.glass; LOW.stand; LOW.glass; water; block; cork; apple; pebble; marble; lump; hull; lid; bowl; sip }
}
