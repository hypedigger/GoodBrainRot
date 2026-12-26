package com.goodbrainrot.app.ui.pinball

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.AgeBand
import com.goodbrainrot.app.data.HighScores
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.DarkEdges
import com.goodbrainrot.app.ui.GamePauseMenu
import com.goodbrainrot.app.ui.KeepFullFrameRate
import com.goodbrainrot.app.ui.QuizInk
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.jump.hand
import com.goodbrainrot.app.ui.rememberGamePause
import com.goodbrainrot.app.ui.toybox.GlassChip
import com.goodbrainrot.app.ui.toybox.PlayButton
import com.goodbrainrot.app.ui.toybox.ToyBoard
import com.goodbrainrot.app.ui.toybox.ToyCache
import com.goodbrainrot.app.ui.toybox.ToyEnd
import com.goodbrainrot.app.ui.toybox.ToyRenderer
import com.goodbrainrot.app.ui.toybox.ToyScores
import com.goodbrainrot.app.ui.toybox.ToyStage
import com.goodbrainrot.app.ui.toybox.ToyTitle
import kotlinx.coroutines.delay
import kotlin.random.Random

private val Room = listOf(Color(0xFF1A1830), Color(0xFF33284A), Color(0xFF4A3248))

/** Le flipper de la maison : l'accueil, la partie, les records. [onBack] ramène à la salle de jeux. */
@Composable
fun PinballScreen(onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current
    val theme = PinTheme.LAGOON
    val rules = remember { when (Profiles.current().age) { AgeBand.AGE_3_4 -> PinRules.SMALL; AgeBand.AGE_7_PLUS -> PinRules.BIG; else -> PinRules.MIDDLE } }
    val scene = remember { PinScene(theme, rules) }
    val renderer = remember { ToyRenderer(scene, ToyCache.of(context, "pin_" + theme.key)) }
    val board = HighScores.Games.PINBALL + theme.key
    var playing by remember { mutableStateOf(false) }; var over by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<ToyScores?>(null) }; var earned by remember { mutableIntStateOf(0) }
    var score by remember { mutableIntStateOf(0) }; var left by remember { mutableIntStateOf(rules.balls) }; var mult by remember { mutableIntStateOf(1) }
    var waiting by remember { mutableStateOf(true) }; var touched by remember { mutableStateOf(false) }
    val pop = remember { Animatable(1f) }

    DarkEdges(); KeepFullFrameRate(playing || over)
    DisposableEffect(Unit) { Sfx.prefer("hs_pin", "mb_roll_wood", "bt_bubble"); SoundEngine.warmJingles(); onDispose { } }

    fun lift() { scene.leftDown = false; scene.rightDown = false; scene.pullDown = false }
    fun begin(again: Boolean) { lift(); result = null; over = false; score = 0; left = rules.balls; mult = 1; if (again) scene.again(); scene.playing = true; playing = true }
    fun finish() { val s = scene.score; val r = ToyScores.of(board, s); val c = Rewards.pinball(s); Settings.addCoins(c); earned = c; result = r }
    fun menu() { if (over && result == null) finish(); lift(); playing = false; over = false; result = null; touched = false; scene.playing = false; scene.again() }
    BackHandler(enabled = over) { menu() }
    val pause = rememberGamePause(playing)
    LaunchedEffect(pause.open) { lift(); renderer.frozen = pause.open }

    LaunchedEffect(scene) {
        val sound = PinSound()
        try {
            while (true) {
                withFrameNanos { }
                if (playing) { score = scene.score; left = scene.left; mult = scene.multiplier; waiting = scene.waiting }
                while (true) {
                    val e = scene.heard.poll() ?: break; sound.tell(e)
                    when (e) {
                        is PinEvent.Flip -> { touched = true; Haptics.tap(context) }
                        PinEvent.Swallow, PinEvent.Wake, is PinEvent.Multiplier -> { Haptics.success(context); pop.snapTo(1.25f) }
                        PinEvent.Over -> { playing = false; over = true }
                        else -> {}
                    }
                }
                sound.roll(if (playing && !pause.open) scene.rolling else 0f)
            }
        } finally { sound.stop() }
    }
    LaunchedEffect(mult, pop.value > 1.2f) { pop.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 380f)) }
    LaunchedEffect(over) { if (over) { delay(1100); if (over) finish() } }

    val ready = ToyStage(renderer, Room, onFail = onBack) { _, _, _ -> }

    // chaque moitié de l'écran est un bouton ; deux doigts jouent les deux batteurs à la fois
    if (playing) Box(Modifier.bleed().fillMaxSize().pointerInput(scene) {
        awaitEachGesture {
            try {
                do {
                    val e = awaitPointerEvent(); var a = false; var b = false
                    for (c in e.changes) if (c.pressed) { if (c.position.x < size.width / 2f) a = true else b = true }
                    scene.leftDown = a; scene.rightDown = b; scene.pullDown = a || b
                } while (e.changes.any { it.pressed })
            } finally { lift() }
        }
    })

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight; val unit = (minOf(maxWidth, maxHeight) / 400.dp).coerceIn(0.8f, 1.7f); val h = 44.dp * unit
        scene.top = if (land) 0.02f else ((h * 1.12f + 14.dp) / maxHeight).coerceAtMost(0.16f)
        if (!playing && !over) {
            if (ready) Menu(board, land, unit) { begin(false) }
            BackButton(onBack = onBack, modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp))
        } else if (result == null) {
            BackButton(onBack = { if (playing) pause.show() else menu() }, modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp))
            // couché, la table tient le milieu : le score se range à gauche, les billes à droite
            GlassChip(Modifier.align(if (land) Alignment.TopStart else Alignment.TopCenter).padding(top = if (land) 64.dp else 7.dp, start = if (land) 10.dp else 0.dp), h) { QuizText("$score", maxSp = 25f * unit, color = QuizInk) }
            Column(Modifier.align(Alignment.TopEnd).padding(top = 7.dp, end = 10.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                GlassChip(Modifier, h * 0.84f) { for (i in 0 until rules.balls) Canvas(Modifier.size(h * 0.34f)) { ball(i < left) } }
                if (mult > 1) GlassChip(Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }, h * 0.84f) { QuizText("× $mult", maxSp = 20f * unit, color = Color(0xFFD96A00)) }
            }
            if (playing && waiting && !touched) Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp * unit).fillMaxWidth(if (land) 0.8f else 0.94f), horizontalArrangement = Arrangement.SpaceBetween) { Press(0f, unit); Press(0.5f, unit) }
        }
    }
    result?.let { r -> ToyEnd(stringResource(if (r.record) R.string.champion else R.string.end_well_done), earned, r.record, onBack = { menu() }, onReplay = { begin(true) }, onOpenReward = onOpenReward) { m, u -> ToyBoard(r, "", m, u) } }
    GamePauseMenu(pause, Color(0xFF3B3560), onRestart = { begin(true) }, onQuit = { menu() })
}

