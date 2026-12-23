package com.goodbrainrot.app.ui.jelly

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// Animaux en gelée — la matière : chaque animal est sculpté par des ellipsoïdes fondus ensemble (champ de distance),
// puis habillé d'une peau de triangles lisse. Chaque sommet connaît l'ÉPAISSEUR de gelée derrière lui : c'est elle qui
// rend les oreilles claires et le ventre profond, comme de la vraie gelée. Yeux, becs et sourires sont de petites
// pièces à part, nettes, que le shader sait faire cligner et ouvrir.
//
// Tout est calculé au lancement du jeu, hors du fil d'affichage ; aucun modèle embarqué.
// Repère d'un animal : une case de côté 1, centrée en 0, y vers le haut, z vers le joueur.
// ===========================================================================

/** Flottants par sommet : position(3) normale(3) couleur(3) gelée(1) épaisseur(1) occlusion(1) pièce(1) repère(1). */
internal const val JV = 14
/** Pièces animées par le shader. */
internal object JPart { const val BODY = 0f; const val EYE = 1f; const val MOUTH = 2f; const val BEAK = 3f }

internal class JMesh(val v: FloatArray, val ix: ShortArray) { val verts: Int get() = v.size / JV }

/** Accumulateur de sommets et de triangles. */
internal class JMeshBuilder {
    var v = FloatArray(4096 * JV); var nv = 0
    var ix = ShortArray(4096 * 6); var ni = 0
    fun vert(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, c: FloatArray, jelly: Float, thick: Float, ao: Float, part: Float = 0f, aux: Float = 0f): Int {
        if ((nv + 1) * JV > v.size) v = v.copyOf(v.size * 2)
        val o = nv * JV
        v[o] = x; v[o + 1] = y; v[o + 2] = z; v[o + 3] = nx; v[o + 4] = ny; v[o + 5] = nz
        v[o + 6] = c[0]; v[o + 7] = c[1]; v[o + 8] = c[2]; v[o + 9] = jelly; v[o + 10] = thick; v[o + 11] = ao; v[o + 12] = part; v[o + 13] = aux
        return nv++
    }
    fun tri(a: Int, b: Int, c: Int) {
        if (ni + 3 > ix.size) ix = ix.copyOf(ix.size * 2)
        ix[ni++] = a.toShort(); ix[ni++] = b.toShort(); ix[ni++] = c.toShort()
    }
    fun build() = JMesh(v.copyOf(nv * JV), ix.copyOf(ni))

    /** Ellipsoïde net (œil, truffe, bec) ; [solid] : 0 gelée … 1 bonbon opaque. */
    fun ellipsoid(cx: Float, cy: Float, cz: Float, rx: Float, ry: Float, rz: Float, c: FloatArray, solid: Float, part: Float = 0f, aux: Float = 0f, seg: Int = 14, rot: Float = 0f, thick: Float = 0.5f) {
        val rings = seg * 2 / 3; val base = nv
        val cr = cos(rot); val sr = sin(rot)
        for (i in 0..rings) {
            val a = PI.toFloat() * i / rings; val sy = cos(a); val r = sin(a)
            for (j in 0..seg) {
                val b = 2f * PI.toFloat() * j / seg
                val ux = r * cos(b); val uz = r * sin(b)
                val px = ux * rx; val py = sy * ry
                var nx = ux / rx; var ny = sy / ry; var nz = uz / rz
                val l = sqrt(nx * nx + ny * ny + nz * nz); nx /= l; ny /= l; nz /= l
                vert(cx + px * cr - py * sr, cy + px * sr + py * cr, cz + uz * rz, nx * cr - ny * sr, nx * sr + ny * cr, nz, c, 1f - solid, thick, 1f, part, aux)
            }
        }
        for (i in 0 until rings) for (j in 0 until seg) {
            val a = base + i * (seg + 1) + j; val b = a + seg + 1
            tri(a, a + 1, b); tri(a + 1, b + 1, b)
        }
    }
}

private fun rgb(hex: Int) = floatArrayOf((hex shr 16 and 255) / 255f, (hex shr 8 and 255) / 255f, (hex and 255) / 255f)

/**
 * Une sculpture : des ellipsoïdes fondus. [paint] ajoute de la couleur sans matière (ventre clair, joues).
 * Les symétriques (gauche et droite) s'écrivent une seule fois avec [both].
 */
