package com.goodbrainrot.app.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan

/** Ce que fait un bouton de guitare quand on le tourne (0 = rien, 1 = à fond). */
enum class AmpEffect { DRIVE, WAH, TREMOLO, ECHO, SWIRL, SHINE }

/**
 * L'ampli de la guitare : six cordes, chacune avec ses notes (une corde repincée étouffe la note d'avant), puis les
 * effets des boutons, qui agissent aussi sur les notes déjà lancées. Du calcul pur, sans Android : le même code
 * sert à l'écran et aux essais.
 */
class GuitarAmp(val rate: Int) {
    private class Voice {
        var data: ShortArray? = null
        var pos = 0.0; var step = 1.0; var gain = 0f
        var delay = 0; var hold = Int.MAX_VALUE
        var env = 1f; var damp = 1f
        var age = 0L
    }

    private class Strum(val string: Int, val data: ShortArray, val sr: Int, val ratio: Double, val gain: Float, val at: Long, val hold: Double)

    private val voices = Array(STRINGS) { Array(PER_STRING) { Voice() } }
    private var clock = 0L
    private val queue = java.util.concurrent.ConcurrentLinkedQueue<Strum>()
    /** Temps de l'ampli, en échantillons rendus : les airs y posent leurs notes à l'échantillon près. */
    @Volatile var time = 0L; private set
    @Volatile private var hush = false

    private val goal = FloatArray(AmpEffect.entries.size)
    private val now = FloatArray(AmpEffect.entries.size)
    /** Sélecteur de micro : -1 rond, 0 neutre, 1 brillant. */
    @Volatile var pickup = 0f
    private var pick = 0f

    fun set(effect: AmpEffect, value: Float) { goal[effect.ordinal] = value.coerceIn(0f, 1f) }
    fun clearEffects() { goal.fill(0f); pickup = 0f }

    /** Pince la corde [string] ; [at] : à quel moment ([time]), passé ou négatif = tout de suite ;
     * [hold] : durée tenue en secondes (négative = jusqu'au bout). */
    fun pluck(string: Int, data: ShortArray, sr: Int, ratio: Double, gain: Float = 1f, at: Long = -1L, hold: Double = -1.0) {
        if (data.size < 8) return
        queue.add(Strum(string.coerceIn(0, STRINGS - 1), data, sr, ratio, gain, at, hold))
    }

    /** Étouffe tout, en douceur. */
    fun silence() { queue.clear(); hush = true }

    /** Vrai s'il reste quelque chose à entendre (notes, écho). */
    val sounding: Boolean get() = tail > 0 || !queue.isEmpty()
    @Volatile private var tail = 0

    private var bus = FloatArray(0); private var sum = FloatArray(0)

    // état des filtres
    private val driveHp = FloatArray(STRINGS); private val driveIn = FloatArray(STRINGS); private val follow = FloatArray(STRINGS); private val last = FloatArray(STRINGS)
    private val cab1 = Biquad(); private val cab2 = Biquad(); private val wahF = Svf()
    private var wahT = 9f
    private var tremPh = 0f; private var swirlPh = 0f; private var shinePh = 0f
    private var warm = 0f; private var warm2 = 0f; private var thinHp = 0f; private var thinIn = 0f
    private var air = 0f
    private val mod = FloatArray(pow2(rate / 20)); private var modI = 0
    private var fbL = 0f; private var fbR = 0f
    private val echoL = FloatArray(max(1, (rate * ECHO_S).toInt())); private val echoR = FloatArray(echoL.size); private var echoI = 0
    private var ecL = 0f; private var ecR = 0f
    private var limit = 1f

    fun render(out: FloatArray, n: Int) {
        if (bus.size < n) { bus = FloatArray(n); sum = FloatArray(n) }
        take()
        for (i in goal.indices) now[i] += (goal[i] - now[i]) * min(1f, n / (rate * 0.03f))
        pick += (pickup - pick) * min(1f, n / (rate * 0.03f))
        val drive = now[AmpEffect.DRIVE.ordinal]
        java.util.Arrays.fill(sum, 0, n, 0f)
        for (s in 0 until STRINGS) if (mix(s, n)) saturate(s, drive, n)
        body(drive, n)
        space(out, n)
        time += n
    }

