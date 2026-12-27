package com.goodbrainrot.app.ui.puffer

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Une bulle, une lueur ou un éclat, en mètres de mer. */
private class Mote(var x: Float, var y: Float, var vx: Float, var vy: Float, val life: Float, val size: Float, val color: Color, val ring: Boolean) { var t = 0f }

/**
 * Le dessin du poisson-lune : aplats mats et chauds, plusieurs plans qui défilent à des vitesses différentes. Tout est calculé
 * à partir de la mer ([PufferWorld]) ; rien n'est chargé.
 */
internal class PufferArt {
    private val motes = ArrayList<Mote>(); private val rnd = java.util.Random(4)
    private var t = 0f; private var puff = 0f; private var puffV = 0f; private var mouth = 0f; private var dizzy = 0f; private var joy = 0f; private var blink = 2f; private var tilt = 0f; private var breath = 0f
    /** Le poisson attend derrière l'accueil : il flotte au milieu. */
    var idle = true
    private val path = Path(); private val belly = Path()

    private fun r(a: Float, b: Float) = a + (b - a) * rnd.nextFloat()
    private fun add(x: Float, y: Float, vx: Float, vy: Float, life: Float, size: Float, c: Color, ring: Boolean = false) { if (motes.size < 160) motes.add(Mote(x, y, vx, vy, life, size, c, ring)) }

    fun tell(e: PufferEvent, w: PufferWorld) { when (e) {
        PufferEvent.Swell -> puffV += 5f
        PufferEvent.Shrink -> { puffV -= 4f; repeat(5) { add(w.x + r(0.3f, 0.8f), w.y + r(-0.2f, 0.2f), r(0.4f, 1.6f), r(0.6f, 1.6f), r(0.6f, 1.1f), r(0.06f, 0.14f), FOAM, true) } }
        is PufferEvent.Eat -> { mouth = 1f; repeat(4) { add(e.x, e.y, r(-1.5f, 1.5f), r(-1.5f, 1.5f), 0.45f, 0.07f, GLOW) } }
        is PufferEvent.Feast -> { joy = 1f; repeat(16) { add(e.x, e.y, r(-3.4f, 3.4f), r(-3f, 3.4f), r(0.5f, 0.9f), r(0.07f, 0.13f), GLOW) } }
        is PufferEvent.Slip -> puffV += 1.6f
        is PufferEvent.Boing -> { puffV -= 6f; repeat(7) { add(e.x, e.y, r(-2.4f, 2.4f), r(-2f, 2.6f), r(0.4f, 0.8f), r(0.07f, 0.17f), FOAM, true) } }
        is PufferEvent.Pearl -> { mouth = 1f; joy = 1f; repeat(18) { add(e.x, e.y, r(-3f, 3f), r(-3f, 3f), r(0.5f, 1f), r(0.06f, 0.12f), PEARL) } }
        is PufferEvent.Ouch -> { dizzy = 1f; puffV -= 7f; repeat(10) { add(w.x, w.y, r(-2.6f, 2.6f), r(-1f, 3f), r(0.5f, 1.1f), r(0.08f, 0.20f), FOAM, true) } }
        PufferEvent.Over -> {}
    } }

    fun step(dt: Float, w: PufferWorld) {
        t += dt; val h = min(dt, 0.03f); puffV += (-puff * 260f - puffV * 13f) * h; puff += puffV * h
        fun fade(v: Float, k: Float) = v * exp(-k * dt)
        mouth = fade(mouth, 7f); dizzy = max(0f, dizzy - dt * 0.6f); joy = max(0f, joy - dt * 0.9f)
        blink -= dt; if (blink < -0.14f) blink = r(1.8f, 4.5f)
        tilt += ((-w.vy * 4.2f).coerceIn(-20f, 20f) - tilt) * (1f - exp(-8f * dt)); breath -= dt
        if (breath < 0f) { breath = r(0.5f, 1.4f); add(w.x + 0.8f, w.y + 0.1f, 0.3f, 1.1f, 1.8f, r(0.05f, 0.11f), FOAM, true) }
        val it = motes.iterator(); while (it.hasNext()) { val m = it.next(); m.t += dt; if (m.t > m.life) { it.remove(); continue }; m.x += m.vx * dt; m.y += m.vy * dt; val q = exp(-1.6f * dt); m.vx *= q; if (!m.ring) m.vy *= q }
    }

