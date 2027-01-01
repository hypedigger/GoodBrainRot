package com.goodbrainrot.app.ui.marble

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.ui.EndButton
import com.goodbrainrot.app.ui.EndIcon
import com.goodbrainrot.app.ui.PaperTitle
import com.goodbrainrot.app.ui.QuizInk
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.RewardParty
import com.goodbrainrot.app.ui.RewardStrip
import com.goodbrainrot.app.ui.Routes
import com.goodbrainrot.app.ui.RunRewardParty
import com.goodbrainrot.app.ui.binIcon
import com.goodbrainrot.app.ui.ball.finger
import com.goodbrainrot.app.ui.fx.Party
import com.goodbrainrot.app.ui.fx.partyStage
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.quizStar
import com.goodbrainrot.app.ui.shopGoals
import com.goodbrainrot.app.ui.turnIcon
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// ===========================================================================
// « La machine à billes » — ce qui se pose sur l'image. Les pièces de la boîte et les machines des cartes sont les vraies
// pièces du jeu, photographiées par le moteur 3D.
// ===========================================================================
private val CREAM = Color(0xFFFFF7E6); private val WOOD = Color(0xFFF3E1C2); private val BRASS = Color(0xFFD9A441); private val CORAL = Color(0xFFD8573B); private val TEAL = Color(0xFF23858A)

/** Voile sur tout l'écran, même derrière les barres du système. */
private fun Modifier.veil(c: Color) = drawBehind { drawRect(c, Offset(-size.width, -size.height), size * 3f) }

@Composable
private fun Press(label: String, onClick: () -> Unit, modifier: Modifier, enabled: Boolean = true, content: @Composable () -> Unit) {
    val context = LocalContext.current; val touch = remember { MutableInteractionSource() }; val pressed by touch.collectIsPressedAsState(); val s by animateFloatAsState(if (pressed) 0.90f else 1f, spring(dampingRatio = 0.42f, stiffness = 520f), label = "press")
    Box(modifier.graphicsLayer { scaleX = s; scaleY = s }.semantics { contentDescription = label }.clickable(touch, null, enabled = enabled, role = Role.Button) { Haptics.tap(context); onClick() }, contentAlignment = Alignment.Center) { content() }
}
@Composable
private fun popIn(i: Int): Float { val pop = remember { Animatable(0f) }; LaunchedEffect(Unit) { delay(80L + 60L * min(i, 9)); pop.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 260f)) }; return pop.value }

/** Une carte : une photo, un nom. */
@Composable
private fun PhotoCard(i: Int, name: String, photo: ImageBitmap?, big: Boolean, modifier: Modifier, onClick: () -> Unit, badge: @Composable () -> Unit = {}) {
    val pop = popIn(i)
    Press(name, onClick, modifier.graphicsLayer { scaleX = 0.7f + 0.3f * pop; scaleY = scaleX; alpha = pop.coerceIn(0f, 1f) }) {
        Column(Modifier.fillMaxSize().quizPaper(31 + i * 5, 22.dp, color = CREAM, lift = 6.dp).padding(7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Brush.verticalGradient(listOf(WOOD, Color(0xFFDDBB8C)))), contentAlignment = Alignment.Center) { if (photo != null) Image(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop); Box(Modifier.fillMaxSize().padding(5.dp)) { badge() } }
            QuizText(name, maxSp = if (big) 25f else 16f, minSp = 8f, maxLines = 1, modifier = Modifier.fillMaxWidth().padding(top = 3.dp))
        }
    }
}

// ------------------------------------------------------------------ les trois façons de jouer
@Composable
internal fun MarbleMenu(stage: MarbleStage, pics: Map<String, ImageBitmap>, onPick: (Int) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight; val big = minOf(maxWidth, maxHeight) >= 560.dp; val title = stringResource(R.string.activity_marble); val names = listOf(R.string.marble_build, R.string.marble_puzzles, R.string.marble_machines); val row = if (land) (maxHeight * 0.48f).coerceIn(130.dp, 290.dp) else (maxWidth * 0.42f).coerceIn(130.dp, 300.dp)
        // debout, la machine tient entre le titre et les cartes
        LaunchedEffect(land, row) { val t = if (land) 0f else 84.dp / maxHeight; val b = if (land) 0f else (row + 18.dp) / maxHeight; stage.post { stage.padT = t; stage.padB = b; stage.refit() } }
        PaperTitle(title, Modifier.align(Alignment.TopCenter).padding(start = 62.dp, end = if (land || big) 62.dp else 12.dp, top = 5.dp).widthIn(max = 760.dp).fillMaxWidth().height(if (big) 112.dp else if (land) 56.dp else 74.dp))
        Row(Modifier.align(Alignment.BottomCenter).padding(horizontal = 12.dp, vertical = 14.dp).widthIn(max = 860.dp).fillMaxWidth().height(row), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (i in 0..2) PhotoCard(i, stringResource(names[i]), pics["menu$i"], big, Modifier.weight(1f).fillMaxHeight(), { onPick(i) })
        }
    }
}

