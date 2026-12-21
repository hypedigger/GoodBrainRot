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
        Islet(wx(60f), wz(1170f), 1.55f, 0.30f),     // îlot du sud-ouest (premier plan)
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

    // ---- les sept lieux : point d'ancrage de l'étiquette, point de la légende (paysage), zone de toucher au sol ----
    class Place(val tip: FloatArray, val dot: FloatArray, val pick: FloatArray /* x, y, z, rayon */, val bounce: FloatArray /* centre du rebond */)
    val PLACES = arrayOf(
        Place(floatArrayOf(-2.05f, 1.25f, -4.25f), floatArrayOf(-2.35f, 0.55f, -3.55f), floatArrayOf(-2.1f, GRASS, -3.7f, 1.45f), floatArrayOf(-2.2f, GRASS, -4.0f)),
        Place(floatArrayOf(2.15f, 0.55f, -4.85f), floatArrayOf(3.55f, ROAD_Y, -2.65f), floatArrayOf(2.15f, GRASS, -2.75f, 1.7f), floatArrayOf(2.15f, GRASS, -2.75f)),
        Place(floatArrayOf(HILL_X, 2.55f, HILL_Z - 0.25f), floatArrayOf(HILL_X, 2.55f, HILL_Z - 0.25f), floatArrayOf(HILL_X, 1.0f, HILL_Z, 1.35f), floatArrayOf(HILL_X, GRASS + HILL_H, HILL_Z)),
        Place(floatArrayOf(ZEN_X, 1.15f, ZEN_Z - 1.55f), floatArrayOf(ZEN_X - 0.55f, GRASS, ZEN_Z), floatArrayOf(ZEN_X, GRASS, ZEN_Z, 1.65f), floatArrayOf(ZEN_X, GRASS, ZEN_Z)),
        Place(floatArrayOf(LAG_X, 0.75f, LAG_Z - 1.95f), floatArrayOf(LAG_X + 0.7f, LAGOON_Y, LAG_Z), floatArrayOf(LAG_X, LAGOON_Y, LAG_Z, 1.95f), floatArrayOf(LAG_X, LAGOON_Y, LAG_Z)),
        Place(floatArrayOf(-0.85f, 0.85f, 4.75f), floatArrayOf(-2.05f, 0.25f, 6.45f), floatArrayOf(-1.3f, 0.2f, 5.75f, 1.45f), floatArrayOf(-1.2f, 0.2f, 5.6f)),
        Place(floatArrayOf(LH_X - 0.1f, 3.3f, LH_Z - 0.1f), floatArrayOf(LH_X, 1.6f, LH_Z), floatArrayOf(LH_X, 1.2f, LH_Z, 1.3f), floatArrayOf(LH_X, 0.3f, LH_Z))
    )

    /** Boîtes à faire tenir à l'écran (x0, x1, z0, z1) : portrait (étiquettes sur l'île), paysage (légende). */
    val FIT_PORTRAIT = floatArrayOf(-3.6f, 3.4f, -5.55f, 8.55f)
    val FIT_LANDSCAPE = floatArrayOf(-3.9f, 3.9f, -4.7f, 7.3f)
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
    /** Lieu touché et quand (rebond + étincelles). */
    @Volatile var tapPlace = -1
    @Volatile var tapAt = 0L
    @Volatile var failed = false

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
 * Caméra de l'île : orientation fixe (plongée à 3/4 depuis le sud), distance et décentrage optique calculés pour que
 * la boîte utile tienne dans la zone demandée ; respiration lente et entrée par-dessus. Sans allocation par image.
 */
internal class IslandCam {
    val vp = FloatArray(16)
    val inv = FloatArray(16)
    /** Axes droite et haut de la caméra (lutins face caméra). */
    val right = FloatArray(3); val up = FloatArray(3)
    private val view = FloatArray(16); private val proj = FloatArray(16); private val tmp = FloatArray(16); private val shift = FloatArray(16)
    var ex = 0f; var ey = 0f; var ez = 0f; private set
    private var fitW = -1f; private var fitH = -1f; private var fitL = false
    private val fitR = FloatArray(4)
    private var dist = 30f; private var sx = 0f; private var sy = 0f
    private val v4 = FloatArray(4); private val o4 = FloatArray(4)

