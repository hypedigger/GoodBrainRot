package com.goodbrainrot.app.ui.pegs

import android.annotation.SuppressLint
import android.content.Context
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import kotlin.math.min

/** Les notes du jeu de perles (scripts/make_peg_sounds.py) : chaque perle touchée dans le même tir joue une note plus haut. */
internal object PegSounds {
    const val PREFIX = "pg_"
    private var world = ""
    @SuppressLint("DiscouragedApi")
    fun load(w: PegWorld) { world = w.key; Sfx.prefer(PREFIX + w.key) }
    private fun play(k: String, v: Float, rate: Float = 1f, priority: Int = 1) { if (android.util.Log.isLoggable("PegSounds", android.util.Log.DEBUG)) android.util.Log.d("PegSounds", "$k $v"); if (!SoundEngine.muted && !SoundEngine.appPaused) Sfx.playEx("$PREFIX${world}_$k", v, rate, priority, false) }
    private fun two(n: Int) = n.coerceIn(0, TOP).toString().padStart(2, '0')
    /** Après la dernière note, on danse en haut de la gamme au lieu d'y rester bloqué. */
    fun rung(n: Int): Int = if (n <= TOP) n.coerceAtLeast(0) else TOP - DANCE[(n - TOP - 1) % DANCE.size]
    private val DANCE = intArrayOf(2, 1, 3, 0, 2, 4, 1, 0)
    fun start() = play("g07", 0.8f, 1f, 2)
    fun hear(e: Event, context: Context, buzz: () -> Unit) {
        when (e.hit) {
            Hit.SHOT -> play("shot", 0.7f, 1f, 2)
            Hit.PEG -> play("n" + two(rung(e.rank)), 0.62f + 0.25f * min(1f, e.force / 8f))
            Hit.GOAL -> play("g" + two(rung(e.rank)), 0.9f, 1f, 2)
            Hit.POWER, Hit.SPLIT -> { play("g" + two(rung(e.rank)), 0.9f, 1f, 2); play("g" + two(rung(e.rank + 2)), 0.5f); buzz() }
            Hit.GOLD -> { play("g" + two(rung(e.rank)), 0.9f, 1f, 2); play("g" + two(rung(e.rank + 3)), 0.6f) }
            Hit.BASKET -> { play("g04", 0.85f, 1f, 2); play("g06", 0.7f); play("g08", 0.6f); buzz() }
            Hit.WALL, Hit.LOST, Hit.CLEARED -> Unit
            Hit.LAST -> { play("end", 1f, 1f, 3); buzz() }
        }
    }
    fun hush() = Unit
    private const val TOP = 13
}