@Composable
private fun Shelf(title: String, side: (Boolean) -> Dp, start: Int = 0, fill: LazyGridScope.(Dp, Boolean) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().veil(Color(0x4D3A2A1C))) {
        val land = maxWidth > maxHeight; val big = minOf(maxWidth, maxHeight) >= 560.dp; val s = side(big); val state = rememberLazyGridState(start)
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            PaperTitle(title, Modifier.padding(start = 62.dp, end = 62.dp, top = 4.dp).fillMaxWidth().height(if (big) 100.dp else if (land) 54.dp else 72.dp))
            LazyVerticalGrid(GridCells.Adaptive(s), Modifier.widthIn(max = 1000.dp).fillMaxWidth().weight(1f), state, contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { fill(s, big) }
        }
    }
}

/** Une carte à remplir : un grand plus. */
@Composable
private fun NewCard(big: Boolean, modifier: Modifier, onClick: () -> Unit) = PhotoCard(0, stringResource(R.string.marble_new), null, big, modifier, onClick) {
    Canvas(Modifier.fillMaxSize()) { val r = size.minDimension * 0.20f; drawCircle(Color.White.copy(alpha = 0.75f), r * 1.55f); drawLine(TEAL, center - Offset(r * 0.8f, 0f), center + Offset(r * 0.8f, 0f), r * 0.36f, StrokeCap.Round); drawLine(TEAL, center - Offset(0f, r * 0.8f), center + Offset(0f, r * 0.8f), r * 0.36f, StrokeCap.Round) }
}

