package com.goodbrainrot.app.ui.broom

import com.goodbrainrot.app.ui.toybox.Sculpt
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// ===========================================================================
// « Balai volant » — les objets de l'école, sculptés au lancement. Ici : ce qui sert partout, la grande bibliothèque et les
// couloirs aux escaliers. (La cave, la forêt et le ciel : BroomWilds.)
//
// Un obstacle a son origine à la pointe tournée vers le passage : ce qui vient d'en bas descend sous y = 0, ce qui pend monte.
// ===========================================================================
internal object Props {
    const val OAK = 0x6E452A; const val DARK = 0x4A2C1C; const val BRASS = 0xA87A35; const val IRON = 0x34343C; const val PAGE = 0xE6D3A8; const val STONE = 0x8E8A94
    /** Reliures : des rouges, des verts, des bleus éteints, des bruns, un peu d'ocre. */
    val BIND = intArrayOf(0x7A2E27, 0x2E4A44, 0x2F3E63, 0x6B4526, 0x8C5F28, 0x52304A, 0x3D5531, 0x93402C, 0x34556B, 0x574033, 0xA9803F, 0x23303F)

    // ------------------------------------------------------------------ briques communes
    /** Un livre couché, fermé, tranche vers +z : demi-longueur, demi-largeur, épaisseur ; posé sur y = 0. */
    private fun Loom.tome(hx: Float, hz: Float, h: Float, c: Int, sd: Int) {
        ink(c, Tex.PAPER, 0.7f, 0.28f); box(0f, h - 0.022f, 0f, hx, 0.022f, hz, 0.014f); box(0f, 0.022f, 0f, hx, 0.022f, hz, 0.014f); ink(Loom.mix(PAGE, 0xC9B07C, rnd(sd, 2)), Tex.WOOD, 0.35f, 0.05f); box(0.02f, h * 0.5f, 0f, hx - 0.05f, h * 0.5f - 0.03f, hz - 0.045f, 0.006f, along = 0)
        // le dos arrondi et ses nerfs dorés
        ink(c, Tex.PAPER, 0.7f, 0.30f); val r = h * 0.5f; sheet(5, 1, h * 1.5f, hz * 2f) { u, w, o -> val a = PIF * (u - 0.5f); o[0] = -hx + 0.03f - 0.38f * r * cs(a) - 0.01f; o[1] = r + r * sn(a); o[2] = (0.5f - w) * hz * 2f }
        ink(0xC79A4B, Tex.PLASTER, 0.5f, 0.5f); for (k in intArrayOf(-2, -1, 1, 2)) sheet(4, 1, h, 0.05f) { u, w, o -> val a = PIF * (u - 0.5f) * 0.86f; o[0] = -hx + 0.012f - 0.40f * r * cs(a) - 0.008f; o[1] = r + r * sn(a); o[2] = k * hz * 0.30f + (0.5f - w) * 0.035f }
    }
    /** Une bougie : cire, coulures, mèche. L'origine est le bas ; la flamme est à [h] + 0,07. */
    fun Loom.candle(r: Float, h: Float, sd: Int) {
        val wax = 0xEBD9B4; dye = { _, y, _, c -> if (c == wax) Loom.mix(0xC9AC7E, 0xFFE9BE, step01(h * 0.1f, h, y)) else c }; ink(wax, Tex.PLASTER, 0.6f, 0.45f, glow = 0.055f); lathe(12, r * 0.98f, 0f, r, h * 0.5f, r * 0.97f, h - 0.02f, r * 0.80f, h + 0.006f, r * 0.45f, h - 0.012f, 0f, h - 0.018f, wob = 0.035f)
        for (i in 0 until 4) { val a = i * 1.7f + sd; val l = h * (0.18f + 0.45f * rnd(sd + i, 3)); tube(floatArrayOf(sn(a) * r * 0.95f, h - 0.008f, cs(a) * r * 0.95f, sn(a) * r * 1.02f, h - l * 0.5f, cs(a) * r * 1.02f, sn(a) * r * 1.0f, h - l, cs(a) * r * 1.0f), 5) { t -> r * (0.15f + 0.12f * t) } }
        dye = null; ink(0x2A1C14, Tex.PLASTER, 1f, 0.1f); tube(floatArrayOf(0f, h - 0.02f, 0f, 0.004f, h + 0.02f, 0f, 0.012f, h + 0.045f, 0f), 4) { 0.007f }
    }
    fun Loom.chain(y0: Float, y1: Float) { ink(IRON, Tex.PLASTER, 0.5f, 0.5f); var y = y0; var i = 0; while (y < y1) { at(0f, y, 0f, ay = if (i % 2 == 0) 0f else 90f) { val r = FloatArray(27); for (k in 0..8) { val a = k / 8f * 2f * PIF; r[k * 3] = 0.045f * cs(a); r[k * 3 + 1] = 0.075f * sn(a) }; tube(r, 4, cap = false) { 0.013f } }; y += 0.115f; i++ } }
    fun Loom.rope(y0: Float, y1: Float, r: Float = 0.026f) { ink(0x9C7E50, Tex.CLOTH, 0.10f, 0.05f); tube(floatArrayOf(0f, y0, 0f, 0f, lerp(y0, y1, 0.33f), 0f, 0f, lerp(y0, y1, 0.66f), 0f, 0f, y1, 0f), 6, cap = false) { r } }

