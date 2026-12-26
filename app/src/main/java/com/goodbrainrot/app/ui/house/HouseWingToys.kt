package com.goodbrainrot.app.ui.house

import com.goodbrainrot.app.ui.clay.Clay
import com.goodbrainrot.app.ui.clay.Toy
import com.goodbrainrot.app.ui.clay.clay
import com.goodbrainrot.app.ui.clay.palette
import com.goodbrainrot.app.ui.house.HouseToys.HD
import com.goodbrainrot.app.ui.house.HouseToys.HH
import com.goodbrainrot.app.ui.house.HouseToys.LANE
import com.goodbrainrot.app.ui.mascot.MascotGeo.len
import com.goodbrainrot.app.ui.mascot.MascotGeo.len2
import com.goodbrainrot.app.ui.mascot.MascotMesh
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Les ailes de la maison et leurs meubles : la salle de jeux au sous-sol, la véranda, la piscine, le garage, la cabane sur
 * le toit. Mêmes matières que [HouseToys] (0 et 1 la couleur choisie, 2 blanc, 3 bois, 4 sombre, 5 métal, 6 et 7 au choix),
 * en plus mat.
 */
internal object HouseWingToys {
    private const val PIF = PI.toFloat()

    /** Une boîte basculée de [pitch] autour de x (le haut part vers l'arrière quand il est négatif). */
    private fun Clay.slab(mat: Int, x: Float, y: Float, z: Float, a: Float, b: Float, c: Float, pitch: Float, r: Float = 0.02f, blend: Float = 0f, cut: Boolean = false) {
        val co = cos(pitch); val si = sin(pitch); val m = len2(b, c)
        form(mat, x, y, z, a, m, m, blend = blend, cut = cut) { px, py, pz -> val u = co * py + si * pz; val w = co * pz - si * py
            val qx = abs(px) - a + r; val qy = abs(u) - b + r; val qz = abs(w) - c + r; len(max(qx, 0f), max(qy, 0f), max(qz, 0f)) + min(max(qx, max(qy, qz)), 0f) - r }
    }
    /** Un quartier sur deux d'un tour complet autour de y : [n] couleurs par tour ; > 0 dehors. */
    private fun wedge(x: Float, z: Float, n: Int, odd: Boolean): Float { val s = sin(atan2(z, x) * n / 2f) * len2(x, z) * 2f / n; return if (odd) s else -s }

    /** Un anneau bien rond, si fin soit-il : debout face à l'enfant, ou couché ([flat]). */
    private fun circle(mat: Int, x: Float, y: Float, z: Float, rad: Float, r: Float, flat: Boolean = false, from: Float = 0f, to: Float = 2f * PIF): MascotMesh {
        val n = 40; return HouseCloth.cord(mat, r, *FloatArray((n + 1) * 3) { i -> val a = from + (to - from) * (i / 3) / n; when (i % 3) { 0 -> x + rad * cos(a); 1 -> if (flat) y else y + rad * sin(a); else -> if (flat) z + rad * sin(a) else z } })
    }

    // ------------------------------------------------------------------------------------------ le dehors, coupé comme un gâteau
    /** La terre, vue en coupe : une face plate, trouée là où sont le sous-sol et le bassin. */
    val EARTH = Toy("w_earth") {
        val l = HouseRooms.BASIN_L - 0.05f; val r = HouseRooms.BASIN_R + 0.05f; val b = HouseRooms.BASIN_Y - 0.09f; val e = 4.40f; val d = -HouseToys.STOREY - 0.13f
        val q = listOf(floatArrayOf(-34f, d, -e, -0.10f), floatArrayOf(e, d, l, -0.035f), floatArrayOf(r, d, 34f, -0.10f), floatArrayOf(l, d, r, b), floatArrayOf(-34f, -26f, 34f, d),
            floatArrayOf(-e, d, e, d + 0.10f))
        val v = FloatArray(q.size * 4 * 8); val ix = ShortArray(q.size * 6); var o = 0
        for ((k, p) in q.withIndex()) { for (c in 0..3) { val x = if (c == 0 || c == 3) p[0] else p[2]; val y = if (c < 2) p[1] else p[3]; v[o] = x; v[o + 1] = y; v[o + 2] = HD + 0.02f; v[o + 5] = 1f; v[o + 6] = 1f; o += 8 }
            for ((i, c) in intArrayOf(0, 1, 2, 0, 2, 3).withIndex()) ix[k * 6 + i] = (k * 4 + c).toShort() }
        MascotMesh(v, ix)
    }
    /** Le bord de la pelouse, en touffes rondes : un morceau large de 2 × 1,1. */
    val LAWN = Toy("w_lawn") { clay(0.055f) { box(0, 0f, -0.16f, 0f, 1.14f, 0.075f, HD + 0.09f, r = 0.07f)
        for (k in 0 until 9) { val x = -1.02f + 0.255f * k; ball(0, x, -0.225f - 0.045f * abs(sin(k * 2.3f)), HD + 0.02f, 0.155f, 0.12f, 0.075f, blend = 0.05f) }
        for (k in 0..2) ball(1, -0.8f + 0.75f * k, -0.10f, HD - 0.12f - 0.5f * (k % 2), 0.10f, 0.035f, 0.08f, blend = 0.03f) } }
    val HEDGE = Toy("w_hedge") { clay(0.065f) { box(0, 0f, 0.36f, 0f, 1.10f, 0.42f, 0.24f, r = 0.16f, blend = 0.05f)
        for (k in 0 until 14) { val a = k * 2.4f; ball(if (k % 5 == 4) 1 else 0, -1.0f + 0.155f * k, 0.42f + 0.32f * sin(a), 0.17f + 0.06f * cos(a), 0.17f, 0.15f, 0.12f, blend = 0.05f) } } }
    val DRIVE = Toy("w_drive") { clay(0.07f) { box(0, 0f, -0.085f, 0f, 1.6f, 0.035f, 0.50f, r = 0.03f); for (s in intArrayOf(-1, 1)) for (k in 0..4) box(1, -1.28f + 0.64f * k, -0.075f, s * 0.52f, 0.28f, 0.045f, 0.06f, r = 0.04f) } }

    // ------------------------------------------------------------------------------------------ le sous-sol
    /** Entre les deux moitiés de la salle de jeux : une poutre et un poteau contre le mur, pas de cloison. */
    val BEAM = Toy("w_beam") { clay(0.045f) { box(3, 0f, HH - 0.10f, 0f, 0.085f, 0.11f, HD + 0.04f, r = 0.03f); box(3, 0f, HH / 2f, -HD + 0.12f, 0.085f, HH / 2f, 0.085f, r = 0.03f); slab(3, 0f, HH - 0.38f, -HD + 0.38f, 0.055f, 0.33f, 0.045f, -0.78f) } }
    /** L'escalier de meunier, face à l'enfant : il monte vers la trappe de la cuisine. */
    val STAIR = Toy("w_stair") { HouseCloth.join(clay(0.034f) {
        for (k in 0..8) box(3, 0f, 0.20f + 0.255f * k, 0.98f - 0.118f * k, 0.33f, 0.026f, 0.085f, r = 0.02f)
        for (s in intArrayOf(-1, 1)) { slab(1, s * 0.355f, 1.21f, 0.50f, 0.035f, 1.34f, 0.075f, -0.432f, r = 0.03f) }
    }, *intArrayOf(-1, 1).map { s -> HouseCloth.cord(3, 0.024f, s * 0.385f, 0.12f, 1.08f, s * 0.385f, 0.56f, 1.10f, s * 0.385f, 0.66f, 1.07f, s * 0.385f, 1.40f, 0.73f, s * 0.385f, 2.08f, 0.41f, s * 0.385f, 2.12f, 0.34f) }.toTypedArray()) }
    val HATCH = Toy("w_hatch") { HouseCloth.join(clay(0.030f) { box(3, 0f, 0.006f, 0f, 0.38f, 0.020f, 0.30f, r = 0.016f); for (k in -1..1) box(4, k * 0.19f, 0.024f, 0f, 0.006f, 0.010f, 0.27f, r = 0.004f, cut = true); }, circle(5, 0.24f, 0.034f, 0.12f, 0.050f, 0.013f, flat = true)) }
    /** Le jour (ou la lampe de la cuisine) qui tombe par la trappe. */
    val HOLE = Toy("w_hole") { clay(0.045f) { box(6, 0f, HH - 0.005f, 0f, 0.36f, 0.03f, 0.30f, r = 0.02f); box(3, 0f, HH - 0.02f, 0.32f, 0.42f, 0.05f, 0.04f, r = 0.02f); for (s in intArrayOf(-1, 1)) box(3, s * 0.39f, HH - 0.02f, 0f, 0.04f, 0.05f, 0.33f, r = 0.02f) } }
    /** Une réglette au plafond. */
    val STRIP = Toy("w_strip") { clay(0.030f) { box(4, 0f, HH - 0.055f, 0f, 0.62f, 0.035f, 0.09f, r = 0.02f); box(6, 0f, HH - 0.095f, 0f, 0.57f, 0.025f, 0.06f, r = 0.024f) } }

