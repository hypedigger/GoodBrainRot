package com.goodbrainrot.app.ui.little

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.goodbrainrot.app.ui.CutPaper
import com.goodbrainrot.app.ui.QuizPaper
import com.goodbrainrot.app.ui.ShapeKind
import com.goodbrainrot.app.ui.Trimmed
import com.goodbrainrot.app.ui.goldStar
import com.goodbrainrot.app.ui.shapePath
import com.goodbrainrot.app.ui.trimmed
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// ===========================================================================
// Les choses que l'on attrape dans « Petites mains », dessinées une fois pour toutes dans une image (avec leur ombre
// floue) : la table n'a plus qu'à les poser, les tourner et les écraser, même sur un petit téléphone.
// ===========================================================================

/** Laines des chaussettes, couleurs des anneaux et des formes (il y en a [WOOLS]). */
internal val WOOL = listOf(Color(0xFFF2566F), Color(0xFF4A97F5), Color(0xFFFFC42E), Color(0xFF3CC47C), Color(0xFFA06BF0), Color(0xFFFF9440))
internal val SORT_INK = mapOf("red" to Color(0xFFE94B4B), "blue" to Color(0xFF3B8EEA), "yellow" to Color(0xFFFFCB2E), "green" to Color(0xFF45B65A))
internal val WoodLight = Color(0xFFE9BE86)
internal val WoodDark = Color(0xFF9A6538)
private val ShadowInk = 0xFF3C2814.toInt()

internal fun Color.dark(k: Float = 0.38f) = lerp(this, Color(0xFF33203F), k)
internal fun Color.light(k: Float = 0.4f) = lerp(this, Color.White, k)

/** Une image prête à poser : [w] × [h] est la taille de la chose, l'image déborde de [pad] tout autour. */
internal class Sprite(val image: ImageBitmap, val shadow: ImageBitmap, val shadowAt: Offset, val w: Float, val h: Float, val pad: Float)

/** Dessine une chose de [w] × [h] pixels dans une image, et prépare son ombre. */
internal fun bake(w: Float, h: Float, dp: Float, pad: Float = 5f * dp, blur: Float = 4f * dp, draw: DrawScope.() -> Unit): Sprite {
    val img = picture(ceil(w + 2 * pad).toInt(), ceil(h + 2 * pad).toInt(), dp) { translate(pad, pad) { draw() } }
    val at = IntArray(2)
    val soft = android.graphics.Paint().apply { maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL) }
    val alpha = img.asAndroidBitmap().extractAlpha(soft, at)
    val shade = Bitmap.createBitmap(alpha.width, alpha.height, Bitmap.Config.ARGB_8888)
    android.graphics.Canvas(shade).drawBitmap(alpha, 0f, 0f, android.graphics.Paint().apply { color = ShadowInk })
    return Sprite(img, shade.asImageBitmap(), Offset(at[0] - pad, at[1] - pad), w, h, pad)
}

internal fun picture(w: Int, h: Int, dp: Float, draw: DrawScope.() -> Unit): ImageBitmap {
    val img = ImageBitmap(w.coerceAtLeast(1), h.coerceAtLeast(1))
    CanvasDrawScope().draw(Density(dp), LayoutDirection.Ltr, Canvas(img), Size(img.width.toFloat(), img.height.toFloat()), draw)
    return img
}

/** Un dessin de l'appli, sans ses marges. */
internal fun loadArt(context: Context, name: String): Trimmed? {
    val id = context.resources.getIdentifier(name, "drawable", context.packageName)
    if (id == 0) return null
    val d = context.resources.getDrawable(id, null)
    if (d is android.graphics.drawable.BitmapDrawable) return trimmed(context, id)
    // dessin vectoriel : il devient une image comme les autres
    val bmp = Bitmap.createBitmap(360, 360, Bitmap.Config.ARGB_8888)
    d.setBounds(0, 0, 360, 360); d.draw(android.graphics.Canvas(bmp))
    var x0 = 360; var y0 = 360; var x1 = 0; var y1 = 0
    for (y in 0 until 360) for (x in 0 until 360) if ((bmp.getPixel(x, y) ushr 24) > 24) { x0 = minOf(x0, x); x1 = maxOf(x1, x); y0 = minOf(y0, y); y1 = maxOf(y1, y) }
    return Trimmed(bmp.asImageBitmap(), IntOffset(x0, y0), IntSize(x1 - x0 + 1, y1 - y0 + 1))
}

