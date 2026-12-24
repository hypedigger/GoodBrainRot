package com.goodbrainrot.app.ui.party

import android.Manifest
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.BrainRotSfx
import com.goodbrainrot.app.audio.Instruments
import com.goodbrainrot.app.audio.MenuSfx
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.DarkEdges
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.unbleed
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.safeDrawing
import com.goodbrainrot.app.ui.KeepFullFrameRate
import com.goodbrainrot.app.ui.LearnInstrument
import com.goodbrainrot.app.ui.PaperTitle
import com.goodbrainrot.app.ui.QuizInk
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.learnMidiToFreq
import com.goodbrainrot.app.ui.learnSongs
import com.goodbrainrot.app.ui.mascot.Costume
import com.goodbrainrot.app.ui.mascot.MascotLines
import com.goodbrainrot.app.ui.mascot.rememberMascot
import com.goodbrainrot.app.ui.mascot.sayWhenQuiet
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.clay.ToySurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.sin

/** Souffler avec le micro : jamais demandé, accepté, ou « avec le doigt ». */
private const val FINGER = "party_finger"

/**
 * L'anniversaire. La mascotte apporte le gâteau ; on souffle vraiment sur le téléphone, ou l'on passe le doigt sur les
 * flammes. Le micro n'est demandé qu'ici, après une phrase pour les parents, et tout marche aussi sans lui.
 */
@Composable
fun PartyScreen(onBack: () -> Unit) {
    val context = LocalContext.current; val owner = LocalLifecycleOwner.current
    val breath = remember { Breath(context.applicationContext) }
    val real = remember { Birthday.today() }
    val m = rememberMascot()
    val scene = remember { m.costume = Costume.PARTY; PartyScene(m, Birthday.candles()) }
    var asking by remember { mutableStateOf(!breath.allowed && !Settings.babyMode.value && !ChildData.flag(FINGER)) }
    var mic by remember { mutableStateOf(breath.allowed && !ChildData.flag(FINGER)) }
    var hearing by remember { mutableStateOf(false) }           // le micro écoute vraiment
    var ready by remember { mutableStateOf(false) }
    var round by remember { mutableIntStateOf(0) }              // gâteaux soufflés
    var out by remember { mutableStateOf(false) }
    var puffed by remember { mutableIntStateOf(0) }
    KeepFullFrameRate()

    fun choose(on: Boolean) { mic = on; asking = false; ChildData.put(FINGER to (if (on) null else "1")) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { choose(it) }

    // le micro n'écoute que devant des bougies allumées, écran au premier plan
    var front by remember { mutableStateOf(true) }
    DisposableEffect(owner) {
        val watch = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) front = true else if (e == Lifecycle.Event.ON_PAUSE) front = false }
        owner.lifecycle.addObserver(watch); onDispose { owner.lifecycle.removeObserver(watch) }
    }
    val listen = mic && ready && !out && front && !asking
    DisposableEffect(listen) {
        hearing = listen && breath.start { scene.breath = it }
        if (listen && !hearing) mic = false
        onDispose { breath.stop(); scene.breath = 0f; hearing = false }
    }

    // ce qui arrive dans la scène
    val main = remember { Handler(Looper.getMainLooper()) }
    DisposableEffect(scene) {
        scene.onEvent = { e -> main.post {
            when (e) {
                PartyScene.Event.SET_DOWN -> { Sfx.play("vv_land", 0.5f, 0.9f); Haptics.tap(context) }
                PartyScene.Event.READY -> ready = true
                PartyScene.Event.OUT -> { SoundEngine.playBubblePopRising(puffed * 2); puffed++; Haptics.tap(context) }
                PartyScene.Event.ALL_OUT -> { out = true; round++; puffed = 0; SoundEngine.playFanfare(); Haptics.success(context) }
                PartyScene.Event.LIT -> SoundEngine.playMagic()
                PartyScene.Event.POP -> MenuSfx.tap("home")
                PartyScene.Event.GIFT -> SoundEngine.playVvCoin()
                PartyScene.Event.TICKLE -> if (!Tts.isSpeaking) BrainRotSfx.squeeze(1)
            }
        } }
        onDispose { scene.onEvent = {}; main.removeCallbacksAndMessages(null) }
    }
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { Instruments.piano.preload(context) } }
    LaunchedEffect(asking) { if (!asking) { m.enter(); scene.open = true } else scene.open = false }
    LaunchedEffect(asking) { if (!asking && !ready) { delay(1200); m.sayWhenQuiet(context, if (real) MascotLines.PARTY_DAY else MascotLines.PARTY_TRY, 6000L) } }
    LaunchedEffect(ready, out) {
        if (!ready || out) return@LaunchedEffect
        delay(500); m.sayWhenQuiet(context, if (mic) MascotLines.PARTY_BLOW else MascotLines.PARTY_FINGER, 6000L)
    }
    // toutes les bougies éteintes : la chanson, et la mascotte danse sur chaque note
    LaunchedEffect(round, out) {
        if (!out) return@LaunchedEffect
        delay(1500); m.sayWhenQuiet(context, MascotLines.PARTY_OUT, 1500L)
        delay(300); while (Tts.isSpeaking) delay(100)
        delay(250); scene.shower(18f)
        val song = learnSongs(LearnInstrument.PIANO).first { it.id == "birthday" }
        for (i in 0 until song.size) {
            val f = learnMidiToFreq(song.notes[i]); if (!Instruments.piano.play(f)) SoundEngine.playToyPiano(f)
            m.dance(((song.notes[i] - 55) / 17f).coerceIn(0f, 1f), 0.8f); delay(song.noteMs(i))
        }
    }

    DarkEdges()
    BoxWithConstraints(Modifier.bleed().fillMaxSize().background(Color(0xFFE9A6B8))) {
        // debout, le bouton passe sous le gâteau ; couché, à côté : la scène lui laisse sa place
        val safe = WindowInsets.safeDrawing.asPaddingValues(); val land = maxWidth > maxHeight; val big = minOf(maxWidth, maxHeight) >= 600.dp
        scene.free((safe.calculateTopPadding() + (if (land) 6.dp else 30.dp)) / maxHeight, (safe.calculateBottomPadding() + (if (land) 8.dp else if (big) 102.dp else 88.dp)) / maxHeight)
        ToySurface(scene, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().pointerInput(scene) {
            awaitEachGesture {
                val d = awaitFirstDown(); scene.swipe(d.position.x / size.width, d.position.y / size.height, true)
                while (true) {
                    val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break
                    if (!c.pressed) break
                    scene.swipe(c.position.x / size.width, c.position.y / size.height, false)
                }
                scene.release()
            }
        })
        Box(Modifier.fillMaxSize().unbleed()) {
        PartyUi(real, out, ready && !out && !asking, hearing, mic, { scene.breath }, onMic = { if (mic) choose(false) else if (breath.allowed) choose(true) else asking = true }, onRelight = { scene.relight(); out = false })
        AnimatedVisibility(asking, Modifier.align(Alignment.Center), enter = fadeIn(), exit = fadeOut()) { MicCard(onYes = { ask.launch(Manifest.permission.RECORD_AUDIO) }, onNo = { choose(false) }) }
        BackButton(onBack = onBack, modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp))
        }
    }
}

