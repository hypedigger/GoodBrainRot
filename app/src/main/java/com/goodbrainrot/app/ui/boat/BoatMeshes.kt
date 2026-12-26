package com.goodbrainrot.app.ui.boat

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// « Turbo Glisse » (démo) — géométrie procédurale : le petit bateau, les îles et tout le décor du lagon.
// Aucun fichier : tout est construit en mémoire au lancement, en triangles non indexés.
// Sommet = 12 flottants : position (3), normale (3), couleur (3), ancre x/z + comportement (3).
// Comportement : 0 = fixe, 1 = flotte (monte et descend avec la houle à son ancre), 2 = se balance au vent.
// ===========================================================================
internal class BoatMeshBuilder(capVerts: Int) {
    companion object {
        const val STRIDE = 12
        /** Sommet compact envoyé à la carte graphique (octets) : position 3 flottants, normale + comportement 4 octets,
         *  couleur 4 octets, ancre 2 flottants. */
        const val PACKED = 28

        /** Écrit le sommet qui commence à [o] dans [src] vers [out] (mots de 32 bits, petit-boutiste), à partir du mot [p]. */
        fun pack(src: FloatArray, o: Int, out: IntArray, p: Int) {
            for (k in 0 until 3) out[p + k] = src[o + k].toRawBits()
            var n = 0; var c = 0xFF shl 24
            for (k in 0 until 3) {
                n = n or (((src[o + 3 + k].coerceIn(-1f, 1f) * 127f).toInt() and 0xFF) shl (8 * k))
                c = c or ((src[o + 6 + k].coerceIn(0f, 1f) * 255f + 0.5f).toInt() shl (8 * k))
            }
            out[p + 3] = n or ((src[o + 11].toInt() and 0xFF) shl 24); out[p + 4] = c
            out[p + 5] = src[o + 9].toRawBits(); out[p + 6] = src[o + 10].toRawBits()
        }

        fun packed(src: FloatArray): java.nio.ByteBuffer {
            val n = src.size / STRIDE
            val out = IntArray(n * PACKED / 4)
            for (i in 0 until n) pack(src, i * STRIDE, out, i * PACKED / 4)
            val b = java.nio.ByteBuffer.allocateDirect(out.size * 4).order(java.nio.ByteOrder.nativeOrder())
            b.asIntBuffer().put(out)
            return b
        }
    }

    var data = FloatArray(capVerts * STRIDE); private set
    var count = 0; private set
    /** Ancre et comportement des sommets qui suivent. */
    var ax = 0f; var az = 0f; var flag = 0f

    private fun grow() { data = data.copyOf(data.size * 2) }

    fun v(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, r: Float, g: Float, b: Float) {
        if ((count + 1) * STRIDE > data.size) grow()
        var o = count * STRIDE
        data[o++] = x; data[o++] = y; data[o++] = z; data[o++] = nx; data[o++] = ny; data[o++] = nz
        data[o++] = r; data[o++] = g; data[o++] = b; data[o++] = ax; data[o++] = az; data[o] = flag
        count++
    }

    /** Triangle à facettes (normale calculée). */
    fun tri(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, x2: Float, y2: Float, z2: Float, r: Float, g: Float, b: Float) {
        val ux = x1 - x0; val uy = y1 - y0; val uz = z1 - z0
        val vx = x2 - x0; val vy = y2 - y0; val vz = z2 - z0
        var nx = uy * vz - uz * vy; var ny = uz * vx - ux * vz; var nz = ux * vy - uy * vx
        val l = max(sqrt(nx * nx + ny * ny + nz * nz), 1e-9f); nx /= l; ny /= l; nz /= l
        v(x0, y0, z0, nx, ny, nz, r, g, b); v(x1, y1, z1, nx, ny, nz, r, g, b); v(x2, y2, z2, nx, ny, nz, r, g, b)
    }

    fun quad(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, x2: Float, y2: Float, z2: Float, x3: Float, y3: Float, z3: Float, r: Float, g: Float, b: Float) {
        tri(x0, y0, z0, x1, y1, z1, x2, y2, z2, r, g, b)
        tri(x0, y0, z0, x2, y2, z2, x3, y3, z3, r, g, b)
    }

    /** Boîte orientée : centre + trois demi-axes quelconques. */
    fun obox(cx: Float, cy: Float, cz: Float, ax_: FloatArray, ay_: FloatArray, az_: FloatArray, r: Float, g: Float, b: Float) {
        face(cx, cy, cz, ax_, ay_, az_, 1f, r, g, b); face(cx, cy, cz, ax_, ay_, az_, -1f, r, g, b)
        face(cx, cy, cz, ay_, az_, ax_, 1f, r, g, b); face(cx, cy, cz, ay_, az_, ax_, -1f, r, g, b)
        face(cx, cy, cz, az_, ax_, ay_, 1f, r, g, b); face(cx, cy, cz, az_, ax_, ay_, -1f, r, g, b)
    }

    private fun face(cx: Float, cy: Float, cz: Float, n: FloatArray, u: FloatArray, w: FloatArray, s: Float, r: Float, g: Float, b: Float) {
        val l = max(sqrt(n[0] * n[0] + n[1] * n[1] + n[2] * n[2]), 1e-9f)
        val nx = n[0] / l * s; val ny = n[1] / l * s; val nz = n[2] / l * s
        val px = cx + n[0] * s; val py = cy + n[1] * s; val pz = cz + n[2] * s
        v(px - u[0] - w[0], py - u[1] - w[1], pz - u[2] - w[2], nx, ny, nz, r, g, b)
        v(px + u[0] - w[0], py + u[1] - w[1], pz + u[2] - w[2], nx, ny, nz, r, g, b)
        v(px + u[0] + w[0], py + u[1] + w[1], pz + u[2] + w[2], nx, ny, nz, r, g, b)
        v(px - u[0] - w[0], py - u[1] - w[1], pz - u[2] - w[2], nx, ny, nz, r, g, b)
        v(px + u[0] + w[0], py + u[1] + w[1], pz + u[2] + w[2], nx, ny, nz, r, g, b)
        v(px - u[0] + w[0], py - u[1] + w[1], pz - u[2] + w[2], nx, ny, nz, r, g, b)
    }

    private val tA = FloatArray(3); private val tB = FloatArray(3); private val tC = FloatArray(3)

    /** Boîte droite tournée autour de la verticale ([yaw] en radians), demi-dimensions hx, hy, hz. */
    fun box(cx: Float, cy: Float, cz: Float, hx: Float, hy: Float, hz: Float, yaw: Float, r: Float, g: Float, b: Float) {
        val c = cos(yaw); val s = sin(yaw)
        tA[0] = c * hx; tA[1] = 0f; tA[2] = -s * hx
        tB[0] = 0f; tB[1] = hy; tB[2] = 0f
        tC[0] = s * hz; tC[1] = 0f; tC[2] = c * hz
        obox(cx, cy, cz, tA, tB, tC, r, g, b)
    }

