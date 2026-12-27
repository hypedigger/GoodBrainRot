package com.goodbrainrot.app.ui.boat

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

// ===========================================================================
// « Turbo Glisse » — ce qu'on ramasse sur l'eau : placement calculé une fois d'après le tracé.
//
// Étoiles de mer dorées : par groupes de cinq, en lignes et en arcs le long du chenal. Dans les virages,
// l'arc passe à l'extérieur (récompense une glissade large et franche) ; dans les lignes droites, elles
// suivent l'axe ou une diagonale douce. Jamais près des rivages (|écart| ≤ 6,5 m pour une demi-largeur
// toujours profonde de 10 m) ni au-dessus d'un autre tronçon du chenal.
// Bulles turbo : sur l'axe du chenal, à la sortie des virages (là où un coup d'accélérateur fait plaisir),
// pour que le pilote automatique les attrape aussi.
// ===========================================================================
internal object BoatPickups {
    const val STAR_MAX = 48
    const val BUB_MAX = 4
    /** Rayon de ramassage (généreux : le bateau fait ~1,7 m de large). */
    const val STAR_R = 2.3f
    const val BUB_R = 2.8f
    /** Rayon de l'étoile (m) et de la bulle. */
    const val STAR_SIZE = 0.9f
    const val BUB_SIZE = 1.15f
    /** Hauteur de la bulle au-dessus de l'eau. */
    const val BUB_Y = 1.35f
    /** Délai de réapparition d'une bulle prise (s). */
    const val BUB_RESPAWN = 9f

    var starN = 0; private set
    val sx = FloatArray(STAR_MAX); val sz = FloatArray(STAR_MAX)
    var bubN = 0; private set
    val bx = FloatArray(BUB_MAX); val bz = FloatArray(BUB_MAX)

    @Volatile private var built: BoatCourse? = null

    /** (un seul verrou, celui du tracé, pour tout ce qu'on y pose : deux verrous pris en sens inverse figeaient le chargement) */
    fun ensure() = synchronized(BoatTrack) {
        BoatTrack.ensure()
        if (built !== BoatTrack.course) build()
    }

    private fun build() {
        buildStars()
        buildBubbles()
        built = BoatTrack.course
        android.util.Log.i("BoatGl", "pickups: $starN starfish, $bubN turbo bubbles")
    }

    private fun place(i0: Int, lat: Float, outX: FloatArray, outZ: FloatArray, k: Int): Boolean {
        val n = BoatTrack.n
        val i = ((i0 % n) + n) % n
        val x = BoatTrack.px[i] - BoatTrack.tz[i] * lat
        val z = BoatTrack.pz[i] + BoatTrack.tx[i] * lat
        // (pas au-dessus d'un autre tronçon, toujours dans l'eau profonde du chenal)
        if (BoatTrack.distAt(x, z) < abs(lat) - 1.2f) return false
        if (BoatTrack.groundAt(x, z) > -2f) return false
        outX[k] = x; outZ[k] = z
        return true
    }

    private fun buildStars() {
        val n = BoatTrack.n
        val groups = 8; val per = 5
        val gap = (4.5f / BoatTrack.STEP).toInt()
        var k = 0
        for (g in 0 until groups) {
            // premier groupe à ~60 m du départ, puis répartis sur le tour
            val center = (n * 0.06f + g * n / groups.toFloat()).toInt()
            val cv = BoatTrack.curvature(center)
            val turn = abs(cv) > 0.02f
            val side = if (cv > 0f) 1f else -1f           // cap qui augmente = virage à gauche : extérieur à droite
            for (j in 0 until per) {
                val u = j / (per - 1f)
                val lat = when {
                    turn -> side * (2.5f + 3.5f * sin(PI.toFloat() * u))            // arc vers l'extérieur
                    g % 2 == 0 -> 0f                                                // ligne sur l'axe
                    else -> (if (g % 4 == 1) 1f else -1f) * (-4f + 8f * u)         // diagonale douce
                }
                if (k < STAR_MAX && place(center + (j - per / 2) * gap, lat, sx, sz, k)) k++
            }
        }
        starN = k
    }

    private fun buildBubbles() {
        val n = BoatTrack.n
        val cand = IntArray(64); var c = 0
        val back = (25f / BoatTrack.STEP).toInt(); val ahead = (35f / BoatTrack.STEP).toInt()
        var i = (n * 0.08f).toInt()
        while (i < n - ahead && c < cand.size) {
            // sortie de virage : il tournait juste avant, c'est droit juste après
            if (abs(BoatTrack.curvature(i - back)) > 0.025f) {
                var straight = true
                var a = 0
                while (a <= ahead) { if (abs(BoatTrack.curvature(i + a)) > 0.012f) { straight = false; break }; a += 6 }
                if (straight) { cand[c++] = i; i += (60f / BoatTrack.STEP).toInt(); continue }
            }
            i += 4
        }
        var k = 0
        val minGap = n / 6
        var last = -n
        for (q in 0 until c) {
            if (k >= 3) break
            val idx = cand[q] + (8f / BoatTrack.STEP).toInt()
            if (idx - last < minGap) continue
            if (nearStar(idx)) continue
            if (place(idx, 0f, bx, bz, k)) { k++; last = idx }
        }
        // (repli : tracé sans sortie nette — trois bulles réparties)
        var f = 0
        while (k < 3 && f < 6) { place((n * (0.2f + 0.3f * f)).toInt(), 0f, bx, bz, k).also { if (it) k++ }; f++ }
        bubN = k
    }

    private fun nearStar(idx: Int): Boolean {
        val x = BoatTrack.px[idx % BoatTrack.n]; val z = BoatTrack.pz[idx % BoatTrack.n]
        for (s in 0 until starN) { val dx = sx[s] - x; val dz = sz[s] - z; if (dx * dx + dz * dz < 14f * 14f) return true }
        return false
    }
}