@Composable
private fun BoxScope.PartyUi(real: Boolean, out: Boolean, blowing: Boolean, hearing: Boolean, mic: Boolean, level: () -> Float, onMic: () -> Unit, onRelight: () -> Unit) {
    BoxWithConstraints(Modifier.matchParentSize()) {
        val land = maxWidth > maxHeight; val big = minOf(maxWidth, maxHeight) >= 600.dp
        // le titre, en papier découpé, une fois les bougies éteintes
        AnimatedVisibility(out, Modifier.align(Alignment.TopCenter), enter = fadeIn(), exit = fadeOut()) {
            val title = stringResource(if (real) R.string.party_title else R.string.quiz_end_three_stars); val cut = title.trimEnd('!', '\u00A0', ' ').lastIndexOf(' ')
            if (land || cut < 0) PaperTitle(title, Modifier.padding(horizontal = 66.dp).padding(top = 4.dp).fillMaxWidth().height(if (big) 92.dp else 58.dp))
            else Column(Modifier.padding(top = 46.dp).padding(horizontal = 12.dp)) { PaperTitle(title.substring(0, cut), Modifier.fillMaxWidth().height(if (big) 96.dp else 62.dp)); PaperTitle(title.substring(cut + 1), Modifier.fillMaxWidth().height(if (big) 96.dp else 62.dp)) }
        }
        val pad = if (land && !big) 8.dp else 22.dp
        AnimatedVisibility(blowing, Modifier.align(if (land) Alignment.BottomEnd else Alignment.BottomCenter).padding(bottom = pad, end = if (land) 16.dp else 0.dp), enter = fadeIn() + scaleIn(spring(0.6f, 300f)), exit = fadeOut()) {
            val time = remember { mutableFloatStateOf(0f) }
            LaunchedEffect(Unit) { val t0 = withFrameNanos { it }; while (true) withFrameNanos { time.floatValue = (it - t0) / 1e9f } }
            Row(Modifier.menuGlass(26.dp).height(if (big) 64.dp else 52.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Canvas(Modifier.size(if (big) 48.dp else 38.dp)) { if (mic) wind(QuizInk, time.floatValue) else finger(QuizInk, time.floatValue) }
                QuizText(stringResource(if (mic) R.string.party_hint_blow else R.string.party_hint_finger), maxSp = if (big) 24f else 19f, minSp = 9f, modifier = Modifier.weight(1f, fill = false))
            }
        }
        AnimatedVisibility(out, Modifier.align(if (land) Alignment.BottomEnd else Alignment.BottomCenter).padding(bottom = pad, end = if (land) 16.dp else 0.dp), enter = fadeIn() + scaleIn(spring(0.55f, 300f)), exit = fadeOut()) {
            Row(
                Modifier.height(if (big) 68.dp else 56.dp).quizPaper(9, 24.dp, color = Color(0xFF3FB673), lift = 4.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onRelight).padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Canvas(Modifier.size(if (big) 34.dp else 28.dp)) { candle() }
                QuizText(stringResource(R.string.party_relight), maxSp = if (big) 26f else 21f, color = Color.White, modifier = Modifier.widthIn(max = 230.dp))
            }
        }
        // le micro : allumé ou non, avec la force du souffle autour
        val label = stringResource(if (mic) R.string.party_mic_on else R.string.party_mic_off); val ring = remember { mutableFloatStateOf(0f) }
        if (hearing) LaunchedEffect(Unit) { while (true) withFrameNanos { ring.floatValue = level() } }
        Box(
            Modifier.align(Alignment.TopEnd).clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onMic).semantics { contentDescription = label }.size(60.dp).padding(10.dp).menuGlass(14.dp), contentAlignment = Alignment.Center
        ) { Canvas(Modifier.size(24.dp)) { val r = if (hearing) ring.floatValue else 0f; if (r > 0.02f) drawCircle(Color(0x6658B4FF), size.width * (0.45f + 0.35f * r)); microphone(if (mic) QuizInk else Color(0xFF9A92A6), mic) } }
    }
}

