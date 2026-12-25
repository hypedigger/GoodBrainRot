package com.goodbrainrot.app.ui.island

import android.opengl.GLES20
import android.opengl.Matrix
import com.goodbrainrot.app.ui.garden.SN
import com.goodbrainrot.app.ui.garden.TAU
import com.goodbrainrot.app.ui.garden.sstep
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// L'île aux jeux en 3D — fabrique de géométrie (hors thread GL).
// Constructeur de maillages indexés à repère courant (comme celui du Jardinier
// Zen) mais avec un sommet plus riche : couleur + occlusion, et quatre canaux
// de matériau (relief « pâte à modeler », balancement au vent, ombre portée
// précalculée, zone repeinte par le shader). Les ombres et l'occlusion sont
// cuites une fois pour toutes sur les sommets, à partir de primitives simples
// (sphères, capsules) et du relief du sol : aucune carte d'ombre par image.
// ===========================================================================

/** Flottants par sommet : position(3) normale(3) couleur rgb + occlusion(4) matériau(4) = relief, vent, ombre, peinture. */
internal const val IV = 14

/** Maillage indexé statique (VBO + IBO), recréé tout seul quand le contexte GL change ([gen]). */
internal class IMesh(val v: FloatArray, val ix: ShortArray) {
    val count = ix.size
    val tris get() = count / 3
    private var vbo = 0; private var ibo = 0; private var gen = -1
    fun bind(g: Int) {
        if (gen != g) {
            val ids = IntArray(2); GLES20.glGenBuffers(2, ids, 0); vbo = ids[0]; ibo = ids[1]; gen = g
            val fb = ByteBuffer.allocateDirect(v.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer(); fb.put(v).position(0)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, v.size * 4, fb, GLES20.GL_STATIC_DRAW)
            val sb = ByteBuffer.allocateDirect(ix.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer(); sb.put(ix).position(0)
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo)
            GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, ix.size * 2, sb, GLES20.GL_STATIC_DRAW)
        }
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo)
        GLES20.glVertexAttribPointer(0, 3, GLES20.GL_FLOAT, false, IV * 4, 0)
        GLES20.glVertexAttribPointer(1, 3, GLES20.GL_FLOAT, false, IV * 4, 12)
        GLES20.glVertexAttribPointer(2, 4, GLES20.GL_FLOAT, false, IV * 4, 24)
        GLES20.glVertexAttribPointer(3, 4, GLES20.GL_FLOAT, false, IV * 4, 40)
    }
    fun draw() = GLES20.glDrawElements(GLES20.GL_TRIANGLES, count, GLES20.GL_UNSIGNED_SHORT, 0)
}

/** Constructeur de maillage indexé ([IV] flottants par sommet) avec repère courant (rotation, échelle, translation). */
internal class IB {
    var v = FloatArray(IV * 4096); var nv = 0
    var ix = ShortArray(12288); var ni = 0
    val m = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
    private val nm = FloatArray(16); private val tmp = FloatArray(16); private var nmDirty = true
    private val stack = ArrayList<FloatArray>()
    var cr = 1f; var cg = 1f; var cb = 1f; var ao = 1f
    var fuzz = 0f; var sway = 0f; var paint = 0f
    /** Objet en cours (ses propres primitives ne l'ombrent pas) ; [contact] : assombrir près du sol. */
    var owner = 0; var contact = true
    var own = IntArray(4096); var cont = BooleanArray(4096)

