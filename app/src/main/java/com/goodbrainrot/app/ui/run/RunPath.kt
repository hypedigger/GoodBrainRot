package com.goodbrainrot.app.ui.run

import com.goodbrainrot.app.ui.broom.lerp
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Hasard et bruits doux du décor : toujours les mêmes au même endroit. */
internal object Haze {
    fun hash(x: Int, y: Int, z: Int): Float { var h = x * 374761393 + y * 668265263 + z * 1440662683; h = (h xor (h ushr 13)) * 1274126177; return ((h xor (h ushr 16)) and 0xFFFFF) / 1048575f }
    fun noise(x: Float, y: Float, z: Float): Float {
        val ix = floor(x).toInt(); val iy = floor(y).toInt(); val iz = floor(z).toInt(); val fx = x - ix; val fy = y - iy; val fz = z - iz
        val u = fx * fx * (3f - 2f * fx); val v = fy * fy * (3f - 2f * fy); val w = fz * fz * (3f - 2f * fz)
        val a = lerp(lerp(hash(ix, iy, iz), hash(ix + 1, iy, iz), u), lerp(hash(ix, iy + 1, iz), hash(ix + 1, iy + 1, iz), u), v)
        val b = lerp(lerp(hash(ix, iy, iz + 1), hash(ix + 1, iy, iz + 1), u), lerp(hash(ix, iy + 1, iz + 1), hash(ix + 1, iy + 1, iz + 1), u), v)
        return lerp(a, b, w)
    }
    fun fbm(x: Float, y: Float, z: Float, oct: Int): Float { var a = 0f; var k = 0.5f; var f = 1f; var w = 0f; for (i in 0 until oct) { a += k * noise(x * f + i * 7.3f, y * f - i * 3.1f, z * f + i * 5.7f); w += k; k *= 0.5f; f *= 2.03f }; return a / w }
    /** Crêtes : 1 sur l'arête, 0 au creux. */
    fun ridge(x: Float, y: Float, z: Float, oct: Int): Float { var a = 0f; var k = 0.5f; var f = 1f; var w = 0f; for (i in 0 until oct) { val n = 1f - kotlin.math.abs(2f * noise(x * f + i * 9.1f, y * f + i * 2.7f, z * f - i * 6.1f) - 1f); a += k * n * n; w += k; k *= 0.5f; f *= 2.1f }; return a / w }
}

/** La ligne du chemin dans le monde, un point tous les demi-mètres, et la forme de la grotte autour. */
internal class RunPath(val course: RunCourse) {
    private val x = FloatArray(CAP); private val z = FloatArray(CAP); private val a = FloatArray(CAP); private val f = FloatArray(CAP * FORM); private var n = 0
    /** Dernière distance connue. */
    val end get() = (n - 1) * STEP
    private var hx = 0f; private var hz = 0f; private var ha = 0f; private val q = FloatArray(FORM)

    init { extend() }
    fun extend() {
        val to = (course.end / STEP).toInt()
        while (n < to) { val s = n * STEP; val i = n % CAP; x[i] = hx; z[i] = hz; a[i] = ha; form(s, f, i * FORM); n++
            val p = course.pieceAt(s + STEP * 0.5f); val t = ((s + STEP * 0.5f - p.at) / p.len).coerceIn(0f, 1f)
            // la courbe commence et finit en douceur
            val e = if (p.place == Place.TURN) 0.16f else 0.35f; val k = min(1f, min(t, 1f - t) / e) / (1f - e); val d = p.bend / p.len * k * STEP
            ha += d * 0.5f; hx += sin(ha) * STEP; hz -= cos(ha) * STEP; ha += d * 0.5f }
    }
    private fun raw(p: Piece, o: FloatArray) {
        val l: Float; val r: Float; val h: Float; var dl = 0f; var dr = 0f; var under = 0f; var wood = 0f; val v = Haze.hash(p.seed, 3, 5); val w = Haze.hash(p.seed, 9, 2)
        when (p.place) {
            Place.LEDGE -> { l = if (p.side > 0) 7.2f + 2f * v else 25f + 5f * w; r = if (p.side > 0) 25f + 5f * w else 7.2f + 2f * v; h = 17f + 3f * v; if (p.side > 0) dr = 1f else dl = 1f }
            Place.VIADUCT -> { l = 17f + 6f * v; r = 17f + 6f * w; h = 20f + 3f * w; dl = 1f; dr = 1f; under = 1f }
            Place.GALLERY -> { l = 3.9f; r = 3.9f; h = 5.4f; wood = 1f }
            Place.TURN -> { l = if (p.bend > 0f) 6.4f else 5.2f; r = if (p.bend > 0f) 5.2f else 6.4f; h = 6.8f }
        }
        o[L] = l; o[R] = r; o[H] = h; o[DL] = dl; o[DR] = dr; o[UNDER] = under; o[WOOD] = wood
    }
    /** La forme à cette distance : les lieux se fondent l'un dans l'autre sur quelques mètres. */
    private fun form(s: Float, o: FloatArray, at: Int) { for (k in 0 until FORM) o[at + k] = 0f; var w = 0f; for (i in -4..4) { val u = s + i * 1.5f; val k = 5f - kotlin.math.abs(i); raw(course.pieceAt(u), q); for (j in 0 until FORM) o[at + j] += q[j] * k; w += k }; for (k in 0 until FORM) o[at + k] /= w }
    fun form(s: Float, k: Int): Float { val t = (s / STEP).coerceIn(max(0f, n - CAP + 1f), n - 1.001f); val i = t.toInt(); val u = t - i; return lerp(f[i % CAP * FORM + k], f[(i + 1) % CAP * FORM + k], u) }

    fun angle(s: Float): Float { val t = (s / STEP).coerceIn(max(0f, n - CAP + 1f), n - 1.001f); val i = t.toInt(); return lerp(a[i % CAP], a[(i + 1) % CAP], t - i) }
    /** Un point du monde : [side] mètres à droite de la ligne, [y] au-dessus. Avant le départ, le chemin continue tout droit. */
    fun point(s: Float, side: Float, y: Float, o: FloatArray) {
        val t0 = s / STEP; val t = t0.coerceIn(max(0f, n - CAP + 1f), n - 1.001f); val i = t.toInt(); val u = t - i; val h = lerp(a[i % CAP], a[(i + 1) % CAP], u); val c = cos(h); val sn = sin(h); val more = (t0 - t) * STEP
        o[0] = lerp(x[i % CAP], x[(i + 1) % CAP], u) + c * side + sn * more; o[1] = y; o[2] = lerp(z[i % CAP], z[(i + 1) % CAP], u) + sn * side - c * more
    }

    companion object { const val STEP = 0.5f; private const val CAP = 1024; const val FORM = 7
        const val L = 0; const val R = 1; const val H = 2; const val DL = 3; const val DR = 4; const val UNDER = 5; const val WOOD = 6
        /** Hauteur de l'eau ; le dessus des traverses est à zéro. */
        const val WATER = -2.3f }
}
