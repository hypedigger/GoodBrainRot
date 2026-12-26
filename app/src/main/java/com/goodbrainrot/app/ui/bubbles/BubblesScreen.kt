package com.goodbrainrot.app.ui.bubbles

import com.goodbrainrot.app.ui.DarkEdges
import com.goodbrainrot.app.ui.GamePauseMenu
import com.goodbrainrot.app.ui.rememberGamePause
import com.goodbrainrot.app.ui.unbleed
import com.goodbrainrot.app.ui.bleed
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.isSpecified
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
import androidx.compose.ui.text.style.LineBreak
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
import kotlin.math.max
import kotlin.math.sin

// ===========================================================================
// « Les bulles » — écran Compose posé sur la vue OpenGL : choix du niveau (trois cartes-fenêtres
// sur les décors animés), bandeau de jeu, écran de fin. Les règles (chrono, score, records par
// niveau et par durée, pause en arrière-plan, mode Bébé sans chrono) restent celles d'ArcadeController.
// ===========================================================================

/** Rubik (déjà embarquée, latin + cyrillique) : la police des écrans de jeu de l'appli. */
internal val BubbleFont = FontFamily(
    Font(R.font.rubik_medium, FontWeight.Normal), Font(R.font.rubik_medium, FontWeight.Medium),
    Font(R.font.rubik_bold, FontWeight.Bold), Font(R.font.rubik_black, FontWeight.Black)
)
internal val SoftShadow = Shadow(Color(0x73000000), Offset(0f, 2f), 6f)
internal val Gold = Color(0xFFFFD66B)
internal val Urgent = Color(0xFFFF7AA2)
private val CardShape = RoundedCornerShape(26.dp)

/** Gamme qui monte pour les perles du jackpot qui arrivent au score (do majeur pentatonique, sur deux octaves et demie). */
private val JACKPOT_NOTES = doubleArrayOf(1046.5, 1174.66, 1318.51, 1567.98, 1760.0, 2093.0, 2349.32, 2637.02, 3135.96, 3520.0, 4186.0)

/** Do majeur sur neuf degrés : les touchers de la bulle surprise, dans les mondes où elle ne cache pas un animal. */
private val SURPRISE_NOTES = doubleArrayOf(523.25, 587.33, 659.25, 698.46, 783.99, 880.0, 987.77, 1046.5, 1174.66)

/** Le canard et le manchot couinent ; le papillon, le bonbon et la fusée tintent. */
private fun squeaks(scene: Int) = scene == 0 || scene == 2
private fun surpriseHit(scene: Int, step: Int) {
    if (squeaks(scene)) SoundEngine.playTreasureHit(step)
    else { SoundEngine.playBubbleHit(step); SoundEngine.playXylo(SURPRISE_NOTES[(step - 1).coerceIn(0, SURPRISE_NOTES.size - 1)], 420, 0.45f) }
}

/** Où vont les points d'un monde : au score de la partie, ou à un des deux côtés. */
internal class BubbleTally(val points: (Int) -> Unit, val pops: (Int) -> Unit)

/**
 * Jackpot du canard, côté écran (fil principal) : les points promis par le monde et pas encore versés, et ce que
 * l'écran a déjà vu des compteurs du monde (bulles soufflées, perles arrivées, éclatement, grand final).
 * Un point n'est versé qu'une fois : à l'arrivée de sa perle, ou d'un coup par [flush] si la partie s'arrête avant.
 */
internal class BubblesJackpot {
    var pendingPts = 0; var pendingPops = 0
    var seenMilestone = 0; var seenPopped = 0; var seenLanded = 0; var seenBurst = 0; var seenFinale = 0
    var popStep = 0; var arrived = 0
    /** Compteur du centre (« +N » et « × bulles ») : réapparaît à chaque jackpot. */
    var token by mutableIntStateOf(0)
    var value by mutableIntStateOf(0)
    var count by mutableIntStateOf(0)
    /** Centre et rayon de la bulle du canard éclatée. */
    var at by mutableStateOf(Offset.Zero)
    var atR = 0f
    var finaleToken by mutableIntStateOf(0)
    /** Centre du score (repère de l'écran du jeu), cible du compteur au grand final. */
    var scoreAt by mutableStateOf(Offset.Unspecified)

    fun flush(tally: BubbleTally) {
        if (pendingPts > 0) tally.points(pendingPts)
        if (pendingPops > 0) tally.pops(pendingPops)
        pendingPts = 0; pendingPops = 0
    }

    fun syncSeen(world: BubblesWorld) {
        seenPopped = world.jpPoppedSeq; seenLanded = world.jpLandedSeq; seenBurst = world.jpBurstSeq; seenFinale = world.jpFinaleSeq
        seenMilestone = world.milestoneSeq
    }
}