    fun col(r: Float, g: Float, b: Float) { cr = r; cg = g; cb = b }
    /** Couleur 0xRRGGBB, multipliée par [k]. */
    fun hex(c: Int, k: Float = 1f) { cr = ((c shr 16) and 255) / 255f * k; cg = ((c shr 8) and 255) / 255f * k; cb = (c and 255) / 255f * k }
    fun mat(fuzz: Float = 0f, sway: Float = 0f, paint: Float = 0f) { this.fuzz = fuzz; this.sway = sway; this.paint = paint }
    fun push() { stack.add(m.copyOf()) }
    fun pop() { System.arraycopy(stack.removeAt(stack.size - 1), 0, m, 0, 16); nmDirty = true }
    fun identity() { Matrix.setIdentityM(m, 0); nmDirty = true }
    fun translate(x: Float, y: Float, z: Float) { Matrix.translateM(m, 0, x, y, z); nmDirty = true }
    fun rotate(deg: Float, x: Float, y: Float, z: Float) { Matrix.rotateM(m, 0, deg, x, y, z); nmDirty = true }
    fun scale(x: Float, y: Float = x, z: Float = x) { Matrix.scaleM(m, 0, x, y, z); nmDirty = true }

    fun vtx(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float): Int {
        if ((nv + 1) * IV > v.size) v = v.copyOf(v.size * 2)
        check(nv < 65535) { "mesh too big" }
        if (nmDirty) { Matrix.invertM(tmp, 0, m, 0); Matrix.transposeM(nm, 0, tmp, 0); nmDirty = false }
        val tx = m[0] * x + m[4] * y + m[8] * z + m[12]; val ty = m[1] * x + m[5] * y + m[9] * z + m[13]; val tz = m[2] * x + m[6] * y + m[10] * z + m[14]
        var qx = nm[0] * nx + nm[4] * ny + nm[8] * nz; var qy = nm[1] * nx + nm[5] * ny + nm[9] * nz; var qz = nm[2] * nx + nm[6] * ny + nm[10] * nz
        val l = sqrt(qx * qx + qy * qy + qz * qz).coerceAtLeast(1e-8f); qx /= l; qy /= l; qz /= l
        val o = nv * IV
        v[o] = tx; v[o + 1] = ty; v[o + 2] = tz; v[o + 3] = qx; v[o + 4] = qy; v[o + 5] = qz
        v[o + 6] = cr; v[o + 7] = cg; v[o + 8] = cb; v[o + 9] = ao
        v[o + 10] = fuzz; v[o + 11] = sway; v[o + 12] = 1f; v[o + 13] = paint
        if (nv >= own.size) { own = own.copyOf(own.size * 2); cont = cont.copyOf(cont.size * 2) }
        own[nv] = owner; cont[nv] = contact
        return nv++
    }
    fun tri(a: Int, b: Int, c: Int) {
        if (ni + 3 > ix.size) ix = ix.copyOf(ix.size * 2)
        ix[ni++] = a.toShort(); ix[ni++] = b.toShort(); ix[ni++] = c.toShort()
    }
    fun build(): IMesh = IMesh(v.copyOf(nv * IV), ix.copyOf(ni))
    val empty get() = ni == 0

    /** Retire les triangles (à partir de l'indice [from]) dont les trois sommets vérifient [drop]. */
    fun dropTris(from: Int, drop: (Float, Float, Float) -> Boolean) {
        var w = from
        var r = from
        while (r < ni) {
            val a = ix[r].toInt() and 0xFFFF; val b = ix[r + 1].toInt() and 0xFFFF; val c = ix[r + 2].toInt() and 0xFFFF
            val gone = drop(v[a * IV], v[a * IV + 1], v[a * IV + 2]) && drop(v[b * IV], v[b * IV + 1], v[b * IV + 2]) && drop(v[c * IV], v[c * IV + 1], v[c * IV + 2])
            if (!gone) { ix[w] = ix[r]; ix[w + 1] = ix[r + 1]; ix[w + 2] = ix[r + 2]; w += 3 }
            r += 3
        }
        ni = w
    }