    fun draw(s: DrawScope, w: PufferWorld) = with(s) {
        // debout, la mer est aussi large que l'écran le demande : on voit toujours venir ; le reste est de l'eau et du sable
        val u = min(size.height / 10.2f, size.width / 9.6f); val base = size.height - max(0f, (size.height - 10.2f * u) * 0.42f); val left = w.x - (if (idle) size.width / u * 0.5f else min(2.6f, size.width / u * 0.24f))
        fun px(x: Float) = (x - left) * u
        fun py(y: Float) = base - y * u
        water(u)
        hills(0.22f, left, base - 2.9f * u, u * 1.5f, Color(0xFF2E7C88), 5.2f, 11); hills(0.45f, left, base - 1.7f * u, u * 1.15f, Color(0xFF2A6474), 4.1f, 5)
        kelp(0.62f, left, base - 0.5f * u, u, Color(0xFF2F5C68))
        sand(left, u, base)
        for (p in w.passes) if (px(p.x) in -3f * u..size.width + 3f * u) rocks(p, px(p.x), ::py, u)
        for (g in w.glows) if (!g.eaten) { val x = px(g.x); if (x < -u || x > size.width + u) continue; glow(x, py(g.y + 0.07f * sin(t * 3f + g.x)), u, g.pearl, if (g.slipped) 0.35f else 1f) }
        for (q in w.urchins) { val x = px(q.x); if (x > -u && x < size.width + u) urchin(Offset(x, py(q.y)), q.r * u, q.turn) }
        shadow(px(w.x), base - 0.42f * u, w.r * u, (w.y / 9f).coerceIn(0f, 1f))
        if (w.safe <= 0f || (t * 9f).toInt() % 2 == 0) fish(Offset(px(w.x), py(if (idle) w.y + 0.18f * sin(t * 1.6f) else w.y)), w.r * u * (if (idle) 1.45f else 1f), w)
        for (m in motes) { val k = 1f - m.t / m.life; val c = Offset(px(m.x), py(m.y)); if (m.ring) { drawCircle(m.color.copy(alpha = 0.16f * k), m.size * u, c); drawCircle(m.color.copy(alpha = 0.8f * k), m.size * u, c, style = Stroke(max(1f, 0.022f * u))) } else drawCircle(m.color.copy(alpha = k), m.size * u * k, c) }
        front(left, u, base)
        drawRect(Brush.radialGradient(0.62f to Color.Transparent, 1f to Color(0x55102438), center = center, radius = max(size.width, size.height) * 0.72f))
    }

    private fun DrawScope.water(u: Float) {
        drawRect(Brush.verticalGradient(0f to Color(0xFF8FE3CF), 0.30f to Color(0xFF4FB7B4), 0.72f to Color(0xFF2B7F94), 1f to Color(0xFF235F7C)))
        // la lumière de la surface, en vagues pâles
        for (k in 0 until 4) { val y = size.height * (0.035f + 0.055f * k); path.reset(); path.moveTo(0f, y); val n = 14
            for (i in 0..n) path.lineTo(size.width * i / n, y + 0.16f * u * sin(i * 0.9f + t * 0.7f + k * 1.7f)); for (i in n downTo 0) path.lineTo(size.width * i / n, y + (0.24f - 0.04f * k) * u * (0.8f + 0.5f * sin(i * 0.55f - t * 0.4f + k)) + 0.16f * u * sin(i * 0.9f + t * 0.7f + k * 1.7f)); path.close()
            drawPath(path, Color(0xFFD9FFF2).copy(alpha = 0.30f - 0.055f * k)) }
        // de larges rayons obliques, à peine visibles
        for (k in 0 until 3) { val x = size.width * (0.18f + 0.34f * k) + 0.3f * u * sin(t * 0.3f + k); path.reset(); path.moveTo(x, 0f); path.lineTo(x + 1.3f * u, 0f); path.lineTo(x - 1.2f * u, size.height * 0.8f); path.lineTo(x - 3.6f * u, size.height * 0.8f); path.close()
            drawPath(path, Brush.verticalGradient(listOf(Color(0x24E8FFF4), Color.Transparent), endY = size.height * 0.8f)) }
    }
    private fun wave(i: Int, seed: Int) = sin(i * 12.9898f + seed * 78.233f).let { val v = it * 43758.547f; v - floor(v) }

