package com.goodbrainrot.app.ui.run

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.GameMusic
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.AgeRules
import com.goodbrainrot.app.data.HighScores
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.DarkEdges
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.GamePauseMenu
import com.goodbrainrot.app.ui.KeepFullFrameRate
import com.goodbrainrot.app.ui.QuizFont
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.broom.sn
import com.goodbrainrot.app.ui.rememberGamePause
import com.goodbrainrot.app.ui.toybox.PlayButton
import com.goodbrainrot.app.ui.toybox.ToyTitle
import kotlinx.coroutines.delay
import kotlin.math.abs

private val Dark = Color(0xFF05090B); private val Deep = Color(0xFF123B40)

/** La course dans la mine : l'accueil, la partie. */
@Composable
fun RunScreen(onBack: () -> Unit) {
    val context = LocalContext.current; val mode = remember { RunMode.ALL[AgeRules.of(Profiles.current().age).broom] }; val board = "run_" + mode.id
    val renderer = remember { RunRenderer.prewarm(); RunRenderer(context, mode) }; val view = remember { RunGlView(context, renderer) }
    var playing by remember { mutableStateOf(false) }; var ready by remember { mutableStateOf(false) }; var score by remember { mutableIntStateOf(0) }; var mult by remember { mutableIntStateOf(1) }; var best by remember { mutableIntStateOf(HighScores.best(board)) }

    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(owner, view) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) view.onPause() else if (e == Lifecycle.Event.ON_RESUME) view.onResume() }; owner.lifecycle.addObserver(obs); RunSounds.load(); GameMusic.playRes(context, R.raw.vv_m_works)
        onDispose { owner.lifecycle.removeObserver(obs); view.onPause(); GameMusic.stop(); renderer.close() }
    }
    LaunchedEffect(renderer) { while (!renderer.failed) { ready = renderer.shown; delay(if (ready) 250 else 50) }; onBack() }
    fun bank() { if (playing && score >= 50) { HighScores.record(board, score); best = HighScores.best(board) } }
    fun begin() { bank(); score = 0; mult = 1; renderer.start((System.nanoTime() and 0xFFFFF).toInt(), true); playing = true; SoundEngine.playChime() }
    fun menu() { bank(); playing = false; renderer.start(5, false) }
    BackHandler(enabled = !playing) { onBack() }
    val pause = rememberGamePause(playing); KeepFullFrameRate(playing)
    LaunchedEffect(renderer) { var over = 0L; while (true) { withFrameNanos { }; if (!playing) { over = 0L; continue }; if (score != renderer.score) score = renderer.score; if (mult != renderer.mult) mult = renderer.mult; val now = FramePacer.playTime() / 1_000_000L
        while (true) RunSounds.play(context, renderer.heard.poll() ?: break, now); if (renderer.caught && over == 0L) over = now + 1600L; if (over != 0L && now > over) { over = 0L; begin() } } }

    val veil by animateFloatAsState(if (ready) 0f else 1f, tween(450), label = "veil"); DarkEdges(true)
    Box(Modifier.bleed().fillMaxSize().background(Dark)) {
        AndroidView(factory = { view.also { it.onResume() } }, modifier = Modifier.fillMaxSize())
        if (veil > 0f) Box(Modifier.fillMaxSize().alpha(veil).background(Dark), contentAlignment = Alignment.Center) { Waiting() }
        // un doigt : glisser à gauche, à droite, en haut, en bas ; toucher simplement fait sauter les plus petits
        if (playing) Box(Modifier.fillMaxSize().pointerInput(Unit) { val far = 22.dp.toPx(); awaitEachGesture { val d = awaitFirstDown(requireUnconsumed = false); var from = d.position; var moved = false
            while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == d.id } ?: break; val m = c.position - from
                if (abs(m.x) > far || abs(m.y) > far) { moved = true; from = c.position; if (abs(m.x) > abs(m.y)) { val s = if (m.x > 0f) 1 else -1; renderer.act { it.steer(s) } } else if (m.y < 0f) renderer.act { it.jump() } else renderer.act { it.slide() }
                    // le même geste ne compte qu'une fois : il faut s'arrêter ou changer de sens
                    val dir = m; while (true) { val f = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break; if (!f.pressed) break; val v = f.position - f.previousPosition; from = f.position; if (v.x * dir.x + v.y * dir.y <= 0f) break } }
                if (!c.pressed) break }
            if (!moved && mode.auto) renderer.act { it.jump() } } })
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight; val unit = (minOf(maxWidth, maxHeight) / 400.dp).coerceIn(0.8f, 1.7f)
        if (!playing) { AnimatedVisibility(ready, enter = fadeIn(), exit = fadeOut()) { Box(Modifier.fillMaxSize()) { ToyTitle(stringResource(R.string.activity_run), Deep, 42f * unit, Modifier.align(Alignment.TopCenter).padding(top = if (land) 14.dp else 66.dp, start = 20.dp, end = 20.dp).fillMaxWidth(if (land) 0.6f else 1f)); PlayButton(96.dp * unit, Modifier.align(if (land) Alignment.CenterEnd else Alignment.BottomCenter).padding(end = if (land) 30.dp else 0.dp, bottom = if (land) 0.dp else 34.dp)) { begin() } } }; BackButton(onBack = onBack, modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp)) }
        else {
            BackButton(onBack = { pause.show() }, modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp)); val top = maxOf(best, score); val said = stringResource(R.string.run_status, spaced(score), mult, spaced(top))
            Column(Modifier.align(Alignment.TopCenter).padding(top = 8.dp).clearAndSetSemantics { contentDescription = said }, horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp * unit)) { Canvas(Modifier.size(34.dp * unit, 26.dp * unit)) { nugget() }; Figures(spaced(score), 37f * unit); if (mult > 1) Text("×$mult", Modifier.background(Brush.verticalGradient(listOf(Color(0xFFFFE08A), Color(0xFFF6C04E))), RoundedCornerShape(50)).padding(horizontal = 11.dp * unit, vertical = 2.dp * unit), fontSize = (20f * unit).sp, fontFamily = QuizFont, fontWeight = FontWeight.Black, color = Color(0xFF3A2A4C), maxLines = 1) }
                if (!land && top > 0) Best(top, unit) }
            if (land && top > 0) Box(Modifier.align(Alignment.TopEnd).padding(top = 16.dp, end = 16.dp)) { Best(top, unit) }
        }
    }
    GamePauseMenu(pause, Deep, onRestart = { begin() }, onQuit = { menu() })
}

