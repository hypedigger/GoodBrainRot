package com.goodbrainrot.app.ui.puffer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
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
import com.goodbrainrot.app.ui.toybox.ToyEnd
import com.goodbrainrot.app.ui.toybox.ToyScores
import com.goodbrainrot.app.ui.toybox.ToyTitle
import kotlinx.coroutines.delay

private val NOTES = doubleArrayOf(523.25, 587.33, 659.25, 783.99, 880.0, 1046.5, 1174.7, 1318.5)

/** Le jeu de la borne d'arcade : le poisson-lune, à un doigt. [onBack] ramène à la salle de jeux. */
@Composable
fun PufferScreen(onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current
    val rules = remember { when (Profiles.current().age) { AgeBand.AGE_3_4 -> PufferRules.SMALL; AgeBand.AGE_7_PLUS -> PufferRules.BIG; else -> PufferRules.MIDDLE } }
    var world by remember { mutableStateOf(PufferWorld(rules, System.nanoTime())) }; val art = remember { PufferArt() }
    var playing by remember { mutableStateOf(false) }; var over by remember { mutableStateOf(false) }; var touched by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<ToyScores?>(null) }; var earned by remember { mutableIntStateOf(0) }
    var score by remember { mutableIntStateOf(0) }; var hearts by remember { mutableIntStateOf(rules.hearts) }; var frame by remember { mutableLongStateOf(0L) }

    DarkEdges(); KeepFullFrameRate(playing || over)
    DisposableEffect(Unit) { Sfx.prefer("bt_bubble", "rl_bounce"); SoundEngine.warmJingles(); onDispose { } }
    fun begin() { world = PufferWorld(rules, System.nanoTime()); score = 0; hearts = rules.hearts; result = null; over = false; art.idle = false; playing = true }
    fun finish() { val r = ToyScores.of(HighScores.Games.PUFFER, world.score); val c = Rewards.puffer(world.score); Settings.addCoins(c); earned = c; result = r }
    fun menu() { if (over && result == null) finish(); playing = false; over = false; result = null; touched = false; world = PufferWorld(rules, System.nanoTime()); art.idle = true }
    BackHandler(enabled = over) { menu() }
    val pause = rememberGamePause(playing)
    LaunchedEffect(pause.open) { world.hold = false }

    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            val now = withFrameNanos { it }; val dt = if (last == 0L || pause.open) 0f else ((now - last) / 1e9f).coerceIn(0f, 0.05f); last = now
            val w = world; if (playing || over) w.step(dt); art.step(dt, w)
            while (w.events.isNotEmpty()) { val e = w.events.removeFirst(); art.tell(e, w)
                when (e) {
                    PufferEvent.Swell -> { touched = true; Sfx.play("bt_bubble", 0.45f, 0.75f) }
                    PufferEvent.Shrink -> Sfx.play("bt_bubble", 0.28f, 1.35f)
                    is PufferEvent.Eat -> SoundEngine.playXylo(NOTES[(e.row - 1).coerceAtLeast(0) % NOTES.size], 220, 0.34f)
                    is PufferEvent.Feast -> { SoundEngine.playChime(); Haptics.tap(context) }
                    is PufferEvent.Slip -> {}
                    is PufferEvent.Boing -> { Sfx.playEx("rl_bounce_${1 + kotlin.random.Random.nextInt(3)}", 0.7f, 1f); Haptics.tap(context) }
                    is PufferEvent.Pearl -> { SoundEngine.playMagic(); Haptics.success(context) }
                    is PufferEvent.Ouch -> { Sfx.play("bt_bubble", 0.9f, 0.6f); Haptics.tap(context) }
                    PufferEvent.Over -> { playing = false; over = true }
                } }
            if (score != w.score) score = w.score; if (hearts != w.hearts) hearts = w.hearts
            frame = now
        }
    }
    LaunchedEffect(over) { if (over) { delay(1300); if (over) finish() } }

    Canvas(Modifier.bleed().fillMaxSize().pointerInput(Unit) {
        awaitEachGesture { awaitFirstDown(); try { if (playing) world.hold = true; do { val e = awaitPointerEvent() } while (e.changes.any { it.pressed }) } finally { world.hold = false } }
    }) { if (frame >= 0L) art.draw(this, world) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight; val unit = (minOf(maxWidth, maxHeight) / 400.dp).coerceIn(0.8f, 1.7f); val h = 44.dp * unit
        if (!playing && !over) {
            Menu(land, unit) { begin() }
            BackButton(onBack = onBack, modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp))
        } else if (result == null) {
            BackButton(onBack = { if (playing) pause.show() else menu() }, modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp))
            GlassChip(Modifier.align(Alignment.TopCenter).padding(top = 7.dp), h) { androidx.compose.material3.Text("$score", color = QuizInk, fontSize = (25f * unit).sp, fontFamily = com.goodbrainrot.app.ui.QuizFont, fontWeight = androidx.compose.ui.text.font.FontWeight.Black, maxLines = 1) }
            GlassChip(Modifier.align(Alignment.TopEnd).padding(top = 7.dp, end = 10.dp), h * 0.84f) { for (i in 0 until rules.hearts) Canvas(Modifier.size(h * (if (rules.hearts > 3) 0.27f else 0.36f))) { heart(i < hearts) } }
            if (playing && !touched) Press(Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp * unit), unit)
        }
    }
    result?.let { r -> ToyEnd(stringResource(if (r.record) R.string.champion else R.string.end_well_done), earned, r.record, onBack = { menu() }, onReplay = { begin() }, onOpenReward = onOpenReward) { m, u -> ToyBoard(r, "", m, u) } }
    GamePauseMenu(pause, Color(0xFF235F7C), onRestart = { begin() }, onQuit = { menu() })
}

