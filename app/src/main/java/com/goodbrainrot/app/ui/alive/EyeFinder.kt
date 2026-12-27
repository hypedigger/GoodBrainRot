package com.goodbrainrot.app.ui.alive

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Un œil, en points de la feuille (y vers le bas) : centre, demi-tailles, et la prunelle ([pr] nul : l'œil entier n'est
 * qu'un point). [drawn] : l'enfant l'a dessiné ; sinon il a été collé, et c'est l'appli qui le peint.
 */
internal class Eye(val x: Float, val y: Float, val rx: Float, val ry: Float, val px: Float, val py: Float, val pr: Float, val drawn: Boolean)

/**
 * Cherche les yeux que l'enfant a dessinés : des taches sombres et ramassées, seules (un point) ou dans un rond clair (un
 * œil avec sa prunelle). Deux qui se ressemblent, à la même hauteur ; à défaut, un seul rond bien placé (un cyclope) ou
 * un seul point près d'un bout (un animal de profil). Rien de sûr : liste vide, et l'on proposera des yeux à coller.
 */
internal object EyeFinder {
    private class Spot(val x: Float, val y: Float, val rx: Float, val ry: Float, val px: Float, val py: Float, val pr: Float, val globe: Boolean) { val r = sqrt(rx * ry) }

    /** [px], [pw] : le dessin et sa largeur, pour y voir aussi les ronds aux couleurs claires ou au trait épais. */
    fun find(c: Cutout, k: Skeleton, px: IntArray? = null, pw: Int = 0): List<Eye> {
        val s = c.scan; val w = c.w; val h = c.h; val n = w * h; val size = sqrt(k.width * k.height) / CELL
        val spots = ArrayList<Spot>(); if (px != null) spots.addAll(rounds(px, pw, c, k))
        // (le grain de la cire est lissé : sans quoi chaque éclat sombre d'un trait serait un œil)
        val lum = FloatArray(n) { i -> val x = i % w; val y = i / w; if (x == 0 || y == 0 || x == w - 1 || y == h - 1) s.lum(i) else (4 * s.lum(i) + 2 * (s.lum(i - 1) + s.lum(i + 1) + s.lum(i - w) + s.lum(i + w)) + s.lum(i - w - 1) + s.lum(i - w + 1) + s.lum(i + w - 1) + s.lum(i + w + 1)) / 16f }
        for (dark in floatArrayOf(0.24f, 0.33f, 0.42f, 0.50f)) {
            val on = BooleanArray(n) { c.field[it] > 0f && lum[it] < dark }
            val (l, sz) = Grid.label(on, w, h); val m = sz.size; if (m < 2) continue
            val x0 = IntArray(m) { w }; val x1 = IntArray(m); val y0 = IntArray(m) { h }; val y1 = IntArray(m)
            for (i in 0 until n) { val p = l[i]; if (p != 0) { val x = i % w; val y = i / w; x0[p] = min(x0[p], x); x1[p] = max(x1[p], x); y0[p] = min(y0[p], y); y1[p] = max(y1[p], y) } }
            for (p in 1 until m) {
                val bw = x1[p] - x0[p] + 1f; val bh = y1[p] - y0[p] + 1f
                if (sz[p] < 6 || max(bw, bh) > 0.17f * size || max(bw, bh) > 1.8f * min(bw, bh) || sz[p] < 0.52f * bw * bh) continue
                val cx = (x0[p] + x1[p] + 1) / 2f; val cy = (y0[p] + y1[p] + 1) / 2f; val r = sqrt(sz[p] / 3.1416f)
                // tout autour, il fait nettement plus clair : c'est une tache, pas un bout de trait
                var clear = 0
                for (a in 0 until 48) { val t = a * 0.2618f; val q = max(r, max(bw, bh) / 2f) + if (a < 24) 1.8f else 3.2f; val i = (cy + q * kotlin.math.sin(t)).toInt().coerceIn(0, h - 1) * w + (cx + q * kotlin.math.cos(t)).toInt().coerceIn(0, w - 1); if (c.field[i] <= 0f) { clear -= 9; continue }; if (lum[i] > dark + 0.10f) clear++ }
                if (clear < 43) continue
                val g = globe(c, cx, cy, r, size)
                val spot = if (g != null) Spot(g[0], g[1], g[2], g[3], cx, cy, r, true) else Spot(cx, cy, bw / 2 + 0.6f, bh / 2 + 0.6f, cx, cy, 0f, false)
                // (un grain sombre au bout d'une mèche n'est pas un œil : un œil a du visage autour de lui)
                if (g == null && c.field[cy.toInt().coerceIn(0, h - 1) * w + cx.toInt().coerceIn(0, w - 1)] < 2.3f * r * CELL + 10f) continue
                if (spots.none { hypot(it.x - spot.x, it.y - spot.y) < max(it.r, spot.r) }) spots.add(spot)
            }
        }
        val left = k.left / CELL + RIM; val top = -k.top / CELL + RIM; val wide = k.width / CELL; val tall = k.height / CELL
        fun out(v: List<Spot>) = v.sortedBy { it.x }.map { Eye((it.x - RIM) * CELL, (it.y - RIM) * CELL, it.rx * CELL, it.ry * CELL, (it.px - RIM) * CELL, (it.py - RIM) * CELL, it.pr * CELL, true) }
        var best: List<Spot>? = null; var score = 0f
        for (i in spots.indices) for (j in i + 1 until spots.size) {
            val a = spots[i]; val b = spots[j]; if (a.globe != b.globe) continue
            val dx = abs(a.x - b.x); val dy = abs(a.y - b.y); val big = max(a.r, b.r); val like = min(a.r, b.r) / big
            if (like < 0.5f || dy > 0.45f * dx || dx < 1.7f * big || dx > 0.62f * wide && dx > 8f * big) continue
            val hy = ((a.y + b.y) / 2 - top) / tall; if (hy > 0.75f) continue
            val v = (if (a.globe) 2.2f else 1f) * like * (1.2f - dy / dx) * (1.15f - hy) * min(1f, dx / (0.10f * wide)) * (0.5f + min(1f, big / (0.03f * size)))
            if (v > score) { score = v; best = listOf(a, b) }
        }
        best?.let { two ->
            // un monstre à trois yeux : les autres ronds pareils viennent avec (pas une miette de cire collée à un œil)
            val more = if (two[0].globe) spots.filter { it !in two && it.globe && it.r > 0.55f * two[0].r && it.r < 1.8f * two[0].r && abs(it.y - two[0].y) < 4f * two[0].r && two.all { o -> hypot(it.x - o.x, it.y - o.y) > 0.95f * (it.r + o.r) } } else emptyList()
            return out((two + more).take(4))
        }
        spots.filter { it.globe && (it.y - top) / tall < 0.72f }.maxByOrNull { it.r }?.let { one ->
            // l'autre œil est là, mais sa prunelle se fond dans son rond (la cire est épaisse) : il cligne d'une seule pièce
            val twin = patches(c, k).filter { val dx = abs(it.x - one.x); abs(it.y - one.y) < 0.45f * dx && dx > 0.8f * (it.r + one.r) && min(it.r, one.r) > 0.55f * max(it.r, one.r) && dx < 0.7f * wide }.minByOrNull { abs(it.x - one.x) }
            return out(listOfNotNull(one, twin?.let { val g = whole(c, floatArrayOf(it.x, it.y, it.rx, it.ry)); Spot(g[0], g[1], g[2], g[3], g[0], g[1], 0f, false) }))
        }
        // un seul point : l'œil d'un animal de profil, vers le haut et vers un bout
        return out(listOfNotNull(spots.filter { !it.globe && (it.y - top) / tall < 0.5f && abs((it.x - left) / wide - 0.5f) > 0.2f && it.r > 0.008f * size }.maxByOrNull { it.r - 0.02f * abs(it.y - top) }))
    }

    /** Le rond clair autour d'une prunelle : centre et demi-tailles, son trait compris. Null : pas de rond. */
    private fun globe(c: Cutout, cx: Float, cy: Float, r: Float, size: Float): FloatArray? {
        val s = c.scan; val w = c.w; val far = 0.19f * size
        // seize rayons depuis la prunelle : du clair, puis un trait plus sombre ou une autre couleur
        val d = FloatArray(16); val rim = FloatArray(16); var lost = 0
        for (a in 0 until 16) {
            val t = a * 0.3927f; val ux = kotlin.math.cos(t); val uy = kotlin.math.sin(t); var q = r + 1.5f; var white = 0; var end = -1f
            while (q < far) { val i = (cy + uy * q).toInt().coerceIn(0, c.h - 1) * w + (cx + ux * q).toInt().coerceIn(0, w - 1); val lo = min(s.r[i], min(s.g[i], s.b[i])); if (lo > 0.80f) white++ else if (white > 0 || q > r + 5f) { end = q; break }; q += 0.5f }
            if (end < 0f) { d[a] = -1f; rim[a] = -1f; if (++lost > 2) return null; continue }          // (passé par un trou de la cire)
            // (la prunelle touche le rond de ce côté : on traverse les deux d'un coup)
            val touch = white == 0; d[a] = if (touch) -1f else end; val dim = s.lum((cy + uy * end).toInt().coerceIn(0, c.h - 1) * w + (cx + ux * end).toInt().coerceIn(0, w - 1)); var e = end
            // l'épaisseur du trait qui cerne l'œil
            while (e < end + if (touch) 10f else 6f) { val i = (cy + uy * (e + 0.5f)).toInt().coerceIn(0, c.h - 1) * w + (cx + ux * (e + 0.5f)).toInt().coerceIn(0, w - 1); if (s.lum(i) > max(dim, 0.45f) + 0.10f || s.lum(i) > 0.55f) break; e += 0.5f }
            rim[a] = e
        }
        // un rayon qui sort par un trou file jusqu'au bord du visage : bien plus loin que ses voisins des deux côtés, il ne compte pas
        fun near(a: Int, k: Int) = max(rim[(a + k) and 15], rim[(a + 16 - k) and 15])
        val astray = (0 until 16).filter { a -> rim[a] > 1.35f * min(near(a, 1), near(a, 2)) }; for (a in astray) { d[a] = -1f; rim[a] = -1f }
        val free = (0 until 16).filter { d[it] > 0f }; if (free.size < 11) return null
        val most = free.map { rim[it] }.max(); val ok = (0 until 16).filter { d[it] > 0f || rim[it] > 0f && rim[it] <= most * 1.1f }
        var x0 = 1e9f; var x1 = -1e9f; var y0 = 1e9f; var y1 = -1e9f
        for (a in ok) { val t = a * 0.3927f; val x = cx + kotlin.math.cos(t) * rim[a]; val y = cy + kotlin.math.sin(t) * rim[a]; x0 = min(x0, x); x1 = max(x1, x); y0 = min(y0, y); y1 = max(y1, y) }
        val rx = (x1 - x0) / 2; val ry = (y1 - y0) / 2; if (max(rx, ry) > 1.9f * min(rx, ry) || min(rx, ry) < 1.25f * r) return null
        // un rond bosselé dépasse de l'ovale qui touche ses quatre bords : on l'agrandit jusqu'à le contenir
        val mx = (x0 + x1) / 2; val my = (y0 + y1) / 2
        val k = ok.maxOf { a -> val t = a * 0.3927f; hypot((cx + kotlin.math.cos(t) * rim[a] - mx) / rx, (cy + kotlin.math.sin(t) * rim[a] - my) / ry) }.coerceIn(1f, 1.18f)
        return whole(c, floatArrayOf(mx, my, rx * k + 0.5f, ry * k + 0.5f))
    }

    /**
     * L'ovale [g] agrandi pour contenir toute la cire qui tient à l'œil : le grain du crayon fait paraître le trait plus fin qu'il n'est,
     * et le bord du rond resterait sur le visage. La cire se suit par-dessus un petit trou, sinon de proche en proche ; si elle mène
     * ailleurs (le bord du visage, l'autre œil, une joue pleine), l'ovale reste comme il est.
     */
    private fun whole(c: Cutout, g: FloatArray): FloatArray {
        val s = c.scan; val w = c.w; val h = c.h; val far = 1.9f
        fun ink(i: Int) = c.field[i] > 0f && min(s.r[i], min(s.g[i], s.b[i])) <= 0.90f
        val x0 = max(1, (g[0] - g[2] * far).toInt() - 1); val x1 = min(w - 2, (g[0] + g[2] * far).toInt() + 1); val y0 = max(1, (g[1] - g[3] * far).toInt() - 1); val y1 = min(h - 2, (g[1] + g[3] * far).toInt() + 1); val bw = x1 - x0 + 1; if (bw < 3 || y1 - y0 < 2) return g
        fun out(x: Int, y: Int) = hypot((x + 0.5f - g[0]) / g[2], (y + 0.5f - g[1]) / g[3])
        for (jump in 2 downTo 1) {
            val seen = BooleanArray(bw * (y1 - y0 + 1)); val line = IntArray(seen.size); var n = 0; var leaks = false
            for (y in y0..y1) for (x in x0..x1) if (ink(y * w + x) && out(x, y) <= 0.95f) { val o = (y - y0) * bw + x - x0; seen[o] = true; line[n++] = o }
            var k = 0
            while (k < n && !leaks) { val x = line[k] % bw + x0; val y = line[k] / bw + y0; k++
                for (j in -jump..jump) for (i in -jump..jump) { val u = x + i; val v = y + j; if (u !in x0..x1 || v !in y0..y1) continue; val o = (v - y0) * bw + u - x0; if (seen[o] || !ink(v * w + u)) continue; if (out(u, v) > far - 0.1f) leaks = true; seen[o] = true; line[n++] = o } }
            if (leaks) continue
            if (n < 6) return g
            var l = 1e9f; var r = -1e9f; var t = 1e9f; var b = -1e9f
            for (q in 0 until n) { val x = line[q] % bw + x0; val y = line[q] / bw + y0; l = min(l, x.toFloat()); r = max(r, x + 1f); t = min(t, y.toFloat()); b = max(b, y + 1f) }
            val mx = (l + r) / 2; val my = (t + b) / 2; val rx = (r - l) / 2; val ry = (b - t) / 2
            var m = 1f; for (q in 0 until n) m = max(m, hypot((line[q] % bw + x0 + 0.5f - mx) / rx, (line[q] / bw + y0 + 0.5f - my) / ry))
            m = min(m, 1.3f); return if (rx * ry * m * m > g[2] * g[3] && rx < 1.5f * g[2] && ry < 1.5f * g[3]) floatArrayOf(mx, my, rx * m, ry * m) else g
        }
        return g
    }

    /** Les ronds de papier cernés d'un trait, où un œil peut se tenir ; [Spot.pr] : l'épaisseur du trait. */
    private fun patches(c: Cutout, k: Skeleton): List<Spot> {
        val s = c.scan; val w = c.w; val h = c.h; val size = sqrt(k.width * k.height) / CELL
        val (l, sz) = Grid.label(BooleanArray(w * h) { c.field[it] > 0f && min(s.r[it], min(s.g[it], s.b[it])) > 0.80f }, w, h); val m = sz.size
        val x0 = IntArray(m) { w }; val x1 = IntArray(m); val y0 = IntArray(m) { h }; val y1 = IntArray(m)
        for (i in l.indices) { val p = l[i]; if (p != 0) { val x = i % w; val y = i / w; x0[p] = min(x0[p], x); x1[p] = max(x1[p], x); y0[p] = min(y0[p], y); y1[p] = max(y1[p], y) } }
        val top = -k.top / CELL + RIM; val tall = k.height / CELL; val found = ArrayList<Spot>()
        for (p in 1 until m) {
            val bw = x1[p] - x0[p] + 1f; val bh = y1[p] - y0[p] + 1f; val cx = (x0[p] + x1[p] + 1) / 2f; val cy = (y0[p] + y1[p] + 1) / 2f
            if (min(bw, bh) < max(5f, 0.035f * size) || max(bw, bh) > 0.30f * size || max(bw, bh) > 1.9f * min(bw, bh) || sz[p] < 0.30f * bw * bh || (cy - top) / tall > 0.75f) continue
            // du trait tout autour, puis de nouveau du papier : son épaisseur
            val lines = ArrayList<Float>()
            for (a in 0 until 16) { val t = a * 0.3927f; val ux = kotlin.math.cos(t); val uy = kotlin.math.sin(t); var q = max(bw, bh) * 0.35f; var ink = 0f
                while (q < max(bw, bh) + 8f) { val i = (cy + uy * q).toInt().coerceIn(0, h - 1) * w + (cx + ux * q).toInt().coerceIn(0, w - 1); if (l[i] != p) { if (c.field[i] <= 0f || l[i] != 0) break; ink += 0.5f } else ink = 0f; q += 0.5f }
                if (ink in 1f..11f) lines.add(ink) }
            if (lines.size < 11) continue
            lines.sort(); val line = lines[lines.size / 2]
            found.add(Spot(cx, cy, (bw / 2 + line) * 1.07f, (bh / 2 + line) * 1.07f, cx, cy, line, true))
        }
        return found
    }

    /**
     * Les ronds de papier avec une tache au milieu : un œil et sa prunelle, quelle que soit la couleur du crayon. Cherchés sur le dessin
     * lui-même (deux points par case) : le papier entre la prunelle et son rond est souvent plus fin qu'une case de la découpe, et la
     * cire l'enjambe par endroits. Les croissants de papier d'un même œil sont donc réunis, et la prunelle est ce qui reste de plein
     * au milieu une fois ces ponts coupés.
     */
    private fun rounds(px: IntArray, pw: Int, c: Cutout, k: Skeleton): List<Spot> {
        val w = pw / 2; val h = px.size / pw / 2; val size = sqrt(k.width * k.height) / 2f; val found = ArrayList<Spot>()
        val wax = BooleanArray(w * h) { i -> var n = 0; for (b in 0..1) for (a in 0..1) { val q = px[(i / w * 2 + b) * pw + i % w * 2 + a]; if (q ushr 24 > 60 && min(q shr 16 and 255, min(q shr 8 and 255, q and 255)) < 225) n++ }; n >= 2 }
        val shut = EyeStain.spread(wax, w, h, 1); val seen = BooleanArray(w * h); val q = IntArray(w * h); val holes = ArrayList<IntArray>()
        for (s in seen.indices) { if (shut[s] || seen[s]) continue
            var n = 0; var a = 0; q[n++] = s; seen[s] = true; var x0 = w; var x1 = 0; var y0 = h; var y1 = 0
            while (a < n) { val i = q[a++]; val x = i % w; val y = i / w; x0 = min(x0, x); x1 = max(x1, x); y0 = min(y0, y); y1 = max(y1, y)
                if (x > 0 && !shut[i - 1] && !seen[i - 1]) { seen[i - 1] = true; q[n++] = i - 1 }; if (x < w - 1 && !shut[i + 1] && !seen[i + 1]) { seen[i + 1] = true; q[n++] = i + 1 }
                if (y > 0 && !shut[i - w] && !seen[i - w]) { seen[i - w] = true; q[n++] = i - w }; if (y < h - 1 && !shut[i + w] && !seen[i + w]) { seen[i + w] = true; q[n++] = i + w } }
            if (n >= 24 && x0 > 1 && y0 > 1 && x1 < w - 2 && y1 < h - 2 && max(x1 - x0, y1 - y0) < 0.30f * size) holes.add(intArrayOf(x0, y0, x1, y1)) }
        // deux croissants voisins, l'un en face de l'autre : le même œil
        var more = true
        while (more) { more = false
            search@ for (i in holes.indices) for (j in i + 1 until holes.size) { val a = holes[i]; val b = holes[j]; val gap = max(max(a[0], b[0]) - min(a[2], b[2]), max(a[1], b[1]) - min(a[3], b[3])); if (gap > 15) continue
                val u = intArrayOf(min(a[0], b[0]), min(a[1], b[1]), max(a[2], b[2]), max(a[3], b[3])); val bw = u[2] - u[0] + 1f; val bh = u[3] - u[1] + 1f; if (max(bw, bh) > 0.30f * size || max(bw, bh) > 1.9f * min(bw, bh)) continue
                holes.removeAt(j); holes[i] = u; more = true; break@search } }
        for (o in holes) {
            val u = o[2] - o[0] + 1; val v = o[3] - o[1] + 1; val low = min(u, v); val cx = (o[0] + o[2] + 1) / 2f; val cy = (o[1] + o[3] + 1) / 2f
            if (low < max(9f, 0.035f * size) || max(u, v) > 2.2f * low || (cy * 2 + k.top) / k.height > 0.75f) continue
            val paper = BooleanArray(u * v) { !shut[(o[1] + it / u) * w + o[0] + it % u] }; var sx = 0f; var sy = 0f; var m = 0; var r = 0f
            // des ponts de plus en plus larges, jusqu'à ce que la prunelle se détache
            for (cut in 2..6) {
                val thin = EyeStain.spread(paper, u, v, cut); val (l, sz) = Grid.label(BooleanArray(u * v) { !thin[it] }, u, v)
                val edge = BooleanArray(sz.size); for (i in l.indices) if (i % u == 0 || i % u == u - 1 || i / u == 0 || i / u == v - 1) edge[l[i]] = true
                var best = 0; for (p in 1 until sz.size) if (!edge[p] && (best == 0 || sz[p] > sz[best])) best = p; if (best == 0) continue
                val fat = EyeStain.spread(BooleanArray(u * v) { l[it] == best }, u, v, cut); sx = 0f; sy = 0f; m = 0
                for (i in fat.indices) if (fat[i] && wax[(o[1] + i / u) * w + o[0] + i % u]) { sx += o[0] + i % u + 0.5f; sy += o[1] + i / u + 0.5f; m++ }
                r = sqrt(m / 3.1416f); if (m >= 6 && r in 0.12f * low..0.54f * low) break else m = 0
            }
            if (m == 0) continue
            // l'épaisseur du rond, au-delà de ce papier
            val line = (0 until 16).map { a -> val t = a * 0.3927f; val dx = kotlin.math.cos(t); val dy = kotlin.math.sin(t); var e = 0.98f / max(abs(dx) * 2 / u, abs(dy) * 2 / v); e = min(e, max(u, v) / 2f); var z = 0f; var gone = 0
                while (z < 24f && gone < 3) { e += 1f; val i = (cy + dy * e).toInt().coerceIn(0, h - 1) * w + (cx + dx * e).toInt().coerceIn(0, w - 1); if (wax[i]) { z += 1f; gone = 0 } else gone++ }; z }.sorted()[8].coerceIn(1f, 16f)
            fun cell(z: Float) = z * 2 / CELL + RIM
            found.add(Spot(cell(cx), cell(cy), (u / 2f + line + 1) * 2 / CELL, (v / 2f + line + 1) * 2 / CELL, cell(sx / m), cell(sy / m), r * 2 / CELL, true))
        }
        return found
    }

    /** Deux ronds vides, ou dont la prunelle se fond dans le trait : les yeux de papier se collent dessus, à leur taille. */
    fun rings(c: Cutout, k: Skeleton): List<Eye> {
        val found = patches(c, k)
        var best: Pair<Spot, Spot>? = null; var score = 0f
        for (i in found.indices) for (j in i + 1 until found.size) {
            val a = found[i]; val b = found[j]; val dx = abs(a.x - b.x); val dy = abs(a.y - b.y); val like = min(a.r, b.r) / max(a.r, b.r); if (like < 0.5f || dy > 0.45f * dx || dx < 0.8f * (a.r + b.r) || dx > 0.7f * k.width / CELL) continue
            val v = like * (a.r + b.r) * (1.2f - dy / dx); if (v > score) { score = v; best = a to b }
        }
        val two = best ?: return emptyList()
        return listOf(two.first, two.second).sortedBy { it.x }.map { val x = (it.x - RIM) * CELL; val y = (it.y - RIM) * CELL; val r = max(it.rx, it.ry) * CELL; Eye(x, y, r, r, x, y, r * 0.46f, false) }
    }

    /** Où proposer des yeux quand l'enfant n'en a pas dessiné : en haut du cœur, écartés comme ceux d'un petit. */
    fun offer(k: Skeleton): List<Eye> {
        val r = (0.21f * k.coreR).coerceIn(20f, 74f); val y = -(k.coreY + 0.30f * k.coreR); val gap = max(1.08f * r, 0.27f * k.coreR)
        return listOf(-gap, gap).map { Eye(k.coreX + it, y, r, r, k.coreX + it, y, r * 0.46f, false) }
    }
}
