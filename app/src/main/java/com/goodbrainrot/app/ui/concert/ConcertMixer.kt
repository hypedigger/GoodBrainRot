package com.goodbrainrot.app.ui.concert

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin

/** Un son enregistré, mono ou stéréo (entrelacé) : [data] en 16 bits à [sr] Hz ; il commence à [head] trames du début. */
class Pcm(val data: ShortArray, val sr: Int, val ch: Int = 1) {
    val frames = data.size / ch
    /** Début utile, trois millisecondes avant le premier bruit : certains décodeurs ajoutent un court silence. */
    val head: Int
    init {
        var peak = 0
        for (s in data) { val a = abs(s.toInt()); if (a > peak) peak = a }
        var i = 0
        while (i < data.size && abs(data[i].toInt()) < peak * 0.05f) i++
        head = max(0, i / ch - sr * 3 / 1000)
    }
}

/**
 * Table de mixage de la scène : des voix (un son, une hauteur, une place entre gauche et droite) dans une même salle, puis
 * un compresseur doux qui lie le groupe et un limiteur qui voit venir les crêtes. Du calcul pur : chaque voix démarre à
 * l'échantillon près, sans la gigue des lecteurs du téléphone.
 */
class ConcertMixer(val rate: Int) {
    private class Voice {
        var pcm: Pcm? = null
        var pos = 0.0; var step = 1.0
        var gl = 0f; var gr = 0f; var send = 0f
        var delay = 0; var hold = Int.MAX_VALUE       // échantillons avant l'attaque, puis avant l'étouffoir
        var env = 1f; var damp = 1f
        var tone = 1f; var lpL = 0f; var lpR = 0f
        var group = 0; var age = 0L
    }

    private val voices = Array(VOICES) { Voice() }
    private var clock = 0L
    private val hall = Hall(rate)
    private val master = Master(rate)
    private var dryL = FloatArray(0); private var dryR = FloatArray(0); private var wetL = FloatArray(0); private var wetR = FloatArray(0)

    val playing: Int get() = voices.count { it.pcm != null }
    /** Retard fixe du limiteur, en trames : moins de deux millisecondes. */
    val latency: Int get() = master.look

    /**
     * [ratio] : hauteur (1 = telle quelle) ; [pan] de -1 à 1 ; [send] : part envoyée dans la salle ; [delay] et [hold] en
     * secondes ; [group] non nul : une nouvelle voix du même groupe étouffe la précédente (la basse, une corde de guitare) ;
     * [tone] de 0 à 1 : un jeu doux est aussi plus sombre.
     */
    fun play(pcm: Pcm, ratio: Double, gain: Float, pan: Float, send: Float, delay: Double = 0.0, hold: Double = -1.0, group: Int = 0, release: Float = 0.12f, tone: Float = 1f) {
        if (pcm.data.isEmpty()) return
        val v = voices.firstOrNull { it.pcm == null } ?: voices.minByOrNull { it.age }!!
        v.pcm = pcm; v.pos = pcm.head.toDouble(); v.step = ratio * pcm.sr / rate
        val a = (pan.coerceIn(-1f, 1f) + 1f) * PI.toFloat() / 4f
        v.gl = gain * cos(a) * SQ2; v.gr = gain * sin(a) * SQ2; v.send = send
        v.delay = (delay * rate).toInt(); v.hold = if (hold < 0) Int.MAX_VALUE else (hold * rate).toInt() + v.delay
        v.tone = if (tone >= 1f) 1f else 1f - exp(-6.2831855f * (900f * 14f.pow(tone.coerceAtLeast(0f))) / rate); v.lpL = 0f; v.lpR = 0f
        v.env = 1f; v.damp = exp(-1f / (release * 0.35f * rate)); v.group = group; v.age = ++clock
    }

    /** Étouffe (en [release] secondes) les voix du groupe ; [after] : dans tant de secondes, quand la suivante part. */
    fun choke(group: Int, release: Float = 0.1f, after: Double = 0.0) {
        for (v in voices) if (v.pcm != null && v.group == group && v.delay <= 0) { v.hold = min(v.hold, (after * rate).toInt()); v.damp = exp(-1f / (release * 0.35f * rate)) }
    }
    /** Le plus fort coup de frein du limiteur depuis le début (1 : il n'a rien fait). */
    val hardestCut: Float get() = master.lowest
    fun silence() { for (v in voices) v.pcm = null; hall.clear() }

    /** Mélange [n] trames stéréo dans [out] (gauche, droite, gauche…). */
    fun render(out: FloatArray, n: Int) {
        if (dryL.size < n) { dryL = FloatArray(n); dryR = FloatArray(n); wetL = FloatArray(n); wetR = FloatArray(n) }
        for (b in arrayOf(dryL, dryR, wetL, wetR)) java.util.Arrays.fill(b, 0, n, 0f)
        for (v in voices) mix(v, n)
        hall.process(wetL, wetR, dryL, dryR, n)
        master.process(dryL, dryR, out, n)
    }

