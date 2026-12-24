package com.goodbrainrot.app.ui.shmup

import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.ui.ArtImage
import com.goodbrainrot.app.ui.clickableNoRipple
import kotlin.math.sin

// Crimson Sky : affichage pendant la partie (score, vies, bombes, alertes, bannières).

/**
 * Texte du HUD : dégradé vertical, contour sombre arrondi et ombre portée — lisible sur tous les décors.
 * (BasicText : le Text Material imposerait sa couleur par-dessus le dégradé.)
 */
@Composable
internal fun HudText(
    text: String, size: androidx.compose.ui.unit.TextUnit, top: Color, bottom: Color,
    modifier: Modifier = Modifier, family: FontFamily = Arcade,
    spacing: androidx.compose.ui.unit.TextUnit = 0.sp, alpha: Float = 1f
) {
    val outline = with(androidx.compose.ui.platform.LocalDensity.current) { (size.value * 0.17f).dp.toPx() }
    Box(modifier) {
        androidx.compose.foundation.text.BasicText(
            text = text, maxLines = 1, softWrap = false,
            style = androidx.compose.ui.text.TextStyle(
                color = HUD_INK.copy(alpha = 0.92f * alpha), fontFamily = family, fontSize = size, letterSpacing = spacing,
                drawStyle = Stroke(width = outline, join = androidx.compose.ui.graphics.StrokeJoin.Round)
            )
        )
        androidx.compose.foundation.text.BasicText(
            text = text, maxLines = 1, softWrap = false,
            style = androidx.compose.ui.text.TextStyle(
                brush = Brush.verticalGradient(listOf(top, bottom)), alpha = alpha,
                fontFamily = family, fontSize = size, letterSpacing = spacing,
                shadow = androidx.compose.ui.graphics.Shadow(Color(0x99000000), Offset(0f, outline * 0.9f), outline)
            )
        )
    }
}

/** Nombre à chiffres de largeur fixe (le score ne tremble pas quand il défile) ; zéros de tête estompés. */
@Composable
private fun HudNumber(value: Int, digits: Int, size: androidx.compose.ui.unit.TextUnit, top: Color, bottom: Color) {
    val text = value.coerceAtLeast(0).toString().padStart(digits, '0')
    val lead = text.indexOfFirst { it != '0' }.let { if (it < 0) text.length - 1 else it }
    Row {
        text.forEachIndexed { i, ch ->
            Box(modifier = Modifier.width((size.value * 0.66f).dp), contentAlignment = Alignment.Center) {
                HudText(ch.toString(), size, top, bottom, alpha = if (i < lead) 0.38f else 1f)
            }
        }
    }
}

