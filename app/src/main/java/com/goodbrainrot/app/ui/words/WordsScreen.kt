package com.goodbrainrot.app.ui.words

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.data.HighScores
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.DarkEdges
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.GamePauseMenu
import com.goodbrainrot.app.ui.KeepFullFrameRate
import com.goodbrainrot.app.ui.Quality
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.mascot.Costume
import com.goodbrainrot.app.ui.mascot.Mascot
import com.goodbrainrot.app.ui.mascot.MascotDraw
import com.goodbrainrot.app.ui.mascot.MascotMeshes
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.rememberGamePause
import com.goodbrainrot.app.ui.unbleed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ===========================================================================
// Le jeu des mots, à la boulangerie : on relie des biscuits-lettres, BrainRot croque le mot, d'autres tombent. Règles : WordGame.
// ===========================================================================
private enum class WordsPhase { MENU, PLAY, END }
private const val SAVED = "words_run"
private val LANGS = setOf("en", "fr", "it", "es", "ru")

/** Le dictionnaire et les envies d'une langue. */
internal class WordsPantry(val lang: String, val book: WordBook, val wishes: List<String>)
private fun pantry(c: Context): WordsPantry {
    val lang = Tts.currentLocale().language.let { if (it in LANGS) it else "en" }; fun read(n: String) = c.assets.open("words/$n").use { it.readBytes() }
    val all = String(read("wishes.txt")).lines(); val w = all.firstOrNull { it.startsWith("$lang ") || it.startsWith("$lang:") || it.startsWith("$lang\t") }?.drop(3)?.trim()?.split(Regex("[ ,]+")) ?: emptyList()
    return WordsPantry(lang, WordBook(read("$lang.words"), read("$lang.known")), w)
}

/** Une partie vue de l'écran : le doigt, les coups, ce qu'on entend, ce qu'on garde. Tout se passe sur le fil principal, sauf les calculs du plateau. */
internal class WordsRun(private val context: Context, private val scope: CoroutineScope, private val pantry: WordsPantry, val mode: WordGame.Mode, private val stage: WordsStage, private val hero: Mascot, private val hud: WordsHud, text: String?) {
    val game = WordGame(pantry.book, pantry.wishes, mode); private val path = ArrayList<Int>(); private var busy = false; private var idle = 0f; private var hinted = false
    @Volatile var over = false; private set
    var overAt = 0f; private set
    init { if (text != null) game.resume(text); hud.score = game.score; hud.hungry = mode == WordGame.Mode.HUNGRY; hud.fresh = game.words == 0; hud.word = ""; hud.worth = 0; hud.gains = 0; hud.batch = 0; show(); stage.lay(game); stage.grown = grown() }
    private fun grown() = ((game.level - 1) * 0.018f).coerceAtMost(0.16f)
    private fun show() { hud.level = game.level; hud.share = game.inLevel / game.goal.toFloat(); hud.wish = game.wish }
    fun save() { if (over) ChildData.put(SAVED to null) else if (game.words > 0) ChildData.put(SAVED to "${pantry.lang}|${game.save()}") }

    // ---- le doigt
    private var moved = false; private var began = false
    fun down(cell: Int) { idle = 0f; moved = false; began = false; if (busy || over || cell < 0) return
        val at = path.indexOf(cell)
        if (at == path.size - 1 && at >= 0) { began = true; return }                                         // on repart de la dernière lettre
        if (at >= 0) { while (path.size > at + 1) path.removeAt(path.size - 1); WordsSounds.undo(path.size); tell(); moved = true; return }
        if (path.isNotEmpty() && !game.board.touching(path.last(), cell)) path.clear()
        add(cell) }
    fun drag(cell: Int) { if (busy || over || cell < 0) return
        val at = path.indexOf(cell); if (at == path.size - 1 && at >= 0) return
        if (at >= 0) { if (at == path.size - 2) { path.removeAt(path.size - 1); moved = true; WordsSounds.undo(path.size); tell() }; return }
        if (path.isEmpty() || game.board.touching(path.last(), cell)) { moved = true; add(cell) } }
    /** Le doigt se lève : après un trait, un vrai mot part dans la bouche ; lettre par lettre, on attend qu'on touche le mot. */
    fun up() { if (busy || over) return
        if (moved && path.size > 1) { if (hud.worth > 0) eat() else if (path.size > 2) { stage.refuse(); WordsSounds.refuse(); clear(false) } }
        else if (began) { if (hud.worth > 0) eat() else { path.removeAt(path.size - 1); WordsSounds.undo(path.size); tell() } } }
    private fun add(cell: Int) { val t = game.board[cell] ?: return; if (!stage.still(t.id)) return; path += cell; WordsSounds.touch(path.size); Haptics.tap(context); hinted = false; stage.unhint(); tell() }
    private fun tell() {
        val f = if (path.size >= 2) game.read(path) else null; hud.worth = if (f != null) game.worth(f) else 0; hud.craved = f != null && f.word == game.wish
        hud.word = f?.word?.uppercase() ?: path.joinToString("") { val t = game.board[it]!!; if (t.flavour == Flavour.RAINBOW) "★" else if (game.finder.isQu(t.letter)) "QU" else pantry.book.letters[t.letter].uppercase() }
        stage.pick(path.map { game.board[it]!!.id }, f != null)
        path.lastOrNull()?.let { hero.look((WordsLayout.cx(game.board.col(it)) - stage.mouthX) * 0.22f, -1.4f) }
    }
    private fun clear(now: Boolean) { path.clear(); hud.word = ""; hud.worth = 0; if (now) stage.pick(emptyList(), false) else scope.launch { wait(280f); if (path.isEmpty()) stage.pick(emptyList(), false) } }