    private fun take() {
        if (hush) { hush = false; for (row in voices) for (v in row) if (v.data != null) { if (v.delay > 0) v.data = null else release(v, 0.05f) }; echoL.fill(0f); echoR.fill(0f) }
        while (true) {
            val s = queue.poll() ?: break
            val wait = max(0L, s.at - time).toInt()
            val row = voices[s.string]
            if (wait == 0) for (v in row) if (v.data != null && v.delay <= 0) release(v, 0.03f)
            val v = row.firstOrNull { it.data == null } ?: row.minByOrNull { it.age }!!
            v.data = s.data; v.pos = 0.0; v.step = s.ratio * s.sr / rate; v.gain = s.gain
            v.delay = wait; v.hold = if (s.hold < 0) Int.MAX_VALUE else (s.hold * rate).toInt()
            v.env = 1f; v.damp = damp(0.09f); v.age = ++clock
        }
    }
    private fun release(v: Voice, seconds: Float) { v.hold = 0; v.damp = damp(seconds) }
    private fun damp(seconds: Float) = exp(-1f / (seconds * 0.35f * rate))

    /** Les notes d'une corde, dans [bus]. Faux si la corde se tait. */
    private fun mix(s: Int, n: Int): Boolean {
        var any = false
        for (v in voices[s]) {
            val d = v.data ?: continue
            if (!any) { java.util.Arrays.fill(bus, 0, n, 0f); any = true }
            var i = 0
            if (v.delay > 0) {
                val k = min(n, v.delay); v.delay -= k; i = k
                if (v.delay > 0) continue
                for (o in voices[s]) if (o !== v && o.data != null && o.delay <= 0) release(o, 0.03f)
                wahT = 0f
            } else if (v.pos == 0.0) wahT = 0f
            val end = d.size - 3
            val fade = rate * 0.25f / v.step.toFloat()
            var pos = v.pos; var env = v.env
            while (i < n) {
                val k = pos.toInt()
                if (k >= end) { v.data = null; break }
                val f = (pos - k).toFloat()
                val y0 = d[max(0, k - 1)].toFloat(); val y1 = d[k].toFloat(); val y2 = d[k + 1].toFloat(); val y3 = d[k + 2].toFloat()
                val c1 = 0.5f * (y2 - y0); val c2 = y0 - 2.5f * y1 + 2f * y2 - 0.5f * y3; val c3 = 0.5f * (y3 - y0) + 1.5f * (y1 - y2)
                var y = ((c3 * f + c2) * f + c1) * f + y1
                if (end - k < fade) y *= (end - k) / fade
                if (v.hold != Int.MAX_VALUE) { if (v.hold <= 0) { env *= v.damp; if (env < 0.0008f) { v.data = null; break } } else v.hold-- }
                bus[i] += y * env * v.gain * K
                pos += v.step; i++
            }
            v.pos = pos; v.env = env
        }
        return any
    }

    /**
     * Saturation corde par corde : deux cordes qui sonnent ensemble grondent sans se brouiller, un accord posé au
     * hasard par un enfant reste beau. Calculée deux fois par échantillon (moins de sifflements dans l'aigu).
     */
    private fun saturate(s: Int, drive: Float, n: Int) {
        if (drive < 0.01f) { for (i in 0 until n) sum[i] += bus[i]; last[s] = bus[n - 1]; return }
        val pre = 2f + 70f * drive * drive
        val blend = min(1f, drive * 3.2f)
        val level = 0.30f / (1f + 0.35f * drive)
        val hp = 1f - 2f * PI.toFloat() * (60f + 90f * drive) / rate
        var h = driveHp[s]; var hin = driveIn[s]; var env = follow[s]; var l = last[s]
        for (i in 0 until n) {
            val x = bus[i]
            h = hp * (h + x - hin); hin = x
            val a = abs(x); env = if (a > env) a else env * 0.99985f
            // sous ce seuil il ne reste que le souffle de l'enregistrement : il ne doit pas gronder
            val gate = min(1f, env / 0.004f)
            val y = 0.5f * (curve((l + h) * 0.5f * pre) + curve(h * pre)) * level * gate
            l = h
            sum[i] += x * (1f - blend) + y * blend
        }
        driveHp[s] = h; driveIn[s] = hin; follow[s] = env; last[s] = l
    }
    /** Écrêtage doux, un peu plus ferme d'un côté : le grain d'une lampe. */
    private fun curve(x: Float): Float = if (x >= 0f) x / (1f + x) * 1.05f else x / (1f - 0.8f * x) * 0.9f