internal class JSculpt {
    private val p = ArrayList<FloatArray>()        // cx cy cz 1/rx 1/ry 1/rz cos sin k r g b minr
    private val q = ArrayList<FloatArray>()        // peinture : cx cy cz r doux r g b force
    fun blob(cx: Float, cy: Float, cz: Float, rx: Float, ry: Float, rz: Float, c: FloatArray, rot: Float = 0f, k: Float = 0.05f) {
        p.add(floatArrayOf(cx, cy, cz, 1f / rx, 1f / ry, 1f / rz, cos(rot), sin(rot), k, c[0], c[1], c[2], min(rx, min(ry, rz))))
    }
    fun both(cx: Float, cy: Float, cz: Float, rx: Float, ry: Float, rz: Float, c: FloatArray, rot: Float = 0f, k: Float = 0.05f) {
        blob(cx, cy, cz, rx, ry, rz, c, rot, k); blob(-cx, cy, cz, rx, ry, rz, c, -rot, k)
    }
    fun paint(cx: Float, cy: Float, cz: Float, r: Float, soft: Float, c: FloatArray, force: Float = 1f) { q.add(floatArrayOf(cx, cy, cz, r, soft, c[0], c[1], c[2], force)) }
    fun paintBoth(cx: Float, cy: Float, cz: Float, r: Float, soft: Float, c: FloatArray, force: Float = 1f) { paint(cx, cy, cz, r, soft, c, force); paint(-cx, cy, cz, r, soft, c, force) }

    private fun one(e: FloatArray, x: Float, y: Float, z: Float): Float {
        val dx = x - e[0]; val dy = y - e[1]; val dz = z - e[2]
        val ax = (dx * e[6] + dy * e[7]) * e[3]; val ay = (-dx * e[7] + dy * e[6]) * e[4]; val az = dz * e[5]
        val k0 = sqrt(ax * ax + ay * ay + az * az)
        if (k0 < 1e-4f) return -e[12]
        val bx = ax * e[3]; val by = ay * e[4]; val bz = az * e[5]
        return k0 * (k0 - 1f) / sqrt(bx * bx + by * by + bz * bz)
    }
    fun dist(x: Float, y: Float, z: Float): Float {
        var d = 9f
        for (i in p.indices) {
            val e = p[i]; val di = one(e, x, y, z); val k = e[8]
            val h = max(k - abs(d - di), 0f) / k
            d = min(d, di) - h * h * k * 0.25f
        }
        return d
    }
    /** Couleur au point donné : celle des volumes les plus proches, puis la peinture. */
    fun color(x: Float, y: Float, z: Float, out: FloatArray) {
        var w = 0f; out[0] = 0f; out[1] = 0f; out[2] = 0f
        for (e in p) { val a = exp(-max(one(e, x, y, z), -0.02f) * 60f); w += a; out[0] += e[9] * a; out[1] += e[10] * a; out[2] += e[11] * a }
        for (i in 0..2) out[i] /= w
        for (e in q) {
            val dx = x - e[0]; val dy = y - e[1]; val dz = z - e[2]
            val r = sqrt(dx * dx + dy * dy + dz * dz)
            var a = ((e[3] + e[4] - r) / e[4]).coerceIn(0f, 1f); a = a * a * (3f - 2f * a) * e[8]
            for (i in 0..2) out[i] += (e[5 + i] - out[i]) * a
        }
    }
    /** Profondeur z de la surface vue de face en (x, y), ou NaN si rien. */
    fun front(x: Float, y: Float): Float {
        var z = 0.6f
        repeat(60) { val d = dist(x, y, z); if (d < 0.0015f) return z; z -= max(d * 0.8f, 0.002f); if (z < -0.5f) return Float.NaN }
        return z
    }
    fun normal(x: Float, y: Float, z: Float, out: FloatArray) {
        val e = 0.004f
        val nx = dist(x + e, y, z) - dist(x - e, y, z); val ny = dist(x, y + e, z) - dist(x, y - e, z); val nz = dist(x, y, z + e) - dist(x, y, z - e)
        val l = max(sqrt(nx * nx + ny * ny + nz * nz), 1e-6f); out[0] = nx / l; out[1] = ny / l; out[2] = nz / l
    }

