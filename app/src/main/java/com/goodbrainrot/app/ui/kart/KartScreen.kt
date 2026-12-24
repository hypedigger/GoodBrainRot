package com.goodbrainrot.app.ui.kart

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.audio.GameMusic
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Clé d'étoiles d'un circuit 3D à un niveau donné. */
internal fun kartKey(track: Int, diff: Int) = "k3d_${KartTracks.ALL[track].key}_$diff"
internal val KART_NAMES = mapOf("rainbow" to R.string.vroum_3d_rainbow, "night" to R.string.vroum_3d_night, "sunset" to R.string.vroum_3d_sunset)
private val KART_MUSIC = mapOf("rainbow" to "sky", "night" to "space", "sunset" to "beach")

/** Le décor d'un circuit reste prêt d'une course à l'autre (un seul gardé). */
private object KartCache {
    private var world: KartWorld? = null
    @Synchronized fun world(i: Int): KartWorld { val l = KartTracks.ALL[i]; world?.let { if (it.track.layout === l) return it }; world = null; return KartWorld(KartTrack(l)).also { world = it } }
}

private fun kartScene(track: Int, vehicle: Int, diff: Int, hue: Float, seed: Long): KartScene {
    val w = KartCache.world(track)
    val g = KartGame(w.track, vehicle, diff, seed, VEHICLES.map { intArrayOf(it.speed, it.accel, it.weight) })
    val models = g.karts.map { k ->
        val base = Color(0xFF000000 or KartModels.BASE[k.veh].toLong()); val c = if (k.me && hue != 0f) hueShift(base, hue) else base
        KartModels.build(k.veh, KartModels.driverOf(k.veh, k.id), c.toArgb() and 0xFFFFFF, rival = !k.me)
    }
    KartProps
    return KartScene(w, g, models)
}

// =====================================================================================================================
// LA COURSE
// =====================================================================================================================
@Composable
internal fun KartRaceScreen(spr: VSprites, vehicle: Int, track: Int, diff: Int, token: Int, onBack: () -> Unit, onHorn: () -> Unit, onRestart: () -> Unit, onDone: (KartGame) -> Unit) {
    val ctx = LocalContext.current; val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val renderer = remember { KartRenderer() }
    val view = remember { KartGlView(ctx, renderer) }
    var game by remember { mutableStateOf<KartGame?>(null) }
    var ready by remember { mutableStateOf(false) }
    val tick = remember { mutableIntStateOf(0) }
    val loops = remember { IntArray(2) }
    val done by rememberUpdatedState(onDone)
    // la course finie n'est récompensée qu'une fois : par la fin normale, ou par « retour » touché pendant la fête
    val paid = remember { arrayOfNulls<KartGame>(1) }
    fun reward(g: KartGame) { if (paid[0] !== g) { paid[0] = g; done(g) } }
    // en course, de l'affichage de la piste à la ligne d'arrivée ; avant, « retour » quitte tout de suite ; après, il mène au bilan
    val racing by remember { derivedStateOf { tick.intValue; ready && game?.finished == false } }
    val home by remember { derivedStateOf { tick.intValue; game?.finished == true } }
    androidx.activity.compose.BackHandler(enabled = home) { game?.let { reward(it) } }
    val pause = rememberGamePause(racing)
    LaunchedEffect(pause.open) { if (!pause.open) loops.forEach { Sfx.resumeStream(it) } }   // (le moteur repart avec la course)
    DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> when (e) {
            androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> { game?.paused = true; view.onPause(); Unit }
            androidx.lifecycle.Lifecycle.Event.ON_RESUME -> { view.onResume(); game?.paused = false; loops.forEach { Sfx.resumeStream(it) } }
            else -> {} } }
        owner.lifecycle.addObserver(obs); onDispose { owner.lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(token) {
        ready = false; game = null
        val hue = vroumPaintOf(vehicle, Settings.vroumLook.value).hue
        val s = withContext(Dispatchers.Default) { kartScene(track, vehicle, diff, hue, System.nanoTime()) }
        renderer.show(s); val g = s.game
        while (!renderer.ready) { if (renderer.failed) { onBack(); return@LaunchedEffect }; withFrameNanos { } }
        game = g; ready = true
        kartSounds(ctx, g, renderer, KartTracks.ALL[track].key, vehicle, loops, tick) { reward(g) }
    }
    KeepFullFrameRate()
    val big = with(LocalContext.current.resources.displayMetrics) { (min(widthPixels, heightPixels) / density / 420f).coerceIn(1f, 1.5f) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight
        // petit écran couché : des boutons un peu plus serrés, le kart reste dégagé
        val big = if (wide && maxHeight < 380.dp) 0.84f else big
        AndroidView(factory = { view.also { it.onResume() } }, modifier = Modifier.bleed().fillMaxSize())
        val g = game
        if (g != null) {
            // une tape à gauche ou à droite, ou un glissement : on change de voie ; une tape sur le kart : klaxon
            Box(Modifier.bleed().fillMaxSize()
                .pointerInput(g) { detectTapGestures(onPress = { p -> val w = size.width; val h = size.height
                    if (abs(p.x - w / 2f) < w * 0.09f && p.y > h * 0.58f && p.y < h * 0.80f) onHorn() else g.moveLane(if (p.x < w / 2f) -1 else 1) }) }
                .pointerInput(g) { var acc = 0f; var fired = false
                    detectHorizontalDragGestures(onDragStart = { acc = 0f; fired = false }) { ch, dx -> ch.consume(); acc += dx
                        // (la tape a déjà déplacé le kart du côté du doigt : un glissement dans l'autre sens l'emporte)
                        if (!fired && abs(acc) > size.width * 0.10f) { fired = true; val start = ch.position.x - acc; val d = if (acc > 0) 1 else -1; val tapped = if (start < size.width / 2f) -1 else 1; if (d != tapped) { g.moveLane(d); g.moveLane(d) } } } })
            Canvas(Modifier.bleed().fillMaxSize()) { val n = tick.intValue; if (g.me.starT > 0f) edgeGlow(V_GOLD, 0.30f + 0.10f * sin(n * 0.12f)) }
            KartHud(spr, g, tick, wide, big)
        }
        KartLoading(!ready, track)
        BackButton(onBack = { val g = game; if (racing) pause.show() else if (g != null && g.finished) reward(g) else onBack() }, modifier = Modifier.align(Alignment.TopStart))
        GamePauseMenu(pause, Color(0xFF1F62C9), onRestart = onRestart, onQuit = onBack)
    }
}

