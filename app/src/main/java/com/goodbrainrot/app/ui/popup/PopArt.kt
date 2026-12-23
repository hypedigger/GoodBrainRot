package com.goodbrainrot.app.ui.popup

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// Le livre animé — papier découpé : contours lissés, triangulation, épaisseur, bords arrondis, volumes en papier.
// Tout est calculé une fois, hors du fil de rendu.
//
// Sommet : position(3) normale(3) matière(2 : lumière propre, vernis) couleur(3) + occlusion(1).
// ===========================================================================

internal const val PV = 12

/** Maillage prêt à envoyer au GPU. */
internal class Mesh(val v: FloatArray, val ix: ShortArray) { @JvmField var vao = 0; @JvmField var gen = -1 }

/** Contours fermés, dans le sens inverse des aiguilles d'une montre : x0, y0, x1, y1… */
internal object Cut {
    /** Courbe fermée lisse passant par [p] ([n] points par segment). */
    fun smooth(p: FloatArray, n: Int = 5): FloatArray {
        val m = p.size / 2; val out = FloatArray(m * n * 2); var o = 0
        for (i in 0 until m) {
            val a = (i + m - 1) % m; val c = (i + 1) % m; val d = (i + 2) % m
            for (k in 0 until n) {
                val t = k / n.toFloat(); val t2 = t * t; val t3 = t2 * t
                for (q in 0..1) out[o++] = 0.5f * (2f * p[i * 2 + q] + (p[c * 2 + q] - p[a * 2 + q]) * t +
                    (2f * p[a * 2 + q] - 5f * p[i * 2 + q] + 4f * p[c * 2 + q] - p[d * 2 + q]) * t2 +
                    (3f * p[i * 2 + q] - p[a * 2 + q] - 3f * p[c * 2 + q] + p[d * 2 + q]) * t3)
            }
        }
        return ccw(out)
    }
    fun curve(vararg p: Float) = smooth(p)
    fun poly(vararg p: Float) = ccw(p)

    fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float, n: Int = 32): FloatArray =
        FloatArray(n * 2) { i -> val a = (i / 2) * 2f * PI.toFloat() / n; if (i % 2 == 0) cx + rx * cos(a) else cy + ry * sin(a) }

    fun roundRect(x0: Float, y0: Float, x1: Float, y1: Float, r0: Float, n: Int = 5): FloatArray {
        val r = min(r0, min(x1 - x0, y1 - y0) / 2f); val out = ArrayList<Float>()
        val cx = floatArrayOf(x1 - r, x0 + r, x0 + r, x1 - r); val cy = floatArrayOf(y1 - r, y1 - r, y0 + r, y0 + r)
        for (q in 0..3) for (k in 0..n) { val a = (q + k / n.toFloat()) * PI.toFloat() / 2f; out.add(cx[q] + r * cos(a)); out.add(cy[q] + r * sin(a)) }
        return out.toFloatArray()
    }
    /** Porte : droite en bas, ronde en haut. */
    fun arch(x0: Float, y0: Float, x1: Float, y1: Float, n: Int = 12): FloatArray {
        val r = (x1 - x0) / 2f; val h = min(r * 1.15f, y1 - y0); val out = ArrayList<Float>()
        out.add(x0); out.add(y0); out.add(x1); out.add(y0)
        for (k in 0..n) { val a = k * PI.toFloat() / n; out.add((x0 + x1) / 2f + r * cos(a)); out.add(y1 - h + h * sin(a)) }
        return out.toFloatArray()
    }
    fun star(cx: Float, cy: Float, r: Float, points: Int = 5, inner: Float = 0.5f, rot: Float = 0f): FloatArray {
        val c = FloatArray(points * 4)
        for (i in 0 until points * 2) {
            val a = PI.toFloat() / 2f + rot + i * PI.toFloat() / points; val q = if (i % 2 == 0) r else r * inner
            c[i * 2] = cx + q * cos(a); c[i * 2 + 1] = cy + q * sin(a)
        }
        return round(c, 0.24f)
    }
    /** Arrondit les coins d'un polygone : [k] = part de chaque côté mangée par l'arrondi. */
    fun round(p0: FloatArray, k: Float, n: Int = 4): FloatArray {
        val p = ccw(p0); val m = p.size / 2; val out = ArrayList<Float>()
        for (i in 0 until m) {
            val a = (i + m - 1) % m; val c = (i + 1) % m
            val x = p[i * 2]; val y = p[i * 2 + 1]
            val ax = lerp(x, p[a * 2], k); val ay = lerp(y, p[a * 2 + 1], k); val bx = lerp(x, p[c * 2], k); val by = lerp(y, p[c * 2 + 1], k)
            for (q in 0..n) { val t = q / n.toFloat(); val u = 1f - t
                out.add(u * u * ax + 2f * u * t * x + t * t * bx); out.add(u * u * ay + 2f * u * t * y + t * t * by) }
        }
        return out.toFloatArray()
    }
    /** Nuage : fond plat, [bumps] bosses. */
    fun cloud(cx: Float, cy: Float, w: Float, h: Float, bumps: Int = 4, seed: Int = 1): FloatArray {
        val out = ArrayList<Float>(); val rnd = java.util.Random(seed * 77L + 5)
        // des arcs posés le long d'une demi-ellipse, de droite à gauche, puis un dessous à peine bombé
        val a0 = 0.02f; val step = (PI.toFloat() - 2 * a0) / bumps
        for (b in 0 until bumps) {
            val x0 = cos(a0 + b * step) * w; val y0 = sin(a0 + b * step) * h; val x1 = cos(a0 + (b + 1) * step) * w; val y1 = sin(a0 + (b + 1) * step) * h
            val mx = (x0 + x1) / 2f; val my = (y0 + y1) / 2f; val ux = (x1 - x0) / 2f; val uy = (y1 - y0) / 2f
            val fat = 0.95f + rnd.nextFloat() * 0.35f
            for (k in 0 until 8) { val t = PI.toFloat() * (1f - k / 8f); val c = cos(t); val s = sin(t) * fat
                out.add(cx + mx + ux * c + uy * s); out.add(cy + my + uy * c - ux * s) }
        }
        out.add(cx - w); out.add(cy); out.add(cx - w * 0.75f); out.add(cy - h * 0.24f); out.add(cx); out.add(cy - h * 0.30f); out.add(cx + w * 0.75f); out.add(cy - h * 0.24f)
        return ccw(out.toFloatArray())
    }
    /** Bande de sol : bord supérieur donné par [top], de [x0] à [x1], fond à [y0]. */
    fun ground(x0: Float, x1: Float, y0: Float, n: Int = 40, top: (Float) -> Float): FloatArray {
        val out = FloatArray((n + 3) * 2); out[0] = x0; out[1] = y0; out[2] = x1; out[3] = y0
        for (i in 0..n) { val x = lerp(x1, x0, i / n.toFloat()); out[4 + i * 2] = x; out[5 + i * 2] = max(y0 + 0.002f, top(x)) }
        return out
    }
    /** Trait épais aux bouts ronds le long de [p]. */
    fun stroke(p: FloatArray, w0: Float, w1: Float = w0): FloatArray {
        val m = p.size / 2; val l = ArrayList<Float>(); val r = ArrayList<Float>()
        fun dir(i: Int): FloatArray { val a = max(0, i - 1); val b = min(m - 1, i + 1); val dx = p[b * 2] - p[a * 2]; val dy = p[b * 2 + 1] - p[a * 2 + 1]
            val d = sqrt(dx * dx + dy * dy).coerceAtLeast(1e-6f); return floatArrayOf(dx / d, dy / d) }
        for (i in 0 until m) { val d = dir(i); val w = lerp(w0, w1, i / (m - 1f)) / 2f
            r.add(p[i * 2] + d[1] * w); r.add(p[i * 2 + 1] - d[0] * w); l.add(p[i * 2] - d[1] * w); l.add(p[i * 2 + 1] + d[0] * w) }
        val out = ArrayList<Float>(r)
        fun cap(i: Int, s: Float, w: Float) { val d = dir(i); val a0 = kotlin.math.atan2(d[1], d[0]) + (if (s > 0f) 0f else PI.toFloat())
            for (k in 1..5) { val a = a0 - PI.toFloat() / 2f + k * PI.toFloat() / 6f; out.add(p[i * 2] + cos(a) * w); out.add(p[i * 2 + 1] + sin(a) * w) } }
        cap(m - 1, 1f, w1 / 2f)
        for (i in m - 1 downTo 0) { out.add(l[i * 2]); out.add(l[i * 2 + 1]) }
        cap(0, -1f, w0 / 2f)
        return out.toFloatArray()
    }
    /** Points d'une courbe ouverte lisse, pour [stroke]. */
    fun line(vararg p: Float): FloatArray {
        val m = p.size / 2; val n = 6; val out = ArrayList<Float>()
        for (i in 0 until m - 1) for (k in 0 until n + (if (i == m - 2) 1 else 0)) {
            val t = k / n.toFloat(); val a = max(0, i - 1); val c = i + 1; val d = min(m - 1, i + 2)
            for (q in 0..1) out.add(0.5f * (2f * p[i * 2 + q] + (p[c * 2 + q] - p[a * 2 + q]) * t + (2f * p[a * 2 + q] - 5f * p[i * 2 + q] + 4f * p[c * 2 + q] - p[d * 2 + q]) * t * t +
                (3f * p[i * 2 + q] - p[a * 2 + q] - 3f * p[c * 2 + q] + p[d * 2 + q]) * t * t * t))
        }
        return out.toFloatArray()
    }
    fun move(p: FloatArray, dx: Float, dy: Float, s: Float = 1f) = FloatArray(p.size) { if (it % 2 == 0) p[it] * s + dx else p[it] * s + dy }
    fun mirror(p: FloatArray): FloatArray = ccw(FloatArray(p.size) { if (it % 2 == 0) -p[it] else p[it] })

    fun area(p: FloatArray): Float { var s = 0f; val m = p.size / 2; for (i in 0 until m) { val j = (i + 1) % m; s += p[i * 2] * p[j * 2 + 1] - p[j * 2] * p[i * 2 + 1] }; return s / 2f }
    fun ccw(p: FloatArray): FloatArray = if (area(p) >= 0f) p else { val m = p.size / 2; FloatArray(p.size) { val i = m - 1 - it / 2; p[i * 2 + it % 2] } }

    /** Triangles d'un polygone simple (coupe d'oreilles) : indices des sommets, trois par trois. */
    fun triangles(p: FloatArray): IntArray {
        val m = p.size / 2; if (m < 3) return IntArray(0)
        val next = IntArray(m) { (it + 1) % m }; val prev = IntArray(m) { (it + m - 1) % m }
        val out = IntArray((m - 2) * 3); var o = 0
        fun cross(a: Int, b: Int, c: Int) = (p[b * 2] - p[a * 2]) * (p[c * 2 + 1] - p[a * 2 + 1]) - (p[b * 2 + 1] - p[a * 2 + 1]) * (p[c * 2] - p[a * 2])
        var left = m; var i = 0; var tries = 0
        while (left > 3) {
            val a = prev[i]; val c = next[i]
            var ear = cross(a, i, c) > 1e-10f || tries > left        // (coincé sur un contour dégénéré : on coupe quand même)
            if (ear && tries <= left) {
                var q = next[c]
                while (q != a) {
                    if (cross(a, i, q) >= 0f && cross(i, c, q) >= 0f && cross(c, a, q) >= 0f &&
                        !(p[q * 2] == p[a * 2] && p[q * 2 + 1] == p[a * 2 + 1]) && !(p[q * 2] == p[c * 2] && p[q * 2 + 1] == p[c * 2 + 1])) { ear = false; break }
                    q = next[q]
                }
            }
            if (ear) { out[o++] = a; out[o++] = i; out[o++] = c; next[a] = c; prev[c] = a; left--; tries = 0; i = c } else { i = c; tries++ }
        }
        out[o++] = prev[i]; out[o++] = i; out[o] = next[i]
        return out
    }
}

