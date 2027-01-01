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
        /** Le feu (un jet de lance-flammes), écouté et accepté le 25 décembre 2026. */
        const val FIRE_HEARD = true
    }
    /** Mettre à faux pour couper le feu. */
    var fireOn = FIRE_HEARD
    @Volatile var speed = 0f; @Volatile var fire = 0f; @Volatile var rain = 0f; @Volatile var water = 0f; @Volatile var level = 1f
    @Volatile private var hits = 0; private var seen = 0
    /** Quelqu'un parle : le feu se fait tout petit. Et un souffle qui dure baisse d'un ton, pour laisser entendre le reste. */
    @Volatile var hush = false; private var duck = 1f
    /** Un coup d'ailes. */
    fun stroke() { hits++ }
    private var seed = 12345; private fun nz(): Float { seed = seed * 1664525 + 1013904223; return (seed shr 8) / 8388608f }
    private class Band { var lo = 0f; var ba = 0f; fun run(x: Float, f: Float, q: Float): Float { lo += f * ba; val hi = x - lo - q * ba; ba += f * hi; return ba } }
    private val w1 = Band(); private val w2 = Band(); private val wr = Band(); private val fl = Band(); private val f1 = Band(); private val f2 = Band(); private val wa = Band(); private val ra = Band()
    private var s = 0f; private var fi = 0f; private var rn = 0f; private var wt = 0f; private var lv = 0f; private var t = 0.0; private var ft = 9f; private var crack = 0f; private var br = 0f
    // le jet : départ, battement du souffle, claquements
    private val f3 = Band(); private val f4 = Band(); private var jt = 9f; private var fl1 = 0f; private var fl2 = 0f; private var tg1 = 0f; private var tg2 = 0f; private var pop = 0f; private var popV = 0f; private var kj1 = 0.05f; private var kj2 = 0.2f; private var kj3 = 0.7f
    private fun k(hz: Float) = (2.0 * sin(PI * hz / sr)).toFloat()
    /** Remplit [out] (gauche, droite, gauche…). */
    fun fill(out: ShortArray) {
        var i = 0; val n = out.size / 2; val dt = 1f / sr; var kw1 = 0f; var kw2 = 0f; var kwr = 0f; var kf = 0f; var gust = 1f
        for (j in 0 until n) {
            if (j % 64 == 0) {
                val e = 1f - exp(-64f * dt * 5f); s += (speed - s) * e; val want = if (fireOn) fire else 0f; if (want > 0.5f && fi < 0.05f) jt = 0f; fi += (want - fi) * (e * (if (want > fi) 7f else 2.2f)).coerceAtMost(1f); rn += (rain - rn) * e * 0.4f; wt += (water - wt) * e * 0.4f;
                if (fi > 0.003f) { if (nz() > 0.55f) tg1 = nz(); if (nz() > 0.90f) tg2 = nz(); fl1 += (tg1 - fl1) * 0.30f; fl2 += (tg2 - fl2) * 0.10f; val p = 1f + 0.9f * exp(-jt * 9f); kj1 = k((150f + 45f * fl2) * p); kj2 = k((620f + 260f * fl1 + 160f * fl2) * p); kj3 = k(2900f + 900f * fl1) }
                lv += (level - lv) * e; val calm = if (hush) 0.20f else if (jt > 0.7f) 0.48f else 1f; duck += (calm - duck) * (e * (if (calm > duck) 3f else 0.7f)).coerceAtMost(1f)
                gust = (0.72 + 0.20 * sin(t * 1.13) + 0.16 * sin(t * 2.71 + 1.0) + 0.08 * sin(t * 6.3 + 2.0)).toFloat(); val g2 = (0.72 + 0.22 * sin(t * 0.97 + 2.2) + 0.14 * sin(t * 2.2)).toFloat()
                kw1 = k(210f + 420f * s * gust); kw2 = k(230f + 460f * s * g2); kwr = k(90f + 50f * gust); if (hits != seen) { seen = hits; ft = 0f }; kf = k((520f * exp(-ft * 7f) + 95f))
            }
            t += dt.toDouble(); val a = nz(); val b = nz(); val body = wr.run(a, kwr, 0.9f) * 0.5f
            val wl = (w1.run(a, kw1, 0.7f) * 0.34f + body * 0.5f) * (0.12f + 0.75f * s) * gust; val wrr = (w2.run(b, kw2, 0.7f) * 0.34f + body * 0.5f) * (0.12f + 0.75f * s) * gust
            // l'aile : l'air chassé, grave et rond
            ft += dt; val env = if (ft < 0.055f) ft / 0.055f else exp(-(ft - 0.055f) * 8.5f); val fw = if (ft < 1f) fl.run(b, kf, 0.55f) * env * 0.85f else 0f
            var x = fw; var y = fw
            // le feu : un jet sous pression. Un « wouf » au départ, un grondement qui bat, un souffle large et des claquements secs
            if (fi > 0.003f) {
                jt += dt; br = br * 0.996f + a * 0.063f; if (nz() > 0.9982f) { pop = 1f; popV = 0.35f + 0.65f * abs(nz()) }; pop *= 0.972f
                val beat = 1f + 0.42f * fl1 + 0.30f * fl2; val start = exp(-jt * 6f)
                val low = f1.run(a, kj1, 0.55f) * 1.05f + br * 0.34f; val mid = f2.run(b, kj2, 0.75f) * 0.62f; val high = f3.run(a, kj3, 1.1f) * 0.17f; val snap = f4.run(b * pop * popV, 0.42f, 0.5f) * 0.95f
                var f = (low * (1f + 1.3f * start) + mid * beat + high * beat + snap) * fi * 1.55f; f = f / (1f + abs(f) * 0.55f) * 1.25f * duck; x += f; y += f * 0.95f + high * 0.12f * fi
            }
            if (rn > 0.003f) { val r = ra.run(b, 0.62f, 1.2f) * 0.10f * rn; x += r + a * 0.018f * rn; y += r * 0.9f + b * 0.018f * rn }
            if (wt > 0.003f) { val r = wa.run(a, 0.16f, 1.0f) * 0.20f * wt; x += r; y += r }
            x = (x + wl) * lv; y = (y + wrr) * lv; x = x / (1f + abs(x) * 0.6f); y = y / (1f + abs(y) * 0.6f); out[i++] = (x * 30000f).toInt().coerceIn(-32767, 32767).toShort(); out[i++] = (y * 30000f).toInt().coerceIn(-32767, 32767).toShort()
        }
    }
}