/** Les sons et la musique d'une course : rien que des sons déjà dans l'appli. */
private suspend fun kartSounds(ctx: android.content.Context, g: KartGame, r: KartRenderer, key: String, vehicle: Int, loops: IntArray, tick: MutableIntState, onDone: () -> Unit) {
    var engine = 0; var engineOn = false      // [engineOn] sans flux : le son des jeux était coupé, il partira quand il reviendra
    var roar = 0; var engineCd = 0f; var rollCd = 0f; var pickCd = 0f; var run = 0; val scale = floatArrayOf(1f, 1.125f, 1.25f, 1.5f, 1.667f, 2f)
    GameMusic.setSpeed(1f); ctx.resources.getIdentifier(vroumMusicKey(KART_MUSIC[key] ?: "sky"), "raw", ctx.packageName).let { if (it != 0) GameMusic.playRes(ctx, it) }
    try {
        while (true) {
            withFrameNanos { tick.intValue++ }
            while (true) {
                val (e, n) = g.poll() ?: break
                r.react(e)
                when (e) {
                    KEvent.COUNT -> SoundEngine.playVvCount()
                    KEvent.GO -> { SoundEngine.playVvGo(); engineOn = VEHICLES[vehicle].key !in CREATURE_KEYS }
                    KEvent.ROCKET -> { SoundEngine.playTurbo(); SoundEngine.playVvYahoo(); Haptics.success(ctx) }
                    KEvent.COIN -> { run = if (pickCd > 0f) min(run + 1, scale.size - 1) else 0; pickCd = 0.9f; SoundEngine.playPick(1, scale[run]) }
                    KEvent.BOX -> SoundEngine.playPick(3)
                    KEvent.ITEM, KEvent.MAGNET -> SoundEngine.playVvSuccess()
                    KEvent.THROW -> { SoundEngine.playJump(); Haptics.tap(ctx) }
                    KEvent.HIT -> { SoundEngine.playBump(); Haptics.tap(ctx) }
                    KEvent.POP -> { SoundEngine.playSplash(); SoundEngine.playVvTick(0.7f) }
                    KEvent.BUMP -> if (n == 0) SoundEngine.playBump() else { SoundEngine.playCrush(); if (n == 2) SoundEngine.playVvYahoo(); Haptics.tap(ctx) }
                    KEvent.JUMP -> SoundEngine.playJump()
                    KEvent.LAND -> SoundEngine.playLand()
                    KEvent.TRICK -> { SoundEngine.playVvYahoo(); SoundEngine.playVvSuccess(); Haptics.tap(ctx) }
                    KEvent.BOOST, KEvent.PAD -> { SoundEngine.playTurbo(); Haptics.tap(ctx) }
                    KEvent.STAR -> { SoundEngine.playStarPick(); SoundEngine.playVvYahoo() }
                    KEvent.LAP -> SoundEngine.playVvSuccess()
                    KEvent.FINAL -> { GameMusic.setSpeed(1.13f); Sfx.play("vv_applause", 0.75f, 1.05f); SoundEngine.playVvFanfare() }
                    KEvent.UP -> SoundEngine.playVvTick(1.7f)
                    KEvent.EMPTY -> SoundEngine.playVvTick(0.6f)
                    KEvent.FINISH -> { GameMusic.setSpeed(1f); Sfx.stopStream(engine); engine = 0; engineOn = false; Sfx.play("vv_applause", 1f, 1f); Sfx.play("vv_fanfare2", 0.9f, 1f); Haptics.success(ctx) }
                }
            }
            engineCd -= 1f / 60f; rollCd -= 1f / 60f; pickCd -= 1f / 60f
            val me = g.me
            if (engineOn && engine == 0) engine = SoundEngine.startEngine()
            if (me.fast && roar == 0 && g.started && !g.finished) roar = Sfx.loop("vv_boostloop", 0.8f, 0.95f) else if ((!me.fast || g.finished) && roar != 0) { Sfx.stopStream(roar); roar = 0 }
            if (engine != 0 && engineCd <= 0f) { engineCd = 0.15f; Sfx.setStreamRate(engine, SoundEngine.engineRate(me.v, me.padT > 0f, me.boostT > 0f)) }
            if (me.roulette > 0f && rollCd <= 0f) { rollCd = 0.085f; SoundEngine.playVvTick(1.0f + (1.1f - me.roulette) * 0.9f) }
            loops[0] = engine; loops[1] = roar
            if (g.finished && g.overT > 3.6f) { onDone(); break }
        }
    } finally { Sfx.stopStream(engine); Sfx.stopStream(roar); loops.fill(0) }
}

