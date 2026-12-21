package com.goodbrainrot.app.ui.garden

import android.opengl.GLES20
import android.opengl.Matrix
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// ===========================================================================
// Jardinier Zen — RUSH en vraie 3D (même moteur que la Tranche : SliceGl / ZenKit).
// Un jardin d'été en fin d'après-midi : la haie taillée face au joueur (mur
// sculpté éclairé + cartes de feuillage), sa plate-bande fleurie bordée de
// pierres, la pelouse tondue, les arbres et le ciel derrière. Les pousses sont
// de vrais maillages qui sortent de la haie (tige courbe, feuilles qui se
// déplient une à une, fleurs, pousse dorée qui luit, grosse pousse qui se fend
// au premier coup, nid de paille gardé par ses abeilles) ; le morceau coupé
// tombe en tournant (plans de coupe du shader), la souche rentre dans la haie.
// Le jardinier est un personnage en volume posé sur la pelouse, animé sur
// ressorts (RushGardener). Les règles du jeu restent dans GardenWorld.
// Tout tourne sur le thread GL, SANS allocation par image.
// ===========================================================================

/**
 * Le jardinier de l'écran de fin : une courte boucle d'images tirées de la scène 3D (même personnage, même lumière),
 * sur fond transparent. [lift] = hauteur du saut à chaque image (l'ombre rétrécit), [footX]/[footY] = position des
 * pieds dans l'image (0..1), [shadowW] = largeur de l'ombre (part de la largeur), [blend] = fondu entre deux images
 * (boucle lente).
 */
internal class RushPortrait(val frames: Array<android.graphics.Bitmap>, val fps: Float, val lift: FloatArray,
                            val footX: Float, val footY: Float, val shadowW: Float, val blend: Boolean)

internal class RushScene(g: GardenGame) : ZenScene(g, "RushScene") {
    companion object {
        private const val MAXPC = 16          // morceaux coupés qui tombent
        private const val MAXST = 14          // souches qui rentrent dans la haie
        private const val MAXBEE = 10         // abeilles en colère
        private const val MAXREF = 16
        const val S_NORMAL = 0; const val S_FLOWER = 1; const val S_GOLD = 2; const val S_BIG = 3; const val S_NEST = 4
        private const val CAM_D = 7.4f        // distance caméra -> plan de la haie
        /** Évènements envoyés à l'interface (file [GardenGame.rushUi]) : [type, x écran, y écran, valeur]. */
        const val UI_CUT = 0f; const val UI_FAST = 1f; const val UI_GOLD = 2f; const val UI_NEST = 3f; const val UI_MISS = 4f; const val UI_AGAIN = 5f; const val UI_END = 6f; const val UI_TCHAK = 7f; const val UI_NUKE = 8f
        private const val GH = 1.25f          // taille du jardinier (m)
        private const val GZ = 2.0f           // sa distance devant la haie
        private const val HIVE_S = 0.50f
        private val TWIST = floatArrayOf(12f, -30f, 26f, -16f, 32f)
    }

    // ---------------------------------------------------------------- cadrage (dépend du format de l'écran)
    var hVis = 6.95f; private set          // hauteur de monde visible dans le plan de la haie
    var hw = 1.78f; private set            // demi-largeur visible
    var hedgeH = 4.4f; private set
    var spawnX0 = -1.3f; private set; var spawnX1 = 1.3f; private set
    var spawnY0 = 0.8f; private set; var spawnY1 = 3.6f; private set
    private var groundFrac = 0.235f; private var skyFrac = 0.13f
    private var camTy = 1.84f; private var camEy = 2.74f; private var camFov = 50f
    private var lastAspect = -1f
    private var gdX = -0.82f               // position du jardinier (coin bas-gauche)

    /** Calcule le cadrage pour un rapport largeur / hauteur : la zone de jeu remplit l'écran en portrait comme en paysage. */
    fun layout(aspect: Float) {
        if (abs(aspect - lastAspect) < 0.002f) return
        lastAspect = aspect
        if (aspect < 0.62f) { hVis = (3.56f / aspect).coerceIn(6.2f, 8.0f); groundFrac = 0.235f; skyFrac = 0.13f }
        else if (aspect < 1.2f) { hVis = 5.6f; groundFrac = 0.21f; skyFrac = 0.12f }
        else { hVis = 4.8f; groundFrac = 0.20f; skyFrac = 0.11f }
        hw = hVis * aspect / 2f
        hedgeH = (1f - groundFrac - skyFrac) * hVis
        camTy = (0.5f - groundFrac) * hVis
        camEy = camTy + 0.9f * hVis / 6.95f
        val dist = sqrt(CAM_D * CAM_D + (camEy - camTy) * (camEy - camTy))
        camFov = Math.toDegrees(2.0 * atan((hVis / 2f / dist).toDouble())).toFloat()
        spawnY0 = if (aspect < 1.2f) 0.85f else 0.75f
        spawnY1 = hedgeH - 0.85f
        if (aspect < 1.2f) { spawnX1 = min(hw - 0.42f, 3.4f); spawnX0 = -spawnX1 }
        else { spawnX0 = -hw + 2.35f; spawnX1 = min(hw - 0.6f, spawnX0 + 8.5f) }   // paysage : le jardinier occupe le coin bas-gauche
        gdX = (-hw + (if (aspect < 1.2f) 0.68f else 1.10f)) * (CAM_D - GZ) / CAM_D
    }

    // ---------------------------------------------------------------- lumière : été, fin d'après-midi
    override val light = ZLight(
        floatArrayOf(-0.50f, 0.62f, 0.60f), floatArrayOf(1.36f, 1.20f, 0.94f),
        zenDir(RushAssets.SUN_AZ, RushAssets.SUN_EL), floatArrayOf(1.50f, 1.12f, 0.62f),
        floatArrayOf(0.40f, 0.52f, 0.70f), floatArrayOf(0.26f, 0.30f, 0.14f),
        floatArrayOf(0.72f, 0.86f, 0.98f), floatArrayOf(1.0f, 0.93f, 0.74f), 0.006f, 14f, 1f)

    private lateinit var ra: RushAssets
    override fun buildAssets() { ra = RushAssets.obtain(assets) }

    // ---------------------------------------------------------------- instantané d'une pousse (vivante, morceau, souche)
    private class Snap {
        val f = FloatArray(9)                 // repère : X (travers), Y (axe de la pousse), Z (vers la caméra)
        var ox = 0f; var oy = 0f; var oz = 0f
        var finalLen = 1f; var len = 1f; var fk = 1f; var cls = 0; var side = 0; var kind = 0; var seed = 0f; var leafKind = 0; var grow = 1f
        // morceau / souche
        var life = 0f; var age = 0f; var cut = 0f; var wilt = false; var whole = false
        var dx = 0f; var dy = 0f; var dz = 0f; var vx = 0f; var vy = 0f; var vz = 0f
        var spin = 0f; var spinV = 0f; var spin2 = 0f; var spin2V = 0f; var pivX = 0f; var pivY = 0f; var landed = false
        /** Épée de feu : la face de coupe rougeoie encore (1 -> 0). */
        var hot = 0f
    }
    private val cur = Snap()
    private val pieces = Array(MAXPC) { Snap() }; private var pcNext = 0
    private val stumps = Array(MAXST) { Snap() }; private var stNext = 0
    private val cutRef = arrayOfNulls<Branch>(MAXREF); private var refNext = 0

    private fun kindOf(b: Branch) = when { b.nest -> S_NEST; b.gold -> S_GOLD; b.big -> S_BIG; b.flower -> S_FLOWER; else -> S_NORMAL }
    private fun radOf(b: Branch) = if (b.nest) b.r * 0.8f else b.r * 0.58f + 0.012f

    /** Repère d'une pousse de A vers T dans [f] ; renvoie sa longueur. */
    private fun frameOf(ax: Float, ay: Float, az: Float, tx: Float, ty: Float, tz: Float, f: FloatArray): Float {
        var yx = tx - ax; var yy = ty - ay; var yz = tz - az
        val l = sqrt(yx * yx + yy * yy + yz * yz).coerceAtLeast(1e-4f); yx /= l; yy /= l; yz /= l
        var xx = yy; var xy = -yx
        val xl = sqrt(xx * xx + xy * xy)
        if (xl < 1e-3f) { xx = 1f; xy = 0f } else { xx /= xl; xy /= xl }
        f[0] = xx; f[1] = xy; f[2] = 0f; f[3] = yx; f[4] = yy; f[5] = yz
        f[6] = xy * yz; f[7] = -xx * yz; f[8] = xx * yy - xy * yx
        return l
    }
    private fun fill(s: Snap, b: Branch) {
        val tip = b.tip
        val tx = tip?.x ?: b.b.x; val ty = tip?.y ?: b.b.y; val tz = tip?.z ?: b.b.z
        s.finalLen = frameOf(b.a.x, b.a.y, b.a.z, tx, ty, tz, s.f)
        s.ox = b.a.x; s.oy = b.a.y; s.oz = b.a.z
        s.kind = kindOf(b); s.seed = b.seed; s.leafKind = b.leafKind; s.grow = b.grow.coerceIn(0.02f, 1f)
        val ratio = radOf(b) / s.finalLen
        s.cls = if (ratio < 0.048f) 0 else 1
        s.fk = ratio / RushAssets.STEM_RHO[s.cls]
        s.side = if (b.bendSign < 0f) 1 else 0
        s.len = s.finalLen * s.grow
        s.wilt = false; s.whole = false; s.hot = 0f
    }
    private fun frameM(m: FloatArray, f: FloatArray, ox: Float, oy: Float, oz: Float) {
        m[0] = f[0]; m[1] = f[1]; m[2] = f[2]; m[3] = 0f; m[4] = f[3]; m[5] = f[4]; m[6] = f[5]; m[7] = 0f
        m[8] = f[6]; m[9] = f[7]; m[10] = f[8]; m[11] = 0f; m[12] = ox; m[13] = oy; m[14] = oz; m[15] = 1f
    }

    // ---------------------------------------------------------------- abeilles en colère (nid coupé)
    private val bX = FloatArray(MAXBEE); private val bY = FloatArray(MAXBEE); private val bZ = FloatArray(MAXBEE)
    private val bVx = FloatArray(MAXBEE); private val bVy = FloatArray(MAXBEE); private val bVz = FloatArray(MAXBEE)
    private val bT = FloatArray(MAXBEE); private val bLife = FloatArray(MAXBEE); private val bPh = FloatArray(MAXBEE)
    private var beeNext = 0

    // ---------------------------------------------------------------- jardinier
    private val gardener = RushGardener()
    private var lastMult = 1
    private var sweatCd = 0f; private var starCd = 0f; private var goldCd = 0f
    private var dangerMax = 0f; private var dangerSx = 0f; private var dangerSy = 0f

    private var rr: GardenRenderer? = null
    private val scr = FloatArray(2); private val scr2 = FloatArray(2)
    private val mM = FloatArray(16); private val mA = FloatArray(16); private val mB = FloatArray(16); private val mP = FloatArray(16)
    private val mG = FloatArray(16); private val mH = FloatArray(16); private val mS = FloatArray(16); private val mT = FloatArray(16)
    private val pl0 = FloatArray(4); private val pl1 = FloatArray(4)
    private val hs = FloatArray(3)

    // ---------------------------------------------------------------- évènements de jeu
    private fun ui(type: Float, wx: Float, wy: Float, wz: Float, value: Float): Boolean {
        val r = rr
        if (r != null && r.projectF(wx, wy, wz, scr)) { g.rushUi.add(floatArrayOf(type, scr[0], scr[1], value)); return true }
        g.rushUi.add(floatArrayOf(type, -1f, -1f, value)); return false
    }
    private fun rnd() = Random.nextFloat()
    private fun greenLeaf(x: Float, y: Float, z: Float, s: Float, spread: Float) {
        val k = 0.8f + rnd() * 0.4f
        fx.leaf(x, y, z, 0.40f * k, 0.70f * k, 0.22f * k, ZenFx.T_LEAF, s, spread)
    }

