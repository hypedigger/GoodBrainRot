package com.goodbrainrot.app.ui.garden

import android.opengl.Matrix
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// ===========================================================================
// Jardinier Zen — TRANCHE : fabrique de géométrie (hors thread GL).
// Constructeur de maillages indexés avec repère courant, révolutions (fruits,
// branches, bambous), tubes, boules déformées, feuilles pliées, bruit de valeur
// périodique. Tout est calculé une fois, au lancement de la partie.
// ===========================================================================

internal const val TAU = (PI * 2.0).toFloat()

internal fun sstep(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3f - 2f * t) }
internal fun mixf(a: Float, b: Float, t: Float) = a + (b - a) * t

/** Bruit de valeur 2D/3D (0..1), périodique en option : les textures se raccordent sans couture. */
internal object SN {
    fun hash(x: Int, y: Int, s: Int): Float {
        var h = x * 374761393 + y * 668265263 + s * 1274126177
        h = (h xor (h ushr 13)) * 1274126177; h = h xor (h ushr 16)
        return (h and 0xFFFFFF) / 16777215f
    }
    private fun wrap(i: Int, p: Int) = if (p > 0) ((i % p) + p) % p else i
    fun vn(x: Float, y: Float, s: Int, px: Int = 0, py: Int = 0): Float {
        val xi = floor(x).toInt(); val yi = floor(y).toInt()
        val fx = x - xi; val fy = y - yi
        val ux = fx * fx * (3f - 2f * fx); val uy = fy * fy * (3f - 2f * fy)
        val x0 = wrap(xi, px); val x1 = wrap(xi + 1, px); val y0 = wrap(yi, py); val y1 = wrap(yi + 1, py)
        val a = hash(x0, y0, s); val b = hash(x1, y0, s); val c = hash(x0, y1, s); val d = hash(x1, y1, s)
        return mixf(mixf(a, b, ux), mixf(c, d, ux), uy)
    }
    fun fbm(x: Float, y: Float, oct: Int, s: Int, px: Int = 0, py: Int = 0): Float {
        var sum = 0f; var amp = 0.5f; var f = 1; var norm = 0f
        for (o in 0 until oct) { sum += vn(x * f, y * f, s + o * 31, px * f, py * f) * amp; norm += amp; amp *= 0.5f; f *= 2 }
        return sum / norm
    }
    fun vn3(x: Float, y: Float, z: Float, s: Int): Float {
        val zi = floor(z).toInt(); val fz = z - zi; val uz = fz * fz * (3f - 2f * fz)
        return mixf(vn(x + zi * 17.13f, y + zi * 9.71f, s), vn(x + (zi + 1) * 17.13f, y + (zi + 1) * 9.71f, s), uz)
    }
    fun fbm3(x: Float, y: Float, z: Float, oct: Int, s: Int): Float {
        var sum = 0f; var amp = 0.5f; var f = 1f; var norm = 0f
        for (o in 0 until oct) { sum += vn3(x * f, y * f, z * f, s + o * 31) * amp; norm += amp; amp *= 0.5f; f *= 2f }
        return sum / norm
    }
}

/** Constructeur de maillage indexé (format [SV]) avec un repère courant (rotation + échelle uniforme + translation). */
internal class MB {
    var v = FloatArray(SV * 4096); var nv = 0
    var ix = ShortArray(12288); var ni = 0
    val m = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
    private val stack = ArrayList<FloatArray>()
    var cr = 1f; var cg = 1f; var cb = 1f; var ca = 1f

    fun col(r: Float, g: Float, b: Float, a: Float = 1f) { cr = r; cg = g; cb = b; ca = a }
    fun push() { stack.add(m.copyOf()) }
    fun pop() { System.arraycopy(stack.removeAt(stack.size - 1), 0, m, 0, 16) }
    fun identity() = Matrix.setIdentityM(m, 0)
    fun translate(x: Float, y: Float, z: Float) = Matrix.translateM(m, 0, x, y, z)
    fun rotate(deg: Float, x: Float, y: Float, z: Float) = Matrix.rotateM(m, 0, deg, x, y, z)
    fun scale(s: Float) = Matrix.scaleM(m, 0, s, s, s)

    fun vtx(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, w: Float): Int {
        if ((nv + 1) * SV > v.size) v = v.copyOf(v.size * 2)
        check(nv < 65535) { "mesh too big" }
        val tx = m[0] * x + m[4] * y + m[8] * z + m[12]; val ty = m[1] * x + m[5] * y + m[9] * z + m[13]; val tz = m[2] * x + m[6] * y + m[10] * z + m[14]
        var qx = m[0] * nx + m[4] * ny + m[8] * nz; var qy = m[1] * nx + m[5] * ny + m[9] * nz; var qz = m[2] * nx + m[6] * ny + m[10] * nz
        val l = sqrt(qx * qx + qy * qy + qz * qz).coerceAtLeast(1e-8f); qx /= l; qy /= l; qz /= l
        val o = nv * SV
        v[o] = tx; v[o + 1] = ty; v[o + 2] = tz; v[o + 3] = qx; v[o + 4] = qy; v[o + 5] = qz; v[o + 6] = u; v[o + 7] = w
        v[o + 8] = cr; v[o + 9] = cg; v[o + 10] = cb; v[o + 11] = ca
        return nv++
    }
    fun tri(a: Int, b: Int, c: Int) {
        if (ni + 3 > ix.size) ix = ix.copyOf(ix.size * 2)
        ix[ni++] = a.toShort(); ix[ni++] = b.toShort(); ix[ni++] = c.toShort()
    }
    fun build(): SMesh = SMesh(v.copyOf(nv * SV), ix.copyOf(ni))
    fun clear() { nv = 0; ni = 0; identity(); col(1f, 1f, 1f, 1f) }

