package com.goodbrainrot.app.ui.sling

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.GamePauseMenu
import com.goodbrainrot.app.ui.rememberGamePause
import com.goodbrainrot.app.ui.KeepFullFrameRate
import com.goodbrainrot.app.ui.QuizFont
import com.goodbrainrot.app.ui.QuizInk
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.clickableNoRipple
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.unbleed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs

// ===========================================================================
// Le lance-pastèque — l'écran : la vue 3D, le geste (tirer n'importe où sur l'écran), le panier de fruits, le compteur
// de cubes, puis l'écran de fin. Le choix des tours est dans SlingMenu.
// ===========================================================================

internal val FRUIT_NAMES = intArrayOf(R.string.sling_fruit_0, R.string.sling_fruit_1, R.string.sling_fruit_2, R.string.sling_fruit_3, R.string.sling_fruit_4, R.string.sling_fruit_5)
private val POWERS = intArrayOf(R.string.sling_power_0, R.string.sling_power_1, R.string.sling_power_2, R.string.sling_power_3, R.string.sling_power_4, R.string.sling_power_5)
internal val WORLD_NAMES = intArrayOf(R.string.sling_world_0, R.string.sling_world_1, R.string.sling_world_2, R.string.sling_world_3)

/** Ce que dit la voix d'une tour (chiffre, lettre, forme) ; null : une tour à compter. */
@Composable
internal fun towerWord(t: Tower): String? = when (t.learn) {
    Learn.DIGIT -> t.say
    Learn.LETTER -> stringResource(R.string.sling_letters).getOrNull("ABCE".indexOf(t.say))?.toString() ?: t.say
    Learn.SHAPE -> stringResource(when (t.say) { "CIRCLE" -> R.string.shape_circle; "TRIANGLE" -> R.string.shape_triangle; "HEART" -> R.string.shape_heart; "MOON" -> R.string.shape_moon; "HEXAGON" -> R.string.shape_hexagon; else -> R.string.shape_star })
    Learn.COUNT -> null
}

/** Dernier décor ouvert (mémoire du processus). */
private object SlingMemory { var world = Worlds.MEADOW; var fruit = Fruit.WATERMELON }

@Composable
fun SlingScreen(onBack: () -> Unit, onOpenReward: (String) -> Unit = {}) {
    val context = LocalContext.current
    val game = remember { SlingGame().also { it.basket = SlingMemory.fruit } }
    val renderer = remember { SlingRenderer(game) }
    val view = remember { SlingGlView(context, renderer) }
    var failed by remember { mutableStateOf(false) }
    var world by remember { mutableIntStateOf(SlingMemory.world) }
    var tower by remember { mutableStateOf<Tower?>(null) }

    DisposableEffect(view) { onDispose { view.onPause(); game.close(); Tts.stop() } }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, view) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) { game.cancel(); view.onPause() } else if (e == Lifecycle.Event.ON_RESUME) view.onResume() }
        owner.lifecycle.addObserver(obs); onDispose { owner.lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(Unit) {
        SlingSound.prepare()
        while (!renderer.shown && !renderer.failed) delay(60)
        failed = renderer.failed
        while (true) { delay(1000); if (renderer.failed) { failed = true; break } }
    }
    // le décor visité se prépare hors du fil principal ; les autres suivent pendant qu'on choisit une tour
    LaunchedEffect(world, tower) {
        SlingMemory.world = world
        val t = tower
        if (t != null) game.play(t) else { val done = SlingRecords.all(); game.showcase(world, Towers.of(world).let { l -> l.firstOrNull { it.id !in done } ?: l.last() }) }
        withContext(Dispatchers.Default) {
            SlingMeshes.noise.size; SlingMeshes.world(world); SlingMeshes.fruits.size; SlingMeshes.sling.count
            for (w in 0 until Worlds.COUNT) SlingMeshes.world(w)
        }
    }
    var ended by remember { mutableStateOf(false) }        // la tour est tombée : l'écran de fin est là
    val playing = tower != null && !ended && !failed
    androidx.activity.compose.BackHandler(enabled = tower != null && !playing) { tower = null }
    val pause = rememberGamePause(playing)
    LaunchedEffect(pause.open) { game.cancel() }

    Box(Modifier.bleed().fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF6FBDF2), Color(0xFFD8F1FF))))) {
        if (!failed) AndroidView(factory = { view.also { it.onResume() } }, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().unbleed()) {
            when {
                failed -> Box(Modifier.fillMaxSize().padding(40.dp), contentAlignment = Alignment.Center) { QuizText(stringResource(R.string.sling_no_3d), 20f, maxLines = 4) }
                tower == null -> SlingMenu(world, onWorld = { world = it; SlingSound.tap() }, onRoom = renderer::room) { SlingSound.tap(); tower = it }
                else -> Unit
            }
        }
        tower?.let { t -> if (!failed) SlingPlay(game, renderer, t, onReward = onOpenReward, onFruit = { SlingMemory.fruit = it; game.choose(it) }, onReplay = { game.play(t) }, onNext = { val l = Towers.ALL; val n = l[(l.indexOf(t) + 1) % l.size]; world = n.world; tower = n }, onMenu = { tower = null }, onEnded = { ended = it }) }
        Box(Modifier.fillMaxSize().unbleed()) { BackButton(onBack = { if (playing) pause.show() else if (tower != null) tower = null else onBack() }, modifier = Modifier.align(Alignment.TopStart)) }
        GamePauseMenu(pause, Color(0xFFC22B45), onRestart = { tower?.let { game.play(it) } }, onQuit = { tower = null })
    }
}