    /**
     * Grille rows x cols ([p] = xyz par point, dans le repère courant) : normales par différences finies, orientées comme
     * [ref]. [attr] (7 flottants par point : r, g, b, occlusion, relief, vent, peinture) ou l'état courant.
     * [wrap] : la dernière colonne recouvre la première.
     */
    fun grid(rows: Int, cols: Int, p: FloatArray, ref: FloatArray, attr: FloatArray?, wrap: Boolean) {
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
            if (ln < 1e-9f) { nx = rx; ny = ry; nz = rz; ln = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-9f) }
            else if (nx * rx + ny * ry + nz * rz < 0f) { nx = -nx; ny = -ny; nz = -nz }
            if (attr != null) {
                val o = k * 7
                cr = attr[o]; cg = attr[o + 1]; cb = attr[o + 2]; ao = attr[o + 3]; fuzz = attr[o + 4]; sway = attr[o + 5]; paint = attr[o + 6]
            }
            vtx(p[k * 3], p[k * 3 + 1], p[k * 3 + 2], nx / ln, ny / ln, nz / ln)
        }
        for (i in 0 until rows - 1) for (j in 0 until cols - 1) {
            val a = base + i * cols + j; val b = a + 1; val c = a + cols + 1; val d = a + cols
            val o = a * IV; val oc = c * IV; val ob = b * IV; val od = d * IV
            val e1x = v[ob] - v[o]; val e1y = v[ob + 1] - v[o + 1]; val e1z = v[ob + 2] - v[o + 2]
            val e2x = v[od] - v[o]; val e2y = v[od + 1] - v[o + 1]; val e2z = v[od + 2] - v[o + 2]
            var fx = e1y * e2z - e1z * e2y; var fy = e1z * e2x - e1x * e2z; var fz = e1x * e2y - e1y * e2x
            if (fx * fx + fy * fy + fz * fz < 1e-14f) {   // quad dégénéré d'un côté (pôle) : on prend l'autre diagonale
                val e3x = v[oc] - v[ob]; val e3y = v[oc + 1] - v[ob + 1]; val e3z = v[oc + 2] - v[ob + 2]
                val e4x = v[od] - v[oc]; val e4y = v[od + 1] - v[oc + 1]; val e4z = v[od + 2] - v[oc + 2]
                fx = e3y * e4z - e3z * e4y; fy = e3z * e4x - e3x * e4z; fz = e3x * e4y - e3y * e4x
                fx = -fx; fy = -fy; fz = -fz
            }
            val sx = v[o + 3] + v[ob + 3] + v[oc + 3] + v[od + 3]; val sy = v[o + 4] + v[ob + 4] + v[oc + 4] + v[od + 4]; val sz = v[o + 5] + v[ob + 5] + v[oc + 5] + v[od + 5]
            if (fx * sx + fy * sy + fz * sz >= 0f) { tri(a, b, c); tri(a, c, d) } else { tri(a, c, b); tri(a, d, c) }
        }
    }

    /**
     * Révolution autour de y : profil (ys, rs) de bas en haut, [seg] secteurs. [color](u, v, y) règle la couleur courante
     * (u = tour 0..1, v = rang du profil 0..1).
     */
    fun lathe(ys: FloatArray, rs: FloatArray, seg: Int, color: ((Float, Float, Float) -> Unit)? = null) {
        val rows = ys.size; val cols = seg + 1
        val p = FloatArray(rows * cols * 3); val ref = FloatArray(rows * cols * 3)
        val at = if (color != null) FloatArray(rows * cols * 7) else null
        for (i in 0 until rows) {
            val dyp = ys[min(rows - 1, i + 1)] - ys[max(0, i - 1)]; val drp = rs[min(rows - 1, i + 1)] - rs[max(0, i - 1)]
            for (j in 0 until cols) {
                val u = j.toFloat() / seg; val th = u * TAU
                val k = i * cols + j
                p[k * 3] = cos(th) * rs[i]; p[k * 3 + 1] = ys[i]; p[k * 3 + 2] = sin(th) * rs[i]
                var nr = dyp; var ny = -drp
                if (rs[i] < 1e-5f) { nr = 0f; ny = if (i == 0) -1f else 1f }
                ref[k * 3] = cos(th) * nr; ref[k * 3 + 1] = ny; ref[k * 3 + 2] = sin(th) * nr
                if (at != null) { color!!.invoke(u, i / (rows - 1f), ys[i]); store(at, k) }
            }
        }
        grid(rows, cols, p, ref, at, true)
    }

    private fun store(at: FloatArray, k: Int) {
        val o = k * 7; at[o] = cr; at[o + 1] = cg; at[o + 2] = cb; at[o + 3] = ao; at[o + 4] = fuzz; at[o + 5] = sway; at[o + 6] = paint
    }

    /** Boule déformée par du bruit (buisson, rocher, galet) ; [flatBottom] : aplatissement du dessous (-1 = aucun). */
    fun blob(cx: Float, cy: Float, cz: Float, rx: Float, ry: Float, rz: Float, seed: Int, amp: Float, lat: Int = 10, lon: Int = 16,
             flatBottom: Float = -2f, color: ((Float, Float, Float, Float) -> Unit)? = null) {
        val rows = lat + 1; val cols = lon + 1
        val p = FloatArray(rows * cols * 3); val ref = FloatArray(rows * cols * 3)
        val at = if (color != null) FloatArray(rows * cols * 7) else null
        for (i in 0 until rows) {
            val ph = i.toFloat() / lat * PI.toFloat()
            for (j in 0 until cols) {
                val th = j.toFloat() / lon * TAU
                val dx = sin(ph) * cos(th); val dy = -cos(ph); val dz = sin(ph) * sin(th)
                val nz = if (amp > 0f) SN.fbm3(dx * 1.7f + seed, dy * 1.7f, dz * 1.7f, 3, seed) else 0.5f
                val d = 1f + (nz - 0.5f) * 2f * amp
                val k = i * cols + j
                var yy = dy * ry * d
                if (yy < flatBottom * ry) yy = flatBottom * ry + (yy - flatBottom * ry) * 0.15f
                p[k * 3] = cx + dx * rx * d; p[k * 3 + 1] = cy + yy; p[k * 3 + 2] = cz + dz * rz * d
                ref[k * 3] = dx / rx; ref[k * 3 + 1] = dy / ry; ref[k * 3 + 2] = dz / rz
                if (at != null) { color!!.invoke(dx, dy, dz, nz); store(at, k) }
            }
        }
        grid(rows, cols, p, ref, at, true)
    }

    fun sphere(cx: Float, cy: Float, cz: Float, r: Float, lat: Int = 10, lon: Int = 16) = blob(cx, cy, cz, r, r, r, 0, 0f, lat, lon)

    /**
     * Boîte aux arêtes arrondies (rayon [r]) centrée sur l'origine du repère courant, demi-côtés [hx], [hy], [hz].
     * [n] = nombre de pas dans chaque arrondi.
     */
    fun rbox(hx: Float, hy: Float, hz: Float, r0: Float, n: Int = 3, color: ((Float, Float, Float) -> Unit)? = null) {
        val r = min(r0, min(hx, min(hy, hz)) * 0.999f)
        val ex = hx - r; val ey = hy - r; val ez = hz - r
        fun axis(h: Float, e: Float): FloatArray {
            val out = FloatArray(2 * (n + 1))
            for (k in 0..n) {
                val a = PI.toFloat() / 2f * k / n
                out[k] = -e - r * cos(a); out[2 * (n + 1) - 1 - k] = e + r * cos(a)
            }
            if (e < 1e-5f) { /* arêtes confondues : les deux moitiés se rejoignent au milieu */ }
            return out
        }
        val axX = axis(hx, ex); val axY = axis(hy, ey); val axZ = axis(hz, ez)
        // 6 faces : (axe normal, signe)
        for (face in 0 until 6) {
            val ax = face / 2; val sg = if (face % 2 == 0) 1f else -1f
            val ua: FloatArray; val va: FloatArray
            when (ax) { 0 -> { ua = axY; va = axZ }; 1 -> { ua = axZ; va = axX }; else -> { ua = axX; va = axY } }
            val rows = va.size; val cols = ua.size
            val p = FloatArray(rows * cols * 3); val ref = FloatArray(rows * cols * 3)
            val at = if (color != null) FloatArray(rows * cols * 7) else null
            for (i in 0 until rows) for (j in 0 until cols) {
                var px: Float; var py: Float; var pz: Float
                when (ax) {
                    0 -> { px = sg * hx; py = ua[j]; pz = va[i] }
                    1 -> { py = sg * hy; pz = ua[j]; px = va[i] }
                    else -> { pz = sg * hz; px = ua[j]; py = va[i] }
                }
                val qx = px.coerceIn(-ex, ex); val qy = py.coerceIn(-ey, ey); val qz = pz.coerceIn(-ez, ez)
                var dx = px - qx; var dy = py - qy; var dz = pz - qz
                val dl = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-7f)
                dx /= dl; dy /= dl; dz /= dl
                val k = i * cols + j
                p[k * 3] = qx + dx * r; p[k * 3 + 1] = qy + dy * r; p[k * 3 + 2] = qz + dz * r
                ref[k * 3] = dx; ref[k * 3 + 1] = dy; ref[k * 3 + 2] = dz
                if (at != null) { color!!.invoke(p[k * 3], p[k * 3 + 1], p[k * 3 + 2]); store(at, k) }
            }
            grid(rows, cols, p, ref, at, false)
        }
    }

    /** Tube de A vers B (rayons r0 -> r1), bouts fermés par des demi-sphères aplaties si [caps]. */
    fun tube(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, r0: Float, r1: Float, seg: Int = 10, caps: Boolean = true) {
        val dx = bx - ax; val dy = by - ay; val dz = bz - az
        val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-5f)
        val fx = dx / len; val fy = dy / len; val fz = dz / len
        var px = -fz; var py = 0f; var pz = fx
        if (abs(fy) > 0.9f) { px = 1f; py = 0f; pz = 0f }
        var pl = sqrt(px * px + py * py + pz * pz); px /= pl; py /= pl; pz /= pl
        var qx = fy * pz - fz * py; var qy = fz * px - fx * pz; var qz = fx * py - fy * px
        pl = sqrt(qx * qx + qy * qy + qz * qz); qx /= pl; qy /= pl; qz /= pl
        // anneaux : calotte basse, corps, calotte haute
        val ts = ArrayList<Float>(); val rs = ArrayList<Float>(); val ns = ArrayList<Float>()
        if (caps) { for (k in 0..2) { val a = PI.toFloat() / 2f * (1f - k / 3f); ts.add(-r0 * 0.35f * sin(a) / len); rs.add(r0 * cos(a)); ns.add(-sin(a)) } }
        ts.add(0f); rs.add(r0); ns.add(0f); ts.add(1f); rs.add(r1); ns.add(0f)
        if (caps) { for (k in 1..3) { val a = PI.toFloat() / 2f * k / 3f; ts.add(1f + r1 * 0.35f * sin(a) / len); rs.add(r1 * cos(a)); ns.add(sin(a)) } }
        val rows = ts.size; val cols = seg + 1
        val p = FloatArray(rows * cols * 3); val ref = FloatArray(rows * cols * 3)
        for (i in 0 until rows) {
            val t = ts[i]; val rr = rs[i]; val na = ns[i]
            val cx = ax + dx * t; val cy = ay + dy * t; val cz = az + dz * t
            for (j in 0 until cols) {
                val th = j.toFloat() / seg * TAU; val c = cos(th); val s = sin(th)
                val nx = px * c + qx * s; val ny = py * c + qy * s; val nz = pz * c + qz * s
                val k = i * cols + j
                p[k * 3] = cx + nx * rr; p[k * 3 + 1] = cy + ny * rr; p[k * 3 + 2] = cz + nz * rr
                val sa = sqrt(1f - na * na)
                ref[k * 3] = nx * sa + fx * na; ref[k * 3 + 1] = ny * sa + fy * na; ref[k * 3 + 2] = nz * sa + fz * na
            }
        }
        grid(rows, cols, p, ref, null, true)
    }

    /** Disque plat (normale +y dans le repère courant), [seg] secteurs. */
    fun disc(r: Float, seg: Int = 16, y: Float = 0f) {
        val c = vtx(0f, y, 0f, 0f, 1f, 0f)
        val first = nv
        for (j in 0..seg) { val a = j.toFloat() / seg * TAU; vtx(cos(a) * r, y, sin(a) * r, 0f, 1f, 0f) }
        for (j in 0 until seg) tri(c, first + j + 1, first + j)
    }

    /** Quadrilatère plat (normale +y) : centre, demi-axes a (x, z) et b (x, z), hauteur y. */
    fun flatQuad(cx: Float, y: Float, cz: Float, ax: Float, az: Float, bx: Float, bz: Float) {
        val i0 = vtx(cx - ax - bx, y, cz - az - bz, 0f, 1f, 0f)
        val i1 = vtx(cx + ax - bx, y, cz + az - bz, 0f, 1f, 0f)
        val i2 = vtx(cx + ax + bx, y, cz + az + bz, 0f, 1f, 0f)
        val i3 = vtx(cx - ax + bx, y, cz - az + bz, 0f, 1f, 0f)
        // sens : la face doit regarder vers +y
        val e1x = v[i1 * IV] - v[i0 * IV]; val e1z = v[i1 * IV + 2] - v[i0 * IV + 2]
        val e2x = v[i2 * IV] - v[i0 * IV]; val e2z = v[i2 * IV + 2] - v[i0 * IV + 2]
        if (e1z * e2x - e1x * e2z > 0f) { tri(i0, i1, i2); tri(i0, i2, i3) } else { tri(i0, i2, i1); tri(i0, i3, i2) }
    }
}

