package com.goodbrainrot.app.ui.sling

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
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// Dessins au trait du lance-pastèque : fruits du panier, décors, petites tours des cartes, main du mode d'emploi.

private fun ink(c: Int) = Color(0xFF000000.toInt() or c)
private val BrickColors = SlingGame.BRICK.map { ink(it) }

/** Le fruit [k], dodu et brillant, dans tout le carré. */
internal fun DrawScope.fruitIcon(k: Int) {
    val u = size.minDimension; val c = Offset(size.width / 2, size.height / 2)
    fun at(x: Float, y: Float) = Offset(c.x + x * u, c.y + y * u)
    val edge = Stroke(u * 0.045f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun shine(x: Float, y: Float, w: Float) = rotate(-32f, at(x, y)) { drawOval(Color.White, at(x, y) - Offset(w * u / 2, w * u * 0.28f), Size(w * u, w * u * 0.56f), alpha = 0.65f) }
    fun ball(r: Float, a: Color, b: Color, line: Color, y: Float = 0f) { drawCircle(Brush.radialGradient(listOf(a, b), at(-0.12f, y - 0.16f), r * u * 1.5f), r * u, at(0f, y)); drawCircle(line, r * u, at(0f, y), style = edge) }
    when (k) {
        Fruit.WATERMELON -> {
            ball(0.43f, Color(0xFF6CC24A), Color(0xFF2F8B38), Color(0xFF14562A))
            clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, u * 0.42f)) }) {
                for (i in -2..2) { val x = i * 0.17f; drawPath(Path().apply { moveTo(at(x * 0.4f, -0.44f).x, at(0f, -0.44f).y); for (s in 1..8) { val t = s / 8f; val p = at(x * (0.4f + 1.0f * sin(t * 3.14f)) + 0.022f * (if (s % 2 == 0) 1 else -1), -0.44f + 0.88f * t); lineTo(p.x, p.y) } }, Color(0xFF165C2C), style = Stroke(u * 0.062f, join = StrokeJoin.Round, cap = StrokeCap.Round)) }
            }
            shine(-0.17f, -0.23f, 0.19f)
        }
        Fruit.MELON -> {
            ball(0.41f, Color(0xFFFFD27A), Color(0xFFE09A3A), Color(0xFF9A5A18), 0.02f)
            for (i in -1..1) drawArc(Color(0xFFB9772A), if (i <= 0) 90f else -90f, 180f, false, at(-abs(i) * 0.24f - (if (i == 0) 0.02f else 0f), -0.38f), Size(u * (if (i == 0) 0.04f else 0.48f), u * 0.8f), style = Stroke(u * 0.03f))
            drawLine(Color(0xFF7A6A32), at(0f, -0.38f), at(0.05f, -0.47f), u * 0.07f, StrokeCap.Round); shine(-0.17f, -0.2f, 0.17f)
        }
        Fruit.GRAPES -> {
            for ((r, n) in listOf(0 to 4, 1 to 3, 2 to 2, 3 to 1)) for (i in 0 until n) {
                val p = at((i - (n - 1) / 2f) * 0.215f, -0.18f + r * 0.175f)
                drawCircle(Brush.radialGradient(listOf(Color(0xFFC07BFF), Color(0xFF6B22A8)), p - Offset(u * 0.04f, u * 0.05f), u * 0.17f), u * 0.125f, p); drawCircle(Color(0xFF431070), u * 0.125f, p, style = Stroke(u * 0.03f)); drawCircle(Color.White, u * 0.026f, p - Offset(u * 0.045f, u * 0.05f), alpha = 0.8f)
            }
            drawLine(Color(0xFF7A6A32), at(0f, -0.26f), at(0.04f, -0.46f), u * 0.06f, StrokeCap.Round)
            rotate(-24f, at(0.18f, -0.36f)) { drawOval(Color(0xFF5DB53C), at(0.04f, -0.44f), Size(u * 0.30f, u * 0.17f)); drawOval(Color(0xFF2C6E1E), at(0.04f, -0.44f), Size(u * 0.30f, u * 0.17f), style = Stroke(u * 0.03f)) }
        }
        Fruit.PINEAPPLE -> {
            for (a in listOf(-44f, 44f, -22f, 22f, 0f)) rotate(a, at(0f, -0.10f)) { val p = Path().apply { moveTo(at(-0.07f, -0.12f).x, at(0f, -0.12f).y); quadraticTo(at(-0.08f, -0.32f).x, at(0f, -0.32f).y, at(0f, -0.48f).x, at(0f, -0.48f).y); quadraticTo(at(0.08f, -0.32f).x, at(0f, -0.32f).y, at(0.07f, -0.12f).x, at(0f, -0.12f).y); close() }; drawPath(p, Color(0xFF4DAF45)); drawPath(p, Color(0xFF246B2C), style = Stroke(u * 0.028f, join = StrokeJoin.Round)) }
            val tl = at(-0.27f, -0.15f); val sz = Size(u * 0.54f, u * 0.62f)
            drawOval(Brush.verticalGradient(listOf(Color(0xFFFFD04A), Color(0xFFEF8E1D)), tl.y, tl.y + sz.height), tl, sz)
            clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(tl, sz)) }) { for (i in -5..5) { drawLine(Color(0xFFB85F0E), at(i * 0.13f - 0.35f, -0.2f), at(i * 0.13f + 0.35f, 0.5f), u * 0.022f); drawLine(Color(0xFFB85F0E), at(i * 0.13f + 0.35f, -0.2f), at(i * 0.13f - 0.35f, 0.5f), u * 0.022f) } }
            drawOval(Color(0xFF8E4608), tl, sz, style = edge); shine(-0.12f, 0.0f, 0.13f)
        }
        Fruit.COCONUT -> {
            ball(0.40f, Color(0xFFB37A48), Color(0xFF6B3F20), Color(0xFF43240F), 0.02f)
            for (i in 0 until 9) { val a = i * 0.7f + 0.3f; val r = 0.13f + 0.03f * (i % 4) * 1.6f; drawLine(Color(0xFF55300F), at(cos(a) * r, sin(a) * r + 0.03f), at(cos(a) * (r + 0.1f), sin(a) * (r + 0.09f) + 0.03f), u * 0.024f, StrokeCap.Round, alpha = 0.7f) }
            for (x in listOf(-0.05f, 0f, 0.05f)) drawLine(Color(0xFF8A5A30), at(x * 0.5f, -0.37f), at(x * 1.8f, -0.48f), u * 0.035f, StrokeCap.Round); shine(-0.16f, -0.2f, 0.15f)
        }
        else -> rotate(-18f, c) {
            val p = Path().apply { val a = at(-0.44f, -0.16f); moveTo(a.x, a.y); val b = at(-0.30f, 0.42f); val d = at(0.36f, 0.40f); val e = at(0.44f, -0.22f); cubicTo(b.x, b.y, d.x, d.y, e.x, e.y); val f = at(0.36f, -0.26f); lineTo(f.x, f.y); val g = at(0.22f, 0.10f); val h = at(-0.16f, 0.14f); val i = at(-0.36f, -0.18f); cubicTo(g.x, g.y, h.x, h.y, i.x, i.y); close() }
            drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFFEE6B), Color(0xFFF8B91C)), at(0f, -0.2f).y, at(0f, 0.3f).y)); drawPath(p, Color(0xFF9A6A08), style = edge)
            drawLine(Color(0xFF6B4A18), at(-0.42f, -0.17f), at(-0.38f, -0.19f), u * 0.08f, StrokeCap.Round); drawLine(Color(0xFF6B4A18), at(0.41f, -0.25f), at(0.40f, -0.31f), u * 0.07f, StrokeCap.Round)
        }
    }
}