    /**
     * Grille (rows x cols points, [p] = xyz par point) : normales lissées par différences finies, orientées comme [ref]
     * (xyz par point), uv [uv], couleurs [colors] (rgba par point, sinon couleur courante). [wrap] : la dernière colonne
     * recouvre la première (révolution).
     */
    fun grid(rows: Int, cols: Int, p: FloatArray, uv: FloatArray, ref: FloatArray, colors: FloatArray?, wrap: Boolean) {
        val base = nv
        for (i in 0 until rows) for (j in 0 until cols) {
            val k = i * cols + j
            val jl = if (j > 0) j - 1 else if (wrap) cols - 2 else 0
            val jr = if (j < cols - 1) j + 1 else if (wrap) 1 else cols - 1
            val ia = max(0, i - 1); val ib = min(rows - 1, i + 1)
            val l = (i * cols + jl) * 3; val r = (i * cols + jr) * 3; val a = (ia * cols + j) * 3; val b = (ib * cols + j) * 3
            val ux = p[r] - p[l]; val uy = p[r + 1] - p[l + 1]; val uz = p[r + 2] - p[l + 2]
            val vx = p[b] - p[a]; val vy = p[b + 1] - p[a + 1]; val vz = p[b + 2] - p[a + 2]
            var nx = vy * uz - vz * uy; var ny = vz * ux - vx * uz; var nz = vx * uy - vy * ux
            var ln = sqrt(nx * nx + ny * ny + nz * nz)
            val rx = ref[k * 3]; val ry = ref[k * 3 + 1]; val rz = ref[k * 3 + 2]
            if (ln < 1e-7f) { nx = rx; ny = ry; nz = rz; ln = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-7f) }
            else if (nx * rx + ny * ry + nz * rz < 0f) { nx = -nx; ny = -ny; nz = -nz }
            if (colors != null) { cr = colors[k * 4]; cg = colors[k * 4 + 1]; cb = colors[k * 4 + 2]; ca = colors[k * 4 + 3] }
            vtx(p[k * 3], p[k * 3 + 1], p[k * 3 + 2], nx / ln, ny / ln, nz / ln, uv[k * 2], uv[k * 2 + 1])
        }
        for (i in 0 until rows - 1) for (j in 0 until cols - 1) {
            val a = base + i * cols + j; val b = a + 1; val c = a + cols + 1; val d = a + cols
            // orientation : la face suit la normale moyenne des sommets
            val o = a * SV; val oc = c * SV; val ob = b * SV; val od = d * SV
            val e1x = v[ob] - v[o]; val e1y = v[ob + 1] - v[o + 1]; val e1z = v[ob + 2] - v[o + 2]
            val e2x = v[od] - v[o]; val e2y = v[od + 1] - v[o + 1]; val e2z = v[od + 2] - v[o + 2]
            val fx = e1y * e2z - e1z * e2y; val fy = e1z * e2x - e1x * e2z; val fz = e1x * e2y - e1y * e2x
            val sx = v[o + 3] + v[ob + 3] + v[oc + 3] + v[od + 3]; val sy = v[o + 4] + v[ob + 4] + v[oc + 4] + v[od + 4]; val sz = v[o + 5] + v[ob + 5] + v[oc + 5] + v[od + 5]
            if (fx * sx + fy * sy + fz * sz >= 0f) { tri(a, b, c); tri(a, c, d) } else { tri(a, c, b); tri(a, d, c) }
        }
    }

    /**
     * Révolution autour de y : profil (ys, rs) de bas en haut, [seg] secteurs. [disp](u, v) multiplie le rayon
     * (écorce, côtes), [color](u, v) règle la couleur courante, v = abscisse curviligne normalisée * [vMax].
     */
    fun lathe(ys: FloatArray, rs: FloatArray, seg: Int, disp: ((Float, Float) -> Float)? = null, color: ((Float, Float) -> Unit)? = null, vMax: Float = 1f) {
        val rows = ys.size; val cols = seg + 1
        val p = FloatArray(rows * cols * 3); val uv = FloatArray(rows * cols * 2); val ref = FloatArray(rows * cols * 3)
        val cl = if (color != null) FloatArray(rows * cols * 4) else null
        val arc = FloatArray(rows)
        for (i in 1 until rows) { val dy = ys[i] - ys[i - 1]; val dr = rs[i] - rs[i - 1]; arc[i] = arc[i - 1] + sqrt(dy * dy + dr * dr) }
        val tot = arc[rows - 1].coerceAtLeast(1e-6f)
        for (i in 0 until rows) {
            val vv = arc[i] / tot
            val dyp = ys[min(rows - 1, i + 1)] - ys[max(0, i - 1)]; val drp = rs[min(rows - 1, i + 1)] - rs[max(0, i - 1)]
            for (j in 0 until cols) {
                val u = j.toFloat() / seg; val th = u * TAU
                val d = disp?.invoke(u, vv) ?: 1f
                val rr = rs[i] * d
                val k = i * cols + j
                p[k * 3] = cos(th) * rr; p[k * 3 + 1] = ys[i]; p[k * 3 + 2] = sin(th) * rr
                uv[k * 2] = u; uv[k * 2 + 1] = vv * vMax
                // normale de référence : celle du profil (pôles compris)
                var nr = dyp; var ny = -drp
                if (rs[i] < 1e-5f) { nr = 0f; ny = if (i == 0) -1f else 1f }
                ref[k * 3] = cos(th) * nr; ref[k * 3 + 1] = ny; ref[k * 3 + 2] = sin(th) * nr
                if (cl != null) { color!!.invoke(u, vv); cl[k * 4] = cr; cl[k * 4 + 1] = cg; cl[k * 4 + 2] = cb; cl[k * 4 + 3] = ca }
            }
        }
        grid(rows, cols, p, uv, ref, cl, true)
    }

    /** Tube de A vers B (rayons r0 -> r1), [rows] anneaux, [seg] secteurs, [bend] courbure latérale (m). */
    fun tube(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, r0: Float, r1: Float, seg: Int, rows: Int = 2,
             bendX: Float = 0f, bendZ: Float = 0f, color: ((Float) -> Unit)? = null, u0: Float = 0.5f, v0: Float = 0.95f) {
        val dx = bx - ax; val dy = by - ay; val dz = bz - az
        val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-5f)
        val fx = dx / len; val fy = dy / len; val fz = dz / len
        // repère perpendiculaire
        var px = -fz; var py = 0f; var pz = fx
        if (abs(fy) > 0.9f) { px = 1f; py = 0f; pz = 0f }
        var pl = sqrt(px * px + py * py + pz * pz); px /= pl; py /= pl; pz /= pl
        var qx = fy * pz - fz * py; var qy = fz * px - fx * pz; var qz = fx * py - fy * px
        pl = sqrt(qx * qx + qy * qy + qz * qz); qx /= pl; qy /= pl; qz /= pl
        val cols = seg + 1
        val p = FloatArray(rows * cols * 3); val uv = FloatArray(rows * cols * 2); val ref = FloatArray(rows * cols * 3)
        val cl = if (color != null) FloatArray(rows * cols * 4) else null
        for (i in 0 until rows) {
            val t = i.toFloat() / (rows - 1)
            val bend = 4f * t * (1f - t)
            val cx = ax + dx * t + bendX * bend; val cy = ay + dy * t; val cz = az + dz * t + bendZ * bend
            val rr = mixf(r0, r1, t)
            if (cl != null) color!!.invoke(t)
            for (j in 0 until cols) {
                val th = j.toFloat() / seg * TAU; val c = cos(th); val s = sin(th)
                val nx = px * c + qx * s; val ny = py * c + qy * s; val nz = pz * c + qz * s
                val k = i * cols + j
                p[k * 3] = cx + nx * rr; p[k * 3 + 1] = cy + ny * rr; p[k * 3 + 2] = cz + nz * rr
                ref[k * 3] = nx; ref[k * 3 + 1] = ny; ref[k * 3 + 2] = nz
                uv[k * 2] = u0; uv[k * 2 + 1] = v0
                if (cl != null) { cl[k * 4] = cr; cl[k * 4 + 1] = cg; cl[k * 4 + 2] = cb; cl[k * 4 + 3] = ca }
            }
        }
        grid(rows, cols, p, uv, ref, cl, true)
    }

    /** Boule déformée par du bruit (feuillage, rocher, coussin taillé) : centre, rayons, bruit [amp]. [color](nx, ny, nz, noise). */
    fun blob(cx: Float, cy: Float, cz: Float, rx: Float, ry: Float, rz: Float, seed: Int, amp: Float, lat: Int = 9, lon: Int = 14,
             flatBottom: Float = -2f, u0: Float = -1f, color: ((Float, Float, Float, Float) -> Unit)? = null) {
        val rows = lat + 1; val cols = lon + 1
        val p = FloatArray(rows * cols * 3); val uv = FloatArray(rows * cols * 2); val ref = FloatArray(rows * cols * 3)
        val cl = if (color != null) FloatArray(rows * cols * 4) else null
        for (i in 0 until rows) {
            val ph = i.toFloat() / lat * PI.toFloat()
            for (j in 0 until cols) {
                val th = j.toFloat() / lon * TAU
                val dx = sin(ph) * cos(th); val dy = -cos(ph); val dz = sin(ph) * sin(th)
                val nz = SN.fbm3(dx * 1.7f + seed, dy * 1.7f, dz * 1.7f, 3, seed)
                val d = 1f + (nz - 0.5f) * 2f * amp
                val k = i * cols + j
                var yy = dy * ry * d
                if (yy < flatBottom * ry) yy = flatBottom * ry + (yy - flatBottom * ry) * 0.15f
                p[k * 3] = cx + dx * rx * d; p[k * 3 + 1] = cy + yy; p[k * 3 + 2] = cz + dz * rz * d
                ref[k * 3] = dx / rx; ref[k * 3 + 1] = dy / ry; ref[k * 3 + 2] = dz / rz
                uv[k * 2] = if (u0 >= 0f) u0 else j.toFloat() / lon * 2f; uv[k * 2 + 1] = if (u0 >= 0f) 0.95f else i.toFloat() / lat
                if (cl != null) { color!!.invoke(dx, dy, dz, nz); cl[k * 4] = cr; cl[k * 4 + 1] = cg; cl[k * 4 + 2] = cb; cl[k * 4 + 3] = ca }
            }
        }
        grid(rows, cols, p, uv, ref, cl, true)
    }

    /**
     * Feuille en volume (pétiole à l'origine, pointe en +y) : largeur [width], pliée le long de la nervure ([fold]),
     * recourbée vers l'arrière ([curl]). uv : u en travers, v le long (0..[vMax]) — le haut de la texture reste libre.
     */
    fun leaf(len: Float, width: Float, fold: Float, curl: Float, vMax: Float = 0.875f, tipPow: Float = 0.85f) {
        val rows = 8; val cols = 5
        val p = FloatArray(rows * cols * 3); val uv = FloatArray(rows * cols * 2); val ref = FloatArray(rows * cols * 3)
        for (i in 0 until rows) {
            val t = i.toFloat() / (rows - 1)
            val w = width * sin(PI.toFloat() * t.pow(tipPow)).coerceAtLeast(0f).pow(0.8f) + (if (i == 0) width * 0.06f else 0f)
            for (j in 0 until cols) {
                val s = j.toFloat() / (cols - 1) * 2f - 1f
                val k = i * cols + j
                p[k * 3] = s * w; p[k * 3 + 1] = t * len; p[k * 3 + 2] = abs(s) * w * fold - curl * t * t * len
                ref[k * 3] = 0f; ref[k * 3 + 1] = 0f; ref[k * 3 + 2] = 1f
                uv[k * 2] = (s + 1f) / 2f; uv[k * 2 + 1] = t * vMax
            }
        }
        grid(rows, cols, p, uv, ref, null, false)
    }

    /** Carte plate (pour les touffes de feuillage du décor) : centre, demi-axes a et b, normale n (souvent celle de la boule). */
    fun card(cx: Float, cy: Float, cz: Float, ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, nx: Float, ny: Float, nz: Float,
             u0: Float = 0f, v0: Float = 0f, u1: Float = 1f, v1: Float = 1f) {
        val i0 = vtx(cx - ax - bx, cy - ay - by, cz - az - bz, nx, ny, nz, u0, v1)
        val i1 = vtx(cx + ax - bx, cy + ay - by, cz + az - bz, nx, ny, nz, u1, v1)
        val i2 = vtx(cx + ax + bx, cy + ay + by, cz + az + bz, nx, ny, nz, u1, v0)
        val i3 = vtx(cx - ax + bx, cy - ay + by, cz - az + bz, nx, ny, nz, u0, v0)
        tri(i0, i1, i2); tri(i0, i2, i3)
    }
}

