package com.goodbrainrot.app.ui.trail

import com.goodbrainrot.app.ui.lab.LabRoom
import com.goodbrainrot.app.ui.lab.Mat
import com.goodbrainrot.app.ui.lab.Mesh
import com.goodbrainrot.app.ui.lab.Shaper
import com.goodbrainrot.app.ui.lab.blend
import com.goodbrainrot.app.ui.lab.cs
import com.goodbrainrot.app.ui.lab.fbm
import com.goodbrainrot.app.ui.lab.noise
import com.goodbrainrot.app.ui.lab.rnd
import com.goodbrainrot.app.ui.lab.shape
import com.goodbrainrot.app.ui.lab.sn
import com.goodbrainrot.app.ui.lab.ss
import com.goodbrainrot.app.ui.school.Glyphs
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

internal const val PIF = PI.toFloat()

// ===========================================================================
// Les lettres et les chiffres en relief : les mêmes tracés d'école que ceux que l'enfant apprend à écrire ([Glyphs]).
// ===========================================================================
internal object Relief {
    /** Un bout de trait sans angle vif, en unités de lettre (hauteur de capitale = 1, milieu en 0). */
    class Run(val p: FloatArray)
    private fun scaleOf(g: Glyphs.Glyph) = 1f / (g.boxBottom - g.boxTop)
    /** Largeur du signe pour une hauteur de 1. */
    fun width(sign: String): Float { var w = (sign.length - 1) * GAP; for (c in sign) w += Glyphs.of("$c")!!.let { (it.right - it.left) * scaleOf(it) }; return w }
    private const val GAP = 0.20f
    /** Les traits du signe, coupés à chaque angle vif, dans l'ordre où on les écrit ; un nombre s'écrit chiffre après chiffre. */
    fun runs(sign: String): List<Run> {
        if (sign.length == 1) return one(sign); var x = -width(sign) / 2; val out = ArrayList<Run>()
        for (c in sign) { val w = width("$c"); for (r in one("$c")) out += Run(FloatArray(r.p.size) { if (it % 2 == 0) r.p[it] + x + w / 2 else r.p[it] }); x += w + GAP }
        return out
    }
    private fun one(sign: String): List<Run> {
        val g = Glyphs.of(sign)!!; val k = scaleOf(g); val cx = (g.left + g.right) / 2; val cy = (g.boxTop + g.boxBottom) / 2; val out = ArrayList<Run>()
        for (s in g.strokes) {
            fun px(i: Int) = (s.x[i] - cx) * k
            fun py(i: Int) = (cy - s.y[i]) * k
            if (s.dot) { out += Run(floatArrayOf(px(0) - 0.004f, py(0), px(0) + 0.004f, py(0))); continue }
            var from = 0
            fun flush(a: Int, b: Int) { if (b <= a) return; val n = max(2, (b - a) / 3 + 1); val q = FloatArray(n * 2); for (i in 0 until n) { val f = a + (b - a) * i / (n - 1f); val j = min(f.toInt(), b - 1); val t = f - j; q[i * 2] = px(j) + (px(j + 1) - px(j)) * t; q[i * 2 + 1] = py(j) + (py(j + 1) - py(j)) * t }; out += Run(q) }
            for (i in 1 until s.n - 1) { val ax = s.x[i] - s.x[i - 1]; val ay = s.y[i] - s.y[i - 1]; val bx = s.x[i + 1] - s.x[i]; val by = s.y[i + 1] - s.y[i]; val c = (ax * bx + ay * by) / max(1e-6f, hypot(ax, ay) * hypot(bx, by)); if (acos(c.coerceIn(-1f, 1f)) > 0.6f) { flush(from, i); from = i } }
            flush(from, s.n - 1)
        }
        return out
    }
    /** Pose le signe en relief, debout, de hauteur [h], face à +z ; [w] : demi-largeur du trait ; [flat] : épaisseur relative. */
    fun Shaper.sign(sign: String, h: Float, w: Float, flat: Float = 0.45f) {
        keep { scale(1f, 1f, flat); for (r in runs(sign)) { val n = r.p.size / 2; val q = FloatArray(n * 3) { if (it % 3 == 2) 0f else r.p[it / 3 * 2 + it % 3] * h }; tube(q, 10, max(1, n - 1) * 2, caps = false) { w }; for (e in 0..1) { val i = if (e == 0) 0 else n - 1; keep { move(q[i * 3], q[i * 3 + 1], 0f); ball(w, w, w, 12) } } } }
    }
    /** Un prénom en relief : la première lettre bien plus grande, le reste plus discret ; centré, posé sur la même ligne. */
    fun name(n: String): Mesh = mesh(n, "n") { look(0xFFFFFF, Mat.DUST, 0.45f, bump = 0.1f); val g = n.map { Glyphs.of("$it")!! }; val k = FloatArray(n.length) { if (it == 0) 0.0052f else 0.0027f }; var w = 0f; for (i in g.indices) w += (g[i].right - g[i].left) * k[i] + 0.075f; var x = -w / 2 + 0.03f
        for (i in g.indices) { val q = if (i == 0) 0.045f else 0.026f; val y = if (i == 0) 0.26f else 0.01f; for (s in g[i].strokes) { val m = max(2, s.n / 3); val p = FloatArray(m * 3) { val j = min((it / 3) * (s.n - 1) / max(1, m - 1), s.n - 1); when (it % 3) { 0 -> x + (s.x[j] - g[i].left) * k[i]; 1 -> y - s.y[j] * k[i]; else -> 0f } }; if (s.dot) keep { move(p[0], p[1], 0f); ball(q, q, q * 0.5f, 10) } else { keep { scale(1f, 1f, 0.45f); tube(p, 8, m * 2, caps = false) { q } }; for (e in intArrayOf(0, m - 1)) keep { move(p[e * 3], p[e * 3 + 1], 0f); ball(q, q, q * 0.45f, 10) } } }; x += (g[i].right - g[i].left) * k[i] + 0.075f } }
    private val cache = HashMap<String, Mesh>()
    fun clear() { synchronized(cache) { cache.clear() } }
    /** Un maillage par signe, hauteur 1 : gardé tant que l'écran est ouvert. */
    fun mesh(sign: String, kind: String, make: Shaper.() -> Unit): Mesh = synchronized(cache) { cache.getOrPut("$kind$sign") { shape(make) } }
}

