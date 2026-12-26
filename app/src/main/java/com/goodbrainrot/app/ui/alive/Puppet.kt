package com.goodbrainrot.app.ui.alive

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * La créature de papier : la silhouette en triangles, son squelette, le poids de chaque os sur chaque sommet, et sa
 * déformation. Repère de la marionnette : points de la feuille, x vers la droite, y vers le haut, z vers celui qui
 * regarde, l'origine au milieu de ses pieds.
 */
internal class Puppet(val cut: Cutout, val mesh: PaperMesh, val bones: Skeleton) {
    /** L'origine de la marionnette, en points de la feuille (y vers le bas). */
    val ox: Float; val oy: Float
    val height = bones.height; val width = bones.width
    val legs = bones.legs; val free = bones.limbs.filter { it.role != Role.LEG && it.role != Role.SPINE }
    private val nb = bones.bones.size

    // ---- repos : position, bombé et sa pente
    private val rx = FloatArray(mesh.n); private val ry = FloatArray(mesh.n); private val puff = FloatArray(mesh.n); private val gx = FloatArray(mesh.n); private val gy = FloatArray(mesh.n)
    private val wi = IntArray(mesh.n * 4); private val ww = FloatArray(mesh.n * 4)

    // ---- la pose, à remplir à chaque image
    /** Par os : angle dans le plan du papier, pli hors du plan (positif : le bout vient vers nous), étirement. */
    val turn = FloatArray(nb); val fold = FloatArray(nb); val reach = FloatArray(nb) { 1f }
    /** Largeur et hauteur du corps (respiration, élan), et bombé du papier en points. */
    var wide = 1f; var tall = 1f; var plump = 5f
    /** Du dessin à plat à la créature debout : 0 collée à la feuille, 1 debout (voir [curl]). */
    var rise = 1f
    /** Ce que le corps penche d'un côté (radians), autour de ses pieds. */
    var lean = 0f

    private val m = FloatArray(nb * 12)       // matrices 3 x 4, par rangées
    private val cy = FloatArray(65); private val cz = FloatArray(65); private val cs = FloatArray(65); private val cc = FloatArray(65)
    /** Points et normales des sommets, recto (le verso est de l'autre côté de l'épaisseur). */
    val pos = FloatArray(mesh.n * 3); val nrm = FloatArray(mesh.n * 3)
    var lowest = 0f; private set

    init {
        // les pieds : le milieu de ce qui touche le sol
        var a = 0f; var b = 0f
        if (legs.isNotEmpty()) for (l in legs) { a += l.tipX; b++ } else for (i in 0 until mesh.n) if (-mesh.y[i] < bones.bottom + 0.06f * height) { a += mesh.x[i]; b++ }
        ox = if (b > 0f) a / b else bones.coreX; oy = -bones.bottom
        for (i in 0 until mesh.n) {
            val x = mesh.x[i]; val y = mesh.y[i]; rx[i] = x - ox; ry[i] = oy - y
            val f = max(0f, cut.at(x, y)); puff[i] = 1f - exp(-f / 26f); val e = 4f; val k = exp(-f / 26f) / 26f
            gx[i] = (cut.at(x + e, y) - cut.at(x - e, y)) / (2 * e) * k; gy[i] = -(cut.at(x, y + e) - cut.at(x, y - e)) / (2 * e) * k
        }
        weigh()
    }

    /** Chaque sommet suit l'os de sa case ; puis les poids se répandent de voisin en voisin, et rien ne se casse aux jointures. */
    private fun weigh() {
        val n = mesh.n; var a = FloatArray(n * nb); var b = FloatArray(n * nb)
        for (i in 0 until n) {
            var c = cut.cell(mesh.x[i], mesh.y[i])
            if (cut.field[c] <= 0f) { var best = c; for (dy in -2..2) for (dx in -2..2) { val q = c + dx + dy * cut.w; if (q in cut.field.indices && cut.field[q] > cut.field[best]) best = q }; c = best }
            val o = bones.owner[c]; val t = bones.along[c]
            if (o == 0 || t < 0f) a[i * nb + o] = 1f
            else {
                val l = bones.limbs[bones.bones[o].limb]; val first = l.bone; val u = t - 0.5f; val k = kotlin.math.floor(u).toInt(); val f = u - k
                val p = if (k < 0) bones.bones[first].parent else first + min(k, l.count - 1); val q = first + min(k + 1, l.count - 1)
                a[i * nb + p] += 1f - f; a[i * nb + q] += f
            }
        }
        repeat(9) {
            for (i in 0 until n) { val s = mesh.first[i]; val e = mesh.first[i + 1]; val k = 0.55f / max(1, e - s)
                for (j in 0 until nb) b[i * nb + j] = a[i * nb + j] * 0.45f
                for (q in s until e) { val v = mesh.next[q] * nb; for (j in 0 until nb) b[i * nb + j] += a[v + j] * k } }
            val t = a; a = b; b = t
        }
        for (i in 0 until n) {
            var sum = 0f
            for (s in 0..3) { var best = 0; var top = -1f; for (j in 0 until nb) if (a[i * nb + j] > top) { top = a[i * nb + j]; best = j }; wi[i * 4 + s] = best; ww[i * 4 + s] = max(0f, top); sum += max(0f, top); a[i * nb + best] = -1f }
            for (s in 0..3) ww[i * 4 + s] /= sum
        }
    }

