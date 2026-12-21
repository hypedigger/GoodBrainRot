package com.goodbrainrot.app.ui.garden

import android.opengl.GLES20
import android.opengl.Matrix
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// ===========================================================================
// Jardinier Zen — socle commun des modes en vraie 3D refaits sur le modèle de
// la Tranche (Topiaire, Rush) : programmes et éclairage de SliceGl, textures et
// maillages partagés de SliceAssets, caméra, particules, traînée de lame,
// ciel paramétrable, briques de décor. La Tranche (SliceScene) n'utilise rien
// d'ici : elle reste telle quelle.
// ===========================================================================

/** Uniformes du programme éclairé (avec ou sans plans de coupe / test alpha). */
internal class ZLit(val p: SProg) {
    val vp = p.u("uVP"); val model = p.u("uModel"); val attach = p.u("uAttach"); val scale = p.u("uScale"); val uv = p.u("uUvScale"); val wind = p.u("uWind")
    val tex = p.u("uTex"); val tint = p.u("uTint"); val mat = p.u("uMat"); val transl = p.u("uTransl"); val emis = p.u("uEmis"); val back = p.u("uBack")
    val clip0 = p.u("uClip0"); val clip1 = p.u("uClip1"); val node = p.u("uNode"); val aref = p.u("uAlphaRef")
}
internal class ZFxU(val p: SProg) { val vp = p.u("uVP"); val tex = p.u("uTex"); val camF = p.u("uCamF") }

/** Direction unitaire d'un astre : azimut (0 = droit devant, vers -z ; positif vers +x) et élévation, en degrés. */
internal fun zenDir(azDeg: Float, elDeg: Float): FloatArray {
    val az = Math.toRadians(azDeg.toDouble()).toFloat(); val el = Math.toRadians(elDeg.toDouble()).toFloat()
    return floatArrayOf(sin(az) * cos(el), sin(el), -cos(az) * cos(el))
}

/**
 * Ambiance lumineuse d'une scène : lumière principale, soleil (contre-jour : liseré, transluminescence), ciel / sol,
 * brume (couleur, couleur côté soleil, densité, distance de départ), exposition.
 */
internal class ZLight(val keyDir: FloatArray, val keyCol: FloatArray, val sunDir: FloatArray, val sunCol: FloatArray,
                      val sky: FloatArray, val gnd: FloatArray, val haze: FloatArray, val hazeSun: FloatArray,
                      val fogK: Float, val fogStart: Float, val expo: Float = 1f)

/**
 * Particules et effets d'écran d'une scène (mêmes principes que la Tranche) : bassin fixe, aucune allocation par image.
 * Types : carte éclairée (feuille, copeau, pétale), goutte (sphère simulée), additif (étincelle, anneau), voile (fumée, flaque).
 */
internal class ZenFx(private val n: Int = 640) {
    companion object {
        const val F_GROUND = 1; const val F_SPLAT = 2; const val F_FLUTTER = 4; const val F_STREAK = 8; const val F_FLAT = 16; const val F_FLAME = 32
        const val PK_LIT = 0; const val PK_DROP = 1; const val PK_ADD = 2; const val PK_SOFT = 3
        const val T_LEAF = 0; const val T_PETAL = 1; const val T_CHIP = 2; const val T_DISC = 3; const val T_STAR = 4
        const val T_RING = 5; const val T_BEAM = 6; const val T_PUFF = 7; const val T_LINE = 8; const val T_SEED = 9
        const val T_MAPLE = 10; const val T_VIGN = 11; const val T_DROP = 12
        private const val TRAIL_N = 72; private const val TRAIL_T = 0.2f
        fun tu0(t: Int) = (t % 4) * 0.25f + 0.002f
        fun tv0(t: Int) = (t / 4) * 0.25f + 0.002f
        fun tu1(t: Int) = (t % 4) * 0.25f + 0.248f
        fun tv1(t: Int) = (t / 4) * 0.25f + 0.248f
    }

    val solid = FxBatch(760); val soft = FxBatch(900); val screen = FxBatch(420)
    private val pX = FloatArray(n); private val pY = FloatArray(n); private val pZ = FloatArray(n)
    private val pVx = FloatArray(n); private val pVy = FloatArray(n); private val pVz = FloatArray(n)
    private val pLife = FloatArray(n); private val pMax = FloatArray(n); private val pSize = FloatArray(n); private val pSize1 = FloatArray(n)
    private val pRot = FloatArray(n); private val pRv = FloatArray(n); private val pFlip = FloatArray(n); private val pFv = FloatArray(n)
    private val pR = FloatArray(n); private val pG = FloatArray(n); private val pB = FloatArray(n); private val pA = FloatArray(n)
    private val pGrav = FloatArray(n); private val pDrag = FloatArray(n)
    private val pTile = IntArray(n); private val pKind = IntArray(n); private val pFlags = IntArray(n)
    private var pNext = 0
    /** Hauteur du sol où se posent les particules marquées F_GROUND. */
    var groundY = 0.02f
    /** Sens du dernier geste (monde) : oriente les traits d'impact. */
    var gdx = 1f; var gdy = 0f; var gdz = 0f
    var clock = 0f
    /** Éclair plein écran. */
    var flash = 0f; var flashR = 1f; var flashG = 1f; var flashB = 1f
    // traînée de lame (pixels écran)
    private val tX = FloatArray(TRAIL_N); private val tY = FloatArray(TRAIL_N); private val tT = FloatArray(TRAIL_N); private val tS = IntArray(TRAIL_N)
    private var tHead = 0; private var tCount = 0; private var tStroke = 0; private var tBreak = true
    var fingerX = -1f; private set
    var fingerY = -1f; private set
    var fingerDown = false; private set

