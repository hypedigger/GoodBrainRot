package com.goodbrainrot.app.ui.ball

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.HighScores
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.data.ScoreEntry
import com.goodbrainrot.app.ui.EndButton
import com.goodbrainrot.app.ui.PaperTitle
import com.goodbrainrot.app.ui.QuizFont
import com.goodbrainrot.app.ui.QuizInk
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.RewardParty
import com.goodbrainrot.app.ui.RewardStrip
import com.goodbrainrot.app.ui.RunRewardParty
import com.goodbrainrot.app.ui.fx.Party
import com.goodbrainrot.app.ui.fx.partyStage
import com.goodbrainrot.app.ui.Routes
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.quizStar
import com.goodbrainrot.app.ui.shopGoals
import kotlinx.coroutines.delay
import kotlin.math.min
import kotlin.math.sin

// ===========================================================================
// « Roulacolle » — ce qui se pose sur l'image : cartes de papier et verre dépoli, comme partout dans l'appli. Les
// pictogrammes sont les objets du jeu eux-mêmes, photographiés par le moteur 3D.
// ===========================================================================

private val CARD_TINT = listOf(Color(0xFFFFE9A8), Color(0xFFD4E9FF), Color(0xFFDCCBFA))
private val DOT = listOf(Color(0xFFFF6B8B), Color(0xFFFF9A3D), Color(0xFFFFC421), Color(0xFF3FCB7C), Color(0xFF2FBDB4), Color(0xFF4A97F5), Color(0xFFA06BF0))

@Composable
internal fun BallIcon(kind: Int, icons: Map<Int, ImageBitmap>, want: (Int) -> Unit, modifier: Modifier, shadow: Boolean = false) {
    LaunchedEffect(kind) { want(kind) }
    val b = icons[kind]
    if (b != null) Image(b, null, modifier, alpha = if (shadow) 0.34f else 1f, colorFilter = if (shadow) ColorFilter.tint(QuizInk) else null) else Spacer(modifier)
}

// ------------------------------------------------------------------ choix de la ville
@Composable
internal fun BallMenu(race: Boolean, onMode: (Boolean) -> Unit, icons: Map<Int, ImageBitmap>, want: (Int) -> Unit, onPlay: (Int) -> Unit) {
    val finals = remember { listOf("tower", "bigfir", "wheel").map { BallKinds[it].index } }
    TownMenu(stringResource(R.string.activity_ball), List(3) { TownChoice(stringResource(TOWN_NAMES[it]), HighScores.Games.BALL + TOWN_KEYS[it], finals[it], CARD_TINT[it]) }, race, onMode, { miniBall(0) }, icons, want, onPlay)
}
/** Un lieu à choisir : son nom, la clé de son record, son monument. */
internal class TownChoice(val name: String, val key: String, val art: Int, val tint: Color)

