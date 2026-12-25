package com.goodbrainrot.app.ui.forest

import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.toy.pebble
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private const val TAU = 6.2831853f

/** Tube souple à travers des points (x, y, z à la suite), rayon de [r0] à [r1], bouts ronds. */
internal fun MB.rope(p: FloatArray, r0: Float, r1: Float = r0, seg: Int = 12, sub: Int = 5) {
    val n = p.size / 3 - 1
    fun c(k: Int, i: Int, t: Float): Float {
        fun q(j: Int) = p[j.coerceIn(0, n) * 3 + k]
        val a = q(i - 1); val b = q(i); val d = q(i + 1); val e = q(i + 2)
        return 0.5f * (2f * b + (d - a) * t + (2f * a - 5f * b + 4f * d - e) * t * t + (3f * b - a - 3f * d + e) * t * t * t)
    }
    val rows = n * sub + 1; val cols = seg + 1
    val v = FloatArray(rows * cols * 3); val ref = FloatArray(v.size); val uv = FloatArray(rows * cols * 2)
    var ux = 0f; var uy = 0f; var uz = 1f
    for (i in 0 until rows) {
        val s = min(n - 1, i / sub); val t = i.toFloat() / sub - s; val e = 0.02f
        val x = c(0, s, t); val y = c(1, s, t); val z = c(2, s, t)
        var dx = c(0, s, t + e) - c(0, s, t - e); var dy = c(1, s, t + e) - c(1, s, t - e); var dz = c(2, s, t + e) - c(2, s, t - e)
        val l = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-6f); dx /= l; dy /= l; dz /= l
        if (i == 0 && abs(dz) > 0.9f) { ux = 1f; uz = 0f }
        // repère transporté le long du tube : pas de torsion
        val k = ux * dx + uy * dy + uz * dz; ux -= k * dx; uy -= k * dy; uz -= k * dz
        val m = sqrt(ux * ux + uy * uy + uz * uz).coerceAtLeast(1e-6f); ux /= m; uy /= m; uz /= m
        val wx = dy * uz - dz * uy; val wy = dz * ux - dx * uz; val wz = dx * uy - dy * ux
        val r = r0 + (r1 - r0) * i / (rows - 1f)
        for (j in 0 until cols) { val a = j * TAU / seg; val o = (i * cols + j) * 3; val ca = cos(a); val sa = sin(a)
            ref[o] = ux * ca + wx * sa; ref[o + 1] = uy * ca + wy * sa; ref[o + 2] = uz * ca + wz * sa
            v[o] = x + ref[o] * r; v[o + 1] = y + ref[o + 1] * r; v[o + 2] = z + ref[o + 2] * r }
    }
    grid(rows, cols, v, uv, ref, null, true)
    pebble(p[0], p[1], p[2], r0, r0, r0, 8, seg, 2f); pebble(p[n * 3], p[n * 3 + 1], p[n * 3 + 2], r1, r1, r1, 8, seg, 2f)
}

/** Plaque bombée de contour quelconque dans le plan xy (cœur, étoile, feuille…) : [edge](angle 0..1) donne le bord. */
internal fun MB.puffy(thick: Float, seg: Int = 48, rings: Int = 7, edge: (Float) -> Pair<Float, Float>) {
    val rows = rings * 2 + 1; val cols = seg + 1
    val v = FloatArray(rows * cols * 3); val ref = FloatArray(v.size); val uv = FloatArray(rows * cols * 2)
    for (i in 0 until rows) { val a = PI.toFloat() * i / (rows - 1); val r = max(0f, sin(a)).pow(0.55f); val z = cos(a) * thick
        for (j in 0 until cols) { val (x, y) = edge(j.toFloat() / seg % 1f); val o = (i * cols + j) * 3; v[o] = x * r; v[o + 1] = y * r; v[o + 2] = z; ref[o] = x * r; ref[o + 1] = y * r; ref[o + 2] = z * 4f } }
    grid(rows, cols, v, uv, ref, null, true)
}
internal fun starEdge(r: Float, inner: Float = 0.52f): (Float) -> Pair<Float, Float> = { u -> val k = abs(((u * 5f) % 1f) - 0.5f) * 2f; val e = r * (inner + (1f - inner) * k.pow(1.25f)); val a = u * TAU + PI.toFloat() / 2f; cos(a) * e to sin(a) * e }
internal fun heartEdge(r: Float): (Float) -> Pair<Float, Float> = { u -> val a = u * TAU; val s = sin(a); r / 16f * 16f * s * s * s * 0.95f to r / 16f * (13f * cos(a) - 5f * cos(2 * a) - 2f * cos(3 * a) - cos(4 * a)) }
