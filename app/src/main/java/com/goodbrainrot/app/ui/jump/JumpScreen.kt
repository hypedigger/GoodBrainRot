package com.goodbrainrot.app.ui.jump

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.GameMusic
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.AgeRules
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.data.HighScores
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.GamePauseMenu
import com.goodbrainrot.app.ui.rememberGamePause
import com.goodbrainrot.app.ui.DarkEdges
import com.goodbrainrot.app.ui.KeepFullFrameRate
import com.goodbrainrot.app.ui.QuizInk
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.menuGlass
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

private val Dusk = listOf(Color(0xFF1C1E52), Color(0xFF5A4590), Color(0xFFD98AAE))
private const val COUNT_KEY = "jump_count"
/** Gamme sans fausse note : chaque nuage gravi sonne un peu plus haut que le précédent. */
private val SCALE = doubleArrayOf(523.25, 587.33, 659.25, 783.99, 880.0, 1046.5, 1174.7, 1318.5, 1568.0, 1760.0)

private class Result(val clouds: Int, val stars: Int, val record: Boolean, val best: Int, val earned: Int, val moon: Boolean, val count: Int)

/** « Saut vers les étoiles » : l'accueil, l'ascension, la fin. */
@Composable
fun JumpScreen(onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current
    val rules = remember { AgeRules.of(Profiles.current().age).jump }
    var count by remember { mutableIntStateOf(ChildData.int(COUNT_KEY, rules.counts.first()).takeIf { it in rules.counts } ?: rules.counts.first()) }
    fun fresh() = JumpWorld(rules, count, System.nanoTime())
    val scene = remember { JumpScene(fresh()) }
    val renderer = remember { ToyRenderer(scene, ToyCache.of(context, "jump")) }
    var playing by remember { mutableStateOf(false) }
    var over by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Result?>(null) }
    var height by remember { mutableIntStateOf(0) }
    var stars by remember { mutableIntStateOf(0) }
    var saves by remember { mutableIntStateOf(rules.saves) }
    var touched by remember { mutableStateOf(false) }
    val pop = remember { Animatable(1f) }
    var popAt by remember { mutableLongStateOf(0L) }

    DarkEdges(); KeepFullFrameRate(playing || over)
    DisposableEffect(Unit) {
        Sfx.prefer("bt_hop", "vv_star", "bt_bubble", "gz_launch", "vv_applause"); SoundEngine.warmJingles(); GameMusic.playRes(context, R.raw.gz_lofi)
        onDispose { GameMusic.stop(); ToyVoice.hush() }
    }
    fun begin(again: Boolean) {
        height = 0; stars = 0; saves = rules.saves; result = null; over = false; playing = true; ChildData.put(COUNT_KEY to count)
        Sfx.play("gz_launch", 0.8f, 1.1f); if (again) scene.load(fresh(), now = true) else scene.play()
    }
    fun finish(moon: Boolean) {
        val c = scene.best; val s = scene.starCount; val old = HighScores.best(HighScores.Games.JUMP)
        val record = HighScores.record(HighScores.Games.JUMP, c); val coins = Rewards.jump(c, s); Settings.addCoins(coins)
        result = Result(c, s, record && old > 0, maxOf(old, c), coins, moon, count)
    }
    fun menu() {
        // « retour » pendant la seconde qui précède le bilan : les pièces et le record sont gagnés quand même
        if (over && result == null) finish(scene.best >= rules.goal && rules.goal > 0)
        ToyVoice.hush(); playing = false; over = false; result = null; touched = false; scene.load(fresh(), now = false)
    }
    BackHandler(enabled = over) { menu() }
    val pause = rememberGamePause(playing)
    LaunchedEffect(pause.open) { scene.held = false; if (pause.open) ToyVoice.hush() }

    // ce que les règles racontent : sons, voix, compteurs
    LaunchedEffect(scene) {
        while (true) {
            withFrameNanos { }
            while (true) {
                when (val e = scene.heard.poll() ?: break) {
                    is JumpEvent.Land -> if (e.fresh) {
                        height = e.cloud.number; popAt++
                        SoundEngine.playXylo(SCALE[(e.cloud.step - 1).coerceAtLeast(0) % SCALE.size], 420, 0.42f); ToyVoice.say(e.cloud.number.toString()); Haptics.tap(context)
                    } else Sfx.play("bt_hop", 0.40f, 0.95f + 0.1f * Math.random().toFloat())
                    is JumpEvent.Wrong -> SoundEngine.playZenPop()
                    is JumpEvent.Star -> { stars = scene.starCount; Sfx.play("vv_star", 0.55f, 1.1f) }
                    is JumpEvent.Spring -> { SoundEngine.playWhoosh(); Haptics.tap(context) }
                    is JumpEvent.Station -> { SoundEngine.playMagic(); Haptics.success(context) }
                    is JumpEvent.Caught -> { saves = e.left; Sfx.play("bt_bubble", 0.9f, 0.8f) }
                    is JumpEvent.Over -> { playing = false; over = true; if (e.moon) { SoundEngine.playMagic(); Sfx.play("vv_applause", 0.7f, 1f) } }
                }
            }
        }
    }
    LaunchedEffect(over) { if (over) { delay(if (scene.best >= rules.goal && rules.goal > 0) 2600 else 1500); if (over) finish(scene.best >= rules.goal && rules.goal > 0) } }
    LaunchedEffect(popAt) { if (popAt > 0) { pop.snapTo(1.35f); pop.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 380f)) } }

    val ready = ToyStage(renderer, Dusk, onFail = onBack) { x, _, on -> if (playing) { scene.finger = x; scene.held = on; if (on) touched = true } }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight; val tall = maxWidth < 380.dp; val unit = (minOf(maxWidth, maxHeight) / 400.dp).coerceIn(0.8f, 1.7f)
        if (!playing && !over) {
            AnimatedVisibility(ready, enter = fadeIn(), exit = fadeOut()) { Menu(land, unit, rules, count, onCount = { count = it; scene.load(fresh(), now = false); SoundEngine.playChime() }) { begin(false) } }
            BackButton(onBack = onBack, modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp))
        } else if (result == null) {
            BackButton(onBack = { if (playing) pause.show() else menu() }, modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp))
            val h = 46.dp * unit
            GlassChip(Modifier.align(if (land) Alignment.TopStart else Alignment.TopCenter).padding(top = 7.dp, start = if (land) 70.dp else 0.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }, h * 1.12f) {
                Canvas(Modifier.size(h * 0.82f, h * 0.56f)) { cloudIcon(Color(0xFF8DB4F5)) }
                QuizText("$height", maxSp = 27f * unit, color = QuizInk)
            }
            Row(Modifier.align(Alignment.TopEnd).padding(top = 10.dp, end = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val starChip: @Composable () -> Unit = { GlassChip(Modifier, h * 0.84f) { Canvas(Modifier.size(h * 0.44f)) { quizStar(center, size.minDimension * 0.46f, true) }; QuizText("$stars", maxSp = 19f * unit) } }
                val lives: @Composable () -> Unit = { if (rules.saves >= 0) GlassChip(Modifier, h * 0.84f) { for (i in 0 until rules.saves) Canvas(Modifier.size(h * 0.34f, h * 0.52f)) { balloonIcon(i < saves) } } }
                if (land || !tall && rules.saves < 0) { lives(); starChip() } else Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) { lives(); starChip() }
            }
            // un doigt qui va et vient : « montre-moi où sauter »
            if (playing && !touched) FingerHint(Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp * unit), 84.dp * unit)
        }
    }
    result?.let { r ->
        ToyEnd(stringResource(if (r.record) R.string.champion else R.string.end_well_done), r.earned, r.record, onBack = onBack, onReplay = { begin(true) }, onOpenReward = onOpenReward) { m, u -> ResultCard(r, m, u) }
    }
    GamePauseMenu(pause, Color(0xFF5A4590), onRestart = { begin(true) }, onQuit = { menu() })
}