/** Les machines de l'enfant : d'abord une nouvelle, puis les siennes, la dernière touchée en tête. La première fois, une seule grande carte. */
@Composable
internal fun MarbleMine(pics: Map<String, ImageBitmap>, onOpen: (Int) -> Unit, onForget: (Int) -> Unit) {
    var ask by remember { mutableIntStateOf(-1) }; var tick by remember { mutableIntStateOf(0) }; val mine = remember(tick) { MarbleStore.mine }; val free = remember(tick) { (0 until MarbleStore.SLOTS).firstOrNull { it !in mine } }
    if (mine.isEmpty()) BoxWithConstraints(Modifier.fillMaxSize().veil(Color(0x4D3A2A1C))) {
        val big = minOf(maxWidth, maxHeight) >= 560.dp; val head = if (big) 100.dp else if (maxWidth > maxHeight) 54.dp else 72.dp; val s = minOf(maxWidth * 0.72f, (maxHeight - head) * 0.80f, 400.dp)
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            PaperTitle(stringResource(R.string.marble_mine), Modifier.padding(start = 62.dp, end = 62.dp, top = 4.dp).fillMaxWidth().height(head))
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { NewCard(true, Modifier.size(s * 1.08f, s)) { onOpen(free ?: 0) } }
        }
    } else Shelf(stringResource(R.string.marble_mine), { if (it) 230.dp else 140.dp }) { s, big ->
        if (free != null) item(key = "new") { NewCard(big, Modifier.fillMaxWidth().height(s * 1.12f)) { onOpen(free) } }
        items(mine, key = { it }) { i ->
            Box(Modifier.fillMaxWidth().height(s * 1.12f)) {
                PhotoCard(1 + mine.indexOf(i), stringResource(R.string.marble_mine_n, i + 1), pics["m$i"], big, Modifier.fillMaxSize(), { onOpen(i) })
                Press(stringResource(R.string.marble_throw), { MarbleSound.ui(); ask = i }, Modifier.align(Alignment.TopEnd).padding(3.dp).size(if (big) 56.dp else 48.dp)) { Canvas(Modifier.size(if (big) 42.dp else 34.dp).menuGlass(20.dp).padding(7.dp)) { binIcon(QuizInk) } }
            }
        }
    }
    if (ask >= 0) Box(Modifier.fillMaxSize().veil(Color(0x80302418)).clickable(remember { MutableInteractionSource() }, null) { ask = -1 }, contentAlignment = Alignment.Center) {
        Column(Modifier.padding(20.dp).widthIn(max = 400.dp).quizPaper(83, 26.dp, lift = 9.dp).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            pics["m$ask"]?.let { Image(it, null, Modifier.size(104.dp).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop) }; QuizText(stringResource(R.string.marble_throw_ask), maxSp = 20f, maxLines = 3)
            Row(Modifier.fillMaxWidth().height(56.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { EndButton(stringResource(R.string.marble_keep), true, 0L, Modifier.weight(0.5f).fillMaxHeight(), EndIcon.BACK) { ask = -1 }; EndButton(stringResource(R.string.marble_throw), false, 60L, Modifier.weight(0.5f).fillMaxHeight(), EndIcon.BIN) { val i = ask; ask = -1; onForget(i); tick++ } }
        }
    }
}

/** Les défis : leur numéro, leur panneau, une étoile sur ceux qu'on a réussis. */
@Composable
internal fun MarblePuzzles(pics: Map<String, ImageBitmap>, list: List<Puzzle>, onPick: (Puzzle) -> Unit) {
    val done = remember { MarbleStore.done }; val next = remember { list.firstOrNull { it.index !in done } }
    Shelf(stringResource(R.string.marble_puzzles), { if (it) 180.dp else 104.dp }, max(0, (next?.let { list.indexOf(it) } ?: 0) - 3)) { s, big ->
        items(list, key = { it.index }) { z ->
            PhotoCard(list.indexOf(z) % 12, "${z.index + 1}", pics["z${z.index}"], big, Modifier.fillMaxWidth().height(s * 1.16f), { onPick(z) }) {
                Box(Modifier.fillMaxSize()) {
                    if (z.index in done) Canvas(Modifier.align(Alignment.TopEnd).size(if (big) 44.dp else 30.dp)) { quizStar(center, size.minDimension * 0.46f, true) }
                    if (z === next) Canvas(Modifier.align(Alignment.Center).size(if (big) 66.dp else 42.dp)) { drawCircle(Color.White.copy(alpha = 0.92f)); playIcon(CORAL, 0.46f) }
                }
            }
        }
    }
}

@Composable
internal fun MarbleMachines(pics: Map<String, ImageBitmap>, onPick: (Machine) -> Unit) {
    Shelf(stringResource(R.string.marble_machines), { if (it) 240.dp else 144.dp }) { s, big -> items(Machines.ALL, key = { it.id }) { m -> PhotoCard(Machines.ALL.indexOf(m), stringResource(machineName(m)), pics["r_${m.id}"], big, Modifier.fillMaxWidth().height(s * 1.10f), { onPick(m) }) } }
}

// ------------------------------------------------------------------ dessins des boutons
private fun DrawScope.playIcon(c: Color, k: Float) { val r = size.minDimension * k * 0.5f; val o = center + Offset(r * 0.16f, 0f); drawPath(Path().apply { moveTo(o.x - r * 0.72f, o.y - r * 0.9f); lineTo(o.x + r * 0.9f, o.y); lineTo(o.x - r * 0.72f, o.y + r * 0.9f); close() }, c); drawPath(Path().apply { moveTo(o.x - r * 0.72f, o.y - r * 0.9f); lineTo(o.x + r * 0.9f, o.y); lineTo(o.x - r * 0.72f, o.y + r * 0.9f); close() }, c, style = Stroke(r * 0.36f, join = StrokeJoin.Round)) }
/** Deux flèches qui se croisent : la pièce se retourne. */
private fun DrawScope.flipIcon(c: Color) { val w = size.minDimension; val r = w * 0.30f; val s = Stroke(w * 0.10f, cap = StrokeCap.Round); for (k in 0..1) { val a0 = 200f + 180f * k; drawArc(c, a0, 125f, false, Offset(center.x - r, center.y - r), Size(2 * r, 2 * r), style = s); val a = Math.toRadians((a0 + 125f).toDouble()); val q = Offset(center.x + r * cos(a).toFloat(), center.y + r * sin(a).toFloat()); val t = Offset(-sin(a).toFloat(), cos(a).toFloat()); val n = Offset(cos(a).toFloat(), sin(a).toFloat()); val h = w * 0.17f; drawPath(Path().apply { moveTo(q.x + t.x * h, q.y + t.y * h); lineTo(q.x + n.x * h, q.y + n.y * h); lineTo(q.x - n.x * h, q.y - n.y * h); close() }, c) } }
private fun DrawScope.eyeIcon(c: Color) { val w = size.minDimension; val a = w * 0.36f; drawPath(Path().apply { moveTo(center.x - a, center.y); quadraticTo(center.x, center.y - a * 1.15f, center.x + a, center.y); quadraticTo(center.x, center.y + a * 1.15f, center.x - a, center.y); close() }, c, style = Stroke(w * 0.075f, join = StrokeJoin.Round)); drawCircle(c, w * 0.115f) }
/** Tout le panneau : quatre coins. */
private fun DrawScope.wideIcon(c: Color) { val a = size.minDimension * 0.25f; val l = a * 0.62f; val s = size.minDimension * 0.085f; for (x in intArrayOf(-1, 1)) for (y in intArrayOf(-1, 1)) { val p = center + Offset(x * a, y * a); drawLine(c, p, p - Offset(x * l, 0f), s, StrokeCap.Round); drawLine(c, p, p - Offset(0f, y * l), s, StrokeCap.Round) }; drawCircle(c, s * 0.8f) }
/** Une bille, et une flèche vers la suivante. */
private fun DrawScope.nextBall() { val w = size.minDimension; val r = w * 0.19f; glassBall(center - Offset(w * 0.12f, 0f), r, 0xFFE2402E, 0xFFF6B52C); val o = center + Offset(w * 0.21f, 0f); val h = w * 0.13f; drawPath(Path().apply { moveTo(o.x - h * 0.5f, o.y - h); lineTo(o.x + h * 0.6f, o.y); lineTo(o.x - h * 0.5f, o.y + h) }, QuizInk, style = Stroke(w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
private fun DrawScope.glassBall(c: Offset, r: Float, a: Long, b: Long) { drawCircle(Brush.radialGradient(listOf(Color.White, Color(b), Color(a)), c - Offset(r * 0.35f, r * 0.45f), r * 1.7f), r, c); drawArc(Color(a), 20f, 150f, false, c - Offset(r * 0.5f, r * 0.62f), Size(r, r * 1.2f), style = Stroke(r * 0.26f, cap = StrokeCap.Round)); drawCircle(Color.White.copy(alpha = 0.9f), r * 0.16f, c - Offset(r * 0.36f, r * 0.42f)); drawCircle(Color(0x33402A18), r, c, style = Stroke(r * 0.08f)) }

@Composable
private fun RoundKey(label: String, side: Dp, onClick: () -> Unit, enabled: Boolean = true, top: Color = Color.White, low: Color = Color(0xFFF0E4CF), draw: DrawScope.() -> Unit) {
    Press(label, onClick, Modifier.size(side), enabled) { Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = if (enabled) 1f else 0.42f }.shadow(if (enabled) 5.dp else 0.dp, CircleShape, clip = false).background(Brush.verticalGradient(listOf(top, low)), CircleShape)) { drawCircle(Color.White.copy(alpha = 0.85f), size.minDimension / 2f - 1.2.dp.toPx(), style = Stroke(2.4.dp.toPx())); draw() } }
}
/** Une petite touche de verre, comme celle du retour. Éteinte, elle n'est plus qu'une trace : on voit qu'elle ne sert à rien. */
@Composable
private fun GlassKey(label: String, onClick: () -> Unit, enabled: Boolean, draw: DrawScope.() -> Unit) {
    val a by animateFloatAsState(if (enabled) 1f else 0f, label = "on")
    Press(label, onClick, Modifier.size(52.dp), enabled) { Box(Modifier.size(40.dp).graphicsLayer { alpha = 0.30f + 0.70f * a }.menuGlass(14.dp), contentAlignment = Alignment.Center) { Canvas(Modifier.size(23.dp).graphicsLayer { alpha = 0.45f + 0.55f * a }) { draw() } } }
}
private inline fun DrawScope.inside(k: Float, crossinline body: DrawScope.() -> Unit) { val p = size.minDimension * (1f - k) / 2f; drawContext.transform.inset(p, p, p, p); body(); drawContext.transform.inset(-p, -p, -p, -p) }

// ------------------------------------------------------------------ construire
@Composable
internal fun MarblePlayLayer(hud: MarbleHud, stage: MarbleStage, open: Opened, kit: List<Part>, pics: Map<String, ImageBitmap>, onTurn: () -> Unit) {
    val z = open.puzzle; val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight; val u = (minOf(maxWidth, maxHeight) / 384.dp).coerceIn(0.84f, 1.55f); val key = 54.dp * u; val goKey = 86.dp * u; val parts = z?.box?.map { it.first } ?: kit; val room = (if (land) maxHeight else maxWidth) - 26.dp; val cell = (72.dp * u).let { c -> if (c * parts.size <= room) c else room / ((room / c).toInt() + 0.5f) }  // une demi-pièce dépasse : la boîte défile
        val boxW = cell + 12.dp; val pads = if (hud.running) listOf(0f, 0f, 0f, 0f) else listOf(0f, (if (land && z == null) 12.dp else 66.dp) / maxHeight, if (land) (boxW + 16.dp) / maxWidth else 0f, if (land) 0.02f else (boxW + 20.dp) / maxHeight)
        LaunchedEffect(pads) { stage.post { stage.padL = pads[0]; stage.padT = pads[1]; stage.padR = pads[2]; stage.padB = pads[3]; stage.refit() } }
        if (!hud.running) {
            PieceBox(hud, stage, parts, pics, cell, land, z, Modifier.align(if (land) Alignment.CenterEnd else Alignment.BottomCenter).padding(8.dp))
            Row(Modifier.align(Alignment.TopEnd).padding(end = if (land) boxW + 10.dp else 4.dp, top = 4.dp)) {
                GlassKey(stringResource(R.string.draw_undo), { onTurn(); stage.post { stage.undo(true) } }, hud.canUndo) { turnIcon(true, QuizInk) }
                GlassKey(stringResource(R.string.draw_redo), { onTurn(); stage.post { stage.undo(false) } }, hud.canRedo) { turnIcon(false, QuizInk) }
            }
            // la consigne : on la lit une fois, son bandeau la redit
            if (z != null) { val say = stringResource(if (hud.retry) R.string.marble_retry else MODE_HELP[if (z.notes > 0) 2 else 1]); val w = maxWidth - 62.dp - 52.dp * 2 - 10.dp - (if (land) boxW + 10.dp else 0.dp)
                Press(say, { Tts.speak(say) }, Modifier.align(Alignment.TopStart).padding(start = 62.dp, top = 8.dp).widthIn(max = 430.dp).width(w).height(min(key.value, 60f).dp)) { Box(Modifier.fillMaxSize().quizPaper(37, 18.dp, color = CREAM, lift = 5.dp).padding(horizontal = 10.dp, vertical = 4.dp), contentAlignment = Alignment.Center) { QuizText(say, maxSp = 17f * u, minSp = 8f, maxLines = 2, modifier = Modifier.fillMaxWidth()) } } }
        }
        // le gros bouton : il lâche les billes, puis il arrête la course
        val go = stringResource(if (hud.running) R.string.marble_stop else R.string.marble_go); val beat = remember { mutableFloatStateOf(0f) }; LaunchedEffect(Unit) { val t0 = withFrameNanos { it }; while (true) withFrameNanos { beat.floatValue = (it - t0) / 1e9f } }
        if (!hud.holding) Box(Modifier.align(Alignment.BottomEnd).padding(end = if (land && !hud.running) boxW + 18.dp else 12.dp, bottom = if (!land && !hud.running) boxW + 20.dp else 14.dp)) {
            Press(go, { stage.post { if (stage.mode == MarbleStage.Mode.RUN) stage.stop() else stage.start() } }, Modifier.size(goKey)) {
                Canvas(Modifier.fillMaxSize().graphicsLayer { val k = if (hud.running) 1f else 1f + 0.025f * sin(beat.floatValue * 3f); scaleX = k; scaleY = k }.shadow(8.dp, CircleShape, clip = false).background(Brush.verticalGradient(if (hud.running) listOf(Color(0xFFFFF9EC), Color(0xFFEAD7B5)) else listOf(Color(0xFFEE7A55), Color(0xFFC9462D))), CircleShape)) {
                    drawCircle(BRASS, size.minDimension / 2f - 2.dp.toPx(), style = Stroke(4.dp.toPx())); if (hud.running) { val s = size.minDimension * 0.17f; drawRoundRect(CORAL, center - Offset(s, s), Size(2 * s, 2 * s), androidx.compose.ui.geometry.CornerRadius(s * 0.4f)) } else playIcon(Color.White, 0.42f)
                }
            }
        }
        if (hud.running && !hud.raining) Row(Modifier.align(Alignment.BottomStart).padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RoundKey(stringResource(if (hud.wide) R.string.marble_close else R.string.marble_wide), key * 1.12f, { MarbleSound.ui(); stage.post { stage.view(!stage.wide) } }) { if (hud.wide) eyeIcon(QuizInk) else wideIcon(QuizInk) }
            if (hud.many) RoundKey(stringResource(R.string.marble_next_ball), key * 1.12f, { MarbleSound.ui(); stage.post { stage.next() } }) { nextBall() }
        }
        // les boutons de la pièce choisie, tout près d'elle
        val part = hud.chosen; if (part != null && !hud.running && !hud.holding) {
            val dials = part.dials > 1 && z == null; val turns = part.turns > 1; val n = 1 + (if (dials) 1 else 0) + (if (turns) 1 else 0); val s = 50.dp * u; val wide = s * n + 8.dp * (n - 1); val from = remember { mutableStateOf(Offset.Zero) }
            Box(Modifier.fillMaxSize().onGloballyPositioned { c -> hud.gl?.let { g -> if (g.isAttached) from.value = c.positionInWindow() - g.positionInWindow() } }) {
                Row(Modifier.offset { with(density) { val x = (hud.at.x - from.value.x - wide.toPx() / 2f).coerceIn(8.dp.toPx(), max(9.dp.toPx(), this@BoxWithConstraints.maxWidth.toPx() - wide.toPx() - (if (land) boxW + 14.dp else 8.dp).toPx())); val y = if (hud.above) hud.at.y - from.value.y - s.toPx() - 6.dp.toPx() else hud.at.y - from.value.y + 6.dp.toPx(); IntOffset(x.toInt(), y.coerceIn(64.dp.toPx(), max(65.dp.toPx(), this@BoxWithConstraints.maxHeight.toPx() - s.toPx() - (if (land) 8.dp else boxW + 14.dp).toPx())).toInt()) } }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (turns) RoundKey(stringResource(R.string.marble_turn), s, { stage.post { stage.turn() } }) { flipIcon(TEAL) }
                    if (dials) RoundKey(stringResource(R.string.marble_dial), s, { stage.post { stage.dial() } }) { dialIcon(part) }
                    RoundKey(stringResource(R.string.marble_remove), s, { stage.post { stage.bin() } }, low = Color(0xFFFFD9CF)) { inside(0.56f) { binIcon(CORAL) } }
                }
            }
        }
        if (hud.hand && !hud.holding && !hud.running) Dragging(land, boxW, cell * parts.size <= room, Modifier.fillMaxSize())
    }
}
/** Ce que règle le second bouton : la note, le nombre de billes, la hauteur. */
private fun DrawScope.dialIcon(p: Part) {
    val w = size.minDimension
    when (p) {
        Part.START -> for (k in 0..2) glassBall(center + Offset(0f, w * (0.21f - 0.21f * k)), w * 0.10f, longArrayOf(0xFFE2402E, 0xFF1E66C8, 0xFF2C9A4B)[k], longArrayOf(0xFFF6B52C, 0xFF49C7D8, 0xFFE9D43A)[k])
        Part.LIFT -> { val a = w * 0.26f; val s = w * 0.09f; drawLine(QuizInk, center - Offset(0f, a), center + Offset(0f, a), s, StrokeCap.Round); for (k in intArrayOf(-1, 1)) for (x in intArrayOf(-1, 1)) drawLine(QuizInk, center + Offset(0f, k * a), center + Offset(x * w * 0.12f, k * (a - w * 0.13f)), s, StrokeCap.Round) }
        else -> { val o = center + Offset(-w * 0.07f, w * 0.15f); drawOval(TEAL, o - Offset(w * 0.12f, w * 0.085f), Size(w * 0.24f, w * 0.17f)); val x = o.x + w * 0.10f; drawLine(TEAL, Offset(x, o.y), Offset(x, o.y - w * 0.38f), w * 0.055f, StrokeCap.Round); drawPath(Path().apply { moveTo(x, o.y - w * 0.38f); quadraticTo(x + w * 0.20f, o.y - w * 0.30f, x + w * 0.15f, o.y - w * 0.12f) }, TEAL, style = Stroke(w * 0.065f, cap = StrokeCap.Round)) }
    }
}

/** La boîte à pièces : on en sort une en la tirant vers le panneau, ou d'une simple tape. On y jette aussi une pièce. */
@Composable
private fun PieceBox(hud: MarbleHud, stage: MarbleStage, parts: List<Part>, pics: Map<String, ImageBitmap>, cell: Dp, land: Boolean, z: Puzzle?, modifier: Modifier) {
    val scroll = rememberScrollState(); val hot by animateFloatAsState(if (hud.binHot) 1f else 0f, label = "bin")
    Box(modifier.onGloballyPositioned { hud.box = it }.menuGlass(22.dp).drawBehind { drawRect(Color(0xFFF7E6C8).copy(alpha = 0.55f)); if (hot > 0f) drawRect(CORAL.copy(alpha = 0.45f * hot)) }.padding(5.dp)) {
        val body: @Composable () -> Unit = { for (p in parts) { val left = if (z == null) 9 else hud.left[p] ?: 0; PieceCell(hud, stage, p, z?.dial(p) ?: 0, left, z != null, pics["i${p.code}"], cell, land) } }
        if (land) Column(Modifier.verticalScroll(scroll)) { body() } else Row(Modifier.horizontalScroll(scroll)) { body() }
        if (hot > 0.01f) Canvas(Modifier.matchParentSize().graphicsLayer { alpha = hot }) { val s = min(min(size.width, size.height) * 0.7f, 64.dp.toPx()); drawCircle(CREAM, s * 0.72f); drawContext.transform.inset((size.width - s) / 2f, (size.height - s) / 2f, (size.width - s) / 2f, (size.height - s) / 2f); binIcon(CORAL) }
    }
}

@Composable
private fun PieceCell(hud: MarbleHud, stage: MarbleStage, p: Part, dial: Int, left: Int, count: Boolean, icon: ImageBitmap?, cell: Dp, land: Boolean) {
    val name = stringResource(marbleName(p)); val at = remember { arrayOfNulls<LayoutCoordinates>(1) }; val some by rememberUpdatedState(left > 0); var down by remember { mutableStateOf(false) }; val k by animateFloatAsState(if (down) 1.12f else 1f, spring(dampingRatio = 0.45f, stiffness = 480f), label = "cell"); val on by animateFloatAsState(if (left > 0) 1f else 0.28f, label = "left")
    Box(Modifier.size(cell).onGloballyPositioned { at[0] = it }.semantics { contentDescription = name; role = Role.Button; onClick { if (some) stage.post { stage.auto(p, dial) }; true } }.pointerInput(p, dial, land) {
        val slop = 8.dp.toPx()
        awaitEachGesture {
            val d = awaitFirstDown(requireUnconsumed = false); if (!some) return@awaitEachGesture; down = true; var held = false; var tap = true; val from = d.position
            fun there(q: Offset): Offset { val g = hud.gl; val c = at[0]; return if (g != null && c != null && g.isAttached && c.isAttached) g.localPositionOf(c, q) else q }
            while (true) {
                val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == d.id } ?: break
                if (!c.pressed) { if (!held && c.isConsumed) tap = false; c.consume(); break }
                if (!held) {
                    if (c.isConsumed) { tap = false; break }
                    val m = c.position - from; val out = if (land) -m.x else -m.y; val along = if (land) abs(m.y) else abs(m.x)
                    if (along > slop * 1.4f && out < along * 0.7f) { tap = false; break }                 // (la boîte défile)
                    if (out > slop && out > along * 0.7f || c.uptimeMillis - d.uptimeMillis > 260 && along < slop) { held = true; tap = false; val q = there(c.position); stage.post { stage.take(p, dial, q.x, q.y) } }
                }
                if (held) { c.consume(); val q = there(c.position); val bin = hud.overBox(q); stage.post { stage.drag(q.x, q.y, bin) } }
            }
            down = false; if (held) stage.post { stage.drop() } else if (tap) stage.post { stage.auto(p, dial) }
        }
    }, contentAlignment = Alignment.Center) {
        if (icon != null) Image(icon, null, Modifier.fillMaxSize().padding(cell * 0.03f).graphicsLayer { scaleX = k; scaleY = k; alpha = on })
        if (count && left > 0) Box(Modifier.align(Alignment.BottomEnd).padding(2.dp).size(cell * 0.33f).background(CORAL, CircleShape), contentAlignment = Alignment.Center) { QuizText("$left", maxSp = cell.value * 0.19f, minSp = 7f, color = Color.White) }
    }
}

