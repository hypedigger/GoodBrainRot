package com.goodbrainrot.app.ui.pinball

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.runtime.key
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

/** Le flipper de la maison : trois tables au choix, chacune avec ses records. [onBack] ramène à la salle de jeux. */
@Composable
fun PinballScreen(onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current
    val kept = remember { context.getSharedPreferences("pinball", android.content.Context.MODE_PRIVATE) }
    var theme by remember { mutableStateOf(PinTheme.entries.firstOrNull { it.key == kept.getString("table", null) } ?: PinTheme.LAGOON) }
    // changer de table refait tout : le plan, les modèles, la vue 3D. L'ancienne est rendue avant que la suivante ne se prépare : jamais deux en mémoire
    var shown by remember { mutableStateOf<PinTheme?>(theme) }
    LaunchedEffect(theme) { if (shown != theme) { shown = null; repeat(3) { withFrameNanos { } }; shown = theme } }
    val now = shown
    if (now == null) Box(Modifier.bleed().fillMaxSize().background(Brush.verticalGradient(Room))) else key(now) { PinGame(now, { if (it != theme) { kept.edit().putString("table", it.key).apply(); theme = it } }, onBack, onOpenReward) }
}

@Composable
private fun PinGame(theme: PinTheme, onTheme: (PinTheme) -> Unit, onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current
    val rules = remember { when (Profiles.current().age) { AgeBand.AGE_3_4 -> PinRules.SMALL; AgeBand.AGE_7_PLUS -> PinRules.BIG; else -> PinRules.MIDDLE } }
    val scene = remember { PinScene(theme, rules) }
    val renderer = remember { ToyRenderer(scene, ToyCache.of(context, "pin_" + theme.key)) }
    DisposableEffect(renderer) { onDispose { renderer.close() } }
    val board = HighScores.Games.PINBALL + theme.key
    var playing by remember { mutableStateOf(false) }; var over by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<ToyScores?>(null) }; var earned by remember { mutableIntStateOf(0) }
    var score by remember { mutableIntStateOf(0) }; var left by remember { mutableIntStateOf(rules.balls) }; var mult by remember { mutableIntStateOf(1) }
    var waiting by remember { mutableStateOf(true) }; var touched by remember { mutableStateOf(false) }
    val pop = remember { Animatable(1f) }

    DarkEdges(); KeepFullFrameRate(playing || over)
    DisposableEffect(Unit) { Sfx.prefer("hs_pin", "mb_roll_wood", *when (theme) { PinTheme.LAGOON -> arrayOf("bt_bubble"); PinTheme.GREENHOUSE -> arrayOf("gt_leaf", "jp_shimmer"); PinTheme.WORKSHOP -> arrayOf("gz_tick") }); SoundEngine.warmJingles(); onDispose { } }

    fun lift() { scene.leftDown = false; scene.rightDown = false; scene.pullDown = false }
    fun begin(again: Boolean) { lift(); result = null; over = false; score = 0; left = rules.balls; mult = 1; if (again) scene.again(); scene.playing = true; playing = true }
    fun finish() { val s = scene.score; val r = ToyScores.of(board, s); val c = Rewards.pinball(s); Settings.addCoins(c); earned = c; result = r }
    fun menu() { if (over && result == null) finish(); lift(); playing = false; over = false; result = null; touched = false; scene.playing = false; scene.again() }
    BackHandler(enabled = over) { menu() }
    val pause = rememberGamePause(playing)
    LaunchedEffect(pause.open) { lift(); renderer.frozen = pause.open }

    LaunchedEffect(scene) {
        val sound = PinSound(theme)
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
            if (ready) Menu(theme, board, land, unit, onTheme) { begin(false) }
            BackButton(onBack = onBack, modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp))
        } else if (result == null) {
            BackButton(onBack = { if (playing) pause.show() else menu() }, modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp))
            // couché, la table tient le milieu : le score se range à gauche, les billes à droite
            GlassChip(Modifier.align(if (land) Alignment.TopStart else Alignment.TopCenter).padding(top = if (land) 64.dp else 7.dp, start = if (land) 10.dp else 0.dp), h) { androidx.compose.material3.Text("$score", color = QuizInk, fontSize = (25f * unit).sp, fontFamily = com.goodbrainrot.app.ui.QuizFont, fontWeight = androidx.compose.ui.text.font.FontWeight.Black, maxLines = 1) }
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
private fun Menu(theme: PinTheme, board: String, land: Boolean, unit: Float, onTheme: (PinTheme) -> Unit, onPlay: () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val best = remember { HighScores.best(board) }
    // couché, les trois tables à choisir tiennent à gauche du flipper, jamais dessus
    val gap = if (land) 6.dp else 10.dp * unit; val card = if (land) minOf(60.dp * unit, (maxWidth * 0.25f - gap * 2) / 3f) else 76.dp * unit
    val choice: @Composable () -> Unit = { Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) { for (t in PinTheme.entries) Picture(t, t == theme, card) { onTheme(t) } } }
    val controls: @Composable () -> Unit = {
        if (best > 0) GlassChip(Modifier, 44.dp * unit) { QuizText(stringResource(R.string.best, best), maxSp = 18f * unit) }
        PlayButton(96.dp * unit, onClick = onPlay)
    }
    Column(if (land) Modifier.align(Alignment.CenterStart).padding(start = 14.dp, bottom = 24.dp * unit).fillMaxWidth(0.26f) else Modifier.align(Alignment.TopCenter).padding(top = 58.dp, start = 20.dp, end = 20.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp * unit)) {
        ToyTitle(stringResource(R.string.house_w_pinball), Color(0xFF2B2550), (if (land) 32f else 38f) * unit, Modifier.fillMaxWidth()); choice()
    }
    Column(if (land) Modifier.align(Alignment.CenterEnd).padding(end = 20.dp).fillMaxWidth(0.25f) else Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) { controls() }
}

