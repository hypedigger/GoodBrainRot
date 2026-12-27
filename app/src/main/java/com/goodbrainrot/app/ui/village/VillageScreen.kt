package com.goodbrainrot.app.ui.village

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.GameMusic
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.AgeRules
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.data.HighScores
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.DarkEdges
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.GamePauseMenu
import com.goodbrainrot.app.ui.KeepFullFrameRate
import com.goodbrainrot.app.ui.QuizFont
import com.goodbrainrot.app.ui.QuizInk
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.jump.hand
import com.goodbrainrot.app.ui.mascot.Mascot
import com.goodbrainrot.app.ui.mascot.MascotStage
import com.goodbrainrot.app.ui.mascot.rememberMascot
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.rememberGamePause
import com.goodbrainrot.app.ui.toybox.ToyEnd
import com.goodbrainrot.app.ui.toybox.ToyTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private val Cream = Color(0xFFF6EEDE); private val Wicker = Color(0xFFE2D0B0); private val Bark = Color(0xFF5E4A36)
private const val LESSONS = 3
private class VillageResult(val score: Int, val best: Int, val record: Boolean, val earned: Int, val finest: Piece)

/** Le village montré derrière l'accueil. */
private fun demo(): VillageSim {
    val cells = listOf(".g.tb", "D.g.h", "b.gzz", "m.t.g", "gC.bk").joinToString("")
    val key = mapOf('.' to Piece.NONE, 'g' to Piece.GRASS, 'b' to Piece.BUSH, 't' to Piece.TREE, 'h' to Piece.HOUSE, 'm' to Piece.MANOR, 'C' to Piece.CASTLE, 'D' to Piece.DOG, 'z' to Piece.SLEEPER, 'k' to Piece.KENNEL); var id = 1
    val board = cells.map { 'a' + key.getValue(it).ordinal }.joinToString(""); val dogs = cells.map { if (it == 'D' || it == 'z') id++ else 0 }.joinToString(",")
    return VillageSim.load("1;5;BUSH;NONE;0;40;7;9;CASTLE;$board;$dogs", VillageMode.ALL[1]) ?: VillageSim.fresh(VillageSim.SMALL, VillageMode.ALL[1], 7L)
}

/**
 * Couché : la largeur du plateau et la place à sa gauche, dans la largeur vraiment libre [w] (sans encoche ni barre du système) et la hauteur [h]
 * de tout l'écran. À gauche le score et BrainRot, à droite la pièce à poser : rien ne passe sur une case.
 */
private class Lying(w: Float, h: Float, u: Float, inset: Float) { private val room = w - 288f * u; val board = min((h - inset - 36f * u) * 1.24f, room); val margin = 140f * u + (room - board) / 2f }

/** Debout : le plateau entre les hauteurs [lo] et [hi]. */
private fun upright(side: Int, w: Float, lo: Float, hi: Float): Ground { val bw = min(w * 0.94f, (hi - lo) / 0.92f); val hb = min(bw * 0.95f, hi - lo); return Ground(side, w / 2f, lo + (hi - lo - hb) * 0.55f, bw * 0.84f, bw, hb) }

/** Où montrer le geste : tant que l'enfant n'a pas réussi trois fusions, ou quand il hésite longtemps. */
private fun hintAt(sim: VillageSim, learned: Int, idle: Float): Int {
    if (idle < (if (learned < LESSONS) 1.6f else 14f)) return -1
    val free = (0 until sim.size).filter { sim.fits(it) }; if (sim.hand == Piece.BONE) return free.firstOrNull() ?: -1
    // d'abord une fusion ; au début, sinon, une case à côté d'une pareille : c'est ainsi qu'on en prépare une
    return free.firstOrNull { sim.preview(it).isNotEmpty() } ?: if (learned >= LESSONS) -1 else free.firstOrNull { c -> sim.near(c).any { sim.at(it) == sim.hand } } ?: free.firstOrNull() ?: -1
}

