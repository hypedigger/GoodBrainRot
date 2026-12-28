package com.goodbrainrot.app.ui.shmup

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.Haptics
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.HighScores
import com.goodbrainrot.app.ui.ArtImage
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.clickableNoRipple
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

// Crimson Sky : intro, choix du mode et du vaisseau, démo.

/**
 * Séquence d'intro cinématique : mascotte (« un jeu GoodBrainRot ») → key visual
 * « Soleil rouge » en zoom lent → titre CRIMSON SKY qui claque avec flash + boom.
 * Toucher l'écran : passe à l'étape suivante / entre dans le menu.
 */
@Composable
internal fun CinematicIntro(onDone: () -> Unit) {
    // Démarre au KEY VISUAL (l'écran « un jeu GoodBrainRot » est désormais montré à la FIN,
    // sur l'écran de remerciements, plutôt qu'au lancement).
    var step by remember { mutableIntStateOf(1) }   // 1 visuel, 2 titre
    var flash by remember { mutableFloatStateOf(0f) }

    // avancement automatique + impact sonore au titre
    LaunchedEffect(step) {
        when (step) {
            0 -> { shDelay(2100); step = 1 }
            1 -> { shDelay(2400); step = 2 }
            2 -> {
                Sfx.play("explosion_big", 1f, 0.85f)
                Haptics.heavy()
                flash = 1f
                while (flash > 0f) { shDelay(16); flash -= 0.06f }
            }
        }
    }

    // zoom lent « Ken Burns » du key visual
    val inf = androidx.compose.animation.core.rememberInfiniteTransition(label = "kb")
    val zoom by inf.animateFloat(
        1.03f, 1.16f,
        androidx.compose.animation.core.InfiniteRepeatableSpec(
            androidx.compose.animation.core.tween(7000, easing = androidx.compose.animation.core.LinearEasing),
            androidx.compose.animation.core.RepeatMode.Reverse
        ), label = "z"
    )
    // slam du titre (gros -> taille normale avec rebond)
    val titleScale by animateFloatAsState(
        targetValue = if (step >= 2) 1f else 3.4f,
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.38f, stiffness = 380f),
        label = "ts"
    )
    // clignotement du « touche pour commencer »
    val blink by inf.animateFloat(
        0.25f, 1f,
        androidx.compose.animation.core.InfiniteRepeatableSpec(
            androidx.compose.animation.core.tween(600, easing = androidx.compose.animation.core.LinearEasing),
            androidx.compose.animation.core.RepeatMode.Reverse
        ), label = "bl"
    )
    // fondu d'apparition de la mascotte
    val mascotIn by animateFloatAsState(if (step == 0) 1f else 0f,
        androidx.compose.animation.core.tween(500), label = "mi")

    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black)
            .clickableNoRipple { if (step < 2) step = 2 else onDone() }
    ) {
        if (step >= 1) {
            ArtImage(shArtOrNull(shArt(R.drawable.cs_intro)), Modifier.fillMaxSize().graphicsLayer { scaleX = zoom; scaleY = zoom })
            // vignettage léger pour asseoir le titre
            Box(modifier = Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color(0x66000000), Color.Transparent, Color(0x88000000)))))
        }
        if (step == 0 && mascotIn > 0.01f) {
            Column(
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = mascotIn },
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ArtImage(shArtOrNull(shArt(R.drawable.cs_mascot)), colorFilter = if (com.goodbrainrot.app.ui.ZombieState.active.value) com.goodbrainrot.app.ui.ZombieState.green else null, modifier = Modifier.fillMaxWidth(0.55f).aspectRatio(1f).clip(RoundedCornerShape(24.dp)), contentScale = ContentScale.Fit)
                Text(stringResource(R.string.shmup_a_game_by), color = Color(0xFF9E8FB0), fontFamily = PixelHud,
                    fontSize = 15.sp, modifier = Modifier.padding(top = 20.dp))
                Text("GOODBRAINROT", color = Color(0xFFF4AFC9), fontFamily = PixelHud,
                    fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, letterSpacing = 3.sp)
            }
        }
        if (step >= 2) {
            Column(
                modifier = Modifier.fillMaxSize().padding(bottom = 70.dp),
                verticalArrangement = Arrangement.Bottom,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.graphicsLayer { scaleX = titleScale; scaleY = titleScale }
                ) {
                    // logo pixel-art 3D : dégradé métal chaud
                    ChromeText("CRIMSON",
                        listOf(Color(0xFFFFE9B0), Color(0xFFFF5A7A), CRIM, Color(0xFF64040F)),
                        34.sp, 2.sp)
                    Spacer(Modifier.height(8.dp))
                    ChromeText("SKY",
                        listOf(Color.White, Color(0xFFFFE08A), GOLD, Color(0xFF8A5400)),
                        34.sp, 8.sp)
                }
                // Numéro de version en gris, discret, sous le titre
                Text("v${com.goodbrainrot.app.BuildConfig.VERSION_NAME}", color = Color(0xFF8A8494),
                    fontFamily = PixelHud, fontSize = 11.sp, modifier = Modifier.padding(top = 10.dp))
                Text(stringResource(R.string.shmup_tap_to_start), color = CYAN,
                    fontFamily = PixelHud, fontSize = 18.sp, modifier = Modifier.padding(top = 30.dp).graphicsLayer { alpha = blink })
            }
        }
        if (flash > 0f) {
            Box(modifier = Modifier.fillMaxSize().background(Color.White.copy(alpha = flash.coerceIn(0f, 1f))))
        }
    }
}