/** Une table à choisir, montrée par son motif : le coquillage, la fleur aux lucioles, le cadran. */
@Composable
private fun Picture(t: PinTheme, on: Boolean, side: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    val name = stringResource(when (t) { PinTheme.LAGOON -> R.string.pin_lagoon; PinTheme.GREENHOUSE -> R.string.pin_greenhouse; PinTheme.WORKSHOP -> R.string.pin_workshop })
    val k by animateFloatAsState(if (on) 1f else 0.86f, spring(dampingRatio = 0.5f, stiffness = 420f), label = "table")
    Canvas(Modifier.size(side).graphicsLayer { scaleX = k; scaleY = k }.semantics { contentDescription = name; selected = on }.clickable(remember { MutableInteractionSource() }, null) { Sfx.play("hs_pin_target", 0.45f); onClick() }) {
        val w = size.width; val r = CornerRadius(w * 0.24f)
        drawRoundRect(Color(0x55140F28), Offset(0f, w * 0.04f), size, r)
        drawRoundRect(if (on) Color(0xFFFFF6E6) else Color(0x99FFF6E6), Offset.Zero, size, r)
        val e = w * 0.07f; val back = when (t) { PinTheme.LAGOON -> listOf(Color(0xFF4FA9A2), Color(0xFF23626C)); PinTheme.GREENHOUSE -> listOf(Color(0xFF87A65C), Color(0xFF466536)); PinTheme.WORKSHOP -> listOf(Color(0xFFA8704A), Color(0xFF673A2A)) }
        drawRoundRect(Brush.verticalGradient(back), Offset(e, e), Size(w - 2 * e, w - 2 * e), CornerRadius(w * 0.18f))
        val m = Offset(w / 2f, w / 2f)
        fun dir(a: Float, d: Float) = m + Offset(kotlin.math.cos(a) * d * w, kotlin.math.sin(a) * d * w)
        when (t) {
            PinTheme.LAGOON -> { val foot = Offset(w * 0.5f, w * 0.72f)
                for (i in 0..6) { val a = Math.PI.toFloat() * (1.08f + 0.84f * i / 6f); drawLine(if (i % 2 == 0) Color(0xFFF2A79C) else Color(0xFFE98B84), foot, foot + Offset(kotlin.math.cos(a) * w * 0.34f, kotlin.math.sin(a) * w * 0.40f), w * 0.13f, androidx.compose.ui.graphics.StrokeCap.Round) }
                drawCircle(Color(0xFFD9786F), w * 0.09f, foot); drawCircle(Brush.radialGradient(listOf(Color.White, Color(0xFFF1D9D2)), foot + Offset(-w * 0.02f, -w * 0.13f), w * 0.11f), w * 0.09f, foot + Offset(0f, -w * 0.11f)) }
            PinTheme.GREENHOUSE -> { for (i in 0..5) drawCircle(Color(0xFFF8EACB), w * 0.115f, dir(i * 1.0472f + 0.52f, 0.165f)); drawCircle(Color(0xFFEE8A66), w * 0.095f, m)
                for ((x, y) in listOf(0.22f to 0.26f, 0.79f to 0.35f, 0.72f to 0.79f)) { val o = Offset(w * x, w * y); drawCircle(Brush.radialGradient(listOf(Color(0xCCFFE27A), Color(0x00FFE27A)), o, w * 0.12f), w * 0.12f, o); drawCircle(Color(0xFFFFF3B8), w * 0.025f, o) } }
            PinTheme.WORKSHOP -> { for (i in 0..11) drawCircle(Color(0xFFC99B50), w * 0.045f, dir(i * 0.5236f, 0.315f)); drawCircle(Color(0xFFC99B50), w * 0.31f, m); drawCircle(Color(0xFFF7E9CB), w * 0.245f, m)
                for (i in 0..11) drawCircle(Color(0xFF6B4436), w * (if (i % 3 == 0) 0.020f else 0.011f), dir(i * 0.5236f, 0.195f))
                drawLine(Color(0xFF4A2F33), m, dir(-2.4f, 0.11f), w * 0.036f, androidx.compose.ui.graphics.StrokeCap.Round); drawLine(Color(0xFF4A2F33), m, dir(-0.7f, 0.165f), w * 0.028f, androidx.compose.ui.graphics.StrokeCap.Round); drawCircle(Color(0xFF4A2F33), w * 0.03f, m) }
        }
    }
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
private class PinSound(private val theme: PinTheme) {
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
        is PinEvent.Lane -> soft(0.6f, 1.1f)
        is PinEvent.Multiplier -> Sfx.play("hs_pin_bell", 0.55f)
        PinEvent.Swallow -> { soft(0.9f, 0.7f); Sfx.play("hs_pin_bell_2", 0.55f) }
        is PinEvent.Pearl -> { Sfx.play("hs_pin_plunger", 0.45f, 1.2f); SoundEngine.playXylo(NOTES[e.n.coerceIn(0, 4)], 420, 0.34f) }
        is PinEvent.Jackpot -> Sfx.play("hs_pin_bell", 0.7f)
        is PinEvent.Behind -> { bell++; Sfx.play(if (bell % 2 == 0) "hs_pin_bell" else "hs_pin_bell_2", 0.45f, 1f + 0.08f * e.n) }
        PinEvent.Wake -> { when (theme) { PinTheme.LAGOON -> SoundEngine.playSplash(); PinTheme.GREENHOUSE -> Sfx.play("jp_shimmer", 0.6f); PinTheme.WORKSHOP -> Sfx.play("hs_pin_bell_2", 0.7f) }; SoundEngine.playMagic() }
        is PinEvent.Rescue -> soft(0.9f, 0.85f)
        PinEvent.Saved -> soft(0.7f, 1f)
        is PinEvent.Lost -> Sfx.play("hs_pin_ball_out", 0.65f)
        PinEvent.Over -> {}
    } }
    /** Le petit bruit des passages : une bulle, un froissement de feuilles, un tic d'horloge. */
    private fun soft(v: Float, rate: Float) { when (theme) {
        PinTheme.LAGOON -> Sfx.play("bt_bubble", v, near(rate))
        PinTheme.GREENHOUSE -> Sfx.play(if (Random.nextBoolean()) "gt_leaf" else "gt_leaf_3", v, near(rate))
        PinTheme.WORKSHOP -> Sfx.play("gz_tick", v * 0.8f, near(rate))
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
