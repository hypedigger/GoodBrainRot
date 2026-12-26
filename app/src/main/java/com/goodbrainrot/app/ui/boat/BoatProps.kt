package com.goodbrainrot.app.ui.boat

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** Turbo Bateau — les objets de la course : caisse, mousse, vague, grande bouée, ventilateur, dauphin, et les bateaux des adversaires. */
internal object BoatProps {
    private const val TAU = 2f * PI.toFloat()

    /** Couleurs d'un adversaire : toit et liserés, coque. */
    class Paint(val top: FloatArray, val trim: FloatArray, val hull: FloatArray)
    val PAINTS = arrayOf(
        Paint(floatArrayOf(0.16f, 0.55f, 0.52f), floatArrayOf(0.12f, 0.44f, 0.44f), floatArrayOf(0.95f, 0.91f, 0.80f)),
        Paint(floatArrayOf(0.16f, 0.26f, 0.48f), floatArrayOf(0.13f, 0.21f, 0.40f), floatArrayOf(0.93f, 0.90f, 0.84f)),
        Paint(floatArrayOf(0.66f, 0.26f, 0.17f), floatArrayOf(0.52f, 0.20f, 0.13f), floatArrayOf(0.90f, 0.76f, 0.56f))
    )

    /** Provisoire : le bateau du jeu, repeint (les trois vrais modèles attendent d'être choisis). */
    fun rival(k: Int): FloatArray {
        val d = BoatMeshes.boat(); val p = PAINTS[k]
        for (i in d.indices step BoatMeshBuilder.STRIDE) {
            val r = d[i + 6]; val g = d[i + 7]; val b = d[i + 8]
            fun near(x: Float, y: Float, z: Float) = abs(r - x) + abs(g - y) + abs(b - z) < 0.08f
            val c = if (near(1f, 0.80f, 0.28f) || near(0.99f, 0.86f, 0.42f)) p.top else if (near(0.99f, 0.46f, 0.40f)) p.trim else if (near(0.97f, 0.95f, 0.90f) || near(0.93f, 0.91f, 0.86f)) p.hull else continue
            d[i + 6] = c[0]; d[i + 7] = c[1]; d[i + 8] = c[2]
        }
        return d
    }

    /** Caisse en bois ceinturée de corde, avec un fanion : on la voit de loin, entre deux vagues. */
    fun crate(): FloatArray {
        val b = BoatMeshBuilder(900); val h = 0.58f
        for (f in 0 until 4) {
            val a = f * TAU / 4f; val c = cos(a); val s = sin(a)
            for (k in 0 until 4) { val y = -0.42f + 0.28f * k; val w = 0.90f + 0.10f * ((k * 7 + f * 3) % 4) / 3f; b.box(s * h, y + 0.05f, c * h, h * 0.94f, 0.125f, 0.045f, a, 0.70f * w, 0.49f * w, 0.29f * w) }
            for (e in -1..1 step 2) b.box(s * (h + 0.03f) + c * e * h * 0.90f, 0.05f, c * (h + 0.03f) - s * e * h * 0.90f, 0.085f, 0.60f, 0.06f, a, 0.55f, 0.36f, 0.21f)
        }
        b.box(0f, 0.56f, 0f, h * 1.02f, 0.05f, h * 1.02f, 0f, 0.76f, 0.55f, 0.34f)
        b.box(0f, 0.62f, 0f, h * 1.05f, 0.03f, 0.10f, 0f, 0.93f, 0.86f, 0.70f); b.box(0f, 0.625f, 0f, 0.10f, 0.03f, h * 1.05f, 0f, 0.93f, 0.86f, 0.70f)
        b.cyl(0f, 0.6f, 0f, 0f, 1.95f, 0f, 0.035f, 0.028f, 7, 0.93f, 0.90f, 0.82f)
        for (e in -1..1 step 2) { b.tri(0f, 1.92f, 0.01f * e, 0f, 1.40f, 0.01f * e, 0.80f, 1.66f, 0.01f * e, 0.88f, 0.34f, 0.24f) }
        b.ball(0f, 1.98f, 0f, 0.07f, 0.07f, 0.07f, 8, 0.94f, 0.72f, 0.30f)
        return b.trimmed()
    }

