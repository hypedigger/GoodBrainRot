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
import androidx.compose.runtime.getValue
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

private val Line.text: Int get() = when (this) { Line.PULL -> R.string.trail_say_pull; Line.PAPER -> R.string.trail_say_paper; Line.LAMP -> R.string.trail_say_lamp; Line.DOOR -> R.string.trail_say_door; Line.WOOL -> R.string.trail_say_wool; Line.CHEST -> R.string.trail_say_chest
    Line.FOUND -> R.string.trail_say_found; Line.HANKY -> R.string.trail_say_hanky; Line.WRONG -> R.string.trail_say_wrong; Line.WHY -> R.string.trail_say_why; Line.SOLVED -> R.string.trail_say_solved }

private fun ladder(): Ladder { val v = (ChildData.text(TRAIL_LEVEL) ?: "").split("|").mapNotNull { it.toIntOrNull() }; return if (v.size == 2) Ladder(v[0].coerceIn(1, 4), v[1].coerceIn(0, 1)) else Ladder() }
private fun plan(seed: Long): Plan = TrailMaker.make(seed, Case.BELL, Tts.currentLocale().language, ladder().level)

/**
 * « La piste secrète » : une enquête pour qui connaît ses lettres et ses chiffres sans lire encore. Tout est dit, rien n'est écrit ;
 * chaque lettre ou chiffre trouvé ouvre quelque chose.
 */
@Composable
fun TrailScreen(onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current; val conf = LocalConfiguration.current; val tablet = min(conf.screenWidthDp, conf.screenHeightDp) >= 600
    var seed by rememberSaveable { mutableLongStateOf(Random.nextLong(1L, 1_000_000_000L)) }; var at by rememberSaveable { mutableIntStateOf(0) }; var ended by rememberSaveable { mutableStateOf(false) }
    val stage = remember { TrailStage(plan(seed), at) }; val view = remember { LabGlView(context, LabRenderer(context, stage, { GardenRoom() }, { TrailProps.warm() })) }
    // les suspects ont leur scène à eux, avec les animaux de la forêt : elle se construit pendant qu'on cherche les chiffres
    var friends by remember { mutableStateOf<SuspectsScene?>(null) }; var animals by remember { mutableStateOf(false) }; var parting by remember { mutableFloatStateOf(0f) }
    var shown by remember { mutableStateOf(false) }; var line by remember { mutableStateOf(Line.PULL) }; remember { stage.forest = true; 0 }; var clock by remember { mutableFloatStateOf(0f) }
    DarkEdges()
    fun tell(l: Line) { line = l; Tts.speak(context.getString(l.text)) }
    LaunchedEffect(stage) {
        var last = withFrameNanos { it }; var quiet = 0f; val wait = ArrayDeque<Line>()
        while (true) withFrameNanos { now ->
            val dt = (now - last) / 1e9f; last = now; clock += dt; quiet -= dt; shown = view.renderer.failed || view.renderer.shown; at = stage.at
            if (at in TrailStage.LINEUP - 1..TrailStage.LINEUP && friends == null && stage.forest) friends = SuspectsScene(stage) { n -> forestPainting(context, n) }
            friends?.let { s -> if (s.failed) { stage.forest = false; animals = false; friends = null; s.close() } else if (at == TrailStage.LINEUP && !s.done) animals = true else if (s.done && animals) { parting += dt; if (parting > 0.40f) { parting = 0f; animals = false; stage.go() } } else if (at > TrailStage.LINEUP) { friends = null; s.close() } }
            while (true) { val (n, v) = stage.takeNoise() ?: break; noise(n, v); if (n == Noise.CLICK || n == Noise.THUD || n == Noise.UNLOCK) Haptics.tap(context) }
            // le signe touché se nomme tout de suite ; la phrase attend qu'il soit dit
            stage.takeName()?.let { Tts.speak(it); quiet = 1.1f }
            stage.takeLine()?.let { wait.addLast(it) }
            if (shown && quiet <= 0f && !ended) wait.removeFirstOrNull()?.let { tell(it); if (wait.isNotEmpty()) quiet = 3.2f }
            if (stage.over && !ended) {
                ended = true; val l = ladder().after(stage.named); ChildData.put(TRAIL_LEVEL to "${l.level}|${l.good}", TRAIL_DONE to ChildData.set(TRAIL_DONE) + stage.plan.case.name); Settings.addCoins(Rewards.TRAIL_CASE); Haptics.success(context)
            }
        }
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, view) {
        GameMusic.playRes(context, R.raw.gz_lofi)
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) view.onPause(); if (e == Lifecycle.Event.ON_RESUME && !animals) view.onResume() }
        owner.lifecycle.addObserver(obs); onDispose { owner.lifecycle.removeObserver(obs); view.onPause(); friends?.close(); GameMusic.stop(); Tts.stop() }
    }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.bleed().fillMaxSize().background(DUSK))
        BoxWithConstraints(Modifier.bleed().fillMaxSize()) {
            val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat(); val d = LocalDensity.current; val upright = h > w
            stage.dp = 1f / maxWidth.value; val top = (WindowInsets.safeDrawing.getTop(d) + with(d) { (if (upright) 62.dp else 8.dp).toPx() }) / h; stage.top = top; stage.bottom = (WindowInsets.safeDrawing.getBottom(d) + with(d) { (if (upright) 20.dp else 0.dp).toPx() }) / h
            AndroidView(factory = { view.also { it.onResume() } }, modifier = Modifier.fillMaxSize())
            val s = friends; if (animals && s != null) { s.room = floatArrayOf(0f, top, 1f, 1f - stage.bottom); Animals(s, parting > 0f) { on -> if (on) { view.onPause(); view.visibility = View.INVISIBLE } else { view.visibility = View.VISIBLE; view.onResume() } } }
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
            Box(Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 10.dp).size(if (tablet) 76.dp else 60.dp).menuGlass(38.dp).clip(CircleShape).clickable(role = Role.Button) { tell(line) }.semantics { contentDescription = again }, contentAlignment = Alignment.Center) { Box(Modifier.graphicsLayer { val k = if (tablet) 1.7f else 1.35f; scaleX = k; scaleY = k }) { Speaker() } } }
        if (ended) ToyEnd(stringResource(R.string.end_well_done), Rewards.TRAIL_CASE, false, onBack = onBack, onReplay = { ended = false; at = 0; seed = Random.nextLong(1L, 1_000_000_000L); stage.again(plan(seed)) }, onOpenReward = onOpenReward) { m, _ -> Passport(ChildData.set(TRAIL_DONE), stage.plan.case, m) }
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

