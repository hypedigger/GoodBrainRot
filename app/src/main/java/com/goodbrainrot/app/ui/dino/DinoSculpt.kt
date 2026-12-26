package com.goodbrainrot.app.ui.dino

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// ===========================================================================
// La pâte à modeler : un animal est une addition de boules et de boudins qui se fondent les uns dans les autres (champ de
// distance). On en tire une seule peau lisse, et chaque sommet sait quels os le portent. Aucun modèle téléchargé.
// ===========================================================================

/**
 * Une boule (centre, trois rayons) ou un boudin (deux bouts, deux rayons), portée par l'os [bone] et fondue dans ce qui
 * précède sur l'épaisseur [k]. On ne décrit que le côté gauche de l'animal (x positif) : l'autre est son reflet.
 * [cut] : au lieu de s'ajouter, il creuse (l'intérieur d'une oreille). [rot] : une boule penchée (les trois axes, à la suite).
 */
internal class Prim(val bone: Int, val k: Float, val ball: Boolean, val a: Float, val b: Float, val c: Float, val d: Float, val e: Float, val f: Float, val r0: Float = 0f, val r1: Float = 0f, val cut: Boolean = false, val rot: FloatArray? = null) {
    fun dist(x: Float, y: Float, z: Float): Float {
        var px = x - a; var py = y - b; var pz = z - c
        if (ball) {
            rot?.let { m -> val ox = px; val oy = py; val oz = pz; px = ox * m[0] + oy * m[1] + oz * m[2]; py = ox * m[3] + oy * m[4] + oz * m[5]; pz = ox * m[6] + oy * m[7] + oz * m[8] }
            val ux = px / d; val uy = py / e; val uz = pz / f; val k0 = sqrt(ux * ux + uy * uy + uz * uz)
            val vx = ux / d; val vy = uy / e; val vz = uz / f; return k0 * (k0 - 1f) / (sqrt(vx * vx + vy * vy + vz * vz) + 1e-6f)
        }
        val bx = d - a; val by = e - b; val bz = f - c
        val h = ((px * bx + py * by + pz * bz) / (bx * bx + by * by + bz * bz)).coerceIn(0f, 1f)
        val qx = px - h * bx; val qy = py - h * by; val qz = pz - h * bz
        return sqrt(qx * qx + qy * qy + qz * qz) - (r0 + (r1 - r0) * h)
    }
}
internal fun ball(bone: Int, k: Float, x: Float, y: Float, z: Float, rx: Float, ry: Float, rz: Float) = Prim(bone, k, true, x, y, z, rx, ry, rz)
internal fun roll(bone: Int, k: Float, ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, r0: Float, r1: Float) = Prim(bone, k, false, ax, ay, az, bx, by, bz, r0, r1)

/** Une boule penchée : tournée de [dx], [dy], [dz] degrés autour de chaque axe, dans cet ordre. */
internal fun egg(bone: Int, k: Float, x: Float, y: Float, z: Float, rx: Float, ry: Float, rz: Float, dx: Float = 0f, dy: Float = 0f, dz: Float = 0f): Prim {
    val m = FloatArray(16); M4.id(m); M4.rz(m, dz); M4.ry(m, dy); M4.rx(m, dx); return Prim(bone, k, true, x, y, z, rx, ry, rz, rot = floatArrayOf(m[0], m[1], m[2], m[4], m[5], m[6], m[8], m[9], m[10]))
}
/** La même, en creux. */
internal fun cup(k: Float, x: Float, y: Float, z: Float, rx: Float, ry: Float, rz: Float, dx: Float = 0f, dy: Float = 0f, dz: Float = 0f) = egg(0, k, x, y, z, rx, ry, rz, dx, dy, dz).let { Prim(0, k, true, x, y, z, rx, ry, rz, cut = true, rot = it.rot) }

