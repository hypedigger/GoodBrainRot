package com.goodbrainrot.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Familles d'étoiles de la pluie d'étoiles (d'après les images cs_star_N) : chacune éclate à sa façon.
 * Bonbons roses → cœurs ; bleue → éclaboussure d'eau ; verte → gouttes de gelée ; jaunes → rayons de soleil ;
 * violettes → tourbillon magique ; pêche → confettis ; pierres précieuses → éclats de cristal.
 */
enum class StarKind(val color: Color) {
    PINK(Color(0xFFFF7EB6)), BLUE(Color(0xFF5EC8FF)), GREEN(Color(0xFF45E0AE)), YELLOW(Color(0xFFFFD23F)),
    PURPLE(Color(0xFFB77CFF)), PEACH(Color(0xFFFFAE78)), GEM_GOLD(Color(0xFFFFC21A)), GEM_PINK(Color(0xFFFF3D7F));

    companion object {
        /** Famille de l'image cs_star_[n]. */
        fun of(n: Int): StarKind = when (n) {
            1, 7, 12, 17 -> PINK
            2 -> BLUE
            3, 13 -> GREEN
            4, 8, 14, 19 -> YELLOW
            5, 15, 18 -> PURPLE
            6, 16 -> PEACH
            9, 11 -> GEM_GOLD
            10 -> GEM_PINK
            else -> YELLOW
        }
    }
}

/** Une étoile touchée : où, quelle taille (px), quelle famille, quelle image (pour son « fantôme »). */
class StarPop(val center: Offset, val sizePx: Float, val kind: StarKind, val image: ImageBitmap?, val seed: Int, val startNs: Long)

/** Gère les éclatements en cours et les dessine ; [add] est appelé au toucher. */
class StarPopState {
    internal val pops = mutableStateListOf<StarPop>()
    internal var clock by mutableLongStateOf(0L)
    private var counter = 0

    fun add(center: Offset, sizePx: Float, kind: StarKind, image: ImageBitmap?) {
        // toujours l'heure système : l'horloge d'animation est arrêtée entre deux touchers (valeur périmée)
        pops.add(StarPop(center, sizePx, kind, image, counter++ * 7919 + 13, System.nanoTime()))
        if (pops.size > 24) pops.removeAt(0)
    }
}

private const val POP_S = 0.80f

@Composable
fun StarPopLayer(state: StarPopState, modifier: Modifier = Modifier) {
    // horloge d'animation : tourne seulement tant qu'il reste un éclatement à dessiner
    LaunchedEffect(state.pops.isNotEmpty()) {
        while (state.pops.isNotEmpty()) {
            withFrameNanos {
                // même base de temps que [StarPopState.add] (System.nanoTime)
                val now = System.nanoTime()
                state.clock = now
                state.pops.removeAll { (now - it.startNs) / 1e9f > POP_S }
            }
        }
    }
    Canvas(modifier = modifier.fillMaxSize()) {
        val now = state.clock
        for (p in state.pops) {
            val t = ((now - p.startNs) / 1e9f).coerceAtLeast(0f)
            if (t <= POP_S) drawStarPop(p, t)
        }
    }
}

private fun easeOut(x: Float): Float { val k = 1f - x.coerceIn(0f, 1f); return 1f - k * k * k }

private fun DrawScope.drawStarPop(p: StarPop, t: Float) {
    val c = p.center
    val s = p.sizePx
    val col = p.kind.color
    val rnd = Random(p.seed)

    // 1) éclair doux + l'étoile qui gonfle et s'efface (commun à toutes les familles)
    val e = t / 0.24f
    if (e < 1f) {
        val gr = s * (0.35f + 0.55f * easeOut(e))
        drawCircle(
            Brush.radialGradient(listOf(Color.White.copy(alpha = 0.75f * (1f - e)), lerp(col, Color.White, 0.4f).copy(alpha = 0.35f * (1f - e)), Color.Transparent), c, gr),
            gr, c
        )
        val img = p.image
        if (img != null) {
            val k = 1f + 0.5f * easeOut(e)
            val w = s * 0.9f * k
            val h = w * img.height / img.width
            drawImage(
                img, srcOffset = IntOffset.Zero, srcSize = IntSize(img.width, img.height),
                dstOffset = IntOffset((c.x - w / 2f).toInt(), (c.y - h / 2f).toInt()), dstSize = IntSize(w.toInt(), h.toInt()),
                alpha = ((1f - e) * (1f - e)).coerceIn(0f, 1f)
            )
        }
    }
    // onde de choc fine à la couleur de l'étoile
    val re = t / 0.45f
    if (re < 1f) drawCircle(col.copy(alpha = 0.8f * (1f - re)), s * (0.30f + 0.65f * easeOut(re)), c, style = Stroke(width = s * 0.035f * (1f - re) + 1f))

    val life = (t / POP_S).coerceIn(0f, 1f)
    val fade = (1f - life) * (1f - life * 0.3f)
    when (p.kind) {
        StarKind.PINK -> repeat(8) { i ->
            val a = (i / 8f + rnd.nextFloat() * 0.08f) * 2f * PI.toFloat() - PI.toFloat() / 2f
            val d = s * (0.30f + (0.55f + 0.25f * rnd.nextFloat()) * easeOut(life))
            val pos = Offset(c.x + d * cos(a), c.y + d * sin(a) - s * 0.25f * life)
            val r = s * (0.07f + 0.04f * rnd.nextFloat()) * (1f - 0.4f * life)
            rotate((rnd.nextFloat() - 0.5f) * 60f + life * 40f * (if (i % 2 == 0) 1 else -1), pivot = pos) {
                drawHeart(pos, r, (if (i % 3 == 0) Color.White else lerp(col, Color(0xFFFF3D8B), rnd.nextFloat() * 0.5f)).copy(alpha = fade))
            }
        }
        StarKind.BLUE -> {
            for (k in 0..1) {
                val w = ((t - 0.06f - k * 0.12f) / 0.55f)
                if (w in 0f..1f) drawOval(
                    Color.White.copy(alpha = 0.55f * (1f - w)),
                    topLeft = Offset(c.x - s * (0.3f + 0.6f * w), c.y - s * (0.12f + 0.24f * w)),
                    size = Size(s * (0.6f + 1.2f * w), s * (0.24f + 0.48f * w)), style = Stroke(width = s * 0.02f)
                )
            }
            repeat(14) { i ->
                val a = -PI.toFloat() * (0.08f + 0.84f * (i / 13f)) + (rnd.nextFloat() - 0.5f) * 0.2f
                val v = s * (1.6f + 1.4f * rnd.nextFloat())
                val x = c.x + cos(a) * v * t
                val y = c.y + sin(a) * v * t + s * 4.2f * t * t
                val r = s * (0.028f + 0.03f * rnd.nextFloat())
                drawDrop(Offset(x, y), r, lerp(col, Color.White, 0.25f + 0.3f * rnd.nextFloat()).copy(alpha = fade))
            }
        }
        StarKind.GREEN -> repeat(9) { i ->
            val a = (i / 9f + rnd.nextFloat() * 0.1f) * 2f * PI.toFloat()
            val d = s * (0.25f + 0.6f * easeOut(life * 1.2f))
            val pos = Offset(c.x + d * cos(a), c.y + d * sin(a) + s * 0.6f * life * life)
            val r = s * (0.06f + 0.05f * rnd.nextFloat()) * (1f - 0.5f * life)
            // la goutte de gelée s'écrase et se regonfle en vol
            val wob = 1f + 0.25f * sin(t * 26f + i)
            scale(wob, 2f - wob, pivot = pos) {
                drawCircle(lerp(col, Color(0xFF128A63), 0.35f).copy(alpha = fade), r, pos)
                drawCircle(col.copy(alpha = fade), r * 0.82f, pos + Offset(-r * 0.08f, -r * 0.08f))
                drawCircle(Color.White.copy(alpha = 0.75f * fade), r * 0.26f, pos + Offset(-r * 0.32f, -r * 0.34f))
            }
        }
        StarKind.YELLOW -> {
            repeat(12) { i ->
                val a = i / 12f * 2f * PI.toFloat() + 0.13f
                val r1 = s * (0.32f + 0.55f * easeOut(life))
                val len = s * (if (i % 2 == 0) 0.30f else 0.18f) * (1f - life)
                drawLine(
                    (if (i % 2 == 0) col else Color(0xFFFFF3B0)).copy(alpha = fade),
                    Offset(c.x + r1 * cos(a), c.y + r1 * sin(a)), Offset(c.x + (r1 + len) * cos(a), c.y + (r1 + len) * sin(a)),
                    strokeWidth = s * 0.045f * (1f - 0.5f * life), cap = StrokeCap.Round
                )
            }
            repeat(6) { i ->
                val a = rnd.nextFloat() * 2f * PI.toFloat()
                val d = s * (0.4f + 0.5f * rnd.nextFloat()) * easeOut(life)
                val tw = abs(sin(t * 18f + i * 1.7f))
                drawSparkle4(Offset(c.x + d * cos(a), c.y + d * sin(a)), s * 0.10f * (1f - life) * (0.5f + 0.5f * tw), Color.White.copy(alpha = fade))
            }
        }
        StarKind.PURPLE -> {
            repeat(14) { i ->
                val base = i / 14f * 2f * PI.toFloat()
                val a = base + life * 3.2f
                val d = s * (0.15f + 0.85f * easeOut(life)) * (0.75f + 0.25f * ((i * 37) % 10) / 10f)
                val pos = Offset(c.x + d * cos(a), c.y + d * sin(a))
                val r = s * (0.05f + 0.03f * ((i * 13) % 5) / 5f) * (1f - 0.6f * life)
                rotate(life * 360f + i * 25f, pivot = pos) {
                    drawMiniStar(pos, r, (if (i % 4 == 0) Color.White else lerp(col, Color(0xFFE6C8FF), (i % 3) / 3f)).copy(alpha = fade))
                }
            }
            repeat(10) {
                val a = rnd.nextFloat() * 2f * PI.toFloat()
                val d = s * rnd.nextFloat() * 0.9f * easeOut(life)
                drawCircle(Color.White.copy(alpha = fade * rnd.nextFloat()), s * 0.012f, Offset(c.x + d * cos(a), c.y + d * sin(a)))
            }
        }
        StarKind.PEACH -> repeat(16) { i ->
            val a = (i / 16f + rnd.nextFloat() * 0.06f) * 2f * PI.toFloat()
            val v = s * (1.4f + 1.2f * rnd.nextFloat())
            val drag = (1f - kotlin.math.exp(-3.2f * t)) / 3.2f
            val pos = Offset(c.x + cos(a) * v * drag, c.y + sin(a) * v * drag + s * 1.6f * t * t)
            val w = s * (0.06f + 0.03f * rnd.nextFloat())
            val flip = cos(t * (10f + 8f * rnd.nextFloat()) + i)
            val tint = listOf(col, Color(0xFFFF8FA3), Color(0xFFFFE08A), Color(0xFF9BE7FF), Color.White)[i % 5]
            withTransform({
                rotate(i * 47f + t * 300f, pivot = pos)
                scale(1f, abs(flip).coerceAtLeast(0.15f), pivot = pos)
            }) {
                drawRoundRect(
                    (if (flip < 0f) lerp(tint, Color.Black, 0.15f) else tint).copy(alpha = fade),
                    Offset(pos.x - w, pos.y - w * 0.4f), Size(w * 2f, w * 0.8f), CornerRadius(w * 0.3f, w * 0.3f)
                )
            }
        }
        StarKind.GEM_GOLD, StarKind.GEM_PINK -> {
            // éclat en croix au centre
            val g = t / 0.3f
            if (g < 1f) {
                val gl = s * (0.55f + 0.4f * g)
                val ga = (1f - g)
                drawLine(Color.White.copy(alpha = ga), Offset(c.x - gl, c.y), Offset(c.x + gl, c.y), s * 0.03f * ga + 1f, StrokeCap.Round)
                drawLine(Color.White.copy(alpha = ga), Offset(c.x, c.y - gl), Offset(c.x, c.y + gl), s * 0.03f * ga + 1f, StrokeCap.Round)
            }
            repeat(11) { i ->
                val a = (i / 11f + rnd.nextFloat() * 0.07f) * 2f * PI.toFloat()
                val v = s * (1.3f + 1.3f * rnd.nextFloat())
                val pos = Offset(c.x + cos(a) * v * t, c.y + sin(a) * v * t + s * 3.0f * t * t)
                val r = s * (0.06f + 0.05f * rnd.nextFloat())
                rotate(rnd.nextFloat() * 360f + t * (400f + 300f * rnd.nextFloat()), pivot = pos) {
                    val shard = Path().apply {
                        moveTo(pos.x, pos.y - r); lineTo(pos.x + r * 0.55f, pos.y + r * 0.6f); lineTo(pos.x - r * 0.6f, pos.y + r * 0.35f); close()
                    }
                    drawPath(shard, lerp(col, Color.White, 0.15f + 0.25f * rnd.nextFloat()).copy(alpha = fade))
                    val glint = abs(sin(t * 20f + i))
                    drawPath(shard, Color.White.copy(alpha = fade * (0.35f + 0.5f * glint)), style = Stroke(width = r * 0.14f))
                }
            }
        }
    }
}

private fun DrawScope.drawHeart(c: Offset, r: Float, color: Color) {
    val p = Path().apply {
        moveTo(c.x, c.y + r * 0.9f)
        cubicTo(c.x - r * 1.5f, c.y - r * 0.1f, c.x - r * 0.75f, c.y - r * 1.25f, c.x, c.y - r * 0.4f)
        cubicTo(c.x + r * 0.75f, c.y - r * 1.25f, c.x + r * 1.5f, c.y - r * 0.1f, c.x, c.y + r * 0.9f)
        close()
    }
    drawPath(p, color)
    drawCircle(Color.White.copy(alpha = color.alpha * 0.6f), r * 0.22f, c + Offset(-r * 0.45f, -r * 0.45f))
}

private fun DrawScope.drawDrop(c: Offset, r: Float, color: Color) {
    drawCircle(color, r, c)
    drawCircle(Color.White.copy(alpha = color.alpha * 0.8f), r * 0.35f, c + Offset(-r * 0.3f, -r * 0.3f))
}

private fun DrawScope.drawSparkle4(c: Offset, r: Float, color: Color) {
    if (r <= 0.5f) return
    val p = Path()
    for (k in 0 until 8) {
        val a = k * PI / 4
        val rr = if (k % 2 == 0) r else r * 0.28f
        val x = c.x + (rr * cos(a)).toFloat(); val y = c.y + (rr * sin(a)).toFloat()
        if (k == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    p.close()
    drawPath(p, color)
}

private fun DrawScope.drawMiniStar(c: Offset, r: Float, color: Color) {
    if (r <= 0.5f) return
    val p = Path()
    for (k in 0 until 10) {
        val a = -PI / 2 + k * PI / 5
        val rr = if (k % 2 == 0) r else r * 0.45f
        val x = c.x + (rr * cos(a)).toFloat(); val y = c.y + (rr * sin(a)).toFloat()
        if (k == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    p.close()
    drawPath(p, color)
}