/** Le bâtisseur : chaque appel ajoute une pièce de papier, dans le repère courant ([at]). */
internal class Art {
    private var v = FloatArray(PV * 512); private var ix = ShortArray(2048); private var nv = 0; private var ni = 0
    private var m = FloatArray(16).also { M4.identity(it) }
    /** Lumière propre (fenêtres, lanternes) et vernis des pièces suivantes. */
    var glow = 0f; var gloss = 0.12f
    /** Occlusion des pièces suivantes. */
    var ao = 1f
    val empty get() = ni == 0
    val vertices get() = nv

    fun build() = Mesh(v.copyOf(nv * PV), ix.copyOf(ni))

    /** Dessine [b] dans un repère déplacé, tourné (degrés), agrandi. */
    inline fun at(x: Float, y: Float, z: Float = 0f, rx: Float = 0f, ry: Float = 0f, rz: Float = 0f, s: Float = 1f, sx: Float = s, b: Art.() -> Unit) {
        val old = push(x, y, z, rx, ry, rz, sx, s); b(); pop(old)
    }
    fun push(x: Float, y: Float, z: Float, rx: Float, ry: Float, rz: Float, sx: Float, s: Float): FloatArray {
        val old = m; val l = FloatArray(16); M4.trs(l, x, y, z, rx, ry, rz, sx, s, s); m = FloatArray(16); M4.mul(m, old, l); return old
    }
    fun pop(old: FloatArray) { m = old }
    inline fun lit(k: Float, b: Art.() -> Unit) { val o = glow; glow = k; b(); glow = o }
    inline fun shiny(k: Float, b: Art.() -> Unit) { val o = gloss; gloss = k; b(); gloss = o }

