package com.goodbrainrot.app.ui.house

import com.goodbrainrot.app.ui.clay.Toy
import com.goodbrainrot.app.ui.clay.clay
import com.goodbrainrot.app.ui.house.HouseToys.HD
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * L'héliport sur le toit du garage et ses machines. Mêmes matières que [HouseWingToys] ; aucune machine n'a de visage. Elles
 * regardent vers la droite (x), l'origine au sol.
 */
internal object HousePadToys {
    private const val PIF = PI.toFloat()
    /** Demi-largeur de la plateforme ; où s'ouvre la trappe de l'échelle, depuis son milieu. */
    const val W = 2.92f; const val HATCH = 2.42f; const val HATCH_Z = -0.86f
    /** Le moyeu du rotor. */
    const val HUB_X = -0.26f; const val HUB_Y = 1.64f; const val TAIL_X = -1.04f; const val TAIL_Y = 0.74f

    /** La plateforme, sur ses poteaux qui descendent jusqu'aux tuiles ; un garde-corps au fond et sur les côtés. */
    val DECK = Toy("w_pad") { clay(0.048f) {
        box(0, 0f, -0.075f, 0f, W, 0.075f, HD + 0.02f, r = 0.04f); box(3, HATCH, -0.075f, HATCH_Z, 0.32f, 0.20f, 0.27f, r = 0.02f, cut = true); box(1, 0f, -0.075f, HD + 0.02f, W - 0.02f, 0.050f, 0.030f, r = 0.028f)
        for (x in floatArrayOf(-2.62f, -0.88f, 0.88f, 2.62f)) for (z in floatArrayOf(-0.86f, 0.90f)) rod(3, x, -0.10f, z, x, if (z > 0f) -0.72f else -0.40f, z, 0.055f)
        for (k in 0..2) { val a = -2.62f + 1.747f * k; rod(3, a, -0.66f, 0.90f, a + 0.52f, -0.13f, 0.90f, 0.034f); rod(3, a + 1.747f, -0.66f, 0.90f, a + 1.747f - 0.52f, -0.13f, 0.90f, 0.034f) }
        for (k in 0..4) rod(5, -2.80f + 1.40f * k, -0.05f, -HD + 0.08f, -2.80f + 1.40f * k, 0.36f, -HD + 0.08f, 0.034f); rod(5, -2.80f, 0.36f, -HD + 0.08f, 2.80f, 0.36f, -HD + 0.08f, 0.034f)
        for (s in intArrayOf(-1, 1)) { rod(5, s * 2.80f, 0.36f, -HD + 0.08f, s * 2.80f, 0.36f, 0.62f, 0.034f); rod(5, s * 2.80f, -0.05f, 0.62f, s * 2.80f, 0.36f, 0.62f, 0.034f) }
    } }
    /** Le cercle peint, un point au milieu : large et mat. */
    val MARK = Toy("w_padmark") { clay(0.034f) { ring(0, 0f, 0f, 0f, 0.80f, 0.040f); cyl(0, 0f, 0f, 0f, 0.20f, 0.030f, r = 0.02f) } }
    /** Les petites lampes autour du cercle, qu'on gagne. */
    val LAMPS = Toy("w_padlamps") { clay(0.022f) { ring(1, 0f, 0.02f, 0f, 0.95f, 0.030f); for (k in 0..9) { val a = 2f * PIF * (k + 0.5f) / 10f; cyl(4, 0.95f * cos(a), 0.035f, 0.95f * sin(a), 0.062f, 0.030f, r = 0.02f); ball(6, 0.95f * cos(a), 0.080f, 0.95f * sin(a), 0.048f, 0.036f, 0.048f) } } }
    /** Le bord de la trappe, et le haut de l'échelle qui en dépasse. */
    val HATCHWAY = Toy("w_padhatch") { clay(0.030f) {
        for (s in intArrayOf(-1, 1)) { box(3, s * 0.34f, 0.03f, 0f, 0.045f, 0.035f, 0.31f, r = 0.02f); box(3, 0f, 0.03f, s * 0.29f, 0.38f, 0.035f, 0.045f, r = 0.02f); rod(3, s * 0.18f, -0.90f, -0.14f, s * 0.18f, 0.44f, -0.17f, 0.034f) }
        for (k in 0..3) rod(3, -0.18f, -0.62f + 0.27f * k, -0.15f, 0.18f, -0.62f + 0.27f * k, -0.15f, 0.026f); box(4, 0f, -0.17f, 0f, 0.33f, 0.025f, 0.28f) } }
    /** La trappe, vue du garage. */
    val TRAP = Toy("w_padtrap") { clay(0.024f) { box(3, 0f, 0f, 0f, 0.33f, 0.035f, 0.17f, r = 0.02f); box(4, 0f, -0.012f, 0f, 0.27f, 0.032f, 0.115f, r = 0.01f) } }

