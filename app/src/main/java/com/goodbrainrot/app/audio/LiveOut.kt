package com.goodbrainrot.app.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Process
import android.util.Log
import kotlin.math.max
import kotlin.math.min

/**
 * Une sortie audio permanente : un seul fil écrit par petits blocs ce que [render] mélange (stéréo, flottants). Ouvrir
 * une piste du téléphone par note, comme avant, en faisait des dizaines dans un glissando : certaines tablettes n'en
 * jouaient que la première. La sortie s'endort quand [busy] reste faux, et se réveille par [wake].
 */
class LiveOut(private val name: String, val rate: Int, private val busy: () -> Boolean, private val render: (FloatArray, Int) -> Unit) {
    private val lock = Object()
    @Volatile private var running = false
    private var thread: Thread? = null

    /** À appeler après avoir donné un son à jouer. Sans effet si la sortie tourne déjà. */
    fun wake() {
        if (asleep || !running) synchronized(lock) {
            if (!running) { running = true; thread = Thread({ loop() }, name).apply { isDaemon = true; start() } }
            asleep = false
            lock.notifyAll()
        }
    }
    @Volatile private var asleep = false

    /** Ferme la sortie (elle se rouvre au prochain [wake]). */
    fun close() = synchronized(lock) { running = false; thread = null; lock.notifyAll() }

    private fun open(): AudioTrack? = try {
        val floor = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT)
        AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
            .setTransferMode(AudioTrack.MODE_STREAM).setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .setBufferSizeInBytes(max(floor, BLOCK * 8 * 8)).build()
            .also { if (it.state != AudioTrack.STATE_INITIALIZED) { it.release(); error("track not ready") } }
    } catch (t: Throwable) { Log.w(TAG, "$name: no audio track", t); null }

    private fun loop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        val me = Thread.currentThread()
        val b = FloatArray(BLOCK * 2)
        var track: AudioTrack? = null
        var depth = BLOCK * 4; var late = 0
        var quiet = 0
        try {
            while (running && thread === me) {
                if (track == null) {
                    track = open()
                    // pas de piste maintenant : les sons avancent en silence, et on réessaie
                    if (track == null) { render(b, BLOCK); Thread.sleep(BLOCK * 1000L / rate); if (!busy()) rest { !busy() }; continue }
                    depth = min(track.bufferCapacityInFrames, max(depth, BLOCK * 4)); track.setBufferSizeInFrames(depth); late = track.underrunCount
                    track.play()
                }
                val t = track
                render(b, BLOCK)
                if (t.write(b, 0, b.size, AudioTrack.WRITE_BLOCKING) < 0) { t.release(); track = null; continue }   // service audio redémarré
                // la réserve part très courte (réponse immédiate) et ne grandit que si l'appareil n'arrive pas à suivre
                val u = t.underrunCount
                if (u > late) { late = u; if (depth < t.bufferCapacityInFrames) { depth = min(t.bufferCapacityInFrames, depth + BLOCK * 2); t.setBufferSizeInFrames(depth) } }
                quiet = if (busy()) 0 else quiet + BLOCK
                if (quiet > rate * IDLE_S) { t.pause(); t.flush(); rest { !busy() }; quiet = 0; if (running && thread === me) { t.play(); late = t.underrunCount } }
            }
        } catch (t: Throwable) { Log.w(TAG, name, t) } finally {
            try { track?.pause(); track?.release() } catch (_: Exception) {}
            synchronized(lock) { if (thread === me) { thread = null; running = false } }
        }
    }
    private inline fun rest(still: () -> Boolean) {
        synchronized(lock) { asleep = true; while (running && asleep && still()) lock.wait(2000); asleep = false }
    }

    companion object {
        private const val TAG = "LiveOut"
        const val BLOCK = 192
        private const val IDLE_S = 4
        /** Fréquence du téléphone : à cette cadence-là seulement, Android donne une sortie rapide. */
        fun nativeRate(): Int = try { AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC).coerceIn(22050, 48000) } catch (_: Throwable) { 48000 }
    }
}