/** [art] tenu dans une boîte de [side] pixels de côté. */
internal fun artSprite(art: Trimmed, side: Float, dp: Float): Sprite {
    val k = side / maxOf(art.size.width, art.size.height)
    val w = art.size.width * k; val h = art.size.height * k
    return bake(w, h, dp) { artIn(art, 0f, 0f, w, h) }
}
internal fun DrawScope.artIn(art: Trimmed, x: Float, y: Float, w: Float, h: Float, alpha: Float = 1f) =
    drawImage(art.image, art.offset, art.size, IntOffset(x.roundToInt(), y.roundToInt()), IntSize(w.roundToInt(), h.roundToInt()), alpha, filterQuality = FilterQuality.High)

// ---------------------------------------------------------------------------
// Traits communs : liseré de papier blanc, contour au crayon, hachures
// ---------------------------------------------------------------------------

/** Remplit [path] comme un autocollant colorié au crayon gras, dans une boîte haute de [h]. */
private fun DrawScope.crayon(path: Path, color: Color, h: Float, line: Float, inside: DrawScope.() -> Unit = {}) {
    drawPath(path, Color.White, style = Stroke(line * 3.6f, join = StrokeJoin.Round))
    drawPath(path, Brush.verticalGradient(listOf(color.light(0.24f), color), startY = 0f, endY = h))
    clipPath(path) { inside(); hatch(h) }
    drawPath(path, color.dark(), style = Stroke(line, join = StrokeJoin.Round))
}

/** Le grain du crayon : des traits penchés, à peine visibles. */
private fun DrawScope.hatch(h: Float) {
    val step = h * 0.055f
    var x = -h
    var k = 0
    while (x < size.width + h) {
        drawLine(Color.White, Offset(x, h * 1.05f), Offset(x + h * 0.62f, -h * 0.05f), step * (0.28f + 0.16f * (k % 3)), StrokeCap.Round, alpha = 0.13f + 0.05f * (k % 2))
        x += step * (1.5f + 0.5f * (k * 7 % 3)); k++
    }
}

internal fun heartPath(c: Offset, w: Float) = shapePath(ShapeKind.HEART, c, w)

// ---------------------------------------------------------------------------
// Chaussettes et moufles, accrochées par le haut
// ---------------------------------------------------------------------------

/** Largeur / hauteur d'une chaussette ou d'une moufle. */
internal const val SOCK_ASPECT = 0.80f

/** Contour dans une boîte [w] × [h], pointe à droite. */
internal fun sockPath(kind: SockKind, w: Float, h: Float): Path = Path().apply {
    fun m(x: Float, y: Float) = moveTo(x * w, y * h)
    fun l(x: Float, y: Float) = lineTo(x * w, y * h)
    fun c(a: Float, b: Float, d: Float, e: Float, x: Float, y: Float) = cubicTo(a * w, b * h, d * w, e * h, x * w, y * h)
    if (kind == SockKind.SOCK) {
        m(0.08f, 0.03f); l(0.62f, 0.03f); l(0.62f, 0.46f)
        c(0.64f, 0.58f, 0.99f, 0.56f, 0.99f, 0.78f); c(0.99f, 0.95f, 0.86f, 0.98f, 0.72f, 0.98f)
        c(0.52f, 0.98f, 0.34f, 0.98f, 0.24f, 0.92f); c(0.06f, 0.82f, 0.04f, 0.72f, 0.06f, 0.56f); close()
    } else {
        m(0.16f, 0.03f); l(0.70f, 0.03f); l(0.70f, 0.26f)
        c(0.72f, 0.34f, 0.80f, 0.28f, 0.88f, 0.33f); c(1.02f, 0.42f, 0.98f, 0.60f, 0.78f, 0.66f)
        c(0.80f, 0.88f, 0.66f, 0.98f, 0.42f, 0.98f); c(0.16f, 0.98f, 0.06f, 0.84f, 0.06f, 0.60f); c(0.06f, 0.42f, 0.16f, 0.38f, 0.16f, 0.26f); close()
    }
}

