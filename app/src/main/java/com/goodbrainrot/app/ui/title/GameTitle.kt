package com.goodbrainrot.app.ui.title

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.broom.sn
import kotlin.math.exp
import kotlin.math.max

// ===========================================================================
// Les écrans de lancement. Chaque jeu a son logo, sculpté dans la matière de son monde (scripts/make_title_logos.py), et
// sa façon de commencer. Ce fichier tient ce qu'ils partagent : un logo qui arrive, vit et s'en va, l'appel à toucher
// l'écran, et le bouton forgé.
// ===========================================================================

/**
 * L'allure d'un jeu. [art] : le logo ; [glow] : ce qui brille tout seul, par-dessus. [hot], [cool] : le dégradé de ses
 * textes ; [ink] : leur ombre. [beat] : la vie de la lueur, selon le temps (0..1).
 */
internal class TitleLook(val art: Int, val glow: Int, val font: FontFamily, val hot: Color, val cool: Color, val ink: Color, val heavy: Boolean, val knock: Boolean = false, val beat: (Float) -> Float)

internal object Titles {
    /** L'or du grimoire : les étincelles scintillent sans cesse. */
    val BROOM = TitleLook(R.drawable.logo_broom, R.drawable.logo_broom_glow, FontFamily(Font(R.font.title_gold)), Color(0xFFFFF3C4), Color(0xFFF0B542), Color(0xFF140B22), false) { t -> 0.62f + 0.22f * sn(t * 2.3f) + 0.16f * sn(t * 5.1f + 1f) }
    /** Le tournoi : des flammèches qui crépitent. */
    val ARENA = TitleLook(R.drawable.logo_arena, R.drawable.logo_arena_glow, FontFamily(Font(R.font.title_metal)), Color(0xFFFFFFFF), Color(0xFFFFE2A8), Color(0xFF1D0B14), true) { t -> 0.55f + 0.25f * sn(t * 3.1f) + 0.20f * sn(t * 7.7f) }
    /** La glace du yéti : le givre scintille, le coeur du bloc respire. Au départ, un coup de gourdin l'envoie au loin. */
    val YETI = TitleLook(R.drawable.logo_yeti, R.drawable.logo_yeti_glow, FontFamily(Font(R.font.title_ice)), Color(0xFFFFFFFF), Color(0xFFBFE9FF), Color(0xFF0A2A5E), true, knock = true) { t -> 0.52f + 0.20f * sn(t * 1.6f) + 0.16f * sn(t * 4.3f + 1f) }
}

private val OUT = CubicBezierEasing(0.3f, 0f, 0.9f, 0.4f)

/** Attend [seconds] au rythme des images : ce qui suit tombe juste avec l'animation, même sur un appareil lent. */
internal suspend fun hold(seconds: Float) { val t0 = withFrameNanos { it }; while (withFrameNanos { it } - t0 < seconds * 1e9f) Unit }

/** Les secondes depuis que l'écran est là, à chaque image. */
@Composable
internal fun rememberClock(): () -> Float { var t by remember { mutableFloatStateOf(0f) }; LaunchedEffect(Unit) { val t0 = withFrameNanos { it }; while (true) t = (withFrameNanos { it } - t0) / 1e9f }; return { t } }

/**
 * Le logo du jeu, large comme [modifier] le demande. Il tombe en place (lourd) ou se pose (léger), un reflet le traverse
 * de temps en temps, sa lueur vit ; quand [leaving] devient vrai, il s'embrase et file vers l'œil.
 */
