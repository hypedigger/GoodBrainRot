package com.goodbrainrot.app.ui.mine

import com.goodbrainrot.app.ui.ball.BallKind
import com.goodbrainrot.app.ui.ball.Clay
import com.goodbrainrot.app.ui.ball.KindBook
import com.goodbrainrot.app.ui.ball.PI_F
import com.goodbrainrot.app.ui.ball.TWO_PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// ===========================================================================
// « Mine de rien » — le catalogue, modelé avec la pâte de Roulacolle (Clay) : blocs de roche, cristaux, mineur et ses outils,
// wagonnet et rails, coffre, fossiles, boiseries. Le devant regarde vers +z, le pied est en y = 0. Aucun visage sur les engins.
// Le vernis de chaque sommet ne sert pas ici : il porte le numéro de la matière ([Mat]).
// ===========================================================================
internal fun Clay.mt(m: Int, gloss: Float = 0.15f): Clay = mat(gloss, m / 255f)

private const val WOODY = 0x7C5638
private const val OAK = 0x8C6646
private const val IRONC = 0x4A4540
private const val BRASS = 0xC9943A
private const val COPPER = 0x96603E
private const val TEAL = 0x2E8C82
private const val LEATHERC = 0x8E4A26
private const val SKINC = 0xF0B48C
private const val HAIR = 0x4A2C1C
private const val SCARF = 0xE0A02E
private const val TROUSERS = 0x6E4632
private const val BOOTS = 0x4A3226
private const val WARM = 0xFFC46C
private const val DOORW = 0x6A4A34

// ------------------------------------------------------------------ bruit
private fun h3(x: Int, y: Int, z: Int, s: Int): Float { var h = x * 374761393 + y * 668265263 + z * 1440662683 + s * 974711; h = (h xor (h ushr 13)) * 1274126177; return ((h xor (h ushr 16)) and 0xFFFF) / 65535f }
internal fun noise3(x: Float, y: Float, z: Float, s: Int): Float {
    val ix = floor(x).toInt(); val iy = floor(y).toInt(); val iz = floor(z).toInt(); val a = x - ix; val b = y - iy; val c = z - iz; val u = a * a * (3 - 2 * a); val v = b * b * (3 - 2 * b); val w = c * c * (3 - 2 * c)
    fun p(k: Int): Float { val q = h3(ix, iy, iz + k, s); val r = h3(ix + 1, iy, iz + k, s); val t = h3(ix, iy + 1, iz + k, s); val m = h3(ix + 1, iy + 1, iz + k, s); return q + (r - q) * u + (t - q) * v + (q - r - t + m) * u * v }
    return p(0) + (p(1) - p(0)) * w
}

/** Une pierre taillée par la casse : l'intersection arrondie de plans tirés au sort. [k] : dureté des arêtes. */
internal class Boulder(seed: Int, private val hx: Float, private val hy: Float, private val hz: Float, chips: Int, private val k: Float, private val rough: Float) {
    private val n = ArrayList<FloatArray>(); private val sd = seed
    private val soft = 1f - 2f.pow(-1f / k)
    init {
        val r = Random(seed)
        fun plane(x: Float, y: Float, z: Float, cut: Float) { val l = 1f / sqrt(x * x + y * y + z * z); val a = x * l; val b = y * l; val c = z * l; val d = sqrt(a * a * hx * hx + b * b * hy * hy + c * c * hz * hz) * cut; n.add(floatArrayOf(a / d, b / d, c / d, r.nextFloat())) }
        fun j() = (r.nextFloat() - 0.5f) * 0.56f
        for (s in intArrayOf(-1, 1)) { plane(s.toFloat(), j(), j(), 0.94f + 0.06f * r.nextFloat()); plane(j(), j(), s.toFloat(), 0.94f + 0.06f * r.nextFloat()) }
        plane(j() * 0.7f, 1f, j() * 0.7f, 0.95f); plane(0f, -1f, 0f, 1f)
        for (i in 0 until chips) { val y = -0.35f + 1.3f * r.nextFloat(); val a = (i + r.nextFloat() * 0.8f) * TWO_PI / chips; plane(cos(a), y, sin(a), 0.93f + 0.20f * r.nextFloat()) }
    }
    var face = 0f; private set
    /** Distance au centre dans la direction (x, y, z), de longueur 1. */
    fun radius(x: Float, y: Float, z: Float): Float {
        var s = 0f; var best = 0f; for (p in n) { val t = p[0] * x + p[1] * y + p[2] * z; if (t > 0f) { s += t.pow(k); if (t > best) { best = t; face = p[3] } } }
        val r = s.pow(-1f / k); edge = ((1f - best * r) / soft).coerceIn(0f, 1f)
        return r * (1f + rough * ((noise3(x * 2.1f + 9f, y * 2.1f, z * 2.1f, sd) - 0.5f) * 0.20f + (noise3(x * 5.3f, y * 5.3f + 4f, z * 5.3f, sd + 5) - 0.5f) * 0.09f))
    }
    /** 0 au milieu d'une face, 1 sur une arête (d'après le dernier [radius]). */
    var edge = 0f; private set
}
/** [n] : points par côté des six faces du maillage. */
internal fun Clay.boulder(b: Boulder, n: Int, lift: Float, tone: Float = 0.80f, wear: Float = 0.26f) {
    val p = FloatArray(3); val e = 0.02f; val m = max(3, (n * q + 0.5f).toInt()); val low = b.radius(0f, -1f, 0f)
    fun at(x: Float, y: Float, z: Float, o: FloatArray) { val l = 1f / sqrt(x * x + y * y + z * z); val r = b.radius(x * l, y * l, z * l); o[0] = x * l * r; o[1] = y * l * r; o[2] = z * l * r }
    val u = FloatArray(3); val v = FloatArray(3); val d = FloatArray(3)
    for (f in 0 until 6) {
        val a = f / 2; val s = if (f % 2 == 0) 1f else -1f; val base = nv
        for (i in 0..m) for (j in 0..m) {
            fun dir(q0: Float, q1: Float, o: FloatArray) { d[a] = s; d[(a + 1) % 3] = kotlin.math.tan(q0 * PI_F / 4f); d[(a + 2) % 3] = kotlin.math.tan(q1 * PI_F / 4f); at(d[0], d[1], d[2], o) }
            val x = 2f * i / m - 1f; val y = 2f * j / m - 1f; dir(x + e, y, u); val ux = u[0]; val uy = u[1]; val uz = u[2]; dir(x, y + e, v); dir(x - e, y, p); val ax = ux - p[0]; val ay = uy - p[1]; val az = uz - p[2]; dir(x, y - e, p); val bx = v[0] - p[0]; val by = v[1] - p[1]; val bz = v[2] - p[2]
            dir(x, y, p); val g = tone * (1f + (b.face - 0.5f) * 0.18f) + wear * b.edge * b.edge; val keepR = r; val keepG = this.g; val keepB = this.b; r *= g; this.g *= g; this.b *= g
            var nx = ay * bz - az * by; var ny = az * bx - ax * bz; var nz = ax * by - ay * bx; if (nx * p[0] + ny * p[1] + nz * p[2] < 0f) { nx = -nx; ny = -ny; nz = -nz }
            vtx(p[0], p[1] + low * lift, p[2], nx, ny, nz); r = keepR; this.g = keepG; this.b = keepB
        }
        for (i in 0 until m) for (j in 0 until m) { val c = base + i * (m + 1) + j; tri(c, c + m + 1, c + m + 2); tri(c, c + m + 2, c + 1) }
    }
}
private fun Clay.rock(seed: Int, hx: Float, hy: Float, hz: Float, chips: Int = 7, k: Float = 30f, rough: Float = 0.55f, n: Int = 16, wear: Float = 0.42f) { ct().mt(Mat.ROCK, 0.10f); boulder(Boulder(seed, hx, hy, hz, chips, k, rough), n, 0.97f, wear = wear) }

