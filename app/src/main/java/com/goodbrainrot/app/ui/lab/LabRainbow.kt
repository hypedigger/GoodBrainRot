package com.goodbrainrot.app.ui.lab

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Ce que la lumière traverse, vu de dessus : un prisme (triangle) ou un verre d'eau (rond). Calcul pur, dans le plan (x, z). */
internal class Optic(val round: Boolean) {
    var x = 0f; var z = 0f; var turn = 0f
    /** Sommets du prisme une fois tourné : x, z, x, z... */
    val pts = FloatArray(6)
    fun place() { if (!round) for (k in 0..2) { val a = CORNERS[k * 2]; val b = CORNERS[k * 2 + 1]; pts[k * 2] = x + a * cs(turn) + b * sn(turn); pts[k * 2 + 1] = z - a * sn(turn) + b * cs(turn) } }
    /**
     * Indice pour la couleur [t] (0 rouge, 1 violet) : le violet est toujours plus dévié que le rouge. Les écarts entre couleurs sont
     * plus grands que ceux du verre et de l'eau (l'arc-en-ciel doit se voir sur un petit écran), dans le même ordre et dans le bon sens.
     */
    fun index(t: Float) = if (round) 1.305f + 0.085f * t else 1.60f + 0.20f * t
    companion object { /** Côté du triangle. */ const val SIDE = 1.02f; const val R = 0.44f; private const val H = SIDE * 0.8660254f
        val CORNERS = floatArrayOf(0f, -H * 2 / 3, SIDE / 2, H / 3, -SIDE / 2, H / 3) }
}

/** Le trajet d'un rayon : les points où il change de direction, et ce qu'il en reste. */
internal class Path(max: Int = 9) { val x = FloatArray(max); val z = FloatArray(max); var n = 0; var power = 1f; var dx = 0f; var dz = 0f; /** Est-il passé par l'objet ? */ var through = false
    fun add(a: Float, b: Float) { if (n < x.size) { x[n] = a; z[n] = b; n++ } } }

internal object Light {
    private const val EPS = 1e-4f
    private var hit = 0f; private var nx = 0f; private var nz = 0f
    /** Premier bord touché depuis (px, pz) : distance dans [hit], normale vers l'extérieur dans [nx], [nz]. */
    private fun meet(o: Optic, px: Float, pz: Float, dx: Float, dz: Float): Boolean {
        hit = 1e9f; if (o.round) { val a = px - o.x; val b = pz - o.z; val h = a * dx + b * dz; val c = a * a + b * b - Optic.R * Optic.R; val d = h * h - c; if (d <= 0f) return false; val s = sqrt(d); hit = if (-h - s > EPS) -h - s else if (-h + s > EPS) -h + s else return false; nx = (a + dx * hit) / Optic.R; nz = (b + dz * hit) / Optic.R; return true }
        for (k in 0..2) { val ax = o.pts[k * 2]; val az = o.pts[k * 2 + 1]; val l = (k + 1) % 3; val ex = o.pts[l * 2] - ax; val ez = o.pts[l * 2 + 1] - az; val den = dx * ez - dz * ex; if (abs(den) < 1e-7f) continue; val t = ((ax - px) * ez - (az - pz) * ex) / den; val u = ((ax - px) * dz - (az - pz) * dx) / den
            if (t > EPS && t < hit && u in 0f..1f) { hit = t; val q = 1f / sqrt(ex * ex + ez * ez); nx = ez * q; nz = -ex * q; val m = (o.pts[0] + o.pts[2] + o.pts[4]) / 3; val w = (o.pts[1] + o.pts[3] + o.pts[5]) / 3; if ((ax - m) * nx + (az - w) * nz < 0f) { nx = -nx; nz = -nz } } }
        return hit < 1e8f
    }
    /** Suit un rayon de couleur [t] parti de (x, z) vers (dx, dz), jusqu'au cercle de rayon [far] autour de (cx, cz). [bounce] : le reflet blanc sur la première face. */
    fun trace(o: Optic, t: Float, x: Float, z: Float, dx0: Float, dz0: Float, cx: Float, cz: Float, far: Float, p: Path, bounce: Boolean = false) {
        var px = x; var pz = z; var dx = dx0; var dz = dz0; var inside = false; val n = o.index(t); p.n = 0; p.power = 1f; p.through = false; p.add(px, pz)
        for (k in 0..5) {
            if (!meet(o, px, pz, dx, dz)) break; px += dx * hit; pz += dz * hit; p.add(px, pz); val sx = if (inside) -nx else nx; val sz = if (inside) -nz else nz; val c1 = -(dx * sx + dz * sz); val e = if (inside) n else 1f / n; val s2 = e * e * (1f - c1 * c1)
            if (s2 >= 1f) { dx += 2 * c1 * sx; dz += 2 * c1 * sz; continue }   // reflet total : la lumière reste dans le verre
            val c2 = sqrt(1f - s2); val a = if (inside) n else 1f; val b = if (inside) 1f else n; val r1 = (a * c1 - b * c2) / (a * c1 + b * c2); val r2 = (b * c1 - a * c2) / (b * c1 + a * c2); val back = (r1 * r1 + r2 * r2) / 2
            if (bounce) { p.power = back; dx += 2 * c1 * sx; dz += 2 * c1 * sz; p.through = true; break }
            p.power *= 1f - back; dx = e * dx + (e * c1 - c2) * sx; dz = e * dz + (e * c1 - c2) * sz; val l = 1f / sqrt(dx * dx + dz * dz); dx *= l; dz *= l; inside = !inside; p.through = true
        }
        if (inside) p.power = 0f
        val a = px - cx; val b = pz - cz; val h = a * dx + b * dz; val d = h * h - (a * a + b * b - far * far); val s = -h + sqrt(max(0f, d)); p.dx = dx; p.dz = dz; p.add(px + dx * s, pz + dz * s)
    }

