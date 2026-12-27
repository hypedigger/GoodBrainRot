package com.goodbrainrot.app.ui.boa

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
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
import com.goodbrainrot.app.ui.broom.sn
import com.goodbrainrot.app.ui.jump.hand
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.rememberGamePause
import com.goodbrainrot.app.ui.toybox.GlassChip
import com.goodbrainrot.app.ui.toybox.PlayButton
import com.goodbrainrot.app.ui.toybox.ToyEnd
import com.goodbrainrot.app.ui.toybox.ToyTitle
import kotlinx.coroutines.delay
import kotlin.math.atan2
import kotlin.math.hypot

private val Dusk = Color(0xFF2B2018); private val Clay = Color(0xFF5A2A18)
private class BoaResult(val score: Int, val record: Boolean, val best: Int, val earned: Int)

/** « Boa glouton » : l'accueil, la partie, la fin. */
@Composable
fun BoaScreen(onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current; val level = remember { AgeRules.of(Profiles.current().age).broom }; val board = HighScores.Games.BOA + level
    val renderer = remember { BoaRenderer.prewarm(); BoaRenderer(context, BoaMode.ALL[level]) }; val view = remember { BoaGlView(context, renderer) }
    var playing by remember { mutableStateOf(false) }; var result by remember { mutableStateOf<BoaResult?>(null) }; var ready by remember { mutableStateOf(false) }; var ending by remember { mutableStateOf(false) }
    var score by remember { mutableIntStateOf(0) }; var mult by remember { mutableIntStateOf(1) }; var chain by remember { mutableIntStateOf(0) }; var best by remember { mutableIntStateOf(0) }; var learned by remember { mutableStateOf(ChildData.int("boa_learned", 0) > 0) }; val pop = remember { Animatable(1f) }; var bites by remember { mutableIntStateOf(0) }

    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(owner, view) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) { renderer.led = false; BoaSounds.hush(); view.onPause() } else if (e == Lifecycle.Event.ON_RESUME) view.onResume() }; owner.lifecycle.addObserver(obs)
        BoaSounds.load(); GameMusic.playRes(context, R.raw.gz_lofi)
        onDispose { BoaSounds.hush(); owner.lifecycle.removeObserver(obs); view.onPause(); GameMusic.stop() }
    }
    LaunchedEffect(renderer) { while (!renderer.failed) { ready = renderer.shown; delay(if (ready) 250 else 50) }; onBack() }

    /** La partie est finie, ou l'enfant s'en va : ce qu'il a gagné est gagné. */
    fun finish(show: Boolean) { val old = HighScores.best(board); val record = score >= 30 && HighScores.record(board, score); val coins = Rewards.boa(score); Settings.addCoins(coins); if (show) result = BoaResult(score, record && old > 0, maxOf(old, score), coins) }
    fun bank() { if (playing && !ending && score >= 30) finish(false) }
    fun begin() { bank(); result = null; ending = false; score = 0; mult = 1; chain = 0; best = HighScores.best(board); renderer.start(demo = false); playing = true; SoundEngine.playChime() }
    fun menu() { bank(); playing = false; result = null; ending = false; renderer.start(demo = true) }
    BackHandler(enabled = !playing && result != null) { menu() }
    val pause = rememberGamePause(playing && !ending); LaunchedEffect(pause.open) { renderer.led = false }; KeepFullFrameRate(playing)
    LaunchedEffect(bites) { if (bites > 0) { pop.snapTo(1.22f); pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 420f)) } }
    LaunchedEffect(renderer) {
        var over = 0L
        while (true) {
            withFrameNanos { }
            BoaSounds.slide(if (playing && !ending && !pause.open) renderer.glide else 0f)
            if (!playing) { over = 0L; continue }
            if (score != renderer.score) score = renderer.score; if (mult != renderer.mult) mult = renderer.mult; val c = (renderer.chain * 40f).toInt(); if (c != chain) chain = c; val now = FramePacer.playTime() / 1_000_000L
            while (true) { val h = renderer.heard.poll() ?: break; if (h.run != renderer.run) continue; when (h.ev) { BoaSim.Ev.BITE -> { bites++; BoaSounds.bite(context, h.n) }; BoaSim.Ev.KNOT -> { ending = true; over = now + 2600L; BoaSounds.play(context, h.ev) }; else -> BoaSounds.play(context, h.ev) } }
            if (over != 0L && now > over) { over = 0L; finish(true); playing = false }
        }
    }

    val veil by animateFloatAsState(if (ready) 0f else 1f, tween(450), label = "veil"); DarkEdges(true)
    Box(Modifier.bleed().fillMaxSize().background(Dusk)) {
        AndroidView(factory = { view.also { it.onResume() } }, modifier = Modifier.fillMaxSize())
        if (veil > 0f) Box(Modifier.fillMaxSize().alpha(veil).background(Dusk), contentAlignment = Alignment.Center) { Waiting() }
        // un doigt, n'importe où : la tête va vers où il glisse ; l'ancre le suit, on ne soulève jamais le doigt
        if (playing) Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitEachGesture {
            val d = awaitFirstDown(requireUnconsumed = false); var ax = d.position.x; var ay = d.position.y; val far = 54.dp.toPx(); val dead = 9.dp.toPx()
            while (true) { val e = awaitPointerEvent(); val p = e.changes.firstOrNull { it.id == d.id } ?: break; if (!p.pressed) break; val dx = p.position.x - ax; val dy = p.position.y - ay; val l = hypot(dx, dy)
                if (l > dead) { renderer.aim = atan2(dy * 1.18f, dx); renderer.led = true; if (!learned) { learned = true; ChildData.put("boa_learned" to 1) } }; if (l > far) { ax += dx * (1f - far / l); ay += dy * (1f - far / l) } }
            renderer.led = false } })
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight; val unit = (minOf(maxWidth, maxHeight) / 400.dp).coerceIn(0.8f, 1.7f)
        if (!playing && result == null) { AnimatedVisibility(ready, enter = fadeIn(), exit = fadeOut()) { Menu(land, unit, HighScores.best(board)) { begin() } }; BackButton(onBack = onBack, modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp)) }
        else if (playing) {
            if (!ending) BackButton(onBack = { pause.show() }, modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp)); val said = stringResource(R.string.boa_status, score); val top = maxOf(best, score)
            Column(Modifier.align(Alignment.TopCenter).padding(top = 4.dp).clearAndSetSemantics { contentDescription = said }, horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp * unit)) { Canvas(Modifier.size(34.dp * unit)) { kaki() }; Big("$score", 42f * unit, Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }); if (mult > 1) Times(mult, chain / 40f, 32.dp * unit) }
                if (!land && best > 0) Best(top, unit)
            }
            if (land && best > 0) Box(Modifier.align(Alignment.TopEnd).padding(top = 14.dp, end = 16.dp)) { Best(top, unit) }
            if (!learned) SlideHint(Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp), 150.dp * unit)
        }
    }
    result?.let { r -> ToyEnd(stringResource(if (r.record) R.string.champion else R.string.end_well_done), r.earned, r.record, onBack = onBack, onReplay = { begin() }, onOpenReward = onOpenReward) { m, u -> ResultCard(r, m, u) } }
    GamePauseMenu(pause, Clay, onRestart = { begin() }, onQuit = { menu() })
}

