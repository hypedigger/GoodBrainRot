package com.goodbrainrot.app.ui.trail

import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.GameMusic
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.DarkEdges
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.forest.forestPainting
import com.goodbrainrot.app.ui.lab.LabGlView
import com.goodbrainrot.app.ui.lab.LabRenderer
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.toy.Speaker
import com.goodbrainrot.app.ui.toy.ToyView
import com.goodbrainrot.app.ui.toybox.ToyEnd
import com.goodbrainrot.app.ui.unbleed
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Ce que le jeu garde, par enfant : son palier (niveau et réussites de suite) et les affaires tamponnées dans son passeport. */
internal const val TRAIL_LEVEL = "trail_level"
internal const val TRAIL_DONE = "trail_done"

/** Les phrases propres à chaque affaire, dans l'ordre de [Case]. */
private val RIDDLES = intArrayOf(R.string.trail_say_riddle_bell, R.string.trail_say_riddle_snowman, R.string.trail_say_riddle_moon, R.string.trail_say_riddle_postman, R.string.trail_say_riddle_socks, R.string.trail_say_riddle_giggle, R.string.trail_say_riddle_frogs, R.string.trail_say_riddle_oak, R.string.trail_say_riddle_museum, R.string.trail_say_riddle_shadows)
private val CLUES = intArrayOf(R.string.trail_say_clue_bell, R.string.trail_say_clue_snowman, R.string.trail_say_clue_moon, R.string.trail_say_clue_postman, R.string.trail_say_clue_socks, R.string.trail_say_clue_giggle, R.string.trail_say_clue_frogs, R.string.trail_say_clue_oak, R.string.trail_say_clue_museum, R.string.trail_say_clue_shadows)
private val FOUNDS = intArrayOf(R.string.trail_say_found_bell, R.string.trail_say_found_snowman, R.string.trail_say_found_moon, R.string.trail_say_found_postman, R.string.trail_say_found_socks, R.string.trail_say_found_giggle, R.string.trail_say_found_frogs, R.string.trail_say_found_oak, R.string.trail_say_found_museum, R.string.trail_say_found_shadows)
private val WHYS = intArrayOf(R.string.trail_say_why_bell, R.string.trail_say_why_snowman, R.string.trail_say_why_moon, R.string.trail_say_why_postman, R.string.trail_say_why_socks, R.string.trail_say_why_giggle, R.string.trail_say_why_frogs, R.string.trail_say_why_oak, R.string.trail_say_why_museum, R.string.trail_say_why_shadows)
/** La phrase à dire, selon l'affaire. */
private fun text(l: Line, plan: Plan): Int { val c = plan.case; return when (l) { Line.RIDDLE -> RIDDLES[c.ordinal]; Line.CLUE -> CLUES[c.ordinal]; Line.FOUND -> FOUNDS[c.ordinal]; Line.WHY -> WHYS[c.ordinal]; Line.LAMP -> R.string.trail_say_lamp; Line.DOOR -> R.string.trail_say_door; Line.BOX -> R.string.trail_say_box; Line.WOOL -> R.string.trail_say_wool; Line.CHEST -> R.string.trail_say_chest
    Line.STEPS -> R.string.trail_say_steps; Line.BACK -> R.string.trail_say_back; Line.TORN -> R.string.trail_say_torn; Line.LIFT -> R.string.trail_say_lift; Line.FLOOR -> R.string.trail_say_floor; Line.MAP -> R.string.trail_say_map; Line.SHELF -> R.string.trail_say_shelf; Line.CODE -> R.string.trail_say_code; Line.HANKY -> R.string.trail_say_hanky; Line.WRONG -> R.string.trail_say_wrong; Line.SOLVED -> R.string.trail_say_solved
    Line.COUNT -> when (c) { Case.SNOWMAN -> R.string.trail_say_count_snowman; Case.MOON -> R.string.trail_say_count_moon; Case.SOCKS -> R.string.trail_say_count_socks; Case.FROGS -> R.string.trail_say_count_frogs; Case.OAK -> R.string.trail_say_count_oak; else -> R.string.trail_say_count_shadows }
    Line.WORD -> when (plan.puzzles.filterIsInstance<Puzzle.Code>().first().what) { Word.MOON -> R.string.trail_say_word_moon; Word.SUN -> R.string.trail_say_word_sun; Word.NEST -> R.string.trail_say_word_nest; Word.FROG -> R.string.trail_say_word_frog; Word.BOWL -> R.string.trail_say_word_bowl; Word.POPPY -> R.string.trail_say_word_poppy; Word.HOUSE -> R.string.trail_say_word_house } } }

