package com.goodbrainrot.app.ui.garden

import android.opengl.GLES20
import android.opengl.Matrix
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// ===========================================================================
// Jardinier Zen — TRANCHE en vraie 3D : le jardin zen au soleil couchant, les
// objets lancés (maillages éclairés), la coupe qui suit le geste (plans de
// coupe dans le shader + face de coupe qui montre l'intérieur), les morceaux
// qui se séparent, jus / copeaux / feuilles / pétales, traînée de lame,
// ombres au sol, caméra (arrivée, ralenti zoomé, secousse, fin).
// Les règles (points, vies, combos, re-coupes) restent dans GardenWorld :
// cette scène ne fait que montrer. Aucune allocation par image.
// ===========================================================================

/** Ce qu'il faut pour dessiner un objet (ou un morceau d'objet) coupable. */
internal class SVis {
    var kind = 0; var fruit = 0
    var r = 0.1f; var fullLen = 1f; var s0 = 0f; var s1 = 1f
    /** Plans de coupe (repère objet) : on jette ce qui est du côté positif. c0 = bout bas, c1 = bout haut. */
    val c0 = floatArrayOf(0f, 0f, 0f, -1f); val c1 = floatArrayOf(0f, 0f, 0f, -1f)
    var has0 = false; var has1 = false
    var spin = 0f; var spinV = 0f; var tumble = 0f; var tumbleV = 0f
    var seed = 0f; var fresh = 0f
    /** Épée de feu : bord de la face de coupe encore rougeoyant (1 -> 0). */
    var ember = 0f
    var comX = 0f; var comY = 0f; var comZ = 0f
    fun copyFrom(o: SVis) {
        kind = o.kind; fruit = o.fruit; r = o.r; fullLen = o.fullLen; s0 = o.s0; s1 = o.s1
        System.arraycopy(o.c0, 0, c0, 0, 4); System.arraycopy(o.c1, 0, c1, 0, 4); has0 = o.has0; has1 = o.has1
        spin = o.spin; spinV = o.spinV; tumble = o.tumble; tumbleV = o.tumbleV; seed = o.seed; fresh = o.fresh; ember = o.ember
        comX = o.comX; comY = o.comY; comZ = o.comZ
    }
}

/** Morceau qui ne se coupe plus (moitié de fruit, débris, nid, abeille) : orientation libre, rebondit sur la pelouse. */
internal class SPart {
    val v = SVis()
    var x = 0f; var y = 0f; var z = 0f; var vx = 0f; var vy = 0f; var vz = 0f
    val orient = FloatArray(16)
    var wx = 0f; var wy = 0f; var wz = 0f; var wDamp = 0.3f
    var life = 0f; var maxLife = 1f; var grav = 9.5f
    var mode = 0          // 0 morceau, 1 abeille étourdie, 2 abeille qui pique
    var bounces = 0
    var scale = 1f
}

internal class SliceScene(private val g: GardenGame) {
    companion object {
        const val K_BRANCH = 0; const val K_BLOSSOM = 1; const val K_LOG = 2; const val K_BAMBOO = 3; const val K_NEST = 4; const val K_BEE = 5; const val K_FRUIT = 6
        /** Évènements vers l'interface ([GardenGame.sliceUi]) : [type, x écran, y écran, valeur, extra]. */
        const val UI_PTS = 1f; const val UI_FRUIT = 2f; const val UI_BEE_OK = 3f; const val UI_NEST_OK = 4f; const val UI_STING = 5f
        const val UI_NEST_BAD = 6f; const val UI_COMBO = 7f; const val UI_TCHAK = 8f; const val UI_NUKE = 9f; const val UI_END = 10f

        /** Jus : pomme, orange, citron, poire, pastèque, fraise. */
        private val JUICE = arrayOf(floatArrayOf(1f, 0.86f, 0.52f), floatArrayOf(1f, 0.55f, 0.08f), floatArrayOf(1f, 0.90f, 0.22f),
            floatArrayOf(0.97f, 0.94f, 0.60f), floatArrayOf(1f, 0.16f, 0.20f), floatArrayOf(0.95f, 0.08f, 0.16f))
        /** Matériau des peaux (brillance, spéculaire, enveloppe, liseré) et sous-surface. */
        private val SKIN_MAT = arrayOf(floatArrayOf(110f, 0.85f, 0.15f, 0.6f, 0.15f), floatArrayOf(45f, 0.45f, 0.2f, 0.5f, 0.22f),
            floatArrayOf(50f, 0.5f, 0.2f, 0.5f, 0.22f), floatArrayOf(60f, 0.45f, 0.2f, 0.5f, 0.15f), floatArrayOf(90f, 0.65f, 0.15f, 0.5f, 0.1f),
            floatArrayOf(80f, 0.75f, 0.2f, 0.55f, 0.25f))
        // lumière principale (avant droite, chaude) et soleil couchant (derrière, à gauche)
        private const val KX = 0.4355f; private const val KY = 0.7259f; private const val KZ = 0.5323f
        private const val SX = -0.222f; private const val SY = 0.165f; private const val SZ = -0.961f
        private const val HIVE_S = 0.52f
        private const val P_N = 640
        private const val F_GROUND = 1; private const val F_SPLAT = 2; private const val F_FLUTTER = 4; private const val F_STREAK = 8; private const val F_FLAT = 16; private const val F_FLAME = 32
        private const val PK_LIT = 0; private const val PK_DROP = 1; private const val PK_ADD = 2; private const val PK_SOFT = 3
        private const val T_LEAF = 0; private const val T_PETAL = 1; private const val T_CHIP = 2; private const val T_DISC = 3; private const val T_STAR = 4
        private const val T_RING = 5; private const val T_BEAM = 6; private const val T_PUFF = 7; private const val T_LINE = 8; private const val T_SEED = 9
        private const val T_MAPLE = 10; private const val T_VIGN = 11; private const val T_DROP = 12; private const val T_FLAME = FireFx.T_FLAME
        private const val TRAIL_N = 72; private const val TRAIL_T = 0.2f
    }

    // ---------------------------------------------------------------- ressources (fil d'arrière-plan)
    // (partagés entre les parties : la deuxième partie démarre tout de suite)
    private lateinit var assets: SliceAssets
    @Volatile private var assetsReady = false
    @Volatile private var loadFailed = false
    private var progGen = -1
    private var lit: LitU? = null; private var cut: LitU? = null; private var gravel: LitU? = null; private var water: LitU? = null
    private var cap: CapU? = null; private var fx: FxU? = null; private var sky: SProg? = null
    /** Vrai quand tout est prêt à dessiner (le temps de jeu ne court qu'à partir de là). */
    val ready: Boolean get() = assetsReady && lit != null

    private class LitU(val p: SProg) {
        val vp = p.u("uVP"); val model = p.u("uModel"); val attach = p.u("uAttach"); val scale = p.u("uScale"); val uv = p.u("uUvScale"); val wind = p.u("uWind")
        val tex = p.u("uTex"); val tint = p.u("uTint"); val mat = p.u("uMat"); val transl = p.u("uTransl"); val emis = p.u("uEmis"); val back = p.u("uBack")
        val clip0 = p.u("uClip0"); val clip1 = p.u("uClip1"); val node = p.u("uNode"); val aref = p.u("uAlphaRef")
        val sky = p.u("uSky"); val time = p.u("uTime"); val rocks = p.u("uRocks")
    }
    private class CapU(val p: SProg) {
        val vp = p.u("uVP"); val model = p.u("uModel"); val cc = p.u("uCapC"); val cu = p.u("uCapU"); val cv = p.u("uCapV"); val cn = p.u("uCapN")
        val clip0 = p.u("uClip0"); val clip1 = p.u("uClip1"); val scale = p.u("uScale"); val prof = p.u("uProf"); val profP = p.u("uProfP")
        val kind = p.u("uKind"); val node = p.u("uNode"); val seed = p.u("uSeed"); val fresh = p.u("uFresh"); val edge = p.u("uEdge"); val ember = p.u("uEmber")
    }
    private class FxU(val p: SProg) { val vp = p.u("uVP"); val tex = p.u("uTex"); val camF = p.u("uCamF") }

    // ---------------------------------------------------------------- caméra
    private val proj = FloatArray(16); private val view = FloatArray(16); private val vp = FloatArray(16); private val ident = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
    private var rx = 1f; private var ry = 0f; private var rz = 0f; private var ux = 0f; private var uy = 1f; private var uz = 0f; private var bx = 0f; private var by = 0f; private var bz = 1f
    private var ex = 0f; private var ey = 3.6f; private var ez = 8.5f
    private var clock = 0f; private var introT = 0f
    private var zoomK = 0f; private var zoomX = 0f; private var zoomY = 3.1f
    private var viewW = 1f; private var viewH = 1f

    // ---------------------------------------------------------------- objets et effets
    private val parts = ArrayList<SPart>()
    private val spare = ArrayList<SPart>()
    private val solidFx = FxBatch(760); private val softFx = FxBatch(900); private val screenFx = FxBatch(420)
    private val pX = FloatArray(P_N); private val pY = FloatArray(P_N); private val pZ = FloatArray(P_N)
    private val pVx = FloatArray(P_N); private val pVy = FloatArray(P_N); private val pVz = FloatArray(P_N)
    private val pLife = FloatArray(P_N); private val pMax = FloatArray(P_N); private val pSize = FloatArray(P_N); private val pSize1 = FloatArray(P_N)
    private val pRot = FloatArray(P_N); private val pRv = FloatArray(P_N); private val pFlip = FloatArray(P_N); private val pFv = FloatArray(P_N)
    private val pR = FloatArray(P_N); private val pG = FloatArray(P_N); private val pB = FloatArray(P_N); private val pA = FloatArray(P_N)
    private val pGrav = FloatArray(P_N); private val pDrag = FloatArray(P_N)
    private val pTile = IntArray(P_N); private val pKind = IntArray(P_N); private val pFlags = IntArray(P_N)
    private var pNext = 0
    private var leafCd = 0.5f; private var pollenCd = 0f
    private var screenFlash = 0f; private var flashR = 1f; private var flashG = 1f; private var flashB = 1f
    // traînée de lame (pixels écran)
    private val tX = FloatArray(TRAIL_N); private val tY = FloatArray(TRAIL_N); private val tT = FloatArray(TRAIL_N); private val tS = IntArray(TRAIL_N)
    private var tHead = 0; private var tCount = 0; private var tStroke = 0; private var tBreak = true
    private var fingerX = -1f; private var fingerY = -1f; private var fingerDown = false

    // ---------------------------------------------------------------- tampons (aucune allocation par image)
    private val mM = FloatArray(16); private val mA = FloatArray(16); private val mT = FloatArray(16); private val mT2 = FloatArray(16); private val mO = FloatArray(16)
    private val pl0 = FloatArray(4); private val pl1 = FloatArray(4); private val plT = FloatArray(4)
    private val v3 = FloatArray(3); private val w0 = FloatArray(3); private val w1 = FloatArray(3)
    private val rocks = FloatArray(20)
    // coupe en cours (entre beginStickCut et endStickCut)
    private val cutN = FloatArray(3); private var cutD = 0f; private var cutT = 0.5f; private var cutS0 = 0f; private var cutS1 = 1f
    private var cutPx = 0f; private var cutPy = 0f; private var cutPz = 0f; private var gdx = 1f; private var gdy = 0f; private var gdz = 0f
    private var nwx = 0f; private var nwy = 1f; private var nwz = 0f
    private val cutO = FloatArray(16)
    private val proj2 = FloatArray(2)

    init {
        for (i in 0 until 5) { rocks[i * 4] = SliceAssets.ROCKS[i * 3]; rocks[i * 4 + 1] = SliceAssets.ROCKS[i * 3 + 1]; rocks[i * 4 + 2] = SliceAssets.ROCKS[i * 3 + 2] + 0.35f }
        Thread({
            try { val t0 = System.nanoTime(); assets = SliceAssets.obtain(); assetsReady = true
                android.util.Log.i("SliceScene", "garden built in ${(System.nanoTime() - t0) / 1_000_000} ms") }
            catch (t: Throwable) { android.util.Log.e("SliceScene", "assets failed", t); loadFailed = true }
        }, "slice-assets").apply { isDaemon = true; start() }
    }

