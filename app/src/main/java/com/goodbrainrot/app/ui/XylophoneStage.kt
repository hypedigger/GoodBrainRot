package com.goodbrainrot.app.ui

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// ---------------------------------------------------------------------------------------------
// Xylophone : le rendu. Un instrument en volume vu de dessus (lames laquées à bouts ronds, épaisseur,
// chanfrein, chevilles dorées, cadre en bois et cordelettes, ombres douces) posé dans un crépuscule
// de conte, et tout le spectacle des frappes. La vie de l'instrument est dans [XyloFx].
//
// Pinceaux, tracés et ombres floues sont fabriqués une fois par taille dans [XyloSkin] ; les effets
// réutilisent des pinceaux « unité » (rayon 1) mis à l'échelle : rien n'est alloué pendant le dessin.
// ---------------------------------------------------------------------------------------------

/** Laque vive des lames du xylophone coloré, du grave à l'aigu. */
private val ToyColors = listOf(
    Color(0xFFFF4257), Color(0xFFFF8A2E), Color(0xFFFFCB2B), Color(0xFF43CE62),
    Color(0xFF1CC3B6), Color(0xFF3B95FF), Color(0xFF8A66FF), Color(0xFFFF5FAE)
)
private val WoodColors = listOf(Color(0xFFC98C4F), Color(0xFFB97A41), Color(0xFFD0995B), Color(0xFFB0713B))
/** Lumière des lames de bois : des ors et des ambres. */
private val WoodLights = listOf(
    Color(0xFFFFB347), Color(0xFFFFA04A), Color(0xFFFFCF63), Color(0xFFFF9A5C),
    Color(0xFFFFC465), Color(0xFFFFAE6E), Color(0xFFFFD784), Color(0xFFFFE0A0)
)

private val hsv = FloatArray(3)

private fun deepen(c: Color, amount: Float): Color {
    android.graphics.Color.colorToHSV(c.toArgb(), hsv)
    hsv[1] = min(1f, hsv[1] * (1f + amount * 0.5f))
    hsv[2] = hsv[2] * (1f - amount)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

private fun xyHue(c: Color, degrees: Float): Color {
    android.graphics.Color.colorToHSV(c.toArgb(), hsv)
    hsv[0] = (hsv[0] + degrees + 360f) % 360f
    return Color(android.graphics.Color.HSVToColor(hsv))
}

private fun easeOut(x: Float): Float { val k = 1f - x.coerceIn(0f, 1f); return 1f - k * k * k }
private fun smooth(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3f - 2f * t) }

/** Pinceaux d'une lame. Les pinceaux d'effets sont « unité » : centrés sur l'origine, de rayon 1. */
private class BarPaint(
    val side: Color,
    val bevel: Brush,
    val face: Brush,
    val lit: Color,
    val core: Brush,
    val halo: Brush,
    val ring: Brush,
    val comet: Brush,
    val head: Brush,
    val vivid: Color,
    val spark: Color,
    val glowTint: ColorFilter
)

private class XyloSkin {
    private var w = 0f
    private var h = 0f
    private var dp = 0f
    private var real: Boolean? = null

    var bars: Array<BarPaint> = emptyArray(); private set
    private val swap = Matrix().also { it[0, 0] = 0f; it[0, 1] = 1f; it[1, 0] = 1f; it[1, 1] = 0f }

    // --- géométrie commune ---
    private var radius = 0f
    private var corner = CornerRadius.Zero
    private var faceCorner = CornerRadius.Zero
    private var bv = 0f
    private var extU = 0f     // épaisseur : vers le bas (et un peu à droite) de l'écran
    private var extV = 0f
    private var shU = 0f      // ombre portée
    private var shV = 0f
    private var railW = 0f
    private var coreR = 1f
    private var haloR = 1f
    private var headR = 1f

    private val facePath = Array(XY_BARS) { Path() }
    private val grainPath = Array(XY_BARS) { Path() }
    private var capShade: Array<Brush> = emptyArray()
    private var endTint: Array<Brush> = emptyArray()
    private var glossFade: Array<Brush> = emptyArray()
    private var shadows: Array<ImageBitmap?> = arrayOfNulls(XY_BARS)
    private var shadowM = 0f
    private var ground: ImageBitmap? = null
    private val bodyPath = Path()
    private val arcPath = Path()
    private val starPath = Path()
    private val notePath = Path()

    private val none: Brush = Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
    private var glossBand = none
    private var rimBrush = none
    private var bodyBrush = none
    private var shaftBrush = none
    private var rimStroke = Stroke(1f)
    private var ghostStroke = Stroke(1f)
    private var grainStroke = Stroke(1f)
    private var bodyStroke = Stroke(1f)
    private val blackTint = ColorFilter.tint(Color.Black)

    // --- pinceaux « unité », indépendants de la taille ---
    private val gold = Brush.radialGradient(
        0f to Color(0xFFFFF8D0), 0.42f to Color(0xFFFFD45C), 1f to Color(0xFFA2680E),
        center = Offset(-0.30f, -0.36f), radius = 1.30f
    )
    private val specSpot = Brush.radialGradient(0f to Color.White.copy(alpha = 0.78f), 1f to Color.White.copy(alpha = 0f), center = Offset.Zero, radius = 1f)
    private val softDot = Brush.radialGradient(0f to Color.White.copy(alpha = 0.9f), 0.35f to Color.White.copy(alpha = 0.35f), 1f to Color.White.copy(alpha = 0f), center = Offset.Zero, radius = 1f)
    private val sheenUnit = Brush.horizontalGradient(
        0f to Color.White.copy(alpha = 0f), 0.5f to Color.White.copy(alpha = 0.62f), 1f to Color.White.copy(alpha = 0f),
        startX = -0.5f, endX = 0.5f
    )
    private val whiteRing = Brush.radialGradient(
        0f to Color.White.copy(alpha = 0f), 0.76f to Color.White.copy(alpha = 0f), 0.90f to Color.White, 1f to Color.White.copy(alpha = 0f),
        center = Offset.Zero, radius = 1f
    )
    private val rainbow = Array(XY_RAINBOW) { i -> hsvColor(i * 360f / XY_RAINBOW, 0.62f, 1f) }
    private val rainbowTint = Array(XY_RAINBOW) { i -> ColorFilter.tint(rainbow[i]) }

    private fun hsvColor(hh: Float, s: Float, v: Float): Color {
        hsv[0] = hh; hsv[1] = s; hsv[2] = v
        return Color(android.graphics.Color.HSVToColor(hsv))
    }