    /** Nappe de mousse de savon : une base basse et festonnée, des bulles de toutes tailles, reflets à peine bleus et roses. */
    fun suds(): FloatArray {
        val b = BoatMeshBuilder(16000); val rnd = java.util.Random(4)
        for (k in 0 until 14) { val a = k * TAU / 14f; val r = 0.42f + 0.14f * rnd.nextFloat(); b.ball(cos(a) * 1.42f, 0.02f, sin(a) * 1.42f, r, r * 0.55f, r, 14, 0.90f, 0.95f, 0.98f) }
        b.ball(0f, 0.02f, 0f, 1.45f, 0.42f, 1.45f, 22, 0.93f, 0.96f, 0.99f)
        for (k in 0 until 32) {
            val a = k * 2.39996f; val d = 1.45f * sqrt((k + 0.5f) / 32f); val big = rnd.nextFloat(); val r = (0.13f + 0.25f * big * big) * (1.15f - 0.25f * d)
            val y = 0.40f * sqrt((1f - d * d / 2.4f).coerceAtLeast(0f)) + r * 0.45f
            val t = rnd.nextInt(4)
            b.ball(cos(a) * d, y, sin(a) * d, r, r, r, 11, if (t == 0) 0.98f else 0.90f, if (t == 0) 0.90f else 0.96f, if (t == 0) 0.95f else 1f)
        }
        return b.trimmed()
    }

    /** Vague qui roule : dos en pente douce, lèvre qui se penche ; ses bouts s'effacent dans l'eau. Large de 11 m, avance vers +Z. */
    fun wave(): FloatArray {
        val b = BoatMeshBuilder(8000)
        val pz = floatArrayOf(-3.4f, -2.2f, -1.2f, -0.45f, 0.15f, 0.55f, 0.62f, 0.36f, 0.22f, 0.42f, 0.9f)
        val py = floatArrayOf(-0.35f, 0.10f, 0.62f, 1.10f, 1.38f, 1.32f, 1.08f, 0.86f, 0.50f, 0.12f, -0.35f)
        val n = 40; val m = pz.size; val p = Array(n + 1) { FloatArray(m * 3) }
        for (i in 0..n) { val u = i / n.toFloat() * 2f - 1f; val k = (1f - u * u * u * u) * (0.92f + 0.08f * sin(u * 5.3f + 0.8f) + 0.04f * sin(u * 11f)); for (q in 0 until m) { p[i][q * 3] = u * BoatItems.WAVE_HALF; p[i][q * 3 + 1] = -0.35f + (py[q] + 0.35f) * k; p[i][q * 3 + 2] = pz[q] * (0.6f + 0.4f * k) - u * u * 1.6f + 0.16f * sin(u * 8f) * k } }
        fun v(i: Int, q: Int) {
            val a = p[max(i - 1, 0)]; val c = p[if (i < n) i + 1 else n]; val q0 = max(q - 1, 0) * 3; val q1 = (if (q < m - 1) q + 1 else q) * 3; val o = p[i]
            val ux = c[q * 3] - a[q * 3]; val uy = c[q * 3 + 1] - a[q * 3 + 1]; val uz = c[q * 3 + 2] - a[q * 3 + 2]; val wx = 0f; val wy = o[q1 + 1] - o[q0 + 1]; val wz = o[q1 + 2] - o[q0 + 2]
            var nx = wy * uz - wz * uy; var ny = wz * ux - wx * uz; var nz = wx * uy - wy * ux; val l = max(sqrt(nx * nx + ny * ny + nz * nz), 1e-6f); nx /= l; ny /= l; nz /= l
            val foam = if (q in 4..6) 1f else if (q == 3 || q == 7) 0.5f else if (q == m - 1) 0.7f else 0f; val deep = (o[q * 3 + 1] / 1.4f).coerceIn(0f, 1f)
            b.v(o[q * 3], o[q * 3 + 1], o[q * 3 + 2], nx, ny, nz, 0.05f + 0.16f * deep + (0.95f - 0.21f * deep) * foam * 0.95f, 0.42f + 0.28f * deep + (0.55f - 0.28f * deep) * foam * 0.95f, 0.60f + 0.14f * deep + (0.38f - 0.14f * deep) * foam)
        }
        for (i in 0 until n) for (q in 0 until m - 1) { v(i, q); v(i + 1, q); v(i + 1, q + 1); v(i, q); v(i + 1, q + 1); v(i, q + 1) }
        return b.trimmed()
    }