    /** Habille la sculpture : une grille de pas [step], un sommet par cellule traversée, posé exactement sur la surface. */
    fun skin(out: JMeshBuilder, step: Float, jelly: Float = 1f, half: FloatArray = floatArrayOf(0.60f, 0.60f, 0.50f)) {
        val nx = (half[0] * 2 / step).toInt() + 2; val ny = (half[1] * 2 / step).toInt() + 2; val nz = (half[2] * 2 / step).toInt() + 2
        val ox = -nx * step / 2f; val oy = -ny * step / 2f; val oz = -nz * step / 2f
        val f = FloatArray((nx + 1) * (ny + 1) * (nz + 1))
        fun id(i: Int, j: Int, k: Int) = (k * (ny + 1) + j) * (nx + 1) + i
        // par blocs : loin de la surface, une seule mesure suffit pour tout le bloc
        val b = 4; val reach = b * step * 0.5f * 1.75f
        for (k0 in 0..nz step b) for (j0 in 0..ny step b) for (i0 in 0..nx step b) {
            val m = (b - 1) * 0.5f
            val d0 = dist(ox + (i0 + m) * step, oy + (j0 + m) * step, oz + (k0 + m) * step)
            val far = abs(d0) > reach * 1.7f
            for (k in k0..min(nz, k0 + b - 1)) for (j in j0..min(ny, j0 + b - 1)) for (i in i0..min(nx, i0 + b - 1))
                f[id(i, j, k)] = if (far) d0 else dist(ox + i * step, oy + j * step, oz + k * step)
        }
        val at = IntArray(f.size) { -1 }
        val nrm = FloatArray(3); val col = FloatArray(3)
        for (k in 0 until nz) for (j in 0 until ny) for (i in 0 until nx) {
            var mask = 0
            for (q in 0..7) if (f[id(i + (q and 1), j + (q shr 1 and 1), k + (q shr 2))] < 0f) mask = mask or (1 shl q)
            if (mask == 0 || mask == 255) continue
            var sx = 0f; var sy = 0f; var sz = 0f; var n = 0
            for (e in EDGES) {
                val a = e shr 3; val c = e and 7
                if ((mask shr a and 1) == (mask shr c and 1)) continue
                val fa = f[id(i + (a and 1), j + (a shr 1 and 1), k + (a shr 2))]; val fc = f[id(i + (c and 1), j + (c shr 1 and 1), k + (c shr 2))]
                val t = fa / (fa - fc)
                sx += (a and 1) + t * ((c and 1) - (a and 1)); sy += (a shr 1 and 1) + t * ((c shr 1 and 1) - (a shr 1 and 1)); sz += (a shr 2) + t * ((c shr 2) - (a shr 2)); n++
            }
            var x = ox + (i + sx / n) * step; var y = oy + (j + sy / n) * step; var z = oz + (k + sz / n) * step
            repeat(2) { normal(x, y, z, nrm); val d = dist(x, y, z).coerceIn(-step, step); x -= nrm[0] * d; y -= nrm[1] * d; z -= nrm[2] * d }
            normal(x, y, z, nrm); color(x, y, z, col)
            // épaisseur : on traverse la gelée tout droit jusqu'à ressortir
            var t = 0.03f; var last = -0.03f; var through = 0.62f
            while (t < 0.62f) { val d = dist(x - nrm[0] * t, y - nrm[1] * t, z - nrm[2] * t); if (d > 0f) { through = t - 0.045f * d / (d - last + 1e-5f); break }; last = d; t += 0.045f }
            var ao = 0f; var wt = 0f
            for (h in AO) { val w = 1f - h * 2f; ao += w * (dist(x + nrm[0] * h, y + nrm[1] * h, z + nrm[2] * h) / h).coerceIn(0f, 1f); wt += w }
            at[id(i, j, k)] = out.vert(x, y, z, nrm[0], nrm[1], nrm[2], col, jelly, (through / 0.55f).coerceIn(0f, 1f), ao / wt)
        }
        for (k in 1 until nz) for (j in 1 until ny) for (i in 1 until nx) {
            val a = f[id(i, j, k)] < 0f
            fun quad(p0: Int, p1: Int, p2: Int, p3: Int, flip: Boolean) {
                if (p0 < 0 || p1 < 0 || p2 < 0 || p3 < 0) return
                if (flip) { out.tri(p0, p2, p1); out.tri(p0, p3, p2) } else { out.tri(p0, p1, p2); out.tri(p0, p2, p3) }
            }
            if (a != (f[id(i + 1, j, k)] < 0f)) quad(at[id(i, j - 1, k - 1)], at[id(i, j, k - 1)], at[id(i, j, k)], at[id(i, j - 1, k)], !a)
            if (a != (f[id(i, j + 1, k)] < 0f)) quad(at[id(i - 1, j, k - 1)], at[id(i - 1, j, k)], at[id(i, j, k)], at[id(i, j, k - 1)], !a)
            if (a != (f[id(i, j, k + 1)] < 0f)) quad(at[id(i - 1, j - 1, k)], at[id(i, j - 1, k)], at[id(i, j, k)], at[id(i - 1, j, k)], !a)
        }
    }

    private companion object {
        val AO = floatArrayOf(0.04f, 0.09f, 0.16f)
        val EDGES = intArrayOf(0 * 8 + 1, 2 * 8 + 3, 4 * 8 + 5, 6 * 8 + 7, 0 * 8 + 2, 1 * 8 + 3, 4 * 8 + 6, 5 * 8 + 7, 0 * 8 + 4, 1 * 8 + 5, 2 * 8 + 6, 3 * 8 + 7)
    }
}

