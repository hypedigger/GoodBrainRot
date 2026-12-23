package com.goodbrainrot.app.ui.sling

import android.os.SystemClock
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import java.util.concurrent.Executors
import kotlin.random.Random

/**
 * Les bruits du lance-pastèque : rien que des sons déjà dans l'appli. Tout part d'un fil à part : préparer un son ne fait
 * jamais attendre l'image. Chaque famille a son écart minimal : trente cubes qui tombent ne font pas trente bruits d'un coup.
 */
internal object SlingSound {
    private val pool by lazy { Executors.newSingleThreadExecutor { r -> Thread(r, "sling-sound").apply { isDaemon = true } } }
    private val last = HashMap<String, Long>()
    private val variant = HashMap<String, Int>()

    private fun run(block: () -> Unit) { try { pool.execute { try { block() } catch (_: Exception) {} } } catch (_: Exception) {} }

    private fun gap(key: String, ms: Long): Boolean {
        val now = SystemClock.uptimeMillis()
        if (now - (last[key] ?: 0L) < ms) return false
        last[key] = now; return true
    }

    /** Une des [n] variantes d'un son, jamais deux fois la même de suite. */
    private fun bank(base: String, n: Int, vol: Float, rate: Float, priority: Int = 1) {
        var v = Random.nextInt(n)
        if (v == variant[base]) v = (v + 1) % n
        variant[base] = v
        Sfx.playEx(if (v == 0) base else "${base}_${v + 1}", vol.coerceIn(0f, 1f), rate, priority)
    }

    fun prepare() { Sfx.prefer("gz_", "vv_thud", "vv_land", "gt_axe", "gt_mini"); run { SoundEngine.warmJingles() } }

    fun stretch(p: Float) = run { Sfx.playEx("gz_tick", 0.25f + 0.25f * p, 0.7f + 0.8f * p, 0) }
    fun launch(p: Float) = run { bank("gz_launch", 4, 0.9f, 0.85f + 0.3f * p, 2); bank("gz_swish", 5, 0.5f, 0.8f, 0) }

    fun hit(mat: Int, k: Float) = run {
        when (mat) {
            Mat.JELLY -> if (gap("jelly", 70)) SoundEngine.playBubbleHit(Random.nextInt(1, 7))
            Mat.ICE -> if (gap("ice", 45)) SoundEngine.playXylo(1500.0 + 900.0 * Random.nextDouble(), 110, 0.12f + 0.3f * k)
            Mat.BALLOON -> if (gap("balloon", 90)) Sfx.playEx("vv_land", 0.25f + 0.3f * k, 1.5f, 0)
            else -> if (gap("wood", 28)) {
                bank("gz_bamboo", 4, 0.16f + 0.75f * k, 0.72f + 0.5f * Random.nextFloat(), 1)
                if (k > 0.45f && gap("thud", 120)) Sfx.playEx("vv_thud", 0.35f + 0.4f * k, 0.9f + 0.2f * Random.nextFloat(), 1)
            }
        }
    }

    fun splat(k: Float) = run { if (gap("splat", 60)) bank("gz_splat", 5, 0.5f + 0.5f * k, 0.8f + 0.3f * Random.nextFloat(), 2) }
    fun shatter() = run { if (gap("shatter", 40)) { SoundEngine.playXylo(2100.0 + 700.0 * Random.nextDouble(), 160, 0.4f); SoundEngine.playXylo(3100.0 + 600.0 * Random.nextDouble(), 120, 0.25f) } }
    fun pop() = run { if (gap("pop", 35)) SoundEngine.playBubblePop() }
    fun burst() = run { bank("gz_splat", 5, 1f, 0.7f, 3); Sfx.playEx("vv_thud", 0.9f, 0.75f, 2); bank("gt_axe_swing", 3, 0.7f, 0.8f, 1) }
    fun split() = run { for (i in 0 until 4) { SoundEngine.playBubblePopRising(i * 2); Thread.sleep(38) } }
    fun drill() = run { bank("gt_mini_cut", 3, 0.7f, 1.1f, 2) }
    fun turn() = run { bank("gt_axe_swing", 3, 0.9f, 1.15f, 2) }
    fun boing(k: Float) = run { if (gap("boing", 60)) bank("gz_bamboo", 4, 0.6f + 0.4f * k, 0.55f, 2) }
    fun slowmo() = run { bank("gz_slowmo", 2, 0.75f, 1f, 3) }
    fun ground(k: Float) = run { if (gap("ground", 45)) Sfx.playEx("vv_land", 0.2f + 0.5f * k, 0.8f + 0.4f * Random.nextFloat(), 0) }

    /** Le [n]-ième cube compté : une note de plus en plus haute. */
    fun count(n: Int, soft: Boolean) = run {
        val scale = doubleArrayOf(523.25, 587.33, 659.26, 783.99, 880.0)
        val i = (n - 1) % 15
        SoundEngine.playXylo(scale[i % 5] * (1 shl (i / 5)), 260, if (soft) 0.22f else 0.42f)
    }
    fun party() = run { SoundEngine.playMagic() }
    fun win() = run { SoundEngine.playVictory() }
    fun tap() = run { SoundEngine.playUi() }
}
