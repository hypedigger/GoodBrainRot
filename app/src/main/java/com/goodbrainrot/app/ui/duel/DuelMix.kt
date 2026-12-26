package com.goodbrainrot.app.ui.duel

import com.goodbrainrot.app.audio.Mixer
import com.goodbrainrot.app.audio.Voices
import kotlin.math.pow
import kotlin.random.Random

/**
 * Qui sonne dans « Soleil contre Lune ». Chaque camp a sa voix, que l'on reconnaît sans regarder : le bois et les cordes graves
 * pour le soleil, le métal feutré et les cordes aiguës pour la lune ; elle monte d'un degré à chaque manche gagnée de suite.
 * Ce qui arrive pendant que la demande se dit reste presque muet. Sons : scripts/make_duel_sounds.py (« du_… »).
 */
internal class DuelMix(out: Voices, rnd: Random = Random.Default) : Mixer(PREFIX, out, rnd, 0.95f) {
    companion object {
        const val PREFIX = "du_"
        /** Série gagnée -> (enregistrement 1..3, demi-tons) : do, ré, mi, sol, do. */
        private val RISE = arrayOf(1 to 0, 1 to 2, 2 to 0, 3 to 0, 3 to 5)
        fun rise(streak: Int): Pair<Int, Float> { val (n, s) = RISE[streak.coerceIn(0, 4)]; return n to 2f.pow(s / 12f) }
        private val SIDE = arrayOf("sun", "moon")
    }
    private val streak = IntArray(2)

    fun frame(now: Long) { tick(now) }
    fun quiet() = forget()
    /** Une nouvelle partie. */
    fun fresh() { streak.fill(0); forget() }

    fun age(now: Long) { if (gap("age", now, 40)) shot(now, pick("pick", 2), 0.75f, near(), P_MID) }
    fun ready(now: Long, on: Boolean) { shot(now, if (on) "ready" else "unready", 0.78f, 1f, P_MID) }
    fun count(now: Long) { shot(now, pick("count", 2), 0.80f, 1f, P_BIG) }
    fun go(now: Long) { shot(now, "go", 0.86f, 1f, P_BIG) }
    fun golden(now: Long) { shot(now, "golden", 0.78f, 1f, P_BIG) }

    /** Les réponses arrivent : des bulles qui gonflent, ou des cartes. */
    fun ask(now: Long, bubbles: Boolean) { shot(now, pick(if (bubbles) "blow" else "card", 2), 0.66f, near(), P_LOW) }
    fun hint(now: Long) { shot(now, "hint", 0.75f, 1f, P_MID) }
    fun wrong(now: Long) { if (gap("nope", now, 80)) shot(now, pick("nope", 3), 0.78f, near(0.02f), P_MID) }
    /** Trouvé : la bulle éclate (ou la carte s'enfonce), et le camp chante. */
    fun right(now: Long, side: Int, bubble: Boolean) {
        shot(now, if (bubble) pick("pop", 5) else pick("card_ok", 3), if (bubble) 0.88f else 0.72f, near(0.05f), P_BIG)
        val (n, r) = rise(streak[side]); shot(now, "${SIDE[side]}_$n", 0.72f, r, P_BIG)
    }
    fun send(now: Long, side: Int) { streak[side]++; streak[1 - side] = 0; shot(now, pick("${SIDE[side]}_wave", 3), 0.84f, near(), P_MID) }
    /** Elle arrive : tout le reste s'efface un instant. */
    fun hit(now: Long) { duck(now); shot(now, pick("hit", 3), 0.92f, near(), P_BIG, over = true) }
    fun both(now: Long) { shot(now, pick("both", 2), 0.88f, 1f, P_BIG) }
    /** La [n]-ième étoile (1 à 5). */
    fun star(now: Long, n: Int) { after(now, 70, "star_${n.coerceIn(1, 5)}", 0.70f, 1f, P_MID, over = true) }
    fun away(now: Long) { shot(now, pick("away", 2), 0.60f, near(), P_LOW) }
    fun win(now: Long) { shot(now, "win", 0.92f, 1f, P_BIG) }
    fun confetti(now: Long) { shot(now, pick("confetti", 3), 0.66f, near(), P_MID) }
}
