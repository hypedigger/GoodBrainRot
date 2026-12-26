package com.goodbrainrot.app.ui.museum

import android.content.res.Configuration
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.AnimalSoundPlayer
import com.goodbrainrot.app.data.Animals
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.DarkEdges
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.toy.TripName
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.delay

/**
 * « Le musée vivant » : on choisit un animal, on le fait tourner du doigt, on s'approche, on le touche. Il vit tout seul, il
 * répond, et la galerie le montre à sa vraie taille près d'un enfant et d'une voiture. Rien à réussir.
 */
@Composable
fun MuseumScreen(onBack: () -> Unit) {
    val context = LocalContext.current; val conf = LocalConfiguration.current
    val land = conf.orientation == Configuration.ORIENTATION_LANDSCAPE; val tablet = min(conf.screenWidthDp, conf.screenHeightDp) >= 600; val small = min(conf.screenWidthDp, conf.screenHeightDp) < 380
    var pick by rememberSaveable { mutableStateOf(Kind.ANIMALS[0]) }; var sizes by rememberSaveable { mutableStateOf(false) }
    val scene = remember { MuseumScene(context.applicationContext) }; val view = remember(scene) { MuseumView(context, scene) }
    var shown by remember { mutableStateOf(false) }; var flat by remember { mutableStateOf(false) }; var idle by remember { mutableStateOf(0f) }
    /** Dans la galerie des tailles : tout le monde à la fois. */
    var all by remember(pick, sizes) { mutableStateOf(false) }
    /** La phrase au bandeau ; dites une fois chacune. */
    var fact by remember { mutableStateOf<Int?>(null) }; val told = remember { HashSet<Int>() }
    val face = if (tablet) 84.dp else if (small) 52.dp else 60.dp; val tool = if (tablet) 84.dp else if (small) 56.dp else 64.dp
    // la place prise par la plaque et par les boutons, mesurée : l'animal se cadre dans ce qui reste
    val dp = LocalDensity.current.density; var full by remember { mutableStateOf(IntSize.Zero) }; var plaque by remember { mutableStateOf(Offset(64f * dp, 90f * dp)) }; var low by remember { mutableStateOf(0f) }
    if (full.width > 0 && low > 0f) scene.room = Room.of(full.width.toFloat(), full.height.toFloat(), land && !sizes, plaque.x, plaque.y, low, dp)
    DarkEdges(pick.place.water && !sizes)

    LaunchedEffect(pick, sizes) { fact = null; idle = 0f; scene.show(pick, sizes) }
    LaunchedEffect(scene) { var last = withFrameNanos { it }; while (true) withFrameNanos { now -> idle += (now - last) / 1e9f; last = now; flat = scene.failed; shown = flat || scene.shown == pick && scene.sized == sizes && scene.frames > 2 } }
    fun say(res: Int, again: Boolean) { fact = res; if (again || told.add(res)) Tts.speak(context.getString(res)) }
    // arrivé : son nom, tout haut
    LaunchedEffect(shown, pick, sizes) { if (shown) {
        // toujours son nom d'abord ; dans la galerie, sa taille ensuite
        delay(450); Tts.speak(context.getString(pick.nameRes))
        if (sizes) { delay(500); var left = 2500L; while (left > 0 && Tts.isSpeaking) { delay(40); left -= 40 }; delay(200); say(pick.sizeRes, true) }
    } }
    DisposableEffect(scene) {
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        scene.onTouch = { k, _, bone -> main.post {
            Haptics.tap(context); idle = 0f
            if (sizes) { if (!k.people && k != pick) pick = k } else k.parts.firstOrNull { p -> p.bones.any { bone.startsWith(it) } }?.let { p -> scene.play(p.act); if (p.say in told) fact = p.say else { AnimalSoundPlayer.stop(); say(p.say, false) } }
        } }
        scene.onMiss = { main.post { if (!sizes) scene.play(Act.LOOK) } }
        onDispose { scene.onTouch = null; scene.onMiss = null }
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, view) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) view.onPause(); if (e == Lifecycle.Event.ON_RESUME) view.onResume() }
        owner.lifecycle.addObserver(obs); onDispose { owner.lifecycle.removeObserver(obs); view.onPause(); AnimalSoundPlayer.stop(); Tts.stop() }
    }
    fun call() { idle = 0f; Tts.stop(); scene.play(Act.CALL); Animals.byKey(pick.voice ?: return)?.let { AnimalSoundPlayer.play(context, it, sayNameAfter = false, speakIfMissing = false) } }

    Box(Modifier.fillMaxSize()) {
        val dusk = Brush.verticalGradient(listOf(Color(0xFF2B2520), Color(0xFF14110F)))
        BoxWithConstraints(Modifier.bleed().fillMaxSize().onSizeChanged { full = it }.background(dusk)) {
            val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
            if (!flat) AndroidView(factory = { view.also { it.onResume() } }, modifier = Modifier.fillMaxSize())
            else Image(painterResource(pick.portrait), null, Modifier.align(Alignment.Center).size(260.dp).clip(CircleShape))
            Box(Modifier.fillMaxSize().pointerInput(scene, w, h, sizes) {
                awaitEachGesture {
                    val d = awaitFirstDown(); var far = 0f; var many = false; scene.held = true; idle = 0f
                    while (true) { val e = awaitPointerEvent(); if (e.changes.none { it.pressed }) break; val fingers = e.changes.count { it.pressed }
                        if (fingers > 1) { many = true; val z = e.calculateZoom(); if (e.calculateCentroidSize() > 1f && z > 0f) scene.zoomBy(1f / z) }
                        val m = e.calculatePan(); far += hypot(m.x, m.y)
                        if (many || far > viewConfiguration.touchSlop) scene.turnBy(-m.x / min(w, h) * if (sizes) 1f else 3.4f, m.y / min(w, h) * 2.2f)
                        e.changes.forEach { it.consume() } }
                    scene.held = false; if (!many && far <= viewConfiguration.touchSlop && shown) scene.touch(d.position.x / w, d.position.y / h)
                }
            })
        }
        // le voile du chargement : la salle s'allume
        val veil by animateFloatAsState(if (shown) 0f else 1f, tween(if (shown) 650 else 220), label = "veil")
        if (veil > 0.01f) Box(Modifier.bleed().fillMaxSize().graphicsLayer { alpha = veil }.background(dusk), contentAlignment = Alignment.Center) {
            Image(painterResource(pick.portrait), null, Modifier.size(if (tablet) 220.dp else 150.dp).graphicsLayer { val k = 1f + 0.03f * sin(idle * 3f); scaleX = k; scaleY = k }.clip(CircleShape).border(3.dp, Color(0xFFD9B777), CircleShape), contentScale = ContentScale.Crop)
        }
        BackButton(onBack = { if (sizes) sizes = false else onBack() })
        // ---- la plaque : le nom, puis ce qu'on vient d'apprendre
        val side = land && !sizes; val room = if (side) Room.plaque(full.width / dp).dp else if (tablet) 620.dp else 470.dp
        if (shown) Column(Modifier.align(if (side) Alignment.TopStart else Alignment.TopCenter).padding(start = 64.dp, end = if (land) 64.dp else 12.dp).onGloballyPositioned { val b = it.boundsInWindow(); plaque = Offset(b.left, b.bottom) }.heightIn(min = 56.dp).widthIn(max = room), verticalArrangement = Arrangement.Center, horizontalAlignment = if (side) Alignment.Start else Alignment.CenterHorizontally) {
            val f = fact ?: if (sizes) pick.sizeRes else null; TripName(stringResource(pick.nameRes), f?.let { stringResource(it) }, tablet, lines = if (side) 3 else 2, both = true) { idle = 0f; if (f != null) say(f, true) else Tts.speak(context.getString(pick.nameRes)) }
        }
        // ---- en bas : les pensionnaires, la voix et la taille (debout, les boutons passent au-dessus de la rangée)
        val list = rememberLazyListState(initialFirstVisibleItemIndex = (Kind.ANIMALS.indexOf(pick) - 1).coerceAtLeast(0))
        // celui qu'on choisit se montre en entier
        LaunchedEffect(pick) { val i = Kind.ANIMALS.indexOf(pick); val v = list.layoutInfo; val me = v.visibleItemsInfo.firstOrNull { it.index == i }; if (v.visibleItemsInfo.isNotEmpty() && (me == null || me.offset < 0 || me.offset + me.size > v.viewportEndOffset - v.afterContentPadding)) list.animateScrollToItem((i - 2).coerceAtLeast(0)) }
        @Composable fun Faces(m: Modifier) = LazyRow(m.fadeEdges(), state = list, contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
            items(Kind.ANIMALS) { k -> val on = k == pick; val name = stringResource(k.nameRes)
                Image(painterResource(k.portrait), name, Modifier.size(face).graphicsLayer { val s = if (on) 1f else 0.88f; scaleX = s; scaleY = s }.shadow(if (on) 8.dp else 3.dp, CircleShape).clip(CircleShape).border(if (on) 3.dp else 1.5.dp, if (on) Color(0xFFFFC95C) else Color(0xB3FFFFFF), CircleShape)
                    .clickable(role = Role.Button) { if (k != pick) { Tts.stop(); AnimalSoundPlayer.stop(); pick = k } else Tts.speak(context.getString(k.nameRes)) }, contentScale = ContentScale.Crop) }
        }
        @Composable fun Tools() {
            if (!sizes && pick.voice != null) Tool(tool, stringResource(R.string.mu_call), if (idle > 4f && shown) idle else 0f, { call() }) { voice() }
            // la toise allume et éteint la galerie ; la foule n'existe que là
            if (sizes) Tool(tool, stringResource(R.string.mu_everyone), 0f, { idle = 0f; all = !all; scene.everyone = all }, on = all) { crowd() }
            Tool(tool, stringResource(R.string.mu_size), 0f, { idle = 0f; sizes = !sizes }, on = sizes) { ruler() }
        }
        if (land) Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(vertical = 6.dp).onGloballyPositioned { low = it.boundsInWindow().top }, verticalAlignment = Alignment.CenterVertically) { Faces(Modifier.weight(1f)); Tools(); Spacer(Modifier.width(6.dp)) }
        else Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(vertical = 12.dp).onGloballyPositioned { low = it.boundsInWindow().top }, horizontalAlignment = Alignment.End) { Row(Modifier.padding(end = 9.dp, bottom = 12.dp)) { Tools() }; Faces(Modifier.fillMaxWidth()) }
    }
}

