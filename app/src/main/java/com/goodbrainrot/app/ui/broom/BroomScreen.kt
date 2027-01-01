package com.goodbrainrot.app.ui.broom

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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.ui.menuGlass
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
import com.goodbrainrot.app.ui.toybox.ToyEnd
import com.goodbrainrot.app.ui.title.GameLogo
import com.goodbrainrot.app.ui.title.TitleRecord
import com.goodbrainrot.app.ui.title.TitleShade
import com.goodbrainrot.app.ui.title.TitleText
import com.goodbrainrot.app.ui.title.Titles
import com.goodbrainrot.app.ui.title.TouchAnywhere
import com.goodbrainrot.app.ui.title.TouchCall
import com.goodbrainrot.app.ui.title.rememberClock
import kotlinx.coroutines.delay

private val Night = Color(0xFF0B1026); private val Plum = Color(0xFF2B2A5C)
/** Le tour des petits se compte en étoiles, le vol des autres en mètres : chacun son record. */
private fun boardOf(level: Int) = HighScores.Games.BROOM + (if (level == 0) "tour" else level)
private class BroomResult(val tour: Boolean, val metres: Int, val stars: Int, val record: Boolean, val best: Int, val earned: Int)

/** « Balai volant » : l'accueil, le vol, le bilan. */
@Composable
fun BroomScreen(onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current; // le niveau choisi la dernière fois ; au premier vol, celui de l'âge
    var level by remember { mutableIntStateOf(ChildData.int("broom_level", AgeRules.of(Profiles.current().age).broom).coerceIn(0, 2)) }; val mode = BroomMode.ALL[level]; val board = boardOf(level)
    fun fresh(best: Int = 0) = BroomFlight(BroomCourse((System.nanoTime() and 0xFFFFF).toInt(), mode)).also { it.best = best.toFloat() }
    val renderer = remember { BroomRenderer.prewarm(); BroomRenderer(context, fresh()) }
    val view = remember { BroomGlView(context, renderer) }
    var playing by remember { mutableStateOf(false) }; var result by remember { mutableStateOf<BroomResult?>(null) }; var ready by remember { mutableStateOf(false) }
    var stars by remember { mutableIntStateOf(0) }; var metres by remember { mutableIntStateOf(0) }; var spell by remember { mutableStateOf<Spell?>(null) }; var part by remember { mutableIntStateOf(0) }; var lives by remember { mutableIntStateOf(mode.lives) }
    var learned by remember { mutableStateOf(ChildData.int("broom_learned", 0) > 0) }; var ending by remember { mutableStateOf(false) }

    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(owner, view) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) { renderer.hold = false; view.onPause() } else if (e == Lifecycle.Event.ON_RESUME) view.onResume() }; owner.lifecycle.addObserver(obs)
        BroomSounds.load(); GameMusic.playRes(context, R.raw.vv_m_night)
        onDispose { owner.lifecycle.removeObserver(obs); view.onPause(); GameMusic.stop() }
    }
    LaunchedEffect(renderer) { while (!renderer.failed) { ready = renderer.shown; delay(if (ready) 250 else 50) }; onBack() }

    /** Le vol est fini, ou l'enfant s'en va : ce qu'il a gagné est gagné. */
    fun finish(show: Boolean, m: Int, s: Int) {
        val old = HighScores.best(board); val n = if (mode.gentle) s else m; val record = (if (mode.gentle) show && s > 0 else m >= 30) && HighScores.record(board, n); val coins = Rewards.broom(m, s); Settings.addCoins(coins)
        if (show) result = BroomResult(mode.gentle, m, s, record && old > 0, maxOf(old, n), coins)
    }
    var picked by remember { mutableIntStateOf(0) }
    fun score() = if (mode.gentle) stars else picked
    fun bank() { if (playing && !ending && metres >= 30) finish(false, metres, score()) }
    fun begin(chime: Boolean = true) { bank(); result = null; ending = false; picked = 0; metres = 0; spell = null; stars = mode.stars; lives = mode.lives; renderer.start(fresh(if (mode.gentle) 0 else HighScores.best(board)), demo = false); playing = true; if (chime) SoundEngine.playChime() }
    fun menu() { bank(); playing = false; result = null; ending = false; renderer.start(fresh(), demo = true) }
    // on touche l'écran : l'or s'illumine, et le balai s'envole
    var leaving by remember { mutableStateOf(false) }
    LaunchedEffect(leaving) { if (leaving) { SoundEngine.playChime(); delay(640); begin(false); leaving = false } }
    BackHandler(enabled = !playing && result != null) { menu() }
    val pause = rememberGamePause(playing && !ending); LaunchedEffect(pause.open) { renderer.hold = false }; KeepFullFrameRate(playing)
    val flying = playing && !pause.open
    LaunchedEffect(flying) { if (flying) try { while (true) { BroomSounds.wind(android.os.SystemClock.uptimeMillis(), renderer.hold, renderer.spell == Spell.TURBO); delay(90) } } finally { BroomSounds.calm() } }

    LaunchedEffect(renderer) {
        var over = 0L
        while (true) {
            withFrameNanos { }
            if (!playing) { over = 0L; continue }
            if (stars != renderer.stars) stars = renderer.stars; if (metres != renderer.metres) metres = renderer.metres; if (lives != renderer.lives) lives = renderer.lives; if (spell != renderer.spell) spell = renderer.spell; val p = spell?.let { (renderer.left / it.secs * 40f).toInt() } ?: 0; if (p != part) part = p
            val now = FramePacer.playTime() / 1_000_000L
            while (true) {
                val h = renderer.heard.poll() ?: break; if (h.run != renderer.run) continue
                when (h.ev) {
                    BroomFlight.Ev.STAR -> { picked = h.n; BroomSounds.star(now) }
                    BroomFlight.Ev.SMASH -> { picked = h.n; BroomSounds.play(context, h.ev, renderer.place) }
                    BroomFlight.Ev.POWER -> BroomSounds.power(context, Spell.entries[h.n])
                    BroomFlight.Ev.OVER, BroomFlight.Ev.HOME -> { ending = true; BroomSounds.play(context, if (h.ev == BroomFlight.Ev.OVER) BroomFlight.Ev.BUMP else h.ev, renderer.place); over = now + (if (h.ev == BroomFlight.Ev.HOME) 3200L else 1700L) }
                    else -> BroomSounds.play(context, h.ev, renderer.place)
                }
            }
            if (over != 0L && now > over) { over = 0L; finish(true, metres, score()); playing = false }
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
        if (!playing && result == null) { AnimatedVisibility(ready, enter = fadeIn(), exit = fadeOut()) { Menu(land, unit, level, HighScores.best(board), leaving, { level = it; ChildData.put("broom_level" to it) }) { leaving = true } }; BackButton(onBack = onBack, modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp)) }
        else if (playing) {
            if (!ending) BackButton(onBack = { pause.show() }, modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp))
            val said = stringResource(R.string.broom_status, metres, stars)
            if (mode.lives > 0) Hearts(lives, mode.lives, h * 0.86f, Modifier.align(if (land) Alignment.TopCenter else Alignment.TopEnd).padding(top = if (land) 9.dp else 15.dp + h * 0.86f, end = if (land) 0.dp else 10.dp))
            Row(Modifier.align(Alignment.TopEnd).padding(top = 9.dp, end = 10.dp).clearAndSetSemantics { contentDescription = said }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!mode.gentle) GlassChip(Modifier, h * 0.86f) { Count(stringResource(R.string.broom_metres, metres), 22f * unit) }
                GlassChip(Modifier, h * 0.86f) { Canvas(Modifier.size(h * 0.46f)) { quizStar(center, size.minDimension * 0.46f, true) }; Count("$stars", 18f * unit) }
            }
            spell?.let { s -> Canvas(Modifier.align(if (land) Alignment.BottomStart else Alignment.BottomCenter).padding(bottom = 20.dp, start = if (land) 24.dp else 0.dp).size(62.dp * unit)) { spellIcon(s, part / 40f) } }
            if (!learned) HoldHint(Modifier.align(if (land) Alignment.BottomEnd else Alignment.BottomCenter).padding(bottom = 34.dp, end = if (land) 70.dp else 0.dp), 116.dp * unit)
        }
    }
    result?.let { r -> ToyEnd(stringResource(if (r.record) R.string.champion else R.string.end_well_done), r.earned, r.record, onBack = onBack, onReplay = { begin() }, onOpenReward = onOpenReward) { m, u -> ResultCard(r, m, u) } }
    GamePauseMenu(pause, Plum, onRestart = { begin() }, onQuit = { menu() })
}

