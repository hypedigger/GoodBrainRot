package com.goodbrainrot.app.ui.broom

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.res.ResourcesCompat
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
import com.goodbrainrot.app.ui.jump.hand
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.quizStar
import com.goodbrainrot.app.ui.rememberGamePause
import com.goodbrainrot.app.ui.toybox.GlassChip
import com.goodbrainrot.app.ui.toybox.PlayButton
import com.goodbrainrot.app.ui.toybox.ToyEnd
import com.goodbrainrot.app.ui.toybox.ToyTitle
import com.goodbrainrot.app.ui.toybox.ToyVoice
import kotlinx.coroutines.delay

private val Night = Color(0xFF0B1026); private val Plum = Color(0xFF2B2A5C)
private class BroomResult(val metres: Int, val stars: Int, val right: Int, val home: Boolean, val record: Boolean, val best: Int, val earned: Int)

/** « Balai volant » : l'accueil, le vol, le bilan. */
@Composable
fun BroomScreen(onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current; val mode = remember { BroomMode.ALL[AgeRules.of(Profiles.current().age).broom] }; val board = HighScores.Games.BROOM + mode.id
    fun fresh(best: Int = 0) = BroomFlight(BroomCourse((System.nanoTime() and 0xFFFFF).toInt(), mode)).also { it.best = best.toFloat() }
    val renderer = remember { BroomRenderer.prewarm(); BroomRenderer(context, fresh(), ResourcesCompat.getFont(context, R.font.rubik_black) ?: android.graphics.Typeface.DEFAULT_BOLD) }
    val view = remember { BroomGlView(context, renderer) }; val asker = remember { BroomAsker(context, mode.lanes) }
    var playing by remember { mutableStateOf(false) }; var result by remember { mutableStateOf<BroomResult?>(null) }; var ready by remember { mutableStateOf(false) }
    var stars by remember { mutableIntStateOf(0) }; var metres by remember { mutableIntStateOf(0) }; var spell by remember { mutableStateOf<Spell?>(null) }; var part by remember { mutableIntStateOf(0) }
    var asked by remember { mutableStateOf<BroomAsk?>(null) }; var learned by remember { mutableStateOf(ChildData.int("broom_learned", 0) > 0) }; var ending by remember { mutableStateOf(false) }

    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(owner, view) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) { renderer.hold = false; view.onPause() } else if (e == Lifecycle.Event.ON_RESUME) view.onResume() }; owner.lifecycle.addObserver(obs)
        BroomSounds.load(); GameMusic.playRes(context, R.raw.vv_m_night)
        onDispose { owner.lifecycle.removeObserver(obs); view.onPause(); GameMusic.stop(); ToyVoice.hush() }
    }
    LaunchedEffect(renderer) { while (!renderer.failed) { ready = renderer.shown; delay(if (ready) 250 else 50) }; onBack() }

    /** Le vol est fini, ou l'enfant s'en va : ce qu'il a gagné est gagné. */
    fun finish(home: Boolean, show: Boolean, m: Int, s: Int, right: Int) {
        val old = HighScores.best(board); val record = m >= 30 && HighScores.record(board, m); val coins = Rewards.broom(m, s, right); Settings.addCoins(coins)
        if (show) result = BroomResult(m, s, right, home, record && old > 0, maxOf(old, m), coins)
    }
    var rights by remember { mutableIntStateOf(0) }; var picked by remember { mutableIntStateOf(0) }
    fun bank() { if (playing && !ending && metres >= 30) finish(false, false, metres, picked, rights) }
    fun begin() { bank(); ToyVoice.hush(); result = null; asked = null; ending = false; rights = 0; picked = 0; metres = 0; spell = null; stars = mode.stars; renderer.ask = asker.next(); renderer.start(fresh(HighScores.best(board)), demo = false); playing = true; SoundEngine.playChime() }
    fun menu() { bank(); ToyVoice.hush(); playing = false; result = null; asked = null; ending = false; renderer.start(fresh(), demo = true) }
    BackHandler(enabled = !playing && result != null) { menu() }
    val pause = rememberGamePause(playing && !ending); LaunchedEffect(pause.open) { renderer.hold = false; if (pause.open) ToyVoice.hush() }; KeepFullFrameRate(playing)
    val flying = playing && !pause.open
    LaunchedEffect(flying) { if (flying) try { while (true) { BroomSounds.wind(android.os.SystemClock.uptimeMillis(), renderer.hold); delay(90) } } finally { BroomSounds.calm() } }

    LaunchedEffect(renderer) {
        var place = 0; var over = 0L; var question = 0L
        while (true) {
            withFrameNanos { }
            if (!playing) { over = 0L; place = 0; question = 0L; continue }
            if (stars != renderer.stars) stars = renderer.stars; if (metres != renderer.metres) metres = renderer.metres; if (spell != renderer.spell) spell = renderer.spell; val p = spell?.let { (renderer.left / it.secs * 40f).toInt() } ?: 0; if (p != part) part = p
            val now = FramePacer.playTime() / 1_000_000L
            while (true) {
                val h = renderer.heard.poll() ?: break; if (h.run != renderer.run) continue
                when (h.ev) {
                    BroomFlight.Ev.STAR -> { picked = h.n; BroomSounds.star(now) }
                    BroomFlight.Ev.ASK -> renderer.ask?.let { asked = it; BroomSounds.play(context, h.ev, place); question = now + 650L }
                    BroomFlight.Ev.RIGHT, BroomFlight.Ev.WRONG -> { val ok = h.ev == BroomFlight.Ev.RIGHT; asked?.answered(ok); if (ok) rights++; asked = null; renderer.ask = asker.next(); BroomSounds.play(context, h.ev, place) }
                    BroomFlight.Ev.PLACE -> { place = h.n; BroomSounds.play(context, h.ev, place) }
                    BroomFlight.Ev.OVER, BroomFlight.Ev.HOME -> { ending = true; asked = null; ToyVoice.hush(); BroomSounds.play(context, if (h.ev == BroomFlight.Ev.OVER) BroomFlight.Ev.BUMP else h.ev, place); over = now + (if (h.ev == BroomFlight.Ev.HOME) 3200L else 1700L) }
                    else -> BroomSounds.play(context, h.ev, place)
                }
            }
            if (question != 0L && now > question) { question = 0L; asked?.let { ToyVoice.say(it.said) } }
            if (asked != null && !renderer.asking) { asked = null; renderer.ask = asker.next() }
            if (over != 0L && now > over) { over = 0L; finish(renderer.home, true, metres, picked, rights); playing = false }
        }
    }

    val veil by animateFloatAsState(if (ready) 0f else 1f, tween(450), label = "veil"); DarkEdges(true)
    Box(Modifier.bleed().fillMaxSize().background(Night)) {
        AndroidView(factory = { view.also { it.onResume() } }, modifier = Modifier.fillMaxSize())
        if (veil > 0f) Box(Modifier.fillMaxSize().alpha(veil).background(Night), contentAlignment = Alignment.Center) { Waiting() }
        // un seul doigt, n'importe où : posé, le balai monte
        if (playing) Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false); renderer.hold = true; if (!learned) { learned = true; ChildData.put("broom_learned" to 1) }; while (true) { val e = awaitPointerEvent(); if (e.changes.none { it.pressed }) break }; renderer.hold = false } })
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight; val unit = (minOf(maxWidth, maxHeight) / 400.dp).coerceIn(0.8f, 1.7f); val h = 46.dp * unit
        if (!playing && result == null) { AnimatedVisibility(ready, enter = fadeIn(), exit = fadeOut()) { Menu(land, unit, HighScores.best(board)) { begin() } }; BackButton(onBack = onBack, modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp)) }
        else if (playing) {
            if (!ending) BackButton(onBack = { pause.show() }, modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp))
            val said = stringResource(R.string.broom_status, metres, stars)
            Row(Modifier.align(Alignment.TopEnd).padding(top = 9.dp, end = 10.dp).clearAndSetSemantics { contentDescription = said }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                GlassChip(Modifier, h * 0.86f) { Count(stringResource(R.string.broom_metres, metres), 17f * unit) }
                GlassChip(Modifier, h * 0.86f) { Canvas(Modifier.size(h * 0.46f)) { quizStar(center, size.minDimension * 0.46f, true) }; Count("$stars", 18f * unit) }
            }
            // la question : dite, et écrite pour qui sait lire
            Box(Modifier.align(Alignment.TopCenter).padding(top = if (land) 8.dp else 66.dp * unit)) { AnimatedVisibility(asked != null, enter = fadeIn(tween(180)) + scaleIn(tween(180), 0.8f), exit = fadeOut(tween(160))) { val q = remember { mutableStateOf(asked) }; asked?.let { q.value = it }
                // (la toucher la redit ; le doigt y tient aussi le balai)
                Box(Modifier.widthIn(max = 330.dp * unit).quizPaper(23, 20.dp, lift = 6.dp).pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false); renderer.hold = true; q.value?.let { ToyVoice.say(it.said) }; while (true) { val e = awaitPointerEvent(); if (e.changes.none { it.pressed }) break }; renderer.hold = false } }.padding(horizontal = 18.dp * unit, vertical = 9.dp * unit)) { QuizText(q.value?.text ?: "", maxSp = 24f * unit, maxLines = 2, color = QuizInk) } } }
            spell?.let { s -> Canvas(Modifier.align(if (land) Alignment.BottomStart else Alignment.BottomCenter).padding(bottom = 20.dp, start = if (land) 24.dp else 0.dp).size(62.dp * unit)) { spellIcon(s, part / 40f) } }
            if (!learned) HoldHint(Modifier.align(if (land) Alignment.BottomEnd else Alignment.BottomCenter).padding(bottom = 34.dp, end = if (land) 70.dp else 0.dp), 116.dp * unit)
        }
    }
    result?.let { r -> ToyEnd(stringResource(if (r.record) R.string.champion else R.string.end_well_done), r.earned, r.record, onBack = onBack, onReplay = { begin() }, onOpenReward = onOpenReward) { m, u -> ResultCard(r, m, u) } }
    GamePauseMenu(pause, Plum, onRestart = { begin() }, onQuit = { menu() })
}

