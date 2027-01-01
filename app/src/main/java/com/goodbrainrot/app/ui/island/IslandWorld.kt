package com.goodbrainrot.app.ui.island

import android.opengl.Matrix
import com.goodbrainrot.app.ui.garden.SN
import com.goodbrainrot.app.ui.garden.TAU
import com.goodbrainrot.app.ui.garden.sstep
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

// ===========================================================================
// L'île aux jeux en 3D — plan de l'île (mêmes emplacements que l'illustration :
// 1 unité ≈ 90 px de large de l'image source, profondeur ramenée de la vue en
// plongée), relief du sol, tracés animés (circuit, vol de l'avion), lieux
// touchables, caméra (cadrage, respiration, entrée) et état partagé entre
// l'interface et le fil GL. Tout est déterministe : l'interface recalcule la
// même caméra que le rendu pour poser les étiquettes et viser les touchers.
// ===========================================================================

internal object IslandWorld {
    /** Hauteur de la pelouse ; la mer est à 0. */
    const val GRASS = 0.42f
    const val LAGOON_Y = 0.30f

    /** Pixels de l'illustration source (832 × 1216) -> monde. */
    fun wx(px: Float) = (px - 416f) / 90f
    fun wz(py: Float) = (py - 590f) / 69f

    // ---- contour de l'île : rectangle très arrondi, ventre au sud (plage du port) ----
    const val CX = -0.10f; const val CZ = -0.75f
    private const val HX = 4.62f; private const val HZ = 5.45f; private const val RC = 2.5f
    private const val NA = 1024
    private val outR = FloatArray(NA + 1)

    private fun sdIsland(x: Float, z: Float): Float {
        val qx = abs(x - CX) - (HX - RC); val qz = abs(z - CZ) - (HZ - RC)
        val ox = max(qx, 0f); val oz = max(qz, 0f)
        var sd = sqrt(ox * ox + oz * oz) + min(max(qx, qz), 0f) - RC
        sd -= 0.35f * exp(-((x + 0.7f) / 2.6f).pow(2)) * sstep(1.5f, 4.5f, z)   // ventre de la plage du port
        val a = atan2(z - CZ, x - CX)
        sd += (SN.fbm(cos(a) * 2.2f + 5f, sin(a) * 2.2f + 5f, 3, 41) - 0.5f) * 0.35f   // contour un peu irrégulier
        return sd
    }

    init {
        for (i in 0..NA) {
            val a = i.toFloat() / NA * TAU
            val dx = cos(a); val dz = sin(a)
            var lo = 0f; var hi = 12f
            repeat(28) { val mid = (lo + hi) * 0.5f; if (sdIsland(CX + dx * mid, CZ + dz * mid) < 0f) lo = mid else hi = mid }
            outR[i] = (lo + hi) * 0.5f
        }
    }

    /** Rayon du contour (pied de la pelouse) dans la direction [a] (radians, atan2(z, x) autour du centre). */
    fun outline(a: Float): Float {
        var t = a / TAU; t -= kotlin.math.floor(t)
        val f = t * NA; val i = f.toInt().coerceIn(0, NA - 1); val k = f - i
        return outR[i] + (outR[i + 1] - outR[i]) * k
    }

    /** Largeur de plage (au-delà de la pelouse, jusqu'à la ligne d'eau) dans la direction [a]. */
    fun sandWidth(a: Float): Float {
        val s = sin(a); val c = cos(a)
        return 0.26f + 0.74f * sstep(0.3f, 0.85f, s) * (1f - 0.45f * sstep(0.55f, 0.95f, c)) + 0.12f * sstep(0.5f, 0.95f, -c) * sstep(-0.2f, 0.6f, s)
    }

    /** Profil du bord : [e] = distance radiale au pied de la pelouse (négatif dedans), [w] = largeur de plage. */
    fun edgeHeight(e: Float, w: Float): Float = when {
        e < -EDGE -> GRASS
        e < 0f -> { val k = (e + EDGE) / EDGE; 0.30f + (GRASS - 0.30f) * sqrt((1f - k * k).coerceAtLeast(0f)) }
        e < w -> 0.30f * (1f - e / w).pow(0.85f)
        else -> -0.55f * sstep(w, w + 1.3f, e) - 0.45f * sstep(w + 1.2f, w + 4.5f, e)
    }
    const val EDGE = 0.13f

    // ---- colline de l'observatoire ----
    val HILL_X = wx(420f); val HILL_Z = wz(560f) + 0.15f
    const val HILL_R = 1.7f; const val HILL_H = 0.95f
    fun hill(x: Float, z: Float): Float {
        val dx = x - HILL_X; val dz = z - HILL_Z
        val d2 = (dx * dx + dz * dz) / (HILL_R * HILL_R)
        if (d2 >= 1f) return 0f
        val k = 1f - d2
        return HILL_H * k * k * (1.6f - 0.6f * k)
    }

    // ---- lagon : super-ellipse (bord de l'eau), margelle de sable autour ----
    val LAG_X = wx(592f); val LAG_Z = wz(752f)
    const val LAG_RX = 1.78f; const val LAG_RZ = 1.72f
    /** Distance radiale (approchée) au bord de l'eau du lagon : < 0 dans l'eau. */
    fun lagoonE(x: Float, z: Float): Float {
        val dx = (x - LAG_X) / LAG_RX; val dz = (z - LAG_Z) / LAG_RZ
        val a = atan2(dz, dx)
        val r = sqrt(dx * dx + dz * dz)
        val c = abs(cos(a)); val s = abs(sin(a))
        val se = (c.pow(2.6f) + s.pow(2.6f)).pow(-1f / 2.6f)   // rayon unitaire de la super-ellipse
        val wob = 1f + 0.05f * sin(a * 3f + 0.8f) + 0.03f * sin(a * 5f + 2f)
        val rad = se * wob
        return (r - rad) * (LAG_RX + LAG_RZ) * 0.5f
    }
    const val LAG_RIM = 0.46f
    /** Profil du lagon selon [e] (distance au bord de l'eau). */
    fun lagoonHeight(e: Float): Float = when {
        e > 0.62f -> GRASS
        e > 0.44f -> { val k = sstep(0.62f, 0.44f, e); GRASS + 0.004f + (LAG_RIM - GRASS) * k }
        e > 0.18f -> LAG_RIM + 0.01f * sin((e - 0.18f) / 0.26f * 3.14159f)
        e > 0f -> LAG_Y_EDGE + (LAG_RIM - LAG_Y_EDGE) * sstep(0f, 0.18f, e)
        else -> 0.05f + (LAG_Y_EDGE - 0.05f) * exp(e * 4.5f)
    }
    private const val LAG_Y_EDGE = 0.33f