// ------------------------------------------------------------------ tableau de bord
@Composable
private fun KartHud(spr: VSprites, g: KartGame, tick: IntState, wide: Boolean, big: Float) {
    val gauge = remember(g) { object : VGauge { override val boost get() = g.me.boost; override val boostSeg get() = KartGame.SEG; override val boosting get() = g.me.boostT > 0f } }
    val over by remember(g) { derivedStateOf { tick.intValue; g.finished } }
    Box(Modifier.fillMaxSize()) {
        // en haut, rien que la place, le tour et les pièces, sans cadre : la route d'abord
        Row(Modifier.align(Alignment.TopStart).padding(start = 78.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) { KartPlace(g, tick) }
        Row(Modifier.align(Alignment.TopEnd).padding(end = 16.dp, top = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) { KartLap(g, tick); KartCoins(g, tick) }
        // la même frise d'arrivée que les autres courses, sur les deux tours
        Box(Modifier.fillMaxSize().padding(top = 78.dp)) { FinishRail(g.me.s, g.goal, tick.intValue, floating = wide, modifier = Modifier.align(Alignment.TopEnd).fillMaxHeight(if (wide) 0.62f else 0.56f)) { dot -> for (k in g.karts) if (!k.me) dot(k.s / g.goal, if (k.s > g.me.s) RAIL_AHEAD else Color.White, 4f) } }
        KartMessage(g, tick, wide, Modifier.align(Alignment.TopCenter).padding(top = 76.dp))
        if (!over) {
            Row(Modifier.align(if (wide) Alignment.BottomEnd else Alignment.BottomCenter).padding(bottom = 18.dp, end = if (wide) 28.dp else 0.dp), horizontalArrangement = Arrangement.spacedBy(22.dp * big), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(100.dp * big), contentAlignment = Alignment.Center) { val t = tick.intValue; BoostButton(gauge, t, Modifier.requiredScale(big)) { g.tapBoost() } }
                Box(Modifier.size(92.dp * big), contentAlignment = Alignment.Center) { val t = tick.intValue; JumpButton(Modifier.requiredScale(big), frame = t, airborne = g.me.air || !g.started) { g.tapJump() } }
            }
            KartItemSlot(g, tick, big, Modifier.align(if (wide) Alignment.BottomStart else Alignment.CenterStart).padding(start = if (wide) 28.dp else 12.dp, bottom = if (wide) 24.dp else 0.dp))
        }
    }
    val count by remember(g) { derivedStateOf { tick.intValue; if (!g.started) kotlin.math.ceil(g.countT).toInt() else if (g.raceT < 1.1f) 0 else -1 } }
    if (count in 0..3) KartCount(count, g, wide)
}
private fun Modifier.requiredScale(k: Float) = if (k == 1f) this else this.then(Modifier.layoutScale(k))
private fun Modifier.layoutScale(k: Float) = graphicsLayer { scaleX = k; scaleY = k }

private val HUD_SHADOW = Shadow(Color(0xAA000000), Offset(0f, 3f), 6f)
@Composable
private fun Chip(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) = Row(modifier.height(44.dp), verticalAlignment = Alignment.CenterVertically, content = content)
@Composable
private fun Num(s: String, size: Int, c: Color = Color.White, m: Modifier = Modifier) = Text(s, m, color = c, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, fontSize = size.sp, maxLines = 1, softWrap = false, style = TextStyle(fontFamily = VROUM_FONT, shadow = HUD_SHADOW))

@Composable
private fun KartPlace(g: KartGame, tick: IntState) {
    val p by remember(g) { derivedStateOf { tick.intValue; g.place } }; val (n, suf) = vroumOrdinal(p, vroumLang()); val pop = remember(g) { Animatable(0f) }
    LaunchedEffect(p) { if (g.raceT > 0.5f) { pop.snapTo(1f); pop.animateTo(0f, spring(0.5f, 260f)) } }
    Chip(Modifier.graphicsLayer { val k = 1f + 0.35f * pop.value; scaleX = k; scaleY = k; transformOrigin = TransformOrigin(0f, 0f) }) { Num(n, 31, placeColor(p)); Num(suf, 16, placeColor(p), Modifier.padding(bottom = 8.dp).align(Alignment.Bottom)) }
}
@Composable
private fun KartLap(g: KartGame, tick: IntState) { val l by remember(g) { derivedStateOf { tick.intValue; g.lap + 1 } }; Chip { VIcon(VIc.FLAG, 18.dp); Spacer(Modifier.width(5.dp)); Num("$l/${g.laps}", 18) } }
@Composable
private fun KartCoins(g: KartGame, tick: IntState) { val c by remember(g) { derivedStateOf { tick.intValue; g.coins } }; Chip { VIcon(VIc.COIN, 21.dp); Spacer(Modifier.width(6.dp)); Num("$c", 20, V_GOLD) } }

/** 3, 2, 1, C'est parti ! Le compte est au centre ; le départ se lit sous la ligne du haut, la route déjà dégagée. */
@Composable
private fun KartCount(count: Int, g: KartGame, wide: Boolean) {
    val pop = remember(count) { Animatable(if (count > 0) 1.7f else 0.7f) }
    LaunchedEffect(count) { pop.animateTo(1f, spring(0.5f, 400f)) }
    Box(Modifier.fillMaxSize().padding(top = if (count > 0) 0.dp else 76.dp, start = 40.dp, end = 40.dp), contentAlignment = if (count > 0) BiasAlignment(0f, -0.42f) else Alignment.TopCenter) {
        if (count > 0) Num("$count", if (wide) 104 else 124, m = Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value })
        else Box(Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }) { FitText(stringResource(if (g.rocket) R.string.vroum_rocket else R.string.vroum_go), if (g.rocket) 34f else if (wide) 38f else 50f, color = V_GOLD, weight = FontWeight.Black, italic = true, shadow = HUD_SHADOW) }
        if (count == 1) Text(stringResource(R.string.vroum_rocket_hint), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.offset(y = 92.dp), style = TextStyle(shadow = HUD_SHADOW))
    }
}