/** [mirror] : la jumelle, pointe à gauche. */
internal fun sockSprite(look: SockLook, h: Float, mirror: Boolean, dp: Float): Sprite {
    val w = h * SOCK_ASPECT
    return bake(w, h, dp) {
        scale(if (mirror) -1f else 1f, 1f, Offset(w / 2f, h / 2f)) { sock(look, w, h) }
    }
}

private fun DrawScope.sock(look: SockLook, w: Float, h: Float) {
    val wool = WOOL[look.color]; val second = if (look.color == 2) Color(0xFFF2566F) else Color(0xFFFFF3D6)
    val line = h * 0.020f
    crayon(sockPath(look.kind, w, h), wool, h, line) {
        val top = h * 0.24f
        when (look.pattern) {
            SockPattern.PLAIN -> {}
            SockPattern.STRIPES -> for (k in 0..5) drawRect(second, Offset(0f, top + h * (0.05f + 0.145f * k)), Size(w, h * 0.062f))
            SockPattern.DOTS -> for (r in 0..5) for (c in 0..5) drawCircle(second, h * 0.036f, Offset(w * (0.04f + 0.21f * c + 0.105f * (r % 2)), top + h * (0.09f + 0.135f * r)))
            SockPattern.ZIGZAG -> for (k in 0..3) drawPath(Path().apply {
                val y = top + h * (0.13f + 0.20f * k)
                moveTo(-w * 0.1f, y)
                for (i in 0..12) lineTo(w * (i * 0.1f - 0.02f), y + (if (i % 2 == 0) -1 else 1) * h * 0.035f)
            }, second, style = Stroke(h * 0.034f, join = StrokeJoin.Round))
            SockPattern.HEARTS -> for (r in 0..3) for (c in 0..3) drawPath(heartPath(Offset(w * (0.08f + 0.30f * c + 0.15f * (r % 2)), top + h * (0.13f + 0.19f * r)), h * 0.145f), second)
            SockPattern.STARS -> for (r in 0..3) for (c in 0..3) drawPath(goldStar(Offset(w * (0.08f + 0.30f * c + 0.15f * (r % 2)), top + h * (0.13f + 0.19f * r)), h * 0.066f), second)
            SockPattern.CHECKS -> for (r in 0..8) for (c in 0..8) if ((r + c) % 2 == 0) drawRect(second, Offset(w * 0.142f * c, top + h * 0.114f * r), Size(w * 0.142f, h * 0.114f), alpha = 0.85f)
        }
        // talon et pointe d'une chaussette unie ou à motifs : une laine plus foncée
        if (look.kind == SockKind.SOCK) {
            drawCircle(wool.dark(0.22f), h * 0.17f, Offset(w * 0.02f, h * 0.88f))
            drawCircle(wool.dark(0.22f), h * 0.20f, Offset(w * 1.04f, h * 0.84f))
        }
        // le bord en côtes
        drawRect(wool.light(0.45f), Offset.Zero, Size(w, h * 0.20f))
        var x = 0f
        while (x < w) { drawLine(wool.dark(0.12f), Offset(x, h * 0.05f), Offset(x, h * 0.185f), h * 0.012f, StrokeCap.Round, alpha = 0.55f); x += w * 0.075f }
        drawLine(wool.dark(0.3f), Offset(0f, h * 0.20f), Offset(w, h * 0.20f), line * 0.9f)
    }
}