    /** Tronc de cône lisse entre deux points (axe quelconque). */
    fun cyl(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, r0: Float, r1: Float, seg: Int, r: Float, g: Float, b: Float, caps: Boolean = true) {
        var dx = x1 - x0; var dy = y1 - y0; var dz = z1 - z0
        val l = max(sqrt(dx * dx + dy * dy + dz * dz), 1e-6f); dx /= l; dy /= l; dz /= l
        // base perpendiculaire à l'axe
        var ux: Float; var uy: Float; var uz: Float
        if (abs(dy) < 0.95f) { ux = dz; uy = 0f; uz = -dx } else { ux = 1f; uy = 0f; uz = 0f }
        var ul = max(sqrt(ux * ux + uy * uy + uz * uz), 1e-6f); ux /= ul; uy /= ul; uz /= ul
        val wx = dy * uz - dz * uy; val wy = dz * ux - dx * uz; val wz = dx * uy - dy * ux
        ul = 1f
        for (i in 0 until seg) {
            val a0 = i * 2f * PI.toFloat() / seg; val a1 = (i + 1) * 2f * PI.toFloat() / seg
            val c0 = cos(a0); val s0 = sin(a0); val c1 = cos(a1); val s1 = sin(a1)
            val n0x = ux * c0 + wx * s0; val n0y = uy * c0 + wy * s0; val n0z = uz * c0 + wz * s0
            val n1x = ux * c1 + wx * s1; val n1y = uy * c1 + wy * s1; val n1z = uz * c1 + wz * s1
            v(x0 + n0x * r0, y0 + n0y * r0, z0 + n0z * r0, n0x, n0y, n0z, r, g, b)
            v(x0 + n1x * r0, y0 + n1y * r0, z0 + n1z * r0, n1x, n1y, n1z, r, g, b)
            v(x1 + n1x * r1, y1 + n1y * r1, z1 + n1z * r1, n1x, n1y, n1z, r, g, b)
            v(x0 + n0x * r0, y0 + n0y * r0, z0 + n0z * r0, n0x, n0y, n0z, r, g, b)
            v(x1 + n1x * r1, y1 + n1y * r1, z1 + n1z * r1, n1x, n1y, n1z, r, g, b)
            v(x1 + n0x * r1, y1 + n0y * r1, z1 + n0z * r1, n0x, n0y, n0z, r, g, b)
            if (caps) {
                v(x1, y1, z1, dx, dy, dz, r, g, b); v(x1 + n0x * r1, y1 + n0y * r1, z1 + n0z * r1, dx, dy, dz, r, g, b); v(x1 + n1x * r1, y1 + n1y * r1, z1 + n1z * r1, dx, dy, dz, r, g, b)
                v(x0, y0, z0, -dx, -dy, -dz, r, g, b); v(x0 + n1x * r0, y0 + n1y * r0, z0 + n1z * r0, -dx, -dy, -dz, r, g, b); v(x0 + n0x * r0, y0 + n0y * r0, z0 + n0z * r0, -dx, -dy, -dz, r, g, b)
            }
        }
    }

    /** Ellipsoïde lisse ; [bump] > 0 le cabosse (rochers). [cut] : part gardée depuis le haut. [split] : couleur 2 sous cette latitude (bouées bicolores). */
    fun ball(cx: Float, cy: Float, cz: Float, rx: Float, ry: Float, rz: Float, seg: Int, r: Float, g: Float, b: Float,
             bump: Float = 0f, seed: Float = 0f, r2: Float = r, g2: Float = g, b2: Float = b, split: Float = -2f, cut: Float = 1f) {
        val lat = max((seg + 1) / 2, 3)
        for (j in 0 until lat) for (i in 0 until seg) {
            val t0 = j.toFloat() / lat; val t1 = (j + 1f) / lat
            if (t0 >= cut) continue                 // (dessous enterré : inutile à dessiner)
            val u0 = i.toFloat() / seg; val u1 = (i + 1f) / seg
            val low = (cos(PI.toFloat() * (t0 + t1) / 2f)) < split
            val cr = if (low) r2 else r; val cg = if (low) g2 else g; val cb = if (low) b2 else b
            bv(cx, cy, cz, rx, ry, rz, u0, t0, bump, seed, cr, cg, cb); bv(cx, cy, cz, rx, ry, rz, u1, t1, bump, seed, cr, cg, cb); bv(cx, cy, cz, rx, ry, rz, u1, t0, bump, seed, cr, cg, cb)
            bv(cx, cy, cz, rx, ry, rz, u0, t0, bump, seed, cr, cg, cb); bv(cx, cy, cz, rx, ry, rz, u0, t1, bump, seed, cr, cg, cb); bv(cx, cy, cz, rx, ry, rz, u1, t1, bump, seed, cr, cg, cb)
        }
    }

    /** Rocher taillé : une boule cabossée à deux échelles, facettes franches, plus sombre vers le pied. */
    /**
     * Nappe de points ([nc] colonnes de [nr] rangées, x y z) aux normales lissées : rochers, parois, glace. [wrap] : la dernière
     * colonne rejoint la première. [color] remplit [tint] d'après le point et sa normale.
     */
    fun sheet(p: FloatArray, nc: Int, nr: Int, wrap: Boolean, tint: FloatArray, color: (Float, Float, Float, Float) -> Unit) {
        val nn = FloatArray(nc * nr * 3); val cc = FloatArray(nc * nr * 3)
        for (c in 0 until nc) for (q in 0 until nr) {
            val a = ((if (wrap) (c + nc - 1) % nc else max(c - 1, 0)) * nr + q) * 3; val d = ((if (wrap) (c + 1) % nc else kotlin.math.min(c + 1, nc - 1)) * nr + q) * 3
            val e = (c * nr + max(q - 1, 0)) * 3; val f = (c * nr + kotlin.math.min(q + 1, nr - 1)) * 3; val o = (c * nr + q) * 3
            val ux = p[d] - p[a]; val uy = p[d + 1] - p[a + 1]; val uz = p[d + 2] - p[a + 2]; val vx = p[f] - p[e]; val vy = p[f + 1] - p[e + 1]; val vz = p[f + 2] - p[e + 2]
            var nx = uy * vz - uz * vy; var ny = uz * vx - ux * vz; var nz = ux * vy - uy * vx; val l = sqrt(nx * nx + ny * ny + nz * nz)
            if (l < 1e-6f) { nx = 0f; ny = 1f; nz = 0f } else { nx /= l; ny /= l; nz /= l }
            nn[o] = nx; nn[o + 1] = ny; nn[o + 2] = nz
            color(p[o], p[o + 1], p[o + 2], abs(ny)); cc[o] = tint[0]; cc[o + 1] = tint[1]; cc[o + 2] = tint[2]
        }
        fun w(c: Int, q: Int) { val o = ((c % nc) * nr + q) * 3; v(p[o], p[o + 1], p[o + 2], nn[o], nn[o + 1], nn[o + 2], cc[o], cc[o + 1], cc[o + 2]) }
        for (c in 0 until (if (wrap) nc else nc - 1)) for (q in 0 until nr - 1) { w(c, q); w(c + 1, q); w(c + 1, q + 1); w(c, q); w(c + 1, q + 1); w(c, q + 1) }
    }

