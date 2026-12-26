package com.goodbrainrot.app.ui.arena

import android.os.SystemClock
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SfxVoices
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** La banque de sons du jeu ([ArenaMix], sfx_ar_*.ogg) à la place des sons empruntés aux autres jeux. */
internal const val ARENA_SOUNDS_NEW = false

/** Les sons de l'arène des copains, sur leur propre fil : l'image n'attend jamais le son. Sans effet tant que la banque n'est pas en service. */
internal object ArenaSound {
    private val pool by lazy { Executors.newSingleThreadExecutor { r -> Thread(r, "arena-sound").apply { isDaemon = true } } }
    private val mix by lazy { ArenaMix(SfxVoices) }
    val air = ArenaAir(); private val queued = AtomicBoolean(); @Volatile private var open = false
    private fun run(block: () -> Unit) { try { pool.execute { try { block() } catch (_: Exception) {} } } catch (_: Exception) {} }
    fun say(what: ArenaMix.(Long) -> Unit) { if (!ARENA_SOUNDS_NEW) return; val t = SystemClock.uptimeMillis(); run { mix.what(t) } }
    fun frame() { if (!ARENA_SOUNDS_NEW || !open || !queued.compareAndSet(false, true)) return; val t = SystemClock.uptimeMillis(); run { queued.set(false); if (open) mix.frame(t, air) } }
    /** L'écran s'ouvre ou revient ; [hush] : pause, sortie. */
    fun prepare() { open = true; if (ARENA_SOUNDS_NEW) Sfx.prefer(ArenaMix.PREFIX) }
    fun hush() { open = false; if (ARENA_SOUNDS_NEW) run { mix.hush() } }
}
