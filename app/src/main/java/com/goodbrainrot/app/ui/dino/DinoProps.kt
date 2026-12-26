package com.goodbrainrot.app.ui.dino

import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.toy.brick
import com.goodbrainrot.app.ui.toy.drum
import com.goodbrainrot.app.ui.toy.mat
import com.goodbrainrot.app.ui.toy.paint
import com.goodbrainrot.app.ui.toy.paintMix
import com.goodbrainrot.app.ui.toy.pebble
import com.goodbrainrot.app.ui.toy.rgb
import com.goodbrainrot.app.ui.toy.turned
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** L'œuf ou le carton, ses éclats, ce qu'on lui donne à manger, son jouet, le rond qui montre où on touche le sol. */
internal class DinoProps(plan: Plan) {
    /** Le carton des compagnons qui n'ont pas d'œuf ; leur jouet. */
    val crate = if (plan.species.egg) null else Crate(plan); val toy = plaything(MB(), plan.species)
    val egg: SMesh; val cracks: List<SMesh>; val shard: SMesh
    /** La branche (ou le repas de l'espèce) avec trois, deux, une, zéro bouchées. */
    val leaves: List<SMesh>
    val ring: SMesh; val ground: SMesh

    init {
        val b = MB(); val shell = rgb(plan.shell); val spot = rgb(plan.shellSpot); val r = java.util.Random(5)
        // ---- taches de l'œuf, réparties à peu près également
        val dots = Array(26) { i -> val y = 1f - 2f * (i + 0.5f) / 26f; val a = i * 2.39996f; val q = sqrt(1f - y * y); floatArrayOf(q * cos(a), y, q * sin(a), 0.13f + 0.14f * r.nextFloat()) }
        b.mat(0.55f) {
            val ys = FloatArray(81) { EGG_H * (1f - cos(PI.toFloat() * it / 80f)) / 2f }
            b.lathe(ys, FloatArray(81) { radius(ys[it]) }, 120, null, { u, v ->
                val a = u * 2f * PI.toFloat(); val y = -cos(PI.toFloat() * v); val q = sqrt(max(0f, 1f - y * y)); var t = 0f
                for (d in dots) { val c = q * cos(a) * d[0] + y * d[1] + q * sin(a) * d[2]; val e = kotlin.math.acos(c.coerceIn(-1f, 1f)); t = max(t, 1f - smooth(d[3] - 0.045f, d[3] + 0.02f, e)) }
                b.paintMix(shell, spot, t * 0.9f, 0.55f + 0.45f * smooth(0f, 0.25f, v))
            })
        }
        egg = b.build(); b.clear()
        // trois fentes en zigzag, qui s'ajoutent l'une après l'autre
        cracks = (0..2).map { k ->
            b.mat(0.1f) { b.paint(rgb(0x5B4632)); val n = 9
                fun p(i: Int): FloatArray { val a = 0.9f + k * 2.1f + i * 0.22f; val y = EGG_H * (0.60f + 0.055f * (if (i % 2 == 0) 1f else -1f) + 0.02f * sin(i * 2.3f + k)); val q = radius(y) + 0.002f; return floatArrayOf(q * sin(a), y, q * cos(a)) }
                for (i in 0 until n) { val s = p(i); val e = p(i + 1); b.tube(s[0], s[1], s[2], e[0], e[1], e[2], if (i == 0) 0.003f else 0.0095f, if (i == n - 1) 0.002f else 0.0095f, 6) } }
            b.build().also { b.clear() }
        }
        // un éclat : un bout de coquille bombé, aux bords irréguliers
        b.mat(0.5f) { val rows = 5; val cols = 9; val p = FloatArray(rows * cols * 3); val uv = FloatArray(rows * cols * 2); val ref = FloatArray(rows * cols * 3)
            for (i in 0 until rows) for (j in 0 until cols) { val a = j * 2f * PI.toFloat() / (cols - 1); val q = i / 4f * 0.13f * (if (j % 2 == 0 || j == cols - 1) 1f else 0.72f); val o = (i * cols + j) * 3; p[o] = cos(a) * q; p[o + 2] = sin(a) * q; p[o + 1] = 0.05f - q * q * 1.9f; ref[o] = cos(a) * q * 3f; ref[o + 1] = 1f; ref[o + 2] = sin(a) * q * 3f }
            b.paint(shell); b.grid(rows, cols, p, uv, ref, null, true) }
        shard = b.build(); b.clear()
        leaves = listOf(3, 2, 1, 0).map { n -> if (plan.species.dino) branch(b, n) else meal(b, plan.species, n); b.build().also { b.clear() } }
        // ---- anneau à plat, et carré de sol pour l'ombre
        b.mat(0f, 0.5f) { b.paint(floatArrayOf(1f, 1f, 1f)); b.lathe(floatArrayOf(0.006f, 0.008f, 0.008f, 0.006f), floatArrayOf(0.30f, 0.315f, 0.345f, 0.36f), 48) }
        ring = b.build(); b.clear()
        b.card(0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, -1f, 0f, 1f, 0f); ground = b.build(); b.clear()
    }

