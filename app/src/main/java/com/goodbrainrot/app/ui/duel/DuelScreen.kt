package com.goodbrainrot.app.ui.duel

import android.content.Context
import android.content.pm.ActivityInfo
import android.view.Surface
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.mandatorySystemGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.goodbrainrot.app.QuizType
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.applyImmersive
import com.goodbrainrot.app.audio.GameMusic
import com.goodbrainrot.app.audio.Haptics
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.AgeBand
import com.goodbrainrot.app.data.AnimalSoundPlayer
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.findActivity
import com.goodbrainrot.app.forceImmersive
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.COUNT_SUBJECTS
import com.goodbrainrot.app.ui.CountSubject
import com.goodbrainrot.app.ui.DarkEdges
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.GamePauseMenu
import com.goodbrainrot.app.ui.KeepFullFrameRate
import com.goodbrainrot.app.ui.QUIZ_COLOR_ITEMS
import com.goodbrainrot.app.ui.QuizDisplay
import com.goodbrainrot.app.ui.QuizItem
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.buildPool
import com.goodbrainrot.app.ui.quizAudible
import com.goodbrainrot.app.ui.rememberGamePause
import kotlinx.coroutines.delay
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// ===========================================================================
// « Soleil contre Lune » : le duel sur un seul écran. Le téléphone est posé à plat entre deux joueurs, face à face ; chacun
// a son monde, son champion, son âge, et la même demande au même moment. Le plus rapide envoie une vague chez l'autre.
//   DuelRules  : les règles (sans dessin) · DuelStage : la scène partagée · DuelGl/World/Shaders : le rendu
//   DuelUi     : ce que chaque joueur voit de son côté · ici : le déroulé, les sons, l'orientation
// ===========================================================================

internal enum class DuelPage { LOBBY, COUNT, PLAY, END }

/** Tout ce que l'écran affiche d'un côté. */
internal class DuelSide(val index: Int, level: DuelLevel) {
    var level by mutableStateOf(level)
    var ready by mutableStateOf(false)
    var items by mutableStateOf<List<QuizItem>>(emptyList())
    var right by mutableIntStateOf(0)
    var wrong by mutableStateOf(emptySet<Int>())
    var found by mutableStateOf(false)
    /** La bonne réponse se montre (indice, ou fin de manche). */
    var reveal by mutableStateOf(false)
    var sum by mutableStateOf<DuelSum?>(null)
    var count by mutableIntStateOf(0)
    var pips by mutableIntStateOf(0)
    /** Heures de la scène : arrivée des réponses, départ, fin de la pause après une erreur. */
    @Volatile var openAt = FAR; @Volatile var leaveAt = FAR; @Volatile var pausedTo = -1f
    val nope = FloatArray(12) { -100f }
    companion object { const val FAR = 1e9f }
}

/** Ce qui est commun aux deux : l'épreuve et sa demande. */
internal class DuelAsk(val task: DuelTask, val text: String, val item: QuizItem?, val subject: CountSubject?, val audible: Boolean)

/** Le contenu de l'appli dont le duel a besoin, par identifiant. */
private class DuelShelf(private val context: Context) {
    val colours = buildPool(context, QuizType.COLOR); val animals = buildPool(context, QuizType.SOUND); val letters = buildPool(context, QuizType.LETTER)
    val things = buildPool(context, QuizType.IMG_VEHICLE).take(10)
    private val byId = (colours + animals + letters + things).associateBy { it.id }
    val content = DuelContent(colours.map { it.id }, animals.map { it.id }, letters.map { it.id }, things.map { it.id })
    fun item(id: String): QuizItem = byId[id] ?: number(id)
    /** Un nombre, avec les chiffres dessinés de l'appli. */
    private fun number(id: String): QuizItem {
        val res = id.map { context.resources.getIdentifier("num_$it", "drawable", context.packageName) }
        return QuizItem("n$id", id, if (res.any { it == 0 }) QuizDisplay.BigText(id, Color(0xFF5C6BD8)) else if (res.size == 1) QuizDisplay.IconImage(res[0]) else QuizDisplay.IconRow(res))
    }
}

