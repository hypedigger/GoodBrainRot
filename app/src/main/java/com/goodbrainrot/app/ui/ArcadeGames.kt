package com.goodbrainrot.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.InfiniteRepeatableSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.HighScores
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Éclate les bulles — rendu OpenGL (bulles de savon irisées, décors animés par niveau) : voir `ui/bubbles/`.
 * Les règles (niveaux, chrono, score, records) passent toujours par [ArcadeController].
 */
@Composable
fun BubblesScreen(onBack: () -> Unit) = com.goodbrainrot.app.ui.bubbles.BubblesGame(onBack)

/** Pluie d'étoiles — version néon arcade : chute accélérée, niveaux, records, super étoile. */
@Composable
fun StarsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    // Étoiles IA validées (cs_star_1..N) — remplacent les étoiles procédurales, tailles variées.
    val starRes = remember {
        (1..40).mapNotNull { i ->
            val id = context.resources.getIdentifier("cs_star_$i", "drawable", context.packageName)
            if (id != 0) id else null
        }
    }
    // numéro N de chaque image cs_star_N (pour savoir à quelle famille appartient l'étoile touchée)
    val starNums = remember { (1..40).filter { context.resources.getIdentifier("cs_star_$it", "drawable", context.packageName) != 0 } }
    // images (256 px) pour le « fantôme » qui gonfle au toucher
    val starBitmaps = remember {
        starRes.map { id ->
            runCatching {
                android.graphics.BitmapFactory.decodeResource(context.resources, id)?.asImageBitmap()
            }.getOrNull()
        }
    }
    val starPops = remember { StarPopState() }
    val controller = rememberArcadeController(
        gameKey = HighScores.Games.STARS,
        durationSec = Settings.starsDuration.intValue,
        withLevels = true,
        speedRamp = true
    )

    // Super étoile : 1 ou 2 apparitions par partie, dans des slots aléatoires
    var superStarSlot by remember { mutableStateOf(-1) }
    var superBurstTrigger by remember { mutableIntStateOf(0) }
    var superBurstOrigin by remember { mutableStateOf(Offset.Zero) }   // centre (px) de la super étoile touchée

    LaunchedEffect(controller.startToken) {
        superStarSlot = -1   // (une super étoile de la partie précédente ne doit pas déborder sur la suivante)
        if (controller.phase != ArcadePhase.PLAYING) return@LaunchedEffect
        val totalMs = controller.durationSec * 1000L
        val count = if (Random.nextBoolean()) 1 else 2
        // instants d'apparition ABSOLUS depuis le début de la partie (entre 20 % et 80 % de la durée)
        val times = (1..count)
            .map { Random.nextLong(totalMs / 5, totalMs * 4 / 5) }
            .sorted()
        // On compte le temps de JEU écoulé (dt borné, rien en pause) au lieu d'enchaîner des delay() :
        // les délais se cumulaient (2e étoile à t1 + 9 s + t2, donc souvent après la fin de la partie).
        var playedMs = 0L
        var hideAt = 0L
        var next = 0
        var last = android.os.SystemClock.elapsedRealtime()
        while (controller.phase == ArcadePhase.PLAYING) {
            kotlinx.coroutines.delay(50)
            val now = android.os.SystemClock.elapsedRealtime()
            val dt = (now - last).coerceIn(0L, 250L)
            last = now
            if (controller.paused) continue
            playedMs += dt
            if (superStarSlot >= 0 && playedMs >= hideAt) superStarSlot = -1   // disponible 9 secondes
            if (next < times.size && playedMs >= times[next] && superStarSlot < 0) {
                superStarSlot = Random.nextInt(0, 6)
                hideAt = playedMs + 9000L
                next++
            }
        }
        superStarSlot = -1
    }

    ArcadeShell(controller = controller, palette = NeonPalette, onBack = onBack, onDuration = { Settings.setStarsDuration(it) }) {
        ArcadePlayfield(
            controller = controller,
            movesUp = false,
            concurrent = 6,
            giantChance = 0f,
            superSlot = superStarSlot,
            sizeMul = if (starRes.isNotEmpty()) 1.9f else 1f,   // étoiles IA ~2x plus grandes
            onPop = { _, center, slot, variant, sizePx ->
                if (starRes.isNotEmpty()) {
                    val k = (variant * 3 + slot) % starRes.size
                    // même cadrage que l'image affichée dans le slot
                    val frac = 0.82f + ((variant * 7 + slot * 2) % 4) * 0.045f
                    starPops.add(center, sizePx * frac, StarKind.of(starNums.getOrElse(k) { 4 }), starBitmaps.getOrNull(k))
                } else {
                    starPops.add(center, sizePx, StarKind.YELLOW, null)
                }
                Haptics.tap(context)
                SoundEngine.playChime()
                controller.pops++
                controller.addPoints(1)
            },
            onSuperPop = { center ->
                Haptics.success(context)
                SoundEngine.playSuperStar()
                controller.banishAll(18)
                superStarSlot = -1
                superBurstOrigin = center
                superBurstTrigger++
            }
        ) { slot, variant, _, _ ->
            val colors = listOf(NeonYellow, NeonCyan, NeonPink, NeonGreen)
            if (slot == superStarSlot) {
                SuperStarView()
            } else if (starRes.isNotEmpty()) {
                // Étoiles IA (validées) à TAILLES VARIÉES, centrées dans le slot.
                val res = starRes[(variant * 3 + slot) % starRes.size]
                val frac = 0.82f + ((variant * 7 + slot * 2) % 4) * 0.045f   // remplit bien le slot (agrandi)
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = androidx.compose.ui.Alignment.Center
                ) {
                    androidx.compose.foundation.Image(
                        painter = androidx.compose.ui.res.painterResource(res),
                        contentDescription = null,
                        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(frac)
                    )
                }
            } else {
                ShapeView(
                    kind = ShapeKind.STAR,
                    color = colors[variant % colors.size],
                    backgroundColor = Color.Transparent,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // éclatement propre à chaque famille d'étoile, à l'endroit touché
        StarPopLayer(starPops)
        // Feu d'artifice quand on tape la super étoile (il part de l'étoile, pas du centre de l'écran)
        FireworksBurst(trigger = superBurstTrigger, origin = superBurstOrigin)
    }
}

/** Étoile spéciale : grosse, arc-en-ciel scintillante, halo + contour blanc. */
@Composable
private fun SuperStarView() {
    val infiniteTransition = rememberInfiniteTransition(label = "superStar")
    val hueShift by infiniteTransition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = InfiniteRepeatableSpec(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "hue"
    )
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.9f, targetValue = 1.25f,
        animationSpec = InfiniteRepeatableSpec(tween(330, easing = LinearEasing), RepeatMode.Reverse),
        label = "pulse"
    )
    val starColor = Color.hsv(hueShift % 360f, 0.9f, 1f)
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        // Halo lumineux
        Box(
            modifier = Modifier
                .fillMaxSize(pulse)
                .clip(CircleShape)
                .background(starColor.copy(alpha = 0.30f))
        )
        // Contour blanc épais
        ShapeView(
            kind = ShapeKind.STAR, color = Color.White, backgroundColor = Color.Transparent,
            modifier = Modifier.fillMaxSize(0.98f * pulse)
        )
        // Étoile colorée par-dessus
        ShapeView(
            kind = ShapeKind.STAR, color = starColor, backgroundColor = Color.Transparent,
            modifier = Modifier.fillMaxSize(0.78f * pulse)
        )
    }
}

