package com.goodbrainrot.app.ui.house

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.BrainRotSfx
import com.goodbrainrot.app.audio.DrumKind
import com.goodbrainrot.app.audio.Instruments
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.DarkEdges
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.unbleed
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.safeDrawing
import com.goodbrainrot.app.ui.KeepFullFrameRate
import com.goodbrainrot.app.ui.QuizInk
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.goldCoin
import com.goodbrainrot.app.ui.goldStar
import com.goodbrainrot.app.ui.learnMidiToFreq
import com.goodbrainrot.app.ui.mascot.Mascot
import com.goodbrainrot.app.ui.mascot.MascotClock
import com.goodbrainrot.app.ui.mascot.MascotLines
import com.goodbrainrot.app.ui.mascot.Wardrobe
import com.goodbrainrot.app.ui.mascot.rememberMascot
import com.goodbrainrot.app.ui.mascot.say
import com.goodbrainrot.app.ui.mascot.sayWhenQuiet
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.clay.ToySurface
import com.goodbrainrot.app.data.VehicleSounds
import com.goodbrainrot.app.ui.dino.Cue
import com.goodbrainrot.app.ui.dino.FriendSounds
import com.goodbrainrot.app.ui.dino.Species
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/**
 * La maison de la mascotte. De loin on choisit une pièce ; de près, chaque meuble réagit, ceux qui manquent attendent en
 * transparence sous une pièce d'or, et les couleurs se changent d'un doigt. Rien ne presse et rien ne se perd.
 */