private fun ladder(): Ladder { val v = (ChildData.text(TRAIL_LEVEL) ?: "").split("|").mapNotNull { it.toIntOrNull() }; return if (v.size == 2) Ladder(v[0].coerceIn(1, 4), v[1].coerceIn(0, 1)) else Ladder() }
/** L'affaire suivante : la première qui n'a pas son tampon, puis, toutes résolues, une autre que la dernière. */
internal fun nextCase(done: Set<String>, last: Case?, r: Random = Random): Case = Case.entries.firstOrNull { it.name !in done } ?: (Case.entries - listOfNotNull(last).toSet()).random(r)
private fun plan(seed: Long, case: Case): Plan = TrailMaker.make(seed, case, Tts.currentLocale().language, ladder().level)

/**
 * « La piste secrète » : une enquête pour qui connaît ses lettres et ses chiffres sans lire encore. Tout est dit, rien n'est écrit ;
 * chaque lettre ou chiffre trouvé ouvre quelque chose.
 */
@Composable
fun TrailScreen(onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    var seed by rememberSaveable { mutableLongStateOf(Random.nextLong(1L, 1_000_000_000L)) }; var case by rememberSaveable { mutableIntStateOf(nextCase(ChildData.set(TRAIL_DONE), null).ordinal) }
    val at = rememberSaveable { mutableIntStateOf(0) }; val ended = rememberSaveable { mutableStateOf(false) }
    // chaque affaire a son décor et ses objets : l'écran entier recommence avec elle
    key(seed) { Affair(plan(seed, Case.entries[case]), at, ended, onBack, onOpenReward) { case = nextCase(ChildData.set(TRAIL_DONE), Case.entries[case]).ordinal; ended.value = false; at.intValue = 0; seed = Random.nextLong(1L, 1_000_000_000L) } }
}