/** Vrai feu d'artifice dessiné (sans emoji) quand la super étoile est touchée. */
@Composable
fun FireworksBurst(trigger: Int, modifier: Modifier = Modifier, origin: Offset? = null) {
    if (trigger == 0) return
    data class P(val angle: Float, val speed: Float, val color: Color, val radius: Float)
    val colors = listOf(NeonYellow, NeonPink, NeonCyan, NeonGreen, Color.White, Color(0xFFFFA64A))
    val parts = remember(trigger) {
        List(60) {
            P(
                angle = Random.nextFloat() * (2f * Math.PI.toFloat()),
                speed = Random.nextFloat() * 0.8f + 0.35f,
                color = colors.random(),
                radius = Random.nextFloat() * 4f + 3f
            )
        }
    }
    val progress = remember(trigger) { Animatable(0f) }
    LaunchedEffect(trigger) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(1500, easing = LinearEasing))
    }
    if (progress.value < 1f) {
        Canvas(modifier = modifier.fillMaxSize()) {
            val t = progress.value
            // point de départ : l'objet touché ([origin], px) ; à défaut le centre
            val cx = origin?.x ?: (size.width / 2f)
            val cy = origin?.y ?: (size.height / 2f)
            val reach = size.minDimension * 0.62f
            parts.forEach { p ->
                val r = p.speed * t * reach
                val x = cx + (cos(p.angle.toDouble()) * r).toFloat()
                val y = cy + (sin(p.angle.toDouble()) * r).toFloat() + 0.5f * t * t * size.height * 0.22f
                drawCircle(
                    color = p.color.copy(alpha = (1f - t).coerceIn(0f, 1f)),
                    radius = p.radius * (1.3f - t).coerceAtLeast(0.2f),
                    center = Offset(x, y)
                )
            }
        }
    }
}