internal fun smin(a: Float, b: Float, k: Float): Float { if (k <= 0f) return min(a, b); val h = max(k - abs(a - b), 0f) / k; return min(a, b) - h * h * k * 0.25f }
internal fun smax(a: Float, b: Float, k: Float) = -smin(-a, -b, k)
internal fun blend(p: List<Prim>, x: Float, y: Float, z: Float): Float {
    val ax = abs(x); var d = p[0].dist(ax, y, z)
    for (i in 1 until p.size) { val q = p[i]; d = if (q.cut) smax(d, -q.dist(ax, y, z), q.k) else smin(d, q.dist(ax, y, z), q.k) }
    return d
}

internal fun interface Field { fun at(x: Float, y: Float, z: Float): Float }

/** Sommets d'une peau : position et normale (6 flottants), triangles. */
internal class Skin(val p: FloatArray, val ix: IntArray) { val n get() = p.size / 6 }

internal object Sculpt {
    /**
     * Tire la surface d'un champ, dans une boîte, avec une maille de [h] : un sommet par case traversée, ramené exactement
     * sur la surface ; la normale vient du champ lui-même, donc l'éclairage est parfaitement lisse.
     */
    fun skin(f: Field, box: FloatArray, h: Float): Skin {
        val nx = ((box[3] - box[0]) / h).toInt() + 2; val ny = ((box[4] - box[1]) / h).toInt() + 2; val nz = ((box[5] - box[2]) / h).toInt() + 2
        val v = FloatArray(nx * ny * nz)
        // loin de la surface, une valeur grossière suffit : on évalue un coin sur quatre, puis on affine autour
        val far = h * 9f; val s = 4
        fun at(i: Int, j: Int, k: Int) = f.at(box[0] + i * h, box[1] + j * h, box[2] + k * h)
        for (k0 in 0 until nz step s) for (j0 in 0 until ny step s) for (i0 in 0 until nx step s) {
            val m = at(i0 + 1, j0 + 1, k0 + 1); val skip = abs(m) > far
            for (k in k0 until min(nz, k0 + s)) for (j in j0 until min(ny, j0 + s)) for (i in i0 until min(nx, i0 + s)) v[(k * ny + j) * nx + i] = if (skip) m else at(i, j, k)
        }
        val id = IntArray(nx * ny * nz) { -1 }; var p = FloatArray(6 * 4096); var n = 0; val g = FloatArray(3)
        for (k in 0 until nz - 1) for (j in 0 until ny - 1) for (i in 0 until nx - 1) {
            var sx = 0f; var sy = 0f; var sz = 0f; var cuts = 0; var inside = 0
            for (c in 0..7) if (v[((k + (c shr 2)) * ny + j + ((c shr 1) and 1)) * nx + i + (c and 1)] < 0f) inside++
            if (inside == 0 || inside == 8) continue
            for (axis in 0..2) for (q in 0..3) {
                val a = q and 1; val b = q shr 1
                val i0 = if (axis == 0) 0 else a; val j0 = if (axis == 1) 0 else if (axis == 0) a else b; val k0 = if (axis == 2) 0 else b
                val d0 = v[((k + k0) * ny + j + j0) * nx + i + i0]; val d1 = v[((k + k0 + (if (axis == 2) 1 else 0)) * ny + j + j0 + (if (axis == 1) 1 else 0)) * nx + i + i0 + (if (axis == 0) 1 else 0)]
                if ((d0 < 0f) == (d1 < 0f)) continue
                val t = d0 / (d0 - d1); cuts++
                sx += i0 + (if (axis == 0) t else 0f); sy += j0 + (if (axis == 1) t else 0f); sz += k0 + (if (axis == 2) t else 0f)
            }
            if (cuts == 0) continue
            var x = box[0] + (i + sx / cuts) * h; var y = box[1] + (j + sy / cuts) * h; var z = box[2] + (k + sz / cuts) * h
            for (r in 0..1) { val d = f.at(x, y, z).coerceIn(-h, h); slope(f, x, y, z, g); x -= g[0] * d * 0.9f; y -= g[1] * d * 0.9f; z -= g[2] * d * 0.9f }
            slope(f, x, y, z, g)
            if (n * 6 + 6 > p.size) p = p.copyOf(p.size * 2)
            val o = n * 6; p[o] = x; p[o + 1] = y; p[o + 2] = z; p[o + 3] = g[0]; p[o + 4] = g[1]; p[o + 5] = g[2]
            id[(k * ny + j) * nx + i] = n++
        }
        var ix = IntArray(4096 * 6); var ni = 0
        fun quad(a: Int, b: Int, c: Int, d: Int, flip: Boolean) {
            if (a < 0 || b < 0 || c < 0 || d < 0) return
            if (ni + 6 > ix.size) ix = ix.copyOf(ix.size * 2)
            if (flip) { ix[ni++] = a; ix[ni++] = c; ix[ni++] = b; ix[ni++] = a; ix[ni++] = d; ix[ni++] = c } else { ix[ni++] = a; ix[ni++] = b; ix[ni++] = c; ix[ni++] = a; ix[ni++] = c; ix[ni++] = d }
        }
        for (k in 1 until nz - 1) for (j in 1 until ny - 1) for (i in 1 until nx - 1) {
            val o = (k * ny + j) * nx + i; val s0 = v[o] < 0f
            if (s0 != (v[o + 1] < 0f)) quad(id[o - nx - nx * ny], id[o - nx * ny], id[o], id[o - nx], !s0)
            if (s0 != (v[o + nx] < 0f)) quad(id[o - 1 - nx * ny], id[o - 1], id[o], id[o - nx * ny], !s0)
            if (s0 != (v[o + nx * ny] < 0f)) quad(id[o - 1 - nx], id[o - nx], id[o], id[o - 1], !s0)
        }
        return Skin(p.copyOf(n * 6), ix.copyOf(ni))
    }

