package com.goodbrainrot.app.ui.concert

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** Un son enregistré, mono : [data] en 16 bits à [sr] Hz ; l'attaque est à [head] échantillons du début. */
class Pcm(val data: ShortArray, val sr: Int) {
    /** Début utile : quelques millisecondes avant l'attaque (les fichiers commencent par 25 à 55 ms de silence). */
    val head: Int
    init {
        var peak = 0
        for (s in data) { val a = abs(s.toInt()); if (a > peak) peak = a }
        var i = 0
        while (i < data.size && abs(data[i].toInt()) < peak * 0.1f) i++
        head = max(0, i - sr * 4 / 1000)
    }
}

/**
 * Table de mixage de la scène : des voix (un son, une hauteur, une place entre gauche et droite), un écho de salle et un
 * limiteur doux. Du calcul pur : chaque voix démarre à l'échantillon près, sans la gigue des lecteurs du téléphone.
 */
class ConcertMixer(val rate: Int) {
    private class Voice {
        var pcm: Pcm? = null
        var pos = 0.0; var step = 1.0
        var gl = 0f; var gr = 0f; var send = 0f
        var delay = 0; var hold = Int.MAX_VALUE       // échantillons avant l'attaque, puis avant l'étouffoir
        var env = 1f; var damp = 1f
        var group = 0; var age = 0L
    }

    private val voices = Array(VOICES) { Voice() }
    private var clock = 0L
    private val room = Room(rate)
    private var dryL = FloatArray(0); private var dryR = FloatArray(0); private var wet = FloatArray(0)
    private var gain = 1f

    val playing: Int get() = voices.count { it.pcm != null }

    /**
     * [ratio] : hauteur (1 = telle quelle) ; [pan] de -1 à 1 ; [delay] et [hold] en secondes ; [group] non nul : une
     * nouvelle voix du même groupe étouffe la précédente (la basse, la guitare qui change d'accord).
     */
    fun play(pcm: Pcm, ratio: Double, gain: Float, pan: Float, send: Float, delay: Double = 0.0, hold: Double = -1.0, group: Int = 0, release: Float = 0.12f) {
        if (pcm.data.isEmpty()) return
        val v = voices.firstOrNull { it.pcm == null } ?: voices.minByOrNull { it.age }!!
        v.pcm = pcm; v.pos = pcm.head.toDouble(); v.step = ratio * pcm.sr / rate
        val a = (pan.coerceIn(-1f, 1f) + 1f) * PI.toFloat() / 4f
        v.gl = gain * cos(a) * SQ2; v.gr = gain * sin(a) * SQ2; v.send = send
        v.delay = (delay * rate).toInt(); v.hold = if (hold < 0) Int.MAX_VALUE else (hold * rate).toInt() + v.delay
        v.env = 1f; v.damp = exp(-1f / (release * 0.35f * rate)); v.group = group; v.age = ++clock
    }

    /** Étouffe (en [release] secondes) toutes les voix du groupe. */
    fun choke(group: Int, release: Float = 0.1f) {
        for (v in voices) if (v.pcm != null && v.group == group && v.delay <= 0) { v.hold = 0; v.damp = exp(-1f / (release * 0.35f * rate)) }
    }
    fun silence() { for (v in voices) v.pcm = null; room.clear() }

    /** Mélange [n] trames stéréo dans [out] (gauche, droite, gauche…). */
    fun render(out: FloatArray, n: Int) {
        if (dryL.size < n) { dryL = FloatArray(n); dryR = FloatArray(n); wet = FloatArray(n) }
        java.util.Arrays.fill(dryL, 0, n, 0f); java.util.Arrays.fill(dryR, 0, n, 0f); java.util.Arrays.fill(wet, 0, n, 0f)
        for (v in voices) mix(v, n)
        room.process(wet, dryL, dryR, n)
        for (i in 0 until n) {
            val l = dryL[i]; val r = dryR[i]
            // limiteur : baisse vite quand ça dépasse, remonte doucement
            val pk = max(abs(l), abs(r))
            val want = if (pk > CEILING) CEILING / pk else 1f
            gain = if (want < gain) gain + (want - gain) * 0.25f else min(1f, gain + 1.4f / rate)
            out[i * 2] = soft(l * gain); out[i * 2 + 1] = soft(r * gain)
        }
    }