@Composable
internal fun ShmupHud(score: Int, lives: Int, mult: Int, power: Int, bombs: Int, coins: Int, level: Int, mode: ShMode, bossFrac: Float) {
    val boss = bossFrac >= 0f
    // Hors boss, le bloc de gauche se range à droite du bouton retour ; face au boss, la barre de vie
    // occupe la première ligne et tout le HUD descend dessous.
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = if (boss) 54.dp else 9.dp, start = if (boss) 14.dp else 62.dp, end = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            // étiquette de niveau
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0x99090613))
                    .border(1.dp, CYAN.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                androidx.compose.foundation.text.BasicText(
                    text = if (level >= 6) "STAGE ★" else "STAGE $level/$LAST_LEVEL",
                    style = androidx.compose.ui.text.TextStyle(color = CYAN, fontFamily = PixelHud, fontSize = 11.sp, letterSpacing = 1.4.sp)
                )
            }
            Box(modifier = Modifier.padding(top = 1.dp)) {
                HudNumber(score, 7, 27.sp, Color.White, Color(0xFFB9ECFF))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                // pièce dessinée (pas de glyphe « $ »)
                Canvas(modifier = Modifier.size(15.dp)) {
                    val r = size.minDimension / 2f
                    drawCircle(HUD_INK, r)
                    drawCircle(Brush.verticalGradient(listOf(Color(0xFFFFF3A0), GOLD, Color(0xFFC98A12))), r * 0.84f)
                    drawCircle(Color(0xFFB07A10), r * 0.50f, style = Stroke(width = r * 0.14f))
                    drawCircle(Color.White.copy(alpha = 0.75f), r * 0.16f, center = Offset(center.x - r * 0.34f, center.y - r * 0.36f))
                }
                HudText("$coins", 16.sp, Color(0xFFFFF3A0), GOLD, modifier = Modifier.padding(start = 5.dp))
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            if (mode.scored) {
                val hot = mult >= 4
                HudText("×$mult", 28.sp, if (hot) Color(0xFFFFF7B0) else Color(0xFFFFD0E4), if (hot) Color(0xFFFFB02E) else PINK)
            }
            // Un cœur dessiné par vie, jusqu'à 9 ; au-delà de 5 ils rétrécissent pour tenir sur une ligne à 360 dp.
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                val n = if (mode.scored) lives.coerceIn(0, 9) else 1
                val hs = if (n > 5) 14.dp else 19.dp
                repeat(n) { HudHeart(Modifier.padding(start = 2.dp).size(hs)) }
                if (!mode.scored) HudText("∞", 20.sp, Color.White, Color(0xFFFFC2CE), modifier = Modifier.padding(start = 4.dp))
            }
            // Barre de POWER : 8 crans inclinés, dorés quand elle est pleine
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 5.dp)) {
                val full = power >= 8
                androidx.compose.foundation.text.BasicText(
                    text = if (full) "MAX" else "POWER",
                    style = androidx.compose.ui.text.TextStyle(
                        color = if (full) GOLD else GREEN, fontFamily = PixelHud, fontSize = 10.sp, letterSpacing = 1.2.sp,
                        shadow = androidx.compose.ui.graphics.Shadow(Color(0xCC000000), Offset(0f, 2f), 3f)
                    )
                )
                Canvas(modifier = Modifier.padding(start = 6.dp).size(width = 86.dp, height = 11.dp)) {
                    val seg = 8
                    val skew = size.height * 0.55f
                    val gap = size.width * 0.03f
                    val sw = (size.width - skew - gap * (seg - 1)) / seg
                    for (i in 0 until seg) {
                        val x0 = i * (sw + gap)
                        val path = Path().apply {
                            moveTo(x0 + skew, 0f); lineTo(x0 + skew + sw, 0f)
                            lineTo(x0 + sw, size.height); lineTo(x0, size.height); close()
                        }
                        if (i < power.coerceIn(0, seg)) {
                            val c = if (full) GOLD else GREEN
                            drawPath(path, Brush.verticalGradient(listOf(lerp(c, Color.White, 0.55f), c, lerp(c, Color.Black, 0.30f))))
                        } else {
                            drawPath(path, Color(0x66090613))
                        }
                        drawPath(path, if (i < power) HUD_INK.copy(alpha = 0.85f) else Color(0x55FFFFFF), style = Stroke(width = 1.dp.toPx()))
                    }
                }
            }
        }
    }
}

/** Cœur de vie dessiné : dégradé cramoisi, contour sombre, reflet. */
@Composable
private fun HudHeart(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width; val h = size.height
        val path = Path().apply {
            moveTo(w * 0.5f, h * 0.94f)
            cubicTo(w * -0.12f, h * 0.52f, w * 0.10f, h * -0.02f, w * 0.5f, h * 0.28f)
            cubicTo(w * 0.90f, h * -0.02f, w * 1.12f, h * 0.52f, w * 0.5f, h * 0.94f)
            close()
        }
        drawPath(path, HUD_INK, style = Stroke(width = w * 0.20f, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        drawPath(path, Brush.verticalGradient(listOf(Color(0xFFFF8FA3), CRIM, CRIM_DARK)))
        drawCircle(Color.White.copy(alpha = 0.70f), w * 0.09f, center = Offset(w * 0.30f, h * 0.30f))
    }
}

/**
 * Bombes en bas à gauche : UNE icône (carré à bords arrondis, sans compteur) par bombe disponible.
 * Toucher une icône déclenche une bombe. À zéro bombe, un emplacement grisé reste tapotable
 * (secours : sacrifice des vaisseaux-options au power 6).
 */
@Composable
internal fun BombButton(bombs: Int, onBomb: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 10.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val n = bombs.coerceIn(0, 6)
            if (n == 0) {
                BombTile(active = false, onBomb = onBomb)
            } else {
                repeat(n) { BombTile(active = true, onBomb = onBomb) }
            }
        }
    }
}