// ===========================================================================
// Le grand air autour des scènes : filmé une fois, flou, il éclaire les objets et sert de fond.
// ===========================================================================
internal class GardenRoom(d: Decor) : LabRoom(false) {
    /** Ciel (bas, milieu, haut), pelouse (creux, bosse), arbres (sombre, clair, lointain), force du ciel et des lampions. */
    private class Air(val low: Int, val mid: Int, val high: Int, val dark: Int, val lawn: Int, val tree: Int, val leaf: Int, val far: Int, val sky: Float, val lamps: Float)
    private val air = when (d) {
        Decor.SNOW -> Air(0xF6D2BC, 0xD9CBD6, 0x86A6CC, 0xC6D2E4, 0xF2F2F0, 0x55705A, 0xDCE6EA, 0xB4C6D8, 0.66f, 4.0f)
        Decor.WELL -> Air(0xF0A070, 0x9A7FA0, 0x34487E, 0x2C4430, 0x5E7440, 0x2A4634, 0x5E7A48, 0x4E6488, 0.42f, 6.4f)
        Decor.STREET -> Air(0xF9DDA8, 0xCFDDD8, 0x7FB0D2, 0x6A6048, 0xA0946A, 0x4A6A34, 0x93A24A, 0x92A8A6, 0.74f, 2.4f)
        Decor.POND -> Air(0xF7D28A, 0xBFCB9A, 0x6FA0A8, 0x34583C, 0x6F9250, 0x33582E, 0x8FA046, 0x6E9A8E, 0.62f, 4.0f)
        Decor.OAK -> Air(0xF4D58E, 0xA9BE7C, 0x7FA6A6, 0x35521F, 0x6E8A38, 0x35581F, 0xA2AC42, 0x78965A, 0.62f, 5.0f)
        else -> Air(0xFFBE72, 0xEE9A7C, 0x5E7FB8, 0x3F5A28, 0x7C8C3C, 0x39592A, 0x7F8E36, 0x6F8A92, 0.62f, 4.6f)
    }
    private val snowy = d == Decor.SNOW
    override val blur = 0.024f; override val lift = if (d == Decor.WELL) 1.55f else 1.35f; override val cool = if (snowy) floatArrayOf(0.86f, 1.0f, 1.30f) else floatArrayOf(0.80f, 1.0f, 1.42f)
    init {
        lamp(-4.5f, 5.2f, -6.5f, 0.030f, 1.5f, 0.95f, 0.45f); lamp(5.2f, 4.4f, -6.0f, 0.034f, 1.3f, 0.82f, 0.40f); lamp(0f, 13f, 5f, 0.010f, 1.1f, 0.86f, 0.66f); lamp(-12f, 8f, -9f, 0.010f, 1.5f, 0.75f, 0.42f); lamp(9f, 7f, 8f, 0.012f, 0.50f, 0.70f, 1.0f); lamp(1f, 1.2f, -7.5f, 0.09f, 0.55f, 0.42f, 0.18f)
        // le ciel : pêche au ras des arbres, bleu doux plus haut
        add(shape { look(0xFFFFFF, Mat.DUST, 0.9f, bump = 0f); paint = { _, h, _ -> val y = h / 26f; blend(blend(air.low, air.mid, ss(0f, 0.20f, y)), air.high, ss(0.08f, 0.60f, y)) }; ball(26f, 26f, 26f, 40) }, 0xFFF0E0, air.sky)
        // la pelouse et une allée claire
        add(shape { look(0x55702F, Mat.MOSS, 0.95f, tile = 0.16f); paint = { x, _, z -> blend(air.dark, air.lawn, noise(x * 0.5f, z * 0.5f, 3)) }; sheet(40, 40) { u, v, o -> val a = -u * 2 * PIF; val r = v * v * 25f + 0.01f; o[0] = sn(a) * r; o[2] = cs(a) * r; o[1] = -1.4f + 0.5f * noise(o[0] * 0.16f, o[2] * 0.16f, 5) + 0.0028f * r * r; o[3] = o[0]; o[4] = o[2] } })
        // haies, puis grands arbres ronds, plus bleus au loin
        add(shape { for (i in 0 until 58) { val a = i * 0.68f + rnd(i, 1); val far = i % 3; val r = 11f + far * 4.4f + 2f * rnd(i, 2); val x = sn(a) * r; val z = -cs(a) * r; val tall = (0.9f + far * 1.15f) * (0.8f + 0.5f * rnd(i, 3)); val c = blend(blend(air.tree, air.leaf, rnd(i, 4)), air.far, far * 0.28f)
            look(0x4B3626, Mat.WOOD, 0.8f, tile = 0.2f); keep { move(x, -1.5f, z); lathe(0.34f, 0f, 0.20f, 0.6f, 0.16f, tall, 0f, tall + 0.1f, seg = 10) }
            for (b in 0..3) { look(blend(c, if (snowy) 0xF4F6F8 else 0xD9A24A, (if (snowy) 0.55f else 0.20f) * rnd(i * 7 + b, 5)), Mat.MOSS, 0.95f, tile = 0.4f); keep { move(x + 1.5f * (rnd(i * 5 + b, 6) - 0.5f), -1.1f + tall + 1.0f * (rnd(i * 5 + b, 7) - 0.3f), z + 1.5f * (rnd(i * 5 + b, 8) - 0.5f)); val q = 1.1f + 0.8f * rnd(i * 5 + b, 9); ball(q, q * 0.86f, q, 14) { ax, ay, az -> 0.86f + 0.24f * noise(ax * 3f + az * 2f, ay * 3f + az, i * 7 + b) } } } } })
        // une palissade, des massifs fleuris
        add(shape { look(0xCDB48C, Mat.WOOD, 0.8f, tile = 0.3f); for (k in -14..14) { keep { move(k * 0.62f, -0.35f, -7.4f - 0.03f * k * k * 0.3f); box(0.42f, 2.1f, 0.1f, 0.06f, 1) } } ; for (y in 0..1) keep { move(0f, -0.9f + y * 1.0f, -7.55f); box(18f, 0.16f, 0.1f, 0.03f, 1) }
            if (!snowy) for (i in 0 until 150) { val x = -8f + 16f * rnd(i, 11); val z = -6.9f + 0.9f * rnd(i, 12); look(intArrayOf(0xE8C04A, 0xD96F6A, 0xF1E6CF, 0xB58AC6, 0xE58B4A)[(rnd(i, 13) * 5).toInt()], Mat.DUST, 0.8f); keep { move(x, -1.1f + 1.3f * rnd(i, 14), z); ball(0.13f, 0.10f, 0.13f, 8) } } })
        // lampions et guirlande
        add(shape { look(0xFFFFFF, Mat.DUST, 0.5f); for (k in 0..6) { keep { move(-7.2f + k * 2.4f, 2.3f + 0.25f * kotlin.math.abs(k - 3) + (k % 2) * 0.5f, -7.0f); lathe(0f, -0.30f, 0.16f, -0.27f, 0.26f, 0f, 0.16f, 0.27f, 0f, 0.30f, seg = 14) } } }, 0xFFB25E, air.lamps)
        add(shape { look(0xFFFFFF, Mat.DUST, 0.5f); for (k in 0..44) { val u = k / 44f; keep { move(-9f + 18f * u, 4.6f - 1.2f * sn(u * 3 * PIF).let { it * it }, -6.4f); ball(0.06f, 0.08f, 0.06f, 8) } } }, 0xFFC172, 7f)
        // le soir derrière l'enfant : une grande clarté douce, pour les reflets
        add(shape { look(0xFFFFFF, Mat.DUST, 0.5f); keep { move(-5f, 8f, 14f); rotY(PIF); box(7f, 4f, 0.05f, 0.01f, 1) } }, 0xFFE6C4, 2.0f)
    }
}