/** La place d'une chose : sa silhouette en papier pâle, bordée de pointillés. */
internal fun DrawScope.waiting(path: Path, dp: Float, glow: Float = 0f) {
    drawPath(path, Color.White, alpha = 0.42f + 0.3f * glow)
    drawPath(path, lerp(Color(0xFF8F84A8), Color(0xFFFFB400), glow), style = Stroke((2.2f + 1.6f * glow) * dp, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f * dp, 6f * dp))))
}

/** Pince à linge en bois, qui mord la corde en [at]. */
internal fun DrawScope.clothesPeg(at: Offset, dp: Float, k: Float = 1f) {
    val w = 9f * dp * k; val h = 27f * dp * k
    val o = Offset(at.x - w / 2f, at.y - h * 0.42f)
    drawRoundRect(Color.White, o - Offset(1.6f * dp, 1.6f * dp), Size(w + 3.2f * dp, h + 3.2f * dp), CornerRadius(4.5f * dp * k))
    drawRoundRect(Brush.horizontalGradient(listOf(WoodLight.light(0.35f), WoodLight), startX = o.x, endX = o.x + w), o, Size(w, h), CornerRadius(3.4f * dp * k))
    drawRoundRect(WoodDark, o, Size(w, h), CornerRadius(3.4f * dp * k), style = Stroke(1.3f * dp))
    drawLine(WoodDark, Offset(at.x, o.y + h * 0.55f), Offset(at.x, o.y + h), 1.3f * dp)
    drawLine(Color(0xFF8D949E), Offset(o.x - 1f * dp, o.y + h * 0.42f), Offset(o.x + w + 1f * dp, o.y + h * 0.42f), 2.6f * dp * k, StrokeCap.Round)
}

/** Poteau de bois où s'attachent les cordes, de [y0] à [y1]. */
internal fun DrawScope.pole(x: Float, y0: Float, y1: Float, dp: Float) {
    val w = 11f * dp
    drawRoundRect(Color(0x333C2814), Offset(x - w / 2f + 2f * dp, y0 + 4f * dp), Size(w, y1 - y0), CornerRadius(w / 2f))
    drawRoundRect(Brush.horizontalGradient(listOf(WoodLight.light(0.25f), WoodLight.dark(0.12f)), startX = x - w / 2f, endX = x + w / 2f), Offset(x - w / 2f, y0), Size(w, y1 - y0), CornerRadius(w / 2f))
    drawRoundRect(WoodDark, Offset(x - w / 2f, y0), Size(w, y1 - y0), CornerRadius(w / 2f), style = Stroke(1.6f * dp))
    drawCircle(WOOL[0], 8f * dp, Offset(x, y0)); drawCircle(WOOL[0].dark(), 8f * dp, Offset(x, y0), style = Stroke(1.6f * dp))
    drawCircle(Color.White, 2.2f * dp, Offset(x - 2.6f * dp, y0 - 2.8f * dp), alpha = 0.8f)
}

// ---------------------------------------------------------------------------
// Jouets à trier, paniers
// ---------------------------------------------------------------------------