/** Les cœurs qui restent ; celui qu'on perd gonfle, puis se vide. */
@Composable
private fun Hearts(left: Int, all: Int, side: Dp, modifier: Modifier) {
    val said = stringResource(R.string.broom_hearts, left)
    GlassChip(modifier.clearAndSetSemantics { contentDescription = said }, side) {
        for (i in 0 until all) {
            val full by animateFloatAsState(if (i < left) 1f else 0f, tween(620), label = "heart")
            Canvas(Modifier.size(side * 0.62f)) {
                val pop = 1f + 0.35f * sn(full * PIF); val r = size.minDimension * 0.5f; val c = center
                val p = Path().apply { moveTo(c.x, c.y + r * 0.86f); cubicTo(c.x - r * 1.45f, c.y - r * 0.10f, c.x - r * 0.72f, c.y - r * 1.18f, c.x, c.y - r * 0.40f); cubicTo(c.x + r * 0.72f, c.y - r * 1.18f, c.x + r * 1.45f, c.y - r * 0.10f, c.x, c.y + r * 0.86f); close() }
                scale(pop) { drawPath(p, Color(0x33463A66)); if (full > 0.02f) scale(full.coerceAtMost(1f), pivot = c) { drawPath(p, Color(0xFFE5484D)) }; drawPath(p, Color(0xFF463A66), style = Stroke(r * 0.13f, join = androidx.compose.ui.graphics.StrokeJoin.Round)) }
            }
        }
    }
}

