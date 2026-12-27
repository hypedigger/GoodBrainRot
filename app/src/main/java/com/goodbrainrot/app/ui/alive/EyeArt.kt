package com.goodbrainrot.app.ui.alive

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Les yeux, détachés du dessin pour pouvoir cligner et regarder : le dessin sans eux (le papier ou la couleur d'autour
 * les remplace) et une planche de vignettes, une colonne par œil — en haut le globe sans sa prunelle, en bas la prunelle.
 */
internal class EyeArt(val drawing: IntArray, val atlas: IntArray, val eyes: List<Eye>) {
    companion object {
        const val TILE = 128
        const val MOST = 4
        const val W = TILE * MOST; const val H = TILE * 2
        /** La vignette déborde un peu de l'œil : du globe, et de la prunelle. */
        const val GLOBE = 1.12f; const val PUPIL = 1.6f
        private const val WHITE = 0xFFFDFBF4.toInt(); private const val INK = 0xFF2A2536.toInt()
        /** L'intérieur d'un œil laissé vide : le papier se voit à travers. */
        private const val BARE = 0x00FDFBF4

        /** [eyes] rendus : ceux que l'on a pu décoller, à leur vraie taille. Aucun si l'un des yeux dessinés tient au visage : on ne cligne pas à moitié. */
        fun of(px: IntArray, w: Int, h: Int, found: List<Eye>): EyeArt {
            val out = px.clone(); val atlas = IntArray(W * H); var stains = found.take(MOST).map { if (it.drawn) EyeStain.take(px, w, h, it) else null }
            // une prunelle libre et l'autre fondue dans son rond : les deux clignent d'une pièce, aucune ne louche
            if (stains.any { it != null && it.eye.pr <= 0f } && stains.any { it != null && it.eye.pr > 0f }) stains = found.take(MOST).map { if (it.drawn) EyeStain.take(px, w, h, Eye(it.x, it.y, it.rx, it.ry, it.px, it.py, 0f, true)) else null }
            if (found.take(MOST).indices.any { found[it].drawn && stains[it] == null }) return EyeArt(out, atlas, emptyList())
            val eyes = found.take(MOST).mapIndexed { i, e -> stains[i]?.eye ?: e }
            fun at(x: Float, y: Float) = px[y.toInt().coerceIn(0, h - 1) * w + x.toInt().coerceIn(0, w - 1)]
            for ((k, e) in eyes.withIndex()) {
                val st = stains[k]; val dot = e.drawn && e.pr <= 0f; val globe = e.drawn && !dot
                if (st != null) erase(out, px, w, h, e, st)
                // le blanc de l'œil, là où il n'y a ni prunelle ni contour
                val white = if (globe && st!!.hollow(px, w)) BARE else if (globe) mean((0 until 64).map { val t = it * 0.0982f; val r = e.pr + 0.35f * (min(e.rx, e.ry) - e.pr); at(e.px + cos(t) * r, e.py + sin(t) * r) }.filter { lum(it) > 0.7f }) ?: BARE else WHITE
                for (j in 0 until TILE) for (i in 0 until TILE) {
                    val u = (i + 0.5f) / TILE * 2 - 1; val v = (j + 0.5f) / TILE * 2 - 1; val o = j * W + k * TILE + i; val q = o + TILE * W
                    val r = hypot(u, v) * GLOBE; val x = e.x + u * e.rx * GLOBE; val y = e.y + v * e.ry * GLOBE
                    val here = if (st == null) 1f else { var n = 0; for (b in -1..1) for (a in -1..1) if (st.has(st.all, x.toInt() + a, y.toInt() + b)) n++; min(1f, n / 5f) }
                    if (globe) {
                        val c = at(x, y); val d = hypot(x - e.px, y - e.py)
                        val m = ((st!!.cut + 1.5f - d) / 2f).coerceIn(0f, 1f)          // (la prunelle laisse la place au blanc)
                        atlas[o] = if (st.stays) 0 else fade(mix(c, white, m), here)
                        val z = at(e.px + u * e.pr * PUPIL, e.py + v * e.pr * PUPIL); val rp = hypot(u, v) * PUPIL
                        atlas[q] = fade(z or (255 shl 24), ((0.80f - lum(z)) / 0.30f).coerceIn(0f, 1f) * ((st.cut + 1.5f - rp * e.pr) / 2f).coerceIn(0f, 1f))
                    } else if (dot) atlas[o] = fade(at(x, y), here)
                    else {
                        // des yeux de papier à coller : un rond blanc cerné au feutre, une prunelle et son éclat
                        val wob = 0.015f * sin(3f * atan2(v, u) + k) + 0.010f * sin(5f * atan2(v, u) + 2f * k); val line = ((r - 0.86f - wob) / 0.03f).coerceIn(0f, 1f)
                        atlas[o] = fade(mix(WHITE, INK, line), ((1.0f + wob - r) / 0.03f + 0.5f).coerceIn(0f, 1f))
                        val rp = hypot(u, v) * PUPIL; val hl = ((0.27f - hypot(u * PUPIL + 0.34f, v * PUPIL + 0.36f)) / 0.06f + 0.5f).coerceIn(0f, 1f)
                        atlas[q] = fade(mix(INK, WHITE, hl), ((1.0f - rp) / 0.06f + 0.5f).coerceIn(0f, 1f))
                    }
                }
            }
            return EyeArt(out, atlas, eyes)
        }

        /** À la place de l'œil : ce qu'il y a juste autour, fondu d'un bord à l'autre. */
        private fun erase(out: IntArray, px: IntArray, w: Int, h: Int, e: Eye, st: EyeStain) {
            val wide = EyeStain.spread(st.all, st.w, st.h, 3)
            // du papier nu : la cire de l'œil s'en va, et le flou de son bord ; un trait voisin garde le sien
            if (st.bare) { val tight = EyeStain.spread(st.wax, st.w, st.h, 2); for (i in wide.indices) if (wide[i]) { val o = (st.y0 + i / st.w) * w + st.x0 + i % st.w; if (st.all[i] || tight[i] || out[o] ushr 24 < 200) out[o] = 0 }; if (!st.stays) dust(out, w, st); return }
            val n = 48; val ring = FloatArray(n * 4); val all = FloatArray(4); val gx = e.rx * 1.14f + 9f; val gy = e.ry * 1.14f + 9f
            for (a in 0 until n) { val t = a * 6.2832f / n
                for (s in 0..11) { val k = 1f + s * 0.02f; val x = (e.x + cos(t) * gx * k).toInt().coerceIn(0, w - 1); val y = (e.y + sin(t) * gy * k).toInt().coerceIn(0, h - 1); val c = px[y * w + x]; val q = (c ushr 24) / 255f
                    ring[a * 4] += q / 12f; ring[a * 4 + 1] += q * (c shr 16 and 255) / 12f; ring[a * 4 + 2] += q * (c shr 8 and 255) / 12f; ring[a * 4 + 3] += q * (c and 255) / 12f } }
            // la couleur la plus courante autour l'emporte sur un trait qui passe par là
            for (j in 0..3) { val v = FloatArray(n) { ring[it * 4 + j] }.sorted(); all[j] = (v[n / 2] + v[n / 2 - 4] + v[n / 2 + 4]) / 3f }
            if ((0 until n).count { ring[it * 4] < 0.08f } > n / 4) all.fill(0f)          // du papier nu autour : du papier nu dessous
            // un trait tout proche (l'autre œil, le bord du visage) ne bave pas dans le trou
            for (a in 0 until n) if (abs(ring[a * 4] - all[0]) + (1..3).sumOf { abs(ring[a * 4 + it] - all[it]).toDouble() } / 255 > if (all[0] == 0f) 0.0 else 0.30) for (j in 0..3) ring[a * 4 + j] = all[j]
            for (y in max(0, (e.y - gy).toInt())..min(h - 1, (e.y + gy).toInt())) for (x in max(0, (e.x - gx).toInt())..min(w - 1, (e.x + gx).toInt())) {
                val u = (x - e.x) / gx; val v = (y - e.y) / gy; val r = hypot(u, v); if (r >= 1f) continue
                val f = ((atan2(v, u) / 6.2832f + 1f) % 1f) * n; val i = f.toInt() % n; val j = (i + 1) % n; val g = f - f.toInt(); val m = max(0f, (r - 0.55f) / 0.45f).let { it * it }
                val c = FloatArray(4) { q -> (ring[i * 4 + q] * (1 - g) + ring[j * 4 + q] * g) * m + all[q] * (1 - m) }
                val a = c[0].coerceIn(0f, 1f); val o = y * w + x
                if (!st.has(wide, x, y)) continue; val s = if (a < 0.02f) 0 else ((a * 255).toInt() shl 24) or ((c[1] / a).toInt().coerceIn(0, 255) shl 16) or ((c[2] / a).toInt().coerceIn(0, 255) shl 8) or (c[3] / a).toInt().coerceIn(0, 255)
                out[o] = s
            }
        }

        /** Quelques points perdus là où était l'œil, trop petits pour être un trait de l'enfant. */
        private fun dust(out: IntArray, w: Int, st: EyeStain) {
            val near = EyeStain.spread(st.all, st.w, st.h, 8); fun at(i: Int) = (st.y0 + i / st.w) * w + st.x0 + i % st.w
            val (l, sz) = Grid.label(BooleanArray(near.size) { out[at(it)] ushr 24 > 0 }, st.w, st.h); val away = BooleanArray(sz.size)
            for (i in l.indices) if (!near[i]) away[l[i]] = true
            for (i in l.indices) if (l[i] != 0 && !away[l[i]] && sz[l[i]] < 40) out[at(i)] = 0
        }

        private fun lum(c: Int): Float { val a = (c ushr 24) / 255f; return (0.30f * (c shr 16 and 255) + 0.59f * (c shr 8 and 255) + 0.11f * (c and 255)) / 255f * a + 1f - a }
        private fun fade(c: Int, a: Float) = ((c ushr 24) * a + 0.5f).toInt() shl 24 or (c and 0xFFFFFF)
        private fun mix(a: Int, b: Int, k: Float): Int { val ch = { s: Int -> ((a ushr s and 255) * (1 - k) + (b ushr s and 255) * k + 0.5f).toInt().coerceIn(0, 255) shl s }; return ch(24) or ch(16) or ch(8) or ch(0) }
        /** La couleur moyenne, chacune comptant pour ce qu'elle couvre ; null : presque rien de peint. */
        private fun mean(v: List<Int>): Int? {
            if (v.size < 6) return null
            val all = v.sumOf { it ushr 24 }; if (all < v.size * 26) return null; val ch = { s: Int -> v.sumOf { (it shr s and 255) * (it ushr 24) } / all shl s }
            return (all / v.size shl 24) or ch(16) or ch(8) or ch(0)
        }
    }
}
