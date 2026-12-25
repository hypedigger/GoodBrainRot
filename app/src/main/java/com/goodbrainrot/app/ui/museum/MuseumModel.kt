package com.goodbrainrot.app.ui.museum

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Un animal du musée : une peau (points de 28 octets), ses triangles, ses os et ses yeux, en mètres, les pattes sur y = 0 et la
 * tête vers +z. Fabriqué hors de l'appli par scripts/museum ; les os sont donnés parents d'abord.
 */
internal class Model(data: ByteArray) {
    val nv: Int; val ni: Int; val nfur: Int; val nb: Int; val wide: Boolean
    val scale = FloatArray(3); val offset = FloatArray(3)
    /** Yeux : centre et rayon ; direction et aplatissement ; vers le haut de la paupière. */
    val eyes: Int; val eyeC = FloatArray(8); val eyeN = FloatArray(8); val eyeU = FloatArray(6)
    val names: Array<String>; val parent: IntArray; val pivot: FloatArray
    val vertices: ByteBuffer; val indices: ByteBuffer
    init {
        val b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        require(b.int == MAGIC) { "museum model" }
        nv = b.int; ni = b.int; nfur = b.int; nb = b.int; eyes = b.int; wide = nv > 65535
        for (i in 0..2) scale[i] = b.float; for (i in 0..2) offset[i] = b.float
        for (e in 0 until eyes) { for (i in 0..3) eyeC[e * 4 + i] = b.float; for (i in 0..3) eyeN[e * 4 + i] = b.float; for (i in 0..2) eyeU[e * 3 + i] = b.float }
        pivot = FloatArray(nb * 3); parent = IntArray(nb)
        names = Array(nb) { k -> val s = ByteArray(b.get().toInt()); b.get(s); parent[k] = b.int; for (i in 0..2) pivot[k * 3 + i] = b.float; String(s, Charsets.US_ASCII) }
        // chaque valeur est écrite comme sa différence avec le point d'avant, une valeur après l'autre : l'APK les comprime bien mieux
        var at = b.position(); val v = ByteArray(nv * STRIDE)
        for (c in COLUMNS) { val o = c and 255; var x = 0
            if (c > 255) { for (i in 0 until nv) { val z = (data[at + i].toInt() and 255) or ((data[at + nv + i].toInt() and 255) shl 8); x += (z ushr 1) xor -(z and 1); val q = x shl 2; v[i * STRIDE + o] = q.toByte(); v[i * STRIDE + o + 1] = (q shr 8).toByte() }; at += nv * 2 }
            else { for (i in 0 until nv) { val z = data[at + i].toInt() and 255; x += (z ushr 1) xor -(z and 1); v[i * STRIDE + o] = x.toByte() }; at += nv } }
        vertices = ByteBuffer.allocateDirect(v.size).order(ByteOrder.nativeOrder()); vertices.put(v); vertices.position(0)
        // les triangles : à quelle distance du point le plus récent
        indices = ByteBuffer.allocateDirect(ni * if (wide) 4 else 2).order(ByteOrder.nativeOrder()); var top = 0
        for (i in 0 until ni) { val k = top - ((data[at + i].toInt() and 255) or ((data[at + ni + i].toInt() and 255) shl 8) or ((data[at + 2 * ni + i].toInt() and 255) shl 16)); if (wide) indices.putInt(k) else indices.putShort(k.toShort()); if (k >= top) top = k + 1 }
        indices.position(0)
    }
    fun bone(n: String) = names.indexOf(n)
    /** Les os [prefix]0, [prefix]1… du corps vers le bout. */
    fun chain(prefix: String): IntArray { val l = ArrayList<Int>(); while (true) { val i = bone(prefix + l.size); if (i < 0) break; l += i }; return l.toIntArray() }
    fun boneOf(v: Int, k: Int) = vertices.get(v * STRIDE + 16 + k).toInt() and 255
    fun weight(v: Int, k: Int) = vertices.get(v * STRIDE + 20 + k).toInt() and 255
    fun at(v: Int, i: Int) = vertices.getShort(v * STRIDE + i * 2) / 32767f * scale[i] + offset[i]
    /** Le point de la peau le plus proche, au repos ; rend l'os qui le porte le plus. */
    fun boneAt(x: Float, y: Float, z: Float): Int {
        var best = 0; var gap = 1e9f
        for (v in 0 until nv) { val a = at(v, 0) - x; val c = at(v, 1) - y; val d = at(v, 2) - z; val q = a * a + c * c + d * d; if (q < gap) { gap = q; best = v } }
        var bone = 0; var w = -1
        for (k in 0..3) { val q = vertices.get(best * STRIDE + 20 + k).toInt() and 255; if (q > w) { w = q; bone = vertices.get(best * STRIDE + 16 + k).toInt() and 255 } }
        return bone
    }
    companion object { const val MAGIC = 0x3253554D; const val STRIDE = 28
        /** Où va chaque valeur dans un point ; + 256 pour celles de deux octets. */
        private val COLUMNS = intArrayOf(256, 258, 260, 8, 9, 10, 268, 270, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27) }
}