    /** Le sommet le plus proche d'un point de la feuille : ce qu'on y pose (un œil) bouge avec lui. */
    fun nearest(x: Float, y: Float): Int { var b = 0; var d = 1e12f; for (i in 0 until mesh.n) { val e = (mesh.x[i] - x) * (mesh.x[i] - x) + (mesh.y[i] - y) * (mesh.y[i] - y); if (e < d) { d = e; b = i } }; return b }

    /** Calcule les os, puis les sommets. */
    fun deform() {
        chain(); curl()
        lowest = 1e9f
        val q = tmp
        for (i in 0 until mesh.n) {
            place(rx[i], ry[i], puff[i] * plump, i, q)
            val o = i * 3; pos[o] = q[0]; pos[o + 1] = q[1]; pos[o + 2] = q[2]; if (q[1] < lowest) lowest = q[1]
            normal(-gx[i] * plump, -gy[i] * plump, i, q); nrm[o] = q[0]; nrm[o + 1] = q[1]; nrm[o + 2] = q[2]
        }
    }
    private val tmp = FloatArray(4)

    /** Un point du papier au repos ([x], [y] marionnette, [z] au-dessus du papier), porté comme le sommet [i]. */
    fun place(x: Float, y: Float, z: Float, i: Int, out: FloatArray) {
        var a = 0f; var b = 0f; var c = 0f
        for (s in 0..3) { val w = ww[i * 4 + s]; if (w == 0f) continue; val o = wi[i * 4 + s] * 12
            a += w * (m[o] * x + m[o + 1] * y + m[o + 2] * z + m[o + 3]); b += w * (m[o + 4] * x + m[o + 5] * y + m[o + 6] * z + m[o + 7]); c += w * (m[o + 8] * x + m[o + 9] * y + m[o + 10] * z + m[o + 11]) }
        if (rise < 1f) { val k = roll(b); val f = hf; val y0 = cy[k] + (cy[k + 1] - cy[k]) * f; val z0 = cz[k] + (cz[k + 1] - cz[k]) * f; val s = cs[k] + (cs[k + 1] - cs[k]) * f; val d = cc[k] + (cc[k + 1] - cc[k]) * f
            // (sous les pieds ou au-dessus de la tête, le papier continue tout droit)
            b = y0 + over * s + c * d; c = z0 - over * d + c * s }
        out[0] = a; out[1] = b; out[2] = c
    }
    fun normal(nx: Float, ny: Float, i: Int, out: FloatArray) {
        var a = 0f; var b = 0f; var c = 0f; var h = 0f
        for (s in 0..3) { val w = ww[i * 4 + s]; if (w == 0f) continue; val o = wi[i * 4 + s] * 12
            a += w * (m[o] * nx + m[o + 1] * ny + m[o + 2]); b += w * (m[o + 4] * nx + m[o + 5] * ny + m[o + 6]); c += w * (m[o + 8] * nx + m[o + 9] * ny + m[o + 10])
            if (rise < 1f) h += w * (m[o + 4] * rx[i] + m[o + 5] * ry[i] + m[o + 7]) }
        if (rise < 1f) { val k = roll(h); val s = cs[k] + (cs[k + 1] - cs[k]) * hf; val d = cc[k] + (cc[k + 1] - cc[k]) * hf; val v = b; b = v * s + c * d; c = c * s - v * d }
        val l = 1f / max(1e-5f, sqrt(a * a + b * b + c * c)); out[0] = a * l; out[1] = b * l; out[2] = c * l
    }
    private var hf = 0f; private var over = 0f
    private fun roll(h: Float): Int { val t = h / height * 64f; over = if (t < 0f) h else if (t > 64f) h - height else 0f; val c = t.coerceIn(0f, 63.999f); val k = c.toInt(); hf = c - k; return k }