/** Le décor [w] en un dessin : fleur, parasol, flocon, nuage. */
internal fun DrawScope.worldIcon(w: Int) {
    val u = size.minDimension; val c = Offset(size.width / 2, size.height / 2)
    fun at(x: Float, y: Float) = Offset(c.x + x * u, c.y + y * u)
    when (w) {
        Worlds.MEADOW -> {
            drawLine(Color(0xFF3F8F2E), at(0f, 0.05f), at(0f, 0.46f), u * 0.07f, StrokeCap.Round)
            for (i in 0 until 7) { val a = i * 2 * PI.toFloat() / 7; val p = at(cos(a) * 0.21f, sin(a) * 0.21f - 0.10f); drawCircle(Color.White, u * 0.125f, p); drawCircle(Color(0xFFE06A9A), u * 0.125f, p, style = Stroke(u * 0.03f)) }
            drawCircle(Color(0xFFFFC928), u * 0.14f, at(0f, -0.10f)); drawCircle(Color(0xFFD98200), u * 0.14f, at(0f, -0.10f), style = Stroke(u * 0.03f))
        }
        Worlds.BEACH -> rotate(-12f, c) {
            drawLine(Color(0xFF8A5A34), at(0f, -0.3f), at(0f, 0.46f), u * 0.055f, StrokeCap.Round)
            for (i in 0 until 4) { val p = Path().apply { moveTo(at(0f, -0.42f).x, at(0f, -0.42f).y); val x0 = -0.44f + i * 0.22f; val x1 = x0 + 0.22f; lineTo(at(x0, 0.04f).x, at(x0, 0.04f).y); quadraticTo(at((x0 + x1) / 2, 0.12f).x, at(0f, 0.12f).y, at(x1, 0.04f).x, at(x1, 0.04f).y); close() }; drawPath(p, if (i % 2 == 0) Color(0xFFFF5A5F) else Color(0xFFFFF6E8)); drawPath(p, Color(0xFFB02A35), style = Stroke(u * 0.03f, join = StrokeJoin.Round)) }
        }
        Worlds.SNOW -> for (pass in 0..1) for (i in 0 until 6) rotate(i * 60f, c) {
            val col = if (pass == 0) Color(0xFF2E74C8) else Color(0xFFBFE6FF); val sw = u * (if (pass == 0) 0.11f else 0.055f)
            drawLine(col, c, at(0f, -0.42f), sw, StrokeCap.Round); drawLine(col, at(0f, -0.27f), at(0.11f, -0.36f), sw, StrokeCap.Round); drawLine(col, at(0f, -0.27f), at(-0.11f, -0.36f), sw, StrokeCap.Round)
        }
        else -> {
            for ((i, h) in listOf(Color(0xFFFF6B6B), Color(0xFFFFD24D), Color(0xFF5CC98A), Color(0xFF6BA8FF)).withIndex()) { val r = 0.42f - i * 0.075f; drawArc(h, 180f, 180f, false, at(-r, 0.12f - r), Size(2 * r * u, 2 * r * u), style = Stroke(u * 0.075f)) }
            for (pass in 0..1) for (q in listOf(floatArrayOf(-0.3f, 0.20f, 0.13f), floatArrayOf(-0.13f, 0.14f, 0.16f), floatArrayOf(0.08f, 0.17f, 0.17f), floatArrayOf(0.28f, 0.21f, 0.13f))) drawCircle(if (pass == 0) Color(0xFF7C8FC0) else Color.White, u * (q[2] + (if (pass == 0) 0.025f else 0f)), at(q[0], q[1]))
        }
    }
}