/** Un jouet uni, de la couleur à trouver ; chaque sorte a sa forme et son relief. */
internal fun toySprite(shape: ToyShape, color: Color, side: Float, dp: Float): Sprite = bake(side, side, dp) {
    val s = side; val c = Offset(s / 2f, s / 2f); val line = s * 0.028f
    fun shine(x: Float, y: Float, r: Float) = drawOval(Color.White, Offset(s * x, s * y), Size(s * r, s * r * 0.62f), alpha = 0.6f)
    when (shape) {
        ToyShape.BALL -> {
            crayon(Path().apply { addOval(Rect(c, s * 0.46f)) }, color, s, line) {
                for (k in 0..1) drawPath(Path().apply {
                    val d = if (k == 0) -1 else 1
                    moveTo(s * 0.5f, -s * 0.02f); cubicTo(s * (0.5f + d * 0.10f), s * 0.3f, s * (0.5f + d * 0.10f), s * 0.7f, s * 0.5f, s * 1.02f)
                    cubicTo(s * (0.5f + d * 0.34f), s * 0.7f, s * (0.5f + d * 0.34f), s * 0.3f, s * 0.5f, -s * 0.02f); close()
                }, color.light(0.62f))
            }
            shine(0.20f, 0.14f, 0.20f)
        }
        ToyShape.CUBE -> {
            // un cube vu de trois quarts : dessus clair, côté foncé
            fun face(vararg p: Float) = Path().apply { moveTo(p[0] * s, p[1] * s); for (i in 2 until p.size step 2) lineTo(p[i] * s, p[i + 1] * s); close() }
            val all = face(0.08f, 0.30f, 0.36f, 0.08f, 0.94f, 0.08f, 0.94f, 0.68f, 0.66f, 0.94f, 0.08f, 0.94f)
            crayon(all, color, s, line)
            drawPath(face(0.08f, 0.30f, 0.36f, 0.08f, 0.94f, 0.08f, 0.66f, 0.30f), color.light(0.45f))
            drawPath(face(0.66f, 0.30f, 0.94f, 0.08f, 0.94f, 0.68f, 0.66f, 0.94f), color.dark(0.2f))
            for (p in listOf(face(0.08f, 0.30f, 0.66f, 0.30f, 0.66f, 0.94f), face(0.66f, 0.30f, 0.94f, 0.08f))) drawPath(p, color.dark(), style = Stroke(line * 0.8f, join = StrokeJoin.Round), alpha = 0.55f)
            drawPath(all, color.dark(), style = Stroke(line, join = StrokeJoin.Round))
            drawPath(goldStar(Offset(s * 0.37f, s * 0.62f), s * 0.17f), color.light(0.7f))
        }
        ToyShape.STAR -> { crayon(shapePath(ShapeKind.STAR, Offset(s / 2f, s * 0.53f), s * 1.08f), color, s, line); shine(0.36f, 0.32f, 0.13f) }
        ToyShape.HEART -> { crayon(heartPath(Offset(s / 2f, s * 0.53f), s * 1.10f), color, s, line); shine(0.20f, 0.20f, 0.17f) }
        ToyShape.BUTTON -> {
            crayon(Path().apply { addOval(Rect(c, s * 0.46f)) }, color, s, line)
            drawCircle(color.dark(0.18f), s * 0.33f, c, style = Stroke(s * 0.035f))
            for (x in listOf(-1, 1)) for (y in listOf(-1, 1)) { drawCircle(Color.White, s * 0.062f, c + Offset(x * s * 0.105f, y * s * 0.105f)); drawCircle(color.dark(), s * 0.062f, c + Offset(x * s * 0.105f, y * s * 0.105f), style = Stroke(line * 0.8f)) }
            shine(0.17f, 0.13f, 0.18f)
        }
        ToyShape.KITE -> {
            val p = Path().apply { moveTo(s * 0.5f, s * 0.02f); lineTo(s * 0.90f, s * 0.36f); lineTo(s * 0.5f, s * 0.88f); lineTo(s * 0.10f, s * 0.36f); close() }
            val tail = Path().apply { moveTo(s * 0.5f, s * 0.86f); cubicTo(s * 0.62f, s * 0.90f, s * 0.60f, s * 0.98f, s * 0.78f, s * 0.95f) }
            drawPath(tail, Color.White, style = Stroke(line * 4.5f, cap = StrokeCap.Round)); drawPath(tail, color.dark(), style = Stroke(line * 1.5f, cap = StrokeCap.Round))
            crayon(p, color, s, line) {
                drawPath(Path().apply { moveTo(s * 0.5f, 0f); lineTo(s * 0.92f, s * 0.36f); lineTo(s * 0.5f, s * 0.36f); close() }, color.light(0.5f))
                drawPath(Path().apply { moveTo(s * 0.5f, s * 0.9f); lineTo(s * 0.08f, s * 0.36f); lineTo(s * 0.5f, s * 0.36f); close() }, color.dark(0.14f))
            }
        }
    }
}

