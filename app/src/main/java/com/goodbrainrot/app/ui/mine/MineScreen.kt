package com.goodbrainrot.app.ui.mine

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.Color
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
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.data.HighScores
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.DarkEdges
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.GamePauseMenu
import com.goodbrainrot.app.ui.KeepFullFrameRate
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.ball.BallGlView
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.title.PosterLayer
import com.goodbrainrot.app.ui.title.PosterState
import com.goodbrainrot.app.ui.rememberGamePause
import com.goodbrainrot.app.ui.unbleed
import kotlinx.coroutines.delay
import kotlin.math.min
import kotlin.random.Random

// ===========================================================================
// « Mine de rien » — l'écran : la vue OpenGL dessous ; par-dessus, le départ dans la salle des trouvailles, le score, la fin. Aucune
// voix, aucune question : on creuse, on trouve, on descend. Les trouvailles sont gardées dès qu'elles sortent de la roche.
// ===========================================================================
private enum class MinePhase { MENU, PLAY, END }

/** Une partie : de galerie en galerie, le score s'additionne. */
internal class MineRun(val from: Int, private val book: MineBook) {
    var depth = from; private set; private var seed = Random.nextInt(1, 100000); private var banked = 0; private var last: MineSim? = null; var done = 0; private set
    /** Ce que la galerie en cours a donné de neuf : à poser dans la salle. */
    val bones = ArrayList<Int>(); val fossils = ArrayList<Int>()
    private var made = ""; private var recipe: ((Int) -> MineScene)? = null
    private fun recipe(): Pair<String, (Int) -> MineScene> {
        val tag = "$depth/$seed"; val r = recipe; if (r != null && made == tag) return tag to r
        val rnd = Random(seed); val b = book.hide(2, rnd); val f = book.hideFossil(rnd); val d = depth; val s = seed; made = tag
        return tag to { t: Int -> MineScene(MineSim(MinePlan(d, s, b, f), min(d, MineKinds.TOOLS - 1), s), MineLook.of(d), t, d, s) }.also { recipe = it }
    }
    fun prepare(stage: MineStage) { val (tag, make) = recipe(); stage.prepare(tag, make) }
    fun enter(stage: MineStage) { val (tag, make) = recipe(); stage.enter(tag, make) }
    fun score(sim: MineSim?) = banked + (if (sim != null && sim !== last) sim.score else 0)
    /** La galerie est finie : ses points sont acquis, on descend d'un étage. */
    fun bank(sim: MineSim) { if (sim === last) return; banked += sim.score; last = sim; done++; depth++; seed = Random.nextInt(1, 100000) }
}

internal class MineResult(val from: Int, val score: Int, val earned: Int, val record: Boolean, val best: Int)

private fun hallScene(ticket: Int) = MineScene(null, MineLook.ALL[0], ticket)
/** Heure de jeu (ms) : elle s'arrête pendant la pause. */
private fun playMs() = FramePacer.playTime() / 1_000_000L