    /** Grande bouée autour du bateau : boudin ovale, huit bandes corail et crème. */
    fun float(): FloatArray {
        val b = BoatMeshBuilder(3800); val nu = 40; val nv = 10; val t = 0.30f
        fun v(i: Int, j: Int, s: Int) {
            val u = i * TAU / nu; val w = j * TAU / nv; val cx = cos(u); val cz = sin(u); val rx = 1.28f; val rz = 2.12f
            var nx = cx / rx; var nz = cz / rz; val l = sqrt(nx * nx + nz * nz); nx /= l; nz /= l
            val c = cos(w); val y = sin(w); val red = (s / 5) % 2 == 0
            b.v(cx * rx + nx * c * t, y * t, cz * rz + nz * c * t, nx * c, y, nz * c, if (red) 0.86f else 0.96f, if (red) 0.33f else 0.92f, if (red) 0.24f else 0.83f)
        }
        for (i in 0 until nu) for (j in 0 until nv) { v(i, j, i); v(i + 1, j, i); v(i + 1, j + 1, i); v(i, j, i); v(i + 1, j + 1, i); v(i, j + 1, i) }
        return b.trimmed()
    }

    /** Ventilateur posé à l'arrière : pied et cage ; l'hélice tourne à part, autour de l'axe Z. */
    fun fanStand(): FloatArray {
        val b = BoatMeshBuilder(2600)
        b.cyl(0f, -0.95f, 0f, 0f, -0.55f, 0f, 0.13f, 0.08f, 10, 0.24f, 0.29f, 0.34f); b.cyl(0f, 0f, -0.02f, 0f, 0f, 0.30f, 0.17f, 0.13f, 12, 0.24f, 0.29f, 0.34f)
        for (z in floatArrayOf(-0.16f, 0.16f)) hoop(b, 0.62f, 0.030f, z, 28)
        for (k in 0 until 8) { val a = k * TAU / 8f; b.cyl(cos(a) * 0.62f, sin(a) * 0.62f, -0.16f, cos(a) * 0.62f, sin(a) * 0.62f, 0.16f, 0.02f, 0.02f, 5, 0.90f, 0.88f, 0.82f, false); b.cyl(cos(a) * 0.12f, sin(a) * 0.12f, 0.17f, cos(a) * 0.62f, sin(a) * 0.62f, 0.16f, 0.018f, 0.018f, 5, 0.90f, 0.88f, 0.82f, false) }
        return b.trimmed()
    }
    fun fanBlades(): FloatArray {
        val b = BoatMeshBuilder(400)
        for (k in 0 until 4) {
            val a = k * TAU / 4f; val c = cos(a); val s = sin(a)
            fun x(r: Float, w: Float) = c * r - s * w
            fun y(r: Float, w: Float) = s * r + c * w
            for (e in -1..1 step 2) b.quad(x(0.08f, -0.05f), y(0.08f, -0.05f), 0.05f + 0.004f * e, x(0.56f, -0.17f), y(0.56f, -0.17f), 0.08f + 0.004f * e, x(0.56f, 0.13f), y(0.56f, 0.13f), -0.07f + 0.004f * e, x(0.08f, 0.05f), y(0.08f, 0.05f), -0.04f + 0.004f * e, 0.92f, 0.70f, 0.26f)
        }
        b.ball(0f, 0f, 0f, 0.11f, 0.11f, 0.13f, 9, 0.86f, 0.33f, 0.24f)
        return b.trimmed()
    }
    private fun hoop(b: BoatMeshBuilder, r: Float, t: Float, z: Float, n: Int) {
        for (i in 0 until n) { val a = i * TAU / n; val c = (i + 1) * TAU / n; b.cyl(cos(a) * r, sin(a) * r, z, cos(c) * r, sin(c) * r, z, t, t, 6, 0.90f, 0.88f, 0.82f, false) }
    }