@Composable
fun HouseScreen(onBack: () -> Unit, onPlay: (String) -> Unit) {
    val context = LocalContext.current; val scope = rememberCoroutineScope()
    val profile by Profiles.version; val change = House.version.intValue; val coins by Settings.coins
    val m = rememberMascot()
    val scene = remember { m.costume = Wardrobe.worn; HouseScene(m, House.hues(), House.walls(), MascotClock.evening()) }
    LaunchedEffect(profile, change) { scene.set(House.hues(), House.walls()) }
    var room by rememberSaveable { mutableIntStateOf(-1) }
    var ghost by remember { mutableStateOf<Piece?>(null) }           // le meuble à gagner qu'on regarde
    var paint by remember { mutableStateOf<Piece?>(null) }           // celui qu'on vient de toucher : ses pots de peinture
    var wall by remember { mutableStateOf(false) }                   // le mur touché : ses papiers peints
    var nudge by remember { mutableIntStateOf(0) }
    KeepFullFrameRate()

    fun clear() { ghost = null; paint = null; wall = false }
    val machine = paint?.let { GAMES[it] }                           // une machine à soi, touchée : on s'en approche, et on peut y jouer
    LaunchedEffect(machine) { scene.close = if (machine != null) paint else null }
    fun open(r: Int) { if (r < -1 || r == room) return; clear(); room = r; scene.go(r); SoundEngine.playWhoosh() }
    fun leave() { if (room >= 0) open(-1) else onBack() }
    BackHandler(room >= 0) { open(-1) }
    LaunchedEffect(Unit) {
        if (room >= 0) scene.go(room)
        m.enter(); withContext(Dispatchers.IO) { Instruments.piano.preload(context) }
    }
    LaunchedEffect(Unit) { delay(1400); m.act(Mascot.Act.WAVE); m.sayWhenQuiet(context, MascotLines.HOUSE_HELLO, 6000L) }

    val main = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    val motor = remember { IntArray(1) }
    // la voix du dragon : celle qu'il a déjà dans « Un ami à la maison » ; elle ne se prépare que s'il habite ici
    val dragon = remember(change) { House.hues()[Piece.DRAGON.ordinal] >= 0 }
    val voice = remember(dragon) { if (dragon) FriendSounds(context).also { it.load(Species.DRA) } else null }
    DisposableEffect(voice) { onDispose { voice?.release() } }; val cry by rememberUpdatedState(voice)
    val flight = remember { arrayOfNulls<Job>(1) }
    DisposableEffect(scene) {
        scene.onEvent = { w, k -> main.post {
            when (w) {
                HouseScene.What.ROOM -> open(k)
                HouseScene.What.PIECE -> { val p = Piece.entries[k]; clear(); paint = p; Haptics.tap(context); scope.launch { sound(p) } }
                HouseScene.What.GHOST -> { val p = Piece.entries[k]; clear(); ghost = p; Haptics.tap(context); SoundEngine.playXylo(784.0, 160, 0.4f); if (!Settings.babyMode.value || Settings.mascotTalksToBaby.value) context.getString(p.nameRes).let { n -> if (Tts.recorded(n)) Tts.speak(n) } }     // (un nom pas encore enregistré reste muet)
                HouseScene.What.WALL -> { clear(); wall = true; SoundEngine.playUi() }
                HouseScene.What.FLOOR -> clear()
                HouseScene.What.MASCOT -> { clear(); Haptics.tap(context); if (!m.say(context, MascotLines.TOUCH) && !Tts.isSpeaking) BrainRotSfx.squeeze(1) }
                HouseScene.What.NOTE -> { val f = learnMidiToFreq(k); if (!Instruments.piano.play(f, 0.8f)) SoundEngine.playToyPiano(f, 0.8f) }
                HouseScene.What.SPLASH -> SoundEngine.playSplash()
                HouseScene.What.FLY -> when (k) {
                    HousePad.YAWN -> cry?.cue(Cue.YAWN, Species.DRA)
                    HousePad.FLAP -> cry?.cue(Cue.FLAP, Species.DRA)
                    else -> { flight[0]?.cancel(); flight[0] = null; if (k < 0) { VehicleSounds.stop(); Sfx.play("vv_land", 0.35f, 0.9f) } else flight[0] = scope.launch { fly(context, Piece.entries[k]) { cry?.cue(Cue.HAPPY, Species.DRA) } } } }
                HouseScene.What.CAR -> { Sfx.stopStream(motor[0]); motor[0] = if (k == 0) Sfx.loop("vv_engine", 0.22f, 0.9f) else 0; Sfx.play("hs_garage_door", if (k == 0) 0.55f else 0.45f) }
            }
        } }
        onDispose { Sfx.stopStream(motor[0]); motor[0] = 0; flight[0]?.cancel(); VehicleSounds.stop(); scene.onEvent = { _, _ -> }; main.removeCallbacksAndMessages(null) }
    }
    fun buy(p: Piece) {
        if (House.buy(p)) {
            clear(); paint = p; Haptics.success(context); if (!Sfx.play("gz_buy", 0.8f)) SoundEngine.playMagic(); m.act(Mascot.Act.CHEER)
            scope.launch { delay(650); m.sayWhenQuiet(context, MascotLines.HOUSE_THANKS, 3000L) }
        } else { nudge++; SoundEngine.playXylo(440.0, 160, 0.4f); m.sayWhenQuietIn(scope, context) }
    }

    DarkEdges(remember { MascotClock.evening() })
    BoxWithConstraints(Modifier.bleed().fillMaxSize()) {
        val safe = WindowInsets.safeDrawing.asPaddingValues(); val over = safe.calculateTopPadding(); val under = safe.calculateBottomPadding()
        val land = maxWidth > maxHeight; val big = minOf(maxWidth, maxHeight) >= 600.dp; val low = maxHeight < 500.dp; val narrow = maxWidth < 430.dp
        val bar = if (big) 72.dp else 58.dp
        scene.top = (over + (if (low && room >= 0) 6.dp else 60.dp)) / maxHeight; scene.bottom = (under + (bar + (if (low) 10.dp else 26.dp)) * (if (room >= 0) 1f else if (low) 0.15f else 0.5f)) / maxHeight
        ToySurface(scene, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().pointerInput(scene) {
            val slop = 18.dp.toPx(); val far = 56.dp.toPx()
            awaitEachGesture {
                val d = awaitFirstDown(); var last = d.position; var up = false; var moved = false
                if (scene.focus < 0) {
                    // de loin, le doigt fait glisser la maison ; s'il n'a pas bougé, il choisit une pièce en se relevant
                    while (!up) { val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break; if (!moved) moved = (c.position - d.position).getDistance() > slop else scene.slide((c.position.x - last.x) / size.width); last = c.position; up = !c.pressed }
                    if (up && !moved) scene.touch(d.position.x / size.width, d.position.y / size.height)
                    return@awaitEachGesture
                }
                // sur un animal, le doigt caresse tant qu'il reste posé ; juste touché, il propose ses pelages
                if (scene.pat(d.position.x / size.width, d.position.y / size.height)) {
                    d.consume(); Haptics.tap(context); var way = 0f
                    while (!up) { val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break; val v = c.position - last; scene.stroke(v.x / size.width, v.y / size.height); way += v.getDistance(); if (way > far) { way = 0f; moved = true; Haptics.tap(context) }; if (!moved) moved = (c.position - d.position).getDistance() > slop; last = c.position; up = !c.pressed }
                    if (up && !moved) scene.patted()?.let { q -> main.post { clear(); paint = q } }
                    return@awaitEachGesture
                }
                // un doigt qui glisse change de pièce ; un doigt posé touche, sans attendre qu'il se relève
                withTimeoutOrNull(130L) { while (!up && !moved) { val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break; last = c.position; up = !c.pressed; moved = (last - d.position).getDistance() > slop } }
                if (!moved) scene.touch(d.position.x / size.width, d.position.y / size.height)
                while (!up) { val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break; last = c.position; up = !c.pressed }
                val v = last - d.position
                if (moved && scene.focus >= 0 && v.getDistance() > far) { val n = if (abs(v.x) > abs(v.y)) scene.neighbour(if (v.x < 0) 1 else -1, 0) else scene.neighbour(0, if (v.y > 0) 1 else -1); if (n >= 0) main.post { open(n) } }
            }
        })
        Box(Modifier.fillMaxSize().unbleed()) {
        // en haut : retour, titre de loin, bourse
        Row(Modifier.align(Alignment.TopStart), verticalAlignment = Alignment.CenterVertically) {
            BackButton(onBack = ::leave)
            AnimatedVisibility(room < 0, enter = fadeIn(), exit = fadeOut()) { Box(Modifier.menuGlass(14.dp).height(40.dp).padding(horizontal = 14.dp).widthIn(max = this@BoxWithConstraints.maxWidth - 245.dp), contentAlignment = Alignment.Center) { QuizText(stringResource(R.string.house_title), maxSp = if (narrow) 15f else 19f, maxLines = if (narrow) 2 else 1) } }
        }
        com.goodbrainrot.app.ui.PurseChip(Modifier.align(Alignment.TopEnd).padding(top = 10.dp, end = 10.dp), onClick = null)

        // de loin et debout, la maison dépasse de l'écran : une flèche là où il en reste
        if (room < 0) for (side in intArrayOf(-1, 1)) {
            var more by remember { mutableStateOf(false) }; LaunchedEffect(Unit) { while (true) { more = scene.more(side); delay(120) } }
            AnimatedVisibility(more, Modifier.align(if (side < 0) Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = 8.dp), enter = fadeIn(), exit = fadeOut()) { Arrow(side, if (big) 64.dp else 48.dp) { scene.slide(-side * 0.8f); SoundEngine.playWhoosh() } }
        }
        val foot = Modifier.align(Alignment.BottomCenter).padding(bottom = if (low) 6.dp else 18.dp).padding(horizontal = 10.dp)
        val g = ghost; val p = paint
        AnimatedVisibility(g != null, foot, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut(tween(90))) {
            // (pendant que la barre s'efface, elle montre encore le dernier meuble regardé, mais n'achète plus rien)
            val last = remember { arrayOf(g) }; if (g != null) last[0] = g; val q = last[0] ?: return@AnimatedVisibility; key(q) { BuyBar(q, coins, nudge, big, Modifier.height(bar)) { ghost?.let { buy(it) } } } }
        AnimatedVisibility(p != null && g == null, foot, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut(tween(90))) { val last = remember { arrayOf(p) }; if (p != null) last[0] = p; val w = last[0] ?: return@AnimatedVisibility
            Pots(House.hues()[w.ordinal], Modifier.height(bar), { k -> hue(HousePets.dot(w, k) ?: HouseToys.HUES[k]) }) { k -> House.paint(w, k); SoundEngine.playBubblePopRising(2 + k); m.act(Mascot.Act.HOP) } }
        AnimatedVisibility(machine != null && g == null, Modifier.align(if (land) Alignment.CenterEnd else Alignment.BottomCenter).padding(bottom = if (land) 0.dp else bar + 34.dp, end = if (land) 34.dp else 0.dp), enter = fadeIn() + scaleIn(spring(0.5f, 380f)), exit = fadeOut(tween(90))) {
            val last = remember { arrayOf(machine) }; if (machine != null) last[0] = machine
            com.goodbrainrot.app.ui.toybox.PlayButton(if (big) 116.dp else 88.dp) { last[0]?.let { SoundEngine.playUi(); onPlay(it) } } }
        AnimatedVisibility(wall && g == null && p == null, foot, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut(tween(90))) { val r = remember { room }
            if (r >= 0) Pots(House.walls()[r], Modifier.height(bar), { k -> swatch(House.PAPERS[k]) }) { k -> House.paper(Room.entries[r], k); SoundEngine.playBubblePopRising(2 + k); m.act(Mascot.Act.LOOK_AROUND) } }
        }
    }
}

