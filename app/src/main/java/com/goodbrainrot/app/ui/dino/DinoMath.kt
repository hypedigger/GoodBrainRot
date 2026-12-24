package com.goodbrainrot.app.ui.dino

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

// Petites matrices 4x4 (colonnes à la suite, comme OpenGL), en Kotlin pur : la marche et la peau se testent sur le PC.

internal const val RAD = (PI / 180.0).toFloat()
/** Unités de la scène par mètre : la petite bête a alors la taille d'un jouet du moteur (environ 1,4 unité de haut). */
internal const val UNITS = 2.5f

internal fun smooth(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3f - 2f * t) }
internal fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
/** Part du chemin à faire en [dt] pour s'approcher d'un but à la vitesse [k] (par seconde), quelle que soit la cadence. */
internal fun ease(k: Float, dt: Float) = 1f - exp(-k * dt)
/** Angle ramené entre -180 et 180. */
internal fun wrap(a: Float): Float { var x = a % 360f; if (x > 180f) x -= 360f; if (x < -180f) x += 360f; return x }

internal object M4 {
    fun id(m: FloatArray, o: Int = 0) { for (i in 0..15) m[o + i] = if (i % 5 == 0) 1f else 0f }
    fun copy(a: FloatArray, b: FloatArray) = System.arraycopy(a, 0, b, 0, 16)
    /** out = a · b ; [out] distinct de a et b. */
    fun mul(out: FloatArray, oo: Int, a: FloatArray, b: FloatArray) {
        for (c in 0..3) for (r in 0..3) out[oo + c * 4 + r] = a[r] * b[c * 4] + a[4 + r] * b[c * 4 + 1] + a[8 + r] * b[c * 4 + 2] + a[12 + r] * b[c * 4 + 3]
    }
    fun move(m: FloatArray, x: Float, y: Float, z: Float) { for (r in 0..2) m[12 + r] += m[r] * x + m[4 + r] * y + m[8 + r] * z }
    fun size(m: FloatArray, x: Float, y: Float = x, z: Float = x) { for (r in 0..2) { m[r] *= x; m[4 + r] *= y; m[8 + r] *= z } }
    private fun turn(m: FloatArray, a: Int, b: Int, deg: Float) {
        if (deg == 0f) return
        val c = cos(deg * RAD); val s = sin(deg * RAD)
        for (r in 0..2) { val p = m[a + r]; val q = m[b + r]; m[a + r] = p * c + q * s; m[b + r] = q * c - p * s }
    }
    /** Autour de x (tangage : positif = vers le bas pour un animal tourné vers +z). */
    fun rx(m: FloatArray, deg: Float) = turn(m, 4, 8, deg)
    fun ry(m: FloatArray, deg: Float) = turn(m, 8, 0, deg)
    fun rz(m: FloatArray, deg: Float) = turn(m, 0, 4, deg)
    fun point(m: FloatArray, x: Float, y: Float, z: Float, out: FloatArray) { for (r in 0..2) out[r] = m[r] * x + m[4 + r] * y + m[8 + r] * z + m[12 + r] }
    /** Le même point, vu du repère [m] (rotation et échelle uniforme). */
    fun local(m: FloatArray, x: Float, y: Float, z: Float, out: FloatArray) {
        val dx = x - m[12]; val dy = y - m[13]; val dz = z - m[14]; val s = m[0] * m[0] + m[1] * m[1] + m[2] * m[2]
        for (c in 0..2) out[c] = (m[c * 4] * dx + m[c * 4 + 1] * dy + m[c * 4 + 2] * dz) / s
    }
    /** Fait glisser [m] vers [to] (part [t]), en gardant trois axes droits de longueur [len]. */
    fun blend(m: FloatArray, to: FloatArray, t: Float, len: Float) {
        for (i in 0..14) m[i] += (to[i] - m[i]) * t
        fun norm(o: Int) { val l = len / sqrt(m[o] * m[o] + m[o + 1] * m[o + 1] + m[o + 2] * m[o + 2]).coerceAtLeast(1e-5f); for (i in 0..2) m[o + i] *= l }
        norm(4); val d = (m[8] * m[4] + m[9] * m[5] + m[10] * m[6]) / (len * len); for (i in 0..2) m[8 + i] -= m[4 + i] * d; norm(8)
        m[0] = (m[5] * m[10] - m[6] * m[9]) / len; m[1] = (m[6] * m[8] - m[4] * m[10]) / len; m[2] = (m[4] * m[9] - m[5] * m[8]) / len
    }
    /** Tourne [m] pour amener la direction (ax…) sur (bx…), par le plus court chemin (deux directions du repère de [m]). */
    fun aim(m: FloatArray, ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float) {
        val la = sqrt(ax * ax + ay * ay + az * az); val lb = sqrt(bx * bx + by * by + bz * bz); if (la < 1e-6f || lb < 1e-6f) return
        val ux = ax / la; val uy = ay / la; val uz = az / la; val vx = bx / lb; val vy = by / lb; val vz = bz / lb
        val cx = uy * vz - uz * vy; val cy = uz * vx - ux * vz; val cz = ux * vy - uy * vx; val c = ux * vx + uy * vy + uz * vz
        if (c < -0.9999f) return
        val k = 1f / (1f + c)
        val r = floatArrayOf(cx * cx * k + c, cx * cy * k + cz, cx * cz * k - cy, cy * cx * k - cz, cy * cy * k + c, cy * cz * k + cx, cz * cx * k + cy, cz * cy * k - cx, cz * cz * k + c)
        for (q in 0..2) { val a = m[q]; val b = m[4 + q]; val d = m[8 + q]
            m[q] = a * r[0] + b * r[1] + d * r[2]; m[4 + q] = a * r[3] + b * r[4] + d * r[5]; m[8 + q] = a * r[6] + b * r[7] + d * r[8] }
    }
}

/** Valeur qui rejoint son but comme un ressort (queue, tête, oreilles) : [hz] vivacité, [damp] 1 = sans rebond. */
internal class Spring(var x: Float = 0f, private val hz: Float = 2f, private val damp: Float = 1f) {
    var v = 0f
    fun to(goal: Float, dt: Float): Float {
        val w = hz * 2f * PI.toFloat(); val d = 1f + 2f * dt * damp * w; val h = dt * w * w
        // (schéma implicite : stable même quand une image tarde)
        val nv = (v + h * (goal - x)) / (d + dt * h); x += dt * nv; v = nv
        if (abs(v) < 1e-6f) v = 0f
        return x
    }
    fun set(a: Float) { x = a; v = 0f }
}
