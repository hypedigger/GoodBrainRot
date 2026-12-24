package com.goodbrainrot.app.ui.jump

import com.goodbrainrot.app.ui.toybox.Look
import com.goodbrainrot.app.ui.toybox.Sculpt
import com.goodbrainrot.app.ui.toybox.ToyMesh
import com.goodbrainrot.app.ui.toybox.ToyParts
import com.goodbrainrot.app.ui.toybox.ToyRig
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Saut vers les étoiles — les sculptures : la grenouille en combinaison, les nuages, la lune, les tours. */
internal object JumpArt {
    // os de la grenouille (côté 0 : x positif, côté 1 : x négatif)
    const val BODY = 0; const val HEAD = 1
    fun arm(side: Int) = 2 + side * 2
    fun hand(side: Int) = 3 + side * 2
    fun thigh(side: Int) = 6 + side * 3
    fun shin(side: Int) = 7 + side * 3
    fun foot(side: Int) = 8 + side * 3
    fun rig() = ToyRig(
        intArrayOf(-1, 0, 0, 2, 0, 4, 0, 6, 7, 0, 9, 10),
        floatArrayOf(0f, 0.55f, 0f, 0f, 1.04f, 0f, 0.36f, 0.86f, 0.02f, 0.62f, 0.66f, 0.05f, -0.36f, 0.86f, 0.02f, -0.62f, 0.66f, 0.05f,
            0.20f, 0.46f, 0f, 0.33f, 0.28f, 0.08f, 0.32f, 0.10f, 0.02f, -0.20f, 0.46f, 0f, -0.33f, 0.28f, 0.08f, -0.32f, 0.10f, 0.02f)
    )
    val EYE = floatArrayOf(0.36f, 1.80f, 0.17f); const val EYE_R = 0.20f

    private val SKIN = Look.of(0x62C832, gloss = 0.80f, sss = 0.55f)
    private val PAD = Look.of(0xE9E27C, gloss = 0.7f, sss = 0.5f)
    private val SUIT = Look.of(0xF4F3FA, gloss = 0.45f, sss = 0.5f)
    private val STEEL = Look.of(0xB9BED2, gloss = 1f, sss = 0f)

