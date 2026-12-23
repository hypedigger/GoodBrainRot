package com.goodbrainrot.app.ui.ball

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

// ===========================================================================
// La boule qui ramasse tout — pâte à modeler : fabrique de maillages (calcul pur, hors fil OpenGL).
//
// Chaque objet du jeu est modelé ici avec quelques formes rondes (boule, boîte aux bords doux, tour de potier, boudin,
// découpe épaisse), aux normales exactes : les reflets glissent bien. [q] règle la finesse : le même modelage donne la
// version de près (1), la version de loin (0,5) et, fondue par [melt], la version minuscule (aussi celle des ombres).
//
// Sommet envoyé à la carte graphique : 24 octets = position (3 flottants), normale + brillance (4 octets signés),
// couleur + occlusion (4 octets), teinte / lumière propre / vernis / libre (4 octets).
// ===========================================================================

internal const val PI_F = PI.toFloat()
internal const val TWO_PI = 2f * PI_F

internal class BallMesh(val data: ByteBuffer, val index: ShortBuffer, val verts: Int, val count: Int, val lo: FloatArray, val hi: FloatArray) {
    companion object { const val STRIDE = 24 }
}

internal class Clay(val q: Float = 1f) {
    private companion object { const val V = 13 }
    private var v = FloatArray(V * 1024); var nv = 0; private set
    private var ix = ShortArray(4096); var ni = 0; private set