/** Le choix du mode ([race] : la course de deux minutes), en une touche, puis celui du lieu. [emblem] : le dessin du mode tranquille. */
@Composable
internal fun TownMenu(title: String, towns: List<TownChoice>, race: Boolean, onMode: (Boolean) -> Unit, emblem: DrawScope.() -> Unit, icons: Map<Int, ImageBitmap>, want: (Int) -> Unit, onPlay: (Int) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight; val big = minOf(maxWidth, maxHeight) >= 560.dp
        val row = (maxHeight * 0.125f).coerceIn(74.dp, 140.dp)
        if (land) PaperTitle(title, Modifier.align(Alignment.TopStart).padding(start = 62.dp, top = 2.dp).width(maxWidth * 0.44f).height(if (big) 104.dp else 60.dp))
        else PaperTitle(title, Modifier.align(Alignment.TopCenter).padding(horizontal = 62.dp).padding(top = 6.dp).fillMaxWidth().height(if (big) 116.dp else 76.dp))
        val cards = (maxHeight * 0.36f).coerceIn(104.dp, 190.dp)
        if (land) Column(Modifier.align(Alignment.BottomCenter).padding(horizontal = 16.dp, vertical = 12.dp).widthIn(max = 900.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ModeSwitch(race, onMode, emblem, big, Modifier.widthIn(max = if (big) 520.dp else 400.dp))
            Row(Modifier.fillMaxWidth().height(cards), horizontalArrangement = Arrangement.spacedBy(12.dp)) { for (i in 0..2) TownCard(i, towns[i], race, big, icons, want, Modifier.weight(1f).fillMaxHeight()) { onPlay(i) } }
        } else Column(Modifier.align(Alignment.BottomCenter).padding(horizontal = 18.dp, vertical = 16.dp).widthIn(max = 620.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(11.dp)) {
            ModeSwitch(race, onMode, emblem, big, Modifier)
            for (i in 0..2) TownCard(i, towns[i], race, big, icons, want, Modifier.fillMaxWidth().height(row)) { onPlay(i) }
        }
    }
}

/** Deux touches côte à côte : à son rythme, ou deux minutes. */
@Composable
private fun ModeSwitch(race: Boolean, onMode: (Boolean) -> Unit, emblem: DrawScope.() -> Unit, big: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    Row(modifier.fillMaxWidth().height(if (big) 72.dp else 54.dp).menuGlass(if (big) 28.dp else 22.dp).padding(5.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        for (m in listOf(false, true)) {
            val on = m == race; val name = stringResource(if (m) R.string.ball_mode_race else R.string.ball_mode_calm); val k by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 420f), label = "mode")
            Row(
                Modifier.weight(if (m) 1f else 1.22f).fillMaxHeight().clip(RoundedCornerShape(if (big) 23.dp else 17.dp)).background(Color(0xFFFFFBEC).copy(alpha = k.coerceIn(0f, 1f)))
                    .selectable(on, remember { MutableInteractionSource() }, null, role = Role.RadioButton) { if (!on) { Haptics.tap(context); SoundEngine.playVvUiToggle(); onMode(m) } }.padding(horizontal = 9.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
            ) {
                Canvas(Modifier.size(if (big) 42.dp else 32.dp).graphicsLayer { val g = 0.86f + 0.14f * k; scaleX = g; scaleY = g }) { if (m) watch(0.68f) else emblem() }
                QuizText(name, maxSp = if (big) 26f else 16f, minSp = 9f, modifier = Modifier.weight(1f, fill = false))
            }
        }
    }
}

/** Un chronomètre ; [k] : la part de temps qui reste. */
private fun DrawScope.watch(k: Float, hot: Boolean = false) {
    val r = size.minDimension * 0.40f; val c = Offset(center.x, center.y + r * 0.16f); val ink = QuizInk
    drawLine(ink, Offset(c.x, c.y - r * 1.30f), Offset(c.x, c.y - r), r * 0.34f, StrokeCap.Round); drawCircle(ink, r, c); drawCircle(Color(0xFFFFFDF6), r * 0.78f, c)
    drawArc(if (hot) Color(0xFFF0512F) else Color(0xFFFFA53A), -90f, 360f * k.coerceIn(0f, 1f), true, Offset(c.x - r * 0.62f, c.y - r * 0.62f), Size(r * 1.24f, r * 1.24f))
}

@Composable
private fun TownCard(i: Int, town: TownChoice, race: Boolean, big: Boolean, icons: Map<Int, ImageBitmap>, want: (Int) -> Unit, modifier: Modifier, onClick: () -> Unit) {
    val context = LocalContext.current; val name = town.name
    @Suppress("UNUSED_EXPRESSION") HighScores.version.value
    val best = remember(HighScores.version.value, race) { HighScores.best(ToyScore.key(town.key, race)) }
    val touch = remember { MutableInteractionSource() }; val pressed by touch.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.94f else 1f, spring(dampingRatio = 0.42f, stiffness = 520f), label = "press")
    val pop = remember { Animatable(0f) }; LaunchedEffect(Unit) { delay(120L + 90L * i); pop.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 260f)) }
    Row(
        modifier.graphicsLayer { val s = press * (0.6f + 0.4f * pop.value); scaleX = s; scaleY = s; alpha = pop.value.coerceIn(0f, 1f) }
            .quizPaper(41 + i * 6, 26.dp, color = town.tint, lift = 6.dp)
            .clickable(touch, null, role = Role.Button, onClickLabel = name) { Haptics.tap(context); SoundEngine.playUi(); onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BoxWithConstraints(Modifier.weight(0.34f).fillMaxHeight(), contentAlignment = Alignment.Center) { BallIcon(town.art, icons, want, Modifier.size(minOf(maxWidth, maxHeight))) }
        Column(Modifier.weight(0.66f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            QuizText(name, maxSp = if (big) 36f else 24f, minSp = 11f, maxLines = 2, modifier = Modifier.weight(1f, fill = false))
            if (best > 0) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Canvas(Modifier.size(17.dp)) { quizStar(center, size.minDimension * 0.44f, true) }; QuizText(stringResource(R.string.ball_best, best), maxSp = if (big) 22f else 16f, weight = FontWeight.Bold, modifier = Modifier.weight(1f, fill = false)) }
        }
    }
}

