package com.goodbrainrot.app.ui.arena

import com.goodbrainrot.app.ui.dino.Prim
import com.goodbrainrot.app.ui.dino.ball
import com.goodbrainrot.app.ui.dino.roll
import com.goodbrainrot.app.ui.garden.SN
import com.goodbrainrot.app.ui.garden.sstep
import com.goodbrainrot.app.ui.toy.rgb
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sqrt

/** Le squelette, le même pour tous ; les os doubles sont donnés à gauche (x positif). */
internal object Bone {
    const val HIPS = 0; const val CHEST = 1; const val HEAD = 2; const val JAW = 3
    const val EAR = 4            // gauche 4, 5 ; droite 6, 7
    const val ARM = 8            // bras, avant-bras, main : gauche 8-10, droite 11-13
    const val LEG = 14           // cuisse, jambe, pied : gauche 14-16, droite 17-19
    const val TAIL = 20          // 20 à 23
    const val SCARF = 24         // deux pans de quatre os
    const val COUNT = 32
    fun other(b: Int) = when (b) { 4, 5 -> b + 2; in 8..10, in 14..16 -> b + 3; else -> b }
}

/** Un point de la peau à peindre : sa place, sa normale, son os ; il reçoit une couleur et une longueur de poil. */
internal class Spot { var x = 0f; var y = 0f; var z = 0f; var nx = 0f; var ny = 0f; var nz = 0f; var bone = 0; var u = 0f; var v = 0f
    var r = 0f; var g = 0f; var b = 0f; var len = 0f
    val ax get() = abs(x)
    fun set(c: FloatArray) { r = c[0]; g = c[1]; b = c[2] }
    fun mix(c: FloatArray, t: Float) { val k = t.coerceIn(0f, 1f); r += (c[0] - r) * k; g += (c[1] - g) * k; b += (c[2] - b) * k }
    fun dark(t: Float) { r *= 1f - t; g *= 1f - t; b *= 1f - t }
    fun far(px: Float, py: Float, pz: Float, sx: Float = 1f, sy: Float = 1f, sz: Float = 1f): Float { val a = (ax - px) / sx; val b = (y - py) / sy; val c = (z - pz) / sz; return sqrt(a * a + b * b + c * c) }
}

/** Oreille en feuille creuse : base et milieu (os), bout, demi-largeur, creux, avancée de la face ; [lop] : retombe. */
internal class Ear(val base: FloatArray, val tip: FloatArray, val wide: Float, val cup: Float, val face: FloatArray, val round: Float = 0.5f)

/** L'anatomie d'une espèce, debout, bras écartés. Tout est décrit à gauche ; l'autre côté est le reflet. */
internal class Anatomy {
    val body = ArrayList<Prim>(); val comb = ArrayList<FloatArray>(); val head = ArrayList<Prim>(); val paw = ArrayList<Prim>(); val foot = ArrayList<Prim>()
    /** Griffes : base, pointe, rayon, os. */
    val claws = ArrayList<FloatArray>()
    val shoulder = FloatArray(3); val elbow = FloatArray(3); val hand = FloatArray(3); val hip = FloatArray(3); val knee = FloatArray(3); val ankle = FloatArray(3)
    val grip = floatArrayOf(0.62f, 0.78f, 0f)                     // sens du manche dans le poing, au repos
    var waist = 0.5f; val neck = FloatArray(3); val tail = FloatArray(12)
    val eye = FloatArray(4); val look = floatArrayOf(0.45f, 0.05f, 1f, 0.10f); var iris = 0.60f; var pupil = 0.36f; var irisCol = rgb(0x5A3418)
    val nose = FloatArray(5); var noseCol = rgb(0x1D1614)
    /** Gueule : hauteur, axe z, demi-angle, courbure ; ouverture, trait. */
    val mouth = floatArrayOf(0f, 0f, 0.9f, 0.02f); val gape = floatArrayOf(0.07f, 0.0045f)
    val brow = floatArrayOf(0f, 0f, 0.05f, 0.012f)
    val ears = ArrayList<Ear>()
    /** Haut du crâne : là où se pose une coiffe ; largeur de la tête à cet endroit. */
    var crown = 1.4f; var crownZ = 0f; var girth = 0.2f; var scale = 1f; var fine = 4.6f
    /** Cou : hauteur de l'écharpe, rayon de départ. */
    var scarfY = 0f; var scarfDrop = 0.06f
    /** Hauteur de l'écharpe dans la direction [t] (0 : devant, où elle descend). */
    fun ringY(t: Float) = scarfY + 0.012f - scarfDrop * (0.5f + 0.5f * cos(t)).let { it * it }
    var paint: Spot.() -> Unit = {}
    var beak = false

