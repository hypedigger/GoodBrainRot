package com.goodbrainrot.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Effets des pads (MPC) : onde de choc qui sort du pad, étincelles, halo coloré derrière la grille,
 * onde de basse pour la grosse caisse / 808, et traînée lumineuse sous le doigt quand on glisse.
 * Les coordonnées sont celles de la grille de pads (origine = coin haut-gauche de la grille).
 */
class PadHitFx(val idx: Int, val color: Color, val strength: Float, val bass: Boolean, val seed: Int, val startNs: Long)

class PadTrailPoint(val pos: Offset, val color: Color, val ns: Long)

class PadFxState(val cols: Int, val rows: Int) {
    internal val hits = mutableStateListOf<PadHitFx>()
    internal val trails = HashMap<Long, ArrayList<PadTrailPoint>>()
    internal var clock by mutableLongStateOf(0L)
    internal var alive by mutableStateOf(false)
    private var counter = 0

    fun hit(idx: Int, color: Color, strength: Float, bass: Boolean) {
        // toujours l'heure système (l'horloge d'animation est à l'arrêt entre deux coups)
        hits.add(PadHitFx(idx, color, strength, bass, counter++ * 7919 + 17, System.nanoTime()))
        if (hits.size > 32) hits.removeAt(0)
        alive = true
    }

    /** Doigt [id] posé / glissé en [pos] (px, repère de la grille) au-dessus d'un pad de couleur [color]. */
    fun move(id: Long, pos: Offset, color: Color, minStepPx: Float) {
        val pts = trails.getOrPut(id) { ArrayList() }
        val last = pts.lastOrNull()
        // un doigt immobile ne laisse pas de traînée (sinon une tache sous le doigt)
        if (last != null && (last.pos - pos).getDistance() < minStepPx) return
        pts.add(PadTrailPoint(pos, color, System.nanoTime()))
        alive = true
    }

    fun up(id: Long) { /* la traînée s'efface toute seule */ trails[id]?.let { if (it.isEmpty()) trails.remove(id) } }
}

private const val HIT_S = 0.62f
private const val TRAIL_S = 0.24f

/** Fait tourner l'horloge tant qu'il reste quelque chose à dessiner. */
@Composable
private fun PadFxClock(state: PadFxState) {
    LaunchedEffect(state.alive) {
        while (state.alive) {
            withFrameNanos {
                val now = System.nanoTime()
                state.clock = now
                state.hits.removeAll { (now - it.startNs) / 1e9f > HIT_S }
                val it = state.trails.entries.iterator()
                while (it.hasNext()) {
                    val e = it.next()
                    e.value.removeAll { p -> (now - p.ns) / 1e9f > TRAIL_S }
                    if (e.value.isEmpty()) it.remove()
                }
                if (state.hits.isEmpty() && state.trails.isEmpty()) state.alive = false
            }
        }
    }
}

private fun easeOut(x: Float): Float { val k = 1f - x.coerceIn(0f, 1f); return 1f - k * k * k }

private fun padRect(state: PadFxState, idx: Int, w: Float, h: Float, gap: Float): Rect {
    val cw = (w - gap * (state.cols - 1)) / state.cols
    val ch = (h - gap * (state.rows - 1)) / state.rows
    val col = idx % state.cols
    val row = idx / state.cols
    val l = col * (cw + gap)
    val t = row * (ch + gap)
    return Rect(l, t, l + cw, t + ch)
}

/**
 * Couche DERRIÈRE les pads : halo de couleur qui déborde dans les interstices, et onde de basse
 * (cercle qui traverse la grille) pour la grosse caisse et la 808.
 * [inset] = marge entre ce canevas et la grille (px).
 */
@Composable
fun PadGlowLayer(state: PadFxState, gapPx: Float, inset: Float, modifier: Modifier = Modifier) {
    PadFxClock(state)
    Canvas(modifier = modifier.fillMaxSize()) {
        val now = state.clock
        val gw = size.width - inset * 2
        val gh = size.height - inset * 2
        for (hfx in state.hits) {
            val t = ((now - hfx.startNs) / 1e9f).coerceAtLeast(0f)
            if (t > HIT_S) continue
            val r = padRect(state, hfx.idx, gw, gh, gapPx).translate(inset, inset)
            val c = r.center
            val k = (1f - t / 0.55f).coerceIn(0f, 1f)
            val radius = max(r.width, r.height) * (1.1f + 0.5f * easeOut(t / 0.3f))
            drawCircle(
                Brush.radialGradient(
                    listOf(hfx.color.copy(alpha = 0.55f * hfx.strength * k * k), Color.Transparent),
                    center = c, radius = radius
                ),
                radius = radius, center = c
            )
            if (hfx.bass) {
                val e = easeOut(t / HIT_S)
                val br = size.maxDimension * 0.95f * e
                val a = 0.5f * (1f - t / HIT_S)
                drawCircle(hfx.color.copy(alpha = a * 0.35f), radius = br, center = c, style = Stroke(22f * density * (1f - e) + 4f))
                drawCircle(Color.White.copy(alpha = a), radius = br, center = c, style = Stroke(2.5f * density))
            }
        }
    }
}