/** Facette plate : trois ou quatre points, dans l'ordre. */
private fun Clay.flat(vararg p: FloatArray, cx: Float = 0f, cy: Float = 0f, cz: Float = 0f) {
    val a = p[0]; val b = p[1]; val c = p[2]; val ux = b[0] - a[0]; val uy = b[1] - a[1]; val uz = b[2] - a[2]; val vx = c[0] - a[0]; val vy = c[1] - a[1]; val vz = c[2] - a[2]
    var nx = uy * vz - uz * vy; var ny = uz * vx - ux * vz; var nz = ux * vy - uy * vx; if (nx * (a[0] - cx) + ny * (a[1] - cy) + nz * (a[2] - cz) < 0f) { nx = -nx; ny = -ny; nz = -nz }
    val i = p.map { vtx(it[0], it[1], it[2], nx, ny, nz) }; tri(i[0], i[1], i[2]); if (i.size > 3) tri(i[0], i[2], i[3])
}
/** Facette dont le ton et la lumière propre vont, sans marche, de ([k0], [l0]) pour [a] et [b] à ([k1], [l1]) pour [c] et [d]. */
private fun Clay.blend(a: FloatArray, b: FloatArray, c: FloatArray, d: FloatArray, k0: Float, k1: Float, l0: Float, l1: Float) {
    val ux = b[0] - a[0]; val uy = b[1] - a[1]; val uz = b[2] - a[2]; val vx = c[0] - a[0]; val vy = c[1] - a[1]; val vz = c[2] - a[2]
    var nx = uy * vz - uz * vy; var ny = uz * vx - ux * vz; var nz = ux * vy - uy * vx; if (nx * a[0] + ny * a[1] + nz * a[2] < 0f) { nx = -nx; ny = -ny; nz = -nz }
    ct(k0).lit(l0); val i = vtx(a[0], a[1], a[2], nx, ny, nz); val j = vtx(b[0], b[1], b[2], nx, ny, nz); ct(k1).lit(l1); val k = vtx(c[0], c[1], c[2], nx, ny, nz); tri(i, j, k); if (d !== c) tri(i, k, vtx(d[0], d[1], d[2], nx, ny, nz))
}
/** Aiguille de cristal : six pans, une pointe de travers ; la couleur est celle de l'exemplaire. */
private fun Clay.shard(x: Float, y: Float, z: Float, rx: Float, rz: Float, h: Float, rad: Float, seed: Int, light: Float = 0.55f) = at(x, y, z, ry = seed * 47f, rx = rx, rz = rz) {
    val rn = Random(seed); val a = Array(6) { val t = it * TWO_PI / 6f + (rn.nextFloat() - 0.5f) * 0.22f; floatArrayOf(cos(t), sin(t), 0.92f + 0.16f * rn.nextFloat()) }; val tip = h * (0.70f + 0.08f * rn.nextFloat()); val ox = (rn.nextFloat() - 0.5f) * rad * 0.5f; val oz = (rn.nextFloat() - 0.5f) * rad * 0.5f
    // chaque arête est rabattue : une facette étroite, plus claire, la dessine
    fun p(i: Int, e: Float, k: Float, yy: Float): FloatArray { val s = a[i % 6]; val o = a[(i + (if (e > 0f) 1 else 5)) % 6]; val b = abs(e); val x0 = s[0] * s[2]; val z0 = s[1] * s[2]; return floatArrayOf((x0 + (o[0] * o[2] - x0) * b) * rad * k, yy, (z0 + (o[1] * o[2] - z0) * b) * rad * k) }
    val b = 0.085f; val top = floatArrayOf(ox, h, oz)
    for (i in 0 until 6) {
        val t = 0.62f + 0.62f * rn.nextFloat()
        // de l'ombre du pied à la pointe claire, sans marche
        val lo = 0.24f * t; val mi = 0.66f * t; val hi = min(1.05f, 0.92f * t); mt(Mat.CRYSTAL, 0.62f)
        blend(p(i, b, 0.80f, 0f), p(i + 1, -b, 0.80f, 0f), p(i + 1, -b, 0.96f, tip * 0.5f), p(i, b, 0.96f, tip * 0.5f), lo, mi, light * 0.20f, light * 0.60f)
        blend(p(i, b, 0.96f, tip * 0.5f), p(i + 1, -b, 0.96f, tip * 0.5f), p(i + 1, -b, 0.90f, tip), p(i, b, 0.90f, tip), mi, hi, light * 0.60f, light * 0.80f)
        blend(p(i, b, 0.90f, tip), p(i + 1, -b, 0.90f, tip), top, top, hi * 0.92f, min(1.30f, 1.30f * t), light * 0.65f, light * 1.05f)
        blend(p(i, -b, 0.80f, 0f), p(i, b, 0.80f, 0f), p(i, b, 0.96f, tip * 0.5f), p(i, -b, 0.96f, tip * 0.5f), 0.34f, 0.82f, light * 0.30f, light * 0.75f)
        blend(p(i, -b, 0.96f, tip * 0.5f), p(i, b, 0.96f, tip * 0.5f), p(i, b, 0.90f, tip), p(i, -b, 0.90f, tip), 0.82f, 1.12f, light * 0.75f, light); blend(p(i, -b, 0.90f, tip), p(i, b, 0.90f, tip), top, top, 1.12f, 1.25f, light, light * 1.10f)
    }
}
/** Pierre précieuse taillée : table, couronne, culasse. */
private fun Clay.gem(rad: Float, h: Float, n: Int, light: Float) {
    fun ring(k: Float, y: Float, o: Float) = Array(n) { val t = (it + o) * TWO_PI / n; floatArrayOf(cos(t) * rad * k, y * h, sin(t) * rad * k) }
    val top = ring(0.56f, 1f, 0.5f); val mid = ring(1f, 0.60f, 0f); val mid2 = ring(0.98f, 0.50f, 0f); val c = floatArrayOf(0f, 0.5f * h, 0f); val low = floatArrayOf(0f, 0f, 0f)
    fun f(k: Float, g: Float, vararg p: FloatArray) { ct(k).mt(Mat.GEM, 0.88f).lit(light * g); flat(*p, cy = c[1]) }
    for (i in 0 until n) { val j = (i + 1) % n; f(1f, 0.5f, floatArrayOf(0f, h, 0f), top[i], top[j]); f(0.86f, 0.9f, top[i], mid[i], mid[j]); f(1f, 0.7f, top[i], mid[j], top[j]); f(0.7f, 0.8f, mid[i], mid2[i], mid2[j], mid[j]); f(if (i % 2 == 0) 0.62f else 0.82f, 1f, mid2[i], low, mid2[j]) }
}

// ------------------------------------------------------------------ boiseries et ferrures
private fun Clay.wood(hex: Int = WOODY, k: Float = 1f, axis: Int = 0): Clay = c(hex, k).mt(if (axis == 0) Mat.WOOD else if (axis == 1) Mat.WOOD_Y else Mat.WOOD_Z, 0.12f)
private fun Clay.iron(k: Float = 1f): Clay = c(IRONC, k).mt(Mat.IRON, 0.45f)
private fun Clay.stud(x: Float, y: Float, z: Float, r: Float) { iron(1.25f); ball(x, y, z, r, r, r, lat = 5, lon = 8) }
/** Une lanterne qui pend à son anneau (l'origine). */
private fun Clay.lantern(on: Boolean = true) {
    iron(); ring3(0f, -0.05f, 0f, 0.05f, 0.011f); rod(0f, -0.09f, 0f, 0f, -0.15f, 0f, 0.014f, seg = 6)
    pot(0f, -0.14f, 0.05f, -0.15f, 0.075f, -0.18f, 0.165f, -0.235f, 0.172f, -0.255f, 0.150f, -0.262f, 0f, -0.262f, seg = 14)
    if (on) c(WARM).mt(Mat.LAMP).lit(1f) else c(0x2A3038).mt(Mat.PAINT, 0.35f); pot(0f, -0.262f, 0.110f, -0.262f, 0.122f, -0.34f, 0.112f, -0.50f, 0f, -0.50f, seg = 14)
    iron(0.9f); pot(0f, -0.60f, 0.10f, -0.60f, 0.155f, -0.575f, 0.16f, -0.545f, 0.13f, -0.50f, 0f, -0.50f, seg = 14)
    for (i in 0..3) { val a = i * PI_F / 2f + 0.4f; rod(cos(a) * 0.130f, -0.255f, sin(a) * 0.130f, cos(a) * 0.126f, -0.52f, sin(a) * 0.126f, 0.012f, seg = 5) }; for (y in floatArrayOf(-0.38f)) ring(0f, y, 0f, 0.128f, 0.009f, n = 16, m0 = 5)
}
/** Anneau debout, dans le plan xy. */
private fun Clay.ring3(x: Float, y: Float, z: Float, rad: Float, th: Float) = at(x, y, z, rx = 90f) { ring(0f, 0f, 0f, rad, th, n = 14, m0 = 6) }
/** Tôle ou cuir enroulé autour de y : rayon donné par la hauteur, d'un angle à l'autre (degrés, 0 = devant), épaisseur [th]. */
private inline fun Clay.wrap(y0: Float, y1: Float, a0: Float, a1: Float, th: Float, rows: Int, cols: Int, rad: (Float, Float) -> Float) {
    val rs = max(2, (rows * q).toInt()); val cs = max(3, (cols * q).toInt()); val base = nv; val w = cs + 3
    for (i in 0..rs) for (j in -1..cs + 1) { val e = j.coerceIn(0, cs); val a = (a0 + (a1 - a0) * e / cs) * PI_F / 180f; val y = y0 + (y1 - y0) * i / rs; val r0 = rad(y, a); val rr = if (j == e) r0 + th else r0 - th * 0.4f; val s = if (j < 0) -1f else if (j > cs) 1f else 0f; vtx(sin(a) * rr, y, cos(a) * rr, sin(a) + s * cos(a) * 0.9f, if (i == 0) -0.5f else if (i == rs) 0.5f else 0f, cos(a) - s * sin(a) * 0.9f) }
    for (i in 0 until rs) for (j in 0 until w - 1) { val c = base + i * w + j; tri(c, c + 1, c + w + 1); tri(c, c + w + 1, c + w) }
    for (i in intArrayOf(0, rs)) { val b1 = nv; val s = if (i == 0) -1f else 1f; for (j in 0..cs) { val a = (a0 + (a1 - a0) * j / cs) * PI_F / 180f; val y = y0 + (y1 - y0) * i / rs; val r0 = rad(y, a); vtx(sin(a) * (r0 + th), y, cos(a) * (r0 + th), 0f, s, 0f); vtx(sin(a) * (r0 - th * 0.4f), y, cos(a) * (r0 - th * 0.4f), 0f, s, 0f) }; for (j in 0 until cs) { val c = b1 + j * 2; tri(c, c + 1, c + 3); tri(c, c + 3, c + 2) } }
}
/** Un arbre qui tourne autour de z : [body] est modelé debout (y devient z). */
private inline fun Clay.along(x: Float, y: Float, z: Float, body: Clay.() -> Unit) = at(x, y, z, rx = 90f, body = body)
private fun Clay.helix(z0: Float, z1: Float, r0: Float, r1: Float, th: Float, turns: Float) { val n = max(10, (turns * 14 * q).toInt()); worm(FloatArray((n + 1) * 3).also { for (i in 0..n) { val t = i.toFloat() / n; val a = t * turns * TWO_PI; val r = r0 + (r1 - r0) * t; it[i * 3] = cos(a) * r; it[i * 3 + 1] = sin(a) * r; it[i * 3 + 2] = z0 + (z1 - z0) * t } }, th, th * 0.55f, 6) }
private fun Clay.grip(x: Float, y: Float, z: Float, w: Float) { c(0x3A2A22).mt(Mat.LEATHER, 0.2f); at(x, y, z, rz = -90f) { log(0f, -w, 0f, 0.030f, 2f * w, seg = 10) }; c(0x55402F); for (k in -1..1) at(x + k * w * 0.55f, y, z, rz = -90f) { ring(0f, 0f, 0f, 0.030f, 0.005f, n = 10, m0 = 5) } }
/** Une dalle de pierre qui porte un fossile. */
private fun Clay.slab(seed: Int) { ct(0.78f).mt(Mat.ROCK, 0.08f); push(); size(1f, 1f, 1f); boulder(Boulder(seed, 0.40f, 0.12f, 0.36f, 9, 22f, 0.8f), 12, 0.97f, 0.86f, 0.14f); pop() }
private fun Clay.bone(k: Float = 1f): Clay = c(0xDCC594, k).mt(Mat.BONE, 0.22f)

