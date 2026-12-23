package com.goodbrainrot.app.ui.house

import com.goodbrainrot.app.ui.clay.Toy
import com.goodbrainrot.app.ui.clay.clay
import com.goodbrainrot.app.ui.clay.glow
import com.goodbrainrot.app.ui.clay.palette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Les jouets de la maison de poupée, tous modelés par le calcul. Matières : 0 et 1 la couleur choisie (vive, claire),
 * 2 blanc, 3 bois, 4 sombre, 5 métal, 6 et 7 au choix du meuble. Une unité : à peu près la hauteur d'une porte de poupée.
 */
internal object HouseToys {
    /** Demi-largeur, hauteur et demi-profondeur d'une pièce ; hauteur d'un étage à l'autre. */
    const val HW = 2.1f; const val HH = 2.45f; const val HD = 1.2f; const val STOREY = 2.60f; const val GAP = 0.05f
    private const val PIF = PI.toFloat()

    // ------------------------------------------------------------------------------------------ la maison
    val FLOOR = Toy("h_floor") { clay(0.06f) { box(0, 0f, -0.075f, 0f, HW + GAP, 0.075f, HD + 0.06f, r = 0.045f) } }
    val WALL = Toy("h_wall") { clay(0.06f) { box(0, 0f, HH / 2f, 0f, HW + GAP, HH / 2f + 0.02f, 0.05f, r = 0.02f); box(1, 0f, 0.09f, 0.07f, HW, 0.09f, 0.045f, r = 0.03f); box(1, 0f, HH - 0.05f, 0.06f, HW, 0.05f, 0.05f, r = 0.03f) } }
    val SIDE = Toy("h_side") { clay(0.055f) { box(0, 0f, HH / 2f, 0f, 0.075f, HH / 2f + 0.08f, HD + 0.06f, r = 0.05f) } }
    /** Le mur du milieu, et son arche : la mascotte passe d'une pièce à l'autre. */
    val ARCH = Toy("h_arch") { clay(0.045f) {
        box(0, 0f, HH / 2f, 0f, 0.05f, HH / 2f + 0.08f, HD + 0.06f, r = 0.035f)
        form(0, 0f, 0.62f, LANE, 0.3f, 1.4f, 0.62f, blend = 0.03f, cut = true) { _, y, z -> if (y > 0.28f) sqrt((y - 0.28f) * (y - 0.28f) + z * z) - 0.52f else max(abs(z) - 0.52f, -1.4f - y) }
    } }
    const val LANE = 0.52f
    val ROOF = Toy("h_roof") { clay(0.075f) {
        val w = 2 * HW + 0.55f; val h = 1.95f; val l = sqrt(w * w + h * h)
        form(1, 0f, h / 2f, 0f, w, h / 2f + 0.1f, HD) { x, y, z -> val a = (abs(x) * h + (y + h / 2f) * w - h * w) / l; max(max(a, -(y + h / 2f)), abs(z) - HD + 0.10f) }
    } }
    val TILES = Toy("h_tiles") { clay(0.072f) {
        val w = 2 * HW + 0.55f; val h = 1.95f; val l = sqrt(w * w + h * h)
        for (s in intArrayOf(-1, 1)) { val roll = -s * atan2(h, w)
            for (k in 0..5) { val t = (k + 0.5f) / 6f; box(0, s * w * (1f - t) + s * 0.06f, h * t + 0.075f, 0.06f, l / 12f + 0.09f, 0.095f, HD + 0.14f, r = 0.06f, roll = roll + s * 0.07f) } }
        box(0, 0f, h + 0.16f, 0.06f, 0.16f, 0.13f, HD + 0.16f, r = 0.10f)
    } }
    val ATTIC = Toy("h_attic") { clay(0.032f) { ring(2, 0f, 0f, 0f, 0.40f, 0.075f, flat = false); disc(6, 0f, 0f, -0.01f, 0.38f, 0.03f, r = 0.01f); box(2, 0f, 0f, 0.02f, 0.36f, 0.030f, 0.03f, r = 0.02f); box(2, 0f, 0f, 0.02f, 0.030f, 0.36f, 0.03f, r = 0.02f) } }
    val CHIMNEY = Toy("h_chimney") { clay(0.05f) { box(0, 0f, 0.35f, 0f, 0.22f, 0.45f, 0.22f, r = 0.05f); box(2, 0f, 0.80f, 0f, 0.28f, 0.08f, 0.28f, r = 0.06f) } }
    val WINDOW = Toy("h_window") { clay(0.032f) {
        box(6, 0f, 0f, 0f, 0.44f, 0.42f, 0.03f, r = 0.01f)
        box(2, 0f, 0.44f, 0.03f, 0.50f, 0.055f, 0.05f, r = 0.03f); box(2, 0f, -0.44f, 0.05f, 0.54f, 0.05f, 0.09f, r = 0.035f); for (s in intArrayOf(-1, 1)) box(2, s * 0.45f, 0f, 0.03f, 0.055f, 0.46f, 0.05f, r = 0.03f)
        box(2, 0f, 0f, 0.03f, 0.022f, 0.42f, 0.03f, r = 0.015f); box(2, 0f, 0f, 0.03f, 0.42f, 0.022f, 0.03f, r = 0.015f)
        for (s in intArrayOf(-1, 1)) form(0, s * 0.50f, 0.02f, 0.11f, 0.17f, 0.52f, 0.07f, blend = 0.02f) { x, y, z -> val w = 0.10f + 0.06f * MathK.sat((y + 0.5f) * 0.9f); (max(max(abs(x) - w, abs(y) - 0.50f), abs(z - 0.022f * sin(x * 55f)) - 0.028f)) * 0.55f }
        rod(3, -0.72f, 0.56f, 0.11f, 0.72f, 0.56f, 0.11f, 0.026f); ball(3, -0.74f, 0.56f, 0.11f, 0.05f); ball(3, 0.74f, 0.56f, 0.11f, 0.05f)
    } }
    val BUSH = Toy("h_bush") { clay(0.06f) { ball(0, 0f, 0.30f, 0f, 0.42f, blend = 0.05f); ball(0, -0.42f, 0.20f, 0.05f, 0.30f, blend = 0.05f); ball(0, 0.44f, 0.22f, 0.02f, 0.32f, blend = 0.05f)
        for ((k, p) in listOf(-0.35f to 0.38f, -0.08f to 0.52f, 0.22f to 0.36f, 0.52f to 0.34f, 0.05f to 0.24f).withIndex()) ball(if (k % 2 == 0) 1 else 2, p.first, p.second, 0.36f - 0.12f * abs(p.first), 0.075f) } }
    val TREE = Toy("h_tree") { clay(0.07f) { cyl(3, 0f, 0.55f, 0f, 0.13f, 0.60f, r = 0.05f, top = 0.10f); ball(0, 0f, 1.60f, 0f, 0.72f, 0.80f, 0.60f, blend = 0.08f); ball(0, -0.45f, 1.25f, 0.1f, 0.42f, blend = 0.08f); ball(0, 0.46f, 1.35f, 0.05f, 0.44f, blend = 0.08f)
        for ((x, y) in listOf(-0.4f to 1.5f, 0.12f to 1.85f, 0.45f to 1.45f, -0.05f to 1.35f)) ball(1, x, y, 0.58f - 0.25f * abs(x), 0.10f) } }
    /** La pièce d'or au-dessus d'un meuble à gagner. */
    val COIN = Toy("h_coin") { clay(0.014f) { disc(0, 0f, 0f, 0f, 0.13f, 0.028f, r = 0.018f); ring(1, 0f, 0f, 0.022f, 0.098f, 0.013f, flat = false); ring(1, 0f, 0f, -0.022f, 0.098f, 0.013f, flat = false); star(1, 0f, 0f, 0f, 0.062f, 0.038f) } }

