package com.goodbrainrot.app.ui.boat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.goodbrainrot.app.R
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.clickableNoRipple
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ===========================================================================
// « Turbo Glisse » (démo) — l'écran : la vue OpenGL, les commandes (manette par défaut : croix directionnelle en bas à
// droite, boutons Glisser et Plonger en bas à gauche ; ou les anciennes moitiés d'écran), un affichage sans mots
// (chrono, meilleur tour, étoiles de mer, perles, jauge de turbo) et le panneau de réglages PROVISOIRE.
// ===========================================================================

private val BoatFont = FontFamily(
    Font(R.font.rubik_medium, FontWeight.Medium), Font(R.font.rubik_bold, FontWeight.Bold), Font(R.font.rubik_black, FontWeight.Black)
)
private val Ink = Color(0xFF0F3550)
private val Glass = Brush.verticalGradient(listOf(Color(0xD9FFFFFF), Color(0xA6FFFFFF)))
private val LevelColors = arrayOf(Color(0xFF8CFF59), Color(0xFFFFD62E), Color(0xFFFF5CCC))
private val Digits = TextStyle(fontFamily = BoatFont, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum", color = Ink)
/** Couleurs des boutons : Glisser corail-orange (comme les gerbes de la glissade), Plonger bleu franc (comme les panneaux). */
private val DriftCol = Color(0xFFFF7A2F)
private val DriftDark = Color(0xFFC2410C)
private val DiveCol = Color(0xFF2F80ED)
private val DiveDark = Color(0xFF1849A9)
private val PearlPink = Color(0xFFF4B5DA)

/** PROVISOIRE — textes du panneau de test (français seulement : cet outil disparaîtra avec la démo). */
private object BoatDemoText {
    const val TITLE = "Réglages provisoires (test)"
    const val OPEN = "Réglages de test"
    const val CLOSE = "Fermer"
    const val AUTO = "Pilote auto"
    const val RESTART = "Recommencer"
    const val RENDER = "Image : %s ms · rendu %d %%"
}

private fun lapText(sec: Float, hundredths: Boolean): String {
    val cs = (sec * 100f).toInt()
    val m = cs / 6000; val s = (cs / 100) % 60
    return if (hundredths) String.format(Locale.US, "%d:%02d.%02d", m, s, cs % 100)
    else String.format(Locale.US, "%d:%02d.%d", m, s, (cs / 10) % 10)
}

@Composable
fun BoatScreen(onBack: () -> Unit) {
    // le lagon (tracé, relief, géométrie) se prépare hors du fil principal : l'écran s'ouvre tout de suite
    var world by remember { mutableStateOf<BoatWorld?>(null) }
    LaunchedEffect(Unit) {
        BoatTuning.loadControls()
        world = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { BoatTrack.ensure(); BoatRenderer.prewarm(); BoatWorld() }
    }
    val w = world
    if (w == null) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF8ED6F5), Color(0xFF1B8FB0))))) {
            BackButton(onBack = onBack, modifier = Modifier.align(Alignment.TopStart))
        }
    } else BoatGame(w, onBack)
}

