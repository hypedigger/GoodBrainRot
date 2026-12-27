package com.goodbrainrot.app.ui.sleuth

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.GameMusic
import com.goodbrainrot.app.audio.Instruments
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.HighScores
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.DarkEdges
import com.goodbrainrot.app.ui.EndButton
import com.goodbrainrot.app.ui.EndIcon
import com.goodbrainrot.app.ui.KeepFullFrameRate
import com.goodbrainrot.app.ui.PaperRain
import com.goodbrainrot.app.ui.PaperTitle
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.RewardParty
import com.goodbrainrot.app.ui.RewardStrip
import com.goodbrainrot.app.ui.Routes
import com.goodbrainrot.app.ui.RunRewardParty
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.forest.forestPainting
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.quizStar
import com.goodbrainrot.app.ui.shopGoals
import com.goodbrainrot.app.ui.toy.ToyView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

/** Les moments d'une enquête. */
private enum class Scene { BOARD, INTRO, MYSTERY, HINT, SURPRISE, CLUE, BOOK, CAUGHT, LETTER, CAKE, PARTY, QUESTION, END }
private val LEAF = Brush.verticalGradient(listOf(Color(0xFF86AC52), Color(0xFF55853A))); private val PAPER = Color(0xFFFBF1DA)
/** Un échelon imposé, pour les essais automatiques seulement (adb shell setprop log.tag.SleuthLevel3 DEBUG). */
private val tried: Int? get() = (1..Case.LEVELS).firstOrNull { android.util.Log.isLoggable("SleuthLevel$it", android.util.Log.DEBUG) }
/** Pour les mêmes essais : toutes les affaires ouvertes (log.tag.SleuthAll). */
internal val everything: Boolean get() = android.util.Log.isLoggable("SleuthAll", android.util.Log.DEBUG)
private val TAPS get() = MutableInteractionSource()

/** Les affaires dont la fête se regarde un peu plus longtemps : un concert, une danse, un spectacle. */
private val SHOWS = setOf(Affair.CARROTS, Affair.BELL, Affair.GHOST, Affair.LIBRARY, Affair.SOCKS, Affair.PARTY)

/** Les airs joués d'un bout à l'autre pendant la fête : le concert de carottes, la valse du fantôme. */
private val TUNES = setOf("eq_concert", "eq_waltz")

