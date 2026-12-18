package com.goodbrainrot.app.ui.garden

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// ===========================================================================
// Jardinier Zen — TRANCHE : tous les maillages et textures du mode, calculés
// une fois hors du thread GL (fil d'arrière-plan au lancement de la partie).
//  • objets coupables : branche feuillue, branche fleurie, bûche, bambou, nid,
//    abeille, six fruits (pomme, orange, citron, poire, pastèque, fraise) ;
//  • leurs profils (pour la face de coupe) ;
//  • le jardin zen au soleil couchant : pelouse, gravier ratissé et rochers,
//    étang, lanterne de pierre, érables, ginkgo, pin taillé, bambouseraie,
//    coussins d'azalées, herbe, collines et montagnes dans la brume.
// ===========================================================================

internal class SliceAssets {
    companion object {
        // profils (rangée de la texture de profil) et types d'intérieur (shader de coupe)
        const val P_BRANCH = 0; const val P_LOG = 1; const val P_BAMBOO = 2; const val P_APPLE = 3; const val P_ORANGE = 4
        const val P_LEMON = 5; const val P_PEAR = 6; const val P_MELON = 7; const val P_STRAW = 8; const val P_HIVE = 9
        const val C_WOOD = 0f; const val C_BAMBOO = 1f; const val C_APPLE = 2f; const val C_PEAR = 3f; const val C_ORANGE = 4f
        const val C_LEMON = 5f; const val C_MELON = 6f; const val C_STRAW = 7f; const val C_HIVE = 8f
        /** Rochers du gravier (x, z, rayon au sol) : le shader du gravier trace des cercles autour. */
        val ROCKS = floatArrayOf(-3.3f, -6.3f, 0.95f, 2.7f, -8.6f, 1.25f, -9.2f, -9.4f, 0.85f, 8.4f, -5.2f, 1.0f, 15.5f, -8.6f, 1.3f)
        val SUN_AZ = Math.toRadians(-13.0).toFloat(); val SUN_EL = Math.toRadians(9.5).toFloat()

        // jardin gardé d'une partie à l'autre (référence souple : rendu à la mémoire si le système en manque)
        private var cache = java.lang.ref.SoftReference<SliceAssets>(null)
        /** Le jardin prêt à dessiner : celui de la partie précédente, sinon un neuf (fil d'arrière-plan). */
        @Synchronized fun obtain(): SliceAssets {
            cache.get()?.let { return it }
            val a = SliceAssets(); a.build()
            cache = java.lang.ref.SoftReference(a)
            return a
        }
    }

    // ---- objets
    lateinit var branch: SMesh; lateinit var log: SMesh; lateinit var bamboo: SMesh; lateinit var hive: SMesh
    lateinit var leafCluster: SMesh; lateinit var leafPair: SMesh; lateinit var blossom: SMesh; lateinit var bambooLeaves: SMesh
    lateinit var beeBody: SMesh; lateinit var wingL: SMesh; lateinit var wingR: SMesh
    val fruit = arrayOfNulls<SMesh>(6); val fruitTop = arrayOfNulls<SMesh>(6)
    /** Par fruit : y min / y max du profil (repère maillage), rayon englobant, rangée de profil, intérieur. */
    val fruitYMin = FloatArray(6); val fruitYMax = FloatArray(6); val fruitBound = FloatArray(6)
    val fruitProf = intArrayOf(P_APPLE, P_ORANGE, P_LEMON, P_PEAR, P_MELON, P_STRAW)
    val fruitCap = floatArrayOf(C_APPLE, C_ORANGE, C_LEMON, C_PEAR, C_MELON, C_STRAW)
    /** Rayon des fruits dans le monde (m) — au moins la taille des anciens fruits dessinés. */
    val fruitR = floatArrayOf(0.44f, 0.43f, 0.41f, 0.45f, 0.46f, 0.43f)
    lateinit var capQuad: SMesh; lateinit var dome: SMesh

    // ---- décor
    lateinit var terrain: SMesh; lateinit var gravel: SMesh; lateinit var water: SMesh; lateinit var stone: SMesh; lateinit var wood: SMesh
    lateinit var grove: SMesh; lateinit var blobs: SMesh; lateinit var cards: SMesh; lateinit var needles: SMesh; lateinit var grass: SMesh; lateinit var far: SMesh

    // ---- textures
    lateinit var tWhite: STex; lateinit var tBark: STex; lateinit var tBamboo: STex; lateinit var tLeaf: STex; lateinit var tStraw: STex
    val tFruit = arrayOfNulls<STex>(6)
    lateinit var tStone: STex; lateinit var tNoise: STex; lateinit var tGrass: STex; lateinit var tFoliage: STex; lateinit var tNeedle: STex
    lateinit var tProfile: STex; lateinit var tSky: STex; lateinit var tAtlas: STex

    private val prof = arrayOfNulls<FloatArray>(16)