    private fun mix(v: Voice, n: Int) {
        val p = v.pcm ?: return
        val d = p.data; val two = p.ch == 2; val last = p.frames - 3
        var i = 0
        if (v.delay > 0) { val k = min(n, v.delay); v.delay -= k; if (v.hold != Int.MAX_VALUE) v.hold -= k; i = k }
        var pos = v.pos; val step = v.step
        val gl = v.gl * K; val gr = v.gr * K; val sd = v.send; val tone = v.tone
        var env = v.env; var lpL = v.lpL; var lpR = v.lpR
        val tail = p.sr * FADE_S
        while (i < n) {
            val k = pos.toInt()
            if (k >= last) { v.pcm = null; return }
            // interpolation cubique (Hermite) : les notes transposées restent claires
            val f = (pos - k).toFloat()
            var l: Float; var r: Float
            if (two) { l = cubic(d, max(0, k - 1) * 2, k * 2, k * 2 + 2, k * 2 + 4, f); r = cubic(d, max(0, k - 1) * 2 + 1, k * 2 + 1, k * 2 + 3, k * 2 + 5, f) }
            else { l = cubic(d, max(0, k - 1), k, k + 1, k + 2, f); r = l }
            if (tone < 1f) { lpL += tone * (l - lpL); l = lpL; lpR += tone * (r - lpR); r = lpR }
            val left = last - k
            var g = if (left < tail) left / tail else 1f
            if (v.hold != Int.MAX_VALUE) { if (v.hold <= 0) { env *= v.damp; if (env < 0.0006f) { v.pcm = null; return } } else v.hold-- }
            g *= env
            l *= g * gl; r *= g * gr
            dryL[i] += l; dryR[i] += r; wetL[i] += l * sd; wetR[i] += r * sd
            pos += step; i++
        }
        v.pos = pos; v.env = env; v.lpL = lpL; v.lpR = lpR
    }
    private fun cubic(d: ShortArray, a: Int, b: Int, c: Int, e: Int, f: Float): Float {
        val y0 = d[a].toFloat(); val y1 = d[b].toFloat(); val y2 = d[c].toFloat(); val y3 = d[e].toFloat()
        val c1 = 0.5f * (y2 - y0); val c2 = y0 - 2.5f * y1 + 2f * y2 - 0.5f * y3; val c3 = 0.5f * (y3 - y0) + 1.5f * (y1 - y2)
        return ((c3 * f + c2) * f + c1) * f + y1
    }

    /**
     * La salle : une petite salle de bois. Premières réflexions (différentes à gauche et à droite), puis huit lignes à
     * retard bouclées l'une dans l'autre ; les aigus s'y éteignent plus vite que le reste, les graves n'y entrent pas.
     */
    private class Hall(rate: Int) {
        private val k = rate / 1000f
        private val pre = Array(2) { FloatArray((60 * k).toInt() + 1) }; private var ip = 0
        private val early = arrayOf(
            floatArrayOf(7.3f, 0.42f, 12.9f, 0.34f, 19.7f, 0.27f, 27.1f, 0.20f, 38.3f, 0.14f), floatArrayOf(8.9f, 0.40f, 14.3f, 0.32f, 22.3f, 0.26f, 31.7f, 0.18f, 41.9f, 0.13f))
        private val tap = Array(2) { c -> IntArray(5) { (early[c][it * 2] * k).toInt() } }
        private val late = (16 * k).toInt()
        private val ap = Array(2) { c -> floatArrayOf(4.7f + c * 0.4f, 8.3f - c * 0.5f, 12.1f + c * 0.7f).map { FloatArray((it * k).toInt()) } }
        private val ia = Array(2) { IntArray(3) }
        private val ms = floatArrayOf(31.3f, 37.9f, 42.7f, 47.3f, 53.9f, 60.7f, 66.1f, 73.7f)
        private val line = Array(8) { FloatArray((ms[it] * k).toInt() + 16) }
        private val len = IntArray(8) { (ms[it] * k).toInt() }
        private val fb = FloatArray(8) { 10f.pow(-3f * ms[it] / 1000f / SECONDS) }
        private val lp = FloatArray(8); private val il = IntArray(8); private val y = FloatArray(8)
        private val hp = FloatArray(2); private val hpIn = FloatArray(2)
        private val cut = 1f - exp(-6.2831855f * 5200f / rate); private val low = exp(-6.2831855f * 190f / rate)
        private var phase = 0f; private val turn = 6.2831855f * 0.43f / rate

        fun clear() { for (b in line) b.fill(0f); for (c in 0..1) { pre[c].fill(0f); for (b in ap[c]) b.fill(0f) }; lp.fill(0f) }

