package com.goodbrainrot.app.ui.toybox

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// Atelier de jouets — la pâte à modeler. Un personnage ou un nuage est une somme de formes simples fondues les unes
// dans les autres (distances signées, union lissée) ; [Nets] en tire une peau continue, sans couture ni facette, avec
// l'ombre des creux et l'appartenance de chaque point aux os du squelette. Du calcul pur, hors du fil OpenGL.
// ===========================================================================

/** Distance signée à une surface : négative dedans. */
internal fun interface Field { fun d(x: Float, y: Float, z: Float): Float }

/** Matière d'un point : couleur, brillance (vernis), lumière propre, longueur de poil, translucidité. */
internal class Look(val r: Float, val g: Float, val b: Float, val gloss: Float = 0.6f, val emis: Float = 0f, val fur: Float = 0f, val sss: Float = 0.25f) {
    companion object {
        fun of(rgb: Int, gloss: Float = 0.6f, emis: Float = 0f, fur: Float = 0f, sss: Float = 0.25f) =
            Look(((rgb shr 16) and 255) / 255f, ((rgb shr 8) and 255) / 255f, (rgb and 255) / 255f, gloss, emis, fur, sss)
    }
}

internal class Sculpt(private val sharp: Float = 0.02f, private val boneSoft: Float = 0.06f) : Field {
    private class Prim(val kind: Int, val p: FloatArray, val k: Float, val bone: Int, val look: Look?, val cut: Boolean, val rot: FloatArray?)
    private val prims = ArrayList<Prim>()
    private val dabs = ArrayList<Prim>()
    val lo = floatArrayOf(1e9f, 1e9f, 1e9f); val hi = floatArrayOf(-1e9f, -1e9f, -1e9f)

    private fun grow(x: Float, y: Float, z: Float, r: Float) {
        lo[0] = min(lo[0], x - r); lo[1] = min(lo[1], y - r); lo[2] = min(lo[2], z - r)
        hi[0] = max(hi[0], x + r); hi[1] = max(hi[1], y + r); hi[2] = max(hi[2], z + r)
    }
    /** Rotation inverse (monde -> forme) pour des angles en degrés autour de x, puis y, puis z. */
    private fun rot(ax: Float, ay: Float, az: Float): FloatArray? {
        if (ax == 0f && ay == 0f && az == 0f) return null
        val r = Math.PI.toFloat() / 180f
        val cx = cos(ax * r); val sx = sin(ax * r); val cy = cos(ay * r); val sy = sin(ay * r); val cz = cos(az * r); val sz = sin(az * r)
        // M = Rz * Ry * Rx ; on garde sa transposée
        return floatArrayOf(
            cz * cy, sz * cy, -sy,
            cz * sy * sx - sz * cx, sz * sy * sx + cz * cx, cy * sx,
            cz * sy * cx + sz * sx, sz * sy * cx - cz * sx, cy * cx
        )
    }

