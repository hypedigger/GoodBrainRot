package com.goodbrainrot.app.ui.mascot

import java.util.Random
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// BrainRot, la mascotte : ses formes, entièrement calculées (aucun modèle importé).
//
// Le corps est une sphère de cubes dont chaque sommet est poussé vers l'extérieur par des chapelets de boules :
// dans un chapelet elles fondent en un boudin, d'un chapelet à l'autre elles se cognent et laissent un pli net.
// C'est ce qui donne les circonvolutions dodues. La grande plaque lisse du visage est un chapelet comme un autre.
// Les membres et les costumes sont des volumes implicites (distances) transformés en maillage lisse ([mesh]).
//
// Kotlin pur, sans Android : les tests et l'aperçu sur PC utilisent exactement les mêmes formes.
// ===========================================================================

/** Maillage indexé : position (3), normale (3), occlusion, matière. */
internal class MascotMesh(val v: FloatArray, val idx: ShortArray) {
    val vertices get() = v.size / STRIDE
    companion object { const val STRIDE = 8 }
}

internal object MascotGeo {
    /** Demi-axes du corps. */
    const val RX = 1.13f; const val RY = 0.90f; const val RZ = 0.97f
    /** Longueur du bras jusqu'au poignet, dans le maillage au repos. */
    const val ARM = 0.52f
    const val LEG = 0.40f

    // ------------------------------------------------------------------ le corps
    private class Ball(val g: Int, val x: Float, val y: Float, val z: Float, val r: Float) {
        val c = r * r - x * x - y * y - z * z
    }

    private val balls: List<Ball> by lazy { layout() }
    private var groups = 0

    /** Le visage occupe l'avant ; renvoie > 0 à l'intérieur. */
    private fun faceMask(x: Float, y: Float, z: Float): Float {
        val a = x / 0.66f; val b = (y + 0.06f) / 0.70f
        return if (z <= 0f) -1f else 1f - (a * a + b * b)
    }