    /** Une étoile dodue, face à l'enfant. */
    private fun com.goodbrainrot.app.ui.clay.Clay.star(mat: Int, x: Float, y: Float, z: Float, r: Float, half: Float, blend: Float = 0f) =
        form(mat, x, y, z, r * 1.1f, r * 1.1f, half, blend = blend) { a, b, c ->
            val t = atan2(a, b); val k = 2f * PIF / 5f; val q = abs(t - k * Math.round(t / k)); val l = sqrt(a * a + b * b); val px = l * sin(q); val py = l * cos(q)
            // bord droit de la pointe (0, r) au creux
            val cx = r * 0.52f * sin(k / 2f); val cy = r * 0.52f * cos(k / 2f); val ex = cx; val ey = cy - r; val n = sqrt(ex * ex + ey * ey); val d = (px * -ey + (py - r) * ex) / n
            val e = d + 0.12f * r; val w = abs(c) - half + 0.12f * r; min(max(e, w), 0f) + sqrt(max(e, 0f) * max(e, 0f) + max(w, 0f) * max(w, 0f)) - 0.12f * r
        }

    // ------------------------------------------------------------------------------------------ la cuisine
    val FRIDGE = Toy("h_fridge") { clay(0.032f) {
        box(0, 0f, 0.80f, 0f, 0.36f, 0.76f, 0.29f, r = 0.10f); box(2, 0f, 0.74f, 0.18f, 0.29f, 0.62f, 0.27f, r = 0.05f, cut = true)
        box(5, 0f, 0.55f, 0.02f, 0.30f, 0.016f, 0.20f, r = 0.01f); box(5, 0f, 0.92f, 0.02f, 0.30f, 0.016f, 0.20f, r = 0.01f)
        ball(6, -0.14f, 0.26f, 0.06f, 0.10f); ball(7, 0.10f, 0.24f, 0.06f, 0.085f); cyl(1, -0.17f, 0.67f, 0.06f, 0.055f, 0.10f, r = 0.02f); box(6, 0.10f, 0.63f, 0.06f, 0.10f, 0.06f, 0.09f, r = 0.03f); ball(7, -0.10f, 1.00f, 0.06f, 0.075f); ball(1, 0.12f, 1.01f, 0.06f, 0.08f)
        for (s in intArrayOf(-1, 1)) cyl(4, s * 0.24f, 0.03f, 0.10f, 0.045f, 0.04f)
    } }
    /** La porte, charnière à gauche. */
    val FRIDGE_DOOR = Toy("h_fridge_door") { clay(0.032f) {
        box(0, 0.36f, 0.80f, 0.04f, 0.36f, 0.76f, 0.065f, r = 0.055f); box(4, 0.36f, 1.12f, 0.115f, 0.34f, 0.010f, 0.02f, r = 0.005f, cut = true); rod(5, 0.63f, 0.76f, 0.15f, 0.63f, 1.02f, 0.15f, 0.024f); rod(5, 0.63f, 1.22f, 0.15f, 0.63f, 1.36f, 0.15f, 0.024f)
        ball(6, 0.20f, 0.92f, 0.11f, 0.045f, 0.045f, 0.025f); ball(7, 0.32f, 0.82f, 0.11f, 0.045f, 0.045f, 0.025f); star(1, 0.22f, 0.68f, 0.115f, 0.065f, 0.025f)
    } }
    val STOVE = Toy("h_stove") { clay(0.030f) {
        box(0, 0f, 0.38f, 0f, 0.36f, 0.36f, 0.29f, r = 0.055f); box(5, 0f, 0.735f, 0f, 0.37f, 0.03f, 0.30f, r = 0.022f); box(0, 0f, 0.86f, -0.26f, 0.36f, 0.13f, 0.035f, r = 0.03f)
        for (s in intArrayOf(-1, 1)) { cyl(4, s * 0.17f, 0.77f, 0.02f, 0.115f, 0.018f, r = 0.01f); disc(2, s * 0.25f, 0.64f, 0.30f, 0.040f, 0.03f); disc(2, s * 0.09f, 0.64f, 0.30f, 0.040f, 0.03f) }
        box(2, 0f, 0.30f, 0.29f, 0.27f, 0.20f, 0.02f, r = 0.02f); box(6, 0f, 0.28f, 0.31f, 0.21f, 0.13f, 0.012f, r = 0.01f); rod(5, -0.21f, 0.49f, 0.35f, 0.21f, 0.49f, 0.35f, 0.02f)
    } }
    val POT = Toy("h_pot") { clay(0.022f) { cyl(1, 0f, 0.10f, 0f, 0.135f, 0.10f, r = 0.03f); ball(4, 0f, 0.24f, 0f, 0.115f, 0.10f, 0.115f, cut = true); for (s in intArrayOf(-1, 1)) rod(4, s * 0.13f, 0.15f, 0f, s * 0.20f, 0.155f, 0f, 0.020f) } }
    val POT_LID = Toy("h_pot_lid") { clay(0.022f) { cyl(1, 0f, 0.012f, 0f, 0.142f, 0.016f, r = 0.012f, blend = 0.01f); ball(1, 0f, 0.0f, 0f, 0.125f, 0.06f, 0.125f, blend = 0.01f); ball(4, 0f, 0.085f, 0f, 0.032f) } }
    val CABINET = Toy("h_cabinet") { clay(0.032f) {
        box(0, 0f, 0.38f, 0f, 0.36f, 0.35f, 0.27f, r = 0.045f); box(3, 0f, 0.745f, 0.01f, 0.39f, 0.03f, 0.30f, r = 0.025f); box(1, -0.175f, 0.33f, 0.265f, 0.145f, 0.24f, 0.022f, r = 0.02f); box(1, 0.175f, 0.33f, 0.265f, 0.145f, 0.24f, 0.022f, r = 0.02f); box(1, 0f, 0.645f, 0.265f, 0.32f, 0.045f, 0.022f, r = 0.02f)
        ball(5, -0.06f, 0.38f, 0.30f, 0.026f); ball(5, 0.06f, 0.38f, 0.30f, 0.026f); ball(5, 0f, 0.645f, 0.30f, 0.026f); cyl(4, 0f, 0.03f, -0.02f, 0.05f, 0.03f)
    } }
    val TOASTER = Toy("h_toaster") { clay(0.020f) { box(0, 0f, 0.135f, 0f, 0.20f, 0.125f, 0.115f, r = 0.07f); box(4, 0f, 0.25f, 0.042f, 0.13f, 0.05f, 0.022f, r = 0.01f, cut = true); box(4, 0f, 0.25f, -0.042f, 0.13f, 0.05f, 0.022f, r = 0.01f, cut = true); ball(4, 0.215f, 0.17f, 0f, 0.028f); disc(2, 0f, 0.12f, 0.115f, 0.045f, 0.012f) } }
    val TOAST = Toy("h_toast") { clay(0.018f) { box(0, 0f, 0f, 0f, 0.10f, 0.09f, 0.018f, r = 0.018f, blend = 0.02f); ball(0, -0.055f, 0.08f, 0f, 0.055f, 0.045f, 0.018f, blend = 0.02f); ball(0, 0.055f, 0.08f, 0f, 0.055f, 0.045f, 0.018f, blend = 0.02f); box(1, 0f, 0.005f, 0f, 0.075f, 0.075f, 0.022f, r = 0.02f) } }
    val TABLE = Toy("h_table") { clay(0.032f) { cyl(3, 0f, 0.62f, 0f, 0.56f, 0.035f, r = 0.03f); cyl(0, 0f, 0.655f, 0f, 0.46f, 0.012f, r = 0.01f); cyl(3, 0f, 0.32f, 0f, 0.07f, 0.30f, r = 0.02f, blend = 0.05f); cyl(3, 0f, 0.035f, 0f, 0.28f, 0.03f, r = 0.025f, top = 0.20f, blend = 0.05f) } }
    val BOWL = Toy("h_bowl") { clay(0.020f) { cyl(0, 0f, 0.085f, 0f, 0.12f, 0.075f, r = 0.03f, top = 0.23f); ball(1, 0f, 0.19f, 0f, 0.20f, 0.13f, 0.20f, cut = true) } }
    val FRUIT = Toy("h_fruit") { clay(0.018f) { ball(0, 0f, 0f, 0f, 0.088f, 0.082f, 0.088f); ball(0, 0f, 0.105f, 0f, 0.035f, 0.04f, 0.035f, blend = 0.03f, cut = true); rod(3, 0f, 0.055f, 0f, 0.012f, 0.115f, 0f, 0.009f); ball(1, 0.038f, 0.105f, 0f, 0.036f, 0.012f, 0.020f, roll = 0.4f) } }
    val CLOCK = Toy("h_clock") { clay(0.022f) { disc(0, 0f, 0f, 0f, 0.27f, 0.055f, r = 0.04f); disc(2, 0f, 0f, 0.045f, 0.215f, 0.02f, r = 0.01f); for (k in 0 until 12) { val a = k * PIF / 6f; ball(if (k % 3 == 0) 0 else 4, 0.172f * sin(a), 0.172f * cos(a), 0.066f, if (k % 3 == 0) 0.022f else 0.012f) } } }
    val HAND = Toy("h_hand") { clay(0.014f) { rod(0, 0f, -0.02f, 0f, 0f, 0.13f, 0f, 0.016f, end = 0.010f); ball(0, 0f, 0f, 0f, 0.026f, 0.026f, 0.018f) } }
    val PENDANT = Toy("h_pendant") { clay(0.026f) { rod(4, 0f, 0f, 0f, 0f, -0.36f, 0f, 0.012f); cyl(4, 0f, -0.015f, 0f, 0.07f, 0.02f)
        ball(0, 0f, -0.60f, 0f, 0.30f, 0.26f, 0.30f); ball(1, 0f, -0.64f, 0f, 0.26f, 0.23f, 0.26f, cut = true); box(1, 0f, -0.78f, 0f, 0.4f, 0.17f, 0.4f, r = 0.01f, cut = true); ball(6, 0f, -0.60f, 0f, 0.095f) } }