@Composable
private fun Affair(first: Plan, reached: MutableIntState, finished: MutableState<Boolean>, onBack: () -> Unit, onOpenReward: (String) -> Unit, onAnother: () -> Unit) {
    val context = LocalContext.current; val conf = LocalConfiguration.current; val tablet = min(conf.screenWidthDp, conf.screenHeightDp) >= 600; var at by reached; var ended by finished
    val stage = remember { TrailStage(first, at) }; val view = remember { LabGlView(context, LabRenderer(context, stage, { stage.plan.case.decor.room() }, { stage.warm() })) }
    // les suspects ont leur scène à eux, avec les animaux de la forêt : elle se construit pendant qu'on cherche les chiffres
    var friends by remember { mutableStateOf<SuspectsScene?>(null) }; var animals by remember { mutableStateOf(false) }; var parting by remember { mutableFloatStateOf(0f) }
    var shown by remember { mutableStateOf(false) }; var line by remember { mutableStateOf<Line?>(null) }; remember { stage.forest = true; 0 }; var clock by remember { mutableFloatStateOf(0f) }
    DarkEdges()
    // jamais la voix de l'appareil : une phrase pas encore enregistrée se tait
    fun tell(l: Line) { line = l; val s = context.getString(text(l, stage.plan)); if (Tts.recorded(s)) Tts.speak(s) }
    LaunchedEffect(stage) {
        var last = withFrameNanos { it }; var quiet = 0f; val wait = ArrayDeque<Line>()
        while (true) withFrameNanos { now ->
            val dt = (now - last) / 1e9f; last = now; clock += dt; quiet -= dt; shown = view.renderer.failed || view.renderer.shown; at = stage.at
            if (at in stage.lineup - 1..stage.lineup && friends == null && stage.forest) friends = SuspectsScene(stage) { n -> forestPainting(context, n) }
            friends?.let { s -> if (s.failed) { stage.forest = false; animals = false; friends = null; s.close() } else if (at == stage.lineup && !s.done) animals = true else if (s.done && animals) { parting += dt; if (parting > 0.40f) { parting = 0f; animals = false; stage.go() } } else if (at > stage.lineup) { friends = null; s.close() } }
            while (true) { val (n, v) = stage.takeNoise() ?: break; noise(n, v); if (n in FELT) Haptics.tap(context) }
            // le signe touché se nomme tout de suite ; la phrase attend qu'il soit dit
            stage.takeName(quiet <= 0f)?.let { Tts.speak(it); quiet = 1.1f }
            stage.takeLine()?.let { wait.addLast(it) }
            if (shown && quiet <= 0f && !ended) wait.removeFirstOrNull()?.let { tell(it); if (wait.isNotEmpty()) quiet = 3.2f }
            if (stage.over && !ended) {
                ended = true; val l = ladder().after(stage.named); ChildData.put(TRAIL_LEVEL to "${l.level}|${l.good}", TRAIL_DONE to ChildData.set(TRAIL_DONE) + stage.plan.case.name); Settings.addCoins(Rewards.TRAIL_CASE); Haptics.success(context)
            }
        }
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, view) {
        Sfx.prefer(TRAIL_SOUNDS, "rl_wood", "rl_metal", "gz_swish"); GameMusic.playRes(context, R.raw.gz_lofi)
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) view.onPause(); if (e == Lifecycle.Event.ON_RESUME && !animals) view.onResume() }
        owner.lifecycle.addObserver(obs); onDispose { owner.lifecycle.removeObserver(obs); view.onPause(); friends?.close(); GameMusic.stop(); Tts.stop(); Shelf.clear() }
    }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.bleed().fillMaxSize().background(DUSK))
        BoxWithConstraints(Modifier.bleed().fillMaxSize()) {
            val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat(); val d = LocalDensity.current; val upright = h > w
            stage.dp = 1f / maxWidth.value; val top = (WindowInsets.safeDrawing.getTop(d) + with(d) { (if (upright) 62.dp else 8.dp).toPx() }) / h; stage.top = top; stage.bottom = (WindowInsets.safeDrawing.getBottom(d) + with(d) { (if (upright) 20.dp else 0.dp).toPx() }) / h
            val way = LocalLayoutDirection.current; val left = WindowInsets.safeDrawing.getLeft(d, way) / w; val right = WindowInsets.safeDrawing.getRight(d, way) / w; stage.left = left; stage.right = right
            AndroidView(factory = { view.also { it.onResume() } }, modifier = Modifier.fillMaxSize())
            val s = friends; if (animals && s != null) { s.room = floatArrayOf(left, top, 1f - right, 1f - stage.bottom); Animals(s, parting > 0f) { on -> if (on) { view.onPause(); view.visibility = View.INVISIBLE } else { view.visibility = View.VISIBLE; view.onResume() } } }
            Box(Modifier.fillMaxSize().pointerInput(stage, w, h) {
                awaitEachGesture {
                    val f = awaitFirstDown(); if (animals) { friends?.tap(f.position.x / w, f.position.y / h); f.consume(); return@awaitEachGesture }; stage.down(f.position.x / w, f.position.y / h)
                    while (true) { val c = awaitPointerEvent().changes.firstOrNull { it.id == f.id } ?: break; if (!c.pressed) break; stage.move(c.position.x / w, c.position.y / h); c.consume() }
                    stage.up()
                }
            })
        }
        val veil by animateFloatAsState(if (shown) 0f else 1f, tween(500), label = "veil")
        if (veil > 0.01f) Box(Modifier.bleed().fillMaxSize().graphicsLayer { alpha = veil }.background(DUSK), contentAlignment = Alignment.Center) { Image(painterResource(R.drawable.ic_trail), null, Modifier.size(120.dp).graphicsLayer { translationY = -abs(sin(clock * 4f)) * 14.dp.toPx(); rotationZ = 5f * sin(clock * 6f) }) }
        BackButton(onBack = onBack)
        if (shown && !ended) { val again = stringResource(R.string.lab_replay)
            Box(Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 10.dp).size(if (tablet) 76.dp else 60.dp).menuGlass(38.dp).clip(CircleShape).clickable(role = Role.Button) { line?.let { tell(it) }; stage.repeat() }.semantics { contentDescription = again }, contentAlignment = Alignment.Center) { Box(Modifier.graphicsLayer { val k = if (tablet) 1.7f else 1.35f; scaleX = k; scaleY = k }) { Speaker() } } }
        if (ended) ToyEnd(stringResource(R.string.end_well_done), Rewards.TRAIL_CASE, false, onBack = onBack, onReplay = onAnother, onOpenReward = onOpenReward) { m, _ -> Passport(ChildData.set(TRAIL_DONE), stage.plan.case, m) }
    }
}
private val DUSK = Brush.verticalGradient(listOf(Color(0xFF3B4A66), Color(0xFF8A6A5C), Color(0xFF3E4A26)))

