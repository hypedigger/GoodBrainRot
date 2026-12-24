package com.goodbrainrot.app.ui.school

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.QuizType
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.ui.QuizDisplay
import com.goodbrainrot.app.ui.QuizGold
import com.goodbrainrot.app.ui.QuizInk
import com.goodbrainrot.app.ui.QuizItem
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.Trimmed
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.quizStar
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// ===========================================================================
// Les cinq activités « nombres » (7-8 ans) : compter loin, comparer, plus et moins, l'heure, la marchande. On touche, on
// déplace, on voit : chaque question se résout avec des objets avant de se résoudre de tête. Règles dans MathRules.
// ===========================================================================

private const val QUESTIONS = 8
/** Réponses proposées. */
private const val ANSWERS = 4

/** Une série au niveau de l'enfant ; [level] ne change qu'entre deux séries. */
private class MathSeries(val s: Series, val level: Int)

@Composable
private fun mathSeries(game: MathGame): MathSeries {
    val s = rememberSeries(QUESTIONS, "maths_${game.id}", ANSWERS)
    val level = remember(s.serial) { MathLevels.now(game) }
    s.finish = { stars -> if (MathLevels.finish(game, level, stars)) badgeItem(game, level) else null }
    return MathSeries(s, level)
}

/** L'autocollant d'un niveau réussi : l'image de l'activité et une, deux ou trois étoiles. */
internal fun badgeItem(game: MathGame, level: Int): QuizItem = QuizItem(MathLevels.key(game, level), "", QuizDisplay.Drawn { m ->
    val context = LocalContext.current
    val art = remember(game) { MathArt.of(context, "school_${game.id}") }
    Canvas(m) {
        picture(art, Offset(center.x, size.height * 0.40f), size.minDimension * 0.76f)
        val r = size.minDimension * 0.115f
        for (k in 0 until level) quizStar(Offset(center.x + (k - (level - 1) / 2f) * r * 2.1f, size.height * 0.88f), r, true)
    }
})

@Composable
private fun MathScreen(m: MathSeries, decor: QuizType, text: String, onBack: () -> Unit, onOpenReward: (String) -> Unit, stageShare: Float = 1.2f, side: Float = 0.5f, stage: (@Composable (Modifier) -> Unit)?, answers: @Composable (Modifier) -> Unit) =
    SeriesScreen(m.s, decor, QuizType.COUNT, PAGE_MATHS, text, onBack, onOpenReward, stageShare, side, stage, answers)

/** Les nombres proposés. */
@Composable
private fun NumberChoices(s: Series, id: String, numbers: List<Int>, target: Int, modifier: Modifier, onRight: () -> Unit) =
    Choices(s, numbers, { "$it" }, "$target", modifier, aspect = 1.25f, maxTile = 210.dp, onTap = { if (it == target) onRight() else s.wrong(id, "$it", "$it") }) { NumberView("$it", Modifier.fillMaxSize(0.94f)) }

private fun numberItem(n: Int) = QuizItem("m$n", "$n", QuizDisplay.Drawn { NumberView("$n", it) })
private fun textItem(id: String, text: String, spoken: String) = QuizItem(id, spoken, QuizDisplay.Drawn { NumberView(text, it, spoken.ifEmpty { text }) })

// ---------------------------------------------------------------------------
// Compter loin : des boîtes de dix, et ce qui reste
// ---------------------------------------------------------------------------

/**
 * [n] objets rangés par boîtes de dix. [marks] : boîte (0, 1…) ou objet seul (100, 101…) déjà compté → le total à ce moment-là.
 */