    // ------------------------------------------------------------------------------------------ le salon
    val SOFA = Toy("h_sofa") { clay(0.036f) {
        box(0, 0f, 0.27f, 0f, 0.72f, 0.14f, 0.36f, r = 0.09f, blend = 0.02f); box(0, 0f, 0.55f, -0.24f, 0.72f, 0.33f, 0.14f, r = 0.12f, blend = 0.02f); for (s in intArrayOf(-1, 1)) { box(0, s * 0.70f, 0.37f, 0.02f, 0.13f, 0.24f, 0.36f, r = 0.115f, blend = 0.02f); cyl(3, s * 0.60f, 0.06f, 0.24f, 0.045f, 0.07f, top = 0.055f) }
        box(1, -0.285f, 0.46f, 0.07f, 0.275f, 0.085f, 0.27f, r = 0.075f); box(1, 0.285f, 0.46f, 0.07f, 0.275f, 0.085f, 0.27f, r = 0.075f); box(2, -0.44f, 0.68f, -0.03f, 0.16f, 0.16f, 0.07f, r = 0.068f, roll = 0.3f); star(6, -0.44f, 0.68f, 0.045f, 0.075f, 0.02f)
    } }
    val LAMP = Toy("h_lamp") { clay(0.026f) { cyl(3, 0f, 0.03f, 0f, 0.20f, 0.03f, r = 0.025f, blend = 0.03f); rod(3, 0f, 0.05f, 0f, 0f, 1.25f, 0f, 0.026f); cyl(6, 0f, 1.36f, 0f, 0.29f, 0.19f, r = 0.02f, top = 0.17f); ring(0, 0f, 1.19f, 0f, 0.285f, 0.022f); ring(0, 0f, 1.54f, 0f, 0.165f, 0.018f); ball(0, 0f, 1.60f, 0f, 0.035f) } }
    val TANK = Toy("h_tank") { clay(0.030f) {
        box(3, 0f, 0.26f, 0f, 0.38f, 0.25f, 0.24f, r = 0.04f); box(0, 0f, 0.27f, 0.235f, 0.31f, 0.18f, 0.02f, r = 0.02f); ball(5, 0f, 0.27f, 0.27f, 0.028f)
        box(0, 0f, 0.545f, 0f, 0.38f, 0.035f, 0.23f, r = 0.02f); box(0, 0f, 1.08f, 0f, 0.38f, 0.04f, 0.23f, r = 0.025f); box(6, 0f, 0.60f, 0f, 0.345f, 0.045f, 0.20f, r = 0.02f, blend = 0.02f)
        for ((x, h) in listOf(-0.24f to 0.26f, -0.17f to 0.17f, 0.25f to 0.22f)) { rod(7, x, 0.62f, -0.08f, x + 0.03f, 0.62f + h, -0.08f, 0.024f, end = 0.012f) }; ball(1, 0.13f, 0.655f, -0.02f, 0.06f, 0.045f, 0.05f); ball(4, 0.05f, 0.645f, 0.06f, 0.035f)
    } }
    val WATER = Toy("h_water") { clay(0.05f) { box(0, 0f, 0.80f, 0f, 0.36f, 0.25f, 0.21f, r = 0.02f) } }
    val FISH = Toy("h_fish") { clay(0.012f) { ball(0, 0f, 0f, 0f, 0.075f, 0.052f, 0.032f, blend = 0.015f); ball(1, -0.085f, 0.022f, 0f, 0.036f, 0.018f, 0.010f, roll = -0.6f, blend = 0.012f); ball(1, -0.085f, -0.022f, 0f, 0.036f, 0.018f, 0.010f, roll = 0.6f, blend = 0.012f); ball(1, 0f, 0.050f, 0f, 0.034f, 0.022f, 0.009f, blend = 0.012f); for (s in intArrayOf(-1, 1)) { ball(2, 0.042f, 0.012f, s * 0.024f, 0.013f); ball(4, 0.047f, 0.013f, s * 0.033f, 0.007f) } } }
    val PIANO = Toy("h_piano") { clay(0.026f) {
        box(0, 0f, 0.56f, -0.13f, 0.52f, 0.54f, 0.15f, r = 0.04f); box(0, 0f, 0.50f, 0.13f, 0.52f, 0.055f, 0.17f, r = 0.035f); box(1, 0f, 0.86f, 0.03f, 0.42f, 0.16f, 0.02f, r = 0.02f); box(0, 0f, 1.10f, -0.12f, 0.55f, 0.03f, 0.18f, r = 0.025f)
        box(2, 0f, 0.572f, 0.18f, 0.46f, 0.030f, 0.115f, r = 0.012f); for (k in 0 until 11) if (k % 7 != 2 && k % 7 != 6) box(4, -0.40f + 0.077f * k, 0.612f, 0.135f, 0.019f, 0.022f, 0.062f, r = 0.010f)
        for (s in intArrayOf(-1, 1)) box(0, s * 0.45f, 0.23f, 0.22f, 0.04f, 0.23f, 0.04f, r = 0.03f); box(2, 0f, 0.80f, 0.075f, 0.17f, 0.115f, 0.012f, r = 0.01f); for (k in 0..2) box(4, -0.01f, 0.86f - 0.05f * k, 0.088f, 0.12f, 0.006f, 0.006f, r = 0.004f)
    } }
    val SHELF = Toy("h_shelf") { clay(0.026f) { box(3, 0f, 0f, 0f, 0.42f, 0.03f, 0.15f, r = 0.022f); for (s in intArrayOf(-1, 1)) box(3, s * 0.28f, -0.075f, -0.07f, 0.025f, 0.065f, 0.07f, r = 0.02f) } }
    val PLANT_POT = Toy("h_plant_pot") { clay(0.022f) { cyl(0, 0f, 0.10f, 0f, 0.095f, 0.095f, r = 0.02f, top = 0.13f); cyl(0, 0f, 0.185f, 0f, 0.148f, 0.030f, r = 0.02f); cyl(4, 0f, 0.225f, 0f, 0.115f, 0.03f, r = 0.01f, cut = true) } }
    val PLANT = Toy("h_plant") { clay(0.022f) {
        rod(6, 0f, 0f, 0f, 0.01f, 0.34f, 0f, 0.016f); for (k in 0 until 7) { val a = k * 0.9f; val s = sin(a); ball(6, 0.15f * cos(a), 0.10f + 0.03f * (k % 3), 0.10f * s, 0.12f, 0.028f, 0.055f, yaw = -a, roll = 0.55f, blend = 0.01f) }
        for (k in 0 until 6) { val a = k * PIF / 3f; ball(1, 0.01f + 0.066f * cos(a), 0.40f + 0.066f * sin(a), 0.01f, 0.050f, 0.050f, 0.024f, blend = 0.008f) }; ball(7, 0.01f, 0.40f, 0.03f, 0.044f, 0.044f, 0.030f)
    } }
    val RUG = Toy("h_rug") { clay(0.026f) { cyl(0, 0f, 0.016f, 0f, 0.80f, 0.022f, r = 0.018f); ring(1, 0f, 0.030f, 0f, 0.66f, 0.030f); ring(2, 0f, 0.030f, 0f, 0.44f, 0.030f); ring(1, 0f, 0.030f, 0f, 0.22f, 0.030f); ball(2, 0f, 0.026f, 0f, 0.09f, 0.022f, 0.09f) } }

