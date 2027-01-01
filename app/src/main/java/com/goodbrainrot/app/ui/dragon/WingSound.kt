package com.goodbrainrot.app.ui.dragon

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import java.util.concurrent.Executors

/** Ce qu'on entend pendant le vol : le vent et les ailes ([WingTone]), et des sons déjà dans l'appli pour le reste. */
internal class WingSound {
    val tone = WingTone(); @Volatile private var alive = false; private var thread: Thread? = null
    private val pool = Executors.newSingleThreadExecutor { r -> Thread(r, "wing-notes").apply { isDaemon = true } }
    private val last = HashMap<String, Long>(); private var rung = 0; private var orbAt = 0L
    /** L'éclat de cristal, du plus sourd au plus vif ([i] : 0 à 4). */
    private fun crystal(i: Int, volume: Float, rate: Float = 1f) { Sfx.play("dr_orb_${1 + i.coerceIn(0, 4)}", volume, rate) }

    fun start() {
        if (alive) return; alive = true; Sfx.ready("dra_puff_1", "dra_puff_2", "dra_puff_3", "gt_flame_ignite", "dr_orb_1", "dr_orb_2", "dr_orb_3", "dr_orb_4", "dr_orb_5")
        thread = Thread({
            var a: AudioTrack? = null
            try {
                val fmt = AudioFormat.Builder().setSampleRate(WingTone.SR).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build(); val min = AudioTrack.getMinBufferSize(WingTone.SR, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
                a = AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).setAudioFormat(fmt).setBufferSizeInBytes(maxOf(min, 7680)).build(); a.play(); val b = ShortArray(1280)
                while (alive) { tone.level = if (SoundEngine.muted || SoundEngine.appPaused) 0f else 1f; tone.fill(b); if (a.write(b, 0, b.size) < 0) break }
            } catch (_: Exception) { } finally { try { a?.release() } catch (_: Exception) { } }
        }, "wing-wind").apply { priority = Thread.MAX_PRIORITY - 1; start() }
    }
    fun stop() { alive = false; try { thread?.join(300) } catch (_: InterruptedException) { }; thread = null }
    fun close() { stop(); pool.shutdown() }

    private fun run(f: () -> Unit) { try { pool.execute { try { f() } catch (_: Exception) { } } } catch (_: Exception) { } }
    private fun gap(k: String, ms: Long): Boolean { val n = System.currentTimeMillis(); if (n - (last[k] ?: 0L) < ms) return false; last[k] = n; return true }
    /** Une perle : un éclat de cristal, un peu plus vif à chaque fois qu'elles se suivent. */
    fun orb() = run { val n = System.currentTimeMillis(); rung = if (n - orbAt < 1500) rung + 1 else 0; orbAt = n; if (gap("orb", 45)) crystal(rung / 3, 0.52f + 0.10f * Math.random().toFloat(), 0.98f + 0.04f * Math.random().toFloat()) }
    fun ring(hard: Boolean) = run { SoundEngine.playWhoosh(); if (hard) SoundEngine.playSuperStar() else crystal(4, 0.85f, 0.84f) }
    fun bump() = run { if (gap("bump", 300)) SoundEngine.playBump() }
    fun light() = run { SoundEngine.playChime() }
    fun lift() = run { SoundEngine.playWhoosh() }
    /** Un cerf-volant embrasé : il pétille, et chaque suivant sonne plus haut. */
    fun kite(chain: Int) = run { crystal(chain, 0.80f, 1.06f); if (gap("kite", 250)) SoundEngine.playExplosion(big = false) }
    fun flock() = run { SoundEngine.playPowerUp() }
    fun friend() = run { SoundEngine.playMagic() }
    fun melt() = run { crystal(4, 0.9f, 1.35f); SoundEngine.playBreak() }
    fun thunder(near: Float) = run { SoundEngine.playExplosion(big = near > 0.6f) }
    fun rumble() = run { SoundEngine.playBoom() }
    fun beacon() = run { SoundEngine.playVictory() }
    /** Le rival et le feu. La suie : une petite explosion et la culbute ; il tousse : le petit dragon de la maison qui souffle (dra_puff). */
    fun soot() = run { SoundEngine.playExplosion(big = false); SoundEngine.playWhoosh() }
    fun cough(i: Int) = run { Sfx.play("dra_puff_${1 + i % 3}", 0.85f, 0.80f + 0.06f * (i % 3)) }
    /** Les deux flammes se rencontrent, ou sa queue prend feu : une flamme qui s'allume. */
    fun ignite(volume: Float) = run { Sfx.play("gt_flame_ignite", volume, 0.92f); SoundEngine.playWhoosh() }
    fun gave() = run { SoundEngine.playExplosion(big = false); SoundEngine.playPowerUp() }
    fun fizz() = run { Sfx.play("dra_puff_2", 0.9f, 0.70f) }
    fun hoop(n: Int) = run { SoundEngine.playWhoosh(); crystal(n, 0.85f, 0.94f) }
    fun star(i: Int) = run { crystal(1 + i, 1f, 0.80f + 0.10f * i) }
}