/** Les machines auxquelles on joue vraiment. */
private val GAMES = mapOf(Piece.PINBALL to com.goodbrainrot.app.ui.Routes.PINBALL, Piece.CABINET to com.goodbrainrot.app.ui.Routes.PUFFER)

@Composable private fun key(k: Any?, content: @Composable () -> Unit) = androidx.compose.runtime.key(k) { content() }
private fun Mascot.sayWhenQuietIn(scope: kotlinx.coroutines.CoroutineScope, context: android.content.Context) { scope.launch { sayWhenQuiet(context, MascotLines.HOUSE_MORE, 2500L) } }

/** Le moteur de la pince pendant [ms] ; il s'arrête aussi quand on quitte la maison au milieu. */
private suspend fun motor(volume: Float, rate: Float, ms: Long) { val m = Sfx.loop("hs_claw_motor", volume, rate); try { delay(ms) } finally { Sfx.stopStream(m) } }
/** Pendant le tour de la maison : le vrai bruit de l'hélicoptère, repris tant qu'il vole ; la soucoupe scintille ; le dragon est content. */
private suspend fun fly(context: android.content.Context, p: Piece, happy: () -> Unit) {
    when (p) {
        Piece.HELI -> while (true) { VehicleSounds.play(context, "helicopter") { SoundEngine.playWhoosh() }; delay(3450) }
        Piece.SAUCER -> while (true) { Sfx.play(if (kotlin.random.Random.nextBoolean()) "jp_shimmer" else "jp_glow_1", 0.35f); delay(2600) }
        else -> { delay(700); happy(); delay(6200); happy() }
    }
}
/** Le bruit de chaque meuble, avec les sons que l'appli a déjà. */
private suspend fun sound(p: Piece) {
    when (p) {
        Piece.LAMP, Piece.PENDANT -> SoundEngine.playVvUiToggle()
        Piece.STAR, Piece.CHEST -> SoundEngine.playMagic()
        Piece.FRIDGE -> SoundEngine.playZenPop()
        Piece.STOVE -> for (k in 0..5) { SoundEngine.playBubblePopRising(k % 4); delay(260) }
        Piece.TOASTER -> { SoundEngine.playUi(); delay(620); SoundEngine.playZenPop() }
        Piece.TABLE -> for (k in 0..3) { SoundEngine.playBubblePopRising(2 * k); delay(90) }
        Piece.CLOCK -> for (k in 0..6) { SoundEngine.playVvTick(if (k % 2 == 0) 1f else 0.84f); delay(170) }
        Piece.PIANO -> Unit                                             // (les notes viennent de la scène)
        Piece.TANK -> for (k in 0..4) { SoundEngine.playBubblePop(); delay(150) }
        Piece.PLANT -> SoundEngine.playChime()
        Piece.DRUM -> for (k in intArrayOf(0, 1, 0, 0, 1)) { SoundEngine.playDrum(if (k == 0) DrumKind.TOM else DrumKind.SNARE); delay(230) }
        Piece.ROCKET, Piece.GLOBE, Piece.WASHER -> SoundEngine.playWhoosh()
        Piece.TUB, Piece.TOILET -> SoundEngine.playSplash()
        Piece.SINK, Piece.BUBBLES -> for (k in 0..6) { SoundEngine.playBubblePopRising(k); delay(130) }
        Piece.SOFA, Piece.BED, Piece.RUG, Piece.MAT, Piece.BEANBAG, Piece.WICKER, Piece.CUSHIONS, Piece.SUNBED -> BrainRotSfx.squeeze(1)
        Piece.NEON, Piece.LANTERNS -> SoundEngine.playVvUiToggle()
        Piece.FOOSBALL -> for (k in 0..4) { Sfx.play("rl_wood_${1 + k % 3}", 0.6f, 1.1f + 0.1f * (k % 2)); delay(330) }
        Piece.HOCKEY -> for (k in 0..5) { SoundEngine.playVvTick(if (k % 2 == 0) 1.1f else 0.9f); delay(400) }
        Piece.CABINET -> for (f in doubleArrayOf(523.25, 659.25, 783.99, 1046.5, 783.99, 1046.5)) { SoundEngine.playXylo(f, 120, 0.4f); delay(95) }
        Piece.PINBALL -> { Sfx.play("hs_pin_plunger", 0.6f); delay(260); for (k in 0..2) { Sfx.play("hs_pin_bumper", 0.5f, 0.9f + 0.12f * k); delay(140) }; Sfx.play(if (kotlin.random.Random.nextBoolean()) "hs_pin_bell" else "hs_pin_bell_2", 0.5f) }
        Piece.CLAW -> { motor(0.4f, 1f, 1150); Sfx.play("hs_claw_grab", 0.6f); motor(0.35f, 0.85f, 2350); Sfx.play("hs_claw_drop", 0.6f) }
        Piece.JUKEBOX -> SoundEngine.playVvUiToggle()                   // (la musique vient de la scène)
        Piece.TEATABLE -> for (k in 0..3) { SoundEngine.playBubblePopRising(k); delay(170) }
        Piece.PALM, Piece.HANGPOT -> Sfx.play("gt_leaf", 0.7f)
        Piece.CHIME -> for (f in doubleArrayOf(1568.0, 1318.5, 1760.0, 1174.7, 2093.0)) { SoundEngine.playXylo(f, 900, 0.35f); delay(210) }
        Piece.HAMMOCK, Piece.PARASOL, Piece.FLAG -> Sfx.play("gz_swish", 0.6f, 0.8f)
        Piece.RING, Piece.BALLOON, Piece.TYRES -> SoundEngine.playZenPop()
        Piece.SLIDE -> SoundEngine.playJump()
        Piece.CITY -> SoundEngine.playRealHorn(1f)
        Piece.OFFROAD -> SoundEngine.playRealHorn(0.82f)
        Piece.RACER -> SoundEngine.playRealHorn(1.18f)
        Piece.PEGBOARD -> for (k in 1..3) { Sfx.play("rl_metal_$k", 0.4f, 1.1f); delay(160) }
        Piece.PODIUM, Piece.SCOPE -> SoundEngine.playMagic()
        Piece.CAT -> HousePetSounds.meow(false, 0.5f)
        Piece.DOG -> HousePetSounds.bark(false, 0.55f)
        Piece.HELI, Piece.HELIPAD -> SoundEngine.playVvUiToggle()
        Piece.SAUCER -> Sfx.play("jp_shimmer", 0.45f)
        Piece.DRAGON -> Unit                                            // (il bâille : sa voix vient de la scène)
        Piece.PANNIER -> { SoundEngine.playVvTick(0.8f); delay(1450); SoundEngine.playZenPop() }
    }
}

