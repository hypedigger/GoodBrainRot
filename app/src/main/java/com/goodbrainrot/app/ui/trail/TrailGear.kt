package com.goodbrainrot.app.ui.trail

import com.goodbrainrot.app.ui.lab.Mat
import com.goodbrainrot.app.ui.lab.Mesh
import com.goodbrainrot.app.ui.lab.Shaper
import com.goodbrainrot.app.ui.lab.blend
import com.goodbrainrot.app.ui.lab.cs
import com.goodbrainrot.app.ui.lab.mixf
import com.goodbrainrot.app.ui.lab.noise
import com.goodbrainrot.app.ui.lab.rnd
import com.goodbrainrot.app.ui.lab.sn
import com.goodbrainrot.app.ui.lab.ss
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Les machines de la piste : pas numérotés, panneau de liège, tiroirs, monte-charge, potager quadrillé, serrure à lettres. */
internal object Gear {
    private fun Shaper.wood(c: Int, r: Float = 0.62f) = look(c, Mat.WOOD, r, bump = 0.7f, tile = 0.6f)
    private fun Shaper.brass(r: Float = 0.34f, c: Int = 0xB78A45) = look(c, Mat.STEEL, r, 1f, 0.2f, 1.4f)
    private fun Shaper.iron() = look(0x4A4642, Mat.STEEL, 0.55f, 0.85f, 0.5f, 1.2f)
    private fun Shaper.black() = look(0x2A1C14, Mat.DUST, 0.95f, bump = 0.2f)
    private fun keyed(k: String, f: Shaper.() -> Unit) = Relief.mesh(k, "gear", f)

    // ------------------------------------------------------------------ les pas
    private fun Shaper.toes(k: Float) { keep { scale(k, 0.10f * k, k); ball(0.115f, 0.10f, 0.095f, 14); for (t in 0..3) keep { val a = (t - 1.5f) * 0.55f; move(sn(a) * 0.17f, 0f, cs(a) * 0.17f); ball(0.042f, 0.10f, 0.052f, 10) } } }
    /** Une empreinte de patte, à plat, les orteils vers +z. */
    val paw by Shelf.mesh { look(0xFFFFFF, Mat.DUST, 0.95f, bump = 0.2f); toes(1f) }
    val ring by Shelf.mesh { look(0xFFFFFF, Mat.DUST, 0.3f, bump = 0f); tube(FloatArray(48) { val a = (it / 3) * 2 * PIF / 16; when (it % 3) { 0 -> sn(a) * 0.20f; 1 -> 0f; else -> cs(a) * 0.20f } }, 6, 40, loop = true, flat = 0.5f) { 0.012f } }
    /** Un rond de neige tassée où une patte s'est posée. */
    val iced by Shelf.mesh { look(0xFFFFFF, Mat.DUST, 0.9f, bump = 0.7f, tile = 0.8f); paint = { x, _, z -> val r = sqrt(x * x + z * z); blend(0xFBFBF8, 0xA9BEDC, ss(0.40f, 0.56f, r)) }; lathe(0.60f, -0.02f, 0.565f, 0.055f, 0.52f, 0.095f, 0.46f, 0.110f, 0.36f, 0.100f, 0.20f, 0.096f, 0f, 0.096f, seg = 52) { a, _ -> 0.96f + 0.07f * noise(sn(a) * 2f + 3f, cs(a) * 2f, 7) } }
    val step by Shelf.mesh { look(0xBDB3A0, Mat.ROCK, 0.88f, bump = 0.8f, tile = 0.7f); paint = { x, _, z -> val r = sqrt(x * x + z * z); blend(0xCBC1AC, 0x7E8450, ss(0.42f, 0.60f, r + 0.10f * noise(x * 5f, z * 5f, 4))) }; lathe(0.60f, -0.03f, 0.59f, 0.055f, 0.55f, 0.090f, 0.48f, 0.100f, 0.25f, 0.102f, 0f, 0.102f, seg = 44) { a, _ -> 0.90f + 0.14f * noise(sn(a) * 1.6f + 3f, cs(a) * 1.6f, 7) } }

