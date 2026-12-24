package com.goodbrainrot.app.ui.toss

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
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
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.quizStar
import com.goodbrainrot.app.ui.toybox.GlassChip
import com.goodbrainrot.app.ui.toybox.PlayButton
import com.goodbrainrot.app.ui.toybox.ToyCache
import com.goodbrainrot.app.ui.toybox.ToyEnd
import com.goodbrainrot.app.ui.toybox.ToyRenderer
import com.goodbrainrot.app.ui.toybox.ToyStage
import com.goodbrainrot.app.ui.toybox.ToyTitle
import com.goodbrainrot.app.ui.toybox.ToyVoice
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Winter = listOf(Color(0xFF3B8DEB), Color(0xFFA9DCFF), Color(0xFFF2F9FF))
/** Couleur de chaque lancer, la même que son fanion sur la piste. */
private val THROW = listOf(Color(0xFFFF5C86), Color(0xFF2F8DF5), Color(0xFFFF9A2E))

private class Result(val throws: List<Int>, val record: Boolean, val best: Int, val earned: Int)

/** « Le grand lancer » : l'accueil, trois lancers, la question, la fin. */
@Composable
fun TossScreen(onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current
    val rules = remember { AgeRules.of(Profiles.current().age).toss }
    // les petits comptent des panneaux, les grands des mètres : deux tableaux qui ne se mélangent pas
    val board = if (rules.posts == 1) HighScores.Games.TOSS_SMALL else HighScores.Games.TOSS
    fun fresh() = TossWorld(rules, System.nanoTime())
    val scene = remember { TossScene(fresh()).also { it.record = HighScores.best(board) } }
    val renderer = remember { ToyRenderer(scene, ToyCache.of(context, "throw")) }
    var playing by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf<List<Int>?>(null) }
    var result by remember { mutableStateOf<Result?>(null) }
    var throws by remember { mutableStateOf(listOf<Int>()) }
    var live by remember { mutableIntStateOf(0) }
    var puffs by remember { mutableIntStateOf(0) }
    var phase by remember { mutableStateOf(TossPhase.READY) }
    var learned by remember { mutableStateOf(false) }
    var touching by remember { mutableStateOf(false) }

    KeepFullFrameRate(playing || asking != null)
    DisposableEffect(Unit) {
        Sfx.prefer("gt_axe_swing", "vv_thud", "gz_launch", "gz_splat", "bt_hop", "vv_applause"); SoundEngine.warmJingles(); GameMusic.playRes(context, R.raw.vv_m_frost)
        onDispose { GameMusic.stop(); ToyVoice.hush() }
    }
    fun finish(list: List<Int>, right: Boolean) {
        if (list.isEmpty() || result != null) return
        val best = list.max(); val old = HighScores.best(board); val record = HighScores.record(board, best); val coins = Rewards.toss(list.size, right); Settings.addCoins(coins)
        asking = null; result = Result(list, record && old > 0, maxOf(old, best), coins)
    }
    // on s'en va (ou on recommence) pendant la question, ou juste après le dernier lancer : les pièces et le record sont gagnés quand même
    fun bank() { if (throws.size >= rules.throws) finish(throws, false) }
    fun begin(again: Boolean) { bank(); throws = emptyList(); result = null; asking = null; playing = true; scene.record = HighScores.best(board); SoundEngine.playChime(); if (again) scene.load(fresh(), now = true) else scene.play() }
    fun menu() {
        bank()
        ToyVoice.hush(); playing = false; asking = null; result = null; throws = emptyList(); scene.record = HighScores.best(board); scene.load(fresh(), now = false)
    }
    BackHandler(enabled = !playing && (asking != null || result != null)) { menu() }
    val pause = rememberGamePause(playing)
    LaunchedEffect(pause.open) { touching = false; if (pause.open) ToyVoice.hush() }

    LaunchedEffect(scene) {
        while (true) {
            withFrameNanos { }
            if (phase != scene.phase) phase = scene.phase; if (live != scene.distance) live = scene.distance; if (puffs != scene.puffs) puffs = scene.puffs
            while (true) {
                val h = scene.heard.poll() ?: break; if (h.run != scene.run) continue      // (l'ancienne partie parlait encore)
                when (val e = h.event) {
                    is TossEvent.Hit -> { learned = true; Sfx.play("gt_axe_swing", 0.7f, 1.1f); Sfx.play("vv_thud", 1f, 1.1f + 0.25f * e.quality); if (e.quality > 0.85f) SoundEngine.playVvYahoo(); Haptics.success(context) }
                    TossEvent.Whiff -> { Sfx.play("gt_axe_swing", 0.7f, 0.85f); Sfx.play("gz_splat", 0.6f, 1f) }
                    is TossEvent.Bounce -> Sfx.play("vv_land", 0.35f + 0.5f * e.force, 0.85f)
                    is TossEvent.Drum -> { Sfx.play("bt_hop", 1f, 0.8f); SoundEngine.playStarPick() }
                    is TossEvent.Drift -> Sfx.play("gz_splat", 0.8f, 0.9f)
                    TossEvent.Puff -> SoundEngine.playWhoosh()
                    // chez les petits, on compte les panneaux à voix haute au passage
                    is TossEvent.Post -> if (rules.posts == 1) ToyVoice.say(e.number.toString()) else SoundEngine.playXylo(520.0 + 40.0 * (e.number / rules.posts), 260, 0.4f)
                    is TossEvent.Stop -> { throws = throws + e.number; Sfx.play("vv_applause", 0.6f, 1f); Haptics.tap(context); launch { delay(350); ToyVoice.say(if (rules.posts == 1) e.number.toString() else context.resources.getQuantityString(R.plurals.toss_metres, e.number, e.number)) } }
                    TossEvent.Done -> { playing = false; if (throws.size > 1 && throws.count { it == throws.max() } == 1) asking = throws else finish(throws, false) }
                }
            }
        }
    }

    val ready = ToyStage(renderer, Winter, onFail = onBack) { _, _, on -> val down = on && !touching; touching = on; if (down && playing) scene.tap() }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight; val unit = (minOf(maxWidth, maxHeight) / 400.dp).coerceIn(0.8f, 1.7f); val h = 46.dp * unit
        if (result == null && asking == null && !playing) {
            AnimatedVisibility(ready, enter = fadeIn(), exit = fadeOut()) { Menu(land, unit, board) { begin(false) } }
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
        asking?.let { list -> Question(list, land, unit, bars = rules.bars) { finish(list, it) } }
    }
    result?.let { r -> ToyEnd(stringResource(if (r.record) R.string.champion else R.string.end_well_done), r.earned, r.record, onBack = onBack, onReplay = { begin(true) }, onOpenReward = onOpenReward) { m, u -> ResultCard(r, m, u) } }
    GamePauseMenu(pause, Color(0xFF1F4F9C), onRestart = { begin(true) }, onQuit = { menu() })
}


