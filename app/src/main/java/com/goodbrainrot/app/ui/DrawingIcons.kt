package com.goodbrainrot.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.util.LruCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.core.graphics.PathParser
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ===========================================================================
// L'atelier de dessin : la boîte de couleurs, les tampons et les pictogrammes des outils (aucun fichier image).
// ===========================================================================

/** La boîte de couleurs, par paires : une vive, sa douce. La première est l'arc-en-ciel. */
internal val DRAW_COLORS: IntArray = longArrayOf(
    0, 0xFFFFFFFF,
    0xFFE5322D, 0xFFFF8E96,
    0xFFF57C1F, 0xFFFFBE85,
    0xFFFFD21F, 0xFFFFF0A3,
    0xFF3FAE49, 0xFFAEE08F,
    0xFF1D6B43, 0xFF9CE3CB,
    0xFF12A8C4, 0xFFA5E6EF,
    0xFF2273E6, 0xFF9FCBFF,
    0xFF22398F, 0xFF7F94E0,
    0xFF7D41C9, 0xFFCFB6F6,
    0xFFE83E8C, 0xFFFFC2DD,
    0xFF7A4A2B, 0xFFC99162,
    // la peau, du plus foncé au plus clair
    0xFF553522, 0xFF8D5A3A,
    0xFFD9A273, 0xFFF9DCC2,
    0xFF26222C, 0xFF9A97A6
).map { it.toInt() }.toIntArray()

private val RainbowStops = List(8) { Color(hue(it / 7f * 0.92f)) }
internal fun rainbowRing(c: Offset) = Brush.sweepGradient(RainbowStops + RainbowStops.first(), c)

/** Une pastille de cire ; [on] : la couleur choisie, cerclée. */
internal fun DrawScope.waxBlob(argb: Int, on: Boolean) {
    val r = size.minDimension * (if (on) 0.40f else 0.36f)
    val edge = Path().apply {
        val n = 28
        for (k in 0..n) {
            val a = k * 2f * PI.toFloat() / n; val rr = r * (1f + 0.030f * sin(5f * a + argb % 7) + 0.022f * sin(9f * a))
            val x = center.x + rr * cos(a); val y = center.y + rr * sin(a)
            if (k == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
    if (on) { drawCircle(QuizInk, r * 1.26f); drawCircle(Color.White, r * 1.17f) }
    if (argb == RAINBOW_INK) drawPath(edge, rainbowRing(center))
    else {
        val c = Color(argb)
        drawPath(edge, Brush.verticalGradient(listOf(lerp(c, Color.White, 0.16f), c, lerp(c, Color.Black, 0.10f)), center.y - r, center.y + r))
        drawPath(edge, lerp(c, QuizInk, 0.30f).copy(alpha = 0.55f), style = Stroke(r * 0.07f))
    }
    drawArc(Color.White.copy(alpha = 0.6f), 200f, 70f, false, Offset(center.x - r * 0.68f, center.y - r * 0.68f), Size(r * 1.36f, r * 1.36f), style = Stroke(r * 0.14f, cap = StrokeCap.Round))
}

// ---------------------------------------------------------------------------
// Pictogrammes, dans un carré de 100 x 100
// ---------------------------------------------------------------------------

private fun DrawScope.unit(draw: DrawScope.() -> Unit) = withTransform({
    val k = size.minDimension / 100f
    translate((size.width - 100f * k) / 2f, (size.height - 100f * k) / 2f); scale(k, k, Offset.Zero)
}) { draw() }

private fun poly(vararg p: Float) = Path().apply { moveTo(p[0], p[1]); for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1]); close() }
private val Outline = Stroke(5f, cap = StrokeCap.Round, join = StrokeJoin.Round)

private fun DrawScope.part(p: Path, c: Color) { drawPath(p, c); drawPath(p, QuizInk, style = Outline) }
private fun DrawScope.part(p: Path, b: Brush) { drawPath(p, b); drawPath(p, QuizInk, style = Outline) }
private fun round(l: Float, t: Float, r: Float, b: Float, c: Float) = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(l, t, r, b, CornerRadius(c))) }