/** Petites aides de calcul : quaternions (x, y, z, w) et matrices 3 × 4 en lignes. */
internal object Q {
    fun mul(a: FloatArray, ai: Int, b: FloatArray, bi: Int, o: FloatArray, oi: Int) {
        val ax = a[ai]; val ay = a[ai + 1]; val az = a[ai + 2]; val aw = a[ai + 3]; val bx = b[bi]; val by = b[bi + 1]; val bz = b[bi + 2]; val bw = b[bi + 3]
        o[oi] = aw * bx + ax * bw + ay * bz - az * by; o[oi + 1] = aw * by - ax * bz + ay * bw + az * bx; o[oi + 2] = aw * bz + ax * by - ay * bx + az * bw; o[oi + 3] = aw * bw - ax * bx - ay * by - az * bz
    }
    fun rot(q: FloatArray, i: Int, x: Float, y: Float, z: Float, o: FloatArray) {
        val a = q[i]; val b = q[i + 1]; val c = q[i + 2]; val w = q[i + 3]; val tx = 2f * (b * z - c * y); val ty = 2f * (c * x - a * z); val tz = 2f * (a * y - b * x)
        o[0] = x + w * tx + b * tz - c * ty; o[1] = y + w * ty + c * tx - a * tz; o[2] = z + w * tz + a * ty - b * tx
    }
    /** La rotation la plus courte de (a) vers (b). */
    fun fromTo(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, o: FloatArray, oi: Int) {
        val la = sqrt(ax * ax + ay * ay + az * az).coerceAtLeast(1e-6f); val lb = sqrt(bx * bx + by * by + bz * bz).coerceAtLeast(1e-6f)
        val d = ((ax * bx + ay * by + az * bz) / (la * lb)).coerceIn(-0.9999f, 1f); var x = ay * bz - az * by; var y = az * bx - ax * bz; var z = ax * by - ay * bx; val k = la * lb; x /= k; y /= k; z /= k
        val w = 1f + d; val l = sqrt(x * x + y * y + z * z + w * w); o[oi] = x / l; o[oi + 1] = y / l; o[oi + 2] = z / l; o[oi + 3] = w / l
    }
    /** Tangage (x), puis lacet (y), puis roulis (z), autour des axes de l'animal. */
    fun euler(x: Float, y: Float, z: Float, o: FloatArray, oi: Int) {
        val a = cos(x / 2); val b = sin(x / 2); val c = cos(y / 2); val d = sin(y / 2); val e = cos(z / 2); val f = sin(z / 2)
        // q = Y * X * Z
        val qx = c * b; val qy = d * a; val qz = -d * b; val qw = c * a
        o[oi] = qx * e + qy * f; o[oi + 1] = qy * e - qx * f; o[oi + 2] = qz * e + qw * f; o[oi + 3] = qw * e - qz * f
    }
}

/** La pose de l'instant : un quart de tour, un décalage et une taille par os, et les matrices qui en sortent. */
internal class Rig(val m: Model) {
    val n = m.nb
    val q = FloatArray(n * 4); val move = FloatArray(n * 3); val size = FloatArray(n * 3) { 1f }
    /** Matrices 3 × 4 (lignes), dans l'espace du monde, qui emportent un point au repos. */
    val world = FloatArray(n * 12)
    private val e = FloatArray(8); private val v = FloatArray(3)