@Composable
internal fun TenStage(n: Int, picture: Trimmed, marks: Map<Int, Int>, modifier: Modifier, onTap: ((Int) -> Unit)? = null) {
    val tens = n / 10; val ones = n % 10
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val cells = tens + (if (ones > 0) 1 else 0); val gap = if (cells > 6) 6.dp else 9.dp
        val (cols, w, h) = bestGrid(cells, maxWidth.value, maxHeight.value, gap.value, 2.25f, 340f)
        Column(verticalArrangement = Arrangement.spacedBy(gap), horizontalAlignment = Alignment.CenterHorizontally) {
            (0 until cells).chunked(cols).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    for (i in row) key(n, i) {
                        val box = i < tens
                        BoxWithConstraints(Modifier.size(w.dp, h.dp).popIn(n * 100 + i, 60L * i)) {
                            val lit = box && i in marks
                            if (box) Box(
                                Modifier.fillMaxSize().then(if (onTap == null) Modifier else Modifier.clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { onTap(i) }.semantics { contentDescription = "10" })
                                    .quizPaper(i * 3 + 2, 12.dp, color = if (lit) Color(0xFFFFE99A) else Color(0xFFFFFDF6), lift = 3.dp)
                            )
                            val cell = minOf(maxWidth / 5.4f, maxHeight / 2.3f)
                            Column(Modifier.align(Alignment.Center)) {
                                for (r in 0..1) Row {
                                    for (c in 0..4) {
                                        val k = r * 5 + c; val here = box || k < ones; val one = 100 + k; val on = !box && one in marks
                                        Box(
                                            Modifier.size(cell).then(if (box || onTap == null || !here) Modifier else Modifier.clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { onTap(one) }.semantics { contentDescription = "1" }),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Canvas(Modifier.fillMaxSize()) {
                                                if (on) drawCircle(QuizGold, size.minDimension * 0.50f, alpha = 0.6f)
                                                if (here) picture(picture, center, size.minDimension * 0.84f)
                                            }
                                            if (on) CountBadge(marks.getValue(one), cell * 0.62f, Modifier.align(Alignment.BottomEnd))
                                        }
                                    }
                                }
                            }
                            if (lit) CountBadge(marks.getValue(i), minOf(maxHeight * 0.62f, 46.dp), Modifier.align(Alignment.Center))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CountBadge(n: Int, side: Dp, modifier: Modifier) {
    Canvas(modifier.size(side * (if (n > 9) 1.35f else 1f), side).popIn(n)) {
        val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2f, size.height / 2f); val e = size.height * 0.07f
        drawRoundRect(Color.White, cornerRadius = r); drawRoundRect(Color(0xFF2F7FE0), Offset(e, e), Size(size.width - 2 * e, size.height - 2 * e), r)
        thinNumbers("$n", Rect(size.width * 0.14f, size.height * 0.20f, size.width * 0.86f, size.height * 0.80f), Color.White, 19f)
    }
}

@Composable
internal fun CountFarScreen(onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current
    val m = mathSeries(MathGame.COUNT); val s = m.s
    val last = remember { intArrayOf(0) }
    val n = remember(s.round) { MathRules.count(m.level, Random, last[0]).also { last[0] = it } }
    val numbers = remember(s.round) { MathRules.near(n, ANSWERS, Random, 1, 100) }
    val picture = remember(s.round) { MathArt.of(context, MathArt.COUNTED.random()) }
    val marks = remember(s.round) { mutableStateMapOf<Int, Int>() }
    val ask = stringResource(R.string.maths_how_many)
    s.say = { Tts.speak(ask) }
    fun mark(i: Int) { if (i !in marks) marks[i] = (marks.values.maxOrNull() ?: 0) + (if (i < 100) 10 else 1) }
    MathScreen(m, QuizType.COUNT, ask, onBack, onOpenReward, stageShare = 1.35f, stage = { md ->
        Box(md.quizPaper(9, 26.dp, color = Color(0xCCFFFDF6)).padding(10.dp), contentAlignment = Alignment.Center) {
            TenStage(n, picture, marks, Modifier.fillMaxSize()) { i -> if (s.open && i !in marks) { mark(i); Haptics.tap(context); Tts.speak("${marks[i]}") } }
        }
    }) { md ->
        NumberChoices(s, "n$n", numbers, n, md) {
            s.right("n$n", numberItem(n)) {
                // on recompte ensemble : dix, vingt, trente… puis un par un
                marks.clear(); delay(200)
                for (i in 0 until n / 10) { mark(i); SoundEngine.playXylo(523.25 * Math.pow(1.122462, i.toDouble()), 380, 0.4f); delay(230) }
                for (k in 0 until n % 10) { mark(100 + k); SoundEngine.playXylo(1046.5 * Math.pow(1.0595, k.toDouble()), 260, 0.3f); delay(140) }
                Tts.speak("$n"); awaitVoice(700, 2400)
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Comparer
// ---------------------------------------------------------------------------

@Composable
internal fun CompareScreen(onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current
    val m = mathSeries(MathGame.COMPARE); val s = m.s
    val q = remember(s.round) { MathRules.compare(m.level, s.index, Random) }
    val picture = remember(s.round) { MathArt.of(context, MathArt.COUNTED.random()) }
    val ask = stringResource(if (!q.pick) R.string.maths_which_sign else if (q.more) R.string.maths_where_more else R.string.maths_where_less)
    val told = stringResource(when (q.sign) { "<" -> R.string.maths_is_less; ">" -> R.string.maths_is_more; else -> R.string.maths_is_same }, q.a, q.b)
    s.say = { Tts.speak(ask) }
    val item = remember(q) { textItem("${q.a}${q.sign}${q.b}", "${q.a}${q.sign}${q.b}", "${maxOf(q.a, q.b)}") }      // touché à la fin : le plus grand se dit
    val id = "${q.a}${q.sign}${q.b}"
    val text = if (s.solved) told else ask
    if (q.pick) MathScreen(m, QuizType.COUNT, text, onBack, onOpenReward, side = 0.30f, stage = null) { md ->
        val best = if ((q.a > q.b) == q.more) "a" else "b"
        // deux tas, côte à côte ou l'un sur l'autre selon l'écran
        BoxWithConstraints(md) {
            val aspect = if (maxWidth > maxHeight) 0.95f else 1.35f
            Choices(s, listOf("a" to q.a, "b" to q.b), { it.first }, best, Modifier.fillMaxSize(), aspect = aspect, maxTile = 520.dp, minCols = 1, nameOf = { "${it.second}" }, onTap = {
                if (it.first == best) s.right(id, item) { delay(200) } else s.wrong(id, it.first, "${it.second}")
            }) { (_, n) ->
                Column(Modifier.fillMaxSize().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Pile(n, picture, Modifier.weight(1f).fillMaxWidth())
                    // le nombre ne se montre qu'une fois trouvé : c'est l'œil qui compare
                    Box(Modifier.fillMaxWidth().height(44.dp)) { if (s.solved || s.tried.isNotEmpty()) NumberView("$n", Modifier.fillMaxSize().popIn(s.round)) }
                }
            }
        }
    } else MathScreen(m, QuizType.NUMBER, text, onBack, onOpenReward, stageShare = 1.05f, stage = { md ->
        Row(md, verticalAlignment = Alignment.CenterVertically) {
            for (side in 0..1) {
                val n = if (side == 0) q.a else q.b
                Column(Modifier.weight(1f).fillMaxHeight().padding(2.dp).quizPaper(7 + side * 4, 24.dp).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (m.level == 2) TenStage(n, picture, emptyMap(), Modifier.weight(1f).fillMaxWidth())
                    NumberView("$n", if (m.level == 2) Modifier.fillMaxWidth().height(if (bigScreen()) 100.dp else 58.dp) else Modifier.weight(1f).fillMaxWidth())
                }
                if (side == 0) Box(Modifier.size(if (bigScreen()) 96.dp else 62.dp), contentAlignment = Alignment.Center) {
                    // la place du signe
                    if (s.solved) NumberView(q.sign, Modifier.fillMaxSize().popIn(s.round))
                    else Canvas(Modifier.size(if (bigScreen()) 74.dp else 46.dp)) { drawCircle(Color(0xE6FFFFFF)); drawCircle(Color(0xFF8F84A8), style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 6.dp.toPx())))) }
                }
            }
        }
    }) { md ->
        Choices(s, listOf("<", "=", ">"), { it }, q.sign, md, maxTile = 150.dp, minCols = 3, onTap = {
            if (it == q.sign) s.right(id, item) { delay(900) } else s.wrong(id, it, null)
        }) { NumberView(it, Modifier.fillMaxSize(0.86f)) }
    }
}

/** Un petit tas d'objets bien rangés. */
@Composable
private fun Pile(n: Int, picture: Trimmed, modifier: Modifier) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val (cols, w) = bestGrid(n, maxWidth.value, maxHeight.value, 2f, 1f, 84f)
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            (0 until n).chunked(cols).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) { for (i in row) Canvas(Modifier.size(w.dp)) { picture(picture, center, size.minDimension * 0.86f) } } }
        }
    }
}

