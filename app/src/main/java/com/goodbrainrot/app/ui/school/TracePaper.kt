package com.goodbrainrot.app.ui.school

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.ui.CutPaper
import com.goodbrainrot.app.ui.drawSparkle
import com.goodbrainrot.app.ui.quizPaper
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// ===========================================================================
// La feuille où l'on trace : du papier bleu nuit, les lignes d'un cahier, la lettre en pâle. Une lumière arc-en-ciel suit le
// doigt, sème des étincelles et joue une petite gamme ; la lettre finie se met à danser.
// ===========================================================================

internal val NightPaper = Color(0xFF2B2A6B)
private val Rainbow = listOf(Color(0xFFFF8FB8), Color(0xFFFFC37A), Color(0xFFFFEE8C), Color(0xFF9CF2BE), Color(0xFF8ED3FF), Color(0xFFC3A4FF), Color(0xFFFF8FB8))
/** Une gamme sans fausse note, qui monte puis redescend pendant qu'on trace. */
private val SCALE = doubleArrayOf(523.25, 587.33, 659.25, 783.99, 880.0, 1046.5, 1174.66, 1318.51, 1174.66, 1046.5, 880.0, 783.99, 659.25, 587.33)
private const val NOTE_EVERY = 15f

/** Où la lettre est posée : un point (x, y) du tracé est dessiné en ([ox] + x·[k], [oy] + y·[k]). */
internal class Placing(val k: Float, val ox: Float, val oy: Float)

/** Centre la lettre dans [area], marges comprises. */
internal fun place(g: Glyphs.Glyph, area: Rect, margin: Float = 21f): Placing {
    val w = g.right - g.left + 2 * margin; val h = g.boxBottom - g.boxTop + 2 * margin
    val k = min(area.width / w, area.height / h)
    return Placing(k, area.center.x - (g.left + g.right) / 2f * k, area.center.y - (g.boxTop + g.boxBottom) / 2f * k)
}

/** Trace [path] avec les [n] premiers points de la ligne ([d] : jusqu'à ce chemin). [warp] déforme chaque point. */
private fun Path.addStroke(s: Glyphs.Stroke, d: Float, p: Placing, warp: ((Float, Float) -> Offset)?) {
    fun at(x: Float, y: Float) = (warp?.invoke(x, y) ?: Offset(x, y)).let { Offset(p.ox + it.x * p.k, p.oy + it.y * p.k) }
    val last = (d / s.step).toInt().coerceIn(0, s.n - 1)
    at(s.x[0], s.y[0]).let { moveTo(it.x, it.y) }
    for (i in 1..last) at(s.x[i], s.y[i]).let { lineTo(it.x, it.y) }
    at(s.xAt(d), s.yAt(d)).let { lineTo(it.x + 0.01f, it.y) }
}

/** Lettre posée à plat (tableau des lettres, autocollants) : en arc-en-ciel si elle est [done], sinon en pointillé pâle. */
internal fun DrawScope.flatGlyph(g: Glyphs.Glyph, area: Rect, done: Boolean, ink: Color = Color(0xFF3A1D5C), margin: Float = 12f) {
    val p = place(g, area, margin)
    if (done) { inkGlyph(g, p, area, ink = ink); return }
    lineGlyph(g, p, Color(0x2E3A1D5C), 16f)
    // de vrais points : un trait en pointillé coûte cher à dessiner quand tout l'alphabet est affiché
    val dots = ArrayList<Offset>(80)
    for (s in g.strokes) if (!s.dot) { var d = 0f; while (d <= s.len) { dots.add(Offset(p.ox + s.xAt(d) * p.k, p.oy + s.yAt(d) * p.k)); d += 8f } }
    drawPoints(dots, PointMode.Points, Color(0xFF8F84A8), 3.2f * p.k, StrokeCap.Round)
}

/** D'une seule couleur, d'un trait large de [weight]. */
internal fun DrawScope.lineGlyph(g: Glyphs.Glyph, p: Placing, color: Color, weight: Float) {
    val path = Path().apply { for (s in g.strokes) if (!s.dot) addStroke(s, s.len, p, null) }
    drawPath(path, color, style = Stroke(weight * p.k, cap = StrokeCap.Round, join = StrokeJoin.Round))
    for (s in g.strokes) if (s.dot) drawCircle(color, weight * p.k * 0.55f, Offset(p.ox + s.x[0] * p.k, p.oy + s.y[0] * p.k))
}

