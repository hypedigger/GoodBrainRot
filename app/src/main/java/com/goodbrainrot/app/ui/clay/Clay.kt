package com.goodbrainrot.app.ui.clay

import com.goodbrainrot.app.ui.mascot.MascotGeo
import com.goodbrainrot.app.ui.mascot.MascotGeo.len
import com.goodbrainrot.app.ui.mascot.MascotGeo.len2
import com.goodbrainrot.app.ui.mascot.MascotMesh
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * De la pâte à modeler : un jouet est une suite de volumes simples, aux arêtes rondes, posés ou fondus les uns dans les
 * autres. Chacun a sa matière (0 à 7, les couleurs viennent à l'affichage). Un seul maillage lisse en sort ([mesh]).
 */
internal class Clay : MascotGeo.Solid {
    private abstract class Part(val mat: Int, val x: Float, val y: Float, val z: Float, val reach: FloatArray) {
        var blend = 0f; var cut = false
        private var c1 = 1f; private var s1 = 0f; private var c2 = 1f; private var s2 = 0f; private var turned = false
        /** Tourné de [roll] autour de z, puis de [yaw] autour de y (radians). */
        fun turn(yaw: Float, roll: Float) { c1 = cos(yaw); s1 = sin(yaw); c2 = cos(roll); s2 = sin(roll); turned = yaw != 0f || roll != 0f }
        fun far(): Float = len(reach[0], reach[1], reach[2])
        private val ball = len(reach[0], reach[1], reach[2])
        /** Trop loin pour changer quoi que ce soit à une distance de [o] ? (la sphère qui contient le volume) */
        fun idle(px: Float, py: Float, pz: Float, o: Float): Boolean { val m = o + ball + blend; if (m <= 0f) return false; val a = px - x; val b = py - y; val c = pz - z; return a * a + b * b + c * c > m * m }
        val isTurned get() = turned
        fun d(px: Float, py: Float, pz: Float): Float {
            var a = px - x; var b = py - y; var c = pz - z
            if (turned) { val u = c1 * a - s1 * c; c = s1 * a + c1 * c; a = c2 * u + s2 * b; b = c2 * b - s2 * u }
            return shape(a, b, c)
        }
        abstract fun shape(x: Float, y: Float, z: Float): Float
    }
    private val parts = ArrayList<Part>()
    private fun put(p: Part, yaw: Float, roll: Float, blend: Float, cut: Boolean): Clay { p.turn(yaw, roll); p.blend = blend; p.cut = cut; parts.add(p); return this }

    /** Boîte de demi-côtés [a] [b] [c], arêtes de rayon [r]. */
    fun box(mat: Int, x: Float, y: Float, z: Float, a: Float, b: Float, c: Float, r: Float = 0.03f, yaw: Float = 0f, roll: Float = 0f, blend: Float = 0f, cut: Boolean = false) =
        put(object : Part(mat, x, y, z, floatArrayOf(a, b, c)) {
            override fun shape(x: Float, y: Float, z: Float): Float {
                val qx = abs(x) - a + r; val qy = abs(y) - b + r; val qz = abs(z) - c + r
                return len(max(qx, 0f), max(qy, 0f), max(qz, 0f)) + min(max(qx, max(qy, qz)), 0f) - r
            }
        }, yaw, roll, blend, cut)

    /** Cylindre debout, un peu conique si [top] (rayon du haut) diffère de [rad]. */
    fun cyl(mat: Int, x: Float, y: Float, z: Float, rad: Float, half: Float, r: Float = 0.02f, top: Float = rad, yaw: Float = 0f, roll: Float = 0f, blend: Float = 0f, cut: Boolean = false) =
        put(object : Part(mat, x, y, z, floatArrayOf(max(rad, top), half, max(rad, top))) {
            override fun shape(x: Float, y: Float, z: Float): Float {
                val k = ((y / half) * 0.5f + 0.5f).coerceIn(0f, 1f)
                val a = len2(x, z) - (rad + (top - rad) * k) + r; val b = abs(y) - half + r
                return min(max(a, b), 0f) + len2(max(a, 0f), max(b, 0f)) - r
            }
        }, yaw, roll, blend, cut)

    /** Cylindre couché, son axe vers l'enfant (z). */
    fun disc(mat: Int, x: Float, y: Float, z: Float, rad: Float, half: Float, r: Float = 0.02f, yaw: Float = 0f, blend: Float = 0f, cut: Boolean = false) =
        put(object : Part(mat, x, y, z, floatArrayOf(rad, rad, half)) {
            override fun shape(x: Float, y: Float, z: Float): Float { val a = len2(x, y) - rad + r; val b = abs(z) - half + r; return min(max(a, b), 0f) + len2(max(a, 0f), max(b, 0f)) - r }
        }, yaw, 0f, blend, cut)

    fun ball(mat: Int, x: Float, y: Float, z: Float, a: Float, b: Float = a, c: Float = a, yaw: Float = 0f, roll: Float = 0f, blend: Float = 0f, cut: Boolean = false) =
        put(object : Part(mat, x, y, z, floatArrayOf(a, b, c)) {
            override fun shape(x: Float, y: Float, z: Float) = if (a == b && b == c) len(x, y, z) - a else MascotGeo.ell(x, y, z, a, b, c)
        }, yaw, roll, blend, cut)

    /** Bâton rond de (x, y, z) à (u, v, w). */
    fun rod(mat: Int, x: Float, y: Float, z: Float, u: Float, v: Float, w: Float, r: Float, end: Float = r, blend: Float = 0f): Clay {
        val mx = (x + u) / 2; val my = (y + v) / 2; val mz = (z + w) / 2; val hx = (u - x) / 2; val hy = (v - y) / 2; val hz = (w - z) / 2; val l2 = hx * hx + hy * hy + hz * hz; val m = max(r, end)
        return put(object : Part(mat, mx, my, mz, floatArrayOf(abs(hx) + m, abs(hy) + m, abs(hz) + m)) {
            override fun shape(x: Float, y: Float, z: Float): Float { val t = ((x * hx + y * hy + z * hz) / l2).coerceIn(-1f, 1f); return len(x - hx * t, y - hy * t, z - hz * t) - (r + (end - r) * (t * 0.5f + 0.5f)) }
        }, 0f, 0f, blend, false)
    }

    /** Anneau : couché ([flat]) ou debout face à l'enfant. */
    fun ring(mat: Int, x: Float, y: Float, z: Float, rad: Float, r: Float, flat: Boolean = true, yaw: Float = 0f, roll: Float = 0f, blend: Float = 0f) =
        put(object : Part(mat, x, y, z, if (flat) floatArrayOf(rad + r, r, rad + r) else floatArrayOf(rad + r, rad + r, r)) {
            override fun shape(x: Float, y: Float, z: Float) = if (flat) len2(len2(x, z) - rad, y) - r else len2(len2(x, y) - rad, z) - r
        }, yaw, roll, blend, false)

    /** Une forme à part : [f] donne la distance, [a] [b] [c] ses demi-dimensions autour de (x, y, z). */
    fun form(mat: Int, x: Float, y: Float, z: Float, a: Float, b: Float, c: Float, yaw: Float = 0f, roll: Float = 0f, blend: Float = 0f, cut: Boolean = false, f: (Float, Float, Float) -> Float) =
        put(object : Part(mat, x, y, z, floatArrayOf(a, b, c)) { override fun shape(x: Float, y: Float, z: Float) = f(x, y, z) }, yaw, roll, blend, cut)

    override fun d(x: Float, y: Float, z: Float): Float {
        var o = 1e3f
        for (i in 0 until parts.size) { val p = parts[i]; if (!p.cut && p.idle(x, y, z, o)) continue; val e = p.d(x, y, z)
            o = if (p.cut) (if (p.blend > 0f) MascotGeo.smax(o, -e, p.blend) else max(o, -e)) else if (p.blend > 0f) MascotGeo.smin(o, e, p.blend) else min(o, e) }
        return o
    }
    override fun mat(x: Float, y: Float, z: Float): Int {
        var o = 1e3f; var m = 0
        for (i in 0 until parts.size) { val p = parts[i]; if (!p.cut && p.idle(x, y, z, o)) continue; val e = p.d(x, y, z); if (p.cut) { if (-e > o - 0.004f) { m = p.mat; o = max(o, -e) } } else if (e < o) { o = e; m = p.mat } }
        return m
    }

    /** Le maillage, avec une maille de [h]. */
    fun mesh(h: Float): MascotMesh {
        val lo = floatArrayOf(1e3f, 1e3f, 1e3f); val hi = floatArrayOf(-1e3f, -1e3f, -1e3f)
        for (p in parts) if (!p.cut) { val c = floatArrayOf(p.x, p.y, p.z)
            for (i in 0..2) { val e = if (p.isTurned) p.far() else p.reach[i]; lo[i] = min(lo[i], c[i] - e); hi[i] = max(hi[i], c[i] + e) } }
        val m = h * 2.2f
        return MascotGeo.mesh(this, lo[0] - m, lo[1] - m, lo[2] - m, hi[0] + m, hi[1] + m, hi[2] + m, h)
    }
}

internal inline fun clay(h: Float, f: Clay.() -> Unit): MascotMesh = Clay().apply(f).mesh(h)

/** Huit couleurs (0xRRVVBB) et leur brillance. Au-delà de 4 : la matière éclaire ([glow]). */
internal fun palette(vararg c: Pair<Int, Float>): FloatArray {
    val o = FloatArray(32)
    for (i in 0 until 8) { val q = c.getOrElse(i) { c.last() }; o[i * 4] = (q.first shr 16 and 255) / 255f; o[i * 4 + 1] = (q.first shr 8 and 255) / 255f; o[i * 4 + 2] = (q.first and 255) / 255f; o[i * 4 + 3] = q.second }
    return o
}
/** Brillance d'une matière qui éclaire, de 0 à 1. */
internal fun glow(k: Float): Float = 4f + k
