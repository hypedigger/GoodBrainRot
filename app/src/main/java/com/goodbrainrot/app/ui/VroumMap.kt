package com.goodbrainrot.app.ui

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Paint
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// ===========================================================================
// Vroum — LA CARTE DU MONDE du Championnat : cinq îles de papier découpé coloriées au crayon, une par coupe, plantées des
// décors de leurs quatre circuits comme un livre animé. Une route les relie ; ses ampoules s'allument avec les étoiles
// gagnées. Le bolide de l'enfant roule d'une île à l'autre, la caméra le suit. Tout est dessiné par le code : seuls les
// petits décors viennent des circuits.
// Unités : la carte fait 800 × 620 ; les îles sont peintes une fois en mémoire, le reste s'anime par-dessus.
// ===========================================================================

/** Un décor planté sur une île : sprite, position (depuis le centre, pied du sprite), largeur ; [air] : il flotte. */
private class VMark(val key: String, val x: Float, val y: Float, val w: Float, val air: Boolean = false) { var art = -1 }
/** Une île : centre, couleurs des terres de ses quatre circuits, décors. */
private class VIsle(val cx: Float, val cy: Float, val seed: Int, val lands: IntArray, marks: List<VMark>) { val marks = marks.sortedBy { it.y } }      // (du fond vers l'avant)

private val ISLES = listOf(
    VIsle(160f, 430f, 11, intArrayOf(0x6CB85C, 0x3F7F62, 0xE8C95A, 0xF6E0A6), listOf(
        VMark("tree1", -80f, -30f, 56f), VMark("tree2", -48f, -58f, 46f), VMark("owl_tree", -104f, 14f, 50f), VMark("fm_mill", 34f, -62f, 48f), VMark("fm_barn", 84f, -26f, 60f),
        VMark("fm_hay", 48f, -8f, 28f), VMark("bc_palm", 92f, 52f, 50f), VMark("bc_umbrella", 56f, 80f, 38f), VMark("tree3", -66f, 66f, 42f), VMark("bc_castle", 8f, 92f, 34f))),
    VIsle(444f, 470f, 23, intArrayOf(0xF0BC74, 0x55A552, 0xA9C458, 0x7B4642), listOf(
        VMark("ds_mesa", -78f, -36f, 66f), VMark("ds_cactus", -108f, 18f, 32f), VMark("dn_volcano", -16f, -66f, 58f), VMark("vol_crystal", 66f, -44f, 42f), VMark("jg_tree", 98f, 34f, 58f),
        VMark("jg_pillar", 62f, 74f, 24f), VMark("dn_arch", -66f, 74f, 44f), VMark("dn_fern", -22f, 88f, 44f), VMark("ds_wheel", -76f, 36f, 26f))),
    VIsle(652f, 250f, 37, intArrayOf(0xF6FAFF, 0xBFE6F8, 0xD6DAFF, 0xFFC8DE), listOf(
        VMark("sn_cabin", -78f, -34f, 60f), VMark("sn_pine", -104f, 16f, 44f), VMark("sn_pine", -32f, -60f, 46f), VMark("ic_igloo", 32f, -52f, 54f), VMark("ic_berg", 88f, -26f, 46f),
        VMark("cd_lolli", 98f, 44f, 34f), VMark("cd_house", 56f, 80f, 46f), VMark("cd_tree", 8f, 92f, 36f), VMark("sk_balloon", -72f, 58f, 44f, air = true))),
    VIsle(376f, 176f, 41, intArrayOf(0xC6CBD6, 0x7C6BB8, 0x4A3C8C, 0xE6BE72), listOf(
        VMark("ct_bld", -84f, -24f, 48f), VMark("ct_shop", -92f, 34f, 42f), VMark("tk_torii", -32f, -56f, 52f), VMark("tk_bld3", 18f, -64f, 34f), VMark("cy_tower", 62f, -44f, 34f),
        VMark("cy_palm", 100f, -4f, 34f), VMark("cy_dish", 104f, 44f, 22f), VMark("wk_crane", 64f, 76f, 44f), VMark("tk_bld2", -40f, 80f, 48f), VMark("wk_cones", 18f, 90f, 32f))),
    VIsle(118f, 168f, 59, intArrayOf(0x66CBD2, 0x6A589A, 0x463C86, 0x78C865), listOf(
        VMark("hw_house", -70f, -34f, 52f), VMark("hw_tree", -104f, 16f, 42f), VMark("sp_rocket", 6f, -60f, 44f), VMark("sp_antenna", 52f, -46f, 32f), VMark("sp_planet", 96f, -62f, 48f, air = true),
        VMark("gp_stand", 90f, 30f, 60f), VMark("gp_flag", 68f, 74f, 32f), VMark("oc_coral", -74f, 74f, 38f), VMark("oc_anchor", -30f, 90f, 32f))),
)
private val ISLE_ORDER = ISLES.indices.sortedBy { ISLES[it].cy }
private val MARK_KEYS: List<String> = ISLES.flatMap { i -> i.marks.map { it.key } }.distinct().also { k -> for (i in ISLES) for (m in i.marks) m.art = k.indexOf(m.key) }
internal fun vroumMapSprites(): List<String> = MARK_KEYS.map { "vr_$it" }

