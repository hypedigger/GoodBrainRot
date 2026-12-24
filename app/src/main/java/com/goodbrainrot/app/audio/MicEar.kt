package com.goodbrainrot.app.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Process
import android.util.Log
import kotlin.concurrent.thread

/**
 * L'oreille de la mascotte : le micro, ouvert seulement tant que son écran est devant. Le son ne quitte jamais la mémoire :
 * aucun fichier, aucun envoi (l'appli n'a pas le droit d'aller sur Internet), et il est effacé en partant.
 */
internal class MicEar(private val heard: (FloatArray, Int) -> Unit) {
    /** 0..1 : ce qu'elle entend à l'instant. */
    @Volatile var level = 0f; private set
    @Volatile var speaking = false; private set
    /** Le micro est vraiment ouvert et donne du son. */
    @Volatile var open = false; private set
    /** La mascotte parle ou fait du bruit : elle ne s'écoute pas elle-même. */
    @Volatile var deaf = false
    @Volatile private var turn = 0

    /** À n'appeler qu'avec l'autorisation du micro. */
    fun start() {
        val t = ++turn
        thread(name = "parrot-ear") {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            val rec = record()
            if (rec == null) { if (t == turn) open = false; return@thread }
            val catcher = SpeechCatcher(RATE); val raw = ShortArray(catcher.block); val x = FloatArray(catcher.block)
            try {
                rec.startRecording()
                while (t == turn) {
                    val n = rec.read(raw, 0, raw.size)
                    if (n <= 0) break
                    open = true
                    if (deaf) { catcher.hush(); level = catcher.level; speaking = false; continue }
                    for (i in 0 until n) x[i] = raw[i] / 32768f
                    val phrase = catcher.push(x, n)
                    level = catcher.level; speaking = catcher.speaking
                    if (phrase != null && t == turn) { deaf = true; heard(phrase, RATE) }
                }
            } catch (e: Exception) { Log.w("Parrot", "microphone", e) } finally {
                try { rec.stop() } catch (_: Exception) { }
                rec.release(); catcher.drop(); raw.fill(0); x.fill(0f)
                if (t == turn) { open = false; level = 0f; speaking = false }
            }
        }
    }

    fun stop() { turn++; open = false; level = 0f; speaking = false }

    @SuppressLint("MissingPermission")
    private fun record(): AudioRecord? {
        val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (min <= 0) return null
        for (source in intArrayOf(MediaRecorder.AudioSource.VOICE_RECOGNITION, MediaRecorder.AudioSource.MIC)) try {
            val r = AudioRecord(source, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, RATE / 5 * 2))
            if (r.state == AudioRecord.STATE_INITIALIZED) return r
            r.release()
        } catch (e: Exception) { Log.w("Parrot", "source $source", e) }
        return null
    }

    companion object { const val RATE = 44_100 }
}