/** Le sol des scènes de jardin : terre et mousse, une allée de pas japonais, des brins d'herbe. */
internal object Garden {
    fun high(x: Float, z: Float): Float { val r = sqrt(x * x + z * z); return 0.05f * (fbm(x * 0.7f, z * 0.7f, 3, 4) - 0.45f) + 0.004f * max(0f, r - 4f) * max(0f, r - 4f) }
    val ground by Piece { shape {
        look(0x6B7A36, Mat.MOSS, 0.96f, bump = 0.9f, tile = 0.45f); paint = { x, _, z -> val path = ss(0.9f, 0.35f, kotlin.math.abs(x - 0.5f * sn(z * 0.8f)) + 0.35f * noise(x * 2f, z * 2f, 9)); blend(blend(0x4E6428, 0x8C9443, fbm(x * 0.8f, z * 0.8f, 3, 2)), 0xA98A5E, path * 0.85f) }
        sheet(110, 60) { u, v, o -> val x = (u - 0.5f) * 30f; val z = 7f - v * 13.5f; o[0] = x; o[2] = z; o[1] = high(x, z); o[3] = x; o[4] = z }
    } }
    val tuft by Piece { shape { look(0xFFFFFF, Mat.FIBRE, 0.85f, bump = 0.2f, tile = 1f); for (k in 0 until 13) { val a = rnd(k, 1) * 2 * PIF; val h = 0.20f + 0.20f * rnd(k, 2); val l = 0.05f + 0.13f * rnd(k, 3); val w = 0.012f + 0.008f * rnd(k, 4); val x0 = 0.05f * (rnd(k, 5) - 0.5f); val z0 = 0.05f * (rnd(k, 6) - 0.5f); val c0 = blend(0x5B7428, 0xA9AF4E, rnd(k, 7)); paint = { _, y, _ -> blend(0x33461A, c0, ss(0f, 0.18f, y)) }
        sheet(2, 5) { u, v, o -> val b = v * v; val ww = w * (1f - v * 0.92f) * (u - 0.5f) * 2f; o[0] = x0 + sn(a) * l * b + cs(a) * ww; o[1] = h * v; o[2] = z0 + cs(a) * l * b - sn(a) * ww; o[3] = u; o[4] = v } } } }
    /** Une touffe basse et serrée : une quinzaine de brins courts sur une main de large, pour épaissir la pelouse. */
    val patch by Piece { shape { look(0xFFFFFF, Mat.FIBRE, 0.9f, bump = 0.2f, tile = 1f); for (k in 0 until 46) { val a = rnd(k, 31) * 2 * PIF; val r = 0.42f * sqrt(rnd(k, 32)); val x0 = sn(k * 2.4f) * r; val z0 = cs(k * 2.4f) * r; val h = (0.08f + 0.12f * rnd(k, 33)) * (1.15f - r); val l = 0.02f + 0.07f * rnd(k, 34); val w = 0.011f + 0.006f * rnd(k, 35); val c0 = blend(0x6B8230, 0xA3AC4C, rnd(k, 36)); paint = { _, y, _ -> blend(0x46591F, c0, ss(0f, 0.10f, y)) }
        sheet(1, 3) { u, v, o -> val ww = w * (1f - v * 0.9f) * (u - 0.5f) * 2f; o[0] = x0 + sn(a) * l * v * v + cs(a) * ww; o[1] = h * v; o[2] = z0 + cs(a) * l * v * v - sn(a) * ww; o[3] = u; o[4] = v } } } }
    /** Une haie en fleurs, tout au fond : elle ferme le jardin quand l'œil plonge et que la clôture sort du cadre. */
    val hedge by Piece { shape {
        for (k in 0 until 26) { val row = k % 2; val x = -4.6f + 9.2f * (k / 25f); val h = 1.5f + 1.1f * row + 0.7f * rnd(k, 41); val r = 0.85f + 0.35f * rnd(k, 42); look(0x4E6E30, Mat.MOSS, 0.97f, bump = 1.2f, tile = 0.9f); paint = { px, py, pz -> blend(blend(0x37521F, 0x6F8C3A, noise(px * 5f + k, py * 5f, 3)), 0xA6AE55, ss(0.1f, 0.9f, py) * 0.6f + 0f * pz) }; keep { move(x, h - 0.7f, -6.1f - row * 0.8f); ball(r, r * 1.15f, r * 0.8f, 30) { u, v, w -> 0.93f + 0.13f * noise(u * 3f + k, v * 3f + w * 2f, 5) } } }
        paint = null; for (k in 0 until 60) { val x = -4.4f + 8.8f * rnd(k, 43); look(intArrayOf(0xF0D9C4, 0xD98A78, 0xE6B45C, 0xB493C2)[k % 4], Mat.DUST, 0.85f); keep { move(x, 0.4f + 2.9f * rnd(k, 44), -5.28f - 0.25f * rnd(k, 45)); for (q in 0..4) keep { rotZ(q * 2 * PIF / 5); move(0f, 0.055f, 0f); ball(0.045f, 0.055f, 0.03f, 8) } } }
    } }
    val daisy by Piece { shape { look(0x5E7A30, Mat.FIBRE, 0.8f); tube(floatArrayOf(0f, 0f, 0f, 0.02f, 0.12f, 0f, 0.01f, 0.26f, 0.02f), 6, 8) { 0.008f }; look(0xF4EEDF, Mat.DUST, 0.8f); keep { move(0.01f, 0.265f, 0.02f); rotX(0.35f); for (k in 0 until 11) keep { rotY(k * 2 * PIF / 11); move(0f, 0f, 0.052f); ball(0.017f, 0.006f, 0.036f, 8) }; look(0xE2AE33, Mat.DUST, 0.85f); ball(0.026f, 0.017f, 0.026f, 10) } } }
    val slab by Piece { shape { look(0x9C9384, Mat.ROCK, 0.9f, bump = 0.9f, tile = 0.7f); lathe(0f, 0f, 0.44f, 0f, 0.47f, 0.03f, 0.45f, 0.055f, 0f, 0.06f, seg = 30) { a, _ -> 0.88f + 0.16f * noise(sn(a) * 1.6f + 3f, cs(a) * 1.6f, 7) } } }
}