/** Une partie : tout ce qui se pose sur la 3D. */
@Composable
private fun SlingPlay(game: SlingGame, renderer: SlingRenderer, tower: Tower, onReward: (String) -> Unit, onFruit: (Int) -> Unit, onReplay: () -> Unit, onNext: () -> Unit, onMenu: () -> Unit, onEnded: (Boolean) -> Unit) {
    KeepFullFrameRate()
    var state by remember { mutableIntStateOf(SlingGame.BUILD) }
    var fallen by remember { mutableIntStateOf(0) }
    var need by remember { mutableIntStateOf(1) }
    var counted by remember { mutableIntStateOf(0) }
    var countSeq by remember { mutableIntStateOf(-1) }
    var won by remember { mutableStateOf<SlingWin?>(null) }
    var fruit by remember { mutableIntStateOf(game.basket) }
    var throws by remember { mutableIntStateOf(0) }
    var pulling by remember { mutableStateOf(false) }
    val clock = remember { mutableFloatStateOf(0f) }
    val word = towerWord(tower)
    val cheers = listOf(stringResource(R.string.vroum_cheer1), stringResource(R.string.vroum_cheer2), stringResource(R.string.vroum_cheer3))

    LaunchedEffect(tower) {
        var seq = game.countSeq; var wonAt = game.wonSeq; var build = -1
        while (true) {
            withFrameNanos { clock.floatValue = it / 1e9f % 1000f }
            if (game.tower !== tower) continue
            state = game.state; fallen = game.fallen; need = game.need; throws = game.throws; pulling = game.pulling
            if (game.buildSeq != build) { build = game.buildSeq; won = null; countSeq = -1; counted = 0; seq = game.countSeq; wonAt = game.wonSeq; if (word != null) Tts.speak(word) }
            if (game.countSeq != seq) {
                seq = game.countSeq; counted = game.counted; countSeq = seq
                // un par un jusqu'à dix, puis le total quand il y en a plus
                if (game.countDone > 0) Tts.speak("${game.countDone}") else if (game.counted in 1..SlingGame.SPOKEN && game.state == SlingGame.COUNT) Tts.speak("${game.counted}")
            }
            if (game.wonSeq != wonAt) { wonAt = game.wonSeq; won = SlingWin.of(tower, game.throws, game.bestThrow) }
        }
    }
    LaunchedEffect(won) {
        onEnded(won != null)
        val w = won ?: return@LaunchedEffect
        delay(500); if (word != null) { Tts.speak(word); delay(1100) }
        Tts.speak(cheers[w.stars - 1])
    }

    Box(Modifier.fillMaxSize().pointerInput(tower) {
        // un seul doigt compte : celui qui se pose le premier. On tire vers le bas ; un enfant qui pousse vers la tour
        // tire aussi (même geste, à l'envers).
        val runY = minOf(size.height * 0.30f, 230.dp.toPx()); val runX = 165.dp.toPx()
        awaitPointerEventScope {
            while (true) {
                val down = awaitPointerEvent().changes.firstOrNull { it.pressed && !it.previousPressed && !it.isConsumed } ?: continue
                if (!game.touch()) continue
                var x = 0f; var y = 0f
                while (true) {
                    val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                    if (c == null) { game.cancel(); break }
                    x = c.position.x - down.position.x; y = c.position.y - down.position.y
                    val up = y < 0f && -y > abs(x) * 0.6f
                    game.drag((if (up) -x else x) / runX, abs(y) / runY)
                    c.consume()
                    if (!c.pressed) { game.release(); break }
                }
            }
        }
    })
    // ralenti : les bords s'assombrissent à peine
    Canvas(Modifier.fillMaxSize()) {
        clock.floatValue
        val s = game.slow
        if (s > 0.02f) drawRect(Brush.radialGradient(listOf(Color(0x00101030), Color(0x00101030), Color(0xB0101030)), center, size.maxDimension * 0.62f), alpha = s * 0.75f)
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val fullW = maxWidth; val fullH = maxHeight
        // le numéro du cube compté, posé dessus
        if (state == SlingGame.COUNT && countSeq >= 0 && counted > 0) CountBubble(game, counted, countSeq, clock, fullW, fullH)
        // le doigt qui montre le geste
        Canvas(Modifier.fillMaxSize()) { clock.floatValue; if (state == SlingGame.AIM && game.hint > 0f && !game.pulling) finger(Offset(game.heldSx * size.width, game.heldSy * size.height), 46.dp.toPx(), game.hint) }
        BoxWithConstraints(Modifier.fillMaxSize().unbleed()) {
            val land = maxWidth > maxHeight
            val big = (minOf(maxWidth, maxHeight) / 400.dp).coerceIn(0.85f, 1.7f)
            if (won == null) {
                // debout, l'image remonte un peu : la fronde tirée reste au-dessus du panier
                SideEffect { if (land) renderer.room(-0.03f, 0.10f, 1f, 0.82f) else renderer.room(0f, 0.13f, 1f, 0.82f) }
                BlockPill(counted, fallen, need, tower.blocks.size, big, if (land) Modifier.align(Alignment.TopStart).padding(top = 9.dp, start = 66.dp) else Modifier.align(Alignment.TopCenter).padding(top = 10.dp, start = 66.dp, end = 66.dp))
                if (state == SlingGame.AIM && throws == 0) Box((if (land) Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp) else Modifier.align(Alignment.TopCenter).padding(top = 14.dp + 48.dp * big)).menuGlass(18.dp).padding(horizontal = 18.dp, vertical = 8.dp)) { QuizText(stringResource(R.string.sling_hint), 20f * big, minSp = 12f) }
                val side = if (land) minOf((maxHeight - 40.dp) / 6.7f, 66.dp * big) else minOf((maxWidth - 40.dp) / 6.7f, 66.dp * big)
                Basket(fruit, land, side, (state == SlingGame.AIM && !pulling) || state == SlingGame.BUILD, if (land) Modifier.align(Alignment.CenterEnd).padding(end = 8.dp) else Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp)) { fruit = it; onFruit(it); SlingSound.tap() }
                PowerTip(fruit, if (land) Modifier.align(Alignment.BottomCenter).padding(bottom = if (throws == 0) 26.dp + 40.dp * big else 14.dp, start = 60.dp, end = 90.dp) else Modifier.align(Alignment.BottomCenter).padding(bottom = side + 34.dp, start = 16.dp, end = 16.dp), big)
            } else SlingEnd(won!!, land, onMenu = onMenu, onReplay = onReplay, onNext = onNext, onReward = onReward, onRoom = renderer::room)
        }
    }
}

