package com.goodbrainrot.app.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

// ===========================================================================
// Pluie d'étoiles — l'éclatement d'une étoile touchée. Un halo et un cercle de craie, l'étoile qui gonfle
// et s'efface, puis des éclats de cire selon sa couleur : or → étincelles en rayons, rose → cœurs,
// bleue → gouttes d'eau, verte → billes de gelée, lilas → tourbillon d'étoiles, pêche → confettis.
// Tout est posé à partir des images de [StarArt] ; les tirages sont faits au toucher : rien n'est alloué par image.
// ===========================================================================

private const val POP_S = 0.80f
private const val POPS = 24
private const val BITS = 14
private const val TAU = (2 * PI).toFloat()

/** Éclatements en cours (réserve fixe) ; [add] est appelé au toucher, [step] fait avancer le temps. */
internal class StarPopState {
    private val x = FloatArray(POPS); private val y = FloatArray(POPS); private val size = FloatArray(POPS)
    private val t = FloatArray(POPS) { 99f }
    private val kind = IntArray(POPS)
    private val rnd = Array(POPS) { FloatArray(BITS * 3) }
    private val gen = Random(System.nanoTime())
    private var next = 0

    fun add(cx: Float, cy: Float, sizePx: Float, k: StarKind) {
        val i = next; next = (next + 1) % POPS
        x[i] = cx; y[i] = cy; size[i] = sizePx; kind[i] = k.ordinal; t[i] = 0f
        val r = rnd[i]; for (j in r.indices) r[j] = gen.nextFloat()
    }

    fun clear() { t.fill(99f) }

    fun step(dt: Float) { for (i in 0 until POPS) if (t[i] < POP_S) t[i] += dt }

    /** Dessine tous les éclatements dans le terrain ; [dp] = pixels par dp. */
    fun draw(ds: DrawScope, art: StarArt, dp: Float) {
        for (i in 0 until POPS) if (t[i] < POP_S) ds.drawPop(art, x[i], y[i], size[i], StarKind.all[kind[i]], t[i], rnd[i], dp)
    }
}

private fun easeOut(x: Float): Float { val k = 1f - x.coerceIn(0f, 1f); return 1f - k * k * k }

