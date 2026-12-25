package com.goodbrainrot.app.ui.lab

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Le volcan en plâtre peint : une seule formule pour sa peau, pour la mousse qui y coule et pour ce qu'on y pose. */
internal object Cone {
    const val X = 0f; const val Z = -0.35f; const val R = 1.42f; const val TOP = 1.52f; const val HOLE = 0.27f; const val FLOOR = 0.98f; const val BOARD = 0.13f; const val BOARD_R = 1.86f
    fun wide(a: Float) = R * (1f + 0.055f * fbm(cs(a) * 1.6f + 7f, sn(a) * 1.6f, 2, 3) + 0.022f * sn(a * 7f + 1f))
    /** Bord du cratère, un peu ébréché. */
    fun rim(a: Float) = TOP - 0.03f + 0.055f * fbm(cs(a) * 1.7f + 3f, sn(a) * 1.7f + 9f, 2, 5) - 0.05f * ss(0.80f, 1f, cs(a - 0.35f))
    /** Hauteur de la peau au-dessus de l'établi, à (x, z) du milieu du volcan. */
    fun height(x: Float, z: Float): Float {
        val r = hypot(x, z); val a = kotlin.math.atan2(x, z); val w = wide(a); val top = rim(a)
        val board = if (r < BOARD_R - 0.03f) BOARD else 0f; return max(board, skin(x, z))
    }
    /** La peau seule : elle continue sous la planche au lieu de s'y arrêter. */
    fun skin(x: Float, z: Float): Float {
        val r = hypot(x, z); val a = kotlin.math.atan2(x, z); val w = wide(a); val top = rim(a); if (r < HOLE) { val k = ss(HOLE * 0.66f, HOLE * 1.06f, r); return mixf(FLOOR, top - 0.012f, k) }
        val r1 = HOLE + 0.045f; if (r < r1) return top - 0.012f + 0.012f * ss(HOLE, r1, r) ; if (r >= w) return BOARD - (r - w) * 0.8f
        val t = (r - r1) / (w - r1); val p = Math.pow((1f - t).toDouble(), 1.42).toFloat() * (1f - 0.5f * t * ss(0.06f, 0f, t))
        // des ravines descendent du sommet, des bosses entre elles
        val g = 0.5f + 0.5f * sn(a * 9f + 2.2f * fbm(a * 1.3f, r * 1.7f, 2, 11) + r * 1.1f); val mid = ss(0.02f, 0.30f, t) * (1f - ss(0.82f, 1f, t))
        return BOARD + (top - BOARD) * p + mid * (-0.12f * g * g + 0.07f * fbm(x * 2.3f, z * 2.3f, 4, 21) + 0.020f * fbm(x * 9f, z * 9f, 3, 31))
    }
}

/**
 * La mousse : une couche épaisse qui glisse sur l'établi, le volcan et la face avant du plateau. Une case ne donne à sa voisine
 * que ce que la pente et l'épaisseur permettent (en dessous d'un seuil, la mousse tient debout) ; un bord n'avance sur le bois
 * sec que s'il est assez épais. Elle retombe avec le temps et laisse une trace mouillée. Calcul pur.
 *
 * Quadrillage : x vers la droite ; s vers l'enfant le long du plateau, puis vers le bas une fois passé [edge].
 */
