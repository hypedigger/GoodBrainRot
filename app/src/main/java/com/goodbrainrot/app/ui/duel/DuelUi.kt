package com.goodbrainrot.app.ui.duel

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.ui.EndButton
import com.goodbrainrot.app.ui.EndIcon
import com.goodbrainrot.app.ui.PaperTitle
import com.goodbrainrot.app.ui.QuizInk
import com.goodbrainrot.app.ui.QuizPaper
import com.goodbrainrot.app.ui.QuizSpeaker
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.QuizTileContent
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.quizStar
import com.goodbrainrot.app.ui.tileTint
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// ===========================================================================
// Ce que chaque joueur a devant lui : la demande (à côté de son champion), ses réponses, son âge, sa fête. Une moitié
// d'écran, toujours dessinée dans SON sens ; les deux moitiés sont exactement les mêmes.
// ===========================================================================

private val Ink = QuizInk
private val SunTint = Color(0xFFE8842A); private val MoonTint = Color(0xFF4A6FD0)
internal fun duelTint(side: Int) = if (side == SUN) SunTint else MoonTint

/** Places d'une moitié : [w] × [h] pixels, y vers le joueur depuis la ligne du milieu ; [edge] : marge du bord du téléphone. */
internal class DuelPlan(val w: Float, val h: Float, val edge: Float, val dp: Float) {
    /** Échelle : 1 pour un téléphone courant, moins pour un petit, plus pour une tablette. */
    val u = (h / dp / 457f).coerceIn(0.66f, 1.55f)
    val px = u * dp; private val side = max(12f * dp, (w - 620f * px) / 2f)
    /** Sur une tablette, la demande, les étoiles et les objets à compter remplissent mieux leur papier : 0 au téléphone, 1 sur grand écran. */
    val big = ((u - 1.1f) / 0.35f).coerceIn(0f, 1f)
    /** Étoile et bouton pour réécouter (unités de [px]). */
    val star = 21f + 10f * big; val ear = 58f + 14f * big
    private val top = 30f * dp + 2f * px; private val rowH = (90f + 14f * big) * px
    val paper = Rect(side, top, w - side - 112f * px, top + rowH)
    val zone = Rect(side, top + rowH + 14f * px, w - side, h - edge - 8f * dp)

    fun actor(end: Boolean) = if (end) Offset(w / 2f, 24f * dp + actorR(true) * 2.72f) else Offset(w - side - 52f * px, top + rowH * 0.50f)
    fun actorR(end: Boolean) = (if (end) 47f else 35f) * px
    val endTop: Float get() = actor(true).y + actorR(true) * 1.62f

    private val cache = HashMap<Int, List<Rect>>()
    private fun lay(n: Int, r: Rect, gap: Float, most: Float): List<Rect> {
        val (rows, cols, s0) = DuelTable.grid(n, r.width, r.height, gap); val s = min(s0, most); val out = ArrayList<Rect>()
        val y0 = r.center.y - (rows * s + (rows - 1) * gap) / 2f
        for (i in 0 until n) { val row = i / cols; val inRow = if (row == rows - 1) n - cols * (rows - 1) else cols; val x0 = r.center.x - (inRow * s + (inRow - 1) * gap) / 2f; out.add(Rect(Offset(x0 + (i % cols) * (s + gap), y0 + row * (s + gap)), Size(s, s))) }
        return out
    }
    /** Le plateau d'objets à compter prend le haut ; les nombres restent sous les doigts. */
    val tray = Rect(zone.left, zone.top, zone.right, zone.top + zone.height * 0.60f)
    fun cells(n: Int, counting: Boolean): List<Rect> = cache.getOrPut(n * 2 + if (counting) 1 else 0) { lay(n, if (counting) Rect(zone.left, tray.bottom + 10f * px, zone.right, zone.bottom) else zone, 12f * px, 176f * px) }
    fun pieces(n: Int): List<Rect> { val m = 12f * px; return lay(n, Rect(0f, 0f, tray.width - 2 * m, tray.height - 2 * m), (5f + 5f * big) * px, (78f + 62f * big) * px).map { it.translate(m, m) } }
    /** Les bulles : un peu en désordre, plus petites que leur case pour pouvoir flotter. */
    fun bubbles(n: Int): List<Rect> = lay(n, zone, 6f * px, 178f * px).mapIndexed { i, r -> val s = r.width * 0.86f; val o = Offset(sin(i * 2.7f + n) * r.width * 0.05f, sin(i * 4.1f + n * 2f) * r.height * 0.05f); Rect(r.center + o - Offset(s / 2f, s / 2f), Size(s, s)) }
    fun pip(i: Int) = Offset(paper.left + (ear + 26f + i * star) * px, paper.bottom - (6.5f + star / 2f) * px)
}

