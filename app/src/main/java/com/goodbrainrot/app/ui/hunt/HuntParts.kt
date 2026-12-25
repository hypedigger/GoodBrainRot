package com.goodbrainrot.app.ui.hunt

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.ui.menuGlass
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal val INK = Color(0xFF3D3550)

@get:StringRes internal val Hue.label: Int get() = when (this) { Hue.RED -> R.string.color_red; Hue.ORANGE -> R.string.color_orange; Hue.YELLOW -> R.string.color_yellow; Hue.GREEN -> R.string.color_green; Hue.BLUE -> R.string.color_blue; Hue.PURPLE -> R.string.color_purple; Hue.PINK -> R.string.color_pink; Hue.BROWN -> R.string.color_brown }
/** Le nom complet : un bleu clair a le sien (« azzurro », « голубой »). */
@StringRes internal fun labelOf(h: Hue, t: Tone): Int = when {
    h == Hue.BLUE && t == Tone.LIGHT -> R.string.hunt_name_light_blue; h == Hue.BLUE && t == Tone.DARK -> R.string.hunt_name_dark_blue
    h == Hue.GREEN && t == Tone.LIGHT -> R.string.hunt_name_light_green; h == Hue.GREEN && t == Tone.DARK -> R.string.hunt_name_dark_green
    else -> h.label
}
/** La demande, dite et écrite. */
@StringRes internal fun lineOf(q: Quest, step: Int): Int {
    if (step == 1) return when (q.then ?: Hue.RED) { Hue.RED -> R.string.hunt_say_then_red; Hue.ORANGE -> R.string.hunt_say_then_orange; Hue.YELLOW -> R.string.hunt_say_then_yellow; Hue.GREEN -> R.string.hunt_say_then_green; Hue.BLUE -> R.string.hunt_say_then_blue; Hue.PURPLE -> R.string.hunt_say_then_purple; Hue.PINK -> R.string.hunt_say_then_pink; Hue.BROWN -> R.string.hunt_say_then_brown }
    if (q.ask == Ask.ROUND) return R.string.hunt_say_round
    if (q.ask == Ask.SHADE) return if (q.hue == Hue.BLUE) (if (q.tone == Tone.LIGHT) R.string.hunt_say_light_blue else R.string.hunt_say_dark_blue) else if (q.tone == Tone.LIGHT) R.string.hunt_say_light_green else R.string.hunt_say_dark_green
    return when (q.hue ?: Hue.RED) { Hue.RED -> R.string.hunt_say_red; Hue.ORANGE -> R.string.hunt_say_orange; Hue.YELLOW -> R.string.hunt_say_yellow; Hue.GREEN -> R.string.hunt_say_green; Hue.BLUE -> R.string.hunt_say_blue; Hue.PURPLE -> R.string.hunt_say_purple; Hue.PINK -> R.string.hunt_say_pink; Hue.BROWN -> R.string.hunt_say_brown }
}
internal val Hue.color: Color get() = Color(argb)
internal fun paint(h: Hue?, t: Tone = Tone.PLAIN): Color = if (h == null) Color(0xFFBFA8E8) else when (t) { Tone.LIGHT -> lerp(h.color, Color.White, 0.50f); Tone.DARK -> lerp(h.color, Color(0xFF10182C), 0.52f); else -> h.color }