/** La route : quatre tronçons (courbes de Bézier) d'arrêt en arrêt, échantillonnés une fois pour toutes. */
private object VWay {
    const val STOP = 34f                    // l'arrêt est un peu devant le trophée
    private val ctrl = arrayOf(floatArrayOf(216f, 540f, 330f, 420f), floatArrayOf(560f, 560f, 700f, 420f), floatArrayOf(560f, 330f, 500f, 130f), floatArrayOf(280f, 270f, 200f, 130f))
    private const val N = 40
    val x = FloatArray(4 * N + 1); val y = FloatArray(4 * N + 1); val len = FloatArray(4 * N + 1)
    val stop = FloatArray(5)                // abscisse de chaque arrêt
    val total: Float get() = len[len.size - 1]
    val leg = Array(4) { Path() }
    init {
        for (l in 0..3) {
            val a = ISLES[l]; val b = ISLES[l + 1]; val c = ctrl[l]
            for (i in 0..N) {
                val t = i / N.toFloat(); val u = 1f - t; val k = l * N + i
                x[k] = u * u * u * a.cx + 3 * u * u * t * c[0] + 3 * u * t * t * c[2] + t * t * t * b.cx
                y[k] = u * u * u * (a.cy + STOP) + 3 * u * u * t * c[1] + 3 * u * t * t * c[3] + t * t * t * (b.cy + STOP)
                if (i == 0) leg[l].moveTo(x[k], y[k]) else leg[l].lineTo(x[k], y[k])
            }
        }
        for (i in 1 until x.size) len[i] = len[i - 1] + hypot(x[i] - x[i - 1], y[i] - y[i - 1])
        for (s in 0..4) stop[s] = len[s * N]
    }
    /** position et direction à l'abscisse [d] : (x, y, dx, dy) */
    fun at(d: Float, out: FloatArray) {
        var lo = 0; var hi = len.size - 1; val q = d.coerceIn(0f, total)
        while (hi - lo > 1) { val m = (lo + hi) / 2; if (len[m] <= q) lo = m else hi = m }
        val seg = (len[hi] - len[lo]).coerceAtLeast(1e-3f); val k = (q - len[lo]) / seg
        out[0] = x[lo] + (x[hi] - x[lo]) * k; out[1] = y[lo] + (y[hi] - y[lo]) * k; out[2] = (x[hi] - x[lo]) / seg; out[3] = (y[hi] - y[lo]) / seg
    }
}

/** Les images de la carte, peintes une fois hors du fil principal ; elles restent prêtes tant que le jeu est ouvert. */
internal class VMapArt(private val scope: kotlinx.coroutines.CoroutineScope, private val warmMarks: () -> Unit) {
    val isles = mutableStateListOf<ImageBitmap?>(null, null, null, null, null)
    var cloud by mutableStateOf<ImageBitmap?>(null); private set
    var tile by mutableStateOf<ImageBitmap?>(null); private set
    private var asked = false
    /** À appeler dès le garage du Championnat : la carte est prête quand on y arrive. L'île [first] d'abord. */
    fun paint(first: Int) {
        if (asked) return
        asked = true; warmMarks()
        scope.launch { tile = withContext(ArtDecoder) { VIsleArt.seaTile() }; cloud = withContext(ArtDecoder) { VIsleArt.cloud() } }
        for (i in listOf(first) + (0..4).filter { it != first }) scope.launch { isles[i] = withContext(ArtDecoder) { VIsleArt.island(ISLES[i]) } }
    }
}

/** Ce que la carte a déjà montré : au retour d'une coupe, les nouvelles ampoules s'allument sous les yeux de l'enfant. */
private object VMapMemory { var lit: FloatArray? = null; var child = "" }

// ------------------------------------------------------------------------------------------------- peinture des îles

private object VIsleArt {
    const val W = 330f; const val H = 300f          // cadre d'une île, en unités de carte
    const val K = 2.3f                              // pixels par unité
    const val R = 122f

    /** contour découpé aux ciseaux, centré en (0, 0) */
    fun radius(a: Float, seed: Int): Float = 1f + 0.055f * sin(3f * a + seed) + 0.045f * sin(5f * a + seed * 1.7f) + 0.022f * sin(11f * a + seed * 2.3f)
    fun outline(seed: Int, r: Float): Path = Path().apply { for (i in 0 until 90) { val a = i * 2f * PI.toFloat() / 90f; val q = r * radius(a, seed); if (i == 0) moveTo(cos(a) * q, sin(a) * q * 0.9f) else lineTo(cos(a) * q, sin(a) * q * 0.9f) }; close() }

    private fun shape(seed: Int, r: Float, ox: Float = 0f, oy: Float = 0f) = android.graphics.Path().apply {
        for (i in 0 until 180) { val a = i * 2f * PI.toFloat() / 180f; val q = r * radius(a, seed) * K; val px = (W / 2f + ox) * K + cos(a) * q; val py = (H / 2f + oy) * K + sin(a) * q * 0.9f; if (i == 0) moveTo(px, py) else lineTo(px, py) }; close() }
    private fun mixTo(c: Int, d: Int, k: Float): Int { fun ch(s: Int): Int { val a = (c shr s) and 255; val b = (d shr s) and 255; return (a + (b - a) * k).toInt().coerceIn(0, 255) }; return (255 shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0) }

