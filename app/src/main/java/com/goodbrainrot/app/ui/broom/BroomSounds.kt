package com.goodbrainrot.app.ui.broom

import android.content.Context
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine

/** Les sons du vol : pour l'instant, ceux que l'appli a déjà (les sons du balai attendent d'être écoutés). */
internal object BroomSounds {
    private var step = 0; private var lastStar = 0L
    fun load() { Sfx.prefer("rl_paper", "vv_thud", "vv_star", "bt_hop", "gz_swish", "vv_applause", "rl_glass"); SoundEngine.warmJingles() }
    /** Les étoiles d'une même traîne montent la gamme. */
    fun star(now: Long) { step = if (now - lastStar < 900) (step + 1).coerceAtMost(14) else 0; lastStar = now; SoundEngine.playXylo(SCALE[step % 5] * (1 shl (step / 5)), 320, 0.42f) }
    fun play(context: Context, e: BroomFlight.Ev, place: Int) {
        when (e) {
            BroomFlight.Ev.BUMP -> { Sfx.play(HIT[place], 0.9f, 0.95f); Sfx.play("vv_thud", 0.55f, 1.15f); Haptics.tap(context) }
            BroomFlight.Ev.SAVED -> { SoundEngine.playBubblePop(); Sfx.play(HIT[place], 0.6f, 1f); Haptics.tap(context) }
            BroomFlight.Ev.SMASH -> { Sfx.play(HIT[place], 1f, 0.85f); Sfx.play("bt_hop", 0.7f, 0.8f) }
            BroomFlight.Ev.RIGHT -> { SoundEngine.playMagic(); Haptics.success(context) }
            BroomFlight.Ev.PLACE -> SoundEngine.playWhoosh()
            BroomFlight.Ev.SURPRISE -> SoundEngine.playChime()
            BroomFlight.Ev.RECORD -> { SoundEngine.playVvSuccess(); Haptics.success(context) }
            BroomFlight.Ev.HOME -> Sfx.play("vv_applause", 0.55f, 1f)
            else -> Unit
        }
    }
    private val HIT = arrayOf("rl_paper_1", "rl_wood_2", "rl_metal_1", "rl_leaf_2", "rl_wood_3"); private val SCALE = doubleArrayOf(523.25, 587.33, 659.26, 783.99, 880.0)
}
