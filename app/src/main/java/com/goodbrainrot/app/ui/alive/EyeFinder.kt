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

    fun find(c: Cutout, k: Skeleton): List<Eye> {
        val s = c.scan; val w = c.w; val h = c.h; val n = w * h; val size = sqrt(k.width * k.height) / CELL
        val spots = ArrayList<Spot>()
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
            // un monstre à trois yeux : les autres ronds pareils viennent avec
            val more = if (two[0].globe) spots.filter { it !in two && it.globe && it.r > 0.55f * two[0].r && it.r < 1.8f * two[0].r && abs(it.y - two[0].y) < 4f * two[0].r } else emptyList()
            return out((two + more).take(4))
        }
        spots.filter { it.globe && (it.y - top) / tall < 0.72f }.maxByOrNull { it.r }?.let { return out(listOf(it)) }
        // un seul point : l'œil d'un animal de profil, vers le haut et vers un bout
        return out(listOfNotNull(spots.filter { !it.globe && (it.y - top) / tall < 0.5f && abs((it.x - left) / wide - 0.5f) > 0.2f && it.r > 0.008f * size }.maxByOrNull { it.r - 0.02f * abs(it.y - top) }))
    }

    /** Le rond clair autour d'une prunelle : centre et demi-tailles, son trait compris. Null : pas de rond. */
    private fun globe(c: Cutout, cx: Float, cy: Float, r: Float, size: Float): FloatArray? {
        val s = c.scan; val w = c.w; val far = 0.19f * size
        // seize rayons depuis la prunelle : du clair, puis un trait plus sombre ou une autre couleur
        val d = FloatArray(16); val rim = FloatArray(16)
        for (a in 0 until 16) {
            val t = a * 0.3927f; val ux = kotlin.math.cos(t); val uy = kotlin.math.sin(t); var q = r + 1.5f; var white = 0; var end = -1f
            while (q < far) { val i = (cy + uy * q).toInt().coerceIn(0, c.h - 1) * w + (cx + ux * q).toInt().coerceIn(0, w - 1); val lo = min(s.r[i], min(s.g[i], s.b[i])); if (lo > 0.80f) white++ else if (white > 0 || q > r + 5f) { end = q; break }; q += 0.5f }
            if (end < 0f) return null
            if (white == 0) { d[a] = -1f; continue }
            d[a] = end; val dim = s.lum((cy + uy * end).toInt() * w + (cx + ux * end).toInt()); var e = end
            // l'épaisseur du trait qui cerne l'œil
            while (e < end + 6f) { val i = (cy + uy * (e + 0.5f)).toInt().coerceIn(0, c.h - 1) * w + (cx + ux * (e + 0.5f)).toInt().coerceIn(0, w - 1); if (s.lum(i) > max(dim, 0.45f) + 0.10f || s.lum(i) > 0.55f) break; e += 0.5f }
            rim[a] = e
        }
        val ok = (0 until 16).filter { d[it] > 0f }; if (ok.size < 12) return null
        var x0 = 1e9f; var x1 = -1e9f; var y0 = 1e9f; var y1 = -1e9f
        for (a in ok) { val t = a * 0.3927f; val x = cx + kotlin.math.cos(t) * rim[a]; val y = cy + kotlin.math.sin(t) * rim[a]; x0 = min(x0, x); x1 = max(x1, x); y0 = min(y0, y); y1 = max(y1, y) }
        val rx = (x1 - x0) / 2; val ry = (y1 - y0) / 2; if (max(rx, ry) > 1.9f * min(rx, ry) || min(rx, ry) < 1.25f * r) return null
        return floatArrayOf((x0 + x1) / 2, (y0 + y1) / 2, rx + 0.5f, ry + 0.5f)
    }

    /** Où proposer des yeux quand l'enfant n'en a pas dessiné : en haut du cœur, écartés comme ceux d'un petit. */
    fun offer(k: Skeleton): List<Eye> {
        val r = (0.21f * k.coreR).coerceIn(20f, 74f); val y = -(k.coreY + 0.30f * k.coreR); val gap = max(1.08f * r, 0.27f * k.coreR)
        return listOf(-gap, gap).map { Eye(k.coreX + it, y, r, r, k.coreX + it, y, r * 0.46f, false) }
    }
}