/** En autocollant arc-en-ciel : liseré blanc, contour violet nuit. [plain] : un signe, d'une couleur unie. */
internal fun DrawScope.inkGlyph(g: Glyphs.Glyph, p: Placing, area: Rect, plain: Boolean = false, ink: Color = Color(0xFF3A1D5C)) {
    val path = Path().apply { for (s in g.strokes) if (!s.dot) addStroke(s, s.len, p, null) }
    val dots = g.strokes.filter { it.dot }.map { Offset(p.ox + it.x[0] * p.k, p.oy + it.y[0] * p.k) }
    fun ink(width: Float, color: Color) {
        drawPath(path, color, style = Stroke(width * p.k, cap = StrokeCap.Round, join = StrokeJoin.Round))
        for (d in dots) drawCircle(color, width * p.k * 0.55f, d)
    }
    ink(26f, Color.White); ink(21f, ink)
    if (plain) { ink(14f, Color(0xFFFFD45E)); return }
    val brush = Brush.linearGradient(Rainbow, Offset(area.right, area.top), Offset(area.left, area.bottom))
    drawPath(path, brush, style = Stroke(14f * p.k, cap = StrokeCap.Round, join = StrokeJoin.Round))
    for (d in dots) drawCircle(brush, 7.7f * p.k, d)
}

/** Les étincelles : elles naissent sous le doigt, flottent, retombent et s'éteignent. */
internal class Sparks {
    private val n = 220
    private val x = FloatArray(n); private val y = FloatArray(n); private val vx = FloatArray(n); private val vy = FloatArray(n)
    private val life = FloatArray(n); private val full = FloatArray(n) { 1f }; private val big = FloatArray(n); private val tint = IntArray(n)
    private var next = 0
    private val rnd = Random(5)

    fun add(px: Float, py: Float, u: Float, speed: Float = 1f) {
        val i = next; next = (next + 1) % n
        val a = rnd.nextFloat() * 6.283f; val v = u * (12f + 46f * rnd.nextFloat()) * speed
        x[i] = px; y[i] = py; vx[i] = cos(a) * v; vy[i] = sin(a) * v - u * 14f
        full[i] = 0.5f + 0.7f * rnd.nextFloat(); life[i] = full[i]; big[i] = u * (1.6f + 4.2f * rnd.nextFloat()); tint[i] = rnd.nextInt(Rainbow.size)
    }

    fun step(dt: Float, u: Float) {
        for (i in 0 until n) if (life[i] > 0f) {
            life[i] -= dt; x[i] += vx[i] * dt; y[i] += vy[i] * dt
            val drag = exp(-1.8f * dt); vx[i] *= drag; vy[i] = vy[i] * drag + u * 34f * dt
        }
    }

    fun draw(scope: DrawScope) = with(scope) {
        for (i in 0 until n) if (life[i] > 0f) {
            val f = life[i] / full[i]
            drawSparkle(Offset(x[i], y[i]), big[i] * (0.35f + 0.65f * f) * (0.75f + 0.25f * sin(life[i] * 26f + i)), (if (i % 3 == 0) Color.White else Rainbow[tint[i]]).copy(alpha = min(1f, f * 1.8f)))
        }
    }
}