/** Les sept animaux, l'œuf, l'étoile et les accessoires. */
internal object JellyGeo {
    private val INK = rgb(0x1A1016); private val WHITE = floatArrayOf(1f, 1f, 1f)
    /** Couleur vive de chaque gelée (éclats, lueurs, ombres colorées), dans l'ordre de [JKind]. */
    val TINT = arrayOf(rgb(0xFFCF1A), rgb(0x3FD14A), rgb(0x2E8BFF), rgb(0xFF7DB4), rgb(0xFF8A1C), rgb(0x9B55F0), rgb(0xF0283C), rgb(0xFFF1DC), rgb(0xFFE36B))

    private class Face(val eyeX: Float, val eyeY: Float, val eyeR: Float, val mouthY: Float, val mouthW: Float)

    private fun body(s: JSculpt, c: FloatArray, paw: FloatArray, wide: Float = 1f) {
        s.blob(0f, -0.225f, 0f, 0.235f * wide, 0.215f, 0.195f, c, k = 0.06f)
        s.both(0.225f * wide, -0.175f, 0.09f, 0.070f, 0.115f, 0.075f, paw, rot = 0.55f, k = 0.045f)
        s.both(0.150f * wide, -0.375f, 0.125f, 0.105f, 0.078f, 0.115f, paw, k = 0.045f)
    }

