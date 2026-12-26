package com.goodbrainrot.app.ui.concert

import com.goodbrainrot.app.ui.forest.BARK
import com.goodbrainrot.app.ui.forest.CLOTH
import com.goodbrainrot.app.ui.forest.LEAF
import com.goodbrainrot.app.ui.forest.MOSS
import com.goodbrainrot.app.ui.forest.SMOOTH
import com.goodbrainrot.app.ui.forest.WOOD
import com.goodbrainrot.app.ui.forest.rope
import com.goodbrainrot.app.ui.forest.wild
import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.garden.SN
import com.goodbrainrot.app.ui.garden.sstep
import com.goodbrainrot.app.ui.toy.brick
import com.goodbrainrot.app.ui.toy.drum
import com.goodbrainrot.app.ui.toy.paint
import com.goodbrainrot.app.ui.toy.paintMix
import com.goodbrainrot.app.ui.toy.pebble
import com.goodbrainrot.app.ui.toy.rgb
import com.goodbrainrot.app.ui.toy.smoothProfile
import com.goodbrainrot.app.ui.toy.turned
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

private const val TAU = 6.2831853f

/**
 * Les instruments de la clairière, faits comme le reste de la forêt : bois veiné, peaux tendues, corde, laiton patiné. Le fil du bois
 * court le long de l'axe y du maillage ; ce qui est couché (touches, tablettes, manche) est tourné par sa matrice.
 */
internal class ConcertInstruments(private val b: MB) {
    private fun take(block: MB.() -> Unit): SMesh { b.clear(); b.block(); return b.build() }

    companion object {
        private val WALNUT = rgb(0x6E4128); private val HONEY = rgb(0xA8703A); private val SPRUCE = rgb(0xE2B26C); private val EBONY = rgb(0x2B211F); private val BONE = rgb(0xEADFC8)
        private val BRASS = rgb(0xB0833A); private val SKIN = rgb(0xD8C6A2); private val CORD = rgb(0xCDB48A); private val CHERRY = rgb(0x8A3A28); private val MAPLE = rgb(0xD9A866)
        private fun sq(v: Float) = (if (v < 0f) -1f else 1f) * sqrt(sqrt(abs(v)))
    }

    /** Caisse d'un instrument à cordes : silhouette (y, demi-largeur), épaisseur ; table claire bordée d'un filet, dos et éclisses sombres. */
    private fun MB.corpus(ys: FloatArray, ws: FloatArray, deep: Float, arch: Float, side: FloatArray, front: FloatArray, burst: FloatArray, line: FloatArray, gloss: Float) {
        val (y, w) = smoothProfile(ys, ws, 44); val rows = y.size; val seg = 48; val cols = seg + 1; val p = FloatArray(rows * cols * 3); val ref = FloatArray(p.size); val cl = FloatArray(rows * cols * 4); val top = ws.max(); val mid = (ys.first() + ys.last()) * 0.5f; val span = (ys.last() - ys.first()) * 0.5f
        for (i in 0 until rows) for (j in 0..seg) { val a = TAU * j / seg; val c = cos(a); val s = sin(a); val k = i * cols + j; val fill = sqrt((w[i] / top).coerceIn(0f, 1f)); val e = abs(sq(c))
            p[k * 3] = sq(c) * w[i]; p[k * 3 + 1] = y[i]; p[k * 3 + 2] = sq(s) * (deep + arch * (1f - e * e)) * (0.55f + 0.45f * fill); ref[k * 3] = c; ref[k * 3 + 1] = (y[i] - mid) * 0.6f; ref[k * 3 + 2] = s
            val f = sstep(0.42f, 0.55f, s); val r = max(e, 0.62f + 0.38f * sstep(0.80f, 1f, abs(y[i] - mid) / span)); val edge = sstep(0.62f, 0.98f, r); val rim = f * (1f - sstep(0.55f, 0.72f, s))
            for (q in 0..2) { val t = front[q] + (burst[q] - front[q]) * edge; val u = side[q] + (t - side[q]) * f; cl[k * 4 + q] = u + (line[q] - u) * rim * 0.9f }; cl[k * 4 + 3] = 0.78f + 0.22f * f }
        wild(WOOD, gloss) { grid(rows, cols, p, FloatArray(rows * cols * 2), ref, cl, true) }
    }
    private fun MB.ouie(x: Float, y: Float, z: Float, h: Float, s: Float) { wild(SMOOTH, 0.1f) { paint(EBONY, 0.7f); rope(floatArrayOf(x + s * h * 0.10f, y + h * 0.46f, z - 0.004f, x - s * h * 0.05f, y + h * 0.40f, z, x + s * h * 0.02f, y, z, x + s * h * 0.09f, y - h * 0.40f, z, x - s * h * 0.06f, y - h * 0.46f, z - 0.004f), h * 0.030f, h * 0.030f, 8, 5)
        pebble(x + s * h * 0.10f, y + h * 0.44f, z - 0.002f, h * 0.055f, h * 0.055f, 0.005f, 8, 12); pebble(x - s * h * 0.05f, y - h * 0.44f, z - 0.002f, h * 0.055f, h * 0.055f, 0.005f, 8, 12) } }
    private fun MB.peg(x: Float, y: Float, z: Float, s: Float, r: Float) { wild(SMOOTH, 0.5f) { paint(BRASS); tube(x, y, z, x + s * r * 2.2f, y, z, r * 0.42f, r * 0.42f, 8) }; wild(SMOOTH, 0.35f) { paint(BONE); pebble(x + s * r * 3f, y, z, r * 0.9f, r * 1.25f, r * 0.75f, 8, 12) } }

