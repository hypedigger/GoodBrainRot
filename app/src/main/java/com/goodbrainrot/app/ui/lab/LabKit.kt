package com.goodbrainrot.app.ui.lab

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// « Le petit laboratoire » — de quoi façonner les objets (calcul pur, rien d'Android).
//
// Unité : le décimètre. L'établi est à y = 0, le fond vers -z, l'enfant vers +z. Chaque pièce est un drap de points ; les
// normales sont calculées à la fin de la pièce, en gardant vives les arêtes plus fermées que [Shaper.crease].
// ===========================================================================
internal const val TAU = (2 * PI).toFloat()
internal fun sn(a: Float) = sin(a.toDouble()).toFloat()
internal fun cs(a: Float) = cos(a.toDouble()).toFloat()
internal fun mixf(a: Float, b: Float, t: Float) = a + (b - a) * t
internal fun sat(x: Float) = if (x < 0f) 0f else if (x > 1f) 1f else x
internal fun ss(a: Float, b: Float, x: Float): Float { val t = sat((x - a) / (b - a)); return t * t * (3f - 2f * t) }
/** Hasard fixe : toujours le même pour [i] et [k]. */
internal fun rnd(i: Int, k: Int = 0): Float { var h = i * 374761393 + k * 668265263 + 0x5bd1e995; h = (h xor (h ushr 13)) * 1274126177; h = h xor (h ushr 16); return (h ushr 8) / 16777216f }
internal fun noise(x: Float, y: Float, s: Int = 0): Float {
    val i = floor(x).toInt(); val j = floor(y).toInt(); val a = x - i; val b = y - j; val u = a * a * (3 - 2 * a); val v = b * b * (3 - 2 * b)
    fun g(p: Int, q: Int) = rnd(p * 7919 + s * 131, q)
    return mixf(mixf(g(i, j), g(i + 1, j), u), mixf(g(i, j + 1), g(i + 1, j + 1), u), v) * 2f - 1f
}
internal fun fbm(x: Float, y: Float, oct: Int, s: Int = 0): Float { var r = 0f; var a = 0.5f; var f = 1f; for (o in 0 until oct) { r += a * noise(x * f + o * 17.3f, y * f - o * 9.1f, s + o); a *= 0.5f; f *= 2.03f }; return r }

/** Un objet prêt à dessiner : 32 octets par point (place, normale, trame, couleur + creux, matière). */
internal class Mesh(val v: ByteBuffer, val i: ByteBuffer, val nv: Int, val ni: Int, val lo: FloatArray, val hi: FloatArray) {
    var vao = 0; var gen = -1; /** Ses deux tampons sur la carte ; la dernière image où il a servi. */ val buf = IntArray(2); var used = 0
    /** La recette, pour en refaire un plus léger ([small]) : environ moitié moins de facettes. */
    var recipe: (Shaper.() -> Unit)? = null; var offs: List<Float> = emptyList(); @Volatile var small: Mesh? = null; private var asked = false
    /** Le plus léger s'il est prêt ; sinon le demande, et sert le plein en attendant. */
    fun light(): Mesh { small?.let { return it }; if (!asked && recipe != null) { asked = true; MAKER.execute { small = thin() } }; return this }
    private fun thin(): Mesh { val f = recipe ?: return this; val s = Shaper(FINE, offs); s.f(); val m = s.build(); return if (m.ni < ni) m else this }
    companion object {
        const val STRIDE = 32; private const val FINE = 0.70f
        /** Un seul fil, qui s'éteint tout seul quand il n'a plus rien à façonner. */
        private val MAKER = java.util.concurrent.ThreadPoolExecutor(1, 1, 2L, java.util.concurrent.TimeUnit.SECONDS, java.util.concurrent.LinkedBlockingQueue()) { r -> Thread(r, "lab-thin").apply { isDaemon = true; priority = Thread.MIN_PRIORITY + 1 } }.apply { allowCoreThreadTimeOut(true) }
    }
}

