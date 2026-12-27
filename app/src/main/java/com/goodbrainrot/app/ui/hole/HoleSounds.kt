package com.goodbrainrot.app.ui.hole

import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.ui.ball.BallSounds
import kotlin.random.Random

/**
 * Ce qu'on entend quand le trou avale : un tintement au bord puis un petit choc au fond, la terre qui glisse, ou un gros
 * morceau qui craque et roule dans le puits. De vrais enregistrements, montés par scripts/make_hole_sounds.py.
 */
internal object HoleSounds {
    const val PREFIX = "ho_"
    enum class Weight(val key: String, val takes: Int, val volume: Float) { SMALL("small", 3, 0.52f), MID("mid", 3, 0.66f), BIG("big", 3, 0.80f) }

    /** Ce qui pèse lourd sans être un bâtiment, et ce qui est léger dans une famille de choses moyennes. */
    private val HEAVY = setOf("car", "police", "ambulance", "bus", "firetruck", "truck", "tractor", "helicopter", "tree", "roundtree", "fir", "palm")
    private val LIGHT = setOf("die", "pencil", "block", "heart", "mouse", "snail", "duckling")
    private val MID = setOf("wood", "plush", "metal", "bounce")
    private var last = 0; private var lastBig = 0L; private var wobble = 0

    fun weight(id: String): Weight { val f = BallSounds.family(id); return when { f == "big" || id in HEAVY -> Weight.BIG; id in LIGHT -> Weight.SMALL; f in MID || f in BallSounds.SOLO || id == "pumpkin" -> Weight.MID; else -> Weight.SMALL } }
    fun keys(): List<String> = Weight.entries.flatMap { w -> (1..w.takes).map { "$PREFIX${w.key}_$it" } } + listOf("wobble_1", "wobble_2", "grow", "fall", "back").map { PREFIX + it }

    fun load() { lastBig = 0L; Sfx.prefer(PREFIX) }

    /** Un objet tombe. Deux gros morceaux coup sur coup : le second se fait plus discret, sinon tout se mélange. */
    fun swallow(id: String, now: Long) {
        var w = weight(id); if (w == Weight.BIG) { if (now - lastBig < 350) w = Weight.MID else lastBig = now }
        // jamais deux fois de suite la même prise
        var n = 1 + Random.nextInt(w.takes); if (n == last) n = n % w.takes + 1; last = n
        Sfx.playEx("$PREFIX${w.key}_$n", w.volume, 0.94f + 0.12f * Random.nextFloat())
    }
    /** Trop grand : il grince et retombe sur son pied. */
    fun wobble() { wobble = 3 - wobble.coerceAtLeast(1); Sfx.playEx("${PREFIX}wobble_$wobble", 0.75f, 0.96f + 0.08f * Random.nextFloat()) }
    fun grow() = whole("grow"); fun fall() = whole("fall"); fun back() = whole("back")
    private fun whole(name: String) { Sfx.playEx(PREFIX + name, 0.90f, priority = 3) }
}
