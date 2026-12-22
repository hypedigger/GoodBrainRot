package com.goodbrainrot.app.ui.boat

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

// ===========================================================================
// « Turbo Glisse » (démo) — le lagon : tracé du chenal, relief du fond, îles.
//
// Repère : Y vers le haut, l'eau au repos à Y = 0, unité : le mètre. Un cap c donne la direction
// (sin c, cos c) dans le plan (X, Z) ; la droite du bateau est alors (-cos c, sin c) : tourner à droite
// DIMINUE le cap (repère direct, Y en haut).
//
// Le circuit est une boucle de droites et d'arcs de cercle francs (rayons de 26 à 80 m : on tient une glissade d'un
// bout à l'autre), un peu adoucis puis rééchantillonnés tous les 50 cm : grande courbe, passe en S, angle droit,
// mangrove ondulante, épingle, demi-tour autour de l'île du phare, arche, grande baie.
//
// Les bords sont NATURELS et suivent une table ([SHORES]) : pour chaque rive, de tel mètre à tel mètre, un genre de
// rivage (plage, récif de corail, rochers, mangrove, roseaux, falaise, banc de sable) et la distance de la ligne d'eau à l'axe. Cette
// ligne sert à la fois au relief dessiné ET à la limite de conduite : on touche exactement ce qu'on voit.
// Le relief est une carte de hauteurs calculée une fois : chenal profond, haut-fond clair, rivage, lagon, îles, puis le
// large. La même carte sert à l'eau (couleur, fond visible, écume de rivage), au maillage des îles et au décor.
// ===========================================================================
internal object BoatTrack {
    /** Demi-largeur du chenal toujours profond (étoiles, bulles, aide d'alignement). */
    const val HALF_W = 10f
    /** De l'axe du bateau à la ligne d'eau au contact (la coque de travers fait ~1,3 m de demi-largeur). */
    const val HULL = 1.3f
    /** Pas d'échantillonnage du tracé. */
    const val STEP = 0.5f

    // sommets du polygone et rayon de l'arc qui arrondit chacun (x, z, rayon) — départ en (0, 0), cap +Z
    private val CORNERS = floatArrayOf(
        0f, 152f, 80f,                             // grande courbe à gauche
        106f, 152f, 60f, 144f, 162f, 60f,          // passe des rochers (S si doux qu'une seule glissade le traverse)
        206f, 162f, 34f,                           // angle droit de la falaise
        206f, 112f, 45f, 184f, 68f, 50f, 192f, 20f, 60f,   // mangrove (ondulations)
        192f, -40f, 26f, 140f, -40f, 26f,          // épingle autour de la langue de sable
        140f, 72f, 33f, 74f, 72f, 33f,             // demi-tour à droite autour de l'île du phare
        74f, -84f, 34f, 0f, -84f, 34f              // grande baie, retour au départ
    )

    // --- rivages --------------------------------------------------------------
    const val BEACH = 0; const val REEF = 1; const val ROCK = 2; const val MANGROVE = 3; const val REEDS = 4; const val CLIFF = 5; const val SANDBAR = 6