/** La tour vue de face, en petits cubes de papier. */
internal fun DrawScope.towerIcon(t: Tower) {
    val s = minOf(size.width / (t.width + 0.3f), size.height / (t.height + 0.3f)); val x0 = size.width / 2; val y0 = size.height / 2 + t.height * s / 2
    val r = CornerRadius(s * 0.16f); rideIcons(t, s, x0, y0)
    for (b in t.blocks.sortedBy { it.z }) {
        val w = (abs(cos(b.yaw)) * b.w + abs(sin(b.yaw)) * b.d) * s; val h = b.h * s; val tl = Offset(x0 + b.x * s - w / 2, y0 - b.y * s - h / 2)
        val c = BrickColors[b.color]; val gap = s * 0.05f; val z = Size(w - gap, h - gap)
        val alpha = if (b.mat == Mat.ICE) 0.72f else 1f
        if (b.mat == Mat.BALLOON) { drawOval(c, tl, z); drawOval(Color(0x40000000), tl, z, style = Stroke(s * 0.08f)); drawOval(Color.White, tl + Offset(w * 0.18f, h * 0.16f), Size(w * 0.24f, h * 0.18f), alpha = 0.8f); continue }
        val rr = if (b.mat == Mat.JELLY) CornerRadius(s * 0.34f) else r
        drawRoundRect(if (b.mat == Mat.ICE) Color(0xFFBDE8FF) else c, tl, z, rr, alpha = alpha); if (b.mat == Mat.ICE) drawRoundRect(c, tl, z, rr, alpha = 0.25f)
        drawRoundRect(Color(0x40000000), tl, z, rr, style = Stroke(s * 0.08f)); drawRoundRect(Color.White, tl + Offset(s * 0.14f, s * 0.12f), Size((w - s * 0.33f).coerceAtLeast(0f), h * 0.16f), CornerRadius(h * 0.08f), alpha = 0.45f)
    }
    for (e in t.eyes) {
        val b = t.blocks[e.block]; val c = Offset(x0 + (b.x + e.dx) * s, y0 - (b.y + e.dy) * s); val q = e.r * s
        drawCircle(Color(0x40000000), q * 1.12f, c); drawCircle(Color.White, q, c); val i = c + Offset(e.squint * q * 0.42f, q * 0.10f); drawCircle(BrickColors[8], q * 0.56f, i); drawCircle(Color.White, q * 0.18f, i + Offset(-q * 0.16f, -q * 0.20f))
    }
}