@Composable
fun MineScreen(onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current
    val stage = remember { MineStage() }
    val renderer = remember { MineRenderer.prewarm(); MineRenderer(stage) }
    val view = remember { BallGlView(context, renderer) }
    val book = remember { MineBook.read(ChildData.text("mine_bones"), ChildData.int("mine_fossils", 0)) }
    val hud = remember { MineHud() }
    var phase by remember { mutableStateOf(MinePhase.MENU) }
    var deepest by remember { mutableIntStateOf(ChildData.int("mine_depth", 0)) }
    var run by remember { mutableStateOf(MineRun(deepest, book)) }
    var result by remember { mutableStateOf<MineResult?>(null) }
    var failed by remember { mutableStateOf(false) }
    var seen by remember { mutableStateOf(false) }; val poster = remember { PosterState() }

    /** La salle, telle que l'enfant l'a remplie ; [bones] et [fossils] viennent s'y poser. */
    fun showBook(bones: List<Int>, fossils: List<Int>) { stage.dino = if (bones.isEmpty()) book.shown else bones[0] / MineBones.PARTS; stage.bones = book.bones.copyOf(); stage.fossils = book.fossils; stage.arriving = bones.map { it % MineBones.PARTS }.toIntArray(); stage.arrivingFossils = fossils.toIntArray() }
    /** Fin de partie : score daté, pièces ; rien si on n'a encore rien cassé. */
    fun close(): MineResult? { val r = run; val score = r.score(stage.scene?.sim); if (score <= 0) return null; val had = HighScores.best(HighScores.Games.MINE); val record = HighScores.record(HighScores.Games.MINE, score) && had > 0; val earned = Rewards.mine(score, r.done); Settings.addCoins(earned); return MineResult(r.from, score, earned, record, maxOf(had, score)) }
    fun hall() { stage.release(); stage.menu = true; showBook(emptyList(), emptyList()); stage.open(::hallScene) }
    fun menu() { poster.reset(); GameMusic.stop(); result = null; phase = MinePhase.MENU; deepest = ChildData.int("mine_depth", 0); hall(); run = MineRun(deepest, book) }
    fun play(from: Int) { val r = if (run.from == from && run.done == 0 && run.score(null) == 0 && phase == MinePhase.MENU) run else MineRun(from, book); run = r; hud.reset(); result = null; r.enter(stage); phase = MinePhase.PLAY; GameMusic.playRes(context, R.raw.vv_m_works) }
    fun quit() { val r = close(); if (r == null) { menu(); return }; GameMusic.stop(); result = r; phase = MinePhase.END; hall(); SoundEngine.playVictory(); if (r.record) SoundEngine.playFanfare() }

    val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(lifecycle, view) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) { stage.release(); MineSounds.hush(); view.onPause() } else if (e == Lifecycle.Event.ON_RESUME) view.onResume() }
        lifecycle.lifecycle.addObserver(obs)
        onDispose { lifecycle.lifecycle.removeObserver(obs); view.onPause(); GameMusic.stop(); if (phase == MinePhase.PLAY) close() }
    }
    LaunchedEffect(Unit) { while (stage.scene == null) withFrameNanos { }; repeat(3) { withFrameNanos { } }; seen = true }
    LaunchedEffect(Unit) { MineSounds.load(); hall(); while (true) { delay(300); if (renderer.failed || stage.broken) failed = true } }
    // pendant qu'on regarde la salle, la première galerie se prépare : le jeu commence dès qu'on touche Jouer
    LaunchedEffect(run, phase) { if (phase == MinePhase.MENU) { while (stage.scene?.hall != true || !stage.current) delay(60); run.prepare(stage) } }
    BackHandler(enabled = phase == MinePhase.END) { menu() }
    val pause = rememberGamePause(phase == MinePhase.PLAY && !failed)
    LaunchedEffect(pause.open) { stage.release(); if (pause.open) MineSounds.hush() }
    KeepFullFrameRate(phase != MinePhase.MENU)
    LaunchedEffect(phase, run) { if (phase == MinePhase.PLAY) try { follow(context, stage, hud, run, book, ::showBook) } finally { MineSounds.hush() } }

    DarkEdges(true)
    Box(Modifier.bleed().fillMaxSize().background(Color(0xFF0B0806))) {
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
        // tant que rien n'est dessiné, la salle, floue et chaude, qui devient nette
        val veil by animateFloatAsState(if (seen) 0f else 1f, tween(450), label = "mine"); if (veil > 0.004f && poster.gone) MineOpening(veil)
        if (!poster.gone && !failed) PosterLayer({ MinePoster() }, stringResource(R.string.activity_mine), poster, Color(0xFF0B0806), { play(run.from) })
        if (phase == MinePhase.PLAY) Box(Modifier.fillMaxSize().pointerInput(run) {
            awaitPointerEventScope {
                while (true) {
                    // un seul doigt compte : le premier posé, puis celui qui reste
                    val p = awaitPointerEvent().changes.firstOrNull { it.pressed }
                    if (p == null) stage.release() else { stage.touch(p.position.x, p.position.y); hud.hand = false; hud.touched = playMs(); p.consume() }
                }
            }
        })
        Box(Modifier.fillMaxSize().unbleed()) {
            when {
                failed -> Box(Modifier.align(Alignment.Center).padding(24.dp).menuGlass(20.dp).padding(18.dp)) { QuizText(stringResource(R.string.ball_unsupported), maxSp = 20f, maxLines = 4) }
                phase == MinePhase.MENU -> MineMenu(deepest, run.from, poster, seen) { if (it != run.from) run = MineRun(it, book) }
                phase == MinePhase.PLAY -> MineHudLayer(hud)
                else -> result?.let { r -> MineEnd(r, onReplay = { play(r.from) }, onMenu = { menu() }, onOpenReward = onOpenReward) }
            }
            BackButton(onBack = { if (phase == MinePhase.MENU) onBack() else if (phase == MinePhase.PLAY && !failed) pause.show() else menu() })
        }
        if (phase == MinePhase.PLAY && hud.door && !hud.hand) MineDoorSign { Offset(stage.doorX, stage.doorY) }
        if (phase == MinePhase.PLAY && hud.hand) MineHand({ Offset(stage.manX, stage.manY) }) { Offset(stage.goalX, stage.goalY) }
        GamePauseMenu(pause, Color(0xFF6A4630), onRestart = { stage.release(); close(); play(run.from) }, onQuit = { quit() })
    }
}