    /** Rocher usé par l'eau : bosses larges, gradins doux, dessus aplati. [kind] : matière du shader (4 pierre en couches, 5 glace et neige). */
    fun crag(cx: Float, cy: Float, cz: Float, rx: Float, ry: Float, rz: Float, seg: Int, seed: Float, r: Float, g: Float, b: Float, r2: Float, g2: Float, b2: Float, split: Float, kind: Float = 4f) {
        val nc = seg + 4; val nr = 9; val p = FloatArray(nc * nr * 3); val tint = FloatArray(3)
        for (c in 0 until nc) for (q in 0 until nr) {
            val th = (q / (nr - 1f)) * PI.toFloat() * 0.74f; val ph = c * 2f * PI.toFloat() / nc
            val nx = sin(th) * cos(ph); val ny = cos(th); val nz = sin(th) * sin(ph)
            // (au sommet, tous les points d'une rangée se confondent : le bruit y dépend à peine de l'angle)
            val step = ((ny + 1f) * 2.1f + seed + 0.7f * BoatTrack.noise(nx * 1.1f + seed, nz * 1.1f)); val u = step - kotlin.math.floor(step)
            val ledge = 0.13f * (u * u * (3f - 2f * u) - 0.5f) * sin(th)
            val k = 0.74f + 0.52f * BoatTrack.noise(nx * 1.5f + seed, nz * 1.5f + ny * 1.1f - seed) + 0.12f * BoatTrack.noise(nx * 3.6f - seed, nz * 3.6f + ny * 2.9f + seed) - ledge
            val o = (c * nr + q) * 3; p[o] = cx + nx * rx * k; p[o + 1] = cy + (if (ny > 0.62f) 0.62f + (ny - 0.62f) * 0.42f else ny) * ry * k; p[o + 2] = cz + nz * rz * k
        }
        val old = flag; flag = kind
        sheet(p, nc, nr, true, tint) { x, y, z, _ ->
            val low = (((cy + split * ry) - y) / (0.5f * ry) + 0.5f + 0.5f * (BoatTrack.noise(x * 1.3f, z * 1.3f) - 0.5f)).coerceIn(0f, 1f)
            tint[0] = r + (r2 - r) * low; tint[1] = g + (g2 - g) * low; tint[2] = b + (b2 - b) * low
        }
        flag = old
    }

    private fun bv(cx: Float, cy: Float, cz: Float, rx: Float, ry: Float, rz: Float, u: Float, t: Float, bump: Float, seed: Float, r: Float, g: Float, b: Float) {
        val th = t * PI.toFloat(); val ph = u * 2f * PI.toFloat()
        val nx = sin(th) * cos(ph); val ny = cos(th); val nz = sin(th) * sin(ph)
        var k = 1f
        if (bump > 0f) k += bump * (BoatTrack.noise(nx * 2.1f + seed, nz * 2.1f + ny * 1.7f - seed) - 0.5f) * 2f
        val c = if (bump > 0.12f) 0.80f + 0.40f * BoatTrack.noise(nx * 3.7f + seed, nz * 3.7f + ny * 3.1f + seed) else 1f      // teinte irrégulière : feuillage, pierre
        v(cx + nx * rx * k, cy + ny * ry * k, cz + nz * rz * k, nx, ny, nz, r * c, g * c, b * c)
    }

    /**
     * Boîte aux arêtes arrondies (superellipsoïde, [e] petit = plus carré), ombrage lisse.
     * Bandeau optionnel d'une autre couleur : les facettes dont le centre est entre [bandLo] et [bandHi]
     * en hauteur (-1..1) et en avant de [bandZ] (-1..1). Sert au pare-brise et au capot du moteur.
     */
    fun sbox(cx: Float, cy: Float, cz: Float, rx: Float, ry: Float, rz: Float, e: Float, seg: Int, r: Float, g: Float, b: Float,
             bandLo: Float = 2f, bandHi: Float = 2f, bandZ: Float = -2f, br: Float = 0f, bg: Float = 0f, bb: Float = 0f) {
        val nu = seg * 2; val nv = seg
        for (j in 0 until nv) for (i in 0 until nu) {
            val u0 = i * 2f * PI.toFloat() / nu; val u1 = (i + 1) * 2f * PI.toFloat() / nu
            val v0 = -PI.toFloat() / 2f + j * PI.toFloat() / nv; val v1 = -PI.toFloat() / 2f + (j + 1) * PI.toFloat() / nv
            val um = (u0 + u1) / 2f; val vm = (v0 + v1) / 2f
            val my = sp(sin(vm), e); val mz = sp(cos(vm), e) * sp(sin(um), e)
            val band = my > bandLo && my < bandHi && mz > bandZ
            val cr = if (band) br else r; val cg = if (band) bg else g; val cb = if (band) bb else b
            sv(cx, cy, cz, rx, ry, rz, e, u0, v0, cr, cg, cb); sv(cx, cy, cz, rx, ry, rz, e, u1, v1, cr, cg, cb); sv(cx, cy, cz, rx, ry, rz, e, u1, v0, cr, cg, cb)
            sv(cx, cy, cz, rx, ry, rz, e, u0, v0, cr, cg, cb); sv(cx, cy, cz, rx, ry, rz, e, u0, v1, cr, cg, cb); sv(cx, cy, cz, rx, ry, rz, e, u1, v1, cr, cg, cb)
        }
    }

    private fun sp(c: Float, e: Float): Float = if (c >= 0f) c.pow(e) else -(-c).pow(e)

    private fun sv(cx: Float, cy: Float, cz: Float, rx: Float, ry: Float, rz: Float, e: Float, u: Float, vv: Float, r: Float, g: Float, b: Float) {
        val cu = cos(u); val su = sin(u); val cv = cos(vv); val sn = sin(vv)
        val x = sp(cv, e) * sp(cu, e); val y = sp(sn, e); val z = sp(cv, e) * sp(su, e)
        var nx = sp(cv, 2f - e) * sp(cu, 2f - e) / rx; var ny = sp(sn, 2f - e) / ry; var nz = sp(cv, 2f - e) * sp(su, 2f - e) / rz
        val l = max(sqrt(nx * nx + ny * ny + nz * nz), 1e-9f); nx /= l; ny /= l; nz /= l
        v(cx + x * rx, cy + y * ry, cz + z * rz, nx, ny, nz, r, g, b)
    }

    fun trimmed(): FloatArray = data.copyOf(count * STRIDE)
}