@Composable
private fun BoatGame(world: BoatWorld, onBack: () -> Unit) {
    val context = LocalContext.current
    val renderer = remember { BoatRenderer(world) }
    val glView = remember { BoatGlView(context, renderer) }
    var glFailed by remember { mutableStateOf(false) }
    var panel by remember { mutableStateOf(false) }
    val minimap by com.goodbrainrot.app.Settings.boatMinimap
    val scheme by com.goodbrainrot.app.Settings.boatScheme
    val pad = scheme == BoatTuning.PAD

    // la vue GL et les sons suivent le cycle de vie : rien ne tourne en arrière-plan
    DisposableEffect(glView) {
        BoatSound.start(context)
        onDispose { glView.onPause(); BoatSound.stop(); world.input = 0; world.inputDrift = false; world.diveRequest = false }
    }
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, glView) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            when (e) {
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> { glView.onPause(); BoatSound.stop(); world.input = 0; world.inputDrift = false; world.diveRequest = false }
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> { glView.onResume(); BoatSound.start(context) }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(renderer) {
        repeat(16) { kotlinx.coroutines.delay(250); if (renderer.failed) glFailed = true }
    }

    // --- ce que l'affichage lit dans la simulation (les valeurs rapides ne sont lues qu'au dessin)
    val charge = remember { mutableFloatStateOf(0f) }
    val boost = remember { mutableFloatStateOf(0f) }
    val pulse = remember { mutableFloatStateOf(0f) }
    val diveReady = remember { mutableFloatStateOf(1f) }
    var timeText by remember { mutableStateOf(lapText(0f, false)) }
    var bestText by remember { mutableStateOf("") }
    var popText by remember { mutableStateOf("") }
    var popBest by remember { mutableStateOf(false) }
    var popUntil by remember { mutableFloatStateOf(0f) }
    var popShown by remember { mutableStateOf(false) }
    var hint by remember { mutableStateOf(true) }
    val starTotal = BoatPickups.starN
    val pearlTotal = BoatPickups.pearlN
    var starText by remember { mutableStateOf("0/$starTotal") }
    var starCount by remember { mutableIntStateOf(0) }
    var pearlText by remember { mutableStateOf("0/$pearlTotal") }
    var pearlCount by remember { mutableIntStateOf(0) }
    var popStars by remember { mutableStateOf("") }
    var popStarsBest by remember { mutableStateOf(false) }
    var popPearls by remember { mutableStateOf("") }
    var popPearlsBest by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf("") }
    // une barrière barre la route : le bouton Plonger palpite ; tant que l'enfant n'est jamais passé dessous, une bulle l'explique
    var barrierNear by remember { mutableStateOf(false) }
    var diveHint by remember { mutableStateOf(false) }
    // état des commandes tactiles (dessin des appuis)
    val padSide = remember { mutableIntStateOf(0) }
    val driftHeld = remember { mutableStateOf(false) }
    val diveHeld = remember { mutableStateOf(false) }
    LaunchedEffect(world) {
        var token = world.lapToken; var tenth = -1; var t0 = 0L; var infoAt = 0f; var st = -1; var pe = -1; var under = world.underToken
        while (true) {
            val now = withFrameNanos { it }
            if (t0 == 0L) t0 = now
            val t = (now - t0) / 1e9f
            charge.floatValue = world.charge; boost.floatValue = world.boost; pulse.floatValue = t; diveReady.floatValue = world.diveReady
            val tn = (world.lapTime * 10f).toInt()
            if (tn != tenth) { tenth = tn; timeText = lapText(world.lapTime, false) }
            if (world.stars != st) { st = world.stars; starCount = st; starText = "$st/$starTotal" }
            if (world.pearls != pe) { pe = world.pearls; pearlCount = pe; pearlText = "$pe/$pearlTotal" }
            if (world.lapToken != token) {
                token = world.lapToken
                popText = lapText(world.lastLap, true); popBest = world.lastWasBest; popUntil = t + 2.6f
                popStars = "${world.lastStars}/$starTotal"; popStarsBest = world.lastStarsBest
                popPearls = "${world.lastPearls}/$pearlTotal"; popPearlsBest = world.lastPearlsBest
                bestText = if (world.bestLap > 0f) lapText(world.bestLap, true) else ""
            }
            if (BoatTuning.autopilot) {
                // (pilote auto : la manette montre ce qu'il fait — démo, vidéos)
                val s = world.autoShowSide
                if (padSide.intValue != s) padSide.intValue = s
                if (driftHeld.value != world.autoShowDrift) driftHeld.value = world.autoShowDrift
                val dv = world.diveFresh
                if (diveHeld.value != dv) diveHeld.value = dv
            }
            if (world.underToken != under) { under = world.underToken; com.goodbrainrot.app.Settings.setBoatDiveTaught() }
            val ahead = world.barrierAhead
            val near = ahead < 60f && !world.diving
            if (near != barrierNear) barrierNear = near
            val dh = !com.goodbrainrot.app.Settings.boatDiveTaught.value && ahead < 80f && !BoatTuning.autopilot
            if (dh != diveHint) diveHint = dh
            popShown = t < popUntil
            if (hint && (world.input != 0 || t > 9f || BoatTuning.autopilot)) hint = false
            if (panel && t > infoAt) {
                infoAt = t + 0.5f
                info = String.format(Locale.FRANCE, BoatDemoText.RENDER, String.format(Locale.FRANCE, "%.1f", renderer.workMs), (renderer.scale * 100f).toInt())
            }
        }
    }
    androidx.activity.compose.BackHandler(enabled = panel) { panel = false }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF8ED6F5), Color(0xFF1B8FB0))))) {
        val landscape = maxWidth > maxHeight
        val panelW = if (maxWidth < 620.dp) maxWidth * 0.5f else 300.dp
        // (portrait : le panneau laisse au moins [FREE_MIN_PORTRAIT] au jeu, pour l'affichage du haut, le bateau et la jauge)
        val panelH = minOf(maxHeight * 0.5f, maxHeight - FREE_MIN_PORTRAIT).coerceAtLeast(maxHeight * 0.38f)
        val freeEnd = if (panel && landscape) panelW else 0.dp
        val freeBottom = if (panel && !landscape) panelH else 0.dp
        val density = LocalDensity.current
        val freeW = with(density) { (maxWidth - freeEnd).toPx() }
        val freeH = with(density) { (maxHeight - freeBottom).toPx() }
        // touchers commencés sur le panneau de test : pour lui seul (défilement, curseurs), jamais pour la barre.
        // (Le panneau ne « mange » plus les touchers lui-même : consommer la fin d'un geste bloquait son défilement.)
        val panelX = if (panel && landscape) freeW else Float.MAX_VALUE
        val panelY = if (panel && !landscape) with(density) { (maxHeight - panelH).toPx() } else Float.MAX_VALUE
        // jauge de turbo : en portrait avec la manette, posée au-dessus des commandes (sinon elle les chevaucherait)
        val gaugePad = if (landscape) 14.dp else if (pad) GAUGE_PAD_PAD else GAUGE_PAD_PORTRAIT
        // le bateau reste au milieu de la zone libre quand le panneau est ouvert. En portrait, il remonte assez pour
        // que la jauge de turbo, posée au bas de la zone libre, passe sous sa coque au lieu de la couvrir
        // (sans panneau, la caméra de poursuite garde le bas du bateau vers [BOAT_BOTTOM] de la hauteur de l'écran).
        val gaugeTop = gaugePad + GAUGE_H + 10.dp
        // bulle d'aide « plonge » : en haut à gauche, sans passer sous la mini-carte
        // (portrait étroit : la ligne étoiles + perles, centrée, déborderait sous la mini-carte — on la descend d'un cran)
        val mapTop = if (!landscape && maxWidth - freeEnd < 420.dp) 90.dp else 64.dp
        val hintMax = if (minimap) maxWidth - freeEnd - (if (landscape) 100.dp else MINIMAP_PORTRAIT) - 30.dp else maxWidth - freeEnd - 20.dp
        SideEffect {
            renderer.shiftX = -(freeEnd / maxWidth)
            renderer.shiftY = if (freeBottom > 0.dp) maxOf(
                (freeBottom / maxHeight) * 1.2f,
                2f * ((freeBottom - maxHeight * (1f - BOAT_BOTTOM) + gaugeTop) / maxHeight)
            ) else if (!landscape) maxOf(0f, 2f * ((gaugeTop - maxHeight * (1f - BOAT_BOTTOM)) / maxHeight)) else 0f
        }

        Box(
            modifier = Modifier.fillMaxSize().pointerInput(freeW, freeH, panelX, panelY, scheme) {
                // Manette : chaque doigt reçoit un rôle à l'appui (croix, Glisser, Plonger, rien) et le garde jusqu'au
                // lever — on peut tenir Glisser d'un pouce et diriger de l'autre, et faire rouler le pouce d'une flèche
                // à l'autre sans le lever (le côté suit le doigt, avec un peu d'hystérésis au milieu).
                // Autres schémas : moitié gauche / moitié droite de la zone libre, le dernier doigt posé commande ;
                // double tape = un nouvel appui sur un côté moins de [BoatTuning.dtapWin] après le dernier lever de
                // doigt de ce même côté — ce doigt-là demande la glissade. Le bouton Plonger marche partout.
                val g = ControlGeom(this, freeW, freeH)
                awaitPointerEventScope {
                    val ids = LongArray(10); val roles = IntArray(10); val sides = IntArray(10); val drifts = BooleanArray(10); var n = 0
                    val lastUp = LongArray(2) { Long.MIN_VALUE / 2 }      // [0] gauche, [1] droite (ms, horloge des évènements)
                    var shownSide = 0
                    while (true) {
                        val e = awaitPointerEvent()
                        val now = if (e.changes.isEmpty()) android.os.SystemClock.uptimeMillis() else e.changes[0].uptimeMillis
                        // (doigts levés, ou disparus sans « lever » : retour d'arrière-plan, geste système)
                        var k = 0
                        while (k < n) {
                            val id = ids[k]
                            val still = e.changes.any { it.id.value == id && it.pressed }
                            if (!still) {
                                if (roles[k] == ROLE_HALF) lastUp[if (sides[k] < 0) 0 else 1] = now
                                for (j in k until n - 1) { ids[j] = ids[j + 1]; roles[j] = roles[j + 1]; sides[j] = sides[j + 1]; drifts[j] = drifts[j + 1] }; n--
                            } else k++
                        }
                        for (c in e.changes) {
                            if (c.changedToDown() && !c.isConsumed && n < 10 && c.position.x < panelX && c.position.y < panelY) {
                                val p = c.position
                                val role = g.hit(p.x, p.y, scheme == BoatTuning.PAD)
                                ids[n] = c.id.value; roles[n] = role; drifts[n] = false
                                when (role) {
                                    ROLE_DIVE -> {
                                        world.diveRequest = true
                                        if (world.diveReady >= 1f && !world.diving) com.goodbrainrot.app.audio.Haptics.medium() else com.goodbrainrot.app.audio.Haptics.tap(0.1f)
                                    }
                                    ROLE_DRIFT -> com.goodbrainrot.app.audio.Haptics.light()
                                    ROLE_PAD -> sides[n] = if (p.x < g.padCx) -1 else 1
                                    ROLE_HALF -> {
                                        val side = if (p.x < freeW / 2f) -1 else 1
                                        sides[n] = side
                                        drifts[n] = c.uptimeMillis - lastUp[if (side < 0) 0 else 1] <= (BoatTuning.dtapWin * 1000f).toLong()
                                    }
                                }
                                n++
                            }
                        }
                        // le pouce roule sur la croix : le côté suit le doigt
                        for (j in 0 until n) if (roles[j] == ROLE_PAD) {
                            val c = e.changes.firstOrNull { it.id.value == ids[j] } ?: continue
                            if (c.position.x > g.padCx + g.hyst) sides[j] = 1 else if (c.position.x < g.padCx - g.hyst) sides[j] = -1
                        }
                        var steer = 0; var drift = false; var dive = false; var half = -1
                        for (j in 0 until n) when (roles[j]) {
                            ROLE_PAD -> steer = sides[j]
                            ROLE_DRIFT -> drift = true
                            ROLE_DIVE -> dive = true
                            ROLE_HALF -> half = j
                        }
                        if (scheme == BoatTuning.PAD) {
                            world.inputDrift = drift; world.input = steer
                        } else {
                            world.inputDrift = half >= 0 && drifts[half]
                            world.input = if (half >= 0) sides[half] else 0
                        }
                        // petit « tic » à chaque flèche enfoncée
                        if (scheme == BoatTuning.PAD && steer != shownSide) {
                            if (steer != 0) com.goodbrainrot.app.audio.Haptics.tap(0.22f)
                            shownSide = steer
                        }
                        if (padSide.intValue != steer) padSide.intValue = steer
                        if (driftHeld.value != drift) driftHeld.value = drift
                        if (diveHeld.value != dive) diveHeld.value = dive
                    }
                }
            }
        ) {
            AndroidView(factory = { glView.also { it.onResume() } }, modifier = Modifier.fillMaxSize())

            // --- zone de jeu libre : jauge, commandes, repères du début, temps du tour bouclé
            Box(modifier = Modifier.fillMaxSize().padding(end = freeEnd, bottom = freeBottom)) {
                if (hint && !pad) SideHints(pulse)
                ChargeGauge(charge, boost, Modifier.align(Alignment.BottomCenter).padding(bottom = gaugePad))
                if (minimap) MiniMap(world, pulse, Modifier.align(Alignment.TopEnd).padding(top = mapTop, end = 10.dp).size(if (landscape) 100.dp else MINIMAP_PORTRAIT))
                AnimatedVisibility(
                    visible = popShown, enter = fadeIn() + scaleIn(initialScale = 0.6f), exit = fadeOut(),
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = if (landscape) 62.dp else 200.dp)
                ) { LapPop(popText, popBest, popStars, popStarsBest, popPearls, popPearlsBest) }
                val starDesc = stringResource(R.string.boat_starfish_count, starCount, starTotal)
                val pearlDesc = stringResource(R.string.boat_pearl_count, pearlCount, pearlTotal)
                if (landscape) Row(Modifier.align(Alignment.TopCenter).padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    TimePill(timeText, bestText, Modifier)
                    Spacer(Modifier.width(8.dp))
                    StarPill(starText, starDesc)
                    if (pearlTotal > 0) { Spacer(Modifier.width(6.dp)); PearlPill(pearlText, pearlDesc) }
                } else Column(Modifier.align(Alignment.TopCenter).padding(top = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    TimePill(timeText, bestText, Modifier)
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StarPill(starText, starDesc)
                        if (pearlTotal > 0) { Spacer(Modifier.width(6.dp)); PearlPill(pearlText, pearlDesc) }
                    }
                }
                // --- commandes : croix en bas à droite, Glisser et Plonger en bas à gauche (Plonger seul dans les
                // anciens schémas, qui dirigent par moitiés d'écran)
                if (pad) {
                    DPad(padSide, pulse, hint, Modifier.align(Alignment.BottomEnd).padding(end = PAD_END, bottom = PAD_BOTTOM).size(PAD_W, PAD_H))
                    ActionButton(
                        DRIFT, stringResource(R.string.boat_btn_drift), stringResource(R.string.boat_btn_drift_desc), DRIFT_D, driftHeld, charge, diveReady, pulse, false,
                        Modifier.align(Alignment.BottomStart).padding(start = BTN_START - LABEL_EXTRA, bottom = DRIFT_BOTTOM - LABEL_H)
                    )
                }
                ActionButton(
                    DIVE, stringResource(R.string.boat_btn_dive), stringResource(R.string.boat_btn_dive_desc), DIVE_D, diveHeld, charge, diveReady, pulse, barrierNear,
                    Modifier.align(Alignment.BottomStart).padding(start = BTN_START + DRIFT_D + BTN_GAP - LABEL_EXTRA, bottom = DIVE_BOTTOM - LABEL_H)
                )
                AnimatedVisibility(
                    visible = diveHint, enter = fadeIn() + scaleIn(initialScale = 0.7f), exit = fadeOut(),
                    modifier = Modifier.align(Alignment.TopStart).padding(start = 10.dp, top = if (landscape) 64.dp else 96.dp)
                ) { DiveHint(stringResource(R.string.boat_hint_dive), pulse, hintMax) }
            }

            BackButton(onBack = onBack, modifier = Modifier.align(Alignment.TopStart))
            if (!panel) TuneButton(Modifier.align(Alignment.TopEnd)) { panel = true }

            if (panel) {
                val shape = if (landscape) RoundedCornerShape(topStart = 22.dp, bottomStart = 22.dp) else RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
                val m = if (landscape) Modifier.align(Alignment.CenterEnd).width(panelW).fillMaxHeight()
                else Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(panelH)
                TuningPanel(m.clip(shape), info, onClose = { panel = false }, onRestart = { world.resetRequested = true })
            }
            if (glFailed) Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF8ED6F5), Color(0xFF1B8FB0)))))
        }
    }
}

