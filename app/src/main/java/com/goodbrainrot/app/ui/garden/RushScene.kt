package com.goodbrainrot.app.ui.garden

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// ===========================================================================
// Jardinier Zen — décor et effets du mode RUSH.
// Une haie en VOLUME (coussins de buis éclairés, creux sombres, sommet arrondi),
// un jardin en profondeur (arbres dans la brume, nuages, bordure fleurie, pierres),
// des pousses vivantes (tige courbe, feuilles qui poussent une à une et tremblent,
// ressort à la sortie), des coupes qui paient (morceau qui tombe, feuilles, éclat)
// et une alerte lisible quand une pousse devient trop longue.
// Tout tourne sur le thread GL, SANS allocation par image : flottants seuls,
// bassins de particules pré-alloués, textures dessinées une fois par surface.
// ===========================================================================

internal class RushScene(private val g: GardenGame) {
    companion object {
        private const val MAXP = 280          // particules
        private const val MAXPC = 16          // morceaux coupés qui tombent
        const val K_LEAF = 0; const val K_DOT = 1; const val K_STAR = 2; const val K_RING = 3; const val K_BEE = 4; const val K_PUFF = 5
        const val S_NORMAL = 0; const val S_FLOWER = 1; const val S_GOLD = 2; const val S_BIG = 3; const val S_NEST = 4; const val S_WILT = 5
        private const val CAM_D = 7.4f        // distance caméra -> plan de la haie
        private const val HEDGE_W = 17f
        /** Évènements envoyés à l'interface (file [GardenGame.rushUi]) : [type, x écran, y écran, valeur]. */
        const val UI_CUT = 0f; const val UI_FAST = 1f; const val UI_GOLD = 2f; const val UI_NEST = 3f; const val UI_MISS = 4f; const val UI_AGAIN = 5f; const val UI_END = 6f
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
    }

    // ---------------------------------------------------------------- particules (bassin fixe)
    private val pk = IntArray(MAXP)
    private val px = FloatArray(MAXP); private val py = FloatArray(MAXP); private val pz = FloatArray(MAXP)
    private val pvx = FloatArray(MAXP); private val pvy = FloatArray(MAXP); private val pvz = FloatArray(MAXP)
    private val prot = FloatArray(MAXP); private val protV = FloatArray(MAXP)
    private val plife = FloatArray(MAXP); private val plife0 = FloatArray(MAXP); private val psize = FloatArray(MAXP)
    private val pr = FloatArray(MAXP); private val pgc = FloatArray(MAXP); private val pb = FloatArray(MAXP); private val pph = FloatArray(MAXP)
    private var pNext = 0

    private fun emit(kind: Int, x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, life: Float, size: Float, r: Float, gc: Float, b: Float) {
        // cherche une case libre ; à défaut, recycle la plus ancienne (tourniquet)
        var i = pNext; var n = 0
        while (n < MAXP && plife[i] > 0f) { i = (i + 1) % MAXP; n++ }
        pNext = (i + 1) % MAXP
        pk[i] = kind; px[i] = x; py[i] = y; pz[i] = z; pvx[i] = vx; pvy[i] = vy; pvz[i] = vz
        prot[i] = Random.nextFloat() * 360f; protV[i] = (Random.nextFloat() - 0.5f) * 520f
        plife[i] = life; plife0[i] = life; psize[i] = size; pr[i] = r; pgc[i] = gc; pb[i] = b; pph[i] = Random.nextFloat() * 6.28f
    }

    // ---------------------------------------------------------------- morceaux coupés (bassin fixe)
    private val cLife = FloatArray(MAXPC); private val cKind = IntArray(MAXPC)
    private val cx = FloatArray(MAXPC); private val cy = FloatArray(MAXPC); private val cz = FloatArray(MAXPC)
    private val chx = FloatArray(MAXPC); private val chy = FloatArray(MAXPC); private val chz = FloatArray(MAXPC)
    private val cvx = FloatArray(MAXPC); private val cvy = FloatArray(MAXPC); private val cvz = FloatArray(MAXPC)
    private val cRot = FloatArray(MAXPC); private val cRotV = FloatArray(MAXPC); private val cRad = FloatArray(MAXPC)
    private val cSeed = FloatArray(MAXPC); private val cBs = FloatArray(MAXPC); private val cLeaf = FloatArray(MAXPC); private val cN = IntArray(MAXPC)
    private val cTint = IntArray(MAXPC)
    private var cNext = 0

    private fun kindOf(b: Branch) = when { b.nest -> S_NEST; b.gold -> S_GOLD; b.big -> S_BIG; b.flower -> S_FLOWER; else -> S_NORMAL }
    private fun radOf(b: Branch) = if (b.nest) b.r * 0.8f else b.r * 0.58f + 0.012f
    private fun leafLenOf(b: Branch) = if (b.big) 0.50f else 0.36f + b.seed * 0.07f

    private fun spawnPiece(b: Branch, ax: Float, ay: Float, az: Float, ex: Float, ey: Float, ez: Float, kind: Int, grownPart: Float) {
        val i = cNext; cNext = (cNext + 1) % MAXPC
        cx[i] = (ax + ex) / 2f; cy[i] = (ay + ey) / 2f; cz[i] = (az + ez) / 2f + 0.05f
        chx[i] = (ex - ax) / 2f; chy[i] = (ey - ay) / 2f; chz[i] = (ez - az) / 2f
        val side = if (Random.nextBoolean()) 1f else -1f
        cvx[i] = side * (0.4f + Random.nextFloat() * 1.1f); cvy[i] = 2.0f + Random.nextFloat() * 1.4f; cvz[i] = 0.5f + Random.nextFloat() * 0.5f
        cRot[i] = 0f; cRotV[i] = -side * (110f + Random.nextFloat() * 200f)
        cRad[i] = radOf(b) * 0.8f; cSeed[i] = b.seed; cBs[i] = b.bendSign; cLeaf[i] = leafLenOf(b)
        cN[i] = (1 + (grownPart * 4f).toInt()).coerceIn(1, 4); cTint[i] = b.leafKind
        cKind[i] = kind; cLife[i] = if (kind == S_WILT) 1.3f else 1.9f
        if (kind == S_WILT) { cvx[i] *= 0.3f; cvy[i] = 0.4f; cRotV[i] *= 0.5f }
    }

    // ---------------------------------------------------------------- textures et maillages (thread GL)
    private var texGen = -1
    private var hedgeMesh: GlMesh? = null; private var hedgeMeshH = 0f
    private var stemMesh: GlMesh? = null
    private var rr: GardenRenderer? = null
    private val scr = FloatArray(2)
    private val un = FloatArray(3)
    // points de la tige courante (courbe de Bézier échantillonnée)
    private val SEG = 6
    private val qx = FloatArray(SEG + 1); private val qy = FloatArray(SEG + 1); private val qz = FloatArray(SEG + 1)

    private fun ensure(r: GardenRenderer) {
        if (texGen != r.surfaceGen) {
            texGen = r.surfaceGen
            r.putTexture("rz_leaf", texLeaf()); r.putTexture("rz_flower", texFlower()); r.putTexture("rz_star", texStar())
            r.putTexture("rz_ring", texRing()); r.putTexture("rz_warn", texWarn()); r.putTexture("rz_hive", texHive())
            r.putTexture("rz_bee", texBee()); r.putTexture("rz_grad", texGrad())
            r.putTexture("rz_blade", texBlade()); r.putTexture("rz_grip", texGrip()); r.putTexture("rz_bar", texBar()); r.putTexture("rz_body", texBody())
            hedgeMesh?.invalidate(); stemMesh?.invalidate()
        }
        if (stemMesh == null) stemMesh = Meshes.cylinder(8, 0.80f, capped = false)
        if (hedgeMesh == null || abs(hedgeMeshH - hedgeH) > 0.01f) { hedgeMesh = buildHedge(hedgeH); hedgeMeshH = hedgeH }
    }

    private fun bmp(w: Int, h: Int): Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    private fun paint(color: Int, stroke: Float = 0f) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color; if (stroke > 0f) { style = Paint.Style.STROKE; strokeWidth = stroke; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    }