    // =====================================================================================================  lancement / coupe
    /** Un objet vient d'être lancé : on choisit son allure (branche feuillue, fleurie, bûche, bambou, nid, abeille, fruit). */
    fun onLaunch(f: Flying) {
        val v = SVis(); f.vis = v
        v.seed = Random.nextFloat()
        v.kind = when {
            f.bee -> K_BEE
            f.fruit >= 0 -> K_FRUIT
            f.bamboo -> K_BAMBOO
            f.nest -> K_NEST
            f.leafKind == 1 && f.r < 0.115f -> K_BLOSSOM
            f.r >= 0.12f -> K_LOG
            else -> K_BRANCH
        }
        v.r = f.r; v.fullLen = f.len; v.s0 = 0f; v.s1 = 1f; v.comY = f.len / 2f
        v.spin = Random.nextFloat() * 360f
        v.spinV = (if (Random.nextBoolean()) 1f else -1f) * (50f + Random.nextFloat() * 110f)
        if (v.kind == K_FRUIT) {
            v.fruit = f.fruit.coerceIn(0, 5); v.r = assets.fruitR[v.fruit]; v.comY = 0f
            v.spinV = (if (Random.nextBoolean()) 1f else -1f) * (90f + Random.nextFloat() * 120f)
            v.tumble = (Random.nextFloat() - 0.5f) * 40f; v.tumbleV = (Random.nextFloat() - 0.5f) * 80f
        }
    }

    /** Orientation (sans translation) d'un objet en vol dans [o]. */
    private fun orientOf(f: Flying, v: SVis, o: FloatArray) {
        Matrix.setIdentityM(o, 0)
        when (v.kind) {
            K_FRUIT -> { Matrix.rotateM(o, 0, f.rot * 0.35f, 0f, 0f, 1f); Matrix.rotateM(o, 0, 22f + v.tumble, 1f, 0f, 0f); Matrix.rotateM(o, 0, v.spin, 0f, 1f, 0f) }
            K_BEE -> {
                val face = if (f.vel.x >= 0f) 1f else -1f
                Matrix.rotateM(o, 0, face * 58f, 0f, 1f, 0f); Matrix.rotateM(o, 0, (-f.vel.y * 3f).coerceIn(-25f, 25f), 1f, 0f, 0f)
                Matrix.rotateM(o, 0, sin(clock * 3f + v.seed * 9f) * 8f, 0f, 0f, 1f)
            }
            else -> { Matrix.rotateM(o, 0, f.rot - 90f, 0f, 0f, 1f); Matrix.rotateM(o, 0, v.spin, 0f, 1f, 0f) }
        }
    }

    /** Point de l'écran -> point du monde sur le plan z = [z] (pour placer le plan de coupe). */
    private fun rayZ(r: GardenRenderer, sx: Float, sy: Float, z: Float, out: FloatArray) {
        r.unprojectF(sx, sy, v3)
        val e = r.eye
        val k = if (abs(v3[2]) > 1e-4f) (z - e.z) / v3[2] else 8f
        out[0] = e.x + v3[0] * k; out[1] = e.y + v3[1] * k; out[2] = e.z + v3[2] * k
    }

    /** Normale (monde) du plan qui contient le geste et l'œil, passant par (px, py, pz) ; repli = [fx, fy, fz]. */
    private fun gesturePlane(r: GardenRenderer, sx0: Float, sy0: Float, sx1: Float, sy1: Float, px: Float, py: Float, pz: Float, fx: Float, fy: Float, fz: Float) {
        rayZ(r, sx0, sy0, pz, w0); rayZ(r, sx1, sy1, pz, w1)
        var dx = w1[0] - w0[0]; var dy = w1[1] - w0[1]; var dz = w1[2] - w0[2]
        var l = sqrt(dx * dx + dy * dy + dz * dz)
        if (l < 0.02f) { dx = -fy; dy = fx; dz = 0f; l = sqrt(dx * dx + dy * dy).coerceAtLeast(1e-4f) }
        dx /= l; dy /= l; dz /= l
        gdx = dx; gdy = dy; gdz = dz
        val e = r.eye
        val qx = px - e.x; val qy = py - e.y; val qz = pz - e.z
        var nx = dy * qz - dz * qy; var ny = dz * qx - dx * qz; var nz = dx * qy - dy * qx
        val nl = sqrt(nx * nx + ny * ny + nz * nz)
        if (nl < 1e-5f) { nx = fx; ny = fy; nz = fz } else { nx /= nl; ny /= nl; nz /= nl }
        nwx = nx; nwy = ny; nwz = nz
    }

    /** Coupe d'une branche / d'un bambou en [t] : plan du geste, ramené dans le repère de l'objet (biais limité à 55°). */
    fun beginStickCut(f: Flying, t: Float, sx0: Float, sy0: Float, sx1: Float, sy1: Float, r: GardenRenderer) {
        val v = f.vis ?: return
        orientOf(f, v, cutO)
        cutT = t; cutS0 = v.s0; cutS1 = v.s1
        val yCut = (v.s0 + t * (v.s1 - v.s0)) * v.fullLen
        val ax = cutO[4]; val ay = cutO[5]; val az = cutO[6]
        cutPx = f.pos.x + ax * (yCut - v.comY); cutPy = f.pos.y + ay * (yCut - v.comY); cutPz = f.pos.z + az * (yCut - v.comY)
        gesturePlane(r, sx0, sy0, sx1, sy1, cutPx, cutPy, cutPz, ax, ay, az)
        // monde -> objet : transposée de l'orientation
        var nx = cutO[0] * nwx + cutO[1] * nwy + cutO[2] * nwz
        var ny = cutO[4] * nwx + cutO[5] * nwy + cutO[6] * nwz
        var nz = cutO[8] * nwx + cutO[9] * nwy + cutO[10] * nwz
        if (ny < 0f) { nx = -nx; ny = -ny; nz = -nz }
        if (ny < 0.57f) {
            val h = sqrt(nx * nx + nz * nz).coerceAtLeast(1e-4f)
            nx = nx / h * 0.8216f; nz = nz / h * 0.8216f; ny = 0.57f
        }
        cutN[0] = nx; cutN[1] = ny; cutN[2] = nz; cutD = -ny * yCut
        // normale finale dans le monde (pour pousser les morceaux et orienter les éclats)
        nwx = cutO[0] * nx + cutO[4] * ny + cutO[8] * nz; nwy = cutO[1] * nx + cutO[5] * ny + cutO[9] * nz; nwz = cutO[2] * nx + cutO[6] * ny + cutO[10] * nz
        zoomX = cutPx; zoomY = cutPy
    }

    /** Un des deux morceaux : [child] = morceau resté en vol (re-coupable), sinon débris qui tombe en tournoyant. */
    fun stickPiece(f: Flying, low: Boolean, child: Flying?, cx: Float, cy: Float, vx: Float, vy: Float) {
        val pv = f.vis ?: return
        val part = if (child == null) newPart() else null
        val nv = if (child != null) SVis().also { child.vis = it } else part!!.v
        nv.copyFrom(pv)
        val sc = cutS0 + cutT * (cutS1 - cutS0)
        if (low) { nv.s1 = sc; nv.c1[0] = cutN[0]; nv.c1[1] = cutN[1]; nv.c1[2] = cutN[2]; nv.c1[3] = cutD; nv.has1 = true }
        else { nv.s0 = sc; nv.c0[0] = -cutN[0]; nv.c0[1] = -cutN[1]; nv.c0[2] = -cutN[2]; nv.c0[3] = -cutD; nv.has0 = true }
        nv.comY = (nv.s0 + nv.s1) / 2f * nv.fullLen
        nv.fresh = 1f
        if (sword) nv.ember = 1f
        if (child != null) {
            nv.spinV = pv.spinV * 1.25f + (Random.nextFloat() - 0.5f) * 90f
        } else if (part != null) {
            part.x = cx; part.y = cy; part.z = f.pos.z
            part.vx = vx; part.vy = vy * 0.45f; part.vz = 0.4f + Random.nextFloat() * 0.9f
            System.arraycopy(cutO, 0, part.orient, 0, 16)
            val sg = if (low) 1f else -1f
            part.wx = (Random.nextFloat() - 0.5f) * 3f; part.wy = (Random.nextFloat() - 0.5f) * 4f; part.wz = sg * (2.5f + Random.nextFloat() * 2.5f); part.wDamp = 0.2f
            part.life = 2.4f; part.maxLife = 2.4f; part.grav = 9.5f; part.mode = 0; part.bounces = 0; part.scale = 1f
            parts.add(part)
        }
    }

    /** Éclats de la coupe d'une branche / d'un bambou + points à l'écran. */
    fun endStickCut(f: Flying, pts: Int, r: GardenRenderer) {
        val v = f.vis ?: return
        val x = cutPx; val y = cutPy; val z = cutPz
        impact(x, y, z, 1f, 0.96f, 0.82f, 1f)
        when (v.kind) {
            K_BAMBOO -> {
                repeat(8) { chip(x, y, z, 0.93f, 0.88f, 0.62f, 0.07f) }
                repeat(3) { leaf(x, y, z, 0.55f, 0.78f, 0.30f, T_LEAF, 0.13f) }
            }
            K_LOG -> {
                repeat(12) { chip(x, y, z, 0.90f, 0.72f, 0.48f, 0.10f) }
                repeat(3) { puff(x, y, z, 0.85f, 0.72f, 0.55f, 0.35f) }
            }
            K_BLOSSOM -> {
                repeat(5) { chip(x, y, z, 0.88f, 0.70f, 0.48f, 0.07f) }
                repeat(10) { leaf(x, y, z, 1f, if (Random.nextBoolean()) 0.72f else 0.86f, 0.86f, T_PETAL, 0.09f) }
            }
            else -> {
                repeat(7) { chip(x, y, z, 0.88f, 0.70f, 0.48f, 0.08f) }
                repeat(6) { val k = 0.8f + Random.nextFloat() * 0.35f; leaf(x, y, z, 0.42f * k, 0.70f * k, 0.22f * k, T_LEAF, 0.12f) }
            }
        }
        if (sword) fireCut(x, y, z, if (v.kind == K_LOG) 1.3f else 1f)
        if (g.tool.id == 14 || g.tool.id == 13) sparks(x, y, z, if (g.tool.id == 13) 0.5f else 1f, if (g.tool.id == 13) 0.95f else 0.7f, if (g.tool.id == 13) 1f else 0.25f, 10)
        ui(UI_PTS, x, y, z, pts.toFloat(), (f.cuts + 1).toFloat(), r)
    }