// ------------------------------------------------------------------ manette : géométrie et rôles des doigts
private const val ROLE_NONE = 0
private const val ROLE_HALF = 1
private const val ROLE_PAD = 2
private const val ROLE_DRIFT = 3
private const val ROLE_DIVE = 4
private const val DRIFT = 0
private const val DIVE = 1

/** Croix : 160 × 116 dp, à 10 dp du bord droit et 20 dp du bas. */
private val PAD_W = 160.dp
private val PAD_H = 116.dp
private val PAD_END = 10.dp
private val PAD_BOTTOM = 20.dp
/** Boutons : Glisser (80 dp) au coin, Plonger (68 dp) à sa droite, plus haut (comme les boutons A / B d'une manette). */
private val BTN_START = 12.dp
private val DRIFT_D = 80.dp
private val DRIFT_BOTTOM = 28.dp
private val DIVE_D = 68.dp
private val DIVE_BOTTOM = 74.dp
private val BTN_GAP = 10.dp
/** Étiquette sous un bouton (hauteur), et débord de chaque côté (libellés un peu plus larges que le bouton). */
private val LABEL_H = 22.dp
private val LABEL_EXTRA = 10.dp
/** Marge tactile autour des commandes (doigts d'enfant). */
private val HIT_SLOP = 16.dp
private val MINIMAP_PORTRAIT = 112.dp

/** Zones tactiles en pixels (mêmes cotes que le dessin), dans le repère de la zone de jeu. */
private class ControlGeom(d: androidx.compose.ui.unit.Density, freeW: Float, freeH: Float) {
    val padCx: Float; val padCy: Float; val padHw: Float; val padHh: Float
    val driftCx: Float; val driftCy: Float; val driftR: Float
    val diveCx: Float; val diveCy: Float; val diveR: Float
    val hyst: Float
    init {
        with(d) {
            padCx = freeW - (PAD_END + PAD_W / 2).toPx(); padCy = freeH - (PAD_BOTTOM + PAD_H / 2).toPx()
            padHw = (PAD_W / 2 + HIT_SLOP).toPx(); padHh = (PAD_H / 2 + HIT_SLOP).toPx()
            driftCx = (BTN_START + DRIFT_D / 2).toPx(); driftCy = freeH - (DRIFT_BOTTOM + DRIFT_D / 2).toPx(); driftR = (DRIFT_D / 2 + HIT_SLOP).toPx()
            diveCx = (BTN_START + DRIFT_D + BTN_GAP + DIVE_D / 2).toPx(); diveCy = freeH - (DIVE_BOTTOM + DIVE_D / 2).toPx(); diveR = (DIVE_D / 2 + HIT_SLOP).toPx()
            hyst = 7.dp.toPx()
        }
    }

