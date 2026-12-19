package com.goodbrainrot.app.ui.boat

import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// ===========================================================================
// « Turbo Glisse » (démo) — le lagon : tracé du chenal, relief du fond, îles.
//
// Repère : Y vers le haut, l'eau au repos à Y = 0, unité : le mètre. Un cap c donne la direction
// (sin c, cos c) dans le plan (X, Z) ; la droite du bateau est alors (-cos c, sin c) : tourner à droite
// DIMINUE le cap (repère direct, Y en haut).
//
// Le circuit est une boucle fermée (spline de Catmull-Rom rééchantillonnée tous les 50 cm) : grande
// courbe, angle droit, chicane en S, épingle, long demi-tour autour d'une île, puis retour.
// Le relief est une carte de hauteurs calculée une fois : chenal profond, banc de sable sur les bords
// (il freine le bateau), lagon peu profond autour, îles, puis le large. La même carte sert à l'eau
// (couleur, fond visible, écume de rivage), au maillage des îles et au placement du décor.
// ===========================================================================
internal object BoatTrack {
    /** Demi-largeur du chenal navigable. */
    const val HALF_W = 10f
    /** Largeur du banc de sable de chaque côté (au-delà : la ligne de bouées qui renvoie le bateau). */
    const val SAND_W = 4.5f
    /** Pas d'échantillonnage du tracé. */
    const val STEP = 0.5f

    // points de passage (x, z) — départ en (0, 0), cap +Z
    private val CTRL = floatArrayOf(
        0f, 0f, 0f, 55f,
        8f, 105f, 42f, 148f, 98f, 166f,            // grande courbe
        150f, 167f, 181f, 160f, 189f, 132f,        // angle droit
        188f, 100f, 180f, 72f, 197f, 46f, 189f, 20f,   // chicane en S
        190f, -8f, 185f, -25f, 170f, -31f, 155f, -25f, 150f, -8f,   // épingle
        150f, 38f, 140f, 65f, 115f, 76f, 90f, 65f, 80f, 38f,        // long demi-tour autour de l'île
        80f, 0f, 80f, -38f,
        68f, -65f, 40f, -75f, 12f, -66f, 0f, -40f  // retour
    )

    var n = 0; private set
    lateinit var px: FloatArray; private set
    lateinit var pz: FloatArray; private set
    /** Tangente unitaire (direction de marche). */
    lateinit var tx: FloatArray; private set
    lateinit var tz: FloatArray; private set
    var length = 0f; private set

    // --- carte du relief -----------------------------------------------------
    const val MAP_N = 512
    var mapX0 = 0f; private set
    var mapZ0 = 0f; private set
    var mapSize = 1f; private set
    /** Hauteur du fond (m, négative sous l'eau). */
    lateinit var height: FloatArray; private set
    /** Distance au tracé (m, plafonnée à [DIST_MAX]). */
    lateinit var dist: FloatArray; private set
    const val DIST_MAX = 32f

    /** Îles : x, z, rayon, hauteur. */
    val ISLANDS = floatArrayOf(
        115f, 38f, 13f, 3.2f,      // au cœur du demi-tour
        92f, 122f, 20f, 5.0f,      // grande île centrale (phare)
        40f, 28f, 19f, 4.2f,
        40f, -32f, 11f, 2.4f,
        -48f, 70f, 24f, 5.5f,
        -40f, -45f, 16f, 3.4f,
        232f, 70f, 22f, 5.0f,
        226f, -30f, 14f, 3.0f,
        120f, 214f, 26f, 6.0f,
        30f, 205f, 15f, 3.2f,
        228f, 190f, 18f, 4.0f,
        70f, -122f, 22f, 4.6f,
        160f, -78f, 15f, 3.4f,
        118f, -18f, 10f, 2.2f
    )

    @Volatile private var built = false

    /** Construit le tracé et la carte du relief (une seule fois, ~100 ms). */
    @Synchronized fun ensure() {
        if (built) return
        val t0 = System.nanoTime()
        buildPath()
        buildMap()
        built = true
        android.util.Log.i("BoatGl", "track: ${(System.nanoTime() - t0) / 1000000} ms, $n samples, ${length.toInt()} m")
    }