/**
 * Primitives qui portent ombre et occlusion (sphères et capsules), avec le numéro de l'objet qui les porte : un objet
 * ne s'ombre pas avec ses propres primitives (sa forme convexe s'en charge déjà par l'éclairage).
 */
internal class Occluders {
    private var cap = 256
    var n = 0; private set
    private var ax = FloatArray(cap); private var ay = FloatArray(cap); private var az = FloatArray(cap)
    private var bx = FloatArray(cap); private var by = FloatArray(cap); private var bz = FloatArray(cap)
    private var rr = FloatArray(cap); private var ids = IntArray(cap); private var aoK = FloatArray(cap)
    private val nextId = java.util.concurrent.atomic.AtomicInteger(1)
    fun newId() = nextId.getAndIncrement()

    /** (les lieux se construisent en parallèle : un ajout à la fois) */
    @Synchronized
    fun capsule(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, r: Float, id: Int, ao: Float = 1f) {
        if (n == cap) {
            cap *= 2
            ax = ax.copyOf(cap); ay = ay.copyOf(cap); az = az.copyOf(cap); bx = bx.copyOf(cap); by = by.copyOf(cap); bz = bz.copyOf(cap)
            rr = rr.copyOf(cap); ids = ids.copyOf(cap); aoK = aoK.copyOf(cap)
        }
        ax[n] = x0; ay[n] = y0; az[n] = z0; bx[n] = x1; by[n] = y1; bz[n] = z1; rr[n] = r; ids[n] = id; aoK[n] = ao; n++
    }
    fun sphere(x: Float, y: Float, z: Float, r: Float, id: Int, ao: Float = 1f) = capsule(x, y, z, x, y, z, r, id, ao)