/** Drôles d'enquêtes : douze affaires ; ce que l'enfant lit lui dit où chercher et qui écarter. */
@Composable
fun SleuthScreen(onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current; val talk = remember { Speech.of(Tts.currentLocale().language) }; val scope = rememberCoroutineScope()
    var level by remember { mutableIntStateOf(tried ?: SleuthProgress.level) }
    fun draw(a: Affair): Case { val r = Random(System.nanoTime()); val last = SleuthProgress.last(a); while (true) { val c = Case.of(level, r.nextInt(1_000_000).toLong(), a); if (c.suspects[c.culprit].folk.name != last) return c } }
    remember { if (android.util.Log.isLoggable("SleuthAlmost", android.util.Log.DEBUG)) SleuthProgress.almost() }
    // la toute première fois, on entre droit dans l'histoire ; ensuite, le tableau des enquêtes
    val fresh = remember { SleuthProgress.cases == 0 && !everything }; var run by remember { mutableIntStateOf(if (fresh) 1 else 0) }; var case by remember { mutableStateOf(draw(Affair.CAKE)) }; var won by remember { mutableIntStateOf(-1) }
    var at by remember { mutableStateOf(if (fresh) Scene.INTRO else Scene.BOARD) }; var step by remember { mutableIntStateOf(0) }; var known by remember { mutableIntStateOf(0) }      // known : indices déjà lus
    val folded = remember { mutableStateListOf<Boolean>() }; val opened = remember { mutableStateListOf<Spot>() }; val helped = remember { mutableStateMapOf<String, Boolean>() }; val read = remember { mutableStateMapOf<String, Boolean>() }
    var wrong by remember { mutableIntStateOf(0) }; var surprise by remember { mutableStateOf("") }; var peek by remember { mutableStateOf(false) }; var relit by remember { mutableIntStateOf(-1) }; var idle by remember { mutableIntStateOf(0) }; var hidden by remember { mutableStateOf<Spot?>(null) }; var first by remember { mutableStateOf(true) }
    var coins by remember { mutableIntStateOf(0) }; var stars by remember { mutableIntStateOf(0) }
    var colours by remember { mutableStateOf(SleuthProgress.colours) }
    val reader = remember { Reader(talk.words, scope) { helped[it] = true } }

    val scene = remember { SleuthScene { n -> forestPainting(context, n) } }; val view = remember { ToyView(context, scene) }
    var ready by remember { mutableStateOf(false) }; var failed by remember { mutableStateOf(false) }
    KeepFullFrameRate(); DarkEdges()
    val owner = LocalLifecycleOwner.current
    val band = remember { mutableIntStateOf(0) }      // l'air que jouent les amis : la musique du jeu se tait pour lui
    DisposableEffect(owner) {
        scene.sound = { k, v, r -> when (k) { "note" -> Instruments.xylophone.play(r.toDouble(), v); in TUNES -> { band.intValue = Sfx.playEx(k, v, r, 3); if (band.intValue != 0) GameMusic.stop() }; else -> Sfx.play(k, v, r) } }; Sfx.prefer("eq_", "vv_", "gz_", "rl_paper", "rl_wood", "br_squeeze", "bv_", "rl_glass", "rl_plush")
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) { view.onPause(); reader.stop(); Sfx.stopStream(band.intValue) }; if (e == Lifecycle.Event.ON_RESUME) view.onResume() }
        owner.lifecycle.addObserver(obs); GameMusic.playRes(context, R.raw.gz_lofi)
        onDispose { owner.lifecycle.removeObserver(obs); view.onPause(); scene.sound = { _, _, _ -> }; scene.close(); Sfx.stopStream(band.intValue); GameMusic.stop(); Tts.stop() }
    }
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { Instruments.xylophone.preload(context) } }
    // une affaire commence : on attend que les deux amis soient là, puis la lampe s'éteint
    LaunchedEffect(run) {
        scene.golden = SleuthProgress.won(0); if (run == 0) { scene.rest(); var w = 0; while (!scene.failed && !scene.ready && w < 25000) { delay(40); w += 40 }; failed = scene.failed; ready = true; return@LaunchedEffect }
        ready = false; at = Scene.INTRO; step = 0; known = 0; wrong = 0; peek = false; relit = -1; hidden = null; first = true; opened.clear(); helped.clear(); read.clear(); folded.clear(); repeat(case.suspects.size) { folded.add(false) }
        scene.chosen = -1; scene.unfoldAll(); scene.play(case); var w = 0; while (!scene.failed && !scene.present && w < 25000) { delay(40); w += 40 }
        failed = scene.failed; ready = true; if (failed) return@LaunchedEffect
        scene.intro(); var shown = 0; while (!scene.gone && at == Scene.INTRO && shown < 15000) { delay(60); shown += 60 }
        if (at == Scene.INTRO) { if (!scene.gone) android.util.Log.w("Sleuth", "intro cut short: ${case.affair}"); at = Scene.MYSTERY }     // jamais un enfant devant une scène muette
    }
    LaunchedEffect(at, step, run) { idle = 0; while (true) { delay(1000); idle++ } }

    fun open(a: Affair) { level = tried ?: SleuthProgress.level; case = draw(a); at = Scene.INTRO; won = -1; run++ }
    fun board() { reader.stop(); peek = false; scene.rest(); at = Scene.BOARD }
    fun start(k: Int) { step = k; idle = 0; at = Scene.HINT; if (case.steps[k] == Step.SEARCH) scene.seek() else scene.talk() }
    fun hint(): String { val c = case; return if (c.steps[step] == Step.SEARCH) talk.hint(c.level, c.spots[step]!!, c.away[step]) else talk.who(c.level, c.witness) }
    fun letter() = talk.letter(case.level, case.affair, hidden)
    fun openBook() { relit = -1; at = Scene.BOOK; scene.book() }
    fun touch(x: Float, y: Float) {
        idle = 0; val t = scene.pick(x, y) ?: return; Haptics.tap(context)
        if (at == Scene.CAKE) { val s = (t as? Touch.At)?.spot; if (s == null) { scene.tickle(t == Touch.Witness); return }
            if (s == hidden) { read[letter().joinToString(" ")] = true; scene.feast(s); at = Scene.PARTY } else { wrong++; surprise(scene, scope, s, case, opened.size, talk, { surprise = it }, { at = it }, Scene.CAKE); opened.add(s) }; return }
        if (at != Scene.HINT) return
        if (case.steps[step] == Step.WITNESS) { when (t) {
            Touch.Witness -> { read[hint()] = true; scene.speak(true, 2.8f); known = step + 1; at = Scene.CLUE }
            Touch.Sleeper -> { wrong++; scene.speak(false, 1.6f); surprise = talk.nothing; at = Scene.SURPRISE; scope.launch { delay(2600); if (at == Scene.SURPRISE) { scene.talk(); at = Scene.HINT } } }
            else -> {} }; return }
        when (t) { is Touch.At -> if (t.spot == case.affair.home) scene.rattle(t.spot) else if (t.spot == case.spots[step]) { read[hint()] = true; opened.add(t.spot); scene.look(t.spot, true, Joke.FROG); at = Scene.SURPRISE; surprise = ""; scope.launch { delay(1700); known = step + 1; at = Scene.CLUE } } else { wrong++; surprise(scene, scope, t.spot, case, opened.size, talk, { surprise = it }, { at = it }, Scene.HINT); opened.add(t.spot) }
            Touch.Witness, Touch.Sleeper -> scene.tickle(t == Touch.Witness) }
    }
    // le carnet : l'enfant rabat ceux qui ne vont pas
    fun solved() = case.suspects.indices.all { folded.getOrNull(it) == (case.against(it, known) >= 0) }
    fun tapCard(i: Int) {
        idle = 0; if (peek && !folded[i]) { scene.protest(i, Part.HEAD); return }
        if (at != Scene.BOOK) return
        if (folded[i]) { if (!solved()) { folded[i] = false; scene.fold(i, false) }; return }
        if (known == case.clues.size && solved()) { at = Scene.CAUGHT; scene.chosen = i; scene.caught(i); hidden = case.goal(opened.toSet()); scope.launch { delay(1500); scene.reveal(); delay(2700); at = Scene.LETTER }; return }
        if (case.against(i, known) >= 0) { folded[i] = true; scene.fold(i, true); relit = -1; Haptics.tap(context); if (solved()) scope.launch { delay(350); Sfx.play("vv_star", 0.5f) } }
        else { wrong++; relit = known - 1; val clue = case.clues[relit]; scene.fold(i, true); scope.launch { delay(420); scene.protest(i, clue.part) } }
    }
    fun next() {
        idle = 0; reader.stop(); Sfx.play("vv_pick1", 0.5f, 1.1f)
        when (at) {
            Scene.MYSTERY -> { read[talk.mystery(case.level, case.affair)] = true; start(0) }
            Scene.CLUE -> { read[talk.clue(case.level, case.clues[known - 1])] = true; openBook() }
            Scene.BOOK -> if (peek) { peek = false; start(step) } else start(step + 1)
            Scene.LETTER -> { val h = hidden; if (h == null) { read[letter().joinToString(" ")] = true; scene.feast(null); at = Scene.PARTY } else { at = Scene.CAKE; scene.hunt() } }
            else -> {}
        }
    }
    LaunchedEffect(at) { if (at == Scene.PARTY) { delay(if (case.affair in SHOWS) 9500 else 6500); if (at == Scene.PARTY) at = Scene.QUESTION } }
    LaunchedEffect(at) { if (band.intValue == 0 || at == Scene.PARTY) return@LaunchedEffect; if (at == Scene.QUESTION) Sfx.setStreamVolume(band.intValue, 0.3f) else { Sfx.stopStream(band.intValue); band.intValue = 0; GameMusic.playRes(context, R.raw.gz_lofi) } }
    fun answer(ok: Boolean) { if (!ok) { wrong++; first = false; return }; read[talk.question(case.affair)] = true
        val alone = if (read.isEmpty()) 0f else read.keys.count { helped[it] != true } / read.size.toFloat(); val self = read.keys.count { helped[it] != true }
        stars = 1 + (if (first) 1 else 0) + (if (alone >= 0.5f) 1 else 0); coins = Rewards.sleuth(self); Settings.addCoins(coins); HighScores.record(HighScores.Games.SLEUTH, self); won = SleuthProgress.finish(case.affair, stars, wrong, alone, case.suspects[case.culprit].folk); scene.gift = won; Sfx.play("vv_fanfare2", 0.6f); at = Scene.END }
    val home = run > 1 || SleuthProgress.cases != 0 || everything      // le tableau existe dès la première affaire résolue
    BackHandler(at != Scene.BOARD && home) { board() }; BackHandler(peek) { next() }
    // pour les essais automatiques seulement (adb shell setprop log.tag.SleuthCase DEBUG) : ce que le jeu attend
    if (android.util.Log.isLoggable("SleuthCase", android.util.Log.DEBUG)) LaunchedEffect(at, step, known, run) { while (true) { delay(400); val c = case; val p = FloatArray(2)
        fun place(s: Spot?): String { if (s == null) return "0.5,0.5"; val q = scene.at(s); return if (scene.where(q[0], q[1], q[2], p)) "${p[0]},${p[1]}" else "0.5,0.5" }
        val go = if (at == Scene.BOARD) "0.5,0.5" else if (at == Scene.CAKE) place(hidden) else if (c.steps[step] == Step.SEARCH) place(c.spots[step]) else scene.friend().let { q -> scene.where(q[0], q[1], q[2], p); "${p[0]},${p[1]}" }
        android.util.Log.d("SleuthCase", "at=$at;level=${c.level};go=$go;bad=${place(c.affair.site.spots.first { it !in c.spots && it != hidden })};no=${c.suspects.indices.filter { c.against(it, known) >= 0 && folded[it] == false }.joinToString("|") { talk.folk(c.suspects[it].folk) }};ok=${c.left(known).filter { it != c.culprit }.joinToString("|") { talk.folk(c.suspects[it].folk) }};ans=${talk.answers(c.affair).firstOrNull() ?: talk.place(hidden)};affair=${c.affair}") } }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth; val h = maxHeight; val wide = w > h; val big = minOf(w, h) >= 560.dp; val low = h < 420.dp; val small = minOf(w, h) < 380.dp
        val sp = (if (big) 40f else 29f) - (case.level - 1).coerceAtMost(2) * (if (big) 2.5f else 2f) + (if (case.level == 1) 4f else 0f); val floor = if (big) 34f else if (small) 21f else 24f
        Box(Modifier.bleed().fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF2A1A12), Color(0xFF5E3E28), Color(0xFF2E3A22))))) {
            if (!failed) AndroidView(factory = { view.also { it.onResume() } }, modifier = Modifier.fillMaxSize())
            val go by rememberUpdatedState<(Float, Float) -> Unit> { x, y -> touch(x, y) }; val moving = at == Scene.HINT || at == Scene.CAKE || at == Scene.MYSTERY; val free by rememberUpdatedState(moving)
            Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitEachGesture { val d = awaitFirstDown(); var moved = false; var last = d.position; if (at == Scene.INTRO && ready) scene.skipIntro()
                while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == d.id } ?: break; if (!c.pressed) break; last = c.position; if (!moved && hypot(last.x - d.position.x, last.y - d.position.y) > 14.dp.toPx()) moved = true; if (moved && free) { scene.finger(last.x / size.width, last.y / size.height); idle = 0; c.consume() } }
                scene.lift(); if (!moved && free) go(d.position.x / size.width, d.position.y / size.height) } })
            val veil by animateFloatAsState(if (ready && !failed) 0f else 1f, tween(500), label = "veil")
            if (veil > 0.01f) Box(Modifier.fillMaxSize().graphicsLayer { alpha = veil }.background(Brush.radialGradient(listOf(Color(0xFF7A5334), Color(0xFF2A1A12)))), contentAlignment = Alignment.Center) { Glass(Modifier.size(96.dp)) }
        }
        val all = LocalView.current
        LaunchedEffect(at == Scene.INTRO, at == Scene.PARTY, at == Scene.CAUGHT, at == Scene.BOARD) { if (at == Scene.BOARD || at == Scene.INTRO || at == Scene.PARTY || at == Scene.CAUGHT) scene.room = floatArrayOf(0f, 0f, 1f, 1f) }
        /** Le bandeau de lecture : la phrase, le haut-parleur, et la suite. */
        @Composable fun Strip(text: String, keys: List<String> = emptyList(), onNext: (() -> Unit)?, bubble: Boolean = false) = Box(Modifier.fillMaxSize().padding(10.dp), contentAlignment = Alignment.BottomCenter) {
            Row(Modifier.widthIn(max = if (big) 860.dp else 620.dp).then(if (wide) Modifier else Modifier.fillMaxWidth()).onGloballyPositioned { if (all.height > 0) scene.room = floatArrayOf(0f, 0f, 1f, (it.boundsInWindow().top / all.height).coerceIn(0.5f, 1f)) }
                .heightIn(min = if (big) 112.dp else if (low) 74.dp else 92.dp).quizPaper(if (bubble) 211 else 207, 24.dp, color = if (bubble) Color(0xFFFFFDF6) else PAPER, lift = 6.dp).padding(horizontal = if (big) 20.dp else 13.dp, vertical = if (low) 6.dp else 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (big) 18.dp else 12.dp)) {
                SayButton(if (big) 64.dp else 48.dp, stringResource(R.string.sleuth_listen)) { reader.line(text); idle = 0 }
                ReadText(text, reader, colours, sp, Modifier.weight(1f, fill = !wide), floor, if (low || text.length <= 22) 2 else 3, keys)
                if (onNext != null) Next(if (big) 72.dp else 56.dp, stringResource(R.string.sleuth_next), onNext)
            }
        }
        if (ready && !failed) when (at) {
            Scene.INTRO, Scene.PARTY, Scene.CAUGHT -> {}
            Scene.BOARD -> Board(talk, reader, colours, wide, big, low, small) { open(it) }
            Scene.MYSTERY -> Strip(talk.mystery(case.level, case.affair), onNext = { next() })
            Scene.HINT -> { val t = hint(); Strip(t, if (idle >= 15) talk.last(t) else emptyList(), null) }
            Scene.CAKE -> { val t = talk.task(case.level, case.affair, hidden); Strip(t, if (idle >= 15) talk.last(t) else emptyList(), null) }
            Scene.SURPRISE -> if (surprise.isNotEmpty()) Strip(surprise, onNext = null, bubble = true)
            Scene.CLUE -> { val q = case.clues[known - 1]; Strip(talk.clue(case.level, q), if (idle >= 15) talk.keys(q) else emptyList(), { next() }, case.steps[step] == Step.WITNESS) }
            Scene.BOOK -> Notebook(case, talk, reader, colours, known, folded, relit, idle >= 15, wide, big, low, small, (if (big) 34f else 24f), scene, if (solved() && known < case.clues.size || peek) ({ next() }) else null, known == case.clues.size && solved(), ::tapCard)
            Scene.LETTER -> Letter(letter(), reader, colours, sp * 0.92f, if (big) 30f else 20f, wide, big, scene) { next() }
            Scene.QUESTION -> Question(case, talk, hidden, opened, reader, colours, sp, floor, wide, big, low, scene, ::answer)
            Scene.END -> End(stars, coins, won, wide, scene, onAgain = { board() }, onBack = onBack, onOpenReward = onOpenReward)
        }
        Row(Modifier.fillMaxWidth().padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            BackButton(onBack = { if (peek) next() else if (at != Scene.BOARD && at != Scene.END && home) board() else onBack() })
            if (at != Scene.END && ready) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (at == Scene.HINT && known > 0) { val l = stringResource(R.string.sleuth_notebook); Box(Modifier.menuGlass(14.dp).size(42.dp).clickable(remember { TAPS }, null, role = Role.Button) { reader.stop(); peek = true; openBook() }.semantics { contentDescription = l }, contentAlignment = Alignment.Center) { Canvas(Modifier.size(25.dp)) { notebook() } } }
                val l = stringResource(R.string.sleuth_colours); Box(Modifier.menuGlass(14.dp).size(42.dp).clickable(remember { TAPS }, null, role = Role.Switch) { colours = !colours; SleuthProgress.colours = colours }.semantics { contentDescription = l }, contentAlignment = Alignment.Center) { Syllables(colours) }
            }
        }
    }
}