    // ------------------------------------------------------------------ partout
    val candle = Kind("candle", farAt = 9f) { candle(0.075f, 0.42f, 1) }
    val candleBig = Kind("candle2", farAt = 9f) { candle(0.12f, 0.62f, 5) }
    val star = Kind("star", cast = false, farAt = 7f) { val st = FloatArray(20); for (i in 0..9) { val a = PIF / 2f + i * PIF / 5f; val r = if (i % 2 == 0) 0.25f else 0.125f; st[i * 2] = cs(a) * r; st[i * 2 + 1] = sn(a) * r }; ink(0xFFC652, Tex.PLASTER, 0.8f, 0.45f, glow = 0.16f, tint = 1f)
        // étoile bombée : le milieu est épais, les branches s'amincissent
        for (g in intArrayOf(1, -1)) for (i in 0..9) { val j = (i + 1) % 10; val ax = st[i * 2]; val ay = st[i * 2 + 1]; val bx = st[j * 2]; val by = st[j * 2 + 1]; val h = 0.125f * g; val nx = (ay - by) * 0f + (by - ay) * h; val ny = (ax - bx) * h; val nz = ax * by - ay * bx; val l = sqrt(nx * nx + ny * ny + nz * nz) * (if (nz * g < 0f) -1f else 1f); val a = v(0f, 0f, h, nx / l * 0.4f, ny / l * 0.4f, nz / l, 0f, 0f); val b = v(ax, ay, 0f, nx / l, ny / l, nz / l, ax, ay); val c = v(bx, by, 0f, nx / l, ny / l, nz / l, bx, by); if (g > 0) tri(a, b, c) else tri(a, c, b) } }

    /** Une arche de pouvoir, teintée de sa couleur : un anneau de lumière tressé, autour de x. Rayon 1. */
    val arch = Kind("arch", cast = false, farAt = 999f) { for (g in 0..1) { ink(0xFFF6E6, Tex.PLASTER, 0.6f, 0.4f, glow = 0.42f, tint = 1f); val r = FloatArray(65 * 3); for (i in 0..64) { val a = i / 64f * 2f * PIF; val k = a * 9f + g * PIF; val rr = 1f + 0.035f * cs(k); r[i * 3] = 0.035f * sn(k); r[i * 3 + 1] = rr * cs(a); r[i * 3 + 2] = rr * sn(a) }; tube(r, 6, cap = false) { 0.022f } } }
    /** La marque du record : une bannière de toile bleu nuit, bord doré, étoile cousue. L'origine est la barre du haut. */
    val banner = Kind("banner", bend = 2, farAt = 999f) { ink(BRASS, Tex.PLASTER, 0.5f, 0.6f); at(0f, 0f, -0.95f, ax = 90f) { lathe(8, 0f, -0.08f, 0.07f, -0.02f, 0.035f, 0.03f, 0.035f, 1.87f, 0.07f, 1.92f, 0f, 1.98f) }; for (z in floatArrayOf(-0.7f, 0.7f)) tube(floatArrayOf(0f, 0f, z, 0f, 8f, z * 0.6f), 5, cap = false) { 0.018f }
        flex = { _, y, _ -> (-y / 2.6f).coerceIn(0f, 1f) }; dye = { _, y, z, c -> val edge = 0.80f - abs(z); val low = y + 2.55f - 0.62f * abs(z) / 0.8f; if (edge < 0.07f || low < 0.10f) 0xD9A54A else c }; ink(0x2B3A6B, Tex.CLOTH, 0.6f, 0.06f); sheet(2 * 14, 26, 1.6f, 2.5f, both = true) { u, w, o -> o[2] = (0.5f - u) * 1.6f; o[1] = -w * (2.55f - 0.62f * abs(o[2]) / 0.8f); o[0] = 0.05f * sn(o[2] * 7f) * w }; dye = null
        val st = FloatArray(20); for (i in 0..9) { val a = PIF / 2f + i * PIF / 5f; val r = if (i % 2 == 0) 0.46f else 0.22f; st[i * 2] = cs(a) * r; st[i * 2 + 1] = sn(a) * r }; ink(0xF5C45A, Tex.CLOTH, 0.4f, 0.1f, glow = 0.12f); for (g in intArrayOf(-1, 1)) at(g * 0.05f, -1.02f, 0f, ay = 90f * g) { cutout(st, 0.03f, 0.012f) } }