/** [s] : taille de l'étoile à l'écran (px), pointe à pointe. */
private fun DrawScope.drawPop(art: StarArt, cx: Float, cy: Float, s: Float, kind: StarKind, t: Float, r: FloatArray, dp: Float) {
    // 1) halo doux et l'étoile qui gonfle en s'effaçant
    val e = t / 0.24f
    if (e < 1f) {
        art.glow?.let { crayonSprite(it, cx, cy, s * (1.1f + 1.1f * easeOut(e)), 0f, 0.85f * (1f - e)) }
        art.big[kind.ordinal][0]?.let { crayonSprite(it, cx, cy, s * (1f + 0.45f * easeOut(e)), 0f, (1f - e) * (1f - e)) }
    }
    // 2) onde : un cercle de craie
    val re = t / 0.45f
    if (re < 1f) art.ring?.let { crayonSprite(it, cx, cy, s * (0.7f + 1.35f * easeOut(re)), 0f, 0.85f * (1f - re)) }

    // 3) éclats
    val life = (t / POP_S).coerceIn(0f, 1f)
    val fade = ((1f - life) * 2.2f).coerceIn(0f, 1f)
    val a0 = art.bits[kind.ordinal][0] ?: return
    val a1 = art.bits[kind.ordinal][1] ?: a0
    when (kind) {
        StarKind.PINK -> for (i in 0 until 9) {
            val a = (i / 9f + r[i] * 0.08f) * TAU - TAU / 4f
            val d = s * (0.32f + (0.55f + 0.28f * r[i + BITS]) * easeOut(life))
            val w = s * (0.34f + 0.14f * r[i + 2 * BITS]) * (1f - 0.35f * life)
            crayonSprite(if (i % 3 == 0) a1 else a0, cx + d * cos(a), cy + d * sin(a) - s * 0.28f * life, w, (r[i] - 0.5f) * 50f + life * 40f * (if (i % 2 == 0) 1 else -1), fade)
        }
        StarKind.BLUE -> for (i in 0 until 12) {
            // jaillissement : les gouttes montent en éventail puis retombent, la pointe suit leur course
            val a = -PI.toFloat() * (0.08f + 0.84f * (i / 11f)) + (r[i] - 0.5f) * 0.2f
            val v = s * (1.6f + 1.4f * r[i + BITS])
            val vx = cos(a) * v; val vy = sin(a) * v + s * 8.4f * t
            crayonSprite(if (i % 4 == 0) a1 else a0, cx + vx * t, cy + sin(a) * v * t + s * 4.2f * t * t, s * (0.20f + 0.14f * r[i + 2 * BITS]),
                (kotlin.math.atan2(vy, vx) * 180f / PI.toFloat()) - 90f, fade)
        }
        StarKind.GREEN -> for (i in 0 until 9) {
            val a = (i / 9f + r[i] * 0.1f) * TAU
            val d = s * (0.28f + 0.62f * easeOut(life * 1.2f))
            // la bille de gelée s'écrase et se regonfle en vol
            val wob = 1f + 0.22f * sin(t * 26f + i)
            val px = cx + d * cos(a); val py = cy + d * sin(a) + s * 0.6f * life * life
            withTransform({ scale(wob, 2f - wob, Offset(px, py)) }) {
                crayonSprite(if (i % 4 == 0) a1 else a0, px, py, s * (0.24f + 0.16f * r[i + BITS]) * (1f - 0.4f * life), 0f, fade)
            }
        }
        StarKind.GOLD -> {
            for (i in 0 until 12) {
                val a = i / 12f * TAU + 0.13f; val ca = cos(a); val sa = sin(a)
                val r1 = s * (0.50f + 0.45f * easeOut(life)); val len = s * (if (i % 2 == 0) 0.26f else 0.15f) * (1f - life)
                if (len < 1f) continue
                drawLine(StarInk.copy(alpha = 0.75f * fade), Offset(cx + r1 * ca, cy + r1 * sa), Offset(cx + (r1 + len) * ca, cy + (r1 + len) * sa), s * 0.045f + 2.6f * dp, StrokeCap.Round)
                drawLine((if (i % 2 == 0) kind.color else StarCream).copy(alpha = fade), Offset(cx + r1 * ca, cy + r1 * sa), Offset(cx + (r1 + len) * ca, cy + (r1 + len) * sa), s * 0.045f, StrokeCap.Round)
            }
            for (i in 0 until 7) {
                val a = r[i] * TAU; val d = s * (0.45f + 0.55f * r[i + BITS]) * easeOut(life)
                val tw = 0.55f + 0.45f * abs(sin(t * 18f + i * 1.7f))
                crayonSprite(if (i % 2 == 0) a0 else a1, cx + d * cos(a), cy + d * sin(a), s * 0.30f * (1f - 0.6f * life) * tw, i * 24f + t * 90f, fade)
            }
        }
        StarKind.LILAC -> for (i in 0 until 12) {
            val a = i / 12f * TAU + life * 3.2f
            val d = s * (0.18f + 0.85f * easeOut(life)) * (0.75f + 0.25f * r[i])
            crayonSprite(if (i % 3 == 0) a1 else a0, cx + d * cos(a), cy + d * sin(a), s * (0.24f + 0.10f * r[i + BITS]) * (1f - 0.55f * life), life * 360f + i * 25f, fade)
        }
        StarKind.PEACH -> for (i in 0 until 14) {
            val a = (i / 14f + r[i] * 0.06f) * TAU
            val v = s * (1.5f + 1.3f * r[i + BITS]); val drag = (1f - exp(-3.2f * t)) / 3.2f
            val px = cx + cos(a) * v * drag * 1.6f; val py = cy + sin(a) * v * drag * 1.6f + s * 1.6f * t * t
            val flip = abs(cos(t * (10f + 8f * r[i + 2 * BITS]) + i)).coerceAtLeast(0.18f)
            val img = art.papers[i % 4] ?: a0
            withTransform({ rotate(i * 47f + t * 300f, Offset(px, py)); scale(1f, flip, Offset(px, py)) }) {
                crayonSprite(img, px, py, s * (0.27f + 0.09f * r[i]), 0f, fade)
            }
        }
    }
}