    private fun branch(b: MB, n: Int) {
        val wood = rgb(0x8A6A3C); val g0 = rgb(0x4FA83C); val g1 = rgb(0x8FD65A)
        b.mat(0.3f) { b.paint(wood); b.tube(0f, -0.42f, 0f, 0.02f, -0.12f, 0f, 0.024f, 0.020f, 10, 4, 0.02f, 0f); b.tube(0.02f, -0.12f, 0f, -0.01f, 0.22f, 0f, 0.020f, 0.010f, 10, 4, 0.015f, 0f) }
        val tufts = listOf(floatArrayOf(0.02f, -0.08f, 0f, 58f), floatArrayOf(0.0f, 0.06f, 0f, -52f), floatArrayOf(-0.01f, 0.20f, 0f, 4f))
        for (t in 0 until n) { val q = tufts[t]; b.push(); b.translate(q[0], q[1], q[2]); b.rotate(-q[3], 0f, 0f, 1f)
            for (k in 0..4) { b.push(); b.rotate((k - 2) * 30f, 0f, 0f, 1f); b.rotate((k % 2) * 26f - 13f, 1f, 0f, 0f); val s = b.nv; b.paintMix(g0, g1, 0.25f + 0.18f * k); b.mat(0.45f) { b.leaf(0.40f - 0.03f * abs(k - 2), 0.095f, 0.35f, 0.16f) }
                for (e in s until b.nv) { b.v[e * 12 + 6] = 0.45f; b.v[e * 12 + 7] = 0f }; b.pop() }
            b.pop() }
    }

    companion object {
        const val EGG_H = 0.96f
        fun radius(y: Float): Float { val k = (y / EGG_H).coerceIn(0f, 1f) * 2f - 1f; return 0.375f * sqrt(max(0f, 1f - k * k)) * (1f - 0.16f * k) }
    }
}

/**
 * Le salon dessiné : un tapis rond, un canapé, des cubes, la fenêtre d'où vient la lumière. On peut en faire le tour, il a donc
 * quatre murs. Le dessus du tapis est à y = 0.
 */
internal class DinoRoom {
    /** Meubles, jouets et murs, en plusieurs maillages (un maillage a au plus 65 535 sommets). */
    val solids: List<SMesh>; val toys: List<Loose>; val felt: SMesh; val floor: SMesh; val sky: SMesh; val cloth: SMesh