@Composable
private fun Count(t: String, sp: Float) = Text(t, fontSize = sp.sp, fontFamily = QuizFont, fontWeight = FontWeight.Black, color = QuizInk, maxLines = 1, softWrap = false)

@Composable
private fun Menu(land: Boolean, unit: Float, best: Int, onPlay: () -> Unit) = Box(Modifier.fillMaxSize()) {
    val controls: @Composable () -> Unit = { if (best > 0) GlassChip(Modifier, 44.dp * unit) { Canvas(Modifier.size(28.dp * unit)) { quizStar(center, size.minDimension * 0.46f, true) }; QuizText(stringResource(R.string.broom_best, best), maxSp = 18f * unit) }; PlayButton(96.dp * unit, onClick = onPlay) }
    if (land) { ToyTitle(stringResource(R.string.activity_broom), Plum, 40f * unit, Modifier.align(Alignment.TopCenter).padding(top = 14.dp).fillMaxWidth(0.6f)); Column(Modifier.align(Alignment.CenterEnd).padding(end = 26.dp).fillMaxWidth(0.30f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) { controls() } }
    else { ToyTitle(stringResource(R.string.activity_broom), Plum, 42f * unit, Modifier.align(Alignment.TopCenter).padding(top = 66.dp, start = 20.dp, end = 20.dp).fillMaxWidth()); Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 30.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) { controls() } }
}

