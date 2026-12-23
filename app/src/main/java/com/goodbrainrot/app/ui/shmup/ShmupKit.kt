package com.goodbrainrot.app.ui.shmup

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.audio.SoundEngine
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// Crimson Sky : pièces communes aux écrans de fin (horloge, entrées, titres, boutons d'arcade).

/** Horloge des effets, en secondes. Elle n'est lue qu'en phase de dessin : aucune recomposition par image. */
@Composable
internal fun rememberFxClock(): androidx.compose.runtime.FloatState {
    val t = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) withFrameNanos { now ->
            if (last != 0L && !shmupAppPaused) t.floatValue += ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
            last = now
        }
    }
    return t
}

/** Entrée en scène : passe de 0 à 1 après [delayMs] (en dépassant un peu si [bounce]), puis y reste. */
@Composable
internal fun rememberEntrance(delayMs: Int, durMs: Int = 380, bounce: Boolean = false): androidx.compose.runtime.State<Float> {
    val a = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(delayMs.toLong())
        if (bounce) a.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.52f, stiffness = 420f))
        else a.animateTo(1f, androidx.compose.animation.core.tween(durMs, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    return a.asState()
}

/** L'élément monte à sa place en apparaissant, au fil de son entrée [p] (0 → 1). */
internal fun Modifier.riseIn(p: () -> Float, from: androidx.compose.ui.unit.Dp = 28.dp): Modifier = graphicsLayer {
    val v = p()
    alpha = v.coerceIn(0f, 1f)
    translationY = (1f - v) * from.toPx()
}

/** Placement d'une illustration plein écran : coin haut-gauche et taille affichée, en pixels. */
internal class ArtFrame(val left: Float, val top: Float, val w: Float, val h: Float) {
    fun x(fx: Float) = left + fx * w
    fun y(fy: Float) = top + fy * h
}

/**
 * Dessine [art] en couvrant tout l'écran, grossie de [zoom] (≥ 1), et amène le point ([focusX], [focusY])
 * de l'image au point ([atX], [atY]) de l'écran (en fractions) : on choisit ce que le texte laisse voir.
 * [gapBottom] = part de la hauteur qu'on accepte de laisser sans image en bas (sous un dégradé opaque).
 */
internal fun DrawScope.drawArtCover(
    art: ImageBitmap, zoom: Float, focusX: Float, focusY: Float, atX: Float, atY: Float,
    gapBottom: Float = 0f, driftX: Float = 0f
): ArtFrame {
    val s = max(size.width / art.width, size.height / art.height) * zoom
    val iw = art.width * s
    val ih = art.height * s
    val left = (atX * size.width - focusX * iw + driftX).coerceIn(size.width - iw, 0f)
    val top = (atY * size.height - focusY * ih).coerceIn(size.height * (1f - gapBottom) - ih, 0f)
    translate(left, top) {
        scale(s, s, pivot = Offset.Zero) {
            drawImage(art, IntOffset.Zero, IntSize(art.width, art.height), IntOffset.Zero, IntSize(art.width, art.height),
                filterQuality = FilterQuality.Medium)
        }
    }
    return ArtFrame(left, top, iw, ih)
}

/**
 * Titre qui s'écrase à l'écran : il arrive de devant ([slam] 0 → 1), frappe ([impact] saute à 1 puis
 * retombe à 0 : éclair blanc, trait de lumière), puis sa lueur respire sans fin.
 */
@Composable
internal fun ImpactTitle(
    text: String, width: androidx.compose.ui.unit.Dp, maxSize: Float,
    slam: () -> Float, impact: () -> Float, clock: androidx.compose.runtime.FloatState,
    top: Color, bottom: Color, glow: Color, glowGain: Float = 1f
) {
    // la taille s'ajuste à la largeur disponible : jamais de lettre coupée
    val fs = min(maxSize, (width.value - 12f) / (text.length * 0.74f))
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.width(width).height((fs * 1.72f).dp).drawBehind {
            val on = slam().coerceIn(0f, 1f)
            if (on <= 0.01f) return@drawBehind
            val k = impact()
            val t = clock.floatValue
            val c = Offset(size.width / 2f, size.height * 0.50f)
            // lueur : un ovale doux derrière les lettres
            val r = size.width * 0.60f
            scale(1f, size.height * 0.95f / r, pivot = c) {
                drawCircle(Brush.radialGradient(
                    listOf(glow.copy(alpha = on * glowGain * (0.30f + 0.07f * sin(t * 2.1f) + 0.40f * k)), Color.Transparent), c, r), r, c)
            }
            // onde de choc : un trait de lumière file de part et d'autre du titre
            if (k > 0.01f) {
                val half = size.width * (0.18f + 0.80f * (1f - k))
                val th = 3.dp.toPx()
                drawRect(
                    Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = k), Color.Transparent), c.x - half, c.x + half),
                    Offset(c.x - half, c.y - th / 2f), Size(half * 2f, th))
            }
            // filet sous le titre : il s'ouvre depuis le centre à l'impact, et reste
            val open = on * (1f - k)
            val y = size.height * 0.955f
            val half = size.width * 0.40f * open
            if (half > 1f) {
                drawRect(
                    Brush.horizontalGradient(listOf(Color.Transparent, bottom.copy(alpha = 0.95f), Color.Transparent), c.x - half, c.x + half),
                    Offset(c.x - half, y - 1.dp.toPx()), Size(half * 2f, 2.dp.toPx()))
                val d = 4.5f.dp.toPx() * open
                val gem = Path().apply { moveTo(c.x - d, y); lineTo(c.x, y - d); lineTo(c.x + d, y); lineTo(c.x, y + d); close() }
                drawPath(gem, HUD_INK, style = Stroke(3.dp.toPx(), join = androidx.compose.ui.graphics.StrokeJoin.Round))
                drawPath(gem, lerp(bottom, Color.White, 0.55f))
            }
        }
    ) {
        Box(modifier = Modifier.graphicsLayer {
            val on = slam()
            val s = 3.4f - 2.4f * on + 0.06f * impact()
            scaleX = s; scaleY = s
            alpha = (on * 2.5f).coerceIn(0f, 1f)
        }) {
            HudText(text, dpText(fs), top, bottom, spacing = dpText(2f))
            // éclair : à l'impact, le titre est blanc
            Box(modifier = Modifier.graphicsLayer { val k = impact(); alpha = k * k }) {
                HudText(text, dpText(fs), Color.White, Color.White, spacing = dpText(2f))
            }
        }
    }
}