// ------------------------------------------------------------------ pendant la partie
@Composable
internal fun BallHudLayer(hud: BallHud, stage: BallStage, town: Int, icons: Map<Int, ImageBitmap>, want: (Int) -> Unit) {
    val steps = remember(town) { stepsOf(town) }
    TownHudLayer(hud, steps, BallKinds, icons, want, { miniBall(town) }) { Offset(stage.ballSX, stage.ballSY) }
}
/** Les repères d'une partie ; [emblem] : le petit dessin près du compte ; [at] : où poser le doigt (pixels). */
@Composable
internal fun TownHudLayer(hud: BallHud, steps: List<Int>, book: KindBook, icons: Map<Int, ImageBitmap>, want: (Int) -> Unit, emblem: DrawScope.() -> Unit, at: () -> Offset) {
    // la fête commence : les repères s'effacent
    val shown by animateFloatAsState(if (hud.over) 0f else 1f, tween(350), label = "hud")
    if (shown > 0.01f) BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { alpha = shown }) {
        val land = maxWidth > maxHeight; val u = (minOf(maxWidth, maxHeight) / 384.dp).coerceIn(0.86f, 1.6f)
        Column(Modifier.align(Alignment.TopCenter).padding(start = 60.dp, end = 12.dp, top = 9.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Ladder(hud, steps, icons, want, Modifier.widthIn(max = 420.dp * u).fillMaxWidth().height(43.dp * u))
            if (!land) { QuestCard(hud, book, icons, want, u); RaceClock(hud, u) }
        }
        if (land) Column(Modifier.align(Alignment.CenterStart).padding(start = 12.dp, top = 40.dp).widthIn(max = maxOf(maxWidth * 0.34f, 240.dp * u)), verticalArrangement = Arrangement.spacedBy(8.dp)) { QuestCard(hud, book, icons, want, u) }
        if (land) Box(Modifier.align(Alignment.TopEnd).padding(end = 14.dp, top = 14.dp + 43.dp * u)) { RaceClock(hud, u) }
        LastSeconds(hud, u, if (land) Modifier.align(Alignment.CenterStart).padding(start = 34.dp * u) else Modifier.align(Alignment.TopCenter).padding(top = 104.dp * u))      // (couché : à gauche, jamais sur la boule)
        GrowBadge(hud, icons, want, u, Modifier.align(Alignment.TopCenter).padding(top = if (land) 52.dp else 118.dp))
        // le score, et une étoile pour chacune des trois trouvailles
        val hop = remember { Animatable(1f) }; LaunchedEffect(hud.points) { if (hud.points > 0) { hop.snapTo(1.14f); hop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 500f)) } }
        Row(Modifier.align(Alignment.BottomStart).padding(14.dp).menuGlass(18.dp).padding(horizontal = 11.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Canvas(Modifier.size(25.dp * u).graphicsLayer { scaleX = hop.value; scaleY = hop.value }) { emblem() }
            Text("${hud.points}", fontSize = (22f * u).sp, lineHeight = (25f * u).sp, fontWeight = FontWeight.Black, fontFamily = QuizFont, color = QuizInk, maxLines = 1)      // (jamais remesuré : il change trop vite)
            Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) { for (i in 0..2) RareStar(i < hud.rares, 20.dp * u) }
        }
    }
    if (hud.hand && !hud.over) Hand(at)
}