/** La rangée s'efface doucement sur ses bords, au lieu d'être coupée net. */
private fun Modifier.fadeEdges() = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent(); val e = 18.dp.toPx() / size.width
    drawRect(Brush.horizontalGradient(0f to Color.Transparent, e to Color.Black, 1f - e to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
}

@Composable
private fun Tool(size: Dp, label: String, idle: Float, onClick: () -> Unit, on: Boolean = false, icon: DrawScope.() -> Unit) =
    Canvas(Modifier.padding(horizontal = 5.dp).size(size).graphicsLayer { val k = 1f + 0.045f * abs(sin(idle * 2.4f)) * min(1f, idle / 5f); scaleX = k; scaleY = k }.shadow(6.dp, RoundedCornerShape(30)).clip(RoundedCornerShape(30)).background(Brush.verticalGradient(if (on) listOf(Color(0xFFFFE08A), Color(0xFFF5B63C)) else listOf(Color(0xFFFFF9EC), Color(0xFFEBDCBF)))).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label; selected = on }) { icon() }

private val INK = Color(0xFF5A3F26); private val HOT = Color(0xFFD9692B)
/** Une bouche d'où partent des ondes. */
private fun DrawScope.voice() { val u = size.width; val c = Offset(u * 0.27f, u * 0.5f)
    drawPath(Path().apply { moveTo(u * 0.18f, u * 0.40f); lineTo(u * 0.30f, u * 0.40f); lineTo(u * 0.46f, u * 0.26f); lineTo(u * 0.46f, u * 0.74f); lineTo(u * 0.30f, u * 0.60f); lineTo(u * 0.18f, u * 0.60f); close() }, INK)
    for (k in 1..3) { val r = u * (0.16f + 0.115f * k); drawArc(HOT, -36f, 72f, false, c + Offset(-r + u * 0.06f, -r), Size(r * 2, r * 2), style = Stroke(u * 0.055f, cap = StrokeCap.Round)) } }