@Composable
internal fun GameLogo(look: TitleLook, name: String, leaving: Boolean, modifier: Modifier = Modifier) {
    val art = ImageBitmap.imageResource(look.art); val glow = ImageBitmap.imageResource(look.glow); val clock = rememberClock()
    val come = remember { Animatable(0f) }; val hit = remember { Animatable(0f) }; val go = remember { Animatable(0f) }
    LaunchedEffect(Unit) { come.animateTo(1f, if (look.heavy) tween(300, easing = OUT) else tween(900)); if (look.heavy) { hit.snapTo(1f); hit.animateTo(0f, tween(620)) } }
    LaunchedEffect(leaving) { if (!leaving) go.snapTo(0f) else if (look.knock) go.animateTo(1f, tween(420, delayMillis = 300, easing = androidx.compose.animation.core.LinearEasing)) else go.animateTo(1f, tween(620, easing = OUT)) }
    Box(modifier.aspectRatio(art.width / art.height.toFloat()).semantics { contentDescription = name; heading() }.graphicsLayer {
        val k = come.value; val t = clock(); val g = go.value; val s = (if (look.heavy) 1.9f - 0.9f * k else 0.94f + 0.06f * k) * (1f + 0.55f * g) * (1f - 0.035f * hit.value * sn(hit.value * 9f))
        scaleX = s; scaleY = s; alpha = (k * 1.6f).coerceAtMost(1f) * (1f - g * g); translationY = (if (look.heavy) hit.value * sn(t * 62f) * 7f else 3.5f * sn(t * 1.15f) - 26f * (1f - k)) * density; rotationZ = if (look.heavy) hit.value * sn(t * 47f) * 0.9f else 0.7f * sn(t * 0.8f)
        if (look.knock && g > 0f) { val j = 1f + 0.12f * g; scaleX = j; scaleY = j; alpha = 1f - g * g * g; translationX = size.width * 1.25f * g; translationY = size.width * (-1.5f * g + 0.55f * g * g); rotationZ = 62f * g } }) {
        // la matière, et le reflet qui ne touche qu'elle
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            whole(art); val u = ((clock() - 0.9f) % 5.2f) / 0.95f
            if (u in 0f..1f) { val x = size.width * (-0.25f + 1.5f * u); val w = size.width * 0.13f; drawRect(Brush.linearGradient(0f to Color.Transparent, 0.35f to Color.White.copy(alpha = 0.10f), 0.5f to Color.White.copy(alpha = 0.55f), 0.65f to Color.White.copy(alpha = 0.10f), 1f to Color.Transparent, start = Offset(x - w, size.height * 0.35f), end = Offset(x + w, size.height * 0.65f)), blendMode = BlendMode.SrcAtop) }
        }
        Canvas(Modifier.fillMaxSize()) { whole(glow, (look.beat(clock()) + 0.9f * hit.value + 1.2f * go.value).coerceIn(0f, 1f), BlendMode.Plus) }
    }
}
private fun DrawScope.whole(i: ImageBitmap, alpha: Float = 1f, blend: BlendMode = BlendMode.SrcOver) = drawImage(i, IntOffset.Zero, IntSize(i.width, i.height), IntOffset.Zero, IntSize(size.width.toInt(), size.height.toInt()), alpha = alpha, blendMode = blend)

/** Un texte aux couleurs du jeu : dégradé, lettres espacées, ombre franche. */
@Composable
internal fun TitleText(look: TitleLook, text: String, sp: Float, modifier: Modifier = Modifier, track: Float = 0.06f) = Text(text, modifier, maxLines = 1, softWrap = false, textAlign = TextAlign.Center,
    style = TextStyle(brush = Brush.verticalGradient(listOf(look.hot, look.cool)), fontFamily = look.font, fontSize = sp.sp, letterSpacing = track.em, shadow = Shadow(look.ink.copy(alpha = 0.9f), Offset(0f, sp * 0.10f), sp * 0.45f)))

/**
 * « Touchez pour commencer » : tout l'écran répond. Une main montre le geste à qui ne lit pas ; une onde part du doigt.
 * À poser sous les autres boutons : eux gardent leurs touches.
 */
@Composable
internal fun TouchAnywhere(label: String, enabled: Boolean, onStart: () -> Unit) =
    Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null, enabled, role = Role.Button, onClick = onStart).semantics { contentDescription = label })

@Composable
internal fun TouchCall(look: TitleLook, label: String, unit: Float, leaving: Boolean, room: Dp, flat: Boolean = false, modifier: Modifier = Modifier) {
    val clock = rememberClock(); val out by animateFloatAsState(if (leaving) 0f else 1f, tween(200), label = "call"); val sp = minOf(20f * unit, (room.value - (if (flat) 62f * unit else 0f)) / (label.length * (if (look.heavy) 0.90f else 0.78f)))
    val finger: @Composable () -> Unit = { Canvas(Modifier.size(56.dp * unit)) {
        val u = (clock() % 2.1f) / 2.1f; val w = size.width; val tip = Offset(w * 0.44f, w * 0.30f); val down = if (u < 0.30f) u / 0.30f else if (u < 0.42f) 1f else max(0f, 1f - (u - 0.42f) / 0.22f)
        for (k in 0..1) { val v = (u - 0.30f - 0.13f * k) / 0.58f; if (v in 0f..1f) drawCircle(look.hot.copy(alpha = (1f - v) * 0.95f), w * (0.08f + 0.30f * v), tip, style = Stroke(w * 0.045f * (1f - 0.6f * v))) }
        finger(look, tip + Offset(w * 0.08f, w * 0.12f) * (1f - down), w * 0.66f)
    } }
    val text: @Composable () -> Unit = { Text(label, Modifier.graphicsLayer { alpha = 0.84f + 0.16f * sn(clock() * 2.6f) }, maxLines = 1, softWrap = false, style = TextStyle(color = look.hot, fontFamily = look.font, fontSize = sp.sp, letterSpacing = 0.05f.em, shadow = Shadow(look.ink, Offset(0f, sp * 0.14f), sp * 0.75f))) }
    val shown = modifier.clearAndSetSemantics { }.graphicsLayer { alpha = out * ((clock() - 0.7f) * 2f).coerceIn(0f, 1f) }
    if (flat) Row(shown, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp * unit)) { finger(); text() }
    else Column(shown, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp * unit)) { finger(); text() }
}