    /** Haut-parleur, micro choisi, wah et tremblement, sur la somme des cordes. */
    private fun body(drive: Float, n: Int) {
        val open = 15000f * (4300f / 15000f).pow(min(1f, drive * 2.5f))
        cab1.lowpass(min(open, rate * 0.45f), 0.8f, rate); cab2.lowpass(min(open * 1.25f, rate * 0.45f), 0.6f, rate)
        val wah = now[AmpEffect.WAH.ordinal]; val trem = now[AmpEffect.TREMOLO.ordinal]
        val tone = pick
        val lp = 1f - exp(-2f * PI.toFloat() * 950f / rate); val hc = 1f - 2f * PI.toFloat() * 520f / rate
        val dt = 1f / rate
        for (i in 0 until n) {
            var x = sum[i]
            if (drive > 0.01f) x = cab2.run(cab1.run(x))
            warm += (x - warm) * lp; warm2 += (warm - warm2) * lp
            thinHp = hc * (thinHp + x - thinIn); thinIn = x
            x = if (tone < 0f) x + (warm2 * 1.35f - x) * -tone else x + (thinHp * 1.5f - x) * tone
            if (wah > 0.01f) {
                // « wouah » : le filtre s'ouvre puis se referme à chaque note
                wahT += dt
                val open2 = if (wahT < 0.11f) wahT / 0.11f else exp(-(wahT - 0.11f) / 0.24f)
                if (i and 7 == 0) wahF.tune(330f * (1f + (2.5f + 4.5f * wah) * open2), 0.24f, rate)
                x = x * (1f - wah * 0.85f) + wahF.band(x) * wah * 1.5f
            }
            if (trem > 0.01f) {
                tremPh += (3.2f + 4.2f * trem) * dt; if (tremPh >= 1f) tremPh -= 1f
                x *= 1f - min(0.94f, trem * 1.25f) * (0.5f - 0.5f * cos(tremPh * TAU))
            }
            sum[i] = x
        }
    }

