package com.goodbrainrot.app.ui.toss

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
import com.goodbrainrot.app.ui.toybox.PlayButton
import com.goodbrainrot.app.ui.toybox.ToyCache
import com.goodbrainrot.app.ui.toybox.ToyEnd
import com.goodbrainrot.app.ui.toybox.ToyRenderer
import com.goodbrainrot.app.ui.toybox.ToyStage
import com.goodbrainrot.app.ui.toybox.ToyTitle

private val SKIES = mapOf(
    TossPlace.SNOW to listOf(Color(0xFF3B8DEB), Color(0xFFA9DCFF), Color(0xFFF2F9FF)), TossPlace.FLOE to listOf(Color(0xFF8FA0D8), Color(0xFFF7C6BC), Color(0xFFFFEFE8)),
    TossPlace.BEACH to listOf(Color(0xFF2F93D6), Color(0xFFA6E0EE), Color(0xFFF6E2BC)), TossPlace.MOON to listOf(Color(0xFF05060F), Color(0xFF12162E), Color(0xFF34384C)))
private val PICS = mapOf(TossPlace.SNOW to R.drawable.toss_place_snow, TossPlace.FLOE to R.drawable.toss_place_floe, TossPlace.BEACH to R.drawable.toss_place_beach, TossPlace.MOON to R.drawable.toss_place_moon)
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
    // un lieu, une scène : en changer la reconstruit
    androidx.compose.runtime.key(place) { Lancer(place, { if (it != place) { place = it; com.goodbrainrot.app.data.ChildData.put("toss_place" to it.key); SoundEngine.playVvUiToggle() } }, onBack, onOpenReward) }
}

@Composable
private fun Lancer(place: TossPlace, onPlace: (TossPlace) -> Unit, onBack: () -> Unit, onOpenReward: (String) -> Unit) {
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
    fun begin(again: Boolean) { bank(); throws = emptyList(); result = null; playing = true; scene.record = HighScores.best(board); if (YETI_SOUNDS_NEW) TossSound.start() else SoundEngine.playChime(); if (again) scene.load(fresh(), now = true) else scene.play() }
    fun menu() {
        bank()
        playing = false; result = null; throws = emptyList(); scene.record = HighScores.best(board); scene.load(fresh(), now = false)
    }
    BackHandler(enabled = !playing && result != null) { menu() }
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

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight; val unit = (minOf(maxWidth, maxHeight) / 400.dp).coerceIn(0.8f, 1.7f); val h = 46.dp * unit
        if (result == null && !playing) {
            AnimatedVisibility(ready, enter = fadeIn(), exit = fadeOut()) { Menu(land, unit, board, place, onPlace) { begin(false) } }
            BackButton(onBack = onBack, modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp))
        } else if (result == null) {
            BackButton(onBack = { if (playing) pause.show() else menu() }, modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp))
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
private fun Count(n: Int, sp: Float) = Text("$n", fontSize = sp.sp, fontFamily = QuizFont, fontWeight = FontWeight.Black, color = QuizInk, maxLines = 1, softWrap = false)

@Composable
private fun Menu(land: Boolean, unit: Float, board: String, place: TossPlace, onPlace: (TossPlace) -> Unit, onPlay: () -> Unit) = Box(Modifier.fillMaxSize()) {
    val best = remember { HighScores.best(board) }
    val title: @Composable (Modifier) -> Unit = { ToyTitle(stringResource(R.string.activity_toss), Color(0xFF1F4F9C), 40f * unit, it) }
    val controls: @Composable () -> Unit = {
        if (best > 0) GlassChip(Modifier, 44.dp * unit) { Canvas(Modifier.size(28.dp * unit)) { quizStar(center, size.minDimension * 0.46f, true) }; QuizText(stringResource(R.string.best, best), maxSp = 18f * unit) }
        PlayButton(96.dp * unit, onClick = onPlay)
    }
    if (land) {
        // à gauche, le titre puis les lieux en carré : rien ne passe devant le yéti
        Column(Modifier.align(Alignment.BottomStart).padding(start = 20.dp, bottom = 14.dp).fillMaxWidth(0.26f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp * unit)) {
            title(Modifier.fillMaxWidth())
            for (two in TossPlace.entries.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(7.dp * unit)) { for (p in two) PlaceCard(p, p == place, unit * 0.92f) { onPlace(p) } }
        }
        Column(Modifier.align(Alignment.CenterEnd).padding(end = 20.dp).fillMaxWidth(0.30f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) { controls() }
    } else {
        title(Modifier.align(Alignment.TopCenter).padding(top = 62.dp, start = 20.dp, end = 20.dp).fillMaxWidth())
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) { Row(horizontalArrangement = Arrangement.spacedBy(9.dp * unit)) { for (p in TossPlace.entries) PlaceCard(p, p == place, unit) { onPlace(p) } }; controls() }
    }
}

/** Un lieu, en image : un toucher, et le yéti y est. */
@Composable
private fun PlaceCard(p: TossPlace, on: Boolean, unit: Float, onClick: () -> Unit) {
    val name = stringResource(p.label); val grow by androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0.90f, label = "place"); val shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp * unit)
    androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(PICS.getValue(p)), name, Modifier.size(82.dp * unit).graphicsLayer { scaleX = grow; scaleY = grow }.clip(shape).border(if (on) 3.5.dp * unit else 1.5.dp, Color.White.copy(alpha = if (on) 1f else 0.55f), shape)
        .selectable(on, role = androidx.compose.ui.semantics.Role.RadioButton, onClick = onClick), contentScale = androidx.compose.ui.layout.ContentScale.Crop, alpha = if (on) 1f else 0.80f)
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