/** Une lettre seule en fin de demande ne passe jamais seule à la ligne. */
private val LONE = Regex(" (\\S)$")
private fun levelOf(a: AgeBand): DuelLevel = when (a) { AgeBand.AGE_3_4 -> DuelLevel.TINY; AgeBand.AGE_7_PLUS -> DuelLevel.BIG; else -> DuelLevel.SMALL }
/** Les âges choisis la dernière fois, tant que l'appli reste ouverte. */
private var lastLevels: List<DuelLevel>? = null
private var introHeard = false

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DuelScreen(onBack: () -> Unit) {
    val context = LocalContext.current; val owner = LocalLifecycleOwner.current; val activity = context.findActivity()
    val stage = remember { DuelStage() }; val scene = remember { DuelScene(stage).also { it.load() } }; val view = remember { DuelView(context, scene) }
    val shelf = remember { DuelShelf(context) }
    val sides = remember { val l = lastLevels ?: levelOf(Profiles.current().age).let { listOf(it, it) }; List(2) { DuelSide(it, l[it]) } }
    var page by remember { mutableStateOf(DuelPage.LOBBY) }
    var game by remember { mutableStateOf<DuelGame?>(null) }; var match by remember { mutableIntStateOf(0) }
    var ask by remember { mutableStateOf<DuelAsk?>(null) }; var pulse by remember { mutableIntStateOf(0) }; var counter by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }; val tick = remember { mutableFloatStateOf(0f) }
    val pause = rememberGamePause(playing = page != DuelPage.LOBBY && page != DuelPage.END)
    KeepFullFrameRate(); DarkEdges()

    DisposableEffect(owner) {
        DuelSound.prepare(); Haptics.init(context)
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) view.onPause(); if (e == Lifecycle.Event.ON_RESUME) view.onResume() }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs); view.onPause(); DuelSound.say { quiet() }; GameMusic.stop(); Tts.stop(); AnimalSoundPlayer.stop() }
    }
    // plein écran, sans rotation automatique : un téléphone posé à plat ne sait plus où est le haut
    DisposableEffect(activity) {
        val before = activity?.requestedOrientation; activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
        forceImmersive = true; activity?.applyImmersive(true)
        onDispose { forceImmersive = false; activity?.applyImmersive(Settings.babyMode.value); if (before != null) activity.requestedOrientation = before }
    }
    LaunchedEffect(Unit) { var w = 0; while (!scene.failed && scene.frames < 3 && w < 15000) { delay(30); w += 30 }; failed = scene.failed }
    LaunchedEffect(page == DuelPage.LOBBY) { GameMusic.playRes(context, if (page == DuelPage.LOBBY) R.raw.gz_lofi else R.raw.vv_m_tropic) }

    // ------------------------------------------------------------------ la demande
    fun say(a: DuelAsk) {
        pulse++; stage.talker = (pulse + (game?.played ?: 0)) % 2
        AnimalSoundPlayer.stop()
        val animal = a.item?.animal
        if (a.task == DuelTask.ANIMAL && animal != null) { Tts.stop(); AnimalSoundPlayer.play(context, animal, sayNameAfter = false, speakIfMissing = false) }
        else Tts.speak(if (a.task.heard && a.item != null) a.item.spoken else a.text)
    }
    fun askOf(r: DuelRound): DuelAsk {
        val item = if (r.task.heard) shelf.item(r.asked) else null; val subject = if (r.task == DuelTask.COUNT) COUNT_SUBJECTS[r.subject % COUNT_SUBJECTS.size] else null
        val type = when (r.task) { DuelTask.ANIMAL -> QuizType.SOUND; else -> QuizType.COLOR }
        val text = when (r.task) {
            DuelTask.COLOUR -> item!!.spoken
            DuelTask.NUMBER -> context.getString(R.string.quiz_find_number, context.resources.getStringArray(R.array.quiz_number_words)[r.asked.toInt()])
            DuelTask.ANIMAL -> context.getString(R.string.quiz_whose_sound)
            DuelTask.LETTER -> context.getString(R.string.quiz_find_letter, item!!.spoken.lowercase(Tts.currentLocale())).replace(LONE, "\u00A0$1")
            DuelTask.SUM -> context.getString(R.string.quiz_count_question)
            DuelTask.COUNT -> context.getString(subject!!.phrases[0])
            DuelTask.ODD -> context.getString(R.string.duel_odd)
        }
        return DuelAsk(r.task, text, item, subject, quizAudible(context, type))
    }
    val intro = stringResource(R.string.duel_intro)

    // ------------------------------------------------------------------ l'heure : une seule horloge, arrêtée par la pause
    fun ms() = FramePacer.playTime() / 1_000_000L
    suspend fun rest(s: Float) { val to = stage.now() + s; while (stage.now() < to) withFrameNanos { } }
    val targets = remember { FloatArray(6) }; val still = remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        var last = stage.now(); var hush = 0f
        while (true) {
            withFrameNanos { }; val t = stage.now(); val dt = (t - last).coerceIn(0f, 0.05f); last = t; tick.floatValue = t; DuelSound.frame()
            // les champions glissent vers leur place
            val k = if (still.value) 1f else 1f - exp(-dt * 6.5f); still.value = false
            for (s in 0..1) { stage.ax[s] += (targets[s * 3] - stage.ax[s]) * k; stage.ay[s] += (targets[s * 3 + 1] - stage.ay[s]) * k; stage.ar[s] += (targets[s * 3 + 2] - stage.ar[s]) * k }
            hush += dt; if (stage.talker >= 0 && hush > 0.12f) { hush = 0f; if (!Tts.isSpeaking) stage.talker = -1 }
        }
    }

    // ------------------------------------------------------------------ une partie
    fun start() {
        lastLevels = sides.map { it.level }; game = DuelGame(sides.map { it.level }, shelf.content); match++
        for (s in sides) { s.items = emptyList(); s.pips = 0; s.openAt = DuelSide.FAR; s.found = false; s.reveal = false; s.wrong = emptySet(); s.sum = null; s.count = 0 }
        stage.clear(); stage.lead = 0f; stage.golden = false; stage.power = 0.2f; for (i in 0..1) { stage.prize[i] = 0; stage.feel(i, DuelMood.IDLE) }
        ask = null; page = DuelPage.COUNT; DuelSound.say { fresh() }
    }
    fun lobby() { for (s in sides) { s.ready = false; stage.prize[s.index] = 0; stage.feel(s.index, DuelMood.IDLE) }; stage.clear(); stage.lead = 0f; stage.golden = false; stage.power = 0f; stage.focus = 0f; page = DuelPage.LOBBY }
    LaunchedEffect(page, failed) { if (page == DuelPage.LOBBY && !introHeard) { delay(900); introHeard = true; stage.talker = SUN; pulse++; Tts.speak(intro) } }

    var plan by remember { mutableStateOf<DuelPlan?>(null) }
    LaunchedEffect(match) {
        val g = game ?: return@LaunchedEffect; if (page != DuelPage.COUNT) return@LaunchedEffect
        Tts.stop(); rest(0.5f)
        for (n in 3 downTo 1) { counter = n; DuelSound.either({ count(it) }) { Sfx.play("vv_count", 0.6f) }; Haptics.light(); rest(0.72f) }
        counter = 0; DuelSound.either({ go(it) }) { Sfx.play("vv_go", 0.7f) }; page = DuelPage.PLAY
        stage.power = 0.35f
        while (true) {
            val golden = g.golden; if (golden && !stage.golden) { stage.golden = true; stage.power = 0.8f; DuelSound.either({ golden(it) }) { Sfx.play("powerup", 0.6f) } }
            val r = g.next(); val a = askOf(r)
            for ((i, s) in sides.withIndex()) { val h = r.sides[i]; s.openAt = DuelSide.FAR; s.leaveAt = DuelSide.FAR; s.pausedTo = -1f; s.nope.fill(-100f); s.wrong = emptySet(); s.found = false; s.reveal = false; s.right = h.right; s.sum = h.sum; s.count = h.count; s.items = h.choices.map(shelf::item) }
            ask = a; for (i in 0..1) stage.feel(i, DuelMood.IDLE)
            rest(0.32f); say(a); stage.focus = 1f; rest(if (r.task.heard) 0.30f else 0.12f)
            val began = ms(); g.show(began)
            for ((i, s) in sides.withIndex()) { s.openAt = stage.now() + r.sides[i].wait / 1000f; if (r.task == DuelTask.COLOUR || r.task == DuelTask.NUMBER) plan?.let { blow(stage, it, s, r.task) } }
            DuelSound.say { ask(it, r.task == DuelTask.COLOUR || r.task == DuelTask.NUMBER) }
            var e: DuelResult? = null; var told = false
            while (e == null) { withFrameNanos { }; e = g.settle(ms()); if (!told && ms() - began > DuelGame.HINT) { told = true; for (s in sides) s.reveal = true; DuelSound.say { hint(it) } } }
            // ---- la vague
            val w = e.winner; stage.focus = 0.35f; val p = plan
            if (w >= 0) {
                stage.send(w); stage.power = 1f; DuelSound.either({ send(it, w) }) { Sfx.play("gz_launch", 0.7f, if (w == SUN) 1f else 1.12f) }; rest(0.14f); stage.lead = e.lead / DuelGame.GOAL.toFloat(); rest(DuelStage.TRAVEL - 0.10f)
                DuelSound.either({ hit(it) }) { Sfx.play("vv_thud", 0.75f); Sfx.play("vv_bump", 0.35f, 0.8f) }; Haptics.heavy(); sides[1 - w].reveal = true
            } else {
                for (i in 0..1) { stage.hit(i, 0.45f); stage.feel(i, DuelMood.READY) }; stage.power = 1f; stage.burst(2, SUN, 0f, stage.h * (0.5f - DuelStage.REACH * stage.lead), 0f); DuelSound.either({ both(it) }) { Sfx.play("vv_star", 0.8f) }; Haptics.medium()
            }
            for (s in sides) { val n = max(0, if (s.index == SUN) e.lead else -e.lead); if (n > s.pips && p != null) { val c = p.pip(n - 1); val o = FloatArray(2); stage.toTable(s.index, c.x, c.y, o); stage.burst(4, s.index, o[0], o[1], 0f); DuelSound.either({ star(it, n) }) { Sfx.play("vv_pick${min(3, 1 + n / 2)}", 0.6f, 0.9f + 0.08f * n) } }; s.pips = n }
            rest(0.30f)
            // le mot qui reste : le nom de l'animal, ou le résultat du gagnant
            if (!Tts.isSpeaking) when (r.task) { DuelTask.ANIMAL -> { AnimalSoundPlayer.stop(); a.item?.let { Tts.speak(it.spoken) } }; DuelTask.SUM, DuelTask.COUNT -> Tts.speak(r.sides[max(0, w)].choices[r.sides[max(0, w)].right]); else -> {} }
            rest(1.05f); stage.power = if (g.golden) 0.8f else 0.35f
            for (s in sides) { s.leaveAt = stage.now(); for ((i, b) in stage.bubbles[s.index].withIndex()) if (b.on && b.burst == DuelBubble.NONE) b.burst = stage.now() + 0.03f * i }
            if (r.task == DuelTask.COLOUR || r.task == DuelTask.NUMBER) DuelSound.say { away(it) }
            rest(0.24f); stage.clear(); if (e.over) break
        }
        // ---- la fête, pour les deux
        val win = g.winner; ask = null; for (s in sides) s.items = emptyList()
        stage.focus = 0f; stage.power = 0.5f; page = DuelPage.END; Settings.addCoins(Rewards.DUEL)
        stage.feel(win, DuelMood.JOY); stage.feel(1 - win, DuelMood.CHEER); stage.prize[win] = 1; stage.prize[1 - win] = 2
        DuelSound.either({ win(it) }) { SoundEngine.playFanfare() }; Haptics.boom()
        for (k in 0 until 3) { if (page != DuelPage.END) return@LaunchedEffect; for (i in 0..1) stage.burst(3, i, 0f, stage.h * 0.5f, 0f); DuelSound.say { confetti(it) }; delay(if (k == 0) 900 else 700); if (k == 0) { stage.talker = win; Tts.speak(context.getString(if (win == SUN) R.string.duel_sun_wins else R.string.duel_moon_wins)) } }
    }

    // ------------------------------------------------------------------ les doigts
    fun touch(side: Int, hit: Int, uptime: Long) {
        val g = game ?: return; val s = sides[side]; if (page != DuelPage.PLAY || pause.open) return
        when (g.tap(side, hit, FramePacer.playTime(uptime * 1_000_000L) / 1_000_000L)) {
            DuelTap.WRONG -> { val t = stage.now(); s.wrong = s.wrong + hit; s.nope[hit] = t; s.pausedTo = t + DuelGame.PAUSE / 1000f; val b = stage.bubbles[side][hit.coerceIn(0, 7)]; if (b.on) b.nope = t; DuelSound.either({ wrong(it) }) { Sfx.play("vv_ui_locked", 0.45f) }; Haptics.light() }
            DuelTap.RIGHT -> {
                s.found = true; Haptics.medium(); val b = stage.bubbles[side].getOrNull(hit); val o = FloatArray(2); val t = stage.now()
                if (b != null && b.on) { stage.toTable(side, b.x + b.dx(t), b.y + b.dy(t), o); b.burst = t; stage.burst(0, side, o[0], o[1], b.r, b.red, b.green, b.blue); DuelSound.either({ right(it, side, true) }) { SoundEngine.playBubbleHit(4) } }
                else { plan?.let { p -> val c = p.cells(s.items.size, s.count > 0)[hit].center; stage.toTable(side, c.x, c.y, o); stage.burst(1, side, o[0], o[1], p.cells(s.items.size, s.count > 0)[hit].width / 2f, 1f, 0.90f, 0.55f) }; DuelSound.say { right(it, side, false) } }
                if (!DUEL_SOUNDS_NEW) Sfx.play("vv_star", 0.55f, if (side == SUN) 1f else 1.12f)
            }
            DuelTap.IGNORED -> {}
        }
    }

    // ------------------------------------------------------------------ la table
    val safe = WindowInsets.safeDrawing; val gestures = WindowInsets.mandatorySystemGestures; val density = LocalDensity.current; val dir = LocalLayoutDirection.current; val screen = LocalView.current
    BoxWithConstraints(Modifier.bleed().fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF232A55), Color(0xFF3A3A6C))))) {
        val w = constraints.maxWidth; val h = constraints.maxHeight; val tall = h >= w; val display = screen.display
        val atRest = display?.mode?.let { it.physicalHeight >= it.physicalWidth } ?: tall
        val turn = DuelTable.turn(when (display?.rotation) { Surface.ROTATION_90 -> 1; Surface.ROTATION_180 -> 2; Surface.ROTATION_270 -> 3; else -> 0 }, tall, atRest)
        val tw = min(w, h); val th = max(w, h); val dp1 = density.density
        // la même marge aux deux bouts : aucun joueur n'a moins de place, aucun doigt ne tombe dans les gestes du système
        val ends = with(density) { if (tall) max(safe.getTop(this), safe.getBottom(this)) else max(safe.getLeft(this, dir), safe.getRight(this, dir)) }
        val swipe = with(density) { min(if (tall) max(gestures.getTop(this), gestures.getBottom(this)) else max(gestures.getLeft(this, dir), gestures.getRight(this, dir)), 22.dp.roundToPx()) }
        val p = remember(tw, th, ends, swipe, dp1) { DuelPlan(tw.toFloat(), th / 2f, max(max(ends, swipe).toFloat(), 12f * dp1), dp1) }
        SideEffect {
            plan = p; stage.w = tw.toFloat(); stage.h = th.toFloat(); stage.dp = dp1; stage.turn = turn
            for (s in 0..1) { val c = p.actor(page == DuelPage.END); val o = FloatArray(2); stage.toTable(s, c.x, c.y, o); targets[s * 3] = o[0]; targets[s * 3 + 1] = o[1]; targets[s * 3 + 2] = p.actorR(page == DuelPage.END); if (stage.ar[s] == 0f) still.value = true }
        }
        if (!failed) AndroidView(factory = { view.also { it.onResume() } }, modifier = Modifier.fillMaxSize())
        with(density) {
            Box(Modifier.align(Alignment.Center).requiredSize(tw.toDp(), th.toDp()).graphicsLayer { rotationZ = turn.toFloat() }) {
                if (failed) DuelPlainScene(stage, tick)
                for (i in 0..1) Box(Modifier.offset { IntOffset(0, if (i == SUN) th / 2 else 0) }.requiredSize(tw.toDp(), (th / 2).toDp()).graphicsLayer {
                    val o = SHAKE[i]; stage.shake(i, tick.floatValue, o); translationX = o[0]; translationY = o[1]; rotationZ = if (i == MOON) 180f else 0f
                }) {
                    DuelHalfView(p, sides[i], page, ask, pulse, counter, stage, tick, game,
                        onSay = { if (page == DuelPage.LOBBY) { pulse++; stage.talker = i; Tts.speak(intro) } else ask?.let(::say) },
                        onLevel = { l -> if (l != sides[i].level) { sides[i].level = l; sides[i].ready = false; DuelSound.either({ age(it) }) { Sfx.play("vv_ui_select", 0.5f) } } },
                        onReady = {
                            val s = sides[i]; s.ready = !s.ready; val on = s.ready; stage.feel(i, if (on) DuelMood.READY else DuelMood.IDLE); DuelSound.either({ ready(it, on) }) { Sfx.play(if (on) "vv_ui_confirm" else "vv_ui_toggle", 0.6f) }; Haptics.light()
                            if (sides.all { it.ready }) start()
                        },
                        onTouch = { hit, up -> touch(i, hit, up) }, onAgain = { if (page == DuelPage.END) start() }, onAges = { lobby() })
                }
                BackButton(onBack = { if (page == DuelPage.LOBBY || page == DuelPage.END) onBack() else pause.show() }, modifier = Modifier.offset { IntOffset(0, (th / 2f - 30.dp.toPx()).roundToInt()) })
                GamePauseMenu(pause, Color(0xFF4F55A8), onRestart = { start() }, onQuit = onBack, faceToFace = true)
            }
        }
    }
}