    /** Une rangée de rochers ronds, au loin. */
    private fun DrawScope.hills(depth: Float, left: Float, y: Float, h: Float, c: Color, every: Float, seed: Int) {
        val u = h; val s = left * depth; val step = every; val i0 = floor(s / step).toInt() - 1; val n = (size.width / (u * step)).toInt() + 3
        for (i in i0..i0 + n) { val a = wave(i, seed); val x = (i * step - s + a * 1.6f) * u; val w = (1.5f + a) * u; val top = y - (0.3f + 1.9f * wave(i, seed + 1)) * h
            drawRoundRect(c, Offset(x - w, top), Size(2 * w, size.height - top), CornerRadius(w * 0.85f)) ; drawRoundRect(c.copy(alpha = 0.7f), Offset(x + w * 0.5f, top + 0.8f * h), Size(1.5f * w, size.height - top), CornerRadius(w * 0.7f)) }
        drawRect(c, Offset(0f, y + 0.9f * h), Size(size.width, size.height))
    }
    private fun DrawScope.kelp(depth: Float, left: Float, y: Float, u: Float, c: Color) {
        val s = left * depth; val step = 2.3f; val i0 = floor(s / step).toInt() - 1
        for (i in i0..i0 + (size.width / (u * step)).toInt() + 3) { val a = wave(i, 21); if (a < 0.25f) continue; val x = (i * step - s) * u; val h = (1.2f + 2.4f * a) * u
            for (b in 0..1 + (a * 2).toInt()) { path.reset(); val x0 = x + b * 0.34f * u; path.moveTo(x0, y); val hh = h * (1f - 0.22f * b); val q = 0.34f * u * sin(t * 0.9f + i + b); path.cubicTo(x0 - q, y - hh * 0.35f, x0 + q, y - hh * 0.65f, x0 + q * 1.4f, y - hh); drawPath(path, c, style = Stroke(0.20f * u * (1f - 0.12f * b), cap = StrokeCap.Round)) } }
    }
    private fun DrawScope.sand(left: Float, u: Float, base: Float) {
        path.reset(); val n = 24; path.moveTo(0f, size.height)
        for (i in 0..n) { val x = size.width * i / n; val g = left + x / u; path.lineTo(x, base - (0.52f + 0.14f * sin(g * 0.8f) + 0.07f * sin(g * 1.9f)) * u) }; path.lineTo(size.width, size.height); path.close()
        drawPath(path, Brush.verticalGradient(listOf(Color(0xFFE6BE8A), Color(0xFFC98F68), Color(0xFF8E5F5C)), startY = base - 0.7f * u, endY = max(size.height, base + 1.5f * u)))
        val i0 = floor(left / 1.7f).toInt() - 1
        for (i in i0..i0 + (size.width / (1.7f * u)).toInt() + 3) { val a = wave(i, 33); val x = (i * 1.7f + a - left) * u; val y = base - (0.30f - 0.5f * wave(i, 34)) * u
            when ((a * 6).toInt()) { 0 -> drawOval(Color(0x33905A50), Offset(x, y), Size(0.7f * u, 0.12f * u)); 1 -> coral(x, base - 0.42f * u, 0.9f * u, Color(0xFFE08463)); 2 -> { drawArc(Color(0xFFCB6A64), 180f, 180f, true, Offset(x, base - 0.72f * u), Size(0.62f * u, 0.62f * u)); drawCircle(Color(0x44FFFFFF), 0.06f * u, Offset(x + 0.2f * u, base - 0.58f * u)) }; 3 -> coral(x, base - 0.42f * u, 0.65f * u, Color(0xFFB9657F)); else -> {} } }
    }
    private fun DrawScope.coral(x: Float, y: Float, h: Float, c: Color) {
        val w = h * 0.24f; drawLine(c, Offset(x, y + h * 0.1f), Offset(x + h * 0.04f, y - h * 0.8f), w, StrokeCap.Round)
        path.reset(); path.moveTo(x, y - h * 0.18f); path.quadraticBezierTo(x - h * 0.42f, y - h * 0.22f, x - h * 0.40f, y - h * 0.60f); drawPath(path, c, style = Stroke(w * 0.86f, cap = StrokeCap.Round))
        path.reset(); path.moveTo(x, y - h * 0.30f); path.quadraticBezierTo(x + h * 0.44f, y - h * 0.30f, x + h * 0.44f, y - h * 0.62f); drawPath(path, c, style = Stroke(w * 0.8f, cap = StrokeCap.Round))
        drawLine(Color(0x30FFFFFF), Offset(x - w * 0.18f, y - h * 0.1f), Offset(x - w * 0.12f, y - h * 0.78f), w * 0.2f, StrokeCap.Round)
    }

