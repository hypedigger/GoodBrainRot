package com.goodbrainrot.app.ui.shmup

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.Haptics
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.ui.clickableNoRipple
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.launch

// Crimson Sky : écrans de félicitations et logo final.

/**
 * Écran logo « un jeu GoodBrainRot » (après l'image de fin) : la mascotte rebondit en scène devant des
 * rayons qui tournent, puis un grand bouton mène aux scores (un toucher n'importe où aussi).
 */
@Composable
internal fun OutroLogoScreen(onDone: () -> Unit) {
    val clock = rememberFxClock()
    val mascotIn = rememberEntrance(150, bounce = true)
    val textIn = rememberEntrance(520)
    val buttonIn = rememberEntrance(900, bounce = true)
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier = Modifier.fillMaxSize().background(HUD_INK).clickableNoRipple { if (buttonIn.value > 0.6f) onDone() }
            .drawBehind {
                val t = clock.floatValue
                val c = Offset(size.width / 2f, size.height * 0.40f)
                with(ShmupFx) {
                    drawSunRays(t, c.x, c.y, hypot(size.width, size.height) * 0.62f, Color(0xFFFF7AB0), (0.20f + 0.05f * sin(t * 1.3f)) * mascotIn.value.coerceIn(0f, 1f), 16, 6f)
                    drawGlow(c.x, c.y, size.minDimension * 0.55f, 0.30f * mascotIn.value.coerceIn(0f, 1f))
                    drawRisingSparks(t, Color(0xFFFFD0E4), 0.8f, 18)
                    drawScanlines(t, 0.08f)
                }
            }
    ) {
        val side = min(maxWidth.value * 0.50f, maxHeight.value * 0.40f)
        val boxW = maxWidth
        val boxH = maxHeight
        Column(
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.weight(1f))
            Image(
                painter = painterResource(R.drawable.cs_mascot), colorFilter = if (com.goodbrainrot.app.ui.ZombieState.active.value) com.goodbrainrot.app.ui.ZombieState.green else null,
                contentDescription = null,
                modifier = Modifier.size(side.dp).graphicsLayer {
                    val p = mascotIn.value
                    alpha = (p * 2f).coerceIn(0f, 1f)
                    val s = (0.3f + 0.7f * p) * (1f + 0.02f * sin(clock.floatValue * 2.2f))
                    scaleX = s; scaleY = s
                    rotationZ = (1f - p) * -18f + 2.5f * sin(clock.floatValue * 1.4f)
                }.clip(RoundedCornerShape(24.dp))
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.riseIn({ textIn.value }, from = 16.dp)) {
                Text(stringResource(R.string.shmup_a_game_by), color = Color(0xFFCDBFDB), fontFamily = PixelHud, fontSize = dpText(15f),
                    modifier = Modifier.padding(top = 14.dp))
                HudText("GOODBRAINROT", dpText(min(28f, (boxW.value - 60f) / (12f * 0.74f))), Color.White, Color(0xFFF48FB8), spacing = dpText(2f))
            }
            Spacer(Modifier.weight(1f))
            ArcadeButton(stringResource(R.string.shmup_continue), primary = true, icon = ArcIcon.NEXT, clock = clock,
                modifier = Modifier.width(300.dp.coerceAtMost(boxW - 40.dp)).riseIn({ buttonIn.value }), enabled = { buttonIn.value > 0.6f }, onClick = onDone)
            Spacer(Modifier.height(if (boxH < 420.dp) 12.dp else 26.dp))
        }
    }
}

/**
 * Fin du jeu (tous les niveaux terminés, ou le vrai boss final battu) : l'illustration de victoire occupe
 * tout l'écran sous des rayons de soleil qui tournent, des feux d'artifice et des confettis ; le titre
 * s'écrase, le vaisseau du joueur parade, le score défile jusqu'à sa valeur et le bouton arrive.
 * En paysage : l'illustration à gauche, le texte à droite.
 */