    /** Une feuille peinte à plat, vers +z : pointe en haut, longue de [l], large de deux fois [w], sa nervure plus claire. */
    private fun MB.motif(l: Float, w: Float, c: FloatArray, vein: FloatArray) = wild(SMOOTH, 0.05f) {
        val n = 18; for (s in intArrayOf(-1, 1)) { val o = nv; for (i in 0..n) { val t = i / n.toFloat(); val e = w * sin(3.14159f * Math.pow(t.toDouble(), 0.72).toFloat()) * (1f + 0.05f * sin(t * 44f)); for (q in 0..2) { val u = q / 2f; paintMix(vein, c, sstep(0f, 0.22f, u * e / w), 1f); vtx(s * e * u, l * t, 0f, 0f, 0f, 1f, 0f, 0f) } }
            for (i in 0 until n) for (q in 0..1) { val a = o + i * 3 + q; if (s > 0) { tri(a, a + 1, a + 4); tri(a, a + 4, a + 3) } else { tri(a, a + 4, a + 1); tri(a, a + 3, a + 4) } } }
    }

    /** Guitare de jazz, guitare classique ou ukulélé : le manche vers +y, les cordes vers +z, l'origine au milieu de la caisse. */
    fun guitar(c: Colour): SMesh = take {
        val uke = c == Colour.PICNIC; val jazz = c == Colour.BRUSHES
        val neck: Float; val head: Float; val nw: Float; val z0: Float; val bridge: Float; val hole: Float; val heel: Float
        if (uke) { neck = 0.345f; head = 0.445f; nw = 0.021f; z0 = 0.052f; bridge = -0.105f; hole = 0.030f; heel = 0.115f
            corpus(floatArrayOf(-0.182f, -0.176f, -0.140f, -0.080f, -0.015f, 0.035f, 0.080f, 0.118f, 0.136f, 0.140f), floatArrayOf(0f, 0.055f, 0.106f, 0.124f, 0.098f, 0.082f, 0.091f, 0.078f, 0.036f, 0f), 0.036f, 0.007f, rgb(0x7B4527), rgb(0xD59A55), rgb(0xA8652F), BONE, 0.22f)
        } else { neck = 0.475f; head = 0.600f; nw = 0.026f; z0 = 0.062f; bridge = -0.135f; hole = 0.040f; heel = 0.165f
            if (jazz) corpus(floatArrayOf(-0.262f, -0.254f, -0.205f, -0.115f, -0.010f, 0.060f, 0.125f, 0.180f, 0.205f, 0.212f), floatArrayOf(0f, 0.080f, 0.158f, 0.182f, 0.142f, 0.116f, 0.128f, 0.108f, 0.050f, 0f), 0.038f, 0.014f, rgb(0x5E2E1B), rgb(0xD98C3C), rgb(0x6A2F18), BONE, 0.40f)
            else corpus(floatArrayOf(-0.250f, -0.242f, -0.195f, -0.110f, -0.010f, 0.055f, 0.120f, 0.170f, 0.194f, 0.200f), floatArrayOf(0f, 0.074f, 0.146f, 0.168f, 0.132f, 0.110f, 0.121f, 0.103f, 0.048f, 0f), 0.040f, 0.007f, rgb(0x6B3A24), rgb(0xE0AC63), rgb(0xC98F4A), rgb(0x4A2A1C), 0.25f) }
        if (jazz) { ouie(-0.098f, -0.055f, 0.0455f, 0.13f, 1f); ouie(0.098f, -0.055f, 0.0455f, 0.13f, -1f); wild(SMOOTH, 0.5f) { paint(BRASS); brick(0f, -0.218f, 0.052f, 0.020f, 0.036f, 0.004f, 0.004f) } }
        else { wild(SMOOTH, 0.05f) { paint(EBONY, 0.55f); pebble(0f, hole, z0 - 0.012f, if (uke) 0.031f else 0.042f, if (uke) 0.031f else 0.042f, 0.004f, 8, 28) }
            wild(WOOD, 0.2f) { val r = if (uke) 0.036f else 0.049f; for (q in 0..1) { paint(if (q == 0) WALNUT else BONE, 0.9f); val m = 32; rope(FloatArray((m + 1) * 3) { i -> val t = (i / 3) * TAU / m; when (i % 3) { 0 -> cos(t) * (r + 0.006f * q); 1 -> hole + sin(t) * (r + 0.006f * q); else -> z0 - 0.0115f } }, 0.0030f, 0.0030f, 6, 1) } } }
        wild(WOOD, 0.2f) { paint(EBONY); brick(0f, bridge, z0 - 0.002f, if (jazz) 0.050f else 0.052f, 0.008f, 0.012f, 0.005f); paint(BONE); brick(0f, bridge, z0 + 0.010f, 0.032f, 0.0025f, 0.003f, 0.002f) }
        // manche, touche, repères, sillet, tête
        wild(WOOD, 0.25f) { paint(if (uke) rgb(0x7B4527) else WALNUT); pebble(0f, (heel + neck) * 0.5f, z0 - 0.026f, nw * 1.05f, (neck - heel) * 0.5f + 0.035f, 0.022f, 16, 18, 4f); pebble(0f, heel - 0.004f, z0 - 0.050f, nw * 0.95f, 0.030f, 0.034f, 12, 16, 2.6f) }
        wild(WOOD, 0.3f) { paint(EBONY, 1.25f); brick(0f, (heel - 0.045f + neck) * 0.5f, z0 - 0.004f, nw, (neck - heel + 0.045f) * 0.5f, 0.0065f, 0.004f) }
        wild(SMOOTH, 0.5f) { paint(BRASS, 0.95f); val n = if (uke) 9 else 12; val sc = neck - bridge; for (k in 1..n) { val y = neck - sc * (1f - Math.pow(2.0, -k / 12.0).toFloat()); if (y < heel - 0.03f) break; brick(0f, y, z0 + 0.0030f, nw * 0.99f, 0.0013f, 0.0016f, 0.001f) } }
        wild(SMOOTH, 0.3f) { paint(BONE); brick(0f, neck, z0 + 0.0035f, nw, 0.003f, 0.0055f, 0.002f); for (k in intArrayOf(3, 5, 7)) { val sc = neck - bridge; val y = neck - sc * (1f - Math.pow(2.0, -(k - 0.5) / 12.0).toFloat()); pebble(0f, y, z0 + 0.0024f, 0.0052f, 0.0052f, 0.0012f, 5, 10) } }
        push(); translate(0f, neck, z0 - 0.014f); rotate(-10f, 1f, 0f, 0f); wild(WOOD, 0.3f) { paint(if (jazz) EBONY else if (uke) rgb(0x7B4527) else WALNUT, if (jazz) 1.2f else 1f); pebble(0f, (head - neck) * 0.5f, -0.004f, nw * 1.50f, (head - neck) * 0.54f, 0.0095f, 12, 24, 4.5f) }
        val rows = if (uke) 2 else 3; for (k in 0 until rows) for (s in intArrayOf(-1, 1)) { val y = (head - neck) * (0.28f + 0.50f * k / (rows - 1f)); peg(s * nw * 1.35f, y, -0.004f, s.toFloat(), if (uke) 0.0075f else 0.0085f); wild(SMOOTH, 0.5f) { paint(BRASS); pebble(s * nw * 0.72f, y, 0.008f, 0.0048f, 0.0048f, 0.007f, 6, 10) } }; pop()
        val ns = if (uke) 4 else 6; wild(SMOOTH, 0.45f) { paint(if (jazz) BRASS else BONE, 1.05f); for (k in 0 until ns) { val o = k - (ns - 1) / 2f; tube(o * 0.0125f * (if (uke) 0.95f else 0.85f), if (jazz) -0.205f else bridge, z0 + (if (jazz) 0.000f else 0.012f), o * 0.0125f * (if (uke) 0.95f else 0.85f), bridge, z0 + 0.0140f, 0.0016f, 0.0016f, 5); tube(o * 0.0125f * (if (uke) 0.95f else 0.85f), bridge, z0 + 0.0140f, o * (if (uke) 0.0098f else 0.0082f), neck, z0 + 0.0095f, 0.0016f, 0.0016f, 5) } }
    }

