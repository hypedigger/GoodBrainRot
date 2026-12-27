package com.goodbrainrot.app.ui.alive

import android.graphics.Bitmap
import android.graphics.Canvas as BitmapCanvas
import android.graphics.Paint
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.GameMusic
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.AgeBand
import com.goodbrainrot.app.data.HighScores
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.DarkEdges
import com.goodbrainrot.app.ui.DrawDoc
import com.goodbrainrot.app.ui.GamePauseMenu
import com.goodbrainrot.app.ui.INK_ARGB
import com.goodbrainrot.app.ui.KeepFullFrameRate
import com.goodbrainrot.app.ui.QuizInk
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.TILE
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.jump.hand
import com.goodbrainrot.app.ui.quizStar
import com.goodbrainrot.app.ui.rememberGamePause
import com.goodbrainrot.app.ui.toy.ToyView
import com.goodbrainrot.app.ui.toybox.GlassChip
import com.goodbrainrot.app.ui.toybox.PlayButton
import com.goodbrainrot.app.ui.toybox.ToyBoard
import com.goodbrainrot.app.ui.toybox.ToyEnd
import com.goodbrainrot.app.ui.toybox.ToyScores
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val WOOD = listOf(Color(0xFF4A3428), Color(0xFF8A5B3E))
/** Chaque étoile d'une série sonne un peu plus haut. */
private val RISE = floatArrayOf(1f, 1.122f, 1.26f, 1.498f, 1.682f, 2f)

/** Les couches du dessin et le trait du coloriage, réunis sur du papier transparent. */
private fun sheetOf(doc: DrawDoc): Sheet {
    val b = Bitmap.createBitmap(doc.w, doc.h, Bitmap.Config.ARGB_8888); val c = BitmapCanvas(b)
    for (l in doc.layers) for (i in l.indices) l[i]?.let { c.drawBitmap(it, (i % doc.cols * TILE).toFloat(), (i / doc.cols * TILE).toFloat(), null) }
    doc.lines?.let { c.drawBitmap(it, 0f, 0f, Paint().apply { color = INK_ARGB }) }
    val px = IntArray(doc.w * doc.h); b.getPixels(px, 0, doc.w, 0, 0, doc.w, doc.h); b.recycle(); return Sheet(px, doc.w, doc.h)
}

/**
 * Le dessin qui prend vie : la feuille de l'enfant posée sur la table. Des pointillés entourent celui qui va se lever (toucher
 * un autre morceau le choisit, les yeux collés se déplacent du doigt), les ciseaux lui donnent vie, puis on l'emmène en
 * promenade ou à la course.
 */
@Composable
internal fun AliveScreen(doc: DrawDoc, onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val sheet by produceState<Sheet?>(null, doc) { value = withContext(Dispatchers.Default) { try { sheetOf(doc) } catch (_: OutOfMemoryError) { null } } ?: run { onBack(); null } }
    DarkEdges()
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.bleed().fillMaxSize().background(Brush.verticalGradient(WOOD)))
        val s = sheet; if (s != null) Table(s, onBack, onOpenReward) else BackButton(onBack = onBack)
    }
}

