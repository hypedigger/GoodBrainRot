package com.goodbrainrot.app.ui.words

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import com.goodbrainrot.app.ui.EndButton
import com.goodbrainrot.app.ui.EndIcon
import com.goodbrainrot.app.ui.PaperTitle
import com.goodbrainrot.app.ui.QuizFont
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.RewardParty
import com.goodbrainrot.app.ui.RewardStrip
import com.goodbrainrot.app.ui.Routes
import com.goodbrainrot.app.ui.RunRewardParty
import com.goodbrainrot.app.ui.fx.Party
import com.goodbrainrot.app.ui.fx.partyStage
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.quizStar
import com.goodbrainrot.app.ui.shopGoals
import kotlinx.coroutines.delay
import kotlin.math.min

// ===========================================================================
// Le jeu des mots — ce qui se pose sur l'image : départ, score, envie, mot en cours, fin.
// ===========================================================================
internal val WordsInk = Color(0xFF3A1D10); private val Cream = Color(0xF5FFF3DC); private val Sub = Color(0xFF9A6338); private val Hot = Color(0xFFC8551F)

/** Ce que l'écran montre pendant la partie. */
internal class WordsHud {
    var score by mutableIntStateOf(0); var level by mutableIntStateOf(1); var share by mutableFloatStateOf(0f); var wish by mutableStateOf(""); var belly by mutableFloatStateOf(1f); var hungry by mutableStateOf(false)
    /** Le mot en cours, ce qu'il rapporte (0 : ce n'est pas un mot). */
    var word by mutableStateOf(""); var worth by mutableIntStateOf(0); var craved by mutableStateOf(false)
    /** Ce que BrainRot vient d'avaler, et combien de fois : pour l'afficher au-dessus de la plaque. */
    var gain by mutableIntStateOf(0); var gains by mutableIntStateOf(0); var batch by mutableIntStateOf(0); /** Le mot le plus long de la fournée finie. */ var batchWord by mutableStateOf(""); var fresh by mutableStateOf(true)
}
internal class WordsResult(val score: Int, val earned: Int, val record: Boolean, val best: Int)

@Composable private fun Label(text: String, size: Float, modifier: Modifier = Modifier, color: Color = WordsInk, shadow: Boolean = false) =
    Text(text, modifier, color = color, fontSize = size.sp, lineHeight = (size * 1.12f).sp, fontWeight = FontWeight.Black, fontFamily = QuizFont, maxLines = 1, softWrap = false, style = if (shadow) TextStyle(shadow = Shadow(Color(0xD0200C04), Offset(0f, 3f), 12f)) else TextStyle.Default)

@Composable private fun counted(goal: Int): Int {
    val shown = remember { mutableIntStateOf(goal) }
    LaunchedEffect(goal) { if (goal < shown.intValue) shown.intValue = goal; while (shown.intValue < goal) { withFrameNanos { }; shown.intValue = min(goal, shown.intValue + 1 + (goal - shown.intValue) / 8) } }
    return shown.intValue
}

