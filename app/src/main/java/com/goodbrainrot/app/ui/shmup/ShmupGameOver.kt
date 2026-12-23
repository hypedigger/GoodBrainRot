package com.goodbrainrot.app.ui.shmup

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.Haptics
import com.goodbrainrot.app.ui.clickableNoRipple
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// Crimson Sky : écran GAME OVER et crédits de continue.

/**
 * Jeton de crédit d'arcade : pièce dorée frappée d'une étoile, ou logement vide si le crédit est dépensé.
 * [hot] = le jeton que « Continuer » va dépenser : il bat, se retourne une fois par cycle et rayonne.
 */
private fun DrawScope.drawCreditToken(c: Offset, r: Float, filled: Boolean, hot: Boolean, t: Float) {
    if (r <= 0.5f) return
    if (!filled) {
        // logement vide : un creux sombre, cerclé d'un bord qui accroche la lumière par le bas
        drawCircle(HUD_INK.copy(alpha = 0.78f), r * 0.92f, c)
        drawCircle(Brush.verticalGradient(listOf(Color(0x10FFFFFF), Color(0x5CFFFFFF)), c.y - r, c.y + r),
            r * 0.84f, c, style = Stroke(r * 0.10f))
        drawCircle(Color(0x24FFFFFF), r * 0.52f, c, style = Stroke(r * 0.05f))
        return
    }
    var flip = 1f
    var beat = 1f
    if (hot) {
        val q = (t / 2.4f) % 1f
        if (q < 0.22f) flip = abs(cos(q / 0.22f * PI.toFloat()))
        beat = 1f + 0.08f * max(0f, sin(t * 5.2f))
        // rayonnement, puis une onde qui s'élargit en s'effaçant
        val halo = r * 2.1f
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFC233).copy(alpha = 0.50f + 0.14f * sin(t * 5.2f)), Color.Transparent), c, halo), halo, c)
        val ping = (t / 1.3f) % 1f
        drawCircle(Color(0xFFFFF3A0).copy(alpha = (1f - ping) * 0.60f), r * (1.05f + 0.80f * ping), c, style = Stroke(r * 0.07f))
    }
    val rr = r * beat
    // tranche du jeton, visible quand il se retourne
    val edge = rr * 0.16f * (1f - flip)
    if (edge > 0.5f) {
        scale(max(0.12f, flip), 1f, pivot = c) {
            drawCircle(HUD_INK, rr, Offset(c.x + edge / max(0.12f, flip), c.y))
            drawCircle(Color(0xFFB06A08), rr * 0.86f, Offset(c.x + edge / max(0.12f, flip), c.y))
        }
    }
    scale(max(0.12f, flip), 1f, pivot = c) {
        drawCircle(HUD_INK, rr, c)
        drawCircle(Brush.verticalGradient(listOf(Color(0xFFFFF8C8), Color(0xFFFFD43A), Color(0xFFE0870E)), c.y - rr, c.y + rr), rr * 0.86f, c)
        drawCircle(Color(0xFFB06A08), rr * 0.63f, c, style = Stroke(rr * 0.085f))
        val star = starPath(c, rr * 0.42f)
        drawPath(star, Color(0xFFB06A08), style = Stroke(rr * 0.13f, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        drawPath(star, Color(0xFFFFF7CC))
        drawArc(Color.White.copy(alpha = 0.80f), 198f, 58f, false, Offset(c.x - rr * 0.74f, c.y - rr * 0.74f),
            Size(rr * 1.48f, rr * 1.48f), style = Stroke(rr * 0.085f, cap = StrokeCap.Round))
    }
}

/**
 * Crédits restants, montrés comme des jetons : pleins pour ceux qui restent, logements vides pour ceux déjà
 * dépensés. Ils arrivent l'un après l'autre ([appear] 0 → 1).
 */
@Composable
private fun CreditTokens(credits: Int, clock: androidx.compose.runtime.FloatState, appear: () -> Float) {
    val total = max(3, credits)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.graphicsLayer { alpha = (appear() * 1.6f).coerceIn(0f, 1f) }
    ) {
        if (credits > 0) RuledLabel(stringResource(R.string.shmup_credit), Color(0xFFFFF3A0))
        else RuledLabel(stringResource(R.string.shmup_no_credit), Color(0xFFFFA3B2))
        Canvas(modifier = Modifier.padding(top = 6.dp).size(width = (total * 54).dp, height = 50.dp)) {
            val t = clock.floatValue
            val p = appear()
            for (i in 0 until total) {
                // chaque jeton « saute » à sa place, avec un petit dépassement
                val q = (p * 1.7f - i * 0.35f).coerceIn(0f, 1f) - 1f
                val pop = 1f + 2.70f * q * q * q + 1.70f * q * q
                drawCreditToken(Offset(size.width * (i + 0.5f) / total, size.height / 2f), size.height * 0.40f * pop,
                    filled = i < credits, hot = i == credits - 1, t = t)
            }
        }
    }
}

