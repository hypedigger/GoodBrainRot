package com.goodbrainrot.app.ui.lab

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Un récipient : son verre ou son émail, l'intérieur qu'on remplit, et où se trouve son bec. Le fond intérieur est à l'origine. */
internal class Vessel(val shell: Mesh, val inside: Mesh, profile: FloatArray, val lipX: Float, val lipY: Float) {
    /** Points semés dans l'intérieur : pour savoir où arrive la surface quand on penche. */
    private val pts: FloatArray; private val ys: FloatArray
    val height = profile[profile.size - 1]
    init {
        val o = ArrayList<Float>(); val n = profile.size / 2; var rm = 0f; for (k in 0 until n) rm = max(rm, profile[2 * k]); var i = 0
        while (o.size < 900 && i < 6000) { val x = (rnd(i, 1) * 2 - 1) * rm; val z = (rnd(i, 2) * 2 - 1) * rm; val y = rnd(i, 3) * height; i++; var r = 0f; for (k in 1 until n) if (y >= profile[2 * k - 1] && y <= profile[2 * k + 1]) r = mixf(profile[2 * k - 2], profile[2 * k], (y - profile[2 * k - 1]) / max(1e-5f, profile[2 * k + 1] - profile[2 * k - 1])); if (x * x + z * z < r * r) { o.add(x); o.add(y); o.add(z) } }
        pts = o.toFloatArray(); ys = FloatArray(pts.size / 3)
    }
    /** Distance du plan de surface le long de (nx, ny, nz) quand le récipient posé par [m] est plein à [fill]. */
    fun surface(m: FloatArray, fill: Float, nx: Float = 0f, ny: Float = 1f, nz: Float = 0f): Float {
        val c = ys.size; for (i in 0 until c) { val x = pts[i * 3]; val y = pts[i * 3 + 1]; val z = pts[i * 3 + 2]; ys[i] = (m[0] * x + m[4] * y + m[8] * z + m[12]) * nx + (m[1] * x + m[5] * y + m[9] * z + m[13]) * ny + (m[2] * x + m[6] * y + m[10] * z + m[14]) * nz }
        java.util.Arrays.sort(ys); val p = sat(fill) * (c - 1); val i = p.toInt(); return if (fill <= 0.001f) ys[0] - 1f else mixf(ys[i], ys[min(c - 1, i + 1)], p - i)
    }
}

/** Tout ce qui est posé sur l'établi, façonné par calcul. */
internal object Props {
    const val BACK = -2.4f
    /** Bord avant de l'établi : écran couché, écran debout (plus profond). */
    const val EDGE_LOW = 2.72f; const val EDGE_TALL = 3.55f; const val SHELF_TALL = 2.72f; const val SHELF_LOW = 1.66f
    private fun lz(f: Shaper.() -> Unit) = lazy(LazyThreadSafetyMode.SYNCHRONIZED) { shape(f) }