    /** Une couleur de l'arc-en-ciel, du rouge (0) au violet (1). */
    fun hue(t: Float, o: FloatArray) { o[0] = 1f - ss(0.24f, 0.47f, t) + 0.52f * ss(0.80f, 0.95f, t); o[1] = ss(0.05f, 0.30f, t) * (1f - ss(0.50f, 0.72f, t)); o[2] = ss(0.44f, 0.64f, t) * (1f - 0.18f * ss(0.85f, 1f, t)) }
    /** Ce que donnent des lampes de couleur l'une sur l'autre (rouge 1, vert 2, bleu 4) : elles s'ajoutent, jusqu'au blanc. */
    fun mix(mask: Int): Int = (if (mask and 1 != 0) 0xFF0000 else 0) or (if (mask and 2 != 0) 0x00FF00 else 0) or (if (mask and 4 != 0) 0x0000FF else 0)
}

/** Tout ce que fait le faisceau blanc à travers l'objet : une bande par couleur, à jeter ensuite sur la table et sur l'écran. */
internal class Fan(val colours: Int, val rays: Int) {
    val paths = Array(colours) { Array(rays) { Path() } }; val tints = FloatArray(colours * 3); val mirror = Array(2) { Path() }
    /** Angle entre le rouge et le violet à la sortie (radians), et part de la lumière qui passe. */
    var spread = 0f; private set; var bright = 0f; private set
    init { val o = FloatArray(3); val sum = FloatArray(3); for (c in 0 until colours) { Light.hue(c / (colours - 1f), o); for (k in 0..2) { tints[c * 3 + k] = o[k]; sum[k] += o[k] } }; for (c in 0 until colours) for (k in 0..2) tints[c * 3 + k] /= sum[k] }
    fun trace(o: Optic, x: Float, z: Float, dx: Float, dz: Float, width: Float, cx: Float, cz: Float, far: Float) {
        o.place(); for (c in 0 until colours) for (r in 0 until rays) { val e = (r / (rays - 1f) - 0.5f) * width; Light.trace(o, c / (colours - 1f), x - dz * e, z + dx * e, dx, dz, cx, cz, far, paths[c][r]) }
        for (r in 0..1) { val e = (r - 0.5f) * width; Light.trace(o, 0.5f, x - dz * e, z + dx * e, dx, dz, cx, cz, far, mirror[r], true); if (!mirror[r].through) mirror[r].power = 0f }
        val m = rays / 2; val a = paths[0][m]; val b = paths[colours - 1][m]; bright = 0f; for (p in paths) bright += p[m].power / colours; val d = atan2(a.dx * b.dz - a.dz * b.dx, a.dx * b.dx + a.dz * b.dz); spread = if (a.n == b.n && a.power > 0f && b.power > 0f) abs(d) else 0f
    }
}

/** Trois lampes de couleur sur l'écran : leurs ronds, en (angle, hauteur). Dit ce qui se recouvre. */
internal object Spots {
    /** Vrai si les ronds du masque ont un morceau commun : on cherche un point qui est dans tous. */
    fun meet(x: FloatArray, y: FloatArray, r: Float, mask: Int, deep: Float = 0.86f): Boolean {
        var px = 0f; var py = 0f; var n = 0; for (k in 0..2) if (mask shr k and 1 == 1) { px += x[k]; py += y[k]; n++ }; if (n == 0) return false; px /= n; py /= n
        for (i in 0 until 40) { var worst = -1; var d = r * deep; for (k in 0..2) if (mask shr k and 1 == 1) { val q = sqrt((px - x[k]) * (px - x[k]) + (py - y[k]) * (py - y[k])); if (q > d) { d = q; worst = k } }; if (worst < 0) return true; val m = min(1f, (d - r * (deep - 0.02f)) / d); px += (x[worst] - px) * m; py += (y[worst] - py) * m }; return false
    }
}