    /** grain de crayon gras, répété : traits en biais, 0..1 */
    private const val G = 256
    private val grain: FloatArray by lazy {
        val r = java.util.Random(5); val a = FloatArray(G * G)
        val row = FloatArray(G * 2) { r.nextFloat() }
        for (y in 0 until G) for (x in 0 until G) {
            // (des bandes obliques d'épaisseur inégale, brouillées par un bruit fin : la cire accroche les creux du papier)
            val d = (x + y) % G; val s = 0.55f * row[d] + 0.45f * row[(d + 1) % G]
            a[y * G + x] = 0.55f * s + 0.45f * r.nextFloat()
        }
        a
    }
    private fun wax(b: Bitmap, strength: Float, paper: Float) {
        val w = b.width; val px = IntArray(w)
        for (y in 0 until b.height) {
            b.getPixels(px, 0, w, 0, y, w, 1)
            for (x in 0 until w) {
                val c = px[x]; if ((c ushr 24) < 200) continue
                val n = grain[(y and 255) * G + (x and 255)]
                var k = 1f + strength * (n - 0.5f); if (k < 0f) k = 0f
                var r = ((c shr 16) and 255) * k; var g = ((c shr 8) and 255) * k; var bl = (c and 255) * k
                if (n > 0.80f) { val p = paper * (n - 0.80f) * 5f; r += (255 - r) * p; g += (252 - g) * p; bl += (240 - bl) * p }
                px[x] = (c and 0xFF000000.toInt()) or (min(255f, r).toInt() shl 16) or (min(255f, g).toInt() shl 8) or min(255f, bl).toInt()
            }
            b.setPixels(px, 0, w, 0, y, w, 1)
        }
    }