    /** Des fils (moustaches) : chacun passe par trois points (9 nombres) et s'affine de [r] à presque rien ; le côté droit est le reflet. */
    fun threads(list: List<FloatArray>, r: Float): Skin {
        val rows = 9; val cols = 5; val p = ArrayList<Float>(); val ix = ArrayList<Int>()
        for (q in list) for (s in intArrayOf(1, -1)) { val base = p.size / 6
            for (i in 0..rows) { val t = i.toFloat() / rows; val u = 1f - t; val c = FloatArray(3) { u * u * q[it] + 2f * u * t * q[3 + it] + t * t * q[6 + it] }; val d = FloatArray(3) { 2f * u * (q[3 + it] - q[it]) + 2f * t * (q[6 + it] - q[3 + it]) }
                val l = sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]); val h = sqrt(d[0] * d[0] + d[2] * d[2]); val ax = -d[2] / h; val az = d[0] / h; val bx = -d[1] * d[0] / (h * l); val by = h / l; val bz = -d[1] * d[2] / (h * l); val w = r * (1f - 0.75f * t)
                for (j in 0 until cols) { val a = 6.2831853f * j / cols; val x = kotlin.math.cos(a); val y = kotlin.math.sin(a); val nx = ax * x + bx * y; val ny = by * y; val nz = az * x + bz * y; p += s * (c[0] + nx * w); p += c[1] + ny * w; p += c[2] + nz * w; p += s * nx; p += ny; p += nz } }
            for (i in 0 until rows) for (j in 0 until cols) { val a = base + i * cols + j; val b = base + i * cols + (j + 1) % cols; ix += a; ix += b; ix += b + cols; ix += a; ix += b + cols; ix += a + cols } }
        return Skin(p.toFloatArray(), ix.toIntArray())
    }

    /** Pente du champ, normée (quatre mesures en tétraèdre). */
    fun slope(f: Field, x: Float, y: Float, z: Float, out: FloatArray) {
        val e = 0.0022f
        val a = f.at(x + e, y - e, z - e); val b = f.at(x - e, y - e, z + e); val c = f.at(x - e, y + e, z - e); val d = f.at(x + e, y + e, z + e)
        val gx = a - b - c + d; val gy = -a - b + c + d; val gz = -a + b - c + d; val l = sqrt(gx * gx + gy * gy + gz * gz).coerceAtLeast(1e-9f)
        out[0] = gx / l; out[1] = gy / l; out[2] = gz / l
    }

    /** Boîte qui contient les boules et boudins (et leur reflet), avec un peu d'air. */
    fun box(p: List<Prim>, air: Float = 0.06f): FloatArray {
        val b = floatArrayOf(9f, 9f, 9f, -9f, -9f, -9f)
        fun add(x: Float, y: Float, z: Float, rx: Float, ry: Float, rz: Float) {
            b[3] = max(b[3], abs(x) + rx); b[0] = min(b[0], -abs(x) - rx); b[1] = min(b[1], y - ry); b[4] = max(b[4], y + ry); b[2] = min(b[2], z - rz); b[5] = max(b[5], z + rz)
        }
        for (q in p) if (q.cut) continue else if (q.rot != null) { val r = max(q.d, max(q.e, q.f)); add(q.a, q.b, q.c, r, r, r) } else if (q.ball) add(q.a, q.b, q.c, q.d, q.e, q.f) else { add(q.a, q.b, q.c, q.r0, q.r0, q.r0); add(q.d, q.e, q.f, q.r1, q.r1, q.r1) }
        for (i in 0..2) { b[i] -= air; b[i + 3] += air }
        return b
    }

    /**
     * Les trois os qui portent le mieux ce point, et leurs poids : la peau suit la boule la plus proche, et se partage en
     * douceur aux articulations. [other] : l'os du côté droit, pour les os doubles.
     */
    fun weights(p: List<Prim>, x: Float, y: Float, z: Float, out: FloatArray, sum: FloatArray, other: (Int) -> Int = Bones::other) {
        java.util.Arrays.fill(sum, 0f); var near = 9f; val ax = abs(x)
        for (q in p) if (!q.cut) near = min(near, q.dist(ax, y, z))
        for (q in p) { if (q.cut) continue; val d = q.dist(ax, y, z) - near; if (d < 0.25f) sum[if (x < 0f) other(q.bone) else q.bone] += exp(-d / 0.034f) }
        var tot = 0f
        for (k in 0..2) { var best = 0; for (i in sum.indices) if (sum[i] > sum[best]) best = i; out[k] = best.toFloat(); out[4 + k] = sum[best]; tot += sum[best]; sum[best] = 0f }
        for (k in 0..2) out[4 + k] /= tot
    }
}

/** Le squelette, le même pour toutes les espèces. Les os doubles sont donnés à gauche ; [other] rend celui de droite. */
internal object Bones {
    const val HIPS = 0; const val CHEST = 1; const val NECK = 2          // 2, 3, 4
    const val HEAD = 5; const val JAW = 6; const val TAIL = 7            // 7 à 10
    const val LEG = 11                                                  // avant gauche 11-13, avant droite 14-16, arrière gauche 17-19, arrière droite 20-22
    /** Oreilles (gauche 23, droite 24) ; le bout d'écharpe qui pend. Seulement pour les compagnons à poil ou à plumes. */
    const val EAR = 23; const val LOOSE = 25
    /** Ailes du dragon : le bras (26, 27), puis la main (28, 29). */
    const val WING = 26; const val TIP = 28
    const val COUNT = 30
    fun leg(i: Int, part: Int) = LEG + i * 3 + part
    fun other(b: Int): Int = when (b) { in 11..13 -> b + 3; in 17..19 -> b + 3; EAR, WING, TIP -> b + 1; else -> b }
}