@Composable
internal fun CongratsOverlay(score: Int, scored: Boolean, shipImg: ImageBitmap, trueEnd: Boolean, onContinue: () -> Unit) {
    val art = shArtNow(shArt(R.drawable.cs_victory))
    // version floutée (fond du paysage) : réduite par paliers jusqu'à quelques pixels, puis étirée au dessin
    val blurred = remember(art) {
        var b = art.asAndroidBitmap()
        for (k in 0 until 3) b = android.graphics.Bitmap.createScaledBitmap(b, max(1, b.width / 4), max(1, b.height / 4), true)
        b.asImageBitmap()
    }
    val clock = rememberFxClock()
    val scene = rememberEntrance(0, 1100)
    val slam = remember { androidx.compose.animation.core.Animatable(0f) }
    val impact = remember { androidx.compose.animation.core.Animatable(0f) }
    val roll = remember { androidx.compose.animation.core.Animatable(0f) }      // tonneau du vaisseau à l'impact
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(520)
        slam.animateTo(1f, androidx.compose.animation.core.tween(220, easing = androidx.compose.animation.core.FastOutLinearInEasing))
        Haptics.heavy()
        launch { roll.snapTo(1f); roll.animateTo(0f, androidx.compose.animation.core.tween(800, easing = androidx.compose.animation.core.LinearEasing)) }
        impact.snapTo(1f)
        impact.animateTo(0f, androidx.compose.animation.core.tween(750, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
    }
    val subIn = rememberEntrance(980)
    val heroIn = rememberEntrance(1300)
    val buttonIn = rememberEntrance(2100, bounce = true)
    val count = remember { androidx.compose.animation.core.Animatable(0f) }
    val pop = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(score, scored) {
        if (!scored || score <= 0) return@LaunchedEffect
        kotlinx.coroutines.delay(1450)
        val ticks = launch { while (true) { SoundEngine.playTick(); kotlinx.coroutines.delay(85) } }
        count.animateTo(score.toFloat(), androidx.compose.animation.core.tween(1300, easing = androidx.compose.animation.core.FastOutSlowInEasing))
        ticks.cancel()
        SoundEngine.playCoin(3)
        pop.snapTo(1f)
        pop.animateTo(0f, androidx.compose.animation.core.tween(450))
    }
    androidx.compose.foundation.layout.BoxWithConstraints(
        // (le fond capte les touchers : rien ne traverse vers le jeu resté dessous)
        modifier = Modifier.fillMaxSize().background(HUD_INK).clickableNoRipple { }
    ) {
        val wide = maxWidth > maxHeight
        val screenH = maxHeight
        val screenW = maxWidth
        val shake = with(androidx.compose.ui.platform.LocalDensity.current) { 5.dp.toPx() }
        Box(modifier = Modifier.fillMaxSize().graphicsLayer {
            val k = impact.value
            translationX = sin(k * 43f) * k * shake
            translationY = sin(k * 31f + 1f) * k * shake * 0.7f
            scaleX = 1.035f; scaleY = 1.035f
        }.drawWithCache {
            val w = size.width
            val h = size.height
            val top = Brush.verticalGradient(0f to HUD_INK.copy(alpha = 0.72f), 0.6f to HUD_INK.copy(alpha = 0.30f), 1f to Color.Transparent, startY = 0f, endY = h * 0.30f)
            val bottom = Brush.verticalGradient(0f to Color.Transparent, 0.40f to HUD_INK.copy(alpha = 0.60f), 0.75f to HUD_INK.copy(alpha = 0.90f), 1f to HUD_INK,
                startY = h * 0.56f, endY = h)
            val right = Brush.horizontalGradient(0f to Color.Transparent, 0.45f to HUD_INK.copy(alpha = 0.66f), 1f to HUD_INK.copy(alpha = 0.88f), startX = w * 0.44f, endX = w * 0.80f)
            val fade = Brush.horizontalGradient(0f to Color.Transparent, 0.20f to Color.Black, 0.80f to Color.Black, 1f to Color.Transparent, startX = 0f, endX = 1f)
            val corners = Brush.radialGradient(0.55f to Color.Transparent, 1f to Color(0x66000000), center = Offset(w / 2f, h / 2f), radius = hypot(w, h) / 2f)
            val layerPaint = androidx.compose.ui.graphics.Paint()
            onDrawBehind {
                val t = clock.floatValue
                val settle = scene.value
                val zoom = 1.05f + 0.14f * (1f - settle) + 0.014f * sin(t * 0.29f)
                // le soleil de l'illustration, d'où partent les rayons
                var sx = w * 0.5f
                var sy = h * 0.10f
                var unit = w
                if (wide) {
                    // paysage : l'illustration (verticale) entière et nette à gauche, sur la même image floutée
                    drawArtCover(blurred, 1.1f, 0.5f, 0.4f, 0.30f, 0.5f)
                    drawRect(HUD_INK.copy(alpha = 0.40f))
                    val s = h / (art.height * 0.62f) * (zoom / 1.05f)
                    val iw = art.width * s
                    val ih = art.height * s
                    val left = w * 0.27f - iw * 0.5f
                    val topY = (h * 0.5f - 0.36f * ih).coerceIn(h - ih, 0f)
                    drawContext.canvas.saveLayer(androidx.compose.ui.geometry.Rect(left, 0f, left + iw, h), layerPaint)
                    translate(left, topY) {
                        scale(s, s, pivot = Offset.Zero) {
                            drawImage(art, IntOffset.Zero, IntSize(art.width, art.height), IntOffset.Zero, IntSize(art.width, art.height),
                                filterQuality = FilterQuality.Medium)
                        }
                    }
                    translate(left, 0f) { scale(iw, 1f, pivot = Offset.Zero) { drawRect(fade, Offset.Zero, Size(1f, h), blendMode = BlendMode.DstIn) } }
                    drawContext.canvas.restore()
                    sx = left + iw * 0.5f; sy = topY + ih * 0.10f; unit = iw
                } else {
                    val f = drawArtCover(art, zoom, 0.5f, 0.42f, 0.5f, 0.42f, driftX = sin(t * 0.21f) * w * 0.004f)
                    sx = f.x(0.5f); sy = f.y(0.10f); unit = f.w
                }
                with(ShmupFx) {
                    drawSunRays(t, sx, sy, unit * 2.3f, Color(0xFFFFE9A0), (0.16f + 0.05f * sin(t * 1.2f)) * settle, 16, 5f)
                    drawGlow(sx, sy, unit * (0.62f + 0.03f * sin(t * 1.9f)), 0.30f * settle)
                }
                if (wide) drawRect(right, Offset(w * 0.44f, 0f), Size(w * 0.56f, h))
                else {
                    drawRect(top, Offset.Zero, Size(w, h * 0.30f))
                    drawRect(bottom, Offset(0f, h * 0.56f), Size(w, h * 0.44f))
                }
                with(ShmupFx) {
                    drawFireworks(t, if (trueEnd) 8 else 6, h * 0.02f, h * (if (wide) 0.55f else 0.36f), settle)
                    drawConfetti(t, settle, if (trueEnd) 70 else 46)
                    drawScanlines(t, 0.07f)
                }
                drawRect(corners)
                // révélation : on sort de l'éclat de la victoire
                val k = 1f - settle
                if (k > 0.004f) drawRect(Color(0xFFFFF6D8).copy(alpha = (0.90f * k * k).coerceIn(0f, 1f)))
            }
        }) {}
        val colW = if (wide) 320.dp else (screenW - 36.dp).coerceAtMost(420.dp)
        val titleText = if (trueEnd) "TRUE END" else stringResource(R.string.shmup_congrats)
        val title: @Composable () -> Unit = {
            ImpactTitle(titleText, colW, if (wide) 40f else 50f, { slam.value }, { impact.value }, clock,
                top = Color.White, bottom = Color(0xFFFFC21A), glow = Color(0xFFFFB02E), glowGain = 1.1f)
            androidx.compose.foundation.text.BasicText(
                text = if (trueEnd) stringResource(R.string.shmup_true_end_sub) else stringResource(R.string.shmup_all_cleared),
                maxLines = 2, modifier = Modifier.width(colW).padding(top = 4.dp).riseIn({ subIn.value }, from = 14.dp),
                style = androidx.compose.ui.text.TextStyle(color = CYAN_HOT, fontFamily = PixelHud, fontSize = dpText(if (wide) 13f else 15f),
                    letterSpacing = dpText(1.2f), textAlign = TextAlign.Center,
                    shadow = androidx.compose.ui.graphics.Shadow(Color(0xF2000000), Offset(0f, 2f), 6f)))
        }
        val bottomBlock: @Composable () -> Unit = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.riseIn({ heroIn.value }, from = 18.dp)) {
                if (scored) {
                    RuledLabel("SCORE", Color(0xFFFFF3A0), 12f)
                    val heroSize = min(if (wide) 38f else 46f, (colW.value - 16f) / (7f * 0.66f))
                    Box(modifier = Modifier.graphicsLayer { val s = 1f + 0.12f * pop.value; scaleX = s; scaleY = s }) {
                        ScoreDigits(if (count.value >= score) score else count.value.toInt(), heroSize, Color(0xFFFFFBD6), Color(0xFFFFB81A), big = true)
                    }
                }
                androidx.compose.foundation.text.BasicText(
                    text = stringResource(R.string.shmup_thanks), maxLines = 2,
                    modifier = Modifier.width(colW).padding(top = 4.dp),
                    style = androidx.compose.ui.text.TextStyle(color = Color(0xFFF1E6FF), fontFamily = PixelHud, fontSize = dpText(13f),
                        textAlign = TextAlign.Center, shadow = androidx.compose.ui.graphics.Shadow(Color(0xF2000000), Offset(0f, 2f), 6f)))
            }
            Spacer(Modifier.height(if (wide) 10.dp else 16.dp))
            ArcadeButton(stringResource(R.string.shmup_continue), primary = true, icon = ArcIcon.NEXT, clock = clock,
                modifier = Modifier.width(colW.coerceAtMost(330.dp)).riseIn({ buttonIn.value }), enabled = { buttonIn.value > 0.6f }, onClick = onContinue)
        }
        val safe = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
        if (wide) {
            Row(modifier = safe.padding(end = 30.dp), horizontalArrangement = Arrangement.End) {
                Column(
                    modifier = Modifier.width(colW).fillMaxHeight(),
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    title()
                    Spacer(Modifier.height(12.dp))
                    bottomBlock()
                }
            }
        } else {
            Column(modifier = safe.padding(horizontal = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(screenH * 0.05f))
                title()
                // le vaisseau du joueur parade dans la place laissée libre, devant l'illustration
                Canvas(modifier = Modifier.weight(1f).fillMaxWidth().graphicsLayer { alpha = (scene.value * 1.5f).coerceIn(0f, 1f) }) {
                    val px = min(size.height * 0.5f, 104.dp.toPx())
                    if (px > 30.dp.toPx()) drawParadeShip(shipImg, clock.floatValue, roll.value, px)
                }
                bottomBlock()
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
