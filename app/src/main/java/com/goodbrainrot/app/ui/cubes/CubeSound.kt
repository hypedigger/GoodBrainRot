package com.goodbrainrot.app.ui.cubes

import android.os.SystemClock
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import java.util.concurrent.Executors
import kotlin.random.Random

/** Les sons de Cubidou (tous déjà dans l'appli) : chaque matière a le sien, et plus on construit haut, plus la note monte. */
internal object CubeSound {
    private val pool by lazy { Executors.newSingleThreadExecutor { r -> Thread(r, "cube-sound").apply { isDaemon = true } } }
    private val last = HashMap<String, Long>()
    private val SCALE = doubleArrayOf(523.25, 587.33, 659.26, 783.99, 880.0, 1046.5, 1174.66, 1318.51, 1567.98, 1760.0)
    private fun run(block: () -> Unit) { try { pool.execute { try { block() } catch (_: Exception) {} } } catch (_: Exception) {} }
    private fun gap(key: String, ms: Long): Boolean { val now = SystemClock.uptimeMillis(); if (now - (last[key] ?: 0L) < ms) return false; last[key] = now; return true }
    private fun bank(base: String, n: Int, vol: Float, rate: Float) { val v = Random.nextInt(n); Sfx.playEx(if (v == 0) base else "${base}_${v + 1}", vol, rate, 1) }
    fun prepare() { Sfx.prefer("gz_bamboo", "gz_tick", "gz_swish", "gt_leaf", "vv_thud", "vv_land"); run { SoundEngine.warmJingles() } }

    fun place(k: Cube, level: Int) = run {
        if (!gap("place", 45)) return@run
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
    fun remove() = run { if (gap("remove", 45)) { Sfx.playEx("gz_swish", 0.4f, 1.3f, 0); SoundEngine.playBubblePop() } }
    fun undo() = run { if (gap("undo", 45)) SoundEngine.playUndo() }
    fun tock() = run { if (gap("tock", 90)) Sfx.playEx("gz_tick", 0.5f, 0.75f, 0) }
    fun door(open: Boolean) = run { bank("gz_bamboo", 4, 0.6f, if (open) 1.25f else 0.9f) }
    fun step(k: Cube) = run { if (gap("step", 120)) when (k) { Cube.WOOD -> bank("gz_bamboo", 4, 0.20f, 1.3f); Cube.GRASS, Cube.SAND, Cube.SNOW, Cube.EARTH -> bank("gt_leaf", 5, 0.22f, 1.25f); else -> Sfx.playEx("gz_tick", 0.20f, 1.1f, 0) } }
    fun hop() = run { if (gap("hop", 160)) SoundEngine.playJump() }
    fun land() = run { if (gap("land", 160)) Sfx.playEx("vv_land", 0.35f, 1.3f, 0) }
    fun splash() = run { if (gap("splash", 700)) SoundEngine.playSplash() }
    fun count(n: Int) = run { SoundEngine.playXylo(SCALE[(n - 1).coerceIn(0, 9)], 320, 0.34f) }
    fun good() = run { SoundEngine.playChime() }
    fun win() = run { SoundEngine.playVictory() }
    fun night(on: Boolean) = run { SoundEngine.playXylo(if (on) 659.26 else 1046.5, 380, 0.26f) }
    fun ui() = run { SoundEngine.playUi() }
}
