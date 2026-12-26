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
// Ici aussi, les sons : chaque objet se fait entendre quand il se colle (jamais son nom), et la voix compte les défis.
// ===========================================================================

internal enum class BallPhase { MENU, PLAY, END }

/** Ce que les repères de l'écran affichent ; écrit une fois par image au plus. */
@Stable
internal class BallHud {
    var points by mutableIntStateOf(0)
    /** Prochaine étape de l'échelle des tailles, et chemin parcouru vers elle (0..1). */
    var step by mutableIntStateOf(0); var toNext by mutableFloatStateOf(0f)
    var quest by mutableIntStateOf(-1); var questN by mutableIntStateOf(0); var questHave by mutableIntStateOf(0)
    /** Défi réussi : il reste affiché un instant, tout coché. */
    var questWon by mutableIntStateOf(0)
    /** Ce que la boule vient d'atteindre, montré en grand un instant ; [gain] : les points d'une trouvaille, dessous. */
    var badge by mutableIntStateOf(-1); var badgeToken by mutableIntStateOf(0); var gain by mutableIntStateOf(0)
    /** Les trouvailles ramassées, une étoile chacune. */
    var rares by mutableIntStateOf(0)
    /** La course : secondes qui restent, points multipliés, temps qui reste pour garder la chaîne (0..1), les dix dernières secondes. */
    var race by mutableStateOf(false); var clock by mutableIntStateOf(0); var times by mutableIntStateOf(1); var hold by mutableFloatStateOf(0f); var last by mutableStateOf(false)
    var hand by mutableStateOf(false); var beacon by mutableStateOf(false); var over by mutableStateOf(false)
    fun reset(run: Boolean) { points = 0; rares = 0; gain = 0; race = run; clock = ToyScore.RACE_T.toInt(); times = 1; hold = 0f; last = false; step = 0; toNext = 0f; quest = -1; questHave = 0; questN = 0; badge = -1; hand = false; beacon = false; over = false }
    /** Recopie le score ; rien ne se redessine tant que rien n'a changé. */
    fun follow(s: ToyScore) {
        if (points != s.points) points = s.points; val n = s.rare.count { it }; if (rares != n) rares = n; if (!race) return
        val c = kotlin.math.ceil(s.left).toInt(); if (clock != c) clock = c; if (times != s.times) times = s.times; val h = if (s.times > 1) (s.hold / ToyScore.HOLD).coerceIn(0f, 1f) else 0f; if (h > hold || h < hold - 0.03f) hold = h; if (last != s.last) last = s.last
    }
}

/** Le bilan d'une partie. */
internal class BallResult(val town: Int, val finale: BallFinale, val tally: TownTally)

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
    var race by remember { mutableStateOf(ChildData.int("ball_race", 0) == 1) }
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
    LaunchedEffect(Unit) { BallSounds.load(); stage.open(town, true); while (true) { delay(300); if (renderer.failed || stage.broken) failed = true } }

    fun play(i: Int) {
        town = i; ChildData.put("ball_town" to i); hud.reset(race); result = null; phase = BallPhase.PLAY; round++
        val age = Profiles.current().age; stage.open(i, false, when (age) { AgeBand.AGE_3_4 -> 3; AgeBand.AGE_7_PLUS -> 10; else -> 5 }, race)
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
                phase == BallPhase.MENU -> BallMenu(race, { race = it; ChildData.put("ball_race" to (if (it) 1 else 0)) }, icons, renderer::wantIcon, ::play)
                phase == BallPhase.PLAY -> BallHudLayer(hud, stage, town, icons, renderer::wantIcon)
                else -> result?.let { r -> BallEnd(r, icons, renderer::wantIcon, onReplay = { play(r.town) }, onTowns = { menu() }, onOpenReward = onOpenReward) }
            }
            BackButton(onBack = { if (phase == BallPhase.MENU) onBack() else if (phase == BallPhase.PLAY && !failed) pause.show() else menu() })
        }
        GamePauseMenu(pause, Color(0xFFB8480F), onRestart = { stage.release(); play(town) }, onQuit = { menu() })
    }
}

/** Les notes d'une collecte : elles montent jusqu'à l'aimant. */
private val CATCH = doubleArrayOf(523.25, 659.26, 783.99, 1046.5, 1318.5, 1568.0, 1760.0, 2093.0, 2349.3, 2637.0)

/** Heure de jeu (ms) : elle s'arrête pendant la pause. */
private fun playMs() = FramePacer.playTime() / 1_000_000L