    // ---- jardin zen : disque de sable ratissé ----
    val ZEN_X = wx(200f); val ZEN_Z = wz(712f)
    const val ZEN_R = 1.36f

    // ---- îlots ----
    val LH_X = wx(662f); val LH_Z = wz(1102f)
    class Islet(val x: Float, val z: Float, val r: Float, val h: Float)
    val ISLETS = arrayOf(
        Islet(LH_X, LH_Z, 1.05f, 0.42f),            // îlot du phare
        Islet(wx(745f), wz(112f), 1.0f, 0.30f),      // îlot du nord-est
        Islet(-2.0f, 8.10f, 1.50f, 0.30f),           // îlot du sud-ouest (premier plan) : entier à l'écran, debout comme couché
        Islet(wx(-60f), wz(80f), 1.2f, 0.25f)        // îlot du nord-ouest (bord du cadre)
    )
    fun isletHeight(x: Float, z: Float): Float {
        var h = -9f
        for (il in ISLETS) {
            val dx = x - il.x; val dz = z - il.z
            val d = sqrt(dx * dx + dz * dz) / il.r
            val y = if (d < 1f) il.h * (1f - d * d).pow(0.7f) else -0.55f * sstep(1f, 2.2f, d) - 0.45f * sstep(2.2f, 4.5f, d)
            h = max(h, y)
        }
        return h
    }

    /** Hauteur du sol de l'île seule (pelouse, bord, plage, fond marin, colline), sans le lagon. */
    fun baseHeight(x: Float, z: Float): Float {
        val dx = x - CX; val dz = z - CZ
        val a = atan2(dz, dx)
        val e = sqrt(dx * dx + dz * dz) - outline(a)
        var h = edgeHeight(e, sandWidth(a))
        if (e < -EDGE) h += hill(x, z)
        return h
    }

    /** Hauteur du sol partout (île, lagon, îlots) : sert à la profondeur de l'eau et à poser les objets. */
    fun height(x: Float, z: Float): Float {
        var h = baseHeight(x, z)
        val le = lagoonE(x, z)
        if (le < 0.62f) {
            h = lagoonHeight(le)
            if (le > 0.12f) h = max(h, GRASS + 0.006f + 0.024f * sstep(0.62f, 0.44f, le) + hill(x, z) * sstep(0.12f, 0.3f, le))
        }
        val dz = sqrt((x - ZEN_X) * (x - ZEN_X) + (z - ZEN_Z) * (z - ZEN_Z))
        if (dz < ZEN_R) h = max(h, GRASS + 0.012f)
        return max(h, isletHeight(x, z))
    }

    // ---- piste de l'aéroport ----
    val RW_AX = -0.50f; val RW_AZ = -5.15f            // bout nord-est (seuil d'atterrissage)
    val RW_DX = -0.672f; val RW_DZ = 0.740f           // axe vers le sud-ouest
    const val RW_LEN = 5.0f; const val RW_HW = 0.86f
    fun rwX(along: Float, side: Float) = RW_AX + RW_DX * along + RW_DZ * side
    fun rwZ(along: Float, side: Float) = RW_AZ + RW_DZ * along - RW_DX * side
    const val PLANE_REST = 1.75f

    // ---- circuit : boucle fermée (spline de Catmull-Rom), points en pixels de l'illustration ----
    private val CIRCUIT_PX = floatArrayOf(
        462f, 325f, 538f, 262f, 640f, 255f, 722f, 296f, 760f, 380f, 757f, 468f, 712f, 525f,
        632f, 528f, 578f, 472f, 532f, 423f, 470f, 405f
    )
    const val CIRCUIT_N = 512
    /** Échantillons réguliers (abscisse curviligne) de la boucle : x, z, puis tangente unitaire tx, tz. */
    val circuit = FloatArray(CIRCUIT_N * 4)
    var circuitLen = 0f; private set
    const val ROAD_HW = 0.41f
    const val ROAD_Y = GRASS + 0.035f

    // ---- vol de l'avion : décollage, tour de l'île, atterrissage (spline non fermée) ----
    const val PATH_N = 600
    val flight = FloatArray(PATH_N * 3)
    var flightLen = 0f; private set

    init {
        buildCircuit()
        buildFlight()
    }

    private fun catmull(p0: Float, p1: Float, p2: Float, p3: Float, t: Float): Float {
        val t2 = t * t; val t3 = t2 * t
        return 0.5f * (2f * p1 + (-p0 + p2) * t + (2f * p0 - 5f * p1 + 4f * p2 - p3) * t2 + (-p0 + 3f * p1 - 3f * p2 + p3) * t3)
    }