    fun frog(): Sculpt {
        val s = Sculpt(sharp = 0.012f, boneSoft = 0.05f)
        // tête large, menton rond, deux bosses pour les yeux
        s.egg(0f, 1.42f, 0.02f, 0.62f, 0.40f, 0.50f, SKIN, 0.1f, HEAD); s.egg(0f, 1.30f, 0.05f, 0.66f, 0.31f, 0.52f, SKIN, 0.12f, HEAD)
        for (k in intArrayOf(1, -1)) s.ball(k * 0.36f, 1.78f, 0.08f, 0.235f, SKIN, 0.10f, HEAD)
        s.dab(0.47f, 1.33f, 0.44f, 0.125f, 0.105f, 0.16f, Look.of(0xFF8FA6, 0.6f, sss = 0.8f), 0.45f); s.dab(-0.47f, 1.33f, 0.44f, 0.125f, 0.105f, 0.16f, Look.of(0xFF8FA6, 0.6f, sss = 0.8f), 0.45f)
        for (k in intArrayOf(1, -1)) s.dab(k * 0.05f, 1.45f, 0.53f, 0.018f, 0.022f, 0.05f, Look.of(0x3E8A1E, 0.5f), 0.7f)
        // combinaison
        s.egg(0f, 0.66f, 0.01f, 0.41f, 0.40f, 0.37f, SUIT, 0.03f, BODY); s.egg(0f, 0.50f, 0.03f, 0.40f, 0.24f, 0.36f, SUIT, 0.08f, BODY)
        s.ring(0f, 1.02f, 0.01f, 0.335f, 0.062f, STEEL, 0.9f, 0.015f, BODY)
        s.ring(0f, 0.93f, 0.01f, 0.35f, 0.048f, Look.of(0x8F96B5, 0.8f, sss = 0f), 1f, 0.02f, BODY)
        s.box(0f, 0.70f, 0.375f, 0.185f, 0.125f, 0.055f, 0.04f, Look.of(0xE4E5F0, 0.75f), 0.012f, BODY)
        val dark = Look.of(0x4B4F6B, 0.9f)
        s.ball(-0.078f, 0.75f, 0.425f, 0.040f, dark, 0.006f, BODY); s.ball(0.078f, 0.75f, 0.425f, 0.040f, dark, 0.006f, BODY)
        s.ball(-0.085f, 0.645f, 0.425f, 0.024f, Look.of(0xFF7E9A, 0.9f, 0.35f), 0.006f, BODY); s.ball(0f, 0.645f, 0.425f, 0.024f, Look.of(0xFFD15C, 0.9f, 0.35f), 0.006f, BODY); s.ball(0.085f, 0.645f, 0.425f, 0.024f, Look.of(0x6EC6FF, 0.9f, 0.35f), 0.006f, BODY)
        // sac à dos et ses deux bonbonnes
        s.box(0f, 0.78f, -0.43f, 0.33f, 0.36f, 0.16f, 0.11f, Look.of(0xE9E8F5, 0.6f), 0.03f, BODY)
        for (k in intArrayOf(1, -1)) { s.limb(k * 0.37f, 0.60f, -0.43f, k * 0.37f, 0.94f, -0.43f, 0.10f, 0.10f, Look.of(0xFFB45E, 0.85f), 0.015f, BODY); s.ball(k * 0.37f, 1.06f, -0.43f, 0.05f, STEEL, 0.02f, BODY) }
        for (side in 0..1) {
            val k = if (side == 0) 1f else -1f
            // bras : manche blanche, main verte à quatre doigts
            s.limb(k * 0.33f, 0.86f, 0.02f, k * 0.50f, 0.76f, 0.035f, 0.115f, 0.125f, SUIT, 0.05f, arm(side)); s.ball(k * 0.535f, 0.738f, 0.04f, 0.125f, Look.of(0xC9CCDF, 0.8f), 0.01f, arm(side))
            s.limb(k * 0.56f, 0.72f, 0.045f, k * 0.62f, 0.66f, 0.05f, 0.092f, 0.088f, SKIN, 0.03f, arm(side))
            s.limb(k * 0.62f, 0.66f, 0.05f, k * 0.78f, 0.50f, 0.08f, 0.088f, 0.095f, SKIN, 0.05f, hand(side))
            val fx = floatArrayOf(0.95f, 0.94f, 0.86f, 0.70f); val fy = floatArrayOf(0.51f, 0.41f, 0.33f, 0.36f); val fz = floatArrayOf(0.13f, 0.08f, 0.06f, 0.13f)
            for (i in 0..3) { s.limb(k * 0.80f, 0.47f, 0.085f, k * fx[i], fy[i], fz[i], 0.05f, 0.042f, SKIN, 0.035f, hand(side)); s.ball(k * fx[i], fy[i], fz[i], 0.058f, SKIN, 0.02f, hand(side)); s.dab(k * (fx[i] + (fx[i] - 0.80f) * 0.25f), fy[i] + (fy[i] - 0.47f) * 0.25f, fz[i], 0.05f, 0.05f, 0.06f, PAD, 0.5f) }
            // jambes repliées et grands pieds palmés
            s.limb(k * 0.22f, 0.46f, 0f, k * 0.34f, 0.29f, 0.09f, 0.175f, 0.155f, SKIN, 0.06f, thigh(side))
            s.limb(k * 0.34f, 0.28f, 0.08f, k * 0.32f, 0.11f, 0.02f, 0.14f, 0.10f, SKIN, 0.05f, shin(side))
            s.egg(k * 0.33f, 0.075f, 0.13f, 0.14f, 0.075f, 0.20f, SKIN, 0.05f, foot(side))
            for (i in -1..1) { val tx = k * 0.33f + i * 0.115f; val tz = 0.33f - abs(i) * 0.035f; s.ball(tx, 0.068f, tz, 0.068f, SKIN, 0.035f, foot(side)); s.dab(tx, 0.075f, tz + 0.045f, 0.055f, 0.05f, 0.05f, PAD, 0.5f) }
        }
        return s
    }

    /** Point de la peau de la tête, devant (x, y). */
    private fun face(f: Sculpt, x: Float, y: Float): Float { var z = 1.2f; repeat(60) { val d = f.d(x, y, z); if (d < 0.0015f) return z; z -= d * 0.8f }; return z }
    fun smile(): Sculpt {
        val f = frog(); val s = Sculpt(); val l = Look.of(0x2C6A16, 0.6f); var px = 0f; var py = 0f; var pz = 0f; val n = 16
        for (i in 0..n) { val t = i / n.toFloat() * 2f - 1f; val x = t * 0.30f; val y = 1.245f + 0.055f * t * t + 0.012f * abs(t) * abs(t); val z = face(f, x, y) + 0.001f
            if (i > 0) s.limb(px, py, pz, x, y, z, 0.0135f, 0.0135f, l, 0.004f); px = x; py = y; pz = z }
        s.ball(-0.30f, 1.313f, face(f, -0.30f, 1.313f), 0.02f, l, 0.01f); s.ball(0.30f, 1.313f, face(f, 0.30f, 1.313f), 0.02f, l, 0.01f)
        return s
    }
    /** Bouche ouverte, centrée sur l'origine et tournée vers l'avant ; largeur 1. */
    fun mouth(): Sculpt {
        val s = Sculpt(); s.egg(0f, 0f, 0f, 0.5f, 0.42f, 0.12f, Look.of(0x7A2338, 0.5f), 0.02f)
        s.egg(0f, -0.2f, 0.06f, 0.30f, 0.17f, 0.10f, Look.of(0xFF7F95, 0.7f), 0.03f); return s
    }
    fun mouthZ(): Float = face(frog(), 0f, 1.25f)