    private fun layout(): List<Ball> {
        val out = ArrayList<Ball>()
        // --- le visage : un front en deux lobes, des joues, un menton festonné
        // (direction, portée depuis le centre du corps, rayon de la boule)
        fun face(x: Float, y: Float, z: Float, reach: Float, r: Float) {
            val k = (reach - r) / len(x, y, z)
            out.add(Ball(0, x * k, y * k, z * k, r)); if (x != 0f) out.add(Ball(0, -x * k, y * k, z * k, r))
        }
        face(0f, -0.04f, 1f, 1.120f, 0.80f)
        face(0.36f, 0.40f, 0.84f, 1.165f, 0.50f)
        face(0.52f, -0.10f, 0.85f, 1.165f, 0.50f)
        face(0.47f, -0.46f, 0.76f, 1.150f, 0.42f)
        face(0.17f, -0.63f, 0.76f, 1.140f, 0.37f)
        var g = 1
        // --- les plis : des graines qui se repoussent sur la moitié droite, reliées par deux ou trois, puis le miroir
        val rnd = Random(20)
        val n = 60
        val p = Array(n) { FloatArray(3) }
        for (q in p) do { for (k in 0..2) q[k] = rnd.nextFloat() * 2f - 1f; unit(q); q[0] = abs(q[0]) } while (faceMask(q[0], q[1], q[2]) > 0f)
        repeat(260) {
            for (i in 0 until n) {
                val a = p[i]; var fx = 0f; var fy = 0f; var fz = 0f
                for (j in 0 until n) if (j != i) {
                    val b = p[j]; val dx = a[0] - b[0]; val dy = a[1] - b[1]; val dz = a[2] - b[2]
                    val d = sqrt(dx * dx + dy * dy + dz * dz) + 1e-4f
                    if (d < 0.50f) { val f = (0.50f - d) / d * 0.10f; fx += dx * f; fy += dy * f; fz += dz * f }
                }
                // le sillon du milieu et le bord du visage repoussent aussi
                if (a[0] < 0.155f) fx += (0.155f - a[0]) * 0.5f
                val m = faceMask(a[0], a[1], a[2])
                if (m > -0.10f) { val l = sqrt(a[0] * a[0] + a[1] * a[1]) + 1e-3f; val f = (m + 0.10f) * 0.22f; fx += a[0] / l * f; fy += a[1] / l * f; fz -= f }
                a[0] += fx; a[1] += fy; a[2] += fz; if (a[0] < 0.02f) a[0] = 0.02f
                unit(a)
            }
        }
        val used = BooleanArray(n)
        val order = (0 until n).sortedByDescending { p[it][1] + 0.4f * p[it][2] }
        for (s in order) {
            if (used[s]) continue
            used[s] = true
            val chain = arrayListOf(s)
            val want = 1 + rnd.nextInt(3)
            while (chain.size < want) {
                val a = p[chain.last()]; val before = if (chain.size > 1) p[chain[chain.size - 2]] else null
                val next = (0 until n).filter { !used[it] }.minByOrNull { j ->
                    val b = p[j]; var c = dist(a, b)
                    if (before != null) c += 0.30f * ((a[0] - before[0]) * (a[0] - b[0]) + (a[1] - before[1]) * (a[1] - b[1]) + (a[2] - before[2]) * (a[2] - b[2])) / (dist(a, before) * dist(a, b) + 1e-4f) + 0.12f
                    c
                } ?: break
                if (dist(a, p[next]) > 0.45f) break
                used[next] = true; chain.add(next)
            }
            val size = 0.183f + rnd.nextFloat() * 0.045f
            val swell = rnd.nextFloat() * 6f
            // de petits pas le long du chapelet, un peu ondulés : un boudin, pas un tuyau
            val pts = ArrayList<FloatArray>()
            if (chain.size == 1) pts.add(p[s])
            for (k in 0 until chain.size - 1) {
                val a = p[chain[k]]; val b = p[chain[k + 1]]
                val steps = 4
                for (t in 0..steps) if (t > 0 || k == 0) {
                    val u = t / steps.toFloat()
                    pts.add(floatArrayOf(a[0] + (b[0] - a[0]) * u, a[1] + (b[1] - a[1]) * u, a[2] + (b[2] - a[2]) * u).also { unit(it) })
                }
            }
            for ((k, q) in pts.withIndex()) {
                val end = if (k == 0 || k == pts.size - 1) 1.05f else 0.97f
                val r = size * end * (1f + 0.045f * sin(k * 1.7f + swell))
                val c = 1.12f - r
                out.add(Ball(g, q[0] * c, q[1] * c, q[2] * c, r)); out.add(Ball(g + 1, -q[0] * c, q[1] * c, q[2] * c, r))
            }
            g += 2
        }
        groups = g
        return out
    }

    private val COS8 = floatArrayOf(1f, 0.7071f, 0f, -0.7071f, -1f, -0.7071f, 0f, 0.7071f)

    /** Rayon du corps dans la direction (x, y, z) (dans [best]). */
    private fun radius(x: Float, y: Float, z: Float, scratch: FloatArray, best: FloatArray) {
        java.util.Arrays.fill(scratch, 0.80f)
        for (b in balls) {
            val d = x * b.x + y * b.y + z * b.z
            val s = b.c + d * d
            if (s <= 0f || d < 0f) continue
            val r = d + sqrt(s)
            val o = scratch[b.g]
            // maximum adouci : les boules d'un même chapelet fondent l'une dans l'autre
            val k = if (b.g == 0) 0.045f else 0.05f
            val h = max(k - abs(o - r), 0f) / k
            scratch[b.g] = max(o, r) + h * h * k * 0.25f
        }
        var m1 = 0.80f; var m2 = 0.80f
        for (r in scratch) if (r > m1) { m2 = m1; m1 = r } else if (r > m2) m2 = r
        // arête du pli à peine arrondie (sans quoi elle scintille)
        val k = 0.022f; val h = max(k - (m1 - m2), 0f) / k
        best[0] = m1 + h * h * k * 0.25f
    }

