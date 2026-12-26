package com.goodbrainrot.app.ui.run

import com.goodbrainrot.app.ui.broom.BMesh
import com.goodbrainrot.app.ui.broom.Loom
import com.goodbrainrot.app.ui.broom.lerp
import com.goodbrainrot.app.ui.broom.step01
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// La course — la roche. La grotte est une seule peau, tirée le long du chemin tranche par tranche : sol, rive, fond du lac, parois
// et voûte se tiennent. Les rails et les longerons sont tirés de la même façon. Calculé hors du fil de dessin, un tronçon à la fois.
// ===========================================================================
internal class RunSlice(val from: Float, val rock: BMesh, val deck: BMesh, val mid: FloatArray, val reach: Float)

internal class RunRock(private val path: RunPath) {
    /** Les rangs connus au moment de tailler : une copie, le parcours continue de s'écrire ailleurs. */
    var ranks: List<Rank> = path.course.ranks
    private fun gapAt(s: Float, air: Float): Rank? { for (k in ranks) if (k.gap > 0f && s > k.at - air && s < k.end + air) return k; return null }
    private val p = FloatArray(3)

    /** Le relief du sol à [x] mètres de la ligne : terre au ras des traverses, rive découpée, fond du lac. */
    fun floorAt(s: Float, x: Float): Float {
        path.point(s, x, 0f, p); val n = Haze.fbm(p[0] * 0.33f, 0f, p[2] * 0.33f, 3) - 0.5f; val side = if (x < 0f) path.form(s, RunPath.DL) else path.form(s, RunPath.DR); val under = path.form(s, RunPath.UNDER); val ax = abs(x)
        val shore = 2.35f + n * 2.2f; val wet = max(under, side * step01(shore, shore + 1.5f, ax)); val rise = step01(3.4f, 8f, ax) * (1f - side) * 0.9f
        var y = lerp(-0.34f + n * 0.5f * step01(2.2f, 4.2f, ax) + rise, -5.2f + n * 1.6f, wet)
        // un trou dans la voie : le sol s'ouvre dessous
        val g = gapAt(s, 1.2f); if (g != null) { val d = min(s - (g.at - 0.5f), g.end + 0.5f - s) + n * 0.9f; y = min(y, lerp(y, -5f, step01(-0.5f, 0.45f, d) * step01(6.4f, 4.6f, ax + n * 2f))) }
        return y
    }

    /** Une tranche : la boucle entière, du milieu de la voie à lui-même, en passant par la rive droite, la paroi, la voûte et la paroi gauche. */
    private fun ring(s: Float, o: FloatArray, at: Int, col: IntArray, ao: FloatArray, ca: Int) {
        val l = path.form(s, RunPath.L); val r = path.form(s, RunPath.R); val h = path.form(s, RunPath.H); val wood = path.form(s, RunPath.WOOD); val yr = floorAt(s, r); val yl = floorAt(s, -l); val big = step01(5f, 16f, h)
        for (i in 0 until ROUND) {
            var x: Float; var y: Float; var nx: Float; var ny: Float; val wall: Float
            if (i < FLOOR) { // le sol : plus serré près de la voie
                val t = i / (FLOOR - 1f) * 2f - 1f; val k = abs(t).pow(1.7f); x = if (t < 0f) -l * k else r * k; y = floorAt(s, x); nx = 0f; ny = -1f; wall = step01(0.62f, 1f, abs(t))
            } else { // paroi et voûte, de droite à gauche
                val t = (i - FLOOR + 1f) / (ROUND - FLOOR + 1f) * PI.toFloat(); val c = cos(t); val sn = sin(t); val e = lerp(0.62f, 0.72f, big); val cx = abs(c).pow(e) * (if (c < 0f) -1f else 1f); val sy = sn.pow(e); x = if (cx > 0f) cx * r else cx * l; y = lerp(lerp(yl, yr, 0.5f + 0.5f * cx), h, sy); nx = c; ny = sn; wall = 1f
            }
            path.point(s, x, y, p)
            // grandes masses, colonnes de pierre presque verticales, puis cassures
            val a = Haze.fbm(p[0] * 0.085f, y * 0.07f, p[2] * 0.085f, 3) - 0.5f; val b = Haze.ridge(p[0] * 0.24f + a * 1.6f, y * 0.055f, p[2] * 0.24f, 3); val c = Haze.fbm(p[0] * 0.75f, y * 0.42f, p[2] * 0.75f, 3) - 0.5f
            val amp = wall * lerp(0.75f, 3.2f, big) * (1f - 0.55f * wood); var d = amp * (a * 1.9f + (b - 0.42f) * -1.25f + c * 0.42f); if (i < FLOOR) d = -abs(c) * 0.5f * step01(2.4f, 4f, abs(x)) - wall * amp * b * 0.5f
            val clear = 3.05f; x += nx * d; y += ny * d; if (i >= FLOOR && abs(x) < clear && y < 4.4f) x = if (x < 0f) -clear else clear
            path.point(s, x, y, p); val k = at + i * 3; o[k] = p[0]; o[k + 1] = y; o[k + 2] = p[2]
            ao[ca + i] = (lerp(1f, 0.34f + 0.95f * b, 0.35f + 0.65f * wall) * (if (i < FLOOR) lerp(1f, 0.6f, step01(0.7f, 1f, wall)) else 1f)).coerceIn(0.16f, 1f)
            val warm = Haze.fbm(p[0] * 0.13f + 40f, y * 0.2f, p[2] * 0.13f, 2); col[ca + i] = Loom.mix(Loom.mix(0x6B5F55, 0x8A7461, warm), 0x4E5658, step01(0.45f, 0.7f, Haze.fbm(p[0] * 0.21f, y * 0.13f + 9f, p[2] * 0.21f, 2)))
        }
    }