    /** Rivages : rive (-1 gauche, +1 droite), début et fin (m depuis le départ), genre, distance axe → ligne d'eau (m).
     *  L'extérieur des virages est plus large : on peut y laisser filer une glissade. */
    val SHORES = floatArrayOf(
        // rive gauche
        -1f, 0f, 34f, 0f, 14f,         // plage des palmiers
        -1f, 34f, 62f, 6f, 14f,        // banc de sable
        -1f, 62f, 206f, 0f, 14f,       // l'île longue : plage et palmeraie, intérieur de la grande courbe
        -1f, 206f, 284f, 2f, 14f,      // passe des rochers
        -1f, 284f, 352f, 0f, 13.5f,    // pointe de sable de l'angle droit
        -1f, 352f, 478f, 3f, 14f,      // mangrove
        -1f, 478f, 592f, 0f, 13f,      // langue de sable de l'épingle
        -1f, 592f, 628f, 1f, 15f,      // haut-fond de corail
        -1f, 628f, 742f, 0f, 18f,      // dunes et palmiers, extérieur du demi-tour
        -1f, 742f, 818f, 2f, 14f,      // couloir de l'arche
        -1f, 818f, 936f, 4f, 14f,      // roselière, intérieur de la grande baie
        -1f, 936f, 958f, 6f, 14f,
        -1f, 958f, 2000f, 0f, 14f,
        // rive droite
        1f, 0f, 44f, 0f, 14f,          // plage du ponton
        1f, 44f, 206f, 1f, 18f,        // grand récif de corail, extérieur de la grande courbe
        1f, 206f, 280f, 2f, 14f,       // passe des rochers
        1f, 280f, 358f, 5f, 18f,       // falaise verte, extérieur de l'angle droit
        1f, 358f, 462f, 3f, 14f,       // mangrove
        1f, 462f, 484f, 6f, 15f,
        1f, 484f, 594f, 5f, 18f,       // falaise ocre, extérieur de l'épingle
        1f, 594f, 640f, 1f, 15f,       // haut-fond de corail
        1f, 640f, 744f, 2f, 13.5f,     // rochers de l'île du phare
        1f, 744f, 818f, 2f, 14f,       // couloir de l'arche
        1f, 818f, 2000f, 0f, 17f       // village de la grande baie
    )
    // profil de chaque genre : largeur et profondeur du haut-fond, crête du rivage, hauteur et largeur de la terre, roche, corail, vase
    private const val NP = 9
    private val PROFILE = floatArrayOf(
        5.0f, 0.65f, 1.00f, 2.1f, 14f, 0f, 0f, 0f,          // plage
        5.0f, 0.55f, -0.35f, -0.55f, 11f, 0f, 1f, 0f,       // récif : la crête affleure, le corail dépasse
        1.2f, 1.30f, 1.10f, 1.9f, 8f, 1f, 0f, 0f,           // rochers
        3.0f, 0.70f, 0.70f, 0.9f, 13f, 0f, 0f, 1f,          // mangrove
        4.0f, 0.60f, 0.75f, 0.9f, 9f, 0f, 0f, 0.45f,        // roselière
        1.4f, 1.20f, 0.50f, 5.0f, 17f, 0.75f, 0f, 0f,       // falaise
        6.0f, 0.55f, 0.80f, 0.75f, 5f, 0f, 0f, 0f           // banc de sable nu
    )
    /** Position de l'arche naturelle (m depuis le départ). */
    const val ARCH_M = 783f

    /** Par rive (0 gauche, 1 droite) : genre, distance axe → ligne d'eau et largeur du haut-fond, à chaque échantillon. */
    lateinit var kind: Array<IntArray>; private set
    lateinit var edge: Array<FloatArray>; private set
    lateinit var shelf: Array<FloatArray>; private set
    private lateinit var prof: Array<Array<FloatArray>>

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
    const val DIST_MAX = 38f
    /** Écart à la ligne d'eau (m, négatif = côté chenal, positif = côté terre). */
    lateinit var edgeMap: FloatArray; private set
    /** Part de roche, de corail et de vase/verdure du sol (0..1). */
    lateinit var rockMap: FloatArray; private set
    lateinit var coralMap: FloatArray; private set
    lateinit var mudMap: FloatArray; private set

    /** Îles en plus des rivages : x, z, rayon, hauteur (la première porte le phare). */
    val ISLANDS = floatArrayOf(
        107f, 39f, 15f, 3.4f,      // île du phare, au cœur du demi-tour
        100f, 114f, 17f, 4.6f,
        38f, 42f, 16f, 4.0f,
        36f, -24f, 13f, 3.0f,
        -50f, 70f, 22f, 5.0f,
        -46f, -45f, 14f, 3.2f,
        254f, 78f, 20f, 4.6f,
        250f, -20f, 13f, 3.0f,
        110f, 222f, 24f, 6.0f,
        22f, 212f, 15f, 3.4f,
        262f, 206f, 18f, 4.2f,
        60f, -156f, 22f, 4.6f,
        164f, -104f, 15f, 3.6f
    )

    @Volatile private var built = false