    /** Le corps, avec [n] carreaux par côté de cube (6 faces). Matière 0. */
    fun body(n: Int): MascotMesh {
        val side = n + 1
        val v = FloatArray(6 * side * side * MascotMesh.STRIDE)
        val scratch = FloatArray(balls.maxOf { it.g } + 1); val best = FloatArray(1)
        val d = FloatArray(3); val a = FloatArray(3); val b = FloatArray(3)
        fun dir(f: Int, u: Float, w: Float) {
            // carreaux de taille égale sur la sphère
            val s = kotlin.math.tan(u * 0.7853982f); val t = kotlin.math.tan(w * 0.7853982f)
            when (f) {
                0 -> { d[0] = s; d[1] = t; d[2] = 1f }
                1 -> { d[0] = -s; d[1] = t; d[2] = -1f }
                2 -> { d[0] = 1f; d[1] = t; d[2] = -s }
                3 -> { d[0] = -1f; d[1] = t; d[2] = s }
                4 -> { d[0] = s; d[1] = 1f; d[2] = -t }
                else -> { d[0] = s; d[1] = -1f; d[2] = t }
            }
            unit(d)
        }
        fun point(x: Float, y: Float, z: Float, o: FloatArray) {
            radius(x, y, z, scratch, best); val r = best[0]
            o[0] = x * r * RX; o[1] = y * r * RY; o[2] = z * r * RZ
        }
        var o = 0
        val c = FloatArray(3); val t1 = FloatArray(3); val t2 = FloatArray(3)
        for (f in 0 until 6) for (j in 0..n) for (i in 0..n) {
            dir(f, i * 2f / n - 1f, j * 2f / n - 1f)
            val x = d[0]; val y = d[1]; val z = d[2]
            if (x < -1e-5f) { o += MascotMesh.STRIDE; continue }          // l'autre moitié : le miroir, plus bas
            point(x, y, z, c); val here = best[0]
            // deux tangentes, par différences
            if (abs(y) < 0.9f) { t1[0] = z; t1[1] = 0f; t1[2] = -x } else { t1[0] = 0f; t1[1] = -z; t1[2] = y }
            unit(t1)
            t2[0] = y * t1[2] - z * t1[1]; t2[1] = z * t1[0] - x * t1[2]; t2[2] = x * t1[1] - y * t1[0]
            val e = 0.011f
            fun diff(t: FloatArray, out: FloatArray) {
                d[0] = x + t[0] * e; d[1] = y + t[1] * e; d[2] = z + t[2] * e; unit(d); point(d[0], d[1], d[2], out)
                val px = out[0]; val py = out[1]; val pz = out[2]
                d[0] = x - t[0] * e; d[1] = y - t[1] * e; d[2] = z - t[2] * e; unit(d); point(d[0], d[1], d[2], out)
                out[0] = px - out[0]; out[1] = py - out[1]; out[2] = pz - out[2]
            }
            diff(t1, a); diff(t2, b)
            // les plis : là où la surface est plus basse que ses alentours
            var around = 0f
            for (k in 0 until 8) {
                val u = COS8[k] * 0.075f; val w = COS8[(k + 6) % 8] * 0.075f
                d[0] = x + t1[0] * u + t2[0] * w; d[1] = y + t1[1] * u + t2[1] * w; d[2] = z + t1[2] * u + t2[2] * w; unit(d)
                radius(d[0], d[1], d[2], scratch, best); around += best[0]
            }
            val hollow = around / 8f - here
            var nx = a[1] * b[2] - a[2] * b[1]; var ny = a[2] * b[0] - a[0] * b[2]; var nz = a[0] * b[1] - a[1] * b[0]
            if (nx * x + ny * y + nz * z < 0f) { nx = -nx; ny = -ny; nz = -nz }
            val l = 1f / sqrt(nx * nx + ny * ny + nz * nz)
            v[o] = c[0]; v[o + 1] = c[1]; v[o + 2] = c[2]; v[o + 3] = nx * l; v[o + 4] = ny * l; v[o + 5] = nz * l
            v[o + 6] = 1f - smooth((hollow + 0.004f) / 0.034f); v[o + 7] = 0f
            o += MascotMesh.STRIDE
        }
        val s8 = MascotMesh.STRIDE
        for (f in 0 until 6) for (j in 0..n) for (i in 0..n) {
            val to = (f * side * side + j * side + i) * s8
            dir(f, i * 2f / n - 1f, j * 2f / n - 1f)
            if (d[0] >= -1e-5f) continue
            val from = ((if (f == 3) 2 else f) * side * side + j * side + n - i) * s8
            System.arraycopy(v, from, v, to, s8); v[to] = -v[to]; v[to + 3] = -v[to + 3]
        }
        val idx = ShortArray(6 * n * n * 6); var k = 0
        for (f in 0 until 6) for (j in 0 until n) for (i in 0 until n) {
            val s = f * side * side + j * side + i
            idx[k++] = s.toShort(); idx[k++] = (s + 1).toShort(); idx[k++] = (s + side + 1).toShort()
            idx[k++] = s.toShort(); idx[k++] = (s + side + 1).toShort(); idx[k++] = (s + side).toShort()
        }
        return MascotMesh(v, idx)
    }