/** Une case bombe : carré à bords arrondis, icône bombe pixel-art, sans texte. */
@Composable
private fun BombTile(active: Boolean, onBomb: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val name = stringResource(R.string.shmup_bomb)
    Box(
        modifier = Modifier
            .size(52.dp)
            .semantics { contentDescription = name; role = androidx.compose.ui.semantics.Role.Button }
            .clip(shape)
            .background(if (active) GOLD.copy(alpha = 0.20f) else Color(0x16FFFFFF))
            .border(2.dp, if (active) GOLD else Color(0x44FFFFFF), shape)
            .clickableNoRipple { onBomb() },
        contentAlignment = Alignment.Center
    ) {
        // Sprite IA validé de la bombe (grisé/estompé si inactif).
        Image(
            painter = painterResource(R.drawable.cs_bomb),
            contentDescription = null,
            modifier = Modifier.size(34.dp),
            alpha = if (active) 1f else 0.4f,
            colorFilter = if (active) null else ColorFilter.tint(Color(0xFF8A8A8A), BlendMode.Modulate)
        )
    }
}

/** Bombe d'avion (aerial bomb) dessinée : ailettes en haut, corps + nez pointu, bande jaune. */
private fun DrawScope.drawAircraftBomb(active: Boolean) {
    val s = size.minDimension
    val body = if (active) Color(0xFF6E7A42) else Color(0xFF5A5A5A)
    val bodyD = if (active) Color(0xFF3E4622) else Color(0xFF3A3A3A)
    val fin = if (active) Color(0xFF8B995A) else Color(0xFF6A6A6A)
    // ailettes (haut)
    val finPath = Path().apply {
        moveTo(s * 0.22f, s * 0.05f); lineTo(s * 0.78f, s * 0.05f)
        lineTo(s * 0.63f, s * 0.32f); lineTo(s * 0.37f, s * 0.32f); close()
    }
    drawPath(finPath, fin)
    drawRect(bodyD, topLeft = Offset(s * 0.42f, s * 0.06f), size = Size(s * 0.035f, s * 0.26f))
    drawRect(bodyD, topLeft = Offset(s * 0.55f, s * 0.06f), size = Size(s * 0.035f, s * 0.26f))
    // corps + nez pointu
    val bodyPath = Path().apply {
        moveTo(s * 0.36f, s * 0.28f); lineTo(s * 0.64f, s * 0.28f)
        lineTo(s * 0.64f, s * 0.66f)
        quadraticBezierTo(s * 0.64f, s * 0.90f, s * 0.50f, s * 0.95f)
        quadraticBezierTo(s * 0.36f, s * 0.90f, s * 0.36f, s * 0.66f)
        close()
    }
    drawPath(bodyPath, body)
    drawRect(GOLD, topLeft = Offset(s * 0.36f, s * 0.42f), size = Size(s * 0.28f, s * 0.07f))     // bande jaune
    drawRect(Color.White.copy(alpha = 0.5f), topLeft = Offset(s * 0.40f, s * 0.30f), size = Size(s * 0.035f, s * 0.34f)) // reflet
}

