package com.goodbrainrot.app.ui.garden

import android.opengl.Matrix
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// ===========================================================================
// Jardinier Zen — RUSH : maillages et textures du jardin d'été (fin d'après-midi).
// La haie taillée (mur sculpté + cartes de feuillage), la plate-bande fleurie et
// sa bordure de pierres, la pelouse tondue, les arbres derrière la haie, les
// pousses (tiges courbes), la pastille d'alerte, et le jardinier en volume
// (corps, tête, chapeau de paille, bras, sécateur). Tout est calculé une fois,
// hors du thread GL ; les feuilles, fleurs, nid et abeilles viennent de SliceAssets.
// ===========================================================================

internal class RushAssets {
    companion object {
        private var cache = java.lang.ref.SoftReference<RushAssets>(null)
        /** Décor du Rush, gardé tant que la mémoire le permet (le menu et la partie le partagent : pas de second calcul). */
        @Synchronized fun obtain(a: SliceAssets): RushAssets {
            cache.get()?.let { return it }
            return RushAssets().also { it.build(a); cache = java.lang.ref.SoftReference(it) }
        }
        const val HEDGE_W = 19f
        /** Rayon de l'arrondi du sommet de la haie. */
        const val HEDGE_RT = 0.55f
        private const val HEDGE_DOWN = 5.7f
        private const val HEDGE_DEPTH = 0.36f
        // ---- tiges : maillage de longueur 1 (y), courbé ; deux épaisseurs (rayon / longueur)
        const val BEND_X = 0.15f; const val BEND_Z = 0.05f
        val STEM_RHO = floatArrayOf(0.035f, 0.065f)
        private const val STEM_TAPER = 0.55f
        const val STEM_BACK = 0.25f
        fun stemX(t: Float) = if (t <= 0f) 0f else BEND_X * 4f * t * (1f - t)
        fun stemZ(t: Float) = if (t <= 0f) 0f else BEND_Z * 4f * t * (1f - t)
        fun stemSlope(t: Float) = if (t <= 0f) 0f else BEND_X * 4f * (1f - 2f * t)
        fun stemR(cls: Int, t: Float) = STEM_RHO[cls] * (1f - STEM_TAPER * t.coerceIn(0f, 1f))
        // ---- jardinier (unité = sa taille, pieds en 0, il regarde vers +z)
        const val G_NECK = 0.50f
        const val G_HEAD_CY = 0.185f; const val G_HEAD_RX = 0.212f; const val G_HEAD_RY = 0.198f; const val G_HEAD_RZ = 0.200f
        const val G_HAT_Y = 0.300f
        const val G_SHOULDER_X = 0.165f; const val G_SHOULDER_Y = 0.49f
        const val G_ARM = 0.15f
        const val SUN_AZ = -10f; const val SUN_EL = 15f
        // ---- arbres du fond : profondeur, bas et hauteur de la bande visible au-dessus de la haie (cadrage de référence)
        const val TREE_Z = -17.6f; const val TREE_LOW = 8.16f; const val TREE_BAND = 3.3f

        /** Surface du visage en (x, y) (repère de la tête, origine au cou) : out = [z, lacet°, tangage°] de la normale. */
        fun headSurf(x: Float, y: Float, out: FloatArray) {
            val qx = x / G_HEAD_RX; val qy = (y - G_HEAD_CY) / G_HEAD_RY
            val z = G_HEAD_RZ * sqrt((1f - qx * qx - qy * qy).coerceAtLeast(0.02f))
            val nx = x / (G_HEAD_RX * G_HEAD_RX); val ny = (y - G_HEAD_CY) / (G_HEAD_RY * G_HEAD_RY); val nz = z / (G_HEAD_RZ * G_HEAD_RZ)
            val l = sqrt(nx * nx + ny * ny + nz * nz)
            out[0] = z
            out[1] = Math.toDegrees(atan2(nx.toDouble(), nz.toDouble())).toFloat()
            out[2] = -Math.toDegrees(asin((ny / l).toDouble())).toFloat()
        }
    }

    lateinit var tHedge: STex; lateinit var tSky: STex
    lateinit var hedge: SMesh; lateinit var hedgeCards: SMesh
    lateinit var lawn: SMesh; lateinit var soil: SMesh; lateinit var stones: SMesh; lateinit var grass: SMesh
    lateinit var bedFlowers: SMesh; lateinit var bedLeaves: SMesh
    lateinit var blobs: SMesh; lateinit var cards: SMesh
    /** Tiges : [épaisseur * 2 + (1 si courbée vers +x)]. */
    val stems = arrayOfNulls<SMesh>(4)
    lateinit var capDisc: SMesh; lateinit var warn: SMesh; lateinit var goldBloom: SMesh
    // jardinier
    lateinit var gLegs: SMesh; lateinit var gTorso: SMesh; lateinit var gHead: SMesh; lateinit var gHat: SMesh; lateinit var gHatBand: SMesh
    lateinit var gArm: SMesh; lateinit var gHand: SMesh; lateinit var gShearA: SMesh; lateinit var gShearB: SMesh
    lateinit var gEye: SMesh; lateinit var gEyeArc: SMesh; lateinit var gEyeSqueeze: SMesh; lateinit var gSclera: SMesh; lateinit var gBrow: SMesh
    lateinit var gMouthSmile: SMesh; lateinit var gMouthOpen: SMesh; lateinit var gMouthO: SMesh

    fun build(a: SliceAssets) {
        tHedge = hedgeTex()
        // ciel d'été : bleu franc, horizon clair et chaud, cumulus crème
        tSky = ZenTex.sky(SUN_AZ, SUN_EL, floatArrayOf(0.74f, 0.88f, 0.99f), floatArrayOf(0.36f, 0.64f, 0.97f), floatArrayOf(0.16f, 0.42f, 0.88f),
            floatArrayOf(0.60f, 0.40f, 0.12f), 0.9f, floatArrayOf(1.0f, 0.98f, 0.90f), floatArrayOf(0.74f, 0.80f, 0.94f), 0.36f, 211)
        buildHedge()
        buildGround()
        buildBed()
        buildTrees(a)
        buildShootParts()
        buildGardener()
    }

    // ---------------------------------------------------------------- haie
    /** Petites feuilles de buis serrées, en nuances de gris (la couleur vient des sommets). Se raccorde dans les deux sens. */
    private fun hedgeTex(): STex {
        val n = 256
        val sh = FloatArray(n * n) { 0.30f }
        val rnd = Random(3)
        for (k in 0 until 1500) {
            val cx = rnd.nextFloat(); val cy = rnd.nextFloat(); val ang = rnd.nextFloat() * TAU
            val len = 0.050f + rnd.nextFloat() * 0.030f; val wid = len * (0.50f + rnd.nextFloat() * 0.14f)
            val shade = 0.58f + rnd.nextFloat() * 0.42f
            val ca = cos(ang); val sa = sin(ang)
            val rad = ((len / 2f + 0.01f) * n).toInt()
            val px0 = (cx * n).toInt(); val py0 = (cy * n).toInt()
            for (dy in -rad..rad) for (dx in -rad..rad) {
                val fx = dx.toFloat() / n; val fy = dy.toFloat() / n
                val along = (fx * ca + fy * sa) / (len / 2f); val across = (-fx * sa + fy * ca) / (wid / 2f)
                if (abs(along) > 1f) continue
                val prof = sqrt(1f - along * along) * (1f - 0.3f * along)
                val e = abs(across) / max(prof, 0.01f)
                if (e > 1f) continue
                val mid = if (abs(across) < 0.14f) 1.10f else 1f
                val side = if (across > 0f) 1.05f else 0.93f
                val rim = 1f - 0.35f * sstep(0.72f, 1f, e)
                val x = ((px0 + dx) % n + n) % n; val y = ((py0 + dy) % n + n) % n
                sh[y * n + x] = (shade * mid * side * rim).coerceAtMost(1f)
            }
        }
        val px = IntArray(n * n)
        for (i in 0 until n * n) { val c = (sh[i] * 255f + 0.5f).toInt().coerceIn(0, 255); px[i] = (255 shl 24) or (c shl 16) or (c shl 8) or c }
        return STex.of(n, n, px, true)
    }