internal object MineKinds : KindBook {
    const val ROCKS = 5; const val CHUNKS = 3; const val GEMS = 3; const val TOOLS = 5; const val FOSSILS = 5; const val BEDS = 4; const val SILLS = 3
    private fun k(id: String, make: Clay.() -> Unit) = BallKind(id, "", deco = true, make = make)

    private val STONES = List(ROCKS) { i -> k("rock$i") { rock(11 + i * 7, 0.66f + 0.02f * (i % 3), 0.60f + 0.03f * (i % 2), 0.65f, 7 + i % 3) } } +
        List(2) { i -> k("hard$i") { rock(71 + i * 13, 0.66f, 0.63f, 0.66f, 12, 38f, 0.7f, 18, 0.50f) } } +
        List(2) { i -> k("vein$i") { rock(131 + i * 17, 0.65f, 0.58f, 0.64f, 7); val r = Random(i + 3); val b = Boulder(131 + i * 17, 0.65f, 0.58f, 0.64f, 7, 30f, 0.55f); val low = b.radius(0f, -1f, 0f) * 0.97f
            // des bouquets d'aiguilles plantés dans la pierre, bien perpendiculaires à elle ; les plus grands sur le dessus
            for (j in 0..6) { val a = j * 2.4f + i; val e = if (j < 3) 1.05f + 0.3f * r.nextFloat() else 0.05f + 0.85f * r.nextFloat(); val big = j < 3; val dx = cos(a) * cos(e); val dy = sin(e); val dz = sin(a) * cos(e); val d = b.radius(dx, dy, dz) * 0.90f
                at(dx * d, low + dy * d, dz * d, ry = -a * 57.3f, rz = -(90f - e * 57.3f)) { for (m in 0..2) shard((m - 1) * 0.085f, 0f, (m % 2) * 0.07f, (m % 2) * 16f - 4f, (m - 1) * -19f, (if (big) 0.42f else 0.24f) * (if (m == 1) 1.15f else 0.72f) + 0.10f * r.nextFloat(), (if (big) 0.098f else 0.062f) + 0.015f * r.nextFloat(), j * 3 + m + 7, 0.62f) } } } } +
        listOf(k("ore0") { rock(171, 0.66f, 0.60f, 0.64f, 7); val o = Boulder(171, 0.66f, 0.60f, 0.64f, 7, 30f, 0.55f); val low = o.radius(0f, -1f, 0f) * 0.97f; c(0xE8A93A).mt(Mat.METAL, 0.55f); val r = Random(8); for (j in 0..15) { val a = j * 2.4f; val e = -0.1f + 1.3f * r.nextFloat(); val s = 0.05f + 0.06f * r.nextFloat(); val d = o.radius(cos(a) * cos(e), sin(e), sin(a) * cos(e)) * 0.985f; ball(cos(a) * cos(e) * d, low + d * sin(e), sin(a) * cos(e) * d, s, s * 0.8f, s * 0.9f, 6, 8) } }) +
        List(CHUNKS) { i -> k("chunk$i") { rock(211 + i * 5, 0.5f, 0.38f + 0.06f * i, 0.42f, 6, 17f, 1f, 6) } } +
        listOf(k("pebble") { rock(251, 0.5f, 0.30f, 0.42f, 5, 7f, 0.6f, 6, 0.05f) }) +
        listOf(k("gem0") { gem(0.5f, 0.86f, 8, 0.42f) }, k("gem1") { gem(0.46f, 1.05f, 6, 0.42f) }, k("gem2") { shard(0f, 0f, 0f, 0f, 0f, 1.0f, 0.34f, 5, 0.42f) }, k("nugget") { c(0xF0B23E).mt(Mat.METAL, 0.6f); boulder(Boulder(261, 0.42f, 0.32f, 0.36f, 7, 8f, 1.6f), 7, 0.97f, 0.9f, 0.12f) }) +
        List(3) { i -> k("cluster$i") {
            c(0x8A8078).mt(Mat.ROCK, 0.10f); boulder(Boulder(281 + i, 0.52f, 0.20f, 0.44f, 8, 14f, 1f), 9, 0.9f)
            for (j in 0..5) { val a = j * 1.05f + i; at(cos(a) * 0.52f, 0f, sin(a) * 0.46f) { c(0x80756C).mt(Mat.ROCK, 0.1f); boulder(Boulder(290 + j + i * 9, 0.11f + 0.03f * (j % 3), 0.09f, 0.10f, 5, 12f, 1f), 5, 0.9f) } }
            val r = Random(i * 5 + 1); shard(0f, 0.22f, 0f, 0f, 0f, 1.02f, 0.17f, 3 + i, 0.6f); for (j in 0..5 + i) { val a = j * TWO_PI / (6 + i) + 0.4f; val t = 16f + 22f * r.nextFloat(); shard(cos(a) * 0.17f, 0.22f, sin(a) * 0.15f, sin(a) * t, -cos(a) * t, 0.40f + 0.36f * r.nextFloat(), 0.08f + 0.045f * r.nextFloat(), 20 + j + i * 11, 0.55f) } } }

    // ------------------------------------------------------------------ ce qui ne se casse pas : la roche mère, tout en rondeurs, et la porte
    private val SOLID = List(BEDS) { i -> k("bed$i") { ct().mt(Mat.BED, 0.06f); boulder(Boulder(501 + i * 9, 0.94f, 1.18f, 0.92f, 4, 6.5f, 0.30f), 12, 0.97f, 0.96f, 0.02f) } } +
        List(SILLS) { i -> k("sill$i") { ct().mt(Mat.BED, 0.06f); boulder(Boulder(541 + i * 9, 0.98f, 0.44f, 0.86f, 3, 5f, 0.28f), 11, 0.60f, 0.96f, 0.02f) } } +
        List(2) { i -> k("leaf$i") { leaf(if (i == 0) 1f else -1f) } } + listOf(k("padlock") { padlock() }, k("lampout") { lantern(false) })
    /** Un battant : ses planches debout, deux traverses, une écharpe, des pentures de fer. Les gonds sont à l'origine, il part vers [s]. */
    private fun Clay.leaf(s: Float) {
        for (j in 0..3) { wood(DOORW, 0.84f + 0.10f * ((j * 2 + 1) % 3), 1); box(s * (0.086f + 0.168f * j), 1.20f, 0f, 0.082f, 1.165f, 0.035f, 0.012f) }
        for (y in floatArrayOf(0.42f, 1.96f)) { wood(DOORW, 1.12f); box(s * 0.338f, y, 0.050f, 0.325f, 0.095f, 0.028f, 0.012f) }
        wood(DOORW, 1.04f, 1); at(s * 0.338f, 1.19f, 0.046f, rz = s * 24f) { box(0f, 0f, 0f, 0.075f, 0.74f, 0.022f, 0.010f) }
        iron(); for (y in floatArrayOf(0.42f, 1.96f)) { box(s * 0.27f, y, 0.084f, 0.265f, 0.035f, 0.010f, 0.006f); for (j in 0..2) stud(s * (0.08f + 0.18f * j), y, 0.094f, 0.018f); log(0f, y - 0.10f, 0.02f, 0.034f, 0.20f, seg = 10) }
        box(s * 0.600f, MineDoor.LOCK + 0.18f, 0.050f, 0.072f, 0.050f, 0.016f, 0.010f)
    }
    /** Le cadenas, gros comme une tête de mineur : fermé, cela se voit de loin. */
    private fun Clay.padlock() {
        c(0x8E8880).mt(Mat.METAL, 0.5f); for (x in intArrayOf(-1, 1)) rod(x * 0.095f, 0.10f, 0f, x * 0.095f, 0.21f, 0f, 0.028f, seg = 9); arc(0f, 0.205f, 0f, 0.095f, 0f, 180f, 0.028f, 12, 9)
        c(BRASS).mt(Mat.METAL, 0.5f); box(0f, -0.02f, 0f, 0.175f, 0.150f, 0.070f, 0.045f); c(BRASS, 0.72f).mt(Mat.METAL, 0.4f); for (y in floatArrayOf(-0.135f, 0.095f)) box(0f, y, 0f, 0.180f, 0.018f, 0.076f, 0.010f)
        c(0x15100C).mt(Mat.PAINT, 0f); ball(0f, 0.018f, 0.070f, 0.044f, 0.044f, 0.012f); box(0f, -0.050f, 0.070f, 0.017f, 0.055f, 0.008f, 0.003f)
    }

