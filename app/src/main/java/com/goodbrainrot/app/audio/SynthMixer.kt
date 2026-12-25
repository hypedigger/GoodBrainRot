package com.goodbrainrot.app.audio

import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/** Mélange les sons fabriqués par l'appli ([sourceRate] Hz, mono) : au plus [VOICES] à la fois, la plus ancienne s'efface. */
class SynthMixer(private val rate: Int, private val sourceRate: Int = 44100) {
    private class Voice { var data: ShortArray? = null; var end = 0; var pos = 0.0; var gain = 0f; var env = 1f; var fading = false; var age = 0L }
    private class Shot(val data: ShortArray, val end: Int, val gain: Float)

    private val voices = Array(VOICES + SPARE) { Voice() }
    private val queue = ConcurrentLinkedQueue<Shot>()
    @Volatile private var hush = false
    @Volatile private var active = false
    private var clock = 0L
    private var limit = 1f
    private var mono = FloatArray(0)

    val busy: Boolean get() = active || !queue.isEmpty()
    /** Pour les essais : sons en cours, hors ceux qui s'effacent. */
    val sounding: Int get() = voices.count { it.data != null && !it.fading }

    fun play(data: ShortArray, frames: Int, gain: Float) { if (data.size > 2) queue.add(Shot(data, min(data.size, frames), gain.coerceIn(0f, 1f))) }
    /** Fait taire tout ce qui sonne, en quelques millisecondes (pas de claquement). */
    fun silence() { queue.clear(); hush = true }

    fun render(out: FloatArray, n: Int) {
        if (mono.size < n) mono = FloatArray(n)
        java.util.Arrays.fill(mono, 0, n, 0f)
        if (hush) { hush = false; for (v in voices) v.fading = true }
        while (true) {
            val s = queue.poll() ?: break
            if (sounding >= VOICES) voices.filter { it.data != null && !it.fading }.minByOrNull { it.age }?.fading = true
            val v = voices.firstOrNull { it.data == null } ?: voices.filter { it.fading }.minByOrNull { it.env } ?: voices.minByOrNull { it.age }!!
            v.data = s.data; v.end = s.end; v.pos = 0.0; v.gain = s.gain; v.env = 1f; v.fading = false; v.age = ++clock
        }
        val step = sourceRate.toDouble() / rate
        val drop = exp(-1f / (0.004f * rate))
        var any = false
        for (v in voices) {
            val d = v.data ?: continue
            val g = v.gain / 32768f; val last = min(v.end, d.size) - 1
            var pos = v.pos; var env = v.env
            for (i in 0 until n) {
                val k = pos.toInt()
                if (k >= last) { v.data = null; break }
                val f = (pos - k).toFloat()
                if (v.fading) { env *= drop; if (env < 0.001f) { v.data = null; break } }
                mono[i] += (d[k] + (d[k + 1] - d[k]) * f) * g * env
                pos += step
            }
            v.pos = pos; v.env = env
            if (v.data != null) any = true
        }
        for (i in 0 until n) {
            val x = mono[i]; val a = abs(x)
            val want = if (a > CEILING) CEILING / a else 1f
            limit = if (want < limit) limit + (want - limit) * 0.4f else min(1f, limit + 2f / rate)
            val y = max(-0.99f, min(0.99f, x * limit))
            out[i * 2] = y; out[i * 2 + 1] = y
        }
        active = any
    }

    companion object {
        const val VOICES = 24
        private const val SPARE = 8
        private const val CEILING = 0.92f
    }
}