    fun rest() { for (i in 0 until n) { q[i * 4] = 0f; q[i * 4 + 1] = 0f; q[i * 4 + 2] = 0f; q[i * 4 + 3] = 1f }; move.fill(0f); size.fill(1f) }
    /** Tourne l'os, en plus de ce qu'il fait déjà (tangage positif = le nez vers le bas). */
    fun turn(i: Int, x: Float, y: Float = 0f, z: Float = 0f) { if (i < 0) return; Q.euler(x, y, z, e, 0); Q.mul(q, i * 4, e, 0, e, 4); for (k in 0..3) q[i * 4 + k] = e[4 + k] }
    fun set(i: Int, a: FloatArray, ai: Int) { for (k in 0..3) q[i * 4 + k] = a[ai + k] }

    fun solve(i: Int) {
        val p = m.parent[i]; val o = i * 12; val x = q[i * 4]; val y = q[i * 4 + 1]; val z = q[i * 4 + 2]; val w = q[i * 4 + 3]; val sx = size[i * 3]; val sy = size[i * 3 + 1]; val sz = size[i * 3 + 2]
        val r = l; r[0] = (1 - 2 * (y * y + z * z)) * sx; r[1] = 2 * (x * y - z * w) * sy; r[2] = 2 * (x * z + y * w) * sz
        r[4] = 2 * (x * y + z * w) * sx; r[5] = (1 - 2 * (x * x + z * z)) * sy; r[6] = 2 * (y * z - x * w) * sz
        r[8] = 2 * (x * z - y * w) * sx; r[9] = 2 * (y * z + x * w) * sy; r[10] = (1 - 2 * (x * x + y * y)) * sz
        val a = m.pivot[i * 3]; val b = m.pivot[i * 3 + 1]; val c = m.pivot[i * 3 + 2]
        for (k in 0..2) r[k * 4 + 3] = m.pivot[i * 3 + k] + move[i * 3 + k] - (r[k * 4] * a + r[k * 4 + 1] * b + r[k * 4 + 2] * c)
        if (p < 0) System.arraycopy(r, 0, world, o, 12) else { val g = p * 12
            for (j in 0..2) for (k in 0..3) world[o + j * 4 + k] = world[g + j * 4] * r[k] + world[g + j * 4 + 1] * r[4 + k] + world[g + j * 4 + 2] * r[8 + k] + if (k == 3) world[g + j * 4 + 3] else 0f }
    }
    private val l = FloatArray(12)
    fun solve() { for (i in 0 until n) solve(i) }
    /** Où est ce point de l'os [i], dans le monde. */
    fun at(i: Int, x: Float, y: Float, z: Float, o: FloatArray, oi: Int = 0) { val g = i * 12; for (k in 0..2) o[oi + k] = world[g + k * 4] * x + world[g + k * 4 + 1] * y + world[g + k * 4 + 2] * z + world[g + k * 4 + 3] }
    fun pivotAt(i: Int, o: FloatArray, oi: Int = 0) = at(i, m.pivot[i * 3], m.pivot[i * 3 + 1], m.pivot[i * 3 + 2], o, oi)
    /** L'inverse : du monde au repère (au repos) de l'os [i]. Suppose rotation et décalage seulement. */
    fun back(i: Int, x: Float, y: Float, z: Float, o: FloatArray) { val g = i * 12; val a = x - world[g + 3]; val b = y - world[g + 7]; val c = z - world[g + 11]; for (k in 0..2) o[k] = world[g + k] * a + world[g + 4 + k] * b + world[g + 8 + k] * c }