internal fun shapeSprite(kind: ShapeKind, color: Color, side: Float, dp: Float): Sprite = bake(side, side, dp) {
    crayon(shapePath(kind, Offset(side / 2f, side * (if (kind == ShapeKind.TRIANGLE) 0.54f else 0.51f)), side * 1.08f), color, side, side * 0.028f)
    if (kind == ShapeKind.CIRCLE || kind == ShapeKind.SQUARE) drawOval(Color.White, Offset(side * 0.22f, side * 0.19f), Size(side * 0.18f, side * 0.11f), alpha = 0.6f)
}

/** Le fond d'un panier : l'ouverture sombre et le bord arrière. */
internal fun DrawScope.basketBack(w: Float, h: Float, color: Color, line: Float) {
    val rim = Rect(w * 0.02f, h * 0.02f, w * 0.98f, h * 0.36f)
    drawOval(Color.White, rim.topLeft - Offset(line * 1.6f, line * 1.6f), Size(rim.width + line * 3.2f, rim.height + line * 3.2f))
    drawOval(Brush.verticalGradient(listOf(color.dark(0.55f), color.dark(0.25f)), startY = rim.top, endY = rim.bottom), rim.topLeft, rim.size)
    drawOval(color.dark(), rim.topLeft, rim.size, style = Stroke(line * 2.6f))
}

/** Le devant d'un panier tressé ; [w] × [h] comme son fond. */
internal fun DrawScope.basketFront(w: Float, h: Float, color: Color, line: Float) {
    val y = h * 0.19f
    val body = Path().apply {
        moveTo(w * 0.02f, y); cubicTo(w * 0.04f, h * 0.42f, w * 0.96f, h * 0.42f, w * 0.98f, y)
        lineTo(w * 0.86f, h * 0.88f); cubicTo(w * 0.82f, h * 0.99f, w * 0.18f, h * 0.99f, w * 0.14f, h * 0.88f); close()
    }
    crayon(body, color, h, line) {
        // l'osier : des brins qui passent dessus-dessous, une rangée sur deux décalée
        val rows = 6; val cols = 9
        for (r in 0 until rows) for (k in -1 until cols) {
            val rh = (h - y) / rows * 0.94f; val bw = w / cols
            val x = (k + (if (r % 2 == 0) 0f else 0.5f)) * bw
            val u = ((x + bw / 2f) / w - 0.5f) * 2f
            val top = y + h * 0.13f * (1f - u * u) + r * rh * 0.92f
            drawRoundRect(if ((r + k) % 2 == 0) color.light(0.30f) else color.light(0.10f), Offset(x + bw * 0.05f, top + rh * 0.08f), Size(bw * 0.9f, rh * 0.80f), CornerRadius(rh * 0.4f))
            drawRoundRect(color.dark(0.28f), Offset(x + bw * 0.05f, top + rh * 0.08f), Size(bw * 0.9f, rh * 0.80f), CornerRadius(rh * 0.4f), style = Stroke(line * 0.7f), alpha = 0.6f)
        }
    }
    // le bord avant, plus épais
    val lip = Path().apply { moveTo(w * 0.02f, y); cubicTo(w * 0.04f, h * 0.42f, w * 0.96f, h * 0.42f, w * 0.98f, y) }
    drawPath(lip, color.dark(), style = Stroke(line * 6.6f, cap = StrokeCap.Round))
    drawPath(lip, color.light(0.22f), style = Stroke(line * 4.4f, cap = StrokeCap.Round))
}

// ---------------------------------------------------------------------------
// Coussins et anneaux
// ---------------------------------------------------------------------------

