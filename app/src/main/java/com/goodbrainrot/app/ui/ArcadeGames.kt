package com.goodbrainrot.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.HighScores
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
    var sweepNote by remember { mutableIntStateOf(0) }
    val controller = rememberArcadeController(
        gameKey = HighScores.Games.STARS,
        durationSec = Settings.starsDuration.intValue,
        withLevels = true,
        speedRamp = true
    )

    // Super étoile : 1 ou 2 apparitions par partie, dans des slots aléatoires
    var superStarSlot by remember { mutableStateOf(-1) }
    // étoiles en vol (pour l'onde de la super étoile) et éclatement de la super étoile
    val starField = remember { StarField(6) }
    val superBurst = remember { SuperStarBurst() }
    val superPx = with(LocalDensity.current) { SUPER_STAR_DP.dp.toPx() }

    LaunchedEffect(controller.startToken) {
        superStarSlot = -1   // (une super étoile de la partie précédente ne doit pas déborder sur la suivante)
        superBurst.cancel(controller)
        starField.timeScale = 1f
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

    ArcadeShell(
        controller = controller, palette = NeonPalette, onBack = onBack, onDuration = { Settings.setStarsDuration(it) },
        // écran de fin au crayon : les étoiles attrapées retombent et se versent dans la grande étoile du score
        gameOver = { onReplay -> StarsGameOver(controller, starBitmaps, onReplay, onBack) }
    ) {
        ArcadePlayfield(
            controller = controller,
            movesUp = false,
            concurrent = 6,
            giantChance = 0f,
            superSlot = superStarSlot,
            sizeMul = if (starRes.isNotEmpty()) 1.9f else 1f,   // étoiles IA ~2x plus grandes
            field = starField,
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
                // l'étoile prend son élan puis vole en éclats : le bonus (18 points, comme avant) arrive avec les
                // petites étoiles qui filent vers le score, et l'onde fait éclater les autres étoiles une à une
                Haptics.tap(context)
                SoundEngine.playSuperStar()
                superStarSlot = -1
                superBurst.start(center, superPx, 18, controller)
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
        // la super étoile touchée : élan, éclats, onde qui souffle les autres étoiles, étoiles vers le score
        SuperStarBurstLayer(superBurst, controller, starField) { slot ->
            val center = Offset(starField.cx[slot], starField.cy[slot])
            val variant = starField.variant[slot]
            if (starRes.isNotEmpty()) {
                val k = (variant * 3 + slot) % starRes.size
                val frac = 0.82f + ((variant * 7 + slot * 2) % 4) * 0.045f
                starPops.add(center, starField.size[slot] * frac, StarKind.of(starNums.getOrElse(k) { 4 }), starBitmaps.getOrNull(k))
            } else {
                starPops.add(center, starField.size[slot], StarKind.YELLOW, null)
            }
            Haptics.tap(context)
            SoundEngine.playXylo(SWEEP_NOTES[sweepNote++ % SWEEP_NOTES.size], 900, 0.5f)
            starField.popReq[slot]++
        }
    }
}

/** Taille de la super étoile (dp). */
private const val SUPER_STAR_DP = 190
/** Notes des étoiles soufflées par l'onde de la super étoile (elles montent). */
private val SWEEP_NOTES = doubleArrayOf(1046.5, 1174.7, 1318.5, 1568.0, 1760.0, 2093.0)

/** Coquille commune : fond/HUD selon palette, et bascule entre les phases. */
@Composable
private fun ArcadeShell(
    controller: ArcadeController,
    palette: ArcadePalette,
    onBack: () -> Unit,
    onDuration: ((Int) -> Unit)? = null,
    gameOver: @Composable (onReplay: () -> Unit) -> Unit,
    playfield: @Composable () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize().clipToBounds().background(palette.background)) {   // (clipToBounds : les étoiles qui entrent par le haut ne passent plus sur la barre d'état)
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
                // En pleine partie, « retour » ramène au choix du niveau de ce jeu (pas au menu des jeux).
                val backToLevels: () -> Unit = {
                    if (controller.withLevels) controller.phase = ArcadePhase.LEVEL_SELECT else onBack()
                }
                androidx.activity.compose.BackHandler(onBack = backToLevels)
                BackButton(onBack = backToLevels, modifier = Modifier.align(Alignment.TopStart))
            }
            ArcadePhase.NAME_ENTRY -> { controller.phase = ArcadePhase.GAME_OVER }   // (plus de saisie de nom)
            ArcadePhase.GAME_OVER -> gameOver {
                if (controller.withLevels) controller.phase = ArcadePhase.LEVEL_SELECT
                else controller.startGame(ArcadeLevel.CHILD)
            }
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
    field: StarField? = null,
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
                field = field,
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
    field: StarField? = null,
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
        val popReq = field?.popReq?.get(slot) ?: 0
        while (progress < 1f) {
            val now = withFrameNanos { it }
            val dtMs = ((now - last) / 1_000_000f).coerceIn(0f, 50f)
            last = now
            // (l'onde de la super étoile vient de souffler cette étoile : l'emplacement repart de zéro)
            if (field != null && field.popReq[slot] != popReq) break
            // [StarField.timeScale] : le ciel ralentit pendant l'élan de la super étoile
            if (!controller.paused) progress = (progress + dtMs * (field?.timeScale ?: 1f) / dur).coerceAtMost(1f)
        }
        progress = 1f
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
    val effectiveSizeDp = if (isSuper) SUPER_STAR_DP else sizeDp

    val travel = fieldH + effectiveSizeDp.dp * 2
    val x = (fieldW - effectiveSizeDp.dp) * xFraction
    val y = if (movesUp) fieldH - travel * progress
    else -effectiveSizeDp.dp + travel * progress
    // centre courant de l'objet (px) : lu au moment du toucher pour faire partir les particules du bon endroit
    val density = LocalDensity.current
    val popCenter by rememberUpdatedState(
        with(density) { Offset((x + effectiveSizeDp.dp / 2).toPx(), (y + effectiveSizeDp.dp / 2).toPx()) }
    )

    if (field != null) {
        val sizePx = with(density) { effectiveSizeDp.dp.toPx() }
        androidx.compose.runtime.SideEffect {
            field.cx[slot] = popCenter.x; field.cy[slot] = popCenter.y; field.size[slot] = sizePx
            field.variant[slot] = variant; field.live[slot] = !isSuper && progress < 1f
        }
    }

    Box(
        modifier = Modifier
            .zIndex(if (isSuper) 1f else 0f)   // la super étoile passe devant les autres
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
