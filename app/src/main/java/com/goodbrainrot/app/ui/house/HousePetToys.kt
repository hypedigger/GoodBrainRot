package com.goodbrainrot.app.ui.house

import com.goodbrainrot.app.ui.clay.Toy
import com.goodbrainrot.app.ui.clay.clay
import com.goodbrainrot.app.ui.mascot.MascotMesh
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Les affaires des animaux : le panier tressé, la gamelle, la pelote, et ce qui leur sert à monter dans la maison. */
internal object HousePetToys {
    private const val PIF = PI.toFloat()
    /** Demi-largeur et demi-profondeur du panier. */
    const val BA = 0.36f; const val BB = 0.26f
    /** Un brin d'osier : il passe devant un montant, derrière le suivant ; l'avant du panier est plus bas. */
    private fun osier(k: Int): MascotMesh { val n = 80; val q = FloatArray((n + 1) * 3); for (i in 0..n) { val a = i * 2f * PIF / n; val w = (if (k == 5) 0f else 0.010f * cos(a * 10f + k * PIF)); val g = 1f + 0.028f * k; val y = 0.022f + 0.034f * k * (1f - 0.28f * ((1f + sin(a)) / 2f).pow(4))
        q[i * 3] = (BA * g + w) * cos(a) * 0.94f; q[i * 3 + 1] = y; q[i * 3 + 2] = (BB * g + w) * sin(a) * 0.94f }; return HouseCloth.cord(3, if (k == 5) 0.026f else 0.0185f, *q) }
    val BASKET = Toy("p_basket") { HouseCloth.join(*Array(6) { osier(it) }, clay(0.026f) { ball(0, 0f, 0.052f, 0f, 0.325f, 0.048f, 0.230f); ball(0, 0f, 0.075f, -0.195f, 0.23f, 0.055f, 0.055f, blend = 0.05f) }) }
    val BOWL = Toy("p_bowl") { clay(0.0095f) { cyl(1, 0f, 0.038f, 0f, 0.102f, 0.038f, r = 0.017f, top = 0.088f); cyl(1, 0f, 0.084f, 0f, 0.060f, 0.034f, r = 0.014f, cut = true); cyl(6, 0f, 0.046f, 0f, 0.064f, 0.008f, r = 0.004f) } }
    /** Une pelote de rayon 1 : un seul fil, enroulé en changeant peu à peu de sens. */
    val YARN = Toy("p_yarn") { val n = 420; val q = FloatArray((n + 1) * 3); for (i in 0..n) { val t = i / n.toFloat(); val a = t * 2f * PIF * 19f; val b = t * PIF * 3.3f; val c = 0.55f * sin(t * 2f * PIF * 2.7f)
        var x = cos(a) * cos(c); var y = sin(a) * cos(c); var z = sin(c); val y2 = y * cos(b) - z * sin(b); z = y * sin(b) + z * cos(b); y = y2; val x2 = x * cos(b * 0.7f) + z * sin(b * 0.7f); z = -x * sin(b * 0.7f) + z * cos(b * 0.7f); x = x2; val l = sqrt(x * x + y * y + z * z) / 0.88f; q[i * 3] = x / l; q[i * 3 + 1] = y / l; q[i * 3 + 2] = z / l }
        HouseCloth.join(HouseCloth.cord(0, 0.125f, *q), clay(0.12f) { ball(0, 0f, 0f, 0f, 0.86f) }) }
    /** Un étage du poteau à griffer : une corde enroulée sur une planche, posée contre le bord du mur du milieu. */
    val SISAL = Toy("p_sisal") { val turns = 44; HouseCloth.join(HouseCloth.sheet(3, 8, turns * 3, 0.010f) { u, v, o -> val a = PIF * u; val w = (sin(v * turns * 2f * PIF) + 1f) / 2f; val g = 1f - 0.10f * (1f - w); o[0] = -0.088f * cos(a) * g; o[1] = HouseToys.STOREY * v; o[2] = 0.050f * max(0f, sin(a)).pow(0.45f) * g }) }
    val CAP = Toy("p_cap") { clay(0.024f) { box(3, 0f, 0f, 0.030f, 0.115f, 0.045f, 0.045f, r = 0.022f) } }
    /** Le palier au bord du toit, sous l'échelle de la cabane. */
    val PLANK = Toy("p_plank") { clay(0.026f) { box(3, 0f, -0.024f, 0f, 0.60f, 0.024f, 0.215f, r = 0.018f); for (s in intArrayOf(-1, 1)) box(3, s * 0.42f, -0.095f, -0.10f, 0.035f, 0.060f, 0.13f, r = 0.022f) } }
    /** L'ombre du sous-sol, sous la trappe ouverte. */
    val PIT = Toy("p_pit") { clay(0.05f) { box(4, 0f, 0f, 0f, 0.35f, 0.003f, 0.275f, r = 0.002f) } }
}
