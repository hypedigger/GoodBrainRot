package com.goodbrainrot.app.ui.run

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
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
import com.goodbrainrot.app.audio.GameMusic
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.AgeRules
import com.goodbrainrot.app.data.HighScores
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.DarkEdges
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.GamePauseMenu
import com.goodbrainrot.app.ui.KeepFullFrameRate
import com.goodbrainrot.app.ui.QuizFont
import com.goodbrainrot.app.ui.QuizInk
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.broom.sn
import com.goodbrainrot.app.ui.rememberGamePause
import com.goodbrainrot.app.ui.toybox.ToyEnd
import com.goodbrainrot.app.ui.title.GameLogo
import com.goodbrainrot.app.ui.title.Titles
import com.goodbrainrot.app.ui.title.TitleRecord
import com.goodbrainrot.app.ui.title.TitleShade
import com.goodbrainrot.app.ui.title.TouchAnywhere
import com.goodbrainrot.app.ui.title.TouchCall
import kotlinx.coroutines.delay

private val Dark = Color(0xFF05090B); private val Deep = Color(0xFF123B40)

private class RunResult(val score: Int, val metres: Int, val nuggets: Int, val record: Boolean, val best: Int, val earned: Int)

/** La course dans la mine : l'accueil, la partie, la fin. */
@Composable
fun RunScreen(onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current; val mode = remember { RunMode.ALL[AgeRules.of(Profiles.current().age).broom] }; val board = HighScores.Games.RUN + mode.id
    val renderer = remember { RunRenderer.prewarm(); RunRenderer(context, mode) }; val view = remember { RunGlView(context, renderer) }
    var playing by remember { mutableStateOf(false) }; var ready by remember { mutableStateOf(false) }; var score by remember { mutableIntStateOf(0) }; var mult by remember { mutableIntStateOf(1) }; var best by remember { mutableIntStateOf(HighScores.best(board)) }

    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(owner, view) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) view.onPause() else if (e == Lifecycle.Event.ON_RESUME) view.onResume() }; owner.lifecycle.addObserver(obs); RunSounds.load(); GameMusic.playRes(context, R.raw.vv_m_works)
        onDispose { owner.lifecycle.removeObserver(obs); view.onPause(); GameMusic.stop(); renderer.close() }
    }
    LaunchedEffect(renderer) { while (!renderer.failed) { ready = renderer.shown; delay(if (ready) 250 else 50) }; onBack() }
    var result by remember { mutableStateOf<RunResult?>(null) }; var power by remember { mutableIntStateOf(-1) }; var hint by remember { mutableIntStateOf(0) }; var fresh by remember { mutableStateOf(best == 0) }
    /** Range la partie : le record daté et les pièces. */
    fun bank(show: Boolean = false) { if (!playing) return; val s = renderer.score; val m = renderer.metres; val n = renderer.coins; val old = HighScores.best(board); val record = m >= 30 && HighScores.record(board, s); val coins = Rewards.run(m, n); Settings.addCoins(coins); best = HighScores.best(board); if (show) result = RunResult(s, m, n, record && old > 0, best, coins) }
    fun begin(chime: Boolean = true) { bank(); fresh = best == 0; result = null; score = 0; mult = 1; power = -1; hint = 0; renderer.start((System.nanoTime() and 0xFFFFF).toInt(), true); playing = true; if (chime) SoundEngine.playChime() }
    fun menu() { bank(); playing = false; renderer.start(5, false) }
    // on touche l'écran : il rugit, les lettres s'embrasent, et la course part
    var leaving by remember { mutableStateOf(false) }
    LaunchedEffect(leaving) { if (leaving) { renderer.roar(); RunSounds.play(context, Cue.ROAR, FramePacer.playTime() / 1_000_000L); delay(950); begin(false); leaving = false } }
    BackHandler(enabled = !playing) { onBack() }
    val pause = rememberGamePause(playing); KeepFullFrameRate(playing)
    LaunchedEffect(renderer) { var over = 0L; while (true) { withFrameNanos { }; if (!playing) { over = 0L; continue }; if (score != renderer.score) score = renderer.score; if (mult != renderer.mult) mult = renderer.mult; if (power != renderer.power) power = renderer.power; val h = if (mode.auto || fresh && renderer.metres < 260) renderer.hint else 0; if (hint != h) hint = h; val now = FramePacer.playTime() / 1_000_000L
        while (true) RunSounds.play(context, renderer.heard.poll() ?: break, now); if (!renderer.caught) over = 0L /* recommencée depuis la pause */ else if (over == 0L) over = now + 3700L; if (over != 0L && now > over) { over = 0L; bank(true); playing = false } } }

    val veil by animateFloatAsState(if (ready) 0f else 1f, tween(450), label = "veil"); DarkEdges(true)
    Box(Modifier.bleed().fillMaxSize().background(Dark)) {
        AndroidView(factory = { view.also { it.onResume() } }, modifier = Modifier.fillMaxSize())
        if (veil > 0f) Box(Modifier.fillMaxSize().alpha(veil).background(Dark), contentAlignment = Alignment.Center) { Waiting() }
        // un doigt : glisser à gauche, à droite, en haut, en bas ; toucher simplement fait sauter les plus petits
        if (playing) Box(Modifier.fillMaxSize().pointerInput(Unit) { val far = 18.dp.toPx(); awaitPointerEventScope { val fingers = HashMap<androidx.compose.ui.input.pointer.PointerId, Swipes>()
            // chaque doigt est lu à part : un pouce posé au bord de l'écran, ou un deuxième doigt trop rapide, ne bloque plus rien
            while (true) for (c in awaitPointerEvent().changes) { val at = c.position; val w = if (c.pressed && !c.previousPressed) Swipes(far, at.x, at.y, c.uptimeMillis).also { fingers[c.id] = it } else fingers[c.id] ?: continue
                when (w.move(at.x, at.y, c.uptimeMillis)) { Swipes.LEFT -> renderer.act { it.steer(-1) }; Swipes.RIGHT -> renderer.act { it.steer(1) }; Swipes.UP -> renderer.act { it.jump() }; Swipes.DOWN -> renderer.act { it.slide() } }
                if (!c.pressed) { fingers.remove(c.id); if (mode.auto && !w.used && c.uptimeMillis - w.born < 400L) renderer.act { it.jump() } } } } })
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth; val h = maxHeight; val land = w > h; val unit = (minOf(w, h) / 400.dp).coerceIn(0.8f, 1.7f)
        if (!playing && result == null) {
            AnimatedVisibility(ready, enter = fadeIn(), exit = fadeOut()) { Box(Modifier.fillMaxSize()) { val call = stringResource(R.string.title_touch); val look = Titles.DINO
                TouchAnywhere(call, !leaving) { leaving = true }
                TitleShade(look, land, leaving); val logo = if (land) minOf(w * 0.44f, h * 0.95f) else minOf(w - 20.dp, 620.dp)
                Column(Modifier.align(if (land) Alignment.TopEnd else Alignment.TopCenter).padding(top = if (land) 14.dp else 74.dp, end = if (land) 44.dp else 0.dp), horizontalAlignment = Alignment.CenterHorizontally) { GameLogo(look, stringResource(R.string.activity_run), leaving, Modifier.width(logo)); if (best > 0) TitleRecord(look, stringResource(R.string.run_best, spaced(best)), unit, Modifier.alpha(if (leaving) 0f else 1f)) { crown() } }
                TouchCall(look, call, unit, leaving, if (land) w * 0.44f else w - 36.dp, flat = land, modifier = Modifier.align(if (land) Alignment.BottomEnd else Alignment.BottomCenter).padding(end = if (land) 44.dp else 0.dp, bottom = if (land) 22.dp else 44.dp)) } }
            BackButton(onBack = onBack, modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp)) }
        else if (playing) {
            if (hint != 0 && !pause.open) Gesture(hint, 118.dp * unit, Modifier.align(if (land) Alignment.CenterStart else Alignment.Center).padding(start = if (land) maxWidth * 0.12f else 0.dp))
            BackButton(onBack = { pause.show() }, modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp)); val top = maxOf(best, score); val said = stringResource(R.string.run_status, spaced(score), mult, spaced(top))
            Column(Modifier.align(Alignment.TopCenter).padding(top = 8.dp).clearAndSetSemantics { contentDescription = said }, horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp * unit)) { Canvas(Modifier.size(34.dp * unit, 26.dp * unit)) { nugget() }; Figures(spaced(score), 37f * unit); if (mult > 1) Text("×$mult", Modifier.background(Brush.verticalGradient(listOf(Color(0xFFFFE08A), Color(0xFFF6C04E))), RoundedCornerShape(50)).padding(horizontal = 11.dp * unit, vertical = 2.dp * unit), fontSize = (20f * unit).sp, fontFamily = QuizFont, fontWeight = FontWeight.Black, color = Color(0xFF3A2A4C), maxLines = 1) }
                if (!land && top > 0) Best(top, unit); if (power >= 0) Held(power, renderer, 54.dp * unit) }
            if (land && top > 0) Box(Modifier.align(Alignment.TopEnd).padding(top = 16.dp, end = 16.dp)) { Best(top, unit) }
        }
    }
    result?.let { r -> ToyEnd(stringResource(if (r.record) R.string.champion else R.string.end_well_done), r.earned, r.record, onBack = onBack, onReplay = { begin() }, onOpenReward = onOpenReward) { m, u -> ResultCard(r, m, u) } }
    GamePauseMenu(pause, Deep, onRestart = { begin() }, onQuit = { menu() })
}