/** Le village aux cerbères : l'accueil, la partie, la fin. */
@Composable
fun VillageScreen(onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current; val mode = remember { VillageMode.ALL[AgeRules.of(Profiles.current().age).broom] }
    var place by remember { mutableStateOf(Place.of(ChildData.text("village_place"))) }; val deep = Color(place.deep or 0xFF000000.toInt())
    var art by remember { mutableStateOf<VillageArt?>(null) }; LaunchedEffect(place) { art = withContext(Dispatchers.Default) { VillageArt(context.resources, place) } }
    val face = remember { androidx.core.content.res.ResourcesCompat.getFont(context, R.font.rubik_black) }
    val sounds = remember { VillageSounds(context) }; val mascot = rememberMascot()
    var table by remember { mutableStateOf(Table(demo())) }; var playing by remember { mutableStateOf(false) }; var ending by remember { mutableStateOf(false) }; var result by remember { mutableStateOf<VillageResult?>(null) }
    var turn by remember { mutableIntStateOf(0) }                    // change à chaque coup : tout ce qui lit la partie se redessine
    var hover by remember { mutableIntStateOf(-1) }; var idle by remember { mutableFloatStateOf(0f) }; var learned by remember { mutableIntStateOf(ChildData.int("village_learned", 0)) }
    val clock = remember { mutableFloatStateOf(0f) }; val pops = remember { ArrayList<Pop>() }
    DisposableEffect(Unit) { GameMusic.playRes(context, R.raw.gz_lofi); onDispose { sounds.release(); GameMusic.stop() } }

    val sim = table.sim
    // (toujours la partie du moment, [table] : la boucle d'images garde ces fonctions telles qu'elles étaient à l'ouverture de l'écran)
    fun keep() { val sim = table.sim; ChildData.put("village_${sim.side}" to if (sim.over) null else sim.save()) }
    /** La partie est finie, ou l'enfant en recommence une : ce qu'il a gagné est gagné. */
    fun finish(show: Boolean) {
        val sim = table.sim
        val board = HighScores.Games.VILLAGE + sim.side; val old = HighScores.best(board); val record = sim.score >= 30 && HighScores.record(board, sim.score); val coins = Rewards.village(sim.score)
        Settings.addCoins(coins); ChildData.put("village_${sim.side}" to null); if (show) result = VillageResult(sim.score, max(old, sim.score), record && old > 0, coins, sim.finest)
    }
    fun open(side: Int, fresh: Boolean) {
        val s = (if (fresh) null else VillageSim.load(ChildData.text("village_$side"), mode)?.takeIf { it.side == side && !it.over }) ?: VillageSim.fresh(side, mode, System.nanoTime())
        table = Table(s); pops.clear(); result = null; ending = false; hover = -1; idle = clock.floatValue; turn++; playing = true; SoundEngine.playChime(); mascot.act(Mascot.Act.WAVE)
    }
    fun menu() { playing = false; result = null; ending = false; table = Table(demo()); pops.clear(); turn++ }
    fun put(cell: Int) {
        val now = clock.floatValue; if (cell < 0 || ending) return
        if (now - table.began < table.show.ready) table.settle()
        val e = table.play(cell, now); if (e.isEmpty()) { sounds.no(); return }
        turn++; idle = now; keep(); if (table.sim.over) ending = true
        if (learned < LESSONS && e.any { it is Ev.Merge }) { learned++; ChildData.put("village_learned" to learned) }
        val best = e.filterIsInstance<Ev.Merge>().maxOfOrNull { it.piece }
        if (best != null && best >= Piece.HOUSE) mascot.act(if (best >= Piece.MANOR) Mascot.Act.CHEER else Mascot.Act.CLAP) else if (e.any { it is Ev.Sleep }) mascot.tickle(0.8f)
    }
    BackHandler(enabled = !playing && result != null) { menu() }
    val pause = rememberGamePause(playing && !ending); KeepFullFrameRate(playing); DarkEdges(true)

    LaunchedEffect(Unit) {
        val t0 = FramePacer.playTime(); var quiet = 6f
        while (true) {
            withFrameNanos { }; val t = (FramePacer.playTime() - t0) / 1e9f; clock.floatValue = t; val b = table; val k = t - b.began
            while (b.heard < b.show.cues.size && b.show.cues[b.heard].at <= k) when (val v = b.show.cues[b.heard++].ev) {
                is Ev.Put -> sounds.put(v.piece)
                is Ev.Merge -> { sounds.merge(v.piece, v.chain); pops += Pop(t, v.to, v.points); if (pops.size > 6) pops.removeAt(0) }
                is Ev.Sleep -> sounds.sleep(v.bone)
                is Ev.Walk -> sounds.step()
                is Ev.Over -> Unit
            }
            if (playing && !ending && t > quiet && k > b.show.length + 1f) when (b.murmur(t)) { Piece.DOG -> { sounds.yawn(); quiet = t + 11f }; Piece.SLEEPER -> { sounds.snore(); quiet = t + 9f }; else -> Unit }
            if (playing && ending && result == null && k > b.show.length + 1.5f) { playing = false; finish(true) }
        }
    }

    val safe = WindowInsets.safeDrawing
    Box(Modifier.bleed().fillMaxSize().background(deep))
    BoxWithConstraints(Modifier.bleed().fillMaxSize()) {
        val d = LocalDensity.current; val w = with(d) { maxWidth.toPx() }; val h = with(d) { maxHeight.toPx() }; val land = w > h; val unit = (minOf(maxWidth, maxHeight) / 400.dp).coerceIn(0.8f, 1.7f); val u = with(d) { 1.dp.toPx() } * unit; val inset = with(d) { 24.dp.toPx() }; val side = sim.side; val left = safe.getLeft(d, LayoutDirection.Ltr).toFloat(); val right = safe.getRight(d, LayoutDirection.Ltr).toFloat()
        // debout, à l'accueil, les trois décors et les deux cartes couvriraient le bas du plateau : il se range entre le titre et eux
        val cards = h - safe.getBottom(d) - 254f * u; val menu = !land && !playing && result == null && upright(side, w, inset + 104f * u, h - 176f * u).bottom > cards; val head = safe.getTop(d) + with(d) { 6.dp.toPx() } + 89f * u
        val ground = remember(w, h, side, left, right, menu) {
            if (land) { val top = inset + 22f * u; val room = h - top - 14f * u; val l = Lying(w - left - right, h, u, inset); val bw = l.board; val hb = min(room, bw * 0.86f); Ground(side, left + l.margin + bw / 2f, top + (room - hb) / 2f, bw * 0.84f, bw, hb) }
            else if (menu) upright(side, w, head, cards) else upright(side, w, inset + 104f * u, h - 176f * u)
        }
        val horizon = if (menu) upright(side, w, inset + 104f * u, h - 176f * u).y0 else ground.y0      // le décor ne bouge pas quand la partie s'ouvre
        var back by remember { mutableStateOf<Triple<Place, Boolean, Bitmap>?>(null) }; LaunchedEffect(land, place) { back = Triple(place, land, withContext(Dispatchers.Default) { VillageArt.ground(context.resources, place, land, min(w, h).toInt()) }) }
        var plots by remember { mutableStateOf<Triple<Place, Ground, Bitmap>?>(null) }; LaunchedEffect(ground, place) { plots = Triple(place, ground, withContext(Dispatchers.Default) { ground.plots(place.lots) }) }
        val pics = art?.takeIf { it.place == place }; val image = back?.takeIf { it.first == place && it.second == land }?.third; val lots = plots?.takeIf { it.first == place && it.second === ground }?.third
        val stage = remember(pics, image, lots, horizon) { if (pics != null && image != null && lots != null) VillageStage(pics, image, lots, ground, w, h, horizon, face) else null }
        // décor ou plateau qui change : l'image d'avant reste jusqu'à ce que la nouvelle soit prête, puis celle-ci sort d'un voile
        val kept = remember { arrayOfNulls<VillageStage>(1) }; val seen = stage ?: kept[0]?.takeIf { it.ground.side == side && it.wide == w && it.high == h }; val born = remember(seen) { Snapshot.withoutReadObservation { clock.floatValue } }; if (stage != null) kept[0] = stage
        val live = playing && !ending
        if (seen != null) Canvas(Modifier.fillMaxSize()) {
            val ground = seen.ground
            turn; val t = clock.floatValue; val hint = if (live && hover < 0) hintAt(sim, learned, t - idle) else -1
            drawIntoCanvas { seen.draw(it.nativeCanvas, table, t, if (hover >= 0) hover else hint, hover >= 0, pops, live) }
            if (hint >= 0) { val r = (hint / side).toFloat(); val c = (hint % side).toFloat(); val cw = ground.cell(r); hand(Offset(ground.x(c, r) + cw * 0.10f, ground.y(c, r) + cw * (0.10f + 0.10f * abs(sin(t * 2.6f)))), cw * 0.95f) }
            val veil = 1f - (t - born) / 0.42f; if (veil > 0f) drawRect(deep, alpha = min(1f, veil))
        }
        if (live && stage != null) Box(Modifier.fillMaxSize().pointerInput(ground, table) { awaitEachGesture {
            val f = awaitFirstDown(); hover = ground.hit(f.position.x, f.position.y); idle = clock.floatValue; if (hover < 0) return@awaitEachGesture; var lost = false
            while (true) { val p = awaitPointerEvent().changes.firstOrNull { it.id == f.id }; if (p == null || p.isConsumed) { lost = true; break }; hover = ground.hit(p.position.x, p.position.y); p.consume(); if (!p.pressed) break }
            val c = hover; hover = -1; if (!lost) put(c)
        } })
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight; val unit = (minOf(maxWidth, maxHeight) / 400.dp).coerceIn(0.8f, 1.7f); val pics = art
        val d = LocalDensity.current; val tall = maxHeight.value + (safe.getTop(d) + safe.getBottom(d)) / d.density; val margin = if (land) Lying(maxWidth.value, tall, unit, 24f).margin.dp else 0.dp      // couché : la place à gauche du plateau
        if (!playing && result == null) { if (pics != null) Menu(land, unit, margin, pics, clock, mode, place, onPlace = { if (it != place) { place = it; ChildData.put("village_place" to it.key); SoundEngine.playBubblePop() } }) { open(it, false) }; BackButton(onBack = onBack, modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp)) }
        else if (playing) {
            turn; val said = stringResource(R.string.village_status, sim.score); val best = remember(table) { HighScores.best(HighScores.Games.VILLAGE + sim.side) }; val top = max(best, sim.score)
            if (!ending) BackButton(onBack = { pause.show() }, modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp))
            Column((if (land) Modifier.align(Alignment.TopStart).padding(top = 54.dp).width(margin) else Modifier.align(Alignment.TopCenter).padding(top = 4.dp)).clearAndSetSemantics { contentDescription = said }, horizontalAlignment = Alignment.CenterHorizontally) { Big("${sim.score}", (if (land) 36f else 42f) * unit); if (best > 0) Best(top, unit) }
            if (pics != null && !ending) {
                val swap = { if (clock.floatValue - table.began >= table.show.ready) { sim.swap(); sounds.swap(); idle = clock.floatValue; keep(); turn++ } }
                val undo = { if (sim.undo()) { table.settle(); pops.clear(); sounds.swap(); idle = clock.floatValue; keep(); turn++ } }
                val now: @Composable () -> Unit = { Disc(108.dp * unit, pics, sim.hand, clock, stringResource(R.string.village_hand), Cream, sim.turn, null) }
                val basket: @Composable () -> Unit = { Disc(68.dp * unit, pics, sim.basket, clock, stringResource(R.string.village_basket), Wicker, sim.basket.ordinal, swap) }
                val again: @Composable () -> Unit = { Undo(54.dp * unit, sim.canUndo, undo) }
                if (land) {
                    MascotStage(mascot, 112.dp * unit, Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 10.dp))
                    Column(Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp * unit)) { now(); Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp * unit)) { basket(); again() } }
                } else Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp * unit), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp * unit)) { MascotStage(mascot, 96.dp * unit); now(); basket(); again() }
            }
        }
    }
    result?.let { r -> ToyEnd(stringResource(if (r.record) R.string.champion else R.string.end_well_done), r.earned, r.record, onBack = onBack, onReplay = { open(sim.side, true) }, onOpenReward = onOpenReward) { m, un -> art?.let { ResultCard(r, it, clock, m, un) } } }
    GamePauseMenu(pause, deep, onRestart = { if (!sim.over) finish(false); open(sim.side, true) }, onQuit = { menu() })
}