    private fun buildCircuit() {
        val n = CIRCUIT_PX.size / 2
        val cxs = FloatArray(n) { wx(CIRCUIT_PX[it * 2]) }; val czs = FloatArray(n) { wz(CIRCUIT_PX[it * 2 + 1]) }
        // resserre un peu la boucle autour de son centre (la route garde de l'herbe jusqu'au bord de l'île)
        val mx = cxs.average().toFloat(); val mz = czs.average().toFloat()
        for (i in 0 until n) { cxs[i] = mx + (cxs[i] - mx) * 0.94f; czs[i] = mz + (czs[i] - mz) * 0.94f }
        val fine = 2000
        val fx = FloatArray(fine + 1); val fz = FloatArray(fine + 1); val acc = FloatArray(fine + 1)
        for (k in 0..fine) {
            val u = k.toFloat() / fine * n
            val i = u.toInt() % n; val t = u - u.toInt()
            val i0 = (i - 1 + n) % n; val i2 = (i + 1) % n; val i3 = (i + 2) % n
            fx[k] = catmull(cxs[i0], cxs[i], cxs[i2], cxs[i3], t); fz[k] = catmull(czs[i0], czs[i], czs[i2], czs[i3], t)
            if (k > 0) acc[k] = acc[k - 1] + sqrt((fx[k] - fx[k - 1]).pow(2) + (fz[k] - fz[k - 1]).pow(2))
        }
        circuitLen = acc[fine]
        var k = 0
        for (s in 0 until CIRCUIT_N) {
            val target = s.toFloat() / CIRCUIT_N * circuitLen
            while (k < fine - 1 && acc[k + 1] < target) k++
            val f = ((target - acc[k]) / (acc[k + 1] - acc[k]).coerceAtLeast(1e-6f)).coerceIn(0f, 1f)
            circuit[s * 4] = fx[k] + (fx[k + 1] - fx[k]) * f; circuit[s * 4 + 1] = fz[k] + (fz[k + 1] - fz[k]) * f
        }
        for (s in 0 until CIRCUIT_N) {
            val a = ((s - 1 + CIRCUIT_N) % CIRCUIT_N) * 4; val b = ((s + 1) % CIRCUIT_N) * 4
            var tx = circuit[b] - circuit[a]; var tz = circuit[b + 1] - circuit[a + 1]
            val l = sqrt(tx * tx + tz * tz).coerceAtLeast(1e-6f); tx /= l; tz /= l
            circuit[s * 4 + 2] = tx; circuit[s * 4 + 3] = tz
        }
    }

    /** Point du circuit à l'abscisse [s] (mètres, bouclée) -> out[0..3] = x, z, tx, tz. */
    fun circuitAt(s: Float, out: FloatArray) {
        var u = s / circuitLen; u -= kotlin.math.floor(u)
        val f = u * CIRCUIT_N; val i = f.toInt() % CIRCUIT_N; val j = (i + 1) % CIRCUIT_N; val k = f - f.toInt()
        for (c in 0..3) out[c] = circuit[i * 4 + c] + (circuit[j * 4 + c] - circuit[i * 4 + c]) * k
        val l = sqrt(out[2] * out[2] + out[3] * out[3]).coerceAtLeast(1e-6f); out[2] /= l; out[3] /= l
    }

    private fun buildFlight() {
        val y0 = GRASS + 0.07f
        val pts = floatArrayOf(
            rwX(PLANE_REST, 0f), y0, rwZ(PLANE_REST, 0f),
            rwX(3.2f, 0f), y0, rwZ(3.2f, 0f),
            rwX(4.55f, 0f), y0 + 0.35f, rwZ(4.55f, 0f),
            -3.05f, 1.55f, 0.35f,
            -1.9f, 2.0f, 2.45f,
            0.6f, 2.3f, 3.0f,
            2.75f, 2.35f, 1.55f,
            2.95f, 2.25f, -1.6f,
            1.95f, 1.95f, -4.3f,
            rwX(-2.2f, 0f), 1.15f, rwZ(-2.2f, 0f),
            rwX(-0.9f, 0f), y0 + 0.35f, rwZ(-0.9f, 0f),
            rwX(0.35f, 0f), y0, rwZ(0.35f, 0f),
            rwX(PLANE_REST, 0f), y0, rwZ(PLANE_REST, 0f)
        )
        val n = pts.size / 3
        val fine = 3000
        val fx = FloatArray(fine + 1); val fy = FloatArray(fine + 1); val fz = FloatArray(fine + 1); val acc = FloatArray(fine + 1)
        for (k in 0..fine) {
            val u = k.toFloat() / fine * (n - 1)
            val i = u.toInt().coerceAtMost(n - 2); val t = u - i
            val i0 = max(0, i - 1); val i2 = i + 1; val i3 = min(n - 1, i + 2)
            fx[k] = catmull(pts[i0 * 3], pts[i * 3], pts[i2 * 3], pts[i3 * 3], t)
            fy[k] = catmull(pts[i0 * 3 + 1], pts[i * 3 + 1], pts[i2 * 3 + 1], pts[i3 * 3 + 1], t)
            fz[k] = catmull(pts[i0 * 3 + 2], pts[i * 3 + 2], pts[i2 * 3 + 2], pts[i3 * 3 + 2], t)
            if (k > 0) acc[k] = acc[k - 1] + sqrt((fx[k] - fx[k - 1]).pow(2) + (fy[k] - fy[k - 1]).pow(2) + (fz[k] - fz[k - 1]).pow(2))
        }
        flightLen = acc[fine]
        var k = 0
        for (s in 0 until PATH_N) {
            val target = s.toFloat() / (PATH_N - 1) * flightLen
            while (k < fine - 1 && acc[k + 1] < target) k++
            val f = ((target - acc[k]) / (acc[k + 1] - acc[k]).coerceAtLeast(1e-6f)).coerceIn(0f, 1f)
            flight[s * 3] = fx[k] + (fx[k + 1] - fx[k]) * f; flight[s * 3 + 1] = fy[k] + (fy[k + 1] - fy[k]) * f; flight[s * 3 + 2] = fz[k] + (fz[k + 1] - fz[k]) * f
        }
    }