    // ------------------------------------------------------------------ la grande bibliothèque
    /** Une rangée de livres debout, dos vers nous, sur une planche large de [w]. */
    private fun Loom.row(w: Float, room: Float, sd: Int) {
        var x = -w / 2f; var i = sd * 57
        while (x < w / 2f - 0.05f) {
            i++; val k = rnd(i, 1)
            if (k < 0.045f) { x += 0.10f + 0.22f * rnd(i, 2); continue }                                        // un trou
            if (k < 0.085f && x < w / 2f - 0.7f) { var y = 0f; for (n in 0..(1 + (rnd(i, 4) * 3).toInt())) { val h = 0.07f + 0.05f * rnd(i + n, 5); val l = 0.27f + 0.05f * rnd(i + n, 6); ink(BIND[(rnd(i + n, 7) * BIND.size).toInt()], Tex.PAPER, 0.6f, 0.3f, tint = 0.25f); box(x + 0.32f + 0.03f * rnd(n, i), y + h / 2f, -0.02f, l, h / 2f, 0.20f, 0.012f); y += h }; x += 0.68f; continue }   // une pile couchée
            val t = 0.055f + 0.085f * rnd(i, 3) * rnd(i, 13) * 2f; val h = min(room - 0.05f, room * (0.60f + 0.33f * rnd(i / 5, 8) + 0.06f * rnd(i, 9))); val d = 0.05f * rnd(i, 10); val c = BIND[(rnd(i / 3 + sd, 11) * 0.6f * BIND.size + rnd(i, 12) * 0.4f * BIND.size).toInt()]; val lean = if (rnd(i, 14) < 0.05f) 0.13f * h else 0f
            book(x, x + t, h, d, c, lean, i); x += t + 0.004f + lean
        }
    }
    /** Un livre debout : seulement ce qu'on en voit, le dos bombé, le dessus et un bout des plats. */
    private fun Loom.book(x0: Float, x1: Float, h: Float, d: Float, c: Int, lean: Float, i: Int) {
        ink(Loom.mul(c, 0.80f + 0.45f * rnd(i, 21)), Tex.PAPER, 0.55f, 0.30f, tint = 0.25f); val z = 0.20f - d; val m = (x0 + x1) / 2f; val b = min(0.03f, (x1 - x0) * 0.35f); fun lx(y: Float) = lean * (y / h)
        val a = IntArray(8); for (j in 0..1) { val y = h * j; val sh = if (j == 0) 0.45f else 1f; a[j * 4] = v(x0 + lx(y), y, z - 0.012f, -0.75f, 0f, 0.66f, y, 0f, sh * 0.72f); a[j * 4 + 1] = v(m - (m - x0) * 0.45f + lx(y), y, z + b * 0.8f, -0.32f, 0f, 0.95f, y, 0.03f, sh); a[j * 4 + 2] = v(m + (m - x0) * 0.45f + lx(y), y, z + b * 0.8f, 0.32f, 0f, 0.95f, y, 0.06f, sh); a[j * 4 + 3] = v(x1 + lx(y), y, z - 0.012f, 0.75f, 0f, 0.66f, y, 0.09f, sh * 0.72f) }
        for (k in 0..2) quad(a[k], a[k + 1], a[k + 5], a[k + 4])
        val q = lx(h); ink(Loom.mix(PAGE, c, 0.35f), Tex.WOOD, 0.3f, 0.05f); quad(v(x0 + q, h, z, 0f, 1f, 0f, 0f, 0f, 0.7f), v(x1 + q, h, z, 0f, 1f, 0f, 0.1f, 0f, 0.7f), v(x1 + q, h, z - 0.32f, 0f, 1f, 0f, 0.1f, 0.3f, 0.2f), v(x0 + q, h, z - 0.32f, 0f, 1f, 0f, 0f, 0.3f, 0.2f))
        // les plats, vus quand le voisin est plus petit ou qu'il manque
        ink(Loom.mul(c, 0.8f), Tex.PAPER, 0.55f, 0.2f, tint = 0.25f); quad(v(x1, 0f, z - 0.3f, 1f, 0f, 0f, 0f, 0f, 0.15f), v(x1 + q, h, z - 0.3f, 1f, 0f, 0f, h, 0f, 0.3f), v(x1 + q, h, z, 1f, 0f, 0f, h, 0.3f, 0.9f), v(x1, 0f, z, 1f, 0f, 0f, 0f, 0.3f, 0.5f)); quad(v(x0, 0f, z - 0.3f, -1f, 0f, 0f, 0f, 0f, 0.15f), v(x0, 0f, z, -1f, 0f, 0f, 0f, 0.3f, 0.5f), v(x0 + q, h, z, -1f, 0f, 0f, h, 0.3f, 0.9f), v(x0 + q, h, z - 0.3f, -1f, 0f, 0f, h, 0f, 0.3f))
        if (rnd(i, 17) < 0.6f) { ink(0xC9A057, Tex.PLASTER, 0.5f, 0.55f); for (y in floatArrayOf(0.14f, 0.20f, 0.80f)) { val y0 = h * y; val y1 = y0 + 0.018f; val e = 0.004f; quad(v(m - (m - x0) * 0.5f + lx(y0), y0, z + b * 0.8f + e, -0.2f, 0f, 1f, 0f, 0f), v(m + (m - x0) * 0.5f + lx(y0), y0, z + b * 0.8f + e, 0.2f, 0f, 1f, 0.1f, 0f), v(m + (m - x0) * 0.5f + lx(y1), y1, z + b * 0.8f + e, 0.2f, 0f, 1f, 0.1f, 0.02f), v(m - (m - x0) * 0.5f + lx(y1), y1, z + b * 0.8f + e, -0.2f, 0f, 1f, 0f, 0.02f)) } }
    }
    const val CASE_W = 4.6f; const val CASE_H = 6.3f
    /** Une travée de rayonnages : montants tournés, corniche, sept planches pleines. L'origine est au sol, au milieu ; le devant est à z = 0. */
    private fun Loom.shelves(sd: Int) {
        val w = CASE_W; val h = CASE_H; ink(OAK, Tex.WOOD, 1.7f, 0.34f); for (g in intArrayOf(-1, 1)) { box(g * (w / 2f - 0.14f), h / 2f, -0.27f, 0.14f, h / 2f, 0.31f, 0.03f); box(g * (w / 2f - 0.14f), 0.30f, 0.05f, 0.19f, 0.30f, 0.10f, 0.03f); at(g * (w / 2f - 0.14f), 0.62f, 0.07f) { lathe(10, 0.10f, 0f, 0.10f, 0.05f, 0.065f, 0.09f, 0.075f, 0.5f, 0.080f, 2.4f, 0.070f, 4.6f, 0.06f, 4.75f, 0.10f, 4.80f, 0.10f, 4.88f) } }
        // corniche à trois moulures, plinthe
        box(0f, h - 0.10f, -0.16f, w / 2f + 0.02f, 0.10f, 0.44f, 0.03f); box(0f, h - 0.27f, -0.20f, w / 2f, 0.075f, 0.38f, 0.03f); ink(DARK, Tex.WOOD, 1.7f, 0.3f); box(0f, h + 0.05f, -0.14f, w / 2f + 0.06f, 0.055f, 0.50f, 0.03f); box(0f, 0.16f, -0.20f, w / 2f, 0.16f, 0.30f, 0.03f)
        ink(0x24140D, Tex.WOOD, 1.7f, 0.1f); ao = 0.5f; quad(v(-w / 2f, 0.2f, -0.50f, 0f, 0f, 1f, 0f, 0f), v(w / 2f, 0.2f, -0.50f, 0f, 0f, 1f, 4f, 0f), v(w / 2f, h - 0.3f, -0.50f, 0f, 0f, 1f, 4f, 6f), v(-w / 2f, h - 0.3f, -0.50f, 0f, 0f, 1f, 0f, 6f)); ao = 1f
        val n = 7; val y0 = 0.36f; val dy = (h - 0.72f - y0) / n
        for (i in 0 until n) { val y = y0 + i * dy; ink(OAK, Tex.WOOD, 1.7f, 0.34f); shade = { _, q, z -> if (z < -0.02f && q > y) 0.35f else 1f }; box(0f, y - 0.03f, -0.22f, w / 2f - 0.26f, 0.032f, 0.29f, 0.012f); shade = null; at(0f, y + 0.003f, -0.18f) { row(w - 0.62f, dy - 0.075f, sd * 10 + i) } }
    }
    val case1 = Kind("case1", farAt = 15f) { shelves(1) }
    val case2 = Kind("case2", farAt = 15f) { shelves(2) }
    /** Le parquet : des lames de longueurs et de tons variés, entre z = -14 et z = 7, sur 8 de long. */
    val parquet = Kind("parquet", cast = false, farAt = 15f) { var i = 0; var z = -14f; while (z < 7f) { var x = -4f - 1.6f * rnd(i, 1); while (x < 4f) { i++; val l = 1.6f + 1.4f * rnd(i, 2); val a = max(x, -4f); val b = min(x + l, 4f); if (b > a) { ink(Loom.mul(0x6B4229, 0.72f + 0.5f * rnd(i, 3)), Tex.WOOD, 1.5f, 0.52f); box((a + b) / 2f, -0.05f, z + 0.21f, (b - a) / 2f - 0.004f, 0.05f, 0.205f, 0.012f, along = 0) }; x += l }; z += 0.42f } }
    /** Le long tapis usé, frangé, sous le vol. */
val rug = Kind("rug", farAt = 999f) {
        // chaque bande du zigzag est une nappe taillée en biais : ses bords sont droits, quelle que soit la distance
        val band = floatArrayOf(0f, 0.36f, 0.44f, 0.56f, 0.64f, 1f); val col = intArrayOf(0x7C2A2B, 0x1F2B45, 0xB88A3E, 0x1F2B45, 0x7C2A2B)
        for (g in intArrayOf(-1, 1)) { for (k in 0 until 6) for (b in 0..4) { ink(col[b], Tex.CLOTH, 0.55f, 0.05f); sheet(1, 4, 0.7f, 0.95f, flip = g > 0) { u, w, o -> val z = w * 0.95f; o[0] = -4f + (k + lerp(band[b], band[b + 1], u) - z * 0.7f) / 0.75f; o[1] = 0.022f; o[2] = z * g } }
            var z = 0.95f; for ((c, l) in listOf(0x1F2B45 to 0.10f, 0xB88A3E to 0.10f, 0x1F2B45 to 0.10f)) { val z0 = z; ink(c, Tex.CLOTH, 0.55f, 0.05f); sheet(8, 1, 8f, l, flip = g > 0) { u, w, o -> o[0] = (u - 0.5f) * 8f; o[1] = 0.022f; o[2] = g * (z0 + w * l) }; z += l } } }
    /** Le plafond à caissons, 8 de long : poutres sombres, une rosace dorée au milieu de chaque case. */
    val ceiling = Kind("ceiling", cast = false, farAt = 17f) { ink(0x3B281E, Tex.WOOD, 2f, 0.2f); quad(v(-4f, 0f, -14f, 0f, -1f, 0f, 0f, 0f), v(4f, 0f, -14f, 0f, -1f, 0f, 8f, 0f), v(4f, 0f, 7f, 0f, -1f, 0f, 8f, 21f), v(-4f, 0f, 7f, 0f, -1f, 0f, 0f, 21f)); ink(OAK, Tex.WOOD, 1.7f, 0.3f); for (x in floatArrayOf(-3f, -1f, 1f, 3f)) box(x, -0.16f, -3.5f, 0.13f, 0.17f, 10.5f, 0.03f); var z = -13f; while (z < 7f) { box(0f, -0.22f, z, 4f, 0.24f, 0.18f, 0.03f); z += 2.5f }
        ink(BRASS, Tex.PLASTER, 0.5f, 0.5f); for (i in 0..3) for (j in 0..7) at(-3f + 2f * i + 1f, -0.02f, -11.75f + 2.5f * j, ax = 180f) { lathe(10, 0.24f, 0f, 0.22f, 0.04f, 0.10f, 0.05f, 0.08f, 0.10f, 0f, 0.11f) } }
    /** La galerie du haut : plancher et balustres tournés, large d'une travée. */
    val gallery = Kind("gallery", farAt = 14f) {
        val w = CASE_W + 0.02f; ink(DARK, Tex.WOOD, 1.6f, 0.35f); box(0f, 0.10f, 0.45f, w / 2f, 0.10f, 0.62f, 0.03f); box(0f, -0.05f, 1.02f, w / 2f, 0.05f, 0.06f, 0.02f); box(0f, 1.12f, 0.98f, w / 2f, 0.05f, 0.085f, 0.03f); box(0f, 0.27f, 0.98f, w / 2f, 0.035f, 0.06f, 0.02f)
        ink(OAK, Tex.WOOD, 0.9f, 0.4f); for (i in 0 until 15) at(-w / 2f + (i + 0.5f) * w / 15f, 0.29f, 0.98f) { lathe(8, 0.030f, 0f, 0.030f, 0.07f, 0.020f, 0.09f, 0.050f, 0.26f, 0.036f, 0.38f, 0.018f, 0.46f, 0.030f, 0.52f, 0.022f, 0.60f, 0.032f, 0.72f, 0.032f, 0.80f) }
        for (g in intArrayOf(-1, 1)) { at(g * w / 2f, 0f, 0.98f) { box(0f, 0.66f, 0f, 0.08f, 0.62f, 0.08f, 0.02f); lathe(10, 0.08f, 1.26f, 0.10f, 1.30f, 0.045f, 1.34f, 0.09f, 1.43f, 0.06f, 1.52f, 0f, 1.54f) }; tube(Loom.curve(8, g * (w / 2f - 0.1f), -0.95f, 0.02f, g * (w / 2f - 0.1f), -0.45f, 0.22f, g * (w / 2f - 0.1f), -0.02f, 0.80f), 7) { 0.055f } }
    }
    /** Une haute fenêtre en arc, au fond : le mur de pierre autour, les petits carreaux qui luisent de lune. 6 de large, 14 de haut. */
    val window = Kind("window", cast = false, farAt = 999f) {
        val hw = 1.35f; val top = 7.2f; val low = 1.6f; fun arch(x: Float) = top + 2.6f * sqrt(max(0f, 1f - (x / hw) * (x / hw))).let { it * 0.6f + 0.4f * (1f - abs(x / hw)) }
        ink(0x6F7284, Tex.BLOCKS, 2.6f, 0.2f); fun wall(x0: Float, x1: Float, y0: (Float) -> Float, y1: Float, k: Int) = sheet(k, 1, x1 - x0, 8f) { u, w, o -> val x = lerp(x0, x1, u); o[0] = x; o[1] = lerp(y0(x), y1, w); o[2] = 0f }
        // (la trame des pierres suit la place, pas la nappe)
        fun face(x0: Float, x1: Float, y0: (Float) -> Float, y1: (Float) -> Float, k: Int) { var p = -1; for (i in 0..k) { val x = lerp(x0, x1, i / k.toFloat()); val a = v(x, y0(x), 0f, 0f, 0f, 1f, x, y0(x)); val b = v(x, y1(x), 0f, 0f, 0f, 1f, x, y1(x)); if (p >= 0) quad(p, a, b, p + 1); p = a } }
        face(-3f, -hw, { 0f }, { 14f }, 2); face(hw, 3f, { 0f }, { 14f }, 2); face(-hw, hw, { 0f }, { low }, 1); face(-hw, hw, { arch(it) }, { 14f }, 16)
        ink(0xB0AFBE, Tex.STONE, 1.2f, 0.25f); val rim = ArrayList<Float>(); rim += listOf(-hw, low, 0.05f, -hw, top * 0.5f, 0.05f); for (i in 0..14) { val x = lerp(-hw, hw, i / 14f); rim += listOf(x, arch(x), 0.05f) }; rim += listOf(hw, top * 0.5f, 0.05f, hw, low, 0.05f); tube(rim.toFloatArray(), 7) { 0.13f }; box(0f, low - 0.08f, 0.14f, hw + 0.25f, 0.10f, 0.24f, 0.04f)
        // la verrière : elle porte la lumière du dehors, plus vive en haut
        dye = { _, y, _, _ -> Loom.mix(0x5C7FC4, 0xBFD8FF, step01(1.6f, 9f, y)) }; ink(0x86A6E0, Tex.PLASTER, 2.2f, 0.6f, glow = 0.30f); face(-hw, hw, { low }, { arch(it) }, 12); dye = null
        ink(0x23222B, Tex.PLASTER, 0.6f, 0.3f); for (x in floatArrayOf(-0.45f, 0.45f)) box(x, (low + arch(x)) / 2f, 0.03f, 0.032f, (arch(x) - low) / 2f, 0.03f, 0.01f); var y = low + 0.75f; while (y < top + 2f) { val w = if (y < top) hw else hw * sqrt(max(0f, 1f - ((y - top) / 2.4f).let { it * it })); box(0f, y, 0.03f, w, 0.026f, 0.025f, 0.01f); y += 0.75f }
    }
    /** Une échelle sur son rail, appuyée aux rayonnages. */
    val ladder = Kind("ladder", farAt = 12f) { ink(0x8A5A33, Tex.WOOD, 1.1f, 0.35f); at(0f, 0f, 0f, ax = -9f) { for (g in intArrayOf(-1, 1)) box(g * 0.30f, 3.1f, 0f, 0.035f, 3.1f, 0.055f, 0.015f); for (i in 0 until 14) at(0f, 0.35f + i * 0.42f, 0f, az = 90f) { at(0f, -0.29f, 0f) { lathe(8, 0.026f, 0f, 0.030f, 0.29f, 0.026f, 0.58f) } } } }
    /** Obstacle du bas : une tour de vieux livres, un peu de travers. L'origine est au sommet ; elle descend de neuf. */
    private fun Loom.pile(sd: Int) { var y = 0f; var i = sd * 31; while (y > -9.2f) { i++; val h = 0.17f + 0.17f * rnd(i, 1); y -= h; val hx = 0.52f + 0.20f * rnd(i, 2) + min(0.18f, -y * 0.03f); at(0.10f * (rnd(i, 3) - 0.5f), y, 0.12f * (rnd(i, 4) - 0.5f), ay = (if (rnd(i, 6) < 0.72f) 0f else 180f) + 90f + 34f * (rnd(i, 5) - 0.5f)) { tome(hx * 0.98f, hx * 0.72f, h - 0.004f, BIND[(rnd(i, 7) * BIND.size).toInt()], i) } } }
    val pile1 = Kind("pile1", farAt = 13f) { pile(1) }
    val pile2 = Kind("pile2", farAt = 13f) { pile(4) }
    /** Obstacle du haut : un lustre de fer à deux couronnes. L'origine est sa pointe du bas ; les chaînes montent. */
    val chandelier = Kind("chandelier", farAt = 14f) {
        ink(IRON, Tex.PLASTER, 0.5f, 0.55f); lathe(10, 0f, 0f, 0.05f, 0.04f, 0.09f, 0.14f, 0.05f, 0.24f, 0.05f, 0.24f, 0.05f, 1.5f, 0.02f, 1.55f); for ((r, y) in listOf(0.92f to 0.32f, 0.55f to 0.95f)) { at(0f, y, 0f) { lathe(28, r - 0.03f, -0.045f, r + 0.03f, -0.045f, r + 0.03f, -0.045f, r + 0.03f, 0.045f, r + 0.03f, 0.045f, r - 0.03f, 0.045f, r - 0.03f, 0.045f, r - 0.03f, -0.045f) } }
        val n = 8; for (i in 0 until n) { val a = i * 2f * PIF / n; val c = cs(a); val s = sn(a); ink(IRON, Tex.PLASTER, 0.5f, 0.55f); tube(Loom.curve(8, c * 0.05f, 0.18f, s * 0.05f, c * 0.45f, 0.10f, s * 0.45f, c * 0.92f, 0.30f, s * 0.92f), 5) { 0.022f }; at(c * 0.92f, 0.36f, s * 0.92f) { lathe(10, 0.03f, 0f, 0.11f, 0.03f, 0.12f, 0.05f, 0.05f, 0.05f); at(0f, 0.045f, 0f, sx = 0.80f) { candle(0.070f, 0.34f, i) } }
            if (i % 2 == 0) { ink(IRON, Tex.PLASTER, 0.5f, 0.55f); tube(floatArrayOf(c * 0.92f, 0.34f, s * 0.92f, c * 0.55f, 0.93f, s * 0.55f), 5) { 0.014f }; tube(floatArrayOf(c * 0.55f, 0.97f, s * 0.55f, 0f, 1.75f, 0f), 5) { 0.014f }; at(c * 0.55f, 0.99f, s * 0.55f) { lathe(10, 0.03f, 0f, 0.10f, 0.03f, 0.04f, 0.05f); at(0f, 0.045f, 0f, sx = 0.7f) { candle(0.070f, 0.34f, i + 9) } } } }
        chain(1.72f, 9.5f)
    }
    /** Où sont les flammes du lustre. */
    val FLAMES = FloatArray(12 * 3).also { for (i in 0 until 8) { val a = i * 2f * PIF / 8f; it[i * 3] = cs(a) * 0.92f; it[i * 3 + 1] = 0.36f + 0.045f + 0.8f * 0.42f; it[i * 3 + 2] = sn(a) * 0.92f }; for (i in 0 until 4) { val a = i * PIF / 2f; it[24 + i * 3] = cs(a) * 0.55f; it[25 + i * 3] = 0.99f + 0.045f + 0.7f * 0.42f; it[26 + i * 3] = sn(a) * 0.55f } }
    /** Obstacle du haut : des livres ficelés qui pendent à une corde. */
    val bundle = Kind("bundle", farAt = 13f) { var y = 0f; for (i in 0 until 7) { val h = 0.20f + 0.14f * rnd(i, 41); at(0.05f * (rnd(i, 42) - 0.5f), y, 0f, ay = 90f + 26f * (rnd(i, 43) - 0.5f)) { tome(0.60f - 0.03f * i, 0.46f - 0.02f * i, h - 0.004f, BIND[(i * 5 + 2) % BIND.size], i) }; y += h }
        ink(0xA88A58, Tex.CLOTH, 0.10f, 0.05f); for (k in 0..1) { val r = floatArrayOf(0.63f, 0.49f); val p = Loom.curve(20, 0f, -0.02f, 0f, r[k] * 0.9f, -0.02f, 0f, r[k] + 0.01f, 0.4f, 0f, r[k] * 0.86f, y - 0.05f, 0f, 0f, y + 0.22f, 0f, -r[k] * 0.86f, y - 0.05f, 0f, -r[k] - 0.01f, 0.4f, 0f, -r[k] * 0.9f, -0.02f, 0f, 0f, -0.02f, 0f); at(0f, 0f, 0f, ay = 90f - 90f * k) { tube(p, 6, cap = false) { 0.022f } } }; rope(y + 0.18f, 9.5f, 0.03f) }
    /** Le livre qui vole : deux ailes de pages et sa couverture. Le dos est le long de x. */
    val flyer = Kind("flyer", bend = 1, farAt = 10f) {
        for (g in intArrayOf(-1, 1)) { flex = { _, _, z -> min(1f, abs(z) / 0.42f) * 0.94f }
            ink(0xFFFFFF, Tex.PAPER, 0.5f, 0.28f, tint = 1f); sheet(6, 8, 0.7f, 0.5f, flip = g > 0, both = true) { u, w, o -> o[0] = (u - 0.5f) * 0.66f; o[2] = g * w * 0.48f; o[1] = -0.030f - 0.02f * sn(w * PIF) }
            for (l in 0..2) { ink(Loom.mix(0xF3E4C0, 0xD8C08E, l / 2f), Tex.PAPER, 0.7f, 0.08f); sheet(6, 8, 0.6f, 0.45f, flip = g > 0, both = l == 0) { u, w, o -> o[0] = (u - 0.5f) * 0.60f; o[2] = g * (0.006f + w * (0.43f - 0.02f * l)); o[1] = 0.012f + 0.065f * (1f - l * 0.32f) * sn(min(1f, w * 1.15f) * PIF * 0.92f) * (1f - w * 0.35f) - 0.012f * w } }
            if (g > 0) { ink(0x6B5236, Tex.PLASTER, 1f, 0.05f); for (s in 0..6) { val x0 = -0.24f + s * 0.075f; sheet(1, 6, 0.02f, 0.3f, flip = true) { u, w, o -> val t = 0.10f + 0.72f * w * (if (s % 3 == 2) 0.6f else 1f); o[0] = x0 + u * 0.020f; o[2] = t * 0.43f; o[1] = 0.0165f + 0.065f * sn(min(1f, t * 1.15f) * PIF * 0.92f) * (1f - t * 0.35f) - 0.012f * t } } } }
        flex = null; ink(0xFFFFFF, Tex.PAPER, 0.5f, 0.35f, tint = 1f); tube(floatArrayOf(-0.33f, -0.026f, 0f, 0f, -0.026f, 0f, 0.33f, -0.026f, 0f), 6, flat = 1.7f) { 0.022f }
    }
    /** Une pile basse au premier plan, et un pupitre avec sa lampe. */
    val desk = Kind("desk", farAt = 12f) { ink(OAK, Tex.WOOD, 1.2f, 0.4f); box(0f, 1.02f, 0f, 1.1f, 0.05f, 0.55f, 0.02f); box(0f, 0.86f, 0f, 1.0f, 0.10f, 0.47f, 0.02f); for (a in intArrayOf(-1, 1)) for (b in intArrayOf(-1, 1)) at(a * 0.95f, 0f, b * 0.42f) { lathe(8, 0.05f, 0f, 0.06f, 0.08f, 0.035f, 0.14f, 0.06f, 0.45f, 0.04f, 0.70f, 0.06f, 0.78f) }; at(-0.35f, 1.07f, 0.02f, ay = 12f) { tome(0.34f, 0.25f, 0.13f, BIND[2], 3); at(0.03f, 0.13f, 0f, ay = 20f) { tome(0.28f, 0.21f, 0.10f, BIND[7], 5) } }; at(0.62f, 1.07f, -0.1f) { candle(0.07f, 0.36f, 2) } }
    /** Quelques livres laissés par terre, dont un ouvert. */
    val heap = Kind("heap", farAt = 11f) { var y = 0f; for (i in 0..2) { val h = 0.13f + 0.05f * rnd(i, 71); at(0.05f * i, y, 0f, ay = 40f * i - 20f) { tome(0.40f - 0.03f * i, 0.30f - 0.02f * i, h - 0.004f, BIND[(i * 5 + 1) % 12], i + 3) }; y += h }; at(0.85f, 0f, 0.25f, ay = 65f) { tome(0.34f, 0.26f, 0.12f, BIND[3], 8) }
        at(-0.25f, 0.02f, 0.72f, ay = -25f) { for (g in intArrayOf(-1, 1)) { ink(BIND[10], Tex.PAPER, 0.5f, 0.28f); box(g * 0.24f, 0.0f, 0f, 0.24f, 0.012f, 0.31f, 0.006f); ink(0xEBD9B0, Tex.PAPER, 0.7f, 0.08f); sheet(8, 1, 0.45f, 0.58f, flip = g < 0) { u, w, o -> o[0] = g * u * 0.44f; o[1] = 0.02f + 0.075f * sn((0.10f + u * 0.9f) * PIF * 0.95f); o[2] = (0.5f - w) * 0.56f } } } }
    /** Le chat de la bibliothèque, roulé en boule dans son panier. */
    val cat = Kind("cat", bend = 3, farAt = 12f) { flex = { _, y, _ -> step01(0.15f, 0.5f, y) }
        for (k in 0..2) { ink(Loom.mix(0x9A6E3C, 0x6E4A28, (k % 2) * 0.7f), Tex.WOOD, 0.35f, 0.15f); val y = 0.05f + k * 0.065f; val r = FloatArray(49 * 3); for (i in 0..48) { val a = i / 48f * 2f * PIF; val q = 0.62f + 0.035f * k + 0.014f * sn(a * 12f + k * PIF); r[i * 3] = cs(a) * q; r[i * 3 + 1] = y + 0.012f * cs(a * 12f + k * PIF); r[i * 3 + 2] = sn(a) * q }; tube(r, 6, cap = false) { 0.042f } }; ink(0x7C3A3A, Tex.CLOTH, 0.4f, 0.05f); at(0f, 0.10f, 0f) { lathe(24, 0.60f, 0f, 0.45f, 0.06f, 0f, 0.08f, wob = 0.03f) }
        // le chat : le dos en croissant, la tête posée sur ses pattes, tournée vers nous
        fun look(c: Int, g: Float) = com.goodbrainrot.app.ui.toybox.Look.of(c, g, sss = 0.5f)
        val fur = look(0xB4703A, 0.10f); val pale = look(0xE8DAC4, 0.10f); val pink = look(0xB8706A, 0.2f); val c = Sculpt(sharp = 0.02f); val u = 0.7071f
        for (i in 0..8) { val a = 1.7f + i / 8f * 3.3f; val w = sn(i / 8f * PIF); c.egg(cs(a) * 0.24f, 0.27f + 0.05f * w, sn(a) * 0.24f, 0.16f + 0.09f * w, 0.15f + 0.08f * w, 0.16f + 0.09f * w, fur, 0.10f) }
        fun h(f: Float, e: Float, y: Float, go: (Float, Float, Float) -> Unit) = go(0.20f + (f + e) * u, 0.40f + y, 0.20f + (f - e) * u)
        h(0f, 0f, 0f) { x, y, z -> c.egg(x, y, z, 0.205f, 0.170f, 0.205f, fur, 0.05f) }; for (g in intArrayOf(-1, 1)) { h(0.165f, g * 0.045f, -0.055f) { x, y, z -> c.ball(x, y, z, 0.068f, pale, 0.03f) }
            val b0 = FloatArray(3); h(-0.01f, g * 0.115f, 0.115f) { x, y, z -> b0[0] = x; b0[1] = y; b0[2] = z }; h(-0.01f, g * 0.150f, 0.285f) { x, y, z -> c.limb(b0[0], b0[1], b0[2], x, y, z, 0.082f, 0.014f, fur, 0.025f) }; h(0.055f, g * 0.128f, 0.175f) { x, y, z -> c.dab(x, y, z, 0.035f, 0.055f, 0.035f, pink, 0.5f) }
            h(0.17f, g * 0.12f, -0.19f) { x, y, z -> c.egg(x, y, z, 0.085f, 0.055f, 0.085f, pale, 0.03f) } }; h(0.228f, 0f, -0.022f) { x, y, z -> c.ball(x, y, z, 0.021f, pink, 0.008f) }
        for (i in 0..11) { val a = 4.9f + i / 11f * 2.6f; c.ball(cs(a) * 0.47f, 0.22f, sn(a) * 0.47f, 0.068f - 0.0015f * i, if (i > 8) pale else fur, 0.03f) }; ink(0xFFFFFF, Tex.SKIN, 0.5f, 0.1f); skin(c, 0.021f, 0.12f) { x, y, z, o -> if (o[0] - o[2] > 0.25f && y > 0.2f) { val k = 0.86f + 0.24f * step01(-0.2f, 0.5f, sn(x * 26f + 9f * z) ); for (j in 0..2) o[j] *= k } }
        ink(0x2A1712, Tex.SKIN, 1f, 0.2f); for (g in intArrayOf(-1, 1)) { val r = FloatArray(15); for (i in 0..4) { val t = i / 4f * 2f - 1f; h(0.205f - 0.012f * abs(t), g * 0.088f + 0.036f * t, 0.012f + 0.016f * t * t) { x, y, z -> r[i * 3] = x; r[i * 3 + 1] = y; r[i * 3 + 2] = z } }; tube(r, 5) { 0.008f } } }
    /** Un globe sur pied. */
    val globe = Kind("globe", farAt = 12f) { ink(BRASS, Tex.PLASTER, 0.5f, 0.6f); val r = FloatArray(63); for (i in 0..20) { val a = -PIF * 0.45f + i / 20f * PIF * 1.05f; r[i * 3] = 0.62f * cs(a); r[i * 3 + 1] = 0.62f * sn(a) + 1.65f }; tube(r, 6) { 0.028f }; lathe(14, 0.42f, 0f, 0.42f, 0.05f, 0.12f, 0.12f, 0.05f, 0.25f, 0.08f, 0.45f, 0.04f, 0.65f, 0.04f, 1.03f); dye = { x, y, z, _ -> val k = 0.5f + 0.5f * sn(x * 7f + 2f * sn(z * 6f)) * cs(y * 5f + z * 3f); if (k > 0.58f) 0xB79A5E else Loom.mix(0x2E5560, 0x3E7078, k) }; ink(0xFFFFFF, Tex.PAPER, 1f, 0.5f); val p = FloatArray(34); for (i in 0..16) { val a = -PIF / 2f + i / 16f * PIF; p[i * 2] = max(0f, 0.54f * cs(a)); p[i * 2 + 1] = 1.65f + 0.54f * sn(a) }; lathe(24, *p) }

    val ALL: List<Kind> by lazy { (Hero.ALL + listOf(candle, candleBig, star, arch, banner, case1, case2, parquet, rug, ceiling, gallery, window, ladder, pile1, pile2, chandelier, bundle, flyer, desk, globe, heap, cat) + Halls.ALL + Wilds.ALL).also { l -> l.forEachIndexed { i, k -> k.index = i } } }
    /** Tous les modèles sont calculés. */
    @Volatile var warm = false; private set
    /** Le sorcier et la bibliothèque, où tout vol commence, sont calculés : on peut partir. */
    val begun: Boolean get() = warm || ALL.subList(0, Hero.ALL.size + LIBRARY).all { it.near != null && it.far != null }
    private const val LIBRARY = 22
    @Synchronized fun build() {
        if (warm) return; val next = java.util.concurrent.atomic.AtomicInteger(); val all = ALL
        val th = List(max(2, min(4, Runtime.getRuntime().availableProcessors() - 2))) { n -> Thread({ while (true) { val i = next.getAndIncrement(); if (i >= all.size) break; all[i].build() } }, "broom-props-$n").apply { priority = Thread.NORM_PRIORITY - 1; start() } }
        th.forEach { it.join() }; warm = true
    }
}
