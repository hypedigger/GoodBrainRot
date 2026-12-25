package com.goodbrainrot.app.ui.lab

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Le vinaigre qui coule, la mousse qui pétille ou déborde, l'eau de l'aquarium : fabriqués au vol, rien d'enregistré.
 * Une bulle qui naît dans l'eau est une petite note qui s'éteint en montant ; tout le reste est fait de beaucoup de bulles.
 * Calcul pur : le même code sert au jeu et aux fichiers d'écoute.
 */
internal class LabTone(private val sr: Int = SR) {
    companion object {
        const val SR = 32000
        /** Sons nouveaux : muets tant qu'ils n'ont pas été écoutés et acceptés. */
        const val HEARD = false
        private const val N = 72
    }
    private class Band { var lo = 0f; var ba = 0f; fun run(x: Float, f: Float, q: Float): Float { lo += f * ba; val hi = x - lo - q * ba; ba += f * hi; return ba } }
    private val held = FloatArray(4); private val until = FloatArray(4); private val now = FloatArray(4); private val owe = FloatArray(4)
    @Volatile private var hit = 0f; private var hitT = 9f; private var hitV = 0f
    private val ph = FloatArray(N); private val fr = FloatArray(N); private val up = FloatArray(N); private val am = FloatArray(N); private val dec = FloatArray(N); private val atk = FloatArray(N); private var next = 0
    private val body = Band(); private val hiss = Band(); private val rumble = Band(); private val crown = Band(); private var seed = 4711; @Volatile var level = 1f; private var lv = 0f
    private fun nz(): Float { seed = seed * 1664525 + 1013904223; return (seed shr 8) / 8388608f }
    private fun u() = nz() * 0.5f + 0.5f
    private fun k(hz: Float) = (2.0 * sin(PI * hz / sr)).toFloat()

    /** Le jeu redit ces bruits plusieurs fois par seconde tant qu'ils durent ; sans nouvelle, ils s'éteignent. */
    @Synchronized fun play(c: Cue, v: Float) { when (c) { Cue.STREAM -> hold(0, v, 0.30f); Cue.FIZZ -> hold(1, v, 0.40f); Cue.GUSH -> { hold(2, v, 0.40f); hold(1, v, 0.40f) }; Cue.SPLASH -> { hit = max(0.15f, v); hold(3, v, 0.55f + 0.5f * v) }; else -> {} } }
    private fun hold(i: Int, v: Float, t: Float) { held[i] = v.coerceIn(0f, 1f); until[i] = t }
    private fun bubble(hz: Float, a: Float, ms: Float, rise: Float) { val i = next; next = (next + 1) % N; ph[i] = 0f; atk[i] = 0f; fr[i] = hz / sr; up[i] = 1f + rise / sr; am[i] = a; dec[i] = exp(-1000f / (ms * sr)) }

    /** Remplit [out] (un seul canal). */
    @Synchronized fun fill(out: ShortArray) {
        val dt = 1f / sr; val fb = k(900f); val fh = k(5200f); val fr0 = k(150f)
        for (j in out.indices) {
            if (j % 64 == 0) {
                val e = 1f - exp(-64f * dt * 11f); for (i in 0..3) { until[i] -= 64 * dt; now[i] += ((if (until[i] > 0f) held[i] else 0f) - now[i]) * e }; lv += (level - lv) * e
                if (hit > 0f) { hitV = hit; hit = 0f; hitT = 0f }
                owe[0] += now[0].pow(0.7f) * 150f * 64 * dt; while (owe[0] > 1f) { owe[0] -= 1f; bubble(420f * 6f.pow(u() * u()), 0.05f + 0.16f * u() * u(), 7f + 16f * u(), 3.5f) }
                owe[1] += now[1] * 520f * 64 * dt; while (owe[1] > 1f) { owe[1] -= 1f; bubble(2600f + 4800f * u(), 0.012f + 0.06f * u().pow(4), 1.2f + 2.6f * u(), 0f) }
                owe[2] += now[2] * 70f * 64 * dt; while (owe[2] > 1f) { owe[2] -= 1f; bubble(140f * 4f.pow(u()), 0.05f + 0.14f * u() * u(), 18f + 30f * u(), 4f) }
                // les bulles d'un objet qui descend : rondes, de plus en plus rares
                owe[3] += now[3] * (if (hitT < 0.10f) 0f else 34f) * 64 * dt; while (owe[3] > 1f) { owe[3] -= 1f; bubble(380f * 3.4f.pow(u()), 0.06f + 0.14f * u(), 16f + 26f * u(), 5f) }
            }
            val a = nz(); var x = body.run(a, fb, 1.1f) * 0.020f * now[0] + hiss.run(a, fh, 1.2f) * 0.018f * now[1] + rumble.run(a, fr0, 0.9f) * 0.30f * now[2]
            // le plouf : l'eau qui se referme, grave puis claire
            if (hitT < 0.9f) { val w = hitV; val env = min(1f, hitT / 0.006f) * exp(-hitT * (13f - 6f * w)); val f = (0.045f + 0.11f * exp(-hitT * 9f)) * (1.25f - 0.45f * w); x += crown.run(a, f, 0.9f) * env * (0.22f + 0.34f * w); hitT += dt }
            for (i in 0 until N) if (am[i] > 0.0004f) { ph[i] += fr[i]; if (ph[i] > 1f) ph[i] -= 1f; atk[i] += (1f - atk[i]) * 0.035f; x += sin(ph[i] * TAU) * am[i] * atk[i]; am[i] *= dec[i]; fr[i] *= up[i] }
            x *= lv; x /= 1f + abs(x) * 0.7f; out[j] = (x * 30000f).toInt().coerceIn(-32767, 32767).toShort()
        }
    }
}