/** Un coussin dodu, un bouton au milieu et un pompon à chaque coin. */
internal fun cushionSprite(w: Float, h: Float, color: Color, dp: Float): Sprite = bake(w, h, dp) {
    val line = h * 0.05f
    for (x in listOf(0.045f, 0.955f)) for (y in listOf(0.16f, 0.86f)) {
        drawCircle(Color.White, h * 0.15f, Offset(w * x, h * y)); drawCircle(color.light(0.5f), h * 0.115f, Offset(w * x, h * y)); drawCircle(color.dark(), h * 0.115f, Offset(w * x, h * y), style = Stroke(line * 0.8f))
    }
    val p = Path().apply {
        moveTo(w * 0.05f, h * 0.16f); cubicTo(w * 0.25f, h * -0.02f, w * 0.75f, h * -0.02f, w * 0.95f, h * 0.16f)
        cubicTo(w * 1.01f, h * 0.36f, w * 1.01f, h * 0.66f, w * 0.95f, h * 0.86f)
        cubicTo(w * 0.75f, h * 1.02f, w * 0.25f, h * 1.02f, w * 0.05f, h * 0.86f); cubicTo(w * -0.01f, h * 0.66f, w * -0.01f, h * 0.36f, w * 0.05f, h * 0.16f); close()
    }
    crayon(p, color, h, line) {
        for (k in 0..6) drawLine(color.light(0.5f), Offset(w * (0.02f + 0.16f * k), 0f), Offset(w * (0.02f + 0.16f * k), h), w * 0.035f, alpha = 0.55f)
    }
    drawCircle(color.dark(0.25f), h * 0.10f, Offset(w / 2f, h * 0.5f)); drawCircle(Color.White, h * 0.03f, Offset(w / 2f - h * 0.03f, h * 0.47f), alpha = 0.8f)
}

/** Un anneau de bois peint, vu de face. */
internal fun ringSprite(w: Float, h: Float, color: Color, dp: Float): Sprite = bake(w, h, dp) {
    val line = h * 0.055f
    crayon(Path().apply { addRoundRect(RoundRect(Rect(0f, 0f, w, h), CornerRadius(h * 0.48f))) }, color, h, line) {
        drawRect(color.dark(0.20f), Offset(0f, h * 0.70f), Size(w, h * 0.3f), alpha = 0.6f)
    }
    drawRoundRect(Color.White, Offset(h * 0.42f, h * 0.17f), Size(w - h * 1.7f, h * 0.13f), CornerRadius(h * 0.07f), alpha = 0.6f)
    drawCircle(Color.White, h * 0.065f, Offset(w - h * 0.85f, h * 0.235f), alpha = 0.6f)
}

// ---------------------------------------------------------------------------
// Pièces de puzzle
// ---------------------------------------------------------------------------

/** Débord d'un tenon, en fraction du côté d'une pièce. */
internal const val TAB = 0.235f

/** Contour de la pièce ([c], [r]) dont le coin haut gauche est à l'origine, côté [s]. */
internal fun piecePath(j: Jigsaw, c: Int, r: Int, s: Float): Path = Path().apply {
    moveTo(0f, 0f)
    // un côté, de (x0, y0) à (x1, y1) ; (nx, ny) montre le dehors de la pièce
    fun side(x0: Float, y0: Float, x1: Float, y1: Float, nx: Float, ny: Float, out: Int) {
        if (out == 0) { lineTo(x1, y1); return }
        val dx = x1 - x0; val dy = y1 - y0
        fun x(u: Float, v: Float) = x0 + dx * u + nx * v * s * out
        fun y(u: Float, v: Float) = y0 + dy * u + ny * v * s * out
        fun to(a: Float, b: Float, d: Float, e: Float, u: Float, v: Float) = cubicTo(x(a, b), y(a, b), x(d, e), y(d, e), x(u, v), y(u, v))
        lineTo(x(0.34f, 0f), y(0.34f, 0f))
        to(0.44f, 0f, 0.42f, 0.05f, 0.39f, 0.09f)
        to(0.33f, 0.17f, 0.39f, TAB, 0.5f, TAB)
        to(0.61f, TAB, 0.67f, 0.17f, 0.61f, 0.09f)
        to(0.58f, 0.05f, 0.56f, 0f, 0.66f, 0f)
        lineTo(x1, y1)
    }
    side(0f, 0f, s, 0f, 0f, -1f, j.top(c, r))
    side(s, 0f, s, s, 1f, 0f, j.right(c, r))
    side(s, s, 0f, s, 0f, 1f, j.bottom(c, r))
    side(0f, s, 0f, 0f, -1f, 0f, j.left(c, r))
    close()
}

