package com.goodbrainrot.app.ui.hole

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.goodbrainrot.app.ui.title.GameLogo
import com.goodbrainrot.app.ui.title.Titles
import com.goodbrainrot.app.ui.title.hold
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.HighScores
import com.goodbrainrot.app.ui.QuizInk
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.ball.BallIcon
import com.goodbrainrot.app.ui.ball.TownChoice
import com.goodbrainrot.app.ui.ball.ToyScore
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.quizStar
import kotlin.math.cos
import kotlin.math.sin

// ===========================================================================
// « Le trou gourmand » — l'accueil. Le lieu vit d'un côté, sans rien devant ; de l'autre, une feuille de papier porte le
// titre et deux questions, dans l'ordre : tout seul ou avec des adversaires (deux photos du jeu), puis où. Toucher un lieu
// lance la partie. Le lieu vivant change avec la première réponse : les adversaires y entrent, ou s'en vont.
// ===========================================================================
private val PAPER = Color(0xFFFFFAEC); private val PICKED = Color(0xFF2E9C6A); private val CLOCK = Color(0xFFE9822B)

/** La clé des records d'un lieu : ceux d'avant comptaient déjà les adversaires, ils gardent la leur. */
internal fun placeKey(place: String, solo: Boolean) = HighScores.Games.HOLE + place + (if (solo) "_solo" else "")

@Composable
internal fun HoleMenu(places: List<TownChoice>, solo: Boolean, onSolo: (Boolean) -> Unit, timed: Boolean, onTimed: (Boolean) -> Unit, icons: Map<Int, ImageBitmap>, want: (Int) -> Unit, onPlay: (Int) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    // (la feuille va jusqu'au bord de l'écran ; ce qu'elle porte reste à l'écart des barres)
    val safe = WindowInsets.safeDrawing.asPaddingValues(); val right = safe.calculateEndPadding(LocalLayoutDirection.current); val above = safe.calculateTopPadding(); val under = safe.calculateBottomPadding()
    val land = maxWidth > maxHeight; val u = (if (land) minOf((maxHeight - above - under) / 352.dp, maxWidth / 830.dp) else minOf(maxWidth / 392.dp, maxHeight / 800.dp)).coerceIn(0.74f, 1.75f)
    val slide = remember { Animatable(0f) }; LaunchedEffect(Unit) { slide.animateTo(1f, tween(420)) }
    val sheet = if (land) RoundedCornerShape(topStart = 30.dp * u, bottomStart = 30.dp * u) else RoundedCornerShape(topStart = 30.dp * u, topEnd = 30.dp * u)
    val body = Modifier.graphicsLayer { val k = 1f - slide.value; if (land) translationX = k * size.width * 0.25f else translationY = k * size.height * 0.25f; alpha = slide.value }.shadow(18.dp, sheet, clip = false, ambientColor = Color(0x66302010), spotColor = Color(0x66302010)).background(Brush.verticalGradient(listOf(PAPER, Color(0xFFF7ECD2))), sheet)
    var out by remember { mutableIntStateOf(-1) }; val start by rememberUpdatedState(onPlay); LaunchedEffect(out) { if (out >= 0) { hold(0.66f); start(out) } }
    val tall = 428.dp * u + under
    Box(if (land) Modifier.align(Alignment.TopStart).fillMaxHeight().width((maxWidth - right) * 0.40f).padding(start = 102.dp, end = 10.dp, top = above + 16.dp) else Modifier.align(Alignment.TopCenter).fillMaxWidth().height(maxHeight - tall).padding(top = above + 54.dp, start = 16.dp, end = 16.dp, bottom = 10.dp), contentAlignment = Alignment.TopCenter) {
        BoxWithConstraints { GameLogo(Titles.HOLE, stringResource(R.string.activity_hole), out >= 0, Modifier.width(minOf(maxWidth, maxHeight * 1.9f, 620.dp))) }
    }
    val gap = 12.dp * u; val edge = (if (land) 18.dp else 16.dp) * u
    val label = minOf(18f * u, ((if (land) (maxWidth - right) * 0.60f else maxWidth) - edge * 2 - gap).value / 2f / 9.4f)      // (les deux noms à la même taille)
    Column((if (land) Modifier.align(Alignment.CenterEnd).fillMaxHeight().width((maxWidth - right) * 0.60f + right) else Modifier.align(Alignment.BottomCenter).fillMaxWidth()).then(body).padding(start = edge, end = edge + (if (land) right else 0.dp), top = if (land) maxOf(above, 12.dp * u) else 14.dp * u, bottom = maxOf(under, 6.dp * u) + 10.dp * u), verticalArrangement = Arrangement.spacedBy(gap)) {
        Row(Modifier.fillMaxWidth().height(40.dp * u), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Spacer(Modifier.weight(1f))
            ClockSwitch(timed, u, onTimed)
        }
        Row(if (land) Modifier.fillMaxWidth().weight(1f) else Modifier.fillMaxWidth().height(158.dp * u), horizontalArrangement = Arrangement.spacedBy(gap)) {
            Version(R.drawable.hole_solo, stringResource(R.string.hole_solo), solo, u, label, Modifier.weight(1f).fillMaxHeight()) { onSolo(true) }
            Version(R.drawable.hole_duel, stringResource(R.string.hole_duel), !solo, u, label, Modifier.weight(1f).fillMaxHeight()) { onSolo(false) }
        }
        Row(if (land) Modifier.fillMaxWidth().weight(1.25f) else Modifier.fillMaxWidth().height(176.dp * u), horizontalArrangement = Arrangement.spacedBy(gap * 0.8f)) {
            for (i in places.indices) Place(i, places[i], solo, timed, u, icons, want, Modifier.weight(1f).fillMaxHeight()) { if (out < 0) out = i }
        }
    }
}