/**
 * Titre pixel-art 90s en fausse 3D : police d'arcade (Press Start 2P), extrudée
 * vers le bas-droite (empilement de copies sombres) + face en dégradé métallique.
 */
@Composable
internal fun ChromeText(text: String, grad: List<Color>, fs: androidx.compose.ui.unit.TextUnit,
                       ls: androidx.compose.ui.unit.TextUnit) {
    Box(contentAlignment = Alignment.Center) {
        // profondeur 3D : copies décalées, de la plus lointaine (foncée) à la plus proche
        val depth = 7
        for (k in depth downTo 1) {
            val d = k.toFloat()
            val shade = 0.28f + (depth - k) * 0.045f   // les couches proches un peu plus claires
            Text(text, color = Color(0f, 0f, 0f, 1f).copy(red = 0.16f * shade, green = 0.02f * shade, blue = 0.06f * shade),
                fontFamily = Arcade, fontSize = fs * 1.5f, letterSpacing = ls, maxLines = 1, softWrap = false,
                modifier = Modifier.offset(x = (d * 0.7f).dp, y = (d * 1.0f).dp))
        }
        // face métallique en dégradé
        Text(text, fontFamily = Arcade, fontSize = fs * 1.5f, letterSpacing = ls, maxLines = 1, softWrap = false,
            style = androidx.compose.ui.text.TextStyle(
                brush = Brush.verticalGradient(grad)))
    }
}

/** Fond de menu : le hangar illustré + voile sombre pour la lisibilité de l'UI. */
@Composable
private fun MenuBackdrop() {
    ArtImage(shArtOrNull(shArt(R.drawable.cs_menu)), Modifier.fillMaxSize())
    Box(modifier = Modifier.fillMaxSize().background(
        Brush.verticalGradient(listOf(Color(0xB007060F), Color(0x7007060F), Color(0xC907060F)))))
}

