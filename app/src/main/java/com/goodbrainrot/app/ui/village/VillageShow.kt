package com.goodbrainrot.app.ui.village

import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** Ce qu'il y a à dessiner à un instant : [col] et [row] en cases (le centre d'une case tombe sur un entier). */
internal class Thing(var piece: Piece, val id: Int, var col: Float, var row: Float) {
    var wide = 1f; var tall = 1f; var alpha = 1f
    /** Hauteur au-dessus du sol, en cases. */
    var lift = 0f
    /** Combien chaque tête d'un cerbère coincé a la gueule ouverte, de 0 à 1 (gauche, milieu, droite) : à trois, il s'embrase. */
    val rage = FloatArray(3)
    /** Vers où il marche : −1 à gauche, 1 à droite, 0 s'il ne bouge pas. */
    var dir = 0
    var cell = 0
}

/** Un son ou une gerbe à lancer, à [at] secondes. */
internal class Cue(val at: Float, val ev: Ev)

/**
 * Rejoue un tour : du plateau d'avant ([cells], [ids]) et de ce qui s'est passé, il dit où est chaque chose à chaque instant.
 * Tout se calcule à partir du temps, rien ne s'accumule : on peut sauter à la fin quand l'enfant joue vite.
 */
internal class VillageShow(private val side: Int, private val cells: List<Piece>, private val ids: List<Int>, events: List<Ev>) {
    private class Step(val at: Float, val ev: Ev)
    private val steps = ArrayList<Step>(); val cues = ArrayList<Cue>()
    /** Durée totale, en secondes ; [ready] : à partir de quand on peut rejouer (les cerbères finissent leur pas tout seuls). */
    var length = 0f; private set
    var ready = 0f; private set

    init {
        var t = 0f; var tail = 0f; var walk = -1f
        for (e in events) when (e) {
            is Ev.Put -> { add(0f, e); t = DROP }
            is Ev.Merge -> { t = max(t, tail); add(t, e); t += GATHER + 0.16f; tail = t; ready = t }
            is Ev.Sleep -> { add(t, e); t += 0.14f; tail = max(tail, t - 0.14f + SPARK + POP) }
            is Ev.Walk -> { if (walk < 0f) walk = max(t, tail); add(walk, e) }
            is Ev.Over -> Unit
        }
        ready = max(ready, DROP * 0.6f)
        length = max(t + POP, tail); if (walk >= 0f) length = max(length, walk + STEP)
    }
    private fun add(at: Float, e: Ev) { steps += Step(at, e); cues += Cue(if (e is Ev.Merge) at + GATHER else at, e) }

    /** Le plateau à [t] secondes, du fond vers l'avant. */
    fun frame(t: Float): List<Thing> {
        val on = arrayOfNulls<Thing>(side * side); val loose = ArrayList<Thing>()
        fun thing(p: Piece, id: Int, c: Int) = Thing(p, id, (c % side).toFloat(), (c / side).toFloat()).also { it.cell = c; if (p == Piece.SLEEPER) it.rage.fill(1f) }
        for (c in cells.indices) if (cells[c] != Piece.NONE) on[c] = thing(cells[c], ids[c], c)
        for (s in steps) { val k = t - s.at; if (k < 0f) continue
            when (val e = s.ev) {
                is Ev.Put -> { val n = thing(e.piece, e.id, e.cell); n.lift = 0.55f * (1f - ease(k / DROP)).pow(2); squash(n, k - DROP, 0.16f); on[e.cell] = n }
                is Ev.Merge -> {
                    val q = min(1f, k / GATHER); val go = q * q * (3f - 2f * q); val tc = e.to % side; val tr = e.to / side
                    for (c in e.from) { val n = on[c] ?: continue; on[c] = null; if (q < 1f) { n.col += (tc - n.col) * go; n.row += (tr - n.row) * go; n.lift += 0.30f * sin(PI.toFloat() * q); val z = 1f - 0.35f * go; n.wide *= z; n.tall *= z; loose += n } }
                    if (q >= 1f) { val n = thing(e.piece, 0, e.to); val p = pop((k - GATHER) / POP); n.wide = p; n.tall = p * p; on[e.to] = n }
                }
                is Ev.Sleep -> on[e.cell]?.let { n -> for (h in 0..2) n.rage[ORDER[(e.id + h) % 3]] = ease((k - 0.06f - 0.20f * h) / 0.18f); if (k >= SPARK) { n.piece = Piece.SLEEPER; val p = pop((k - SPARK) / POP); n.wide = 0.70f + 0.30f * p; n.tall = p } }
                is Ev.Walk -> { val n = on[e.from] ?: continue; on[e.from] = null; val q = min(1f, k / STEP); val go = q * q * (3f - 2f * q); val c0 = e.from % side; val c1 = e.to % side; n.col = c0 + (c1 - c0) * go; n.row = e.from / side + (e.to / side - e.from / side) * go; n.lift = 0.13f * kotlin.math.abs(sin(2f * PI.toFloat() * q)); n.cell = e.to; if (q < 1f) n.dir = if (c1 != c0) c1 - c0 else 0; loose += n }
                is Ev.Over -> Unit
            } }
        return (on.filterNotNull() + loose).sortedBy { it.row }
    }

    private fun squash(n: Thing, k: Float, a: Float) { if (k <= 0f || k > 0.4f) return; val q = a * kotlin.math.cos(k * 22f) * (1f - k / 0.4f); n.wide = 1f + q; n.tall = 1f - q }
    companion object {
        const val DROP = 0.14f; const val GATHER = 0.24f; const val POP = 0.34f; const val STEP = 0.46f; /** Quand un cerbère coincé prend feu, après que ses trois gueules se sont ouvertes. */
        const val SPARK = 0.66f
        private val ORDER = intArrayOf(0, 2, 1)
        fun ease(x: Float): Float { val q = x.coerceIn(0f, 1f); return q * q * (3f - 2f * q) }
        /** De 0,55 à 1 en dépassant un peu. */
        fun pop(x: Float): Float { val q = x.coerceIn(0f, 1f); return 1f - 0.45f * (1f - q).pow(3) * kotlin.math.cos(q * 7.5f) }
    }
}