    val benchLow by lz { bench(EDGE_LOW) }
    val benchTall by lz { bench(EDGE_TALL) }
    private fun Shaper.bench(EDGE: Float) {
        look(0xFFFFFF, Mat.WOOD, 0.5f); val nz = 24
        fun p(x: Float, y: Float, z: Float, s: Float) = point(x, y, z, x / 10.24f + 0.5f, (s - BACK) / 5.12f)
        val prof = ArrayList<FloatArray>(); for (k in 0..nz) { val z = mixf(BACK, EDGE - 0.07f, k / nz.toFloat()); prof.add(floatArrayOf(0f, z, z)) }; for (k in 1..6) { val a = k / 6f * PI.toFloat() / 2; prof.add(floatArrayOf(-0.07f + 0.07f * cs(a), EDGE - 0.07f + 0.07f * sn(a), EDGE - 0.07f + 0.11f * k / 6f)) }; for (k in 1..5) prof.add(floatArrayOf(-0.07f - 0.40f * k / 5, EDGE, EDGE + 0.04f + 0.40f * k / 5)); for (k in 1..3) prof.add(floatArrayOf(-0.47f - 0.01f * k, EDGE - 0.12f * k, EDGE + 0.44f + 0.1f * k))
        val nx = 36; val b = 0; for (q in prof) { ao = { _, y, _ -> if (y < -0.46f) 0.15f else if (y < -0.08f) 1f - 0.25f * (-y) else 1f }; for (i in 0..nx) p(-10.24f + 20.48f * i / nx, q[0], q[1], q[2]) }
        for (j in 0 until prof.size - 1) for (i in 0 until nx) { val a = b + j * (nx + 1) + i; quad(a + nx + 1, a + nx + 2, a + 1, a) }; done()
    }
    /** Le devant de l'établi, qu'on voit écran debout. */
    val front by lz {
        // devant : un bandeau à trois tiroirs, avec leurs boutons de laiton
        val z = EDGE_TALL - 0.16f; ao = { _, y, _ -> 0.70f + 0.30f * ss(-0.45f, -0.9f, y) }; look(0x7E5233, Mat.WOOD, 0.62f, bump = 0.6f, tile = 0.5f); keep { move(0f, -1.55f, z - 0.12f); box(20.4f, 2.2f, 0.2f, 0.02f) }
        for (k in -2..2) { look(0x98663F, Mat.WOOD, 0.55f, bump = 0.6f, tile = 0.62f); keep { move(k * 3.05f, -1.22f, z); box(2.72f, 1.16f, 0.12f, 0.045f) }; look(0xA87349, Mat.WOOD, 0.5f, bump = 0.6f, tile = 0.62f); keep { move(k * 3.05f, -1.22f, z + 0.06f); box(2.36f, 0.82f, 0.06f, 0.028f) }
            look(0xC79A4B, Mat.STEEL, 0.30f, 1f, 0.2f, 1.4f); keep { move(k * 3.05f, -1.22f, z + 0.08f); rotX(PI.toFloat() / 2); lathe(0f, 0f, 0.17f, 0f, 0.175f, 0.018f, 0.075f, 0.035f, 0.06f, 0.10f, 0.115f, 0.15f, 0.135f, 0.21f, 0.10f, 0.262f, 0f, 0.275f, seg = 32) } }
        look(0x6A432A, Mat.WOOD, 0.62f, bump = 0.6f, tile = 0.5f); keep { move(0f, -2.05f, z); box(20.4f, 0.22f, 0.16f, 0.03f) }; ao = null
    }
    // ------------------------------------------------------------------ l'étagère des expériences
    val shelfTall by lz { shelf(4.7f, SHELF_TALL) }
    val shelfLow by lz { shelf(8.4f, SHELF_LOW) }
    private fun Shaper.shelf(w: Float, y: Float) {
        val z = LabStage.SHELF_Z; look(0x9A6A42, Mat.WOOD, 0.5f, bump = 0.6f, tile = 0.6f); keep { move(0f, y - 0.06f, z); box(w, 0.12f, 0.92f, 0.03f) }
        for (s in intArrayOf(-1, 1)) { look(0x84562F, Mat.WOOD, 0.55f, bump = 0.6f, tile = 0.6f); keep { move(s * (w / 2 - 0.30f), y / 2 - 0.06f, z - 0.30f); box(0.16f, y - 0.12f, 0.16f, 0.03f) }
            look(0xB78A45, Mat.STEEL, 0.34f, 1f, 0.2f, 1.4f); keep { move(s * (w / 2 - 0.30f), y - 0.12f, z - 0.22f); tube(floatArrayOf(0f, -0.62f, 0f, 0f, -0.40f, 0.05f, 0f, -0.16f, 0.22f, 0f, -0.07f, 0.42f), 10, 24) { 0.026f } } }
    }