    fun ball(x: Float, y: Float, z: Float, r: Float, look: Look, k: Float = 0.1f, bone: Int = 0) {
        prims.add(Prim(0, floatArrayOf(x, y, z, r), k, bone, look, false, null)); grow(x, y, z, r)
    }
    fun egg(x: Float, y: Float, z: Float, rx: Float, ry: Float, rz: Float, look: Look, k: Float = 0.1f, bone: Int = 0, ax: Float = 0f, ay: Float = 0f, az: Float = 0f) {
        prims.add(Prim(1, floatArrayOf(x, y, z, rx, ry, rz), k, bone, look, false, rot(ax, ay, az))); grow(x, y, z, max(rx, max(ry, rz)))
    }
    /** Membre arrondi de A (rayon ra) à B (rayon rb). */
    fun limb(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, ra: Float, rb: Float, look: Look, k: Float = 0.08f, bone: Int = 0) {
        prims.add(Prim(2, floatArrayOf(ax, ay, az, bx, by, bz, ra, rb), k, bone, look, false, null)); grow(ax, ay, az, ra); grow(bx, by, bz, rb)
    }
    fun box(x: Float, y: Float, z: Float, hx: Float, hy: Float, hz: Float, round: Float, look: Look, k: Float = 0.04f, bone: Int = 0, ax: Float = 0f, ay: Float = 0f, az: Float = 0f) {
        prims.add(Prim(3, floatArrayOf(x, y, z, hx - round, hy - round, hz - round, round), k, bone, look, false, rot(ax, ay, az))); grow(x, y, z, sqrt(hx * hx + hy * hy + hz * hz))
    }
    /** Anneau couché : rayon [r], épaisseur [t], écrasé en hauteur par [flat]. */
    fun ring(x: Float, y: Float, z: Float, r: Float, t: Float, look: Look, flat: Float = 1f, k: Float = 0.05f, bone: Int = 0, ax: Float = 0f, ay: Float = 0f, az: Float = 0f) {
        prims.add(Prim(4, floatArrayOf(x, y, z, r, t, flat), k, bone, look, false, rot(ax, ay, az))); grow(x, y, z, r + t)
    }
    /** Creuse la pâte (cratère, pli). */
    fun carve(x: Float, y: Float, z: Float, rx: Float, ry: Float, rz: Float, k: Float = 0.05f, look: Look? = null) {
        prims.add(Prim(1, floatArrayOf(x, y, z, rx, ry, rz), k, 0, look, true, null))
    }
    /** Touche de couleur posée sur la peau, aux bords fondus sur [soft] (part du rayon) ; ne change pas la forme. */
    fun dab(x: Float, y: Float, z: Float, rx: Float, ry: Float, rz: Float, look: Look, soft: Float = 0.25f, ax: Float = 0f, ay: Float = 0f, az: Float = 0f) {
        dabs.add(Prim(1, floatArrayOf(x, y, z, rx, ry, rz), soft, 0, look, false, rot(ax, ay, az)))
    }

    private fun dist(q: Prim, x0: Float, y0: Float, z0: Float): Float {
        val p = q.p
        when (q.kind) {
            0 -> { val x = x0 - p[0]; val y = y0 - p[1]; val z = z0 - p[2]; return sqrt(x * x + y * y + z * z) - p[3] }
            2 -> {
                val bx = p[3] - p[0]; val by = p[4] - p[1]; val bz = p[5] - p[2]
                val x = x0 - p[0]; val y = y0 - p[1]; val z = z0 - p[2]
                val h = ((x * bx + y * by + z * bz) / (bx * bx + by * by + bz * bz).coerceAtLeast(1e-9f)).coerceIn(0f, 1f)
                val dx = x - bx * h; val dy = y - by * h; val dz = z - bz * h
                return sqrt(dx * dx + dy * dy + dz * dz) - (p[6] + (p[7] - p[6]) * h)
            }
        }
        var x = x0 - p[0]; var y = y0 - p[1]; var z = z0 - p[2]
        q.rot?.let { m -> val a = m[0] * x + m[1] * y + m[2] * z; val b = m[3] * x + m[4] * y + m[5] * z; val c = m[6] * x + m[7] * y + m[8] * z; x = a; y = b; z = c }
        if (q.kind == 1) {
            val ax = x / p[3]; val ay = y / p[4]; val az = z / p[5]
            val k0 = sqrt(ax * ax + ay * ay + az * az)
            if (k0 < 1e-4f) return -min(p[3], min(p[4], p[5]))
            val gx = ax / p[3]; val gy = ay / p[4]; val gz = az / p[5]
            return k0 * (k0 - 1f) / sqrt(gx * gx + gy * gy + gz * gz)
        }
        if (q.kind == 4) { val a = sqrt(x * x + z * z) - p[3]; val b = y / p[5]; return (sqrt(a * a + b * b) - p[4]) * min(1f, p[5]) }
        val ax = abs(x) - p[3]; val ay = abs(y) - p[4]; val az = abs(z) - p[5]
        val ox = max(ax, 0f); val oy = max(ay, 0f); val oz = max(az, 0f)
        return sqrt(ox * ox + oy * oy + oz * oz) + min(max(ax, max(ay, az)), 0f) - p[6]
    }