@Composable
internal fun ShipSelect(startLevel: Int, onLevel: (Int) -> Unit, sprites: ShSprites?, logo: ImageBitmap?,
                       onPick: (ShShip) -> Unit, onBack: () -> Unit, showLevels: Boolean = true) {
    // le premier vaisseau est choisi d'emblée : sa démo est visible dès l'arrivée sur l'écran
    var selected by remember { mutableStateOf(ShShip.values().first()) }
    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF07060F))) {
        MenuBackdrop()
        val conf = LocalConfiguration.current
        val wide = conf.screenWidthDp > conf.screenHeightDp
        val head: @Composable ColumnScope.() -> Unit = {
            Spacer(Modifier.height(if (wide) 14.dp else 30.dp))
            Text(stringResource(R.string.shmup_choose_ship), color = CRIM, fontFamily = PixelHud,
                fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, textAlign = TextAlign.Center, maxLines = 1,
                // (décalé : le bouton retour occupe le coin gauche)
                modifier = Modifier.padding(start = 40.dp, bottom = 8.dp))
            // Sélecteur de niveau de départ (compact, une seule rangée) — inutile en Boss Rush
            if (showLevels) Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 10.dp)
            ) {
                Text(stringResource(R.string.shmup_level_short), color = CYAN, fontFamily = PixelHud, fontSize = 12.sp,
                    modifier = Modifier.padding(end = 2.dp))
                for (lv in 1..LAST_LEVEL) {
                    val on = lv == startLevel
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (on) GOLD.copy(alpha = 0.28f) else Color(0x1AFFFFFF))
                            .border(2.dp, if (on) GOLD else Color(0x55FFFFFF), RoundedCornerShape(8.dp))
                            .clickableNoRipple { onLevel(lv) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("$lv", color = if (on) GOLD else Color(0xCCFFFFFF),
                            fontFamily = PixelHud, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                }
                // Niveau secret (le 6 caché : boss final véritable)
                val secOn = startLevel == 6
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (secOn) CRIM.copy(alpha = 0.34f) else Color(0x1AFFFFFF))
                        .border(2.dp, if (secOn) CRIM else Color(0x55FF6A8A), RoundedCornerShape(8.dp))
                        .clickableNoRipple { onLevel(6) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("★", color = if (secOn) Color(0xFFFF6A8A) else Color(0x99FF6A8A), fontSize = 17.sp)
                }
            }
        }
        // Vaisseaux : liste verticale compacte (en portrait, elle tient sans défiler)
        val ships: @Composable ColumnScope.() -> Unit = {
            ShShip.values().forEach { sh ->
                ShipButton(sh, selected == sh) { SoundEngine.playUi(); selected = sh }
            }
        }
        val demoAndGo: @Composable ColumnScope.() -> Unit = {
            val s = selected
            Spacer(Modifier.height(10.dp))
            // Vraie démo du jeu avec le vaisseau choisi (vrais projectiles), remplit le bas de l'écran.
            // Au changement de vaisseau : le cadre passe à sa couleur et un éclair balaie la fenêtre.
            val frame by androidx.compose.animation.animateColorAsState(
                s.accent, androidx.compose.animation.core.tween(260), label = "demoFrame")
            val flash = remember { androidx.compose.animation.core.Animatable(0f) }
            LaunchedEffect(s) {
                flash.snapTo(1f)
                flash.animateTo(0f, androidx.compose.animation.core.tween(480))
            }
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .border(2.5.dp, frame, RoundedCornerShape(10.dp))
            ) {
                if (sprites != null) AttractDemo(sprites, logo, forcedShip = s, forcedLevel = 1, initPower = 3,
                    muteAudio = true, shipYFrac = 0.66f)
                Text(stringResource(R.string.shmup_demo) + " · " + stringResource(s.labelRes), color = s.accent,
                    fontFamily = PixelHud, fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp))
                if (flash.value > 0.01f) Box(
                    Modifier.fillMaxSize().background(lerp(s.accent, Color.White, 0.35f).copy(alpha = 0.60f * flash.value))
                )
            }
            Spacer(Modifier.height(12.dp))
            ModeSmallButton(stringResource(R.string.shmup_select) + "  ▶", s.accent) { onPick(s) }
            Spacer(Modifier.height(16.dp))
        }
        // écran couché : les vaisseaux à gauche (ils défilent au besoin), la démo et le départ toujours visibles à droite
        if (wide) Column(Modifier.fillMaxSize().padding(horizontal = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            head()
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, content = ships)
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, content = demoAndGo)
            }
        } else Column(Modifier.fillMaxSize().padding(horizontal = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            head(); ships(); demoAndGo()
        }
        ShBackButton(onBack = onBack)
    }
}