internal fun stepsOf(town: Int): List<Int> = (when (town) { 0 -> listOf("apple", "hen", "sheep", "car", "tree", "house", "tower"); 1 -> listOf("bauble", "penguin", "reindeer", "sled", "fir", "chalet", "bigfir"); else -> listOf("popcorn", "gift", "balloons", "clown", "car", "tent", "wheel") }).map { BallKinds[it].index }

@Composable
private fun RareStar(on: Boolean, side: Dp) {
    val pop by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.36f, stiffness = 260f), label = "rare")
    Canvas(Modifier.size(side)) { val r = size.minDimension * 0.42f; quizStar(center, r * 0.86f, false); if (pop > 0.01f) quizStar(center, r * pop, true) }
}

/** La course : le temps qui reste, et les points multipliés tant que les prises s'enchaînent. */
@Composable
private fun RaceClock(hud: BallHud, u: Float) {
    if (!hud.race) return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        val pop = remember { Animatable(1f) }; LaunchedEffect(hud.times) { if (hud.times > 1) { pop.snapTo(1.4f); pop.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 340f)) } }
        if (hud.times > 1) Box(Modifier.size(46.dp * u).graphicsLayer { scaleX = pop.value; scaleY = pop.value }, contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f - 2.5.dp.toPx(); val sw = 4.5.dp.toPx(); val b = Offset(center.x - r, center.y - r)
                drawCircle(TIMES[(hud.times - 2).coerceIn(0, 3)], r); drawCircle(Color(0x33FFFFFF), r, style = Stroke(sw)); drawArc(Color.White, -90f, 360f * hud.hold, false, b, Size(2 * r, 2 * r), style = Stroke(sw, cap = StrokeCap.Round))
            }
            Text("×${hud.times}", fontSize = (19f * u).sp, lineHeight = (21f * u).sp, fontWeight = FontWeight.Black, fontFamily = QuizFont, color = Color.White, maxLines = 1)
        }
        Row(Modifier.menuGlass(18.dp).padding(start = 8.dp, end = 12.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Canvas(Modifier.size(30.dp * u)) { watch(hud.clock / ToyScore.RACE_T, hud.last) }
            Text("%d:%02d".format(hud.clock / 60, hud.clock % 60), Modifier.widthIn(min = 44.dp * u), fontSize = (23f * u).sp, lineHeight = (26f * u).sp, fontWeight = FontWeight.Black, fontFamily = QuizFont, color = if (hud.last) Color(0xFFC8371B) else QuizInk, maxLines = 1)
        }
    }
}
private val TIMES = listOf(Color(0xFF2F9BC4), Color(0xFF35A062), Color(0xFFE08A1E), Color(0xFFD9472F))

/** Les dix dernières secondes, en grand : tout compte double. */
@Composable
private fun LastSeconds(hud: BallHud, u: Float, modifier: Modifier) {
    if (!hud.last || hud.clock <= 0) return
    val beat = remember(hud.clock) { Animatable(1.45f) }; LaunchedEffect(hud.clock) { beat.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 260f)) }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.graphicsLayer { scaleX = beat.value; scaleY = beat.value }) {
            Text("${hud.clock}", fontSize = (74f * u).sp, lineHeight = (80f * u).sp, fontWeight = FontWeight.Black, fontFamily = QuizFont, maxLines = 1, color = Color(0xFF7A2412), style = TextStyle(drawStyle = Stroke(with(LocalDensity.current) { 9.dp.toPx() } * u, join = StrokeJoin.Round)))
            Text("${hud.clock}", fontSize = (74f * u).sp, lineHeight = (80f * u).sp, fontWeight = FontWeight.Black, fontFamily = QuizFont, maxLines = 1, color = Color(0xFFFFE9B0))
        }
        Box(Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFD9472F)).padding(horizontal = 14.dp, vertical = 2.dp)) { Text("×2", fontSize = (22f * u).sp, lineHeight = (25f * u).sp, fontWeight = FontWeight.Black, fontFamily = QuizFont, color = Color.White) }
    }
}