    // ------------------------------------------------------------------ le volcan
    val volcano by lz { mountain(190, 52) }
    /** Le même, en miniature sur l'étagère : bien moins de facettes. */
    val volcanoMini by lz { mountain(76, 18) }
    private fun Shaper.mountain(round: Int, down: Int) {
        crease = 0.2f; look(0x7B5A45, Mat.ROCK, 0.92f, bump = 0.95f, tile = 0.55f)
        paint = { x, y, z ->
            val r = hypot(x, z); val a = kotlin.math.atan2(x, z); val f = fbm(x * 2.1f, z * 2.1f + y, 4, 61); val t = (y - Cone.BOARD) / (Cone.TOP - Cone.BOARD)
            var c = blend(0x54402F, 0x9C7A58, sat(0.42f + f * 2.0f)); c = blend(c, 0x8A8275, sat(fbm(x * 4.5f + 3, z * 4.5f + y * 3, 3, 67) * 2.2f - 0.25f) * 0.55f)
            c = blend(c, 0x57342A, ss(0.62f, 1.0f, t + f * 0.35f) * 0.85f); c = blend(c, 0x94553A, ss(0.88f, 0.99f, t + f * 0.12f) * 0.6f); if (r < Cone.HOLE * 0.98f) c = blend(0x4A2A22, 0x2A1713, ss(Cone.TOP - 0.05f, Cone.TOP - 0.4f, y))
            val g = 0.5f + 0.5f * sn(a * 9f + 2.2f * fbm(a * 1.3f, r * 1.7f, 2, 11) + r * 1.1f); c = blend(c, 0x3E2A22, g * g * 0.45f * ss(0.98f, 0.7f, t)); blend(c, 0x4C5230, ss(0.17f, 0.0f, t + f * 0.45f) * 0.62f) }
        ao = { x, y, z -> val r = hypot(x, z); val a = kotlin.math.atan2(x, z); val g = 0.5f + 0.5f * sn(a * 9f + 2.2f * fbm(a * 1.3f, r * 1.7f, 2, 11) + r * 1.1f); if (r < Cone.HOLE * 0.99f) 0.25f + 0.75f * ss(Cone.TOP - 0.40f, Cone.TOP, y) else (1f - 0.26f * g * g) * (0.68f + 0.32f * ss(Cone.BOARD, Cone.BOARD + 0.28f, y)) }
        // des anneaux serrés au bord du cratère, plus lâches en bas
        val rs = ArrayList<Float>(); for (k in 0..4) rs.add(Cone.HOLE * 0.80f * k / 4f); for (k in 1..9) rs.add(Cone.HOLE * mixf(0.80f, 1.17f, k / 9f)); for (k in 1..6) rs.add(Cone.HOLE * mixf(1.17f, 1.45f, k / 6f)); val s0 = rs.last(); for (k in 1..down) rs.add(-(k / down.toFloat())); val n = rs.size - 1
        sheet(round, n) { u, v, o -> val a = u * TAU; val q = rs[Math.round(v * n)]; val r = if (q >= 0f && v * n < 20) q else mixf(s0, Cone.wide(a) + 0.05f, Math.pow((-q).toDouble(), 0.9).toFloat()); val x = -sn(a) * r; val z = cs(a) * r; o[0] = x; o[1] = Cone.skin(x, z); o[2] = z; o[3] = u * 14f; o[4] = v * 3.4f + 0.2f * sn(a * 2) }
        paint = null; ao = null; crease = 0.72f
        // une tranche de tronc pour la poser, avec son écorce
        val e = Cone.BOARD; look(0xAD845C, Mat.WOOD, 0.68f, bump = 0.55f, tile = 0.8f); lathe(Cone.BOARD_R - 0.06f, e, 0.9f, e, seg = 96) { a, _ -> 1f + 0.02f * fbm(cs(a) * 2, sn(a) * 2, 2, 8) }
        ao = { _, y, _ -> 0.35f + 0.65f * ss(-0.02f, e, y) }; look(0x5A3D2B, Mat.ROCK, 0.95f, bump = 0.9f, tile = 1.1f); lathe(Cone.BOARD_R - 0.10f, 0.0f, Cone.BOARD_R + 0.02f, 0.02f, Cone.BOARD_R + 0.03f, e * 0.6f, Cone.BOARD_R, e - 0.01f, Cone.BOARD_R - 0.035f, e + 0.012f, Cone.BOARD_R - 0.065f, e - 0.002f, seg = 150) { a, y -> 1f + 0.02f * fbm(cs(a) * 2, sn(a) * 2, 2, 8) + 0.012f * fbm(a * 14f, y * 12f, 2, 9) }; ao = null
    }
    /** Sapin de maquette : des touffes de lichen qui s'empilent. */
    val tree by lz {
        crease = -1f; look(0x6B4A30, Mat.ROCK, 0.95f, bump = 0.6f, tile = 2f); tube(floatArrayOf(0f, 0f, 0f, 0.004f, 0.08f, 0f, 0f, 0.16f, 0f), 8, 6) { 0.022f }
        look(0x4F6B3A, Mat.MOSS, 0.95f, bump = 0.9f, tile = 3.2f); paint = { x, y, z -> blend(0x3C5631, 0x7E9150, sat(0.3f + y * 0.7f + 1.4f * fbm(x * 16, z * 16 + y * 9, 2, 5))) }
        for (k in 0..4) { val y = 0.09f + k * 0.082f; val r = 0.145f - k * 0.026f; ao = { x, yy, z -> 0.45f + 0.55f * sat(hypot(x, z) / r * 0.8f + (yy - y) * 3f) }; lathe(0f, y + 0.015f, r * 0.7f, y - 0.004f, r, y + 0.006f, r * 0.86f, y + 0.035f, r * 0.45f, y + 0.085f, 0f, y + 0.135f, seg = 26) { a, _ -> 1f + 0.20f * sn(a * (7 + k) + k * 2f) * 0.6f + 0.22f * fbm(cs(a) * 3 + k, sn(a) * 3, 2, k) } }; ao = null; paint = null
    }
    val pebble by lz { crease = -1f; look(0x8D8377, Mat.CLAY, 0.85f, bump = 0.5f, tile = 2.2f); ball(0.085f, 0.055f, 0.072f, 20) { x, y, z -> 1f + 0.20f * fbm(x * 1.4f + 3, z * 1.4f + y, 2, 7) } }