    // ------------------------------------------------------------------ volumes implicites -> maillage
    /** Un volume : distance signée au point, et matière de ce point. */
    interface Solid {
        fun d(x: Float, y: Float, z: Float): Float
        fun mat(x: Float, y: Float, z: Float): Int = 0
    }

    /**
     * Allège un maillage : les sommets d'une même petite case, de même matière et tournés du même côté, n'en font plus qu'un.
     * La case suit la finesse du maillage ([k] arêtes), donc un détail fin le reste.
     */
    fun thin(m: MascotMesh, k: Float = 1.9f): MascotMesh {
        val st = MascotMesh.STRIDE; val v = m.v; val n = m.vertices; var edge = 0.0; val tris = m.idx.size / 3; if (tris < 400) return m
        fun at(i: Int) = (m.idx[i].toInt() and 0xFFFF) * st
        for (t in 0 until tris) { val a = at(3 * t); val b = at(3 * t + 1); val x = v[a] - v[b]; val y = v[a + 1] - v[b + 1]; val z = v[a + 2] - v[b + 2]; edge += sqrt(x * x + y * y + z * z) }
        val h = (edge / tris).toFloat() * k; val to = IntArray(n); val of = HashMap<Long, Int>(n / 2); val out = ArrayList<FloatArray>()
        for (i in 0 until n) { val o = i * st; val ax = abs(v[o + 3]); val ay = abs(v[o + 4]); val az = abs(v[o + 5]); val side = if (ax >= ay && ax >= az) (if (v[o + 3] > 0) 0 else 1) else if (ay >= az) (if (v[o + 4] > 0) 2 else 3) else (if (v[o + 5] > 0) 4 else 5)
            fun cell(x: Float) = (kotlin.math.floor(x / h).toLong() + 32768L) and 0xFFFFL
            val key = (cell(v[o]) shl 47) xor (cell(v[o + 1]) shl 31) xor (cell(v[o + 2]) shl 15) xor (side.toLong() shl 12) xor (v[o + 7].toLong() and 7L)
            val q = of.getOrPut(key) { out.add(FloatArray(st + 1).also { it[7] = v[o + 7] }); out.size - 1 }; to[i] = q; val c = out[q]; for (e in 0..6) c[e] += v[o + e]; c[st] += 1f }
        val w = FloatArray(out.size * st); for ((q, c) in out.withIndex()) { val o = q * st; for (e in 0..6) w[o + e] = c[e] / c[st]; val l = 1f / (sqrt(w[o + 3] * w[o + 3] + w[o + 4] * w[o + 4] + w[o + 5] * w[o + 5]) + 1e-6f); for (e in 3..5) w[o + e] *= l; w[o + 7] = c[7] }
        val ix = ShortArray(m.idx.size); var e = 0; for (t in 0 until tris) { val a = to[at(3 * t) / st]; val b = to[at(3 * t + 1) / st]; val c = to[at(3 * t + 2) / st]; if (a != b && b != c && a != c) { ix[e++] = a.toShort(); ix[e++] = b.toShort(); ix[e++] = c.toShort() } }
        return MascotMesh(w, ix.copyOf(e))
    }