/** L'échelle des tailles, du plus petit au plus grand : ce qui est gagné, ce qui vient (un anneau se remplit), ce qui attend. */
@Composable
private fun Ladder(hud: BallHud, steps: List<Int>, icons: Map<Int, ImageBitmap>, want: (Int) -> Unit, modifier: Modifier) {
    Row(modifier.menuGlass(22.dp).padding(horizontal = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        for ((i, k) in steps.withIndex()) {
            val next = i == hud.step
            Box(Modifier.weight(if (next) 1.35f else 1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                val size by animateFloatAsState(if (next) 0.76f else if (i < hud.step) 0.66f else 0.56f, spring(dampingRatio = 0.45f, stiffness = 300f), label = "step")
                if (next) Canvas(Modifier.fillMaxSize().padding(2.dp)) {
                    val r = this.size.minDimension / 2f - 2.dp.toPx(); val b = Offset(center.x - r, center.y - r); val sw = 4.dp.toPx()
                    drawCircle(Color.White.copy(alpha = 0.75f), r); drawCircle(Color(0x223D3550), r, style = Stroke(sw)); drawArc(Color(0xFF35B56A), -90f, 360f * hud.toNext, false, b, Size(2 * r, 2 * r), style = Stroke(sw, cap = StrokeCap.Round))
                }
                BallIcon(k, icons, want, Modifier.fillMaxHeight(size), shadow = i > hud.step)
            }
        }
    }
}

/** Le défi du moment : l'objet cherché, et une case par exemplaire, qu'on compte ensemble. */
@Composable
private fun QuestCard(hud: BallHud, book: KindBook, icons: Map<Int, ImageBitmap>, want: (Int) -> Unit, u: Float) {
    val k = hud.quest; if (k < 0) return
    val pop = remember(k, hud.questN) { Animatable(0f) }; LaunchedEffect(k, hud.questN) { pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 300f)) }
    val label = BallWords.of(LocalContext.current, k, book)
    Row(
        Modifier.graphicsLayer { val s = pop.value; scaleX = s; scaleY = s; alpha = s.coerceIn(0f, 1f) }.quizPaper(27, 20.dp, lift = 4.dp).padding(horizontal = 10.dp, vertical = 4.dp).clearAndSetSemantics { contentDescription = "$label ${hud.questHave}/${hud.questN}" },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        BallIcon(k, icons, want, Modifier.size(46.dp * u))
        val rows = if (hud.questN > 5) 2 else 1; val per = (hud.questN + rows - 1) / rows
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { for (r in 0 until rows) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { for (i in r * per until min(hud.questN, (r + 1) * per)) CountDot(i, i < hud.questHave, (if (rows == 2) 23.dp else 29.dp) * u) } }
    }
}

@Composable
private fun CountDot(i: Int, on: Boolean, side: Dp) {
    val pop by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.38f, stiffness = 380f), label = "dot")
    Box(Modifier.size(side), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) { val r = size.minDimension / 2f; drawCircle(Color(0xFFE9E2EF), r * 0.9f); if (pop > 0.01f) { drawCircle(DOT[i % DOT.size], r * pop); drawArc(Color.White.copy(alpha = 0.6f), 200f, 70f, false, Offset(center.x - r * 0.68f, center.y - r * 0.68f), Size(r * 1.36f, r * 1.36f), style = Stroke(r * 0.13f, cap = StrokeCap.Round)) } }
        QuizText("${i + 1}", maxSp = side.value * 0.52f, minSp = 7f, color = if (on) Color.White else Color(0xFFB3A8C2))
    }
}