    private fun hash(i: Int, j: Int, k: Int): Float = SN.hash(i, j, k)
    /** Coussins de buis : calottes sur une grille décalée, 0 = creux, 1 = sommet. */
    private fun cushion(x: Float, s: Float): Float {
        val c = 0.62f
        val gi = floor(x / c).toInt(); val gj = floor(s / c).toInt()
        var best = 0f
        for (i in gi - 1..gi + 1) for (j in gj - 1..gj + 1) {
            val ccx = (i + 0.5f + (hash(i, j, 1) - 0.5f) * 0.55f) * c; val ccy = (j + 0.5f + (hash(i, j, 2) - 0.5f) * 0.55f) * c
            val rad = c * (0.62f + 0.22f * hash(i, j, 3)); val amp = 0.66f + 0.34f * hash(i, j, 4)
            val d2 = ((x - ccx) * (x - ccx) + (s - ccy) * (s - ccy)) / (rad * rad)
            if (d2 < 1f) best = max(best, amp * sqrt(1f - d2))
        }
        return best
    }
    private fun hedgeBu(x: Float, s: Float): Float {
        val big = SN.fbm(x * 0.50f + 3f, s * 0.50f + 9f, 3, 41)
        val fine = SN.fbm(x * 3.3f, s * 3.3f, 2, 43)
        return (0.46f * cushion(x, s) + 0.44f * sstep(0.28f, 0.72f, big) + 0.14f * fine).coerceIn(0f, 1f)
    }
    /**
     * Point de la haie : [s] = abscisse le long du profil (négatif = mur, 0 = début de l'arrondi du sommet), repère
     * dont l'origine est au SOMMET de la face avant (la scène translate le maillage à la hauteur de la haie).
     * out = [x, y, z, 0, ny, nz, relief].
     */
    private fun hedgePoint(x: Float, s: Float, out: FloatArray) {
        val rt = HEDGE_RT; val arc = rt * PI.toFloat() / 2f
        val y: Float; val zb: Float; val ny: Float; val nz: Float
        if (s <= 0f) { y = -rt + s; zb = 0f; ny = 0f; nz = 1f }
        else if (s <= arc) { val a = s / rt; y = -rt + rt * sin(a); zb = -rt * (1f - cos(a)); ny = sin(a); nz = cos(a) }
        else { y = 0f; zb = -rt - (s - arc); ny = 1f; nz = 0f }
        val bu = hedgeBu(x, s); val d = HEDGE_DEPTH * (bu - 1f)
        out[0] = x; out[1] = y + ny * d; out[2] = zb + nz * d; out[3] = 0f; out[4] = ny; out[5] = nz; out[6] = bu
    }
    private fun hedgeColor(x: Float, s: Float, bu: Float, out: FloatArray, o: Int, gain: Float) {
        val t = bu.pow(1.15f)
        val hue = SN.fbm(x * 0.8f + 11f, s * 0.8f, 3, 57)          // jeunes pousses plus jaunes, par plaques
        val yl = sstep(0.55f, 0.80f, hue) * 0.30f
        var r = mixf(0.09f, 0.27f, t); var g = mixf(0.22f, 0.55f, t); var bl = mixf(0.12f, 0.19f, t)
        r = mixf(r, r * 1.30f + 0.04f, yl); g = mixf(g, g * 1.08f, yl); bl = mixf(bl, bl * 0.75f, yl)
        val v = (0.90f + 0.20f * SN.vn(x * 9f, s * 9f, 59)) * gain
        out[o] = r * v; out[o + 1] = g * v; out[o + 2] = bl * v; out[o + 3] = 0.34f + 0.66f * t
    }

