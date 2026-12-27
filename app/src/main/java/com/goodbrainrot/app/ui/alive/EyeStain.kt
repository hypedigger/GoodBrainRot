package com.goodbrainrot.app.ui.alive

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Un œil pris comme une tache, et non comme un ovale : toute la cire de sa couleur qui se tient, par-dessus le grain du
 * crayon, et ce qu'elle entoure. C'est exactement cela que l'on décolle du visage : il n'en reste pas un arc, et le trait d'à côté
 * n'est pas entamé. Quand la tache mène ailleurs (elle touche le bord du visage, l'autre œil, une mèche), le rond reste
 * dessiné et seule la prunelle bouge dedans ([stays]) ; si même elle n'est pas libre, on ne touche à rien. [cut] : le rayon où l'on
 * découpe la prunelle.
 */
internal class EyeStain private constructor(val eye: Eye, val x0: Int, val y0: Int, val w: Int, val h: Int, val wax: BooleanArray, val all: BooleanArray, val stays: Boolean, val bare: Boolean, val cut: Float) {
    fun has(m: BooleanArray, x: Int, y: Int) = x - x0 in 0 until w && y - y0 in 0 until h && m[(y - y0) * w + x - x0]

    /** Entre la prunelle et le rond, le papier est nu : rien à remettre sous la prunelle quand elle roule. */
    fun hollow(px: IntArray, pw: Int): Boolean { var n = 0; var b = 0; for (i in all.indices) if (all[i] && !wax[i]) { n++; if (px[(y0 + i / w) * pw + x0 + i % w] ushr 24 < 40) b++ }; return b * 2 > n }