/** Milliers séparés par une fine espace. */
private fun spaced(n: Int) = "%,d".format(java.util.Locale.ROOT, n).replace(',', '\u202F')
@Composable
private fun Figures(t: String, sp: Float) = Text(t, style = TextStyle(fontSize = sp.sp, fontFamily = QuizFont, fontWeight = FontWeight.Black, color = Color.White, shadow = Shadow(Color(0xB3000000), Offset(0f, sp * 0.08f), sp * 0.28f)), maxLines = 1, softWrap = false)
@Composable
private fun Best(n: Int, unit: Float) = Row(Modifier.clearAndSetSemantics { }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp * unit)) { Canvas(Modifier.size(17.dp * unit, 14.dp * unit)) { crown() }; Figures(spaced(n), 18f * unit) }

private fun DrawScope.shape(vararg p: Float) = Path().apply { for (i in p.indices step 2) if (i == 0) moveTo(p[0] * size.width, p[1] * size.height) else lineTo(p[i] * size.width, p[i + 1] * size.height); close() }
/** Une pépite à facettes, éclairée d'en haut à gauche. */
private fun DrawScope.nugget() { drawPath(shape(0.06f, 0.52f, 0.20f, 0.16f, 0.52f, 0.03f, 0.84f, 0.14f, 0.98f, 0.48f, 0.86f, 0.84f, 0.50f, 0.98f, 0.16f, 0.86f), Color(0xFFB87A1E)); drawPath(shape(0.06f, 0.52f, 0.20f, 0.16f, 0.52f, 0.03f, 0.58f, 0.34f, 0.34f, 0.50f), Color(0xFFF7D77A)); drawPath(shape(0.52f, 0.03f, 0.84f, 0.14f, 0.98f, 0.48f, 0.76f, 0.46f, 0.58f, 0.34f), Color(0xFFE5AC3E)); drawPath(shape(0.34f, 0.50f, 0.58f, 0.34f, 0.76f, 0.46f, 0.66f, 0.72f, 0.40f, 0.76f), Color(0xFFD29230)); drawPath(shape(0.06f, 0.52f, 0.34f, 0.50f, 0.40f, 0.76f, 0.16f, 0.86f), Color(0xFFC98A2A)) }
private fun DrawScope.crown() = drawPath(shape(0.02f, 0.18f, 0.28f, 0.52f, 0.50f, 0.02f, 0.72f, 0.52f, 0.98f, 0.18f, 0.88f, 0.98f, 0.12f, 0.98f), Color(0xFFF6C04E))

/** Trois lanternes qui respirent, le temps de tout tailler. */
@Composable
private fun Waiting() { var t by remember { mutableStateOf(0f) }; LaunchedEffect(Unit) { val t0 = withFrameNanos { it }; while (true) t = (withFrameNanos { it } - t0) / 1e9f }; Canvas(Modifier.size(132.dp, 60.dp)) { for (i in 0..2) { val k = 0.5f + 0.5f * sn(t * 3.2f - i * 0.9f); val c = Offset(size.width * (0.18f + 0.32f * i), size.height * 0.5f); val r = size.height * 0.5f; drawCircle(Brush.radialGradient(listOf(Color(0xFFFFB45A).copy(alpha = 0.25f + 0.45f * k), Color.Transparent), c, r), r, c); drawCircle(Color(0xFFFFE2AE).copy(alpha = 0.45f + 0.55f * k), r * 0.24f, c) } } }