/** Compteur : un cube, combien sont par terre, et la jauge jusqu'au drapeau. */
@Composable
private fun BlockPill(counted: Int, fallen: Int, need: Int, total: Int, big: Float, modifier: Modifier) {
    val desc = stringResource(R.string.sling_blocks, fallen, total)
    val fill by animateFloatAsState((fallen.toFloat() / need).coerceIn(0f, 1f), spring(dampingRatio = 0.7f, stiffness = 200f), label = "fill")
    Row(modifier.menuGlass(18.dp).semantics { contentDescription = desc }.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Canvas(Modifier.size(26.dp * big)) { blockIcon() }
        Text("${maxOf(counted, 0)}", fontFamily = QuizFont, fontWeight = FontWeight.Black, fontSize = (22f * big).sp, color = QuizInk, maxLines = 1, softWrap = false)
        Canvas(Modifier.width(112.dp * big).height(16.dp * big)) {
            val r = CornerRadius(size.height / 2)
            drawRoundRect(Color(0x33203050), size = size, cornerRadius = r)
            if (fill > 0.01f) drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFD75E), Color(0xFFFF9A2E))), size = Size(maxOf(size.height, size.width * fill), size.height), cornerRadius = r)
            drawRoundRect(Color.White, Offset(size.height * 0.4f, size.height * 0.18f), Size((size.width * fill - size.height * 0.8f).coerceAtLeast(0f), size.height * 0.2f), CornerRadius(size.height * 0.1f), alpha = 0.6f)
        }
    }
}