    /** Rôle d'un doigt qui se pose en ([x], [y]). [pad] : schéma manette. */
    fun hit(x: Float, y: Float, pad: Boolean): Int {
        val dd = dist2(x, y, diveCx, diveCy); val dr = dist2(x, y, driftCx, driftCy)
        val inDive = dd < diveR * diveR; val inDrift = pad && dr < driftR * driftR
        if (inDive && (!inDrift || dd / (diveR * diveR) < dr / (driftR * driftR))) return ROLE_DIVE
        if (inDrift) return ROLE_DRIFT
        if (!pad) return ROLE_HALF
        // la croix : son rectangle élargi, prolongé jusqu'aux bords droit et bas de l'écran
        if (x > padCx - padHw && y > padCy - padHh) return ROLE_PAD
        return ROLE_NONE
    }

    private fun dist2(x: Float, y: Float, cx: Float, cy: Float): Float { val dx = x - cx; val dy = y - cy; return dx * dx + dy * dy }
}

/** Bulle d'aide (non bloquante) : petit bouton Plonger dessiné + « Plonge sous les barrières ! ». */
@Composable
private fun DiveHint(text: String, pulse: MutableFloatState, maxW: androidx.compose.ui.unit.Dp) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.widthIn(max = maxW.coerceAtLeast(160.dp)).clip(shape).background(Glass).border(1.5.dp, Color(0xFF2F80ED), shape)
            .padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(34.dp).drawWithCache {
            val r = size.minDimension / 2f
            val icon = divePath(Offset(r, r), r * 0.62f)
            val st = Stroke(r * 0.15f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            onDrawBehind {
                val k = 0.5f + 0.5f * sin(pulse.floatValue * 6f)
                drawCircle(DiveCol, r * (0.86f + 0.10f * k), Offset(r, r))
                drawPath(icon, Color.White, style = st)
            }
        })
        Spacer(Modifier.width(8.dp))
        Text(text, style = TextStyle(fontFamily = BoatFont, fontWeight = FontWeight.Bold, color = Ink), fontSize = 15.sp, lineHeight = 18.sp, maxLines = 2)
    }
}

// ------------------------------------------------------------------ affichage de jeu (sans mots)
@Composable
private fun TimePill(time: String, best: String, modifier: Modifier) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier.clip(shape).background(Glass).border(1.dp, Color(0xCCFFFFFF), shape).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Canvas(Modifier.size(17.dp)) { stopwatch(Ink) }
        Spacer(Modifier.width(5.dp))
        Text(time, style = Digits, fontSize = 18.sp, maxLines = 1)
        if (best.isNotEmpty()) {
            Spacer(Modifier.width(11.dp))
            Canvas(Modifier.size(16.dp)) { star(Color(0xFFF2A100)) }
            Spacer(Modifier.width(4.dp))
            Text(best, style = Digits, fontSize = 15.sp, maxLines = 1)
        }
    }
}

@Composable
private fun LapPop(text: String, best: Boolean, stars: String, starsBest: Boolean, pearls: String, pearlsBest: Boolean) {
    val shadow = Shadow(Color(0x99003050), Offset(0f, 3f), 10f)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(34.dp)) { if (best) star(Color(0xFFFFD62E)) else stopwatch(Color.White) }
            Spacer(Modifier.width(8.dp))
            Text(text, style = Digits.copy(shadow = shadow), color = if (best) Color(0xFFFFE680) else Color.White, fontWeight = FontWeight.Black, fontSize = 40.sp, maxLines = 1)
        }
        // étoiles de mer du tour (dorées quand c'est le record de la séance)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(28.dp)) { starfish() }
            Spacer(Modifier.width(7.dp))
            Text(stars, style = Digits.copy(shadow = shadow), color = if (starsBest) Color(0xFFFFE680) else Color.White, fontWeight = FontWeight.Black, fontSize = 28.sp, maxLines = 1)
            if (pearls.isNotEmpty() && BoatPickups.pearlN > 0) {
                Spacer(Modifier.width(16.dp))
                Canvas(Modifier.size(26.dp)) { pearl() }
                Spacer(Modifier.width(7.dp))
                Text(pearls, style = Digits.copy(shadow = shadow), color = if (pearlsBest) Color(0xFFFFE680) else Color.White, fontWeight = FontWeight.Black, fontSize = 28.sp, maxLines = 1)
            }
        }
    }
}

/** Compteur de perles du tour (ramassées en plongée). */
@Composable
private fun PearlPill(text: String, desc: String) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier.clip(shape).background(Glass).border(1.dp, Color(0xCCFFFFFF), shape).padding(horizontal = 11.dp, vertical = 5.dp)
            .semantics { contentDescription = desc },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Canvas(Modifier.size(18.dp)) { pearl() }
        Spacer(Modifier.width(5.dp))
        Text(text, style = Digits, fontSize = 16.sp, maxLines = 1)
    }
}

/** Perle nacrée : rose pâle, reflet blanc. */
private fun DrawScope.pearl() {
    val u = size.minDimension; val c = Offset(u / 2f, u / 2f)
    drawCircle(Color(0xFFB0578F), u * 0.46f, c)
    drawCircle(PearlPink, u * 0.40f, c)
    drawCircle(Color(0xFFFFE9F6), u * 0.27f, Offset(u * 0.44f, u * 0.43f))
    drawCircle(Color.White, u * 0.10f, Offset(u * 0.36f, u * 0.33f))
}

/** Compteur d'étoiles de mer du tour, à côté du chrono. */
@Composable
private fun StarPill(text: String, desc: String) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier.clip(shape).background(Glass).border(1.dp, Color(0xCCFFFFFF), shape).padding(horizontal = 11.dp, vertical = 5.dp)
            .semantics { contentDescription = desc },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Canvas(Modifier.size(19.dp)) { starfish() }
        Spacer(Modifier.width(5.dp))
        Text(text, style = Digits, fontSize = 16.sp, maxLines = 1)
    }
}

/**
 * Mini-carte : le chenal vu de dessus (tracé précalculé une fois par taille), le départ, les étoiles de mer encore
 * sur l'eau, les bulles turbo et le bateau (flèche orientée). Redessinée à chaque image sans allocation.
 * Tournée d'un demi-tour pour que le bateau parte vers le haut.
 */
