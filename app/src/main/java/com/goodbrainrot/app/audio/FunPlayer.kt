package com.goodbrainrot.app.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTimestamp
import android.media.AudioTrack
import kotlin.concurrent.thread

/** Joue une phrase transformée ([VoiceFx]) et sait, à chaque image, où elle en est : les lèvres suivent le son réel. */
internal object FunPlayer {
    private class Run(val line: VoiceFx.Line, val track: AudioTrack) { @Volatile var alive = true; @Volatile var startNs = 0L; var syncNs = 0L; val stamp = AudioTimestamp() }
    @Volatile private var now: Run? = null

    /** Faux si rien ne sera entendu (sons coupés). */
    fun play(line: VoiceFx.Line): Boolean {
        stop()
        if (SoundEngine.muted || SoundEngine.appPaused || line.pcm.isEmpty()) return false
        val min = AudioTrack.getMinBufferSize(line.rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(line.rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(maxOf(min, line.rate / 10 * 2)).build()
        } catch (_: Exception) { return false }
        val run = Run(line, track); now = run
        thread(name = "parrot-voice", priority = Thread.MAX_PRIORITY) {
            val b = ShortArray(line.rate / 50); var i = 0
            try {
                track.play()
                while (run.alive) {
                    // (un peu de silence derrière : les derniers sons sortent vraiment)
                    if (i >= line.pcm.size + line.rate / 4) break
                    for (k in b.indices) b[k] = if (i + k < line.pcm.size) (line.pcm[i + k] * 32767f).toInt().toShort() else 0
                    if (track.write(b, 0, b.size) < 0) break
                    i += b.size
                }
                while (run.alive && ms(run) < line.ms + 60f) Thread.sleep(15)
            } catch (_: Exception) { } finally {
                run.alive = false
                synchronized(run) { if (now === run) now = null; try { track.pause(); track.flush() } catch (_: Exception) { }; track.release() }
            }
        }
        return true
    }

    fun stop() { now?.alive = false; now = null }
    val playing: Boolean get() = now != null

    /** Remplit [o] (ouverture, largeur des lèvres), [lateMs] millisecondes en retard pour les échos ; faux quand rien ne se dit. */
    fun read(lateMs: Float, o: FloatArray): Boolean {
        o[0] = 0f; o[1] = 0f
        val run = now ?: return false
        val t = ms(run) + LEAD_MS - lateMs
        val end = run.line.lips.count * VoiceShape.HOP_MS
        if (t < 0f || t > end) return lateMs == 0f && t <= end + 40f
        o[0] = run.line.lips.openAt(t); o[1] = run.line.lips.wideAt(t); return true
    }
    /** L'écart entre deux échos de la phrase en cours ; 0 : pas d'écho. */
    val echoMs: Int get() = now?.line?.echoMs ?: 0

    private fun ms(run: Run): Float {
        val n = System.nanoTime()
        if (n - run.syncNs > 90_000_000L) synchronized(run) {
            if (run.alive) try {
                run.syncNs = n
                if (run.track.getTimestamp(run.stamp) && run.stamp.framePosition > 0) run.startNs = run.stamp.nanoTime - run.stamp.framePosition * 1_000_000_000L / run.line.rate
                else { val p = run.track.playbackHeadPosition; if (p > 0 && run.startNs == 0L) run.startNs = n - p * 1_000_000_000L / run.line.rate + 40_000_000L }
            } catch (_: Exception) { }
        }
        return if (run.startNs == 0L) -1f else (n - run.startNs) / 1e6f
    }
    private const val LEAD_MS = 30f
}
