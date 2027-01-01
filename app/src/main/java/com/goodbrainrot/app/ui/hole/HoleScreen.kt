package com.goodbrainrot.app.ui.hole

import android.os.Handler
import android.os.Looper
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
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
import com.goodbrainrot.app.data.AgeRules
import com.goodbrainrot.app.data.AnimalSoundPlayer
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.data.HighScores
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.DarkEdges
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.GamePauseMenu
import com.goodbrainrot.app.ui.KeepFullFrameRate
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.ball.BallEvent
import com.goodbrainrot.app.ui.ball.BallGlView
import com.goodbrainrot.app.ui.ball.BallHud
import com.goodbrainrot.app.ui.ball.BallWords
import com.goodbrainrot.app.ui.ball.TownChoice
import com.goodbrainrot.app.ui.ball.TownEnd
import com.goodbrainrot.app.ui.ball.TownHudLayer
import com.goodbrainrot.app.ui.ball.TownTally
import com.goodbrainrot.app.ui.ball.runNews
import com.goodbrainrot.app.ui.ball.tally
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.rememberGamePause
import com.goodbrainrot.app.ui.unbleed
import kotlinx.coroutines.delay

// ===========================================================================
// « Le trou gourmand » — l'écran : la vue OpenGL dessous, et par-dessus le choix du lieu, les repères de la partie, la fin
// (les mêmes papiers que Roulacolle). Les sons aussi : chaque bouchée se fait entendre, aucune voix.
// ===========================================================================
private enum class HolePhase { MENU, PLAY, END }

/** Le bilan d'une partie. */
private class HoleResult(val town: Int, val tally: TownTally)

/** Les notes de ce qui revient à sa place, à la fin. */
private val SCALE = doubleArrayOf(523.25, 587.33, 659.26, 783.99, 880.0, 1046.5, 1174.66, 1318.51, 1567.98, 1760.0)
internal val PLACE_NAMES = intArrayOf(R.string.hole_place_castle, R.string.hole_place_beach, R.string.hole_place_farm)
internal val PLACE_KEYS = arrayOf("castle", "beach", "farm")
private val MONUMENTS = arrayOf("castle", "lighthouse", "windmill")
private val TINTS = arrayOf(Color(0xFFF7DDB4), Color(0xFFCFEBEE), Color(0xFFDDE8B6))
private val MUSIC = intArrayOf(R.raw.vv_m_woods, R.raw.vv_m_tropic, R.raw.vv_m_west)