    // ------------------------------------------------------------------ le papier déchiré
    const val PAGE_W = 1.62f; const val PAGE_H = 2.04f; private const val CUT = 0.34f
    fun bandY(k: Int) = (1 - k) * (PAGE_H / 2 + CUT) / 2
    /** La déchirure au-dessus du morceau [k] (1 : la première, 2 : la seconde). */
    private fun tear(k: Int, x: Float): Float { return (if (k == 1) CUT else -CUT) + 0.13f * (noise(x * 2.3f + 5f, k * 7f, 3) - 0.5f) + 0.05f * (noise(x * 11f, k * 3f, 5) - 0.5f) }
    private fun hi(k: Int, x: Float) = if (k == 0) PAGE_H / 2 else tear(k, x)
    private fun lo(k: Int, x: Float) = if (k == 2) -PAGE_H / 2 else tear(k + 1, x)
    /** Le morceau [k] de la page où [sign] est écrit : l'encre est dans la couleur du papier, elle se déchire avec lui. */
    fun scrap(sign: String, k: Int): Mesh = keyed("scrap$sign$k") {
        val ink = Relief.runs(sign).map { q -> FloatArray(q.p.size) { q.p[it] * 1.42f } }
        fun near(x: Float, y: Float): Float { var d = 9f; for (p in ink) for (i in 0 until p.size / 2 - 1) { val ax = p[i * 2]; val ay = p[i * 2 + 1]; val bx = p[i * 2 + 2] - ax; val by = p[i * 2 + 3] - ay; val t = (((x - ax) * bx + (y - ay) * by) / max(1e-6f, bx * bx + by * by)).coerceIn(0f, 1f); d = min(d, hypot(x - ax - bx * t, y - ay - by * t)) }; return d }
        look(0xF1E4C6, Mat.FIBRE, 0.92f, bump = 0.35f, tile = 1.1f); val oy = bandY(k)
        for (side in intArrayOf(1, -1)) { paint = if (side < 0) null else { x, ly, _ -> val y = ly + oy; val e = min(hi(k, x) - y, y - lo(k, x)); val torn = if (k == 0) y - lo(k, x) else if (k == 2) hi(k, x) - y else e; val page = blend(blend(0xD9BE8C, 0xF3E8CC, ss(-0.02f, 0.12f, min(e, PAGE_W / 2 - abs(x)))), 0xFFFBF0, ss(0.05f, 0.015f, torn)); blend(0x4A2A18, page, ss(0.078f, 0.114f, near(x, y))) }
            sheet(if (side > 0) 124 else 40, if (side > 0) 54 else 8) { u, v, o -> val x = side * (u - 0.5f) * PAGE_W; val y = mixf(lo(k, x), hi(k, x), v); o[0] = x; o[1] = y - oy; o[2] = 0.05f * ss(0.55f, 1f, abs(u - 0.5f) * 2f) * (0.4f + 0.6f * noise(v * 2f, k * 3f, 2)) + side * 0.004f; o[3] = x; o[4] = y } }
    }
    /** L'empreinte plus sombre laissée dans le liège : là où va le morceau [k]. */
    fun ghost(k: Int): Mesh = keyed("ghost$k") { look(0x7A5532, Mat.CLAY, 0.98f, bump = 0.6f, tile = 0.8f); sheet(30, 4) { u, v, o -> val x = (u - 0.5f) * PAGE_W; o[0] = x; o[1] = mixf(lo(k, x) + 0.015f, hi(k, x) - 0.015f, v) - bandY(k); o[2] = 0f; o[3] = x; o[4] = o[1] } }
    val pin by Shelf.mesh { look(0xFFFFFF, Mat.DUST, 0.35f, bump = 0f); keep { rotX(PIF / 2); lathe(0f, -0.02f, 0.030f, -0.02f, 0.032f, 0.03f, 0.055f, 0.05f, 0.06f, 0.075f, 0.045f, 0.095f, 0f, 0.10f, seg = 22) } }
    private fun Shaper.cork(w: Float, y0: Float, y1: Float) { val h = y1 - y0; val cy = (y0 + y1) / 2; look(0xBE9261, Mat.CLAY, 0.97f, bump = 1f, tile = 0.9f); paint = { x, y, _ -> blend(0xC69A68, 0x9C7146, 0.55f * noise(x * 9f, y * 9f, 3) + 0.35f * noise(x * 2f, y * 2f, 6)) }; sheet(60, 60) { u, v, o -> o[0] = (u - 0.5f) * w; o[1] = y0 + v * h; o[2] = 0.055f; o[3] = o[0]; o[4] = o[1] }
        wood(0x6E4629); keep { move(0f, cy, -0.03f); box(w + 0.1f, h + 0.1f, 0.10f, 0.02f, 1) }; wood(0x8F6239); for (s in intArrayOf(-1, 1)) { keep { move(s * (w / 2 + 0.05f), cy, 0.05f); box(0.17f, h + 0.27f, 0.17f, 0.04f) }; keep { move(0f, cy + s * (h / 2 + 0.05f), 0.05f); box(w + 0.27f, 0.17f, 0.16f, 0.04f) }; keep { move(s * (w / 2 - 0.22f), y0 / 2, -0.06f); box(0.17f, y0 + 0.1f, 0.15f, 0.03f) } }; brass(); for (s in intArrayOf(-1, 1)) for (q in floatArrayOf(y0 - 0.05f, y1 + 0.05f)) keep { move(s * (w / 2 + 0.05f), q, 0.14f); ball(0.045f, 0.045f, 0.03f, 12) } }
    val corkTall by Shelf.mesh { cork(3.18f, -0.02f, 4.25f) }
    val corkWide by Shelf.mesh { cork(6.0f, 0.38f, 2.86f) }

