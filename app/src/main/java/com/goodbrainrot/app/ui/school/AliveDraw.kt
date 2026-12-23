package com.goodbrainrot.app.ui.school

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

// Le film d'une lettre qui prend vie, dessiné sur la feuille de TracePaper. Les durées sont en secondes.

internal const val DANCE_S = 1.15f       // la lettre danse
internal const val MORPH_S = 1.05f       // la ligne de lumière change de forme
internal const val HELLO_S = 1.55f       // il est là, son nom est dit
internal const val BACK_S = 0.45f        // la lettre se rallume

/** Durée totale du film, danse comprise. */
internal fun filmSeconds(l: Living?): Float = if (l == null) DANCE_S else DANCE_S + MORPH_S + HELLO_S + l.being.gait.seconds + BACK_S

private fun smooth(x: Float): Float { val t = x.coerceIn(0f, 1f); return t * t * (3f - 2f * t) }

/** [spineOf] : la ligne du corps d'une bête-ligne, la tête d'abord, dans le repère du tracé. */
internal class Film(val living: Living, glyph: Glyphs.Glyph) {
    val line = living.being.gait == Gait.SLITHER
    /** Le tracé de l'enfant EST le corps : rien à transformer. */
    val native = line && living.being.key == "snake" && glyph.strokes.size == 1 && glyph.text.uppercase() in "SЗ"
    val crawl: Crawl?
    private val n = if (line) 110 else Contours.POINTS
    // d'où part chaque point de la nouvelle forme : le trait (piece) et sa place dessus
    private val from = arrayOfNulls<Offset>(n); val piece = IntArray(n)

    init {
        val strokes = glyph.strokes.filter { !it.dot }.ifEmpty { glyph.strokes }
        val total = strokes.sumOf { it.len.toDouble() }.toFloat().coerceAtLeast(1f)
        var k = 0; var before = 0f
        for (i in 0 until n) {
            val d = total * i / (n - 1)
            while (k < strokes.size - 1 && d > before + strokes[k].len) { before += strokes[k].len; k++ }
            from[i] = Offset(strokes[k].xAt(d - before), strokes[k].yAt(d - before)); piece[i] = k
        }
        crawl = if (!line) null else {
            val x = FloatArray(n); val y = FloatArray(n)
            val cx = (glyph.left + glyph.right) / 2f
            if (native) for (i in 0 until n) { x[i] = from[i]!!.x; y[i] = from[i]!!.y }
            else for (i in 0 until n) { val u = i / (n - 1f); x[i] = cx + 52f - 104f * u; y[i] = 74f + 15f * sin(u * 2.6f * PI.toFloat() + 0.4f) }
            Crawl(even(x, y).first, even(x, y).second, 330f)
        }
    }

    val size get() = n
    fun source(i: Int) = from[i]!!