    init {
        val b = MB()
        // ---- plancher, plus sombre au pied des murs et des meubles
        val n = 56; val p = FloatArray((n + 1) * (n + 1) * 3); val uv = FloatArray((n + 1) * (n + 1) * 2); val ref = FloatArray(p.size); val cl = FloatArray((n + 1) * (n + 1) * 4); val wood = rgb(0xE0AC74)
        for (i in 0..n) for (j in 0..n) { val o = i * (n + 1) + j; val x = (j.toFloat() / n * 2f - 1f) * HALF; val z = (i.toFloat() / n * 2f - 1f) * HALF; p[o * 3] = x; p[o * 3 + 1] = -RUG; p[o * 3 + 2] = z; ref[o * 3 + 1] = 1f; uv[o * 2] = 0.55f
            var ao = smooth(0f, 1.1f, min(HALF - abs(x), HALF - abs(z))) * 0.45f + 0.55f
            fun box(cx: Float, cz: Float, hx: Float, hz: Float, k: Float) { val dx = max(0f, abs(x - cx) - hx); val dz = max(0f, abs(z - cz) - hz); ao *= 1f - k * (1f - smooth(0f, 0.75f, sqrt(dx * dx + dz * dz))) }
            box(0f, -5.35f, 2.9f, 1.0f, 0.62f); box(-1.0f, 6.0f, 2.0f, 0.5f, 0.6f); box(5.5f, -5.3f, 0.35f, 0.35f, 0.5f); box(5.3f, 1.4f, 0.9f, 0.7f, 0.55f); val rr = sqrt(x * x + z * z); ao *= 1f - 0.35f * (1f - smooth(0f, 0.28f, abs(rr - RUG_R)))
            cl[o * 4] = wood[0]; cl[o * 4 + 1] = wood[1]; cl[o * 4 + 2] = wood[2]; cl[o * 4 + 3] = ao }
        b.grid(n + 1, n + 1, p, uv, ref, cl, false); floor = b.build(); b.clear()

        // ---- tapis : laine crème, anneaux dorés, bord roulé
        val cream = rgb(0xF6E8CC); val gold = rgb(0xEBCB8E); val rose = rgb(0xF0B49A); val m = 72
        val rs = FloatArray(m + 4); val ys = FloatArray(m + 4); for (i in 0..m) { rs[i] = RUG_R * i / m; ys[i] = 0f }
        rs[m + 1] = RUG_R + 0.04f; ys[m + 1] = -0.012f; rs[m + 2] = RUG_R + 0.055f; ys[m + 2] = -0.035f; rs[m + 3] = RUG_R + 0.05f; ys[m + 3] = -RUG
        b.mat(0.03f) { b.lathe(ys.reversedArray(), rs.reversedArray(), 96, null, { _, v -> val r = (1f - v) * (RUG_R + 0.12f); val k = r / RUG_R; b.paint(cream)
            if (k in 0.30f..0.345f || k in 0.60f..0.70f) b.paint(gold); if (k in 0.83f..0.86f) b.paint(rose); if (k > 0.955f) b.paint(gold) }) }
        felt = b.build(); b.clear()

        solids = listOf(::sofa, ::shelf, ::pouf, ::walls, ::plant).map { it(b); b.build().also { b.clear() } }
        toys = loose(b)
        // ---- la fenêtre : un ciel clair qui luit doucement, des collines
        val blue = rgb(0x9FD4F7); val pale = rgb(0xEAF7FF)
        b.mat(0f, 0.55f) { for (i in 0 until 12) { val v0 = i / 12f; val y0 = WIN_Y + WIN_H * (v0 * 2f - 1f); val h = WIN_H / 12f; b.paintMix(pale, blue, v0); b.card(-HALF + 0.03f, y0 + h, 0f, 0f, 0f, WIN_W, 0f, h, 0f, 1f, 0f, 0f, 0.0f, 0.55f, 0.0f, 0.55f) } }
        b.mat(0f, 0.30f) { b.paint(rgb(0x9FD47C)); b.pebble(-HALF - 0.02f, WIN_Y - WIN_H, -0.7f, 0.08f, 0.85f, 1.3f, 14, 24); b.paint(rgb(0x7FC06C)); b.pebble(-HALF - 0.01f, WIN_Y - WIN_H - 0.1f, 0.8f, 0.08f, 0.7f, 1.2f, 14, 24) }
        sky = b.build(); b.clear()
        // ---- rideaux, qui bougent à peine (l'alpha dit combien)
        for (s in intArrayOf(-1, 1)) { val rows = 14; val cols = 30; val q = FloatArray(rows * cols * 3); val t = FloatArray(rows * cols * 2); val rf = FloatArray(q.size); val c = FloatArray(rows * cols * 4); val sun = rgb(0xF9E2B0)
            for (i in 0 until rows) for (j in 0 until cols) { val o = i * cols + j; val v = i / (rows - 1f); val u = j / (cols - 1f); val wide = 0.62f - 0.10f * sin(v * PI.toFloat()); q[o * 3] = s * (WIN_W + 0.30f) + (u - 0.5f) * 2f * wide; q[o * 3 + 1] = 4.55f - v * 4.45f; q[o * 3 + 2] = 0.10f + 0.075f * sin(u * 30f) * (0.6f + 0.4f * v); rf[o * 3 + 2] = 1f; t[o * 2] = 0.1f
                val k = 0.82f + 0.18f * sin(u * 30f); for (e in 0..2) c[o * 4 + e] = sun[e] * k; c[o * 4 + 3] = v }
            b.grid(rows, cols, q, t, rf, c, false) }
        cloth = b.build(); b.clear()
    }