    /** Construit le tracé et la carte du relief (une seule fois, ~100 ms). */
    @Synchronized fun ensure() {
        if (built) return
        val t0 = System.nanoTime()
        buildPath()
        buildShores()
        buildMap()
        built = true
        android.util.Log.i("BoatGl", "track: ${(System.nanoTime() - t0) / 1000000} ms, $n samples, ${length.toInt()} m")
    }

    private fun buildPath() {
        // polygone à coins ronds : droites et arcs, échantillonnés tous les ~25 cm
        val m = CORNERS.size / 3
        val fx = FloatArray(6000); val fz = FloatArray(6000); var c = 0
        var qx = 0f; var qz = 0f
        for (k in 0..m) {
            val last = k == m
            val vx = if (last) 0f else CORNERS[k * 3]; val vz = if (last) 0f else CORNERS[k * 3 + 1]
            val a = atan2(vx - qx, vz - qz)
            var turn = 0f; var b = a
            if (!last) {
                val nx = if (k == m - 1) 0f else CORNERS[k * 3 + 3]; val nz = if (k == m - 1) 0f else CORNERS[k * 3 + 4]
                b = atan2(nx - vx, nz - vz); turn = BoatWorld.wrap(b - a)
            }
            val r = if (last) 0f else CORNERS[k * 3 + 2]
            val t = r * tan(abs(turn) / 2f)
            val ex = vx - sin(a) * t; val ez = vz - cos(a) * t
            val ns = max(1, (hyp(ex - qx, ez - qz) / 0.25f).toInt())
            for (i in 0 until ns) { fx[c] = qx + (ex - qx) * i / ns; fz[c++] = qz + (ez - qz) * i / ns }
            if (last) break
            val na = max(1, (r * abs(turn) / 0.25f).toInt()); val sg = if (turn > 0f) 1f else -1f
            for (i in 0 until na) {
                val h = a + turn * i / na
                // (centre à gauche du cap si on tourne à gauche ; position = centre + rayon perpendiculaire)
                fx[c] = ex + sg * r * (cos(a) - cos(h)); fz[c++] = ez + sg * r * (sin(h) - sin(a))
            }
            qx = vx + sin(b) * t; qz = vz + cos(b) * t
        }
        // entrées et sorties d'arc adoucies (deux moyennes glissantes de ±5 m)
        blurLoop(fx, c, 20); blurLoop(fz, c, 20); blurLoop(fx, c, 20); blurLoop(fz, c, 20)
        var total = 0f
        for (i in 0 until c) total += hyp(fx[(i + 1) % c] - fx[i], fz[(i + 1) % c] - fz[i])
        n = (total / STEP).toInt()
        val step = total / n
        length = total
        px = FloatArray(n); pz = FloatArray(n); tx = FloatArray(n); tz = FloatArray(n)
        var seg = 0; var acc = 0f
        var segLen = hyp(fx[1] - fx[0], fz[1] - fz[0])
        for (i in 0 until n) {
            val target = i * step
            while (acc + segLen < target && seg < c - 1) {
                acc += segLen; seg++
                segLen = hyp(fx[(seg + 1) % c] - fx[seg], fz[(seg + 1) % c] - fz[seg])
            }
            val u = if (segLen > 1e-6f) (target - acc) / segLen else 0f
            px[i] = fx[seg] + (fx[(seg + 1) % c] - fx[seg]) * u
            pz[i] = fz[seg] + (fz[(seg + 1) % c] - fz[seg]) * u
        }
        for (i in 0 until n) {
            val a = (i - 2 + n) % n; val b = (i + 2) % n
            val dx = px[b] - px[a]; val dz = pz[b] - pz[a]
            val l = max(hyp(dx, dz), 1e-6f)
            tx[i] = dx / l; tz[i] = dz / l
        }
    }

    /** Moyenne glissante de ±[r] cases sur une boucle de [c] cases. */
    private fun blurLoop(a: FloatArray, c: Int, r: Int) {
        val src = a.copyOf(c)
        var sum = 0.0
        for (k in -r..r) sum += src[((k % c) + c) % c]
        for (i in 0 until c) {
            a[i] = (sum / (2 * r + 1)).toFloat()
            sum += src[(i + r + 1) % c] - src[((i - r) % c + c) % c]
        }
    }