    private val all by lazy { IntArray(prims.size) { it } }
    private val kMax by lazy { prims.maxOf { it.k } }
    private val near = FloatArray(MAX_PRIMS)

    override fun d(x: Float, y: Float, z: Float): Float = d(x, y, z, all)
    /** La distance, calculée avec les seules formes [among] (voir [pick]). */
    fun d(x: Float, y: Float, z: Float, among: IntArray): Float {
        var d = FAR
        for (i in among) { val q = prims[i]; d = blend(d, dist(q, x, y, z), q) }
        return d
    }
    private fun blend(d: Float, e: Float, q: Prim): Float = when {
        q.cut -> { val h = (0.5f - 0.5f * (d + e) / q.k).coerceIn(0f, 1f); d + (-e - d) * h + q.k * h * (1f - h) }
        d >= FAR -> e
        else -> { val h = (0.5f + 0.5f * (d - e) / q.k).coerceIn(0f, 1f); d + (e - d) * h - q.k * h * (1f - h) }
    }
    /**
     * Les formes qui comptent près de la surface à moins de [r] du point, dans l'ordre : une forme plus loin que la plus
     * proche d'au moins l'épaisseur de fonte ne change rien au résultat. La marge couvre les ellipsoïdes (distance approchée).
     */
    fun pick(x: Float, y: Float, z: Float, r: Float): IntArray {
        var best = FAR
        for (i in prims.indices) { val q = prims[i]; near[i] = dist(q, x, y, z); if (!q.cut) best = min(best, near[i]) }
        val m = r * 1.3f; val out = IntArray(prims.size); var n = 0
        for (i in prims.indices) { val q = prims[i]; if (if (q.cut) near[i] < q.k + m + 2f * r else near[i] < best + 2f * m + q.k + kMax) out[n++] = i }
        return out.copyOf(n)
    }

    private val boneW = FloatArray(32)
    /** Matière (8 premières cases : r, v, b, brillance, lumière, poil, translucidité, libre) et os (4 numéros, 4 poids) au point de la peau. */
    fun skin(x: Float, y: Float, z: Float, out: FloatArray, among: IntArray = all) {
        java.util.Arrays.fill(out, 0f); java.util.Arrays.fill(boneW, 0f)
        var best = FAR
        for (i in among) { near[i] = dist(prims[i], x, y, z); if (!prims[i].cut) best = min(best, near[i]) }
        var sw = 0f
        for (i in among) {
            val q = prims[i]
            if (q.cut) {
                val l = q.look ?: continue
                val w = exp(-abs(near[i]) / 0.02f) * 3f; sw += w; mix(out, l, w)
                continue
            }
            val e = near[i] - best
            if (e < boneSoft * 12f) boneW[q.bone] += exp(-e / boneSoft)
            if (e > sharp * 9.2f) continue
            val w = exp(-e / sharp); sw += w; mix(out, q.look!!, w)
        }
        for (i in 0 until 7) out[i] /= sw.coerceAtLeast(1e-6f)
        for (q in dabs) {
            val p = q.p
            val e = dist(q, x, y, z) / min(p[3], min(p[4], p[5]))
            val t = (0.5f - e / q.k).coerceIn(0f, 1f); if (t <= 0f) continue
            val l = q.look!!; val s = t * t * (3f - 2f * t)
            out[0] += (l.r - out[0]) * s; out[1] += (l.g - out[1]) * s; out[2] += (l.b - out[2]) * s
            out[3] += (l.gloss - out[3]) * s; out[4] += (l.emis - out[4]) * s; out[5] += (l.fur - out[5]) * s; out[6] += (l.sss - out[6]) * s
        }
        // les quatre os les plus proches
        var tot = 0f
        for (s in 0 until 4) {
            var bi = 0; for (i in 1 until boneW.size) if (boneW[i] > boneW[bi]) bi = i
            out[8 + s] = bi.toFloat(); out[12 + s] = boneW[bi]; tot += boneW[bi]; boneW[bi] = 0f
        }
        for (s in 0 until 4) out[12 + s] /= tot.coerceAtLeast(1e-6f)
    }
    private companion object { const val FAR = 1e9f; const val MAX_PRIMS = 256 }
    private fun mix(o: FloatArray, l: Look, w: Float) {
        o[0] += l.r * w; o[1] += l.g * w; o[2] += l.b * w; o[3] += l.gloss * w; o[4] += l.emis * w; o[5] += l.fur * w; o[6] += l.sss * w
    }
}