/** Décor du GAME OVER : l'épave en feu sous la pluie, cadrée pour rester visible, et les dégradés de lisibilité. */
private fun DrawScope.drawWreckScene(art: ImageBitmap, blurred: ImageBitmap, wide: Boolean, settle: Float, t: Float) {
    val w = size.width
    val h = size.height
    // l'image arrive grossie et se pose ; ensuite elle respire à peine et dérive de quelques pixels
    val zoom = 1.05f + 0.12f * (1f - settle) + 0.012f * sin(t * 0.31f)
    val drift = sin(t * 0.23f) * w * 0.004f
    // portrait : l'avion entre le titre (haut) et les boutons (bas).
    // paysage : l'illustration (verticale) recouvrant l'écran ne montrerait qu'un gros plan flou de la dérive ;
    // on pose donc l'avion entier, net, à gauche du texte, sur un fond fait de la même image floutée.
    val f = if (wide) {
        drawArtCover(blurred, 1.1f, 0.40f, 0.55f, 0.30f, 0.50f)
        drawRect(HUD_INK.copy(alpha = 0.50f))
        val s = h / (art.height * 0.66f) * (zoom / 1.05f)
        val iw = art.width * s
        val ih = art.height * s
        val left = w * 0.29f - iw * 0.5f + drift
        val top = (h * 0.5f - 0.645f * ih).coerceIn(h - ih, 0f)
        // bords gauche et droit fondus dans le fond (calque masqué par un dégradé)
        drawContext.canvas.saveLayer(androidx.compose.ui.geometry.Rect(left, 0f, left + iw, h), androidx.compose.ui.graphics.Paint())
        translate(left, top) {
            scale(s, s, pivot = Offset.Zero) {
                drawImage(art, IntOffset.Zero, IntSize(art.width, art.height), IntOffset.Zero, IntSize(art.width, art.height),
                    filterQuality = FilterQuality.Medium)
            }
        }
        drawRect(Brush.horizontalGradient(
            0f to Color.Transparent, 0.20f to Color.Black, 0.80f to Color.Black, 1f to Color.Transparent,
            startX = left, endX = left + iw), Offset(left, 0f), Size(iw, h), blendMode = BlendMode.DstIn)
        drawContext.canvas.restore()
        ArtFrame(left, top, iw, ih)
    } else drawArtCover(art, zoom, 0.50f, 0.55f, 0.50f, 0.47f, gapBottom = 0.07f, driftX = drift)
    val u = f.w / 100f
    with(ShmupFx) {
        // les deux foyers de l'illustration (queue et fuselage)
        drawWreckFire(t, f.x(0.494f), f.y(0.468f), u)
        drawWreckFire(t + 1.9f, f.x(0.408f), f.y(0.396f), u * 0.78f)
        drawRain(t, 1f)
    }
    if (wide) {
        drawRect(Brush.horizontalGradient(
            0f to Color.Transparent, 0.45f to HUD_INK.copy(alpha = 0.62f), 1f to HUD_INK.copy(alpha = 0.86f),
            startX = w * 0.44f, endX = w * 0.80f), Offset(w * 0.44f, 0f), Size(w * 0.56f, h))
    } else {
        drawRect(Brush.verticalGradient(
            0f to HUD_INK.copy(alpha = 0.92f), 0.52f to HUD_INK.copy(alpha = 0.50f), 1f to Color.Transparent,
            startY = 0f, endY = h * 0.30f), Offset.Zero, Size(w, h * 0.30f))
        drawRect(Brush.verticalGradient(
            0f to Color.Transparent, 0.36f to HUD_INK.copy(alpha = 0.55f), 0.70f to HUD_INK.copy(alpha = 0.92f), 1f to HUD_INK,
            startY = h * 0.58f, endY = h), Offset(0f, h * 0.58f), Size(w, h * 0.42f))
    }
    // coins assombris : le regard reste sur l'avion
    drawRect(Brush.radialGradient(0.55f to Color.Transparent, 1f to Color(0x73000000), center = center, radius = hypot(w, h) / 2f))
    // orage : de loin en loin, un éclair silencieux blanchit le ciel en deux temps
    val bolt = (t / 6.4f) % 1f
    if (settle > 0.99f && bolt < 0.045f) {
        val q = bolt / 0.045f
        val a = if (q < 0.25f) 1f - q / 0.25f else if (q < 0.40f) 0f else (1f - (q - 0.40f) / 0.60f) * 0.7f
        drawRect(Color(0xFFDCE6FF).copy(alpha = 0.26f * a))
    }
    // révélation : un éclat chaud qui retombe (on sort de l'explosion du vaisseau)
    val k = 1f - settle
    if (k > 0.004f) drawRect(Color(0xFFFFD9B0).copy(alpha = (0.80f * k * k).coerceIn(0f, 1f)))
}