    fun island(isle: VIsle): ImageBitmap {
        val b = Bitmap.createBitmap((W * K).toInt(), (H * K).toInt(), Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG); val r = java.util.Random(isle.seed * 31L)
        // eau peu profonde tout autour, puis l'ombre de l'île sur l'eau
        p.color = 0x55D8FBFF; p.maskFilter = BlurMaskFilter(7f * K, BlurMaskFilter.Blur.NORMAL); c.drawPath(shape(isle.seed, R * 1.10f), p)
        p.color = 0x66123C66; p.maskFilter = BlurMaskFilter(5f * K, BlurMaskFilter.Blur.NORMAL); c.drawPath(shape(isle.seed, R * 1.01f, 3f, 13f), p)
        p.maskFilter = null
        // tranche du carton : deux épaisseurs, puis le liseré de papier blanc
        val body = mixTo(isle.lands[0], 0x5A3C2C, 0.55f)
        p.color = mixTo(body, 0x2A1A18, 0.25f); c.drawPath(shape(isle.seed, R, 0f, 9f), p)
        p.color = body; c.drawPath(shape(isle.seed, R, 0f, 5.5f), p)
        p.color = 0xFFFFFBF0.toInt(); c.drawPath(shape(isle.seed, R), p)
        val land = shape(isle.seed, R * 0.955f)
        c.save(); c.clipPath(land)
        // les terres des quatre circuits : haut gauche, haut droit, bas droit, bas gauche (les bords se chevauchent à la main)
        val order = intArrayOf(0, 1, 2, 3)
        p.color = mixTo(isle.lands[0], isle.lands[0], 0f); c.drawPaint(p)
        val dirs = floatArrayOf(-0.82f, -0.30f, 0.05f, -0.92f, 0.90f, -0.18f, 0.35f, 0.92f)
        val cols = when (isle.seed) { 11 -> intArrayOf(0, 1, 2, 3); else -> order }
        for (z in 1..3) {
            val ox = dirs[z * 2] * R * 0.78f; val oy = dirs[z * 2 + 1] * R * 0.66f
            val zone = shape(isle.seed * 7 + z, R * (0.66f + 0.05f * z), ox, oy)
            val col = isle.lands[cols[z]]
            p.style = Paint.Style.FILL; p.color = mixTo(col, col, 0f); c.drawPath(zone, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = 2.2f * K; p.color = (mixTo(col, 0x2A2440, 0.45f) and 0xFFFFFF) or 0x55000000; c.drawPath(zone, p)
            hatch(c, zone, p, col, r)
        }
        hatch(c, land, p, isle.lands[0], r, light = true)
        // bord intérieur plus foncé : le crayon a appuyé le long du contour
        p.style = Paint.Style.STROKE; p.strokeWidth = 7f * K; p.color = 0x24301830; c.drawPath(land, p)
        // la place du village : un rond de terre claire au pied du trophée, où s'arrête le bolide
        p.style = Paint.Style.FILL; p.color = 0x40301830; c.drawOval(oval(0f, 21f, 47f, 27f), p)
        p.color = 0xFFF3E3BE.toInt(); c.drawOval(oval(0f, 18f, 46f, 26f), p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 2.4f * K; p.color = 0xFFD9BE8A.toInt(); c.drawOval(oval(0f, 18f, 41f, 22f), p)
        c.restore()
        p.style = Paint.Style.FILL
        wax(b, 0.26f, 0.42f)
        return b.asImageBitmap().also { it.prepareToDraw() }
    }
    private fun oval(x: Float, y: Float, rx: Float, ry: Float) = android.graphics.RectF((W / 2f + x - rx) * K, (H / 2f + y - ry) * K, (W / 2f + x + rx) * K, (H / 2f + y + ry) * K)
    /** coups de crayon : traits courts, un peu de biais, plus clairs ou plus foncés que la couleur de fond */
    private fun hatch(c: android.graphics.Canvas, clip: android.graphics.Path, p: Paint, col: Int, r: java.util.Random, light: Boolean = false) {
        c.save(); c.clipPath(clip); p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
        for (i in 0 until (if (light) 60 else 110)) {
            val x = r.nextFloat() * W * K; val y = r.nextFloat() * H * K; val l = (9f + 16f * r.nextFloat()) * K; val a = -0.75f + 0.35f * (r.nextFloat() - 0.5f)
            p.strokeWidth = (1.8f + 2.6f * r.nextFloat()) * K
            p.color = (mixTo(col, if (light || r.nextBoolean()) 0xFFFFFF else 0x2A2440, 0.35f) and 0xFFFFFF) or ((if (light) 26 else 44) shl 24)
            c.drawLine(x, y, x + cos(a) * l, y + sin(a) * l, p)
        }
        p.strokeCap = Paint.Cap.BUTT; c.restore()
    }

    fun cloud(): ImageBitmap {
        val w = 420; val h = 190; val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val puffs = arrayOf(floatArrayOf(95f, 112f, 48f), floatArrayOf(165f, 82f, 62f), floatArrayOf(245f, 78f, 56f), floatArrayOf(318f, 112f, 46f), floatArrayOf(205f, 122f, 48f))
        val path = android.graphics.Path(); for (q in puffs) path.op(android.graphics.Path().apply { addCircle(q[0], q[1], q[2], android.graphics.Path.Direction.CW) }, android.graphics.Path.Op.UNION)
        path.op(android.graphics.Path().apply { addRoundRect(60f, 100f, 352f, 158f, 28f, 28f, android.graphics.Path.Direction.CW) }, android.graphics.Path.Op.UNION)
        p.color = 0xFFDDE9F6.toInt(); c.save(); c.translate(3f, 9f); c.drawPath(path, p); c.restore()
        p.color = 0xFFFFFFFF.toInt(); c.drawPath(path, p)
        wax(b, 0.10f, 0f)
        return b.asImageBitmap().also { it.prepareToDraw() }
    }
    /** Lueur d'une ampoule. */
    fun glow(): ImageBitmap {
        val n = 48; val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = android.graphics.RadialGradient(n / 2f, n / 2f, n / 2f, 0xFFFFD45A.toInt(), 0x00FFD45A, android.graphics.Shader.TileMode.CLAMP) }
        android.graphics.Canvas(b).drawCircle(n / 2f, n / 2f, n / 2f, p); return b.asImageBitmap()
    }
    /** Tuile translucide de coups de crayon pour la mer. */
    fun seaTile(): ImageBitmap {
        val b = Bitmap.createBitmap(G, G, Bitmap.Config.ARGB_8888); val px = IntArray(G * G)
        for (i in px.indices) { val n = grain[i]; val a = if (n > 0.62f) ((n - 0.62f) * 200f).toInt() else 0; val d = if (n < 0.30f) ((0.30f - n) * 130f).toInt() else 0; px[i] = if (a > 0) (a.coerceAtMost(70) shl 24) or 0xFFFFFF else (d shl 24) or 0x0B4C86 }
        b.setPixels(px, 0, G, 0, 0, G, G); return b.asImageBitmap()
    }
}

// ------------------------------------------------------------------------------------------------- la carte vivante

/**
 * La carte, en fond d'écran. [focus] : partie de l'écran laissée libre par les panneaux (px, repère de la racine) ; la
 * caméra y cadre l'île choisie. [stars] : note (0..3) de chaque coupe pour la difficulté affichée ; [best] : la meilleure,
 * toutes difficultés confondues (elle allume la route, qui ne s'éteint donc jamais).
 */
@Composable
internal fun VroumWorldMap(spr: VSprites, vehicle: Int, paint: ColorFilter?, selected: Int, stars: IntArray, best: IntArray, focus: Rect, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val art = spr.map; val isles = art.isles; val cloud = art.cloud; val tile = art.tile
    LaunchedEffect(Unit) {
        art.paint(selected); spr.vehicles.warm(vehicle)
    }
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { var last = 0L; while (true) withFrameNanos { n -> if (last != 0L) time += ((n - last) / 1e9f).coerceIn(0f, 0.1f); last = n } }
    // arrivée : on voit d'abord toute la carte, puis la caméra descend vers l'île
    val zoom = remember { Animatable(0f) }
    LaunchedEffect(Unit) { zoom.animateTo(1f, tween(1500, delayMillis = 350, easing = FastOutSlowInEasing)) }
    val pos = remember { Animatable(VWay.stop[selected]) }
    LaunchedEffect(selected) {
        val d = abs(VWay.stop[selected] - pos.value)
        if (d > 0.5f) pos.animateTo(VWay.stop[selected], tween((420 + d * 2.1f).toInt().coerceAtMost(2300), easing = CubicBezierEasing(0.45f, 0.05f, 0.3f, 1f)))
    }
    // livre animé : les décors de l'île choisie se dressent d'un petit bond
    val pop = remember { List(5) { Animatable(0f) } }
    LaunchedEffect(selected) { for (i in 0..4) launch { pop[i].animateTo(if (i == selected) 1f else 0f, spring(dampingRatio = 0.42f, stiffness = 130f)) } }
    // ampoules : 0..3 par tronçon, on repart de ce que la carte montrait la dernière fois
    val child = com.goodbrainrot.app.data.Profiles.current().id
    val lit = remember { List(4) { l -> Animatable(VMapMemory.lit?.takeIf { VMapMemory.child == child }?.get(l) ?: best[l].toFloat()) } }
    LaunchedEffect(best.toList()) {
        VMapMemory.child = child; VMapMemory.lit = FloatArray(4) { best[it].toFloat() }
        for (l in 0..3) launch { if (lit[l].value != best[l].toFloat()) { kotlinx.coroutines.delay(1700); lit[l].animateTo(best[l].toFloat(), tween(1600)) } }
    }
    val fades = remember { List(5) { Animatable(if (isles[it] != null) 1f else 0f) } }
    for (i in 0..4) LaunchedEffect(isles[i] != null) { if (isles[i] != null) fades[i].animateTo(1f, tween(320)) }

    var origin by remember { mutableStateOf(Offset.Zero) }
    val cam = remember { FloatArray(3) }                       // échelle, centre x, centre y de la dernière image dessinée
    val pick by rememberUpdatedState(onSelect); val sel by rememberUpdatedState(selected); val area by rememberUpdatedState(focus)
    val outlines = remember { ISLES.map { VIsleArt.outline(it.seed, VIsleArt.R) } }
    val at = remember { FloatArray(4) }
    val dim = remember { ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.12f) }) }
    val puff = remember { FloatArray(4) }
    val glow = remember { VIsleArt.glow() }

    Canvas(modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }
        .pointerInput(Unit) {
            detectTapGestures { p ->
                val s = cam[0]; if (s <= 0f) return@detectTapGestures
                val fx = area.center.x - origin.x; val fy = area.center.y - origin.y
                val wx = cam[1] + (p.x - fx) / s; val wy = cam[2] + (p.y - fy) / s
                val i = ISLES.indices.minByOrNull { hypot(ISLES[it].cx - wx, ISLES[it].cy - wy) } ?: return@detectTapGestures
                if (hypot(ISLES[i].cx - wx, ISLES[i].cy - wy) < 150f && i != sel) pick(i)
            }
        }
        .pointerInput(Unit) {
            var acc = 0f; var done = false
            detectHorizontalDragGestures(onDragStart = { acc = 0f; done = false }) { ch, dx ->
                ch.consume(); acc += dx
                if (!done && abs(acc) > size.width * 0.07f) { done = true; val n = sel + (if (acc < 0) 1 else -1); if (n in ISLES.indices) pick(n) }
            }
        }) {
        val t = time
        if (focus.width < 1f || focus.height < 1f) return@Canvas
        val fw = focus.width; val fh = focus.height; val fx = focus.center.x - origin.x; val fy = focus.center.y - origin.y
        // ---- caméra
        VWay.at(pos.value, at)
        val whole = min(fw / 820f, fh / 640f)
        val near = min(min(fw / 330f, fh / 290f), max(fw / 820f, fh / 640f) * 1.6f).coerceAtLeast(whole)
        val moving = (abs(VWay.stop[selected] - pos.value) / 220f).coerceIn(0f, 1f)
        val z = zoom.value
        val s = (whole + (near - whole) * z) * (1f - 0.16f * moving * z)
        val cx = 395f + (at[0] - 395f) * z; val cy = 310f + (at[1] - VWay.STOP - 4f - 310f) * z
        cam[0] = s; cam[1] = cx; cam[2] = cy
        // ---- la mer : dégradé, coups de crayon qui glissent avec la carte
        drawRect(Brush.verticalGradient(listOf(Color(0xFF6FD0E6), Color(0xFF45ACD8), Color(0xFF2F83C2))))
        tile?.let { im ->
            val k = 1.6f * density / 2f
            withTransform({ translate(-cx * s * 0.96f % (256f * k), -cy * s * 0.96f % (256f * k)); scale(k, k, Offset.Zero) }) {
                drawRect(ShaderBrush(ImageShader(im, TileMode.Repeated, TileMode.Repeated)), Offset(-256f, -256f), Size(size.width / k + 768f, size.height / k + 768f))
            }
        }
        withTransform({ translate(fx, fy); scale(s, s, Offset.Zero); translate(-cx, -cy) }) {
            waves(t, cx, cy, size.width / s, size.height / s)
            // ---- écume, îles
            for (i in ISLES.indices) { val isle = ISLES[i]; val f = fades[i].value; if (f <= 0f) continue
                translate(isle.cx, isle.cy) {
                    for (k in 0..1) { val u = (t * 0.22f + k * 0.5f + i * 0.13f) % 1f
                        scale(1.02f + 0.13f * u, 1.02f + 0.13f * u, Offset.Zero) { drawPath(outlines[i], Color.White, alpha = 0.55f * f * (1f - u) * min(1f, u * 5f), style = Stroke(2.2f, join = StrokeJoin.Round)) } }
                }
            }
            roadShadow(fades)
            for (i in ISLES.indices) isles[i]?.let { im ->
                val isle = ISLES[i]
                drawImage(im, dstOffset = IntOffset((isle.cx - VIsleArt.W / 2f).toInt(), (isle.cy - VIsleArt.H / 2f).toInt()), dstSize = IntSize(VIsleArt.W.toInt(), VIsleArt.H.toInt()), alpha = fades[i].value)
            }
            road(fades)
            bulbs(lit.map { it.value }, fades, t, glow)
            // ---- tout ce qui est debout, du fond vers l'avant : décors, trophées, bolide
            for (i in ISLE_ORDER) {
                val isle = ISLES[i]; val f = fades[i].value; if (f <= 0f) continue
                val onThis = i == nearest(at)
                var carDone = !onThis
                val carY = at[1]
                var cupDone = false
                for (m in isle.marks) {
                    if (!cupDone && m.y > 6f) { cupDone = true; trophy(spr, i, stars[i], pop[i].value, t, f, dim) }
                    if (!carDone && isle.cy + m.y > carY) { carDone = true; car(spr, vehicle, paint, at, pos.velocity, t, puff) }
                    mark(spr, isle, m, pop[i].value, t, f)
                }
                if (!cupDone) trophy(spr, i, stars[i], pop[i].value, t, f, dim)
                if (!carDone) car(spr, vehicle, paint, at, pos.velocity, t, puff)
            }
            // ---- nuages de papier, qui s'effacent au-dessus de l'île regardée
            cloud?.let { im ->
                for (k in 0 until 5) {
                    val w = 120f + 34f * (k % 3); val h = w * 190f / 420f
                    val x = ((t * (5f + 1.7f * (k % 3)) + k * 263f) % 1240f) - 220f; val y = floatArrayOf(20f, 318f, 128f, 560f, 430f)[k] + 6f * sin(t * 0.4f + k)
                    val d = hypot(x + w / 2f - cx, y + h / 2f - cy); val a = ((d - 150f) / 90f).coerceIn(0f, 1f) * 0.94f
                    if (a <= 0.01f) continue
                    drawOval(Color(0xFF123C66), Offset(x + 16f, y + 52f), Size(w * 0.8f, h * 0.5f), alpha = 0.13f * a)
                    drawImage(im, dstOffset = IntOffset(x.toInt(), y.toInt()), dstSize = IntSize(w.toInt(), h.toInt()), alpha = a)
                }
            }
        }
    }
}

