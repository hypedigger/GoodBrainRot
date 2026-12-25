package com.goodbrainrot.app.ui.mine

import com.goodbrainrot.app.ui.ball.BallKind
import com.goodbrainrot.app.ui.ball.Clay
import com.goodbrainrot.app.ui.ball.PI_F
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// « Mine de rien » — les squelettes de dinosaures : quatre animaux, sept morceaux chacun, tous modelés à leur place (le même
// repère pour les sept : assembler, c'est les poser au même endroit). L'animal regarde vers +z, ses pieds sont en y = 0.
// ===========================================================================
internal object MineBones {
    const val DINOS = 4; const val PARTS = 7; const val ALL = (1 shl PARTS) - 1
    /** Tête, cou, côtes, bassin, queue, pattes de devant, pattes de derrière. */
    val PART = arrayOf("skull", "neck", "ribs", "hips", "tail", "fore", "hind")
    val DINO = arrayOf("rex", "horns", "long", "plates")

    private fun Clay.ivory(k: Float = 1f): Clay { ct(k).mt(Mat.BONE, 0.24f); return this }
    private fun Clay.dark(): Clay = c(0x2A1C12).mt(Mat.BONE, 0.05f)

    /** L'échine d'un animal : des points (z, y), le rayon des vertèbres et la hauteur de leur épine le long du dos. */
    private class Spine(val z: FloatArray, val y: FloatArray, val r: FloatArray, val s: FloatArray) {
        private fun pick(a: FloatArray, t: Float): Float { val u = t.coerceIn(0f, a.size - 1.001f); val i = u.toInt(); val f = u - i; val p = a[max(0, i - 1)]; val q = a[i]; val b = a[i + 1]; val c = a[kotlin.math.min(a.size - 1, i + 2)]; return 0.5f * (2f * q + (b - p) * f + (2f * p - 5f * q + 4f * b - c) * f * f + (3f * q - p - 3f * b + c) * f * f * f) }
        fun z(t: Float) = pick(z, t); fun y(t: Float) = pick(y, t); fun r(t: Float) = pick(r, t).coerceAtLeast(0.012f); fun s(t: Float) = pick(s, t).coerceAtLeast(0f)
        fun lean(t: Float): Float { val a = z(t + 0.05f) - z(t - 0.05f); val b = y(t + 0.05f) - y(t - 0.05f); return kotlin.math.atan2(b, a) * 180f / PI_F }
        /** Des vertèbres qui se touchent, d'un point de l'échine à l'autre. */
        fun Clay.row(from: Float, to: Float) {
            var t = from; var n = 0
            while (t < to) {
                val r = r(t); val h = s(t); at(0f, y(t), z(t), rx = 180f - lean(t)) {
                    ivory(0.94f + 0.06f * (n % 2)); ball(0f, 0f, 0f, r, r * 0.92f, r * 0.60f, 8, 12); ivory(0.88f); ball(0f, 0f, r * 0.55f, r * 0.80f, r * 0.74f, r * 0.30f, 6, 10)
                    ivory(); if (h > 0.02f) at(0f, -r * 0.5f, 0f, rx = 180f - 12f) { box(0f, h * 0.5f + r * 0.2f, 0f, r * 0.20f, h * 0.5f + r * 0.35f, r * 0.42f, r * 0.17f, 1f, 0.80f) }
                    if (r > 0.045f) for (s in intArrayOf(-1, 1)) ball(s * r * 1.05f, -r * 0.22f, 0f, r * 0.42f, r * 0.24f, r * 0.28f, 5, 8)
                }
                val ds = sqrt((z(t + 0.02f) - z(t)).let { it * it } + (y(t + 0.02f) - y(t)).let { it * it }).coerceAtLeast(1e-4f) / 0.02f; t += r * 1.52f / ds; n++
            }
        }
    }
    /** Un os long : un fût un peu cambré, une tête ronde à chaque bout. */
    private fun Clay.long(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, r: Float, bow: Float = 0.03f) {
        ivory(); worm(floatArrayOf(x0, y0, z0, (x0 * 2f + x1) / 3f, (y0 * 2f + y1) / 3f, (z0 * 2f + z1) / 3f + bow, (x0 + x1 * 2f) / 3f, (y0 + y1 * 2f) / 3f, (z0 + z1 * 2f) / 3f + bow, x1, y1, z1), r, r * 0.88f, 10)
        ball(x0, y0, z0, r * 1.62f, r * 1.42f, r * 1.55f, 8, 12); for (s in intArrayOf(-1, 1)) ball(x1 + s * r * 0.62f, y1, z1, r * 1.05f, r * 1.15f, r * 1.35f, 7, 10)
    }
    private fun Clay.foot(x: Float, y: Float, z: Float, len: Float, r: Float, toes: Int = 3, claw: Boolean = true) {
        for (i in 0 until toes) { val a = (i - (toes - 1) / 2f) * 0.42f; val dx = sin(a); val dz = cos(a); ivory(0.96f); rod(x + dx * r, y, z + dz * r, x + dx * len * 0.55f, r * 0.85f, z + dz * len * 0.55f, r * 0.80f, r * 0.72f, 8); ball(x + dx * len * 0.55f, r * 0.85f, z + dz * len * 0.55f, r * 0.90f, r * 0.82f, r * 0.90f, 6, 9); rod(x + dx * len * 0.60f, r * 0.8f, z + dz * len * 0.60f, x + dx * len * 0.86f, r * 0.62f, z + dz * len * 0.86f, r * 0.66f, r * 0.58f, 8); if (claw) { ivory(0.74f); rod(x + dx * len * 0.90f, r * 0.62f, z + dz * len * 0.90f, x + dx * len * 1.08f, r * 0.34f, z + dz * len * 1.08f, r * 0.52f, r * 0.12f, 7) } }
    }
    /** Une patte : cuisse, jambe (deux os), pied. */
    private fun Clay.leg(x: Float, hip: FloatArray, knee: FloatArray, heel: FloatArray, r: Float, toe: Float, toes: Int = 3) {
        long(x * 0.78f, hip[1], hip[0], x * 1.04f, knee[1], knee[0], r); long(x * 1.04f, knee[1] - r * 1.5f, knee[0], x, heel[1], heel[0], r * 0.78f, -0.02f); ivory(0.92f); rod(x * 1.04f + r * 0.9f, knee[1] - r * 2f, knee[0] - r * 0.4f, x + r * 0.7f, heel[1] + r, heel[0] - r * 0.3f, r * 0.30f, r * 0.26f, 7)
        ivory(); if (heel[1] > r * 2.4f) { for (s in -1..1) rod(x + s * r * 0.55f, heel[1] - r, heel[0] + r * 0.3f, x + s * r * 0.75f, r * 1.5f, heel[0] + toe * 0.24f, r * 0.42f, r * 0.42f, 7); foot(x, r * 1.3f, heel[0] + toe * 0.22f, toe, r * 0.72f, toes) } else foot(x, heel[1] * 0.7f, heel[0], toe, r * 0.75f, toes)
    }
    private fun Clay.ribs(sp: Spine, from: Float, to: Float, n: Int, wide: Float, deep: Float, r: Float) {
        for (i in 0 until n) {
            val t = from + (to - from) * i / (n - 1f); val k = sin((0.22f + 0.70f * i / (n - 1f)) * PI_F); val y = sp.y(t); val z = sp.z(t); val w = wide * (0.62f + 0.38f * k); val h = deep * (0.50f + 0.50f * k); ivory(0.96f + 0.04f * (i % 2))
            for (s in intArrayOf(-1, 1)) worm(floatArrayOf(s * 0.03f, y + 0.01f, z, s * w * 0.55f, y + 0.015f, z - 0.02f, s * w * 0.93f, y - h * 0.22f, z - 0.03f, s * w, y - h * 0.50f, z - 0.01f, s * w * 0.84f, y - h * 0.78f, z + 0.05f, s * w * 0.42f, y - h * 0.97f, z + 0.10f), r, r * 0.72f, 8)
        }
        // le bréchet, et les omoplates
        ivory(0.92f); val a = sp.z(from + (to - from) * 0.10f) + 0.08f; val b = sp.z(from + (to - from) * 0.62f) + 0.1f; val ya = sp.y(from) - deep * 0.80f; rod(0f, ya + 0.02f, a, 0f, ya - deep * 0.12f, b, r * 1.5f, r * 1.0f, 9)
        ivory(); for (s in intArrayOf(-1, 1)) at(s * wide * 0.92f, sp.y(from) - deep * 0.28f, sp.z(from) - 0.02f, rx = -26f, rz = s * 12f) { ball(0f, 0f, 0f, r * 0.75f, deep * 0.36f, wide * 0.19f, 9, 14); ball(0f, deep * 0.24f, 0f, r * 0.62f, deep * 0.12f, wide * 0.25f, 7, 12); ball(0f, -deep * 0.32f, 0.01f, r * 1.1f, r * 1.2f, wide * 0.14f, 7, 10) }
    }
    private fun Clay.pelvis(sp: Spine, t: Float, w: Float, h: Float) {
        val y = sp.y(t); val z = sp.z(t); ivory(); for (s in intArrayOf(-1, 1)) { at(s * w * 0.62f, y - h * 0.02f, z, rz = s * 10f) { ball(0f, h * 0.06f, 0f, w * 0.13f, h * 0.30f, h * 0.56f, 9, 16); ball(0f, h * 0.20f, h * 0.24f, w * 0.10f, h * 0.17f, h * 0.36f, 7, 12); ball(0f, h * 0.16f, -h * 0.28f, w * 0.10f, h * 0.17f, h * 0.30f, 7, 12); ball(0f, -h * 0.18f, 0f, w * 0.17f, h * 0.22f, h * 0.22f, 7, 12) }; ivory(0.9f); at(s * w * 0.70f, y - h * 0.34f, z, rz = -90f) { ring(0f, 0f, 0f, h * 0.17f, h * 0.075f, n = 18, m0 = 7) }; ivory(); rod(s * w * 0.62f, y - h * 0.30f, z + h * 0.10f, s * w * 0.12f, y - h * 1.02f, z + h * 0.52f, h * 0.095f, h * 0.085f, 9); rod(s * w * 0.62f, y - h * 0.30f, z - h * 0.12f, s * w * 0.14f, y - h * 0.98f, z - h * 0.62f, h * 0.085f, h * 0.070f, 9) }
        ball(0f, y - h * 1.02f, z + h * 0.52f, w * 0.20f, h * 0.10f, h * 0.16f, 6, 10)
    }
    /** Orbite sombre dans un bourrelet d'os. */
    private fun Clay.socket(x: Float, y: Float, z: Float, r: Float, turn: Float) { for (s in intArrayOf(-1, 1)) at(s * x, y, z, ry = s * turn) { ivory(1.04f); at(0f, 0f, 0f, rx = 90f) { ring(0f, 0f, 0f, r, r * 0.30f, r * 0.34f, 20, 8) }; dark(); ball(0f, 0f, -r * 0.10f, r * 0.96f, r * 0.96f, r * 0.30f, 7, 14) } }
    private fun Clay.tooth(x: Float, y: Float, z: Float, h: Float, r: Float, up: Boolean) { c(0xF6ECD2).mt(Mat.BONE, 0.45f); at(x, y, z, rx = if (up) 0f else 180f) { pot(r, 0f, r * 0.82f, h * 0.55f, 0f, h, seg = 8) } }