/**
 * Écran GAME OVER : l'illustration de l'épave occupe tout l'écran et reste vivante (feu, fumée, braises,
 * pluie, éclairs). Le titre s'écrase en haut, suivi d'un mot gentil et du score de la partie ; les crédits et
 * les deux boutons se rangent en bas — à droite en paysage.
 */
@Composable
internal fun GameOverOverlay(credits: Int, score: Int, scored: Boolean, onContinue: () -> Unit, onQuit: () -> Unit) {
    val art = shArtNow(shArt(R.drawable.cs_gameover))
    // version floutée (fond du paysage) : réduite par paliers jusqu'à quelques pixels, puis étirée au dessin
    val blurred = remember(art) {
        var b = art.asAndroidBitmap()
        for (k in 0 until 3) b = android.graphics.Bitmap.createScaledBitmap(b, max(1, b.width / 4), max(1, b.height / 4), true)
        b.asImageBitmap()
    }
    val clock = rememberFxClock()
    val scene = rememberEntrance(0, 900)
    val slam = remember { androidx.compose.animation.core.Animatable(0f) }      // titre : 0 = devant l'écran, 1 = posé
    val impact = remember { androidx.compose.animation.core.Animatable(0f) }    // 1 à l'impact, puis retombe à 0
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(320)
        slam.animateTo(1f, androidx.compose.animation.core.tween(210, easing = androidx.compose.animation.core.FastOutLinearInEasing))
        Haptics.heavy()
        impact.snapTo(1f)
        impact.animateTo(0f, androidx.compose.animation.core.tween(720, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
    }
    val wordsIn = rememberEntrance(640)
    val creditsIn = rememberEntrance(820, 520)
    val mainIn = rememberEntrance(1000, bounce = true)
    val subIn = rememberEntrance(1160)
    androidx.compose.foundation.layout.BoxWithConstraints(
        // (le fond capte les touchers : rien ne traverse vers le jeu resté dessous)
        modifier = Modifier.fillMaxSize().background(HUD_INK).clickableNoRipple { }
    ) {
        val wide = maxWidth > maxHeight
        val screenH = maxHeight
        val shake = with(androidx.compose.ui.platform.LocalDensity.current) { 5.dp.toPx() }
        Canvas(modifier = Modifier.fillMaxSize().graphicsLayer {
            // tremblement à l'impact du titre : il s'amortit jusqu'à zéro (léger grossissement : aucun bord découvert)
            val k = impact.value
            translationX = sin(k * 43f) * k * shake
            translationY = sin(k * 31f + 1f) * k * shake * 0.7f
            scaleX = 1.035f; scaleY = 1.035f
        }) {
            drawWreckScene(art, blurred, wide, scene.value, clock.floatValue)
        }
        val colW = if (wide) 300.dp else (maxWidth - 40.dp).coerceAtMost(420.dp)
        val title: @Composable () -> Unit = {
            ImpactTitle("GAME OVER", colW, if (wide) 42f else 48f, { slam.value }, { impact.value }, clock,
                top = Color(0xFFFFC9B8), bottom = Color(0xFFE2102E), glow = CRIM)
            // jamais de reproche : un mot gentil, et le score de la partie bien en vue
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.riseIn({ wordsIn.value }, from = 14.dp)) {
                val words = stringResource(R.string.shmup_nice_try)
                HudText(words, dpText(min(if (wide) 16f else 19f, (colW.value - 12f) / (words.length * 0.60f))), Color.White, Color(0xFFFFB9C8))
                if (scored) {
                    Spacer(Modifier.height(if (wide) 2.dp else 6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        HudText("SCORE", dpText(if (wide) 13f else 15f), CYAN_HOT, CYAN, family = PixelHud, spacing = dpText(2f))
                        Spacer(Modifier.width(10.dp))
                        ScoreDigits(score, if (wide) 22f else 26f, Color.White, Color(0xFFB9ECFF))
                    }
                }
            }
        }
        val actions: @Composable () -> Unit = {
            CreditTokens(credits, clock) { creditsIn.value }
            Spacer(Modifier.height(if (wide) 12.dp else 18.dp))
            if (credits > 0) {
                ArcadeButton(stringResource(R.string.shmup_continue), primary = true, icon = ArcIcon.NEXT, clock = clock,
                    modifier = Modifier.width(colW.coerceAtMost(330.dp)).riseIn({ mainIn.value }),
                    enabled = { mainIn.value > 0.6f }, onClick = onContinue)
                Spacer(Modifier.height(10.dp))
                ArcadeButton(stringResource(R.string.shmup_give_up), primary = false, icon = ArcIcon.NONE, clock = clock,
                    modifier = Modifier.widthIn(min = 176.dp, max = colW).riseIn({ subIn.value }),
                    enabled = { subIn.value > 0.6f }, onClick = onQuit)
            } else {
                ArcadeButton(stringResource(R.string.shmup_finish), primary = true, icon = ArcIcon.NEXT, clock = clock,
                    modifier = Modifier.width(colW.coerceAtMost(330.dp)).riseIn({ mainIn.value }),
                    enabled = { mainIn.value > 0.6f }, onClick = onQuit)
            }
        }
        val safe = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
        if (wide) {
            Row(modifier = safe.padding(end = 30.dp), horizontalArrangement = Arrangement.End) {
                Column(
                    modifier = Modifier.width(colW).fillMaxHeight(),
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    title()
                    Spacer(Modifier.height(8.dp))
                    actions()
                }
            }
        } else {
            Column(modifier = safe.padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(screenH * 0.055f))
                title()
                Spacer(Modifier.weight(1f))
                actions()
                Spacer(Modifier.height(26.dp))
            }
        }
    }
}