    private fun vtx(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, c: Int, k: Float = 1f, a: Float = 1f): Int {
        if ((nv + 1) * PV > v.size) v = v.copyOf(v.size * 2)
        check(nv < 32760) { "too many vertices in one paper piece" }
        val o = nv * PV
        v[o] = m[0] * x + m[4] * y + m[8] * z + m[12]; v[o + 1] = m[1] * x + m[5] * y + m[9] * z + m[13]; v[o + 2] = m[2] * x + m[6] * y + m[10] * z + m[14]
        // (échelles différentes en x : la normale se divise au lieu de se multiplier)
        val sx = m[0] * m[0] + m[1] * m[1] + m[2] * m[2]; val sy = m[4] * m[4] + m[5] * m[5] + m[6] * m[6]; val sz = m[8] * m[8] + m[9] * m[9] + m[10] * m[10]
        val ax = nx / sx; val ay = ny / sy; val az = nz / sz
        var wx = m[0] * ax + m[4] * ay + m[8] * az; var wy = m[1] * ax + m[5] * ay + m[9] * az; var wz = m[2] * ax + m[6] * ay + m[10] * az
        val l = sqrt(wx * wx + wy * wy + wz * wz).coerceAtLeast(1e-9f); wx /= l; wy /= l; wz /= l
        v[o + 3] = wx; v[o + 4] = wy; v[o + 5] = wz; v[o + 6] = glow; v[o + 7] = gloss
        v[o + 8] = ((c shr 16) and 255) / 255f * k; v[o + 9] = ((c shr 8) and 255) / 255f * k; v[o + 10] = (c and 255) / 255f * k; v[o + 11] = ao * a
        return nv++
    }
    private fun tri(a: Int, b: Int, c: Int) {
        if (ni + 3 > ix.size) ix = ix.copyOf(ix.size * 2)
        ix[ni++] = a.toShort(); ix[ni++] = b.toShort(); ix[ni++] = c.toShort()
    }
    private fun quad(a: Int, b: Int, c: Int, d: Int) { tri(a, b, c); tri(a, c, d) }