    /** La contrebasse, debout sur sa pique (y = 0), les cordes vers +z ; haute de 1,6. */
    fun bass(): SMesh = take {
        val side = rgb(0x70371F)
        corpus(floatArrayOf(0.100f, 0.110f, 0.165f, 0.270f, 0.385f, 0.455f, 0.520f, 0.585f, 0.665f, 0.760f, 0.860f, 0.945f, 0.985f), floatArrayOf(0f, 0.090f, 0.220f, 0.288f, 0.262f, 0.206f, 0.176f, 0.186f, 0.212f, 0.205f, 0.140f, 0.055f, 0f), 0.074f, 0.026f, side, rgb(0xC9803C), rgb(0x7E3F20), EBONY, 0.38f)
        ouie(-0.112f, 0.470f, 0.0915f, 0.185f, 1f); ouie(0.112f, 0.470f, 0.0915f, 0.185f, -1f)
        // chevalet découpé, cordier
        wild(WOOD, 0.1f) { paint(MAPLE); for (s in intArrayOf(-1, 1)) { brick(s * 0.044f, 0.448f, 0.112f, 0.017f, 0.008f, 0.018f, 0.005f); brick(s * 0.034f, 0.456f, 0.128f, 0.010f, 0.007f, 0.018f, 0.004f) }; brick(0f, 0.458f, 0.146f, 0.052f, 0.006f, 0.010f, 0.005f) }
        wild(WOOD, 0.35f) { paint(EBONY, 1.1f); push(); translate(0f, 0.265f, 0.112f); rotate(5f, 1f, 0f, 0f); pebble(0f, 0f, 0f, 0.036f, 0.120f, 0.011f, 14, 18, 3f, -0.35f); pop()
            push(); translate(0f, 1.010f, 0.118f); rotate(-3f, 1f, 0f, 0f); pebble(0f, 0f, 0f, 0.030f, 0.420f, 0.012f, 16, 16, 5f, 0.22f); pop() }
        // manche, talon, volute
        wild(WOOD, 0.30f) { paint(side, 1.12f); push(); translate(0f, 1.18f, 0.075f); rotate(-3f, 1f, 0f, 0f); pebble(0f, 0f, 0f, 0.029f, 0.275f, 0.030f, 16, 18, 4.5f, 0.12f); pop(); pebble(0f, 0.945f, 0.040f, 0.036f, 0.060f, 0.062f, 14, 18, 2.6f)
            pebble(0f, 1.480f, 0.058f, 0.032f, 0.070f, 0.030f, 12, 16, 4f)
            // l'enroulement de la volute
            val m = 30; rope(FloatArray((m + 1) * 3) { i -> val t = (i / 3) / m.toFloat(); val a = 4.0f + t * 11.0f; val r = 0.050f * (1f - 0.80f * t); when (i % 3) { 0 -> 0f; 1 -> 1.575f + cos(a) * r; else -> 0.072f + sin(a) * r } }, 0.021f, 0.013f, 10, 2)
            for (s in intArrayOf(-1, 1)) pebble(s * 0.012f, 1.575f, 0.072f, 0.030f, 0.014f, 0.014f, 8, 12) }
        for (k in 0..1) for (s in intArrayOf(-1, 1)) peg(s * 0.028f, 1.455f + 0.050f * k, 0.052f, s.toFloat(), 0.0125f)
        wild(SMOOTH, 0.5f) { paint(BRASS, 0.8f); tube(0f, 0f, 0f, 0f, 0.13f, 0f, 0.008f, 0.012f, 10); pebble(0f, 0.105f, 0f, 0.022f, 0.012f, 0.022f, 8, 14) }
        wild(SMOOTH, 0.45f) { paint(rgb(0xB9AE9C)); for (k in 0..3) { val o = k - 1.5f; tube(o * 0.013f, 0.350f, 0.124f, o * 0.020f, 0.458f, 0.158f, 0.0030f, 0.0030f, 5); tube(o * 0.020f, 0.458f, 0.158f, o * 0.011f, 1.425f, 0.108f, 0.0030f, 0.0030f, 5) } }
    }