    // ------------------------------------------------------------------ décor
    private val SCENERY = listOf(
        k("post") { wood(axis = 1); box(0f, 1.6f, 0f, 0.14f, 1.62f, 0.14f, 0.035f); wood(k = 0.85f, axis = 1); box(0f, 0.10f, 0f, 0.19f, 0.14f, 0.19f, 0.04f); iron(); box(0f, 2.62f, 0f, 0.152f, 0.035f, 0.152f, 0.01f); for (s in intArrayOf(-1, 1)) stud(s * 0.07f, 2.62f, 0.152f, 0.016f) },
        k("beam") { wood(k = 1.08f); box(0f, 0f, 0f, 1.02f, 0.155f, 0.165f, 0.04f); wood(0x6E4022); for (s in intArrayOf(-1, 1)) box(s * 1.005f, 0f, 0f, 0.02f, 0.135f, 0.145f, 0.01f) },
        k("brace") { wood(axis = 1); at(0f, 0f, 0f, rx = 45f) { box(0f, 0.42f, 0f, 0.075f, 0.50f, 0.07f, 0.02f) } },
        k("lantern") { lantern() },
        k("bracket") { iron(); rod(0f, 0f, 0f, 0f, 0f, 0.34f, 0.022f); rod(0f, -0.22f, 0.02f, 0f, -0.02f, 0.26f, 0.016f); ring3(0f, -0.035f, 0.33f, 0.03f, 0.012f); box(0f, -0.10f, 0f, 0.05f, 0.18f, 0.02f, 0.012f) },
        k("sleeper") { wood(0x6A452B); box(0f, 0.035f, 0f, 0.56f, 0.05f, 0.095f, 0.02f); for (s in intArrayOf(-1, 1)) { iron(); box(s * 0.36f, 0.088f, 0f, 0.075f, 0.010f, 0.06f, 0.006f) } },
        k("rail") { c(0x6C6660).mt(Mat.IRON, 0.62f); for (s in intArrayOf(-1, 1)) { box(s * 0.36f, 0.150f, 0f, 0.030f, 0.022f, 0.27f, 0.010f); c(0x4E4842).mt(Mat.IRON, 0.35f); box(s * 0.36f, 0.115f, 0f, 0.012f, 0.03f, 0.27f, 0.004f); box(s * 0.36f, 0.098f, 0f, 0.042f, 0.008f, 0.27f, 0.004f); c(0x6C6660).mt(Mat.IRON, 0.62f) } },
        k("buffer") { wood(axis = 1); for (s in intArrayOf(-1, 1)) { box(s * 0.36f, 0.34f, 0f, 0.075f, 0.36f, 0.075f, 0.02f); at(s * 0.36f, 0f, -0.10f, rx = -38f) { box(0f, 0.36f, 0f, 0.055f, 0.38f, 0.05f, 0.015f) } }; wood(OAK); box(0f, 0.55f, 0.06f, 0.56f, 0.12f, 0.07f, 0.025f); for (s in intArrayOf(-1, 1)) stud(s * 0.36f, 0.55f, 0.135f, 0.028f) },
        // la trémie : quatre pieds, des planches en entonnoir, un creux noir
        k("hopper") {
            wood(axis = 1); for (sx in intArrayOf(-1, 1)) for (sz in intArrayOf(-1, 1)) box(sx * 0.62f, 0.30f, sz * 0.70f, 0.075f, 0.34f, 0.075f, 0.02f)
            for (sx in intArrayOf(-1, 1)) at(sx * 0.62f, 0.52f, 0f, rz = sx * 24f) { for (j in 0..1) { wood(OAK, 0.9f + 0.12f * j, 2); box(0f, -0.20f + j * 0.215f, 0f, 0.028f, 0.10f, 0.72f, 0.012f) } }
            for (sz in intArrayOf(-1, 1)) at(0f, 0.52f, sz * 0.70f, rx = -sz * 24f) { for (j in 0..1) { wood(OAK, 1f - 0.12f * j); box(0f, -0.20f + j * 0.215f, 0f, 0.62f, 0.10f, 0.028f, 0.012f) } }
            iron(); for (sx in intArrayOf(-1, 1)) box(sx * 0.695f, 0.60f, 0f, 0.012f, 0.03f, 0.76f, 0.006f); for (sz in intArrayOf(-1, 1)) box(0f, 0.60f, sz * 0.775f, 0.70f, 0.03f, 0.012f, 0.006f)
            c(0x0A0705).mt(Mat.PAINT, 0f); box(0f, 0.13f, 0f, 0.60f, 0.14f, 0.68f, 0.02f)
        },
        k("barrel") { for (i in 0 until 14) { val a = i * TWO_PI / 14; at(0f, 0f, 0f, ry = i * 360f / 14f) { wood(OAK, 0.82f + 0.22f * h3(i, 3, 5, 1), 1); val t = 0.224f; val ys = floatArrayOf(0f, 0.16f, 0.40f, 0.64f, 0.80f); val rs = floatArrayOf(0.25f, 0.295f, 0.315f, 0.295f, 0.25f); for (j in 0..3) { val e = vtx(-rs[j] * t, ys[j], rs[j], 0f, (rs[j] - rs[j + 1]) * 1.2f, 0.24f); val f = vtx(rs[j] * t, ys[j], rs[j], 0f, (rs[j] - rs[j + 1]) * 1.2f, 0.24f); val g0 = vtx(rs[j + 1] * t, ys[j + 1], rs[j + 1], 0f, (rs[j] - rs[j + 1]) * 1.2f, 0.24f); val h = vtx(-rs[j + 1] * t, ys[j + 1], rs[j + 1], 0f, (rs[j] - rs[j + 1]) * 1.2f, 0.24f); tri(e, f, g0); tri(e, g0, h) } } }
            wood(OAK, 0.8f); log(0f, 0.70f, 0f, 0.245f, 0.06f, seg = 16); iron(); for (y in floatArrayOf(0.13f, 0.67f)) pot(0.293f, y - 0.035f, 0.307f, y - 0.03f, 0.307f, y + 0.03f, 0.293f, y + 0.035f, seg = 20) },
        k("crate") { for (f in 0..3) at(0f, 0.36f, 0f, ry = f * 90f) { for (j in 0..2) { wood(OAK, 0.88f + 0.10f * ((j + f) % 3)); box(0f, -0.24f + j * 0.24f, 0.33f, 0.34f, 0.108f, 0.025f, 0.01f) }; wood(WOODY, 1f, 1); for (s in intArrayOf(-1, 1)) box(s * 0.33f, 0f, 0.355f, 0.045f, 0.37f, 0.03f, 0.012f) }; for (j in 0..2) { wood(OAK, 0.95f + 0.08f * (j % 2)); box(0f, 0.735f, -0.24f + j * 0.24f, 0.37f, 0.02f, 0.112f, 0.01f) }; wood(k = 0.5f); box(0f, 0.36f, 0f, 0.32f, 0.35f, 0.32f, 0.02f) },
        k("stump") { wood(0x7A4E30, axis = 1); pot(0.36f, 0f, 0.33f, 0.06f, 0.30f, 0.20f, 0.305f, 0.36f, 0.285f, 0.385f, seg = 16); c(0xB58654).mt(Mat.WOOD, 0.1f); pot(0.29f, 0.383f, 0f, 0.39f, seg = 16); for (j in 0..2) { c(0x8A5E38).mt(Mat.WOOD, 0.1f); ring(0f, 0.386f, 0f, 0.07f + 0.08f * j, 0.006f, n = 16, m0 = 4) } },
        k("bucket") { c(0x7E8488).mt(Mat.METAL, 0.45f); pot(0f, 0f, 0.13f, 0f, 0.185f, 0.30f, 0.197f, 0.31f, 0.197f, 0.325f, 0.175f, 0.315f, 0.135f, 0.05f, 0f, 0.05f, seg = 18); iron(); arc(0f, 0.31f, 0f, 0.19f, -14f, 150f, 0.010f, 14, 6); for (j in 0..6) at(cos(j * 2.4f) * 0.09f, 0.20f, sin(j * 2.4f) * 0.09f) { c(0x9A8C7C, 0.8f + 0.06f * j).mt(Mat.ROCK, 0.1f); boulder(Boulder(300 + j, 0.075f, 0.07f, 0.07f, 5, 12f, 1f), 4, 1f) } },
        k("planks") { for (j in 0..4) at(0.03f * (j % 2), 0.045f + 0.075f * (j / 2), -0.16f + 0.27f * (j % 2) + 0.04f * (j / 2), ry = 4f * (j % 3) - 4f) { wood(OAK, 0.84f + 0.08f * (j % 3)); box(0f, 0f, 0f, 0.78f, 0.034f, 0.115f, 0.012f) } },
        k("shovel") { wood(OAK, axis = 1); rod(0f, 0.30f, 0f, 0f, 1.12f, 0f, 0.022f); at(0f, 1.12f, 0f, rz = 90f) { rod(0f, -0.09f, 0f, 0f, 0.09f, 0f, 0.022f) }; c(0x8A8680).mt(Mat.METAL, 0.5f); box(0f, 0.17f, 0f, 0.115f, 0.16f, 0.016f, 0.012f, 1f, 1f); rod(0f, 0.30f, 0f, 0f, 0.42f, 0f, 0.030f) },
        k("rope") { c(0xB08A56).mt(Mat.CLOTH, 0.05f); for (j in 0..3) ring(0.01f * (j % 2), 0.04f + 0.062f * j, 0f, 0.20f - 0.008f * j, 0.036f, n = 22, m0 = 7); worm(floatArrayOf(0.21f, 0.04f, 0f, 0.30f, 0.035f, 0.14f, 0.26f, 0.035f, 0.32f, 0.36f, 0.035f, 0.44f), 0.034f) },
        k("hoop") { wood(0x6E4022); arc(0f, 0f, 0f, 0.30f, 0f, 360f, 0.028f, 26, 6) },
        k("mote") { ct().mt(Mat.ROCK); ball(0f, 0f, 0f, 0.5f) }
    )
    // ------------------------------------------------------------------ wagonnet et coffre
    private val HAUL = listOf(
        k("wagbase") { wood(axis = 2); for (s in intArrayOf(-1, 1)) box(s * 0.27f, 0.33f, 0f, 0.055f, 0.055f, 0.62f, 0.02f); wood(); for (s in intArrayOf(-1, 1)) box(0f, 0.33f, s * 0.60f, 0.33f, 0.06f, 0.05f, 0.02f); iron(); for (s in intArrayOf(-1, 1)) at(0f, 0.255f, s * 0.36f, rz = -90f) { log(0f, -0.41f, 0f, 0.030f, 0.82f, seg = 8) }; for (s in intArrayOf(-1, 1)) { box(0f, 0.33f, s * 0.68f, 0.09f, 0.035f, 0.05f, 0.012f); ring3(0f, 0.33f, s * 0.74f, 0.04f, 0.013f) } },
        k("wagbox") {   // (posé à hauteur du châssis ; ouvert : le chargement se voit)
            for (sx in intArrayOf(-1, 1)) at(sx * 0.36f, 0.05f, 0f, rz = -sx * 9f) { for (j in 0..2) { wood(OAK, 0.86f + 0.10f * ((j + 1 + sx) % 3), 2); box(0f, 0.095f + j * 0.185f, 0f, 0.030f, 0.088f, 0.60f + 0.02f * j, 0.014f) } }
            for (sz in intArrayOf(-1, 1)) at(0f, 0.05f, sz * 0.58f, rx = sz * 7f) { for (j in 0..2) { wood(OAK, 0.90f + 0.09f * ((j + sz + 1) % 3)); box(0f, 0.095f + j * 0.185f, 0f, 0.37f + 0.028f * j, 0.088f, 0.030f, 0.014f) } }
            wood(axis = 1); for (sx in intArrayOf(-1, 1)) for (sz in intArrayOf(-1, 1)) at(sx * 0.375f, 0f, sz * 0.60f, rx = sz * 7f, rz = -sx * 9f) { box(0f, 0.32f, 0f, 0.052f, 0.34f, 0.052f, 0.016f); stud(sx * 0.055f, 0.20f, 0f, 0.020f); stud(sx * 0.055f, 0.48f, 0f, 0.020f) }
            wood(k = 1.06f, axis = 2); for (sx in intArrayOf(-1, 1)) box(sx * 0.452f, 0.635f, 0f, 0.050f, 0.035f, 0.70f, 0.016f); wood(k = 1.06f); for (sz in intArrayOf(-1, 1)) box(0f, 0.632f, sz * 0.655f, 0.42f, 0.034f, 0.048f, 0.016f)
            wood(0x4A2C1A, 0.8f, 2); box(0f, 0.05f, 0f, 0.35f, 0.04f, 0.57f, 0.012f)
        },
        k("wagwheel") { at(0f, 0f, 0f, rz = -90f) { c(0x5C5048).mt(Mat.IRON, 0.45f); pot(0.150f, -0.045f, 0.185f, -0.045f, 0.188f, 0.03f, 0.225f, 0.035f, 0.225f, 0.06f, 0.150f, 0.06f, seg = 22); wood(0x7A5234); pot(0f, -0.03f, 0.155f, -0.03f, seg = 18); pot(0.155f, 0.045f, 0f, 0.045f, seg = 18); iron(1.1f); pot(0.065f, 0.04f, 0.06f, 0.085f, 0f, 0.09f, seg = 12); for (j in 0..3) { val a = j * PI_F / 2f; ball(cos(a) * 0.108f, 0.05f, sin(a) * 0.108f, 0.016f, lat = 4, lon = 7) } } },
        k("chest") { chest() }, k("lid") { lid() }
    )
    private fun Clay.chest() {
        val p = 0x6B3640; for (s in intArrayOf(-1, 1)) for (j in 0..2) { wood(p, 0.90f + 0.10f * ((j + s + 1) % 3)); box(0f, 0.09f + j * 0.135f, s * 0.27f, 0.44f, 0.066f, 0.03f, 0.012f) }
        for (s in intArrayOf(-1, 1)) for (j in 0..2) { wood(p, 0.86f + 0.10f * ((j + s + 1) % 3), 2); box(s * 0.42f, 0.09f + j * 0.135f, 0f, 0.03f, 0.066f, 0.27f, 0.012f) }
        wood(p, 0.5f); box(0f, 0.05f, 0f, 0.42f, 0.03f, 0.27f, 0.01f); c(BRASS).mt(Mat.METAL, 0.55f)
        for (sx in intArrayOf(-1, 1)) for (sz in intArrayOf(-1, 1)) { box(sx * 0.43f, 0.215f, sz * 0.285f, 0.045f, 0.225f, 0.040f, 0.012f) }; for (sz in intArrayOf(-1, 1)) box(0f, 0.045f, sz * 0.29f, 0.45f, 0.03f, 0.024f, 0.01f)
        for (sz in intArrayOf(-1, 1)) box(0f, 0.415f, sz * 0.29f, 0.45f, 0.022f, 0.024f, 0.01f); box(0f, 0.34f, 0.315f, 0.07f, 0.075f, 0.018f, 0.012f); ring3(0f, 0.30f, 0.34f, 0.04f, 0.011f); for (sx in intArrayOf(-1, 1)) at(sx * 0.475f, 0.27f, 0f, ry = 90f) { ring3(0f, 0f, 0f, 0.05f, 0.012f) }
    }
    /** Le couvercle bombé ; il tourne autour de sa charnière (l'origine). */
    private fun Clay.lid() {
        val n = 7; for (i in 0 until n) { val a = (i + 0.5f) * 180f / n; at(0f, 0f, 0.29f, rx = -a) { wood(0x6B3640, 0.88f + 0.11f * (i % 3)); box(0f, 0f, 0.285f, 0.45f, 0.069f, 0.026f, 0.012f) } }
        c(BRASS).mt(Mat.METAL, 0.55f); for (sx in floatArrayOf(-0.40f, 0.40f)) for (i in 0 until n) at(sx, 0f, 0.29f, rx = -(i + 0.5f) * 180f / n) { box(0f, 0f, 0.300f, 0.045f, 0.074f, 0.026f, 0.010f) }
        for (sx in intArrayOf(-1, 1)) { wood(0x6B3640, 0.8f, 2); at(sx * 0.425f, 0f, 0.29f, ry = 90f) { val m = 12; cut(FloatArray((m + 1) * 2).also { for (i in 0..m) { val t = i * PI_F / m; it[2 * i] = cos(t) * 0.275f; it[2 * i + 1] = sin(t) * 0.275f } }, 0.018f, 0.005f) } }
    }
    // ------------------------------------------------------------------ fossiles
    private val FOSSIL = listOf(
        k("fossil0") { slab(401); bone(0.98f); val n = 46; val p = FloatArray((n + 1) * 3); for (j in 0..n) { val a = j * 0.42f; val r = 0.035f * kotlin.math.exp(0.105f * a); p[j * 3] = cos(a) * r; p[j * 3 + 1] = 0.235f; p[j * 3 + 2] = sin(a) * r }; worm(p, 0.012f, 0.082f, 8); for (j in 12..n) { val a = j * 0.42f; val w = 0.012f + 0.070f * j / n; bone(0.80f); at(p[j * 3], 0.235f, p[j * 3 + 2], ry = -a * 57.3f) { arc(0f, 0f, 0f, w * 1.02f, -10f, 190f, w * 0.13f, 6, 5) } } },
        k("fossil1") { slab(402); bone(); push(); move(0f, 0.22f, 0f); for (i in 0..7) { val z = -0.21f + i * 0.055f; val w = 0.17f * sqrt(1f - (z / 0.32f) * (z / 0.32f)); bone(0.86f + 0.10f * (i % 2)); ball(0f, 0f, z, 0.055f, 0.055f, 0.036f, 6, 10); for (s in intArrayOf(-1, 1)) ball(s * w * 0.55f, -0.012f, z - 0.01f, w * 0.52f, 0.032f, 0.030f, 6, 10) }; bone(); ball(0f, -0.01f, 0.235f, 0.175f, 0.055f, 0.085f, 8, 14); bone(0.75f); for (s in intArrayOf(-1, 1)) ball(s * 0.085f, 0.035f, 0.24f, 0.030f, 0.022f, 0.030f, 5, 8); pop() },
        k("fossil2") { slab(403); push(); move(0f, 0.228f, 0f); bone(); rod(-0.24f, 0f, 0f, 0.20f, 0f, 0f, 0.016f, 0.020f); for (i in 0..7) { val x = -0.14f + i * 0.042f; val h = 0.10f * sin((i + 1.4f) / 9.4f * PI_F); for (s in intArrayOf(-1, 1)) rod(x, 0f, 0f, x - 0.045f, -0.004f, s * h, 0.010f, 0.006f, 6) }; ball(0.235f, 0f, 0f, 0.085f, 0.038f, 0.070f, 8, 12); bone(0.62f); ball(0.255f, 0.032f, 0.012f, 0.018f, 0.012f, 0.018f, 5, 8); bone(); for (s in intArrayOf(-1, 1)) for (j in 0..2) rod(-0.23f, 0f, 0f, -0.32f + 0.012f * j, -0.004f, s * (0.115f - 0.040f * j), 0.012f, 0.007f, 6); pop() },
        k("fossil3") { slab(404); push(); move(0f, 0.226f, 0f); bone(0.92f); rod(0f, 0f, 0.29f, 0.03f, 0f, -0.27f, 0.015f, 0.007f); for (i in 0..8) { val z = 0.20f - i * 0.052f; val l = 0.20f * (1f - i / 10.5f) * (if (i == 0) 0.75f else 1f); for (s in intArrayOf(-1, 1)) at(0.003f * i, 0f, z, ry = s * (90f - 34f) + 180f) { bone(0.84f + 0.08f * (i % 2)); ball(0f, 0f, l * 0.52f, 0.020f, 0.013f, l * 0.52f, 5, 8) } }; pop() },
        k("fossil4") { slab(405); push(); move(0f, 0.215f, 0f); bone(); for (i in 0..4) at(0f, 0f, 0f, ry = i * 72f) { worm(floatArrayOf(0f, 0.01f, 0.02f, 0f, 0.012f, 0.14f, 0.015f, 0f, 0.29f), 0.062f, 0.022f, 9); bone(0.78f); for (j in 0..5) ball(0f, 0.062f - 0.006f * j, 0.06f + 0.036f * j, 0.012f, 0.008f, 0.010f, 4, 6); bone() }; ball(0f, 0.02f, 0f, 0.075f, 0.055f, 0.075f, 7, 12); pop() }
    )
    // ------------------------------------------------------------------ le mineur, par morceaux
    private val HERO = listOf(
        k("torso") {   // (l'origine : le bassin)
            c(TROUSERS).mt(Mat.CLOTH, 0.05f); ball(0f, 0f, 0f, 0.185f, 0.125f, 0.160f, 9, 16)
            push(); size(1f, 1f, 0.86f); c(TEAL).mt(Mat.CLOTH, 0.06f); pot(0.185f, 0.01f, 0.208f, 0.06f, 0.212f, 0.16f, 0.192f, 0.27f, 0.150f, 0.355f, 0.090f, 0.40f, 0f, 0.41f, seg = 20)
            fun body(y: Float) = if (y < 0.06f) 0.200f + (0.06f - y) * 0.22f else if (y < 0.16f) 0.212f else 0.212f - (y - 0.16f) * 0.20f
            c(LEATHERC).mt(Mat.LEATHER, 0.28f); wrap(-0.150f, 0.285f, -58f, 58f, 0.022f, 7, 12) { y, a -> body(y) - 0.02f * abs(a) * (if (y > 0.18f) 1.0f else 0f) }; c(0x6E3519); ring(0f, 0.075f, 0f, 0.213f, 0.020f, 0.030f, 24, 6); pop()
            c(BRASS).mt(Mat.METAL, 0.6f); box(0f, 0.076f, 0.212f, 0.036f, 0.034f, 0.012f, 0.010f); c(0x6E3519).mt(Mat.LEATHER, 0.25f); box(0f, 0.076f, 0.222f, 0.018f, 0.017f, 0.008f, 0.004f)
            c(0x7A3E1E).mt(Mat.LEATHER, 0.25f); for (s in intArrayOf(-1, 1)) worm(floatArrayOf(s * 0.105f, 0.27f, 0.155f, s * 0.115f, 0.34f, 0.105f, s * 0.115f, 0.385f, 0.02f, s * 0.115f, 0.35f, -0.08f, s * 0.12f, 0.24f, -0.165f), 0.022f, seg = 7)
            c(0x8A5C3A).mt(Mat.LEATHER, 0.22f); box(0f, 0.200f, -0.235f, 0.125f, 0.125f, 0.070f, 0.040f); c(0x7A3E1E); box(0f, 0.265f, -0.245f, 0.130f, 0.065f, 0.074f, 0.036f); c(BRASS).mt(Mat.METAL, 0.6f); box(0f, 0.205f, -0.318f, 0.022f, 0.026f, 0.010f, 0.008f)
            c(0x9C5A44).mt(Mat.CLOTH, 0.05f); at(0f, 0.360f, -0.225f, rz = -90f) { log(0f, -0.150f, 0f, 0.058f, 0.30f, bevel = 0.02f, seg = 14) }; c(0x6E3519).mt(Mat.LEATHER, 0.25f); for (s in intArrayOf(-1, 1)) at(s * 0.075f, 0.360f, -0.225f, rz = -90f) { ring(0f, 0f, 0f, 0.058f, 0.009f, 0.014f, 14, 5) }
            c(0x8A5C3A).mt(Mat.LEATHER, 0.22f); box(0.205f, 0.02f, 0.04f, 0.040f, 0.058f, 0.060f, 0.022f)
            c(SCARF).mt(Mat.CLOTH, 0.05f); ring(0f, 0.385f, 0.005f, 0.112f, 0.045f, 0.038f, 20, 8); at(0f, 0.355f, 0.150f, rx = 12f) { ball(0f, 0f, 0f, 0.034f, 0.030f, 0.028f, 6, 10); for (s in intArrayOf(-1, 1)) at(0f, 0f, 0.004f, rz = s * 24f) { box(0f, -0.065f, 0f, 0.028f, 0.050f, 0.012f, 0.010f, 0.6f, 1f) } }
        },
        k("head") {    // (l'origine : la base du cou)
            c(SKINC).mt(Mat.SKIN, 0.22f); ball(0f, 0.225f, 0f, 0.235f, 0.222f, 0.220f, 14, 22); for (s in intArrayOf(-1, 1)) { ball(s * 0.232f, 0.205f, -0.005f, 0.036f, 0.056f, 0.044f, 7, 10); c(0xE59A78).mt(Mat.SKIN, 0.2f); ball(s * 0.250f, 0.205f, 0.012f, 0.018f, 0.032f, 0.026f, 6, 8); c(SKINC).mt(Mat.SKIN, 0.22f) }
            ball(0f, 0.178f, 0.222f, 0.033f, 0.027f, 0.030f, 7, 10); c(0xEB9576).mt(Mat.SKIN, 0.15f); for (s in intArrayOf(-1, 1)) ball(s * 0.128f, 0.150f, 0.158f, 0.044f, 0.032f, 0.030f, 6, 10)
            c(0x7A3426).mt(Mat.SKIN, 0.1f); at(0f, 0.152f, 0.2035f, rx = 14f) { arc(0f, 0f, 0f, 0.050f, 215f, 325f, 0.0075f, 9, 6) }
            c(HAIR).mt(Mat.CLOTH, 0.15f); ball(0f, 0.245f, -0.035f, 0.240f, 0.215f, 0.215f, 10, 18); for (s in intArrayOf(-1, 1)) { ball(s * 0.205f, 0.265f, 0.055f, 0.042f, 0.075f, 0.045f, 7, 9); at(s * 0.085f, 0.268f, 0.212f, rz = s * -10f) { box(0f, 0f, 0f, 0.038f, 0.0105f, 0.012f, 0.009f) } }
            for (j in 0..4) at(-0.10f + j * 0.05f, 0.085f + 0.012f * (j % 2), -0.185f, rx = 28f) { ball(0f, 0f, 0f, 0.035f, 0.060f, 0.030f, 6, 8) }
            at(0f, 0.300f, 0f, rx = -5f) {
                c(COPPER).mt(Mat.METAL, 0.40f); pot(0.266f, 0.020f, 0.272f, 0.060f, 0.262f, 0.130f, 0.225f, 0.200f, 0.155f, 0.252f, 0.075f, 0.276f, 0f, 0.282f, seg = 28)
                pot(0.262f, 0.018f, 0.318f, -0.010f, 0.330f, -0.004f, 0.326f, 0.010f, 0.270f, 0.040f, seg = 28); c(COPPER, 0.72f).mt(Mat.METAL, 0.36f); pot(0.318f, -0.010f, 0.225f, 0.004f, seg = 24)
                at(0f, 0f, 0f, ry = 90f) { c(COPPER, 0.80f).mt(Mat.METAL, 0.40f); val m = 16; worm(FloatArray((m + 1) * 3).also { for (i in 0..m) { val t = (8f + 164f * i / m) * PI_F / 180f; it[i * 3] = cos(t) * 0.268f; it[i * 3 + 1] = 0.030f + sin(t) * 0.252f; it[i * 3 + 2] = 0f } }, 0.017f, seg = 7) }
                c(0xC08A58).mt(Mat.METAL, 0.55f); for (j in 0 until 10) { val a = j * TWO_PI / 10f + 0.31f; ball(sin(a) * 0.274f, 0.052f, cos(a) * 0.274f, 0.0145f, lat = 5, lon = 8) }
                c(0x5A3220).mt(Mat.LEATHER, 0.25f); box(0f, 0.105f, 0.268f, 0.060f, 0.060f, 0.020f, 0.016f)
                along(0f, 0.110f, 0.268f) { iron(0.9f); pot(0f, 0f, 0.060f, 0f, 0.070f, 0.02f, 0.080f, 0.075f, 0.092f, 0.095f, 0.092f, 0.112f, 0.074f, 0.112f, 0.070f, 0.098f, seg = 20); c(0xFFF2CC).mt(Mat.LAMP).lit(1f); pot(0.074f, 0.100f, 0.050f, 0.112f, 0f, 0.116f, seg = 18) }
            }
        },
        k("eyes") { for (s in intArrayOf(-1, 1)) { c(0x1C1410).mt(Mat.SKIN, 0.75f); ball(s * 0.085f, 0f, 0f, 0.030f, 0.042f, 0.016f, 8, 12); c(0xFFFFFF).mt(Mat.PAINT, 0.1f).lit(0.12f); ball(s * 0.085f + 0.010f, 0.017f, 0.013f, 0.0095f, 0.011f, 0.006f, 5, 7) } },
        k("uparm") { c(TEAL).mt(Mat.CLOTH, 0.06f); ball(0f, -0.005f, 0f, 0.074f, 0.070f, 0.072f, 8, 12); rod(0f, 0f, 0f, 0f, -0.165f, 0f, 0.066f, 0.060f, 12) },
        k("loarm") { c(TEAL).mt(Mat.CLOTH, 0.06f); rod(0f, 0f, 0f, 0f, -0.060f, 0f, 0.060f, 0.062f, 12); c(SCARF).mt(Mat.CLOTH, 0.05f); ring(0f, -0.080f, 0f, 0.046f, 0.024f, 0.026f, 16, 8); c(SKINC).mt(Mat.SKIN, 0.22f); rod(0f, -0.080f, 0f, 0f, -0.140f, 0f, 0.040f, 0.036f, 10); ball(0f, -0.185f, 0.004f, 0.050f, 0.054f, 0.052f, 8, 12); ball(0.034f, -0.170f, 0.034f, 0.020f, 0.032f, 0.020f, 6, 8) },
        k("leg") { c(TROUSERS).mt(Mat.CLOTH, 0.05f); rod(0f, -0.02f, 0f, 0f, -0.175f, 0.006f, 0.092f, 0.082f, 14); c(TROUSERS, 0.88f); ring(0f, -0.205f, 0.006f, 0.066f, 0.024f, 0.020f, 16, 7) },
        k("boot") {    // (l'origine : la cheville ; la semelle est à y = -0,15)
            c(BOOTS).mt(Mat.LEATHER, 0.28f); pot(0.074f, -0.10f, 0.078f, -0.02f, 0.084f, 0.035f, 0.070f, 0.040f, seg = 16); ball(0f, -0.085f, 0.055f, 0.086f, 0.060f, 0.120f, 9, 14); c(BOOTS, 1.35f); ring(0f, 0.028f, 0f, 0.076f, 0.014f, 0.016f, 16, 6)
            c(0x2A1E18).mt(Mat.LEATHER, 0.15f); push(); move(0f, -0.133f, 0.040f); size(1f, 1f, 1.62f); log(0f, -0.018f, 0f, 0.088f, 0.034f, seg = 18); pop(); c(BRASS).mt(Mat.METAL, 0.5f); for (s in intArrayOf(-1, 1)) ball(s * 0.030f, -0.030f, 0.074f, 0.010f, lat = 4, lon = 7)
        }
    )
    // ------------------------------------------------------------------ les outils : le corps, puis la partie qui frappe ou qui tourne
    private val GEAR = listOf(
        k("tool0") {
            c(0xC98A2C).mt(Mat.PAINT, 0.30f); along(0f, 0f, 0f) { pot(0f, -0.06f, 0.050f, -0.06f, 0.066f, -0.03f, 0.066f, 0.17f, 0.054f, 0.21f, 0.046f, 0.27f, 0f, 0.27f, seg = 16) }; iron(); along(0f, 0f, 0f) { for (z in floatArrayOf(0.0f, 0.10f)) pot(0.066f, z, 0.074f, z + 0.006f, 0.074f, z + 0.024f, 0.066f, z + 0.03f, seg = 16); pot(0.046f, 0.25f, 0.056f, 0.26f, 0.056f, 0.30f, 0.030f, 0.31f, seg = 14) }
            c(0x7A7068).mt(Mat.IRON, 0.55f); at(0f, 0f, -0.085f, rz = -90f) { log(0f, -0.17f, 0f, 0.022f, 0.34f, seg = 10) }; box(0f, 0f, -0.065f, 0.040f, 0.032f, 0.030f, 0.012f); grip(-0.115f, 0f, -0.085f, 0.055f); grip(0.115f, 0f, -0.085f, 0.055f)
            c(BRASS).mt(Mat.METAL, 0.6f); along(0f, 0.070f, 0.02f) { log(0f, 0f, 0f, 0.024f, 0.11f, seg = 10) }
        },
        k("tip0") { c(0xA29A90).mt(Mat.IRON, 0.75f); along(0f, 0f, 0f) { pot(0f, 0.24f, 0.022f, 0.24f, 0.024f, 0.42f, 0.030f, 0.44f, 0.026f, 0.50f, 0f, 0.57f, seg = 8, crease = 0.9f) } },
        k("tool1") {
            c(0xA63A2A).mt(Mat.PAINT, 0.32f); box(0f, 0f, 0.055f, 0.082f, 0.090f, 0.150f, 0.045f); c(0x3C3632).mt(Mat.IRON, 0.4f); for (j in 0..3) box(0f, 0.092f, -0.03f + j * 0.05f, 0.055f, 0.007f, 0.012f, 0.005f); along(0f, 0f, 0.20f) { pot(0.062f, -0.01f, 0.068f, 0.02f, 0.048f, 0.07f, 0f, 0.07f, seg = 16) }
            c(0x7A7068).mt(Mat.IRON, 0.55f); at(0f, 0f, -0.10f, rz = -90f) { log(0f, -0.18f, 0f, 0.022f, 0.36f, seg = 10) }; box(0f, 0f, -0.095f, 0.05f, 0.040f, 0.035f, 0.014f); grip(-0.120f, 0f, -0.10f, 0.058f); grip(0.120f, 0f, -0.10f, 0.058f); c(BRASS).mt(Mat.METAL, 0.6f); for (s in intArrayOf(-1, 1)) ball(s * 0.080f, 0.02f, 0.06f, 0.018f, lat = 5, lon = 9)
        },
        k("tip1") { c(0x9A948C).mt(Mat.IRON, 0.75f); along(0f, 0f, 0f) { pot(0f, 0.24f, 0.026f, 0.24f, 0.024f, 0.56f, 0f, 0.66f, seg = 10) }; c(0xC2BAB0).mt(Mat.IRON, 0.8f); helix(0.27f, 0.62f, 0.036f, 0.018f, 0.013f, 4f) },
        k("tool2") {
            for (s in intArrayOf(-1, 1)) { c(COPPER).mt(Mat.METAL, 0.6f); along(s * 0.062f, 0f, 0f) { pot(0f, -0.10f, 0.050f, -0.10f, 0.062f, -0.07f, 0.062f, 0.18f, 0.050f, 0.21f, 0f, 0.22f, seg = 16) }; iron(); along(s * 0.062f, 0f, 0f) { for (z in floatArrayOf(-0.05f, 0.13f)) pot(0.062f, z, 0.070f, z + 0.006f, 0.070f, z + 0.026f, 0.062f, z + 0.032f, seg = 16) } }
            iron(0.9f); box(0f, 0f, 0.235f, 0.110f, 0.062f, 0.045f, 0.022f); c(0x7A7068).mt(Mat.IRON, 0.55f); at(0f, 0f, -0.135f, rz = -90f) { log(0f, -0.21f, 0f, 0.025f, 0.42f, seg = 10) }; box(0f, 0f, -0.115f, 0.085f, 0.036f, 0.032f, 0.014f); grip(-0.150f, 0f, -0.135f, 0.060f); grip(0.150f, 0f, -0.135f, 0.060f); c(BRASS).mt(Mat.METAL, 0.65f); at(0f, 0.075f, 0.03f) { ball(0f, 0f, 0f, 0.040f, 0.024f, 0.040f, 7, 12) }
        },
        k("tip2") { c(0xA8A096).mt(Mat.IRON, 0.75f); along(0f, 0f, 0f) { pot(0f, 0.26f, 0.036f, 0.26f, 0.036f, 0.44f, 0f, 0.45f, seg = 10) }; at(0f, 0f, 0.53f) { box(0f, 0f, 0f, 0.105f, 0.030f, 0.095f, 0.012f) }; at(0f, 0f, 0.655f) { cut(floatArrayOf(-0.105f, -0.03f, 0.105f, -0.03f, 0.105f, 0.03f, -0.105f, 0.03f), 0.045f, 0.028f) } },
        k("tool3") {
            c(0x3E7F8C).mt(Mat.PAINT, 0.32f); along(0f, 0f, 0f) { pot(0f, -0.10f, 0.080f, -0.10f, 0.112f, -0.06f, 0.115f, 0.14f, 0.100f, 0.17f, 0f, 0.17f, seg = 20) }; c(BRASS).mt(Mat.METAL, 0.6f); along(0f, 0f, 0f) { for (z in floatArrayOf(-0.03f, 0.095f)) pot(0.114f, z, 0.124f, z + 0.006f, 0.124f, z + 0.026f, 0.114f, z + 0.032f, seg = 20) }; iron(); along(0f, 0f, 0f) { pot(0.095f, 0.165f, 0.080f, 0.20f, 0.060f, 0.23f, 0f, 0.23f, seg = 16) }
            c(0x7A7068).mt(Mat.IRON, 0.55f); for (s in intArrayOf(-1, 1)) worm(floatArrayOf(s * 0.09f, 0f, -0.06f, s * 0.17f, 0f, -0.08f, s * 0.19f, 0f, -0.15f), 0.022f); at(0f, 0f, -0.155f, rz = -90f) { log(0f, -0.21f, 0f, 0.022f, 0.42f, seg = 10) }; grip(-0.135f, 0f, -0.155f, 0.058f); grip(0.135f, 0f, -0.155f, 0.058f); at(0f, 0.115f, 0.03f) { c(0xE8E0D0).mt(Mat.PAINT, 0.2f); log(0f, 0f, 0f, 0.040f, 0.022f, seg = 12) }
        },
        k("tip3") { cone(0.155f, 0.24f, 0.66f, 3.2f) },
        k("tool4") { digger() }, k("tip4") { drum() },
        k("mwheel") { at(0f, 0f, 0f, rz = -90f) { c(0x2E2824).mt(Mat.LEATHER, 0.12f); pot(0.10f, -0.075f, 0.165f, -0.075f, 0.195f, -0.05f, 0.195f, 0.05f, 0.165f, 0.075f, 0.10f, 0.075f, seg = 22); for (j in 0 until 14) at(0f, 0f, 0f, ry = j * 360f / 14f) { box(0f, 0f, 0.198f, 0.020f, 0.066f, 0.014f, 0.006f) }; c(0xC98A2C).mt(Mat.PAINT, 0.3f); pot(0.118f, 0.05f, 0.10f, 0.082f, 0.04f, 0.086f, 0f, 0.09f, seg = 16); pot(0f, -0.06f, 0.118f, -0.05f, seg = 16); c(BRASS).mt(Mat.METAL, 0.6f); for (j in 0..4) { val a = j * TWO_PI / 5f; ball(cos(a) * 0.075f, 0.084f, sin(a) * 0.075f, 0.012f, lat = 4, lon = 7) } } }
    )
    private fun Clay.cone(rad: Float, z0: Float, z1: Float, turns: Float) { c(0x8E8880).mt(Mat.IRON, 0.7f); along(0f, 0f, 0f) { pot(0f, z0 - 0.02f, rad * 0.9f, z0 - 0.02f, rad, z0 + 0.01f, rad * 0.14f, z1 - 0.02f, 0f, z1, seg = 20) }; c(0xC4BCB0).mt(Mat.IRON, 0.8f); helix(z0 + 0.03f, z1 - 0.05f, rad * 0.99f, rad * 0.22f, rad * 0.13f, turns) }
    /** La petite foreuse : on la conduit assis. Le tambour tourne à part ([tip4]), les roues aussi. */
    private fun Clay.digger() {
        val y = 0xC98A2C; c(y).mt(Mat.PAINT, 0.30f); box(0f, 0.300f, 0.00f, 0.300f, 0.075f, 0.50f, 0.045f); box(0f, 0.450f, -0.420f, 0.270f, 0.150f, 0.170f, 0.060f, 0.92f, 0.86f); c(0x3C3632).mt(Mat.IRON, 0.4f); for (j in 0..3) box(0f, 0.40f + j * 0.05f, -0.586f + 0.006f * j, 0.18f, 0.012f, 0.012f, 0.006f)
        iron(); at(0.19f, 0.58f, -0.44f) { log(0f, 0f, 0f, 0.030f, 0.24f, seg = 12); log(0f, 0.23f, 0f, 0.040f, 0.04f, seg = 12) }; for (z in floatArrayOf(-0.34f, 0.34f)) at(0f, 0.195f, z, rz = -90f) { log(0f, -0.33f, 0f, 0.035f, 0.66f, seg = 10) }
        c(0x7A3E1E).mt(Mat.LEATHER, 0.28f); box(0f, 0.415f, -0.10f, 0.165f, 0.045f, 0.150f, 0.035f); at(0f, 0.56f, -0.265f, rx = -10f) { box(0f, 0f, 0f, 0.165f, 0.150f, 0.038f, 0.032f) }
        iron(1.1f); for (s in intArrayOf(-1, 1)) worm(floatArrayOf(s * 0.27f, 0.36f, -0.30f, s * 0.27f, 1.18f, -0.30f, s * 0.26f, 1.26f, -0.24f, 0f, 1.28f, -0.22f), 0.024f, seg = 8)
        c(y, 0.9f).mt(Mat.PAINT, 0.30f); box(0f, 0.405f, 0.385f, 0.250f, 0.080f, 0.110f, 0.045f, 0.9f, 0.8f); iron(1.2f); for (s in intArrayOf(-1, 1)) { rod(s * 0.075f, 0.46f, 0.32f, s * 0.115f, 0.640f, 0.225f, 0.013f); c(0x3A2A22).mt(Mat.LEATHER, 0.2f); ball(s * 0.115f, 0.650f, 0.220f, 0.030f, lat = 6, lon = 10); iron(1.2f) }
        for (s in intArrayOf(-1, 1)) { c(0x6C6660).mt(Mat.IRON, 0.5f); at(s * 0.375f, 0.300f, 0.60f, rx = -6f) { box(0f, 0f, 0f, 0.030f, 0.055f, 0.250f, 0.018f) }; along(s * 0.170f, 0.430f, 0.475f) { iron(); pot(0f, 0f, 0.045f, 0f, 0.060f, 0.05f, 0.060f, 0.065f, 0.048f, 0.065f, seg = 14); c(0xFFF2CC).mt(Mat.LAMP).lit(0.8f); pot(0.048f, 0.055f, 0f, 0.066f, seg = 14) } }
        c(0x6C6660).mt(Mat.IRON, 0.5f); at(0f, 0.310f, 0.560f, rz = -90f) { log(0f, -0.36f, 0f, 0.030f, 0.72f, seg = 10) }
    }
    /** Le tambour à dents, autour de x. */
    private fun Clay.drum() { at(0f, 0f, 0f, rz = -90f) { c(0x7C746A).mt(Mat.IRON, 0.6f); pot(0f, -0.34f, 0.15f, -0.34f, 0.175f, -0.31f, 0.175f, 0.31f, 0.15f, 0.34f, 0f, 0.34f, seg = 20); c(0xC98A2C).mt(Mat.PAINT, 0.3f); for (y in floatArrayOf(-0.2f, 0f, 0.2f)) pot(0.174f, y - 0.03f, 0.185f, y - 0.02f, 0.185f, y + 0.02f, 0.174f, y + 0.03f, seg = 20); for (j in 0..5) for (i in 0..5) at(0f, -0.27f + 0.108f * j, 0f, ry = i * 60f + j * 22f) { at(0f, 0f, 0.170f, rx = 68f) { c(0xC4BCB0).mt(Mat.IRON, 0.8f); pot(0.036f, 0f, 0.028f, 0.05f, 0f, 0.105f, seg = 7) } } } }

    // (la roche mère en dernier : ce qui la cache est déjà dessiné, elle ne coûte rien dessous)
    override val ALL: List<BallKind> = (STONES + SCENERY + HAUL + FOSSIL + HERO + GEAR + MineBones.KINDS + SOLID).also { l -> l.forEachIndexed { i, k -> k.index = i } }
    private val byId = ALL.associateBy { it.id }
    override operator fun get(id: String): BallKind = byId.getValue(id)
    fun ix(id: String) = byId.getValue(id).index
    fun many(id: String, n: Int) = IntArray(n) { ix("$id$it") }

    @Volatile var ready = false; private set
    /** Modèle tout (une fois par processus, hors du fil principal). */
    @Synchronized fun build() {
        if (ready) return
        val pool = java.util.concurrent.Executors.newFixedThreadPool(3); ALL.map { k -> pool.submit { k.build(); if (k.far.count == 0) k.far = k.near; if (k.mini.count == 0) k.mini = k.far } }.forEach { it.get() }; pool.shutdown(); ready = true
    }
}