    /** Calcule tout ; les textures (indépendantes) en parallèle sur les cœurs disponibles. */
    fun build() {
        val pool = java.util.concurrent.Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors().coerceIn(2, 6))
        try {
            fun tex(f: () -> STex) = pool.submit(java.util.concurrent.Callable { f() })
            val jobs = listOf(tex { SliceTex.sky(SUN_AZ, SUN_EL) }, tex { SliceTex.atlas() }, tex { SliceTex.melon() }, tex { SliceTex.strawberry() },
                tex { SliceTex.apple() }, tex { SliceTex.orange() }, tex { SliceTex.lemon() }, tex { SliceTex.pear() },
                tex { SliceTex.bark() }, tex { SliceTex.bamboo() }, tex { SliceTex.leaf() }, tex { SliceTex.straw() },
                tex { SliceTex.stone() }, tex { SliceTex.noise() }, tex { SliceTex.grass() },
                tex { SliceTex.foliage(7, false) }, tex { SliceTex.foliage(9, true) }, tex { SliceTex.white() })
            // pendant ce temps, les maillages sur ce fil-ci
            buildObjects()
            tProfile = SliceTex.profile(prof)
            buildDecor()
            tSky = jobs[0].get(); tAtlas = jobs[1].get(); tFruit[4] = jobs[2].get(); tFruit[5] = jobs[3].get()
            tFruit[0] = jobs[4].get(); tFruit[1] = jobs[5].get(); tFruit[2] = jobs[6].get(); tFruit[3] = jobs[7].get()
            tBark = jobs[8].get(); tBamboo = jobs[9].get(); tLeaf = jobs[10].get(); tStraw = jobs[11].get()
            tStone = jobs[12].get(); tNoise = jobs[13].get(); tGrass = jobs[14].get()
            tFoliage = jobs[15].get(); tNeedle = jobs[16].get(); tWhite = jobs[17].get()
        } finally { pool.shutdown() }
    }

    /** Rayon du profil (ys croissants pas obligatoires) échantillonné sur 128 points entre [y0] et [y1] (enveloppe max). */
    private fun sampleProfile(ys: FloatArray, rs: FloatArray, y0: Float, y1: Float): FloatArray {
        val out = FloatArray(128)
        for (k in 0 until 128) {
            val y = y0 + (y1 - y0) * k / 127f
            var best = 0f
            for (i in 0 until ys.size - 1) {
                val a = ys[i]; val b = ys[i + 1]
                if ((y - a) * (y - b) <= 0f) {
                    val t = if (abs(b - a) < 1e-6f) 0.5f else (y - a) / (b - a)
                    best = max(best, rs[i] + (rs[i + 1] - rs[i]) * t)
                }
            }
            out[k] = best
        }
        return out
    }

    // =====================================================================================================  objets
    private fun buildObjects() {
        val b = MB()
        // ---- branche : tronc effilé à l'écorce sillonnée (repère : y 0..1, rayon 1, mis à l'échelle à l'affichage)
        run {
            val n = 18; val ys = FloatArray(n) { it / (n - 1f) }; val rs = FloatArray(n) { 1f - 0.36f * ys[it] }
            b.clear(); b.col(1f, 1f, 1f, 1f)
            b.lathe(ys, rs, 14, disp = { u, v -> 1f + 0.05f * (SN.fbm(u * 6f, v * 5f, 2, 3, 6, 5) - 0.5f) * 2f - 0.035f * abs(sin((u * 7f + SN.vn(u * 3f, v * 4f, 5, 3, 4) * 0.6f) * PI.toFloat())) },
                color = { _, v -> b.col(1f - 0.12f * v, 1f - 0.08f * v, 1f, 1f) })
            branch = b.build(); prof[P_BRANCH] = sampleProfile(ys, rs, 0f, 1f)
        }
        run {
            val n = 12; val ys = FloatArray(n) { it / (n - 1f) }; val rs = FloatArray(n) { 1f + 0.03f * sin(ys[it] * 9f) }
            b.clear()
            b.lathe(ys, rs, 18, disp = { u, v -> 1f - 0.07f * abs(sin((u * 9f + SN.vn(u * 3f, v * 3f, 7, 3, 3) * 0.8f) * PI.toFloat())) + 0.03f * (SN.fbm(u * 8f, v * 4f, 2, 9, 8, 4) - 0.5f) })
            log = b.build(); prof[P_LOG] = sampleProfile(ys, FloatArray(n) { rs[it] * 0.93f }, 0f, 1f)
        }
        run {
            val n = 24; val ys = FloatArray(n) { it / (n - 1f) }; val rs = FloatArray(n) { 1f }
            b.clear()
            b.lathe(ys, rs, 14)
            bamboo = b.build(); prof[P_BAMBOO] = sampleProfile(ys, rs, 0f, 1f)
        }
        // ---- nid suspendu (cloche de paille torsadée), repère maillage y -1 (fond) .. 0 (attache)
        run {
            val n = 44; val ys = FloatArray(n); val rs = FloatArray(n)
            for (i in 0 until n) {
                val t = i / (n - 1f)
                ys[i] = -1f + t
                val dome = when {
                    t < 0.02f -> 0f
                    t < 0.06f -> mixf(0.45f, 0.72f, (t - 0.02f) / 0.04f)
                    else -> 0.86f * sqrt((1f - ((t - 0.30f) / 0.72f).pow(2f)).coerceAtLeast(0f)).coerceAtLeast(if (t > 0.97f) 0f else 0.08f)
                }
                rs[i] = if (t >= 0.999f) 0f else dome * (1f + 0.07f * abs(sin(t * PI.toFloat() * 8f)))
            }
            b.clear()
            b.lathe(ys, rs, 20, color = { u, v ->
                val ent = exp(-((u - 0.25f) * (u - 0.25f)) / 0.004f - ((v - 0.14f) * (v - 0.14f)) / 0.003f)
                val groove = 0.82f + 0.18f * abs(sin(v * PI.toFloat() * 8f))
                b.col(groove * (1f - ent * 0.9f), groove * (1f - ent * 0.92f), groove * (1f - ent * 0.95f), 1f - ent * 0.5f)
            })
            hive = b.build(); prof[P_HIVE] = sampleProfile(ys, rs, -1f, 0f)
        }
        // ---- bouquet de feuilles au bout d'une branche (mètres ; origine = bout, axe +y)
        run {
            b.clear()
            b.col(0.55f, 0.42f, 0.30f); b.tube(0f, -0.04f, 0f, 0f, 0.10f, 0.01f, 0.018f, 0.008f, 6)
            val rnd = Random(5)
            for (k in 0 until 7) {
                b.push()
                b.rotate(k * 52f + rnd.nextFloat() * 20f, 0f, 1f, 0f)
                b.rotate(28f + rnd.nextFloat() * 40f + (if (k == 0) -25f else 0f), 1f, 0f, 0f)
                b.translate(0f, 0.04f, 0f)
                val sh = 0.85f + rnd.nextFloat() * 0.3f
                b.col(0.78f * sh, 1.0f * sh, 0.62f * sh)
                b.leaf(0.30f + rnd.nextFloat() * 0.08f, 0.12f, 0.32f, 0.22f)
                b.pop()
            }
            leafCluster = b.build()
        }
        run {
            b.clear()
            for (s in 0..1) {
                b.push(); b.rotate(s * 180f, 0f, 1f, 0f); b.rotate(55f, 0f, 0f, 1f)
                b.col(0.80f, 1f, 0.62f); b.leaf(0.26f, 0.10f, 0.3f, 0.25f)
                b.pop()
            }
            leafPair = b.build()
        }
        // ---- branche fleurie : trois fleurs à cinq pétales roses et deux feuilles
        run {
            b.clear()
            val rnd = Random(11)
            for (k in 0 until 3) {
                b.push()
                b.rotate(k * 120f + 20f, 0f, 1f, 0f); b.rotate(if (k == 0) 10f else 48f, 1f, 0f, 0f); b.translate(0f, 0.05f + k * 0.02f, 0f)
                flower(b, 0.12f + rnd.nextFloat() * 0.03f, k)
                b.pop()
            }
            for (k in 0..1) { b.push(); b.rotate(k * 180f + 70f, 0f, 1f, 0f); b.rotate(60f, 1f, 0f, 0f); b.col(0.8f, 1f, 0.6f); b.leaf(0.24f, 0.10f, 0.3f, 0.2f); b.pop() }
            blossom = b.build()
        }
        // ---- feuilles de bambou : éventail de longues feuilles fines
        run {
            b.clear()
            b.col(0.55f, 0.48f, 0.30f); b.tube(0f, 0f, 0f, 0.06f, 0.16f, 0f, 0.012f, 0.006f, 5)
            for (k in 0 until 5) {
                b.push(); b.translate(0.05f, 0.14f, 0f); b.rotate(-60f + k * 28f, 0f, 0f, 1f); b.rotate(k * 37f, 0f, 1f, 0f)
                b.col(0.72f, 0.95f, 0.55f); b.leaf(0.36f, 0.05f, 0.2f, 0.3f, tipPow = 0.6f)
                b.pop()
            }
            bambooLeaves = b.build()
        }
        buildBee(b)
        buildFruits(b)
        // ---- quadrilatère unité (faces de coupe) et dôme du ciel
        b.clear()
        b.card(0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
        capQuad = b.build()
        b.clear()
        run {
            val n = 14; val ys = FloatArray(n); val rs = FloatArray(n)
            for (i in 0 until n) { val e = -0.35f + (PI.toFloat() / 2f + 0.35f) * i / (n - 1f); ys[i] = sin(e); rs[i] = cos(e) }
            rs[n - 1] = 0f
            b.lathe(ys, rs, 36)
            dome = b.build()
        }
    }

    /** Fleur (repère : face vers +y) : cinq pétales creusés, roses au cœur et blancs au bord, étamines dorées. */
    internal fun flower(b: MB, rad: Float, variant: Int) {
        val inner = if (variant % 2 == 0) floatArrayOf(1.0f, 0.55f, 0.70f) else floatArrayOf(1.0f, 0.70f, 0.80f)
        for (pI in 0 until 5) {
            b.push(); b.rotate(pI * 72f, 0f, 1f, 0f)
            val rows = 5; val cols = 5
            val p = FloatArray(rows * cols * 3); val uv = FloatArray(rows * cols * 2); val ref = FloatArray(rows * cols * 3); val cl = FloatArray(rows * cols * 4)
            for (i in 0 until rows) {
                val t = i / (rows - 1f)
                val w = sin(PI.toFloat() * (0.12f + 0.88f * t).pow(0.7f)) * 0.42f * rad * (1f - 0.15f * t)
                for (j in 0 until cols) {
                    val s = j / (cols - 1f) * 2f - 1f
                    val k = i * cols + j
                    p[k * 3] = (0.10f + 0.9f * t) * rad; p[k * 3 + 1] = 0.30f * t * t * rad + abs(s) * 0.06f * rad; p[k * 3 + 2] = s * w
                    ref[k * 3 + 1] = 1f
                    uv[k * 2] = 0.5f; uv[k * 2 + 1] = 0.95f
                    val c = sstep(0f, 0.7f, t)
                    cl[k * 4] = mixf(inner[0], 1.05f, c); cl[k * 4 + 1] = mixf(inner[1], 0.97f, c); cl[k * 4 + 2] = mixf(inner[2], 0.97f, c); cl[k * 4 + 3] = mixf(0.7f, 1f, t)
                }
            }
            b.grid(rows, cols, p, uv, ref, cl, false)
            b.pop()
        }
        b.col(1.1f, 0.85f, 0.30f)
        b.blob(0f, 0.035f * rad / 0.12f, 0f, 0.22f * rad, 0.14f * rad, 0.22f * rad, 3 + variant, 0.15f, 5, 8, u0 = 0.5f)
    }

    private fun buildBee(b: MB) {
        b.clear()
        // abdomen rayé (le profil +y part vers l'arrière, -z)
        b.push(); b.translate(0f, 0f, -0.15f); b.rotate(-90f, 1f, 0f, 0f)
        run {
            val n = 20; val ys = FloatArray(n); val rs = FloatArray(n)
            for (i in 0 until n) { val ph = i / (n - 1f) * PI.toFloat(); ys[i] = -cos(ph) * 0.24f; rs[i] = sin(ph) * 0.19f * (1f - 0.28f * (-cos(ph))) }
            b.lathe(ys, rs, 16, color = { u, v ->
                val band = (v * 4.2f + 0.15f) % 1f
                val black = sstep(0.42f, 0.5f, band) * (1f - sstep(0.92f, 1f, band)) + sstep(0.88f, 0.95f, v)
                val fz = 0.9f + 0.15f * SN.vn(u * 40f, v * 30f, 7, 40, 30)
                val k = black.coerceIn(0f, 1f)
                b.col(mixf(1.0f, 0.14f, k) * fz, mixf(0.78f, 0.11f, k) * fz, mixf(0.16f, 0.09f, k) * fz, 1f)
            })
        }
        b.pop()
        b.col(0.86f, 0.58f, 0.20f); b.blob(0f, 0.01f, 0.07f, 0.14f, 0.13f, 0.14f, 21, 0.1f, 8, 12, u0 = 0.5f)
        b.col(0.18f, 0.14f, 0.12f); b.blob(0f, 0.02f, 0.22f, 0.115f, 0.11f, 0.10f, 23, 0.04f, 8, 12, u0 = 0.5f)
        for (s in -1..1 step 2) {
            b.col(0.05f, 0.05f, 0.07f); b.blob(s * 0.07f, 0.05f, 0.265f, 0.058f, 0.068f, 0.05f, 25, 0.0f, 7, 10, u0 = 0.5f)
            b.col(0.95f, 0.95f, 1f); b.blob(s * 0.085f, 0.08f, 0.305f, 0.014f, 0.014f, 0.01f, 27, 0.0f, 4, 6, u0 = 0.5f)
            b.col(0.12f, 0.10f, 0.09f)
            b.tube(s * 0.035f, 0.10f, 0.28f, s * 0.11f, 0.27f, 0.36f, 0.012f, 0.009f, 5, rows = 4, bendX = s * 0.03f, bendZ = 0.04f)
            b.blob(s * 0.11f, 0.27f, 0.36f, 0.022f, 0.022f, 0.022f, 29, 0f, 4, 6, u0 = 0.5f)
            for (k in 0..2) b.tube(s * 0.06f, -0.08f, 0.12f - k * 0.07f, s * 0.15f, -0.22f, 0.10f - k * 0.10f, 0.014f, 0.008f, 4, rows = 3, bendX = s * 0.05f)
        }
        b.col(0.16f, 0.12f, 0.10f); b.tube(0f, 0.0f, -0.36f, 0f, -0.02f, -0.47f, 0.03f, 0.003f, 6)
        beeBody = b.build()
        // ailes : ellipses fines nervurées, racine à l'origine, vers +x (droite) ou -x (gauche)
        for (side in 0..1) {
            b.clear()
            val sg = if (side == 0) -1f else 1f
            val seg = 18
            b.col(0.9f, 0.95f, 1.0f, 1f)
            val c = b.vtx(sg * 0.02f, 0f, 0f, 0f, 1f, 0f, 0.5f, 0.95f)
            val first = b.nv
            for (i in 0..seg) {
                val a = i / seg.toFloat() * TAU
                val x = sg * (0.17f + cos(a) * 0.17f); val z = -0.03f + sin(a) * 0.075f - (x * sg) * 0.15f
                val vein = if (i % 3 == 0) 0.75f else 1f
                b.col(0.85f * vein, 0.92f * vein, 1.0f, 1f)
                b.vtx(x, 0.01f * sin(a * 2f), z, 0f, 1f, 0f, 0.5f, 0.95f)
            }
            for (i in 0 until seg) b.tri(c, first + i, first + i + 1)
            if (side == 0) wingL = b.build() else wingR = b.build()
        }
    }

    private fun fruitProfile(kind: Int, n: Int, ys: FloatArray, rs: FloatArray) {
        for (i in 0 until n) {
            val ph = i / (n - 1f) * PI.toFloat()
            var y: Float; var r: Float
            when (kind) {
                0 -> { r = sin(ph) * (0.97f - 0.07f * cos(ph)); y = -cos(ph) * 0.86f - 0.30f * exp(-((PI.toFloat() - ph) / 0.42f).pow(2f)) + 0.14f * exp(-(ph / 0.36f).pow(2f)) }
                1 -> { r = sin(ph); y = -cos(ph) * 0.93f }
                2 -> { r = sin(ph) * 0.80f; val e = min(ph, PI.toFloat() - ph); y = -cos(ph) * 1.0f + (if (ph < PI / 2) -1f else 1f) * 0.17f * exp(-(e / 0.30f).pow(2f)) }
                3 -> {
                    // poire : union douce d'un gros bulbe et d'un petit, échantillonnée en y
                    val y0 = -1.12f; val y1 = 0.86f
                    y = y0 + (y1 - y0) * (1f - cos(ph)) / 2f
                    val r1 = sqrt((0.80f * 0.80f - (y + 0.32f) * (y + 0.32f)).coerceAtLeast(0f))
                    val r2 = sqrt((0.46f * 0.46f - (y - 0.40f) * (y - 0.40f)).coerceAtLeast(0f))
                    val k = 0.30f; val h = (0.5f + 0.5f * (r1 - r2) / k).coerceIn(0f, 1f)
                    r = mixf(r2, r1, h) + k * h * (1f - h) * (if (r1 > 0f && r2 > 0f) 1f else 0f)
                    if (i == 0 || i == n - 1) r = 0f
                    if (i >= n - 3) y -= 0.05f
                }
                4 -> { r = sin(ph); y = -cos(ph) * 1.32f }
                else -> { r = sin(ph) * (0.42f + 0.58f * sstep(0f, 2.2f, ph)); y = -cos(ph) * (if (ph < PI / 2) 1.08f else 0.62f) }
            }
            ys[i] = y; rs[i] = if (i == 0 || i == n - 1) 0f else r
        }
    }

    private fun buildFruits(b: MB) {
        for (k in 0 until 6) {
            val n = 28; val ys = FloatArray(n); val rs = FloatArray(n)
            fruitProfile(k, n, ys, rs)
            b.clear(); b.col(1f, 1f, 1f, 1f)
            val disp: ((Float, Float) -> Float)? = when (k) {
                0 -> { u, v -> 1f + 0.022f * cos(u * TAU * 5f) * sin(v * PI.toFloat()) }
                4 -> { u, _ -> 1f + 0.008f * sin(u * TAU * 14f) }
                5 -> { u, v -> 1f + 0.012f * sin(u * TAU * 18f) * sin(v * 50f) }
                else -> null
            }
            b.lathe(ys, rs, 30, disp = disp, color = { _, v -> b.col(1f, 1f, 1f, 0.75f + 0.25f * sstep(0f, 0.35f, v)) })
            fruit[k] = b.build()
            var lo = 99f; var hi = -99f; var rm = 0f
            for (i in 0 until n) { lo = min(lo, ys[i]); hi = max(hi, ys[i]); rm = max(rm, rs[i]) }
            fruitYMin[k] = lo; fruitYMax[k] = hi; fruitBound[k] = max(rm, max(abs(lo), abs(hi))) * 1.08f
            prof[fruitProf[k]] = sampleProfile(ys, FloatArray(n) { rs[it] * 0.985f }, lo, hi)
            // queue, feuille, calice
            b.clear()
            val stem = floatArrayOf(0.36f, 0.24f, 0.12f)
            when (k) {
                0 -> { b.col(stem[0], stem[1], stem[2]); b.tube(0f, 0.50f, 0f, 0.06f, 1.02f, 0.02f, 0.045f, 0.03f, 6, rows = 4, bendX = 0.05f)
                       b.push(); b.translate(0.05f, 0.86f, 0f); b.rotate(-62f, 0f, 0f, 1f); b.rotate(20f, 0f, 1f, 0f); b.col(0.7f, 1f, 0.5f); b.leaf(0.70f, 0.24f, 0.32f, 0.25f); b.pop() }
                1 -> { for (s in 0 until 5) { b.push(); b.translate(0f, 0.92f, 0f); b.rotate(s * 72f, 0f, 1f, 0f); b.rotate(78f, 1f, 0f, 0f); b.col(0.55f, 0.75f, 0.3f); b.leaf(0.13f, 0.06f, 0.1f, 0f); b.pop() }
                       b.col(0.45f, 0.55f, 0.25f); b.tube(0f, 0.90f, 0f, 0.02f, 1.06f, 0f, 0.04f, 0.035f, 6)
                       b.push(); b.translate(0.02f, 1.02f, 0f); b.rotate(-70f, 0f, 0f, 1f); b.col(0.55f, 0.85f, 0.42f); b.leaf(0.62f, 0.22f, 0.25f, 0.2f); b.pop() }
                2 -> { b.col(0.55f, 0.62f, 0.25f); b.tube(0f, 1.10f, 0f, 0f, 1.24f, 0f, 0.06f, 0.04f, 6)
                       b.push(); b.translate(0f, 1.2f, 0f); b.rotate(-75f, 0f, 0f, 1f); b.col(0.6f, 0.92f, 0.45f); b.leaf(0.55f, 0.2f, 0.25f, 0.2f); b.pop() }
                3 -> { b.col(stem[0], stem[1], stem[2]); b.tube(0f, 0.76f, 0f, 0.10f, 1.28f, 0f, 0.05f, 0.032f, 6, rows = 5, bendX = 0.08f)
                       b.push(); b.translate(0.06f, 1.0f, 0f); b.rotate(-55f, 0f, 0f, 1f); b.rotate(-30f, 0f, 1f, 0f); b.col(0.65f, 0.95f, 0.45f); b.leaf(0.48f, 0.18f, 0.3f, 0.22f); b.pop() }
                4 -> { b.col(0.42f, 0.48f, 0.20f); b.tube(0f, 1.28f, 0f, 0.10f, 1.46f, 0.04f, 0.06f, 0.035f, 6, rows = 5, bendX = 0.08f, bendZ = -0.06f) }
                else -> {
                    for (s in 0 until 8) { b.push(); b.translate(0f, 0.58f, 0f); b.rotate(s * 45f + 10f, 0f, 1f, 0f); b.rotate(100f, 1f, 0f, 0f); b.col(0.55f, 0.95f, 0.40f); b.leaf(0.34f, 0.09f, 0.15f, -0.1f); b.pop() }
                    b.col(0.45f, 0.62f, 0.28f); b.tube(0f, 0.56f, 0f, 0.03f, 0.84f, 0f, 0.045f, 0.035f, 6)
                }
            }
            fruitTop[k] = b.build()
        }
    }

    // =====================================================================================================  décor
    /** Hauteur du terrain : plat autour du jeu, gravier en léger creux, étang, collines au loin. */
    fun groundH(x: Float, z: Float): Float {
        var h = 0f
        val pe = ((x + 1.5f) / 8.8f).let { it * it } + ((z + 18.6f) / 4.8f).let { it * it }
        if (pe < 1f) h = -0.75f * (1f - pe) - 0.05f
        if (x > -31f && x < 31f && z > -11.6f && z < -2.2f) h = -0.06f
        if (z < -12.5f || abs(x) > 34f) {
            val far = max(sstep(-38f, -85f, z), sstep(34f, 70f, abs(x)) * sstep(-10f, -30f, z))
            h += far * (1.2f + 11f * SN.fbm(x * 0.022f, z * 0.022f, 4, 151)) + sstep(-100f, -200f, z) * 8f
        }
        if (pe >= 1f && !(z < 8f && z > -12f && abs(x) < 31f)) h += 0.25f * (SN.fbm(x * 0.15f, z * 0.15f, 2, 153) - 0.5f)
        return h
    }

    private fun buildDecor() {
        val b = MB()
        val rnd = Random(2024)
        val treeSpots = floatArrayOf(-7.2f, -15.6f, 3.6f, 9.4f, -23.5f, 2.8f, 0.6f, -44f, 3.4f, -3.8f, -30f, 2.2f)
        // ---------------------------------------------------------------- terrain
        run {
            val cols = 96; val rows = 76
            val p = FloatArray(rows * cols * 3); val uv = FloatArray(rows * cols * 2); val ref = FloatArray(rows * cols * 3); val cl = FloatArray(rows * cols * 4)
            for (i in 0 until rows) {
                val t = i / (rows - 1f)
                val z = 13f - 310f * t.pow(1.8f)
                for (j in 0 until cols) {
                    val s = j / (cols - 1f) * 2f - 1f
                    val x = (if (s < 0f) -1f else 1f) * abs(s).pow(1.6f) * (45f + 440f * t.pow(1.3f))
                    val h = groundH(x, z)
                    val k = i * cols + j
                    p[k * 3] = x; p[k * 3 + 1] = h; p[k * 3 + 2] = z
                    ref[k * 3 + 1] = 1f
                    uv[k * 2] = x * 0.32f; uv[k * 2 + 1] = z * 0.32f
                    val nz = SN.fbm(x * 0.12f, z * 0.12f, 3, 161)
                    var r = mixf(0.42f, 0.56f, nz); var g = mixf(0.56f, 0.66f, nz); var bb = mixf(0.16f, 0.22f, nz)
                    // mousse plus sombre près de l'étang, collines plus froides au loin
                    val pe = ((x + 1.5f) / 8.8f).let { it * it } + ((z + 18.6f) / 4.8f).let { it * it }
                    val wet = sstep(2.2f, 1.0f, pe)
                    r = mixf(r, 0.24f, wet); g = mixf(g, 0.30f, wet); bb = mixf(bb, 0.12f, wet)
                    val farK = sstep(-30f, -120f, z)
                    r = mixf(r, 0.34f, farK); g = mixf(g, 0.44f, farK); bb = mixf(bb, 0.24f, farK)
                    var ao = 1f
                    for (q in 0 until treeSpots.size / 3) {
                        val dx = x - treeSpots[q * 3]; val dz = z - treeSpots[q * 3 + 1]
                        ao = min(ao, 0.55f + 0.45f * sstep(0.5f, treeSpots[q * 3 + 2] * 1.4f, sqrt(dx * dx + dz * dz)))
                    }
                    cl[k * 4] = r; cl[k * 4 + 1] = g; cl[k * 4 + 2] = bb; cl[k * 4 + 3] = ao
                }
            }
            b.clear(); b.grid(rows, cols, p, uv, ref, cl, false)
            terrain = b.build()
        }
        // ---------------------------------------------------------------- gravier
        run {
            val cols = 64; val rows = 14
            val p = FloatArray(rows * cols * 3); val uv = FloatArray(rows * cols * 2); val ref = FloatArray(rows * cols * 3); val cl = FloatArray(rows * cols * 4)
            for (i in 0 until rows) for (j in 0 until cols) {
                val x = -30.6f + 61.2f * j / (cols - 1f); val z = -11.5f + 9.2f * i / (rows - 1f)
                val k = i * cols + j
                p[k * 3] = x; p[k * 3 + 1] = 0f; p[k * 3 + 2] = z; ref[k * 3 + 1] = 1f
                uv[k * 2] = x * 0.9f; uv[k * 2 + 1] = z * 0.9f
                val edge = min(min(z + 11.5f, -2.3f - z), 30.6f - abs(x))
                val ao = 0.72f + 0.28f * sstep(0f, 0.6f, edge)
                cl[k * 4] = 1f; cl[k * 4 + 1] = 0.98f; cl[k * 4 + 2] = 0.95f; cl[k * 4 + 3] = ao
            }
            b.clear(); b.grid(rows, cols, p, uv, ref, cl, false)
            gravel = b.build()
        }
        // ---------------------------------------------------------------- étang (eau)
        run {
            b.clear()
            val seg = 40; val rings = 6
            val p = FloatArray((rings + 1) * (seg + 1) * 3); val uv = FloatArray((rings + 1) * (seg + 1) * 2); val ref = FloatArray((rings + 1) * (seg + 1) * 3); val cl = FloatArray((rings + 1) * (seg + 1) * 4)
            for (i in 0..rings) for (j in 0..seg) {
                val a = j / seg.toFloat() * TAU; val rr = i / rings.toFloat()
                val wob = 1f + 0.06f * sin(a * 3f + 1f) + 0.04f * sin(a * 5f)
                val k = i * (seg + 1) + j
                p[k * 3] = -1.5f + cos(a) * 8.6f * rr * wob; p[k * 3 + 1] = -0.10f; p[k * 3 + 2] = -18.6f + sin(a) * 4.6f * rr * wob
                ref[k * 3 + 1] = 1f
                cl[k * 4] = 1f; cl[k * 4 + 1] = 1f; cl[k * 4 + 2] = 1f; cl[k * 4 + 3] = sstep(1f, 0.75f, rr)
            }
            b.grid(rings + 1, seg + 1, p, uv, ref, cl, true)
            water = b.build()
        }
        // ---------------------------------------------------------------- pierres : rochers, bordures, pas japonais, lanterne
        run {
            b.clear()
            val rk = ROCKS
            for (q in 0 until rk.size / 3) {
                val x = rk[q * 3]; val z = rk[q * 3 + 1]; val rr = rk[q * 3 + 2]
                val hgt = rr * (0.55f + 0.25f * (q % 2))
                b.blob(x, hgt * 0.45f, z, rr, hgt, rr * 0.85f, 300 + q, 0.22f, 11, 15, flatBottom = -0.45f) { nx, ny, nz, n ->
                    val moss = sstep(0.35f, 0.75f, ny + (n - 0.5f) * 0.8f)
                    b.col(mixf(0.80f, 0.50f, moss), mixf(0.78f, 0.66f, moss), mixf(0.74f, 0.30f, moss), 0.7f + 0.3f * sstep(-0.6f, 0.4f, ny))
                }
                // petites pierres au pied
                for (s in 0 until 3) { val a = rnd.nextFloat() * TAU
                    b.blob(x + cos(a) * rr * 1.2f, 0.06f, z + sin(a) * rr * 1.0f, 0.18f + rnd.nextFloat() * 0.12f, 0.12f, 0.16f, 320 + q * 5 + s, 0.25f, 5, 8) { _, ny, _, _ -> b.col(0.78f, 0.76f, 0.72f, 0.6f + 0.4f * sstep(-0.5f, 0.5f, ny)) } }
            }
            // bordure du gravier (galets plats) devant et derrière
            for (row in 0..1) {
                val z = if (row == 0) -2.25f else -11.55f
                var x = -18f
                while (x < 18f) {
                    val w = 0.22f + rnd.nextFloat() * 0.14f
                    val tone = 0.62f + rnd.nextFloat() * 0.22f
                    b.blob(x + w, 0.03f, z + (rnd.nextFloat() - 0.5f) * 0.08f, w, 0.07f + rnd.nextFloat() * 0.04f, 0.16f, 400 + (x * 10).toInt() + row * 999, 0.15f, 4, 8) { _, ny, _, _ ->
                        b.col(tone, tone * 0.98f, tone * 0.93f, 0.65f + 0.35f * sstep(-0.4f, 0.6f, ny)) }
                    x += w * 2f + 0.04f
                }
            }
            // pas japonais sur la pelouse, vers le gravier
            val steps = floatArrayOf(0.55f, 6.4f, -0.25f, 5.2f, 0.45f, 4.0f, -0.35f, 2.85f, 0.35f, 1.65f, -0.3f, 0.45f, 0.3f, -0.8f, -0.1f, -1.75f)
            for (q in 0 until steps.size / 2) {
                val tone = 0.70f + rnd.nextFloat() * 0.12f
                b.blob(steps[q * 2], 0.012f, steps[q * 2 + 1], 0.42f + rnd.nextFloat() * 0.08f, 0.05f, 0.30f + rnd.nextFloat() * 0.06f, 500 + q, 0.12f, 4, 10, flatBottom = -0.2f) { _, ny, _, _ ->
                    b.col(tone, tone * 0.97f, tone * 0.92f, 0.7f + 0.3f * sstep(-0.3f, 0.8f, ny)) }
            }
            // berge de l'étang
            for (q in 0 until 46) {
                val a = q / 46f * TAU; val wob = 1f + 0.06f * sin(a * 3f + 1f) + 0.04f * sin(a * 5f)
                val x = -1.5f + cos(a) * 8.75f * wob; val z = -18.6f + sin(a) * 4.75f * wob
                val s = 0.28f + rnd.nextFloat() * 0.22f; val tone = 0.55f + rnd.nextFloat() * 0.25f
                b.blob(x, 0.02f, z, s, s * 0.55f, s * 0.8f, 600 + q, 0.25f, 5, 8, flatBottom = -0.3f) { _, ny, _, n ->
                    val moss = sstep(0.4f, 0.8f, ny + (n - 0.5f))
                    b.col(mixf(tone, 0.45f, moss), mixf(tone * 0.97f, 0.58f, moss), mixf(tone * 0.9f, 0.28f, moss), 0.6f + 0.4f * sstep(-0.4f, 0.6f, ny)) }
            }
            lantern(b, 4.9f, -13.1f)
            stone = b.build()
        }
        // ---------------------------------------------------------------- bois : troncs et branches des arbres
        b.clear()
        val blobB = MB(); val cardB = MB(); val needleB = MB()
        maple(b, blobB, cardB, -7.2f, -15.6f, 1f, floatArrayOf(0.62f, 0.06f, 0.04f), floatArrayOf(1.0f, 0.36f, 0.10f), 31)
        maple(b, blobB, cardB, 9.4f, -23.5f, 0.82f, floatArrayOf(0.85f, 0.32f, 0.05f), floatArrayOf(1.0f, 0.70f, 0.18f), 37)
        ginkgo(b, blobB, cardB, 0.6f, -44f)
        pine(b, blobB, needleB, -3.8f, -30f)
        for (q in 0 until 6) {   // érables lointains, de chaque côté
            val x = (if (q % 2 == 0) -1f else 1f) * (22f + q * 6f); val z = -34f - q * 5f
            maple(b, blobB, cardB, x, z, 1.15f, floatArrayOf(0.55f, 0.10f, 0.05f + 0.02f * q), floatArrayOf(0.95f, 0.40f + 0.06f * q, 0.12f), 41 + q)
        }
        wood = b.build()
        // ---------------------------------------------------------------- coussins d'azalées taillés (topiaire basse)
        val az = floatArrayOf(-4.7f, -1.9f, 1.15f, -6.3f, -1.1f, 0.75f, 5.3f, -2.6f, 1.3f, 6.9f, -1.4f, 0.8f, -12.5f, -2.8f, 1.5f, 12.8f, -2.6f, 1.5f,
            -3.4f, -12.4f, 0.9f, 2.2f, -13.0f, 1.0f, -10.8f, -13.4f, 1.2f, 7.6f, -12.0f, 1.1f)
        for (q in 0 until az.size / 3) {
            val x = az[q * 3]; val z = az[q * 3 + 1]; val s = az[q * 3 + 2]
            val pink = q % 3 != 1
            blobB.blob(x, s * 0.35f, z, s, s * 0.62f, s * 0.85f, 700 + q, 0.07f, 9, 14, flatBottom = -0.55f) { _, ny, _, n ->
                val k = 0.75f + 0.25f * n
                blobB.col(0.30f * k, 0.48f * k, 0.18f * k, 0.55f + 0.45f * sstep(-0.6f, 0.6f, ny)) }
            foliageCards(cardB, x, s * 0.35f, z, s, s * 0.62f, s * 0.85f, 46, 0.30f, 0.38f, 800 + q, floatArrayOf(0.34f, 0.56f, 0.20f), 0.18f, flatBottom = -0.4f)
            if (pink) foliageCards(cardB, x, s * 0.35f, z, s * 1.01f, s * 0.63f, s * 0.86f, 26, 0.16f, 0.2f, 900 + q, floatArrayOf(1.35f, 0.62f, 0.82f), 0.12f, flatBottom = -0.1f)
        }
        blobs = blobB.build(); cards = cardB.build()
        // ---------------------------------------------------------------- bambouseraie (à droite, et plus loin à gauche)
        b.clear(); needleB.push()
        for (q in 0 until 40) {
            val right = q < 26
            val x = if (right) 10.5f + rnd.nextFloat() * 10f else -27f + rnd.nextFloat() * 10f
            val z = if (right) -6.5f - rnd.nextFloat() * 20f else -20f - rnd.nextFloat() * 14f
            val h = 9f + rnd.nextFloat() * 5f; val r = 0.07f + rnd.nextFloat() * 0.04f
            val lx = (rnd.nextFloat() - 0.5f) * 1.2f; val lz = (rnd.nextFloat() - 0.5f) * 1.0f
            val tone = 0.85f + rnd.nextFloat() * 0.25f
            val nodes = (h / 0.45f).toInt()
            b.tube(x, -0.1f, z, x + lx, h, z + lz, r, r * 0.6f, 6, rows = nodes * 2 + 1, bendX = lx * 0.3f, color = { t ->
                val nd = (t * nodes) % 1f
                val ring = if (nd < 0.06f || nd > 0.97f) 0.55f else 1f
                b.col(0.50f * tone * ring, 0.68f * tone * ring, 0.24f * tone * ring, 1f) }, u0 = 0.5f, v0 = 0.5f)
            for (c in 0 until 9) {
                val t = 0.45f + rnd.nextFloat() * 0.55f
                val cx = x + lx * t + (rnd.nextFloat() - 0.5f) * 1.6f; val cy = h * t + (rnd.nextFloat() - 0.3f) * 1.2f; val cz = z + lz * t + (rnd.nextFloat() - 0.5f) * 1.4f
                val s = 0.7f + rnd.nextFloat() * 0.5f; val a = rnd.nextFloat() * TAU
                val k = 0.8f + rnd.nextFloat() * 0.3f
                needleB.col(0.62f * k, 0.86f * k, 0.36f * k, 1f)
                needleB.card(cx, cy, cz, cos(a) * s, 0f, sin(a) * s, 0f, s * 1.1f, 0f, (cx - x) * 0.5f, 0.6f, (cz - z) * 0.5f + 0.4f)
            }
        }
        grove = b.build(); needles = needleB.build()
        // ---------------------------------------------------------------- herbe, petites fleurs, nénuphars
        run {
            b.clear()
            var made = 0
            while (made < 2600) {
                val z = -2.2f + 10.2f * rnd.nextFloat().pow(0.8f)
                val x = (rnd.nextFloat() - 0.5f) * (6f + (8.5f - z) * 1.6f)
                if (SN.fbm(x * 0.8f, z * 0.8f, 2, 171) < 0.38f) { made++; continue }   // clairières : herbe en touffes
                val h = 0.07f + rnd.nextFloat() * 0.11f; val w = 0.010f + rnd.nextFloat() * 0.006f
                val a = rnd.nextFloat() * TAU; val lean = (rnd.nextFloat() - 0.5f) * 0.6f
                val ca = cos(a); val sa = sin(a)
                val k = 0.75f + rnd.nextFloat() * 0.4f
                val nx = -sa; val nz = ca
                b.col(0.26f * k, 0.38f * k, 0.10f * k, 0.55f)
                val i0 = b.vtx(x - ca * w, 0f, z - sa * w, nx, 0.3f, nz, 0.5f, 0.5f)
                val i1 = b.vtx(x + ca * w, 0f, z + sa * w, nx, 0.3f, nz, 0.5f, 0.5f)
                b.col(0.48f * k, 0.66f * k, 0.20f * k, 0.85f)
                val mx = x + nx * lean * h * 0.4f; val mz = z + nz * lean * h * 0.4f
                val i2 = b.vtx(mx + ca * w * 0.7f, h * 0.55f, mz + sa * w * 0.7f, nx, 0.5f, nz, 0.5f, 0.5f)
                val i3 = b.vtx(mx - ca * w * 0.7f, h * 0.55f, mz - sa * w * 0.7f, nx, 0.5f, nz, 0.5f, 0.5f)
                b.col(0.70f * k, 0.86f * k, 0.32f * k, 1f)
                val i4 = b.vtx(x + nx * lean * h, h, z + nz * lean * h, nx, 0.7f, nz, 0.5f, 0.5f)
                b.tri(i0, i1, i2); b.tri(i0, i2, i3); b.tri(i3, i2, i4)
                made++
            }
            // petites fleurs blanches et jaunes dans l'herbe
            for (q in 0 until 70) {
                val z = -1.8f + rnd.nextFloat() * 9f; val x = (rnd.nextFloat() - 0.5f) * (6f + (8.5f - z) * 1.6f)
                val yel = q % 3 == 0
                b.push(); b.translate(x, 0.05f + rnd.nextFloat() * 0.06f, z); b.rotate(rnd.nextFloat() * 360f, 0f, 1f, 0f); b.rotate(-18f, 1f, 0f, 0f)
                val c = if (yel) floatArrayOf(1.1f, 0.9f, 0.3f) else floatArrayOf(1.1f, 1.08f, 1.0f)
                for (pI in 0 until 5) { b.push(); b.rotate(pI * 72f, 0f, 1f, 0f); b.col(c[0], c[1], c[2], 1f)
                    val a0 = b.vtx(0f, 0f, 0f, 0f, 1f, 0f, 0.5f, 0.5f); val a1 = b.vtx(0.035f, 0.006f, -0.014f, 0f, 1f, 0f, 0.5f, 0.5f); val a2 = b.vtx(0.035f, 0.006f, 0.014f, 0f, 1f, 0f, 0.5f, 0.5f)
                    b.tri(a0, a1, a2); b.pop() }
                b.pop()
            }
            // nénuphars et deux fleurs de lotus
            for (q in 0 until 9) {
                val a = rnd.nextFloat() * TAU; val d = sqrt(rnd.nextFloat()) * 0.75f
                val x = -1.5f + cos(a) * 8f * d; val z = -18.6f + sin(a) * 4.2f * d
                val s = 0.35f + rnd.nextFloat() * 0.25f; val rot = rnd.nextFloat() * TAU
                val k = 0.85f + rnd.nextFloat() * 0.25f
                b.col(0.30f * k, 0.50f * k, 0.16f * k, 1f)
                val c = b.vtx(x, -0.085f, z, 0f, 1f, 0f, 0.5f, 0.5f)
                val first = b.nv
                for (i in 0..14) { val aa = rot + 0.35f + i / 14f * (TAU - 0.7f)
                    b.col(0.36f * k, 0.58f * k, 0.20f * k, 1f); b.vtx(x + cos(aa) * s, -0.088f, z + sin(aa) * s * 0.9f, 0f, 1f, 0f, 0.5f, 0.5f) }
                for (i in 0 until 14) b.tri(c, first + i, first + i + 1)
                if (q < 2) { b.push(); b.translate(x + 0.1f, -0.06f, z); flower(b, 0.22f, q); b.pop() }
            }
            grass = b.build()
        }
        // ---------------------------------------------------------------- loin : lisière de forêt, collines, montagnes
        run {
            b.clear()
            for (q in 0 until 80) {
                val x = (rnd.nextFloat() - 0.5f) * 260f; val z = -58f - rnd.nextFloat() * 50f
                val h = groundH(x, z); val s = 2.2f + rnd.nextFloat() * 2.8f
                val tone = 0.75f + rnd.nextFloat() * 0.3f
                val autumn = rnd.nextFloat() < 0.35f
                b.blob(x, h + s * 0.9f, z, s, s * (1.1f + rnd.nextFloat() * 0.6f), s, 1000 + q, 0.16f, 8, 12) { _, ny, _, _ ->
                    if (autumn) b.col(0.62f * tone, 0.30f * tone, 0.12f * tone, 0.6f + 0.4f * sstep(-0.5f, 0.6f, ny))
                    else b.col(0.20f * tone, 0.32f * tone, 0.18f * tone, 0.6f + 0.4f * sstep(-0.5f, 0.6f, ny)) }
            }
            for (layer in 0..2) {
                val z = -200f - layer * 75f
                val n = 140
                val p = FloatArray(2 * (n + 1) * 3); val uv = FloatArray(2 * (n + 1) * 2); val ref = FloatArray(2 * (n + 1) * 3); val cl = FloatArray(2 * (n + 1) * 4)
                for (j in 0..n) {
                    val x = -700f + 1400f * j / n
                    val ridge = SN.fbm(x * 0.006f + layer * 7f, layer * 3f, 5, 181 + layer)
                    val hh = 14f + layer * 18f + 60f * (ridge - 0.3f).coerceAtLeast(0f) * (1f + layer * 0.5f)
                    for (i in 0..1) {
                        val k = i * (n + 1) + j
                        p[k * 3] = x; p[k * 3 + 1] = if (i == 0) -10f else hh; p[k * 3 + 2] = z
                        ref[k * 3 + 2] = 1f; ref[k * 3 + 1] = 0.4f
                        val c = floatArrayOf(0.42f, 0.40f, 0.52f)
                        cl[k * 4] = c[0] + layer * 0.08f; cl[k * 4 + 1] = c[1] + layer * 0.06f; cl[k * 4 + 2] = c[2] + layer * 0.06f; cl[k * 4 + 3] = 1f
                    }
                }
                b.grid(2, n + 1, p, uv, ref, cl, false)
            }
            far = b.build()
        }
    }

    /** Cartes de feuillage posées sur une boule (la normale de la boule éclaire la carte : volume, pas une carte plate). */
    internal fun foliageCards(cb: MB, cx: Float, cy: Float, cz: Float, rx: Float, ry: Float, rz: Float, n: Int, s0: Float, s1: Float, seed: Int,
                             tint: FloatArray, jitter: Float, flatBottom: Float = -0.3f) {
        val rnd = Random(seed)
        for (k in 0 until n) {
            var dx: Float; var dy: Float; var dz: Float
            do { dx = rnd.nextFloat() * 2f - 1f; dy = rnd.nextFloat() * 2f - 1f; dz = rnd.nextFloat() * 2f - 1f } while (dx * dx + dy * dy + dz * dz > 1f || dx * dx + dy * dy + dz * dz < 0.05f)
            val l = sqrt(dx * dx + dy * dy + dz * dz); dx /= l; dy /= l; dz /= l
            if (dy < flatBottom) dy = flatBottom + (dy - flatBottom) * 0.2f
            val d = 0.96f + rnd.nextFloat() * 0.24f
            val px = cx + dx * rx * d; val py = cy + dy * ry * d; val pz = cz + dz * rz * d
            // carte presque tangente à la boule mais tournée vers la caméra (au bord de la silhouette, une carte
            // tangente serait vue par la tranche : ainsi le contour de la couronne est fait de feuilles)
            var fx = dx; var fy = dy + 0.2f; var fz = dz + 0.9f
            val fl = sqrt(fx * fx + fy * fy + fz * fz); fx /= fl; fy /= fl; fz /= fl
            var tx = -fz; var ty = 0f; var tz = fx
            var tl = sqrt(tx * tx + tz * tz); if (tl < 1e-3f) { tx = 1f; tz = 0f; tl = 1f }; tx /= tl; tz /= tl
            val ux = fy * tz - fz * ty; val uy = fz * tx - fx * tz; val uz = fx * ty - fy * tx
            val a = rnd.nextFloat() * TAU; val ca = cos(a); val sa = sin(a)
            val ax = tx * ca + ux * sa; val ay = ty * ca + uy * sa; val azz = tz * ca + uz * sa
            val bx = -tx * sa + ux * ca; val by = -ty * sa + uy * ca; val bz = -tz * sa + uz * ca
            val s = s0 + rnd.nextFloat() * (s1 - s0)
            // un peu redressée vers le haut / l'extérieur pour qu'on la voie de face
            val k = 1f - jitter + rnd.nextFloat() * jitter * 2f
            cb.col(tint[0] * k, tint[1] * k, tint[2] * k, 0.65f + 0.35f * sstep(-0.7f, 0.7f, dy))
            cb.card(px, py, pz, ax * s, ay * s, azz * s, bx * s, by * s, bz * s, dx, dy, dz)
        }
    }

    /** Érable japonais : tronc tortueux, charpentières, couronne étagée en coussins rouges / orangés. */
    internal fun maple(wb: MB, bb: MB, cb: MB, x: Float, z: Float, sc: Float, dark: FloatArray, bright: FloatArray, seed: Int) {
        val rnd = Random(seed)
        val bark = { t: Float -> wb.col(0.40f - 0.06f * t, 0.30f - 0.05f * t, 0.24f - 0.04f * t, 0.8f + 0.2f * t) }
        val tx = x + 0.35f * sc; val ty = 2.6f * sc; val tz = z + 0.1f
        wb.tube(x, -0.2f, z, tx, ty, tz, 0.34f * sc, 0.20f * sc, 9, rows = 6, bendX = -0.35f * sc, color = bark)
        val crownY = 5.0f * sc
        val tiers = 15
        for (k in 0 until tiers) {
            val a = rnd.nextFloat() * TAU; val d = (0.35f + rnd.nextFloat() * 0.65f)
            val bx = tx + cos(a) * 3.6f * sc * d; val bz = tz + sin(a) * 2.6f * sc * d
            val by = crownY + (rnd.nextFloat() - 0.35f) * 2.2f * sc - d * 0.6f * sc
            if (k < 7) wb.tube(tx, ty, tz, bx * 0.8f + tx * 0.2f, by - 0.4f * sc, bz * 0.8f + tz * 0.2f, 0.13f * sc, 0.05f * sc, 6, rows = 4, bendX = 0f, bendZ = 0f, color = bark)
            val rx = (1.3f + rnd.nextFloat() * 0.8f) * sc; val ry = (0.75f + rnd.nextFloat() * 0.4f) * sc; val rz = (1.1f + rnd.nextFloat() * 0.6f) * sc
            val hk = ((by - crownY) / (2.2f * sc) + 0.5f).coerceIn(0f, 1f)
            bb.blob(bx, by, bz, rx * 0.86f, ry * 0.86f, rz * 0.86f, seed * 50 + k, 0.22f, 7, 11) { _, ny, _, n ->
                val t = (0.5f + 0.5f * ny) * 0.6f + hk * 0.4f
                bb.col(mixf(dark[0], bright[0], t) * (0.85f + 0.3f * n), mixf(dark[1], bright[1], t) * (0.85f + 0.3f * n), mixf(dark[2], bright[2], t), 0.45f + 0.55f * sstep(-0.7f, 0.6f, ny)) }
            val tint = floatArrayOf(mixf(dark[0], bright[0], 0.6f + hk * 0.3f) * 1.1f, mixf(dark[1], bright[1], 0.6f + hk * 0.3f) * 1.1f, mixf(dark[2], bright[2], 0.6f) * 1.1f)
            foliageCards(cb, bx, by, bz, rx, ry, rz, 34, 0.5f * sc, 0.85f * sc, seed * 70 + k, tint, 0.2f)
        }
    }

    /** Ginkgo doré : couronne conique, au fond, au centre (le point lumineux du décor). */
    internal fun ginkgo(wb: MB, bb: MB, cb: MB, x: Float, z: Float) {
        val rnd = Random(77)
        wb.tube(x, -0.2f, z, x + 0.2f, 9.5f, z, 0.5f, 0.16f, 8, rows = 5, color = { t -> wb.col(0.36f, 0.30f, 0.26f, 0.8f + 0.2f * t) })
        for (k in 0 until 16) {
            val t = k / 15f
            val y = 2.8f + t * 8.2f; val spread = 4.2f * (1f - t * 0.75f)
            val a = rnd.nextFloat() * TAU
            val bx = x + cos(a) * spread * 0.55f; val bz = z + sin(a) * spread * 0.45f
            val r = (1.8f + rnd.nextFloat() * 0.8f) * (1f - t * 0.5f)
            bb.blob(bx, y, bz, r * 0.86f, r * 0.6f, r * 0.73f, 1100 + k, 0.22f, 7, 10) { _, ny, _, n ->
                bb.col(0.95f * (0.8f + 0.3f * n), 0.62f + 0.18f * ny, 0.12f, 0.45f + 0.55f * sstep(-0.7f, 0.6f, ny)) }
            foliageCards(cb, bx, y, bz, r, r * 0.7f, r * 0.85f, 22, 0.55f, 0.85f, 1200 + k, floatArrayOf(1.12f, 0.86f, 0.22f), 0.15f)
        }
    }

    /** Pin taillé en nuages (niwaki) : tronc sinueux, plateaux d'aiguilles aplatis. */
    internal fun pine(wb: MB, bb: MB, nb: MB, x: Float, z: Float) {
        val rnd = Random(91)
        val bark = { t: Float -> wb.col(0.34f, 0.26f, 0.22f, 0.8f + 0.2f * t) }
        wb.tube(x, -0.2f, z, x + 1.2f, 3.2f, z + 0.3f, 0.36f, 0.22f, 8, rows = 6, bendX = -1.2f, color = bark)
        wb.tube(x + 1.2f, 3.2f, z + 0.3f, x - 0.4f, 6.4f, z, 0.22f, 0.12f, 7, rows = 5, bendX = 1.0f, color = bark)
        val pads = floatArrayOf(x - 1.8f, 2.6f, z + 0.6f, 1.6f, x + 2.6f, 3.6f, z, 1.5f, x - 0.8f, 4.8f, z - 0.4f, 1.7f, x + 1.4f, 5.6f, z + 0.5f, 1.3f, x - 0.3f, 6.8f, z, 1.1f)
        for (k in 0 until pads.size / 4) {
            val px = pads[k * 4]; val py = pads[k * 4 + 1]; val pz = pads[k * 4 + 2]; val r = pads[k * 4 + 3]
            wb.tube(x + 0.4f, py - 0.6f, z + 0.1f, px, py - 0.15f, pz, 0.10f, 0.05f, 6, rows = 3, color = bark)
            bb.blob(px, py, pz, r, r * 0.38f, r * 0.85f, 1300 + k, 0.12f, 7, 12) { _, ny, _, n ->
                bb.col(0.16f * (0.85f + 0.3f * n), 0.30f + 0.06f * ny, 0.16f, 0.45f + 0.55f * sstep(-0.6f, 0.6f, ny)) }
            foliageCards(nb, px, py, pz, r, r * 0.38f, r * 0.85f, 30, 0.35f, 0.55f, 1400 + k, floatArrayOf(0.34f, 0.52f, 0.30f), 0.15f, flatBottom = -0.2f)
        }
        @Suppress("UNUSED_VARIABLE") val u = rnd
    }

    /** Lanterne de pierre (tōrō) : socle, fût, plateau, foyer éclairé de l'intérieur, toit relevé, joyau. */
    internal fun lantern(b: MB, x: Float, z: Float) {
        b.push(); b.translate(x, 0f, z); b.rotate(18f, 0f, 1f, 0f)
        val st = { k: Float -> b.col(0.74f * k, 0.72f * k, 0.68f * k, 1f) }
        st(0.9f); b.lathe(floatArrayOf(0f, 0f, 0.22f, 0.26f, 0.26f), floatArrayOf(0f, 0.52f, 0.50f, 0.44f, 0f), 6)
        st(0.95f); b.lathe(floatArrayOf(0.25f, 0.25f, 1.10f, 1.10f), floatArrayOf(0f, 0.17f, 0.14f, 0f), 8)
        st(0.9f); b.lathe(floatArrayOf(1.08f, 1.08f, 1.22f, 1.26f, 1.26f), floatArrayOf(0f, 0.40f, 0.40f, 0.34f, 0f), 6)
        // foyer : panneaux de pierre, fenêtres chaudes (couleur de sommet > 1 = lumière propre)
        b.lathe(floatArrayOf(1.25f, 1.25f, 1.36f, 1.64f, 1.76f, 1.76f), floatArrayOf(0f, 0.30f, 0.30f, 0.30f, 0.30f, 0f), 6, color = { u, v ->
            val win = (v in 0.30f..0.72f) && ((u * 6f) % 1f) in 0.22f..0.78f && ((u * 6f).toInt() % 3 != 2)
            if (win) b.col(2.6f, 1.6f, 0.7f, 1f) else b.col(0.70f, 0.68f, 0.64f, 1f) })
        st(0.85f); b.lathe(floatArrayOf(1.74f, 1.74f, 1.80f, 1.86f, 1.95f, 2.05f, 2.12f, 2.14f), floatArrayOf(0f, 0.62f, 0.80f, 0.70f, 0.48f, 0.26f, 0.12f, 0f), 6)
        st(0.9f); b.lathe(floatArrayOf(2.12f, 2.16f, 2.26f, 2.34f), floatArrayOf(0.05f, 0.10f, 0.08f, 0f), 8)
        b.pop()
    }
}