private val SHAKE = Array(2) { FloatArray(2) }

/** Gonfle les bulles d'un côté : une par réponse, jamais deux de la même teinte l'une contre l'autre pour les chiffres. */
private fun blow(stage: DuelStage, p: DuelPlan, s: DuelSide, task: DuelTask) {
    val cells = p.bubbles(s.items.size)
    for ((i, b) in stage.bubbles[s.index].withIndex()) {
        if (i >= s.items.size) { b.on = false; continue }
        val c = if (task == DuelTask.COLOUR) (QUIZ_COLOR_ITEMS.firstOrNull { "col_${it.first}" == s.items[i].id }?.third ?: Color.White) else PALE[(i + s.index * 2) % PALE.size]
        b.x = cells[i].center.x; b.y = cells[i].center.y; b.r = cells[i].width / 2f; b.seed = (i * 0.37f + s.index * 0.21f + s.right * 0.11f) % 1f; b.red = c.red; b.green = c.green; b.blue = c.blue
        b.born = s.openAt + 0.05f * i; b.burst = DuelBubble.NONE; b.nope = DuelBubble.NONE; b.on = true
    }
}
private val PALE = listOf(Color(0xFFBFE3FF), Color(0xFFFFE0B8), Color(0xFFD9CCFF), Color(0xFFC4F0D6), Color(0xFFFFCFDA), Color(0xFFFFF1B0))