    /** Primitives qui peuvent compter pour un petit groupe de sommets voisins (un objet de travail par fil). */
    inner class Near {
        internal val sh = IntArray(n); internal var nSh = 0
        internal val ao = IntArray(n); internal var nAo = 0

        /**
         * Trie les primitives pour les sommets [from] until [to] de [v] : le résultat est exactement celui d'un parcours
         * complet, seules celles qui n'ont aucun effet possible sont écartées. Occlusion : au-delà de quatre rayons, rien.
         * Ombre : vue depuis la lumière, une primitive n'agit que jusqu'à son rayon plus sa pénombre, qui grandit avec la
         * hauteur au-dessus du sommet ([k] : netteté de l'ombre).
         */
        fun cull(v: FloatArray, from: Int, to: Int, lx: Float, ly: Float, lz: Float, k: Float) {
            var x0 = 1e9f; var y0 = 1e9f; var z0 = 1e9f; var x1 = -1e9f; var y1 = -1e9f; var z1 = -1e9f
            var u0 = 1e9f; var u1 = -1e9f; var w0 = 1e9f; var w1 = -1e9f
            for (i in from until to) {
                val o = i * IV; val x = v[o]; val y = v[o + 1]; val z = v[o + 2]
                if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y; if (z < z0) z0 = z; if (z > z1) z1 = z
                // (projection sur le sol le long de la lumière)
                val u = x - y * lx / ly; val w = z - y * lz / ly
                if (u < u0) u0 = u; if (u > u1) u1 = u; if (w < w0) w0 = w; if (w > w1) w1 = w
            }
            nSh = 0; nAo = 0
            // l'ombre se calcule d'un point décalé de 0,02 le long de la normale : on élargit d'autant
            val pen = 1f / (ly * k - 1f)
            for (i in 0 until n) {
                val r = rr[i]; val r4 = r * 4f
                if (min(ax[i], bx[i]) - r4 <= x1 && max(ax[i], bx[i]) + r4 >= x0 && min(ay[i], by[i]) - r4 <= y1 && max(ay[i], by[i]) + r4 >= y0 &&
                    min(az[i], bz[i]) - r4 <= z1 && max(az[i], bz[i]) + r4 >= z0) ao[nAo++] = i
                val top = max(ay[i], by[i]) + r - y0 + 0.02f
                if (top <= 0f) continue
                val m = (r + top * pen + 0.04f) / ly             // (projeter sur le sol allonge les distances d'au plus 1 / ly)
                val ua = ax[i] - ay[i] * lx / ly; val ub = bx[i] - by[i] * lx / ly
                val wa = az[i] - ay[i] * lz / ly; val wb = bz[i] - by[i] * lz / ly
                if (min(ua, ub) - m <= u1 && max(ua, ub) + m >= u0 && min(wa, wb) - m <= w1 && max(wa, wb) + m >= w0) sh[nSh++] = i
            }
        }
    }

