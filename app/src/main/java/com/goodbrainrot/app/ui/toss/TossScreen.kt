package com.goodbrainrot.app.ui.toss

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.launch
import com.goodbrainrot.app.ui.title.GameLogo
import com.goodbrainrot.app.ui.title.Titles
import com.goodbrainrot.app.ui.title.TitleRecord
import com.goodbrainrot.app.ui.title.TitleShade
import com.goodbrainrot.app.ui.title.TouchAnywhere
import com.goodbrainrot.app.ui.title.TouchCall
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.border
import com.goodbrainrot.app.ui.toybox.ToyScores
import com.goodbrainrot.app.ui.toybox.ToyBoard
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.GameMusic
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.AgeRules
import com.goodbrainrot.app.data.HighScores
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.GamePauseMenu
import com.goodbrainrot.app.ui.rememberGamePause
import com.goodbrainrot.app.ui.KeepFullFrameRate
import com.goodbrainrot.app.ui.QuizFont
import com.goodbrainrot.app.ui.QuizInk
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.jump.hand
import com.goodbrainrot.app.ui.quizStar
import com.goodbrainrot.app.ui.toybox.GlassChip
import com.goodbrainrot.app.ui.toybox.ToyCache
import com.goodbrainrot.app.ui.toybox.ToyEnd
import com.goodbrainrot.app.ui.toybox.ToyRenderer
import com.goodbrainrot.app.ui.toybox.ToyStage

private val SKIES = mapOf(
    TossPlace.SNOW to listOf(Color(0xFF3B8DEB), Color(0xFFA9DCFF), Color(0xFFF2F9FF)), TossPlace.FLOE to listOf(Color(0xFF8FA0D8), Color(0xFFF7C6BC), Color(0xFFFFEFE8)),
    TossPlace.BEACH to listOf(Color(0xFF2F93D6), Color(0xFFA6E0EE), Color(0xFFF6E2BC)), TossPlace.MOON to listOf(Color(0xFF05060F), Color(0xFF12162E), Color(0xFF34384C)))
/** Couleur de chaque lancer, la même que son fanion sur la piste. */
private val THROW = listOf(Color(0xFFFF5C86), Color(0xFF2F8DF5), Color(0xFFFF9A2E))

/** « Le grand lancer » : l'accueil, trois lancers, le tableau des records. */
@Composable
fun TossScreen(onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current; var place by remember { mutableStateOf(TossPlace.of(com.goodbrainrot.app.data.ChildData.text("toss_place"))) }
    DisposableEffect(Unit) {
        if (YETI_SOUNDS_NEW) TossSound.load() else { Sfx.prefer("gt_axe_swing", "vv_thud", "gz_launch", "gz_splat", "bt_hop", "vv_applause"); SoundEngine.warmJingles() }; GameMusic.playRes(context, R.raw.vv_m_yeti)
        onDispose { GameMusic.stop(); if (YETI_SOUNDS_NEW) TossSound.hush() }
    }
    val door = remember { Door() }
    // un lieu, une scène : en changer la reconstruit ; le titre et le choix du lieu, eux, ne bougent pas
    androidx.compose.runtime.key(place) { Lancer(place, door, onBack, onOpenReward) }
    AnimatedVisibility(door.open && door.seen, enter = fadeIn(), exit = fadeOut(androidx.compose.animation.core.tween(160))) {
        Menu(place, door) { to -> if (!door.leaving) { place = to; door.ready = false; com.goodbrainrot.app.data.ChildData.put("toss_place" to to.key); SoundEngine.playVvUiToggle() } }
        BackButton(onBack = onBack, modifier = Modifier.padding(start = 4.dp))
    }
}

/** Ce que l'écran de départ et le jeu se disent : l'écran est-il ouvert, le lieu est-il prêt, et le coup d'envoi. */
@androidx.compose.runtime.Stable
private class Door { var open by mutableStateOf(true); var ready by mutableStateOf(false); var seen by mutableStateOf(false); var leaving by mutableStateOf(false); var start: () -> Unit = {} }

