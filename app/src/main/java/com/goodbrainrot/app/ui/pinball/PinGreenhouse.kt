package com.goodbrainrot.app.ui.pinball

import com.goodbrainrot.app.ui.toybox.Look
import com.goodbrainrot.app.ui.toybox.Sculpt
import com.goodbrainrot.app.ui.toybox.ToyMesh
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Les modèles de « La serre aux lucioles » : fleurs dodues, cloche de cuivre, lanternes, et la grande fleur de lune. */
internal object PinGreenhouse {
    private const val P = PI.toFloat()
    private const val LEAF = 0x5A7C45; private const val DARK = 0x4B3A44; private const val COPPER = 0xB06B4C; private const val PETAL = 0xEFDDB8

    fun make(p: PinPart, t: PinTable): ToyMesh = when (p) {
        PinPart.PEARL -> ToyMesh.globe(0xFFE7A0, 0.6f)
        PinPart.EYE -> ToyMesh.globe(0xFFD487, 0.4f)
        PinPart.BUMPER -> flower()
        PinPart.BUMPER_BASE -> leaves()
        PinPart.BOWL -> bed(); PinPart.LID -> dome()
        PinPart.TARGET -> lantern()
        PinPart.LANE -> ToyMesh.sculpt(Sculpt().apply { val l = Look.of(0xB9D98C, 0.35f, sss = 0.6f); for (i in 0 until 4) { val a = P / 4f + i * P / 2f; egg(0.15f * cos(a), 0.015f, 0.15f * sin(a), 0.16f, 0.045f, 0.16f, l, 0.04f) } }, 0.03f)
        PinPart.SLEEPER -> calyx(); PinPart.TAIL -> petal()
        PinPart.GLOWER -> mushrooms()
        PinPart.HAND, PinPart.INLAY -> ToyMesh.sculpt(Sculpt().apply { ball(0f, 0f, 0f, 0.05f, Look.of(LEAF, 0.3f)) }, 0.03f)
        else -> decor()
    }

    /** Six pétales ronds autour d'un cœur ; rayon 0,7, posée sur ses feuilles. */
    private fun flower(): ToyMesh {
        val s = Sculpt(); val l = Look.of(PETAL, 0.24f, sss = 0.7f)
        for (i in 0 until 6) { val a = i * P / 3f; s.egg(0.43f * cos(a), 0.62f, 0.43f * sin(a), 0.285f, 0.105f, 0.235f, l, 0.02f, ay = -a * 180f / P, az = 9f) }
        s.egg(0f, 0.74f, 0f, 0.20f, 0.15f, 0.20f, Look.of(0xD9724F, 0.24f, sss = 0.5f), 0.02f)
        return ToyMesh.sculpt(s, 0.035f) { x, y, z, o -> val d = kotlin.math.hypot(x, z); if (d > 0.22f && y < 0.90f) { val k = 0.86f + 0.14f * ((d - 0.22f) / 0.3f).coerceIn(0f, 1f); for (i in 0..2) o[i] *= k } }
    }
    private fun leaves(): ToyMesh {
        val s = Sculpt(); val l = Look.of(LEAF, 0.24f, sss = 0.5f)
        s.limb(0f, 0f, 0f, 0f, 0.55f, 0f, 0.17f, 0.12f, l, 0.05f)
        for (i in 0 until 5) { val a = 0.4f + i * 2f * P / 5f; s.limb(0.12f * cos(a), 0.10f, 0.12f * sin(a), 0.50f * cos(a), 0.13f, 0.50f * sin(a), 0.09f, 0.13f, l, 0.05f) }
        s.ring(0f, 0.30f, 0f, 0.61f, 0.075f, Look.of(COPPER, 0.40f), k = 0.02f)
        for (i in 0 until 3) { val a = i * 2f * P / 3f; s.limb(0f, 0.30f, 0f, 0.60f * cos(a), 0.30f, 0.60f * sin(a), 0.05f, 0.05f, Look.of(COPPER, 0.40f), 0.02f) }
        return ToyMesh.sculpt(s, 0.035f)
    }