    init {
        starPath.moveTo(0f, -1f); starPath.quadraticBezierTo(0.13f, -0.13f, 1f, 0f)
        starPath.quadraticBezierTo(0.13f, 0.13f, 0f, 1f); starPath.quadraticBezierTo(-0.13f, 0.13f, -1f, 0f)
        starPath.quadraticBezierTo(-0.13f, -0.13f, 0f, -1f); starPath.close()
        // petite croche : la tête penchée, la hampe, le crochet
        notePath.addOval(Rect(-0.62f, 0.30f, 0.06f, 0.84f))
        notePath.addRect(Rect(-0.07f, -0.86f, 0.06f, 0.56f))
        notePath.moveTo(0.06f, -0.86f)
        notePath.cubicTo(0.20f, -0.50f, 0.66f, -0.44f, 0.56f, 0.04f)
        notePath.cubicTo(0.52f, -0.26f, 0.28f, -0.38f, 0.06f, -0.44f)
        notePath.close()
    }

    fun ensure(lay: XyloLayout, real: Boolean) {
        if (lay.cw == w && lay.ch == h && lay.dp == dp && this.real == real && bars.isNotEmpty()) return
        w = lay.cw; h = lay.ch; dp = lay.dp; this.real = real
        val d = dp
        val bw = lay.bw
        radius = min(bw * 0.34f, 24f * d)
        corner = CornerRadius(radius, radius)
        bv = (bw * 0.055f).coerceIn(2.5f * d, 4.6f * d)
        val fr = max(radius - bv, 1.5f * d)
        faceCorner = CornerRadius(fr, fr)
        val ex = 2.2f * d
        val ey = 7.6f * d
        extU = if (lay.transposed) ey else ex
        extV = if (lay.transposed) ex else ey
        val sx = 5.5f * d
        val sy = 11f * d
        shU = if (lay.transposed) sy else sx
        shV = if (lay.transposed) sx else sy
        railW = 13f * d
        coreR = max(bw * 0.95f, 50f * d)
        haloR = max(bw * 1.5f, 90f * d)
        headR = 15.5f * d

        rimStroke = Stroke(1.2f * d)
        ghostStroke = Stroke(2.2f * d)
        grainStroke = Stroke(1.1f * d, cap = StrokeCap.Round)
        bodyStroke = Stroke(1.2f * d)
        glossBand = Brush.horizontalGradient(
            0f to Color.White.copy(alpha = 0f), 0.45f to Color.White.copy(alpha = if (real) 0.20f else 0.46f), 1f to Color.White.copy(alpha = 0f),
            startX = bv + bw * 0.06f, endX = bv + bw * 0.30f
        )
        rimBrush = Brush.horizontalGradient(
            0f to Color.White.copy(alpha = 0.55f), 0.16f to Color.White.copy(alpha = 0.06f),
            0.80f to Color.Black.copy(alpha = 0f), 1f to Color.Black.copy(alpha = 0.22f),
            startX = bv, endX = bw - bv
        )
        shaftBrush = Brush.verticalGradient(
            0f to Color(0xFFF3D7A6), 0.55f to Color(0xFFDDB377).copy(alpha = 0.85f), 1f to Color(0xFFCFA066).copy(alpha = 0f),
            startY = 0f, endY = 118f * d
        )

        capShade = Array(XY_BARS) { i ->
            val l = lay.len[i]
            val k = (radius * 1.1f / l).coerceAtMost(0.4f)
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.34f), k to Color.White.copy(alpha = 0f),
                1f - k to Color.Black.copy(alpha = 0f), 1f to Color.Black.copy(alpha = 0.30f),
                startY = 0f, endY = l
            )
        }
        glossFade = Array(XY_BARS) { i ->
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = if (real) 0.45f else 0.88f), 0.5f to Color.White.copy(alpha = if (real) 0.12f else 0.30f), 1f to Color.White.copy(alpha = 0f),
                startY = radius * 0.7f, endY = lay.len[i] * 0.62f
            )
        }
        val base = if (real) WoodColors else ToyColors
        endTint = Array(XY_BARS) { i ->
            val c = base[i % base.size]
            val l = lay.len[i]
            if (real) Brush.verticalGradient(
                0f to Color(0xFFFFE2B0).copy(alpha = 0.16f), 0.4f to Color(0xFFFFE2B0).copy(alpha = 0f),
                0.6f to Color(0xFF4A2A12).copy(alpha = 0f), 1f to Color(0xFF4A2A12).copy(alpha = 0.26f), startY = bv, endY = l - bv
            ) else {
                // reflets changeants de la laque : la teinte glisse un peu d'un bout à l'autre
                val a = xyHue(c, -20f)
                val b = deepen(xyHue(c, 20f), 0.22f)
                Brush.verticalGradient(
                    0f to lerp(a, Color.White, 0.35f).copy(alpha = 0.46f), 0.42f to a.copy(alpha = 0f),
                    0.58f to b.copy(alpha = 0f), 1f to b.copy(alpha = 0.58f), startY = bv, endY = l - bv
                )
            }
        }
        bars = Array(XY_BARS) { i ->
            val c = base[i % base.size]
            barPaint(c, if (real) WoodLights[i] else c, bw)
        }
        for (i in 0 until XY_BARS) {
            val l = lay.len[i]
            facePath[i].reset()
            facePath[i].addRoundRect(RoundRect(Rect(bv, bv, bw - bv, l - bv), faceCorner))
            grainPath[i].reset()
            if (real) {
                // veines du bois, dans le sens de la lame ; toujours les mêmes pour une lame donnée
                val rnd = Random(i * 31 + 7)
                val veins = 6
                for (v in 0 until veins) {
                    val x = bw * (0.14f + 0.72f * (v + rnd.nextFloat() * 0.6f) / veins)
                    val wave = bw * (0.03f + rnd.nextFloat() * 0.06f) * (if (rnd.nextBoolean()) 1f else -1f)
                    grainPath[i].moveTo(x, radius * 0.7f)
                    grainPath[i].cubicTo(x + wave, l * 0.3f, x - wave, l * 0.65f, x + wave * 0.4f, l - radius * 0.7f)
                }
            }
        }
        buildShadows(lay)
        buildFrame(lay)
    }

    private fun barPaint(c: Color, v: Color, bw: Float): BarPaint = BarPaint(
        side = deepen(c, 0.50f),
        bevel = Brush.horizontalGradient(
            0f to lerp(c, Color.White, 0.66f), 0.10f to lerp(c, Color.White, 0.26f), 0.5f to c,
            0.90f to deepen(c, 0.18f), 1f to deepen(c, 0.40f), startX = 0f, endX = bw
        ),
        face = Brush.horizontalGradient(
            0f to lerp(c, Color.White, 0.24f), 0.22f to lerp(c, Color.White, 0.05f), 0.56f to c,
            1f to deepen(c, 0.24f), startX = bv, endX = bw - bv
        ),
        lit = lerp(v, Color.White, 0.26f),
        core = Brush.radialGradient(
            0f to lerp(v, Color.White, 0.96f).copy(alpha = 0.96f), 0.18f to lerp(v, Color.White, 0.72f).copy(alpha = 0.82f),
            0.55f to lerp(v, Color.White, 0.38f).copy(alpha = 0.40f), 1f to lerp(v, Color.White, 0.30f).copy(alpha = 0f),
            center = Offset.Zero, radius = 1f
        ),
        halo = Brush.radialGradient(
            0f to v.copy(alpha = 0.42f), 0.5f to v.copy(alpha = 0.14f), 1f to v.copy(alpha = 0f),
            center = Offset.Zero, radius = 1f
        ),
        ring = Brush.radialGradient(
            0f to v.copy(alpha = 0f), 0.70f to v.copy(alpha = 0f), 0.84f to v.copy(alpha = 0.55f),
            0.92f to lerp(v, Color.White, 0.75f), 1f to v.copy(alpha = 0f),
            center = Offset.Zero, radius = 1f
        ),
        comet = Brush.radialGradient(
            0f to lerp(v, Color.White, 0.80f).copy(alpha = 0.92f), 0.30f to v.copy(alpha = 0.55f), 1f to v.copy(alpha = 0f),
            center = Offset.Zero, radius = 1f
        ),
        head = Brush.radialGradient(
            0f to lerp(v, Color.White, 0.90f), 0.45f to lerp(v, Color.White, 0.45f), 1f to deepen(v, 0.22f),
            center = Offset(-0.32f, -0.36f), radius = 1.32f
        ),
        vivid = v,
        spark = lerp(v, Color.White, 0.30f),
        glowTint = ColorFilter.tint(lerp(v, Color.White, 0.10f))
    )

    /** Ombres floues, à demi-résolution : une par lame (ombre portée ET lueur teintée), une pour le cadre. */
    private fun buildShadows(lay: XyloLayout) {
        val s = 0.5f
        val blur = 8f * dp * s
        val m = ceil(blur * 2.4f).toInt()
        shadowM = m / s
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.BLACK
            maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
        }
        for (i in 0 until XY_BARS) {
            val bwS = lay.bw * s
            val lS = lay.len[i] * s
            val bmp = Bitmap.createBitmap(ceil(bwS).toInt() + m * 2, ceil(lS).toInt() + m * 2, Bitmap.Config.ALPHA_8)
            android.graphics.Canvas(bmp).drawRoundRect(m.toFloat(), m.toFloat(), m + bwS, m + lS, radius * s, radius * s, paint)
            shadows[i] = bmp.asImageBitmap()
        }
        // silhouette du cadre (caisse + montants)
        val gb = Bitmap.createBitmap(ceil(lay.iw * s).toInt().coerceAtLeast(1), ceil(lay.ih * s).toInt().coerceAtLeast(1), Bitmap.Config.ALPHA_8)
        val gc = android.graphics.Canvas(gb)
        gc.scale(s, s)
        val gp = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.BLACK
            maskFilter = BlurMaskFilter(10f * dp, BlurMaskFilter.Blur.NORMAL)
            style = android.graphics.Paint.Style.STROKE
            strokeCap = android.graphics.Paint.Cap.ROUND
            strokeWidth = railW
        }
        val ua = railStart(lay)
        val ub = railEnd(lay)
        for (side in -1..1 step 2) {
            gc.drawLine(ua, lay.cy + side * lay.railHalf(ua), ub, lay.cy + side * lay.railHalf(ub), gp)
        }
        gp.style = android.graphics.Paint.Style.FILL
        val p = android.graphics.Path()
        p.moveTo(ua, lay.cy - lay.railHalf(ua)); p.lineTo(ub, lay.cy - lay.railHalf(ub))
        p.lineTo(ub, lay.cy + lay.railHalf(ub)); p.lineTo(ua, lay.cy + lay.railHalf(ua)); p.close()
        gc.drawPath(p, gp)
        ground = gb.asImageBitmap()
    }

    private fun railStart(lay: XyloLayout) = lay.u0 - 10f * dp
    private fun railEnd(lay: XyloLayout) = lay.u0 + lay.pitch * XY_BARS - lay.gap + 10f * dp

    private fun buildFrame(lay: XyloLayout) {
        val ua = railStart(lay)
        val ub = railEnd(lay)
        bodyPath.reset()
        bodyPath.moveTo(ua, lay.cy - lay.railHalf(ua)); bodyPath.lineTo(ub, lay.cy - lay.railHalf(ub))
        bodyPath.lineTo(ub, lay.cy + lay.railHalf(ub)); bodyPath.lineTo(ua, lay.cy + lay.railHalf(ua)); bodyPath.close()
        bodyBrush = Brush.verticalGradient(
            0f to Color(0xFF140C2C), 0.5f to Color(0xFF231548), 1f to Color(0xFF2F1D5C),
            startY = lay.cy - lay.railHalf(ua), endY = lay.cy + lay.railHalf(ua)
        )
    }

    // ------------------------------------------------------------------ cadre (dessiné une fois)

    /** Tout ce qui est sous les lames : ombre au sol, caisse, montants, cordelettes, tenons dorés. */
    fun DrawScope.drawFrame(lay: XyloLayout) = instrument(lay) {
        val d = dp
        val real = real == true
        ground?.let { g ->
            translate(shU * 1.5f, shV * 1.5f) { scale(2f, 2f, Offset.Zero) { drawImage(g, Offset.Zero, alpha = 0.62f, colorFilter = blackTint) } }
        }
        drawPath(bodyPath, bodyBrush)
        drawPath(bodyPath, Color.White, alpha = 0.10f, style = bodyStroke)
        val ua = railStart(lay)
        val ub = railEnd(lay)
        val wood = if (real) Color(0xFF6B4226) else Color(0xFFEFC68A)
        val woodSide = if (real) Color(0xFF3A2214) else Color(0xFF9C6A35)
        val k = 0.7071f
        val o = railW * 0.30f * k
        val shine = if (real) 0.20f else 0.55f
        // les deux traverses qui ferment le cadre, à chaque bout
        for (e in 0..1) {
            val u = if (e == 0) ua else ub
            val a = Offset(u, lay.cy - lay.railHalf(u))
            val b = Offset(u, lay.cy + lay.railHalf(u))
            drawLine(woodSide, Offset(a.x + extU, a.y + extV), Offset(b.x + extU, b.y + extV), railW, StrokeCap.Round)
            drawLine(wood, a, b, railW, StrokeCap.Round)
            drawLine(Color.White, Offset(a.x - o, a.y - o), Offset(b.x - o, b.y - o), railW * 0.16f, StrokeCap.Round, alpha = shine)
            drawLine(Color.Black, Offset(a.x + o, a.y + o), Offset(b.x + o, b.y + o), railW * 0.20f, StrokeCap.Round, alpha = 0.14f)
        }
        for (side in -1..1 step 2) {
            val a = Offset(ua, lay.cy + side * lay.railHalf(ua))
            val b = Offset(ub, lay.cy + side * lay.railHalf(ub))
            // tranche, dessus, arête éclairée, arête dans l'ombre
            drawLine(woodSide, Offset(a.x + extU, a.y + extV), Offset(b.x + extU, b.y + extV), railW, StrokeCap.Round)
            drawLine(wood, a, b, railW, StrokeCap.Round)
            drawLine(Color.White, Offset(a.x - o, a.y - o), Offset(b.x - o, b.y - o), railW * 0.16f, StrokeCap.Round, alpha = shine)
            drawLine(Color.Black, Offset(a.x + o, a.y + o), Offset(b.x + o, b.y + o), railW * 0.20f, StrokeCap.Round, alpha = 0.14f)
            // cordelette
            drawLine(Color.Black, Offset(a.x + d, a.y + d), Offset(b.x + d, b.y + d), 3f * d, StrokeCap.Round, alpha = 0.22f)
            drawLine(Color(0xFFFFF4DC), a, b, 2.4f * d, StrokeCap.Round)
            // tenons entre les lames
            for (i in 0..XY_BARS) {
                val u = postU(lay, i)
                val v = lay.cy + side * lay.railHalf(u)
                val r = if (i == 0 || i == XY_BARS) 4.2f * d else 3.3f * d   // boulons d'angle plus gros
                drawCircle(Color.Black, r * 1.1f, Offset(u + 1.2f * d, v + 1.8f * d), alpha = 0.34f)
                translate(u, v) { scale(r, Offset.Zero) { drawCircle(gold, 1f, Offset.Zero) } }
            }
        }
    }

    /** Abscisse du tenon n° [i] : 0 et [XY_BARS] sont les boulons d'angle, les autres sont entre deux lames. */
    private fun postU(lay: XyloLayout, i: Int): Float =
        if (i == 0) railStart(lay) else if (i == XY_BARS) railEnd(lay) else lay.left[i] - lay.gap / 2f

    private inline fun DrawScope.instrument(lay: XyloLayout, block: DrawScope.() -> Unit) {
        if (lay.transposed) withTransform({ transform(swap) }) { block() } else block()
    }

    // ------------------------------------------------------------------ lames et effets (chaque image)

    fun DrawScope.drawLive(fx: XyloFx) {
        val lay = fx.lay
        val d = dp
        val bw = lay.bw
        val t = fx.time
        val fever = fx.fever
        val ease = fx.ease
        instrument(lay) {
            // 1. sous les lames : la lumière coule dans le cadre, et des jets filent des deux bouts
            for (i in 0 until XY_BARS) {
                val g = fx.glow[i]
                val p = bars[i]
                val uc = lay.left[i] + bw / 2f
                if (g > 0.02f) shadows[i]?.let { s ->
                    translate(uc, lay.top[i] + lay.len[i] / 2f) {
                        scale(2f * 1.16f, 2f * (1f + 0.16f * bw / lay.len[i]), Offset.Zero) {
                            drawImage(s, Offset(-s.width / 2f, -s.height / 2f), alpha = min(1f, g), colorFilter = p.glowTint, blendMode = BlendMode.Plus)
                        }
                    }
                }
                val ba = fx.beam[i]
                if (ba < XY_BEAM_S) {
                    val bt = ba / XY_BEAM_S
                    val a = (1f - bt) * sqrt(1f - bt)
                    val bwid = bw * (0.46f - 0.16f * bt)
                    val go = easeOut(bt)
                    // vers le bas de l'espace instrument
                    val v0 = lay.top[i] + lay.len[i] - radius
                    val travel = lay.ih - v0 + 30f * d
                    val headB = v0 + go * travel
                    val tailB = min(headB - v0, travel * 0.60f).coerceAtLeast(1f)
                    comet(p, uc, headB, bwid, tailB, a, d)
                    // vers le haut
                    val v1 = lay.top[i] + radius
                    val travelT = v1 + 30f * d
                    val headT = v1 - go * travelT
                    val tailT = min(v1 - headT, travelT * 0.60f).coerceAtLeast(1f)
                    comet(p, uc, headT, bwid, -tailT, a, d)
                }
            }
            // 2. ombres portées : la lame plonge → son ombre se resserre et fonce
            for (i in 0 until XY_BARS) shadows[i]?.let { s ->
                val zz = fx.z[i]
                val k = 1f - 0.55f * zz
                translate(lay.left[i] - shadowM + shU * k, lay.top[i] - shadowM + shV * k) {
                    scale(2f, 2f, Offset.Zero) { drawImage(s, Offset.Zero, alpha = (0.58f + 0.16f * zz).coerceIn(0.2f, 0.85f), colorFilter = blackTint) }
                }
            }
            // 3. reflet qui balaie l'instrument de temps en temps (plus souvent quand ça chauffe)
            val period = 6.5f - 4.2f * fever
            val sweep = (t % period) / 1.5f
            val sheenU = if (sweep < 1f) -lay.pitch * 2f + sweep * (lay.iw + lay.pitch * 4f) else Float.NaN
            // 4. les lames
            for (i in 0 until XY_BARS) drawBar(fx, i, sheenU)
            // 5. par-dessus : halos, anneaux de choc, vagues, arcs d'accord, guirlande des tenons
            val haloK = if (fx.lesson) 0.30f else 1f
            for (i in 0 until XY_BARS) {
                val g = fx.glow[i]
                if (g <= 0.02f) continue
                translate(fx.su[i], fx.sv[i]) {
                    scale(haloR * haloK, Offset.Zero) { drawCircle(bars[i].halo, 1f, Offset.Zero, alpha = min(1f, g) * 0.9f * ease, blendMode = BlendMode.Plus) }
                }
            }
            if (fx.lesson) {
                // leçon : un liseré blanc net autour de la lame qui sonne (lisible même sans couleur)
                for (i in 0 until XY_BARS) {
                    if (!fx.isHeld(i)) continue
                    val m = 3.5f * d
                    drawRoundRect(
                        Color.White, Offset(lay.left[i] - m, lay.top[i] - m), Size(bw + m * 2f, lay.len[i] + m * 2f),
                        CornerRadius(corner.x + m, corner.y + m), alpha = 0.95f, style = Stroke(4f * d),
                    )
                }
            }
            for (i in 0 until XY_BARS) {
                val age = fx.sAge[i]
                if (age >= 0.20f) continue
                val f = 1f - age / 0.20f
                val pow = fx.sPow[i]
                translate(fx.su[i], fx.sv[i]) {
                    rotate(22f + age * 160f, Offset.Zero) {
                        scale(bw * (0.30f + 0.50f * (1f - f)) * (0.45f + 0.55f * pow), Offset.Zero) { drawPath(starPath, Color.White, alpha = f * 0.85f * pow * ease, blendMode = BlendMode.Plus) }
                    }
                }
            }
            for (r in 0 until XY_MAX_RINGS) {
                val b = fx.rgBar[r]
                if (b < 0) continue
                val rt = fx.rgAge[r] / XY_RING_S
                val rad = (bw * 0.36f + easeOut(rt) * bw * 1.55f) * fx.rgSize[r]
                val a = (1f - rt) * sqrt(1f - rt)
                translate(fx.rgU[r], fx.rgV[r]) {
                    scale(rad, Offset.Zero) {
                        drawCircle(bars[b].ring, 1f, Offset.Zero, alpha = a * (0.50f + 0.45f * ease), blendMode = BlendMode.Plus)
                        if (fx.rgSize[r] > 1.2f) scale(0.78f, Offset.Zero) { drawCircle(whiteRing, 1f, Offset.Zero, alpha = a * 0.40f * ease, blendMode = BlendMode.Plus) }
                    }
                }
            }
            for (wv in 0 until XY_MAX_WAVES) {
                if (!fx.wvOn[wv]) continue
                val u = fx.wvU[wv]
                val idx = (((u / lay.iw) * XY_RAINBOW).toInt() % XY_RAINBOW + XY_RAINBOW) % XY_RAINBOW
                // une lueur ovale, sans bord net : elle ne doit pas dessiner le rectangle de la zone de jeu
                translate(u, lay.ih / 2f) {
                    scale(lay.pitch * 1.25f, lay.ih * 0.56f, Offset.Zero) {
                        drawCircle(softDot, 1f, Offset.Zero, alpha = 0.50f, colorFilter = rainbowTint[idx], blendMode = BlendMode.Plus)
                    }
                }
            }
            for (a in 0 until XY_MAX_ARCS) {
                if (!fx.arOn[a]) continue
                val at = fx.arAge[a] / XY_ARC_S
                val al = (1f - at) * (1f - at)
                val u1 = fx.arU1[a]; val v1 = fx.arV1[a]; val u2 = fx.arU2[a]; val v2 = fx.arV2[a]
                // l'arc se tend en vieillissant, comme une corde qu'on lâche
                val bulge = (0.16f - 0.12f * easeOut(at)) * (1f + 0.5f * sin(t * 40f + a) * (1f - at))
                arcPath.reset()
                arcPath.moveTo(u1, v1)
                arcPath.quadraticBezierTo((u1 + u2) / 2f - (v2 - v1) * bulge, (v1 + v2) / 2f + (u2 - u1) * bulge, u2, v2)
                drawPath(arcPath, bars[fx.arA[a]].vivid, alpha = al * 0.34f, style = arcWide, blendMode = BlendMode.Plus)
                drawPath(arcPath, bars[fx.arB[a]].lit, alpha = al * 0.62f, style = arcMid, blendMode = BlendMode.Plus)
                drawPath(arcPath, Color.White, alpha = al * 0.90f, style = arcThin)
            }
            if (fever > 0.28f) {
                // guirlande : les tenons dorés s'allument en chenillard
                val on = smooth(0.28f, 0.75f, fever)
                val stepI = (t * (5f + 7f * fever)).toInt()
                for (sideI in 0..1) for (i in 0..XY_BARS) {
                    val side = sideI * 2 - 1
                    val u = postU(lay, i)
                    val v = lay.cy + side * lay.railHalf(u)
                    val lead = ((i - stepI * side) % 3 + 3) % 3 == 0
                    val ci = ((i * 3 + stepI) % XY_RAINBOW + XY_RAINBOW) % XY_RAINBOW
                    translate(u, v) {
                        scale((if (lead) 13f else 7f) * d, Offset.Zero) {
                            drawCircle(softDot, 1f, Offset.Zero, alpha = on * (if (lead) 0.95f else 0.40f), colorFilter = rainbowTint[ci], blendMode = BlendMode.Plus)
                        }
                    }
                }
            }
        }
        drawTrails(fx)
        drawMallets(fx)
        drawSparks(fx)
    }

    private var arcWide = Stroke(1f)
    private var arcMid = Stroke(1f)
    private var arcThin = Stroke(1f)
    private var builtArcDp = 0f

    private fun ensureArc() {
        if (builtArcDp == dp) return
        builtArcDp = dp
        arcWide = Stroke(8f * dp, cap = StrokeCap.Round)
        arcMid = Stroke(3.6f * dp, cap = StrokeCap.Round)
        arcThin = Stroke(1.5f * dp, cap = StrokeCap.Round)
    }

    private fun DrawScope.drawBar(fx: XyloFx, i: Int, sheenU: Float) {
        ensureArc()
        val lay = fx.lay
        val d = dp
        val p = bars[i]
        val bw = lay.bw
        val l = lay.len[i]
        val zz = fx.z[i]
        val rg = fx.ring[i]
        val g = fx.glow[i]
        val t = fx.time
        // la vibration : un frémissement très rapide le long de l'épaisseur, qui s'éteint avec la note
        val buzz = rg * 1.25f * d * sin(t * 188f + i)
        val dipK = 0.92f * zz + buzz / max(extV, 1f)
        translate(lay.left[i] + extU * dipK, lay.top[i] + extV * dipK) {
            rotate(fx.rock[i] * 1.5f, Offset(bw / 2f, l / 2f)) {
                val full = Size(bw, l)
                // tranche (trois copies le long de l'épaisseur : l'enveloppe est lisse à ce pas)
                drawRoundRect(p.side, Offset(extU, extV), full, corner)
                drawRoundRect(p.side, Offset(extU * 0.66f, extV * 0.66f), full, corner)
                drawRoundRect(p.side, Offset(extU * 0.33f, extV * 0.33f), full, corner)
                // chanfrein : arête claire côté lumière, sombre à l'opposé ; bouts éclairé / ombré
                drawRoundRect(p.bevel, Offset.Zero, full, corner)
                drawRoundRect(capShade[i], Offset.Zero, full, corner)
                // dessus
                val fTL = Offset(bv, bv)
                val fSize = Size(bw - bv * 2f, l - bv * 2f)
                drawRoundRect(p.face, fTL, fSize, faceCorner)
                drawRoundRect(endTint[i], fTL, fSize, faceCorner)
                if (real == true) drawPath(grainPath[i], Color(0xFF4A2A12), alpha = 0.22f, style = grainStroke)
                // reflets de la laque : une bande douce, un trait net, une goutte de lumière sur l'épaule
                val gx = bv + bw * 0.06f
                drawRoundRect(glossBand, Offset(gx, radius * 0.5f), Size(bw * 0.24f, l - radius), CornerRadius(bw * 0.12f, bw * 0.12f))
                drawRoundRect(glossFade[i], Offset(bv + bw * 0.115f, radius * 0.7f), Size(2.4f * d, l * 0.62f - radius * 0.7f), CornerRadius(1.2f * d, 1.2f * d))
                // (la goutte glisse quand la lame se balance : le reflet bouge avec elle)
                translate(bw * 0.30f + fx.rock[i] * bw * 0.10f, radius * 0.80f + zz * 2f * d) {
                    scale(bw * 0.24f, bw * 0.13f, Offset.Zero) { drawCircle(specSpot, 1f, Offset.Zero, alpha = if (real == true) 0.45f else 1f) }
                }
                drawRoundRect(rimBrush, fTL, fSize, faceCorner, style = rimStroke)

                val sheenOn = sheenU == sheenU && abs(sheenU - (lay.left[i] + bw / 2f)) < lay.pitch * 2.2f
                if (g > 0.01f || sheenOn || rg > 0.02f) clipPath(facePath[i]) {
                    if (sheenOn) translate(sheenU - lay.left[i], lay.cy - lay.top[i]) {
                        rotate(20f, Offset.Zero) {
                            scale(lay.pitch * 0.9f, 1f, Offset.Zero) { drawRect(sheenUnit, Offset(-0.5f, -lay.ih), Size(1f, lay.ih * 2f), alpha = 0.55f) }
                        }
                    }
                    if (g > 0.01f) {
                        val a = min(1f, g)
                        // allumée de l'intérieur
                        drawRect(p.lit, alpha = a * 0.26f)
                        drawRect(p.vivid, alpha = a * 0.30f, blendMode = BlendMode.Plus)
                        val lx = fx.su[i] - lay.left[i]
                        val ly = fx.sv[i] - lay.top[i]
                        translate(lx, ly) {
                            scale(coreR * (0.80f + 0.20f * a), Offset.Zero) { drawCircle(p.core, 1f, Offset.Zero, alpha = min(1f, g * 0.95f)) }
                        }
                        // deux ondes partent du point frappé et courent vers les bouts
                        val age = fx.sAge[i]
                        ripple(lx, ly, age, 0.90f, bw)
                        ripple(lx, ly, age - 0.11f, 0.50f, bw)
                    }
                    if (rg > 0.02f) {
                        // la lame sonne : ses ventres de vibration (milieu et bouts) battent en alternance
                        val beat = sin(t * 46f)
                        val r = bw * 0.62f
                        translate(bw / 2f, l / 2f) { scale(r, r * 1.5f, Offset.Zero) { drawCircle(specSpot, 1f, Offset.Zero, alpha = rg * (0.30f + 0.26f * beat)) } }
                        translate(bw / 2f, radius * 0.5f) { scale(r, r * 1.1f, Offset.Zero) { drawCircle(specSpot, 1f, Offset.Zero, alpha = rg * (0.26f - 0.24f * beat)) } }
                        translate(bw / 2f, l - radius * 0.5f) { scale(r, r * 1.1f, Offset.Zero) { drawCircle(specSpot, 1f, Offset.Zero, alpha = rg * (0.26f - 0.24f * beat)) } }
                    }
                }
                // contour fantôme : le flou de la vibration
                if (rg > 0.03f) {
                    val e = rg * 3.4f * d * (0.55f + 0.45f * sin(t * 97f + i * 2f))
                    drawRoundRect(p.lit, Offset(-e, -e), Size(bw + e * 2f, l + e * 2f), CornerRadius(radius + e, radius + e), alpha = rg * 0.55f, style = ghostStroke)
                }
                // chevilles dorées dans leur trou
                pin(bw / 2f, l * XY_PIN, d)
                pin(bw / 2f, l * (1f - XY_PIN), d)
            }
        }
    }

    /** Jet de lumière : une comète douce dont la tête est en ([u], [head]) et la queue longue de [tail] (signée). */
    private fun DrawScope.comet(p: BarPaint, u: Float, head: Float, wid: Float, tail: Float, a: Float, d: Float) {
        translate(u, head - tail * 0.42f) {
            scale(wid * 0.62f, abs(tail) * 0.62f + 10f * d, Offset.Zero) { drawCircle(p.comet, 1f, Offset.Zero, alpha = a, blendMode = BlendMode.Plus) }
        }
        translate(u, head) { scale(wid * 0.42f, Offset.Zero) { drawCircle(softDot, 1f, Offset.Zero, alpha = a * 0.9f, colorFilter = p.glowTint, blendMode = BlendMode.Plus) } }
    }

    private fun DrawScope.pin(x: Float, y: Float, d: Float) {
        drawCircle(Color.Black, 5.6f * d, Offset(x + 0.5f * d, y + 0.9f * d), alpha = 0.36f)
        translate(x, y) { scale(4.2f * d, Offset.Zero) { drawCircle(gold, 1f, Offset.Zero) } }
        drawCircle(Color.White, 1.15f * d, Offset(x - 1.3f * d, y - 1.5f * d), alpha = 0.9f)
    }

    private fun DrawScope.ripple(x: Float, y: Float, age: Float, strength: Float, bw: Float) {
        if (age <= 0f || age >= 0.6f) return
        val rt = age / 0.6f
        val fade = 1f - rt
        translate(x, y) {
            scale(bw * (0.30f + easeOut(rt) * 2.8f), Offset.Zero) { drawCircle(whiteRing, 1f, Offset.Zero, alpha = strength * fade * sqrt(fade)) }
        }
    }

    // ------------------------------------------------------------------ repère écran

    /** Traînée arc-en-ciel derrière le doigt pendant un glissando. */
    private fun DrawScope.drawTrails(fx: XyloFx) {
        val d = dp
        val shift = (fx.time * 26f).toInt()
        for (f in 0 until XY_FINGERS) {
            val n = fx.trCount[f]
            if (n < 2) continue
            val base = f * XY_TRAIL_PTS
            val first = (fx.trHead[f] - n + XY_TRAIL_PTS * 2) % XY_TRAIL_PTS
            for (k in 1 until n) {
                val i0 = base + (first + k - 1) % XY_TRAIL_PTS
                val i1 = base + (first + k) % XY_TRAIL_PTS
                val a0 = fx.trailAge(i0)
                val a1 = fx.trailAge(i1)
                if (a0 < 0f || a1 < 0f) continue
                val life = 1f - a1
                val c = rainbow[((k * 2 + shift) % XY_RAINBOW + XY_RAINBOW) % XY_RAINBOW]
                val s = Offset(fx.trX[i0], fx.trY[i0])
                val e = Offset(fx.trX[i1], fx.trY[i1])
                drawLine(c, s, e, (4f + 15f * life) * d, StrokeCap.Round, alpha = 0.22f * life, blendMode = BlendMode.Plus)
                drawLine(c, s, e, (2f + 6f * life) * d, StrokeCap.Round, alpha = 0.62f * life, blendMode = BlendMode.Plus)
                drawLine(Color.White, s, e, (1f + 2f * life) * d, StrokeCap.Round, alpha = 0.80f * life)
            }
        }
    }

    /** La baguette : sa tête ronde vient de toucher la lame et rebondit vers la main. */
    private fun DrawScope.drawMallets(fx: XyloFx) {
        val d = dp
        for (m in 0 until XY_MAX_MALLETS) {
            val b = fx.mlBar[m]
            if (b < 0) continue
            val mt = fx.mlAge[m] / XY_MALLET_S
            val lift = easeOut(mt)
            val alpha = 1f - smooth(0.50f, 1f, mt)
            val ang = fx.mlDir[m] * 40f
            val rad = ang * 0.017453f
            val back = lift * 34f * d
            val x = fx.mlX[m] + sin(rad) * back
            val y = fx.mlY[m] + cos(rad) * back
            val k = (if (mt < 0.10f) 0.90f + mt else 1f) + 0.55f * lift
            // ombre : elle s'écarte et s'adoucit quand la tête remonte
            drawCircle(Color.Black, headR * (1f + 0.5f * lift), Offset(fx.mlX[m] + (4f + 20f * lift) * d, fx.mlY[m] + (7f + 34f * lift) * d), alpha = 0.30f * (1f - lift) * alpha)
            translate(x, y) {
                rotate(-ang, Offset.Zero) {
                    scale(k, Offset.Zero) {
                        drawLine(shaftBrush, Offset(0f, headR * 0.5f), Offset(0f, 118f * d), 6.4f * d, StrokeCap.Round, alpha = alpha)
                        scale(headR, Offset.Zero) { drawCircle(bars[b].head, 1f, Offset.Zero, alpha = alpha) }
                        drawCircle(Color.White, headR * 0.20f, Offset(-headR * 0.34f, -headR * 0.38f), alpha = 0.85f * alpha)
                    }
                }
            }
            // l'impact : un éclat bref sous la tête
            if (mt < 0.22f) {
                val f = 1f - mt / 0.22f
                translate(fx.mlX[m], fx.mlY[m]) { scale(headR * (1.2f + 2.4f * (1f - f)), Offset.Zero) { drawCircle(softDot, 1f, Offset.Zero, alpha = f * 0.9f, blendMode = BlendMode.Plus) } }
            }
        }
    }

    private fun DrawScope.drawSparks(fx: XyloFx) {
        val d = dp
        for (s in 0 until XY_MAX_SPARKS) {
            val kind = fx.spKind[s]
            if (kind < 0) continue
            val lt = fx.spAge[s] / fx.spLife[s]
            val a = if (lt < 0.10f) lt / 0.10f else 1f - (lt - 0.10f) / 0.90f
            val ci = fx.spCol[s]
            val color = if (ci < XY_BARS) bars[ci].spark else if (ci == XY_COL_WHITE) Color.White else rainbow[(ci - XY_COL_RAINBOW) % XY_RAINBOW]
            val sz = fx.spSize[s] * (0.60f + 0.40f * sin(lt * 3.1416f))
            translate(fx.spX[s], fx.spY[s]) {
                when (kind) {
                    0 -> {
                        scale(sz * 1.7f, Offset.Zero) { drawCircle(softDot, 1f, Offset.Zero, alpha = a * 0.45f, blendMode = BlendMode.Plus) }
                        rotate(fx.spRot[s], Offset.Zero) { scale(sz, Offset.Zero) { drawPath(starPath, color, alpha = a) } }
                    }
                    1 -> {
                        drawCircle(color, sz * 0.42f, Offset.Zero, alpha = a)
                        drawCircle(Color.White, sz * 0.15f, Offset(-sz * 0.12f, -sz * 0.14f), alpha = a * 0.9f)
                    }
                    2 -> rotate(fx.spRot[s], Offset.Zero) {
                        scale(sz * 1.15f, Offset.Zero) {
                            drawPath(notePath, Color(0xFF2A1B4D), alpha = a * 0.55f, style = noteEdge)
                            drawPath(notePath, color, alpha = a)
                        }
                    }
                    else -> rotate(fx.spRot[s], Offset.Zero) {
                        // confetti : il se retourne en tombant
                        scale(sz, sz * (0.25f + 0.75f * abs(cos(fx.spRot[s] * 0.035f))), Offset.Zero) { drawRect(color, Offset(-0.5f, -0.32f), Size(1f, 0.64f), alpha = a) }
                    }
                }
            }
        }
    }

    private val noteEdge = Stroke(0.22f)

    // ------------------------------------------------------------------ décor

    private var stageW = 0f
    private var stageH = 0f
    private var sky = none
    private val orbs = arrayOf(
        Brush.radialGradient(0f to Color(0xFFFF9BD2).copy(alpha = 0.75f), 0.5f to Color(0xFFFF9BD2).copy(alpha = 0.26f), 1f to Color(0xFFFF9BD2).copy(alpha = 0f), center = Offset.Zero, radius = 1f),
        Brush.radialGradient(0f to Color(0xFF8FE9FF).copy(alpha = 0.75f), 0.5f to Color(0xFF8FE9FF).copy(alpha = 0.26f), 1f to Color(0xFF8FE9FF).copy(alpha = 0f), center = Offset.Zero, radius = 1f),
        Brush.radialGradient(0f to Color(0xFFFFE08A).copy(alpha = 0.75f), 0.5f to Color(0xFFFFE08A).copy(alpha = 0.26f), 1f to Color(0xFFFFE08A).copy(alpha = 0f), center = Offset.Zero, radius = 1f),
        Brush.radialGradient(0f to Color(0xFFB9A4FF).copy(alpha = 0.75f), 0.5f to Color(0xFFB9A4FF).copy(alpha = 0.26f), 1f to Color(0xFFB9A4FF).copy(alpha = 0f), center = Offset.Zero, radius = 1f)
    )
    private val pool = Brush.radialGradient(
        0f to Color(0xFFC9A6FF).copy(alpha = 0.55f), 0.55f to Color(0xFF9B7BE8).copy(alpha = 0.18f), 1f to Color(0xFF9B7BE8).copy(alpha = 0f),
        center = Offset.Zero, radius = 1f
    )
    private val conePath = Path().apply { moveTo(0f, 0f); lineTo(0.30f, 1f); lineTo(-0.30f, 1f); close() }
    private val coneBrush = Brush.verticalGradient(0f to Color.White.copy(alpha = 0.85f), 1f to Color.White.copy(alpha = 0f), startY = 0f, endY = 1f)
    private val ribbon = Path()
    private var ribbonStroke = Stroke(1f)

    /** Le décor plein écran : crépuscule, lucioles, étoiles ; projecteurs et aurore quand la fièvre monte. */
    fun DrawScope.drawStage(fx: XyloFx, density: Float, warm: Boolean) {
        val w = size.width
        val h = size.height
        if (w != stageW || h != stageH) {
            stageW = w; stageH = h
            sky = Brush.verticalGradient(
                0f to Color(0xFF15103D), 0.34f to Color(0xFF2A1D62), 0.66f to Color(0xFF4B2E86),
                0.88f to Color(0xFF7B44A0), 1f to Color(0xFFB65C9C), startY = 0f, endY = h
            )
            ribbonStroke = Stroke(30f * density, cap = StrokeCap.Round)
        }
        val t = fx.time
        val fever = fx.fever
        val pulse = fx.pulse
        drawRect(sky)
        if (warm) drawRect(Color(0xFFFF9A4A), alpha = 0.10f)
        // nappe de lumière derrière l'instrument : elle respire avec le jeu
        translate(w / 2f, h * 0.56f) {
            scale(max(w, h) * 0.62f, Offset.Zero) { drawCircle(pool, 1f, Offset.Zero, alpha = (0.50f + 0.30f * fever + 0.12f * pulse).coerceAtMost(1f)) }
        }
        // étoiles
        for (i in 0 until 44) {
            val x = frac(i * 0.6180339f + 0.13f) * w
            val y = frac(i * 0.7548777f + 0.31f) * h
            val tw = 0.5f + 0.5f * sin(t * (1.1f + frac(i * 0.37f) * 2.2f + fever * 3f) + i * 1.7f)
            drawCircle(Color.White, (0.9f + frac(i * 0.913f) * 1.3f) * density, Offset(x, y), alpha = (0.18f + 0.55f * tw) * (0.7f + 0.3f * fever))
        }
        // lucioles : de gros points de lumière flous qui dérivent
        for (i in 0 until 14) {
            val bx = frac(i * 0.381966f + 0.07f)
            val by = frac(i * 0.5698403f + 0.41f)
            val x = (bx + 0.05f * sin(t * (0.11f + 0.05f * (i % 4)) + i)) * w
            val y = (by + 0.04f * cos(t * (0.09f + 0.04f * (i % 3)) + i * 2.3f)) * h
            val r = (26f + 44f * frac(i * 0.271f)) * density * (1f + 0.10f * pulse)
            val a = (0.10f + 0.07f * sin(t * 0.7f + i * 1.3f) + 0.30f * fever + 0.10f * pulse).coerceIn(0f, 0.62f)
            translate(x, y) { scale(r, Offset.Zero) { drawCircle(orbs[i % 4], 1f, Offset.Zero, alpha = a, blendMode = BlendMode.Plus) } }
        }
        // projecteurs de fête : des pinceaux de lumière qui se balancent lentement depuis le haut
        val spot = smooth(0.30f, 0.80f, fever)
        if (spot > 0.01f) {
            val len = h * 1.05f
            for (i in 0 until 4) {
                val x = w * (0.10f + 0.80f * i / 3f)
                val ang = sin(t * (0.55f + 0.12f * i) + i * 1.9f) * 20f
                val ci = ((i * 6 + (t * 3f).toInt()) % XY_RAINBOW + XY_RAINBOW) % XY_RAINBOW
                translate(x, -h * 0.04f) {
                    rotate(ang, Offset.Zero) {
                        scale(len, len, Offset.Zero) { drawPath(conePath, coneBrush, alpha = spot * 0.20f, colorFilter = rainbowTint[ci], blendMode = BlendMode.Plus) }
                    }
                }
            }
        }
        // aurore : trois rubans de couleur ondulent en travers du ciel
        val aur = smooth(0.50f, 0.95f, fever)
        if (aur > 0.01f) {
            for (r in 0 until 3) {
                val baseY = h * (0.16f + 0.30f * r)
                ribbon.reset()
                for (k in 0..18) {
                    val x = w * (k / 18f) * 1.1f - w * 0.05f
                    val y = baseY + sin(k * 0.55f + t * (0.9f + 0.25f * r) + r * 2.1f) * h * 0.045f + cos(k * 0.21f - t * 0.6f) * h * 0.03f
                    if (k == 0) ribbon.moveTo(x, y) else ribbon.lineTo(x, y)
                }
                val ci = ((r * 8 + (t * 4f).toInt()) % XY_RAINBOW + XY_RAINBOW) % XY_RAINBOW
                drawPath(ribbon, rainbow[ci], alpha = aur * 0.16f, style = ribbonStroke, blendMode = BlendMode.Plus)
            }
        }
    }

    private fun frac(x: Float) = x - x.toInt()
}