    fun emit(kind: Int, tile: Int, x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, life: Float, size: Float, size1: Float,
             r: Float, gg: Float, b: Float, a: Float, grav: Float, drag: Float, flags: Int) {
        var i = pNext; var tries = 0
        while (pLife[i] > 0f && tries < n) { i = (i + 1) % n; tries++ }
        if (tries >= n) return
        pNext = (i + 1) % n
        pX[i] = x; pY[i] = y; pZ[i] = z; pVx[i] = vx; pVy[i] = vy; pVz[i] = vz
        pLife[i] = life; pMax[i] = life; pSize[i] = size; pSize1[i] = size1
        pRot[i] = Random.nextFloat() * TAU; pRv[i] = (Random.nextFloat() - 0.5f) * 10f
        pFlip[i] = Random.nextFloat() * TAU; pFv[i] = (Random.nextFloat() - 0.5f) * 12f
        pR[i] = r; pG[i] = gg; pB[i] = b; pA[i] = a; pGrav[i] = grav; pDrag[i] = drag
        pTile[i] = tile; pKind[i] = kind; pFlags[i] = flags
    }
    /** Copeau de bois qui saute et retombe. */
    fun chip(x: Float, y: Float, z: Float, r: Float, gg: Float, b: Float, s: Float) {
        val k = 0.85f + Random.nextFloat() * 0.3f
        emit(PK_LIT, T_CHIP, x, y, z, (Random.nextFloat() - 0.5f) * 5f, 1.5f + Random.nextFloat() * 4f, (Random.nextFloat() - 0.3f) * 3f,
            0.9f + Random.nextFloat() * 0.5f, s * (0.7f + Random.nextFloat() * 0.6f), s * 0.8f, r * k, gg * k, b * k, 1f, 9.5f, 0.4f, F_GROUND)
    }
    /** Feuille / pétale qui voltige ([tile] = T_LEAF, T_PETAL, T_MAPLE) ; [spread] = force de l'éclatement. */
    fun leaf(x: Float, y: Float, z: Float, r: Float, gg: Float, b: Float, tile: Int, s: Float, spread: Float = 1f) {
        emit(PK_LIT, tile, x, y, z, (Random.nextFloat() - 0.5f) * 4f * spread, (1f + Random.nextFloat() * 2.5f) * spread, (Random.nextFloat() - 0.3f) * 2.5f * spread,
            1.6f + Random.nextFloat() * 0.8f, s * (0.8f + Random.nextFloat() * 0.5f), s, r, gg, b, 1f, 2.6f, 1.4f, F_FLUTTER or F_GROUND)
    }
    fun puff(x: Float, y: Float, z: Float, r: Float, gg: Float, b: Float, s: Float, a: Float = 0.35f) {
        emit(PK_SOFT, T_PUFF, x, y, z, (Random.nextFloat() - 0.5f) * 1.4f, Random.nextFloat() * 0.8f, (Random.nextFloat() - 0.5f) * 0.6f,
            0.7f + Random.nextFloat() * 0.4f, s * 0.6f, s * 1.8f, r, gg, b, a, -0.3f, 1.8f, 0)
    }
    fun sparks(x: Float, y: Float, z: Float, r: Float, gg: Float, b: Float, count: Int, speed: Float = 1f) {
        repeat(count) {
            val a = Random.nextFloat() * TAU; val sp = (3f + Random.nextFloat() * 5f) * speed
            emit(PK_ADD, T_LINE, x, y, z, cos(a) * sp, sin(a) * sp + 1f, (Random.nextFloat() - 0.5f) * 2f, 0.25f + Random.nextFloat() * 0.2f, 0.05f, 0.02f, r, gg, b, 1f, 6f, 0.5f, F_STREAK)
        }
    }
    /** Petite étoile qui scintille sur place puis s'éteint. */
    fun twinkle(x: Float, y: Float, z: Float, r: Float, gg: Float, b: Float, s: Float, life: Float = 0.45f) {
        emit(PK_ADD, T_STAR, x, y, z, 0f, 0.25f, 0f, life, s, s * 0.3f, r, gg, b, 1f, 0f, 0f, 0)
    }
    fun ring(x: Float, y: Float, z: Float, r: Float, gg: Float, b: Float, s: Float, toCam: Float = 0.4f) {
        emit(PK_ADD, T_RING, x, y, z + toCam, 0f, 0f, 0f, 0.32f, s * 0.15f, s, r, gg, b, 0.6f, 0f, 0f, 0)
    }
    /** Éclair d'impact : anneau, étoile, trait dans le sens du geste. */
    fun impact(x: Float, y: Float, z: Float, r: Float, gg: Float, b: Float, s: Float) {
        ring(x, y, z, r, gg, b, 1.5f * s)
        emit(PK_ADD, T_STAR, x, y, z + 0.45f, 0f, 0f, 0f, 0.15f, 0.7f * s, 0.4f * s, r, gg, b, 0.8f, 0f, 0f, 0)
        emit(PK_ADD, T_LINE, x, y, z + 0.5f, gdx * 0.01f, gdy * 0.01f, 0f, 0.18f, 0.16f * s, 0.05f, 1f, 1f, 1f, 1f, 0f, 0f, F_STREAK)
    }
    /** Goutte (eau, jus, miel) qui retombe ; [splat] : petite flaque au sol. */
    fun drop(x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, r: Float, gg: Float, b: Float, s: Float, life: Float = 1.2f, splat: Boolean = true) {
        emit(PK_DROP, T_DISC, x, y, z, vx, vy, vz, life, s, s * 0.8f, r, gg, b, 1f, 9.5f, 0.2f, if (splat) F_GROUND or F_SPLAT else F_GROUND)
    }
    // ---------------------------------------------------------------- Épée de feu (feu joyeux : additif, sans fumée)
    /** Braise qui monte en voletant et s'éteint ; [spread] = dispersion du départ, [up] = élan. */
    fun ember(x: Float, y: Float, z: Float, spread: Float, up: Float, s: Float = 1f) {
        val w = Random.nextFloat()
        emit(PK_ADD, T_DISC, x + (Random.nextFloat() - 0.5f) * spread, y + (Random.nextFloat() - 0.5f) * spread, z + 0.05f,
            (Random.nextFloat() - 0.5f) * 1.4f * up, (0.6f + Random.nextFloat() * 1.4f) * up, (Random.nextFloat() - 0.3f) * 0.7f,
            0.55f + Random.nextFloat() * 0.7f, (0.035f + Random.nextFloat() * 0.03f) * s, 0.008f * s, 1f, 0.42f + 0.40f * w, 0.06f + 0.22f * w, 1f, -1.3f, 1.5f, F_FLUTTER)
    }
    /** Langue de flamme (case FireFx.T_FLAME) qui monte et rétrécit, dessinée debout et penchée par sa vitesse. */
    fun lick(x: Float, y: Float, z: Float, h: Float, vx: Float, vy: Float, vz: Float, life: Float, warm: Float = 0.5f) {
        emit(PK_ADD, FireFx.T_FLAME, x, y, z, vx, vy, vz, life, h, h * 0.35f, 1f, 0.55f + 0.35f * warm, 0.14f + 0.35f * warm * warm, 0.85f, -1f, 2.2f, F_FLAME)
    }
    /** Coupe à l'Épée de feu : flammèches au point de coupe, braises, étincelles orange, lueur ([k] = taille). */
    fun fireCut(x: Float, y: Float, z: Float, k: Float) {
        repeat(4) { lick(x + (Random.nextFloat() - 0.5f) * 0.2f * k, y, z + 0.08f, (0.20f + Random.nextFloat() * 0.18f) * k, gdx * 0.6f + (Random.nextFloat() - 0.5f) * 0.8f, 0.9f + Random.nextFloat() * 0.8f, 0.1f, 0.32f + Random.nextFloat() * 0.2f, Random.nextFloat()) }
        repeat(9) { ember(x, y, z + 0.05f, 0.22f * k, 1.1f, k) }
        sparks(x, y, z + 0.1f, 1f, 0.62f, 0.18f, 7, 0.7f)
        emit(PK_ADD, T_DISC, x, y, z + 0.2f, 0f, 0.15f, 0f, 0.32f, 0.35f * k, 0.65f * k, 1f, 0.45f, 0.10f, 0.50f, 0f, 0f, 0)
    }
    /** Gerbe de flammes (première coupe d'un geste, équipement) : anneau orange, flammes en couronne, braises. */
    fun fireBurst(x: Float, y: Float, z: Float, k: Float) {
        ring(x, y, z, 1f, 0.55f, 0.12f, 2.2f * k)
        repeat(9) { val a = Random.nextFloat() * TAU; val sp = (1.0f + Random.nextFloat() * 1.4f) * k
            lick(x, y, z + 0.15f, (0.30f + Random.nextFloat() * 0.25f) * k, cos(a) * sp, sin(a).coerceAtLeast(-0.2f) * sp + 1.2f * k, 0.2f, 0.42f + Random.nextFloat() * 0.25f, Random.nextFloat()) }
        repeat(14) { ember(x, y, z + 0.1f, 0.4f * k, 1.6f, k) }
    }