    /** Points à égale distance le long d'une ligne. */
    private fun even(x: FloatArray, y: FloatArray): Pair<FloatArray, FloatArray> {
        val at = FloatArray(x.size); for (i in 1 until x.size) at[i] = at[i - 1] + kotlin.math.hypot(x[i] - x[i - 1], y[i] - y[i - 1])
        val ox = FloatArray(x.size); val oy = FloatArray(x.size); var s = 0
        for (i in x.indices) {
            val d = at.last() * i / (x.size - 1)
            while (s < x.size - 2 && at[s + 1] < d) s++
            val u = ((d - at[s]) / (at[s + 1] - at[s]).coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
            ox[i] = x[s] + (x[s + 1] - x[s]) * u; oy[i] = y[s] + (y[s + 1] - y[s]) * u
        }
        return ox to oy
    }
}

/**
 * Dessine l'instant [t] (depuis la fin de la danse) ; [lit] : le pinceau arc-en-ciel de la lettre. Renvoie la force à laquelle la
 * lettre elle-même doit être dessinée (0 pendant le film, puis elle se rallume).
 */
internal fun DrawScope.film(f: Film, t: Float, p: Placing, lit: Brush, sparks: Sparks): Float {
    val b = f.living.being
    val w = size.width; val h = size.height
    val side = min(min(w, h) * 0.74f, 430f * density)
    val c = Offset(w / 2f, h * 0.52f)
    val body = 12.5f * p.k
    val hello = t - MORPH_S
    val go = ((hello - HELLO_S) / b.gait.seconds).coerceIn(0f, 1f)
    if (go >= 1f) return smooth((hello - HELLO_S - b.gait.seconds) / BACK_S)

    // 1. la ligne de lumière quitte la lettre et dessine la nouvelle forme
    if (hello < 0.35f && !f.native) {
        val e = t / MORPH_S; val n = f.size
        val pts = Array(n) { i ->
            val k = smooth(e * 1.55f - 0.55f * i / n)
            val a = f.source(i).let { Offset(p.ox + it.x * p.k, p.oy + it.y * p.k) }
            val z = if (f.line) f.crawl!!.at(i, 0f).let { Offset(p.ox + it.x * p.k, p.oy + it.y * p.k) } else Offset(c.x + f.living.x[i] * side, c.y + f.living.y[i] * side)
            // elle tourbillonne en chemin
            val d = z - a; val curl = sin(k * PI.toFloat()) * 0.34f
            Offset(a.x + d.x * k - d.y * curl, a.y + d.y * k + d.x * curl)
        }
        val path = Path()
        val joined = e >= 0.97f
        for (i in 0 until n) if (i == 0 || !joined && f.piece[i] != f.piece[i - 1]) path.moveTo(pts[i].x, pts[i].y) else path.lineTo(pts[i].x, pts[i].y)
        if (joined && !f.line) path.close()
        val fade = 1f - smooth(hello / 0.35f)
        val thick = body * (1f - 0.45f * smooth(e))
        fun s(k: Float) = Stroke(thick * k, cap = StrokeCap.Round, join = StrokeJoin.Round)
        for (j in 0..5) drawPath(path, lit, (0.04f + 0.014f * j) * fade, s(3f - 0.34f * j), blendMode = BlendMode.Plus)
        drawPath(path, lit, fade, s(1f)); drawPath(path, Color.White, 0.75f * fade, s(0.35f))
        if (e < 1f) for (q in 0..2) { val o = pts[((e * 7.3f + q * 0.37f) % 1f * (n - 1)).toInt()]; sparks.add(o.x, o.y, p.k, 1.2f) }
    }
    if (hello < 0f && !f.native) return 0f

    // 2. le voilà : il apparaît, se secoue, puis s'en va
    val show = if (f.native) smooth(t / MORPH_S) else smooth(hello / 0.30f)
    if (f.line) {
        val crawl = f.crawl!!
        val away = crawl.leaves((w - p.ox) / p.k + 26f)
        val at = Array(crawl.size) { i -> crawl.at(i, away * (go * go * 0.35f + go * 0.65f)).let { Offset(p.ox + it.x * p.k, p.oy + it.y * p.k) } }
        if (b.key == "snake") snake(at, body * 1.05f, show, hello.coerceAtLeast(0f)) else caterpillar(at, body * 1.15f, show, hello)
        return if (f.native) 1f - show else 0f
    }
    val reach = Offset(w / 2f / side + 0.62f, h * 0.52f / side + 0.62f)
    val o = pose(b, hello, go, reach)
    val grounded = b.gait != Gait.FLY && b.gait != Gait.SWIM && b.gait != Gait.PULSE
    val floor = f.living.y.max()
    if (grounded) {
        val sw = side * 0.62f * o.sx * (1f + o.dy * 0.8f).coerceIn(0.3f, 1f)
        if (b.gait != Gait.LAUNCH || go < 0.32f) drawOval(Color(0xFF14123A), Offset(c.x + o.dx * side - sw / 2f, c.y + (floor - 0.03f) * side), Size(sw, side * 0.09f), alpha = 0.40f * show)
    }
    if (go > 0f) when (b.gait) {
        Gait.LAUNCH -> repeat(4) { sparks.add(c.x + o.dx * side, c.y + (o.dy + floor * 0.95f) * side, p.k, 1.7f) }
        Gait.DRIVE -> if (go > 0.18f) sparks.add(c.x + (o.dx + (if (b.left) 0.42f else -0.42f)) * side, c.y + floor * 0.85f * side, p.k, 1.1f)
        Gait.FLY -> sparks.add(c.x + o.dx * side, c.y + o.dy * side, p.k, 0.9f)
        else -> {}
    }
    val img = f.living.image ?: return 0f
    val pop = 0.80f + 0.20f * smooth(hello / 0.22f) + 0.10f * sin((hello / 0.40f).coerceIn(0f, 1f) * PI.toFloat())
    withTransform({
        translate(c.x + o.dx * side, c.y + o.dy * side)
        // debout sur ses pieds : il s'écrase vers le sol ; ce qui roule ou vole tourne sur son centre
        rotate(o.turn, if (b.gait == Gait.WADDLE || b.gait == Gait.SAIL) Offset(0f, floor * side) else Offset.Zero)
        scale(o.sx * pop, o.sy * pop, Offset(0f, if (grounded && b.gait != Gait.ROLL) floor * side else 0f))
    }) {
        drawImage(img, dstOffset = IntOffset((-side / 2f).toInt(), (-side / 2f).toInt()), dstSize = IntSize(side.toInt(), side.toInt()), alpha = show, filterQuality = FilterQuality.Medium)
    }
    return 0f
}

private val Ink = Color(0xFF3A2228)
private val SnakeSpots = listOf(Color(0xFFFF7FA6), Color(0xFFFFC93D), Color(0xFF6FB7FF), Color(0xFFFF9A5A), Color(0xFFC79BFF))

/** Yeux, joues et sourire, toujours à l'endroit. */
private fun DrawScope.face(c: Offset, r: Float, blink: Boolean, a: Float) {
    for (s in listOf(-1f, 1f)) {
        val e = Offset(c.x + s * r * 0.42f, c.y - r * 0.12f)
        if (blink) drawLine(Ink, Offset(e.x - r * 0.15f, e.y), Offset(e.x + r * 0.15f, e.y), r * 0.10f, StrokeCap.Round, alpha = a)
        else { drawCircle(Ink, r * 0.175f, e, a); drawCircle(Color.White, r * 0.06f, Offset(e.x - r * 0.05f, e.y - r * 0.07f), a) }
        drawOval(Color(0xFFFF9E9E), Offset(c.x + s * r * 0.68f - r * 0.18f, c.y + r * 0.10f), Size(r * 0.36f, r * 0.24f), alpha = 0.65f * a)
    }
    drawArc(Ink, 20f, 140f, false, Offset(c.x - r * 0.18f, c.y + r * 0.02f), Size(r * 0.36f, r * 0.30f), a, Stroke(r * 0.09f, cap = StrokeCap.Round))
}

/** Le serpent : un corps rond qui s'affine vers la queue, des taches de couleur, une langue qui goûte l'air. [at] : la tête d'abord. */
private fun DrawScope.snake(at: Array<Offset>, thick: Float, show: Float, t: Float) {
    val n = at.size
    fun r(i: Int): Float { val u = i / (n - 1f); return thick * (0.45f + 0.20f * show) * (1f - 0.80f * u.pow(2.6f)) * (0.90f + 0.10f * min(1f, u * 8f)) }
    for (i in n - 1 downTo 0) drawCircle(Color.White, r(i) + thick * 0.24f, at[i], show)
    for (i in n - 1 downTo 0) drawCircle(Ink, r(i) + thick * 0.11f, at[i], show)
    for (i in n - 1 downTo 0) drawCircle(lerp(Color(0xFF63C58A), Color(0xFF8BE08F), 1f - i / (n - 1f)), r(i), at[i], show)
    // un reflet le long du dos
    for (i in n - 1 downTo 0 step 2) drawCircle(Color.White, r(i) * 0.26f, Offset(at[i].x - r(i) * 0.30f, at[i].y - r(i) * 0.42f), 0.16f * show)
    for (i in 14 until n - 8 step 9) drawCircle(SnakeSpots[(i / 9) % SnakeSpots.size], r(i) * 0.44f, at[i], show)
    val h = at[0]; val dir = (at[0] - at[4]).let { atan2(it.y, it.x) }
    val hr = thick * 1.28f; val c = Offset(h.x + cos(dir) * hr * 0.30f, h.y + sin(dir) * hr * 0.30f - hr * 0.10f)
    // la langue sort par à-coups
    val lick = ((sin(t * 7f) + 0.2f) * (if (t % 1.6f < 0.8f) 1f else 0f)).coerceIn(0f, 1f) * show
    if (lick > 0.02f) rotate(dir * 180f / PI.toFloat(), c) {
        val end = c.x + hr * (0.95f + 0.75f * lick)
        drawLine(Color(0xFFFF4F7B), Offset(c.x + hr * 0.7f, c.y + hr * 0.2f), Offset(end, c.y + hr * 0.2f), hr * 0.13f, StrokeCap.Round)
        for (s in listOf(-1f, 1f)) drawLine(Color(0xFFFF4F7B), Offset(end, c.y + hr * 0.2f), Offset(end + hr * 0.22f, c.y + hr * (0.2f + 0.16f * s)), hr * 0.10f, StrokeCap.Round)
    }
    fun oval(k: Float, col: Color) = drawOval(col, Offset(c.x - hr * 1.10f - k, c.y - hr * 0.92f - k), Size(hr * 2.2f + 2 * k, hr * 1.84f + 2 * k), alpha = show)
    oval(thick * 0.24f, Color.White); oval(thick * 0.11f, Ink); oval(0f, Color(0xFFD9EE7A))
    drawOval(Color.White, Offset(c.x - hr * 0.62f, c.y - hr * 0.74f), Size(hr * 0.55f, hr * 0.24f), alpha = 0.45f * show)
    face(c, hr, t % 2.6f in 2.2f..2.33f, show)
}

/** La chenille : des boules qui se suivent et se soulèvent l'une après l'autre. */
private fun DrawScope.caterpillar(at: Array<Offset>, thick: Float, show: Float, t: Float) {
    val n = at.size; val balls = 8; val r = thick * 0.98f
    fun place(k: Int): Offset { val o = at[(k * (n - 1) / (balls - 1f)).toInt()]; return Offset(o.x, o.y - r * 0.38f * sin(t * 8f - k * 0.9f).coerceAtLeast(0f)) }
    for (k in balls - 1 downTo 0) drawCircle(Color.White, r * (if (k == 0) 1.40f else 1.18f), place(k), show)
    for (k in balls - 1 downTo 1) {
        val o = place(k)
        for (s in listOf(-1f, 1f)) drawCircle(Ink, r * 0.20f, Offset(o.x + s * r * 0.38f, o.y + r * 1.02f), show)
        drawCircle(Ink, r * 1.06f, o, show); drawCircle(if (k % 2 == 0) Color(0xFF9BE08A) else Color(0xFFFFD45E), r * 0.93f, o, show)
        drawCircle(Color.White, r * 0.22f, Offset(o.x - r * 0.32f, o.y - r * 0.40f), 0.45f * show)
    }
    val h = place(0); val hr = r * 1.18f
    for (s in listOf(-1f, 1f)) {
        val tip = Offset(h.x + s * hr * 0.62f, h.y - hr * (1.50f + 0.06f * sin(t * 9f + s)))
        drawLine(Ink, Offset(h.x + s * hr * 0.35f, h.y - hr * 0.8f), tip, hr * 0.13f, StrokeCap.Round, alpha = show); drawCircle(Ink, hr * 0.20f, tip, show); drawCircle(Color(0xFFFF8FA8), hr * 0.13f, tip, show)
    }
    drawCircle(Ink, hr * 1.10f, h, show); drawCircle(Color(0xFFFF9A6B), hr, h, show)
    drawCircle(Color.White, hr * 0.20f, Offset(h.x - hr * 0.42f, h.y - hr * 0.55f), 0.45f * show)
    face(h, hr, t % 2.4f in 2.0f..2.13f, show)
}