@Composable
private fun Lancer(place: TossPlace, door: Door, onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current
    val rules = remember { AgeRules.of(Profiles.current().age).toss }
    // les petits comptent des panneaux, les grands des mètres : deux tableaux qui ne se mélangent pas
    val board = place.board(rules.posts == 1)
    com.goodbrainrot.app.ui.DarkEdges(place == TossPlace.MOON)
    fun fresh() = TossWorld(rules, System.nanoTime(), place)
    val scene = remember { TossScene(fresh()).also { it.record = HighScores.best(board) } }
    val renderer = remember { ToyRenderer(scene, ToyCache.of(context, if (place == TossPlace.SNOW) "throw" else "throw_" + place.key)) }
    var playing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<ToyScores?>(null) }; var earned by remember { mutableIntStateOf(0) }
    var throws by remember { mutableStateOf(listOf<Int>()) }
    var live by remember { mutableIntStateOf(0) }
    var puffs by remember { mutableIntStateOf(0) }
    var phase by remember { mutableStateOf(TossPhase.READY) }
    var learned by remember { mutableStateOf(false) }
    var touching by remember { mutableStateOf(false) }

    KeepFullFrameRate(playing)
    fun finish(list: List<Int>) {
        if (list.isEmpty() || result != null) return
        val b = ToyScores.of(board, list.max()); val coins = Rewards.toss(list.size, b.record); Settings.addCoins(coins)
        result = b; earned = coins
    }
    // on s'en va (ou on recommence) juste après le dernier lancer : les pièces et le record sont gagnés quand même
    fun bank() { if (throws.size >= rules.throws) finish(throws) }
    fun begin(again: Boolean) { bank(); throws = emptyList(); result = null; playing = true; scene.record = HighScores.best(board); if (YETI_SOUNDS_NEW) TossSound.start(place) else if (again) SoundEngine.playChime(); if (again) scene.load(fresh(), now = true) else scene.play() }
    fun menu() {
        bank()
        playing = false; result = null; throws = emptyList(); scene.record = HighScores.best(board); scene.load(fresh(), now = false)
    }
    BackHandler(enabled = !playing && result != null) { menu() }
    val go = androidx.compose.runtime.rememberCoroutineScope()
    androidx.compose.runtime.SideEffect { door.open = !playing && result == null; door.start = { if (!door.leaving && door.ready) { door.leaving = true; scene.smash(); Sfx.play("gt_axe_swing", 0.7f, 1f)
        go.launch { com.goodbrainrot.app.ui.title.hold(0.30f); Sfx.play("vv_thud", 1f, 0.95f); Sfx.play("gz_splat", 0.6f, 1.25f); Haptics.success(context); com.goodbrainrot.app.ui.title.hold(0.44f); begin(false); door.leaving = false } } } }
    val pause = rememberGamePause(playing)
    LaunchedEffect(pause.open) { touching = false }

    LaunchedEffect(scene) {
        while (true) {
            withFrameNanos { }
            if (phase != scene.phase) phase = scene.phase; if (live != scene.distance) live = scene.distance; if (puffs != scene.puffs) puffs = scene.puffs
            while (true) {
                val h = scene.heard.poll() ?: break; if (h.run != scene.run) continue      // (l'ancienne partie parlait encore)
                if (YETI_SOUNDS_NEW) {
                    val e = h.event; TossSound.hear(e, if (e is TossEvent.Post) e.number / rules.posts - 1 else 0)
                    when (e) {
                        is TossEvent.Hit -> { learned = true; Haptics.success(context) }
                        is TossEvent.Stop -> { throws = throws + e.number; Haptics.tap(context) }
                        TossEvent.Done -> { playing = false; finish(throws) }
                        else -> {}
                    }
                } else when (val e = h.event) {
                    is TossEvent.Hit -> { learned = true; Sfx.play("gt_axe_swing", 0.7f, 1.1f); Sfx.play("vv_thud", 1f, 1.1f + 0.25f * e.quality); if (e.quality > 0.85f) SoundEngine.playVvYahoo(); Haptics.success(context) }
                    TossEvent.Whiff -> { Sfx.play("gt_axe_swing", 0.7f, 0.85f); Sfx.play("gz_splat", 0.6f, 1f) }
                    is TossEvent.Bounce -> Sfx.play("vv_land", 0.35f + 0.5f * e.force, 0.85f)
                    is TossEvent.Drum -> { Sfx.play("bt_hop", 1f, 0.8f); SoundEngine.playStarPick() }
                    is TossEvent.Drift -> Sfx.play("gz_splat", 0.8f, 0.9f)
                    TossEvent.Puff -> SoundEngine.playWhoosh()
                    is TossEvent.Post -> SoundEngine.playXylo(520.0 + 40.0 * (e.number / rules.posts % 24), 260, 0.4f)
                    is TossEvent.Stop -> { throws = throws + e.number; Sfx.play("vv_applause", 0.6f, 1f); Haptics.tap(context) }
                    TossEvent.Done -> { playing = false; finish(throws) }
                }
            }
            if (YETI_SOUNDS_NEW) TossSound.frame(scene.air, playing && !pause.open)
        }
    }

    val ready = ToyStage(renderer, SKIES.getValue(place), onFail = onBack) { _, _, on -> val down = on && !touching; touching = on; if (down && playing) scene.tap() }
    LaunchedEffect(ready) { if (ready) { door.ready = true; door.seen = true } }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight; val unit = (minOf(maxWidth, maxHeight) / 400.dp).coerceIn(0.8f, 1.7f); val h = 46.dp * unit
        if (result == null && playing) {
            BackButton(onBack = { pause.show() }, modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp))
            // les trois lancers, chacun à sa couleur
            Row(Modifier.align(Alignment.TopEnd).padding(top = 9.dp, end = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (i in 0 until rules.throws) {
                    val n = throws.getOrNull(i); val now = n == null && i == throws.size && phase == TossPhase.FLY
                    GlassChip(Modifier, h * 0.86f) { Canvas(Modifier.size(h * 0.40f)) { snowIcon(THROW[i % 3], n != null || now) }; if (n != null || now) Count(n ?: live, 18f * unit) }
                }
            }
            if (phase == TossPhase.FLY && puffs > 0) Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { repeat(puffs) { Canvas(Modifier.size(h * 0.9f)) { gustIcon() } } }
            if (!learned && phase == TossPhase.WIND) TapHint(scene, Modifier.align(if (land) Alignment.BottomEnd else Alignment.BottomCenter).padding(bottom = 26.dp, end = if (land) 60.dp else 0.dp), 104.dp * unit)
        }
    }
    result?.let { r -> ToyEnd(stringResource(if (r.record) R.string.champion else R.string.end_well_done), earned, r.record, onBack = onBack, onReplay = { begin(true) }, onOpenReward = onOpenReward, sound = { if (YETI_SOUNDS_NEW) TossSound.result(r.record) else SoundEngine.playFanfare() }) { m, u -> ToyBoard(r, if (rules.posts == 1) "" else " m", m, u) } }
    GamePauseMenu(pause, Color(0xFF1F4F9C), onRestart = { begin(true) }, onQuit = { menu() })
}