    /** Dauphin cambré, long de 2,3 m, nez vers +Z : dos gris-bleu, ventre pâle. */
    fun dolphin(): FloatArray {
        val b = BoatMeshBuilder(3000)
        val s = floatArrayOf(-1.15f, -0.95f, -0.65f, -0.30f, 0.05f, 0.40f, 0.68f, 0.84f, 0.92f, 1.06f, 1.16f)
        val r = floatArrayOf(0.035f, 0.07f, 0.15f, 0.235f, 0.28f, 0.27f, 0.21f, 0.14f, 0.075f, 0.055f, 0.012f)
        fun yy(z: Float) = 0.16f - 0.26f * z * z
        val n = 14
        fun v(q: Int, i: Int) {
            val a = i * TAU / n; val c = cos(a); val si = sin(a); val belly = ((-si - 0.15f) / 0.45f).coerceIn(0f, 1f)
            val q0 = max(q - 1, 0); val q1 = if (q < s.size - 1) q + 1 else q; val sl = -(r[q1] - r[q0]) / max(s[q1] - s[q0], 0.01f); val l = sqrt(1f + sl * sl)
            b.v(c * r[q] * 0.86f, yy(s[q]) + si * r[q], s[q], c / l, si / l, sl / l, 0.33f + 0.55f * belly, 0.44f + 0.46f * belly, 0.54f + 0.36f * belly)
        }
        for (q in 0 until s.size - 1) for (i in 0 until n) { v(q, i); v(q, i + 1); v(q + 1, i + 1); v(q, i); v(q + 1, i + 1); v(q + 1, i) }
        fun fin(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, x2: Float, y2: Float, z2: Float) { b.tri(x0, y0, z0, x1, y1, z1, x2, y2, z2, 0.30f, 0.41f, 0.51f); b.tri(x0, y0, z0, x2, y2, z2, x1, y1, z1, 0.30f, 0.41f, 0.51f) }
        fin(0f, 0.36f, 0.16f, 0f, 0.36f, -0.22f, 0f, 0.68f, -0.28f)
        for (e in -1..1 step 2) {
            fin(e * 0.20f, -0.02f, 0.46f, e * 0.18f, -0.02f, 0.20f, e * 0.56f, -0.24f, 0.06f)
            fin(0f, yy(-1.10f) + 0.02f, -1.00f, 0f, yy(-1.10f) + 0.02f, -1.18f, e * 0.42f, yy(-1.10f) - 0.02f, -1.36f)
            b.ball(e * 0.155f, yy(0.72f) + 0.05f, 0.72f, 0.022f, 0.026f, 0.026f, 6, 0.08f, 0.09f, 0.11f)
        }
        return b.trimmed()
    }

    /** Corde d'un mètre le long de Z (étirée au dessin). */
    fun rope(): FloatArray { val b = BoatMeshBuilder(60); b.cyl(0f, 0f, 0f, 0f, 0f, 1f, 0.028f, 0.028f, 5, 0.90f, 0.80f, 0.58f, false); return b.trimmed() }

    const val CRATE = 3; const val SUDS = 4; const val WAVE = 5; const val FLOAT = 6; const val STAND = 7; const val BLADES = 8; const val DOLPHIN = 9; const val ROPE = 10; const val COUNT = 11
    /** Tous les maillages, dans l'ordre des constantes (0 à 2 : les adversaires). */
    val meshes: Array<FloatArray> by lazy { arrayOf(rival(0), rival(1), rival(2), crate(), suds(), wave(), float(), fanStand(), fanBlades(), dolphin(), rope()) }
}