    // ------------------------------------------------------------------ les tiroirs
    const val DRAWER = 1.06f
    val cabinet by Shelf.mesh { val w = DRAWER * 3 + 0.10f; for (s in intArrayOf(-1, 1)) { wood(0x7E5434); keep { move(0f, s * 0.415f, 0f); box(w + 0.10f, 0.09f, 0.86f, 0.025f) } }; for (k in 0..3) { wood(0x8A5E3A); keep { move((k - 1.5f) * DRAWER, 0f, 0f); box(0.09f, 0.80f, 0.80f, 0.02f) } }; black(); keep { move(0f, 0f, -0.38f); box(w, 0.80f, 0.04f, 0.01f, 1) }
        brass(); for (s in intArrayOf(-1, 1)) for (q in intArrayOf(-1, 1)) keep { move(s * (w / 2 - 0.02f), q * 0.415f, 0.43f); ball(0.032f, 0.032f, 0.02f, 10) } }
    val drawer by Shelf.mesh { val w = DRAWER - 0.13f; wood(0xB4814E); keep { move(0f, 0f, 0.345f); box(w, 0.71f, 0.07f, 0.025f) }; wood(0x9A6B40); keep { move(0f, -0.30f, -0.02f); box(w - 0.08f, 0.05f, 0.70f, 0.01f, 1) }; for (s in intArrayOf(-1, 1)) keep { move(s * (w / 2 - 0.05f), -0.06f, -0.02f); box(0.045f, 0.52f, 0.70f, 0.01f, 1) }; keep { move(0f, -0.06f, -0.35f); box(w - 0.08f, 0.52f, 0.045f, 0.01f, 1) } }
    /** Quatre pieds d'une unité, vers le bas ; un bloc de pierre pour le meuble penché. */
    val legs by Shelf.mesh { wood(0x7E5434); for (s in intArrayOf(-1, 1)) for (q in intArrayOf(-1, 1)) keep { move(s * 1.48f, -0.5f, q * 0.30f); box(0.13f, 1f, 0.13f, 0.02f, 1) } }
    val block by Shelf.mesh { wood(0x6E4629); keep { move(0f, 0.12f, 0f); box(3.1f, 0.34f, 0.62f, 0.05f) } }
    val poles by Shelf.mesh { for (s in intArrayOf(-1, 1)) { wood(0x7E5434); keep { move(s * 2.05f, 2f, 0f); rotZ(s * -0.02f); box(0.13f, 4f, 0.13f, 0.03f) } } }
    val string by Shelf.mesh { look(0xB99A66, Mat.FIBRE, 0.92f, bump = 0.9f, tile = 2.4f); tube(floatArrayOf(-2.05f, 0.12f, 0f, -1f, 0.03f, 0f, 0f, 0f, 0f, 1f, 0.03f, 0f, 2.05f, 0.12f, 0f), 8, 50) { 0.018f } }