    /**
     * La feuille qui se décolle : la tête d'abord, comme un autocollant qu'on soulève, les pieds en dernier. À chaque
     * hauteur, l'angle du papier avec la table ; sa ligne se recalcule d'un bout à l'autre, le papier ne s'étire donc pas.
     */
    private fun curl() {
        if (rise >= 1f) return
        val ds = height / 64f; var y = 0f; var z = 0f
        for (k in 0..64) {
            val t = k / 64f; val p = ((rise * 1.75f - (1f - t)) / 0.75f).coerceIn(0f, 1f); val e = p * p * (3f - 2f * p)
            // (la tête se courbe un peu trop, puis se redresse)
            val a = 1.5708f * e + 0.75f * sin(3.1416f * p) * t * (1f - rise)
            cs[k] = sin(a); cc[k] = cos(a); cy[k] = y; cz[k] = z; y += ds * cs[k]; z -= ds * cc[k]
        }
    }

    private fun chain() {
        val r = m
        // le corps : largeur, hauteur, et ce qu'il penche
        val c = cos(lean); val s = sin(lean); for (i in 0 until 12) r[i] = 0f
        r[0] = c * wide; r[1] = -s * tall; r[4] = s * wide; r[5] = c * tall; r[10] = 1f
        for (b in 1 until nb) {
            val e = bones.bones[b]; val o = b * 12; val p = e.parent * 12
            val a = turn[b]; val f = fold[b]; val ca = cos(a); val sa = sin(a); val cf = cos(f); val sf = sin(f); val g = reach[b]; val dx = e.dx; val dy = e.dy
            // étirement le long de l'os, pli autour de l'axe en travers, puis rotation dans le plan
            val k = g * cf - 1f; val l00 = 1f + k * dx * dx; val l01 = k * dx * dy; val l11 = 1f + k * dy * dy
            val z0 = -sf * dx; val z1 = -sf * dy; val b0 = sf * g * dx; val b1 = sf * g * dy
            val q00 = ca * l00 - sa * l01; val q01 = ca * l01 - sa * l11; val q02 = ca * z0 - sa * z1
            val q10 = sa * l00 + ca * l01; val q11 = sa * l01 + ca * l11; val q12 = sa * z0 + ca * z1
            val x = e.x - ox; val y = e.y + oy; val tx = x - q00 * x - q01 * y; val ty = y - q10 * x - q11 * y; val tz = -b0 * x - b1 * y
            for (i in 0..2) { val u = r[p + i * 4]; val v = r[p + i * 4 + 1]; val w = r[p + i * 4 + 2]
                r[o + i * 4] = u * q00 + v * q10 + w * b0; r[o + i * 4 + 1] = u * q01 + v * q11 + w * b1; r[o + i * 4 + 2] = u * q02 + v * q12 + w * cf; r[o + i * 4 + 3] = u * tx + v * ty + w * tz + r[p + i * 4 + 3] }
        }
    }

    /** Le bout d'un membre dans la pose calculée. */
    fun tip(l: Limb, out: FloatArray) {
        val o = (l.bone + l.count - 1) * 12; val x = l.tipX - ox; val y = l.tipY + oy
        out[0] = m[o] * x + m[o + 1] * y + m[o + 3]; out[1] = m[o + 4] * x + m[o + 5] * y + m[o + 7]; out[2] = m[o + 8] * x + m[o + 9] * y + m[o + 11]
    }
    fun rest() { turn.fill(0f); fold.fill(0f); reach.fill(1f); wide = 1f; tall = 1f; lean = 0f }

    companion object {
        /** Tout le travail d'un coup, à faire hors du fil de l'écran. Null : rien à découper. */
        fun of(px: IntArray, w: Int, h: Int, tap: FloatArray? = null): Puppet? {
            val c = Cutter.cut(Scan.of(px, w, h), tap) ?: return null
            val m = PaperMesh.of(c); return if (m.tri.isEmpty()) null else Puppet(c, m, Skeleton.of(c))
        }
    }
}