/** Décor plein écran du xylophone (derrière l'en-tête et l'instrument). */
@Composable
internal fun XyloBackdrop(fx: XyloFx, real: Boolean, modifier: Modifier = Modifier) {
    val density = LocalDensity.current.density
    val skin = remember { XyloSkin() }
    Canvas(modifier) {
        fx.tick // lecture : redessine à chaque image
        with(skin) { drawStage(fx, density, real) }
    }
}

/**
 * L'instrument et ses effets. [fx] est animé ici : une horloge tourne tant que l'écran est affiché
 * (le décor vit même quand on ne joue pas).
 */
@Composable
internal fun XyloInstrument(fx: XyloFx, real: Boolean, modifier: Modifier = Modifier) {
    val density = LocalDensity.current.density
    val skin = remember { XyloSkin() }
    LaunchedEffect(fx) {
        var last = 0L
        val onFrame: (Long) -> Unit = { now ->
            val dt = if (last == 0L) 1f / 60f else ((now - last) / 1e9f).coerceIn(0.001f, 0.034f)
            last = now
            fx.step(dt)
            fx.tick++
        }
        while (true) withFrameNanos(onFrame)
    }
    Box(modifier) {
        // Le cadre ne bouge pas : dessiné une fois dans une texture, puis simplement recollé.
        Canvas(Modifier.matchParentSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            fx.layout(size.width, size.height, density)
            skin.ensure(fx.lay, real)
            with(skin) { drawFrame(fx.lay) }
        }
        Canvas(Modifier.matchParentSize()) {
            fx.tick // lecture : redessine à chaque image
            fx.layout(size.width, size.height, density)
            skin.ensure(fx.lay, real)
            with(skin) { drawLive(fx) }
        }
    }
}
