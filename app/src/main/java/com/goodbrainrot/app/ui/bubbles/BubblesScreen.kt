package com.goodbrainrot.app.ui.bubbles

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.goodbrainrot.app.Haptics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import com.goodbrainrot.app.R
import kotlinx.coroutines.launch
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.HighScores
import com.goodbrainrot.app.ui.ArcadeController
import com.goodbrainrot.app.ui.ArcadeLevel
import com.goodbrainrot.app.ui.ArcadePhase
import com.goodbrainrot.app.ui.ArcadeTimer
import com.goodbrainrot.app.ui.arcadeScoreKey
import com.goodbrainrot.app.ui.clickableNoRipple
import com.goodbrainrot.app.ui.rememberArcadeController
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ===========================================================================
// « Les bulles » — écran Compose posé sur la vue OpenGL : choix du niveau (trois cartes-fenêtres
// sur les décors animés), bandeau de jeu, écran de fin. Les règles (chrono, score, records par
// niveau et par durée, pause en arrière-plan, mode Bébé sans chrono) restent celles d'ArcadeController.
// ===========================================================================

/** Rubik (déjà embarquée, latin + cyrillique) : la police des écrans de jeu de l'appli. */
private val BubbleFont = FontFamily(
    Font(R.font.rubik_medium, FontWeight.Normal), Font(R.font.rubik_medium, FontWeight.Medium),
    Font(R.font.rubik_bold, FontWeight.Bold), Font(R.font.rubik_black, FontWeight.Black)
)
private val SoftShadow = Shadow(Color(0x73000000), Offset(0f, 2f), 6f)
private val Gold = Color(0xFFFFD66B)
private val Urgent = Color(0xFFFF7AA2)
private val CardShape = RoundedCornerShape(26.dp)

/** Points offerts par la bulle surprise : dix touchers, un peu plus que dix bulles ordinaires. */
private const val TREASURE_BONUS = 15