    private fun DrawScope.rocks(p: Pass, x: Float, py: (Float) -> Float, u: Float) {
        val w = (PufferWorld.HALF + 0.12f) * u; val c = ROCK[p.look]; val hi = py(p.high); val lo = py(p.low)
        fun column(top: Float, bottom: Float, down: Boolean) {
            val r = CornerRadius(w * 0.80f); val k = if (down) 1f else -1f; val end = if (down) bottom else top
            // un voisin plus court, derrière
            val back = 1.1f * u; drawRoundRect(androidx.compose.ui.graphics.lerp(c, Color(0xFF3B4C68), 0.45f), Offset(x + w * 0.35f, if (down) top - back * 0.7f else top + back * 0.8f), Size(w * 1.45f, bottom - top), r)
            drawRoundRect(c, Offset(x - w, top), Size(2 * w, bottom - top), r)
            drawRoundRect(Color(0x1FFFE6C8), Offset(x - w * 0.82f, top + w * 0.18f), Size(w * 0.55f, bottom - top - w * 0.36f), CornerRadius(w * 0.3f))
            for (i in 0..2) drawOval(Color(0x24201428), Offset(x + w * (-0.1f + 0.32f * (i % 2)), end - k * (0.7f + 0.95f * i) * u - 0.1f * u), Size(w * (0.44f - 0.08f * i), 0.2f * u))
        }
        column(-2f * u, hi, true); column(lo, size.height + 2f * u, false)
        // un peu d'algue sur la lèvre du bas
        for (i in -1..1) drawCircle(Color(0xFF5FA58A), 0.20f * u, Offset(x + i * w * 0.42f, lo + (0.10f + 0.08f * abs(i)) * u))
    }

    private fun DrawScope.glow(x: Float, y: Float, u: Float, pearl: Boolean, a: Float) {
        val c = Offset(x, y); val k = 1f + 0.12f * sin(t * 4f + x * 0.02f)
        if (pearl) { drawCircle(Brush.radialGradient(listOf(PEARL.copy(alpha = 0.45f * a), Color.Transparent), c, 0.95f * u * k), 0.95f * u * k, c); drawCircle(Brush.radialGradient(listOf(Color.White, Color(0xFFFFE3EA), Color(0xFFE2B7CF)), c - Offset(0.12f * u, 0.13f * u), 0.55f * u), 0.34f * u, c, alpha = a) }
        else { drawCircle(Brush.radialGradient(listOf(GLOW.copy(alpha = 0.50f * a), Color.Transparent), c, 0.46f * u * k), 0.46f * u * k, c); drawCircle(Color(0xFFFFF8D2).copy(alpha = a), 0.145f * u, c) }
    }
    private fun DrawScope.urchin(c: Offset, r: Float, turn: Float) {
        val n = 16; for (i in 0 until n) { val a = turn + 2f * PI.toFloat() * i / n; val l = r * (if (i % 2 == 0) 1.12f else 0.98f); drawLine(Color(0xFF263B5E), c, c + Offset(cos(a) * l, sin(a) * l), r * 0.17f, StrokeCap.Round) }
        drawCircle(Color(0xFF2D4570), r * 0.72f, c); drawCircle(Color(0x2EBFD6FF), r * 0.34f, c - Offset(r * 0.2f, r * 0.24f))
    }
    private fun DrawScope.shadow(x: Float, y: Float, r: Float, high: Float) { val w = r * (1.5f - 0.6f * high); drawOval(Color(0xFF5B3A44).copy(alpha = 0.34f * (1f - 0.65f * high)), Offset(x - w, y - w * 0.10f), Size(2 * w, w * 0.22f)) }