    /** Un étage de tour : quatre montants, des croisillons, et des tubes de lumière chaude. Haut de 4, large de 2. */
    fun tower(): Sculpt {
        val s = Sculpt(); val pink = Look.of(0xE8749A, 0.6f, sss = 0.4f); val warm = Look.of(0xFFB05A, 0.5f, emis = 1f); val brace = Look.of(0xF08E86, 0.6f, emis = 0.12f, sss = 0.4f)
        for (a in intArrayOf(-1, 1)) for (b in intArrayOf(-1, 1)) {
            s.box(a * 0.9f, 2f, b * 0.9f, 0.16f, 2.1f, 0.16f, 0.06f, pink, 0.02f)
            s.box(a * 0.72f, 2f, b * 0.92f, 0.05f, 2.1f, 0.05f, 0.03f, warm, 0.01f)
        }
        for (b in intArrayOf(-1, 1)) {
            s.limb(-0.85f, 0.1f, b * 0.9f, 0.85f, 1.9f, b * 0.9f, 0.07f, 0.07f, brace, 0.02f); s.limb(0.85f, 0.1f, b * 0.9f, -0.85f, 1.9f, b * 0.9f, 0.07f, 0.07f, brace, 0.02f)
            s.limb(-0.85f, 2.1f, b * 0.9f, 0.85f, 3.9f, b * 0.9f, 0.07f, 0.07f, brace, 0.02f); s.limb(0.85f, 2.1f, b * 0.9f, -0.85f, 3.9f, b * 0.9f, 0.07f, 0.07f, brace, 0.02f)
            for (y in intArrayOf(0, 2)) s.limb(-0.9f, y.toFloat(), b * 0.9f, 0.9f, y.toFloat(), b * 0.9f, 0.09f, 0.09f, pink, 0.02f)
        }
        return s
    }
    /** Plate-forme ronde posée sur une tour : disque corail, lanterne, coupole bleue. */
    fun lantern(): Sculpt {
        val s = Sculpt(); val coral = Look.of(0xF0707E, 0.8f, sss = 0.4f); val warm = Look.of(0xFFD08A, 0.5f, emis = 1f); val blue = Look.of(0x57B7DA, 0.9f, sss = 0.4f)
        s.ring(0f, 0f, 0f, 1.75f, 0.32f, coral, 0.8f, 0.05f); s.egg(0f, 0f, 0f, 1.75f, 0.28f, 1.75f, coral, 0.1f); s.egg(0f, -0.42f, 0f, 1.2f, 0.25f, 1.2f, warm, 0.05f)
        s.ring(0f, 0.34f, 0f, 1.3f, 0.2f, Look.of(0xF79AA8, 0.8f), 0.9f, 0.05f); s.limb(0f, 0.5f, 0f, 0f, 1.0f, 0f, 1.0f, 0.95f, warm, 0.03f); s.ring(0f, 1.32f, 0f, 1.05f, 0.2f, coral, 0.8f, 0.04f)
        s.egg(0f, 1.5f, 0f, 0.92f, 0.62f, 0.92f, blue, 0.05f); s.limb(0f, 2.0f, 0f, 0f, 2.7f, 0f, 0.12f, 0.05f, blue, 0.1f); s.ball(0f, 2.8f, 0f, 0.13f, warm, 0.03f)
        for (i in 0 until 12) { val a = i * PI.toFloat() / 6f; s.ball(cos(a) * 2.03f, 0.03f, sin(a) * 2.03f, 0.10f, Look.of(0xFFF3D6, 0.5f, emis = 0.9f), 0.02f) }
        return s
    }
    /** Lune-jouet, rayon 2,4, le dessus à y = 0, avec ses cratères. */
    fun moon(): Sculpt {
        val s = Sculpt(sharp = 0.05f); val l = Look.of(0xF6E9C4, 0.35f, 0.10f, sss = 0.7f); s.ball(0f, -2.4f, 0f, 2.4f, l)
        val rnd = java.util.Random(5); val dark = Look.of(0xE2CDA0, 0.3f, 0.05f, sss = 0.6f)
        for (i in 0 until 26) {
            val a = i * 2.4f; val yy = 0.80f - 1.75f * (i + 0.5f) / 26f; val r = kotlin.math.sqrt(1f - yy * yy); val c = 0.18f + 0.34f * rnd.nextFloat()
            val x = cos(a) * r * 2.42f; val y = -2.4f + yy * 2.42f; val z = sin(a) * r * 2.42f
            s.carve(x, y, z, c, c, c, 0.10f, dark)
        }
        return s
    }
    /** Coussin rebondissant posé sur certains nuages. */
    fun jelly(): Sculpt {
        val s = Sculpt(); s.egg(0f, 0.10f, 0f, 0.82f, 0.26f, 0.56f, Look.of(0xFF7FB4, 0.95f, 0.05f, sss = 1f), 0.05f)
        s.box(0f, -0.02f, 0f, 0.86f, 0.09f, 0.60f, 0.09f, Look.of(0xFFD15C, 0.9f), 0.03f); return s
    }
    /** Hélice d'un nuage voyageur. */
    fun propeller(): Sculpt {
        val s = Sculpt(); val r = Look.of(0xFF8A5C, 0.85f); s.ball(0f, 0f, 0f, 0.12f, Look.of(0xFFD15C, 0.9f), 0.02f)
        for (i in 0..2) { val a = i * 2.0944f; s.egg(cos(a) * 0.27f, sin(a) * 0.27f, 0f, 0.24f, 0.10f, 0.045f, r, 0.03f, az = i * 120f) }
        return s
    }
    fun flag(): Sculpt {
        val s = Sculpt(); s.limb(0f, -0.2f, 0f, 0f, 1.7f, 0f, 0.05f, 0.045f, Look.of(0xF7F4FF, 0.8f), 0.01f); s.ball(0f, 1.78f, 0f, 0.10f, Look.of(0xFFD15C, 0.95f, 0.25f), 0.01f)
        s.box(0.42f, 1.36f, 0f, 0.40f, 0.26f, 0.05f, 0.045f, Look.of(0xFF6F8F, 0.6f, sss = 0.6f), 0.01f); return s
    }
    fun saturn(): Sculpt {
        val s = Sculpt(); s.ball(0f, 0f, 0f, 1f, Look.of(0xFFC27A, 0.6f, sss = 0.6f), 0.02f)
        s.ring(0f, 0f, 0f, 1.62f, 0.22f, Look.of(0xF7A6C8, 0.7f, sss = 0.5f), 0.22f, 0.01f); return s
    }