    companion object {
        private const val THIN = 24
        private const val LIKE = 0.20f

        /** Null : cet œil ne se décolle pas proprement. */
        fun take(px: IntArray, pw: Int, ph: Int, e: Eye): EyeStain? {
            val big = max(e.rx, e.ry); val reach = 2.1f * big + 24f
            val x0 = max(0, (e.x - reach).toInt()); val y0 = max(0, (e.y - reach).toInt()); val w = min(pw - 1, (e.x + reach).toInt()) - x0 + 1; val h = min(ph - 1, (e.y + reach).toInt()) - y0 + 1; if (w < 8 || h < 8) return null
            val c = IntArray(w * h) { px[(y0 + it / w) * pw + x0 + it % w] }
            fun oval(i: Int) = hypot((x0 + i % w - e.x) / e.rx, (y0 + i / w - e.y) / e.ry)
            fun eye(i: Int) = hypot(x0 + i % w - e.px, y0 + i / w - e.py)
            val none = BooleanArray(w * h) { c[it] ushr 24 < THIN || min(c[it] shr 16 and 255, min(c[it] shr 8 and 255, c[it] and 255)) > 236 }
            // autour : du papier nu, ou la couleur du visage ; dedans : la couleur de la prunelle et celle du rond
            // (l'ovale n'est parfois que l'intérieur du rond : la couleur de l'œil ne compte pas dans ce qui l'entoure)
            val round = FloatArray(w * h) { oval(it) }; val heart = common(c) { !none[it] && c[it] ushr 24 > 110 && (if (e.pr > 0f) eye(it) < e.pr else round[it] < 1f) }
            val near = BooleanArray(w * h) { round[it] in 1.12f..1.9f && (none[it] || far(c[it], heart) > LIKE) }; var about = 0; var clear = 0; for (i in near.indices) if (near[i]) { about++; if (none[i]) clear++ }
            val bare = clear > 0.40f * about; val face = if (bare) 0 else common(c) { near[it] && !none[it] }
            val ink = BooleanArray(w * h) { round[it] <= 1f && !none[it] && c[it] ushr 24 > 110 && (bare || far(c[it], face) > LIKE) }; if (ink.count { it } < 12) return null
            val dot = common(c) { ink[it] && eye(it) < max(3f, e.pr * 0.8f) }.let { if (it == 0) common(c) { i -> ink[i] } else it }; val ring = common(c) { ink[it] && round[it] > 0.70f }.let { if (it == 0) common(c) { i -> ink[i] } else it }
            // (un rond blanc posé sur un visage de couleur : pas de trait qui le cerne, l'ovale suffit)
            if (!bare && c.indices.count { ink[it] && round[it] > 0.70f } < 0.25f * round.count { it in 0.70f..1f }) { val m = BooleanArray(w * h) { round[it] <= 1f }; return EyeStain(e, x0, y0, w, h, m, m, false, false, e.pr * 1.30f + 4f) }
            val own = BooleanArray(w * h) { !none[it] && (far(c[it], dot) < LIKE || far(c[it], ring) < LIKE) }
            for (gap in intArrayOf(5, 3, 1)) {
                val wide = spread(own, w, h, gap); val got = flood(wide, w, h) { own[it] && round[it] <= 0.92f }; val wax = BooleanArray(w * h) { own[it] && got[it] }
                val b = box(wax, w, h) ?: continue
                if (b[0] <= 1 || b[1] <= 1 || b[2] >= w - 2 || b[3] >= h - 2 || max(b[2] - b[0], b[3] - b[1]) > 3.4f * big) continue
                crumbs(own, wax, w, h)
                // ce que le rond entoure vient avec lui
                val shut = spread(wax, w, h, 5); val out = spread(flood(BooleanArray(w * h) { !shut[it] }, w, h) { it % w == 0 || it % w == w - 1 || it < w || it >= w * (h - 1) }, w, h, 5); val all = BooleanArray(w * h) { wax[it] || !out[it] }
                // un trait d'une autre couleur passe dessous ou le touche : décollé, l'œil y laisserait un trou
                val s4 = spread(all, w, h, 4); val s1 = spread(all, w, h, 1); var edge = 0; var alien = 0
                for (i in c.indices) if (s4[i] && !s1[i]) { edge++; if (c[i] ushr 24 > 200 && !none[i] && !own[i] && min(far(c[i], dot), far(c[i], ring)) > 0.28f && (bare || far(c[i], face) > LIKE)) alien++ }
                if (alien > 0.04f * edge) break
                val g = box(all, w, h)!!; val cut = if (e.pr > 0f) moat(own, w, h, e.px - x0, e.py - y0, e.pr, 0.92f * min(g[2] - g[0], g[3] - g[1]) / 2f) else 0f
                return EyeStain(Eye(x0 + (g[0] + g[2] + 1) / 2f, y0 + (g[1] + g[3] + 1) / 2f, (g[2] - g[0] + 1) / 2f + 1f, (g[3] - g[1] + 1) / 2f + 1f, e.px, e.py, cut / 1.30f, true), x0, y0, w, h, wax, all, false, bare, cut)
            }
            return inside(c, w, h, x0, y0, e, none, dot, face, bare)
        }

        /** Le rond reste sur le visage : la prunelle seule, si du papier la sépare du trait tout autour, et la place où elle peut rouler. */
        private fun inside(c: IntArray, w: Int, h: Int, x0: Int, y0: Int, e: Eye, none: BooleanArray, dot: Int, face: Int, bare: Boolean): EyeStain? {
            if (e.pr <= 0f) return null
            val solid = BooleanArray(w * h) { !none[it] && c[it] ushr 24 > 60 && (bare || far(c[it], face) > LIKE) }
            fun eye(i: Int) = hypot(x0 + i % w - e.px, y0 + i / w - e.py)
            // (quelques grains de cire enjambent le papier entre la prunelle et son rond : coupés au creux de ce papier)
            val cut = moat(solid, w, h, e.px - x0, e.py - y0, e.pr, 0.92f * min(e.rx, e.ry)); val link = (0 until 72).count { val t = it * 0.08727f; val x = (e.px - x0 + cut * kotlin.math.cos(t)).toInt(); val y = (e.py - y0 + cut * kotlin.math.sin(t)).toInt(); x in 0 until w && y in 0 until h && solid[y * w + x] }
            val near = if (link <= 24) cut else 1e9f
            val wide = spread(solid, w, h, 1); val got = flood(BooleanArray(w * h) { wide[it] && eye(it) < near }, w, h) { solid[it] && eye(it) < e.pr * 0.8f && far(c[it], dot) < LIKE }; val pupil = BooleanArray(w * h) { got[it] && solid[it] }
            // (le bout d'un pont reste au rond, la prunelle garde sa taille)
            if (link in 1..24) { val d = pupil.indices.filter { pupil[it] }.map { eye(it) }.sorted(); if (d.isNotEmpty()) { val lim = d[d.size * 93 / 100] + 1.5f; for (i in pupil.indices) if (eye(i) > lim) pupil[i] = false } }
            val b = box(pupil, w, h) ?: return null; val pr = max(b[2] - b[0], b[3] - b[1]) / 2f + 1f; if (pr > 1.7f * e.pr + 4f || pr > 0.62f * min(e.rx, e.ry)) return null
            val wall = spread(BooleanArray(w * h) { solid[it] && !pupil[it] }, w, h, 3); val room = flood(BooleanArray(w * h) { !wall[it] }, w, h) { pupil[it] }; val r = box(room, w, h) ?: return null
            if (r[0] <= 1 || r[1] <= 1 || r[2] >= w - 2 || r[3] >= h - 2) return null
            val rx = (r[2] - r[0]) / 2f + 3f; val ry = (r[3] - r[1]) / 2f + 3f; if (max(rx, ry) > 1.15f * max(e.rx, e.ry) || min(rx, ry) < pr * 1.12f) return null
            return EyeStain(Eye(x0 + (r[0] + r[2] + 1) / 2f, y0 + (r[1] + r[3] + 1) / 2f, rx, ry, x0 + (b[0] + b[2] + 1) / 2f, y0 + (b[1] + b[3] + 1) / 2f, pr / 1.12f, true), x0, y0, w, h, pupil, pupil, true, bare, pr + 2f)
        }

        /** Où finit la prunelle : au creux du papier qui la sépare de son rond, le cercle le moins couvert de cire. */
        private fun moat(own: BooleanArray, w: Int, h: Int, cx: Float, cy: Float, pr: Float, far: Float): Float {
            var best = pr * 1.30f + 3f; var low = 2f; var n = 0; var sum = 0f; var r = pr * 0.95f + 1f
            while (r < far) { val f = (0 until 72).count { val t = it * 0.08727f; val x = (cx + r * kotlin.math.cos(t)).toInt(); val y = (cy + r * kotlin.math.sin(t)).toInt(); x in 0 until w && y in 0 until h && own[y * w + x] } / 72f
                if (f < low - 0.03f) { low = f; n = 1; sum = r } else if (f <= low + 0.02f && r - sum / n < 9f) { n++; sum += r }; r += 1f }
            if (n > 0 && low < 0.75f) best = sum / n
            return best
        }

        /** Les miettes de cire tombées tout près de l'œil partent avec lui. */
        private fun crumbs(own: BooleanArray, wax: BooleanArray, w: Int, h: Int) {
            val close = spread(wax, w, h, 14); val seen = wax.clone(); val q = IntArray(w * h)
            for (s in own.indices) { if (!own[s] || seen[s] || !close[s]) continue
                var n = 0; var k = 0; var away = false; q[n++] = s; seen[s] = true
                while (k < n) { val i = q[k++]; if (!close[i]) away = true; val x = i % w; for (j in intArrayOf(if (x > 0) i - 1 else -1, if (x < w - 1) i + 1 else -1, i - w, i + w)) if (j in own.indices && own[j] && !seen[j]) { seen[j] = true; q[n++] = j } }
                if (!away && n < 220) for (j in 0 until n) wax[q[j]] = true }
        }

        fun far(a: Int, b: Int) = max(abs((a shr 16 and 255) - (b shr 16 and 255)), max(abs((a shr 8 and 255) - (b shr 8 and 255)), abs((a and 255) - (b and 255)))) / 255f
        /** La couleur médiane des points choisis ; 0 : aucun. */
        private inline fun common(c: IntArray, on: (Int) -> Boolean): Int {
            val r = IntArray(256); val g = IntArray(256); val b = IntArray(256); var n = 0; for (i in c.indices) if (on(i)) { n++; r[c[i] shr 16 and 255]++; g[c[i] shr 8 and 255]++; b[c[i] and 255]++ }; if (n == 0) return 0
            return (255 shl 24) or (mid(r, n) shl 16) or (mid(g, n) shl 8) or mid(b, n)
        }
        private fun mid(h: IntArray, n: Int): Int { var k = 0; var s = h[0]; while (s <= n / 2) s += h[++k]; return k }

        /** Tout ce qui est à moins de [k] points de [m]. */
        fun spread(m: BooleanArray, w: Int, h: Int, k: Int): BooleanArray {
            val a = BooleanArray(m.size); val b = BooleanArray(m.size)
            for (y in 0 until h) { var l = -99; for (x in 0 until w) { if (m[y * w + x]) l = x; if (x - l <= k) a[y * w + x] = true }; l = 9999; for (x in w - 1 downTo 0) { if (m[y * w + x]) l = x; if (l - x <= k) a[y * w + x] = true } }
            for (x in 0 until w) { var l = -99; for (y in 0 until h) { if (a[y * w + x]) l = y; if (y - l <= k) b[y * w + x] = true }; l = 9999; for (y in h - 1 downTo 0) { if (a[y * w + x]) l = y; if (l - y <= k) b[y * w + x] = true } }
            return b
        }
        private inline fun flood(m: BooleanArray, w: Int, h: Int, from: (Int) -> Boolean): BooleanArray {
            val o = BooleanArray(m.size); val q = IntArray(m.size); var n = 0; for (i in m.indices) if (m[i] && from(i)) { o[i] = true; q[n++] = i }
            var k = 0
            while (k < n) { val i = q[k++]; val x = i % w
                if (x > 0 && m[i - 1] && !o[i - 1]) { o[i - 1] = true; q[n++] = i - 1 }; if (x < w - 1 && m[i + 1] && !o[i + 1]) { o[i + 1] = true; q[n++] = i + 1 }
                if (i >= w && m[i - w] && !o[i - w]) { o[i - w] = true; q[n++] = i - w }; if (i < w * (h - 1) && m[i + w] && !o[i + w]) { o[i + w] = true; q[n++] = i + w } }
            return o
        }
        private fun box(m: BooleanArray, w: Int, h: Int): IntArray? { val b = intArrayOf(w, h, -1, -1); for (y in 0 until h) for (x in 0 until w) if (m[y * w + x]) { b[0] = min(b[0], x); b[1] = min(b[1], y); b[2] = max(b[2], x); b[3] = max(b[3], y) }; return if (b[2] < 0) null else b }
    }
}