@Composable
private fun Big(t: String, sp: Float) = Text(t, fontSize = sp.sp, fontFamily = QuizFont, fontWeight = FontWeight.Black, color = Color.White, maxLines = 1, softWrap = false, style = TextStyle(shadow = Shadow(Color(0xB0141E08), Offset(0f, sp * 0.09f), sp * 0.28f)))
@Composable
private fun Best(n: Int, unit: Float) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp * unit)) { Canvas(Modifier.size(18.dp * unit, 15.dp * unit)) { crown() }; Big("$n", 18f * unit) }

/** Une pièce dans un médaillon de papier ; une autre qui arrive fait un petit saut. */
@Composable
private fun Disc(side: Dp, art: VillageArt, p: Piece, clock: State<Float>, label: String, paper: Color, beat: Int, onClick: (() -> Unit)?) {
    val pop = remember { Animatable(1f) }; LaunchedEffect(beat, p) { pop.snapTo(0.72f); pop.animateTo(1f, spring(dampingRatio = 0.48f, stiffness = 420f)) }; val src = remember { MutableInteractionSource() }; val pressed by src.collectIsPressedAsState()
    val m = Modifier.size(side).graphicsLayer { val s = if (pressed) 0.93f else 1f; scaleX = s; scaleY = s }.shadow(6.dp, CircleShape, clip = false, ambientColor = Color(0x55201408), spotColor = Color(0x66201408)).background(Color(0xFFFFFCF4), CircleShape).padding(side * 0.035f).background(paper, CircleShape)
    Box((if (onClick != null) m.clickable(src, null, role = Role.Button, onClick = onClick) else m).semantics { contentDescription = label }) { Canvas(Modifier.fillMaxSize()) { if (p != Piece.NONE) portrait(art, p, clock.value, pop.value) else basket() } }
}
private fun DrawScope.portrait(art: VillageArt, p: Piece, t: Float, k: Float) = drawIntoCanvas { cv ->
    val s = art[p]; val tall = s.image.height / s.image.width.toFloat(); val fit = size.width * min(0.72f, 0.70f / tall); val y = size.height / 2f + fit * tall * 0.5f; val cell = fit / s.wide * k
    art.shadow(cv.nativeCanvas, p, size.width / 2f, y, cell, 1f, 1f, 0f, 0.45f); art.draw(cv.nativeCanvas, p, size.width / 2f, y, cell, t, id = 2)
}