    companion object {
        const val PITCH = 57f
        const val FOV = 25f
        val TX = -0.1f; val TY = 0.4f; val TZ = 1.4f
    }

    private fun setup(w: Float, h: Float, d: Float, pitchDeg: Float, yawDeg: Float, out: FloatArray) {
        val p = Math.toRadians(pitchDeg.toDouble()).toFloat(); val yw = Math.toRadians(yawDeg.toDouble()).toFloat()
        ex = TX + d * cos(p) * sin(yw); ey = TY + d * sin(p); ez = TZ + d * cos(p) * cos(yw)
        Matrix.setLookAtM(view, 0, ex, ey, ez, TX, TY, TZ, 0f, 1f, 0f)
        Matrix.perspectiveM(proj, 0, FOV, w / max(1f, h), max(1f, d - 30f), d + 70f)
        Matrix.multiplyMM(out, 0, proj, 0, view, 0)
    }

    private fun ndc(m: FloatArray, x: Float, y: Float, z: Float, out: FloatArray) {
        v4[0] = x; v4[1] = y; v4[2] = z; v4[3] = 1f
        Matrix.multiplyMV(o4, 0, m, 0, v4, 0)
        out[0] = o4[0] / o4[3]; out[1] = o4[1] / o4[3]
    }

    private val pts = FloatArray(2)
    private fun extent(w: Float, h: Float, d: Float, box: FloatArray, res: FloatArray) {
        setup(w, h, d, PITCH, 0f, tmp)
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

    private val ext = FloatArray(4)
    private fun fit(w: Float, h: Float, region: FloatArray, landscape: Boolean) {
        if (w == fitW && h == fitH && landscape == fitL && region.contentEquals(fitR)) return
        fitW = w; fitH = h; fitL = landscape; System.arraycopy(region, 0, fitR, 0, 4)
        val box = if (landscape) IslandWorld.FIT_LANDSCAPE else IslandWorld.FIT_PORTRAIT
        val rx0 = region[0] / w * 2f - 1f; val rx1 = region[2] / w * 2f - 1f
        val ry0 = 1f - region[3] / h * 2f; val ry1 = 1f - region[1] / h * 2f
        var lo = 4f; var hi = 400f
        repeat(40) {
            val mid = (lo + hi) * 0.5f
            extent(w, h, mid, box, ext)
            if (ext[1] - ext[0] <= rx1 - rx0 && ext[3] - ext[2] <= ry1 - ry0) hi = mid else lo = mid
        }
        dist = hi
        extent(w, h, dist, box, ext)
        sx = (rx0 + rx1) * 0.5f - (ext[0] + ext[1]) * 0.5f
        sy = (ry0 + ry1) * 0.5f - (ext[2] + ext[3]) * 0.5f
    }

    /**
     * Caméra à l'instant [t] (secondes depuis l'ouverture) avec l'entrée à [intro] (0..1) : remplit [vp] et [inv].
     */
    fun update(w: Float, h: Float, region: FloatArray, landscape: Boolean, t: Float, intro: Float) {
        fit(w, h, region, landscape)
        val e = 1f - (1f - intro).pow(3)
        val k = 1f - e
        val d = dist * (1f + 0.55f * k)
        val pitch = PITCH + 14f * k + 0.35f * sin(t * 0.48f)
        val yaw = -16f * k + 0.55f * sin(t * 0.37f + 1.1f)
        setup(w, h, d, pitch, yaw, tmp)
        right[0] = view[0]; right[1] = view[4]; right[2] = view[8]
        up[0] = view[1]; up[1] = view[5]; up[2] = view[9]
        Matrix.setIdentityM(shift, 0)
        shift[12] = sx * e; shift[13] = sy * e
        Matrix.multiplyMM(vp, 0, shift, 0, tmp, 0)
        Matrix.invertM(inv, 0, vp, 0)
    }

    /** Projette (x, y, z) en pixels de la vue -> out[o], out[o+1] ; faux si derrière la caméra. */
    fun project(x: Float, y: Float, z: Float, w: Float, h: Float, out: FloatArray, o: Int = 0): Boolean {
        v4[0] = x; v4[1] = y; v4[2] = z; v4[3] = 1f
        Matrix.multiplyMV(o4, 0, vp, 0, v4, 0)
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
        out[0] = ax + (bx - ax) * k; out[1] = az + (bz - az) * k
        return true
    }
}