    // ---- les coups
    /** Attend [ms] à l'heure du jeu : le son et les points tombent avec l'image. */
    private suspend fun wait(ms: Float) { val end = stage.clock + ms / 1000.0; while (stage.clock < end) withFrameNanos { } }
    private fun go(move: () -> WordGame.Meal?) { if (busy || over) return; busy = true; hud.fresh = false; scope.launch { try { withContext(Dispatchers.Default) { move() }?.let { told(it) } } finally { busy = false } } }
    fun eat() { val p = path.toList(); if (p.isEmpty()) return; path.clear(); hud.word = ""; hud.worth = 0; idle = 0f; hinted = false; go { game.eat(p) } }
    fun shake() { if (busy || over || !stage.quiet) return; clear(true); idle = 0f; WordsSounds.land(20); Haptics.success(context); go { game.shake() } }
    fun hint() { if (busy || over) return; clear(true); idle = 0f; scope.launch { val f = withContext(Dispatchers.Default) { game.hint() }; if (f != null && !busy) { hinted = true; stage.hint(f.path.map { game.board[it]!!.id }); hero.look(-0.4f, -1.2f) } } }
    private fun told(m: WordGame.Meal) {
        stage.play(m, game); val n = m.word.length
        if (n > 0) scope.launch {
            wait(WordsStage.mealMs(1)); WordsSounds.bite(n); wait(WordsStage.mealMs(m.eaten.size) - WordsStage.mealMs(1))
            hud.gain = m.score; hud.gains++; hud.score = game.score; if (!m.levelUp) show()
            if (Tts.recorded(m.word)) Tts.speak(m.word)
            if (m.levelUp) { hud.share = 1f; wait(650f); hero.act(Mascot.Act.CHEER); hero.mood = Mascot.Mood.PROUD; stage.feast(60); stage.grown = grown(); hud.batchWord = m.longest.uppercase(); hud.batch = game.level; WordsSounds.level(); Haptics.success(context); show() }
            else if (m.wish || n >= 7) { hero.act(if (n >= 7) Mascot.Act.CHEER else Mascot.Act.CLAP); hero.mood = Mascot.Mood.PROUD; stage.feast(if (n >= 7) 46 else 24); Haptics.success(context) }
            else if (n >= 5) { hero.act(Mascot.Act.HOP); hero.mood = Mascot.Mood.PROUD } else hero.mood = Mascot.Mood.HAPPY
        }
        if (m.over) { over = true; WordsSounds.hush() }
        save()
    }

    /** Une image : le temps de la faim, l'indice discret, l'humeur, les bruits. */
    fun frame(dt: Float) {
        while (true) { val e = stage.news.poll() ?: break
            when (e.cue) {
                WordsStage.Cue.BITE -> if (e.n == 0) Haptics.tap(context); WordsStage.Cue.SWALLOW -> WordsSounds.chew(); WordsStage.Cue.LAND -> WordsSounds.land(e.n); WordsStage.Cue.EMBER -> { WordsSounds.ember(); hero.mood = Mascot.Mood.SURPRISED }
                WordsStage.Cue.BURN -> WordsSounds.burn(); WordsStage.Cue.ICE -> { WordsSounds.ice(); Haptics.success(context) }; WordsStage.Cue.FROST -> WordsSounds.frost(); WordsStage.Cue.BURST -> WordsSounds.land(14); WordsStage.Cue.SETTLED -> Unit
            } }
        if (over) { overAt += dt; if (overAt > 0.5f && hero.mood != Mascot.Mood.SAD) { hero.mood = Mascot.Mood.SAD; WordsSounds.over() }; return }
        if (busy || !stage.quiet) return
        val d = game.danger(); WordsSounds.danger(d >= 0.99f); if (d >= 0.99f && hero.mood != Mascot.Mood.SURPRISED) hero.mood = Mascot.Mood.SURPRISED
        if (mode == WordGame.Mode.HUNGRY && game.words > 0) { game.tick(dt)?.let { clear(true); hud.fresh = false; told(it) }; if (kotlin.math.abs(hud.belly - game.belly) > 0.01f) hud.belly = game.belly } else hud.belly = game.belly
        if (path.isEmpty()) { idle += dt; if (idle > (if (hinted) 9f else 13f)) hint() } else idle = 0f
    }
}