// ---------------------------------------------------------------------------
// Plus et moins
// ---------------------------------------------------------------------------

@Composable
internal fun SumsScreen(onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current
    val m = mathSeries(MathGame.SUMS); val s = m.s
    val q = remember(s.round) { MathRules.sum(m.level, s.index, Random) }
    val numbers = remember(s.round) { MathRules.near(q.answer, ANSWERS, Random, 0, 20) }
    val art = remember(s.round) { MathArt.COUNTED.shuffled().take(2).map { MathArt.of(context, it) } }
    val ask = stringResource(if (q.hole) R.string.maths_how_many_missing else if (q.plus) R.string.maths_how_many_together else R.string.maths_how_many_left)
    val id = q.text(true)
    s.say = { Tts.speak(ask) }
    var counted by remember(s.round) { mutableIntStateOf(0) }
    MathScreen(m, QuizType.NUMBER, ask, onBack, onOpenReward, stageShare = 1.35f, stage = { md ->
        Column(md.quizPaper(9, 26.dp, color = Color(0xEBFFFDF6)).padding(horizontal = 10.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            SumScene(q, art[0], s.round, s.solved, counted, Modifier.weight(1f).fillMaxWidth())
            NumberView(q.text(s.solved), Modifier.fillMaxWidth().height(if (bigScreen()) 116.dp else 64.dp))
        }
    }) { md ->
        NumberChoices(s, id, numbers, q.answer, md) {
            s.right(id, textItem(id, id, "${q.total}")) {
                // ce qui répond à la question est recompté, objet après objet
                for (k in 1..q.answer) { counted = k; SoundEngine.playXylo(659.25 * Math.pow(1.0595, k.toDouble()), 260, 0.32f); delay(if (q.answer > 10) 110 else 190) }
                Tts.speak("${q.answer}"); awaitVoice(700, 2200)
            }
        }
    }
}

/**
 * Les objets du calcul. Addition : le second groupe vient rejoindre le premier. Soustraction : ceux qu'on enlève s'en vont en
 * sautant et laissent leur ombre. Nombre caché : des places vides, à compter.
 */
@Composable
private fun SumScene(q: MathRules.Sum, picture: Trimmed, round: Int, solved: Boolean, counted: Int, modifier: Modifier) {
    val move = remember(round) { Animatable(0f) }
    LaunchedEffect(round) { delay(650); move.animateTo(1f, tween(1100, easing = FastOutSlowInEasing)) }
    val fill by animateFloatAsState(if (solved && q.hole) 1f else 0f, tween(500), label = "fill")
    val all = if (q.plus) q.a + q.b else q.a
    Canvas(modifier.semantics { contentDescription = q.text(solved) }) {
        // par rangées de cinq (dix quand la feuille est large) : on voit d'un coup d'œil
        val cols = listOf(5, 10).maxBy { c -> min(size.width / (c + 0.4f), size.height / ((all + c - 1) / c)) }
        val rows = (all + cols - 1) / cols
        val cell = min(min(size.width / (cols + 0.4f), size.height / rows), 92.dp.toPx())
        val split = if (cols == 10) cell * 0.4f else 0f       // un espace au milieu de dix
        val x0 = center.x - (min(all, cols) * cell + (if (all > 5) split else 0f)) / 2f; val y0 = center.y - rows * cell / 2f
        val t = move.value
        for (i in 0 until all) {
            val c = i % cols; val o = Offset(x0 + (c + 0.5f) * cell + (if (c >= 5) split else 0f), y0 + (i / cols + 0.5f) * cell)
            val second = i >= (if (q.plus) q.a else q.total)
            val rank = if (q.hole) i - q.a + 1 else i + 1
            val lit = counted > 0 && rank in 1..counted && (!q.hole || second) && (q.plus || !second)
            if (lit) drawCircle(QuizGold, cell * 0.47f, o, 0.65f)
            // à chacun son moment : les objets bougent l'un après l'autre
            val u = ((t * 1.6f) - 0.6f * (i - (if (q.plus) q.a else q.total)).coerceAtLeast(0) / q.b).coerceIn(0f, 1f)
            when {
                !second -> picture(picture, o, cell * 0.86f)
                q.hole -> {
                    drawCircle(Color(0xFF8F84A8), cell * 0.36f, o, 0.9f * (1f - fill), Stroke(cell * 0.05f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(cell * 0.13f, cell * 0.12f))))
                    if (fill > 0f) picture(picture, o, cell * 0.86f * fill, fill)
                }
                q.plus -> {
                    val from = Offset(size.width + cell, o.y)
                    if (!lit) drawCircle(Color(0xFF7FB3FF), cell * 0.45f, Offset(from.x + (o.x - from.x) * u, o.y - sin(u * 3f * PI.toFloat()).let { abs(it) } * cell * 0.25f), 0.35f)
                    picture(picture, Offset(from.x + (o.x - from.x) * u, o.y - abs(sin(u * 3f * PI.toFloat())) * cell * 0.25f), cell * 0.86f)
                }
                else -> {
                    picture(picture, o, cell * 0.86f, if (u > 0f) 0.16f else 1f)
                    if (u > 0f && u < 1f) picture(picture, Offset(o.x + (size.width + cell - o.x) * u, o.y - abs(sin(u * 3f * PI.toFloat())) * cell * 0.4f), cell * 0.86f)
                    if (u >= 1f) for (d in listOf(-1f, 1f)) drawLine(Color(0xFFE5687F), Offset(o.x - cell * 0.22f, o.y - d * cell * 0.22f), Offset(o.x + cell * 0.22f, o.y + d * cell * 0.22f), cell * 0.07f, StrokeCap.Round, alpha = 0.8f)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// L'heure
// ---------------------------------------------------------------------------

/** « 3:30 », « 3 h 30 » : comme on l'écrit dans la langue. */
@Composable
private fun written(t: MathRules.Time): String = if (t.m == 0) stringResource(R.string.maths_time_full, t.h) else stringResource(R.string.maths_time, t.h, t.m)

@Composable
internal fun ClockScreen(onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current
    val m = mathSeries(MathGame.CLOCK); val s = m.s
    val phrases = stringArrayResource(R.array.maths_times)
    val t = remember(s.round) { MathRules.time(m.level, Random) }
    val set = s.index % 2 == 1            // une fois sur deux, c'est l'enfant qui règle l'horloge
    val step = if (m.level == 3) 15 else 30
    val times = remember(s.round) { MathRules.times(t, m.level, ANSWERS, Random) }; val digits = times.associateWith { written(it) }
    var mine by remember(s.round) { mutableStateOf(MathRules.Time(12, 0).let { if (it == t) MathRules.Time(6, 0) else it }) }
    val id = "${t.h}:${t.m}"; val phrase = phrases[t.phrase]
    val ask = if (set) stringResource(R.string.maths_set_clock) else stringResource(R.string.maths_what_time)
    s.say = { if (set) Tts.speak(phrase) else Tts.speak(ask) }
    val item = remember(t) { QuizItem("t$id", phrase, QuizDisplay.Drawn { ClockView(t, phrase, it) }) }
    fun won() = s.right(id, item) { Tts.speak(phrase); awaitVoice(900, 2800) }
    MathScreen(m, QuizType.NUMBER, if (s.solved) phrase else ask, onBack, onOpenReward, stageShare = if (set) 1.9f else 1.25f, stage = { md ->
        Box(md, contentAlignment = Alignment.Center) {
            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val side = minOf(maxWidth, maxHeight, 460.dp)
                ClockView(if (set) mine else t, if (set) phrases[mine.phrase] else ask, Modifier.size(side), hint = if (set && s.open && s.tried.size >= 2) t else null, onDrag = if (!set) null else ({ minute, a ->
                    if (s.open) {
                        val next = MathRules.drag(mine, minute, a, step)
                        if (next != mine) { mine = next; Haptics.tap(context); SoundEngine.playTick() }
                    }
                }))
            }
        }
    }) { md ->
        if (set) Column(md, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
            Box(Modifier.widthIn(max = 420.dp).fillMaxWidth().quizPaper(15, 22.dp).padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    QuizText(written(t), maxSp = if (bigScreen()) 56f else 38f)
                    QuizText(phrase, maxSp = if (bigScreen()) 26f else 18f, maxLines = 2, weight = androidx.compose.ui.text.font.FontWeight.Bold)
                }
            }
            val ok = stringResource(R.string.maths_ready)
            PaperButton(ok, ok, true, Modifier.widthIn(max = if (bigScreen()) 420.dp else 300.dp).fillMaxWidth().height(if (bigScreen()) 76.dp else 60.dp).onGloballyPositioned { s.target = it.boundsInRoot() }, { checkMark(it) }) {
                if (s.open) { if (mine == t) won() else s.wrong(id, "$mine", phrases[mine.phrase]) }
            }
        } else Choices(s, times, { "${it.h}:${it.m}" }, id, md, aspect = 1.7f, maxTile = 260.dp, nameOf = { digits[it].orEmpty() }, onTap = { if (it == t) won() else s.wrong(id, "${it.h}:${it.m}", phrases[it.phrase]) }) {
            QuizText(written(it), maxSp = (if (bigScreen()) 64f else 40f) * (if (m.level > 1) 0.68f else 1f), modifier = Modifier.padding(horizontal = 8.dp))
        }
    }
}

// ---------------------------------------------------------------------------
// La marchande
// ---------------------------------------------------------------------------

@Composable
internal fun ShopScreen(onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current
    val m = mathSeries(MathGame.SHOP); val s = m.s
    val last = remember { intArrayOf(0) }
    val basket = remember(s.round) { MathRules.basket(m.level, Random, last[0]).also { last[0] = it.total } }
    val toys = remember(s.round) { MathArt.TOYS.shuffled().take(basket.prices.size).map { MathArt.of(context, it) } }
    val coins = MathRules.coins(m.level)
    val tray = remember(s.round) { mutableStateListOf<Int>() }
    var note by remember(s.round) { mutableIntStateOf(0) }      // -1 pas assez, 1 trop
    val sum = tray.sum()
    val showSum = m.level == 1 || s.tried.isNotEmpty() || s.solved     // les grands comptent de tête, sauf après une erreur
    val ask = stringResource(if (note > 0) R.string.maths_too_much else if (note < 0) R.string.maths_not_enough else if (basket.prices.size > 1) R.string.maths_pay_both else R.string.maths_pay)
    s.say = { Tts.speak(ask) }
    val id = "p${basket.total}"
    MathScreen(m, QuizType.COUNT, ask, onBack, onOpenReward, stageShare = 0.6f, side = 0.41f, stage = { md ->
        Row(md, horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
            toys.forEachIndexed { i, toy -> Toy(toy, basket.prices[i], s.solved, s.round * 10 + i, Modifier.weight(1f, fill = false).widthIn(max = 260.dp).fillMaxHeight()) }
        }
    }) { md ->
        BoxWithConstraints(md) { val big = bigScreen(); val coin = if (big) 128.dp else if (maxHeight < 330.dp) 62.dp else 82.dp; Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
            // le comptoir : les pièces posées ; en toucher une la reprend
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().quizPaper(12, 24.dp, color = Color(0xFFE6F6E8)).padding(8.dp), contentAlignment = Alignment.Center) {
                val room = maxWidth
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    BoxWithConstraints(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        val (cols, w) = bestGrid(tray.size.coerceAtLeast(6), maxWidth.value, maxHeight.value, 4f, 1f, if (big) 118f else 76f, 2)
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            tray.indices.chunked(cols).forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    for (i in row) CoinView(tray[i], Modifier.size(w.dp).popIn("$i ${tray[i]}").clickable(remember { MutableInteractionSource() }, null, role = Role.Button) {
                                        if (s.open && i < tray.size) { tray.removeAt(i); note = 0; SoundEngine.playUndo() }
                                    })
                                }
                            }
                        }
                    }
                    if (showSum) Box(Modifier.size(minOf(room * 0.24f, if (big) 150.dp else 96.dp), if (big) 92.dp else 58.dp)) { NumberView("$sum", Modifier.fillMaxSize()) }
                }
            }
            // le porte-monnaie : on y prend autant de pièces qu'on veut
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                for (v in coins) CoinView(v, Modifier.weight(1f, fill = false).widthIn(max = coin).size(coin).clickable(remember { MutableInteractionSource() }, null, role = Role.Button) {
                    if (s.open && tray.size < MathRules.MAX_COINS) { tray.add(v); note = 0; Haptics.tap(context); SoundEngine.playXylo(784.0 + v * 40.0, 200, 0.35f) }
                })
            }
            val pay = stringResource(R.string.maths_pay_button)
            PaperButton(pay, pay, true, Modifier.widthIn(max = if (big) 420.dp else 320.dp).fillMaxWidth().height(if (big) 76.dp else 58.dp).onGloballyPositioned { s.target = it.boundsInRoot() }, { checkMark(it) }) {
                if (s.open && tray.isNotEmpty()) {
                    if (sum == basket.total) s.right(id, textItem(id, "${basket.total}", "${basket.total}")) { Tts.speak("${basket.total}"); awaitVoice(700, 2000) }
                    else { note = if (sum > basket.total) 1 else -1; s.wrong(id, "$sum/${s.tried.size}", null) }
                }
            }
        } }
    }
}