/** Les matières : le numéro est celui de l'image dans la planche. */
internal object Mat { const val WOOD = 0; const val STEEL = 1; const val ROCK = 2; const val FOAM = 3; const val FIBRE = 4; const val CLAY = 5; const val DUST = 6; const val MOSS = 7
    val FILES = arrayOf("wood", "steel", "rock", "foam", "fibre", "clay", "dust", "moss") }

/** [fine] : 1, ou moins pour un modèle plus léger ; [again] : les décalages de trame du modèle plein, pour que les veines du bois tombent au même endroit. */
internal class Shaper(private val fine: Float = 1f, private val again: List<Float>? = null) {
    val offs = ArrayList<Float>()
    /** Nombre de facettes : [n] pour le modèle plein, moins pour le léger, jamais sous [least]. */
    fun cut(n: Int, least: Int, k: Float = fine): Int = if (fine >= 1f) n else min(n, max(least, (n * k + 0.5f).toInt()))
    private var pv = FloatArray(3 * 4096); private var pu = FloatArray(2 * 4096); private var pc = IntArray(4096); private var pa = FloatArray(4096); private var np = 0
    private var tr = IntArray(3 * 8192); private var nt = 0
    private var ov = ByteBuffer.allocateDirect(32 * 8192).order(ByteOrder.nativeOrder()); private var oi = ByteBuffer.allocateDirect(4 * 24576).order(ByteOrder.nativeOrder()); private var nv = 0; private var ni = 0
    private val lo = floatArrayOf(1e9f, 1e9f, 1e9f); private val hi = floatArrayOf(-1e9f, -1e9f, -1e9f)
    // ---- place : trois axes et une origine
    private val m = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f)
    fun <T> keep(f: () -> T): T { val s = m.clone(); val r = f(); s.copyInto(m); return r }
    fun move(x: Float, y: Float, z: Float) { for (k in 0..2) m[9 + k] += m[k] * x + m[3 + k] * y + m[6 + k] * z }
    fun scale(x: Float, y: Float = x, z: Float = x) { for (k in 0..2) { m[k] *= x; m[3 + k] *= y; m[6 + k] *= z } }
    private fun rot(a: Int, b: Int, t: Float) { val c = cs(t); val s = sn(t); for (k in 0..2) { val x = m[a + k]; val y = m[b + k]; m[a + k] = x * c + y * s; m[b + k] = y * c - x * s } }
    fun rotX(t: Float) = rot(3, 6, t); fun rotY(t: Float) = rot(6, 0, t); fun rotZ(t: Float) = rot(0, 3, t)
    // ---- matière
    var rgb = 0xFFFFFF; var layer = Mat.DUST; var rough = 0.6f; var metal = 0f; var bump = 0.4f; var crease = 0.72f
    /** Répétitions de la trame par décimètre. */
    var tile = 1f
    /** Ombre des creux, selon la place dans l'objet. */
    var ao: ((Float, Float, Float) -> Float)? = null
    /** Couleur selon la place (remplace [rgb]). */
    var paint: ((Float, Float, Float) -> Int)? = null
    fun look(rgb: Int, layer: Int, rough: Float, metal: Float = 0f, bump: Float = 0.4f, tile: Float = 1f) { this.rgb = rgb; this.layer = layer; this.rough = rough; this.metal = metal; this.bump = bump; this.tile = tile; paint = null }

    fun point(x: Float, y: Float, z: Float, u: Float, v: Float): Int {
        if (np * 3 + 3 > pv.size) { pv = pv.copyOf(pv.size * 2); pu = pu.copyOf(pu.size * 2); pc = pc.copyOf(pc.size * 2); pa = pa.copyOf(pa.size * 2) }
        val o = np * 3; for (k in 0..2) pv[o + k] = m[k] * x + m[3 + k] * y + m[6 + k] * z + m[9 + k]; pu[np * 2] = u * tile; pu[np * 2 + 1] = v * tile; pc[np] = paint?.invoke(x, y, z) ?: rgb; pa[np] = ao?.invoke(x, y, z) ?: 1f; return np++
    }
    /** Numéro du prochain point. */
    val here: Int get() = np
    fun tri(a: Int, b: Int, c: Int) { if (nt * 3 + 3 > tr.size) tr = tr.copyOf(tr.size * 2); tr[nt * 3] = a; tr[nt * 3 + 1] = b; tr[nt * 3 + 2] = c; nt++ }
    fun quad(a: Int, b: Int, c: Int, d: Int) { tri(a, b, c); tri(a, c, d) }

    /** Un drap de [nu] x [nv] cases ; [f] remplit place (0..2) et trame (3..4). Vu de face : u va à droite, v monte. */
    fun sheet(nu: Int, nv: Int, close: Boolean = true, f: (u: Float, v: Float, o: FloatArray) -> Unit) {
        val o = FloatArray(5); val b = np; for (j in 0..nv) for (i in 0..nu) { f(i / nu.toFloat(), j / nv.toFloat(), o); point(o[0], o[1], o[2], o[3], o[4]) }
        for (j in 0 until nv) for (i in 0 until nu) { val a = b + j * (nu + 1) + i; quad(a, a + 1, a + nu + 2, a + nu + 1) }
        if (close) done()
    }
    /** Pièce tournée : [p] = rayon, hauteur, … du bas vers le haut par l'extérieur. [wob] déforme le rayon. */
    fun lathe(vararg p: Float, seg: Int = 40, least: Int = 16, wob: ((a: Float, y: Float) -> Float)? = null) = turn(p, cut(seg, least, fine * fine), wob)
    private fun turn(p: FloatArray, seg: Int, wob: ((a: Float, y: Float) -> Float)?) {
        val n = p.size / 2; val len = FloatArray(n); var rm = 0.01f; for (k in 1 until n) { len[k] = len[k - 1] + sqrt((p[2 * k] - p[2 * k - 2]).let { it * it } + (p[2 * k + 1] - p[2 * k - 1]).let { it * it }) }; for (k in 0 until n) rm = max(rm, p[2 * k])
        val round = max(1f, floor(TAU * rm * tile + 0.5f)) / tile; val b = np
        for (j in 0 until n) for (i in 0..seg) { val a = i * TAU / seg; val r = p[2 * j] * (wob?.invoke(a, p[2 * j + 1]) ?: 1f); point(sn(a) * r, p[2 * j + 1], cs(a) * r, i / seg.toFloat() * round, len[j]) }
        for (j in 0 until n - 1) for (i in 0 until seg) { val a = b + j * (seg + 1) + i; if (p[2 * j] < 1e-5f) tri(a, a + seg + 2, a + seg + 1) else if (p[2 * j + 2] < 1e-5f) tri(a, a + 1, a + seg + 1) else quad(a, a + 1, a + seg + 2, a + seg + 1) }
        done()
    }
    /** Bloc aux arêtes arrondies, posé au milieu. Le fil du bois suit le plus long côté. */
    fun box(w: Float, h: Float, d: Float, r: Float = 0.02f, fine: Int = 3, warp: ((FloatArray) -> Unit)? = null) {
        val nr = if (warp == null) cut(fine, 1, 0.67f) else fine; val s = floatArrayOf(w / 2, h / 2, d / 2); val rr = min(r, min(s[0], min(s[1], s[2])) * 0.999f); val o = FloatArray(3); val long = if (w >= h && w >= d) 0 else if (h >= d) 1 else 2; val off = again?.getOrNull(offs.size) ?: rnd(np + nv, 5); offs.add(off)
        for (ax in 0..2) for (sg in intArrayOf(1, -1)) {
            val a = (ax + 1) % 3; val c = (ax + 2) % 3; val cu = cuts(s[a], rr, nr); val cv = cuts(s[c], rr, nr); val b = np
            for (y in cv) for (x in cu) {
                o[ax] = s[ax] * sg; o[a] = x * sg; o[c] = y; val q = FloatArray(3) { o[it].coerceIn(-(s[it] - rr), s[it] - rr) }; var dx = o[0] - q[0]; var dy = o[1] - q[1]; var dz = o[2] - q[2]; val l = max(1e-6f, sqrt(dx * dx + dy * dy + dz * dz)); dx *= rr / l; dy *= rr / l; dz *= rr / l
                val e = floatArrayOf(q[0] + dx, q[1] + dy, q[2] + dz); warp?.invoke(e); val u: Float; val v: Float
                if (long == ax) { u = o[a] * 0.35f; v = o[c] } else if (long == a) { u = o[a]; v = o[c] } else { u = o[c]; v = o[a] }
                point(e[0], e[1], e[2], u + off, v + off * 3.1f + ax * 0.37f)
            }
            val n = cu.size; for (j in 0 until cv.size - 1) for (i in 0 until n - 1) { val p = b + j * n + i; quad(p, p + 1, p + n + 1, p + n) }
        }
        done()
    }
    private fun cuts(h: Float, r: Float, n: Int): FloatArray { val c = FloatArray(2 * n + 2); for (k in 0..n) { val t = k / n.toFloat() * (PI / 4).toFloat(); val x = h - r + r * kotlin.math.tan(t.toDouble()).toFloat(); c[n + 1 + k] = x; c[n - k] = -x }; return c }
    fun ball(rx: Float, ry: Float = rx, rz: Float = rx, seg: Int = 28, wob: ((Float, Float, Float) -> Float)? = null) = sheet(cut(seg, 14), cut(seg, 14) * 2 / 3) { u, v, o ->
        val a = u * TAU; val b = (v - 0.5f) * PI.toFloat(); val x = cs(b) * sn(a); val y = sn(b); val z = cs(b) * cs(a); val k = wob?.invoke(x, y, z) ?: 1f; o[0] = x * rx * k; o[1] = y * ry * k; o[2] = z * rz * k; o[3] = u * max(1f, floor(TAU * rx * tile + 0.5f)) / tile; o[4] = v * PI.toFloat() * ry }
    /** Un fil le long des points [p] (x, y, z, …), adouci ; [r] : rayon selon l'avancée. */
    fun tube(p: FloatArray, seg: Int = 12, steps: Int = 48, loop: Boolean = false, caps: Boolean = true, flat: Float = 1f, r: (Float) -> Float) = pipe(p, cut(seg, 8), cut(steps, 10), loop, caps, flat, r)
    private fun pipe(p: FloatArray, seg: Int, steps: Int, loop: Boolean, caps: Boolean, flat: Float, r: (Float) -> Float) {
        val n = p.size / 3; val c = FloatArray((steps + 1) * 3); for (k in 0..steps) curve(p, n, k / steps.toFloat(), loop, c, k * 3)
        // un repère qui glisse sans se tordre
        var nx = 0f; var ny = 1f; var nz = 0f; val b = np; var run = 0f; val t = FloatArray(3)
        for (k in 0..steps) {
            val a = max(0, k - 1) * 3; val e = min(steps, k + 1) * 3; for (q in 0..2) t[q] = c[e + q] - c[a + q]; if (loop && (k == 0 || k == steps)) for (q in 0..2) t[q] = c[3 + q] - c[(steps - 1) * 3 + q]; nor(t); if (k == 0 && abs(t[1]) > 0.9f) { nx = 1f; ny = 0f }
            val d = nx * t[0] + ny * t[1] + nz * t[2]; nx -= d * t[0]; ny -= d * t[1]; nz -= d * t[2]; val l = 1f / max(1e-6f, sqrt(nx * nx + ny * ny + nz * nz)); nx *= l; ny *= l; nz *= l; val bx = t[1] * nz - t[2] * ny; val by = t[2] * nx - t[0] * nz; val bz = t[0] * ny - t[1] * nx
            if (k > 0) run += sqrt((c[k * 3] - c[k * 3 - 3]).let { it * it } + (c[k * 3 + 1] - c[k * 3 - 2]).let { it * it } + (c[k * 3 + 2] - c[k * 3 - 1]).let { it * it })
            val rr = r(k / steps.toFloat()); val rd = max(1f, floor(TAU * r(0.5f) * tile + 0.5f)) / tile
            for (i in 0..seg) { val an = i * TAU / seg; val x = cs(an) * rr; val y = sn(an) * rr * flat; point(c[k * 3] + nx * x + bx * y, c[k * 3 + 1] + ny * x + by * y, c[k * 3 + 2] + nz * x + bz * y, run, i / seg.toFloat() * rd) }
        }
        for (k in 0 until steps) for (i in 0 until seg) { val a = b + k * (seg + 1) + i; quad(a, a + 1, a + seg + 2, a + seg + 1) }
        if (caps && !loop) for (s in 0..1) { val k = if (s == 0) 0 else steps; val o = b + k * (seg + 1); val cc = point(c[k * 3], c[k * 3 + 1], c[k * 3 + 2], 0f, 0f); for (i in 0 until seg) if (s == 0) tri(cc, o + i + 1, o + i) else tri(cc, o + i, o + i + 1) }
        done()
    }
    private fun curve(p: FloatArray, n: Int, t: Float, loop: Boolean, o: FloatArray, at: Int) {
        val s = t * (if (loop) n else n - 1); val i = min(floor(s).toInt(), (if (loop) n else n - 1) - 1); val f = s - i; fun q(k: Int, c: Int): Float { val j = if (loop) ((k % n) + n) % n else k; return if (j < 0) 2 * p[c] - p[3 + c] else if (j >= n) 2 * p[(n - 1) * 3 + c] - p[(n - 2) * 3 + c] else p[j * 3 + c] }
        for (c in 0..2) { val a = q(i - 1, c); val b = q(i, c); val d = q(i + 1, c); val e = q(i + 2, c); o[at + c] = 0.5f * (2 * b + (d - a) * f + (2 * a - 5 * b + 4 * d - e) * f * f + (3 * b - a - 3 * d + e) * f * f * f) }
    }
    /** Une plaque découpée : contour [xy] (sens direct, vu de +z), épaisseur [d], arêtes cassées de [r]. Le contour doit être étoilé autour de son milieu. */
    fun plate(xy: FloatArray, d: Float, r: Float = 0.01f) {
        val n = xy.size / 2; var cx = 0f; var cy = 0f; for (k in 0 until n) { cx += xy[2 * k]; cy += xy[2 * k + 1] }; cx /= n; cy /= n
        fun ring(z: Float, inn: Float): Int { val b = np; for (k in 0 until n) { val a = (k + n - 1) % n; val c = (k + 1) % n; var tx = xy[2 * c] - xy[2 * a]; var ty = xy[2 * c + 1] - xy[2 * a + 1]; val l = max(1e-6f, sqrt(tx * tx + ty * ty)); tx /= l; ty /= l; point(xy[2 * k] - ty * inn, xy[2 * k + 1] + tx * inn, z, xy[2 * k], xy[2 * k + 1]) }; return b }
        val a = ring(d / 2, r); val b = ring(d / 2 - r, 0f); val c = ring(-d / 2 + r, 0f); val e = ring(-d / 2, r); val f = point(cx, cy, d / 2, cx, cy); val g = point(cx, cy, -d / 2, cx, cy)
        for (k in 0 until n) { val q = (k + 1) % n; tri(f, a + k, a + q); quad(b + k, b + q, a + q, a + k); quad(c + k, c + q, b + q, b + k); quad(e + k, e + q, c + q, c + k); tri(g, e + q, e + k) }
        done()
    }
    private fun nor(t: FloatArray) { val l = 1f / max(1e-9f, sqrt(t[0] * t[0] + t[1] * t[1] + t[2] * t[2])); t[0] *= l; t[1] *= l; t[2] *= l }

    /** Finit la pièce : normales douces, arêtes vives gardées, points rangés. */
    fun done() {
        if (nt == 0) { np = 0; return }
        val weld = HashMap<Long, Int>(np * 2); val id = IntArray(np); var nw = 0
        for (k in 0 until np) { val x = Math.round(pv[k * 3] * 8000f).toLong(); val y = Math.round(pv[k * 3 + 1] * 8000f).toLong(); val z = Math.round(pv[k * 3 + 2] * 8000f).toLong(); val key = (x and 0x1FFFFF) or ((y and 0x1FFFFF) shl 21) or ((z and 0x1FFFFF) shl 42); id[k] = weld.getOrPut(key) { nw++ } }
        val fn = FloatArray(nt * 3); val head = IntArray(nw) { -1 }; val next = IntArray(nt * 3)
        val flip = m[0] * (m[4] * m[8] - m[5] * m[7]) - m[1] * (m[3] * m[8] - m[5] * m[6]) + m[2] * (m[3] * m[7] - m[4] * m[6]) < 0
        for (t in 0 until nt) { if (flip) { val q = tr[t * 3 + 1]; tr[t * 3 + 1] = tr[t * 3 + 2]; tr[t * 3 + 2] = q }
            val a = tr[t * 3] * 3; val b = tr[t * 3 + 1] * 3; val c = tr[t * 3 + 2] * 3; val ux = pv[b] - pv[a]; val uy = pv[b + 1] - pv[a + 1]; val uz = pv[b + 2] - pv[a + 2]; val vx = pv[c] - pv[a]; val vy = pv[c + 1] - pv[a + 1]; val vz = pv[c + 2] - pv[a + 2]
            fn[t * 3] = uy * vz - uz * vy; fn[t * 3 + 1] = uz * vx - ux * vz; fn[t * 3 + 2] = ux * vy - uy * vx; for (e in 0..2) { val w = id[tr[t * 3 + e]]; next[t * 3 + e] = head[w]; head[w] = t * 3 + e } }
        val made = HashMap<Long, Int>(np * 2)
        for (t in 0 until nt) {
            val fx = fn[t * 3]; val fy = fn[t * 3 + 1]; val fz = fn[t * 3 + 2]; val fl = sqrt(fx * fx + fy * fy + fz * fz); if (fl < 1e-12f) continue
            for (e in 0..2) {
                val p = tr[t * 3 + e]; var sx = 0f; var sy = 0f; var sz = 0f; var h = head[id[p]]
                while (h >= 0) { val g = h / 3; val gx = fn[g * 3]; val gy = fn[g * 3 + 1]; val gz = fn[g * 3 + 2]; val gl = sqrt(gx * gx + gy * gy + gz * gz); if (gl > 1e-12f && (gx * fx + gy * fy + gz * fz) > crease * gl * fl) { sx += gx; sy += gy; sz += gz }; h = next[h] }
                val l = 1f / max(1e-12f, sqrt(sx * sx + sy * sy + sz * sz)); val a = Math.round(sx * l * 511f); val b = Math.round(sy * l * 511f); val c = Math.round(sz * l * 511f); val n = (a and 1023) or ((b and 1023) shl 10) or ((c and 1023) shl 20)
                val i = made.getOrPut(p.toLong() or (n.toLong() shl 32)) { put(p, n) }; if (oi.position() + 4 > oi.capacity()) oi = grow(oi); oi.putInt(i); ni++
            }
        }
        np = 0; nt = 0
    }
    private fun put(p: Int, n: Int): Int {
        if (ov.position() + 32 > ov.capacity()) ov = grow(ov); for (k in 0..2) { val x = pv[p * 3 + k]; ov.putFloat(x); if (x < lo[k]) lo[k] = x; if (x > hi[k]) hi[k] = x }; ov.putInt(n); ov.putFloat(pu[p * 2]); ov.putFloat(pu[p * 2 + 1])
        val c = pc[p]; ov.put((c shr 16).toByte()); ov.put((c shr 8).toByte()); ov.put(c.toByte()); ov.put((sat(pa[p]) * 255f).toInt().toByte()); ov.put(layer.toByte()); ov.put((sat(rough) * 255f).toInt().toByte()); ov.put((sat(metal) * 255f).toInt().toByte()); ov.put((sat(bump) * 255f).toInt().toByte()); return nv++
    }
    private fun grow(b: ByteBuffer): ByteBuffer { val n = ByteBuffer.allocateDirect(b.capacity() * 2).order(ByteOrder.nativeOrder()); b.flip(); n.put(b); return n }
    fun build(): Mesh { done(); val a = ByteBuffer.allocateDirect(ov.position()).order(ByteOrder.nativeOrder()); ov.flip(); a.put(ov); a.flip(); val b = ByteBuffer.allocateDirect(oi.position()).order(ByteOrder.nativeOrder()); oi.flip(); b.put(oi); b.flip(); return Mesh(a, b, nv, ni, lo, hi) }
}
internal fun shape(f: Shaper.() -> Unit): Mesh { val s = Shaper(); s.f(); return s.build().also { it.recipe = f; it.offs = s.offs } }
internal fun blend(a: Int, b: Int, t: Float): Int { val k = sat(t); fun c(s: Int) = (((a shr s) and 255) * (1 - k) + ((b shr s) and 255) * k + 0.5f).toInt() shl s
    return c(16) or c(8) or c(0) }

