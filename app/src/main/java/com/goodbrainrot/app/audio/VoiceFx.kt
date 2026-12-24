package com.goodbrainrot.app.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Les voix du perroquet farceur, dans l'ordre des boutons. */
enum class FunVoice { MOUSE, ROBOT, BEAR, GIANT, HELIUM, ECHO }

/**
 * Transforme une voix sur le téléphone, sans aucune bibliothèque. Kotlin pur, sans Android : les tests l'écoutent.
 *
 * On découpe la voix période par période (un petit grain par battement des cordes vocales), puis on repose les grains :
 *  - plus serrés ou plus espacés : la voix monte ou descend ;
 *  - chacun lu plus vite ou plus lentement : la gorge rapetisse (souris) ou grandit (géant), sans toucher à la hauteur ;
 *  - posés à cadence fixe : le robot, qui n'a qu'une note.
 * Le volume est ensuite ramené à celui des voix de l'appli, et un limiteur empêche tout pic : un cri ne ressort pas en cri.
 */
internal object VoiceFx {
    /** Ce qu'on entendra : le son, les lèvres (sans l'écho), et l'écart entre deux échos (0 : pas d'écho). */
    class Line(val pcm: FloatArray, val rate: Int, val lips: VoiceShape, val echoMs: Int) { val ms: Float get() = pcm.size * 1000f / rate }

    /** [pitch] hauteur, [throat] taille de la gorge (> 1 : plus petite), [slow] durée, [growl] grognement, [shake] tremblement. */
    private class Recipe(val pitch: Float, val throat: Float, val slow: Float = 1f, val growl: Float = 0f, val shake: Float = 0f, val note: Float = 0f)

    private fun recipe(v: FunVoice) = when (v) {
        FunVoice.MOUSE -> Recipe(1.85f, 1.30f, 0.90f, shake = 0.035f)
        FunVoice.ROBOT -> Recipe(1f, 0.96f, 1.04f, note = 138f)
        FunVoice.BEAR -> Recipe(0.60f, 0.78f, 1.06f, growl = 0.45f)
        FunVoice.GIANT -> Recipe(0.44f, 0.64f, 1.28f, growl = 0.12f)
        FunVoice.HELIUM -> Recipe(1.28f, 1.62f, 0.96f)
        FunVoice.ECHO -> Recipe(1f, 1f)
    }

    /** Jamais au-dessus : environ 3 dB sous le maximum. */
    const val CEILING = 0.70f
    /** Force moyenne visée, celle des voix enregistrées de l'appli. */
    const val LOUDNESS = 0.135f
    const val ECHO_MS = 360

    fun speak(input: FloatArray, rate: Int, voice: FunVoice): Line {
        val clean = clean(input, rate)
        val r = recipe(voice)
        var x = if (voice == FunVoice.ECHO) clean else regrain(clean, rate, r)
        when (voice) {
            FunVoice.MOUSE, FunVoice.HELIUM -> lowpass(x, rate, 7_800f)
            FunVoice.BEAR -> { lowpass(x, rate, 4_200f); warm(x, 1.9f) }
            FunVoice.GIANT -> { lowpass(x, rate, 3_400f); warm(x, 1.6f) }
            FunVoice.ROBOT -> x = metal(x, rate)
            FunVoice.ECHO -> Unit
        }
        level(x, rate)
        val lips = VoiceShape(rate, 1); for (s in x) lips.add(s)
        x = when (voice) {
            FunVoice.ECHO -> hall(mountain(x, rate), rate, 0.55f, 0.10f)
            FunVoice.GIANT -> hall(x, rate, 1.5f, 0.24f)
            FunVoice.BEAR -> hall(x, rate, 0.5f, 0.08f)
            else -> x
        }
        limit(x, rate); fade(x, rate)
        return Line(x, rate, lips, if (voice == FunVoice.ECHO) ECHO_MS else 0)
    }

    // ------------------------------------------------------------------ préparation
    /** Sans grondement, sans souffle dans les silences. */
    private fun clean(input: FloatArray, rate: Int): FloatArray {
        val x = input.copyOf()
        val k = 1f - exp(-2f * PI.toFloat() * 75f / rate); var a = 0f; var b = 0f
        for (i in x.indices) { a += (x[i] - a) * k; val y = x[i] - a; b += (y - b) * k; x[i] = y - b }
        val hop = rate / 100; val n = x.size / hop
        if (n < 8) return x
        val f = FloatArray(n) { rms(x, it * hop, hop) }
        val sorted = f.sortedArray(); val noise = sorted[n / 10]; val top = sorted[n * 97 / 100]
        val open = min(noise * 2.4f, top * 0.10f)
        var g = 1f; val up = 1f - exp(-1f / (0.004f * rate)); val down = 1f - exp(-1f / (0.060f * rate))
        for (i in x.indices) {
            val want = if (f[min(i / hop, n - 1)] > open || f[min(i / hop + 1, n - 1)] > open) 1f else 0.10f
            g += (want - g) * (if (want > g) up else down); x[i] *= g
        }
        return x
    }