    fun flashScreen(a: Float, r: Float, gg: Float, b: Float) { if (a >= flash) { flash = a; flashR = r; flashG = gg; flashB = b } }

    /** Point du geste (thread GL) ; [down] faux = fin du geste. */
    fun trailPoint(x: Float, y: Float, down: Boolean) {
        if (!down) { tBreak = true; fingerDown = false; return }
        if (tBreak) { tStroke++; tBreak = false }
        fingerDown = true; fingerX = x; fingerY = y
        tX[tHead] = x; tY[tHead] = y; tT[tHead] = clock; tS[tHead] = tStroke
        tHead = (tHead + 1) % TRAIL_N; tCount = min(TRAIL_N, tCount + 1)
    }

    /** [dt] temps du jeu (ralenti compris), [dt0] temps réel. */
    fun update(dt: Float, dt0: Float) {
        clock += dt0
        for (j in 0 until n) {
            if (pLife[j] <= 0f) continue
            pLife[j] -= dt
            if (pLife[j] <= 0f) continue
            val dk = 1f - min(1f, pDrag[j] * dt)
            pVx[j] *= dk; pVy[j] = pVy[j] * dk - pGrav[j] * dt; pVz[j] *= dk
            val fl = pFlags[j]
            if (fl and F_FLUTTER != 0) { pVx[j] += sin(clock * 3.1f + j) * 2.2f * dt; pVz[j] += cos(clock * 2.3f + j * 1.7f) * 1.2f * dt }
            pX[j] += pVx[j] * dt; pY[j] += pVy[j] * dt; pZ[j] += pVz[j] * dt
            pRot[j] += pRv[j] * dt; pFlip[j] += pFv[j] * dt
            if (fl and F_GROUND != 0 && pY[j] < groundY && pVy[j] < 0f) {
                if (fl and F_SPLAT != 0) {
                    val r0 = pR[j]; val g0 = pG[j]; val b0 = pB[j]; val s0 = pSize[j]; val x0 = pX[j]; val z0 = pZ[j]
                    pLife[j] = 0f
                    emit(PK_SOFT, T_DISC, x0, groundY, z0, 0f, 0f, 0f, 1.1f, s0 * 2.5f, s0 * 3.8f, 0.35f + r0 * 0.6f, 0.35f + g0 * 0.6f, 0.30f + b0 * 0.6f, 0.30f, 0f, 0f, F_FLAT)
                } else {
                    pY[j] = groundY; pVy[j] = -pVy[j] * 0.25f; pVx[j] *= 0.5f; pVz[j] *= 0.5f; pRv[j] *= 0.4f; pFv[j] *= 0.3f
                    if (abs(pVy[j]) < 0.4f) { pVy[j] = 0f; pGrav[j] = 0f; pFv[j] = 0f; pFlip[j] = 0f; pFlags[j] = fl or F_FLAT }
                }
            }
        }
        if (flash > 0f) flash = max(0f, flash - dt0 * 2.6f)
    }

    /** Disque d'ombre douce posé au sol (demi-axes [ax, az] et [bx, bz]). */
    fun shadowQuad(x: Float, y: Float, z: Float, ax: Float, az: Float, bx: Float, bz: Float, alpha: Float) {
        soft.quad(x, y, z, ax, 0f, az, bx, 0f, bz, 0f, 1f, 0f, tu0(T_DISC), tv0(T_DISC), tu1(T_DISC), tv1(T_DISC), 0f, 0f, 0f, alpha, 3f)
    }
    /** Halo additif face caméra (soleil, lueur d'une pousse dorée…) ; [cam] = droite, haut, arrière de la caméra. */
    fun glow(cam: FloatArray, x: Float, y: Float, z: Float, s: Float, r: Float, gg: Float, b: Float, a: Float, tile: Int = T_DISC) {
        soft.quad(x, y, z, cam[0] * s, cam[1] * s, cam[2] * s, cam[3] * s, cam[4] * s, cam[5] * s, 0f, 0f, 1f, tu0(tile), tv0(tile), tu1(tile), tv1(tile), r, gg, b, a, 2f)
    }