@Composable
private fun Count(t: String, sp: Float) = Text(t, fontSize = sp.sp, fontFamily = QuizFont, fontWeight = FontWeight.Black, color = QuizInk, maxLines = 1, softWrap = false)

/** L'accueil : le titre d'or, trois lanternes pour la difficulté, et tout le reste de l'écran pour s'envoler. */
@Composable
private fun Menu(land: Boolean, unit: Float, level: Int, best: Int, leaving: Boolean, onLevel: (Int) -> Unit, onPlay: () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val look = Titles.BROOM; val room = maxWidth; val low = land && maxHeight < 480.dp; val call = stringResource(R.string.title_touch); TouchAnywhere(call, !leaving, onPlay)
    TitleShade(look, land, leaving); val logo = if (low) minOf(maxWidth * 0.36f, maxHeight * 0.66f) else if (land) minOf(maxWidth * 0.40f, maxHeight * 0.86f) else minOf(maxWidth - 24.dp, 600.dp, maxHeight * 0.50f)
    Column(Modifier.align(if (low) Alignment.TopEnd else if (land) Alignment.TopStart else Alignment.TopCenter).padding(top = if (land) 8.dp else 70.dp, start = if (land && !low) 74.dp else 0.dp, end = if (low) 62.dp else 0.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        GameLogo(look, stringResource(R.string.activity_broom), leaving, Modifier.width(logo)); if (best > 0) TitleRecord(look, stringResource(if (level == 0) R.string.broom_best_tour else R.string.broom_best, best), unit, Modifier.alpha(if (leaving) 0f else 1f)) { quizStar(center, size.minDimension * 0.48f, true) }
    }
    Column(Modifier.align(if (land) Alignment.BottomEnd else Alignment.BottomCenter).padding(end = if (land) 40.dp else 0.dp, bottom = if (land) 12.dp else 26.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy((if (land) 4.dp else 12.dp) * unit)) {
        TouchCall(look, call, unit, leaving, if (land) room * 0.44f else room - 36.dp, flat = land); Lanterns(level, unit * (if (land) 0.86f else 1f), onLevel)
    }
}

/** Une, deux ou trois lanternes : celle qu'on touche s'allume, avec toutes celles d'avant. */
@Composable
private fun Lanterns(level: Int, unit: Float, onLevel: (Int) -> Unit) {
    val context = LocalContext.current; val names = listOf(R.string.vroum_diff_easy, R.string.vroum_diff_medium, R.string.vroum_diff_hard); val clock = rememberClock()
    val body = androidx.compose.ui.graphics.ImageBitmap.imageResource(R.drawable.title_lantern); val fire = androidx.compose.ui.graphics.ImageBitmap.imageResource(R.drawable.title_lantern_glow)
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp * unit)) {
        for (i in 0..2) {
            val lit by animateFloatAsState(if (i <= level) 1f else 0f, tween(420), label = "lantern"); val on = i == level
            Column(Modifier.width(112.dp * unit).selectable(on, remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null, role = Role.RadioButton) { if (!on) { Haptics.tap(context); SoundEngine.playVvUiToggle(); onLevel(i) } }, horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(Modifier.size(84.dp * unit, 94.dp * unit)) { val t = clock(); val to = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt())
                    rotate(2.2f * sn(t * 1.3f + i * 1.9f), Offset(size.width / 2f, size.height * 0.12f)) { drawImage(body, dstSize = to, alpha = 0.72f + 0.28f * lit); if (lit > 0.01f) drawImage(fire, dstSize = to, alpha = lit * (0.84f + 0.10f * sn(t * 9f + i * 2f) + 0.06f * sn(t * 23f + i)), blendMode = androidx.compose.ui.graphics.BlendMode.Plus) } }
                TitleText(Titles.BROOM, stringResource(names[i]), 15f * unit, Modifier.alpha(if (on) 1f else 0.62f), track = 0.02f)
            }
        }
    }
}