/** Le grand moment : ce que la boule vient d'atteindre surgit au milieu, dans ses rayons, puis file prendre sa place en haut. */
@Composable
private fun GrowBadge(hud: BallHud, icons: Map<Int, ImageBitmap>, want: (Int) -> Unit, u: Float, modifier: Modifier) {
    val k = hud.badge; if (k < 0 || hud.last && hud.gain == 0) return
    val a = remember(hud.badgeToken) { Animatable(0f) }; val go = remember(hud.badgeToken) { Animatable(0f) }
    LaunchedEffect(hud.badgeToken) { a.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 260f)); delay(if (hud.gain > 0) 900 else 450); go.animateTo(1f, tween(380)) }
    if (go.value >= 1f) return
    Box(modifier.size(170.dp * u).graphicsLayer { val s = a.value * (1f - 0.75f * go.value); scaleX = s; scaleY = s; translationY = -size.height * 0.95f * go.value; alpha = (1.6f - 1.6f * go.value).coerceIn(0f, 1f) }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            drawCircle(Brush.radialGradient(listOf(Color(0xE6FFF6C9), Color(0x99FFE07A), Color(0x00FFE07A)), center, r), r)
            rotate(a.value * 70f) { for (i in 0 until 12) rotate(i * 30f) { drawLine(Color(0xCCFFFFFF), Offset(center.x, center.y - r * 0.56f), Offset(center.x, center.y - r * (if (i % 2 == 0) 0.92f else 0.76f)), r * 0.07f, StrokeCap.Round) } }
        }
        BallIcon(k, icons, want, Modifier.size(96.dp * u))
        if (hud.gain > 0) Box(Modifier.align(Alignment.BottomCenter).clip(RoundedCornerShape(50)).background(Color(0xFFFFF0B8)).padding(horizontal = 13.dp, vertical = 2.dp)) { Text("+${hud.gain}", fontSize = (26f * u).sp, lineHeight = (30f * u).sp, fontWeight = FontWeight.Black, fontFamily = QuizFont, color = Color(0xFF9A5A00)) }
    }
}

private fun DrawScope.miniBall(town: Int) {
    val m = arrayOf(Color(0xFFFF5A4F) to Color(0xFFFFA25C), Color(0xFF3E9BF0) to Color(0xFFF3FAFF), Color(0xFF7A5CFF) to Color(0xFF35D6E8))[town]; val r = size.minDimension / 2f
    drawCircle(Brush.radialGradient(listOf(m.second, m.first), Offset(center.x - r * 0.35f, center.y - r * 0.4f), r * 1.5f), r); drawArc(Color.White.copy(alpha = 0.85f), 200f, 60f, false, Offset(r * 0.3f, r * 0.3f), Size(r * 1.4f, r * 1.4f), style = Stroke(r * 0.15f, cap = StrokeCap.Round))
}

/** Une main montre le geste : poser le doigt près de la boule et l'emmener devant. */
@Composable
private fun Hand(at: () -> Offset) {
    val t = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { val t0 = withFrameNanos { it }; while (true) withFrameNanos { t.floatValue = (it - t0) / 1e9f } }
    Canvas(Modifier.fillMaxSize()) {
        val k = (t.floatValue % 2.1f) / 2.1f; val e = FastOutSlowInEasing.transform((k / 0.65f).coerceIn(0f, 1f)); val a = (if (k > 0.8f) (1f - k) / 0.2f else (k / 0.1f)).coerceIn(0f, 1f); val u = size.minDimension
        val from = at().let { Offset(it.x.coerceIn(0f, size.width), it.y.coerceIn(0f, size.height)) }; val to = Offset(from.x + u * 0.05f, from.y - u * 0.36f); val p = Offset(from.x + (to.x - from.x) * e, from.y + (to.y - from.y) * e)
        drawLine(Color.White.copy(alpha = 0.55f * a), from, p, u * 0.028f, StrokeCap.Round); drawCircle(Color.White.copy(alpha = 0.35f * a), u * (0.055f + 0.012f * sin(t.floatValue * 9f)), p)
        finger(p, u * 0.15f, a)
    }
}
internal fun DrawScope.finger(tip: Offset, s: Float, a: Float) = rotate(-18f, tip) {
    val ink = QuizInk.copy(alpha = a); val skin = Color.White.copy(alpha = a); val w = s * 0.075f
    fun part(x: Float, y: Float, ww: Float, h: Float) { val o = Offset(tip.x + x * s, tip.y + y * s); val z = Size(ww * s, h * s); val c = CornerRadius(min(ww, h) * s / 2f); drawRoundRect(ink, o - Offset(w, w), Size(z.width + 2 * w, z.height + 2 * w), CornerRadius(c.x + w)); }
    fun fill(x: Float, y: Float, ww: Float, h: Float) = drawRoundRect(skin, Offset(tip.x + x * s, tip.y + y * s), Size(ww * s, h * s), CornerRadius(min(ww, h) * s / 2f))
    val parts = listOf(floatArrayOf(-0.13f, 0f, 0.26f, 0.95f), floatArrayOf(0.13f, 0.50f, 0.24f, 0.6f), floatArrayOf(0.36f, 0.56f, 0.23f, 0.6f), floatArrayOf(-0.40f, 0.62f, 0.32f, 0.42f), floatArrayOf(-0.20f, 0.72f, 0.80f, 0.62f))
    for (p in parts) part(p[0], p[1], p[2], p[3]); for (p in parts) fill(p[0], p[1], p[2], p[3])
}