/** L'objet gagné attend dans sa case : une tape le lance. */
@Composable
private fun KartItemSlot(g: KartGame, tick: IntState, big: Float, modifier: Modifier) {
    val state by remember(g) { derivedStateOf { tick.intValue; val k = g.me; if (k.roulette > 0f) -1 - ((1.2f - k.roulette) * 14f).toInt().coerceIn(0, 20) else k.item.ordinal } }
    val held = state > 0; val rolling = state < 0
    val show by animateFloatAsState(if (state != 0) 1f else 0f, spring(0.55f, 380f), label = "slot")
    val pulse by rememberInfiniteTransition(label = "slot").animateFloat(0f, 1f, infiniteRepeatable(tween(520), RepeatMode.Reverse), label = "p")
    var last by remember { mutableIntStateOf(1) }; if (state > 0) last = state else if (rolling) last = 1 + (-state) % 5
    if (show < 0.02f) return
    val name = stringResource(when (KItem.values()[last]) { KItem.BALL -> R.string.ball_w_ball; KItem.JELLY -> R.string.vroum_w_jelly; KItem.BUBBLE -> R.string.activity_bubbles; KItem.MAGNET -> R.string.vroum_w_magnet; else -> R.string.shape_star })
    val s = 84.dp * big; val shape = RoundedCornerShape(24.dp * big)
    Box(modifier.graphicsLayer { val k = show * (if (held) 1f + 0.06f * pulse else 1f); scaleX = k; scaleY = k; alpha = show.coerceIn(0f, 1f) }.size(s).clip(shape)
        .background(Brush.verticalGradient(listOf(Color(0xF5FFFFFF), Color(0xE6E3DCFF)))).border(4.dp, if (held) V_GOLD else V_CYAN, shape)
        .then(if (held) Modifier.semantics { contentDescription = name; role = Role.Button; onClick { g.tapItem(); true } } else Modifier)
        .pointerInput(g) { detectTapGestures(onPress = { g.tapItem() }) }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(s * 0.15f)) { kartItem(KItem.values()[last]) }
    }
}