    /** Une pousse vient de sortir : froissement de feuilles à sa base. */
    fun onSpawn(b: Branch) {
        if (!ready) return
        for (i in 0 until 4) greenLeaf(b.a.x, b.a.y, 0.16f, 0.085f, 0.45f)
        fx.puff(b.a.x, b.a.y, 0.14f, 0.80f, 0.95f, 0.70f, 0.22f, 0.22f)
    }

    /** Coup qui entame une grosse pousse sans la couper : elle se fend. */
    fun onChew(b: Branch) {
        b.hitT = g.elapsed
        val mx = (b.a.x + b.b.x) / 2f; val my = (b.a.y + b.b.y) / 2f; val mz = (b.a.z + b.b.z) / 2f
        fx.impact(mx, my, mz + 0.1f, 1f, 0.95f, 0.80f, 0.5f)
        for (i in 0 until 6) fx.chip(mx, my, mz + 0.12f, 0.95f, 0.82f, 0.58f, 0.05f)
        for (i in 0 until 5) greenLeaf(mx, my, mz + 0.12f, 0.10f, 0.8f)
        if (ui(UI_AGAIN, b.b.x, b.b.y, b.b.z, 0f)) gardener.snip(scr[0], scr[1])
    }

    private fun launch(s: Snap, wilt: Boolean) {
        val sg = if (s.side == 1) 1f else -1f
        val t0 = if (wilt) 0.5f else ((s.cut / max(0.01f, s.len)) + 1f) / 2f
        s.pivX = sg * RushAssets.stemX(t0) * s.len * s.fk; s.pivY = t0 * s.len
        val side = if (Random.nextBoolean()) 1f else -1f
        s.dx = 0f; s.dy = 0f; s.dz = 0.05f
        s.vx = side * (0.4f + rnd() * 1.1f); s.vy = 2.0f + rnd() * 1.4f; s.vz = 0.5f + rnd() * 0.5f
        s.spin = 0f; s.spinV = -side * (110f + rnd() * 200f); s.spin2 = 0f; s.spin2V = (rnd() - 0.5f) * 170f
        s.life = 2.0f; s.age = 0f; s.landed = false; s.wilt = wilt
        if (wilt) { s.vx *= 0.3f; s.vy = 0.4f; s.vz = 0.25f; s.spinV *= 0.35f; s.spin2V = 30f + rnd() * 40f; s.life = 1.7f }
    }
    private fun retract(b: Branch) {
        val st = stumps[stNext]; stNext = (stNext + 1) % MAXST
        fill(st, b); st.whole = true; st.cut = st.len; st.age = 0f; st.life = 0.42f
    }

    /** La pousse [b] est coupée en [t] (0..1 le long de sa partie sortie) ; [pts] = points marqués (négatif : nid). */
    fun onCut(b: Branch, t: Float, pts: Int, quick: Boolean) {
        val kx = b.a.x + (b.b.x - b.a.x) * t; val ky = b.a.y + (b.b.y - b.a.y) * t; val kz = b.a.z + (b.b.z - b.a.z) * t
        val kind = kindOf(b)
        val gold = kind == S_GOLD; val nest = kind == S_NEST
        val p = pieces[pcNext]; pcNext = (pcNext + 1) % MAXPC
        fill(p, b); p.cut = t * p.len; launch(p, false)
        val st = stumps[stNext]; stNext = (stNext + 1) % MAXST
        fill(st, b); st.cut = t * st.len; st.age = 0f; st.life = 0.36f
        cutRef[refNext] = b; refNext = (refNext + 1) % MAXREF
        // éclat au point de coupe (trait dans le sens de la lame : en travers de la tige), sève, feuilles qui volent
        fx.gdx = p.f[0]; fx.gdy = p.f[1]; fx.gdz = 0f
        fx.impact(kx, ky, kz + 0.1f, 1f, 1f, 0.90f, if (b.big || gold) 0.75f else 0.55f)
        val nLeaf = if (b.big) 15 else if (gold) 12 else 9
        for (i in 0 until nLeaf) {
            val u = rnd()
            val lx = kx + (b.b.x - kx) * u; val ly = ky + (b.b.y - ky) * u; val lz = kz + (b.b.z - kz) * u + 0.08f
            if (gold) fx.leaf(lx, ly, lz, 1.25f, 0.95f, 0.25f, ZenFx.T_LEAF, 0.11f)
            else if (nest) fx.chip(lx, ly - 0.2f, lz, 0.95f, 0.76f, 0.34f, 0.06f)
            else greenLeaf(lx, ly, lz, 0.105f + rnd() * 0.04f, 1f)
        }
        if (!nest) for (i in 0 until 5) fx.drop(kx, ky, kz + 0.1f, (rnd() - 0.5f) * 3f, 1f + rnd() * 2.4f, 0.4f + rnd(), 0.70f, 0.95f, 0.45f, 0.022f + rnd() * 0.014f, 0.9f, false)
        if (b.flower) for (i in 0 until 9) fx.leaf(b.b.x, b.b.y, b.b.z + 0.1f, 1.05f, if (b.leafKind % 2 == 0) 0.70f else 0.92f, if (b.leafKind % 2 == 0) 0.82f else 0.55f, ZenFx.T_PETAL, 0.075f)
        if (gold) {
            fx.sparks(kx, ky, kz + 0.15f, 1f, 0.85f, 0.35f, 14, 0.6f)
            for (i in 0 until 8) fx.twinkle(b.b.x + (rnd() - 0.5f) * 0.8f, b.b.y + (rnd() - 0.5f) * 0.8f, b.b.z + 0.2f, 1f, 0.9f, 0.45f, 0.20f + rnd() * 0.16f, 0.35f + rnd() * 0.4f)
            fx.ring(b.b.x, b.b.y, b.b.z, 1f, 0.85f, 0.35f, 1.3f)
            fx.flashScreen(0.22f, 1f, 0.88f, 0.45f)
        }
        if (nest) {
            for (i in 0 until 6) fx.drop(b.b.x, b.b.y - 0.25f, b.b.z + 0.1f, (rnd() - 0.5f) * 2.4f, 0.6f + rnd() * 2f, 0.3f + rnd() * 0.6f, 1.0f, 0.72f, 0.12f, 0.03f + rnd() * 0.018f, 1.1f, true)
            for (i in 0 until 7) spawnBee(b.b.x, b.b.y - 0.25f, b.b.z + 0.15f)
            flash = 1f
            fx.flashScreen(0.20f, 1f, 0.35f, 0.25f)
            ui(UI_NEST, b.b.x, b.b.y, b.b.z, pts.toFloat())
            gardener.ouch()
        } else {
            if (ui(if (gold) UI_GOLD else if (quick) UI_FAST else UI_CUT, kx, ky, kz, pts.toFloat())) gardener.snip(scr[0], scr[1]) else gardener.snip(-1f, -1f)
            if (gold) gardener.joy()
            toolSparks()
        }
        // Épée de feu : flammèches et braises au point de coupe, les deux faces de coupe rougeoient
        if (heldId == SWORD_ID) { fx.fireCut(kx, ky, kz + 0.1f, if (b.big) 1.3f else 1f); p.hot = 1f; st.hot = 1f }
    }

    /** Épée de feu : première coupe d'un geste — gerbe de flammes et lueur chaude. */
    fun onFlare(w: Vec3) {
        if (!ready) return
        fx.fireBurst(w.x, w.y, w.z + 0.15f, 1f)
        fx.flashScreen(0.14f, 1f, 0.62f, 0.25f)
    }

    /** Pousse trop longue : elle fane et tombe (raté). */
    fun onMiss(b: Branch) {
        val p = pieces[pcNext]; pcNext = (pcNext + 1) % MAXPC
        fill(p, b); p.cut = -1f; launch(p, true)
        cutRef[refNext] = b; refNext = (refNext + 1) % MAXREF
        for (i in 0 until 9) { val u = rnd()
            fx.leaf(b.a.x + (b.b.x - b.a.x) * u, b.a.y + (b.b.y - b.a.y) * u, b.a.z + (b.b.z - b.a.z) * u + 0.1f, 0.62f, 0.40f, 0.18f, ZenFx.T_LEAF, 0.11f, 0.45f) }
        fx.ring(b.b.x, b.b.y, b.b.z, 1f, 0.28f, 0.20f, 0.9f)
        flash = 1f
        ui(UI_MISS, b.b.x, b.b.y, b.b.z, 0f)
        gardener.sad()
    }

    /** Nid ou pousse dorée qui rentre dans la haie sans conséquence. */
    fun onExpire(b: Branch) {
        retract(b)
        fx.puff(b.b.x, b.b.y, b.b.z + 0.1f, 1f, 1f, if (b.gold) 0.6f else 0.9f, 0.3f, 0.2f)
        for (i in 0 until 3) greenLeaf(b.a.x, b.a.y, 0.18f, 0.09f, 0.5f)
    }

    /** Hache du titan : « TCHAK ! » à l'endroit du coup (le mot est dessiné par l'interface du Rush). */
    fun onTchak(w: Vec3) {
        ui(UI_TCHAK, w.x, w.y, w.z, 0f)
        fx.ring(w.x, w.y, w.z, 1f, 0.8f, 0.4f, 3.0f)
        fx.sparks(w.x, w.y, w.z + 0.2f, 1f, 0.8f, 0.4f, 14)
        fx.flashScreen(0.30f, 1f, 0.85f, 0.5f)
    }

    /** Tronçonneuse nucléaire : éclair vert, « NUCLÉAIRE ! » au milieu de la haie. */
    fun onNuke() {
        ui(UI_NUKE, 0f, hedgeH * 0.62f, 0.5f, 0f)
        fx.flashScreen(0.55f, 0.6f, 1f, 0.5f)
    }

    fun onTimeUp() {
        // tout ce qui dépasse encore rentre dans la haie (les pousses coupées à l'instant ont déjà leur souche)
        val bs = g.branches
        for (i in 0 until bs.size) {
            val b = bs[i]
            if (b.alive || b.structural || b.tip == null) continue
            var cutNow = false
            for (k in 0 until MAXREF) if (cutRef[k] === b) { cutNow = true; break }
            if (!cutNow) { retract(b); cutRef[refNext] = b; refNext = (refNext + 1) % MAXREF }
        }
        ui(UI_END, 0f, hedgeH * 0.5f, 0.5f, 0f)
        for (i in 0 until 46) {
            val k = 0.8f + rnd() * 0.4f
            fx.emit(ZenFx.PK_LIT, ZenFx.T_LEAF, (rnd() - 0.5f) * hw * 2.2f, hedgeH + rnd() * 1.6f, 0.4f + rnd() * 1.4f, (rnd() - 0.5f) * 1.2f, -rnd() * 0.8f, 0f,
                3.2f + rnd() * 1.6f, 0.10f + rnd() * 0.05f, 0.11f, 0.42f * k, 0.72f * k, 0.22f * k, 1f, 2.0f, 1.4f, ZenFx.F_FLUTTER or ZenFx.F_GROUND)
        }
        gardener.finish(g.score > 0)
        startPortrait(g.score > 0)
    }

    // ---------------------------------------------------------------- portrait animé pour l'écran de fin
    // À la fin de la partie, le jardinier est rendu à part (même maillage, même lumière), image par image, sur fond
    // transparent et à double taille ; un fil d'arrière-plan réduit chaque image de moitié (contours lissés). L'écran
    // de score rejoue cette boucle à côté du résultat : c'est le même personnage que dans le jeu.
    private var capGd: RushGardener? = null
    private var capN = 0; private var capSub = 1; private var capI = 0; private var capW = 0; private var capH = 0
    private var capFbo = 0; private var capTex = 0; private var capDepth = 0; private var capGen = -1
    private var capFrames = arrayOfNulls<android.graphics.Bitmap>(0); private var capLift = FloatArray(0)
    private var capFootX = 0.5f; private var capFootY = 0.95f; private var capShadowW = 0.4f
    private var capFps = 30f; private var capBlend = false
    private val capPool = java.util.concurrent.ArrayBlockingQueue<java.nio.ByteBuffer>(3)
    private val capLeft = java.util.concurrent.atomic.AtomicInteger(0)
    private var capExec: java.util.concurrent.ThreadPoolExecutor? = null
    private var capIn = ByteArray(0); private var capOut = ByteArray(0)     // (fil d'arrière-plan uniquement)