@Composable
private fun Table(sheet: Sheet, onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current
    val scene = remember { AliveScene(sheet).also { it.lay() } }; val view = remember { ToyView(context, scene) }
    var act by remember { mutableStateOf(Act.SHEET) }; var shown by remember { mutableStateOf(false) }
    var racing by remember { mutableStateOf(false) }; var stars by remember { mutableIntStateOf(0) }; var left by remember { mutableIntStateOf(Dash.LIVES) }
    var over by remember { mutableStateOf(false) }; var result by remember { mutableStateOf<ToyScores?>(null) }; var earned by remember { mutableIntStateOf(0) }
    var jumped by remember { mutableStateOf(false) }; val pop = remember { Animatable(1f) }; var popAt by remember { mutableLongStateOf(0L) }
    val level = remember { when (Profiles.current().age) { AgeBand.AGE_3_4 -> 0; AgeBand.AGE_7_PLUS -> 2; else -> 1 } }

    KeepFullFrameRate(act != Act.SHEET)
    DisposableEffect(Unit) { Sfx.prefer("jp_", "rl_paper", "bv_pages", "gt_mini_cut", "gz_swish"); SoundEngine.warmJingles(); onDispose { GameMusic.stop() } }
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(owner, view) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) view.onPause(); if (e == Lifecycle.Event.ON_RESUME) view.onResume() }
        owner.lifecycle.addObserver(obs); onDispose { owner.lifecycle.removeObserver(obs); view.onPause() }
    }
    val pause = rememberGamePause(racing && !over)
    LaunchedEffect(pause.open) { scene.still = pause.open }

    fun paper(volume: Float = 0.8f) = Sfx.play("rl_paper_${(1..3).random()}", volume, 0.94f + 0.12f * Math.random().toFloat())
    fun start() { stars = 0; left = Dash.LIVES; over = false; result = null; racing = true; jumped = false; scene.race(level, System.nanoTime()); GameMusic.playRes(context, R.raw.gz_lofi); Sfx.play("gz_swish", 0.7f, 1f) }
    fun finish() { val coins = Rewards.alive(stars); val b = ToyScores.of(HighScores.Games.ALIVE, stars); Settings.addCoins(coins); earned = coins; result = b }
    fun quit() { if (over && result == null) finish(); racing = false; over = false; result = null; GameMusic.stop(); scene.rest() }
    BackHandler(racing) { if (over) quit() else pause.show() }

    // ce que la scène raconte : où elle en est, et les sons de la course
    LaunchedEffect(scene) {
        while (true) {
            withFrameNanos { }
            if (scene.failed || scene.empty) { SoundEngine.playError(); onBack(); return@LaunchedEffect }
            act = scene.act; shown = scene.ready && scene.frames > 2
            while (true) when (val e = scene.heard.poll() ?: break) {
                is DashEvent.Jump -> { jumped = true; Sfx.play("jp_push_${(1..6).random()}", 0.75f, 1f); paper(0.35f) }
                DashEvent.Land -> Sfx.play("jp_land_${(1..6).random()}", 0.45f, 1.08f)
                is DashEvent.Star -> { stars = e.stars; popAt++; Sfx.play("jp_star_${(1..5).random()}", 0.7f, RISE[(e.run - 1).coerceIn(0, 5)]) }
                is DashEvent.Hit -> { left = e.left; paper(1f); Sfx.play("bv_pages", 0.8f, 1.1f); Haptics.tap(context) }
                DashEvent.Over -> { over = true; GameMusic.stop() }
            }
        }
    }
    LaunchedEffect(act) { if (act == Act.BIRTH) { delay(1500); for (k in 0..2) { Sfx.play("gt_mini_cut${if (k == 0) "" else "_${k + 1}"}", 0.6f, 1.05f); delay(420) }; delay(150); paper(0.5f); delay(450); paper(0.6f); delay(500); Sfx.play("bv_pages", 0.9f, 0.9f); delay(1900); Sfx.play("jp_land_1", 0.6f, 1f) } }
    LaunchedEffect(over) { if (over) { delay(1500); if (over && result == null) finish() } }
    LaunchedEffect(popAt) { if (popAt > 0) { pop.snapTo(1.3f); pop.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 380f)) } }

    Box(Modifier.bleed().fillMaxSize()) {
        AndroidView(factory = { view.also { it.onResume() } }, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().pointerInput(scene) {
            awaitEachGesture {
                val d = awaitFirstDown(); d.consume(); val w = size.width.toFloat(); val h = size.height.toFloat(); val x = d.position.x / w; val y = d.position.y / h
                fun onSheet(p: Offset) = scene.onTable(p.x / w, p.y / h)?.let { it[0] += sheet.w / 2f; it[1] += sheet.h / 2f; it }
                var eye = -1; var moved = false
                when (scene.act) {
                    Act.DASH -> scene.press(true)
                    Act.STROLL -> scene.touch(x, y) { her -> if (her) { paper(0.7f); Haptics.tap(context) } }
                    Act.SHEET -> onSheet(d.position)?.let { eye = scene.eyeNear(it[0], it[1]) }
                    else -> {}
                }
                while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == d.id } ?: break; c.consume(); if (!c.pressed) break
                    if ((c.position - d.position).getDistance() > viewConfiguration.touchSlop) moved = true
                    if (eye >= 0 && moved) onSheet(c.position)?.let { scene.moveEye(eye, it[0], it[1]) } }
                if (scene.act == Act.DASH) scene.press(false)
                if (scene.act == Act.SHEET) { if (eye >= 0) { if (moved) Sfx.play("jp_land_2", 0.4f, 1.3f) } else if (!moved) onSheet(d.position)?.let { scene.choose(it[0], it[1]) { ok -> if (ok) paper(0.6f) } } }
            }
        })
        val veil by animateFloatAsState(if (shown) 0f else 1f, tween(420), label = "veil")
        if (veil > 0.01f) Box(Modifier.fillMaxSize().graphicsLayer { alpha = veil }.background(Brush.verticalGradient(WOOD)))
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight; val unit = (minOf(maxWidth, maxHeight) / 400.dp).coerceIn(0.8f, 1.7f)
        // (petit téléphone ou tablette debout : un bouton plus petit et plus bas, qui ne couvre ni la feuille ni les pieds)
        val tight = !land && maxHeight < maxWidth * 1.85f; val big = if (tight) minOf(maxWidth * 0.2f, maxHeight * 0.105f) else 96.dp * unit
        val spot = if (land) Modifier.align(Alignment.CenterEnd).padding(end = 26.dp * unit) else Modifier.align(Alignment.BottomCenter).padding(bottom = if (tight) 8.dp else 26.dp * unit)
        val enter = fadeIn() + scaleIn(spring(dampingRatio = 0.5f, stiffness = 300f))
        AnimatedVisibility(shown && act == Act.SHEET, spot, enter = enter, exit = fadeOut()) { SnipButton(big) { Haptics.success(context); scene.wake() } }
        AnimatedVisibility(act == Act.STROLL && !racing, spot, enter = enter, exit = fadeOut()) {
            PlayButton(big) { start() }
        }
        val best = HighScores.version.value.let { HighScores.best(HighScores.Games.ALIVE) }
        AnimatedVisibility(act == Act.STROLL && !racing && best > 0, Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 10.dp), enter = fadeIn(), exit = fadeOut()) {
            GlassChip(Modifier, 42.dp * unit) { Canvas(Modifier.size(22.dp * unit)) { quizStar(center, size.minDimension * 0.48f, true) }; QuizText(stringResource(R.string.best, best), maxSp = 18f * unit) }
        }
        if (racing && result == null) {
            val h = 46.dp * unit
            Row(Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassChip(Modifier, h * 0.84f) { for (i in 0 until Dash.LIVES) Canvas(Modifier.size(h * 0.42f)) { scrap(i < left) } }
                GlassChip(Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }, h * 1.05f) { Canvas(Modifier.size(h * 0.56f)) { quizStar(center, size.minDimension * 0.48f, true) }; QuizText("$stars", maxSp = 26f * unit, color = QuizInk) }
            }
            if (!jumped && !over && act == Act.DASH) TapHint(Modifier.align(Alignment.BottomCenter).padding(bottom = 30.dp * unit), 92.dp * unit)
        }
        BackButton(onBack = { if (!racing) onBack() else if (over) quit() else pause.show() }, modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp))
    }
    result?.let { r -> ToyEnd(stringResource(if (r.record) R.string.champion else R.string.end_well_done), earned, r.record, onBack = { quit() }, onReplay = { start() }, onOpenReward = onOpenReward) { m, u -> ToyBoard(r, "", m, u) } }
    GamePauseMenu(pause, Color(0xFF6B4632), onRestart = { start() }, onQuit = { quit() })
}