    /** Le socle de la cloche ; comme pour les autres coupes, l'origine est au bord du fond et le centre à z = 0,95. */
    private fun bed(): ToyMesh {
        val s = Sculpt(); val z = 0.95f
        s.ring(0f, 0.12f, z, 0.88f, 0.14f, Look.of(DARK, 0.24f), k = 0.03f); s.ring(0f, 0.27f, z, 0.89f, 0.06f, Look.of(COPPER, 0.42f), k = 0.02f)
        s.egg(0f, 0.06f, z, 0.86f, 0.18f, 0.86f, Look.of(0x7A5644, 0.14f), 0.05f)
        val stone = Look.of(0xC9B79C, 0.24f); val leaf = Look.of(0x8FB266, 0.26f, sss = 0.6f)
        for (i in 0 until 7) { val a = i * 2.4f; val d = 0.18f + 0.075f * i; s.egg(d * cos(a), 0.22f, z + d * sin(a), 0.12f, 0.08f, 0.10f, stone, 0.02f) }
        // huit grandes feuilles à plat, avec leur nervure
        for (i in 0 until 8) { val a = i * P / 4f; val l = Look.of(if (i % 2 == 0) 0x55773F else 0x64874B, 0.22f, sss = 0.5f); s.egg(1.36f * cos(a), 0.0f, z + 1.36f * sin(a), 0.48f, 0.035f, 0.25f, l, 0.01f, ay = -a * 180f / P)
            s.limb(1.0f * cos(a), 0.030f, z + 1.0f * sin(a), 1.76f * cos(a), 0.008f, z + 1.76f * sin(a), 0.020f, 0.012f, Look.of(0x86A862, 0.22f), 0.01f) }
        for (i in 0 until 4) { val a = 0.8f + i * 1.6f; s.limb(0.42f * cos(a), 0.18f, z + 0.42f * sin(a), 0.50f * cos(a), 0.46f, z + 0.50f * sin(a), 0.05f, 0.09f, leaf, 0.03f) }
        return ToyMesh.sculpt(s, 0.04f)
    }
    /** La cloche : une cage de cuivre à huit côtes ; elle se replie vers le bas pour s'ouvrir. */
    private fun dome(): ToyMesh {
        val s = Sculpt(); val l = Look.of(COPPER, 0.42f); val z = 0.95f; val n = 7
        s.ring(0f, 0.05f, z, 0.88f, 0.05f, l, k = 0.02f); s.ring(0f, 0.05f + 1.10f * sin(0.72f), z, 0.88f * cos(0.72f), 0.030f, l, k = 0.02f)
        for (i in 0 until 8) { val a = P / 8f + i * P / 4f
            for (k in 0 until n) { val u = P / 2f * k / n; val v = P / 2f * (k + 1) / n
                s.limb(0.88f * cos(u) * cos(a), 0.05f + 1.10f * sin(u), z + 0.88f * cos(u) * sin(a), 0.88f * cos(v) * cos(a), 0.05f + 1.10f * sin(v), z + 0.88f * cos(v) * sin(a), 0.030f, 0.030f, l, 0.012f) } }
        s.egg(0f, 1.18f, z, 0.15f, 0.06f, 0.15f, l, 0.03f); s.ball(0f, 1.30f, z, 0.085f, l, 0.03f)
        return ToyMesh.sculpt(s, 0.028f)
    }

    private fun lantern(): ToyMesh {
        val s = Sculpt(); val d = Look.of(DARK, 0.28f); val w = Look.of(0xFFC976, 0.30f, emis = 0.10f, sss = 0.6f)
        s.limb(0f, 0.04f, 0f, 0f, 0.10f, 0f, 0.19f, 0.17f, d, 0.02f); s.box(0f, 0.40f, 0f, 0.115f, 0.21f, 0.115f, 0.04f, w, 0.01f)
        for (a in intArrayOf(-1, 1)) for (b in intArrayOf(-1, 1)) s.limb(a * 0.13f, 0.14f, b * 0.13f, a * 0.13f, 0.62f, b * 0.13f, 0.026f, 0.026f, d, 0.01f)
        s.limb(0f, 0.66f, 0f, 0f, 0.80f, 0f, 0.19f, 0.07f, d, 0.02f); s.ring(0f, 0.93f, 0f, 0.06f, 0.02f, d, k = 0.01f, ax = 90f)
        return ToyMesh.sculpt(s, 0.026f)
    }

