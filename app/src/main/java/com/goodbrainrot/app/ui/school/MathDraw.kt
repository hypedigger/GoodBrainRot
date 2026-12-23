package com.goodbrainrot.app.ui.school

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.goodbrainrot.app.ui.Trimmed
import com.goodbrainrot.app.ui.trimmed
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

// Les dessins des activités « nombres » : nombres écrits, objets, horloge, pièces de jeu.

/** Un nombre ou un calcul, écrit avec les chiffres qu'on trace, sur une ligne, à la plus grande taille qui tient. */
@Composable
internal fun NumberView(text: String, modifier: Modifier, name: String = text) {
    Canvas(modifier.semantics { contentDescription = name }) { numbers(text, Rect(Offset.Zero, size)) }
}

internal fun DrawScope.numbers(text: String, area: Rect) {
    val glyphs = text.filter { it != ' ' }.mapNotNull { Glyphs.of("$it") }
    if (glyphs.isEmpty()) return
    val gap = 30f; val margin = 17f
    fun symbol(g: Glyphs.Glyph) = !g.text[0].isLetterOrDigit()
    val wide = glyphs.sumOf { (it.right - it.left).toDouble() }.toFloat() + gap * (glyphs.size - 1) + 2 * margin
    val k = min(area.width / wide, area.height / (100f + 2 * margin))
    var x = area.center.x - wide * k / 2f + margin * k; val y = area.center.y - 50f * k
    for (g in glyphs) {
        inkGlyph(g, Placing(k, x - g.left * k, y), Rect(x, y, x + (g.right - g.left) * k, y + 100f * k), plain = symbol(g))
        x += (g.right - g.left + gap) * k
    }
}

/** Un dessin rogné, centré en [c], dans un carré de côté [side]. */
internal fun DrawScope.picture(p: Trimmed, c: Offset, side: Float, alpha: Float = 1f) {
    val s = min(side / p.size.width, side / p.size.height); val w = p.size.width * s; val h = p.size.height * s
    drawImage(p.image, p.offset, p.size, IntOffset((c.x - w / 2f).toInt(), (c.y - h / 2f).toInt()), IntSize(w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1)), alpha, filterQuality = FilterQuality.Medium)
}

/** Les objets à compter ou à acheter : dessins de l'appli sans visage sur les objets. */
internal object MathArt {
    val COUNTED = listOf("quiz_apple", "quiz_star", "ic_car", "ic_rocket", "ic_boat", "ic_plane")
    val TOYS = listOf("ic_car", "ic_rocket", "ic_boat", "ic_plane", "ic_bus", "ic_drum", "ic_guitar", "ic_palette", "quiz_apple", "ic_helicopter", "ic_learn", "ic_fire_truck")
    private val cache = HashMap<String, Trimmed>()
    fun of(context: Context, name: String): Trimmed = cache.getOrPut(name) { trimmed(context, context.resources.getIdentifier(name, "drawable", context.packageName)) }
}

// ---------------------------------------------------------------------------
// L'horloge
// ---------------------------------------------------------------------------

private val ClockInk = Color(0xFF3A1D5C)
private val HourRed = Color(0xFFEF4F6B)
private val MinuteBlue = Color(0xFF2F7FE0)