// ------------------------------------------------------------------ la fin
@Composable
internal fun BallEnd(r: BallResult, icons: Map<Int, ImageBitmap>, want: (Int) -> Unit, onReplay: () -> Unit, onTowns: () -> Unit, onOpenReward: (String) -> Unit) {
    val title = stringResource(when (r.finale) { BallFinale.PLANET -> R.string.ball_end_planet; BallFinale.SNOWMAN -> R.string.ball_end_snowman; BallFinale.FIREWORKS -> R.string.ball_end_fireworks })
    TownEnd(title, stringResource(R.string.ball_towns), r.tally, icons, want, onReplay, onTowns, onOpenReward)
}
/** Une partie finie : son score, ses trouvailles (objet, ramassé ou non), le tableau du lieu et du mode, et son rang ([rank], -1 : hors du tableau). */
internal class TownTally(val score: Int, val earned: Int, val record: Boolean, val rares: List<Pair<Int, Boolean>>, val board: List<ScoreEntry>, val rank: Int)

@Composable
internal fun TownEnd(title: String, towns: String, r: TownTally, icons: Map<Int, ImageBitmap>, want: (Int) -> Unit, onReplay: () -> Unit, onTowns: () -> Unit, onOpenReward: (String) -> Unit) {
    val goal = remember { Settings.coins.intValue.let { now -> Rewards.justWithinReach(shopGoals(), now - r.earned, now) } }
    // (on regarde d'abord ce que la boule est devenue, puis le coffre s'ouvre)
    val party = remember(r) { RewardParty(r.earned, goal, emptyList(), if (r.record) Party.BIG else Party.MEDIUM) }
    RunRewardParty(party, 2100L)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight; val unit = (72.dp * (minOf(maxWidth, maxHeight) / 400.dp)).coerceIn(56.dp, 104.dp)
        val lines = if (maxHeight > (if (land) 560.dp else 700.dp)) 5 else 3
        val rise = remember { Animatable(0f) }; LaunchedEffect(Unit) { delay(450); rise.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = 200f)) }
        val card: @Composable (Modifier) -> Unit = { m ->
            Column(m.graphicsLayer { translationY = (1f - rise.value) * size.height * 0.6f; alpha = rise.value.coerceIn(0f, 1f) }, verticalArrangement = Arrangement.spacedBy(if (land) 7.dp else 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Ranking(r, icons, want, unit, lines)
                RewardStrip(party, modifier = Modifier.fillMaxWidth(), height = (unit * 0.82f).coerceIn(50.dp, 80.dp), onGoal = { onOpenReward(it.route) }, onAlbum = { onOpenReward(Routes.album()) })
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    EndButton(towns, primary = false, appearAt = 1100L, modifier = Modifier.weight(0.46f).height(unit * 0.84f), onClick = onTowns)
                    EndButton(stringResource(R.string.replay), primary = true, appearAt = 950L, modifier = Modifier.weight(0.54f).height(unit * 0.92f), onClick = onReplay)
                }
            }
        }
        if (land) {
            val wide = minOf(maxWidth * 0.53f, 600.dp)
            Spacer(Modifier.align(Alignment.BottomStart).width(maxWidth - wide - 22.dp).height(maxHeight - unit * 0.95f - 8.dp).partyStage())
            PaperTitle(title, Modifier.align(Alignment.TopStart).padding(start = 60.dp, top = 4.dp).width(maxWidth * 0.40f).height(unit * 0.95f))
            card(Modifier.align(Alignment.CenterEnd).padding(end = 14.dp, top = 6.dp, bottom = 6.dp).width(wide))
        } else {
            Column(Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, top = 50.dp, bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                PaperTitle(title, Modifier.fillMaxWidth().height(unit * 1.05f))
                Spacer(Modifier.weight(1f).fillMaxWidth().partyStage())
                card(Modifier.widthIn(max = 640.dp).fillMaxWidth())
            }
        }
    }
}