    private fun sculpt(kind: Int): Pair<JSculpt, Face> {
        val s = JSculpt()
        return s to when (kind) {
            JKind.DUCK -> {
                val c = rgb(0xFFD21E); val foot = rgb(0xFF9A1E)
                s.blob(0f, -0.20f, -0.01f, 0.275f, 0.225f, 0.215f, c, k = 0.06f)
                s.blob(0f, 0.125f, 0.03f, 0.275f, 0.255f, 0.245f, c, k = 0.07f)
                s.both(0.285f, -0.165f, 0.03f, 0.075f, 0.135f, 0.110f, rgb(0xFFBE10), rot = 0.75f, k = 0.05f)
                s.both(0.135f, -0.395f, 0.13f, 0.115f, 0.050f, 0.130f, foot, k = 0.03f)
                // la houppette
                s.blob(0.010f, 0.395f, 0.01f, 0.052f, 0.075f, 0.055f, c, rot = -0.25f, k = 0.05f)
                s.blob(0.055f, 0.435f, 0.01f, 0.052f, 0.040f, 0.048f, c, rot = -0.35f, k = 0.05f)
                s.paint(0f, -0.23f, 0.24f, 0.10f, 0.12f, rgb(0xFFF0A0), 0.8f); s.paintBoth(0.185f, 0.055f, 0.20f, 0.025f, 0.055f, rgb(0xFF9A5A), 0.8f)
                Face(0.120f, 0.175f, 0.044f, 0f, 0f)
            }
            JKind.FROG -> {
                val c = rgb(0x38CC3E); val l = rgb(0xC9F78C)
                body(s, c, c, 1.08f)
                s.blob(0f, 0.085f, 0.02f, 0.335f, 0.225f, 0.245f, c, k = 0.07f)
                s.both(0.185f, 0.285f, 0.06f, 0.112f, 0.112f, 0.105f, c, k = 0.05f)
                s.paint(0f, -0.24f, 0.22f, 0.10f, 0.12f, l, 0.9f); s.paint(0f, -0.02f, 0.27f, 0.10f, 0.14f, l, 0.45f); s.paintBoth(0.245f, 0.055f, 0.18f, 0.03f, 0.055f, rgb(0xFF9B8A), 0.8f)
                Face(0.185f, 0.295f, 0.056f, 0.045f, 0.150f)
            }
            JKind.ELEPHANT -> {
                val c = rgb(0x2F93FF); val l = rgb(0xA8DCFF)
                body(s, c, c)
                s.blob(0f, 0.115f, 0.02f, 0.265f, 0.250f, 0.240f, c, k = 0.07f)
                s.both(0.345f, 0.145f, -0.05f, 0.165f, 0.205f, 0.078f, c, rot = -0.18f, k = 0.05f)
                s.paintBoth(0.360f, 0.135f, 0.02f, 0.075f, 0.07f, rgb(0xFFB7DA), 0.85f)
                // la trompe, qui se relève au bout
                val t = arrayOf(floatArrayOf(0f, 0.05f, 0.255f, 0.072f), floatArrayOf(0.004f, -0.02f, 0.300f, 0.064f), floatArrayOf(0.016f, -0.085f, 0.325f, 0.058f),
                    floatArrayOf(0.045f, -0.140f, 0.340f, 0.053f), floatArrayOf(0.095f, -0.165f, 0.350f, 0.049f), floatArrayOf(0.143f, -0.140f, 0.358f, 0.047f), floatArrayOf(0.160f, -0.090f, 0.362f, 0.048f))
                for (e in t) s.blob(e[0], e[1], e[2], e[3], e[3], e[3], c, k = 0.035f)
                s.paint(0f, -0.25f, 0.21f, 0.09f, 0.12f, l, 0.8f); s.paintBoth(0.175f, 0.055f, 0.20f, 0.025f, 0.05f, rgb(0xFF9FC8), 0.8f)
                Face(0.120f, 0.165f, 0.044f, 0f, 0f)
            }
            JKind.PIG -> {
                val c = rgb(0xFF86BA); val d = rgb(0xFF5C9C)
                body(s, c, c, 1.05f)
                s.blob(0f, 0.105f, 0.02f, 0.300f, 0.255f, 0.245f, c, k = 0.07f)
                s.both(0.205f, 0.345f, 0.040f, 0.088f, 0.112f, 0.062f, d, rot = 0.55f, k = 0.04f)
                s.both(0.262f, 0.310f, 0.085f, 0.056f, 0.070f, 0.052f, d, rot = 0.95f, k = 0.05f)
                s.blob(0f, 0.045f, 0.265f, 0.112f, 0.082f, 0.060f, d, k = 0.025f)
                s.paint(0f, -0.25f, 0.21f, 0.09f, 0.12f, rgb(0xFFD3E6), 0.9f); s.paintBoth(0.205f, 0.030f, 0.20f, 0.025f, 0.05f, rgb(0xFF4F88), 0.6f)
                Face(0.135f, 0.165f, 0.043f, -0.075f, 0.055f)
            }
            JKind.LION -> {
                val c = rgb(0xFFB02E); val mane = rgb(0xE8560F); val l = rgb(0xFFE9B0)
                body(s, c, c)
                for (i in 0 until 12) {
                    val a = (i + 0.5f) / 12f * 2f * PI.toFloat()
                    s.blob(cos(a) * 0.285f, 0.115f + sin(a) * 0.268f, -0.03f, 0.105f, 0.105f, 0.095f, mane, k = 0.035f)
                }
                s.blob(0f, 0.115f, 0.055f, 0.232f, 0.215f, 0.215f, c, k = 0.03f)
                s.both(0.175f, 0.300f, 0.055f, 0.066f, 0.066f, 0.045f, c, k = 0.03f)
                s.blob(0f, 0.030f, 0.225f, 0.105f, 0.075f, 0.070f, l, k = 0.05f)
                s.paint(0f, -0.25f, 0.21f, 0.09f, 0.12f, l, 0.9f); s.paintBoth(0.160f, 0.040f, 0.22f, 0.02f, 0.05f, rgb(0xFF6A3A), 0.7f)
                Face(0.105f, 0.160f, 0.041f, 0.018f, 0.060f)
            }
            JKind.OWL -> {
                val c = rgb(0x9250EE); val l = rgb(0xE6D2FF); val d = rgb(0x7434D6)
                s.blob(0f, -0.170f, 0f, 0.275f, 0.265f, 0.215f, c, k = 0.06f)
                s.blob(0f, 0.120f, 0.02f, 0.310f, 0.245f, 0.235f, c, k = 0.09f)
                s.both(0.225f, 0.330f, 0.02f, 0.066f, 0.125f, 0.062f, c, rot = -0.50f, k = 0.06f)
                s.both(0.290f, -0.170f, 0.02f, 0.070f, 0.175f, 0.115f, d, rot = 0.22f, k = 0.04f)
                s.both(0.095f, -0.410f, 0.12f, 0.075f, 0.042f, 0.085f, rgb(0xFF9A1E), k = 0.02f)
                s.paint(0f, -0.20f, 0.24f, 0.12f, 0.10f, l, 0.85f)
                Face(0.130f, 0.135f, 0.058f, 0f, 0f)
            }
            else -> {
                val c = rgb(0xEE2438); val l = rgb(0xFFB0A2)
                body(s, c, c, 1.04f)
                s.blob(0f, 0.105f, 0.02f, 0.285f, 0.250f, 0.240f, c, k = 0.07f)
                s.both(0.215f, 0.325f, 0f, 0.098f, 0.098f, 0.062f, c, k = 0.04f)
                s.paintBoth(0.218f, 0.325f, 0.065f, 0.030f, 0.04f, l, 0.9f)
                s.blob(0f, 0.030f, 0.215f, 0.110f, 0.082f, 0.070f, l, k = 0.05f)
                s.paint(0f, -0.25f, 0.21f, 0.10f, 0.12f, l, 0.9f)
                Face(0.120f, 0.165f, 0.043f, 0.012f, 0.058f)
            }
        }
    }