    private fun sofa(b: MB) {
        val linen = rgb(0xEFE2D0); val seam = rgb(0xE2D2BC); val leg = rgb(0xB9824E); val z = -5.35f
        b.mat(0.10f) {
            b.paint(seam); b.brick(0f, 0.52f - RUG, z, 2.75f, 0.24f, 0.98f, 0.10f)
            b.paint(linen); for (s in -1..1) { b.brick(s * 1.52f, 0.92f, z + 0.18f, 0.755f, 0.20f, 0.86f, 0.13f); b.push(); b.translate(s * 1.52f, 1.62f, z - 0.62f); b.rotate(-9f, 1f, 0f, 0f); b.brick(0f, 0f, 0f, 0.75f, 0.68f, 0.22f, 0.17f); b.pop() }
            b.paint(seam); b.brick(0f, 1.35f, z - 0.92f, 2.75f, 0.95f, 0.13f, 0.10f); b.paint(linen); for (s in intArrayOf(-1, 1)) b.brick(s * 2.62f, 1.0f, z, 0.30f, 0.62f, 1.0f, 0.20f)
            for (s in intArrayOf(-1, 1)) { b.push(); b.translate(s * 1.85f, 1.52f, z + 0.02f); b.rotate(-s * 16f, 0f, 0f, 1f); b.rotate(-20f, 1f, 0f, 0f); b.paint(rgb(if (s < 0) 0xF2B84B else 0xEE8F6E)); b.pebble(0f, 0f, 0f, 0.50f, 0.46f, 0.17f, 24, 32, 2.9f); b.pop() }
        }
        b.mat(0.4f) { b.paint(leg); for (s in intArrayOf(-1, 1)) for (d in intArrayOf(-1, 1)) b.tube(s * 2.4f, 0.32f, z + d * 0.75f, s * 2.5f, -RUG, z + d * 0.82f, 0.085f, 0.05f, 12) }
    }

    private fun shelf(b: MB) {
        val wood = rgb(0xD9A266); val x = -1.0f; val z = 6.05f; val cols = longArrayOf(0xEF6F6C, 0x4FA3E0, 0xF7C548, 0x67B96A, 0xB07FD6, 0xF29A4A)
        b.mat(0.35f) { b.paint(wood); for (i in 0..3) b.brick(x, 0.05f + i * 0.98f, z, 1.95f, 0.05f, 0.42f, 0.02f); for (s in -1..1) b.brick(x + s * 1.92f, 1.5f, z, 0.05f, 1.55f, 0.42f, 0.02f); b.paint(wood, 0.82f); b.brick(x, 1.5f, z + 0.42f, 1.95f, 1.55f, 0.03f, 0.01f) }
        val r = java.util.Random(11)
        b.mat(0.25f) { for (row in 0..2) for (half in 0..1) { var at = x - 1.80f + half * 1.92f; val end = at + (if ((row + half) % 2 == 0) 1.55f else 0.85f)
            while (at < end) { val w = 0.055f + r.nextFloat() * 0.05f; val h = 0.27f + r.nextFloat() * 0.12f; b.paint(rgb(cols[r.nextInt(cols.size)])); b.brick(at + w, 0.10f + row * 0.98f + h, z - 0.10f, w, h, 0.24f, 0.015f); at += w * 2f + 0.012f } } }
        // une pyramide d'anneaux et un vase, dans les vides
        b.mat(0.6f) { for (i in 0..3) { b.paint(rgb(cols[i])); b.drum(x + 1.35f, 0.10f + i * 0.13f, z - 0.05f, 0.27f - i * 0.05f, 0.125f, 0.05f) }; b.paint(rgb(cols[4])); b.pebble(x + 1.35f, 0.72f, z - 0.05f, 0.09f, 0.09f, 0.09f)
            b.paint(rgb(0x8CCBD6)); b.push(); b.translate(x - 0.5f, 1.08f, z - 0.05f); b.turned(floatArrayOf(0f, 0.02f, 0.2f, 0.42f, 0.52f, 0.56f), floatArrayOf(0f, 0.12f, 0.2f, 0.1f, 0.12f, 0f)); b.pop() }
    }