private fun Modifier.at(r: Rect, d: androidx.compose.ui.unit.Density): Modifier = with(d) { offset { IntOffset(r.left.roundToInt(), r.top.roundToInt()) }.size(r.width.toDp(), r.height.toDp()) }
private fun backOut(x: Float): Float { val k = x.coerceIn(0f, 1f) - 1f; return 1f + 2.70158f * k * k * k + 1.70158f * k * k }

@Composable
internal fun DuelHalfView(
    p: DuelPlan, s: DuelSide, page: DuelPage, ask: DuelAsk?, pulse: Int, counter: Int, stage: DuelStage, tick: FloatState, game: DuelGame?,
    onSay: () -> Unit, onLevel: (DuelLevel) -> Unit, onReady: () -> Unit, onTouch: (Int, Long) -> Unit, onAgain: () -> Unit, onAges: () -> Unit
) {
    val d = LocalDensity.current
    Box(Modifier.fillMaxSize()) {
        when (page) {
            DuelPage.LOBBY -> Lobby(p, s, pulse, onSay, onLevel, onReady)
            DuelPage.COUNT, DuelPage.PLAY -> {
                if (counter > 0) Countdown(p, counter)
                if (page == DuelPage.PLAY && ask != null) {
                    Answers(p, s, ask, stage, tick, onTouch)
                    AskPaper(p, s, Modifier.at(p.paper, d), pulse, onSay) { AskText(p, s, ask) }
                }
            }
            DuelPage.END -> End(p, s, game, onAgain, onAges)
        }
    }
}

// ---------------------------------------------------------------------------
// La demande
// ---------------------------------------------------------------------------

/** La feuille de la demande, dite par le champion : une petite pointe vers lui, le bouton pour réécouter. */
@Composable
private fun AskPaper(p: DuelPlan, s: DuelSide, modifier: Modifier, pulse: Int, onSay: () -> Unit, content: @Composable () -> Unit) {
    val d = LocalDensity.current
    with(d) {
        Box(modifier) {
            Canvas(Modifier.fillMaxSize()) { val y = size.height * 0.46f; drawPath(Path().apply { moveTo(size.width - 6f * p.px, y - 11f * p.px); quadraticTo(size.width + 6f * p.px, y - 3f * p.px, size.width + 13f * p.px, y + 3f * p.px); quadraticTo(size.width + 4f * p.px, y + 8f * p.px, size.width - 6f * p.px, y + 12f * p.px); close() }, QuizPaper) }
            Row(Modifier.fillMaxSize().quizPaper(20 + s.index, (24f * p.px).toDp(), lift = 6.dp).padding(horizontal = (12f * p.px).toDp()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((12f * p.px).toDp())) {
                QuizSpeaker(max(48f, p.ear * p.u).dp, pulse, onClick = onSay)
                Box(Modifier.weight(1f).fillMaxHeight()) { content() }
            }
        }
    }
}

@Composable
private fun AskText(p: DuelPlan, s: DuelSide, ask: DuelAsk) {
    val d = LocalDensity.current
    Column(Modifier.fillMaxSize().padding(vertical = with(d) { (7f * p.px).toDp() }), horizontalAlignment = Alignment.Start) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
            val q = s.sum
            when {
                q != null -> SumView(q, 1f + 0.8f * p.big, dots = s.level == DuelLevel.TINY || s.level == DuelLevel.SMALL)
                // sans son, la demande se voit
                ask.task.heard && !ask.audible && ask.item != null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuizTileContent(ask.item, Modifier.fillMaxHeight().width(with(d) { ((54f + 8f * p.big) * p.px).toDp() }).clip(RoundedCornerShape(12.dp))); QuizText(ask.item.spoken, maxSp = (22f + 10f * p.big) * p.u, color = Ink, modifier = Modifier.weight(1f, fill = false))
                }
                else -> QuizText(ask.text, maxSp = (if (ask.task == DuelTask.COLOUR) 27f + 20f * p.big else 21f + 17f * p.big) * p.u, maxLines = 2, color = Ink, align = androidx.compose.ui.text.style.TextAlign.Start)
            }
        }
        Pips(p, s)
    }
}