/** Un mot pour les parents, avant que le téléphone ne demande l'accès au micro. */
@Composable
private fun MicCard(onYes: () -> Unit, onNo: () -> Unit) {
    Column(
        Modifier.padding(horizontal = 18.dp, vertical = 8.dp).widthIn(max = 440.dp).quizPaper(31, 26.dp).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Canvas(Modifier.size(30.dp)) { microphone(QuizInk, true) }; QuizText(stringResource(R.string.party_mic_title), maxSp = 21f) }
        Text(stringResource(R.string.party_mic_text), fontSize = 15.sp, lineHeight = 20.sp, color = QuizInk, textAlign = TextAlign.Center)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            @Composable fun pill(text: String, back: Color, ink: Color, seed: Int, m: Modifier, onClick: () -> Unit) = Box(m.quizPaper(seed, 20.dp, color = back, lift = 3.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick).heightIn(min = 54.dp).padding(horizontal = 10.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
                QuizText(text, maxSp = 17f, maxLines = 2, color = ink, weight = FontWeight.Bold) }
            pill(stringResource(R.string.party_mic_no), Color(0xFFF1EAF5), QuizInk, 5, Modifier.weight(0.44f), onNo)
            pill(stringResource(R.string.party_mic_yes), Color(0xFF3FB673), Color.White, 6, Modifier.weight(0.56f), onYes)
        }
    }
}

