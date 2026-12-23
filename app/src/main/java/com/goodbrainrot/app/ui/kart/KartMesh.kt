package com.goodbrainrot.app.ui.kart

import com.goodbrainrot.app.ui.garden.MB
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// Vroum 3D — la boîte à formes. On reprend le modeleur du Jardinier (MB : révolution, tube, boule) et on y ajoute de quoi
// faire des jouets en plastique brillant : boîte arrondie, carrosserie galbée, tore, gélule, chemin.
// Chaque sommet porte une couleur, une ombre douce (a de 0 à 1 ; au-delà de 1 : la matière éclaire) et un brillant.
// ===========================================================================

private const val SV = 12
private const val PIF = PI.toFloat()

/** Maillage compact prêt pour la carte graphique : 20 octets par sommet (position, normale + brillant, couleur + ombre). */
internal class KMesh(val v: ByteBuffer, val i: ShortBuffer, val count: Int, val cx: Float, val cy: Float, val cz: Float, val r: Float) {
    companion object { const val STRIDE = 20 }
    var vbo = 0; var ibo = 0; var gen = -1
}

internal fun MB.pack(): KMesh {
    val b = ByteBuffer.allocateDirect(nv * KMesh.STRIDE).order(ByteOrder.nativeOrder())
    var x0 = 1e9f; var y0 = 1e9f; var z0 = 1e9f; var x1 = -1e9f; var y1 = -1e9f; var z1 = -1e9f
    fun s8(f: Float) = (f.coerceIn(-1f, 1f) * 127f).toInt().toByte()
    fun u8(f: Float) = (f.coerceIn(0f, 1f) * 255f + 0.5f).toInt().toByte()
    for (k in 0 until nv) {
        val o = k * SV; val x = v[o]; val y = v[o + 1]; val z = v[o + 2]
        x0 = min(x0, x); y0 = min(y0, y); z0 = min(z0, z); x1 = max(x1, x); y1 = max(y1, y); z1 = max(z1, z)
        b.putFloat(x).putFloat(y).putFloat(z).put(s8(v[o + 3])).put(s8(v[o + 4])).put(s8(v[o + 5]))
        // brillant 0..1 ; négatif : la matière éclaire
        b.put(s8(if (v[o + 11] > 1f) -(v[o + 11] - 1f) else v[o + 6].coerceIn(0f, 1f)))
        b.put(u8(v[o + 8])).put(u8(v[o + 9])).put(u8(v[o + 10])).put(u8(min(1f, v[o + 11])))
    }
    b.position(0)
    val ib = ByteBuffer.allocateDirect(ni * 2).order(ByteOrder.nativeOrder()).asShortBuffer(); ib.put(ix, 0, ni).position(0)
    val dx = (x1 - x0) / 2f; val dy = (y1 - y0) / 2f; val dz = (z1 - z0) / 2f
    return KMesh(b, ib, ni, x0 + dx, y0 + dy, z0 + dz, sqrt(dx * dx + dy * dy + dz * dz))
}

/** Tout ce que [block] ajoute reçoit ce brillant (0 = feutre, 1 = laque). */
internal inline fun MB.gloss(g: Float, block: MB.() -> Unit) { val a = nv; block(); for (k in a until nv) v[k * 12 + 6] = g }
internal fun MB.rgb(c: Int, a: Float = 1f, k: Float = 1f) = col(((c shr 16) and 255) / 255f * k, ((c shr 8) and 255) / 255f * k, (c and 255) / 255f * k, a)

/**
 * Finesse des formes rondes : 1 = tout près de la caméra ; moins pour le public, le décor et les karts éloignés. Propre à chaque
 * fil de calcul (deux décors peuvent se préparer en même temps).
 */
private val FINE = object : ThreadLocal<Float>() { override fun initialValue() = 1f }
internal fun <T> fine(k: Float, block: () -> T): T { val old = FINE.get()!!; FINE.set(old * k); try { return block() } finally { FINE.set(old) } }
private fun part(n: Int, least: Int): Int { val k = FINE.get()!!; return if (k >= 1f) n else max(min(n, least), (n * k + 0.5f).toInt()) }