    /** Un jouet posé au sol, en ([x], [z]) : dessiné à part, pour qu'il sache s'effacer quand il gêne. */
    class Loose(val mesh: SMesh, val x: Float, val z: Float)
    private fun loose(b: MB): List<Loose> {
        fun block(x: Float, z: Float, deg: Float, c: Long, hx: Float, hy: Float, hz: Float, y: Float, studs: Int) { b.push(); b.translate(x, y, z); b.rotate(deg, 0f, 1f, 0f); b.paint(rgb(c)); b.brick(0f, hy, 0f, hx, hy, hz, 0.03f); for (i in 0 until studs) b.drum((i - (studs - 1) / 2f) * 0.26f, hy * 2f - 0.005f, 0f, 0.085f, 0.06f, 0.018f, 20); b.pop() }
        val out = ArrayList<Loose>(); fun one(x: Float, z: Float, make: () -> Unit) { b.mat(0.62f) { make() }; out += Loose(b.build(), x, z); b.clear() }
        one(-2.75f, -1.75f) { block(0f, 0f, 24f, 0x4A97DB, 0.30f, 0.17f, 0.17f, 0f, 2); block(0.03f, 0.01f, 30f, 0xF6C343, 0.17f, 0.15f, 0.16f, 0.36f + RUG, 1) }
        one(-2.15f, -2.35f) { block(0f, 0f, -18f, 0xE75A53, 0.19f, 0.19f, 0.19f, 0f, 1) }
        one(2.85f, -1.45f) { block(0f, 0f, -30f, 0xF6C343, 0.29f, 0.16f, 0.17f, 0f, 2) }
        one(3.35f, -0.85f) { block(0f, 0f, 14f, 0x59B96A, 0.18f, 0.18f, 0.18f, 0f, 1) }
        one(2.55f, 2.35f) { block(0f, 0f, 40f, 0xE75A53, 0.28f, 0.16f, 0.17f, 0f, 2) }
        one(-2.9f, 1.75f) { block(0f, 0f, 62f, 0x9B78D3, 0.18f, 0.17f, 0.18f, 0f, 1) }
        val sun = rgb(0xFFD257); val sea = rgb(0x46B7C4); val white = floatArrayOf(1f, .98f, .94f)
        one(3.0f, 1.05f) { b.pebble(0f, 0.36f + RUG, 0f, 0.42f, 0.42f, 0.42f, 40, 60, 2f) { x, _, z -> val a = kotlin.math.atan2(x, z) / (PI.toFloat() / 3f); val f = a - kotlin.math.floor(a / 3f) * 3f; b.paint(if (f < 1f) sun else if (f < 2f) white else sea) } }
        return out
    }
    private fun pouf(b: MB) {
        // un pouf rond
        b.mat(0.08f) { b.paint(rgb(0x8FC7B5)); b.push(); b.translate(5.3f, -RUG, 1.4f); b.turned(floatArrayOf(0f, 0.04f, 0.3f, 0.62f, 0.78f, 0.82f), floatArrayOf(0f, 0.72f, 0.86f, 0.80f, 0.5f, 0f), 40, 30); b.pop() }
    }