    /** L'hélicoptère, ouvert : elle s'assoit dedans, la tête sous le rotor. */
    val HELI = Toy("w_heli") { clay(0.021f) {
        box(0, 0.10f, 0.42f, 0f, 0.44f, 0.20f, 0.30f, r = 0.17f); ball(0, 0.44f, 0.41f, 0f, 0.25f, 0.19f, 0.27f, blend = 0.06f)
        box(0, -0.36f, 0.58f, 0f, 0.18f, 0.18f, 0.23f, r = 0.14f, blend = 0.07f); rod(0, -0.46f, 0.58f, 0f, -1.00f, 0.72f, 0f, 0.115f, 0.060f, blend = 0.06f)
        box(1, 0.09f, 0.70f, 0f, 0.27f, 0.20f, 0.215f, r = 0.08f, cut = true); box(1, 0.08f, 0.45f, 0f, 0.25f, 0.030f, 0.20f, r = 0.025f)
        box(1, -1.06f, 0.88f, 0f, 0.075f, 0.17f, 0.026f, r = 0.024f, roll = 0.28f); box(1, -0.88f, 0.72f, 0f, 0.09f, 0.022f, 0.22f, r = 0.02f)
        box(1, 0.05f, 0.335f, 0f, 0.46f, 0.030f, 0.306f, r = 0.02f); box(6, 0.42f, 0.645f, 0f, 0.022f, 0.110f, 0.185f, r = 0.02f, roll = 0.42f); ball(6, 0.50f, 0.255f, 0f, 0.050f)
        rod(5, -0.34f, 0.70f, 0f, HUB_X, HUB_Y - 0.04f, 0f, 0.040f); for (s in intArrayOf(-1, 1)) rod(5, -0.36f, 0.68f, s * 0.16f, HUB_X, 1.38f, 0f, 0.020f)
        for (s in intArrayOf(-1, 1)) { rod(4, -0.36f, 0.040f, s * 0.27f, 0.44f, 0.040f, s * 0.27f, 0.032f); rod(4, 0.44f, 0.040f, s * 0.27f, 0.55f, 0.10f, s * 0.27f, 0.030f); for (x in floatArrayOf(-0.18f, 0.28f)) rod(5, x, 0.05f, s * 0.27f, x, 0.28f, s * 0.18f, 0.022f) }
    } }
    /** Le rotor, autour de son moyeu ; le petit, à la queue, tourne debout. */
    val ROTOR = Toy("w_rotor") { clay(0.018f) { cyl(5, 0f, 0f, 0f, 0.075f, 0.045f, r = 0.03f); for (k in 0..2) { val a = 2f * PIF * k / 3f; rod(4, 0f, 0.012f, 0f, 0.76f * cos(a), 0.012f, 0.76f * sin(a), 0.030f, 0.036f); ball(1, 0.78f * cos(a), 0.012f, 0.78f * sin(a), 0.048f) } } }
    val PROP = Toy("w_prop") { clay(0.014f) { disc(5, 0f, 0f, 0f, 0.032f, 0.026f, r = 0.012f); for (k in 0..2) { val a = 2f * PIF * k / 3f; rod(1, 0f, 0f, 0f, 0.15f * cos(a), 0.15f * sin(a), 0f, 0.018f, 0.026f) } } }
    /** L'air brassé par les pales : un disque à peine visible. */
    val BLUR = Toy("w_rotorblur") { clay(0.040f) { cyl(0, 0f, 0f, 0f, 0.80f, 0.024f, r = 0.02f) } }

    /** La soucoupe : une assiette ronde, un siège au milieu, des hublots de lumière tout autour. */
    val SAUCER = Toy("w_saucer") { clay(0.022f) {
        ball(0, 0f, 0.16f, 0f, 0.68f, 0.135f, 0.68f); ring(1, 0f, 0.155f, 0f, 0.655f, 0.042f, blend = 0.02f); ball(5, 0f, 0.050f, 0f, 0.36f, 0.10f, 0.36f, blend = 0.03f)
        cyl(1, 0f, 0.30f, 0f, 0.36f, 0.13f, r = 0.04f, cut = true); cyl(3, 0f, 0.165f, 0f, 0.29f, 0.025f, r = 0.02f); ring(5, 0f, 0.262f, 0f, 0.415f, 0.034f)
        for (k in 0..9) { val a = 2f * PIF * k / 10f; ball(6, 0.560f * cos(a), 0.226f, 0.560f * sin(a), 0.046f, 0.030f, 0.046f) } } }
    /** Sa bulle, posée sur le col. */
    val BUBBLE = Toy("w_bubble") { clay(0.036f) { ball(0, 0f, 0.27f, 0f, 0.43f, 1.05f, 0.43f); box(0, 0f, -0.23f, 0f, 1f, 0.50f, 1f, r = 0.01f, cut = true) } }

    /** Le nid du dragon : un gros coussin rond, bordé. */
    val NEST = Toy("w_nest") { clay(0.036f) { ball(1, 0f, 0.035f, 0f, 0.60f, 0.070f, 0.56f); ring(0, 0f, 0.070f, 0f, 0.58f, 0.075f) } }
}