    /** Point du vol à la fraction [u] (0..1) -> out[0..2]. */
    fun flightAt(u: Float, out: FloatArray, o: Int = 0) {
        val f = u.coerceIn(0f, 1f) * (PATH_N - 1); val i = min(PATH_N - 2, f.toInt()); val k = f - i
        for (c in 0..2) out[o + c] = flight[i * 3 + c] + (flight[(i + 1) * 3 + c] - flight[i * 3 + c]) * k
    }

    // ---- les lieux : point d'ancrage de l'étiquette, point de la légende (paysage), zone de toucher au sol ----
    class Place(val tip: FloatArray, val dot: FloatArray, val pick: FloatArray /* x, y, z, rayon */, val bounce: FloatArray /* centre du rebond */)
    val JELLY_X = ISLETS[2].x; val JELLY_Z = ISLETS[2].z
    /** Lieux qui règlent le cadrage de la caméra (l'îlot des gelées, au premier plan, ne fait pas reculer la vue). */
    const val FRAMED = 7
    val PLACES = arrayOf(
        Place(floatArrayOf(-2.05f, 1.25f, -4.25f), floatArrayOf(-2.35f, 0.55f, -3.55f), floatArrayOf(-2.1f, GRASS, -3.7f, 1.45f), floatArrayOf(-2.2f, GRASS, -4.0f)),
        Place(floatArrayOf(2.15f, 0.55f, -4.85f), floatArrayOf(3.55f, ROAD_Y, -2.65f), floatArrayOf(2.15f, GRASS, -2.75f, 1.7f), floatArrayOf(2.15f, GRASS, -2.75f)),
        Place(floatArrayOf(HILL_X, 2.55f, HILL_Z - 0.25f), floatArrayOf(HILL_X, 2.55f, HILL_Z - 0.25f), floatArrayOf(HILL_X, 1.0f, HILL_Z, 1.35f), floatArrayOf(HILL_X, GRASS + HILL_H, HILL_Z)),
        Place(floatArrayOf(ZEN_X, 1.15f, ZEN_Z - 1.55f), floatArrayOf(ZEN_X - 0.55f, GRASS, ZEN_Z), floatArrayOf(ZEN_X, GRASS, ZEN_Z, 1.65f), floatArrayOf(ZEN_X, GRASS, ZEN_Z)),
        Place(floatArrayOf(LAG_X, 0.75f, LAG_Z - 1.95f), floatArrayOf(LAG_X + 0.7f, LAGOON_Y, LAG_Z), floatArrayOf(LAG_X, LAGOON_Y, LAG_Z, 1.95f), floatArrayOf(LAG_X, LAGOON_Y, LAG_Z)),
        Place(floatArrayOf(-0.85f, 0.85f, 4.75f), floatArrayOf(-1.9f, 0.45f, 5.85f), floatArrayOf(-1.3f, 0.2f, 5.75f, 1.45f), floatArrayOf(-1.2f, 0.2f, 5.6f)),
        Place(floatArrayOf(LH_X - 0.1f, 3.3f, LH_Z - 0.1f), floatArrayOf(LH_X, 1.6f, LH_Z), floatArrayOf(LH_X, 1.2f, LH_Z, 1.3f), floatArrayOf(LH_X, 0.3f, LH_Z)),
        // îlot des gelées (sud-ouest) : ses trois bosses tremblent d'elles-mêmes au toucher
        Place(floatArrayOf(JELLY_X, 1.80f, JELLY_Z - 0.42f), floatArrayOf(JELLY_X - 1.0f, 0.25f, JELLY_Z + 0.45f), floatArrayOf(JELLY_X, GRASS, JELLY_Z, 1.4f), floatArrayOf(JELLY_X, 0.3f, JELLY_Z))
    )

    /** Boîtes à faire tenir à l'écran (x0, x1, z0, z1) : portrait (étiquettes sur l'île), paysage (légende). */
    val FIT_PORTRAIT = floatArrayOf(-3.6f, 3.4f, -5.55f, 9.2f)
    val FIT_LANDSCAPE = floatArrayOf(-3.9f, 3.9f, -4.7f, 9.0f)
}

/**
 * État partagé entre l'interface (Compose) et le fil GL : tout est lu à chaque image, écrit rarement.
 * Les temps sont en millisecondes de [android.os.SystemClock.uptimeMillis].
 */
internal class IslandSync {
    val t0 = android.os.SystemClock.uptimeMillis()
    /** Première image de l'île dessinée (0 tant que la scène se prépare) : départ de l'entrée de caméra. */
    @Volatile var readyAt = 0L
    /** Entrée écourtée par un toucher. */
    @Volatile var skipAt = 0L
    /** Zone écran (pixels de la vue) où cadrer l'île : gauche, haut, droite, bas ; et le mode paysage. */
    @Volatile var region = floatArrayOf(0f, 0f, 1f, 1f)
    @Volatile var landscape = false
    /** Voyage d'île en île : 0 = l'île aux jeux, 1 = l'île d'à côté (EastWorld), 2 = l'île aux merveilles (WonderWorld), 3 = l'île aux aventures (AmberWorld). */
    @Volatile var trip = 0f
    /** Emplacements de l'île d'à côté à montrer (bits de EastWorld.Slot) ; 0 : elle n'existe pas. [eastReady] : elle est dessinée. */
    @Volatile var eastMask = 0
    @Volatile var eastReady = false
    @Volatile var eastTap = -1; @Volatile var eastTapAt = 0L
    /** La même chose pour l'île aux merveilles, et l'instant de la dernière tape sur son décor (WonderWorld.TAPS). */
    @Volatile var wonderMask = 0
    @Volatile var wonderReady = false
    @Volatile var wonderTap = -1; @Volatile var wonderTapAt = 0L
    val wonderAt = LongArray(WonderWorld.TAPS.size)
    /** Et pour l'île aux aventures (AmberWorld). */
    @Volatile var amberMask = 0
    @Volatile var amberReady = false
    @Volatile var amberTap = -1; @Volatile var amberTapAt = 0L
    val amberAt = LongArray(AmberWorld.TAPS.size)
    /** Jeux présents sur l'île [n] (1 à 3), et si elle est prête à être montrée. */
    fun mask(n: Int) = when (n) { 1 -> eastMask; 2 -> wonderMask; else -> amberMask }
    fun ready(n: Int) = when (n) { 0 -> true; 1 -> eastReady; 2 -> wonderReady; else -> amberReady }
    fun setReady(n: Int, on: Boolean) { when (n) { 1 -> eastReady = on; 2 -> wonderReady = on; else -> amberReady = on } }
    /** L'île [n] n'a pas pu être construite : on fait comme si elle n'existait pas. */
    fun drop(n: Int) { when (n) { 1 -> eastMask = 0; 2 -> wonderMask = 0; else -> amberMask = 0 } }
    /** Vrai si une autre île que la première existe. */
    val archipelago get() = eastMask or wonderMask or amberMask != 0
    /** Lieu touché et quand (rebond + étincelles). */
    @Volatile var tapPlace = -1
    @Volatile var tapAt = 0L
    @Volatile var failed = false