    private fun buildPath() {
        val m = CTRL.size / 2
        // spline fermée, échantillonnée finement puis rééchantillonnée à pas constant
        val fine = 40
        val fx = FloatArray(m * fine + 1); val fz = FloatArray(m * fine + 1)
        for (i in 0 until m) {
            val p0 = (i - 1 + m) % m; val p1 = i; val p2 = (i + 1) % m; val p3 = (i + 2) % m
            for (k in 0 until fine) {
                val t = k / fine.toFloat(); val t2 = t * t; val t3 = t2 * t
                fx[i * fine + k] = cr(CTRL[p0 * 2], CTRL[p1 * 2], CTRL[p2 * 2], CTRL[p3 * 2], t, t2, t3)
                fz[i * fine + k] = cr(CTRL[p0 * 2 + 1], CTRL[p1 * 2 + 1], CTRL[p2 * 2 + 1], CTRL[p3 * 2 + 1], t, t2, t3)
            }
        }
        fx[m * fine] = fx[0]; fz[m * fine] = fz[0]
        var total = 0f
        for (i in 0 until m * fine) total += hyp(fx[i + 1] - fx[i], fz[i + 1] - fz[i])
        n = (total / STEP).toInt()
        val step = total / n
        length = total
        px = FloatArray(n); pz = FloatArray(n); tx = FloatArray(n); tz = FloatArray(n)
        var seg = 0; var acc = 0f
        var segLen = hyp(fx[1] - fx[0], fz[1] - fz[0])
        for (i in 0 until n) {
            val target = i * step
            while (acc + segLen < target && seg < m * fine - 1) {
                acc += segLen; seg++
                segLen = hyp(fx[seg + 1] - fx[seg], fz[seg + 1] - fz[seg])
            }
            val u = if (segLen > 1e-6f) (target - acc) / segLen else 0f
            px[i] = fx[seg] + (fx[seg + 1] - fx[seg]) * u
            pz[i] = fz[seg] + (fz[seg + 1] - fz[seg]) * u
        }
        for (i in 0 until n) {
            val a = (i - 2 + n) % n; val b = (i + 2) % n
            val dx = px[b] - px[a]; val dz = pz[b] - pz[a]
            val l = max(hyp(dx, dz), 1e-6f)
            tx[i] = dx / l; tz[i] = dz / l
        }
    }

    private fun cr(a: Float, b: Float, c: Float, d: Float, t: Float, t2: Float, t3: Float): Float =
        0.5f * ((2f * b) + (-a + c) * t + (2f * a - 5f * b + 4f * c - d) * t2 + (-a + 3f * b - 3f * c + d) * t3)

    private fun hyp(a: Float, b: Float) = sqrt(a * a + b * b)

    private fun buildMap() {
        var minX = 1e9f; var maxX = -1e9f; var minZ = 1e9f; var maxZ = -1e9f
        for (i in 0 until n) { minX = min(minX, px[i]); maxX = max(maxX, px[i]); minZ = min(minZ, pz[i]); maxZ = max(maxZ, pz[i]) }
        val cx = (minX + maxX) / 2f; val cz = (minZ + maxZ) / 2f
        mapSize = max(maxX - minX, maxZ - minZ) + 190f
        mapX0 = cx - mapSize / 2f; mapZ0 = cz - mapSize / 2f
        val cell = mapSize / MAP_N
        dist = FloatArray(MAP_N * MAP_N)
        // distance au tracé : chaque échantillon « tamponne » son voisinage (bien plus rapide que la force brute)
        val rad = (DIST_MAX / cell).toInt() + 1
        // (un échantillon sur trois suffit : 1,5 m d'écart, erreur de quelques centimètres ; distances au carré, racine à la fin)
        val far2 = DIST_MAX * DIST_MAX
        java.util.Arrays.fill(dist, far2)
        for (i in 0 until n step 3) {
            val gx = ((px[i] - mapX0) / cell).toInt(); val gz = ((pz[i] - mapZ0) / cell).toInt()
            for (zz in max(0, gz - rad)..min(MAP_N - 1, gz + rad)) {
                val wz = mapZ0 + (zz + 0.5f) * cell - pz[i]
                val row = zz * MAP_N
                for (xx in max(0, gx - rad)..min(MAP_N - 1, gx + rad)) {
                    val wx = mapX0 + (xx + 0.5f) * cell - px[i]
                    val d2 = wx * wx + wz * wz
                    if (d2 < dist[row + xx]) dist[row + xx] = d2
                }
            }
        }
        for (i in dist.indices) dist[i] = sqrt(dist[i])
        height = FloatArray(MAP_N * MAP_N)
        val bx0 = minX - 55f; val bx1 = maxX + 55f; val bz0 = minZ - 55f; val bz1 = maxZ + 55f
        for (zz in 0 until MAP_N) {
            val wz = mapZ0 + (zz + 0.5f) * cell
            for (xx in 0 until MAP_N) {
                val wx = mapX0 + (xx + 0.5f) * cell
                val d = dist[zz * MAP_N + xx]
                // chenal profond → banc de sable → lagon
                val bank = smooth(HALF_W - 3.5f, HALF_W + 1.2f, d)
                var h = -6.2f + (6.2f - 0.62f) * bank
                val lagoon = smooth(HALF_W + SAND_W - 0.5f, HALF_W + SAND_W + 5f, d)
                val nz = noise(wx * 0.045f, wz * 0.045f)
                h += lagoon * (-0.75f - 0.75f * nz)
                // îles (jamais sur le chenal ni sur son banc de sable)
                val room = smooth(HALF_W + SAND_W + 2.5f, HALF_W + SAND_W + 11f, d)
                var isl = 0f
                var k = 0
                while (k < ISLANDS.size) {
                    val dx = wx - ISLANDS[k]; val dz = wz - ISLANDS[k + 1]
                    val r0 = ISLANDS[k + 2]
                    if (dx * dx + dz * dz > r0 * r0 * 5f) { k += 4; continue }      // trop loin de cette île
                    val r = r0 * (1f + 0.22f * noise(wx * 0.06f + k, wz * 0.06f - k) - 0.11f)
                    val q = (dx * dx + dz * dz) / (r * r)
                    if (q < 4f) isl = max(isl, (ISLANDS[k + 3] + 1.6f) * exp(-q * 1.7f) * (1f + 0.25f * noise(wx * 0.11f, wz * 0.11f)))
                    k += 4
                }
                h += isl * room
                // le large : fond qui plonge au-delà du lagon
                val ox = max(max(bx0 - wx, wx - bx1), 0f); val oz = max(max(bz0 - wz, wz - bz1), 0f)
                val out = smooth(0f, 70f, sqrt(ox * ox + oz * oz))
                h = h + (-8f - h) * out
                height[zz * MAP_N + xx] = h
            }
        }
    }