@Composable
private fun MiniMap(world: BoatWorld, pulse: MutableFloatState, modifier: Modifier) {
    val desc = stringResource(R.string.boat_minimap_desc)
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier.clip(shape).background(Color(0x8C0E4F6B)).border(1.dp, Color(0xB3FFFFFF), shape).semantics { contentDescription = desc }
            .drawWithCache {
                val n = BoatTrack.n
                var minX = 1e9f; var maxX = -1e9f; var minZ = 1e9f; var maxZ = -1e9f
                for (i in 0 until n) { val x = BoatTrack.px[i]; val z = BoatTrack.pz[i]; if (x < minX) minX = x; if (x > maxX) maxX = x; if (z < minZ) minZ = z; if (z > maxZ) maxZ = z }
                val pad = 11.dp.toPx()
                val k = minOf((size.width - 2 * pad) / (maxX - minX), (size.height - 2 * pad) / (maxZ - minZ))
                val ox = (size.width - (maxX - minX) * k) / 2f; val oy = (size.height - (maxZ - minZ) * k) / 2f
                fun mx(x: Float) = ox + (maxX - x) * k
                fun my(z: Float) = oy + (maxZ - z) * k
                val track = Path()
                var i = 0
                while (i < n) { if (i == 0) track.moveTo(mx(BoatTrack.px[0]), my(BoatTrack.pz[0])) else track.lineTo(mx(BoatTrack.px[i]), my(BoatTrack.pz[i])); i += 6 }
                track.close()
                val arrow = Path().apply {
                    val a = 7.dp.toPx()
                    moveTo(0f, -a); lineTo(a * 0.72f, a * 0.75f); lineTo(0f, a * 0.35f); lineTo(-a * 0.72f, a * 0.75f); close()
                }
                val chan = 7.dp.toPx(); val line = 2.dp.toPx()
                // départ : petit trait en travers du chenal
                val sx0 = mx(BoatTrack.px[0]); val sy0 = my(BoatTrack.pz[0])
                val gx = BoatTrack.tz[0] * 5.dp.toPx(); val gy = -BoatTrack.tx[0] * 5.dp.toPx()
                val pk = BoatPickups
                // barrières flottantes : un trait rouge en travers du chenal
                val bar = FloatArray(pk.barN * 4)
                for (b in 0 until pk.barN) {
                    val i = pk.barIdx[b]
                    bar[b * 4] = mx(BoatTrack.px[i] - BoatTrack.tz[i] * pk.barL0[b]); bar[b * 4 + 1] = my(BoatTrack.pz[i] + BoatTrack.tx[i] * pk.barL0[b])
                    bar[b * 4 + 2] = mx(BoatTrack.px[i] - BoatTrack.tz[i] * pk.barL1[b]); bar[b * 4 + 3] = my(BoatTrack.pz[i] + BoatTrack.tx[i] * pk.barL1[b])
                }
                val barW = 3.dp.toPx()
                onDrawBehind {
                    pulse.floatValue      // (relit à chaque image)
                    drawPath(track, Color(0x40FFFFFF), style = Stroke(chan, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    drawPath(track, Color(0xE6FFFFFF), style = Stroke(line, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    drawLine(Color(0xFF16232E), Offset(sx0 - gx, sy0 - gy), Offset(sx0 + gx, sy0 + gy), 3.dp.toPx(), StrokeCap.Round)
                    drawLine(Color.White, Offset(sx0 - gx * 0.5f, sy0 - gy * 0.5f), Offset(sx0 + gx * 0.5f, sy0 + gy * 0.5f), 1.4.dp.toPx(), StrokeCap.Round)
                    for (b in 0 until pk.barN) drawLine(Color(0xFFFF4A3D), Offset(bar[b * 4], bar[b * 4 + 1]), Offset(bar[b * 4 + 2], bar[b * 4 + 3]), barW, StrokeCap.Round)
                    val dot = 1.9.dp.toPx()
                    for (s in 0 until pk.starN) if (world.starOn[s]) drawCircle(Color(0xFFFFB627), dot, Offset(mx(pk.sx[s]), my(pk.sz[s])))
                    for (b in 0 until pk.bubN) if (world.bubWait[b] <= 0f) {
                        val c = Offset(mx(pk.bx[b]), my(pk.bz[b]))
                        drawCircle(Color(0xFF9FF3FF), 3.4.dp.toPx(), c)
                        drawCircle(Color.White, 3.4.dp.toPx(), c, style = Stroke(1.dp.toPx()))
                    }
                    translate(mx(world.x), my(world.z)) {
                        rotate(-world.yaw * 57.29578f, Offset.Zero) {
                            drawPath(arrow, Color(0xFFFF6B5C))
                            drawPath(arrow, Color.White, style = Stroke(1.4.dp.toPx(), join = StrokeJoin.Round))
                        }
                    }
                }
            }
    )
}

private val GAUGE_H = 22.dp
private val GAUGE_PAD_PORTRAIT = 30.dp
/** Portrait + manette : la jauge passe au-dessus des boutons et de la croix. */
private val GAUGE_PAD_PAD = 152.dp
/** Bas du bateau à l'écran (fraction de la hauteur, caméra de poursuite, sans décalage), avec une marge. */
private const val BOAT_BOTTOM = 0.79f
private val FREE_MIN_PORTRAIT = 420.dp

/** Jauge de turbo : trois paliers, chacun de sa couleur ; elle s'illumine pendant le turbo. */
@Composable
private fun ChargeGauge(charge: MutableFloatState, boost: MutableFloatState, modifier: Modifier) {
    Canvas(modifier.size(width = 204.dp, height = GAUGE_H)) {
        val c = charge.floatValue; val b = boost.floatValue
        val gap = 6.dp.toPx(); val w = (size.width - 2 * gap) / 3f; val h = 12.dp.toPx()
        val top = (size.height - h) / 2f
        val r = CornerRadius(h / 2f)
        val idle = if (c > 0.001f || b > 0.01f) 1f else 0.6f
        for (k in 0 until 3) {
            val x = k * (w + gap)
            val f = (c - k).coerceIn(0f, 1f)
            drawRoundRect(Color(0x66082A40), Offset(x, top), Size(w, h), r, alpha = idle)
            if (f > 0f) {
                if (f >= 1f) drawRoundRect(LevelColors[k], Offset(x - 3.dp.toPx(), top - 3.dp.toPx()), Size(w + 6.dp.toPx(), h + 6.dp.toPx()), CornerRadius(h / 2f + 3.dp.toPx()), alpha = 0.35f)
                drawRoundRect(LevelColors[k], Offset(x, top), Size(maxOf(w * f, h), h), r)
                drawRoundRect(Color.White, Offset(x + h * 0.3f, top + h * 0.2f), Size(maxOf(w * f - h * 0.6f, 0f), h * 0.22f), CornerRadius(h * 0.11f), alpha = 0.55f)
            }
            drawRoundRect(Color.White, Offset(x, top), Size(w, h), r, alpha = 0.85f * idle, style = Stroke(1.5.dp.toPx()))
        }
    }
}

/** Repères du début : deux chevrons qui battent, un par moitié d'écran. */
@Composable
private fun SideHints(pulse: MutableFloatState) {
    Canvas(Modifier.fillMaxSize()) {
        val t = pulse.floatValue
        val k = 0.5f + 0.5f * sin(t * 5f)
        val s = 26.dp.toPx(); val y = size.height * 0.80f
        val push = 8.dp.toPx() * k
        for (side in -1..1 step 2) {
            val cx = size.width / 2f + side * (size.width * 0.30f + push)
            val p = Path().apply {
                moveTo(cx - side * s * 0.4f, y - s); lineTo(cx + side * s * 0.5f, y); lineTo(cx - side * s * 0.4f, y + s)
            }
            drawPath(p, Color(0x66003050), style = Stroke(11.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(p, Color.White, alpha = 0.65f + 0.35f * k, style = Stroke(7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

private fun DrawScope.stopwatch(color: Color) {
    val u = size.minDimension
    val c = Offset(u * 0.5f, u * 0.57f); val r = u * 0.36f
    drawCircle(color, r, c, style = Stroke(u * 0.12f))
    drawLine(color, Offset(u * 0.5f, u * 0.02f), Offset(u * 0.5f, u * 0.2f), u * 0.12f, StrokeCap.Round)
    drawLine(color, Offset(u * 0.36f, u * 0.04f), Offset(u * 0.64f, u * 0.04f), u * 0.12f, StrokeCap.Round)
    drawLine(color, c, Offset(c.x + r * 0.45f, c.y - r * 0.5f), u * 0.11f, StrokeCap.Round)
}

/** Étoile de mer dorée : bras dodus (contour arrondi) et petites perles claires — distincte de l'étoile du record. */
private fun DrawScope.starfish() {
    val u = size.minDimension; val c = Offset(u / 2f, u * 0.53f)
    val p = Path()
    for (i in 0 until 10) {
        val a = -PI.toFloat() / 2f + i * PI.toFloat() / 5f
        val r = if (i % 2 == 0) u * 0.40f else u * 0.17f
        val x = c.x + cos(a) * r; val y = c.y + sin(a) * r
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    p.close()
    val gold = Color(0xFFFFA82E)
    drawPath(p, Color(0xFFB8640F), style = Stroke(u * 0.24f, join = StrokeJoin.Round))
    drawPath(p, gold, style = Stroke(u * 0.15f, join = StrokeJoin.Round))
    drawPath(p, gold)
    for (i in 0 until 5) {
        val a = -PI.toFloat() / 2f + i * 2f * PI.toFloat() / 5f
        drawCircle(Color(0xFFFFE7A8), u * 0.045f, Offset(c.x + cos(a) * u * 0.27f, c.y + sin(a) * u * 0.27f))
    }
    drawCircle(Color(0xFFFFE7A8), u * 0.06f, c)
}

private fun DrawScope.star(color: Color) {
    val u = size.minDimension; val c = Offset(u / 2f, u * 0.53f)
    val p = Path()
    for (i in 0 until 10) {
        val a = -PI.toFloat() / 2f + i * PI.toFloat() / 5f
        val r = if (i % 2 == 0) u * 0.52f else u * 0.24f
        val x = c.x + cos(a) * r; val y = c.y + sin(a) * r
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    p.close()
    drawPath(p, color)
    drawPath(p, color, style = Stroke(u * 0.08f, join = StrokeJoin.Round))
}

// ------------------------------------------------------------------ panneau de réglages PROVISOIRE
@Composable
private fun TuneButton(modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier.clickableNoRipple(onClick).semantics { contentDescription = BoatDemoText.OPEN }
            .padding(10.dp).size(40.dp).clip(shape).background(Glass).border(1.dp, Color(0xCCFFFFFF), shape),
        contentAlignment = Alignment.Center
    ) {
        // trois curseurs
        Canvas(Modifier.size(20.dp)) {
            val u = size.width
            val knobs = floatArrayOf(0.68f, 0.30f, 0.56f)
            for (i in 0 until 3) {
                val y = u * (0.2f + 0.3f * i)
                drawLine(Ink, Offset(u * 0.04f, y), Offset(u * 0.96f, y), u * 0.1f, StrokeCap.Round)
                drawCircle(Color.White, u * 0.15f, Offset(u * knobs[i], y))
                drawCircle(Ink, u * 0.15f, Offset(u * knobs[i], y), style = Stroke(u * 0.09f))
            }
        }
    }
}

@Composable
private fun TuningPanel(modifier: Modifier, info: String, onClose: () -> Unit, onRestart: () -> Unit) {
    // (compteur de révision : relit les valeurs après un préréglage ou un curseur)
    var rev by remember { mutableIntStateOf(0) }
    val white = Color.White
    val scroll = rememberScrollState()
    Column(
        modifier = modifier
            .background(Color(0xE60B2A40))
            .padding(start = 14.dp, end = 6.dp, top = 8.dp)
    ) {
        // en-tête fixe : titre, temps d'image, fermer
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 4.dp)) {
            Column(Modifier.weight(1f)) {
                Text(BoatDemoText.TITLE, color = white, fontFamily = BoatFont, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(info, color = Color(0xB3FFFFFF), fontFamily = BoatFont, fontSize = 11.sp, maxLines = 1)
            }
            Box(
                Modifier.clickableNoRipple(onClose).semantics { contentDescription = BoatDemoText.CLOSE }.padding(6.dp).size(34.dp)
                    .clip(CircleShape).background(Color(0x33FFFFFF)), contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.size(13.dp)) {
                    drawLine(white, Offset(0f, 0f), Offset(size.width, size.height), 2.5.dp.toPx(), StrokeCap.Round)
                    drawLine(white, Offset(size.width, 0f), Offset(0f, size.height), 2.5.dp.toPx(), StrokeCap.Round)
                }
            }
        }
        // tout le reste défile (petit écran, paysage) ; les curseurs ne réagissent qu'à un glissement horizontal,
        // un glissement vertical fait défiler le panneau
        Box(Modifier.fillMaxWidth().weight(1f)) {
            Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(end = 12.dp, bottom = 22.dp)) {
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val cur = rev.let { BoatTuning.preset }
                    for (i in BoatTuning.PRESET_NAMES.indices) Chip(BoatTuning.PRESET_NAMES[i], cur == i, Modifier.weight(1f)) { BoatTuning.apply(i); rev++ }
                }
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(BoatDemoText.AUTO, color = white, fontFamily = BoatFont, fontSize = 13.sp, maxLines = 1)
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = rev.let { BoatTuning.autopilot }, onCheckedChange = { BoatTuning.autopilot = it; rev++ },
                        colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF2EC4B6), checkedThumbColor = white)
                    )
                    Spacer(Modifier.weight(1f))
                    Chip(BoatDemoText.RESTART, false, Modifier.width(132.dp), onClick = onRestart)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.boat_minimap), color = white, fontFamily = BoatFont, fontSize = 13.sp, maxLines = 1)
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = com.goodbrainrot.app.Settings.boatMinimap.value, onCheckedChange = { com.goodbrainrot.app.Settings.setBoatMinimap(it) },
                        colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF2EC4B6), checkedThumbColor = white)
                    )
                }
                // commandes : manette (défaut), virage normal + double tape pour déraper, ou glisse seule (ancien mode)
                Text(stringResource(R.string.boat_controls), color = white, fontFamily = BoatFont, fontSize = 13.sp, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
                Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    val cur = com.goodbrainrot.app.Settings.boatScheme.intValue
                    val labels = intArrayOf(R.string.boat_controls_pad, R.string.boat_controls_turn, R.string.boat_controls_drift)
                    for (i in 0 until 3) Chip(stringResource(labels[i]), cur == i, Modifier.fillMaxWidth(), lines = 2) {
                        BoatTuning.scheme = i; com.goodbrainrot.app.Settings.setBoatScheme(i)
                    }
                }
                for (s in BoatTuning.SLIDERS) {
                    val v = rev.let { s.get() }
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(s.label, color = white, fontFamily = BoatFont, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(valueText(v, s), color = Color(0xFFFFE680), style = Digits, fontSize = 12.5.sp, maxLines = 1)
                    }
                    TestSlider(v, s.min, s.max) { s.set(it); if (s.handling) BoatTuning.preset = -1; rev++ }
                }
            }
            // barre de défilement + fondu en bas : on voit qu'il y a de la suite
            Canvas(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(4.dp)) {
                val max = scroll.maxValue
                if (max > 0 && max < Int.MAX_VALUE) {
                    val vh = size.height
                    val th = maxOf(vh * vh / (vh + max), 24.dp.toPx())
                    val y = (vh - th) * scroll.value / max
                    drawRoundRect(Color(0x26FFFFFF), Offset.Zero, size, CornerRadius(size.width / 2f))
                    drawRoundRect(Color(0xB3FFFFFF), Offset(0f, y), Size(size.width, th), CornerRadius(size.width / 2f))
                }
            }
            if (scroll.value < scroll.maxValue) Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(26.dp)
                    .background(Brush.verticalGradient(listOf(Color(0x000B2A40), Color(0xE60B2A40))))
            )
        }
    }
}