/** Le panier vide : un petit panier d'osier. */
private fun DrawScope.basket() {
    val w = size.width; val h = size.height; val ink = Color(0xFF9C7A50); val pen = Stroke(w * 0.045f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    drawArc(ink, 180f, 180f, false, Offset(w * 0.32f, h * 0.24f), Size(w * 0.36f, h * 0.44f), style = pen)
    val p = Path().apply { moveTo(w * 0.24f, h * 0.47f); lineTo(w * 0.76f, h * 0.47f); lineTo(w * 0.69f, h * 0.74f); quadraticTo(w * 0.5f, h * 0.79f, w * 0.31f, h * 0.74f); close() }; drawPath(p, Color(0xFFC9A26C)); drawPath(p, ink, style = pen)
    for (i in 1..2) drawLine(ink, Offset(w * (0.24f + 0.025f * i), h * (0.47f + 0.095f * i)), Offset(w * (0.76f - 0.025f * i), h * (0.47f + 0.095f * i)), w * 0.022f)
}

@Composable
private fun Undo(side: Dp, on: Boolean, onClick: () -> Unit) {
    val label = stringResource(R.string.village_undo); val src = remember { MutableInteractionSource() }; val pressed by src.collectIsPressedAsState(); val a by animateFloatAsState(if (on) 1f else 0.42f, label = "undo")
    Box(Modifier.size(side).graphicsLayer { alpha = a; val s = if (pressed) 0.92f else 1f; scaleX = s; scaleY = s }.shadow(if (on) 5.dp else 0.dp, CircleShape, clip = false).background(Cream, CircleShape).clickable(src, null, enabled = on, role = Role.Button, onClick = onClick).semantics { contentDescription = label }) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val r = w * 0.20f; val c = Offset(w * 0.52f, w * 0.54f); drawArc(Bark, 190f, 235f, false, Offset(c.x - r, c.y - r), Size(2 * r, 2 * r), style = Stroke(w * 0.085f, cap = StrokeCap.Round))
            val tip = Offset(c.x - r * 1.02f, c.y + r * 0.35f); val q = w * 0.13f; drawPath(Path().apply { moveTo(tip.x - q * 1.05f, tip.y - q * 0.85f); lineTo(tip.x + q * 0.95f, tip.y - q * 0.75f); lineTo(tip.x - q * 0.05f, tip.y + q * 0.75f); close() }, Bark)
        }
    }
}