internal class Foam(val nx: Int, val nz: Int, val dx: Float, val x0: Float, val z0: Float, val edge: Float, private val crater: Boolean = true, base: (x: Float, z: Float) -> Float) {
    private val n = nx * nz; val h = FloatArray(n); val wet = FloatArray(n); private val b = FloatArray(n); private val cr = FloatArray(n); private val cg = FloatArray(n); private val cb = FloatArray(n); private val age = FloatArray(n); private val vx = FloatArray(n); private val vz = FloatArray(n); private val dh = FloatArray(n); private val dry = FloatArray(n); private val show = FloatArray(n); private val born = FloatArray(n); private var clock = 0f
    val outH: FloatBuffer = buf(n * 16).asFloatBuffer(); val outB: FloatBuffer = buf(n * 16).asFloatBuffer(); val outC: ByteBuffer = buf(n * 4); val outV: ByteBuffer = buf(n * 4)
    var rev = 0; private set; var baseRev = 0; private set
    /** Tient-elle bien ? 0 : ça pétille et retombe ; 1 : mousse épaisse de liquide vaisselle. */
    var body = 1f
    /** Le cratère a fini de cracher : ce qui y reste redescend. */
    var sink = false
    /** Ce qui est tombé du bord depuis la dernière lecture, et où. */
    var fell = 0f; var fellX = 0f
    private var i0 = nx; private var i1 = -1; private var j0 = nz; private var j1 = -1
    private fun buf(k: Int) = ByteBuffer.allocateDirect(k).order(ByteOrder.nativeOrder())
    init { ground(base) }
    /** Relief sous la mousse. */
    fun ground(base: (Float, Float) -> Float) {
        for (j in 0 until nz) for (i in 0 until nx) { val s = z0 + (j + 0.5f) * dx; b[j * nx + i] = if (s <= edge) base(x0 + (i + 0.5f) * dx, s) else -(s - edge); dry[j * nx + i] = (1f + 2.2f * fbm(i * 0.13f, j * 0.13f, 3, 41)).coerceIn(0.35f, 1.9f) }
        for (j in 0 until nz) for (i in 0 until nx) { val c = j * nx + i; val s = z0 + (j + 0.5f) * dx; val f = ss(edge - 0.05f, edge + 0.05f, s); val y = if (s <= edge) b[c] else 0f
            val gx = (b[j * nx + min(nx - 1, i + 1)] - b[j * nx + max(0, i - 1)]) / (2 * dx); val ja = max(0, j - 1); val jb = min(nz - 1, j + 1); val gz = if (z0 + (jb + 0.5f) * dx > edge) 0f else (b[jb * nx + i] - b[ja * nx + i]) / (2 * dx)
            var ax = -gx; var ay = 1f; var az = -gz; val l = 1f / sqrt(ax * ax + ay * ay + az * az); ax *= l; ay *= l; az *= l; ay = mixf(ay, 0f, f); az = mixf(az, 1f, f); val top = 1f - ss(Cone.HOLE * 1.0f, Cone.HOLE * 1.5f, hypot(x0 + (i + 0.5f) * dx - Cone.X, s - Cone.Z)); if (crater) { ax = mixf(ax, 0f, top); ay = mixf(ay, 1f, top); az = mixf(az, 0f, top) }; val o = c * 4; outB.put(o, ax); outB.put(o + 1, ay); outB.put(o + 2, az); outB.put(o + 3, y) }
        round(5); round(5); baseRev++; rev++
    }
    /** Adoucit les directions : dans un creux, une couche épaisse se replierait sur elle-même. */
    private fun round(r: Int) {
        val t = FloatArray(n * 3); for (dir in 0..1) { for (j in 0 until nz) for (i in 0 until nx) { val c = j * nx + i; var x = 0f; var y = 0f; var z = 0f; for (q in -r..r) { val o = (if (dir == 0) j * nx + (i + q).coerceIn(0, nx - 1) else (j + q).coerceIn(0, nz - 1) * nx + i) * 4; x += outB.get(o); y += outB.get(o + 1); z += outB.get(o + 2) }; val l = 1f / sqrt(x * x + y * y + z * z); t[c * 3] = x * l; t[c * 3 + 1] = y * l; t[c * 3 + 2] = z * l }; for (c in 0 until n) for (k in 0..2) outB.put(c * 4 + k, t[c * 3 + k]) }
    }
    fun clear() { clock = 0f; h.fill(0f); wet.fill(0f); vx.fill(0f); vz.fill(0f); age.fill(0f); i0 = nx; i1 = -1; j0 = nz; j1 = -1; fell = 0f; rev++ }
    val volume: Float get() { var s = 0f; for (v in h) s += v; return s * dx * dx }
    /** Largeur couverte, pour savoir jusqu'où elle est allée. */
    fun covered(): Int { var c = 0; for (v in h) if (v > 0.02f) c++; return c }
    fun at(x: Float, z: Float): Float { val i = ((x - x0) / dx).toInt(); val j = ((z - z0) / dx).toInt(); return if (i < 0 || j < 0 || i >= nx || j >= nz) 0f else h[j * nx + i] }
    fun ground(x: Float, z: Float): Float { val i = ((x - x0) / dx).toInt(); val j = ((z - z0) / dx).toInt(); return if (i < 0 || j < 0 || i >= nx || j >= nz) 0f else b[j * nx + i] }

