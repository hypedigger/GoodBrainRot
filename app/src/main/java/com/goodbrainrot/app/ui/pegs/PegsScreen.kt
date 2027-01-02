package com.goodbrainrot.app.ui.pegs

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.data.AgeBand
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
import com.goodbrainrot.app.ui.party.Birthday
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.quizStar
import com.goodbrainrot.app.ui.rememberGamePause
import com.goodbrainrot.app.ui.title.FitText
import com.goodbrainrot.app.ui.title.GameLogo
import com.goodbrainrot.app.ui.title.TitleRecord
import com.goodbrainrot.app.ui.title.TitleShade
import com.goodbrainrot.app.ui.title.Titles
import com.goodbrainrot.app.ui.title.TouchAnywhere
import com.goodbrainrot.app.ui.title.TouchCall
import com.goodbrainrot.app.ui.toybox.GlassChip
import com.goodbrainrot.app.ui.toybox.ToyEnd
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val Night = Color(0xFF070A14)
private class PegsResult(val won: Boolean, val score: Int, val best: Int, val record: Boolean, val earned: Int)
private fun tier() = when (Profiles.current().age) { AgeBand.AGE_3_4 -> 0; AgeBand.AGE_7_PLUS -> if (years() >= 11) 3 else 2; else -> 1 }

/** L'âge exact, quand la date de naissance est connue. */
private fun years() = Birthday.date()?.let { java.time.Period.between(it, java.time.LocalDate.now()).years } ?: 0

