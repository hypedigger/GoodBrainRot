package com.goodbrainrot.app.ui.run

import com.goodbrainrot.app.ui.broom.PIF
import com.goodbrainrot.app.ui.broom.cs
import com.goodbrainrot.app.ui.broom.lerp
import com.goodbrainrot.app.ui.broom.sn
import com.goodbrainrot.app.ui.mascot.Mascot
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max

/** La course de la mascotte : ses gestes habituels (respiration, clins d'œil) gardent la main, le corps suit la course. */
internal class RunHero(val m: Mascot) {
    private val t = FloatArray(Mascot.COUNT); private val now = FloatArray(Mascot.COUNT); private var fresh = true
    /** Étirée ou tassée : ce qu'elle porte suit. */
    val stretch get() = now[Mascot.SQUASH]; val nod get() = now[Mascot.PITCH]; val tip get() = now[Mascot.ROLL]
    var phase = 0f; private var air = 0f; private var low = 0f; private var trip = 0f; private var glee = 0f
    /** Rebond du corps, en mètres du jeu. */
    var bob = 0f; private set
    private fun arm(s: Int, x: Float, y: Float, z: Float, dx: Float, dy: Float, dz: Float, w: Float) { val o = if (s < 0) Mascot.ARM_L else Mascot.ARM_R; mix(o, x, w); mix(o + 1, y, w); mix(o + 2, z, w); mix(o + 3, dx, w); mix(o + 4, dy, w); mix(o + 5, dz, w) }
    private fun foot(s: Int, x: Float, y: Float, z: Float, p: Float, w: Float) { val o = if (s < 0) Mascot.FOOT_L else Mascot.FOOT_R; mix(o, x, w); mix(o + 1, y, w); mix(o + 2, z, w); mix(o + 3, p, w) }
    private fun mix(c: Int, v: Float, w: Float) { t[c] += (v - t[c]) * w }