/** Petit libellé centré entre deux filets qui s'estompent vers l'extérieur. */
@Composable
internal fun RuledLabel(text: String, color: Color, sizeDp: Float = 13f) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        for (side in 0..1) {
            if (side == 1) {
                androidx.compose.foundation.text.BasicText(
                    text = text, maxLines = 1, softWrap = false,
                    modifier = Modifier.padding(horizontal = 10.dp),
                    style = androidx.compose.ui.text.TextStyle(
                        color = color, fontFamily = PixelHud, fontSize = dpText(sizeDp), letterSpacing = dpText(3f),
                        shadow = androidx.compose.ui.graphics.Shadow(Color(0xE6000000), Offset(0f, 2f), 5f)
                    )
                )
            }
            Canvas(modifier = Modifier.size(width = 34.dp, height = 8.dp)) {
                val y = size.height / 2f
                val inner = if (side == 0) size.width else 0f       // bout tourné vers le libellé
                val outer = size.width - inner
                drawLine(Brush.horizontalGradient(listOf(color.copy(alpha = 0.85f), Color.Transparent), inner, outer),
                    Offset(inner, y), Offset(outer, y), strokeWidth = 1.5f.dp.toPx(), cap = StrokeCap.Round)
                drawCircle(color, 2.dp.toPx(), Offset(if (side == 0) inner - 2.dp.toPx() else inner + 2.dp.toPx(), y))
            }
        }
    }
}