/** Boule (ou œuf). */
internal fun MB.ball(x: Float, y: Float, z: Float, rx: Float, ry: Float = rx, rz: Float = rx, lat0: Int = 10, lon0: Int = 16) {
    val base = nv; val lat = part(lat0, 4); val lon = part(lon0, 6)
    for (i in 0..lat) { val ph = i.toFloat() / lat * PIF
        for (j in 0..lon) { val th = j.toFloat() / lon * 2f * PIF; val dx = sin(ph) * cos(th); val dy = -cos(ph); val dz = sin(ph) * sin(th)
            vtx(x + dx * rx, y + dy * ry, z + dz * rz, dx / rx, dy / ry, dz / rz, 0f, 0f) } }
    quads(base, lat + 1, lon + 1)
}

/** Relie une grille de points déjà posés ; le sens des faces suit les normales. */
internal fun MB.quads(base: Int, rows: Int, cols: Int) {
    for (i in 0 until rows - 1) for (j in 0 until cols - 1) { val a = base + i * cols + j; face(a, a + 1, a + cols + 1); face(a, a + cols + 1, a + cols) }
}
internal fun MB.face(a: Int, b: Int, c: Int) {
    val o = a * SV; val p = b * SV; val q = c * SV
    val ux = v[p] - v[o]; val uy = v[p + 1] - v[o + 1]; val uz = v[p + 2] - v[o + 2]; val wx = v[q] - v[o]; val wy = v[q + 1] - v[o + 1]; val wz = v[q + 2] - v[o + 2]
    val nx = uy * wz - uz * wy; val ny = uz * wx - ux * wz; val nz = ux * wy - uy * wx
    if (nx * nx + ny * ny + nz * nz < 1e-14f) return
    val s = nx * (v[o + 3] + v[p + 3] + v[q + 3]) + ny * (v[o + 4] + v[p + 4] + v[q + 4]) + nz * (v[o + 5] + v[p + 5] + v[q + 5])
    if (s >= 0f) tri(a, b, c) else tri(a, c, b)
}

/** Boîte aux arêtes rondes : centre, demi-tailles, rayon des arêtes. */
internal fun MB.rbox(cx: Float, cy: Float, cz: Float, hx: Float, hy: Float, hz: Float, r0: Float, n0: Int = 3) {
    val n = part(n0, 1)
    val r = min(r0, min(hx, min(hy, hz))); val base = nv
    val lat = ArrayList<Float>(); for (k in 0..n) lat.add(-PIF / 2f + PIF / 2f * k / n); for (k in 0..n) lat.add(PIF / 2f * k / n)
    var cols = 0
    for ((i, ph) in lat.withIndex()) {
        val sy = if (i <= n) -1f else 1f; cols = 0
        for (q in 0..4) { val sx = if (q % 4 == 0 || q == 3) 1f else -1f; val sz = if (q % 4 == 0 || q == 1) 1f else -1f
            for (k in 0..n) { val th = PIF / 2f * ((q % 4) + k / n.toFloat()); if (q == 4 && k > 0) break
                val dx = cos(ph) * cos(th); val dy = sin(ph); val dz = cos(ph) * sin(th)
                vtx(cx + sx * (hx - r) + dx * r, cy + sy * (hy - r) + dy * r, cz + sz * (hz - r) + dz * r, dx, dy, dz, 0f, 0f); cols++ } }
    }
    quads(base, lat.size, cols)
    // le dessus et le dessous
    for (b in intArrayOf(base, base + (lat.size - 1) * cols)) { val s = n + 1; face(b, b + s, b + 2 * s); face(b, b + 2 * s, b + 3 * s) }
}

