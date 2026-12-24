package com.goodbrainrot.app.ui.ball

import android.os.Handler
import android.os.Looper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.GameMusic
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.AgeBand
import com.goodbrainrot.app.data.AnimalSoundPlayer
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.data.HighScores
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.GamePauseMenu
import com.goodbrainrot.app.ui.rememberGamePause
import com.goodbrainrot.app.ui.DarkEdges
import com.goodbrainrot.app.ui.KeepFullFrameRate
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.unbleed
import kotlinx.coroutines.delay
import kotlin.math.ln
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp

// ===========================================================================
// « Roulacolle » — l'écran : la vue OpenGL dessous, et par-dessus le choix de la ville, les repères de la partie, la fin.
// Ici aussi, la voix : le nom de chaque nouvel objet quand il se colle, et les nombres des défis à compter.
// ===========================================================================

internal enum class BallPhase { MENU, PLAY, END }

/** Ce que les repères de l'écran affichent ; écrit une fois par image au plus. */
@Stable
internal class BallHud {
    var count by mutableIntStateOf(0)
    /** Prochaine étape de l'échelle des tailles, et chemin parcouru vers elle (0..1). */
    var step by mutableIntStateOf(0); var toNext by mutableFloatStateOf(0f)
    var quest by mutableIntStateOf(-1); var questN by mutableIntStateOf(0); var questHave by mutableIntStateOf(0)
    /** Défi réussi : il reste affiché un instant, tout coché. */
    var questWon by mutableIntStateOf(0)
    var word by mutableIntStateOf(-1); var wordToken by mutableIntStateOf(0)
    var hand by mutableStateOf(false); var beacon by mutableStateOf(false); var over by mutableStateOf(false)
    fun reset() { count = 0; step = 0; toNext = 0f; quest = -1; questHave = 0; questN = 0; word = -1; hand = false; beacon = false; over = false }
}

/** Le bilan d'une partie. */
internal class BallResult(val town: Int, val finale: BallFinale, val things: Int, val counted: Int, val earned: Int, val record: Boolean, val best: Int, val found: List<Pair<Int, Int>>, val first: Int, val biggest: Int)

private val SCALE = doubleArrayOf(523.25, 587.33, 659.26, 783.99, 880.0, 1046.5, 1174.66, 1318.51, 1567.98, 1760.0)
internal val TOWN_NAMES = intArrayOf(R.string.ball_town_sunny, R.string.ball_town_snow, R.string.ball_town_fair)
internal val TOWN_KEYS = arrayOf("sunny", "snow", "fair")
private val MUSIC = intArrayOf(R.raw.vv_m_city, R.raw.vv_m_frost, R.raw.vv_m_neon)