    /** Œil rond et brillant : la bille noire, deux reflets. */
    private fun eye(m: JMeshBuilder, s: JSculpt, x: Float, y: Float, r: Float, seg: Int) {
        val z = s.front(x, y)
        m.ellipsoid(x, y, z - r * 0.15f, r, r * 1.16f, r * 0.62f, INK, 1f, JPart.EYE, y, seg)
        if (seg >= 10) {
            m.ellipsoid(x - r * 0.30f, y + r * 0.42f, z + r * 0.42f, r * 0.30f, r * 0.32f, r * 0.12f, WHITE, 2f, JPart.EYE, y, 8)
            m.ellipsoid(x + r * 0.34f, y - r * 0.42f, z + r * 0.38f, r * 0.15f, r * 0.15f, r * 0.08f, WHITE, 2f, JPart.EYE, y, 6)
        }
    }

    /** Sourire posé sur la surface ; dessiné grand ouvert, le shader le referme (pièce MOUTH, repère = trait du haut). */
    private fun mouth(m: JMeshBuilder, s: JSculpt, cy: Float, w: Float, seg: Int) {
        val dark = rgb(0x5A0A1E); val tongue = rgb(0xFF6C86); val n = FloatArray(3)
        val rows = 4; val base = m.nv
        for (j in 0..rows) for (i in 0..seg) {
            val u = i * 2f / seg - 1f
            val top = cy + u * u * w * 0.34f
            val y = top - w * 0.95f * (1f - u * u) * j / rows - 0.008f * (j.toFloat() / rows)
            val x = u * w
            val z = s.front(x, top - 0.02f * j / rows); s.normal(x, top, z, n)
            m.vert(x, y, z + 0.006f, n[0], n[1], n[2], if (j >= 3) tongue else dark, 0f, 0.5f, 1f, JPart.MOUTH, top)
        }
        for (j in 0 until rows) for (i in 0 until seg) { val a = base + j * (seg + 1) + i; val b = a + seg + 1; m.tri(a, b, a + 1); m.tri(a + 1, b, b + 1) }
    }

    /** L'animal [kind] ; [step] : finesse de la peau (0,026 pour les grands rôles, 0,042 sur le plateau, 0,06 sinon). */
    fun animal(kind: Int, step: Float): JMesh {
        val (s, f) = sculpt(kind)
        val m = JMeshBuilder()
        s.skin(m, step)
        val seg = if (step < 0.03f) 18 else if (step < 0.05f) 12 else 8
        if (kind == JKind.OWL) {
            // les lunettes de plumes claires
            for (x in floatArrayOf(-f.eyeX, f.eyeX)) { val z = s.front(x, f.eyeY); m.ellipsoid(x, f.eyeY, z - 0.022f, 0.108f, 0.108f, 0.042f, rgb(0xFFF3DC), 0.7f, seg = seg + 4) }
            for (x in floatArrayOf(-f.eyeX, f.eyeX)) { val z = s.front(x, f.eyeY) + 0.016f
                m.ellipsoid(x, f.eyeY, z - 0.012f, f.eyeR, f.eyeR * 1.08f, 0.026f, INK, 1f, JPart.EYE, f.eyeY, seg)
                if (seg >= 10) { m.ellipsoid(x - 0.018f, f.eyeY + 0.024f, z + 0.012f, 0.017f, 0.018f, 0.006f, WHITE, 2f, JPart.EYE, f.eyeY, 8); m.ellipsoid(x + 0.020f, f.eyeY - 0.022f, z + 0.010f, 0.008f, 0.008f, 0.004f, WHITE, 2f, JPart.EYE, f.eyeY, 6) } }
            val z = s.front(0f, 0.055f)
            m.ellipsoid(0f, 0.050f, z + 0.012f, 0.036f, 0.050f, 0.045f, rgb(0xFF9A1E), 0.75f, seg = seg)
        } else {
            eye(m, s, -f.eyeX, f.eyeY, f.eyeR, seg); eye(m, s, f.eyeX, f.eyeY, f.eyeR, seg)
        }
        when (kind) {
            JKind.DUCK -> {
                val z = s.front(0f, 0.075f)
                m.ellipsoid(0f, 0.052f, z + 0.012f, 0.088f, 0.026f, 0.080f, rgb(0xF0700A), 0.6f, JPart.BEAK, 0.06f, seg)
                m.ellipsoid(0f, 0.082f, z + 0.018f, 0.112f, 0.036f, 0.100f, rgb(0xFF9414), 0.6f, seg = seg + 2)
            }
            JKind.PIG -> for (x in floatArrayOf(-0.040f, 0.040f)) { val z = s.front(x, 0.048f); m.ellipsoid(x, 0.048f, z - 0.004f, 0.017f, 0.026f, 0.012f, rgb(0xB02460), 0.9f, seg = 8) }
            JKind.LION -> { val z = s.front(0f, 0.075f); m.ellipsoid(0f, 0.078f, z + 0.004f, 0.038f, 0.026f, 0.024f, rgb(0x6A2410), 1f, seg = seg) }
            JKind.BEAR -> { val z = s.front(0f, 0.070f); m.ellipsoid(0f, 0.074f, z + 0.004f, 0.036f, 0.026f, 0.024f, INK, 1f, seg = seg) }
        }
        if (f.mouthW > 0f) mouth(m, s, f.mouthY, f.mouthW, if (seg >= 12) 12 else 8)
        return m.build()
    }

