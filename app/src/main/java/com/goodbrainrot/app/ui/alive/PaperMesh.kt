package com.goodbrainrot.app.ui.alive

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * La silhouette en triangles : un treillis régulier, coupé exactement le long du bord. Les nœuds tout proches du bord
 * glissent dessus, ce qui évite les triangles en aiguille. [x], [y] en points de la feuille (y vers le bas) ; [edge] :
 * les arêtes du bord, deux par deux, la matière à leur gauche une fois y retourné vers le haut.
 */
internal class PaperMesh(val x: FloatArray, val y: FloatArray, val tri: IntArray, val edge: IntArray) {
    val n = x.size
    /** Voisins de chaque sommet, à la suite : ceux de i vont de [first][i] à [first][i + 1]. */
    val first = IntArray(n + 1); val next: IntArray
    init {
        val s = LongArray(tri.size * 2); var k = 0
        for (t in tri.indices step 3) for (j in 0..2) { val a = tri[t + j]; val b = tri[t + (j + 1) % 3]; s[k++] = a.toLong() shl 32 or b.toLong(); s[k++] = b.toLong() shl 32 or a.toLong() }
        s.sort(); var m = 0; for (i in s.indices) if (i == 0 || s[i] != s[i - 1]) s[m++] = s[i]
        next = IntArray(m) { s[it].toInt() }; for (i in 0 until m) first[(s[i] shr 32).toInt() + 1]++
        for (i in 0 until n) first[i + 1] += first[i]
    }

    companion object {
        /** Assez de sommets pour plier un bras fin, jamais plus que ce qu'un petit téléphone déforme sans peine. */
        fun of(c: Cutout, most: Int = 2600): PaperMesh {
            val area = c.inside * CELL * CELL.toFloat(); val s = sqrt(area / most / 0.866f).coerceIn(11f, 24f); val rh = s * 0.8660254f
            val w = (c.w - 2 * RIM) * CELL.toFloat(); val h = (c.h - 2 * RIM) * CELL.toFloat()
            val cols = (w / s).toInt() + 4; val rows = (h / rh).toInt() + 4; val nn = cols * rows
            val px = FloatArray(nn); val py = FloatArray(nn); val f = FloatArray(nn)
            for (j in 0 until rows) for (i in 0 until cols) {
                val k = j * cols + i; var x = (i - 1 + if (j % 2 == 0) 0f else 0.5f) * s; var y = (j - 1) * rh; var v = c.at(x, y)
                if (v == 0f) v = 0.01f
                if (abs(v) < 0.36f * s) {
                    // le long de la pente, jusqu'au bord
                    val e = 3f; val gx = (c.at(x + e, y) - c.at(x - e, y)) / (2 * e); val gy = (c.at(x, y + e) - c.at(x, y - e)) / (2 * e); val g = gx * gx + gy * gy
                    if (g > 0.25f) { val nx = x - gx * v / g; val ny = y - gy * v / g; if (hypot(nx - x, ny - y) < 0.42f * s) { x = nx; y = ny; v = 0f } }
                }
                px[k] = x; py[k] = y; f[k] = v
            }
            val id = IntArray(nn) { -1 }; val ox = ArrayList<Float>(); val oy = ArrayList<Float>(); val t = ArrayList<Int>(); val cuts = HashMap<Long, Int>()
            fun node(k: Int): Int { if (id[k] < 0) { id[k] = ox.size; ox.add(px[k]); oy.add(py[k]) }; return id[k] }
            fun cross(a: Int, b: Int): Int = cuts.getOrPut(minOf(a, b).toLong() * nn + maxOf(a, b)) {
                var lo = if (f[a] > 0f) a else b; val hi = a + b - lo; var u = 0f; var v = 1f
                repeat(9) { val m = (u + v) / 2; if (c.at(px[lo] + (px[hi] - px[lo]) * m, py[lo] + (py[hi] - py[lo]) * m) > 0f) u = m else v = m }
                ox.add(px[lo] + (px[hi] - px[lo]) * u); oy.add(py[lo] + (py[hi] - py[lo]) * u); ox.size - 1
            }
            fun piece(a: Int, b: Int, d: Int) {
                val v = intArrayOf(a, b, d); if (v.none { f[it] > 0f }) return
                val poly = ArrayList<Int>(4)
                for (i in 0..2) { val p = v[i]; val q = v[(i + 1) % 3]; if (f[p] >= 0f) poly.add(node(p)); if (f[p] > 0f && f[q] < 0f || f[p] < 0f && f[q] > 0f) poly.add(cross(p, q)) }
                for (i in 1 until poly.size - 1) { t.add(poly[0]); t.add(poly[i]); t.add(poly[i + 1]) }
            }
            for (j in 0 until rows - 1) for (i in 0 until cols - 1) {
                val a = j * cols + i; val b = a + 1; val d = a + cols; val e = d + 1
                if (j % 2 == 0) { piece(a, d, b); piece(b, d, e) } else { piece(a, d, e); piece(a, e, b) }
            }
            // (un nœud posé sur le bord peut relier deux moitiés par un seul point : on garde le plus grand morceau d'arête en arête)
            val tri = largest(t.toIntArray(), ox.size)
            val seen = HashMap<Long, Int>(); for (q in tri.indices step 3) for (k in 0..2) seen[tri[q + k].toLong() shl 32 or tri[q + (k + 1) % 3].toLong()] = 1
            val used = IntArray(ox.size) { -1 }; var m = 0; for (q in tri) if (used[q] < 0) used[q] = m++
            val fx = FloatArray(m); val fy = FloatArray(m); for (q in used.indices) if (used[q] >= 0) { fx[used[q]] = ox[q]; fy[used[q]] = oy[q] }
            val edge = ArrayList<Int>()
            for (q in tri.indices step 3) for (k in 0..2) { val a = tri[q + k]; val b = tri[q + (k + 1) % 3]; if (b.toLong() shl 32 or a.toLong() !in seen) { edge.add(used[a]); edge.add(used[b]) } }
            return PaperMesh(fx, fy, IntArray(tri.size) { used[tri[it]] }, edge.toIntArray())
        }

        private fun largest(t: IntArray, n: Int): IntArray {
            val m = t.size / 3; val by = HashMap<Long, Int>(); val up = IntArray(m) { it }
            fun root(a: Int): Int { var r = a; while (up[r] != r) { up[r] = up[up[r]]; r = up[r] }; return r }
            for (q in 0 until m) for (k in 0..2) { val a = t[q * 3 + k]; val b = t[q * 3 + (k + 1) % 3]; val e = minOf(a, b).toLong() * n + maxOf(a, b); val o = by.put(e, q); if (o != null) up[root(o)] = root(q) }
            val size = IntArray(m); for (q in 0 until m) size[root(q)]++
            val best = size.indices.maxByOrNull { size[it] } ?: return t
            return (0 until m).filter { root(it) == best }.flatMap { listOf(t[it * 3], t[it * 3 + 1], t[it * 3 + 2]) }.toIntArray()
        }
    }
}