@Composable
private fun Menu(land: Boolean, unit: Float, margin: Dp, art: VillageArt, clock: State<Float>, mode: VillageMode, place: Place, onPlace: (Place) -> Unit, onPlay: (Int) -> Unit) = Box(Modifier.fillMaxSize()) {
    val places: @Composable () -> Unit = { for (p in Place.entries) PlaceCard(p, p == place, unit) { onPlace(p) } }
    val cards: @Composable () -> Unit = { for (side in listOf(VillageSim.SMALL, VillageSim.LARGE)) SizeCard(side, unit, art, clock, remember { VillageSim.load(ChildData.text("village_$side"), mode) }) { onPlay(side) } }
    val title = stringResource(R.string.activity_village); val measure = rememberTextMeasurer(); val density = LocalDensity.current
    val ink = Color(place.deep or 0xFF000000.toInt())
    // couché, la marge est étroite : la coupe en deux ou trois lignes qui donne les plus grandes lettres, entre le bouton retour et les décors, mesurée avec la vraie police
    if (land) BoxWithConstraints(Modifier.align(Alignment.TopStart).padding(top = 60.dp, start = 6.dp, bottom = 200.dp * unit).width(margin - 14.dp)) {
        val (text, size) = remember(title, maxWidth, maxHeight, density) { with(density) {
            val words = title.split(' '); val style = TextStyle(fontSize = 40.sp, fontFamily = QuizFont, fontWeight = FontWeight.Black); fun wide(t: String) = measure.measure(t, style, maxLines = 1, softWrap = false).size.width.toFloat()
            fun cut(from: Int, n: Int): List<List<String>> = if (n == 1) listOf(listOf(words.drop(from).joinToString(" "))) else (from + 1..words.size - n + 1).flatMap { k -> cut(k, n - 1).map { listOf(words.subList(from, k).joinToString(" ")) + it } }
            (1..min(3, words.size)).flatMap { cut(0, it) }.map { l -> l.joinToString("\n") to min(38f * maxWidth.toPx() / l.maxOf { wide(it) }, 0.95f * maxHeight.toSp().value / (1.12f * l.size)) }.maxBy { min(it.second, 34f * unit) }
        } }
        Outlined(text, ink, min(34f * unit, size), Modifier.fillMaxWidth())
    } else ToyTitle(title, ink, 37f * unit, Modifier.align(Alignment.TopCenter).padding(top = 6.dp, start = 54.dp, end = 54.dp).fillMaxWidth())
    if (land) {
        Column(Modifier.align(Alignment.CenterEnd).padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp * unit)) { cards() }
        Column(Modifier.align(Alignment.BottomStart).width(margin).padding(bottom = 10.dp * unit), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp * unit)) { places() }
    } else Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp * unit), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp * unit)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp * unit)) { places() }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp * unit)) { cards() }
    }
}