    private fun buildShores() {
        kind = Array(2) { IntArray(n) }
        prof = Array(2) { Array(NP) { FloatArray(n) } }
        for (sd in 0..1) {
            val side = if (sd == 0) -1f else 1f
            var k = 0
            while (k < SHORES.size) {
                if (SHORES[k] == side) {
                    val st = SHORES[k + 3].toInt()
                    for (i in 0 until n) if (i * STEP >= SHORES[k + 1] && i * STEP < SHORES[k + 2]) {
                        kind[sd][i] = st
                        prof[sd][0][i] = SHORES[k + 4]
                        for (q in 0 until NP - 1) prof[sd][q + 1][i] = PROFILE[st * (NP - 1) + q]
                    }
                }
                k += 5
            }
            // passages progressifs d'un rivage à l'autre, puis petites avancées et criques
            for (q in 0 until NP) { blurLoop(prof[sd][q], n, 14); blurLoop(prof[sd][q], n, 14) }
            val w = prof[sd][0]
            for (i in 0 until n) {
                val u = i.toFloat() / n
                w[i] += 0.55f * sin(u * 6.2832f * 23f + sd * 2f) + 0.40f * sin(u * 6.2832f * 57f + sd)
                // la terre s'élargit et s'amincit : des îles qui se suivent, pas un quai
                prof[sd][5][i] *= 0.82f + 0.24f * sin(u * 6.2832f * 11f + sd * 1.7f) + 0.14f * sin(u * 6.2832f * 31f + sd)
            }
        }
        edge = Array(2) { prof[it][0] }
        shelf = Array(2) { prof[it][1] }
    }

    /** Hauteur du sol à [e] mètres de la ligne d'eau, rive [sd], échantillon [i] ([nz] : bruit 0..1). */
    private fun profile(e: Float, sd: Int, i: Int, nz: Float): Float {
        val p = prof[sd]
        val sh = p[1][i]; val sdp = p[2][i]; val crest = p[3][i]; val land = p[4][i] * (0.72f + 0.56f * nz); val lw = p[5][i]
        val h = when {
            e < -sh -> -6.2f + (6.2f - sdp) * smooth(-sh - 3.8f, -sh, e)
            e < 0f -> { val t = 1f + e / sh; -sdp * (1f - t * t * t) }
            e < 1.8f -> { val u = 1f - e / 1.8f; crest * (1f - u * u) }
            else -> crest + (land - crest) * smooth(1.8f, min(lw * 0.6f, 9f), e)
        }
        val back = smooth(lw, lw + 6f, e)
        return h + (-1.0f - 0.7f * nz - h) * back
    }

    private fun hyp(a: Float, b: Float) = sqrt(a * a + b * b)