    /** [rise] : 1 en montant, -1 en retombant. [jump], [slide], [hurt] : ce qu'elle fait ; [turn] : vers quel côté elle glisse. */
    fun update(dt: Float, stride: Float, jump: Boolean, rise: Float, slide: Boolean, hurt: Boolean, turn: Float, run: Float, ride: Float = 0f, wet: Float = 0f, fear: Float = 0f) {
        m.walk = 0f; m.update(dt); phase += stride; fun go(a: Float, on: Boolean, k: Float): Float { return a + ((if (on) 1f else 0f) - a) * (1f - exp(-dt * k)) }
        air = go(air, jump, 22f); low = go(low, slide, 20f); trip = go(trip, hurt, 14f)
        val q = m.cur; for (c in 0 until Mascot.COUNT) t[c] = q[c]; val s = sn(phase); val b = abs(cs(phase)); val r = run.coerceIn(0f, 1f)
        // courir : grandes foulées, talons qui remontent, bras pliés en balancier
        mix(Mascot.SQUASH, 0.985f + 0.085f * b, r); mix(Mascot.PITCH, 0.17f, r); mix(Mascot.ROLL, 0.075f * s - 0.16f * turn, r); mix(Mascot.YAW, 0.10f * s + 0.30f * turn, r); mix(Mascot.TWIST, -0.20f * s, r); mix(Mascot.LEAN, -0.12f * turn, r); mix(Mascot.BODY_X, 0.05f * s, r)
        for (d in intArrayOf(-1, 1)) { val p = phase + (if (d > 0) 0f else PIF); val f = sn(p); val up = max(0f, cs(p)); val back = max(0f, -f); foot(d, 0.33f, 0.05f + 0.40f * up + 0.52f * back * back, (if (f > 0f) 0.70f else 1.20f) * f, 0.95f * back - 0.42f * max(0f, f) * (1f - up), r); val a = -f; arm(d, 1.20f + 0.05f * abs(a), -0.10f + 0.26f * max(0f, a) - 0.10f * max(0f, -a), 0.18f + 0.62f * a, 0.05f, 0.25f + 0.65f * max(0f, a) - 0.5f * max(0f, -a), 0.75f * a + 0.25f, r) }
        bob = 0.085f * r * (1f - air) * b * (1f - 0.7f * low)
        // sauter : tout s'ouvre ; retomber : les pieds cherchent le sol
        if (air > 0.01f) { val u = 0.5f + 0.5f * rise; mix(Mascot.SQUASH, 1.10f, air); mix(Mascot.PITCH, lerp(0.10f, -0.06f, u), air); mix(Mascot.ROLL, 0f, air); mix(Mascot.TWIST, 0.12f, air); foot(-1, 0.34f, lerp(0.06f, 0.42f, u), lerp(0.42f, 0.50f, u), lerp(-0.30f, 0.15f, u), air); foot(1, 0.34f, lerp(0.14f, 0.22f, u), lerp(-0.12f, -0.52f, u), lerp(0.2f, 0.9f, u), air); for (d in intArrayOf(-1, 1)) arm(d, 1.34f, lerp(0.20f, 0.52f, u), 0.10f, 0.45f, 0.88f, 0.05f, air) }
        // glisser : assise, les deux pieds devant, les bras derrière
        if (low > 0.01f) { mix(Mascot.SQUASH, 0.70f, low); mix(Mascot.PITCH, -0.40f, low); mix(Mascot.ROLL, 0.05f * sn(m.time * 22f), low); mix(Mascot.TWIST, 0f, low); mix(Mascot.YAW, 0f, low); foot(-1, 0.36f, 0.20f, 0.92f, -0.85f, low); foot(1, 0.36f, 0.12f, 0.80f, -0.70f, low); for (d in intArrayOf(-1, 1)) arm(d, 1.36f, -0.18f, -0.42f, 0.70f, 0.30f, -0.60f, low) }
        if (trip > 0.01f) { val w = sn(m.time * 19f); mix(Mascot.PITCH, 0.42f, trip); mix(Mascot.ROLL, 0.20f * w, trip); mix(Mascot.SQUASH, 0.88f, trip); for (d in intArrayOf(-1, 1)) arm(d, 1.40f, 0.18f + 0.2f * w * d, 0.45f, 0.5f, 0.7f, 0.4f, trip) }
        // à cheval sur la tête du dinosaure : assise, les bras en l'air
        if (ride > 0.01f) { val w = sn(m.time * 9f); mix(Mascot.SQUASH, 0.95f + 0.04f * w, ride); mix(Mascot.PITCH, -0.06f, ride); mix(Mascot.ROLL, 0.07f * sn(m.time * 5f), ride); mix(Mascot.TWIST, 0f, ride); mix(Mascot.YAW, 0f, ride); mix(Mascot.LEAN, 0f, ride); foot(-1, 0.52f, 0.10f, 0.62f, -0.5f, ride); foot(1, 0.52f, 0.10f, 0.62f, -0.5f, ride); for (d in intArrayOf(-1, 1)) arm(d, 1.16f, 0.62f + 0.12f * w * d, 0.10f, 0.45f, 1f, 0.15f, ride); bob *= 1f - ride }
        // figée, puis renversée de rire par la grande léchouille
        if (fear > 0.01f) { mix(Mascot.SQUASH, 0.90f + 0.012f * sn(m.time * 47f), fear); mix(Mascot.PITCH, -0.05f, fear); mix(Mascot.ROLL, 0f, fear); mix(Mascot.TWIST, 0f, fear); mix(Mascot.YAW, 0f, fear); foot(-1, 0.26f, 0f, 0.05f, 0f, fear); foot(1, 0.26f, 0f, 0.05f, 0f, fear); for (d in intArrayOf(-1, 1)) arm(d, 1.08f, -0.10f, 0.30f, 0.3f, 0.3f, 0.8f, fear); bob *= 1f - fear }
        if (wet > 0.01f) { mix(Mascot.SQUASH, 1.10f, wet); mix(Mascot.ROLL, 0.34f, wet); mix(Mascot.PITCH, -0.16f, wet); for (d in intArrayOf(-1, 1)) arm(d, 1.24f, 0.45f, 0f, 0.8f, 0.8f, 0f, wet) }
        // le visage : elle rit de courir
        mix(Mascot.M_OPEN, 0.55f + 0.2f * b, 0.8f); mix(Mascot.M_WIDE, 0.18f, 0.8f); mix(Mascot.CHEEK, 0.8f, 0.8f)
        if (fear > 0.01f) { mix(Mascot.EYE_L, 1.13f, fear); mix(Mascot.EYE_R, 1.13f, fear); mix(Mascot.PUPIL, 0.78f, fear); mix(Mascot.M_OPEN, 0.5f, fear); mix(Mascot.M_ROUND, 1f, fear); mix(Mascot.M_WIDE, 0.12f, fear); mix(Mascot.M_SMILE, 0f, fear); mix(Mascot.GAZE_X, 0f, fear) }
        if (wet > 0.01f) { mix(Mascot.M_OPEN, 0.95f, wet); mix(Mascot.M_ROUND, 0f, wet); mix(Mascot.M_WIDE, 0.22f, wet); mix(Mascot.M_SMILE, 1f, wet); mix(Mascot.EYE_L, 0.16f, wet); mix(Mascot.EYE_R, 0.16f, wet) }
        val e = if (fresh) 1f else 1f - exp(-dt * 26f); fresh = false; for (c in 0 until Mascot.COUNT) { now[c] += (t[c] - now[c]) * e; q[c] = now[c] }
    }
    /** Pour la photo : une pose, sans élan. */
    fun settle() { fresh = true }
}
