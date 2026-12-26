package com.goodbrainrot.app.ui.duel

import android.os.SystemClock
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SfxVoices
import com.goodbrainrot.app.audio.SoundEngine
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** La banque de sons du jeu ([DuelMix], sfx_du_*.ogg) à la place des sons empruntés aux autres jeux. */
internal const val DUEL_SOUNDS_NEW = false

internal object DuelSound {
    private val pool by lazy { Executors.newSingleThreadExecutor { r -> Thread(r, "duel-sound").apply { isDaemon = true } } }
    private val mix by lazy { DuelMix(SfxVoices) }; private val queued = AtomicBoolean()
    private fun run(block: () -> Unit) { try { pool.execute { try { block() } catch (_: Exception) {} } } catch (_: Exception) {} }

    fun prepare() { if (DUEL_SOUNDS_NEW) Sfx.prefer(DuelMix.PREFIX) else { Sfx.prefer("vv_", "gz_swish", "gz_launch", "gz_coin", "powerup"); SoundEngine.warmJingles() } }
    /** Nouvelle banque : [now] se dit avec l'heure de l'écran ; sinon [old] se joue, comme avant. */
    inline fun either(crossinline now: DuelMix.(Long) -> Unit, old: () -> Unit) { if (DUEL_SOUNDS_NEW) say { now(it) } else old() }
    /** Ce que seule la nouvelle banque fait entendre. */
    fun say(what: DuelMix.(Long) -> Unit) { if (DUEL_SOUNDS_NEW) { val t = SystemClock.uptimeMillis(); run { mix.what(t) } } }
    fun frame() { if (DUEL_SOUNDS_NEW && queued.compareAndSet(false, true)) { val t = SystemClock.uptimeMillis(); run { queued.set(false); mix.frame(t) } } }
}