    val CABINET = Toy("w_cabinet") { HouseCloth.join(clay(0.028f) {
        box(0, 0f, 0.43f, -0.02f, 0.32f, 0.43f, 0.29f, r = 0.05f); box(0, 0f, 1.18f, -0.17f, 0.32f, 0.42f, 0.14f, r = 0.05f); for (s in intArrayOf(-1, 1)) box(0, s * 0.315f, 1.16f, 0.00f, 0.032f, 0.44f, 0.27f, r = 0.032f)
        box(4, 0f, 1.10f, 0.02f, 0.285f, 0.30f, 0.16f, r = 0.02f); slab(7, 0f, 1.135f, 0.178f, 0.225f, 0.175f, 0.020f, -0.10f, r = 0.018f)
        box(0, 0f, 1.60f, 0.02f, 0.345f, 0.035f, 0.29f, r = 0.032f); box(6, 0f, 1.475f, 0.13f, 0.285f, 0.080f, 0.15f, r = 0.035f)
        slab(1, 0f, 0.86f, 0.26f, 0.325f, 0.035f, 0.155f, 0.14f, r = 0.032f); rod(5, -0.13f, 0.88f, 0.27f, -0.13f, 0.99f, 0.28f, 0.013f); ball(6, -0.13f, 1.005f, 0.28f, 0.040f)
        box(1, 0f, 0.42f, 0.275f, 0.23f, 0.25f, 0.012f, r = 0.012f); box(4, 0f, 0.36f, 0.290f, 0.095f, 0.105f, 0.012f, r = 0.012f); box(4, 0f, 0.025f, 0f, 0.30f, 0.03f, 0.27f, r = 0.02f)
    }, clay(0.012f) { ball(6, 0.05f, 0.888f, 0.29f, 0.034f, 0.022f, 0.034f); ball(2, 0.135f, 0.893f, 0.25f, 0.034f, 0.022f, 0.034f); ball(7, 0.215f, 0.888f, 0.29f, 0.034f, 0.022f, 0.034f) }, clay(0.012f) { for (s in intArrayOf(-1, 1)) box(5, s * 0.04f, 0.40f, 0.303f, 0.010f, 0.030f, 0.008f, r = 0.006f) }) }
    /** Le flipper : le plateau penche vers l'enfant. */
    val PINBALL = Toy("w_pinball") { HouseCloth.join(clay(0.012f) { for (k in -2..2) ball(2, k * 0.105f, 0.965f, -0.300f, 0.026f, 0.026f, 0.018f) }, clay(0.013f) { for (s in intArrayOf(-1, 1)) rod(7, s * 0.185f, 0.735f, 0.24f, s * 0.055f, 0.722f, 0.36f, 0.024f, end = 0.016f) }, clay(0.027f) {
        slab(0, 0f, 0.665f, 0.08f, 0.315f, 0.105f, 0.545f, 0.115f, r = 0.035f); slab(1, 0f, 0.775f, 0.08f, 0.268f, 0.030f, 0.495f, 0.115f, r = 0.01f, cut = true); slab(1, 0f, 0.735f, 0.08f, 0.275f, 0.022f, 0.505f, 0.115f, r = 0.01f)
        for ((x, z) in listOf(-0.12f to -0.16f, 0.10f to -0.20f, 0.0f to 0.0f)) { val y = 0.755f - z * 0.115f + 0.01f; cyl(2, x, y + 0.012f, z, 0.050f, 0.030f, r = 0.012f); cyl(6, x, y + 0.042f, z, 0.058f, 0.014f, r = 0.012f) }
        for (s in intArrayOf(-1, 1)) { rod(5, s * 0.27f, 0f, 0.50f, s * 0.27f, 0.60f, 0.50f, 0.026f); rod(5, s * 0.27f, 0f, -0.36f, s * 0.27f, 0.70f, -0.36f, 0.026f); ball(4, s * 0.27f, 0.02f, 0.50f, 0.038f, 0.022f, 0.038f); ball(4, s * 0.27f, 0.02f, -0.36f, 0.038f, 0.022f, 0.038f); disc(6, s * 0.318f, 0.655f, 0.47f, 0.028f, 0.03f, yaw = PIF / 2f) }
        box(0, 0f, 1.17f, -0.42f, 0.335f, 0.335f, 0.105f, r = 0.055f); box(7, 0f, 1.17f, -0.318f, 0.272f, 0.262f, 0.014f, r = 0.012f); star(6, 0f, 1.20f, -0.303f, 0.155f, 0.022f)
        box(5, 0f, 0.60f, 0.628f, 0.115f, 0.055f, 0.012f, r = 0.012f); rod(5, 0.245f, 0.625f, 0.60f, 0.245f, 0.625f, 0.72f, 0.014f); ball(4, 0.245f, 0.625f, 0.73f, 0.032f)
    }) }
    private fun Clay.star(mat: Int, x: Float, y: Float, z: Float, r: Float, half: Float) = form(mat, x, y, z, r * 1.1f, r * 1.1f, half) { a, b, c ->
        val t = atan2(a, b); val k = 2f * PIF / 5f; val q = abs(t - k * Math.round(t / k)); val l = len2(a, b); val px = l * sin(q); val py = l * cos(q)
        val ex = r * 0.52f * sin(k / 2f); val ey = r * 0.52f * cos(k / 2f) - r; val d = (px * -ey + (py - r) * ex) / len2(ex, ey); val e = d + 0.12f * r; val w = abs(c) - half + 0.10f * r
        min(max(e, w), 0f) + len2(max(e, 0f), max(w, 0f)) - 0.12f * r }

    /** La machine à pince : sa vitrine (voir [HouseWings]) se dessine après. */
    val CLAW = Toy("w_claw") { clay(0.030f) {
        box(0, 0f, 0.36f, 0f, 0.41f, 0.36f, 0.34f, r = 0.05f); box(2, 0f, 0.735f, 0f, 0.42f, 0.030f, 0.35f, r = 0.025f); box(0, 0f, 1.66f, 0f, 0.42f, 0.105f, 0.35f, r = 0.06f); box(6, 0f, 1.665f, 0.335f, 0.32f, 0.055f, 0.025f, r = 0.024f)
        for (s in intArrayOf(-1, 1)) for (t in intArrayOf(-1, 1)) box(5, s * 0.385f, 1.15f, t * 0.315f, 0.022f, 0.42f, 0.022f, r = 0.018f); box(1, 0f, 1.15f, -0.33f, 0.37f, 0.41f, 0.014f, r = 0.01f)
        box(4, 0.19f, 0.30f, 0.33f, 0.135f, 0.12f, 0.03f, r = 0.025f, cut = true); slab(1, -0.13f, 0.60f, 0.385f, 0.20f, 0.022f, 0.085f, 0.25f); rod(4, -0.20f, 0.62f, 0.39f, -0.20f, 0.70f, 0.40f, 0.012f); ball(6, -0.20f, 0.715f, 0.40f, 0.034f); ball(6, -0.06f, 0.640f, 0.39f, 0.030f, 0.018f, 0.030f)
        // les peluches, en tas
        val r = java.util.Random(11); val mats = intArrayOf(1, 3, 6, 2, 7, 0, 6, 7, 1, 3, 2)
        for (k in 0 until 11) { val x = -0.28f + 0.14f * (k % 5) + 0.03f * r.nextFloat(); val z = -0.17f + 0.17f * (k / 4) ; val y = 0.835f + 0.10f * ((k * 7) % 3) * 0.55f; val m = mats[k]; ball(m, x, y, z, 0.085f, 0.080f, 0.078f); for (s in intArrayOf(-1, 1)) ball(m, x + s * 0.052f, y + 0.075f, z, 0.032f, if (k % 3 == 0) 0.065f else 0.032f, 0.022f, blend = 0.015f) }
    } }
    /** Le câble de la pince, sous le toit de la machine. */
    val CABLE = Toy("w_cable") { clay(0.012f) { rod(5, 0f, 0f, 0f, 0f, 0.33f, 0f, 0.009f); box(5, 0f, 0.150f, 0f, 0.05f, 0.018f, 0.05f, r = 0.01f) } }
    val PINCE = Toy("w_pince") { clay(0.016f) { cyl(5, 0f, 0f, 0f, 0.045f, 0.030f, r = 0.02f); rod(5, 0f, 0f, 0f, 0f, 0.34f, 0f, 0.010f); for (k in 0..2) { val a = k * 2f * PIF / 3f + 0.5f; val c = cos(a); val s = sin(a); rod(5, 0.03f * c, -0.02f, 0.03f * s, 0.095f * c, -0.085f, 0.095f * s, 0.013f); rod(5, 0.095f * c, -0.085f, 0.095f * s, 0.045f * c, -0.165f, 0.045f * s, 0.012f) } } }
    val PLUSH = Toy("w_plush") { clay(0.018f) { ball(1, 0f, -0.10f, 0f, 0.070f, 0.075f, 0.062f, blend = 0.02f); ball(1, 0f, 0f, 0f, 0.078f, 0.072f, 0.070f, blend = 0.015f); for (s in intArrayOf(-1, 1)) { ball(1, s * 0.055f, 0.062f, 0f, 0.030f, blend = 0.01f); ball(1, s * 0.075f, -0.09f, 0.02f, 0.028f, 0.045f, 0.028f, blend = 0.015f); ball(4, s * 0.028f, 0.012f, 0.066f, 0.009f) }; ball(2, 0f, -0.018f, 0.062f, 0.028f, 0.021f, 0.018f); ball(4, 0f, -0.010f, 0.080f, 0.009f) } }

