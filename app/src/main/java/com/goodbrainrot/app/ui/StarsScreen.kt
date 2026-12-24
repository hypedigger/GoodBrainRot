package com.goodbrainrot.app.ui

import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.HighScores
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// ===========================================================================
// « Pluie d'étoiles » — l'écran du jeu. Le lieu est un observatoire posé sur la colline : sa lunette regarde
// le niveau à choisir (StarsMenu.kt), puis la dernière étoile attrapée, puis la grande étoile du score
// (StarsEnd.kt). Une seule matière partout : le crayon gras de StarsArt.kt.
//
// Les règles (niveaux, chrono, score, records) passent toujours par [ArcadeController] ; la chute (six étoiles
// à la fois, tailles, durées, accélération, zones de toucher) est inchangée.
// ===========================================================================

/** Taille de la super étoile (dp). */
private const val SUPER_STAR_DP = 190
/** Étoiles qui tombent en même temps. */
private const val RAIN_SLOTS = 6
/** Côté de l'emplacement d'une étoile (= sa zone de toucher) par rapport à la taille tirée au sort. */
private const val STAR_SIZE_MUL = 1.9f
/** Notes des étoiles soufflées par l'onde de la super étoile (elles montent). */
private val SWEEP_NOTES = doubleArrayOf(1046.5, 1174.7, 1318.5, 1568.0, 1760.0, 2093.0)

// ---------------------------------------------------------------------------
// Le décor : la nuit au crayon et l'observatoire
// ---------------------------------------------------------------------------

/** Où l'observatoire est posé (px), et l'angle de sa lunette. */
internal class StarScene(val w: Float, val h: Float, right: Float = 0f) {
    val land = w > h
    val obsW = if (land) min(w * 0.165f, h * 0.36f) else min(w * 0.28f, h * 0.17f)
    val obsCx: Float
    /** Bas de l'image de l'observatoire. */
    val obsBottom: Float
    init {
        // le décor est cadré « Crop » (voir [StarsBackdrop]) : on retrouve la crête de la colline à l'écran
        val iw = if (land) 2304f else 1024f; val ih = if (land) 1024f else 2304f
        val s = max(w / iw, h / ih)
        obsCx = w * (if (land) 0.905f else 0.80f) - right * 0.8f
        val ix = (obsCx - (w - iw * s) / 2f) / (iw * s)
        // hauteur de la crête (fraction de l'image) autour de l'observatoire
        val crest = if (land) 0.812f + (ix - 0.85f) * 0.18f else 0.703f - (ix - 0.77f) * 0.10f
        obsBottom = (h - ih * s) * 0.2f + crest * ih * s + obsW * (if (land) 0.12f else 0.34f)
    }
    val pivotX get() = obsCx
    val pivotY get() = obsBottom - obsW * (OBS_RATIO - OBS_DOME_Y)

    val angle = mutableFloatStateOf(-24f)
    private var target = -24f
    fun aim(x: Float, y: Float) {
        target = (atan2(x - pivotX, pivotY - y) * 180f / PI.toFloat()).coerceIn(-64f, 64f)
    }
    /** La lunette tourne vers sa cible, sans à-coup (et l'image n'est redessinée que si elle bouge vraiment). */
    fun step(dt: Float) {
        val a = angle.floatValue; val d = target - a
        if (abs(d) > 0.12f) angle.floatValue = a + d * min(1f, dt * 4.5f)
    }
}

@Composable
private fun StarsBackdrop(scene: StarScene, obsBase: ImageBitmap?, obsScope: ImageBitmap?, ended: Boolean) {
    Image(
        painter = painterResource(if (scene.land) R.drawable.stars_bg_l else R.drawable.stars_bg_p),
        contentDescription = null, contentScale = ContentScale.Crop,
        // cadrée plutôt vers le haut : la lune et les collines restent visibles
        alignment = BiasAlignment(0f, -0.6f), modifier = Modifier.fillMaxSize()
    )
    if (obsBase != null && obsScope != null) {
        val show = remember { Animatable(0f) }
        // écran de fin en portrait : la guirlande des scores pend devant la colline, l'observatoire lui laisse la place
        val visible = !ended || scene.land
        LaunchedEffect(visible) { show.animateTo(if (visible) 1f else 0f) }
        Canvas(Modifier.fillMaxSize()) {
            val a = show.value
            if (a <= 0.003f) return@Canvas
            crayonSprite(obsBase, scene.obsCx, scene.obsBottom - obsBase.height / 2f, obsBase.width.toFloat(), 0f, a)
            withTransform({ rotate(scene.angle.floatValue, Offset(scene.pivotX, scene.pivotY)) }) {
                crayonSprite(obsScope, scene.pivotX, scene.pivotY - obsScope.height / 2f, obsScope.width.toFloat(), 0f, a)
            }
        }
    }
}

