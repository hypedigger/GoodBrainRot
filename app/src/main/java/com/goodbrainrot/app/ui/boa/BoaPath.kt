package com.goodbrainrot.app.ui.boa

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Le chemin de la tête, gardé tous les [DS]. Le corps est posé dessus à la bonne distance : il grandit et avance sans jamais sauter.
 * [far] : distance parcourue depuis le début ; un point du corps à [s] derrière la tête est sur le chemin à `far - s`.
 */
internal class BoaPath {
    private val x = FloatArray(N); private val z = FloatArray(N)
    var far = 0f; private set
    private var last = 0

    /** Pose le corps tout droit derrière la tête, sur [len]. */
    fun lay(hx: Float, hz: Float, dx: Float, dz: Float, len: Float, bend: (Float) -> Float = { 0f }) {
        far = len; last = floor(len / DS).toInt(); for (i in 0..last + 1) { val s = len - i * DS; val b = bend(s); x[i and M] = hx - dx * s - dz * b; z[i and M] = hz - dz * s + dx * b }
    }
    fun go(nx: Float, nz: Float, d: Float) {
        if (d <= 0f) return; val ox = x(far); val oz = z(far); val to = far + d; var k = last + 1
        while (k * DS <= to) { val t = (k * DS - far) / d; x[k and M] = ox + (nx - ox) * t; z[k and M] = oz + (nz - oz) * t; last = k; k++ }
        // le point d'après prolonge la tête : entre deux points gardés, la lecture reste juste
        val r = to - last * DS; val lx = x[last and M]; val lz = z[last and M]; val q = if (r > 1e-4f) DS / r else 0f
        if (q > 0f && q < 400f) { x[(last + 1) and M] = lx + (nx - lx) * q; z[(last + 1) and M] = lz + (nz - lz) * q } else { x[(last + 1) and M] = nx + (nx - ox) / d * DS; z[(last + 1) and M] = nz + (nz - oz) / d * DS }
        far = to
    }
    private fun read(a: FloatArray, q: Float): Float { val p = max(0f, min(q, far)) / DS; val i = min(floor(p).toInt(), last); val t = p - i; val u = a[i and M]; return u + (a[(i + 1) and M] - u) * t }
    /** Le chemin à la distance [q] du départ. */
    fun x(q: Float) = read(x, q)
    fun z(q: Float) = read(z, q)

    companion object { const val DS = 0.08f; const val N = 8192; private const val M = N - 1 }
}
