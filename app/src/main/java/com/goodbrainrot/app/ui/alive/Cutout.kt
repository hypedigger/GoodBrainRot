package com.goodbrainrot.app.ui.alive

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// ===========================================================================
// « Le dessin qui prend vie » — la découpe.
//
// N'importe quel dessin doit donner une créature, un gribouillis compris. La feuille est lue sur une grille de cases de
// CELL points : où il y a de l'encre, quels traits forment un même personnage, ce qu'ils entourent (un contour mal fermé
// compte comme fermé), puis une marge de papier autour, comme aux ciseaux. Tout est en Kotlin pur, sans Android.
// ===========================================================================

/** Côté d'une case, en points de la feuille ; et cases vides ajoutées tout autour, pour que le bord se referme. */
internal const val CELL = 4
internal const val RIM = 6
/** Marge de papier laissée autour de l'encre, en cases. */
private const val MARGIN = 3f
/** Fente la plus étroite que les ciseaux contournent, en demi-largeur (cases) : plus fine, elle se referme. */
private const val SLIT = 1.4f

internal object Grid {
    /** Distance exacte (en cases) de chaque case à la plus proche case vraie. */
    fun distance(on: BooleanArray, w: Int, h: Int): FloatArray {
        val far = 1e9f; val d = FloatArray(w * h) { if (on[it]) 0f else far }
        val n = max(w, h); val f = FloatArray(n); val v = IntArray(n); val z = FloatArray(n + 1)
        fun line(at: Int, step: Int, len: Int) {
            for (i in 0 until len) f[i] = d[at + i * step]
            var k = 0; v[0] = 0; z[0] = -far; z[1] = far
            for (q in 1 until len) {
                var s = ((f[q] + q * q) - (f[v[k]] + v[k] * v[k])) / (2 * q - 2 * v[k])
                while (s <= z[k]) { k--; if (k < 0) { k = 0; s = -far; break }; s = ((f[q] + q * q) - (f[v[k]] + v[k] * v[k])) / (2 * q - 2 * v[k]) }
                if (s <= -far) { v[0] = q; z[0] = -far; z[1] = far; k = 0 } else { k++; v[k] = q; z[k] = s; z[k + 1] = far }
            }
            k = 0
            for (q in 0 until len) { while (z[k + 1] < q) k++; val e = q - v[k]; d[at + q * step] = e * e + f[v[k]] }
        }
        for (x in 0 until w) line(x, w, h)
        for (y in 0 until h) line(y * w, 1, w)
        for (i in d.indices) d[i] = if (d[i] >= far * 0.5f) 1e4f else sqrt(d[i])
        return d
    }

    /** Numérote les morceaux d'un seul tenant (huit voisins) : 0 dehors, 1, 2… ; renvoie aussi leurs tailles. */
    fun label(on: BooleanArray, w: Int, h: Int): Pair<IntArray, IntArray> {
        val l = IntArray(w * h); val q = IntArray(w * h); val sizes = ArrayList<Int>().apply { add(0) }
        for (s in l.indices) if (on[s] && l[s] == 0) {
            val id = sizes.size; var a = 0; var b = 0; q[b++] = s; l[s] = id
            while (a < b) { val c = q[a++]; val x = c % w; val y = c / w
                for (dy in -1..1) for (dx in -1..1) { val nx = x + dx; val ny = y + dy; if (nx < 0 || ny < 0 || nx >= w || ny >= h) continue; val n = ny * w + nx; if (on[n] && l[n] == 0) { l[n] = id; q[b++] = n } } }
            sizes.add(b)
        }
        return l to sizes.toIntArray()
    }

    /** Ce qu'on atteint depuis le bord sans traverser [wall] (quatre voisins : un trait en biais arrête). */
    fun outside(w: Int, h: Int, wall: (Int) -> Boolean): BooleanArray {
        val o = BooleanArray(w * h); val q = IntArray(w * h); var a = 0; var b = 0
        fun add(i: Int) { o[i] = true; q[b++] = i }
        for (x in 0 until w) { if (!o[x] && !wall(x)) add(x); val i = (h - 1) * w + x; if (!o[i] && !wall(i)) add(i) }
        for (y in 0 until h) { val i = y * w; if (!o[i] && !wall(i)) add(i); val j = i + w - 1; if (!o[j] && !wall(j)) add(j) }
        while (a < b) { val c = q[a++]; val x = c % w; val y = c / w
            if (x > 0 && !o[c - 1] && !wall(c - 1)) add(c - 1)
            if (x < w - 1 && !o[c + 1] && !wall(c + 1)) add(c + 1)
            if (y > 0 && !o[c - w] && !wall(c - w)) add(c - w)
            if (y < h - 1 && !o[c + w] && !wall(c + w)) add(c + w) }
        return o
    }
}