@Composable
fun BallScreen(onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current
    val stage = remember { BallStage() }
    val renderer = remember { BallRenderer.prewarm(); BallRenderer(stage) }
    val view = remember { BallGlView(context, renderer) }
    val icons = remember { mutableStateMapOf<Int, ImageBitmap>() }
    val hud = remember { BallHud() }
    var phase by remember { mutableStateOf(BallPhase.MENU) }
    var town by remember { mutableIntStateOf(ChildData.int("ball_town", 0).coerceIn(0, BallTown.COUNT - 1)) }
    var round by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<BallResult?>(null) }
    var failed by remember { mutableStateOf(false) }

    val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(lifecycle, view) {
        val main = Handler(Looper.getMainLooper())
        renderer.onIcon = { k -> renderer.icons[k]?.let { b -> main.post { icons[k] = b.asImageBitmap() } } }
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) { stage.release(); view.onPause() } else if (e == Lifecycle.Event.ON_RESUME) view.onResume() }
        lifecycle.lifecycle.addObserver(obs)
        onDispose { lifecycle.lifecycle.removeObserver(obs); view.onPause(); renderer.onIcon = null; GameMusic.stop(); Tts.stop(); AnimalSoundPlayer.stop() }
    }
    LaunchedEffect(Unit) { stage.open(town, true); while (true) { delay(300); if (renderer.failed || stage.broken) failed = true } }

    fun play(i: Int) {
        town = i; ChildData.put("ball_town" to i); hud.reset(); result = null; phase = BallPhase.PLAY; round++
        val age = Profiles.current().age; stage.open(i, false, when (age) { AgeBand.AGE_3_4 -> 3; AgeBand.AGE_7_PLUS -> 10; else -> 5 })
        GameMusic.playRes(context, MUSIC[i])
    }
    fun menu() { stage.release(); Tts.stop(); AnimalSoundPlayer.stop(); GameMusic.stop(); result = null; phase = BallPhase.MENU; round++; stage.open(town, true) }
    BackHandler(enabled = phase == BallPhase.END) { menu() }
    val pause = rememberGamePause(phase == BallPhase.PLAY && !failed)
    LaunchedEffect(pause.open) { stage.release() }
    // une démonstration, une plongée, une fin se regardent sans toucher l'écran
    KeepFullFrameRate(phase == BallPhase.END)

    LaunchedEffect(phase, round) { if (phase == BallPhase.PLAY) follow(context, stage, hud, renderer) { r -> result = r; phase = BallPhase.END } }

    DarkEdges(town == 2 || (town == 0 && phase == BallPhase.END))
    Box(Modifier.bleed().fillMaxSize().background(Color(0xFF9FD6F7))) {
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
        if (phase == BallPhase.PLAY) Box(Modifier.fillMaxSize().pointerInput(round) {
            awaitPointerEventScope {
                while (true) {
                    // un seul doigt compte : le premier posé, puis celui qui reste
                    val p = awaitPointerEvent().changes.firstOrNull { it.pressed }
                    if (p == null) stage.release() else { stage.touch(p.position.x, p.position.y); hud.hand = false; p.consume() }
                }
            }
        })
        Box(Modifier.fillMaxSize().unbleed()) {
            when {
                failed -> Box(Modifier.align(Alignment.Center).padding(24.dp).menuGlass(20.dp).padding(18.dp)) { QuizText(stringResource(R.string.ball_unsupported), maxSp = 20f, maxLines = 4) }
                phase == BallPhase.MENU -> BallMenu(icons, renderer::wantIcon, ::play)
                phase == BallPhase.PLAY -> BallHudLayer(hud, stage, town, icons, renderer::wantIcon)
                else -> result?.let { r -> BallEnd(r, icons, renderer::wantIcon, onReplay = { play(r.town) }, onTowns = { menu() }, onOpenReward = onOpenReward) }
            }
            BackButton(onBack = { if (phase == BallPhase.MENU) onBack() else if (phase == BallPhase.PLAY && !failed) pause.show() else menu() })
        }
        GamePauseMenu(pause, Color(0xFFB8480F), onRestart = { stage.release(); play(town) }, onQuit = { menu() })
    }
}

/** Heure de jeu (ms) : elle s'arrête pendant la pause. */
private fun playMs() = FramePacer.playTime() / 1_000_000L