    private fun tube(mat: Int, r: Float) = HouseCloth.cord(mat, 0.029f, *(floatArrayOf(-r, 0.075f, 0.248f, -r, 0.50f, 0.248f) + FloatArray(33 * 3) { i -> val a = PIF * (1f - (i / 3) / 32f); when (i % 3) { 0 -> r * cos(a); 1 -> 0.92f + r * sin(a); else -> 0.248f } } + floatArrayOf(r, 0.50f, 0.248f, r, 0.075f, 0.248f)))
    val JUKEBOX = Toy("w_jukebox") { HouseCloth.join(clay(0.028f) {
        fun arch(mat: Int, r: Float, half: Float, z: Float, cut: Boolean = false) = form(mat, 0f, 0.62f, z, r, 0.62f + r, half, cut = cut) { x, y, c -> val a = if (y > 0.30f) len2(x, y - 0.30f) - r else max(abs(x) - r, -0.60f - y); val e = a + 0.035f; val w = abs(c) - half + 0.035f; min(max(e, w), 0f) + len2(max(e, 0f), max(w, 0f)) - 0.035f }
        arch(0, 0.40f, 0.25f, 0f)
        disc(4, 0f, 0.90f, 0.255f, 0.205f, 0.022f); box(4, 0f, 0.35f, 0.250f, 0.215f, 0.20f, 0.02f, r = 0.02f); for (k in 0..4) box(5, 0f, 0.21f + 0.07f * k, 0.272f, 0.19f, 0.014f, 0.010f, r = 0.010f); box(2, 0f, 0.625f, 0.262f, 0.21f, 0.034f, 0.026f, r = 0.02f)
        box(3, 0f, 0.030f, 0f, 0.42f, 0.032f, 0.27f, r = 0.025f)
    }, tube(6, 0.342f), tube(7, 0.272f), clay(0.012f) { for (k in -2..2) ball(if (k % 2 == 0) 0 else 7, k * 0.075f, 0.632f, 0.288f, 0.022f, 0.022f, 0.016f) }) }
    val RECORD = Toy("w_record") { clay(0.018f) { disc(4, 0f, 0f, 0f, 0.170f, 0.012f, r = 0.01f); for (k in 0..2) ring(5, 0f, 0f, 0.006f, 0.085f + 0.028f * k, 0.0075f, flat = false); disc(0, 0f, 0f, 0.006f, 0.060f, 0.012f, r = 0.01f); ball(2, 0.034f, 0f, 0.018f, 0.012f); ball(5, 0f, 0f, 0.018f, 0.012f) } }
    /** Une enseigne au néon : une manette, dessinée d'un trait de lumière. */
    val NEON = Toy("w_neon") {
        val edge = FloatArray(97 * 3) { i -> val a = (i / 3) * 2f * PIF / 96f; val c = cos(a); val q = sin(a); fun pow(x: Float, e: Double) = Math.pow(abs(x).toDouble(), e).toFloat() * (if (x < 0f) -1f else 1f)
            val x = 0.44f * pow(c, 0.62); val y = 0.195f * pow(q, 0.62)
            when (i % 3) { 0 -> x; 1 -> if (y < 0f) y + 0.060f * MathK.sat(1f - abs(x) / 0.24f) else y; else -> 0.055f } }
        val c = HouseCloth; c.join(clay(0.034f) { box(4, 0f, 0f, 0f, 0.56f, 0.30f, 0.022f, r = 0.02f) }, c.cord(0, 0.020f, *edge), c.cord(6, 0.018f, -0.32f, 0.02f, 0.055f, -0.16f, 0.02f, 0.055f), c.cord(6, 0.018f, -0.24f, -0.06f, 0.055f, -0.24f, 0.10f, 0.055f), circle(7, 0.17f, -0.03f, 0.055f, 0.045f, 0.014f), circle(6, 0.30f, 0.05f, 0.055f, 0.045f, 0.014f))
    }
    val FOOSBALL = Toy("w_foosball") { HouseCloth.join(circle(2, 0f, 0.596f, 0f, 0.085f, 0.0065f, flat = true), HouseCloth.cord(2, 0.0065f, 0f, 0.596f, -0.29f, 0f, 0.596f, 0.29f), clay(0.030f) {
        box(0, 0f, 0.55f, 0f, 0.57f, 0.125f, 0.36f, r = 0.04f); box(7, 0f, 0.69f, 0f, 0.50f, 0.095f, 0.295f, r = 0.015f, cut = true); 
        for (s in intArrayOf(-1, 1)) { for (t in intArrayOf(-1, 1)) box(3, s * 0.49f, 0.22f, t * 0.28f, 0.045f, 0.23f, 0.045f, r = 0.025f); box(4, s * 0.555f, 0.63f, 0f, 0.03f, 0.055f, 0.085f, r = 0.02f, cut = true); box(1, 0f, 0.685f, s * 0.328f, 0.575f, 0.018f, 0.036f, r = 0.016f); box(1, s * 0.538f, 0.685f, 0f, 0.036f, 0.018f, 0.36f, r = 0.016f) }
    }) }
    /** Une barre du baby-foot et ses trois joueurs ; elle tourne sur elle-même (son axe : z). */
    val FOOSROD = Toy("w_foosrod") { clay(0.018f) { rod(5, 0f, 0f, -0.42f, 0f, 0f, 0.44f, 0.011f); rod(4, 0f, 0f, 0.44f, 0f, 0f, 0.55f, 0.024f); for (k in -1..1) { box(0, 0f, -0.028f, k * 0.185f, 0.018f, 0.050f, 0.030f, r = 0.014f, blend = 0.008f); ball(1, 0f, 0.045f, k * 0.185f, 0.025f) } } }
    val HOCKEY = Toy("w_hockey") { HouseCloth.join(clay(0.030f) {
        box(0, 0f, 0.55f, 0f, 0.50f, 0.085f, 0.37f, r = 0.075f); box(2, 0f, 0.655f, 0f, 0.43f, 0.055f, 0.30f, r = 0.05f, cut = true); box(2, 0f, 0.590f, 0f, 0.435f, 0.012f, 0.305f, r = 0.01f)
        for (s in intArrayOf(-1, 1)) { box(4, s * 0.43f, 0.607f, 0f, 0.012f, 0.010f, 0.10f, r = 0.008f); box(4, s * 0.30f, 0.23f, 0f, 0.055f, 0.25f, 0.21f, r = 0.04f); box(1, s * 0.30f, 0.03f, 0f, 0.10f, 0.03f, 0.27f, r = 0.025f) }
        for (s in intArrayOf(-1, 1)) rod(5, s * 0.34f, 0.60f, -0.36f, s * 0.34f, 1.06f, -0.36f, 0.018f); box(4, 0f, 1.08f, -0.36f, 0.40f, 0.085f, 0.045f, r = 0.035f); 
    }, clay(0.012f) { for (s in intArrayOf(-1, 1)) for (k in 0..2) ball(if (s < 0) 6 else 7, s * (0.12f + 0.085f * k), 1.08f, -0.312f, 0.028f, 0.028f, 0.016f) },
        circle(6, 0f, 0.603f, 0f, 0.10f, 0.0065f, flat = true), HouseCloth.cord(6, 0.0065f, 0f, 0.603f, -0.295f, 0f, 0.603f, -0.10f), HouseCloth.cord(6, 0.0065f, 0f, 0.603f, 0.10f, 0f, 0.603f, 0.295f)) }
    val PUCK = Toy("w_puck") { clay(0.012f) { cyl(0, 0f, 0.012f, 0f, 0.042f, 0.011f, r = 0.008f) } }
    val MALLET = Toy("w_mallet") { clay(0.014f) { cyl(0, 0f, 0.018f, 0f, 0.062f, 0.018f, r = 0.014f); cyl(0, 0f, 0.055f, 0f, 0.022f, 0.035f, r = 0.018f, blend = 0.02f) } }
    val BEANBAG = Toy("w_beanbag") { clay(0.032f) {
        ball(0, 0f, 0.20f, 0.02f, 0.43f, 0.21f, 0.38f, blend = 0.05f); ball(0, 0f, 0.44f, -0.17f, 0.32f, 0.27f, 0.20f, blend = 0.20f); ball(0, 0f, 0.70f, -0.20f, 0.10f, 0.08f, 0.09f, blend = 0.14f)
        ball(0, 0f, 0.31f, 0.12f, 0.27f, 0.060f, 0.21f, blend = 0.07f); ring(2, 0f, 0.775f, -0.20f, 0.042f, 0.018f, flat = false)
    } }