/** La feuille réduite à sa grille : couleur sur papier et présence d'encre de chaque case. */
internal class Scan(val w: Int, val h: Int, val r: FloatArray, val g: FloatArray, val b: FloatArray, val ink: BooleanArray) {
    fun lum(i: Int) = 0.30f * r[i] + 0.59f * g[i] + 0.11f * b[i]
    companion object {
        /** [px] : la feuille en ARGB non pré-multiplié, transparente là où le papier est nu ; [paper] : la couleur du papier. */
        fun of(px: IntArray, pw: Int, ph: Int, paper: Int = 0xFFFDF6): Scan {
            val w = pw / CELL + 2 * RIM; val h = ph / CELL + 2 * RIM; val n = w * h; val k = CELL * CELL * 255f
            val pr = (paper shr 16 and 255) / 255f; val pg = (paper shr 8 and 255) / 255f; val pb = (paper and 255) / 255f
            val r = FloatArray(n) { pr }; val g = FloatArray(n) { pg }; val b = FloatArray(n) { pb }; val ink = BooleanArray(n)
            for (cy in 0 until ph / CELL) for (cx in 0 until pw / CELL) {
                var a = 0; var sr = 0f; var sg = 0f; var sb = 0f
                for (y in 0 until CELL) for (x in 0 until CELL) { val c = px[(cy * CELL + y) * pw + cx * CELL + x]; val q = c ushr 24; a += q; sr += (c shr 16 and 255) * q; sg += (c shr 8 and 255) * q; sb += (c and 255) * q }
                val i = (cy + RIM) * w + cx + RIM; val o = a / k; val m = 1f - o
                r[i] = sr / (k * 255f) + pr * m; g[i] = sg / (k * 255f) + pg * m; b[i] = sb / (k * 255f) + pb * m
                // (un blanc posé sur le papier nu ne se voit pas : il ne compte pas)
                ink[i] = o > 0.22f && max(abs(r[i] - pr), max(abs(g[i] - pg), abs(b[i] - pb))) > 0.07f
            }
            return Scan(w, h, r, g, b, ink)
        }
    }
}

/**
 * La silhouette découpée. [field] : distance signée au bord en points de la feuille, positive dedans, une valeur par
 * case (centre de la case).
 */
internal class Cutout(val scan: Scan, val field: FloatArray) {
    val w = scan.w; val h = scan.h
    val inside: Int = field.count { it > 0f }
    /** Distance signée au bord au point (x, y) de la feuille. */
    fun at(x: Float, y: Float): Float {
        val gx = (x / CELL + RIM - 0.5f).coerceIn(0f, w - 1.001f); val gy = (y / CELL + RIM - 0.5f).coerceIn(0f, h - 1.001f)
        val i = gx.toInt(); val j = gy.toInt(); val u = gx - i; val v = gy - j; val o = j * w + i
        return (field[o] * (1 - u) + field[o + 1] * u) * (1 - v) + (field[o + w] * (1 - u) + field[o + w + 1] * u) * v
    }
    fun cell(x: Float, y: Float) = (y / CELL + RIM).toInt().coerceIn(0, h - 1) * w + (x / CELL + RIM).toInt().coerceIn(0, w - 1)
    fun x(cell: Int) = (cell % w - RIM + 0.5f) * CELL
    fun y(cell: Int) = (cell / w - RIM + 0.5f) * CELL
}

internal object Cutter {
    /** Le plus petit morceau qui compte, en cases : un point tombé du crayon n'est pas une créature. */
    private const val LEAST = 130

