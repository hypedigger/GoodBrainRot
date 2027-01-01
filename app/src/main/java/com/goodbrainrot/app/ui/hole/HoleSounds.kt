package com.goodbrainrot.app.ui.hole

import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.ui.ball.BallSounds

/**
 * Ce qu'on entend quand le trou avale : comme dans Roulacolle, chaque chose fait le bruit de sa matière, posé sur une note, et
 * une suite de prises monte la gamme. Avaler vite, c'est jouer un air.
 */
internal object HoleSounds {
    /** Une prise de plus dans ce délai prolonge l'air ; au-delà, il repart de la première note. */
    private const val TUNE_MS = 1400L; private const val APART_MS = 55L
    private var combo = 0; private var lastPick = 0L; private var lastSound = 0L

    /** Quand les pierres d'un rival avalé plongent (ms) : l'instant du grand éclat. */
    val DIVE_MS = (Rival.TEAR * HoleStage.DIVE * 1000f).toLong()
    private class Cue(val at: Long, val play: () -> Unit)
    private val cues = ArrayList<Cue>()
    /** Un rival avalé, en sons de l'appli : le souffle qui aspire, ses pierres qui s'entrechoquent, la chute lourde, et l'or. Pour le [last], la place applaudit. */
    fun feast(now: Long, last: Boolean) {
        fun at(ms: Long, key: String, v: Float, rate: Float = 1f) { cues.add(Cue(now + ms) { Sfx.playEx(key, v, rate, priority = 3) }) }
        at(0, "ar_inhale", 0.95f, if (last) 0.88f else 1f); at(40, "ar_cyclo_2", 0.55f)
        for ((i, k) in listOf("cu_stone_1", "cu_stone_3", "cu_stone_2", "cu_stone_4", "cu_stone_1").withIndex()) at(150L + 130L * i, k, 0.55f, 0.85f + 0.09f * i)
        at(DIVE_MS, "ar_heavy_3", 1f, 0.82f); at(DIVE_MS, "rl_grow", 0.9f); at(DIVE_MS + 130, "du_golden", 0.9f)
        for (i in 0..3) at(DIVE_MS + 240L + 95L * i, "du_star_${i + 1}", 0.5f)
        if (last) { at(DIVE_MS + 40, "ar_boom_1", 0.5f, 0.9f); at(DIVE_MS + 560, "ar_bravo", 0.9f); at(DIVE_MS + 700, "du_confetti_2", 0.7f); at(DIVE_MS + 1250, "du_confetti_3", 0.6f) }
    }
    /** Une nouvelle partie : rien ne traîne de la précédente. */
    fun hush() { cues.clear() }
    /** Joue ce qui est à l'heure ([now] : l'heure de jeu, arrêtée pendant la pause). */
    fun tell(now: Long) { var i = 0; while (i < cues.size) if (now >= cues[i].at) cues.removeAt(i).play() else i++ }

    fun load() { combo = 0; cues.clear(); Sfx.prefer("ar_inhale", "ar_cyclo_2", "cu_stone_", "ar_heavy_3", "du_golden", "du_star_", "ar_boom_1", "ar_bravo", "du_confetti_"); lastPick = 0L; lastSound = 0L; BallSounds.load() }

    /** Un objet tombe. Deux chutes au même instant ne font qu'un bruit. */
    fun swallow(kind: Int, now: Long) {
        combo = if (now - lastPick < TUNE_MS) combo + 1 else 0; lastPick = now
        if (now - lastSound > APART_MS) { lastSound = now; BallSounds.pick(kind, combo, HoleKinds) }
    }
    fun grow() = BallSounds.grow()
}