/** La scène des animaux par-dessus celle des objets, qui s'arrête pendant ce temps ([cover]) ; un voile cache le passage. */
@Composable
private fun Animals(scene: SuspectsScene, parting: Boolean, cover: (Boolean) -> Unit) {
    val context = LocalContext.current; val view = remember(scene) { ToyView(context, scene).apply { setZOrderMediaOverlay(true) } }; val owner = LocalLifecycleOwner.current; var ready by remember(scene) { mutableStateOf(false) }
    DisposableEffect(scene) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) view.onPause(); if (e == Lifecycle.Event.ON_RESUME) view.onResume() }
        owner.lifecycle.addObserver(obs); cover(true); onDispose { owner.lifecycle.removeObserver(obs); view.onPause(); cover(false) }
    }
    LaunchedEffect(scene) { while (!scene.failed && (scene.frames < 3 || scene.who.any { it.beast == null })) delay(30); ready = true }
    AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
    val veil by animateFloatAsState(if (ready && !parting) 0f else 1f, tween(if (parting) 320 else 450), label = "forest"); if (veil > 0.01f) Box(Modifier.fillMaxSize().graphicsLayer { alpha = veil }.background(Color(0xFF17130E)))
}

/** Le jeu au menu : pas avant que ses images soient choisies. */
internal const val TRAIL_OPEN = false
/** La banque du jeu (scripts/make_trail_sounds.py). */
internal const val TRAIL_SOUNDS = "tr_"

/** Ceux que le doigt sent aussi. */
private val FELT = setOf(Noise.CLICK, Noise.THUD, Noise.UNLOCK, Noise.PAD, Noise.DIG, Noise.BOOKS, Noise.WORD, Noise.CHEST)

/** Les bruits du jeu, et quelques-uns que l'appli a déjà. La porte et le tiroir ([Noise.CREAK]) restent muets en attendant de vrais enregistrements. */
private fun noise(n: Noise, v: Float) { fun one(name: String, k: Float, lo: Float = 0.94f) { Sfx.play("${name}_${1 + Random.nextInt(3)}", k * v, lo + 0.14f * Random.nextFloat()) }
    fun own(name: String, k: Float) { Sfx.play(TRAIL_SOUNDS + name, k * v) }
    when (n) { Noise.ROPE -> Sfx.play("gz_swish", 0.18f * v); Noise.THUD -> one("rl_wood", 0.40f, 0.62f); Noise.PAPER -> Sfx.play("gz_swish", 0.28f * v); Noise.RATTLE -> one("rl_metal", 0.22f); Noise.CLICK -> one("rl_wood", 0.26f, 1.15f)
        Noise.UNLOCK -> one("rl_metal", 0.42f); Noise.LIFT -> one("rl_wood", 0.22f); Noise.PEEP -> SoundEngine.playBubblePopRising(3); Noise.INK -> own("ink", 0.8f); Noise.ROLL -> own("yarn", 0.8f); Noise.BELL -> own("bell", 0.7f)
        Noise.WINCH -> own("winch", 0.7f); Noise.PAD -> own("pad", 0.8f); Noise.DIG -> own("dig", 0.8f); Noise.BOOKS -> own("books", 0.8f); Noise.WORD -> own("word", 0.8f); Noise.CHEST -> own("chest", 0.9f); Noise.CREAK -> {} } }