private fun nearest(at: FloatArray): Int { var b = 0; var d = 1e9f; for (i in ISLES.indices) { val q = hypot(ISLES[i].cx - at[0], ISLES[i].cy - at[1]); if (q < d) { d = q; b = i } }; return b }

/** Vaguelettes au crayon, semées sur toute la mer : elles montent et descendent sur place. */
private fun DrawScope.waves(t: Float, cx: Float, cy: Float, w: Float, h: Float) {
    val g = 74f
    val x0 = kotlin.math.floor((cx - w) / g).toInt(); val x1 = kotlin.math.ceil((cx + w) / g).toInt(); val y0 = kotlin.math.floor((cy - h) / g).toInt(); val y1 = kotlin.math.ceil((cy + h) / g).toInt()
    val st = Stroke(2.1f, cap = StrokeCap.Round)
    for (j in y0..y1) for (i in x0..x1) {
        val r = (((i * 7919 + j * 104729) % 1000) + 1000) % 1000 / 1000f; val r2 = (((i * 5023 + j * 7411) % 1000) + 1000) % 1000 / 1000f
        if (r > 0.62f) continue
        val a = 0.5f + 0.5f * sin(t * 1.1f + r2 * 20f)
        val x = i * g + r * 90f + 4f * sin(t * 0.6f + r * 9f); val y = j * g + r2 * 52f - 2f * a
        val c = Color.White.copy(alpha = 0.16f + 0.30f * a)
        drawArc(c, 200f, 140f, false, Offset(x, y), Size(13f, 8f), style = st); drawArc(c, 200f, 140f, false, Offset(x + 12f, y), Size(13f, 8f), style = st)
    }
}