@Composable
private fun CountBubble(game: SlingGame, n: Int, seq: Int, clock: androidx.compose.runtime.MutableFloatState, w: Dp, h: Dp) {
    val pop = remember { Animatable(0f) }
    LaunchedEffect(seq) { pop.snapTo(0.2f); pop.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 620f)) }
    val d = 74.dp
    val px = with(LocalDensity.current) { Triple(w.toPx(), h.toPx(), d.toPx()) }
    Box(Modifier.size(d).graphicsLayer {
        clock.floatValue
        // cube envolé ou éclaté : le numéro s'affiche en haut, au milieu
        val on = game.countX in 0.04f..0.96f && game.countY in 0.05f..0.95f
        translationX = (if (on) game.countX else 0.5f) * px.first - px.third / 2; translationY = (if (on) game.countY else 0.24f) * px.second - px.third * 0.9f
        scaleX = pop.value; scaleY = pop.value
    }.shadow(6.dp, CircleShape), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) { drawCircle(Color.White); drawCircle(Brush.verticalGradient(listOf(Color(0xFF86C5FF), Color(0xFF2F7FE0))), radius = size.minDimension * 0.44f) }
        Text("$n", fontFamily = QuizFont, fontWeight = FontWeight.Black, fontSize = with(LocalDensity.current) { (d * (if (n > 9) 0.46f else 0.56f)).toSp() }, color = Color.White, maxLines = 1, softWrap = false)
    }
}

/** Le panier : les six fruits, à toucher entre deux tirs ; il s'efface pendant le tir pour laisser voir. */
@Composable
private fun Basket(selected: Int, vertical: Boolean, side: Dp, enabled: Boolean, modifier: Modifier, onPick: (Int) -> Unit) {
    val fade by animateFloatAsState(if (enabled) 1f else 0f, label = "basket")
    val items: @Composable () -> Unit = {
        for (k in 0 until Fruit.COUNT) {
            val name = stringResource(FRUIT_NAMES[k]); val on = k == selected
            val s by animateFloatAsState(if (on) 1.08f else 0.86f, spring(dampingRatio = 0.45f, stiffness = 420f), label = "fruit")
            Box(Modifier.size(side).graphicsLayer { scaleX = s; scaleY = s }.then(if (on) Modifier.quizPaper(k * 3 + 1, 18.dp, color = Color(0xFFFFF3C9), lift = 4.dp) else Modifier).then(if (enabled) Modifier.clickableNoRipple { onPick(k) } else Modifier).semantics { contentDescription = name }.padding(side * 0.13f)) { Canvas(Modifier.fillMaxSize()) { fruitIcon(k) } }
        }
    }
    val m = modifier.graphicsLayer { alpha = fade }.menuGlass(24.dp).padding(5.dp)
    if (vertical) Column(m, verticalArrangement = Arrangement.spacedBy(2.dp)) { items() } else Row(m, horizontalArrangement = Arrangement.spacedBy(2.dp)) { items() }
}

/** Ce que fait le fruit qu'on vient de choisir, deux secondes et demie. */
@Composable
private fun PowerTip(fruit: Int, modifier: Modifier, big: Float) {
    var show by remember { mutableStateOf(false) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(fruit) { if (first) { first = false; return@LaunchedEffect }; show = true; delay(2500); show = false }
    AnimatedVisibility(show, modifier, enter = fadeIn(), exit = fadeOut()) { Box(Modifier.menuGlass(16.dp).padding(horizontal = 16.dp, vertical = 7.dp)) { QuizText(stringResource(POWERS[fruit]), 17f * big, minSp = 11f, maxLines = 2, weight = FontWeight.Bold, modifier = Modifier.widthIn(max = 420.dp)) } }
}