@Composable
private fun Menu(board: String, land: Boolean, unit: Float, onPlay: () -> Unit) = Box(Modifier.fillMaxSize()) {
    val best = remember { HighScores.best(board) }
    val controls: @Composable () -> Unit = {
        if (best > 0) GlassChip(Modifier, 44.dp * unit) { QuizText(stringResource(R.string.best, best), maxSp = 18f * unit) }
        PlayButton(96.dp * unit, onClick = onPlay)
    }
    ToyTitle(stringResource(R.string.house_w_pinball), Color(0xFF2B2550), 38f * unit, if (land) Modifier.align(Alignment.CenterStart).padding(start = 20.dp).fillMaxWidth(0.25f) else Modifier.align(Alignment.TopCenter).padding(top = 58.dp, start = 20.dp, end = 20.dp).fillMaxWidth())
    Column(if (land) Modifier.align(Alignment.CenterEnd).padding(end = 20.dp).fillMaxWidth(0.25f) else Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) { controls() }
}

/** Un doigt qui appuie, d'un côté puis de l'autre. */
@Composable
private fun Press(phase: Float, unit: Float) {
    var t by remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) { val t0 = withFrameNanos { it }; while (true) t = (withFrameNanos { it } - t0) / 1e9f }
    Canvas(Modifier.size(84.dp * unit)) {
        val k = ((t * 0.8f + phase) % 1f); val down = if (k < 0.35f) 1f else 0f; val tip = Offset(size.width * 0.42f, size.height * (0.30f - 0.05f * down))
        if (down > 0f) drawCircle(Color.White.copy(alpha = 0.55f * (1f - k / 0.35f)), size.width * (0.16f + 0.6f * k), tip)
        hand(tip, size.height * 0.62f)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.ball(full: Boolean) {
    val r = size.minDimension * 0.46f
    if (full) drawCircle(Brush.radialGradient(listOf(Color(0xFFE4E6F0), Color(0xFF7C7F94), Color(0xFF4A4C60)), center - Offset(r * 0.35f, r * 0.4f), r * 1.7f), r) else drawCircle(Color(0x44504A70), r * 0.8f)
}

/** Les sons de la table : tous déjà validés pour la maison, ou déjà dans l'appli. */
private class PinSound {
    private var stream = 0; private var bell = 0
    private fun near(k: Float) = k * (0.96f + 0.08f * Random.nextFloat())
    fun tell(e: PinEvent) { when (e) {
        is PinEvent.Flip -> Sfx.play("hs_pin_flipper", 0.55f, near(1f))
        is PinEvent.Launch -> Sfx.play("hs_pin_plunger", 0.75f, near(1f))
        is PinEvent.Knock -> Sfx.play("rl_wood_${1 + Random.nextInt(3)}", (e.speed / 34f).coerceIn(0.05f, 0.35f), near(1.3f))
        is PinEvent.Bumper -> Sfx.play("hs_pin_bumper", 0.60f, 0.92f + 0.10f * e.id)
        is PinEvent.Sling -> Sfx.play("hs_pin_bumper", 0.38f, near(1.25f))
        is PinEvent.Target -> { Sfx.play("hs_pin_target", 0.60f, near(1f)); SoundEngine.playXylo(NOTES[(e.lit - 1).coerceIn(0, 4)], 300, 0.30f) }
        PinEvent.Bowl -> Sfx.play("hs_pin_target", 0.35f, 0.75f)
        PinEvent.Open -> SoundEngine.playMagic()
        is PinEvent.Lane -> Sfx.play("bt_bubble", 0.6f, near(1.1f))
        is PinEvent.Multiplier -> Sfx.play("hs_pin_bell", 0.55f)
        PinEvent.Swallow -> { Sfx.play("bt_bubble", 0.9f, 0.7f); Sfx.play("hs_pin_bell_2", 0.55f) }
        is PinEvent.Pearl -> { Sfx.play("hs_pin_plunger", 0.45f, 1.2f); SoundEngine.playXylo(NOTES[e.n.coerceIn(0, 4)], 420, 0.34f) }
        is PinEvent.Jackpot -> Sfx.play("hs_pin_bell", 0.7f)
        is PinEvent.Behind -> { bell++; Sfx.play(if (bell % 2 == 0) "hs_pin_bell" else "hs_pin_bell_2", 0.45f, 1f + 0.08f * e.n) }
        PinEvent.Wake -> { SoundEngine.playSplash(); SoundEngine.playMagic() }
        is PinEvent.Rescue -> Sfx.play("bt_bubble", 0.9f, 0.85f)
        PinEvent.Saved -> Sfx.play("bt_bubble", 0.7f, 1f)
        is PinEvent.Lost -> Sfx.play("hs_pin_ball_out", 0.65f)
        PinEvent.Over -> {}
    } }
    /** Le roulement de la bille : plus fort et plus aigu quand elle va vite. */
    fun roll(speed: Float) {
        if (speed < 0.6f) { stop(); return }
        if (stream == 0) stream = Sfx.loop("mb_roll_wood", 0f, 1f)
        Sfx.setStreamRate(stream, 0.75f + 0.022f * speed); Sfx.setStreamVolume(stream, (0.012f * speed).coerceAtMost(0.26f))
    }
    fun stop() { Sfx.stopStream(stream); stream = 0 }
    private companion object { val NOTES = doubleArrayOf(523.25, 587.33, 659.25, 783.99, 1046.5) }
}