    // ------------------------------------------------------------------ le monte-charge
    /** La cage, haute de [f] étages : tronc creux (0), puits de pierre en coupe (1), tour de tri (2). L'étage k est à la même hauteur que dans [LiftPlace]. */
    fun gap(f: Int, tall: Boolean) = if (tall) (if (f > 5) 0.56f else 0.84f) else if (f > 5) 0.285f else 0.45f
    fun shaft(skin: Int, f: Int, tall: Boolean): Mesh = keyed("shaft$skin$f$tall") {
        val gap = gap(f, tall); val base = if (tall) 0.62f else 0.44f; val top = base + gap * (f + 1); val h = top + 0.25f
        black(); keep { val hh = if (skin == 0) h + 0.33f else h; move(0f, hh / 2, -0.10f); box(0.86f, hh, 0.05f, 0.01f, 1) }
        when (skin) {
            0 -> { // le tronc, aplati, fendu sur toute sa hauteur
                for (s in intArrayOf(-1, 1)) { look(0x7A5638, Mat.FIBRE, 0.95f, bump = 0.9f, tile = 0.7f); paint = { x, y, _ -> blend(blend(0x6B4A32, 0x92704C, noise(x * 9f, y * 0.9f, 3)), 0x6F7C3C, 0.55f * ss(0.55f, 0.85f, noise(x * 2f + 4f, y * 1.4f, 8))) }
                    sheet(48, 60) { u, v, o -> val y = v * (h + 0.35f); val t = if (s > 0) u else 1f - u; val root = 0.40f * ss(0.9f, 0f, y); val x = 0.36f + t * (0.80f + root); o[0] = s * x; o[1] = y; o[2] = 0.26f * sqrt(max(0f, 1f - ((x - 0.30f) / (0.88f + root)).let { it * it })) + 0.030f * sn(x * 24f + 5f * noise(x * 2f, y * 0.7f, 2)) * ss(0f, 0.15f, t) + 0.30f * root * (1f - t) - 0.06f; o[3] = x; o[4] = y }
                    wood(0x9A6B40); keep { move(s * 0.375f, h / 2, 0.14f); box(0.07f, h, 0.20f, 0.02f, 1) } }
                paint = null; for (k in 0 until 17) { val a = (k / 16f - 0.5f) * 2f; look(0x4E6E30, Mat.MOSS, 0.97f, bump = 1.2f, tile = 0.9f); paint = { px, py, pz -> blend(blend(0x3B5A22, 0x7C9440, noise(px * 5f + k, py * 5f, 3)), 0xC9B45C, ss(0.1f, 0.9f, py) * 0.5f + 0f * pz) }; keep { move(a * 1.50f, h + 0.22f + 0.45f * (1f - a * a) + 0.22f * rnd(k, 1), 0.10f + 0.25f * rnd(k, 2)); val q = 0.40f + 0.16f * rnd(k, 3); ball(q, q * 0.85f, q * 0.8f, 26) { x, y, z -> 0.92f + 0.14f * noise(x * 3f + k, y * 3f + z * 2f, 5) } } }
            }
            1 -> { look(0x5E574C, Mat.CLAY, 0.95f, bump = 0.8f); for (s in intArrayOf(-1, 1)) keep { move(s * 0.78f, h / 2, -0.02f); box(0.78f, h, 0.34f, 0.02f, 1) }; for (s in intArrayOf(-1, 1)) { var y = 0f; var j = 0; while (y < h) { val hh = 0.24f + 0.07f * rnd(j, s + 3); for (q in 0..1) { val i = j * 4 + q + s * 100; val w = 0.40f + 0.08f * (if (j % 2 == q) 1 else -1); look(blend(0x857D70, 0xB0A692, rnd(i, 1)), Mat.ROCK, 0.92f, bump = 0.9f, tile = 0.8f); paint = { px, _, _ -> blend(blend(0x857D70, 0xB0A692, rnd(i, 1)), 0x66753C, 0.5f * rnd(i, 2) * noise(px * 5f, i * 1f, 2)) }; keep { move(s * (0.38f + (if (q == 0) w / 2 else 0.80f - (0.80f - w) / 2 - 0.0f)), y + hh / 2, 0f); box((if (q == 0) w else 0.80f - w) - 0.015f, hh - 0.015f, 0.42f + 0.06f * rnd(i, 4), 0.05f, 2) } }; y += hh; j++ } }
                paint = null; look(0x1B3C46, Mat.DUST, 0.22f, bump = 0.3f); keep { move(0f, 0.16f, -0.02f); box(0.78f, 0.32f, 0.30f, 0.01f, 1) }; look(0xF4D48A, Mat.DUST, 0.5f, bump = 0f); keep { move(0f, 0.18f, 0.135f); rotX(PIF / 2); lathe(0f, 0f, 0.12f, 0f, 0.12f, 0.006f, 0f, 0.008f, seg = 28) }
                for (s in intArrayOf(-1, 1)) { wood(0x7E5434); keep { move(s * 1.02f, h + 0.45f, 0f); box(0.13f, 1.1f, 0.13f, 0.03f) } }; for (s in intArrayOf(-1, 1)) keep { move(s * 0.60f, h + 1.18f, 0f); rotZ(-s * 0.50f); wood(0x8A6A4C, 0.8f); box(1.45f, 0.08f, 0.80f, 0.02f, 2) }; wood(0x936740); keep { move(0f, h + 0.42f, 0.05f); rotZ(PIF / 2); lathe(0f, -1.0f, 0.09f, -1.0f, 0.09f, 1.0f, 0f, 1.0f, seg = 18) } }
            else -> { for (s in intArrayOf(-1, 1)) { for (k in 0..2) { wood(blend(0x8F6239, 0xB07E4C, rnd(k, s + 5))); keep { move(s * (0.39f + 0.25f * (k + 0.5f)), h / 2, 0.02f); box(0.245f, h, 0.34f, 0.015f, 2) } }; wood(0x6E4629); keep { move(s * 1.18f, h / 2, 0.02f); box(0.12f, h + 0.05f, 0.44f, 0.03f) }; brass(); keep { move(s * 0.375f, h / 2, 0.20f); box(0.035f, h, 0.05f, 0.012f, 1) } }
                wood(0x6E4629); keep { move(0f, h + 0.06f, 0.02f); box(2.65f, 0.16f, 0.56f, 0.04f) }; keep { move(0f, 0.08f, 0.02f); box(2.6f, 0.22f, 0.54f, 0.04f) }; wood(0x8F6239); keep { move(0f, h + 0.32f, 0.02f); plate(floatArrayOf(-1.15f, -0.18f, 1.15f, -0.18f, 0.75f, 0.12f, 0f, 0.34f, -0.75f, 0.12f), 0.34f, 0.03f) }; look(0xF4ECD8, Mat.DUST, 0.3f, bump = 0.1f); keep { move(0f, h + 0.30f, 0.20f); rotX(PIF / 2); lathe(0f, 0f, 0.16f, 0f, 0.16f, 0.02f, 0f, 0.025f, seg = 30) }; brass(); keep { move(0f, h + 0.30f, 0.20f); rotX(PIF / 2); lathe(0.155f, 0f, 0.19f, 0f, 0.19f, 0.035f, 0.155f, 0.035f, seg = 30) }; iron(); keep { move(0.025f, h + 0.335f, 0.235f); rotZ(-0.6f); box(0.018f, 0.10f, 0.01f, 0.004f, 1) }; keep { move(-0.03f, h + 0.31f, 0.235f); rotZ(1.2f); box(0.018f, 0.08f, 0.01f, 0.004f, 1) } }
        }
    }
    val niche by Shelf.mesh { black(); keep { move(0f, 0f, 0.02f); box(0.42f, 0.44f, 0.04f, 0.01f, 1) }; wood(0x5E3D26); for (s in intArrayOf(-1, 1)) { keep { move(s * 0.225f, 0f, 0.05f); box(0.05f, 0.50f, 0.11f, 0.012f, 2) }; keep { move(0f, s * 0.225f, 0.05f); box(0.50f, 0.05f, 0.11f, 0.012f, 2) } } }
    /** Le petit volet ; son gond à x = 0. */
    val trap by Shelf.mesh { wood(0xC08E55); keep { move(-0.21f, 0f, 0f); box(0.41f, 0.41f, 0.035f, 0.012f, 2) }; brass(); keep { move(-0.35f, 0f, 0.025f); ball(0.025f, 0.025f, 0.022f, 10) }; iron(); for (s in intArrayOf(-1, 1)) keep { move(-0.10f, s * 0.12f, 0.02f); box(0.18f, 0.035f, 0.012f, 0.004f, 1) } }
    fun cabin(skin: Int): Mesh = keyed("cabin$skin") { when (skin) {
        1 -> { keep { move(0f, -0.12f, 0f); wood(0xA9713F); lathe(0f, -0.13f, 0.17f, -0.13f, 0.22f, 0.13f, 0.195f, 0.13f, 0.15f, -0.08f, 0f, -0.08f, seg = 30); iron(); for (y in floatArrayOf(-0.07f, 0.07f)) { val r = 0.198f + y * 0.16f; tube(FloatArray(48) { val a = (it / 3) * 2 * PIF / 16; when (it % 3) { 0 -> sn(a) * r; 1 -> y; else -> cs(a) * r } }, 6, 40, loop = true, flat = 0.5f) { 0.016f } } }; iron(); tube(floatArrayOf(-0.21f, 0f, 0f, -0.14f, 0.16f, 0f, 0f, 0.22f, 0f, 0.14f, 0.16f, 0f, 0.21f, 0f, 0f), 6, 24) { 0.012f } }
        2 -> { brass(); for (y in floatArrayOf(-0.24f, -0.10f, 0.04f)) for (s in intArrayOf(-1, 1)) { keep { move(0f, y, s * 0.13f); box(0.52f, 0.02f, 0.02f, 0.006f, 1) }; keep { move(s * 0.26f, y, 0f); box(0.02f, 0.02f, 0.28f, 0.006f, 1) } }; for (s in intArrayOf(-1, 1)) for (q in intArrayOf(-1, 1)) keep { move(s * 0.26f, -0.02f, q * 0.13f); box(0.024f, 0.48f, 0.024f, 0.006f, 1) }; wood(0x8F6239); for (y in floatArrayOf(-0.25f, 0.23f)) keep { move(0f, y, 0f); box(0.56f, 0.035f, 0.32f, 0.012f, 1) }; look(0xF1E4C6, Mat.FIBRE, 0.9f, bump = 0.3f); for (k in 0..2) keep { move(-0.06f + 0.05f * k, -0.14f + 0.03f * k, 0.02f * k); rotZ(0.2f * (k - 1)); box(0.32f, 0.19f, 0.015f, 0.004f, 1) } }
        else -> { look(0xB98C54, Mat.FIBRE, 0.9f, bump = 1f, tile = 1.3f); lathe(0f, -0.24f, 0.21f, -0.24f, 0.25f, -0.10f, 0.25f, 0f, 0.225f, 0f, 0.20f, -0.20f, 0f, -0.20f, seg = 48) { a, y -> 1f + 0.03f * sn(a * 14f + (if (((y + 0.3f) * 18f).toInt() % 2 == 0) 0f else 3.14f)) }; wood(0x7E5434); for (s in intArrayOf(-1, 1)) keep { move(s * 0.215f, 0.10f, 0f); box(0.030f, 0.26f, 0.030f, 0.008f, 1) }; keep { move(0f, 0.24f, 0f); lathe(0.28f, 0f, 0.27f, 0.03f, 0.12f, 0.10f, 0f, 0.12f, seg = 30) } } } }
    fun keys(cols: Int, rows: Int, kw: Float, kh: Float): Mesh = keyed("keys$cols$rows") { val w = (cols - 1) * kw + 1.02f; val h = (rows - 1) * kh + 1.02f; wood(0x6E4629); keep { move(0f, 0f, 0.0f); box(w + 0.12f, h + 0.12f, 0.12f, 0.05f) }; wood(0xA06D42); keep { move(0f, 0f, 0.055f); box(w, h, 0.08f, 0.03f) }; brass(); for (s in intArrayOf(-1, 1)) for (q in intArrayOf(-1, 1)) keep { move(s * (w / 2 - 0.05f), q * (h / 2 - 0.05f), 0.10f); ball(0.032f, 0.032f, 0.02f, 10) }; wood(0x7E5434); for (s in intArrayOf(-1, 1)) keep { move(s * w * 0.32f, -h / 2 - 1.5f, -0.05f); box(0.14f, 3.0f, 0.12f, 0.03f, 1) } }
    val hook by Shelf.mesh { brass(); tube(floatArrayOf(0f, 0f, 0.16f, 0f, 0.10f, 0.12f, 0f, 0.14f, 0f, 0f, 0.10f, -0.10f), 7, 20) { 0.018f }; look(0xB99A66, Mat.FIBRE, 0.92f, bump = 0.9f, tile = 2.4f); tube(floatArrayOf(0f, 0.14f, 0f, 0f, 1.2f, 0f, 0f, 3.4f, 0f), 7, 20) { 0.014f } }

