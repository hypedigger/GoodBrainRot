package com.goodbrainrot.app.ui.party

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.MenuSfx
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.ui.MenuCard
import com.goodbrainrot.app.ui.MenuEntry
import com.goodbrainrot.app.ui.PaperTitle
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.menuTileLabel
import com.goodbrainrot.app.ui.menuTileScale
import com.goodbrainrot.app.ui.unbleed
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

private const val LAND = 0.75f; private const val BURST = 2.1f; private const val FLY = 5.6f; private const val DOCK = 6.4f; private const val END = 7.1f
private val Papers = listOf(Color(0xFFFF6B8B), Color(0xFFFFA24A), Color(0xFFFFD23F), Color(0xFF5ED3A0), Color(0xFF58B4FF), Color(0xFFB486FF))
private val Paper = Color(0xFFFFFDF6)

private fun ease(a: Float, b: Float, t: Float): Float { val k = ((t - a) / (b - a)).coerceIn(0f, 1f); return k * k * (3f - 2f * k) }
private fun mix(a: Float, b: Float, k: Float) = a + (b - a) * k
/** 0 → 1 avec un dépassement, puis se pose. */
private fun spring(t: Float) = if (t <= 0f) 0f else 1f - exp(-5.5f * t) * cos(11f * t)

/**
 * Le matin de l'anniversaire : un cadeau tombe au milieu de l'accueil, s'agite, éclate ; la tuile du gâteau en jaillit, en
 * grand, puis va prendre sa place parmi les autres. [slot] : cette place, dans la fenêtre. [onDock] : la tuile est posée.
 * Un doigt (une fois le cadeau posé) abrège.
 */
@Composable
internal fun PartyReveal(entry: MenuEntry, slot: () -> Rect?, onDock: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current; val density = LocalDensity.current
    val dock by rememberUpdatedState(onDock); val done by rememberUpdatedState(onDone)
    val time = remember { mutableFloatStateOf(-0.45f) }; var hurry by remember { mutableStateOf(false) }; var origin by remember { mutableStateOf(Offset.Zero) }
    var open by remember { mutableStateOf(false) }; var docked by remember { mutableStateOf(false) }
    val line = stringResource(R.string.mascot_say_party_day)
    LaunchedEffect(Unit) {
        var last = withFrameNanos { it }; var t = -0.45f; var knocks = 0; var hit = false
        while (t < END) {
            val now = withFrameNanos { it }; t += ((now - last) / 1e9f).coerceAtMost(0.05f); last = now
            if (hurry) { hurry = false; if (t < BURST) t = BURST else if (t in BURST + 0.6f..FLY) t = FLY }
            if (!hit && t >= LAND * 0.55f) { hit = true; Sfx.play("vv_land", 0.8f, 0.8f); Haptics.tap(context) }
            if (t < BURST && knocks < 4 && t >= LAND + 0.25f + knocks * 0.27f) { SoundEngine.playBubblePopRising(2 + knocks * 3); Haptics.tap(context); knocks++ }
            if (!open && t >= BURST) { open = true; SoundEngine.playFanfare(); MenuSfx.tap("home"); Haptics.success(context); Tts.speak(line) }
            if (!docked && t >= DOCK) { docked = true; SoundEngine.playMagic(); Haptics.tap(context); dock() }
            time.floatValue = t
        }
        done()
    }
    BoxWithConstraints(
        Modifier.bleed().fillMaxSize().onGloballyPositioned { origin = it.boundsInRoot().topLeft }
            .pointerInput(Unit) { detectTapGestures { if (time.floatValue > LAND) hurry = true } }
    ) {
        val land = maxWidth > maxHeight; val side = minOf(maxWidth, maxHeight)
        val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat(); val u = min(w, h) / 400f
        val cx = w / 2f; val cy = h * (if (land) 0.60f else 0.52f)
        Canvas(Modifier.fillMaxSize()) {
            val t = time.floatValue; val veil = ease(-0.45f, 0f, t) * (1f - ease(FLY + 0.2f, END, t))
            drawRect(Color(0xFF2B1B52), alpha = 0.62f * veil)
            val glow = ease(BURST - 0.05f, BURST + 0.35f, t) * (1f - ease(FLY, FLY + 0.4f, t))
            if (glow > 0f) rays(Offset(cx, cy - 20f * u), min(w, h) * 0.75f * glow, t, glow)
            if (t < BURST + 0.9f) gift(cx, cy, u, t, h)
            if (t > BURST) confetti(cx, cy, u, t - BURST, 1f - ease(FLY + 0.3f, END, t))
            if (t > DOCK) slot()?.let { s -> sparkles(s.center - origin, s.width, (t - DOCK) / (END - DOCK)) }
        }
        val place = slot()
        if (open && !docked && place != null) {
            // la vraie tuile, dessinée en grand puis réduite : elle se pose exactement sur sa place. Elle tourne comme une
            // image toute faite : si le téléphone redessinait les lettres à chaque angle, il finirait par les abîmer
            val tw = with(density) { place.width.toDp() }; val th = with(density) { place.height.toDp() }
            val big = with(density) { (side * (if (land) 0.46f else 0.52f)).toPx() } / place.width
            CompositionLocalProvider(LocalDensity provides Density(density.density * big, density.fontScale)) { Box(Modifier.requiredSize(tw + 32.dp, th + 32.dp).graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
                val t = time.floatValue; val k = ease(FLY, DOCK, t); val out = spring((t - BURST) * 1.1f)
                val x = mix(cx, place.center.x - origin.x, k); val rise = mix(cy + 40f * u, cy - 14f * u, ease(BURST, BURST + 0.4f, t)) + sin((t - BURST) * 2.4f) * 5f * u * (1f - k)
                translationX = x - size.width / 2f; translationY = mix(rise, place.center.y - origin.y, k) - sin(k * PI.toFloat()) * 60f * u - size.height / 2f
                val s = mix(out, 1f / big, k); scaleX = s; scaleY = s; rotationZ = (sin((t - BURST) * 3.1f) * 4f + (1f - out) * 40f) * (1f - k)
            }, contentAlignment = Alignment.Center) {
                val scale = menuTileScale(th)
                MenuCard(entry, Color.White, Modifier.size(tw, th), iconSize = 84.dp * scale, labelSize = menuTileLabel(scale), index = 0) { hurry = true }
            } }
        }
        if (open) Box(Modifier.fillMaxSize().unbleed()) {
            val name = stringResource(R.string.party_title)
            PaperTitle(name, Modifier.align(Alignment.TopCenter).padding(top = if (land) 8.dp else 96.dp).padding(horizontal = 14.dp).widthIn(max = 620.dp).fillMaxWidth().height(if (land) 62.dp else 84.dp).graphicsLayer {
                val t = time.floatValue; val s = spring(t - BURST - 0.15f); scaleX = s; scaleY = s; alpha = (1f - ease(FLY, FLY + 0.35f, t)) * ease(BURST + 0.1f, BURST + 0.3f, t)
            })
        }
    }
}