/**
 * [settle] (0 à 1) : la lettre finie laisse la moitié de la feuille à son image (en bas, ou à droite sur une feuille large).
 * [living] : qui sort de la lettre une fois finie (personne : elle danse, c'est tout). [onDone] : le dernier trait vient d'être fini.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun TracePaper(tracer: Tracer, living: Living?, settle: () -> Float, modifier: Modifier, onDone: () -> Unit) {
    val context = LocalContext.current
    val glyph = tracer.glyph
    val tell by rememberUpdatedState(onDone)
    val guest by rememberUpdatedState(living)
    val sparks = remember(tracer) { Sparks() }
    val clock = remember(tracer) { mutableFloatStateOf(0f) }
    // tout ce qui bouge est lu pendant le dessin, relancé à chaque image par l'horloge
    val m = remember(tracer) { TraceMoves() }
    LaunchedEffect(tracer) {
        var last = withFrameNanos { it }; val t0 = last
        while (true) withFrameNanos { t ->
            val dt = ((t - last) / 1e9f).coerceIn(0f, 0.05f); last = t
            sparks.step(dt, m.unit)
            m.hint = max(0f, m.hint - dt)
            clock.floatValue = (t - t0) / 1e9f
        }
    }
    val shape = remember { CutPaper(13, 34.dp) }
    Canvas(
        modifier.quizPaper(13, 34.dp, color = NightPaper, lift = 7.dp).clip(shape)
            .pointerInput(tracer) {
                val before = HashMap<PointerId, Offset>()
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        for (c in event.changes) {
                            if (!c.pressed) { before.remove(c.id); continue }
                            if (tracer.finished) { before[c.id] = c.position; continue }
                            val p = place(glyph, area(size.width.toFloat(), size.height.toFloat(), 0f))
                            val tol = (34.dp.toPx() / p.k).coerceIn(15f, 22f)
                            fun gx(o: Offset) = (o.x - p.ox) / p.k
                            fun gy(o: Offset) = (o.y - p.oy) / p.k
                            val from = before[c.id]
                            // posé loin de la lumière : le point de départ se fait remarquer
                            if (from == null && !tracer.near(gx(c.position), gy(c.position), tol)) m.hint = 1.2f
                            val stops = c.historical.map { it.position } + c.position
                            var at = from ?: c.position
                            for (to in stops) {
                                val steps = max(1, (hypot(to.x - at.x, to.y - at.y) / (4f * p.k)).toInt())
                                for (i in 1..steps) {
                                    if (tracer.finished) break
                                    val o = at + (to - at) * (i / steps.toFloat())
                                    val was = tracer.done; val on = tracer.stroke
                                    val ended = tracer.follow(gx(o), gy(o), tol)
                                    if (tracer.done > was || ended) {
                                        m.touched = clock.floatValue
                                        val s = glyph.strokes[on]
                                        val d = if (ended) s.len else tracer.done
                                        val sx = p.ox + s.xAt(d) * p.k; val sy = p.oy + s.yAt(d) * p.k
                                        m.moved += if (ended) 0f else d - was
                                        repeat(if (ended) 16 else 2) { sparks.add(sx, sy, p.k, if (ended) 1.8f else 1f) }
                                        if (m.moved > NOTE_EVERY) { m.moved = 0f; SoundEngine.playXylo(SCALE[m.note++ % SCALE.size], 420, 0.30f) }
                                    }
                                    if (ended) {
                                        Haptics.tap(context)
                                        SoundEngine.playXylo(1046.5 * (if (on % 2 == 0) 1.0 else 1.25), 700, 0.6f)
                                        m.endedAt[on] = clock.floatValue
                                        if (tracer.finished) {
                                            m.danceAt = clock.floatValue; m.film = guest?.let { Film(it, glyph) }
                                            for (st in glyph.strokes) for (j in 0 until st.n step 5) sparks.add(p.ox + st.x[j] * p.k, p.oy + st.y[j] * p.k, p.k, 2f)
                                            tell()
                                        }
                                    }
                                }
                                at = to
                            }
                            before[c.id] = c.position
                            c.consume()
                        }
                    }
                }
            }
    ) {
        val t = clock.floatValue
        val q = settle()
        val p = place(glyph, area(size.width, size.height, q))
        m.unit = p.k
        night(t, p, glyph, q)
        val dance = if (m.danceAt < 0f) -1f else (t - m.danceAt)
        val dancing = dance in 0f..DANCE_S || q > 0f
        val warp: ((Float, Float) -> Offset)? = if (!dancing) null else dancer(glyph, dance)
        val body = 12.5f * p.k

        // le chemin : un large ruban pâle, et des petits points au milieu
        if (!tracer.finished) {
            for ((i, s) in glyph.strokes.withIndex()) if (i >= tracer.stroke) {
                if (s.dot) { drawCircle(Color.White, body * 0.75f, p.at(s, 0f), alpha = 0.20f); continue }
                val path = Path().apply { addStroke(s, s.len, p, null) }
                drawPath(path, Color.White, alpha = if (i == tracer.stroke) 0.22f else 0.13f, style = Stroke(body * 1.45f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(path, Color.White, alpha = if (i == tracer.stroke) 0.75f else 0.35f,
                    style = Stroke(1.7f * p.k, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f, 6.5f * p.k))))
            }
        }

        // la lumière
        val lit = Path(); val dots = ArrayList<Offset>()
        for ((i, s) in glyph.strokes.withIndex()) {
            if (i > tracer.stroke || i == tracer.stroke && (s.dot || tracer.done <= 0f)) continue
            if (s.dot) dots.add((warp?.invoke(s.x[0], s.y[0]) ?: Offset(s.x[0], s.y[0])).let { Offset(p.ox + it.x * p.k, p.oy + it.y * p.k) })
            else lit.addStroke(s, if (i < tracer.stroke) s.len else tracer.done, p, warp)
        }
        val brush = rainbow(t, p)
        // la lettre partie en promenade : le film prend sa place, puis elle se rallume
        val film = m.film
        val glowing = if (film == null || dance < DANCE_S || q > 0f) 1f else film(film, dance - DANCE_S, p, brush, sparks)
        if (glowing > 0f && (!lit.isEmpty || dots.isNotEmpty())) {
            val flash = if (dance in 0f..0.5f) 1f - dance * 2f else 0f
            val beat = 1f + 0.06f * sin(t * 5f) + 0.5f * flash
            fun glow(width: Float, a: Float, mode: BlendMode = BlendMode.SrcOver) {
                val alpha = a * glowing
                drawPath(lit, brush, alpha, Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round), blendMode = mode)
                for (d in dots) drawCircle(brush, width * 0.6f, d, alpha, blendMode = mode)
            }
            // un halo doux : des traits de plus en plus fins, presque transparents, qui s'additionnent
            for (j in 0..6) glow(body * (3.0f - 0.29f * j) * beat, 0.035f + 0.012f * j, BlendMode.Plus)
            glow(body, 1f)
            drawPath(lit, Color.White, 0.72f * glowing, Stroke(body * 0.24f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            for (d in dots) drawCircle(Color.White, body * 0.20f, d, 0.85f * glowing)
            if (flash > 0f) drawPath(lit, Color.White, flash * 0.8f, Stroke(body * 1.1f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }

        if (!tracer.finished) {
            val s = glyph.strokes[tracer.stroke]
            val tip = p.at(s, tracer.done)
            val idle = t - max(m.touched, m.endedAt.values.maxOrNull() ?: 0f)
            // les départs suivants, numérotés d'un petit rond ; celui de maintenant bat comme un cœur
            for (i in glyph.strokes.indices) if (i > tracer.stroke) {
                val o = p.at(glyph.strokes[i], 0f)
                if (hypot(o.x - tip.x, o.y - tip.y) > 12f * p.k) startDot(o, 4.2f * p.k, i + 1, false)
            }
            val fresh = tracer.done <= 0f
            val pulse = 1f + 0.13f * sin(t * 5.5f) + 0.45f * abs(sin(m.hint * PI.toFloat() * 2.5f)) * min(1f, m.hint * 2f)
            if (fresh) {
                drawCircle(Color(0xFFFFE27A), 13f * p.k * pulse, tip, 0.20f)
                startDot(tip, 7.2f * p.k * pulse, tracer.stroke + 1, true)
            }
            // personne ne trace : une lueur montre le chemin, encore et encore
            if (!s.dot && (idle > 1.1f || m.hint > 0f)) {
                val left = s.len - tracer.done; val lap = left + 55f
                val head = ((idle - 1.1f).coerceAtLeast(0f) * 62f) % lap
                for (j in 0..17) {
                    val d = head - j * 2.1f
                    if (d < 0f || d > left) continue
                    val f = 1f - j / 18f
                    drawCircle(Color(0xFFFFF0B8), (5.2f * f + 0.6f) * p.k, p.at(s, tracer.done + d), 0.17f * f, blendMode = BlendMode.Plus)
                }
            }
            // la lumière au bout du trait
            if (!fresh) {
                val r = body * (1.6f + 0.15f * sin(t * 17f))
                drawCircle(Brush.radialGradient(0f to Color(0xE6FFFFFF), 0.28f to Color(0x80FFF3C4), 0.6f to Color(0x26FFE9A0), 1f to Color.Transparent, center = tip, radius = r), r, tip)
                for (j in 0..1) drawSparkle(tip, body * (1.45f - 0.45f * j) * (0.85f + 0.15f * sin(t * 13f + j * 2f)), Color.White.copy(alpha = 0.95f - 0.4f * j))
            }
        }
        sparks.draw(this)
    }
}

/** L'arc-en-ciel glisse lentement le long de la lettre. */
private fun rainbow(t: Float, p: Placing): Brush {
    val span = 150f * p.k; val slide = (t * 0.22f % 1f) * span
    return Brush.linearGradient(Rainbow, Offset(p.ox + slide, p.oy + slide), Offset(p.ox + slide + span * 0.7f, p.oy + slide + span * 0.7f), androidx.compose.ui.graphics.TileMode.Repeated)
}

