package com.goodbrainrot.app.ui.garden

import android.opengl.GLES20
import android.opengl.Matrix
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// ===========================================================================
// Jardinier Zen — mode TOPIAIRE en vraie 3D (même moteur et même soin que la Tranche).
// Un jardin sec de printemps au matin : gravier clair ratissé, mur blanc coiffé de tuiles,
// cerisiers en fleurs par-dessus, collines dans la brume. Au centre, sur un socle de pierre
// qui tourne, la plante taillée : un vrai volume de petites feuilles serrées (boule, cube,
// cône, lapin, étoile, cœur, canard) d'où dépassent des pousses mortes, orange, à couper.
// Les règles (pousses, précision, arrosoir, outils) restent dans GardenGame : ici, l'image.
// ===========================================================================

/** Pousse morte affichée : repère dans la plante, état de coupe. */
private class TShoot {
    var br: Branch? = null
    val attach = FloatArray(16)
    var dx = 0f; var dy = 1f; var dz = 0f
    var len = 1f; var variant = 0; var seed = 0f
    /** 0 entière, 1 moignon qui rentre dans le feuillage, 2 disparue. */
    var state = 0
    var cutD = 0f; var t = 0f
}

/** Morceau coupé qui tombe en tournant (la pousse d'origine, limitée par le plan de coupe). */
private class TPiece {
    var on = false
    val attach = FloatArray(16); val plant = FloatArray(16); val orient = FloatArray(16)
    var variant = 0; var len = 1f
    var clip = false; val c = FloatArray(4)
    var cx = 0f; var cy = 0f; var cz = 0f
    var x = 0f; var y = 0f; var z = 0f; var vx = 0f; var vy = 0f; var vz = 0f
    var ax = 0f; var ay = 1f; var az = 0f; var spin = 0f
    var life = 0f; var rest = false; var scale = 1f; var half = 0.3f
}

internal class TopiaryScene(g: GardenGame) : ZenScene(g, "TopiaryScene") {
    companion object {
        const val UI_PTS = 0f; const val UI_BAD = 1f; const val UI_DONE = 2f; const val UI_BLOOM = 3f
        const val UI_TCHAK = 4f; const val UI_NUKE = 5f; const val UI_END = 6f
        /** Niveau du gravier (le dessus du socle est à y = 0 : c'est l'origine de la plante). */
        const val GROUND = -0.30f
        private const val SHAPES = 7
        private val TOP_Y = floatArrayOf(3.1f, 2.8f, 3.5f, 3.95f, 3.8f, 3.4f, 3.05f)
        private const val WALL_Z = -13.6f
        private const val MAX_SHOOTS = 64; private const val MAX_PIECES = 40; private const val MAX_FLOWERS = 200
        /** Rochers du gravier (x, z, rayon) : le râteau dessine des cercles autour, comme autour du socle. */
        private val ROCKS = floatArrayOf(-3.5f, -8.7f, 0.80f, 6.6f, -7.2f, 1.15f, -10.2f, -9.6f, 0.9f, 12.2f, -3.4f, 0.8f)
        private const val PALETTES = 6
        private val KEEP_LOCK = Any()
        private var kept = java.lang.ref.SoftReference<Kept>(null)
    }

    override val light = ZLight(
        keyDir = floatArrayOf(0.418f, 0.757f, 0.502f), keyCol = floatArrayOf(1.30f, 1.21f, 1.06f),
        sunDir = zenDir(-32f, 34f), sunCol = floatArrayOf(1.22f, 1.08f, 0.84f),
        sky = floatArrayOf(0.48f, 0.60f, 0.80f), gnd = floatArrayOf(0.40f, 0.38f, 0.28f),
        haze = floatArrayOf(0.80f, 0.88f, 0.96f), hazeSun = floatArrayOf(1.0f, 0.97f, 0.88f), fogK = 0.012f, fogStart = 16f)

    // ---- ressources propres (fil d'arrière-plan)
    private val solid = arrayOfNulls<SMesh>(SHAPES); private val leafCards = arrayOfNulls<SMesh>(SHAPES)
    /** Points de la surface de chaque forme (position, normale) : étincelles et pétales de fin de plante. */
    private val surf = arrayOfNulls<FloatArray>(SHAPES)
    private val twig = arrayOfNulls<SMesh>(4)
    private val flowerM = arrayOfNulls<SMesh>(PALETTES)
    private lateinit var mPlinth: SMesh; private lateinit var mPot: SMesh; private lateinit var mCan: SMesh
    private lateinit var mTerrain: SMesh; private lateinit var mGravel: SMesh; private lateinit var mStone: SMesh; private lateinit var mWall: SMesh
    private lateinit var mRoof: SMesh; private lateinit var mWood: SMesh; private lateinit var mBlobs: SMesh; private lateinit var mCards: SMesh
    private lateinit var mNeedles: SMesh; private lateinit var mGrass: SMesh; private lateinit var mFar: SMesh
    private lateinit var tDry: STex; private lateinit var tSkyT: STex

    // ---- état d'affichage (thread GL)
    private val shoots = Array(MAX_SHOOTS) { TShoot() }; private var nShoots = 0
    private val pieces = Array(MAX_PIECES) { TPiece() }
    private val flAttach = FloatArray(MAX_FLOWERS * 16); private val flPal = IntArray(MAX_FLOWERS); private var nFlowers = 0
    @Volatile private var plantDirty = true
    private var kind = 0
    private var popT = 9f          // temps depuis l'apparition de la plante (ressort d'arrivée)
    private var outK = 0f          // 0..1 : la plante finie se retire avant la suivante
    private var doneAge = -1f      // temps depuis « plante finie » (étincelles, élan de caméra)
    private var canK = 0f; private var canV = 0f; private var canTilt = 0f
    private var dropAcc = 0f; private var petalCd = 0.4f; private var sparkCd = 0f
    private var gravU: ZLit? = null; private var gravGen = -1; private var rocksLoc = -1
    private val rocks = FloatArray(20)

    private val mP = FloatArray(16); private val mB = FloatArray(16); private val mM = FloatArray(16); private val mT = FloatArray(16)
    private val mA = FloatArray(16); private val mC = FloatArray(16); private val mR = FloatArray(16); private val mR2 = FloatArray(16)
    private val v4 = FloatArray(4); private val o4 = FloatArray(4); private val scr = FloatArray(2)
    private val clipA = FloatArray(4)

    init {
        fx.groundY = GROUND + 0.035f
        rocks[0] = 0f; rocks[1] = 0f; rocks[2] = 1.84f
        for (i in 0 until 4) { rocks[(i + 1) * 4] = ROCKS[i * 3]; rocks[(i + 1) * 4 + 1] = ROCKS[i * 3 + 1]; rocks[(i + 1) * 4 + 2] = ROCKS[i * 3 + 2] + 0.3f }
        g.stage = this
        startLoading()
    }

    // ================================================================ construction des ressources
    private fun argb(r: Float, gg: Float, b: Float): Int =
        (255 shl 24) or ((r.coerceIn(0f, 1f) * 255f + 0.5f).toInt() shl 16) or ((gg.coerceIn(0f, 1f) * 255f + 0.5f).toInt() shl 8) or (b.coerceIn(0f, 1f) * 255f + 0.5f).toInt()

    /** Jardin construit, gardé d'une partie à l'autre (référence souple, comme le jardin de la Tranche) : « Rejouer » ne reconstruit rien. */
    private class Kept(val solid: Array<SMesh?>, val leafCards: Array<SMesh?>, val surf: Array<FloatArray?>, val twig: Array<SMesh?>, val flowerM: Array<SMesh?>,
                       val meshes: Array<SMesh>, val tDry: STex, val tSky: STex)

    override fun buildAssets() {
        synchronized(KEEP_LOCK) {
            val k = kept.get()
            if (k != null) {
                k.solid.copyInto(solid); k.leafCards.copyInto(leafCards); k.surf.copyInto(surf); k.twig.copyInto(twig); k.flowerM.copyInto(flowerM)
                val m = k.meshes
                mPlinth = m[0]; mPot = m[1]; mCan = m[2]; mTerrain = m[3]; mGravel = m[4]; mStone = m[5]; mWall = m[6]; mRoof = m[7]
                mWood = m[8]; mBlobs = m[9]; mCards = m[10]; mNeedles = m[11]; mGrass = m[12]; mFar = m[13]
                tDry = k.tDry; tSkyT = k.tSky
                return
            }
            buildAll()
            kept = java.lang.ref.SoftReference(Kept(solid.copyOf(), leafCards.copyOf(), surf.copyOf(), twig.copyOf(), flowerM.copyOf(),
                arrayOf(mPlinth, mPot, mCan, mTerrain, mGravel, mStone, mWall, mRoof, mWood, mBlobs, mCards, mNeedles, mGrass, mFar), tDry, tSkyT))
        }
    }

    private fun buildAll() {
        val b = MB()
        tSkyT = ZenTex.sky(-32f, 34f, horizon = floatArrayOf(0.90f, 0.94f, 0.97f), band = floatArrayOf(0.60f, 0.80f, 0.97f), zenith = floatArrayOf(0.22f, 0.49f, 0.88f),
            halo = floatArrayOf(1f, 0.95f, 0.80f), haloK = 0.30f, cloudLit = floatArrayOf(1f, 1f, 0.98f), cloudShade = floatArrayOf(0.74f, 0.80f, 0.91f), cover = 0.42f, seed = 407)
        tDry = dryLeafTex()
        for (k in 0 until SHAPES) buildShape(b, k)
        for (k in 0..3) twig[k] = buildTwig(b, 40 + k, k == 3)
        for (k in 0 until PALETTES) flowerM[k] = buildFlower(b, k)
        buildBase(b)
        buildCan(b)
        buildDecor(b)
    }