/** Aperçu « déploiement » : le vaisseau monte et tire, du power-up de base au maximum. */
@Composable
private fun ShipDeployPreview(ship: ShShip) {
    val inf = androidx.compose.animation.core.rememberInfiniteTransition(label = "dep")
    val t by inf.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(
        androidx.compose.animation.core.tween(5200, easing = androidx.compose.animation.core.LinearEasing),
        androidx.compose.animation.core.RepeatMode.Restart), label = "t")
    val stream by inf.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(
        androidx.compose.animation.core.tween(650, easing = androidx.compose.animation.core.LinearEasing),
        androidx.compose.animation.core.RepeatMode.Restart), label = "s")
    val power = (1 + (t * 8).toInt()).coerceIn(1, 8)
    // BRAINROT : le logo est un vecteur (non chargeable en ImageBitmap) → proxy dessiné.
    val img = if (ship == ShShip.BRAINROT) null else ImageBitmap.imageResource(playerDrawableRes(ship))
    Box(
        modifier = Modifier
            .fillMaxSize()
            .heightIn(min = 150.dp)
            .clip(RoundedCornerShape(10.dp))
            .border(2.dp, ship.accent.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
            .background(Color(0xCC04070E))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val u = size.minDimension / 20f
            // le vaisseau « déploie » : monte depuis le bas puis flotte
            val rise = (t * 3f).coerceIn(0f, 1f)
            val shipY = size.height * (1.05f - 0.32f * rise) + sin(t * 12f) * size.height * 0.012f
            drawPreviewWeapon(ship, power, cx, shipY, u, stream, size.height)
            val s = size.minDimension * 0.30f
            if (img != null) drawSpriteImg(img, cx, shipY, s, false, null, false)
            else {
                // proxy « cerveau » rose pour BRAINROT
                drawCircle(PINK, radius = s * 0.42f, center = Offset(cx, shipY))
                drawCircle(PINK.copy(alpha = 0.6f), radius = s * 0.30f, center = Offset(cx - s * 0.16f, shipY - s * 0.08f))
                drawCircle(Color.White.copy(alpha = 0.5f), radius = s * 0.12f, center = Offset(cx - s * 0.14f, shipY - s * 0.12f))
            }
        }
        Text("PWR " + "I".repeat(power), color = ship.accent, fontFamily = PixelHud, fontSize = 15.sp,
            modifier = Modifier.align(Alignment.TopStart).padding(10.dp))
        Text(stringResource(ship.subRes), color = Color(0xCCFFFFFF), fontFamily = PixelHud, fontSize = 13.sp,
            modifier = Modifier.align(Alignment.TopEnd).padding(10.dp))
    }
}

/** Dessine un tir représentatif du vaisseau au niveau [power] (pour l'aperçu). */
private fun DrawScope.drawPreviewWeapon(ship: ShShip, power: Int, cx: Float, shipY: Float, u: Float, stream: Float, hgt: Float) {
    val top = shipY - u * 4f
    fun shot(x: Float, y0: Float, col: Color, r: Float) {
        // colonne de projectiles qui défile vers le haut
        var y = y0 - stream * u * 6f
        while (y > 0f) { drawCircle(col, radius = r, center = Offset(x, y)); y -= u * 6f }
    }
    when (ship) {
        ShShip.VULCAN -> {
            val n = when { power <= 1 -> 1; power == 2 -> 2; power <= 4 -> 3; else -> 5 }
            for (k in 0 until n) shot(cx + (k - (n - 1) / 2f) * u * 2.6f, top, CYAN, u * 1.2f)
            if (power >= 8) { shot(cx - u * 2.4f, shipY + u * 5f, CYAN, u * 1.1f); shot(cx + u * 2.4f, shipY + u * 5f, CYAN, u * 1.1f) }
        }
        ShShip.SPREAD -> {
            val n = if (power >= 8) 13 else 3 + (min(power, 6) - 1) * 2
            val spanDeg = if (power >= 8) 180f else 30f + power * 8f
            for (k in 0 until n) {
                val frac = if (n == 1) 0.5f else k / (n - 1f)
                val ang = Math.toRadians(((frac - 0.5f) * spanDeg).toDouble()).toFloat()
                val dist = u * 6f + stream * u * 5f
                for (m in 0..3) {
                    val d = dist + m * u * 6f
                    drawCircle(GREEN, radius = u * 1.0f, center = Offset(cx + sin(ang) * d, top - cos(ang) * d))
                }
            }
        }
        ShShip.LASER -> {
            val half = if (power >= 8) (hgt * 0.11f + hgt * 0.03f * sin(stream * 20f)) else u * (1.4f + power * 0.4f)
            drawRect(CYAN.copy(alpha = 0.22f), topLeft = Offset(cx - half * 2.2f, 0f), size = Size(half * 4.4f, top))
            drawRect(CYAN.copy(alpha = 0.75f), topLeft = Offset(cx - half, 0f), size = Size(half * 2f, top))
            drawRect(Color.White, topLeft = Offset(cx - half * 0.4f, 0f), size = Size(half * 0.8f, top))
            if (power >= 8) drawRect(CYAN.copy(alpha = 0.6f), topLeft = Offset(cx - half * 0.6f, shipY + u * 4f), size = Size(half * 1.2f, hgt - (shipY + u * 4f)))
        }
        ShShip.BEE -> {
            val n = if (power >= 8) 3 else if (power >= 5) 2 else 1
            for (k in 0 until n) {
                val x = cx + (if (n == 1) 0f else (k - (n - 1) / 2f) * u * 2.8f)
                var y = top - stream * u * 8f
                while (y > 0f) {
                    drawRect(GOLD, topLeft = Offset(x - u * 0.5f, y - u * 2.5f), size = Size(u, u * 3.2f))
                    drawRect(Color.White, topLeft = Offset(x - u * 0.2f, y - u * 2.5f), size = Size(u * 0.4f, u * 3.2f))
                    y -= u * 8f
                }
            }
        }
        ShShip.BRAINROT -> {
            val balls = if (power >= 8) 2 else if (power >= 6) 2 else 1
            val r = if (power >= 8) u * 4.2f else if (power >= 3) u * 2.6f else u * 1.6f
            for (k in 0 until balls) {
                val x = cx + (if (balls == 1) 0f else (k - 0.5f) * u * 3f)
                var y = top - stream * u * 8f
                while (y > 0f) { drawCircle(PINK.copy(alpha = 0.85f), radius = r, center = Offset(x, y)); drawCircle(Color.White.copy(alpha = 0.5f), radius = r * 0.4f, center = Offset(x, y)); y -= u * 12f }
            }
        }
    }
    // muzzle flash (discret)
    drawCircle(Color.White.copy(alpha = 0.35f), radius = u * 0.9f, center = Offset(cx, top))
}