    // ------------------------------------------------------------------ la carte quadrillée
    /** Le potager : un cadre de planches, des ficelles entre les cases. */
    fun plot(c: Int, rw: Int): Mesh = keyed("plot$c$rw") { look(0x5A4028, Mat.ROCK, 0.98f, bump = 1f, tile = 0.8f); keep { move(0f, -0.06f, 0f); box(c + 0.05f, 0.10f, rw + 0.05f, 0.01f, 1) }; for (s in intArrayOf(-1, 1)) { wood(0x936740); keep { move(s * (c / 2f + 0.05f), 0.05f, 0f); box(0.11f, 0.20f, rw + 0.20f, 0.025f) }; keep { move(0f, 0.05f, s * (rw / 2f + 0.05f)); box(c + 0.20f, 0.20f, 0.11f, 0.025f) } }
        look(0xD8C08C, Mat.FIBRE, 0.92f, bump = 0.9f, tile = 2.4f); for (k in 1 until c) tube(floatArrayOf(k - c / 2f, 0.17f, -rw / 2f, k - c / 2f, 0.14f, 0f, k - c / 2f, 0.17f, rw / 2f), 6, 16) { 0.014f }; for (k in 1 until rw) tube(floatArrayOf(-c / 2f, 0.17f, k - rw / 2f, 0f, 0.14f, k - rw / 2f, c / 2f, 0.17f, k - rw / 2f), 6, 16) { 0.014f } }
    /** Une case de terre, bombée, trois petites pousses. */
    val soil by Shelf.mesh { look(0x6E4C30, Mat.ROCK, 0.98f, bump = 1.2f, tile = 1.0f); paint = { x, _, z -> blend(0x5E3F28, 0x8E6A46, noise(x * 7f, z * 7f, 3)) }; sheet(22, 22) { u, v, o -> val x = (u - 0.5f) * 0.97f; val z = (0.5f - v) * 0.97f; val e = min(0.485f - abs(x), 0.485f - abs(z)); o[0] = x; o[2] = z; o[1] = 0.105f * ss(0f, 0.13f, e) + 0.045f * noise(x * 6f, z * 6f, 5) * ss(0f, 0.1f, e); o[3] = x; o[4] = z }
        paint = null; for (k in 0..2) keep { move(-0.24f + 0.25f * k, 0.12f, 0.16f - 0.17f * (k % 2)); for (q in intArrayOf(-1, 1)) { look(blend(0x6E9A3C, 0x9ABB54, rnd(k, q + 2)), Mat.FIBRE, 0.7f, bump = 0.3f); keep { rotY(k * 0.9f); rotZ(q * 0.75f); move(0f, 0.075f, 0f); ball(0.030f, 0.075f, 0.014f, 12) } } } }
    val hole by Shelf.mesh { look(0x2C1C12, Mat.ROCK, 0.98f, bump = 0.6f, tile = 0.8f); paint = { x, _, z -> blend(0x22140C, 0x5E3F28, ss(0.22f, 0.40f, sqrt(x * x + z * z))) }; sheet(40, 6) { u, v, o -> val a = -u * 2 * PIF; val r = v * 0.40f * (0.92f + 0.14f * noise(sn(a) * 2f + 3f, cs(a) * 2f, 5)); o[0] = sn(a) * r; o[1] = 0.03f * v; o[2] = cs(a) * r; o[3] = o[0]; o[4] = o[2] } }
    val heap by Shelf.mesh { look(0x6E4C30, Mat.ROCK, 0.98f, bump = 1.2f, tile = 1.0f); paint = { x, y, z -> blend(0x5E3F28, 0x8E6A46, noise(x * 9f + y * 3f, z * 9f, 3)) }; ball(0.20f, 0.13f, 0.16f, 20) { x, y, z -> 0.82f + 0.34f * noise(x * 3f + 3f, z * 3f + y, 4) } }
    /** Le meuble à livres, une case par carré de la carte. */
    fun shelves(c: Int, rw: Int, sx: Float, sy: Float): Mesh = keyed("shelves$c$rw$sx$sy") { val w = c * sx; val h = rw * sy; black(); keep { move(0f, 0f, -0.42f); box(w, h, 0.05f, 0.01f, 1) }; for (k in 0..c) { wood(0x7E5434); keep { move(k * sx - w / 2, 0f, -0.10f); box(0.075f, h + 0.08f, 0.66f, 0.018f) } }; for (k in 0..rw) { wood(0x8F6239); keep { move(0f, k * sy - h / 2, -0.10f); box(w + 0.10f, 0.075f, 0.68f, 0.018f) } }
        wood(0x6E4629); for (s in intArrayOf(-1, 1)) keep { move(s * (w / 2 + 0.10f), -0.4f, -0.12f); box(0.16f, h + 1.3f, 0.72f, 0.035f) }; keep { move(0f, h / 2 + 0.13f, -0.10f); box(w + 0.5f, 0.17f, 0.80f, 0.04f) }; keep { move(0f, -h / 2 - 0.35f, -0.13f); box(w + 0.1f, 0.62f, 0.62f, 0.03f) } }
    /** Cinq livres debout, serrés : ils sortent ensemble quand on les tire. */
    fun books(k: Int): Mesh = keyed("books$k") { val col = intArrayOf(0x7C2F2A, 0x2F5264, 0xB98A3C, 0x47633E, 0x6B4560, 0x9A5A34, 0x35566E); var x = -0.42f; for (q in 0..4) { val i = k * 9 + q; val w = 0.13f + 0.06f * rnd(i, 1); val h = 0.60f + 0.22f * rnd(i, 2); val c = col[(rnd(i, 3) * 7).toInt()]; keep { move(x + w / 2, -0.445f + h / 2, 0f); look(c, Mat.FIBRE, 0.72f, bump = 0.7f, tile = 1.1f); box(w * 0.95f, h, 0.42f, 0.025f, 2); brass(0.4f, 0xC9A052); for (s in intArrayOf(-1, 1)) keep { move(0f, s * h * 0.34f, 0.212f); box(w * 0.93f, 0.018f, 0.006f, 0.002f, 1) } }; x += w + 0.004f } }
    val tab by Shelf.mesh { look(0xEAD4AA, Mat.WOOD, 0.7f, bump = 0.5f, tile = 0.8f); val w = 0.31f; val q = 0.09f; plate(floatArrayOf(-w + q, -w, w - q, -w, w, -w + q, w, w - q, w - q, w, -w + q, w, -w, w - q, -w, -w + q), 0.07f, 0.018f); brass(); for (s in intArrayOf(-1, 1)) keep { move(s * 0.23f, 0.23f, 0.036f); ball(0.020f, 0.020f, 0.012f, 8) } }
    /** La carte de papier, quadrillée. */
    val chart by Shelf.mesh { look(0xF1E4C6, Mat.FIBRE, 0.92f, bump = 0.35f, tile = 1.1f); paint = { x, y, _ -> val e = max(abs(x) / 0.72f, abs(y) / 0.46f); val gx = abs(((x + 9f) % 0.24f) - 0.12f); val gy = abs(((y + 9f) % 0.24f) - 0.12f); blend(blend(0xF3E8CC, 0xCFAE78, 0.8f * ss(0.86f, 1.02f, e)), 0xA8BCC4, 0.55f * ss(0.106f, 0.12f, max(gx, gy))) }
        for (side in intArrayOf(1, -1)) sheet(72, 46) { u, v, o -> val a = (u - 0.5f) * 2f; o[0] = side * a * 0.72f; o[1] = (v - 0.5f) * 0.92f; o[2] = 0.03f * a * a + side * 0.004f; o[3] = u; o[4] = v }; paint = null; brass(0.3f, 0xC79A4E); for (s in intArrayOf(-1, 1)) keep { move(s * 0.62f, 0.38f, 0.04f); ball(0.036f, 0.036f, 0.025f, 12) } }
    val spade by Shelf.mesh { wood(0xA9713F); tube(floatArrayOf(0f, 0f, 0f, 0f, 0.45f, 0f, 0f, 0.95f, 0f), 10, 10) { 0.032f }; keep { move(0f, 0.98f, 0f); rotZ(PIF / 2); lathe(0f, -0.13f, 0.035f, -0.13f, 0.04f, 0f, 0.035f, 0.13f, 0f, 0.13f, seg = 14) }; look(0x7F8C8E, Mat.STEEL, 0.42f, 0.9f, 0.4f, 1f); keep { move(0f, -0.18f, 0f); plate(floatArrayOf(-0.15f, 0.20f, -0.16f, -0.06f, -0.09f, -0.20f, 0f, -0.26f, 0.09f, -0.20f, 0.16f, -0.06f, 0.15f, 0.20f), 0.03f, 0.01f) }; keep { move(0f, 0.05f, 0f); lathe(0.045f, -0.06f, 0.05f, 0f, 0.042f, 0.12f, seg = 14) } }