/** Une main tire une pièce de la boîte vers le panneau, la toute première fois. */
@Composable
private fun Dragging(land: Boolean, box: Dp, middle: Boolean, modifier: Modifier) {
    val t = remember { mutableFloatStateOf(0f) }; LaunchedEffect(Unit) { val t0 = withFrameNanos { it }; while (true) withFrameNanos { t.floatValue = (it - t0) / 1e9f } }
    Canvas(modifier) {
        val k = (t.floatValue % 2.4f) / 2.4f; val u = size.minDimension; val b = box.toPx() * 0.5f; val a = if (land) Offset(size.width - b, size.height * 0.45f) else Offset(size.width * (if (middle) 0.5f else 0.22f), size.height - b); val c = if (land) Offset(size.width * 0.5f, size.height * 0.5f) else Offset(size.width * 0.5f, size.height * 0.45f)
        val m = ((k - 0.18f) / 0.5f).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }; val p = a + (c - a) * m; val al = min(1f, min(k * 9f, (1f - k) * 6f)) * min(1f, t.floatValue)
        if (k in 0.1f..0.75f) drawCircle(Color.White.copy(alpha = 0.55f * al), u * 0.055f, p, style = Stroke(u * 0.012f)); finger(p, u * 0.15f, al)
    }
}

