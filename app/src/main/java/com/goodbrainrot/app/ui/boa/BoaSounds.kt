package com.goodbrainrot.app.ui.boa

import android.content.Context
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.audio.BrainRotSfx
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine

/** Les sons du boa : rien que des sons que l'appli a déjà. */
internal object BoaSounds {
    fun load() { Sfx.prefer("gz_chew", "gz_splat", "br_fart", "rl_wood", "gz_bamboo", "vv_thud", "gt_leaf", "bt_hop", "rl_fruit"); SoundEngine.warmJingles() }
    /** [n] : fruits d'affilée ; la gamme monte avec eux. */
    fun bite(context: Context, n: Int) { Sfx.play("gz_chew", 1f, 0.92f + 0.1f * Math.random().toFloat()); Sfx.play("rl_fruit_" + (1 + n % 3), 0.55f, 0.95f); SoundEngine.playXylo(SCALE[(n - 1).coerceIn(0, SCALE.size - 1)], 340, 0.40f); Haptics.tap(context) }
    fun play(context: Context, e: BoaSim.Ev) { when (e) {
        BoaSim.Ev.FART -> BrainRotSfx.fart()
        BoaSim.Ev.BONK -> { Sfx.play("gz_bamboo", 0.9f, 0.85f); Sfx.play("vv_thud", 0.6f, 1.1f); Haptics.tap(context) }
        BoaSim.Ev.HOP -> Sfx.play("bt_hop", 0.6f, 0.9f)
        BoaSim.Ev.KNOT -> { Sfx.play("vv_thud", 0.9f, 0.9f); Sfx.play("rl_wood_2", 0.8f, 0.8f); Haptics.tap(context) }
        else -> Unit
    } }
    private val SCALE = doubleArrayOf(523.25, 587.33, 659.26, 783.99, 880.0, 1046.5, 1174.66, 1318.51, 1567.98)
}
