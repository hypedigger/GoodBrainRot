package com.goodbrainrot.app.ui.marble

import android.os.Handler
import android.os.Looper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.GameMusic
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.AgeRules
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.KeepFullFrameRate
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.unbleed
import kotlinx.coroutines.delay
import kotlin.math.hypot

// ===========================================================================
// « La machine à billes » — l'écran : la vue 3D dessous ; par-dessus, le choix (construire, défis, machines), la boîte à
// pièces, la course et la fin d'un défi. Ici aussi : les sons, la voix, et l'enregistrement des machines de chaque enfant.
// ===========================================================================
internal enum class MarblePhase { MENU, MINE, PUZZLES, MACHINES, PLAY, END }

/** Une machine ouverte : la sienne ([slot]), une machine du jeu ([machine]) ou un défi. */
internal class Opened(val slot: Int = -1, val machine: Machine? = null, val puzzle: Puzzle? = null) { val key: String? get() = if (machine != null) "r_${machine.id}" else if (slot >= 0) "$slot" else null }

/** Ce que les boutons affichent. */
@Stable
internal class MarbleHud {
    var canUndo by mutableStateOf(false); var canRedo by mutableStateOf(false); var running by mutableStateOf(false); var wide by mutableStateOf(false); var holding by mutableStateOf(false); var many by mutableStateOf(false); var raining by mutableStateOf(false)
    var chosen by mutableStateOf<Part?>(null); var at by mutableStateOf(Offset.Zero); var above by mutableStateOf(false); var binHot by mutableStateOf(false)
    /** Pièces encore dans la boîte d'un défi. */
    val left = mutableStateMapOf<Part, Int>()
    var hand by mutableStateOf(false); var note by mutableIntStateOf(0); var retry by mutableStateOf(false)
    /** Où est la vue 3D, et où est la boîte (pour y jeter une pièce). */
    var gl: LayoutCoordinates? = null; var box: LayoutCoordinates? = null
    /** Le doigt est-il au-dessus de la boîte ? */
    fun overBox(p: Offset): Boolean { val g = gl ?: return false; val b = box ?: return false; if (!g.isAttached || !b.isAttached) return false; val q = b.localPositionOf(g, p); return q.x >= 0f && q.y >= 0f && q.x <= b.size.width && q.y <= b.size.height }
}

/** Les machines d'un enfant et ses défis réussis, sur le disque. */
internal object MarbleStore {
    const val SLOTS = 12
    fun code(key: String): String? = ChildData.text("marble_m$key")?.takeIf { it.isNotEmpty() }
    /** Rangées de l'enfant qui ont une machine, la dernière touchée en tête. */
    val mine: List<Int> get() { val l = recent; return (l + (0 until SLOTS).filter { it !in l }).filter { code("$it") != null } }
    private val recent: List<Int> get() = (ChildData.text("marble_recent") ?: "").split(",").mapNotNull { it.toIntOrNull() }.filter { it in 0 until SLOTS }.distinct()
    fun save(key: String, code: String) { if (code(key) == code) return; ChildData.put("marble_m$key" to code); key.toIntOrNull()?.let { k -> ChildData.put("marble_recent" to (listOf(k) + (recent - k)).joinToString(",")) } }
    fun forget(key: String) = ChildData.put("marble_m$key" to null)
    val done: Set<Int> get() = ChildData.set("marble_done").mapNotNull { it.toIntOrNull() }.toSet()
    fun win(i: Int) = ChildData.put("marble_done" to ChildData.set("marble_done") + "$i")
    /** Défis proposés : ceux de son âge ; les suivants s'ouvrent quand un groupe est fini. */
    fun open(stage: Int): List<Puzzle> { val d = done; var s = stage; while (s < 2 && Puzzles.ALL.all { it.stage > s || it.index in d }) s++; return Puzzles.ALL.filter { it.stage <= s } }
}