    // ------------------------------------------------------------------------------------------ la véranda
    /** Jusqu'où monte le vitrage du fond ; pente du toit. */
    const val VTOP = 2.98f; private const val PITCH = 0.2175f
    val VBACK = Toy("w_vback") { clay(0.040f) {
        box(0, 0f, 0.20f, 0f, 2.15f, 0.21f, 0.045f, r = 0.02f); for (k in 0..3) box(1, -1.575f + 1.05f * k, 0.20f, 0.045f, 0.42f, 0.125f, 0.012f, r = 0.012f); box(0, 0f, 0.42f, 0.03f, 2.16f, 0.030f, 0.085f, r = 0.026f); box(0, 0f, VTOP, 0f, 2.16f, 0.050f, 0.055f, r = 0.03f); box(0, 0f, 1.98f, 0f, 2.15f, 0.024f, 0.030f, r = 0.016f)
        for (k in 0..4) box(0, -2.10f + 1.05f * k, 1.70f, 0f, 0.038f, 1.30f, 0.038f, r = 0.022f)
    } }
    /** Une barre en pente du toit : lisse, là où le grain de la pâte ferait des bosses. */
    private fun bar(x: Float, r: Float): MascotMesh { val y = (HH + VTOP) / 2f + 0.03f; val dy = 1.23f * sin(PITCH); val dz = 1.23f * cos(PITCH); return HouseCloth.cord(0, r, x, y + dy, -dz, x, y, 0f, x, y - dy, dz) }
    val VROOF = Toy("w_vroof") { HouseCloth.join(*Array(5) { bar(-2.10f + 1.05f * it, 0.038f) }, clay(0.040f) {
        box(0, 0f, HH + 0.03f, HD, 2.19f, 0.065f, 0.055f, r = 0.035f); box(1, 0f, HH - 0.045f, HD + 0.03f, 2.12f, 0.022f, 0.030f, r = 0.02f)
    }) }
    /** La guirlande de petites ampoules, sous la poutre du devant. */
    val BULBS = Toy("w_bulbs") { HouseCloth.join(*(0 until 9).map { k -> val x = -2.0f + 0.5f * k; clay(0.016f) { cyl(4, x, HH - 0.075f, HD + 0.03f, 0.024f, 0.020f, r = 0.008f); ball(6, x, HH - 0.122f, HD + 0.03f, 0.040f, 0.044f, 0.040f) } }.toTypedArray()) }
    /** Le côté de la véranda : des montants, et le passage vers la piscine. */
    val VSIDE = Toy("w_vside") { HouseCloth.join(bar(0f, 0.048f), clay(0.040f) {
        for (z in floatArrayOf(-HD, -0.10f, HD)) box(0, 0f, (if (z < 0f) 1.42f else 1.24f), z, 0.042f, (if (z < -1f) 1.45f else if (z < 0f) 1.32f else 1.24f), 0.042f, r = 0.025f); box(0, 0f, 0.20f, -0.66f, 0.040f, 0.21f, 0.56f, r = 0.02f); box(0, 0f, 0.42f, -0.66f, 0.050f, 0.026f, 0.56f, r = 0.02f); box(0, 0f, 1.98f, 0f, 0.036f, 0.026f, HD, r = 0.02f)
    }) }
    /** Un brin d'osier qui fait le tour du dossier, d'un bord à l'autre. */
    private fun osier(k: Int): MascotMesh {
        val y = 0.24f + 0.13f * k; val e = (y - 0.60f) / 0.50f; val w = sqrt(max(0f, 1f - e * e)); val a = 0.474f * w; val c = 0.404f * w
        val end = acos((-(0.20f - 0.40f * k / 5f) / c).coerceIn(-1f, 1f)); return HouseCloth.cord(3, 0.017f, *FloatArray(25 * 3) { i -> val t = end * (i / 3 / 12f - 1f); when (i % 3) { 0 -> a * sin(t); 1 -> y; else -> -0.04f - c * cos(t) } })
    }
    /** Le bourrelet tressé qui borde l'ouverture du fauteuil. */
    private fun rim(): MascotMesh {
        val low = floatArrayOf(0f, 0.265f, 0.256f, 0.070f, 0.273f, 0.256f, 0.126f, 0.290f, 0.255f, 0.182f, 0.320f, 0.253f, 0.223f, 0.350f, 0.250f, 0.280f, 0.410f, 0.243f, 0.322f, 0.470f, 0.232f, 0.353f, 0.530f, 0.218f, 0.382f, 0.590f, 0.190f, 0.414f, 0.645f, 0.142f, 0.434f, 0.700f, 0.100f)
        val half = low.toList().chunked(3) + (1..14).map { val a = 0.25f + (PIF / 2f - 0.25f) * it / 14f; listOf(0.448f * cos(a), 0.60f + 0.477f * sin(a), 0.080f) }
        return HouseCloth.cord(3, 0.027f, *(half + half.dropLast(1).reversed().map { listOf(-it[0], it[1], it[2]) }).flatten().toFloatArray())
    }
    val WICKER = Toy("w_wicker") { HouseCloth.join(rim(), *Array(6) { osier(it) }, clay(0.032f) {
        ball(3, 0f, 0.60f, -0.04f, 0.47f, 0.50f, 0.40f); ball(3, 0f, 0.74f, 0.13f, 0.40f, 0.50f, 0.42f, cut = true, blend = 0.03f); box(3, 0f, 1.02f, 0.30f, 0.6f, 0.40f, 0.22f, r = 0.02f, cut = true, blend = 0.05f);
        cyl(3, 0f, 0.075f, -0.02f, 0.25f, 0.075f, r = 0.02f, top = 0.21f, blend = 0.04f); ball(0, 0f, 0.41f, 0.03f, 0.35f, 0.085f, 0.30f); ball(1, -0.13f, 0.61f, -0.18f, 0.18f, 0.17f, 0.075f, roll = 0.25f)
    }) }
    val TEATABLE = Toy("w_teatable") { clay(0.026f) { cyl(3, 0f, 0.46f, 0f, 0.29f, 0.022f, r = 0.02f); cyl(3, 0f, 0.24f, 0f, 0.028f, 0.22f, r = 0.01f); for (k in 0..2) { val a = k * 2f * PIF / 3f + 0.5f; rod(3, 0f, 0.16f, 0f, 0.20f * cos(a), 0.015f, 0.20f * sin(a), 0.020f) }
        cyl(2, 0.165f, 0.515f, 0.10f, 0.040f, 0.035f, r = 0.012f, top = 0.055f); ball(6, 0.165f, 0.552f, 0.10f, 0.044f, 0.010f, 0.044f); cyl(2, 0.165f, 0.486f, 0.10f, 0.075f, 0.008f, r = 0.006f) } }
    val TEAPOT = Toy("w_teapot") { clay(0.018f) { ball(0, 0f, 0.085f, 0f, 0.115f, 0.092f, 0.105f); cyl(0, 0f, 0.012f, 0f, 0.065f, 0.014f, r = 0.01f, blend = 0.02f); rod(0, 0.085f, 0.07f, 0f, 0.185f, 0.155f, 0f, 0.026f, end = 0.016f, blend = 0.02f); ring(1, -0.125f, 0.09f, 0f, 0.050f, 0.015f, flat = false, blend = 0.01f); for (k in 0..3) { val a = 0.5f + k * 0.75f; ball(1, 0.10f * cos(a), 0.085f, 0.095f * sin(a), 0.020f) } } }
    val TEALID = Toy("w_tealid") { clay(0.014f) { cyl(1, 0f, 0f, 0f, 0.066f, 0.012f, r = 0.01f); ball(1, 0f, 0.010f, 0f, 0.052f, 0.022f, 0.052f); ball(0, 0f, 0.042f, 0f, 0.018f) } }
    val HAMMOCK = Toy("w_hammock") { clay(0.032f) { for (s in intArrayOf(-1, 1)) { rod(3, s * 0.10f, 0.055f, 0f, s * 0.62f, 0.075f, 0f, 0.036f); rod(3, s * 0.48f, 0.075f, 0f, s * 0.79f, 1.00f, 0f, 0.036f, end = 0.030f); ball(3, s * 0.79f, 1.00f, 0f, 0.046f); rod(3, s * 0.55f, 0.035f, -0.30f, s * 0.55f, 0.035f, 0.30f, 0.034f) }; rod(3, -0.12f, 0.055f, 0f, 0.12f, 0.055f, 0f, 0.036f) } }
    /** La toile, accrochée en (0, 0) entre les deux bouts : elle se balance autour de cet axe. */
    val CLOTH = Toy("w_cloth") {
        val c = HouseCloth; fun sag(x: Float) = -0.55f + 0.785f * x * x
        val cloth = (0..4).map { b -> c.sheet(if (b % 2 == 0) 0 else 1, 28, 5, 0.030f) { u, t, o -> val x = 1.24f * (u - 0.5f); val w = 0.30f * (1f - 0.62f * (x / 0.62f) * (x / 0.62f)); val q = (b + t) / 2.5f - 1f; o[0] = x; o[1] = sag(x) + 0.13f * q * q * (1f - 0.5f * x * x); o[2] = q * w } }
        val ropes = intArrayOf(-1, 1).flatMap { s -> (-2..2).map { b -> c.cord(2, 0.0075f, s * 0.61f, sag(0.61f) + 0.02f, b * 0.052f, s * 0.70f, -0.10f, b * 0.022f, s * 0.775f, -0.005f, 0f) } }
        c.join(*cloth.toTypedArray(), *ropes.toTypedArray(), clay(0.026f) { ball(2, -0.40f, sag(0.40f) + 0.075f, 0f, 0.13f, 0.055f, 0.15f, roll = -0.55f) })
    }
    val PALM = Toy("w_palm") {
        val leaves = (0 until 11).map { k -> val a = k * 2.399f; val c = cos(a); val s = sin(a); val up = 0.30f - 0.020f * k; val far = 0.40f + 0.05f * (k % 3)
            HouseCloth.sheet(6, 30, 4, 0.016f) { u, t, o -> val q = 2f * t - 1f; val e = u * far; val saw = 0.72f + 0.28f * abs(cos(u * 7f * PIF)); val w = 0.085f * sin(PIF * (0.06f + 0.94f * u).toDouble().let { Math.pow(it, 0.75) }.toFloat()) * (1f - (1f - saw) * abs(q)); val y = 0.80f + up * sin(min(1f, u * 1.05f) * 2.35f) * 1.15f - 0.10f * u * u - 0.35f * w * abs(q)
                o[0] = 0.02f + (0.02f + e) * c - s * w * q; o[1] = y; o[2] = ((0.02f + e) * s + c * w * q) * 0.85f } }
        HouseCloth.join(*leaves.toTypedArray(), clay(0.030f) { cyl(0, 0f, 0.17f, 0f, 0.15f, 0.17f, r = 0.03f, top = 0.21f); cyl(1, 0f, 0.325f, 0f, 0.225f, 0.032f, r = 0.025f); cyl(4, 0f, 0.36f, 0f, 0.185f, 0.035f, r = 0.01f, cut = true)
            rod(3, 0f, 0.32f, 0f, 0.02f, 0.82f, 0f, 0.045f, end = 0.032f); for (k in 0..4) ring(3, 0.003f * k, 0.42f + 0.085f * k, 0f, 0.030f, 0.018f) })
    }
    /** Accrochée en y = 0. */
    val HANGPOT = Toy("w_hangpot") { HouseCloth.join(clay(0.026f) { ball(5, 0f, -0.01f, 0f, 0.025f)
        cyl(0, 0f, -0.52f, 0f, 0.105f, 0.085f, r = 0.03f, top = 0.155f); val r = java.util.Random(5)
        for (k in 0 until 6) { val a = k * 1.05f; val c = cos(a); val s = sin(a); val n = 3 + k % 3; for (q in 0 until n) ball(6, (0.13f + 0.035f * min(q, 2)) * c, -0.42f - 0.085f * q, (0.13f + 0.035f * min(q, 2)) * s, 0.050f, 0.034f, 0.045f, yaw = -a, roll = 0.5f - 0.3f * q, blend = 0.012f) }
        for (k in 0 until 7) ball(6, 0.10f * cos(k * 0.9f), -0.40f + 0.05f * r.nextFloat(), 0.10f * sin(k * 0.9f), 0.062f, 0.050f, 0.055f, blend = 0.015f); for (k in 0..4) { val a = k * 1.35f + 0.3f; ball(7, 0.125f * cos(a), -0.365f + 0.02f * (k % 2), 0.125f * sin(a), 0.030f) } }, *(0..2).map { k -> val a = k * 2f * PIF / 3f + 0.4f; HouseCloth.cord(2, 0.008f, 0f, -0.02f, 0f, 0.15f * cos(a), -0.45f, 0.15f * sin(a)) }.toTypedArray()) }
    val CHIME = Toy("w_chime") { HouseCloth.join(HouseCloth.cord(2, 0.005f, 0f, 0f, 0f, 0f, -0.18f, 0f), HouseCloth.cord(2, 0.005f, 0f, -0.19f, 0f, 0f, -0.68f, 0f), *(0..4).map { k -> val a = k * 2f * PIF / 5f + PIF / 2f; HouseCloth.cord(2, 0.004f, 0.088f * cos(a), -0.19f, 0.088f * sin(a), 0.088f * cos(a), -0.26f, 0.088f * sin(a)) }.toTypedArray(), clay(0.018f) { cyl(3, 0f, -0.185f, 0f, 0.115f, 0.017f, r = 0.014f); for (k in 0..4) { val a = k * 2f * PIF / 5f + PIF / 2f; val x = 0.088f * cos(a); val z = 0.088f * sin(a); rod(5, x, -0.25f, z, x, -0.42f - 0.045f * k, z, 0.0155f) }; ball(3, 0f, -0.36f, 0f, 0.034f, 0.014f, 0.034f); star(0, 0f, -0.72f, 0f, 0.060f, 0.016f) }) }