// ---------------------------------------------------------------------------
// La chute
// ---------------------------------------------------------------------------

/** Les étoiles en vol : six emplacements qui se remplissent sans cesse. Tout avance dans une seule boucle d'images. */
private class StarRain {
    val stars = StarField(RAIN_SLOTS)
    val pops = StarPopState()
    private val progress = FloatArray(RAIN_SLOTS)
    private val xFrac = FloatArray(RAIN_SLOTS)
    private val sizeDp = IntArray(RAIN_SLOTS)
    private val dur = FloatArray(RAIN_SLOTS) { 1000f }
    /** Les six étoiles de départ n'arrivent pas ensemble (ms à attendre). */
    private val wait = FloatArray(RAIN_SLOTS) { it * 350f }
    private val spawn = BooleanArray(RAIN_SLOTS) { true }
    private val gfx = SuperStarGfx()
    private var superBorn = 0f
    /** Emplacement occupé par la super étoile (-1 : aucun). */
    var superSlot = -1
        set(v) { if (v >= 0 && v != field) superBorn = SuperStarClock.now(); field = v }
    /** 1 en jeu ; descend à 0 quand la partie se termine : les étoiles encore en vol s'effacent. */
    var fade = 1f
    private var time = 0f
    var w = 0f; var h = 0f; var dp = 1f
    /** Lu par le dessin : seul le Canvas est refait à chaque image. */
    val frame = mutableIntStateOf(0)

    private fun slotPx(i: Int): Float = (if (i == superSlot) SUPER_STAR_DP else sizeDp[i]) * dp
    /** L'emplacement [i] repart d'en haut avec une nouvelle étoile (à l'image suivante). */
    fun respawn(i: Int) { spawn[i] = true; stars.live[i] = false }

    fun step(dtMs: Float, controller: ArcadeController) {
        val s = dtMs / 1000f
        time += s
        pops.step(s)
        if (w <= 0f) return
        for (i in 0 until RAIN_SLOTS) {
            if (wait[i] > 0f) { wait[i] -= dtMs; continue }
            if (spawn[i]) {
                spawn[i] = false
                xFrac[i] = Random.nextFloat()
                sizeDp[i] = (Random.nextInt(64, 116) * STAR_SIZE_MUL).toInt()
                stars.variant[i] = Random.nextInt(0, 100)
                dur[i] = (Random.nextInt(4200, 7800) / controller.speedFactor()).toInt().coerceAtLeast(700).toFloat()
                progress[i] = 0f
            } else if (!controller.paused) {
                // ([StarField.timeScale] : le ciel ralentit pendant l'élan de la super étoile)
                progress[i] = min(1f, progress[i] + dtMs * stars.timeScale / dur[i])
                if (progress[i] >= 1f) spawn[i] = true
            }
            val px = slotPx(i)
            stars.size[i] = px
            stars.cx[i] = (w - px) * xFrac[i] + px / 2f
            stars.cy[i] = -px + (h + 2f * px) * progress[i] + px / 2f
            stars.live[i] = i != superSlot && progress[i] < 1f
        }
    }

    /** Emplacement touché en (x, y), ou -1. La super étoile est devant, puis la dernière dessinée. */
    fun hit(x: Float, y: Float): Int {
        val s = superSlot
        if (s >= 0 && inside(s, x, y)) return s
        for (i in RAIN_SLOTS - 1 downTo 0) if (i != s && inside(i, x, y)) return i
        return -1
    }
    private fun inside(i: Int, x: Float, y: Float): Boolean {
        if (spawn[i] || wait[i] > 0f) return false
        return abs(x - stars.cx[i]) <= stars.size[i] / 2f && abs(y - stars.cy[i]) <= stars.size[i] / 2f
    }