    /** L'étoile arc-en-ciel : cinq branches dodues dont la couleur fait le tour. */
    fun star(step: Float): JMesh {
        val s = JSculpt(); val white = floatArrayOf(1f, 1f, 1f)
        s.blob(0f, 0f, 0f, 0.22f, 0.22f, 0.15f, white, k = 0.10f)
        for (i in 0 until 5) {
            val a = (0.25f + i / 5f) * 2f * PI.toFloat()
            s.blob(cos(a) * 0.215f, sin(a) * 0.215f, 0f, 0.225f, 0.105f, 0.095f, white, rot = a, k = 0.10f)
        }
        val m = JMeshBuilder(); s.skin(m, step)
        for (q in 0 until m.nv) {
            val o = q * JV; val x = m.v[o]; val y = m.v[o + 1]
            val hue = (kotlin.math.atan2(y, x) / (2f * PI.toFloat()) + 1.25f) % 1f; val r = min(1f, sqrt(x * x + y * y) / 0.16f)
            for (i in 0..2) { val h = abs(((hue + (1f - i / 3f)) % 1f) * 6f - 3f) - 1f; m.v[o + 6 + i] = 1f + ((0.10f + 0.90f * h.coerceIn(0f, 1f)) - 1f) * r }
        }
        return m.build()
    }

    /** L'œuf du poulailler : porcelaine crème, taches pastel. */
    fun egg(step: Float): JMesh {
        val s = JSculpt()
        s.blob(0f, -0.06f, 0f, 0.275f, 0.285f, 0.275f, rgb(0xFFF4E2), k = 0.12f); s.blob(0f, 0.12f, 0f, 0.215f, 0.255f, 0.215f, rgb(0xFFF4E2), k = 0.12f)
        val dots = arrayOf(floatArrayOf(-0.13f, 0.10f, 0.055f), floatArrayOf(0.12f, 0.19f, 0.045f), floatArrayOf(0.05f, -0.03f, 0.060f), floatArrayOf(-0.16f, -0.13f, 0.050f), floatArrayOf(0.18f, -0.16f, 0.055f), floatArrayOf(-0.02f, -0.24f, 0.045f), floatArrayOf(-0.03f, 0.29f, 0.04f))
        val cs = arrayOf(rgb(0xFF9FC4), rgb(0x8FD8FF), rgb(0xFFD35C), rgb(0xA8E88A), rgb(0xC7A6FF), rgb(0xFF9FC4), rgb(0x8FD8FF))
        dots.forEachIndexed { i, d -> s.paint(d[0], d[1], s.front(d[0], d[1]), d[2] * 0.8f, 0.02f, cs[i]) }
        val m = JMeshBuilder(); s.skin(m, step, jelly = 0.25f); return m.build()
    }

    /** Goutte de miel : le but des niveaux de la ruche. */
    fun drop(step: Float): JMesh {
        val s = JSculpt(); val c = rgb(0xFF9A0E); val hi = rgb(0xFFC23A)
        s.blob(0f, -0.13f, 0f, 0.290f, 0.275f, 0.250f, c, k = 0.10f); s.blob(0f, 0.10f, 0f, 0.170f, 0.200f, 0.150f, c, k = 0.14f); s.blob(0.015f, 0.300f, 0f, 0.060f, 0.110f, 0.060f, hi, k = 0.12f)
        val m = JMeshBuilder(); s.skin(m, step, jelly = 1f); return m.build()
    }