    fun b(bone: Int, k: Float, x: Float, y: Float, z: Float, rx: Float, ry: Float, rz: Float, dx: Float = 0f, dy: Float = -1f, dz: Float = 0f) { body.add(ball(bone, k, x, y, z, rx, ry, rz)); comb.add(floatArrayOf(dx, dy, dz)) }
    fun r(bone: Int, k: Float, a: FloatArray, b: FloatArray, r0: Float, r1: Float) { body.add(roll(bone, k, a[0], a[1], a[2], b[0], b[1], b[2], r0, r1)); comb.add(floatArrayOf(b[0] - a[0], b[1] - a[1], b[2] - a[2])) }
    fun h(k: Float, x: Float, y: Float, z: Float, rx: Float, ry: Float, rz: Float) { head.add(ball(Bone.HEAD, k, x, y, z, rx, ry, rz)) }
    fun put(a: FloatArray, x: Float, y: Float, z: Float) { a[0] = x; a[1] = y; a[2] = z }

    /** Bras : épaule, coude, main ; rayons à l'épaule, au coude, au poignet. */
    fun arm(k: Float, r0: Float, r1: Float, r2: Float) { r(Bone.ARM, k, shoulder, elbow, r0, r1); r(Bone.ARM + 1, 0.05f, elbow, hand, r1, r2) }
    fun leg(k: Float, r0: Float, r1: Float, r2: Float) { r(Bone.LEG, k, hip, knee, r0, r1); r(Bone.LEG + 1, 0.05f, knee, ankle, r1, r2) }

    /** Poing refermé sur un manche : paume, quatre doigts qui s'enroulent, un pouce ; griffes si [claw] > 0. */
    fun fist(size: Float, fingers: Int, claw: Float) {
        val fx = hand[0] - elbow[0]; val fy = hand[1] - elbow[1]; val fz = hand[2] - elbow[2]; val l = sqrt(fx * fx + fy * fy + fz * fz); val f = floatArrayOf(fx / l, fy / l, fz / l)
        val gl = sqrt(grip[0] * grip[0] + grip[1] * grip[1]); var gx = grip[0] / gl; var gy = grip[1] / gl; val k = gx * f[0] + gy * f[1]; gx -= k * f[0]; gy -= k * f[1]; var gz = -k * f[2]; val m = sqrt(gx * gx + gy * gy + gz * gz); gx /= m; gy /= m; gz /= m
        // vers la paume (devant)
        val px = f[1] * gz - f[2] * gy; val py = f[2] * gx - f[0] * gz; val pz = f[0] * gy - f[1] * gx; val s = if (pz < 0f) -1f else 1f
        fun at(a: Float, b: Float, c: Float) = floatArrayOf(hand[0] + (f[0] * a + gx * b + px * s * c) * size, hand[1] + (f[1] * a + gy * b + py * s * c) * size, hand[2] + (f[2] * a + gz * b + pz * s * c) * size)
        val c = at(-0.10f, 0f, -0.12f); paw.add(ball(Bone.ARM + 2, 0f, c[0], c[1], c[2], size * 0.92f, size * 0.92f, size * 0.86f))
        val w = at(-1.1f, 0f, -0.1f); paw.add(roll(Bone.ARM + 2, size * 0.5f, w[0], w[1], w[2], c[0], c[1], c[2], size * 0.72f, size * 0.74f))
        for (i in 0 until fingers) { val o = (i - (fingers - 1) / 2f) * 1.72f / fingers; val a = at(0.48f, o, 0.05f); val b = at(0.56f, o * 0.92f, 0.62f); val e = at(0.10f, o * 0.86f, 0.92f); val q = size * 0.86f / fingers
            paw.add(roll(Bone.ARM + 2, size * 0.13f, a[0], a[1], a[2], b[0], b[1], b[2], q, q)); paw.add(roll(Bone.ARM + 2, size * 0.10f, b[0], b[1], b[2], e[0], e[1], e[2], q, q * 0.86f))
            if (claw > 0f) { val t = at(-0.24f, o * 0.84f, 1.02f + claw); claws.add(floatArrayOf(e[0], e[1], e[2], t[0], t[1], t[2], q * 0.62f, Bone.ARM + 2f)) } }
        val a = at(0.05f, 0.62f, 0.25f); val b = at(0.36f, 0.72f, 0.72f); paw.add(roll(Bone.ARM + 2, size * 0.2f, a[0], a[1], a[2], b[0], b[1], b[2], size * 0.30f, size * 0.24f))
    }
    /** Pied : talon, plante, orteils. */
    fun sole(w: Float, h: Float, len: Float, toes: Int, claw: Float, turn: Float = 0.12f) {
        val x = ankle[0]; foot.add(ball(Bone.LEG + 2, 0f, x, h, 0.02f, w * 0.86f, h * 0.98f, w * 0.95f)); foot.add(ball(Bone.LEG + 2, w * 0.6f, x + turn * len * 0.5f, h * 0.86f, len * 0.48f, w, h * 0.84f, len * 0.52f))
        foot.add(roll(Bone.LEG + 2, w * 0.6f, x, h * 2.4f, 0f, x, h, 0.01f, w * 0.80f, w * 0.84f))
        for (i in 0 until toes) { val o = (i - (toes - 1) / 2f) / (toes / 2f); val q = w * 1.05f / toes; val tx = x + turn * len + o * w * 0.76f; val tz = len * (0.98f - 0.16f * o * o); foot.add(ball(Bone.LEG + 2, q * 0.5f, tx, h * 0.62f, tz, q, h * 0.60f, q * 1.25f)); if (claw > 0f) claws.add(floatArrayOf(tx, h * 0.62f, tz + q * 0.9f, tx + turn * 0.1f, h * 0.34f, tz + q * 0.9f + claw, q * 0.42f, Bone.LEG + 2f)) }
    }
}