/** Le passeport du détective : une page, dix places numérotées, un tampon par affaire. Le dernier s'abat sous nos yeux. */
@Composable
private fun Passport(done: Set<String>, last: Case, modifier: Modifier) {
    val fall = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(650); fall.animateTo(1f, tween(240)); Sfx.play("rl_wood_1", 0.5f, 0.6f) }
    Box(modifier.quizPaper(23, 26.dp, lift = 8.dp).padding(16.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.aspectRatio(1.25f).fillMaxSize()) {
            val cw = size.width / 4f; val r = cw * 0.40f
            // trois, quatre, trois : la page ne ressemble pas à un tableau
            val rows = intArrayOf(3, 4, 3); var k = 0; val gap = size.height / 3f
            for (row in 0..2) for (c in 0 until rows[row]) { val o = Offset(size.width / 2 + (c - (rows[row] - 1) / 2f) * cw, gap * (row + 0.5f)); val case = Case.entries[k++]; val rr = min(r, gap * 0.42f)
                drawCircle(Color(0x558A6A48), rr, o, style = Stroke(rr * 0.05f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(rr * 0.16f, rr * 0.13f))))
                if (case.name !in done) continue; val f = if (case == last) fall.value else 1f; if (f <= 0f) continue
                scale(1f + 1.6f * (1f - f) * (1f - f), o) { rotate(-14f + 9f * (k % 4), o) { stamp(o, rr * 0.98f, case, f) } }
            }
        }
    }
}
private fun DrawScope.stamp(o: Offset, r: Float, case: Case, a: Float) {
    val ink = (if (case.ordinal % 2 == 0) Color(0xFF9C3B34) else Color(0xFF2F5F86)).copy(alpha = 0.88f * a)
    drawCircle(ink, r, o, style = Stroke(r * 0.09f)); drawCircle(ink, r * 0.84f, o, style = Stroke(r * 0.035f))
    val pale = Color(0xFFF6EBD6).copy(alpha = 0.9f * a); val thin = Stroke(r * 0.07f, cap = StrokeCap.Round)
    fun at(x: Float, y: Float) = Offset(r * x, r * y)
    fun dot(x: Float, y: Float, k: Float, c: Color = ink) = drawCircle(c, r * k, at(x, y))
    fun line(vararg p: Float, c: Color = ink) = drawPath(Path().apply { moveTo(r * p[0], r * p[1]); for (i in 2 until p.size step 2) lineTo(r * p[i], r * p[i + 1]) }, c, style = thin)
    fun box(x: Float, y: Float, w: Float, h: Float, k: Float, c: Color = ink) = drawRoundRect(c, at(x, y), Size(r * w, r * h), CornerRadius(r * k))
    fun oval(x: Float, y: Float, w: Float, h: Float, c: Color = ink) = drawOval(c, at(x - w, y - h), Size(r * w * 2, r * h * 2))
    translate(o.x, o.y) { when (case) {
        Case.BELL -> translate(0f, -r * 0.04f) {
            val p = Path().apply { moveTo(-r * 0.50f, r * 0.34f); cubicTo(-r * 0.30f, r * 0.16f, -r * 0.36f, -r * 0.44f, 0f, -r * 0.46f); cubicTo(r * 0.36f, -r * 0.44f, r * 0.30f, r * 0.16f, r * 0.50f, r * 0.34f); close() }
            drawPath(p, ink); drawCircle(ink, r * 0.10f, Offset(0f, -r * 0.52f), style = Stroke(r * 0.06f)); dot(0f, 0.45f, 0.11f); box(-0.33f, 0.14f, 0.66f, 0.06f, 0.03f, pale)
        }
        Case.SNOWMAN -> { dot(0f, 0.28f, 0.34f); dot(0f, -0.20f, 0.23f); box(-0.30f, -0.44f, 0.60f, 0.08f, 0.03f); box(-0.18f, -0.68f, 0.36f, 0.28f, 0.03f); line(-0.30f, 0.12f, -0.58f, -0.06f); line(0.30f, 0.12f, 0.58f, -0.06f); dot(-0.08f, -0.22f, 0.035f, pale); dot(0.08f, -0.22f, 0.035f, pale); dot(0f, 0.18f, 0.04f, pale); dot(0f, 0.34f, 0.04f, pale) }
        Case.MOON -> { dot(0f, -0.20f, 0.36f); dot(0.17f, -0.28f, 0.29f, PAPER.copy(alpha = a)); line(-0.55f, 0.34f, -0.28f, 0.26f, 0f, 0.34f, 0.28f, 0.26f, 0.55f, 0.34f); line(-0.38f, 0.54f, -0.12f, 0.47f, 0.14f, 0.54f, 0.38f, 0.47f) }
        Case.POSTMAN -> { box(-0.54f, -0.34f, 1.08f, 0.72f, 0.06f); line(-0.48f, -0.28f, 0f, 0.10f, 0.48f, -0.28f, c = pale); dot(0f, 0.12f, 0.10f, pale) }
        Case.SOCKS -> { val p = Path().apply { moveTo(-r * 0.24f, -r * 0.56f); lineTo(r * 0.14f, -r * 0.56f); lineTo(r * 0.14f, r * 0.06f); cubicTo(r * 0.20f, r * 0.20f, r * 0.52f, r * 0.16f, r * 0.50f, r * 0.40f); cubicTo(r * 0.48f, r * 0.58f, r * 0.10f, r * 0.56f, -r * 0.06f, r * 0.50f); cubicTo(-r * 0.30f, r * 0.42f, -r * 0.24f, r * 0.10f, -r * 0.24f, -r * 0.56f); close() }; drawPath(p, ink); line(-0.21f, -0.36f, 0.11f, -0.36f, c = pale); line(-0.21f, -0.20f, 0.11f, -0.20f, c = pale) }
        Case.GIGGLE -> { box(-0.52f, -0.04f, 1.04f, 0.50f, 0.05f); val p = Path().apply { moveTo(-r * 0.52f, -r * 0.12f); cubicTo(-r * 0.50f, -r * 0.58f, r * 0.50f, -r * 0.58f, r * 0.52f, -r * 0.12f); close() }; drawPath(p, ink); dot(-0.18f, 0.12f, 0.05f, pale); dot(0.18f, 0.12f, 0.05f, pale); line(-0.16f, 0.27f, -0.06f, 0.34f, 0.06f, 0.34f, 0.16f, 0.27f, c = pale) }
        Case.FROGS -> { oval(0f, 0.14f, 0.50f, 0.36f); dot(-0.26f, -0.24f, 0.19f); dot(0.26f, -0.24f, 0.19f); dot(-0.26f, -0.25f, 0.08f, pale); dot(0.26f, -0.25f, 0.08f, pale); line(-0.28f, 0.14f, -0.12f, 0.24f, 0.12f, 0.24f, 0.28f, 0.14f, c = pale) }
        Case.OAK -> { dot(-0.24f, -0.20f, 0.29f); dot(0.24f, -0.20f, 0.29f); dot(0f, -0.38f, 0.28f); box(-0.13f, 0f, 0.26f, 0.58f, 0.03f); line(-0.34f, 0.58f, 0.34f, 0.58f); box(-0.06f, 0.22f, 0.12f, 0.20f, 0.05f, pale) }
        Case.MUSEUM -> { box(-0.36f, 0.24f, 0.72f, 0.10f, 0.02f); box(-0.28f, 0.34f, 0.56f, 0.26f, 0.02f); oval(0f, 0.02f, 0.25f, 0.24f); dot(0f, -0.32f, 0.17f); line(0.15f, -0.32f, 0.27f, -0.28f); line(0f, -0.48f, 0.05f, -0.60f); dot(0.05f, -0.35f, 0.03f, pale) }
        Case.SHADOWS -> { oval(0f, 0.14f, 0.40f, 0.42f); dot(0f, -0.34f, 0.17f); line(-0.08f, -0.48f, -0.20f, -0.64f); line(0.08f, -0.48f, 0.20f, -0.64f); line(0f, -0.20f, 0f, 0.52f, c = pale); for (q in intArrayOf(-1, 1)) { dot(q * 0.19f, 0.02f, 0.07f, pale); dot(q * 0.17f, 0.30f, 0.06f, pale) } }
    } }
}
private val PAPER = Color(0xFFF6EBD6)