    fun slice(from: Float): RunSlice {
        val rows = (LEN / GRAIN).toInt() + 3; val pos = FloatArray(rows * ROUND * 3); val col = IntArray(rows * ROUND); val ao = FloatArray(rows * ROUND)
        for (j in 0 until rows) ring(from + (j - 1) * GRAIN, pos, j * ROUND * 3, col, ao, j * ROUND)
        val m = Loom(); m.ink(0xFFFFFF, 0, 1f, 0.1f); val a = FloatArray(3); val b = FloatArray(3)
        for (j in 1 until rows - 1) for (i in 0..ROUND) { val k = i % ROUND; val o = (j * ROUND + k) * 3; val e = (j * ROUND + (k + 1) % ROUND) * 3; val w = (j * ROUND + (k + ROUND - 1) % ROUND) * 3
            for (q in 0..2) { a[q] = pos[e + q] - pos[w + q]; b[q] = pos[o + ROUND * 3 + q] - pos[o - ROUND * 3 + q] }
            val nx = a[1] * b[2] - a[2] * b[1]; val ny = a[2] * b[0] - a[0] * b[2]; val nz = a[0] * b[1] - a[1] * b[0]
            m.v(pos[o], pos[o + 1], pos[o + 2], nx, ny, nz, 0f, 0f, ao[j * ROUND + k], col[j * ROUND + k]) }
        val w = ROUND + 1; for (j in 0 until rows - 3) for (i in 0 until ROUND) { val o = j * w + i; if ((i + j) and 1 == 0) { m.tri(o, o + 1, o + w + 1); m.tri(o, o + w + 1, o + w) } else { m.tri(o, o + 1, o + w); m.tri(o + 1, o + w + 1, o + w) } }
        path.point(from + LEN / 2f, 0f, 4f, p); val mid = p.copyOf(); val rock = m.build(); var far = 0f; for (i in 0 until rows * ROUND) { val dx = pos[i * 3] - mid[0]; val dy = pos[i * 3 + 1] - mid[1]; val dz = pos[i * 3 + 2] - mid[2]; far = max(far, dx * dx + dy * dy + dz * dz) }
        return RunSlice(from, rock, deck(from), mid, sqrt(far))
    }

    /** Les deux rails et les longerons de bois, coupés là où la voie manque. */
    private fun deck(from: Float): BMesh {
        val m = Loom(); val n = (LEN / 0.75f).toInt()
        fun bar(side: Float, prof: FloatArray, soft: Float) { val k = prof.size / 2; var prev = -1
            for (j in 0..n) { val s = from + j * 0.75f; val broken = gapAt(s, 0.15f) != null || s < -30f; if (broken) { prev = -1; continue }; val an = path.angle(s); val c = cos(an); val sn = sin(an); val base = m.n; val sag = soft * (Haze.noise(s * 0.4f, side * 3f, 1f) - 0.5f)
                for (i in 0..k) { val q = i % k; val e = (q + 1) % k; val w = (q + k - 1) % k; val tx = prof[e * 2] - prof[w * 2]; val ty = prof[e * 2 + 1] - prof[w * 2 + 1]; path.point(s, side + prof[q * 2] + sag, prof[q * 2 + 1] + sag * 0.4f, p); m.v(p[0], p[1], p[2], ty * c, -tx, ty * sn, s, i * 0.09f) }
                if (prev >= 0) for (i in 0 until k) m.quad(prev + i, base + i, base + i + 1, prev + i + 1); prev = base } }
        for (sd in intArrayOf(-1, 1)) {
            m.ink(0x7A5138, TexR.METAL, 0.7f, 0.22f); bar(sd * RAIL, floatArrayOf(-0.052f, 0.150f, -0.052f, 0.095f, -0.018f, 0.080f, -0.018f, 0.035f, -0.085f, 0.012f, -0.085f, -0.02f, 0.085f, -0.02f, 0.085f, 0.012f, 0.018f, 0.035f, 0.018f, 0.080f, 0.052f, 0.095f, 0.052f, 0.150f, 0.030f, 0.166f, -0.030f, 0.166f), 0f)
            m.ink(0x55402F, TexR.WOOD, 1.1f, 0.12f); bar(sd * 1.62f, floatArrayOf(-0.13f, -0.14f, -0.13f, -0.44f, 0.13f, -0.44f, 0.13f, -0.14f), 0.04f)
        }
        return m.build()
    }

    companion object { const val LEN = 12f; const val GRAIN = 0.8f; private const val FLOOR = 31; private const val ROUND = 76; const val RAIL = 0.80f }
}