    // repère courant (3 x 4, colonnes) et sa matrice de normales
    private var m = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f)
    private val nm = FloatArray(9); private var dirty = true
    private val stack = ArrayList<FloatArray>()

    // matière courante
    var r = 1f; var g = 1f; var b = 1f; var ao = 1f
    /** Brillance (0 mat … 1 laqué), part de la teinte de l'instance, lumière propre, vernis (reflets du ciel). */
    var gloss = 0.55f; var tint = 0f; var glow = 0f; var coat = 0.5f

    /** Couleur 0xRRGGBB, éclaircie ou assombrie par [k]. */
    fun c(hex: Int, k: Float = 1f): Clay {
        r = min(1f, ((hex shr 16) and 255) / 255f * k); g = min(1f, ((hex shr 8) and 255) / 255f * k); b = min(1f, (hex and 255) / 255f * k)
        tint = 0f; glow = 0f
        return this
    }
    /** Couleur de l'instance (chaque exemplaire a la sienne), multipliée par le gris [k]. */
    fun ct(k: Float = 1f): Clay { r = k; g = k; b = k; tint = 1f; glow = 0f; return this }
    fun mat(gloss: Float, coat: Float = gloss): Clay { this.gloss = gloss; this.coat = coat; return this }
    fun lit(k: Float): Clay { glow = k; return this }

    inline fun at(x: Float, y: Float, z: Float, ry: Float = 0f, rx: Float = 0f, rz: Float = 0f, s: Float = 1f, body: Clay.() -> Unit) {
        push(); move(x, y, z)
        if (ry != 0f) turn(ry, 1); if (rx != 0f) turn(rx, 0); if (rz != 0f) turn(rz, 2)
        if (s != 1f) size(s, s, s)
        body(); pop()
    }
    fun push() { stack.add(m.copyOf()) }
    fun pop() { m = stack.removeAt(stack.size - 1); dirty = true }
    fun move(x: Float, y: Float, z: Float) {
        for (k in 0..2) m[9 + k] += m[k] * x + m[3 + k] * y + m[6 + k] * z
    }
    fun size(x: Float, y: Float = x, z: Float = x) { for (k in 0..2) { m[k] *= x; m[3 + k] *= y; m[6 + k] *= z }; dirty = true }
    /** Tourne de [deg] degrés autour de l'axe 0 = x, 1 = y, 2 = z. */
    fun turn(deg: Float, axis: Int) {
        val a = deg * PI_F / 180f; val co = cos(a); val si = sin(a)
        val i = (axis + 1) % 3 * 3; val j = (axis + 2) % 3 * 3
        for (k in 0..2) { val u = m[i + k]; val w = m[j + k]; m[i + k] = u * co + w * si; m[j + k] = w * co - u * si }
        dirty = true
    }

    private fun seg(n: Int, lo: Int = 5) = max(lo, (n * q + 0.5f).toInt())

    fun vtx(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float): Int {
        if ((nv + 1) * V > v.size) v = v.copyOf(v.size * 2)
        check(nv < 65535) { "mesh too big" }
        if (dirty) {
            // cofacteurs : bonnes normales même si le repère est étiré
            nm[0] = m[4] * m[8] - m[5] * m[7]; nm[1] = m[5] * m[6] - m[3] * m[8]; nm[2] = m[3] * m[7] - m[4] * m[6]
            nm[3] = m[7] * m[2] - m[8] * m[1]; nm[4] = m[8] * m[0] - m[6] * m[2]; nm[5] = m[6] * m[1] - m[7] * m[0]
            nm[6] = m[1] * m[5] - m[2] * m[4]; nm[7] = m[2] * m[3] - m[0] * m[5]; nm[8] = m[0] * m[4] - m[1] * m[3]
            if (m[0] * nm[0] + m[1] * nm[1] + m[2] * nm[2] < 0f) for (k in 0..8) nm[k] = -nm[k]
            dirty = false
        }
        val o = nv * V
        for (k in 0..2) v[o + k] = m[k] * x + m[3 + k] * y + m[6 + k] * z + m[9 + k]
        val a = nm[0] * nx + nm[3] * ny + nm[6] * nz; val e = nm[1] * nx + nm[4] * ny + nm[7] * nz; val f = nm[2] * nx + nm[5] * ny + nm[8] * nz
        val l = 1f / sqrt(a * a + e * e + f * f).coerceAtLeast(1e-12f)
        v[o + 3] = a * l; v[o + 4] = e * l; v[o + 5] = f * l
        v[o + 6] = r; v[o + 7] = g; v[o + 8] = b; v[o + 9] = ao
        v[o + 10] = gloss; v[o + 11] = tint * 0.5f + (if (glow > 0f) 1f + (glow * 255f).toInt() else 0f); v[o + 12] = coat
        return nv++
    }

    /** Triangle, retourné tout seul pour regarder du côté de ses normales ; les triangles aplatis sont oubliés. */
    fun tri(a: Int, b: Int, c: Int) {
        val p = a * V; val s = b * V; val t = c * V
        val ux = v[s] - v[p]; val uy = v[s + 1] - v[p + 1]; val uz = v[s + 2] - v[p + 2]
        val wx = v[t] - v[p]; val wy = v[t + 1] - v[p + 1]; val wz = v[t + 2] - v[p + 2]
        val nx = uy * wz - uz * wy; val ny = uz * wx - ux * wz; val nz = ux * wy - uy * wx
        if (nx * nx + ny * ny + nz * nz < 1e-16f) return
        val d = nx * (v[p + 3] + v[s + 3] + v[t + 3]) + ny * (v[p + 4] + v[s + 4] + v[t + 4]) + nz * (v[p + 5] + v[s + 5] + v[t + 5])
        if (ni + 3 > ix.size) ix = ix.copyOf(ix.size * 2)
        ix[ni++] = a.toShort(); if (d >= 0f) { ix[ni++] = b.toShort(); ix[ni++] = c.toShort() } else { ix[ni++] = c.toShort(); ix[ni++] = b.toShort() }
    }
    private fun quads(base: Int, rows: Int, cols: Int) {
        for (i in 0 until rows - 1) for (j in 0 until cols - 1) {
            val a = base + i * cols + j; tri(a, a + 1, a + cols + 1); tri(a, a + cols + 1, a + cols)
        }
    }

    // ------------------------------------------------------------------ formes
    /** Boule étirée ; [from] / [to] : seulement une tranche de hauteur (0 = pôle bas, 1 = pôle haut). */
    fun ball(x: Float, y: Float, z: Float, rx: Float, ry: Float = rx, rz: Float = rx, lat: Int = 9, lon: Int = 14, from: Float = 0f, to: Float = 1f) {
        val la = seg(lat, 4); val lo = seg(lon, 6); val base = nv
        for (i in 0..la) {
            val ph = (from + (to - from) * i / la) * PI_F; val sy = -cos(ph); val sr = sin(ph)
            for (j in 0..lo) {
                val th = j * TWO_PI / lo; val dx = sr * cos(th); val dz = sr * sin(th)
                vtx(x + dx * rx, y + sy * ry, z + dz * rz, dx / rx, sy / ry, dz / rz)
            }
        }
        quads(base, la + 1, lo + 1)
    }

    /**
     * Boîte aux bords arrondis (rayon [rd]), centrée en ([x], [y], [z]), demi-côtés [hx], [hy], [hz] ; [tx] / [tz] : largeur et
     * profondeur du dessus par rapport au dessous ; [shift] : le dessus glisse vers +z.
     */
    fun box(x: Float, y: Float, z: Float, hx: Float, hy: Float, hz: Float, rd: Float = 0.1f, tx: Float = 1f, tz: Float = 1f, shift: Float = 0f) {
        val rr = min(rd, min(hx, min(hy, hz)) * 0.98f)
        val soft = rr / max(hx, max(hy, hz))                  // (un arrondi à peine visible ne mérite pas de triangles)
        val n = if (soft < 0.045f) 0 else if (q < 0.7f) (if (soft > 0.13f) 1 else 0) else if (soft > 0.13f) 2 else 1
        fun axis(h: Float): FloatArray {
            if (n == 0) return floatArrayOf(-h, h)
            val e = h - rr; val out = FloatArray(2 * (n + 1))
            for (k in 0..n) { val t = e + rr * tan(PI_F / 4f * k / n); out[n + 1 + k] = t; out[n - k] = -t }
            return out
        }
        val ax = arrayOf(axis(hx), axis(hy), axis(hz)); val h = floatArrayOf(hx, hy, hz)
        val e = floatArrayOf(hx - rr, hy - rr, hz - rr); val p = FloatArray(3); val c = FloatArray(3); val d = FloatArray(3)
        for (face in 0 until 6) {
            val a = face / 2; val s = if (face % 2 == 0) 1f else -1f; val u = (a + 1) % 3; val w = (a + 2) % 3
            val base = nv; val rows = ax[w].size; val cols = ax[u].size
            for (i in 0 until rows) for (j in 0 until cols) {
                p[a] = s * h[a]; p[u] = ax[u][j]; p[w] = ax[w][i]
                if (n == 0) { d[0] = 0f; d[1] = 0f; d[2] = 0f; d[a] = s; c[0] = p[0]; c[1] = p[1]; c[2] = p[2] }
                else {
                    for (k in 0..2) { c[k] = p[k].coerceIn(-e[k], e[k]); d[k] = p[k] - c[k] }
                    val l = 1f / sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]).coerceAtLeast(1e-9f)
                    for (k in 0..2) { d[k] *= l; c[k] += d[k] * rr }
                }
                val t = (c[1] + hy) / (2f * hy); val kx = 1f + (tx - 1f) * t; val kz = 1f + (tz - 1f) * t
                val slope = abs(d[0]) * hx * (1f - tx) / (2f * hy) + abs(d[2]) * hz * (1f - tz) / (2f * hy) - d[2] * shift / (2f * hy)
                vtx(x + c[0] * kx, y + c[1], z + c[2] * kz + shift * t, d[0], d[1] + slope, d[2])
            }
            quads(base, rows, cols)
        }
    }

    /**
     * Tour de potier autour de y : [p] = rayon, hauteur, rayon, hauteur… de bas en haut (dehors), et du haut vers le bas pour
     * l'intérieur d'un creux. Les angles francs restent francs, les autres sont lissés.
     */
    fun pot(vararg p: Float, seg: Int = 16, x: Float = 0f, y: Float = 0f, z: Float = 0f, crease: Float = 0.62f) {
        val n = p.size / 2 - 1; val sg = seg(seg, 6)
        val nr = FloatArray(n); val ny = FloatArray(n)
        for (i in 0 until n) {
            val dr = p[2 * i + 2] - p[2 * i]; val dy = p[2 * i + 3] - p[2 * i + 1]; val l = 1f / sqrt(dr * dr + dy * dy).coerceAtLeast(1e-9f)
            nr[i] = dy * l; ny[i] = -dr * l
        }
        fun ring(i: Int, a: Float, bb: Float): Int {
            val base = nv
            for (j in 0..sg) { val th = j * TWO_PI / sg; vtx(x + p[2 * i] * cos(th), y + p[2 * i + 1], z + p[2 * i] * sin(th), a * cos(th), bb, a * sin(th)) }
            return base
        }
        fun smooth(i: Int) = i > 0 && i < n && nr[i - 1] * nr[i] + ny[i - 1] * ny[i] > crease
        var from = ring(0, nr[0], ny[0])
        for (i in 0 until n) {
            val s = smooth(i + 1)
            val to = if (s) ring(i + 1, nr[i] + nr[i + 1], ny[i] + ny[i + 1]) else ring(i + 1, nr[i], ny[i])
            for (j in 0 until sg) { tri(from + j, from + j + 1, to + j + 1); tri(from + j, to + j + 1, to + j) }
            from = if (s || i == n - 1) to else ring(i + 1, nr[i + 1], ny[i + 1])
        }
    }

    /** Rondin (cylindre aux bords cassés) posé en [y], haut de [h]. */
    fun log(x: Float, y: Float, z: Float, rad: Float, h: Float, top: Float = rad, bevel: Float = min(rad, h) * 0.18f, seg: Int = 16) =
        pot(0f, 0f, rad - bevel, 0f, rad, bevel, top, h - bevel, top - bevel, h, 0f, h, seg = seg, x = x, y = y, z = z)

    /** Boudin qui suit les points [p] (x, y, z…), de rayon [r0] à [r1], bouts ronds. */
    fun worm(p: FloatArray, r0: Float, r1: Float = r0, seg: Int = 9) {
        val n = p.size / 3; val sg = seg(seg, 5)
        var ux = 0f; var uy = 0f; var uz = 0f
        val rings = ArrayList<Int>()
        for (i in -2 until n + 2) {
            val k = i.coerceIn(0, n - 1); val a = max(0, k - 1) * 3; val bb = min(n - 1, k + 1) * 3
            var fx = p[bb] - p[a]; var fy = p[bb + 1] - p[a + 1]; var fz = p[bb + 2] - p[a + 2]
            val fl = 1f / sqrt(fx * fx + fy * fy + fz * fz).coerceAtLeast(1e-9f); fx *= fl; fy *= fl; fz *= fl
            if (i == -2) { if (abs(fy) < 0.9f) { ux = -fz; uy = 0f; uz = fx } else { ux = 1f; uy = 0f; uz = 0f } }
            // (le repère suit la courbe sans vriller)
            val d = ux * fx + uy * fy + uz * fz; ux -= d * fx; uy -= d * fy; uz -= d * fz
            val ul = 1f / sqrt(ux * ux + uy * uy + uz * uz).coerceAtLeast(1e-9f); ux *= ul; uy *= ul; uz *= ul
            val wx = fy * uz - fz * uy; val wy = fz * ux - fx * uz; val wz = fx * uy - fy * ux
            val rad = r0 + (r1 - r0) * k / max(1, n - 1)
            val cap = when (i) { -2 -> -1f; -1 -> -0.7f; n -> 0.7f; n + 1 -> 1f; else -> 0f }
            val rr = rad * sqrt(1f - cap * cap); val px = p[k * 3] + fx * cap * rad; val py = p[k * 3 + 1] + fy * cap * rad; val pz = p[k * 3 + 2] + fz * cap * rad
            rings.add(nv)
            for (j in 0..sg) {
                val th = j * TWO_PI / sg; val co = cos(th); val si = sin(th); val s = sqrt(1f - cap * cap)
                val nx = (ux * co + wx * si); val ny = (uy * co + wy * si); val nz = (uz * co + wz * si)
                vtx(px + nx * rr, py + ny * rr, pz + nz * rr, nx * s + fx * cap, ny * s + fy * cap, nz * s + fz * cap)
            }
        }
        for (i in 0 until rings.size - 1) for (j in 0 until sg) { val a = rings[i] + j; val c = rings[i + 1] + j; tri(a, a + 1, c + 1); tri(a, c + 1, c) }
    }
    fun rod(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, r0: Float, r1: Float = r0, seg: Int = 8) = worm(floatArrayOf(x0, y0, z0, x1, y1, z1), r0, r1, seg)

    /** Arc de boudin dans le plan xy : centre, rayon, angles en degrés. */
    fun arc(x: Float, y: Float, z: Float, rad: Float, a0: Float, a1: Float, th: Float, n: Int = 10, seg: Int = 8, th1: Float = th) {
        val k = seg(n, 4); val p = FloatArray((k + 1) * 3)
        for (i in 0..k) { val a = (a0 + (a1 - a0) * i / k) * PI_F / 180f; p[i * 3] = x + cos(a) * rad; p[i * 3 + 1] = y + sin(a) * rad; p[i * 3 + 2] = z }
        worm(p, th, th1, seg)
    }

    /** Anneau autour de y. */
    fun ring(x: Float, y: Float, z: Float, rad: Float, th: Float, thy: Float = th, n: Int = 20, m0: Int = 8) {
        val a = seg(n, 8); val c = seg(m0, 5); val base = nv
        for (i in 0..a) { val t = i * TWO_PI / a
            for (j in 0..c) { val s = j * TWO_PI / c; val co = cos(s); val si = sin(s)
                vtx(x + cos(t) * (rad + th * co), y + thy * si, z + sin(t) * (rad + th * co), cos(t) * co / th, si / thy, sin(t) * co / th) } }
        quads(base, a + 1, c + 1)
    }

    /** Découpe épaisse, dans le plan xy autour de l'origine : contour [p] (x, y…, vu du centre), demi-épaisseur [hz], bord adouci [bev]. */
    fun cut(p: FloatArray, hz: Float, bev: Float = hz * 0.5f, crease: Float = 0.75f) {
        val n = p.size / 2; val nx = FloatArray(n); val ny = FloatArray(n)          // normales des arêtes i -> i+1
        var area = 0f
        for (i in 0 until n) { val j = (i + 1) % n; area += p[2 * i] * p[2 * j + 1] - p[2 * j] * p[2 * i + 1] }
        val sg = if (area > 0f) 1f else -1f
        var size = 0f
        for (i in 0 until n) {
            val j = (i + 1) % n; val dx = p[2 * j] - p[2 * i]; val dy = p[2 * j + 1] - p[2 * i + 1]; val l = 1f / sqrt(dx * dx + dy * dy).coerceAtLeast(1e-9f)
            nx[i] = dy * l * sg; ny[i] = -dx * l * sg; size = max(size, sqrt(p[2 * i] * p[2 * i] + p[2 * i + 1] * p[2 * i + 1]))
        }
        val k = 1f - bev / size
        for (s in intArrayOf(1, -1)) {
            val cen = vtx(0f, 0f, s * hz, 0f, 0f, s.toFloat()); val base = nv
            for (i in 0..n) { val t = i % n; vtx(p[2 * t] * k, p[2 * t + 1] * k, s * hz, 0f, 0f, s.toFloat()) }
            for (i in 0 until n) tri(cen, base + i, base + i + 1)
        }
        for (i in 0 until n) {
            val j = (i + 1) % n; val prev = (i + n - 1) % n; val base = nv
            val sa = nx[prev] * nx[i] + ny[prev] * ny[i] > crease; val sb = nx[j] * nx[i] + ny[j] * ny[i] > crease
            val ax = if (sa) nx[prev] + nx[i] else nx[i]; val ay = if (sa) ny[prev] + ny[i] else ny[i]
            val bx = if (sb) nx[j] + nx[i] else nx[i]; val by = if (sb) ny[j] + ny[i] else ny[i]
            for (row in 0..3) {
                val z = if (row == 0) hz else if (row == 1) hz - bev else if (row == 2) -hz + bev else -hz; val f = if (row == 0 || row == 3) k else 1f
                val nz = if (row == 0) 1.2f else if (row == 1) 0.35f else if (row == 2) -0.35f else -1.2f
                vtx(p[2 * i] * f, p[2 * i + 1] * f, z, ax, ay, nz); vtx(p[2 * j] * f, p[2 * j + 1] * f, z, bx, by, nz)
            }
            quads(base, 4, 2)
        }
    }
    /** Contours tout prêts, rayon 1. */
    fun starPath(tips: Int = 5, inner: Float = 0.52f) = FloatArray(tips * 4).also { for (i in 0 until tips * 2) { val a = PI_F / 2f + i * PI_F / tips; val k = if (i % 2 == 0) 1f else inner; it[2 * i] = cos(a) * k; it[2 * i + 1] = sin(a) * k } }
    fun heartPath(n: Int = 22) = FloatArray(n * 2).also { for (i in 0 until n) { val t = i * TWO_PI / n; val s = sin(t); it[2 * i] = s * s * s; it[2 * i + 1] = (13f * cos(t) - 5f * cos(2 * t) - 2f * cos(3 * t) - cos(4 * t)) / 16f + 0.1f } }
    fun discPath(n: Int = 18, rx: Float = 1f, ry: Float = rx) = FloatArray(n * 2).also { for (i in 0 until n) { val t = i * TWO_PI / n; it[2 * i] = cos(t) * rx; it[2 * i + 1] = sin(t) * ry } }

    /** Toit à deux pentes : largeur [hx], hauteur [h], profondeur [hz], posé en [y] ; faîte le long de z. */
    fun gable(y: Float, hx: Float, h: Float, hz: Float, bev: Float = 0.12f) { push(); move(0f, y + h / 3f, 0f); cut(floatArrayOf(-hx, -h / 3f, hx, -h / 3f, 0f, h * 2f / 3f), hz, bev); pop() }

    // ------------------------------------------------------------------ fonte
    /**
     * Version à peu de triangles, pour ce qui est petit à l'écran et pour les ombres : les morceaux plus petits que [cut] fois
     * l'objet disparaissent, les morceaux tout simples ou en fil (pieds, tiges) restent, le reste fond sur une grille de
     * [cells] cases (les points d'une même case se rejoignent ; couleurs et arêtes franches restent séparées).
     */
    fun melt(cells: Int, cut: Float): Clay {
        if (nv == 0) return this
        val root = IntArray(nv) { it }
        fun find(a: Int): Int { var i = a; while (root[i] != i) { root[i] = root[root[i]]; i = root[i] }; return i }
        // (les coutures d'une même forme ont les mêmes points : on les recolle d'abord)
        val same = HashMap<Long, Int>(nv * 2); val lo = floatArrayOf(1e9f, 1e9f, 1e9f); val hi = floatArrayOf(-1e9f, -1e9f, -1e9f)
        for (i in 0 until nv) for (k in 0..2) { lo[k] = min(lo[k], v[i * V + k]); hi[k] = max(hi[k], v[i * V + k]) }
        val big = max(hi[0] - lo[0], max(hi[1] - lo[1], hi[2] - lo[2])); val cell = big / cells
        fun key(i: Int, step: Float): Long { var h = 0L; for (k in 0..2) h = h * 2097152L + ((v[i * V + k] - lo[k]) / step + 0.5f).toLong(); return h }
        for (i in 0 until nv) { val o = same.putIfAbsent(key(i, big * 1e-4f), i); if (o != null) root[find(i)] = find(o) }
        fun at(i: Int) = ix[i].toInt() and 0xFFFF
        for (t in 0 until ni step 3) { val a = find(at(t)); root[find(at(t + 1))] = a; root[find(at(t + 2))] = a }
        val bl = FloatArray(nv * 3) { 1e9f }; val bh = FloatArray(nv * 3) { -1e9f }; val tris = IntArray(nv)
        for (i in 0 until nv) { val c = find(i); for (k in 0..2) { bl[c * 3 + k] = min(bl[c * 3 + k], v[i * V + k]); bh[c * 3 + k] = max(bh[c * 3 + k], v[i * V + k]) } }
        for (t in 0 until ni step 3) tris[find(at(t))]++
        val mode = IntArray(nv); val e = FloatArray(3)                                  // 0 oublié, 1 gardé, 2 fondu
        for (c in 0 until nv) if (tris[c] > 0) { for (k in 0..2) e[k] = bh[c * 3 + k] - bl[c * 3 + k]; e.sort(); mode[c] = if (e[2] < cut * big) 0 else if (tris[c] <= 24 || (e[1] < 2.2f * cell && e[2] > 2.5f * e[1])) 1 else 2 }
        val out = Clay(q); val where = HashMap<Long, FloatArray>(); val merged = HashMap<Long, Int>(); val to = IntArray(nv) { -1 }; val cellOf = ArrayList<Long>(); val sum = ArrayList<FloatArray>()
        for (i in 0 until nv) {
            val m0 = mode[find(i)]; if (m0 == 0) continue; val o = i * V
            if (m0 == 1) { to[i] = sum.size; sum.add(v.copyOfRange(o, o + V)); cellOf.add(-1L); continue }
            val g = key(i, cell); where.getOrPut(g) { FloatArray(4) }.let { w -> for (k in 0..2) w[k] += v[o + k]; w[3] += 1f }
            var ax = 3; for (k in 4..5) if (abs(v[o + k]) > abs(v[o + ax])) ax = k
            var mat = (ax - 3) * 2 + (if (v[o + ax] > 0f) 1 else 0); for (k in 6..8) mat = mat * 6 + (v[o + k] * 5f + 0.5f).toInt(); mat = mat * 2 + (if (v[o + 11] > 0f) 1 else 0)
            val n = merged.getOrPut(g * 4001L + mat) { sum.add(FloatArray(V)); cellOf.add(g); sum.size - 1 }
            val s = sum[n]; for (k in 0 until V) s[k] += v[o + k]; s[9] += 1f - v[o + 9]; s[0] += 1f - v[o]; to[i] = n                       // (case 0 : combien de points)
        }
        out.v = FloatArray(max(1, sum.size) * V); out.nv = sum.size
        for (n in sum.indices) {
            val s = sum[n]; val o = n * V; System.arraycopy(s, 0, out.v, o, V); if (cellOf[n] < 0L) continue
            val k0 = 1f / s[0]; val w = where[cellOf[n]]!!; for (k in 0..2) out.v[o + k] = w[k] / w[3]
            val l = 1f / sqrt(s[3] * s[3] + s[4] * s[4] + s[5] * s[5]).coerceAtLeast(1e-6f); for (k in 3..5) out.v[o + k] = s[k] * l
            for (k in 6..12) out.v[o + k] = s[k] * k0; out.v[o + 9] = 1f; out.v[o + 11] = if (s[11] > 0f) s[11] * k0 else 0f
        }
        val seen = HashSet<Long>()
        for (t in 0 until ni step 3) {
            val a = to[at(t)]; val b = to[at(t + 1)]; val c = to[at(t + 2)]; if (a < 0 || b < 0 || c < 0 || a == b || b == c || a == c) continue
            if (cellOf[a] >= 0L && (cellOf[a] == cellOf[b] || cellOf[b] == cellOf[c] || cellOf[a] == cellOf[c])) continue
            val x = min(a, min(b, c)); val z = max(a, max(b, c)); if (seen.add((x.toLong() * 65536L + (a + b + c - x - z)) * 65536L + z)) out.tri(a, b, c)
        }
        return out
    }

    // ------------------------------------------------------------------ cuisson
    /** Assombrit doucement le pied de l'objet (il touche le sol, ou la boule). */
    fun bake(): BallMesh {
        val lo = floatArrayOf(1e9f, 1e9f, 1e9f); val hi = floatArrayOf(-1e9f, -1e9f, -1e9f)
        for (i in 0 until nv) for (k in 0..2) { val t = v[i * V + k]; if (t < lo[k]) lo[k] = t; if (t > hi[k]) hi[k] = t }
        val foot = max(1e-4f, min(hi[1] - lo[1], max(hi[0] - lo[0], hi[2] - lo[2])) * 0.34f)
        val d = ByteBuffer.allocateDirect(nv * BallMesh.STRIDE).order(ByteOrder.nativeOrder())
        fun s8(f: Float) = (f.coerceIn(-1f, 1f) * 127f).toInt().toByte()
        fun u8(f: Float) = (f.coerceIn(0f, 1f) * 255f + 0.5f).toInt().toByte()
        for (i in 0 until nv) {
            val o = i * V
            for (k in 0..2) d.putFloat(v[o + k])
            for (k in 3..5) d.put(s8(v[o + k]))
            d.put(s8(v[o + 10]))
            val t = ((v[o + 1] - lo[1]) / foot).coerceIn(0f, 1f); val under = if (v[o + 4] < 0f) 1f + 0.35f * v[o + 4] else 1f
            for (k in 6..8) d.put(u8(v[o + k]))
            d.put(u8(v[o + 9] * (0.62f + 0.38f * t * (2f - t)) * under))
            val e = v[o + 11]; val gl = if (e >= 1f) (e.toInt() - 1) / 255f else 0f; val ti = if (e - e.toInt() > 0.25f) 1f else 0f
            d.put(u8(ti)); d.put(u8(gl)); d.put(u8(v[o + 12])); d.put(0)
        }
        d.position(0)
        val sb = ByteBuffer.allocateDirect(ni * 2).order(ByteOrder.nativeOrder()).asShortBuffer(); sb.put(ix, 0, ni).position(0)
        return BallMesh(d, sb, nv, ni, lo, hi)
    }
}