    /**
     * Maillage lisse d'un volume par « surface nets » : un sommet par case traversée, posé sur la surface, normale tirée du
     * gradient. Les cases loin de la surface sont écartées par blocs.
     */
    fun mesh(s: Solid, x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, h: Float): MascotMesh {
        val nx = ((x1 - x0) / h).toInt() + 2; val ny = ((y1 - y0) / h).toInt() + 2; val nz = ((z1 - z0) / h).toInt() + 2
        val f = FloatArray(nx * ny * nz) { 1f }
        val blk = 4
        for (k in 0 until nz step blk) for (j in 0 until ny step blk) for (i in 0 until nx step blk) {
            val c = blk * 0.5f
            val dc = s.d(x0 + (i + c) * h, y0 + (j + c) * h, z0 + (k + c) * h)
            val far = abs(dc) > h * blk * 1.45f
            for (kk in k until min(k + blk, nz)) for (jj in j until min(j + blk, ny)) for (ii in i until min(i + blk, nx))
                f[(kk * ny + jj) * nx + ii] = if (far) dc else s.d(x0 + ii * h, y0 + jj * h, z0 + kk * h)
        }
        val at = IntArray(nx * ny * nz) { -1 }
        val vs = Floats(); val ids = Shorts()
        var count = 0
        for (k in 0 until nz - 1) for (j in 0 until ny - 1) for (i in 0 until nx - 1) {
            var neg = 0
            var sx = 0f; var sy = 0f; var sz = 0f; var cr = 0
            for (c in 0 until 8) if (f[((k + (c shr 2)) * ny + j + ((c shr 1) and 1)) * nx + i + (c and 1)] < 0f) neg++
            if (neg == 0 || neg == 8) continue
            for (c in 0 until 8) for (ax in 0 until 3) {
                if ((c shr ax) and 1 != 0) continue
                val c2 = c or (1 shl ax)
                val fa = f[((k + (c shr 2)) * ny + j + ((c shr 1) and 1)) * nx + i + (c and 1)]
                val fb = f[((k + (c2 shr 2)) * ny + j + ((c2 shr 1) and 1)) * nx + i + (c2 and 1)]
                if ((fa < 0f) == (fb < 0f)) continue
                val t = fa / (fa - fb)
                sx += (c and 1) + (if (ax == 0) t else 0f); sy += ((c shr 1) and 1) + (if (ax == 1) t else 0f); sz += (c shr 2) + (if (ax == 2) t else 0f); cr++
            }
            var px = x0 + (i + sx / cr) * h; var py = y0 + (j + sy / cr) * h; var pz = z0 + (k + sz / cr) * h
            var gx = 0f; var gy = 0f; var gz = 0f
            val e = h * 0.35f
            repeat(2) {
                gx = s.d(px + e, py, pz) - s.d(px - e, py, pz); gy = s.d(px, py + e, pz) - s.d(px, py - e, pz); gz = s.d(px, py, pz + e) - s.d(px, py, pz - e)
                val l = 1f / (sqrt(gx * gx + gy * gy + gz * gz) + 1e-9f); gx *= l; gy *= l; gz *= l
                val d = s.d(px, py, pz).coerceIn(-h * 0.6f, h * 0.6f)
                px -= gx * d; py -= gy * d; pz -= gz * d
            }
            // occlusion : ce qui manque de place devant la surface
            val o1 = s.d(px + gx * 0.05f, py + gy * 0.05f, pz + gz * 0.05f) / 0.05f; val o2 = s.d(px + gx * 0.13f, py + gy * 0.13f, pz + gz * 0.13f) / 0.13f
            vs.add(px, py, pz, gx, gy, gz, smooth(0.5f * (o1 + o2)), blend(s, px, py, pz, gx, gy, gz, h))
            at[(k * ny + j) * nx + i] = count++
        }
        fun quad(a: Int, b: Int, c: Int, d: Int, flip: Boolean) {
            if (a < 0 || b < 0 || c < 0 || d < 0) return
            if (flip) ids.add(a, c, b, a, d, c) else ids.add(a, b, c, a, c, d)
        }
        for (k in 1 until nz - 1) for (j in 1 until ny - 1) for (i in 1 until nx - 1) {
            val o = (k * ny + j) * nx + i; val f0 = f[o] < 0f
            if (f0 != (f[o + 1] < 0f)) quad(at[o - nx - nx * ny], at[o - nx * ny], at[o], at[o - nx], !f0)
            if (f0 != (f[o + nx] < 0f)) quad(at[o - 1 - nx * ny], at[o - 1], at[o], at[o - nx * ny], !f0)
            if (f0 != (f[o + nx * ny] < 0f)) quad(at[o - 1 - nx], at[o - nx], at[o], at[o - 1], !f0)
        }
        check(count < 65536) { "mesh too large: $count" }
        return MascotMesh(vs.toArray(), ids.toArray())
    }