/** Ce qui bouge, sur la carte : chariot et ses roues, étagère, coffre, portique et ses cordes. */
private fun DrawScope.rideIcons(t: Tower, s: Float, x0: Float, y0: Float) {
    val wood = Color(0xFFC98C52); val dark = Color(0xFF8A5A34); val rope = Color(0xFFB98F55)
    fun box(cx: Float, cy: Float, hx: Float, hy: Float, c: Color) = drawRoundRect(c, Offset(x0 + (cx - hx) * s, y0 - (cy + hy) * s), Size(2 * hx * s, 2 * hy * s), CornerRadius(s * 0.08f))
    for (r in t.rides.sortedBy { it.z }) {
        val f = r.fixed; for (i in f.indices step 6) box(f[i], f[i + 1], f[i + 3], f[i + 4], wood)
        when (r.kind) {
            Ride.LIFT -> box(r.x, r.y / 2, r.w / 2, r.y / 2, wood)
            Ride.ROLL -> { box(r.x, r.y - 0.22f, r.w / 2, 0.22f, wood)
                for (k in -1..1 step 2) { val c = Offset(x0 + (r.x + k * (r.w / 2 - 0.72f)) * s, y0 - Ride.WHEEL * s); drawCircle(dark, Ride.WHEEL * s, c); drawCircle(wood, Ride.WHEEL * 0.68f * s, c); drawCircle(dark, Ride.WHEEL * 0.22f * s, c) } }
            else -> box(r.x, r.y - Ride.BOARD / 2, r.w / 2, Ride.BOARD / 2 + 0.03f, dark)
        }
        if (r.kind == Ride.SWING) for (k in -1..1 step 2) { val x = x0 + (r.x + k * (r.w / 2 - 0.12f)) * s; drawLine(rope, Offset(x, y0 - r.beamY * s), Offset(x, y0 - r.y * s), s * 0.12f) }
    }
}

/** Doigt qui montre le geste : une main de papier, l'index sur [p]. */
internal fun DrawScope.finger(p: Offset, u: Float, press: Float) {
    if (press > 0f) drawCircle(Color.White, u * (0.42f + 0.10f * press), p, alpha = 0.5f, style = Stroke(u * 0.08f))
    fun hand(col: Color, sw: Float) {
        fun l(ax: Float, ay: Float, bx: Float, by: Float, w: Float) = drawLine(col, p + Offset(ax * u, ay * u), p + Offset(bx * u, by * u), w * u + sw, StrokeCap.Round)
        l(0f, 0.12f, 0.14f, 0.95f, 0.30f); l(0.34f, 0.72f, 0.40f, 1.1f, 0.27f); l(0.60f, 0.80f, 0.62f, 1.15f, 0.26f); l(0.83f, 0.92f, 0.80f, 1.25f, 0.23f); l(-0.22f, 0.95f, 0.10f, 1.25f, 0.25f); l(0.28f, 1.15f, 0.62f, 1.25f, 0.58f)
    }
    hand(Color(0xFF6B4630), u * 0.11f); hand(Color(0xFFFFE3C8), 0f)
}

/** Le cube à deux plots : l'unité de compte du jeu. */
internal fun DrawScope.blockIcon(c: Color = Color(0xFFF0343C)) {
    val u = size.minDimension
    for (x in listOf(0.18f, 0.56f)) { drawRoundRect(c, Offset(x * u, u * 0.16f), Size(u * 0.26f, u * 0.2f), CornerRadius(u * 0.06f)) }
    drawRoundRect(c, Offset(u * 0.06f, u * 0.28f), Size(u * 0.88f, u * 0.58f), CornerRadius(u * 0.14f)); drawRoundRect(Color(0x33000000), Offset(u * 0.06f, u * 0.28f), Size(u * 0.88f, u * 0.58f), CornerRadius(u * 0.14f), style = Stroke(u * 0.05f))
    drawRoundRect(Color.White, Offset(u * 0.17f, u * 0.36f), Size(u * 0.5f, u * 0.1f), CornerRadius(u * 0.05f), alpha = 0.6f)
}