private fun surprise(scene: SleuthScene, scope: kotlinx.coroutines.CoroutineScope, s: Spot, c: Case, n: Int, talk: Speech, text: (String) -> Unit, go: (Scene) -> Unit, back: Scene) {
    val j = c.jokes[n % c.jokes.size]; scene.look(s, false, j); text(""); go(Scene.SURPRISE)
    scope.launch { delay(700); text(talk.joke(j)); delay(2500); if (back == Scene.CAKE) scene.hunt() else scene.seek(); go(back) }
}

/** Le carnet : les portraits à rabattre, et tous les indices, qu'on peut relire. */
@Composable
private fun Notebook(case: Case, talk: Speech, reader: Reader, colours: Boolean, known: Int, folded: List<Boolean>, relit: Int, help: Boolean, wide: Boolean, big: Boolean, low: Boolean, small: Boolean, sp: Float, scene: SleuthScene, onNext: (() -> Unit)?, last: Boolean, onCard: (Int) -> Unit) {
    val view = LocalView.current; val n = case.suspects.size; val cols = if (n == 4) 2 else 3; val rows = (n + cols - 1) / cols; val slots = remember(case, wide) { arrayOfNulls<FloatArray>(n) }; val pages = remember(case, wide) { arrayOfNulls<FloatArray>(if (wide) 2 else 1) }
    fun frac(b: androidx.compose.ui.geometry.Rect) = floatArrayOf(b.left / view.width, b.top / view.height, b.right / view.width, b.bottom / view.height)
    fun send() { if (slots.all { it != null } && pages.all { it != null }) scene.lay(slots.map { it!! }, pages.map { it!! }) }
    @Composable fun Cards(m: Modifier) = BoxWithConstraints(m) { val space = if (low && case.clues.size >= 4) 4.dp else 10.dp; val cell = (maxWidth - space * (cols - 1)) / cols; Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(if (low) 2.dp else 8.dp)) {
        for (y in 0 until rows) Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(space, Alignment.CenterHorizontally)) {
            for (x in 0 until cols) { val i = y * cols + x; if (i >= n) { if (rows > 1 && n % cols != 0) Unit; continue }; val name = talk.folk(case.suspects[i].folk); val down = folded.getOrNull(i) == true
                Column(Modifier.width(cell).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    BoxWithConstraints(Modifier.weight(1f), contentAlignment = Alignment.Center) { val s = minOf(maxWidth, maxHeight * 1.12f)
                        Box(Modifier.size(s, minOf(maxHeight, s * 1.18f)).onGloballyPositioned { val b = frac(it.boundsInWindow()); slots[i] = floatArrayOf((b[0] + b[2]) / 2f, (b[1] + b[3]) / 2f, (b[2] - b[0]) / 2f, (b[3] - b[1]) / 2f); send() }.clickable(remember { TAPS }, null, role = Role.Button) { onCard(i) }.semantics { contentDescription = name }) }
                    val two = cell < 92.dp      // carte étroite : l'article au-dessus du nom, sur toutes
                    Box(Modifier.heightIn(min = if (two) 40.dp else 0.dp), contentAlignment = Alignment.TopCenter) { ReadText(name, reader, colours, if (big) 26f else if (two) 14.5f else if (low || small) 17f else 19f, Modifier.alpha(if (down) 0.42f else 1f).padding(top = 1.dp), if (two) 13.5f else 13f, if (two) 2 else 1) } } } } } }
    val many = known >= 3 && (small || low)
    // quatre indices sur un petit écran : tous à la même taille, sinon le dernier, qui décide, n'aurait que le reste de la page
    val full = known >= 4 && (small || low); val dense = low && case.clues.size >= 4
    @Composable fun Clues(m: Modifier) = Column(m, verticalArrangement = Arrangement.spacedBy(if (big) 14.dp else if (many) 3.dp else if (low) 5.dp else 8.dp, Alignment.CenterVertically)) {
        Column(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(if (big) 14.dp else if (many) 3.dp else if (low) 5.dp else 8.dp)) {
        for (k in 0 until known) { val q = case.clues[k]; val t = talk.clue(case.level, q); val fresh = k == known - 1; val lit = relit == k || (help && fresh)
            Row(Modifier.fillMaxWidth().then(if (fresh) Modifier.background(Color(0x33D9A441), RoundedCornerShape(12.dp)) else Modifier).padding(horizontal = 8.dp, vertical = if (low || many) 1.dp else 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SayButton(if (big) 48.dp else if (many) 34.dp else 38.dp, stringResource(R.string.sleuth_listen)) { reader.line(t) }
                ReadText(t, reader, colours, if (full) minOf(sp, 18f) else if (many) minOf(sp, 21f) else sp, Modifier.weight(1f), if (low || small) 17f else 20f, 2, if (lit) talk.keys(q) else emptyList(), TextAlign.Start) } } }
        Row(Modifier.fillMaxWidth().height(if (big) 76.dp else if (low) 54.dp else 60.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (relit >= 0 && onNext == null && !last) { val again = stringResource(R.string.sleuth_reread); QuizText(again, maxSp = if (big) 28f else 21f, color = Color(0xFFA2391A)) }
            if (last) { val i = case.culprit; Row(Modifier.shadow(5.dp, RoundedCornerShape(50)).background(LEAF, RoundedCornerShape(50)).border(3.dp, Color.White, RoundedCornerShape(50)).clickable(remember { TAPS }, null, role = Role.Button) { onCard(i) }.padding(horizontal = if (low || small) 16.dp else 26.dp, vertical = if (low) 6.dp else 9.dp)) { androidx.compose.material3.Text(talk.you, fontFamily = SchoolFont, fontSize = androidx.compose.ui.unit.TextUnit(if (big) 36f else if (low || small) 23f else 26f, androidx.compose.ui.unit.TextUnitType.Sp), color = Color.White, maxLines = 1, softWrap = false) } }
            else if (onNext != null) Next(if (big) 72.dp else 54.dp, stringResource(R.string.sleuth_next), onNext) } }
    fun Modifier.page(k: Int) = onGloballyPositioned { pages[k] = frac(it.boundsInWindow()); send() }
    val top = if (low) 8.dp else if (wide) 56.dp else 62.dp
    if (wide) Row(Modifier.fillMaxSize().padding(start = if (low) 62.dp else 22.dp, end = if (low) 66.dp else 22.dp, top = top, bottom = 12.dp)) {
        Box(Modifier.weight(if (dense) 0.90f else 1.12f).fillMaxHeight().page(0).padding(start = if (dense) 9.dp else 14.dp, end = if (dense) 8.dp else 14.dp, top = if (low) 8.dp else 14.dp, bottom = if (low) 3.dp else 8.dp)) { Cards(Modifier.fillMaxSize()) }
        Box(Modifier.weight(if (dense) 1.22f else 1f).fillMaxHeight().page(1).padding(start = if (dense) 12.dp else 18.dp, end = if (dense) 8.dp else 12.dp, top = 6.dp, bottom = 4.dp)) { Clues(Modifier.fillMaxSize()) } }
    else Column(Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = top, bottom = 14.dp).page(0).padding(horizontal = 12.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) { Cards(Modifier.weight(if (rows == 1) 0.7f else if (full) 0.74f else if (many) 0.88f else 1.12f).fillMaxWidth().widthIn(max = 640.dp)); Clues(Modifier.weight(1f).fillMaxWidth().widthIn(max = 640.dp)) }
}

/** La lettre du farceur : deux ou trois phrases, sur une feuille pliée. */
@Composable
private fun Letter(lines: List<String>, reader: Reader, colours: Boolean, sp: Float, floor: Float, wide: Boolean, big: Boolean, scene: SleuthScene, onNext: () -> Unit) {
    val rise = remember { Animatable(0f) }; LaunchedEffect(Unit) { rise.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 220f)) }; val view = LocalView.current
    Box(Modifier.fillMaxSize().padding(12.dp), contentAlignment = if (wide) Alignment.CenterStart else Alignment.BottomCenter) {
        Box((if (wide) Modifier.fillMaxWidth(0.54f).widthIn(max = 640.dp).padding(top = 40.dp) else Modifier.fillMaxWidth().widthIn(max = 640.dp)).onGloballyPositioned { val b = it.boundsInWindow(); if (view.width > 0) scene.room = if (wide) floatArrayOf((b.right / view.width - 0.04f).coerceIn(0f, 0.6f), 0f, 1f, 1f) else floatArrayOf(0f, 0f, 1f, (b.top / view.height).coerceIn(0.4f, 1f)) }
            .graphicsLayer { translationY = (1f - rise.value) * 300f; alpha = rise.value.coerceIn(0f, 1f); rotationZ = -1.2f * rise.value }.quizPaper(223, 14.dp, color = Color(0xFFFFFBEF), lift = 9.dp).padding(horizontal = if (big) 28.dp else 16.dp, vertical = if (big) 22.dp else 12.dp), contentAlignment = Alignment.BottomEnd) { Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (big) 16.dp else 8.dp)) {
            for ((k, l) in lines.withIndex()) Row(Modifier.padding(end = if (k == lines.lastIndex) (if (big) 84.dp else 62.dp) else 0.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { SayButton(if (big) 50.dp else 38.dp, stringResource(R.string.sleuth_listen)) { reader.line(l) }; ReadText(l, reader, colours, sp, Modifier.weight(1f), floor, 2, align = TextAlign.Start) }
        }
        Next(if (big) 72.dp else 54.dp, stringResource(R.string.sleuth_next), onNext) }
    }
}

