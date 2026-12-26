package com.goodbrainrot.app.ui.words

import com.goodbrainrot.app.audio.Sfx
import kotlin.random.Random

/** Ce qu'on entend au fournil (scripts/make_words_sounds.py). Une seule boucle : la braise qui menace. */
internal object WordsSounds {
    private const val PREFIX = "wo_"
    private var alarm = 0
    fun load() = Sfx.prefer(PREFIX)
    private fun near() = 0.97f + 0.06f * Random.nextFloat()
    private fun play(key: String, volume: Float, rate: Float = 1f, priority: Int = 1) = Sfx.playEx(PREFIX + key, volume, rate, priority)

    /** La [n]-ième lettre du mot : une note plus haut que la précédente. */
    fun touch(n: Int) { play("touch_${n.coerceIn(1, 8)}", 0.62f, 1f, 2) }
    fun undo(n: Int) { play("touch_${n.coerceIn(1, 8)}", 0.34f, 0.94f, 1) }
    fun refuse() { play("touch_1", 0.42f, 0.70f, 1); play("land", 0.22f, 0.8f, 0) }
    /** BrainRot croque un mot de [n] lettres : l'orchestre répond à la hauteur du mot. */
    fun bite(n: Int) { play(if (n <= 4) "short" else if (n <= 6) "long" else "huge", 0.85f, 1f, 3) }
    fun chew() { play("chew", 0.42f, near(), 1) }
    fun land(n: Int) { play("land", if (n > 12) 0.75f else 0.55f, near(), 1) }
    fun ember() { play("ember", 0.60f, near(), 2) }
    fun burn() { play("burn", 0.50f, near(), 1) }
    fun ice() { play("ice", 0.72f, 1f, 2) }
    fun frost() { play("ice", 0.34f, 1.35f, 1) }
    fun level() { play("level", 0.85f, 1f, 3) }
    fun over() { play("over", 0.80f, 1f, 3) }
    /** Le danger gronde tant que la braise est tout en bas. */
    fun danger(on: Boolean) { if (on && alarm == 0) alarm = Sfx.playEx(PREFIX + "danger", 0.26f, 1f, 2, loop = true) else if (!on) hush() }
    fun hush() { if (alarm != 0) Sfx.stopStream(alarm); alarm = 0 }
}
