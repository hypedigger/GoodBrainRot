package com.goodbrainrot.app.ui.pinball

import com.goodbrainrot.app.ui.toybox.Look
import com.goodbrainrot.app.ui.toybox.Sculpt
import com.goodbrainrot.app.ui.toybox.ToyMesh
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** Les modèles de « L'atelier de l'horloger » : laiton mat, noyer, velours ; ni chiffre ni lettre sur les cadrans. */
internal object PinWorkshop {
    private const val P = PI.toFloat()
    private const val BRASS = 0xC99B50; private const val WOOD = 0x8E4A3C; private const val DARK = 0x4A2F33; private const val CREAM = 0xF4E6C6; private const val VELVET = 0x7E3142
    private fun brass() = Look.of(BRASS, 0.44f, sss = 0.05f)

    fun make(p: PinPart, t: PinTable): ToyMesh = when (p) {
        PinPart.PEARL -> ToyMesh.globe(0xE2B768, 0.72f)
        PinPart.BUMPER -> cog()
        PinPart.BUMPER_BASE -> ToyMesh.sculpt(Sculpt().apply { ring(0f, 0.15f, 0f, 0.50f, 0.13f, Look.of(VELVET, 0.16f), k = 0.03f); limb(0f, 0f, 0f, 0f, 0.36f, 0f, 0.16f, 0.13f, Look.of(DARK, 0.3f), 0.03f) }, 0.035f)
        PinPart.BOWL -> watch(); PinPart.LID -> cover()
        PinPart.TARGET -> bell()
        PinPart.LANE -> ToyMesh.sculpt(Sculpt().apply { egg(0f, 0.01f, 0f, 0.29f, 0.045f, 0.29f, Look.of(0xE6C27C, 0.42f)); ring(0f, 0.04f, 0f, 0.22f, 0.02f, brass(), k = 0.01f) }, 0.03f)
        PinPart.SLEEPER -> clock(); PinPart.TAIL -> door(); PinPart.EYE -> bird()
        PinPart.HAND -> ToyMesh.sculpt(Sculpt().apply { val l = Look.of(DARK, 0.3f); limb(0f, 0f, 0.05f, 0f, 0f, -0.52f, 0.040f, 0.022f, l, 0.02f); egg(0f, 0f, 0f, 0.07f, 0.045f, 0.07f, l, 0.02f) }, 0.018f)
        PinPart.GLOWER -> lamp()
        else -> decor()
    }

    private fun gear(s: Sculpt, x: Float, y: Float, z: Float, r: Float, teeth: Int, l: Look, turn: Float = 0f) {
        s.ring(x, y, z, r * 0.68f, r * 0.13f, l, k = 0.01f)
        for (i in 0 until teeth) { val a = turn + i * 2f * P / teeth; s.limb(x + 0.76f * r * cos(a), y, z + 0.76f * r * sin(a), x + 0.92f * r * cos(a), y, z + 0.92f * r * sin(a), 0.105f * r, 0.085f * r, l, 0.02f * r) }
        for (i in 0 until 4) { val a = turn + i * P / 2f; s.limb(x, y, z, x + 0.66f * r * cos(a), y, z + 0.66f * r * sin(a), 0.09f * r, 0.08f * r, l, 0.03f * r) }
        s.ball(x, y + 0.03f * r, z, 0.24f * r, l, 0.03f * r)
    }
    private fun cog(): ToyMesh { val s = Sculpt(); gear(s, 0f, 0.42f, 0f, 0.71f, 12, brass()); s.egg(0f, 0.60f, 0f, 0.10f, 0.07f, 0.10f, Look.of(DARK, 0.35f), 0.02f); return ToyMesh.sculpt(s, 0.030f) }