    private fun smooth(a: Float, b: Float, x: Float): Float {
        val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /** Bruit de valeur lissé, 0..1 (relief et placement du décor). */
    fun noise(x: Float, y: Float): Float {
        val xi = floor(x); val yi = floor(y)
        val fx = x - xi; val fy = y - yi
        val u = fx * fx * (3f - 2f * fx); val v = fy * fy * (3f - 2f * fy)
        val a = hash(xi.toInt(), yi.toInt()); val b = hash(xi.toInt() + 1, yi.toInt())
        val c = hash(xi.toInt(), yi.toInt() + 1); val d = hash(xi.toInt() + 1, yi.toInt() + 1)
        return a + (b - a) * u + (c - a) * v + (a - b - c + d) * u * v
    }

    private fun hash(x: Int, y: Int): Float {
        var h = x * 374761393 + y * 668265263
        h = (h xor (h ushr 13)) * 1274126177
        return ((h xor (h ushr 16)) and 0xFFFF) / 65535f
    }

    /** Hauteur du fond en un point (interpolation bilinéaire de la carte). */
    fun groundAt(x: Float, z: Float): Float {
        val cell = mapSize / MAP_N
        val fx = ((x - mapX0) / cell - 0.5f).coerceIn(0f, MAP_N - 1.001f)
        val fz = ((z - mapZ0) / cell - 0.5f).coerceIn(0f, MAP_N - 1.001f)
        val x0 = fx.toInt(); val z0 = fz.toInt()
        val u = fx - x0; val v = fz - z0
        val i = z0 * MAP_N + x0
        val a = height[i]; val b = height[i + 1]; val c = height[i + MAP_N]; val d = height[i + MAP_N + 1]
        return a + (b - a) * u + (c - a) * v + (a - b - c + d) * u * v
    }

    /** Distance au tracé en un point (plafonnée). */
    fun distAt(x: Float, z: Float): Float {
        val cell = mapSize / MAP_N
        val xi = ((x - mapX0) / cell).toInt(); val zi = ((z - mapZ0) / cell).toInt()
        if (xi < 0 || zi < 0 || xi >= MAP_N || zi >= MAP_N) return DIST_MAX
        return dist[zi * MAP_N + xi]
    }

    /** Échantillon du tracé le plus proche, cherché autour de [hint] (ou partout si [hint] < 0). */
    fun nearest(x: Float, z: Float, hint: Int): Int {
        var best = 0; var bd = Float.MAX_VALUE
        if (hint < 0) {
            var i = 0
            while (i < n) { val dx = px[i] - x; val dz = pz[i] - z; val d = dx * dx + dz * dz; if (d < bd) { bd = d; best = i }; i += 2 }
            return best
        }
        for (k in -30..60) {
            val i = ((hint + k) % n + n) % n
            val dx = px[i] - x; val dz = pz[i] - z; val d = dx * dx + dz * dz
            if (d < bd) { bd = d; best = i }
        }
        return best
    }

    /** Écart latéral signé au tracé (positif = à droite du sens de marche). */
    fun lateral(x: Float, z: Float, i: Int): Float = -(x - px[i]) * tz[i] + (z - pz[i]) * tx[i]

    /** Cap du tracé à l'échantillon [i]. */
    fun heading(i: Int): Float = atan2(tx[i], tz[i])

    /** Courbure signée lissée autour de [i] (rad/m, positive = le cap augmente = virage à gauche). */
    fun curvature(i: Int): Float {
        val a = ((i - 12) % n + n) % n; val b = (i + 12) % n
        var dh = heading(b) - heading(a)
        while (dh > Math.PI) dh -= (2 * Math.PI).toFloat()
        while (dh < -Math.PI) dh += (2 * Math.PI).toFloat()
        return dh / (24 * STEP)
    }
}