/** Pictogrammes des objets, dessinés comme les jouets en volume de la piste. */
internal fun DrawScope.kartItem(k: KItem) {
    val w = size.minDimension; val c = Offset(size.width / 2f, size.height / 2f)
    fun shine(x: Float, y: Float, r: Float) = drawOval(Color.White.copy(alpha = 0.75f), Offset(c.x + (x - r) * w, c.y + (y - r * 0.65f) * w), Size(2f * r * w, 1.3f * r * w))
    when (k) {
        KItem.BALL -> { val r = w * 0.46f; drawCircle(Color(0xFFFFE23C), r, c); val p = Path(); for (i in 0..2) { val a = i * 2.0944f - 1.2f; p.moveTo(c.x, c.y); p.arcTo(androidx.compose.ui.geometry.Rect(c.x - r, c.y - r, c.x + r, c.y + r), Math.toDegrees(a.toDouble()).toFloat(), 60f, false); p.close() }; drawPath(p, Color(0xFFFF3D6E)); drawCircle(Color.White, r * 0.24f, c); drawCircle(Brush.radialGradient(listOf(Color.Transparent, Color(0x66380A3A)), Offset(c.x - r * 0.3f, c.y - r * 0.4f), r * 1.6f), r, c); shine(-0.17f, -0.24f, 0.09f) }
        KItem.JELLY -> { val p = Path().apply { moveTo(c.x - w * 0.46f, c.y + w * 0.34f); cubicTo(c.x - w * 0.52f, c.y - w * 0.02f, c.x - w * 0.24f, c.y - w * 0.02f, c.x - w * 0.20f, c.y - w * 0.22f); cubicTo(c.x - w * 0.16f, c.y - w * 0.50f, c.x + w * 0.20f, c.y - w * 0.46f, c.x + w * 0.22f, c.y - w * 0.14f); cubicTo(c.x + w * 0.24f, c.y + w * 0.04f, c.x + w * 0.52f, c.y, c.x + w * 0.46f, c.y + w * 0.34f); quadraticBezierTo(c.x, c.y + w * 0.50f, c.x - w * 0.46f, c.y + w * 0.34f); close() }; drawPath(p, Brush.verticalGradient(listOf(Color(0xFF7BEE8E), Color(0xFF22B45A)), c.y - w * 0.4f, c.y + w * 0.45f)); shine(-0.06f, -0.24f, 0.08f); shine(-0.30f, 0.12f, 0.06f) }
        KItem.BUBBLE -> { val r = w * 0.46f; drawCircle(Brush.radialGradient(listOf(Color(0x33B8F0FF), Color(0x88A9C8FF), Color(0xFFE58BFF)), c, r), r, c); drawArc(Color(0xFF59E0FF), 100f, 120f, false, Offset(c.x - r * 0.88f, c.y - r * 0.88f), Size(r * 1.76f, r * 1.76f), style = Stroke(w * 0.05f, cap = StrokeCap.Round)); drawCircle(Color(0xFF9A6BFF), r, c, style = Stroke(w * 0.035f)); shine(-0.18f, -0.22f, 0.11f); drawCircle(Color.White, w * 0.035f, Offset(c.x + w * 0.2f, c.y + w * 0.22f)) }
        KItem.MAGNET -> rotate(-35f, c) { val r = w * 0.27f; val st = Stroke(w * 0.22f); drawArc(Color(0xFFF23A4A), 0f, 180f, false, Offset(c.x - r, c.y - r * 0.8f), Size(2 * r, 2 * r), style = st); for (s in intArrayOf(-1, 1)) { drawLine(Color(0xFFF23A4A), Offset(c.x + s * r, c.y + r * 0.22f), Offset(c.x + s * r, c.y - w * 0.18f), w * 0.22f); drawLine(Color(0xFFD8DEEC), Offset(c.x + s * r, c.y - w * 0.18f), Offset(c.x + s * r, c.y - w * 0.38f), w * 0.22f) } }
        KItem.STAR -> { val p = Path(); for (i in 0..9) { val a = -PI.toFloat() / 2f + i * PI.toFloat() / 5f; val r = w * (if (i % 2 == 0) 0.44f else 0.23f); val o = Offset(c.x + cos(a) * r, c.y + w * 0.03f + sin(a) * r); if (i == 0) p.moveTo(o.x, o.y) else p.lineTo(o.x, o.y) }; p.close(); drawPath(p, Color(0xFFF09A10), style = Stroke(w * 0.13f, join = StrokeJoin.Round)); drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFFF08A), Color(0xFFFFB81E)), c.y - w * 0.4f, c.y + w * 0.4f), style = Fill); shine(-0.05f, -0.16f, 0.06f) }
        KItem.NONE -> {}
    }
}

/** Le grand message du dernier tour : il entre, reste une seconde et demie, s'en va. */
@Composable
private fun KartMessage(g: KartGame, tick: IntState, wide: Boolean, modifier: Modifier) {
    val on by remember(g) { derivedStateOf { tick.intValue; g.laps > 1 && g.me.s in (g.track.length * (g.laps - 1))..(g.track.length * (g.laps - 1) + 40f) && !g.finished } }
    val k by animateFloatAsState(if (on) 1f else 0f, spring(0.55f, 260f), label = "final")
    if (k > 0.02f) Box(modifier.graphicsLayer { scaleX = k; scaleY = k; alpha = k.coerceIn(0f, 1f); rotationZ = -3f * k }.padding(horizontal = 40.dp)) { FitText(stringResource(R.string.vroum_3d_last_lap), if (wide) 34f else 40f, color = V_GOLD, weight = FontWeight.Black, italic = true, shadow = Shadow(Color(0xCC000000), Offset(0f, 5f), 12f)) }
}