    /** Point de vue (degrés) : tour autour de l'île, hauteur du regard. */
    @Volatile var yaw = 0f
    @Volatile var pitch = IslandCam.PITCH
    /** Téléphone penché (-1..1, voir fx.Tilt) : la caméra tourne de quelques degrés autour de l'île, les étiquettes restent en place. */
    @Volatile var tiltX = 0f
    @Volatile var tiltY = 0f
    /** Lumière de l'heure qu'il est (réglée par l'interface, une fois par seconde). */
    val day = IslandDay().also { it.set(IslandDay.now()) }
    /** Hauteur d'une étiquette au-dessus de sa pointe, et bande du bas laissée à la flèche vers l'île voisine (fractions de la hauteur de la vue). */
    @Volatile var labelPad = 0f
    @Volatile var reserve = 0f

    /** Décor touché : instant de la dernière tape de chaque élément de [IslandFun.TAPS] (0 = jamais). */
    val decorAt = LongArray(IslandFun.TAPS.size)
    /** Dauphin : instant du saut, point de la mer, direction (unitaire). */
    @Volatile var dolphinAt = 0L
    @Volatile var dolphinX = 0f; @Volatile var dolphinZ = 0f; @Volatile var dolphinDx = 1f; @Volatile var dolphinDz = 0f

    fun intro(now: Long): Float {
        val r = readyAt
        if (r == 0L) return 0f
        var t = (now - r) / INTRO_MS
        val s = skipAt
        if (s != 0L) t = max(t, max((s - r) / INTRO_MS, 0f) + (now - s) / 160f)
        return t.coerceIn(0f, 1f)
    }
    companion object { const val INTRO_MS = 1050f }
}

/**
 * Caméra de l'île : plongée à 3/4, tournée autour du centre de l'île selon le point de vue ;
 * distance et décentrage optique calculés pour que l'île tienne dans la zone demandée ; respiration lente et entrée
 * par-dessus. Sans allocation par image.
 *
 * Cadrage : au point de vue d'origine, la boîte utile de l'illustration (inchangé) ; dès qu'on tourne, le plus gros
 * possible tant que les lieux de jeu (zones de toucher et étiquettes) restent à l'écran, au-dessus de la bande du bas,
 * et l'île (son contour) centrée dans la place libre — les deux cadrages se fondent sur les premiers degrés. Distance
 * et décentrage suivent leur cible en douceur (~0,25 s) : pas de saut de zoom en tournant.
 */
internal class IslandCam {
    val vp = FloatArray(16)
    val inv = FloatArray(16)
    /** La même vue, téléphone droit : c'est là que se posent les étiquettes, qui ne bougent donc pas quand on le penche. */
    private val still = FloatArray(16)
    /** Axes droite et haut de la caméra (lutins face caméra). */
    val right = FloatArray(3); val up = FloatArray(3)
    private val view = FloatArray(16); private val proj = FloatArray(16); private val tmp = FloatArray(16); private val shift = FloatArray(16)
    var ex = 0f; var ey = 0f; var ez = 0f; private set
    /** Une île à cadrer : point visé, boîtes utiles, lieux ([framed] premiers comptent), contour, étiquette du milieu en paysage. */
    private class Site(val x: Float, val z: Float, val portrait: FloatArray, val wide: FloatArray, val places: Array<IslandWorld.Place>, val framed: Int, val outline: () -> FloatArray, val middle: Int) {
        val key = FloatArray(11) { Float.NaN }; val goal = FloatArray(3)
    }
    private val sites = arrayOf(
        Site(TX, TZ, IslandWorld.FIT_PORTRAIT, IslandWorld.FIT_LANDSCAPE, IslandWorld.PLACES, IslandWorld.FRAMED, { OUTLINE }, 2),
        Site(EastWorld.X, EastWorld.Z + 0.9f, EastWorld.FIT_PORTRAIT, EastWorld.FIT_LANDSCAPE, EastWorld.PLACES, EastWorld.PLACES.size, { EastWorld.OUTLINE }, -1),
        Site(WonderWorld.X, WonderWorld.Z + 0.9f, WonderWorld.FIT_PORTRAIT, WonderWorld.FIT_LANDSCAPE, WonderWorld.PLACES, WonderWorld.PLACES.size, { WonderWorld.OUTLINE }, -1),
        Site(AmberWorld.X, AmberWorld.Z + 0.9f, AmberWorld.FIT_PORTRAIT, AmberWorld.FIT_LANDSCAPE, AmberWorld.PLACES, AmberWorld.PLACES.size, { AmberWorld.OUTLINE }, -1)
    )
    private var site = sites[0]
    private val key = FloatArray(11)
    /** Point visé en ce moment. */
    private var aimX = TX; private var aimZ = TZ
    private var dist = 30f; private var sx = 0f; private var sy = 0f
    /** Cible du cadrage (lissée vers dist, sx, sy) ; [snap] : saut direct (première image, taille de vue changée). */
    private var tDist = 30f; private var tSx = 0f; private var tSy = 0f
    private var snap = true; private var lastT = -1f
    private var near = 0f
    private val v4 = FloatArray(4); private val o4 = FloatArray(4)
    /** Profondeur (w de clip) du dernier point projeté par [project] : trier les étiquettes de l'arrière vers l'avant. */
    var lastW = 0f; private set