/** L'outil [t], chargé de la couleur [argb]. */
internal fun DrawScope.toolIcon(t: DrawTool, argb: Int) = unit {
    val c = if (argb == RAINBOW_INK) Brush.linearGradient(RainbowStops, Offset(10f, 0f), Offset(90f, 100f)) else Brush.linearGradient(listOf(Color(argb), Color(argb)))
    when (t) {
        DrawTool.CRAYON -> rotate(28f, Offset(50f, 50f)) {
            part(poly(36f, 30f, 45f, 6f, 55f, 6f, 64f, 30f), c)
            part(round(32f, 28f, 68f, 98f, 5f), c)
            drawRect(Color.White.copy(alpha = 0.55f), Offset(34.5f, 44f), Size(31f, 38f))
            drawLine(QuizInk, Offset(34f, 44f), Offset(66f, 44f), 4f); drawLine(QuizInk, Offset(34f, 82f), Offset(66f, 82f), 4f)
        }
        DrawTool.FELT -> rotate(28f, Offset(50f, 50f)) {
            part(round(43f, 2f, 57f, 22f, 6f), c)
            part(poly(38f, 32f, 42f, 18f, 58f, 18f, 62f, 32f), Color(0xFFE9E4F2))
            part(round(32f, 32f, 68f, 98f, 7f), Color.White)
            drawRect(c, Offset(34.5f, 62f), Size(31f, 18f))
            drawLine(Color(0xFFD9D2E6), Offset(42f, 40f), Offset(42f, 56f), 5f, StrokeCap.Round)
        }
        DrawTool.PAINT -> rotate(28f, Offset(50f, 50f)) {
            part(Path().apply { moveTo(38f, 40f); cubicTo(28f, 24f, 46f, 18f, 50f, 0f); cubicTo(56f, 18f, 72f, 24f, 62f, 40f); close() }, c)
            part(round(36f, 38f, 64f, 56f, 3f), Color(0xFFD7DCE8))
            part(poly(40f, 56f, 60f, 56f, 54f, 100f, 46f, 100f), Color(0xFFE9A44C))
        }
        DrawTool.GLITTER -> {
            part(round(30f, 34f, 70f, 98f, 9f), Color.White)
            drawPath(round(33f, 54f, 67f, 95f, 7f), c)
            part(round(36f, 20f, 64f, 36f, 4f), Color(0xFFB48CE8))
            for ((x, y, r) in listOf(Triple(44f, 66f, 7f), Triple(58f, 80f, 6f), Triple(46f, 86f, 4f))) drawSparkle(Offset(x, y), r, Color.White)
            drawSparkle(Offset(20f, 18f), 13f, QuizGold); drawSparkle(Offset(82f, 24f), 10f, QuizGold); drawSparkle(Offset(50f, 7f), 8f, QuizGold)
        }
        DrawTool.FILL -> {
            drawPath(Path().apply { moveTo(70f, 38f); cubicTo(96f, 42f, 94f, 66f, 92f, 86f); cubicTo(90f, 96f, 78f, 96f, 78f, 84f); cubicTo(78f, 66f, 78f, 58f, 66f, 52f); close() }, c)
            drawArc(QuizInk, 190f, 160f, false, Offset(20f, 4f), Size(46f, 52f), style = Outline)
            rotate(-24f, Offset(44f, 56f)) {
                part(poly(16f, 36f, 72f, 36f, 66f, 90f, 22f, 90f), Color(0xFFD7DCE8))
                drawOval(c, Offset(16f, 27f), Size(56f, 18f)); drawOval(QuizInk, Offset(16f, 27f), Size(56f, 18f), style = Outline)
            }
        }
        DrawTool.STAMP -> {
            part(Path().apply { addOval(Rect(34f, 4f, 66f, 36f)) }, Color(0xFFF2A65A))
            part(poly(43f, 32f, 57f, 32f, 62f, 56f, 38f, 56f), Color(0xFFF2A65A))
            part(round(18f, 54f, 82f, 76f, 7f), Color(0xFFE2659A))
            quizStar(Offset(50f, 88f), 11f, true)
        }
        DrawTool.ERASER -> rotate(-32f, Offset(50f, 50f)) {
            part(round(6f, 32f, 94f, 70f, 9f), Color(0xFFFF9FB6))
            part(round(38f, 32f, 94f, 70f, 9f), Color(0xFF6FA8F0))
            drawLine(Color.White.copy(alpha = 0.7f), Offset(47f, 42f), Offset(84f, 42f), 5f, StrokeCap.Round)
        }
    }
}