    /**
     * Remplit les lots avec les particules et les dessine (programme [F] déjà réglé : lumières, uVP, atlas, attribut 4 activé).
     * [cam] = droite (0..2), haut (3..5), arrière (6..8) de la caméra.
     */
    fun draw(cam: FloatArray, gen: Int) {
        val rx = cam[0]; val ry = cam[1]; val rz = cam[2]; val ux = cam[3]; val uy = cam[4]; val uz = cam[5]; val bx = cam[6]; val by = cam[7]; val bz = cam[8]
        for (j in 0 until n) {
            if (pLife[j] <= 0f) continue
            val life = pLife[j]; val t = 1f - life / pMax[j]
            val s = mixf(pSize[j], pSize1[j], t)
            val kind = pKind[j]; val fl = pFlags[j]
            val tile = pTile[j]
            val u0 = tu0(tile); val v0 = tv0(tile); val u1 = tu1(tile); val v1 = tv1(tile)
            var alpha = pA[j]
            if (kind == PK_ADD || kind == PK_SOFT) alpha *= min(1f, life / (pMax[j] * 0.45f)) * (if (tile == T_RING || tile == T_STAR) 1f else min(1f, t * 8f + 0.2f))
            if (fl and F_FLAT != 0) {
                val ca = cos(pRot[j]) * s; val sa = sin(pRot[j]) * s
                if (kind == PK_LIT) solid.quad(pX[j], pY[j], pZ[j], ca, 0f, sa, -sa, 0f, ca, 0f, 1f, 0f, u0, v0, u1, v1, pR[j], pG[j], pB[j], min(1f, life / 0.5f), 0f)
                else soft.quad(pX[j], pY[j], pZ[j], ca, 0f, sa, -sa, 0f, ca, 0f, 1f, 0f, u0, v0, u1, v1, pR[j], pG[j], pB[j], pA[j] * min(1f, life / 0.6f),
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
                    solid.quad(pX[j], pY[j], pZ[j], ax * s * fk, ay * s * fk, az * s * fk, bxx * s, byy * s, bzz * s, nx, ny, nz, u0, v0, u1, v1,
                        pR[j], pG[j], pB[j], min(1f, life / 0.4f), 0f)
                }
                PK_DROP -> solid.quad(pX[j], pY[j], pZ[j], rx * s, ry * s, rz * s, ux * s, uy * s, uz * s, rx, ry, rz, 0f, 0f, 1f, 1f, pR[j], pG[j], pB[j], 1f, 1f)
                else -> {
                    if (fl and F_FLAME != 0) {
                        // flamme debout, penchée par sa vitesse, qui vacille
                        var ax = pVx[j] * 0.18f; var ay = 1f + max(0f, pVy[j]) * 0.05f; var az = pVz[j] * 0.1f
                        val al = sqrt(ax * ax + ay * ay + az * az); ax /= al; ay /= al; az /= al
                        val fk = 0.85f + 0.15f * sin(clock * 29f + j * 1.7f)
                        FireFx.flame(soft, pX[j], pY[j], pZ[j], ax, ay, az, s * fk, s * 0.42f, rx, ry, rz, pR[j], pG[j], pB[j], alpha)
                    } else if (fl and F_STREAK != 0) {
                        var dx = pVx[j]; var dy = pVy[j]; var dz = pVz[j]
                        var l = sqrt(dx * dx + dy * dy + dz * dz)
                        if (l < 1e-3f) { dx = gdx; dy = gdy; dz = gdz; l = 1f }
                        dx /= l; dy /= l; dz /= l
                        var px = dy * bz - dz * by; var py = dz * bx - dx * bz; var pz = dx * by - dy * bx
                        val pl = sqrt(px * px + py * py + pz * pz).coerceAtLeast(1e-4f); px /= pl; py /= pl; pz /= pl
                        val len = when { tile == T_LINE && l < 0.5f -> 1.4f; tile == T_DROP -> s * 5f; else -> s * (1f + l * 0.12f) * 2.5f }
                        soft.quad(pX[j], pY[j], pZ[j], dx * len, dy * len, dz * len, px * s, py * s, pz * s, 0f, 0f, 1f, u0, v0, u1, v1, pR[j], pG[j], pB[j], alpha, kind.toFloat())
                    } else {
                        val c = cos(pRot[j]) * s; val sn = sin(pRot[j]) * s
                        soft.quad(pX[j], pY[j], pZ[j], rx * c + ux * sn, ry * c + uy * sn, rz * c + uz * sn, -rx * sn + ux * c, -ry * sn + uy * c, -rz * sn + uz * c,
                            0f, 0f, 1f, u0, v0, u1, v1, pR[j], pG[j], pB[j], alpha, kind.toFloat())
                    }
                }
            }
        }
        solid.flush(gen)
        GLES20.glDepthMask(false)
        soft.flush(gen)
        GLES20.glDepthMask(true)
    }