@Composable
private fun Menu(land: Boolean, unit: Float, onPlay: () -> Unit) = Box(Modifier.fillMaxSize()) {
    val best = remember { HighScores.best(HighScores.Games.PUFFER) }
    ToyTitle(stringResource(R.string.house_game_puffer), Color(0xFF1F4A66), 38f * unit, if (land) Modifier.align(Alignment.CenterStart).padding(start = 22.dp).fillMaxWidth(0.30f) else Modifier.align(Alignment.TopCenter).padding(top = 60.dp, start = 20.dp, end = 20.dp).fillMaxWidth())
    Column(if (land) Modifier.align(Alignment.CenterEnd).padding(end = 20.dp).fillMaxWidth(0.30f) else Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (best > 0) GlassChip(Modifier, 44.dp * unit) { QuizText(stringResource(R.string.best, best), maxSp = 18f * unit) }
        PlayButton(96.dp * unit, onClick = onPlay)
    }
}

/** Un doigt qui appuie longtemps, puis lâche. */
@Composable
private fun Press(modifier: Modifier, unit: Float) {
    var t by remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) { val t0 = withFrameNanos { it }; while (true) t = (withFrameNanos { it } - t0) / 1e9f }
    Canvas(modifier.size(96.dp * unit)) { val k = (t / 1.9f) % 1f; val down = k < 0.55f; val tip = Offset(size.width * 0.42f, size.height * (if (down) 0.24f else 0.31f)); if (down) drawCircle(Color.White.copy(alpha = 0.45f), size.width * (0.14f + 0.16f * (k / 0.55f)), tip); hand(tip, size.height * 0.62f) }
}
private fun androidx.compose.ui.graphics.drawscope.DrawScope.heart(full: Boolean) {
    val w = size.minDimension; val p = Path().apply { moveTo(w * 0.5f, w * 0.92f); cubicTo(-w * 0.18f, w * 0.46f, w * 0.14f, -w * 0.06f, w * 0.5f, w * 0.26f); cubicTo(w * 0.86f, -w * 0.06f, w * 1.18f, w * 0.46f, w * 0.5f, w * 0.92f); close() }
    drawPath(p, if (full) Color(0xFFFF6F91) else Color(0x55504A70))
}