/** Tuile de vaisseau compacte (rangée horizontale sans scroll) : icône + nom court. */
@Composable
private fun ShipTile(ship: ShShip, selected: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(if (selected) 3.dp else 2.dp, ship.accent, RoundedCornerShape(8.dp))
            .background(ship.accent.copy(alpha = if (selected) 0.26f else 0.10f))
            .clickableNoRipple(onClick)
            .padding(vertical = 8.dp, horizontal = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF0B1A12))
        ) {
            if (ship == ShShip.BRAINROT) {
                Image(
                    painter = painterResource(if (com.goodbrainrot.app.ui.ZombieState.active.value) R.drawable.zombie_brain else R.drawable.logo_brain),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(6.dp)
                )
            } else {
                val img = ImageBitmap.imageResource(playerDrawableRes(ship))
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawSpriteImg(img, size.width / 2f, size.height / 2f, size.minDimension * 0.82f, false, null, false)
                }
            }
        }
        Text(stringResource(ship.labelRes), color = ship.accent, fontFamily = PixelHud, fontWeight = FontWeight.ExtraBold,
            fontSize = 11.sp, maxLines = 1, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp))
    }
}

/**
 * Option de vaisseau (liste verticale) : icône + nom + description, version COMPACTE (sans scroll).
 * Le vaisseau choisi se détache nettement : cadre épais et clair, fond lumineux, pastille cochée ;
 * les autres sont en retrait. Le passage de l'un à l'autre est animé (rebond + fondu).
 */