/** Les dix espèces. Couleur, longueur du poil, taches : la fonction [Anatomy.paint] de chacune. */
internal object Zoo {
    private fun soft(a: Float, b: Float, x: Float) = sstep(a, b, x)
    private fun patch(s: Spot, f: Float) = SN.fbm3(s.x * f + 9f, s.y * f + 3f, s.z * f + 5f, 3, 17)
    /** Tout ce que les pelages ont en commun : nuances, dessous plus sombre, tour de l'œil ras. */
    private fun finish(a: Anatomy, s: Spot, inner: Float = 0.98f, outer: Float = 1.45f) {
        val v = patch(s, 3.4f); s.dark((if (s.bone == Bone.HEAD) 0.08f else 0.24f) * (0.62f - v).coerceIn(0f, 0.6f))
        // sous l'écharpe, le poil est couché
        if (s.bone <= Bone.CHEST) s.len *= 0.25f + 0.75f * soft(0.02f, 0.075f, abs(s.y - a.ringY(atan2(s.x, s.z + 0.01f))))
        if (s.bone == Bone.HEAD) { val d = s.far(a.eye[0], a.eye[1], a.eye[2]) / a.eye[3]; s.len *= soft(inner, outer, d) }
    }

    fun of(k: Kind, c: Coat): Anatomy { val a = Anatomy(); val main = rgb(c.main); val pale = rgb(c.pale); when (k) { Kind.FLOP -> rabbit(a, main, pale); else -> bear(a, main, pale) }; return a }