/** Des bruits que l'appli a déjà. Le grincement, le rouleau, l'encre et la vraie cloche sont nouveaux : muets tant qu'ils n'ont pas été écoutés. */
private fun noise(n: Noise, v: Float) { fun one(name: String, k: Float, lo: Float = 0.94f) { Sfx.play("${name}_${1 + Random.nextInt(3)}", k * v, lo + 0.14f * Random.nextFloat()) }
    when (n) { Noise.ROPE -> Sfx.play("gz_swish", 0.18f * v); Noise.THUD -> one("rl_wood", 0.40f, 0.62f); Noise.PAPER -> Sfx.play("gz_swish", 0.28f * v); Noise.RATTLE -> one("rl_metal", 0.22f); Noise.CLICK -> one("rl_wood", 0.26f, 1.15f)
        Noise.UNLOCK -> one("rl_metal", 0.42f); Noise.LIFT -> one("rl_wood", 0.22f); Noise.PEEP -> SoundEngine.playBubblePopRising(3); Noise.INK, Noise.CREAK, Noise.ROLL, Noise.BELL -> {} } }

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
    // la cloche ; les autres affaires auront leur dessin
    translate(o.x, o.y - r * 0.04f) {
        val p = Path().apply { moveTo(-r * 0.50f, r * 0.34f); cubicTo(-r * 0.30f, r * 0.16f, -r * 0.36f, -r * 0.44f, 0f, -r * 0.46f); cubicTo(r * 0.36f, -r * 0.44f, r * 0.30f, r * 0.16f, r * 0.50f, r * 0.34f); close() }
        drawPath(p, ink); drawCircle(ink, r * 0.10f, Offset(0f, -r * 0.52f), style = Stroke(r * 0.06f)); drawCircle(ink, r * 0.11f, Offset(0f, r * 0.45f)); drawRoundRect(Color(0xFFF6EBD6).copy(alpha = 0.9f * a), Offset(-r * 0.33f, r * 0.14f), Size(r * 0.66f, r * 0.06f), CornerRadius(r * 0.03f))
    }
}