/** Le terrain gagné : cinq étoiles à remplir. */
@Composable
private fun Pips(p: DuelPlan, s: DuelSide) {
    val d = LocalDensity.current; val label = "${s.pips} / ${DuelGame.GOAL}"
    val pop = remember { Animatable(1f) }; LaunchedEffect(s.pips) { if (s.pips > 0) { pop.snapTo(1.7f); pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 260f)) } }
    Canvas(Modifier.size(with(d) { (p.star * p.px * DuelGame.GOAL).toDp() }, with(d) { ((p.star + 1f) * p.px).toDp() }).semantics { contentDescription = label }) {
        for (i in 0 until DuelGame.GOAL) { val on = i < s.pips; quizStar(Offset((0.5f + i) * p.star * p.px, size.height / 2f), 0.4f * p.star * p.px * (if (on && i == s.pips - 1) pop.value else 1f), on) }
    }
}

/** Un calcul en grand ; pour les plus jeunes, les points à compter sous chaque nombre. */
@Composable
private fun SumView(q: DuelSum, k0: Float, dots: Boolean) {
    val label = "${q.a} ${q.op} ${q.b}"
    Row(Modifier.fillMaxSize().clearAndSetSemantics { contentDescription = label }, verticalAlignment = Alignment.CenterVertically) {
        for ((k, t) in listOf("${q.a}", "${q.op}", "${q.b}", "=", "?").withIndex()) Column(Modifier.weight(if (k % 2 == 0) 1.15f else 0.75f), horizontalAlignment = Alignment.CenterHorizontally) {
            val ink = when (k) { 0 -> SunTint; 2 -> MoonTint; else -> Ink }
            QuizText(t, maxSp = (if (dots) 27f else 32f) * k0, color = ink)
            if (dots) Canvas(Modifier.fillMaxWidth().height((13f * k0).dp)) { if (k == 0 || k == 2) { val n = if (k == 0) q.a else q.b; val cols = min(n, 5); val g = min(size.width / 5.2f, size.height * 0.52f); for (i in 0 until n) { val row = i / 5; val inRow = if (row == 0) cols else n - 5; drawCircle(ink, g * 0.38f, Offset(size.width / 2f + ((i % 5) - (inRow - 1) / 2f) * g, g * (0.5f + row))) } } }
        }
    }
}

// ---------------------------------------------------------------------------
// Les réponses
// ---------------------------------------------------------------------------

@Composable
private fun Answers(p: DuelPlan, s: DuelSide, ask: DuelAsk, stage: DuelStage, tick: FloatState, onTouch: (Int, Long) -> Unit) {
    val d = LocalDensity.current; val bubbles = ask.task == DuelTask.COLOUR || ask.task == DuelTask.NUMBER; val n = s.items.size; if (n == 0) return
    val cells = remember(p, n, s.count > 0, bubbles) { if (bubbles) p.bubbles(n) else p.cells(n, s.count > 0) }
    val touch by rememberUpdatedState(onTouch)
    // le doigt compte dès qu'il se pose ; plusieurs doigts, des deux côtés, en même temps
    Box(Modifier.fillMaxSize().pointerInput(cells, bubbles) {
        awaitPointerEventScope { while (true) for (c in awaitPointerEvent().changes) if (c.changedToDown()) {
            val q = c.position; val t = stage.now()
            val hit = if (bubbles) stage.bubbles[s.index].withIndex().filter { (i, b) -> i < n && b.on && b.burst == DuelBubble.NONE && (Offset(b.x + b.dx(t), b.y + b.dy(t)) - q).getDistance() < b.r * 1.16f }.minByOrNull { (_, b) -> (Offset(b.x, b.y) - q).getDistance() }?.index ?: -1
                else cells.indexOfFirst { it.inflate(6f * p.px).contains(q) }
            if (hit >= 0) { c.consume(); touch(hit, c.uptimeMillis) }
        } }
    }) {
        if (s.count > 0 && ask.subject != null) Tray(p, s, ask, tick)
        for (i in 0 until n) key(ask, i) { if (bubbles) BubbleFace(cells[i], s, i, ask, stage, tick, onTouch) else Card(cells[i], s, i, tick, onTouch) }
    }
}