    /** Boumbo, l'ours : une masse, un petit front, un museau clair, des bras lourds. */
    private fun bear(a: Anatomy, main: FloatArray, pale: FloatArray) = with(a) {
        put(shoulder, 0.225f, 0.935f, -0.01f); put(elbow, 0.460f, 0.720f, 0.0f); put(hand, 0.660f, 0.515f, 0.06f); put(hip, 0.175f, 0.36f, 0f); put(knee, 0.215f, 0.215f, 0.03f); put(ankle, 0.225f, 0.085f, 0.01f)
        waist = 0.52f; put(neck, 0f, 1.06f, 0.0f)
        b(Bone.HIPS, 0f, 0f, 0.43f, -0.015f, 0.345f, 0.305f, 0.315f); b(Bone.HIPS, 0.16f, 0f, 0.50f, 0.09f, 0.285f, 0.275f, 0.265f); b(Bone.CHEST, 0.18f, 0f, 0.78f, -0.01f, 0.300f, 0.27f, 0.262f); b(Bone.CHEST, 0.14f, 0f, 0.97f, -0.02f, 0.225f, 0.165f, 0.195f)
        fine = 10.5f; arm(0.10f, 0.128f, 0.112f, 0.090f); leg(0.12f, 0.175f, 0.135f, 0.118f); fist(0.102f, 4, 0.20f); sole(0.118f, 0.068f, 0.175f, 5, 0.030f)
        for (i in 0..3) { tail[i * 3] = 0f; tail[i * 3 + 1] = 0.42f - i * 0.012f; tail[i * 3 + 2] = -0.29f - i * 0.028f }; b(Bone.TAIL + 1, 0.05f, 0f, 0.41f, -0.345f, 0.075f, 0.075f, 0.075f, 0f, -0.4f, -1f)
        // tête : crâne large, joues, front, museau long
        h(0f, 0f, 1.265f, 0.0f, 0.245f, 0.225f, 0.235f); h(0.09f, 0.125f, 1.185f, 0.045f, 0.135f, 0.125f, 0.145f); h(0.06f, 0f, 1.185f, 0.225f, 0.112f, 0.090f, 0.165f); h(0.05f, 0f, 1.140f, 0.205f, 0.088f, 0.058f, 0.130f); h(0.07f, 0.082f, 1.325f, 0.160f, 0.075f, 0.042f, 0.060f); h(0.08f, 0f, 1.09f, -0.01f, 0.17f, 0.12f, 0.16f)
        eye.let { it[0] = 0.098f; it[1] = 1.268f; it[2] = 0.176f; it[3] = 0.060f }; look[0] = 0.36f; irisCol = rgb(0x5A3216); iris = 0.60f; pupil = 0.40f
        nose[0] = 1.225f; nose[1] = 0.378f; nose[2] = 0.050f; nose[3] = 0.036f; nose[4] = 0.034f
        mouth[0] = 1.142f; mouth[1] = 0.19f; mouth[2] = 0.98f; mouth[3] = 0.052f; gape[0] = 0.052f; gape[1] = 0.0036f
        brow.let { it[0] = 0.098f; it[1] = 1.345f; it[2] = 0.042f; it[3] = 0.011f }
        ears.add(Ear(floatArrayOf(0.150f, 1.405f, -0.01f), floatArrayOf(0.215f, 1.525f, -0.02f), 0.072f, 0.035f, floatArrayOf(0.35f, 0f, 1f), 0.42f))
        crown = 1.475f; girth = 0.225f; scarfY = 1.045f; scale = 1.02f
        paint = {
            set(main); val belly = soft(1.05f, 0.62f, far(0f, 0.60f, 0.24f, 0.30f, 0.38f, 0.30f)); len = 0.062f
            when {
                bone == Bone.HEAD || bone == Bone.JAW -> { val m = soft(1.22f, 0.80f, far(0f, 1.182f, 0.27f, 0.125f, 0.112f, 0.17f)); mix(pale, m); mix(pale, 0.30f * soft(1f, 0.4f, far(0f, 1.26f, 0.20f, 0.10f, 0.10f, 0.1f))); len = 0.040f + 0.022f * soft(0.10f, 0.20f, ax) * soft(1.30f, 1.15f, y); len *= 1f - 0.86f * soft(1.45f, 0.85f, far(0f, 1.182f, 0.27f, 0.125f, 0.112f, 0.17f)); if (z > 0.33f) len *= 0.4f }
                bone >= Bone.EAR && bone < Bone.ARM -> { len = 0.030f; if (u > 0f) { mix(pale, 0.55f * soft(1f, 0.5f, u)); dark(0.25f * soft(0.9f, 0.3f, u)); len = 0.018f } }
                bone in Bone.ARM..Bone.ARM + 7 -> { dark(0.30f * soft(0.72f, 0.55f, y)); len = 0.052f - 0.026f * soft(0.60f, 0.52f, y) }
                bone >= Bone.LEG && bone < Bone.TAIL -> { dark(0.30f * soft(0.28f, 0.08f, y)); len = 0.046f - 0.026f * soft(0.16f, 0.07f, y) }
                else -> { mix(pale, 0.62f * belly); len = 0.060f - 0.012f * belly }
            }
            finish(a, this)
        }
    }