private val ROAD_STROKE = Stroke(19f, cap = StrokeCap.Round, join = StrokeJoin.Round)
private val ROAD_TOP = Stroke(14.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
private val ROAD_DASH = Stroke(1.7f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 8f)))
/** Ombre de la chaussée sur l'eau, et les piles qui la portent entre deux îles. */
private fun DrawScope.roadShadow(fades: List<Animatable<Float, *>>) {
    for (l in 0..3) { val a = min(fades[l].value, fades[l + 1].value)
        translate(3f, 14f) { drawPath(VWay.leg[l], Color(0xFF123C66), alpha = 0.26f * a, style = ROAD_STROKE) } }
    var i = 4
    while (i < VWay.x.size) {
        val x = VWay.x[i]; val y = VWay.y[i]; if (legAlpha(fades, (i / 40).coerceAtMost(3)) < 0.99f) { i += 5; continue }
        if (ISLES.none { hypot(it.cx - x, (it.cy - y) / 0.9f) < VIsleArt.R * 1.0f }) {
            drawRoundRect(Color(0xFFB98A5C), Offset(x - 6f, y), Size(4f, 15f), androidx.compose.ui.geometry.CornerRadius(2f)); drawRoundRect(Color(0xFF9A6E45), Offset(x + 3f, y), Size(4f, 15f), androidx.compose.ui.geometry.CornerRadius(2f))
            drawOval(Color.White, Offset(x - 9f, y + 12.5f), Size(19f, 5f), alpha = 0.45f, style = Stroke(1.2f))
        }
        i += 5
    }
}
private fun legAlpha(fades: List<Animatable<Float, *>>, l: Int) = min(fades[l].value, fades[l + 1].value)
private fun DrawScope.road(fades: List<Animatable<Float, *>>) {
    for (l in 0..3) drawPath(VWay.leg[l], Color(0xFFFFFBF0), alpha = legAlpha(fades, l), style = ROAD_STROKE)
    for (l in 0..3) drawPath(VWay.leg[l], Color(0xFF5B5478), alpha = legAlpha(fades, l), style = ROAD_TOP)
    for (l in 0..3) drawPath(VWay.leg[l], Color(0xFFFFF4D2), alpha = 0.85f * legAlpha(fades, l), style = ROAD_DASH)
}

