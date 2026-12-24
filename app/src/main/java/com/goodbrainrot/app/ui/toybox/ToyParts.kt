package com.goodbrainrot.app.ui.toybox

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Pièces communes aux jeux de l'atelier : chiffres gonflés, nuages, montgolfière. */
internal object ToyParts {
    /** Chiffre en ballon, haut de 1,6 et large de 1 environ, centré ; blanc : la couleur vient de la teinte au dessin. */
    fun digit(d: Int): Sculpt {
        val s = Sculpt(); val l = Look.of(0xFFFFFF, gloss = 0.86f, sss = 0.35f); val r = 0.165f
        fun line(vararg p: Float) { for (i in 0 until p.size / 2 - 1) s.limb(p[i * 2], p[i * 2 + 1], 0f, p[i * 2 + 2], p[i * 2 + 3], 0f, r, r, l, 0.004f) }
        /** Arc de [a0] à [a1] degrés (0 = droite, 90 = haut). */
        fun arc(cx: Float, cy: Float, rx: Float, ry: Float, a0: Float, a1: Float) {
            val n = 20; val q = FloatArray(n * 2 + 2)
            for (i in 0..n) { val a = (a0 + (a1 - a0) * i / n) * PI.toFloat() / 180f; q[i * 2] = cx + rx * cos(a); q[i * 2 + 1] = cy + ry * sin(a) }
            line(*q)
        }
        when (d) {
            0 -> arc(0f, 0f, 0.36f, 0.62f, 0f, 360f)
            1 -> line(-0.22f, 0.36f, 0.06f, 0.62f, 0.06f, -0.62f)
            2 -> { arc(0f, 0.28f, 0.34f, 0.34f, 165f, -38f); line(0.27f, 0.07f, -0.34f, -0.62f, 0.38f, -0.62f) }
            3 -> { arc(-0.02f, 0.31f, 0.32f, 0.31f, 150f, -90f); arc(-0.02f, -0.30f, 0.36f, 0.32f, 90f, -150f) }
            4 -> line(0.18f, -0.62f, 0.18f, 0.62f, -0.40f, -0.20f, 0.42f, -0.20f)
            5 -> { line(0.30f, 0.62f, -0.26f, 0.62f, -0.30f, 0.08f); arc(-0.02f, -0.22f, 0.37f, 0.38f, 130f, -145f) }
            6 -> { arc(0f, -0.25f, 0.35f, 0.37f, 0f, 360f); arc(0.32f, -0.15f, 0.67f, 0.80f, 180f, 108f) }
            7 -> line(-0.34f, 0.62f, 0.36f, 0.62f, -0.10f, -0.62f)
            8 -> { arc(0f, 0.32f, 0.29f, 0.30f, 0f, 360f); arc(0f, -0.30f, 0.35f, 0.33f, 0f, 360f) }
            else -> { arc(0f, 0.25f, 0.35f, 0.37f, 0f, 360f); arc(-0.32f, 0.15f, 0.67f, 0.80f, 0f, -72f) }
        }
        return s
    }

    /** Nuage-jouet : une couronne de boules dodues autour d'un coussin ; le dessus est à y = 0, demi-largeur 1,3. */
    fun cloud(seed: Int, rgb: Int = 0xFBFAFF): Sculpt {
        val s = Sculpt(sharp = 0.05f); val l = Look.of(rgb, gloss = 0.22f, emis = 0.07f, sss = 0.9f); val rnd = java.util.Random(seed.toLong())
        s.egg(0f, -0.36f, 0f, 1.0f, 0.38f, 0.62f, l, 0.05f)
        val n = 9
        for (i in 0 until n) {
            val a = 2f * PI.toFloat() * i / n + 0.2f * rnd.nextFloat()
            val side = kotlin.math.abs(cos(a)); val r = 0.40f + 0.09f * rnd.nextFloat() - 0.10f * side
            s.ball(cos(a) * 0.98f, -0.44f + 0.05f * rnd.nextFloat(), sin(a) * 0.56f, r, l, 0.075f)
        }
        s.ball(-0.42f, -0.40f, 0.1f, 0.42f, l, 0.05f); s.ball(0.40f, -0.42f, 0.02f, 0.44f, l, 0.05f)
        return s
    }