    /** Fruit tranché : deux moitiés qui s'écartent en montrant la chair, jus, pépins, brume. */
    fun cutFruit(f: Flying, sx0: Float, sy0: Float, sx1: Float, sy1: Float, pts: Int, r: GardenRenderer) {
        val v = f.vis ?: return
        orientOf(f, v, cutO)
        val px = f.pos.x; val py = f.pos.y; val pz = f.pos.z
        gesturePlane(r, sx0, sy0, sx1, sy1, px, py, pz, 0f, 1f, 0f)
        val R = v.r
        // décalage du plan par rapport au centre (limité : on voit toujours deux vraies moitiés)
        val s = ((px - w0[0]) * nwx + (py - w0[1]) * nwy + (pz - w0[2]) * nwz).coerceIn(-0.22f * R, 0.22f * R)
        val nx = cutO[0] * nwx + cutO[1] * nwy + cutO[2] * nwz
        val ny = cutO[4] * nwx + cutO[5] * nwy + cutO[6] * nwz
        val nz = cutO[8] * nwx + cutO[9] * nwy + cutO[10] * nwz
        val tcx = ex - px; val tcy = ey - py; val tcz = ez - pz
        for (side in 0..1) {
            val sg = if (side == 0) 1f else -1f
            val p = newPart()
            p.v.copyFrom(v)
            p.v.c0[0] = nx * sg; p.v.c0[1] = ny * sg; p.v.c0[2] = nz * sg; p.v.c0[3] = s * sg; p.v.has0 = true; p.v.has1 = false
            p.v.comX = -nx * sg * 0.32f * R; p.v.comY = -ny * sg * 0.32f * R; p.v.comZ = -nz * sg * 0.32f * R
            p.v.fresh = 1f
            if (sword) p.v.ember = 1f
            System.arraycopy(cutO, 0, p.orient, 0, 16)
            // position monde du centre de la moitié
            val cx = cutO[0] * p.v.comX + cutO[4] * p.v.comY + cutO[8] * p.v.comZ
            val cy = cutO[1] * p.v.comX + cutO[5] * p.v.comY + cutO[9] * p.v.comZ
            val cz = cutO[2] * p.v.comX + cutO[6] * p.v.comY + cutO[10] * p.v.comZ
            p.x = px + cx; p.y = py + cy; p.z = pz + cz
            // la moitié s'écarte du plan, garde l'élan, et vient vers nous (elle retombera sur la pelouse)
            p.vx = f.vel.x * 0.6f - nwx * sg * 2.3f + (Random.nextFloat() - 0.5f) * 0.6f
            p.vy = max(1.5f, f.vel.y * 0.45f) + 1.6f - nwy * sg * 1.2f
            p.vz = 0.9f + Random.nextFloat() * 0.7f
            // elle tourne pour présenter sa face coupée à la caméra
            val ox = nwx * sg; val oy = nwy * sg; val oz = nwz * sg
            // (vitesse angulaire w = o x t : d o/dt = w x o tourne o vers t)
            var ax = oy * tcz - oz * tcy; var ay = oz * tcx - ox * tcz; var az = ox * tcy - oy * tcx
            val al = sqrt(ax * ax + ay * ay + az * az).coerceAtLeast(1e-4f); ax /= al; ay /= al; az /= al
            p.wx = ax * 2.7f + (Random.nextFloat() - 0.5f) * 0.6f; p.wy = ay * 2.7f + (Random.nextFloat() - 0.5f) * 0.6f; p.wz = az * 2.7f
            p.wDamp = 1.6f
            p.life = 2.6f; p.maxLife = 2.6f; p.grav = 9.5f; p.mode = 0; p.bounces = 0; p.scale = 1f
            parts.add(p)
        }
        // jus
        val j = JUICE[v.fruit]
        impact(px, py, pz, 1f, 0.98f, 0.9f, 1.1f)
        for (i in 0 until 22) {
            val sg = if (i % 2 == 0) 1f else -1f
            val sp = 2f + Random.nextFloat() * 4.5f
            emit(PK_DROP, T_DISC, px + (Random.nextFloat() - 0.5f) * 0.3f, py + (Random.nextFloat() - 0.5f) * 0.3f, pz,
                nwx * sg * sp + gdx * (Random.nextFloat() - 0.3f) * 3f, nwy * sg * sp + 1.5f + Random.nextFloat() * 3f, nwz * sg * sp + Random.nextFloat() * 2f,
                0.9f + Random.nextFloat() * 0.6f, 0.035f + Random.nextFloat() * 0.05f, 0.03f, j[0], j[1], j[2], 1f, 9.5f, 0.2f, F_GROUND or F_SPLAT)
        }
        // brume de jus : claire et légère (une brume foncée ressemble à une tache)
        for (i in 0 until 3) emit(PK_SOFT, T_PUFF, px, py, pz, (Random.nextFloat() - 0.5f) * 1.6f, (Random.nextFloat() - 0.2f) * 1.2f, 0.4f, 0.5f, 0.3f, 0.9f,
            0.45f + j[0] * 0.55f, 0.45f + j[1] * 0.55f, 0.45f + j[2] * 0.55f, 0.24f, 0f, 1.5f, 0)
        // éclaboussure étirée dans le sens du geste
        emit(PK_ADD, T_DROP, px, py, pz + 0.3f, gdx * 0.6f, gdy * 0.6f, 0f, 0.22f, 0.16f, 0.26f, j[0], j[1], j[2], 0.55f, 0f, 0f, F_STREAK)
        if (v.fruit != 1 && v.fruit != 2) {
            val dark = v.fruit == 4
            repeat(if (dark) 9 else 5) {
                emit(PK_LIT, T_SEED, px, py, pz, (Random.nextFloat() - 0.5f) * 4f, 2f + Random.nextFloat() * 3f, (Random.nextFloat() - 0.2f) * 2f, 1.2f, 0.045f, 0.045f,
                    if (dark) 0.10f else 0.42f, if (dark) 0.08f else 0.24f, if (dark) 0.06f else 0.10f, 1f, 9.5f, 0.3f, F_GROUND)
            }
        }
        if (sword) fireCut(px, py, pz, 1.1f)
        ui(UI_FRUIT, px, py, pz, pts.toFloat(), v.fruit.toFloat(), r)
    }

    /** Nid tranché : la ruche s'ouvre en deux (rayons de miel), coulures de miel, brins de paille. */
    fun cutNest(f: Flying, sx0: Float, sy0: Float, sx1: Float, sy1: Float, pts: Int, good: Boolean, r: GardenRenderer) {
        val v = f.vis ?: return
        orientOf(f, v, cutO)
        val hy = v.fullLen + HIVE_S * 0.5f - v.comY      // centre de la ruche, repère objet recentré
        val hx = f.pos.x + cutO[4] * hy; val hyW = f.pos.y + cutO[5] * hy; val hz = f.pos.z + cutO[6] * hy
        gesturePlane(r, sx0, sy0, sx1, sy1, hx, hyW, hz, cutO[4], cutO[5], cutO[6])
        val nx = cutO[0] * nwx + cutO[1] * nwy + cutO[2] * nwz
        val ny = cutO[4] * nwx + cutO[5] * nwy + cutO[6] * nwz
        val nz = cutO[8] * nwx + cutO[9] * nwy + cutO[10] * nwz
        val cy = v.fullLen + HIVE_S * 0.5f                // centre de la ruche (repère objet)
        val d = -ny * cy
        for (side in 0..1) {
            val sg = if (side == 0) 1f else -1f
            val p = newPart()
            p.v.copyFrom(v)
            p.v.c0[0] = nx * sg; p.v.c0[1] = ny * sg; p.v.c0[2] = nz * sg; p.v.c0[3] = d * sg; p.v.has0 = true; p.v.has1 = false
            p.v.comX = -nx * sg * 0.2f; p.v.comY = cy - ny * sg * 0.2f - (if (side == 0) 0.0f else 0f); p.v.comZ = -nz * sg * 0.2f
            p.v.fresh = 1f
            if (sword) p.v.ember = 1f
            System.arraycopy(cutO, 0, p.orient, 0, 16)
            val ox = p.v.comX; val oy = p.v.comY - v.comY; val oz = p.v.comZ
            p.x = f.pos.x + cutO[0] * ox + cutO[4] * oy + cutO[8] * oz
            p.y = f.pos.y + cutO[1] * ox + cutO[5] * oy + cutO[9] * oz
            p.z = f.pos.z + cutO[2] * ox + cutO[6] * oy + cutO[10] * oz
            p.vx = f.vel.x * 0.5f - nwx * sg * 2f; p.vy = max(1f, f.vel.y * 0.4f) + 1.2f - nwy * sg; p.vz = 0.6f + Random.nextFloat() * 0.6f
            p.wx = (Random.nextFloat() - 0.5f) * 3f; p.wy = (Random.nextFloat() - 0.5f) * 3f; p.wz = sg * 2.5f; p.wDamp = 0.5f
            p.life = 2.4f; p.maxLife = 2.4f; p.grav = 9.5f; p.mode = 0; p.bounces = 0; p.scale = 1f
            parts.add(p)
        }
        impact(hx, hyW, hz, 1f, 0.85f, 0.4f, 1.2f)
        repeat(14) {
            emit(PK_DROP, T_DISC, hx, hyW, hz, (Random.nextFloat() - 0.5f) * 4f, 1f + Random.nextFloat() * 3f, Random.nextFloat() * 1.5f,
                1.2f, 0.04f + Random.nextFloat() * 0.05f, 0.04f, 1f, 0.62f, 0.08f, 1f, 9.5f, 0.4f, F_GROUND or F_SPLAT)
        }
        repeat(8) { chip(hx, hyW, hz, 0.95f, 0.78f, 0.42f, 0.07f) }
        if (good) sparks(hx, hyW, hz, 1f, 0.85f, 0.3f, 12)
        if (sword) fireCut(hx, hyW, hz, 1.2f)
        ui(if (good) UI_NEST_OK else UI_NEST_BAD, hx, hyW, hz, pts.toFloat(), 0f, r)
    }