@Composable
fun BubblesGame(onBack: () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    // les mains en l'air : le téléphone debout regarde l'enfant (voir HandsUi) ; ses records à elle
    val eye = com.goodbrainrot.app.ui.rememberEye(front = true)
    var hands by remember { mutableStateOf(false) }; var askHands by remember { mutableStateOf(false) }; var handsSad by remember { mutableStateOf(false) }
    var placing by remember { mutableStateOf<ArcadeLevel?>(null) }
    val controller = rememberArcadeController(
        gameKey = if (hands) HighScores.Games.BUBBLES_HANDS else HighScores.Games.BUBBLES,
        durationSec = Settings.bubblesDurationNow(),
        withLevels = true,
        speedRamp = false
    )
    val world = remember { BubblesWorld(density) }
    val renderer = remember { BubblesRenderer(world) }
    val glView = remember { BubblesGlView(context, renderer) }
    val play = remember(eye) { HandsPlay(HandsCamera(context, eye), world) }
    var glFailed by remember { mutableStateOf(false) }
    var rootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val jackpot = remember { BubblesJackpot() }
    val tally = remember(controller) { BubbleTally({ controller.addPoints(it) }, { controller.pops += it }) }
    // à deux : un monde, une couleur et un score par côté ; le chrono, lui, est commun
    var duo by remember { mutableStateOf(false) }
    val sides = remember { List(2) { BubbleSide(it, BubblesWorld(density)) } }
    var duoEnd by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }          // (le voile monte : on n'écoute plus les cartes)
    val scope = androidx.compose.runtime.rememberCoroutineScope()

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
        repeat(12) { kotlinx.coroutines.delay(250); if (renderer.failed) { glFailed = true; duo = false; hands = false } }
    }

    // (état dérivé : l'écran entier n'est pas recomposé à chaque tic du chrono)
    val urgent by remember(controller) {
        derivedStateOf { controller.phase == ArcadePhase.PLAYING && controller.scored && controller.timeLeftMs in 1..5000 }
    }
    val stopped = controller.paused      // (lu ici, pas dans SideEffect : un changement doit redessiner l'écran, sinon le monde reste figé après la pause)
    SideEffect {
        world.paused = stopped; world.urgent = urgent
        for (s in sides) { s.world.paused = stopped; s.world.urgent = urgent }
    }
    WorldEcho(controller, world, jackpot, tally, on = !duo, still = hands)
    LaunchedEffect(controller.phase) {
        when (controller.phase) {
            // (la fête d'un record est lancée par l'écran de fin, au moment où le score a fini de monter)
            ArcadePhase.GAME_OVER -> { 
                if (!duo) { jackpot.flush(tally); synchronized(world) { world.finish() } }
                else {
                    // à deux : les dernières bulles éclatent, un voile de lumière, et les deux moitiés n'en font plus qu'une
                    sides.forEach { s -> s.jackpot.flush(s.tally); synchronized(s.world) { s.world.finish() } }
                    kotlinx.coroutines.delay(550)
                    sides.forEach { synchronized(it.world) { it.world.veilOn() } }
                    kotlinx.coroutines.delay(260)
                    synchronized(world) { world.openEnd(sides[0].world.scene, sides.maxOf { it.world.wonderLevel }) }
                    renderer.sides = null
                    duoEnd = true
                }
             }
            ArcadePhase.NAME_ENTRY -> controller.phase = ArcadePhase.GAME_OVER   // (plus de saisie de nom)
            else -> {}
        }
    }

    // le monde choisi, ou celui que l'enfant regarde sans l'avoir encore ouvert
    val owned by Settings.bubbleWorlds
    var looked by remember { mutableStateOf(BUBBLE_WORLDS.firstOrNull { it.key == Settings.bubbleWorld.value && it.open(Settings.bubbleWorlds.value) }) }
    var stickers by remember { mutableIntStateOf(0) }
    LaunchedEffect(looked) { synchronized(world) { world.showWorld(looked?.scene ?: -1) } }
    LaunchedEffect(Unit) {
        // l'album offre les mondes : on le compte une fois, quand le menu est déjà à l'écran
        if (BUBBLE_WORLDS.all { it.open(Settings.bubbleWorlds.value) }) return@LaunchedEffect
        kotlinx.coroutines.delay(500)
        stickers = com.goodbrainrot.app.ui.AlbumFiles.load(context).let { com.goodbrainrot.app.ui.albumCount(com.goodbrainrot.app.ui.buildAlbum(context, it)) }.first
        val given = worldsGivenByAlbum(Settings.bubbleWorlds.value, stickers)
        given.forEach { Settings.giveBubbleWorld(it.key) }
        if (given.isNotEmpty()) { SoundEngine.playMagic(); synchronized(world) { world.celebrate() } }
    }

    // retour pendant ou après une partie : on revient au choix des bulles (pas à la liste des jeux)
    val toLevels = {
        controller.phase = ArcadePhase.LEVEL_SELECT
        duoEnd = false; leaving = false; placing = null
        renderer.sides = null
        synchronized(world) { world.toMenu() }
    }
    androidx.activity.compose.BackHandler(enabled = controller.phase == ArcadePhase.GAME_OVER || placing != null) { toLevels() }
    val pause = rememberGamePause(controller.phase == ArcadePhase.PLAYING)
    LaunchedEffect(pause.open) { controller.held = pause.open }

    // le voile monte sur l'écran du moment, puis chaque côté commence sa partie
    val startDuo = { lvl: ArcadeLevel, sc: Int ->
        if (!leaving) {
            leaving = true
            synchronized(world) { world.veilOn() }
            scope.launch {
                kotlinx.coroutines.delay(250)
                if (!leaving) return@launch      // « retour » touché pendant le voile
                controller.startGame(lvl)
                for (s in sides) {
                    s.reset()
                    val r = halfOf(s.index, rootCoords?.size?.width?.toFloat() ?: 1f, rootCoords?.size?.height?.toFloat() ?: 1f)
                    synchronized(s.world) { s.world.noTreasure = world.noTreasure; s.world.resize(r[2], r[3]); s.world.startHalf(lvl.ordinal, controller.speedFactor(), sc) }
                }
                renderer.sides = sides.map { it.world }
                synchronized(world) { world.toMenu() }           // (il attend derrière, prêt pour la fin ou le menu)
                duoEnd = false; leaving = false
            }
        }
    }
    KeepOrientation(duo && controller.phase == ArcadePhase.PLAYING || hands && (placing != null || controller.phase != ArcadePhase.LEVEL_SELECT))

    // sans toucher l'écran : la caméra tourne de la mise en place à l'écran de fin, jamais au menu
    val watching = hands && (placing != null || controller.phase != ArcadePhase.LEVEL_SELECT)
    HandsLife(play, watching) { hands = false; handsSad = true; toLevels() }
    com.goodbrainrot.app.ui.KeepFullFrameRate(watching)
    SideEffect { renderer.hands = if (watching) play.camera.image else null; world.hands = hands }

    DarkEdges()
    // l'eau et les bulles vont jusqu'aux bords du téléphone ; les boutons restent à l'écart des barres
    Box(modifier = Modifier.bleed().fillMaxSize().background(Color(0xFF0E2A55)).onGloballyPositioned { rootCoords = it }) {
        AndroidView(factory = { glView.also { it.onResume() } }, modifier = Modifier.fillMaxSize())
        if (glFailed) FallbackLayer(world)
        when (controller.phase) {
            ArcadePhase.LEVEL_SELECT -> if (placing != null) {
                TapLayer(controller, world, jackpot, tally, play)
                Box(Modifier.fillMaxSize().unbleed()) {
                    HandsPlacing(play, world) {
                        val lvl = placing ?: return@HandsPlacing; placing = null
                        SoundEngine.playMagic(); controller.startGame(lvl)
                        synchronized(world) { world.startGame(lvl.ordinal, controller.speedFactor(), world.scene) }
                    }
                    BubbleBackButton(onBack = toLevels, modifier = Modifier.align(Alignment.TopStart))
                }
            } else Box(Modifier.fillMaxSize().unbleed()) { BubblesLevelSelect(
                controller = controller, glFailed = glFailed, mode = if (hands) BubbleMode.HANDS else if (duo) BubbleMode.TWO else BubbleMode.ONE, canHands = eye != null, sad = handsSad,
                onMode = { m -> SoundEngine.playBubblePop(); Haptics.tap(context); handsSad = false; duo = m == BubbleMode.TWO; if (m != BubbleMode.HANDS) hands = false else if (handsReady(context)) hands = true else askHands = true }, looked = looked, owned = owned, stickers = stickers,
                onLook = { w ->
                    if (w == null || w.open(owned)) { SoundEngine.playBubblePop(); Settings.chooseBubbleWorld(w?.key ?: "") } else SoundEngine.playVvUiLocked()
                    Haptics.tap(context)
                    looked = w
                },
                onBuy = { w ->
                    if (Settings.buyBubbleWorld(w.key, w.price)) {
                        Settings.chooseBubbleWorld(w.key)
                        SoundEngine.playMagic(); Haptics.success(context)
                        synchronized(world) { world.celebrate() }
                        true
                    } else { SoundEngine.playVvUiLocked(); Haptics.tap(context); false }
                },
                onCard = { i, coords ->
                    val root = rootCoords
                    if (root != null && root.isAttached && coords.isAttached) {
                        val r = root.localBoundingBoxOf(coords, clipBounds = false)
                        synchronized(world) { world.setCard(i, r.left, r.top, r.right, r.bottom) }
                    }
                },
                onPick = { lvl ->
                    if (duo) startDuo(lvl, sceneFor(looked, lvl.ordinal))
                    else if (hands) { placing = lvl; synchronized(world) { world.startPlacing(lvl.ordinal, sceneFor(looked, lvl.ordinal)) } }
                    else {
                        controller.startGame(lvl)
                        synchronized(world) { world.startGame(lvl.ordinal, controller.speedFactor(), sceneFor(looked, lvl.ordinal)) }
                    }
                },
                onBack = onBack
            ) }
            ArcadePhase.PLAYING -> if (duo) {
                ArcadeTimer(controller)
                BubblesDuoPlay(controller, sides, onBack = pause::show)
            } else {
                TapLayer(controller, world, jackpot, tally, if (hands) play else null)
                if (hands) Box(Modifier.fillMaxSize().unbleed()) { HandsWarning(play, Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp)) }
                ArcadeTimer(controller)
                JackpotTally(jackpot)
                Box(Modifier.fillMaxSize().unbleed()) {
                BubblesHud(controller, jackpot.finaleToken) { coords ->
                    val root = rootCoords
                    if (root != null && root.isAttached && coords.isAttached) {
                        val c = root.localBoundingBoxOf(coords, clipBounds = false).center
                        jackpot.scoreAt = c
                        synchronized(world) { world.anchorX = c.x; world.anchorY = c.y }
                    }
                }
                BubbleBackButton(onBack = pause::show, modifier = Modifier.align(Alignment.TopStart))
                }
            }
            ArcadePhase.NAME_ENTRY -> {}
            ArcadePhase.GAME_OVER -> if (duo) {
                if (duoEnd) BubblesDuoEnd(controller.startToken, world, sides, onReplay = { startDuo(controller.level, world.scene) }, onBack = toLevels)
            } else Box(Modifier.fillMaxSize().unbleed()) { BubblesGameOver(
                controller = controller, world = world, hands = if (hands) play else null,
                // Rejouer relance le même niveau ; Retour ramène au choix des bulles
                onReplay = {
                    val lvl = controller.level
                    controller.startGame(lvl)
                    synchronized(world) { world.startGame(lvl.ordinal, controller.speedFactor(), world.scene) }
                },
                onBack = toLevels
            ) }
        }
        GamePauseMenu(pause, Color(0xFF5B4BC4), onRestart = {
            if (duo) startDuo(controller.level, sides[0].world.scene)
            else {
                controller.startGame(controller.level)
                synchronized(world) { world.startGame(controller.level.ordinal, controller.speedFactor(), world.scene) }
            }
        }, onQuit = toLevels, faceToFace = duo && rootCoords?.size.let { it != null && it.height > it.width })   // (à plat entre deux enfants : chacun son menu)
        if (askHands) HandsAsk { ok -> askHands = false; hands = ok }
    }
}