// ------------------------------------------------------------------------------------------ petits dessins
internal fun DrawScope.microphone(ink: Color, on: Boolean) {
    val w = size.width; val s = Stroke(w * 0.10f, cap = StrokeCap.Round)
    drawRoundRect(ink, Offset(w * 0.34f, w * 0.04f), Size(w * 0.32f, w * 0.54f), CornerRadius(w * 0.16f))
    drawArc(ink, 0f, 180f, false, Offset(w * 0.20f, w * 0.18f), Size(w * 0.60f, w * 0.56f), style = s)
    drawLine(ink, Offset(w * 0.5f, w * 0.76f), Offset(w * 0.5f, w * 0.94f), w * 0.10f, StrokeCap.Round); drawLine(ink, Offset(w * 0.32f, w * 0.95f), Offset(w * 0.68f, w * 0.95f), w * 0.10f, StrokeCap.Round)
    if (!on) { drawLine(Color.White, Offset(w * 0.12f, w * 0.14f), Offset(w * 0.92f, w * 0.90f), w * 0.22f, StrokeCap.Round); drawLine(Color(0xFFE0526E), Offset(w * 0.12f, w * 0.14f), Offset(w * 0.92f, w * 0.90f), w * 0.10f, StrokeCap.Round) }
}
/** Trois filets d'air qui filent vers une flamme couchée. */
private fun DrawScope.wind(ink: Color, t: Float) {
    val w = size.width; val s = Stroke(w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    for (k in 0..2) { val y = w * (0.28f + 0.22f * k); val d = w * 0.05f * sin(t * 6f - k); val e = w * (if (k == 1) 0.62f else 0.50f)
        drawPath(Path().apply { moveTo(w * 0.04f + d, y); cubicTo(w * 0.2f + d, y - w * 0.08f, w * 0.34f + d, y + w * 0.08f, e + d, y) }, ink, style = s) }
    flame(Offset(w * 0.80f, w * 0.62f), w * 0.30f, 38f + 8f * sin(t * 9f))
}
/** Un doigt qui passe sur une flamme. */
private fun DrawScope.finger(ink: Color, t: Float) {
    val w = size.width; val x = w * (0.40f + 0.22f * sin(t * 2.6f))
    flame(Offset(w * 0.5f, w * 0.52f), w * 0.34f, 20f * sin(t * 2.6f + 1.2f))
    val s = Stroke(w * 0.07f, join = StrokeJoin.Round, cap = StrokeCap.Round)
    val hand = Path().apply { moveTo(x, w * 0.98f); lineTo(x, w * 0.52f); quadraticTo(x + w * 0.075f, w * 0.40f, x + w * 0.15f, w * 0.52f); lineTo(x + w * 0.15f, w * 0.72f); quadraticTo(x + w * 0.40f, w * 0.70f, x + w * 0.38f, w * 0.98f); close() }
    drawPath(hand, Color(0xFFFFE3D0)); drawPath(hand, ink, style = s)
}
private fun DrawScope.flame(foot: Offset, h: Float, lean: Float) = drawContext.canvas.run {
    save(); translate(foot.x, foot.y); rotate(lean)
    fun drop(k: Float, c: Color) = drawPath(Path().apply { moveTo(0f, -h * k); cubicTo(h * 0.18f * k, -h * 0.62f * k, h * 0.36f * k, -h * 0.42f * k, h * 0.27f * k, -h * 0.13f * k); cubicTo(h * 0.18f * k, h * 0.06f * k, -h * 0.18f * k, h * 0.06f * k, -h * 0.27f * k, -h * 0.13f * k); cubicTo(-h * 0.36f * k, -h * 0.42f * k, -h * 0.16f * k, -h * 0.6f * k, 0f, -h * k); close() }, c)
    drop(1f, Color(0xFFFF9A2E)); drop(0.62f, Color(0xFFFFE27A)); restore()
}
internal fun DrawScope.candle() {
    val w = size.width; flame(Offset(w * 0.5f, w * 0.46f), w * 0.46f, 0f)
    drawLine(Color(0xFF5B3A2E), Offset(w * 0.5f, w * 0.44f), Offset(w * 0.5f, w * 0.56f), w * 0.05f, StrokeCap.Round)
    drawRoundRect(Color.White, Offset(w * 0.37f, w * 0.54f), Size(w * 0.26f, w * 0.44f), CornerRadius(w * 0.06f))
    for (k in 0..1) drawLine(Color(0xFFFF6B8B), Offset(w * 0.40f, w * (0.70f + 0.17f * k)), Offset(w * 0.60f, w * (0.62f + 0.17f * k)), w * 0.06f, StrokeCap.Round)
}
