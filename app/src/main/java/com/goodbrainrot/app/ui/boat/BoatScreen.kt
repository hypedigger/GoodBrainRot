package com.goodbrainrot.app.ui.boat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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

    // la vue GL et les sons suivent le cycle de vie : rien ne tourne en arrière-plan
    DisposableEffect(glView) {
        BoatSound.start()
        onDispose { glView.onPause(); BoatSound.stop(); world.input = 0 }
    }
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, glView) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            when (e) {
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> { glView.onPause(); BoatSound.stop(); world.input = 0 }
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> { glView.onResume(); BoatSound.start() }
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
    var info by remember { mutableStateOf("") }
    LaunchedEffect(world) {
        var token = world.lapToken; var tenth = -1; var t0 = 0L; var infoAt = 0f
        while (true) {
            val now = withFrameNanos { it }
            if (t0 == 0L) t0 = now
            val t = (now - t0) / 1e9f
            charge.floatValue = world.charge; boost.floatValue = world.boost; pulse.floatValue = t
            val tn = (world.lapTime * 10f).toInt()
            if (tn != tenth) { tenth = tn; timeText = lapText(world.lapTime, false) }
            if (world.lapToken != token) {
                token = world.lapToken
                popText = lapText(world.lastLap, true); popBest = world.lastWasBest; popUntil = t + 2.6f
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
        val panelH = maxHeight * 0.44f
        val freeEnd = if (panel && landscape) panelW else 0.dp
        val freeBottom = if (panel && !landscape) panelH else 0.dp
        val density = LocalDensity.current
        val freeW = with(density) { (maxWidth - freeEnd).toPx() }
        // le bateau reste au milieu de la zone libre quand le panneau est ouvert
        SideEffect {
            renderer.shiftX = -(freeEnd / maxWidth)
            renderer.shiftY = (freeBottom / maxHeight) * 1.2f
        }

        Box(
            modifier = Modifier.fillMaxSize().pointerInput(freeW) {
                // moitié gauche / moitié droite de la zone libre ; le dernier doigt posé commande
                awaitPointerEventScope {
                    val ids = LongArray(10); val sides = IntArray(10); var n = 0
                    while (true) {
                        val e = awaitPointerEvent()
                        // (doigts disparus sans « lever » : retour d'arrière-plan, geste système)
                        var k = 0
                        while (k < n) {
                            val id = ids[k]
                            val still = e.changes.any { it.id.value == id && it.pressed }
                            if (!still) { for (j in k until n - 1) { ids[j] = ids[j + 1]; sides[j] = sides[j + 1] }; n-- } else k++
                        }
                        for (c in e.changes) {
                            if (c.changedToDown() && !c.isConsumed && n < 10) {
                                ids[n] = c.id.value; sides[n] = if (c.position.x < freeW / 2f) -1 else 1; n++
                            }
                        }
                        world.input = if (n == 0) 0 else sides[n - 1]
                    }
                }
            }
        ) {
            AndroidView(factory = { glView.also { it.onResume() } }, modifier = Modifier.fillMaxSize())

            // --- zone de jeu libre : jauge, repères du début, temps du tour bouclé
            Box(modifier = Modifier.fillMaxSize().padding(end = freeEnd, bottom = freeBottom)) {
                if (hint) SideHints(pulse)
                ChargeGauge(charge, boost, Modifier.align(Alignment.BottomCenter).padding(bottom = if (landscape) 14.dp else 30.dp))
                AnimatedVisibility(
                    visible = popShown, enter = fadeIn() + scaleIn(initialScale = 0.6f), exit = fadeOut(),
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = if (landscape) 62.dp else 96.dp)
                ) { LapPop(popText, popBest) }
                TimePill(timeText, bestText, Modifier.align(Alignment.TopCenter).padding(top = 12.dp))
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
private fun LapPop(text: String, best: Boolean) {
    val shadow = Shadow(Color(0x99003050), Offset(0f, 3f), 10f)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(34.dp)) { if (best) star(Color(0xFFFFD62E)) else stopwatch(Color.White) }
        Spacer(Modifier.width(8.dp))
        Text(text, style = Digits.copy(shadow = shadow), color = if (best) Color(0xFFFFE680) else Color.White, fontWeight = FontWeight.Black, fontSize = 40.sp, maxLines = 1)
    }
}

/** Jauge de turbo : trois paliers, chacun de sa couleur ; elle s'illumine pendant le turbo. */
@Composable
private fun ChargeGauge(charge: MutableFloatState, boost: MutableFloatState, modifier: Modifier) {
    Canvas(modifier.size(width = 204.dp, height = 22.dp)) {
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
    Column(
        modifier = modifier
            .background(Color(0xE60B2A40))
            // le panneau garde ses touchers : on ne barre pas en réglant
            .pointerInput(Unit) { awaitPointerEventScope { while (true) { awaitPointerEvent().changes.forEach { it.consume() } } } }
            .padding(start = 14.dp, end = 10.dp, top = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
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
        Row(Modifier.fillMaxWidth().padding(top = 4.dp, end = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val cur = rev.let { BoatTuning.preset }
            for (i in BoatTuning.PRESET_NAMES.indices) Chip(BoatTuning.PRESET_NAMES[i], cur == i, Modifier.weight(1f)) { BoatTuning.apply(i); rev++ }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(BoatDemoText.AUTO, color = white, fontFamily = BoatFont, fontSize = 13.sp, maxLines = 1)
            Spacer(Modifier.width(8.dp))
            Switch(
                checked = rev.let { BoatTuning.autopilot }, onCheckedChange = { BoatTuning.autopilot = it; rev++ },
                colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF2EC4B6), checkedThumbColor = white)
            )
            Spacer(Modifier.weight(1f))
            Chip(BoatDemoText.RESTART, false, Modifier.width(132.dp), onRestart)
        }
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(end = 4.dp, bottom = 10.dp)) {
            for (s in BoatTuning.SLIDERS) {
                val v = rev.let { s.get() }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(s.label, color = white, fontFamily = BoatFont, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(valueText(v, s), color = Color(0xFFFFE680), style = Digits, fontSize = 12.5.sp, maxLines = 1)
                }
                Slider(
                    value = v, onValueChange = { s.set(it); if (s.handling) BoatTuning.preset = -1; rev++ }, valueRange = s.min..s.max,
                    modifier = Modifier.fillMaxWidth().height(30.dp),
                    colors = SliderDefaults.colors(thumbColor = white, activeTrackColor = Color(0xFF2EC4B6), inactiveTrackColor = Color(0x40FFFFFF))
                )
            }
        }
    }
}

private fun valueText(v: Float, s: BoatTuning.Slider): String {
    val num = if (s.max >= 10f) String.format(Locale.FRANCE, "%.0f", v) else String.format(Locale.FRANCE, "%.2f", v)
    return if (s.unit.isEmpty()) num else "$num ${s.unit}"
}

@Composable
private fun Chip(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier.clip(shape).background(if (selected) Color(0xFF2EC4B6) else Color(0x29FFFFFF))
            .border(1.dp, if (selected) Color.White else Color(0x66FFFFFF), shape).clickableNoRipple(onClick).padding(vertical = 8.dp, horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Color.White, fontFamily = BoatFont, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
    }
}
