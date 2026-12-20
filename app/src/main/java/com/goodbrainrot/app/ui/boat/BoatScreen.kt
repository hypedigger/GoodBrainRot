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
// « Turbo Glisse » (démo) — l'écran : la vue OpenGL, les deux moitiés tactiles (gauche / droite),
// un affichage sans mots (chrono, meilleur tour, jauge de turbo) et le panneau de réglages PROVISOIRE.
// ===========================================================================

private val BoatFont = FontFamily(
    Font(R.font.rubik_medium, FontWeight.Medium), Font(R.font.rubik_bold, FontWeight.Bold), Font(R.font.rubik_black, FontWeight.Black)
)
private val Ink = Color(0xFF0F3550)
private val Glass = Brush.verticalGradient(listOf(Color(0xD9FFFFFF), Color(0xA6FFFFFF)))
private val LevelColors = arrayOf(Color(0xFF8CFF59), Color(0xFFFFD62E), Color(0xFFFF5CCC))
private val Digits = TextStyle(fontFamily = BoatFont, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum", color = Ink)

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

    // la vue GL et les sons suivent le cycle de vie : rien ne tourne en arrière-plan
    DisposableEffect(glView) {
        BoatSound.start(context)
        onDispose { glView.onPause(); BoatSound.stop(); world.input = 0; world.inputDrift = false }
    }
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, glView) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            when (e) {
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> { glView.onPause(); BoatSound.stop(); world.input = 0; world.inputDrift = false }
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
    var timeText by remember { mutableStateOf(lapText(0f, false)) }
    var bestText by remember { mutableStateOf("") }
    var popText by remember { mutableStateOf("") }
    var popBest by remember { mutableStateOf(false) }
    var popUntil by remember { mutableFloatStateOf(0f) }
    var popShown by remember { mutableStateOf(false) }
    var hint by remember { mutableStateOf(true) }
    val starTotal = BoatPickups.starN
    var starText by remember { mutableStateOf("0/$starTotal") }
    var starCount by remember { mutableIntStateOf(0) }
    var popStars by remember { mutableStateOf("") }
    var popStarsBest by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf("") }
    LaunchedEffect(world) {
        var token = world.lapToken; var tenth = -1; var t0 = 0L; var infoAt = 0f; var st = -1
        while (true) {
            val now = withFrameNanos { it }
            if (t0 == 0L) t0 = now
            val t = (now - t0) / 1e9f
            charge.floatValue = world.charge; boost.floatValue = world.boost; pulse.floatValue = t
            val tn = (world.lapTime * 10f).toInt()
            if (tn != tenth) { tenth = tn; timeText = lapText(world.lapTime, false) }
            if (world.stars != st) { st = world.stars; starCount = st; starText = "$st/$starTotal" }
            if (world.lapToken != token) {
                token = world.lapToken
                popText = lapText(world.lastLap, true); popBest = world.lastWasBest; popUntil = t + 2.6f
                popStars = "${world.lastStars}/$starTotal"; popStarsBest = world.lastStarsBest
                bestText = if (world.bestLap > 0f) lapText(world.bestLap, true) else ""
            }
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
        // touchers commencés sur le panneau de test : pour lui seul (défilement, curseurs), jamais pour la barre.
        // (Le panneau ne « mange » plus les touchers lui-même : consommer la fin d'un geste bloquait son défilement.)
        val panelX = if (panel && landscape) freeW else Float.MAX_VALUE
        val panelY = if (panel && !landscape) with(density) { (maxHeight - panelH).toPx() } else Float.MAX_VALUE
        // le bateau reste au milieu de la zone libre quand le panneau est ouvert. En portrait, il remonte assez pour
        // que la jauge de turbo, posée au bas de la zone libre, passe sous sa coque au lieu de la couvrir
        // (sans panneau, la caméra de poursuite garde le bas du bateau vers [BOAT_BOTTOM] de la hauteur de l'écran).
        val gaugeTop = GAUGE_PAD_PORTRAIT + GAUGE_H + 10.dp
        SideEffect {
            renderer.shiftX = -(freeEnd / maxWidth)
            renderer.shiftY = if (freeBottom > 0.dp) maxOf(
                (freeBottom / maxHeight) * 1.2f,
                2f * ((freeBottom - maxHeight * (1f - BOAT_BOTTOM) + gaugeTop) / maxHeight)
            ) else 0f
        }

        Box(
            modifier = Modifier.fillMaxSize().pointerInput(freeW, panelX, panelY) {
                // moitié gauche / moitié droite de la zone libre ; le dernier doigt posé commande.
                // Double tape : un nouvel appui sur un côté moins de [BoatTuning.dtapWin] après le dernier lever de doigt
                // de ce même côté (qu'il ait été bref ou un long virage) — ce doigt-là demande la glissade.
                awaitPointerEventScope {
                    val ids = LongArray(10); val sides = IntArray(10); val drifts = BooleanArray(10); var n = 0
                    val lastUp = LongArray(2) { Long.MIN_VALUE / 2 }      // [0] gauche, [1] droite (ms, horloge des évènements)
                    while (true) {
                        val e = awaitPointerEvent()
                        val now = if (e.changes.isEmpty()) android.os.SystemClock.uptimeMillis() else e.changes[0].uptimeMillis
                        // (doigts levés, ou disparus sans « lever » : retour d'arrière-plan, geste système)
                        var k = 0
                        while (k < n) {
                            val id = ids[k]
                            val still = e.changes.any { it.id.value == id && it.pressed }
                            if (!still) {
                                lastUp[if (sides[k] < 0) 0 else 1] = now
                                for (j in k until n - 1) { ids[j] = ids[j + 1]; sides[j] = sides[j + 1]; drifts[j] = drifts[j + 1] }; n--
                            } else k++
                        }
                        for (c in e.changes) {
                            if (c.changedToDown() && !c.isConsumed && n < 10 && c.position.x < panelX && c.position.y < panelY) {
                                val side = if (c.position.x < freeW / 2f) -1 else 1
                                ids[n] = c.id.value; sides[n] = side
                                drifts[n] = c.uptimeMillis - lastUp[if (side < 0) 0 else 1] <= (BoatTuning.dtapWin * 1000f).toLong()
                                n++
                            }
                        }
                        world.inputDrift = n > 0 && drifts[n - 1]
                        world.input = if (n == 0) 0 else sides[n - 1]
                    }
                }
            }
        ) {
            AndroidView(factory = { glView.also { it.onResume() } }, modifier = Modifier.fillMaxSize())

            // --- zone de jeu libre : jauge, repères du début, temps du tour bouclé
            Box(modifier = Modifier.fillMaxSize().padding(end = freeEnd, bottom = freeBottom)) {
                if (hint) SideHints(pulse)
                ChargeGauge(charge, boost, Modifier.align(Alignment.BottomCenter).padding(bottom = if (landscape) 14.dp else GAUGE_PAD_PORTRAIT))
                if (minimap) MiniMap(world, pulse, Modifier.align(Alignment.TopEnd).padding(top = 64.dp, end = 10.dp).size(if (landscape) 100.dp else 112.dp))
                AnimatedVisibility(
                    visible = popShown, enter = fadeIn() + scaleIn(initialScale = 0.6f), exit = fadeOut(),
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = if (landscape) 62.dp else 200.dp)
                ) { LapPop(popText, popBest, popStars, popStarsBest) }
                val starDesc = stringResource(R.string.boat_starfish_count, starCount, starTotal)
                if (landscape) Row(Modifier.align(Alignment.TopCenter).padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    TimePill(timeText, bestText, Modifier)
                    Spacer(Modifier.width(8.dp))
                    StarPill(starText, starDesc)
                } else Column(Modifier.align(Alignment.TopCenter).padding(top = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    TimePill(timeText, bestText, Modifier)
                    Spacer(Modifier.height(6.dp))
                    StarPill(starText, starDesc)
                }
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
private fun LapPop(text: String, best: Boolean, stars: String, starsBest: Boolean) {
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
        }
    }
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
                onDrawBehind {
                    pulse.floatValue      // (relit à chaque image)
                    drawPath(track, Color(0x40FFFFFF), style = Stroke(chan, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    drawPath(track, Color(0xE6FFFFFF), style = Stroke(line, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    drawLine(Color(0xFF16232E), Offset(sx0 - gx, sy0 - gy), Offset(sx0 + gx, sy0 + gy), 3.dp.toPx(), StrokeCap.Round)
                    drawLine(Color.White, Offset(sx0 - gx * 0.5f, sy0 - gy * 0.5f), Offset(sx0 + gx * 0.5f, sy0 + gy * 0.5f), 1.4.dp.toPx(), StrokeCap.Round)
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
                // commandes : glisse seule (ancien mode) ou virage normal + double tape pour déraper (défaut)
                Text(stringResource(R.string.boat_controls), color = white, fontFamily = BoatFont, fontSize = 13.sp, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
                // (même hauteur pour les deux choix, même si un libellé passe sur deux lignes)
                Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min).padding(top = 4.dp, bottom = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val driftOnly = com.goodbrainrot.app.Settings.boatDriftOnly.value
                    Chip(stringResource(R.string.boat_controls_turn), !driftOnly, Modifier.weight(1f).fillMaxHeight(), lines = 2) {
                        BoatTuning.driftOnly = false; com.goodbrainrot.app.Settings.setBoatDriftOnly(false)
                    }
                    Chip(stringResource(R.string.boat_controls_drift), driftOnly, Modifier.weight(1f).fillMaxHeight(), lines = 2) {
                        BoatTuning.driftOnly = true; com.goodbrainrot.app.Settings.setBoatDriftOnly(true)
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