    private fun walls(b: MB) {
        val low = rgb(0xEAD9C8); val high = rgb(0xF7EEE2); val h = 7f
        b.mat(0.02f) { for (side in 0..3) { val bands = 14; for (i in 0 until bands) for (j in 0 until 12) {
            val y = -RUG + h * (i + 0.5f) / bands; val u = ((j + 0.5f) / 12f * 2f - 1f) * HALF; val e = HALF / 12f; val v = h / bands / 2f
            // (le mur de gauche est percé d'une fenêtre : le ciel est posé juste devant)
            val nx = floatArrayOf(1f, -1f, 0f, 0f)[side]; val nz = floatArrayOf(0f, 0f, 1f, -1f)[side]; b.paintMix(low, high, smooth(0f, 3f, y), 0.70f + 0.30f * smooth(0f, 1.2f, y) * (1f - 0.25f * smooth(HALF - 1.4f, HALF, abs(u))))
            if (nx != 0f) b.card(-nx * HALF, y, u, 0f, 0f, e, 0f, v, 0f, nx, 0f, 0f, 0.02f, 0f, 0.02f, 0f) else b.card(u, y, -nz * HALF, e, 0f, 0f, 0f, v, 0f, 0f, 0f, nz, 0.02f, 0f, 0.02f, 0f) } } }
        b.mat(0.3f) { b.paint(floatArrayOf(1f, .985f, .96f)); val q = HALF - 0.05f; b.brick(0f, 0.12f, -q, HALF, 0.17f, 0.05f, 0.03f); b.brick(0f, 0.12f, q, HALF, 0.17f, 0.05f, 0.03f); b.brick(-q, 0.12f, 0f, 0.05f, 0.17f, HALF, 0.03f); b.brick(q, 0.12f, 0f, 0.05f, 0.17f, HALF, 0.03f)
            // cadre de la fenêtre, tringle
            val x = -HALF + 0.06f; for (s in intArrayOf(-1, 1)) { b.brick(x, WIN_Y, s * WIN_W, 0.07f, WIN_H + 0.08f, 0.08f, 0.03f); b.brick(x, WIN_Y + s * WIN_H, 0f, 0.07f, 0.08f, WIN_W + 0.08f, 0.03f) }; b.brick(x, WIN_Y, 0f, 0.05f, WIN_H, 0.045f, 0.02f); b.brick(x, WIN_Y + 0.25f, 0f, 0.05f, 0.045f, WIN_W, 0.02f)
            b.paint(rgb(0xB9824E)); b.tube(-HALF + 0.22f, 4.62f, -WIN_W - 1.1f, -HALF + 0.22f, 4.62f, WIN_W + 1.1f, 0.045f, 0.045f, 12)
            // tableau au-dessus du canapé : un soleil sur la mer
            val z = -HALF + 0.05f; b.paint(rgb(0xD9A266)); b.brick(0f, 3.75f, z, 1.15f, 0.80f, 0.06f, 0.03f); b.paint(rgb(0xFFF4DC)); b.brick(0f, 3.75f, z + 0.03f, 1.04f, 0.69f, 0.06f, 0.01f); b.paint(rgb(0x7CC4DB)); b.brick(0f, 3.42f, z + 0.045f, 0.94f, 0.26f, 0.06f, 0.01f); b.paint(rgb(0xF9A04E)); b.pebble(0.28f, 3.88f, z + 0.09f, 0.24f, 0.24f, 0.03f) }
    }

    private fun plant(b: MB) {
        val x = 5.5f; val z = -5.3f
        b.mat(0.4f) { b.paint(rgb(0xF2A48C)); b.push(); b.translate(x, -RUG, z); b.turned(floatArrayOf(0f, 0.02f, 0.4f, 0.78f, 0.82f, 0.74f), floatArrayOf(0f, 0.34f, 0.44f, 0.50f, 0.46f, 0f)); b.pop() }
        val r = java.util.Random(3)
        for (i in 0 until 26) { val a = i * 2.39996f; val up = 0.25f + 0.75f * (i / 26f); val s = b.nv; b.push(); b.translate(x, 0.70f, z); b.rotate(a / RAD, 0f, 1f, 0f); b.rotate(62f - 52f * up + r.nextFloat() * 10f, 1f, 0f, 0f); b.paintMix(rgb(0x3E8F4A), rgb(0x86C85C), r.nextFloat(), 0.6f + 0.4f * up); b.leaf(1.15f + 0.75f * up, 0.17f, 0.25f, 0.28f); b.pop(); for (e in s until b.nv) { b.v[e * 12 + 6] = 0.45f; b.v[e * 12 + 7] = 0f } }
    }

    companion object {
        /** Demi-côté de la pièce ; épaisseur et rayon du tapis ; fenêtre (mur de gauche). */
        const val HALF = 6.6f; const val RUG = 0.035f; const val RUG_R = 2.75f
        const val WIN_Y = 2.75f; const val WIN_H = 1.45f; const val WIN_W = 1.5f
    }
}