    // ------------------------------------------------------------------------------------------ la chambre
    val BED = Toy("h_bed") { clay(0.036f) {
        box(3, -0.86f, 0.42f, 0f, 0.055f, 0.42f, 0.44f, r = 0.05f); box(3, 0.86f, 0.28f, 0f, 0.055f, 0.28f, 0.44f, r = 0.05f); box(3, 0f, 0.20f, 0f, 0.84f, 0.07f, 0.40f, r = 0.03f); ball(3, -0.86f, 0.86f, 0.36f, 0.065f); ball(3, -0.86f, 0.86f, -0.36f, 0.065f)
        box(2, 0f, 0.34f, 0f, 0.81f, 0.10f, 0.41f, r = 0.075f); box(1, -0.60f, 0.49f, 0f, 0.17f, 0.08f, 0.29f, r = 0.075f); box(0, 0.20f, 0.375f, 0.01f, 0.62f, 0.115f, 0.45f, r = 0.085f); box(1, -0.38f, 0.40f, 0.01f, 0.09f, 0.112f, 0.455f, r = 0.085f)
    } }
    val STAND = Toy("h_stand") { clay(0.028f) { box(3, 0f, 0.27f, 0f, 0.21f, 0.20f, 0.19f, r = 0.035f); box(3, 0f, 0.485f, 0f, 0.24f, 0.022f, 0.22f, r = 0.02f); box(0, 0f, 0.30f, 0.185f, 0.16f, 0.12f, 0.018f, r = 0.016f); ball(5, 0f, 0.31f, 0.215f, 0.026f); for (s in intArrayOf(-1, 1)) cyl(3, s * 0.15f, 0.04f, 0.12f, 0.03f, 0.05f) } }
    val STAR = Toy("h_star") { clay(0.020f) { cyl(0, 0f, 0.025f, 0f, 0.10f, 0.025f, r = 0.02f, blend = 0.03f); rod(0, 0f, 0.03f, 0f, 0f, 0.10f, 0f, 0.03f); star(6, 0f, 0.28f, 0f, 0.20f, 0.065f) } }
    val CHEST = Toy("h_chest") { clay(0.028f) { box(0, 0f, 0.21f, 0f, 0.34f, 0.19f, 0.23f, r = 0.035f); box(4, 0f, 0.34f, 0f, 0.29f, 0.20f, 0.18f, r = 0.02f, cut = true); for (s in intArrayOf(-1, 1)) box(1, s * 0.22f, 0.20f, 0.02f, 0.035f, 0.185f, 0.235f, r = 0.02f); star(7, 0f, 0.22f, 0.235f, 0.085f, 0.022f) } }
    /** Le couvercle, charnière derrière. */
    val CHEST_LID = Toy("h_chest_lid") { clay(0.028f) { form(0, 0f, 0f, 0.23f, 0.36f, 0.17f, 0.25f) { x, y, z -> val a = sqrt(y * y * 2.2f + z * z) - 0.225f; val e = max(a * 0.8f, -y); val f = abs(x) - 0.33f; min(max(e, f), 0f) + sqrt(max(e, 0f) * max(e, 0f) + max(f, 0f) * max(f, 0f)) - 0.018f }
        for (s in intArrayOf(-1, 1)) form(1, s * 0.22f, 0f, 0.23f, 0.05f, 0.18f, 0.27f) { x, y, z -> max(max(sqrt(y * y * 2.2f + z * z) - 0.258f, -y) * 0.8f, abs(x) - 0.032f) } } }
    val BALL = Toy("h_ball") { clay(0.022f) { ball(0, 0f, 0f, 0f, 0.15f); ring(2, 0f, 0f, 0f, 0.142f, 0.016f, flat = false); ring(1, 0f, 0f, 0f, 0.142f, 0.016f); ball(2, 0f, 0f, 0.13f, 0.045f, 0.045f, 0.03f) } }
    val GLOBE_FOOT = Toy("h_globe_foot") { clay(0.020f) { cyl(3, 0f, 0.025f, 0f, 0.12f, 0.025f, r = 0.02f, top = 0.09f); rod(3, 0f, 0.03f, 0f, 0f, 0.09f, 0f, 0.028f); form(5, 0f, 0.30f, 0f, 0.27f, 0.27f, 0.03f) { x, y, z -> val r = sqrt(x * x + y * y) - 0.235f; max(sqrt(r * r + z * z) - 0.016f, -x * 0.92f - y * -0.39f - 0.0f) } } }
    val GLOBE = Toy("h_globe") { clay(0.020f) { ball(6, 0f, 0f, 0f, 0.195f)
        for (q in listOf(floatArrayOf(0.3f, 0.5f, 0.10f, 0.085f), floatArrayOf(0.6f, 0.1f, 0.07f, 0.06f), floatArrayOf(0.7f, -0.45f, 0.08f, 0.10f), floatArrayOf(2.6f, 0.45f, 0.11f, 0.07f), floatArrayOf(2.7f, -0.2f, 0.09f, 0.11f), floatArrayOf(4.0f, 0.6f, 0.13f, 0.08f), floatArrayOf(4.6f, 0.2f, 0.09f, 0.08f), floatArrayOf(5.0f, -0.5f, 0.08f, 0.06f)))
            ball(7, 0.168f * cos(q[1]) * cos(q[0]), 0.168f * sin(q[1]), 0.168f * cos(q[1]) * sin(q[0]), min(q[2], 0.062f), q[3] * 0.7f, min(q[2], 0.062f), blend = 0.02f)
        ball(2, 0f, 0.175f, 0f, 0.07f, 0.034f, 0.07f, blend = 0.01f); ball(2, 0f, -0.175f, 0f, 0.07f, 0.034f, 0.07f, blend = 0.01f) } }
    val DRUM = Toy("h_drum") { clay(0.024f) { cyl(0, 0f, 0.20f, 0f, 0.235f, 0.17f, r = 0.02f); cyl(2, 0f, 0.375f, 0f, 0.225f, 0.02f, r = 0.015f); ring(1, 0f, 0.365f, 0f, 0.238f, 0.028f); ring(1, 0f, 0.045f, 0f, 0.238f, 0.028f); for (k in 0 until 12) { val a = k * PIF / 6f; val b = a + PIF / 6f; val u = if (k % 2 == 0) 0.07f else 0.34f; rod(7, 0.24f * cos(a), u, 0.24f * sin(a), 0.24f * cos(b), 0.41f - u, 0.24f * sin(b), 0.011f) } } }
    val STICK = Toy("h_stick") { clay(0.018f) { rod(3, 0f, 0f, 0f, 0.34f, 0f, 0f, 0.015f); ball(1, 0.35f, 0f, 0f, 0.036f) } }
    val ROCKET = Toy("h_rocket") { clay(0.024f) {
        form(2, 0f, 0.52f, 0f, 0.20f, 0.44f, 0.20f) { x, y, z -> val t = MathK.sat((y + 0.36f) / 0.80f); val r = 0.175f * (1f - 0.92f * t * t * t) * (0.82f + 0.18f * MathK.sat(t * 5f)); max(sqrt(x * x + z * z) - r, max(-y - 0.36f, y - 0.42f)) * 0.75f }
        ball(0, 0f, 0.86f, 0f, 0.088f, 0.12f, 0.088f, blend = 0.015f); ring(5, 0f, 0.19f, 0f, 0.135f, 0.028f)
        for (k in 0..2) { val a = PIF / 2f + k * 2f * PIF / 3f; box(0, 0.19f * cos(a), 0.17f, 0.19f * sin(a), 0.10f, 0.13f, 0.028f, r = 0.027f, yaw = -a, roll = 0.35f) }
        disc(1, 0f, 0.56f, 0.165f, 0.082f, 0.025f); disc(6, 0f, 0.56f, 0.180f, 0.056f, 0.022f)
    } }