@Composable
fun HoleScreen(onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current
    val stage = remember { HoleStage() }
    val renderer = remember { HoleRenderer.prewarm(); HoleRenderer(stage) }
    val view = remember { BallGlView(context, renderer) }
    val icons = remember { mutableStateMapOf<Int, ImageBitmap>() }
    val hud = remember { BallHud() }
    var phase by remember { mutableStateOf(HolePhase.MENU) }
    var place by remember { mutableIntStateOf(ChildData.int("hole_place", 0).coerceIn(0, HoleTown.COUNT - 1)) }
    var race by remember { mutableStateOf(ChildData.int("hole_race", 0) == 1) }
    var solo by remember { mutableStateOf(ChildData.int("hole_solo", 0) == 1) }
    val gone = remember { androidx.compose.runtime.mutableStateListOf<Boolean>() }
    var round by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<HoleResult?>(null) }
    var failed by remember { mutableStateOf(false) }

    val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(lifecycle, view) {
        val main = Handler(Looper.getMainLooper())
        renderer.onIcon = { k -> renderer.icons[k]?.let { b -> main.post { icons[k] = b.asImageBitmap() } } }
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) { stage.release(); view.onPause() } else if (e == Lifecycle.Event.ON_RESUME) view.onResume() }
        lifecycle.lifecycle.addObserver(obs)
        onDispose { lifecycle.lifecycle.removeObserver(obs); view.onPause(); renderer.onIcon = null; GameMusic.stop(); Tts.stop(); AnimalSoundPlayer.stop() }
    }
    LaunchedEffect(Unit) { HoleSounds.load(); stage.company = !solo; stage.open(place, true, rivals = AgeRules.of(Profiles.current().age).rivals); while (true) { delay(300); if (renderer.failed || stage.broken) failed = true } }

    fun play(i: Int) {
        place = i; ChildData.put("hole_place" to i); hud.reset(race); result = null; phase = HolePhase.PLAY; round++
        val foes = if (solo) null else AgeRules.of(Profiles.current().age).rivals; gone.clear(); foes?.let { f -> repeat(f.levels.size) { gone.add(false) } }
        stage.open(i, false, when (Profiles.current().age) { AgeBand.AGE_3_4 -> 3; AgeBand.AGE_7_PLUS -> 10; else -> 5 }, race, foes)
        GameMusic.playRes(context, MUSIC[i])
    }
    fun menu() { stage.release(); Tts.stop(); AnimalSoundPlayer.stop(); GameMusic.stop(); result = null; phase = HolePhase.MENU; round++; stage.open(place, true, rivals = AgeRules.of(Profiles.current().age).rivals) }
    BackHandler(enabled = phase == HolePhase.END) { menu() }
    val pause = rememberGamePause(phase == HolePhase.PLAY && !failed)
    LaunchedEffect(pause.open) { stage.release() }
    // une démonstration, une plongée, une fin se regardent sans toucher l'écran
    KeepFullFrameRate(phase == HolePhase.END)
    LaunchedEffect(phase, round) { if (phase == HolePhase.PLAY) follow(context, stage, hud, renderer, solo, { k -> if (k in gone.indices) gone[k] = true }) { r -> result = r; phase = HolePhase.END } }

    DarkEdges(false)
    Box(Modifier.bleed().fillMaxSize().background(Color(0xFFB9D3E6))) {
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
        if (phase == HolePhase.PLAY) Box(Modifier.fillMaxSize().pointerInput(round) {
            awaitPointerEventScope {
                while (true) {
                    // un seul doigt compte : le premier posé, puis celui qui reste
                    val p = awaitPointerEvent().changes.firstOrNull { it.pressed }
                    if (p == null) stage.release() else { stage.touch(p.position.x, p.position.y); hud.hand = false; p.consume() }
                }
            }
        })
        if (phase == HolePhase.MENU && !failed) {
            val art = remember { MONUMENTS.map { HoleKinds[it].index } }
            HoleMenu(List(3) { TownChoice(stringResource(PLACE_NAMES[it]), PLACE_KEYS[it], art[it], TINTS[it]) }, solo, { solo = it; stage.company = !it; ChildData.put("hole_solo" to (if (it) 1 else 0)) }, race, { race = it; ChildData.put("hole_race" to (if (it) 1 else 0)) }, icons, renderer::wantIcon, ::play)
        }
        Box(Modifier.fillMaxSize().unbleed()) {
            when {
                failed -> Box(Modifier.align(Alignment.Center).padding(24.dp).menuGlass(20.dp).padding(18.dp)) { QuizText(stringResource(R.string.ball_unsupported), maxSp = 20f, maxLines = 4) }
                phase == HolePhase.MENU -> Unit
                phase == HolePhase.PLAY -> { val steps = remember(round) { stepsOf(place) }; TownHudLayer(hud, steps, HoleKinds, icons, renderer::wantIcon, { miniHole() }) { Offset(stage.holeSX, stage.holeSY) }
                    val shown by animateFloatAsState(if (hud.over) 0f else 1f, tween(350), label = "foes")
                    if (gone.isNotEmpty() && shown > 0.01f) BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { alpha = shown }) { FoeCount(gone, (minOf(maxWidth, maxHeight) / 384.dp).coerceIn(0.86f, 1.6f), Modifier.align(Alignment.BottomEnd).padding(14.dp)) }
                }
                else -> result?.let { r -> TownEnd(stringResource(R.string.hole_end), stringResource(R.string.hole_places), r.tally, icons, renderer::wantIcon, onReplay = { play(r.town) }, onTowns = { menu() }, onOpenReward = onOpenReward) }
            }
            BackButton(onBack = { if (phase == HolePhase.MENU) onBack() else if (phase == HolePhase.PLAY && !failed) pause.show() else menu() })
        }
        GamePauseMenu(pause, Color(0xFF7A5230), onRestart = { stage.release(); play(place) }, onQuit = { menu() })
    }
}

/** L'échelle des tailles de chaque lieu (voir [HoleTown.steps]), connue avant même que le lieu soit prêt. */
internal val STEP_IDS = arrayOf(listOf("cat", "sheep", "horse", "car", "fountain", "shop", "castle"), listOf("bucket", "sandcastle", "bicycle", "parasol", "bus", "shop", "lighthouse"), listOf("pumpkin", "pig", "cow", "tractor", "tree", "barn", "windmill"))
private fun stepsOf(place: Int) = STEP_IDS[place].map { HoleKinds[it].index }

/** Le petit trou près du compte. */
private fun DrawScope.miniHole() {
    val r = size.minDimension / 2f; val h = r * 0.70f
    fun oval(k: Float, dy: Float, b: Brush) = drawOval(b, Offset(center.x - r * k, center.y - h * k + dy), Size(2 * r * k, 2 * h * k))
    oval(1f, 0f, Brush.verticalGradient(listOf(Color(0xFFF2E6D0), Color(0xFFBFAE92)))); oval(0.80f, 0f, Brush.verticalGradient(listOf(Color(0xFF9A6A42), Color(0xFF3A2418)))); oval(0.66f, r * 0.10f, Brush.verticalGradient(listOf(Color(0xFF3B241A), Color(0xFF120B10))))
}

/** Heure de jeu (ms) : elle s'arrête pendant la pause. */
private fun playMs() = FramePacer.playTime() / 1_000_000L