    /** Le boîtier de la grosse montre : charnière à l'origine, centre à z = 0,95. */
    private fun watch(): ToyMesh {
        val s = Sculpt(); val z = 0.95f; val b = brass()
        s.ring(0f, 0.14f, z, 0.92f, 0.13f, b, k = 0.03f); s.egg(0f, 0.04f, z, 0.90f, 0.08f, 0.90f, Look.of(VELVET, 0.14f), 0.02f)
        gear(s, -0.26f, 0.16f, z - 0.14f, 0.42f, 10, Look.of(0xB98A55, 0.4f)); gear(s, 0.34f, 0.15f, z + 0.24f, 0.32f, 8, Look.of(0xC9A06A, 0.4f), 0.3f)
        s.limb(-0.24f, 0.24f, 0f, 0.24f, 0.24f, 0f, 0.06f, 0.06f, b, 0.03f)
        return ToyMesh.sculpt(s, 0.032f)
    }
    /** Le couvercle-cadran : douze traits, pas de chiffre. */
    private fun cover(): ToyMesh {
        val s = Sculpt(); val z = 0.95f
        s.egg(0f, 0.02f, z, 0.97f, 0.09f, 0.97f, brass(), 0.02f); s.ring(0f, 0.05f, z, 0.88f, 0.065f, brass(), k = 0.03f); s.egg(0f, 0.06f, z, 0.82f, 0.09f, 0.82f, Look.of(CREAM, 0.30f, sss = 0.3f), 0.01f)
        return ToyMesh.sculpt(s, 0.030f) { x, y, w, o -> if (y > 0.07f) dial(x, w - z, 0.78f, o) }
    }
    /** Peint un cadran de rayon [r] : douze traits bruns, plus larges aux quatre quarts. */
    private fun dial(x: Float, y: Float, r: Float, o: FloatArray) {
        val d = hypot(x, y) / r; if (d !in 0.70f..0.90f) return
        val a = kotlin.math.atan2(y, x) * 6f / P; val near = kotlin.math.abs(a - Math.round(a)) * P / 6f * d * r; val big = Math.floorMod(Math.round(a), 3) == 0
        if (near < (if (big) 0.045f else 0.026f)) { o[0] = 0.36f; o[1] = 0.22f; o[2] = 0.20f }
    }

    /** Un timbre de comptoir : pied de bois, cloche de laiton, bouton. */
    private fun bell(): ToyMesh {
        val s = Sculpt(); s.limb(0f, 0.04f, 0f, 0f, 0.11f, 0f, 0.21f, 0.20f, Look.of(WOOD, 0.24f), 0.02f)
        s.egg(0f, 0.24f, 0f, 0.215f, 0.26f, 0.215f, brass(), 0.01f); s.ring(0f, 0.22f, 0f, 0.20f, 0.028f, brass(), k = 0.02f)
        s.limb(0f, 0.46f, 0f, 0f, 0.56f, 0f, 0.030f, 0.030f, brass(), 0.02f); s.egg(0f, 0.58f, 0f, 0.07f, 0.045f, 0.07f, Look.of(CREAM, 0.35f), 0.01f)
        return ToyMesh.sculpt(s, 0.026f)
    }

    /** La pendule de cheminée, en chapeau : un ventre rond, deux épaules, et sous le cadran une petite porte (à part). */
    private fun clock(): ToyMesh {
        val s = Sculpt(); val w = Look.of(WOOD, 0.28f); val d = Look.of(DARK, 0.28f)
        s.box(0f, 0.42f, 0f, 1.14f, 0.22f, 0.46f, 0.18f, w, 0.05f); s.egg(0f, 0.90f, 0f, 0.80f, 0.74f, 0.60f, w, 0.30f); s.box(0f, 0.36f, 0f, 0.48f, 0.30f, 0.60f, 0.10f, w, 0.12f)
        s.box(0f, 0.09f, 0f, 1.32f, 0.09f, 0.68f, 0.07f, d, 0.03f)
        for (k in intArrayOf(-1, 1)) { s.limb(k * 0.98f, 0.18f, 0.40f, k * 0.98f, 0.62f, 0.40f, 0.06f, 0.06f, brass(), 0.02f) }
        s.egg(0f, 1.08f, 0.50f, 0.42f, 0.42f, 0.14f, Look.of(CREAM, 0.30f, emis = 0.10f, sss = 0.3f), 0.01f); s.ring(0f, 1.08f, 0.54f, 0.43f, 0.055f, brass(), k = 0.02f, ax = 90f)
        s.carve(0f, 0.40f, 0.60f, 0.21f, 0.22f, 0.40f, 0.02f, d); s.ball(0f, 1.66f, 0f, 0.085f, brass(), 0.03f)
        return ToyMesh.sculpt(s, 0.038f) { x, y, z, o -> if (z > 0.5f && hypot(x, y - 1.08f) < 0.37f) dial(x, y - 1.08f, 0.40f, o) }
    }
    /** La petite porte ; les gonds sont à l'origine, le battant vers x. */
    private fun door(): ToyMesh { val s = Sculpt(); s.box(0.23f, 0f, 0f, 0.23f, 0.235f, 0.035f, 0.03f, Look.of(0xC0793F, 0.26f), 0.01f); s.ball(0.39f, 0f, 0.055f, 0.035f, brass(), 0.01f); for (y in floatArrayOf(-0.14f, 0.14f)) s.limb(0.02f, y, 0.036f, 0.18f, y, 0.036f, 0.022f, 0.016f, brass(), 0.01f); return ToyMesh.sculpt(s, 0.020f) }
    /** Le petit oiseau de bois, tourné vers z, les pattes à l'origine. */
    private fun bird(): ToyMesh {
        val s = Sculpt(); val l = Look.of(0xE98A5E, 0.26f, sss = 0.3f); val c = Look.of(CREAM, 0.26f, sss = 0.3f); val ink = Look.of(0x2E2430, 0.7f)
        s.egg(0f, 0.15f, 0f, 0.125f, 0.14f, 0.16f, l, 0.04f); s.ball(0f, 0.30f, 0.06f, 0.105f, l, 0.04f); s.dab(0f, 0.12f, 0.15f, 0.09f, 0.10f, 0.08f, c)
        s.limb(0f, 0.29f, 0.15f, 0f, 0.28f, 0.23f, 0.035f, 0.010f, Look.of(0xE8B24E, 0.35f), 0.01f); s.limb(0f, 0.18f, -0.12f, 0f, 0.25f, -0.27f, 0.055f, 0.035f, l, 0.03f)
        for (k in intArrayOf(-1, 1)) { s.ball(k * 0.062f, 0.325f, 0.135f, 0.021f, ink, 0.004f); s.egg(k * 0.125f, 0.17f, -0.02f, 0.035f, 0.075f, 0.11f, Look.of(0xC9643F, 0.26f), 0.02f) }
        return ToyMesh.sculpt(s, 0.014f)
    }