/** Guirlande d'ampoules le long de la route : un tiers du tronçon par étoile ; allumées, elles scintillent en vague. */
private fun DrawScope.bulbs(lit: List<Float>, fades: List<Animatable<Float, *>>, t: Float, glow: ImageBitmap) {
    val p = FloatArray(4)
    for (l in 0..3) {
        if (legAlpha(fades, l) < 0.99f) continue
        // la partie gagnée du tronçon : un trait d'or au milieu de la chaussée
        val gold = (lit[l] / 3f * 40f)
        for (i in 0 until 40) { val k = (gold - i).coerceIn(0f, 1f); if (k <= 0f) break
            val j = l * 40 + i; val e = Offset(VWay.x[j] + (VWay.x[j + 1] - VWay.x[j]) * k, VWay.y[j] + (VWay.y[j + 1] - VWay.y[j]) * k)
            drawLine(Color(0xFFFFB52E), Offset(VWay.x[j], VWay.y[j]), e, 6f, StrokeCap.Round); drawLine(Color(0xFFFFE58A), Offset(VWay.x[j], VWay.y[j]), e, 2.6f, StrokeCap.Round) }
        val a = VWay.stop[l] + 40f; val b = VWay.stop[l + 1] - 40f; val n = 13; val on = lit[l] / 3f * n
        for (i in 0 until n) {
            VWay.at(a + (b - a) * (i + 0.5f) / n, p)
            val k = (on - i).coerceIn(0f, 1f)
            val wave = 0.72f + 0.28f * sin(t * 4f - i * 0.75f - l)
            for (sd in -1..1 step 2) {
                val x = p[0] - p[3] * 11.5f * sd; val y = p[1] + p[2] * 11.5f * sd
                if (k > 0f) drawImage(glow, dstOffset = IntOffset((x - 18f).toInt(), (y - 18f).toInt()), dstSize = IntSize(36, 36), alpha = 0.95f * k * wave)
                drawCircle(Color(0xFF3D3550), 3.9f, Offset(x, y))
                drawCircle(androidx.compose.ui.graphics.lerp(Color(0xFFBFC3D6), Color(0xFFFFE58A), k), 2.9f, Offset(x, y))
                if (k > 0f) drawCircle(Color.White, 1.3f, Offset(x - 0.6f, y - 0.7f), alpha = k * wave)
            }
        }
    }
}