/**
 * Curseur du panneau de test : ne bouge qu'avec un glissement HORIZONTAL (ou un appui bref) ; un glissement
 * vertical commencé dessus fait défiler le panneau au lieu de changer la valeur.
 */
@Composable
private fun TestSlider(value: Float, min: Float, max: Float, onChange: (Float) -> Unit) {
    val cb = rememberUpdatedState(onChange)
    val frac = ((value - min) / (max - min)).coerceIn(0f, 1f)
    val padDp = 11.dp
    Canvas(
        Modifier.fillMaxWidth().height(34.dp)
            .pointerInput(min, max) {
                // geste maison : rien n'est consommé tant que le doigt n'a pas choisi une direction ; vertical
                // d'abord → on laisse faire le défilement du panneau ; horizontal d'abord → on règle la valeur
                val pad = padDp.toPx()
                fun at(x: Float) = min + ((x - pad) / (size.width - 2 * pad)).coerceIn(0f, 1f) * (max - min)
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val slop = viewConfiguration.touchSlop
                    var sliding = false
                    var tap = true
                    while (true) {
                        val e = awaitPointerEvent()
                        val c = e.changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) { if (tap && !c.isConsumed) cb.value(at(c.position.x)); break }
                        if (sliding) { c.consume(); cb.value(at(c.position.x)); continue }
                        if (c.isConsumed) break                      // le panneau défile
                        val dx = c.position.x - down.position.x; val dy = c.position.y - down.position.y
                        if (kotlin.math.abs(dy) > slop) break       // geste vertical : pas pour nous
                        if (kotlin.math.abs(dx) > slop) { sliding = true; tap = false; c.consume(); cb.value(at(c.position.x)) }
                    }
                }
            }
    ) {
        val pad = padDp.toPx(); val cy = size.height / 2f
        val x = pad + (size.width - 2 * pad) * frac
        val tw = 6.dp.toPx()
        drawLine(Color(0x40FFFFFF), Offset(pad, cy), Offset(size.width - pad, cy), tw, StrokeCap.Round)
        drawLine(Color(0xFF2EC4B6), Offset(pad, cy), Offset(x, cy), tw, StrokeCap.Round)
        drawCircle(Color(0x33000000), 11.dp.toPx(), Offset(x, cy + 1.dp.toPx()))
        drawCircle(Color.White, 10.dp.toPx(), Offset(x, cy))
    }
}