    /** Un pas (1/60 s) du jardinier du portrait : personne ne joue, il regarde vers l'écran. */
    private fun capStep(gd: RushGardener) = gd.step(1f / 60f, 0f, 0f, 0f, true, 0.10f, -0.05f, 1, 0f, 0f, 1f)

    private fun startPortrait(happy: Boolean) {
        val w = g.portraitW; val h = g.portraitH
        if (w < 16 || h < 16 || capGd != null || g.rushPortrait != null) return
        try {
            val gd = RushGardener()
            // boucle exacte : un saut de fête = 40 pas ; une respiration de bouderie = 145 pas
            gd.loopSteps = if (happy) 40 else 145
            gd.finish(happy)
            for (i in 0 until 360) capStep(gd)                              // (les ressorts ont pris leur régime)
            capN = if (happy) 20 else 29; capSub = if (happy) 2 else 5; capFps = if (happy) 30f else 12f; capBlend = !happy
            capW = w; capH = h; capI = 0; capGen = -1
            capFrames = arrayOfNulls(capN); capLift = FloatArray(capN); capLeft.set(capN)
            capPool.clear()
            for (i in 0 until 3) capPool.add(java.nio.ByteBuffer.allocateDirect(w * 2 * h * 2 * 4).order(java.nio.ByteOrder.nativeOrder()))
            capExec = java.util.concurrent.ThreadPoolExecutor(1, 1, 2L, java.util.concurrent.TimeUnit.SECONDS, java.util.concurrent.LinkedBlockingQueue()) { r ->
                Thread(r, "RushPortrait").apply { isDaemon = true }
            }.also { it.allowCoreThreadTimeOut(true) }
            capGd = gd
        } catch (t: Throwable) { android.util.Log.w("RushScene", "portrait skipped", t); capGd = null }
    }