/** Les ciseaux : « donne-lui vie ». Le même gros bouton rond que « jouer ». */
@Composable
private fun SnipButton(side: Dp, onClick: () -> Unit) {
    val label = stringResource(R.string.alive_wake); val src = remember { MutableInteractionSource() }; val pressed by src.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.88f else 1f, spring(dampingRatio = 0.4f, stiffness = 500f), label = "snip")
    var t by remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) { val t0 = withFrameNanos { it }; while (true) t = (withFrameNanos { it } - t0) / 1e9f }
    Box(
        Modifier.graphicsLayer { val s = press * (1f + 0.045f * sin(t * 4.1f)); scaleX = s; scaleY = s }.size(side).shadow(10.dp, CircleShape, clip = false).clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color(0xFFFFC06B), Color(0xFFF07B3F)))).border(side * 0.05f, Color.White, CircleShape)
            .clickable(src, null, role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) { Canvas(Modifier.size(side * 0.58f)) { scissors(14f + 12f * abs(sin(t * 3.2f))) } }
}

/** Des ciseaux ouverts de [open] degrés de chaque côté, la pointe en haut. */
private fun DrawScope.scissors(open: Float) {
    val w = size.width; val o = Offset(w * 0.5f, w * 0.56f)
    for (s in intArrayOf(-1, 1)) rotate(s * open, o) {
        drawPath(Path().apply { moveTo(o.x - s * w * 0.055f, o.y); lineTo(o.x + s * w * 0.065f, o.y + w * 0.03f); lineTo(o.x + s * w * 0.055f, w * 0.10f); quadraticTo(o.x - s * w * 0.01f, w * 0.0f, o.x - s * w * 0.055f, w * 0.14f); close() }, Color.White)
        drawLine(Color.White, o, Offset(o.x - s * w * 0.02f, o.y + w * 0.17f), w * 0.09f, StrokeCap.Round)
        drawCircle(Color.White, w * 0.115f, Offset(o.x - s * w * 0.03f, o.y + w * 0.28f), style = Stroke(w * 0.075f))
    }
    drawCircle(Color(0xFFF07B3F), w * 0.032f, o)
}