    /**
     * Calque d'écran (programme [F] réglé avec uVP = identité, sans test de profondeur) : vignette, traînée de lame de
     * l'outil, éclat au bout du doigt, éclair plein écran.
     */
    fun drawScreen(gen: Int, viewW: Float, viewH: Float, tool: GTool, vignette: Float, trail: Boolean = true) {
        fun nx(px: Float) = px / viewW * 2f - 1f
        fun ny(py: Float) = 1f - py / viewH * 2f
        if (vignette > 0.01f) screen.quad4(-1.25f, 1.25f, -1.25f, -1.25f, 1.25f, -1.25f, 1.25f, 1.25f, tu0(T_VIGN), tv0(T_VIGN), tu1(T_VIGN), tv1(T_VIGN), 1f, 1f, 1f, vignette, vignette, 3f)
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
        if (trail && tool.id == SWORD_ID) {
            // Épée de feu : arc de feu qui reste un instant, flammes qui en montent, boule de feu au bout du doigt
            FireFx.trail(screen, tX, tY, tT, tS, tHead, tCount, TRAIL_N, clock, viewW, viewH, hw, fingerDown, fingerX, fingerY)
        } else if (trail && tCount >= 2) for (pass in 0..1) {
            val w = if (pass == 0) hw else cw
            val cr = if (pass == 0) tr else 1f; val cg = if (pass == 0) tg else 1f; val cb = if (pass == 0) tb else 1f
            val amul = if (pass == 0) 0.55f else 1f
            for (k in tCount - 1 downTo 1) {
                val i1 = (tHead - k + TRAIL_N) % TRAIL_N; val i0 = (i1 - 1 + TRAIL_N) % TRAIL_N
                if (tS[i0] != tS[i1]) continue
                val age0 = clock - tT[i0]; val age1 = clock - tT[i1]
                if (age1 > TRAIL_T) continue
                val f0 = (1f - age0 / TRAIL_T).coerceIn(0f, 1f); val f1 = (1f - age1 / TRAIL_T).coerceIn(0f, 1f)
                val im = (i0 - 1 + TRAIL_N) % TRAIL_N; val ip = (i1 + 1) % TRAIL_N
                val newest = (tHead - 1 + TRAIL_N) % TRAIL_N
                val a0x = if (tS[im] == tS[i0] && k + 1 <= tCount - 1) tX[im] else tX[i0]; val a0y = if (tS[im] == tS[i0] && k + 1 <= tCount - 1) tY[im] else tY[i0]
                val b1x = if (i1 != newest && tS[ip] == tS[i1]) tX[ip] else tX[i1]; val b1y = if (i1 != newest && tS[ip] == tS[i1]) tY[ip] else tY[i1]
                var d0x = tX[i1] - a0x; var d0y = tY[i1] - a0y; val l0 = sqrt(d0x * d0x + d0y * d0y).coerceAtLeast(1e-3f); d0x /= l0; d0y /= l0
                var d1x = b1x - tX[i0]; var d1y = b1y - tY[i0]; val l1 = sqrt(d1x * d1x + d1y * d1y).coerceAtLeast(1e-3f); d1x /= l1; d1y /= l1
                val w0 = w * f0; val w1 = w * f1
                screen.quad4(nx(tX[i0] - d0y * w0), ny(tY[i0] + d0x * w0), nx(tX[i0] + d0y * w0), ny(tY[i0] - d0x * w0),
                    nx(tX[i1] + d1y * w1), ny(tY[i1] - d1x * w1), nx(tX[i1] - d1y * w1), ny(tY[i1] + d1x * w1),
                    tu0(T_BEAM), tv0(T_BEAM), tu1(T_BEAM), tv1(T_BEAM), cr, cg, cb, f0 * amul, f1 * amul, 2f)
            }
        }
        if (trail && fingerDown && fingerX >= 0f && tool.id != SWORD_ID) {
            val s = hw * 2.2f
            screen.quad4(nx(fingerX - s), ny(fingerY - s), nx(fingerX - s), ny(fingerY + s), nx(fingerX + s), ny(fingerY + s), nx(fingerX + s), ny(fingerY - s),
                tu0(T_DISC), tv0(T_DISC), tu1(T_DISC), tv1(T_DISC), tr, tg, tb, 0.5f, 0.5f, 2f)
        }
        if (flash > 0.01f) {
            val cu = tu0(T_DISC) + 0.123f; val cv = tv0(T_DISC) + 0.123f
            screen.quad4(-1f, 1f, -1f, -1f, 1f, -1f, 1f, 1f, cu, cv, cu, cv, flashR, flashG, flashB, flash * 0.6f, flash * 0.6f, 2f)
        }
        screen.flush(gen)
    }
}

/**
 * Base d'une scène 3D : chargement des ressources en arrière-plan (celles de la Tranche, partagées, puis les siennes),
 * programmes, caméra, lumières, tracés éclairés, ciel, particules. La sous-classe appelle [startLoading] à la FIN de
 * son init (ses propres champs doivent exister avant que le fil d'arrière-plan n'y écrive).
 */
internal abstract class ZenScene(protected val g: GardenGame, private val tag: String) {
    protected lateinit var assets: SliceAssets
    @Volatile private var assetsReady = false
    @Volatile private var loadFailed = false
    private var progGen = -1
    protected var litU: ZLit? = null; protected var cutU: ZLit? = null; protected var fxU: ZFxU? = null; private var skyP: SProg? = null
    /** Vrai quand tout est prêt à dessiner (le temps de jeu ne court qu'à partir de là). */
    val ready: Boolean get() = assetsReady && litU != null
    protected var gen = 0

    protected val proj = FloatArray(16); protected val view = FloatArray(16); protected val vp = FloatArray(16)
    protected val ident = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
    /** Droite (0..2), haut (3..5), arrière (6..8) de la caméra. */
    protected val cam = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
    protected var ex = 0f; protected var ey = 3f; protected var ez = 8f
    protected var viewW = 1f; protected var viewH = 1f
    protected var clock = 0f
    val fx = ZenFx()
    protected abstract val light: ZLight
    /** Maillages et textures propres à la scène (fil d'arrière-plan ; [assets] est déjà là). */
    protected abstract fun buildAssets()

    protected fun startLoading() {
        Thread({
            try { val t0 = System.nanoTime(); assets = SliceAssets.obtain(); buildAssets(); assetsReady = true
                android.util.Log.i(tag, "scene built in ${(System.nanoTime() - t0) / 1_000_000} ms") }
            catch (t: Throwable) { android.util.Log.e(tag, "assets failed", t); loadFailed = true }
        }, "$tag-assets").apply { isDaemon = true; start() }
    }

    /** Point du geste : traînée de lame (appelé par le jeu, thread GL). */
    fun trailPoint(x: Float, y: Float, down: Boolean) = fx.trailPoint(x, y, down)