    /** Pavé très arrondi : glaçon, galets du chemin. */
    fun block(hx: Float, hy: Float, hz: Float, e: Float, c: FloatArray?, seg: Int, jelly: Float = 1f): JMesh {
        val m = JMeshBuilder(); val rings = seg / 2
        fun sp(v: Float, p: Float) = if (v < 0) -abs(v).pow(p) else v.pow(p)
        for (i in 0..rings) for (j in 0..seg) {
            val a = -PI.toFloat() / 2f + PI.toFloat() * i / rings; val b = 2f * PI.toFloat() * j / seg
            val ca = cos(a); val sa = sin(a); val cb = cos(b); val sb = sin(b)
            val x = sp(ca, e) * sp(cb, e); val y = sp(ca, e) * sp(sb, e); val z = sp(sa, e)
            var nx = sp(ca, 2f - e) * sp(cb, 2f - e) / hx; var ny = sp(ca, 2f - e) * sp(sb, 2f - e) / hy; var nz = sp(sa, 2f - e) / hz
            val l = max(sqrt(nx * nx + ny * ny + nz * nz), 1e-5f); nx /= l; ny /= l; nz /= l
            // (la couleur porte la position : le shader du glaçon y dessine ses fêlures)
            m.vert(x * hx, y * hy, z * hz, nx, ny, nz, c ?: floatArrayOf(x * 0.5f + 0.5f, y * 0.5f + 0.5f, 0f), jelly, 0.55f, 1f)
        }
        for (i in 0 until rings) for (j in 0 until seg) { val a = i * (seg + 1) + j; val b = a + seg + 1; m.tri(a, a + 1, b); m.tri(a + 1, b + 1, b) }
        return m.build()
    }

    fun ring(radius: Float, tube: Float, seg: Int, c: FloatArray): JMesh {
        val m = JMeshBuilder(); val k = 8
        for (i in 0..seg) for (j in 0..k) {
            val a = 2f * PI.toFloat() * i / seg; val b = 2f * PI.toFloat() * j / k
            val r = radius + tube * cos(b)
            m.vert(r * cos(a), tube * sin(b), r * sin(a), cos(b) * cos(a), sin(b), cos(b) * sin(a), c, 0f, 0.3f, 1f, 0f, i.toFloat() / seg)
        }
        for (i in 0 until seg) for (j in 0 until k) { val a = i * (k + 1) + j; val b = a + k + 1; m.tri(a, a + 1, b); m.tri(a + 1, b + 1, b) }
        return m.build()
    }

    /** Ballon de baudruche et son nœud. */
    fun balloon(seg: Int): JMesh {
        val m = JMeshBuilder(); val c = WHITE
        m.ellipsoid(0f, 0.045f, 0f, 0.335f, 0.375f, 0.335f, c, 0.25f, seg = seg, thick = 0.25f)
        m.ellipsoid(0f, -0.345f, 0f, 0.050f, 0.034f, 0.050f, c, 0.3f, seg = 8)
        return m.build()
    }

    /** Panier d'osier vu de face, ouvert en haut. */
    fun basket(seg: Int): JMesh {
        val m = JMeshBuilder(); val a0 = rgb(0xE9A75A); val a1 = rgb(0xB9702E); val rows = 7
        for (j in 0..rows) for (i in 0..seg) {
            val v = j.toFloat() / rows; val a = 2f * PI.toFloat() * i / seg
            val r = 0.30f + 0.15f * sin(v * 1.5f); val weave = 0.012f * (if ((i / 2 + j) % 2 == 0) 1f else -1f)
            m.vert((r + weave) * cos(a), -0.22f + v * 0.34f, (r + weave) * sin(a) * 0.75f, cos(a), 0.15f, sin(a), if ((i / 2 + j) % 2 == 0) a0 else a1, 0f, 0.5f, 0.75f + 0.25f * v)
        }
        for (j in 0 until rows) for (i in 0 until seg) { val a = j * (seg + 1) + i; val b = a + seg + 1; m.tri(a, b, a + 1); m.tri(a + 1, b, b + 1) }
        // la paille
        m.ellipsoid(0f, 0.075f, 0f, 0.425f, 0.085f, 0.32f, rgb(0xFFDF7A), 0.8f, seg = 18)
        val base = m.nv; val k = 6
        for (i in 0..seg) for (j in 0..k) {
            val a = 2f * PI.toFloat() * i / seg; val b = 2f * PI.toFloat() * j / k; val r = 0.45f + 0.035f * cos(b)
            m.vert(r * cos(a), 0.12f + 0.035f * sin(b), r * sin(a) * 0.75f, cos(b) * cos(a), sin(b), cos(b) * sin(a), if (i / 2 % 2 == 0) a0 else a1, 0f, 0.5f, 1f)
        }
        for (i in 0 until seg) for (j in 0 until k) { val a = base + i * (k + 1) + j; val b = a + k + 1; m.tri(a, a + 1, b); m.tri(a + 1, b + 1, b) }
        return m.build()
    }
}