/** Ce que le monde a fait depuis la dernière image, en sons, en vibrations et en points. [on] : ce monde est en jeu ; [still] : pas de vibration (le téléphone est debout devant l'enfant, elle brouillerait l'image). */
@Composable
internal fun WorldEcho(controller: ArcadeController, world: BubblesWorld, jackpot: BubblesJackpot, tally: BubbleTally, on: Boolean = true, still: Boolean = false) {
    val context = LocalContext.current
    // jackpot du canard : chaque image, on lit ce que le monde a fait (bulles soufflées, perles arrivées) et on le verse
    LaunchedEffect(controller.startToken, controller.phase, on, still) {
        if (!on || controller.phase != ArcadePhase.PLAYING) return@LaunchedEffect
        // (nouvelle partie : rien de l'ancienne ne déborde sur celle-ci)
        jackpot.pendingPts = 0; jackpot.pendingPops = 0; jackpot.token = 0
        synchronized(world) { jackpot.syncSeen(world) }
        while (true) {
            withFrameNanos { }
            if (controller.phase != ArcadePhase.PLAYING) break
            var popped: Int; var landed: Int; var burst: Int; var finale: Int; var value: Int; var count: Int
            var ox: Float; var oy: Float; var orr: Float; var stone: Int; var level: Int
            synchronized(world) {
                popped = world.jpPoppedSeq; landed = world.jpLandedSeq; burst = world.jpBurstSeq; finale = world.jpFinaleSeq
                value = world.jpValue; count = world.jpCount; ox = world.jpOx; oy = world.jpOy; orr = world.jpR
                stone = world.milestoneSeq; level = world.wonderLevel
            }
            val j = jackpot
            // le décor vient de s'embellir : un carillon, plus éclatant au dernier palier
            if (stone != j.seenMilestone) {
                j.seenMilestone = stone
                if (level >= BubblesWorld.WONDER_MAX) SoundEngine.playMagic() else SoundEngine.playChime()
                if (!still) Haptics.success(context)
            }
            if (burst != j.seenBurst) {
                // la bulle vole en éclats (le gros accord de la super étoile tombe à cet instant) : le canard couine de joie
                j.seenBurst = burst
                if (!still) Haptics.success(context)
                if (squeaks(world.scene)) SoundEngine.playDuckCheer() else SoundEngine.playMagic()
                j.popStep = 0; j.arrived = 0
                if (controller.scored) { j.at = Offset(ox, oy); j.atR = orr; j.value = value; j.count = count; j.token++ }
            }
            if (popped != j.seenPopped) {
                // l'onde souffle une bulle : son « bloup » habituel, un cran plus haut à chaque fois
                val d = popped - j.seenPopped
                j.seenPopped = popped
                val n = minOf(d, j.pendingPops); tally.pops(n); j.pendingPops -= n
                SoundEngine.playBubblePopRising(j.popStep); j.popStep += d
                if (!still) Haptics.tap(context)
            }
            if (landed != j.seenLanded) {
                // une perle touche le score : un point, un tintement de plus en plus aigu (le score « se compte »)
                val d = landed - j.seenLanded
                j.seenLanded = landed
                val n = minOf(d, j.pendingPts); if (n > 0) tally.points(n); j.pendingPts -= n
                j.arrived += d
                val k = j.arrived - 1
                val note = if (k < JACKPOT_NOTES.size) JACKPOT_NOTES[k] else JACKPOT_NOTES[JACKPOT_NOTES.size - 4 + (k - JACKPOT_NOTES.size) % 4]
                SoundEngine.playXylo(note, 110, 0.26f)
            }
            if (finale != j.seenFinale) { j.seenFinale = finale; j.finaleToken++; SoundEngine.playMagic() }
            if (j.token > 0) { if (j.value != value) j.value = value; if (j.count != count) j.count = count }
            // la partie se termine : tout ce qui est encore en route est versé avant le décompte final
            if (controller.timeLeftMs < 300L && controller.scored) j.flush(tally)
        }
    }
}

