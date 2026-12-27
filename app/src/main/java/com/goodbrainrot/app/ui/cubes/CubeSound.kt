package com.goodbrainrot.app.ui.cubes

import android.os.SystemClock
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SfxVoices
import com.goodbrainrot.app.audio.SoundEngine
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.random.Random

/** La banque de sons du jeu ([CubeMix], sfx_cu_*.ogg) à la place des sons empruntés aux autres jeux. */
internal const val CUBE_SOUNDS_NEW = false

/** Les sons de Cubidou (l'ancienne banque : tous déjà dans l'appli) : chaque matière a le sien, et plus on construit haut, plus la note monte. */
internal object CubeSound {
    private val pool by lazy { Executors.newSingleThreadExecutor { r -> Thread(r, "cube-sound").apply { isDaemon = true } } }
    private val last = HashMap<String, Long>()
    private val SCALE = doubleArrayOf(523.25, 587.33, 659.26, 783.99, 880.0, 1046.5, 1174.66, 1318.51, 1567.98, 1760.0)
    private fun run(block: () -> Unit) { try { pool.execute { try { block() } catch (_: Exception) {} } } catch (_: Exception) {} }
    private fun gap(key: String, ms: Long): Boolean { val now = SystemClock.uptimeMillis(); if (now - (last[key] ?: 0L) < ms) return false; last[key] = now; return true }
    private fun bank(base: String, n: Int, vol: Float, rate: Float) { val v = Random.nextInt(n); Sfx.playEx(if (v == 0) base else "${base}_${v + 1}", vol, rate, 1) }

    // ---- la nouvelle banque
    private val mix by lazy { CubeMix(SfxVoices) }
    private val queued = AtomicBoolean(); private var seen: CubeBaked? = null; private var falls = 0
    /** Nouvelle banque : [now] se dit avec l'heure du doigt, l'ancienne se joue comme avant. */
    private inline fun either(crossinline now: CubeMix.(Long) -> Unit, crossinline old: () -> Unit) { if (CUBE_SOUNDS_NEW) { val t = SystemClock.uptimeMillis(); run { mix.now(t) } } else run { old() } }
    /** Chaque image, tant qu'on joue : la cascade s'entend selon ce qui tombe vraiment dans [b]. */
    fun frame(b: CubeBaked?) {
        if (!CUBE_SOUNDS_NEW) return
        if (b !== seen) { seen = b; falls = b?.flow?.fall?.count { it } ?: 0 }
        if (!queued.compareAndSet(false, true)) return
        val t = SystemClock.uptimeMillis(); val n = falls; run { queued.set(false); mix.frame(t, CubeMix.stream(n)) }
    }
    /** On quitte l'île : l'eau se tait. */
    fun quiet() { if (CUBE_SOUNDS_NEW) run { mix.quiet() } }

    fun prepare() { if (CUBE_SOUNDS_NEW) { Sfx.prefer(CubeMix.PREFIX); return }; Sfx.prefer("gz_bamboo", "gz_tick", "gz_swish", "gt_leaf", "vv_thud", "vv_land"); run { SoundEngine.warmJingles() } }

    fun place(k: Cube, level: Int, plan: Boolean) = either({ place(it, k, if (plan) 0 else level) }) {
        if (!gap("place", 45)) return@either
        SoundEngine.playXylo(SCALE[(level - 1).coerceIn(0, 9)], 260, 0.26f)
        when (k) {
            Cube.WOOD, Cube.DOOR, Cube.FENCE -> bank("gz_bamboo", 4, 0.8f, 1f)
            Cube.STONE, Cube.BRICK, Cube.ROCK, Cube.ROOF -> Sfx.playEx("vv_thud", 0.55f, 1.35f, 1)
            Cube.GRASS, Cube.EARTH, Cube.SAND, Cube.SNOW, Cube.TREE, Cube.FIR, Cube.FLOWER -> bank("gt_leaf", 5, 0.8f, 1.1f)
            Cube.WATER -> SoundEngine.playSplash()
            Cube.LAMP, Cube.GLASS -> SoundEngine.playXylo(2093.0, 420, 0.22f)
            else -> SoundEngine.playBubblePop()
        }
    }
    fun remove(k: Cube) = either({ remove(it, k) }) { if (gap("remove", 45)) { Sfx.playEx("gz_swish", 0.4f, 1.3f, 0); SoundEngine.playBubblePop() } }
    fun undo(back: Boolean) = either({ undo(it, back) }) { if (gap("undo", 45)) SoundEngine.playUndo() }
    fun tock() = either({ nope(it) }) { if (gap("tock", 90)) Sfx.playEx("gz_tick", 0.5f, 0.75f, 0) }
    fun door(open: Boolean) = either({ door(it, open) }) { bank("gz_bamboo", 4, 0.6f, if (open) 1.25f else 0.9f) }
    fun step(k: Cube) = either({ step(it, k) }) { if (gap("step", 120)) when (k) { Cube.WOOD -> bank("gz_bamboo", 4, 0.20f, 1.3f); Cube.GRASS, Cube.SAND, Cube.SNOW, Cube.EARTH -> bank("gt_leaf", 5, 0.22f, 1.25f); else -> Sfx.playEx("gz_tick", 0.20f, 1.1f, 0) } }
    fun hop() = either({ hop(it) }) { if (gap("hop", 160)) SoundEngine.playJump() }
    fun land() = either({ land(it) }) { if (gap("land", 160)) Sfx.playEx("vv_land", 0.35f, 1.3f, 0) }
    fun splash() = either({ splash(it) }) { if (gap("splash", 700)) SoundEngine.playSplash() }
    fun count(n: Int) = either({ count(it, n) }) { SoundEngine.playXylo(SCALE[(n - 1).coerceIn(0, 9)], 320, 0.34f) }
    /** Un bon cube du plan (l'ancienne banque n'en dit rien). */
    fun fits(filled: Int) = either({ fits(it, filled) }) {}
    fun good() = either({ good(it) }) { SoundEngine.playChime() }
    fun win() = either({ win(it) }) { SoundEngine.playVictory() }
    fun night(on: Boolean) = either({ night(it, on) }) { SoundEngine.playXylo(if (on) 659.26 else 1046.5, 380, 0.26f) }
    fun ui() = either({ ui(it) }) { SoundEngine.playUi() }
}