@Composable
fun BubblesGame(onBack: () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val controller = rememberArcadeController(
        gameKey = HighScores.Games.BUBBLES,
        durationSec = Settings.bubblesDuration.intValue,
        withLevels = true,
        speedRamp = false
    )
    val world = remember { BubblesWorld(density) }
    val renderer = remember { BubblesRenderer(world) }
    val glView = remember { BubblesGlView(context, renderer) }
    var glFailed by remember { mutableStateOf(false) }
    var rootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    // « +15 » qui s'envole de la bulle surprise éclatée
    var bonusToken by remember { mutableIntStateOf(0) }
    var bonusAt by remember { mutableStateOf(Offset.Zero) }

    // la vue GL suit le cycle de vie : rien ne tourne en arrière-plan (le chrono, lui, est géré par ArcadeTimer)
    DisposableEffect(glView) { onDispose { glView.onPause() } }
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, glView) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            when (e) {
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> glView.onPause()
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> glView.onResume()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }
    // shader refusé par le pilote (rarissime) : on le sait dans la première seconde, et on dessine en secours
    LaunchedEffect(renderer) {
        repeat(12) { kotlinx.coroutines.delay(250); if (renderer.failed) glFailed = true }
    }

    // (état dérivé : l'écran entier n'est pas recomposé à chaque tic du chrono)
    val urgent by remember(controller) {
        derivedStateOf { controller.phase == ArcadePhase.PLAYING && controller.scored && controller.timeLeftMs in 1..5000 }
    }
    SideEffect { world.paused = controller.paused; world.urgent = urgent }
    LaunchedEffect(controller.phase) {
        when (controller.phase) {
            ArcadePhase.GAME_OVER -> synchronized(world) {
                world.finish()
                if (controller.isNewTopScore) world.celebrate()
            }
            ArcadePhase.NAME_ENTRY -> controller.phase = ArcadePhase.GAME_OVER   // (plus de saisie de nom)
            else -> {}
        }
    }

    // retour pendant ou après une partie : on revient au choix des bulles (pas à la liste des jeux)
    val toLevels = {
        controller.phase = ArcadePhase.LEVEL_SELECT
        synchronized(world) { world.toMenu() }
    }
    androidx.activity.compose.BackHandler(enabled = controller.phase != ArcadePhase.LEVEL_SELECT) { toLevels() }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0E2A55)).onGloballyPositioned { rootCoords = it }) {
        AndroidView(factory = { glView.also { it.onResume() } }, modifier = Modifier.fillMaxSize())
        if (glFailed) FallbackLayer(world)
        when (controller.phase) {
            ArcadePhase.LEVEL_SELECT -> BubblesLevelSelect(
                controller = controller, glFailed = glFailed,
                onCard = { i, coords ->
                    val root = rootCoords
                    if (root != null && root.isAttached && coords.isAttached) {
                        val r = root.localBoundingBoxOf(coords, clipBounds = false)
                        synchronized(world) { world.setCard(i, r.left, r.top, r.right, r.bottom) }
                    }
                },
                onPick = { lvl ->
                    controller.startGame(lvl)
                    synchronized(world) { world.startGame(lvl.ordinal, controller.speedFactor()) }
                },
                onBack = onBack
            )
            ArcadePhase.PLAYING -> {
                val onTap by rememberUpdatedState<(Offset) -> Unit>({ pos ->
                    when (synchronized(world) { world.tap(pos.x, pos.y) }) {
                        BubblesWorld.HIT_GIANT -> {
                            Haptics.tap(context); controller.pops++
                            SoundEngine.playMagic(); controller.addPoints(5)
                        }
                        BubblesWorld.HIT_GIANT_TAP -> {
                            Haptics.tap(context)
                            SoundEngine.playBubbleHit(synchronized(world) { world.lastHits })
                        }
                        BubblesWorld.HIT_NORMAL -> {
                            Haptics.tap(context); controller.pops++
                            SoundEngine.playBubblePop(); controller.addPoints(1)
                        }
                        // bulle surprise : chaque toucher couine un degré plus haut ; au dixième, la fête et le bonus
                        BubblesWorld.HIT_TREASURE_TAP -> {
                            Haptics.tap(context)
                            SoundEngine.playTreasureHit(synchronized(world) { world.lastHits })
                        }
                        BubblesWorld.HIT_TREASURE -> {
                            Haptics.success(context); controller.pops++
                            SoundEngine.playTreasureBurst(); controller.addPoints(TREASURE_BONUS)
                            if (controller.scored) {
                                synchronized(world) { bonusAt = Offset(world.lastX, world.lastY) }
                                bonusToken++
                            }
                        }
                        else -> {}
                    }
                })
                // chaque doigt qui se pose éclate une bulle, tout de suite (plusieurs doigts à la fois : aucun souci)
                Box(modifier = Modifier.fillMaxSize().pointerInput(world) {
                    awaitPointerEventScope {
                        while (true) {
                            val ev = awaitPointerEvent()
                            for (c in ev.changes) if (c.changedToDown()) { onTap(c.position); c.consume() }
                        }
                    }
                })
                ArcadeTimer(controller)
                BonusFlyer(bonusToken, bonusAt, rootCoords?.size?.width ?: 0)
                BubblesHud(controller)
                BubbleBackButton(onBack = toLevels, modifier = Modifier.align(Alignment.TopStart))
            }
            ArcadePhase.NAME_ENTRY -> {}
            ArcadePhase.GAME_OVER -> BubblesGameOver(
                controller = controller,
                // Rejouer relance le même niveau ; Retour ramène au choix des bulles
                onReplay = {
                    val lvl = controller.level
                    controller.startGame(lvl)
                    synchronized(world) { world.startGame(lvl.ordinal, controller.speedFactor()) }
                },
                onBack = toLevels
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Choix du niveau
// ---------------------------------------------------------------------------

@Composable
private fun BubblesLevelSelect(
    controller: ArcadeController,
    glFailed: Boolean,
    onCard: (Int, LayoutCoordinates) -> Unit,
    onPick: (ArcadeLevel) -> Unit,
    onBack: () -> Unit
) {
    @Suppress("UNUSED_EXPRESSION") HighScores.version.value
    val labels = listOf(stringResource(R.string.level_baby), stringResource(R.string.level_child), stringResource(R.string.level_expert))
    val levels = listOf(ArcadeLevel.BABY, ArcadeLevel.CHILD, ArcadeLevel.EXPERT)
    // record de chaque niveau scoré, à la durée de partie réglée (le mode Bébé est un jeu libre)
    val bests = levels.map { if (it == ArcadeLevel.BABY) 0 else HighScores.best(arcadeScoreKey(controller.gameKey, it, controller.durationSec)) }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val landscape = maxWidth > maxHeight
        Column(
            modifier = Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(modifier = Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 44.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.activity_bubbles), color = Color.White, fontFamily = BubbleFont,
                    fontWeight = FontWeight.Black, fontSize = 26.sp, lineHeight = 28.sp, textAlign = TextAlign.Center,
                    style = TextStyle(shadow = SoftShadow)
                )
            }
            Text(
                text = stringResource(R.string.choose_level), color = Color.White.copy(alpha = 0.86f), fontFamily = BubbleFont,
                fontWeight = FontWeight.Medium, fontSize = 16.sp, textAlign = TextAlign.Center,
                style = TextStyle(shadow = SoftShadow), modifier = Modifier.padding(bottom = 14.dp)
            )
            if (landscape) {
                Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    for (i in 0 until 3) LevelCard(i, labels[i], bests[i], glFailed, Modifier.weight(1f).fillMaxHeight(), onCard) { onPick(levels[i]) }
                }
            } else {
                Column(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    for (i in 0 until 3) LevelCard(i, labels[i], bests[i], glFailed, Modifier.weight(1f).fillMaxWidth(), onCard) { onPick(levels[i]) }
                }
            }
            // durée de la partie : se règle ici (plus dans les options de l'appli)
            BubbleDurationStepper(controller.durationSec, Modifier.padding(top = 12.dp)) { Settings.setBubblesDuration(it) }
        }
        BubbleBackButton(onBack = onBack, top = 9.dp)
    }
}