/** Un petit et un grand, avec la toise. */
private fun DrawScope.ruler() { val u = size.width; val st = Stroke(u * 0.055f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    drawLine(INK, Offset(u * 0.80f, u * 0.17f), Offset(u * 0.80f, u * 0.83f), u * 0.05f, StrokeCap.Round); for (k in 0..4) drawLine(INK, Offset(u * (if (k % 2 == 0) 0.68f else 0.73f), u * (0.17f + 0.165f * k)), Offset(u * 0.80f, u * (0.17f + 0.165f * k)), u * 0.045f, StrokeCap.Round)
    drawCircle(HOT, u * 0.065f, Offset(u * 0.24f, u * 0.53f)); drawPath(Path().apply { moveTo(u * 0.24f, u * 0.62f); lineTo(u * 0.24f, u * 0.72f); moveTo(u * 0.17f, u * 0.83f); lineTo(u * 0.24f, u * 0.71f); lineTo(u * 0.31f, u * 0.83f); moveTo(u * 0.16f, u * 0.66f); lineTo(u * 0.32f, u * 0.66f) }, HOT, style = st)
    drawPath(Path().apply { moveTo(u * 0.50f, u * 0.81f); lineTo(u * 0.50f, u * 0.22f); moveTo(u * 0.42f, u * 0.31f); lineTo(u * 0.50f, u * 0.21f); lineTo(u * 0.58f, u * 0.31f) }, INK, style = st) }
/** Trois silhouettes de tailles croissantes. */
private fun DrawScope.crowd() { val u = size.width; for ((x, h) in listOf(0.24f to 0.20f, 0.45f to 0.34f, 0.71f to 0.56f)) { drawRoundRect(if (x < 0.3f) HOT else INK, Offset(u * (x - 0.03f - h * 0.17f), u * (0.80f - h)), Size(u * (0.06f + h * 0.34f), u * h), androidx.compose.ui.geometry.CornerRadius(u * 0.06f)) }; drawLine(INK, Offset(u * 0.14f, u * 0.85f), Offset(u * 0.88f, u * 0.85f), u * 0.045f, StrokeCap.Round) }