/** L'arrivée d'une réponse, son départ : 0 absente, 1 en place. */
private fun arrive(s: DuelSide, i: Int, t: Float): Float { val a = backOut((t - s.openAt - 0.045f * i) / 0.34f); val l = (t - s.leaveAt) / 0.18f; return (if (t < s.openAt) 0f else a.coerceAtLeast(0f)) * (1f - l.coerceIn(0f, 1f)) }

@Composable
private fun Card(r: Rect, s: DuelSide, i: Int, tick: FloatState, onTouch: (Int, Long) -> Unit) {
    val item = s.items[i]; val d = LocalDensity.current; val off = i in s.wrong; val good = i == s.right && (s.found || s.reveal)
    val lift by animateFloatAsState(if (good) 1f else 0f, spring(dampingRatio = 0.40f, stiffness = 380f), label = "good"); val fade by animateFloatAsState(if (off || ((s.found || s.reveal) && !good)) 0.45f else 1f, label = "fade")
    val radius = with(d) { (r.width * 0.17f).toDp() }
    Box(Modifier.at(r, d).graphicsLayer {
        val t = tick.floatValue; val a = arrive(s, i, t); val k = t - s.nope[i]; val no = if (k in 0f..0.6f) sin(k * 36f) * exp(-k * 6f) else 0f; val rest = if (t < s.pausedTo) 0.93f else 1f
        val z = a * rest * (1f + 0.10f * lift + if (good && s.reveal && !s.found) 0.03f * sin(t * 6f) else 0f); scaleX = z; scaleY = z; alpha = if (a <= 0f) 0f else fade
        translationX = no * size.width * 0.07f; rotationZ = (if (i % 2 == 0) -1.3f else 1.5f) + no * 5f + (1f - a) * 14f * (if (i % 2 == 0) 1f else -1f)
    }.quizPaper(40 + i, radius, color = if (off) Color(0xFFE3DFE8) else tileTint(item, i + s.index * 3), lift = 6.dp)
        .then(if (good) Modifier.border(4.dp, Color(0xFFFFC23A), RoundedCornerShape(radius)) else Modifier)
        .semantics { role = Role.Button; contentDescription = item.spoken }, contentAlignment = Alignment.Center) {
        QuizTileContent(item, Modifier.fillMaxSize().padding(with(d) { (r.width * 0.055f).toDp() }).clip(RoundedCornerShape(radius * 0.8f)))
    }
}

/** Ce qui est écrit sur une bulle (la bulle elle-même est dessinée par la scène), collé à elle image par image. */
@Composable
private fun BubbleFace(r: Rect, s: DuelSide, i: Int, ask: DuelAsk, stage: DuelStage, tick: FloatState, onTouch: (Int, Long) -> Unit) {
    val item = s.items[i]; val d = LocalDensity.current; val good = i == s.right && s.reveal && !s.found
    Box(Modifier.at(r, d).graphicsLayer {
        val t = tick.floatValue; val b = stage.bubbles[s.index][i]; val z = b.size(t); val live = b.on && b.burst == DuelBubble.NONE
        translationX = b.dx(t); translationY = b.dy(t); scaleX = z; scaleY = z; alpha = if (!live || z <= 0f) 0f else 1f
    }.semantics { role = Role.Button; contentDescription = item.spoken }, contentAlignment = Alignment.Center) {
        if (ask.task == DuelTask.NUMBER) QuizTileContent(item, Modifier.fillMaxSize(0.62f))
        val off = i in s.wrong
        if (good || off) Canvas(Modifier.fillMaxSize()) { if (good) drawCircle(Color(0xFFFFD257), size.minDimension * 0.55f, style = Stroke(size.minDimension * 0.05f)) else drawCircle(Color(0x8A5B566E), size.minDimension * 0.5f) }
    }
}