    /** Rend une ou deux images du portrait dans sa cible hors écran (appelé au début de l'image, avant la caméra du jeu). */
    private fun capturePortrait(r: GardenRenderer, u: ZLit) {
        val gd = capGd ?: return
        val w2 = capW * 2; val h2 = capH * 2
        val ids = IntArray(1)
        if (capGen != gen) {
            // première image (ou contexte GL recréé : l'ancienne cible n'existe plus)
            capGen = gen
            GLES20.glGenTextures(1, ids, 0); capTex = ids[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, capTex)
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w2, h2, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST); GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE); GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glGenRenderbuffers(1, ids, 0); capDepth = ids[0]
            GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, capDepth)
            GLES20.glRenderbufferStorage(GLES20.GL_RENDERBUFFER, GLES20.GL_DEPTH_COMPONENT16, w2, h2)
            GLES20.glGenFramebuffers(1, ids, 0); capFbo = ids[0]
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, capFbo)
            GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, capTex, 0)
            GLES20.glFramebufferRenderbuffer(GLES20.GL_FRAMEBUFFER, GLES20.GL_DEPTH_ATTACHMENT, GLES20.GL_RENDERBUFFER, capDepth)
            if (GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) != GLES20.GL_FRAMEBUFFER_COMPLETE) {
                android.util.Log.w("RushScene", "portrait target refused")
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0); capGd = null; return
            }
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, capFbo)
        GLES20.glViewport(0, 0, w2, h2)
        val vw = viewW; val vh = viewH
        viewW = w2.toFloat(); viewH = h2.toFloat()
        // même angle que dans le jeu (un peu de côté, un peu au-dessus), cadré sur le personnage, saut et bras levés compris
        // (la bouderie, sans saut ni bras levés, est cadrée plus serré)
        val az = 0.21f; val el = 0.31f; val dist = 6f
        val cy = (if (capBlend) 0.53f else 0.655f) * GH
        camera(r, gdX + dist * sin(az) * cos(el), cy + dist * sin(el), GZ + dist * cos(az) * cos(el), gdX, cy, GZ, if (capBlend) 13.6f else 16.6f)
        val fw = vp[3] * gdX + vp[11] * GZ + vp[15]
        if (fw > 1e-4f) {
            capFootX = ((vp[0] * gdX + vp[8] * GZ + vp[12]) / fw + 1f) / 2f
            capFootY = (1f - (vp[1] * gdX + vp[9] * GZ + vp[13]) / fw) / 2f
            capShadowW = abs((vp[0] * (gdX + 0.44f * GH) + vp[8] * GZ + vp[12]) / fw - (vp[0] * gdX + vp[8] * GZ + vp[12]) / fw) / 2f
        }
        var shots = 0
        while (capI < capN && shots < 2) {
            val buf = capPool.poll() ?: break
            for (k in 0 until capSub) capStep(gd)
            GLES20.glClearColor(0f, 0f, 0f, 0f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
            useLit(u)
            drawGardener(u, gd)
            buf.clear()
            GLES20.glReadPixels(0, 0, w2, h2, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
            val idx = capI++
            capLift[idx] = gd.jumpY
            shrinkPortrait(buf, idx)
            shots++
        }
        viewW = vw; viewH = vh
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glViewport(0, 0, r.viewW, r.viewH)
        if (capI >= capN) {
            ids[0] = capFbo; GLES20.glDeleteFramebuffers(1, ids, 0)
            ids[0] = capDepth; GLES20.glDeleteRenderbuffers(1, ids, 0)
            ids[0] = capTex; GLES20.glDeleteTextures(1, ids, 0)
            capGd = null
        }
    }

    /** Fil d'arrière-plan : moyenne 2 × 2 (contours lissés, couleurs déjà pré-multipliées), image remise à l'endroit. */
    private fun shrinkPortrait(buf: java.nio.ByteBuffer, idx: Int) {
        val w = capW; val h = capH; val n = capN; val frames = capFrames
        val exec = capExec ?: return
        exec.execute {
            try {
                val w2 = w * 2
                if (capIn.size != w2 * h * 2 * 4) { capIn = ByteArray(w2 * h * 2 * 4); capOut = ByteArray(w * h * 4) }
                val src = capIn; val out = capOut
                buf.position(0); buf.get(src)
                var o = 0
                for (y in 0 until h) {
                    val r0 = (h * 2 - 1 - y * 2) * w2 * 4; val r1 = r0 - w2 * 4      // (l'image GL commence par le bas)
                    for (x in 0 until w) {
                        val a = r0 + x * 8; val b = r1 + x * 8
                        for (c in 0..3) {
                            out[o++] = (((src[a + c].toInt() and 255) + (src[a + 4 + c].toInt() and 255) + (src[b + c].toInt() and 255) + (src[b + 4 + c].toInt() and 255) + 2) shr 2).toByte()
                        }
                    }
                }
                val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
                bmp.copyPixelsFromBuffer(java.nio.ByteBuffer.wrap(out))
                frames[idx] = bmp
            } catch (t: Throwable) { android.util.Log.w("RushScene", "portrait frame lost", t) }
            finally { capPool.offer(buf) }
            if (capLeft.decrementAndGet() == 0) {
                val all = frames.filterNotNull()
                if (all.size == n) g.rushPortrait = RushPortrait(all.toTypedArray(), capFps, capLift, capFootX, capFootY, capShadowW, capBlend)
            }
        }
    }

    private fun spawnBee(x: Float, y: Float, z: Float) {
        val i = beeNext; beeNext = (beeNext + 1) % MAXBEE
        bX[i] = x; bY[i] = y; bZ[i] = z
        val a = rnd() * 6.283f
        bVx[i] = cos(a) * (1.2f + rnd() * 1.4f); bVy[i] = 0.6f + rnd() * 1.6f; bVz[i] = 0.4f + rnd() * 0.8f
        bT[i] = 0f; bLife[i] = 2.6f + rnd() * 0.9f; bPh[i] = rnd() * 6.283f
    }

    // ---------------------------------------------------------------- mise à jour
    /** Voile rouge (bords de l'écran) après une erreur — lu par l'interface. */
    @Volatile var flash = 0f
    private var ambientCd = 1f

    /** Urgence d'une pousse : 0 tant qu'elle pousse, puis 0 → 1 pendant le délai avant le raté. */
    fun dangerOf(b: Branch): Float {
        if (!b.alive || b.nest || b.gold) return 0f
        if (b.grow < 1f) return ((b.grow - 0.82f) / 0.18f).coerceIn(0f, 1f) * 0.12f
        return (0.12f + 0.88f * b.full / (if (b.big) 1.6f else 1.0f)).coerceIn(0f, 1f)
    }

    fun update(dt: Float, r: GardenRenderer) {
        rr = r
        clock += dt
        if (flash > 0f) flash = max(0f, flash - dt * 2.2f)
        fx.groundY = 0.035f
        fx.update(dt, dt)
        // feuilles qui tombent de temps en temps du haut de la haie : le décor vit même sans rien couper
        ambientCd -= dt
        if (ambientCd <= 0f) {
            ambientCd = 0.7f + rnd() * 1.2f
            val k = 0.8f + rnd() * 0.4f
            fx.emit(ZenFx.PK_LIT, ZenFx.T_LEAF, (rnd() - 0.5f) * hw * 2.2f, hedgeH + 0.15f, 0.3f + rnd() * 0.9f, (rnd() - 0.5f) * 0.6f, -0.2f, 0.1f,
                4.6f, 0.09f + rnd() * 0.04f, 0.10f, 0.42f * k, 0.72f * k, 0.22f * k, 1f, 1.6f, 1.4f, ZenFx.F_FLUTTER or ZenFx.F_GROUND)
        }
        // morceaux
        for (i in 0 until MAXPC) {
            val p = pieces[i]
            if (p.life <= 0f) continue
            p.life -= dt; p.age += dt
            if (p.hot > 0f) {
                p.hot = max(0f, p.hot - dt * 0.8f)
                if (rnd() < p.hot * dt * 22f) { hotPoint(p); fx.ember(tv1[0], tv1[1], tv1[2], 0.04f, 0.5f, 0.8f) }
            }
            if (!p.landed) {
                p.vy -= 9.5f * dt; p.dx += p.vx * dt; p.dy += p.vy * dt; p.dz += p.vz * dt
                p.spin += p.spinV * dt; p.spin2 += p.spin2V * dt
                val py = p.oy + p.f[1] * p.pivX + p.f[4] * p.pivY + p.dy
                if (py <= 0.16f && p.vy < 0f) {
                    p.landed = true; if (p.life > 0.55f) p.life = 0.55f
                    val px = p.ox + p.f[0] * p.pivX + p.f[3] * p.pivY + p.dx; val pz = p.oz + p.f[5] * p.pivY + p.dz
                    for (k in 0 until 3) if (p.wilt) fx.leaf(px, 0.2f, pz, 0.62f, 0.40f, 0.18f, ZenFx.T_LEAF, 0.10f, 0.4f) else greenLeaf(px, 0.2f, pz, 0.10f, 0.45f)
                    fx.puff(px, 0.1f, pz, 0.85f, 0.82f, 0.70f, 0.25f, 0.18f)
                }
            }
        }
        for (i in 0 until MAXST) { val s = stumps[i]; if (s.life > 0f) { s.life -= dt; s.age += dt; if (s.hot > 0f) s.hot = max(0f, s.hot - dt * 1.5f) } }
        swordEmbers(dt)
        // abeilles : elles jaillissent du nid puis foncent tourner autour du chapeau du jardinier
        val hx = gdX; val hy = GH * 0.80f + gardener.jumpY * GH; val hz = GZ
        for (i in 0 until MAXBEE) {
            if (bLife[i] <= 0f) continue
            bLife[i] -= dt; bT[i] += dt
            val t = bT[i]
            if (bLife[i] < 0.6f) { bVy[i] += 7f * dt; bVx[i] += (if (i % 2 == 0) 5f else -5f) * dt }
            else if (t > 0.35f) {
                val a = bPh[i] + t * 6.5f
                val tx = hx + cos(a) * 0.46f; val ty = hy + 0.10f + sin(a * 1.3f) * 0.16f; val tz = hz + sin(a) * 0.46f
                val k = 16f
                bVx[i] += ((tx - bX[i]) * k - bVx[i] * 5f) * dt; bVy[i] += ((ty - bY[i]) * k - bVy[i] * 5f) * dt; bVz[i] += ((tz - bZ[i]) * k - bVz[i] * 5f) * dt
            } else { bVx[i] *= 1f - min(1f, 1.5f * dt); bVy[i] -= 2f * dt }
            bX[i] += bVx[i] * dt; bY[i] += bVy[i] * dt; bZ[i] += bVz[i] * dt
        }
        // urgence la plus forte (le jardinier la regarde), scintillement des pousses dorées
        goldCd -= dt
        val twinkle = goldCd <= 0f
        if (twinkle) goldCd = 0.07f
        var dMax = 0f; var dX = 0f; var dY = 0f; var dZ = 0f
        val bs = g.branches
        for (i in 0 until bs.size) {
            val b = bs[i]
            if (!b.alive) continue
            val d = dangerOf(b)
            if (d > dMax) { dMax = d; dX = b.b.x; dY = b.b.y; dZ = b.b.z }
            if (b.gold && twinkle && b.grow > 0.3f) {
                val a = rnd() * 6.283f; val rd = 0.12f + rnd() * 0.26f
                fx.twinkle(b.b.x + cos(a) * rd, b.b.y + sin(a) * rd, b.b.z + 0.12f, 1f, 0.90f, 0.50f, 0.10f + rnd() * 0.12f, 0.35f + rnd() * 0.25f)
            }
        }
        dangerMax = if (g.over) 0f else dMax
        if (dMax > 0f && r.projectF(dX, dY, dZ, scr)) { dangerSx = scr[0]; dangerSy = scr[1] }
        g.rushDanger = dangerMax; g.rushDangerSx = dangerSx; g.rushDangerSy = dangerSy
        // jardinier
        val m = g.mult
        if (m > lastMult) gardener.joy()
        lastMult = m
        var headSx = 0f; var headSy = 0f; var unit = 300f
        if (r.projectF(gdX, GH * 0.685f, GZ, scr)) { headSx = scr[0]; headSy = scr[1] }
        if (r.projectF(gdX, 0f, GZ, scr2)) unit = abs(scr2[1] - scr[1]) / 0.685f
        gardener.step(dt, dangerMax, dangerSx, dangerSy, fx.fingerDown, fx.fingerX, fx.fingerY, m, headSx, headSy, unit)
        // gouttes de sueur (panique), étincelles de joie
        if (gardener.sweat.x > 0.3f) {
            sweatCd -= dt
            if (sweatCd <= 0f) { sweatCd = 0.13f
                val sg = if (Random.nextBoolean()) 1f else -1f
                fx.drop(hx + sg * 0.30f, hy + 0.12f, hz + 0.1f, sg * (0.7f + rnd() * 0.6f), 1.3f + rnd() * 0.8f, 0.2f, 0.55f, 0.84f, 1.0f, 0.026f, 0.55f, false) }
        }
        if (gardener.celebrate || gardener.tJoy > 0.25f) {
            starCd -= dt
            if (starCd <= 0f) { starCd = 0.08f
                val a = rnd() * 6.283f; val rd = 0.45f + rnd() * 0.25f
                fx.twinkle(hx + cos(a) * rd, hy - 0.1f + sin(a) * rd * 0.8f, hz + 0.25f, 1f, 0.86f, 0.36f, 0.13f + rnd() * 0.10f, 0.4f) }
        }
    }

    // ---------------------------------------------------------------- rendu
    private fun elastic(t: Float): Float {
        if (t <= 0f) return 0f
        if (t >= 1f) return 1f
        return 1f - exp(-6f * t) * cos(t * 11f)
    }
    private fun ease(t: Float): Float { val k = t.coerceIn(0f, 1f); return k * k * (3f - 2f * k) }
    private fun atanDeg(x: Float) = Math.toDegrees(atan(x.toDouble())).toFloat()

    // couleurs de la pousse en cours de tracé (tige ; feuilles = facteur sur la texture de feuille, déjà verte)
    private var sR = 0f; private var sG = 0f; private var sB = 0f; private var lR = 1f; private var lG = 1f; private var lB = 1f; private var cEmis = 0f
    private fun shootColors(kind: Int, leafKind: Int, danger: Float, wilt: Float) {
        sR = 0.56f; sG = 0.82f; sB = 0.30f; lR = 1.30f; lG = 1.16f; lB = 0.92f; cEmis = 0.04f
        when (kind) {
            S_GOLD -> { sR = 1.25f; sG = 0.92f; sB = 0.22f; lR = 4.0f; lG = 1.32f; lB = 1.2f; cEmis = 0.30f + 0.12f * sin(clock * 9f) }
            S_BIG -> { sR = 0.92f; sG = 1.05f; sB = 0.66f; lR = 0.85f; lG = 0.92f; lB = 0.92f }
            S_NEST -> { sR = 1.10f; sG = 0.94f; sB = 0.78f; lR = 0.92f; lG = 0.95f; lB = 0.85f }
            else -> if (leafKind % 2 == 1) { lR = 1.55f; lG = 1.14f; lB = 0.80f }
        }
        if (kind == S_GOLD || kind == S_NEST) return
        val d = max(danger, wilt)
        if (d > 0f) {
            // vert tendre -> jaune -> orange-rouge (en deux temps : pas de passage par un brun terne)
            if (d < 0.5f) { val k = d * 2f; lR += (2.7f - lR) * k; lG += (1.02f - lG) * k; lB += (0.85f - lB) * k }
            else { val k = (d - 0.5f) * 2f; lR = 2.7f + (1.0f + 0.5f * sin(clock * 18f)) * k; lG = 1.02f - 0.50f * k; lB = 0.85f - 0.10f * k }
            sR += (0.82f - sR) * d; sG += (0.42f - sG) * d; sB += (0.16f - sB) * d
        }
        if (wilt > 0f) { lR = mixf(lR, 1.45f, wilt); lG = mixf(lG, 0.52f, wilt); lB = mixf(lB, 0.80f, wilt); sR = mixf(sR, 0.55f, wilt); sG = mixf(sG, 0.40f, wilt); sB = mixf(sB, 0.20f, wilt) }
    }

    /** Réglages d'un élément attaché ([mA]) à la pousse, avec la fente éventuelle ([pre]). */
    private fun att(u: ZLit, model: FloatArray, pre: FloatArray?, s: Float, uvx: Float, uvy: Float, tr: Float, tg: Float, tb: Float,
                    gloss: Float, spec: Float, wrap: Float, rim: Float, transl: Float, emis: Float, back: Float) {
        if (pre != null) { Matrix.multiplyMM(mB, 0, pre, 0, mA, 0); litSet(u, model, mB, s, s, s, uvx, uvy, tr, tg, tb, 1f, gloss, spec, wrap, rim, transl, emis, back) }
        else litSet(u, model, mA, s, s, s, uvx, uvy, tr, tg, tb, 1f, gloss, spec, wrap, rim, transl, emis, back)
    }

    /**
     * Dessine une pousse dans le repère [model] : tige courbe, rosette à la base, paires de feuilles qui apparaissent une à
     * une, bouquet terminal, fleurs, fleur dorée ou nid. [c0] / [c1] = plans de coupe (repère de la pousse), [pre] =
     * articulation de la fente (grosse pousse entamée), [boost] = épaisseur relative (jeune pousse), [base] = rosette.
     */
    private fun drawShoot(u: ZLit, model: FloatArray, s: Snap, pre: FloatArray?, c0: FloatArray?, c1: FloatArray?, danger: Float, wilt: Float, boost: Float, base: Boolean) {
        val a = assets
        clipPlanes(u, c0, c1)
        shootColors(s.kind, s.leafKind, danger, wilt)
        val len = s.len; val fk = s.fk * boost
        val sg = if (s.side == 1) 1f else -1f
        val big = s.kind == S_BIG; val nest = s.kind == S_NEST
        val woody = big || nest
        // ---- tige
        litTex(u, if (woody) a.tBark else a.tWhite)
        litSet(u, model, pre ?: ident, len * fk, len, len * fk, 1f, if (woody) max(1f, len * 2.4f) else 1f, sR, sG, sB, 1f, 26f, 0.20f, 0.40f, 0.55f, 0.20f, cEmis, 0.5f)
        val sm = ra.stems[s.cls * 2 + s.side]!!
        sm.bind(gen); sm.draw()
        // ---- feuilles
        litTex(u, a.tLeaf)
        val tremble = 4f + 15f * danger
        val nSlots = if (big) 5 else if (nest) 2 else 4
        val slotStep = if (big) 0.15f else if (nest) 0.30f else 0.19f
        val leafLen = if (big) 0.50f else 0.36f + s.seed * 0.07f
        if (base) {
            val bp = elastic(s.grow * 5f) * (if (big) 0.85f else 0.62f)
            Matrix.setIdentityM(mA, 0); Matrix.translateM(mA, 0, 0f, 0.01f, 0.02f); Matrix.rotateM(mA, 0, s.seed * 300f, 0f, 1f, 0f)
            att(u, model, pre, bp, 1f, 1f, 0.82f, 0.90f, 0.86f, 30f, 0.25f, 0.45f, 0.6f, 0.5f, 0f, 0.85f)
            a.leafCluster.bind(gen); a.leafCluster.draw()
        }
        for (j in 0 until nSlots) {
            val ts = 0.22f + j * slotStep
            if (s.grow <= ts) break
            val t = (ts / s.grow).coerceAtMost(0.96f)
            val pop = elastic((s.grow - ts) * 6.5f)
            val sc = leafLen * (1f - 0.10f * j) * pop / 0.26f * (1f - 0.12f * wilt)
            Matrix.setIdentityM(mA, 0)
            Matrix.translateM(mA, 0, sg * RushAssets.stemX(t) * len * fk, t * len, RushAssets.stemZ(t) * len * fk + 0.005f)
            Matrix.rotateM(mA, 0, -atanDeg(sg * RushAssets.stemSlope(t) * fk) + sin(clock * (6f + s.seed * 4f) + j * 1.7f) * tremble, 0f, 0f, 1f)
            Matrix.rotateM(mA, 0, TWIST[j] + s.seed * 16f + sin(clock * 3.1f + j) * 6f, 0f, 1f, 0f)
            if (wilt > 0f) Matrix.rotateM(mA, 0, wilt * 135f, 1f, 0f, 0f)
            val v = 0.94f + 0.14f * SN.hash(j, (s.seed * 97f).toInt(), 3)
            att(u, model, pre, sc, 1f, 1f, lR * v, lG * v, lB * v, 30f, 0.30f, 0.45f, 0.7f, 0.55f, cEmis, 0.85f)
            a.leafPair.bind(gen); a.leafPair.draw()
        }
        // ---- pointe : bouquet de jeunes feuilles, fleurs, fleur dorée ou nid
        val tpop = elastic(s.grow * 4f)
        val tipRot = -atanDeg(sg * RushAssets.stemSlope(1f) * fk)
        if (!nest) {
            Matrix.setIdentityM(mA, 0); Matrix.translateM(mA, 0, 0f, len - 0.01f, 0f)
            Matrix.rotateM(mA, 0, tipRot + sin(clock * (7f + s.seed * 3f)) * tremble * 0.6f, 0f, 0f, 1f); Matrix.rotateM(mA, 0, s.seed * 360f, 0f, 1f, 0f)
            if (wilt > 0f) Matrix.rotateM(mA, 0, wilt * 100f, 1f, 0f, 0f)
            val tl = leafLen * 0.78f / 0.32f * tpop * (if (s.kind == S_FLOWER) 0.78f else 1f)
            att(u, model, pre, tl, 1f, 1f, lR * 1.06f, lG * 1.06f, lB, 30f, 0.30f, 0.45f, 0.7f, 0.55f, cEmis, 0.85f)
            a.leafCluster.bind(gen); a.leafCluster.draw()
        }
        if (s.kind == S_FLOWER) {
            val fs = 1.55f * elastic((s.grow - 0.25f) * 3f) * (1f + 0.04f * sin(clock * 5f + s.seed * 6f)) * (1f - 0.3f * wilt)
            if (fs > 0.02f) {
                Matrix.setIdentityM(mA, 0); Matrix.translateM(mA, 0, 0f, len, 0.03f)
                Matrix.rotateM(mA, 0, tipRot, 0f, 0f, 1f); Matrix.rotateM(mA, 0, 30f + wilt * 70f, 1f, 0f, 0f); Matrix.rotateM(mA, 0, s.seed * 360f + sin(clock * 2.3f + s.seed * 6f) * 10f, 0f, 1f, 0f)
                val w = 1f - 0.45f * max(wilt, danger * 0.5f)
                if (s.leafKind % 2 == 0) att(u, model, pre, fs, 1f, 1f, w, w, w, 30f, 0.30f, 0.5f, 0.7f, 0.6f, 0f, 0.85f)
                else att(u, model, pre, fs, 1f, 1f, 1.08f * w, 1.05f * w, 0.55f * w, 30f, 0.30f, 0.5f, 0.7f, 0.6f, 0f, 0.85f)
                a.blossom.bind(gen); a.blossom.draw()
            }
        } else if (s.kind == S_GOLD) {
            val fs = elastic((s.grow - 0.2f) * 3f) * (1f + 0.06f * sin(clock * 7f + s.seed * 6f))
            if (fs > 0.02f) {
                litTex(u, a.tWhite)
                Matrix.setIdentityM(mA, 0); Matrix.translateM(mA, 0, 0f, len + 0.04f, 0.06f); Matrix.rotateM(mA, 0, clock * 70f, 0f, 0f, 1f)
                att(u, model, pre, fs, 1f, 1f, 1f, 1f, 1f, 60f, 0.6f, 0.5f, 0.9f, 0.5f, 0.45f + 0.2f * sin(clock * 9f), 0.9f)
                ra.goldBloom.bind(gen); ra.goldBloom.draw()
            }
        } else if (nest) {
            val hp = elastic(s.grow * 2.2f)
            if (hp > 0.02f) {
                // le nid pend à la verticale du monde, quelle que soit l'inclinaison de la branche ; il se balance
                val ux = s.f[1]; val uy = s.f[4]; val uz = s.f[7]
                var xx = uy; var xy = -ux
                val xl = sqrt(xx * xx + xy * xy)
                if (xl < 1e-3f) { xx = 1f; xy = 0f } else { xx /= xl; xy /= xl }
                mA[0] = xx; mA[1] = xy; mA[2] = 0f; mA[3] = 0f; mA[4] = ux; mA[5] = uy; mA[6] = uz; mA[7] = 0f
                mA[8] = xy * uz; mA[9] = -xx * uz; mA[10] = xx * uy - xy * ux; mA[11] = 0f; mA[12] = 0f; mA[13] = len; mA[14] = 0f; mA[15] = 1f
                Matrix.rotateM(mA, 0, sin(clock * 2.4f + s.seed * 6f) * 7f, 0f, 0f, 1f); Matrix.rotateM(mA, 0, s.seed * 360f, 0f, 1f, 0f)
                litTex(u, a.tStraw)
                val hsz = HIVE_S * hp
                if (pre != null) { Matrix.multiplyMM(mB, 0, pre, 0, mA, 0); litSet(u, model, mB, hsz, hsz, hsz, 3f, 2f, 1f, 1f, 1f, 1f, 14f, 0.08f, 0.35f, 0.5f, 0.1f, 0f, 0.3f) }
                else litSet(u, model, mA, hsz, hsz, hsz, 3f, 2f, 1f, 1f, 1f, 1f, 14f, 0.08f, 0.35f, 0.5f, 0.1f, 0f, 0.3f)
                a.hive.bind(gen); a.hive.draw()
            }
        }
    }

    /** Face de coupe (disque clair) à l'ordonnée [y] de la pousse, dans le repère [model]. */
    private fun drawCap(u: ZLit, model: FloatArray, s: Snap, y: Float) {
        val t = (y / max(0.01f, s.len)).coerceIn(0f, 1f)
        val sg = if (s.side == 1) 1f else -1f
        val rad = RushAssets.stemR(s.cls, t) * s.len * s.fk * 1.02f
        clipPlanes(u, null, null)
        litTex(u, assets.tWhite)
        Matrix.setIdentityM(mA, 0); Matrix.translateM(mA, 0, sg * RushAssets.stemX(t) * s.len * s.fk, y, RushAssets.stemZ(t) * s.len * s.fk)
        Matrix.rotateM(mA, 0, -atanDeg(sg * RushAssets.stemSlope(t) * s.fk), 0f, 0f, 1f)
        val woody = s.kind == S_BIG || s.kind == S_NEST
        val h = s.hot * s.hot   // Épée de feu : la coupe rougeoie comme une braise, puis refroidit
        if (woody) litSet(u, model, mA, rad, 1f, rad, 1f, 1f, mixf(1.05f, 1.9f, h), mixf(0.90f, 0.62f, h), mixf(0.62f, 0.16f, h), 1f, 20f, 0.1f, 0.5f, 0.2f, 0f, 0.15f + 0.85f * h, 1f)
        else litSet(u, model, mA, rad, 1f, rad, 1f, 1f, mixf(0.92f, 1.9f, h), mixf(1.05f, 0.66f, h), mixf(0.62f, 0.16f, h), 1f, 20f, 0.1f, 0.5f, 0.2f, 0f, 0.15f + 0.85f * h, 1f)
        ra.capDisc.bind(gen); ra.capDisc.draw()
    }

    private fun drawLive(u: ZLit, b: Branch, time: Float) {
        fill(cur, b)
        val age = time - b.spawnT; val hitAge = time - b.hitT
        val d = dangerOf(b)
        // ressort à la sortie + brise + tremblement d'alerte + secousse quand un coup l'entame
        val wob = sin(age * 15f) * exp(-age * 3.0f) * 11f + sin(time * 2.1f + b.seed * 6.28f) * 1.6f +
            sin(time * 47f + b.seed * 9f) * 2.0f * d * d + sin(hitAge * 34f) * exp(-hitAge * 5f) * 9f
        cur.len *= 1f + sin(age * 12f) * exp(-age * 4.2f) * 0.16f
        frameM(mM, cur.f, cur.ox, cur.oy, cur.oz); Matrix.rotateM(mM, 0, wob, 0f, 0f, 1f)
        val boost = 1f + 0.6f * (1f - b.grow) * (1f - b.grow)
        if (b.big && b.hp < 1.5f) {
            // grosse pousse entamée : elle se fend à mi-hauteur et pend, encore un coup
            val tc = 0.42f; val yc = tc * cur.len
            val sg = if (cur.side == 1) 1f else -1f
            val px = sg * RushAssets.stemX(tc) * cur.len * cur.fk * boost; val pz = RushAssets.stemZ(tc) * cur.len * cur.fk * boost
            pl0[0] = 0f; pl0[1] = 1f; pl0[2] = 0f; pl0[3] = -yc
            drawShoot(u, mM, cur, null, pl0, null, d, 0f, boost, true)
            val dir = if (cur.f[1] > 0.05f) 1f else if (cur.f[1] < -0.05f) -1f else sg
            val ang = dir * 26f * (1f - exp(-hitAge * 8f) * cos(hitAge * 20f))
            Matrix.setIdentityM(mP, 0); Matrix.translateM(mP, 0, px, yc, pz); Matrix.rotateM(mP, 0, ang, 0f, 0f, 1f); Matrix.translateM(mP, 0, -px, -yc, -pz)
            val ar = ang * PI.toFloat() / 180f
            // plan « sous la fente » tourné avec la partie haute : n = Rz(ang) · (0, -1, 0)
            pl1[0] = sin(ar); pl1[1] = -cos(ar); pl1[2] = 0f; pl1[3] = -(pl1[0] * px + pl1[1] * yc)
            drawShoot(u, mM, cur, mP, pl1, null, d, 0f, boost, false)
            drawCap(u, mM, cur, yc + 0.004f)
        } else drawShoot(u, mM, cur, null, null, null, d, 0f, boost, true)
    }

    private fun pieceModel(p: Snap, out: FloatArray) {
        frameM(out, p.f, p.ox + p.dx, p.oy + p.dy, p.oz + p.dz)
        Matrix.translateM(out, 0, p.pivX, p.pivY, 0f)
        Matrix.rotateM(out, 0, p.spin, 0f, 0f, 1f); Matrix.rotateM(out, 0, p.spin2, 1f, 0f, 0f)
        val sc = ease(p.life / 0.35f)
        if (sc < 0.999f) Matrix.scaleM(out, 0, sc, sc, sc)
        Matrix.translateM(out, 0, -p.pivX, -p.pivY, 0f)
    }

    private fun beeModel(x: Float, y: Float, z: Float, vx: Float, vy: Float, t: Float, out: FloatArray) {
        Matrix.setIdentityM(out, 0); Matrix.translateM(out, 0, x, y, z)
        Matrix.rotateM(out, 0, (if (vx >= 0f) 1f else -1f) * 58f, 0f, 1f, 0f)
        Matrix.rotateM(out, 0, (-vy * 3f).coerceIn(-25f, 25f), 1f, 0f, 0f)
        Matrix.rotateM(out, 0, sin(t * 3f) * 8f, 0f, 0f, 1f)
    }
    private fun beeBody(u: ZLit, s: Float) {
        litSet(u, mT, ident, s, s, s, 1f, 1f, 1f, 1f, 1f, 1f, 60f, 0.5f, 0.3f, 0.7f, 0.2f, 0f, 0.4f)
        assets.beeBody.bind(gen); assets.beeBody.draw()
    }
    private fun beeWings(u: ZLit, s: Float, t: Float) {
        val flap = 22f + 48f * sin(t * 62f)
        for (side in 0..1) {
            val sg = if (side == 0) -1f else 1f
            Matrix.setIdentityM(mA, 0); Matrix.translateM(mA, 0, sg * 0.05f * s, 0.12f * s, 0.06f * s)
            Matrix.rotateM(mA, 0, sg * flap, 0f, 0f, 1f); Matrix.rotateM(mA, 0, -12f, 1f, 0f, 0f)
            litSet(u, mT, mA, s, s, s, 1f, 1f, 0.92f, 0.96f, 1f, 0.42f, 120f, 1.4f, 0.4f, 1.2f, 0.9f, 0.15f, 1f)
            val m = if (side == 0) assets.wingL else assets.wingR
            m.bind(gen); m.draw()
        }
    }
    /** Les abeilles : [wings] faux = corps (opaques), vrai = ailes (translucides, sans écrire la profondeur). */
    private fun drawBees(u: ZLit, wings: Boolean, time: Float) {
        clipPlanes(u, null, null)
        litTex(u, assets.tWhite)
        val bs = g.branches
        // deux gardiennes tournent autour de chaque nid
        for (i in 0 until bs.size) {
            val b = bs[i]
            if (!b.alive || !b.nest || b.grow < 0.5f) continue
            for (k in 0 until 2) {
                val a = time * (4.2f + k) + b.seed * 6f + k * 3.1f
                val bx = b.b.x + cos(a) * 0.40f; val by = b.b.y - 0.26f + sin(a * 1.3f) * 0.18f; val bz = b.b.z + 0.10f + sin(a) * 0.22f
                beeModel(bx, by, bz, -sin(a), cos(a * 1.3f) * 0.5f, time + k, mT)
                if (wings) beeWings(u, 0.24f, time + k * 0.37f) else beeBody(u, 0.24f)
            }
        }
        for (i in 0 until MAXBEE) {
            if (bLife[i] <= 0f) continue
            val s = 0.24f * ease(bLife[i] / 0.3f)
            if (s < 0.01f) continue
            beeModel(bX[i], bY[i], bZ[i], bVx[i], bVy[i], bT[i] + bPh[i], mT)
            if (wings) beeWings(u, s, bT[i] + bPh[i]) else beeBody(u, s)
        }
    }

    fun render(r: GardenRenderer) {
        rr = r
        if (!begin(r)) return
        val L = litU ?: return; val C = cutU ?: return
        layout(viewW / max(1f, viewH))
        if (capGd != null) capturePortrait(r, C)
        val hz = light.haze
        r.clearColor[0] = hz[0]; r.clearColor[1] = hz[1]; r.clearColor[2] = hz[2]
        val time = g.elapsed
        var cx = 0f; var cy = camEy
        val sh = g.shake * 0.004f
        if (sh > 0f) { cx += (rnd() - 0.5f) * sh; cy += (rnd() - 0.5f) * sh }
        camera(r, cx, cy, CAM_D, 0f, camTy, 0f, camFov)
        val a = assets; val bs = g.branches

        // ---------------------------------------------------------------- 1) pousses, morceaux, souches, abeilles, pastilles
        useLit(C)
        for (i in 0 until bs.size) {
            val b = bs[i]
            if (!b.alive || b.structural || b.tip == null || b.grow < 0.03f) continue
            drawLive(C, b, time)
        }
        for (i in 0 until MAXST) {
            val s = stumps[i]
            if (s.life <= 0f) continue
            val slide = (s.cut + 0.40f) * ease(s.age / (if (s.whole) 0.40f else 0.32f))
            frameM(mM, s.f, s.ox - s.f[3] * slide, s.oy - s.f[4] * slide, s.oz - s.f[5] * slide)
            if (s.whole) drawShoot(C, mM, s, null, null, null, 0f, 0f, 1f, true)
            else {
                pl0[0] = 0f; pl0[1] = 1f; pl0[2] = 0f; pl0[3] = -s.cut
                drawShoot(C, mM, s, null, pl0, null, 0f, 0f, 1f, true)
                drawCap(C, mM, s, s.cut - 0.004f)
            }
        }
        for (i in 0 until MAXPC) {
            val p = pieces[i]
            if (p.life <= 0f) continue
            pieceModel(p, mM)
            if (p.wilt) drawShoot(C, mM, p, null, null, null, 0f, min(1f, 0.55f + p.age * 1.5f), 1f, true)
            else {
                pl0[0] = 0f; pl0[1] = -1f; pl0[2] = 0f; pl0[3] = p.cut
                drawShoot(C, mM, p, null, pl0, null, 0f, 0f, 1f, false)
                drawCap(C, mM, p, p.cut + 0.004f)
            }
        }
        drawBees(C, false, time)
        // pastille « ! » qui rebondit au-dessus de la pointe d'une pousse trop longue
        clipPlanes(C, null, null)
        litTex(C, a.tWhite)
        for (i in 0 until bs.size) {
            val b = bs[i]
            if (!b.alive) continue
            val d = dangerOf(b)
            if (d <= 0.2f) continue
            val pop = elastic(((d - 0.2f) / 0.25f).coerceIn(0f, 1f))
            val s = (0.165f + 0.022f * sin(time * 16f)) * pop
            val wx = (b.b.x + 0.02f).coerceIn(-hw * 0.95f + 0.2f, hw * 0.95f - 0.2f); var wy = min(b.b.y + 0.40f + abs(sin(time * 8f)) * 0.07f, hedgeH + skyFrac * hVis - 0.25f); val wz = b.b.z + 0.28f
            // jamais sur le chrono ni sur le score : la pastille reste sous la bande du haut de l'écran
            val band = g.hudBandPx
            if (band > 0f && r.projectF(wx, wy, wz, scr2)) {
                val mpp = hVis / max(1f, viewH) * (CAM_D - wz) / CAM_D            // mètres par pixel à cette profondeur
                val over = band + s * 1.15f / mpp - scr2[1]
                if (over > 0f) wy -= over * mpp
            }
            // face à la caméra : colonnes = droite, haut, arrière de la caméra
            mM[0] = cam[0]; mM[1] = cam[1]; mM[2] = cam[2]; mM[3] = 0f; mM[4] = cam[3]; mM[5] = cam[4]; mM[6] = cam[5]; mM[7] = 0f
            mM[8] = cam[6]; mM[9] = cam[7]; mM[10] = cam[8]; mM[11] = 0f; mM[12] = wx; mM[13] = wy; mM[14] = wz; mM[15] = 1f
            Matrix.rotateM(mM, 0, sin(time * 12f) * 7f, 0f, 0f, 1f)
            litSet(C, mM, ident, s, s, s, 1f, 1f, 1f, 1f, 1f, 1f, 60f, 0.5f, 0.6f, 0.4f, 0f, 0.35f, 1f)
            ra.warn.bind(gen); ra.warn.draw()
        }

        // ---------------------------------------------------------------- 2) jardinier
        if (!g.resultOn) drawGardener(C, gardener)

        // ---------------------------------------------------------------- 3) décor
        useLit(L)
        litTex(L, a.tGrass); litDecor(L, ra.lawn, 8f, 0.03f, 0.3f, 0.15f, 0.05f)
        litTex(L, a.tNoise); litDecor(L, ra.soil, 6f, 0.02f, 0.3f, 0.10f, 0f)
        litTex(L, a.tStone); litDecor(L, ra.stones, 22f, 0.12f, 0.25f, 0.25f, 0f)
        litTex(L, a.tWhite)
        // arbres du fond : seules leurs cimes dépassent de la haie ; on les cale sur la bande de ciel visible à cet écran
        val tD = CAM_D - RushAssets.TREE_Z
        val tLow = camEy + (hedgeH - camEy) / (CAM_D + 0.3f) * tD
        val tTop = camEy + (camTy + hVis / 2f - camEy) / CAM_D * tD
        val tk = ((tTop - tLow) / RushAssets.TREE_BAND).coerceIn(0.45f, 1.3f)
        Matrix.setIdentityM(mT, 0); Matrix.translateM(mT, 0, 0f, tLow - tk * RushAssets.TREE_LOW, RushAssets.TREE_Z * (1f - tk))
        wind(L, 999f, 0f)
        wind(L, 1.6f, 0.012f)
        litTex(L, ra.tHedge)
        litSet(L, mT, ident, tk, tk, tk, 5f, 3f, 1.25f, 1.25f, 1.25f, 1f, 10f, 0.05f, 0.6f, 0.30f, 0.15f, 0f, 1f)
        ra.blobs.bind(gen); ra.blobs.draw()
        litTex(L, a.tWhite)
        wind(L, 0f, 0.25f)
        litDecor(L, ra.grass, 12f, 0.12f, 0.6f, 0.5f, 0.35f)
        wind(L, 0.10f, 0.09f)
        litDecor(L, ra.bedFlowers, 30f, 0.22f, 0.5f, 0.6f, 0.5f, 0.9f)
        litTex(L, a.tLeaf); litDecor(L, ra.bedLeaves, 30f, 0.30f, 0.45f, 0.7f, 0.55f, 0.85f)
        // la haie : le maillage est bâti depuis son sommet, on le pose à la bonne hauteur
        wind(L, 999f, 0f)
        Matrix.setIdentityM(mM, 0); Matrix.translateM(mM, 0, 0f, hedgeH, 0f)
        litTex(L, ra.tHedge)
        litSet(L, mM, ident, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 12f, 0.07f, 0.55f, 0.35f, 0.25f, 0f, 1f)
        ra.hedge.bind(gen); ra.hedge.draw()
        // ---------------------------------------------------------------- 4) feuillages détourés (test alpha)
        useLit(C)
        alphaRef(C, 0.5f)
        litTex(C, a.tFoliage)
        wind(C, 0f, 0.0045f)
        litSet(C, mM, ident, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 14f, 0.10f, 0.6f, 0.30f, 0.5f, 0f, 0.85f)
        ra.hedgeCards.bind(gen); ra.hedgeCards.draw()
        wind(C, 1.6f, 0.012f)
        litSet(C, mT, ident, tk, tk, tk, 1f, 1f, 1f, 1f, 1f, 1f, 14f, 0.10f, 0.6f, 0.22f, 0.30f, 0f, 0.85f)
        ra.cards.bind(gen); ra.cards.draw()
        alphaRef(C, 0f)
        // ---------------------------------------------------------------- 5) ciel
        drawSky(ra.tSky)
        // ---------------------------------------------------------------- 6) ailes (translucides)
        GLES20.glDepthMask(false)
        useLit(C)
        drawBees(C, true, time)
        GLES20.glDepthMask(true)
        // ---------------------------------------------------------------- 7) ombres, halos, particules
        veils(time)
        drawFx()
        // ---------------------------------------------------------------- 8) écran : vignette, traînée de lame, éclair
        drawScreen(0.40f)
        end()
    }

    /** Voiles posés à chaque image : ombres des pousses sur la haie, ondes d'alerte, lueur des pousses dorées, soleil, ombre du jardinier. */
    private fun veils(time: Float) {
        val bs = g.branches
        val d0 = ZenFx.tu0(ZenFx.T_DISC); val d1 = ZenFx.tv0(ZenFx.T_DISC); val d2 = ZenFx.tu1(ZenFx.T_DISC); val d3 = ZenFx.tv1(ZenFx.T_DISC)
        val r0 = ZenFx.tu0(ZenFx.T_RING); val r1 = ZenFx.tv0(ZenFx.T_RING); val r2 = ZenFx.tu1(ZenFx.T_RING); val r3 = ZenFx.tv1(ZenFx.T_RING)
        for (i in 0 until bs.size) {
            val b = bs[i]
            if (!b.alive || b.structural || b.grow < 0.05f) continue
            val mx = (b.a.x + b.b.x) / 2f; val my = (b.a.y + b.b.y) / 2f; val mz = (b.a.z + b.b.z) / 2f
            var ux = b.b.x - b.a.x; var uy = b.b.y - b.a.y
            val l2 = sqrt(ux * ux + uy * uy).coerceAtLeast(1e-3f); ux /= l2; uy /= l2
            val al = 0.44f * min(1f, b.grow * 3f)
            val hl = l2 * 0.62f + 0.24f; val hwd = 0.30f + (if (b.big) 0.10f else 0f)
            // ombre allongée le long de la pousse, décalée à l'opposé de la lumière ; ombre de contact au pied
            fx.soft.quad(mx + 0.10f + mz * 0.40f, my - 0.13f - mz * 0.50f, 0.10f, ux * hl, uy * hl, 0f, -uy * hwd, ux * hwd, 0f, 0f, 0f, 1f, d0, d1, d2, d3, 0f, 0.04f, 0.02f, al, 3f)
            fx.soft.quad(b.a.x + 0.02f, b.a.y - 0.03f, 0.11f, 0.20f, 0f, 0f, 0f, 0.20f, 0f, 0f, 0f, 1f, d0, d1, d2, d3, 0f, 0.04f, 0.02f, al * 1.1f, 3f)
            if (b.nest && b.grow > 0.4f) fx.soft.quad(b.b.x + 0.16f, b.b.y - 0.46f, 0.10f, 0.26f, 0f, 0f, 0f, 0.30f, 0f, 0f, 0f, 1f, d0, d1, d2, d3, 0f, 0.04f, 0.02f, 0.26f, 3f)
            val d = dangerOf(b)
            if (d > 0.12f) {
                // alerte : deux ondes rouges qui s'élargissent autour de la pousse, de plus en plus vite
                val sz = l2 * 0.75f + 0.34f
                for (w in 0..1) {
                    val ph = (time * (1.2f + d * 1.6f) + b.seed + w * 0.5f) % 1f
                    val rs = sz * (0.45f + 1.25f * ph) * 0.62f
                    fx.soft.quad(mx, my, mz + 0.12f, rs, 0f, 0f, 0f, rs, 0f, 0f, 0f, 1f, r0, r1, r2, r3, 1f, 0.30f, 0.12f, (0.50f + 0.50f * d) * (1f - ph) * (1f - ph), 2f)
                }
            }
            if (b.gold && b.grow > 0.15f) {
                val pulse = 0.5f + 0.5f * sin(time * 9f)
                fx.glow(cam, b.b.x, b.b.y + 0.04f, b.b.z + 0.10f, 0.50f + 0.08f * pulse, 1f, 0.82f, 0.32f, 0.34f + 0.14f * pulse)
            }
        }
        // soleil bas derrière la haie : halo qui déborde du feuillage
        val sd = light.sunDir
        fx.glow(cam, ex + sd[0] * 300f, ey + sd[1] * 300f, ez + sd[2] * 300f, 26f, 1f, 0.92f, 0.66f, 0.55f)
        fx.glow(cam, ex + sd[0] * 300f, ey + sd[1] * 300f, ez + sd[2] * 300f, 70f, 1f, 0.80f, 0.45f, 0.08f)
        // ombre du jardinier : elle rétrécit quand il saute
        val shk = 1f - (gardener.jumpY / 0.25f).coerceIn(0f, 0.5f)
        if (!g.resultOn) { fx.shadowQuad(gdX + 0.05f, 0.04f, GZ - 0.04f, 0.50f * shk, 0f, 0f, 0.30f * shk, 0.50f); toolGlow(time) }
    }

    // ---------------------------------------------------------------- jardinier
    /** [mA] = matrice de la tête × point (x, y) du visage, orienté selon la normale du crâne, décollé de [lift]. */
    private fun faceAt(x: Float, y: Float, lift: Float) {
        RushAssets.headSurf(x, y, hs)
        System.arraycopy(mH, 0, mA, 0, 16)
        Matrix.translateM(mA, 0, x, y, hs[0]); Matrix.rotateM(mA, 0, hs[1], 0f, 1f, 0f); Matrix.rotateM(mA, 0, hs[2], 1f, 0f, 0f)
        if (lift != 0f) Matrix.translateM(mA, 0, 0f, 0f, lift)
    }
    private fun facePart(u: ZLit, mesh: SMesh, sx: Float, sy: Float, gloss: Float, spec: Float) {
        litSet(u, mG, mA, sx, sy, 1f, 1f, 1f, 1f, 1f, 1f, 1f, gloss, spec, 0.7f, 0.1f, 0f, 0.06f, 1f)
        mesh.bind(gen); mesh.draw()
    }
    /** Repère dont l'axe y va de O vers O + D (bras). */
    private fun basisY(m: FloatArray, ox: Float, oy: Float, oz: Float, dx: Float, dy: Float, dz: Float) {
        val l = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-5f)
        val yx = dx / l; val yy = dy / l; val yz = dz / l
        var xx = yy; var xy = -yx
        val xl = sqrt(xx * xx + xy * xy)
        if (xl < 1e-3f) { xx = 1f; xy = 0f } else { xx /= xl; xy /= xl }
        m[0] = xx; m[1] = xy; m[2] = 0f; m[3] = 0f; m[4] = yx; m[5] = yy; m[6] = yz; m[7] = 0f
        m[8] = xy * yz; m[9] = -xx * yz; m[10] = xx * yy - xy * yx; m[11] = 0f; m[12] = ox; m[13] = oy; m[14] = oz; m[15] = 1f
    }
    private val hand = FloatArray(3)
    /** Bras à deux os (épaule -> coude -> main) ; les os s'allongent un peu si la main est trop loin. La main finit dans [hand]. */
    private fun arm(u: ZLit, side: Float, tx: Float, ty: Float, tz: Float, bob: Float) {
        val sx = side * RushAssets.G_SHOULDER_X; val sy = RushAssets.G_SHOULDER_Y + bob; val sz = 0.005f
        var dx = tx - sx; var dy = ty - sy; var dz = tz - sz
        var d = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.05f)
        val reach = RushAssets.G_ARM * 2f
        val maxD = reach * 1.40f
        if (d > maxD) { val k = maxD / d; dx *= k; dy *= k; dz *= k; d = maxD }
        val hx = sx + dx; val hy = sy + dy; val hz = sz + dz
        val stretch = max(1f, d / (reach * 0.985f))
        val l1 = RushAssets.G_ARM * stretch
        val nx = dx / d; val ny = dy / d; val nz = dz / d
        val half = d / 2f; val h = sqrt(max(0f, l1 * l1 - half * half))
        // le coude part vers l'extérieur, le bas et l'arrière
        var px = side * 0.75f; var py = -0.55f; var pz = -0.40f
        val dt = px * nx + py * ny + pz * nz
        px -= nx * dt; py -= ny * dt; pz -= nz * dt
        val pl = sqrt(px * px + py * py + pz * pz).coerceAtLeast(1e-4f); px /= pl; py /= pl; pz /= pl
        val ex0 = sx + nx * half + px * h; val ey0 = sy + ny * half + py * h; val ez0 = sz + nz * half + pz * h
        basisY(mA, sx, sy, sz, ex0 - sx, ey0 - sy, ez0 - sz)
        litSet(u, mG, mA, 1f, stretch, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 16f, 0.08f, 0.55f, 0.5f, 0.05f, 0f, 1f)
        ra.gArm.bind(gen); ra.gArm.draw()
        basisY(mA, ex0, ey0, ez0, hx - ex0, hy - ey0, hz - ez0)
        litSet(u, mG, mA, 0.92f, stretch, 0.92f, 1f, 1f, 1f, 1f, 1f, 1f, 16f, 0.08f, 0.55f, 0.5f, 0.05f, 0f, 1f)
        ra.gArm.draw()
        mA[12] = hx; mA[13] = hy; mA[14] = hz
        litSet(u, mG, mA, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 24f, 0.18f, 0.5f, 0.5f, 0.05f, 0f, 1f)
        ra.gHand.bind(gen); ra.gHand.draw()
        hand[0] = hx; hand[1] = hy; hand[2] = hz
    }

    private fun drawGardener(u: ZLit, gd: RushGardener) {
        val q = ra
        val t = gd.time
        val shx = sin(t * 61f) * gd.tremble.x; val shy = cos(t * 53f) * gd.tremble.x
        val sq = gd.squash.x.coerceIn(-0.25f, 0.3f)
        val lookX = gd.lookX.x.coerceIn(-1.2f, 1.2f); val lookY = gd.lookY.x.coerceIn(-1.2f, 1.2f)
        val yaw = 14f + lookX * 10f
        Matrix.setIdentityM(mG, 0)
        Matrix.translateM(mG, 0, gdX + shx * GH, (gd.jumpY + shy) * GH, GZ)
        Matrix.rotateM(mG, 0, yaw, 0f, 1f, 0f)
        Matrix.rotateM(mG, 0, -gd.lean.x, 0f, 0f, 1f)
        Matrix.scaleM(mG, 0, GH * (1f + sq * 0.55f), GH * (1f - sq), GH * (1f + sq * 0.55f))
        clipPlanes(u, null, null)
        litTex(u, assets.tWhite)
        val bob = gd.bob.x
        // ---- jambes, torse
        litSet(u, mG, ident, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 18f, 0.10f, 0.5f, 0.45f, 0f, 0f, 1f)
        q.gLegs.bind(gen); q.gLegs.draw()
        Matrix.setIdentityM(mA, 0); Matrix.translateM(mA, 0, 0f, bob, 0f)
        litSet(u, mG, mA, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 16f, 0.08f, 0.55f, 0.5f, 0.05f, 0f, 1f)
        q.gTorso.bind(gen); q.gTorso.draw()
        // ---- tête : elle se tourne vers ce qu'il regarde
        Matrix.setIdentityM(mH, 0); Matrix.translateM(mH, 0, gd.headX.x, RushAssets.G_NECK + bob - gd.headY.x, 0f)
        Matrix.rotateM(mH, 0, lookX * 34f - yaw * 0.85f, 0f, 1f, 0f)
        Matrix.rotateM(mH, 0, -21f + lookY * 13f, 1f, 0f, 0f)
        Matrix.rotateM(mH, 0, -gd.headTilt.x, 0f, 0f, 1f)
        litSet(u, mG, mH, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 22f, 0.10f, 0.6f, 0.55f, 0.22f, 0f, 1f)
        q.gHead.bind(gen); q.gHead.draw()
        // ---- visage
        val cyH = RushAssets.G_HEAD_CY
        val open = (gd.eyeOpen.x * (if (gd.blinking) 0.12f else 1f)).coerceIn(0f, 1.8f)
        val wide = ((gd.eyeOpen.x - 1.12f) / 0.3f).coerceIn(0f, 1f)
        val px = lookX * 0.014f; val py = -lookY * 0.012f
        val eyeY = cyH - 0.020f
        for (k in 0..1) {
            val sg = if (k == 0) -1f else 1f
            val ex0 = sg * 0.088f
            if (gd.eyeHappy.x > 0.5f) { faceAt(ex0, eyeY, 0.004f); facePart(u, q.gEyeArc, 1f, 1f, 20f, 0.1f) }
            else if (open < 0.2f && gd.tOuch > 0f) { faceAt(ex0, eyeY, 0.004f); if (sg > 0f) Matrix.rotateM(mA, 0, 180f, 0f, 1f, 0f); facePart(u, q.gEyeSqueeze, 1f, 1f, 20f, 0.1f) }
            else if (open < 0.2f) { faceAt(ex0, eyeY, 0.003f); facePart(u, q.gEye, 1f, 0.12f, 20f, 0.1f) }
            else {
                if (wide > 0.02f) { faceAt(ex0, eyeY, 0.001f); facePart(u, q.gSclera, wide, wide, 30f, 0.2f) }
                faceAt(ex0 + px, eyeY + py, 0.004f + 0.006f * wide)
                facePart(u, q.gEye, (0.031f - 0.009f * wide) / 0.033f, (0.042f - 0.016f * wide) * min(open, 1.15f) / 0.045f, 70f, 0.6f)
            }
            faceAt(ex0, cyH + 0.046f + gd.browUp.x * 0.024f, 0.004f)
            Matrix.rotateM(mA, 0, sg * 17f * gd.browTilt.x, 0f, 0f, 1f)
            facePart(u, q.gBrow, 1f, 1f, 12f, 0.05f)
        }
        val mo = gd.mouthOpen.x.coerceIn(0f, 1.2f); val sm = gd.smile.x.coerceIn(-1f, 1f)
        val mY = cyH - 0.113f
        if (mo < 0.14f) {
            faceAt(0f, mY + (if (sm < 0f) -0.008f else 0f), 0.003f)
            if (sm < 0f) Matrix.rotateM(mA, 0, 180f, 0f, 0f, 1f)
            facePart(u, q.gMouthSmile, (0.048f + 0.022f * abs(sm)) / 0.055f, max(0.16f, abs(sm)), 12f, 0.05f)
        } else if (gd.mouthO.x > 0.5f) { faceAt(0f, mY - 0.004f, 0.002f); facePart(u, q.gMouthO, (0.028f + 0.012f * mo) / 0.030f, 0.052f * mo / 0.040f, 12f, 0.05f) }
        else { faceAt(0f, mY + 0.016f, 0.002f); facePart(u, q.gMouthOpen, 1f, 0.095f * mo / 0.050f, 12f, 0.05f) }
        // ---- chapeau de paille : il a sa propre inertie (il décolle, retombe, penche)
        System.arraycopy(mH, 0, mA, 0, 16)
        Matrix.translateM(mA, 0, 0f, RushAssets.G_HAT_Y + gd.hatUp.x, 0f)
        Matrix.rotateM(mA, 0, -gd.hatTilt.x, 0f, 0f, 1f); Matrix.rotateM(mA, 0, -15f, 1f, 0f, 0f)
        litTex(u, assets.tStraw)
        litSet(u, mG, mA, 1f, 1f, 1f, 12f, 5f, 1.12f, 1.26f, 1.42f, 1f, 14f, 0.10f, 0.5f, 0.6f, 0.15f, 0f, 0.6f)
        q.gHat.bind(gen); q.gHat.draw()
        litTex(u, assets.tWhite)
        litSet(u, mG, mA, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 20f, 0.15f, 0.5f, 0.5f, 0f, 0f, 1f)
        q.gHatBand.bind(gen); q.gHatBand.draw()
        // ---- bras : la main libre puis la main à l'outil
        arm(u, -1f, gd.lhx.x, -gd.lhy.x + bob, gd.lhz.x, bob)
        arm(u, 1f, gd.rhx.x, -gd.rhy.x + bob, gd.rhz.x, bob)
        drawTool(u, gd, yaw)
    }

    // ---------------------------------------------------------------- outil en main (celui de l'Atelier)
    /** Outil tenu dans le menu (aperçu) : le vrai outil du joueur, même quand la démo joue avec un autre. -1 = celui de la partie. */
    @Volatile var heldToolId = -1
    private val heldId: Int get() = if (heldToolId >= 0) heldToolId else g.tool.id
    /** Repère de l'outil dans le monde (pour ses halos et ses étincelles), valide si [toolSeen]. */
    private val mToolW = FloatArray(16); private var toolSeen = false
    private val tv0 = FloatArray(4); private val tv1 = FloatArray(4)

    /**
     * L'outil toujours présenté de face (on annule le lacet du corps), poignée dans la main. Ciseaux : les deux moitiés
     * s'ouvrent autour de l'axe au rythme du sécateur d'origine ; moteur (doigt posé) : vibration, chaîne qui file,
     * lames qui vont et viennent ; sabre et tronçonneuse nucléaire : lame lumineuse qui palpite.
     */
    private fun drawTool(u: ZLit, gd: RushGardener, yaw: Float) {
        val id = heldId
        val tm = ra.tools[RushTools.index(id)]
        val t = gd.time
        val motor = fx.fingerDown && id >= 10 && !g.over
        // les grands outils ne plongent pas dans la pelouse quand il baisse les bras (bouderie)
        var rot = gd.toolRot.x
        if (rot < 0f) {
            val lim = -Math.toDegrees(kotlin.math.asin(((hand[1] - 0.04f) / tm.len).coerceIn(0.05f, 1f).toDouble())).toFloat()
            if (rot < lim) rot = lim
        }
        Matrix.setIdentityM(mS, 0); Matrix.translateM(mS, 0, hand[0], hand[1], hand[2] + 0.035f)
        Matrix.rotateM(mS, 0, -yaw, 0f, 1f, 0f)
        Matrix.rotateM(mS, 0, rot, 0f, 0f, 1f)
        if (motor && tm.buzz > 0f) Matrix.translateM(mS, 0, sin(t * 97f) * tm.buzz, cos(t * 83f) * tm.buzz, 0f)
        else if (id >= 10 && tm.buzz > 0f) Matrix.translateM(mS, 0, 0f, sin(t * 41f) * tm.buzz * 0.18f, 0f)   // ralenti du moteur
        Matrix.multiplyMM(mToolW, 0, mG, 0, mS, 0); toolSeen = true
        val opn = gd.toolOpen.x.coerceIn(-0.08f, 1.25f) * tm.openDeg
        // dents : la chaîne file (vite si le moteur tourne), les lames de taille-haie / tondeuse vont et viennent
        val chain = if (tm.step > 0f) ((t * (if (motor) 2.6f else 0.12f)) % tm.step) else 0f
        val recip = if (motor) sin(t * 70f) * tm.step * 0.5f else 0f
        val pulse = if (id == 13 || id == 15) 0.92f + 0.08f * sin(t * 31f) + 0.04f * sin(t * 57f) + (if (motor) 0.10f else 0f)
            else if (id == SWORD_ID) 0.90f + 0.10f * sin(t * 23f) + 0.06f * sin(t * 61f) else 1f
        for (p in tm.parts) {
            System.arraycopy(mS, 0, mA, 0, 16)
            if (p.half != RushTools.H_FIX && tm.openDeg > 0f) {
                Matrix.translateM(mA, 0, tm.pivotX, tm.pivotY, 0f)
                Matrix.rotateM(mA, 0, if (p.half == RushTools.H_A) opn else -opn, 0f, 0f, 1f)
                Matrix.translateM(mA, 0, -tm.pivotX, -tm.pivotY, 0f)
            }
            when (p.move) {
                RushTools.MV_CHAIN_TOP -> Matrix.translateM(mA, 0, chain, 0f, 0f)
                RushTools.MV_CHAIN_BOT -> Matrix.translateM(mA, 0, -chain, 0f, 0f)
                RushTools.MV_RECIP_X -> Matrix.translateM(mA, 0, recip, 0f, 0f)
                RushTools.MV_RECIP_Y -> Matrix.translateM(mA, 0, 0f, recip, 0f)
            }
            when (p.mat) {
                RushTools.M_STEEL -> litSet(u, mG, mA, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 90f, 0.9f, 0.35f, 0.6f, 0f, 0.04f, 1f)
                RushTools.M_PLASTIC -> litSet(u, mG, mA, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 46f, 0.42f, 0.5f, 0.45f, 0f, 0.05f, 1f)
                RushTools.M_MATTE -> litSet(u, mG, mA, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 14f, 0.10f, 0.55f, 0.35f, 0f, 0.03f, 1f)
                RushTools.M_DARK -> litSet(u, mG, mA, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 34f, 0.35f, 0.5f, 0.5f, 0f, 0.02f, 1f)
                else -> litSet(u, mG, mA, 1f, 1f, 1f, 1f, 1f, pulse, pulse, pulse, 1f, 20f, 0.2f, 0.6f, 0.2f, 0f, 1.1f * pulse, 1f)
            }
            p.mesh.bind(gen); p.mesh.draw()
        }
    }

    /** Point (x, y) du repère de l'outil, dans le monde -> [tv1]. */
    private fun toolPoint(x: Float, y: Float) {
        tv0[0] = x; tv0[1] = y; tv0[2] = 0.03f; tv0[3] = 1f
        Matrix.multiplyMV(tv1, 0, mToolW, 0, tv0, 0)
    }

    /** Halos de l'outil (sabre, tronçonneuse nucléaire, runes de la hache), posés avec les autres voiles. */
    private fun toolGlow(time: Float) {
        if (!toolSeen) return
        val tm = ra.tools[RushTools.index(heldId)]
        val c = tm.glow ?: return
        val motor = fx.fingerDown && heldId >= 10
        val n = if (tm.glowX1 > tm.glowX0) 5 else 1
        val s = tm.glowS * GH * (if (motor) 1.18f else 1f)
        for (k in 0 until n) {
            val f = if (n == 1) 0f else k / (n - 1f)
            toolPoint(mixf(tm.glowX0, tm.glowX1, f), tm.glowY)
            val pul = 0.85f + 0.15f * sin(time * 23f + k * 1.7f)
            fx.glow(cam, tv1[0], tv1[1], tv1[2], s * (0.9f + 0.2f * pul), c[0], c[1], c[2], (if (n == 1) 0.30f else if (heldId == SWORD_ID) 0.20f else 0.42f) * pul)
        }
        if (heldId == SWORD_ID) swordFire(time)
    }

    // ---------------------------------------------------------------- Épée de feu : flammes de la lame, braises
    private var swX = 0f; private var swY = 0f; private var swZ = 0f; private var swVx = 0f; private var swVy = 0f; private var swInit = false
    private var emberAcc = 0f

    /**
     * Flammes de la lame (cartes additives face caméra, posées à chaque image) : huit langues orange le long de la lame,
     * chacune avec un cœur jaune pâle, qui vacillent et se couchent à l'opposé de l'élan. ~16 cartes : coût négligeable.
     */
    private fun swordFire(time: Float) {
        val spd = sqrt(swVx * swVx + swVy * swVy)
        val lean = (spd * 0.10f).coerceAtMost(1.6f)
        for (k in 0 until 10) {
            val f = k / 9f
            // une flamme sur deux de chaque côté de la lame, qui lèche vers l'extérieur
            val side = if (k % 2 == 0) 1f else -1f
            toolPoint(mixf(0.16f, 0.64f, f), side * 0.040f)
            val h0 = SN.hash(k, 7, 3)
            val taper = sin((0.12f + 0.80f * f) * PI.toFloat())                       // plus petites au talon et à la pointe
            val flick = 0.74f + 0.18f * sin(time * (17f + 8f * h0) + k * 2.1f) + 0.08f * sin(time * 43f + k)
            val h = GH * (0.13f + 0.09f * h0) * (0.50f + 0.50f * taper) * flick * (1f + 0.35f * lean)
            var ax = -swVx / max(spd, 1e-3f) * lean; var ay = 1f - (if (swVy > 0f) swVy / max(spd, 1e-3f) * lean * 0.5f else 0f); val az = 0f
            val al = sqrt(ax * ax + ay * ay).coerceAtLeast(1e-3f); ax /= al; ay /= al
            FireFx.flame(fx.soft, tv1[0], tv1[1] - h * 0.08f, tv1[2] + 0.04f, ax, ay, az, h, h * 0.42f, cam[0], cam[1], cam[2], 1f, 0.36f, 0.05f, 1f)
            FireFx.flame(fx.soft, tv1[0], tv1[1] - h * 0.05f, tv1[2] + 0.05f, ax, ay, az, h * 0.55f, h * 0.22f, cam[0], cam[1], cam[2], 1f, 0.80f, 0.40f, 0.60f)
        }
        // lueur chaude sur la main et la garde
        toolPoint(0.10f, 0f)
        fx.glow(cam, tv1[0], tv1[1], tv1[2], 0.20f * GH, 1f, 0.55f, 0.18f, 0.22f + 0.05f * sin(time * 17f))
    }

    /** Braises qui s'échappent de la lame (beaucoup plus pendant un élan, et elles traînent derrière). Thread GL, après rendu. */
    private fun swordEmbers(dt: Float) {
        if (heldId != SWORD_ID || !toolSeen || g.resultOn || dt <= 0f) { swInit = false; return }
        val tm = ra.tools[RushTools.index(SWORD_ID)]
        toolPoint(tm.len * 0.9f, 0f)
        if (swInit) {
            val k = (dt * 14f).coerceAtMost(1f)
            swVx += ((tv1[0] - swX) / dt - swVx) * k; swVy += ((tv1[1] - swY) / dt - swVy) * k
        } else { swVx = 0f; swVy = 0f; swInit = true }
        swX = tv1[0]; swY = tv1[1]; swZ = tv1[2]
        val spd = sqrt(swVx * swVx + swVy * swVy)
        emberAcc += dt * (9f + 55f * (spd / 5f).coerceAtMost(1f))
        while (emberAcc >= 1f) {
            emberAcc -= 1f
            toolPoint(mixf(0.18f, 0.64f, rnd()), (rnd() - 0.5f) * 0.05f)
            val w = rnd()
            fx.emit(ZenFx.PK_ADD, ZenFx.T_DISC, tv1[0], tv1[1], tv1[2] + 0.03f,
                -swVx * 0.25f + (rnd() - 0.5f) * 0.5f, -swVy * 0.25f + 0.5f + rnd() * 0.9f, (rnd() - 0.3f) * 0.4f,
                0.45f + rnd() * 0.55f, 0.030f + rnd() * 0.025f, 0.006f, 1f, 0.42f + 0.40f * w, 0.06f + 0.22f * w, 1f, -1.2f, 1.6f, ZenFx.F_FLUTTER)
        }
    }

    /** Point de la face de coupe d'un morceau (monde) -> [tv1]. */
    private fun hotPoint(p: Snap) {
        pieceModel(p, mP)
        val t = (p.cut / max(0.01f, p.len)).coerceIn(0f, 1f)
        val sg = if (p.side == 1) 1f else -1f
        tv0[0] = sg * RushAssets.stemX(t) * p.len * p.fk; tv0[1] = p.cut; tv0[2] = RushAssets.stemZ(t) * p.len * p.fk; tv0[3] = 1f
        Matrix.multiplyMV(tv1, 0, mP, 0, tv0, 0)
    }

    /** Étincelles au bout de l'outil à chaque coupe (outils à moteur). */
    private fun toolSparks() {
        val id = heldId
        if (!toolSeen || id < 10) return
        val tm = ra.tools[RushTools.index(id)]
        toolPoint(tm.len * 0.85f, 0f)
        when (id) {
            13 -> fx.sparks(tv1[0], tv1[1], tv1[2], 0.55f, 0.95f, 1f, 8, 0.5f)
            15 -> fx.sparks(tv1[0], tv1[1], tv1[2], 0.55f, 1f, 0.40f, 10, 0.55f)
            14, 12 -> fx.sparks(tv1[0], tv1[1], tv1[2], 1f, 0.78f, 0.35f, 6, 0.45f)
        }
    }

    init {
        g.stage = this
        startLoading()
    }
}