    /**
     * Pièce découpée dans du papier de [th] d'épaisseur, posée à la profondeur [z] : face avant au bord adouci, tranche claire,
     * dos si [back]. Dégradé de [c] (en bas) à [top] (en haut).
     */
    fun cut(p0: FloatArray, z: Float, c: Int, top: Int = c, th: Float = 0.012f, back: Boolean = false, bevel: Float = 0.0045f, rim: Int = tint(c, 0xFFFFFF, 0.42f)) {
        val p = Cut.ccw(p0); val n = p.size / 2
        var y0 = 1e9f; var y1 = -1e9f
        for (i in 0 until n) { y0 = min(y0, p[i * 2 + 1]); y1 = max(y1, p[i * 2 + 1]) }
        val h = (y1 - y0).coerceAtLeast(1e-5f)
        fun col(y: Float) = if (c == top) c else tint(c, top, smooth(0f, 1f, (y - y0) / h))
        val nx = FloatArray(n); val ny = FloatArray(n)
        for (i in 0 until n) {
            val a = (i + n - 1) % n; val b = (i + 1) % n
            var ax = p[i * 2 + 1] - p[a * 2 + 1]; var ay = p[a * 2] - p[i * 2]; val al = sqrt(ax * ax + ay * ay).coerceAtLeast(1e-7f); ax /= al; ay /= al
            var bx = p[b * 2 + 1] - p[i * 2 + 1]; var by = p[i * 2] - p[b * 2]; val bl = sqrt(bx * bx + by * by).coerceAtLeast(1e-7f); bx /= bl; by /= bl
            var sx = ax + bx; var sy = ay + by; val sl = sqrt(sx * sx + sy * sy)
            if (sl < 0.2f) { sx = bx; sy = by } else { sx /= sl; sy /= sl }
            nx[i] = sx; ny[i] = sy
        }
        val zf = z + th; val inner = IntArray(n)
        val b = min(bevel, th * 0.8f)
        for (i in 0 until n) { val x = p[i * 2] - nx[i] * b; val y = p[i * 2 + 1] - ny[i] * b; inner[i] = vtx(x, y, zf, 0f, 0f, 1f, col(y)) }
        for (t in Cut.triangles(p).toList().chunked(3)) tri(inner[t[0]], inner[t[1]], inner[t[2]])
        val i1 = IntArray(n); val i2 = IntArray(n); val i3 = IntArray(n); val i4 = IntArray(n)
        for (i in 0 until n) {
            val x = p[i * 2]; val y = p[i * 2 + 1]; val cc = col(y)
            i1[i] = vtx(x - nx[i] * b, y - ny[i] * b, zf, nx[i] * 0.25f, ny[i] * 0.25f, 1f, cc)
            i2[i] = vtx(x, y, zf - b, nx[i], ny[i], 0.45f, tint(cc, rim, 0.5f))
            i3[i] = vtx(x, y, zf - b, nx[i], ny[i], 0f, rim)
            i4[i] = vtx(x, y, z, nx[i], ny[i], 0f, rim, 0.92f, 0.8f)
        }
        for (i in 0 until n) { val j = (i + 1) % n; quad(i1[i], i2[i], i2[j], i1[j]); quad(i3[i], i4[i], i4[j], i3[j]) }
        if (back) {
            val w = tint(c, 0xF6EFE2, 0.72f)
            val bi = IntArray(n) { vtx(p[it * 2], p[it * 2 + 1], z, 0f, 0f, -1f, w) }
            for (t in Cut.triangles(p).toList().chunked(3)) tri(bi[t[2]], bi[t[1]], bi[t[0]])
        }
    }

    /** Pièce bombée (papier embouti) : contour étoilé autour de ([cx], [cy]), relief [h]. */
    fun puff(p0: FloatArray, cx: Float, cy: Float, z: Float, h: Float, c: Int, top: Int = c) {
        val p = Cut.ccw(p0); val n = p.size / 2
        var y0 = 1e9f; var y1 = -1e9f; var r = 0f
        for (i in 0 until n) { y0 = min(y0, p[i * 2 + 1]); y1 = max(y1, p[i * 2 + 1]); r += sqrt((p[i * 2] - cx) * (p[i * 2] - cx) + (p[i * 2 + 1] - cy) * (p[i * 2 + 1] - cy)) / n }
        val rows = RINGS.size; val id = Array(rows) { IntArray(n) }
        for (q in 0 until rows) {
            val k = RINGS[q]; val up = sqrt(max(0f, 1f - k * k))
            for (i in 0 until n) {
                val dx = p[i * 2] - cx; val dy = p[i * 2 + 1] - cy; val dl = sqrt(dx * dx + dy * dy).coerceAtLeast(1e-6f)
                val y = cy + dy * k
                // normale d'une calotte d'ellipsoïde
                val hx = dx / dl * k / r; val hy = dy / dl * k / r; val hz = (up + 0.02f) / h
                id[q][i] = vtx(cx + dx * k, y, z + h * up, hx, hy, hz, if (c == top) c else tint(c, top, smooth(0f, 1f, (y - y0) / (y1 - y0))), 1f, if (q == 0) 0.82f else 1f)
            }
        }
        for (q in 0 until rows - 1) for (i in 0 until n) { val j = (i + 1) % n; quad(id[q][i], id[q][j], id[q + 1][j], id[q + 1][i]) }
        val mid = vtx(cx, cy, z + h, 0f, 0f, 1f, if (c == top) c else tint(c, top, smooth(0f, 1f, (cy - y0) / (y1 - y0))))
        for (i in 0 until n) tri(id[rows - 1][i], id[rows - 1][(i + 1) % n], mid)
    }
    fun dome(cx: Float, cy: Float, rx: Float, ry: Float, z: Float, h: Float, c: Int, top: Int = c, n: Int = 28) = puff(Cut.ellipse(cx, cy, rx, ry, n), cx, cy, z, h, c, top)