/** Les doigts : chacun éclate la bulle qu'il touche. [hands] : ce sont les mains en l'air qui jouent, l'écran n'écoute plus les doigts. */
@Composable
internal fun TapLayer(controller: ArcadeController, world: BubblesWorld, jackpot: BubblesJackpot, tally: BubbleTally, hands: HandsPlay? = null) {
    val context = LocalContext.current
    val buzz = { if (hands == null) Haptics.tap(context) }
    val onTap by rememberUpdatedState<(Offset) -> Unit>({ pos ->
        // (les points du jackpot voyagent en perles seulement s'il reste le temps de les voir arriver)
        val orbsOk = controller.scored && controller.timeLeftMs > 3200L
        when (synchronized(world) { world.orbsOk = orbsOk; world.tap(pos.x, pos.y) }) {
            BubblesWorld.HIT_GIANT -> {
                buzz(); tally.pops(1)
                SoundEngine.playMagic(); tally.points(BubblesWorld.VALUE_GIANT)
            }
            BubblesWorld.HIT_GIANT_TAP -> {
                buzz()
                SoundEngine.playBubbleHit(synchronized(world) { world.lastHits })
            }
            BubblesWorld.HIT_NORMAL -> {
                buzz(); tally.pops(1)
                // enchaînées, les bulles montent la gamme ; toute seule, une bulle fait son bruit habituel
                val run = synchronized(world) { world.run }
                if (run >= 3) SoundEngine.playBubblePopRising(minOf(run - 2, 8)) else SoundEngine.playBubblePop()
                tally.points(BubblesWorld.VALUE_NORMAL)
            }
            // bulle surprise : chaque toucher couine un degré plus haut ; au dixième, la fête et le bonus
            BubblesWorld.HIT_TREASURE_TAP -> {
                buzz()
                surpriseHit(world.scene, synchronized(world) { world.lastHits })
            }
            // dixième toucher : le jackpot. La bulle prend son élan (sur la montée de l'arpège de la super étoile),
            // éclate, l'onde souffle toutes les bulles de l'écran et leurs points filent en perles jusqu'au score.
            BubblesWorld.HIT_TREASURE -> {
                buzz(); tally.pops(1)
                SoundEngine.playSuperStar()
                var pts: Int; var pops: Int; var orbs: Boolean
                synchronized(world) { pts = world.jpPlanPts; pops = world.jpPlanPops; orbs = world.jpOrbs }
                jackpot.flush(tally)            // (un jackpot précédent encore en route : versé d'abord)
                jackpot.pendingPops = pops
                // trop près de la fin (ou mode Bébé) : pas de perles, les points sont versés tout de suite
                if (orbs) jackpot.pendingPts = pts else tally.points(pts)
            }
            else -> {}
        }
    })
    if (hands != null) {
        val view = androidx.compose.ui.platform.LocalView.current
        DisposableEffect(hands, view) { hands.onHit = { x, y -> view.post { onTap(Offset(x, y)) } }; onDispose { hands.onHit = null } }
        return
    }
    // chaque doigt qui se pose éclate une bulle, tout de suite (plusieurs doigts à la fois : aucun souci)
    Box(modifier = Modifier.fillMaxSize().pointerInput(world) {
        awaitPointerEventScope {
            while (true) {
                val ev = awaitPointerEvent()
                for (c in ev.changes) if (c.changedToDown()) { onTap(c.position); c.consume() }
            }
        }
    })
}