    /** La clarinette : bec en y = 0, pavillon vers le bas. */
    fun clarinet(): SMesh = take {
        wild(WOOD, 0.45f) { paint(rgb(0x3A2A26)); turned(floatArrayOf(-0.520f, -0.512f, -0.488f, -0.445f, -0.395f, -0.26f, -0.115f, -0.085f), floatArrayOf(0.038f, 0.052f, 0.042f, 0.027f, 0.0205f, 0.0190f, 0.0182f, 0.0182f), 28, 40); drum(0f, -0.090f, 0f, 0.0218f, 0.045f, 0.006f, 24); turned(floatArrayOf(-0.050f, -0.035f, -0.008f, 0.014f), floatArrayOf(0.0175f, 0.0165f, 0.0110f, 0f), 20, 14) }
        wild(SMOOTH, 0.55f) { paint(rgb(0xD6B56E))
            for (y in floatArrayOf(-0.094f, -0.043f, -0.262f, -0.392f, -0.512f)) { val r = if (y < -0.5f) 0.0525f else 0.0205f; turned(floatArrayOf(y - 0.006f, y - 0.0035f, y + 0.0035f, y + 0.006f), floatArrayOf(r - 0.004f, r + 0.003f, r + 0.003f, r - 0.004f), 24, 8) }
            for (k in 0..6) { val y = -0.135f - 0.036f * k - (if (k > 2) 0.022f else 0f); pebble(0f, y, 0.0205f, 0.0110f, 0.0110f, 0.0052f, 6, 12) }
            tube(0.019f, -0.12f, 0.010f, 0.019f, -0.38f, 0.010f, 0.0036f, 0.0036f, 6); tube(-0.019f, -0.18f, 0.010f, -0.019f, -0.35f, 0.010f, 0.0036f, 0.0036f, 6); for (y in floatArrayOf(-0.170f, -0.31f, -0.365f)) pebble(0.024f, y, 0.008f, 0.009f, 0.018f, 0.011f, 6, 10) }
    }