    /** Début d'image : programmes (recompilés si le contexte GL a changé), états GL. Faux = rien à dessiner pour l'instant. */
    protected fun begin(r: GardenRenderer): Boolean {
        if (loadFailed) { r.failed = true; return false }
        if (!assetsReady) return false
        gen = SliceGpu.sync(r)
        if (progGen != gen) {
            progGen = gen
            val s = SliceGpu.shaders ?: SliceShaders.build().also { SliceGpu.shaders = it }
            if (s == null) { r.failed = true; litU = null; return false }
            litU = ZLit(s.lit); cutU = ZLit(s.cut); fxU = ZFxU(s.fx); skyP = s.sky
        }
        viewW = r.viewW.toFloat(); viewH = r.viewH.toFloat()
        for (i in 0..7) GLES20.glDisableVertexAttribArray(i)
        for (i in 0..3) GLES20.glEnableVertexAttribArray(i)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST); GLES20.glDepthMask(true)
        return true
    }
    protected fun end() {
        GLES20.glDisableVertexAttribArray(4)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0); GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST); GLES20.glDepthMask(true)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
    }

    /** Caméra : règle aussi celle du renderer (projection des touchers par le jeu). */
    protected fun camera(r: GardenRenderer, cx: Float, cy: Float, cz: Float, tx: Float, ty: Float, tz: Float, fov0: Float) {
        val fov = fov0 * g.viewZoom
        r.eye.x = cx; r.eye.y = cy; r.eye.z = cz; r.target.x = tx; r.target.y = ty; r.target.z = tz; r.fov = fov
        r.setCamera()
        ex = cx; ey = cy; ez = cz
        Matrix.perspectiveM(proj, 0, fov, viewW / max(1f, viewH), 0.5f, 600f)
        Matrix.setLookAtM(view, 0, cx, cy, cz, tx, ty, tz, 0f, 1f, 0f)
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
        cam[0] = view[0]; cam[1] = view[4]; cam[2] = view[8]; cam[3] = view[1]; cam[4] = view[5]; cam[5] = view[9]; cam[6] = view[2]; cam[7] = view[6]; cam[8] = view[10]
    }

    /** Active [p] et lui donne les lumières de la scène, l'œil et la matrice vue-projection. */
    protected fun lights(p: SProg) {
        val l = light
        p.use()
        GLES20.glUniform3f(p.u("uKeyDir"), l.keyDir[0], l.keyDir[1], l.keyDir[2]); GLES20.glUniform3f(p.u("uKeyCol"), l.keyCol[0], l.keyCol[1], l.keyCol[2])
        GLES20.glUniform3f(p.u("uSunDir"), l.sunDir[0], l.sunDir[1], l.sunDir[2]); GLES20.glUniform3f(p.u("uSunCol"), l.sunCol[0], l.sunCol[1], l.sunCol[2])
        GLES20.glUniform3f(p.u("uSkyCol"), l.sky[0], l.sky[1], l.sky[2]); GLES20.glUniform3f(p.u("uGndCol"), l.gnd[0], l.gnd[1], l.gnd[2])
        GLES20.glUniform3f(p.u("uEye"), ex, ey, ez)
        GLES20.glUniform3f(p.u("uHaze"), l.haze[0], l.haze[1], l.haze[2]); GLES20.glUniform3f(p.u("uHazeSun"), l.hazeSun[0], l.hazeSun[1], l.hazeSun[2])
        GLES20.glUniform2f(p.u("uFogK"), l.fogK, l.fogStart); GLES20.glUniform1f(p.u("uExpo"), l.expo)
        val vpl = p.u("uVP"); if (vpl >= 0) GLES20.glUniformMatrix4fv(vpl, 1, false, vp, 0)
    }
    /** Programme éclairé prêt à dessiner des maillages entiers (pas de coupe, pas de test alpha, pas de vent). */
    protected fun useLit(u: ZLit) {
        lights(u.p)
        GLES20.glUniform4f(u.wind, 999f, 0f, clock, 0f)
        if (u.clip0 >= 0) { GLES20.glUniform4f(u.clip0, 0f, 0f, 0f, -1f); GLES20.glUniform4f(u.clip1, 0f, 0f, 0f, -1f); GLES20.glUniform4f(u.node, 1f, 0f, 0f, 0f); GLES20.glUniform1f(u.aref, 0f) }
    }
    /** Vent : rien ne bouge sous [baseY], amplitude [amp] par mètre au-dessus. */
    protected fun wind(u: ZLit, baseY: Float, amp: Float) = GLES20.glUniform4f(u.wind, baseY, amp, clock, 0f)
    protected fun alphaRef(u: ZLit, a: Float) { if (u.aref >= 0) GLES20.glUniform1f(u.aref, a) }
    protected fun clipPlanes(u: ZLit, c0: FloatArray?, c1: FloatArray?) {
        if (u.clip0 < 0) return
        if (c0 != null) GLES20.glUniform4f(u.clip0, c0[0], c0[1], c0[2], c0[3]) else GLES20.glUniform4f(u.clip0, 0f, 0f, 0f, -1f)
        if (c1 != null) GLES20.glUniform4f(u.clip1, c1[0], c1[1], c1[2], c1[3]) else GLES20.glUniform4f(u.clip1, 0f, 0f, 0f, -1f)
    }
    protected fun litTex(u: ZLit, tex: STex) { tex.bind(gen, 0); GLES20.glUniform1i(u.tex, 0) }
    /**
     * Réglages d'un tracé éclairé : matrices, échelle du maillage, échelle d'uv, teinte (a = opacité), matériau
     * (brillance, spéculaire, enveloppe, liseré), transluminescence, lumière propre, assombrissement des faces arrière.
     */
    protected fun litSet(u: ZLit, model: FloatArray, attach: FloatArray, sx: Float, sy: Float, sz: Float, uvx: Float, uvy: Float,
                         tr: Float, tg: Float, tb: Float, ta: Float, gloss: Float, spec: Float, wrap: Float, rim: Float, transl: Float, emis: Float, back: Float) {
        GLES20.glUniformMatrix4fv(u.model, 1, false, model, 0); GLES20.glUniformMatrix4fv(u.attach, 1, false, attach, 0)
        GLES20.glUniform3f(u.scale, sx, sy, sz); GLES20.glUniform2f(u.uv, uvx, uvy)
        GLES20.glUniform4f(u.tint, tr, tg, tb, ta); GLES20.glUniform4f(u.mat, gloss, spec, wrap, rim)
        GLES20.glUniform1f(u.transl, transl); GLES20.glUniform1f(u.emis, emis); GLES20.glUniform1f(u.back, back)
    }
    /** Tracé courant : maillage du décor (matrices identité, couleurs par sommet). */
    protected fun litDecor(u: ZLit, mesh: SMesh, gloss: Float, spec: Float, wrap: Float, rim: Float, transl: Float, back: Float = 1f) {
        litSet(u, ident, ident, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, gloss, spec, wrap, rim, transl, 0f, back)
        mesh.bind(gen); mesh.draw()
    }

    /** Ciel : dôme autour de l'œil (à dessiner en dernier parmi les opaques). */
    protected fun drawSky(tex: STex) {
        val s = skyP ?: return
        s.use()
        GLES20.glUniformMatrix4fv(s.u("uVP"), 1, false, vp, 0); GLES20.glUniform3f(s.u("uEye"), ex, ey, ez)
        GLES20.glUniform3f(s.u("uSunDir"), light.sunDir[0], light.sunDir[1], light.sunDir[2])
        tex.bind(gen, 0); GLES20.glUniform1i(s.u("uSky"), 0)
        assets.dome.bind(gen); assets.dome.draw()
    }

    /** Particules du monde (à dessiner après les opaques). */
    protected fun drawFx() {
        val f = fxU ?: return
        lights(f.p)
        GLES20.glUniform3f(f.camF, cam[6], cam[7], cam[8])
        assets.tAtlas.bind(gen, 0); GLES20.glUniform1i(f.tex, 0)
        GLES20.glEnableVertexAttribArray(4)
        fx.draw(cam, gen)
    }
    /** Calque d'écran : vignette, traînée de lame, éclair. */
    protected fun drawScreen(vignette: Float, trail: Boolean = true) {
        val f = fxU ?: return
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        f.p.use()
        GLES20.glUniformMatrix4fv(f.vp, 1, false, ident, 0)
        assets.tAtlas.bind(gen, 0); GLES20.glUniform1i(f.tex, 0)
        GLES20.glEnableVertexAttribArray(4)
        fx.drawScreen(gen, viewW, viewH, g.tool, vignette, trail)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    }

    /** Point de l'écran -> point du monde sur le plan z = [z]. */
    private val ray3 = FloatArray(3)
    protected fun rayZ(r: GardenRenderer, sx: Float, sy: Float, z: Float, out: FloatArray) {
        r.unprojectF(sx, sy, ray3)
        val k = if (abs(ray3[2]) > 1e-4f) (z - ez) / ray3[2] else 8f
        out[0] = ex + ray3[0] * k; out[1] = ey + ray3[1] * k; out[2] = ez + ray3[2] * k
    }
}