    // ------------------------------------------------------------------ de quoi verser
    /** La tasse émaillée du bicarbonate. */
    val cup by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        val inn = floatArrayOf(0f, 0f, 0.27f, 0f, 0.325f, 0.05f, 0.345f, 0.30f, 0.362f, 0.56f)
        Vessel(shape {
            look(0xEFE6D2, Mat.CLAY, 0.24f, bump = 0.10f, tile = 0.7f); paint = { x, y, z -> val c = blend(0xF1E8D6, 0xD9CBB2, sat(fbm(x * 3, y * 3 + z * 3, 3, 4) * 1.2f + 0.25f)); val chip = fbm(x * 11, z * 11 + y * 7, 3, 77); if (y > 0.565f) blend(0x2C4A73, 0x18222E, ss(0.10f, 0.2f, chip)) else c }
            ao = { x, y, z -> if (hypot(x, z) < 0.368f && y > 0.002f && y < 0.56f) 0.45f + 0.55f * ss(0f, 0.56f, y) else 0.6f + 0.4f * ss(-0.06f, 0.12f, y) }
            lathe(0f, -0.055f, 0.285f, -0.055f, 0.315f, -0.045f, 0.335f, -0.02f, 0.352f, 0.05f, 0.370f, 0.30f, 0.387f, 0.54f, 0.402f, 0.572f, 0.394f, 0.590f, 0.375f, 0.585f, 0.362f, 0.56f, 0.345f, 0.30f, 0.325f, 0.05f, 0.27f, 0f, 0f, 0f, seg = 64)
            ao = null; tube(floatArrayOf(-0.36f, 0.46f, 0f, -0.52f, 0.50f, 0f, -0.63f, 0.38f, 0f, -0.60f, 0.20f, 0f, -0.48f, 0.08f, 0f, -0.345f, 0.075f, 0f), 14, 40, flat = 1.7f) { 0.030f }; paint = null
        }, shape { look(0xFBF9F4, Mat.FIBRE, 0.95f, bump = 0.45f, tile = 1.3f); lathe(*inn.shrink(0.003f), 0f, inn.last(), seg = 48) }, inn, 0.40f, 0.58f)
    }
    /** Le petit tas de poudre qui dépasse de la tasse ; au ras du bord il est à zéro. */
    val mound by lz { crease = -1f; look(0xFDFBF6, Mat.FIBRE, 0.95f, bump = 0.55f, tile = 1.6f); sheet(48, 14) { u, v, o -> val a = u * TAU; val r = 0.361f * (1f - v); val x = sn(a) * r; val z = cs(a) * r; val k = r / 0.361f; o[0] = x; o[2] = z; o[1] = 0.022f + 0.115f * (1f - k * k) * (1f + 0.5f * fbm(x * 5f + 2f, z * 5f, 3, 9)) + 0.010f * fbm(x * 22f, z * 22f, 2, 5) * (1f - k); o[3] = x; o[4] = z } }
    /** Adoucit un profil : quatre points pour un, par une courbe qui passe par tous ; le premier et le dernier tronçon restent droits. */
    private fun soft(vararg p: Float): FloatArray { val n = p.size / 2; val o = ArrayList<Float>(); fun q(k: Int, c: Int) = p[2 * k.coerceIn(0, n - 1) + c]
        for (k in 0 until n - 1) for (s in 0..3) { val f = s / 4f; for (c in 0..1) { val a = q(k - 1, c); val b = q(k, c); val d = q(k + 1, c); val e = q(k + 2, c); val g = 0.35f; val v = b + f * (g * (d - a) + f * (2 * g * a + (g - 3) * b + (3 - 2 * g) * d - g * e + f * (-g * a + (2 - g) * b + (g - 2) * d + g * e))); o.add(if (c == 0) max(0f, v) else v) } }; o.add(p[2 * n - 2]); o.add(p[2 * n - 1]); return o.toFloatArray() }
    private fun FloatArray.shrink(k: Float): FloatArray { val r = clone(); for (i in r.indices step 2) if (r[i] > 0f) r[i] -= k; r[1] += k; return r }
    /** La carafe de vinaigre. */
    val carafe by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        val inn = soft(0f, 0f, 0.27f, 0.005f, 0.335f, 0.05f, 0.350f, 0.18f, 0.325f, 0.40f, 0.245f, 0.62f, 0.165f, 0.78f, 0.140f, 0.92f, 0.150f, 1.02f, 0.185f, 1.10f)
        Vessel(shape {
            look(0xF2FAF6, Mat.DUST, 0.05f, bump = 0.05f); ao = { _, y, _ -> if (y < 0.02f) 1f else 0.85f }
            lathe(*soft(0f, -0.06f, 0.30f, -0.06f, 0.355f, -0.035f, 0.372f, 0.05f, 0.378f, 0.18f, 0.352f, 0.41f, 0.268f, 0.63f, 0.187f, 0.79f, 0.163f, 0.92f, 0.172f, 1.02f, 0.208f, 1.105f, 0.200f, 1.118f, 0.186f, 1.105f), seg = 56) { a, y -> 1f + 0.42f * ss(0.98f, 1.11f, y) * Math.pow(max(0f, sn(a)).toDouble(), 10.0).toFloat() }
            lathe(*inn, seg = 56) { a, y -> 1f + 0.42f * ss(0.98f, 1.11f, y) * Math.pow(max(0f, sn(a)).toDouble(), 10.0).toFloat() }
            tube(floatArrayOf(-0.165f, 0.98f, 0f, -0.30f, 1.02f, 0f, -0.45f, 0.90f, 0f, -0.49f, 0.68f, 0f, -0.45f, 0.44f, 0f, -0.335f, 0.33f, 0f), 14, 40, flat = 1.25f) { 0.034f }
        }, shape { look(0xFFFFFF, Mat.DUST, 0.05f); lathe(*inn.shrink(0.006f), 0f, inn.last(), seg = 48) }, inn, 0.275f, 1.10f)
    }
    /** Le flacon de liquide vaisselle, avec son long bec de métal. */
    val flask by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        val inn = soft(0f, 0f, 0.20f, 0.005f, 0.245f, 0.045f, 0.250f, 0.30f, 0.225f, 0.42f, 0.13f, 0.52f, 0.085f, 0.58f)
        Vessel(shape { look(0xEFFAF2, Mat.DUST, 0.05f, bump = 0.05f); lathe(*soft(0f, -0.05f, 0.215f, -0.05f, 0.262f, -0.03f, 0.272f, 0.03f, 0.276f, 0.30f, 0.250f, 0.43f, 0.150f, 0.54f, 0.105f, 0.60f, 0.105f, 0.66f, 0.088f, 0.66f, 0.085f, 0.58f), seg = 48); lathe(*inn, seg = 48) },
            shape { look(0xFFFFFF, Mat.DUST, 0.05f); lathe(*inn.shrink(0.006f), 0f, inn.last(), seg = 40) }, inn, 0.30f, 1.02f)
    }
    val spout by lz { look(0xC9C2B4, Mat.STEEL, 0.28f, 1f, 0.18f, 1.5f); lathe(0f, 0.64f, 0.112f, 0.64f, 0.116f, 0.655f, 0.116f, 0.735f, 0.105f, 0.752f, 0.045f, 0.765f, 0.032f, 0.79f, 0f, 0.79f, seg = 36); tube(floatArrayOf(0f, 0.77f, 0f, 0.01f, 0.86f, 0f, 0.09f, 0.95f, 0f, 0.20f, 0.995f, 0f, 0.30f, 1.02f, 0f), 14, 30) { mixf(0.030f, 0.017f, it) } }
    /** Fiole de colorant : verre, bouchon de liège, et le portoir de bois. */
    val vial by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        val inn = soft(0f, 0f, 0.075f, 0.012f, 0.112f, 0.05f, 0.118f, 0.14f, 0.118f, 0.34f, 0.080f, 0.40f, 0.072f, 0.47f)
        Vessel(shape { look(0xF4FAFA, Mat.DUST, 0.05f, bump = 0.03f); lathe(*soft(0f, -0.022f, 0.085f, -0.016f, 0.127f, 0.03f, 0.136f, 0.13f, 0.136f, 0.345f, 0.096f, 0.41f, 0.090f, 0.455f, 0.108f, 0.470f, 0.104f, 0.487f, 0.075f, 0.487f, 0.072f, 0.47f), seg = 40); lathe(*inn, seg = 40) },
            shape { look(0xFFFFFF, Mat.DUST, 0.05f); lathe(*inn.shrink(0.005f), 0f, inn.last(), seg = 32) }, inn, 0.105f, 0.48f)
    }
    val cork by lz { look(0xB98B5E, Mat.ROCK, 0.92f, bump = 0.55f, tile = 5f); lathe(0f, 0f, 0.064f, 0f, 0.068f, 0.012f, 0.084f, 0.135f, 0.078f, 0.150f, 0f, 0.152f, seg = 28) }
    /** Écart des fioles : écran couché, écran debout. */
    const val RACK_LOW = 0.49f; const val RACK_TALL = 0.60f
    val rackLow by lz { rack(RACK_LOW) }
    val rackTall by lz { rack(RACK_TALL) }
    private fun Shaper.rack(RACK: Float) {
        val w = RACK * 5 + 0.08f; look(0x9C6B40, Mat.WOOD, 0.55f, bump = 0.6f, tile = 0.9f); ao = { _, y, _ -> 0.55f + 0.45f * ss(0f, 0.12f, y) }; keep { move(0f, 0.045f, 0f); box(w, 0.09f, 0.42f, 0.022f) }; ao = null
        for (s in intArrayOf(-1, 1)) keep { move(s * (w / 2 - 0.035f), 0.165f, 0f); box(0.07f, 0.17f, 0.40f, 0.02f) }
        // la planchette percée : un cadre par fiole, le trou rond est sombre
        look(0xA87547, Mat.WOOD, 0.55f, bump = 0.6f, tile = 0.9f); val x0 = -w / 2; val hole = 0.176f
        for (sd in intArrayOf(1, -1)) for (k in 0 until 5) { val cx = (k - 2) * RACK; val m = 40; val y = 0.25f + 0.022f * sd; val an = FloatArray(m + 1) { it * TAU / m }; val hl = if (k == 0) RACK / 2 + 0.04f else RACK / 2; val hr = if (k == 4) RACK / 2 + 0.04f else RACK / 2; for (q in floatArrayOf(kotlin.math.atan2(hr, 0.20f), kotlin.math.atan2(hr, -0.20f), kotlin.math.atan2(-hl, -0.20f) + TAU, kotlin.math.atan2(-hl, 0.20f) + TAU)) an[Math.round(q / TAU * m)] = q
            for (i in 0..m) { val a = an[i]; val dx = sn(a); val dz = cs(a); val l = min((if (k == 0 && dx < 0 || k == 4 && dx > 0) RACK / 2 + 0.04f else RACK / 2) / max(1e-4f, abs(dx)), 0.20f / max(1e-4f, abs(dz))); point(cx + dx * hole, y, dz * hole, cx + dx * hole, dz * hole); point(cx + dx * l, y, dz * l, cx + dx * l, dz * l) }
            val b = here - 2 * (m + 1); for (i in 0 until m) { val p = b + 2 * i; if (sd > 0) quad(p, p + 1, p + 3, p + 2) else quad(p + 2, p + 3, p + 1, p) }; done() }
        for (k in 0 until 5) keep { move((k - 2) * RACK, 0f, 0f); lathe(hole, 0.272f, hole, 0.228f, seg = 40) }
        for (z in intArrayOf(-1, 1)) keep { move(0f, 0.25f, z * 0.20f); rotY(if (z < 0) PI.toFloat() else 0f); sheet(8, 1) { u, v, o -> o[0] = (u - 0.5f) * w; o[1] = (v - 0.5f) * 0.044f; o[2] = 0f; o[3] = o[0]; o[4] = o[1] } }
    }
    /** Une nappe de mousse en l'air, une goutte épaisse. */
    val blob by lz { crease = -1f; look(0xFFFFFF, Mat.FOAM, 0.5f, bump = 0.7f, tile = 2.4f); ball(1f, 1f, 1f, 20) { x, y, z -> 1f + 0.18f * fbm(x * 2, y * 2 + z * 2, 2, 3) } }
    /** Le mélange au fond du cratère. */
    val pool by lz { look(0xFFFFFF, Mat.FOAM, 0.6f, bump = 0.4f, tile = 2f); lathe(Cone.HOLE, 0f, Cone.HOLE * 0.6f, 0.01f, 0f, 0.016f, seg = 40) }

    /** Une calotte de mousse, pour la miniature. */
    val cap by lz { crease = -1f; look(0xF4F6FA, Mat.FOAM, 0.5f, bump = 0.5f, tile = 0.9f); val n = 34; paint = { x, y, z -> val a = kotlin.math.atan2(x, z); blend(0xF6F8FC, 0xE0244E, ss(-0.1f, 0.25f, sn(a * 5f + 1.5f * noise(y * 2f, a, 4)) + 0.3f) * ss(0.35f, 1.0f, y)) }
        sheet(72, n) { u, v, o -> val a = u * TAU; val far = 1.02f + 0.36f * noise(cs(a) * 2.3f, sn(a) * 2.3f, 6) + 0.16f * sn(a * 6f); val r = far * v; val h = Cone.skin(-sn(a) * r, cs(a) * r); val y = if (r < Cone.HOLE * 1.2f) Cone.TOP + 0.10f else h; val t = 0.13f * sqrt(max(0f, 1f - v * v * v)) * (1f + 0.5f * noise(r * 5f, a * 4f, 8)); o[0] = -sn(a) * (r + t * 0.6f * v); o[1] = y + t - 0.02f; o[2] = cs(a) * (r + t * 0.6f * v); o[3] = o[0]; o[4] = o[2] + y }; paint = null }
    /** Le liquide au fond du cratère. */
    val pond by lz { look(0xFFFFFF, Mat.DUST, 0.10f, bump = 0.05f); lathe(Cone.HOLE, 0f, 0f, 0.004f, seg = 40) }
    /** L'éponge : pour tout recommencer. Mate, des trous de toutes les tailles. */
    val sponge by lz { crease = -1f; look(0xE2B04A, Mat.DUST, 0.97f, bump = 0.10f, tile = 1.7f); val n = 330; val hx = FloatArray(n * 4)
        fun boxy(x: Float, y: Float, z: Float): Float { fun p6(t: Float): Float { val q = t * t; return q * q * q }; return 1f / Math.pow((p6(x) + p6(y) + p6(z)).toDouble(), 1.0 / 6).toFloat() }
        for (i in 0 until n) { val v = rnd(i, 1) * 2 - 1; val a = rnd(i, 2) * TAU; val q = sqrt(1 - v * v); val k = boxy(q * cs(a), v, q * sn(a)); hx[i * 4] = q * cs(a) * k * 0.32f; hx[i * 4 + 1] = v * k * 0.13f; hx[i * 4 + 2] = q * sn(a) * k * 0.22f; hx[i * 4 + 3] = 0.011f + 0.034f * rnd(i, 3) * rnd(i, 4) }
        fun hole(x: Float, y: Float, z: Float): Float { var m = 0f; for (i in 0 until n) { val a = x - hx[i * 4]; val b = y - hx[i * 4 + 1]; val c = z - hx[i * 4 + 2]; val d = sqrt(a * a + b * b + c * c) / hx[i * 4 + 3]; if (d < 1f) m = max(m, 1f - d * d * d) }; return m }
        paint = { x, y, z -> blend(blend(0xE2AE48, 0xC98F34, 0.5f + 1.3f * fbm(x * 9f, z * 9f + y * 5f, 2, 3)), 0x5E3A12, 0.85f * hole(x, y, z)) }; ao = { _, y, _ -> 0.55f + 0.45f * ss(-0.13f, 0.02f, y) }
        ball(0.32f, 0.13f, 0.22f, 120) { x, y, z -> val k = boxy(x, y, z); k * (1f - 0.09f * hole(x * k * 0.32f, y * k * 0.13f, z * k * 0.22f)) }; paint = null; ao = null }
    /** Un filet qui tombe : largeur 1 en haut, plus mince en bas, de 0 à 1 le long de y. */
    val stream by lz { crease = -1f; look(0xFFFFFF, Mat.DUST, 0.05f); val p = FloatArray(26); for (k in 0..12) { val v = k / 12f; p[2 * k] = (1f - 0.55f * ss(0f, 0.7f, v)) * (1f + 0.03f * sn(v * 11f)); p[2 * k + 1] = v }; lathe(*p, seg = 14) }

    fun warm() { front; shelfLow; shelfTall; cap; pond; stream; benchLow; benchTall; volcano; tree; pebble; cup; carafe; flask; spout; vial; cork; rackLow; rackTall; MagnetProps.warm(); RainbowProps.warm(); TankProps.warm(); mound; sponge; blob; pool }
}