    /** Ce qui se passe entre les deux oreilles : scintillement, tourbillon, écho, puis le limiteur. */
    private fun space(out: FloatArray, n: Int) {
        val shine = now[AmpEffect.SHINE.ordinal]; val swirl = now[AmpEffect.SWIRL.ordinal]; val echo = now[AmpEffect.ECHO.ordinal]
        val dt = 1f / rate
        var peak = 0f
        val fb = 0.18f + 0.44f * echo; val wet = echo.pow(0.7f) * 0.72f
        val soft = 1f - exp(-2f * PI.toFloat() * 3200f / rate); val airK = 1f - exp(-2f * PI.toFloat() * 2600f / rate)
        val len = min(echoL.size, (rate * (0.26f + 0.12f * echo)).toInt())
        if (echoI >= len) echoI = 0
        val mask = mod.size - 1
        for (i in 0 until n) {
            val x = sum[i]
            modI = (modI + 1) and mask
            mod[modI] = x + (fbL + fbR) * 0.34f * swirl
            var l = x; var r = x
            if (shine > 0.01f) {
                shinePh += (0.7f + 0.9f * shine) * dt; if (shinePh >= 1f) shinePh -= 1f
                val a = tap((0.011f + 0.0042f * shine * sin(shinePh * TAU)) * rate, mask); val b = tap((0.015f + 0.0042f * shine * cos(shinePh * TAU)) * rate, mask)
                air += (x - air) * airK
                val top = (x - air) * 1.6f * shine
                l = x * (1f - 0.25f * shine) + a * shine * 0.85f + top; r = x * (1f - 0.25f * shine) + b * shine * 0.85f + top
            }
            if (swirl > 0.01f) {
                swirlPh += (0.16f + 0.75f * swirl) * dt; if (swirlPh >= 1f) swirlPh -= 1f
                val m = sin(swirlPh * TAU)
                fbL = tap((0.0034f + 0.0029f * m) * rate, mask); fbR = tap((0.0034f - 0.0029f * m) * rate, mask)
                val p = 0.45f * swirl * m
                l = (l * (1f - 0.35f * swirl) + fbL * 0.8f * swirl) * (1f - p); r = (r * (1f - 0.35f * swirl) + fbR * 0.8f * swirl) * (1f + p)
            } else { fbL = 0f; fbR = 0f }
            if (echo > 0.01f || tail > 0) {
                val el = echoL[echoI]; val er = echoR[echoI]
                // la répétition passe d'une oreille à l'autre et s'adoucit à chaque fois
                ecL += (el - ecL) * soft; ecR += (er - ecR) * soft
                echoL[echoI] = (if (echo > 0.01f) (l + r) * 0.5f else 0f) + ecR * fb + 1e-18f; echoR[echoI] = ecL * fb + 1e-18f * 0.5f
                if (++echoI >= len) echoI = 0
                l += (ecL + ecR * 0.25f) * wet; r += (ecR + ecL * 0.25f) * wet
            }
            l *= OUT; r *= OUT
            val pk = max(abs(l), abs(r)); if (pk > peak) peak = pk
            val want = if (pk > 0.86f) 0.86f / pk else 1f
            limit = if (want < limit) limit + (want - limit) * 0.3f else min(1f, limit + 1.6f / rate)
            out[i * 2] = clip(l * limit); out[i * 2 + 1] = clip(r * limit)
        }
        val alive = peak > 0.0004f || voices.any { row -> row.any { it.data != null } }
        tail = if (alive) (rate * 1.2f).toInt() else max(0, tail - n)
    }
    private fun tap(delay: Float, mask: Int): Float {
        val d = delay.toInt(); val f = delay - d
        val a = mod[(modI - d) and mask]; val b = mod[(modI - d - 1) and mask]
        return a + (b - a) * f
    }
    private fun clip(x: Float): Float = if (abs(x) < 0.8f) x else { val s = if (x < 0f) -1f else 1f; s * (0.8f + 0.19f * (1f - exp(-(abs(x) - 0.8f) / 0.19f))) }

    private class Biquad {
        private var b0 = 1f; private var b1 = 0f; private var b2 = 0f; private var a1 = 0f; private var a2 = 0f
        private var z1 = 0f; private var z2 = 0f
        fun lowpass(f: Float, q: Float, rate: Int) {
            val w = 2.0 * PI * f / rate; val al = sin(w) / (2 * q); val c = cos(w); val a0 = 1 + al
            b0 = ((1 - c) / 2 / a0).toFloat(); b1 = ((1 - c) / a0).toFloat(); b2 = b0; a1 = (-2 * c / a0).toFloat(); a2 = ((1 - al) / a0).toFloat()
        }
        fun run(x: Float): Float { val y = b0 * x + z1; z1 = b1 * x - a1 * y + z2; z2 = b2 * x - a2 * y; return y }
    }
    /** Filtre à variable d'état : reste stable quand on le balaie vite. */
    private class Svf {
        private var g = 0.1f; private var k = 0.5f; private var i1 = 0f; private var i2 = 0f
        fun tune(f: Float, damping: Float, rate: Int) { g = tan(PI.toFloat() * min(f, rate * 0.42f) / rate); k = damping }
        fun band(x: Float): Float {
            val h = (x - (g + k) * i1 - i2) / (1f + g * (g + k)); val b = g * h + i1; i1 = g * h + b; val l = g * b + i2; i2 = g * b + l
            return b
        }
    }

    companion object {
        const val STRINGS = 6
        private const val PER_STRING = 4
        private const val K = 1f / 32768f
        private const val OUT = 0.9f
        private const val ECHO_S = 0.40f
        private const val TAU = (2 * PI).toFloat()
        private fun pow2(n: Int): Int { var k = 1; while (k < n) k *= 2; return k }
    }
}
