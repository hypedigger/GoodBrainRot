package com.goodbrainrot.app.ui.lab

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.goodbrainrot.app.audio.SoundEngine

/** Joue [LabTone]. Tant que ces sons ne sont pas acceptés ([LabTone.HEARD]), rien ne démarre. */
internal class LabSound {
    private val tone = LabTone(); @Volatile private var alive = false; private var thread: Thread? = null
    fun play(c: Cue, v: Float) { if (LabTone.HEARD) tone.play(c, v) }
    fun start() {
        if (!LabTone.HEARD || alive) return; alive = true
        thread = Thread({
            var a: AudioTrack? = null
            try {
                val fmt = AudioFormat.Builder().setSampleRate(LabTone.SR).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(); val min = AudioTrack.getMinBufferSize(LabTone.SR, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
                a = AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).setAudioFormat(fmt).setBufferSizeInBytes(maxOf(min, 3840)).build(); a.play(); val b = ShortArray(640)
                while (alive) { tone.level = if (SoundEngine.muted || SoundEngine.appPaused) 0f else 1f; tone.fill(b); if (a.write(b, 0, b.size) < 0) break }
            } catch (_: Exception) { } finally { try { a?.release() } catch (_: Exception) { } }
        }, "lab-water").apply { start() }
    }
    fun stop() { alive = false; try { thread?.join(300) } catch (_: InterruptedException) { }; thread = null }
}