/** Une partie, vue de l'écran : sons, voix, vibrations, repères, puis le bilan. */
private suspend fun follow(context: android.content.Context, stage: BallStage, hud: BallHud, renderer: BallRenderer, done: (BallResult) -> Unit) {
    // la ville se prépare : la démonstration tourne encore dessous
    // (« recommencer » : l'ancienne ville est encore là, on attend la neuve)
    while (stage.scene.let { it == null || it.show } || !stage.fresh) withFrameNanos { }
    val scene = stage.scene!!; val sim = scene.sim; val steps = scene.town.steps
    for (k in steps) renderer.wantIcon(k)
    GameMusic.setSpeed(1f)
    var combo = 0; var lastPick = 0L; var lastSound = 0L; var lastCry = 0L; var wonAt = 0L; var over = false; var lastTouch = playMs()
    fun show(kind: Int, gain: Int = 0) { renderer.wantIcon(kind); hud.badge = kind; hud.gain = gain; hud.badgeToken++ }
    while (true) {
        withFrameNanos { }
        if (stage.scene !== scene) return
        val now = playMs()
        while (true) {
            val e = sim.poll() ?: break
            when (e.type) {
                BallEvent.PICK, BallEvent.QUEST_PICK -> {
                    combo = if (now - lastPick < 1400) combo + 1 else 0; lastPick = now
                    if (now - lastSound > 55) { lastSound = now; BallSounds.pick(e.kind, combo) }
                    if (e.v > 0.5f) Haptics.tap(context)
                    if (e.type == BallEvent.QUEST_PICK) {
                        hud.questHave = e.n; SoundEngine.playXylo(CATCH[(e.n - 1) % CATCH.size], 260, 0.42f)
                    } else {
                        // pas de nom : chaque objet se fait entendre
                        val horn = BallWords.horn(e.kind); if (horn >= 0 && now - lastCry > (if (e.n == 1) 1500 else 4000)) { lastCry = now; SoundEngine.playHorn(horn) }
                        val a = BallWords.animal(e.kind); if (a != null && now - lastCry > (if (e.n == 1) 1500 else 5000)) { lastCry = now; AnimalSoundPlayer.play(context, a, sayNameAfter = false, speakIfMissing = false) }
                    }
                }
                BallEvent.BUMP -> { SoundEngine.playBump(); Haptics.tap(context) }
                BallEvent.STEP -> { BallSounds.grow(); Haptics.success(context); show(e.kind); hud.step = sim.step.coerceAtMost(steps.size); stage.grow() }
                BallEvent.QUEST -> { renderer.wantIcon(e.kind); hud.quest = e.kind; hud.questN = e.n; hud.questHave = 0; wonAt = 0L; SoundEngine.playVvUiConfirm() }
                BallEvent.QUEST_DONE -> { hud.questWon++; wonAt = now; SoundEngine.playVvYahoo(); SoundEngine.playSweep(260.0, 1040.0, 520, 0.30f); Haptics.success(context); stage.grow() }
                BallEvent.BEACON -> { hud.beacon = true; SoundEngine.playMagic(); show(e.kind) }
                BallEvent.RARE, BallEvent.CROWN, BallEvent.COMBO, BallEvent.LAST, BallEvent.TICK -> runNews(context, e, ::show)
                BallEvent.FINISH -> { over = true; GameMusic.setSpeed(1f); SoundEngine.playVictory(); Haptics.success(context) }
            }
        }
        // repères
        hud.follow(sim.score)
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
    val earned = Rewards.ball(sim.stuck, if (sim.race) sim.score.rare.count { it } * 2 else sim.questsDone); Settings.addCoins(earned)
    val seen = ChildData.set("ball_found") + sim.found.keys.map { BallKinds.ALL[it].id }; ChildData.put("ball_found" to seen)
    done(BallResult(scene.town.index, scene.town.finale, tally(HighScores.Games.BALL + scene.town.id, sim.score, sim.o, scene.town, earned, renderer::wantIcon)))
}

/** Ce qui se fête pendant une partie, dans les deux jeux : trouvailles, chaîne, dernières secondes. */
internal fun runNews(context: android.content.Context, e: BallEvent, show: (Int, Int) -> Unit) {
    when (e.type) {
        BallEvent.RARE -> { SoundEngine.playMagic(); SoundEngine.playVvYahoo(); Haptics.success(context); show(e.kind, ToyScore.RARE[e.n]) }
        BallEvent.CROWN -> { SoundEngine.playVvFanfare(); Haptics.success(context); show(e.kind, ToyScore.MONUMENT) }
        BallEvent.COMBO -> { val i = (e.n * 2 - 3).coerceIn(0, CATCH.size - 3); SoundEngine.playXylo(CATCH[i], 160, 0.42f); SoundEngine.playXylo(CATCH[i + 2], 300, 0.36f); if (e.n == ToyScore.TOP) { SoundEngine.playSweep(260.0, 1040.0, 520, 0.30f); Haptics.success(context) } else Haptics.tap(context) }
        BallEvent.LAST -> { SoundEngine.playVvCount(); GameMusic.setSpeed(1.14f); Haptics.success(context) }
        BallEvent.TICK -> { SoundEngine.playVvTick(1f + 0.05f * (10 - e.n)); Haptics.tap(context) }
    }
}

/** Inscrit le score au tableau du lieu et du mode, et prépare le bilan. */
internal fun tally(place: String, s: ToyScore, o: BallObjects, town: ToyPlan, earned: Int, want: (Int) -> Unit): TownTally {
    val key = ToyScore.key(place, s.race); val had = HighScores.best(key); val best = HighScores.record(key, s.points); val board = HighScores.top(key); val today = HighScores.today()
    val rares = town.rares.toList().mapIndexedNotNull { i, at -> if (at >= 0) o.kind[at] to s.rare[i] else null }; for ((k, _) in rares) want(k)
    if (best && had > 0) SoundEngine.playFanfare()
    return TownTally(s.points, earned, best && had > 0, rares, board, board.indexOfFirst { it.score == s.points && it.name == today })
}