/** Durée de la partie : pastille de verre [ − ]  chrono 0:30  [ + ], par pas de 10 s (10 s à 3 min). */
@Composable
private fun BubbleDurationStepper(seconds: Int, modifier: Modifier = Modifier, onChange: (Int) -> Unit) {
    val label = stringResource(R.string.game_duration_label)
    val minS = com.goodbrainrot.app.ui.ARCADE_DURATION_MIN
    val maxS = com.goodbrainrot.app.ui.ARCADE_DURATION_MAX
    val step = com.goodbrainrot.app.ui.ARCADE_DURATION_STEP
    Row(
        modifier = modifier.glass(RoundedCornerShape(28.dp)).padding(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BubbleStepButton(plus = false, enabled = seconds > minS, description = "$label −") { onChange((seconds - step).coerceAtLeast(minS)) }
        Row(
            modifier = Modifier.width(124.dp), horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TimerRing(0.75f, Color.White, Modifier.size(20.dp))
            Text("%d:%02d".format(seconds / 60, seconds % 60), color = Color.White, fontFamily = BubbleFont,
                fontWeight = FontWeight.Black, fontSize = 22.sp, maxLines = 1, style = TextStyle(shadow = SoftShadow),
                modifier = Modifier.padding(start = 8.dp))
        }
        BubbleStepButton(plus = true, enabled = seconds < maxS, description = "$label +") { onChange((seconds + step).coerceAtMost(maxS)) }
    }
}

@Composable
private fun BubbleStepButton(plus: Boolean, enabled: Boolean, description: String, onClick: () -> Unit) {
    val press = remember { Animatable(1f) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    Box(
        modifier = Modifier
            .size(44.dp)
            .semantics { contentDescription = description; role = androidx.compose.ui.semantics.Role.Button }
            .graphicsLayer { scaleX = press.value; scaleY = press.value; alpha = if (enabled) 1f else 0.30f }
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(Color(0x38FFFFFF))
            .border(1.dp, Color(0x73FFFFFF), androidx.compose.foundation.shape.CircleShape)
            .clickableNoRipple {
                if (enabled) {
                    scope.launch { press.snapTo(0.82f); press.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }
                    onClick()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(18.dp)) {
            val w = size.width; val sw = w * 0.20f
            drawLine(Color.White, Offset(w * 0.08f, w / 2f), Offset(w * 0.92f, w / 2f), sw, StrokeCap.Round)
            if (plus) drawLine(Color.White, Offset(w / 2f, w * 0.08f), Offset(w / 2f, w * 0.92f), sw, StrokeCap.Round)
        }
    }
}

/**
 * Bouton retour du jeu des bulles : une pastille ronde du même verre sombre que le chrono et le score,
 * avec un reflet de bulle et un chevron blanc. Zone tactile plus large que la pastille.
 */
@Composable
private fun BubbleBackButton(onBack: () -> Unit, modifier: Modifier = Modifier, top: androidx.compose.ui.unit.Dp = 12.dp) {
    val label = stringResource(R.string.back)
    val press = remember { Animatable(1f) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    Box(
        modifier = modifier
            .clickableNoRipple {
                scope.launch { press.snapTo(0.82f); press.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }
                onBack()
            }
            .semantics { contentDescription = label; role = androidx.compose.ui.semantics.Role.Button }
            .padding(start = 10.dp, top = top, end = 8.dp, bottom = 10.dp)
            .size(42.dp)
            .graphicsLayer { scaleX = press.value; scaleY = press.value }
            .glass(androidx.compose.foundation.shape.CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            // reflet en haut à gauche, comme sur une bulle
            drawArc(Color.White.copy(alpha = 0.50f), 198f, 62f, false, Offset(r * 0.24f, r * 0.24f), Size(r * 1.52f, r * 1.52f),
                style = Stroke(r * 0.10f, cap = StrokeCap.Round))
            val chevron = androidx.compose.ui.graphics.Path().apply {
                moveTo(r * 1.16f, r * 0.58f); lineTo(r * 0.78f, r); lineTo(r * 1.16f, r * 1.42f)
            }
            drawPath(chevron, Color(0x55061230), style = Stroke(r * 0.30f, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            drawPath(chevron, Color.White, style = Stroke(r * 0.19f, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        }
    }
}

private val FallbackCards = listOf(
    listOf(Color(0xFF6FE0D8), Color(0xFF0A5C9C)),
    listOf(Color(0xFF4A4A9C), Color(0xFFFF9A6B)),
    listOf(Color(0xFF07122E), Color(0xFF1F7A6A))
)

/** Carte d'un niveau : une fenêtre sur son décor (dessiné par OpenGL juste derrière), son nom et son record. */
@Composable
private fun LevelCard(
    index: Int, label: String, best: Int, glFailed: Boolean, modifier: Modifier,
    onCard: (Int, LayoutCoordinates) -> Unit, onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .onGloballyPositioned { onCard(index, it) }
            .clip(CardShape)
            .then(if (glFailed) Modifier.background(Brush.verticalGradient(FallbackCards[index])) else Modifier)
            .border(1.5.dp, Brush.verticalGradient(listOf(Color(0x99FFFFFF), Color(0x33FFFFFF))), CardShape)
            .clickableNoRipple(onClick)
    ) {
        // voile sombre en bas : le nom du niveau reste lisible quel que soit le décor
        Box(modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(0.50f to Color.Transparent, 1f to Color(0x8C000A1E))))
        if (best > 0) {
            Row(
                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp).glass(RoundedCornerShape(14.dp)).padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StarIcon(Modifier.size(14.dp), Gold)
                Text("$best", color = Color.White, fontFamily = BubbleFont, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                    modifier = Modifier.padding(start = 5.dp))
            }
        }
        Text(
            text = label, color = Color.White, fontFamily = BubbleFont, fontWeight = FontWeight.Bold,
            fontSize = 20.sp, lineHeight = 24.sp, style = TextStyle(shadow = SoftShadow),
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 18.dp, end = 18.dp, bottom = 14.dp)
        )
    }
}

// ---------------------------------------------------------------------------
// Bandeau de jeu
// ---------------------------------------------------------------------------

/** Pastille « verre » sombre à liseré clair. */
private fun Modifier.glass(shape: RoundedCornerShape): Modifier =
    this.clip(shape).background(Color(0x59081430)).border(1.dp, Color(0x59FFFFFF), shape)

@Composable
private fun BubblesHud(controller: ArcadeController) {
    if (!controller.scored) return   // mode Bébé : ni chrono ni score
    val secs = ((controller.timeLeftMs + 999) / 1000).toInt()
    val urgent = controller.timeLeftMs in 1..5000
    val left = (controller.timeLeftMs / (controller.durationSec * 1000f)).coerceIn(0f, 1f)
    val chip = RoundedCornerShape(18.dp)
    // le score « encaisse » chaque gain : il gonfle puis revient
    val punch = remember { Animatable(1f) }
    LaunchedEffect(controller.score) {
        if (controller.score > 0) { punch.snapTo(1.22f); punch.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 62.dp, end = 12.dp, top = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
    ) {
        Row(modifier = Modifier.glass(chip).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TimerRing(left, if (urgent) Urgent else Color.White, Modifier.size(18.dp))
            Text("%d:%02d".format(secs / 60, secs % 60), color = if (urgent) Urgent else Color.White, fontFamily = BubbleFont,
                fontWeight = FontWeight.Black, fontSize = 20.sp, modifier = Modifier.padding(start = 7.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.glass(chip).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                BubbleIcon(Modifier.size(18.dp))
                Text("${controller.pops}", color = Color.White, fontFamily = BubbleFont, fontWeight = FontWeight.Black, fontSize = 20.sp,
                    modifier = Modifier.padding(start = 7.dp))
            }
            Column(
                modifier = Modifier.glass(chip).padding(horizontal = 14.dp, vertical = 4.dp).widthIn(min = 44.dp),
                horizontalAlignment = Alignment.End
            ) {
                Text("${controller.score}", color = Gold, fontFamily = BubbleFont, fontWeight = FontWeight.Black, fontSize = 24.sp, lineHeight = 26.sp,
                    modifier = Modifier.graphicsLayer { scaleX = punch.value; scaleY = punch.value })
                Text(stringResource(R.string.score_label), color = Color.White.copy(alpha = 0.78f), fontFamily = BubbleFont,
                    fontWeight = FontWeight.Medium, fontSize = 10.sp, lineHeight = 11.sp)
            }
        }
    }
}

/** Anneau du chrono : la part de temps restante. */
@Composable
private fun TimerRing(left: Float, color: Color, modifier: Modifier) {
    Canvas(modifier = modifier) {
        val sw = size.minDimension * 0.16f
        val inset = sw / 2f
        val box = Size(size.width - sw, size.height - sw)
        drawArc(color.copy(alpha = 0.28f), 0f, 360f, false, Offset(inset, inset), box, style = Stroke(sw))
        drawArc(color, -90f, 360f * left, false, Offset(inset, inset), box, style = Stroke(sw, cap = StrokeCap.Round))
    }
}

/** Petite bulle dessinée (compteur de bulles éclatées). */
@Composable
private fun BubbleIcon(modifier: Modifier) {
    Canvas(modifier = modifier) {
        val r = size.minDimension / 2f
        val c = Offset(size.width / 2f, size.height / 2f)
        drawCircle(Color.White.copy(alpha = 0.16f), r * 0.90f, c)
        drawCircle(Color.White, r * 0.90f, c, style = Stroke(r * 0.16f))
        drawArc(Color.White, 185f, 70f, false, Offset(c.x - r * 0.52f, c.y - r * 0.52f), Size(r * 1.04f, r * 1.04f),
            style = Stroke(r * 0.17f, cap = StrokeCap.Round))
    }
}

@Composable
private fun StarIcon(modifier: Modifier, color: Color) {
    Canvas(modifier = modifier) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val ro = size.minDimension / 2f; val ri = ro * 0.46f
        val p = Path()
        for (k in 0 until 10) {
            val a = -PI / 2 + k * PI / 5
            val rr = if (k % 2 == 0) ro else ri
            val x = c.x + (cos(a) * rr).toFloat(); val y = c.y + (sin(a) * rr).toFloat()
            if (k == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
        drawPath(p, color)
    }
}

// ---------------------------------------------------------------------------
// Écran de fin
// ---------------------------------------------------------------------------

@Composable
private fun BubblesGameOver(controller: ArcadeController, onReplay: () -> Unit, onBack: () -> Unit) {
    @Suppress("UNUSED_EXPRESSION") HighScores.version.value
    val scores = remember(HighScores.version.value, controller.scoreKey) { HighScores.top(controller.scoreKey) }
    val appear = remember { Animatable(0f) }
    val counter = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (controller.isNewTopScore) SoundEngine.playFanfare()
        appear.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow))
    }
    LaunchedEffect(Unit) { counter.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    val shown = (controller.score * counter.value + 0.5f).toInt()
    val cardShape = RoundedCornerShape(28.dp)

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            // défilement : en paysage la carte des scores + les boutons dépassent la hauteur de l'écran
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(top = 64.dp, start = 24.dp, end = 24.dp, bottom = 24.dp)
                .graphicsLayer { alpha = appear.value.coerceIn(0f, 1f) },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(if (controller.isNewTopScore) R.string.champion else R.string.game_over),
                color = if (controller.isNewTopScore) Gold else Color.White, fontFamily = BubbleFont, fontWeight = FontWeight.Black,
                fontSize = if (controller.isNewTopScore) 36.sp else 30.sp, lineHeight = 38.sp, textAlign = TextAlign.Center,
                style = TextStyle(shadow = SoftShadow),
                modifier = Modifier.graphicsLayer { val s = 0.8f + 0.2f * appear.value; scaleX = s; scaleY = s }
            )
            if (controller.scored) {
                Column(
                    modifier = Modifier.padding(top = 16.dp).widthIn(max = 420.dp).fillMaxWidth()
                        .clip(cardShape).background(Color(0x7A081430)).border(1.dp, Color(0x59FFFFFF), cardShape)
                        .padding(horizontal = 22.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("$shown", color = Gold, fontFamily = BubbleFont, fontWeight = FontWeight.Black, fontSize = 56.sp, lineHeight = 58.sp,
                        style = TextStyle(shadow = SoftShadow))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BubbleIcon(Modifier.size(18.dp))
                        Text("${controller.pops}", color = Color.White, fontFamily = BubbleFont, fontWeight = FontWeight.Bold, fontSize = 18.sp,
                            modifier = Modifier.padding(start = 7.dp))
                    }
                    if (scores.isNotEmpty()) {
                        Box(modifier = Modifier.padding(top = 14.dp, bottom = 10.dp).fillMaxWidth().height(1.dp).background(Color(0x33FFFFFF)))
                        Text(stringResource(R.string.high_scores), color = Color.White.copy(alpha = 0.72f), fontFamily = BubbleFont,
                            fontWeight = FontWeight.Medium, fontSize = 13.sp, letterSpacing = 1.sp, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(6.dp))
                    }
                    scores.take(5).forEachIndexed { i, e ->
                        val mine = controller.isNewTopScore && i == 0
                        val c = if (mine) Gold else Color.White
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${i + 1}", color = c.copy(alpha = 0.7f), fontFamily = BubbleFont, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                                modifier = Modifier.width(24.dp))
                            Text(e.name, color = c, fontFamily = BubbleFont, fontWeight = if (mine) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 15.sp, modifier = Modifier.weight(1f))
                            Text("${e.score}", color = c, fontFamily = BubbleFont, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
            // gros bouton Rejouer pleine largeur, puis le bouton secondaire sur une ligne
            val pill = RoundedCornerShape(30.dp)
            Box(
                modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth().clip(pill)
                    .background(Brush.verticalGradient(listOf(Color(0xFF7CF0DC), Color(0xFF39B6F2))))
                    .border(2.dp, Color(0xB3FFFFFF), pill).clickableNoRipple(onReplay).padding(horizontal = 20.dp, vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(stringResource(R.string.replay), color = Color(0xFF07294A), fontFamily = BubbleFont, fontWeight = FontWeight.Black,
                    fontSize = 20.sp, maxLines = 1)
            }
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier.glass(pill).clickableNoRipple(onBack).padding(horizontal = 30.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(stringResource(R.string.back), color = Color.White, fontFamily = BubbleFont, fontWeight = FontWeight.Bold,
                    fontSize = 16.sp, maxLines = 1)
            }
        }
        BubbleBackButton(onBack = onBack, modifier = Modifier.align(Alignment.TopStart))
    }
}

// ---------------------------------------------------------------------------
// Secours sans shaders
// ---------------------------------------------------------------------------

/**
 * Points gagnés avec la bulle surprise : le nombre jaillit sous le canard, tient un instant, puis file
 * rejoindre le score en haut à droite.
 */
@Composable
private fun BonusFlyer(token: Int, at: Offset, rootW: Int) {
    if (token == 0) return
    val t = remember { Animatable(1f) }
    LaunchedEffect(token) { t.snapTo(0f); t.animateTo(1f, tween(1500, easing = androidx.compose.animation.core.LinearEasing)) }
    val v = t.value
    if (v >= 1f) return
    val label = "+$TREASURE_BONUS"
    Box(modifier = Modifier.graphicsLayer {
        val pop = (v / 0.14f).coerceIn(0f, 1f)
        val fly = ((v - 0.52f) / 0.48f).coerceIn(0f, 1f)
        val e = fly * fly * (3f - 2f * fly)
        val s = (0.3f + 0.7f * pop + 0.30f * kotlin.math.sin(pop * 3.1416f)) * (1f - 0.50f * e)
        scaleX = s; scaleY = s
        val x0 = at.x; val y0 = at.y + 118.dp.toPx() - 14.dp.toPx() * kotlin.math.sin(v * 9f).coerceAtLeast(0f) * (1f - fly)
        val x1 = rootW - 58.dp.toPx(); val y1 = 34.dp.toPx()
        translationX = x0 + (x1 - x0) * e - size.width / 2f
        translationY = y0 + (y1 - y0) * e * e - size.height / 2f
        alpha = 1f - ((v - 0.90f) / 0.10f).coerceIn(0f, 1f)
    }) {
        // contour sombre dessous, or dessus : lisible sur les rayons clairs comme sur un décor de nuit
        Text(label, color = Color(0xFF4A1F6B), fontFamily = BubbleFont, fontWeight = FontWeight.Black, fontSize = 46.sp,
            style = androidx.compose.ui.text.TextStyle(drawStyle = Stroke(width = 9.dp.value * LocalDensity.current.density, join = androidx.compose.ui.graphics.StrokeJoin.Round)))
        Text(label, color = Gold, fontFamily = BubbleFont, fontWeight = FontWeight.Black, fontSize = 46.sp)
    }
}

/** Dessin minimal (dégradé + cercles) si OpenGL n'a pas pu compiler les shaders : le jeu reste jouable. */
@Composable
private fun FallbackLayer(world: BubblesWorld) {
    var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { while (true) withFrameNanos { tick = it } }
    Canvas(modifier = Modifier.fillMaxSize()) {
        @Suppress("UNUSED_EXPRESSION") tick
        drawRect(Brush.verticalGradient(listOf(Color(0xFF7FD8E6), Color(0xFF1C6FA8))))
        val sw = 2.5.dp.toPx()
        synchronized(world) {
            for (b in world.bubbles) {
                if (!b.active || b.r <= 0f || b.delayMs > 0f) continue
                val a = b.alpha * b.fade
                drawCircle(Color.White.copy(alpha = 0.20f * a), b.r, Offset(b.x, b.y))
                drawCircle(Color.White.copy(alpha = 0.85f * a), b.r, Offset(b.x, b.y), style = Stroke(sw))
            }
            // bulle surprise : cercle doré, ses perles et un canard réduit à deux ronds et un bec
            if (world.tState != BubblesWorld.T_OFF) {
                val b = world.tb; val r = b.drawR(); val c = Offset(b.x, b.y)
                drawCircle(Color(0x33FFE08A), r, c)
                drawCircle(Color(0xFFFFE08A), r, c, style = Stroke(sw * 1.6f))
                for (i in 0 until BubblesWorld.TREASURE_HITS) {
                    val an = (i + 0.5f) / BubblesWorld.TREASURE_HITS * 6.2832f
                    val pc = Offset(b.x + kotlin.math.sin(an) * r * 1.19f, b.y - kotlin.math.cos(an) * r * 1.19f)
                    if (i < b.hits) drawCircle(Color(0xFFFFD54F), r * 0.07f, pc) else drawCircle(Color.White.copy(alpha = 0.6f), r * 0.05f, pc, style = Stroke(sw * 0.7f))
                }
            }
            if (world.duck != BubblesWorld.DUCK_NONE) {
                val s = world.duckS; val f = world.duckFace; val c = Offset(world.duckX, world.duckY)
                drawCircle(Color(0xFFFF8A1F), s * 0.16f, c + Offset(f * s * 0.70f, -s * 0.28f))
                drawCircle(Color(0xFFFFD21F), s * 0.62f, c + Offset(-f * s * 0.10f, s * 0.30f))
                drawCircle(Color(0xFFFFD21F), s * 0.37f, c + Offset(f * s * 0.30f, -s * 0.33f))
                drawCircle(Color(0xFF2A1A10), s * 0.07f, c + Offset(f * s * 0.42f, -s * 0.43f))
            }
        }
    }
}