/** Un doigt tendu, aux couleurs du jeu : l'index en [tip], haut de [h]. */
private fun DrawScope.finger(look: TitleLook, tip: Offset, h: Float) {
    fun bar(x: Float, y: Float, w: Float, t: Float) = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(tip.x + x * h, tip.y + y * h, tip.x + (x + w) * h, tip.y + (y + t) * h, androidx.compose.ui.geometry.CornerRadius(minOf(w, t) * h * 0.48f))) }
    fun Path.with(o: Path) = Path().also { it.op(this, o, androidx.compose.ui.graphics.PathOperation.Union) }
    val p = bar(-0.085f, -0.06f, 0.17f, 0.80f).with(bar(0.05f, 0.34f, 0.17f, 0.46f)).with(bar(0.185f, 0.38f, 0.16f, 0.44f)).with(bar(0.31f, 0.43f, 0.145f, 0.38f)).with(bar(-0.085f, 0.50f, 0.54f, 0.46f)).with(Path().apply { moveTo(tip.x - 0.06f * h, tip.y + 0.62f * h); lineTo(tip.x - 0.27f * h, tip.y + 0.47f * h); quadraticTo(tip.x - 0.37f * h, tip.y + 0.47f * h, tip.x - 0.33f * h, tip.y + 0.57f * h); lineTo(tip.x - 0.04f * h, tip.y + 0.90f * h); close() })
    drawPath(p, look.ink.copy(alpha = 0.85f), style = Stroke(h * 0.10f, join = StrokeJoin.Round)); drawPath(p, Brush.verticalGradient(listOf(look.hot, look.cool), startY = tip.y, endY = tip.y + h * 0.95f))
    for (x in floatArrayOf(0.088f, 0.215f, 0.335f)) drawLine(look.ink.copy(alpha = 0.45f), Offset(tip.x + x * h, tip.y + 0.50f * h), Offset(tip.x + x * h, tip.y + 0.66f * h), h * 0.022f)
}

/** Une ombre douce là où l'appel est écrit : en bas, ou dans le coin de droite quand l'écran est couché. */
@Composable
internal fun TitleShade(look: TitleLook, land: Boolean, leaving: Boolean) {
    val k by animateFloatAsState(if (leaving) 0f else 1f, tween(260), label = "shade")
    Canvas(Modifier.bleed().fillMaxSize()) { if (land) drawRect(Brush.radialGradient(0f to look.ink.copy(alpha = 0.66f * k), 0.45f to look.ink.copy(alpha = 0.44f * k), 1f to Color.Transparent, center = Offset(size.width * 0.80f, size.height * 1.04f), radius = size.height * 0.72f)) else drawRect(Brush.verticalGradient(0.64f to Color.Transparent, 0.84f to look.ink.copy(alpha = 0.50f * k), 1f to look.ink.copy(alpha = 0.74f * k))) }
}

/** Le record, sans cadre : une couronne ou une étoile, et le chiffre aux couleurs du jeu. */
@Composable
internal fun TitleRecord(look: TitleLook, text: String, unit: Float, modifier: Modifier = Modifier, icon: DrawScope.() -> Unit) {
    val clock = rememberClock()   // il arrive une fois le logo posé, jamais avant
    Row(modifier.graphicsLayer { alpha = ((clock() - 0.55f) / 0.45f).coerceIn(0f, 1f) }.clearAndSetSemantics { contentDescription = text }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp * unit)) { Canvas(Modifier.size(20.dp * unit)) { icon() }; Text(text, maxLines = 1, softWrap = false, style = TextStyle(color = look.hot, fontFamily = look.font, fontSize = (17f * unit).sp, letterSpacing = 0.03f.em, shadow = Shadow(look.ink, Offset(0f, 2.4f * unit), 13f * unit))) }
}