/** Une partie, vue de l'écran : sons, vibrations, score, trouvailles à garder, passage d'un lieu à l'autre. */
private suspend fun follow(context: android.content.Context, stage: MineStage, hud: MineHud, run: MineRun, book: MineBook, show: (List<Int>, List<Int>) -> Unit) {
    fun keep() { ChildData.put("mine_bones" to book.toString()); ChildData.put("mine_fossils" to book.fossils) }
    var hall = false; var ready = false; var streak = 0; var lastTap = 0L; hud.touched = playMs()
    fun tap(now: Long) { if (now - lastTap > 70) { lastTap = now; Haptics.tap(context) } }
    while (!stage.current) withFrameNanos { }
    while (true) {
        withFrameNanos { }
        val now = playMs(); val here = stage.current; val sim = if (here) stage.scene?.sim else null
        while (true) {
            val e = stage.news.poll() ?: break
            when (e.type) {
                MineEvent.HIT -> MineSounds.crack()
                MineEvent.KNOCK -> { MineSounds.knock(e.a == 1); tap(now) }
                MineEvent.BREAK -> { MineSounds.burst(now, Rock.entries[e.a], streak++, sim?.times ?: 1); tap(now) }
                MineEvent.STREAK -> { MineSounds.streak(e.a); Haptics.success(context); hud.bang++ }
                MineEvent.LOAD -> MineSounds.load(now, e.a)
                MineEvent.DROP -> MineSounds.drop()
                MineEvent.LEAVE -> MineSounds.leave()
                MineEvent.BACK -> MineSounds.back()
                MineEvent.TIP -> { MineSounds.tip(); hud.bang++ }
                MineEvent.FOUND -> {
                    val what = e.a % 100; when (e.a / 100) { Hide.BONE -> if (!book.has(what)) { book.keep(what); run.bones.add(what); keep() }; Hide.FOSSIL -> if (book.fossils shr what and 1 == 0) { book.keepFossil(what); run.fossils.add(what); keep() } }
                    MineSounds.found(e.a / 100 == Hide.CHEST); Haptics.success(context)
                }
                MineEvent.JEWEL -> MineSounds.jewel(e.a)
                MineEvent.CLEAR -> { MineSounds.clear(); if (run.bones.isEmpty() && run.fossils.isEmpty()) Unit else stage.prepare("hall", ::hallScene) }
                MineEvent.OPEN -> { MineSounds.opens(); Haptics.success(context) }
                MineEvent.DONE -> {
                    val s = stage.scene?.sim; if (s != null) run.bank(s); streak = 0; ready = false; ChildData.put("mine_depth" to maxOf(run.depth, ChildData.int("mine_depth", 0))); SoundEngine.playWhoosh(); stage.release()
                    if (run.bones.isEmpty() && run.fossils.isEmpty()) run.enter(stage) else { show(run.bones, run.fossils); run.bones.clear(); run.fossils.clear(); hall = true; stage.menu = false; stage.enter("hall", ::hallScene) }
                }
                MineStage.LANDED -> { MineSounds.lands(e.a); Haptics.tap(context) }
                MineStage.WHOLE -> { MineSounds.whole(); Haptics.success(context) }
            }
        }
        // la salle : la galerie suivante se prépare pendant que les os se posent
        if (hall && here && stage.scene?.hall == true) { if (!ready) { ready = true; run.prepare(stage) } else if (stage.settled) { hall = false; run.enter(stage) } }
        MineSounds.work(now, sim != null && sim.working > 0f && !sim.done, sim?.tool ?: 0)
        if (sim != null) {
            val m = sim.times; if (hud.times != m) hud.times = m; if (sim.streak == 0) streak = 0
            val hand = !sim.done && stage.t > 1.0f && now - hud.touched > (if (sim.broken == 0 && run.done == 0) 1500 else 6500) && sim.working <= 0f; if (hand != hud.hand) hud.hand = hand
        } else { if (hud.hand) hud.hand = false; if (hud.times != 1) hud.times = 1; hud.touched = now }
        val door = sim != null && stage.doorOpen; if (door != hud.door) hud.door = door
        val total = run.score(sim ?: stage.scene?.sim); if (total != hud.score) hud.score = total
    }
}