/** Le meuble à gagner : son nom, et le bouton doré (son prix, ou ce qu'il y a déjà dans la bourse, qui le remplit). */
@Composable
private fun BuyBar(p: Piece, coins: Int, nudge: Int, big: Boolean, modifier: Modifier, onBuy: () -> Unit) {
    val shake = remember { Animatable(0f) }; val pop = remember { Animatable(0.6f) }
    LaunchedEffect(nudge) { if (nudge > 0) { shake.snapTo(1f); shake.animateTo(0f, tween(480)) } }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(0.5f, 380f)) }
    val name = stringResource(p.nameRes); val enough = coins >= p.price
    val say = if (enough) stringResource(R.string.vroum_unlock, p.price) else stringResource(R.string.vroum_missing, p.price - coins)
    Row(
        modifier.graphicsLayer { translationX = kotlin.math.sin(shake.value * 25f) * shake.value * 9.dp.toPx(); scaleX = pop.value; scaleY = pop.value }.quizPaper(41, 26.dp, lift = 6.dp).padding(start = 18.dp, end = 7.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        QuizText(name, maxSp = if (big) 25f else 20f, minSp = 10f, maxLines = 2, modifier = Modifier.weight(1f, fill = false).widthIn(max = 230.dp))
        val fill = (coins / p.price.toFloat()).coerceIn(0f, 1f); val shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)
        Row(
            Modifier.height(if (big) 58.dp else 44.dp).clip(shape).drawBehind {
                if (enough) drawRect(Brush.verticalGradient(listOf(Color(0xFFFFE88F), Color(0xFFFFB92B)))) else { drawRect(Color(0xFFEDE3D3)); drawRect(Brush.verticalGradient(listOf(Color(0xFFFFE9A6), Color(0xFFFFCF66))), size = Size(size.width * fill, size.height)) }
            }.clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onBuy).semantics { contentDescription = "$name. $say" }.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Canvas(Modifier.size(if (big) 34.dp else 27.dp)) { goldCoin(center, size.width * 0.48f) }
            QuizText(if (enough) "${p.price}" else "$coins / ${p.price}", maxSp = if (big) 25f else 20f, minSp = 11f, color = Color(0xFF6B3E00), modifier = Modifier.widthIn(max = 150.dp))
        }
    }
}