/** Le titre bordé d'encre, comme [ToyTitle], mais dans une coupe déjà choisie et à la taille qu'elle permet. */
@Composable
private fun Outlined(text: String, ink: Color, sp: Float, modifier: Modifier) = Box(modifier, contentAlignment = Alignment.Center) {
    for (k in 0..8) { val a = k * 0.785f; val r = if (k == 8) 0f else 2.2f
        QuizText(text, maxSp = sp, maxLines = text.count { it == '\n' } + 1, color = if (k == 8) Color.White else ink, modifier = (if (k == 8) Modifier else Modifier.clearAndSetSemantics { }).graphicsLayer { translationX = cos(a) * r * density; translationY = (sin(a) * r + (if (k == 8) 0f else 1.6f)) * density }) }
}

/** Un décor à choisir : sa petite image ; celui où l'on joue est cerclé de crème, les autres sont un peu en retrait. */
@Composable
private fun PlaceCard(p: Place, on: Boolean, unit: Float, onClick: () -> Unit) {
    val label = stringResource(p.label); val src = remember { MutableInteractionSource() }; val pressed by src.collectIsPressedAsState(); val k by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 500f), label = "place"); val shape = RoundedCornerShape(13.dp * unit)
    Image(painterResource(p.thumb), null, Modifier.size(80.dp * unit, 57.dp * unit).graphicsLayer { val s = (0.90f + 0.10f * k) * (if (pressed) 0.95f else 1f); scaleX = s; scaleY = s }.shadow(if (on) 6.dp else 2.dp, shape, clip = false).background(if (on) Cream else Color(0xFFBDB3A2), shape).padding(if (on) 3.5.dp * unit else 1.5.dp * unit).clip(RoundedCornerShape(10.dp * unit))
        .selectable(on, src, null, role = Role.RadioButton, onClick = onClick).semantics { contentDescription = label }, contentScale = ContentScale.Crop, colorFilter = if (on) null else ColorFilter.tint(Color(0xFFD2CCC4), BlendMode.Modulate))
}