/**
 * Couche AU-DESSUS des pads : onde de choc autour du pad frappé, étincelles, traînées des doigts.
 * Ne capte aucun toucher.
 */
@Composable
fun PadFxLayer(state: PadFxState, gapPx: Float, inset: Float, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val now = state.clock
        val gw = size.width - inset * 2
        val gh = size.height - inset * 2
        val d = density
        for (hfx in state.hits) {
            val t = ((now - hfx.startNs) / 1e9f).coerceAtLeast(0f)
            if (t > HIT_S) continue
            val r = padRect(state, hfx.idx, gw, gh, gapPx).translate(inset, inset)
            drawShockwave(r, hfx, t, d)
            drawSparks(r, hfx, t, d)
        }
        for ((_, pts) in state.trails) drawTrail(pts, now, d)
    }
}

/** Deux anneaux arrondis qui sortent du pad, épais puis fins, et s'effacent. */
private fun DrawScope.drawShockwave(r: Rect, h: PadHitFx, t: Float, d: Float) {
    val ring = lerp(h.color, Color.White, 0.45f)
    for (k in 0..1) {
        val tk = t - k * 0.09f
        val life = 0.46f + k * 0.08f
        if (tk < 0f || tk > life) continue
        val e = easeOut(tk / life)
        val grow = (10f + (26f + 14f * h.strength) * e) * d
        val a = (1f - tk / life).let { it * it } * (if (k == 0) 1f else 0.5f)
        val rr = Rect(r.left - grow, r.top - grow, r.right + grow, r.bottom + grow)
        val cr = CornerRadius((16f * d) + grow)
        // halo large et doux, puis trait net
        drawRoundRect(h.color.copy(alpha = 0.30f * a), rr.topLeft, rr.size, cr, style = Stroke((16f * (1f - e) + 4f) * d))
        drawRoundRect(ring.copy(alpha = a), rr.topLeft, rr.size, cr, style = Stroke((5f * (1f - e) + 1.2f) * d))
    }
}

/** Étincelles en traits qui jaillissent des bords du pad. */
private fun DrawScope.drawSparks(r: Rect, h: PadHitFx, t: Float, d: Float) {
    val life = 0.5f
    if (t > life) return
    val rnd = Random(h.seed)
    val n = if (h.strength >= 1f) 12 else 8
    val e = easeOut(t / life)
    val a = 1f - t / life
    val hw = r.width / 2f
    val hh = r.height / 2f
    val c = r.center
    val core = lerp(h.color, Color.White, 0.7f)
    for (i in 0 until n) {
        val ang = (i * 2.0 * PI / n + rnd.nextDouble(-0.25, 0.25)).toFloat()
        val dx = cos(ang)
        val dy = sin(ang)
        // départ sur le bord du pad dans cette direction
        val edge = min(if (abs(dx) > 1e-3f) hw / abs(dx) else 1e9f, if (abs(dy) > 1e-3f) hh / abs(dy) else 1e9f) * 0.96f
        val dist = (rnd.nextFloat() * 34f + 26f) * d * (0.7f + 0.3f * h.strength)
        val head = edge + dist * e
        val len = (18f * (1f - e) + 3f) * d
        val p1 = Offset(c.x + dx * head, c.y + dy * head)
        val p0 = Offset(c.x + dx * (head - len), c.y + dy * (head - len))
        drawLine(h.color.copy(alpha = 0.55f * a), p0, p1, strokeWidth = 6f * d, cap = StrokeCap.Round)
        drawLine(core.copy(alpha = a), p0, p1, strokeWidth = 2.4f * d, cap = StrokeCap.Round)
    }
}

/** Ruban lumineux qui suit le doigt, s'amincit et s'efface avec l'âge des points. */
private fun DrawScope.drawTrail(pts: List<PadTrailPoint>, now: Long, d: Float) {
    if (pts.size < 2) return
    for (i in 1 until pts.size) {
        val p0 = pts[i - 1]
        val p1 = pts[i]
        val age = ((now - p1.ns) / 1e9f).coerceAtLeast(0f)
        val k = (1f - age / TRAIL_S).coerceIn(0f, 1f)
        if (k <= 0f) continue
        val col = p1.color
        drawLine(col.copy(alpha = 0.35f * k), p0.pos, p1.pos, strokeWidth = 26f * d * k, cap = StrokeCap.Round)
        drawLine(lerp(col, Color.White, 0.55f).copy(alpha = 0.9f * k), p0.pos, p1.pos, strokeWidth = 7f * d * k, cap = StrokeCap.Round)
    }
}
