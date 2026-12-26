package com.goodbrainrot.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.QuizType
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.QuizSpeed
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// ===========================================================================
// Répondre vite : la lumière dorée sous la question, l'éclair qui récompense, et les médailles de fin de série.
// Les règles sont dans QuizSpeed.
// ===========================================================================

internal fun medalKey(type: QuizType, item: QuizItem): String =
    QuizSpeed.key(type, categoryKey(type), item.id, (item.display as? QuizDisplay.Content)?.item?.folder)

/** Un éclair doré, centré sur [c], haut de 2 × [r]. */
internal fun DrawScope.drawBolt(c: Offset, r: Float, alpha: Float = 1f) {
    val p = Path().apply {
        moveTo(c.x + r * 0.22f, c.y - r); lineTo(c.x - r * 0.62f, c.y + r * 0.16f); lineTo(c.x - r * 0.08f, c.y + r * 0.16f)
        lineTo(c.x - r * 0.24f, c.y + r); lineTo(c.x + r * 0.64f, c.y - r * 0.24f); lineTo(c.x + r * 0.08f, c.y - r * 0.24f); close()
    }
    drawPath(p, Color.White, alpha, Stroke(r * 0.42f, join = StrokeJoin.Round))
    drawPath(p, Color(0xFFB86B00), alpha, Stroke(r * 0.20f, join = StrokeJoin.Round))
    drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFFEC8A), Color(0xFFFFB81F)), startY = c.y - r, endY = c.y + r), alpha)
}

/**
 * La lumière dorée : pleine quand la question commence ([from], en ms d'uptime ; 0 = pas encore), vide au bout de [ms].
 * [stopped] : la réponse est donnée, elle reste où elle en est. [lost] : une erreur, elle s'éteint.
 */
@Composable
internal fun GoldLight(from: Long, ms: Long, stopped: Boolean, lost: Boolean, modifier: Modifier = Modifier) {
    val left = remember(from) { Animatable(1f) }
    val shown = remember(from) { Animatable(1f) }
    LaunchedEffect(from, stopped, lost) {
        if (lost) { shown.animateTo(0f, tween(260)); return@LaunchedEffect }
        if (from == 0L || stopped) return@LaunchedEffect
        val rest = from + ms - android.os.SystemClock.uptimeMillis()
        if (rest > 0) { left.snapTo(rest.toFloat() / ms); left.animateTo(0f, tween(rest.toInt(), easing = LinearEasing)) } else left.snapTo(0f)
        shown.animateTo(0f, tween(320))
    }
    Canvas(modifier) {
        val a = shown.value
        if (a <= 0.01f) return@Canvas
        val h = size.height * 0.42f
        val r = size.height * 0.5f
        val y = center.y
        val w = size.width - 2f * r
        drawRoundRect(Color(0x383D2A14), Offset(r, y - h / 2f), Size(w, h), CornerRadius(h / 2f, h / 2f), alpha = a)
        val x = r + w * left.value
        if (left.value > 0.01f) {
            drawRoundRect(Color(0x59FFC93D), Offset(r - h * 0.25f, y - h * 0.8f), Size(x - r + h * 0.5f, h * 1.6f), CornerRadius(h, h), alpha = a)
            drawRoundRect(
                Brush.horizontalGradient(listOf(Color(0xFFFFE680), Color(0xFFFFB000)), startX = r, endX = x),
                Offset(r, y - h / 2f), Size(x - r, h), CornerRadius(h / 2f, h / 2f), alpha = a
            )
        }
        drawBolt(Offset(x, y), r * 0.94f, a)
    }
}

/** La pièce de la fête (première image de la planche 4 × 4). */
internal fun DrawScope.drawCoin(sheet: ImageBitmap, c: Offset, r: Float, alpha: Float = 1f) {
    val s = sheet.width / 4
    drawImage(sheet, IntOffset.Zero, IntSize(s, s), IntOffset((c.x - r).toInt(), (c.y - r).toInt()), IntSize((2 * r).toInt(), (2 * r).toInt()), alpha)
}