    /** Montgolfière : l'enveloppe est centrée au-dessus de la nacelle, dont le plancher est à y = 0. */
    fun balloon(): Sculpt {
        val s = Sculpt(); val skin = Look.of(0xFF8FA8, gloss = 0.75f, sss = 0.6f); val wood = Look.of(0xC98A55, gloss = 0.35f); val rim = Look.of(0xFFD36B, gloss = 0.8f); val rope = Look.of(0xFFF2DC, gloss = 0.3f)
        s.egg(0f, 4.0f, 0f, 1.5f, 1.55f, 1.5f, skin, 0.1f); s.limb(0f, 3.0f, 0f, 0f, 2.45f, 0f, 0.95f, 0.42f, skin, 0.35f)
        s.ring(0f, 2.18f, 0f, 0.36f, 0.075f, rim)
        s.box(0f, 0.32f, 0f, 0.72f, 0.36f, 0.5f, 0.14f, wood); s.carve(0f, 0.62f, 0f, 0.6f, 0.42f, 0.38f, 0.04f, Look.of(0x8A5630, 0.2f))
        for (a in intArrayOf(-1, 1)) for (b in intArrayOf(-1, 1)) s.limb(a * 0.64f, 0.66f, b * 0.42f, a * 0.30f, 2.2f, b * 0.24f, 0.055f, 0.055f, rope, 0.01f)
        s.limb(-0.62f, 0.68f, 0.44f, 0.62f, 0.68f, 0.44f, 0.065f, 0.065f, rim, 0.02f); s.limb(-0.62f, 0.68f, -0.44f, 0.62f, 0.68f, -0.44f, 0.065f, 0.065f, rim, 0.02f)
        s.limb(-0.68f, 0.68f, -0.4f, -0.68f, 0.68f, 0.4f, 0.065f, 0.065f, rim, 0.02f); s.limb(0.68f, 0.68f, -0.4f, 0.68f, 0.68f, 0.4f, 0.065f, 0.065f, rim, 0.02f)
        return s
    }
    private val STRIPE = intArrayOf(0xFF7E9A, 0xFFD15C, 0x6EC6FF, 0xFFF4E6)
    /** Fuseaux de couleur de l'enveloppe. */
    fun balloonPaint(x: Float, y: Float, z: Float, o: FloatArray) {
        if (y < 2.34f || y < 2.6f && x * x + z * z > 0.6f) return
        val a = (kotlin.math.atan2(z, x) / (2f * PI.toFloat()) + 1f) * 12f; val i = a.toInt(); val f = a - i
        val c = STRIPE[i % 4]; val d = STRIPE[(i + 1) % 4]; val t = ((f - 0.42f) / 0.16f).coerceIn(0f, 1f)
        for (k in 0..2) { val sh = 16 - 8 * k; val p = ((c shr sh) and 255) / 255f; val q = ((d shr sh) and 255) / 255f; o[k] = p + (q - p) * t }
    }
    /** Étoile dodue à cinq branches, rayon 1. */
    fun star(rgb: Int, emis: Float): Sculpt {
        val s = Sculpt(); val l = Look.of(rgb, gloss = 0.9f, emis = emis, sss = 0.5f)
        s.egg(0f, 0f, 0f, 0.5f, 0.5f, 0.32f, l, 0.1f)
        for (i in 0 until 5) { val a = PI.toFloat() / 2f + i * 2f * PI.toFloat() / 5f; s.limb(0f, 0f, 0f, cos(a) * 0.80f, sin(a) * 0.80f, 0f, 0.34f, 0.15f, l, 0.16f) }
        return s
    }
}
