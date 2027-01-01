package com.goodbrainrot.app.ui.marble

import android.os.SystemClock
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SfxVoices
import com.goodbrainrot.app.audio.SoundEngine
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min
import kotlin.random.Random

/** La banque de sons du jeu ([MarbleMix], sfx_ma_*.ogg) à la place des sons empruntés aux autres jeux. */
internal const val MARBLE_SOUNDS_NEW = true

/**
 * Les sons de la machine à billes. Chaque choc a le son de sa matière, plus fort quand la bille arrive vite ; cloches et lames
 * sont accordées en do majeur. Le roulement continu ([ROLL]) attend que ses fichiers soient dans l'appli : sans eux, rien.
 */
internal object MarbleSound {
    private val pool by lazy { Executors.newSingleThreadExecutor { r -> Thread(r, "marble-sound").apply { isDaemon = true } } }
    private val last = HashMap<String, Long>(); private var stream = 0; private var rolling = ""
    private val SCALE = doubleArrayOf(523.25, 587.33, 659.26, 698.46, 783.99, 880.0, 987.77, 1046.5)
    private const val ROLL = "mb_roll"
    private fun run(block: () -> Unit) { try { pool.execute { try { block() } catch (_: Exception) {} } } catch (_: Exception) {} }
    private fun gap(key: String, ms: Long): Boolean { val now = SystemClock.uptimeMillis(); if (now - (last[key] ?: 0L) < ms) return false; last[key] = now; return true }
    private fun one(base: String, vol: Float, rate: Float, n: Int = 3) { Sfx.playEx("${base}_${1 + Random.nextInt(n)}", vol.coerceIn(0f, 1f), (rate * (0.97f + 0.06f * Random.nextFloat())).coerceIn(0.5f, 2f), 1) }

    // ---- la nouvelle banque
    private val mix by lazy { MarbleMix(SfxVoices) }
    private val ear = MarbleEar(); private val heard = MarbleEar(); private val queued = AtomicBoolean()
    /** Nouvelle banque : [now] se dit avec l'heure du jeu, l'ancienne se joue comme avant. */
    private inline fun either(crossinline now: MarbleMix.(Long) -> Unit, crossinline old: () -> Unit) { if (MARBLE_SOUNDS_NEW) { val t = SystemClock.uptimeMillis(); run { mix.now(t) } } else run { old() } }
    /** Chaque image (null : rien ne roule) ; une seule à la fois en attente. */
    fun frame(sim: MarbleSim?) {
        if (!MARBLE_SOUNDS_NEW || !queued.compareAndSet(false, true)) return
        val t = SystemClock.uptimeMillis(); if (sim == null) ear.clear() else ear.read(sim)
        synchronized(heard) { heard.copyFrom(ear) }; run { queued.set(false); synchronized(heard) { mix.frame(t, heard) } }
    }
    /** Plus rien ne roule : fin de course, pause, sortie. */
    fun quiet() { if (MARBLE_SOUNDS_NEW) run { mix.quiet() } else roll(null, 0f) }

    /** La pluie de billes commence : on éclaircit. [quiet] y met fin. */
    fun rain() { if (MARBLE_SOUNDS_NEW) run { mix.rain = true } }

    fun prepare() { if (MARBLE_SOUNDS_NEW) Sfx.prefer(MarbleMix.PREFIX) else Sfx.prefer("rl_wood", "rl_metal", "rl_glass", "rl_bounce", "gz_tick", "gz_bamboo", "gz_swish", ROLL); if (!MARBLE_SOUNDS_NEW) run { SoundEngine.warmJingles() } }