    private val s = FloatArray(24); private val u = FloatArray(3)
    /**
     * Une patte (haut, milieu, bas, bout) dont le bout va en (tx, ty, tz) dans le monde, le dernier segment tourné de [flex]
     * (positif : le pied part vers l'arrière). [bend] : de quel côté plie le milieu si la patte est droite au repos (+1 devant).
     * Une patte de cinq os a un sabot (ou une main) en plus : il reste à plat pendant que le canon suit la patte.
     */
    fun reach(leg: IntArray, tx: Float, ty: Float, tz: Float, flex: Float, bend: Float) {
        val p = m.parent[leg[0]]; val pv = m.pivot; val h = leg[0] * 3; val k0 = leg[1] * 3; val a0 = leg[2] * 3; val t0 = leg[3] * 3; val hoof = leg.size > 4
        back(p, tx, ty, tz, v); var x = v[0]; var y = v[1]; var z = v[2]
        if (hoof) { val e = leg[4] * 3; Q.euler(flex * 1.1f, 0f, 0f, s, 16); Q.rot(s, 16, pv[t0] - pv[e], pv[t0 + 1] - pv[e + 1], pv[t0 + 2] - pv[e + 2], u); x += u[0]; y += u[1]; z += u[2]
            Q.fromTo(pv[t0] - pv[h], pv[t0 + 1] - pv[h + 1], pv[t0 + 2] - pv[h + 2], x - pv[h], y - pv[h + 1], z - pv[h + 2], s, 12); Q.euler(flex, 0f, 0f, s, 4); Q.mul(s, 4, s, 12, s, 0) } else Q.euler(flex, 0f, 0f, s, 0)
        Q.rot(s, 0, pv[t0] - pv[a0], pv[t0 + 1] - pv[a0 + 1], pv[t0 + 2] - pv[a0 + 2], u)
        val hx = pv[h]; val hy = pv[h + 1]; val hz = pv[h + 2]
        var dx = x - u[0] - hx; var dy = y - u[1] - hy; var dz = z - u[2] - hz
        val l1 = dist(h, k0); val l2 = dist(k0, a0); var d = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-4f); val dm = (l1 + l2) * 0.9995f
        if (d > dm) { val c = dm / d; dx *= c; dy *= c; dz *= c; d = dm }
        val nx = dx / d; val ny = dy / d; val nz = dz / d
        // le côté où plie l'articulation : celui du repos
        var bx = pv[k0] - hx; var by = pv[k0 + 1] - hy; var bz = pv[k0 + 2] - hz; val ex = pv[a0] - hx; val ey = pv[a0 + 1] - hy; val ez = pv[a0 + 2] - hz; val el = sqrt(ex * ex + ey * ey + ez * ez); val c = (bx * ex + by * ey + bz * ez) / (el * el)
        bx -= ex * c; by -= ey * c; bz -= ez * c; bz += bend * 0.06f * l1
        var q0 = bx * nx + by * ny + bz * nz; bx -= nx * q0; by -= ny * q0; bz -= nz * q0; q0 = sqrt(bx * bx + by * by + bz * bz).coerceAtLeast(1e-6f); bx /= q0; by /= q0; bz /= q0
        val ca = ((l1 * l1 + d * d - l2 * l2) / (2f * l1 * d)).coerceIn(-1f, 1f); val sa = sin(acos(ca)); val kx = (nx * ca + bx * sa) * l1; val ky = (ny * ca + by * sa) * l1; val kz = (nz * ca + bz * sa) * l1
        Q.fromTo(pv[k0] - hx, pv[k0 + 1] - hy, pv[k0 + 2] - hz, kx, ky, kz, s, 4)
        Q.fromTo(pv[a0] - pv[k0], pv[a0 + 1] - pv[k0 + 1], pv[a0 + 2] - pv[k0 + 2], dx - kx, dy - ky, dz - kz, s, 8)
        set(leg[0], s, 4); inv(4); Q.mul(s, 4, s, 8, s, 12); set(leg[1], s, 12); inv(8); Q.mul(s, 8, s, 0, s, 12); set(leg[2], s, 12)
        if (hoof) { inv(0); Q.mul(s, 0, s, 16, s, 12); set(leg[3], s, 12) }
        for (i in leg) solve(i)
    }
    private fun inv(i: Int) { s[i] = -s[i]; s[i + 1] = -s[i + 1]; s[i + 2] = -s[i + 2] }
    private fun dist(a: Int, b: Int): Float { val x = m.pivot[a] - m.pivot[b]; val y = m.pivot[a + 1] - m.pivot[b + 1]; val z = m.pivot[a + 2] - m.pivot[b + 2]; return sqrt(x * x + y * y + z * z) }
}

internal fun mixf(a: Float, b: Float, t: Float) = a + (b - a) * t
internal fun ease(t: Float): Float { val x = t.coerceIn(0f, 1f); return x * x * (3f - 2f * x) }
/** Monte de 0 à 1 en [a], redescend dans les derniers [b] (le tout entre 0 et 1). */
internal fun swell(t: Float, a: Float, b: Float) = min(ease(t / a), ease((1f - t) / b))
internal fun wrap(a: Float): Float { var x = a; while (x > 3.1415927f) x -= 6.2831853f; while (x < -3.1415927f) x += 6.2831853f; return x }
/** Rattrape [to] en douceur, quelle que soit la cadence. */
internal fun chase(from: Float, to: Float, speed: Float, dt: Float) = from + (to - from) * (1f - kotlin.math.exp(-speed * dt))
internal fun far(a: Float) = max(abs(a), 1e-4f)