/** Petit ou grand village : le damier et le record ; s'il y en a un en cours, sa plus belle construction. */
@Composable
private fun SizeCard(side: Int, unit: Float, art: VillageArt, clock: State<Float>, saved: VillageSim?, onClick: () -> Unit) {
    val label = stringResource(if (side == VillageSim.SMALL) R.string.village_small else R.string.village_large); val on = stringResource(R.string.village_continue); val src = remember { MutableInteractionSource() }; val pressed by src.collectIsPressedAsState(); val best = remember { HighScores.best(HighScores.Games.VILLAGE + side) }
    Column(Modifier.graphicsLayer { val s = if (pressed) 0.95f else 1f; scaleX = s; scaleY = s }.quizPaper(side * 7, 22.dp, lift = 8.dp).clickable(src, null, role = Role.Button, onClick = onClick).semantics { contentDescription = if (saved != null) "$label, $on" else label }.padding(horizontal = 16.dp * unit, vertical = 10.dp * unit), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp * unit)) {
        Canvas(Modifier.size(104.dp * unit, 72.dp * unit)) {
            val k = if (saved != null) 0.62f else 1f; val s = min(size.height, size.width) / side * k; val x0 = if (saved != null) 0f else (size.width - s * side) / 2f; val y0 = (size.height - s * side) / 2f
            for (r in 0 until side) for (c in 0 until side) drawRoundRect(Color((if (saved != null && saved.at(r * side + c) != Piece.NONE) art.place.built else art.place.plain) or 0xFF000000.toInt()), Offset(x0 + (c + 0.08f) * s, y0 + (r + 0.08f) * s), Size(s * 0.84f, s * 0.84f), CornerRadius(s * 0.2f))
            if (saved != null) drawIntoCanvas { cv -> val p = saved.finest; val sp = art[p]; val tall = sp.image.height / sp.image.width.toFloat(); val f = min(size.width * 0.50f, size.height * 0.92f / tall) / sp.wide; art.shadow(cv.nativeCanvas, p, size.width * 0.74f, size.height * 0.96f, f, 1f, 1f, 0f, 0.4f); art.draw(cv.nativeCanvas, p, size.width * 0.74f, size.height * 0.96f, f, clock.value) }
        }
        QuizText(label, maxSp = 17f * unit, maxLines = 2, modifier = Modifier.widthIn(max = 106.dp * unit))
        if (saved != null) QuizText(on, maxSp = 13f * unit, color = Color(0xFF4F7A22))
        else if (best > 0) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Canvas(Modifier.size(16.dp * unit, 13.dp * unit)) { crown() }; QuizText("$best", maxSp = 14f * unit) }
    }
}

@Composable
private fun ResultCard(r: VillageResult, art: VillageArt, clock: State<Float>, modifier: Modifier, unit: Dp) {
    val said = stringResource(R.string.village_status, r.score)
    Column(modifier.clearAndSetSemantics { contentDescription = "$said. ${r.best}" }.quizPaper(23, 26.dp, lift = 8.dp).padding(horizontal = 20.dp, vertical = unit * 0.2f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(unit * 0.10f)) {
        Canvas(Modifier.size(unit * 1.7f)) { portrait(art, r.finest, clock.value, 1.2f) }
        QuizText("${r.score}", maxSp = unit.value * 0.80f, color = QuizInk)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(unit * 0.12f)) { Canvas(Modifier.size(unit * 0.40f, unit * 0.33f)) { crown() }; QuizText("${r.best}", maxSp = unit.value * 0.36f, color = if (r.record) Color(0xFFD96A00) else Color(0xFF7A6E92)) }
    }
}
private fun DrawScope.crown() { val w = size.width; val h = size.height; val p = Path().apply { moveTo(w * 0.10f, h * 0.92f); lineTo(0f, h * 0.22f); lineTo(w * 0.28f, h * 0.50f); lineTo(w * 0.5f, h * 0.02f); lineTo(w * 0.72f, h * 0.50f); lineTo(w, h * 0.22f); lineTo(w * 0.90f, h * 0.92f); close() }; drawPath(p, Color(0x66201008), style = Stroke(h * 0.12f)); drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFFDD75), Color(0xFFEFA02C)))) }