    /** Lilou, la lapine : fine, longues oreilles, gros yeux, ventre crème. */
    private fun rabbit(a: Anatomy, main: FloatArray, pale: FloatArray) = with(a) {
        val rose = rgb(0xD98F80)
        put(shoulder, 0.125f, 0.720f, 0f); put(elbow, 0.290f, 0.585f, 0.0f); put(hand, 0.425f, 0.445f, 0.05f); put(hip, 0.115f, 0.33f, 0f); put(knee, 0.150f, 0.185f, 0.045f); put(ankle, 0.150f, 0.065f, -0.005f)
        waist = 0.46f; put(neck, 0f, 0.835f, 0.0f)
        b(Bone.HIPS, 0f, 0f, 0.345f, -0.02f, 0.185f, 0.190f, 0.180f); b(Bone.CHEST, 0.16f, 0f, 0.585f, 0.0f, 0.148f, 0.180f, 0.135f); b(Bone.CHEST, 0.10f, 0f, 0.765f, 0f, 0.092f, 0.10f, 0.090f)
        arm(0.06f, 0.062f, 0.050f, 0.044f); leg(0.09f, 0.118f, 0.080f, 0.056f); fist(0.058f, 3, 0f); sole(0.060f, 0.042f, 0.205f, 3, 0f, 0.10f)
        for (i in 0..3) { tail[i * 3] = 0f; tail[i * 3 + 1] = 0.33f + i * 0.015f; tail[i * 3 + 2] = -0.18f - i * 0.03f }; b(Bone.TAIL + 1, 0.02f, 0f, 0.355f, -0.245f, 0.072f, 0.075f, 0.068f, 0f, 0.5f, -1f)
        h(0f, 0f, 1.020f, -0.005f, 0.185f, 0.178f, 0.185f); h(0.07f, 0.090f, 0.950f, 0.055f, 0.105f, 0.088f, 0.110f); h(0.05f, 0f, 0.955f, 0.150f, 0.078f, 0.064f, 0.088f); h(0.03f, 0.030f, 0.940f, 0.205f, 0.040f, 0.034f, 0.036f); h(0.05f, 0.075f, 1.085f, 0.120f, 0.062f, 0.040f, 0.050f)
        eye.let { it[0] = 0.094f; it[1] = 1.032f; it[2] = 0.116f; it[3] = 0.066f }; look[0] = 0.62f; look[3] = 0.16f; irisCol = rgb(0x4A3020); iris = 0.60f; pupil = 0.42f
        nose[0] = 0.978f; nose[1] = 0.236f; nose[2] = 0.022f; nose[3] = 0.015f; nose[4] = 0.015f; noseCol = rgb(0xC77F78)
        mouth[0] = 0.922f; mouth[1] = 0.12f; mouth[2] = 0.44f; mouth[3] = 0.020f; gape[0] = 0.046f; gape[1] = 0.0028f
        brow.let { it[0] = 0.098f; it[1] = 1.125f; it[2] = 0.034f; it[3] = 0.008f }
        ears.add(Ear(floatArrayOf(0.070f, 1.150f, -0.035f), floatArrayOf(0.200f, 1.640f, -0.13f), 0.074f, 0.055f, floatArrayOf(0.35f, 0.15f, 1f), 0.72f))
        crown = 1.190f; crownZ = -0.01f; girth = 0.170f; scarfY = 0.800f; scarfDrop = 0.045f; scale = 1.13f; fine = 13f
        paint = {
            set(main); val belly = soft(1.10f, 0.72f, far(0f, 0.52f, 0.16f, 0.140f, 0.30f, 0.17f)); len = 0.036f
            when {
                bone == Bone.HEAD || bone == Bone.JAW -> { mix(pale, 0.85f * soft(1.25f, 0.85f, far(0f, 0.935f, 0.18f, 0.10f, 0.066f, 0.13f))); mix(pale, 0.55f * soft(1.75f, 1.2f, far(eye[0], eye[1], eye[2]) / eye[3])); mix(rose, 0.18f * soft(1f, 0.3f, far(0.13f, 0.965f, 0.12f, 0.06f, 0.05f, 0.08f))); len = 0.028f * (1f - 0.84f * soft(1.45f, 0.8f, far(0f, 0.948f, 0.19f, 0.085f, 0.062f, 0.10f))) }
                bone >= Bone.EAR && bone < Bone.ARM -> { len = 0.018f; if (u > 0f) { mix(rose, 0.95f * soft(0.98f, 0.70f, u)); mix(rgb(0xF0B8A4), 0.35f * soft(0.55f, 0.1f, u)); len = 0.018f * soft(0.62f, 0.95f, u) } }
                bone in Bone.ARM..Bone.ARM + 7 -> { mix(pale, 0.35f * soft(0.50f, 0.42f, y)); len = 0.026f - 0.012f * soft(0.50f, 0.43f, y) }
                bone >= Bone.LEG && bone < Bone.TAIL -> { mix(pale, 0.30f * soft(0.12f, 0.04f, y)); len = 0.034f - 0.020f * soft(0.20f, 0.07f, y) }
                bone >= Bone.TAIL -> { set(floatArrayOf(0.97f, 0.95f, 0.92f)); len = 0.070f }
                else -> { mix(pale, belly); len = 0.036f + 0.010f * belly }
            }
            finish(a, this)
        }
    }
}