/** Les objets à compter, posés sur leur plateau de papier. */
@Composable
private fun Tray(p: DuelPlan, s: DuelSide, ask: DuelAsk, tick: FloatState) {
    val d = LocalDensity.current; val spots = remember(p, s.count) { p.pieces(s.count) }; val art = painterResource(ask.subject!!.iconRes)
    Box(Modifier.at(p.tray, d).graphicsLayer { val a = arrive(s, 0, tick.floatValue).coerceIn(0f, 1.1f); scaleX = 0.7f + 0.3f * a; scaleY = 0.7f + 0.3f * a; alpha = a.coerceAtMost(1f) }.quizPaper(33 + s.index, with(d) { (24f * p.px).toDp() }, color = Color(0xFFFFF8E9), lift = 5.dp)) {
        for ((i, r) in spots.withIndex()) Image(art, null, Modifier.at(r, d).graphicsLayer { val a = arrive(s, i, tick.floatValue + 0.02f * i); scaleX = a * 0.94f; scaleY = a * 0.94f; rotationZ = sin(i * 2.3f) * 9f }, contentScale = ContentScale.Fit)
    }
}

// ---------------------------------------------------------------------------
// Avant et après
// ---------------------------------------------------------------------------

private val AGES = listOf("3-4", "5-6", "7-8", "9+")

@Composable
private fun Lobby(p: DuelPlan, s: DuelSide, pulse: Int, onSay: () -> Unit, onLevel: (DuelLevel) -> Unit, onReady: () -> Unit) {
    val d = LocalDensity.current; val tint = duelTint(s.index)
    AskPaper(p, s, Modifier.at(p.paper, d), pulse, onSay) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            QuizText(stringResource(if (s.index == SUN) R.string.duel_sun else R.string.duel_moon), maxSp = (14f + 7f * p.big) * p.u + 1f, color = tint)
            QuizText(stringResource(R.string.duel_age), maxSp = (21f + 14f * p.big) * p.u, maxLines = 2, color = Ink, align = androidx.compose.ui.text.style.TextAlign.Start)
        }
    }
    val z = p.zone; val gap = 10f * p.px; val bh = min(74f * p.px, z.height * 0.34f); val mid = z.height - bh - 14f * p.px; val cw = min((z.width - 3 * gap) / 4f, 150f * p.px); val ch = min(mid, cw * 1.18f); val total = ch + 16f * p.px + bh; val y0 = z.top + (z.height - total) / 2f
    val x0 = z.center.x - (cw * 4 + gap * 3) / 2f; val years = stringResource(R.string.duel_years)
    for ((i, l) in DuelLevel.entries.withIndex()) {
        val on = s.level == l; val grow by animateFloatAsState(if (on) 1.05f else 0.96f, spring(dampingRatio = 0.45f, stiffness = 500f), label = "age")
        Column(Modifier.at(Rect(Offset(x0 + i * (cw + gap), y0), Size(cw, ch)), d).graphicsLayer { scaleX = grow; scaleY = grow }.quizPaper(60 + i, with(d) { (20f * p.px).toDp() }, color = if (on) tint else QuizPaper, lift = if (on) 7.dp else 4.dp)
            .clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { onLevel(l) }.semantics(mergeDescendants = true) { selected = on }.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            QuizText(AGES[i], maxSp = (25f + 12f * p.big) * p.u, color = if (on) Color.White else Ink); QuizText(years, maxSp = (14f + 5f * p.big) * p.u + 1f, color = (if (on) Color.White else Ink).copy(alpha = 0.85f))
        }
    }
    val bw = min(z.width, 300f * p.px); val pill = RoundedCornerShape(50); val touch = remember { MutableInteractionSource() }
    val press by animateFloatAsState(if (s.ready) 0.97f else 1f, spring(dampingRatio = 0.4f), label = "ready")
    Row(Modifier.at(Rect(Offset(z.center.x - bw / 2f, y0 + ch + 16f * p.px), Size(bw, bh)), d).graphicsLayer { scaleX = press; scaleY = press }.shadow(if (s.ready) 2.dp else 7.dp, pill, clip = false, ambientColor = Color(0x553C2814), spotColor = Color(0x663C2814)).clip(pill)
        .background(if (s.ready) Brush.verticalGradient(listOf(Color.White, Color(0xFFF1EAF5))) else Brush.verticalGradient(listOf(Color(0xFF7BE3A0), Color(0xFF35B56A)))).border(3.dp, if (s.ready) Color(0xFF35B56A) else Color.White, pill)
        .clickable(touch, null, role = Role.Button, onClick = onReady).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
        val c = if (s.ready) Color(0xFF2E9E5B) else Color.White
        Canvas(Modifier.size((26f * p.u).dp)) { if (s.ready) tick(c) else hand(c) }
        QuizText(stringResource(R.string.duel_ready), maxSp = 26f * p.u, color = c, modifier = Modifier.weight(1f, fill = false))
    }
}