    /** Verse [vol] (dm³) en rond autour de (x, z). La mousse ne monte pas plus haut que [top] : au-delà, elle déborde plus large. */
    fun add(x: Float, z: Float, r0: Float, vol: Float, rgb: Int, top: Float = 99f) {
        val q0 = ((rgb shr 16) and 255) / 255f; val q1 = ((rgb shr 8) and 255) / 255f; val q2 = (rgb and 255) / 255f; var left = vol; var r = r0; var turn = 0
        while (left > 1e-7f && turn++ < 7) {
            val a = max(0, ((x - r - x0) / dx).toInt()); val c = min(nx - 1, ((x + r - x0) / dx).toInt()); val d = max(0, ((z - r - z0) / dx).toInt()); val e = min(nz - 1, ((z + r - z0) / dx).toInt()); var w = 0f
            for (j in d..e) for (i in a..c) w += bell(i, j, x, z, r); if (w <= 0f) return; val k = left / (w * dx * dx); var put = 0f
            for (j in d..e) for (i in a..c) { val g = bell(i, j, x, z, r); if (g <= 0f) continue; val o = j * nx + i; val room = top - 0.55f * (1f - bell(i, j, x, z, 0.62f)) - b[o] - h[o]; val p = if (turn == 7) k * g else min(k * g, max(0f, room)); if (p <= 0f) continue; put += p; pour(o, p, q0, q1, q2, 0f, clock) }
            left -= put * dx * dx; r *= 1.22f; i0 = min(i0, a); i1 = max(i1, c); j0 = min(j0, d); j1 = max(j1, e)
        }
        rev++
    }
    private fun bell(i: Int, j: Int, x: Float, z: Float, r: Float): Float { val p = x0 + (i + 0.5f) * dx - x; val q = z0 + (j + 0.5f) * dx - z; return max(0f, 1f - (p * p + q * q) / (r * r)) }
    private fun pour(c: Int, p: Float, r: Float, g: Float, bl: Float, a: Float, t: Float) { val o = h[c]; val s = o + p; val k = p / s; if (o < 1e-6f) { cr[c] = r; cg[c] = g; cb[c] = bl; age[c] = a; born[c] = t } else { born[c] += (t - born[c]) * k; cr[c] += (r - cr[c]) * k; cg[c] += (g - cg[c]) * k; cb[c] += (bl - cb[c]) * k; age[c] += (a - age[c]) * k }; h[c] = s }

    fun step(dt: Float) { clock += dt; if (i1 < i0) return; val k = max(1, kotlin.math.ceil(dt / 0.0085f).toInt()).coerceAtMost(6); for (q in 0 until k) sub(dt / k); rev++ }
    private fun sub(dt: Float) {
        i0 = max(0, i0 - 1); i1 = min(nx - 1, i1 + 1); j0 = max(0, j0 - 1); j1 = min(nz - 1, j1 + 1); val yield = mixf(0.0006f, 0.0085f, body); val lip = mixf(0.006f, 0.072f, body); val mob = mixf(16f, 8.5f, body); val vm = 2.4f; val cap = 0.22f; val ease = min(1f, dt * 9f)
        for (dir in 0..1) { // d'abord en largeur, puis en profondeur ; la pente entière compte, pour que la mousse s'étale en rond
            val st = if (dir == 0) 1 else nx; val cw = if (dir == 0) nx else 1; val ie = if (dir == 0) i1 - 1 else i1; val je = if (dir == 0) j1 else j1 - 1; val v = if (dir == 0) vx else vz
            for (j in j0..je) { var c = j * nx + i0; for (i in i0..ie) {
                val d = c + st; val p = h[c]; val q = h[d]; if (p < 1e-5f && q < 1e-5f) { v[c] = 0f; c++; continue }
                val e = b[c] + p - b[d] - q; val from = if (e > 0) c else d; val to = if (e > 0) d else c; val u = h[from]; val ax = abs(e) / dx; val k0 = max(0, c - cw); val k1 = min(n - 1, c + cw); val k2 = max(0, d - cw); val k3 = min(n - 1, d + cw); val cr1 = (b[k1] + h[k1] - b[k0] - h[k0] + b[k3] + h[k3] - b[k2] - h[k2]) / (4f * dx); val sl = sqrt(ax * ax + cr1 * cr1); val part = ax / max(1e-5f, sl); val tau = u * min(sl, 3f) - yield
                if (u < 1e-5f || tau <= 0f || (h[to] < 0.002f && wet[to] < 0.12f && u * (1f + 0.35f * min(sl, 2f)) < lip * dry[to])) { v[c] -= v[c] * ease; c++; continue }
                val pile = 1f + max(0f, sl - 1.15f) * min(1f, u * 3.2f) * 5f; val sp = min(vm * pile, mob * tau * pile); val a = min(min(sp * part * u * dt / dx, u * 0.30f), abs(e) * cap); v[c] += ((if (e > 0) sp else -sp) - v[c]) * ease
                h[from] = u - a; pour(to, a, cr[from], cg[from], cb[from], age[from], born[from]); c++
            } }
        }
        val out = nz - 2; if (j1 >= out) for (i in i0..i1) { val c = out * nx + i; if (h[c] > 0.01f) { val a = h[c] * min(1f, dt * 4f); h[c] -= a; fell += a * dx * dx; fellX = x0 + (i + 0.5f) * dx } }
        val lose = dt / mixf(1.6f, 95f, body * body); val lin = dt * mixf(0.030f, 0.0006f, body); val old = dt / 14f; var a0 = nx; var a1 = -1; var b0 = nz; var b1 = -1
        for (j in j0..j1) { var c = j * nx + i0; for (i in i0..i1) { val p = h[c]; if (p > 0f) { wet[c] = max(wet[c], min(1f, p * 14f)); val q = p - p * lose - lin; h[c] = if (q < 2e-4f) 0f else q; age[c] = min(1f, age[c] + old); if (i < a0) a0 = i; if (i > a1) a1 = i; if (j < b0) b0 = j; if (j > b1) b1 = j }; c++ } }
        i0 = a0; i1 = a1; j0 = b0; j1 = b1
        if (sink && crater) { val q = ((Cone.HOLE * 1.0f) / dx).toInt() + 1; val ci = ((Cone.X - x0) / dx).toInt(); val cj = ((Cone.Z - z0) / dx).toInt(); for (j in cj - q..cj + q) for (i in ci - q..ci + q) { val c = j * nx + i; if (b[c] < Cone.TOP - 0.16f && hypot((i - ci) * dx, (j - cj) * dx) < Cone.HOLE) { val top = Cone.TOP - 0.24f - b[c]; if (h[c] > top) h[c] = max(top, h[c] - dt * 0.35f) } } }
    }