// ---------------------------------------------------------------------------
// Choix du niveau
// ---------------------------------------------------------------------------

@Composable
private fun BubblesLevelSelect(
    controller: ArcadeController,
    glFailed: Boolean,
    mode: BubbleMode, canHands: Boolean, sad: Boolean, onMode: (BubbleMode) -> Unit,
    looked: BubbleWorldDef?, owned: Set<String>, stickers: Int,
    onLook: (BubbleWorldDef?) -> Unit,
    onBuy: (BubbleWorldDef) -> Boolean,
    onCard: (Int, LayoutCoordinates) -> Unit,
    onPick: (ArcadeLevel) -> Unit,
    onBack: () -> Unit
) {
    @Suppress("UNUSED_EXPRESSION") HighScores.version.value
    val duo = mode == BubbleMode.TWO; val modes = BubbleMode.entries.filter { it != BubbleMode.HANDS || canHands }; val tight = modes.size > 2 && androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 385
    val labels = listOf(stringResource(R.string.level_baby), stringResource(R.string.level_child), stringResource(R.string.level_expert))
    val levels = listOf(ArcadeLevel.BABY, ArcadeLevel.CHILD, ArcadeLevel.EXPERT)
    // record de chaque niveau scoré, à la durée de partie réglée (le mode Bébé est un jeu libre)
    val bests = levels.map { if (it == ArcadeLevel.BABY || duo) 0 else HighScores.best(arcadeScoreKey(controller.gameKey, it, controller.durationSec)) }
    val locked = looked != null && !looked.open(owned)
    val coins by Settings.coins
    var nudge by remember(looked) { mutableIntStateOf(0) }
    // un monde pas encore ouvert se regarde, mais ne se joue pas : la barre dorée se rappelle au bon souvenir
    val pick = { i: Int -> if (locked) { nudge++; SoundEngine.playVvUiLocked() } else onPick(levels[i]) }
    val worlds: @Composable (Modifier) -> Unit = { m ->
        WorldPicker(looked, owned, glFailed, m, onBubble = { i, c -> onCard(3 + i, c) }, onChoose = onLook)
    }
    val landscapeNow = androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }
    // sous les cartes : à un ou à deux, la durée de la partie ou, devant un monde fermé, de quoi l'ouvrir
    val foot: @Composable (Modifier) -> Unit = { m ->
        if (locked && looked != null) UnlockBar(looked, coins, stickers, nudge, m) { if (!onBuy(looked)) nudge++ }
        else if (landscapeNow) BubbleDurationStepper(controller.durationSec, m) { Settings.chooseBubblesDuration(it) }
        else Row(m.widthIn(max = 420.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
            if (!glFailed) PlayersSwitch(mode, modes, tight, onMode = onMode)
            BubbleDurationStepper(controller.durationSec, tight = tight) { Settings.chooseBubblesDuration(it) }
        }
    }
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
                // à deux : comment s'installer
                text = stringResource(if (sad) R.string.bubbles_hands_busy else if (mode == BubbleMode.HANDS) R.string.bubbles_hands_sub else if (!duo) R.string.choose_level else if (landscape) R.string.bubbles_duo_side else R.string.bubbles_duo_flat),
                color = Color.White.copy(alpha = if (mode != BubbleMode.ONE || sad) 1f else 0.86f), fontFamily = BubbleFont,
                fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 19.sp, textAlign = TextAlign.Center,
                style = TextStyle(shadow = SoftShadow, lineBreak = LineBreak.Heading), modifier = Modifier.padding(bottom = 14.dp)
            )
            if (landscape) {
                Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    for (i in 0 until 3) LevelCard(i, labels[i], bests[i], glFailed, sceneFor(looked, i), Modifier.weight(1f).fillMaxHeight(), onCard) { pick(i) }
                }
            } else {
                Column(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    for (i in 0 until 3) LevelCard(i, labels[i], bests[i], glFailed, sceneFor(looked, i), Modifier.weight(1f).fillMaxWidth(), onCard) { pick(i) }
                }
            }
            if (landscape) Row(
                Modifier.padding(top = 12.dp).height(54.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally)
            ) {
                worlds(Modifier.weight(1f, fill = false).widthIn(max = 332.dp))
                foot(Modifier)
            } else {
                worlds(Modifier.padding(top = 14.dp).fillMaxWidth())
                foot(Modifier.padding(top = 12.dp))
            }
        }
        BubbleBackButton(onBack = onBack, top = 9.dp)
        if (landscape && !glFailed) PlayersSwitch(mode, modes, false, Modifier.align(Alignment.TopEnd).padding(top = 3.dp, end = 20.dp), onMode)
    }
}