        fun process(inL: FloatArray, inR: FloatArray, l: FloatArray, r: FloatArray, n: Int) {
            for (i in 0 until n) {
                var eL = 0f; var eR = 0f; var dL = 0f; var dR = 0f
                for (c in 0..1) {
                    val x = if (c == 0) inL[i] else inR[i]
                    hp[c] = low * (hp[c] + x - hpIn[c]); hpIn[c] = x
                    val p = pre[c]; p[ip] = hp[c]
                    var e = 0f
                    for (t in 0 until 5) { var j = ip - tap[c][t]; if (j < 0) j += p.size; e += p[j] * early[c][t * 2 + 1] }
                    var j = ip - late; if (j < 0) j += p.size
                    var s = p[j]
                    for (a in 0 until 3) { val b = ap[c][a]; val q = b[ia[c][a]]; val w = s + q * -0.6f; b[ia[c][a]] = w; s = q + w * 0.6f; if (++ia[c][a] == b.size) ia[c][a] = 0 }
                    if (c == 0) { eL = e; dL = s } else { eR = e; dR = s }
                }
                if (++ip == pre[0].size) ip = 0
                phase += turn; if (phase > 6.2831855f) phase -= 6.2831855f
                val m = 3f + 2.6f * sin(phase); val m0 = m.toInt(); val mf = m - m0
                var sum = 0f
                for (q in 0 until 8) {
                    val b = line[q]; var j = il[q] - len[q]; if (j < 0) j += b.size
                    var v = b[j]
                    // deux lignes respirent un peu : pas de résonance métallique
                    if (q == 2 || q == 5) { var a = il[q] - len[q] + m0; if (a < 0) a += b.size; if (a >= b.size) a -= b.size; val a2 = if (a + 1 == b.size) 0 else a + 1; v = b[a] + (b[a2] - b[a]) * mf }
                    lp[q] += cut * (v - lp[q]); y[q] = lp[q] * fb[q]; sum += y[q]
                }
                sum *= 0.25f
                for (q in 0 until 8) { line[q][il[q]] = y[q] - sum + (if (q and 1 == 0) dL else dR) * 0.5f + 1e-18f; if (++il[q] == line[q].size) il[q] = 0 }
                l[i] += eL * 0.55f + (y[0] + y[2] - y[5] + y[6]) * 0.62f; r[i] += eR * 0.55f + (y[1] - y[4] + y[3] + y[7]) * 0.62f
            }
        }
        private companion object { const val SECONDS = 1.15f }
    }

    /** Le bus : compresseur 2:1 lent (le groupe se tient), puis limiteur à lecture anticipée (rien n'écrête). */
    private class Master(private val rate: Int) {
        val look = rate * 3 / 2000
        private val dl = FloatArray(look); private val dr = FloatArray(look); private val win = FloatArray(look) { 1f }
        private var i0 = 0; private var sum = look.toDouble()
        private var power = 0f; private var sideL = 0f; private var sideIn = 0f; private var glue = 1f; private var want = 1f
        private var held = 1f; private var hold = 0; var lowest = 1f; private set
        private val rms = 1f - exp(-1f / (0.012f * rate)); private val att = 1f - exp(-1f / (0.025f * rate)); private val rel = 1f - exp(-1f / (0.22f * rate))
        private val up = 1f - exp(-1f / (0.12f * rate)); private val hp = exp(-6.2831855f * 110f / rate)

        fun process(l: FloatArray, r: FloatArray, out: FloatArray, n: Int) {
            for (i in 0 until n) {
                val m = (l[i] + r[i]) * 0.5f
                sideL = hp * (sideL + m - sideIn); sideIn = m
                power += rms * (sideL * sideL - power)
                if (i and 15 == 0) {
                    val over = 10f * log10(power + 1e-9f) - THRESHOLD
                    // coude adouci sur six décibels
                    val cutDb = if (over <= -3f) 0f else if (over < 3f) (over + 3f) * (over + 3f) / 12f * 0.5f else over * 0.5f
                    want = 10f.pow(-cutDb / 20f)
                }
                glue += (if (want < glue) att else rel) * (want - glue)
                val a = l[i] * glue * MAKEUP; val b = r[i] * glue * MAKEUP
                val pk = max(abs(a), abs(b)); val g = if (pk > CEILING) CEILING / pk else 1f
                if (g <= held) { held = g; hold = look; if (g < lowest) lowest = g } else if (hold > 0) hold-- else held += up * (1f - held)
                sum += held - win[i0]; win[i0] = held
                val gain = (sum / look).toFloat()
                out[i * 2] = (dl[i0] * gain).coerceIn(-0.98f, 0.98f); out[i * 2 + 1] = (dr[i0] * gain).coerceIn(-0.98f, 0.98f)
                dl[i0] = a; dr[i0] = b; if (++i0 == look) { i0 = 0; if (held == 1f && hold == 0) { var s = 0.0; for (w in win) s += w; sum = s } }
            }
        }
        private companion object { const val THRESHOLD = -21f; const val MAKEUP = 1.45f; const val CEILING = 0.84f }
    }

    companion object {
        private const val VOICES = 72
        private const val SQ2 = 1.4142135f
        private const val K = 1f / 32768f
        private const val FADE_S = 0.12f
        fun ratio(from: Int, to: Int): Double = 2.0.pow((to - from) / 12.0)
    }
}