    /** Un côté de l'accordéon : l'extérieur vers +x. */
    fun box(): SMesh = take {
        wild(WOOD, 0.35f) { paint(CHERRY); brick(0.052f, 0f, 0f, 0.052f, 0.170f, 0.092f, 0.024f) }
        wild(WOOD, 0.25f) { paint(MAPLE); brick(0.052f, 0f, 0.0905f, 0.036f, 0.140f, 0.005f, 0.005f); paint(EBONY); brick(0.005f, 0f, 0f, 0.007f, 0.173f, 0.095f, 0.006f) }
        wild(SMOOTH, 0.35f) { for (k in 0..4) { paint(BONE); pebble(0.034f, -0.104f + 0.052f * k, 0.0965f, 0.0105f, 0.0105f, 0.0075f, 6, 12); paint(EBONY); pebble(0.068f, -0.104f + 0.052f * k, 0.0965f, 0.0105f, 0.0105f, 0.0075f, 6, 12) } }
        wild(SMOOTH, 0.5f) { paint(BRASS); for (s in intArrayOf(-1, 1)) for (e in intArrayOf(-1, 1)) pebble(0.080f, s * 0.146f, e * 0.078f, 0.024f, 0.024f, 0.017f, 8, 12, 3f) }
        // la bride de cuir où passe la patte
        wild(CLOTH, 0f) { paint(rgb(0x5A3824)); rope(floatArrayOf(0.100f, 0.120f, 0f, 0.150f, 0.075f, 0.010f, 0.168f, 0f, 0.014f, 0.150f, -0.075f, 0.010f, 0.100f, -0.120f, 0f), 0.014f, 0.014f, 10, 5) }
    }
    /** Le soufflet, large d'une unité en x, douze plis. */
    fun bellows(): SMesh = take {
        val folds = 12; val rows = folds * 4 + 1; val seg = 40; val cols = seg + 1; val p = FloatArray(rows * cols * 3); val ref = FloatArray(p.size); val cl = FloatArray(rows * cols * 4); val deep = rgb(0x4A2028); val edge = rgb(0xD9BE8C)
        for (i in 0 until rows) for (j in 0..seg) { val f = abs((i % 4) / 2f - 1f); val a = TAU * j / seg; val k = i * cols + j; val g = 0.86f + 0.14f * f
            p[k * 3] = i / (rows - 1f) - 0.5f; p[k * 3 + 1] = sq(sin(a)) * 0.158f * g; p[k * 3 + 2] = sq(cos(a)) * 0.083f * (0.80f + 0.20f * f); ref[k * 3 + 1] = sin(a); ref[k * 3 + 2] = cos(a)
            val t = if (f > 0.9f) 1f else 0f; for (q in 0..2) cl[k * 4 + q] = deep[q] + (edge[q] - deep[q]) * t; cl[k * 4 + 3] = 0.40f + 0.60f * f }
        wild(CLOTH, 0f) { grid(rows, cols, p, FloatArray(rows * cols * 2), ref, cl, true) }
    }