// ------------------------------------------------------------------ chargement
/** Le ciel, un arc-en-ciel qui se trace et une étoile qui roule dessus : l'attente (une à trois secondes) est déjà le décor. */
@Composable
private fun KartLoading(show: Boolean, track: Int) {
    val a by animateFloatAsState(if (show) 1f else 0f, tween(if (show) 1 else 420), label = "load")
    if (a <= 0.01f) return
    val t = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { val t0 = withFrameNanos { it }; while (true) withFrameNanos { t.floatValue = (it - t0) / 1e9f } }
    Box(Modifier.bleed().fillMaxSize().graphicsLayer { alpha = a }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) { kartSky(track, t.floatValue, 0.44f, 0.96f); val w = min(size.width, size.height * 0.9f); val c = Offset(size.width / 2f, size.height * 0.60f); val k = (t.floatValue * 0.55f) % 1.25f; val sw = w * 0.032f
            for (i in 0..6) { val r = w * 0.36f - i * sw; drawArc(RAINBOW[i], 180f, 180f * min(1f, k), false, Offset(c.x - r, c.y - r), Size(2 * r, 2 * r), style = Stroke(sw * 1.04f, cap = StrokeCap.Round)) }
            val ang = PI.toFloat() * (1f + min(1f, k)); val r = w * 0.36f + sw * 1.6f; val o = Offset(c.x + cos(ang) * r, c.y + sin(ang) * r); translate(o.x - w * 0.06f, o.y - w * 0.06f) { rotate(k * 720f, Offset(w * 0.06f, w * 0.06f)) { inset2(w * 0.12f) { kartItem(KItem.STAR) } } }
            for (s in intArrayOf(-1, 1)) cloud(Offset(c.x + s * w * 0.27f, c.y + w * 0.02f), w * 0.11f) }
        Box(Modifier.fillMaxSize().padding(horizontal = 24.dp), contentAlignment = Alignment.TopCenter) { Column(Modifier.fillMaxHeight(0.30f), verticalArrangement = Arrangement.Bottom) { FitText(stringResource(KART_NAMES.getValue(KartTracks.ALL[track].key)), 38f, weight = FontWeight.Black, italic = true, shadow = HUD_SHADOW) } }
    }
}
private inline fun DrawScope.inset2(s: Float, block: DrawScope.() -> Unit) { val old = drawContext.size; drawContext.size = Size(s, s); block(); drawContext.size = old }
private val RAINBOW = listOf(0xFFFF4D67, 0xFFFF8A3D, 0xFFFFD23C, 0xFF52D66B, 0xFF39BDF8, 0xFF5B72FF, 0xFFB565FF).map { Color(it) }
private fun DrawScope.cloud(o: Offset, r: Float) { for ((x, y, k) in listOf(Triple(-1f, 0.15f, 0.7f), Triple(1f, 0.18f, 0.65f), Triple(-0.35f, -0.25f, 0.85f), Triple(0.45f, -0.12f, 0.75f), Triple(0f, 0.25f, 0.8f))) { drawCircle(Color(0x33A9B8E8), r * k, Offset(o.x + x * r, o.y + y * r + r * 0.10f)) }; for ((x, y, k) in listOf(Triple(-1f, 0.15f, 0.7f), Triple(1f, 0.18f, 0.65f), Triple(-0.35f, -0.25f, 0.85f), Triple(0.45f, -0.12f, 0.75f), Triple(0f, 0.25f, 0.8f))) drawCircle(Color.White, r * k, Offset(o.x + x * r, o.y + y * r)) }
/** Le ciel du circuit ; ses nuages restent entre [y0] et [y1] (parts de la hauteur) : jamais derrière un titre. */
private fun DrawScope.kartSky(track: Int, t: Float, y0: Float = 0.12f, y1: Float = 0.92f) {
    val m = KMOODS.getValue(KartTracks.ALL[track].key); fun c(x: Int) = Color(0xFF000000 or x.toLong())
    drawRect(Brush.verticalGradient(listOf(c(m.zenith), c(m.horizon))))
    for (i in 0..5) { val x = ((i * 0.23f + t * 0.012f * (1 + i % 3)) % 1.3f - 0.15f) * size.width; cloud(Offset(x, size.height * (y0 + (y1 - y0) * i / 5f)), size.minDimension * (0.05f + 0.018f * (i % 3))) }
}