    /** Feuille morte : orangé, taches brunes, nervures claires (le haut de la texture reste blanc pour les tiges). */
    private fun dryLeafTex(): STex {
        val w = 64; val h = 128
        val px = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val u = (x + 0.5f) / w; val v = (y + 0.5f) / h
            if (v > 0.9f) { px[y * w + x] = -1; continue }
            val t = v / 0.875f
            val xx = abs(u - 0.5f) * 2f
            var r = mixf(1.00f, 0.93f, xx); var gg = mixf(0.60f, 0.40f, xx); var bl = mixf(0.17f, 0.09f, xx)
            val patch = sstep(0.50f, 0.72f, SN.fbm(u * 5f, v * 9f, 3, 311))
            r = mixf(r, 0.70f, patch); gg = mixf(gg, 0.30f, patch); bl = mixf(bl, 0.10f, patch)
            val mid = 1f - sstep(0.03f, 0.08f, xx)
            val lat = 1f - sstep(0f, 0.07f, abs(((t * 7f - xx * 1.6f) % 1f + 1f) % 1f - 0.5f) * 2f - 0.86f)
            val vein = max(mid, lat * 0.6f * sstep(0.05f, 0.2f, xx)) * 0.8f
            r = mixf(r, 1.0f, vein); gg = mixf(gg, 0.74f, vein); bl = mixf(bl, 0.32f, vein)
            val edge = 1f - 0.28f * sstep(0.78f, 1f, xx)
            px[y * w + x] = argb(r * edge, gg * edge, bl * edge)
        }
        return STex.of(w, h, px, false)
    }

    // ---------------------------------------------------------------- la plante taillée
    private fun areaOf(p: GardenGame.Prim): Float = when (p.kind) {
        0 -> 4f * PI.toFloat() * p.r * p.r
        1 -> 4f * (p.hx * p.hy + p.hy * p.hz) * 2f + 4f * p.hx * p.hz
        2 -> PI.toFloat() * p.r0 * sqrt(p.r0 * p.r0 + (p.y1 - p.c.y) * (p.y1 - p.c.y))
        else -> 2f * PI.toFloat() * p.r * (p.c2 - p.c).len() + 2.5f * PI.toFloat() * p.r * p.r
    }

    /** Point de la surface d'une capsule, bouts arrondis compris (le tirage du jeu ne couvre que le flanc). */
    private fun capsulePoint(p: GardenGame.Prim, rnd: Random): Pair<Vec3, Vec3> {
        val ab = p.c2 - p.c; val len = ab.len()
        val side = 2f * len; val cap = p.r   // aires / (pi r) : flanc 2 len, chaque bout 2 r (on tire le bout libre deux fois plus souvent que l'autre, souvent enfoui)
        val pick = rnd.nextFloat() * (side + cap * 3f)
        if (pick < side) return GardenGame.surface(p, rnd)
        val far = pick < side + cap * 2f
        val axis = ab * (1f / len.coerceAtLeast(1e-4f))
        while (true) {
            val d = Vec3(rnd.nextFloat() * 2f - 1f, rnd.nextFloat() * 2f - 1f, rnd.nextFloat() * 2f - 1f); val l = d.len()
            if (l < 0.15f || l > 1f) continue
            val n = d * (1f / l)
            val along = n.x * axis.x + n.y * axis.y + n.z * axis.z
            if (far && along < 0f || !far && along > 0f) continue
            return Pair((if (far) p.c2 else p.c) + n * p.r, n)
        }
    }

    private fun buildShape(b: MB, kind: Int) {
        val ps = GardenGame.prims(kind)
        val rnd = Random(900 + kind)
        // ---- volume plein (vert sombre : le fond entre les feuilles) et tronc
        b.clear()
        val top = GardenGame.trunkTop(kind)
        b.tube(0f, 0.34f, 0f, 0.03f, top + 0.30f, 0f, 0.115f, 0.085f, 8, rows = 4, bendX = 0.035f,
            color = { t -> b.col(0.46f - 0.06f * t, 0.34f - 0.05f * t, 0.25f - 0.04f * t, 0.7f + 0.3f * t) })
        for ((i, p) in ps.withIndex()) solidPrim(b, p, 950 + kind * 10 + i)
        solid[kind] = b.build()
        // ---- petites feuilles serrées sur toute la surface : tuiles inclinées + ailettes qui découpent la silhouette
        b.clear()
        // les petits volumes (oreilles, bec, branches de l'étoile) portent des feuilles plus petites et plus nombreuses : la forme reste lisible
        val cardK = FloatArray(ps.size) { val p = ps[it]; ((when (p.kind) { 0 -> p.r; 1 -> min(p.hx, min(p.hy, p.hz)); 2 -> p.r0; else -> p.r }) / 0.62f).coerceIn(0.5f, 1f) }
        val area = FloatArray(ps.size) { areaOf(ps[it]) / (cardK[it] * cardK[it]) }
        var total = 0f; for (a in area) total += a
        val want = (total * 62f).toInt().coerceIn(700, 2200)
        val samples = FloatArray(96 * 6); var ns = 0
        var made = 0; var guard = 0
        val span = (TOP_Y[kind] - 0.4f)
        while (made < want && guard++ < want * 8) {
            var pick = rnd.nextFloat() * total; var pi = 0
            while (pi < ps.size - 1 && pick > area[pi]) { pick -= area[pi]; pi++ }
            val p = ps[pi]
            val (q, n) = if (p.kind == 3) capsulePoint(p, rnd) else GardenGame.surface(p, rnd)
            if (q.y < 0.34f) continue
            var hidden = false; var crease = false
            for (o in ps) { if (o === p) continue
                if (GardenGame.insidePrim(o, q)) { hidden = true; break }
                if (GardenGame.insidePrim(o, q + n * 0.24f)) crease = true }
            if (hidden) continue
            if (ns < 96 && made % 4 == 0) { samples[ns * 6] = q.x; samples[ns * 6 + 1] = q.y; samples[ns * 6 + 2] = q.z; samples[ns * 6 + 3] = n.x; samples[ns * 6 + 4] = n.y; samples[ns * 6 + 5] = n.z; ns++ }
            // repère tangent
            var t1x = n.z; var t1y = 0f; var t1z = -n.x
            var tl = sqrt(t1x * t1x + t1z * t1z); if (tl < 0.05f) { t1x = 1f; t1z = 0f; tl = 1f }; t1x /= tl; t1z /= tl
            val t2x = n.y * t1z - n.z * t1y; val t2y = n.z * t1x - n.x * t1z; val t2z = n.x * t1y - n.y * t1x
            val a = rnd.nextFloat() * TAU; val ca = cos(a); val sa = sin(a)
            val e1x = t1x * ca + t2x * sa; val e1y = t1y * ca + t2y * sa; val e1z = t1z * ca + t2z * sa
            val e2x = -t1x * sa + t2x * ca; val e2y = -t1y * sa + t2y * ca; val e2z = -t1z * sa + t2z * ca
            val s = (0.17f + rnd.nextFloat() * 0.08f) * cardK[pi]
            val hk = ((q.y - 0.4f) / span).coerceIn(0f, 1f)
            var tone = (0.76f + 0.32f * hk) * (0.86f + 0.28f * rnd.nextFloat())
            val ao = (0.60f + 0.40f * sstep(-0.7f, 0.5f, n.y)) * (if (crease) 0.68f else 1f)
            if (crease) tone *= 0.86f
            if (rnd.nextFloat() < 0.13f) b.col(0.54f * tone, 0.76f * tone, 0.25f * tone, ao)   // jeune pousse plus claire
            else b.col(0.36f * tone, 0.65f * tone, 0.22f * tone, ao)
            val layer = rnd.nextFloat()
            if (layer < 0.34f) {
                // sous-couche : feuilles plaquées, plus sombres, qui bouchent les trous entre les tuiles
                b.col(b.cr * 0.80f, b.cg * 0.84f, b.cb * 0.80f, ao * 0.82f)
                val s2 = s * 1.15f
                b.card(q.x + n.x * 0.012f, q.y + n.y * 0.012f, q.z + n.z * 0.012f, e1x * s2, e1y * s2, e1z * s2, e2x * s2, e2y * s2, e2z * s2, n.x, n.y, n.z)
            } else if (layer < 0.55f) {
                // ailette : dressée sur la surface, on la voit de profil au bord de la forme
                val k = s * 0.5f
                b.card(q.x + n.x * k, q.y + n.y * k, q.z + n.z * k, e1x * s, e1y * s, e1z * s, n.x * s * 0.85f, n.y * s * 0.85f, n.z * s * 0.85f, n.x, n.y + 0.2f, n.z)
            } else {
                val tilt = 0.22f + rnd.nextFloat() * 0.5f; val ct = cos(tilt); val st = sin(tilt)
                val bx = e2x * ct + n.x * st; val by = e2y * ct + n.y * st; val bz = e2z * ct + n.z * st
                val lift = 0.025f + s * st * 0.5f
                b.card(q.x + n.x * lift, q.y + n.y * lift, q.z + n.z * lift, e1x * s, e1y * s, e1z * s, bx * s, by * s, bz * s, n.x, n.y, n.z)
            }
            made++
        }
        leafCards[kind] = b.build()
        surf[kind] = samples.copyOf(ns * 6)
    }

    private fun solidPrim(b: MB, p: GardenGame.Prim, seed: Int) {
        val inset = 0.085f
        fun green(ny: Float, n: Float) { val k = 0.78f + 0.4f * n; b.col(0.22f * k, 0.40f * k, 0.13f * k, 0.45f + 0.55f * sstep(-0.9f, 0.5f, ny)) }
        when (p.kind) {
            0 -> { val r = p.r - inset; b.blob(p.c.x, p.c.y, p.c.z, r, r, r, seed, 0.035f, 12, 18) { _, ny, _, n -> green(ny, n) } }
            1 -> {   // cube aux arêtes adoucies : six faces d'un super-ellipsoïde
                val n = 9
                val pp = FloatArray(n * n * 3); val uv = FloatArray(n * n * 2); val ref = FloatArray(n * n * 3); val cl = FloatArray(n * n * 4)
                val hx = p.hx - inset; val hy = p.hy - inset; val hz = p.hz - inset
                for (f in 0 until 6) {
                    for (i in 0 until n) for (j in 0 until n) {
                        val s = i / (n - 1f) * 2f - 1f; val t = j / (n - 1f) * 2f - 1f
                        var x: Float; var y: Float; var z: Float
                        when (f) { 0 -> { x = 1f; y = s; z = t }; 1 -> { x = -1f; y = s; z = t }; 2 -> { x = s; y = 1f; z = t }; 3 -> { x = s; y = -1f; z = t }; 4 -> { x = s; y = t; z = 1f }; else -> { x = s; y = t; z = -1f } }
                        val nrm = (abs(x).pow(8f) + abs(y).pow(8f) + abs(z).pow(8f)).pow(0.125f)
                        x /= nrm; y /= nrm; z /= nrm
                        val nz = SN.fbm3(x * 1.7f + seed, y * 1.7f, z * 1.7f, 3, seed)
                        val d = 1f + (nz - 0.5f) * 0.05f
                        val k = i * n + j
                        pp[k * 3] = p.c.x + x * hx * d; pp[k * 3 + 1] = p.c.y + y * hy * d; pp[k * 3 + 2] = p.c.z + z * hz * d
                        val gx = x * abs(x).pow(6f); val gy = y * abs(y).pow(6f); val gz = z * abs(z).pow(6f)
                        ref[k * 3] = gx; ref[k * 3 + 1] = gy; ref[k * 3 + 2] = gz
                        uv[k * 2] = s; uv[k * 2 + 1] = t
                        green(gy / sqrt(gx * gx + gy * gy + gz * gz).coerceAtLeast(1e-5f), nz)
                        cl[k * 4] = b.cr; cl[k * 4 + 1] = b.cg; cl[k * 4 + 2] = b.cb; cl[k * 4 + 3] = b.ca
                    }
                    b.grid(n, n, pp, uv, ref, cl, false)
                }
            }
            2 -> {
                val y0 = p.c.y; val y1 = p.y1; val r0 = p.r0 - inset
                val n = 13
                val ys = FloatArray(n); val rs = FloatArray(n)
                ys[0] = y0; rs[0] = 0f; ys[1] = y0; rs[1] = r0 * 0.94f; ys[2] = y0 + 0.07f; rs[2] = r0
                for (i in 3 until n) { val t = (i - 2f) / (n - 3f); ys[i] = mixf(y0 + 0.07f, y1 - 0.03f, t); rs[i] = r0 * (1f - t).pow(0.92f) }
                rs[n - 1] = 0f
                b.lathe(ys, rs, 22, disp = { u, v -> 1f + 0.05f * (SN.fbm(u * 6f, v * 5f, 2, seed, 6, 5) - 0.5f) * 2f },
                    color = { u, v -> green(if (v < 0.25f) -0.9f else 0.25f, SN.vn(u * 9f, v * 9f, seed, 9, 9)) })
            }
            else -> {
                val ab = p.c2 - p.c; val len = ab.len().coerceAtLeast(1e-4f); val r = p.r - inset * 0.8f
                val dx = ab.x / len; val dy = ab.y / len; val dz = ab.z / len
                b.push(); b.translate(p.c.x, p.c.y, p.c.z)
                val al = sqrt(dz * dz + dx * dx)
                if (al > 1e-4f) b.rotate(Math.toDegrees(acos(dy.coerceIn(-1f, 1f)).toDouble()).toFloat(), dz / al, 0f, -dx / al) else if (dy < 0f) b.rotate(180f, 1f, 0f, 0f)
                val ys = FloatArray(14); val rs = FloatArray(14)
                for (i in 0..6) { val a = Math.toRadians(-90.0 + 15.0 * i).toFloat(); ys[i] = r * sin(a); rs[i] = r * cos(a) }
                for (i in 0..6) { val a = Math.toRadians(15.0 * i).toFloat(); ys[7 + i] = len + r * sin(a); rs[7 + i] = r * cos(a) }
                rs[0] = 0f; rs[13] = 0f
                b.lathe(ys, rs, 14, disp = { u, v -> 1f + 0.05f * (SN.fbm(u * 5f, v * 4f, 2, seed, 5, 4) - 0.5f) * 2f },
                    color = { u, v -> green(0.2f, SN.vn(u * 7f, v * 7f, seed, 7, 7)) })
                b.pop()
            }
        }
    }

    /** Pousse morte (repère : base à l'origine, 1 m le long de +y) : tige sèche légèrement courbe, feuilles orangées recroquevillées. */
    private fun buildTwig(b: MB, seed: Int, small: Boolean): SMesh {
        b.clear()
        val rnd = Random(seed)
        val bend = (rnd.nextFloat() - 0.5f) * 0.18f
        b.tube(0f, 0f, 0f, 0f, 1f, 0f, if (small) 0.045f else 0.034f, 0.010f, 6, rows = 7, bendX = bend, bendZ = bend * 0.5f,
            color = { t -> b.col(0.74f - 0.10f * t, 0.52f - 0.07f * t, 0.36f - 0.05f * t, 1f) })
        val n = if (small) 4 else 8
        for (k in 0 until n) {
            val last = k == n - 1
            val t = if (last) 0.99f else 0.26f + 0.70f * k / (n - 1f) + (rnd.nextFloat() - 0.5f) * 0.05f
            val bk = 4f * t * (1f - t)
            b.push()
            b.translate(bend * bk, t, bend * 0.5f * bk)
            b.rotate(k * 137.5f + rnd.nextFloat() * 30f, 0f, 1f, 0f)
            b.rotate(if (last) 8f + rnd.nextFloat() * 18f else 44f + rnd.nextFloat() * 34f, 1f, 0f, 0f)
            val sh = 0.86f + rnd.nextFloat() * 0.28f
            when (rnd.nextInt(4)) { 0 -> b.col(1.0f * sh, 0.86f * sh, 0.80f * sh, 1f); 1 -> b.col(1.04f * sh, 1.05f * sh, 0.9f * sh, 1f); else -> b.col(sh, sh, sh, 1f) }
            val ll = (if (small) 0.50f else 0.33f) * (0.8f + rnd.nextFloat() * 0.4f)
            b.leaf(ll, ll * 0.36f, 0.38f, 0.30f + rnd.nextFloat() * 0.25f)
            b.pop()
        }
        return b.build()
    }

    /** Fleur à cinq pétales creusés (face vers +y, rayon 1), une palette par maillage. */
    private fun buildFlower(b: MB, pal: Int): SMesh {
        b.clear()
        val c0: FloatArray; val c1: FloatArray
        when (pal) {
            0 -> { c0 = floatArrayOf(1.0f, 0.56f, 0.74f); c1 = floatArrayOf(1.06f, 0.92f, 0.96f) }   // cerisier
            1 -> { c0 = floatArrayOf(1.0f, 0.93f, 0.80f); c1 = floatArrayOf(1.08f, 1.07f, 1.02f) }   // blanc
            2 -> { c0 = floatArrayOf(1.0f, 0.72f, 0.20f); c1 = floatArrayOf(1.10f, 0.98f, 0.42f) }   // jaune
            3 -> { c0 = floatArrayOf(0.98f, 0.40f, 0.36f); c1 = floatArrayOf(1.08f, 0.66f, 0.58f) }  // corail
            4 -> { c0 = floatArrayOf(0.70f, 0.52f, 0.98f); c1 = floatArrayOf(0.94f, 0.84f, 1.08f) }  // lilas
            else -> { c0 = floatArrayOf(0.92f, 0.14f, 0.24f); c1 = floatArrayOf(1.08f, 0.42f, 0.50f) } // rose rouge
        }
        for (pI in 0 until 5) {
            b.push(); b.rotate(pI * 72f, 0f, 1f, 0f)
            b.col(c0[0], c0[1], c0[2], 0.75f)
            val i0 = b.vtx(0.06f, 0f, 0f, 0.2f, 1f, 0f, 0.5f, 0.95f)
            b.col(mixf(c0[0], c1[0], 0.6f), mixf(c0[1], c1[1], 0.6f), mixf(c0[2], c1[2], 0.6f), 1f)
            val i1 = b.vtx(0.60f, 0.16f, -0.40f, 0.1f, 1f, -0.5f, 0.5f, 0.95f)
            val i2 = b.vtx(0.60f, 0.16f, 0.40f, 0.1f, 1f, 0.5f, 0.5f, 0.95f)
            b.col(c1[0], c1[1], c1[2], 1f)
            val i3 = b.vtx(1.0f, 0.36f, -0.20f, -0.3f, 1f, -0.2f, 0.5f, 0.95f)
            val i4 = b.vtx(1.0f, 0.36f, 0.20f, -0.3f, 1f, 0.2f, 0.5f, 0.95f)
            val i5 = b.vtx(0.58f, 0.10f, 0f, 0f, 1f, 0f, 0.5f, 0.95f)
            b.tri(i0, i1, i5); b.tri(i0, i5, i2); b.tri(i1, i3, i5); b.tri(i5, i3, i4); b.tri(i5, i4, i2)
            b.pop()
        }
        b.col(1.12f, 0.86f, 0.28f, 1f)
        b.blob(0f, 0.07f, 0f, 0.17f, 0.11f, 0.17f, 3 + pal, 0.12f, 4, 7, u0 = 0.5f)
        return b.build()
    }

    /** Socle tournant (tambour de pierre, dalles en éventail) et pot émaillé. */
    private fun buildBase(b: MB) {
        b.clear()
        val gy = GROUND
        b.lathe(floatArrayOf(gy - 0.05f, gy - 0.05f, gy + 0.05f, gy + 0.09f, -0.075f, -0.035f, -0.014f, -0.014f),
            floatArrayOf(0f, 1.82f, 1.82f, 1.72f, 1.72f, 1.77f, 1.74f, 0f), 56,
            color = { u, v -> val k = if (v > 0.55f) 0.36f else 0.82f + 0.12f * SN.vn(u * 40f, v * 6f, 77, 40, 6); b.col(0.92f * k, 0.90f * k, 0.86f * k, if (v > 0.55f) 0.6f else 0.7f + 0.3f * v) })
        val rr = floatArrayOf(0.77f, 0.80f, 1.67f, 1.70f); val yy = floatArrayOf(-0.010f, 0f, 0f, -0.010f)
        val rnd = Random(88)
        for (k in 0 until 10) {
            val a0 = Math.toRadians(k * 36.0 + 1.1).toFloat(); val a1 = Math.toRadians((k + 1) * 36.0 - 1.1).toFloat()
            val tone = 0.84f + rnd.nextFloat() * 0.16f; val warm = (rnd.nextFloat() - 0.5f) * 0.05f
            val cols = 8; val rows = 4
            val p = FloatArray(rows * cols * 3); val uv = FloatArray(rows * cols * 2); val ref = FloatArray(rows * cols * 3); val cl = FloatArray(rows * cols * 4)
            for (i in 0 until rows) for (j in 0 until cols) {
                val a = mixf(a0, a1, j / (cols - 1f)); val q = i * cols + j
                p[q * 3] = cos(a) * rr[i]; p[q * 3 + 1] = yy[i]; p[q * 3 + 2] = sin(a) * rr[i]
                ref[q * 3 + 1] = 1f
                uv[q * 2] = p[q * 3] * 0.06f; uv[q * 2 + 1] = p[q * 3 + 2] * 0.5f
                val e = if (i == 0 || i == rows - 1) 0.72f else 1f
                cl[q * 4] = (0.93f + warm) * tone * e; cl[q * 4 + 1] = 0.91f * tone * e; cl[q * 4 + 2] = (0.86f - warm) * tone * e; cl[q * 4 + 3] = 1f
            }
            b.grid(rows, cols, p, uv, ref, cl, false)
        }
        b.col(0.80f, 0.78f, 0.74f, 0.8f)
        b.lathe(floatArrayOf(0f, 0f), floatArrayOf(0.74f, 0f), 28)
        mPlinth = b.build()
        // pot émaillé bleu, terre
        b.clear()
        b.lathe(floatArrayOf(0f, 0f, 0.05f, 0.22f, 0.36f, 0.42f, 0.455f, 0.455f, 0.40f), floatArrayOf(0f, 0.42f, 0.47f, 0.61f, 0.67f, 0.70f, 0.70f, 0.63f, 0.61f), 32,
            color = { u, v -> val k = 0.92f + 0.14f * SN.fbm(u * 8f, v * 3f, 2, 61, 8, 3); val rim = sstep(0.80f, 0.86f, v)
                b.col(mixf(0.24f, 0.58f, rim) * k, mixf(0.44f, 0.76f, rim) * k, mixf(0.78f, 0.90f, rim) * k, 0.6f + 0.4f * sstep(0.05f, 0.4f, v)) })
        b.col(0.37f, 0.28f, 0.21f, 0.4f)
        b.lathe(floatArrayOf(0.40f, 0.415f), floatArrayOf(0.615f, 0f), 24)
        mPot = b.build()
    }

    /** Arrosoir (origine au centre du corps, bec vers -x) : corps émaillé, bec, pomme en laiton, anses. */
    private fun buildCan(b: MB) {
        b.clear()
        val teal = { k: Float -> b.col(0.24f * k, 0.68f * k, 0.66f * k, 1f) }
        b.lathe(floatArrayOf(-0.27f, -0.27f, -0.24f, 0.22f, 0.26f, 0.27f, 0.25f, 0.23f), floatArrayOf(0f, 0.30f, 0.315f, 0.285f, 0.30f, 0.285f, 0.25f, 0f), 28,
            color = { _, v -> if (v > 0.82f) b.col(0.10f, 0.22f, 0.24f, 0.6f) else teal(0.92f + 0.12f * abs(sin(v * 9f))) })
        teal(1f)
        b.tube(-0.24f, -0.15f, 0f, -0.80f, 0.31f, 0f, 0.075f, 0.045f, 10, rows = 6, color = { t -> teal(1f - 0.08f * t) })
        // pomme d'arrosage (laiton) au bout du bec
        b.push(); b.translate(-0.80f, 0.31f, 0f); b.rotate(52f, 0f, 0f, 1f)
        b.lathe(floatArrayOf(-0.02f, 0.03f, 0.11f, 0.125f, 0.125f), floatArrayOf(0.045f, 0.05f, 0.135f, 0.13f, 0f), 18,
            color = { _, v -> if (v > 0.7f) b.col(0.80f, 0.62f, 0.26f, 0.8f) else b.col(1.02f, 0.80f, 0.36f, 1f) })
        b.pop()
        // anse arrière et poignée du dessus
        b.tube(0.27f, 0.19f, 0f, 0.27f, -0.17f, 0f, 0.032f, 0.032f, 8, rows = 9, bendX = 0.24f, color = { teal(0.9f) })
        val hx = floatArrayOf(-0.20f, -0.10f, 0.10f, 0.20f); val hy = floatArrayOf(0.25f, 0.44f, 0.44f, 0.25f)
        for (i in 0 until 3) b.tube(hx[i], hy[i], 0f, hx[i + 1], hy[i + 1], 0f, 0.03f, 0.03f, 8, rows = 2, color = { teal(0.9f) })
        for (i in 1..2) { teal(0.9f); b.blob(hx[i], hy[i], 0f, 0.031f, 0.031f, 0.031f, 5 + i, 0f, 5, 8, u0 = 0.5f) }
        mCan = b.build()
    }

    // ---------------------------------------------------------------- le jardin
    private fun groundH(x: Float, z: Float): Float {
        var h = GROUND
        val far = max(sstep(-30f, -85f, z), sstep(34f, 66f, abs(x)) * sstep(-8f, -28f, z))
        h += far * (0.8f + 9f * SN.fbm(x * 0.021f, z * 0.021f, 4, 251)) + sstep(-95f, -200f, z) * 7f
        return h
    }

    private fun buildDecor(b: MB) {
        val rnd = Random(4041)
        // ---- pelouse et collines
        b.clear()
        ZenDecor.terrain(b, 96, 76, 14f, 310f, 45f, 440f, 0.32f, ::groundH) { x, z ->
            val nz = SN.fbm(x * 0.12f, z * 0.12f, 3, 261)
            var r = mixf(0.40f, 0.54f, nz); var gg = mixf(0.60f, 0.72f, nz); var bl = mixf(0.18f, 0.24f, nz)
            val farK = sstep(-30f, -120f, z)
            r = mixf(r, 0.36f, farK); gg = mixf(gg, 0.50f, farK); bl = mixf(bl, 0.30f, farK)
            b.col(r, gg, bl, 1f)
        }
        mTerrain = b.build()
        // ---- gravier ratissé (cour) : la texture des sillons vient du programme « gravier »
        run {
            b.clear()
            val cols = 64; val rows = 20
            val p = FloatArray(rows * cols * 3); val uv = FloatArray(rows * cols * 2); val ref = FloatArray(rows * cols * 3); val cl = FloatArray(rows * cols * 4)
            for (i in 0 until rows) for (j in 0 until cols) {
                val x = -34f + 68f * j / (cols - 1f); val z = WALL_Z + 0.1f + (3.65f - WALL_Z - 0.1f) * i / (rows - 1f)
                val k = i * cols + j
                p[k * 3] = x; p[k * 3 + 1] = GROUND + 0.02f; p[k * 3 + 2] = z; ref[k * 3 + 1] = 1f
                uv[k * 2] = x * 0.9f; uv[k * 2 + 1] = z * 0.9f
                val edge = min(z - WALL_Z - 0.1f, 3.65f - z)
                cl[k * 4] = 1.10f; cl[k * 4 + 1] = 1.09f; cl[k * 4 + 2] = 1.07f; cl[k * 4 + 3] = 0.70f + 0.30f * sstep(0f, 0.9f, edge)
            }
            b.grid(rows, cols, p, uv, ref, cl, false)
            mGravel = b.build()
        }
        // ---- pierres : rochers moussus, galets de bordure, lanterne, soubassement du mur
        run {
            b.clear()
            for (q in 0 until ROCKS.size / 3) {
                val x = ROCKS[q * 3]; val z = ROCKS[q * 3 + 1]; val rr = ROCKS[q * 3 + 2]
                val hgt = rr * (0.62f + 0.22f * (q % 2))
                b.blob(x, GROUND + hgt * 0.45f, z, rr, hgt, rr * 0.85f, 300 + q, 0.22f, 11, 15, flatBottom = -0.45f) { _, ny, _, n ->
                    val moss = sstep(0.40f, 0.80f, ny + (n - 0.5f) * 0.8f)
                    b.col(mixf(0.78f, 0.46f, moss), mixf(0.77f, 0.64f, moss), mixf(0.74f, 0.28f, moss), 0.7f + 0.3f * sstep(-0.6f, 0.4f, ny)) }
                b.blob(x + rr * 1.15f, GROUND + 0.16f, z + rr * 0.35f, rr * 0.42f, rr * 0.30f, rr * 0.36f, 320 + q, 0.22f, 7, 10, flatBottom = -0.4f) { _, ny, _, _ ->
                    b.col(0.74f, 0.73f, 0.70f, 0.65f + 0.35f * sstep(-0.5f, 0.5f, ny)) }
            }
            // bordure de galets entre la pelouse et le gravier
            var x = -22f
            while (x < 22f) {
                val w = 0.20f + rnd.nextFloat() * 0.14f; val tone = 0.62f + rnd.nextFloat() * 0.24f
                b.blob(x + w, GROUND + 0.05f, 3.66f + (rnd.nextFloat() - 0.5f) * 0.07f, w, 0.08f + rnd.nextFloat() * 0.04f, 0.15f, 400 + (x * 10).toInt(), 0.15f, 4, 8) { _, ny, _, _ ->
                    b.col(tone, tone * 0.98f, tone * 0.93f, 0.65f + 0.35f * sstep(-0.4f, 0.6f, ny)) }
                x += w * 2f + 0.035f
            }
            b.push(); b.translate(0f, GROUND, 0f); assets.lantern(b, 3.75f, -9.4f); b.pop()
            // soubassement du mur
            b.col(0.70f, 0.68f, 0.64f, 0.8f)
            b.card(0f, (GROUND + 0.13f) / 2f, WALL_Z + 0.07f, 34f, 0f, 0f, 0f, (0.13f - GROUND) / 2f, 0f, 0f, 0f, 1f, 0f, 0f, 28f, 0.25f)
            b.col(0.78f, 0.76f, 0.72f, 1f)
            b.card(0f, 0.13f, WALL_Z + 0.035f, 34f, 0f, 0f, 0f, 0f, 0.035f, 0f, 1f, 0f, 0f, 0f, 28f, 0.05f)
            mStone = b.build()
        }
        // ---- mur de plâtre blanc et poteaux
        run {
            b.clear()
            val cols = 69; val ysw = floatArrayOf(0.13f, 0.40f, 1.0f, 1.55f, 1.84f); val rows = ysw.size
            val p = FloatArray(rows * cols * 3); val uv = FloatArray(rows * cols * 2); val ref = FloatArray(rows * cols * 3); val cl = FloatArray(rows * cols * 4)
            for (i in 0 until rows) for (j in 0 until cols) {
                val x = -34f + 68f * j / (cols - 1f); val y = ysw[i]; val k = i * cols + j
                p[k * 3] = x; p[k * 3 + 1] = y; p[k * 3 + 2] = WALL_Z; ref[k * 3 + 2] = 1f
                uv[k * 2] = x * 0.22f; uv[k * 2 + 1] = y * 0.22f
                val tone = (1.0f + 0.07f * (SN.fbm(x * 0.5f, y * 0.9f, 3, 331) - 0.5f) * 2f) * (1f - 0.10f * sstep(0.6f, 0.13f, y))
                cl[k * 4] = 1.06f * tone; cl[k * 4 + 1] = 1.03f * tone; cl[k * 4 + 2] = 0.95f * tone; cl[k * 4 + 3] = 0.60f + 0.40f * sstep(1.84f, 1.25f, y)
            }
            b.grid(rows, cols, p, uv, ref, cl, false)
            b.col(0.36f, 0.27f, 0.21f, 0.85f)
            var x = -33f
            while (x <= 33f) { b.card(x, 0.985f, WALL_Z + 0.03f, 0.085f, 0f, 0f, 0f, 0.855f, 0f, 0f, 0f, 1f); x += 3f }
            b.card(0f, 1.80f, WALL_Z + 0.035f, 34f, 0f, 0f, 0f, 0.055f, 0f, 0f, 0f, 1f)
            mWall = b.build()
        }
        // ---- toit du mur : pan de tuiles, tuiles rondes, faîtière
        run {
            b.clear()
            b.col(0.33f, 0.37f, 0.43f, 0.85f)
            b.card(0f, 2.07f, WALL_Z + 0.33f, 34f, 0f, 0f, 0f, 0.25f, -0.31f, 0f, 0.78f, 0.62f)
            b.col(0.20f, 0.22f, 0.26f, 0.7f)
            b.card(0f, 1.795f, WALL_Z + 0.64f, 34f, 0f, 0f, 0f, 0.035f, 0f, 0f, 0f, 1f)
            var x = -33.9f
            while (x <= 33.9f) {
                val k = 0.92f + rnd.nextFloat() * 0.16f
                b.tube(x, 2.33f, WALL_Z + 0.02f, x, 1.83f, WALL_Z + 0.65f, 0.055f, 0.055f, 5, rows = 2, color = { t -> b.col(0.40f * k, 0.44f * k, 0.51f * k, 0.75f + 0.25f * t) })
                x += 0.30f
            }
            b.tube(-34f, 2.37f, WALL_Z, 34f, 2.37f, WALL_Z, 0.105f, 0.105f, 7, rows = 2, color = { b.col(0.36f, 0.40f, 0.47f, 1f) })
            mRoof = b.build()
        }
        // ---- arbres : cerisiers en fleurs derrière le mur, pins taillés sur les côtés, coussins d'azalées au pied du mur
        val wood = MB(); val blob = MB(); val card = MB(); val needle = MB()
        val pinkD = floatArrayOf(0.94f, 0.52f, 0.68f); val pinkB = floatArrayOf(1.14f, 0.88f, 0.95f)
        val whiteD = floatArrayOf(0.96f, 0.70f, 0.78f); val whiteB = floatArrayOf(1.16f, 1.02f, 1.04f)
        assets.maple(wood, blob, card, -9.2f, -17.8f, 1.45f, pinkD, pinkB, 61)
        assets.maple(wood, blob, card, 10.2f, -20.0f, 1.6f, whiteD, whiteB, 67)
        assets.maple(wood, blob, card, -21f, -22f, 1.35f, whiteD, whiteB, 71)
        assets.maple(wood, blob, card, 23f, -24f, 1.45f, pinkD, pinkB, 73)
        assets.maple(wood, blob, card, -34f, -31f, 1.6f, pinkD, pinkB, 79)
        assets.maple(wood, blob, card, 36f, -33f, 1.6f, whiteD, whiteB, 83)
        assets.pine(wood, blob, needle, -15.5f, -17f)
        assets.pine(wood, blob, needle, 16.5f, -17.5f)
        val az = floatArrayOf(-12.4f, -12.2f, 1.25f, -9.6f, -12.5f, 0.85f, -6.9f, -12.3f, 1.05f, 6.2f, -12.4f, 0.95f, 9.0f, -12.2f, 1.3f, 12.3f, -12.5f, 0.9f,
            -17.5f, -12.1f, 1.4f, 18f, -12.2f, 1.35f, -24f, -12.2f, 1.2f, 25f, -12.3f, 1.25f)
        for (q in 0 until az.size / 3) {
            val x = az[q * 3]; val z = az[q * 3 + 1]; val s = az[q * 3 + 2]; val y = GROUND + s * 0.35f
            blob.blob(x, y, z, s, s * 0.62f, s * 0.85f, 700 + q, 0.07f, 9, 14, flatBottom = -0.55f) { _, ny, _, n ->
                val k = 0.75f + 0.25f * n
                blob.col(0.28f * k, 0.46f * k, 0.18f * k, 0.55f + 0.45f * sstep(-0.6f, 0.6f, ny)) }
            assets.foliageCards(card, x, y, z, s, s * 0.62f, s * 0.85f, 46, 0.30f, 0.38f, 800 + q, floatArrayOf(0.32f, 0.54f, 0.20f), 0.18f, flatBottom = -0.4f)
            if (q % 3 != 1) assets.foliageCards(card, x, y, z, s * 1.01f, s * 0.63f, s * 0.86f, 26, 0.16f, 0.2f, 900 + q,
                if (q % 2 == 0) floatArrayOf(1.35f, 0.62f, 0.82f) else floatArrayOf(1.30f, 1.20f, 1.16f), 0.12f, flatBottom = -0.1f)
        }
        mWood = wood.build(); mBlobs = blob.build(); mCards = card.build(); mNeedles = needle.build()
        // ---- herbe et pâquerettes au premier plan
        run {
            b.clear()
            for (q in 0 until 3400) {
                val z = 3.78f + 4.2f * rnd.nextFloat().pow(1.5f)
                val x = (rnd.nextFloat() + rnd.nextFloat() - 1f) * 7.5f
                if (SN.fbm(x * 0.8f, z * 0.8f, 2, 171) < 0.34f) continue
                ZenDecor.blade(b, x, GROUND, z, 0.07f + rnd.nextFloat() * 0.12f, 0.010f + rnd.nextFloat() * 0.006f, rnd.nextFloat() * TAU, (rnd.nextFloat() - 0.5f) * 0.6f,
                    0.48f, 0.66f, 0.20f, 0.75f + rnd.nextFloat() * 0.4f)
            }
            for (q in 0 until 60) {
                val z = 3.9f + rnd.nextFloat() * 3.4f; val x = (rnd.nextFloat() + rnd.nextFloat() - 1f) * 7f
                if (q % 3 == 0) ZenDecor.daisy(b, x, GROUND + 0.06f + rnd.nextFloat() * 0.06f, z, rnd.nextFloat() * 360f, 1.1f, 0.9f, 0.3f)
                else ZenDecor.daisy(b, x, GROUND + 0.06f + rnd.nextFloat() * 0.06f, z, rnd.nextFloat() * 360f, 1.1f, 1.08f, 1.0f)
            }
            mGrass = b.build()
        }
        // ---- lointain : lisière de printemps, collines bleutées
        b.clear()
        run {
            val tr = Random(271)
            for (q in 0 until 120) {
                val x = (tr.nextFloat() - 0.5f) * 270f; val z = -50f - tr.nextFloat() * 60f
                val gh = groundH(x, z); val s = 1.7f + tr.nextFloat() * 1.9f
                val tone = 0.72f + tr.nextFloat() * 0.34f
                val pink = tr.nextFloat() < 0.24f
                val cr = if (pink) 0.92f * tone else 0.27f * tone; val cg = if (pink) 0.62f * tone else 0.45f * tone; val cbl = if (pink) 0.72f * tone else 0.20f * tone
                val trunkH = s * (0.9f + tr.nextFloat() * 0.5f)
                b.tube(x, gh - 0.3f, z, x + (tr.nextFloat() - 0.5f) * 0.6f, gh + trunkH, z, s * 0.11f, s * 0.07f, 5, rows = 2, color = { b.col(0.34f, 0.27f, 0.22f, 0.8f) })
                val lobes = 4 + tr.nextInt(3)
                for (l in 0 until lobes) {
                    val a = l * TAU / lobes + tr.nextFloat() * 0.9f
                    val d = if (l == 0) 0f else s * (0.45f + tr.nextFloat() * 0.35f)
                    val ls = s * (if (l == 0) 0.95f else 0.55f + tr.nextFloat() * 0.3f)
                    val ly = gh + trunkH + (if (l == 0) s * 0.55f else s * (tr.nextFloat() * 0.5f - 0.05f))
                    val k = 0.9f + tr.nextFloat() * 0.2f
                    b.blob(x + cos(a) * d, ly, z + sin(a) * d * 0.6f, ls, ls * 0.82f, ls, 271 * 13 + q * 7 + l, 0.20f, 7, 10, flatBottom = -0.5f) { _, ny, _, n ->
                        val kk = k * (0.86f + 0.28f * n)
                        b.col(cr * kk, cg * kk, cbl * kk, 0.50f + 0.50f * sstep(-0.5f, 0.6f, ny)) }
                }
            }
        }
        ZenDecor.ridges(b, 3, -200f, 75f, 0.34f, 0.46f, 0.58f, 281, 0.8f)
        mFar = b.build()
    }

    // ================================================================ évènements du jeu (thread GL)
    /** Nouvelle plante construite par le jeu : la scène relit pousses et fleurs à la prochaine image. */
    fun onNewPlant() { plantDirty = true }

    private fun findShoot(br: Branch): TShoot? { for (i in 0 until nShoots) if (shoots[i].br === br) return shoots[i]; return null }

    private fun plantNow(out: FloatArray) { Matrix.setIdentityM(out, 0); Matrix.rotateM(out, 0, g.turntable, 0f, 1f, 0f) }
    private fun toWorld(m: FloatArray, x: Float, y: Float, z: Float) { v4[0] = x; v4[1] = y; v4[2] = z; v4[3] = 1f; Matrix.multiplyMV(o4, 0, m, 0, v4, 0) }
    private fun toScreen(x: Float, y: Float, z: Float): Boolean {
        val w = vp[3] * x + vp[7] * y + vp[11] * z + vp[15]
        if (w <= 0.01f) return false
        scr[0] = ((vp[0] * x + vp[4] * y + vp[8] * z + vp[12]) / w * 0.5f + 0.5f) * viewW
        scr[1] = (1f - ((vp[1] * x + vp[5] * y + vp[9] * z + vp[13]) / w * 0.5f + 0.5f)) * viewH
        return true
    }
    private fun ui(type: Float, wx: Float, wy: Float, wz: Float, v: Float, extra: Float = 0f) {
        if (toScreen(wx, wy, wz)) g.zenUi.add(floatArrayOf(type, scr[0], scr[1], v, extra)) else g.zenUi.add(floatArrayOf(type, -1f, -1f, v, extra))
    }

    /** Le jeu coupe [br] en [cut] (repère de la plante) — appelé AVANT qu'il ne raccourcisse la branche. */
    fun onCut(br: Branch, cut: Vec3) {
        val s = findShoot(br) ?: return
        if (s.state != 0) return
        val cd = s.dx * cut.x + s.dy * cut.y + s.dz * cut.z
        val tipD = s.dx * br.b.x + s.dy * br.b.y + s.dz * br.b.z
        val rem = max(0.06f, tipD - cd)
        s.state = 1; s.cutD = cd; s.t = 0f
        spawnPiece(s, true, cd, cut.x + s.dx * rem * 0.5f, cut.y + s.dy * rem * 0.5f, cut.z + s.dz * rem * 0.5f, rem * 0.5f)
        plantNow(mR)
        toWorld(mR, cut.x, cut.y, cut.z)
        val wx = o4[0]; val wy = o4[1]; val wz = o4[2]
        fx.impact(wx, wy, wz, 1f, 0.92f, 0.62f, 0.20f)
        repeat(3) { fx.chip(wx, wy, wz, 0.90f, 0.74f, 0.50f, 0.035f) }
        if (g.tool.id == SWORD_ID) fx.fireCut(wx, wy, wz + 0.05f, 0.6f)   // Épée de feu : petites flammèches et braises
        toWorld(mR, cut.x + s.dx * rem * 0.6f, cut.y + s.dy * rem * 0.6f, cut.z + s.dz * rem * 0.6f)
        repeat(5) { val k = 0.85f + Random.nextFloat() * 0.3f
            fx.leaf(o4[0], o4[1], o4[2], 1.02f * k, (0.52f + Random.nextFloat() * 0.2f) * k, 0.18f * k, ZenFx.T_LEAF, 0.075f, 0.8f) }
    }

    /** Brindille qui tombe avec sa pousse mère (entière). */
    fun onDetach(br: Branch) {
        val s = findShoot(br) ?: return
        if (s.state != 0) return
        s.state = 2
        spawnPiece(s, false, 0f, (br.a.x + br.b.x) / 2f, (br.a.y + br.b.y) / 2f, (br.a.z + br.b.z) / 2f, s.len * 0.5f)
    }

    private fun spawnPiece(s: TShoot, clip: Boolean, cd: Float, lx: Float, ly: Float, lz: Float, half: Float) {
        var p = pieces[0]; var best = Float.MAX_VALUE
        for (i in 0 until MAX_PIECES) { val q = pieces[i]; if (!q.on) { p = q; break }; if (q.life < best) { best = q.life; p = q } }
        p.on = true; p.variant = s.variant; p.len = s.len; p.clip = clip; p.half = half
        System.arraycopy(s.attach, 0, p.attach, 0, 16)
        plantNow(p.plant)
        p.c[0] = -s.dx; p.c[1] = -s.dy; p.c[2] = -s.dz; p.c[3] = cd
        toWorld(p.plant, lx, ly, lz)
        p.cx = o4[0]; p.cy = o4[1]; p.cz = o4[2]; p.x = o4[0]; p.y = o4[1]; p.z = o4[2]
        v4[0] = s.dx; v4[1] = s.dy; v4[2] = s.dz; v4[3] = 0f; Matrix.multiplyMV(o4, 0, p.plant, 0, v4, 0)
        val sp = 1.0f + Random.nextFloat() * 0.9f
        p.vx = o4[0] * sp + (Random.nextFloat() - 0.5f) * 0.9f; p.vy = 1.5f + Random.nextFloat() * 1.3f + max(0f, o4[1]) * 0.8f; p.vz = o4[2] * sp + 0.5f + Random.nextFloat() * 0.6f
        Matrix.setIdentityM(p.orient, 0)
        var ax = Random.nextFloat() - 0.5f; var ay = Random.nextFloat() - 0.5f; var az = Random.nextFloat() - 0.5f + 0.6f
        val al = sqrt(ax * ax + ay * ay + az * az).coerceAtLeast(0.01f); ax /= al; ay /= al; az /= al
        p.ax = ax; p.ay = ay; p.az = az; p.spin = (200f + Random.nextFloat() * 340f) * (if (Random.nextBoolean()) 1f else -1f)
        p.life = 3.2f; p.rest = false; p.scale = 1f
    }

    /** Points gagnés par une coupe (monde). */
    fun onPoints(w: Vec3, pts: Int, mult: Int) = ui(UI_PTS, w.x, w.y, w.z, pts.toFloat(), mult.toFloat())
    fun onPenalty(w: Vec3, pts: Int) = ui(UI_BAD, w.x, w.y, w.z, pts.toFloat())

    /** Plante finie : précision, prime. */
    fun onDone(prec: Int, bonus: Int) {
        doneAge = 0f
        g.zenUi.add(floatArrayOf(UI_DONE, -1f, -1f, prec.toFloat(), bonus.toFloat()))
        fx.flashScreen(0.28f, 1f, 0.97f, 0.82f)
        fx.ring(0f, TOP_Y[kind] * 0.55f, 0.3f, 1f, 0.9f, 0.5f, 5.5f, 1.2f)
        val sf = surf[kind] ?: return
        plantNow(mR)
        for (i in 0 until sf.size / 6 step 2) {
            toWorld(mR, sf[i * 6] + sf[i * 6 + 3] * 0.18f, sf[i * 6 + 1] + sf[i * 6 + 4] * 0.18f, sf[i * 6 + 2] + sf[i * 6 + 5] * 0.18f)
            fx.twinkle(o4[0], o4[1], o4[2], 1f, 0.95f, 0.65f, 0.16f + Random.nextFloat() * 0.14f, 0.5f + Random.nextFloat() * 0.5f)
            if (i % 4 == 0) fx.leaf(o4[0], o4[1], o4[2], 0.50f, 0.80f, 0.28f, ZenFx.T_LEAF, 0.06f, 0.9f)
        }
    }

    /** Arrosage réussi : la plante suivante sortira toute fleurie. */
    fun onBloom() {
        g.zenUi.add(floatArrayOf(UI_BLOOM, -1f, -1f, 100f, 0f))
        fx.flashScreen(0.30f, 1f, 0.86f, 0.92f)
        fx.ring(0f, TOP_Y[kind] * 0.55f, 0.3f, 1f, 0.7f, 0.85f, 5f, 1.2f)
        val sf = surf[kind] ?: return
        plantNow(mR)
        for (i in 0 until sf.size / 6) {
            toWorld(mR, sf[i * 6] + sf[i * 6 + 3] * 0.15f, sf[i * 6 + 1] + sf[i * 6 + 4] * 0.15f, sf[i * 6 + 2] + sf[i * 6 + 5] * 0.15f)
            if (i % 2 == 0) fx.leaf(o4[0], o4[1], o4[2], 1.06f, 0.72f + Random.nextFloat() * 0.2f, 0.86f, ZenFx.T_PETAL, 0.07f, 1.2f)
            else fx.twinkle(o4[0], o4[1], o4[2], 1f, 0.8f, 0.9f, 0.18f, 0.4f + Random.nextFloat() * 0.5f)
        }
    }

    /** Épée de feu : première coupe d'un geste — gerbe de flammes. */
    fun onFlare(w: Vec3) {
        fx.fireBurst(w.x, w.y, w.z + 0.1f, 0.65f)
        fx.flashScreen(0.12f, 1f, 0.66f, 0.3f)
    }

    fun onTchak(w: Vec3) {
        ui(UI_TCHAK, w.x, w.y, w.z, 0f)
        fx.ring(w.x, w.y, w.z, 1f, 0.8f, 0.4f, 3.4f)
        fx.sparks(w.x, w.y, w.z, 1f, 0.8f, 0.4f, 14)
        fx.flashScreen(0.35f, 1f, 0.85f, 0.5f)
    }
    fun onNuke() {
        g.zenUi.add(floatArrayOf(UI_NUKE, -1f, -1f, 0f, 0f))
        fx.flashScreen(0.6f, 0.6f, 1f, 0.5f)
    }
    fun onEnd() { g.zenUi.add(floatArrayOf(UI_END, -1f, -1f, 0f, 0f)) }

    // ================================================================ mise à jour (thread GL)
    fun update(dt: Float, dt0: Float) {
        clock += dt0
        popT += dt
        if (doneAge >= 0f) { doneAge += dt0; if (doneAge > 4f) doneAge = -1f }
        outK = if (g.zenLeaving) min(1f, outK + dt * 6f) else 0f
        for (i in 0 until nShoots) { val s = shoots[i]; if (s.state == 1) { s.t += dt; if (s.t > 0.30f) s.state = 2 } }
        for (i in 0 until MAX_PIECES) {
            val p = pieces[i]
            if (!p.on) continue
            p.life -= dt
            if (p.life <= 0f) { p.on = false; continue }
            if (p.life < 0.35f) p.scale = p.life / 0.35f
            if (p.rest) continue
            val dk = 1f - min(1f, 0.7f * dt)
            p.vx *= dk; p.vz *= dk; p.vy -= 8.4f * dt
            p.x += p.vx * dt; p.y += p.vy * dt; p.z += p.vz * dt
            Matrix.setRotateM(mR, 0, p.spin * dt, p.ax, p.ay, p.az)
            Matrix.multiplyMM(mR2, 0, mR, 0, p.orient, 0); System.arraycopy(mR2, 0, p.orient, 0, 16)
            val floor = (if (p.x * p.x + p.z * p.z < 1.72f * 1.72f) 0f else GROUND + 0.02f) + 0.05f
            if (p.y < floor && p.vy < 0f) {
                p.y = floor
                if (p.vy < -1.4f) { p.vy = -p.vy * 0.28f; p.vx *= 0.5f; p.vz *= 0.5f; p.spin *= 0.35f }
                else { p.rest = true; p.life = min(p.life, 1.0f) }
            }
        }
        // l'arrosoir descend pendant la pause d'arrosage, se penche quand on maintient le doigt
        val want = if (g.waterPhase >= 0f && !g.over) 1f else 0f
        canV += ((want - canK) * 60f - canV * 13f) * dt0; canK = (canK + canV * dt0).coerceIn(0f, 1.15f)
        val pouring = want > 0.5f && (g.holding || g.fingerDown)
        canTilt += ((if (pouring) 40f else 7f) - canTilt) * min(1f, dt0 * 9f)
        if (pouring && canTilt > 22f) {
            canModel(mC)
            dropAcc += dt * 150f
            while (dropAcc >= 1f) {
                dropAcc -= 1f
                val a = Random.nextFloat() * TAU; val rr = sqrt(Random.nextFloat()) * 0.11f
                toWorld(mC, -0.88f, 0.39f + cos(a) * rr, sin(a) * rr)
                fx.drop(o4[0], o4[1], o4[2], -0.9f - Random.nextFloat() * 0.5f, -0.4f - Random.nextFloat() * 0.5f, (Random.nextFloat() - 0.5f) * 0.3f,
                    0.62f, 0.84f, 1.0f, 0.030f + Random.nextFloat() * 0.018f, 0.34f + Random.nextFloat() * 0.14f, false)
            }
            sparkCd -= dt
            if (sparkCd <= 0f) {
                sparkCd = 0.07f
                val top = TOP_Y[kind]
                fx.puff((Random.nextFloat() - 0.5f) * 0.9f, top - 0.15f + Random.nextFloat() * 0.3f, 0.3f + Random.nextFloat() * 0.5f, 0.86f, 0.94f, 1f, 0.22f, 0.30f)
                fx.twinkle((Random.nextFloat() - 0.5f) * 1.6f, top * (0.45f + Random.nextFloat() * 0.6f), 0.9f + Random.nextFloat() * 0.5f, 0.75f, 0.92f, 1f, 0.10f, 0.35f)
            }
        }
        // pétales de cerisier portés par le vent
        petalCd -= dt
        if (petalCd <= 0f) {
            petalCd = 0.22f + Random.nextFloat() * 0.3f
            val k = 0.92f + Random.nextFloat() * 0.16f
            fx.emit(ZenFx.PK_LIT, ZenFx.T_PETAL, -7f + Random.nextFloat() * 11f, 5.2f + Random.nextFloat() * 2.5f, -4f + Random.nextFloat() * 9f,
                0.9f + Random.nextFloat() * 0.8f, -0.5f - Random.nextFloat() * 0.3f, (Random.nextFloat() - 0.5f) * 0.5f,
                8f, 0.055f + Random.nextFloat() * 0.03f, 0.06f, 1.08f * k, 0.80f * k, 0.90f * k, 1f, 0.35f, 0.5f, ZenFx.F_FLUTTER or ZenFx.F_GROUND)
        }
        fx.update(dt, dt0)
    }

    // ================================================================ rendu (thread GL)
    private fun rebuildPlant() {
        plantDirty = false
        kind = g.shapeKind.coerceIn(0, SHAPES - 1)
        popT = if (g.bushScale < 1f) 0f else 9f
        outK = 0f
        nShoots = 0
        for (i in 0 until g.branches.size) {
            val br = g.branches[i]
            if (br.structural || !br.outside || nShoots >= MAX_SHOOTS) continue
            val s = shoots[nShoots++]
            s.br = br; s.state = if (br.alive) 0 else 2; s.t = 0f; s.seed = br.seed
            var dx = br.b.x - br.a.x; var dy = br.b.y - br.a.y; var dz = br.b.z - br.a.z
            val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.01f); dx /= len; dy /= len; dz /= len
            s.dx = dx; s.dy = dy; s.dz = dz; s.len = len
            s.variant = if (br.parent != null) 3 else (br.seed * 3f).toInt().coerceIn(0, 2)
            var e1x = -dz; var e1y = 0f; var e1z = dx
            if (abs(dy) > 0.95f) { e1x = 1f; e1z = 0f }
            val el = sqrt(e1x * e1x + e1y * e1y + e1z * e1z); e1x /= el; e1y /= el; e1z /= el
            val e2x = e1y * dz - e1z * dy; val e2y = e1z * dx - e1x * dz; val e2z = e1x * dy - e1y * dx
            val a = br.seed * TAU; val ca = cos(a); val sa = sin(a)
            val m = s.attach
            m[0] = e1x * ca + e2x * sa; m[1] = e1y * ca + e2y * sa; m[2] = e1z * ca + e2z * sa; m[3] = 0f
            m[4] = dx; m[5] = dy; m[6] = dz; m[7] = 0f
            m[8] = -e1x * sa + e2x * ca; m[9] = -e1y * sa + e2y * ca; m[10] = -e1z * sa + e2z * ca; m[11] = 0f
            m[12] = br.a.x; m[13] = br.a.y; m[14] = br.a.z; m[15] = 1f
        }
        // fleurs : deux teintes par plante (rouges pour le cœur)
        nFlowers = 0
        val palA = if (kind == 5) 5 else g.bushesDone % 5
        val palB = if (kind == 5) 0 else (g.bushesDone + 1 + g.bushesDone / 5) % 5
        val rnd = Random(g.bushesDone * 77 + kind)
        for (i in 0 until g.tufts.size) {
            val t = g.tufts[i]
            if (!t.flower || nFlowers >= MAX_FLOWERS) continue
            val n = t.nrm
            var nx = n.x + (rnd.nextFloat() - 0.5f) * 0.5f; var ny = n.y + (rnd.nextFloat() - 0.5f) * 0.5f + 0.15f; var nz = n.z + (rnd.nextFloat() - 0.5f) * 0.5f
            val nl = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.01f); nx /= nl; ny /= nl; nz /= nl
            var e1x = -nz; var e1y = 0f; var e1z = nx
            if (abs(ny) > 0.95f) { e1x = 1f; e1z = 0f }
            val el = sqrt(e1x * e1x + e1y * e1y + e1z * e1z); e1x /= el; e1y /= el; e1z /= el
            val e2x = e1y * nz - e1z * ny; val e2y = e1z * nx - e1x * nz; val e2z = e1x * ny - e1y * nx
            val s = 0.105f + rnd.nextFloat() * 0.045f
            val o = nFlowers * 16; val m = flAttach
            m[o] = e1x * s; m[o + 1] = e1y * s; m[o + 2] = e1z * s; m[o + 3] = 0f
            m[o + 4] = nx * s; m[o + 5] = ny * s; m[o + 6] = nz * s; m[o + 7] = 0f
            m[o + 8] = e2x * s; m[o + 9] = e2y * s; m[o + 10] = e2z * s; m[o + 11] = 0f
            m[o + 12] = t.pos.x + n.x * 0.10f; m[o + 13] = t.pos.y + n.y * 0.10f; m[o + 14] = t.pos.z + n.z * 0.10f; m[o + 15] = 1f
            flPal[nFlowers] = if (rnd.nextFloat() < 0.62f) palA else palB
            nFlowers++
        }
    }

    private fun canModel(out: FloatArray) {
        val e = canK
        Matrix.setIdentityM(out, 0)
        Matrix.translateM(out, 0, 1.24f + (1f - e) * 0.6f, TOP_Y[kind] + 1.12f + (1f - e) * 3.4f + sin(clock * 2.1f) * 0.035f, 0.42f)
        Matrix.rotateM(out, 0, canTilt, 0f, 0f, 1f)
    }

    private fun setupCamera(r: GardenRenderer) {
        val land = viewW > viewH
        val aspect = viewW / max(1f, viewH)
        val t = (g.elapsed / 1.4f).coerceIn(0f, 1f); val e = 1f - (1f - t) * (1f - t) * (1f - t)
        var cy = if (land) 2.55f else 3.05f; var cz = if (land) 7.7f else 10.9f
        // portrait étroit : assez large pour voir les pousses des côtés
        var fov = if (land) 40f else (2f * Math.toDegrees(atan(2.32f / (cz * aspect)).toDouble()).toFloat()).coerceIn(46f, 52f)
        cz += (1f - e) * 2.8f; cy += (1f - e) * 1.0f
        if (doneAge in 0f..1.2f) fov *= 1f - 0.05f * sin(doneAge / 1.2f * PI.toFloat())   // petit élan vers la plante finie
        val sh = g.shake * 0.004f
        val sx = if (sh > 0f) (Random.nextFloat() - 0.5f) * sh else 0f; val sy = if (sh > 0f) (Random.nextFloat() - 0.5f) * sh else 0f
        camera(r, sx, cy + sy, cz, 0f, if (land) 1.72f else 1.9f, 0f, fov)
    }

    fun render(r: GardenRenderer) {
        r.clearColor[0] = 0.86f; r.clearColor[1] = 0.92f; r.clearColor[2] = 0.97f
        if (!begin(r)) return
        val L = litU ?: return; val C = cutU ?: return
        if (gravGen != gen) { gravGen = gen; gravU = SliceGpu.shaders?.gravel?.let { ZLit(it) }; rocksLoc = gravU?.p?.u("uRocks") ?: -1 }
        setupCamera(r)
        if (plantDirty) rebuildPlant()

        // ---- matrices : socle (rotation), plante (rotation + ressort d'arrivée / de départ)
        plantNow(mB)
        val pop = if (popT < 2f) (1f - exp(-9f * popT) * cos(popT * 15f)).coerceAtLeast(0.02f) else 1f
        val out = 1f - outK * outK
        val cheer = if (doneAge in 0f..0.6f) 1f + 0.05f * sin(doneAge / 0.6f * PI.toFloat()) else 1f
        val ps = (pop * out * cheer).coerceAtLeast(0.001f)
        System.arraycopy(mB, 0, mP, 0, 16); Matrix.scaleM(mP, 0, ps, ps * (2f - cheer), ps)
        val showPlant = ps > 0.02f

        // ---------------------------------------------------------------- 1) socle, pot, plante
        useLit(L)
        litTex(L, assets.tStone)
        litSet(L, mB, ident, 1f, 1f, 1f, 8f, 1f, 1f, 1f, 1f, 1f, 24f, 0.14f, 0.25f, 0.25f, 0f, 0f, 1f)
        mPlinth.bind(gen); mPlinth.draw()
        litTex(L, assets.tWhite)
        litSet(L, mB, ident, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 70f, 0.75f, 0.3f, 0.5f, 0f, 0f, 1f)
        mPot.bind(gen); mPot.draw()
        if (canK > 0.02f) {
            canModel(mC)
            litSet(L, mC, ident, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 80f, 0.85f, 0.3f, 0.6f, 0f, 0f, 0.5f)
            mCan.bind(gen); mCan.draw()
        }
        if (showPlant) {
            litTex(L, assets.tNoise)
            litSet(L, mP, ident, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 10f, 0.01f, 0.5f, 0.15f, 0.3f, 0f, 1f)
            solid[kind]!!.bind(gen); solid[kind]!!.draw()
            if (nFlowers > 0) {
                litTex(L, assets.tWhite)
                litSet(L, mP, ident, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 30f, 0.22f, 0.55f, 0.6f, 0.6f, 0f, 0.85f)
                for (pal in 0 until PALETTES) {
                    var bound = false
                    for (i in 0 until nFlowers) {
                        if (flPal[i] != pal) continue
                        if (!bound) { flowerM[pal]!!.bind(gen); bound = true }
                        GLES20.glUniformMatrix4fv(L.attach, 1, false, flAttach, i * 16)
                        flowerM[pal]!!.draw()
                    }
                }
            }
            // petites feuilles (détourées)
            useLit(C); alphaRef(C, 0.42f); wind(C, 0.7f, 0.006f)
            litTex(C, assets.tFoliage)
            litSet(C, mP, ident, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 16f, 0.015f, 0.38f, 0.10f, 0.45f, 0f, -1f)
            leafCards[kind]!!.bind(gen); leafCards[kind]!!.draw()
            // pousses mortes : entières, ou moignon qui rentre (plan de coupe)
            alphaRef(C, 0f); wind(C, 0.7f, 0.016f)
            litTex(C, tDry)
            var last = -1
            for (i in 0 until nShoots) {
                val s = shoots[i]
                if (s.state == 2) continue
                var sc = s.len
                if (s.state == 1) { val k = 1f - (s.t / 0.30f).coerceIn(0f, 1f); sc *= k * k
                    clipA[0] = s.dx; clipA[1] = s.dy; clipA[2] = s.dz; clipA[3] = -s.cutD; clipPlanes(C, clipA, null) }
                else clipPlanes(C, null, null)
                if (sc < 0.01f) continue
                val glow = if (s.state == 0) 0.10f + 0.07f * sin(clock * 3.2f + s.seed * 20f) else 0f
                litSet(C, mP, s.attach, sc, sc, sc, 1f, 1f, 1f, 1f, 1f, 1f, 16f, 0.06f, 0.5f, 0.16f, 0.30f, glow, 0.9f)
                val m = twig[s.variant]!!
                if (last != s.variant) { m.bind(gen); last = s.variant }
                m.draw()
            }
        } else { useLit(C); litTex(C, tDry) }
        // morceaux coupés qui tombent
        alphaRef(C, 0f); wind(C, 999f, 0f)
        litTex(C, tDry)
        for (i in 0 until MAX_PIECES) {
            val p = pieces[i]
            if (!p.on || p.scale <= 0.01f) continue
            Matrix.setIdentityM(mT, 0); Matrix.translateM(mT, 0, p.x, p.y, p.z)
            Matrix.multiplyMM(mA, 0, mT, 0, p.orient, 0)
            if (p.scale < 0.999f) Matrix.scaleM(mA, 0, p.scale, p.scale, p.scale)
            Matrix.translateM(mA, 0, -p.cx, -p.cy, -p.cz)
            Matrix.multiplyMM(mM, 0, mA, 0, p.plant, 0)
            clipPlanes(C, if (p.clip) p.c else null, null)
            litSet(C, mM, p.attach, p.len, p.len, p.len, 1f, 1f, 1f, 1f, 1f, 1f, 16f, 0.06f, 0.5f, 0.16f, 0.30f, 0.06f, 0.9f)
            val m = twig[p.variant]!!
            m.bind(gen); m.draw()
        }
        clipPlanes(C, null, null)

        // ---------------------------------------------------------------- 2) jardin
        drawDecor(L, C)
        drawSky(tSkyT)

        // ---------------------------------------------------------------- 3) ombres, papillons, particules
        val shK = (ps.coerceAtMost(1f))
        fx.shadowQuad(-0.25f, GROUND + 0.05f, -0.30f, 2.75f, 0f, 0f, 2.35f, 0.30f)                         // socle
        if (showPlant) {
            fx.shadowQuad(-0.95f, GROUND + 0.055f, -1.25f, 2.5f * shK, 0f, 0f, 2.1f * shK, 0.26f * shK)       // plante, sur le gravier
            fx.shadowQuad(-0.22f, 0.02f, -0.28f, 1.35f * shK, 0f, 0f, 1.25f * shK, 0.34f * shK)               // plante, sur le socle
        }
        for (i in 0 until MAX_PIECES) {
            val p = pieces[i]
            if (!p.on) continue
            val onBase = p.x * p.x + p.z * p.z < 1.72f * 1.72f
            val fy = if (onBase) 0.02f else GROUND + 0.05f
            val hgt = (p.y - fy).coerceAtLeast(0f)
            val k = (1f - hgt / 3.5f).coerceIn(0f, 1f) * p.scale
            if (k > 0.02f) fx.shadowQuad(p.x - hgt * 0.25f, fy, p.z - hgt * 0.3f, (0.16f + p.half * 0.8f) * (1.2f - 0.3f * k), 0f, 0f, 0.20f * (1.2f - 0.3f * k), 0.28f * k)
        }
        if (canK > 0.5f) fx.shadowQuad(0.9f, GROUND + 0.055f, -0.6f, 0.8f, 0f, 0f, 0.6f, 0.12f * canK.coerceAtMost(1f))
        butterflies()
        drawFx()
        drawScreen(0.16f)
        end()
    }

    private val wingCol = floatArrayOf(1.10f, 0.95f, 0.35f, 1.10f, 1.08f, 1.02f, 0.62f, 0.86f, 1.10f, 1.10f, 0.66f, 0.84f)
    private fun butterflies() {
        var k = 0
        for (i in 0 until g.critters.size) {
            val c = g.critters[i]
            if (c.bird) continue
            // cap : tangente du cercle parcouru
            val hx = -sin(c.t); val hz = cos(c.t)
            val sx = hz; val sz = -hx
            val flap = sin(clock * 17f + k * 2.1f) * 1.05f
            val cf = cos(flap); val sf = sin(flap)
            val s = 0.085f
            val r = wingCol[(k % 4) * 3]; val gg = wingCol[(k % 4) * 3 + 1]; val b = wingCol[(k % 4) * 3 + 2]
            for (side in -1..1 step 2) {
                val ax = sx * cf * side * s; val ay = sf * s; val az = sz * cf * side * s
                fx.solid.quad(c.pos.x + ax, c.pos.y + ay, c.pos.z + az, ax, ay, az, hx * s * 0.9f, 0f, hz * s * 0.9f, -sx * sf * side, cf, -sz * sf * side,
                    ZenFx.tu0(ZenFx.T_PETAL), ZenFx.tv0(ZenFx.T_PETAL), ZenFx.tu1(ZenFx.T_PETAL), ZenFx.tv1(ZenFx.T_PETAL), r, gg, b, 1f, 0f)
            }
            k++
        }
    }

    private fun drawDecor(L: ZLit, C: ZLit) {
        val a = assets
        useLit(L)
        litTex(L, a.tGrass); litDecor(L, mTerrain, 8f, 0.03f, 0.3f, 0.15f, 0.05f)
        litTex(L, a.tStone); litDecor(L, mStone, 22f, 0.12f, 0.25f, 0.25f, 0f)
        litTex(L, a.tNoise); litDecor(L, mWall, 8f, 0.02f, 0.35f, 0.10f, 0f)
        litTex(L, a.tWhite)
        litDecor(L, mRoof, 36f, 0.30f, 0.25f, 0.35f, 0f)
        litDecor(L, mWood, 14f, 0.05f, 0.3f, 0.3f, 0f)
        litDecor(L, mFar, 4f, 0f, 0.5f, 0.25f, 0f)
        wind(L, 1.6f, 0.012f)
        litDecor(L, mBlobs, 10f, 0.05f, 0.6f, 0.6f, 0.4f)
        wind(L, GROUND, 0.25f)
        litDecor(L, mGrass, 12f, 0.12f, 0.6f, 0.5f, 0.35f)
        // feuillages détourés
        useLit(C); alphaRef(C, 0.5f); wind(C, 1.6f, 0.012f)
        litTex(C, a.tFoliage); litDecor(C, mCards, 14f, 0.1f, 0.6f, 0.22f, 0.55f, 0.85f)
        litTex(C, a.tNeedle); litDecor(C, mNeedles, 14f, 0.1f, 0.6f, 0.22f, 0.5f, 0.85f)
        alphaRef(C, 0f)
        // gravier ratissé (décalage de profondeur : il est posé sur la pelouse)
        val G = gravU
        if (G != null) {
            useLit(G)
            litTex(G, a.tNoise)
            if (rocksLoc >= 0) GLES20.glUniform4fv(rocksLoc, 5, rocks, 0)
            GLES20.glEnable(GLES20.GL_POLYGON_OFFSET_FILL); GLES20.glPolygonOffset(-2f, -6f)
            litDecor(G, mGravel, 20f, 0.05f, 0.2f, 0f, 0f)
            GLES20.glDisable(GLES20.GL_POLYGON_OFFSET_FILL)
        }
    }
}