/** Étoile à cinq branches centrée en [c], de rayon [r]. */
internal fun starPath(c: Offset, r: Float, inner: Float = 0.42f): Path = Path().apply {
    for (k in 0 until 10) {
        val a = -PI.toFloat() / 2f + k * PI.toFloat() / 5f
        val rr = if (k % 2 == 0) r else r * inner
        val x = c.x + cos(a) * rr
        val y = c.y + sin(a) * rr
        if (k == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

internal enum class ArcIcon { NONE, NEXT, REPLAY, MENU }

/** Icône dessinée d'un bouton : doubles chevrons (qui avancent), flèche circulaire, ou trois barres. */
private fun DrawScope.drawArcIcon(icon: ArcIcon, color: Color, t: Float) {
    val w = size.width
    val h = size.height
    when (icon) {
        ArcIcon.NEXT -> {
            val nudge = w * 0.06f * sin(t * 5.2f)
            for (k in 0..1) {
                val x = k * w * 0.42f + nudge
                val p = Path().apply {
                    moveTo(x, h * 0.14f); lineTo(x + w * 0.24f, h * 0.14f); lineTo(x + w * 0.56f, h * 0.50f)
                    lineTo(x + w * 0.24f, h * 0.86f); lineTo(x, h * 0.86f); lineTo(x + w * 0.32f, h * 0.50f); close()
                }
                drawPath(p, color.copy(alpha = color.alpha * (if (k == 0) 0.50f else 1f)))
            }
        }
        ArcIcon.REPLAY -> {
            val r = w * 0.33f
            val end = 232f                               // l'arc part d'en haut à droite et s'arrête en haut à gauche
            drawArc(color, -48f, end + 48f - 14f, false, Offset(center.x - r, center.y - r), Size(r * 2f, r * 2f),
                style = Stroke(w * 0.15f, cap = StrokeCap.Round))
            val a = end * PI.toFloat() / 180f
            val px = center.x + cos(a) * r
            val py = center.y + sin(a) * r
            val tx = -sin(a); val ty = cos(a)            // sens de rotation (horaire)
            val head = Path().apply {
                moveTo(px + tx * w * 0.30f, py + ty * w * 0.30f)
                lineTo(px + cos(a) * w * 0.24f - tx * w * 0.06f, py + sin(a) * w * 0.24f - ty * w * 0.06f)
                lineTo(px - cos(a) * w * 0.24f - tx * w * 0.06f, py - sin(a) * w * 0.24f - ty * w * 0.06f)
                close()
            }
            drawPath(head, color)
        }
        ArcIcon.MENU -> {
            for (k in 0..2) {
                val y = h * (0.24f + 0.26f * k)
                drawLine(color, Offset(w * 0.12f, y), Offset(w * 0.88f, y), strokeWidth = h * 0.13f, cap = StrokeCap.Round)
            }
        }
        ArcIcon.NONE -> {}
    }
}

/**
 * Plaque d'un bouton de fin : parallélogramme incliné comme les crans du HUD, posé sur un socle (la tranche
 * de la plaque). [press] 0 → 1 : la plaque s'enfonce dans son socle et s'assombrit.
 */
private fun DrawScope.drawArcadePlate(primary: Boolean, depth: Float, press: Float, t: Float) {
    val w = size.width
    val fh = size.height - depth
    val skew = fh * 0.24f
    val inset = 2.dp.toPx()
    fun plate(dy: Float) = Path().apply {
        moveTo(skew + inset, dy + inset); lineTo(w - inset, dy + inset)
        lineTo(w - skew - inset, dy + fh - inset); lineTo(inset, dy + fh - inset); close()
    }
    val down = depth * 0.8f * press
    val face = plate(down)
    val base = plate(depth)
    val round = androidx.compose.ui.graphics.StrokeJoin.Round
    val top = down + inset
    val bot = down + fh - inset
    if (primary) {
        // la plaque rayonne : halo doré qui respire, et se tasse quand on appuie
        val g = (0.78f + 0.22f * sin(t * 3.1f)) * (1f - 0.55f * press)
        val c = Offset(w / 2f, down + fh / 2f)
        val r = w * 0.60f
        scale(1f, fh * 1.25f / r, pivot = c) {
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFB52E).copy(alpha = 0.46f * g), Color.Transparent), c, r), r, c)
        }
    }
    // contour sombre commun à la plaque et à son socle
    val out = (if (primary) 3.5f else 2.5f).dp.toPx()
    drawPath(base, HUD_INK, style = Stroke(out * 2f, join = round))
    drawPath(base, HUD_INK)
    drawPath(face, HUD_INK, style = Stroke(out * 2f, join = round))
    // socle
    val side = if (primary) Brush.verticalGradient(listOf(Color(0xFFC06A0A), Color(0xFF6E3503)), depth, depth + fh)
               else Brush.verticalGradient(listOf(Color(0xFF2A1630), Color(0xFF0D0714)), depth, depth + fh)
    drawPath(base, side)
    drawPath(base, side, style = Stroke(1.5f.dp.toPx(), join = round))
    // face
    val faceBrush = if (primary) Brush.verticalGradient(0f to Color(0xFFFFFAD2), 0.40f to Color(0xFFFFDD48), 1f to Color(0xFFFF9A1A), startY = top, endY = bot)
                    else Brush.verticalGradient(listOf(Color(0xF5452648), Color(0xF51C0E26)), top, bot)
    drawPath(face, faceBrush)
    drawPath(face, faceBrush, style = Stroke(2.dp.toPx(), join = round))
    clipPath(face) {
        if (primary) {
            // reflet du haut
            drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.42f), Color.White.copy(alpha = 0.02f)), top, top + fh * 0.48f),
                Offset(0f, top), Size(w, fh * 0.48f))
            // un éclat balaie la plaque, une fois par cycle
            val q = (t / 2.6f) % 1f
            if (q < 0.30f) {
                val k = q / 0.30f
                val x = -w * 0.25f + k * w * 1.45f
                val bw = w * 0.12f
                val lean = skew * 1.7f
                val band = Path().apply { moveTo(x + lean, top); lineTo(x + lean + bw, top); lineTo(x + bw, bot); lineTo(x, bot); close() }
                drawPath(band, Color.White.copy(alpha = 0.55f * sin(k * PI.toFloat())))
            }
        }
        // liseré intérieur : vif en haut, il s'éteint vers le bas
        val rim = if (primary) Color.White else Color(0xFFFF9DB4)
        drawPath(face, Brush.verticalGradient(
            listOf(rim.copy(alpha = if (primary) 0.92f else 0.85f), rim.copy(alpha = if (primary) 0.08f else 0.28f)), top, bot),
            style = Stroke(3.dp.toPx()))
        // enfoncée, la plaque s'assombrit dans sa propre teinte (un voile noir la ternirait en olive)
        if (press > 0.01f) drawRect((if (primary) Color(0xFF8A3A00) else Color.Black).copy(alpha = 0.26f * press))
    }
}