@Composable
private fun ResultCard(r: BroomResult, modifier: Modifier, unit: Dp) {
    val dist = stringResource(R.string.broom_metres, r.metres); val best = stringResource(R.string.broom_best, r.best)
    Column(modifier.clearAndSetSemantics { contentDescription = "$dist. $best" }.quizPaper(19, 26.dp, lift = 8.dp).padding(horizontal = 18.dp, vertical = unit * 0.2f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(unit * 0.12f)) {
        QuizText(dist, maxSp = unit.value * 0.80f, color = QuizInk, modifier = Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(unit * 0.12f)) { Canvas(Modifier.size(unit * 0.55f)) { quizStar(center, size.minDimension * 0.45f, true) }; QuizText("${r.stars}", maxSp = unit.value * 0.5f, color = QuizInk) }
        QuizText(best, maxSp = unit.value * 0.27f, color = if (r.record) Color(0xFFD96A00) else Color(0xFF7A6E92), modifier = Modifier.fillMaxWidth())
    }
}

/** Trois lueurs qui montent, le temps de tout sculpter. */
@Composable
private fun Waiting() { var t by remember { mutableStateOf(0f) }; LaunchedEffect(Unit) { val t0 = withFrameNanos { it }; while (true) t = (withFrameNanos { it } - t0) / 1e9f }; Canvas(Modifier.size(120.dp, 60.dp)) { for (i in 0..2) { val k = 0.5f + 0.5f * sn(t * 3.4f - i * 0.9f); quizStar(Offset(size.width * (0.2f + 0.3f * i), size.height * (0.62f - 0.22f * k)), size.height * (0.14f + 0.06f * k), true) } } }

/** Le geste : la main se pose et reste, l'étoile monte ; elle se lève, l'étoile redescend. */
@Composable
private fun HoldHint(modifier: Modifier, side: Dp) { var t by remember { mutableStateOf(0f) }; LaunchedEffect(Unit) { val t0 = withFrameNanos { it }; while (true) t = (withFrameNanos { it } - t0) / 1e9f }
    Canvas(modifier.size(side)) { val c = (t / 2.6f) % 1f; val down = c < 0.55f; val y = if (down) 0.62f - 0.42f * step01(0.08f, 0.55f, c) else 0.20f + 0.42f * step01(0.55f, 1f, c); quizStar(Offset(size.width * 0.80f, size.height * y), size.width * 0.13f, true); val tip = Offset(size.width * 0.36f, size.height * (if (down) 0.30f else 0.18f)); if (down) drawCircle(Color.White, size.width * (0.20f + 0.05f * sn(t * 9f)), Offset(size.width * 0.36f, size.height * 0.30f), alpha = 0.85f, style = Stroke(size.width * 0.04f)); hand(tip, size.width * 0.52f) } }

/** Le sort en cours, dans un anneau qui se vide. */
private fun DrawScope.spellIcon(s: Spell, k: Float) {
    val r = size.minDimension / 2f; val ink = Color(0xFF2B2A5C); val gold = Color(0xFFF5B63C); drawCircle(Color(0xEBFFFFFF), r); val w = r * 0.14f; drawArc(gold, -90f, 360f * k, false, Offset(w, w), Size(2f * (r - w), 2f * (r - w)), style = Stroke(w * 1.5f)); val c = center
    when (s) {
        Spell.LIGHT -> { drawCircle(gold, r * 0.26f, c); for (i in 0 until 8) { val a = i * 0.7854f; val d = Offset(cs(a), sn(a)); drawLine(gold, c + d * (r * 0.36f), c + d * (r * 0.56f), w, androidx.compose.ui.graphics.StrokeCap.Round) } }
        Spell.BUBBLE -> { drawCircle(Color(0xFFBFE6FF), r * 0.50f, c); drawCircle(Color(0xFF4FA7E0), r * 0.50f, c, style = Stroke(w * 0.8f)); drawArc(Color.White, 190f, 70f, false, c - Offset(r * 0.32f, r * 0.32f), Size(r * 0.64f, r * 0.64f), style = Stroke(w * 0.9f, cap = androidx.compose.ui.graphics.StrokeCap.Round)) }
        Spell.GIANT -> { drawLine(ink, c + Offset(-r * 0.10f, r * 0.10f), c + Offset(r * 0.48f, -r * 0.42f), w * 1.1f, androidx.compose.ui.graphics.StrokeCap.Round); for (i in -2..2) drawLine(gold, c + Offset(-r * 0.12f, r * 0.12f), c + Offset(-r * 0.46f + i * r * 0.10f, r * 0.42f + i * r * 0.10f), w * 0.9f, androidx.compose.ui.graphics.StrokeCap.Round) }
        Spell.MAGNET -> { drawArc(Color(0xFFD8524A), 0f, 180f, false, c + Offset(-r * 0.36f, -r * 0.30f), Size(r * 0.72f, r * 0.72f), style = Stroke(w * 1.9f)); for (g in intArrayOf(-1, 1)) { drawLine(Color(0xFFD8524A), c + Offset(g * r * 0.36f, r * 0.08f), c + Offset(g * r * 0.36f, -r * 0.16f), w * 1.9f); drawLine(ink, c + Offset(g * r * 0.36f, -r * 0.16f), c + Offset(g * r * 0.36f, -r * 0.36f), w * 1.9f) } }
    }
}