    fun kind(i: Int): StarKind = StarKind.of(stars.variant[i], i)
    /** Largeur visible de l'étoile de l'emplacement [i] (tailles un peu variées dans leur zone de toucher). */
    fun visiblePx(i: Int): Float = stars.size[i] * (0.60f + ((stars.variant[i] * 7 + i * 2) % 4) * 0.033f)

    fun draw(ds: DrawScope, art: StarArt) {
        for (i in 0 until RAIN_SLOTS) {
            if (i == superSlot || !stars.live[i]) continue
            val sprites = art.big[kind(i).ordinal]
            // le trait « vibre » doucement, chaque étoile à son tour
            val img = sprites[((time * 3.2f + i * 0.37f).toInt()) and 1] ?: sprites[0] ?: continue
            val v = visiblePx(i); val x = stars.cx[i]; val y = stars.cy[i]
            // traits de craie : plus elle tombe vite, plus ils sont longs
            val len = v * (0.20f + 900f / dur[i]).coerceAtMost(0.95f)
            for (k in -1..1) {
                val lx = x + k * v * 0.20f; val y1 = y - v * (if (k == 0) 0.66f else 0.52f)
                ds.drawLine(StarCream.copy(alpha = (if (k == 0) 0.50f else 0.30f) * fade), Offset(lx, y1), Offset(lx, y1 - len * (if (k == 0) 1f else 0.6f)), 3.4f * dp, StrokeCap.Round)
            }
            ds.crayonSprite(img, x, y, v * (0.3f + 0.7f * fade), 9f * sin(time * 1.5f + stars.variant[i]), fade)
        }
        val s = superSlot
        if (s >= 0 && !spawn[s] && wait[s] <= 0f) ds.drawIntoCanvas {
            val t = SuperStarClock.now()
            drawSuperStarIdle(it.nativeCanvas, gfx, art, stars.cx[s], stars.cy[s], stars.size[s], t, t - superBorn, dp)
        }
        pops.draw(ds, art, dp)
    }
}

// ---------------------------------------------------------------------------
// L'écran
// ---------------------------------------------------------------------------

/** Pluie d'étoiles : l'observatoire, trois niveaux, la chute, la super étoile, les records. */
@Composable
fun StarsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val controller = rememberArcadeController(
        gameKey = HighScores.Games.STARS,
        durationSec = Settings.starsDurationNow(),
        withLevels = true,
        speedRamp = true
    )
    val art = remember(density) { StarArt(density) }
    LaunchedEffect(art) { withContext(Dispatchers.Default) { art.bake(crayonKit(context, density)) } }

    DarkEdges()
    // le ciel et les étoiles vont jusqu'aux bords du téléphone ; les boutons restent à l'écart des barres
    val safe = WindowInsets.safeDrawing
    val dens = LocalDensity.current; val dir = LocalLayoutDirection.current
    BoxWithConstraints(Modifier.bleed().fillMaxSize().background(Color(0xFF2C3FB4)).clipToBounds()) {
        val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
        val right = safe.getRight(dens, dir).toFloat()
        val scene = remember(w, h, right) { StarScene(w, h, right) }
        val menu = rememberStarsMenuArt(w - safe.getLeft(dens, dir) - right, h - safe.getTop(dens) - safe.getBottom(dens), scene)
        StarsBackdrop(scene, menu.obsBase, menu.obsScope, controller.phase == ArcadePhase.GAME_OVER)
        when (controller.phase) {
            ArcadePhase.LEVEL_SELECT -> Box(Modifier.fillMaxSize().unbleed()) { StarsMenu(controller, art, menu, scene, onBack) }
            ArcadePhase.NAME_ENTRY -> controller.phase = ArcadePhase.GAME_OVER   // (plus de saisie de nom)
            ArcadePhase.PLAYING, ArcadePhase.GAME_OVER -> StarsPlay(controller, art, scene, onBack)
        }
    }
}

