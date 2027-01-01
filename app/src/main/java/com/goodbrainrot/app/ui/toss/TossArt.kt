package com.goodbrainrot.app.ui.toss

import com.goodbrainrot.app.ui.toybox.Look
import com.goodbrainrot.app.ui.toybox.Sculpt
import com.goodbrainrot.app.ui.toybox.ToyMesh
import com.goodbrainrot.app.ui.toybox.ToyParts
import com.goodbrainrot.app.ui.toybox.ToyRig
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Le grand lancer — les sculptures : le yéti et sa massue, la boule, les sapins, la piste et ses surprises. */
internal object TossArt {
    const val HIPS = 0; const val CHEST = 1; const val HEAD = 2; const val ARMS = 3; const val LEG = 4; const val WRIST = 6
    /** Prise des mains sur la massue, au repos. */
    val GRIP = floatArrayOf(0f, 1.06f, 0.98f)
    fun rig() = ToyRig(intArrayOf(-1, 0, 1, 1, 0, 0, 3), floatArrayOf(0f, 0.5f, 0f, 0f, 0.95f, 0f, 0f, 1.78f, 0.05f, 0f, 1.42f, 0.08f, 0.32f, 0.62f, 0f, -0.32f, 0.62f, 0f, GRIP[0], GRIP[1], GRIP[2]))
    val EYE = floatArrayOf(0.165f, 2.10f, 0.590f); const val EYE_R = 0.105f

    private val FUR = Look.of(0xFBFCFF, 0.10f, fur = 1f, sss = 0.9f)
    private val SHORT = Look.of(0xF3F6FF, 0.10f, fur = 0.45f, sss = 0.9f)
    private val SKIN = Look.of(0xAEB9CC, 0.45f, sss = 0.5f)
    private val PAW = Look.of(0x97A4BC, 0.5f, sss = 0.4f)

    fun yeti(): Sculpt {
        val s = Sculpt(sharp = 0.02f, boneSoft = 0.09f)
        s.egg(0f, 0.92f, 0f, 0.74f, 0.66f, 0.64f, FUR, 0.15f, HIPS); s.egg(0f, 1.36f, 0f, 0.66f, 0.52f, 0.56f, FUR, 0.22f, CHEST)
        s.egg(0f, 2.08f, 0.05f, 0.58f, 0.55f, 0.52f, FUR, 0.12f, HEAD); s.egg(0f, 2.55f, 0.0f, 0.20f, 0.16f, 0.20f, FUR, 0.22f, HEAD)
        // masque lisse, barbe et joues de fourrure autour
        s.egg(0f, 2.08f, 0.42f, 0.40f, 0.285f, 0.24f, SKIN, 0.03f, HEAD); s.dab(0f, 2.08f, 0.60f, 0.40f, 0.27f, 0.30f, SKIN, 0.12f); s.egg(0f, 1.80f, 0.36f, 0.34f, 0.17f, 0.24f, SHORT, 0.08f, HEAD)
        for (k in intArrayOf(1, -1)) { s.egg(k * 0.60f, 2.12f, 0.0f, 0.13f, 0.16f, 0.09f, SKIN, 0.04f, HEAD); s.dab(k * 0.64f, 2.12f, 0.08f, 0.07f, 0.09f, 0.06f, Look.of(0xD9A6B4, 0.4f, sss = 0.7f), 0.5f)
            s.dab(k * 0.29f, 1.98f, 0.56f, 0.075f, 0.055f, 0.10f, Look.of(0xF2A9B8, 0.4f, sss = 0.8f), 0.6f) }
        s.egg(0f, 2.00f, 0.665f, 0.062f, 0.045f, 0.045f, Look.of(0x3A4256, 0.9f), 0.01f, HEAD)
        for (k in 0..1) { val e = if (k == 0) 1f else -1f
            // bras ramenés devant, mains grises sur la massue
            s.limb(e * 0.56f, 1.50f, 0.05f, e * 0.70f, 1.14f, 0.42f, 0.27f, 0.25f, FUR, 0.14f, ARMS); s.limb(e * 0.70f, 1.14f, 0.42f, e * 0.22f, GRIP[1] + e * 0.15f, 0.92f, 0.25f, 0.18f, FUR, 0.08f, ARMS)
            s.egg(e * 0.09f, GRIP[1] + e * 0.165f, 0.98f, 0.19f, 0.15f, 0.18f, PAW, 0.03f, WRIST)
            for (i in 0..2) s.ball(e * (0.03f - 0.02f * i), GRIP[1] + e * 0.170f + (i - 1) * 0.105f, 1.125f, 0.078f, PAW, 0.012f, WRIST)
            s.limb(e * 0.33f, 0.58f, 0f, e * 0.36f, 0.26f, 0.03f, 0.33f, 0.29f, FUR, 0.10f, LEG + k); s.egg(e * 0.37f, 0.15f, 0.13f, 0.27f, 0.16f, 0.33f, SHORT, 0.08f, LEG + k)
            for (i in -1..1) s.egg(e * 0.37f + i * 0.145f, 0.095f, 0.445f - abs(i) * 0.05f, 0.075f, 0.085f, 0.085f, Look.of(0x3D4557, 0.75f), 0.02f, LEG + k)
        }
        return s
    }
    private fun face(f: Sculpt, x: Float, y: Float): Float { var z = 1.4f; repeat(60) { val d = f.d(x, y, z); if (d < 0.0015f) return z; z -= d * 0.8f }; return z }
    fun smile(): Sculpt {
        val f = yeti(); val s = Sculpt(); val l = Look.of(0x55607A, 0.5f); var a = 0f; var b = 0f; var c = 0f; val n = 12
        for (i in 0..n) { val t = i / n.toFloat() * 2f - 1f; val x = t * 0.12f; val y = 1.905f + 0.03f * t * t; val z = face(f, x, y) + 0.002f; if (i > 0) s.limb(a, b, c, x, y, z, 0.011f, 0.011f, l, 0.003f); a = x; b = y; c = z }
        return s
    }
    fun mouthZ(): Float = face(yeti(), 0f, 1.90f)