private class TraceMoves {
    var film: Film? = null
    var unit = 1f; var hint = 0f; var touched = 0f; var moved = 0f; var note = 0; var danceAt = -1f
    val endedAt = HashMap<Int, Float>()
}

private fun Placing.at(s: Glyphs.Stroke, d: Float) = Offset(ox + s.xAt(d) * k, oy + s.yAt(d) * k)

/** Toute la feuille, ou (la lettre finie, [q] → 1) la moitié du haut, ou de gauche si la feuille est large. */
private fun area(w: Float, h: Float, q: Float): Rect {
    val air = h * 0.05f           // de quoi sauter pendant la danse
    return if (w > h) Rect(0f, air, w * (1f - 0.52f * q), h) else Rect(0f, air, w, h * (1f - 0.50f * q))
}

/** La danse : la lettre s'accroupit, saute deux fois et se balance sur sa base, puis continue d'onduler à peine. */
private fun dancer(g: Glyphs.Glyph, t: Float): (Float, Float) -> Offset {
    val force = if (t < DANCE_S) sin((t / DANCE_S).coerceIn(0f, 1f) * PI.toFloat()).coerceAtLeast(0.18f) else 0.18f
    val hop = if (t < DANCE_S) abs(sin(t / DANCE_S * 2f * PI.toFloat())) else 0f
    val squash = 0.11f * force * cos(t / DANCE_S * 4f * PI.toFloat())
    val cx = (g.left + g.right) / 2f; val foot = max(Glyphs.BASE, g.bottom); val tall = foot - g.top
    return { x, y ->
        val up = (foot - y) / tall
        val sway = sin(t * 7.5f - up * 1.5f) * 11f * force * up
        Offset(cx + (x - cx) * (1f + squash) + sway, foot - (foot - y) * (1f - squash) - hop * 13f)
    }
}