    // ------------------------------------------------------------------ le poisson
    private fun DrawScope.fish(c: Offset, r0: Float, w: PufferWorld) {
        val g = if (idle) 0.5f + 0.5f * sin(t * 0.8f) else w.size; val sq = puff.coerceIn(-0.3f, 0.3f); val r = r0
        val rx = r * (1.10f - 0.04f * g) * (1f + 0.35f * sq); val ry = r * (0.80f + 0.18f * g) * (1f - 0.30f * sq); val lash = sin(t * (if (g > 0.5f) 15f else 9f))
        withTransform({ rotate(if (idle) 3f * sin(t * 0.9f) else tilt + dizzy * 14f * sin(t * 26f), c); }) {
            // queue et nageoires du fond
            withTransform({ rotate(14f * lash, c + Offset(-rx * 0.9f, 0f)) }) { path.reset(); val x = c.x - rx * 0.86f; path.moveTo(x, c.y - r * 0.14f); path.cubicTo(x - r * 0.35f, c.y - r * 0.55f, x - r * 0.72f, c.y - r * 0.56f, x - r * 0.72f, c.y - r * 0.30f); path.cubicTo(x - r * 0.62f, c.y, x - r * 0.62f, c.y, x - r * 0.72f, c.y + r * 0.30f); path.cubicTo(x - r * 0.72f, c.y + r * 0.56f, x - r * 0.35f, c.y + r * 0.55f, x, c.y + r * 0.14f); path.close(); drawPath(path, FIN)
                for (k in -1..1) drawLine(FIN2, Offset(x - r * 0.18f, c.y + k * r * 0.10f), Offset(x - r * 0.56f, c.y + k * r * 0.27f), r * 0.045f, StrokeCap.Round) }
            withTransform({ rotate(-24f + 8f * lash, c + Offset(-rx * 0.45f, -ry * 0.75f)) }) { drawOval(FIN, Offset(c.x - rx * 0.86f, c.y - ry * 1.24f), Size(r * 0.62f, r * 0.62f)) }
            withTransform({ rotate(20f - 8f * lash, c + Offset(-rx * 0.45f, ry * 0.75f)) }) { drawOval(FIN2, Offset(c.x - rx * 0.76f, c.y + ry * 0.66f), Size(r * 0.46f, r * 0.42f)) }
            // les piquants sortent quand il gonfle
            if (g > 0.05f) for (i in 0 until 15) { val a = (-168f + 21.5f * i) * PI.toFloat() / 180f; if (cos(a) > 0.80f) continue; val b = Offset(c.x + cos(a) * rx * 0.96f, c.y + sin(a) * ry * 0.96f); val l = r * 0.20f * g; path.reset(); val nx = -sin(a) * r * 0.075f; val ny = cos(a) * r * 0.075f
                path.moveTo(b.x - nx, b.y - ny); path.lineTo(b.x + cos(a) * l, b.y + sin(a) * l); path.lineTo(b.x + nx, b.y + ny); path.close(); drawPath(path, if (sin(a) > 0.25f) CREAM2 else FIN2); drawPath(path, if (sin(a) > 0.25f) CREAM2 else FIN2, style = Stroke(r * 0.03f, join = androidx.compose.ui.graphics.StrokeJoin.Round)) }
            // le corps, et son ventre crème
            val box = Rect(c.x - rx, c.y - ry, c.x + rx, c.y + ry); belly.reset(); belly.addOval(box)
            drawOval(Brush.verticalGradient(listOf(Color(0xFFB08CEB), Color(0xFF8A63CE)), box.top, box.bottom), box.topLeft, box.size)
            clipPath(belly) {
                drawOval(CREAM2, Offset(c.x - rx * 0.92f, c.y + ry * 0.10f), Size(rx * 2.3f, ry * 1.8f)); drawOval(CREAM, Offset(c.x - rx * 0.30f, c.y - ry * 0.02f), Size(rx * 1.7f, ry * 1.5f))
                for ((i, q) in SPOTS.withIndex()) drawOval(Color(0xFF6B4AA8), Offset(c.x + q[0] * rx, c.y + q[1] * ry), Size(r * q[2], r * q[2] * (1.2f - 0.1f * (i % 3))))
                drawOval(Color(0x26FFFFFF), Offset(c.x - rx * 0.55f, c.y - ry * 0.95f), Size(rx * 1.1f, ry * 0.42f))
            }
            // l'œil : vers ce qui vient
            val e = r * (0.27f + 0.03f * joy); val eye = Offset(c.x + rx * 0.36f, c.y - ry * 0.20f); val far = Offset(c.x + rx * 0.88f, c.y - ry * 0.22f); val shut = if (blink < 0f) 1f - abs(blink + 0.07f) / 0.07f else 0f
            fun look(o: Offset, a: Float, b: Float) { withTransform({ scale(1f, max(0.08f, 1f - shut), o) }) { drawOval(Color(0xFFFFFDF6), Offset(o.x - a, o.y - b), Size(2 * a, 2 * b)); val p = Offset(o.x + a * 0.22f, o.y - b * (w.vy * 0.05f).coerceIn(-0.25f, 0.25f)); drawCircle(Color(0xFF241733), a * 0.60f, p); drawCircle(Color.White, a * 0.19f, p + Offset(-a * 0.18f, -a * 0.22f)) } }
            look(far, e * 0.52f, e * 0.88f); look(eye, e, e)
            // le bec
            val m = Offset(c.x + rx * 0.86f, c.y + ry * 0.16f); val open = max(mouth, max(dizzy * 0.8f, 0.25f * g)); drawCircle(Color(0xFFF3AE4C), r * 0.235f, m); drawCircle(Color(0x33FFFFFF), r * 0.10f, m - Offset(r * 0.07f, r * 0.10f))
            val ow = r * (0.13f + 0.03f * open); val oh = r * (0.045f + 0.13f * open); drawOval(Color(0xFF8E3A2E), Offset(m.x + r * 0.02f - ow, m.y + r * 0.02f - oh), Size(2 * ow, 2 * oh))
            if (joy > 0.05f || g > 0.6f) drawCircle(Color(0xFFFF9BB0).copy(alpha = 0.40f), r * 0.12f, Offset(c.x + rx * 0.44f, c.y + ry * 0.22f))
            // la nageoire de côté, qui bat
            withTransform({ rotate(18f * sin(t * (6f + 9f * g)), c + Offset(-rx * 0.02f, ry * 0.06f)) }) { path.reset(); val f = c + Offset(-rx * 0.02f, ry * 0.06f); path.moveTo(f.x, f.y - r * 0.08f); path.cubicTo(f.x - r * 0.20f, f.y - r * 0.38f, f.x - r * 0.58f, f.y - r * 0.28f, f.x - r * 0.54f, f.y + r * 0.04f); path.cubicTo(f.x - r * 0.50f, f.y + r * 0.34f, f.x - r * 0.16f, f.y + r * 0.30f, f.x, f.y + r * 0.10f); path.close(); drawPath(path, FIN); for (k in -1..1) drawLine(FIN2, f + Offset(-r * 0.14f, k * r * 0.05f), f + Offset(-r * 0.42f, k * r * 0.13f), r * 0.035f, StrokeCap.Round) }
        }
    }