    // ------------------------------------------------------------------------------------------ la salle de bains
    val TUB = Toy("h_tub") { clay(0.032f) {
        box(0, 0f, 0.33f, 0f, 0.80f, 0.25f, 0.40f, r = 0.20f); ring(2, 0f, -9f, 0f, 0.1f, 0.01f); box(2, 0f, 0.52f, 0f, 0.70f, 0.32f, 0.31f, r = 0.17f, cut = true, blend = 0.03f)
        form(2, 0f, 0.575f, 0f, 0.84f, 0.05f, 0.45f) { x, y, z -> val qx = abs(x) - 0.75f + 0.20f; val qz = abs(z) - 0.355f + 0.20f; val d = sqrt(max(qx, 0f) * max(qx, 0f) + max(qz, 0f) * max(qz, 0f)) + min(max(qx, qz), 0f) - 0.20f; sqrt(d * d + y * y) - 0.042f }
        for (s in intArrayOf(-1, 1)) for (t in intArrayOf(-1, 1)) ball(5, s * 0.55f, 0.06f, t * 0.24f, 0.075f); rod(5, 0.74f, 0.58f, 0f, 0.74f, 0.80f, 0f, 0.032f); rod(5, 0.74f, 0.80f, 0f, 0.60f, 0.77f, 0f, 0.032f); ball(1, 0.76f, 0.70f, 0.09f, 0.042f); ball(1, 0.76f, 0.70f, -0.09f, 0.042f)
    } }
    val FOAM = Toy("h_foam") { clay(0.040f) { box(6, 0f, 0.42f, 0f, 0.68f, 0.05f, 0.29f, r = 0.04f, blend = 0.05f); val r = java.util.Random(4); for (k in 0 until 26) { val x = -0.60f + 1.12f * r.nextFloat(); val z = -0.22f + 0.44f * r.nextFloat(); ball(2, x, 0.48f + 0.05f * r.nextFloat(), z, 0.07f + 0.06f * r.nextFloat(), blend = 0.02f) } } }
    val SINK = Toy("h_sink") { clay(0.028f) {
        cyl(2, 0f, 0.29f, -0.04f, 0.12f, 0.29f, r = 0.03f, top = 0.09f, blend = 0.05f); box(2, 0f, 0.67f, 0f, 0.31f, 0.11f, 0.23f, r = 0.10f, blend = 0.05f); ball(1, 0f, 0.80f, 0.03f, 0.23f, 0.14f, 0.15f, cut = true, blend = 0.02f)
        rod(5, 0f, 0.76f, -0.17f, 0f, 0.93f, -0.17f, 0.026f); rod(5, 0f, 0.93f, -0.17f, 0f, 0.90f, -0.02f, 0.026f); for (s in intArrayOf(-1, 1)) ball(0, s * 0.10f, 0.80f, -0.17f, 0.036f); cyl(0, -0.22f, 0.85f, -0.10f, 0.045f, 0.07f, r = 0.02f); rod(7, -0.235f, 0.86f, -0.10f, -0.27f, 1.03f, -0.10f, 0.012f)
    } }
    val MIRROR = Toy("h_mirror") { clay(0.026f) { disc(6, 0f, 0f, 0f, 0.27f, 0.03f, r = 0.01f); ring(0, 0f, 0f, 0.015f, 0.275f, 0.042f, flat = false) } }
    val WASHER = Toy("h_washer") { clay(0.028f) {
        box(2, 0f, 0.42f, 0f, 0.33f, 0.40f, 0.29f, r = 0.05f); disc(4, 0f, 0.36f, 0.30f, 0.185f, 0.20f, r = 0.02f, cut = true); ring(0, 0f, 0.36f, 0.295f, 0.205f, 0.034f, flat = false)
        box(1, 0f, 0.715f, 0.285f, 0.29f, 0.055f, 0.012f, r = 0.01f); disc(0, 0.20f, 0.715f, 0.31f, 0.038f, 0.025f); box(5, -0.13f, 0.715f, 0.30f, 0.12f, 0.028f, 0.01f, r = 0.01f)
    } }
    /** Le linge, dans le tambour. */
    val LAUNDRY = Toy("h_laundry") { clay(0.022f) { ball(0, 0.07f, -0.04f, 0f, 0.085f, 0.065f, 0.07f, blend = 0.02f); ball(6, -0.075f, -0.05f, 0.01f, 0.08f, 0.06f, 0.07f, blend = 0.02f); ball(7, 0.0f, 0.07f, 0f, 0.075f, 0.055f, 0.06f, blend = 0.02f); ball(2, -0.02f, -0.10f, 0.03f, 0.05f) } }
    val PORT = Toy("h_port") { clay(0.030f) { disc(0, 0f, 0f, 0f, 0.185f, 0.02f, r = 0.015f) } }
    val TOILET = Toy("h_toilet") { clay(0.028f) {
        cyl(2, 0f, 0.15f, 0.02f, 0.14f, 0.15f, r = 0.03f, blend = 0.06f); ball(2, 0f, 0.36f, 0.09f, 0.225f, 0.15f, 0.26f, blend = 0.06f); box(2, 0f, 0.62f, -0.17f, 0.23f, 0.20f, 0.10f, r = 0.05f); box(2, 0f, 0.835f, -0.17f, 0.25f, 0.025f, 0.12f, r = 0.022f)
        box(4, 0f, 0.56f, 0.13f, 0.4f, 0.12f, 0.26f, r = 0.01f, cut = true); ball(6, 0f, 0.45f, 0.10f, 0.15f, 0.12f, 0.17f, cut = true); disc(5, 0f, 0.70f, -0.07f, 0.045f, 0.02f)
    } }
    /** Le couvercle, charnière derrière. */
    val TOILET_LID = Toy("h_toilet_lid") { clay(0.026f) { ball(0, 0f, 0f, 0.21f, 0.225f, 0.034f, 0.25f); box(0, 0f, 0f, 0.02f, 0.10f, 0.026f, 0.05f, r = 0.02f, blend = 0.03f) } }
    val BOTTLES = Toy("h_bottles") { clay(0.022f) {
        cyl(0, -0.24f, 0.13f, 0f, 0.085f, 0.13f, r = 0.04f); cyl(5, -0.24f, 0.29f, 0f, 0.03f, 0.05f, r = 0.012f); ball(1, 0.0f, 0.10f, 0.01f, 0.11f, 0.10f, 0.09f); cyl(2, 0f, 0.215f, 0.01f, 0.036f, 0.035f, r = 0.012f); box(7, 0.23f, 0.15f, 0f, 0.075f, 0.15f, 0.065f, r = 0.035f); cyl(2, 0.23f, 0.33f, 0f, 0.04f, 0.035f, r = 0.015f)
    } }
    val MAT = Toy("h_mat") { clay(0.032f) { box(0, 0f, 0.022f, 0f, 0.56f, 0.030f, 0.30f, r = 0.028f); for (k in -2..2) box(1, k * 0.21f, 0.045f, 0f, 0.045f, 0.018f, 0.27f, r = 0.017f) } }

    // ------------------------------------------------------------------------------------------ les couleurs
    class Hue(val main: Int, val light: Int)
    val HUES = listOf(Hue(0xFF6F86, 0xFFC2CC), Hue(0x4FC7A6, 0xB9F0DD), Hue(0x4FA6F2, 0xBFE0FF), Hue(0xFFB53A, 0xFFE6A3), Hue(0xA27BEA, 0xDCCBFF))
    /** Couleurs d'un meuble : la teinte choisie, puis les siennes. */
    fun paint(hue: Hue, six: Int = 0xFFE27A, sixGloss: Float = 0.6f, seven: Int = 0x6CC46A, zero: Int = hue.main, one: Int = hue.light): FloatArray =
        palette(zero to 0.75f, one to 0.65f, 0xFFFBF4 to 0.80f, 0xD69A5E to 0.55f, 0x4B4460 to 0.75f, 0xDCE1EC to 1.10f, six to sixGloss, seven to 0.70f)
    val LIT = glow(1f)
}

internal object MathK { fun sat(x: Float) = if (x < 0f) 0f else if (x > 1f) 1f else x }