/** Le cadeau de papier : il tombe, rebondit, tremble de plus en plus fort, puis son couvercle s'envole. */
private fun DrawScope.gift(cx: Float, cy: Float, u: Float, t: Float, h: Float) {
    if (t < 0f) return
    val hit = LAND * 0.55f; val floor = cy + 62f * u
    val fall = if (t < hit) (t / hit).let { it * it } else 1f
    val hop = if (t in hit..LAND) sin((t - hit) / (LAND - hit) * PI.toFloat()) * 34f * u else 0f
    val shake = ease(LAND + 0.2f, BURST, t); val beat = if (t in LAND + 0.2f..BURST) sin((t - LAND) * 23f) else 0f
    val open = (t - BURST).coerceAtLeast(0f); val fade = 1f - ease(0.35f, 0.9f, open)
    if (fade <= 0f) return
    val foot = mix(-120f * u, floor, fall) - hop - abs(beat) * 12f * u * shake
    val flat = if (t > hit) exp(-(t - hit) * 7f) * cos((t - hit) * 26f) * 0.16f else 0f
    val puff = 1f + 0.10f * shake * abs(beat) + 0.25f * ease(0f, 0.2f, open)
    drawOval(Color(0x40180C30), Offset(cx - 62f * u, floor - 7f * u), Size(124f * u, 16f * u), alpha = fall * fade)
    withTransform({ translate(cx, foot); rotate(beat * 7f * shake, Offset.Zero); scale(puff * (1f + flat), puff * (1f - flat), Offset.Zero) }) {
        val pink = Papers[0]; val gold = Papers[2]
        fun card(x: Float, y: Float, w: Float, h0: Float, c: Color, r: Float) {
            drawRoundRect(Paper, Offset(x - 4f * u, y - 4f * u), Size(w + 8f * u, h0 + 8f * u), CornerRadius(r + 4f * u), alpha = fade)
            drawRoundRect(Brush.verticalGradient(listOf(lerp(c, Color.White, 0.20f), c), y, y + h0), Offset(x, y), Size(w, h0), CornerRadius(r), alpha = fade)
        }
        card(-52f * u, -80f * u, 104f * u, 80f * u, pink, 10f * u)
        drawRect(gold, Offset(-10f * u, -80f * u), Size(20f * u, 80f * u), alpha = fade)
        for (i in 0..5) drawCircle(Color.White, 5f * u, Offset((if (i % 2 == 0) -1f else 1f) * (24f + 9f * (i / 2 % 2)) * u, (-64f + 24f * (i / 2)) * u), alpha = 0.75f * fade)
        // le couvercle et son nœud
        withTransform({ translate(70f * u * open, -330f * u * open + 300f * u * open * open); rotate(300f * open, Offset(0f, -90f * u)) }) {
            card(-60f * u, -104f * u, 120f * u, 26f * u, lerp(pink, Color(0xFFC03A66), 0.25f), 9f * u); drawRect(gold, Offset(-10f * u, -104f * u), Size(20f * u, 26f * u), alpha = fade)
            for (s in floatArrayOf(-1f, 1f)) { val p = Path().apply { moveTo(0f, -104f * u); cubicTo(s * 12f * u, -150f * u, s * 58f * u, -146f * u, s * 44f * u, -118f * u); cubicTo(s * 38f * u, -106f * u, s * 14f * u, -102f * u, 0f, -104f * u); close() }
                drawPath(p, Paper, alpha = fade, style = Stroke(8f * u, join = StrokeJoin.Round)); drawPath(p, gold, alpha = fade); drawPath(p, Color(0x33A8640A), alpha = fade, style = Stroke(2f * u, join = StrokeJoin.Round)) }
            drawCircle(Paper, 13f * u, Offset(0f, -106f * u), alpha = fade); drawCircle(lerp(gold, Papers[1], 0.35f), 10f * u, Offset(0f, -106f * u), alpha = fade)
        }
    }
}