@Composable
internal fun IntroOverlay(level: Int, durationS: Float) {
    val hidden = level >= 6
    // horloge du « GET READY » en feu (secousse de la carte et flash au moment du choc)
    val clock = if (hidden) null else rememberGetReadyClock(durationS)
    val shakeAmp = with(androidx.compose.ui.platform.LocalDensity.current) { 9.dp.toPx() }
    // Illustrations désormais au format portrait du téléphone → plein écran (Crop).
    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF07060F)), contentAlignment = Alignment.Center) {
        // illustration cinématique du stage + voile pour le texte
        ArtImage(shArtOrNull(shStageArt(level)), Modifier.fillMaxSize())
        Box(modifier = Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0x99000000), Color(0x22000000), Color(0x99000000)))))
        Column(horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                if (clock != null) { translationX = clock.shakeX(shakeAmp); translationY = clock.shakeY(shakeAmp) }
            }) {
            Text(if (hidden) "STAGE *" else "STAGE $level", color = Color.White, fontFamily = Arcade,
                fontSize = 20.sp,
                style = androidx.compose.ui.text.TextStyle(
                    shadow = androidx.compose.ui.graphics.Shadow(Color.Black, blurRadius = 12f)))
            Spacer(Modifier.height(12.dp))
            ChromeText(if (hidden) "TRUE LAST BOSS" else "CRIMSON SKY",
                if (hidden) listOf(Color.White, GOLD, Color(0xFF8A5400))
                else listOf(Color(0xFFFFE9B0), Color(0xFFFF5A7A), CRIM, Color(0xFF64040F)),
                if (hidden) 15.sp else 22.sp, 1.sp)
            if (hidden) {
                Text(stringResource(R.string.shmup_no_damage_so_far), color = CYAN, fontFamily = PixelHud,
                    fontSize = 18.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 20.dp, start = 16.dp, end = 16.dp),
                    style = androidx.compose.ui.text.TextStyle(
                        shadow = androidx.compose.ui.graphics.Shadow(Color.Black, blurRadius = 10f)))
            } else {
                // GET READY : lettres 3D extrudées, remplies de feu animé (voir ShmupGetReady.kt)
                if (clock != null) ShmupGetReadyFire(clock, Modifier.padding(top = 6.dp, start = 10.dp, end = 10.dp))
            }
        }
        // flash blanc plein écran au moment du choc
        if (clock != null) Canvas(Modifier.fillMaxSize()) {
            val f = clock.flash()
            if (f > 0.004f) drawRect(Color(0xFFFFF1D8).copy(alpha = f))
        }
    }
}

/**
 * Annonce d'un boss : un bandeau sombre barre l'écran, bordé de deux rubans de chantier qui défilent en
 * sens opposés, avec le mot (WARNING pour un mini-boss, DANGER pour un boss) entre deux triangles
 * d'alerte. Il s'ouvre d'un coup, clignote, et un vrai boss fait rougir les bords de l'écran.
 */
@Composable
internal fun BossWarningBanner(isBoss: Boolean) {
    val inf = androidx.compose.animation.core.rememberInfiniteTransition(label = "warn")
    val blink by inf.animateFloat(
        0f, 1f,
        androidx.compose.animation.core.InfiniteRepeatableSpec(
            androidx.compose.animation.core.tween(260, easing = androidx.compose.animation.core.LinearEasing),
            androidx.compose.animation.core.RepeatMode.Reverse
        ), label = "b"
    )
    val slide by inf.animateFloat(
        0f, 1f,
        androidx.compose.animation.core.InfiniteRepeatableSpec(
            androidx.compose.animation.core.tween(520, easing = androidx.compose.animation.core.LinearEasing)
        ), label = "s"
    )
    val open = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { open.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.55f, stiffness = 700f)) }
    val main = if (isBoss) Color(0xFFFF2E4A) else Color(0xFFFFC61A)
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (isBoss) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(Brush.radialGradient(
                    0.55f to Color.Transparent, 1f to main.copy(alpha = 0.20f + 0.22f * blink),
                    center = center, radius = size.maxDimension * 0.62f))
            }
        }
        Box(
            modifier = Modifier.fillMaxWidth().height(124.dp).graphicsLayer { scaleY = open.value.coerceAtLeast(0f); alpha = open.value.coerceIn(0f, 1f) },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val tape = 17.dp.toPx()
                drawRect(Color(0xEB0A0612))
                // lueur de la couleur d'alerte au centre du bandeau
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, main.copy(alpha = 0.16f + 0.14f * blink), Color.Transparent)))
                // deux rubans de chantier : hachures obliques qui défilent, en sens opposés
                val period = tape * 1.7f
                for (band in 0..1) {
                    val y = if (band == 0) 0f else size.height - tape
                    val shift = (if (band == 0) slide else 1f - slide) * period
                    clipRect(0f, y, size.width, y + tape) {
                        drawRect(main, Offset(0f, y), Size(size.width, tape))
                        var x = -period * 2f + shift
                        while (x < size.width + period) {
                            val path = Path().apply {
                                moveTo(x, y + tape); lineTo(x + tape * 0.85f, y)
                                lineTo(x + tape * 0.85f + period * 0.5f, y); lineTo(x + period * 0.5f, y + tape); close()
                            }
                            drawPath(path, HUD_INK)
                            x += period
                        }
                        drawRect(Color.White.copy(alpha = 0.22f), Offset(0f, y), Size(size.width, tape * 0.22f))
                    }
                }
                drawRect(Color.White.copy(alpha = 0.75f), Offset(0f, tape), Size(size.width, 1.5.dp.toPx()))
                drawRect(Color.White.copy(alpha = 0.75f), Offset(0f, size.height - tape - 1.5.dp.toPx()), Size(size.width, 1.5.dp.toPx()))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                AlertTriangle(main, Modifier.size(34.dp))
                HudText(
                    if (isBoss) "DANGER" else "WARNING", 40.sp, Color.White, main,
                    modifier = Modifier.padding(horizontal = 12.dp), spacing = 4.sp, alpha = 0.60f + 0.40f * blink
                )
                AlertTriangle(main, Modifier.size(34.dp))
            }
        }
    }
}

