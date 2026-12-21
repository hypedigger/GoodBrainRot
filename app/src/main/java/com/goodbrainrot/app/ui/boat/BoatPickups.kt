package com.goodbrainrot.app.ui.boat

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

// ===========================================================================
// « Turbo Glisse » — ce qu'on ramasse sur l'eau : placement calculé une fois d'après le tracé.
//
// Étoiles de mer dorées : par groupes de cinq, en lignes et en arcs le long du chenal. Dans les virages,
// l'arc passe à l'extérieur (récompense une glissade large et franche) ; dans les lignes droites, elles
// suivent l'axe ou une diagonale douce. Jamais près des bouées (|écart| ≤ 6,5 m pour une demi-largeur
// de 10 m) ni au-dessus d'un autre tronçon du chenal.
// Bulles turbo : sur l'axe du chenal, à la sortie des virages (là où un coup d'accélérateur fait plaisir),
// pour que le pilote automatique les attrape aussi.
// Barrières flottantes (boudins rayés rouge et blanc, panneau bleu « plonge » dessus) : en travers du chenal sur des
// lignes droites (on les voit venir de loin), en alternance pleine largeur (il faut plonger, ou on rebondit dessus) et
// à moitié (on peut aussi passer à côté, du côté du gros ballon jaune). Jamais sur un groupe d'étoiles ni sur une bulle.
// Perles : juste sous la surface, ramassables seulement en plongée ; trois sous chaque barrière (le trésor de ceux qui
// plongent) et deux petits colliers de quatre dans des lignes droites libres.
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

    // --- barrières flottantes
    const val BAR_MAX = 8
    /** Nombre de barrières visées sur un tour. */
    private const val BAR_TARGET = 5
    /** Demi-largeur couverte par une barrière pleine (jusqu'aux lignes de bouées). */
    val BAR_FULL = BoatTrack.HALF_W + BoatTrack.SAND_W + 0.3f
    /** Bord intérieur d'une demi-barrière (au-delà de l'axe : le passage libre fait ~8 m d'eau profonde). */
    const val BAR_HALF = 1.5f
    var barN = 0; private set
    /** Échantillon du tracé où la barrière coupe le chenal. */
    val barIdx = IntArray(BAR_MAX)
    /** Étendue couverte, en écart latéral (positif = à droite du sens de marche). */
    val barL0 = FloatArray(BAR_MAX); val barL1 = FloatArray(BAR_MAX)

    // --- perles (sous l'eau)
    const val PEARL_MAX = 40
    const val PEARL_R = 2.6f
    /** Hauteur des perles (sous le creux le plus bas de la houle) et leur rayon. */
    const val PEARL_Y = -0.75f
    const val PEARL_SIZE = 0.58f
    var pearlN = 0; private set
    val qx = FloatArray(PEARL_MAX); val qz = FloatArray(PEARL_MAX)

    @Volatile private var built = false

    @Synchronized fun ensure() {
        if (built) return
        BoatTrack.ensure()
        buildStars()
        buildBubbles()
        buildBarriers()
        buildPearls()
        built = true
        val sb = StringBuilder()
        for (b in 0 until barN) sb.append(" ").append(String.format(java.util.Locale.US, "%.0f%%[%.1f..%.1f]", barIdx[b] * 100f / BoatTrack.n, barL0[b], barL1[b]))
        android.util.Log.i("BoatGl", "pickups: $starN starfish, $bubN turbo bubbles, $pearlN pearls, $barN barriers:$sb (lap ${BoatTrack.length.toInt()} m)")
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

    /** Tronçon droit autour de [i] : de [back] m avant à [ahead] m après. */
    private fun straight(i: Int, back: Float, ahead: Float, lim: Float): Boolean {
        var a = -(back / BoatTrack.STEP).toInt()
        val b = (ahead / BoatTrack.STEP).toInt()
        while (a <= b) { if (abs(BoatTrack.curvature(i + a)) > lim) return false; a += 6 }
        return true
    }

    /** Rien d'autre à moins de [r] m de l'échantillon [i] : étoiles, bulles (2 r), barrières (3 r). */
    private fun clearAround(i: Int, r: Float): Boolean {
        val n = BoatTrack.n
        val x = BoatTrack.px[((i % n) + n) % n]; val z = BoatTrack.pz[((i % n) + n) % n]
        for (s in 0 until starN) { val dx = sx[s] - x; val dz = sz[s] - z; if (dx * dx + dz * dz < r * r) return false }
        for (b in 0 until bubN) { val dx = bx[b] - x; val dz = bz[b] - z; if (dx * dx + dz * dz < 4f * r * r) return false }
        for (b in 0 until barN) {
            val dx = BoatTrack.px[barIdx[b]] - x; val dz = BoatTrack.pz[barIdx[b]] - z
            if (dx * dx + dz * dz < 9f * r * r) return false
        }
        return true
    }

    /** À plus de [m] mètres (le long du tracé) de toute barrière : plonger pour un collier de perles laisse le temps au
     *  bouton Plonger de se recharger avant la barrière suivante (plongée + recharge ≈ 3 s ≈ 70 m). */
    private fun farFromBarriers(i: Int, m: Float): Boolean {
        val n = BoatTrack.n
        for (b in 0 until barN) {
            val d = ((i - barIdx[b]) % n + n) % n
            if (minOf(d, n - d) * BoatTrack.STEP < m) return false
        }
        return true
    }

    /** La barrière en [i] ne déborde sur aucun autre tronçon du chenal. */
    private fun barrierFits(i: Int): Boolean {
        var lat = -BAR_FULL
        while (lat <= BAR_FULL) {
            val x = BoatTrack.px[i] - BoatTrack.tz[i] * lat; val z = BoatTrack.pz[i] + BoatTrack.tx[i] * lat
            if (BoatTrack.distAt(x, z) < abs(lat) - 1.5f) return false
            lat += 1.5f
        }
        return true
    }

    private fun buildBarriers() {
        val n = BoatTrack.n
        // une barrière visée tous les 1/5e de tour ; on cherche autour la meilleure ligne droite libre
        // (60 m droits avant elle pour la voir venir, 15 m après)
        val kinds = intArrayOf(0, -1, 1, 0, 1, -1, 0, 1)
        var k = 0
        for (t in 0 until BAR_TARGET) {
            val want = (n * (0.14f + t * 0.80f / BAR_TARGET)).toInt()
            val span = (n * 0.09f).toInt()
            var found = -1
            // (de plus en plus tolérant : ligne droite parfaite et longue, puis courbe douce et approche plus courte)
            for (tier in 0 until 4) {
                val lim = floatArrayOf(0.010f, 0.016f, 0.024f, 0.034f)[tier]
                val back = floatArrayOf(60f, 50f, 40f, 32f)[tier]
                var d = 0
                while (d <= span && found < 0) {
                    for (sg in -1..1 step 2) {
                        val i = want + sg * d
                        if (i < n * 0.08f || i > n * 0.94f) continue
                        if (straight(i, back, 12f, lim) && clearAround(i, 12f) && barrierFits(i)) { found = i; break }
                    }
                    d += 4
                }
                if (found >= 0) break
            }
            if (found < 0) continue
            barIdx[k] = found
            when (kinds[k]) {
                0 -> { barL0[k] = -BAR_FULL; barL1[k] = BAR_FULL }
                -1 -> { barL0[k] = -BAR_FULL; barL1[k] = BAR_HALF }
                else -> { barL0[k] = -BAR_HALF; barL1[k] = BAR_FULL }
            }
            k++
            barN = k
        }
        barN = k
    }

    private fun buildPearls() {
        val n = BoatTrack.n
        var k = 0
        // trois sous chaque barrière, au milieu de la partie couverte : un peu avant, dessous, un peu après
        for (b in 0 until barN) {
            val lat = if (barL0[b] < -BAR_FULL + 0.1f && barL1[b] > BAR_FULL - 0.1f) 0f
                else ((barL0[b] + barL1[b]) / 2f).coerceIn(-BoatTrack.HALF_W + 3f, BoatTrack.HALF_W - 3f)
            for (o in floatArrayOf(-4f, 2f, 8f)) {
                if (k < PEARL_MAX && place(barIdx[b] + (o / BoatTrack.STEP).toInt(), lat, qx, qz, k)) k++
            }
        }
        // trois colliers de quatre dans des lignes droites libres (loin des barrières, étoiles et bulles)
        var groups = 0
        var i = (n * 0.10f).toInt()
        while (i < n * 0.92f && groups < 3) {
            if (straight(i, 15f, 25f, 0.018f) && clearAround(i, 12f) && farFromBarriers(i, 70f)) {
                val side = if (groups % 2 == 0) 1f else -1f
                for (j in 0 until 4) {
                    val lat = side * (5f - 2.5f * j)
                    if (k < PEARL_MAX && place(i + ((j * 5.5f) / BoatTrack.STEP).toInt(), lat, qx, qz, k)) k++
                }
                groups++
                i += (n * 0.18f).toInt()
            } else i += 8
        }
        pearlN = k
    }

    private fun nearStar(idx: Int): Boolean {
        val x = BoatTrack.px[idx % BoatTrack.n]; val z = BoatTrack.pz[idx % BoatTrack.n]
        for (s in 0 until starN) { val dx = sx[s] - x; val dz = sz[s] - z; if (dx * dx + dz * dz < 14f * 14f) return true }
        return false
    }
}
