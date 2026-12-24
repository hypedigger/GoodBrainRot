package com.goodbrainrot.app.ui.party

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.goodbrainrot.app.data.Profiles
import java.time.LocalDate
import kotlin.math.sin

/** Est-ce la fête de l'enfant qui joue ? Relu quand on change d'enfant ou de date, et quand l'appli revient à l'écran (un autre jour, peut-être). */
@Composable
internal fun rememberPartyDay(): Boolean {
    val p by Profiles.version; val v = Birthday.version.intValue; val id by Profiles.currentId
    var day by remember { mutableStateOf(LocalDate.now()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) day = LocalDate.now() }
        lifecycle.addObserver(o); onDispose { lifecycle.removeObserver(o) }
    }
    return remember(p, v, id, day) { Birthday.today() } || Birthday.rehearsing.value
}

/**
 * Le décor des jours d'anniversaire, en papier découpé, entre le paysage et les boutons : une guirlande de fanions tout en
 * haut, des grappes de ballons dans les coins du bas, quelques confettis. Rien ne bouge et rien ne se touche.
 */
@Composable
internal fun PartyDecor(modifier: Modifier = Modifier) {
    if (!rememberPartyDay()) return
    Canvas(modifier.fillMaxSize()) {
        val u = minOf(size.width, size.height) / 400f
        confetti(u); bunch(Offset(size.width * 0.04f, size.height * 0.93f), u, 1f); bunch(Offset(size.width * 0.96f, size.height * 0.90f), u, -1f); bunting(u)
    }
}

private val Papers = listOf(Color(0xFFFF6B8B), Color(0xFFFFA24A), Color(0xFFFFD23F), Color(0xFF5ED3A0), Color(0xFF58B4FF), Color(0xFFB486FF))

private fun DrawScope.bunting(u: Float) {
    val arcs = if (size.width > size.height) 3 else 2; val span = size.width / arcs; val sag = 34f * u; val top = 4f * u; val flags = (span / (36f * u)).toInt().coerceAtLeast(4)
    fun at(a: Int, t: Float) = Offset((a + t) * span, top + sag * 4f * t * (1f - t))
    var k = 0
    for (a in 0 until arcs) {
        for (i in 0 until flags) {
            val p = at(a, (i + 0.12f) / flags); val q = at(a, (i + 0.88f) / flags); val m = Offset((p.x + q.x) / 2 - (q.y - p.y) * 0.95f, (p.y + q.y) / 2 + (q.x - p.x) * 1.12f)
            val path = Path().apply { moveTo(p.x, p.y); lineTo(q.x, q.y); lineTo(m.x, m.y); close() }; val c = Papers[k++ % Papers.size]
            rotate(3f * sin(k * 2.1f), Offset((p.x + q.x) / 2, (p.y + q.y) / 2)) {
                drawPath(path, Color(0x333C2814), style = Stroke(7f * u, join = StrokeJoin.Round)); drawPath(path, Color(0xFFFFFDF6), style = Stroke(5f * u, join = StrokeJoin.Round))
                drawPath(path, Brush.verticalGradient(listOf(lerp(c, Color.White, 0.18f), c), startY = p.y, endY = m.y))
            }
        }
        val line = Path().apply { for (i in 0..16) { val p = at(a, i / 16f); if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
        drawPath(line, Color(0xFFFFF7E6), style = Stroke(3.2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Trois ballons de papier, liés en bas ; [side] : vers où ils se penchent. */
private fun DrawScope.bunch(foot: Offset, u: Float, side: Float) {
    val spots = listOf(Triple(30f, -118f, 4), Triple(-4f, -92f, if (side > 0) 2 else 0), Triple(44f, -70f, if (side > 0) 0 else 5))
    for ((dx, dy, c) in spots) { val b = Offset(foot.x + dx * u * side, foot.y + dy * u)
        val s = Path().apply { moveTo(b.x, b.y + 27f * u); quadraticTo(b.x + 6f * u * side, foot.y - 30f * u, foot.x, foot.y + 30f * u) }; drawPath(s, Color(0xB3FFFFFF), style = Stroke(1.8f * u)) }
    for ((k, e) in spots.withIndex()) { val (dx, dy, c) = e; val b = Offset(foot.x + dx * u * side, foot.y + dy * u); val col = Papers[c]
        rotate(side * (12f - k * 9f), Offset(b.x, b.y + 26f * u)) {
            val w = 22f * u; val h = 26f * u; val knot = Path().apply { moveTo(b.x, b.y + h * 0.92f); lineTo(b.x - 4.5f * u, b.y + h + 5f * u); lineTo(b.x + 4.5f * u, b.y + h + 5f * u); close() }
            drawOval(Color(0x333C2814), Offset(b.x - w - 2f * u, b.y - h), Size(2 * w + 4f * u, 2 * h + 4f * u)); drawPath(knot, Color(0xFFFFFDF6), style = Stroke(4f * u, join = StrokeJoin.Round))
            drawOval(Color(0xFFFFFDF6), Offset(b.x - w - 2.4f * u, b.y - h - 2.4f * u), Size(2 * w + 4.8f * u, 2 * h + 4.8f * u)); drawPath(knot, lerp(col, Color.Black, 0.12f))
            drawOval(Brush.radialGradient(listOf(lerp(col, Color.White, 0.45f), col, lerp(col, Color.Black, 0.10f)), Offset(b.x - w * 0.3f, b.y - h * 0.35f), h * 1.7f), Offset(b.x - w, b.y - h), Size(2 * w, 2 * h))
            drawArc(Color(0xB3FFFFFF), 200f, 55f, false, Offset(b.x - w * 0.68f, b.y - h * 0.70f), Size(w * 1.36f, h * 1.4f), style = Stroke(3f * u, cap = StrokeCap.Round))
        } }
}

private fun DrawScope.confetti(u: Float) {
    val r = java.util.Random(11)
    repeat(34) { val p = Offset(r.nextFloat() * size.width, size.height * (0.08f + 0.80f * r.nextFloat())); val c = Papers[r.nextInt(6)].copy(alpha = 0.85f); val w = (3f + 2.5f * r.nextFloat()) * u
        rotate(r.nextFloat() * 180f, p) { if (r.nextInt(3) == 0) drawCircle(c, w * 0.6f, p) else drawRoundRect(c, Offset(p.x - w, p.y - w * 0.55f), Size(2 * w, 1.1f * w), CornerRadius(w * 0.3f)) } }
}
