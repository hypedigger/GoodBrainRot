package com.goodbrainrot.app.ui.boat

import kotlin.math.abs

// ===========================================================================
// Turbo Bateau — les bonus. Des caisses flottent en rangs ; on en garde un seul en réserve. Cinq idées à nous :
//   ventilateur (grande poussée) · mousse de savon (posée derrière soi, on y zigzague) · grosse vague (roule devant soi, fait
//   sauter les autres) · grande bouée (protège) · dauphins (ils tirent le bateau : pour ceux qui sont derrière).
// Aucun ne fait perdre la main plus de 0,8 s, et on n'en reçoit jamais deux de suite.
// ===========================================================================
internal object BoatItems {
    const val NONE = 0; const val FAN = 1; const val SOAP = 2; const val WAVE = 3; const val RING = 4; const val DOLPHINS = 5
    const val COUNT = 5
    /** Durées (s). */
    const val FAN_T = 2.0f; const val RING_T = 9f; const val TOW_T = 3.4f; const val WOBBLE_T = 0.8f; const val SLOW_T = 0.6f; const val CALM_T = 3.5f
    /** La roulette de la caisse, avant de pouvoir s'en servir. */
    const val ROLL_T = 0.8f
    const val CRATE_R = 2.3f; const val CRATE_BACK = 3.5f
    const val SOAP_MAX = 8; const val SOAP_R = 2.2f; const val SOAP_T = 14f
    const val WAVE_MAX = 4; const val WAVE_T = 2.8f; const val WAVE_HALF = 5.5f

    /** Chances de chaque bonus selon la place : devant, de quoi se défendre ; derrière, de quoi revenir. */
    private val WEIGHTS = arrayOf(
        intArrayOf(15, 45, 0, 40, 0),
        intArrayOf(32, 22, 24, 22, 0),
        intArrayOf(36, 10, 30, 10, 14),
        intArrayOf(30, 0, 25, 0, 45)
    )
    /** Bonus tiré pour la place [rank] (1 à 4), [u] dans 0..1. */
    fun draw(rank: Int, u: Float): Int {
        val w = WEIGHTS[(rank - 1).coerceIn(0, 3)]; var left = u.coerceIn(0f, 0.9999f) * w.sum()
        for (k in 0 until COUNT) { left -= w[k]; if (left < 0f) return k + 1 }
        return FAN
    }

    // --- les caisses : quatre rangs de trois, sur l'eau profonde, loin des étoiles et des bulles
    const val ROWS = 4; const val PER = 3; const val MAX = ROWS * PER
    var n = 0; private set
    val cx = FloatArray(MAX); val cz = FloatArray(MAX); val cLat = FloatArray(MAX); val cM = FloatArray(MAX)
    @Volatile private var built: BoatCourse? = null

    /** (un seul verrou, celui du tracé, pour tout ce qu'on y pose : deux verrous pris en sens inverse figeaient le chargement) */
    fun ensure() = synchronized(BoatTrack) {
        BoatPickups.ensure()
        if (built !== BoatTrack.course) build()
    }

    private fun build() {
        n = 0
        for (r in 0 until ROWS) {
            val base = BoatTrack.length * (0.14f + r * 0.235f)
            // le premier endroit libre à partir de là
            var k = 0
            while (k < 30 && !row(base + k * 4f)) k++
        }
        built = BoatTrack.course
    }

    private fun row(m: Float): Boolean {
        val i = BoatTrack.at(m)
        if (abs(BoatTrack.curvature(i)) > 0.02f) return false
        for (q in 0 until PER) {
            val lat = (q - 1) * 5.2f
            val x = BoatTrack.px[i] - BoatTrack.tz[i] * lat; val z = BoatTrack.pz[i] + BoatTrack.tx[i] * lat
            if (BoatTrack.groundAt(x, z) > -1.6f || abs(lat) > BoatTrack.edge[if (lat < 0f) 0 else 1][i] - 3f) return false
            for (s in 0 until BoatPickups.starN) if (near(x - BoatPickups.sx[s], z - BoatPickups.sz[s], 5f)) return false
            for (s in 0 until BoatPickups.bubN) if (near(x - BoatPickups.bx[s], z - BoatPickups.bz[s], 9f)) return false
            cx[n + q] = x; cz[n + q] = z; cLat[n + q] = lat; cM[n + q] = i * BoatTrack.STEP
        }
        n += PER
        return true
    }
    private fun near(dx: Float, dz: Float, r: Float) = dx * dx + dz * dz < r * r
}