/** La partie, puis l'écran de fin par-dessus les dernières étoiles qui s'effacent. */
@Composable
private fun StarsPlay(controller: ArcadeController, art: StarArt, scene: StarScene, onBack: () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val superPx = SUPER_STAR_DP * density
    // (tout neuf à chaque partie : rien de la précédente ne déborde sur celle-ci)
    val rain = remember(controller, controller.startToken) { StarRain() }
    val burst = remember(controller, controller.startToken) { SuperStarBurst() }
    val playing = controller.phase == ArcadePhase.PLAYING

    // Super étoile : 1 ou 2 apparitions par partie, dans des emplacements aléatoires
    LaunchedEffect(rain) {
        val totalMs = controller.durationSec * 1000L
        val count = if (Random.nextBoolean()) 1 else 2
        // instants d'apparition ABSOLUS depuis le début de la partie (entre 20 % et 80 % de la durée)
        val times = (1..count).map { Random.nextLong(totalMs / 5, totalMs * 4 / 5) }.sorted()
        // temps de JEU écoulé (dt borné, rien en pause)
        var playedMs = 0L; var hideAt = 0L; var next = 0
        var last = android.os.SystemClock.elapsedRealtime()
        while (controller.phase == ArcadePhase.PLAYING) {
            kotlinx.coroutines.delay(50)
            val now = android.os.SystemClock.elapsedRealtime()
            val dt = (now - last).coerceIn(0L, 250L)
            last = now
            if (controller.paused) continue
            playedMs += dt
            if (rain.superSlot >= 0 && playedMs >= hideAt) rain.superSlot = -1   // disponible 9 secondes
            if (next < times.size && playedMs >= times[next] && rain.superSlot < 0) {
                rain.superSlot = Random.nextInt(0, RAIN_SLOTS)
                hideAt = playedMs + 9000L
                next++
            }
        }
        rain.superSlot = -1
    }

    // la boucle du jeu : elle s'arrête une fois les dernières étoiles effacées
    LaunchedEffect(rain, scene) {
        var last = withFrameNanos { it }
        val tick: (Long) -> Unit = { now ->
            val dt = ((now - last) / 1_000_000f).coerceIn(0f, 50f); last = now
            rain.step(dt, controller)
            if (controller.phase == ArcadePhase.PLAYING) {
                val s = rain.superSlot
                if (s >= 0 && rain.stars.cy[s] > 0f) scene.aim(rain.stars.cx[s], rain.stars.cy[s])
                scene.step(dt / 1000f)
            } else rain.fade = max(0f, rain.fade - dt / 450f)
            rain.frame.intValue++
        }
        while (rain.fade > 0f) withFrameNanos(tick)
    }
    if (!playing) LaunchedEffect(scene) {
        // l'écran de fin : la lunette se tourne vers la grande étoile du score
        scene.aim(if (scene.land) scene.w * 0.22f else scene.w * 0.5f, scene.h * 0.33f)
        var last = withFrameNanos { it }
        repeat(180) { withFrameNanos { now -> scene.step(((now - last) / 1e9f).coerceIn(0f, 0.05f)); last = now } }
    }

    val onDown by rememberUpdatedState<(Offset) -> Unit>({ pos ->
        val i = rain.hit(pos.x, pos.y)
        if (i >= 0) {
            val cx = rain.stars.cx[i]; val cy = rain.stars.cy[i]
            Haptics.tap(context)
            scene.aim(cx, cy)
            if (i == rain.superSlot) {
                // l'étoile prend son élan puis vole en éclats : le bonus (18 points) arrive avec les petites étoiles
                // qui filent vers le score, et l'onde fait éclater les autres étoiles une à une
                SoundEngine.playSuperStar()
                rain.superSlot = -1
                burst.start(Offset(cx, cy), superPx, 18, controller)
            } else {
                rain.pops.add(cx, cy, rain.visiblePx(i), rain.kind(i))
                SoundEngine.playChime()
                controller.pops++
                controller.addPoints(1)
            }
            rain.respawn(i)
        }
    })
    Canvas(
        Modifier.fillMaxSize().pointerInput(rain, playing) {
            if (!playing) return@pointerInput
            // chaque doigt qui se pose attrape une étoile, tout de suite
            awaitPointerEventScope {
                while (true) {
                    val changes = awaitPointerEvent().changes
                    for (k in changes.indices) { val c = changes[k]; if (c.changedToDown()) { onDown(c.position); c.consume() } }
                }
            }
        }
    ) {
        @Suppress("UNUSED_VARIABLE") val f = rain.frame.intValue
        rain.w = size.width; rain.h = size.height; rain.dp = density
        if (rain.fade > 0f) rain.draw(this, art)
    }

    if (playing) {
        // la super étoile touchée : élan, éclats, onde qui souffle les autres étoiles, étoiles vers le score
        val sweepNote = remember { intArrayOf(0) }
        SuperStarBurstLayer(burst, art, controller, rain.stars) { slot ->
            rain.pops.add(rain.stars.cx[slot], rain.stars.cy[slot], rain.visiblePx(slot), rain.kind(slot))
            Haptics.tap(context)
            SoundEngine.playXylo(SWEEP_NOTES[sweepNote[0]++ % SWEEP_NOTES.size], 900, 0.5f)
            rain.respawn(slot)
        }
        ArcadeTimer(controller)
        if (controller.scored) {
            LastSecondsGlow(controller)
            Box(Modifier.fillMaxSize().unbleed()) { StarsHud(controller, art) }
        }
        // en pleine partie, « retour » ouvre la pause ; la quitter ramène au choix du niveau (pas à l'île des jeux)
        val pause = rememberGamePause(true)
        LaunchedEffect(pause.open) { controller.held = pause.open }
        DisposableEffect(Unit) { onDispose { controller.held = false } }
        Box(Modifier.fillMaxSize().unbleed()) { BackButton(onBack = pause::show) }
        GamePauseMenu(pause, Color(0xFF3548BE), onRestart = { controller.startGame(controller.level) }, onQuit = { controller.phase = ArcadePhase.LEVEL_SELECT })
    } else Box(Modifier.fillMaxSize().unbleed()) {
        // les étoiles attrapées retombent et se versent dans la grande étoile du score
        StarsGameOver(controller, art.minis, onReplay = { controller.phase = ArcadePhase.LEVEL_SELECT }, onBack = onBack)
    }
}