// ------------------------------------------------------------------ un défi réussi
@Composable
internal fun MarbleEnd(p: Puzzle, earned: Int, onList: () -> Unit, onNext: () -> Unit, onOpenReward: (String) -> Unit) {
    val goal = remember { Settings.coins.intValue.let { now -> Rewards.justWithinReach(shopGoals(), now - earned, now) } }; val party = remember(p) { RewardParty(earned, goal, emptyList(), Party.MEDIUM) }; RunRewardParty(party, 700L)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight; val unit = (72.dp * (minOf(maxWidth, maxHeight) / 400.dp)).coerceIn(56.dp, 104.dp); val title = stringResource(R.string.marble_won); val rise = remember { Animatable(0f) }; LaunchedEffect(Unit) { delay(150); rise.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = 200f)) }
        val card: @Composable (Modifier) -> Unit = { m ->
            Column(m.graphicsLayer { translationY = (1f - rise.value) * size.height * 0.6f; alpha = rise.value.coerceIn(0f, 1f) }, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                RewardStrip(party, modifier = Modifier.fillMaxWidth(), height = (unit * 0.82f).coerceIn(50.dp, 80.dp), onGoal = { onOpenReward(it.route) }, onAlbum = { onOpenReward(Routes.album()) })
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { EndButton(stringResource(R.string.marble_puzzles), primary = false, appearAt = 700L, modifier = Modifier.weight(0.48f).height(unit * 0.84f), onClick = onList); EndButton(stringResource(R.string.marble_next), primary = true, appearAt = 550L, modifier = Modifier.weight(0.52f).height(unit * 0.92f), sign = EndIcon.NEXT, onClick = onNext) }
            }
        }
        if (land) { val wide = minOf(maxWidth * 0.46f, 560.dp); PaperTitle(title, Modifier.align(Alignment.TopCenter).width(maxWidth * 0.5f).height(unit)); Spacer(Modifier.align(Alignment.CenterStart).width(maxWidth - wide - 30.dp).height(maxHeight * 0.6f).partyStage()); card(Modifier.align(Alignment.BottomEnd).padding(14.dp).width(wide)) }
        else Column(Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, top = 50.dp, bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) { PaperTitle(title, Modifier.fillMaxWidth().height(unit * 1.05f)); Spacer(Modifier.weight(1f).fillMaxWidth().partyStage()); card(Modifier.widthIn(max = 640.dp).fillMaxWidth()) }
    }
}