/** Coquille commune : fond/HUD selon palette, et bascule entre les phases. */
@Composable
private fun ArcadeShell(
    controller: ArcadeController,
    palette: ArcadePalette,
    onBack: () -> Unit,
    onDuration: ((Int) -> Unit)? = null,
    playfield: @Composable () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize().background(palette.background)) {
        StarsBackdrop()
        when (controller.phase) {
            ArcadePhase.LEVEL_SELECT -> LevelSelect(controller, palette, onBack, onDuration)
            ArcadePhase.PLAYING -> {
                playfield()
                ArcadeTimer(controller)
                FlashOverlay(controller, palette)
                Column(modifier = Modifier.fillMaxSize()) {
                    ArcadeHud(controller, palette)
                }
                BackButton(onBack = onBack, modifier = Modifier.align(Alignment.TopStart))
            }
            ArcadePhase.NAME_ENTRY -> { controller.phase = ArcadePhase.GAME_OVER }   // (plus de saisie de nom)
            ArcadePhase.GAME_OVER -> GameOverOverlay(
                controller = controller,
                palette = palette,
                onReplay = {
                    if (controller.withLevels) controller.phase = ArcadePhase.LEVEL_SELECT
                    else controller.startGame(ArcadeLevel.CHILD)
                },
                onBack = onBack
            )
        }
    }
}

/**
 * Décor de la pluie d'étoiles : une nuit dessinée au crayon gras et au pastel (lune, nuages, collines).
 * Une image par orientation, cadrée plutôt vers le haut : la lune et les collines restent visibles.
 */
