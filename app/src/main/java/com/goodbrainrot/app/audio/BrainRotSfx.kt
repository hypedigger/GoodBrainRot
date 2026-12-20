package com.goodbrainrot.app.audio

import kotlin.math.pow
import kotlin.random.Random

/**
 * Sons de l'easter egg « BrainRot » de l'accueil (enregistrements libres CC0, voir CREDITS-ASSETS.md).
 *
 * - [squeeze] : chaque tape sur le cerveau le presse comme un jouet qui couine ; le couinement monte d'une note
 *   (gamme majeure) à chaque tape, pour que l'enfant sente que « quelque chose se prépare » ;
 * - [zombify] : 10e tape, la transformation (bouchon qui saute + paillettes, sifflet qui dégringole,
 *   « Braaains !… brains ? » et un petit prout final) ;
 * - [fart] : tape sur le cerveau zombie — un prout tiré au hasard parmi [FARTS], jamais deux fois le même de suite,
 *   et de temps en temps (≈ 1 fois sur 12) le « super prout ».
 */
object BrainRotSfx {
    private const val FARTS = 12
    // Demi-tons des tapes 1 à 9 (gamme majeure de sol grave à mi aigu) : le SoundPool accepte 0,5..2
    private val STEPS = intArrayOf(-5, -3, -1, 0, 2, 4, 5, 7, 9)
    private var lastFart = -1

    /** Tape n° [tap] (1..9) sur le logo cerveau. */
    fun squeeze(tap: Int) {
        val i = (tap - 1).coerceIn(0, STEPS.size - 1)
        val rate = 2.0.pow(STEPS[i] / 12.0).toFloat()
        val vol = 0.7f + 0.3f * i / (STEPS.size - 1)
        if (!Sfx.play("br_squeeze", vol, rate)) SoundEngine.playHit()
    }

    /** 10e tape : le cerveau devient zombie. */
    fun zombify() {
        if (Sfx.playEx("br_zombify", 1f, 1f, priority = 3) == 0) SoundEngine.playHit()
    }

    /** Tape sur le cerveau zombie. */
    fun fart() {
        val key: String
        if (lastFart != FARTS && Random.nextInt(12) == 0) {
            lastFart = FARTS
            key = "br_fart_super"
        } else {
            var i = Random.nextInt(if (lastFart in 0 until FARTS) FARTS - 1 else FARTS)
            if (lastFart in 0 until FARTS && i >= lastFart) i++
            lastFart = i
            key = "br_fart" + (i + 1).toString().padStart(2, '0')
        }
        // légère variation de hauteur : le même prout ne sonne jamais tout à fait pareil
        Sfx.playEx(key, 1f, Random.nextFloat() * 0.12f + 0.94f, priority = 2)
    }
}
