package com.goodbrainrot.app.ui.matter

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import com.goodbrainrot.app.ui.QuizGold
import com.goodbrainrot.app.ui.QuizInk
import com.goodbrainrot.app.ui.drawSparkle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ===========================================================================
// Pictogrammes de la boîte à matières, dessinés au trait dans un carré de 100 x 100.
// ===========================================================================

/** Ce que montrent les cartes de défi, en plus des matières. */
internal enum class Pic { DUCK, POND, DROPS, FLOWER, FULL, AFLOAT, LILY, ICE, GREEN, RAIN, ROCK, GLASS }

private fun DrawScope.unit(draw: DrawScope.() -> Unit) = withTransform({
    val k = size.minDimension / 100f
    translate((size.width - 100f * k) / 2f, (size.height - 100f * k) / 2f); scale(k, k, Offset.Zero)
}) { draw() }

private val Line = Stroke(5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
private fun path(d: Path.() -> Unit) = Path().apply(d)
private fun blob(x: Float, y: Float, rx: Float, ry: Float = rx) = path { addOval(Rect(x - rx, y - ry, x + rx, y + ry)) }
private fun DrawScope.part(p: Path, c: Color) { drawPath(p, c); drawPath(p, QuizInk, style = Line) }
private fun DrawScope.part(p: Path, a: Color, b: Color) { drawPath(p, Brush.verticalGradient(listOf(a, b), p.getBounds().top, p.getBounds().bottom)); drawPath(p, QuizInk, style = Line) }
private fun DrawScope.shine(x: Float, y: Float, w: Float, h: Float) = drawArc(Color.White.copy(alpha = 0.85f), 185f, 70f, false, Offset(x, y), Size(w, h), style = Stroke(5f, cap = StrokeCap.Round))
private fun drop(x: Float, y: Float, r: Float) = path {
    moveTo(x, y - r * 1.55f); cubicTo(x + r * 0.35f, y - r * 0.8f, x + r, y - r * 0.35f, x + r, y + r * 0.2f)
    cubicTo(x + r, y + r * 0.8f, x + r * 0.5f, y + r * 1.15f, x, y + r * 1.15f); cubicTo(x - r * 0.5f, y + r * 1.15f, x - r, y + r * 0.8f, x - r, y + r * 0.2f)
    cubicTo(x - r, y - r * 0.35f, x - r * 0.35f, y - r * 0.8f, x, y - r * 1.55f); close()
}
private fun heap() = path { moveTo(4f, 88f); cubicTo(22f, 82f, 34f, 34f, 50f, 30f); cubicTo(66f, 34f, 78f, 82f, 96f, 88f); cubicTo(70f, 97f, 30f, 97f, 4f, 88f); close() }
private val Water1 = Color(0xFF7FE6EE); private val Water2 = Color(0xFF2AAFC9)

/** La matière [m]. [ink] : le prochain colorant ; [glow] : la teinte en cours du sable arc-en-ciel. */
internal fun DrawScope.matterIcon(m: Matter, ink: Int = 0) = unit {
    when (m) {
        Matter.SAND -> { part(heap(), Color(0xFFFFCB7A), Color(0xFFEE9A48)); grains(Color(0xFFC9742C)); drawLine(Color(0xFFF3AC5C), Offset(50f, 4f), Offset(50f, 24f), 7f, StrokeCap.Round) }
        Matter.RAINBOW -> {
            val h = heap()
            clipPath(h) { for (k in 0..4) drawRect(Bands[k], Offset(0f, 28f + k * 13.5f), Size(100f, 14.5f)) }
            drawPath(h, QuizInk, style = Line)
            for (k in 0..2) drawCircle(Bands[k * 2], 5f, Offset(38f + k * 12f, 14f + (k % 2) * 7f))
        }
        Matter.WATER -> { part(drop(50f, 54f, 33f), Water1, Water2); shine(26f, 40f, 40f, 44f) }
        Matter.SEEDS -> {
            for ((x, y, a) in listOf(Triple(30f, 66f, -30f), Triple(70f, 70f, 28f), Triple(50f, 84f, 80f))) rotate(a, Offset(x, y)) { part(blob(x, y, 9f, 14f), Color(0xFFC98A4E), Color(0xFF9A5E30)) }
            drawLine(Color(0xFF4FA455), Offset(50f, 58f), Offset(50f, 34f), 6f, StrokeCap.Round)
            for (s in listOf(-1f, 1f)) part(path { moveTo(50f, 38f); cubicTo(50f + 6f * s, 16f, 50f + 26f * s, 12f, 50f + 34f * s, 12f); cubicTo(50f + 34f * s, 30f, 50f + 20f * s, 40f, 50f, 38f); close() }, Color(0xFF8ADB74), Color(0xFF55B45C))
        }
        Matter.SNOW -> { part(blob(50f, 52f, 40f), Color(0xFF7DB9F2), Color(0xFF5B8FE0)); flake(50f, 52f, 29f, 6f) }
        Matter.STONES -> {
            part(path { moveTo(8f, 82f); cubicTo(4f, 56f, 20f, 38f, 40f, 40f); cubicTo(60f, 40f, 72f, 58f, 68f, 84f); cubicTo(50f, 92f, 24f, 92f, 8f, 82f); close() }, Color(0xFFC9C3D6), Color(0xFF9790AE))
            part(path { moveTo(54f, 86f); cubicTo(52f, 66f, 62f, 54f, 76f, 55f); cubicTo(92f, 57f, 98f, 72f, 94f, 86f); cubicTo(82f, 92f, 66f, 92f, 54f, 86f); close() }, Color(0xFFF0D7C4), Color(0xFFCBA894))
            part(blob(52f, 24f, 17f, 13f), Color(0xFFB6D0E2), Color(0xFF84A6C2)); shine(18f, 46f, 34f, 34f)
        }
        Matter.DYE -> for (k in 2 downTo 0) {
            // le prochain colorant est devant
            val c = InkTones[(ink + k) % 3]; val p = InkSpots[k]
            part(drop(p.x, p.y, if (k == 0) 26f else 17f), c, c)
            shine(p.x - 16f, p.y - 10f, 26f, 28f)
        }
        Matter.FIRE -> {
            part(path { moveTo(50f, 4f); cubicTo(56f, 24f, 86f, 38f, 82f, 66f); cubicTo(80f, 84f, 66f, 92f, 50f, 92f); cubicTo(34f, 92f, 20f, 84f, 18f, 66f); cubicTo(16f, 50f, 28f, 44f, 30f, 28f); cubicTo(38f, 32f, 42f, 36f, 42f, 42f); cubicTo(50f, 32f, 52f, 18f, 50f, 4f); close() }, Color(0xFFFF9A3C), Color(0xFFF0562E))
            drawPath(path { moveTo(52f, 44f); cubicTo(56f, 56f, 68f, 60f, 66f, 73f); cubicTo(64f, 84f, 57f, 87f, 50f, 87f); cubicTo(42f, 87f, 35f, 82f, 35f, 73f); cubicTo(36f, 62f, 48f, 58f, 52f, 44f); close() }, Color(0xFFFFDF6B))
        }
        Matter.FROST -> {
            // un souffle glacé
            for ((y, w) in listOf(30f to 58f, 50f to 74f, 70f to 50f)) drawPath(path { moveTo(6f, y); lineTo(w - 14f, y); cubicTo(w + 6f, y, w + 6f, y - 18f, w - 8f, y - 17f) }, Color(0xFF69A9EC), style = Stroke(8f, cap = StrokeCap.Round))
            flake(78f, 70f, 19f, 6f, Color(0xFF4F86DC))
            flake(84f, 24f, 11f, 4.5f, Color(0xFF69A9EC))
        }
        Matter.LAVA -> {
            part(path { moveTo(6f, 92f); lineTo(34f, 38f); cubicTo(42f, 42f, 58f, 42f, 66f, 38f); lineTo(94f, 92f); close() }, Color(0xFF9A6B78), Color(0xFF6D4A62))
            part(path { moveTo(34f, 38f); cubicTo(38f, 26f, 62f, 26f, 66f, 38f); lineTo(71f, 48f); cubicTo(72f, 66f, 62f, 66f, 60f, 54f); cubicTo(56f, 52f, 56f, 78f, 49f, 78f); cubicTo(42f, 78f, 44f, 56f, 40f, 56f); cubicTo(36f, 58f, 28f, 58f, 30f, 46f); close() }, Color(0xFFFFC145), Color(0xFFF4512C))
            for ((x, y, r) in listOf(Triple(38f, 16f, 5f), Triple(54f, 10f, 6.5f), Triple(68f, 20f, 4.5f))) drawCircle(Color(0xFFFF8A2E), r, Offset(x, y))
        }
        Matter.SPOON -> rotate(38f, Offset(50f, 50f)) {
            part(path { addRoundRect(RoundRect(43f, 0f, 57f, 48f, CornerRadius(7f))) }, Color(0xFFFF8FA8), Color(0xFFE8658A))
            part(path { moveTo(30f, 46f); lineTo(70f, 46f); cubicTo(74f, 72f, 66f, 92f, 50f, 98f); cubicTo(34f, 92f, 26f, 72f, 30f, 46f); close() }, Color(0xFFDDE3F0), Color(0xFFA9B4CC))
            drawLine(Color.White, Offset(39f, 56f), Offset(40f, 74f), 5f, StrokeCap.Round)
        }
    }
}

private val Bands = listOf(Color(0xFFFF7F8F), Color(0xFFFFB04D), Color(0xFFFFE066), Color(0xFF6FD08C), Color(0xFF6BA8F2))
private val InkTones = listOf(Color(0xFF3F8FF0), Color(0xFFFFD23C), Color(0xFFFF6FA8))
private val InkSpots = listOf(Offset(42f, 58f), Offset(78f, 34f), Offset(80f, 78f))
private fun DrawScope.grains(c: Color) { for ((x, y) in listOf(44f to 52f, 58f to 60f, 36f to 72f, 52f to 78f, 70f to 80f, 24f to 84f, 48f to 40f)) drawCircle(c.copy(alpha = 0.65f), 2.8f, Offset(x, y)) }
private fun DrawScope.flake(x: Float, y: Float, r: Float, w: Float, c: Color = Color.White) {
    for (k in 0 until 6) {
        val a = k * PI.toFloat() / 3f + PI.toFloat() / 6f; val dx = cos(a); val dy = sin(a)
        drawLine(c, Offset(x, y), Offset(x + dx * r, y + dy * r), w, StrokeCap.Round)
        for (s in listOf(-1f, 1f)) { val b = a + s * 0.75f; drawLine(c, Offset(x + dx * r * 0.55f, y + dy * r * 0.55f), Offset(x + dx * r * 0.55f + cos(b) * r * 0.36f, y + dy * r * 0.55f + sin(b) * r * 0.36f), w * 0.85f, StrokeCap.Round) }
    }
}

/** Le bac vu de face, rempli jusqu'à [level] (0..1). */
private fun DrawScope.basin(level: Float, a: Color = Water1, b: Color = Water2) {
    val y = 86f - 50f * level
    drawPath(path { moveTo(12f, y); cubicTo(28f, y - 6f, 38f, y + 5f, 52f, y); cubicTo(66f, y - 5f, 76f, y + 4f, 88f, y); lineTo(88f, 82f); cubicTo(88f, 88f, 84f, 90f, 80f, 90f); lineTo(20f, 90f); cubicTo(16f, 90f, 12f, 88f, 12f, 82f); close() }, Brush.verticalGradient(listOf(a, b), y, 90f))
    drawPath(path { moveTo(10f, 28f); lineTo(10f, 82f); cubicTo(10f, 89f, 14f, 92f, 20f, 92f); lineTo(80f, 92f); cubicTo(86f, 92f, 90f, 89f, 90f, 82f); lineTo(90f, 28f) }, QuizInk, style = Stroke(6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
private fun DrawScope.duck(x: Float, y: Float, k: Float) = withTransform({ translate(x, y); scale(k, k, Offset.Zero) }) {
    part(path { moveTo(-38f, 2f); cubicTo(-30f, 8f, -14f, 6f, -8f, 0f); lineTo(30f, 2f); cubicTo(34f, 26f, 14f, 34f, -4f, 34f); cubicTo(-24f, 34f, -38f, 22f, -38f, 2f); close() }, Color(0xFFFFE066), Color(0xFFFFC233))
    part(path { moveTo(32f, -16f); lineTo(50f, -12f); lineTo(33f, -5f); close() }, Color(0xFFFF9A3C))
    part(blob(14f, -14f, 21f), Color(0xFFFFE680), Color(0xFFFFD045))
    drawCircle(QuizInk, 3.4f, Offset(21f, -18f))
}
private fun DrawScope.bloom(x: Float, y: Float, r: Float, c: Color, n: Int = 6) {
    for (k in 0 until n) { val a = k * 2f * PI.toFloat() / n; rotate(Math.toDegrees(a.toDouble()).toFloat(), Offset(x, y)) { part(blob(x, y - r * 0.62f, r * 0.36f, r * 0.46f), c) } }
    part(blob(x, y, r * 0.34f), Color(0xFFFFD84F))
}

internal fun DrawScope.pic(p: Pic) = unit {
    when (p) {
        Pic.DUCK -> duck(46f, 50f, 1.05f)
        Pic.POND -> { part(blob(50f, 58f, 44f, 27f), Color(0xFFFFCB7A), Color(0xFFEE9A48)); part(blob(50f, 56f, 32f, 17f), Water1, Water2); shine(26f, 44f, 40f, 24f) }
        Pic.DROPS -> { part(drop(32f, 54f, 23f), InkTones[0]); part(drop(70f, 54f, 23f), InkTones[1]) }
        Pic.FLOWER -> {
            drawLine(Color(0xFF4FA455), Offset(50f, 96f), Offset(50f, 48f), 7f, StrokeCap.Round)
            part(path { moveTo(50f, 88f); cubicTo(56f, 68f, 74f, 66f, 84f, 68f); cubicTo(80f, 84f, 66f, 92f, 50f, 88f); close() }, Color(0xFF7CD070))
            bloom(50f, 36f, 32f, Color(0xFFFF8FB4))
        }
        Pic.FULL -> basin(0.96f)
        Pic.AFLOAT -> { duck(48f, 44f, 0.82f); basin(0.44f) }
        Pic.LILY -> { part(blob(50f, 72f, 44f, 17f), Color(0xFF7CD070), Color(0xFF4FA860)); for ((a, c) in listOf(-62f to Color(0xFFFF9CC4), 62f to Color(0xFFFF9CC4), -32f to Color(0xFFFFB9D6), 32f to Color(0xFFFFB9D6), 0f to Color(0xFFFFD6E8))) rotate(a, Offset(50f, 70f)) { part(blob(50f, 42f, 11f, 26f), c) }; drawCircle(QuizGold, 7f, Offset(50f, 64f)) }
        Pic.ICE -> rotate(-8f, Offset(50f, 50f)) {
            part(path { moveTo(50f, 10f); lineTo(88f, 28f); lineTo(88f, 70f); lineTo(50f, 92f); lineTo(12f, 70f); lineTo(12f, 28f); close() }, Color(0xFFE6F8FF), Color(0xFF9AD6F4))
            drawPath(path { moveTo(12f, 28f); lineTo(50f, 47f); lineTo(88f, 28f); moveTo(50f, 47f); lineTo(50f, 92f) }, QuizInk.copy(alpha = 0.75f), style = Line)
            drawLine(Color.White, Offset(22f, 42f), Offset(22f, 60f), 6f, StrokeCap.Round)
        }
        Pic.GREEN -> { part(drop(50f, 54f, 33f), Color(0xFF8BE08A), Color(0xFF33A862)); shine(26f, 40f, 40f, 44f) }
        Pic.RAIN -> {
            for ((x, y) in listOf(28f to 82f, 50f to 88f, 72f to 82f)) drawPath(drop(x, y, 7f), Water2)
            part(path { moveTo(22f, 64f); cubicTo(2f, 64f, 2f, 38f, 22f, 38f); cubicTo(22f, 14f, 54f, 8f, 62f, 28f); cubicTo(80f, 22f, 90f, 34f, 86f, 44f); cubicTo(98f, 48f, 96f, 64f, 82f, 64f); close() }, Color.White, Color(0xFFC6CFE6))
        }
        Pic.ROCK -> {
            part(path { moveTo(6f, 86f); lineTo(20f, 44f); lineTo(44f, 22f); lineTo(70f, 32f); lineTo(92f, 60f); lineTo(94f, 86f); close() }, Color(0xFF8A8399), Color(0xFF554F68))
            drawPath(path { moveTo(44f, 22f); lineTo(48f, 52f); lineTo(34f, 86f); moveTo(48f, 52f); lineTo(76f, 60f); lineTo(94f, 62f) }, QuizInk.copy(alpha = 0.6f), style = Line)
        }
        Pic.GLASS -> {
            part(blob(48f, 56f, 38f, 34f), Color(0xFFE4FFF6), Color(0xFF8FDCCB))
            drawArc(Color.White, 190f, 70f, false, Offset(20f, 32f), Size(52f, 46f), style = Stroke(8f, cap = StrokeCap.Round))
            drawSparkle(Offset(82f, 20f), 15f, QuizGold); drawSparkle(Offset(94f, 44f), 8f, QuizGold)
        }
    }
}

/** La boîte qui se vide : un tourbillon vers le fond. */
internal fun DrawScope.emptyIcon(ink: Color) = unit {
    drawPath(path { moveTo(12f, 22f); lineTo(12f, 74f); cubicTo(12f, 82f, 16f, 86f, 24f, 86f); lineTo(38f, 86f); moveTo(62f, 86f); lineTo(76f, 86f); cubicTo(84f, 86f, 88f, 82f, 88f, 74f); lineTo(88f, 22f) }, ink, style = Stroke(10f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path { moveTo(50f, 26f); lineTo(50f, 82f); moveTo(34f, 66f); lineTo(50f, 84f); lineTo(66f, 66f) }, ink, style = Stroke(10f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
