package com.goodbrainrot.app.ui.broom

import com.goodbrainrot.app.ui.toybox.Nets
import com.goodbrainrot.app.ui.toybox.Sculpt
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// « Balai volant » — l'atelier : de quoi raboter, tourner, plier et modeler tout le décor. Du calcul pur, hors du fil OpenGL.
//
// Un sommet (32 octets) : position, normale et souplesse, trame de la matière (u, v), couleur et ombre des creux, puis matière,
// part de teinte, lumière propre et brillance. Les formes fondues viennent de la pâte à modeler de l'atelier de jouets.
// ===========================================================================

internal const val PIF = Math.PI.toFloat()
internal fun sn(a: Float) = sin(a)
internal fun cs(a: Float) = cos(a)
internal fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
internal fun step01(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3f - 2f * t) }
/** Hasard reproductible, entre 0 et 1. */
internal fun rnd(i: Int, s: Int): Float { var h = i * 374761393 + s * 668265263; h = (h xor (h ushr 13)) * 1274126177; h = h xor (h ushr 16); return (h and 0xFFFFF) / 1048576f }

/** Matières : une couche de la trame chacune (voir [BroomTextures]). */
internal object Tex { const val WOOD = 0; const val STONE = 1; const val CLOTH = 2; const val PAPER = 3; const val PLASTER = 4; const val BARK = 5; const val MOSS = 6; const val BLOCKS = 7; const val SKIN = 8; const val COUNT = 9
    /** Vapeur : pas une trame, une façon de prendre la lumière (voir les shaders). */
    const val VAPOR = 9 }

internal class BMesh(val v: ByteBuffer, val ix: ByteBuffer, val nv: Int, val ni: Int, val lo: FloatArray, val hi: FloatArray) {
    /** Rayon qui contient tout, autour de l'origine. */
    val reach = sqrt(max(lo[0] * lo[0], hi[0] * hi[0]) + max(lo[1] * lo[1], hi[1] * hi[1]) + max(lo[2] * lo[2], hi[2] * hi[2]))
    companion object { const val STRIDE = 32 }
}

internal class Loom(private val q: Float = 1f) {
    private var f = FloatArray(V * 1024); private var c = IntArray(1024 * 2); var n = 0; private set
    private var ix = IntArray(6144); var ni = 0; private set

    // ------------------------------------------------------------------ matière courante
    private var rgb = 0xFFFFFF; private var tex = Tex.PLASTER; private var per = 1f; private var tint = 0f; private var glow = 0f; private var gloss = 0.2f
    /** Souplesse des prochains sommets (0..1) : ce que le vent ou un battement peut en faire bouger. */
    var flex: ((Float, Float, Float) -> Float)? = null
    /** Ombre des creux posée à la main, d'après la position dans le repère courant. */
    var shade: ((Float, Float, Float) -> Float)? = null
    /** Couleur retouchée d'après la position (dégradé, usure). */
    var dye: ((Float, Float, Float, Int) -> Int)? = null
    var ao = 1f
    /** Normales tournées vers le dehors d'une boule (centre dans le monde du modèle, part) : un feuillage prend la lumière d'un bloc, en douceur. */
    var globe: FloatArray? = null
    /** Modèle de près (vrai), ou version allégée pour le lointain. */
    val fine get() = q > 0.7f
    /** Échange les deux sens de la trame (des rangs de pierres autour d'une colonne). */
    var swap = false
    private var u0 = 0f; private var v0 = 0f; private var made = 0

    /** [size] : taille d'un carreau de trame, en mètres du jeu. [tint] : part de la teinte de l'exemplaire. */
    fun ink(rgb: Int, tex: Int = Tex.PLASTER, size: Float = 1f, gloss: Float = 0.2f, glow: Float = 0f, tint: Float = 0f): Loom { this.rgb = rgb; this.tex = tex; per = 1f / size; this.gloss = gloss; this.glow = glow; this.tint = tint; return this }

