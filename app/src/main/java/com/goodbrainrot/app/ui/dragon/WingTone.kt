package com.goodbrainrot.app.ui.dragon

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/**
 * Le vent, les ailes et le souffle, fabriqués au vol (rien d'enregistré) : du bruit doux passé dans des filtres qui bougent.
 * Calcul pur : le même code sert au jeu et aux fichiers d'écoute.
 */
internal class WingTone(private val sr: Int = SR) {
    companion object {
        const val SR = 32000
        /** Les ailes, le feu, la pluie et l'eau sont des sons nouveaux : muets tant qu'ils n'ont pas été écoutés et acceptés (le vent, lui, est voulu). */
        const val HEARD = false
    }
    /** Faux dans le jeu tant que [HEARD] l'est ; vrai pour fabriquer les fichiers d'écoute. */
    var all = HEARD
    @Volatile var speed = 0f; @Volatile var fire = 0f; @Volatile var rain = 0f; @Volatile var water = 0f; @Volatile var level = 1f
    @Volatile private var hits = 0; private var seen = 0
    /** Un coup d'ailes. */
    fun stroke() { hits++ }
    private var seed = 12345; private fun nz(): Float { seed = seed * 1664525 + 1013904223; return (seed shr 8) / 8388608f }
    private class Band { var lo = 0f; var ba = 0f; fun run(x: Float, f: Float, q: Float): Float { lo += f * ba; val hi = x - lo - q * ba; ba += f * hi; return ba } }
    private val w1 = Band(); private val w2 = Band(); private val wr = Band(); private val fl = Band(); private val f1 = Band(); private val f2 = Band(); private val wa = Band(); private val ra = Band()
    private var s = 0f; private var fi = 0f; private var rn = 0f; private var wt = 0f; private var lv = 0f; private var t = 0.0; private var ft = 9f; private var crack = 0f; private var br = 0f
    private fun k(hz: Float) = (2.0 * sin(PI * hz / sr)).toFloat()
    /** Remplit [out] (gauche, droite, gauche…). */
    fun fill(out: ShortArray) {
        var i = 0; val n = out.size / 2; val dt = 1f / sr; var kw1 = 0f; var kw2 = 0f; var kwr = 0f; var kf = 0f; var gust = 1f
        for (j in 0 until n) {
            if (j % 64 == 0) {
                val e = 1f - exp(-64f * dt * 5f); s += (speed - s) * e; val on = if (all) 1f else 0f; fi += (fire * on - fi) * (e * 2.4f).coerceAtMost(1f); rn += (rain * on - rn) * e * 0.4f; wt += (water * on - wt) * e * 0.4f; lv += (level - lv) * e
                gust = (0.72 + 0.20 * sin(t * 1.13) + 0.16 * sin(t * 2.71 + 1.0) + 0.08 * sin(t * 6.3 + 2.0)).toFloat(); val g2 = (0.72 + 0.22 * sin(t * 0.97 + 2.2) + 0.14 * sin(t * 2.2)).toFloat()
                kw1 = k(210f + 420f * s * gust); kw2 = k(230f + 460f * s * g2); kwr = k(90f + 50f * gust); if (hits != seen) { seen = hits; if (all) ft = 0f }; kf = k((520f * exp(-ft * 7f) + 95f))
            }
            t += dt.toDouble(); val a = nz(); val b = nz(); val body = wr.run(a, kwr, 0.9f) * 0.5f
            val wl = (w1.run(a, kw1, 0.7f) * 0.34f + body * 0.5f) * (0.12f + 0.75f * s) * gust; val wrr = (w2.run(b, kw2, 0.7f) * 0.34f + body * 0.5f) * (0.12f + 0.75f * s) * gust
            // l'aile : l'air chassé, grave et rond
            ft += dt; val env = if (ft < 0.055f) ft / 0.055f else exp(-(ft - 0.055f) * 8.5f); val fw = if (ft < 1f) fl.run(b, kf, 0.55f) * env * 0.85f else 0f
            var x = fw; var y = fw
            if (fi > 0.003f) { br = br * 0.995f + a * 0.0705f; if (nz() > 0.9994f) crack = 0.8f; crack *= 0.985f; val f = (f1.run(a, 0.075f, 0.8f) * 0.55f + f2.run(b, 0.19f, 1.1f) * 0.16f + br * 0.30f + crack * b * 0.5f) * fi; x += f; y += f * 0.96f }
            if (rn > 0.003f) { val r = ra.run(b, 0.62f, 1.2f) * 0.10f * rn; x += r + a * 0.018f * rn; y += r * 0.9f + b * 0.018f * rn }
            if (wt > 0.003f) { val r = wa.run(a, 0.16f, 1.0f) * 0.20f * wt; x += r; y += r }
            x = (x + wl) * lv; y = (y + wrr) * lv; x = x / (1f + abs(x) * 0.6f); y = y / (1f + abs(y) * 0.6f); out[i++] = (x * 30000f).toInt().coerceIn(-32767, 32767).toShort(); out[i++] = (y * 30000f).toInt().coerceIn(-32767, 32767).toShort()
        }
    }
}
