package com.goodbrainrot.app.ui.run

import android.content.Context
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine

/** Les sons de la course ; le dinosaure a les siens (sfx_rn_*, scripts/make_run_sounds.py), choisis à l'oreille avec le propriétaire. */
internal object RunSounds {
    private var step = 0; private var last = 0L; private var take = 0; private var voice = 0L
    fun load() { Sfx.prefer("rn_", "mi_nugget", "bt_hop", "gz_swish", "vv_thud", "rl_wood", "powerup"); SoundEngine.warmJingles() }
    /** Un son du dinosaure, jamais deux fois de suite à la même hauteur ; faux : il n'est pas encore prêt. */
    private fun real(name: String, volume: Float, rate: Float = 1f): Boolean { take++; return Sfx.play("rn_$name", volume, rate * (0.94f + 0.03f * (take * 3 % 5))) }
    fun play(context: Context, c: Cue, now: Long) { when (c) {
        Cue.NUGGET -> { step = if (now - last < 1100) (step + 1).coerceAtMost(14) else 0; last = now; SoundEngine.playXylo(SCALE[step % 5] * (1 shl (step / 5)), 300, 0.40f) }
        Cue.JUMP -> Sfx.play("bt_hop", 0.7f, 1.05f); Cue.LAND -> Sfx.play("rl_wood_3", 0.55f, 0.9f); Cue.SLIDE -> Sfx.play("gz_swish_2", 0.8f, 0.85f); Cue.LANE -> Sfx.play("gz_swish", 0.35f, 1.2f); Cue.TURN -> Sfx.play("gz_swish_3", 0.8f, 0.9f)
        Cue.HIT, Cue.FALL, Cue.CAUGHT -> { if (!real("smash", 0.7f, 1.1f)) Sfx.play("rl_wood_2", 1f, 0.8f); Sfx.play("vv_thud", 0.9f, 0.9f); Haptics.tap(context) }
        Cue.MULT -> SoundEngine.playXylo(1046.5, 420, 0.45f)
        Cue.POWER -> Sfx.play("powerup", 0.7f); Cue.OFF -> Sfx.play("bt_hop", 0.7f, 0.9f)
        Cue.RIDE -> if (!real("roar", 0.9f, 1.05f)) Sfx.play("vv_thud", 0.9f, 0.7f)
        Cue.CLANG -> { if (!real("clang", 1f)) Sfx.play("rl_metal_2", 1f, 0.9f); Haptics.tap(context) }
        Cue.SMASH -> { if (!real("smash", 1f)) { Sfx.play("debris", 0.8f); Sfx.play("rl_wood_1", 0.9f, 0.85f) }; Haptics.tap(context) }
        Cue.GULP, Cue.HOME -> if (!real("growl", 0.8f)) Sfx.play("rl_plush_1", 0.7f, 0.8f)
        Cue.LICK -> if (!real("lick", 1f)) Sfx.play("gz_splat_2", 0.9f, 0.75f)
        // sa voix : jamais deux cris l'un sur l'autre
        Cue.ROAR -> if (now - voice > 5000L && real("roar", 0.75f)) voice = now
        Cue.GROWL, Cue.NEAR -> if (now - voice > 2500L && (if (take % 4 == 3) real("snort", 0.7f) else real("growl", 0.7f))) voice = now
        Cue.STEP -> if (!real("step", 0.5f)) Sfx.play("vv_thud", 0.30f, 0.52f) } }
    private val SCALE = doubleArrayOf(523.25, 587.33, 659.26, 783.99, 880.0)
}