/** Peau d'un champ de distance : un sommet par cellule traversée, recalé sur la surface, normales et ombre des creux exactes. */
internal object Nets {
    /** [near] : pour chaque sommet, les formes à consulter autour de lui. */
    class Raw(val n: Int, val pos: FloatArray, val nrm: FloatArray, val ao: FloatArray, val ix: IntArray, val near: Array<IntArray>)

    fun mesh(f: Sculpt, lo: FloatArray, hi: FloatArray, h: Float, aoReach: Float = 0.16f): Raw {
        val m = h * 2.5f
        val x0 = lo[0] - m; val y0 = lo[1] - m; val z0 = lo[2] - m
        val nx = ceil((hi[0] + m - x0) / h).toInt() + 1; val ny = ceil((hi[1] + m - y0) / h).toInt() + 1; val nz = ceil((hi[2] + m - z0) / h).toInt() + 1
        val v = FloatArray(nx * ny * nz)
        // on n'échantillonne finement que les blocs proches de la surface
        val bs = 4; val far = h * bs * 1.25f; val bnx = (nx + bs - 1) / bs; val bny = (ny + bs - 1) / bs; val bnz = (nz + bs - 1) / bs
        // par bloc : les formes utiles à la surface, et celles qu'atteint l'ombre des creux
        val tight = arrayOfNulls<IntArray>(bnx * bny * bnz); val wide = arrayOfNulls<IntArray>(tight.size)
        fun pick(o: Array<IntArray?>, b: Int, r: Float): IntArray = o[b] ?: f.pick(x0 + (b % bnx * bs + 2f) * h, y0 + (b / bnx % bny * bs + 2f) * h, z0 + (b / bnx / bny * bs + 2f) * h, r).also { o[b] = it }
        for (b in tight.indices) {
            val bx = b % bnx * bs; val by = b / bnx % bny * bs; val bz = b / bnx / bny * bs
            val c = f.d(x0 + (bx + 2f) * h, y0 + (by + 2f) * h, z0 + (bz + 2f) * h); val out = abs(c) > far; val a = if (out) null else pick(tight, b, h * 4.5f)
            for (k in bz until min(nz, bz + bs)) for (j in by until min(ny, by + bs)) for (i in bx until min(nx, bx + bs))
                v[(k * ny + j) * nx + i] = if (a == null) c else f.d(x0 + i * h, y0 + j * h, z0 + k * h, a)
        }
        val id = IntArray(nx * ny * nz) { -1 }
        var pos = FloatArray(3 * 4096); var home = IntArray(4096); var n = 0
        val c = FloatArray(8)
        for (k in 0 until nz - 1) for (j in 0 until ny - 1) for (i in 0 until nx - 1) {
            val o = (k * ny + j) * nx + i
            var neg = 0
            for (q in 0 until 8) { c[q] = v[o + (q and 1) + ((q shr 1) and 1) * nx + (q shr 2) * nx * ny]; if (c[q] < 0f) neg++ }
            if (neg == 0 || neg == 8) continue
            var sx = 0f; var sy = 0f; var sz = 0f; var cnt = 0
            for (a in 0 until 3) { val bit = 1 shl a
                for (q in 0 until 8) if (q and bit == 0) { val e = q or bit
                    if ((c[q] < 0f) != (c[e] < 0f)) { val t = c[q] / (c[q] - c[e])
                        sx += (q and 1) + (if (a == 0) t else 0f); sy += ((q shr 1) and 1) + (if (a == 1) t else 0f); sz += (q shr 2) + (if (a == 2) t else 0f); cnt++ } } }
            if (n * 3 + 3 > pos.size) pos = pos.copyOf(pos.size * 2)
            pos[n * 3] = x0 + (i + sx / cnt) * h; pos[n * 3 + 1] = y0 + (j + sy / cnt) * h; pos[n * 3 + 2] = z0 + (k + sz / cnt) * h
            if (n >= home.size) home = home.copyOf(n * 2)
            home[n] = (k / bs * bny + j / bs) * bnx + i / bs; id[o] = n++
        }
        var ix = IntArray(6 * 4096); var ni = 0
        fun quad(a: Int, b: Int, d: Int, e: Int, flip: Boolean) {
            if (a < 0 || b < 0 || d < 0 || e < 0) return
            if (ni + 6 > ix.size) ix = ix.copyOf(ix.size * 2)
            if (flip) { ix[ni++] = a; ix[ni++] = d; ix[ni++] = b; ix[ni++] = a; ix[ni++] = e; ix[ni++] = d }
            else { ix[ni++] = a; ix[ni++] = b; ix[ni++] = d; ix[ni++] = a; ix[ni++] = d; ix[ni++] = e }
        }
        val sX = 1; val sY = nx; val sZ = nx * ny
        for (k in 1 until nz - 1) for (j in 1 until ny - 1) for (i in 1 until nx - 1) {
            val o = (k * ny + j) * nx + i; val s = v[o] < 0f
            if (s != (v[o + sX] < 0f)) quad(id[o - sY - sZ], id[o - sZ], id[o], id[o - sY], !s)
            if (s != (v[o + sY] < 0f)) quad(id[o - sX - sZ], id[o - sX], id[o], id[o - sZ], !s)
            if (s != (v[o + sZ] < 0f)) quad(id[o - sX - sY], id[o - sY], id[o], id[o - sX], !s)
        }
        val nrm = FloatArray(n * 3); val ao = FloatArray(n)
        val e = h * 0.35f
        val near = Array(n) { pick(wide, home[it], h * 4.5f + aoReach) }
        for (q in 0 until n) {
            var x = pos[q * 3]; var y = pos[q * 3 + 1]; var z = pos[q * 3 + 2]; val a = pick(tight, home[q], h * 4.5f)
            var gx = 0f; var gy = 1f; var gz = 0f
            for (it in 0 until 2) {
                // quatre mesures en tétraèdre : la pente, et leur moyenne donne la distance
                val p0 = f.d(x + e, y - e, z - e, a); val p1 = f.d(x - e, y - e, z + e, a); val p2 = f.d(x - e, y + e, z - e, a); val p3 = f.d(x + e, y + e, z + e, a)
                gx = p0 - p1 - p2 + p3; gy = -p0 - p1 + p2 + p3; gz = -p0 + p1 - p2 + p3
                val l = sqrt(gx * gx + gy * gy + gz * gz).coerceAtLeast(1e-9f); gx /= l; gy /= l; gz /= l
                val dd = ((p0 + p1 + p2 + p3) / 4f).coerceIn(-h * 0.6f, h * 0.6f)
                x -= gx * dd; y -= gy * dd; z -= gz * dd
            }
            pos[q * 3] = x; pos[q * 3 + 1] = y; pos[q * 3 + 2] = z
            nrm[q * 3] = gx; nrm[q * 3 + 1] = gy; nrm[q * 3 + 2] = gz
            var occ = 0f; var w = 0.5f
            for (s in 1..4) { val r = aoReach * s / 4f; occ += w * max(0f, r - f.d(x + gx * r, y + gy * r, z + gz * r, near[q])) / r; w *= 0.75f }
            ao[q] = (1f - occ * 0.95f).coerceIn(0.15f, 1f)
        }
        return Raw(n, pos.copyOf(n * 3), nrm, ao, ix.copyOf(ni), near)
    }
}
