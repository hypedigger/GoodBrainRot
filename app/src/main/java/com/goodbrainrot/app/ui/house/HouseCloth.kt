package com.goodbrainrot.app.ui.house

import com.goodbrainrot.app.ui.mascot.MascotMesh
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Ce qui est trop mince pour la pâte à modeler de Clay : les toiles, les feuilles, les cordes. Faits d'une surface qu'on décrit, ou d'un fil. */
internal object HouseCloth {
    private const val S = MascotMesh.STRIDE

    fun join(vararg all: MascotMesh): MascotMesh {
        val v = FloatArray(all.sumOf { it.v.size }); val ix = ShortArray(all.sumOf { it.idx.size }); var a = 0; var b = 0
        for (m in all) { m.v.copyInto(v, a); val base = a / S; for (k in m.idx.indices) ix[b + k] = ((m.idx[k].toInt() and 0xFFFF) + base).toShort(); a += m.v.size; b += m.idx.size }
        check(v.size / S < 65536); return MascotMesh(v, ix)
    }

    /** Une toile : [p] place le point (u, v) de 0 à 1 ; [thick] son épaisseur, arrondie sur les bords. Deux faces, une tranche. */
    fun sheet(mat: Int, nu: Int, nv: Int, thick: Float, p: (Float, Float, FloatArray) -> Unit): MascotMesh {
        val w = nu + 1; val n = w * (nv + 1); val v = FloatArray(2 * n * S); val a = FloatArray(3); val b = FloatArray(3); val c = FloatArray(3); val d = FloatArray(3); val e = 1f / 512f
        for (j in 0..nv) for (i in 0..nu) { val u = i / nu.toFloat(); val t = j / nv.toFloat(); val k = j * w + i
            p(max(0f, u - e), t, a); p(min(1f, u + e), t, b); p(u, max(0f, t - e), c); p(u, min(1f, t + e), d); for (q in 0..2) { b[q] -= a[q]; d[q] -= c[q] }
            var nx = d[1] * b[2] - d[2] * b[1]; var ny = d[2] * b[0] - d[0] * b[2]; var nz = d[0] * b[1] - d[1] * b[0]; val l = max(1e-9f, sqrt(nx * nx + ny * ny + nz * nz)); nx /= l; ny /= l; nz /= l; p(u, t, a)
            val rim = i == 0 || j == 0 || i == nu || j == nv; val h = if (rim) thick * 0.22f else thick * 0.5f
            for (s in 0..1) { val g = if (s == 0) 1f else -1f; val o = (k + s * n) * S; v[o] = a[0] + nx * h * g; v[o + 1] = a[1] + ny * h * g; v[o + 2] = a[2] + nz * h * g; v[o + 3] = nx * g; v[o + 4] = ny * g; v[o + 5] = nz * g; v[o + 6] = 1f; v[o + 7] = 9f * mat } }
        val ix = ArrayList<Int>(12 * nu * nv + 12 * (nu + nv)); fun quad(q: Int, r: Int, s: Int, t: Int) { for (z in intArrayOf(q, r, s, q, s, t)) ix.add(z) }
        for (j in 0 until nv) for (i in 0 until nu) { val k = j * w + i; quad(k, k + 1, k + w + 1, k + w); quad(n + k, n + k + w, n + k + w + 1, n + k + 1) }
        for (i in 0 until nu) for (k in intArrayOf(i, nv * w + i)) quad(k, k + 1, n + k + 1, n + k)
        for (j in 0 until nv) for (k in intArrayOf(j * w, j * w + nu)) quad(k, k + w, n + k + w, n + k)
        return MascotMesh(v, ShortArray(ix.size) { ix[it].toShort() })
    }

    /** Un fil de rayon [r] qui passe par les points (x, y, z) donnés à la suite. */
    fun cord(mat: Int, r: Float, vararg q: Float): MascotMesh {
        val m = q.size / 3; val v = FloatArray((m * SIDES + 2) * S); val ix = ArrayList<Int>(); var ux = 0f; var uy = 0f; var uz = 0f
        for (k in 0 until m) {
            val a = max(0, k - 1) * 3; val b = min(m - 1, k + 1) * 3; var tx = q[b] - q[a]; var ty = q[b + 1] - q[a + 1]; var tz = q[b + 2] - q[a + 2]; val l = sqrt(tx * tx + ty * ty + tz * tz); tx /= l; ty /= l; tz /= l
            // (le repère du fil suit sa courbe sans vriller : le précédent, redressé)
            if (k == 0) { ux = if (kotlin.math.abs(ty) < 0.9f) -tz else 0f; uy = if (kotlin.math.abs(ty) < 0.9f) 0f else tz; uz = if (kotlin.math.abs(ty) < 0.9f) tx else -ty } else { val e = ux * tx + uy * ty + uz * tz; ux -= e * tx; uy -= e * ty; uz -= e * tz }
            val n = sqrt(ux * ux + uy * uy + uz * uz); ux /= n; uy /= n; uz /= n
            val wx = ty * uz - tz * uy; val wy = tz * ux - tx * uz; val wz = tx * uy - ty * ux
            for (s in 0 until SIDES) { val g = s * 2f * PI.toFloat() / SIDES; val c = cos(g); val e = sin(g); val o = (k * SIDES + s) * S; for (i in 0..2) { val d = c * floatArrayOf(ux, uy, uz)[i] + e * floatArrayOf(wx, wy, wz)[i]; v[o + i] = q[k * 3 + i] + r * d; v[o + 3 + i] = d }; v[o + 6] = 1f; v[o + 7] = 9f * mat
                if (k < m - 1) { val f = (s + 1) % SIDES; for (z in intArrayOf(k * SIDES + s, k * SIDES + f, (k + 1) * SIDES + f, k * SIDES + s, (k + 1) * SIDES + f, (k + 1) * SIDES + s)) ix.add(z) } }
        }
        for (e in 0..1) { val k = if (e == 0) 0 else m - 1; val o = (m * SIDES + e) * S; val b = (if (e == 0) 1 else m - 2) * 3; val dx = q[k * 3] - q[b]; val dy = q[k * 3 + 1] - q[b + 1]; val dz = q[k * 3 + 2] - q[b + 2]; val l = sqrt(dx * dx + dy * dy + dz * dz)
            v[o] = q[k * 3] + dx / l * r * 0.6f; v[o + 1] = q[k * 3 + 1] + dy / l * r * 0.6f; v[o + 2] = q[k * 3 + 2] + dz / l * r * 0.6f; v[o + 3] = dx / l; v[o + 4] = dy / l; v[o + 5] = dz / l; v[o + 6] = 1f; v[o + 7] = 9f * mat; for (s in 0 until SIDES) { ix.add(m * SIDES + e); ix.add(k * SIDES + s); ix.add(k * SIDES + (s + 1) % SIDES) } }
        return MascotMesh(v, ShortArray(ix.size) { ix[it].toShort() })
    }
    private const val SIDES = 8
}