private fun valueText(v: Float, s: BoatTuning.Slider): String {
    val num = if (s.max >= 10f) String.format(Locale.FRANCE, "%.0f", v) else String.format(Locale.FRANCE, "%.2f", v)
    return if (s.unit.isEmpty()) num else "$num ${s.unit}"
}

@Composable
private fun Chip(text: String, selected: Boolean, modifier: Modifier, lines: Int = 1, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier.clip(shape).background(if (selected) Color(0xFF2EC4B6) else Color(0x29FFFFFF))
            .border(1.dp, if (selected) Color.White else Color(0x66FFFFFF), shape).clickableNoRipple(onClick).padding(vertical = 8.dp, horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Color.White, fontFamily = BoatFont, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = lines,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center, lineHeight = 15.sp)
    }
}

// ------------------------------------------------------------------ manette : la croix et les deux boutons
/**
 * Croix directionnelle (160 × 116 dp). Choix : la silhouette classique d'une croix de manette (c'est ce que l'enfant
 * et le parent reconnaissent), mais seuls les bras gauche et droit sont de vraies touches : grands (62 dp d'épaisseur),
 * en plastique blanc brillant, avec une grosse flèche. Les bras haut et bas sont des moignons courts, plus ternes et sans
 * flèche (rien n'invite à appuyer dessus) ; un doigt posé dessus dirige quand même du côté de la moitié touchée, et
 * toute la zone est « glissable » : le pouce roule d'une flèche à l'autre sans se lever.
 */
@Composable
private fun DPad(side: androidx.compose.runtime.MutableIntState, pulse: MutableFloatState, hint: Boolean, modifier: Modifier) {
    val desc = stringResource(R.string.boat_dpad_desc)
    Box(modifier.semantics { contentDescription = desc }.drawWithCache {
        val w = size.width; val h = size.height
        val cx = w / 2f; val cy = h / 2f
        val t = 62.dp.toPx(); val inset = 5.dp.toPx(); val rr = 18.dp.toPx(); val stubTop = 4.dp.toPx()
        val sock = 34.dp.toPx()
        // bras gauche / droit : coins arrondis seulement au bout ; moyeu = carré central + moignons haut / bas
        fun arm(left: Boolean) = Path().apply {
            val x0 = if (left) inset else cx + t / 2f - 1f; val x1 = if (left) cx - t / 2f + 1f else w - inset
            addRoundRect(androidx.compose.ui.geometry.RoundRect(x0, cy - t / 2f, x1, cy + t / 2f,
                topLeftCornerRadius = CornerRadius(if (left) rr else 0f), bottomLeftCornerRadius = CornerRadius(if (left) rr else 0f),
                topRightCornerRadius = CornerRadius(if (left) 0f else rr), bottomRightCornerRadius = CornerRadius(if (left) 0f else rr)))
        }
        val leftArm = arm(true); val rightArm = arm(false)
        val hub = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(cx - t / 2f, stubTop, cx + t / 2f, h - stubTop, CornerRadius(14.dp.toPx()))) }
        val whole = Path().apply { addPath(leftArm); addPath(rightArm); addPath(hub) }
        fun arrow(dir: Float) = Path().apply {
            val ax = cx + dir * (cx - t / 2f + inset) / 2f + dir * 2.dp.toPx()
            val hw = 13.dp.toPx(); val hh = 15.dp.toPx()
            moveTo(ax + dir * hw, cy); lineTo(ax - dir * hw * 0.85f, cy - hh); lineTo(ax - dir * hw * 0.85f, cy + hh); close()
        }
        val leftArrow = arrow(-1f); val rightArrow = arrow(1f)
        val body = Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFD3E2EE)), cy - t / 2f, cy + t / 2f)
        val bodyDown = Brush.verticalGradient(listOf(Color(0xFFD9E6F1), Color(0xFFB2C7D8)), cy - t / 2f, cy + t / 2f)
        val hubBrush = Brush.verticalGradient(listOf(Color(0xFFEEF3F8), Color(0xFFBFCFDD)), stubTop, h - stubTop)
        val dimple = Brush.radialGradient(listOf(Color(0xFFB9CBDA), Color(0xFFE9F0F6)), Offset(cx, cy - 2.dp.toPx()), 15.dp.toPx())
        val glow = Brush.radialGradient(listOf(Color(0xCCFFC23D), Color(0x00FFC23D)), Offset.Zero, 40.dp.toPx())
        val edge = Stroke(1.5.dp.toPx(), join = StrokeJoin.Round)
        val shadowDy = 5.dp.toPx(); val pressDy = 3.dp.toPx()
        val glossH = t * 0.30f
        onDrawBehind {
            val sd = side.intValue
            val k = if (hint) 0.5f + 0.5f * sin(pulse.floatValue * 6f) else 0f
            // socle de verre fumé
            drawRoundRect(Color(0x4D0B2A40), Offset.Zero, size, CornerRadius(sock))
            drawRoundRect(Color(0x66FFFFFF), Offset.Zero, size, CornerRadius(sock), style = Stroke(1.5.dp.toPx()))
            // ombre portée puis moyeu (moignons sans flèche, petit creux au centre)
            translate(0f, shadowDy) { drawPath(whole, Color(0x660A1E30)) }
            drawPath(hub, hubBrush)
            drawPath(hub, Color(0xFF8FA6BA), style = edge)
            drawCircle(dimple, 13.dp.toPx(), Offset(cx, cy))
            // bras gauche et droit : enfoncés de 3 dp quand on appuie, flèche orange lumineuse
            for (s in -1..1 step 2) {
                val down = sd == s
                val armP = if (s < 0) leftArm else rightArm
                val arrP = if (s < 0) leftArrow else rightArrow
                translate(0f, if (down) pressDy else 0f) {
                    drawPath(armP, if (down) bodyDown else body)
                    drawPath(armP, Color(0xFF8FA6BA), style = edge)
                    // reflet brillant en haut du bras
                    val gx0 = if (s < 0) inset + 8.dp.toPx() else cx + t / 2f
                    val gx1 = if (s < 0) cx - t / 2f else w - inset - 8.dp.toPx()
                    drawRoundRect(Color.White, Offset(gx0, cy - t / 2f + 4.dp.toPx()), Size(gx1 - gx0, glossH), CornerRadius(glossH / 2f), alpha = if (down) 0.25f else 0.7f)
                    if (down) {
                        val ac = Offset(cx + s * (cx - t / 2f + inset) / 2f, cy)
                        translate(ac.x, ac.y) { drawCircle(glow, 40.dp.toPx(), Offset.Zero) }
                    }
                    if (k > 0f && !down) {
                        val ac = Offset(cx + s * (cx - t / 2f + inset) / 2f, cy)
                        translate(ac.x, ac.y) { drawCircle(glow, 40.dp.toPx(), Offset.Zero, alpha = k) }
                    }
                    drawPath(arrP, Color(0x330A1E30), style = Stroke(7.dp.toPx(), join = StrokeJoin.Round))
                    drawPath(arrP, if (down) Color(0xFFFF8A00) else Ink)
                    drawPath(arrP, if (down) Color(0xFFFF8A00) else Ink, style = Stroke(3.dp.toPx(), join = StrokeJoin.Round))
                }
            }
        }
    })
}