/** Illustration de la carte « 3D » : une route arc-en-ciel qui tourne dans le ciel, et le bolide de l'enfant dessus. */
internal fun DrawScope.kartCardArt(t: Float, active: Boolean, track: Int = 0) {
    kartSky(track, if (active) t * 24f else 0f)
    val w = size.width; val h = size.height; val n = 28
    // le ruban vient de l'horizon et passe sous nos roues
    fun mid(u: Float) = Offset(w * (0.98f - 0.42f * u + 0.20f * sin(u * 4.4f)), h * (0.26f + 0.92f * u * u))
    fun half(u: Float) = w * (0.015f + 0.20f * u * u)
    for (b in 0..6) { val p = Path(); for (i in 0..n) { val u = i / n.toFloat(); val m = mid(u); val x = m.x + half(u) * (b / 3.5f - 1f); if (i == 0) p.moveTo(x, m.y) else p.lineTo(x, m.y) }; for (i in n downTo 0) { val u = i / n.toFloat(); val m = mid(u); p.lineTo(m.x + half(u) * ((b + 1.04f) / 3.5f - 1f), m.y) }; p.close(); drawPath(p, RAINBOW[b]) }
    for (s in intArrayOf(-1, 1)) { val p = Path(); for (i in 0..n) { val u = i / n.toFloat(); val m = mid(u); if (i == 0) p.moveTo(m.x + s * half(u), m.y) else p.lineTo(m.x + s * half(u), m.y) }; drawPath(p, Color.White, style = Stroke(h * 0.022f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
}

// =====================================================================================================================
// CHOIX DU CIRCUIT ET DU NIVEAU
// =====================================================================================================================
@Composable
internal fun KartSetupScreen(spr: VSprites, vehicle: Int, track: Int, diff: Int, onDiff: (Int) -> Unit, onTrack: (Int) -> Unit, onBack: () -> Unit, onPlay: () -> Unit) {
    val stars by Settings.vroumStars; val look by Settings.vroumLook; val n = KartTracks.ALL.size
    val pulse = rememberInfiniteTransition(label = "go3d").animateFloat(1f, 1.035f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "p")
    val t = rememberInfiniteTransition(label = "sky3d").animateFloat(0f, 1f, infiniteRepeatable(tween(60000, easing = androidx.compose.animation.core.LinearEasing)), label = "t")
    // la course se prépare déjà pendant qu'on choisit
    LaunchedEffect(track) { withContext(Dispatchers.Default) { KartCache.world(track); KartProps } }
    val key = KartTracks.ALL[track].key
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.bleed().fillMaxSize().clipToBounds()) { kartSky(track, t.value * 60f, if (size.width > size.height) 0.44f else 0.24f, 0.95f) }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth > maxHeight; val low = if (wide) maxHeight < 420.dp else maxHeight < 680.dp
            val card: @Composable (Modifier) -> Unit = { m ->
                Box(m.pointerInput(track, n) { var acc = 0f; detectHorizontalDragGestures(onDragStart = { acc = 0f }, onDragEnd = { if (abs(acc) > size.width * 0.12f) onTrack((track + (if (acc < 0) 1 else -1)).coerceIn(0, n - 1)) }) { c, d -> c.consume(); acc += d } }) {
                    val shape = RoundedCornerShape(30.dp)
                    Box(Modifier.fillMaxSize().padding(horizontal = if (n > 1) 26.dp else 0.dp).clip(shape).border(4.dp, Color.White, shape)) {
                        KartPreview(track, Modifier.fillMaxSize())
                        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xC0120C2E)))).padding(start = 18.dp, end = 18.dp, top = 30.dp, bottom = 12.dp)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) { FitText(stringResource(KART_NAMES.getValue(key)), if (low) 24f else 32f, weight = FontWeight.Black, italic = true, shadow = HUD_SHADOW)
                                if (n > 1) Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) { for (i in 0 until n) Box(Modifier.size(if (i == track) 11.dp else 8.dp).clip(CircleShape).background(if (i == track) V_GOLD else Color(0x99FFFFFF))) } } }
                    }
                    if (n > 1) { ArrowButton(true, track > 0, Modifier.align(Alignment.CenterStart), Color(0xCC1B1240)) { onTrack(track - 1) }; ArrowButton(false, track < n - 1, Modifier.align(Alignment.CenterEnd), Color(0xCC1B1240)) { onTrack(track + 1) } }
                }
            }
            val panel: @Composable (Modifier) -> Unit = { m ->
                Column(m.clip(RoundedCornerShape(28.dp)).background(Color(0xFF342A66)).padding(horizontal = if (low) 10.dp else 14.dp, vertical = if (low) 10.dp else 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    val labels = listOf(R.string.vroum_diff_easy, R.string.vroum_diff_medium, R.string.vroum_diff_hard)
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(if (low) 4.dp else 8.dp)) { for (i in 0..2) DiffButton(i, stringResource(labels[i]), i == diff, stars[kartKey(track, i)] ?: 0, true, Modifier.weight(1f).fillMaxHeight(), low) { onDiff(i) } }
                    ChunkyButton(stringResource(R.string.vroum_go), V_PINK, V_ORANGE, Modifier.fillMaxWidth().padding(top = if (low) 8.dp else 14.dp).graphicsLayer { scaleX = pulse.value; scaleY = pulse.value }, height = if (low) 56.dp else 72.dp, fontSize = if (low) 26.sp else 32.sp) { onPlay() }
                }
            }
            Column(Modifier.fillMaxSize()) {
                MenuHeader(stringResource(R.string.vroum_pick_level), 3, onBack) { spr.fronts.getOrNull(vehicle)?.let { Box(Modifier.size(50.dp).clip(CircleShape).background(Color(0x55120C2E)).border(2.dp, Color.White.copy(alpha = 0.6f), CircleShape).clickableNoRipple(onBack), contentAlignment = Alignment.Center) { androidx.compose.foundation.Image(androidx.compose.ui.graphics.painter.BitmapPainter(it), null, Modifier.fillMaxSize().padding(6.dp), colorFilter = paintFilter(vroumPaintOf(vehicle, look))) } } }
                if (wide) Row(Modifier.fillMaxSize().padding(start = 14.dp, end = 18.dp, top = 4.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) { card(Modifier.weight(if (low) 1.12f else 1.35f).fillMaxHeight()); panel(Modifier.weight(1f)) }
                else Column(Modifier.fillMaxSize().padding(horizontal = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) { card(Modifier.fillMaxWidth().weight(1f).padding(top = 10.dp, bottom = 12.dp)); panel(Modifier.widthIn(max = 620.dp).fillMaxWidth().padding(bottom = 14.dp)) }
            }
        }
    }
}

