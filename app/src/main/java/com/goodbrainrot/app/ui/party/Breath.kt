package com.goodbrainrot.app.ui.party

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import androidx.core.content.ContextCompat
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Reconnaît un souffle dans le son du micro : un grondement large, sans note, bien plus fort que le calme de la pièce.
 * Une voix chante une note ; un souffle, non. Chaque paquet de son est mesuré puis oublié aussitôt.
 */
internal class BreathSense(private val rate: Int = 16000) {
    /** Le souffle entendu, de 0 à 1, lissé. */
    var level = 0f; private set
    private var quiet = 0.004f; private var heard = 0f
    private var low = 0f; private val soft = FloatArray(1024)
    private val k = 1f - exp(-2f * PI.toFloat() * 900f / rate)

    /** [n] échantillons de -32768 à 32767. */
    fun feed(s: ShortArray, n: Int) {
        if (n < 160) return
        var e = 0f; var el = 0f; val m = min(n, soft.size)
        for (i in 0 until n) { val x = s[i] / 32768f; low += (x - low) * k; e += x * x; el += low * low; if (i < m) soft[i] = low }
        val loud = sqrt(e / n); val dt = n.toFloat() / rate; heard += dt
        // la note la plus nette entre 90 et 500 Hz : proche de 1 pour une voix, faible pour un souffle
        var note = 0f; var e0 = 1e-9f; val a = rate / 500; val b = min(rate / 90, m / 2); val span = m - b
        for (i in 0 until span) e0 += soft[i] * soft[i]
        var before = 1f; var falling = true
        for (lag in 8..b) {
            var c = 0f; var e1 = 1e-9f; var i = 0
            while (i < span) { c += soft[i] * soft[i + lag]; e1 += soft[i + lag] * soft[i + lag]; i += 2 }
            val r = 1.414f * c / sqrt(e0 * e1)      // (un point sur deux dans c et e1, tous dans e0)
            // (on attend d'avoir quitté le pic du décalage nul : un son grave s'y ressemble toujours)
            if (falling && (r > before || r < 0.2f)) falling = false
            if (!falling && lag >= a) note = max(note, r)
            before = r
        }
        val rumble = el / (e + 1e-9f)
        // le calme de la pièce : suivi vite vers le bas, lentement vers le haut
        if (heard < 0.4f) quiet = min(max(quiet, loud * 0.7f), 0.03f) else quiet += (loud - quiet) * (if (loud < quiet) 0.25f else 0.004f)
        quiet = quiet.coerceIn(0.0015f, 0.05f)
        val over = ((loud / quiet - 3.2f) / 9f).coerceIn(0f, 1f) * ((loud - 0.018f) / 0.07f).coerceIn(0f, 1f)
        val airy = ((0.57f - note) / 0.18f).coerceIn(0f, 1f) * ((rumble - 0.10f) / 0.20f).coerceIn(0f, 1f)
        val now = sqrt(over) * airy
        level += (now - level) * (1f - exp(-dt * (if (now > level) 22f else 9f)))
    }
}

/**
 * Le micro, seulement pendant qu'il y a des bougies à souffler. Rien n'est gardé ni envoyé : chaque paquet de son sert à
 * mesurer la force du souffle, puis il est écrasé par le suivant.
 */
internal class Breath(private val context: Context) {
    /** Une écoute : chacune a son interrupteur, pour qu'une nouvelle ne rallume jamais la précédente. */
    private class Ear { @Volatile var on = true }
    private var ear: Ear? = null

    val allowed: Boolean get() = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    /** Écoute et donne la force du souffle à [heard] ; faux si ce n'est pas permis ou pas possible. */
    @SuppressLint("MissingPermission")
    fun start(heard: (Float) -> Unit): Boolean {
        if (ear?.on == true) return true
        if (!allowed || !context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)) return false
        val size = max(AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), 4096)
        val rec = try { AudioRecord(MediaRecorder.AudioSource.MIC, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, size) } catch (e: Exception) { Log.w("Party", "mic", e); return false }
        if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); return false }
        val mine = Ear(); ear = mine
        Thread({
            try {
                rec.startRecording()
                val sense = BreathSense(RATE); val buf = ShortArray(640)
                while (mine.on) { val n = rec.read(buf, 0, buf.size); if (n < 0) break; sense.feed(buf, n); heard(sense.level) }
            } catch (e: Exception) { Log.w("Party", "mic", e) } finally { mine.on = false; heard(0f); try { rec.stop() } catch (_: Exception) {}; rec.release() }
        }, "breath").apply { isDaemon = true; start() }
        return true
    }
    fun stop() { ear?.on = false; ear = null }

    private companion object { const val RATE = 16000 }
}
