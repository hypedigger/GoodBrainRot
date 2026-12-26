package com.goodbrainrot.app.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Les voix du perroquet farceur : la phrase de l'enfant, déguisée. Tout se calcule sur l'appareil, en mémoire.
 * Kotlin pur, sans Android : les tests l'écoutent.
 */
internal enum class VoiceMask {
    PLAIN, MOUSE, GIANT, ROBOT, CAVE, ALIEN, BACKWARDS;

    fun next(): VoiceMask = KEPT[(KEPT.indexOf(this) + 1) % KEPT.size]

    /** [x] déguisée ; [x] n'est pas modifiée. */
    fun apply(x: FloatArray, rate: Int): FloatArray = if (x.size < rate / 20) x.copyOf() else when (this) {
        PLAIN -> x.copyOf()
        MOUSE -> shift(x, rate, 1.62f, 0.92f)
        GIANT -> shift(x, rate, 0.62f, 1.12f)
        ROBOT -> robot(x, rate)
        CAVE -> cave(x, rate)
        ALIEN -> alien(shift(x, rate, 1.22f, 1f), rate)
        BACKWARDS -> x.reversedArray()
    }

    internal companion object {
        /** Les voix écoutées et gardées ; avec une seule, le bouton n'apparaît pas. */
        val KEPT: List<VoiceMask> = entries

        /** Plus aigu ou plus grave de [pitch], en gardant (à [slow] près) la durée : on étire, puis on relit à une autre vitesse. */
        fun shift(x: FloatArray, rate: Int, pitch: Float, slow: Float): FloatArray = read(stretch(x, rate, pitch * slow), pitch)

        /** Étire la durée de [k] sans changer la hauteur : de petits morceaux se recollent là où les ondes coïncident. */
        fun stretch(x: FloatArray, rate: Int, k: Float): FloatArray {
            val hop = rate / 60; val win = hop * 2; val seek = rate / 90; val n = max(win, (x.size * k).toInt()); val y = FloatArray(n + win)
            val w = FloatArray(win) { 0.5f - 0.5f * cos(2f * PI.toFloat() * it / win) }
            // du silence de chaque côté : aucune lecture ne sort du tableau
            val pad = win + seek + 4; val z = FloatArray(x.size + pad * 2 + win + hop); x.copyInto(z, pad); val end = z.size - win - 1
            var last = 0; var o = 0; var first = true
            while (o < n) {
                val want = (o / k).toInt(); var best = want
                if (!first) {
                    // la suite naturelle du morceau précédent : on cherche ce qui lui ressemble le plus
                    val go = min(last + hop + pad, end); var top = -1e9f; var d = -seek
                    while (d <= seek) {
                        var c = 0f; var e = 1e-6f; var i = 0; val from = (want + d + pad).coerceIn(0, end)
                        while (i < hop) { val a = z[from + i]; c += a * z[go + i]; e += a * a; i += 5 }
                        val s = c / sqrt(e); if (s > top) { top = s; best = want + d }; d += 3
                    }
                }
                val from = (best + pad).coerceIn(0, end)
                for (i in 0 until win) y[o + i] += z[from + i] * (if (first && i < hop) 1f else w[i])
                last = best; first = false; o += hop
            }
            return y.copyOf(n)
        }

        /** Relit [x] à la vitesse [v] ; vers l'aigu, un filtre retire d'abord ce qui grincerait. */
        fun read(x: FloatArray, v: Float): FloatArray {
            val n = (x.size / v).toInt(); val cut = min(1f, 1f / v) * 0.95f; val half = 12; val fine = 256
            // (le filtre est calculé une fois pour toutes, puis relu)
            val h = FloatArray((half + 1) * fine + 2) { val d = it.toFloat() / fine; val a = PI.toFloat() * d; if (d >= half) 0f else (if (d < 1e-4f) cut else sin(a * cut) / a) * (0.5f + 0.5f * cos(a / half)) }
            return FloatArray(n) { i ->
                val p = i * v; val b = floor(p).toInt(); var s = 0f; var g = 0f
                for (j in b - half + 1..b + half) {
                    val q = abs(p - j) * fine; val k = q.toInt(); val v0 = h[k]; val v1 = v0 + (h[k + 1] - v0) * (q - k)
                    g += v1; if (j in x.indices) s += x[j] * v1
                }
                s / g
            }
        }

        /** Une voix de robot : chaque petit morceau repart de zéro, à un rythme fixe ; la mélodie disparaît, les mots restent. */
        fun robot(x: FloatArray, rate: Int): FloatArray {
            var n = 256; while (n < rate / 40) n *= 2
            val hop = rate / 105; val y = FloatArray(x.size + n); val re = FloatArray(n); val im = FloatArray(n)
            val w = FloatArray(n) { 0.5f - 0.5f * cos(2f * PI.toFloat() * it / n) }
            var o = -n / 2
            while (o < x.size) {
                for (i in 0 until n) { re[i] = if (o + i in x.indices) x[o + i] * w[i] else 0f; im[i] = 0f }
                fft(re, im)
                for (i in 0 until n) { re[i] = sqrt(re[i] * re[i] + im[i] * im[i]); im[i] = 0f }
                fft(re, im)      // (spectre réel et pair : la même transformée revient au son)
                for (i in 0 until n) { val q = o + i; if (q in y.indices) y[q] += re[(i + n / 2) % n] / n * w[i] }
                o += hop
            }
            return y.copyOf(x.size)
        }

        /** Une grande grotte : la voix rebondit trois fois, puis se perd. */
        fun cave(x: FloatArray, rate: Int): FloatArray {
            val n = x.size + (rate * 1.7f).toInt(); val y = FloatArray(n) { if (it < x.size) x[it] else 0f }
            val wet = FloatArray(n)
            for ((ms, g) in listOf(43.7f to 0.80f, 53.1f to 0.78f, 61.3f to 0.76f, 71.9f to 0.74f)) {
                val d = (rate * ms / 1000f).toInt(); val b = FloatArray(d); var p = 0; var lp = 0f
                for (i in 0 until n) { val v = b[p]; lp += (v - lp) * 0.45f; b[p] = (if (i < x.size) x[i] else 0f) + lp * g; wet[i] += v * 0.16f; p = (p + 1) % d }
            }
            val e = (rate * 0.31f).toInt(); var lp = 0f
            for (i in 0 until n) { val far = if (i >= e) y[i - e] else 0f; lp += (far - lp) * 0.38f; y[i] = y[i] + lp * 0.48f }
            for (i in 0 until n) y[i] = y[i] * 0.85f + wet[i]
            return y
        }

        /** Venu d'ailleurs : la voix ondule et vibre comme une vieille soucoupe. */
        fun alien(x: FloatArray, rate: Int): FloatArray {
            val dep = rate * 0.0032f
            return FloatArray(x.size) { i ->
                val t = i.toFloat() / rate; val p = i - dep * (1f + sin(2f * PI.toFloat() * 6.2f * t)); val b = floor(p).toInt(); val f = p - b
                val a = if (b in x.indices) x[b] else 0f; val c = if (b + 1 in x.indices) x[b + 1] else 0f; val v = a + (c - a) * f
                v * (0.45f + 0.75f * sin(2f * PI.toFloat() * 78f * t))
            }
        }

        /** Transformée de Fourier rapide, sur place. */
        internal fun fft(re: FloatArray, im: FloatArray) {
            val n = re.size; var j = 0
            for (i in 1 until n) { var b = n shr 1; while (j and b != 0) { j = j xor b; b = b shr 1 }; j = j xor b; if (i < j) { var t = re[i]; re[i] = re[j]; re[j] = t; t = im[i]; im[i] = im[j]; im[j] = t } }
            var len = 2
            while (len <= n) {
                val h = len / 2; val a = -2.0 * PI / len
                for (k in 0 until h) {
                    val c = cos(a * k).toFloat(); val s = sin(a * k).toFloat(); var i = k
                    while (i < n) { val r = re[i + h] * c - im[i + h] * s; val m = re[i + h] * s + im[i + h] * c; re[i + h] = re[i] - r; im[i + h] = im[i] - m; re[i] += r; im[i] += m; i += len }
                }
                len *= 2
            }
        }
    }
}