    // ------------------------------------------------------------------ repère courant
    private var m = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f); private val stack = ArrayDeque<FloatArray>()
    fun <T> at(x: Float, y: Float, z: Float, ax: Float = 0f, ay: Float = 0f, az: Float = 0f, sx: Float = 1f, sy: Float = sx, sz: Float = sx, go: Loom.() -> T): Loom {
        stack.addLast(m.copyOf()); move(x, y, z); if (ay != 0f) spin(1, ay); if (ax != 0f) spin(0, ax); if (az != 0f) spin(2, az); if (sx != 1f || sy != 1f || sz != 1f) for (i in 0..2) { m[i] *= sx; m[3 + i] *= sy; m[6 + i] *= sz }
        go(); m = stack.removeLast(); return this
    }
    private fun move(x: Float, y: Float, z: Float) { for (i in 0..2) m[9 + i] += m[i] * x + m[3 + i] * y + m[6 + i] * z }
    private fun spin(ax: Int, deg: Float) { val a = deg * PIF / 180f; val co = cos(a); val si = sin(a); val i = ((ax + 1) % 3) * 3; val j = ((ax + 2) % 3) * 3; for (k in 0..2) { val p = m[i + k]; val r = m[j + k]; m[i + k] = p * co + r * si; m[j + k] = r * co - p * si } }

    private fun fresh() { made++; u0 = rnd(made, 5) ; v0 = rnd(made, 9) }
    fun v(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, w: Float, a: Float = 1f, col: Int = -1): Int {
        if ((n + 1) * V > f.size) f = f.copyOf(f.size * 2); if ((n + 1) * 2 > c.size) c = c.copyOf(c.size * 2); val o = n * V
        for (i in 0..2) f[o + i] = m[i] * x + m[3 + i] * y + m[6 + i] * z + m[9 + i]
        // normale : cofacteurs, pour rester juste même étirée
        for (i in 0..2) { val j = (i + 1) % 3; val k = (i + 2) % 3; f[o + 3 + i] = nx * (m[3 + j] * m[6 + k] - m[3 + k] * m[6 + j]) + ny * (m[6 + j] * m[k] - m[6 + k] * m[j]) + nz * (m[j] * m[3 + k] - m[k] * m[3 + j]) }
        val l = max(1e-9f, sqrt(f[o + 3] * f[o + 3] + f[o + 4] * f[o + 4] + f[o + 5] * f[o + 5])); for (i in 3..5) f[o + i] /= l
        globe?.let { g -> val x1 = f[o] - g[0]; val y1 = f[o + 1] - g[1]; val z1 = f[o + 2] - g[2]; val k = g[3] / max(1e-6f, sqrt(x1 * x1 + y1 * y1 + z1 * z1)); val a1 = f[o + 3] * (1f - g[3]) + x1 * k; val b1 = f[o + 4] * (1f - g[3]) + y1 * k; val c1 = f[o + 5] * (1f - g[3]) + z1 * k; val m1 = max(1e-6f, sqrt(a1 * a1 + b1 * b1 + c1 * c1)); f[o + 3] = a1 / m1; f[o + 4] = b1 / m1; f[o + 5] = c1 / m1 }
        f[o + 6] = (if (swap) w else u) * per + u0; f[o + 7] = (if (swap) u else w) * per + v0; f[o + 8] = (a * ao * (shade?.invoke(x, y, z) ?: 1f)).coerceIn(0f, 1f); f[o + 9] = (flex?.invoke(x, y, z) ?: 0f).coerceIn(0f, 1f); f[o + 10] = gloss; f[o + 11] = glow; f[o + 12] = tint
        val k = if (col >= 0) col else rgb; c[n * 2] = dye?.invoke(x, y, z, k) ?: k; c[n * 2 + 1] = tex; return n++
    }
    fun tri(a: Int, b: Int, d: Int) { if (ni + 3 > ix.size) ix = ix.copyOf(ix.size * 2); ix[ni++] = a; ix[ni++] = b; ix[ni++] = d }
    fun quad(a: Int, b: Int, d: Int, e: Int) { tri(a, b, d); tri(a, d, e) }

    // ------------------------------------------------------------------ formes
    /** Bloc aux arêtes adoucies : centre, demi-tailles. Le fil de la matière suit le plus grand côté ([along] pour en décider). */
    fun box(cx: Float, cy: Float, cz: Float, hx: Float, hy: Float, hz: Float, bev: Float = 0.03f, along: Int = -1): Loom {
        fresh(); if (!fine) return block(cx, cy, cz, hx, hy, hz, along); val h = floatArrayOf(hx, hy, hz); val long = if (along >= 0) along else if (hx >= hy && hx >= hz) 0 else if (hy >= hz) 1 else 2; val b = min(bev, min(hx, min(hy, hz)) * 0.9f); val p = FloatArray(3); val q = FloatArray(3); val g = Array(3) { Array(2) { IntArray(4) } }
        for (a in 0..2) for (e in 0..1) { val sg = if (e == 0) -1f else 1f; val i = (a + 1) % 3; val j = (a + 2) % 3; val ua = if (a != long) long else (a + 1) % 3; val va = 3 - a - ua
            for (k in 0..3) { val si = if (k == 0 || k == 3) -1f else 1f; val sj = if (k < 2) -1f else 1f; p[a] = sg * h[a]; p[i] = si * (h[i] - b); p[j] = sj * (h[j] - b); q.fill(0f); q[a] = sg; g[a][e][k] = v(cx + p[0], cy + p[1], cz + p[2], q[0], q[1], q[2], p[ua], p[va] + a * 0.37f) }
            val r = g[a][e]; if (e == 1) quad(r[0], r[1], r[2], r[3]) else quad(r[0], r[3], r[2], r[1]) }
        fun corner(a: Int, sa: Int, i: Int, si: Int, sj: Int): Int = if ((a + 1) % 3 == i) g[a][sa][if (si == 0) (if (sj == 0) 0 else 3) else (if (sj == 0) 1 else 2)] else g[a][sa][if (sj == 0) (if (si == 0) 0 else 3) else (if (si == 0) 1 else 2)]
        for (a in 0..2) { val i = (a + 1) % 3; val j = (a + 2) % 3; for (sa in 0..1) for (si in 0..1) { val p0 = corner(a, sa, i, si, 0); val p1 = corner(a, sa, i, si, 1); val q0 = corner(i, si, j, 0, sa); val q1 = corner(i, si, j, 1, sa); if (sa == si) quad(p0, q0, q1, p1) else quad(p0, p1, q1, q0) } }
        for (sx in 0..1) for (sy in 0..1) for (sz in 0..1) { val a = corner(0, sx, 1, sy, sz); val b1 = corner(1, sy, 2, sz, sx); val d = corner(2, sz, 0, sx, sy); if ((sx + sy + sz) % 2 == 1) tri(a, b1, d) else tri(a, d, b1) }
        return this
    }

    /** Le même bloc, à arêtes vives. */
    private fun block(cx: Float, cy: Float, cz: Float, hx: Float, hy: Float, hz: Float, along: Int): Loom {
        val h = floatArrayOf(hx, hy, hz); val long = if (along >= 0) along else if (hx >= hy && hx >= hz) 0 else if (hy >= hz) 1 else 2; val p = FloatArray(3); val q = FloatArray(3)
        for (a in 0..2) for (e in 0..1) { val sg = if (e == 0) -1f else 1f; val i = (a + 1) % 3; val j = (a + 2) % 3; val ua = if (a != long) long else (a + 1) % 3; val va = 3 - a - ua; val b = n; for (k in 0..3) { p[a] = sg * h[a]; p[i] = (if (k == 0 || k == 3) -1f else 1f) * h[i]; p[j] = (if (k < 2) -1f else 1f) * h[j]; q.fill(0f); q[a] = sg; v(cx + p[0], cy + p[1], cz + p[2], q[0], q[1], q[2], p[ua], p[va] + a * 0.37f) }; if (e == 1) quad(b, b + 1, b + 2, b + 3) else quad(b, b + 3, b + 2, b + 1) }
        return this
    }

    /** Tour de potier autour de y : (rayon, hauteur) de bas en haut ; un point répété fait une arête vive. [arc] : part du tour, [wob] : irrégularité. */
    fun lathe(seg: Int, vararg rh: Float, arc: Float = 1f, wob: Float = 0f): Loom {
        fresh(); val sg = max(5, (seg * q).toInt()); val k = rh.size / 2; var from = 0; var run = 0f; val sd = made
        for (e in 1..k) if (e == k || (rh[e * 2] == rh[e * 2 - 2] && rh[e * 2 + 1] == rh[e * 2 - 1])) {
            val to = e - 1; val base = n; var big = 0.05f; for (i in from..to) big = max(big, rh[i * 2])
            for (i in from..to) {
                val a = max(from, i - 1); val b = min(to, i + 1); val dr = rh[b * 2] - rh[a * 2]; val dh = rh[b * 2 + 1] - rh[a * 2 + 1]; val l = max(1e-6f, hypot(dr, dh)); val r = rh[i * 2]; val h = rh[i * 2 + 1]; if (i > from) run += hypot(r - rh[i * 2 - 2], h - rh[i * 2 - 1])
                for (s in 0..sg) { val t = 2f * PIF * arc * s / sg; val ss = sn(t); val cc = cs(t); val w = if (wob == 0f) 1f else 1f + wob * (0.6f * sn(3f * t + sd + h * 1.7f) + 0.4f * sn(5f * t + sd * 2f - h * 2.3f)); v(r * ss * w, h, r * cc * w, dh / l * ss, -dr / l, dh / l * cc, run, t * big) }
            }
            for (i in 0 until to - from) for (s in 0 until sg) { val a = base + i * (sg + 1) + s; quad(a, a + 1, a + sg + 2, a + sg + 1) }
            from = e
        }
        return this
    }

    /** Boudin le long de points (x, y, z) ; [r] : rayon d'après la part du chemin parcourue. */
    fun tube(p: FloatArray, seg: Int = 8, cap: Boolean = true, flat: Float = 1f, r: (Float) -> Float): Loom {
        fresh(); val k = p.size / 3; val sg = max(4, (seg * q).toInt()); var ux = 0f; var uy = 0f; var uz = 1f; var prev = -1; var len = 0f; var last = 0; val t3 = FloatArray(3); val r0 = max(0.02f, r(0.3f))
        for (i in 0 until k) {
            val a = max(0, i - 1) * 3; val b = min(k - 1, i + 1) * 3; for (j in 0..2) t3[j] = p[b + j] - p[a + j]; val l = max(1e-6f, sqrt(t3[0] * t3[0] + t3[1] * t3[1] + t3[2] * t3[2])); for (j in 0..2) t3[j] /= l
            if (i == 0 && abs(t3[2]) > 0.8f) { uy = 1f; uz = 0f }; val d = ux * t3[0] + uy * t3[1] + uz * t3[2]; ux -= d * t3[0]; uy -= d * t3[1]; uz -= d * t3[2]; val w = max(1e-6f, sqrt(ux * ux + uy * uy + uz * uz)); ux /= w; uy /= w; uz /= w
            val sx = t3[1] * uz - t3[2] * uy; val sy = t3[2] * ux - t3[0] * uz; val sz = t3[0] * uy - t3[1] * ux; if (i > 0) len += dist(p, i, i - 1); val rr = r(i / (k - 1f)); val first = n; last = first
            val sl = (r(min(1f, (i + 0.5f) / (k - 1f))) - r(max(0f, (i - 0.5f) / (k - 1f)))) / max(1e-4f, dist(p, min(k - 1, i + 1), max(0, i - 1)) * 0.5f)
            for (s in 0..sg) { val t = 2f * PIF * s / sg; val cc = cs(t); val ss = sn(t) * flat; val nx = ux * cc + sx * ss; val ny = uy * cc + sy * ss; val nz = uz * cc + sz * ss; val mx = ux * cc * flat + sx * sn(t); val my = uy * cc * flat + sy * sn(t); val mz = uz * cc * flat + sz * sn(t)
                v(p[i * 3] + nx * rr, p[i * 3 + 1] + ny * rr, p[i * 3 + 2] + nz * rr, mx - t3[0] * sl, my - t3[1] * sl, mz - t3[2] * sl, len, t * r0) }
            if (prev >= 0) for (s in 0 until sg) quad(prev + s, prev + s + 1, first + s + 1, first + s); prev = first
        }
        if (cap) for (e in 0..1) { val i = if (e == 0) 0 else k - 1; val j = if (e == 0) 1 else k - 2; val l = max(1e-6f, dist(p, i, j)); val nx = (p[i * 3] - p[j * 3]) / l; val ny = (p[i * 3 + 1] - p[j * 3 + 1]) / l; val nz = (p[i * 3 + 2] - p[j * 3 + 2]) / l; val rr = r(if (e == 0) 0f else 1f); if (rr < 0.004f) continue
            val o = v(p[i * 3] + nx * rr * 0.45f, p[i * 3 + 1] + ny * rr * 0.45f, p[i * 3 + 2] + nz * rr * 0.45f, nx, ny, nz, 0f, 0f); val b = if (e == 0) last - (k - 1) * (sg + 1) else last; for (s in 0 until sg) if (e == 0) tri(o, b + s + 1, b + s) else tri(o, b + s, b + s + 1) }
        return this
    }
    private fun dist(p: FloatArray, i: Int, j: Int): Float { val a = p[i * 3] - p[j * 3]; val b = p[i * 3 + 1] - p[j * 3 + 1]; val d = p[i * 3 + 2] - p[j * 3 + 2]; return sqrt(a * a + b * b + d * d) }

    /** Nappe : une surface donnée par ses points ; normales calculées. [size] : longueurs de la nappe, pour la trame. */
    fun sheet(nu0: Int, nv0: Int, lu: Float, lv: Float, flip: Boolean = false, both: Boolean = false, p: (Float, Float, FloatArray) -> Unit): Loom {
        fresh(); val nu = if (nu0 > 7) (nu0 * q).toInt() else nu0; val nv = if (nv0 > 7) (nv0 * q).toInt() else nv0; val a = FloatArray(3); val b = FloatArray(3); val d = FloatArray(3); val o = FloatArray(3); val e = 0.004f
        for (side in 0..(if (both) 1 else 0)) { val base = n; val fl = flip != (side == 1); val g = if (fl) -1f else 1f
            for (j in 0..nv) for (i in 0..nu) { val u = i / nu.toFloat(); val w = j / nv.toFloat(); p(u, w, o); val eu = if (u + e > 1f) -e else e; val ew = if (w + e > 1f) -e else e; p(u + eu, w, a); p(u, w + ew, b)
                for (k in 0..2) { a[k] = (a[k] - o[k]) / eu; b[k] = (b[k] - o[k]) / ew }; for (k in 0..2) { val s = (k + 1) % 3; val t = (k + 2) % 3; d[k] = (a[s] * b[t] - a[t] * b[s]) * g }; v(o[0], o[1], o[2], d[0], d[1], d[2], u * lu, w * lv) }
            for (j in 0 until nv) for (i in 0 until nu) { val k = base + j * (nu + 1) + i; if (fl) quad(k, k + nu + 1, k + nu + 2, k + 1) else quad(k, k + 1, k + nu + 2, k + nu + 1) } }
        return this
    }

    /** Découpe épaisse d'un contour convexe ou étoilé autour de (0, 0), dans le plan xy ; [bev] : arêtes adoucies. */
    fun cutout(p: FloatArray, hz: Float, bev: Float = 0.02f): Loom {
        fresh(); val k = p.size / 2
        fun nrm(i: Int): Pair<Float, Float> { val a = (i + k - 1) % k; val b = (i + 1) % k; val dx = p[b * 2] - p[a * 2]; val dy = p[b * 2 + 1] - p[a * 2 + 1]; val l = max(1e-6f, hypot(dx, dy)); return dy / l to -dx / l }
        for (s in 0..1) { val g = if (s == 0) 1f else -1f; val o = v(0f, 0f, g * hz, 0f, 0f, g, 0f, 0f); val b = n; for (i in 0..k) { val j = i % k; val (nx, ny) = nrm(j); v(p[j * 2] - nx * bev, p[j * 2 + 1] - ny * bev, g * hz, 0f, 0f, g, p[j * 2], p[j * 2 + 1]) }; for (i in 0 until k) if (s == 0) tri(o, b + i, b + i + 1) else tri(o, b + i + 1, b + i) }
        val b = n; var run = 0f; for (i in 0..k) { val j = i % k; val (nx, ny) = nrm(j); if (i > 0) run += hypot(p[j * 2] - p[(i - 1) * 2], p[j * 2 + 1] - p[(i - 1) * 2 + 1])
            v(p[j * 2] - nx * bev, p[j * 2 + 1] - ny * bev, hz, nx * 0.4f, ny * 0.4f, 0.9f, run, 0f); v(p[j * 2], p[j * 2 + 1], hz - bev, nx, ny, 0.25f, run, bev); v(p[j * 2], p[j * 2 + 1], -hz + bev, nx, ny, -0.25f, run, hz * 2f); v(p[j * 2] - nx * bev, p[j * 2 + 1] - ny * bev, -hz, nx * 0.4f, ny * 0.4f, -0.9f, run, hz * 2f + bev) }
        for (i in 0 until k) for (s in 0..2) { val a = b + i * 4 + s; quad(a, a + 1, a + 5, a + 4) }
        return this
    }

    /** Une sculpture fondue (voir [Sculpt]) : ses couleurs et son ombre des creux, sur la matière courante. */
    fun skin(s: Sculpt, h: Float, reach: Float = 0.16f, open: Float = 0f, paint: ((Float, Float, Float, FloatArray) -> Unit)? = null): Loom {
        fresh(); val r = Nets.mesh(s, s.lo, s.hi, h / q, reach); val o = FloatArray(16); val b = n; val kg = gloss; val kl = glow; val kt = tex
        for (i in 0 until r.n) { val x = r.pos[i * 3]; val y = r.pos[i * 3 + 1]; val z = r.pos[i * 3 + 2]; s.skin(x, y, z, o, r.near[i]); paint?.invoke(x, y, z, o); gloss = o[3]; glow = o[4]; tex = if (o[6] > 0.38f) Tex.SKIN else if (o[6] > 0.28f) Tex.PAPER else kt; val nx = r.nrm[i * 3]; val ny = r.nrm[i * 3 + 1]; val nz = r.nrm[i * 3 + 2]
            v(x, y, z, nx, ny, nz, x + z * 0.71f, y + z * 0.71f, r.ao[i] + (1f - r.ao[i]) * open, (ub(o[0]) shl 16) or (ub(o[1]) shl 8) or ub(o[2])) }
        gloss = kg; glow = kl; tex = kt; for (i in 0 until r.ix.size / 3) tri(b + r.ix[i * 3], b + r.ix[i * 3 + 1], b + r.ix[i * 3 + 2]); return this
    }
    private fun ub(a: Float) = (a.coerceIn(0f, 1f) * 255f + 0.5f).toInt()

    fun build(): BMesh {
        val b = ByteBuffer.allocateDirect(max(1, n) * BMesh.STRIDE).order(ByteOrder.nativeOrder()); val lo = floatArrayOf(9e9f, 9e9f, 9e9f); val hi = floatArrayOf(-9e9f, -9e9f, -9e9f)
        fun s8(a: Float) = (a.coerceIn(-1f, 1f) * 127f).toInt().toByte()
        for (i in 0 until n) { val o = i * V; for (k in 0..2) { b.putFloat(f[o + k]); lo[k] = min(lo[k], f[o + k]); hi[k] = max(hi[k], f[o + k]) }; b.put(s8(f[o + 3])).put(s8(f[o + 4])).put(s8(f[o + 5])).put(s8(f[o + 9])); b.putFloat(f[o + 6]).putFloat(f[o + 7])
            val k = c[i * 2]; b.put((k shr 16).toByte()).put((k shr 8).toByte()).put(k.toByte()).put(ub(f[o + 8]).toByte()); b.put(c[i * 2 + 1].toByte()).put(ub(f[o + 12]).toByte()).put(ub(f[o + 11]).toByte()).put(ub(f[o + 10]).toByte()) }
        val d = ByteBuffer.allocateDirect(max(1, ni) * 4).order(ByteOrder.nativeOrder()); d.asIntBuffer().put(ix, 0, ni); b.position(0); return BMesh(b, d, n, ni, lo, hi)
    }

    companion object {
        private const val V = 13
        /** Courbe douce qui passe par des points (x, y, z), en [k] pas. */
        fun curve(k: Int, vararg p: Float): FloatArray {
            val m = p.size / 3; val o = FloatArray((k + 1) * 3)
            for (i in 0..k) { val t = i / k.toFloat() * (m - 1); val j = min(m - 2, floor(t).toInt()); val u = t - j; for (c in 0..2) { val a = p[max(0, j - 1) * 3 + c]; val b = p[j * 3 + c]; val d = p[(j + 1) * 3 + c]; val e = p[min(m - 1, j + 2) * 3 + c]; o[i * 3 + c] = 0.5f * (2f * b + (d - a) * u + (2f * a - 5f * b + 4f * d - e) * u * u + (3f * b - a - 3f * d + e) * u * u * u) } }
            return o
        }
        fun mix(a: Int, b: Int, t: Float): Int { val k = t.coerceIn(0f, 1f); var o = 0; for (s in intArrayOf(16, 8, 0)) { val p = (a shr s) and 255; val r = (b shr s) and 255; o = o or ((p + (r - p) * k).toInt().coerceIn(0, 255) shl s) }; return o }
        fun mul(a: Int, k: Float): Int { var o = 0; for (s in intArrayOf(16, 8, 0)) o = o or ((((a shr s) and 255) * k).toInt().coerceIn(0, 255) shl s); return o }
    }
}