/** Une pièce de carton découpée dans [photo] (déjà à la taille du puzzle). */
internal fun pieceSprite(photo: ImageBitmap, j: Jigsaw, c: Int, r: Int, s: Float, dp: Float): Sprite = bake(s, s, dp, pad = s * TAB + 4f * dp) {
    val p = piecePath(j, c, r, s)
    clipPath(p) {
        drawImage(photo, Offset(-c * s, -r * s))
        // la tranche du carton : claire en haut à gauche, sombre en bas à droite
        translate(1.4f * dp, 1.4f * dp) { drawPath(p, Color.White, style = Stroke(2.6f * dp), alpha = 0.55f) }
        translate(-1.2f * dp, -1.2f * dp) { drawPath(p, Color(0xFF24143A), style = Stroke(2.2f * dp), alpha = 0.32f) }
    }
    drawPath(p, Color(0xFF33203F), style = Stroke(0.9f * dp, join = StrokeJoin.Round), alpha = 0.55f)
}

// ---------------------------------------------------------------------------
// La table : tapis de papier, main qui montre
// ---------------------------------------------------------------------------

/** Tapis de papier découpé où attendent les choses à prendre. */
internal class Mat(val at: Rect, dp: Float, seed: Int = 33, color: Color = QuizPaper.copy(alpha = 0.86f)) {
    private val sprite = bake(at.width, at.height, dp, pad = 2f * dp, blur = 6f * dp) {
        val outline = CutPaper(seed, androidx.compose.ui.unit.Dp(26f)).createOutline(Size(at.width, at.height), LayoutDirection.Ltr, Density(dp))
        drawPath((outline as androidx.compose.ui.graphics.Outline.Generic).path, color)
    }
    fun DrawScope.draw(dp: Float) {
        drawImage(sprite.shadow, at.topLeft + sprite.shadowAt + Offset(0f, 3f * dp), alpha = 0.22f)
        drawImage(sprite.image, at.topLeft - Offset(sprite.pad, sprite.pad))
    }
}

/** Main de papier, l'index tendu vers le haut : le bout du doigt est en [tip]. */
internal fun DrawScope.paperHand(tip: Offset, s: Float, alpha: Float) {
    translate(tip.x, tip.y) { rotate(-16f, Offset.Zero) {
        val hand = Path().apply {
            fun pill(x: Float, y: Float, w: Float, h: Float, r: Float) = addRoundRect(RoundRect(Rect(x * s, y * s, (x + w) * s, (y + h) * s), CornerRadius(r * s)))
            pill(-0.11f, 0f, 0.22f, 0.62f, 0.11f)
            pill(-0.11f, 0.40f, 0.62f, 0.50f, 0.18f)
            pill(0.08f, 0.34f, 0.19f, 0.30f, 0.095f); pill(0.25f, 0.37f, 0.18f, 0.30f, 0.09f)
            pill(-0.30f, 0.46f, 0.36f, 0.20f, 0.10f)
        }
        drawPath(hand, Color(0xFF4A3B57), alpha = alpha, style = Stroke(s * 0.075f, join = StrokeJoin.Round))
        drawPath(hand, Color(0xFFFFFDF6), alpha = alpha)
        for (x in listOf(0.13f, 0.29f)) drawLine(Color(0xFF4A3B57), Offset(x * s, 0.50f * s), Offset(x * s, 0.64f * s), s * 0.022f, StrokeCap.Round, alpha = alpha * 0.45f)
    } }
}

/** Points d'une étincelle ronde autour de [c] : gerbe des bonnes réponses. */
internal fun around(c: Offset, r: Float, k: Int, n: Int, turn: Float = 0f): Offset {
    val a = 2f * PI.toFloat() * k / n + turn
    return Offset(c.x + r * cos(a), c.y + r * sin(a))
}