/** Le fond : des étoiles qui scintillent, et les lignes du cahier. */
private fun DrawScope.night(t: Float, p: Placing, g: Glyphs.Glyph, q: Float) {
    drawRect(Brush.radialGradient(listOf(Color(0xFF4A46A8), Color(0xFF312F7A), Color(0xFF232258)), Offset(size.width * 0.5f, size.height * 0.4f), max(size.width, size.height) * 0.75f))
    // hachures de crayon
    val u = 1.dp.toPx()
    for (i in 0 until 26) {
        val x = size.width * ((i * 0.137f) % 1f); val y = size.height * ((i * 0.311f) % 1f); val l = (40 + 23 * (i % 5)) * u
        drawLine(Color.White, Offset(x, y), Offset(x + l, y - l * 0.35f), 2.2f * u, StrokeCap.Round, alpha = 0.035f)
    }
    for (i in 0 until 34) {
        val x = size.width * ((i * 0.618034f + 0.07f) % 1f); val y = size.height * ((i * 0.381966f * 1.7f + 0.03f) % 1f)
        val tw = 0.5f + 0.5f * sin(t * (0.9f + 0.13f * (i % 7)) + i * 1.7f)
        if (i % 5 == 0) drawSparkle(Offset(x, y), (2.5f + 3f * tw) * u, Color(0xFFFFF3C4).copy(alpha = 0.25f + 0.45f * tw))
        else drawCircle(Color.White, (0.8f + 0.7f * tw) * u, Offset(x, y), 0.20f + 0.35f * tw)
    }
    val fade = 1f - q
    if (fade <= 0f) return
    fun line(y: Float, a: Float, dash: Boolean, c: Color = Color(0xFFBFD0FF)) = drawLine(
        c, Offset(16 * u, p.oy + y * p.k), Offset(size.width - 16 * u, p.oy + y * p.k), 1.6f * u, StrokeCap.Round, alpha = a * fade,
        pathEffect = if (dash) PathEffect.dashPathEffect(floatArrayOf(7 * u, 8 * u)) else null
    )
    line(Glyphs.BASE, 0.75f, false, Color(0xFFFF9DBD))
    if (g.small) line(Glyphs.X_HEIGHT, 0.45f, true) else line(0f, 0.45f, true)
}

/** Le départ d'un trait : un rond et son numéro d'ordre. */
private fun DrawScope.startDot(c: Offset, r: Float, number: Int, now: Boolean) {
    if (now) drawCircle(Color.White, r, c)
    drawCircle(if (now) Color(0xFFFFB31F) else Color(0xFF7F7BD0), r * (if (now) 0.84f else 1f), c)
    // le chiffre, tracé avec les mêmes lettres que le reste
    val g = Glyphs.of("$number") ?: return
    val p = place(g, Rect(c, r * 0.86f), 8f)
    val path = Path().apply { for (s in g.strokes) addStroke(s, s.len, p, null) }
    drawPath(path, Color.White, style = Stroke(17f * p.k, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