internal val MODE_HELP = intArrayOf(R.string.marble_help_build, R.string.marble_help_puzzle, R.string.marble_help_notes)
internal fun marbleName(p: Part): Int = when (p) {
    Part.START -> R.string.marble_p_start; Part.RAIL -> R.string.marble_p_rail; Part.LONG -> R.string.marble_p_long; Part.RAMP -> R.string.marble_p_ramp; Part.TURN -> R.string.marble_p_turn; Part.JUMP -> R.string.marble_p_jump
    Part.LOOP -> R.string.marble_p_loop; Part.SPIRAL -> R.string.marble_p_spiral; Part.TUBE -> R.string.marble_p_tube; Part.FUNNEL -> R.string.marble_p_funnel; Part.SPLIT -> R.string.marble_p_split; Part.LIFT -> R.string.marble_p_lift
    Part.SEESAW -> R.string.marble_p_seesaw; Part.MILL -> R.string.marble_p_mill; Part.TRAMP -> R.string.marble_p_tramp; Part.PEG -> R.string.marble_p_peg; Part.DOMINO -> R.string.marble_p_domino; Part.GATE -> R.string.marble_p_gate
    Part.BELL -> R.string.marble_p_bell; Part.BAR -> R.string.marble_p_bar; Part.CHIMES -> R.string.marble_p_chimes; Part.BUCKET -> R.string.marble_p_bucket
}
internal fun machineName(m: Machine): Int = when (m.id) { "descent" -> R.string.marble_m_descent; "chimes" -> R.string.marble_m_chimes; "dominoes" -> R.string.marble_m_dominoes; "loops" -> R.string.marble_m_loops; "endless" -> R.string.marble_m_endless; else -> R.string.marble_m_fountain }