/** Flèche qui revient en arrière ([back]) ou repart en avant. */
internal fun DrawScope.turnIcon(back: Boolean, ink: Color) = withTransform({ if (!back) scale(-1f, 1f, center) }) {
    unit {
        drawPath(Path().apply { moveTo(26f, 40f); lineTo(60f, 40f); cubicTo(94f, 40f, 94f, 84f, 60f, 84f); lineTo(40f, 84f) }, ink, style = Stroke(11f, cap = StrokeCap.Round))
        drawPath(Path().apply { moveTo(42f, 18f); lineTo(20f, 40f); lineTo(42f, 62f) }, ink, style = Stroke(11f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** « Sans dépasser » : une étoile coloriée jusqu'au trait ([on]), ou des gribouillis qui en sortent. */
internal fun DrawScope.insideIcon(on: Boolean) = unit {
    val p = poly(50f, 8f, 62f, 36f, 93f, 39f, 70f, 60f, 77f, 91f, 50f, 75f, 23f, 91f, 30f, 60f, 7f, 39f, 38f, 36f)
    val scrawl = Path().apply { moveTo(4f, 34f); lineTo(60f, 14f); lineTo(6f, 62f); lineTo(94f, 24f); lineTo(12f, 88f); lineTo(98f, 54f); lineTo(46f, 96f); lineTo(92f, 82f) }
    drawPath(p, if (on) Color(0xFFFFC93D) else Color.White)
    if (!on) drawPath(scrawl, Color(0xFFFFB01F), style = Stroke(9f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(p, QuizInk, style = Outline)
}

// ---------------------------------------------------------------------------
// Tampons : des formes à la couleur choisie, puis les dessins de l'appli
// ---------------------------------------------------------------------------

private const val STAMP_BOX = 256
private val SHAPE_STAMPS = linkedMapOf(
    "star" to "M128 26 C134 26 138 30 141 37 L161 82 C163 87 167 90 173 91 L221 96 C232 97 236 109 228 117 L192 149 C188 153 186 158 187 163 L198 211 C200 222 190 229 181 224 L139 199 C132 195 124 195 117 199 L75 224 C66 229 56 222 58 211 L69 163 C70 158 68 153 64 149 L28 117 C20 109 24 97 35 96 L83 91 C89 90 93 87 95 82 L115 37 C118 30 122 26 128 26 Z",
    "heart" to "M128 226 C30 160 18 116 26 82 C38 34 100 28 128 74 C156 28 218 34 230 82 C238 116 226 160 128 226 Z",
    "flower" to "M128 30 C160 30 170 62 156 86 C180 72 214 84 214 114 C214 144 184 152 160 144 C182 162 180 198 152 206 C124 214 108 188 112 162 C100 186 66 194 50 170 C34 144 56 122 82 120 C56 112 42 82 62 60 C82 40 110 56 116 82 C112 58 110 30 128 30 Z",
    "moon" to "M158 28 C108 44 88 92 100 138 C112 184 158 208 208 194 C184 226 138 238 96 220 C44 198 20 140 42 90 C62 44 110 20 158 28 Z",
    "cloud" to "M66 200 C22 200 14 138 60 130 C58 78 124 62 144 100 C174 78 216 98 208 138 C246 146 240 200 204 200 Z",
    "drop" to "M128 24 C150 70 206 112 206 162 C206 204 172 232 128 232 C84 232 50 204 50 162 C50 112 106 70 128 24 Z"
)

/** Dessins de l'appli proposés en tampon (aucun objet ni véhicule à visage). */
private val PICTURE_STAMPS = ("cat dog rabbit bear lion tiger fox wolf koala hamster mouse monkey cow pig sheep goat elephant unicorn dino frog snake penguin " +
    "owl bird duck duckling chick hen rooster dolphin bee sparkles lightning notes boat plane rocket helicopter train car bus fire_truck police ambulance").split(' ')

internal val STAMPS: List<String> = SHAPE_STAMPS.keys.toList() + PICTURE_STAMPS
internal fun stampTakesColour(key: String) = key in SHAPE_STAMPS

private val stampCache = LruCache<String, Bitmap>(60)

internal fun stampImage(context: Context, key: String, argb: Int): Bitmap? {
    val shape = SHAPE_STAMPS[key]
    val id = if (shape != null) "$key$argb" else key
    stampCache.get(id)?.let { return it }
    val b = if (shape != null) shapeStamp(shape, key, argb) else {
        val res = contentIconRes(context, key)
        if (res == 0) return null
        BitmapFactory.decodeResource(context.resources, res, BitmapFactory.Options().apply { inScaled = false }) ?: return null
    }
    stampCache.put(id, b)
    return b
}

/** Même allure que les dessins de l'appli : un liseré blanc, un contour d'encre, une couleur. */
private fun shapeStamp(data: String, key: String, argb: Int): Bitmap {
    val b = Bitmap.createBitmap(STAMP_BOX, STAMP_BOX, Bitmap.Config.ARGB_8888)
    val c = Canvas(b)
    val path = PathParser.createPathFromPathData(data).apply { transform(Matrix().apply { setScale(0.9f, 0.9f, 128f, 128f) }) }
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL_AND_STROKE; strokeJoin = Paint.Join.ROUND }
    p.color = -1; p.strokeWidth = 26f; c.drawPath(path, p)
    p.color = INK_ARGB; p.strokeWidth = 13f; c.drawPath(path, p)
    p.style = Paint.Style.FILL
    if (argb == RAINBOW_INK) p.shader = android.graphics.LinearGradient(40f, 30f, 216f, 226f, IntArray(8) { hue(it / 7f * 0.92f) }, null, android.graphics.Shader.TileMode.CLAMP) else p.color = argb
    c.drawPath(path, p)
    p.shader = null
    if (key == "flower") {
        p.color = 0xFFFFE27A.toInt(); c.drawCircle(130f, 124f, 25f, p)
        p.style = Paint.Style.STROKE; p.color = INK_ARGB; p.strokeWidth = 7f; c.drawCircle(130f, 124f, 25f, p)
    }
    return b
}