// ---------------------------------------------------------------------------- ciels et décors

internal object ZenTex {
    private fun argb(r: Float, g: Float, b: Float, a: Float = 1f): Int =
        ((a.coerceIn(0f, 1f) * 255f + 0.5f).toInt() shl 24) or ((r.coerceIn(0f, 1f) * 255f + 0.5f).toInt() shl 16) or
            ((g.coerceIn(0f, 1f) * 255f + 0.5f).toInt() shl 8) or (b.coerceIn(0f, 1f) * 255f + 0.5f).toInt()

    /**
     * Ciel (même projection que celui de la Tranche : azimut -100°..100°, élévation 70°..-6°). Dégradé [horizon] ->
     * [band] (bande au-dessus de l'horizon) -> [zenith], halo du soleil [halo] de force [haloK], nuages éclairés
     * ([cloudLit] côté soleil, [cloudShade] à l'ombre), couverture [cover] (0 = ciel pur … 1 = très nuageux).
     */
    fun sky(sunAzDeg: Float, sunElDeg: Float, horizon: FloatArray, band: FloatArray, zenith: FloatArray, halo: FloatArray, haloK: Float,
            cloudLit: FloatArray, cloudShade: FloatArray, cover: Float, seed: Int): STex {
        val w = 512; val h = 256
        val px = IntArray(w * h)
        val sd3 = zenDir(sunAzDeg, sunElDeg)
        val sx = sd3[0]; val sy = sd3[1]; val sz = sd3[2]
        val c0 = 0.72f - cover * 0.30f; val c1 = c0 + 0.20f
        for (y in 0 until h) for (x in 0 until w) {
            val az = ((x + 0.5f) / w - 0.5f) * 3.4907f
            val el = 1.2217f - (y + 0.5f) / h * 1.3265f
            val dx = sin(az) * cos(el); val dy = sin(el); val dz = -cos(az) * cos(el)
            val t = (el / 0.75f).coerceIn(0f, 1f)
            val k1 = sstep(0f, 0.22f, t); val up = sstep(0.12f, 1f, t)
            var r = mixf(mixf(horizon[0], band[0], k1), zenith[0], up)
            var g = mixf(mixf(horizon[1], band[1], k1), zenith[1], up)
            var b = mixf(mixf(horizon[2], band[2], k1), zenith[2], up)
            if (el < 0f) { val k = sstep(0f, -0.1f, el); r = mixf(r, horizon[0] * 0.92f, k); g = mixf(g, horizon[1] * 0.92f, k); b = mixf(b, horizon[2] * 0.92f, k) }
            val sd = max(0f, dx * sx + dy * sy + dz * sz)
            val hl = (sd.pow(10f) * 0.55f + sd.pow(60f) * 0.45f) * haloK
            r += halo[0] * hl; g += halo[1] * hl; b += halo[2] * hl
            if (el > 0.02f) {
                val cu = az * 2.2f; val cv = el * 6.5f / (0.35f + el)
                val dens = SN.fbm(cu * 2f, cv * 3f, 5, seed)
                val cov = sstep(c0, c1, dens) * sstep(0.03f, 0.12f, el) * (1f - sstep(0.55f, 0.95f, el) * 0.7f)
                if (cov > 0f) {
                    val dl = SN.fbm(cu * 2f - sx * 0.08f, cv * 3f + 0.10f, 5, seed)
                    val lit = ((dens - dl) * 6f + 0.5f).coerceIn(0f, 1f)
                    val a = cov * 0.92f
                    r = mixf(r, mixf(cloudShade[0], cloudLit[0], lit), a); g = mixf(g, mixf(cloudShade[1], cloudLit[1], lit), a); b = mixf(b, mixf(cloudShade[2], cloudLit[2], lit), a)
                }
            }
            px[y * w + x] = argb(r, g, b)
        }
        return STex.of(w, h, px, false)
    }
}