    // ------------------------------------------------------------------ batterie
    /** Un fût de bois à douelles, deux cercles, une peau en haut (et en bas si [both]), le tout lacé de corde ; debout, base en y = 0. */
    private fun MB.shell(r: Float, h: Float, c: FloatArray, both: Boolean, laces: Int) {
        wild(WOOD, 0.18f) { lathe(floatArrayOf(0f, 0.008f, h * 0.5f, h - 0.008f, h), floatArrayOf(r - 0.010f, r, r * 1.012f, r, r - 0.010f), 72, null, { u, v -> val s = (u * 18f).toInt(); val e = abs((u * 18f) % 1f - 0.5f) * 2f; paint(c, (0.86f + 0.24f * SN.hash(s, 3, 7)) * (1f - 0.35f * sstep(0.90f, 1f, e)), 0.75f + 0.25f * sin(v * 3.14f)) }) }
        for ((i, y) in floatArrayOf(0.014f, h - 0.014f).withIndex()) wild(WOOD, 0.22f) { paint(MAPLE, 0.92f + 0.08f * i); turned(floatArrayOf(y - 0.016f, y - 0.012f, y, y + 0.012f, y + 0.016f), floatArrayOf(r - 0.004f, r + 0.012f, r + 0.015f, r + 0.012f, r - 0.004f), 48, 12) }
        fun head(y: Float, s: Float) = wild(CLOTH, 0.12f) { lathe(floatArrayOf(y - s * 0.012f, y + s * 0.004f, y + s * 0.006f, y + s * 0.007f), floatArrayOf(r + 0.006f, r - 0.006f, r * 0.55f, 0f), 48, null, { u, v -> val k = 0.90f + 0.12f * SN.vn(u * 7f, v * 3f, 5, 7) - 0.14f * sstep(0.45f, 0.10f, v); paint(SKIN, k) }) }
        head(h, 1f); if (both) head(0f, -1f)
        wild(CLOTH, 0f) { paint(CORD); val n = laces * 2; for (i in 0 until n) { val a = i * TAU / n; val e = (i + 1) * TAU / n; val q = r + 0.014f; val y0 = if (i % 2 == 0) 0.030f else h - 0.030f; val y1 = if (i % 2 == 0) h - 0.030f else 0.030f; val m = (a + e) * 0.5f; rope(floatArrayOf(cos(a) * q, y0, sin(a) * q, cos(m) * q * 1.006f, h * 0.5f, sin(m) * q * 1.006f, cos(e) * q, y1, sin(e) * q), 0.0048f, 0.0048f, 6, 3) } }
    }
    /** Grosse caisse, debout : la peau du haut sera tournée vers le public. */
    val kickR = 0.335f; val kickH = 0.36f
    fun kick(): SMesh = take { shell(kickR, kickH, HONEY, false, 14) }
    /** Sa peau, face à +z, avec trois feuilles peintes : l'emblème du groupe. */
    fun kickHead(): SMesh = take {
        push(); rotate(90f, 1f, 0f, 0f); wild(CLOTH, 0.12f) { lathe(floatArrayOf(0f, 0.010f, 0.016f, 0.018f), floatArrayOf(kickR + 0.002f, kickR * 0.88f, kickR * 0.5f, 0f), 64, null, { u, v -> val k = 0.92f + 0.10f * SN.vn(u * 7f, v * 3f, 5, 7) - 0.16f * sstep(0.30f, 0.04f, v); paint(SKIN, k) }) }; pop()
        val ink = listOf(rgb(0xB4512A), rgb(0xD08F30), rgb(0x5F7A34)); for (i in 0..2) { push(); translate(0f, -0.085f, 0.0235f + (if (i == 1) 0.0012f else 0f)); rotate((i - 1) * -50f, 0f, 0f, 1f); motif(if (i == 1) 0.245f else 0.205f, if (i == 1) 0.056f else 0.048f, ink[i], SKIN); pop() }
        wild(LEAF, 0.05f) { paint(rgb(0x6A4428)); rope(floatArrayOf(0f, -0.083f, 0.021f, 0.004f, -0.12f, 0.019f, 0.018f, -0.160f, 0.016f), 0.0058f, 0.0046f, 8, 4) }
    }
    fun tom(r: Float, h: Float): SMesh = take { shell(r, h, HONEY, true, 9) }
    fun snare(): SMesh = take { shell(0.170f, 0.125f, WALNUT, true, 10) }
    /** Pieds de branches écorcées, liés de corde. */
    fun rack(): SMesh = take {
        fun branch(vararg p: Float, r: Float = 0.013f) = wild(WOOD, 0.08f) { paint(rgb(0x7A5232)); rope(p, r, r * 0.8f, 9, 4) }
        fun tripod(x: Float, y1: Float, z: Float, w: Float, turn: Float) { branch(x, 0.15f, z, x + 0.004f, y1 * 0.6f, z, x, y1, z); for (k in 0..2) { val a = k * 2.094f + turn; branch(x, 0.20f, z, x + cos(a) * w * 0.55f, 0.11f, z + sin(a) * w * 0.55f, x + cos(a) * w, 0.006f, z + sin(a) * w, r = 0.012f) }
            wild(CLOTH, 0f) { paint(CORD); for (k in 0..2) { val m = 12; rope(FloatArray((m + 1) * 3) { i -> val t = (i / 3) * TAU / m; when (i % 3) { 0 -> x + cos(t) * 0.017f; 1 -> 0.185f + 0.011f * k; else -> z + sin(t) * 0.017f } }, 0.006f, 0.006f, 6, 1) } } }
        tripod(HATX, 0.66f, HATZ, 0.15f, 0.3f); tripod(CRASHX, 0.99f, CRASHZ, 0.18f, 0.9f); tripod(SNAREX, 0.36f, SNAREZ, 0.15f, 0.2f)
        branch(0f, 0.62f, -0.02f, 0f, 0.72f, -0.04f, 0f, 0.80f, -0.06f, r = 0.016f)
    }
    /** Le tabouret du batteur : une souche, un coussin de mousse. */
    fun stool(h: Float): SMesh = take {
        wild(BARK, 0.02f) { lathe(floatArrayOf(0f, 0.03f, 0.10f, h - 0.02f, h), floatArrayOf(0.245f, 0.220f, 0.200f, 0.192f, 0.186f), 40, { u, _ -> 1f + 0.05f * sin(u * TAU * 9f) + 0.03f * sin(u * TAU * 17f) }, { _, _ -> paint(rgb(0xB9846A)) }) }
        wild(MOSS, 0f) { pebble(0f, h, 0f, 0.200f, 0.040f, 0.200f, 14, 28, 2.6f) { _, y, _ -> paint(rgb(0x70863A), 0.85f + 0.2f * y) } }
    }
    /** Cymbale de laiton martelé, l'axe en y. */
    fun cymbal(r: Float): SMesh = take { wild(SMOOTH, 0.70f) { val (y, q) = smoothProfile(floatArrayOf(-0.012f, -0.006f, 0.010f, 0.020f, 0.040f, 0.046f), floatArrayOf(r, r * 0.97f, r * 0.55f, r * 0.24f, r * 0.12f, 0f), 34); lathe(y, q, 56, null, { u, v -> val g = 0.5f + 0.5f * sin(v * 120f); val a = abs(cos((u - 0.18f) * TAU)); val b2 = abs(cos((u - 0.40f) * TAU)); paint(rgb(0x9A7034), (0.58f + 0.10f * g + 0.10f * SN.vn(u * 26f, v * 14f, 9, 26) + 0.62f * a * a * a * a * a * a + 0.30f * b2.let { it * it * it * it * it * it * it * it }) * (0.85f + 0.25f * v)) }) }; wild(CLOTH, 0f) { paint(rgb(0x5A3824)); pebble(0f, 0.050f, 0f, 0.020f, 0.012f, 0.020f, 8, 12) } }