    companion object {
        const val PITCH = 57f
        const val PITCH_MIN = 31f
        const val PITCH_MAX = 70f
        const val FOV = 25f
        /** Course de la caméra quand on penche le téléphone (degrés). */
        const val LEAN_YAW = 4.5f
        const val LEAN_PITCH = 3f
        val TX = -0.1f; val TY = 0.4f; val TZ = 1.4f
        /** Lissage du cadrage (secondes). */
        const val FIT_TAU = 0.25f
        /** Contour de l'île (milieu de la plage), 32 points x, y, z : la masse de l'île à centrer à l'écran. */
        private const val ON = 32
        val OUTLINE: FloatArray by lazy {
            val o = FloatArray(ON * 3)
            for (i in 0 until ON) {
                val a = -3.1415927f + i * (6.2831855f / ON)
                val r = IslandWorld.outline(a) + 0.5f * IslandWorld.sandWidth(a)
                o[i * 3] = IslandWorld.CX + cos(a) * r; o[i * 3 + 1] = 0.3f; o[i * 3 + 2] = IslandWorld.CZ + sin(a) * r
            }
            o
        }
    }

    private fun setup(w: Float, h: Float, d: Float, pitchDeg: Float, yawDeg: Float, out: FloatArray) {
        val p = Math.toRadians(pitchDeg.toDouble()).toFloat(); val yw = Math.toRadians(yawDeg.toDouble()).toFloat()
        ex = aimX + d * cos(p) * sin(yw); ey = TY + d * sin(p); ez = aimZ + d * cos(p) * cos(yw)
        Matrix.setLookAtM(view, 0, ex, ey, ez, aimX, TY, aimZ, 0f, 1f, 0f)
        Matrix.perspectiveM(proj, 0, FOV, w / max(1f, h), max(1f, d - 30f), d + 90f)
        Matrix.multiplyMM(out, 0, proj, 0, view, 0)
    }

    private fun ndc(m: FloatArray, x: Float, y: Float, z: Float, out: FloatArray) {
        v4[0] = x; v4[1] = y; v4[2] = z; v4[3] = 1f
        Matrix.multiplyMV(o4, 0, m, 0, v4, 0)
        out[0] = o4[0] / o4[3]; out[1] = o4[1] / o4[3]
    }

    private val pts = FloatArray(2)
    /** Étendue écran (NDC) de la boîte utile [box] vue à la distance [d]. */
    private fun extent(w: Float, h: Float, d: Float, pitch: Float, yaw: Float, box: FloatArray, res: FloatArray) {
        setup(w, h, d, pitch, yaw, tmp)
        var x0 = 9f; var x1 = -9f; var y0 = 9f; var y1 = -9f
        for (c in 0 until 6) {
            val x = if (c % 2 == 0) box[0] else box[1]
            val z = if (c < 2) box[2] else if (c < 4) (box[2] + box[3]) * 0.5f else box[3]
            for (yy in 0..1) {
                ndc(tmp, x, if (yy == 0) 0f else IslandWorld.GRASS, z, pts)
                x0 = min(x0, pts[0]); x1 = max(x1, pts[0]); y0 = min(y0, pts[1]); y1 = max(y1, pts[1])
            }
        }
        res[0] = x0; res[1] = x1; res[2] = y0; res[3] = y1
    }

    /** Étendue écran (NDC) des lieux de jeu : zones de toucher (resserrées) et pointes des étiquettes ([pad] au-dessus). */
    private fun extentPlaces(w: Float, h: Float, d: Float, pitch: Float, yaw: Float, landscape: Boolean, pad: Float, res: FloatArray) {
        setup(w, h, d, pitch, yaw, tmp)
        var x0 = 9f; var x1 = -9f; var y0 = 9f; var y1 = -9f
        val places = site.places
        for (i in 0 until site.framed) {
            val pk = places[i].pick
            // en largeur, le cœur de la zone de toucher suffit (l'île remplit l'écran même vue de côté) ; en hauteur,
            // la zone plus large (la flèche et le titre ne doivent pas la masquer)
            for (c in 0 until 8) {
                val r = pk[3] * (if (c < 4) 0.12f else 0.6f)
                val q = c % 4
                val x = pk[0] + if (q == 0) r else if (q == 1) -r else 0f
                val z = pk[2] + if (q == 2) r else if (q == 3) -r else 0f
                ndc(tmp, x, pk[1], z, pts)
                if (c < 4) { x0 = min(x0, pts[0]); x1 = max(x1, pts[0]) } else { y0 = min(y0, pts[1]); y1 = max(y1, pts[1]) }
            }
            // étiquettes posées sur l'île (en paysage, seul l'observatoire garde la sienne : les autres vont en légende)
            if (!landscape || i == site.middle) {
                val tp = places[i].tip
                ndc(tmp, tp[0], tp[1], tp[2], pts)
                x0 = min(x0, pts[0]); x1 = max(x1, pts[0]); y0 = min(y0, pts[1]); y1 = max(y1, pts[1] + pad)
            } else {
                val dt = places[i].dot
                ndc(tmp, dt[0], dt[1], dt[2], pts)
                x0 = min(x0, pts[0]); x1 = max(x1, pts[0]); y0 = min(y0, pts[1]); y1 = max(y1, pts[1])
            }
        }
        res[0] = x0; res[1] = x1; res[2] = y0; res[3] = y1
    }