    /**
     * Découpe la créature de la feuille ; [tap] (points de la feuille) : celle que l'enfant montre, sinon la plus grande et
     * la mieux placée. Null : la feuille est vide, ou presque.
     */
    fun cut(scan: Scan, tap: FloatArray? = null): Cutout? {
        val w = scan.w; val h = scan.h; val n = w * h
        val ink = scan.ink.clone()
        Grid.label(ink, w, h).let { (l, size) -> for (i in 0 until n) if (ink[i] && size[l[i]] < 4) ink[i] = false }
        val near = Grid.distance(ink, w, h)
        // des traits presque joints, et tout ce qu'ils entourent, font un seul morceau
        val open = Grid.outside(w, h) { near[it] <= 1f }
        val (piece, sizes) = Grid.label(BooleanArray(n) { near[it] <= 3f || !open[it] }, w, h)
        if (sizes.size < 2) return null
        val main = choose(scan, piece, sizes, near, tap) ?: return null
        val body = BooleanArray(n) { ink[it] && piece[it] == main }
        if (body.none { it }) return null
        attach(w, h, ink, piece, sizes, main, body)
        // rien ne reste blanc à l'intérieur : la créature est pleine
        fun solid(from: BooleanArray): BooleanArray { val o = Grid.outside(w, h) { from[it] }; return BooleanArray(n) { !o[it] } }
        var full = solid(body); full = seal(w, h, body, full)
        // debout sur un sol, l'espace entre les jambes n'est pas un ventre : sans le sol, s'il reste un vrai corps, il se vide
        val bare = body.clone()
        fun deep(b: BooleanArray) = Grid.distance(BooleanArray(n) { !b[it] }, w, h).max()
        if (ground(w, h, bare)) { val f = seal(w, h, bare, solid(bare)); if (deep(f) > 0.5f * deep(full)) full = f }
        ground(w, h, full)
        // la marge de papier, et les angles rentrants arrondis d'un coup de ciseaux
        val out = Grid.distance(full, w, h); val grown = BooleanArray(n) { out[it] > MARGIN + SLIT }
        val back = Grid.distance(grown, w, h); var cut = solid(BooleanArray(n) { back[it] > SLIT })
        for (i in 0 until n) { val x = i % w; val y = i / w; if (x < RIM || y < RIM || x >= w - RIM || y >= h - RIM) cut[i] = false }
        val (l, s) = Grid.label(cut, w, h); if (s.size < 2) return null
        val big = (1 until s.size).maxByOrNull { s[it] }!!; if (s[big] < LEAST) return null
        cut = BooleanArray(n) { l[it] == big }
        val di = Grid.distance(BooleanArray(n) { !cut[it] }, w, h); val doo = Grid.distance(cut, w, h)
        var f = FloatArray(n) { if (cut[it]) di[it] - 0.5f else 0.5f - doo[it] }
        repeat(3) { f = soften(f, w, h) }
        for (i in 0 until n) { val x = i % w; val y = i / w; f[i] = CELL * min(f[i], min(min(x - RIM, w - RIM - 1 - x), min(y - RIM, h - RIM - 1 - y)) + 0.5f) }
        return Cutout(scan, f)
    }

    /** Le morceau montré, ou le plus grand : près du milieu, qui ne court pas d'un bord à l'autre comme l'herbe ou le ciel. */
    private fun choose(scan: Scan, piece: IntArray, sizes: IntArray, near: FloatArray, tap: FloatArray?): Int? {
        val w = scan.w; val h = scan.h; val m = sizes.size
        if (tap != null) {
            val tx = tap[0] / CELL + RIM; val ty = tap[1] / CELL + RIM; var best = 0; var bd = 1e9f
            for (i in piece.indices) if (piece[i] != 0 && sizes[piece[i]] >= LEAST) { val dx = i % w + 0.5f - tx; val dy = i / w + 0.5f - ty; val d = dx * dx + dy * dy; if (d < bd) { bd = d; best = piece[i] } }
            return if (best == 0) null else best
        }
        val x0 = IntArray(m) { w }; val x1 = IntArray(m); val y0 = IntArray(m) { h }; val y1 = IntArray(m); val sx = LongArray(m); val sy = LongArray(m)
        for (i in piece.indices) { val p = piece[i]; if (p == 0) continue; val x = i % w; val y = i / w; x0[p] = min(x0[p], x); x1[p] = max(x1[p], x); y0[p] = min(y0[p], y); y1[p] = max(y1[p], y); sx[p] += x.toLong(); sy[p] += y.toLong() }
        var best = 0; var top = 0f
        for (p in 1 until m) {
            if (sizes[p] < LEAST) continue
            val cx = sx[p].toFloat() / sizes[p] / w - 0.5f; val cy = sy[p].toFloat() / sizes[p] / h - 0.5f
            val bw = x1[p] - x0[p] + 1f; val bh = y1[p] - y0[p] + 1f
            var k = sizes[p] * (1.25f - sqrt(cx * cx + cy * cy))
            if (bw > 0.82f * (w - 2 * RIM) && bh < 0.24f * h) k *= 0.08f          // l'herbe, le sol, le ciel
            val edges = (if (x0[p] <= RIM + 3) 1 else 0) + (if (x1[p] >= w - RIM - 4) 1 else 0) + (if (y0[p] <= RIM + 3) 1 else 0)
            if (edges > 0 && sizes[p] < 0.10f * w * h) k *= 0.30f                 // le soleil dans son coin
            if (k > top) { top = k; best = p }
        }
        return if (best == 0) null else best
    }