// ---------------------------------------------------------------------------
// Bandeau de jeu
// ---------------------------------------------------------------------------

private val HurryPink = Color(0xFFE8386F)

/** Taille de texte fixée en dp : les chiffres restent dans leur galet, quel que soit le réglage de police du téléphone. */
@Composable
internal fun crayonTextSize(dp: Float): TextUnit = with(LocalDensity.current) { dp.dp.toSp() }

/** Cadran dessiné : la part de temps [frac] en couleur. */
internal fun DrawScope.crayonClock(cx: Float, cy: Float, r: Float, frac: Float, color: Color) {
    val i = r * 0.80f
    drawCircle(StarInk, r, Offset(cx, cy))
    drawCircle(StarCream, i, Offset(cx, cy))
    drawArc(color, -90f, 360f * frac.coerceIn(0f, 1f), true, Offset(cx - i, cy - i), Size(2f * i, 2f * i))
    drawLine(StarInk, Offset(cx, cy), Offset(cx, cy - r * 0.52f), r * 0.17f, StrokeCap.Round)
    drawLine(StarInk, Offset(cx, cy), Offset(cx + r * 0.36f, cy + r * 0.16f), r * 0.17f, StrokeCap.Round)
}

/** Chrono, étoiles attrapées et score sur trois galets de cire, comme les boutons de l'écran de fin. */
@Composable
private fun StarsHud(controller: ArcadeController, art: StarArt) {
    if (art.stage < 1) return
    val secs by remember(controller) { derivedStateOf { ((controller.timeLeftMs + 999) / 1000).toInt() } }
    val urgent by remember(controller) { derivedStateOf { controller.timeLeftMs in 1..5000 } }
    val punch = remember { Animatable(1f) }
    LaunchedEffect(controller.score) {
        if (controller.score > 0) { punch.snapTo(1.16f); punch.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }
    }
    Row(Modifier.fillMaxWidth().padding(start = 60.dp, end = 6.dp, top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        HudPill(
            if (urgent) art.chipUrgent ?: art.chipTime else art.chipTime, HUD_TIME_W,
            // les cinq dernières secondes, le galet du chrono bat
            Modifier.graphicsLayer { val k = if (urgent) 1f + 0.05f * sin(controller.timeLeftMs * 0.0126f) else 1f; scaleX = k; scaleY = k }
        ) {
            Canvas(Modifier.size(24.dp)) {
                val r = size.minDimension / 2f
                crayonClock(r, r, r, controller.timeLeftMs / (controller.durationSec * 1000f), if (urgent) HurryPink else Color(0xFFFFB32E))
            }
            HudNumber("%d:%02d".format(secs / 60, secs % 60), 22f, Modifier.padding(start = 6.dp))
        }
        Spacer(Modifier.weight(1f))
        HudPill(art.chipStars, HUD_STARS_W) {
            art.mini[0]?.let { Image(it, null, Modifier.size(24.dp)) }
            HudNumber("${controller.pops}", if (controller.pops >= 100) 19f else 22f, Modifier.padding(start = 4.dp))
        }
        Spacer(Modifier.width(4.dp))
        val label = stringResource(R.string.score_label)
        Box(
            Modifier
                .onGloballyPositioned { controller.scoreAnchor = it.positionInRoot() + Offset(it.size.width / 2f, it.size.height / 2f) }
                .graphicsLayer { scaleX = punch.value; scaleY = punch.value }
                .semantics { contentDescription = "$label ${controller.score}" }
        ) {
            HudPill(art.chipScore, HUD_SCORE_W) { HudNumber("${controller.score}", if (controller.score >= 1000) 21f else 27f, Modifier) }
            // record battu en cours de partie : la couronne se pose sur le galet
            val crown = art.crown
            if (crown != null && controller.bestAtStart > 0 && controller.score > controller.bestAtStart) {
                val drop = remember { Animatable(0f) }
                LaunchedEffect(Unit) { drop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }
                Image(crown, null, Modifier.align(Alignment.TopEnd).size(30.dp, 22.dp).graphicsLayer {
                    translationY = (-2f - 26f * (1f - drop.value)) * density; translationX = -2f * density; rotationZ = 16f; alpha = drop.value.coerceIn(0f, 1f)
                })
            }
        }
    }
}

@Composable
private fun HudNumber(text: String, sizeDp: Float, modifier: Modifier) {
    Text(text, color = StarInk, fontFamily = StarFont, fontWeight = FontWeight.Black, fontSize = crayonTextSize(sizeDp), maxLines = 1, softWrap = false, modifier = modifier)
}

@Composable
private fun HudPill(bg: ImageBitmap?, widthDp: Float, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.width(widthDp.dp).height(HUD_H.dp), contentAlignment = Alignment.Center) {
        if (bg != null) Image(bg, null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        Row(Modifier.padding(bottom = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) { content() }
    }
}

/** Les cinq dernières secondes : une lueur rose bat doucement au bord de l'écran (plus d'éclair sur tout l'écran). */
@Composable
private fun LastSecondsGlow(controller: ArcadeController) {
    val on by remember(controller) { derivedStateOf { controller.timeLeftMs in 1..5000 } }
    if (!on) return
    Spacer(Modifier.fillMaxSize().drawWithCache {
        // (dégradé rond dans un carré, étiré à l'écran : la lueur suit les quatre bords)
        val m = size.maxDimension
        val b = Brush.radialGradient(0.68f to Color(0x00FF6FA0), 1f to Color(0xB0FF6FA0), center = Offset(m / 2f, m / 2f), radius = m * 0.66f)
        onDrawBehind {
            scale(size.width / m, size.height / m, Offset.Zero) { drawRect(b, size = Size(m, m), alpha = 0.55f + 0.30f * sin(controller.timeLeftMs * 0.0063f)) }
        }
    })
}

internal fun crayonKit(context: android.content.Context, density: Float) =
    CrayonKit(density, runCatching { androidx.core.content.res.ResourcesCompat.getFont(context, R.font.rubik_black) }.getOrNull())