    /** Ordre des maillages, le même que [Mesh]. */
    fun jobs(): List<() -> ToyMesh> = listOf(
        { ToyMesh.sculpt(frog(), 0.024f, 0.14f) }, { ToyMesh.sculpt(smile(), 0.010f, 0.02f) }, { ToyMesh.sculpt(mouth(), 0.03f, 0.05f) }, { ToyMesh.globe(0xFFFFFF, 1f) },
        { ToyMesh.sculpt(ToyParts.cloud(3), 0.06f, 0.34f) }, { ToyMesh.sculpt(ToyParts.cloud(11), 0.06f, 0.34f) }, { ToyMesh.sculpt(ToyParts.balloon(), 0.062f, 0.3f, ToyParts::balloonPaint) },
        { ToyMesh.sculpt(tower(), 0.085f, 0.2f) }, { ToyMesh.sculpt(lantern(), 0.10f, 0.3f) }, { ToyMesh.sculpt(moon(), 0.09f, 0.3f) }, { ToyMesh.sculpt(jelly(), 0.035f, 0.15f) },
        { ToyMesh.sculpt(propeller(), 0.025f, 0.08f) }, { ToyMesh.sculpt(flag(), 0.03f, 0.1f) }, { ToyMesh.sculpt(saturn(), 0.08f, 0.2f) }, { ToyMesh.sculpt(ToyParts.star(0xFFD34E, 0.30f), 0.045f, 0.2f) }
    ) + (0..9).map { d -> { ToyMesh.sculpt(ToyParts.digit(d), 0.042f, 0.12f) } } + { ToyMesh.sculpt(ToyParts.cloud(3), 0.105f, 0.34f) } + { ToyMesh.sculpt(ToyParts.cloud(11), 0.105f, 0.34f) }
}

/** Rang de chaque maillage dans [JumpArt.jobs]. */
internal object Mesh {
    const val FROG = 0; const val SMILE = 1; const val MOUTH = 2; const val GLOBE = 3; const val CLOUD = 4; const val BALLOON = 6; const val TOWER = 7; const val LANTERN = 8; const val MOON = 9
    const val JELLY = 10; const val PROP = 11; const val FLAG = 12; const val SATURN = 13; const val STAR = 14; const val DIGIT = 15; const val FAR_CLOUD = 25
}