/** Durée de la partie : pastille de verre [ − ]  chrono 0:30  [ + ], par pas de 10 s (10 s à 3 min). */
@Composable
private fun BubbleDurationStepper(seconds: Int, modifier: Modifier = Modifier, tight: Boolean = false, onChange: (Int) -> Unit) {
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
            modifier = Modifier.width(if (tight) 84.dp else 98.dp), horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!tight) TimerRing(0.75f, Color.White, Modifier.size(20.dp))
            Text("%d:%02d".format(seconds / 60, seconds % 60), color = Color.White, fontFamily = BubbleFont,
                fontWeight = FontWeight.Black, fontSize = 22.sp, maxLines = 1, style = TextStyle(shadow = SoftShadow),
                modifier = Modifier.padding(start = if (tight) 0.dp else 8.dp))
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
internal fun BubbleBackButton(onBack: () -> Unit, modifier: Modifier = Modifier, top: androidx.compose.ui.unit.Dp = 12.dp) {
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

/** Carte d'un niveau : une fenêtre sur son décor (dessiné par OpenGL juste derrière), son nom et son record. */
@Composable
private fun LevelCard(
    index: Int, label: String, best: Int, glFailed: Boolean, scene: Int, modifier: Modifier,
    onCard: (Int, LayoutCoordinates) -> Unit, onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .onGloballyPositioned { onCard(index, it) }
            .clip(CardShape)
            .then(if (glFailed) Modifier.background(Brush.verticalGradient(SceneColors[scene])) else Modifier)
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
        // (petite carte : le nom rétrécit au lieu de déborder)
        var k by remember(label) { mutableStateOf(1f) }
        Text(
            text = label, color = Color.White, fontFamily = BubbleFont, fontWeight = FontWeight.Bold,
            fontSize = 20.sp * k, lineHeight = 24.sp * k, style = TextStyle(shadow = SoftShadow),
            onTextLayout = { if ((it.hasVisualOverflow || it.lineCount > 3) && k > 0.6f) k *= 0.92f },
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 12.dp)
        )
    }
}