    private fun buildHedge() {
        val b = MB()
        val step = 0.115f; val arc = HEDGE_RT * PI.toFloat() / 2f
        val s0 = -HEDGE_DOWN; val s1 = arc + 0.6f
        val cols = (HEDGE_W / step).toInt() + 1; val rows = ((s1 - s0) / step).toInt() + 1
        val p = FloatArray(rows * cols * 3); val uv = FloatArray(rows * cols * 2); val ref = FloatArray(rows * cols * 3); val cl = FloatArray(rows * cols * 4)
        val o = FloatArray(7)
        for (i in 0 until rows) for (j in 0 until cols) {
            val x = -HEDGE_W / 2f + j * HEDGE_W / (cols - 1); val s = s0 + i * (s1 - s0) / (rows - 1)
            hedgePoint(x, s, o)
            val k = i * cols + j
            p[k * 3] = o[0]; p[k * 3 + 1] = o[1]; p[k * 3 + 2] = o[2]; ref[k * 3 + 1] = o[4]; ref[k * 3 + 2] = o[5]
            uv[k * 2] = x / 0.75f; uv[k * 2 + 1] = -s / 0.75f
            hedgeColor(x, s, o[6], cl, k * 4, 1f)
        }
        b.grid(rows, cols, p, uv, ref, cl, false)
        hedge = b.build()

        // cartes de feuillage posées sur le relief : elles suivent la normale du mur (volume) et donnent une silhouette de feuilles
        b.clear()
        val rnd = Random(7); var made = 0
        val e = 0.07f; val o1 = FloatArray(7); val o2 = FloatArray(7); val c4 = FloatArray(4)
        while (made < 4700) {
            val x = (rnd.nextFloat() - 0.5f) * (HEDGE_W - 0.3f); val s = s0 + 0.3f + rnd.nextFloat() * (arc + 0.30f - s0 - 0.3f)
            hedgePoint(x, s, o)
            if (rnd.nextFloat() > 0.34f + 0.66f * o[6]) continue
            hedgePoint(x + e, s, o1); hedgePoint(x, s + e, o2)
            val ux = o1[0] - o[0]; val uy = o1[1] - o[1]; val uz = o1[2] - o[2]
            val vx = o2[0] - o[0]; val vy = o2[1] - o[1]; val vz = o2[2] - o[2]
            var nx = uy * vz - uz * vy; var ny = uz * vx - ux * vz; var nz = ux * vy - uy * vx
            val nl = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-6f); nx /= nl; ny /= nl; nz /= nl
            if (nx * o[3] + ny * o[4] + nz * o[5] < 0f) { nx = -nx; ny = -ny; nz = -nz }
            // la carte regarde surtout la caméra, inclinée par le relief
            var fx = nx * 0.55f; var fy = ny * 0.55f + 0.12f; var fz = nz * 0.55f + 0.75f
            val fl = sqrt(fx * fx + fy * fy + fz * fz); fx /= fl; fy /= fl; fz /= fl
            var tx = fz; var tz = -fx
            val tl = sqrt(tx * tx + tz * tz).coerceAtLeast(1e-4f); tx /= tl; tz /= tl
            val wx = fy * tz; val wy = fz * tx - fx * tz; val wz = -fy * tx
            val a = rnd.nextFloat() * TAU; val ca = cos(a); val sa = sin(a)
            val sz = 0.115f + rnd.nextFloat() * 0.085f
            val ax = (tx * ca + wx * sa) * sz; val ay = (wy * sa) * sz; val az = (tz * ca + wz * sa) * sz
            val bx = (-tx * sa + wx * ca) * sz; val by = (wy * ca) * sz; val bz = (-tz * sa + wz * ca) * sz
            hedgeColor(x, s, o[6], c4, 0, 0.98f + rnd.nextFloat() * 0.18f)
            b.col(c4[0], c4[1], c4[2], c4[3])
            val lift = 0.02f + rnd.nextFloat() * 0.06f
            var qx = nx + fx * 0.5f; var qy = ny + fy * 0.5f; var qz = nz + fz * 0.5f
            val ql = sqrt(qx * qx + qy * qy + qz * qz); qx /= ql; qy /= ql; qz /= ql
            b.card(o[0] + nx * lift, o[1] + ny * lift, o[2] + nz * lift, ax, ay, az, bx, by, bz, qx, qy, qz)
            made++
        }
        hedgeCards = b.build()
    }

    // ---------------------------------------------------------------- sol
    private fun buildGround() {
        val b = MB()
        // pelouse tondue : bandes claires / foncées perpendiculaires à la haie, ombre au pied de la bordure
        ZenDecor.terrain(b, 44, 20, 3.9f, 3.4f, 8.5f, 3f, 0.75f, { _, _ -> 0f }) { x, z ->
            val stripe = sstep(-0.25f, 0.25f, sin(x * 3.6f)) * 2f - 1f
            val n = SN.fbm(x * 1.3f + 4f, z * 1.3f, 3, 71)
            val k = (0.94f + 0.14f * n) * (1f + 0.055f * stripe)
            val ao = 0.62f + 0.38f * sstep(1.0f, 1.55f, z)
            b.col(0.40f * k, 0.66f * k, 0.21f * k, ao)
        }
        lawn = b.build()

        // plate-bande : terre sombre légèrement bombée
        b.clear()
        run {
            val cols = 72; val rows = 9
            val p = FloatArray(rows * cols * 3); val uv = FloatArray(rows * cols * 2); val ref = FloatArray(rows * cols * 3); val cl = FloatArray(rows * cols * 4)
            for (i in 0 until rows) for (j in 0 until cols) {
                val x = -9.6f + 19.2f * j / (cols - 1f); val t = i / (rows - 1f); val z = -0.30f + 1.38f * t
                val k = i * cols + j
                p[k * 3] = x; p[k * 3 + 1] = 0.015f + 0.075f * sin(PI.toFloat() * t.pow(0.8f)) + 0.02f * (SN.fbm(x * 3f, z * 3f, 2, 73) - 0.5f); p[k * 3 + 2] = z
                ref[k * 3 + 1] = 1f
                uv[k * 2] = x * 1.4f; uv[k * 2 + 1] = z * 1.4f
                val n = 0.85f + 0.3f * SN.fbm(x * 2.2f, z * 2.2f, 3, 75)
                cl[k * 4] = 0.40f * n; cl[k * 4 + 1] = 0.28f * n; cl[k * 4 + 2] = 0.19f * n; cl[k * 4 + 3] = 0.30f + 0.70f * sstep(0.0f, 0.55f, z)
            }
            b.grid(rows, cols, p, uv, ref, cl, false)
        }
        soil = b.build()

        // bordure de pierres arrondies
        b.clear()
        run {
            val rnd = Random(19)
            var x = -9.5f; var k = 0
            while (x < 9.5f) {
                val w = 0.12f + rnd.nextFloat() * 0.085f
                val tone = 0.80f + rnd.nextFloat() * 0.26f; val warm = rnd.nextFloat() * 0.08f
                val h = 0.062f + rnd.nextFloat() * 0.04f
                b.blob(x + w, 0.045f, 1.06f + (rnd.nextFloat() - 0.5f) * 0.06f, w, h, 0.095f + rnd.nextFloat() * 0.04f, 300 + k, 0.13f, 6, 9, flatBottom = -0.5f) { _, ny, _, n ->
                    val v = tone * (0.86f + 0.22f * n)
                    b.col((0.84f + warm) * v, 0.80f * v, (0.74f - warm) * v, 0.50f + 0.50f * sstep(-0.5f, 0.5f, ny)) }
                x += w * 1.9f + 0.015f; k++
            }
        }
        stones = b.build()

        // herbe : touffes le long de la bordure, quelques brins plus hauts sur la pelouse
        b.clear()
        run {
            val rnd = Random(23)
            for (q in 0 until 1500) {
                val edge = q < 950
                val x = (rnd.nextFloat() - 0.5f) * 18.5f
                val z = if (edge) 1.16f + rnd.nextFloat() * rnd.nextFloat() * 0.40f else 1.3f + rnd.nextFloat() * 2.2f
                val h = if (edge) 0.07f + rnd.nextFloat() * 0.10f else 0.045f + rnd.nextFloat() * 0.06f
                ZenDecor.blade(b, x, 0f, z, h, 0.010f + rnd.nextFloat() * 0.008f, rnd.nextFloat() * TAU, 0.2f + rnd.nextFloat() * 0.5f,
                    0.42f, 0.70f, 0.22f, 0.95f + rnd.nextFloat() * 0.25f)
            }
            // pâquerettes éparses sur la pelouse
            for (q in 0 until 46) {
                val x = (rnd.nextFloat() - 0.5f) * 17f; val z = 1.45f + rnd.nextFloat() * 1.7f
                ZenDecor.daisy(b, x, 0.035f, z, rnd.nextFloat() * 360f, 1.25f, 1.22f, 1.12f, 0.034f)
                b.col(1.3f, 0.95f, 0.2f, 1f)
                b.blob(x, 0.04f, z, 0.011f, 0.007f, 0.011f, 5, 0f, 3, 5, u0 = 0.5f)
            }
        }
        grass = b.build()
    }

    // ---------------------------------------------------------------- plate-bande fleurie
    /** Fleur ouverte (face vers +y) : [n] pétales creusés de la couleur [inner] (cœur) à [outer] (bord), cœur [core]. */
    private fun petalFlower(b: MB, rad: Float, n: Int, wk: Float, cup: Float, inner: FloatArray, outer: FloatArray, core: FloatArray) {
        val rows = 5; val cols = 4
        val p = FloatArray(rows * cols * 3); val uv = FloatArray(rows * cols * 2); val ref = FloatArray(rows * cols * 3); val cl = FloatArray(rows * cols * 4)
        for (pI in 0 until n) {
            b.push(); b.rotate(pI * 360f / n, 0f, 1f, 0f)
            for (i in 0 until rows) {
                val t = i / (rows - 1f)
                val w = sin(PI.toFloat() * (0.12f + 0.88f * t).pow(0.7f)) * wk * rad * (1f - 0.15f * t)
                for (j in 0 until cols) {
                    val s = j / (cols - 1f) * 2f - 1f
                    val k = i * cols + j
                    p[k * 3] = (0.10f + 0.9f * t) * rad; p[k * 3 + 1] = cup * t * t * rad + abs(s) * 0.06f * rad; p[k * 3 + 2] = s * w
                    ref[k * 3] = 0f; ref[k * 3 + 1] = 1f; ref[k * 3 + 2] = 0f
                    uv[k * 2] = 0.5f; uv[k * 2 + 1] = 0.95f
                    val c = sstep(0f, 0.7f, t)
                    cl[k * 4] = mixf(inner[0], outer[0], c); cl[k * 4 + 1] = mixf(inner[1], outer[1], c); cl[k * 4 + 2] = mixf(inner[2], outer[2], c); cl[k * 4 + 3] = mixf(0.7f, 1f, t)
                }
            }
            b.grid(rows, cols, p, uv, ref, cl, false)
            b.pop()
        }
        b.col(core[0], core[1], core[2])
        b.blob(0f, 0.30f * rad, 0f, 0.24f * rad, 0.16f * rad, 0.24f * rad, 3, 0.12f, 4, 7, u0 = 0.5f)
    }

    private fun buildBed() {
        val fb = MB(); val lb = MB()
        val rnd = Random(31)
        val white = floatArrayOf(1.12f, 1.10f, 1.02f); val cream = floatArrayOf(1.05f, 0.97f, 0.78f)
        val pinkI = floatArrayOf(1.05f, 0.50f, 0.70f); val pinkO = floatArrayOf(1.10f, 0.84f, 0.92f)
        val yelI = floatArrayOf(1.15f, 0.74f, 0.12f); val yelO = floatArrayOf(1.18f, 1.0f, 0.30f)
        val redI = floatArrayOf(0.95f, 0.22f, 0.16f); val redO = floatArrayOf(1.16f, 0.50f, 0.30f)
        val vioI = floatArrayOf(0.50f, 0.36f, 0.95f); val vioO = floatArrayOf(0.80f, 0.68f, 1.12f)
        val gold = floatArrayOf(1.25f, 0.90f, 0.18f); val brown = floatArrayOf(0.50f, 0.32f, 0.14f)
        var x = -8.6f
        var q = 0
        while (x < 8.6f) {
            val row = q % 2
            val z = (if (row == 0) 0.44f else 0.80f) + (rnd.nextFloat() - 0.5f) * 0.16f
            val kind = (SN.hash(q / 3, 7, 5) * 6f).toInt().coerceIn(0, 5)      // par petits massifs de trois
            val h = (if (kind == 5) 0.34f else 0.20f) + rnd.nextFloat() * 0.16f + (if (row == 0) 0.10f else 0f)
            val lx = (rnd.nextFloat() - 0.5f) * 0.08f
            // feuilles à la base
            val nl = 4 + rnd.nextInt(3)
            for (k in 0 until nl) {
                lb.push(); lb.translate(x, 0.07f, z); lb.rotate(k * 360f / nl + rnd.nextFloat() * 40f, 0f, 1f, 0f); lb.rotate(38f + rnd.nextFloat() * 34f, 1f, 0f, 0f)
                val sh = 0.80f + rnd.nextFloat() * 0.30f
                lb.col(0.70f * sh, 0.95f * sh, 0.55f * sh, 0.75f)
                lb.leaf(0.15f + rnd.nextFloat() * 0.09f, 0.045f + rnd.nextFloat() * 0.015f, 0.3f, 0.35f)
                lb.pop()
            }
            fb.col(0.34f, 0.56f, 0.22f, 0.8f)
            fb.tube(x, 0.05f, z, x + lx, h, z + 0.03f, 0.011f, 0.008f, 5, rows = 3, bendX = lx * 0.5f)
            if (kind == 5) {
                // épi de lavande : grains violets empilés
                for (k in 0 until 7) {
                    val t = k / 6f; val yy = h - 0.15f + t * 0.17f
                    val v = 0.85f + rnd.nextFloat() * 0.3f
                    fb.col(0.56f * v, 0.42f * v, 1.0f * v, 0.8f + 0.2f * t)
                    fb.blob(x + lx + (rnd.nextFloat() - 0.5f) * 0.016f, yy, z + 0.03f + (rnd.nextFloat() - 0.5f) * 0.016f, 0.022f * (1.1f - 0.5f * t), 0.02f, 0.022f * (1.1f - 0.5f * t), 40 + k, 0.1f, 4, 6, u0 = 0.5f)
                }
            } else {
                fb.push(); fb.translate(x + lx, h, z + 0.03f); fb.rotate((rnd.nextFloat() - 0.5f) * 50f, 0f, 1f, 0f); fb.rotate(42f + rnd.nextFloat() * 22f, 1f, 0f, 0f)
                fb.rotate(rnd.nextFloat() * 72f, 0f, 1f, 0f)
                val rad = 0.085f + rnd.nextFloat() * 0.03f
                when (kind) {
                    0 -> petalFlower(fb, rad, 9, 0.25f, 0.12f, cream, white, gold)
                    1 -> petalFlower(fb, rad, 5, 0.44f, 0.30f, pinkI, pinkO, gold)
                    2 -> petalFlower(fb, rad * 0.95f, 6, 0.38f, 0.22f, yelI, yelO, brown)
                    3 -> petalFlower(fb, rad, 5, 0.46f, 0.45f, redI, redO, gold)
                    else -> petalFlower(fb, rad * 0.9f, 5, 0.44f, 0.25f, vioI, vioO, gold)
                }
                fb.pop()
            }
            x += 0.21f + rnd.nextFloat() * 0.13f; q++
        }
        bedFlowers = fb.build(); bedLeaves = lb.build()
    }

    // ---------------------------------------------------------------- arbres derrière la haie
    /** Arbre rond du fond : quelques boules qui se chevauchent, habillées de petites cartes de feuillage. */
    private fun roundTree(a: SliceAssets, bb: MB, cb: MB, x: Float, top: Float, z: Float, r: Float, dark: FloatArray, bright: FloatArray, seed: Int) {
        val rnd = Random(seed)
        val n = 7
        for (k in 0 until n) {
            val ang = rnd.nextFloat() * TAU; val d = if (k == 0) 0f else 0.35f + rnd.nextFloat() * 0.5f
            val br = r * (if (k == 0) 0.74f else 0.44f + rnd.nextFloat() * 0.20f)
            val bx = x + cos(ang) * r * d; val bz = z + sin(ang) * r * d * 0.5f
            val by = top - br * 0.8f - (if (k == 0) 0f else rnd.nextFloat() * r * 0.85f)
            val hk = ((by - (top - r * 1.4f)) / (r * 1.4f)).coerceIn(0f, 1f)
            bb.blob(bx, by, bz, br, br * 0.84f, br * 0.8f, seed * 31 + k, 0.20f, 7, 11) { _, ny, _, nn ->
                val t = (0.5f + 0.5f * ny) * 0.6f + hk * 0.4f
                bb.col(mixf(dark[0], bright[0], t) * (0.88f + 0.24f * nn), mixf(dark[1], bright[1], t) * (0.88f + 0.24f * nn), mixf(dark[2], bright[2], t), 0.45f + 0.55f * sstep(-0.7f, 0.6f, ny)) }
            val tk = 0.55f + hk * 0.35f
            val tint = floatArrayOf(mixf(dark[0], bright[0], tk) * 1.08f, mixf(dark[1], bright[1], tk) * 1.08f, mixf(dark[2], bright[2], tk))
            a.foliageCards(cb, bx, by, bz, br * 1.0f, br * 0.84f, br * 0.80f, 60, br * 0.24f, br * 0.38f, seed * 53 + k, tint, 0.22f)
        }
    }

    /**
     * Les arbres ne dépassent de la haie que par leur cime. Ils sont bâtis pour le cadrage de référence (bande visible
     * de y = [TREE_LOW] à TREE_LOW + [TREE_BAND] à la profondeur [TREE_Z]) ; la scène les met à l'échelle selon l'écran.
     */
    private fun buildTrees(a: SliceAssets) {
        val bb = MB(); val cb = MB()
        val d1 = floatArrayOf(0.09f, 0.24f, 0.13f); val b1 = floatArrayOf(0.30f, 0.56f, 0.20f)
        val d2 = floatArrayOf(0.12f, 0.27f, 0.11f); val b2 = floatArrayOf(0.42f, 0.62f, 0.20f)
        val d3 = floatArrayOf(0.08f, 0.22f, 0.15f); val b3 = floatArrayOf(0.24f, 0.50f, 0.24f)
        val rnd = Random(47)
        var x = -33f; var k = 0
        while (x < 33f) {
            // cimes de hauteurs variées, avec des trouées de ciel ; le centre reste dégagé (le soleil y descend)
            val centre = abs(x) < 2.6f
            val r = if (centre) 1.5f else 2.0f + rnd.nextFloat() * 1.2f
            val h = TREE_LOW + (if (centre) 0.55f else 1.0f + rnd.nextFloat() * 1.35f) * (TREE_BAND / 3.3f)
            val z = TREE_Z + (rnd.nextFloat() - 0.5f) * 5f
            val pal = k % 3
            if (!centre && k % 5 == 3) {
                // peuplier : une colonne élancée qui rythme la ligne des arbres
                val top = TREE_LOW + TREE_BAND * (0.80f + rnd.nextFloat() * 0.12f)
                for (j in 0 until 7) {
                    val t = j / 6f; val y = top - 0.5f - (1f - t) * 5.2f; val rr = 0.95f * (1f - 0.62f * t * t) + 0.12f
                    bb.blob(x + (SN.hash(k, j, 9) - 0.5f) * 0.25f, y, z, rr, 1.0f, rr * 0.9f, 500 + k * 10 + j, 0.2f, 7, 10) { _, ny, _, nn ->
                        bb.col(0.13f * (0.85f + 0.3f * nn), 0.32f + 0.08f * ny, 0.15f, 0.45f + 0.55f * sstep(-0.7f, 0.6f, ny)) }
                    a.foliageCards(cb, x, y, z, rr, 1.0f, rr * 0.9f, 34, 0.24f, 0.38f, 600 + k * 10 + j, floatArrayOf(0.24f, 0.48f, 0.20f), 0.2f)
                }
                x += 2.6f + rnd.nextFloat() * 1.4f
            } else {
                roundTree(a, bb, cb, x, h, z, r, if (pal == 0) d1 else if (pal == 1) d2 else d3, if (pal == 0) b1 else if (pal == 1) b2 else b3, 400 + k)
                x += r * (1.35f + rnd.nextFloat() * 0.75f)
            }
            k++
        }
        blobs = bb.build(); cards = cb.build()
    }

    // ---------------------------------------------------------------- pousses
    private fun buildShootParts() {
        val b = MB()
        for (cls in 0..1) for (side in 0..1) {
            b.clear()
            val sg = if (side == 1) 1f else -1f
            val rows = 16; val cols = 9
            val p = FloatArray(rows * cols * 3); val uv = FloatArray(rows * cols * 2); val ref = FloatArray(rows * cols * 3); val cl = FloatArray(rows * cols * 4)
            for (i in 0 until rows) {
                // de la base enfouie dans la haie (t < 0) à la pointe arrondie
                val t = if (i == rows - 1) 1.012f else -STEM_BACK + (1f + STEM_BACK) * i / (rows - 2f)
                val tc = t.coerceAtMost(1f)
                val cx = sg * stemX(tc); val cz = stemZ(tc)
                val sl = sg * stemSlope(tc)
                val il = 1f / sqrt(1f + sl * sl)
                val rr = if (i == rows - 1) 0f else stemR(cls, tc) * (if (i == rows - 2) 0.75f else 1f)
                for (j in 0 until cols) {
                    val th = j / (cols - 1f) * TAU; val c = cos(th); val s = sin(th)
                    val k = i * cols + j
                    // anneau perpendiculaire à la tangente (dans le plan x-y) et à z
                    val nx = c * il; val ny = -c * sl * il; val nz = s
                    p[k * 3] = cx + nx * rr; p[k * 3 + 1] = t + ny * rr; p[k * 3 + 2] = cz + nz * rr
                    if (rr == 0f) { ref[k * 3] = sl * il; ref[k * 3 + 1] = il; ref[k * 3 + 2] = 0f } else { ref[k * 3] = nx; ref[k * 3 + 1] = ny; ref[k * 3 + 2] = nz }
                    uv[k * 2] = j / (cols - 1f); uv[k * 2 + 1] = t
                    val v = 0.92f + 0.14f * tc
                    cl[k * 4] = v; cl[k * 4 + 1] = v; cl[k * 4 + 2] = v * (1f - 0.1f * tc); cl[k * 4 + 3] = 0.50f + 0.50f * sstep(-0.05f, 0.30f, t)
                }
            }
            b.grid(rows, cols, p, uv, ref, cl, true)
            stems[cls * 2 + side] = b.build()
        }
        // face de coupe (disque, normale +y)
        b.clear()
        run {
            b.col(1f, 1f, 1f, 1f)
            val c = b.vtx(0f, 0f, 0f, 0f, 1f, 0f, 0.5f, 0.95f)
            val first = b.nv
            for (i in 0..12) {
                val a = i / 12f * TAU
                b.col(0.78f, 0.78f, 0.78f, 1f)
                b.vtx(cos(a), 0f, sin(a), 0f, 1f, 0f, 0.5f, 0.95f)
            }
            for (i in 0 until 12) b.tri(c, first + i, first + i + 1)
        }
        capDisc = b.build()

        // pastille d'alerte (face vers +z, rayon 1) : jeton blanc, cœur rouge bombé, point d'exclamation en relief
        b.clear()
        run {
            b.push(); b.rotate(90f, 1f, 0f, 0f)
            b.col(1.25f, 1.22f, 1.15f, 1f)
            b.lathe(floatArrayOf(-0.16f, -0.16f, -0.10f, 0.02f, 0.10f, 0.12f), floatArrayOf(0f, 0.90f, 1.0f, 1.0f, 0.93f, 0f), 28)
            b.lathe(floatArrayOf(0.10f, 0.13f, 0.19f, 0.22f, 0.23f), floatArrayOf(0.80f, 0.79f, 0.62f, 0.32f, 0f), 28,
                color = { _, v -> b.col(mixf(0.86f, 1.28f, v), mixf(0.10f, 0.26f, v), mixf(0.10f, 0.20f, v), 1f) })
            b.pop()
            b.col(1.5f, 1.5f, 1.45f, 1f)
            b.tube(0f, -0.10f, 0.24f, 0f, 0.44f, 0.26f, 0.105f, 0.135f, 10, rows = 3)
            b.blob(0f, 0.44f, 0.26f, 0.135f, 0.135f, 0.07f, 3, 0f, 5, 10, u0 = 0.5f)
            b.blob(0f, -0.10f, 0.24f, 0.105f, 0.105f, 0.06f, 3, 0f, 5, 10, u0 = 0.5f)
            b.blob(0f, -0.42f, 0.24f, 0.13f, 0.13f, 0.08f, 3, 0f, 5, 10, u0 = 0.5f)
        }
        warn = b.build()

        // fleur dorée (face vers +z) : deux couronnes de pétales décalées
        b.clear()
        run {
            val gi = floatArrayOf(1.35f, 0.85f, 0.10f); val go = floatArrayOf(1.55f, 1.25f, 0.35f); val core = floatArrayOf(1.6f, 1.05f, 0.2f)
            b.push(); b.rotate(90f, 1f, 0f, 0f)
            petalFlower(b, 0.22f, 7, 0.34f, 0.10f, gi, go, core)
            b.rotate(25f, 0f, 1f, 0f); b.translate(0f, 0.012f, 0f)
            petalFlower(b, 0.15f, 7, 0.36f, 0.35f, go, floatArrayOf(1.7f, 1.5f, 0.6f), core)
            b.pop()
        }
        goldBloom = b.build()
    }

    // ---------------------------------------------------------------- jardinier
    private fun capsule(b: MB, len: Float, r: Float, seg: Int = 10) {
        val n = 5
        val ys = FloatArray(n * 2); val rs = FloatArray(n * 2)
        for (i in 0 until n) {
            val ph = i / (n - 1f) * PI.toFloat() / 2f
            ys[i] = -cos(ph) * r; rs[i] = sin(ph) * r
            ys[n + i] = len + sin(ph) * r; rs[n + i] = cos(ph) * r
        }
        rs[0] = 0f; rs[n * 2 - 1] = 0f
        b.lathe(ys, rs, seg)
    }
    /** Tube le long d'une ligne brisée du plan z = 0 (yeux rieurs, sourcils, bouche) ; bouts arrondis. */
    private fun planarTube(b: MB, xs: FloatArray, ys: FloatArray, r: Float, seg: Int = 6) {
        val n = xs.size; val rows = n + 2; val cols = seg + 1
        val p = FloatArray(rows * cols * 3); val uv = FloatArray(rows * cols * 2); val ref = FloatArray(rows * cols * 3)
        for (i in 0 until rows) {
            val k = (i - 1).coerceIn(0, n - 1)
            val k0 = max(0, k - 1); val k1 = min(n - 1, k + 1)
            var tx = xs[k1] - xs[k0]; var ty = ys[k1] - ys[k0]
            val tl = sqrt(tx * tx + ty * ty).coerceAtLeast(1e-6f); tx /= tl; ty /= tl
            val end = if (i == 0) -1f else if (i == rows - 1) 1f else 0f
            val rr = if (end != 0f) 0f else r
            for (j in 0 until cols) {
                val th = j.toFloat() / seg * TAU; val c = cos(th); val s = sin(th)
                val q = i * cols + j
                p[q * 3] = xs[k] + end * tx * r * 0.7f - ty * c * rr; p[q * 3 + 1] = ys[k] + end * ty * r * 0.7f + tx * c * rr; p[q * 3 + 2] = s * rr
                if (end != 0f) { ref[q * 3] = end * tx; ref[q * 3 + 1] = end * ty; ref[q * 3 + 2] = 0f } else { ref[q * 3] = -ty * c; ref[q * 3 + 1] = tx * c; ref[q * 3 + 2] = s }
                uv[q * 2] = 0.5f; uv[q * 2 + 1] = 0.95f
            }
        }
        b.grid(rows, cols, p, uv, ref, null, true)
    }
    /** Anneau (tore) dans le plan x-y. */
    private fun torus(b: MB, cx: Float, cy: Float, bigR: Float, r: Float, segR: Int = 16, segT: Int = 7) {
        val rows = segR + 1; val cols = segT + 1
        val p = FloatArray(rows * cols * 3); val uv = FloatArray(rows * cols * 2); val ref = FloatArray(rows * cols * 3)
        for (i in 0 until rows) {
            val a = i.toFloat() / segR * TAU
            for (j in 0 until cols) {
                val th = j.toFloat() / segT * TAU
                val q = i * cols + j
                val rad = bigR + cos(th) * r
                p[q * 3] = cx + cos(a) * rad; p[q * 3 + 1] = cy + sin(a) * rad; p[q * 3 + 2] = sin(th) * r
                ref[q * 3] = cos(a) * cos(th); ref[q * 3 + 1] = sin(a) * cos(th); ref[q * 3 + 2] = sin(th)
                uv[q * 2] = 0.5f; uv[q * 2 + 1] = 0.95f
            }
        }
        b.grid(rows, cols, p, uv, ref, null, true)
    }
    /** Rayon de la chemise à la hauteur [y] (pour poser la bavette et les boutons dessus). */
    private val shirtY = floatArrayOf(0.33f, 0.37f, 0.42f, 0.47f, 0.505f, 0.53f, 0.548f, 0.556f)
    private val shirtR = floatArrayOf(0.170f, 0.174f, 0.168f, 0.150f, 0.122f, 0.092f, 0.055f, 0f)
    private fun shirtRad(y: Float): Float {
        for (i in 0 until shirtY.size - 1) if (y <= shirtY[i + 1]) { val t = ((y - shirtY[i]) / (shirtY[i + 1] - shirtY[i])).coerceIn(0f, 1f); return mixf(shirtR[i], shirtR[i + 1], t) }
        return 0f
    }
    /** Pièce cousue sur le torse : angle [-phi, phi] autour de l'avant (+z), de y0 à y1, à [off] de la chemise ; coins arrondis. */
    private fun patch(b: MB, phi: Float, y0: Float, y1: Float, off: Float, round: Float) {
        val rows = 7; val cols = 9
        val p = FloatArray(rows * cols * 3); val uv = FloatArray(rows * cols * 2); val ref = FloatArray(rows * cols * 3)
        for (i in 0 until rows) {
            val t = i / (rows - 1f); val y = mixf(y0, y1, t)
            // coins du haut arrondis : la pièce se resserre sur la dernière rangée
            val narrow = 1f - round * sstep(0.7f, 1f, t).pow(2f)
            for (j in 0 until cols) {
                val s = j / (cols - 1f) * 2f - 1f
                val a = s * phi * narrow
                val r = shirtRad(y) + off * (1f - 0.5f * abs(s).pow(4f))
                val k = i * cols + j
                p[k * 3] = sin(a) * r; p[k * 3 + 1] = y; p[k * 3 + 2] = cos(a) * r
                ref[k * 3] = sin(a); ref[k * 3 + 1] = 0.15f; ref[k * 3 + 2] = cos(a)
                uv[k * 2] = 0.5f; uv[k * 2 + 1] = 0.95f
            }
        }
        b.grid(rows, cols, p, uv, ref, null, false)
    }

    private fun buildGardener() {
        val b = MB()
        val denim = floatArrayOf(0.30f, 0.52f, 0.78f); val denimLt = floatArrayOf(0.47f, 0.68f, 0.90f); val denimSh = floatArrayOf(0.23f, 0.42f, 0.66f)
        val skin = floatArrayOf(0.90f, 0.67f, 0.52f); val skinSh = floatArrayOf(0.84f, 0.54f, 0.42f)
        val hair = floatArrayOf(0.50f, 0.30f, 0.17f)
        val shirt = floatArrayOf(1.0f, 0.96f, 0.90f)
        val ink = floatArrayOf(0.17f, 0.14f, 0.25f)

        // ---- jambes et bottes (fixes au sol)
        b.clear()
        for (s in -1..1 step 2) {
            val sx = s.toFloat()
            b.tube(sx * 0.092f, 0.275f, 0f, sx * 0.100f, 0.085f, 0.004f, 0.076f, 0.071f, 12, rows = 3,
                color = { t -> b.col(denim[0] * (0.86f + 0.14f * t), denim[1] * (0.86f + 0.14f * t), denim[2] * (0.88f + 0.12f * t), 0.7f + 0.3f * t) })
            b.col(denimLt[0], denimLt[1], denimLt[2], 0.9f)
            b.push(); b.translate(sx * 0.100f, 0f, 0.004f)      // revers du pantalon (révolution autour de y, décalée sous la jambe)
            b.lathe(floatArrayOf(0.072f, 0.070f, 0.084f, 0.104f, 0.110f), floatArrayOf(0.060f, 0.080f, 0.083f, 0.082f, 0.070f), 12)
            b.pop()
            b.blob(sx * 0.106f, 0.052f, 0.040f, 0.084f, 0.056f, 0.128f, 61, 0.02f, 8, 12, flatBottom = -0.7f, u0 = 0.5f) { _, ny, nz, _ ->
                val k = 0.84f + 0.22f * sstep(-0.2f, 0.9f, ny) + 0.06f * nz
                b.col(0.56f * k, 0.36f * k, 0.23f * k, 0.6f + 0.4f * sstep(-0.6f, 0.4f, ny)) }
            b.col(0.30f, 0.19f, 0.12f, 0.7f)
            b.blob(sx * 0.106f, 0.016f, 0.042f, 0.090f, 0.019f, 0.135f, 63, 0f, 5, 12, u0 = 0.5f)
        }
        gLegs = b.build()

        // ---- torse : chemise, culotte de la salopette, bavette, poche, bretelles, boutons
        b.clear()
        b.lathe(shirtY, shirtR, 26, color = { _, v -> b.col(shirt[0], shirt[1] * (0.97f + 0.03f * v), shirt[2] * (0.94f + 0.06f * v), 0.80f + 0.20f * v) })
        b.lathe(floatArrayOf(0.200f, 0.212f, 0.250f, 0.300f, 0.350f, 0.385f, 0.398f, 0.402f), floatArrayOf(0f, 0.108f, 0.160f, 0.178f, 0.181f, 0.179f, 0.177f, 0.171f), 26,
            color = { _, v -> val k = 0.84f + 0.16f * v; b.col(denim[0] * k, denim[1] * k, denim[2] * k, 0.72f + 0.28f * v) })
        b.col(denim[0], denim[1], denim[2], 1f); patch(b, 0.60f, 0.385f, 0.500f, 0.009f, 0.28f)
        b.col(denimLt[0], denimLt[1], denimLt[2], 1f); patch(b, 0.27f, 0.412f, 0.462f, 0.015f, 0.0f)
        b.col(denimSh[0], denimSh[1], denimSh[2], 1f); patch(b, 0.27f, 0.462f, 0.468f, 0.017f, 0.0f)
        for (s in -1..1 step 2) {
            val sx = s.toFloat()
            val a = sx * 0.50f; val r0 = shirtRad(0.492f) + 0.010f
            val fx = sin(a) * r0; val fz = cos(a) * r0
            // bretelle : du coin de la bavette, par-dessus l'épaule, jusqu'au dos
            b.col(denim[0], denim[1], denim[2], 1f)
            b.tube(fx, 0.488f, fz, sx * 0.080f, 0.538f, 0.010f, 0.021f, 0.021f, 7, rows = 4, bendZ = 0.022f)
            b.tube(sx * 0.080f, 0.538f, 0.010f, sx * 0.085f, 0.400f, -0.165f, 0.021f, 0.021f, 7, rows = 5, bendZ = -0.050f)
            b.col(1.25f, 0.92f, 0.28f, 1f)
            b.blob(fx, 0.486f, fz + 0.012f, 0.017f, 0.017f, 0.010f, 65, 0f, 5, 8, u0 = 0.5f)
        }
        gTorso = b.build()

        // ---- tête (origine au cou) : crâne, oreilles, cheveux, mèches, nez, pommettes
        b.clear()
        b.blob(0f, G_HEAD_CY, 0f, G_HEAD_RX, G_HEAD_RY, G_HEAD_RZ, 67, 0f, 16, 24, u0 = 0.5f) { _, ny, nz, _ ->
            val shade = 1f - 0.30f * sstep(0.30f, 0.80f, ny)            // ombre du chapeau sur le front
            val warm = 1f - 0.05f * sstep(0.2f, -0.8f, ny)
            b.col(skin[0] * warm, skin[1] * warm * (0.97f + 0.03f * nz), skin[2] * warm, shade) }
        val hs = FloatArray(3)
        for (s in -1..1 step 2) {
            val sx = s.toFloat()
            b.col(skin[0], skin[1] * 0.96f, skin[2] * 0.94f, 0.9f)
            b.blob(sx * 0.208f, G_HEAD_CY - 0.012f, 0.0f, 0.034f, 0.042f, 0.028f, 69, 0f, 6, 8, u0 = 0.5f)
            b.col(skinSh[0], skinSh[1], skinSh[2], 0.9f)
            b.blob(sx * 0.222f, G_HEAD_CY - 0.012f, 0.012f, 0.016f, 0.024f, 0.012f, 69, 0f, 5, 6, u0 = 0.5f)
            // touffe de cheveux devant l'oreille
            b.col(hair[0], hair[1], hair[2], 0.9f)
            b.blob(sx * 0.196f, G_HEAD_CY + 0.045f, 0.072f, 0.038f, 0.072f, 0.050f, 71 + s, 0.18f, 6, 8, u0 = 0.5f)
            // pommette rose
            headSurf(sx * 0.128f, G_HEAD_CY - 0.078f, hs)
            b.push(); b.translate(sx * 0.128f, G_HEAD_CY - 0.078f, hs[0] - 0.006f); b.rotate(hs[1], 0f, 1f, 0f); b.rotate(hs[2], 1f, 0f, 0f)
            b.col(1.06f, 0.60f, 0.62f, 1f)
            b.blob(0f, 0f, 0f, 0.040f, 0.026f, 0.010f, 73, 0f, 5, 10, u0 = 0.5f)
            b.pop()
        }
        // calotte de cheveux (dos et dessus du crâne), mèches sur le front qui dépassent du chapeau
        b.blob(0f, G_HEAD_CY + 0.018f, -0.030f, 0.224f, 0.205f, 0.204f, 75, 0.03f, 12, 18, u0 = 0.5f) { _, ny, _, n ->
            val k = 0.86f + 0.26f * n; b.col(hair[0] * k, hair[1] * k, hair[2] * k, 0.55f + 0.45f * sstep(-0.8f, 0.2f, ny)) }
        val fr = floatArrayOf(-0.105f, 0.108f, -0.045f, 0.118f, 0.030f, 0.120f, 0.098f, 0.110f)
        for (k in 0 until 4) {
            val fx = fr[k * 2]; val fy = G_HEAD_CY + fr[k * 2 + 1]
            headSurf(fx, fy, hs)
            b.push(); b.translate(fx, fy, hs[0] - 0.008f); b.rotate(hs[1], 0f, 1f, 0f); b.rotate(hs[2], 1f, 0f, 0f); b.rotate((k - 1.5f) * 14f, 0f, 0f, 1f)
            val kk = 0.95f + 0.12f * (k % 2)
            b.col(hair[0] * kk, hair[1] * kk, hair[2] * kk, 0.8f)
            b.blob(0f, 0f, 0f, 0.046f, 0.040f, 0.020f, 77 + k, 0.1f, 5, 8, u0 = 0.5f)
            b.pop()
        }
        headSurf(0f, G_HEAD_CY - 0.060f, hs)
        b.col(skinSh[0] * 1.02f, skinSh[1], skinSh[2], 1f)
        b.blob(0f, G_HEAD_CY - 0.060f, hs[0] + 0.004f, 0.022f, 0.018f, 0.020f, 79, 0f, 5, 8, u0 = 0.5f)
        gHead = b.build()

        // ---- chapeau de paille (origine au centre de la base de la calotte)
        b.clear()
        b.lathe(floatArrayOf(0.004f, -0.014f, -0.024f, -0.020f, -0.006f, 0.010f, 0.020f), floatArrayOf(0.180f, 0.250f, 0.306f, 0.320f, 0.292f, 0.240f, 0.196f), 36,
            disp = { u, v -> 1f + 0.030f * sin(u * TAU * 3f + 0.6f) * sstep(0.1f, 0.5f, v) },
            color = { u, v -> val under = 1f - sstep(0.38f, 0.52f, v)
                val k = 0.92f + 0.10f * sin(u * TAU * 3f + 0.6f)
                b.col(mixf(1.0f, 0.80f, under) * k, mixf(1.0f, 0.78f, under) * k, mixf(1.0f, 0.74f, under) * k, mixf(1f, 0.55f, under)) }, vMax = 1.2f)
        b.lathe(floatArrayOf(0.010f, 0.060f, 0.115f, 0.160f, 0.186f, 0.198f, 0.200f), floatArrayOf(0.205f, 0.210f, 0.198f, 0.160f, 0.108f, 0.050f, 0f), 30,
            color = { _, v -> b.col(1f, 1f, 1f, 0.82f + 0.18f * v) }, vMax = 1.4f)
        gHat = b.build()
        b.clear()
        b.lathe(floatArrayOf(0.018f, 0.016f, 0.036f, 0.060f, 0.064f), floatArrayOf(0.205f, 0.219f, 0.221f, 0.219f, 0.207f), 30,
            color = { _, v -> b.col(0.92f, 0.34f - 0.04f * v, 0.24f, 0.85f + 0.15f * v) })
        // nœud du ruban sur le côté
        b.col(0.84f, 0.28f, 0.20f, 1f)
        b.blob(0.205f, 0.040f, 0.075f, 0.030f, 0.034f, 0.030f, 81, 0.05f, 5, 8, u0 = 0.5f)
        b.blob(0.225f, 0.008f, 0.095f, 0.018f, 0.040f, 0.022f, 83, 0.05f, 5, 8, u0 = 0.5f)
        gHatBand = b.build()

        // ---- bras (gélule le long de +y), main gantée
        b.clear()
        b.col(shirt[0], shirt[1], shirt[2] * 0.97f, 0.95f)
        capsule(b, G_ARM, 0.043f, 12)
        gArm = b.build()
        b.clear()
        b.blob(0f, 0f, 0f, 0.058f, 0.056f, 0.056f, 85, 0f, 8, 12, u0 = 0.5f) { _, ny, _, _ -> b.col(0.98f, 0.76f, 0.27f, 0.78f + 0.22f * sstep(-0.6f, 0.4f, ny)) }
        b.col(0.86f, 0.60f, 0.18f, 1f)
        b.lathe(floatArrayOf(-0.060f, -0.064f, -0.040f, -0.034f), floatArrayOf(0.036f, 0.050f, 0.052f, 0.040f), 12)
        gHand = b.build()

        // ---- sécateur : deux moitiés (lame d'acier, poignée rouge avec anneau), pivot à l'origine, pointes vers +x
        for (half in 0..1) {
            b.clear()
            if (half == 1) Matrix.scaleM(b.m, 0, 1f, -1f, 1f)
            val dz = if (half == 0) 0.005f else -0.003f
            run {
                val rows = 9; val cols = 3
                val p = FloatArray(rows * cols * 3); val uv = FloatArray(rows * cols * 2); val ref = FloatArray(rows * cols * 3); val cl = FloatArray(rows * cols * 4)
                for (i in 0 until rows) {
                    val t = i / (rows - 1f)
                    val x = -0.020f + 0.215f * t
                    val yTop = 0.010f - 0.008f * t
                    val yBot = -0.034f * (1f - t).pow(0.65f) * (0.35f + 0.65f * sstep(0f, 0.18f, t)) - 0.003f * (1f - t)
                    for (j in 0 until cols) {
                        val s = j / (cols - 1f)
                        val k = i * cols + j
                        p[k * 3] = x; p[k * 3 + 1] = mixf(yBot, yTop, s); p[k * 3 + 2] = dz + (if (j == 1) 0.006f else 0f)
                        ref[k * 3 + 2] = 1f
                        uv[k * 2] = 0.5f; uv[k * 2 + 1] = 0.95f
                        val v = if (j == 2) 1.12f else if (j == 1) 0.96f else 0.80f
                        cl[k * 4] = 0.66f * v; cl[k * 4 + 1] = 0.72f * v; cl[k * 4 + 2] = 0.80f * v; cl[k * 4 + 3] = 1f
                    }
                }
                b.grid(rows, cols, p, uv, ref, cl, false)
            }
            b.col(0.93f, 0.27f, 0.18f, 1f)
            b.tube(-0.010f, 0.006f, dz, -0.120f, 0.038f, dz, 0.015f, 0.013f, 8, rows = 3)
            torus(b, -0.150f, 0.047f, 0.033f, 0.011f)
            if (half == 0) { b.col(0.62f, 0.68f, 0.74f, 1f); b.blob(0f, 0f, 0.012f, 0.017f, 0.017f, 0.010f, 87, 0f, 5, 8, u0 = 0.5f) }
            if (half == 0) gShearA = b.build() else gShearB = b.build()
        }

        // ---- visage : yeux (ouverts, rieurs, serrés), blanc de l'œil, sourcil, bouches
        b.clear()
        b.col(ink[0], ink[1], ink[2], 1f)
        b.blob(0f, 0f, 0f, 0.033f, 0.045f, 0.011f, 89, 0f, 8, 14, u0 = 0.5f)
        b.col(1.9f, 1.9f, 1.9f, 1f)
        b.blob(-0.010f, 0.016f, 0.010f, 0.012f, 0.012f, 0.005f, 91, 0f, 5, 8, u0 = 0.5f)
        b.blob(0.011f, -0.015f, 0.010f, 0.006f, 0.006f, 0.003f, 91, 0f, 4, 6, u0 = 0.5f)
        gEye = b.build()
        b.clear()
        b.col(ink[0], ink[1], ink[2], 1f)
        run { val n = 9; val xs = FloatArray(n); val ys = FloatArray(n)
            for (i in 0 until n) { val s = i / (n - 1f) * 2f - 1f; xs[i] = s * 0.036f; ys[i] = 0.026f * (1f - s * s) - 0.010f }
            planarTube(b, xs, ys, 0.0095f) }
        gEyeArc = b.build()
        b.clear()
        b.col(ink[0], ink[1], ink[2], 1f)
        planarTube(b, floatArrayOf(-0.028f, 0.018f, -0.028f), floatArrayOf(0.024f, 0f, -0.024f), 0.009f)
        gEyeSqueeze = b.build()
        b.clear()
        b.col(1.45f, 1.45f, 1.45f, 1f)
        b.blob(0f, 0f, 0f, 0.046f, 0.054f, 0.007f, 93, 0f, 8, 14, u0 = 0.5f)
        gSclera = b.build()
        b.clear()
        b.col(hair[0] * 0.92f, hair[1] * 0.90f, hair[2] * 0.90f, 1f)
        run { val n = 5; val xs = FloatArray(n); val ys = FloatArray(n)
            for (i in 0 until n) { val s = i / (n - 1f) * 2f - 1f; xs[i] = s * 0.036f; ys[i] = 0.009f * (1f - s * s) }
            planarTube(b, xs, ys, 0.0070f) }
        gBrow = b.build()
        b.clear()
        b.col(0.42f, 0.13f, 0.17f, 1f)
        run { val n = 9; val xs = FloatArray(n); val ys = FloatArray(n)
            for (i in 0 until n) { val s = i / (n - 1f) * 2f - 1f; xs[i] = s * 0.055f; ys[i] = -0.030f * (1f - s * s) + 0.010f }
            planarTube(b, xs, ys, 0.0075f) }
        gMouthSmile = b.build()
        b.clear()
        b.push(); b.rotate(180f, 0f, 0f, 1f)
        b.col(0.50f, 0.12f, 0.17f, 1f)
        b.blob(0f, 0f, 0f, 0.062f, 0.050f, 0.008f, 95, 0f, 8, 14, flatBottom = -0.08f, u0 = 0.5f)
        b.pop()
        b.col(1.08f, 0.50f, 0.56f, 1f)
        b.blob(0f, -0.034f, 0.005f, 0.030f, 0.013f, 0.006f, 97, 0f, 5, 10, u0 = 0.5f)
        b.col(1.5f, 1.5f, 1.45f, 1f)
        b.blob(0f, -0.006f, 0.005f, 0.036f, 0.007f, 0.005f, 97, 0f, 4, 10, u0 = 0.5f)
        gMouthOpen = b.build()
        b.clear()
        b.col(0.50f, 0.12f, 0.17f, 1f)
        b.blob(0f, 0f, 0f, 0.030f, 0.040f, 0.008f, 99, 0f, 8, 14, u0 = 0.5f)
        gMouthO = b.build()
    }
}