/** Un petit bonhomme de papier : une maladresse encore permise, ou déjà faite (chiffonné, gris). */
private fun DrawScope.scrap(full: Boolean) {
    val w = size.width; val c = if (full) Color(0xFF3FA9E0) else Color(0xFFC9C3D6)
    for (s in intArrayOf(-1, 1)) { drawLine(c, Offset(w * (0.5f + s * 0.14f), w * 0.60f), Offset(w * (0.5f + s * 0.18f), w * 0.93f), w * 0.13f, StrokeCap.Round); drawLine(c, Offset(w * (0.5f + s * 0.25f), w * 0.44f), Offset(w * (0.5f + s * 0.42f), w * if (full) 0.26f else 0.62f), w * 0.11f, StrokeCap.Round) }
    drawCircle(c, w * 0.32f, Offset(w * 0.5f, w * 0.40f))
    for (s in intArrayOf(-1, 1)) { val e = Offset(w * (0.5f + s * 0.12f), w * 0.36f); if (full) { drawCircle(Color.White, w * 0.095f, e); drawCircle(QuizInk, w * 0.045f, e) } else drawLine(Color.White, e - Offset(w * 0.06f, 0f), e + Offset(w * 0.06f, 0f), w * 0.05f, StrokeCap.Round) }
}

/** Le petit bonhomme sur le bouton de l'atelier : il marche. */
internal fun DrawScope.aliveIcon(ink: Color) {
    val w = size.width; val t = w * 0.085f
    for ((x, y) in listOf(0.26f to 0.95f, 0.76f to 0.86f)) drawLine(ink, Offset(w * 0.5f, w * 0.58f), Offset(w * x, w * y), t, StrokeCap.Round)
    drawLine(ink, Offset(w * 0.28f, w * 0.46f), Offset(w * 0.06f, w * 0.30f), t, StrokeCap.Round); drawLine(ink, Offset(w * 0.72f, w * 0.46f), Offset(w * 0.95f, w * 0.52f), t, StrokeCap.Round)
    drawCircle(Color(0xFFFFB84D), w * 0.30f, Offset(w * 0.5f, w * 0.38f)); drawCircle(ink, w * 0.30f, Offset(w * 0.5f, w * 0.38f), style = Stroke(t * 0.8f))
    for (s in intArrayOf(-1, 1)) { val e = Offset(w * (0.52f + s * 0.11f), w * 0.34f); drawCircle(Color.White, w * 0.085f, e); drawCircle(ink, w * 0.045f, e + Offset(w * 0.015f, 0f)) }
}

/** Un doigt qui tape : « touche, elle saute ». */
@Composable
private fun TapHint(modifier: Modifier, side: Dp) {
    var t by remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) { val t0 = withFrameNanos { it }; while (true) t = (withFrameNanos { it } - t0) / 1e9f }
    Canvas(modifier.widthIn(max = side * 1.4f).size(side * 1.4f, side)) {
        val k = (t * 1.1f) % 1f; val down = if (k < 0.18f) k / 0.18f else (1f - (k - 0.18f) / 0.4f).coerceAtLeast(0f); val tip = Offset(size.width * 0.42f, size.height * (0.12f + 0.12f * down))
        if (k in 0.16f..0.75f) { val q = (k - 0.16f) / 0.59f; drawCircle(Color.White.copy(alpha = 0.8f * (1f - q)), min(size.width, size.height) * (0.10f + 0.22f * q), Offset(size.width * 0.42f, size.height * 0.26f), style = Stroke(3.dp.toPx())) }
        hand(tip, size.height * 0.62f)
    }
}