    /** Des bourrelets qui voyagent avec la mousse : ils dépendent du moment où elle est sortie. */
    private fun lump(c: Int): Float { val x = (c % nx) * dx; val y = (c / nx) * dx; return noise(born[c] * 3.1f + x * 0.9f, y * 1.6f + x * 1.1f, 51) * 0.6f + noise(x * 3.1f + born[c] * 1.5f, y * 3.1f - born[c] * 1.1f, 53) * 0.5f }
    /** Range l'état pour la carte graphique : épaisseur montrée (bords ronds), pente, trace ; couleur ; courant et âge. */
    fun export() {
        for (c in 0 until n) { val p = h[c]; show[c] = if (p <= 0f) -0.05f else -0.05f + 0.05f * min(1f, p / 0.005f) + sqrt(p * (p + 0.15f)) * min(1f, p / 0.01f) * (1f + 0.38f * lump(c)) }
        // un lissage : le bord ne doit pas montrer les cases
        for (j in 0 until nz) { var l = show[j * nx]; for (i in 0 until nx) { val c = j * nx + i; val m = show[c]; val r = if (i < nx - 1) show[c + 1] else m; dh[c] = 0.25f * l + 0.5f * m + 0.25f * r; l = m } }
        for (j in 0 until nz) for (i in 0 until nx) { val c = j * nx + i; show[c] = 0.25f * dh[if (j > 0) c - nx else c] + 0.5f * dh[c] + 0.25f * dh[if (j < nz - 1) c + nx else c] }
        for (j in 0 until nz) for (i in 0 until nx) {
            val c = j * nx + i; val l = show[if (i > 0) c - 1 else c]; val r = show[if (i < nx - 1) c + 1 else c]; val u = show[if (j > 0) c - nx else c]; val d = show[if (j < nz - 1) c + nx else c]; val o = c * 4
            outH.put(o, show[c]); outH.put(o + 1, (r - l) / (2 * dx)); outH.put(o + 2, (d - u) / (2 * dx)); outH.put(o + 3, wet[c])
            outV.put(o, q(vx[c])); outV.put(o + 1, q(vz[c])); outV.put(o + 2, (age[c] * 255f).toInt().toByte()); outV.put(o + 3, 0)
            // la couleur déborde sur les cases vides voisines, sinon le bord tirerait vers le noir
            var s = c; if (h[c] <= 0f && wet[c] <= 0f) { if (i > 0 && (h[c - 1] > 0f || wet[c - 1] > 0f)) s = c - 1 else if (i < nx - 1 && (h[c + 1] > 0f || wet[c + 1] > 0f)) s = c + 1 else if (j > 0 && (h[c - nx] > 0f || wet[c - nx] > 0f)) s = c - nx else if (j < nz - 1 && (h[c + nx] > 0f || wet[c + nx] > 0f)) s = c + nx }
            outC.put(o, (cr[s] * 255f).toInt().toByte()); outC.put(o + 1, (cg[s] * 255f).toInt().toByte()); outC.put(o + 2, (cb[s] * 255f).toInt().toByte())
        }
        outH.position(0); outC.position(0); outV.position(0)
    }
    private fun q(v: Float) = ((v.coerceIn(-1f, 1f) * 0.5f + 0.5f) * 255f + 0.5f).toInt().toByte()
}