@Composable
fun MarbleScreen(onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current; val rules = remember { AgeRules.of(Profiles.current().age).marbles }
    val stage = remember { MarbleStage().also { it.helpful = rules.easy } }; val renderer = remember { MarbleRenderer.prewarm(); MarbleRenderer(context.applicationContext, stage) }; val view = remember { MarbleGlView(context, renderer) }
    val pics = remember { mutableStateMapOf<String, ImageBitmap>() }; val hud = remember { MarbleHud() }
    var phase by remember { mutableStateOf(MarblePhase.MENU) }; var open by remember { mutableStateOf(Opened()) }; var earned by remember { mutableIntStateOf(0) }; var round by remember { mutableIntStateOf(0) }; var failed by remember { mutableStateOf(false) }
    val kit = remember { Part.entries.filter { it.stage <= rules.kit }.sortedBy { it.group } }

    fun keep() { val s = stage.saved ?: return; if (s.key.isNotEmpty()) MarbleStore.save(s.key, s.code) }
    val lifecycle = LocalLifecycleOwner.current
    DisposableEffect(lifecycle, view) {
        val main = Handler(Looper.getMainLooper()); renderer.onPicture = { k, b -> main.post { pics[k] = b.asImageBitmap() } }
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) { keep(); MarbleSound.quiet(); view.setPreserveEGLContextOnPause(!renderer.failed); view.onPause() } else if (e == Lifecycle.Event.ON_RESUME) view.onResume() }
        lifecycle.lifecycle.addObserver(obs)
        onDispose { keep(); lifecycle.lifecycle.removeObserver(obs); view.onPause(); renderer.onPicture = null; MarbleSound.quiet(); GameMusic.stop(); Tts.stop() }
    }
    fun show() { val b = Machines.ALL[ChildData.int("marble_show", 0).mod(Machines.ALL.size)].board(); stage.post { stage.open(b, MarbleStage.Mode.SHOW) } }
    fun photos(p: MarblePhase) {
        renderer.forgetPhotos()
        when (p) {
            MarblePhase.MENU -> { renderer.photo("menu0", MarbleStore.mine.firstOrNull()?.let { MarbleStore.code("$it") }?.let { Board.decode(it) } ?: Machines.ALL[3].board()); renderer.photo("menu1", Puzzles.ALL[9].solved()); renderer.photo("menu2", Machines.ALL[5].board()) }
            MarblePhase.MINE -> for (i in MarbleStore.mine) MarbleStore.code("$i")?.let { renderer.photo("m$i", Board.decode(it)) }
            MarblePhase.MACHINES -> for (m in Machines.ALL) renderer.photo("r_${m.id}", MarbleStore.code("r_${m.id}")?.let { Board.decode(it) } ?: m.board())
            MarblePhase.PUZZLES -> for (z in MarbleStore.open(rules.kit)) renderer.photo("z${z.index}", z.board())
            else -> {}
        }
    }
    LaunchedEffect(Unit) { MarbleSound.prepare(); show(); photos(MarblePhase.MENU); for (p in kit) renderer.icon(p, if (p == Part.BELL) 2 else 0) }
    LaunchedEffect(Unit) { while (true) { delay(1000); failed = renderer.failed; keep() } }

    fun list(p: MarblePhase) {
        keep(); val from = phase; Tts.stop(); GameMusic.stop(); MarbleSound.quiet(); phase = p; round++; photos(p)
        if (from == MarblePhase.PLAY || from == MarblePhase.END) { stage.post { stage.padL = 0f; stage.padT = 0f; stage.padR = 0f; stage.padB = 0f }; show() }
    }
    /** Dit une explication la première fois ; ensuite, il suffit de toucher son bandeau. */
    fun once(k: Int) { if (!ChildData.flag("marble_said$k")) { ChildData.put("marble_said$k" to true); Tts.speak(context.getString(MODE_HELP[k])) } }
    fun play(o: Opened) {
        keep(); open = o; hud.running = false; hud.chosen = null; hud.retry = false; hud.left.clear(); hud.wide = false; hud.hand = false; phase = MarblePhase.PLAY; round++; renderer.forgetPhotos(); stage.news.clear()
        val z = o.puzzle; val b = if (z != null) z.board() else o.key?.let { MarbleStore.code(it) }?.let { Board.decode(it) } ?: o.machine?.board() ?: Board.fresh()
        if (z != null) { for ((p, n) in z.box) hud.left[p] = n; for ((p, _) in z.box) if (p !in kit) renderer.icon(p, z.dial(p)) }
        val near = if (z == null && o.machine == null && o.key?.let { MarbleStore.code(it) } == null) rules.near else 1f; hud.hand = z != null && z.index == 0 && z.index !in MarbleStore.done || z == null && o.machine == null && !ChildData.flag("marble_built")
        stage.post { stage.closer = near; stage.open(b, MarbleStage.Mode.BUILD, if (z != null && rules.hint <= 0f) z.script.missing else emptyList(), o.key ?: "") }; GameMusic.playRes(context, R.raw.gz_lofi)
        if (z == null) { if (o.machine == null) once(0) } else once(if (z.notes > 0) 2 else 1)
    }
    fun back() { when (phase) { MarblePhase.MENU -> onBack(); MarblePhase.MINE, MarblePhase.MACHINES, MarblePhase.PUZZLES -> list(MarblePhase.MENU); else -> if (hud.running && open.puzzle == null) stage.post { stage.stop() } else list(if (open.puzzle != null) MarblePhase.PUZZLES else if (open.machine != null) MarblePhase.MACHINES else MarblePhase.MINE) } }
    BackHandler(enabled = phase != MarblePhase.MENU) { back() }
    KeepFullFrameRate(hud.running || phase == MarblePhase.END)

    // ce qui se passe sur le panneau : sons, voix, vibrations, boutons
    LaunchedEffect(phase, round) {
        val said = HashSet<Part>(); var idle = 0f; var tries = 0; var lastNs = 0L; var ending = 0f; var won = false; val z = open.puzzle
        // après la réussite : la fête, puis la pluie de billes, puis la suite (ou tout de suite, d'un doigt)
        var fest = 0f; var poured = false; var linger = 0f
        while (phase == MarblePhase.PLAY) {
            val now = withFrameNanos { it }; val dt = if (lastNs == 0L) 0f else ((now - lastNs) / 1e9f).coerceAtMost(0.1f); lastNs = now; val run = stage.mode == MarbleStage.Mode.RUN
            if (hud.canUndo != stage.canUndo) hud.canUndo = stage.canUndo; if (hud.canRedo != stage.canRedo) hud.canRedo = stage.canRedo; if (hud.wide != stage.wide) hud.wide = stage.wide; if (hud.holding != stage.holding) hud.holding = stage.holding; if (hud.chosen != stage.chosenPart) hud.chosen = stage.chosenPart
            if (hud.running != run) { hud.running = run; if (!run) { MarbleSound.quiet(); GameMusic.playRes(context, R.raw.gz_lofi) } }
            if (hud.chosen != null) { val y = stage.chosenY; hud.above = y < 0f; val o = Offset(stage.chosenX, kotlin.math.abs(y)); if ((o - hud.at).getDistance() > 0.5f) hud.at = o }
            val sim = stage.sim; val b = if (run) sim?.balls?.getOrNull(stage.follow) else null; if (run && b != null && b.moving && b.air < 0.05f) MarbleSound.roll(b.on, b.speed) else if (run && b != null && b.mode == Marble.Mode.GUIDE) MarbleSound.roll(if (b.piece >= 0 && sim!!.pieces[b.piece].part == Part.TUBE) Stuff.GLASS else Stuff.WOOD, b.speed) else if (run) MarbleSound.roll(null, 0f)
            if (MARBLE_SOUNDS_NEW) MarbleSound.frame(if (run) sim else null)
            if (run && sim != null) { val m = sim.balls.size > 1; if (hud.many != m && !stage.raining) hud.many = m }; if (hud.raining != stage.raining) hud.raining = stage.raining
            if (!run && z != null && !won) { idle += dt; if (rules.hint > 0f && (idle > rules.hint || tries >= 2) && stage.hints.isEmpty()) stage.hints = z.script.missing }
            while (true) {
                val e = stage.news.poll() ?: break
                when (e.what) {
                    News.PICK -> { MarbleSound.pick(); Haptics.tap(context); hud.hand = false; idle = 0f; e.part?.let { if (said.add(it)) Tts.speak(context.getString(marbleName(it))) } }
                    News.SNAP -> { MarbleSound.snap(); Haptics.tap(context) }
                    News.DROP -> { MarbleSound.drop(e.a == 1); hud.hand = false; idle = 0f }
                    News.GONE -> MarbleSound.gone()
                    News.TURN -> { MarbleSound.turn(); Haptics.tap(context) }
                    News.DIAL -> MarbleSound.dial(e.part, e.a)
                    News.SELECT -> { MarbleSound.pick(); if (e.part != null && said.add(e.part)) Tts.speak(context.getString(marbleName(e.part))) }
                    News.CHANGED -> if (z != null) { val on = stage.board.pieces.toList().filter { !it.fixed }.groupingBy { it.part }.eachCount(); for ((p, n) in z.box) hud.left[p] = n - (on[p] ?: 0) }
                    News.STARTED -> { hud.running = true; hud.retry = false; GameMusic.stop(); Tts.stop(); ending = 0f; fest = 0f; poured = false; linger = 0f; Haptics.success(context); ChildData.put("marble_built" to true) }
                    News.SIM -> { val v = e.e!!; MarbleSound.event(v, stage.sim?.pieces?.getOrNull(v.piece)?.part); if ((v.ev == Ev.TRAMP || v.ev == Ev.BUCKET) && !stage.raining) Haptics.tap(context) }
                    News.OVER -> { if (z == null && e.a > 0) fest = 0.0001f else ending = 0.0001f; if (z == null && e.a > 0) { stage.post { stage.view(true); stage.party() }; MarbleSound.good(); Haptics.success(context) } }
                    News.UNSELECT -> {}
                }
            }
            if (run && z != null && !won && sim != null && z.won(sim)) {
                won = true; stage.post { stage.party() }; MarbleSound.win(); Haptics.success(context); val first = z.index !in MarbleStore.done; earned = Rewards.marblePuzzle(z.stage, first); Settings.addCoins(earned); if (first) MarbleStore.win(z.index)
                fest = 0.0001f
            }
            if (fest > 0f) {
                fest += dt; if (fest > 1f && !poured && run) { poured = true; MarbleSound.rain(); stage.post { stage.rain(z != null) } }; if (poured && stage.rained) linger += dt
                if (!run || poured && (stage.skip || linger > 0.8f)) { MarbleSound.quiet(); fest = 0f; poured = false; linger = 0f; if (z != null) { phase = MarblePhase.END; return@LaunchedEffect } else if (run) stage.post { stage.stop() } }
            }
            if (run && ending > 0f && !won) { ending += dt; if (ending > (if (z == null) 3.4f else 1.3f)) { ending = 0f; stage.post { stage.stop() }; if (z != null) { tries++; hud.retry = true; Tts.speak(context.getString(R.string.marble_retry)) } } }
        }
    }

    Box(Modifier.bleed().fillMaxSize().background(Color(0xFFF4E9D6))) {
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
        if (phase == MarblePhase.PLAY) Box(Modifier.fillMaxSize().onGloballyPositioned { hud.gl = it }.pointerInput(round) { hands(stage, hud) })
        Box(Modifier.fillMaxSize().unbleed()) {
            when {
                failed -> Box(Modifier.align(Alignment.Center).padding(24.dp).menuGlass(20.dp).padding(18.dp)) { QuizText(stringResource(R.string.ball_unsupported), maxSp = 20f, maxLines = 4) }
                phase == MarblePhase.MENU -> MarbleMenu(stage, pics) { MarbleSound.ui(); list(arrayOf(MarblePhase.MINE, MarblePhase.PUZZLES, MarblePhase.MACHINES)[it]) }
                phase == MarblePhase.MINE -> MarbleMine(pics, onOpen = { MarbleSound.ui(); play(Opened(slot = it)) }) { i -> MarbleStore.forget("$i"); pics.remove("m$i"); round++ }
                phase == MarblePhase.PUZZLES -> MarblePuzzles(pics, MarbleStore.open(rules.kit)) { MarbleSound.ui(); play(Opened(puzzle = it)) }
                phase == MarblePhase.MACHINES -> MarbleMachines(pics) { MarbleSound.ui(); ChildData.put("marble_show" to Machines.ALL.indexOf(it)); play(Opened(machine = it)) }
                phase == MarblePhase.PLAY -> MarblePlayLayer(hud, stage, open, kit, pics) { MarbleSound.undo() }
                else -> open.puzzle?.let { p -> val all = MarbleStore.open(rules.kit); val next = all.firstOrNull { it.index > p.index } ?: all.first(); MarbleEnd(p, earned, onList = { list(MarblePhase.PUZZLES) }, onNext = { play(Opened(puzzle = next)) }, onOpenReward = onOpenReward) }
            }
            BackButton(onBack = ::back)
        }
    }
}

