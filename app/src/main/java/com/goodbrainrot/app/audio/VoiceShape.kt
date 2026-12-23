package com.goodbrainrot.app.audio

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * La forme d'une voix, mesurée sur le son lui-même toutes les [HOP_MS] millisecondes : sa force (la bouche s'ouvre) et sa
 * couleur (« ou » : bouche ronde ; « a » : grande ouverte ; « i », « s » : étirée). Kotlin pur, sans Android.
 *
 * Le son arrive par morceaux ([add]), aussi vite qu'il est décodé ; [read] donne la bouche à un instant, sans rien allouer.
 */
internal class VoiceShape(private val rate: Int, private val channels: Int) {
    private val hop = max(1, rate * HOP_MS / 1000)
    @Volatile private var force = FloatArray(512)
    @Volatile private var color = FloatArray(512)
    /** Nombre de mesures prêtes. */
    @Volatile var count = 0; private set
    private var peak = 0.02f

    // trois bandes : la voix grave, le corps des voyelles, les aigus (un pôle par coupure)
    private val k1 = 1f - exp(-2f * PI.toFloat() * 480f / rate); private val k2 = 1f - exp(-2f * PI.toFloat() * 1700f / rate)
    private val k0 = 1f - exp(-2f * PI.toFloat() * 110f / rate)
    private var l0 = 0f; private var l1 = 0f; private var l2 = 0f
    private var e1 = 0f; private var e2 = 0f; private var e3 = 0f; private var n = 0

    /** Une valeur (-1..1) par canal et par instant, à la suite. */
    fun add(sample: Float) {
        if (ch == 0) mix = 0f
        mix += sample
        if (++ch < channels) return
        ch = 0
        var x = mix / channels
        l0 += (x - l0) * k0; x -= l0                       // sans le grondement
        l1 += (x - l1) * k1; l2 += (x - l2) * k2
        val a = l1; val b = l2 - l1; val c = x - l2
        e1 += a * a; e2 += b * b; e3 += c * c
        if (++n == hop) close()
    }
    private var mix = 0f; private var ch = 0

    private fun close() {
        val f = sqrt((e1 + e2 + 0.6f * e3) / hop)
        val sum = e1 + e2 + e3 + 1e-9f
        val low = e1 / sum; val high = e3 / sum
        if (count == force.size) { force = force.copyOf(count * 2); color = color.copyOf(count * 2) }
        force[count] = f
        // aigus sans grave : « i », « é », « s » ; grave seul : « ou », « o », « m »
        color[count] = ((high - 0.10f) * 3.2f).coerceIn(0f, 1f) - ((low - 0.72f) * 3.6f).coerceIn(0f, 1f)
        peak = max(peak, f)
        count++
        e1 = 0f; e2 = 0f; e3 = 0f; n = 0
    }

    /** Ouverture (0..1) à [ms] du début ; [wideAt] pour la couleur. Le silence ferme vraiment la bouche. */
    fun openAt(ms: Float): Float {
        val f = at(force, ms) / peak
        return ((f - 0.045f) / 0.62f).coerceIn(0f, 1f).let { sqrt(it) }
    }
    fun wideAt(ms: Float): Float = at(color, ms).coerceIn(-1f, 1f)

    private fun at(a: FloatArray, ms: Float): Float {
        val p = ms / HOP_MS; val i = p.toInt(); val m = min(count, a.size)
        if (ms < 0f || i >= m) return 0f
        val u = a[i]; val v = if (i + 1 < m) a[i + 1] else 0f
        return u + (v - u) * (p - i)
    }

    companion object { const val HOP_MS = 12 }
}