    // ------------------------------------------------------------------ les quatre animaux
    private val REX = Spine(floatArrayOf(1.62f, 1.40f, 1.05f, 0.62f, 0.10f, -0.42f, -1.00f, -1.65f, -2.30f, -2.95f), floatArrayOf(2.28f, 2.12f, 1.92f, 1.80f, 1.74f, 1.68f, 1.62f, 1.60f, 1.66f, 1.80f), floatArrayOf(0.085f, 0.095f, 0.105f, 0.110f, 0.110f, 0.105f, 0.090f, 0.070f, 0.048f, 0.026f), floatArrayOf(0.05f, 0.10f, 0.16f, 0.20f, 0.20f, 0.18f, 0.12f, 0.08f, 0.04f, 0f))
    private val HORNS = Spine(floatArrayOf(1.42f, 1.28f, 1.05f, 0.60f, 0.05f, -0.50f, -1.05f, -1.60f, -2.10f, -2.55f), floatArrayOf(1.36f, 1.38f, 1.42f, 1.52f, 1.58f, 1.50f, 1.30f, 1.04f, 0.80f, 0.62f), floatArrayOf(0.095f, 0.10f, 0.105f, 0.110f, 0.110f, 0.105f, 0.090f, 0.068f, 0.046f, 0.024f), floatArrayOf(0.05f, 0.09f, 0.13f, 0.16f, 0.16f, 0.14f, 0.09f, 0.06f, 0.03f, 0f))
    private val LONG = Spine(floatArrayOf(2.28f, 2.16f, 1.90f, 1.42f, 0.90f, 0.42f, -0.10f, -0.62f, -1.20f, -1.90f, -2.60f, -3.20f), floatArrayOf(3.10f, 2.98f, 2.62f, 2.10f, 1.76f, 1.64f, 1.66f, 1.60f, 1.34f, 1.02f, 0.86f, 0.90f), floatArrayOf(0.060f, 0.066f, 0.076f, 0.090f, 0.105f, 0.115f, 0.115f, 0.108f, 0.086f, 0.056f, 0.034f, 0.018f), floatArrayOf(0.02f, 0.03f, 0.05f, 0.07f, 0.10f, 0.13f, 0.14f, 0.12f, 0.07f, 0.03f, 0.01f, 0f))
    private val PLATES = Spine(floatArrayOf(1.70f, 1.52f, 1.20f, 0.72f, 0.15f, -0.45f, -1.00f, -1.55f, -2.10f, -2.65f), floatArrayOf(0.92f, 0.98f, 1.12f, 1.42f, 1.72f, 1.76f, 1.56f, 1.28f, 1.12f, 1.12f), floatArrayOf(0.060f, 0.070f, 0.085f, 0.105f, 0.112f, 0.108f, 0.090f, 0.068f, 0.050f, 0.034f), floatArrayOf(0.03f, 0.05f, 0.08f, 0.11f, 0.13f, 0.12f, 0.08f, 0.05f, 0.03f, 0.02f))

