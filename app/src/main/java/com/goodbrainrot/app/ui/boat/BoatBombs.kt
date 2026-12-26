package com.goodbrainrot.app.ui.boat

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Turbo Bateau — les pierres du volcan. Chacune s'annonce d'abord par son ombre sur l'eau, cerclée d'un trait chaud, bien
 * avant de tomber ; qui reste dessous est seulement secoué. Jamais dans le tunnel, ni près du départ, ni après l'arrivée.
 */
internal class BoatBombs(seed: Long = 5) {
    companion object {
        const val MAX = 4
        /** De l'ombre à l'impact (s) ; la pierre quitte le cratère en même temps. */
        const val FLIGHT = 3.2f
        /** On est secoué à moins de [HIT] mètres du point de chute. */
        const val HIT = 2.7f
        const val RADIUS = 3.5f
        /** Rayon de la pierre (m). */
        const val SIZE = 1.75f
        /** Pas de pierre dans les premières secondes d'une course. */
        const val QUIET = 7f
    }

    private val rnd = java.util.Random(seed)
    val x = FloatArray(MAX); val z = FloatArray(MAX)
    /** Secondes écoulées depuis l'annonce, -1 : libre. */
    val t = FloatArray(MAX) { -1f }
    private var wait = 1.5f

    fun clear() { t.fill(-1f); wait = 1.5f }

    /** Le volcan vient de tonner : la prochaine pierre part tout de suite. */
    fun hurry() { wait = min(wait, 0.15f) }

    /** Part de l'ombre visible (0..1) : elle paraît tout de suite, puis fonce et grandit jusqu'à l'impact. */
    fun shade(k: Int): Float = if (t[k] < 0f) 0f else min(1f, t[k] * 5f) * (0.55f + 0.45f * t[k] / FLIGHT)
    fun ring(k: Int): Float = RADIUS * (0.58f + 0.42f * (t[k] / FLIGHT).coerceIn(0f, 1f))

    /** Position de la pierre k en vol dans [out] (x, y, z) : une grande cloche depuis le cratère. */
    fun pose(k: Int, out: FloatArray) {
        val u = (t[k] / FLIGHT).coerceIn(0f, 1f); val y0 = BoatLava.VH * 0.9f
        out[0] = BoatLava.VX + (x[k] - BoatLava.VX) * u; out[2] = BoatLava.VZ + (z[k] - BoatLava.VZ) * u
        out[1] = y0 * (1f - u) + 4f * 17f * u * (1f - u)
    }

    /** Avance ; appelle [hit] à chaque impact. [m] : mètre du bateau de l'enfant, [speed] : sa vitesse, [clock] : temps de course. */
    fun step(dt: Float, m: Float, speed: Float, clock: Float, running: Boolean, hit: (Int) -> Unit) {
        for (k in 0 until MAX) if (t[k] >= 0f) { t[k] += dt; if (t[k] >= FLIGHT) { hit(k); t[k] = -1f } }
        if (!running || clock < QUIET) return
        wait -= dt
        if (wait > 0f) return
        wait = 1.5f + 1.9f * rnd.nextFloat()
        val k = t.indexOfFirst { it < 0f }; if (k < 0) return
        // devant l'enfant, là où il passera à peu près ; assez de côté pour qu'il reste toujours un large passage
        val at = m + max(speed, 9f) * FLIGHT + 26f * rnd.nextFloat() - 4f; val lap = ((at % BoatTrack.length) + BoatTrack.length) % BoatTrack.length
        if (lap < 45f || lap > BoatTrack.length - 30f || lap in BoatLava.T0 - 14f..BoatLava.T1 + 14f) return
        val i = BoatTrack.at(lap); val lat = (rnd.nextFloat() * 2f - 1f) * 7.5f
        val px = BoatTrack.px[i] - BoatTrack.tz[i] * lat; val pz = BoatTrack.pz[i] + BoatTrack.tx[i] * lat
        for (q in 0 until MAX) if (t[q] >= 0f) { val dx = x[q] - px; val dz = z[q] - pz; if (sqrt(dx * dx + dz * dz) < 9f) return }
        x[k] = px; z[k] = pz; t[k] = 0f
    }

    fun near(k: Int, bx: Float, bz: Float): Boolean { val dx = bx - x[k]; val dz = bz - z[k]; return abs(dx) < HIT && abs(dz) < HIT && dx * dx + dz * dz < HIT * HIT }
}