/** Une façon de jouer : sa photo, son nom dessous, et un cadre vert coché quand c'est la bonne. */
@Composable
private fun Version(photo: Int, name: String, on: Boolean, u: Float, label: Float, modifier: Modifier, onPick: () -> Unit) {
    val context = LocalContext.current; val k by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 420f), label = "version"); val shape = RoundedCornerShape(18.dp * u)
    Column(modifier.selectable(on, remember { MutableInteractionSource() }, null, role = Role.RadioButton) { if (!on) { Haptics.tap(context); SoundEngine.playVvUiToggle(); onPick() } }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp * u)) {
        Box(Modifier.weight(1f).fillMaxWidth().graphicsLayer { val s = 0.955f + 0.045f * k; scaleX = s; scaleY = s }) {
            Image(painterResource(photo), null, Modifier.fillMaxSize().shadow(5.dp * k, shape).clip(shape).border(1.5.dp + 3.dp * u * k, androidx.compose.ui.graphics.lerp(Color(0xFFD9C7A2), PICKED, k.coerceIn(0f, 1f)), shape), contentScale = ContentScale.Crop)
            if (k > 0.02f) Canvas(Modifier.align(Alignment.TopEnd).padding(7.dp * u).size(28.dp * u).graphicsLayer { scaleX = k; scaleY = k }) { tick(PICKED) }
        }
        QuizText(name, maxSp = label, minSp = 9f, maxLines = 1, color = if (on) Color(0xFF1F7A50) else QuizInk)
    }
}
private fun DrawScope.tick(c: Color) {
    val r = size.minDimension / 2f; drawCircle(Color.White, r); drawCircle(c, r * 0.84f)
    drawPath(Path().apply { moveTo(r * 0.62f, r * 1.04f); lineTo(r * 0.90f, r * 1.32f); lineTo(r * 1.40f, r * 0.72f) }, Color.White, style = Stroke(r * 0.24f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** Un nom de plusieurs mots, coupé au plus près de son milieu : les trois cartes ont la même allure. */
private fun split(s: String): String { val k = s.indices.filter { s[it] == ' ' }.minByOrNull { kotlin.math.abs(it - s.length / 2) } ?: return s; return s.substring(0, k) + "\n" + s.substring(k + 1) }

/** Un lieu : son monument, son nom, son record dans la façon de jouer choisie, et la flèche qui lance. */
@Composable
private fun Place(i: Int, p: TownChoice, solo: Boolean, timed: Boolean, u: Float, icons: Map<Int, ImageBitmap>, want: (Int) -> Unit, modifier: Modifier, onPlay: () -> Unit) {
    val context = LocalContext.current; val best = remember(HighScores.version.value, solo, timed) { HighScores.best(ToyScore.key(placeKey(p.key, solo), timed)) }
    val touch = remember { MutableInteractionSource() }; val pressed by touch.collectIsPressedAsState(); val press by animateFloatAsState(if (pressed) 0.94f else 1f, spring(dampingRatio = 0.42f, stiffness = 520f), label = "press"); val shape = RoundedCornerShape(20.dp * u)
    Column(modifier.graphicsLayer { scaleX = press; scaleY = press }.shadow(5.dp, shape, ambientColor = Color(0x553C2814), spotColor = Color(0x663C2814)).background(Brush.verticalGradient(listOf(androidx.compose.ui.graphics.lerp(p.tint, Color.White, 0.35f), p.tint)), shape)
        .clickable(touch, null, role = Role.Button, onClickLabel = p.name) { Haptics.tap(context); SoundEngine.playUi(); onPlay() }.padding(horizontal = 7.dp * u, vertical = 7.dp * u), horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { BallIcon(p.art, icons, want, Modifier.size(minOf(maxWidth, maxHeight))) }
        Box(Modifier.fillMaxWidth().height(38.dp * u), contentAlignment = Alignment.Center) { QuizText(split(p.name), maxSp = 15f * u, minSp = 9f, maxLines = 2) }
        Row(Modifier.fillMaxWidth().height(27.dp * u), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp * u)) {
            val label = stringResource(R.string.ball_best, best)
            if (best > 0) Row(Modifier.weight(1f).clearAndSetSemantics { contentDescription = label }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) { Canvas(Modifier.size(15.dp * u)) { quizStar(center, size.minDimension * 0.44f, true) }; QuizText("$best", maxSp = 15f * u, minSp = 8f, maxLines = 1, weight = FontWeight.Bold, modifier = Modifier.weight(1f, fill = false)) }
            else Box(Modifier.weight(1f))
            Canvas(Modifier.size(25.dp * u)) { val r = size.minDimension / 2f; drawCircle(QuizInk, r); drawPath(Path().apply { moveTo(r * 0.78f, r * 0.56f); lineTo(r * 1.48f, r); lineTo(r * 0.78f, r * 1.44f); close() }, Color.White); drawPath(Path().apply { moveTo(r * 0.78f, r * 0.56f); lineTo(r * 1.48f, r); lineTo(r * 0.78f, r * 1.44f); close() }, Color.White, style = Stroke(r * 0.16f, join = StrokeJoin.Round)) }
        }
    }
}

/** Le chronomètre, à part : on l'allume pour jouer deux minutes, pas une de plus. */
@Composable
private fun ClockSwitch(on: Boolean, u: Float, onChange: (Boolean) -> Unit) {
    val context = LocalContext.current; val k by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 500f), label = "clock"); val q = k.coerceIn(0f, 1f); val name = stringResource(R.string.ball_mode_race)
    Row(Modifier.height(36.dp * u).toggleable(on, remember { MutableInteractionSource() }, null, role = Role.Switch) { Haptics.tap(context); SoundEngine.playVvUiToggle(); onChange(it) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp * u)) {
        Canvas(Modifier.size(26.dp * u)) {
            val r = size.minDimension * 0.40f; val c = Offset(center.x, center.y + r * 0.16f); val ink = QuizInk; drawLine(ink, Offset(c.x, c.y - r * 1.30f), Offset(c.x, c.y - r), r * 0.34f, StrokeCap.Round); drawCircle(ink, r, c); drawCircle(Color(0xFFFFFDF6), r * 0.78f, c)
            drawArc(androidx.compose.ui.graphics.lerp(Color(0xFFCDBFA2), CLOCK, q), -90f, 245f, true, Offset(c.x - r * 0.62f, c.y - r * 0.62f), Size(r * 1.24f, r * 1.24f))
        }
        QuizText(name, maxSp = 15f * u, minSp = 9f, maxLines = 1)
        Canvas(Modifier.size(42.dp * u, 24.dp * u)) { val h = size.height; drawRoundRect(androidx.compose.ui.graphics.lerp(Color(0xFFD2C4A6), CLOCK, q), cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2f)); drawCircle(Color(0x33000000), h * 0.40f, Offset(h / 2f + (size.width - h) * k, h * 0.54f)); drawCircle(Color.White, h * 0.39f, Offset(h / 2f + (size.width - h) * k, h / 2f)) }
    }
}

