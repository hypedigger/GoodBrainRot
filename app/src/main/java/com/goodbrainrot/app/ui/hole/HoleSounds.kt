package com.goodbrainrot.app.ui.hole

import com.goodbrainrot.app.ui.ball.BallSounds

/**
 * Ce qu'on entend quand le trou avale : comme dans Roulacolle, chaque chose fait le bruit de sa matière, posé sur une note, et
 * une suite de prises monte la gamme. Avaler vite, c'est jouer un air.
 */
internal object HoleSounds {
    /** Une prise de plus dans ce délai prolonge l'air ; au-delà, il repart de la première note. */
    private const val TUNE_MS = 1400L; private const val APART_MS = 55L
    private var combo = 0; private var lastPick = 0L; private var lastSound = 0L

    fun load() { combo = 0; lastPick = 0L; lastSound = 0L; BallSounds.load() }

    /** Un objet tombe. Deux chutes au même instant ne font qu'un bruit. */
    fun swallow(kind: Int, now: Long) {
        combo = if (now - lastPick < TUNE_MS) combo + 1 else 0; lastPick = now
        if (now - lastSound > APART_MS) { lastSound = now; BallSounds.pick(kind, combo, HoleKinds) }
    }
    fun grow() = BallSounds.grow()
}