    /** Massue de bois verni, prise à l'origine, gros bout vers +y. */
    fun club(): Sculpt {
        val s = Sculpt(); val w = Look.of(0xA5623A, 0.82f, sss = 0.15f)
        s.ball(0f, -0.36f, 0f, 0.125f, w, 0.05f); s.limb(0f, -0.33f, 0f, 0f, 0.45f, 0f, 0.075f, 0.09f, w, 0.05f); s.limb(0f, 0.4f, 0f, 0f, 1.35f, 0f, 0.09f, 0.225f, w, 0.12f); s.egg(0f, 1.40f, 0f, 0.255f, 0.30f, 0.255f, w, 0.12f)
        return s
    }
    /** Veines du bois : des anneaux étirés, un peu ondulés. */
    fun grain(x: Float, y: Float, z: Float, o: FloatArray) {
        val px = x * 5.2f + 0.22f * sin(y * 3.1f); val pz = z * 5.2f + 0.18f * sin(y * 2.3f + 1f); val r = sqrt((px + 1.9f) * (px + 1.9f) + (pz - 0.7f) * (pz - 0.7f))
        val v = 0.5f + 0.5f * sin(r * 9.5f + 0.5f * sin(y * 5f)); val k = 0.74f + 0.34f * v * v
        for (i in 0..2) o[i] = (o[i] * k * (if (i == 2) 0.92f else 1f)).coerceAtMost(1f)
    }
    /** Boule de neige : une boule bosselée. */
    fun snowball(): Sculpt {
        val s = Sculpt(); val l = Look.of(0xFAFCFF, 0.12f, sss = 1f); s.ball(0f, 0f, 0f, 0.95f, l); val n = 60
        for (i in 0 until n) { val y = 1f - 2f * (i + 0.5f) / n; val r = sqrt(1f - y * y); val a = i * 2.39996f; s.ball(cos(a) * r * 0.83f, y * 0.83f, sin(a) * r * 0.83f, 0.17f + 0.045f * sin(i * 7.3f), l, 0.07f) }
        return s
    }
    /** Sapin enneigé, haut de 5 environ. */
    fun fir(seed: Int): Sculpt {
        val s = Sculpt(sharp = 0.03f); val g = Look.of(0x3E7F63, 0.35f, sss = 0.3f); val w = Look.of(0xF7FAFF, 0.15f, sss = 0.9f); val rnd = java.util.Random(seed.toLong())
        s.limb(0f, -0.4f, 0f, 0f, 1.4f, 0f, 0.31f, 0.24f, Look.of(0x8A4F36, 0.3f), 0.05f)
        for (i in 0..3) {
            val y = 0.95f + i * 0.98f; val r = 1.32f - i * 0.29f
            s.limb(0f, y + 0.36f, 0f, 0f, y + 1.15f, 0f, r * 0.50f, 0.10f, g, 0.08f); val n = 9 - i; val low = 0.16f + 0.34f * r / 1.32f
            for (j in 0 until n) { val a = 2f * PI.toFloat() * (j + 0.5f * (i % 2)) / n + 0.15f * rnd.nextFloat(); val c = cos(a); val d = sin(a); val q = r * (0.92f + 0.16f * rnd.nextFloat())
                s.limb(c * 0.25f, y + 0.30f, d * 0.25f, c * q, y + 0.32f - low, d * q, 0.24f, 0.13f, g, 0.07f)
                s.limb(c * 0.3f, y + 0.47f, d * 0.3f, c * q * 0.92f, y + 0.51f - low, d * q * 0.92f, 0.18f, 0.125f, w, 0.05f) }
        }
        s.limb(0f, 4.55f, 0f, 0f, 5.05f, 0f, 0.26f, 0.10f, w, 0.1f)
        return s
    }
    /** Montagne lointaine : pentes bleutées, sommet blanc (peint par [snowcap]). */
    fun peak(seed: Int): Sculpt {
        val s = Sculpt(); val l = Look.of(0x9DB9E6, 0.1f, sss = 0.6f); val r = java.util.Random(seed.toLong())
        s.limb(0f, -1f, 0f, 0f, 4.2f, 0f, 4.4f, 0.35f, l, 0.4f); s.limb(-2.6f, -1f, 0.3f, -2.2f, 2.3f + r.nextFloat(), 0.2f, 3.2f, 0.3f, l, 0.5f); s.limb(2.9f, -1f, 0.2f, 2.5f, 1.7f + r.nextFloat(), 0f, 3.0f, 0.3f, l, 0.5f)
        for (i in 0 until 9) { val a = i * 0.7f; s.limb(cos(a) * 0.3f, 3.6f, sin(a) * 0.3f, cos(a) * 3.8f, -0.4f, sin(a) * 3.8f, 0.25f, 0.5f, l, 0.6f) }
        return s
    }
    fun snowcap(x: Float, y: Float, z: Float, o: FloatArray) { val e = 1.7f + 0.55f * sin(atan2(z, x) * 7f) + 0.25f * sin(x * 5f + z * 3f); val k = ((y - e) / 0.5f).coerceIn(0f, 1f); for (i in 0..2) o[i] += (floatArrayOf(0.97f, 0.98f, 1f)[i] - o[i]) * k }
    /** Panneau de bois à numéro ; le devant est à z = 0,1, centré à y = 1,55. */
    fun sign(cap: Int = 0xFAFCFF): Sculpt {
        val s = Sculpt(); val w = Look.of(0xB9794A, 0.5f, sss = 0.2f)
        s.limb(0f, -0.4f, 0f, 0f, 1.2f, 0f, 0.10f, 0.09f, Look.of(0x8E5735, 0.4f), 0.02f); s.box(0f, 1.55f, 0f, 0.82f, 0.50f, 0.09f, 0.08f, w, 0.03f); s.box(0f, 1.55f, 0.05f, 0.70f, 0.38f, 0.06f, 0.05f, Look.of(0xFFF1D8, 0.35f, sss = 0.3f), 0.01f)
        val c = Look.of(cap, 0.15f, sss = 0.9f); if (cap == 0xFAFCFF) s.limb(-0.68f, 2.08f, 0f, 0.62f, 2.10f, 0f, 0.115f, 0.10f, c, 0.03f); if (cap == 0xFAFCFF) s.ball(-0.2f, 2.12f, 0.01f, 0.15f, c, 0.08f); s.egg(0f, 0.0f, 0.02f, 0.40f, 0.16f, 0.32f, c, 0.05f)
        return s
    }
    fun pennant(): Sculpt {
        val s = Sculpt(); s.limb(0f, -0.3f, 0f, 0f, 1.65f, 0f, 0.045f, 0.04f, Look.of(0xF7F4FF, 0.7f), 0.01f); s.ball(0f, 1.72f, 0f, 0.09f, Look.of(0xFFD15C, 0.95f, 0.2f), 0.01f)
        s.egg(0.34f, 1.38f, 0f, 0.36f, 0.22f, 0.045f, Look.of(0xFFFFFF, 0.5f, sss = 0.6f), 0.02f); return s
    }
    /** Tambour-trampoline, posé, large de 2,2. */
    fun drum(): Sculpt {
        val s = Sculpt(); s.limb(0f, 0.12f, 0f, 0f, 0.32f, 0f, 0.98f, 0.98f, Look.of(0xF0596B, 0.8f, sss = 0.4f), 0.02f); s.carve(0f, 1.42f, 0f, 1.6f, 0.98f, 1.6f, 0.03f); s.carve(0f, -1.0f, 0f, 1.8f, 0.92f, 1.8f, 0.03f)
        s.ring(0f, 0.44f, 0f, 0.98f, 0.10f, Look.of(0xFFD15C, 0.9f), 1f, 0.02f); s.ring(0f, 0.02f, 0f, 1.0f, 0.10f, Look.of(0xFFD15C, 0.9f), 1f, 0.02f); s.egg(0f, 0.43f, 0f, 0.95f, 0.06f, 0.95f, Look.of(0xFFF6E8, 0.7f, sss = 0.6f), 0.02f)
        for (i in 0 until 10) { val a = i * 0.6283f; val b = a + 0.314f; s.limb(cos(a) * 1.0f, 0.40f, sin(a) * 1.0f, cos(b) * 1.02f, 0.06f, sin(b) * 1.02f, 0.03f, 0.03f, Look.of(0xFFF6E8, 0.5f), 0.01f); s.limb(cos(b) * 1.02f, 0.06f, sin(b) * 1.02f, cos(a + 0.6283f) * 1.0f, 0.40f, sin(a + 0.6283f) * 1.0f, 0.03f, 0.03f, Look.of(0xFFF6E8, 0.5f), 0.01f) }
        return s
    }
    /** Petit tremplin à ressort d'où jaillit la boule. */
    fun popper(): Sculpt {
        val s = Sculpt(); val steel = Look.of(0xB9BED2, 1f, sss = 0f); s.box(0f, 0.06f, 0f, 0.42f, 0.09f, 0.36f, 0.05f, Look.of(0x4F8DE8, 0.8f), 0.02f)
        for (i in 0..2) s.ring(0f, 0.17f + 0.09f * i, 0f, 0.17f, 0.032f, steel, 1f, 0.01f, ax = 6f); return s
    }
    fun plate(): Sculpt { val s = Sculpt(); s.egg(0f, 0f, 0f, 0.40f, 0.07f, 0.36f, Look.of(0xFFD15C, 0.85f), 0.02f); s.ring(0f, 0.02f, 0f, 0.36f, 0.05f, Look.of(0xF0596B, 0.85f), 1f, 0.02f); return s }
    fun mound(): Sculpt { val s = Sculpt(); val l = Look.of(0xE9F0FF, 0.12f, sss = 1f); s.egg(0f, 0f, 0f, 1.1f, 0.55f, 0.9f, l, 0.1f); s.egg(-0.55f, 0f, 0.15f, 0.7f, 0.36f, 0.7f, l, 0.25f); s.egg(0.6f, 0f, -0.1f, 0.65f, 0.42f, 0.7f, l, 0.25f); return s }
    fun stump(): Sculpt {
        val s = Sculpt(); s.limb(0f, 0f, 0f, 0f, 0.42f, 0f, 0.44f, 0.40f, Look.of(0x8A5638, 0.3f), 0.05f); s.carve(0f, 1.5f, 0f, 1.4f, 0.95f, 1.4f, 0.03f, Look.of(0xE3B27A, 0.4f)); s.egg(0.1f, 0.62f, -0.12f, 0.38f, 0.14f, 0.30f, Look.of(0xF7FAFF, 0.15f, sss = 1f), 0.05f); return s
    }