    private fun Clay.rex(p: Int) = with(REX) { when (p) {
        0 -> at(0f, 2.36f, 1.74f, rx = 8f) {
            ivory(); ball(0f, 0.12f, 0.00f, 0.335f, 0.300f, 0.330f, 12, 20); box(0f, 0.035f, 0.44f, 0.235f, 0.175f, 0.360f, 0.150f, 0.80f, 0.90f); ball(0f, 0.17f, 0.46f, 0.150f, 0.100f, 0.340f, 8, 14); for (s in intArrayOf(-1, 1)) { ball(s * 0.17f, 0.31f, 0.20f, 0.105f, 0.070f, 0.150f, 7, 12); dark(); ball(s * 0.115f, 0.140f, 0.780f, 0.034f, 0.040f, 0.022f, 6, 9); ball(s * 0.222f, 0.045f, 0.47f, 0.018f, 0.060f, 0.080f, 6, 10); ivory() }
            socket(0.262f, 0.135f, 0.155f, 0.125f, 62f); for (s in intArrayOf(-1, 1)) { for (i in 0..5) tooth(s * (0.200f - 0.010f * i), -0.125f, 0.30f + i * 0.088f, 0.085f - 0.004f * i, 0.030f, false) }; for (s in intArrayOf(-1, 1)) tooth(s * 0.055f, -0.125f, 0.775f, 0.070f, 0.028f, false)
            at(0f, -0.13f, 0.00f, rx = 21f) { ivory(0.97f); for (s in intArrayOf(-1, 1)) { worm(floatArrayOf(s * 0.235f, 0.06f, -0.06f, s * 0.225f, -0.055f, 0.16f, s * 0.200f, -0.070f, 0.44f, s * 0.085f, -0.060f, 0.70f), 0.068f, 0.062f, 10); for (i in 0..4) tooth(s * (0.202f - 0.016f * i), -0.020f, 0.26f + i * 0.090f, 0.072f, 0.027f, true) }; ivory(0.97f); ball(0f, -0.065f, 0.700f, 0.125f, 0.062f, 0.085f, 8, 12) }
        }
        1 -> row(0.15f, 2.05f)
        2 -> { row(2.05f, 4.30f); ribs(this, 2.25f, 4.15f, 9, 0.44f, 1.00f, 0.040f) }
        3 -> { row(4.30f, 5.60f); pelvis(this, 5.0f, 0.36f, 0.52f) }
        4 -> row(5.60f, 8.95f)
        5 -> for (s in intArrayOf(-1, 1)) { long(s * 0.40f, 1.42f, 0.80f, s * 0.44f, 1.14f, 0.96f, 0.042f); long(s * 0.44f, 1.12f, 0.98f, s * 0.38f, 1.10f, 1.22f, 0.032f, 0f); for (k in intArrayOf(-1, 1)) { ivory(0.8f); worm(floatArrayOf(s * 0.38f + k * 0.03f, 1.10f, 1.24f, s * 0.38f + k * 0.045f, 1.07f, 1.33f, s * 0.38f + k * 0.045f, 1.00f, 1.36f), 0.024f, 0.008f, 7) } }
        else -> for (s in intArrayOf(-1, 1)) leg(s * 0.34f, floatArrayOf(-0.44f, 1.42f), floatArrayOf(-0.10f, 0.86f), floatArrayOf(-0.52f, 0.34f), 0.085f, 0.46f)
    } }
    private fun Clay.horns(p: Int) = with(HORNS) { when (p) {
        0 -> at(0f, 1.30f, 1.52f, rx = 12f) {
            ivory(); at(0f, 0.30f, -0.12f, rx = -34f) { val n = 26; cut(FloatArray(n * 2).also { for (i in 0 until n) { val a = i * 2f * PI_F / n; val e = 1f + 0.055f * cos(a * 13f); it[2 * i] = cos(a) * 0.62f * e; it[2 * i + 1] = 0.18f + sin(a) * 0.52f * e } }, 0.045f, 0.03f); ivory(0.88f); for (s in intArrayOf(-1, 1)) ball(s * 0.27f, 0.32f, 0.03f, 0.17f, 0.21f, 0.025f, 7, 14); ivory(); for (i in 0..8) { val a = (12f + 19.5f * i) * PI_F / 180f; ball(cos(a) * 0.62f, 0.18f + sin(a) * 0.52f, 0f, 0.062f, 0.062f, 0.050f, 6, 9) } }
            ivory(); ball(0f, 0.08f, 0.16f, 0.285f, 0.265f, 0.330f, 11, 18); box(0f, -0.02f, 0.50f, 0.165f, 0.170f, 0.270f, 0.12f, 0.8f, 0.9f); at(0f, -0.06f, 0.76f, rx = 24f) { ball(0f, 0f, 0f, 0.115f, 0.185f, 0.115f, 9, 14) }; ivory(0.95f); worm(floatArrayOf(-0.17f, -0.20f, 0.10f, -0.13f, -0.26f, 0.42f, 0f, -0.25f, 0.66f, 0.13f, -0.26f, 0.42f, 0.17f, -0.20f, 0.10f), 0.062f, seg = 9)
            c(0xF6ECD2).mt(Mat.BONE, 0.4f); for (s in intArrayOf(-1, 1)) worm(floatArrayOf(s * 0.165f, 0.26f, 0.24f, s * 0.20f, 0.46f, 0.38f, s * 0.225f, 0.62f, 0.60f, s * 0.235f, 0.70f, 0.84f), 0.078f, 0.014f, 11); worm(floatArrayOf(0f, 0.10f, 0.62f, 0f, 0.23f, 0.68f, 0f, 0.34f, 0.76f), 0.062f, 0.012f, 10)
            socket(0.250f, 0.095f, 0.240f, 0.090f, 66f); dark(); for (s in intArrayOf(-1, 1)) ball(s * 0.146f, 0.03f, 0.62f, 0.020f, 0.050f, 0.058f, 6, 9)
        }
        1 -> row(0.0f, 1.90f)
        2 -> { row(1.90f, 4.30f); ribs(this, 2.10f, 4.20f, 9, 0.52f, 0.92f, 0.044f) }
        3 -> { row(4.30f, 5.60f); pelvis(this, 4.95f, 0.42f, 0.46f) }
        4 -> row(5.60f, 8.95f)
        5 -> for (s in intArrayOf(-1, 1)) leg(s * 0.44f, floatArrayOf(0.90f, 1.08f), floatArrayOf(0.76f, 0.58f), floatArrayOf(0.90f, 0.16f), 0.078f, 0.27f)
        else -> for (s in intArrayOf(-1, 1)) leg(s * 0.40f, floatArrayOf(-0.44f, 1.22f), floatArrayOf(-0.20f, 0.68f), floatArrayOf(-0.44f, 0.17f), 0.090f, 0.29f)
    } }
    private fun Clay.long(p: Int) = with(LONG) { when (p) {
        0 -> at(0f, 3.17f, 2.36f, rx = 22f) { ivory(); ball(0f, 0.05f, 0.02f, 0.165f, 0.155f, 0.170f, 10, 16); box(0f, 0.01f, 0.235f, 0.120f, 0.085f, 0.185f, 0.070f, 0.9f, 0.95f); ball(0f, 0.135f, 0.12f, 0.085f, 0.060f, 0.100f, 7, 12); socket(0.130f, 0.065f, 0.095f, 0.062f, 64f); dark(); for (s in intArrayOf(-1, 1)) ball(s * 0.045f, 0.085f, 0.345f, 0.020f, 0.018f, 0.026f, 5, 8); for (i in -3..3) tooth(i * 0.030f, -0.066f, 0.395f - 0.0045f * i * i, 0.045f, 0.012f, false); at(0f, -0.075f, 0f, rx = 14f) { ivory(0.96f); worm(floatArrayOf(-0.105f, 0.01f, 0f, -0.095f, -0.03f, 0.20f, 0f, -0.03f, 0.35f, 0.095f, -0.03f, 0.20f, 0.105f, 0.01f, 0f), 0.036f, seg = 8) } }
        1 -> row(0.1f, 3.95f)
        2 -> { row(3.95f, 6.20f); ribs(this, 4.15f, 6.10f, 9, 0.46f, 0.92f, 0.042f) }
        3 -> { row(6.20f, 7.50f); pelvis(this, 6.85f, 0.38f, 0.46f) }
        4 -> row(7.50f, 10.95f)
        5 -> for (s in intArrayOf(-1, 1)) leg(s * 0.40f, floatArrayOf(0.78f, 1.32f), floatArrayOf(0.66f, 0.72f), floatArrayOf(0.74f, 0.17f), 0.080f, 0.25f)
        else -> for (s in intArrayOf(-1, 1)) leg(s * 0.38f, floatArrayOf(-0.56f, 1.30f), floatArrayOf(-0.42f, 0.70f), floatArrayOf(-0.60f, 0.17f), 0.092f, 0.27f)
    } }
    private fun Clay.plate(sp: Spine, t: Float, k: Float, s: Int) = at(s * 0.075f, sp.y(t) + sp.r(t) + 0.03f, sp.z(t), rx = 180f - sp.lean(t) + 180f, rz = -s * 9f) { ivory(0.95f); at(0f, 0.20f * k, 0f, ry = 90f) { cut(floatArrayOf(-0.10f * k, -0.24f * k, 0.10f * k, -0.24f * k, 0.22f * k, -0.03f * k, 0.13f * k, 0.18f * k, 0f, 0.34f * k, -0.13f * k, 0.18f * k, -0.22f * k, -0.03f * k), 0.030f, 0.022f); ivory(0.82f); for (i in -1..1) at(i * 0.055f * k, 0f, 0f, rz = -i * 12f) { box(0f, 0f, 0f, 0.008f, 0.15f * k, 0.034f, 0.006f) } } }
    private fun Clay.plates(p: Int) = with(PLATES) { val sp = this; when (p) {
        0 -> at(0f, 0.90f, 1.80f, rx = 10f) { ivory(); ball(0f, 0.04f, 0f, 0.150f, 0.140f, 0.175f, 10, 16); box(0f, 0f, 0.225f, 0.098f, 0.090f, 0.175f, 0.065f, 0.85f, 0.9f); ball(0f, -0.02f, 0.385f, 0.062f, 0.080f, 0.050f, 7, 11); socket(0.122f, 0.050f, 0.085f, 0.056f, 64f); dark(); for (s in intArrayOf(-1, 1)) ball(s * 0.070f, 0.035f, 0.335f, 0.014f, 0.022f, 0.024f, 5, 8); ivory(0.95f); worm(floatArrayOf(-0.10f, -0.09f, 0.0f, -0.08f, -0.12f, 0.20f, 0f, -0.12f, 0.35f, 0.08f, -0.12f, 0.20f, 0.10f, -0.09f, 0.0f), 0.034f, seg = 8) }
        1 -> { row(0.1f, 2.45f); for (i in 0..2) plate(sp, 0.75f + i * 0.60f, 0.42f + 0.16f * i, if (i % 2 == 0) 1 else -1) }
        2 -> { row(2.45f, 4.45f); ribs(this, 2.60f, 4.35f, 8, 0.44f, 0.86f, 0.040f); for (i in 0..3) plate(sp, 2.62f + i * 0.52f, 0.92f + 0.13f * i, if (i % 2 == 1) 1 else -1) }
        3 -> { row(4.45f, 5.70f); pelvis(this, 5.0f, 0.38f, 0.46f); for (i in 0..1) plate(sp, 4.72f + i * 0.58f, 1.36f - 0.08f * i, if (i % 2 == 1) 1 else -1) }
        4 -> { row(5.70f, 8.95f); for (i in 0..3) plate(sp, 5.95f + i * 0.60f, 1.05f - 0.22f * i, if (i % 2 == 1) 1 else -1); c(0xF6ECD2).mt(Mat.BONE, 0.4f); for (s in intArrayOf(-1, 1)) for (j in 0..1) { val z = sp.z(8.35f + 0.45f * j); val y = sp.y(8.35f + 0.45f * j); worm(floatArrayOf(0f, y + 0.03f, z, s * 0.20f, y + 0.16f, z - 0.08f, s * 0.38f, y + 0.24f, z - 0.20f), 0.040f, 0.010f, 9) } }
        5 -> for (s in intArrayOf(-1, 1)) leg(s * 0.38f, floatArrayOf(0.96f, 0.96f), floatArrayOf(0.80f, 0.54f), floatArrayOf(0.94f, 0.15f), 0.068f, 0.23f)
        else -> for (s in intArrayOf(-1, 1)) leg(s * 0.36f, floatArrayOf(-0.46f, 1.42f), floatArrayOf(-0.26f, 0.78f), floatArrayOf(-0.48f, 0.17f), 0.084f, 0.27f)
    } }

    val KINDS: List<BallKind> = (0 until DINOS).flatMap { d -> (0 until PARTS).map { p -> BallKind("${DINO[d]}_${PART[p]}", "", deco = true) { when (d) { 0 -> rex(p); 1 -> horns(p); 2 -> long(p); else -> plates(p) } } } }
    fun kind(dino: Int, part: Int) = KINDS[dino * PARTS + part]
}