    private val ext = FloatArray(4)
    private val oext = FloatArray(4)

    /** Étendue écran (NDC) du contour de l'île, avec la matrice laissée par le dernier [setup] dans tmp. */
    private fun extentOutline(res: FloatArray) {
        var x0 = 9f; var x1 = -9f; var y0 = 9f; var y1 = -9f
        val o = site.outline()
        for (i in 0 until o.size / 3) {
            ndc(tmp, o[i * 3], o[i * 3 + 1], o[i * 3 + 2], pts)
            x0 = min(x0, pts[0]); x1 = max(x1, pts[0]); y0 = min(y0, pts[1]); y1 = max(y1, pts[1])
        }
        res[0] = x0; res[1] = x1; res[2] = y0; res[3] = y1
    }
    private val solA = FloatArray(3); private val solB = FloatArray(3)

    /** Distance et décentrage pour que l'étendue tienne dans [rx0, rx1] × [ry0, ry1] (NDC) -> out = d, sx, sy. */
    private fun solve(w: Float, h: Float, pitch: Float, yaw: Float, places: Boolean, landscape: Boolean, pad: Float,
                      rx0: Float, rx1: Float, ry0: Float, ry1: Float, out: FloatArray) {
        val box = if (landscape) site.wide else site.portrait
        var lo = 4f; var hi = 400f
        repeat(36) {
            val mid = (lo + hi) * 0.5f
            if (places) extentPlaces(w, h, mid, pitch, yaw, landscape, pad, ext) else extent(w, h, mid, pitch, yaw, box, ext)
            if (ext[1] - ext[0] <= rx1 - rx0 && ext[3] - ext[2] <= ry1 - ry0) hi = mid else lo = mid
        }
        if (places) extentPlaces(w, h, hi, pitch, yaw, landscape, pad, ext) else extent(w, h, hi, pitch, yaw, box, ext)
        out[0] = hi
        out[1] = (rx0 + rx1) * 0.5f - (ext[0] + ext[1]) * 0.5f
        out[2] = (ry0 + ry1) * 0.5f - (ext[2] + ext[3]) * 0.5f
        if (places) {
            // l'île elle-même (son contour) au milieu de la place libre, tant que lieux et étiquettes restent dedans
            extentOutline(oext)
            val cx = (rx0 + rx1) * 0.5f - (oext[0] + oext[1]) * 0.5f
            val cy = (ry0 + ry1) * 0.5f - (oext[2] + oext[3]) * 0.5f
            out[1] = cx.coerceIn(min(rx0 - ext[0], rx1 - ext[1]), max(rx0 - ext[0], rx1 - ext[1]))
            out[2] = cy.coerceIn(min(ry0 - ext[2], ry1 - ext[3]), max(ry0 - ext[2], ry1 - ext[3]))
        }
    }

    /** Cadrage voulu pour l'île [s] -> s.goal = distance, décentrages ; recalculé seulement si quelque chose a changé. */
    private fun fit(s: Site, w: Float, h: Float, region: FloatArray, landscape: Boolean, yaw: Float, pitch: Float, pad: Float, reserve: Float) {
        key[0] = w; key[1] = h; key[2] = if (landscape) 1f else 0f; System.arraycopy(region, 0, key, 3, 4); key[7] = yaw; key[8] = pitch; key[9] = pad; key[10] = reserve
        if (key.contentEquals(s.key)) return
        for (i in 0 until 7) if (key[i] != s.key[i]) { snap = true; break }
        System.arraycopy(key, 0, s.key, 0, key.size)
        site = s; aimX = s.x; aimZ = s.z
        val rx0 = region[0] / w * 2f - 1f; val rx1 = region[2] / w * 2f - 1f
        val ry0 = 1f - region[3] / h * 2f; val ry1 = 1f - region[1] / h * 2f
        // poids du cadrage « lieux de jeu » : 0 au point de vue d'origine, 1 dès qu'on a un peu tourné
        var yw = yaw % 360f; if (yw > 180f) yw -= 360f; if (yw < -180f) yw += 360f
        val k = max(abs(yw) / 40f, abs(pitch - PITCH) / 14f).coerceIn(0f, 1f)
        val wgt = k * k * (3f - 2f * k)
        if (wgt < 1f) solve(w, h, pitch, yaw, false, landscape, 0f, rx0, rx1, ry0, ry1, solA)
        if (wgt > 0f) solve(w, h, pitch, yaw, true, landscape, pad * 2f, rx0, rx1, ry0 + reserve * 2f, ry1, solB)
        for (i in 0..2) s.goal[i] = if (wgt <= 0f) solA[i] else if (wgt >= 1f) solB[i] else solA[i] + (solB[i] - solA[i]) * wgt
    }

    /** Projette le contour de l'île : renvoie le haut (pixels) de sa partie visible, pour le voile de ciel. */
    fun islandTop(w: Float, h: Float): Float {
        var top = h
        val o = sites[(near + 0.5f).toInt().coerceIn(0, sites.size - 1)].outline()
        for (i in 0 until o.size / 3) {
            v4[0] = o[i * 3]; v4[1] = o[i * 3 + 1]; v4[2] = o[i * 3 + 2]; v4[3] = 1f
            Matrix.multiplyMV(o4, 0, vp, 0, v4, 0)
            if (o4[3] <= 1e-4f) continue
            val x = o4[0] / o4[3]
            if (x < -1.05f || x > 1.05f) continue
            top = min(top, (0.5f - o4[1] / o4[3] * 0.5f) * h)
        }
        return top
    }