    /** Profondeur : la piste est plate en travers, puis les bords se relèvent en douces collines. */
    fun height(x: Float, z: Float): Float {
        val a = x * 2f * PI.toFloat() / TossWorld.PERIOD_X; val d = ((abs(z + 0.5f) - 2.2f) / 7f).coerceIn(0f, if (z < 0f) 2.1f else 1.2f)
        val back = if (z < 0f) 1f else 0.35f
        return TossWorld.ground(x) + (0.9f * d * d * (0.7f + 0.3f * sin(a * 3f + z * 0.4f)) + 0.5f * sin(a * 4f + z * 0.7f) * d.coerceAtMost(1f)) * back
    }

    fun jobs(place: TossPlace = TossPlace.SNOW): List<() -> ToyMesh> { val swap = PlaceArt.swaps(place); return common().mapIndexed { i, job -> swap[i] ?: job } }
    private fun common(): List<() -> ToyMesh> = listOf(
        { ToyMesh.sculpt(yeti(), 0.052f, 0.22f) }, { ToyMesh.sculpt(smile(), 0.008f, 0.02f) }, { ToyMesh.sculpt(com.goodbrainrot.app.ui.jump.JumpArt.mouth(), 0.03f, 0.05f) }, { ToyMesh.globe(0xFFFFFF, 1f) },
        { ToyMesh.sculpt(club(), 0.022f, 0.1f, ::grain) }, { ToyMesh.sculpt(snowball(), 0.05f, 0.16f) }, { ToyMesh.sculpt(fir(2), 0.085f, 0.35f) }, { ToyMesh.sculpt(fir(9), 0.085f, 0.35f) },
        { ToyMesh.sculpt(peak(4), 0.30f, 0.8f, ::snowcap) }, { ToyMesh.sculpt(sign(), 0.035f, 0.14f) }, { ToyMesh.sculpt(pennant(), 0.028f, 0.1f) }, { ToyMesh.sculpt(drum(), 0.032f, 0.14f) },
        { ToyMesh.sculpt(popper(), 0.022f, 0.08f) }, { ToyMesh.sculpt(plate(), 0.025f, 0.06f) }, { ToyMesh.sculpt(mound(), 0.06f, 0.3f) }, { ToyMesh.sculpt(stump(), 0.035f, 0.15f) },
        { ToyMesh.field(0f, TossWorld.PERIOD_X, -26f, 23f, 96, 78, 0xE4EDFF, ::height) }, { ToyMesh.sculpt(ToyParts.star(0xFFD34E, 0.30f), 0.045f, 0.2f) }
    ) + (0..9).map { d -> { ToyMesh.sculpt(ToyParts.digit(d), 0.035f, 0.12f) } } + { ToyMesh.sculpt(fir(2), 0.125f, 0.35f) } + { ToyMesh.sculpt(fir(9), 0.125f, 0.35f) } + { ToyMesh.sculpt(mound(), 0.08f, 0.3f) } + { PlaceArt.plain() }
}
internal object TMesh {
    const val YETI = 0; const val SMILE = 1; const val MOUTH = 2; const val GLOBE = 3; const val CLUB = 4; const val BALL = 5; const val FIR = 6; const val PEAK = 8; const val SIGN = 9; const val PENNANT = 10; const val DRUM = 11
    const val POPPER = 12; const val PLATE = 13; const val MOUND = 14; const val STUMP = 15; const val GROUND = 16; const val STAR = 17; const val DIGIT = 18; const val FAR_FIR = 28
    /** La bosse du premier plan, et ce que le lieu a de plus (la Terre, vue de la Lune). */
    const val HEAP = 30; const val EXTRA = 31
}