@Composable
private fun ShipButton(ship: ShShip, selected: Boolean, onClick: () -> Unit) {
    val sel by animateFloatAsState(if (selected) 1f else 0f, androidx.compose.animation.core.tween(240), label = "shipSel")
    val pop = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(selected) {
        if (selected) {
            pop.snapTo(0.93f)
            pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.42f, stiffness = 520f))
        }
    }
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier = Modifier
            .padding(vertical = 4.dp)
            .fillMaxWidth()
            .graphicsLayer {
                val k = pop.value * (0.965f + 0.035f * sel)
                scaleX = k; scaleY = k
                alpha = 0.58f + 0.42f * sel
            }
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    listOf(ship.accent.copy(alpha = 0.08f + 0.36f * sel), ship.accent.copy(alpha = 0.08f + 0.10f * sel))
                )
            )
            .border((1.5f + 1.7f * sel).dp, lerp(ship.accent.copy(alpha = 0.55f), lerp(ship.accent, Color.White, 0.45f), sel), shape)
            .clickableNoRipple(onClick)
            .padding(vertical = 8.dp, horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(Color(0xFF0B1A12))
        ) {
            if (ship == ShShip.BRAINROT) {
                Image(
                    painter = painterResource(if (com.goodbrainrot.app.ui.ZombieState.active.value) R.drawable.zombie_brain else R.drawable.logo_brain),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(7.dp)
                )
            } else {
                val img = ImageBitmap.imageResource(playerDrawableRes(ship))
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawSpriteImg(img, size.width / 2f, size.height / 2f, size.minDimension * 0.82f, false, null, false)
                }
            }
        }
        Column(modifier = Modifier.weight(1f).padding(start = 14.dp, end = 8.dp)) {
            Text(stringResource(ship.labelRes), color = ship.accent, fontFamily = PixelHud,
                fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, maxLines = 1)
            Text(stringResource(ship.subRes), color = ship.accent.copy(alpha = 0.72f), fontFamily = PixelHud,
                fontSize = 11.sp, maxLines = 1)
        }
        // pastille de sélection : anneau vide, ou disque plein avec une coche pour le vaisseau choisi
        Canvas(modifier = Modifier.size(26.dp)) {
            val r = size.minDimension / 2f
            drawCircle(ship.accent.copy(alpha = 0.55f), r - 1.5.dp.toPx(), style = Stroke(width = 2.dp.toPx()))
            if (sel > 0.01f) {
                drawCircle(lerp(ship.accent, Color.White, 0.25f), r * sel)
                val w = 3.dp.toPx()
                val ink = Color(0xFF07060F).copy(alpha = sel)
                val a = Offset(r * 0.52f, r * 1.02f); val m = Offset(r * 0.88f, r * 1.36f); val e = Offset(r * 1.50f, r * 0.66f)
                drawLine(ink, a, m, w, StrokeCap.Round)
                drawLine(ink, m, e, w, StrokeCap.Round)
            }
        }
    }
}

@Composable
internal fun ModeSelect(onPick: (ShMode) -> Unit, onBack: () -> Unit, onOptions: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF07060F))) {
        MenuBackdrop()
        ShmupFireShaderWarmup()   // pré-compile le feu du « GET READY » (invisible)
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
            val title = @Composable { size: androidx.compose.ui.unit.TextUnit ->
                ChromeText("CRIMSON SKY",
                    listOf(Color(0xFFFFE9B0), Color(0xFFFF5A7A), CRIM, Color(0xFF64040F)),
                    size, 1.sp)
            }
            val hiScore = @Composable { top: androidx.compose.ui.unit.Dp ->
                Text("HI-SCORE  ${"%07d".format(HighScores.best(SHMUP_KEY))}",
                    color = GOLD, fontFamily = PixelHud, fontSize = 16.sp,
                    modifier = Modifier.padding(top = top, bottom = 14.dp))
            }
            if (maxWidth > maxHeight) {
                // (le titre garde sa place entière sur un petit téléphone : ~11,8 dp de large par sp)
                val titleSp = minOf(20f, (maxWidth.value - 120f) * 0.42f / 11.8f)
                // PAYSAGE : titre, record et options à gauche ; les 5 modes en grille à droite (tout tient sans défiler)
                Row(
                    Modifier.fillMaxSize().padding(start = 76.dp, end = 24.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(0.42f), horizontalAlignment = Alignment.CenterHorizontally) {
                        title(titleSp.sp)
                        Text(stringResource(R.string.shmup_menu_tagline), color = CYAN, fontFamily = PixelHud, fontSize = 14.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 10.dp))
                        hiScore(18.dp)
                        ModeSmallButton(stringResource(R.string.shmup_options), CYAN, onOptions)
                    }
                    Spacer(Modifier.width(20.dp))
                    Column(Modifier.weight(0.58f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
                        Row { 
                            Box(Modifier.weight(1f).padding(end = 6.dp)) { ModeButton(stringResource(R.string.shmup_mode_easy), stringResource(R.string.shmup_mode_easy_sub), GREEN, compact = true) { onPick(ShMode.EASY) } }
                            Box(Modifier.weight(1f).padding(start = 6.dp)) { ModeButton(stringResource(R.string.shmup_mode_normal), stringResource(R.string.shmup_mode_normal_sub), CYAN, compact = true) { onPick(ShMode.NORMAL) } }
                        }
                        Row {
                            Box(Modifier.weight(1f).padding(end = 6.dp)) { ModeButton(stringResource(R.string.shmup_mode_hard), stringResource(R.string.shmup_mode_hard_sub), PINK, compact = true) { onPick(ShMode.HARD) } }
                            Box(Modifier.weight(1f).padding(start = 6.dp)) { ModeButton("SCORE ATTACK", stringResource(R.string.shmup_mode_score_sub), GOLD, compact = true) { onPick(ShMode.SCORE) } }
                        }
                        ModeButton("BOSS RUSH", stringResource(R.string.shmup_mode_rush_sub), CRIM, compact = true) { onPick(ShMode.BOSSRUSH) }
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    title(22.sp)
                    Text(stringResource(R.string.shmup_menu_tagline), color = CYAN, fontFamily = PixelHud, fontSize = 16.sp,
                        modifier = Modifier.padding(top = 12.dp, bottom = 30.dp))
                    ModeButton(stringResource(R.string.shmup_mode_easy), stringResource(R.string.shmup_mode_easy_sub), GREEN) { onPick(ShMode.EASY) }
                    ModeButton(stringResource(R.string.shmup_mode_normal), stringResource(R.string.shmup_mode_normal_sub), CYAN) { onPick(ShMode.NORMAL) }
                    ModeButton(stringResource(R.string.shmup_mode_hard), stringResource(R.string.shmup_mode_hard_sub), PINK) { onPick(ShMode.HARD) }
                    ModeButton("SCORE ATTACK", stringResource(R.string.shmup_mode_score_sub), GOLD) { onPick(ShMode.SCORE) }
                    ModeButton("BOSS RUSH", stringResource(R.string.shmup_mode_rush_sub), CRIM) { onPick(ShMode.BOSSRUSH) }
                    hiScore(22.dp)
                    ModeSmallButton(stringResource(R.string.shmup_options), CYAN, onOptions)
                }
            }
        }
        ShBackButton(onBack = onBack)
    }
}