/** Nombre qui défile : une taille fixe (QuizText se remesure, donc s'éteint, à chaque changement). */
@Composable
private fun Count(n: Int, sp: Float) = Text("$n", fontSize = sp.sp, fontFamily = QuizFont, fontWeight = FontWeight.Black, color = QuizInk, maxLines = 1, softWrap = false)

@Composable
private fun Menu(land: Boolean, unit: Float, board: String, onPlay: () -> Unit) = Box(Modifier.fillMaxSize()) {
    val best = remember { HighScores.best(board) }
    val title: @Composable (Modifier) -> Unit = { ToyTitle(stringResource(R.string.activity_toss), Color(0xFF1F4F9C), 40f * unit, it) }
    val controls: @Composable () -> Unit = {
        if (best > 0) GlassChip(Modifier, 44.dp * unit) { Canvas(Modifier.size(28.dp * unit)) { quizStar(center, size.minDimension * 0.46f, true) }; QuizText(stringResource(R.string.best, best), maxSp = 18f * unit) }
        PlayButton(96.dp * unit, onClick = onPlay)
    }
    if (land) {
        title(Modifier.align(Alignment.CenterStart).padding(start = 24.dp).fillMaxWidth(0.32f))
        Column(Modifier.align(Alignment.CenterEnd).padding(end = 20.dp).fillMaxWidth(0.30f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) { controls() }
    } else {
        title(Modifier.align(Alignment.TopCenter).padding(top = 62.dp, start = 20.dp, end = 20.dp).fillMaxWidth())
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) { controls() }
    }
}