// ---------------------------------------------------------------------------
// Bandeau de jeu
// ---------------------------------------------------------------------------

/** Pastille « verre » sombre à liseré clair. */
internal fun Modifier.glass(shape: RoundedCornerShape): Modifier =
    this.clip(shape).background(Color(0x59081430)).border(1.dp, Color(0x59FFFFFF), shape)

@Composable
private fun BubblesHud(controller: ArcadeController, finaleToken: Int, onScoreAt: (LayoutCoordinates) -> Unit) {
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
    // grand final du jackpot : toute la pastille du score rebondit et s'auréole d'or
    val big = remember { Animatable(1f) }
    val halo = remember { Animatable(0f) }
    LaunchedEffect(finaleToken) {
        if (finaleToken == 0) return@LaunchedEffect
        launch { halo.snapTo(1f); halo.animateTo(0f, tween(1100)) }
        big.snapTo(1.55f); big.animateTo(1f, spring(dampingRatio = 0.32f, stiffness = Spring.StiffnessLow))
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
                modifier = Modifier
                    .onGloballyPositioned(onScoreAt)
                    .graphicsLayer { scaleX = big.value; scaleY = big.value; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.3f) }
                    .drawBehind {
                        val a = halo.value
                        if (a > 0.01f) drawCircle(Brush.radialGradient(listOf(Gold.copy(alpha = 0.75f * a), Color.Transparent),
                            center, size.maxDimension * 1.1f), size.maxDimension * 1.1f)
                    }
                    .glass(chip).padding(horizontal = 14.dp, vertical = 4.dp).widthIn(min = 44.dp),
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
internal fun TimerRing(left: Float, color: Color, modifier: Modifier) {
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
internal fun BubbleIcon(modifier: Modifier) {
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
// Secours sans shaders
// ---------------------------------------------------------------------------

/**
 * Compteur du jackpot, sous la bulle du canard : « +N » qui grimpe à chaque bulle soufflée par l'onde, et « bulle × N ».
 * Il gonfle à chaque gain ; quand la dernière perle a touché le score, il rebondit une dernière fois puis file s'y fondre.
 */
@Composable
internal fun JackpotTally(j: BubblesJackpot) {
    val token = j.token
    if (token == 0) return
    val appear = remember { Animatable(0f) }
    val punch = remember { Animatable(1f) }
    val out = remember { Animatable(0f) }
    var finaleSeen by remember { mutableIntStateOf(-1) }
    LaunchedEffect(token) {
        finaleSeen = j.finaleToken
        out.snapTo(0f); appear.snapTo(0f)
        appear.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow))
    }
    // (filet de sécurité : sans grand final — partie finie, perles versées d'un coup — il s'efface tout seul)
    LaunchedEffect(token) { kotlinx.coroutines.delay(4200); if (out.value == 0f) out.animateTo(1f, tween(400)) }
    LaunchedEffect(j.value) { if (j.value > 0) { punch.snapTo(1.28f); punch.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium)) } }
    LaunchedEffect(j.finaleToken) {
        if (finaleSeen < 0 || j.finaleToken == finaleSeen) return@LaunchedEffect
        punch.snapTo(1.45f)
        launch { punch.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessMediumLow)) }
        kotlinx.coroutines.delay(380)
        out.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
    }
    val shown by androidx.compose.animation.core.animateIntAsState(j.value, tween(160), label = "jackpot")
    if (out.value >= 1f) return
    val density = LocalDensity.current
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val wPx = constraints.maxWidth.toFloat(); val hPx = constraints.maxHeight.toFloat()
        val m = with(density) { 96.dp.toPx() }
        // sous la bulle du canard ; en paysage, à côté d'elle (du côté où il y a le plus de place)
        val side = if (j.at.x < wPx / 2f) 1f else -1f
        val px = if (wPx > hPx) j.at.x + side * j.atR * 1.75f else j.at.x
        val py = if (wPx > hPx) j.at.y else j.at.y + j.atR * 0.85f
        val x0 = px.coerceIn(m, max(m, wPx - m)); val y0 = py.coerceIn(m, max(m, hPx - m * 1.1f))
        val target = j.scoreAt
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                val o = out.value
                val e = o * o * (3f - 2f * o)
                val tx = if (target.isSpecified) target.x else x0; val ty = if (target.isSpecified) target.y else y0
                val s = appear.value * punch.value * (1f - 0.75f * e)
                scaleX = s; scaleY = s
                translationX = x0 + (tx - x0) * e - size.width / 2f
                translationY = y0 + (ty - y0) * e * e - size.height / 2f
                alpha = 1f - ((o - 0.6f) / 0.4f).coerceIn(0f, 1f)
            }
        ) {
            OutlinedNumber("+$shown", 54.sp, Gold)
            if (j.count > 0) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                BubbleIcon(Modifier.size(28.dp))
                OutlinedNumber("×${j.count}", 30.sp, Color.White, Modifier.padding(start = 6.dp))
            }
        }
    }
}

/** Nombre en gros : contour sombre dessous, couleur dessus (lisible sur les rayons clairs comme sur un décor de nuit). */
@Composable
private fun OutlinedNumber(text: String, size: androidx.compose.ui.unit.TextUnit, color: Color, modifier: Modifier = Modifier) {
    val stroke = with(LocalDensity.current) { (size.toPx() * 0.17f) }
    Box(modifier = modifier) {
        Text(text, color = Color(0xFF4A1F6B), fontFamily = BubbleFont, fontWeight = FontWeight.Black, fontSize = size, maxLines = 1,
            style = TextStyle(drawStyle = Stroke(width = stroke, join = androidx.compose.ui.graphics.StrokeJoin.Round)))
        Text(text, color = color, fontFamily = BubbleFont, fontWeight = FontWeight.Black, fontSize = size, maxLines = 1)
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