/** Une goutte de peinture mate ; pas encore trouvée, il n'en reste que la forme, à peine teintée. */
internal fun DrawScope.drop(c: Color, full: Boolean = true) {
    val s = size.minDimension; val x = size.width / 2f; val o = (size.height - s) / 2f
    val p = Path().apply { moveTo(x, o + s * 0.05f); cubicTo(x + s * 0.10f, o + s * 0.25f, x + s * 0.34f, o + s * 0.40f, x + s * 0.34f, o + s * 0.62f); cubicTo(x + s * 0.34f, o + s * 0.82f, x + s * 0.19f, o + s * 0.95f, x, o + s * 0.95f); cubicTo(x - s * 0.19f, o + s * 0.95f, x - s * 0.34f, o + s * 0.82f, x - s * 0.34f, o + s * 0.62f); cubicTo(x - s * 0.34f, o + s * 0.40f, x - s * 0.10f, o + s * 0.25f, x, o + s * 0.05f); close() }
    if (!full) { drawPath(p, lerp(c, Color(0xFFFFFBF2), 0.80f)); drawPath(p, lerp(c, Color(0xFFFFFBF2), 0.35f), style = Stroke(s * 0.045f, join = StrokeJoin.Round)); return }
    drawPath(p, Brush.linearGradient(listOf(lerp(c, Color(0xFFFFF1DC), 0.16f), c, lerp(c, Color(0xFF2A2348), 0.20f)), Offset(x - s * 0.3f, o + s * 0.2f), Offset(x + s * 0.3f, o + s * 0.95f)))
    clipPath(p) { drawOval(Color.White.copy(alpha = 0.22f), Offset(x - s * 0.22f, o + s * 0.44f), Size(s * 0.13f, s * 0.26f)) }
    drawPath(p, Color(0x443A2A50), style = Stroke(s * 0.03f, join = StrokeJoin.Round))
}
/** Quelque chose de rond : le contour d'une balle. */
internal fun DrawScope.hoop() { val s = size.minDimension; drawCircle(Color(0xFFF1E8FF), s * 0.40f); drawCircle(Color(0xFF7E57C2), s * 0.40f, style = Stroke(s * 0.11f)) }
internal fun DrawScope.tick() { val s = size.minDimension; drawCircle(Color.White, s * 0.5f); drawCircle(Color(0xFF35B56A), s * 0.43f); drawPath(Path().apply { moveTo(s * 0.29f, s * 0.52f); lineTo(s * 0.44f, s * 0.67f); lineTo(s * 0.72f, s * 0.36f) }, Color.White, style = Stroke(s * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }

internal fun DrawScope.lens() { val s = size.width; drawRoundRect(INK, Offset(s * 0.04f, s * 0.24f), Size(s * 0.92f, s * 0.62f), CornerRadius(s * 0.14f)); drawRoundRect(INK, Offset(s * 0.32f, s * 0.12f), Size(s * 0.36f, s * 0.2f), CornerRadius(s * 0.07f)); val c = Offset(s / 2, s * 0.55f); drawCircle(Color.White, s * 0.22f, c); drawCircle(Color(0xFF59B7EE), s * 0.155f, c); drawCircle(Color(0xFFFFD257), s * 0.045f, Offset(s * 0.82f, s * 0.36f)) }
internal fun DrawScope.house() { val s = size.width
    drawPath(Path().apply { moveTo(s * 0.18f, s * 0.46f); lineTo(s * 0.18f, s * 0.90f); lineTo(s * 0.82f, s * 0.90f); lineTo(s * 0.82f, s * 0.46f); close() }, Color(0xFFFFE3B0)); drawPath(Path().apply { moveTo(s * 0.18f, s * 0.46f); lineTo(s * 0.18f, s * 0.90f); lineTo(s * 0.82f, s * 0.90f); lineTo(s * 0.82f, s * 0.46f) }, INK, style = Stroke(s * 0.07f, join = StrokeJoin.Round))
    drawRoundRect(Color(0xFFF2946E), Offset(s * 0.40f, s * 0.58f), Size(s * 0.20f, s * 0.31f), CornerRadius(s * 0.05f)); drawPath(Path().apply { moveTo(s * 0.06f, s * 0.50f); lineTo(s * 0.50f, s * 0.12f); lineTo(s * 0.94f, s * 0.50f) }, INK, style = Stroke(s * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
/** Une autre demande : deux flèches qui tournent. */
internal fun DrawScope.around(c: Color = INK) { val s = size.width; val r = s * 0.32f; for (k in 0..1) rotate(180f * k) { drawArc(c, -160f, 125f, false, Offset(center.x - r, center.y - r), Size(2 * r, 2 * r), style = Stroke(s * 0.105f, cap = StrokeCap.Round)); val a = -30f * PI.toFloat() / 180f; val t = Offset(center.x + r * cos(a), center.y + r * sin(a)); drawPath(Path().apply { moveTo(t.x - s * 0.19f, t.y - s * 0.03f); lineTo(t.x + s * 0.13f, t.y - s * 0.11f); lineTo(t.x + s * 0.05f, t.y + s * 0.19f); close() }, c) } }
/** L'album ouvert, une goutte sur chaque page. */
internal fun DrawScope.book() { val s = size.width
    fun page(x: Float, d: Float) = Path().apply { moveTo(s * 0.5f, s * 0.24f); quadraticTo(s * (0.5f + d * 0.22f), s * 0.12f, s * x, s * 0.20f); lineTo(s * x, s * 0.78f); quadraticTo(s * (0.5f + d * 0.22f), s * 0.70f, s * 0.5f, s * 0.84f); close() }
    for ((x, d) in listOf(0.05f to -1f, 0.95f to 1f)) { val p = page(x, d); drawPath(p, Color(0xFFFFFBF2)); drawPath(p, INK, style = Stroke(s * 0.065f, join = StrokeJoin.Round)) }
    drawCircle(Hue.RED.color, s * 0.085f, Offset(s * 0.27f, s * 0.38f)); drawCircle(Hue.YELLOW.color, s * 0.07f, Offset(s * 0.31f, s * 0.58f)); drawCircle(Hue.BLUE.color, s * 0.09f, Offset(s * 0.72f, s * 0.46f)) }
internal fun DrawScope.bin() { val s = size.width; val c = Color(0xFFD9573F); drawLine(c, Offset(s * 0.28f, s * 0.32f), Offset(s * 0.72f, s * 0.32f), s * 0.07f, StrokeCap.Round); drawLine(c, Offset(s * 0.44f, s * 0.24f), Offset(s * 0.56f, s * 0.24f), s * 0.07f, StrokeCap.Round); drawPath(Path().apply { moveTo(s * 0.33f, s * 0.42f); lineTo(s * 0.37f, s * 0.75f); lineTo(s * 0.63f, s * 0.75f); lineTo(s * 0.67f, s * 0.42f); close() }, c) }

/** Un petit bouton de verre du haut de l'écran. */
@Composable
internal fun Small(label: String, onClick: () -> Unit, art: DrawScope.() -> Unit) {
    Box(Modifier.size(48.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) { Box(Modifier.size(42.dp).menuGlass(14.dp), contentAlignment = Alignment.Center) { Canvas(Modifier.size(28.dp)) { art() } } }
}

/** Le rond : ce qu'il y a dedans se lit, et il se remplit de la couleur demandée, comme un pot de peinture. */
internal fun DrawScope.finder(c: Offset, r: Float, fill: Float, color: Color, warm: Float, t: Float) {
    val e = r * 0.11f; val ring = Rect(c, r)
    drawCircle(Color(0x332A1C3C), r + e * 1.1f, c + Offset(0f, e * 0.6f), style = Stroke(e * 1.5f))
    if (fill > 0.004f) {
        val p = Path().apply { addOval(Rect(c, r - e * 0.2f)) }; val y = c.y + r - 2f * r * fill
        clipPath(p) { val wave = Path().apply { moveTo(c.x - r, c.y + r); lineTo(c.x - r, y); var x = -r; while (x <= r) { lineTo(c.x + x, y + sin(x / r * 5f + t * 5f) * r * 0.035f * (1f - fill * 0.6f)); x += r / 10f }; lineTo(c.x + r, c.y + r); close() }; drawPath(wave, color.copy(alpha = 0.50f)) }
    }
    drawCircle(Color.White.copy(alpha = 0.92f), r, c, style = Stroke(e)); drawCircle(Color(0x33402A60), r + e * 0.5f, c, style = Stroke(1.5f)); drawCircle(Color(0x33402A60), r - e * 0.5f, c, style = Stroke(1.5f))
    if (fill > 0.004f) drawArc(lerp(color, Color(0xFF2A2348), 0.08f), -90f, 360f * fill.coerceAtMost(1f), false, ring.topLeft, ring.size, style = Stroke(e * 0.78f, cap = StrokeCap.Round))
    // quatre repères, qui se resserrent quand la couleur est la bonne
    val a = r * (0.30f - 0.09f * warm); val b = a + r * 0.13f; for (k in 0..3) { val q = k * PI.toFloat() / 2f; val d = Offset(cos(q), sin(q)); drawLine(Color(0x55302040), c + d * a, c + d * b, e * 0.62f, StrokeCap.Round); drawLine(Color.White, c + d * a, c + d * b, e * 0.36f, StrokeCap.Round) }
}

/** Le côté d'un bouton rond du bas, selon la place. */
internal fun keySize(low: Boolean, big: Boolean): Dp = if (big) 84.dp else if (low) 56.dp else 66.dp