private fun DrawScope.tick(c: Color) = drawPath(Path().apply { moveTo(size.width * 0.12f, size.height * 0.54f); lineTo(size.width * 0.40f, size.height * 0.80f); lineTo(size.width * 0.90f, size.height * 0.22f) }, c, style = Stroke(size.width * 0.17f, cap = StrokeCap.Round, join = StrokeJoin.Round))
/** Une main levée. */
private fun DrawScope.hand(c: Color) { val s = size.width; val k = Stroke(s * 0.15f, cap = StrokeCap.Round); for ((x, y) in listOf(0.28f to 0.26f, 0.46f to 0.12f, 0.64f to 0.18f, 0.80f to 0.34f)) drawLine(c, Offset(s * x, s * y), Offset(s * (0.36f + x * 0.36f), s * 0.60f), k.width, StrokeCap.Round); drawLine(c, Offset(s * 0.12f, s * 0.54f), Offset(s * 0.36f, s * 0.74f), k.width, StrokeCap.Round); drawCircle(c, s * 0.23f, Offset(s * 0.56f, s * 0.72f)) }

@Composable
private fun Countdown(p: DuelPlan, n: Int) {
    val pop = remember { Animatable(0f) }; LaunchedEffect(n) { pop.snapTo(0.35f); pop.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 420f)) }
    val d = LocalDensity.current; val s = 150f * p.px
    Box(Modifier.at(Rect(p.zone.center - Offset(s / 2f, s / 2f), Size(s, s)), d).graphicsLayer { scaleX = pop.value; scaleY = pop.value; rotationZ = (1f - pop.value) * -24f }.quizPaper(70 + n, with(d) { (s * 0.34f).toDp() }, lift = 9.dp).semantics { contentDescription = "$n" }, contentAlignment = Alignment.Center) {
        Image(painterResource(when (n) { 3 -> R.drawable.num_3; 2 -> R.drawable.num_2; else -> R.drawable.num_1 }), null, Modifier.fillMaxSize(0.74f), contentScale = ContentScale.Fit)
    }
}

/** La fin d'un côté : le même bravo pour les deux, la coupe ou la médaille (dessinées par la scène), et rejouer tout de suite. */
@Composable
private fun End(p: DuelPlan, s: DuelSide, game: DuelGame?, onAgain: () -> Unit, onAges: () -> Unit) {
    val d = LocalDensity.current; val won = game?.winner == s.index; val waves = game?.waves?.get(s.index) ?: 0
    val top = p.endTop; val bottom = p.zone.bottom; val hgt = bottom - top; val dpOf = { x: Float -> with(d) { x.toDp() } }
    val bh = min(68f * p.px, hgt * 0.34f); val th = min(76f * p.px, hgt * 0.36f); val ch = min(42f * p.px, hgt * 0.21f); val cx = p.w / 2f; val gap = (hgt - bh - th - ch) / 3f
    PaperTitle(stringResource(if (won) R.string.arena_won else R.string.end_well_done), Modifier.at(Rect(p.zone.left, top, p.zone.right, top + th), d))
    val cw = min(p.zone.width, 260f * p.px); val cy = top + th + gap
    Row(Modifier.at(Rect(Offset(cx - cw / 2f, cy), Size(cw, ch)), d), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
        Chip(dpOf(ch), stringResource(R.string.duel_waves), "$waves") { wave(duelTint(s.index)) }
        Chip(dpOf(ch), "+", "+${Rewards.DUEL}") { coin() }
    }
    val bw = min(p.zone.width, 420f * p.px); val y = bottom - bh
    Row(Modifier.at(Rect(Offset(cx - bw / 2f, y), Size(bw, bh)), d), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        EndButton(stringResource(R.string.duel_ages), primary = false, appearAt = 1500, Modifier.weight(0.80f).fillMaxHeight(), sign = EndIcon.BACK, onClick = onAges)
        EndButton(stringResource(R.string.replay), primary = true, appearAt = 1300, Modifier.weight(1.2f).fillMaxHeight(), onClick = onAgain)
    }
}