    // ------------------------------------------------------------------------------------------ la piscine
    private const val BC = (HouseRooms.BASIN_L + HouseRooms.BASIN_R) / 2f; private const val BW = (HouseRooms.BASIN_R - HouseRooms.BASIN_L) / 2f; private const val BY = HouseRooms.BASIN_Y
    /** La terrasse en bois, au bord du bassin. */
    val DECK = Toy("w_deck") { clay(0.055f) { box(0, 0f, -0.075f, 0f, HouseRooms.DECK_W, 0.075f, HD + 0.07f, r = 0.035f); box(1, 0f, -0.20f, HD - 0.02f, HouseRooms.DECK_W, 0.055f, 0.06f, r = 0.03f) } }
    val BASINBACK = Toy("w_basinback") { clay(0.060f) { box(0, 0f, 0f, 0f, BW + 0.10f, -BY / 2f + 0.02f, 0.06f, r = 0.02f) } }
    val BASINFLOOR = Toy("w_basinfloor") { clay(0.060f) { box(0, 0f, 0f, 0f, BW + 0.12f, 0.07f, HD + 0.03f, r = 0.03f) } }
    val BASINSIDE = Toy("w_basinside") { clay(0.060f) { box(0, 0f, 0f, 0f, 0.065f, -BY / 2f + 0.02f, HD + 0.03f, r = 0.03f) } }
    /** La margelle : trois côtés (devant, le bassin est coupé). */
    val RIM = Toy("w_rim") { clay(0.050f) { box(0, 0f, -0.015f, -HD + 0.04f, BW + 0.20f, 0.055f, 0.13f, r = 0.05f); box(0, BW + 0.10f, -0.015f, 0f, 0.13f, 0.055f, HD + 0.05f, r = 0.05f); box(0, -BW - 0.06f, -0.015f, 0f, 0.10f, 0.055f, HD + 0.05f, r = 0.05f)
        for (z in floatArrayOf(-0.62f, -0.22f)) { rod(1, BW + 0.12f, 0.02f, z, BW + 0.10f, 0.30f, z, 0.022f); rod(1, BW + 0.10f, 0.30f, z, BW - 0.10f, 0.30f, z, 0.022f); rod(1, BW - 0.10f, 0.30f, z, BW - 0.10f, -0.95f, z, 0.022f) }; for (k in 0..3) rod(1, BW - 0.10f, -0.20f - 0.22f * k, -0.62f, BW - 0.10f, -0.20f - 0.22f * k, -0.22f, 0.020f) } }
    val SUNBED = Toy("w_sunbed") { clay(0.032f) { box(3, 0.02f, 0.225f, 0f, 0.60f, 0.030f, 0.27f, r = 0.024f); for (s in intArrayOf(-1, 1)) for (t in intArrayOf(-1, 1)) box(3, s * 0.46f, 0.11f, t * 0.21f, 0.030f, 0.11f, 0.030f, r = 0.02f)
        box(0, 0.19f, 0.292f, 0f, 0.42f, 0.048f, 0.25f, r = 0.045f); box(3, -0.40f, 0.44f, 0f, 0.275f, 0.024f, 0.26f, r = 0.02f, roll = -0.72f); box(0, -0.375f, 0.475f, 0f, 0.285f, 0.048f, 0.25f, r = 0.045f, roll = -0.72f, blend = 0.03f); box(1, -0.475f, 0.625f, 0f, 0.105f, 0.045f, 0.18f, r = 0.043f, roll = -0.72f) } }
    val PARASOL = Toy("w_parasol") { clay(0.034f) { rod(3, 0f, 0.02f, 0f, 0f, 1.98f, 0f, 0.030f); cyl(4, 0f, 0.055f, 0f, 0.20f, 0.055f, r = 0.04f, top = 0.13f); ball(0, 0f, 2.02f, 0f, 0.045f) } }
    val CANOPY = Toy("w_canopy") {
        fun top(r: Float, f: Float) = 1.965f - 0.30f * r - 0.16f * r * r - 0.045f * r * sin(PIF * f)
        val cloth = (0..7).map { k -> HouseCloth.sheet(if (k % 2 == 0) 0 else 2, 8, 14, 0.022f) { f, t, o -> val a = (k + f) * PIF / 4f; val r = min(1f, t * 14f / 12f) * 0.77f; val drop = max(0f, t * 14f - 12f) / 2f; o[0] = r * cos(a); o[2] = r * sin(a); o[1] = top(r, f) - drop * (0.045f + 0.040f * sin(PIF * f)) } }
        val ribs = (0..7).map { k -> val a = k * PIF / 4f; HouseCloth.cord(3, 0.011f, 0f, 1.94f, 0f, 0.38f * cos(a), top(0.38f, 0f) - 0.022f, 0.38f * sin(a), 0.75f * cos(a), top(0.75f, 0f) - 0.022f, 0.75f * sin(a)) }
        HouseCloth.join(*cloth.toTypedArray(), *ribs.toTypedArray())
    }
    /** Le toboggan : l'échelle à gauche, la glissière vers l'eau, à droite. */
    fun slideY(x: Float): Float { val t = MathK.sat((x + 0.40f) / 0.95f); val e = t * t * (3f - 2f * t); return 1.04f - 0.93f * (0.35f * t + 0.65f * e) }
    val SLIDE = Toy("w_slide") { HouseCloth.join(HouseCloth.sheet(0, 40, 18, 0.046f) { u, t, o -> val x = -0.40f + 0.955f * u; val z = 0.40f * (t - 0.5f); val e = MathK.sat((abs(z) - 0.095f) / 0.085f); o[0] = x; o[1] = slideY(x) + 0.115f * e * e * (3f - 2f * e); o[2] = if (abs(z) < 0.095f) z else (if (z > 0f) 1f else -1f) * (0.095f + 0.085f * MathK.sat((abs(z) - 0.095f) / 0.07f)) }, clay(0.030f) {
        box(1, -0.50f, 1.035f, 0f, 0.115f, 0.030f, 0.20f, r = 0.025f); for (t in intArrayOf(-1, 1)) { rod(5, -0.60f, 0f, t * 0.17f, -0.60f, 1.30f, t * 0.17f, 0.022f); rod(5, -0.60f, 1.30f, t * 0.17f, -0.38f, 1.28f, t * 0.17f, 0.022f); rod(5, -0.38f, 1.28f, t * 0.17f, -0.36f, 1.05f, t * 0.17f, 0.022f); rod(5, -0.40f, 0f, t * 0.15f, -0.40f, 1.02f, t * 0.15f, 0.022f) }
        for (k in 0..3) rod(5, -0.60f, 0.20f + 0.22f * k, -0.17f, -0.60f, 0.20f + 0.22f * k, 0.17f, 0.018f)
    }) }
    val RING = Toy("w_ring") { clay(0.030f) { for (o in 0..1) form(if (o == 0) 0 else 2, 0f, 0f, 0f, 0.47f, 0.13f, 0.47f) { x, y, z -> max(len2(len2(x, z) - 0.335f, y) - 0.118f, wedge(x, z, 8, o == 1)) } } }
    val BALLOON = Toy("w_balloon") { clay(0.024f) { for (o in 0..1) form(if (o == 0) 0 else 2, 0f, 0f, 0f, 0.20f, 0.20f, 0.20f) { x, y, z -> max(len(x, y, z) - 0.185f, wedge(x, z, 6, o == 1)) }; ball(1, 0f, 0.176f, 0f, 0.055f, 0.016f, 0.055f); ball(1, 0f, -0.176f, 0f, 0.055f, 0.016f, 0.055f) } }