@Composable
fun WordsScreen(onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current; val scope = rememberCoroutineScope(); val hud = remember { WordsHud() }; val stage = remember { WordsStage().apply { motes = if (Quality.light) 5 else 14 } }
    val hero = remember { MascotMeshes.prewarm(); MascotMeshes.get(MascotDraw.COSTUME + Costume.COOK.name); Mascot().apply { costume = Costume.COOK; voice = object : Mascot.Voice { override fun say(text: String) = false; override fun read(m: Mascot.Mouth): Boolean { m.open = stage.mouth; m.wide = 0.1f; return stage.mouth > 0.02f } }; enter() } }
    var pantry by remember { mutableStateOf<WordsPantry?>(null) }; var phase by remember { mutableStateOf(WordsPhase.MENU) }; var mode by remember { mutableStateOf(if (ChildData.text("words_mode") == "HUNGRY") WordGame.Mode.HUNGRY else WordGame.Mode.CALM) }
    var run by remember { mutableStateOf<WordsRun?>(null) }; var result by remember { mutableStateOf<WordsResult?>(null) }; var view by remember { mutableStateOf<WordsGlView?>(null) }; var failed by remember { mutableStateOf(false) }; var seen by remember { mutableStateOf(false) }; var saved by remember { mutableStateOf(ChildData.text(SAVED)) }
    LaunchedEffect(Unit) { WordsSounds.load(); val p = withContext(Dispatchers.IO) { pantry(context) }; pantry = p; view = WordsGlView(context, WordsRenderer(stage, WordsArt(context, p.book.letters, p.lang != "ru"), hero).apply { points = p.book.points }) }
    // le fournil derrière le menu : un plateau tout prêt
    LaunchedEffect(pantry, phase) { val p = pantry; if (p != null && phase == WordsPhase.MENU) { val g = withContext(Dispatchers.Default) { WordGame(p.book, p.wishes) }; if (run == null) stage.lay(g) } }

    fun text(): String? { val s = saved ?: return null; val p = pantry ?: return null; return s.removePrefix("${p.lang}|").takeIf { it.length < s.length && it.split(";").getOrNull(1) == mode.name } }
    fun play(resume: Boolean) { val p = pantry ?: return; val t = if (resume) text() else null; result = null; scope.launch { hero.mood = Mascot.Mood.HAPPY; hero.act(Mascot.Act.HOP); if (!resume) ChildData.put(SAVED to null); run = WordsRun(context, scope, p, mode, stage, hero, hud, t); phase = WordsPhase.PLAY } }
    /** Fin de partie : score daté, pièces. */
    fun close(): WordsResult? { val r = run ?: return null; WordsSounds.hush(); ChildData.put(SAVED to null); saved = null; val s = r.game.score; if (s <= 0) return null; val key = scoresOf(r.mode); val had = HighScores.best(key); val rec = HighScores.record(key, s) && had > 0; val earned = Rewards.words(s, r.game.level - 1); Settings.addCoins(earned); return WordsResult(s, earned, rec, maxOf(had, s)) }
    fun menu() { WordsSounds.hush(); run?.save(); run = null; result = null; saved = ChildData.text(SAVED); hero.mood = Mascot.Mood.HAPPY; phase = WordsPhase.MENU }

    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, view) {
        val v = view; val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) { WordsSounds.hush(); if (phase == WordsPhase.PLAY) run?.save(); v?.onPause() } else if (e == Lifecycle.Event.ON_RESUME) v?.onResume() }
        owner.lifecycle.addObserver(obs); onDispose { owner.lifecycle.removeObserver(obs); v?.onPause(); WordsSounds.hush(); if (phase == WordsPhase.PLAY) run?.save() }
    }
    val pause = rememberGamePause(phase == WordsPhase.PLAY && !failed); LaunchedEffect(pause.open) { if (pause.open) WordsSounds.hush() }
    BackHandler(enabled = phase == WordsPhase.END) { menu() }
    var moving by remember { mutableStateOf(true) }; KeepFullFrameRate(phase != WordsPhase.MENU && moving && !pause.open)
    LaunchedEffect(view) { val v = view ?: return@LaunchedEffect; while (!v.renderer.shown && !v.renderer.failed) withFrameNanos { }; repeat(2) { withFrameNanos { } }; failed = v.renderer.failed; seen = true }
    LaunchedEffect(run, phase) { val r = run ?: return@LaunchedEffect; if (phase != WordsPhase.PLAY) return@LaunchedEffect; var last = FramePacer.playTime(); var still = 0f
        while (true) { withFrameNanos { }; val now = FramePacer.playTime(); val dt = ((now - last) / 1e9f).coerceIn(0f, 0.1f); last = now; if (pause.open) continue
            view?.renderer?.hour = ((r.game.level - 1) % 6) / 5f; r.frame(dt); still = if (stage.quiet && hud.word.isEmpty()) still + dt else 0f; val m = still < 1.2f; if (m != moving) moving = m
            if (r.over && r.overAt > 2.6f) { val e = close(); if (e == null) menu() else { result = e; phase = WordsPhase.END; hero.mood = Mascot.Mood.PROUD; hero.act(if (e.record) Mascot.Act.CHEER else Mascot.Act.CLAP); SoundEngine.playVictory(); if (e.record) SoundEngine.playFanfare() }; break } } }

    DarkEdges(true)
    BoxWithConstraints(Modifier.bleed().fillMaxSize().background(Color(0xFF2A150C))) {
        view?.let { v -> AndroidView(factory = { v }, modifier = Modifier.fillMaxSize()) }
        val dens = LocalDensity.current; val dir = LocalLayoutDirection.current; val safe = WindowInsets.safeDrawing
        val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat(); val l = remember(w, h, safe.getLeft(dens, dir), safe.getTop(dens), safe.getRight(dens, dir), safe.getBottom(dens)) { WordsLayout(w, h, safe.getLeft(dens, dir).toFloat(), safe.getTop(dens).toFloat(), safe.getRight(dens, dir).toFloat(), safe.getBottom(dens).toFloat(), dens.density) }
        val cards = (if (phase == WordsPhase.END) 262f else 252f) * l.u * dens.density
        LaunchedEffect(l, view, phase) { view?.renderer?.let { it.alone = if (phase == WordsPhase.PLAY) null else l.alone(cards, if (phase == WordsPhase.END) l.endTitle else 0f); it.layout = l } }
        run?.takeIf { phase == WordsPhase.PLAY }?.let { r ->
            Box(Modifier.fillMaxSize().pointerInput(r, l) { awaitEachGesture {
                val d = awaitFirstDown(); r.down(WordsLayout.hit(l.bx(d.position.x), l.by(d.position.y), 0.96f)); d.consume(); var x = d.position.x; var y = d.position.y
                while (true) { val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break; if (!c.pressed) break
                    // un geste rapide saute des biscuits : on suit tout le trait
                    val n = (kotlin.math.hypot(c.position.x - x, c.position.y - y) / (l.k * 0.35f)).toInt() + 1; for (i in 1..n) { val q = i / n.toFloat(); r.drag(WordsLayout.hit(l.bx(x + (c.position.x - x) * q), l.by(y + (c.position.y - y) * q), 0.74f)) }
                    x = c.position.x; y = c.position.y; c.consume() }
                r.up()
            } })
            WordsHudLayer(l, hud, onHint = { r.hint() }, onShake = { r.shake() }, onEat = { r.eat() })
        }
        if (phase != WordsPhase.PLAY) Box(Modifier.fillMaxSize().background(Color(0x2E200E06)))
        val veil by animateFloatAsState(if (seen) 0f else 1f, tween(450), label = "words"); if (veil > 0.004f) Image(painterResource(if (l.wide) R.drawable.words_bakery_wide else R.drawable.words_bakery_tall), null, Modifier.fillMaxSize().graphicsLayer { alpha = veil }, contentScale = ContentScale.Crop, colorFilter = ColorFilter.tint(Color(0xFF8E7B70), BlendMode.Modulate))
        Box(Modifier.fillMaxSize().unbleed()) {
            when {
                failed -> Box(Modifier.align(Alignment.Center).padding(24.dp).menuGlass(20.dp).padding(18.dp)) { QuizText(stringResource(R.string.ball_unsupported), maxSp = 20f, maxLines = 4) }
                phase == WordsPhase.MENU -> if (pantry != null) WordsMenu(mode, text() != null, onMode = { mode = it; ChildData.put("words_mode" to it.name) }, onNew = { play(false) }, onContinue = { play(true) })
                phase == WordsPhase.END -> result?.let { WordsEnd(it, onReplay = { play(false) }, onMenu = { menu() }, onOpenReward = onOpenReward) }
            }
            BackButton(onBack = { if (phase == WordsPhase.MENU) onBack() else if (phase == WordsPhase.PLAY && !failed) pause.show() else menu() })
        }
        GamePauseMenu(pause, Color(0xFF7A4526), onRestart = { close(); play(false) }, onQuit = { menu() })
    }
}