    /**
     * Ombre douce vers la lumière [lx, ly, lz] (unitaire) depuis p : 1 = au soleil, 0 = dans l'ombre. Pénombre
     * proportionnelle à la distance (comme les ombres douces des champs de distance) : [k] grand = ombre nette.
     */
    fun shadow(px: Float, py: Float, pz: Float, lx: Float, ly: Float, lz: Float, self: Int, k: Float, near: Near): Float {
        var res = 1f
        for (q in 0 until near.nSh) {
            val i = near.sh[q]
            if (ids[i] == self) continue
            // point le plus proche entre le rayon p + t·L (t > 0) et le segment [a, b]
            val ux = bx[i] - ax[i]; val uy = by[i] - ay[i]; val uz = bz[i] - az[i]
            val wx = px - ax[i]; val wy = py - ay[i]; val wz = pz - az[i]
            val a = lx * lx + ly * ly + lz * lz
            val b = lx * ux + ly * uy + lz * uz
            val c = ux * ux + uy * uy + uz * uz
            val d = lx * wx + ly * wy + lz * wz
            val e = ux * wx + uy * wy + uz * wz
            val den = a * c - b * b
            var s: Float; var t: Float
            if (c < 1e-8f) { s = 0f; t = -d / a }
            else if (den < 1e-8f) { s = 0f; t = -d / a }
            else { t = (b * e - c * d) / den; s = (a * e - b * d) / den }
            if (s < 0f) { s = 0f; t = -d / a } else if (s > 1f) { s = 1f; t = (b - d) / a }
            if (t <= 0.01f) continue
            if (c > 1e-8f) { s = ((t * b + e) / c).coerceIn(0f, 1f) }
            val cx = wx + lx * t - ux * s; val cy = wy + ly * t - uy * s; val cz = wz + lz * t - uz * s
            val dist = sqrt(cx * cx + cy * cy + cz * cz) - rr[i]
            val f = k * dist / t
            if (f < res) { res = f; if (res <= 0f) return 0f }
        }
        return sstep(0f, 1f, res)
    }