/** « Il y a encore de la maison par là. » */
@Composable
private fun Arrow(side: Int, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    val name = stringResource(if (side < 0) R.string.house_more_left else R.string.house_more_right)
    Box(Modifier.size(size).menuGlass(size / 2).clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick).semantics { contentDescription = name }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size * 0.42f)) { val w = this.size.width; val a = w * (if (side < 0) 0.66f else 0.34f); val b = w * (if (side < 0) 0.30f else 0.70f)
            drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(a, w * 0.12f); lineTo(b, w * 0.5f); lineTo(a, w * 0.88f) }, QuizInk, style = Stroke(w * 0.17f, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)) }
    }
}

/** Cinq pots : la couleur d'un meuble, ou le papier peint d'une pièce. */
@Composable
private fun Pots(now: Int, modifier: Modifier, draw: DrawScope.(Int) -> Unit, onPick: (Int) -> Unit) {
    Row(modifier.menuGlass(26.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        for (k in 0..4) {
            val size = remember { Animatable(0.4f) }; LaunchedEffect(Unit) { delay(35L * k); size.animateTo(1f, spring(0.45f, 420f)) }
            Box(Modifier.size(52.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { onPick(k) }.semantics { contentDescription = "${k + 1}" }, contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(40.dp).graphicsLayer { scaleX = size.value; scaleY = size.value }) {
                    drawCircle(Color(0x333C2814), this.size.width * 0.44f, center.copy(y = center.y + 2.dp.toPx()))
                    draw(k); drawCircle(Color.White, this.size.width * 0.42f, style = Stroke(3.dp.toPx()))
                    if (k == now) drawCircle(QuizInk, this.size.width * 0.50f, style = Stroke(2.5.dp.toPx()))
                }
            }
        }
    }
}
private fun DrawScope.hue(h: HouseToys.Hue) { val r = size.width * 0.42f; drawCircle(Brush.radialGradient(listOf(Color(0xFF000000 or h.light.toLong()), Color(0xFF000000 or h.main.toLong())), Offset(center.x - r * 0.35f, center.y - r * 0.4f), r * 1.5f), r) }
private fun DrawScope.swatch(p: Paper) {
    val r = size.width * 0.42f; val ink = Color(0xFF000000 or p.ink.toLong()).copy(alpha = p.force); val round = androidx.compose.ui.graphics.Path().apply { addOval(androidx.compose.ui.geometry.Rect(center, r)) }
    clipPath(round) {
        drawRect(Color(0xFF000000 or p.base.toLong())); val s = r * 0.5f
        when (p.kind) {
            2 -> { val w = if (p.step < 0.2f) s * 0.42f else s * 0.8f; var x = center.x - r; while (x < center.x + r) { drawRect(ink, Offset(x, center.y - r), Size(w / 2, 2 * r)); x += w } }
            3 -> for (i in -2..2) for (j in -2..2) drawCircle(ink, s * 0.24f, Offset(center.x + (i + 0.5f * abs(j % 2)) * s, center.y + j * s * 0.85f))
            5 -> for (i in -3..3) for (j in -3..3) if ((i + j) % 2 == 0) drawRect(ink, Offset(center.x + i * s * 0.6f, center.y + j * s * 0.6f), Size(s * 0.6f, s * 0.6f))
            else -> for ((a, b) in listOf(-0.4f to -0.35f, 0.42f to -0.2f, -0.05f to 0.42f)) drawPath(goldStar(Offset(center.x + a * r, center.y + b * r), r * 0.28f), ink)
        }
    }
}