/** Triangle d'alerte dessiné (point d'exclamation compris). */
@Composable
private fun AlertTriangle(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width; val h = size.height
        val tri = Path().apply { moveTo(w * 0.5f, h * 0.08f); lineTo(w * 0.96f, h * 0.90f); lineTo(w * 0.04f, h * 0.90f); close() }
        drawPath(tri, HUD_INK, style = Stroke(width = w * 0.22f, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        drawPath(tri, color, style = Stroke(width = w * 0.10f, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        drawPath(tri, color)
        drawRoundRect(HUD_INK, Offset(w * 0.445f, h * 0.36f), Size(w * 0.11f, h * 0.28f), CornerRadius(w * 0.05f, w * 0.05f))
        drawCircle(HUD_INK, w * 0.065f, Offset(w * 0.5f, h * 0.76f))
    }
}

/**
 * Bandeau « STAGE CLEAR » / « PERFECT » pendant l'envol du vaisseau : il s'écrase à l'écran (éclair, éclats),
 * puis respire. PERFECT : des rayons dorés tournent derrière lui.
 */
@Composable
internal fun CenterBanner(text: String, color: Color) {
    // Sprite IA valide pour PERFECT et STAGE CLEAR (sinon texte).
    val perfect = text == "PERFECT"
    val sprite = when {
        perfect -> R.drawable.cs_perfect
        text.contains("CLEAR") -> R.drawable.cs_stgclr
        else -> 0
    }
    val clock = rememberFxClock()
    val slam = remember { androidx.compose.animation.core.Animatable(0f) }
    val impact = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        slam.animateTo(1f, androidx.compose.animation.core.tween(200, easing = androidx.compose.animation.core.FastOutLinearInEasing))
        impact.snapTo(1f)
        impact.animateTo(0f, androidx.compose.animation.core.tween(700, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
    }
    Box(modifier = Modifier.fillMaxSize().drawBehind {
        val t = clock.floatValue
        val on = slam.value.coerceIn(0f, 1f)
        with(ShmupFx) {
            if (perfect) drawSunRays(t, center.x, center.y, size.minDimension * 0.95f, Color(0xFFFFE08A), 0.30f * on, 14, 10f)
            drawGlow(center.x, center.y, size.minDimension * 0.62f, 0.26f * on)
            drawStampBurst(center.x, center.y, size.minDimension * 0.30f, if (perfect) Color(0xFFFFE94A) else Color(0xFF6CE8FF), impact.value)
        }
    }, contentAlignment = Alignment.Center) {
        val layer = Modifier.graphicsLayer {
            val on = slam.value
            val s = (3.2f - 2.2f * on + 0.08f * impact.value) * (1f + 0.015f * sin(clock.floatValue * 3f))
            scaleX = s; scaleY = s
            alpha = (on * 2.5f).coerceIn(0f, 1f)
        }
        if (sprite != 0) {
            Image(painter = painterResource(sprite), contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth(0.9f).fillMaxHeight(0.6f).then(layer))
        } else {
            Text(text, color = color, fontFamily = PixelHud,
                fontWeight = FontWeight.ExtraBold, fontSize = 44.sp, textAlign = TextAlign.Center, modifier = layer)
        }
    }
}
