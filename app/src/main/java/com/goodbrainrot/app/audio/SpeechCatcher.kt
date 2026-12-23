package com.goodbrainrot.app.audio

import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Attrape une phrase au vol dans le son du micro : elle commence quand la voix dépasse le bruit de la pièce, finit au
 * premier vrai silence. Rien d'autre n'est retenu que les deux derniers dixièmes de seconde, et tout reste en mémoire.
 * Kotlin pur, sans Android.
 */
internal class SpeechCatcher(private val rate: Int) {
    /** Taille d'un morceau : 20 ms. */
    val block = rate / 50
    private val buf = FloatArray(rate * (MAX_MS + PRE_MS + 200) / 1000)
    private var used = 0
    private var floor = 0.004f
    private var loud = 0; private var calm = 0; private var length = 0; private var voiced = 0
    private var peak = 0f; private var slow = 0f; private var slowMin = 9f; private var slowMax = 0f

    /** Force du son à l'instant, 0..1 (à l'oreille : en décibels). */
    @Volatile var level = 0f; private set
    /** Une phrase est en cours. */
    @Volatile var speaking = false; private set

    /** Ajoute [n] échantillons (un morceau) ; rend la phrase entière quand elle vient de se terminer. */
    fun push(x: FloatArray, n: Int = x.size): FloatArray? {
        var s = 0f; for (i in 0 until n) s += x[i] * x[i]
        val r = sqrt(s / max(1, n))
        val db = 20f * ln(max(r, 1e-6f)) / LN10
        level += (((db + 52f) / 40f).coerceIn(0f, 1f) - level) * (if (r > floor * 2f) 0.6f else 0.25f)
        val start = max(floor * 3.0f, 0.009f); val stay = max(max(floor * 2.0f, 0.006f), peak * 0.055f)
        if (!speaking) {
            floor += (r - floor) * (if (r < floor) 0.25f else 0.012f); floor = floor.coerceIn(0.0006f, 0.08f)
            keep(x, n, rate * PRE_MS / 1000)
            loud = if (r > start) loud + 1 else max(0, loud - 1)
            if (loud >= 3) { speaking = true; calm = 0; length = 0; voiced = loud; peak = r; slow = r; slowMin = 9f; slowMax = 0f }
            return null
        }
        keep(x, n, buf.size)
        length++; peak = max(peak * 0.997f, r)
        if (length > 15) { slow += (r - slow) * 0.10f; if (length > 40) { slowMin = min(slowMin, slow); slowMax = max(slowMax, slow) } }
        if (r > stay) { calm = 0; voiced++ } else calm++
        val full = length * 20 >= MAX_MS
        if (calm * 20 < SILENCE_MS && !full) return null
        speaking = false; loud = 0
        // un bruit qui ne varie pas (aspirateur, ventilateur) n'est pas une phrase : on l'apprend
        if (full && slowMin > slowMax * 0.60f) { floor = min(slowMax, 0.08f); drop(); return null }
        val end = used - max(0, calm * block - rate * TAIL_MS / 1000)
        val out = if (voiced * 20 >= MIN_MS && end > 0) buf.copyOf(end) else null
        drop()
        return out
    }

    private fun keep(x: FloatArray, n: Int, limit: Int) {
        if (used + n > limit) { val out = min(used, used + n - limit); System.arraycopy(buf, out, buf, 0, used - out); used -= out }
        System.arraycopy(x, 0, buf, used, n); used += n
    }

    /** Oublie ce qui est en cours : la mascotte parle, ou on s'en va. Le son est effacé, pas seulement ignoré. */
    fun drop() { java.util.Arrays.fill(buf, 0f); used = 0; speaking = false; loud = 0; calm = 0; peak = 0f }
    fun hush() { drop(); level *= 0.7f }

    companion object {
        const val MAX_MS = 7_000
        /** Le silence qui finit une phrase ; assez long pour qu'un petit cherche son mot, assez court pour rester vif. */
        const val SILENCE_MS = 560
        private const val PRE_MS = 220; private const val TAIL_MS = 120; private const val MIN_MS = 140
        private const val LN10 = 2.3025851f
    }
}