/**
 * Carrosserie galbée le long de z : à chaque section, demi-largeur [hw], bas [y0], haut [y1] ; coupe en « carré rond » d'exposant
 * [e] (2 = ovale, 4 = presque carré). [cx] décale en x. [paint](z 0..1, angle) règle la couleur au besoin.
 */
internal fun MB.loft(z: FloatArray, hw: FloatArray, y0: FloatArray, y1: FloatArray, e: Float = 3f, cx: Float = 0f, seg0: Int = 20, paint: ((Float, Float) -> Unit)? = null) {
    val seg = part(seg0, 10)
    // deux sections de plus à chaque bout : les extrémités sont bombées
    val zs = ArrayList<FloatArray>(); val m = z.size
    fun sec(i: Int, k: Float, dz: Float) { val c = (y0[i] + y1[i]) / 2f; val h = (y1[i] - y0[i]) / 2f; zs.add(floatArrayOf(z[i] + dz, hw[i] * k, c, h * k)) }
    val d0 = min(hw[0], (y1[0] - y0[0]) / 2f) * 0.55f * sign(z[0] - z[1]); val d1 = min(hw[m - 1], (y1[m - 1] - y0[m - 1]) / 2f) * 0.55f * sign(z[m - 1] - z[m - 2])
    sec(0, 0.001f, d0); sec(0, 0.55f, d0 * 0.86f); sec(0, 0.87f, d0 * 0.48f)
    for (i in 0 until m) sec(i, 1f, 0f)
    sec(m - 1, 0.87f, d1 * 0.48f); sec(m - 1, 0.55f, d1 * 0.86f); sec(m - 1, 0.001f, d1)
    val rows = zs.size; val cols = seg + 1
    val p = FloatArray(rows * cols * 3); val uv = FloatArray(rows * cols * 2); val ref = FloatArray(rows * cols * 3); val cl = if (paint != null) FloatArray(rows * cols * 4) else null
    for (i in 0 until rows) for (j in 0 until cols) {
        val s = zs[i]; val a = (j + 0.5f) / seg * 2f * PIF; val c = cos(a); val q = sin(a); val k = i * cols + j
        val x = sign(c) * abs(c).pow(2f / e); val y = sign(q) * abs(q).pow(2f / e)
        p[k * 3] = cx + x * s[1]; p[k * 3 + 1] = s[2] + y * s[3]; p[k * 3 + 2] = s[0]
        ref[k * 3] = c; ref[k * 3 + 1] = q; ref[k * 3 + 2] = if (i < 3) sign(d0) * 1.2f else if (i > rows - 4) sign(d1) * 1.2f else 0f
        if (cl != null) { paint!!.invoke(((i - 3f) / (m - 1f)).coerceIn(0f, 1f), a); cl[k * 4] = cr; cl[k * 4 + 1] = cg; cl[k * 4 + 2] = cb; cl[k * 4 + 3] = ca }
    }
    grid(rows, cols, p, uv, ref, cl, true)
}

/** Gélule de A à B. */
internal fun MB.pill(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, r0: Float, r1: Float = r0, seg: Int = 12) {
    tube(ax, ay, az, bx, by, bz, r0, r1, part(seg, 6), 3); ball(ax, ay, az, r0, lat0 = 6, lon0 = seg); ball(bx, by, bz, r1, lat0 = 6, lon0 = seg)
}