    private fun rms(x: FloatArray, from: Int, n: Int): Float { var s = 0f; val to = min(x.size, from + n); for (i in max(0, from) until to) s += x[i] * x[i]; return sqrt(s / max(1, n)) }

    // ------------------------------------------------------------------ hauteur
    /** Durée d'une période (en échantillons) toutes les 8 ms ; 0 : pas de note (souffle, « s », silence). */
    internal class Pitch(x: FloatArray, rate: Int) {
        val hop = rate / 125
        val period: FloatArray
        init {
            // (la hauteur se mesure bien assez sur un son allégé, quatre fois plus vite)
            val dec = max(1, (rate / 11_025f).roundToInt()); val r = rate / dec; val n = x.size / dec
            val y = FloatArray(n) { var s = 0f; for (k in 0 until dec) s += x[it * dec + k]; s / dec }
            val lo = max(3, r / 750); val hi = r / 72; val win = r / 45
            var peak = 0f; for (v in y) peak = max(peak, abs(v))
            val quiet = (peak * 0.02f).let { it * it }
            val d = FloatArray(hi + 2)
            val raw = FloatArray(x.size / hop + 1) { f ->
                val c = f * hop / dec - (win + hi) / 2
                if (c < 0 || c + win + hi + 2 >= n) return@FloatArray 0f
                var e = 0f; for (i in c until c + win) e += y[i] * y[i]
                if (e / win < quiet) return@FloatArray 0f
                var run = 0f
                for (l in 1..hi + 1) {
                    var s = 0f; for (i in c until c + win) { val q = y[i] - y[i + l]; s += q * q }
                    run += s; d[l] = if (run > 0f) s * l / run else 1f
                }
                var best = 0
                for (l in lo..hi) if (d[l] < 0.16f && d[l] <= d[l + 1]) { best = l; break }
                if (best == 0) { best = lo; for (l in lo..hi) if (d[l] < d[best]) best = l; if (d[best] > 0.34f) return@FloatArray 0f }
                val a = d[best - 1]; val b = d[best]; val z = d[best + 1]; val q = a - 2f * b + z
                (best + if (q > 1e-6f) (0.5f * (a - z) / q).coerceIn(-0.5f, 0.5f) else 0f) * dec
            }
            // une mesure isolée à l'octave est une erreur : le voisinage l'emporte
            period = FloatArray(raw.size) { f ->
                val near = ArrayList<Float>(7); for (k in f - 3..f + 3) if (k in raw.indices && raw[k] > 0f) near.add(raw[k])
                if (near.size < 3) 0f else { near.sort(); val m = near[near.size / 2]; if (raw[f] == 0f) (if (near.size >= 5) m else 0f) else if (raw[f] > m * 1.4f || raw[f] < m * 0.7f) m else raw[f] }
            }
        }
        fun at(i: Int): Float = period[(i / hop).coerceIn(0, period.size - 1)]
    }

    // ------------------------------------------------------------------ les grains
    private fun regrain(x: FloatArray, rate: Int, r: Recipe): FloatArray {
        val n = x.size; val pitch = Pitch(x, rate)
        // ---- un repère par période, sur la pointe de l'onde (adoucie, pour ne pas sauter d'une bosse à l'autre)
        val half = rate / 1_600; val sum = DoubleArray(n + 1); var cube = 0.0
        for (i in 0 until n) { sum[i + 1] = sum[i] + x[i]; cube += x[i].toDouble() * x[i] * x[i] }
        val sign = if (cube < 0) -1f else 1f
        fun soft(i: Int): Float { val a = max(0, i - half); val b = min(n, i + half + 1); return ((sum[b] - sum[a]) / (b - a)).toFloat() * sign }
        var at = IntArray(1024); var per = FloatArray(1024); var sung = BooleanArray(1024); var count = 0
        val puff = rate * 0.005f; var t = 0f; var before = false
        while (t < n) {
            val p = pitch.at(t.toInt()); var c = t.toInt()
            if (p > 0f) {
                val w = (p * if (before) 0.16f else 0.5f).toInt(); val mid = if (before) c else c + w
                var top = -9f; for (i in max(0, mid - w)..min(n - 1, mid + w)) { val s = soft(i); if (s > top) { top = s; c = i } }
            }
            if (count == at.size) { at = at.copyOf(count * 2); per = per.copyOf(count * 2); sung = sung.copyOf(count * 2) }
            at[count] = c; per[count] = if (p > 0f) p else puff; sung[count] = p > 0f; count++
            before = p > 0f
            t = max(t + 1f, c + per[count - 1])
        }
        if (count == 0) return x
        // ---- les mêmes grains, reposés autrement
        val long = (n * r.slow).toInt(); val out = FloatArray(long + rate / 20); val load = FloatArray(out.size)
        val rnd = java.util.Random(7); var u = 0f; var k = 0; var turn = 0
        while (u < long) {
            val want = u / r.slow
            while (k + 1 < count && abs(at[k + 1] - want) <= abs(at[k] - want)) k++
            val p = per[k]; val voiced = sung[k]
            var step = p; var reach = p
            if (voiced) {
                step = if (r.note > 0f) rate / r.note else p / (r.pitch * (1f + r.shake * sin(2f * PI.toFloat() * 7.5f * u / rate)))
                if (r.growl > 0f) step *= 1f + 0.05f * r.growl * (rnd.nextFloat() - 0.5f) * 2f
                reach = max(p / r.throat, step * 0.62f)
            }
            val gain = if (voiced && turn++ % 2 == 1) 1f - r.growl else 1f
            // (un souffle répété devient une note : on le retourne une fois sur deux)
            val dir = if (!voiced && turn++ % 2 == 1) -r.throat else r.throat
            val h = reach.toInt(); val o = u.toInt(); val c = at[k]
            for (j in -h..h) {
                val i = o + j; if (i < 0 || i >= out.size) continue
                val s = c + j * dir; val a = s.toInt(); if (s < 0f || a + 1 >= n) continue
                val w = 0.5f + 0.5f * cos(PI.toFloat() * j / (h + 1))
                out[i] += w * gain * (x[a] + (x[a + 1] - x[a]) * (s - a)); load[i] += w
            }
            u += max(8f, step)
        }
        for (i in out.indices) out[i] /= max(load[i], 0.60f)
        return out
    }

