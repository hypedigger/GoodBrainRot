package com.goodbrainrot.app.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Prépare une phrase à répéter : la voix de l'enfant, telle quelle, sauf s'il a choisi un déguisement ([VoiceMask]). On enlève ce qui gêne
 * (le grondement de la pièce, les silences du début et de la fin, le souffle entre deux mots) et on ramène la force à celle des
 * voix de l'appli, d'un seul geste pour toute la phrase. Un limiteur empêche tout pic : un cri ne ressort pas en cri.
 * Kotlin pur, sans Android : les tests l'écoutent.
 */
internal object VoiceFx {
    /** Ce qu'on entendra : le son, et les lèvres qui vont avec. */
    class Line(val pcm: FloatArray, val rate: Int, val lips: VoiceShape) { val ms: Float get() = pcm.size * 1000f / rate }

    /** Jamais au-dessus : environ 3 dB sous le maximum. */
    const val CEILING = 0.70f
    /** Force moyenne visée, celle des voix enregistrées de l'appli. */
    const val LOUDNESS = 0.135f
    /** Un murmure est relevé, mais pas au point d'entendre le souffle du micro. */
    private const val MOST = 10f

    /** [mic] faux : un son de l'appli, déjà propre. [mask] : le déguisement, appliqué sur la voix nettoyée, avant de régler sa force. */
    fun speak(input: FloatArray, rate: Int, mic: Boolean = true, mask: VoiceMask = VoiceMask.PLAIN): Line {
        val said = if (mic) trim(calm(rumble(input.copyOf(), rate), rate), rate) else input.copyOf()
        val x = if (mask == VoiceMask.PLAIN) said else mask.apply(said, rate).also { said.fill(0f) }
        val g = min(LOUDNESS / max(loudness(x, rate), 1e-5f), MOST); for (i in x.indices) x[i] *= g
        limit(x, rate); fade(x, rate)
        val lips = VoiceShape(rate, 1); for (s in x) lips.add(s)
        return Line(x, rate, lips)
    }

    private fun rms(x: FloatArray, from: Int, n: Int): Float { var s = 0f; val to = min(x.size, from + n); for (i in max(0, from) until to) s += x[i] * x[i]; return sqrt(s / max(1, n)) }

    /**
     * Sous 70 Hz, il n'y a pas de voix : seulement les pas, le vent et la main sur le téléphone. Le filtre passe dans un sens puis
     * dans l'autre : ses décalages s'annulent, et la voix garde exactement son onde.
     */
    private fun rumble(x: FloatArray, rate: Int): FloatArray {
        val k = 1f - exp(-2f * PI.toFloat() * 70f / rate); var a = 0f
        for (i in x.indices) { a += (x[i] - a) * k; x[i] -= a }
        a = 0f; for (i in x.indices.reversed()) { a += (x[i] - a) * k; x[i] -= a }
        return x
    }

    /** Baisse le souffle entre les mots, en douceur et en avance : ni début de mot mangé, ni fin coupée. */
    private fun calm(x: FloatArray, rate: Int): FloatArray {
        val hop = rate / 100; val n = x.size / hop; if (n < 12) return x
        val f = FloatArray(n) { rms(x, it * hop, hop) }; val s = f.sortedArray(); val open = min(s[n / 10] * 2f, s[n * 97 / 100] * 0.06f)
        val want = FloatArray(n) { i -> if ((max(0, i - 12)..min(n - 1, i + 5)).any { f[it] > open }) 1f else 0.25f }
        var g = want[0]; val k = 1f - exp(-1f / (0.015f * rate))
        for (i in x.indices) { g += (want[min(i / hop, n - 1)] - g) * k; x[i] *= g }
        return x
    }

    /** Sans les silences des bords ; un petit coussin d'air reste de chaque côté. */
    private fun trim(x: FloatArray, rate: Int): FloatArray {
        val hop = rate / 100; val n = x.size / hop; if (n < 12) return x
        val f = FloatArray(n) { rms(x, it * hop, hop) }; val least = f.max() * 0.05f; if (least < 1e-6f) return x
        val a = f.indexOfFirst { it > least }; val b = f.indexOfLast { it > least }
        return x.copyOfRange(max(0, (a - 7) * hop), min(x.size, (b + 15) * hop))
    }

    /** Force moyenne des moments où l'on parle (les silences ne comptent pas). */
    internal fun loudness(x: FloatArray, rate: Int): Float {
        val hop = rate / 50; val n = x.size / hop; if (n == 0) return rms(x, 0, x.size)
        val f = FloatArray(n) { rms(x, it * hop, hop) }; val top = f.max(); var s = 0f; var c = 0
        for (v in f) if (v > top * 0.18f) { s += v * v; c++ }
        return if (c == 0) 0f else sqrt(s / c)
    }

    /** Aucun échantillon au-dessus de [CEILING] : le gain baisse juste avant le pic et remonte en douceur. */
    private fun limit(x: FloatArray, rate: Int) {
        val b = max(1, rate / 1000); val n = x.size / b + 2
        val need = FloatArray(n) { k -> var p = 0f; for (i in k * b until min(x.size, (k + 1) * b)) p = max(p, abs(x[i])); if (p > CEILING) CEILING / p else 1f }
        val g = FloatArray(n) { k -> var m = 1f; for (j in max(0, k - 2)..min(n - 1, k + 4)) m = min(m, need[j]); m }
        for (k in 1 until n) g[k] = min(g[k], g[k - 1] + 0.012f)
        for (i in x.indices) { val k = i / b; val f = (i - k * b).toFloat() / b; x[i] = (x[i] * (g[k] + (g[min(k + 1, n - 1)] - g[k]) * f)).coerceIn(-CEILING, CEILING) }
    }

    private fun fade(x: FloatArray, rate: Int) { val n = min(x.size / 2, rate / 100); for (i in 0 until n) { val k = i.toFloat() / n; x[i] *= k; x[x.size - 1 - i] *= k } }
}