    // ------------------------------------------------------------------------------------------ le garage
    val GROOF = Toy("w_groof") { clay(0.060f) { for (k in 0..4) slab(0, 0f, 0.115f + 0.115f * k, HD - 0.08f - 0.47f * k, 2.19f, 0.052f, 0.30f, 0.13f, r = 0.045f); box(1, 0f, 0.045f, HD + 0.02f, 2.17f, 0.075f, 0.055f, r = 0.04f) } }
    /** Le mur du dehors et l'ouverture du rideau. */
    val DOORWALL = Toy("w_doorwall") { clay(0.050f) { box(0, 0f, HH / 2f, 0f, 0.075f, HH / 2f + 0.08f, HD + 0.06f, r = 0.05f); box(1, 0f, 0.62f, 0.02f, 0.3f, 0.86f, 0.93f, r = 0.03f, cut = true); for (z in floatArrayOf(-0.95f, 0.99f)) box(1, 0f, 0.75f, z, 0.095f, 0.75f, 0.045f, r = 0.03f); box(1, 0f, 1.535f, 0.02f, 0.10f, 0.05f, 1.03f, r = 0.03f) } }
    /** Le tambour où s'enroule le rideau ; une lame du rideau. */
    val DRUMBOX = Toy("w_drumbox") { clay(0.034f) { box(1, 0f, 0f, 0f, 0.115f, 0.115f, 0.98f, r = 0.06f); for (z in floatArrayOf(-0.93f, 0.93f)) box(5, 0f, 0f, z, 0.130f, 0.130f, 0.04f, r = 0.035f) } }
    val SLAT = Toy("w_slat") { clay(0.034f) { box(0, 0f, 0f, 0f, 0.034f, 0.068f, 0.92f, r = 0.03f) } }
    val LAMPION = Toy("w_lampion") { clay(0.030f) { rod(4, 0f, 0f, 0f, 0f, -0.18f, 0f, 0.012f); cyl(4, 0f, -0.23f, 0f, 0.20f, 0.055f, r = 0.02f, top = 0.07f); ball(6, 0f, -0.275f, 0f, 0.115f, 0.060f, 0.115f) } }