/** Nombre qui défile : une taille fixe (QuizText se remesure, donc s'éteint, à chaque changement). */
@Composable
private fun Count(n: Int, sp: Float) = Text("$n", fontSize = sp.sp, fontFamily = Titles.YETI.font, color = Titles.YETI.ink, maxLines = 1, softWrap = false)

/** L'écran de départ : le titre de glace dans le ciel, le yéti en entier, et dessous le lieu, qu'on change d'une flèche ou en glissant. Toucher ailleurs lance la partie. */
@Composable
private fun Menu(place: TossPlace, door: Door, onPlace: (TossPlace) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val look = Titles.YETI; val land = maxWidth > maxHeight; val low = land && maxHeight < 480.dp; val unit = (minOf(maxWidth, maxHeight) / 400.dp).coerceIn(0.8f, 1.7f); val call = stringResource(R.string.title_touch); val all = TossPlace.entries; val out = door.leaving
    fun turn(d: Int) = onPlace(all[(place.ordinal + d + all.size) % all.size])
    val small = remember { AgeRules.of(Profiles.current().age).toss.posts == 1 }; val best = remember(place, door.open) { HighScores.best(place.board(small)) }
    var pull by remember { mutableStateOf(0f) }; val far = with(androidx.compose.ui.platform.LocalDensity.current) { 56.dp.toPx() }; val turnNow by androidx.compose.runtime.rememberUpdatedState(::turn)
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectHorizontalDragGestures(onDragStart = { pull = 0f }, onDragEnd = { if (pull > far) turnNow(-1) else if (pull < -far) turnNow(1) }) { c, d -> c.consume(); pull += d } }) { TouchAnywhere(call, !out) { door.start() } }
    TitleShade(look, land, out)
    val side = if (land) minOf(maxWidth * 0.44f, 560.dp) else maxWidth; val logo = if (low) minOf(side, maxHeight * 0.95f) else if (land) side else minOf(maxWidth - 20.dp, 600.dp, maxHeight * 0.46f)
    val choice: @Composable () -> Unit = {
        Column(Modifier.graphicsLayer { alpha = if (out) 0f else 1f }, horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.width(minOf(side - 16.dp, 380.dp * unit)), verticalAlignment = Alignment.CenterVertically) {
                Turn(false, unit) { turn(-1) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Fit(look, stringResource(place.label), (if (low) 23f else 27f) * unit)
                    Box(Modifier.height(26.dp * unit), contentAlignment = Alignment.Center) { if (best > 0) TitleRecord(look, stringResource(R.string.best, best) + if (small) "" else " m", unit * 0.92f) { quizStar(center, size.minDimension * 0.48f, true) } }
                }
                Turn(true, unit) { turn(1) }
            }
            Canvas(Modifier.padding(top = 2.dp * unit).size(74.dp * unit, 10.dp * unit)) { for (i in all.indices) { val on = i == place.ordinal; val at = Offset(size.width * (i + 0.5f) / all.size, size.height / 2f); drawCircle(look.ink.copy(alpha = 0.55f), size.height * (if (on) 0.5f else 0.36f), at); drawCircle(if (on) Color.White else look.cool.copy(alpha = 0.75f), size.height * (if (on) 0.38f else 0.22f), at) } }
        }
    }
    if (land) Column(Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(end = if (low) 34.dp else 40.dp, top = 8.dp, bottom = 10.dp).width(side), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
        GameLogo(look, stringResource(R.string.activity_toss), out, Modifier.width(logo))
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy((if (low) 2.dp else 18.dp) * unit)) { choice(); TouchCall(look, call, unit, out, side, flat = true) }
    } else {
        GameLogo(look, stringResource(R.string.activity_toss), out, Modifier.align(Alignment.TopCenter).padding(top = 62.dp).width(logo))
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp * unit)) { choice(); TouchCall(look, call, unit, out, side - 36.dp, flat = true) }
    }
}