    // ------------------------------------------------------------------ volumes en papier plié
    /** Prisme ou cône à [n] pans, axe vertical en ([cx], [cz]) ; facettes nettes, ou lisse si [soft]. */
    fun prism(cx: Float, cz: Float, r0: Float, r1: Float, y0: Float, y1: Float, n: Int, c: Int, top: Int = c, rot: Float = 0.5f, soft: Boolean = false, cap: Boolean = true) {
        val sl = (r0 - r1) / (y1 - y0)
        for (i in 0 until n) {
            val a = (i + rot) * 2f * PIF / n; val b = (i + 1 + rot) * 2f * PIF / n; val f = (a + b) / 2f
            fun q(ang: Float, r: Float, y: Float, na: Float, cc: Int, ka: Float) = vtx(cx + sin(ang) * r, y, cz + cos(ang) * r, sin(na), sl, cos(na), cc, 1f, ka)
            val na = if (soft) a else f; val nb = if (soft) b else f
            quad(q(a, r0, y0, na, c, 0.8f), q(b, r0, y0, nb, c, 0.8f), q(b, r1, y1, nb, top, 1f), q(a, r1, y1, na, top, 1f))
        }
        if (cap && r1 > 0.001f) { val o = vtx(cx, y1, cz, 0f, 1f, 0f, top); val e = IntArray(n) { val a = (it + rot) * 2f * PIF / n; vtx(cx + sin(a) * r1, y1, cz + cos(a) * r1, 0f, 1f, 0f, top) }
            for (i in 0 until n) tri(o, e[i], e[(i + 1) % n]) }
    }
    fun box(x0: Float, x1: Float, y0: Float, y1: Float, z0: Float, z1: Float, c: Int, top: Int = c) {
        fun f(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, px: Float, py: Float, pz: Float, qx: Float, qy: Float, qz: Float, nx: Float, ny: Float, nz: Float) {
            fun k(y: Float) = if (y > (y0 + y1) / 2f) top else c
            fun o(y: Float) = if (y > (y0 + y1) / 2f) 1f else 0.82f
            quad(vtx(ax, ay, az, nx, ny, nz, k(ay), 1f, o(ay)), vtx(bx, by, bz, nx, ny, nz, k(by), 1f, o(by)), vtx(px, py, pz, nx, ny, nz, k(py), 1f, o(py)), vtx(qx, qy, qz, nx, ny, nz, k(qy), 1f, o(qy)))
        }
        f(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0f, 0f, 1f); f(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0f, 0f, -1f)
        f(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1f, 0f, 0f); f(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1f, 0f, 0f)
        f(x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0f, 1f, 0f); f(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0f, -1f, 0f)
    }
    /** Toit à deux pans, faîtage le long de x, qui déborde de [over]. */
    fun roof(x0: Float, x1: Float, y0: Float, y1: Float, z0: Float, z1: Float, over: Float, c: Int, top: Int = c, th: Float = 0.014f) {
        val zm = (z0 + z1) / 2f; val k = (y1 - y0) / (z1 - zm)
        fun pane(s: Float) {
            val ze = zm + s * (z1 - zm + over); val ye = y0 - over * k; val a = x0 - over; val b = x1 + over
            val l = sqrt(1f + k * k); val ny = 1f / l; val nz = s * k / l
            fun p(x: Float, y: Float, z: Float, up: Float, cc: Int) = vtx(x, y + ny * up, z + nz * up, 0f, ny, nz, cc)
            val q = intArrayOf(p(a, ye, ze, th, c), p(b, ye, ze, th, c), p(b, y1, zm, th, top), p(a, y1, zm, th, top))
            if (s > 0) quad(q[0], q[1], q[2], q[3]) else quad(q[1], q[0], q[3], q[2])
            val e = tint(c, 0xFFFFFF, 0.4f)
            // rebord du toit et rives
            val g = intArrayOf(vtx(a, ye, ze, 0f, -0.3f, s, e), vtx(b, ye, ze, 0f, -0.3f, s, e), vtx(b, ye + ny * th, ze + nz * th, 0f, -0.3f, s, e), vtx(a, ye + ny * th, ze + nz * th, 0f, -0.3f, s, e))
            if (s > 0) quad(g[0], g[1], g[2], g[3]) else quad(g[1], g[0], g[3], g[2])
            for (sx in intArrayOf(-1, 1)) { val x = if (sx < 0) a else b; val nxx = sx.toFloat()
                val r = intArrayOf(vtx(x, ye, ze, nxx, 0f, 0f, e), vtx(x, y1, zm, nxx, 0f, 0f, e), vtx(x, y1 + ny * th, zm + nz * th, nxx, 0f, 0f, e), vtx(x, ye + ny * th, ze + nz * th, nxx, 0f, 0f, e))
                quad(r[0], r[1], r[2], r[3]); quad(r[3], r[2], r[1], r[0]) }
        }
        pane(1f); pane(-1f)
    }
    /** Boule (papier de soie) ; [bump] : lobes. */
    fun ball(cx: Float, cy: Float, cz: Float, rx: Float, ry: Float, rz: Float, c: Int, top: Int = c, lat: Int = 10, lon: Int = 18, bump: Float = 0f, lobes: Int = 9) {
        val id = Array(lat + 1) { IntArray(lon + 1) }
        for (i in 0..lat) { val a = PIF * i / lat; val y = -cos(a); val r = sin(a)
            for (j in 0..lon) { val b = 2f * PIF * j / lon; val k = 1f + bump * (cos(b * lobes) * 0.5f - 0.5f) * r
                val x = sin(b) * r * k; val z = cos(b) * r * k
                id[i][j] = vtx(cx + x * rx, cy + y * ry * (1f + bump * 0.3f), cz + z * rz, x / rx, y / ry, z / rz, tint(c, top, smooth(-0.7f, 0.9f, y)), 1f, 0.72f + 0.28f * smooth(-1f, 0.2f, y)) } }
        for (i in 0 until lat) for (j in 0 until lon) quad(id[i][j], id[i][j + 1], id[i + 1][j + 1], id[i + 1][j])
    }
    /** Tuyau le long de points x, y, z. */
    fun tube(p: FloatArray, r0: Float, r1: Float, c: Int, n: Int = 7, top: Int = c) {
        val m = p.size / 3; var prev = IntArray(0)
        for (i in 0 until m) {
            val a = max(0, i - 1) * 3; val b = min(m - 1, i + 1) * 3
            var dx = p[b] - p[a]; var dy = p[b + 1] - p[a + 1]; var dz = p[b + 2] - p[a + 2]; val l = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-6f); dx /= l; dy /= l; dz /= l
            var ux = if (abs(dy) < 0.9f) 0f else 1f; val uy0 = if (abs(dy) < 0.9f) 1f else 0f
            var sx = dy * 0f - dz * uy0; var sy = dz * ux - dx * 0f; var sz = dx * uy0 - dy * ux; val sl = sqrt(sx * sx + sy * sy + sz * sz).coerceAtLeast(1e-6f); sx /= sl; sy /= sl; sz /= sl
            ux = sy * dz - sz * dy; val uy = sz * dx - sx * dz; val uz = sx * dy - sy * dx
            val r = lerp(r0, r1, i / (m - 1f)); val cc = tint(c, top, i / (m - 1f))
            val ring = IntArray(n) { val q = it * 2f * PIF / n; val cs = cos(q); val sn = sin(q); val nx = sx * cs + ux * sn; val ny = sy * cs + uy * sn; val nz = sz * cs + uz * sn
                vtx(p[i * 3] + nx * r, p[i * 3 + 1] + ny * r, p[i * 3 + 2] + nz * r, nx, ny, nz, cc) }
            if (i > 0) for (q in 0 until n) { val w = (q + 1) % n; quad(prev[q], ring[q], ring[w], prev[w]); }
            prev = ring
        }
    }

    companion object {
        private val RINGS = floatArrayOf(1f, 0.96f, 0.86f, 0.68f, 0.42f)
        /** Mélange de deux couleurs 0xRRGGBB. */
        fun tint(a: Int, b: Int, t: Float): Int {
            fun ch(s: Int) = (lerp(((a shr s) and 255).toFloat(), ((b shr s) and 255).toFloat(), t) + 0.5f).toInt().coerceIn(0, 255) shl s
            return ch(16) or ch(8) or ch(0)
        }
    }
}