/** Le jeu de perles : on glisse pour viser, on lâche pour tirer. */
@Composable
fun PegsScreen(onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current; val tier = remember { tier() }; val board = HighScores.Games.PEGS + tier
    val field = LocalConfiguration.current.let { if (it.screenWidthDp > it.screenHeightDp) WIDE else TALL }
    var world by remember { mutableStateOf(PegWorld.entries.firstOrNull { it.key == ChildData.text("pegs_world") } ?: PegWorld.entries.first()) }
    var level by remember(world) { mutableIntStateOf(ChildData.int("pegs_level_" + world.key, 0)) }
    val stage = remember(world) { PegStage(context.resources, world) }; var ready by remember(world) { mutableStateOf(false) }
    var sim by remember(world) { mutableStateOf(Boards.game(level, tier, (System.nanoTime() and 0xFFFF).toInt(), field)) }
    var playing by remember { mutableStateOf(false) }; var aiming by remember { mutableStateOf(false) }; var leaving by remember { mutableStateOf(false) }; var result by remember { mutableStateOf<PegsResult?>(null) }
    var balls by remember { mutableIntStateOf(0) }; var score by remember { mutableIntStateOf(0) }; var todo by remember { mutableIntStateOf(0) }; var frame by remember { mutableIntStateOf(0) }; var learned by remember { mutableStateOf(ChildData.int("pegs_learned", 0) > 0) }
    DisposableEffect(world) { PegSounds.load(world); onDispose { stage.free() } }
    DisposableEffect(Unit) { onDispose { PegSounds.hush() } }

    fun finish(show: Boolean) { val s = sim; val old = HighScores.best(board); val rec = s.score > 0 && HighScores.record(board, s.score); val coins = Rewards.pegs(s.pegs.count { it.lit }, s.won); Settings.addCoins(coins); if (s.won) { level++; ChildData.put("pegs_level_" + world.key to level) }; if (show) result = PegsResult(s.won, s.score, max(old, s.score), rec && old > 0, coins) }
    fun bank() { if (playing && result == null && sim.score > 0) finish(false) }
    fun begin() { bank(); result = null; stage.reset(); sim = Boards.game(level, tier, (System.nanoTime() and 0xFFFF).toInt(), field); playing = true; aiming = false }
    fun menu() { bank(); playing = false; result = null; stage.reset(); sim = Boards.game(level, tier, (System.nanoTime() and 0xFFFF).toInt(), field) }
    // on tourne le téléphone : le plateau suit, sauf au milieu d'une partie
    LaunchedEffect(field) { if (!playing && sim.field !== field) sim = Boards.game(level, tier, (System.nanoTime() and 0xFFFF).toInt(), field) }
    LaunchedEffect(leaving) { if (leaving) { PegSounds.start(); kotlinx.coroutines.delay(700); begin(); leaving = false } }
    BackHandler(enabled = !playing && result != null) { menu() }
    val pause = rememberGamePause(playing && result == null); KeepFullFrameRate(playing); LaunchedEffect(pause.open) { aiming = false }; DarkEdges(true)

    BoxWithConstraints(Modifier.bleed().fillMaxSize().background(Night)) {
        val dens = LocalDensity.current; val w = with(dens) { maxWidth.toPx() }; val h = with(dens) { maxHeight.toPx() }; val land = w > h; val top = with(dens) { (if (land) 6.dp else 64.dp).toPx() }
        val fw = sim.field.w; val rise = if (sim.field.wide) 0.45f else 0f; val fh = sim.field.h + 0.35f + rise   // couché, la place du lanceur en haut
        val u = min(w * 0.985f / fw, (h - top) / fh); val x0 = (w - fw * u) / 2f; val y0 = top + rise * u + max(0f, (h - top - fh * u) * 0.55f)
        LaunchedEffect(stage, w, h, u) { withContext(Dispatchers.IO) { stage.load(u, w.toInt(), h.toInt()) }; ready = true }
        LaunchedEffect(stage) {
            var last = FramePacer.playTime(); var over = 0f
            while (true) {
                withFrameNanos { }; val now = FramePacer.playTime(); val dt = ((now - last) / 1e9f).coerceIn(0f, 0.05f); last = now; if (!ready) continue
                val s = sim; if (!pause.open) s.advance(dt); var i = 0; while (i < s.events.size) { val e = s.events[i++]; stage.event(e); if (playing) PegSounds.hear(e, context) { Haptics.tap(context) } }; s.events.clear()
                if (balls != s.left) balls = s.left; if (score != s.score + s.purse * (if (s.flying) 1 else 0)) score = s.score + s.purse * (if (s.flying) 1 else 0); if (todo != s.goalsLeft) todo = s.goalsLeft
                if (playing && result == null && (s.won || s.lost) && !s.flying) { over += dt; if (if (s.won) s.feastOver && over > 0.5f else over > 1.0f) { finish(true); playing = false } } else over = 0f
                frame++
            }
        }
        val drawn = remember { LongArray(1) }
        Canvas(Modifier.fillMaxSize()) { @Suppress("UNUSED_EXPRESSION") frame; if (ready && stage.ready) { val now = FramePacer.playTime(); val dt = if (drawn[0] == 0L) 0f else ((now - drawn[0]) / 1e9f).coerceIn(0f, 0.05f); drawn[0] = now; drawIntoCanvas { stage.draw(it.nativeCanvas, w, h, x0, y0, sim, dt, playing && !sim.flying && !sim.won && sim.left != 0, !playing && result == null) } } }
        // un doigt, n'importe où : la visée le suit ; il se lève, la bille part. Ramené tout en haut, près du lanceur, il annule.
        if (playing) Box(Modifier.fillMaxSize().pointerInput(stage) {
            fun look(p: Offset) { sim.aim = atan2((p.x - x0) / u - sim.muzzleX, max(0.05f, (p.y - y0) / u - PegSim.MUZZLE_Y)) }
            awaitEachGesture { val d = awaitFirstDown(); if (sim.flying) return@awaitEachGesture; aiming = true; look(d.position); var p = d.position
                while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == d.id } ?: break; p = c.position; look(p); c.consume(); if (!c.pressed) { if (aiming && (p.y - y0) / u > PegSim.MUZZLE_Y + 0.5f && sim.shoot() && !learned) { learned = true; ChildData.put("pegs_learned" to 1) }; break } }; aiming = false }
        })
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight; val unit = (minOf(maxWidth, maxHeight) / 400.dp).coerceIn(0.8f, 1.7f); val ch = 46.dp * unit
        var seen by remember { mutableStateOf(false) }; LaunchedEffect(ready) { if (ready) seen = true }
        if (!playing && result == null) { AnimatedVisibility(seen, enter = fadeIn(), exit = fadeOut()) { Menu(land, unit, world, HighScores.best(board), leaving, { if (it != world) { world = it; ready = false; ChildData.put("pegs_world" to it.key) } }) { leaving = true } }; BackButton(onBack = onBack, modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp)) }
        else if (result == null) {
            BackButton(onBack = { pause.show() }, modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp))
            val said = stringResource(R.string.pegs_status, todo, max(0, balls), score)
            val chips: @Composable () -> Unit = { GlassChip(Modifier, ch * 0.86f) { Canvas(Modifier.size(ch * 0.40f)) { drawCircle(Color(world.goalGlow or (0xFF shl 24))); drawCircle(Color.White.copy(alpha = 0.55f), size.width * 0.16f, Offset(size.width * 0.36f, size.height * 0.34f)) }; Count("$todo", 19f * unit) }; if (balls >= 0) GlassChip(Modifier, ch * 0.86f) { Canvas(Modifier.size(ch * 0.36f)) { drawCircle(Color(0xFFE9C38C)); drawCircle(Color(0xFFFFF6E4), size.width * 0.40f, Offset(size.width * 0.45f, size.height * 0.44f)) }; Count("$balls", 19f * unit) }; GlassChip(Modifier, ch * 0.86f) { Canvas(Modifier.size(ch * 0.44f)) { quizStar(center, size.minDimension * 0.46f, true) }; Count("$score", 17f * unit) } }
            Row(Modifier.align(Alignment.TopEnd).padding(top = 9.dp, end = 10.dp).clearAndSetSemantics { contentDescription = said }, horizontalArrangement = Arrangement.spacedBy(6.dp)) { chips() }
        }
    }
    result?.let { r -> ToyEnd(stringResource(if (r.record) R.string.champion else R.string.end_well_done), r.earned, r.record, onBack = onBack, onReplay = { begin() }, onOpenReward = onOpenReward) { m, un -> ResultCard(r, m, un) } }
    GamePauseMenu(pause, Color(0xFF2B2A5C), onRestart = { begin() }, onQuit = { menu() })
}