    private fun Clay.wells(front: Float, rear: Float, r: Float) { for (x in floatArrayOf(-front, rear)) for (s in intArrayOf(-1, 1)) disc(4, x, r, s * 0.29f, r + 0.045f, 0.115f, r = 0.02f, cut = true) }
    /** Les voitures regardent vers la gauche ; 6 : les phares, 7 : les vitres. Des lampes en barres, rien qui dessine un visage. */
    val CITY = Toy("w_city") { clay(0.021f) {
        box(0, 0f, 0.285f, 0f, 0.655f, 0.145f, 0.300f, r = 0.125f, blend = 0.03f); box(0, 0.07f, 0.475f, 0f, 0.415f, 0.165f, 0.262f, r = 0.145f, blend = 0.05f)
        box(7, -0.085f, 0.505f, 0f, 0.160f, 0.082f, 0.275f, r = 0.040f); box(7, 0.265f, 0.505f, 0f, 0.135f, 0.082f, 0.275f, r = 0.040f); box(7, 0.07f, 0.500f, 0f, 0.428f, 0.075f, 0.195f, r = 0.045f); box(1, 0.07f, 0.640f, 0f, 0.300f, 0.016f, 0.195f, r = 0.015f)
        box(1, 0f, 0.245f, 0f, 0.560f, 0.020f, 0.307f, r = 0.012f); for (s in intArrayOf(-1, 1)) { box(2, s * 0.645f, 0.205f, 0f, 0.035f, 0.035f, 0.265f, r = 0.032f); box(5, 0.115f, 0.375f, s * 0.300f, 0.045f, 0.010f, 0.010f, r = 0.008f) }
        for (s in intArrayOf(-1, 1)) { box(6, -0.630f, 0.310f, s * 0.215f, 0.030f, 0.022f, 0.060f, r = 0.018f); box(3, 0.638f, 0.310f, s * 0.215f, 0.020f, 0.042f, 0.034f, r = 0.018f) }; wells(0.395f, 0.395f, 0.150f); box(4, 0f, 0.150f, 0f, 0.56f, 0.03f, 0.18f, r = 0.02f)
    } }
    val OFFROAD = Toy("w_offroad") { clay(0.021f) {
        box(0, 0f, 0.385f, 0f, 0.640f, 0.140f, 0.295f, r = 0.060f); box(0, 0.145f, 0.605f, 0f, 0.445f, 0.150f, 0.265f, r = 0.065f, blend = 0.02f); box(7, -0.075f, 0.615f, 0f, 0.145f, 0.085f, 0.278f, r = 0.025f); box(7, 0.265f, 0.615f, 0f, 0.150f, 0.085f, 0.278f, r = 0.025f); box(7, 0.145f, 0.615f, 0f, 0.455f, 0.080f, 0.205f, r = 0.025f)
        box(1, 0.145f, 0.762f, 0f, 0.455f, 0.022f, 0.275f, r = 0.02f); for (s in intArrayOf(-1, 1)) { rod(4, -0.20f, 0.825f, s * 0.215f, 0.49f, 0.825f, s * 0.215f, 0.014f); for (k in 0..2) rod(4, -0.18f + 0.33f * k, 0.77f, s * 0.215f, -0.18f + 0.33f * k, 0.825f, s * 0.215f, 0.012f) }; for (k in 0..3) rod(4, -0.10f + 0.17f * k, 0.825f, -0.215f, -0.10f + 0.17f * k, 0.825f, 0.215f, 0.011f)
        box(3, 0.17f, 0.875f, 0f, 0.20f, 0.040f, 0.16f, r = 0.03f); for (s in intArrayOf(-1, 1)) box(4, s * 0.655f, 0.295f, 0f, 0.045f, 0.045f, 0.290f, r = 0.03f); box(4, 0f, 0.255f, 0f, 0.36f, 0.022f, 0.325f, r = 0.02f)
        for (s in intArrayOf(-1, 1)) { box(6, -0.632f, 0.430f, s * 0.215f, 0.026f, 0.030f, 0.055f, r = 0.015f); box(3, 0.632f, 0.430f, s * 0.225f, 0.020f, 0.055f, 0.026f, r = 0.015f) }; disc(4, 0.675f, 0.50f, 0f, 0.165f, 0.055f, r = 0.04f, yaw = PIF / 2f); disc(1, 0.715f, 0.50f, 0f, 0.080f, 0.040f, r = 0.02f, yaw = PIF / 2f); wells(0.385f, 0.385f, 0.200f)
    } }
    val RACER = Toy("w_racer") { clay(0.021f) {
        form(0, 0f, 0.225f, 0f, 0.70f, 0.13f, 0.29f) { x, y, z -> val t = MathK.sat((x + 0.70f) / 1.4f); val top = -0.045f + 0.150f * MathK.sat(t * 2.0f); val w = 0.215f + 0.070f * MathK.sat(t * 2.4f); val qx = abs(x) - 0.70f + 0.06f; val qy = max(y - top, -y - 0.115f) + 0.06f; val qz = abs(z) - w + 0.06f; (len(max(qx, 0f), max(qy, 0f), max(qz, 0f)) + min(max(qx, max(qy, qz)), 0f) - 0.06f) * 0.92f }
        ball(0, 0.16f, 0.325f, 0f, 0.36f, 0.115f, 0.195f, blend = 0.07f); ball(7, 0.05f, 0.365f, 0f, 0.215f, 0.110f, 0.175f); ball(4, 0.13f, 0.405f, 0f, 0.130f, 0.09f, 0.120f, cut = true); box(1, -0.36f, 0.268f, 0f, 0.30f, 0.050f, 0.050f, r = 0.02f); box(1, 0.40f, 0.370f, 0f, 0.20f, 0.060f, 0.050f, r = 0.03f)
        for (s in intArrayOf(-1, 1)) { box(4, 0.565f, 0.415f, s * 0.185f, 0.030f, 0.080f, 0.014f, r = 0.012f); box(6, -0.615f, 0.215f, s * 0.165f, 0.060f, 0.012f, 0.040f, r = 0.010f); box(3, 0.692f, 0.270f, s * 0.175f, 0.016f, 0.016f, 0.060f, r = 0.012f); rod(5, 0.62f, 0.165f, s * 0.085f, 0.74f, 0.165f, s * 0.085f, 0.028f); box(4, 0.20f, 0.265f, s * 0.283f, 0.10f, 0.036f, 0.014f, r = 0.012f) }
        box(1, 0.585f, 0.500f, 0f, 0.095f, 0.018f, 0.285f, r = 0.016f); box(4, -0.655f, 0.130f, 0f, 0.085f, 0.014f, 0.270f, r = 0.012f); wells(0.415f, 0.400f, 0.155f)
    } }
    /** Roue de rayon 1, face à l'enfant des deux côtés. */
    val WHEEL = Toy("w_wheel") { HouseCloth.join(clay(0.095f) { disc(4, 0f, 0f, 0f, 1f, 0.36f, r = 0.22f); disc(4, 0f, 0f, 0f, 0.60f, 0.5f, r = 0.02f, cut = true) },
        clay(0.055f) { disc(5, 0f, 0f, 0f, 0.635f, 0.30f, r = 0.08f); ball(5, 0f, 0f, 0f, 0.24f, 0.24f, 0.37f, blend = 0.05f); for (k in 0..4) { val a = PIF / 2f + k * 2f * PIF / 5f; disc(4, 0.39f * cos(a), 0.39f * sin(a), 0f, 0.115f, 0.6f, r = 0.02f, blend = 0.03f, cut = true) } }) }
    val PODIUM = Toy("w_podium") { HouseCloth.join(circle(6, 0f, 0.070f, 0f, 0.728f, 0.018f, flat = true), clay(0.034f) { cyl(4, 0f, 0.045f, 0f, 0.74f, 0.045f, r = 0.035f); cyl(0, 0f, 0.098f, 0f, 0.655f, 0.018f, r = 0.014f); cyl(1, 0f, 0.106f, 0f, 0.54f, 0.018f, r = 0.012f) }) }
    val PEGBOARD = Toy("w_pegboard") { clay(0.026f) {
        box(1, 0f, 0f, 0f, 0.62f, 0.36f, 0.022f, r = 0.02f); box(3, 0f, 0.36f, 0.01f, 0.65f, 0.030f, 0.036f, r = 0.02f); box(3, 0f, -0.36f, 0.03f, 0.65f, 0.030f, 0.060f, r = 0.02f)
        // la clé, le marteau, la scie, deux tournevis
        ring(5, -0.47f, 0.17f, 0.045f, 0.058f, 0.020f, flat = false); rod(5, -0.47f, 0.10f, 0.045f, -0.47f, -0.15f, 0.045f, 0.022f); ring(5, -0.47f, -0.19f, 0.045f, 0.038f, 0.016f, flat = false)
        rod(3, -0.25f, -0.20f, 0.045f, -0.25f, 0.14f, 0.045f, 0.022f); box(4, -0.25f, 0.18f, 0.05f, 0.105f, 0.036f, 0.036f, r = 0.02f)
        form(5, 0.05f, 0.02f, 0.040f, 0.19f, 0.12f, 0.012f) { x, y, z -> max(max(abs(x) - 0.18f, max(y - 0.07f, -y - 0.05f - 0.10f * (x + 0.18f) + 0.012f * abs(((x * 26f) % 1f + 1f) % 1f - 0.5f))), abs(z) - 0.010f) * 0.8f }; box(0, 0.235f, 0.015f, 0.045f, 0.055f, 0.085f, 0.024f, r = 0.022f); ball(4, 0.235f, 0.015f, 0.045f, 0.020f, 0.045f, 0.05f, cut = true)
        for (k in 0..1) { val x = 0.42f + 0.11f * k; rod(5, x, -0.16f, 0.045f, x, 0.02f, 0.045f, 0.013f); rod(if (k == 0) 0 else 6, x, 0.04f, 0.045f, x, 0.17f, 0.045f, 0.030f) }
        cyl(0, -0.36f, -0.275f, 0.055f, 0.045f, 0.055f, r = 0.012f); box(6, 0.12f, -0.290f, 0.055f, 0.16f, 0.040f, 0.040f, r = 0.02f)
    } }
    val TYRE = Toy("w_tyre") { clay(0.022f) { disc(4, 0f, 0f, 0f, 0.205f, 0.075f, r = 0.055f); disc(4, 0f, 0f, 0f, 0.105f, 0.12f, r = 0.01f, cut = true); for (k in 0 until 16) { val a = k * PIF / 8f; box(4, 0.203f * cos(a), 0.203f * sin(a), 0f, 0.012f, 0.018f, 0.060f, r = 0.008f, roll = a) }; ring(1, 0f, 0f, 0.066f, 0.140f, 0.010f, flat = false) } }
    val RACK = Toy("w_rack") { clay(0.026f) { box(3, 0f, 0f, 0f, 0.62f, 0.028f, 0.17f, r = 0.022f); for (s in intArrayOf(-1, 1)) { box(3, s * 0.48f, -0.085f, -0.08f, 0.024f, 0.075f, 0.075f, r = 0.02f) }; box(0, 0.50f, 0.145f, 0.01f, 0.080f, 0.110f, 0.065f, r = 0.03f); box(4, 0.50f, 0.275f, 0.01f, 0.045f, 0.016f, 0.018f, r = 0.014f); cyl(5, 0.555f, 0.275f, 0.01f, 0.020f, 0.024f, r = 0.01f) } }

