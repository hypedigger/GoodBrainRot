package com.goodbrainrot.app.ui.boat

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// Turbo Bateau — les bateaux des trois adversaires, chacun reconnaissable de loin à sa silhouette :
//   0 « hydroglisseur » : coque plate vert d'eau, grande hélice en cage à l'arrière ; léger, il glisse tout le temps ;
//   1 « remorqueur » : trapu, bleu nuit, haute cheminée et pneus tout autour ; lourd, il pousse ;
//   2 « canot de bois » : long, bas, acajou verni mat et crème ; très rapide en ligne droite, moins adroit.
// Proue vers +Z, origine à la flottaison, aucun visage (règle du projet). Matières mates.
// ===========================================================================
internal object BoatFleet {
    const val COUNT = 3
    private const val TAU = (2.0 * PI).toFloat()

    /** Forme d'une coque : longueur, demi-largeur, part de largeur gardée à la poupe, finesse de la proue, hauteurs. */
    private class Hull(val z0: Float, val len: Float, val half: Float, val stern: Float, val bow: Float, val sheer0: Float, val rise: Float, val keel0: Float, val round: Float) {
        fun beam(s: Float): Float {
            val a = 0.40f
            return if (s < a) half * (stern + (1f - stern) * smooth(0f, a, s)) else half * (1f - ((s - a) / (1f - a)).pow(bow))
        }
        fun sheer(s: Float) = sheer0 + rise * s * s
        fun keel(s: Float) = keel0 * (1f - smooth(0.55f, 1f, s))
        fun z(s: Float) = z0 + len * s
        fun x(s: Float, e: Float) = beam(s) * sin(min(e * 1.35f, 1f) * PI.toFloat() / 2f).pow(round)
        fun y(s: Float, e: Float) = keel(s) + (sheer(s) - keel(s)) * e
    }