/** Briques de décor communes (pelouse en perspective, crêtes lointaines, brins d'herbe, lisière). */
internal object ZenDecor {
    /**
     * Terrain : grille resserrée près de la caméra (z de [zNear] à zNear - [depth]), qui s'élargit au loin.
     * [h](x, z) = hauteur, [color](x, z) règle la couleur courante de [b] (a = occlusion).
     */
    fun terrain(b: MB, cols: Int, rows: Int, zNear: Float, depth: Float, halfW0: Float, halfW1: Float, uvS: Float,
                h: (Float, Float) -> Float, color: (Float, Float) -> Unit) {
        val p = FloatArray(rows * cols * 3); val uv = FloatArray(rows * cols * 2); val ref = FloatArray(rows * cols * 3); val cl = FloatArray(rows * cols * 4)
        for (i in 0 until rows) {
            val t = i / (rows - 1f)
            val z = zNear - depth * t.pow(1.8f)
            for (j in 0 until cols) {
                val s = j / (cols - 1f) * 2f - 1f
                val x = (if (s < 0f) -1f else 1f) * abs(s).pow(1.6f) * (halfW0 + halfW1 * t.pow(1.3f))
                val k = i * cols + j
                p[k * 3] = x; p[k * 3 + 1] = h(x, z); p[k * 3 + 2] = z
                ref[k * 3 + 1] = 1f
                uv[k * 2] = x * uvS; uv[k * 2 + 1] = z * uvS
                color(x, z)
                cl[k * 4] = b.cr; cl[k * 4 + 1] = b.cg; cl[k * 4 + 2] = b.cb; cl[k * 4 + 3] = b.ca
            }
        }
        b.grid(rows, cols, p, uv, ref, cl, false)
    }

    /** Crêtes de montagnes en silhouettes successives (de plus en plus claires vers le fond). */
    fun ridges(b: MB, layers: Int, z0: Float, dz: Float, r: Float, g: Float, bl: Float, seed: Int, height: Float = 1f) {
        for (layer in 0 until layers) {
            val z = z0 - layer * dz
            val n = 140
            val p = FloatArray(2 * (n + 1) * 3); val uv = FloatArray(2 * (n + 1) * 2); val ref = FloatArray(2 * (n + 1) * 3); val cl = FloatArray(2 * (n + 1) * 4)
            for (j in 0..n) {
                val x = -700f + 1400f * j / n
                val ridge = SN.fbm(x * 0.006f + layer * 7f, layer * 3f, 5, seed + layer)
                val hh = (14f + layer * 18f + 60f * (ridge - 0.3f).coerceAtLeast(0f) * (1f + layer * 0.5f)) * height
                for (i in 0..1) {
                    val k = i * (n + 1) + j
                    p[k * 3] = x; p[k * 3 + 1] = if (i == 0) -10f else hh; p[k * 3 + 2] = z
                    ref[k * 3 + 2] = 1f; ref[k * 3 + 1] = 0.4f
                    cl[k * 4] = r + layer * 0.08f; cl[k * 4 + 1] = g + layer * 0.06f; cl[k * 4 + 2] = bl + layer * 0.06f; cl[k * 4 + 3] = 1f
                }
            }
            b.grid(2, n + 1, p, uv, ref, cl, false)
        }
    }

    /** Un brin d'herbe (trois sommets de large à la base, pointe penchée), couleur [k] fois la teinte ([r], [g], [bl]). */
    fun blade(b: MB, x: Float, y: Float, z: Float, h: Float, w: Float, a: Float, lean: Float, r: Float, g: Float, bl: Float, k: Float) {
        val ca = cos(a); val sa = sin(a)
        val nx = -sa; val nz = ca
        b.col(r * 0.55f * k, g * 0.58f * k, bl * 0.5f * k, 0.55f)
        val i0 = b.vtx(x - ca * w, y, z - sa * w, nx, 0.3f, nz, 0.5f, 0.5f)
        val i1 = b.vtx(x + ca * w, y, z + sa * w, nx, 0.3f, nz, 0.5f, 0.5f)
        b.col(r * k, g * k, bl * k, 0.85f)
        val mx = x + nx * lean * h * 0.4f; val mz = z + nz * lean * h * 0.4f
        val i2 = b.vtx(mx + ca * w * 0.7f, y + h * 0.55f, mz + sa * w * 0.7f, nx, 0.5f, nz, 0.5f, 0.5f)
        val i3 = b.vtx(mx - ca * w * 0.7f, y + h * 0.55f, mz - sa * w * 0.7f, nx, 0.5f, nz, 0.5f, 0.5f)
        b.col(r * 1.45f * k, g * 1.30f * k, bl * 1.6f * k, 1f)
        val i4 = b.vtx(x + nx * lean * h, y + h, z + nz * lean * h, nx, 0.7f, nz, 0.5f, 0.5f)
        b.tri(i0, i1, i2); b.tri(i0, i2, i3); b.tri(i3, i2, i4)
    }

    /** Petite fleur des prés à cinq pétales plats, posée en (x, y, z). */
    fun daisy(b: MB, x: Float, y: Float, z: Float, rot: Float, r: Float, g: Float, bl: Float, s: Float = 0.035f) {
        b.push(); b.translate(x, y, z); b.rotate(rot, 0f, 1f, 0f); b.rotate(-18f, 1f, 0f, 0f)
        for (pI in 0 until 5) {
            b.push(); b.rotate(pI * 72f, 0f, 1f, 0f); b.col(r, g, bl, 1f)
            val a0 = b.vtx(0f, 0f, 0f, 0f, 1f, 0f, 0.5f, 0.5f); val a1 = b.vtx(s, s * 0.17f, -s * 0.4f, 0f, 1f, 0f, 0.5f, 0.5f); val a2 = b.vtx(s, s * 0.17f, s * 0.4f, 0f, 1f, 0f, 0.5f, 0.5f)
            b.tri(a0, a1, a2); b.pop()
        }
        b.pop()
    }

    /** Lisière : boules de feuillage dispersées au loin (x dans ±[halfW], z de [z0] à z0 - [depth]) ; [tone] = couleur d'un arbre. */
    fun treeline(b: MB, count: Int, halfW: Float, z0: Float, depth: Float, seed: Int, h: (Float, Float) -> Float, tone: (Random) -> FloatArray) {
        val rnd = Random(seed)
        for (q in 0 until count) {
            val x = (rnd.nextFloat() - 0.5f) * 2f * halfW; val z = z0 - rnd.nextFloat() * depth
            val gh = h(x, z); val s = 2.2f + rnd.nextFloat() * 2.8f
            val sy = s * (1.1f + rnd.nextFloat() * 0.6f)
            val c = tone(rnd)
            b.blob(x, gh + s * 0.9f, z, s, sy, s, seed * 13 + q, 0.16f, 8, 12) { _, ny, _, _ -> b.col(c[0], c[1], c[2], 0.6f + 0.4f * sstep(-0.5f, 0.6f, ny)) }
        }
    }

    @Suppress("unused") private val pi = PI
}