// ---------------------------------------------------------------------------- textures procédurales

internal object SliceTex {
    private fun argb(r: Float, g: Float, b: Float, a: Float = 1f): Int =
        ((a.coerceIn(0f, 1f) * 255f + 0.5f).toInt() shl 24) or ((r.coerceIn(0f, 1f) * 255f + 0.5f).toInt() shl 16) or
            ((g.coerceIn(0f, 1f) * 255f + 0.5f).toInt() shl 8) or (b.coerceIn(0f, 1f) * 255f + 0.5f).toInt()

    private inline fun make(w: Int, h: Int, repeat: Boolean, fn: (Float, Float) -> Int): STex {
        val px = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) px[y * w + x] = fn((x + 0.5f) / w, (y + 0.5f) / h)
        return STex.of(w, h, px, repeat)
    }

    fun white(): STex = STex.of(4, 4, IntArray(16) { -1 }, true, mip = false)

    /** Écorce : sillons verticaux sinueux, crêtes claires, taches de lichen. Raccord en u et en v. */
    fun bark(): STex = make(256, 256, true) { u, v ->
        val w = SN.fbm(u * 4f, v * 3f, 3, 11, 4, 3)
        val ridge = abs(sin((u * 9f + (w - 0.5f) * 1.6f) * PI.toFloat()))
        val fine = SN.fbm(u * 32f, v * 6f, 2, 13, 32, 6)
        var r = mixf(0.20f, 0.56f, ridge.pow(0.7f)) * (0.82f + 0.3f * fine)
        var g = r * 0.80f; var b = r * 0.62f
        val lic = sstep(0.62f, 0.72f, SN.fbm(u * 6f, v * 6f, 3, 17, 6, 6))
        r = mixf(r, 0.58f, lic * 0.6f); g = mixf(g, 0.62f, lic * 0.6f); b = mixf(b, 0.48f, lic * 0.6f)
        argb(r, g, b)
    }

    /** Peau de bambou : vert, fines stries verticales, reflets jaunes. Les nœuds sont dessinés par le shader. */
    fun bamboo(): STex = make(128, 256, true) { u, v ->
        val s = SN.vn(u * 64f, v * 2f, 5, 64, 2)
        val p = SN.fbm(u * 4f, v * 3f, 3, 7, 4, 3)
        val k = 0.86f + 0.16f * s
        argb((0.50f + 0.20f * sstep(0.55f, 0.85f, p)) * k, (0.68f + 0.08f * p) * k, 0.22f * k)
    }

    /** Peaux de fruits : u = tour, v = de la base (0) à la tige (1). */
    fun apple(): STex = make(256, 256, true) { u, v ->
        val streak = SN.fbm(u * 24f, v * 3f, 3, 21, 24, 3)
        val side = (0.5f + 0.5f * cos((u - 0.3f) * TAU)).pow(3f)
        var r = mixf(0.58f, 0.88f, streak); var g = mixf(0.04f, 0.16f, streak); var b = mixf(0.05f, 0.10f, streak)
        val y = side * (0.55f + 0.45f * (1f - streak)) * 0.7f
        r = mixf(r, 0.96f, y); g = mixf(g, 0.70f, y); b = mixf(b, 0.20f, y)
        val cx = floor(u * 40f); val cy = floor(v * 26f)
        val ox = SN.hash(cx.toInt(), cy.toInt(), 3); val oy = SN.hash(cx.toInt(), cy.toInt(), 4)
        val dd = sqrt(((u * 40f - cx) - ox).let { it * it } + ((v * 26f - cy) - oy).let { it * it })
        val dot = 1f - sstep(0.10f, 0.18f, dd)
        r = mixf(r, 1f, dot * 0.5f); g = mixf(g, 0.85f, dot * 0.5f); b = mixf(b, 0.55f, dot * 0.5f)
        val pole = max(1f - sstep(0f, 0.14f, v), sstep(0.86f, 1f, v))
        r = mixf(r, 0.62f, pole * 0.7f); g = mixf(g, 0.55f, pole * 0.7f); b = mixf(b, 0.16f, pole * 0.7f)
        argb(r, g, b)
    }
    private fun pores(u: Float, v: Float, s: Int, freqU: Float, freqV: Float): Float {
        val n = SN.vn(u * freqU, v * freqV, s, freqU.toInt(), freqV.toInt())
        return 1f - 0.16f * sstep(0.6f, 0.85f, n)
    }
    fun orange(): STex = make(256, 256, true) { u, v ->
        val p = pores(u, v, 31, 96f, 48f) * (0.92f + 0.12f * SN.fbm(u * 8f, v * 4f, 3, 33, 8, 4))
        val tip = sstep(0.95f, 1f, v)
        argb(mixf(0.98f, 0.45f, tip) * p, mixf(0.55f, 0.45f, tip) * p, mixf(0.06f, 0.10f, tip) * p)
    }
    fun lemon(): STex = make(256, 256, true) { u, v ->
        val p = pores(u, v, 41, 96f, 48f) * (0.92f + 0.12f * SN.fbm(u * 8f, v * 4f, 3, 43, 8, 4))
        val tips = max(1f - sstep(0f, 0.08f, v), sstep(0.92f, 1f, v))
        argb(mixf(0.98f, 0.70f, tips) * p, mixf(0.86f, 0.78f, tips) * p, mixf(0.18f, 0.12f, tips) * p)
    }
    fun pear(): STex = make(256, 256, true) { u, v ->
        val m = SN.fbm(u * 6f, v * 5f, 3, 51, 6, 5)
        val blush = (0.5f + 0.5f * cos((u - 0.6f) * TAU)).pow(4f) * sstep(0.1f, 0.6f, v) * 0.6f
        var r = mixf(0.70f, 0.86f, m); var g = mixf(0.72f, 0.80f, m); var b = 0.22f
        r = mixf(r, 0.90f, blush); g = mixf(g, 0.48f, blush); b = mixf(b, 0.18f, blush)
        val sp = sstep(0.72f, 0.8f, SN.vn(u * 80f, v * 60f, 53, 80, 60))
        r = mixf(r, 0.50f, sp * 0.7f); g = mixf(g, 0.36f, sp * 0.7f); b = mixf(b, 0.14f, sp * 0.7f)
        val top = sstep(0.88f, 1f, v)
        argb(mixf(r, 0.52f, top * 0.6f), mixf(g, 0.40f, top * 0.6f), mixf(b, 0.16f, top * 0.6f))
    }
    fun melon(): STex = make(256, 256, true) { u, v ->
        val j = SN.fbm(u * 32f, v * 12f, 3, 61, 32, 12)
        val st = 0.5f + 0.5f * sin((u * 14f + 0.12f * sin(v * PI.toFloat() * 7f) + (j - 0.5f) * 0.5f) * TAU)
        val k = sstep(0.35f, 0.65f, st)
        val m = 0.9f + 0.15f * SN.fbm(u * 10f, v * 10f, 2, 63, 10, 10)
        argb(mixf(0.08f, 0.40f, k) * m, mixf(0.27f, 0.62f, k) * m, mixf(0.08f, 0.22f, k) * m)
    }
    fun strawberry(): STex = make(256, 256, true) { u, v ->
        var r = 0.86f; var g = 0.06f; var b = 0.10f
        val top = sstep(0.80f, 1f, v)
        r = mixf(r, 0.95f, top * 0.5f); g = mixf(g, 0.55f, top * 0.6f); b = mixf(b, 0.35f, top * 0.4f)
        val rows = 16f; val ry = v * rows; val row = floor(ry)
        val cols = 18f; val cx = u * cols + (if (row.toInt() % 2 == 0) 0f else 0.5f)
        val fx = cx - floor(cx) - 0.5f; val fy = ry - row - 0.5f
        val d = sqrt(fx * fx / 0.09f + fy * fy / 0.16f)
        val pit = 1f - sstep(0.7f, 1.2f, d); val seed = 1f - sstep(0.35f, 0.55f, d)
        r *= 1f - 0.35f * pit; g *= 1f - 0.35f * pit; b *= 1f - 0.35f * pit
        r = mixf(r, 0.98f, seed * 0.85f); g = mixf(g, 0.80f, seed * 0.85f); b = mixf(b, 0.30f, seed * 0.85f)
        val sh = 0.92f + 0.1f * SN.fbm(u * 10f, v * 10f, 2, 71, 10, 10)
        argb(r * sh, g * sh, b * sh)
    }
    /** Paille torsadée du nid (coque). */
    fun straw(): STex = make(128, 128, true) { u, v ->
        val f = 0.5f + 0.5f * sin((u * 24f + v * 6f + SN.vn(u * 24f, v * 8f, 81, 24, 8) * 0.8f) * TAU)
        val n = 0.85f + 0.2f * SN.fbm(u * 16f, v * 16f, 2, 83, 16, 16)
        argb(mixf(0.66f, 0.92f, f) * n, mixf(0.46f, 0.72f, f) * n, mixf(0.18f, 0.34f, f) * n)
    }
    /** Feuille : nervure centrale claire, nervures latérales, bord un peu plus clair ; bande blanche en haut (tiges). */
    fun leaf(): STex = make(128, 256, false) { u, v ->
        if (v > 0.9f) return@make argb(1f, 1f, 1f)
        val t = v / 0.875f
        val x = abs(u - 0.5f) * 2f
        var r = mixf(0.20f, 0.34f, x); var g = mixf(0.50f, 0.64f, x); var b = mixf(0.12f, 0.20f, x)
        val mid = 1f - sstep(0.03f, 0.07f, x)
        val lat = 1f - sstep(0.0f, 0.06f, abs(((t * 7f - x * 1.6f) % 1f + 1f) % 1f - 0.5f) * 2f - 0.88f)
        val vein = max(mid, lat * 0.6f * sstep(0.05f, 0.2f, x))
        r = mixf(r, 0.62f, vein); g = mixf(g, 0.82f, vein); b = mixf(b, 0.38f, vein)
        val n = 0.9f + 0.12f * SN.fbm(u * 12f, v * 24f, 2, 91)
        argb(r * n, g * n, b * n)
    }
    /** Pierre : gris chaud tacheté. */
    fun stone(): STex = make(256, 256, true) { u, v ->
        val a = SN.fbm(u * 8f, v * 8f, 4, 101, 8, 8); val b2 = SN.vn(u * 64f, v * 64f, 103, 64, 64)
        val k = (0.78f + 0.35f * (a - 0.5f)) * (0.92f + 0.12f * b2) * (1f - 0.25f * sstep(0.75f, 0.9f, b2))
        argb(0.86f * k, 0.84f * k, 0.80f * k)
    }
    /** Gris de détail (sol, gravier, troncs lointains) : multiplie les couleurs de sommet. */
    fun noise(): STex = make(256, 256, true) { u, v ->
        val a = SN.fbm(u * 16f, v * 16f, 4, 111, 16, 16); val b = SN.vn(u * 128f, v * 128f, 113, 128, 128)
        val k = 0.80f + 0.22f * a + 0.10f * (b - 0.5f)
        argb(k, k, k)
    }
    /** Herbe / mousse du sol : brins fins, touffes claires. */
    fun grass(): STex = make(256, 256, true) { u, v ->
        val a = SN.fbm(u * 8f, v * 8f, 3, 121, 8, 8)
        val bl = SN.vn(u * 140f, v * 36f, 123, 140, 36)
        val k = 0.78f + 0.25f * a + 0.18f * (bl - 0.5f)
        argb(k * 0.95f, k, k * 0.85f)
    }

    /** Touffe de feuilles détourées (cartes de feuillage) : feuilles ovales qui se chevauchent, nuances de gris (teinte par sommet). */
    fun foliage(seed: Int, narrow: Boolean): STex {
        val n = 128
        val px = IntArray(n * n)
        val rnd = Random(seed)
        val cnt = if (narrow) 26 else 30
        for (k in 0 until cnt) {
            val cx: Float; val cy: Float; val ang: Float; val len: Float; val wid: Float
            if (narrow) {   // bambou : feuilles longues et fines en éventail depuis un point
                val a = (rnd.nextFloat() - 0.5f) * 2.6f - PI.toFloat() / 2f
                len = 0.34f + rnd.nextFloat() * 0.14f; wid = 0.045f + rnd.nextFloat() * 0.02f
                val st = 0.15f + rnd.nextFloat() * 0.25f
                cx = 0.5f + cos(a) * (st + len / 2f); cy = 0.86f + sin(a) * (st + len / 2f); ang = a
            } else {
                val a = rnd.nextFloat() * TAU; val d = sqrt(rnd.nextFloat()) * 0.30f
                cx = 0.5f + cos(a) * d; cy = 0.5f + sin(a) * d; ang = rnd.nextFloat() * TAU
                len = 0.20f + rnd.nextFloat() * 0.10f; wid = len * (0.42f + rnd.nextFloat() * 0.12f)
            }
            val shade = 0.62f + rnd.nextFloat() * 0.38f
            val ca = cos(ang); val sa = sin(ang)
            val r = (len / 2f + 0.02f) * n
            val x0 = max(0, ((cx * n) - r).toInt()); val x1 = min(n - 1, ((cx * n) + r).toInt())
            val y0 = max(0, ((cy * n) - r).toInt()); val y1 = min(n - 1, ((cy * n) + r).toInt())
            for (y in y0..y1) for (x in x0..x1) {
                val dx = (x + 0.5f) / n - cx; val dy = (y + 0.5f) / n - cy
                val along = (dx * ca + dy * sa) / (len / 2f); val across = (-dx * sa + dy * ca) / (wid / 2f)
                if (abs(along) > 1f) continue
                val prof = sqrt(1f - along * along) * (1f - 0.35f * along)   // pointe d'un côté
                val e = abs(across) / max(prof, 0.01f)
                if (e > 1f) continue
                val cov = ((1f - e) * wid / 2f * n / max(prof, 0.2f)).coerceIn(0f, 1f)
                val mid = if (abs(across) < 0.12f) 1.12f else 1f
                val lightSide = if (across > 0f) 1.06f else 0.94f
                val k2 = (shade * mid * lightSide).coerceAtMost(1f)
                val old = px[y * n + x]; val oa = ((old ushr 24) and 255) / 255f
                val a = max(oa, cov)
                px[y * n + x] = argb(k2, k2, k2, a)
            }
        }
        return STex.of(n, n, px, false)
    }

    /** Profil des objets coupables (rayon / y), une rangée par objet : la face de coupe sait ce qui est « dedans ». */
    fun profile(rows: Array<FloatArray?>): STex {
        val w = 128; val h = 16
        val px = IntArray(w * h)
        for (rIdx in 0 until h) {
            val prof = rows.getOrNull(rIdx)
            for (x in 0 until w) {
                val r = if (prof == null) 0f else prof[(x * (prof.size - 1)) / (w - 1)]
                val c = (r.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
                px[rIdx * w + x] = (255 shl 24) or (c shl 16) or (c shl 8) or c
            }
        }
        return STex.of(w, h, px, false, mip = false)
    }

    /**
     * Ciel de fin d'après-midi (azimut -100°..100°, élévation 70°..-6°) : dégradé or -> rose -> bleu, grand halo du soleil,
     * nuages éclairés par en dessous (bords dorés, creux lavande).
     */
    fun sky(sunAz: Float, sunEl: Float): STex {
        val w = 512; val h = 256
        val px = IntArray(w * h)
        val sx = sin(sunAz) * cos(sunEl); val sy = sin(sunEl); val sz = -cos(sunAz) * cos(sunEl)
        for (y in 0 until h) for (x in 0 until w) {
            val az = ((x + 0.5f) / w - 0.5f) * 3.4907f
            val el = 1.2217f - (y + 0.5f) / h * 1.3265f
            val dx = sin(az) * cos(el); val dy = sin(el); val dz = -cos(az) * cos(el)
            val t = (el / 0.75f).coerceIn(0f, 1f)
            // dégradé : horizon doré, bande rosée, zénith bleu lavande
            var r = mixf(1.0f, 0.97f, sstep(0f, 0.22f, t)); var g = mixf(0.80f, 0.70f, sstep(0f, 0.22f, t)); var b = mixf(0.56f, 0.66f, sstep(0f, 0.22f, t))
            val up = sstep(0.12f, 1f, t)
            r = mixf(r, 0.42f, up); g = mixf(g, 0.55f, up); b = mixf(b, 0.84f, up)
            if (el < 0f) { val k = sstep(0f, -0.1f, el); r = mixf(r, 0.86f, k); g = mixf(g, 0.72f, k); b = mixf(b, 0.62f, k) }
            val sd = max(0f, dx * sx + dy * sy + dz * sz)
            val halo = sd.pow(10f) * 0.55f + sd.pow(60f) * 0.45f
            r += 0.40f * halo; g += 0.26f * halo; b += 0.08f * halo
            // nuages : bandes étirées, plus fines près de l'horizon
            if (el > 0.02f) {
                val cu = az * 2.2f; val cv = el * 6.5f / (0.35f + el)
                val dens = SN.fbm(cu * 2f, cv * 3f, 5, 131)
                val cover = sstep(0.50f, 0.70f, dens) * sstep(0.03f, 0.12f, el) * (1f - sstep(0.55f, 0.95f, el) * 0.7f)
                if (cover > 0f) {
                    val dl = SN.fbm(cu * 2f - sx * 0.08f, cv * 3f + 0.10f, 5, 131)
                    val lit = ((dens - dl) * 6f + 0.5f).coerceIn(0f, 1f)
                    val toSun = sd.pow(4f)
                    val cr = mixf(0.78f, 1.0f, lit) + 0.10f * toSun; val cg = mixf(0.62f, 0.84f, lit) + 0.04f * toSun; val cb = mixf(0.74f, 0.66f, lit)
                    val a = cover * 0.92f
                    r = mixf(r, cr, a); g = mixf(g, cg, a); b = mixf(b, cb, a)
                }
            }
            px[y * w + x] = argb(r, g, b)
        }
        return STex.of(w, h, px, false)
    }

    /**
     * Atlas des particules (4 x 4 cases de 128 px) : 0 feuille, 1 pétale, 2 copeau, 3 disque doux, 4 étincelle, 5 anneau,
     * 6 faisceau (traînée de lame), 7 fumée, 8 trait, 9 pépin, 10 feuille d'érable, 11 halo de vignette, 12 goutte allongée.
     */
    fun atlas(): STex {
        val n = 512; val c = 128
        val px = IntArray(n * n)
        fun cell(i: Int, fn: (Float, Float) -> Int) {
            val ox = (i % 4) * c; val oy = (i / 4) * c
            for (y in 0 until c) for (x in 0 until c) px[(oy + y) * n + ox + x] = fn((x + 0.5f) / c * 2f - 1f, (y + 0.5f) / c * 2f - 1f)
        }
        cell(0) { x, y ->   // feuille ovale, pointe en haut
            val t = (-y + 0.85f) / 1.7f
            if (t !in 0f..1f) return@cell 0
            val w = 0.48f * sin(PI.toFloat() * t.pow(0.85f))
            val e = abs(x) / max(w, 0.001f)
            if (e > 1f) 0 else { val k = if (abs(x) < 0.04f) 1f else 0.86f + 0.1f * (1f - e); argb(k, k, k, ((1f - e) * 8f).coerceIn(0f, 1f)) }
        }
        cell(1) { x, y ->   // pétale arrondi à encoche
            val yy = y + 0.1f
            val e = sqrt(x * x / 0.30f + yy * yy / 0.72f)
            val notch = sqrt(x * x + (y + 0.95f) * (y + 0.95f)) < 0.18f
            if (e > 1f || notch) 0 else argb(1f, 1f - 0.1f * (1f - e), 1f - 0.05f * (1f - e), ((1f - e) * 10f).coerceIn(0f, 1f))
        }
        cell(2) { x, y ->   // copeau : éclat irrégulier avec fil du bois
            val a = atan2(y, x); val r = sqrt(x * x + y * y)
            val lim = 0.55f + 0.25f * sin(a * 3f + 1f) + 0.12f * sin(a * 7f)
            if (r > lim * 0.95f) 0 else { val gr = 0.85f + 0.15f * sin(y * 40f + x * 6f); argb(gr, gr * 0.96f, gr * 0.9f, ((lim * 0.95f - r) * 12f).coerceIn(0f, 1f)) }
        }
        cell(3) { x, y -> val d = sqrt(x * x + y * y); val a = exp(-d * d * 4.5f) * (1f - sstep(0.85f, 1f, d)); argb(1f, 1f, 1f, a) }
        cell(4) { x, y ->
            val d = sqrt(x * x + y * y)
            val rays = exp(-abs(x) * 30f) * exp(-abs(y) * 2.5f) + exp(-abs(y) * 30f) * exp(-abs(x) * 2.5f)
            val a = (rays + exp(-d * d * 30f) + 0.35f * exp(-d * d * 6f)) * (1f - sstep(0.85f, 1f, d))
            argb(1f, 1f, 1f, a.coerceIn(0f, 1f))
        }
        cell(5) { x, y -> val d = sqrt(x * x + y * y); val a = exp(-(d - 0.78f) * (d - 0.78f) * 260f) + 0.25f * exp(-(d - 0.72f) * (d - 0.72f) * 40f); argb(1f, 1f, 1f, (a * (1f - sstep(0.92f, 1f, d))).coerceIn(0f, 1f)) }
        cell(6) { _, y ->   // faisceau : cœur net + halo, selon la largeur uniquement
            val d = abs(y)
            val a = (exp(-d * d * 90f) + 0.55f * exp(-d * d * 9f)) * (1f - sstep(0.9f, 1f, d))
            val core = exp(-d * d * 160f)
            argb(1f, 1f - 0.0f * core, 1f, a.coerceIn(0f, 1f))
        }
        cell(7) { x, y ->
            val d = sqrt(x * x + y * y)
            val nz = SN.fbm(x * 3f + 5f, y * 3f + 5f, 4, 141)
            val a = (1f - sstep(0.35f, 0.95f, d + (nz - 0.5f) * 0.5f)) * (0.6f + 0.4f * nz)
            argb(1f, 1f, 1f, a.coerceIn(0f, 1f))
        }
        cell(8) { x, y -> val a = exp(-y * y * 60f) * (1f - x * x) ; argb(1f, 1f, 1f, a.coerceIn(0f, 1f)) }
        cell(9) { x, y ->   // pépin en goutte
            val yy = y * 1.1f
            val w = 0.42f * sqrt((1f - yy * yy).coerceAtLeast(0f)) * (0.55f + 0.45f * (yy + 1f) / 2f)
            val e = abs(x) / max(w, 0.001f)
            if (abs(yy) > 1f || e > 1f) 0 else { val k = 0.7f + 0.3f * (1f - e); argb(k, k, k, ((1f - e) * 8f).coerceIn(0f, 1f)) }
        }
        cell(10) { x, y ->  // feuille d'érable à cinq lobes
            val a = atan2(x, -y); val r = sqrt(x * x + y * y)
            val lobes = 0.55f + 0.32f * abs(cos(a * 2.5f)).pow(0.6f) - (if (abs(a) > 2.4f) 0.35f else 0f)
            val stem = abs(x) < 0.03f && y > 0f && y < 0.85f
            if (r > lobes * 0.95f && !stem) 0 else { val k = if (abs(cos(a * 2.5f)) > 0.97f) 1f else 0.85f; argb(k, k, k, if (stem) 1f else ((lobes * 0.95f - r) * 14f).coerceIn(0f, 1f)) }
        }
        cell(11) { x, y -> val d = sqrt(x * x + y * y); argb(0f, 0f, 0f, sstep(0.45f, 1.0f, d)) }
        cell(12) { x, y -> val d = sqrt(x * x * 3.5f + y * y); val a = 1f - sstep(0.6f, 1f, d); argb(1f, 1f, 1f, a) }
        cell(13) { x, y ->  // langue de flamme (Épée de feu) : base ronde en bas, pointe ondulée en haut, cœur jaune pâle, bord orange
            val u = (0.86f - y) / 1.78f                       // 0 = base, 1 = pointe
            if (u !in 0f..1f) return@cell 0
            val w = 0.60f * (1f - u).pow(0.85f) * sqrt(min(1f, u * 3.2f)) + 0.004f
            val off = 0.10f * sin(u * 6.5f) * u
            val e = abs(x - off) / w
            if (e >= 1f) return@cell 0
            val a = (1f - e * e) * (1f - 0.35f * u * u) * sstep(0f, 0.06f, u)
            val core = (1f - sstep(0.15f, 0.65f, e)) * (1f - sstep(0.25f, 0.85f, u))
            argb(1f, 0.52f + 0.46f * core, 0.10f + 0.62f * core * core, a.coerceIn(0f, 1f))
        }
        return STex.of(n, n, px, false)
    }
}