    /** Occlusion ambiante en p (normale n) due aux primitives voisines : 1 = dégagé. */
    fun ao(px: Float, py: Float, pz: Float, nx: Float, ny: Float, nz: Float, self: Int, near: Near): Float {
        var k = 1f
        for (q in 0 until near.nAo) {
            val i = near.ao[q]
            if (ids[i] == self) continue
            val ux = bx[i] - ax[i]; val uy = by[i] - ay[i]; val uz = bz[i] - az[i]
            val c = ux * ux + uy * uy + uz * uz
            var s = 0f
            if (c > 1e-8f) s = (((px - ax[i]) * ux + (py - ay[i]) * uy + (pz - az[i]) * uz) / c).coerceIn(0f, 1f)
            val qx = ax[i] + ux * s - px; val qy = ay[i] + uy * s - py; val qz = az[i] + uz * s - pz
            val d2 = qx * qx + qy * qy + qz * qz
            val r = rr[i]
            if (d2 > r * r * 16f) continue
            val d = sqrt(d2).coerceAtLeast(1e-4f)
            val cosA = ((qx * nx + qy * ny + qz * nz) / d).coerceIn(0f, 1f)
            val occ = if (d < r) 1f else (r * r / d2) * (0.25f + 0.75f * cosA)
            k *= 1f - min(0.85f, occ * 0.85f * aoK[i])
        }
        return k
    }
}