/** La question de la fin : trois réponses écrites. */
@Composable
private fun Question(case: Case, talk: Speech, cake: Spot?, opened: List<Spot>, reader: Reader, colours: Boolean, sp: Float, floor: Float, wide: Boolean, big: Boolean, low: Boolean, scene: SleuthScene, onAnswer: (Boolean) -> Unit) {
    val said = talk.answers(case.affair); val right = said.firstOrNull() ?: talk.place(cake)
    val answers = remember(case) { val r = Random(case.culprit * 7 + case.suspects.size); (if (said.isNotEmpty()) said else case.affair.site.spots.filter { it != cake && (case.level > 1 || !it.hard) }.shuffled(r).take(2).map { talk.place(it) } + right).shuffled(r) }; val out = remember(case) { mutableStateListOf<String>() }; val view = LocalView.current
    @Composable fun One(t: String, m: Modifier) { val gone = t in out; val shake = remember { Animatable(0f) }; val scope = rememberCoroutineScope()
        Row(m.graphicsLayer { translationX = shake.value; alpha = if (gone) 0.40f else 1f }.heightIn(min = if (wide) (sp * 2.5f).dp else if (big) 84.dp else 60.dp).quizPaper(231 + answers.indexOf(t), 18.dp, color = Color(0xFFF1E3BE), lift = 4.dp).clickable(remember { TAPS }, null, role = Role.Button) { if (!gone) { if (t == right) onAnswer(true) else { out.add(t); onAnswer(false); Sfx.play("br_squeeze", 0.3f, 1.2f); scope.launch { for (k in 0..3) shake.animateTo(if (k % 2 == 0) 14f else -14f, tween(60)); shake.animateTo(0f) } } } }.padding(horizontal = if (wide && low) 6.dp else 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (wide && low) 4.dp else 8.dp)) {
            SayButton(if (big) 46.dp else if (wide && low) 32.dp else 36.dp, stringResource(R.string.sleuth_listen)) { reader.line(t) }; ReadText(t, reader, colours, sp * 0.86f, Modifier.weight(1f), if (big) 26f else 17f, if (wide) 2 else 1, tappable = false) } }
    val ask = talk.question(case.affair)
    Box(Modifier.fillMaxSize().padding(10.dp), contentAlignment = Alignment.BottomCenter) {
        Column(Modifier.fillMaxWidth().widthIn(max = if (wide) 940.dp else 620.dp).onGloballyPositioned { if (view.height > 0) scene.room = floatArrayOf(0f, 0f, 1f, (it.boundsInWindow().top / view.height).coerceIn(0.4f, 1f)) }.quizPaper(207, 24.dp, color = PAPER, lift = 6.dp).padding(horizontal = 14.dp, vertical = if (low) 7.dp else 13.dp), verticalArrangement = Arrangement.spacedBy(if (low) 6.dp else 11.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { SayButton(if (big) 60.dp else 42.dp, stringResource(R.string.sleuth_listen)) { reader.line(ask) }; ReadText(ask, reader, colours, sp, Modifier.weight(1f), floor, 2) }
            if (wide) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { for (a in answers) One(a, Modifier.weight(1f)) } else for (a in answers) One(a, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun End(stars: Int, coins: Int, won: Int, wide: Boolean, scene: SleuthScene, onAgain: () -> Unit, onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val goal = remember { Settings.coins.intValue.let { now -> Rewards.justWithinReach(shopGoals(), now - coins, now) } }; val prize = remember { RewardParty(coins, goal, emptyList(), if (won >= 0) com.goodbrainrot.app.ui.fx.Party.BIG else com.goodbrainrot.app.ui.fx.Party.MEDIUM) }; RunRewardParty(prize, 1200L)
    val title = stringResource(when (won) { 0 -> R.string.sleuth_gift_glass; 1 -> R.string.sleuth_gift_hat; 2 -> R.string.sleuth_gift_badge; else -> R.string.sleuth_solved }); PaperRain(Modifier.bleed().fillMaxSize()); val view = LocalView.current
    BoxWithConstraints(Modifier.fillMaxSize().padding(12.dp), contentAlignment = if (wide) Alignment.CenterEnd else Alignment.BottomCenter) { val low = maxHeight < 420.dp
        Column((if (wide) Modifier.fillMaxWidth(if (maxWidth < 660.dp) 0.62f else 0.50f).widthIn(max = 480.dp) else Modifier.fillMaxWidth().widthIn(max = 560.dp)).onGloballyPositioned { val b = it.boundsInWindow(); if (view.width > 0) scene.room = if (wide) floatArrayOf(0f, 0f, (b.left / view.width + 0.03f).coerceIn(0.38f, 1f), 1f) else floatArrayOf(0f, 0f, 1f, (b.top / view.height).coerceIn(0.4f, 1f)) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (low) 7.dp else 12.dp)) {
            PaperTitle(title, Modifier.fillMaxWidth().height(if (low) 54.dp else 82.dp))
            Row(Modifier.quizPaper(241, 20.dp, lift = 5.dp).padding(horizontal = 18.dp, vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (k in 0 until 3) { val pop = remember { Animatable(0f) }; LaunchedEffect(Unit) { delay(500L + 320 * k); if (k < stars) Sfx.play("vv_star", 0.5f, 1f + 0.12f * k); pop.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 300f)) }
                Canvas(Modifier.size(if (low) 42.dp else 58.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }) { if (k < stars) quizStar(center, size.width * 0.46f, true) else drawCircle(Color(0x33806040), size.width * 0.12f) } } }
            RewardStrip(prize, Modifier.fillMaxWidth(), if (low) 50.dp else 58.dp, onGoal = { onOpenReward(it.route) }, onAlbum = { onOpenReward(Routes.album()) })
            Row(Modifier.fillMaxWidth().height(if (low) 54.dp else 64.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { EndButton(stringResource(R.string.back), false, 500, Modifier.weight(0.8f).fillMaxHeight(), onClick = onBack); EndButton(stringResource(R.string.sleuth_again), true, 300, Modifier.weight(1.3f).fillMaxHeight(), EndIcon.NEXT, onAgain) }
        }
    }
}

/** La suite : une flèche dans un rond vert, qui bat doucement. */
@Composable
internal fun Next(size: Dp, label: String, onClick: () -> Unit) {
    val beat = remember { Animatable(1f) }; LaunchedEffect(Unit) { while (true) { delay(1700); beat.animateTo(1.07f, spring(stiffness = 700f)); beat.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 300f)) } }
    Box(Modifier.size(size).graphicsLayer { scaleX = beat.value; scaleY = beat.value }.shadow(4.dp, CircleShape).background(LEAF, CircleShape).border(3.dp, Color.White, CircleShape).clickable(remember { TAPS }, null, role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size * 0.42f)) { val w = this.size.width; drawPath(Path().apply { moveTo(w * 0.10f, w * 0.5f); lineTo(w * 0.88f, w * 0.5f); moveTo(w * 0.54f, w * 0.14f); lineTo(w * 0.90f, w * 0.5f); lineTo(w * 0.54f, w * 0.86f) }, Color.White, style = Stroke(w * 0.17f, cap = StrokeCap.Round, join = StrokeJoin.Round)) } }
}
/** Deux syllabes, en deux couleurs ou en une seule. */
@Composable
private fun Syllables(on: Boolean) = Canvas(Modifier.size(30.dp)) { val w = size.width; val s = Stroke(w * 0.13f, cap = StrokeCap.Round); drawArc(if (on) Color(0xFF1C4274) else Color(0xFF2B2118), 20f, 140f, false, Offset(w * 0.00f, w * 0.18f), androidx.compose.ui.geometry.Size(w * 0.50f, w * 0.50f), style = s); drawArc(if (on) Color(0xFFA2391A) else Color(0xFF2B2118), 20f, 140f, false, Offset(w * 0.50f, w * 0.18f), androidx.compose.ui.geometry.Size(w * 0.50f, w * 0.50f), style = s) }
@Composable
private fun Glass(m: Modifier) = Canvas(m) { val w = size.width; drawLine(Color(0xFFB4693A), Offset(w * 0.62f, w * 0.62f), Offset(w * 0.90f, w * 0.90f), w * 0.11f, StrokeCap.Round); drawCircle(Color(0x33FFFFFF), w * 0.29f, Offset(w * 0.40f, w * 0.40f)); drawCircle(Color(0xFFE0B45A), w * 0.31f, Offset(w * 0.40f, w * 0.40f), style = Stroke(w * 0.07f)) }
private fun DrawScope.notebook() { val w = size.width; drawRoundRect(Color(0xFF8A4A34), Offset(w * 0.12f, w * 0.06f), androidx.compose.ui.geometry.Size(w * 0.76f, w * 0.88f), androidx.compose.ui.geometry.CornerRadius(w * 0.10f)); drawRoundRect(Color(0xFFFBF1DA), Offset(w * 0.26f, w * 0.13f), androidx.compose.ui.geometry.Size(w * 0.55f, w * 0.74f), androidx.compose.ui.geometry.CornerRadius(w * 0.05f)); for (k in 0..2) drawLine(Color(0xFF6E5A46), Offset(w * 0.36f, w * (0.32f + 0.18f * k)), Offset(w * (0.70f - 0.08f * (k % 2)), w * (0.32f + 0.18f * k)), w * 0.06f, StrokeCap.Round) }
