package com.goodbrainrot.app.ui

import kotlin.math.abs

/**
 * Voyage d'île en île : 0 = l'île aux jeux, 1 = l'île d'à côté, 2 = l'île aux merveilles, 3 = l'île aux aventures. Suit le doigt, puis glisse
 * jusqu'à une rive. Une île sans aucun jeu ([east], [wonder], [amber]) n'existe pas : on passe directement à la suivante.
 */
internal class IslandTrip(start: Float) {
    var east = true; var wonder = true; var amber = true
    var pos = start; private set
    var goal = start; private set
    private var from = start; private var at = 0L; private var span = 1f
    private var drag = false; private var dragFrom = start; private var dragTo = start
    // île tenue par le doigt, et ses voisines (-1 : aucune)
    private var home = 0; private var prev = -1; private var next = -1

    fun exists(k: Int) = k == 0 || (k == 1 && east) || (k == 2 && wonder) || (k == LAST && amber)
    /** L'île la plus proche en ce moment. */
    val isle get() = (pos + 0.5f).toInt().coerceIn(0, LAST)
    /** L'île qui vient après [k] dans la direction [dir] (-1 ou 1), ou -1. */
    fun beside(k: Int, dir: Int): Int { var i = k + dir; while (i in 0..LAST) { if (exists(i)) return i; i += dir }; return -1 }

    fun go(to: Float, now: Long) { goal = to; from = pos; at = now; span = 420f + 980f * abs(to - pos); drag = false }
    /** Le doigt prend l'île ; [near] dit quelle voisine (île, direction) est prête, ou -1. */
    fun grab(near: (Int, Int) -> Int = ::beside) { drag = true; home = isle; prev = near(home, -1); next = near(home, 1); dragFrom = pos; dragTo = pos }
    /** [d] : chemin du doigt, 1 = d'une île à sa voisine. Sans voisine, l'île résiste. */
    fun pull(d: Float) {
        val lo = if (prev >= 0) prev.toFloat() else home.toFloat(); val hi = if (next >= 0) next.toFloat() else home.toFloat()
        val step = if (d > 0f) (hi - home).coerceAtLeast(1f) else (home - lo).coerceAtLeast(1f)
        dragTo = (dragFrom + d * step).coerceIn(lo - 0.03f, hi + 0.03f)
    }
    /** Doigt levé : on continue vers la rive voisine si on l'a assez tirée, sinon on revient. Vrai si l'on change d'île. */
    fun release(now: Long): Boolean {
        val d = dragTo - home
        val to = if (d > 0.1f && next >= 0) next else if (d < -0.1f && prev >= 0) prev else home
        go(to.toFloat(), now); return to != home
    }
    fun step(now: Long) {
        if (drag) { pos += (dragTo - pos) * 0.35f; return }
        if (at == 0L) return
        val u = ((now - at) / span).coerceIn(0f, 1f)
        pos = from + (goal - from) * u * u * u * (u * (u * 6f - 15f) + 10f)
        if (u >= 1f) { pos = goal; at = 0L }
    }
    val still get() = !drag && at == 0L

    companion object { /** La dernière île de l'archipel. */ const val LAST = 3 }
}
