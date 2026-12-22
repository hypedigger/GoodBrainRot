package com.goodbrainrot.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// ===========================================================================
// « Compte ! » : de gros objets bien rangés, qu'on compte du doigt. Chaque objet touché reçoit son numéro (et la voix
// le dit) ; après la bonne réponse, on recompte tous ensemble.
// ===========================================================================

/**
 * Rangées faciles à compter (comme sur un dé ou un boulier), celles qui donnent les plus gros objets dans une place de
 * [w] × [h]. La première disposition est la plus lisible : une autre ne la remplace que si elle fait nettement mieux
 * (dix se lit bien mieux en deux rangées de cinq : il faut un vrai gain pour y renoncer).
 */
internal fun countRows(n: Int, w: Float, h: Float): List<Int> {
    val options = when (n) {
        1, 2 -> listOf(listOf(n), List(n) { 1 })
        3 -> listOf(listOf(3), listOf(1, 2))
        4 -> listOf(listOf(2, 2), listOf(4))
        5 -> listOf(listOf(3, 2), listOf(5), listOf(2, 1, 2))
        6 -> listOf(listOf(3, 3), listOf(2, 2, 2), listOf(6))
        7 -> listOf(listOf(4, 3), listOf(2, 3, 2))
        8 -> listOf(listOf(4, 4), listOf(3, 2, 3))
        9 -> listOf(listOf(3, 3, 3), listOf(5, 4))
        10 -> listOf(listOf(5, 5), listOf(3, 4, 3))
        else -> listOf(List((n + 4) / 5) { r -> minOf(5, n - r * 5) })
    }
    fun cell(rows: List<Int>) = minOf(w / rows.max(), h / rows.size)
    val first = options.first()
    return options.drop(1).maxByOrNull { cell(it) }?.takeIf { cell(it) > cell(first) * (if (n == 10) 1.35f else 1.12f) } ?: first
}

/**
 * [marks] : objet touché → son numéro. [together] : où en est le comptage tous ensemble (0 = pas commencé) ; il
 * renumérote alors les objets dans l'ordre de lecture.
 */
@Composable
internal fun CountStage(subject: CountSubject, n: Int, marks: Map<Int, Int>, together: Int, modifier: Modifier = Modifier, onTap: (Int) -> Unit) {
    val context = LocalContext.current
    val picture = remember(subject) { trimmed(context, subject.iconRes) }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val w = maxWidth - 24.dp; val h = maxHeight - 20.dp
        val rows = countRows(n, w.value, h.value)
        val cell = minOf(w / rows.max(), h / rows.size, 190.dp)
        // la feuille s'ajuste aux objets : pas de grand vide autour de deux pommes
        Column(Modifier.fillMaxWidth().quizPaper(9, 30.dp, color = Color(0xF7FFFDF6)).padding(horizontal = 12.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            rows.forEachIndexed { r, inRow ->
                val start = rows.take(r).sum()
                Row {
                    for (index in start until start + inRow) {
                        val number = if (together > 0) (if (index < together) index + 1 else 0) else marks[index] ?: 0
                        key(subject, n, index) { CountObject(picture, index, number, Modifier.size(cell)) { onTap(index) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun CountObject(picture: Trimmed, index: Int, number: Int, modifier: Modifier, onTap: () -> Unit) {
    val hop = remember { Animatable(0f) }
    val badge = remember { Animatable(0f) }
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(120L + 45L * index)
        appear.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 320f))
    }
    LaunchedEffect(number) {
        badge.snapTo(0f)
        if (number == 0) return@LaunchedEffect
        coroutineScope {
            launch { badge.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 520f)) }
            hop.animateTo(1f, tween(150, easing = FastOutSlowInEasing))
            hop.animateTo(0f, spring(dampingRatio = 0.35f, stiffness = 420f))
        }
    }
    BoxWithConstraints(modifier.clickableNoRipple(onTap), contentAlignment = Alignment.Center) {
        val side = maxWidth
        Canvas(
            Modifier.fillMaxSize().graphicsLayer {
                val h = hop.value
                val s = appear.value * (1f + 0.14f * h)
                scaleX = s; scaleY = s
                translationY = -size.height * 0.10f * h
                rotationZ = (if (index % 2 == 0) 9f else -9f) * h + (if (index % 3 == 0) -3f else if (index % 3 == 1) 2f else 0f)
            }
        ) {
            if (number > 0) {
                val r = size.minDimension * 0.56f * badge.value.coerceIn(0.01f, 1f)
                drawCircle(Brush.radialGradient(listOf(QuizGold.copy(alpha = 0.75f), QuizGold.copy(alpha = 0f)), center, r), r)
            }
            val s = minOf(size.width * 0.86f / picture.size.width, size.height * 0.84f / picture.size.height)
            val w = picture.size.width * s; val h = picture.size.height * s
            drawImage(
                picture.image, srcOffset = picture.offset, srcSize = picture.size,
                dstOffset = IntOffset(((size.width - w) / 2f).roundToInt(), ((size.height - h) / 2f).roundToInt()),
                dstSize = IntSize(w.roundToInt(), h.roundToInt()), filterQuality = FilterQuality.Medium
            )
        }
        if (number > 0) {
            val d = (side * 0.36f).coerceIn(22.dp, 46.dp)
            Box(
                Modifier.align(Alignment.BottomEnd).offset(x = -side * 0.02f, y = -side * 0.01f).size(d)
                    .graphicsLayer { scaleX = badge.value; scaleY = badge.value },
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    drawCircle(Color.White)
                    drawCircle(Brush.verticalGradient(listOf(Color(0xFF86C5FF), Color(0xFF2F7FE0))), radius = size.minDimension * 0.43f)
                }
                val sp = with(LocalDensity.current) { (d * (if (number > 9) 0.46f else 0.56f)).toSp() }
                Text("$number", fontSize = sp, lineHeight = sp, fontWeight = FontWeight.Black, fontFamily = QuizFont, color = Color.White, maxLines = 1, softWrap = false)
            }
        }
    }
}