/** Le score, les trois trouvailles, et le tableau daté : on voit tout de suite où la partie s'est placée. */
@Composable
private fun Ranking(r: TownTally, icons: Map<Int, ImageBitmap>, want: (Int) -> Unit, unit: Dp, lines: Int) {
    val k = unit / 72.dp
    Column(Modifier.fillMaxWidth().quizPaper(33, 26.dp, color = Color(0xF7FFFDF6), lift = 6.dp).padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp * k)) {
        val shown = remember { mutableFloatStateOf(0f) }
        LaunchedEffect(Unit) { delay(700); val t0 = withFrameNanos { it }; var last = 0; while (shown.floatValue < 1f) { withFrameNanos { shown.floatValue = ((it - t0) / 1.1e9f).coerceIn(0f, 1f) }; val n = (shown.floatValue * 9).toInt(); if (n != last) { last = n; SoundEngine.playTick() } } }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text("${(r.score * shown.floatValue).toInt()}", fontSize = (34f * k).sp, lineHeight = (37f * k).sp, fontWeight = FontWeight.Black, fontFamily = QuizFont, color = QuizInk, maxLines = 1)
                if (r.record) Row(Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFFFF0B8)).padding(horizontal = 9.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) { Canvas(Modifier.size(17.dp)) { quizStar(center, size.minDimension * 0.44f, true) }; QuizText(stringResource(R.string.ball_new_best), maxSp = 14f, color = Color(0xFF9A5A00)) }
            }
            for ((kind, got) in r.rares) Box(Modifier.size(unit * 0.76f)) { BallIcon(kind, icons, want, Modifier.fillMaxSize().padding(3.dp), shadow = !got); Canvas(Modifier.size(20.dp * k).align(Alignment.BottomEnd)) { quizStar(center, size.minDimension * 0.42f, got) } }
        }
        // le tableau ; une partie plus loin dans la liste prend la dernière ligne
        val rows = r.board.indices.take(lines).toMutableList(); if (r.rank >= lines) rows[lines - 1] = r.rank
        for (i in rows) {
            val e = r.board[i]; val mine = i == r.rank
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(if (mine) Color(0xFFFFE08A) else Color(0x0F3D3550)).padding(start = 4.dp, end = 12.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Box(Modifier.size(21.dp * k), contentAlignment = Alignment.Center) { Canvas(Modifier.fillMaxSize()) { drawCircle(MEDAL.getOrElse(i) { Color(0xFFD9D2E2) }) }; Text("${i + 1}", fontSize = (13f * k).sp, lineHeight = (15f * k).sp, fontWeight = FontWeight.Black, fontFamily = QuizFont, color = if (i < 3) Color.White else QuizInk) }
                Text(e.name, Modifier.weight(1f), fontSize = (14f * k).sp, lineHeight = (17f * k).sp, fontWeight = FontWeight.Medium, fontFamily = QuizFont, color = QuizInk.copy(alpha = 0.78f), maxLines = 1)
                Text("${e.score}", fontSize = (17f * k).sp, lineHeight = (20f * k).sp, fontWeight = FontWeight.Black, fontFamily = QuizFont, color = QuizInk, maxLines = 1)
            }
        }
    }
}
private val MEDAL = listOf(Color(0xFFE5A21A), Color(0xFF8E9BAA), Color(0xFFB9763F))