    // ------------------------------------------------------------------ ce que l'on tient : le bout actif en y = len, la main en y = 0
    fun stick(): SMesh = take { wild(WOOD, 0.15f) { paint(MAPLE, 1.05f); rope(floatArrayOf(0f, -0.075f, 0f, 0f, 0.12f, 0f, 0f, STICK - 0.02f, 0f), 0.0125f, 0.0075f, 10, 4); pebble(0f, STICK, 0f, 0.0125f, 0.020f, 0.0125f, 8, 12) } }
    fun brush(): SMesh = take { wild(CLOTH, 0f) { paint(rgb(0x4A2C20)); rope(floatArrayOf(0f, -0.075f, 0f, 0f, 0f, 0f, 0f, 0.095f, 0f), 0.0135f, 0.0125f, 10, 3) }; wild(SMOOTH, 0.5f) { paint(BRASS); drum(0f, 0.090f, 0f, 0.0145f, 0.016f, 0.004f, 14) }
        wild(SMOOTH, 0.25f) { paint(rgb(0xD8C49A)); for (i in 0 until 15) { val o = (i - 7) / 7f; val e = 0.012f * sin(i * 2.4f); rope(floatArrayOf(o * 0.008f, 0.10f, e * 0.3f, o * 0.036f, 0.10f + (STICK - 0.10f) * 0.55f, e, o * 0.058f, STICK - 0.012f * o * o, e * 1.4f), 0.0022f, 0.0016f, 5, 3) } } }
    fun mallet(): SMesh = take { wild(WOOD, 0.15f) { paint(MAPLE, 1.05f); rope(floatArrayOf(0f, -0.07f, 0f, 0f, 0.12f, 0f, 0f, MALLET, 0f), 0.0100f, 0.0085f, 10, 3) }; wild(CLOTH, 0f) { paint(rgb(0xC0442E)); pebble(0f, MALLET, 0f, 0.040f, 0.037f, 0.040f, 14, 20, 2.1f) { x, y, z -> paint(rgb(0xC0442E), 0.82f + 0.18f * sin((x + y * 1.7f) * 14f + z * 9f)) } } }