    /**
     * Caméra à l'instant [t] (secondes depuis l'ouverture) avec l'entrée à [intro] (0..1), au point de vue ([yaw],
     * [pitch]) : remplit [vp] et [inv]. [pad] : hauteur d'étiquette, [reserve] : bande du bas (fractions de [h]).
     */
    fun update(w: Float, h: Float, region: FloatArray, landscape: Boolean, t: Float, intro: Float,
               yaw: Float = 0f, pitch: Float = PITCH, pad: Float = 0f, reserve: Float = 0f, tiltX: Float = 0f, tiltY: Float = 0f, trip: Float = 0f) {
        near = trip
        // d'une île à la suivante : [k0], puis [k0] + 1, et où l'on en est entre les deux
        val k0 = trip.toInt().coerceIn(0, sites.size - 2); val go = trip - k0
        val a0 = sites[k0]; val a1 = sites[k0 + 1]
        if (go < 1f) fit(a0, w, h, region, landscape, yaw, pitch, pad, reserve)
        if (go > 0f) fit(a1, w, h, region, landscape, yaw, pitch, pad, reserve)
        val g0 = if (go < 1f) a0.goal else a1.goal; val g1 = if (go > 0f) a1.goal else a0.goal
        tDist = g0[0] + (g1[0] - g0[0]) * go; tSx = g0[1] + (g1[1] - g0[1]) * go; tSy = g0[2] + (g1[2] - g0[2]) * go
        aimX = a0.x + (a1.x - a0.x) * go; aimZ = a0.z + (a1.z - a0.z) * go
        // en chemin, on prend un peu de hauteur et le regard se couche le long du pont
        val fly = sin(3.1415927f * go.coerceIn(0f, 1f))
        // cadrage lissé : la distance et le décentrage glissent vers leur cible (aucun à-coup de zoom en tournant)
        val dt = t - lastT
        if (snap || lastT < 0f || dt < 0f || dt > 0.5f) { dist = tDist; sx = tSx; sy = tSy; snap = false }
        else {
            val a = 1f - kotlin.math.exp(-dt / FIT_TAU)
            dist += (tDist - dist) * a; sx += (tSx - sx) * a; sy += (tSy - sy) * a
        }
        lastT = t
        val e = 1f - (1f - intro).pow(3)
        val k = 1f - e
        val d = dist * (1f + 0.55f * k) * (1f + 0.12f * fly)
        val pitchNow = pitch - 9f * fly * ((pitch - PITCH_MIN) / (PITCH - PITCH_MIN)).coerceIn(0f, 1f) + 14f * k + 0.35f * sin(t * 0.48f)
        val yawNow = yaw - 16f * k + 0.55f * sin(t * 0.37f + 1.1f)
        Matrix.setIdentityM(shift, 0)
        shift[12] = sx * e; shift[13] = sy * e
        val leans = tiltX != 0f || tiltY != 0f
        setup(w, h, d, pitchNow, yawNow, tmp)
        Matrix.multiplyMM(still, 0, shift, 0, tmp, 0)
        if (leans) setup(w, h, d, pitchNow - LEAN_PITCH * tiltY, yawNow + LEAN_YAW * tiltX, tmp)
        right[0] = view[0]; right[1] = view[4]; right[2] = view[8]
        up[0] = view[1]; up[1] = view[5]; up[2] = view[9]
        Matrix.multiplyMM(vp, 0, shift, 0, tmp, 0)
        Matrix.invertM(inv, 0, vp, 0)
    }

    /** Vrai si une boule posée au niveau de la mer peut se voir à l'écran (inutile de dessiner une île hors champ). */
    fun sees(x: Float, z: Float, r: Float): Boolean {
        for (k in 0 until 4) {
            val s = if (k % 2 == 0) 1f else -1f; val row = k / 2
            val a = vp[3] + s * vp[row]; val b = vp[7] + s * vp[4 + row]; val c = vp[11] + s * vp[8 + row]; val d = vp[15] + s * vp[12 + row]
            if (a * x + c * z + d < -r * sqrt(a * a + b * b + c * c)) return false
        }
        return true
    }

    /** Projette (x, y, z) en pixels de la vue -> out[o], out[o+1] ; faux si derrière la caméra. [upright] : téléphone droit. */
    fun project(x: Float, y: Float, z: Float, w: Float, h: Float, out: FloatArray, o: Int = 0, upright: Boolean = false): Boolean {
        v4[0] = x; v4[1] = y; v4[2] = z; v4[3] = 1f
        Matrix.multiplyMV(o4, 0, if (upright) still else vp, 0, v4, 0)
        lastW = o4[3]
        if (o4[3] <= 1e-4f) return false
        out[o] = (o4[0] / o4[3] * 0.5f + 0.5f) * w
        out[o + 1] = (0.5f - o4[1] / o4[3] * 0.5f) * h
        return true
    }

    /** Point touché (pixels) -> point du plan horizontal y = [py] (out x, z). */
    fun rayToPlane(sxp: Float, syp: Float, w: Float, h: Float, py: Float, out: FloatArray): Boolean {
        val nx = sxp / w * 2f - 1f; val ny = 1f - syp / h * 2f
        v4[0] = nx; v4[1] = ny; v4[2] = -1f; v4[3] = 1f
        Matrix.multiplyMV(o4, 0, inv, 0, v4, 0)
        val ax = o4[0] / o4[3]; val ay = o4[1] / o4[3]; val az = o4[2] / o4[3]
        v4[2] = 1f
        Matrix.multiplyMV(o4, 0, inv, 0, v4, 0)
        val bx = o4[0] / o4[3]; val by = o4[1] / o4[3]; val bz = o4[2] / o4[3]
        val dy = by - ay
        if (abs(dy) < 1e-6f) return false
        val k = (py - ay) / dy
        if (k < 0f) return false
        out[0] = ax + (bx - ax) * k; out[1] = az + (bz - az) * k
        return true
    }
}