/** Une partie, vue de l'écran : sons, voix, vibrations, repères, puis le bilan. */
private suspend fun follow(context: android.content.Context, stage: HoleStage, hud: BallHud, renderer: HoleRenderer, solo: Boolean, out: (Int) -> Unit, done: (HoleResult) -> Unit) {
    while (stage.scene.let { it == null || it.show } || !stage.fresh) withFrameNanos { }
    val scene = stage.scene!!; val sim = scene.sim; val steps = scene.town.steps
    for (k in steps) renderer.wantIcon(k)
    GameMusic.setSpeed(1f)
    var lastCry = 0L; var wonAt = 0L; var over = false; var lastTouch = playMs(); var burst = false; val feasts = ArrayList<Pair<Long, Int>>(); HoleSounds.hush()
    fun show(kind: Int, gain: Int = 0) { renderer.wantIcon(kind); hud.badge = kind; hud.gain = gain; hud.badgeToken++ }
    while (true) {
        withFrameNanos { }
        if (stage.scene !== scene) return
        val now = playMs()
        while (true) {
            val e = sim.poll() ?: break
            when (e.type) {
                BallEvent.PICK, BallEvent.QUEST_PICK -> {
                    HoleSounds.swallow(e.kind, now)
                    if (e.v > 0.5f) Haptics.tap(context)
                    if (e.type == BallEvent.QUEST_PICK) {
                        hud.questHave = e.n; SoundEngine.playXylo(SCALE[(e.n * 2 - 2) % 10], 260, 0.42f)
                    } else {
                        val horn = BallWords.horn(e.kind, HoleKinds); if (horn >= 0 && now - lastCry > (if (e.n == 1) 1500 else 4000)) { lastCry = now; SoundEngine.playHorn(horn) }
                        val a = BallWords.animal(e.kind, HoleKinds); if (a != null && now - lastCry > (if (e.n == 1) 1500 else 5000)) { lastCry = now; AnimalSoundPlayer.play(context, a, sayNameAfter = false, speakIfMissing = false) }
                    }
                }
                BallEvent.BUMP -> { SoundEngine.playBump(); Haptics.tap(context) }
                BallEvent.STEP -> { HoleSounds.grow(); Haptics.success(context); show(e.kind); hud.step = sim.level.coerceAtMost(steps.size); stage.grow() }
                BallEvent.QUEST -> { renderer.wantIcon(e.kind); hud.quest = e.kind; hud.questN = e.n; hud.questHave = 0; wonAt = 0L; SoundEngine.playVvUiConfirm() }
                BallEvent.QUEST_DONE -> { hud.questWon++; wonAt = now; SoundEngine.playVvYahoo(); SoundEngine.playSweep(260.0, 1040.0, 520, 0.30f); Haptics.success(context); stage.grow() }
                BallEvent.BEACON -> { hud.beacon = true; SoundEngine.playBeacon(hole = true) }
                BallEvent.RARE, BallEvent.CROWN, BallEvent.COMBO, BallEvent.LAST, BallEvent.TICK -> runNews(context, e, ::show)
                // un rival avalé : ses pierres s'arrachent et tournent, puis plongent, et tout éclate
                BallEvent.RIVAL -> { val left = sim.rivals?.left ?: 0; Haptics.tap(context); stage.gobble(e.n, left == 0); HoleSounds.feast(now, left == 0); feasts.add(now + HoleSounds.DIVE_MS to e.n) }
                BallEvent.FINISH -> { over = true; GameMusic.setSpeed(1f); Haptics.success(context) }
            }
        }
        HoleSounds.tell(now)
        while (feasts.isNotEmpty() && now >= feasts.first().first) { out(feasts.removeAt(0).second); Haptics.success(context) }
        // repères
        hud.follow(sim.score)
        if (hud.quest >= 0 && sim.quest != hud.quest && (wonAt == 0L || now - wonAt > 1500)) hud.quest = -1
        val s = sim.level.coerceAtMost(steps.size); if (hud.step != s) hud.step = s
        if (s < steps.size) { val f = sim.fill.coerceIn(0f, 1f); if (f > hud.toNext + 0.01f || f < hud.toNext) hud.toNext = f }
        if (sim.inX != 0f || sim.inY != 0f) lastTouch = now
        val hand = stage.mode == HoleStage.Mode.PLAY && now - lastTouch > (if (sim.eaten == 0) 1400 else 7000); if (hand != hud.hand) hud.hand = hand
        if (over && stage.mode == HoleStage.Mode.FINALE) {
            if (!hud.over) hud.over = true
            // tout ressort, puis retombe à sa place
            if (stage.homecoming && !burst) { burst = true; HoleSounds.grow() }
            if (stage.settled) break
        }
    }
    SoundEngine.playVictory()
    val earned = Rewards.hole(sim.eaten, if (sim.race) sim.score.rare.count { it } * 2 else sim.questsDone); Settings.addCoins(earned)
    done(HoleResult(scene.town.index, tally(placeKey(scene.town.id, solo), sim.score, sim.o, scene.town, earned, renderer::wantIcon)))
}