/**
 * Bouton rond « bonbon » (Glisser ou Plonger) : ombre portée, dôme en dégradé, reflet, icône blanche cernée, libellé
 * dessous. Appuyé : le dôme s'enfonce de 4 dp. Glisser : couronne de charge du turbo aux couleurs des paliers.
 * Plonger : se recharge en camembert après une plongée ; palpite quand une barrière barre la route.
 */
@Composable
private fun ActionButton(
    kind: Int, label: String, desc: String, d: androidx.compose.ui.unit.Dp, held: androidx.compose.runtime.State<Boolean>,
    charge: MutableFloatState, ready: MutableFloatState, pulse: MutableFloatState, call: Boolean, modifier: Modifier
) {
    Column(modifier.width(d + LABEL_EXTRA * 2), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(d).semantics { contentDescription = desc }.drawWithCache {
            val u = size.minDimension; val c = Offset(size.width / 2f, size.height / 2f)
            val r = u / 2f - 5.dp.toPx()
            val base = if (kind == DRIFT) DriftCol else DiveCol
            val dark = if (kind == DRIFT) DriftDark else DiveDark
            val light = if (kind == DRIFT) Color(0xFFFFB27A) else Color(0xFF8CC2FF)
            val dome = Brush.radialGradient(listOf(light, base, dark), Offset(c.x - r * 0.25f, c.y - r * 0.45f), r * 1.55f)
            val domeDown = Brush.radialGradient(listOf(base, dark, dark), Offset(c.x - r * 0.2f, c.y - r * 0.3f), r * 1.5f)
            val icon = if (kind == DRIFT) driftPath(c, r) else divePath(c, r)
            val outline = Stroke(r * 0.26f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val stroke = Stroke(r * 0.14f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val ringW = 4.dp.toPx(); val ringR = r + 2.5.dp.toPx()
            val arcTL = Offset(c.x - ringR, c.y - ringR); val arcSz = Size(ringR * 2f, ringR * 2f)
            val callGlow = Brush.radialGradient(listOf(Color(0x0000E5FF), Color(0x9900E5FF), Color(0x0000E5FF)), c, r * 1.25f)
            onDrawBehind {
                val down = held.value
                val dy = if (down) 4.dp.toPx() else 0f
                val rd = ready.floatValue
                val notReady = kind == DIVE && rd < 1f
                // appel : une barrière arrive et le bouton est prêt → halo cyan qui respire
                if (kind == DIVE && call && !notReady) {
                    val k = 0.5f + 0.5f * sin(pulse.floatValue * 7f)
                    drawCircle(callGlow, r * 1.25f, c, alpha = 0.5f + 0.5f * k)
                }
                drawCircle(Color(0x770A1E30), r, Offset(c.x, c.y + (if (down) 1.5.dp.toPx() else 5.dp.toPx())))
                translate(0f, dy) {
                    drawCircle(if (down) domeDown else dome, r, c)
                    drawCircle(dark, r, c, style = Stroke(2.dp.toPx()))
                    // reflet en croissant en haut
                    drawOval(Color.White, Offset(c.x - r * 0.55f, c.y - r * 0.86f), Size(r * 1.1f, r * 0.55f), alpha = if (down) 0.18f else 0.42f)
                    drawPath(icon, Color(0x8C0A1E30), style = outline)
                    drawPath(icon, Color.White, style = stroke)
                    if (notReady) {
                        // camembert de recharge : la part qui manque est voilée
                        drawArc(Color(0xA60A1E30), -90f + 360f * rd, 360f * (1f - rd), true, Offset(c.x - r, c.y - r), Size(r * 2f, r * 2f))
                    }
                }
                // Glisser : couronne de charge (trois arcs, un par palier) pendant la glissade
                if (kind == DRIFT) {
                    val ch = charge.floatValue
                    if (ch > 0.001f || down) for (k in 0 until 3) {
                        val f = (ch - k).coerceIn(0f, 1f)
                        val a0 = -90f + k * 120f + 4f
                        drawArc(Color(0x590A1E30), a0, 112f, false, arcTL, arcSz, style = Stroke(ringW, cap = StrokeCap.Round))
                        if (f > 0f) drawArc(LevelColors[k], a0, 112f * f, false, arcTL, arcSz, style = Stroke(ringW, cap = StrokeCap.Round))
                    }
                }
            }
        })
        Text(
            label, color = Color.White, maxLines = 1, softWrap = false, fontSize = 14.sp,
            style = TextStyle(fontFamily = BoatFont, fontWeight = FontWeight.Black, shadow = Shadow(Color(0xCC00253D), Offset(0f, 2f), 6f)),
            modifier = Modifier.height(LABEL_H).padding(top = 2.dp)
        )
    }
}

/** Icône Glisser : une trajectoire qui part tout droit puis vire franchement (flèche), et la gerbe qui gicle dehors. */
private fun driftPath(c: Offset, r: Float): Path = Path().apply {
    val sx = c.x - r * 0.30f; val sy = c.y + r * 0.58f
    val ex = c.x + r * 0.48f; val ey = c.y - r * 0.30f
    moveTo(sx, sy); quadraticBezierTo(c.x - r * 0.34f, c.y - r * 0.34f, ex, ey)
    // pointe : la tangente d'arrivée va vers la droite, un peu vers le haut
    moveTo(ex - r * 0.30f, ey - r * 0.22f); lineTo(ex, ey); lineTo(ex - r * 0.22f, ey + r * 0.26f)
    // gerbe : trois traits qui giclent vers la gauche
    moveTo(c.x - r * 0.52f, c.y + r * 0.06f); lineTo(c.x - r * 0.74f, c.y - r * 0.04f)
    moveTo(c.x - r * 0.48f, c.y + r * 0.30f); lineTo(c.x - r * 0.72f, c.y + r * 0.30f)
    moveTo(c.x - r * 0.52f, c.y - r * 0.18f); lineTo(c.x - r * 0.68f, c.y - r * 0.34f)
}

/** Icône Plonger : une vague, et une flèche qui plonge dessous (le même dessin que les panneaux bleus des barrières). */
private fun divePath(c: Offset, r: Float): Path = Path().apply {
    val y = c.y - r * 0.36f; val x0 = c.x - r * 0.58f; val q = r * 0.29f
    moveTo(x0, y)
    quadraticBezierTo(x0 + q * 0.5f, y - q * 0.55f, x0 + q, y); quadraticBezierTo(x0 + q * 1.5f, y + q * 0.55f, x0 + q * 2f, y)
    quadraticBezierTo(x0 + q * 2.5f, y - q * 0.55f, x0 + q * 3f, y); quadraticBezierTo(x0 + q * 3.5f, y + q * 0.55f, x0 + q * 4f, y)
    moveTo(c.x, c.y - r * 0.08f); lineTo(c.x, c.y + r * 0.58f)
    moveTo(c.x - r * 0.28f, c.y + r * 0.30f); lineTo(c.x, c.y + r * 0.58f); lineTo(c.x + r * 0.28f, c.y + r * 0.30f)
}