@Composable
private fun Menu(land: Boolean, unit: Float, rules: AgeRules.Jump, count: Int, onCount: (Int) -> Unit, onPlay: () -> Unit) = Box(Modifier.fillMaxSize()) {
    val best = remember { HighScores.best(HighScores.Games.JUMP) }
    val title: @Composable (Modifier) -> Unit = { ToyTitle(stringResource(R.string.activity_jump), Color(0xFF3B2A78), 40f * unit, it) }
    val controls: @Composable () -> Unit = {
        if (best > 0) GlassChip(Modifier, 44.dp * unit) { Canvas(Modifier.size(34.dp * unit, 24.dp * unit)) { cloudIcon(Color(0xFF8DB4F5)) }; QuizText(stringResource(R.string.best, best), maxSp = 18f * unit) }
        if (rules.counts.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (c in rules.counts) {
                val on = c == count; val shape = RoundedCornerShape(16.dp)
                Box(Modifier.size(70.dp * unit, 48.dp * unit).menuGlass(16.dp).then(if (on) Modifier.background(Color(0xFFFFE08A), shape).border(3.dp, Color(0xFFFF9F2E), shape) else Modifier)
                    .selectable(on, role = Role.RadioButton) { onCount(c) }.padding(horizontal = 5.dp), contentAlignment = Alignment.Center) { QuizText("$c ${2 * c} ${3 * c}", maxSp = 17f * unit) }
            }
        }
        PlayButton(96.dp * unit, onClick = onPlay)
    }
    if (land) {
        title(Modifier.align(Alignment.CenterStart).padding(start = 24.dp).fillMaxWidth(0.32f))
        Column(Modifier.align(Alignment.CenterEnd).padding(end = 20.dp).fillMaxWidth(0.34f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) { controls() }
    } else {
        title(Modifier.align(Alignment.TopCenter).padding(top = 62.dp, start = 20.dp, end = 20.dp).fillMaxWidth())
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) { controls() }
    }
}