private fun DrawScope.rays(c: Offset, r: Float, t: Float, k: Float) {
    drawCircle(Brush.radialGradient(listOf(Color(0xCCFFF3C0), Color(0x55FFD56B), Color(0x00FFD56B)), c, r), r, c, alpha = k)
    rotate(t * 16f, c) {
        for (i in 0 until 14) rotate(i * 360f / 14f, c) {
            val p = Path().apply { moveTo(c.x, c.y); lineTo(c.x - r * 0.075f, c.y - r); lineTo(c.x + r * 0.075f, c.y - r); close() }
            drawPath(p, Brush.radialGradient(listOf(Color(0x66FFF6D6), Color(0x00FFF6D6)), c, r), alpha = k)
        }
    }
}

private fun DrawScope.confetti(cx: Float, cy: Float, u: Float, t: Float, k: Float) {
    if (k <= 0f) return
    val r = java.util.Random(5)
    repeat(110) { i ->
        val a = r.nextFloat() * 2f * PI.toFloat(); val v = (170f + 330f * r.nextFloat()) * u; val late = if (i > 70) r.nextFloat() * 2.6f else 0f; val spin = r.nextFloat() * 7f + 2f; val wide = r.nextFloat(); val s = (4f + 3.5f * r.nextFloat()) * u; val c = Papers[i % 6]
        val p: Offset
        if (i > 70) { val e = t - late; if (e < 0f) return@repeat; p = Offset(wide * size.width + sin(e * 2f + i) * 12f * u, -20f * u + e * 190f * u) }
        else { val go = (1f - exp(-2.4f * t)) / 2.4f; p = Offset(cx + cos(a) * v * go * 1.5f + sin(t * 3f + i) * 5f * u, cy - 20f * u + (sin(a) - 0.55f) * v * go * 1.5f + 75f * u * t * t * 0.6f) }
        if (p.y > size.height + 20f) return@repeat
        rotate(t * spin * 50f + i * 40f, p) { val f = 0.2f + 0.8f * abs(cos(t * spin + i)); if (i % 4 == 0) drawCircle(c, s * 0.7f, p, alpha = k) else drawRoundRect(c, Offset(p.x - s, p.y - s * 0.6f * f), Size(2f * s, 1.2f * s * f), CornerRadius(s * 0.25f), alpha = k) }
    }
}

/** La tuile est posée : une couronne d'étincelles autour de sa place. */
private fun DrawScope.sparkles(c: Offset, w: Float, k: Float) {
    val a = 1f - k; val r = w * (0.45f + 0.35f * (1f - a * a))
    drawCircle(Color.White, r, c, alpha = 0.8f * a, style = Stroke(w * 0.05f * a))
    for (i in 0 until 12) { val g = i * PI.toFloat() / 6f; val d = Offset(cos(g), sin(g)); drawLine(Papers[i % 6], c + d * (r * 1.05f), c + d * (r * (1.05f + 0.28f * a)), w * 0.05f * a, StrokeCap.Round) }
}