    private fun mix(v: Voice, n: Int) {
        val p = v.pcm ?: return
        val d = p.data; val last = d.size - 3
        var i = 0
        if (v.delay > 0) { val k = min(n, v.delay); v.delay -= k; if (v.hold != Int.MAX_VALUE) v.hold -= k; i = k }
        var pos = v.pos; val step = v.step
        val gl = v.gl * K; val gr = v.gr * K; val sd = v.send * (v.gl + v.gr) * 0.5f * K
        var env = v.env
        val tail = p.sr * FADE_S
        while (i < n) {
            val k = pos.toInt()
            if (k >= last) { v.pcm = null; return }
            // interpolation cubique (Hermite) : les notes transposées restent claires
            val f = (pos - k).toFloat()
            val y0 = d[max(0, k - 1)].toFloat(); val y1 = d[k].toFloat(); val y2 = d[k + 1].toFloat(); val y3 = d[k + 2].toFloat()
            val c1 = 0.5f * (y2 - y0); val c2 = y0 - 2.5f * y1 + 2f * y2 - 0.5f * y3; val c3 = 0.5f * (y3 - y0) + 1.5f * (y1 - y2)
            var s = ((c3 * f + c2) * f + c1) * f + y1
            // les longs sons sont coupés à la lecture du fichier : leur fin s'efface
            val left = last - k
            if (left < tail) s *= left / tail
            if (v.hold != Int.MAX_VALUE) { if (v.hold <= 0) { env *= v.damp; if (env < 0.001f) { v.pcm = null; return } } else v.hold-- }
            s *= env
            dryL[i] += s * gl; dryR[i] += s * gr; wet[i] += s * sd
            pos += step; i++
        }
        v.pos = pos; v.env = env
    }

    private fun soft(x: Float): Float = if (abs(x) < 0.8f) x else { val s = if (x < 0f) -1f else 1f; s * (0.8f + 0.2f * (1f - exp(-(abs(x) - 0.8f) / 0.2f))) }

    /** Petite salle de concert : huit lignes à retard croisées par voie, aigus adoucis. */
    private class Room(rate: Int) {
        private val k = rate / 44100.0
        private fun line(n: Int) = FloatArray(max(1, (n * k).toInt()))
        private val combL = intArrayOf(1557, 1617, 1491, 1422).map { line(it) }
        private val combR = intArrayOf(1580, 1640, 1514, 1445).map { line(it) }
        private val apL = intArrayOf(556, 225).map { line(it) }
        private val apR = intArrayOf(579, 248).map { line(it) }
        private val iL = IntArray(4); private val iR = IntArray(4); private val jL = IntArray(2); private val jR = IntArray(2)
        private val lpL = FloatArray(4); private val lpR = FloatArray(4)
        private val pre = line(900); private var ip = 0
        private var hp = 0f; private var hpIn = 0f

        fun clear() { for (b in combL + combR + apL + apR) b.fill(0f); pre.fill(0f) }

        fun process(input: FloatArray, l: FloatArray, r: FloatArray, n: Int) {
            for (i in 0 until n) {
                // les graves restent secs : l'écho ne brouille ni la basse ni la grosse caisse
                hp = 0.965f * (hp + input[i] - hpIn); hpIn = input[i]
                val x = pre[ip]; pre[ip] = hp; ip = if (ip + 1 == pre.size) 0 else ip + 1
                l[i] += side(x, combL, iL, lpL, apL, jL); r[i] += side(x, combR, iR, lpR, apR, jR)
            }
        }
        private fun side(x: Float, comb: List<FloatArray>, ix: IntArray, lp: FloatArray, ap: List<FloatArray>, jx: IntArray): Float {
            var o = 0f
            for (c in 0 until 4) {
                val b = comb[c]; val y = b[ix[c]]
                lp[c] = y * 0.72f + lp[c] * 0.28f
                b[ix[c]] = x + lp[c] * 0.80f + 1e-18f
                ix[c] = if (ix[c] + 1 == b.size) 0 else ix[c] + 1
                o += y
            }
            o *= 0.25f
            for (a in 0 until 2) {
                val b = ap[a]; val y = b[jx[a]]
                b[jx[a]] = o + y * 0.5f; o = y - o * 0.5f
                jx[a] = if (jx[a] + 1 == b.size) 0 else jx[a] + 1
            }
            return o
        }
    }

    companion object {
        private const val VOICES = 56
        private const val SQ2 = 1.2f
        private const val K = 1f / 32768f
        private const val CEILING = 0.86f
        private const val FADE_S = 0.35f
        fun ratio(from: Int, to: Int): Double = 2.0.pow((to - from) / 12.0)
    }
}