@Composable
private fun Count(t: String, sp: Float) = Text(t, fontSize = sp.sp, fontFamily = QuizFont, fontWeight = FontWeight.Black, color = QuizInk, maxLines = 1, softWrap = false)

@Composable
private fun ResultCard(r: PegsResult, modifier: Modifier, unit: Dp) {
    val best = stringResource(R.string.best, r.best)
    Column(modifier.clearAndSetSemantics { contentDescription = "${r.score}. $best" }.quizPaper(23, 26.dp, lift = 8.dp).padding(horizontal = 18.dp, vertical = unit * 0.2f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(unit * 0.06f)) {
        QuizText("${r.score}", maxSp = unit.value * 0.85f, modifier = Modifier.fillMaxWidth()); QuizText(best, maxSp = unit.value * 0.27f, color = if (r.record) Color(0xFFD96A00) else Color(0xFF7A6E92), modifier = Modifier.fillMaxWidth())
    }
}

/** L'accueil : le monde vit derrière ; on touche l'écran pour jouer, les flèches ou un glissement changent de monde. */
@Composable
private fun Menu(land: Boolean, unit: Float, world: PegWorld, best: Int, leaving: Boolean, onWorld: (PegWorld) -> Unit, onPlay: () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val look = Titles.PEGS; val call = stringResource(R.string.title_touch); val all = PegWorld.entries; val side = if (land) minOf(maxWidth * 0.5f, 560.dp) else maxWidth - 24.dp; val name = stringResource(R.string.activity_pegs)
    fun turn(d: Int) = onWorld(all[(world.ordinal + d + all.size) % all.size])
    var pull by remember { mutableStateOf(0f) }; val far = with(LocalDensity.current) { 56.dp.toPx() }; val turnNow by rememberUpdatedState(::turn)
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectHorizontalDragGestures(onDragStart = { pull = 0f }, onDragEnd = { if (pull > far) turnNow(-1) else if (pull < -far) turnNow(1) }) { c, d -> c.consume(); pull += d } }) { TouchAnywhere(call, !leaving, onPlay) }
    TitleShade(look, false, leaving)
    val title: @Composable () -> Unit = { GameLogo(look, name, leaving, Modifier.width(if (land) minOf(maxWidth * 0.44f, maxHeight * 0.50f * 2.4f, 640.dp) else minOf(maxWidth - 16.dp, 620.dp))) }
    val choice: @Composable () -> Unit = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.width(minOf(side, 380.dp * unit)), verticalAlignment = Alignment.CenterVertically) { Turn(false, unit) { turn(-1) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { FitText(look, stringResource(world.label), 25f * unit, Modifier); Box(Modifier.height(26.dp * unit), contentAlignment = Alignment.Center) { if (best > 0) TitleRecord(look, stringResource(R.string.best, best), unit * 0.92f) { quizStar(center, size.minDimension * 0.48f, true) } } }
                Turn(true, unit) { turn(1) } }
            TouchCall(look, call, unit, leaving, side - 30.dp, flat = true)
        }
    }
    Box(Modifier.align(Alignment.TopCenter).padding(top = if (land) 20.dp else 74.dp)) { title() }
    Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp).graphicsLayer { alpha = if (leaving) 0f else 1f }) { choice() }
}

/** Une flèche de lumière, pour passer au monde d'à côté. */
@Composable
private fun Turn(right: Boolean, unit: Float, onClick: () -> Unit) {
    val name = stringResource(if (right) R.string.pegs_next else R.string.pegs_previous); val look = Titles.PEGS
    Canvas(Modifier.size(56.dp * unit).clickable(role = Role.Button, onClickLabel = name, onClick = onClick).semantics { contentDescription = name }.graphicsLayer { scaleX = if (right) 1f else -1f }) {
        val w = size.width; val p = Path().apply { moveTo(w * 0.38f, w * 0.24f); lineTo(w * 0.64f, w * 0.50f); lineTo(w * 0.38f, w * 0.76f) }
        drawPath(p, look.ink.copy(alpha = 0.85f), style = Stroke(w * 0.19f, cap = StrokeCap.Round, join = StrokeJoin.Round)); drawPath(p, Brush.verticalGradient(listOf(look.hot, look.cool)), style = Stroke(w * 0.095f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