/** Tuyau le long d'un chemin (x, y, z, rayon par point), bouts ronds. */
internal fun MB.path(pts: FloatArray, seg0: Int = 10, paint: ((Float) -> Unit)? = null) {
    val seg = part(seg0, 5)
    val n = pts.size / 4; val base = nv; var px = 0f; var py = 0f; var pz = 0f
    for (i in 0 until n) {
        val a = max(0, i - 1) * 4; val b = min(n - 1, i + 1) * 4
        var tx = pts[b] - pts[a]; var ty = pts[b + 1] - pts[a + 1]; var tz = pts[b + 2] - pts[a + 2]; val l = sqrt(tx * tx + ty * ty + tz * tz).coerceAtLeast(1e-6f); tx /= l; ty /= l; tz /= l
        if (i == 0) { if (abs(ty) < 0.9f) { px = 0f; py = 1f; pz = 0f } else { px = 1f; py = 0f; pz = 0f } }
        // (repère transporté d'un point au suivant : le tuyau ne se vrille pas)
        val d = px * tx + py * ty + pz * tz; px -= tx * d; py -= ty * d; pz -= tz * d; val pl = sqrt(px * px + py * py + pz * pz).coerceAtLeast(1e-6f); px /= pl; py /= pl; pz /= pl
        val qx = ty * pz - tz * py; val qy = tz * px - tx * pz; val qz = tx * py - ty * px
        paint?.invoke(i / (n - 1f)); val r = pts[i * 4 + 3]
        for (j in 0..seg) { val t = j.toFloat() / seg * 2f * PIF; val c = cos(t); val s = sin(t); val x = px * c + qx * s; val y = py * c + qy * s; val z = pz * c + qz * s
            vtx(pts[i * 4] + x * r, pts[i * 4 + 1] + y * r, pts[i * 4 + 2] + z * r, x, y, z, 0f, 0f) }
    }
    quads(base, n, seg + 1)
    paint?.invoke(0f); ball(pts[0], pts[1], pts[2], pts[3], lat0 = 6, lon0 = seg0)
    paint?.invoke(1f); val e = (n - 1) * 4; ball(pts[e], pts[e + 1], pts[e + 2], pts[e + 3], lat0 = 6, lon0 = seg0)
}

/** Tore d'axe y : grand rayon [R], petit rayon [r] (aplati de [k] en y). */
internal fun MB.torus(cx: Float, cy: Float, cz: Float, R: Float, r: Float, k: Float = 1f, seg0: Int = 24, sec0: Int = 10) {
    val base = nv; val seg = part(seg0, 8); val sec = part(sec0, 4)
    for (i in 0..seg) { val a = i.toFloat() / seg * 2f * PIF; val c = cos(a); val s = sin(a)
        for (j in 0..sec) { val b = j.toFloat() / sec * 2f * PIF; val x = cos(b); val y = sin(b); vtx(cx + c * (R + r * x), cy + y * r * k, cz + s * (R + r * x), c * x, y / k, s * x, 0f, 0f) } }
    quads(base, seg + 1, sec + 1)
}

/** Révolution autour de y, centrée : [prof] = y, r, y, r… de bas en haut. */
internal fun MB.spin(prof: FloatArray, seg0: Int = 18) {
    val seg = part(seg0, 8)
    val n = prof.size / 2; lathe(FloatArray(n) { prof[it * 2] }, FloatArray(n) { prof[it * 2 + 1] }, seg)
}

/** Étoile bombée à cinq branches, couchée dans le plan xy, épaisseur [h]. */
internal fun MB.star(cx: Float, cy: Float, cz: Float, R: Float, h: Float, inner: Float = 0.52f) {
    for (side in 0..1) { val s = if (side == 0) 1f else -1f; val c = vtx(cx, cy, cz + s * h, 0f, 0f, s, 0f, 0f); val base = nv
        for (j in 0..20) { val a = j / 20f * 2f * PIF + PIF / 2f; val w = (cos(a * 5f - PIF / 2f * 5f) * 0.5f + 0.5f).pow(1.3f); val r = R * (inner + (1f - inner) * w)
            vtx(cx + cos(a) * r * 0.72f, cy + sin(a) * r * 0.72f, cz + s * h * 0.75f, cos(a) * 0.35f, sin(a) * 0.35f, s, 0f, 0f); vtx(cx + cos(a) * r, cy + sin(a) * r, cz, cos(a), sin(a), s * 0.35f, 0f, 0f) }
        for (j in 0 until 20) { face(c, base + j * 2, base + j * 2 + 2); face(base + j * 2, base + j * 2 + 1, base + j * 2 + 3); face(base + j * 2, base + j * 2 + 3, base + j * 2 + 2) } }
}