@Composable
private fun ModeButton(title: String, sub: String, color: Color, compact: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .padding(vertical = if (compact) 5.dp else 7.dp)
            .fillMaxWidth()
            .border(2.dp, color, RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.10f))
            .clickableNoRipple(onClick)
            .padding(vertical = if (compact) 9.dp else 14.dp, horizontal = if (compact) 16.dp else 22.dp)
    ) {
        Column {
            // rétrécit si le nom du mode ne tient pas (petit téléphone couché, russe)
            var fs by remember(title, compact) { mutableStateOf(if (compact) 18f else 22f) }
            Text(title, color = color, fontFamily = PixelHud,
                fontWeight = FontWeight.ExtraBold, fontSize = fs.sp, maxLines = 1, softWrap = false,
                onTextLayout = { if (it.hasVisualOverflow && fs > 10f) fs *= 0.92f })
            Text(sub, color = color.copy(alpha = 0.65f), fontFamily = PixelHud, fontSize = 12.sp, maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
    }
}

/** Bouton retour : le même bouton « verre » que dans toute l'app (en haut à gauche). */
@Composable
internal fun ShBackButton(onBack: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize()) {
        BackButton(onBack = { SoundEngine.playUi(); onBack() }, modifier = Modifier.align(Alignment.TopStart))
    }
}

/**
 * Démo « attract mode » : une partie se joue toute seule en fond (vaisseau invincible auto-piloté
 * qui esquive et tire, vagues qui déferlent). Son coupé le temps de la démo.
 */