    /** Le bouton de la grande fleur : la tige, le calice et ses longues feuilles. */
    private fun calyx(): ToyMesh {
        val s = Sculpt(); val l = Look.of(LEAF, 0.24f, sss = 0.5f); val m = Look.of(0x86A862, 0.24f, sss = 0.5f)
        s.egg(0f, 0.30f, 0f, 0.44f, 0.30f, 0.44f, l, 0.08f); s.limb(0f, 0f, 0f, 0f, 0.3f, 0f, 0.52f, 0.36f, l, 0.1f)
        for (i in 0 until 7) { val a = 0.3f + i * 2f * P / 7f; val r = if (i % 2 == 0) 0.84f else 0.76f
            s.limb(0.30f * cos(a), 0.16f, 0.30f * sin(a), r * cos(a), 0.18f + 0.06f * (i % 3), r * sin(a), 0.15f, 0.10f, if (i % 2 == 0) l else m, 0.05f) }
        return ToyMesh.sculpt(s, 0.04f)
    }
    /** Un pétale, l'attache à l'origine, la pointe vers le haut, un peu creux vers -z. */
    private fun petal(): ToyMesh {
        val s = Sculpt(); val l = Look.of(PETAL, 0.24f, sss = 0.8f)
        s.egg(0f, 0.58f, 0f, 0.35f, 0.60f, 0.12f, l, 0.05f); s.limb(0f, 0.02f, 0f, 0f, 0.4f, 0.02f, 0.10f, 0.14f, l, 0.12f); s.carve(0f, 0.64f, -0.30f, 0.34f, 0.50f, 0.25f, 0.06f, l)
        return ToyMesh.sculpt(s, 0.032f) { _, y, _, o -> val k = (0.55f - y).coerceIn(0f, 0.5f) * 1.3f; o[1] *= 1f - 0.40f * k; o[2] *= 1f - 0.35f * k }
    }

    private fun mushrooms(): ToyMesh {
        val s = Sculpt(); val stem = Look.of(0xF1E3CB, 0.24f, sss = 0.6f); val cap = Look.of(0xE39A52, 0.28f, emis = 0.08f, sss = 0.8f)
        for ((x, z, h) in listOf(Triple(0f, 0f, 0.62f), Triple(0.20f, 0.34f, 0.40f), Triple(-0.12f, -0.36f, 0.34f))) { val r = 0.36f * h + 0.07f
            s.limb(x, 0f, z, x, h, z, 0.09f * h + 0.05f, 0.06f, stem, 0.02f); s.egg(x, h, z, r, r * 0.72f, r, cap, 0.02f); s.carve(x, h - r * 0.72f, z, r * 0.95f, r * 0.62f, r * 0.95f, 0.03f, stem); s.limb(x, h * 0.4f, z, x, h, z, 0.055f, 0.055f, stem, 0.02f) }
        return ToyMesh.sculpt(s, 0.03f)
    }

    /** Le tablier : deux petites plantes grasses, un pot, un arrosoir de cailloux. */
    private fun decor(): ToyMesh {
        val s = Sculpt(); val pot = Look.of(0xC46B4C, 0.20f); val soil = Look.of(0x5C4238, 0.12f); val stone = Look.of(0xB9A58E, 0.2f)
        fun rosette(x: Float, z: Float, size: Float, rgb: Int, seed: Int) { val l = Look.of(rgb, 0.24f, sss = 0.6f)
            for (r in 0..1) for (i in 0 until 7 - 2 * r) { val a = 2f * P * i / (7 - 2 * r) + seed + 0.4f * r; val o = (0.34f - 0.18f * r) * size
                s.limb(x + 0.3f * o * cos(a), 0.96f, z + 0.3f * o * sin(a), x + o * cos(a), 1.02f + (0.10f + 0.20f * r) * size, z + o * sin(a), 0.09f * size, 0.12f * size, l, 0.02f) }
            s.ball(x, 1.02f + 0.28f * size, z, 0.12f * size, l, 0.03f) }
        rosette(-3.7f, 0.30f, 1.15f, 0x7FA06A, 1); rosette(-2.75f, 0.55f, 0.72f, 0x9AAE74, 3)
        s.limb(2.75f, 0.92f, 0.36f, 2.75f, 1.18f, 0.36f, 0.26f, 0.33f, pot, 0.02f); s.ring(2.75f, 1.24f, 0.36f, 0.33f, 0.07f, pot, k = 0.03f); s.egg(2.75f, 1.24f, 0.36f, 0.30f, 0.08f, 0.30f, soil, 0.02f)
        for (i in 0 until 5) { val a = i * 1.26f; s.limb(2.75f, 1.26f, 0.36f, 2.75f + 0.24f * cos(a), 1.66f + 0.06f * sin(a * 2f), 0.36f + 0.22f * sin(a), 0.05f, 0.10f, Look.of(0x6D8F52, 0.24f, sss = 0.6f), 0.02f) }
        s.egg(1.85f, 0.93f, 0.62f, 0.22f, 0.11f, 0.18f, stone, 0.02f); s.egg(2.12f, 0.92f, 0.82f, 0.13f, 0.08f, 0.12f, stone, 0.02f)
        return ToyMesh.sculpt(s, 0.045f)
    }
}
