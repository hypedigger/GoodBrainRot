package com.goodbrainrot.app.ui

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Le pot de peinture sur une feuille blanche. Un rond d'enfant n'est jamais tout à fait fermé : la couleur ne passe pas
 * par les petits trous du trait. Du calcul pur sur une grille grossière (vérifié par DrawingFillTest).
 */
internal object DrawingFill {
    /** Une poche plus grande que cette part de la feuille, derrière un petit trou, est « dehors ». */
    private const val OUTSIDE = 0.01f

    /**
     * La zone autour de ([sx], [sy]), ou null si l'on a touché un trait. [wall] : les cases couvertes par un trait.
     * [gap] : demi-largeur, en cases, des trous à ignorer. Le résultat passe de [under] cases sous le trait.
     */
    fun region(wall: BooleanArray, w: Int, h: Int, sx: Int, sy: Int, gap: Int = 4, under: Int = 2): BooleanArray? {
        val seed = sy * w + sx
        if (wall[seed]) return null
        val open = flood(w, h, seed) { !wall[it] }
        val far = distance(wall, w, h)
        var out = open
        for (g in gap downTo 1) {
            // un point assez loin des traits pour partir (on a pu toucher tout près du bord)
            val start = nearest(open, w, h, seed, 2 * g + 2) { far[it] > g } ?: continue
            val core = grow(flood(w, h, start) { open[it] && far[it] > g }, w, h, g) { open[it] }
            core[seed] = true
            // ce qui reste : des coins étroits (à remplir aussi) ou, derrière un trou, le reste de la feuille
            val seen = core.copyOf()
            val pocket = IntArray(w * h)
            for (i in open.indices) if (open[i] && !seen[i]) {
                var n = 1; var k = 0
                pocket[0] = i; seen[i] = true
                while (k < n) {
                    val c = pocket[k++]; val x = c % w
                    fun visit(j: Int) { if (open[j] && !seen[j]) { seen[j] = true; pocket[n++] = j } }
                    if (x > 0) visit(c - 1)
                    if (x < w - 1) visit(c + 1)
                    if (c >= w) visit(c - w)
                    if (c < w * (h - 1)) visit(c + w)
                }
                if (n < OUTSIDE * w * h) for (j in 0 until n) core[pocket[j]] = true
            }
            out = core
            break
        }
        return grow(out, w, h, under) { wall[it] }
    }

    /** Toutes les cases reliées à [seed] (par les côtés) que [free] accepte. */
    fun flood(w: Int, h: Int, seed: Int, free: (Int) -> Boolean): BooleanArray {
        val out = BooleanArray(w * h)
        val stack = IntArray(w * h)
        var n = 0
        fun visit(i: Int) { if (!out[i] && free(i)) { out[i] = true; stack[n++] = i } }
        visit(seed)
        while (n > 0) {
            val i = stack[--n]; val x = i % w
            if (x > 0) visit(i - 1)
            if (x < w - 1) visit(i + 1)
            if (i >= w) visit(i - w)
            if (i < w * (h - 1)) visit(i + w)
        }
        return out
    }

    /** Agrandit [from] de [steps] cases (diagonales comprises), dans les seules cases que [into] accepte. */
    fun grow(from: BooleanArray, w: Int, h: Int, steps: Int, into: (Int) -> Boolean): BooleanArray {
        var cur = from
        repeat(steps) {
            val next = cur.copyOf()
            for (y in 0 until h) for (x in 0 until w) {
                val i = y * w + x
                if (cur[i] || !into(i)) continue
                loop@ for (dy in -1..1) for (dx in -1..1) {
                    val nx = x + dx; val ny = y + dy
                    if (nx in 0 until w && ny in 0 until h && cur[ny * w + nx]) { next[i] = true; break@loop }
                }
            }
            cur = next
        }
        return cur
    }

    /** Distance au trait le plus proche, en cases (le bord de la feuille n'est pas un trait). */
    private fun distance(wall: BooleanArray, w: Int, h: Int): IntArray {
        val d = IntArray(w * h) { if (wall[it]) 0 else 9999 }
        fun at(x: Int, y: Int) = if (x in 0 until w && y in 0 until h) d[y * w + x] else 9999
        for (y in 0 until h) for (x in 0 until w) { val i = y * w + x; d[i] = min(d[i], 1 + min(min(at(x - 1, y), at(x, y - 1)), min(at(x - 1, y - 1), at(x + 1, y - 1)))) }
        for (y in h - 1 downTo 0) for (x in w - 1 downTo 0) { val i = y * w + x; d[i] = min(d[i], 1 + min(min(at(x + 1, y), at(x, y + 1)), min(at(x + 1, y + 1), at(x - 1, y + 1)))) }
        return d
    }

    private fun nearest(open: BooleanArray, w: Int, h: Int, seed: Int, reach: Int, ok: (Int) -> Boolean): Int? {
        if (ok(seed)) return seed
        val sx = seed % w; val sy = seed / w
        var best = -1; var bestD = Int.MAX_VALUE
        for (y in max(0, sy - reach)..min(h - 1, sy + reach)) for (x in max(0, sx - reach)..min(w - 1, sx + reach)) {
            val i = y * w + x; val d = max(abs(x - sx), abs(y - sy))
            if (d < bestD && open[i] && ok(i)) { best = i; bestD = d }
        }
        return best.takeIf { it >= 0 }
    }
}
