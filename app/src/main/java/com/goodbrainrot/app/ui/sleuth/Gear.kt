package com.goodbrainrot.app.ui.sleuth

import com.goodbrainrot.app.ui.forest.CLOTH
import com.goodbrainrot.app.ui.forest.SMOOTH
import com.goodbrainrot.app.ui.forest.loupe
import com.goodbrainrot.app.ui.forest.puffy
import com.goodbrainrot.app.ui.forest.rope
import com.goodbrainrot.app.ui.forest.sheet
import com.goodbrainrot.app.ui.forest.starEdge
import com.goodbrainrot.app.ui.forest.wild
import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.toy.paint
import com.goodbrainrot.app.ui.toy.pebble
import com.goodbrainrot.app.ui.toy.rgb
import com.goodbrainrot.app.ui.toy.turned
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Ce que gagne le détective à la fin de chaque chapitre : une belle loupe, une casquette, un insigne. */
internal class Gear(b: MB) {
    val glass: SMesh = loupe(b, rgb(0xE0B04A), rgb(0x2F5FA0)); val hat: SMesh; val badge: SMesh
    val all get() = listOf(glass, hat, badge)

    init {
        val tau = 6.2831853f; val brown = rgb(0xA9794C); val deep = rgb(0x8A5E38); val cream = rgb(0xDCC59C); val green = rgb(0xBE9566); val band = rgb(0xA23A2E)
        // le tissu de la casquette : des carreaux, avec un fil vert et un fil rouge
        fun MB.plaid(u: Float, v: Float, k: Float = 1f) { val a = ((u % 1f) + 1f) % 1f; val c = ((v % 1f) + 1f) % 1f; val x = if (a < 0.5f) 1f else 0f; val y = if (c < 0.5f) 1f else 0f; val line = abs(a - 0.25f) < 0.05f || abs(c - 0.25f) < 0.05f; val red = abs(a - 0.75f) < 0.035f || abs(c - 0.75f) < 0.035f; paint(if (line) cream else if (red) band else if (x + y == 1f) brown else if (x + y == 2f) deep else green, k) }
        b.clear(); with(b) {
            // la calotte, en six quartiers cousus
            wild(CLOTH, 0f) { sheet(90, 289, floatArrayOf(0f, 1f, 0f), { u, w, r -> val a = (w + 1f) * 0.5f * tau; val seam = 1f - 0.018f * (1f - abs(sin(a * 3f))).let { it * it * it * it }; val h = u * 1.5708f; val s = sin(h) * seam; r[0] = cos(a) * 0.300f * s; r[1] = 0.255f * cos(h) + 0.02f; r[2] = sin(a) * 0.335f * s }) { u, w -> plaid((w + 1f) * 5f, u * 3.2f, 0.80f + 0.20f * (1f - u * 0.6f)) } }
            // les deux visières, devant et derrière
            for (s in intArrayOf(-1, 1)) wild(CLOTH, 0.05f) { sheet(40, 121, floatArrayOf(0f, 1f, 0f), { u, w, r -> val a = w * 1.12f; val l = -0.035f + 0.250f * u * (1f - 0.50f * w * w); r[0] = sin(a) * (0.292f + l * 0.55f); r[1] = 0.045f - 0.050f * u * u - 0.030f * w * w * u; r[2] = s * (cos(a) * 0.325f + l) }) { u, w -> plaid((w + 1f) * 2f, u * 1.5f, if (u > 0.88f) 0.72f else 1f) } }
            for (s in intArrayOf(-1, 1)) wild(CLOTH, 0f) { paint(rgb(0x6E4A30)); val n = 26; val q = FloatArray((n + 1) * 3); for (i in 0..n) { val w = i * 2f / n - 1f; val a = w * 1.12f; val l = 0.215f - 0.250f * 0.50f * w * w; q[i * 3] = sin(a) * (0.292f + l * 0.55f); q[i * 3 + 1] = -0.005f - 0.030f * w * w; q[i * 3 + 2] = s * (cos(a) * 0.325f + l) }; rope(q, 0.0085f, 0.0085f, 7, 1) }
            // les rabats relevés, noués d'un ruban sur le dessus
            for (s in intArrayOf(-1, 1)) wild(CLOTH, 0f) { sheet(50, 61, floatArrayOf(s.toFloat(), 0.4f, 0f), { u, w, r -> val h = 1.52f - u * 1.12f; val z = w * (0.62f - 0.40f * u) ; r[0] = s * (0.316f * sin(h) * cos(z)); r[1] = 0.272f * cos(h) + 0.022f; r[2] = 0.350f * sin(h) * sin(z) }) { u, w -> plaid((w + 1f) * 1.2f + 0.2f, u * 1.8f, if (abs(w) > 0.88f || u > 0.93f) 0.70f else 0.94f) } }
            wild(CLOTH, 0.06f) { paint(band); for (s in intArrayOf(-1, 1)) { rope(floatArrayOf(s * 0.13f, 0.262f, 0f, s * 0.06f, 0.292f, 0.004f, 0f, 0.296f, 0f), 0.014f, 0.013f, 8, 3); rope(floatArrayOf(0f, 0.298f, 0f, s * 0.07f, 0.375f, 0.016f, s * 0.135f, 0.345f, 0.026f, s * 0.085f, 0.298f, 0.018f, 0f, 0.298f, 0f), 0.017f, 0.017f, 9, 5); rope(floatArrayOf(0f, 0.300f, 0.010f, s * 0.045f, 0.292f, 0.075f, s * 0.075f, 0.268f, 0.135f), 0.013f, 0.011f, 8, 3) }; pebble(0f, 0.305f, 0.004f, 0.026f, 0.022f, 0.024f, 10, 14) }
        }; hat = b.build()
        b.clear(); with(b) { star(this) }; badge = b.build()
    }

    companion object {
        /** L'insigne : une étoile d'or, une loupe gravée dessus. */
        fun star(b: MB) = with(b) { wild(SMOOTH, 0.62f, 0.05f) { paint(rgb(0xE0A83A)); puffy(0.030f, 60, 7, starEdge(0.175f)) }; wild(SMOOTH, 0.45f) { paint(rgb(0xF6E2A8)); push(); translate(0f, 0f, 0.030f); push(); rotate(90f, 1f, 0f, 0f); turned(floatArrayOf(0f, 0.004f, 0.010f, 0.012f), floatArrayOf(0.080f, 0.082f, 0.080f, 0f), 36, 6); pop(); paint(rgb(0x35568A)); push(); translate(-0.012f, 0.014f, 0.014f)
            val n = 30; val q = FloatArray((n + 1) * 3); for (i in 0..n) { val a = i * 6.2831853f / n; q[i * 3] = cos(a) * 0.034f; q[i * 3 + 1] = sin(a) * 0.034f }; rope(q, 0.0085f, 0.0085f, 8, 1); rope(floatArrayOf(0.026f, -0.026f, 0f, 0.056f, -0.056f, 0f), 0.0105f, 0.0125f, 8, 1); pop(); pop() } }
    }
}