    private fun lamp(): ToyMesh {
        val s = Sculpt(); s.egg(0f, 0.04f, 0f, 0.20f, 0.06f, 0.20f, brass(), 0.02f); s.limb(0f, 0.04f, 0f, 0f, 0.52f, 0f, 0.035f, 0.035f, brass(), 0.03f)
        s.limb(0f, 0.52f, 0f, 0f, 0.70f, 0f, 0.27f, 0.15f, Look.of(0xFFD9A0, 0.24f, emis = 0.22f, sss = 0.8f), 0.02f); s.ball(0f, 0.88f, 0f, 0.045f, brass(), 0.02f)
        return ToyMesh.sculpt(s, 0.028f)
    }

    /** Le tablier : une bobine, deux petites roues, une pelote à épingles. */
    private fun decor(): ToyMesh {
        val s = Sculpt(); val wood = Look.of(0xC08A5C, 0.22f); val thread = Look.of(0x6E8F94, 0.14f)
        s.limb(-3.75f, 0.94f, 0.30f, -3.75f, 0.96f, 0.30f, 0.30f, 0.30f, wood, 0.01f); s.limb(-3.75f, 1.05f, 0.30f, -3.75f, 1.42f, 0.30f, 0.22f, 0.22f, thread, 0.02f); s.ring(-3.75f, 1.56f, 0.30f, 0.20f, 0.09f, wood, k = 0.03f)
        for (k in 0..3) s.ring(-3.75f, 1.12f + 0.09f * k, 0.30f, 0.225f, 0.030f, thread, k = 0.02f)
        gear(s, -2.75f, 0.96f, 0.52f, 0.40f, 10, brass()); gear(s, 1.80f, 0.96f, 0.60f, 0.32f, 9, Look.of(0xB87B52, 0.4f), 0.2f)
        s.egg(2.80f, 1.06f, 0.36f, 0.42f, 0.24f, 0.40f, Look.of(VELVET, 0.14f), 0.03f)
        for (i in 0 until 5) { val a = i * 1.3f; val x = 2.80f + 0.22f * cos(a); val z = 0.36f + 0.20f * sin(a); s.limb(x, 1.15f, z, x + 0.06f * cos(a), 1.50f, z + 0.05f * sin(a), 0.016f, 0.016f, Look.of(0xA9A3AE, 0.5f), 0.005f); s.ball(x + 0.06f * cos(a), 1.52f, z + 0.05f * sin(a), 0.050f, Look.of(if (i % 2 == 0) CREAM else 0x7FA6A0, 0.35f), 0.005f) }
        return ToyMesh.sculpt(s, 0.036f)
    }
}