/** Le résultat : jusqu'à quel nuage, combien d'étoiles, et le record. */
@Composable
private fun ResultCard(r: Result, modifier: Modifier, unit: Dp) {
    val said = stringResource(R.string.jump_result, r.clouds, r.stars)
    Column(modifier.clearAndSetSemantics { contentDescription = said }.quizPaper(12, 26.dp, lift = 8.dp).padding(horizontal = 16.dp, vertical = unit * 0.22f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(unit * 0.12f)) {
        Box(Modifier.size(unit * 3.1f, unit * 1.75f), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) { if (r.moon) moonIcon() else cloudIcon(Color(0xFF9CC0F8)) }
            QuizText("${r.clouds * r.count}", maxSp = unit.value * 0.80f, color = QuizInk, modifier = Modifier.padding(top = unit * 0.18f))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Canvas(Modifier.size(unit * 0.52f)) { quizStar(center, size.minDimension * 0.45f, true) }
            QuizText("${r.stars}", maxSp = unit.value * 0.40f)
        }
        QuizText(stringResource(R.string.best, r.best), maxSp = unit.value * 0.27f, color = if (r.record) Color(0xFFD96A00) else Color(0xFF7A6E92), modifier = Modifier.fillMaxWidth())
    }
}

/** Un doigt qui glisse de gauche à droite. */
@Composable
internal fun FingerHint(modifier: Modifier, side: Dp) {
    var t by remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) { val t0 = withFrameNanos { it }; while (true) t = (withFrameNanos { it } - t0) / 1e9f }
    Canvas(modifier.widthIn(max = side * 2.6f).fillMaxWidth(0.7f).height(side)) {
        val w = size.width; val h = size.height; val x = w * (0.5f + 0.34f * kotlin.math.sin(t * 2.2f))
        drawLine(Brush.horizontalGradient(listOf(Color.Transparent, Color(0xCCFFFFFF), Color.Transparent)), Offset(0f, h * 0.24f), Offset(w, h * 0.24f), h * 0.07f, androidx.compose.ui.graphics.StrokeCap.Round)
        hand(Offset(x, h * 0.24f), h * 0.66f)
    }
}
/** Main dessinée, index pointé en [tip]. */
internal fun DrawScope.hand(tip: Offset, s: Float) {
    drawCircle(Color(0x66FFFFFF), s * 0.27f, tip)
    fun part(c: Color, g: Float) {
        val r = androidx.compose.ui.geometry.CornerRadius(s * 0.12f + g)
        drawRoundRect(c, Offset(tip.x - s * 0.11f - g, tip.y - s * 0.05f - g), Size(s * 0.22f + 2 * g, s * 0.75f + 2 * g), r)
        for (i in 1..3) drawRoundRect(c, Offset(tip.x - s * 0.11f + s * 0.19f * i - g, tip.y + s * (0.36f + 0.03f * i) - g), Size(s * 0.20f + 2 * g, s * 0.45f + 2 * g), r)
        drawRoundRect(c, Offset(tip.x - s * 0.13f - g, tip.y + s * 0.55f - g), Size(s * 0.80f + 2 * g, s * 0.52f + 2 * g), androidx.compose.ui.geometry.CornerRadius(s * 0.24f + g))
        drawLine(c, Offset(tip.x - s * 0.04f, tip.y + s * 0.85f), Offset(tip.x - s * 0.27f, tip.y + s * 0.55f), s * 0.19f + 2 * g, androidx.compose.ui.graphics.StrokeCap.Round)
    }
    part(Color(0xFF3B2A78), s * 0.045f); part(Color.White, 0f)
}
internal fun DrawScope.cloudIcon(shade: Color) {
    val w = size.width; val h = size.height
    fun puffs(c: Color, dy: Float, k: Float) { drawCircle(c, h * 0.40f * k, Offset(w * 0.5f, h * 0.42f + dy)); drawCircle(c, h * 0.29f * k, Offset(w * 0.24f, h * 0.60f + dy)); drawCircle(c, h * 0.30f * k, Offset(w * 0.76f, h * 0.58f + dy)); drawRoundRect(c, Offset(w * 0.08f, h * 0.52f + dy), Size(w * 0.84f, h * 0.38f * k), androidx.compose.ui.geometry.CornerRadius(h * 0.2f)) }
    puffs(shade, h * 0.04f, 1.06f); puffs(Color(0xFFF7FAFF), -h * 0.02f, 0.94f)
}
private fun DrawScope.moonIcon() {
    val r = size.height * 0.5f; drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF6D8), Color(0xFFF1D791)), center - Offset(r * 0.3f, r * 0.35f), r * 1.5f), r)
    for ((x, y, k) in listOf(Triple(-0.62f, -0.2f, 0.16f), Triple(0.62f, -0.36f, 0.13f), Triple(0.55f, 0.48f, 0.18f), Triple(-0.45f, 0.62f, 0.12f), Triple(-0.1f, -0.74f, 0.11f))) drawCircle(Color(0xFFE2C478), r * k, center + Offset(r * x, r * y))
}
/** Montgolfière : un rattrapage en réserve, ou déjà utilisé. */
private fun DrawScope.balloonIcon(full: Boolean) {
    val w = size.width; val h = size.height; val c = if (full) Color(0xFFFF6F91) else Color(0xFFC9C3D6); val r = w * 0.46f
    drawCircle(c, r, Offset(w / 2f, r + h * 0.02f)); drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(w * 0.12f, h * 0.44f); lineTo(w * 0.88f, h * 0.44f); lineTo(w * 0.62f, h * 0.70f); lineTo(w * 0.38f, h * 0.70f); close() }, c)
    if (full) drawOval(Color(0xFFFFE08A), Offset(w * 0.36f, h * 0.02f), Size(w * 0.28f, h * 0.62f))
    drawRoundRect(if (full) Color(0xFFB97A45) else Color(0xFFB4AEC2), Offset(w * 0.34f, h * 0.78f), Size(w * 0.32f, h * 0.20f), androidx.compose.ui.geometry.CornerRadius(w * 0.06f))
}