    fun event(e: Event, p: Part?) = either({ event(it, e, p) }) {
        val f = min(1f, e.force / 9f)
        when (e.ev) {
            Ev.NOTE -> if (e.a in 0..7) { if (p == Part.BELL) SoundEngine.playXylo(SCALE[e.a] * 2.0, 950, 0.34f) else SoundEngine.playXylo(SCALE[e.a], 520, 0.30f + 0.18f * f) }
            Ev.ROLL_HIT -> if (e.force > 1.1f && gap("hit${e.stuff}", 60)) when (e.stuff) { Stuff.METAL -> one("rl_metal", 0.10f + 0.40f * f, 1.35f); Stuff.GLASS -> one("rl_glass", 0.12f + 0.40f * f, 1.25f); Stuff.RUBBER -> one("rl_bounce", 0.2f + 0.4f * f, 1.2f); Stuff.TABLE -> one("rl_wood", 0.15f + 0.5f * f, 0.8f); else -> one("rl_wood", 0.10f + 0.45f * f, 1.25f) }
            Ev.CLICK -> if (gap("click", 50)) one("rl_glass", 0.12f + 0.35f * f, 1.6f)
            Ev.DOMINO -> if (gap("domino", 28)) Sfx.playEx("gz_bamboo", 0.35f, (1.05f + 0.07f * e.a).coerceAtMost(1.9f), 1)
            Ev.TRAMP -> one("rl_bounce", 0.75f, 1f)
            Ev.SPLIT -> Sfx.playEx("gz_tick", 0.35f, 1.2f, 0)
            Ev.FUNNEL_IN -> one("rl_glass", 0.3f, 1f)
            Ev.GUIDE_IN -> if (p == Part.TUBE && gap("in", 120)) one("rl_glass", 0.25f, 1.1f)
            Ev.RELEASE -> Sfx.playEx("gz_tick", 0.45f, 1f, 0)
            Ev.WAKE -> SoundEngine.playXylo(1567.98, 260, 0.2f)
            Ev.LOOP_OK -> SoundEngine.playXylo(1318.51, 320, 0.26f)
            Ev.BUCKET -> { one("rl_glass", 0.45f, 1.15f); SoundEngine.playXylo(SCALE[min(7, 2 * (e.a % 4))] * 2.0, 420, 0.28f) }
            Ev.HOP -> Sfx.playEx("gz_swish", 0.35f, 1.2f, 0)
            else -> {}
        }
    }
    /** Le roulement de la bille suivie : sa matière et sa vitesse (0 : silence). */
    fun roll(stuff: Stuff?, speed: Float) = if (MARBLE_SOUNDS_NEW) Unit else run {
        val key = when (stuff) { null -> ""; Stuff.METAL -> "${ROLL}_metal"; Stuff.GLASS -> "${ROLL}_glass"; else -> "${ROLL}_wood" }
        if (key != rolling) { Sfx.stopStream(stream); stream = 0; rolling = key; if (key.isNotEmpty() && Sfx.has(key)) stream = Sfx.loop(key, 0f, 1f) }
        if (stream != 0) { Sfx.setStreamRate(stream, 0.7f + 0.09f * min(10f, speed)); Sfx.setStreamVolume(stream, 0.05f + 0.045f * min(10f, speed)) }
    }
    fun pick() = either({ pick(it) }) { Sfx.playEx("gz_bamboo", 0.35f, 1.35f, 1) }
    fun snap() = either({ snap(it) }) { if (gap("snap", 90)) { Sfx.playEx("gz_tick", 0.55f, 1.35f, 0) } }
    fun drop(joined: Boolean) = either({ drop(it, joined) }) { one("rl_wood", 0.65f, if (joined) 1.2f else 1f); if (joined) SoundEngine.playXylo(1046.5, 200, 0.18f) }
    fun gone() = either({ gone(it) }) { Sfx.playEx("gz_swish", 0.4f, 1.2f, 0) }
    fun turn() = either({ turn(it) }) { Sfx.playEx("gz_bamboo_2", 0.5f, 1.15f, 1) }
    /** La cloche dit sa nouvelle note. */
    fun dial(p: Part?, a: Int) = either({ dial(it, p, a) }) { if (p == Part.BELL) SoundEngine.playXylo(SCALE[a.coerceIn(0, 7)] * 2.0, 800, 0.32f) else if (p == Part.BAR) SoundEngine.playXylo(SCALE[a.coerceIn(0, 7)], 500, 0.4f) else Sfx.playEx("gz_bamboo_3", 0.5f, 1.1f, 1) }
    fun undo() = either({ undo(it) }) { if (gap("undo", 45)) SoundEngine.playUndo() }
    fun ui() = either({ ui(it) }) { SoundEngine.playUi() }
    fun good() = either({ good(it) }) { SoundEngine.playChime() }
    fun win() = either({ win(it) }) { SoundEngine.playVictory() }
}