    // ------------------------------------------------------------------ l'instrument de l'enfant
    /** Le meuble du piano, couché : y du maillage court de gauche à droite (voir [ConcertScene]), x vers le public, z vers le haut. */
    fun case(half: Float): SMesh = take {
        wild(WOOD, 0.30f) {
            paint(WALNUT); brick(0.02f, 0f, -0.010f, 0.245f, half + 0.055f, 0.050f, 0.018f)                         // le fond
            paint(WALNUT, 1.10f); brick(-0.226f, 0f, 0.046f, 0.022f, half + 0.060f, 0.066f, 0.014f)                   // le dos, bas : les pattes passent au-dessus
            for (s in intArrayOf(-1, 1)) { paint(WALNUT, 1.16f); brick(0.02f, s * (half + 0.038f), 0.048f, 0.250f, 0.032f, 0.070f, 0.022f) }
            paint(WALNUT, 0.72f); brick(0.260f, 0f, -0.012f, 0.007f, half + 0.012f, 0.026f, 0.004f)                   // un bandeau sombre sur le devant
        }
        // une frise de feuilles incrustées sur le devant
        run { val n = 13; for (i in 0 until n) for (s in intArrayOf(-1, 1)) { push(); translate(0.2685f, (i + 0.5f - n / 2f) / n * 2f * (half - 0.02f), -0.012f); rotate(90f, 0f, 1f, 0f); rotate(s * 62f, 0f, 0f, 1f); motif(0.044f, 0.0095f, MAPLE, WALNUT); pop() } }
        wild(SMOOTH, 0.5f) { paint(BRASS); for (s in intArrayOf(-1, 1)) for (x in floatArrayOf(-0.16f, 0.20f)) pebble(x, s * (half + 0.072f), 0.055f, 0.013f, 0.006f, 0.013f, 6, 12) }
    }
    /** Pied tourné, le haut en y = 0, long d'une unité. */
    fun leg(): SMesh = take { wild(WOOD, 0.28f) { paint(WALNUT, 1.05f); turned(floatArrayOf(-1f, -0.985f, -0.93f, -0.86f, -0.78f, -0.50f, -0.24f, -0.16f, -0.09f, 0f, 0.02f), floatArrayOf(0.014f, 0.026f, 0.030f, 0.019f, 0.022f, 0.029f, 0.037f, 0.024f, 0.042f, 0.046f, 0f), 22, 60) } }
    fun white(w: Float): SMesh = take { wild(SMOOTH, 0.34f) { paint(BONE, 0.93f); brick(0f, 0f, 0f, w * 0.468f, 0.034f, 0.205f, 0.012f) } }
    fun black(w: Float): SMesh = take { wild(SMOOTH, 0.40f) { paint(EBONY, 0.95f); brick(0f, 0f, 0f, w * 0.25f, 0.030f, 0.098f, 0.013f) } }
    /** Une lame : le fil du bois en y, long de 2 [len] ; à coucher. */
    fun bar(w: Float, len: Float, c: FloatArray): SMesh = take { wild(WOOD, 0.22f) { paint(c); brick(0f, 0f, 0f, w * 0.43f, len, 0.024f, 0.014f) }; wild(SMOOTH, 0.5f) { paint(BRASS); for (s in intArrayOf(-1, 1)) pebble(0f, s * len * 0.72f, 0.024f, 0.012f, 0.012f, 0.007f, 6, 12) } }
    /** Le châssis du xylophone, couché comme [case] : deux longerons qui se resserrent vers l'aigu, deux joues, un cordon de feutre. */
    fun frame(half: Float, wide: Float, thin: Float): SMesh = take {
        for (s in intArrayOf(-1, 1)) { wild(WOOD, 0.25f) { paint(WALNUT, 1.05f); push(); rotate(s * Math.toDegrees(kotlin.math.atan((wide - thin) * 0.72 / (2.0 * half))).toFloat(), 0f, 0f, 1f); brick(s * (wide + thin) * 0.36f, 0f, 0.010f, 0.030f, half + 0.03f, 0.034f, 0.014f); pop() } }
        for (s in intArrayOf(-1, 1)) { val l = if (s < 0) wide else thin; wild(WOOD, 0.28f) { paint(WALNUT, 1.18f); brick(0f, s * (half + 0.045f), 0.010f, l * 0.92f, 0.036f, 0.046f, 0.024f) } }
    }
}

/** Longueur d'une baguette et d'un maillet, de la main au bout. */
internal const val STICK = 0.30f
internal const val MALLET = 0.27f
/** La batterie, dans son repère : charleston, cymbale, caisse claire. */
internal const val HATX = -0.70f; internal const val HATZ = -0.06f
internal const val CRASHX = 0.74f; internal const val CRASHZ = -0.02f
internal const val SNAREX = 0.41f; internal const val SNAREZ = -0.13f