/**
 * Bouton des écrans de fin. [primary] : grande plaque dorée qui rayonne, balayée par un éclat, pour l'action
 * attendue ; sinon petite plaque sombre à liseré, discrète. Sous le doigt la plaque s'enfonce, puis remonte.
 * Le libellé rétrécit s'il le faut pour tenir dans la largeur donnée.
 */
@Composable
internal fun ArcadeButton(
    label: String, primary: Boolean, icon: ArcIcon, clock: androidx.compose.runtime.FloatState,
    modifier: Modifier = Modifier, enabled: () -> Boolean = { true }, onClick: () -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    val press = animateFloatAsState(
        if (pressed) 1f else 0f, androidx.compose.animation.core.tween(if (pressed) 50 else 220), label = "press")
    val click = androidx.compose.runtime.rememberUpdatedState(onClick)
    val ok = androidx.compose.runtime.rememberUpdatedState(enabled)
    val faceH = if (primary) 58f else 42f
    val depth = if (primary) 7f else 4f
    val base = if (primary) 23f else 15f
    val iconDp = if (icon == ArcIcon.NONE) 0f else if (primary) 22f else 14f
    val gap = if (icon == ArcIcon.NONE) 0f else if (primary) 11f else 8f
    val padH = if (primary) 22f else 16f
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier = modifier
            .height((faceH + depth).dp)
            .semantics(mergeDescendants = true) {
                role = androidx.compose.ui.semantics.Role.Button
                this.onClick(action = { if (ok.value()) { click.value(); true } else false })
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = { if (ok.value()) { pressed = true; tryAwaitRelease(); pressed = false } },
                    onTap = { if (ok.value()) { SoundEngine.playUi(); click.value() } }
                )
            }
            .graphicsLayer { val s = 1f - 0.035f * press.value; scaleX = s; scaleY = s }
            .drawBehind { drawArcadePlate(primary, depth.dp.toPx(), press.value, clock.floatValue) },
        contentAlignment = Alignment.TopCenter
    ) {
        val room = if (constraints.hasBoundedWidth) maxWidth.value - padH * 2f - iconDp - gap else Float.MAX_VALUE
        val fs = min(base, room / (label.length * 0.74f)).coerceAtLeast(11f)
        val ink = if (primary) HUD_INK else Color(0xFFFFE6EC)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.height(faceH.dp).padding(horizontal = padH.dp)
                .graphicsLayer { translationY = depth.dp.toPx() * 0.8f * press.value }
        ) {
            androidx.compose.foundation.text.BasicText(
                text = label, maxLines = 1, softWrap = false,
                style = androidx.compose.ui.text.TextStyle(
                    color = ink, fontFamily = if (primary) Arcade else PixelHud, fontSize = dpText(fs),
                    letterSpacing = dpText(if (primary) 1.2f else 1.6f),
                    // texte « frappé » dans la plaque dorée ; simple ombre portée sur la plaque sombre
                    shadow = if (primary) androidx.compose.ui.graphics.Shadow(Color(0x8CFFFFFF), Offset(0f, 2.5f), 0.5f)
                             else androidx.compose.ui.graphics.Shadow(Color(0xCC000000), Offset(0f, 2f), 3f)
                )
            )
            if (icon != ArcIcon.NONE) {
                Canvas(modifier = Modifier.padding(start = gap.dp).size(iconDp.dp)) { drawArcIcon(icon, ink, clock.floatValue) }
            }
        }
    }
}