// ------------------------------------------------------------------ pendant la partie
@Composable
internal fun WordsHudLayer(l: WordsLayout, hud: WordsHud, onHint: () -> Unit, onShake: () -> Unit, onEat: () -> Unit) {
    val dens = LocalDensity.current; val u = l.u; fun dp(px: Float): Dp = with(dens) { px.toDp() }
    Box(Modifier.fillMaxSize()) {
        // en haut : le score, la fournée et son avancement ; la place du bouton retour reste libre
        Row(Modifier.offset(dp(l.l) + 64.dp, dp(l.t) + 8.dp).width(dp(l.head)).height((46f * u).dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val shown = "${counted(hud.score)}"; Label(shown, 29f * u * min(1f, 4.4f / shown.length), color = Color(0xFFFFF6E4), shadow = true)
            Column(Modifier.weight(1f).widthIn(max = 260.dp * u), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                val batch = stringResource(R.string.words_batch, hud.level); Label(batch, 14f * u * min(1f, 9f / batch.length), color = Color(0xFFFFE9C4), shadow = true)
                val k by animateFloatAsState(hud.share.coerceIn(0f, 1f), tween(700), label = "batch"); Gauge(k, Color(0xFFFFD97A), Color(0xFFF0A02A), 9.dp * u)
            }
            if (hud.hungry) Column(Modifier.width(l.belly.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) { Canvas(Modifier.size(19.dp * u)) { bowl() }; Gauge(hud.belly, if (hud.belly < 0.3f) Color(0xFFFF8A5C) else Color(0xFFFFB38A), if (hud.belly < 0.3f) Color(0xFFD23A1E) else Color(0xFFD9743A), 9.dp * u) }
        }
        Wish(l, hud)
        Foot(l, hud, onHint, onShake, onEat)
        Gain(l, hud)
    }
}
@Composable private fun Gauge(k: Float, a: Color, b: Color, h: Dp) = Canvas(Modifier.fillMaxWidth().height(h)) {
    val r = CornerRadius(size.height / 2); drawRoundRect(Color(0x99301206), cornerRadius = r); val w = size.height + (size.width - size.height) * k.coerceIn(0f, 1f)
    if (k > 0.004f) drawRoundRect(Brush.verticalGradient(listOf(a, b)), Offset(1.5f, 1.5f), Size(w - 3f, size.height - 3f), r)
}
/** Un bol : le ventre de BrainRot. */
private fun DrawScope.bowl() { val w = size.width; val h = size.height; drawArc(Color(0xFFFFE9C4), 0f, 180f, true, Offset(w * 0.06f, -h * 0.02f), Size(w * 0.88f, h * 0.98f)); drawLine(Color(0xFFFFE9C4), Offset(0f, h * 0.44f), Offset(w, h * 0.44f), h * 0.11f, StrokeCap.Round); drawLine(Color(0xFFFFE9C4), Offset(w * 0.32f, h * 0.96f), Offset(w * 0.68f, h * 0.96f), h * 0.10f, StrokeCap.Round); for (i in 0..1) drawLine(Color(0xAAFFE9C4), Offset(w * (0.38f + 0.24f * i), h * 0.26f), Offset(w * (0.42f + 0.24f * i), h * 0.06f), h * 0.08f, StrokeCap.Round) }

/** Ce dont BrainRot a envie, dans une bulle qui pointe vers sa bouche. */
@Composable private fun Wish(l: WordsLayout, hud: WordsHud) {
    if (hud.wish.isEmpty()) return
    val dens = LocalDensity.current; val u = l.u; val left = l.l + 12f * l.d; val right = l.hero.cx - l.hero.h * 0.36f; val w = (right - left).coerceAtLeast(110f * l.d); val y = l.hero.y + l.hero.h * (if (l.wide) 0.16f else 0.10f)
    val pop = remember { Animatable(1f) }; LaunchedEffect(hud.wish) { pop.snapTo(0.6f); pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 320f)) }
    Column(with(dens) { Modifier.offset(left.toDp(), y.toDp()).width(w.toDp()) }.graphicsLayer { scaleX = pop.value; scaleY = pop.value }.shadow(5.dp, Speech(9f * l.d), clip = false).background(Cream, Speech(9f * l.d)).padding(start = 10.dp, end = 19.dp, top = 5.dp, bottom = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        QuizText(stringResource(R.string.words_wish), maxSp = 13f * u, minSp = 8f, maxLines = if (w < 150f * u * l.d) 2 else 1, weight = FontWeight.Bold, color = Sub)
        QuizText(hud.wish.uppercase(), maxSp = 25f * u, minSp = 11f)
    }
}
private class Speech(val tip: Float) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(size: Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density): androidx.compose.ui.graphics.Outline {
        val w = size.width - tip; val h = size.height; val r = min(h * 0.32f, w * 0.2f); val m = h * 0.56f
        return androidx.compose.ui.graphics.Outline.Generic(Path().apply { moveTo(r, 0f); lineTo(w - r, 0f); quadraticBezierTo(w, 0f, w, r); lineTo(w, m - tip * 0.8f); lineTo(size.width, m + tip * 0.3f); lineTo(w, m + tip * 0.8f); lineTo(w, h - r); quadraticBezierTo(w, h, w - r, h); lineTo(r, h); quadraticBezierTo(0f, h, 0f, h - r); lineTo(0f, r); quadraticBezierTo(0f, 0f, r, 0f); close() })
    }
}