/** Milieu du circuit, son plus grand rayon vu de dessus et sa demi-hauteur (gardés : le tracé ne change pas). */
private val EXTENT = java.util.concurrent.ConcurrentHashMap<KartTrack, FloatArray>()
private fun remember3(k: KartTrack): FloatArray = EXTENT.getOrPut(k) {
    val lo = floatArrayOf(1e9f, 1e9f, 1e9f); val hi = floatArrayOf(-1e9f, -1e9f, -1e9f)
    for (i in 0 until k.n) for (a in 0..2) { val v = k.pos[i * 3 + a]; lo[a] = min(lo[a], v); hi[a] = max(hi[a], v) }
    val m = FloatArray(3) { (lo[it] + hi[it]) / 2f }; var r = 0f
    for (i in 0 until k.n) { val x = k.pos[i * 3] - m[0]; val z = k.pos[i * 3 + 2] - m[2]; r = max(r, kotlin.math.sqrt(x * x + z * z)) }
    floatArrayOf(m[0], m[1], m[2], r, (hi[1] - lo[1]) / 2f)
}

/** Le tracé du circuit en relief, vu de trois quarts : il tourne lentement, un point file dessus. */
@Composable
private fun KartPreview(track: Int, modifier: Modifier) {
    val tr = produceState<KartTrack?>(null, track) { value = null; value = withContext(Dispatchers.Default) { KartTrack(KartTracks.ALL[track]) } }.value
    val t = remember { mutableFloatStateOf(0f) }; LaunchedEffect(Unit) { val t0 = withFrameNanos { it }; while (true) withFrameNanos { t.floatValue = (it - t0) / 1e9f } }
    val path = remember { Path() }
    Canvas(modifier.clipToBounds()) {
        kartSky(track, t.floatValue, 0.12f, 0.62f); val k = tr ?: return@Canvas; val n = k.n; val b = remember3(k); val mx = b[0]; val my = b[1]; val mz = b[2]
        val a = t.floatValue * 0.22f; val ca = cos(a); val sa = sin(a); // tout le tracé tient dans la carte, quel que soit l'angle
        val sc = min((size.width / 2f - 14.dp.toPx()) / (b[3] + 7f), size.height * 0.36f / (b[3] * 0.50f + b[4] * 1.05f))
        val step = 5; val m = n / step
        fun px(i: Int, l: Float): Float { val o = i * 3; return size.width / 2f + ((k.pos[o] + k.right[o] * l - mx) * ca - (k.pos[o + 2] + k.right[o + 2] * l - mz) * sa) * sc }
        fun depth(i: Int): Float { val o = i * 3; return (k.pos[o] - mx) * sa + (k.pos[o + 2] - mz) * ca }
        fun py(i: Int, l: Float, dy: Float): Float { val o = i * 3; val d = (k.pos[o] + k.right[o] * l - mx) * sa + (k.pos[o + 2] + k.right[o + 2] * l - mz) * ca; return size.height * 0.42f + (d * 0.50f - (k.pos[o + 1] + k.right[o + 1] * l - my + dy) * 1.05f) * sc }
        // de l'arrière vers l'avant, chaque tronçon posé sur son ombre
        val order = (0 until m).sortedBy { depth(it * step) }
        val shadowY = size.height * 0.10f
        path.rewind(); for (j in 0..m) { val i = (j % m) * step; if (j == 0) path.moveTo(px(i, 0f), py(i, 0f, 0f) + shadowY) else path.lineTo(px(i, 0f), py(i, 0f, 0f) + shadowY) }; drawPath(path, Color(0x26203A78), style = Stroke(10f * sc, join = StrokeJoin.Round))
        for (j in order) { val i = j * step; val q = (i + step) % n; val h = 5.6f
            path.rewind(); path.moveTo(px(i, -h), py(i, -h, 0f)); path.lineTo(px(i, h), py(i, h, 0f)); path.lineTo(px(q, h), py(q, h, 0f)); path.lineTo(px(q, -h), py(q, -h, 0f)); path.close()
            val col = if (k.sky[i] > 0.5f) RAINBOW[(j / 2) % 7] else Color(0xFF7A7396); drawPath(path, col); drawPath(path, col, style = Stroke(1.2f))
            for (s in intArrayOf(-1, 1)) drawLine(Color.White, Offset(px(i, s * h), py(i, s * h, 0f)), Offset(px(q, s * h), py(q, s * h, 0f)), 1.8f * sc.coerceAtLeast(1f), StrokeCap.Round) }
        val i = (t.floatValue * 90f).toInt() % n; val o = Offset(px(i, 0f), py(i, 0f, 1f)); drawCircle(Color.White, 6.5f * sc, o); drawCircle(V_GOLD, 5f * sc, o)
    }
}