/** Le nom du lieu, qui rétrécit jusqu'à tenir entre les deux flèches. */
@Composable
private fun Fit(look: com.goodbrainrot.app.ui.title.TitleLook, text: String, sp: Float) { var k by remember(text, sp) { mutableStateOf(1f) }
    Text(text, maxLines = 1, softWrap = false, onTextLayout = { if (it.hasVisualOverflow && k > 0.5f) k *= 0.93f }, style = androidx.compose.ui.text.TextStyle(color = Color.White, fontFamily = look.font, fontSize = (sp * k).sp, shadow = androidx.compose.ui.graphics.Shadow(look.ink, Offset(0f, sp * 0.14f), sp * 0.6f))) }

/** Une flèche taillée dans la glace, pour passer au lieu d'à côté. */
@Composable
private fun Turn(right: Boolean, unit: Float, onClick: () -> Unit) {
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }; val down by src.collectIsPressedAsState(); val press by androidx.compose.animation.core.animateFloatAsState(if (down) 0.86f else 1f, label = "turn"); val name = stringResource(if (right) R.string.toss_next else R.string.toss_previous)
    Canvas(Modifier.size(56.dp * unit).clickable(src, null, role = androidx.compose.ui.semantics.Role.Button, onClick = onClick).semantics { contentDescription = name }.graphicsLayer { scaleX = press * (if (right) 1f else -1f); scaleY = press }) {
        val w = size.width; fun shape(vararg p: Float) = androidx.compose.ui.graphics.Path().apply { moveTo(w * p[0], w * p[1]); for (i in 1 until p.size / 2) lineTo(w * p[i * 2], w * p[i * 2 + 1]); close() }
        val all = shape(0.30f, 0.17f, 0.45f, 0.13f, 0.78f, 0.47f, 0.77f, 0.54f, 0.46f, 0.87f, 0.31f, 0.84f, 0.27f, 0.72f, 0.46f, 0.51f, 0.27f, 0.29f); val ink = Titles.YETI.ink
        drawPath(all, ink, style = Stroke(w * 0.13f, join = androidx.compose.ui.graphics.StrokeJoin.Round)); drawPath(all, Brush.verticalGradient(listOf(Color(0xFFDDF6FF), Color(0xFF5DB8F2), Color(0xFF1E6FD0))))
        drawPath(shape(0.30f, 0.17f, 0.45f, 0.13f, 0.78f, 0.47f, 0.62f, 0.49f, 0.40f, 0.25f), Color.White.copy(alpha = 0.72f)); drawPath(shape(0.46f, 0.51f, 0.62f, 0.49f, 0.44f, 0.72f, 0.31f, 0.84f, 0.27f, 0.72f), Color(0xFF0E4FA8).copy(alpha = 0.30f))
    }
}