/** Une plaque de métal penchée, comme les lettres du logo : bord d'encre, liseré clair, dégradé, et le même reflet qui passe. */
@Composable
internal fun ForgedButton(look: TitleLook, label: String, top: Color, bottom: Color, tall: Dp, modifier: Modifier = Modifier, big: Boolean = false, icon: (DrawScope.() -> Unit)? = null, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }; val pressed by src.collectIsPressedAsState(); val press by animateFloatAsState(if (pressed) 0.94f else 1f, spring(dampingRatio = 0.45f, stiffness = 600f), label = "forged"); val clock = rememberClock()
    Row(modifier.height(tall).graphicsLayer { val s = press * (if (big) 1f + 0.018f * max(0f, sn(clock() * 3.6f)) else 1f); scaleX = s; scaleY = s }.drawBehind {
        val lean = size.height * 0.20f; fun plate(d: Float, dy: Float = 0f) = Path().apply { moveTo(lean + d, d + dy); lineTo(size.width - d * 0.6f, d + dy); lineTo(size.width - lean - d, size.height - d + dy); lineTo(d * 0.6f, size.height - d + dy); close() }
        val e = 2.5.dp.toPx(); val join = Stroke(e * 2.4f, join = StrokeJoin.Round); drawPath(plate(e, e * 2.2f), look.ink.copy(alpha = 0.95f), style = join); drawPath(plate(e, e * 2.2f), look.ink); drawPath(plate(e), look.ink, style = join)
        drawPath(plate(e), look.hot); drawPath(plate(e * 1.9f), Brush.verticalGradient(0f to top, 1f to bottom)); drawPath(plate(e * 1.9f).let { p -> Path().apply { addPath(p) } }, Brush.verticalGradient(0f to Color.White.copy(alpha = 0.34f), 0.46f to Color.White.copy(alpha = 0.10f), 0.47f to Color.Transparent))
    }.drawWithContent {
        drawContent(); if (big) { val u = ((clock() - 1.9f) % 5.2f) / 0.8f; if (u in 0f..1f) { val x = size.width * (-0.1f + 1.2f * u); val w = size.width * 0.05f; val l = size.height * 0.20f; val m = size.height * 0.10f; drawPath(Path().apply { moveTo((x + l).coerceIn(l, size.width - l), m); lineTo((x + l + w).coerceIn(l, size.width - l), m); lineTo((x + w - l).coerceIn(l, size.width - l), size.height - m); lineTo((x - l).coerceIn(l, size.width - l), size.height - m); close() }, Color.White.copy(alpha = 0.34f)) } }
    }.clickable(src, null, role = Role.Button, onClick = onClick).padding(horizontal = tall * 0.38f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(tall * 0.16f, Alignment.CenterHorizontally)) {
        if (icon != null) Canvas(Modifier.size(tall * (if (big) 0.42f else 0.50f))) { icon() }
        FitText(look, label, tall.value * (if (big) 0.44f else 0.32f), Modifier.weight(1f, fill = false))
    }
}
/** Le texte rétrécit jusqu'à tenir sur sa ligne. */
@Composable
internal fun FitText(look: TitleLook, text: String, sp: Float, modifier: Modifier) { var k by remember(text, sp) { mutableFloatStateOf(1f) }
    Text(text, modifier, maxLines = 1, softWrap = false, onTextLayout = { if (it.hasVisualOverflow && k > 0.45f) k *= 0.93f }, style = TextStyle(brush = Brush.verticalGradient(listOf(look.hot, look.cool)), fontFamily = look.font, fontSize = (sp * k).sp, letterSpacing = 0.03.em, shadow = Shadow(look.ink, Offset(0f, sp * 0.12f), sp * 0.12f))) }

/** Un panneau sombre au liseré clair, pour ce qui se lit sans se crier. */
internal fun Modifier.forgedPanel(look: TitleLook) = drawBehind {
    val r = androidx.compose.ui.geometry.CornerRadius(12.dp.toPx()); val e = 1.5.dp.toPx(); drawRoundRect(look.ink.copy(alpha = 0.72f), cornerRadius = r)
    drawRoundRect(Brush.verticalGradient(listOf(look.cool.copy(alpha = 0.75f), look.cool.copy(alpha = 0.18f))), Offset(e / 2f, e / 2f), Size(size.width - e, size.height - e), r, style = Stroke(e))
}