/** Place d'un objet : matrice 4 x 4 en colonnes. */
internal object M4 {
    fun set(o: FloatArray, x: Float, y: Float, z: Float, s: Float = 1f, yaw: Float = 0f, pitch: Float = 0f, roll: Float = 0f): FloatArray {
        val a = cs(yaw); val b = sn(yaw); val c = cs(pitch); val d = sn(pitch); val e = cs(roll); val f = sn(roll)      // Ry · Rx · Rz
        o[0] = (a * e + b * d * f) * s; o[1] = c * f * s; o[2] = (-b * e + a * d * f) * s; o[3] = 0f; o[4] = (-a * f + b * d * e) * s; o[5] = c * e * s; o[6] = (b * f + a * d * e) * s; o[7] = 0f; o[8] = b * c * s; o[9] = -d * s; o[10] = a * c * s; o[11] = 0f; o[12] = x; o[13] = y; o[14] = z; o[15] = 1f; return o
    }
    /** Repère dont l'axe y suit (ux, uy, uz). */
    fun along(o: FloatArray, x: Float, y: Float, z: Float, ux: Float, uy: Float, uz: Float, spin: Float = 0f, s: Float = 1f): FloatArray {
        val l = 1f / max(1e-6f, sqrt(ux * ux + uy * uy + uz * uz)); val a = ux * l; val b = uy * l; val c = uz * l
        var px: Float; var py: Float; var pz: Float; if (abs(b) < 0.99f) { val h = 1f / sqrt(a * a + c * c); px = c * h; py = 0f; pz = -a * h } else { px = 1f; py = 0f; pz = 0f; val d = a; px -= d * a; py -= d * b; pz -= d * c; val h = 1f / sqrt(px * px + py * py + pz * pz); px *= h; py *= h; pz *= h }
        val qx = py * c - pz * b; val qy = pz * a - px * c; val qz = px * b - py * a; val e = cs(spin); val f = sn(spin); val rx = px * e + qx * f; val ry = py * e + qy * f; val rz = pz * e + qz * f; val tx = ry * c - rz * b; val ty = rz * a - rx * c; val tz = rx * b - ry * a
        o[0] = rx * s; o[1] = ry * s; o[2] = rz * s; o[3] = 0f; o[4] = a * s; o[5] = b * s; o[6] = c * s; o[7] = 0f; o[8] = tx * s; o[9] = ty * s; o[10] = tz * s; o[11] = 0f; o[12] = x; o[13] = y; o[14] = z; o[15] = 1f; return o
    }
    fun mul(o: FloatArray, a: FloatArray, b: FloatArray) { for (j in 0..3) for (i in 0..3) { var s = 0f; for (k in 0..3) s += a[k * 4 + i] * b[j * 4 + k]; o[j * 4 + i] = s } }
    fun apply(m: FloatArray, x: Float, y: Float, z: Float, o: FloatArray) { for (k in 0..2) o[k] = m[k] * x + m[4 + k] * y + m[8 + k] * z + m[12 + k] }
}