/** En bas : l'indice, le mot en cours (on le touche pour le donner à BrainRot), la secousse. */
@Composable private fun Foot(l: WordsLayout, hud: WordsHud, onHint: () -> Unit, onShake: () -> Unit, onEat: () -> Unit) {
    val dens = LocalDensity.current; val u = l.u; val x = l.l + 12f * l.d; val w = (if (l.wide) l.tray.x - l.l else l.w - l.l - l.r) - 24f * l.d; val h = l.foot - 14f * l.d; val y = l.h - l.b - h - 8f * l.d
    Row(with(dens) { Modifier.offset(x.toDp(), y.toDp()).width(w.toDp()).height(h.toDp()) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
        Round(stringResource(R.string.words_hint), with(dens) { h.toDp() }, onHint) { bulb() }
        Box(Modifier.weight(1f).widthIn(max = 420.dp * u), contentAlignment = Alignment.Center) {
            if (hud.word.isEmpty()) { if (hud.fresh) QuizText(stringResource(R.string.words_how), maxSp = 16f * u, minSp = 9f, maxLines = 2, weight = FontWeight.Bold, color = Color(0xFFFFEBCB)) }
            else {
                val ok = hud.worth > 0; val s by animateFloatAsState(if (ok) 1f else 0.94f, spring(dampingRatio = 0.45f, stiffness = 500f), label = "word"); val what = stringResource(R.string.words_eat)
                Row(Modifier.graphicsLayer { scaleX = s; scaleY = s }.shadow(if (ok) 6.dp else 2.dp, RoundedCornerShape(20.dp)).background(if (ok) Cream else Color(0xE0E9D3B4), RoundedCornerShape(20.dp)).then(if (ok) Modifier.semantics { contentDescription = what }.clickable(role = Role.Button, onClick = onEat) else Modifier).padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Label(hud.word, 27f * u * min(1f, 6.5f / hud.word.length), color = if (ok) WordsInk else Color(0xFF8A6A50))
                    if (ok) Label("+${hud.worth}", 19f * u, color = if (hud.craved) Hot else Sub)
                }
            }
        }
        Round(stringResource(R.string.words_shake), with(dens) { h.toDp() }, onShake) { swirl() }
    }
}
@Composable private fun Round(what: String, size: Dp, onClick: () -> Unit, sign: DrawScope.() -> Unit) {
    val context = LocalContext.current; val touch = remember { MutableInteractionSource() }; val down by touch.collectIsPressedAsState(); val s by animateFloatAsState(if (down) 0.90f else 1f, spring(dampingRatio = 0.45f, stiffness = 480f), label = "round")
    Box(Modifier.size(size).graphicsLayer { scaleX = s; scaleY = s }.shadow(5.dp, CircleShape).background(Brush.verticalGradient(listOf(Color(0xFFFFF6E2), Color(0xFFF1DDB9))), CircleShape).semantics { contentDescription = what }.clickable(touch, null, role = Role.Button) { Haptics.tap(context); onClick() }, contentAlignment = Alignment.Center) { Canvas(Modifier.size(size * 0.54f)) { sign() } }
}
private fun DrawScope.bulb() {
    val w = size.width; val h = size.height; val st = Stroke(w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val p = Path().apply { moveTo(w * 0.38f, h * 0.70f); cubicTo(w * 0.36f, h * 0.56f, w * 0.18f, h * 0.52f, w * 0.18f, h * 0.32f); cubicTo(w * 0.18f, h * 0.13f, w * 0.33f, h * 0.02f, w * 0.50f, h * 0.02f); cubicTo(w * 0.67f, h * 0.02f, w * 0.82f, h * 0.13f, w * 0.82f, h * 0.32f); cubicTo(w * 0.82f, h * 0.52f, w * 0.64f, h * 0.56f, w * 0.62f, h * 0.70f); close() }
    drawPath(p, Color(0xFFFFC95A)); drawPath(p, WordsInk, style = st); drawLine(WordsInk, Offset(w * 0.39f, h * 0.83f), Offset(w * 0.61f, h * 0.83f), w * 0.085f, StrokeCap.Round); drawLine(WordsInk, Offset(w * 0.45f, h * 0.96f), Offset(w * 0.55f, h * 0.96f), w * 0.085f, StrokeCap.Round)
}
private fun DrawScope.swirl() {
    val w = size.width; val st = Stroke(w * 0.115f, cap = StrokeCap.Round); val o = Offset(w * 0.12f, w * 0.12f); val s = Size(w * 0.76f, w * 0.76f)
    drawArc(WordsInk, 200f, 130f, false, o, s, style = st); drawArc(WordsInk, 20f, 130f, false, o, s, style = st)
    fun head(x: Float, y: Float, d: Float) = drawPath(Path().apply { moveTo(x - d * w * 0.15f, y - d * w * 0.10f); lineTo(x + d * w * 0.17f, y - d * w * 0.07f); lineTo(x + d * w * 0.02f, y + d * w * 0.20f); close() }, WordsInk)
    head(w * 0.86f, w * 0.34f, 1f); head(w * 0.14f, w * 0.66f, -1f)
}
/** Les points gagnés s'envolent près de BrainRot ; un lieu passé s'annonce en grand. */
@Composable private fun Gain(l: WordsLayout, hud: WordsHud) {
    val dens = LocalDensity.current; val t = remember { Animatable(1f) }; LaunchedEffect(hud.gains) { if (hud.gains > 0) { t.snapTo(0f); t.animateTo(1f, tween(1500)) } }
    if (hud.gains > 0 && t.value < 1f) { val q = t.value; val big = (24f + min(26f, hud.gain / 22f)) * l.u
        Box(with(dens) { Modifier.offset(l.l.toDp(), (l.hero.y + l.hero.h * (0.10f - 0.20f * q)).coerceAtLeast(l.t + l.bar * 0.72f).toDp()).width((min(l.w - l.r, l.hero.cx + l.hero.h * 0.95f) - l.l - 10f * l.d).toDp()) }.graphicsLayer { alpha = (min(1f, q * 8f) * min(1f, (1f - q) * 3f)); val s = 0.7f + 0.3f * min(1f, q * 7f); scaleX = s; scaleY = s; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0.5f) }, contentAlignment = Alignment.CenterEnd) { Label("+${hud.gain}", big, color = Color(0xFFFFE08A), shadow = true) } }
    val b = remember { Animatable(1f) }; LaunchedEffect(hud.batch) { if (hud.batch > 0) { b.snapTo(0f); b.animateTo(1f, tween(4200, easing = androidx.compose.animation.core.LinearEasing)) } }
    if (hud.batch > 0 && b.value < 1f) { val q = b.value; val s = 1f + 0.35f * (1f - min(1f, q * 16f))
        Box(with(dens) { Modifier.offset(l.tray.x.toDp(), (l.tray.y + l.tray.h * 0.26f).toDp()).width(l.tray.w.toDp()) }.graphicsLayer { alpha = min(1f, q * 20f) * min(1f, (1f - q) * 9f); scaleX = s; scaleY = s }, contentAlignment = Alignment.Center) {
            Column(Modifier.shadow(9.dp, RoundedCornerShape(26.dp)).background(Cream, RoundedCornerShape(26.dp)).padding(horizontal = 20.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (hud.batchWord.isNotEmpty()) {
                    QuizText(stringResource(R.string.words_batch_word), maxSp = 21f * l.u, minSp = 11f, weight = FontWeight.Bold)
                    // le mot en petits biscuits, une lettre après l'autre
                    val n = hud.batchWord.length; val side = with(dens) { min(54f * l.u * l.d, (l.tray.w - 72f * l.d) / n).toDp() }
                    Row { hud.batchWord.forEachIndexed { i, c -> val k = ((q * 4200f - 260f - i * 70f) / 260f).coerceIn(0f, 1f); val pop = k * (1f + 0.5f * (1f - k))
                        Box(Modifier.size(side).padding(side * 0.05f).graphicsLayer { scaleX = pop; scaleY = pop }.shadow(3.dp, RoundedCornerShape(side * 0.24f)).background(Brush.verticalGradient(listOf(Color(0xFFF6C987), Color(0xFFDD9A4E))), RoundedCornerShape(side * 0.24f)), contentAlignment = Alignment.Center) { QuizText("$c", maxSp = side.value * 0.56f, minSp = 7f) } } }
                }
                QuizText(stringResource(R.string.words_batch, hud.batch), maxSp = 38f * l.u)
            } } }
}

// ------------------------------------------------------------------ le départ
@Composable
internal fun WordsMenu(mode: WordGame.Mode, saved: Boolean, onMode: (WordGame.Mode) -> Unit, onNew: () -> Unit, onContinue: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight; val u = (minOf(maxWidth, maxHeight) / 384.dp).coerceIn(0.84f, 1.6f); val title = stringResource(R.string.activity_goulu); val wide = minOf(maxWidth * 0.46f, 460.dp * u)
        PaperTitle(title, if (land) Modifier.align(Alignment.TopEnd).padding(end = 18.dp, top = 6.dp).width(wide).height(74.dp * u) else Modifier.align(Alignment.TopCenter).padding(start = 62.dp, end = 14.dp, top = 6.dp).fillMaxWidth().height(82.dp * u))
        Column(if (land) Modifier.align(Alignment.BottomEnd).padding(end = 18.dp, bottom = 14.dp).width(wide) else Modifier.align(Alignment.BottomCenter).padding(18.dp).widthIn(max = 560.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp * u)) {
            val best = remember(HighScores.version.value, mode) { HighScores.best(scoresOf(mode)) }
            if (best > 0) Row(Modifier.menuGlass(18.dp).padding(horizontal = 14.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Canvas(Modifier.size(19.dp * u)) { quizStar(center, size.minDimension * 0.44f, true) }; QuizText(stringResource(R.string.ball_best, best), maxSp = 18f * u, weight = FontWeight.Bold) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Choice(stringResource(R.string.words_calm), stringResource(R.string.words_calm_note), mode == WordGame.Mode.CALM, u, 61, Modifier.weight(1f)) { onMode(WordGame.Mode.CALM) }
                Choice(stringResource(R.string.words_hungry), stringResource(R.string.words_hungry_note), mode == WordGame.Mode.HUNGRY, u, 67, Modifier.weight(1f)) { onMode(WordGame.Mode.HUNGRY) }
            }
            if (saved) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                EndButton(stringResource(R.string.words_new), primary = false, appearAt = 350L, modifier = Modifier.weight(0.46f).height(62.dp * u), sign = EndIcon.REPLAY, onClick = onNew)
                EndButton(stringResource(R.string.words_continue), primary = true, appearAt = 250L, modifier = Modifier.weight(0.54f).height(70.dp * u), sign = EndIcon.NEXT, onClick = onContinue)
            } else EndButton(stringResource(R.string.island_play), primary = true, appearAt = 250L, modifier = Modifier.fillMaxWidth(if (land) 1f else 0.86f).height(74.dp * u), sign = EndIcon.NEXT, onClick = onNew)
        }
    }
}
@Composable private fun Choice(name: String, note: String, on: Boolean, u: Float, seed: Int, modifier: Modifier, onClick: () -> Unit) {
    val context = LocalContext.current; val s by animateFloatAsState(if (on) 1f else 0.94f, spring(dampingRatio = 0.5f, stiffness = 420f), label = "mode")
    Column(modifier.height(76.dp * u).graphicsLayer { scaleX = s; scaleY = s }.quizPaper(seed, 18.dp, color = if (on) Color(0xFFFFF0C4) else Color(0xFFE6D2B4), lift = if (on) 6.dp else 2.dp).semantics { selected(on) }.clickable(remember { MutableInteractionSource() }, null, role = Role.RadioButton) { Haptics.tap(context); SoundEngine.playUi(); onClick() }.padding(horizontal = 10.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        QuizText(name, maxSp = 20f * u, minSp = 11f, color = WordsInk); QuizText(note, maxSp = 13f * u, minSp = 8f, maxLines = 2, weight = FontWeight.Bold, color = Sub)
    }
}
private fun androidx.compose.ui.semantics.SemanticsPropertyReceiver.selected(on: Boolean) { this[androidx.compose.ui.semantics.SemanticsProperties.Selected] = on }
internal fun scoresOf(m: WordGame.Mode) = if (m == WordGame.Mode.HUNGRY) HighScores.Games.WORDS_HUNGRY else HighScores.Games.WORDS

// ------------------------------------------------------------------ la fin
@Composable
internal fun WordsEnd(r: WordsResult, onReplay: () -> Unit, onMenu: () -> Unit, onOpenReward: (String) -> Unit) {
    val goal = remember { Settings.coins.intValue.let { now -> Rewards.justWithinReach(shopGoals(), now - r.earned, now) } }
    val party = remember(r) { RewardParty(r.earned, goal, emptyList(), if (r.record) Party.BIG else Party.MEDIUM) }; RunRewardParty(party, 1500L)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight; val unit = (72.dp * (minOf(maxWidth, maxHeight) / 400.dp)).coerceIn(56.dp, 104.dp); val k = unit / 72.dp; val title = stringResource(R.string.end_well_done); val wide = minOf(maxWidth * 0.50f, 580.dp)
        val rise = remember { Animatable(0f) }; LaunchedEffect(Unit) { delay(300); rise.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = 200f)) }
        val card: @Composable (Modifier) -> Unit = { m ->
            Column(m.graphicsLayer { translationY = (1f - rise.value) * size.height * 0.6f; alpha = rise.value.coerceIn(0f, 1f) }, verticalArrangement = Arrangement.spacedBy(9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.fillMaxWidth().quizPaper(33, 26.dp, color = Color(0xF7FFFDF6), lift = 6.dp).padding(horizontal = 14.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Label("${counted(r.score)}", 48f * k)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Canvas(Modifier.size(19.dp * k)) { quizStar(center, size.minDimension * 0.44f, true) }; QuizText(if (r.record) stringResource(R.string.ball_new_best) else stringResource(R.string.ball_best, r.best), maxSp = 19f * k, weight = FontWeight.Bold, color = if (r.record) Hot else WordsInk) }
                }
                RewardStrip(party, modifier = Modifier.fillMaxWidth(), height = (unit * 0.82f).coerceIn(50.dp, 80.dp), onGoal = { onOpenReward(it.route) }, onAlbum = { onOpenReward(Routes.album()) })
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    EndButton(stringResource(R.string.back), primary = false, appearAt = 900L, modifier = Modifier.weight(0.44f).height(unit * 0.84f), onClick = onMenu)
                    EndButton(stringResource(R.string.replay), primary = true, appearAt = 700L, modifier = Modifier.weight(0.56f).height(unit * 0.92f), onClick = onReplay)
                }
            }
        }
        if (land) {
            Spacer(Modifier.align(Alignment.BottomStart).width(maxWidth - wide - 22.dp).height(maxHeight * 0.7f).partyStage())
            PaperTitle(title, Modifier.align(Alignment.TopStart).padding(start = 60.dp, top = 4.dp).width(maxWidth * 0.40f).height(unit * 0.95f)); card(Modifier.align(Alignment.CenterEnd).padding(end = 14.dp).width(wide))
        } else Column(Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, top = 50.dp, bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) { PaperTitle(title, Modifier.fillMaxWidth().height(unit * 1.05f)); Spacer(Modifier.weight(1f).fillMaxWidth().partyStage()); card(Modifier.widthIn(max = 640.dp).fillMaxWidth()) }
    }
}