/** « Éclair ! × 3 » : l'étiquette qui claque sur la case trouvée, et les pièces qui jaillissent. [trigger] 0 : rien. */
@Composable
internal fun FlashCheer(trigger: Int, tile: Rect, unit: Dp, modifier: Modifier = Modifier) {
    val p = remember { Animatable(1f) }
    val pop = remember { Animatable(0f) }
    LaunchedEffect(trigger) {
        if (trigger == 0) return@LaunchedEffect
        pop.snapTo(0f); p.snapTo(0f)
        pop.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 520f), initialVelocity = 6f)
    }
    LaunchedEffect(trigger) { if (trigger > 0) { delay(10); p.animateTo(1f, tween(1450, easing = LinearEasing)) } }
    if (trigger == 0 || p.value >= 1f || tile.isEmpty) return
    val coin = ImageBitmap.imageResource(R.drawable.fx_coin)
    var origin by remember { mutableStateOf(Offset.Zero) }
    val label = stringResource(R.string.quiz_flash)
    Box(modifier.onGloballyPositioned { origin = it.positionInRoot() }) {
        Canvas(Modifier.fillMaxSize()) {
            val t = p.value * 1.45f
            val c = tile.center - origin
            val u = min(tile.width, tile.height)
            for (i in 0 until 9) {
                val a = -PI.toFloat() * (0.12f + 0.76f * i / 8f)
                val v = u * (2.1f + 0.5f * ((i * 5) % 4))
                val pos = c + Offset(cos(a) * v * t * 0.62f, sin(a) * v * t * 0.8f + u * 2.6f * t * t)
                drawCoin(coin, pos, u * 0.11f, ((1.15f - t) / 0.3f).coerceIn(0f, 1f))
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(unit * 0.10f),
            modifier = Modifier
                // sous la case, sans jamais sortir de l'écran
                .layout { m, cs ->
                    val b = m.measure(cs.copy(minWidth = 0, minHeight = 0))
                    layout(cs.maxWidth, cs.maxHeight) {
                        val edge = 10.dp.roundToPx()
                        val x = (tile.center.x - origin.x - b.width / 2f).toInt().coerceIn(edge, (cs.maxWidth - b.width - edge).coerceAtLeast(edge))
                        val y = (tile.bottom - origin.y - b.height * 0.55f).toInt().coerceIn(edge, (cs.maxHeight - b.height - edge).coerceAtLeast(edge))
                        b.place(x, y)
                    }
                }
                .graphicsLayer {
                    scaleX = pop.value; scaleY = pop.value; rotationZ = -4f
                    alpha = ((1f - p.value) / 0.16f).coerceIn(0f, 1f)
                }
                .quizPaper(3, 22.dp, color = Color(0xFFF59B0B))
                .padding(horizontal = unit * 0.24f, vertical = unit * 0.09f)
        ) {
            Canvas(Modifier.size(unit * 0.52f)) { drawBolt(center, size.minDimension * 0.46f) }
            QuizText(label, maxSp = 28f, color = Color.White, modifier = Modifier.height(unit * 0.52f))
            QuizText("×${QuizSpeed.GOLD}", maxSp = 30f, color = Color.White, modifier = Modifier.height(unit * 0.52f))
            Canvas(Modifier.size(unit * 0.50f)) { drawCoin(coin, center, size.minDimension * 0.5f) }
        }
    }
}

/** « Trop facile ! » : les médailles gagnées pendant la série, avant l'écran de fin. */
@Composable
internal fun MedalScreen(won: List<QuizItem>, onDone: () -> Unit) {
    val context = LocalContext.current
    val coin = ImageBitmap.imageResource(R.drawable.fx_coin)
    val pops = remember { won.map { Animatable(0f) } }
    LaunchedEffect(Unit) {
        delay(450)
        for (k in pops.indices) {
            SoundEngine.playXylo(listOf(784.0, 880.0, 1046.5, 1174.7, 1318.5)[k % 5], 520, 0.6f)
            Haptics.tap(context)
            pops[k].animateTo(1f, tween(240))
        }
        SoundEngine.playMagic()
    }
    val title = stringResource(R.string.quiz_medal_title)
    val text = stringResource(R.string.quiz_medal_text)
    BoxWithConstraints(Modifier.fillMaxSize().padding(14.dp), contentAlignment = Alignment.Center) {
        val land = maxWidth > maxHeight
        val unit = (72.dp * (minOf(maxWidth, maxHeight) / 400.dp)).coerceIn(52.dp, 112.dp)
        val columns = if (land) minOf(won.size, 6) else minOf(won.size, 3)
        val rows = (won.size + columns - 1) / columns
        val room = (maxHeight - unit * (if (land) 2.9f else 4.6f)) / rows
        val side = minOf(room, (minOf(maxWidth, if (land) 760.dp else 560.dp) - 40.dp) / maxOf(columns, 3), unit * (if (won.size == 1) 2.6f else 2.0f)).coerceAtLeast(44.dp)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(unit * 0.14f),
            modifier = Modifier.widthIn(max = if (land) 780.dp else 580.dp).fillMaxWidth().quizPaper(7, 34.dp).padding(horizontal = 18.dp, vertical = unit * 0.22f)
        ) {
            PaperTitle(title, Modifier.fillMaxWidth().height(unit * 0.95f))
            QuizText(text, maxSp = 22f, maxLines = 2, modifier = Modifier.fillMaxWidth().height(unit * 0.5f))
            for (r in 0 until rows) Row(horizontalArrangement = Arrangement.Center) {
                for (i in r * columns until minOf(won.size, (r + 1) * columns)) Medal(won[i], side) { pops[i].value }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(unit * 0.3f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    QuizText("+${won.size * QuizSpeed.MEDAL_COINS}", maxSp = 30f, modifier = Modifier.height(unit * 0.56f))
                    Canvas(Modifier.size(unit * 0.52f)) { drawCoin(coin, center, size.minDimension * 0.5f) }
                }
                EndButton(stringResource(R.string.quiz_medal_next), primary = true, appearAt = 900L, sign = EndIcon.NEXT, modifier = Modifier.widthIn(min = unit * 2.4f, max = unit * 3.4f).height(unit * 0.84f), onClick = onDone)
            }
        }
    }
}

@Composable
private fun Medal(item: QuizItem, side: Dp, pop: () -> Float) {
    Box(
        Modifier.size(side).padding(side * 0.05f).clearAndSetSemantics { contentDescription = item.spoken }
            .graphicsLayer { val s = pop(); scaleX = s * (1.35f - 0.35f * s); scaleY = scaleX; rotationZ = (1f - s) * -40f }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            // bord cranté de la médaille
            val r = size.minDimension / 2f
            for (k in 0 until 20) { val a = k / 20f * 2f * PI.toFloat(); drawCircle(Color(0xFFE39A12), r * 0.13f, center + Offset(cos(a), sin(a)) * (r * 0.87f)) }
            drawCircle(Brush.verticalGradient(listOf(Color(0xFFFFE27A), Color(0xFFF5A914))), r * 0.93f, center)
        }
        QuizTileContent(item, Modifier.fillMaxSize().padding(side * 0.075f).clip(CircleShape).border(side * 0.02f, Color(0xFFB87908), CircleShape))
    }
}