    // ------------------------------------------------------------------------------------------ la cabane sur le toit
    const val CW = 1.66f; const val CH = 1.62f; const val CD = 0.86f
    val PERCH = Toy("w_perch") { clay(0.045f) {
        box(0, 0f, -0.075f, 0f, HouseRooms.PERCH_W, 0.070f, CD + 0.16f, r = 0.035f); for (s in intArrayOf(-1, 1)) for (z in floatArrayOf(-0.66f, 0.80f)) { rod(3, s * 1.35f, -0.12f, z, s * 1.62f, -1.02f, z, 0.060f); rod(3, s * 1.95f, -0.12f, z, s * 1.62f, -0.70f, z, 0.040f) }
        for (s in intArrayOf(-1, 1)) { rod(3, s * 2.20f, -0.05f, 0.90f, s * 2.20f, 0.42f, 0.90f, 0.034f); rod(3, s * 2.20f, -0.05f, -0.80f, s * 2.20f, 0.42f, -0.80f, 0.034f); rod(3, s * 2.20f, 0.42f, -0.84f, s * 2.20f, 0.42f, 0.94f, 0.030f); rod(3, s * 2.20f, 0.42f, 0.90f, s * 1.86f, 0.42f, 0.90f, 0.030f); rod(3, s * 1.86f, -0.05f, 0.90f, s * 1.86f, 0.42f, 0.90f, 0.030f) }
    } }
    val DENBACK = Toy("w_denback") { HouseCloth.join(clay(0.042f) { box(0, 0f, CH / 2f, 0f, CW, CH / 2f, 0.040f, r = 0.02f); form(0, 0f, CH + 0.32f, 0f, CW, 0.36f, 0.04f) { x, y, z -> max(max((abs(x) * 0.66f + (y + 0.32f) * CW - 0.66f * CW) / len2(0.66f, CW), -y - 0.36f), abs(z) - 0.038f) }; disc(1, 0.72f, 1.02f, 0f, 0.27f, 0.2f, cut = true) }, circle(3, 0.72f, 1.02f, 0.025f, 0.283f, 0.044f), HouseCloth.cord(3, 0.016f, 0.72f, 0.75f, 0.02f, 0.72f, 1.29f, 0.02f), HouseCloth.cord(3, 0.016f, 0.45f, 1.02f, 0.02f, 0.99f, 1.02f, 0.02f)) }
    val DENSIDE = Toy("w_denside") { clay(0.042f) { box(0, 0f, CH / 2f, -0.10f, 0.042f, CH / 2f, CD - 0.06f, r = 0.025f); rod(3, 0f, 0f, CD - 0.06f, 0f, CH + 0.02f, CD - 0.06f, 0.062f) } }
    val DENROOF = Toy("w_denroof") { clay(0.046f) { val roll = atan2(0.66f, CW); for (s in intArrayOf(-1, 1)) for (k in 0..3) { val t = (k + 0.5f) / 4f; box(if (k % 2 == 0) 0 else 1, s * (CW + 0.30f) * (1f - t), CH - 0.10f + 0.80f * t + 0.045f, 0.03f, 0.285f, 0.050f, CD + 0.14f, r = 0.035f, roll = -s * (roll - 0.05f)) }; box(0, 0f, CH + 0.76f, 0.03f, 0.10f, 0.075f, CD + 0.16f, r = 0.06f); rod(3, -CW, CH - 0.03f, CD - 0.06f, CW, CH - 0.03f, CD - 0.06f, 0.050f) } }
    /** L'échelle, dressée contre le pignon. */
    val LADDER = Toy("w_ladder") { clay(0.034f) { for (s in intArrayOf(-1, 1)) rod(3, s * 0.20f, 0f, 0.07f, s * 0.17f, 2.62f, -0.10f, 0.036f); for (k in 0..8) rod(3, -0.19f, 0.22f + 0.27f * k, 0.055f - 0.0165f * k, 0.19f, 0.22f + 0.27f * k, 0.055f - 0.0165f * k, 0.026f) } }
    val CUSHIONS = Toy("w_cushions") { clay(0.030f) { box(0, 0f, 0.090f, 0.02f, 0.50f, 0.085f, 0.36f, r = 0.080f); box(1, -0.30f, 0.29f, -0.20f, 0.20f, 0.19f, 0.075f, r = 0.073f, roll = 0.18f); box(6, 0.12f, 0.28f, -0.21f, 0.18f, 0.17f, 0.070f, r = 0.068f, roll = -0.14f); ball(7, 0.40f, 0.215f, 0.10f, 0.14f, 0.065f, 0.12f) } }
    val TRIPOD = Toy("w_tripod") { clay(0.022f) { for (k in 0..2) { val a = PIF / 2f + k * 2f * PIF / 3f; rod(3, 0f, 0.62f, 0f, 0.26f * cos(a), 0.015f, 0.22f * sin(a), 0.024f) }; cyl(5, 0f, 0.65f, 0f, 0.050f, 0.040f, r = 0.02f); ring(5, 0f, 0.26f, 0f, 0.145f, 0.010f) } }
    /** La lunette, autour de son pivot : elle vise en haut à droite. */
    val SCOPE = Toy("w_scope") { clay(0.014f) { val c = cos(0.55f); val s = sin(0.55f); fun tube(mat: Int, a: Float, b: Float, r: Float) = rod(mat, a * c, a * s + 0.05f, 0f, b * c, b * s + 0.05f, 0f, r)
        tube(1, -0.36f, -0.05f, 0.046f); tube(0, -0.02f, 0.34f, 0.068f); tube(5, 0.36f, 0.385f, 0.080f); tube(5, -0.075f, -0.045f, 0.060f); tube(4, -0.42f, -0.40f, 0.034f); tube(6, 0.425f, 0.430f, 0.058f) } }
    /** La guirlande, tendue d'un mur à l'autre, accrochée en y = 0. */
    fun garland(x: Float) = -0.30f + 0.26f * (x / 1.5f) * (x / 1.5f)
    val STRING = Toy("w_string") { HouseCloth.cord(4, 0.0085f, *FloatArray(25 * 3) { i -> val x = -1.56f + 3.12f * (i / 3) / 24f; when (i % 3) { 0 -> x; 1 -> garland(x); else -> 0f } }) }
    val LANTERN = Toy("w_lantern") { clay(0.020f) { rod(4, 0f, 0f, 0f, 0f, -0.05f, 0f, 0.014f); ball(6, 0f, -0.145f, 0f, 0.088f, 0.082f, 0.088f); cyl(4, 0f, -0.062f, 0f, 0.038f, 0.012f, r = 0.008f); cyl(4, 0f, -0.228f, 0f, 0.034f, 0.011f, r = 0.008f) } }
    val FLAGPOLE = Toy("w_flagpole") { clay(0.026f) { rod(3, 0f, -0.05f, 0f, 0f, 1.02f, 0f, 0.028f); ball(7, 0f, 1.05f, 0f, 0.048f) } }
    /** Le drapeau, accroché au mât en x = 0. */
    val FLAG = Toy("w_flag") {
        fun wave(x: Float) = 0.050f * sin(x * 11f) * MathK.sat(x * 4f)
        fun flag(mat: Int, half: Float, a: Float, z: Float, cut: Float) = (0..1).map { h -> HouseCloth.sheet(mat, 24, 8, 0.016f) { u, t, o -> val q = if (h == 0) t else -t; val e = a + u * (0.58f - a - cut * (1f - abs(q))); o[0] = e; o[1] = half * q; o[2] = wave(e) + z } }
        HouseCloth.join(*flag(0, 0.185f, 0f, 0f, 0.14f).toTypedArray(), HouseCloth.sheet(1, 20, 6, 0.030f) { u, t, o -> val a = u * 2f * PIF; val r = 0.085f * max(0.02f, t); val x = 0.20f + r * cos(a); o[0] = x; o[1] = r * sin(a); o[2] = wave(x) })
    }
    /** La potence et sa poulie, puis le panier au bout de sa corde. */
    val HOIST = Toy("w_hoist") { clay(0.026f) { rod(3, -0.40f, 0f, 0f, 0.05f, 0f, 0f, 0.034f); rod(3, -0.40f, -0.32f, 0f, -0.10f, -0.02f, 0f, 0.024f); disc(5, 0f, -0.075f, 0f, 0.062f, 0.024f, r = 0.012f); disc(3, 0f, -0.075f, 0f, 0.050f, 0.034f, r = 0.012f) } }
    val ROPE = Toy("w_rope") { HouseCloth.cord(2, 0.012f, 0f, 0f, 0f, 0f, -0.5f, 0f, 0f, -1f, 0f) }
    val PANNIER = Toy("w_pannier") { HouseCloth.join(clay(0.022f) { cyl(3, 0f, 0.085f, 0f, 0.125f, 0.085f, r = 0.03f, top = 0.165f); cyl(4, 0f, 0.16f, 0f, 0.140f, 0.06f, r = 0.01f, cut = true); for (k in 0..2) ring(3, 0f, 0.035f + 0.055f * k, 0f, 0.130f + 0.015f * k, 0.014f); ring(0, 0f, 0.172f, 0f, 0.165f, 0.018f); ball(6, -0.055f, 0.155f, 0.03f, 0.060f); ball(7, 0.060f, 0.150f, 0.02f, 0.056f); ball(6, 0.0f, 0.165f, -0.06f, 0.056f) }, circle(3, 0f, 0.17f, 0f, 0.160f, 0.012f, from = 0f, to = PIF)) }

    // ------------------------------------------------------------------------------------------ les couleurs, plus mates
    fun soft(hue: HouseToys.Hue, six: Int = 0xFFE27A, sixGloss: Float = 0.35f, seven: Int = 0x6CC46A, sevenGloss: Float = 0.35f, zero: Int = hue.main, zeroGloss: Float = 0.34f, one: Int = hue.light, three: Int = 0xC98F58): FloatArray =
        palette(zero to zeroGloss, one to 0.30f, 0xFFF8EE to 0.36f, three to 0.26f, 0x4B4358 to 0.34f, 0xCFD3DE to 0.72f, six to sixGloss, seven to sevenGloss)
}