    private fun smooth(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3f - 2f * t) }

    private fun hv(b: BoatMeshBuilder, h: Hull, s: Float, e: Float, side: Float, r: Float, g: Float, bl: Float) {
        val d = 0.01f
        val s0 = max(s - d, 0f); val s1 = min(s + d, 0.999f); val e0 = max(e - d, 0f); val e1 = min(e + d, 1f)
        val ax = (h.x(s1, e) - h.x(s0, e)) * side; val ay = h.y(s1, e) - h.y(s0, e); val az = h.z(s1) - h.z(s0)
        val bx = (h.x(s, e1) - h.x(s, e0)) * side; val by = h.y(s, e1) - h.y(s, e0)
        var nx = -az * by; var ny = az * bx; var nz = ax * by - ay * bx
        if (nx * side < 0f) { nx = -nx; ny = -ny; nz = -nz }
        val l = max(sqrt(nx * nx + ny * ny + nz * nz), 1e-9f)
        b.v(h.x(s, e) * side, h.y(s, e), h.z(s), nx / l, ny / l, nz / l, r, g, bl)
    }

    /** Coque complète. [bands] : e0, e1, r, v, b (de la quille au plat-bord) ; [deck], [deck2] : lattes du pont ; [rail] : liston. */
    private fun hull(b: BoatMeshBuilder, h: Hull, bands: FloatArray, deck: FloatArray, deck2: FloatArray, rail: FloatArray, drop: Float) {
        val ns = 24
        for (side in -1..1 step 2) for (k in 0 until bands.size / 5) {
            val e0 = bands[k * 5]; val e1 = bands[k * 5 + 1]; val r = bands[k * 5 + 2]; val g = bands[k * 5 + 3]; val bl = bands[k * 5 + 4]
            val ne = max(2, ((e1 - e0) * 12f).toInt()); val sd = side.toFloat()
            for (i in 0 until ns) for (j in 0 until ne) {
                val sa = i.toFloat() / ns * 0.999f; val sb = (i + 1f) / ns * 0.999f
                val ea = e0 + (e1 - e0) * j / ne; val eb = e0 + (e1 - e0) * (j + 1) / ne
                hv(b, h, sa, ea, sd, r, g, bl); hv(b, h, sb, ea, sd, r, g, bl); hv(b, h, sb, eb, sd, r, g, bl)
                hv(b, h, sa, ea, sd, r, g, bl); hv(b, h, sb, eb, sd, r, g, bl); hv(b, h, sa, eb, sd, r, g, bl)
            }
            val nt = max(2, ((e1 - e0) * 10f).toInt())
            for (j in 0 until nt) {
                val ea = e0 + (e1 - e0) * j / nt; val eb = e0 + (e1 - e0) * (j + 1) / nt
                if (side > 0) b.quad(-h.x(0f, ea), h.y(0f, ea), h.z(0f), -h.x(0f, eb), h.y(0f, eb), h.z(0f), h.x(0f, eb), h.y(0f, eb), h.z(0f), h.x(0f, ea), h.y(0f, ea), h.z(0f), r * 0.94f, g * 0.94f, bl * 0.94f)
            }
        }
        for (i in 0 until ns) {
            val sa = i.toFloat() / ns * 0.999f; val sb = (i + 1f) / ns * 0.999f
            val ya = h.sheer(sa) - drop; val yb = h.sheer(sb) - drop
            val xa = h.beam(sa) * 0.92f; val xb = h.beam(sb) * 0.92f
            // lattes dans la longueur
            val n = 8
            for (q in 0 until n) {
                val u0 = -1f + 2f * q / n; val u1 = -1f + 2f * (q + 1) / n; val c = if (q % 2 == 0) deck else deck2
                b.quad(xa * u0, ya, h.z(sa), xb * u0, yb, h.z(sb), xb * u1, yb, h.z(sb), xa * u1, ya, h.z(sa), c[0], c[1], c[2])
            }
            for (side in -1..1 step 2) {
                val sd = side.toFloat(); val t = 0.035f
                b.quad(sd * h.beam(sa), h.sheer(sa) + t, h.z(sa), sd * h.beam(sb), h.sheer(sb) + t, h.z(sb), sd * xb, h.sheer(sb) + t, h.z(sb), sd * xa, h.sheer(sa) + t, h.z(sa), rail[0], rail[1], rail[2])
                b.quad(sd * xa, h.sheer(sa) + t, h.z(sa), sd * xb, h.sheer(sb) + t, h.z(sb), sd * xb, yb, h.z(sb), sd * xa, ya, h.z(sa), rail[0] * 0.8f, rail[1] * 0.8f, rail[2] * 0.8f)
                b.quad(sd * h.beam(sa) * 1.02f, h.sheer(sa) - 0.07f, h.z(sa), sd * h.beam(sb) * 1.02f, h.sheer(sb) - 0.07f, h.z(sb), sd * h.beam(sb), h.sheer(sb) + t, h.z(sb), sd * h.beam(sa), h.sheer(sa) + t, h.z(sa), rail[0] * 0.92f, rail[1] * 0.92f, rail[2] * 0.92f)
            }
        }
    }

    /** Anneau d'axe Z (cage d'hélice) ou d'axe X (pneu), de rayon [big] et d'épaisseur [small]. */
    private fun torus(b: BoatMeshBuilder, cx: Float, cy: Float, cz: Float, big: Float, small: Float, axisX: Boolean, nu: Int, r: Float, g: Float, bl: Float) {
        val nv = 7
        fun p(u: Float, v: Float) {
            val cu = cos(u); val su = sin(u); val nr = cos(v); val na = sin(v)
            if (axisX) b.v(cx + na * small, cy + cu * (big + nr * small), cz + su * (big + nr * small), na, cu * nr, su * nr, r, g, bl)
            else b.v(cx + cu * (big + nr * small), cy + su * (big + nr * small), cz + na * small, cu * nr, su * nr, na, r, g, bl)
        }
        for (i in 0 until nu) for (j in 0 until nv) {
            val u0 = i * TAU / nu; val u1 = (i + 1) * TAU / nu; val v0 = j * TAU / nv; val v1 = (j + 1) * TAU / nv
            p(u0, v0); p(u1, v0); p(u1, v1); p(u0, v0); p(u1, v1); p(u0, v1)
        }
    }

    fun mesh(k: Int): FloatArray = when (k) { 0 -> glider(); 1 -> tug(); else -> runabout() }

    // ------------------------------------------------------------------ 0 : l'hydroglisseur
    /** Axe de l'hélice (tournée à part par le rendu). */
    const val FAN_Y = 1.42f
    const val FAN_Z = -1.12f
    const val FAN_R = 0.80f

    private fun glider(): FloatArray {
        val b = BoatMeshBuilder(12000)
        val h = Hull(-1.65f, 3.35f, 0.98f, 0.96f, 3.6f, 0.34f, 0.22f, -0.20f, 0.34f)
        val sea = floatArrayOf(0.10f, 0.50f, 0.48f); val sand = floatArrayOf(0.90f, 0.82f, 0.64f)
        hull(b, h, floatArrayOf(0f, 0.55f, 0.88f, 0.84f, 0.72f, 0.55f, 0.70f, 0.95f, 0.62f, 0.22f, 0.70f, 1f, sea[0], sea[1], sea[2]), floatArrayOf(0.20f, 0.44f, 0.43f), floatArrayOf(0.17f, 0.39f, 0.39f), sand, 0.10f)
        // siège haut sur son bâti, dossier rembourré, petit tableau de bord
        for (sx in -1..1 step 2) {
            b.cyl(sx * 0.34f, 0.26f, 0.62f, sx * 0.24f, 0.98f, 0.20f, 0.035f, 0.035f, 7, 0.86f, 0.84f, 0.78f, false)
            b.cyl(sx * 0.34f, 0.26f, -0.42f, sx * 0.24f, 0.98f, -0.02f, 0.035f, 0.035f, 7, 0.86f, 0.84f, 0.78f, false)
        }
        b.sbox(0f, 1.03f, 0.10f, 0.42f, 0.10f, 0.32f, 0.45f, 10, 0.90f, 0.55f, 0.20f)
        b.sbox(0f, 1.36f, -0.20f, 0.42f, 0.34f, 0.10f, 0.45f, 10, 0.90f, 0.55f, 0.20f, 0.45f, 2f, -2f, 0.95f, 0.90f, 0.78f)
        b.sbox(0f, 0.72f, 0.92f, 0.36f, 0.20f, 0.09f, 0.4f, 8, sea[0] * 0.8f, sea[1] * 0.8f, sea[2] * 0.8f)
        b.cyl(0.40f, 1.06f, 0.30f, 0.46f, 1.40f, 0.42f, 0.025f, 0.025f, 6, 0.25f, 0.27f, 0.30f)
        b.ball(0.46f, 1.43f, 0.42f, 0.06f, 0.06f, 0.06f, 8, 0.86f, 0.25f, 0.18f)
        // moteur
        b.sbox(0f, 0.86f, -0.78f, 0.24f, 0.44f, 0.24f, 0.45f, 10, 0.27f, 0.30f, 0.33f, 0.10f, 0.36f, -2f, 0.95f, 0.62f, 0.22f)
        b.cyl(0f, FAN_Y, -0.70f, 0f, FAN_Y, FAN_Z + 0.04f, 0.10f, 0.08f, 9, 0.30f, 0.32f, 0.35f)
        // cage : deux cerceaux, des rayons, des entretoises ; deux gouvernes derrière
        torus(b, 0f, FAN_Y, FAN_Z + 0.16f, 0.98f, 0.045f, false, 30, 0.94f, 0.90f, 0.80f)
        torus(b, 0f, FAN_Y, FAN_Z - 0.20f, 0.98f, 0.045f, false, 30, 0.94f, 0.90f, 0.80f)
        torus(b, 0f, FAN_Y, FAN_Z - 0.20f, 0.52f, 0.022f, false, 24, 0.86f, 0.82f, 0.72f)
        for (q in 0 until 12) {
            val a = q * TAU / 12f; val c = cos(a); val s = sin(a)
            b.cyl(c * 0.98f, FAN_Y + s * 0.98f, FAN_Z + 0.16f, c * 0.98f, FAN_Y + s * 0.98f, FAN_Z - 0.20f, 0.022f, 0.022f, 5, 0.94f, 0.90f, 0.80f, false)
            if (q % 2 == 0) b.cyl(c * 0.10f, FAN_Y + s * 0.10f, FAN_Z - 0.21f, c * 0.98f, FAN_Y + s * 0.98f, FAN_Z - 0.20f, 0.018f, 0.018f, 5, 0.86f, 0.82f, 0.72f, false)
        }
        for (sx in -1..1 step 2) {
            b.box(sx * 0.30f, FAN_Y, FAN_Z - 0.50f, 0.025f, 0.66f, 0.21f, sx * 0.04f, 0.95f, 0.62f, 0.22f)
            b.box(sx * 0.30f, FAN_Y + 0.36f, FAN_Z - 0.50f, 0.029f, 0.13f, 0.212f, sx * 0.04f, 0.94f, 0.90f, 0.80f)
        }
        return b.trimmed()
    }

    /** Hélice de l'hydroglisseur : trois pales vrillées, axe Z, au centre du repère. */
    fun fan(): FloatArray {
        val b = BoatMeshBuilder(700)
        b.ball(0f, 0f, 0f, 0.13f, 0.13f, 0.17f, 10, 0.88f, 0.30f, 0.20f)
        for (k in 0 until 3) {
            val a = k * TAU / 3f; val c = cos(a); val s = sin(a); val n = 7
            for (i in 0 until n) {
                val r0 = 0.10f + (FAN_R - 0.10f) * i / n; val r1 = 0.10f + (FAN_R - 0.10f) * (i + 1) / n
                val w0 = 0.15f * sin(PI.toFloat() * (0.18f + 0.74f * i / n)); val w1 = 0.15f * sin(PI.toFloat() * (0.18f + 0.74f * (i + 1f) / n))
                val t0 = 0.09f * (1f - 0.6f * i / n); val t1 = 0.09f * (1f - 0.6f * (i + 1f) / n)
                val tip = i >= n - 2; val cr = if (tip) 0.95f else 0.52f; val cg = if (tip) 0.62f else 0.36f; val cb = if (tip) 0.22f else 0.24f
                b.quad(c * r0 - s * w0, s * r0 + c * w0, t0, c * r1 - s * w1, s * r1 + c * w1, t1, c * r1 + s * w1, s * r1 - c * w1, -t1, c * r0 + s * w0, s * r0 - c * w0, -t0, cr, cg, cb)
            }
        }
        return b.trimmed()
    }

    // ------------------------------------------------------------------ 1 : le remorqueur
    private fun tug(): FloatArray {
        val b = BoatMeshBuilder(14000)
        val h = Hull(-1.60f, 3.25f, 1.04f, 0.80f, 2.9f, 0.58f, 0.36f, -0.36f, 0.55f)
        val navy = floatArrayOf(0.13f, 0.22f, 0.38f); val cream = floatArrayOf(0.93f, 0.88f, 0.76f)
        hull(b, h, floatArrayOf(0f, 0.46f, 0.55f, 0.20f, 0.17f, 0.46f, 0.54f, cream[0], cream[1], cream[2], 0.54f, 1f, navy[0], navy[1], navy[2]), floatArrayOf(0.62f, 0.45f, 0.31f), floatArrayOf(0.57f, 0.41f, 0.28f), cream, 0.16f)
        // cabine à deux étages : bas crème, passerelle vitrée, toit bleu
        b.sbox(0f, 0.92f, 0.30f, 0.60f, 0.40f, 0.66f, 0.30f, 14, cream[0], cream[1], cream[2])
        b.sbox(0f, 1.50f, 0.42f, 0.46f, 0.32f, 0.44f, 0.30f, 14, cream[0], cream[1], cream[2], -0.05f, 0.72f, -2f, 0.12f, 0.24f, 0.30f)
        b.sbox(0f, 1.86f, 0.42f, 0.58f, 0.075f, 0.58f, 0.40f, 12, navy[0] * 1.15f, navy[1] * 1.15f, navy[2] * 1.15f)
        for (sx in -1..1 step 2) for (k in 0 until 2) { // hublots cerclés de laiton
            val z = 0.06f + 0.44f * k
            torus(b, sx * 0.605f, 0.98f, z, 0.115f, 0.028f, true, 16, 0.78f, 0.58f, 0.26f)
            b.cyl(sx * 0.57f, 0.98f, z, sx * 0.612f, 0.98f, z, 0.105f, 0.105f, 12, 0.12f, 0.24f, 0.30f)
        }
        // cheminée penchée, bague rouge brique
        val sy = 1.05f; val sz = -0.42f
        b.cyl(0f, sy, sz, 0f, sy + 1.02f, sz - 0.12f, 0.24f, 0.21f, 16, navy[0], navy[1], navy[2], false)
        b.cyl(0f, sy + 0.50f, sz - 0.058f, 0f, sy + 0.78f, sz - 0.092f, 0.238f, 0.232f, 16, 0.78f, 0.27f, 0.20f, false)
        b.cyl(0f, sy + 1.00f, sz - 0.118f, 0f, sy + 1.10f, sz - 0.130f, 0.25f, 0.25f, 16, 0.16f, 0.17f, 0.20f)
        b.sbox(0f, 0.86f, -0.44f, 0.42f, 0.26f, 0.30f, 0.35f, 10, cream[0] * 0.95f, cream[1] * 0.95f, cream[2] * 0.95f)
        // bitte et rouleau de cordage à l'arrière
        b.cyl(0f, 0.42f, -1.12f, 0f, 0.80f, -1.12f, 0.085f, 0.085f, 10, 0.20f, 0.22f, 0.26f); b.cyl(-0.20f, 0.70f, -1.12f, 0.20f, 0.70f, -1.12f, 0.045f, 0.045f, 8, 0.20f, 0.22f, 0.26f)
        for (k in 0 until 3) ringFlat(b, 0.42f, 0.47f + 0.065f * k, -1.10f, 0.20f - 0.012f * k, 0.036f, 0.80f, 0.68f, 0.46f)
        // pneus : flancs et poupe
        for (sx in -1..1 step 2) for (k in 0 until 4) { val s = 0.10f + 0.20f * k; torus(b, sx * (h.beam(s) + 0.05f), h.sheer(s) - 0.26f, h.z(s), 0.17f, 0.075f, true, 16, 0.17f, 0.17f, 0.18f) }
        for (sx in -1..1 step 2) torus(b, sx * 0.40f, 0.32f, -1.66f, 0.17f, 0.075f, false, 16, 0.17f, 0.17f, 0.18f)
        // gros bourrelet de proue
        for (k in 0 until 9) { val a = -1f + 2f * k / 8f; val s = 0.985f - 0.16f * a * a; val x = (if (a < 0) -1f else 1f) * h.beam(s) * 0.98f; b.ball(if (k == 4) 0f else x, h.sheer(s) - 0.10f, h.z(s) + 0.05f, 0.13f, 0.15f, 0.13f, 8, 0.19f, 0.19f, 0.20f) }
        // mât, feu et projecteur
        b.cyl(0f, 1.90f, 0.30f, 0f, 2.42f, 0.24f, 0.028f, 0.022f, 7, cream[0], cream[1], cream[2]); b.ball(0f, 2.45f, 0.24f, 0.06f, 0.06f, 0.06f, 8, 0.95f, 0.62f, 0.22f)
        b.cyl(0f, 2.02f, 0.72f, 0f, 2.02f, 0.92f, 0.10f, 0.13f, 12, 0.78f, 0.58f, 0.26f)
        return b.trimmed()
    }

    private fun ringFlat(b: BoatMeshBuilder, cx: Float, cy: Float, cz: Float, big: Float, small: Float, r: Float, g: Float, bl: Float) {
        val nu = 18; val nv = 6
        fun p(u: Float, v: Float) { val nr = cos(v); b.v(cx + cos(u) * (big + nr * small), cy + sin(v) * small, cz + sin(u) * (big + nr * small), cos(u) * nr, sin(v), sin(u) * nr, r, g, bl) }
        for (i in 0 until nu) for (j in 0 until nv) {
            val u0 = i * TAU / nu; val u1 = (i + 1) * TAU / nu; val v0 = j * TAU / nv; val v1 = (j + 1) * TAU / nv
            p(u0, v0); p(u1, v1); p(u1, v0); p(u0, v0); p(u0, v1); p(u1, v1)
        }
    }

    // ------------------------------------------------------------------ 2 : le canot de bois
    private fun runabout(): FloatArray {
        val b = BoatMeshBuilder(12000)
        val h = Hull(-2.0f, 4.35f, 0.80f, 0.78f, 1.9f, 0.40f, 0.20f, -0.26f, 0.60f)
        val wood = floatArrayOf(0.50f, 0.22f, 0.11f); val cream = floatArrayOf(0.94f, 0.88f, 0.74f)
        hull(b, h, floatArrayOf(0f, 0.44f, 0.16f, 0.30f, 0.27f, 0.44f, 0.54f, cream[0], cream[1], cream[2], 0.54f, 1f, wood[0], wood[1], wood[2]), wood, floatArrayOf(0.62f, 0.31f, 0.16f), cream, 0.015f)
        // deux baquets en cuir vert, creusés dans le pont (rebord crème)
        for (k in 0 until 2) {
            val z = 0.10f - 0.98f * k
            b.sbox(0f, 0.44f, z, 0.54f, 0.075f, 0.36f, 0.35f, 12, cream[0], cream[1], cream[2])
            b.sbox(0f, 0.475f, z, 0.47f, 0.06f, 0.29f, 0.35f, 12, 0.13f, 0.12f, 0.12f)
            b.sbox(0f, 0.60f, z - 0.22f, 0.45f, 0.17f, 0.08f, 0.45f, 10, 0.22f, 0.40f, 0.30f)
            b.sbox(0f, 0.50f, z - 0.04f, 0.42f, 0.07f, 0.20f, 0.45f, 10, 0.24f, 0.44f, 0.33f)
        }
        // pare-brise bas en deux volets, cadre laiton
        for (sx in -1..1 step 2) {
            val sd = sx.toFloat()
            b.quad(0f, 0.46f, 0.72f, sd * 0.52f, 0.46f, 0.50f, sd * 0.47f, 0.74f, 0.34f, 0f, 0.80f, 0.54f, 0.52f, 0.68f, 0.70f)
            b.cyl(0f, 0.80f, 0.54f, sd * 0.47f, 0.74f, 0.34f, 0.020f, 0.020f, 6, 0.80f, 0.60f, 0.28f); b.cyl(sd * 0.52f, 0.45f, 0.50f, sd * 0.47f, 0.74f, 0.34f, 0.020f, 0.020f, 6, 0.80f, 0.60f, 0.28f)
        }
        b.cyl(0f, 0.45f, 0.73f, 0f, 0.81f, 0.54f, 0.022f, 0.022f, 6, 0.80f, 0.60f, 0.28f)
        // capot moteur arrière bombé, prises d'air, deux dérives crème
        b.sbox(0f, 0.46f, -1.46f, 0.44f, 0.15f, 0.42f, 0.55f, 12, 0.56f, 0.26f, 0.13f)
        for (sx in -1..1 step 2) for (k in 0 until 3) b.box(sx * 0.18f, 0.605f, -1.28f - 0.14f * k, 0.10f, 0.012f, 0.028f, 0f, 0.80f, 0.60f, 0.28f)
        for (sx in -1..1 step 2) {
            val sd = sx.toFloat(); val x = 0.60f * sd; val y = 0.40f
            for (off in 0..1) { val o = (off * 2 - 1) * 0.025f
                b.tri(x + o, y, -1.10f, x + o + sd * 0.10f, y + 0.52f, -2.12f, x + o, y, -2.0f, cream[0], cream[1], cream[2]) }
            b.quad(x - 0.025f, y, -1.10f, x + 0.025f, y, -1.10f, x + 0.025f + sd * 0.10f, y + 0.52f, -2.12f, x - 0.025f + sd * 0.10f, y + 0.52f, -2.12f, 0.78f, 0.27f, 0.20f)
            b.quad(x - 0.025f, y, -2.0f, x + 0.025f, y, -2.0f, x + 0.025f + sd * 0.10f, y + 0.52f, -2.12f, x - 0.025f + sd * 0.10f, y + 0.52f, -2.12f, 0.78f, 0.27f, 0.20f)
        }
        // bande de course sur le pont avant, taquet et fanion bas
        b.box(0f, 0.545f, 1.50f, 0.06f, 0.012f, 0.62f, 0f, cream[0], cream[1], cream[2])
        b.sbox(0f, 0.62f, 2.05f, 0.05f, 0.05f, 0.12f, 0.6f, 8, 0.80f, 0.60f, 0.28f)
        // échappements
        for (sx in -1..1 step 2) b.cyl(sx * 0.34f, 0.16f, -1.96f, sx * 0.34f, 0.16f, -2.14f, 0.06f, 0.06f, 9, 0.62f, 0.62f, 0.62f)
        return b.trimmed()
    }
}
