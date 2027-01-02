package com.goodbrainrot.app.ui.broom

import android.content.Context
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine

/** Les sons du vol : le vent, le balai et la surprise de chaque lieu (scripts/make_broom_sounds.py), sur les chocs que l'appli a déjà. */
internal object BroomSounds {
    private var step = 0; private var lastStar = 0L
    fun load() { Sfx.prefer("bv_", "rl_paper", "vv_thud", "vv_star", "bt_hop", "gz_swish", "vv_applause", "rl_glass"); SoundEngine.warmJingles() }
    /** Les étoiles d'une même traîne montent la gamme. */
    fun star(now: Long) { step = if (now - lastStar < 900) (step + 1).coerceAtMost(14) else 0; lastStar = now; SoundEngine.playXylo(SCALE[step % 5] * (1 shl (step / 5)), 320, 0.42f) }
    fun play(context: Context, e: BroomFlight.Ev, place: Int) {
        when (e) {
            BroomFlight.Ev.BUMP -> { Sfx.play(HIT[place], 0.9f, 0.95f); Sfx.play("bv_bump", 0.9f, 1f); Haptics.tap(context) }
            BroomFlight.Ev.SMASH -> { Sfx.play(HIT[place], 1f, 0.85f); if (place == 0) Sfx.play("bv_pages", 1f, 1f) else Sfx.play("bt_hop", 0.7f, 0.8f); Haptics.tap(context) }
            BroomFlight.Ev.GRAZE -> { Sfx.play(HIT[place], 0.55f, 1.1f); Haptics.tap(context) }
            BroomFlight.Ev.POP -> { Sfx.play(HIT[place], 0.8f, 1f); Sfx.play("bv_shield", 1f, 1.5f); Haptics.tap(context) }
            BroomFlight.Ev.CROSS -> Sfx.play("bv_rise", 0.55f, 0.7f)
            BroomFlight.Ev.BOLT -> { Sfx.play("bv_spell", 0.8f, 1.6f); Sfx.play(HIT[place], 1f, 0.85f); if (place == 0) Sfx.play("bv_pages", 1f, 1f); Haptics.tap(context) }
            BroomFlight.Ev.FADE -> Sfx.play("bv_fizzle", 0.7f, 1f)
            BroomFlight.Ev.ARCHES -> Sfx.play("bv_arches", 0.9f, 1f)
            BroomFlight.Ev.PLACE -> SoundEngine.playWhoosh()
            BroomFlight.Ev.SURPRISE -> Sfx.play(SURPRISE[place], 1f, 1f)
            BroomFlight.Ev.RECORD -> { SoundEngine.playVvSuccess(); Haptics.success(context) }
            BroomFlight.Ev.HOME -> Sfx.play("vv_applause", 0.55f, 1f)
            else -> Unit
        }
    }
    /** Un pouvoir : le même carillon, puis sa couleur à lui. */
    fun power(context: Context, s: Spell) { Sfx.play("bv_spell", 1f, 1f); when (s) { Spell.SHOWER -> Sfx.play("bv_rise", 1f, 1.2f); Spell.BUBBLE -> Sfx.play("bv_shield", 1f, 1f); Spell.TINY -> Sfx.play("bv_shield", 0.9f, 1.5f); Spell.GHOST -> { SoundEngine.playWhoosh(); Sfx.play("bv_rise", 0.9f, 0.75f) }; Spell.WAND -> Sfx.play("bv_shield", 1f, 0.8f) }; Haptics.success(context) }
    /** Le vent du vol : à appeler dix fois par seconde environ ; [up] : le balai monte. */
    private var wind = 0; private var up = false; private var lastRise = 0L
    fun wind(now: Long, up: Boolean) {
        if (wind == 0) wind = Sfx.playEx("bv_wind", 0.55f, 1f, priority = 2, loop = true) else Sfx.resumeStream(wind)
        Sfx.setStreamRate(wind, if (up) 1.08f else 1f); Sfx.setStreamVolume(wind, if (SoundEngine.muted) 0f else if (up) 0.75f else 0.55f)
        if (up && !this.up && now - lastRise > 700L) { lastRise = now; Sfx.play("bv_rise", 0.6f, 0.94f + 0.12f * Math.random().toFloat()) }; this.up = up
    }
    fun calm() { Sfx.stopStream(wind); wind = 0; up = false }
    private val SURPRISE = arrayOf("bv_bird", "bv_stairs", "bv_cauldron", "bv_forest", "bv_whale")
    private val HIT = arrayOf("rl_paper_1", "rl_wood_2", "rl_metal_1", "rl_leaf_2", "rl_wood_3"); private val SCALE = doubleArrayOf(523.25, 587.33, 659.26, 783.99, 880.0)
}