@Composable
private fun Chip(h: Dp, label: String, value: String, art: DrawScope.() -> Unit) {
    Row(Modifier.height(h).quizPaper(77, h * 0.45f, lift = 4.dp).padding(horizontal = h * 0.34f).semantics(mergeDescendants = true) { contentDescription = label }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(h * 0.18f)) {
        Canvas(Modifier.size(h * 0.62f)) { art() }; QuizText(value, maxSp = h.value * 0.52f, color = Ink)
    }
}
private fun DrawScope.coin() { val r = size.minDimension * 0.48f; drawCircle(Color(0xFFD98A12), r); drawCircle(Color(0xFFFFC93C), r * 0.84f); drawCircle(Color(0xFFF2AE27), r * 0.56f, style = Stroke(r * 0.12f)); drawCircle(Color(0x8CFFFFFF), r * 0.15f, center + Offset(-r * 0.34f, -r * 0.36f)) }
/** Une vraie vague : la crête qui s'enroule, et deux rides dessous. */
private fun DrawScope.wave(c: Color) {
    val s = size.minDimension; val k = Stroke(s * 0.13f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    drawPath(Path().apply { moveTo(s * 0.02f, s * 0.62f); cubicTo(s * 0.22f, s * 0.60f, s * 0.24f, s * 0.10f, s * 0.60f, s * 0.10f); cubicTo(s * 0.86f, s * 0.10f, s * 0.90f, s * 0.42f, s * 0.68f, s * 0.44f); cubicTo(s * 0.56f, s * 0.45f, s * 0.52f, s * 0.34f, s * 0.60f, s * 0.29f) }, c, style = k)
    drawPath(Path().apply { moveTo(s * 0.44f, s * 0.62f); quadraticTo(s * 0.70f, s * 0.78f, s * 0.98f, s * 0.60f); moveTo(s * 0.04f, s * 0.86f); quadraticTo(s * 0.26f, s * 0.74f, s * 0.48f, s * 0.86f); quadraticTo(s * 0.72f, s * 0.98f, s * 0.96f, s * 0.84f) }, c.copy(alpha = 0.6f), style = k)
}

/** Sans 3D : deux aplats, la ligne et des bulles simples ; le jeu reste entier. */
@Composable
internal fun DuelPlainScene(stage: DuelStage, tick: FloatState) = Canvas(Modifier.fillMaxSize()) {
    val t = tick.floatValue; val y = size.height * (0.5f - stage.lead * DuelStage.REACH)
    drawRect(Brush.verticalGradient(listOf(Color(0xFF2F5A72), Color(0xFF28306A)), 0f, y), size = Size(size.width, y)); drawRect(Brush.verticalGradient(listOf(Color(0xFFFFD9A8), Color(0xFF9CCB66)), y, size.height), Offset(0f, y), Size(size.width, size.height - y))
    drawLine(Color.White, Offset(0f, y), Offset(size.width, y), 5.dp.toPx())
    val o = FloatArray(2)
    for (k in 0..1) {
        stage.toTable(k, 0f, 0f, o)
        val c = Offset(stage.ax[k], stage.ay[k]); drawCircle(if (k == SUN) Color(0xFFFFC23A) else Color(0xFFE3E2FA), stage.ar[k], c)
        for (b in stage.bubbles[k]) { val z = b.size(t); if (z > 0f) { stage.toTable(k, b.x + b.dx(t), b.y + b.dy(t), o); drawCircle(Color(b.red, b.green, b.blue), b.r * z, Offset(o[0], o[1])); drawCircle(Color.White, b.r * z, Offset(o[0], o[1]), style = Stroke(3.dp.toPx())) } }
    }
}