private fun DrawScope.mark(spr: VSprites, isle: VIsle, m: VMark, pop: Float, t: Float, f: Float) {
    val im = spr.mapMarks.getOrNull(m.art) ?: return
    val x = isle.cx + m.x; val y = isle.cy + m.y; val w = m.w; val h = w * im.height / im.width
    val ph = m.x * 0.13f + m.y * 0.07f
    if (m.air) {
        val dy = -12f + 4f * sin(t * 1.1f + ph)
        drawOval(Color(0xFF2A1A30), Offset(x - w * 0.24f, y - 3f), Size(w * 0.48f, 7f), alpha = 0.18f * f)
        sprite(im, x + 3f * sin(t * 0.6f + ph), y + dy, w, h, 1f, 1f, 2f * sin(t * 0.8f + ph), f, null)
    } else {
        drawOval(Color(0xFF2A1A30), Offset(x - w * 0.42f, y - w * 0.09f), Size(w * 0.92f, w * 0.17f), alpha = 0.24f * f)
        // debout même au repos ; choisie, l'île se redresse d'un bond et ses décors se balancent un peu
        sprite(im, x, y, w, h, 1f + 0.05f * pop, 0.90f + 0.16f * pop, (0.6f + 1.3f * pop.coerceIn(0f, 1f)) * sin(t * 1.3f + ph), f, null)
    }
}
/** Sprite posé sur son pied (x, y), étiré et incliné autour de lui. */
private fun DrawScope.sprite(im: ImageBitmap, x: Float, y: Float, w: Float, h: Float, sx: Float, sy: Float, rot: Float, alpha: Float, filter: ColorFilter?) {
    withTransform({ translate(x, y); rotate(rot, Offset.Zero); scale(sx * w / im.width, sy * h / im.height, Offset.Zero) }) {
        drawImage(im, Offset(-im.width / 2f, -im.height.toFloat()), alpha = alpha, colorFilter = filter)
    }
}

/** Le trophée de la coupe au milieu de son île : pâle tant qu'aucune étoile n'est gagnée, auréolé quand elle est à trois. */
private fun DrawScope.trophy(spr: VSprites, i: Int, stars: Int, pop: Float, t: Float, f: Float, dim: ColorFilter) {
    val im = spr.cups.getOrNull(i) ?: return
    val x = ISLES[i].cx; val y = ISLES[i].cy + 6f; val w = 50f; val h = w * im.height / im.width; val on = pop.coerceIn(0f, 1f)
    if (stars >= 3) for (k in 0 until 10) { val a = t * 0.35f + k * 0.6283f
        val c = Offset(x, y - h * 0.55f); val r = 50f + 5f * sin(t * 2f + k)
        val ray = Path().apply { moveTo(c.x, c.y); lineTo(c.x + cos(a) * r, c.y + sin(a) * r); lineTo(c.x + cos(a + 0.26f) * r, c.y + sin(a + 0.26f) * r); close() }
        drawPath(ray, Color(0xFFFFE27A), alpha = 0.42f * f) }
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF3B0).copy(alpha = (0.35f + 0.40f * on) * f), Color(0x00FFF3B0)), Offset(x, y - h * 0.5f), 46f), 46f, Offset(x, y - h * 0.5f))
    // socle de papier
    drawOval(Color(0xFF2A1A30), Offset(x - 24f, y - 5f), Size(50f, 13f), alpha = 0.26f * f)
    drawOval(Color(0xFFCBB690), Offset(x - 21f, y - 5f), Size(42f, 11f), alpha = f); drawOval(Color(0xFFFFFBF0), Offset(x - 21f, y - 8f), Size(42f, 11f), alpha = f)
    sprite(im, x, y - 1f - 2.2f * on * abs(sin(t * 2.2f)), w, h, 1f + 0.10f * on, 1f + 0.10f * on, 2.5f * on * sin(t * 1.7f), f * (if (stars > 0) 1f else 0.80f), if (stars > 0) null else dim)
    // sa note, en arc au-dessus (le bolide se gare devant le socle)
    val top = y - h * (1f + 0.10f * on) - 7f
    for (k in 0..2) quizStar(Offset(x + (k - 1) * 16f, top - (if (k == 1) 5f else 0f)), 8f, k < stars, f)
}

/** Le bolide de l'enfant : de dos quand il s'éloigne vers le haut, de face sinon ; il rebondit et soulève de la poussière. */
private fun DrawScope.car(spr: VSprites, vehicle: Int, paint: ColorFilter?, at: FloatArray, v: Float, t: Float, puff: FloatArray) {
    val dir = if (v < 0f) -1f else 1f; val dx = at[2] * dir; val dy = at[3] * dir; val run = (abs(v) / 260f).coerceIn(0f, 1f)
    val back = run > 0.12f && dy < -0.35f
    val im = (if (back) spr.vehicles.getOrNull(vehicle) else null) ?: spr.fronts.getOrNull(vehicle) ?: return
    val w = 46f; val h = w * im.height / im.width; val x = at[0]; val y = at[1] + 7f
    if (run > 0.1f) for (k in 0 until 6) { val u = (t * 2.4f + k / 6f) % 1f
        puff[0] = x - dx * (12f + 26f * u) + 5f * sin(k * 2.4f); puff[1] = y - dy * (12f + 26f * u) - 5f * u
        drawCircle(Color(0xFFFFF7E4), 3f + 6f * u, Offset(puff[0], puff[1]), alpha = 0.75f * run * (1f - u)) }
    drawOval(Color(0xFF1A1230), Offset(x - w * 0.46f, y - 5f), Size(w * 0.92f, 10f), alpha = 0.34f)
    val hop = run * abs(sin(t * 15f)) * 2.6f + (1f - run) * 0.9f * (0.5f + 0.5f * sin(t * 3f))
    sprite(im, x, y - hop, w, h, 1f, 1f - 0.03f * sin(t * 15f) * run, dx * 9f * run + run * 2f * sin(t * 11f), 1f, paint)
}