@Composable
private fun AttractDemo(sprites: ShSprites, logo: ImageBitmap?,
                        forcedShip: ShShip? = null, forcedLevel: Int? = null,
                        initPower: Int = 4, muteAudio: Boolean = true, shipYFrac: Float = 0.80f) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    val demoLevel = remember(forcedLevel) { forcedLevel ?: (1..LAST_LEVEL).random() }
    val demoShip = remember(forcedShip) { forcedShip ?: ShShip.values().filter { it != ShShip.BRAINROT }.random() }
    val game = remember(size, demoShip, demoLevel) {
        if (size == IntSize.Zero) null
        else ShmupGame(size.width.toFloat(), size.height.toFloat(), ShMode.EASY, demoShip,
            level = demoLevel, initPower = initPower)
    }
    var tick by remember { mutableIntStateOf(0) }
    if (muteAudio) DisposableEffect(Unit) {        // coupe les SFX pendant la démo
        SoundEngine.muted = true
        onDispose { SoundEngine.muted = false }
    }
    LaunchedEffect(game) {
        if (game == null) return@LaunchedEffect
        var last = 0L; var t = 0f; var waveCd = 0.4f; var powCd = 5f
        while (true) withFrameNanos { now ->
            if (shmupAppPaused) { last = 0L; return@withFrameNanos }   // app en arrière-plan : la démo se fige aussi
            if (last != 0L) {
                val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                t += dt
                val w = game.w; val h = game.h
                // Invincible SANS clignotement : on garde invuln à 0 (le vaisseau reste DESSINÉ) et on
                // efface les balles trop proches (bouclier) pour que la démo ne meure jamais.
                game.invuln = 0f
                game.eBullets.removeAll { hypot(it.x - game.px, it.y - game.py) < game.u * 20f }
                // autopilote : balaie horizontalement + esquive la balle la plus proche
                var tx = w * 0.5f + sin(t * 0.9f) * w * 0.30f + sin(t * 2.3f) * w * 0.07f
                for (b in game.eBullets) {
                    val dx = game.px - b.x; val dy = b.y - game.py
                    if (dy > -h * 0.05f && dy < h * 0.20f && abs(dx) < w * 0.14f)
                        tx += if (dx >= 0f) w * 5f * dt else -w * 5f * dt
                }
                val ty = h * shipYFrac
                val nx = (game.px + (tx - game.px) * min(1f, dt * 6f)).coerceIn(w * 0.08f, w * 0.92f)
                game.movePlayer(nx - game.px, ty - game.py)
                // même boucle que le jeu : l'ambiance (particules, textes, étoiles, hit-stop) vieillit aussi,
                // sinon explosions et « +100 » s'empilent à l'infini dans la fenêtre de démo
                game.updateAmbient(dt)
                if (game.hitStop > 0f) game.hitStop = max(0f, game.hitStop - dt) else game.update(dt)
                if (game.gameOver) game.gameOver = false
                waveCd -= dt
                if (waveCd <= 0f && game.enemies.size < 22) {
                    waveCd = 1.5f + (0..6).random() * 0.1f
                    val k = if ((0..1).random() == 0) Kind.DRONE else Kind.INTERCEPTOR
                    game.spawnSwarm(k, 8 + (0..8).random())
                }
                powCd -= dt
                if (powCd <= 0f) { powCd = 7f; game.dropPowerUp() }
                tick++
            }
            last = now
        }
    }
    Box(Modifier.fillMaxSize().onSizeChanged { size = it }) {
        if (game != null) {
            Canvas(Modifier.fillMaxSize()) {
                @Suppress("UNUSED_EXPRESSION") tick
                drawGame(game, ShPhase.PLAYING, logo, sprites)
            }
        }
    }
}

@Composable
internal fun ModeSmallButton(label: String, color: Color, onClick: () -> Unit) {
    // Bouton PIXEL ART : coins carrés, biseau (reflet haut/gauche + ombre bas/droite),
    // cadre sombre épais. Petit enfoncement au clic.
    val scope = rememberCoroutineScope()
    val press = remember { androidx.compose.animation.core.Animatable(0f) }
    Box(
        modifier = Modifier
            .background(Color(0xFF0A0912))                        // cadre sombre (pixel)
            .padding(3.dp)
            .background(color.darken(0.45f))                     // ombre bas/droite
            .padding(start = 0.dp, top = 0.dp, end = 3.dp, bottom = 3.dp)
            .background(color.lighten(0.30f))                    // reflet haut/gauche
            .padding(start = 3.dp, top = 3.dp, end = 0.dp, bottom = 0.dp)
            .background(color)                                   // face
            .clickableNoRipple {
                onClick()
                scope.launch { press.snapTo(1f); press.animateTo(0f,
                    androidx.compose.animation.core.tween(120)) }
            }
            .padding(horizontal = 22.dp, vertical = 12.dp)
            .offset(y = (press.value * 2f).dp)
    ) {
        Text(label, color = Color(0xFF07060F), fontFamily = PixelHud,
            fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
    }
}