// ------------------------------------------------------------------ pendant la partie
/** Les adversaires qui restent : un petit trou chacun, à sa couleur, et leur nombre. Avalé, il tourne, se referme, et il ne reste qu'une coche. */
@Composable
internal fun FoeCount(gone: List<Boolean>, u: Float, modifier: Modifier) {
    val left = gone.count { !it }; val name = stringResource(R.string.hole_foes_left, left); val pop = remember { Animatable(1f) }
    LaunchedEffect(left) { if (left < gone.size) { pop.snapTo(1.30f); pop.animateTo(1f, spring(dampingRatio = 0.34f, stiffness = 260f)) } }
    Row(modifier.graphicsLayer { val s = 1f + (pop.value - 1f) * 0.6f; scaleX = s; scaleY = s }.menuGlass(18.dp).padding(horizontal = 10.dp, vertical = 5.dp).clearAndSetSemantics { contentDescription = name }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp * u)) {
        for ((i, out) in gone.withIndex()) {
            val shut by animateFloatAsState(if (out) 1f else 0f, tween(620), label = "foe")
            Canvas(Modifier.size(29.dp * u)) { foe(Color(0xFF000000 or HoleStage.RIMS[i % HoleStage.RIMS.size].toLong()), shut) }
        }
        androidx.compose.material3.Text("$left", Modifier.padding(start = 2.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }, fontSize = androidx.compose.ui.unit.TextUnit(23f * u, androidx.compose.ui.unit.TextUnitType.Sp), lineHeight = androidx.compose.ui.unit.TextUnit(26f * u, androidx.compose.ui.unit.TextUnitType.Sp), fontWeight = FontWeight.Black, fontFamily = com.goodbrainrot.app.ui.QuizFont, color = QuizInk, maxLines = 1)
    }
}
/** Un trou vu d'en haut, cerclé de pierres de la couleur [c] ; [shut] : 0 ouvert, 1 avalé. */
private fun DrawScope.foe(c: Color, shut: Float) {
    val r = size.minDimension / 2f; val k = 1f - shut
    if (k > 0.01f) {
        val o = r * 0.94f * k; val dark = androidx.compose.ui.graphics.lerp(c, Color.Black, 0.42f); drawCircle(dark, o); drawCircle(Brush.radialGradient(listOf(Color(0xFF0D0707), Color(0xFF3A2418)), center, o * 0.66f), o * 0.66f)
        for (i in 0 until 9) { val a = i * 0.6981f + shut * 7f; drawCircle(if (i % 2 == 0) c else androidx.compose.ui.graphics.lerp(c, Color.White, 0.22f), o * 0.235f, Offset(center.x + cos(a) * o * 0.80f, center.y + sin(a) * o * 0.80f)) }
    }
    if (shut > 0.45f) { val g = (shut - 0.45f) / 0.55f; drawCircle(Color(0xFF2E9C6A), r * 0.70f * g); drawPath(Path().apply { moveTo(r * (1f - 0.32f * g), r * (1f + 0.03f * g)); lineTo(r * (1f - 0.08f * g), r * (1f + 0.25f * g)); lineTo(r * (1f + 0.34f * g), r * (1f - 0.24f * g)) }, Color.White, style = Stroke(r * 0.18f * g, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
}
