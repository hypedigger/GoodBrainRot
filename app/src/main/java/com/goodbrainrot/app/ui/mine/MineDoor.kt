package com.goodbrainrot.app.ui.mine

import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// ===========================================================================
// « Mine de rien » — la porte de la galerie, du temps à la pose (sans dessin ni Android). Fermée : deux battants, un gros cadenas,
// des lanternes éteintes. Ouverte : le cadenas tombe, les battants tournent, la lumière chaude du tunnel se répand et reste ; une onde de
// lumière traverse toute la salle, si bien qu'on la voit même en regardant ailleurs. [t] : secondes depuis l'ouverture (< 0 : fermée).
// ===========================================================================
internal object MineDoor {
    /** Angle d'un battant grand ouvert (rad), et temps que met l'onde à traverser la salle. */
    const val WIDE = 1.66f; const val SWEEP = 1.25f; private const val REACH = 19f
    private fun ease(a: Float): Float { val k = a.coerceIn(0f, 1f); return k * k * (3f - 2f * k) }
    /** Les battants : ils partent vite, dépassent un peu et reviennent se poser. */
    fun leaf(t: Float): Float { if (t <= 0.16f) return 0f; val u = t - 0.16f; return WIDE * (1f - exp(-u * 6.5f) * (cos(u * 9f) + 0.45f * sin(u * 9f))) }
    /** Le cadenas : il saute, tombe devant la porte, rebondit une fois et disparaît en rapetissant. Hauteur, avance vers la salle, tour, taille. */
    fun lock(t: Float, o: FloatArray) {
        val u = max(0f, t); o[0] = LOCK + 2.2f * u - 8.5f * u * u; if (o[0] < LYING) { val v = u - FALL; o[0] = max(LYING, LYING + 1.5f * v - 8.5f * v * v) }
        o[1] = 0.75f * min(1f, u / 0.7f); o[2] = 5.2f * min(1f, u / 0.62f); o[3] = 1f - ease((t - 0.62f) / 0.30f)
    }
    const val LOCK = 1.16f; const val LYING = 0.10f; private const val FALL = 0.5055f
    /** La lumière qui sort du tunnel : un éclat à l'ouverture, puis une clarté qui respire doucement, sans jamais s'éteindre. */
    fun light(t: Float): Float { if (t <= 0f) return 0f; return ease((t - 0.12f) / 0.45f) * (1f + 0.9f * exp(-max(0f, t - 0.5f) * 1.6f) + 0.10f * sin(t * 2.4f)) }
    /** L'onde de lumière : rayon autour de la porte, et force (0 : passée). */
    fun waveAt(t: Float) = REACH * ((t - 0.12f) / SWEEP).coerceIn(0f, 1f)
    fun wave(t: Float): Float { val u = (t - 0.12f) / SWEEP; return if (u <= 0f || u >= 1f) 0f else 1.5f * ease(u / 0.10f) * (1f - ease((u - 0.45f) / 0.55f) * 0.9f) * ease((1f - u) / 0.12f) }

    /**
     * Le repère au bord de l'écran quand la porte n'est pas dans l'image. ([x], [y]) : la porte à l'écran ; le cadre [l], [t], [r], [b] est la
     * zone libre pour le repère. [o] reçoit sa place puis l'angle vers la porte. Faux si la porte se voit déjà.
     */
    fun edge(x: Float, y: Float, w: Float, h: Float, l: Float, t: Float, r: Float, b: Float, o: FloatArray): Boolean {
        val m = min(w, h) * 0.02f; if (x in m..w - m && y in m..h - m) return false
        o[0] = x.coerceIn(l, max(l, r)); o[1] = y.coerceIn(t, max(t, b)); o[2] = kotlin.math.atan2(y - o[1], x - o[0]); return true
    }
}