@Composable
private fun Big(t: String, sp: Float, modifier: Modifier = Modifier) = Text(t, modifier, fontSize = sp.sp, fontFamily = QuizFont, fontWeight = FontWeight.Black, color = Color.White, maxLines = 1, softWrap = false, style = TextStyle(shadow = Shadow(Color(0xB0201008), Offset(0f, sp * 0.09f), sp * 0.28f)))
@Composable
private fun Best(n: Int, unit: Float) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp * unit)) { Canvas(Modifier.size(18.dp * unit, 15.dp * unit)) { crown() }; Big("$n", 18f * unit) }
/** Le multiplicateur, et le temps qu'il lui reste : la pastille se vide par la droite. */
@Composable
private fun Times(n: Int, left: Float, h: Dp) = Box(Modifier.size(h * 1.62f, h), contentAlignment = Alignment.Center) {
    Canvas(Modifier.fillMaxSize()) { val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2f); drawRoundRect(Color(0x55201008), Offset(0f, size.height * 0.08f), size, r); drawRoundRect(Color(0xFFE9D9AE), Offset.Zero, size, r); clipRect(right = size.width * left) { drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFE08A), Color(0xFFF6B93B))), Offset.Zero, size, r) }; drawRoundRect(Color.White, Offset.Zero, size, r, style = Stroke(size.height * 0.07f)) }
    Text("×$n", fontSize = (h.value * 0.62f).sp, fontFamily = QuizFont, fontWeight = FontWeight.Black, color = QuizInk, maxLines = 1, softWrap = false)
}

@Composable
private fun Menu(land: Boolean, unit: Float, best: Int, onPlay: () -> Unit) = Box(Modifier.fillMaxSize()) {
    val controls: @Composable () -> Unit = { if (best > 0) GlassChip(Modifier, 44.dp * unit) { Canvas(Modifier.size(26.dp * unit, 22.dp * unit)) { crown() }; QuizText("$best", maxSp = 20f * unit) }; PlayButton(96.dp * unit, onClick = onPlay) }
    if (land) { ToyTitle(stringResource(R.string.activity_boa), Clay, 40f * unit, Modifier.align(Alignment.TopCenter).padding(top = 14.dp).fillMaxWidth(0.6f)); Column(Modifier.align(Alignment.CenterEnd).padding(end = 26.dp).fillMaxWidth(0.30f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) { controls() } }
    else { ToyTitle(stringResource(R.string.activity_boa), Clay, 42f * unit, Modifier.align(Alignment.TopCenter).padding(top = 66.dp, start = 20.dp, end = 20.dp).fillMaxWidth()); Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 30.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) { controls() } }
}