internal object BoatMeshes {
    private fun smooth(a: Float, b: Float, x: Float): Float {
        val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    // ------------------------------------------------------------------ le bateau
    // Petit bateau de pêche tout rond : coque crème à bande corail, cabine blanche à toit jaune, moteur
    // hors-bord, fanion. Proue vers +Z, origine à la flottaison. Pas de visage (règle du projet).
    private fun beam(s: Float): Float =
        if (s < 0.35f) 0.74f + 0.12f * smooth(0f, 0.35f, s) else 0.86f * (1f - ((s - 0.35f) / 0.65f).pow(2.3f))
    private fun sheer(s: Float): Float = 0.46f + 0.26f * s * s
    private fun keel(s: Float): Float = -0.34f + 0.34f * smooth(0.55f, 1f, s)
    private fun hullZ(s: Float): Float = -1.55f + 3.3f * s
    private fun hullX(s: Float, e: Float): Float = beam(s) * sin(min(e * 1.4f, 1f) * PI.toFloat() / 2f).pow(0.75f)
    private fun hullY(s: Float, e: Float): Float = keel(s) + (sheer(s) - keel(s)) * e

    private val hp = FloatArray(3); private val hn = FloatArray(3)
    private fun hullPoint(s: Float, e: Float, side: Float, out: FloatArray) {
        out[0] = hullX(s, e) * side; out[1] = hullY(s, e); out[2] = hullZ(s)
    }
    private fun hullVertex(b: BoatMeshBuilder, s: Float, e: Float, side: Float, r: Float, g: Float, bl: Float) {
        hullPoint(s, e, side, hp)
        val d = 0.01f
        val s0 = max(s - d, 0f); val s1 = min(s + d, 0.999f); val e0 = max(e - d, 0f); val e1 = min(e + d, 1f)
        val ax = hullX(s1, e) * side - hullX(s0, e) * side; val ay = hullY(s1, e) - hullY(s0, e); val az = hullZ(s1) - hullZ(s0)
        val bx = hullX(s, e1) * side - hullX(s, e0) * side; val by = hullY(s, e1) - hullY(s, e0); val bz = 0f
        var nx = ay * bz - az * by; var ny = az * bx - ax * bz; var nz = ax * by - ay * bx
        if (nx * side < 0f) { nx = -nx; ny = -ny; nz = -nz }      // toujours vers l'extérieur
        val l = max(sqrt(nx * nx + ny * ny + nz * nz), 1e-9f)
        hn[0] = nx / l; hn[1] = ny / l; hn[2] = nz / l
        b.v(hp[0], hp[1], hp[2], hn[0], hn[1], hn[2], r, g, bl)
    }

    fun boat(): FloatArray {
        val b = BoatMeshBuilder(9000)
        val ns = 22
        // bandes de couleur de la quille au plat-bord : crème, corail, blanc
        val bands = floatArrayOf(0f, 0.52f, 0.97f, 0.95f, 0.90f, 0.52f, 0.72f, 0.99f, 0.46f, 0.40f, 0.72f, 1f, 1f, 0.99f, 0.96f)
        for (side in -1..1 step 2) for (k in 0 until 3) {
            val e0 = bands[k * 5]; val e1 = bands[k * 5 + 1]
            val r = bands[k * 5 + 2]; val g = bands[k * 5 + 3]; val bl = bands[k * 5 + 4]
            val ne = if (k == 0) 7 else 3
            for (i in 0 until ns) for (j in 0 until ne) {
                val sa = i.toFloat() / ns * 0.999f; val sb = (i + 1f) / ns * 0.999f
                val ea = e0 + (e1 - e0) * j / ne; val eb = e0 + (e1 - e0) * (j + 1) / ne
                val sd = side.toFloat()
                hullVertex(b, sa, ea, sd, r, g, bl); hullVertex(b, sb, ea, sd, r, g, bl); hullVertex(b, sb, eb, sd, r, g, bl)
                hullVertex(b, sa, ea, sd, r, g, bl); hullVertex(b, sb, eb, sd, r, g, bl); hullVertex(b, sa, eb, sd, r, g, bl)
            }
        }
        // tableau arrière
        for (j in 0 until 10) {
            val ea = j / 10f; val eb = (j + 1) / 10f
            val col = if (ea < 0.52f) 0 else if (ea < 0.72f) 1 else 2
            val r = bands[col * 5 + 2]; val g = bands[col * 5 + 3]; val bl = bands[col * 5 + 4]
            b.quad(-hullX(0f, ea), hullY(0f, ea), hullZ(0f), -hullX(0f, eb), hullY(0f, eb), hullZ(0f),
                hullX(0f, eb), hullY(0f, eb), hullZ(0f), hullX(0f, ea), hullY(0f, ea), hullZ(0f), r * 0.96f, g * 0.96f, bl * 0.96f)
        }
        // pont en bois + liston
        for (i in 0 until ns) {
            val sa = i.toFloat() / ns * 0.999f; val sb = (i + 1f) / ns * 0.999f
            val ya = sheer(sa) - 0.10f; val yb = sheer(sb) - 0.10f
            val xa = beam(sa) * 0.93f; val xb = beam(sb) * 0.93f
            val wood = if (i % 2 == 0) 1f else 0.94f
            b.quad(-xa, ya, hullZ(sa), -xb, yb, hullZ(sb), xb, yb, hullZ(sb), xa, ya, hullZ(sa), 0.86f * wood, 0.67f * wood, 0.44f * wood)
            for (side in -1..1 step 2) {
                val sd = side.toFloat()
                b.quad(sd * beam(sa), sheer(sa), hullZ(sa), sd * beam(sb), sheer(sb), hullZ(sb), sd * xb, yb + 0.105f, hullZ(sb), sd * xa, ya + 0.105f, hullZ(sa), 0.62f, 0.42f, 0.28f)
            }
        }
        // cabine arrondie : murs blancs, un seul grand pare-brise qui fait le tour de l'avant, toit jaune
        b.sbox(0f, 0.88f, 0.22f, 0.52f, 0.44f, 0.56f, 0.34f, 14, 0.99f, 0.98f, 0.95f, 0.05f, 0.66f, -2f, 0.16f, 0.36f, 0.48f)
        b.sbox(0f, 1.34f, 0.20f, 0.64f, 0.085f, 0.70f, 0.42f, 12, 1f, 0.80f, 0.28f)
        // caisse à poissons à l'arrière
        b.sbox(0f, 0.52f, -0.86f, 0.32f, 0.15f, 0.22f, 0.4f, 8, 0.50f, 0.74f, 0.86f, 0.55f, 2f, -2f, 0.97f, 0.97f, 0.95f)
        // moteur hors-bord : capot arrondi à liseré corail, embase
        b.sbox(0f, 0.60f, -1.70f, 0.17f, 0.27f, 0.17f, 0.5f, 10, 0.24f, 0.27f, 0.33f, 0.30f, 0.62f, -2f, 0.98f, 0.46f, 0.40f)
        b.box(0f, 0.06f, -1.72f, 0.05f, 0.32f, 0.07f, 0f, 0.55f, 0.58f, 0.62f)
        b.cyl(0f, 0.72f, -1.55f, 0f, 0.80f, -1.22f, 0.028f, 0.028f, 6, 0.24f, 0.27f, 0.33f)
        // mât et fanion
        b.cyl(0.36f, 1.38f, -0.25f, 0.36f, 2.25f, -0.25f, 0.025f, 0.02f, 6, 0.96f, 0.96f, 0.96f)
        b.tri(0.36f, 2.24f, -0.25f, 0.36f, 1.96f, -0.25f, 0.36f, 2.10f, -0.92f, 0.98f, 0.46f, 0.40f)
        b.tri(0.362f, 2.24f, -0.25f, 0.362f, 2.10f, -0.92f, 0.362f, 1.96f, -0.25f, 0.98f, 0.46f, 0.40f)
        // bouées de sauvetage sur les flancs de la cabine
        for (side in -1..1 step 2) ring(b, side * 0.555f, 0.80f, -0.02f, side.toFloat())
        // défenses rondes le long de la coque
        for (side in -1..1 step 2) for (k in 0 until 2) {
            val s = 0.25f + 0.3f * k
            b.ball(side * (beam(s) + 0.05f), 0.28f, hullZ(s), 0.09f, 0.14f, 0.09f, 8, 0.99f, 0.86f, 0.42f)
        }
        // petit feu de toit
        b.ball(0f, 1.45f, 0.50f, 0.07f, 0.07f, 0.07f, 8, 0.98f, 0.46f, 0.40f)
        return b.trimmed()
    }

    /** Bouée de sauvetage (tore corail et blanc) plaquée sur un flanc de la cabine. */
    private fun ring(b: BoatMeshBuilder, x: Float, y: Float, z: Float, side: Float) {
        val nu = 16; val nv = 6; val big = 0.19f; val small = 0.055f
        for (i in 0 until nu) for (j in 0 until nv) {
            val white = (i / 2) % 2 == 0
            val r = if (white) 0.99f else 0.98f; val g = if (white) 0.98f else 0.46f; val bl = if (white) 0.96f else 0.40f
            val u0 = i * 2f * PI.toFloat() / nu; val u1 = (i + 1) * 2f * PI.toFloat() / nu
            val v0 = j * 2f * PI.toFloat() / nv; val v1 = (j + 1) * 2f * PI.toFloat() / nv
            tv(b, x, y, z, side, big, small, u0, v0, r, g, bl); tv(b, x, y, z, side, big, small, u1, v0, r, g, bl); tv(b, x, y, z, side, big, small, u1, v1, r, g, bl)
            tv(b, x, y, z, side, big, small, u0, v0, r, g, bl); tv(b, x, y, z, side, big, small, u1, v1, r, g, bl); tv(b, x, y, z, side, big, small, u0, v1, r, g, bl)
        }
    }

    private fun tv(b: BoatMeshBuilder, x: Float, y: Float, z: Float, side: Float, big: Float, small: Float, u: Float, v: Float, r: Float, g: Float, bl: Float) {
        // tore dans le plan (Y, Z), axe sur X
        val cy = cos(u); val cz = sin(u)
        val nx = sin(v) * side; val nr = cos(v)
        b.v(x + nx * small, y + cy * (big + nr * small), z + cz * (big + nr * small), nx, cy * nr, cz * nr, r, g, bl)
    }

    // ------------------------------------------------------------------ à ramasser
    /**
     * Étoile de mer dorée, à facettes (elles accrochent la lumière) : cinq bras bombés, arête plus claire.
     * Rayon 1 (mis à l'échelle au dessin), à plat sur l'eau, origine au centre de la face du dessous.
     */
    fun starfish(): FloatArray {
        val b = BoatMeshBuilder(160)
        val h = 0.30f; val tipH = 0.03f; val valR = 0.40f; val valH = 0.05f
        val step = 2f * PI.toFloat() / 5f
        for (k in 0 until 5) {
            val a = k * step
            val al = a - step / 2f; val ar = a + step / 2f
            val tx = sin(a); val tz = cos(a)
            val mx = tx * 0.55f; val mz = tz * 0.55f; val my = h * 0.68f
            val lx = sin(al) * valR; val lz = cos(al) * valR
            val rx = sin(ar) * valR; val rz = cos(ar) * valR
            // dessus : deux flancs par bras, la crête plus claire vers la pointe
            b.tri(0f, h, 0f, lx, valH, lz, mx, my, mz, 1f, 0.70f, 0.16f)
            b.tri(0f, h, 0f, mx, my, mz, rx, valH, rz, 0.98f, 0.64f, 0.13f)
            b.tri(mx, my, mz, lx, valH, lz, tx, tipH, tz, 1f, 0.80f, 0.30f)
            b.tri(mx, my, mz, tx, tipH, tz, rx, valH, rz, 1f, 0.74f, 0.24f)
            // dessous (rarement vu) : à plat
            b.tri(0f, 0f, 0f, lx, 0f, lz, tx, 0f, tz, 0.86f, 0.52f, 0.12f)
            b.tri(0f, 0f, 0f, tx, 0f, tz, rx, 0f, rz, 0.86f, 0.52f, 0.12f)
            // tranche : relie le dessus au dessous
            b.quad(lx, valH, lz, tx, tipH, tz, tx, 0f, tz, lx, 0f, lz, 0.92f, 0.58f, 0.14f)
            b.quad(tx, tipH, tz, rx, valH, rz, rx, 0f, rz, tx, 0f, tz, 0.92f, 0.58f, 0.14f)
        }
        return b.trimmed()
    }

    /** Éclair jaune (deux triangles extrudés qui se chevauchent), hauteur ~1,25, dans le plan X/Y. */
    fun bolt(): FloatArray {
        val b = BoatMeshBuilder(64)
        val pts = floatArrayOf(0.14f, 0.62f, -0.32f, -0.03f, 0.11f, 0.07f, -0.14f, -0.62f, 0.32f, 0.03f, -0.11f, -0.07f)
        val d = 0.08f
        for (t in 0 until 2) {
            val o = t * 6
            val x0 = pts[o]; val y0 = pts[o + 1]; val x1 = pts[o + 2]; val y1 = pts[o + 3]; val x2 = pts[o + 4]; val y2 = pts[o + 5]
            b.tri(x0, y0, d, x1, y1, d, x2, y2, d, 1f, 0.88f, 0.16f)
            b.tri(x0, y0, -d, x2, y2, -d, x1, y1, -d, 1f, 0.88f, 0.16f)
            b.quad(x0, y0, d, x1, y1, d, x1, y1, -d, x0, y0, -d, 0.98f, 0.70f, 0.08f)
            b.quad(x1, y1, d, x2, y2, d, x2, y2, -d, x1, y1, -d, 0.98f, 0.70f, 0.08f)
            b.quad(x2, y2, d, x0, y0, d, x0, y0, -d, x2, y2, -d, 0.98f, 0.70f, 0.08f)
        }
        return b.trimmed()
    }

    /** Sphère unité (la bulle : seule la position sert, c'est aussi la normale). */
    fun sphere(): FloatArray {
        val b = BoatMeshBuilder(1200)
        b.ball(0f, 0f, 0f, 1f, 1f, 1f, 18, 1f, 1f, 1f)
        return b.trimmed()
    }

    // ------------------------------------------------------------------ le lagon (îles + décor), un seul maillage
    fun scenery(): BoatMeshBuilder {
        BoatTrack.ensure()
        val b = BoatMeshBuilder(480000)
        terrain(b)
        val shores = BoatShores(b)
        shores.build()
        val land = b.count
        val rnd = java.util.Random(4242)
        val isl = BoatTrack.ISLANDS
        var k = 0
        while (k < isl.size) {
            val cx = isl[k]; val cz = isl[k + 1]; val rad = isl[k + 2]
            val home = k == 0                     // l'île du phare : il en est le seul bâtiment
            // palmiers
            val palms = (rad * 0.27f).toInt() + 1
            var placed = 0; var tries = 0
            while (placed < palms && tries < 200) {
                tries++
                val a = rnd.nextFloat() * 6.283f; val d = rad * (if (home) 0.35f + 0.55f * rnd.nextFloat() else 0.85f * sqrt(rnd.nextFloat()))
                val x = cx + cos(a) * d; val z = cz + sin(a) * d
                val h = BoatTrack.groundAt(x, z)
                if (h < 0.55f || h > 5f || BoatTrack.edgeAt(x, z) < 5f) continue
                palm(b, x, h - 0.1f, z, 4.4f + 2.6f * rnd.nextFloat(), a + 1.3f, 0.6f + 1.2f * rnd.nextFloat(), rnd)
                placed++
            }
            // rochers sur le rivage
            for (i in 0 until 4) {
                val a = rnd.nextFloat() * 6.283f
                var d = rad * 0.3f
                while (d < rad * 2.2f && BoatTrack.groundAt(cx + cos(a) * d, cz + sin(a) * d) > 0.15f) d += 0.5f
                val x = cx + cos(a) * d; val z = cz + sin(a) * d
                if (BoatTrack.edgeAt(x, z) < 5f) continue
                val s = 0.7f + 1.3f * rnd.nextFloat()
                val gr = 0.56f + 0.12f * rnd.nextFloat()
                b.ax = 0f; b.az = 0f; b.flag = 0f
                b.crag(x, BoatTrack.groundAt(x, z) + s * 0.25f, z, s * 1.2f, s * 0.8f, s, 9, rnd.nextFloat() * 30f, gr, gr * 0.96f, gr * 0.90f, gr * 0.7f, gr * 0.68f, gr * 0.66f, -0.2f)
            }
            // cabane de plage et ponton sur les îles assez grandes
            if (rad >= 14f && !home) {
                val a = rnd.nextFloat() * 6.283f
                hut(b, cx + cos(a) * rad * 0.25f, cz + sin(a) * rad * 0.25f, a, (k / 4) % 4)
                pier(b, cx, cz, rad, a + 2.4f + rnd.nextFloat())
            }
            k += 4
        }
        val lagoon = BoatTrack.course === BoatCourses.LAGOON
        if (lagoon) lighthouse(b, isl[0], isl[1])
        // rochers isolés dans le lagon
        for (i in 0 until (if (lagoon) 26 else 0)) {
            val x = BoatTrack.mapX0 + 60f + rnd.nextFloat() * (BoatTrack.mapSize - 120f)
            val z = BoatTrack.mapZ0 + 60f + rnd.nextFloat() * (BoatTrack.mapSize - 120f)
            if (BoatTrack.edgeAt(x, z) < 6f) continue
            val h = BoatTrack.groundAt(x, z)
            if (h > -0.3f || h < -2.2f) continue
            val s = 0.9f + 1.4f * rnd.nextFloat(); val gr = 0.54f + 0.1f * rnd.nextFloat()
            b.crag(x, h + s * 0.7f, z, s * 1.1f, s * 1.3f, s, 9, rnd.nextFloat() * 30f, gr, gr * 0.96f, gr * 0.90f, gr * 0.7f, gr * 0.68f, gr * 0.66f, -0.2f)
        }
        gate(b)
        if (!BoatTrack.course.inland) chevrons(b)
        android.util.Log.i("BoatGl", "scenery: ${shores.buoyCount} buoys, shores $land + islands ${b.count - land} vertices")
        return b
    }

    /** Couleur des rochers selon l'endroit : ocre à l'épingle, beige doré à l'arche, gris-bleu clair ailleurs. */
    fun rockColor(x: Float, z: Float, out: FloatArray) {
        if (BoatTrack.course !== BoatCourses.LAGOON) { val k = BoatTrack.course.look.rock; out[0] = k[0]; out[1] = k[1]; out[2] = k[2]; return }
        val ochre = (1f - smooth(0f, 28f, z)) * smooth(104f, 120f, x)
        val beige = (1f - smooth(16f, 36f, z)) * (1f - smooth(100f, 116f, x))
        out[0] = 0.62f + (0.90f - 0.62f) * ochre + (0.86f - 0.62f) * beige
        out[1] = 0.65f + (0.64f - 0.65f) * ochre + (0.74f - 0.65f) * beige
        out[2] = 0.68f + (0.44f - 0.68f) * ochre + (0.56f - 0.68f) * beige
    }

    private val rc = FloatArray(3)
    /** Vue d'avion (images de travail) : garde aussi le plateau qu'on ne voit jamais depuis l'eau. */
    var wholeLand = false

    private fun soil(x: Float, z: Float): Float { val h = BoatTrack.groundAt(x, z); return if (BoatTrack.walled(x, z)) min(h, -0.9f) else h }
    private fun terrain(b: BoatMeshBuilder) {
        val cell = 2.0f
        val nx = (BoatTrack.mapSize / cell).toInt()
        b.ax = 0f; b.az = 0f; b.flag = if (BoatTrack.course.look.lava) 8f else 0f
        for (j in 0 until nx) for (i in 0 until nx) {
            val x0 = BoatTrack.mapX0 + i * cell; val z0 = BoatTrack.mapZ0 + j * cell
            val x1 = x0 + cell; val z1 = z0 + cell
            val h00 = soil(x0, z0); val h10 = soil(x1, z0)
            val h01 = soil(x0, z1); val h11 = soil(x1, z1)
            if (max(max(h00, h10), max(h01, h11)) < -0.6f) continue
            if (BoatTrack.course.inland && !wholeLand && (BoatTrack.edgeAt(x0, z0) > 24f || BoatTrack.edgeAt(x1, z1) in 0.2f..4.5f && BoatTrack.edgeAt(x0, z0) in 0.2f..4.5f && BoatTrack.cliffNear(x0, z0) && BoatTrack.cliffNear(x1, z1))) continue      // plateau caché, ou derrière la paroi dessinée à part
            tv2(b, x0, h00, z0); tv2(b, x1, h11, z1); tv2(b, x1, h10, z0)
            tv2(b, x0, h00, z0); tv2(b, x0, h01, z1); tv2(b, x1, h11, z1)
        }
    }

    private fun tv2(b: BoatMeshBuilder, x: Float, h: Float, z: Float) {
        val e = 0.8f
        val gx = (BoatTrack.groundAt(x + e, z) - BoatTrack.groundAt(x - e, z)) / (2f * e)
        val gz = (BoatTrack.groundAt(x, z + e) - BoatTrack.groundAt(x, z - e)) / (2f * e)
        val l = sqrt(gx * gx + 1f + gz * gz)
        val n = BoatTrack.noise(x * 0.35f, z * 0.35f)
        val look = BoatTrack.course.look; val ice = BoatTrack.course === BoatCourses.ICE
        val grass = if (BoatTrack.course.inland) smooth(0.50f, 0.66f, BoatTrack.noise(x * 0.12f, z * 0.12f)) * smooth(2f, 5f, h) else smooth(0.85f, 1.5f, h + (n - 0.5f) * 0.5f)
        val rock = BoatTrack.rockAt(x, z); val mud = BoatTrack.mudAt(x, z)
        val slope = sqrt(gx * gx + gz * gz)
        // la roche affleure sur les pentes des rivages rocheux ; le sable, lui, reste du sable jusqu'à l'eau
        val steep = if (ice) smooth(0.55f, 0.9f, slope + 0.25f * n) * 0.85f else smooth(0.95f, 1.6f, slope) * 0.6f * (1f - rock) + rock * smooth(0.35f, 0.75f, slope + (1f - smooth(0.6f, 2.0f, h)) * 0.8f)
        // deux échelles de taches : aucune grande surface d'une seule couleur
        val n2 = BoatTrack.noise(x * 0.09f + 40f, z * 0.09f); val tone = 0.86f + 0.16f * n + 0.14f * n2
        var r = look.sand[0] * tone; var g = look.sand[1] * tone; var bl = look.sand[2] * tone
        r += ((look.grass[0] + 0.10f * (n2 - 0.5f)) * tone - r) * grass; g += ((look.grass[1] + 0.05f * (n2 - 0.5f)) * tone - g) * grass; bl += (look.grass[2] * tone - bl) * grass
        r += (0.50f + 0.06f * n - r) * mud * 0.75f; g += (0.56f + 0.08f * n - g) * mud * 0.75f; bl += (0.32f - bl) * mud * 0.75f      // vase et mousse
        rockColor(x, z, rc)
        val band = 0.92f + 0.12f * n + 0.05f * sin(h * 3.2f)
        r += (rc[0] * band - r) * steep; g += (rc[1] * band - g) * steep; bl += (rc[2] * band - bl) * steep
        b.v(x, h, z, -gx / l, 1f / l, -gz / l, r, g, bl)
    }

    fun palm(b: BoatMeshBuilder, x: Float, y: Float, z: Float, hgt: Float, dir: Float, lean: Float, rnd: java.util.Random) {
        b.ax = x; b.az = z; b.flag = 2f
        val dx = cos(dir); val dz = sin(dir)
        val seg = 5
        var px = x; var py = y; var pz = z
        for (i in 0 until seg) {
            val t = (i + 1f) / seg
            val qx = x + dx * lean * t * t; val qy = y + hgt * t; val qz = z + dz * lean * t * t
            val shade = if (i % 2 == 0) 1f else 0.88f
            b.cyl(px, py, pz, qx, qy, qz, 0.30f - 0.15f * (i.toFloat() / seg), 0.30f - 0.15f * t, 6, 0.62f * shade, 0.46f * shade, 0.32f * shade, false)
            px = qx; py = qy; pz = qz
        }
        // noix de coco
        for (i in 0 until 2) { val a = i * 2.1f; b.ball(px + cos(a) * 0.22f, py - 0.15f, pz + sin(a) * 0.22f, 0.17f, 0.17f, 0.17f, 5, 0.45f, 0.32f, 0.2f) }
        // palmes : rubans qui retombent, pliés en V
        val fronds = 8
        for (f in 0 until fronds) {
            val a = f * 6.283f / fronds + rnd.nextFloat() * 0.4f
            val fx = cos(a); val fz = sin(a); val sx = -fz; val sz = fx
            val len = 2.9f + 0.9f * rnd.nextFloat()
            val gcol = 0.80f + 0.2f * rnd.nextFloat()
            val n = 3
            for (i in 0 until n) {
                val s0 = i.toFloat() / n; val s1 = (i + 1f) / n
                val y0 = py + 0.9f * s0 - 2.1f * s0 * s0; val y1 = py + 0.9f * s1 - 2.1f * s1 * s1
                val w0 = 0.62f * sin(PI.toFloat() * (0.12f + 0.88f * s0)); val w1 = 0.62f * sin(PI.toFloat() * (0.12f + 0.88f * s1))
                val c0x = px + fx * len * s0; val c0z = pz + fz * len * s0
                val c1x = px + fx * len * s1; val c1z = pz + fz * len * s1
                val r = 0.30f * gcol; val g = 0.47f * gcol; val bl = 0.18f * gcol
                for (side in -1..1 step 2) {
                    val sd = side.toFloat()
                    b.quad(c0x, y0, c0z, c1x, y1, c1z, c1x + sx * w1 * sd, y1 - 0.22f * w1 / 0.62f, c1z + sz * w1 * sd,
                        c0x + sx * w0 * sd, y0 - 0.22f * w0 / 0.62f, c0z + sz * w0 * sd, r * (if (side > 0) 1f else 0.9f), g * (if (side > 0) 1f else 0.9f), bl)
                }
            }
        }
        b.ax = 0f; b.az = 0f; b.flag = 0f
    }

    private val HUT = floatArrayOf(0.99f, 0.62f, 0.55f, 0.55f, 0.80f, 0.95f, 1f, 0.86f, 0.45f, 0.70f, 0.90f, 0.70f)

    fun hut(b: BoatMeshBuilder, x: Float, z: Float, yaw: Float, col: Int) {
        val h = BoatTrack.groundAt(x, z)
        if (h < 0.7f) return
        val r = HUT[col * 3]; val g = HUT[col * 3 + 1]; val bl = HUT[col * 3 + 2]
        b.box(x, h + 1.0f, z, 1.5f, 1.2f, 1.3f, yaw, r, g, bl)
        b.box(x + sin(yaw) * 1.31f, h + 0.7f, z + cos(yaw) * 1.31f, 0.4f, 0.75f, 0.03f, yaw, 0.99f, 0.98f, 0.94f)
        // toit à deux pentes
        val c = cos(yaw); val s = sin(yaw)
        val ex = c * 1.9f; val ez = -s * 1.9f; val fx = s * 1.6f; val fz = c * 1.6f
        val y0 = h + 2.15f; val y1 = h + 3.25f
        b.quad(x - ex - fx, y0, z - ez - fz, x - ex + fx, y0, z - ez + fz, x + fx, y1, z + fz, x - fx, y1, z - fz, 0.96f, 0.96f, 0.92f)
        b.quad(x + ex + fx, y0, z + ez + fz, x + ex - fx, y0, z + ez - fz, x - fx, y1, z - fz, x + fx, y1, z + fz, 0.90f, 0.90f, 0.86f)
        b.tri(x - ex + fx, y0, z - ez + fz, x + ex + fx, y0, z + ez + fz, x + fx, y1, z + fz, r * 0.92f, g * 0.92f, bl * 0.92f)
        b.tri(x + ex - fx, y0, z + ez - fz, x - ex - fx, y0, z - ez - fz, x - fx, y1, z - fz, r * 0.92f, g * 0.92f, bl * 0.92f)
    }

    private fun pier(b: BoatMeshBuilder, cx: Float, cz: Float, rad: Float, a: Float) {
        val dx = cos(a); val dz = sin(a)
        var d = rad * 0.3f
        while (d < rad * 2.4f && BoatTrack.groundAt(cx + dx * d, cz + dz * d) > 0.35f) d += 0.4f
        val len = 10f
        val ex = cx + dx * (d + len); val ez = cz + dz * (d + len)
        if (BoatTrack.edgeAt(ex, ez) < 5f || BoatTrack.edgeAt(cx + dx * (d + len * 0.5f), cz + dz * (d + len * 0.5f)) < 5f) return
        val yaw = kotlin.math.atan2(dx, dz)
        val n = 12
        for (i in 0 until n) {
            val t = d - 1.5f + (len + 1.5f) * (i + 0.5f) / n
            val w = if (i % 2 == 0) 1f else 0.9f
            b.box(cx + dx * t, 0.85f, cz + dz * t, 0.95f, 0.06f, (len + 1.5f) / n * 0.46f, yaw, 0.74f * w, 0.56f * w, 0.38f * w)
            if (i % 3 == 1) for (side in -1..1 step 2) {
                val px = cx + dx * t - dz * side * 0.85f; val pz = cz + dz * t + dx * side * 0.85f
                b.cyl(px, -2.2f, pz, px, 1.25f, pz, 0.11f, 0.11f, 6, 0.52f, 0.38f, 0.26f)
            }
        }
    }

    private fun lighthouse(b: BoatMeshBuilder, x: Float, z: Float) {
        val h = BoatTrack.groundAt(x, z)
        var y = h - 0.3f; var r = 1.7f
        for (i in 0 until 5) {
            val red = i % 2 == 1
            b.cyl(x, y, z, x, y + 2.1f, z, r, r - 0.17f, 14, if (red) 0.96f else 0.99f, if (red) 0.42f else 0.98f, if (red) 0.38f else 0.95f, false)
            y += 2.1f; r -= 0.17f
        }
        b.cyl(x, y, z, x, y + 0.18f, z, r + 0.45f, r + 0.45f, 14, 0.30f, 0.32f, 0.38f)
        b.cyl(x, y + 0.18f, z, x, y + 1.25f, z, r * 0.72f, r * 0.72f, 12, 1f, 0.95f, 0.62f, false)
        b.cyl(x, y + 1.25f, z, x, y + 2.1f, z, r + 0.2f, 0.05f, 14, 0.96f, 0.42f, 0.38f)
    }

    /** Arche de départ : deux mâts rayés et une banderole à damier. */
    private fun gate(b: BoatMeshBuilder) {
        val tx = BoatTrack.tx[0]; val tz = BoatTrack.tz[0]
        val rx = -tz; val rz = tx
        val w = max(BoatTrack.edge[0][0], BoatTrack.edge[1][0]) + 0.8f      // mâts derrière la ligne d'eau, hors du chenal
        val yaw = kotlin.math.atan2(tx, tz)
        for (side in -1..1 step 2) {
            val x = BoatTrack.px[0] + rx * side * w; val z = BoatTrack.pz[0] + rz * side * w
            for (i in 0 until 6) {
                val coral = i % 2 == 0
                b.cyl(x, -1f + i * 1.25f, z, x, 0.25f + i * 1.25f, z, 0.26f, 0.26f, 9, if (coral) 0.98f else 0.99f, if (coral) 0.47f else 0.98f, if (coral) 0.40f else 0.95f, false)
            }
            b.ball(x, 6.7f, z, 0.42f, 0.42f, 0.42f, 9, 0.98f, 0.47f, 0.40f)
        }
        val cols = 16
        for (i in 0 until cols) for (j in 0 until 2) {
            val t = -w + (i + 0.5f) * 2f * w / cols
            val dark = (i + j) % 2 == 0
            val v = if (dark) 0.16f else 0.99f
            b.box(BoatTrack.px[0] + rx * t, 5.25f + j * 0.7f, BoatTrack.pz[0] + rz * t, w / cols, 0.35f, 0.06f, yaw, v, v, if (dark) 0.22f else 0.97f)
        }
    }

    private val cA = FloatArray(3); private val cB = FloatArray(3); private val cC = FloatArray(3)

    /** Panneaux à chevrons à l'extérieur des virages : ils montrent de quel côté le chenal tourne. */
    private fun chevrons(b: BoatMeshBuilder) {
        val every = (17f / BoatTrack.STEP).toInt()
        var i = 0
        while (i < BoatTrack.n) {
            val cv = BoatTrack.curvature(i)
            if (abs(cv) > 0.024f) {
                // cap qui augmente = virage à gauche : le panneau est à l'extérieur, donc à droite
                val side = if (cv > 0f) 1f else -1f
                val tx = BoatTrack.tx[i]; val tz = BoatTrack.tz[i]
                val rx = -tz; val rz = tx
                val lim = BoatTrack.edge[if (side > 0f) 1 else 0][i] + 3.0f
                val x = BoatTrack.px[i] + rx * side * lim; val z = BoatTrack.pz[i] + rz * side * lim
                val ok = BoatTrack.distAt(x, z) > lim - 2f
                if (ok) {
                    // panneau tourné vers l'intérieur du virage (on le voit en arrivant et pendant la glissade)
                    val nx = -rx * side * 0.8f - tx * 0.6f; val nz = -rz * side * 0.8f - tz * 0.6f
                    val nl = sqrt(nx * nx + nz * nz)
                    val ux = -nz / nl; val uz = nx / nl          // largeur du panneau
                    val g = BoatTrack.groundAt(x, z); val py = max(2.25f, g + 1.7f)
                    for (s in -1..1 step 2) b.cyl(x + ux * s * 1.3f, g - 0.3f, z + uz * s * 1.3f, x + ux * s * 1.3f, py + 0.35f, z + uz * s * 1.3f, 0.09f, 0.09f, 6, 0.9f, 0.9f, 0.9f)
                    cA[0] = ux * 1.75f; cA[1] = 0f; cA[2] = uz * 1.75f
                    cB[0] = 0f; cB[1] = 0.72f; cB[2] = 0f
                    cC[0] = nx / nl * 0.05f; cC[1] = 0f; cC[2] = nz / nl * 0.05f
                    b.obox(x, py, z, cA, cB, cC, 0.99f, 0.47f, 0.40f)
                    // trois chevrons blancs pointés vers l'intérieur du virage (le côté opposé au panneau)
                    val pdx = -rx * side; val pdz = -rz * side
                    val dirSign = if (pdx * ux + pdz * uz > 0f) 1f else -1f
                    for (c in -1..1) for (half in -1..1 step 2) {
                        val ccx = x + ux * c * 1.05f + nx / nl * 0.07f; val ccz = z + uz * c * 1.05f + nz / nl * 0.07f
                        // barre inclinée : du bord vers la pointe
                        cA[0] = ux * 0.26f * dirSign; cA[1] = -half * 0.24f; cA[2] = uz * 0.26f * dirSign
                        cB[0] = ux * 0.07f * dirSign * half; cB[1] = 0.075f; cB[2] = uz * 0.07f * dirSign * half
                        cC[0] = nx / nl * 0.03f; cC[1] = 0f; cC[2] = nz / nl * 0.03f
                        b.obox(ccx, py + half * 0.24f, ccz, cA, cB, cC, 0.99f, 0.99f, 0.97f)
                    }
                }
            }
            i += every
        }
    }
}