    /**
     * La matière d'un sommet : à la frontière de deux couleurs, leur dosage (compté autour du sommet), pour un bord net et
     * lisse au lieu de dents de scie. Codé dans un seul nombre : première + 8 × seconde + 64 × dosage sur 32.
     */
    private fun blend(s: Solid, x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, h: Float): Float {
        val a = s.mat(x, y, z)
        var ux = if (abs(ny) < 0.9f) nz else 0f; var uy = if (abs(ny) < 0.9f) 0f else -nz; var uz = if (abs(ny) < 0.9f) -nx else ny
        val l = 1f / (len(ux, uy, uz) + 1e-6f); ux *= l; uy *= l; uz *= l
        val wx = ny * uz - nz * uy; val wy = nz * ux - nx * uz; val wz = nx * uy - ny * ux
        var b = a; var n = 0
        for (k in 0 until 16) {
            val r = h * (if (k < 8) 0.55f else 1.05f); val c = COS8[k % 8] * r; val e = COS8[(k + 6) % 8] * r
            val m = s.mat(x + ux * c + wx * e, y + uy * c + wy * e, z + uz * c + wz * e)
            if (m != a && (b == a || m == b)) { b = m; n++ }
        }
        return (a + 8 * b + 64 * (n * 32 / 17)).toFloat()
    }

    // ------------------------------------------------------------------ les membres
    /** Le bras droit, debout le long de y : épaule en 0, poignet en [ARM], puis une moufle à quatre doigts dodus. */
    fun arm(): MascotMesh = mesh(object : Solid {
        override fun d(x: Float, y: Float, z: Float): Float {
            val t = (y / ARM).coerceIn(0f, 1f)
            val r = 0.155f - 0.028f * sin(t * 3.1416f) - 0.012f * t
            var d = len(x, y - t * ARM, z) - r
            d = smin(d, ell(x, y - ARM - 0.13f, z, 0.185f, 0.175f, 0.145f), 0.08f)
            // trois doigts en éventail et le pouce
            d = smin(d, capsule(x, y, z, -0.098f, ARM + 0.20f, 0f, -0.138f, ARM + 0.30f, 0.005f, 0.070f), 0.028f)
            d = smin(d, capsule(x, y, z, 0.002f, ARM + 0.22f, 0f, 0.004f, ARM + 0.34f, 0.005f, 0.074f), 0.028f)
            d = smin(d, capsule(x, y, z, 0.102f, ARM + 0.20f, 0f, 0.144f, ARM + 0.295f, 0.005f, 0.070f), 0.028f)
            d = smin(d, capsule(x, y, z, -0.11f, ARM + 0.08f, 0.02f, -0.235f, ARM + 0.125f, 0.045f, 0.069f), 0.035f)
            return d
        }
        override fun mat(x: Float, y: Float, z: Float) = 0
    }, -0.36f, -0.20f, -0.20f, 0.28f, ARM + 0.47f, 0.20f, 0.0215f)