    private fun buildMap() {
        var minX = 1e9f; var maxX = -1e9f; var minZ = 1e9f; var maxZ = -1e9f
        for (i in 0 until n) { minX = min(minX, px[i]); maxX = max(maxX, px[i]); minZ = min(minZ, pz[i]); maxZ = max(maxZ, pz[i]) }
        val cx = (minX + maxX) / 2f; val cz = (minZ + maxZ) / 2f
        mapSize = max(maxX - minX, maxZ - minZ) + 190f
        mapX0 = cx - mapSize / 2f; mapZ0 = cz - mapSize / 2f
        val cell = mapSize / MAP_N
        dist = FloatArray(MAP_N * MAP_N)
        val near = IntArray(MAP_N * MAP_N)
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
                    if (d2 < dist[row + xx]) { dist[row + xx] = d2; near[row + xx] = i }
                }
            }
        }
        for (i in dist.indices) dist[i] = sqrt(dist[i])
        height = FloatArray(MAP_N * MAP_N); edgeMap = FloatArray(MAP_N * MAP_N)
        rockMap = FloatArray(MAP_N * MAP_N); coralMap = FloatArray(MAP_N * MAP_N); mudMap = FloatArray(MAP_N * MAP_N)
        val bx0 = minX - 55f; val bx1 = maxX + 55f; val bz0 = minZ - 55f; val bz1 = maxZ + 55f
        for (zz in 0 until MAP_N) {
            val wz = mapZ0 + (zz + 0.5f) * cell
            for (xx in 0 until MAP_N) {
                val wx = mapX0 + (xx + 0.5f) * cell
                val o = zz * MAP_N + xx
                val d = dist[o]
                val nz = noise(wx * 0.075f, wz * 0.075f)
                var h: Float; val e: Float
                if (d < DIST_MAX - 0.01f) {
                    val i = near[o]
                    val sd = if (lateral(wx, wz, i) < 0f) 0 else 1
                    e = d - edge[sd][i]
                    h = profile(e, sd, i, nz)
                    val fade = 1f - smooth(prof[sd][5][i], prof[sd][5][i] + 6f, e)
                    rockMap[o] = prof[sd][6][i] * fade; mudMap[o] = prof[sd][8][i] * fade
                    // corail : le récif, et des massifs épars dans le lagon derrière les rivages
                    coralMap[o] = max(prof[sd][7][i] * smooth(-prof[sd][1][i] - 1f, -0.5f, e), 0.8f * (1f - fade))
                } else { e = 20f; h = -1.0f - 0.7f * nz; coralMap[o] = 0.8f }
                edgeMap[o] = e
                // îles (jamais sur le chenal ni sur son haut-fond)
                val room = smooth(3f, 12f, e)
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
                h += max(0f, -1.6f + 1.25f * isl - h) * room
                // le large : fond qui plonge au-delà du lagon
                val ox = max(max(bx0 - wx, wx - bx1), 0f); val oz = max(max(bz0 - wz, wz - bz1), 0f)
                val out = smooth(0f, 70f, sqrt(ox * ox + oz * oz))
                h = h + (-8f - h) * out
                height[o] = h
            }
        }
        // au cœur des virages et des langues de terre, deux rives se rejoignent : on fond leurs reliefs (jamais près de l'eau navigable)
        val sm = height.copyOf(); val tmp = FloatArray(MAP_N); val tm2 = FloatArray(MAP_N)
        for (pass in 0 until 2) {
            for (zz in 0 until MAP_N) { System.arraycopy(sm, zz * MAP_N, tmp, 0, MAP_N); boxLine(tmp, tm2); System.arraycopy(tm2, 0, sm, zz * MAP_N, MAP_N) }
            for (xx in 0 until MAP_N) { for (q in 0 until MAP_N) tmp[q] = sm[q * MAP_N + xx]; boxLine(tmp, tm2); for (q in 0 until MAP_N) sm[q * MAP_N + xx] = tm2[q] }
        }
        for (o in height.indices) height[o] += (sm[o] - height[o]) * smooth(2.5f, 7f, edgeMap[o])
    }

    /** Moyenne glissante de ±3 cases de [src] vers [out] (bords répétés). */
    private fun boxLine(src: FloatArray, out: FloatArray) {
        val r = 3
        for (i in src.indices) { var t = 0f; for (k in -r..r) t += src[(i + k).coerceIn(0, src.size - 1)]; out[i] = t / (2 * r + 1) }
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

    private fun cellAt(x: Float, z: Float): Int {
        val cell = mapSize / MAP_N
        val xi = ((x - mapX0) / cell).toInt(); val zi = ((z - mapZ0) / cell).toInt()
        return if (xi < 0 || zi < 0 || xi >= MAP_N || zi >= MAP_N) -1 else zi * MAP_N + xi
    }

    /** Écart à la ligne d'eau du rivage le plus proche (négatif = côté chenal). */
    fun edgeAt(x: Float, z: Float): Float { val c = cellAt(x, z); return if (c < 0) 20f else edgeMap[c] }
    fun rockAt(x: Float, z: Float): Float { val c = cellAt(x, z); return if (c < 0) 0f else rockMap[c] }
    fun mudAt(x: Float, z: Float): Float { val c = cellAt(x, z); return if (c < 0) 0f else mudMap[c] }

    /** Échantillon du tracé à [m] mètres du départ. */
    fun at(m: Float): Int = (((m / length * n).toInt() % n) + n) % n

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