/** Les doigts sur le panneau : une pièce se soulève et se déplace, le vide fait glisser la vue, deux doigts l'approchent, une tape choisit. */
private suspend fun PointerInputScope.hands(stage: MarbleStage, hud: MarbleHud) {
    val slop = 9.dp.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false); val from = down.position; var at = from; var moved = false; var two = false; var spread = 0f; val took = java.util.concurrent.atomic.AtomicBoolean(false)
        while (true) {
            val e = awaitPointerEvent(); val on = e.changes.filter { it.pressed }; e.changes.forEach { it.consume() }; if (on.isEmpty()) break
            if (on.size >= 2) {
                val c = Offset((on[0].position.x + on[1].position.x) / 2f, (on[0].position.y + on[1].position.y) / 2f); val s = hypot(on[0].position.x - on[1].position.x, on[0].position.y - on[1].position.y).coerceAtLeast(20f)
                if (!two) { two = true; moved = true; stage.post { if (took.getAndSet(false)) stage.cancel() } } else { val d = c - at; val k = s / spread; stage.post { stage.zoom(k); stage.pan(d.x, d.y) } }
                spread = s; at = c; continue
            }
            val p = on[0].position; if (two) { at = p; continue }
            if (!moved && (p - from).getDistance() > slop) { moved = true; stage.post { took.set(stage.lift(from.x, from.y)) } }
            if (moved) { val d = p - at; val bin = hud.overBox(p); hud.binHot = bin && took.get(); stage.post { if (took.get()) stage.drag(p.x, p.y, bin) else stage.pan(d.x, d.y) } }
            at = p
        }
        hud.binHot = false; val tap = !moved; stage.post { if (took.get()) stage.drop() else if (tap) stage.tap(from.x, from.y) }
    }
}