    /** Tout devant, sombre et rapide : deux ou trois coraux, seulement au ras du sol. */
    private fun DrawScope.front(left: Float, u: Float, base: Float) {
        val s = left * 1.55f; val step = 9f; val i0 = floor(s / step).toInt() - 1
        for (i in i0..i0 + (size.width / (u * step)).toInt() + 3) { val a = wave(i, 61); coral((i * step - s + 3f * a) * u, size.height + 0.35f * u, (1.0f + 0.35f * a) * u, Color(0xFF232A47)) }
    }

    private companion object {
        val FOAM = Color(0xFFE4FFF6); val GLOW = Color(0xFFFFE98A); val PEARL = Color(0xFFFFDCE8); val FIN = Color(0xFF7A58B4); val FIN2 = Color(0xFF5F4394); val CREAM = Color(0xFFFFF1CF); val CREAM2 = Color(0xFFF3DDB4)
        val ROCK = listOf(Color(0xFF8A6A6C), Color(0xFF7C6470), Color(0xFF96735F))
        val SPOTS = arrayOf(floatArrayOf(-0.74f, -0.14f, 0.17f), floatArrayOf(-0.46f, -0.60f, 0.20f), floatArrayOf(-0.08f, -0.74f, 0.13f), floatArrayOf(-0.24f, -0.34f, 0.10f), floatArrayOf(0.18f, -0.84f, 0.10f), floatArrayOf(0.52f, -0.72f, 0.09f), floatArrayOf(-0.62f, -0.40f, 0.09f))
    }
}