/** Une main qui tape au bon moment. */
@Composable
private fun TapHint(scene: TossScene, modifier: Modifier, side: Dp) {
    var c by remember { mutableStateOf(1f) }
    LaunchedEffect(Unit) { while (true) withFrameNanos { c = scene.closing } }
    Canvas(modifier.size(side)) {
        val near = (1f - c / 0.35f).coerceIn(0f, 1f); val tip = Offset(size.width * 0.38f, size.height * (0.30f - 0.16f * (1f - near)))
        if (near > 0.7f) drawCircle(Color.White, size.width * 0.24f, Offset(size.width * 0.38f, size.height * 0.30f), alpha = 0.8f, style = Stroke(size.width * 0.04f))
        hand(tip, size.width * 0.56f)
    }
}
private fun DrawScope.snowIcon(c: Color, on: Boolean) {
    val r = size.minDimension * 0.43f; drawCircle(if (on) c else Color(0xFFB9C4DC), r * 1.12f)
    drawCircle(Brush.radialGradient(listOf(Color.White, Color(0xFFDCEBFF)), center - Offset(r * 0.3f, r * 0.35f), r * 1.5f), r * 0.84f)
}
/** Coup de vent : trois volutes. */
private fun DrawScope.gustIcon() {
    drawCircle(Color(0xD9FFFFFF)); val w = size.width; val s = Stroke(w * 0.075f, cap = androidx.compose.ui.graphics.StrokeCap.Round); val c = Color(0xFF2F8DF5)
    for ((y, e, r) in listOf(Triple(0.40f, 0.62f, 0.11f), Triple(0.54f, 0.72f, 0.09f), Triple(0.67f, 0.52f, 0.08f))) { drawLine(c, Offset(w * 0.2f, w * y), Offset(w * e, w * y), s.width, s.cap); val up = if (y > 0.6f) 1f else -1f; drawArc(c, if (up < 0f) 90f else -90f, 220f * up, false, Offset(w * (e - r), w * y + (if (up < 0f) -2f * r * w else 0f)), Size(2f * r * w, 2f * r * w), style = s) }
}