    // ------------------------------------------------------------------ matières
    private fun lowpass(x: FloatArray, rate: Int, hz: Float) { val k = 1f - exp(-2f * PI.toFloat() * hz / rate); var a = 0f; var b = 0f; for (i in x.indices) { a += (x[i] - a) * k; b += (a - b) * k; x[i] = b } }

    /** Une voix grave ne passe pas dans un petit haut-parleur : ses harmoniques, si. */
    private fun warm(x: FloatArray, drive: Float) {
        var peak = 1e-4f; for (v in x) peak = max(peak, abs(v))
        for (i in x.indices) { val v = x[i] / peak * drive; x[i] = peak * (v / sqrt(1f + v * v) + 0.16f * v * v / (1f + v * v)) }
    }

    /** Le robot : une boîte de métal qui résonne, un bourdonnement, des marches dans le son. */
    private fun metal(x: FloatArray, rate: Int): FloatArray {
        val d1 = (rate * 0.0061f).toInt(); val d2 = (rate * 0.0089f).toInt(); val y = FloatArray(x.size + rate / 12)
        var peak = 1e-4f; for (v in x) peak = max(peak, abs(v))
        val hold = max(1, rate / 11_000); var kept = 0f
        for (i in y.indices) {
            val s = if (i < x.size) x[i] / peak else 0f
            val ring = s * (0.62f + 0.48f * sin(2f * PI.toFloat() * 58f * i / rate))
            y[i] = ring + (if (i >= d1) 0.34f * y[i - d1] else 0f) - (if (i >= d2) 0.26f * y[i - d2] else 0f)
        }
        for (i in y.indices) { if (i % hold == 0) kept = (y[i] * 36f).roundToInt() / 36f; y[i] = (0.55f * y[i] + 0.45f * kept) * peak }
        lowpass(y, rate, 6_500f)
        return y
    }

    /** L'écho de la montagne : la phrase entière revient, de plus en plus loin. */
    private fun mountain(x: FloatArray, rate: Int): FloatArray {
        val d = rate * ECHO_MS / 1000; val out = x.copyOf(x.size + d * 4)
        val far = x.copyOf(); var g = 0.62f
        for (k in 1..4) { lowpass(far, rate, 4_600f - 800f * k); for (i in far.indices) out[i + d * k] += far[i] * g; g *= 0.60f }
        return out
    }

    /** Une salle : quatre échos serrés qui se mélangent, de moins en moins brillants. */
    private fun hall(x: FloatArray, rate: Int, seconds: Float, wet: Float): FloatArray {
        val out = x.copyOf(x.size + (rate * seconds * 0.7f).toInt()); val rev = FloatArray(out.size)
        for (ms in floatArrayOf(29.7f, 37.1f, 41.1f, 43.7f)) {
            val d = (rate * ms / 1000f).toInt(); val line = FloatArray(d); val fb = Math.pow(10.0, -3.0 * ms / 1000.0 / seconds).toFloat(); var low = 0f; var p = 0
            for (i in out.indices) { val v = line[p]; low += (v - low) * 0.45f; line[p] = (if (i < x.size) x[i] else 0f) + low * fb; rev[i] += v * 0.5f; if (++p == d) p = 0 }
        }
        for (ms in floatArrayOf(5f, 1.7f)) {
            val d = (rate * ms / 1000f).toInt(); val line = FloatArray(d); var p = 0
            for (i in rev.indices) { val v = line[p]; val y = v - 0.7f * rev[i]; line[p] = rev[i] + 0.7f * y; rev[i] = y; if (++p == d) p = 0 }
        }
        for (i in out.indices) out[i] += rev[i] * wet
        return out
    }

    // ------------------------------------------------------------------ volume
    /** Un murmure et un cri ressortent à la même force. */
    private fun level(x: FloatArray, rate: Int) {
        val g = min(LOUDNESS / max(loudness(x, rate), 1e-5f), 14f)
        for (i in x.indices) x[i] *= g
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