    /** La jambe, debout le long de y, de la hanche (0) à la cheville ([LEG]). */
    fun leg(): MascotMesh = mesh(object : Solid {
        override fun d(x: Float, y: Float, z: Float): Float { val t = (y / LEG).coerceIn(0f, 1f); return len(x, y - t * LEG, z) - (0.165f - 0.03f * t) }
    }, -0.22f, -0.22f, -0.22f, 0.22f, LEG + 0.2f, 0.22f, 0.032f)

    /** La chaussure : bout rond et haut, semelle plate ; le pied est posé en y = 0. */
    fun shoe(): MascotMesh = mesh(object : Solid {
        fun upper(x: Float, y: Float, z: Float): Float {
            var d = ell(x, y - 0.115f, z - 0.115f, 0.185f, 0.150f, 0.205f)
            d = smin(d, ell(x, y - 0.125f, z + 0.045f, 0.158f, 0.145f, 0.165f), 0.07f)
            return smax(d, -(y - 0.045f), 0.02f)
        }
        fun sole(x: Float, y: Float, z: Float): Float {
            val a = len2(x, max(abs(z - 0.05f) - 0.115f, 0f)) - 0.178f
            return smax(a, abs(y - 0.034f) - 0.036f, 0.028f)
        }
        override fun d(x: Float, y: Float, z: Float) = smin(upper(x, y, z), sole(x, y, z), 0.022f)
        override fun mat(x: Float, y: Float, z: Float) = if (sole(x, y, z) < upper(x, y, z)) 2 else 1
    }, -0.24f, -0.04f, -0.28f, 0.24f, 0.32f, 0.37f, 0.0215f)

    // ------------------------------------------------------------------ briques de distance
    fun len(x: Float, y: Float, z: Float) = sqrt(x * x + y * y + z * z)
    fun len2(x: Float, y: Float) = sqrt(x * x + y * y)
    /** Ellipsoïde (distance approchée, juste près de la surface). */
    fun ell(x: Float, y: Float, z: Float, a: Float, b: Float, c: Float): Float {
        val k0 = len(x / a, y / b, z / c); val k1 = len(x / (a * a), y / (b * b), z / (c * c))
        return if (k1 < 1e-5f) -min(a, min(b, c)) else k0 * (k0 - 1f) / k1
    }
    fun capsule(x: Float, y: Float, z: Float, ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, r: Float): Float {
        val ux = bx - ax; val uy = by - ay; val uz = bz - az
        val t = (((x - ax) * ux + (y - ay) * uy + (z - az) * uz) / (ux * ux + uy * uy + uz * uz)).coerceIn(0f, 1f)
        return len(x - ax - ux * t, y - ay - uy * t, z - az - uz * t) - r
    }
    fun smin(a: Float, b: Float, k: Float): Float { val h = max(k - abs(a - b), 0f) / k; return min(a, b) - h * h * k * 0.25f }
    fun smax(a: Float, b: Float, k: Float): Float { val h = max(k - abs(a - b), 0f) / k; return max(a, b) + h * h * k * 0.25f }
    fun smooth(x: Float): Float { val t = x.coerceIn(0f, 1f); return t * t * (3f - 2f * t) }
    private fun dist(a: FloatArray, b: FloatArray) = len(a[0] - b[0], a[1] - b[1], a[2] - b[2])
    private fun unit(a: FloatArray) { val l = 1f / (len(a[0], a[1], a[2]) + 1e-9f); a[0] *= l; a[1] *= l; a[2] *= l }

    private class Floats { var a = FloatArray(16384); var n = 0
        fun add(vararg x: Float) { if (n + x.size > a.size) a = a.copyOf(a.size * 2); for (q in x) a[n++] = q }
        fun toArray(): FloatArray = a.copyOf(n) }
    private class Shorts { var a = ShortArray(16384); var n = 0
        fun add(vararg x: Int) { if (n + x.size > a.size) a = a.copyOf(a.size * 2); for (q in x) a[n++] = q.toShort() }
        fun toArray(): ShortArray = a.copyOf(n) }
}