@Composable
private fun ResultCard(r: BoaResult, modifier: Modifier, unit: Dp) {
    val said = stringResource(R.string.boa_status, r.score)
    Column(modifier.clearAndSetSemantics { contentDescription = "$said. ${r.best}" }.quizPaper(19, 26.dp, lift = 8.dp).padding(horizontal = 18.dp, vertical = unit * 0.2f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(unit * 0.12f)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(unit * 0.16f)) { Canvas(Modifier.size(unit * 0.78f)) { kaki() }; QuizText("${r.score}", maxSp = unit.value * 0.85f, color = QuizInk) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(unit * 0.12f)) { Canvas(Modifier.size(unit * 0.40f, unit * 0.33f)) { crown() }; QuizText("${r.best}", maxSp = unit.value * 0.36f, color = if (r.record) Color(0xFFD96A00) else Color(0xFF7A6E92)) }
    }
}

/** Trois écailles qui ondulent, le temps de tout sculpter. */
@Composable
private fun Waiting() { var t by remember { mutableFloatStateOf(0f) }; LaunchedEffect(Unit) { val t0 = withFrameNanos { it }; while (true) t = (withFrameNanos { it } - t0) / 1e9f }
    Canvas(Modifier.size(150.dp, 60.dp)) { val r = size.height * 0.17f; for (i in 6 downTo 0) { val k = sn(t * 4.2f - i * 0.75f); val c = Offset(size.width * (0.88f - 0.125f * i), size.height * (0.5f + 0.20f * k)); val q = r * (if (i == 0) 1.25f else 1.05f - 0.10f * i); drawCircle(if (i % 2 == 1) Color(0xFFEBD3A0) else Color(0xFFC9622E), q, c); if (i == 0) { drawCircle(Color.White, q * 0.36f, c + Offset(q * 0.25f, -q * 0.40f)); drawCircle(Color(0xFF20120C), q * 0.20f, c + Offset(q * 0.34f, -q * 0.40f)) } } } }

/** Le geste : une main qui se promène en serpentant, sa trace derrière elle. */
@Composable
private fun SlideHint(modifier: Modifier, side: Dp) { var t by remember { mutableFloatStateOf(0f) }; LaunchedEffect(Unit) { val t0 = withFrameNanos { it }; while (true) t = (withFrameNanos { it } - t0) / 1e9f }
    Canvas(modifier.size(side * 1.5f, side)) {
        fun at(a: Float) = Offset(size.width * (0.42f + 0.30f * sn(a)), size.height * (0.30f + 0.17f * sn(a * 2f)))
        val a = t * 1.7f; for (i in 1..16) drawCircle(Color.White, size.height * 0.045f * (1f - i / 20f), at(a - i * 0.085f), alpha = 0.75f * (1f - i / 17f)); hand(at(a), size.height * 0.52f) } }

/** Un kaki. */
private fun DrawScope.kaki() {
    val w = size.minDimension; val c = Offset(size.width / 2f, size.height * 0.54f); val r = w * 0.44f; drawOval(Color(0x44201008), Offset(c.x - r, c.y - r * 0.80f), Size(r * 2f, r * 1.86f)); drawOval(Brush.radialGradient(listOf(Color(0xFFFFB04A), Color(0xFFF08A24), Color(0xFFC95A14)), Offset(c.x - r * 0.35f, c.y - r * 0.35f), r * 1.7f), Offset(c.x - r, c.y - r * 0.88f), Size(r * 2f, r * 1.76f))
    val top = Offset(c.x, c.y - r * 0.60f); for (k in 0..4) rotate(k * 72f - 90f, top) { val p = Path().apply { moveTo(top.x, top.y); quadraticTo(top.x + r * 0.30f, top.y - r * 0.24f, top.x + r * 0.58f, top.y); quadraticTo(top.x + r * 0.30f, top.y + r * 0.24f, top.x, top.y) }; drawPath(p, if (k % 2 == 0) Color(0xFF6F8A3A) else Color(0xFF587230)) }; drawCircle(Color(0xFF5A4326), r * 0.11f, top)
}
/** Une couronne. */
private fun DrawScope.crown() { val w = size.width; val h = size.height; val p = Path().apply { moveTo(w * 0.10f, h * 0.92f); lineTo(0f, h * 0.22f); lineTo(w * 0.28f, h * 0.50f); lineTo(w * 0.5f, h * 0.02f); lineTo(w * 0.72f, h * 0.50f); lineTo(w, h * 0.22f); lineTo(w * 0.90f, h * 0.92f); close() }; drawPath(p, Color(0x66201008), style = Stroke(h * 0.12f)); drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFFDD75), Color(0xFFEFA02C)))) }