/** Étiquette discrète (mode de jeu), dans le style de l'étiquette de niveau du HUD. */
@Composable
internal fun ModeChip(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xB3090613))
            .border(1.dp, CYAN.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
            .padding(horizontal = 9.dp, vertical = 3.dp)
    ) {
        androidx.compose.foundation.text.BasicText(
            text = text, maxLines = 1, softWrap = false,
            style = androidx.compose.ui.text.TextStyle(color = CYAN, fontFamily = PixelHud, fontSize = dpText(11f), letterSpacing = dpText(1.4f))
        )
    }
}

/** Score en chiffres de largeur fixe (colonnes alignées d'une ligne à l'autre), zéros de tête estompés. */
@Composable
internal fun ScoreDigits(value: Int, sizeDp: Float, top: Color, bottom: Color, big: Boolean = false) {
    val text = value.coerceAtLeast(0).toString().padStart(7, '0')
    val lead = text.indexOfFirst { it != '0' }.let { if (it < 0) text.length - 1 else it }
    Row {
        text.forEachIndexed { i, ch ->
            Box(modifier = Modifier.width((sizeDp * 0.66f).dp), contentAlignment = Alignment.Center) {
                val a = if (i < lead) 0.32f else 1f
                if (big) BigDigit(ch.toString(), sizeDp, if (i < lead) Color(0xFF5C5076) else top, if (i < lead) Color(0xFF342A49) else bottom)
                else androidx.compose.foundation.text.BasicText(
                    text = ch.toString(), maxLines = 1, softWrap = false,
                    style = androidx.compose.ui.text.TextStyle(
                        brush = Brush.verticalGradient(listOf(top, bottom)), alpha = a, fontFamily = Arcade, fontSize = dpText(sizeDp),
                        shadow = androidx.compose.ui.graphics.Shadow(Color(0xCC000000), Offset(0f, 2f), 3f)
                    )
                )
            }
        }
    }
}

/** Grand chiffre du score vedette : contour sombre net, relief porté vers le bas, face en dégradé. */
@Composable
private fun BigDigit(ch: String, sizeDp: Float, top: Color, bottom: Color) {
    val outline = with(androidx.compose.ui.platform.LocalDensity.current) { (sizeDp * 0.15f).dp.toPx() }
    val stroke = androidx.compose.ui.text.TextStyle(
        color = HUD_INK, fontFamily = Arcade, fontSize = dpText(sizeDp),
        drawStyle = Stroke(width = outline, join = androidx.compose.ui.graphics.StrokeJoin.Round)
    )
    Box {
        androidx.compose.foundation.text.BasicText(ch, maxLines = 1, softWrap = false, style = stroke,
            modifier = Modifier.offset(y = (sizeDp * 0.07f).dp))
        androidx.compose.foundation.text.BasicText(ch, maxLines = 1, softWrap = false, style = stroke)
        androidx.compose.foundation.text.BasicText(ch, maxLines = 1, softWrap = false,
            style = androidx.compose.ui.text.TextStyle(
                brush = Brush.verticalGradient(listOf(top, bottom)), fontFamily = Arcade, fontSize = dpText(sizeDp)))
    }
}