/** Une partie, vue de l'écran : sons, voix, vibrations, repères, puis le bilan. */
private suspend fun follow(context: android.content.Context, stage: BallStage, hud: BallHud, renderer: BallRenderer, done: (BallResult) -> Unit) {
    // la ville se prépare : la démonstration tourne encore dessous
    // (« recommencer » : l'ancienne ville est encore là, on attend la neuve)
    while (stage.scene.let { it == null || it.show } || !stage.fresh) withFrameNanos { }
    val scene = stage.scene!!; val sim = scene.sim; val steps = scene.town.steps
    for (k in steps) renderer.wantIcon(k)
    var combo = 0; var lastPick = 0L; var lastSound = 0L; var lastVoice = 0L; var lastCry = 0L; var want = -1; var wantAt = 0L; var wantSize = 0f; var wonAt = 0L; var over = false; var lastTouch = playMs()
    fun say(text: String) { Tts.speak(text); lastVoice = playMs() }
    fun show(kind: Int) { renderer.wantIcon(kind); hud.word = kind; hud.wordToken++ }
    while (true) {
        withFrameNanos { }
        if (stage.scene !== scene) return
        val now = playMs()
        while (true) {
            val e = sim.poll() ?: break
            when (e.type) {
                BallEvent.PICK, BallEvent.QUEST_PICK -> {
                    combo = if (now - lastPick < 1400) combo + 1 else 0; lastPick = now
                    if (now - lastSound > 55) { lastSound = now; SoundEngine.playXylo(SCALE[minOf(combo, 14).let { if (it < 10) it else 5 + (it - 5) % 5 }], 240, 0.30f); if (e.v > 0.42f) SoundEngine.playBubblePop() }
                    if (e.v > 0.5f) Haptics.tap(context)
                    if (e.type == BallEvent.QUEST_PICK) {
                        // on compte ensemble : un, deux, trois…
                        hud.questHave = e.n; if (e.n <= 10) { AnimalSoundPlayer.stop(); say("${e.n}") }; want = -1
                    } else {
                        val fresh = e.n == 1; val worth = e.v + (if (fresh) 1f else 0f)
                        if ((fresh || now - lastVoice > 5000) && (want < 0 || worth > wantSize || now - wantAt > 900)) { want = e.kind; wantAt = now; wantSize = worth }
                        val horn = BallWords.horn(e.kind); if (horn >= 0 && !fresh && now - lastCry > 5000 && !Tts.isSpeaking) { lastCry = now; SoundEngine.playHorn(horn) }
                        val a = BallWords.animal(e.kind); if (a != null && e.n == 2 && now - lastCry > 7000 && now - lastVoice > 1500 && !Tts.isSpeaking) { lastCry = now; lastVoice = now; AnimalSoundPlayer.play(context, a, sayNameAfter = false, speakIfMissing = false) }
                    }
                }
                BallEvent.BUMP -> { SoundEngine.playBump(); Haptics.tap(context) }
                BallEvent.STEP -> { SoundEngine.playPowerUp(); Haptics.success(context); show(e.kind); hud.step = sim.step.coerceAtMost(steps.size); stage.fx.grow(sim.x, sim.y, sim.z, sim.rv) }
                BallEvent.QUEST -> { renderer.wantIcon(e.kind); hud.quest = e.kind; hud.questN = e.n; hud.questHave = 0; wonAt = 0L; if (now - lastVoice > 1200) say(BallWords.of(context, e.kind)) }
                BallEvent.QUEST_DONE -> { hud.questWon++; wonAt = now; SoundEngine.playChime(); Haptics.success(context) }
                BallEvent.BEACON -> { hud.beacon = true; SoundEngine.playMagic(); show(e.kind); want = e.kind; wantAt = now; wantSize = 9f }
                BallEvent.FINISH -> { over = true; SoundEngine.playVictory(); Haptics.success(context) }
            }
        }
        if (want >= 0) {
            if (now - wantAt > 1700) want = -1
            else if (!Tts.isSpeaking && now - lastVoice > 1100) { show(want); say(BallWords.of(context, want)); want = -1 }
        }
        // repères
        if (hud.count != sim.stuck) hud.count = sim.stuck
        if (hud.quest >= 0 && sim.quest != hud.quest && (wonAt == 0L || now - wonAt > 1500)) hud.quest = -1
        val s = sim.step.coerceAtMost(steps.size); if (hud.step != s) hud.step = s
        if (s < steps.size) {
            val a = if (s == 0) BallSim.START_R else BallKinds.ALL[steps[s - 1]].need; val b = BallKinds.ALL[steps[s]].need; val f = ((ln(sim.r) - ln(a)) / (ln(b) - ln(a))).coerceIn(0f, 1f)
            if (f > hud.toNext + 0.01f || f < hud.toNext) hud.toNext = f
        }
        if (sim.inX != 0f || sim.inY != 0f) lastTouch = now
        val hand = stage.mode == BallStage.Mode.PLAY && now - lastTouch > (if (sim.stuck == 0) 1400 else 7000); if (hand != hud.hand) hud.hand = hand
        if (over && stage.mode == BallStage.Mode.FINALE && stage.t > (when (scene.town.finale) { BallFinale.PLANET -> 5.6f; BallFinale.SNOWMAN -> 4.9f; BallFinale.FIREWORKS -> 4.6f })) break
        if (over && stage.mode == BallStage.Mode.FINALE && !hud.over) hud.over = true
    }
    val key = HighScores.Games.BALL + scene.town.id; val had = HighScores.best(key); val record = HighScores.record(key, sim.stuck) && had > 0
    val earned = Rewards.ball(sim.stuck, sim.questsDone); Settings.addCoins(earned)
    val seen = ChildData.set("ball_found") + sim.found.keys.map { BallKinds.ALL[it].id }; ChildData.put("ball_found" to seen)
    val found = sim.found.entries.map { it.key to it.value }.sortedByDescending { (k, _) -> BallKinds.ALL[k].need }
    for ((k, _) in found.take(12)) renderer.wantIcon(k)
    if (record) SoundEngine.playFanfare()
    done(BallResult(scene.town.index, scene.town.finale, sim.stuck, sim.questsDone, earned, record, maxOf(had, sim.stuck), found, sim.found.keys.firstOrNull() ?: steps[0], if (sim.biggest >= 0) sim.o.kind[sim.biggest] else steps[0]))
}