/** Cadran de papier : petite aiguille rouge des heures, grande aiguille bleue des minutes ; mêmes couleurs pour les chiffres et les traits. */
internal fun DrawScope.clock(hourAngle: Float, minuteAngle: Float, c: Offset, r: Float) {
    drawCircle(Color(0x553C2814), r * 1.01f, Offset(c.x, c.y + r * 0.035f))
    drawCircle(ClockInk, r, c); drawCircle(Brush.verticalGradient(listOf(Color(0xFFFFE08A), Color(0xFFFFB84D)), c.y - r, c.y + r), r * 0.965f, c)
    drawCircle(ClockInk, r * 0.845f, c); drawCircle(Color(0xFFFFFDF6), r * 0.815f, c)
    for (i in 0 until 60) {
        val a = i * 6f * PI.toFloat() / 180f; val d = Offset(sin(a), -cos(a)); val five = i % 5 == 0
        drawLine(if (five) MinuteBlue else Color(0xFFB9C6DD), c + d * (r * 0.79f), c + d * (r * (if (five) 0.725f else 0.755f)), r * (if (five) 0.028f else 0.012f), StrokeCap.Round)
    }
    for (h in 1..12) {
        val a = h * 30f * PI.toFloat() / 180f; val o = Offset(c.x + sin(a) * r * 0.612f, c.y - cos(a) * r * 0.612f); val s = r * (if (h % 3 == 0) 0.21f else 0.17f)
        thinNumbers("$h", Rect(o.x - s, o.y - s * 0.62f, o.x + s, o.y + s * 0.62f), if (h % 3 == 0) ClockInk else Color(0xFF7A6A92))
    }
    fun hand(angle: Float, len: Float, width: Float, color: Color) {
        val a = angle * PI.toFloat() / 180f; val d = Offset(sin(a), -cos(a))
        drawLine(ClockInk, c - d * (r * 0.09f), c + d * len, width + r * 0.035f, StrokeCap.Round); drawLine(color, c - d * (r * 0.09f), c + d * len, width, StrokeCap.Round)
        drawCircle(ClockInk, width * 0.98f + r * 0.0175f, c + d * len); drawCircle(color, width * 0.98f, c + d * len)
    }
    // elles s'arrêtent avant les nombres : tous restent lisibles
    hand(minuteAngle, r * 0.405f, r * 0.055f, MinuteBlue); hand(hourAngle, r * 0.23f, r * 0.085f, HourRed)
    drawCircle(ClockInk, r * 0.085f, c); drawCircle(Color(0xFFFFD24D), r * 0.055f, c)
}

/** Chiffres fins d'une seule couleur (cadran, pièces). */
internal fun DrawScope.thinNumbers(text: String, area: Rect, color: Color, weight: Float = 13f) {
    val glyphs = text.mapNotNull { Glyphs.of("$it") }; val gap = 24f
    val wide = glyphs.sumOf { (it.right - it.left).toDouble() }.toFloat() + gap * (glyphs.size - 1) + 14f
    val k = min(area.width / wide, area.height / 114f); var x = area.center.x - wide * k / 2f + 7f * k
    for (g in glyphs) { lineGlyph(g, Placing(k, x - g.left * k, area.center.y - 50f * k), color, weight); x += (g.right - g.left + gap) * k }
}

/** [onDrag] : l'horloge se règle au doigt ; chaque aiguille se prend séparément. Les aiguilles glissent vers leur place. */
@Composable
internal fun ClockView(time: MathRules.Time, name: String, modifier: Modifier, hint: MathRules.Time? = null, onDrag: ((minuteHand: Boolean, angle: Float) -> Unit)? = null) {
    val now by rememberUpdatedState(time); val drag by rememberUpdatedState(onDrag)
    // au plus court, sans repasser par tout le cadran
    fun near(from: Float, to: Float): Float { val d = ((to - from) % 360f + 540f) % 360f - 180f; return from + d }
    val hour = remember { Animatable(time.hourAngle) }; val minute = remember { Animatable(time.minuteAngle) }
    LaunchedEffect(time) { hour.animateTo(near(hour.value, time.hourAngle), spring(dampingRatio = 0.7f, stiffness = 500f)) }
    LaunchedEffect(time) { minute.animateTo(near(minute.value, time.minuteAngle), spring(dampingRatio = 0.7f, stiffness = 500f)) }
    Canvas(
        modifier.aspectRatio(1f).semantics { contentDescription = name }.then(if (onDrag == null) Modifier else Modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                fun angle(o: Offset) = atan2(o.x - size.width / 2f, -(o.y - size.height / 2f)) * 180f / PI.toFloat()
                // l'aiguille la plus proche du doigt : le long de la petite près du centre, la grande au bord
                val r = size.width / 2f; val d = hypot(down.position.x - r, down.position.y - r) / r
                fun off(a: Float) = kotlin.math.abs(((angle(down.position) - a) % 360f + 540f) % 360f - 180f)
                val minuteHand = when { d > 0.55f -> true; off(now.hourAngle) < 30f && off(now.minuteAngle) >= 30f -> false; off(now.minuteAngle) < 30f && off(now.hourAngle) >= 30f -> true; else -> d > 0.33f }
                drag?.invoke(minuteHand, angle(down.position)); down.consume()
                while (true) {
                    val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == down.id } ?: break
                    if (!c.pressed) break
                    drag?.invoke(minuteHand, angle(c.position)); c.consume()
                }
            }
        })
    ) {
        val r = size.minDimension * 0.485f
        clock(hour.value, minute.value, center, r)
        if (hint != null) for ((angle, tint) in listOf(hint.hourAngle to HourRed, hint.minuteAngle to MinuteBlue)) {
            val a = angle * PI.toFloat() / 180f; val o = Offset(center.x + sin(a) * r * 0.612f, center.y - cos(a) * r * 0.612f)
            drawCircle(tint, r * 0.15f, o, 0.22f); drawCircle(tint, r * 0.15f, o, 0.9f, Stroke(r * 0.022f))
        }
    }
}

