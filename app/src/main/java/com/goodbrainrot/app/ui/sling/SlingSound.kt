package com.goodbrainrot.app.ui.sling

import android.os.SystemClock
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.random.Random

/** La banque de sons du jeu ([SlingMix], sfx_sl_*.ogg) à la place des sons empruntés aux autres jeux. */
internal const val SLING_SOUNDS_NEW = false

/**
 * Les bruits du lance-pastèque. Tout part d'un fil à part : préparer un son ne fait
 * jamais attendre l'image. Chaque famille a son écart minimal : trente cubes qui tombent ne font pas trente bruits d'un coup.
 */
internal object SlingSound {
    private val pool by lazy { Executors.newSingleThreadExecutor { r -> Thread(r, "sling-sound").apply { isDaemon = true } } }
    private val last = HashMap<String, Long>()
    private val variant = HashMap<String, Int>()

    private fun run(block: () -> Unit) { try { pool.execute { try { block() } catch (_: Exception) {} } } catch (_: Exception) {} }

    // ---- la nouvelle banque
    private val mix by lazy { SlingMix(object : SlingVoices {
        override fun play(key: String, volume: Float, rate: Float, priority: Int, loop: Boolean) = Sfx.playEx(key, volume, rate, priority, loop)
        override fun set(id: Int, volume: Float, rate: Float) { Sfx.setStreamVolume(id, volume); Sfx.setStreamRate(id, rate) }
        override fun stop(id: Int) = Sfx.stopStream(id)
    }) }
    private val scene = SlingScene(); private val queued = AtomicBoolean()
    /** Nouvelle banque : [now] se dit avec l'heure de l'image, l'ancienne se joue comme avant. */
    private inline fun either(crossinline now: SlingMix.(Long) -> Unit, crossinline old: () -> Unit) {
        if (SLING_SOUNDS_NEW) { val t = SystemClock.uptimeMillis(); run { mix.now(t) } } else run { old() }
    }
    /** Chaque image (fil de rendu) : une seule à la fois en attente, l'image n'attend jamais le son. */
    fun frame(s: SlingScene) {
        if (!SLING_SOUNDS_NEW || !queued.compareAndSet(false, true)) return
        val t = SystemClock.uptimeMillis()
        synchronized(scene) { scene.copyFrom(s) }
        run { queued.set(false); synchronized(scene) { mix.frame(t, scene) } }
    }
    /** Plus rien ne sonne : pause, sortie, arrière-plan. */
    fun hush() { if (SLING_SOUNDS_NEW) run { mix.hush() } }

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

    fun prepare() { if (SLING_SOUNDS_NEW) Sfx.prefer(SlingMix.PREFIX) else Sfx.prefer("gz_", "vv_thud", "vv_land", "gt_axe", "gt_mini"); if (!SLING_SOUNDS_NEW) run { SoundEngine.warmJingles() } }

    fun stretch(p: Float) { if (!SLING_SOUNDS_NEW) run { Sfx.playEx("gz_tick", 0.25f + 0.25f * p, 0.7f + 0.8f * p, 0) } }
    fun launch(p: Float, fruit: Int) = either({ launch(it, p, fruit) }) { bank("gz_launch", 4, 0.9f, 0.85f + 0.3f * p, 2); bank("gz_swish", 5, 0.5f, 0.8f, 0) }

    /** [volume] : taille du cube (1 = un cube). */
    fun hit(mat: Int, k: Float, volume: Float = 1f) = either({ hit(it, mat, k, volume) }) {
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

    /** Le fruit (ou un morceau) cogne encore quelque chose. */
    fun bump(k: Float, fruit: Int) = either({ bump(it, k, fruit) }) { hit(Mat.WOOD, k * 0.8f) }
    /** Le premier contact du fruit avec la tour. */
    fun first(k: Float, pull: Float, fruit: Int, mat: Int) = either({ first(it, SlingMix.power(pull, k), fruit, mat) }) { splat(k) }
    fun crack(fruit: Int) = either({ crack(it, fruit) }) { splat(1f) }
    fun place(mat: Int, volume: Float) { if (SLING_SOUNDS_NEW) either({ place(it, mat, volume) }) {} else hit(mat, 0.15f) }
    private fun splat(k: Float) { if (gap("splat", 60)) bank("gz_splat", 5, 0.5f + 0.5f * k, 0.8f + 0.3f * Random.nextFloat(), 2) }
    fun shatter() = either({ shatter(it) }) { if (gap("shatter", 40)) { SoundEngine.playXylo(2100.0 + 700.0 * Random.nextDouble(), 160, 0.4f); SoundEngine.playXylo(3100.0 + 600.0 * Random.nextDouble(), 120, 0.25f) } }
    fun pop() = either({ pop(it) }) { if (gap("pop", 35)) SoundEngine.playBubblePop() }
    fun burst() = either({ burst(it) }) { bank("gz_splat", 5, 1f, 0.7f, 3); Sfx.playEx("vv_thud", 0.9f, 0.75f, 2); bank("gt_axe_swing", 3, 0.7f, 0.8f, 1) }
    fun split() = either({ split(it) }) { for (i in 0 until 4) { SoundEngine.playBubblePopRising(i * 2); Thread.sleep(38) } }
    fun drill() = either({ drill(it) }) { bank("gt_mini_cut", 3, 0.7f, 1.1f, 2) }
    fun turn() = either({ turn(it) }) { bank("gt_axe_swing", 3, 0.9f, 1.15f, 2) }
    fun boing(k: Float) = either({ boing(it, k) }) { if (gap("boing", 60)) bank("gz_bamboo", 4, 0.6f + 0.4f * k, 0.55f, 2) }
    fun ground(k: Float, mat: Int, volume: Float) = either({ ground(it, k, mat, volume) }) { if (gap("ground", 45)) Sfx.playEx("vv_land", 0.2f + 0.5f * k, 0.8f + 0.4f * Random.nextFloat(), 0) }

    /** Le [n]-ième cube compté : une note de plus en plus haute. */
    fun count(n: Int) { if (!SLING_SOUNDS_NEW) run {
        val scale = doubleArrayOf(523.25, 587.33, 659.26, 783.99, 880.0)
        val i = (n - 1) % 15
        SoundEngine.playXylo(scale[i % 5] * (1 shl (i / 5)), 220, 0.42f)
    } }
    fun party() = either({ party(it) }) { SoundEngine.playMagic() }
    /** (nouvelle banque : la fanfare de [party] a déjà posé son accord ici) */
    fun win() { if (!SLING_SOUNDS_NEW) run { SoundEngine.playVictory() } }
    fun tap() = either({ tap(it) }) { SoundEngine.playUi() }
}