/** Le score en grand, les pépites, les mètres, et le record. */
@Composable
private fun ResultCard(r: RunResult, modifier: Modifier, unit: Dp) { val best = stringResource(R.string.run_best, spaced(r.best)); val far = stringResource(R.string.run_metres, r.metres); val total = spaced(r.score)
    Column(modifier.clearAndSetSemantics { contentDescription = "$total. $far. $best" }.quizPaper(23, 26.dp, lift = 8.dp).padding(horizontal = 18.dp, vertical = unit * 0.2f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(unit * 0.12f)) {
        QuizText(total, maxSp = unit.value * 0.80f, color = QuizInk, modifier = Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(unit * 0.14f)) { Canvas(Modifier.size(unit * 0.50f, unit * 0.40f)) { nugget() }; QuizText("${r.nuggets}", maxSp = unit.value * 0.42f, color = QuizInk); QuizText(far, maxSp = unit.value * 0.34f, color = Color(0xFF7A6E92), modifier = Modifier.padding(start = unit * 0.14f)) }
        QuizText(best, maxSp = unit.value * 0.27f, color = if (r.record) Color(0xFFD96A00) else Color(0xFF7A6E92), modifier = Modifier.fillMaxWidth())
    } }

/** Le pouvoir en cours, dans un anneau qui se vide. */
@Composable
private fun Held(power: Int, renderer: RunRenderer, side: Dp) { var share by remember { mutableFloatStateOf(1f) }; LaunchedEffect(renderer) { while (true) { withFrameNanos { }; share = renderer.share } }
    Canvas(Modifier.padding(top = 6.dp).size(side)) { val w = size.width; val c = GLOW[power]; val low = share < 0.22f && (share * 60f).toInt() % 2 == 0; drawCircle(Color(0x99101C20)); drawCircle(Brush.radialGradient(listOf(c.copy(alpha = 0.42f), Color.Transparent), center, w * 0.5f)); drawArc(if (low) Color.White else c, -90f, 360f * share, false, Offset(w * 0.05f, w * 0.05f), Size(w * 0.90f, w * 0.90f), style = Stroke(w * 0.085f, cap = StrokeCap.Round)); inset(w * 0.24f) { sign(power) } } }
private val GLOW = listOf(Color(0xFFFF7A5A), Color(0xFFFFB43C), Color(0xFFFFD25A), Color(0xFF9BE86A))
private fun DrawScope.sign(power: Int) { val w = size.width; when (power) {
    0 -> { val s = Stroke(w * 0.26f); drawArc(Color(0xFFD8452F), 0f, -180f, false, Offset(w * 0.15f, w * 0.12f), Size(w * 0.70f, w * 0.70f), style = s); for (x in listOf(0.02f, 0.72f)) { drawRect(Color(0xFFD8452F), Offset(w * x, w * 0.46f), Size(w * 0.26f, w * 0.24f)); drawRect(Color(0xFFF1ECE0), Offset(w * x, w * 0.70f), Size(w * 0.26f, w * 0.22f)) } }
    1 -> { drawArc(Color(0xFFE5A02E), 180f, 180f, true, Offset(w * 0.12f, w * 0.14f), Size(w * 0.76f, w * 1.10f)); drawRoundRect(Color(0xFFC07F1E), Offset(0f, w * 0.66f), Size(w, w * 0.15f), CornerRadius(w * 0.07f)); drawCircle(Color(0xFF5B4326), w * 0.19f, Offset(w * 0.5f, w * 0.46f)); drawCircle(Color(0xFFFFF3C8), w * 0.13f, Offset(w * 0.5f, w * 0.46f)) }
    2 -> for ((x, y) in listOf(0.0f to 0.52f, 0.52f to 0.52f, 0.26f to 0.16f)) { drawPath(shape(x + 0.08f, y, x + 0.40f, y, x + 0.48f, y + 0.32f, x, y + 0.32f), Color(0xFFE9A92E)); drawPath(shape(x + 0.08f, y, x + 0.40f, y, x + 0.43f, y + 0.11f, x + 0.05f, y + 0.11f), Color(0xFFFFE394)) }
    else -> { drawPath(Path().apply { moveTo(w * 0.18f, w * 0.42f); cubicTo(w * 0.18f, w * 0.78f, w * 0.40f, w * 0.90f, w * 0.50f, w); cubicTo(w * 0.60f, w * 0.90f, w * 0.82f, w * 0.78f, w * 0.82f, w * 0.42f); close() }, Color(0xFFC98A44)); drawArc(Color(0xFF7A5A36), 180f, 180f, true, Offset(w * 0.08f, w * 0.12f), Size(w * 0.84f, w * 0.70f)); drawLine(Color(0xFF7A5A36), Offset(w * 0.5f, w * 0.16f), Offset(w * 0.58f, 0f), w * 0.09f, StrokeCap.Round) } } }

/** Le geste attendu : une flèche qui glisse dans le bon sens, sans un mot. */
@Composable
private fun Gesture(way: Int, side: Dp, modifier: Modifier) { var t by remember { mutableFloatStateOf(0f) }; LaunchedEffect(way) { val t0 = withFrameNanos { it }; while (true) t = (withFrameNanos { it } - t0) / 1e9f }
    Canvas(modifier.size(side)) { val u = (t * 1.5f) % 1f; val a = (minOf(u, 1f - u) * 4f).coerceAtMost(1f); val turn = when (way) { 1 -> 0f; 2 -> 180f; 3 -> 270f; else -> 90f }
        rotate(turn) { translate(0f, size.height * (0.14f - 0.28f * u)) { val p = Path().apply { moveTo(size.width * 0.5f, size.height * 0.16f); lineTo(size.width * 0.82f, size.height * 0.50f); lineTo(size.width * 0.62f, size.height * 0.50f); lineTo(size.width * 0.62f, size.height * 0.82f); lineTo(size.width * 0.38f, size.height * 0.82f); lineTo(size.width * 0.38f, size.height * 0.50f); lineTo(size.width * 0.18f, size.height * 0.50f); close() }
            drawPath(p, Color(0xFF14272B).copy(alpha = 0.55f * a), style = Stroke(size.width * 0.11f, join = StrokeJoin.Round)); drawPath(p, Color(0xFFFFE9B8).copy(alpha = 0.95f * a), style = Stroke(size.width * 0.045f, join = StrokeJoin.Round)); drawPath(p, Color(0xFFFFE9B8).copy(alpha = 0.95f * a)) } } } }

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
