package com.goodbrainrot.app.ui.dragon

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// « Ailes de braise » — le bruit dont sont faits les paysages, et quelques outils de calcul. Rien n'est tiré au hasard : un
// même royaume renaît toujours à l'identique.
// ===========================================================================

internal const val PI_F = 3.1415927f
internal const val TAU_F = 6.2831855f
internal fun mix(a: Float, b: Float, k: Float) = a + (b - a) * k
internal fun sat(a: Float) = if (a < 0f) 0f else if (a > 1f) 1f else a
internal fun step01(a: Float, b: Float, x: Float): Float { val t = sat((x - a) / (b - a)); return t * t * (3f - 2f * t) }
internal fun approach(v: Float, to: Float, rate: Float, dt: Float) = v + (to - v) * (1f - kotlin.math.exp(-rate * dt))
/** Hasard stable entre 0 et 1. */
internal fun chance(i: Int, s: Int = 0): Float { var h = i * 374761393 + s * 668265263 + 1442695041; h = (h xor (h ushr 13)) * 1274126177; h = (h xor (h ushr 16)) * 1911520717; return ((h xor (h ushr 14)) and 0xFFFFFF) / 16777215f }
internal fun chance2(i: Int, j: Int, s: Int = 0) = chance(i * 73856093 xor j * 19349663, s)

/** Bruit de pente lissé, avec sa dérivée ; [seed] change tout le relief. */
internal class WingNoise(seed: Int) {
    private val gx = FloatArray(4096); private val gz = FloatArray(4096)
    init { for (i in 0 until 4096) { val a = chance(i, seed) * TAU_F; gx[i] = cos(a) * 1.45f; gz[i] = sin(a) * 1.45f } }

    private fun at(i: Int, j: Int): Int { val h = i * 1619 + j * 31337; return (h xor (h ushr 12)) * 60493 and 4095 }

    /** Valeur entre -1 et 1 environ. */
    fun n(x: Float, z: Float): Float {
        val fx = floor(x); val fz = floor(z); val i = fx.toInt(); val j = fz.toInt(); val a = x - fx; val b = z - fz
        val u = a * a * a * (a * (a * 6f - 15f) + 10f); val v = b * b * b * (b * (b * 6f - 15f) + 10f)
        val p = at(i, j); val q = at(i + 1, j); val r = at(i, j + 1); val s = at(i + 1, j + 1)
        val ga = gx[p] * a + gz[p] * b; val gb = gx[q] * (a - 1f) + gz[q] * b; val gc = gx[r] * a + gz[r] * (b - 1f); val gd = gx[s] * (a - 1f) + gz[s] * (b - 1f)
        return ga + (gb - ga) * u + (gc - ga) * v + (ga - gb - gc + gd) * u * v
    }

    fun fbm(x0: Float, z0: Float, oct: Int): Float { var x = x0; var z = z0; var s = 0f; var a = 0.5f; for (o in 0 until oct) { s += a * n(x, z); val t = x * 1.62f - z * 1.18f; z = x * 1.18f + z * 1.62f; x = t + 17.3f; a *= 0.5f }; return s }

    /** Crêtes vives, vallées douces, entre 0 et 1 : la montagne usée par l'eau. */
    fun ridge(x0: Float, z0: Float, oct: Int): Float {
        var x = x0; var z = z0; var s = 0f; var a = 0.55f; var w = 1f
        for (o in 0 until oct) { var v = 1f - abs(n(x, z)) * 1.35f; if (v < 0f) v = 0f; v *= v * w; w = sat(v * 1.9f); s += a * v; val t = x * 1.62f - z * 1.18f; z = x * 1.18f + z * 1.62f; x = t + 9.7f; a *= 0.48f }
        return s
    }

    /** Relief raviné : chaque détail s'efface sur les pentes déjà fortes (dérivées par différences, une octave d'avance). */
    fun worn(x0: Float, z0: Float, oct: Int): Float {
        var x = x0; var z = z0; var s = 0f; var a = 0.5f; var dx = 0f; var dz = 0f; val e = 0.04f
        for (o in 0 until oct) { val v = n(x, z); dx += (n(x + e, z) - v) / e * 0.8f; dz += (n(x, z + e) - v) / e * 0.8f; s += a * v / (1f + dx * dx + dz * dz); val t = x * 1.62f - z * 1.18f; z = x * 1.18f + z * 1.62f; x = t + 31.7f; a *= 0.5f }
        return s
    }
}

internal class Vec { @JvmField var x = 0f; @JvmField var y = 0f; @JvmField var z = 0f
    fun set(a: Float, b: Float, c: Float): Vec { x = a; y = b; z = c; return this }
    fun set(o: Vec) = set(o.x, o.y, o.z)
    fun len() = sqrt(x * x + y * y + z * z)
    fun unit(): Vec { val l = len().coerceAtLeast(1e-9f); x /= l; y /= l; z /= l; return this }
}

/** Quaternions (x, y, z, w), sans allocation. */
internal object Q {
    fun axis(ax: Float, ay: Float, az: Float, a: Float, o: FloatArray, i: Int = 0) { val s = sin(a / 2f); o[i] = ax * s; o[i + 1] = ay * s; o[i + 2] = az * s; o[i + 3] = cos(a / 2f) }
    fun mul(a: FloatArray, i: Int, b: FloatArray, j: Int, o: FloatArray, k: Int) {
        val ax = a[i]; val ay = a[i + 1]; val az = a[i + 2]; val aw = a[i + 3]; val bx = b[j]; val by = b[j + 1]; val bz = b[j + 2]; val bw = b[j + 3]
        o[k] = aw * bx + ax * bw + ay * bz - az * by; o[k + 1] = aw * by - ax * bz + ay * bw + az * bx; o[k + 2] = aw * bz + ax * by - ay * bx + az * bw; o[k + 3] = aw * bw - ax * bx - ay * by - az * bz
    }
    fun rot(q: FloatArray, i: Int, x: Float, y: Float, z: Float, o: FloatArray, k: Int) {
        val qx = q[i]; val qy = q[i + 1]; val qz = q[i + 2]; val qw = q[i + 3]; val tx = 2f * (qy * z - qz * y); val ty = 2f * (qz * x - qx * z); val tz = 2f * (qx * y - qy * x)
        o[k] = x + qw * tx + qy * tz - qz * ty; o[k + 1] = y + qw * ty + qz * tx - qx * tz; o[k + 2] = z + qw * tz + qx * ty - qy * tx
    }
    /** Lacet, tangage, roulis (radians), dans cet ordre. */
    fun euler(yaw: Float, pitch: Float, roll: Float, o: FloatArray, k: Int = 0) {
        val cy = cos(yaw / 2f); val sy = sin(yaw / 2f); val cp = cos(pitch / 2f); val sp = sin(pitch / 2f); val cr = cos(roll / 2f); val sr = sin(roll / 2f)
        // y * x * z
        val ax = cy * sp; val ay = sy * cp; val az = -sy * sp; val aw = cy * cp
        o[k] = ax * cr + ay * sr; o[k + 1] = ay * cr - ax * sr; o[k + 2] = az * cr + aw * sr; o[k + 3] = aw * cr - az * sr
    }
    fun norm(q: FloatArray, i: Int = 0) { val l = 1f / sqrt(q[i] * q[i] + q[i + 1] * q[i + 1] + q[i + 2] * q[i + 2] + q[i + 3] * q[i + 3]); for (k in 0..3) q[i + k] *= l }
}