@Composable
private fun ResultCard(r: BroomResult, modifier: Modifier, unit: Dp) {
    val dist = stringResource(R.string.broom_metres, r.metres); val best = stringResource(if (r.tour) R.string.broom_best_tour else R.string.broom_best, r.best)
    Column(modifier.clearAndSetSemantics { contentDescription = if (r.tour) "${r.stars}. $best" else "$dist. $best" }.quizPaper(19, 26.dp, lift = 8.dp).padding(horizontal = 18.dp, vertical = unit * 0.2f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(unit * 0.12f)) {
        if (!r.tour) QuizText(dist, maxSp = unit.value * 0.80f, color = QuizInk, modifier = Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(unit * 0.12f)) { Canvas(Modifier.size(unit * (if (r.tour) 0.95f else 0.55f))) { quizStar(center, size.minDimension * 0.45f, true) }; QuizText("${r.stars}", maxSp = unit.value * (if (r.tour) 0.9f else 0.5f), color = QuizInk) }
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

/** Le pouvoir en cours, dans un anneau de sa couleur qui se vide. */
private fun DrawScope.spellIcon(s: Spell, k: Float) {
    val r = size.minDimension / 2f; val w = r * 0.14f; val tone = Color(TONES[s.ordinal]); drawCircle(Color(0xEBFFFFFF), r); drawArc(tone, -90f, 360f * k, false, Offset(w, w), Size(2f * (r - w), 2f * (r - w)), style = Stroke(w * 1.5f))
    drawIntoCanvas { PowerSigns.draw(it.nativeCanvas, s, center.x, center.y, r * 0.62f, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = TONES[s.ordinal].toInt() }) }
}
/** La couleur de chaque pouvoir, assez sombre pour le verre blanc. */
private val TONES = longArrayOf(0xFF3F74D8, 0xFF2F9A56, 0xFFE8731A)