    /**
     * Un sol tracé d'un bord à l'autre et qui touche les pieds reste sur la feuille : on l'efface partout où il est seul dans
     * sa colonne. Rien ne doit pendre dessous (des bras grands ouverts ne sont pas un sol).
     */
    private fun ground(w: Int, h: Int, full: BooleanArray): Boolean {
        val low = IntArray(w) { -1 }; val thick = IntArray(w)
        for (x in 0 until w) { var y = h - 1; while (y >= 0 && !full[y * w + x]) y--; low[x] = y; while (y >= 0 && full[y * w + x]) { thick[x]++; y-- } }
        fun reaches(from: Int, to: Int) = (from..to).any { low[it] >= 0 }
        if (!reaches(RIM, RIM + 5) || !reaches(w - RIM - 6, w - RIM - 1)) return false
        val thin = (0 until w).filter { low[it] >= 0 && thick[it] <= 16 }; if (thin.size < 0.30f * w) return false
        val line = thin.map { low[it] }.sorted()[thin.size / 2]; if (low.max() > line + 18) return false
        // (là où il est plus épais, il se confond avec le trait du dessin : ce trait reste)
        val sides = thin.filter { it < 0.15f * w || it > 0.85f * w }.map { thick[it] }.sorted(); val most = (sides.getOrElse(sides.size / 2) { 16 }) * 1.4f + 1f
        for (x in thin) if (low[x] >= line - 18 && thick[x] <= most) for (y in low[x] - thick[x] + 1..low[x]) full[y * w + x] = false
        return true
    }

    /** Un chapeau, une main ou des cheveux dessinés juste à côté viennent avec  : le papier entre les deux les relie. */
    private fun attach(w: Int, h: Int, ink: BooleanArray, piece: IntArray, sizes: IntArray, main: Int, body: BooleanArray) {
        val reach = 13f; val waiting = (1 until sizes.size).filter { it != main && sizes[it] < 0.45f * sizes[main] }.toMutableSet()
        while (waiting.isNotEmpty()) {
            val d = Grid.distance(body, w, h); val at = HashMap<Int, Int>(); val edge = HashSet<Int>()
            for (i in ink.indices) { val p = piece[i]; if (!ink[i] || p !in waiting) continue; val o = at[p]; if (o == null || d[i] < d[o]) at[p] = i
                val x = i % w; val y = i / w; if (x < RIM + 3 || y < RIM + 3 || x >= w - RIM - 3 || y >= h - RIM - 3) edge.add(p) }
            val p = at.keys.filter { it !in edge }.minByOrNull { d[at[it]!!] } ?: return; if (d[at[p]!!] > reach) return
            waiting.remove(p); for (i in ink.indices) if (ink[i] && piece[i] == p) body[i] = true
            // tout l'espace étroit entre les deux devient du papier : un chapeau tient par toute sa largeur
            val e = Grid.distance(BooleanArray(ink.size) { ink[it] && piece[it] == p }, w, h); val gap = d[at[p]!!]
            for (i in ink.indices) if (d[i] + e[i] <= gap + 7f) body[i] = true
        }
    }

    /** Un contour mal fermé : la fuite est bouchée si ce qu'elle vide est bien plus large qu'elle (pas l'espace entre deux jambes). */
    private fun seal(w: Int, h: Int, body: BooleanArray, full: BooleanArray): BooleanArray {
        val n = w * h; val d = Grid.distance(body, w, h); var out = full
        for (t in 1..6) {
            val o = Grid.outside(w, h) { d[it] <= t }; val e = Grid.distance(o, w, h)
            val gain = BooleanArray(n) { !out[it] && e[it] > t }
            val (l, s) = Grid.label(gain, w, h); if (s.size < 2) continue
            val room = Grid.distance(BooleanArray(n) { !gain[it] }, w, h); val r = FloatArray(s.size); for (i in 0 until n) if (l[i] != 0) r[l[i]] = max(r[l[i]], room[i])
            out = BooleanArray(n) { out[it] || l[it] != 0 && r[l[it]] > 2.2f * t + 3f }
        }
        val o = Grid.outside(w, h) { out[it] }; return BooleanArray(n) { !o[it] }
    }

    private fun soften(f: FloatArray, w: Int, h: Int): FloatArray {
        val a = FloatArray(f.size); val b = FloatArray(f.size)
        for (y in 0 until h) for (x in 0 until w) { val i = y * w + x; a[i] = 0.25f * f[if (x > 0) i - 1 else i] + 0.5f * f[i] + 0.25f * f[if (x < w - 1) i + 1 else i] }
        for (y in 0 until h) for (x in 0 until w) { val i = y * w + x; b[i] = 0.25f * a[if (y > 0) i - w else i] + 0.5f * a[i] + 0.25f * a[if (y < h - 1) i + w else i] }
        return b
    }
}