@Composable
private fun StarsBackdrop() {
    androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val res = if (maxWidth > maxHeight) com.goodbrainrot.app.R.drawable.stars_bg_l else com.goodbrainrot.app.R.drawable.stars_bg_p
        androidx.compose.foundation.Image(
            painter = androidx.compose.ui.res.painterResource(res),
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            alignment = androidx.compose.ui.BiasAlignment(0f, -0.6f),
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun ArcadePlayfield(
    controller: ArcadeController,
    movesUp: Boolean,
    concurrent: Int,
    giantChance: Float,
    superSlot: Int = -1,
    sizeMul: Float = 1f,
    // [center] : centre de l'objet touché, en px dans le repère du terrain (départ des gerbes de particules) ;
    // [slot]/[variant] identifient l'objet affiché, [sizePx] sa taille
    onPop: (isGiant: Boolean, center: Offset, slot: Int, variant: Int, sizePx: Float) -> Unit,
    onSuperPop: ((center: Offset) -> Unit)? = null,
    itemContent: @Composable (slot: Int, variant: Int, sizePx: Int, isGiant: Boolean) -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val fieldW = maxWidth
        val fieldH = maxHeight
        repeat(concurrent) { slot ->
            ArcadeSlot(
                controller, slot, fieldW, fieldH, movesUp, giantChance,
                isSuper = slot == superSlot,
                sizeMul = sizeMul,
                onPop = onPop,
                onSuperPop = onSuperPop,
                itemContent = itemContent
            )
        }
    }
}

@Composable
private fun ArcadeSlot(
    controller: ArcadeController,
    slot: Int,
    fieldW: androidx.compose.ui.unit.Dp,
    fieldH: androidx.compose.ui.unit.Dp,
    movesUp: Boolean,
    giantChance: Float,
    isSuper: Boolean,
    sizeMul: Float = 1f,
    onPop: (isGiant: Boolean, center: Offset, slot: Int, variant: Int, sizePx: Float) -> Unit,
    onSuperPop: ((center: Offset) -> Unit)?,
    itemContent: @Composable (slot: Int, variant: Int, sizePx: Int, isGiant: Boolean) -> Unit
) {
    var token by remember { mutableIntStateOf(0) }
    var xFraction by remember { mutableStateOf(Random.nextFloat()) }
    var sizeDp by remember { mutableIntStateOf(80) }
    var variant by remember { mutableIntStateOf(0) }
    var giant by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(token, controller.startToken, controller.phase) {
        if (controller.phase != ArcadePhase.PLAYING) return@LaunchedEffect
        if (token == 0) kotlinx.coroutines.delay(slot * 350L)
        giant = Random.nextFloat() < giantChance
        xFraction = Random.nextFloat()
        sizeDp = ((if (giant) Random.nextInt(150, 200) else Random.nextInt(64, 116)) * sizeMul).toInt()
        variant = Random.nextInt(0, 100)
        val base = Random.nextInt(4200, 7800)
        val dur = (base / controller.speedFactor()).toInt().coerceAtLeast(700)
        progress = 0f
        // Avance image par image (et non un tween) : dt borné, et rien ne bouge quand le jeu est en pause
        // (app en arrière-plan) — au retour, les objets reprennent là où ils étaient.
        var last = withFrameNanos { it }
        while (progress < 1f) {
            val now = withFrameNanos { it }
            val dtMs = ((now - last) / 1_000_000f).coerceIn(0f, 50f)
            last = now
            if (!controller.paused) progress = (progress + dtMs / dur).coerceAtMost(1f)
        }
        token++
    }

    // Si banishToken change (super étoile touchée), forcer la réinitialisation du slot.
    // (comparé à sa valeur à la création : un bannissement d'une partie précédente ne compte pas)
    val banishAtStart = remember { controller.banishToken }
    LaunchedEffect(controller.banishToken) {
        if (controller.banishToken != banishAtStart && controller.phase == ArcadePhase.PLAYING) {
            progress = 1f
            token++
        }
    }

    if (controller.phase != ArcadePhase.PLAYING) return

    // La super étoile est nettement plus grande et bien distincte
    val effectiveSizeDp = if (isSuper) 150 else sizeDp

    val travel = fieldH + effectiveSizeDp.dp * 2
    val x = (fieldW - effectiveSizeDp.dp) * xFraction
    val y = if (movesUp) fieldH - travel * progress
    else -effectiveSizeDp.dp + travel * progress
    // centre courant de l'objet (px) : lu au moment du toucher pour faire partir les particules du bon endroit
    val density = LocalDensity.current
    val popCenter by rememberUpdatedState(
        with(density) { Offset((x + effectiveSizeDp.dp / 2).toPx(), (y + effectiveSizeDp.dp / 2).toPx()) }
    )

    Box(
        modifier = Modifier
            .offset(x = x, y = y)
            .size(effectiveSizeDp.dp)
            .pointerInput(token, isSuper) {
                detectTapGestures(onPress = {
                    if (isSuper) onSuperPop?.invoke(popCenter)
                    else onPop(giant, popCenter, slot, variant, effectiveSizeDp.dp.toPx())
                    token++
                })
            }
    ) {
        itemContent(slot, variant, effectiveSizeDp, giant)
    }
}