    // ------------------------------------------------------------------ la serrure à lettres
    fun board(n: Int, p: Float): Mesh = keyed("board$n$p") { val w = n * p + 0.30f; wood(0x6E4629); keep { move(0f, 0f, -0.16f); box(w, 1.18f, 0.16f, 0.05f) }; wood(0xA06D42); for (s in intArrayOf(-1, 1)) { keep { move(0f, s * 0.47f, 0.02f); box(w - 0.06f, 0.22f, 0.26f, 0.04f) } }; for (k in 0..n) keep { move((k - n / 2f) * p, 0f, 0.02f); box(if (k == 0 || k == n) 0.24f else p - 0.62f, 0.76f, 0.25f, 0.03f) }; black(); keep { move(0f, 0f, -0.06f); box(w - 0.2f, 0.74f, 0.03f, 0.01f, 1) }
        brass(); for (k in 0 until n) keep { val x = (k - (n - 1) / 2f) * p; move(x, 0f, 0.15f); for (s in intArrayOf(-1, 1)) { keep { move(s * 0.325f, 0f, 0f); box(0.028f, 0.68f, 0.03f, 0.008f, 1) }; keep { move(0f, s * 0.335f, 0f); box(0.67f, 0.028f, 0.03f, 0.008f, 1) } } }; for (s in intArrayOf(-1, 1)) for (q in intArrayOf(-1, 1)) keep { move(s * (w / 2 - 0.09f), q * 0.47f, 0.16f); ball(0.038f, 0.038f, 0.024f, 12) } }
    val trestle by Shelf.mesh { wood(0x7E5434); for (s in intArrayOf(-1, 1)) keep { move(s * 1.25f, -1.0f, -0.12f); box(0.16f, 2.3f, 0.15f, 0.03f) } }
    /** L'établi des cubes ; son dessus est à zéro. */
    val bench by Shelf.mesh { wood(0x9A6B40); keep { move(0f, -0.05f, 0f); box(3.9f, 0.10f, 0.95f, 0.03f) }; wood(0x7E5434); keep { move(0f, -0.17f, 0.36f); box(3.7f, 0.16f, 0.08f, 0.02f) }; for (s in intArrayOf(-1, 1)) for (q in intArrayOf(-1, 1)) keep { move(s * 1.75f, -0.75f, q * 0.34f); box(0.14f, 1.4f, 0.14f, 0.03f, 1) } }
    val cube by Shelf.mesh { look(0xE6CCA0, Mat.WOOD, 0.62f, bump = 0.5f, tile = 0.7f); box(0.60f, 0.60f, 0.52f, 0.07f, 4) }
    /** Une bande de papier longue de quatre lettres. */
    val strip by Shelf.mesh { look(0xF1E4C6, Mat.FIBRE, 0.92f, bump = 0.35f, tile = 1.1f); paint = { x, y, _ -> blend(0xF3E8CC, 0xCFAE78, 0.8f * ss(0.86f, 1.02f, max(abs(x) / 1.12f, abs(y) / 0.42f))) }; for (side in intArrayOf(1, -1)) sheet(40, 14) { u, v, o -> val a = (u - 0.5f) * 2f; o[0] = side * a * 1.12f; o[1] = (v - 0.5f) * 0.84f; o[2] = 0.03f * a * a + side * 0.004f; o[3] = o[0]; o[4] = o[1] } }
    val lace by Shelf.mesh { look(0xB99A66, Mat.FIBRE, 0.92f, bump = 0.9f, tile = 2.4f); for (s in intArrayOf(-1, 1)) tube(floatArrayOf(s * 0.62f, -0.04f, 0.04f, s * 0.60f, 1.0f, 0f, s * 0.58f, 2.6f, 0f), 7, 16) { 0.014f }; brass(); for (s in intArrayOf(-1, 1)) keep { move(s * 0.62f, -0.06f, 0.05f); ball(0.04f, 0.04f, 0.025f, 12) } }
}