// ---------------------------------------------------------------------------
// Les pièces de la marchande : des jetons de jeu, d'aucun pays, chacun sa couleur et sa taille
// ---------------------------------------------------------------------------

private val CoinColors = mapOf(1 to (Color(0xFFFFC7A0) to Color(0xFFE07B3C)), 2 to (Color(0xFFE6EBF2) to Color(0xFF93A2B8)), 5 to (Color(0xFFFFE68C) to Color(0xFFF2A81D)), 10 to (Color(0xFFBDF0CF) to Color(0xFF35A96A)))
internal fun coinSize(value: Int): Float = when (value) { 1 -> 0.78f; 2 -> 0.86f; 5 -> 0.93f; else -> 1f }

internal fun DrawScope.playCoin(value: Int, c: Offset, r: Float) {
    val (light, deep) = CoinColors.getValue(value)
    drawCircle(Color(0x443C2814), r, Offset(c.x, c.y + r * 0.07f)); drawCircle(deep, r, c)
    for (i in 0 until 20) { val a = i * 18f * PI.toFloat() / 180f; val d = Offset(cos(a), sin(a)); drawLine(light, c + d * (r * 0.90f), c + d * (r * 0.96f), r * 0.05f, StrokeCap.Round) }
    drawCircle(Brush.verticalGradient(listOf(light, lerpColor(light, deep, 0.45f)), c.y - r, c.y + r), r * 0.82f, c)
    drawCircle(deep, r * 0.70f, c, 0.55f, Stroke(r * 0.05f))
    thinNumbers("$value", Rect(c.x - r * 0.50f, c.y - r * 0.44f, c.x + r * 0.50f, c.y + r * 0.44f), ClockInk, 17f)
    drawArc(Color.White, 205f, 60f, false, Offset(c.x - r * 0.76f, c.y - r * 0.76f), Size(r * 1.52f, r * 1.52f), 0.75f, Stroke(r * 0.07f, cap = StrokeCap.Round))
}
private fun lerpColor(a: Color, b: Color, t: Float) = androidx.compose.ui.graphics.lerp(a, b, t)

@Composable
internal fun CoinView(value: Int, modifier: Modifier) {
    Canvas(modifier.semantics { contentDescription = "$value" }) { playCoin(value, center, size.minDimension * 0.48f * coinSize(value)) }
}

/** Un petit bond à l'apparition. */
@Composable
internal fun Modifier.popIn(key: Any, delayMs: Long = 0L): Modifier {
    val a = remember(key) { Animatable(0f) }
    LaunchedEffect(key) { kotlinx.coroutines.delay(delayMs); a.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 380f)) }
    return this.graphicsLayer { scaleX = a.value; scaleY = a.value; alpha = a.value.coerceIn(0f, 1f) }
}