    /** Abeille touchée : en Facile elle repart étourdie (étoiles), en Classique elle fonce sur le joueur (piqûre). */
    fun beeHit(f: Flying, good: Boolean, pts: Int, r: GardenRenderer) {
        val v = f.vis ?: return
        val p = newPart()
        p.v.copyFrom(v)
        orientOf(f, v, p.orient)
        p.x = f.pos.x; p.y = f.pos.y; p.z = f.pos.z
        p.bounces = 0; p.scale = 1f
        if (good) {
            p.mode = 1; p.vx = if (f.vel.x >= 0f) 2.6f else -2.6f; p.vy = 2.2f; p.vz = -0.6f
            p.wx = 0f; p.wy = 11f; p.wz = 0f; p.wDamp = 0.6f; p.grav = 0f; p.life = 1.5f; p.maxLife = 1.5f
            sparks(f.pos.x, f.pos.y, f.pos.z, 1f, 0.9f, 0.3f, 8)
            ui(UI_BEE_OK, f.pos.x, f.pos.y, f.pos.z, pts.toFloat(), 0f, r)
        } else {
            p.mode = 2
            val dx = ex - f.pos.x; val dy = ey - 0.4f - f.pos.y; val dz = ez - f.pos.z
            val l = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.1f)
            p.vx = dx / l * 9f; p.vy = dy / l * 9f; p.vz = dz / l * 9f
            p.wx = 0f; p.wy = 0f; p.wz = 6f; p.wDamp = 0f; p.grav = 0f; p.life = 0.9f; p.maxLife = 0.9f
            screenFlash = 0.35f; flashR = 1f; flashG = 0.25f; flashB = 0.2f
            ring(f.pos.x, f.pos.y, f.pos.z, 1f, 0.3f, 0.25f, 1.6f)
            ui(UI_STING, f.pos.x, f.pos.y, f.pos.z, g.lives.toFloat(), 0f, r)
        }
        parts.add(p)
    }

    fun onCombo(n: Int, r: GardenRenderer) {
        ring(zoomX, zoomY, 0f, 1f, 0.85f, 0.3f, 2.4f)
        sparks(zoomX, zoomY, 0f, 1f, 0.85f, 0.3f, 16)
        screenFlash = max(screenFlash, 0.22f); flashR = 1f; flashG = 0.85f; flashB = 0.5f
        ui(UI_COMBO, zoomX, zoomY, 0f, n.toFloat(), 0f, r)
    }
    fun onTchak(x: Float, y: Float, z: Float, r: GardenRenderer) {
        ring(x, y, z, 1f, 0.85f, 0.45f, 3.4f); ring(x, y, z, 1f, 1f, 1f, 2.0f)
        repeat(4) { puff(x, y, z, 0.9f, 0.8f, 0.62f, 0.6f) }
        repeat(10) { chip(x, y, z, 0.9f, 0.74f, 0.5f, 0.12f) }
        screenFlash = max(screenFlash, 0.4f); flashR = 1f; flashG = 0.9f; flashB = 0.7f
        ui(UI_TCHAK, x, y, z, 0f, 0f, r)
    }
    fun onNuke(r: GardenRenderer) {
        ring(0f, 3.4f, 0f, 0.5f, 1f, 0.4f, 7f); ring(0f, 3.4f, 0f, 1f, 1f, 1f, 4f)
        screenFlash = 0.7f; flashR = 0.55f; flashG = 1f; flashB = 0.45f
        ui(UI_NUKE, 0f, 4.2f, 0f, 0f, 0f, r)
    }
    fun onEnd(noLives: Boolean, r: GardenRenderer) {
        screenFlash = max(screenFlash, 0.25f); flashR = 1f; flashG = 0.9f; flashB = 0.7f
        ui(UI_END, 0f, 4f, 0f, if (noLives) 1f else 0f, 0f, r)
    }

    /** Point du geste (thread GL) : la traînée de lame. [down] faux = fin du geste. */
    fun trailPoint(x: Float, y: Float, down: Boolean) {
        if (!down) { tBreak = true; fingerDown = false; return }
        if (tBreak) { tStroke++; tBreak = false }
        fingerDown = true; fingerX = x; fingerY = y
        tX[tHead] = x; tY[tHead] = y; tT[tHead] = clock; tS[tHead] = tStroke
        tHead = (tHead + 1) % TRAIL_N; tCount = min(TRAIL_N, tCount + 1)
    }

    private fun ui(type: Float, x: Float, y: Float, z: Float, value: Float, extra: Float, r: GardenRenderer) {
        if (r.projectF(x, y, z, proj2)) g.sliceUi.add(floatArrayOf(type, proj2[0], proj2[1], value, extra))
        else g.sliceUi.add(floatArrayOf(type, -1f, -1f, value, extra))
    }

    private fun newPart(): SPart = if (spare.isEmpty()) SPart() else spare.removeAt(spare.size - 1)

    // =====================================================================================================  particules
    private fun emit(kind: Int, tile: Int, x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, life: Float, size: Float, size1: Float,
                     r: Float, gg: Float, b: Float, a: Float, grav: Float, drag: Float, flags: Int) {
        var i = pNext; var tries = 0
        while (pLife[i] > 0f && tries < P_N) { i = (i + 1) % P_N; tries++ }
        if (tries >= P_N) return
        pNext = (i + 1) % P_N
        pX[i] = x; pY[i] = y; pZ[i] = z; pVx[i] = vx; pVy[i] = vy; pVz[i] = vz
        pLife[i] = life; pMax[i] = life; pSize[i] = size; pSize1[i] = size1
        pRot[i] = Random.nextFloat() * TAU; pRv[i] = (Random.nextFloat() - 0.5f) * 10f
        pFlip[i] = Random.nextFloat() * TAU; pFv[i] = (Random.nextFloat() - 0.5f) * 12f
        pR[i] = r; pG[i] = gg; pB[i] = b; pA[i] = a; pGrav[i] = grav; pDrag[i] = drag
        pTile[i] = tile; pKind[i] = kind; pFlags[i] = flags
    }
    private fun chip(x: Float, y: Float, z: Float, r: Float, gg: Float, b: Float, s: Float) {
        val k = 0.85f + Random.nextFloat() * 0.3f
        emit(PK_LIT, T_CHIP, x, y, z, (Random.nextFloat() - 0.5f) * 5f, 1.5f + Random.nextFloat() * 4f, (Random.nextFloat() - 0.3f) * 3f,
            0.9f + Random.nextFloat() * 0.5f, s * (0.7f + Random.nextFloat() * 0.6f), s * 0.8f, r * k, gg * k, b * k, 1f, 9.5f, 0.4f, F_GROUND)
    }
    private fun leaf(x: Float, y: Float, z: Float, r: Float, gg: Float, b: Float, tile: Int, s: Float) {
        emit(PK_LIT, tile, x, y, z, (Random.nextFloat() - 0.5f) * 4f, 1f + Random.nextFloat() * 2.5f, (Random.nextFloat() - 0.3f) * 2.5f,
            1.6f + Random.nextFloat() * 0.8f, s * (0.8f + Random.nextFloat() * 0.5f), s, r, gg, b, 1f, 2.6f, 1.4f, F_FLUTTER or F_GROUND)
    }
    private fun puff(x: Float, y: Float, z: Float, r: Float, gg: Float, b: Float, s: Float) {
        emit(PK_SOFT, T_PUFF, x, y, z, (Random.nextFloat() - 0.5f) * 1.4f, Random.nextFloat() * 0.8f, (Random.nextFloat() - 0.5f) * 0.6f,
            0.7f + Random.nextFloat() * 0.4f, s * 0.6f, s * 1.8f, r, gg, b, 0.35f, -0.3f, 1.8f, 0)
    }
    private fun sparks(x: Float, y: Float, z: Float, r: Float, gg: Float, b: Float, n: Int) {
        repeat(n) {
            val a = Random.nextFloat() * TAU; val sp = 3f + Random.nextFloat() * 5f
            emit(PK_ADD, T_LINE, x, y, z, cos(a) * sp, sin(a) * sp + 1f, (Random.nextFloat() - 0.5f) * 2f, 0.25f + Random.nextFloat() * 0.2f, 0.05f, 0.02f, r, gg, b, 1f, 6f, 0.5f, F_STREAK)
        }
    }
    private fun ring(x: Float, y: Float, z: Float, r: Float, gg: Float, b: Float, s: Float) {
        emit(PK_ADD, T_RING, x, y, z + 0.4f, 0f, 0f, 0f, 0.32f, s * 0.15f, s, r, gg, b, 0.6f, 0f, 0f, 0)
    }
    /** Éclair d'impact : anneau, étoile, trait du geste. */
    private fun impact(x: Float, y: Float, z: Float, r: Float, gg: Float, b: Float, s: Float) {
        ring(x, y, z, r, gg, b, 1.5f * s)
        emit(PK_ADD, T_STAR, x, y, z + 0.45f, 0f, 0f, 0f, 0.15f, 0.7f * s, 0.4f * s, r, gg, b, 0.8f, 0f, 0f, 0)
        emit(PK_ADD, T_LINE, x, y, z + 0.5f, gdx * 0.01f, gdy * 0.01f, 0f, 0.18f, 0.16f * s, 0.05f, 1f, 1f, 1f, 1f, 0f, 0f, F_STREAK)
    }

    // ---------------------------------------------------------------- Épée de feu (feu joyeux : additif, sans fumée)
    private val sword: Boolean get() = g.tool.id == SWORD_ID
    /** Braise qui monte en voletant et s'éteint. */
    private fun ember(x: Float, y: Float, z: Float, spread: Float, up: Float) {
        val w = Random.nextFloat()
        emit(PK_ADD, T_DISC, x + (Random.nextFloat() - 0.5f) * spread, y + (Random.nextFloat() - 0.5f) * spread, z + 0.1f,
            (Random.nextFloat() - 0.5f) * 1.6f * up, (0.8f + Random.nextFloat() * 1.6f) * up, (Random.nextFloat() - 0.3f) * 0.8f,
            0.6f + Random.nextFloat() * 0.7f, 0.05f + Random.nextFloat() * 0.035f, 0.012f, 1f, 0.42f + 0.40f * w, 0.06f + 0.22f * w, 1f, -1.4f, 1.5f, F_FLUTTER)
    }
    /** Langue de flamme qui monte et rétrécit (dessinée debout, penchée par sa vitesse). */
    private fun lick(x: Float, y: Float, z: Float, h: Float, vx: Float, vy: Float, vz: Float, life: Float, warm: Float = 0.5f) {
        emit(PK_ADD, T_FLAME, x, y, z + 0.12f, vx, vy, vz, life, h, h * 0.35f, 1f, 0.55f + 0.35f * warm, 0.14f + 0.35f * warm * warm, 0.85f, -1f, 2.2f, F_FLAME)
    }
    /** Coupe à l'Épée de feu : flammèches au point de coupe, braises, étincelles orange. */
    private fun fireCut(x: Float, y: Float, z: Float, k: Float) {
        repeat(4) { lick(x + (Random.nextFloat() - 0.5f) * 0.25f * k, y, z, (0.30f + Random.nextFloat() * 0.25f) * k, gdx * 0.8f + (Random.nextFloat() - 0.5f), 1.2f + Random.nextFloat(), 0f, 0.35f + Random.nextFloat() * 0.2f, Random.nextFloat()) }
        repeat(10) { ember(x, y, z, 0.3f * k, 1.2f) }
        sparks(x, y, z, 1f, 0.62f, 0.18f, 8)
        emit(PK_ADD, T_DISC, x, y, z + 0.3f, 0f, 0.2f, 0f, 0.35f, 0.55f * k, 0.9f * k, 1f, 0.45f, 0.10f, 0.55f, 0f, 0f, 0)
    }
    /** Première coupe d'un geste à l'Épée de feu : gerbe de flammes, anneau orange, lueur chaude sur tout l'écran. */
    fun onFlare(x: Float, y: Float, z: Float) {
        ring(x, y, z, 1f, 0.55f, 0.12f, 2.6f)
        repeat(9) { val a = Random.nextFloat() * TAU; val sp = 1.2f + Random.nextFloat() * 1.8f
            lick(x, y, z, 0.45f + Random.nextFloat() * 0.35f, cos(a) * sp, sin(a).coerceAtLeast(-0.2f) * sp + 1.5f, 0.3f, 0.45f + Random.nextFloat() * 0.25f, Random.nextFloat()) }
        repeat(16) { ember(x, y, z, 0.5f, 1.8f) }
        screenFlash = max(screenFlash, 0.16f); flashR = 1f; flashG = 0.62f; flashB = 0.25f
    }

    // =====================================================================================================  mise à jour
    /** [dt] temps du jeu (ralenti compris), [dt0] temps réel. */
    fun update(dt: Float, dt0: Float) {
        clock += dt0
        if (ready) introT += dt0
        for (i in 0 until g.flying.size) {
            val v = g.flying[i].vis ?: continue
            v.spin += v.spinV * dt; v.tumble += v.tumbleV * dt
            if (v.fresh > 0f) v.fresh = max(0f, v.fresh - dt0 * 3.5f)
            if (v.ember > 0f) { v.ember = max(0f, v.ember - dt0 * 0.45f); val f = g.flying[i]; if (Random.nextFloat() < v.ember * dt0 * 16f) ember(f.pos.x, f.pos.y, f.pos.z, 0.25f, 0.6f) }
        }
        // morceaux libres
        var i = 0
        while (i < parts.size) {
            val p = parts[i]
            p.life -= dt
            if (p.life <= 0f || p.y < -6f || p.z > ez - 1.3f) { parts.removeAt(i); spare.add(p); continue }
            p.vy -= p.grav * dt
            p.x += p.vx * dt; p.y += p.vy * dt; p.z += p.vz * dt
            if (p.v.fresh > 0f) p.v.fresh = max(0f, p.v.fresh - dt0 * 3.5f)
            if (p.v.ember > 0f) { p.v.ember = max(0f, p.v.ember - dt0 * 0.45f); if (Random.nextFloat() < p.v.ember * dt0 * 14f) ember(p.x, p.y, p.z, 0.2f, 0.6f) }
            if (p.mode == 0) {
                val rest = if (p.v.kind == K_FRUIT) p.v.r * 0.45f else 0.12f
                if (p.y < rest && p.vy < 0f) {
                    p.y = rest
                    if (p.bounces < 2 && p.vy < -1.2f) { p.vy = -p.vy * 0.32f; p.bounces++; p.vx *= 0.6f; p.vz *= 0.6f; p.wx *= 0.6f; p.wy *= 0.6f; p.wz *= 0.6f }
                    else { p.vy = 0f; p.vx *= 0.85f; p.vz *= 0.85f; p.wx *= 0.85f; p.wy *= 0.85f; p.wz *= 0.85f; p.grav = 0f }
                }
            } else if (p.mode == 1) {
                // abeille étourdie : elle tourne sur elle-même et des étoiles lui tournent autour
                if (Random.nextFloat() < dt * 14f) emit(PK_ADD, T_STAR, p.x + cos(clock * 12f) * 0.35f, p.y + 0.35f, p.z + sin(clock * 12f) * 0.35f,
                    0f, 0.3f, 0f, 0.4f, 0.16f, 0.05f, 1f, 0.92f, 0.4f, 1f, 0f, 0f, 0)
            }
            val k = exp(-p.wDamp * dt)
            p.wx *= k; p.wy *= k; p.wz *= k
            val w = sqrt(p.wx * p.wx + p.wy * p.wy + p.wz * p.wz)
            if (w > 1e-4f) {
                Matrix.setRotateM(mT, 0, Math.toDegrees((w * dt).toDouble()).toFloat(), p.wx, p.wy, p.wz)
                Matrix.multiplyMM(mT2, 0, mT, 0, p.orient, 0)
                System.arraycopy(mT2, 0, p.orient, 0, 16)
            }
            // fin de vie : le morceau rapetisse (pas de transparence sur un objet plein)
            p.scale = if (p.mode == 2) 1f else (p.life / 0.35f).coerceIn(0f, 1f)
            i++
        }
        // particules
        for (j in 0 until P_N) {
            if (pLife[j] <= 0f) continue
            pLife[j] -= dt
            if (pLife[j] <= 0f) continue
            val dk = 1f - min(1f, pDrag[j] * dt)
            pVx[j] *= dk; pVy[j] = pVy[j] * dk - pGrav[j] * dt; pVz[j] *= dk
            val fl = pFlags[j]
            if (fl and F_FLUTTER != 0) { pVx[j] += sin(clock * 3.1f + j) * 2.2f * dt; pVz[j] += cos(clock * 2.3f + j * 1.7f) * 1.2f * dt }
            pX[j] += pVx[j] * dt; pY[j] += pVy[j] * dt; pZ[j] += pVz[j] * dt
            pRot[j] += pRv[j] * dt; pFlip[j] += pFv[j] * dt
            if (fl and F_GROUND != 0 && pY[j] < 0.02f && pVy[j] < 0f) {
                if (fl and F_SPLAT != 0) {
                    // goutte qui touche la pelouse : petite flaque qui s'efface
                    val r0 = pR[j]; val g0 = pG[j]; val b0 = pB[j]; val s0 = pSize[j]
                    val x0 = pX[j]; val z0 = pZ[j]
                    pLife[j] = 0f
                    // (teinte éclaircie et transparente : une flaque sombre ferait tache sur l'herbe)
                    emit(PK_SOFT, T_DISC, x0, 0.02f, z0, 0f, 0f, 0f, 1.1f, s0 * 2.5f, s0 * 3.8f, 0.35f + r0 * 0.6f, 0.35f + g0 * 0.6f, 0.30f + b0 * 0.6f, 0.30f, 0f, 0f, F_FLAT)
                } else {
                    pY[j] = 0.02f; pVy[j] = -pVy[j] * 0.25f; pVx[j] *= 0.5f; pVz[j] *= 0.5f; pRv[j] *= 0.4f; pFv[j] *= 0.3f
                    if (abs(pVy[j]) < 0.4f) { pVy[j] = 0f; pGrav[j] = 0f; pFv[j] = 0f; pFlip[j] = 0f; pFlags[j] = fl or F_FLAT }
                }
            }
        }
        // vie du jardin : feuilles d'érable et pétales qui tombent, pollen dans la lumière
        leafCd -= dt0
        if (leafCd <= 0f) {
            leafCd = 0.45f + Random.nextFloat() * 0.6f
            val maple = Random.nextFloat() < 0.6f
            val k = 0.8f + Random.nextFloat() * 0.3f
            emit(PK_LIT, if (maple) T_MAPLE else T_PETAL, (Random.nextFloat() - 0.5f) * 14f, 7.5f + Random.nextFloat() * 2f, -5f + Random.nextFloat() * 6f,
                (Random.nextFloat() - 0.3f) * 0.6f, -0.5f, 0f, 9f, if (maple) 0.11f else 0.07f, if (maple) 0.11f else 0.07f,
                if (maple) 1f * k else 1f, if (maple) (0.25f + Random.nextFloat() * 0.35f) * k else 0.78f, if (maple) 0.08f * k else 0.86f, 1f, 0.9f, 1.2f, F_FLUTTER or F_GROUND)
        }
        pollenCd -= dt0
        if (pollenCd <= 0f) {
            pollenCd = 0.25f
            emit(PK_ADD, T_DISC, (Random.nextFloat() - 0.5f) * 7f, 0.5f + Random.nextFloat() * 6f, -1f + Random.nextFloat() * 4f,
                (Random.nextFloat() - 0.5f) * 0.25f, 0.06f, (Random.nextFloat() - 0.5f) * 0.2f, 5f, 0.035f, 0.035f, 1f, 0.85f, 0.55f, 0.5f, 0f, 0f, F_FLUTTER)
        }
        if (screenFlash > 0f) screenFlash = max(0f, screenFlash - dt0 * 2.6f)
        val zt = ((1f - g.timeScale) / 0.7f).coerceIn(0f, 1f)
        zoomK += (zt - zoomK) * min(1f, dt0 * (if (zt > zoomK) 10f else 3f))
    }

    // =====================================================================================================  rendu
    private fun camera(r: GardenRenderer) {
        viewW = r.viewW.toFloat(); viewH = r.viewH.toFloat()
        var cx = 0f; var cy = 3.6f; var cz = 8.5f; var tx = 0f; var ty = 3.1f; var tz = 0f; var fov = 62f
        // arrivée : la caméra descend vers le jardin
        val k = (introT / 1.7f).coerceIn(0f, 1f); val e = 1f - (1f - k) * (1f - k) * (1f - k)
        cy = mixf(6.8f, cy, e); cz = mixf(15f, cz, e); ty = mixf(4.4f, ty, e)
        // ralenti des combos : on se rapproche de la coupe
        val zk = zoomK * zoomK * (3f - 2f * zoomK)
        fov -= 8f * zk; tx += (zoomX * 0.18f) * zk; ty += ((zoomY - 3.1f) * 0.14f) * zk; cx += zoomX * 0.08f * zk
        // fin de partie : on recule doucement
        if (g.over) { val o = (g.overT / 2.4f).coerceIn(0f, 1f); val oe = o * o * (3f - 2f * o); cy += 0.5f * oe; cz += 1.4f * oe; ty += 0.2f * oe }
        // secousse : douce (sinus) plutôt qu'un tremblement aléatoire
        val sh = g.shake * 0.0032f
        if (sh > 0f) { cx += (sin(clock * 47f) + 0.5f * sin(clock * 83f)) * sh; cy += (cos(clock * 59f) + 0.5f * sin(clock * 71f)) * sh; tx += sin(clock * 37f) * sh * 0.4f }
        fov *= g.viewZoom   // (aperçu du menu)
        r.eye.x = cx; r.eye.y = cy; r.eye.z = cz; r.target.x = tx; r.target.y = ty; r.target.z = tz; r.fov = fov
        r.setCamera()
        ex = cx; ey = cy; ez = cz
        Matrix.perspectiveM(proj, 0, fov, viewW / max(1f, viewH), 1f, 600f)
        Matrix.setLookAtM(view, 0, cx, cy, cz, tx, ty, tz, 0f, 1f, 0f)
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
        rx = view[0]; ry = view[4]; rz = view[8]; ux = view[1]; uy = view[5]; uz = view[9]; bx = view[2]; by = view[6]; bz = view[10]
    }

    private fun lights(p: SProg) {
        p.use()
        GLES20.glUniform3f(p.u("uKeyDir"), KX, KY, KZ); GLES20.glUniform3f(p.u("uKeyCol"), 1.30f, 1.10f, 0.88f)
        GLES20.glUniform3f(p.u("uSunDir"), SX, SY, SZ); GLES20.glUniform3f(p.u("uSunCol"), 1.45f, 0.98f, 0.55f)
        GLES20.glUniform3f(p.u("uSkyCol"), 0.42f, 0.47f, 0.60f); GLES20.glUniform3f(p.u("uGndCol"), 0.30f, 0.25f, 0.16f)
        GLES20.glUniform3f(p.u("uEye"), ex, ey, ez)
        GLES20.glUniform3f(p.u("uHaze"), 0.93f, 0.80f, 0.71f); GLES20.glUniform3f(p.u("uHazeSun"), 1f, 0.85f, 0.62f)
        GLES20.glUniform2f(p.u("uFogK"), 0.013f, 11f); GLES20.glUniform1f(p.u("uExpo"), 1.0f)
        val vpl = p.u("uVP"); if (vpl >= 0) GLES20.glUniformMatrix4fv(vpl, 1, false, vp, 0)
    }

    private fun litBase(u: LitU, tex: STex, gen: Int) {
        tex.bind(gen, 0); GLES20.glUniform1i(u.tex, 0)
    }
    /** Réglages d'un tracé éclairé. */
    private fun litSet(u: LitU, model: FloatArray, attach: FloatArray, sx: Float, sy: Float, sz: Float, uvx: Float, uvy: Float,
                       tr: Float, tg: Float, tb: Float, ta: Float, gloss: Float, spec: Float, wrap: Float, rim: Float, transl: Float, emis: Float, back: Float) {
        GLES20.glUniformMatrix4fv(u.model, 1, false, model, 0); GLES20.glUniformMatrix4fv(u.attach, 1, false, attach, 0)
        GLES20.glUniform3f(u.scale, sx, sy, sz); GLES20.glUniform2f(u.uv, uvx, uvy)
        GLES20.glUniform4f(u.tint, tr, tg, tb, ta); GLES20.glUniform4f(u.mat, gloss, spec, wrap, rim)
        GLES20.glUniform1f(u.transl, transl); GLES20.glUniform1f(u.emis, emis); GLES20.glUniform1f(u.back, back)
    }

    fun render(r: GardenRenderer) {
        if (loadFailed) { r.failed = true; return }
        if (!assetsReady) return
        val gen = SliceGpu.sync(r)
        if (progGen != gen) {
            progGen = gen
            val s = SliceGpu.shaders ?: SliceShaders.build().also { SliceGpu.shaders = it }
            if (s == null) { r.failed = true; lit = null; return }
            lit = LitU(s.lit); cut = LitU(s.cut); gravel = LitU(s.gravel); water = LitU(s.water); cap = CapU(s.cap); fx = FxU(s.fx); sky = s.sky
        }
        val L = lit ?: return; val C = cut ?: return; val CP = cap ?: return; val F = fx ?: return
        r.clearColor[0] = 0.93f; r.clearColor[1] = 0.80f; r.clearColor[2] = 0.70f
        camera(r)
        for (i in 0..7) GLES20.glDisableVertexAttribArray(i)
        for (i in 0..3) GLES20.glEnableVertexAttribArray(i)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST); GLES20.glDepthMask(true)

        // ---------------------------------------------------------------- 1) objets (opaques, d'abord : ils cachent le décor)
        lights(C.p)
        GLES20.glUniform4f(C.wind, 999f, 0f, 0f, 0f); GLES20.glUniform1f(C.aref, 0f)
        for (i in 0 until g.flying.size) { val f = g.flying[i]; val v = f.vis ?: continue; flyModel(f, v, mM); drawObj(C, v, mM, gen, f.vel.x, 1f) }
        for (i in 0 until parts.size) { val p = parts[i]; partModel(p, mM); drawObj(C, p.v, mM, gen, p.vx, p.scale) }
        for (i in 0 until g.bees.size) { val b = g.bees[i]; beeModel(b.pos.x, b.pos.y + sin(b.t * 9f) * 0.06f, b.pos.z, b.vel.x, b.vel.y, 0.6f, b.t, mM); drawBeeBody(C, mM, gen, 0.6f) }
        // ---------------------------------------------------------------- 2) faces de coupe
        lights(CP.p)
        assets.tProfile.bind(gen, 0); GLES20.glUniform1i(CP.prof, 0)
        for (i in 0 until g.flying.size) { val f = g.flying[i]; val v = f.vis ?: continue; if (!needsCaps(v)) continue; flyModel(f, v, mM); drawCaps(CP, v, mM) }
        for (i in 0 until parts.size) { val p = parts[i]; if (!needsCaps(p.v) || p.scale <= 0.01f) continue; partModel(p, mM); drawCaps(CP, p.v, mM) }
        // ---------------------------------------------------------------- 3) décor
        drawDecor(L, C, gen)
        // ---------------------------------------------------------------- 4) ailes (translucides) et particules
        GLES20.glDepthMask(false)
        lights(C.p)
        GLES20.glUniform4f(C.wind, 999f, 0f, 0f, 0f); GLES20.glUniform1f(C.aref, 0f)
        GLES20.glUniform4f(C.clip0, 0f, 0f, 0f, -1f); GLES20.glUniform4f(C.clip1, 0f, 0f, 0f, -1f); GLES20.glUniform4f(C.node, 1f, 0f, 0f, 0f)
        for (i in 0 until g.flying.size) { val f = g.flying[i]; val v = f.vis ?: continue; if (v.kind != K_BEE) continue
            flyModel(f, v, mM); drawWings(C, mM, gen, 1.1f, clock + v.seed, 1f) }
        for (i in 0 until parts.size) { val p = parts[i]; if (p.v.kind != K_BEE) continue; partModel(p, mM); drawWings(C, mM, gen, 1.1f, clock * 1.3f, p.scale) }
        for (i in 0 until g.bees.size) { val b = g.bees[i]; beeModel(b.pos.x, b.pos.y + sin(b.t * 9f) * 0.06f, b.pos.z, b.vel.x, b.vel.y, 0.6f, b.t, mM); drawWings(C, mM, gen, 0.6f, b.t, 1f) }
        GLES20.glDepthMask(true)
        drawFx(F, gen)
        // ---------------------------------------------------------------- 5) écran : traînée de lame, éclair, vignette
        drawScreen(F, gen, r)

        GLES20.glDisableVertexAttribArray(4)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0); GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST); GLES20.glDepthMask(true)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
    }

    // ---------------------------------------------------------------- matrices
    private fun flyModel(f: Flying, v: SVis, out: FloatArray) {
        Matrix.setIdentityM(mT, 0); Matrix.translateM(mT, 0, f.pos.x, f.pos.y, f.pos.z)
        if (v.kind == K_BEE) {
            orientOf(f, v, mO); Matrix.multiplyMM(out, 0, mT, 0, mO, 0)
            Matrix.translateM(out, 0, 0f, sin(clock * 9f + v.seed * 6f) * 0.06f, 0f)
            return
        }
        orientOf(f, v, mO)
        Matrix.multiplyMM(out, 0, mT, 0, mO, 0)
        Matrix.translateM(out, 0, -v.comX, -v.comY, -v.comZ)
    }
    private fun partModel(p: SPart, out: FloatArray) {
        Matrix.setIdentityM(mT, 0); Matrix.translateM(mT, 0, p.x, p.y, p.z)
        Matrix.multiplyMM(out, 0, mT, 0, p.orient, 0)
        val s = p.scale.coerceAtLeast(0.001f)
        if (s < 0.999f) Matrix.scaleM(out, 0, s, s, s)
        Matrix.translateM(out, 0, -p.v.comX, -p.v.comY, -p.v.comZ)
    }
    private fun beeModel(x: Float, y: Float, z: Float, vx: Float, vy: Float, @Suppress("UNUSED_PARAMETER") s: Float, t: Float, out: FloatArray) {
        Matrix.setIdentityM(out, 0); Matrix.translateM(out, 0, x, y, z)
        Matrix.rotateM(out, 0, (if (vx >= 0f) 1f else -1f) * 58f, 0f, 1f, 0f)
        Matrix.rotateM(out, 0, (-vy * 3f).coerceIn(-25f, 25f), 1f, 0f, 0f)
        Matrix.rotateM(out, 0, sin(t * 3f) * 8f, 0f, 0f, 1f)
    }

    // ---------------------------------------------------------------- objets
    private fun clips(u: LitU, v: SVis) {
        GLES20.glUniform4f(u.clip0, v.c0[0], v.c0[1], v.c0[2], v.c0[3]); GLES20.glUniform4f(u.clip1, v.c1[0], v.c1[1], v.c1[2], v.c1[3])
    }
    /** Attache rigide (translation, rotations) dans [mA]. */
    private fun attach(x: Float, y: Float, z: Float, ry0: Float, rz0: Float, rx0: Float = 0f) {
        Matrix.setIdentityM(mA, 0); Matrix.translateM(mA, 0, x, y, z)
        if (ry0 != 0f) Matrix.rotateM(mA, 0, ry0, 0f, 1f, 0f)
        if (rz0 != 0f) Matrix.rotateM(mA, 0, rz0, 0f, 0f, 1f)
        if (rx0 != 0f) Matrix.rotateM(mA, 0, rx0, 1f, 0f, 0f)
    }

    private fun drawObj(u: LitU, v: SVis, model: FloatArray, gen: Int, vx: Float, scale: Float) {
        if (scale <= 0.01f) return
        clips(u, v)
        GLES20.glUniform4f(u.node, 1f, 0f, 0f, 0f)
        val a = assets
        when (v.kind) {
            K_FRUIT -> {
                val k = v.fruit; val R = v.r; val m = SKIN_MAT[k]
                val skin = a.tFruit[k] ?: return
                litBase(u, skin, gen)
                litSet(u, model, ident, R, R, R, 1f, 1f, 1f, 1f, 1f, 1f, m[0], m[1], m[2], m[3], m[4], 0f, 0.3f)
                a.fruit[k]!!.bind(gen); a.fruit[k]!!.draw()
                litBase(u, a.tLeaf, gen)
                litSet(u, model, ident, R, R, R, 1f, 1f, 1f, 1f, 1f, 1f, 30f, 0.3f, 0.45f, 0.6f, 0.5f, 0f, 0.85f)
                a.fruitTop[k]!!.bind(gen); a.fruitTop[k]!!.draw()
            }
            K_BEE -> drawBeeBody(u, model, gen, 1.1f)
            else -> {
                val r = v.r; val len = v.fullLen
                when (v.kind) {
                    K_BAMBOO -> {
                        litBase(u, a.tBamboo, gen)
                        GLES20.glUniform4f(u.node, 0.42f, v.seed * 0.42f, 1f, 0f)
                        litSet(u, model, ident, r, len, r, 1f, len / 0.7f, 1f, 1f, 1f, 1f, 70f, 0.55f, 0.15f, 0.55f, 0.05f, 0f, 0.35f)
                        a.bamboo.bind(gen); a.bamboo.draw()
                        GLES20.glUniform4f(u.node, 1f, 0f, 0f, 0f)
                    }
                    K_LOG -> {
                        litBase(u, a.tBark, gen)
                        litSet(u, model, ident, r, len, r, 1f, len / (6.28f * r) * 0.8f, 1f, 0.95f, 0.9f, 1f, 16f, 0.08f, 0.25f, 0.45f, 0f, 0f, 0.35f)
                        a.log.bind(gen); a.log.draw()
                    }
                    else -> {
                        litBase(u, a.tBark, gen)
                        litSet(u, model, ident, r, len, r, 1f, len / (6.28f * r) * 0.8f, 1f, 1f, 1f, 1f, 18f, 0.1f, 0.25f, 0.45f, 0f, 0f, 0.35f)
                        a.branch.bind(gen); a.branch.draw()
                    }
                }
                // feuilles, fleurs, ruche (coupées par les mêmes plans : elles suivent le bon morceau)
                litBase(u, a.tLeaf, gen)
                val sp = v.seed * 360f
                when (v.kind) {
                    K_BRANCH -> {
                        attach(0f, len, 0f, sp, 0f); litSet(u, model, mA, 1.6f, 1.6f, 1.6f, 1f, 1f, 1f, 1f, 1f, 1f, 30f, 0.3f, 0.45f, 0.7f, 0.55f, 0f, 0.85f)
                        a.leafCluster.bind(gen); a.leafCluster.draw()
                        attach(0f, len * 0.55f, 0f, sp + 140f, 0f); Matrix.translateM(mA, 0, r * 0.8f, 0f, 0f); Matrix.rotateM(mA, 0, -40f, 0f, 0f, 1f)
                        litSet(u, model, mA, 1.5f, 1.5f, 1.5f, 1f, 1f, 1f, 1f, 1f, 1f, 30f, 0.3f, 0.45f, 0.7f, 0.55f, 0f, 0.85f)
                        a.leafPair.bind(gen); a.leafPair.draw()
                    }
                    K_BLOSSOM -> {
                        attach(0f, len, 0f, sp, 0f); litSet(u, model, mA, 1.7f, 1.7f, 1.7f, 1f, 1f, 1f, 1f, 1f, 1f, 30f, 0.3f, 0.5f, 0.7f, 0.6f, 0f, 0.85f)
                        a.blossom.bind(gen); a.blossom.draw()
                        attach(0f, len * 0.5f, 0f, sp + 160f, 0f); Matrix.translateM(mA, 0, r * 0.8f, 0f, 0f); Matrix.rotateM(mA, 0, -45f, 0f, 0f, 1f)
                        litSet(u, model, mA, 1.3f, 1.3f, 1.3f, 1f, 1f, 1f, 1f, 1f, 1f, 30f, 0.3f, 0.45f, 0.7f, 0.55f, 0f, 0.85f)
                        a.leafPair.bind(gen); a.leafPair.draw()
                    }
                    K_LOG -> {
                        attach(0f, len * 0.62f, 0f, sp, 0f); Matrix.translateM(mA, 0, r * 0.85f, 0f, 0f); Matrix.rotateM(mA, 0, -50f, 0f, 0f, 1f)
                        litSet(u, model, mA, 1.4f, 1.4f, 1.4f, 1f, 1f, 1f, 1f, 1f, 1f, 30f, 0.3f, 0.45f, 0.7f, 0.55f, 0f, 0.85f)
                        a.leafPair.bind(gen); a.leafPair.draw()
                    }
                    K_BAMBOO -> {
                        attach(0f, len * 0.84f, 0f, sp, 0f); Matrix.translateM(mA, 0, r * 0.7f, 0f, 0f)
                        litSet(u, model, mA, 1.7f, 1.7f, 1.7f, 1f, 1f, 1f, 1f, 1f, 1f, 30f, 0.35f, 0.45f, 0.7f, 0.55f, 0f, 0.85f)
                        a.bambooLeaves.bind(gen); a.bambooLeaves.draw()
                        attach(0f, len * 0.42f, 0f, sp + 180f, 0f); Matrix.translateM(mA, 0, r * 0.7f, 0f, 0f)
                        litSet(u, model, mA, 1.3f, 1.3f, 1.3f, 1f, 1f, 1f, 1f, 1f, 1f, 30f, 0.35f, 0.45f, 0.7f, 0.55f, 0f, 0.85f)
                        a.bambooLeaves.bind(gen); a.bambooLeaves.draw()
                    }
                    K_NEST -> {
                        attach(0f, len * 0.5f, 0f, sp, 0f); Matrix.translateM(mA, 0, r * 0.8f, 0f, 0f); Matrix.rotateM(mA, 0, -45f, 0f, 0f, 1f)
                        litSet(u, model, mA, 1.4f, 1.4f, 1.4f, 1f, 1f, 1f, 1f, 1f, 1f, 30f, 0.3f, 0.45f, 0.7f, 0.55f, 0f, 0.85f)
                        a.leafPair.bind(gen); a.leafPair.draw()
                        litBase(u, a.tStraw, gen)
                        attach(0f, len + 0.01f, 0f, sp, 0f, 180f)
                        litSet(u, model, mA, HIVE_S, HIVE_S, HIVE_S, 3f, 2f, 1f, 1f, 1f, 1f, 14f, 0.08f, 0.35f, 0.5f, 0.1f, 0f, 0.3f)
                        a.hive.bind(gen); a.hive.draw()
                    }
                }
            }
        }
        @Suppress("UNUSED_EXPRESSION") vx
    }

    private fun drawBeeBody(u: LitU, model: FloatArray, gen: Int, s: Float) {
        GLES20.glUniform4f(u.clip0, 0f, 0f, 0f, -1f); GLES20.glUniform4f(u.clip1, 0f, 0f, 0f, -1f); GLES20.glUniform4f(u.node, 1f, 0f, 0f, 0f)
        litBase(u, assets.tWhite, gen)
        litSet(u, model, ident, s, s, s, 1f, 1f, 1f, 1f, 1f, 1f, 60f, 0.5f, 0.3f, 0.7f, 0.2f, 0f, 0.4f)
        assets.beeBody.bind(gen); assets.beeBody.draw()
    }
    private fun drawWings(u: LitU, model: FloatArray, gen: Int, s: Float, t: Float, scale: Float) {
        if (scale <= 0.01f) return
        litBase(u, assets.tWhite, gen)
        val flap = 22f + 48f * sin(t * 62f)
        for (side in 0..1) {
            val sg = if (side == 0) -1f else 1f
            attach(sg * 0.05f * s, 0.12f * s, 0.06f * s, 0f, sg * flap, -12f)
            litSet(u, model, mA, s, s, s, 1f, 1f, 0.92f, 0.96f, 1f, 0.42f, 120f, 1.4f, 0.4f, 1.2f, 0.9f, 0.15f, 1f)
            val m = if (side == 0) assets.wingL else assets.wingR
            m.bind(gen); m.draw()
        }
    }

    // ---------------------------------------------------------------- faces de coupe
    private fun needsCaps(v: SVis): Boolean = when (v.kind) {
        K_BEE -> false
        K_FRUIT -> v.has0
        else -> true
    }

    private fun drawCaps(u: CapU, v: SVis, model: FloatArray) {
        GLES20.glUniform1f(u.seed, v.seed); GLES20.glUniform1f(u.fresh, v.fresh); GLES20.glUniform1f(u.ember, v.ember)
        val a = assets
        if (v.kind == K_FRUIT) {
            val k = v.fruit; val R = v.r
            capFrame(u, model, v.c0, v.c1, R, R, R, a.fruitProf[k], a.fruitYMin[k], a.fruitYMax[k], a.fruitCap[k], 0.99f, 1f, 0f, 0f)
            capPlane(u, v.c0, 0f, 0f, 0f, a.fruitBound[k] * R)
            return
        }
        val r = v.r; val len = v.fullLen
        val prof: Int; val kind: Float
        when (v.kind) { K_BAMBOO -> { prof = SliceAssets.P_BAMBOO; kind = SliceAssets.C_BAMBOO }; K_LOG -> { prof = SliceAssets.P_LOG; kind = SliceAssets.C_WOOD }; else -> { prof = SliceAssets.P_BRANCH; kind = SliceAssets.C_WOOD } }
        val bam = v.kind == K_BAMBOO
        capFrame(u, model, v.c0, v.c1, r, len, r, prof, 0f, 1f, kind, if (bam) 0.995f else 0.985f, if (bam) 0.42f else 1f, if (bam) v.seed * 0.42f else 0f, if (bam) 1f else 0f)
        val ym = (v.s0 + v.s1) / 2f * len
        val ext = sqrt(((v.s1 - v.s0) * len / 2f) * ((v.s1 - v.s0) * len / 2f) + r * r) + 0.02f
        if (v.has0) capPlane(u, v.c0, 0f, ym, 0f, capExtent(v.c0, r, ext))
        if (v.has1) capPlane(u, v.c1, 0f, ym, 0f, capExtent(v.c1, r, ext))
        // bouts d'origine : cernes du bois, creux du bambou
        if (v.s0 <= 1e-4f && v.kind != K_FRUIT) { plT[0] = 0f; plT[1] = -1f; plT[2] = 0f; plT[3] = len * 0.003f; capPlane(u, plT, 0f, len * 0.003f, 0f, r * 1.15f) }
        if (v.s1 >= 0.9999f && (v.kind == K_LOG || v.kind == K_BAMBOO)) { plT[0] = 0f; plT[1] = 1f; plT[2] = 0f; plT[3] = -len * 0.997f; capPlane(u, plT, 0f, len * 0.997f, 0f, r * 1.15f) }
        // ruche : sa propre face (alvéoles), dans son repère
        if (v.kind == K_NEST && (v.has0 || v.has1)) {
            val sp = v.seed * 360f
            attach(0f, len + 0.01f, 0f, sp, 0f, 180f)
            Matrix.multiplyMM(mT2, 0, model, 0, mA, 0)
            toFrame(v.c0, mA, pl0); toFrame(v.c1, mA, pl1)
            capFrame(u, mT2, pl0, pl1, HIVE_S, HIVE_S, HIVE_S, SliceAssets.P_HIVE, -1f, 0f, SliceAssets.C_HIVE, 0.97f, 1f, 0f, 0f)
            if (v.has0) capPlane(u, pl0, 0f, -HIVE_S * 0.45f, 0f, HIVE_S * 1.0f)
            if (v.has1) capPlane(u, pl1, 0f, -HIVE_S * 0.45f, 0f, HIVE_S * 1.0f)
        }
    }
    /** Taille utile d'une face : serrée pour une coupe en travers, le grand rayon pour une coupe en long. */
    private fun capExtent(c: FloatArray, r: Float, ext: Float): Float = if (abs(c[1]) > 0.5f) min(ext, r / abs(c[1]) * 1.12f) else ext
    /** Plan (repère objet) -> repère d'une attache rigide [a] (rotation + translation). */
    private fun toFrame(c: FloatArray, a: FloatArray, out: FloatArray) {
        out[0] = a[0] * c[0] + a[1] * c[1] + a[2] * c[2]
        out[1] = a[4] * c[0] + a[5] * c[1] + a[6] * c[2]
        out[2] = a[8] * c[0] + a[9] * c[1] + a[10] * c[2]
        out[3] = c[0] * a[12] + c[1] * a[13] + c[2] * a[14] + c[3]
    }
    private fun capFrame(u: CapU, model: FloatArray, c0: FloatArray, c1: FloatArray, sx: Float, sy: Float, sz: Float, row: Int, y0: Float, y1: Float, kind: Float, edge: Float,
                         nodeS: Float, nodeO: Float, nodeOn: Float) {
        GLES20.glUniformMatrix4fv(u.model, 1, false, model, 0)
        GLES20.glUniform4f(u.clip0, c0[0], c0[1], c0[2], c0[3]); GLES20.glUniform4f(u.clip1, c1[0], c1[1], c1[2], c1[3])
        GLES20.glUniform3f(u.scale, sx, sy, sz); GLES20.glUniform3f(u.profP, (row + 0.5f) / 16f, y0, y1)
        GLES20.glUniform1f(u.kind, kind); GLES20.glUniform1f(u.edge, edge); GLES20.glUniform4f(u.node, nodeS, nodeO, nodeOn, 0f)
    }
    /** Quadrilatère dans le plan [c] (normale = sens sortant), centré sur la projection de (px, py, pz). */
    private fun capPlane(u: CapU, c: FloatArray, px: Float, py: Float, pz: Float, ext: Float) {
        val nl = sqrt(c[0] * c[0] + c[1] * c[1] + c[2] * c[2])
        if (nl < 1e-5f) return
        val nx = c[0] / nl; val ny = c[1] / nl; val nz = c[2] / nl; val d = c[3] / nl
        val s = nx * px + ny * py + nz * pz + d
        val cx = px - nx * s; val cy = py - ny * s; val cz = pz - nz * s
        // base du plan
        var ax = 0f; var ay = 0f; var az = 0f
        if (abs(nx) < 0.8f) ax = 1f else ay = 1f
        var uxx = ny * az - nz * ay; var uyy = nz * ax - nx * az; var uzz = nx * ay - ny * ax
        val ul = sqrt(uxx * uxx + uyy * uyy + uzz * uzz); uxx /= ul; uyy /= ul; uzz /= ul
        val vxx = ny * uzz - nz * uyy; val vyy = nz * uxx - nx * uzz; val vzz = nx * uyy - ny * uxx
        GLES20.glUniform3f(u.cc, cx, cy, cz)
        GLES20.glUniform3f(u.cu, uxx * ext, uyy * ext, uzz * ext); GLES20.glUniform3f(u.cv, vxx * ext, vyy * ext, vzz * ext)
        GLES20.glUniform3f(u.cn, nx, ny, nz)
        assets.capQuad.bind(progGen); assets.capQuad.draw()
    }

    // ---------------------------------------------------------------- décor
    private fun drawDecor(L: LitU, C: LitU, gen: Int) {
        val a = assets
        lights(L.p)
        GLES20.glUniform4f(L.wind, 999f, 0f, clock, 0f)
        litBase(L, a.tGrass, gen)
        litSet(L, ident, ident, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 8f, 0.03f, 0.3f, 0.15f, 0.05f, 0f, 1f)
        a.terrain.bind(gen); a.terrain.draw()
        litBase(L, a.tStone, gen)
        litSet(L, ident, ident, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 22f, 0.12f, 0.25f, 0.25f, 0f, 0f, 1f)
        a.stone.bind(gen); a.stone.draw()
        litBase(L, a.tWhite, gen)
        litSet(L, ident, ident, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 14f, 0.05f, 0.3f, 0.3f, 0f, 0f, 1f)
        a.wood.bind(gen); a.wood.draw()
        litSet(L, ident, ident, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 4f, 0f, 0.5f, 0.25f, 0f, 0f, 1f)
        a.far.bind(gen); a.far.draw()
        GLES20.glUniform4f(L.wind, 1.6f, 0.012f, clock, 0f)
        litSet(L, ident, ident, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 10f, 0.05f, 0.6f, 0.6f, 0.4f, 0f, 1f)
        a.blobs.bind(gen); a.blobs.draw()
        GLES20.glUniform4f(L.wind, 1.2f, 0.02f, clock, 0f)
        litSet(L, ident, ident, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 50f, 0.35f, 0.3f, 0.45f, 0.1f, 0f, 1f)
        a.grove.bind(gen); a.grove.draw()
        GLES20.glUniform4f(L.wind, 0f, 0.25f, clock, 0f)
        litSet(L, ident, ident, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 12f, 0.12f, 0.6f, 0.5f, 0.35f, 0f, 1f)
        a.grass.bind(gen); a.grass.draw()
        // feuillages détourés (test alpha)
        lights(C.p)
        GLES20.glUniform4f(C.clip0, 0f, 0f, 0f, -1f); GLES20.glUniform4f(C.clip1, 0f, 0f, 0f, -1f); GLES20.glUniform4f(C.node, 1f, 0f, 0f, 0f)
        GLES20.glUniform1f(C.aref, 0.5f)
        GLES20.glUniform4f(C.wind, 1.6f, 0.012f, clock, 0f)
        litBase(C, a.tFoliage, gen)
        litSet(C, ident, ident, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 14f, 0.1f, 0.6f, 0.22f, 0.5f, 0f, 0.85f)
        a.cards.bind(gen); a.cards.draw()
        GLES20.glUniform4f(C.wind, 1.2f, 0.02f, clock, 0f)
        litBase(C, a.tNeedle, gen)
        a.needles.bind(gen); a.needles.draw()
        GLES20.glUniform1f(C.aref, 0f)
        // gravier ratissé
        val G = gravel!!
        lights(G.p)
        litBase(G, a.tNoise, gen)
        GLES20.glUniform4fv(G.rocks, 5, rocks, 0)
        GLES20.glUniform4f(G.wind, 999f, 0f, 0f, 0f)
        litSet(G, ident, ident, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 20f, 0.05f, 0.2f, 0f, 0f, 0f, 1f)
        a.gravel.bind(gen); a.gravel.draw()
        // étang
        val W = water!!
        lights(W.p)
        a.tSky.bind(gen, 0); GLES20.glUniform1i(W.sky, 0); GLES20.glUniform1f(W.time, clock)
        GLES20.glUniform4f(W.wind, 999f, 0f, 0f, 0f)
        litSet(W, ident, ident, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 0f, 0f, 0f, 0f, 0f, 1f)
        a.water.bind(gen); a.water.draw()
        // ciel
        val S = sky!!
        S.use()
        GLES20.glUniformMatrix4fv(S.u("uVP"), 1, false, vp, 0); GLES20.glUniform3f(S.u("uEye"), ex, ey, ez); GLES20.glUniform3f(S.u("uSunDir"), SX, SY, SZ)
        a.tSky.bind(gen, 0); GLES20.glUniform1i(S.u("uSky"), 0)
        a.dome.bind(gen); a.dome.draw()
    }

    // ---------------------------------------------------------------- particules, ombres, soleil
    private fun drawFx(F: FxU, gen: Int) {
        lights(F.p)
        GLES20.glUniform3f(F.camF, bx, by, bz)
        assets.tAtlas.bind(gen, 0); GLES20.glUniform1i(F.tex, 0)
        GLES20.glEnableVertexAttribArray(4)
        // ombres portées sur la pelouse et le gravier (le long de la lumière principale)
        for (i in 0 until g.flying.size) { val f = g.flying[i]; val v = f.vis ?: continue
            val size = when (v.kind) { K_FRUIT -> v.r * 1.1f; K_BEE -> 0.45f; else -> 0f }
            shadow(f.pos.x, f.pos.y, f.pos.z, size, f.rot, if (v.kind == K_FRUIT || v.kind == K_BEE) 0f else (v.s1 - v.s0) * v.fullLen, v.r) }
        for (i in 0 until parts.size) { val p = parts[i]
            val size = when (p.v.kind) { K_FRUIT -> p.v.r * 0.9f * p.scale; K_BEE -> 0.4f * p.scale; else -> 0.35f * p.scale }
            shadow(p.x, p.y, p.z, size, 0f, 0f, 0f) }
        // soleil : halo derrière tout (le décor le cache là où il passe devant)
        val sxw = ex + SX * 250f; val syw = ey + SY * 250f; val szw = ez + SZ * 250f
        softFx.quad(sxw, syw, szw, rx * 70f, ry * 70f, rz * 70f, ux * 70f, uy * 70f, uz * 70f, 0f, 0f, 1f, tu0(T_DISC), tv0(T_DISC), tu1(T_DISC), tv1(T_DISC), 1f, 0.78f, 0.5f, 0.32f, 2f)
        softFx.quad(sxw, syw, szw, rx * 16f, ry * 16f, rz * 16f, ux * 16f, uy * 16f, uz * 16f, 0f, 0f, 1f, tu0(T_DISC), tv0(T_DISC), tu1(T_DISC), tv1(T_DISC), 1f, 0.92f, 0.75f, 0.55f, 2f)
        for (j in 0 until P_N) {
            if (pLife[j] <= 0f) continue
            val life = pLife[j]; val t = 1f - life / pMax[j]
            val s = mixf(pSize[j], pSize1[j], t)
            val kind = pKind[j]; val fl = pFlags[j]
            val tile = pTile[j]
            val u0 = tu0(tile); val v0 = tv0(tile); val u1 = tu1(tile); val v1 = tv1(tile)
            var alpha = pA[j]
            if (kind == PK_ADD || kind == PK_SOFT) alpha *= min(1f, life / (pMax[j] * 0.45f)) * (if (tile == T_RING || tile == T_STAR) 1f else min(1f, t * 8f + 0.2f))
            if (fl and F_FLAT != 0) {
                // posée à plat sur le sol (feuille tombée, flaque de jus)
                val ca = cos(pRot[j]) * s; val sa = sin(pRot[j]) * s
                if (kind == PK_LIT) solidFx.quad(pX[j], pY[j], pZ[j], ca, 0f, sa, -sa, 0f, ca, 0f, 1f, 0f, u0, v0, u1, v1, pR[j], pG[j], pB[j], min(1f, life / 0.5f), 0f)
                else softFx.quad(pX[j], pY[j], pZ[j], ca, 0f, sa, -sa, 0f, ca, 0f, 1f, 0f, u0, v0, u1, v1, pR[j], pG[j], pB[j], pA[j] * min(1f, life / 0.6f),
                    (if (kind == PK_DROP) PK_SOFT else kind).toFloat())
                continue
            }
            when (kind) {
                PK_LIT -> {
                    val c = cos(pRot[j]); val sn = sin(pRot[j]); val fc = cos(pFlip[j]); val fs = sin(pFlip[j])
                    val ax = (rx * c + ux * sn); val ay = (ry * c + uy * sn); val az = (rz * c + uz * sn)
                    val bxx = (-rx * sn + ux * c); val byy = (-ry * sn + uy * c); val bzz = (-rz * sn + uz * c)
                    val fk = if (abs(fc) < 0.18f) (if (fc < 0f) -0.18f else 0.18f) else fc
                    val nx = bx * fc + ax * fs; val ny = by * fc + ay * fs; val nz = bz * fc + az * fs
                    solidFx.quad(pX[j], pY[j], pZ[j], ax * s * fk, ay * s * fk, az * s * fk, bxx * s, byy * s, bzz * s, nx, ny, nz, u0, v0, u1, v1,
                        pR[j], pG[j], pB[j], min(1f, life / 0.4f), 0f)
                }
                PK_DROP -> solidFx.quad(pX[j], pY[j], pZ[j], rx * s, ry * s, rz * s, ux * s, uy * s, uz * s, rx, ry, rz, 0f, 0f, 1f, 1f, pR[j], pG[j], pB[j], 1f, 1f)
                else -> {
                    if (fl and F_FLAME != 0) {
                        // flamme debout, penchée par sa vitesse (elle file avec le geste), qui vacille
                        var ax = pVx[j] * 0.18f; var ay = 1f + max(0f, pVy[j]) * 0.05f; var az = pVz[j] * 0.1f
                        val al = sqrt(ax * ax + ay * ay + az * az); ax /= al; ay /= al; az /= al
                        val fk = 0.85f + 0.15f * sin(clock * 29f + j * 1.7f)
                        FireFx.flame(softFx, pX[j], pY[j], pZ[j], ax, ay, az, s * fk, s * 0.42f, rx, ry, rz, pR[j], pG[j], pB[j], alpha)
                    } else if (fl and F_STREAK != 0) {
                        var dx = pVx[j]; var dy = pVy[j]; var dz = pVz[j]
                        var l = sqrt(dx * dx + dy * dy + dz * dz)
                        if (l < 1e-3f) { dx = gdx; dy = gdy; dz = gdz; l = 1f }
                        dx /= l; dy /= l; dz /= l
                        // largeur perpendiculaire à la vitesse et à la vue
                        var px = dy * bz - dz * by; var py = dz * bx - dx * bz; var pz = dx * by - dy * bx
                        val pl = sqrt(px * px + py * py + pz * pz).coerceAtLeast(1e-4f); px /= pl; py /= pl; pz /= pl
                        val len = when { tile == T_LINE && l < 0.5f -> 1.4f; tile == T_DROP -> s * 5f; else -> s * (1f + l * 0.12f) * 2.5f }
                        softFx.quad(pX[j], pY[j], pZ[j], dx * len, dy * len, dz * len, px * s, py * s, pz * s, 0f, 0f, 1f, u0, v0, u1, v1, pR[j], pG[j], pB[j], alpha, kind.toFloat())
                    } else {
                        val c = cos(pRot[j]) * s; val sn = sin(pRot[j]) * s
                        softFx.quad(pX[j], pY[j], pZ[j], rx * c + ux * sn, ry * c + uy * sn, rz * c + uz * sn, -rx * sn + ux * c, -ry * sn + uy * c, -rz * sn + uz * c,
                            0f, 0f, 1f, u0, v0, u1, v1, pR[j], pG[j], pB[j], alpha, kind.toFloat())
                    }
                }
            }
        }
        // solides (cartes éclairées, gouttes) : écrivent la profondeur
        solidFx.flush(gen)
        GLES20.glDepthMask(false)
        softFx.flush(gen)
        GLES20.glDepthMask(true)
    }
    private fun tu0(t: Int) = (t % 4) * 0.25f + 0.002f
    private fun tv0(t: Int) = (t / 4) * 0.25f + 0.002f
    private fun tu1(t: Int) = (t % 4) * 0.25f + 0.248f
    private fun tv1(t: Int) = (t / 4) * 0.25f + 0.248f

    /** Ombre douce au sol, décalée le long de la lumière ; [len] > 0 : ombre allongée d'un bâton orienté [rotDeg]. */
    private fun shadow(x: Float, y: Float, z: Float, size: Float, rotDeg: Float, len: Float, r: Float) {
        if (y < -0.3f || y > 10f) return
        val h = max(0f, y)
        val gx = x - KX / KY * h; val gz = z - KZ / KY * h
        val a = 0.42f * (1f - h / 10f)
        if (len > 0f) {
            val ra = Math.toRadians(rotDeg.toDouble()).toFloat()
            val dx = cos(ra); val dy = sin(ra)
            // direction du bâton projetée au sol le long de la lumière
            var sx = dx - KX / KY * dy; var sz = -KZ / KY * dy
            val sl = sqrt(sx * sx + sz * sz).coerceAtLeast(1e-3f); sx /= sl; sz /= sl
            val hl = len * 0.5f * sl.coerceAtMost(2f) + 0.15f
            val w = r * 2.2f + 0.14f + h * 0.03f
            softFx.quad(gx, 0.02f, gz, sx * hl, 0f, sz * hl, -sz * w, 0f, sx * w, 0f, 1f, 0f, tu0(T_DISC), tv0(T_DISC), tu1(T_DISC), tv1(T_DISC), 0f, 0f, 0f, a, 3f)
        } else {
            val s = size * (1f + h * 0.06f)
            softFx.quad(gx, 0.02f, gz, s, 0f, 0f, 0f, 0f, s * 0.8f, 0f, 1f, 0f, tu0(T_DISC), tv0(T_DISC), tu1(T_DISC), tv1(T_DISC), 0f, 0f, 0f, a, 3f)
        }
    }

    // ---------------------------------------------------------------- écran
    private fun nx(px: Float) = px / viewW * 2f - 1f
    private fun ny(py: Float) = 1f - py / viewH * 2f

    private fun drawScreen(F: FxU, gen: Int, r: GardenRenderer) {
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        F.p.use()
        GLES20.glUniformMatrix4fv(F.vp, 1, false, ident, 0)
        assets.tAtlas.bind(gen, 0); GLES20.glUniform1i(F.tex, 0)
        // vignette (plus présente pendant le ralenti)
        val vg = 0.42f + 0.25f * zoomK
        screenFx.quad4(-1.25f, 1.25f, -1.25f, -1.25f, 1.25f, -1.25f, 1.25f, 1.25f, tu0(T_VIGN), tv0(T_VIGN), tu1(T_VIGN), tv1(T_VIGN), 1f, 1f, 1f, vg, vg, 3f)
        // traînée de lame
        val tool = g.tool
        val band = tool.band * viewW
        val hw = max(viewW * 0.012f, band * 0.5f); val cw = max(2.2f, viewW * 0.0032f) * (if (tool.id == 13 || tool.id == 15) 1.8f else 1f)
        val tr: Float; val tg: Float; val tb: Float
        when (tool.id) {
            15 -> { tr = 0.45f; tg = 1f; tb = 0.35f }
            13 -> { tr = 0.35f; tg = 0.85f; tb = 1f }
            14 -> { tr = 1f; tg = 0.5f; tb = 0.2f }
            5 -> { tr = 1f; tg = 0.8f; tb = 0.4f }
            else -> { tr = mixf(tool.r, 1f, 0.55f); tg = mixf(tool.g, 1f, 0.55f); tb = mixf(tool.b, 1f, 0.55f) }
        }
        if (tool.id == SWORD_ID) FireFx.trail(screenFx, tX, tY, tT, tS, tHead, tCount, TRAIL_N, clock, viewW, viewH, hw, fingerDown, fingerX, fingerY)
        else if (tCount >= 2) for (pass in 0..1) {
            val w = if (pass == 0) hw else cw
            val cr = if (pass == 0) tr else 1f; val cg = if (pass == 0) tg else 1f; val cb = if (pass == 0) tb else 1f
            val amul = if (pass == 0) 0.55f else 1f
            for (k in tCount - 1 downTo 1) {
                val i1 = (tHead - k + TRAIL_N) % TRAIL_N; val i0 = (i1 - 1 + TRAIL_N) % TRAIL_N
                if (tS[i0] != tS[i1]) continue
                val age0 = clock - tT[i0]; val age1 = clock - tT[i1]
                if (age1 > TRAIL_T) continue
                val f0 = (1f - age0 / TRAIL_T).coerceIn(0f, 1f); val f1 = (1f - age1 / TRAIL_T).coerceIn(0f, 1f)
                // normales moyennées aux points (jonctions sans trou)
                val im = (i0 - 1 + TRAIL_N) % TRAIL_N; val ip = (i1 + 1) % TRAIL_N
                val newest = (tHead - 1 + TRAIL_N) % TRAIL_N
                val a0x = if (tS[im] == tS[i0] && k + 1 <= tCount - 1) tX[im] else tX[i0]; val a0y = if (tS[im] == tS[i0] && k + 1 <= tCount - 1) tY[im] else tY[i0]
                val b1x = if (i1 != newest && tS[ip] == tS[i1]) tX[ip] else tX[i1]; val b1y = if (i1 != newest && tS[ip] == tS[i1]) tY[ip] else tY[i1]
                var d0x = tX[i1] - a0x; var d0y = tY[i1] - a0y; val l0 = sqrt(d0x * d0x + d0y * d0y).coerceAtLeast(1e-3f); d0x /= l0; d0y /= l0
                var d1x = b1x - tX[i0]; var d1y = b1y - tY[i0]; val l1 = sqrt(d1x * d1x + d1y * d1y).coerceAtLeast(1e-3f); d1x /= l1; d1y /= l1
                val w0 = w * f0; val w1 = w * f1
                screenFx.quad4(nx(tX[i0] - d0y * w0), ny(tY[i0] + d0x * w0), nx(tX[i0] + d0y * w0), ny(tY[i0] - d0x * w0),
                    nx(tX[i1] + d1y * w1), ny(tY[i1] - d1x * w1), nx(tX[i1] - d1y * w1), ny(tY[i1] + d1x * w1),
                    tu0(T_BEAM), tv0(T_BEAM), tu1(T_BEAM), tv1(T_BEAM), cr, cg, cb, f0 * amul, f1 * amul, 2f)
            }
        }
        // éclat au bout du doigt
        if (fingerDown && fingerX >= 0f && tool.id != SWORD_ID) {
            val s = hw * 2.2f
            screenFx.quad4(nx(fingerX - s), ny(fingerY - s), nx(fingerX - s), ny(fingerY + s), nx(fingerX + s), ny(fingerY + s), nx(fingerX + s), ny(fingerY - s),
                tu0(T_DISC), tv0(T_DISC), tu1(T_DISC), tv1(T_DISC), tr, tg, tb, 0.5f, 0.5f, 2f)
        }
        // éclair plein écran (combos, outils ultimes, piqûre)
        if (screenFlash > 0.01f) {
            val cu = tu0(T_DISC) + 0.123f; val cv = tv0(T_DISC) + 0.123f
            screenFx.quad4(-1f, 1f, -1f, -1f, 1f, -1f, 1f, 1f, cu, cv, cu, cv, flashR, flashG, flashB, screenFlash * 0.6f, screenFlash * 0.6f, 2f)
        }
        screenFx.flush(gen)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        @Suppress("UNUSED_EXPRESSION") r
    }

    @Suppress("unused") private fun angleOf(x: Float, y: Float) = atan2(y, x)
}