/** « Lequel est allé le plus loin ? » : on touche le plus grand nombre ; se tromper fait juste trembler la carte. */
@Composable
private fun Question(list: List<Int>, land: Boolean, unit: Float, bars: Boolean, onDone: (Boolean) -> Unit) {
    val ask = stringResource(R.string.toss_which); var tries by remember { mutableIntStateOf(0) }; var found by remember { mutableIntStateOf(-1) }
    val scope = rememberCoroutineScope(); val show = remember { Animatable(0f) }
    LaunchedEffect(Unit) { ToyVoice.say(ask); show.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 260f)) }
    LaunchedEffect(found) { if (found >= 0) { delay(1500); onDone(tries == 0) } }
    Box(Modifier.fillMaxSize().padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 560.dp * unit).fillMaxWidth(if (land) 0.62f else 1f).graphicsLayer { scaleX = show.value; scaleY = show.value; alpha = show.value.coerceIn(0f, 1f) }.quizPaper(31, 26.dp, lift = 9.dp).padding(16.dp * unit), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp * unit)) {
            QuizText(ask, maxSp = 24f * unit, maxLines = 2, modifier = Modifier.fillMaxWidth())
            val top = list.max()
            list.forEachIndexed { i, n ->
                val shake = remember { Animatable(0f) }; val grow = remember { Animatable(0f) }
                LaunchedEffect(Unit) { delay(250L + 220L * i); grow.animateTo(1f, tween(700)) }
                Row(
                    Modifier.fillMaxWidth().height((if (land) 54.dp else 66.dp) * unit).graphicsLayer { translationX = shake.value; val s = if (found == i) 1.05f else 1f; scaleX = s; scaleY = s }
                        .quizPaper(40 + i, 18.dp, color = if (found == i) Color(0xFFFFEFB0) else Color.White, lift = 3.dp)
                        .clickable(remember { MutableInteractionSource() }, null, enabled = found < 0, role = Role.Button) {
                            if (n == top) { found = i; SoundEngine.playMagic(); ToyVoice.say(n.toString()) }
                            else { tries++; SoundEngine.playZenPop(); scope.launch { repeat(3) { shake.animateTo(12f, tween(45)); shake.animateTo(-12f, tween(45)) }; shake.animateTo(0f) } }
                        }.padding(horizontal = 12.dp * unit),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp * unit)
                ) {
                    Canvas(Modifier.size(34.dp * unit)) { snowIcon(THROW[i % 3], true) }
                    QuizText("$n", maxSp = 30f * unit, color = QuizInk, modifier = Modifier.width(66.dp * unit))
                    if (bars) Canvas(Modifier.weight(1f).height(20.dp * unit)) { bar(n / top.toFloat() * grow.value, THROW[i % 3]) }
                }
            }
        }
    }
}

@Composable
private fun ResultCard(r: Result, modifier: Modifier, unit: Dp) {
    val top = r.throws.max(); val said = r.throws.joinToString(", ") + ". " + stringResource(R.string.best, r.best)
    Column(modifier.clearAndSetSemantics { contentDescription = said }.quizPaper(17, 26.dp, lift = 8.dp).padding(horizontal = 18.dp, vertical = unit * 0.2f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(unit * 0.1f)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(unit * 0.12f)) { Canvas(Modifier.size(unit * 0.8f)) { quizStar(center, size.minDimension * 0.45f, true) }; QuizText("$top", maxSp = unit.value * 0.85f, color = QuizInk) }
        r.throws.forEachIndexed { i, n -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Canvas(Modifier.size(unit * 0.34f)) { snowIcon(THROW[i % 3], true) }; QuizText("$n", maxSp = unit.value * 0.28f, modifier = Modifier.width(unit * 0.66f)); Canvas(Modifier.weight(1f).height(unit * 0.22f)) { bar(n / top.toFloat(), THROW[i % 3]) } } }
        QuizText(stringResource(R.string.best, r.best), maxSp = unit.value * 0.27f, color = if (r.record) Color(0xFFD96A00) else Color(0xFF7A6E92), modifier = Modifier.fillMaxWidth())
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
private fun DrawScope.bar(k: Float, c: Color) {
    val r = CornerRadius(size.height / 2f); drawRoundRect(Color(0xFFE6E0EF), cornerRadius = r)
    drawRoundRect(Brush.verticalGradient(listOf(androidx.compose.ui.graphics.lerp(c, Color.White, 0.35f), c)), size = Size((size.width * k).coerceAtLeast(size.height), size.height), cornerRadius = r)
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
