package com.goodbrainrot.app.ui.boa

import android.content.Context
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.audio.BrainRotSfx
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.ui.ZombieState

/** Les sons du boa : les siens (sfx_bo_*, scripts/make_boa_sounds.py : le sable, la langue, le fruit avalé), choisis à l'oreille avec le propriétaire, et des sons que l'appli a déjà. */
internal object BoaSounds {
    fun load() { Sfx.prefer("bo_", "gz_chew", "gz_splat", "br_fart", "rl_wood", "gz_bamboo", "vv_thud", "gt_leaf", "bt_hop", "rl_fruit"); Sfx.ready("sl_swoosh_1"); SoundEngine.warmJingles() }
    /** L'affiche du départ : la langue lance le kaki, la mâchoire claque, il avale, et il nous gobe. */
    val SWALLOW: List<Pair<Float, () -> Unit>> = listOf(0f to { Sfx.play("bo_tongue", 0.8f, 1f) }, 0.06f to { Sfx.play("bt_hop", 0.6f, 0.9f) }, 0.50f to { Sfx.play("gz_chew", 1f, 0.9f) }, 1.02f to { Sfx.play("bo_gulp", 1f, 0.95f) }, 1.30f to { Sfx.play("sl_swoosh_1", 0.55f, 0.7f) })
    private var glide = 0; private var level = 0f
    /** Le corps qui glisse sur le sable, tant qu'il avance ; [force] : 0 à l'arrêt, 1 en pleine course. À appeler à chaque image. */
    fun slide(force: Float) {
        val want = if (SoundEngine.muted || SoundEngine.appPaused) 0f else 0.75f * force.coerceIn(0f, 1f)
        level += (want - level) * 0.12f
        if (want == 0f && level < 0.02f) { hush(); return }
        if (glide == 0) glide = Sfx.loop("bo_glide", level.coerceAtLeast(0.01f)) else Sfx.setStreamVolume(glide, level)
    }
    fun hush() { Sfx.stopStream(glide); glide = 0; level = 0f }
    /** [n] : fruits d'affilée ; la gamme monte avec eux. */
    fun bite(context: Context, n: Int) { Sfx.play("gz_chew", 1f, 0.92f + 0.1f * Math.random().toFloat()); Sfx.play("rl_fruit_" + (1 + n % 3), 0.55f, 0.95f); SoundEngine.playXylo(SCALE[(n - 1).coerceIn(0, SCALE.size - 1)], 340, 0.40f); Haptics.tap(context) }
    fun play(context: Context, e: BoaSim.Ev) { when (e) {
        BoaSim.Ev.FART -> if (ZombieState.active.value) BrainRotSfx.fart()
        BoaSim.Ev.BONK -> { Sfx.play("gz_bamboo", 0.9f, 0.85f); Sfx.play("vv_thud", 0.6f, 1.1f); Haptics.tap(context) }
        BoaSim.Ev.GULP -> Sfx.play("bo_gulp", 1f, 0.94f + 0.12f * Math.random().toFloat())
        BoaSim.Ev.TONGUE -> Sfx.play("bo_tongue", 0.6f, 0.94f + 0.12f * Math.random().toFloat())
        BoaSim.Ev.HOP -> Sfx.play("bt_hop", 0.6f, 0.9f)
        BoaSim.Ev.KNOT -> { Sfx.play("vv_thud", 0.9f, 0.9f); Sfx.play("rl_wood_2", 0.8f, 0.8f); Haptics.tap(context) }
        // le portail s'ouvre : le bois, puis deux notes ; il le franchit : le souffle d'air de la maison
        BoaSim.Ev.GATE -> { Sfx.play("rl_wood_2", 0.8f, 0.72f); SoundEngine.playXylo(783.99, 420, 0.40f); SoundEngine.playXylo(1046.5, 620, 0.40f); Haptics.tap(context) }
        BoaSim.Ev.LEFT -> Sfx.play("sl_swoosh_1", 0.55f, 0.8f)
        else -> Unit
    } }
    private val SCALE = doubleArrayOf(523.25, 587.33, 659.26, 783.99, 880.0, 1046.5, 1174.66, 1318.51, 1567.98)
}