/** Un jouet et son étiquette de prix. */
@Composable
private fun Toy(toy: Trimmed, price: Int, sold: Boolean, key: Int, modifier: Modifier) {
    val hop = remember(key) { Animatable(0f) }
    LaunchedEffect(sold) { if (sold) repeat(2) { hop.animateTo(1f, tween(150)); hop.animateTo(0f, spring(dampingRatio = 0.4f, stiffness = 420f)) } }
    Canvas(modifier.fillMaxWidth().popIn(key).semantics { contentDescription = "$price" }) {
        val side = min(size.width * 0.92f, size.height * 0.80f)
        // le jouet et son étiquette restent ensemble, au milieu de la place
        val high = min(size.height, side * 1.22f); val top = (size.height - high) / 2f; val mid = top + high * 0.42f
        val c = Offset(center.x, mid - hop.value * high * 0.07f)
        drawOval(Color(0x33281850), Offset(center.x - side * 0.34f, mid + side * 0.42f), Size(side * 0.68f, side * 0.10f))
        picture(toy, c, side)
        // l'étiquette, attachée en bas à droite
        val w = side * 0.62f; val h = side * 0.36f
        val l = (center.x + side * 0.12f).coerceAtMost(size.width - w); val t = top + high - h * 1.2f
        val tag = Path().apply { moveTo(l, t + h / 2f); lineTo(l + h * 0.42f, t); lineTo(l + w, t); lineTo(l + w, t + h); lineTo(l + h * 0.42f, t + h); close() }
        drawPath(tag, Color(0xFF3A1D5C), style = Stroke(h * 0.16f, join = StrokeJoin.Round)); drawPath(tag, Color(0xFFFFE27A)); drawCircle(Color(0xFF3A1D5C), h * 0.07f, Offset(l + h * 0.34f, t + h / 2f))
        thinNumbers("$price", Rect(l + h * 0.55f, t + h * 0.16f, l + w - h * 0.12f, t + h * 0.84f), Color(0xFF3A1D5C), 17f)
    }
}
