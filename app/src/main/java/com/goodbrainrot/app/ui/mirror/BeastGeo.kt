package com.goodbrainrot.app.ui.mirror

import com.goodbrainrot.app.ui.mascot.MascotDraw
import com.goodbrainrot.app.ui.mascot.MascotGeo
import com.goodbrainrot.app.ui.mascot.MascotGeo.Solid
import com.goodbrainrot.app.ui.mascot.MascotGeo.capsule
import com.goodbrainrot.app.ui.mascot.MascotGeo.ell
import com.goodbrainrot.app.ui.mascot.MascotGeo.len
import com.goodbrainrot.app.ui.mascot.MascotGeo.len2
import com.goodbrainrot.app.ui.mascot.MascotGeo.smax
import com.goodbrainrot.app.ui.mascot.MascotGeo.smin
import com.goodbrainrot.app.ui.mascot.MascotGeo.smooth
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Où est le visage sur la tête (repère de la tête, z vers l'enfant) et de quelles couleurs. */
internal class FacePlan(
    val eyeX: Float, val eyeY: Float, val eyeRX: Float, val eyeRY: Float,
    val mouthY: Float, val mouthW: Float, val mouthZ: Float, val noseY: Float,
    val browX: Float, val browY: Float, val brow: FloatArray, val whiskers: Float
)

internal enum class Beast(val head: String, val body: String, val arm: String, val tail: String, val mane: String?) {
    LION("mi_lion_head", "mi_lion_body", "mi_lion_arm", "mi_lion_tail", "mi_lion_mane"),
    FOX("mi_fox_head", "mi_fox_body", "mi_fox_arm", "mi_fox_tail", null);
    val meshes get() = listOfNotNull(head, body, arm, tail, mane)
}

/** Le lion, le renard et leur petite scène, sculptés par le calcul (aucun modèle importé), comme la mascotte. */
internal object BeastGeo {
    const val TONGUE = "mi_tongue"; const val FRAME = "mi_frame"; const val STAGE = "mi_stage"; const val STAR = "mi_star"; const val FEATHER = "mi_feather"
    /** Le cou : la tête tourne autour de lui ; hauteur du centre de la tête au-dessus. */
    const val NECK = 1.24f; const val HEAD = 0.60f
    const val SHOULDER_X = 0.36f; const val SHOULDER_Y = 1.06f; const val ARM = 0.44f
    const val RING = 1.62f; const val RING_Y = 1.72f

    init {
        MascotDraw.learn(Beast.LION.head) { MascotGeo.mesh(LionHead, -0.92f, -0.72f, -0.72f, 0.92f, 0.86f, 0.98f, 0.0205f) }
        MascotDraw.learn(Beast.LION.mane!!) { MascotGeo.mesh(Mane, -1.32f, -1.22f, -1.02f, 1.32f, 1.34f, 0.62f, 0.025f) }
        MascotDraw.learn(Beast.LION.body) { MascotGeo.mesh(LionBody, -0.66f, -0.02f, -0.62f, 0.66f, 1.40f, 0.66f, 0.023f) }
        MascotDraw.learn(Beast.LION.arm) { MascotGeo.mesh(Arm(true), -0.30f, -0.24f, -0.26f, 0.30f, 0.86f, 0.28f, 0.0165f) }
        MascotDraw.learn(Beast.LION.tail) { MascotGeo.mesh(LionTail, -0.24f, -0.14f, -0.24f, 1.02f, 1.12f, 0.24f, 0.019f) }
        MascotDraw.learn(Beast.FOX.head) { MascotGeo.mesh(FoxHead, -1.02f, -0.72f, -0.72f, 1.02f, 1.32f, 1.08f, 0.0215f) }
        MascotDraw.learn(Beast.FOX.body) { MascotGeo.mesh(FoxBody, -0.62f, -0.02f, -0.60f, 0.62f, 1.44f, 0.66f, 0.022f) }
        MascotDraw.learn(Beast.FOX.arm) { MascotGeo.mesh(Arm(false), -0.30f, -0.24f, -0.26f, 0.30f, 0.86f, 0.28f, 0.0165f) }
        MascotDraw.learn(Beast.FOX.tail) { MascotGeo.mesh(FoxTail, -0.34f, -0.30f, -0.40f, 1.24f, 1.52f, 0.40f, 0.025f) }
        MascotDraw.learn(TONGUE) { MascotGeo.mesh(Tongue, -0.17f, -0.42f, -0.10f, 0.17f, 0.10f, 0.36f, 0.0125f) }
        MascotDraw.learn(FRAME) { MascotGeo.mesh(Frame3, -2.06f, -2.06f, -0.22f, 2.06f, 2.06f, 0.24f, 0.0265f) }
        MascotDraw.learn(STAGE) { MascotGeo.mesh(Stage3, -1.56f, -0.24f, -1.56f, 1.56f, 0.03f, 1.56f, 0.0265f) }
        MascotDraw.learn(STAR) { MascotGeo.mesh(Star, -1.12f, -1.12f, -0.36f, 1.12f, 1.12f, 0.36f, 0.040f) }
        MascotDraw.learn(FEATHER) { MascotGeo.mesh(Feather, -0.42f, -1.06f, -0.10f, 0.62f, 1.12f, 0.34f, 0.0175f) }
    }
    val DECOR = listOf(STAGE, FRAME, STAR, FEATHER)

    // ------------------------------------------------------------------ couleurs (brillance > 2,6 : métal ; négative : lumière)
    private fun pal(vararg c: Pair<Int, Float>): FloatArray {
        val o = FloatArray(32)
        for ((i, x) in c.withIndex()) { o[i * 4] = (x.first shr 16 and 255) / 255f; o[i * 4 + 1] = (x.first shr 8 and 255) / 255f; o[i * 4 + 2] = (x.first and 255) / 255f; o[i * 4 + 3] = x.second }
        return o
    }
    private val LION_SKIN = pal(0xFFC23C to 0.9f, 0xFFE3AE to 0.7f, 0x5A2A20 to 1.5f, 0xF09A3A to 0.6f, 0x8E3A1E to 0.8f)
    private val LION_MANE = pal(0xE2551E to 1.0f)
    private val FOX_SKIN = pal(0xFF7426 to 0.9f, 0xFFF6EC to 0.7f, 0x3A2226 to 1.4f, 0xFFD9CC to 0.5f, 0x27B4C6 to 0.8f)
    fun palette(b: Beast) = if (b == Beast.LION) LION_SKIN else FOX_SKIN
    val MANE_COLORS = LION_MANE
    val TONGUE_COLORS = pal(0xFF6F86 to 1.2f, 0xD9425F to 0.8f)
    val GOLD = pal(0xFFC45A to 3f, 0xE89A34 to 3f, 0x2A2150 to 1.6f, 0xFFE6A8 to 3f)
    val STAR_COLORS = pal(0xFFCB2E to 1.8f)
    val FEATHER_COLORS = pal(0xFFE3D8 to 0.7f, 0xF6B8AA to 0.6f)

    fun plan(b: Beast) = if (b == Beast.LION) FacePlan(0.255f, 0.135f, 0.092f, 0.122f, -0.245f, 0.250f, 0.72f, -0.075f, 0.265f, 0.365f, floatArrayOf(0.42f, 0.17f, 0.10f), 1f)
    else FacePlan(0.300f, 0.085f, 0.092f, 0.120f, -0.250f, 0.235f, 0.74f, -0.120f, 0.290f, 0.320f, floatArrayOf(0.30f, 0.13f, 0.12f), 0f)

    // ------------------------------------------------------------------ le lion
    private object LionHead : Solid {
        override fun d(x: Float, y: Float, z: Float): Float {
            val ax = abs(x)
            var d = ell(x, y - 0.03f, z, 0.68f, 0.65f, 0.60f)
            d = smin(d, ell(ax - 0.36f, y + 0.16f, z - 0.30f, 0.28f, 0.25f, 0.26f), 0.16f)          // joues
            d = smin(d, muzzle(ax, y, z), 0.09f)
            d = smin(d, ell(x, y + 0.42f, z - 0.36f, 0.27f, 0.18f, 0.24f), 0.14f)                   // menton
            d = min(d, ear(ax, y, z))
            return smin(d, nose(ax, y, z), 0.035f)
        }
        fun muzzle(ax: Float, y: Float, z: Float) = ell(ax - 0.155f, y + 0.185f, z - 0.545f, 0.235f, 0.180f, 0.215f)
        fun nose(ax: Float, y: Float, z: Float): Float {
            val u = smin(ell(ax - 0.075f, y + 0.005f, z - 0.735f, 0.095f, 0.062f, 0.085f), ell(ax, y + 0.055f, z - 0.755f, 0.062f, 0.062f, 0.075f), 0.07f)
            return u
        }
        fun ear(ax: Float, y: Float, z: Float): Float {
            val ex = ax - 0.575f; val ey = y - 0.505f
            val d = smin(ell(ex, ey, z - 0.13f, 0.215f, 0.215f, 0.125f), capsule(ax, y, z, 0.44f, 0.36f, 0.0f, 0.55f, 0.47f, 0.08f, 0.11f), 0.08f)
            return smax(d, -ell(ex + 0.005f, ey - 0.005f, z - 0.275f, 0.140f, 0.140f, 0.125f), 0.05f)
        }
        override fun mat(x: Float, y: Float, z: Float): Int {
            val ax = abs(x)
            if (nose(ax, y, z) < 0.005f) return 2
            if (len2(ax - 0.575f, y - 0.505f) < 0.146f && z > 0.10f) return 3
            if (muzzle(ax, y, z) < 0.022f || (y < -0.30f && z > 0.30f && len2(x / 0.25f, (y + 0.42f) / 0.17f) < 1f)) return 1
            return 0
        }
    }
    /** Deux rangs de grosses mèches qui ondulent et se chevauchent, plissées dans leur longueur ; une houppe sur le front, un jabot. */
    private object Mane : Solid {
        /** cos, sin, distance du milieu, demi-longueur, demi-largeur, demi-épaisseur, recul, sens de l'ondulation. */
        private fun ring(n: Int, first: Float, far: Float, long: Float, wide: Float, thick: Float, z: Float) = List(n) { i ->
            val a = (first + i * 360f / n) * (PI / 180).toFloat(); val low = max(0f, -sin(a)); val odd = sin(i * 2.4f + n)
            floatArrayOf(cos(a), sin(a), far + 0.05f * odd, long * (1f + 0.10f * odd), wide * (1f + 0.10f * cos(i * 1.7f)), thick, z + 0.20f * low * low - 0.05f * odd, if (cos(a) >= 0f) -1f else 1f)
        }
        private val lock = ring(12, 90f, 0.70f, 0.46f, 0.34f, 0.40f, -0.30f) + ring(11, 74f, 0.62f, 0.33f, 0.25f, 0.27f, 0.02f)
        override fun d(x: Float, y: Float, z: Float): Float {
            var d = ell(x, y - 0.02f, z + 0.46f, 0.96f, 0.94f, 0.52f)
            for (l in lock) {
                val r = x * l[0] + y * l[1] - l[2]; val u = r / l[3]; if (u < -1.6f || u > 1.6f) continue
                // la mèche se courbe vers le bas et s'affine au bout
                val t = -x * l[1] + y * l[0] + l[7] * 0.13f * (u + 0.4f) * (u + 0.4f); val w = l[4] * (1f - 0.30f * u.coerceIn(0f, 1f))
                if (abs(t) > w + 0.16f) continue
                d = smin(d, ell(r, t, z - l[6], l[3], w, l[5]) + 0.012f * cos(t * 30f) * smooth(0.8f - abs(t) / w), 0.045f)
            }
            // la houppe : trois mèches qui retombent sur le front
            d = smin(d, ell(x - 0.05f - 0.25f * (y - 0.7f) * (y - 0.7f), y - 0.76f, z - 0.20f, 0.20f, 0.34f, 0.25f) + 0.010f * cos((x - 0.05f) * 34f), 0.035f)
            d = smin(d, ell(x + 0.25f + 0.2f * (y - 0.7f), y - 0.74f, z - 0.09f, 0.19f, 0.30f, 0.25f) + 0.010f * cos((x + 0.27f) * 34f), 0.035f)
            d = smin(d, ell(x - 0.33f - 0.2f * (y - 0.7f), y - 0.72f, z - 0.06f, 0.18f, 0.28f, 0.25f) + 0.010f * cos((x - 0.33f) * 34f), 0.035f)
            // la place du visage et celle des oreilles
            d = smax(d, -ell(x, y + 0.02f, z - 0.42f, 0.640f, 0.605f, 0.68f), 0.05f)
            return smax(d, -ell(abs(x) - 0.585f, y - 0.505f, z - 0.26f, 0.235f, 0.235f, 0.26f), 0.05f)
        }
        override fun mat(x: Float, y: Float, z: Float) = 0
    }
    private object LionBody : Solid {
        override fun d(x: Float, y: Float, z: Float): Float {
            val ax = abs(x)
            var d = smin(ell(x, y - 0.62f, z - 0.01f, 0.46f, 0.44f, 0.41f), ell(x, y - 0.98f, z, 0.37f, 0.38f, 0.33f), 0.24f)
            d = smin(d, capsule(ax, y, z, 0.235f, 0.46f, 0f, 0.255f, 0.16f, 0.01f, 0.185f), 0.10f)
            d = smin(d, foot(ax, y, z), 0.05f)
            return smax(d, -y, 0.02f)
        }
        override fun mat(x: Float, y: Float, z: Float) = if (z > 0f && len2(x / 0.285f, (y - 0.74f) / 0.36f) < 1f) 1 else 0
    }
    private fun foot(ax: Float, y: Float, z: Float): Float {
        var d = ell(ax - 0.265f, y - 0.10f, z - 0.12f, 0.205f, 0.135f, 0.265f)
        for (k in -1..1) d = smin(d, ell(ax - 0.265f - k * 0.118f, y - 0.085f, z - 0.335f + abs(k) * 0.035f, 0.074f, 0.085f, 0.085f), 0.018f)
        return d
    }
    /** Le bras droit, debout : l'épaule en 0, la paume vers l'enfant. */
    private class Arm(val lion: Boolean) : Solid {
        override fun d(x: Float, y: Float, z: Float): Float {
            var d = capsule(x, y, z, 0f, 0f, 0f, 0f, ARM, 0f, if (lion) 0.135f else 0.120f)
            d = smin(d, ell(x, y - ARM - 0.14f, z, 0.185f, 0.170f, 0.125f), 0.07f)
            for (k in 0..3) { val a = (k - 1.5f) * 0.46f; d = smin(d, ell(x - sin(a) * 0.178f, y - ARM - 0.145f - cos(a) * 0.150f, z - 0.005f, 0.066f, 0.080f, 0.075f), 0.016f) }
            // coussinets : à peine bombés
            return smin(d, pads(x, y, z), 0.014f)
        }
        private fun pads(x: Float, y: Float, z: Float): Float {
            var d = ell(x, y - ARM - 0.115f, z - 0.105f, 0.088f, 0.072f, 0.040f)
            for (k in 0..3) { val a = (k - 1.5f) * 0.46f; d = min(d, ell(x - sin(a) * 0.168f, y - ARM - 0.145f - cos(a) * 0.135f, z - 0.068f, 0.034f, 0.040f, 0.022f)) }
            return d
        }
        override fun mat(x: Float, y: Float, z: Float) = if (z > 0.03f && pads(x, y, z) < 0.006f) (if (lion) 4 else 3) else if (!lion && y > 0.27f + 0.03f * sin(atan2(z, x) * 5f)) 2 else 0
    }
    private object LionTail : Solid {
        override fun d(x: Float, y: Float, z: Float) = min(chain(x, y, z, CURVE, 0.058f, 0.052f), tuft(x, y, z))
        private fun tuft(x: Float, y: Float, z: Float): Float { val d = ell(x - 0.80f, y - 0.84f, z, 0.150f, 0.215f, 0.145f); return smin(d, ell(x - 0.83f, y - 1.00f, z, 0.070f, 0.105f, 0.070f), 0.09f) + 0.008f * cos(atan2(z, x - 0.80f) * 7f) }
        override fun mat(x: Float, y: Float, z: Float) = if (tuft(x, y, z) < 0.010f) 4 else 0
        private val CURVE = floatArrayOf(0f, 0f, 0f, 0.26f, 0.00f, 0f, 0.50f, 0.10f, 0f, 0.68f, 0.32f, 0f, 0.78f, 0.62f, 0f)
    }

    // ------------------------------------------------------------------ le renard
    private object FoxHead : Solid {
        override fun d(x: Float, y: Float, z: Float): Float {
            val ax = abs(x)
            var d = ell(x, y - 0.02f, z, 0.70f, 0.58f, 0.56f)
            d = smin(d, ell(ax - 0.44f, y + 0.18f, z - 0.16f, 0.34f, 0.25f, 0.30f), 0.14f)
            // les pointes des joues
            d = smin(d, capsule(ax, y, z, 0.62f, -0.17f, 0.06f, 0.85f, -0.10f, 0.0f, 0.075f), 0.17f); d = smin(d, capsule(ax, y, z, 0.58f, -0.30f, 0.06f, 0.76f, -0.335f, 0.0f, 0.062f), 0.13f)
            // le museau : court et pointu
            d = smin(d, ell(x, y + 0.175f, z - 0.50f, 0.265f, 0.175f, 0.33f), 0.15f)
            d = smin(d, ell(x, y + 0.40f, z - 0.36f, 0.24f, 0.15f, 0.23f), 0.13f)
            d = smin(d, ear(ax, y, z), 0.05f)
            return smin(d, nose(x, y, z), 0.035f)
        }
        fun nose(x: Float, y: Float, z: Float) = ell(x, y + 0.075f, z - 0.815f, 0.088f, 0.066f, 0.070f)
        /** Triangle arrondi, creusé devant, un peu penché. */
        private fun tri(x: Float, y: Float, b: Float, h: Float): Float { val l = len2(b, h); return smax((abs(x) * h + y * b - b * h) / l, -y, 0.05f) }
        private fun local(ax: Float, y: Float, inner: Boolean): Float {
            val c = 0.940f; val s = 0.342f; val px = ax - 0.405f; val py = y - 0.40f; val u = c * px - s * py; val v = s * px + c * py
            return if (inner) tri(u, v + 0.04f, 0.165f, 0.46f) - 0.045f else tri(u, v + 0.08f, 0.215f, 0.58f) - 0.095f
        }
        private fun ear(ax: Float, y: Float, z: Float): Float {
            val d = smax(local(ax, y, false), abs(z + 0.02f + 0.10f * max(0f, y - 0.5f)) - 0.100f, 0.12f)
            return smax(d, -smax(local(ax, y, true), 0.045f - z, 0.05f), 0.035f)
        }
        override fun mat(x: Float, y: Float, z: Float): Int {
            val ax = abs(x)
            if (nose(x, y, z) < 0.005f) return 2
            if (y > 0.46f) { if (z > -0.03f && local(ax, y, true) < 0.012f) return 1; if (y > 0.80f + 0.10f * (ax - 0.6f)) return 2 }
            // le masque blanc : joues et museau, avec la pointe orange qui descend entre les yeux
            val line = -0.045f - 0.19f * max(0f, 1f - ax / 0.23f) * smooth((0.86f - z) * 3f) + 0.035f * sin(ax * 7f) - (if (ax > 0.60f) (ax - 0.60f) * 0.25f else 0f)
            return if (z > -0.10f - 0.2f * (ax - 0.5f) && y < line) 1 else 0
        }
    }
    private object FoxBody : Solid {
        override fun d(x: Float, y: Float, z: Float): Float {
            val ax = abs(x)
            var d = smin(ell(x, y - 0.62f, z, 0.405f, 0.42f, 0.36f), ell(x, y - 0.96f, z, 0.315f, 0.38f, 0.285f), 0.24f)
            d = smin(d, capsule(ax, y, z, 0.205f, 0.46f, 0f, 0.225f, 0.16f, 0.01f, 0.155f), 0.09f)
            d = smin(d, foot(ax + 0.035f, y, z), 0.05f)
            return smax(min(d, scarf(x, y, z)), -y, 0.02f)
        }
        private fun scarf(x: Float, y: Float, z: Float): Float {
            val a = atan2(z, x); val r = len2(len2(x, z) - 0.300f, (y - 1.175f - 0.02f * sin(a)) * 0.85f) - 0.082f + 0.010f * cos(a * 9f + y * 30f)
            var d = smin(r, ell(x - 0.02f, y - 1.10f, z - 0.375f, 0.085f, 0.075f, 0.070f), 0.03f)
            d = min(d, pan(x + 0.075f, y, z, -0.30f)); return min(d, pan(x - 0.115f, y, z, 0.38f))
        }
        private fun pan(x: Float, y: Float, z: Float, lean: Float): Float { val v = 1.07f - y; return smax(ell(x - lean * v, v - 0.13f, z - 0.395f - 0.05f * v, 0.075f + 0.10f * v.coerceIn(0f, 0.3f), 0.165f, 0.040f), v - 0.27f, 0.03f) }
        override fun mat(x: Float, y: Float, z: Float): Int {
            if (scarf(x, y, z) < 0.010f) return 4
            if (y < 0.27f + 0.02f * sin(atan2(z, abs(x) - 0.22f) * 5f)) return 2
            return if (z > 0f && len2(x / 0.245f, (y - 0.76f) / 0.36f) < 1f) 1 else 0
        }
    }
    private object FoxTail : Solid {
        private val C = floatArrayOf(0f, 0f, 0f, 0.24f, -0.02f, 0f, 0.50f, 0.08f, 0f, 0.72f, 0.34f, 0f, 0.80f, 0.66f, 0f, 0.78f, 0.96f, 0f, 0.90f, 1.24f, 0f, 1.10f, 1.40f, 0f)
        private val R = floatArrayOf(0.085f, 0.135f, 0.225f, 0.285f, 0.300f, 0.245f, 0.125f, 0.030f)
        override fun d(x: Float, y: Float, z: Float): Float {
            var d = 9f
            for (i in 0 until R.size - 1) {
                val a = i * 3; val ux = C[a + 3] - C[a]; val uy = C[a + 4] - C[a + 1]
                val t = (((x - C[a]) * ux + (y - C[a + 1]) * uy) / (ux * ux + uy * uy)).coerceIn(0f, 1f)
                d = smin(d, len(x - C[a] - ux * t, y - C[a + 1] - uy * t, z) - (R[i] + (R[i + 1] - R[i]) * t), 0.10f)
            }
            return d
        }
        override fun mat(x: Float, y: Float, z: Float) = if (y + 0.10f * abs(((atan2(z, x - 0.78f) / PI.toFloat() * 4f) % 1f + 1f) % 1f * 2f - 1f) > 0.92f) 1 else 0
    }

    // ------------------------------------------------------------------ la langue et la scène
    private object Tongue : Solid {
        private val C = floatArrayOf(0f, 0f, 0f, 0f, 0.010f, 0.10f, 0f, -0.010f, 0.185f, 0f, -0.075f, 0.235f, 0f, -0.16f, 0.250f, 0f, -0.27f, 0.240f)
        private const val WIDE = 0.128f; private const val THICK = 0.047f
        /** Un ruban dodu : plat, bombé sur les bords, le bout bien rond, un sillon au milieu. */
        override fun d(x: Float, y: Float, z: Float): Float {
            var best = 9f; var at = 0f; var run = 0f
            for (i in 0 until C.size / 3 - 1) {
                val a = i * 3; val v = C[a + 4] - C[a + 1]; val w = C[a + 5] - C[a + 2]; val l = len2(v, w); val t = (((y - C[a + 1]) * v + (z - C[a + 2]) * w) / (l * l)).coerceIn(0f, 1f)
                val d = len2(y - C[a + 1] - v * t, z - C[a + 2] - w * t); if (d < best) { best = d; at = run + l * t }
                run += l
            }
            val e = ((at - run + 0.135f) / 0.135f).coerceIn(0f, 0.985f); val wide = WIDE * kotlin.math.sqrt(1f - e * e); val thick = THICK * (1f - 0.35f * e * e)
            val groove = 0.010f * smooth(1f - abs(x) / 0.030f) * smooth((run - at - 0.07f) * 14f) * smooth(at * 10f)
            return (len2(x / wide, best / thick) - 1f) * thick * 0.8f + groove
        }
    }
    private object Frame3 : Solid {
        override fun d(x: Float, y: Float, z: Float): Float {
            val r = len2(x, y)
            var d = len2(r - RING, z) - 0.105f
            d = smin(d, len2(r - RING + 0.130f, z - 0.035f) - 0.052f, 0.02f); d = smin(d, len2(r - RING - 0.120f, z - 0.015f) - 0.050f, 0.02f)
            // des volutes en quatre endroits
            for (k in 0..3) {
                val c = (45f + 90f * k) * (PI / 180).toFloat(); val u = (x * cos(c) + y * sin(c)) - RING; val v = abs(-x * sin(c) + y * cos(c)); if (abs(u) > 0.5f || v > 0.75f) continue
                d = smin(d, ell(u - 0.09f, v, z - 0.07f, 0.150f, 0.105f, 0.110f), 0.03f)
                d = min(d, ell(u - 0.13f, v - 0.175f, z - 0.05f, 0.095f, 0.095f, 0.085f)); d = min(d, ell(u - 0.10f, v - 0.335f, z - 0.03f, 0.065f, 0.065f, 0.060f))
                d = min(d, len(max(0f, len2(u - 0.10f, v - 0.50f) - 0.085f) + max(0f, 0.085f - len2(u - 0.10f, v - 0.50f)), z - 0.03f, 0f) - 0.040f)
            }
            return d
        }
        override fun mat(x: Float, y: Float, z: Float) = 0
    }
    private object Stage3 : Solid {
        override fun d(x: Float, y: Float, z: Float): Float {
            val r = len2(x, z)
            var d = smax(r - 1.40f, abs(y + 0.115f) - 0.085f, 0.05f)
            d = min(d, len2(r - 1.41f, y + 0.045f) - 0.052f); return min(d, len2(r - 1.44f, y + 0.190f) - 0.040f)
        }
        override fun mat(x: Float, y: Float, z: Float) = if (len2(x, z) < 1.350f && y > -0.06f) 2 else 0
    }
    private object Star : Solid {
        override fun d(x: Float, y: Float, z: Float): Float {
            // l'angle ramené à une demi-branche
            val s = (2 * PI / 5).toFloat(); var a = atan2(x, y); a = abs(((a / s + 100.5f) % 1f - 0.5f) * s); val r = len2(x, y)
            val px = r * sin(a); val py = r * cos(a); val nx = 0.809f; val ny = 0.588f
            val flat = px * nx + (py - 0.80f) * ny
            return smax(flat, abs(z) - 0.20f + 0.20f * r, 0.14f) - 0.09f
        }
    }
    private object Feather : Solid {
        override fun d(x: Float, y: Float, z: Float): Float {
            val bx = x - 0.16f * y * y; val bz = z - 0.12f * y * y
            val t = ((y + 0.62f) / 1.62f).coerceIn(0f, 1f); val w = 0.36f * sin(PI.toFloat() * smooth(t * 0.96f + 0.02f).let { Math.pow(it.toDouble(), 0.72).toFloat() }) + 0.004f
            val barb = 0.030f * abs(((y * 6.5f - abs(bx) * 7f) % 1f + 1f) % 1f - 0.5f)
            var d = smax(abs(bx) - w + barb * 2f, max(abs(bz - 0.10f * abs(bx)) - 0.012f - barb * 0.35f, max(-0.64f - y, y - 1.02f)), 0.02f) * 0.8f
            d = min(d, capsule(bx, y, bz, 0f, -0.98f, 0f, 0f, 0.86f, 0f, 0.0165f)); return d
        }
        override fun mat(x: Float, y: Float, z: Float) = if (abs(x - 0.16f * y * y) < 0.024f) 1 else 0
    }

    /** Un tube qui suit des points, d'épaisseur [r0] à [r1]. */
    private fun chain(x: Float, y: Float, z: Float, c: FloatArray, r0: Float, r1: Float): Float {
        var d = 9f; val n = c.size / 3 - 1
        for (i in 0 until n) { val a = i * 3; val u = c[a + 3] - c[a]; val v = c[a + 4] - c[a + 1]; val w = c[a + 5] - c[a + 2]; val t = (((x - c[a]) * u + (y - c[a + 1]) * v + (z - c[a + 2]) * w) / (u * u + v * v + w * w)).coerceIn(0f, 1f)
            d = min(d, len(x - c[a] - u * t, y - c[a + 1] - v * t, z - c[a + 2] - w * t) - (r0 + (r1 - r0) * (i + t) / n)) }
        return d
    }
}