/** Petit ressort mathématique : valeur pseudo-aléatoire stable (0..1) pour un entier. */
internal fun hash01(i: Int, s: Int = 0): Float = SN.hash(i, s, 977)

/** Anneau plat (normale +y), de [r0] à [r1]. */
internal fun ringFlat(b: IB, r0: Float, r1: Float, y: Float) {
    val n = 40; val f = b.nv
    for (j in 0..n) { val a = j / n.toFloat() * TAU; b.vtx(cos(a) * r0, y, sin(a) * r0, 0f, 1f, 0f); b.vtx(cos(a) * r1, y, sin(a) * r1, 0f, 1f, 0f) }
    for (j in 0 until n) { val q = f + j * 2; b.tri(q, q + 2, q + 1); b.tri(q + 1, q + 2, q + 3) }
}

/** Étoile à facettes, deux faces, rayon 1. */
internal fun starShape(b: IB, c: Int, paint: Float = 0f) {
    b.hex(c); b.paint = paint
    for (side in -1..1 step 2) for (k in 0 until 10) {
        val a0 = k / 10f * TAU + PI.toFloat() / 2f; val a1 = (k + 1) / 10f * TAU + PI.toFloat() / 2f; val r0 = if (k % 2 == 0) 1f else 0.52f; val r1 = if (k % 2 == 0) 0.52f else 1f
        val x0 = cos(a0) * r0; val y0 = sin(a0) * r0; val x1 = cos(a1) * r1; val y1 = sin(a1) * r1; val zc = 0.42f * side
        var nx = (y0 - 0f) * (0f - zc) - (0f - zc) * (y1 - 0f); var ny = (0f - zc) * (x1 - 0f) - (x0 - 0f) * (0f - zc); var nz = x0 * y1 - y0 * x1
        if (nz * side < 0f) { nx = -nx; ny = -ny; nz = -nz }
        // (normales adoucies vers la face : l'étoile paraît gonflée, pas coupée au couteau)
        nz += side * 0.25f
        b.tri(b.vtx(0f, 0f, zc, nx, ny, nz + side * 0.5f), b.vtx(x0, y0, 0f, nx + x0 * 0.3f, ny + y0 * 0.3f, nz), b.vtx(x1, y1, 0f, nx + x1 * 0.3f, ny + y1 * 0.3f, nz))
    }
    b.paint = 0f
}