    /** Une feuille brillante (pétiole en bas, pointe en haut) : dégradé, nervures, reflet, bord sombre. */
    private fun texLeaf(): Bitmap {
        val b = bmp(128, 256); val c = Canvas(b)
        val p = Path().apply { moveTo(64f, 246f); cubicTo(134f, 196f, 110f, 62f, 64f, 8f); cubicTo(18f, 62f, -6f, 196f, 64f, 246f); close() }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(0f, 246f, 0f, 8f, intArrayOf(0xFF3E8F22.toInt(), 0xFF6CC02F.toInt(), 0xFFB7EA55.toInt()), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP) }
        c.drawPath(p, fill)
        c.save(); c.clipPath(p)
        c.drawRect(64f, 0f, 128f, 256f, paint(0x30FFFFFF))                                     // demi-feuille plus claire (pli)
        c.drawRect(0f, 0f, 64f, 256f, paint(0x16003A10))
        val vein = paint(0x88E6FBA8.toInt(), 2.6f)
        for (i in 0 until 6) { val y = 214f - i * 32f; c.drawLine(64f, y, 64f + 40f - i * 3f, y - 30f, vein); c.drawLine(64f, y, 64f - 40f + i * 3f, y - 30f, vein) }
        c.drawOval(RectF(30f, 70f, 58f, 170f), paint(0x38FFFFFF))                               // reflet
        c.restore()
        c.drawLine(64f, 252f, 64f, 16f, paint(0xDDE9FBB0.toInt(), 4.5f))                        // nervure centrale
        c.drawPath(p, paint(0xC02A6B1C.toInt(), 5f))
        return b
    }
    /** Fleur à cinq pétales blancs (teintée au dessin) et cœur doré. */
    private fun texFlower(): Bitmap {
        val b = bmp(128, 128); val c = Canvas(b)
        val pet = Paint(Paint.ANTI_ALIAS_FLAG); val edge = paint(0x70B0507A, 3f)
        for (i in 0 until 5) {
            val a = (i * 72f - 90f) * PI.toFloat() / 180f
            val x = 64f + cos(a) * 30f; val y = 64f + sin(a) * 30f
            pet.shader = RadialGradient(x - 6f, y - 8f, 30f, intArrayOf(0xFFFFFFFF.toInt(), 0xFFFFE3EE.toInt(), 0xFFF7B7D0.toInt()), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(x, y, 26f, pet); c.drawCircle(x, y, 26f, edge)
        }
        val core = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = RadialGradient(60f, 58f, 20f, intArrayOf(0xFFFFF08A.toInt(), 0xFFFFC233.toInt(), 0xFFE08A12.toInt()), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP) }
        c.drawCircle(64f, 64f, 17f, core); c.drawCircle(64f, 64f, 17f, paint(0x90A85A08.toInt(), 2.5f))
        return b
    }
    /** Étincelle à quatre branches avec halo. */
    private fun texStar(): Bitmap {
        val b = bmp(128, 128); val c = Canvas(b)
        c.drawCircle(64f, 64f, 46f, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = RadialGradient(64f, 64f, 46f, intArrayOf(0x70FFFFFF, 0x1CFFFFFF, 0x00FFFFFF), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP) })
        val p = Path()
        for (i in 0 until 8) { val a = i * PI.toFloat() / 4f; val rad = if (i % 2 == 0) 62f else 11f
            val x = 64f + cos(a) * rad; val y = 64f + sin(a) * rad; if (i == 0) p.moveTo(x, y) else p.lineTo(x, y) }
        p.close(); c.drawPath(p, paint(0xFFFFFFFF.toInt()))
        return b
    }
    private fun texRing(): Bitmap {
        val b = bmp(128, 128); val c = Canvas(b)
        c.drawCircle(64f, 64f, 50f, paint(0x66FFFFFF, 16f).apply { maskFilter = BlurMaskFilter(6f, BlurMaskFilter.Blur.NORMAL) })
        c.drawCircle(64f, 64f, 50f, paint(0xFFFFFFFF.toInt(), 6f))
        return b
    }
    /** Pastille d'alerte : disque rouge cerclé de blanc, point d'exclamation dessiné (pas de police). */
    private fun texWarn(): Bitmap {
        val b = bmp(128, 128); val c = Canvas(b)
        c.drawCircle(64f, 67f, 56f, paint(0x55000000))
        c.drawCircle(64f, 64f, 56f, paint(0xFFFFFFFF.toInt()))
        c.drawCircle(64f, 64f, 47f, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = RadialGradient(54f, 48f, 60f, intArrayOf(0xFFFF7A5C.toInt(), 0xFFE5322D.toInt(), 0xFFB81822.toInt()), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP) })
        val w = paint(0xFFFFFFFF.toInt())
        c.drawRoundRect(RectF(55f, 30f, 73f, 76f), 9f, 9f, w); c.drawCircle(64f, 92f, 9.5f, w)
        return b
    }
    /** Nid d'abeilles sauvage suspendu : bandes de cire, trou d'entrée, attache. */
    private fun texHive(): Bitmap {
        val b = bmp(128, 128); val c = Canvas(b)
        c.drawLine(64f, 2f, 64f, 20f, paint(0xFF6B4422.toInt(), 7f))
        val widths = floatArrayOf(34f, 56f, 72f, 78f, 68f, 46f)
        val edge = paint(0xFF8A5510.toInt(), 3.5f)
        for (i in widths.indices) {
            val y = 22f + i * 16.5f; val wd = widths[i]
            val rc = RectF(64f - wd / 2f, y - 3f, 64f + wd / 2f, y + 22f)
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(rc.left, 0f, rc.right, 0f,
                intArrayOf(if (i % 2 == 0) 0xFFFFD45A.toInt() else 0xFFF5BC3C.toInt(), if (i % 2 == 0) 0xFFF2AE2B.toInt() else 0xFFE0981E.toInt(), 0xFFB9740F.toInt()), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP) }
            c.drawRoundRect(rc, 12f, 12f, fill); c.drawRoundRect(rc, 12f, 12f, edge)
        }
        c.drawOval(RectF(52f, 74f, 76f, 96f), paint(0xFF3B2206.toInt()))
        c.drawOval(RectF(36f, 34f, 50f, 70f), paint(0x55FFFFFF))
        return b
    }
    private fun texBee(): Bitmap {
        val b = bmp(64, 64); val c = Canvas(b)
        val wing = paint(0xD8FFFFFF.toInt()); val wingE = paint(0x805A7A9A.toInt(), 1.5f)
        c.drawOval(RectF(16f, 8f, 34f, 30f), wing); c.drawOval(RectF(16f, 8f, 34f, 30f), wingE)
        c.drawOval(RectF(30f, 6f, 48f, 30f), wing); c.drawOval(RectF(30f, 6f, 48f, 30f), wingE)
        val body = RectF(10f, 26f, 54f, 54f)
        c.drawOval(body, paint(0xFFFFCF33.toInt()))
        c.save(); c.clipPath(Path().apply { addOval(body, Path.Direction.CW) })
        c.drawRect(24f, 20f, 30f, 60f, paint(0xFF2B2118.toInt())); c.drawRect(36f, 20f, 42f, 60f, paint(0xFF2B2118.toInt()))
        c.drawRect(48f, 20f, 60f, 60f, paint(0xFF2B2118.toInt()))
        c.restore()
        c.drawOval(body, paint(0xFF2B2118.toInt(), 2.5f))
        c.drawCircle(18f, 36f, 2.6f, paint(0xFF2B2118.toInt()))
        return b
    }
    /** Dégradé d'opacité vertical (plein en bas de l'image, nul en haut) : ombres portées au sol. */
    private fun texGrad(): Bitmap {
        val b = bmp(8, 64); val c = Canvas(b)
        c.drawRect(0f, 0f, 8f, 64f, Paint().apply { shader = LinearGradient(0f, 64f, 0f, 0f, intArrayOf(0xFFFFFFFF.toInt(), 0x66FFFFFF, 0x00FFFFFF), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP) })
        return b
    }

    // ---- l'outil du joueur (curseur) : lames d'acier et poignées blanches (teintées à la couleur de l'outil), cernées d'encre
    private fun texBlade(): Bitmap {
        val b = bmp(64, 256); val c = Canvas(b)
        val p = Path().apply { moveTo(13f, 250f); lineTo(51f, 250f); lineTo(47f, 70f); quadTo(44f, 22f, 33f, 6f); quadTo(19f, 60f, 13f, 250f); close() }
        c.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(13f, 0f, 51f, 0f, intArrayOf(0xFFFAFCFE.toInt(), 0xFFDCE6EE.toInt(), 0xFFA9B8C6.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP) })
        c.drawLine(24f, 232f, 30f, 60f, paint(0xCCFFFFFF.toInt(), 4f))
        c.drawPath(p, paint(0xFF2B2440.toInt(), 6f))
        return b
    }
    private fun texGrip(): Bitmap {
        val b = bmp(64, 256); val c = Canvas(b)
        val ink = paint(0xFF2B2440.toInt(), 28f); val fill = paint(0xFFFFFFFF.toInt(), 17f)
        c.drawLine(32f, 240f, 32f, 104f, ink); c.drawCircle(32f, 54f, 30f, paint(0xFF2B2440.toInt(), 29f))
        c.drawLine(32f, 240f, 32f, 104f, fill); c.drawCircle(32f, 54f, 30f, paint(0xFFFFFFFF.toInt(), 18f))
        c.drawLine(27f, 232f, 27f, 118f, paint(0x66FFFFFF, 4f))
        return b
    }
    private fun texBar(): Bitmap {
        val b = bmp(64, 256); val c = Canvas(b)
        val p = Path().apply {
            moveTo(20f, 250f); var y = 250f
            while (y > 30f) { lineTo(8f, y - 9f); lineTo(20f, y - 18f); y -= 18f }
            quadTo(32f, 2f, 44f, y); y = y
            while (y < 250f) { lineTo(56f, y + 9f); lineTo(44f, y + 18f); y += 18f }
            close()
        }
        c.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(8f, 0f, 56f, 0f, intArrayOf(0xFFF4F8FB.toInt(), 0xFFCBD6E0.toInt(), 0xFF98A8B6.toInt()), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP) })
        c.drawLine(32f, 236f, 32f, 40f, paint(0x885E6E7C.toInt(), 5f))
        c.drawPath(p, paint(0xFF2B2440.toInt(), 5f))
        return b
    }
    private fun texBody(): Bitmap {
        val b = bmp(128, 128); val c = Canvas(b)
        val rc = RectF(10f, 14f, 118f, 114f)
        c.drawRoundRect(rc, 26f, 26f, paint(0xFFFFFFFF.toInt()))
        c.drawRoundRect(RectF(10f, 70f, 118f, 114f), 26f, 26f, paint(0x33000000))
        c.drawRoundRect(RectF(26f, 24f, 78f, 40f), 8f, 8f, paint(0x55FFFFFF))
        c.drawCircle(90f, 62f, 12f, paint(0xFF2B2440.toInt())); c.drawCircle(90f, 60f, 8f, paint(0xFFFFE08A.toInt()))
        c.drawRoundRect(rc, 26f, 26f, paint(0xFF2B2440.toInt(), 7f))
        return b
    }

    private fun hash(i: Int, j: Int, k: Int): Float {
        var h = i * 374761393 + j * 668265263 + k * 1274126177
        h = (h xor (h ushr 13)) * 1274126177; h = h xor (h ushr 16)
        return (h and 0xFFFF) / 65535f
    }
    /** Relief de la haie : coussins de buis (calottes sphériques sur une grille décalée), 0 = creux, 1 = sommet. */
    private fun bulge(x: Float, s: Float): Float {
        val c = 0.54f
        val gi = floor(x / c).toInt(); val gj = floor(s / c).toInt()
        var best = 0f
        for (i in gi - 1..gi + 1) for (j in gj - 1..gj + 1) {
            val ccx = (i + 0.5f + (hash(i, j, 1) - 0.5f) * 0.55f) * c; val ccy = (j + 0.5f + (hash(i, j, 2) - 0.5f) * 0.55f) * c
            val rad = c * (0.60f + 0.20f * hash(i, j, 3)); val amp = 0.66f + 0.34f * hash(i, j, 4)
            val d2 = ((x - ccx) * (x - ccx) + (s - ccy) * (s - ccy)) / (rad * rad)
            if (d2 < 1f) best = max(best, amp * sqrt(1f - d2))
        }
        return best
    }
    /** Mur de haie : champ de hauteur fin, sommet arrondi qui repart vers l'arrière ; la norme de la normale = occlusion. */
    private fun buildHedge(h: Float): GlMesh {
        val step = 0.105f; val rt = 0.55f; val flat = h - rt; val arc = rt * PI.toFloat() / 2f
        val s0 = -0.2f; val sMax = flat + arc + 0.7f
        val cols = (HEDGE_W / step).toInt(); val rows = ((sMax - s0) / step).toInt()
        val n = (cols + 1) * (rows + 1)
        val pos = FloatArray(n * 3); val ao = FloatArray(n)
        val depth = 0.44f
        for (j in 0..rows) for (i in 0..cols) {
            val x = -HEDGE_W / 2f + i * step; val s = s0 + j * step
            val y: Float; val zb: Float; val ny: Float; val nz: Float
            if (s <= flat) { y = s; zb = 0f; ny = 0f; nz = 1f }
            else if (s <= flat + arc) { val a = (s - flat) / rt; y = flat + rt * sin(a); zb = -rt * (1f - cos(a)); ny = sin(a); nz = cos(a) }
            else { y = h; zb = -rt - (s - flat - arc); ny = 1f; nz = 0f }
            val bu = (bulge(x, s) + 0.05f * sin(x * 9.3f + s * 2.1f) * sin(s * 8.1f - x * 1.7f)).coerceIn(0f, 1.05f)
            val d = depth * (bu - 1f)
            val k = j * (cols + 1) + i
            pos[k * 3] = x; pos[k * 3 + 1] = y + ny * d; pos[k * 3 + 2] = zb + nz * d
            ao[k] = (0.18f + 0.82f * bu.coerceIn(0f, 1f).pow(1.3f)).coerceIn(0.1f, 1f)
        }
        val nrm = FloatArray(n * 3)
        for (j in 0..rows) for (i in 0..cols) {
            val i0 = max(0, i - 1); val i1 = min(cols, i + 1); val j0 = max(0, j - 1); val j1 = min(rows, j + 1)
            val a = (j * (cols + 1) + i0) * 3; val b = (j * (cols + 1) + i1) * 3; val c = (j0 * (cols + 1) + i) * 3; val d = (j1 * (cols + 1) + i) * 3
            val ux = pos[b] - pos[a]; val uy = pos[b + 1] - pos[a + 1]; val uz = pos[b + 2] - pos[a + 2]
            val vx = pos[d] - pos[c]; val vy = pos[d + 1] - pos[c + 1]; val vz = pos[d + 2] - pos[c + 2]
            var nx = uy * vz - uz * vy; var ny = uz * vx - ux * vz; var nz = ux * vy - uy * vx
            val l = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-6f)
            val k = j * (cols + 1) + i
            nx = nx / l * ao[k]; ny = ny / l * ao[k]; nz = nz / l * ao[k]
            nrm[k * 3] = nx; nrm[k * 3 + 1] = ny; nrm[k * 3 + 2] = nz
        }
        val out = FloatArray(cols * rows * 6 * 8); var o = 0
        val tile = 1.45f
        fun put(i: Int, j: Int) {
            val k = j * (cols + 1) + i
            out[o++] = pos[k * 3]; out[o++] = pos[k * 3 + 1]; out[o++] = pos[k * 3 + 2]
            out[o++] = nrm[k * 3]; out[o++] = nrm[k * 3 + 1]; out[o++] = nrm[k * 3 + 2]
            out[o++] = (-HEDGE_W / 2f + i * step) / tile; out[o++] = -(s0 + j * step) / tile
        }
        for (j in 0 until rows) for (i in 0 until cols) { put(i, j); put(i + 1, j); put(i + 1, j + 1); put(i, j); put(i + 1, j + 1); put(i, j + 1) }
        return GlMesh(out)
    }

    // ---------------------------------------------------------------- évènements de jeu
    private fun ui(type: Float, wx: Float, wy: Float, wz: Float, value: Float) {
        val r = rr
        if (r != null && r.projectF(wx, wy, wz, scr)) g.rushUi.add(floatArrayOf(type, scr[0], scr[1], value))
        else g.rushUi.add(floatArrayOf(type, -1f, -1f, value))
    }

    /** Une pousse vient de sortir : froissement de feuilles à sa base. */
    fun onSpawn(b: Branch) {
        for (i in 0 until 4) emit(K_LEAF, b.a.x, b.a.y, 0.15f, (Random.nextFloat() - 0.5f) * 1.6f, 0.6f + Random.nextFloat() * 1.2f, 0.5f + Random.nextFloat() * 0.6f,
            0.7f + Random.nextFloat() * 0.4f, 0.13f + Random.nextFloat() * 0.06f, 0.75f, 1f, 0.7f)
        emit(K_PUFF, b.a.x, b.a.y, 0.12f, 0f, 0.1f, 0f, 0.35f, 0.5f, 0.85f, 1f, 0.75f)
    }

    /** Coup qui entame une grosse pousse sans la couper. */
    fun onChew(b: Branch) {
        b.hitT = g.elapsed
        val mx = (b.a.x + b.b.x) / 2f; val my = (b.a.y + b.b.y) / 2f; val mz = (b.a.z + b.b.z) / 2f
        emit(K_STAR, mx, my, mz + 0.1f, 0f, 0f, 0f, 0.2f, 0.7f, 1f, 1f, 0.85f)
        for (i in 0 until 6) emit(K_LEAF, mx, my, mz + 0.1f, (Random.nextFloat() - 0.5f) * 3f, 0.8f + Random.nextFloat() * 2f, 0.4f + Random.nextFloat(), 0.9f, 0.15f + Random.nextFloat() * 0.08f, 0.9f, 1f, 0.75f)
        ui(UI_AGAIN, b.b.x, b.b.y, b.b.z, 0f)
    }

    /** La pousse [b] est coupée en [t] (0..1 le long de sa partie sortie) ; [pts] = points marqués (négatif : nid). */
    fun onCut(b: Branch, t: Float, pts: Int, quick: Boolean) {
        val kx = b.a.x + (b.b.x - b.a.x) * t; val ky = b.a.y + (b.b.y - b.a.y) * t; val kz = b.a.z + (b.b.z - b.a.z) * t
        val kind = kindOf(b)
        spawnPiece(b, kx, ky, kz, b.b.x, b.b.y, b.b.z, kind, b.grow * (1f - t))
        // éclat blanc + onde au point de coupe, sève, feuilles qui volent
        emit(K_STAR, kx, ky, kz + 0.12f, 0f, 0f, 0f, 0.20f, if (b.big || b.gold) 1.15f else 0.85f, 1f, 1f, 0.9f)
        emit(K_RING, kx, ky, kz + 0.1f, 0f, 0f, 0f, 0.32f, 0.35f, 1f, 1f, 1f)
        val gold = kind == S_GOLD; val nest = kind == S_NEST
        val nLeaf = if (b.big) 16 else if (gold) 14 else 10
        for (i in 0 until nLeaf) {
            val a = Random.nextFloat() * 6.283f; val sp = 1.2f + Random.nextFloat() * 2.6f
            val lx = kx + (b.b.x - kx) * Random.nextFloat(); val ly = ky + (b.b.y - ky) * Random.nextFloat()
            if (gold) emit(K_LEAF, lx, ly, kz + 0.1f, cos(a) * sp, sin(a) * sp + 1.6f, 0.5f + Random.nextFloat(), 1.2f + Random.nextFloat() * 0.6f, 0.16f + Random.nextFloat() * 0.1f, 1.5f, 1.2f, 0.35f)
            else if (nest) emit(K_DOT, lx, ly, kz + 0.1f, cos(a) * sp, sin(a) * sp + 1.2f, 0.6f, 0.6f + Random.nextFloat() * 0.4f, 0.07f + Random.nextFloat() * 0.05f, 1f, 0.72f, 0.18f)
            else { val v = 0.85f + Random.nextFloat() * 0.3f
                emit(K_LEAF, lx, ly, kz + 0.1f, cos(a) * sp, sin(a) * sp + 1.6f, 0.5f + Random.nextFloat(), 1.3f + Random.nextFloat() * 0.9f, 0.15f + Random.nextFloat() * 0.11f, v, 1.05f, 0.62f * v) }
        }
        for (i in 0 until 5) emit(K_DOT, kx, ky, kz + 0.1f, (Random.nextFloat() - 0.5f) * 3.4f, 1f + Random.nextFloat() * 2.6f, 0.5f, 0.45f + Random.nextFloat() * 0.3f, 0.045f + Random.nextFloat() * 0.03f, 0.82f, 1f, 0.45f)
        if (b.flower) for (i in 0 until 6) emit(K_DOT, b.b.x, b.b.y, b.b.z + 0.1f, (Random.nextFloat() - 0.5f) * 3f, 1f + Random.nextFloat() * 2.4f, 0.5f, 0.9f, 0.08f, 1f, 0.72f, 0.86f)
        if (gold) for (i in 0 until 8) emit(K_STAR, b.b.x + (Random.nextFloat() - 0.5f) * 0.8f, b.b.y + (Random.nextFloat() - 0.5f) * 0.8f, b.b.z + 0.15f, 0f, 0.5f, 0f, 0.35f + Random.nextFloat() * 0.4f, 0.3f + Random.nextFloat() * 0.3f, 1f, 0.9f, 0.4f)
        if (nest) {
            for (i in 0 until 6) emit(K_BEE, b.b.x, b.b.y - 0.2f, b.b.z + 0.2f, (Random.nextFloat() - 0.5f) * 3.2f, 0.4f + Random.nextFloat() * 1.4f, 0.3f, 2.6f + Random.nextFloat(), 0.2f, 1f, 1f, 1f)
            flash = 1f
            ui(UI_NEST, b.b.x, b.b.y, b.b.z, pts.toFloat())
        } else ui(if (gold) UI_GOLD else if (quick) UI_FAST else UI_CUT, kx, ky, kz, pts.toFloat())
    }

    /** Pousse trop longue : elle fane et tombe (raté). */
    fun onMiss(b: Branch) {
        spawnPiece(b, b.a.x, b.a.y, b.a.z, b.b.x, b.b.y, b.b.z, S_WILT, 1f)
        for (i in 0 until 9) { val u = Random.nextFloat()
            emit(K_LEAF, b.a.x + (b.b.x - b.a.x) * u, b.a.y + (b.b.y - b.a.y) * u, 0.3f, (Random.nextFloat() - 0.5f) * 1.6f, Random.nextFloat() * 1.2f, 0.3f, 1.3f + Random.nextFloat() * 0.6f, 0.16f + Random.nextFloat() * 0.08f, 1.35f, 0.62f, 0.25f) }
        emit(K_RING, b.b.x, b.b.y, b.b.z + 0.1f, 0f, 0f, 0f, 0.4f, 0.4f, 1f, 0.3f, 0.25f)
        flash = 1f
        ui(UI_MISS, b.b.x, b.b.y, b.b.z, 0f)
    }

    /** Nid ou pousse dorée qui rentre dans la haie sans conséquence. */
    fun onExpire(b: Branch) {
        emit(K_PUFF, b.b.x, b.b.y, b.b.z + 0.1f, 0f, 0.2f, 0f, 0.4f, 0.7f, 1f, 1f, if (b.gold) 0.6f else 0.9f)
        for (i in 0 until 3) emit(K_LEAF, b.b.x, b.b.y, 0.3f, (Random.nextFloat() - 0.5f) * 1.4f, 0.4f + Random.nextFloat(), 0.3f, 0.9f, 0.13f, 0.8f, 1f, 0.7f)
    }

    fun onTimeUp() {
        ui(UI_END, 0f, hedgeH * 0.5f, 0.5f, 0f)
        for (i in 0 until 40) emit(K_LEAF, (Random.nextFloat() - 0.5f) * hw * 2f, hedgeH + Random.nextFloat() * 1.5f, 0.6f + Random.nextFloat(), (Random.nextFloat() - 0.5f) * 1.5f, -Random.nextFloat(), 0f,
            2.6f + Random.nextFloat() * 1.5f, 0.16f + Random.nextFloat() * 0.1f, 0.8f + Random.nextFloat() * 0.5f, 1f, 0.55f)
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
        if (flash > 0f) flash = max(0f, flash - dt * 2.2f)
        // feuilles qui tombent de temps en temps du haut de la haie : le décor vit même sans rien couper
        ambientCd -= dt
        if (ambientCd <= 0f) {
            ambientCd = 0.8f + Random.nextFloat() * 1.3f
            emit(K_LEAF, (Random.nextFloat() - 0.5f) * hw * 2.2f, hedgeH + 0.2f, 0.25f + Random.nextFloat() * 0.8f, (Random.nextFloat() - 0.5f) * 0.6f, -0.2f, 0f, 5f, 0.13f + Random.nextFloat() * 0.06f, 0.85f, 1f, 0.6f)
        }
        for (i in 0 until MAXP) {
            if (plife[i] <= 0f) continue
            plife[i] -= dt
            when (pk[i]) {
                K_LEAF -> {
                    if (py[i] > 0.05f) {
                        pvy[i] -= 3.4f * dt
                        val drag = 1f - min(1f, 1.5f * dt); pvx[i] *= drag; pvz[i] *= drag; if (pvy[i] < -1.3f) pvy[i] = -1.3f
                        px[i] += (pvx[i] + sin(pph[i] + plife[i] * 5.5f) * 0.55f) * dt; py[i] += pvy[i] * dt; pz[i] += pvz[i] * dt
                        prot[i] += protV[i] * dt
                        if (py[i] <= 0.05f) { py[i] = 0.05f; if (plife[i] > 1.4f) plife[i] = 1.4f }
                    }
                }
                K_DOT -> { pvy[i] -= 9f * dt; px[i] += pvx[i] * dt; py[i] += pvy[i] * dt; pz[i] += pvz[i] * dt; if (py[i] < 0.03f) { py[i] = 0.03f; pvx[i] = 0f; pvz[i] = 0f } }
                K_BEE -> {
                    px[i] += (pvx[i] + sin(pph[i] + plife[i] * 11f) * 1.6f) * dt; py[i] += (pvy[i] + cos(pph[i] * 2f + plife[i] * 13f) * 1.4f) * dt; pz[i] += pvz[i] * dt
                    pvx[i] *= 1f - min(1f, 0.8f * dt)
                }
                K_PUFF -> { py[i] += pvy[i] * dt; psize[i] += dt * 1.6f }
                K_RING -> psize[i] += dt * 4.2f
                else -> { py[i] += pvy[i] * dt }
            }
        }
        for (i in 0 until MAXPC) {
            if (cLife[i] <= 0f) continue
            cLife[i] -= dt
            if (cy[i] > 0.12f) {
                cvy[i] -= 9.5f * dt; cx[i] += cvx[i] * dt; cy[i] += cvy[i] * dt; cz[i] += cvz[i] * dt; cRot[i] += cRotV[i] * dt
                if (cy[i] <= 0.12f) { cy[i] = 0.12f; if (cLife[i] > 0.7f) cLife[i] = 0.7f
                    for (k in 0 until 3) emit(K_LEAF, cx[i], 0.2f, cz[i], (Random.nextFloat() - 0.5f) * 2f, 0.8f + Random.nextFloat(), 0f, 0.8f, 0.14f, 0.85f, 1f, 0.6f) }
            }
        }
    }

    // ---------------------------------------------------------------- rendu
    private fun quadC(r: GardenRenderer, x: Float, y: Float, z: Float, w: Float, h: Float, roll: Float) {
        // carte centrée en (x, y, z), tournée de [roll] autour de son centre (le décalage -0,5 est voulu : il est en unités de carte)
        r.identity(); r.translate(x, y, z); if (roll != 0f) r.rotate(roll, 0f, 0f, 1f); r.scale(w, h, 1f); r.translate(0f, -0.5f, 0f)
    }
    private fun elastic(t: Float): Float {
        if (t <= 0f) return 0f
        if (t >= 1f) return 1f
        return 1f - exp(-6f * t) * cos(t * 11f)
    }

    /** Arbre de fond dont la cime dépasse la haie de [over] mètres (mesurés dans le plan de la haie). */
    private fun tree(r: GardenRenderer, tex: String, x: Float, z: Float, over: Float, ratio: Float, shade: Float) {
        if (!r.hasTex(tex)) return
        val f = CAM_D / (CAM_D - z)
        val h = camEy + (hedgeH + over - camEy) / f
        r.billboardF(x, -0.2f, z, h * ratio, h + 0.2f); r.draw(r.card, tex, shade, shade, shade)
    }

    fun render(r: GardenRenderer) {
        rr = r
        layout(r.viewW.toFloat() / max(1, r.viewH))
        ensure(r)
        val time = g.elapsed
        r.eye.x = 0f; r.eye.y = camEy; r.eye.z = CAM_D
        r.target.x = 0f; r.target.y = camTy; r.target.z = 0f
        r.fov = camFov; r.fogStart = 9.5f; r.fogEnd = 46f
        r.fogColor[0] = 0.86f; r.fogColor[1] = 0.80f; r.fogColor[2] = 0.88f
        val sh = g.shake * 0.004f
        if (sh > 0f) { r.eye.x += (Random.nextFloat() - 0.5f) * sh; r.eye.y += (Random.nextFloat() - 0.5f) * sh }
        r.setCamera()
        r.drawSky()

        // ---- ciel : soleil et nuages, placés dans la bande de ciel visible puis repoussés très loin
        r.depthMask(false)
        val band = skyFrac * hVis
        val far = 22f
        val sunX = -hw * 0.46f; val sunY = hedgeH + band * 0.52f
        val sx = r.eye.x + (sunX - r.eye.x) * far; val sy = r.eye.y + (sunY - r.eye.y) * far; val sz = r.eye.z + (0f - r.eye.z) * far
        quadC(r, sx, sy, sz, 2.6f * far, 2.6f * far, 0f); r.draw(r.card, "gz_disc", 1f, 0.95f, 0.72f, a = 0.20f, fog = false, unlit = true)
        quadC(r, sx, sy, sz, 1.1f * far, 1.1f * far, 0f); r.draw(r.card, "gz_disc", 1f, 0.97f, 0.80f, a = 0.95f, fog = false, unlit = true)
        if (r.hasTex("gz_cloud")) for (i in 0 until 5) {
            val span = hw * 2f + 5f
            val u = ((time * 0.045f * (1f + i * 0.13f) + i * 0.37f) % 1f)
            val cxw = -span / 2f + u * span; val cyw = hedgeH + band * (0.35f + (i % 3) * 0.3f)
            val cw = 1.9f + (i % 2) * 0.9f
            quadC(r, r.eye.x + (cxw - r.eye.x) * far, r.eye.y + (cyw - r.eye.y) * far, r.eye.z * (1f - far), cw * far, cw * 0.6f * far, 0f)
            r.draw(r.card, "gz_cloud", 1f, 1f, 1f, a = 0.92f, fog = false, unlit = true)
        }
        r.depthMask(true)

        // ---- sol : pelouse, plate-bande de terre au pied de la haie
        r.identity(); r.translate(0f, 0f, 0f); r.scale(60f, 1f, 60f); r.draw(r.ground, "gz_grass", 1.02f, 1.05f, 0.92f, uvScale = 1.25f)
        r.identity(); r.translate(0f, 0.012f, -7.05f); r.scale(16f, 1f, 16f); r.draw(r.ground, "gz_soil", 0.92f, 0.86f, 0.80f, uvScale = 0.55f)

        // ---- arbres derrière la haie (trois plans, de plus en plus pris dans la brume)
        for (i in -2..2) tree(r, "gz_tree_a", i * 7.3f + 2.2f, -15f, band * (0.75f + 0.2f * ((i + 2) % 2)), 1.12f, 1f)
        for (i in -3..3) tree(r, "gz_tree_b", i * 3.9f + 1.4f, -8.5f, band * (0.95f - 0.25f * ((i + 3) % 3)), 0.27f, 0.92f)
        for (i in -3..3) tree(r, "gz_tree_a", i * 4.6f - 1.5f, -3.4f, band * (0.55f + 0.22f * ((i + 3) % 2)), 1.12f, 0.80f)

        // ---- la haie
        val hm = hedgeMesh
        if (hm != null) { r.identity(); r.drawFoliage(hm, "gz_hedge", 1.30f, 1.34f, 1.12f, 1f, time) }

        // ---- pied de haie : ombre de contact, bordure de pierres, massifs de fleurs, pots
        r.depthMask(false)
        r.identity(); r.translate(0f, 0.03f, 0.02f); r.rotate(90f, 1f, 0f, 0f); r.scale(HEDGE_W, 1.7f, 1f)
        r.draw(r.card, "rz_grad", 0f, 0.02f, 0.01f, a = 0.62f, unlit = true)
        r.depthMask(true)
        var k = 0
        var x = -HEDGE_W / 2f + 0.3f
        while (x < HEDGE_W / 2f) {
            val hsh = hash(k, 7, 5); val wS = 0.11f + hsh * 0.07f
            val tone = 0.50f + hash(k, 3, 9) * 0.22f
            r.identity(); r.translate(x, 0.02f, 1.0f + (hash(k, 1, 2) - 0.5f) * 0.07f); r.scale(wS, 0.055f + hsh * 0.03f, 0.085f + hsh * 0.03f)
            r.draw(r.sph, null, tone * 1.02f, tone * 0.96f, tone * 0.88f)
            x += wS * 1.85f + 0.03f; k++
        }
        if (r.hasTex("gz_flowerbed")) for (i in -4..4) {
            val fx = i * 2.05f + (if (i % 2 == 0) 0.25f else -0.15f)
            val fw = if (i % 2 == 0) 1.9f else 1.6f
            r.billboardF(fx, -0.02f, 0.5f, if (i % 2 == 0) fw else -fw, fw * 0.4f); r.draw(r.card, "gz_flowerbed", 1f, 1f, 1f)
        }

        // ---- pousses
        var dMax = 0f; var dX = 0f; var dY = 0f; var dZ = 0f
        val bs = g.branches
        // 1) ombres sur la haie (avant les pousses, sans écrire la profondeur)
        r.depthMask(false)
        for (i in 0 until bs.size) {
            val b = bs[i]
            if (!b.alive || b.grow < 0.05f) continue
            val mx = (b.a.x + b.b.x) / 2f; val my = (b.a.y + b.b.y) / 2f; val mz = (b.a.z + b.b.z) / 2f
            val len = sqrt((b.b.x - b.a.x) * (b.b.x - b.a.x) + (b.b.y - b.a.y) * (b.b.y - b.a.y))
            val sz = len * 0.75f + 0.34f
            quadC(r, mx - 0.09f - mz * 0.30f, my - 0.12f - mz * 0.45f, 0.05f, sz * 1.05f, sz, 0f)
            r.draw(r.card, "gz_disc", 0f, 0.03f, 0.02f, a = 0.36f * min(1f, b.grow * 3f), unlit = true)
            val d = dangerOf(b)
            if (d > 0.12f) {
                // alerte : deux ondes rouges qui s'élargissent autour de la pousse, de plus en plus vite
                var w2 = 0
                while (w2 < 2) {
                    val ph = (time * (1.2f + d * 1.6f) + b.seed + w2 * 0.5f) % 1f
                    val rs = sz * (0.45f + 1.25f * ph)
                    quadC(r, mx, my, 0.08f, rs, rs, 0f)
                    r.draw(r.card, "rz_ring", 1f, 0.30f, 0.20f, a = (0.30f + 0.55f * d) * (1f - ph), unlit = true, fog = false)
                    w2++
                }
            }
            if (b.gold) {
                val pulse = 0.5f + 0.5f * sin(time * 9f)
                quadC(r, b.b.x, b.b.y, 0.07f, 1.05f + 0.18f * pulse, 1.05f + 0.18f * pulse, 0f)
                r.draw(r.card, "gz_disc", 1f, 0.88f, 0.35f, a = 0.30f + 0.16f * pulse, unlit = true)
            }
            if (d > dMax) { dMax = d; dX = b.b.x; dY = b.b.y; dZ = b.b.z }
        }
        r.depthMask(true)
        // 2) tiges et feuilles
        for (i in 0 until bs.size) {
            val b = bs[i]
            val kind = kindOf(b)
            if (!b.alive) {
                // souche fraîchement coupée : elle rentre dans la haie en un instant
                val k2 = 1f - (b.full / 0.28f).coerceIn(0f, 1f)
                if (k2 <= 0.01f) continue
                val ex = b.a.x + (b.b.x - b.a.x) * k2; val ey = b.a.y + (b.b.y - b.a.y) * k2; val ez = b.a.z + (b.b.z - b.a.z) * k2
                drawShoot(r, b.a.x, b.a.y, b.a.z - 0.25f, ex, ey, ez, radOf(b), 1f, b.seed, kind, 0f, 9f, b.bendSign * k2, 1f, 0f, 0f, 0, 0f, 0f, b.leafKind, 9f)
                continue
            }
            if (b.grow < 0.03f) continue
            val d = dangerOf(b)
            drawShoot(r, b.a.x, b.a.y, b.a.z - 0.25f, b.b.x, b.b.y, b.b.z, radOf(b), b.grow, b.seed, kind, d, time - b.spawnT, b.bendSign, 1f,
                0.22f, if (b.big) 0.15f else 0.19f, if (b.big) 5 else 4, leafLenOf(b), 1f, b.leafKind, time - b.hitT)
            if (d > 0.2f) {
                // pastille « ! » qui rebondit au-dessus de la pointe
                val pop = elastic(((d - 0.2f) / 0.25f).coerceIn(0f, 1f))
                val bounce = abs(sin(time * 8f)) * 0.07f
                val s = (0.36f + 0.06f * sin(time * 16f)) * pop
                r.depthMask(false)
                quadC(r, b.b.x + 0.02f, min(b.b.y + 0.36f + bounce, hedgeH + skyFrac * hVis - 0.25f), b.b.z + 0.25f, s, s, sin(time * 12f) * 7f)
                r.draw(r.card, "rz_warn", 1f, 1f, 1f, unlit = true, fog = false)
                r.depthMask(true)
            }
        }
        g.rushDanger = dMax
        if (dMax > 0f && r.projectF(dX, dY, dZ, scr)) { g.rushDangerSx = scr[0]; g.rushDangerSy = scr[1] }

        // ---- morceaux coupés qui tombent en tournant
        for (i in 0 until MAXPC) {
            if (cLife[i] <= 0f) continue
            val a = cRot[i] * PI.toFloat() / 180f; val ca = cos(a); val sa = sin(a)
            val hx = chx[i] * ca - chy[i] * sa; val hy = chx[i] * sa + chy[i] * ca
            val wilt = cKind[i] == S_WILT
            drawShoot(r, cx[i] - hx, cy[i] - hy, cz[i] - chz[i], cx[i] + hx, cy[i] + hy, cz[i] + chz[i], cRad[i], 1f, cSeed[i], cKind[i], if (wilt) 1f else 0f, 9f, cBs[i],
                (cLife[i] / 0.35f).coerceIn(0f, 1f), 0.10f, 0.8f / cN[i], cN[i], cLeaf[i], 1f, cTint[i], 9f)
        }

        // ---- particules
        r.depthMask(false)
        for (i in 0 until MAXP) {
            if (plife[i] <= 0f) continue
            val k01 = plife[i] / plife0[i]
            when (pk[i]) {
                K_LEAF -> {
                    val flip = cos(plife[i] * 8f + pph[i])
                    val resting = py[i] <= 0.051f
                    quadC(r, px[i], py[i], pz[i], psize[i] * 0.5f * (if (resting) 1f else (0.25f + 0.75f * abs(flip))), if (resting) psize[i] * 0.45f else psize[i], prot[i])
                    val sh2 = if (flip > 0f || resting) 1f else 0.78f
                    r.draw(r.card, "rz_leaf", pr[i] * sh2, pgc[i] * sh2, pb[i] * sh2, a = (plife[i] / 0.4f).coerceIn(0f, 1f), unlit = true)
                }
                K_DOT -> { quadC(r, px[i], py[i], pz[i], psize[i], psize[i], 0f); r.draw(r.card, "gz_disc", pr[i], pgc[i], pb[i], a = (plife[i] / 0.25f).coerceIn(0f, 1f), unlit = true) }
                K_STAR -> { val s = psize[i] * (0.35f + 0.65f * (1f - k01)); quadC(r, px[i], py[i], pz[i], s, s, prot[i] * 0.2f + (1f - k01) * 50f)
                    r.draw(r.card, "rz_star", pr[i], pgc[i], pb[i], a = k01, unlit = true, fog = false) }
                K_RING -> { quadC(r, px[i], py[i], pz[i], psize[i], psize[i], 0f); r.draw(r.card, "rz_ring", pr[i], pgc[i], pb[i], a = k01 * k01, unlit = true, fog = false) }
                K_PUFF -> { quadC(r, px[i], py[i], pz[i], psize[i], psize[i], 0f); r.draw(r.card, "gz_disc", pr[i], pgc[i], pb[i], a = k01 * 0.45f, unlit = true) }
                K_BEE -> { val s = psize[i]; quadC(r, px[i], py[i], pz[i], if (pvx[i] > 0f) -s else s, s, sin(plife[i] * 30f) * 8f)
                    r.draw(r.card, "rz_bee", 1f, 1f, 1f, a = (plife[i] / 0.4f).coerceIn(0f, 1f), unlit = true) }
            }
        }
        r.depthMask(true)
        drawCursor(r)
    }

    /**
     * Dessine une pousse de (ax, ay, az) à (ex, ey, ez) : tige courbe effilée en [SEG] tronçons, feuilles alternées
     * qui apparaissent une à une ([slot0] + j × [slotStep] le long de la longueur finale), bouquet terminal.
     * [age] = secondes depuis la sortie (ressort), [danger] 0..1 (jaunit, rougit, tremble), [alpha] pour les morceaux qui s'effacent.
     */
    private fun drawShoot(r: GardenRenderer, ax: Float, ay: Float, az: Float, ex0: Float, ey0: Float, ez: Float, rad: Float, grow: Float, seed: Float, kind: Int,
                          danger: Float, age: Float, bendSign: Float, alpha: Float, slot0: Float, slotStep: Float, nSlots: Int, leafLen: Float, tipScale: Float, tintKind: Int, hitAge: Float) {
        val time = g.elapsed
        val dx0 = ex0 - ax; val dy0 = ey0 - ay
        val l2 = sqrt(dx0 * dx0 + dy0 * dy0)
        val len = sqrt(dx0 * dx0 + dy0 * dy0 + (ez - az) * (ez - az))
        if (len < 0.03f) return
        val pxn = if (l2 > 1e-4f) -dy0 / l2 else 1f; val pyn = if (l2 > 1e-4f) dx0 / l2 else 0f
        // ressort à la sortie + brise + tremblement d'alerte + secousse quand un coup l'entame
        val wob = (sin(age * 15f) * exp(-age * 3.0f) * 0.20f + sin(time * 2.1f + seed * 6.28f) * 0.028f +
                   sin(time * 47f + seed * 9f) * 0.035f * danger * danger + sin(hitAge * 34f) * exp(-hitAge * 5f) * 0.22f) * len
        val stretch = 1f + sin(age * 12f) * exp(-age * 4.2f) * 0.16f
        val ex = ax + dx0 * stretch + pxn * wob; val ey = ay + dy0 * stretch + pyn * wob
        val bend = 0.15f * len * bendSign
        val ccx = (ax + ex) / 2f + pxn * (bend + wob * 0.3f); val ccy = (ay + ey) / 2f + pyn * (bend + wob * 0.3f); val ccz = (az + ez) / 2f + 0.10f * len
        for (i in 0..SEG) {
            val t = i.toFloat() / SEG; val u = 1f - t
            qx[i] = u * u * ax + 2f * u * t * ccx + t * t * ex; qy[i] = u * u * ay + 2f * u * t * ccy + t * t * ey; qz[i] = u * u * az + 2f * u * t * ccz + t * t * ez
        }
        // --- couleurs selon l'état
        val wilt = kind == S_WILT
        var sr = 0.52f; var sg = 0.80f; var sb = 0.26f                 // tige
        var lr = 1.18f; var lg = 1.22f; var lb = 1.05f                 // feuilles (multiplie la texture)
        when (kind) {
            S_GOLD -> { sr = 1.25f; sg = 0.95f; sb = 0.22f; lr = 1.75f; lg = 1.30f; lb = 0.30f }
            S_BIG -> { sr = 0.36f; sg = 0.55f; sb = 0.20f; lr = 1.02f; lg = 1.14f; lb = 0.92f }
            S_NEST -> { sr = 1.5f; sg = 1.25f; sb = 1.0f; lr = 0.95f; lg = 1.05f; lb = 0.85f }
            else -> if (tintKind % 2 == 1) { lr = 1.08f; lg = 1.20f; lb = 0.90f }
        }
        if (danger > 0f && kind != S_GOLD && kind != S_NEST) {
            // vert tendre -> jaune -> orange-rouge (en deux temps : pas de passage par un brun terne)
            val d = if (wilt) 1f else danger
            val pulse = if (wilt) 0f else 0.12f * sin(time * 18f) * d
            if (d < 0.5f) { val k = d * 2f; lr += (1.80f - lr) * k; lg += (1.42f - lg) * k; lb += (0.30f - lb) * k }
            else { val k = (d - 0.5f) * 2f; lr = 1.80f + 0.25f * k + pulse; lg = 1.42f - 0.86f * k; lb = 0.30f - 0.10f * k }
            sr += (0.80f - sr) * d; sg += (0.36f - sg) * d; sb += (0.14f - sb) * d
            if (wilt) { lr = 1.15f; lg = 0.62f; lb = 0.25f; sr = 0.55f; sg = 0.36f; sb = 0.18f }
        }
        // --- tige
        val sm = stemMesh ?: return
        var rd = rad * (1f + sin(age * 13f) * exp(-age * 4f) * 0.35f)
        val barkTex = if (kind == S_NEST) "gz_bark" else null
        for (i in 0 until SEG) {
            r.segmentF(qx[i], qy[i], qz[i], qx[i + 1], qy[i + 1], qz[i + 1], rd)
            r.draw(sm, barkTex, sr, sg, sb, a = alpha)
            rd *= 0.80f
        }
        if (kind == S_NEST) { drawHive(r, ex, ey, ez, seed, alpha, grow); return }
        // --- feuilles le long de la tige
        val tremble = 4f + 15f * danger
        for (j in 0 until nSlots) {
            val ts = slot0 + j * slotStep
            if (grow <= ts) break
            val u = (ts / grow).coerceAtMost(0.96f)
            val f = u * SEG; val i0 = min(SEG - 1, f.toInt()); val fr = f - i0
            val lx = qx[i0] + (qx[i0 + 1] - qx[i0]) * fr; val ly = qy[i0] + (qy[i0 + 1] - qy[i0]) * fr; val lz = qz[i0] + (qz[i0 + 1] - qz[i0]) * fr
            val ang = Math.toDegrees(atan2((qy[i0 + 1] - qy[i0]).toDouble(), (qx[i0 + 1] - qx[i0]).toDouble())).toFloat()
            val pop = elastic((grow - ts) * 6.5f)
            // une paire de feuilles opposées par nœud ; celles du bas sont plus grandes
            var side = -1f
            while (side < 1.5f) {
                val ll = leafLen * (1f - 0.10f * j) * (if (side > 0f) 1f else 0.9f) * pop * (if (wilt) 0.85f else 1f)
                val roll = ang - 90f + side * (58f + (if (wilt) 55f else 0f)) + sin(time * (6f + seed * 4f) + j * 1.7f + side) * tremble
                r.identity(); r.translate(lx, ly, lz + 0.012f * (j + 1) + side * 0.004f); r.rotate(roll, 0f, 0f, 1f); r.rotate(side * 22f + sin(time * 3.1f + j) * 8f, 0f, 1f, 0f); r.scale(ll * 0.58f, ll, 1f)
                val v = 0.92f + 0.16f * hash(j, (seed * 97f).toInt(), if (side > 0f) 3 else 4)
                r.draw(r.card, "rz_leaf", lr * v, lg * v, lb * v, a = alpha)
                side += 2f
            }
        }
        // --- pointe : bouquet de jeunes feuilles, fleur ou étoile dorée
        val tipAng = Math.toDegrees(atan2((qy[SEG] - qy[SEG - 1]).toDouble(), (qx[SEG] - qx[SEG - 1]).toDouble())).toFloat()
        val tpop = elastic(grow * 4f) * tipScale
        val tl = leafLen * 0.78f * tpop
        for (j in -1..1) {
            val roll = tipAng - 90f + j * (34f + (if (wilt) 40f else 0f)) + sin(time * (7f + seed * 3f) + j * 2.1f) * tremble
            r.identity(); r.translate(ex, ey, ez + 0.02f + 0.01f * (j + 1)); r.rotate(roll, 0f, 0f, 1f); r.rotate(j * 24f, 0f, 1f, 0f); r.scale(tl * 0.56f, if (j == 0) tl * 1.12f else tl, 1f)
            r.draw(r.card, "rz_leaf", lr * 1.06f, lg * 1.06f, lb, a = alpha)
        }
        if (kind == S_FLOWER || kind == S_GOLD) {
            val fs = (if (kind == S_GOLD) 0.46f else 0.40f) * elastic((grow - 0.25f) * 3f) * (1f + 0.05f * sin(time * 5f + seed * 6f))
            if (fs > 0.01f) {
                r.depthMask(false)
                quadC(r, ex, ey + 0.02f, ez + 0.07f, fs, fs, sin(time * 2.3f + seed * 6f) * 12f + (if (kind == S_GOLD) time * 90f else 0f))
                if (kind == S_GOLD) r.draw(r.card, "rz_flower", 1.6f, 1.25f, 0.35f, a = alpha, unlit = true)
                else if (tintKind % 2 == 0) r.draw(r.card, "rz_flower", 1f, 0.80f, 0.92f, a = alpha, unlit = true)
                else r.draw(r.card, "rz_flower", 1f, 0.98f, 0.80f, a = alpha, unlit = true)
                if (kind == S_GOLD && alpha >= 1f) {
                    val tw = 0.5f + 0.5f * sin(time * 11f + seed * 5f)
                    quadC(r, ex + 0.22f * cos(time * 3f), ey + 0.22f * sin(time * 3f), ez + 0.09f, 0.26f * tw, 0.26f * tw, time * 60f)
                    r.draw(r.card, "rz_star", 1f, 0.95f, 0.6f, unlit = true, fog = false)
                    quadC(r, ex - 0.26f * cos(time * 2.2f + 1f), ey + 0.26f * sin(time * 2.2f + 1f), ez + 0.09f, 0.2f * (1f - tw), 0.2f * (1f - tw), -time * 50f)
                    r.draw(r.card, "rz_star", 1f, 0.95f, 0.6f, unlit = true, fog = false)
                }
                r.depthMask(true)
            }
        }
    }

    /** Nid d'abeilles suspendu au bout d'une branche, avec deux abeilles qui montent la garde. */
    private fun drawHive(r: GardenRenderer, x: Float, y: Float, z: Float, seed: Float, alpha: Float, grow: Float) {
        val time = g.elapsed
        val s = 0.62f * elastic(grow * 2.2f)
        if (s < 0.02f) return
        val swing = sin(time * 2.4f + seed * 6f) * 7f
        // le nid pend sous la pointe : carte ancrée par son sommet
        r.identity(); r.translate(x, y + 0.03f, z + 0.05f); r.rotate(swing, 0f, 0f, 1f); r.scale(s, s, 1f); r.translate(0f, -1f, 0f)
        r.draw(r.card, "rz_hive", 1f, 1f, 1f, a = alpha, unlit = true)
        if (alpha < 1f || grow < 0.5f) return
        r.depthMask(false)
        for (k in 0 until 2) {
            val a = time * (4.2f + k) + seed * 6f + k * 3.1f
            val bx = x + cos(a) * 0.36f; val by = y - 0.3f + sin(a * 1.3f) * 0.2f
            quadC(r, bx, by, z + 0.12f, if (sin(a) < 0f) -0.17f else 0.17f, 0.17f, sin(time * 30f) * 8f)
            r.draw(r.card, "rz_bee", 1f, 1f, 1f, unlit = true)
        }
        r.depthMask(true)
    }

    /** L'outil du joueur suit son doigt (à ~3 m devant la caméra) : cisaille ou outil à moteur dessinés, à la couleur de l'outil équipé. */
    private fun drawCursor(r: GardenRenderer) {
        if (g.fingerX < 0f) return
        r.unprojectF(g.fingerX, g.fingerY, un)
        val x = r.eye.x + un[0] * 3.2f; val y = r.eye.y + un[1] * 3.2f; val z = r.eye.z + un[2] * 3.2f
        val t = g.tool
        val s = (0.18f + t.tier * 0.05f) * 0.62f
        r.depthMask(false)
        if (!t.electric) {
            // les lames se referment quand le doigt glisse (coupe), s'ouvrent quand il s'arrête
            val open = if (g.fingerDown) 9f + 5f * sin(g.elapsed * 30f) else 24f
            var side = -1f
            while (side < 1.5f) {
                r.identity(); r.translate(x, y, z); r.rotate(side * open + 180f, 0f, 0f, 1f); r.scale(s * 0.62f, s * 2.0f, 1f)
                r.draw(r.card, "rz_grip", t.r, t.g, t.b, fog = false, unlit = true)
                side += 2f
            }
            side = -1f
            while (side < 1.5f) {
                r.identity(); r.translate(x, y, z); r.rotate(side * open, 0f, 0f, 1f); r.scale(side * s * 0.62f, s * 2.7f, 1f)
                r.draw(r.card, "rz_blade", 1f, 1f, 1f, fog = false, unlit = true)
                side += 2f
            }
            quadC(r, x, y, z, s * 0.34f, s * 0.34f, 0f); r.draw(r.card, "gz_disc", 0.17f, 0.14f, 0.25f, fog = false, unlit = true)
            quadC(r, x, y, z, s * 0.2f, s * 0.2f, 0f); r.draw(r.card, "gz_disc", 0.8f, 0.85f, 0.9f, fog = false, unlit = true)
        } else {
            val vib = if (g.fingerDown) sin(g.elapsed * 90f) * 0.012f else 0f
            r.identity(); r.translate(x + vib, y + s * 0.2f, z); r.scale(s * 0.75f, s * 3.0f, 1f)
            r.draw(r.card, "rz_bar", 1f, 1f, 1f, fog = false, unlit = true)
            quadC(r, x, y - s * 0.45f, z, s * 1.7f, s * 1.7f, 0f); r.draw(r.card, "rz_body", t.r, t.g, t.b, fog = false, unlit = true)
            if (t.tier >= 3) { r.identity(); r.translate(x, y + s * 1.6f, z); r.scale(s * 1.4f, s * 3.2f, s * 1.4f)
                r.draw(r.sph, null, if (t.tier == 5) 0.4f else 0.5f, 1f, if (t.tier == 5) 0.3f else 1f, a = if (g.fingerDown) 0.35f else 0.15f, fog = false, unlit = true) }
        }
        r.depthMask(true)
    }
}
