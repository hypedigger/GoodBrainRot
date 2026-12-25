package com.goodbrainrot.app.ui.trail

import com.goodbrainrot.app.ui.lab.Mat
import com.goodbrainrot.app.ui.lab.Mesh
import com.goodbrainrot.app.ui.lab.Shaper
import com.goodbrainrot.app.ui.lab.blend
import com.goodbrainrot.app.ui.lab.cs
import com.goodbrainrot.app.ui.lab.mixf
import com.goodbrainrot.app.ui.lab.noise
import com.goodbrainrot.app.ui.lab.rnd
import com.goodbrainrot.app.ui.lab.shape
import com.goodbrainrot.app.ui.lab.sn
import com.goodbrainrot.app.ui.lab.ss
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** Les objets de la piste : bois, laiton, papier, émail. Même facture que ceux du petit laboratoire. */
internal object TrailProps {
    private fun lz(f: Shaper.() -> Unit) = lazy(LazyThreadSafetyMode.SYNCHRONIZED) { shape(f) }
    private fun Shaper.wood(c: Int, r: Float = 0.62f) = look(c, Mat.WOOD, r, bump = 0.7f, tile = 0.6f)
    private fun Shaper.brass(r: Float = 0.34f, c: Int = 0xB78A45) = look(c, Mat.STEEL, r, 1f, 0.2f, 1.4f)
    private fun Shaper.iron() = look(0x4A4642, Mat.STEEL, 0.55f, 0.85f, 0.5f, 1.2f)
    const val INK = 0x2B2A3C

    // ------------------------------------------------------------------ la cloche
    const val PIVOT = 3.42f
    val gallows by lz {
        for (s in intArrayOf(-1, 1)) { wood(0x8A5F3C); keep { move(s * 1.32f, 1.75f, 0f); box(0.26f, 3.6f, 0.26f, 0.045f) }; wood(0x7B5232); keep { move(s * 0.98f, 3.22f, 0f); rotZ(s * 0.80f); box(0.13f, 0.92f, 0.13f, 0.03f) }
            look(0x8E877A, Mat.ROCK, 0.92f, bump = 0.9f, tile = 0.7f); keep { move(s * 1.32f, 0f, 0f); lathe(0f, 0f, 0.36f, 0f, 0.38f, 0.10f, 0.31f, 0.22f, 0f, 0.24f, seg = 22) { a, y -> 0.88f + 0.2f * noise(sn(a) * 2f + s, cs(a) * 2f + y * 3f, 3) } } }
        wood(0x936740); keep { move(0f, 3.66f, 0f); box(3.3f, 0.26f, 0.30f, 0.045f) }
        // le petit toit de tavaillons
        for (s in intArrayOf(-1, 1)) keep { move(0f, 4.42f, 0f); rotX(s * 0.72f); for (row in 0..4) for (k in 0..10) { val i = row * 20 + k + (s + 1) * 200; look(blend(0x8A6A4C, 0xB08C62, rnd(i, 1)), Mat.WOOD, 0.8f, bump = 0.8f, tile = 0.7f); keep { move((k - 5f + (row % 2) * 0.5f - 0.25f) * 0.36f, 0.05f - 0.034f * row + 0.02f * rnd(i, 2), s * (0.12f + row * 0.215f)); rotX(s * -0.10f); rotY(0.05f * (rnd(i, 3) - 0.5f)); box(0.34f, 0.045f, 0.34f, 0.012f, 1) } } }
        wood(0x7B5232); keep { move(0f, 4.46f, 0f); box(4.1f, 0.14f, 0.16f, 0.04f) }; for (s in intArrayOf(-1, 1)) keep { move(s * 1.32f, 4.02f, 0f); box(0.16f, 0.72f, 0.16f, 0.03f) }
    }
    /** La cloche : son axe est en haut, à zéro. */
    val bell by lz {
        brass(0.36f, 0xB07C3A); ao = { x, y, z -> if (sqrt(x * x + z * z) < 0.30f - 0.42f * (y + 0.3f)) 0.35f else 1f }
        lathe(0f, -0.34f, 0.20f, -0.35f, 0.33f, -0.42f, 0.40f, -0.60f, 0.44f, -0.85f, 0.53f, -1.12f, 0.70f, -1.34f, 0.755f, -1.40f, 0.76f, -1.44f, 0.71f, -1.45f, 0.60f, -1.32f, 0.45f, -1.08f, 0.37f, -0.84f, 0.32f, -0.60f, 0f, -0.46f, seg = 64); ao = null
        brass(0.30f, 0xC8954A); for (y in floatArrayOf(-0.55f, -1.05f, -1.28f)) { val r = if (y > -0.6f) 0.395f else if (y > -1.1f) 0.512f else 0.655f; val p = FloatArray(48) { val a = (it / 3) * 2 * PIF / 16; when (it % 3) { 0 -> sn(a) * r; 1 -> y; else -> cs(a) * r } }; tube(p, 8, 64, loop = true) { 0.018f } }
        wood(0x7A4C2C); keep { move(0f, -0.10f, 0f); box(1.5f, 0.24f, 0.24f, 0.06f) }; iron(); for (s in intArrayOf(-1, 1)) keep { move(s * 0.22f, -0.16f, 0f); box(0.09f, 0.42f, 0.29f, 0.02f) }; keep { move(0.86f, 0f, 0.0f); rotZ(-0.25f); box(0.62f, 0.07f, 0.09f, 0.02f) }
    }
    /** Le battant : une tige et sa boule, l'axe en haut. */
    val clapper by lz { iron(); tube(floatArrayOf(0f, 0f, 0f, 0f, -0.45f, 0f, 0f, -0.92f, 0f), 12, 12) { 0.035f + 0.02f * it }; brass(0.32f, 0xA97A3C); keep { move(0f, -1.0f, 0f); ball(0.17f, 0.19f, 0.17f, 26) }; iron(); keep { move(0f, 0.05f, 0f); tube(floatArrayOf(0f, -0.07f, 0f, 0.07f, 0f, 0f, 0f, 0.07f, 0f, -0.07f, 0f, 0f), 8, 26, loop = true) { 0.022f } } }
    val grip by lz { look(0xB99A66, Mat.FIBRE, 0.9f, bump = 0.9f, tile = 2.2f); keep { move(0f, 0.12f, 0f); ball(0.085f, 0.085f, 0.085f, 16) }; wood(0xA9713F); lathe(0f, -0.36f, 0.07f, -0.35f, 0.105f, -0.24f, 0.085f, -0.08f, 0.11f, 0.04f, 0.06f, 0.10f, 0f, 0.11f, seg = 26)
        look(0xB8402F, Mat.FIBRE, 0.9f, bump = 0.8f, tile = 2f); for (k in 0 until 16) { val a = k * 2 * PIF / 16; tube(floatArrayOf(sn(a) * 0.03f, -0.34f, cs(a) * 0.03f, sn(a) * 0.07f, -0.44f, cs(a) * 0.07f, sn(a) * (0.075f + 0.03f * rnd(k, 1)), -0.66f - 0.05f * rnd(k, 2), cs(a) * 0.08f), 5, 8) { 0.014f } } }
    /** Une longueur de corde d'une unité, vers le bas. */
    val rope by lz { look(0xB99A66, Mat.FIBRE, 0.92f, bump = 0.9f, tile = 2.4f); for (s in 0..2) { val p = FloatArray(51) { val i = it / 3; val a = i * 1.18f + s * 2 * PIF / 3; when (it % 3) { 0 -> sn(a) * 0.019f; 1 -> -i / 16f; else -> cs(a) * 0.019f } }; tube(p, 7, 48, caps = false) { 0.021f } } }

    // ------------------------------------------------------------------ le papier et la lampe
    /** Une feuille de [w] sur [h], debout, un peu gondolée, aux bords irréguliers. */
    private fun Shaper.leaf(w: Float, h: Float, curl: Float) { look(0xF1E4C6, Mat.FIBRE, 0.92f, bump = 0.35f, tile = 1.1f); paint = { x, y, _ -> val e = max(abs(x) / (w / 2), abs(y) / (h / 2)); blend(0xF3E8CC, 0xCFAE78, ss(0.80f, 1.02f, e + 0.10f * noise(x * 5f, y * 5f, 2)) * 0.8f) }
        for (side in intArrayOf(1, -1)) sheet(30, 36) { u, v, o -> val a = (u - 0.5f) * 2f; val b = (v - 0.5f) * 2f; val e = 0.016f * (noise(u * 14f, v * 14f, 4) - 0.5f); o[0] = side * (a * w / 2 + e * (if (abs(a) > 0.98f) 1f else 0f)); o[1] = b * h / 2 + e * (if (abs(b) > 0.98f) 1.4f else 0f); o[2] = curl * (0.55f * a * a * a * a + 0.6f * ss(0.55f, 1f, b) * ss(0.2f, 1f, abs(a))) + side * 0.004f; o[3] = u * w; o[4] = v * h } }
    val paper by lz { leaf(2.1f, 2.5f, 0.10f) }
    /** Le piquet où la feuille est accrochée, écran couché. */
    val post by lz { wood(0x7E5434); keep { move(0f, 1.15f, 0f); box(0.12f, 2.3f, 0.12f, 0.03f) } }
    val note by lz { leaf(0.86f, 1.02f, 0.05f); brass(0.3f, 0xC79A4E); keep { move(0f, 0.43f, 0.03f); ball(0.05f, 0.05f, 0.035f, 14) } }
    /** Le pupitre : la feuille s'y appuie. */
    val desk by lz { wood(0x8B5E3A); keep { move(0f, 1.36f, -0.10f); box(2.5f, 2.9f, 0.10f, 0.05f) }; wood(0xA06D42); keep { move(0f, -0.10f, 0.05f); box(2.7f, 0.13f, 0.36f, 0.04f) }; for (s in intArrayOf(-1, 1)) { brass(); keep { move(s * 1.13f, 2.68f, -0.03f); ball(0.055f, 0.055f, 0.03f, 14) }; keep { move(s * 1.13f, 0.12f, -0.03f); ball(0.055f, 0.055f, 0.03f, 14) } } }
    /** La lanterne de détective ; le milieu de la flamme est à zéro. */
    val lantern by lz { brass(0.34f, 0xB98B47); lathe(0f, -0.50f, 0.30f, -0.50f, 0.32f, -0.46f, 0.30f, -0.40f, 0.22f, -0.36f, 0.20f, -0.30f, 0f, -0.30f, seg = 40); lathe(0f, 0.52f, 0.05f, 0.51f, 0.07f, 0.44f, 0.17f, 0.40f, 0.26f, 0.30f, 0.27f, 0.27f, 0f, 0.27f, seg = 40); for (k in 0..3) keep { rotY(PIF / 4 + k * PIF / 2); move(0f, 0f, 0.235f); tube(floatArrayOf(0f, -0.38f, 0f, 0f, 0f, 0.025f, 0f, 0.29f, 0f), 8, 12) { 0.014f } }
        tube(floatArrayOf(-0.24f, 0.32f, 0f, -0.27f, 0.62f, 0f, 0f, 0.80f, 0f, 0.27f, 0.62f, 0f, 0.24f, 0.32f, 0f), 10, 40) { 0.017f }; wood(0x8A5532); keep { move(0f, 0.80f, 0f); rotZ(PIF / 2); lathe(0f, -0.13f, 0.03f, -0.13f, 0.042f, 0f, 0.03f, 0.13f, 0f, 0.13f, seg = 18) } }
    /** La loupe du détective, à plat, le manche vers la droite. */
    val loupe by lz { brass(0.32f); tube(FloatArray(72) { val a = (it / 3) * 2 * PIF / 24; when (it % 3) { 0 -> sn(a) * 0.42f; 1 -> 0.05f; else -> cs(a) * 0.42f } }, 12, 72, loop = true) { 0.045f }; keep { move(0.42f, 0.05f, 0f); rotZ(-PIF / 2); lathe(0f, 0f, 0.05f, 0.02f, 0.045f, 0.16f, 0.065f, 0.18f, 0.065f, 0.24f, 0f, 0.25f, seg = 22) }; wood(0x7A4A2B, 0.45f); keep { move(0.64f, 0.05f, 0f); rotZ(-PIF / 2); lathe(0f, 0f, 0.055f, 0f, 0.075f, 0.18f, 0.065f, 0.44f, 0.085f, 0.66f, 0.05f, 0.74f, 0f, 0.75f, seg = 26) } }
    val lens by lz { look(0xF6F8F4, Mat.DUST, 0.04f, bump = 0f); lathe(0f, 0.02f, 0.25f, 0.03f, 0.40f, 0.05f, 0.25f, 0.075f, 0f, 0.085f, seg = 44) }
    val flame by lz { look(0xFFFFFF, Mat.DUST, 0.5f, bump = 0f); lathe(0f, -0.13f, 0.05f, -0.10f, 0.065f, -0.03f, 0.045f, 0.06f, 0.015f, 0.14f, 0f, 0.17f, seg = 18) }
    val chimney by lz { look(0xF4EFE2, Mat.DUST, 0.06f, bump = 0f); lathe(0.16f, -0.30f, 0.205f, -0.18f, 0.205f, 0.10f, 0.15f, 0.27f, seg = 36) }

    // ------------------------------------------------------------------ les petites portes
    /** Le mouchoir brodé, suspendu par deux pinces ; le bord haut est à zéro. */
    val hanky by lz { look(0xF6EFE2, Mat.FIBRE, 0.95f, bump = 0.8f, tile = 2.6f); paint = { x, y, _ -> val e = max(abs(x) / 0.78f, abs(y + 0.80f) / 0.80f); if (e > 0.86f && e < 0.93f) 0x6C93B8 else 0xF7F0E4 }
        for (side in intArrayOf(1, -1)) sheet(40, 40) { u, v, o -> val a = (u - 0.5f) * 2f; val y = -1.6f * (1f - v); val low = 1f - v; o[0] = side * a * (0.78f - 0.03f * sn(v * PIF)); o[1] = y - 0.07f * (1f - a * a) * v * v; o[2] = 0.05f * sn(side * a * 5.2f + 0.6f) * (0.25f + low) + side * 0.004f; o[3] = side * a * 0.78f; o[4] = y }
        paint = null; for (s in intArrayOf(-1, 1)) { look(0xB9824C, Mat.WOOD, 0.6f, bump = 0.6f, tile = 0.8f); keep { move(s * 0.66f, 0.02f, 0.02f); rotZ(s * 0.05f); box(0.075f, 0.26f, 0.09f, 0.02f, 2) } } }
    /** Le fil à linge et ses deux piquets ; le fil passe à la hauteur [LINE] au milieu. */
    const val LINE = 3.72f
    private fun Shaper.wire(w: Float, tall: Float) { for (s in intArrayOf(-1, 1)) { wood(0x7E5434); keep { move(s * w, tall / 2, 0f); rotZ(s * -0.03f); box(0.13f, tall, 0.13f, 0.035f) } }; look(0xB99A66, Mat.FIBRE, 0.92f, bump = 0.9f, tile = 2.4f); tube(floatArrayOf(-w, tall - 0.12f, 0f, -w * 0.5f, tall - 0.24f, 0f, 0f, tall - 0.28f, 0f, w * 0.5f, tall - 0.24f, 0f, w, tall - 0.12f, 0f), 8, 60) { 0.020f } }
    val wire by lz { wire(2.05f, LINE + 0.28f) }
    /** La souche où attend la pelote. */
    val stump by lz { look(0x7A5638, Mat.WOOD, 0.85f, bump = 1f, tile = 0.7f); lathe(0.46f, 0f, 0.42f, 0.10f, 0.38f, 0.30f, 0.385f, 0.44f, 0.36f, 0.47f, seg = 40) { a, y -> 1f + 0.05f * sn(a * 9f) + 0.10f * ss(0.15f, 0f, y) * sn(a * 5f) }; look(0xD9B37E, Mat.WOOD, 0.75f, bump = 0.5f, tile = 0.8f); paint = { x, _, z -> blend(0xDDBB88, 0xB58552, 0.5f + 0.5f * sn(46f * sqrt(x * x + z * z))) }; lathe(0.37f, 0.465f, 0.2f, 0.475f, 0f, 0.475f, seg = 40) }
    /** L'étiquette au cou des suspects. */
    val badge by lz { look(0xE6CCA0, Mat.WOOD, 0.7f, bump = 0.5f, tile = 0.8f); val w = 0.66f; val h = 0.33f; val q = 0.11f; plate(floatArrayOf(-w + q, -h, w - q, -h, w, -h + q, w, h - q, w - q, h, -w + q, h, -w, h - q, -w, -h + q), 0.07f, 0.02f); brass(); for (s in intArrayOf(-1, 1)) keep { move(s * 0.54f, 0.24f, 0.036f); ball(0.035f, 0.035f, 0.015f, 10) } }
    const val DOOR_W = 1.04f; const val DOOR_H = 1.78f; private const val SPRING = 1.26f
    private fun arch(x: Float): Float { val t = (abs(x) / (DOOR_W / 2)).coerceAtMost(1f); return SPRING + (DOOR_H - SPRING) * sqrt(1f - t * t) }
    /** Une travée de mur, large de [w], percée d'une porte. */
    private fun Shaper.bay(w: Float) {
        // la trame se répète exactement d'une travée à l'autre : aucun joint ne se voit
        val top = 2.42f; look(0xD9C7A2, Mat.CLAY, 0.95f, bump = 0.8f, tile = 1f / w); paint = { x, y, _ -> blend(0xDCCBA8, 0xA8946E, 0.35f * noise(abs(x) * 1.7f, y * 1.7f, 8) + 0.5f * ss(0.5f, 0f, y)) }
        for (s in intArrayOf(-1, 1)) { sheet(4, 24) { u, v, o -> o[0] = if (s < 0) mixf(-w / 2, -DOOR_W / 2, u) else mixf(DOOR_W / 2, w / 2, u); o[1] = v * top; o[2] = 0f; o[3] = o[0]; o[4] = o[1] }; sheet(1, 24) { u, v, o -> o[0] = s * w / 2; o[1] = v * top; o[2] = if (s < 0) u * 0.9f - 0.9f else -u * 0.9f; o[3] = o[2]; o[4] = o[1] } }
        sheet(28, 4) { u, v, o -> val x = (u - 0.5f) * DOOR_W; o[0] = x; o[1] = mixf(arch(x), top, v); o[2] = 0f; o[3] = x; o[4] = o[1] }
        // le fond de la niche, sombre et tiède
        look(0x5A3B26, Mat.WOOD, 0.85f, bump = 0.6f, tile = 0.5f); paint = null; ao = { _, _, z -> 0.30f + 0.45f * ss(-0.85f, 0f, z) }; keep { move(0f, 1.0f, -0.92f); box(DOOR_W + 0.2f, 2.1f, 0.06f, 0.01f, 1) }; for (s in intArrayOf(-1, 1)) keep { move(s * (DOOR_W / 2 + 0.04f), 1.0f, -0.46f); box(0.06f, 2.1f, 0.90f, 0.01f, 1) }; keep { move(0f, 1.86f, -0.46f); box(DOOR_W + 0.2f, 0.06f, 0.90f, 0.01f, 1) }; keep { move(0f, 0.03f, -0.46f); box(DOOR_W + 0.1f, 0.06f, 0.92f, 0.01f, 1) }; ao = null
        // l'encadrement de pierre
        for (k in 0..10) { val i = k + (w * 100).toInt(); look(blend(0x9D9484, 0xBDB19B, rnd(i, 1)), Mat.ROCK, 0.9f, bump = 0.9f, tile = 0.8f); if (k in 3..7) keep { val b = (k - 5) * 0.62f; move(sn(b) * (DOOR_W / 2 + 0.09f), SPRING + cs(b) * (DOOR_H - SPRING + 0.09f), 0.02f); rotZ(-b); box(0.33f, 0.20f, 0.20f, 0.045f, 2) } else { val s = if (k < 3) -1 else 1; val r = if (k < 3) k else 10 - k; keep { move(s * (DOOR_W / 2 + 0.085f), 0.22f + r * 0.41f, 0.02f); box(0.19f + 0.03f * rnd(i, 2), 0.39f, 0.20f, 0.045f, 2) } } }
    }
    val bay3 by lz { bay(1.52f) }
    val bay4 by lz { bay(1.34f) }
    /** L'étage, pour les écrans debout : colombages, deux fenêtres rondes éclairées, un grand toit de tavaillons. */
    val upper by lz { val w = 4.9f; look(0xDCCBA8, Mat.CLAY, 0.95f, bump = 0.8f, tile = 0.5f); keep { move(0f, 3.62f, -0.40f); box(w, 1.75f, 0.24f, 0.02f, 1) }; wood(0x6E4629); for (k in 0..4) keep { move((k - 2) * w / 4.12f, 3.62f, -0.27f); box(0.16f, 1.75f, 0.10f, 0.025f) }; for (s in intArrayOf(-1, 1)) { keep { move(s * 0.60f, 3.62f, -0.26f); rotZ(s * -0.55f); box(0.12f, 1.75f, 0.07f, 0.02f) } }; keep { move(0f, 4.46f, -0.25f); box(w + 0.1f, 0.17f, 0.16f, 0.03f) }
        for (s in intArrayOf(-1, 1)) keep { move(s * 1.79f, 3.60f, -0.24f); rotX(PIF / 2); look(0x8A5A34, Mat.WOOD, 0.6f, bump = 0.7f, tile = 0.6f); lathe(0.33f, -0.05f, 0.44f, -0.05f, 0.45f, 0.06f, 0.42f, 0.10f, 0.35f, 0.10f, 0.33f, 0.05f, seg = 44); for (k in 0..1) keep { rotY(k * PIF / 2); move(0f, 0.05f, 0f); box(0.70f, 0.035f, 0.05f, 0.012f, 1) } }
        for (row in 0..8) for (k in 0..13) { val i = row * 31 + k; look(blend(0x7E5A40, 0xA8805A, rnd(i, 5)), Mat.WOOD, 0.8f, bump = 0.8f, tile = 0.7f); keep { move((k - 6.5f + (row % 2) * 0.5f - 0.25f) * 0.40f, 4.50f + row * 0.185f, 0.18f - row * 0.200f); rotX(0.72f); rotZ(0.03f * (rnd(i, 6) - 0.5f)); box(0.39f, 0.055f, 0.38f, 0.014f, 1) } } }
    val glass by lz { look(0xFFFFFF, Mat.DUST, 0.5f, bump = 0f); for (s in intArrayOf(-1, 1)) keep { move(s * 1.79f, 3.60f, -0.24f); rotX(PIF / 2); lathe(0f, 0f, 0.36f, 0f, 0.36f, 0.01f, 0f, 0.012f, seg = 30) } }
    /** L'avant-toit d'une travée. */
    val eave by lz { wood(0x7B5232); keep { move(0f, 2.50f, 0.10f); box(1.56f, 0.15f, 0.16f, 0.03f) }; for (row in 0..3) for (k in 0..4) { val i = row * 9 + k; look(blend(0x8A6A4C, 0xB08C62, rnd(i, 5)), Mat.WOOD, 0.8f, bump = 0.8f, tile = 0.7f); keep { move((k - 2f + (row % 2) * 0.5f - 0.25f) * 0.33f, 2.56f + row * 0.145f, 0.40f - row * 0.215f); rotX(0.62f); rotZ(0.03f * (rnd(i, 6) - 0.5f)); box(0.32f, 0.05f, 0.36f, 0.014f, 1) } } }
    /** Le battant de porte : gonds à gauche, à x = 0. */
    val door by lz {
        for (k in 0..4) { val w = DOOR_W / 5; val x = (k + 0.5f) * w; look(blend(0xFFFFFF, 0xE4DACB, rnd(k, 7)), Mat.WOOD, 0.66f, bump = 0.8f, tile = 0.6f); val hh = minOf(arch(x - DOOR_W / 2 - w * 0.42f), arch(x - DOOR_W / 2 + w * 0.42f)) - 0.03f; keep { move(x, hh / 2 + 0.03f, -0.04f); box(w * 0.965f, hh, 0.09f, 0.018f, 2) { q -> val c = arch(x + q[0] - DOOR_W / 2) - 0.03f; if (q[1] > 0f) q[1] *= (c - hh / 2) / (hh / 2) } } }
        iron(); for (y in floatArrayOf(0.36f, 1.18f)) { keep { move(0.34f, y, 0.02f); box(0.62f, 0.075f, 0.03f, 0.012f) }; keep { move(0.66f, y, 0.02f); ball(0.055f, 0.055f, 0.02f, 14) } ; for (q in 0..2) keep { move(0.10f + q * 0.20f, y, 0.036f); ball(0.018f, 0.018f, 0.014f, 8) } }
        brass(0.30f); keep { move(DOOR_W - 0.13f, 0.62f, 0.02f); rotX(PIF / 2); lathe(0f, 0f, 0.075f, 0f, 0.075f, 0.02f, 0.03f, 0.03f, 0.03f, 0.08f, 0.07f, 0.12f, 0.06f, 0.16f, 0f, 0.175f, seg = 24) }
    }
    /** La plaque d'émail, face à +z. */
    val plaque by lz { brass(0.36f); keep { rotX(PIF / 2); lathe(0f, 0f, 0.400f, 0f, 0.405f, 0.03f, 0.385f, 0.045f, 0.36f, 0.035f, seg = 56) }; look(0xF4ECD8, Mat.DUST, 0.30f, bump = 0.1f, tile = 0.8f); keep { rotX(PIF / 2); lathe(0.372f, 0.030f, 0.30f, 0.044f, 0.15f, 0.050f, 0f, 0.052f, seg = 56) } }
    /** Une pelote de laine et son brin. */
    val yarn by lz { look(0xFFFFFF, Mat.FIBRE, 0.95f, bump = 1f, tile = 2f); ball(0.20f, 0.20f, 0.20f, 24); for (k in 0 until 15) keep { rotY(rnd(k, 1) * 6f); rotX(rnd(k, 2) * 6f); val r = 0.196f + 0.012f * rnd(k, 3); val t = 0.10f * (rnd(k, 4) - 0.5f); val q = sqrt(r * r - t * t); tube(FloatArray(36) { val a = (it / 3) * 2 * PIF / 12; when (it % 3) { 0 -> sn(a) * q; 1 -> t; else -> cs(a) * q } }, 6, 36, loop = true) { 0.017f } }; tube(floatArrayOf(0.12f, -0.14f, 0.10f, 0.28f, -0.185f, 0.18f, 0.42f, -0.185f, 0.05f, 0.55f, -0.185f, 0.20f, 0.72f, -0.185f, 0.14f), 6, 36) { 0.017f } }

    // ------------------------------------------------------------------ le coffre et son cadenas à roues
    const val CHEST_W = 2.5f; const val CHEST_H = 1.12f; const val CHEST_D = 1.35f
    private fun Shaper.straps(h: Float, z: Float) { iron(); for (s in intArrayOf(-1, 1)) keep { move(s * (CHEST_W / 2 - 0.13f), h / 2, 0f); box(0.17f, h + 0.02f, z * 2 + 0.03f, 0.02f) } }
    val chest by lz { ao = { _, y, _ -> 0.72f + 0.28f * ss(0f, 0.35f, y) }; for (k in 0..3) for (s in intArrayOf(-1, 1)) { wood(blend(0x96613A, 0xA87247, rnd(k, s + 3))); keep { move(0f, CHEST_H * (k + 0.5f) / 4, s * (CHEST_D / 2 - 0.05f)); box(CHEST_W, CHEST_H / 4 - 0.008f, 0.10f, 0.02f, 2) }; keep { move(s * (CHEST_W / 2 - 0.05f), CHEST_H * (k + 0.5f) / 4, 0f); box(0.10f, CHEST_H / 4 - 0.008f, CHEST_D - 0.12f, 0.02f, 2) } }; ao = { _, _, _ -> 0.35f }; look(0x6A3A34, Mat.FIBRE, 0.95f, bump = 0.8f, tile = 1.2f); keep { move(0f, 0.10f, 0f); box(CHEST_W - 0.18f, 0.10f, CHEST_D - 0.18f, 0.03f) }; ao = null
        iron(); for (s in intArrayOf(-1, 1)) for (q in intArrayOf(-1, 1)) { keep { move(s * (CHEST_W / 2 - 0.14f), CHEST_H / 2, q * (CHEST_D / 2 + 0.002f)); box(0.19f, CHEST_H + 0.02f, 0.03f, 0.012f) }; for (k in 0..3) keep { move(s * (CHEST_W / 2 - 0.14f), 0.14f + k * 0.28f, q * (CHEST_D / 2 + 0.02f)); ball(0.026f, 0.026f, 0.018f, 8) } }; wood(0x6E4629); keep { move(0f, 0.02f, 0f); box(CHEST_W + 0.10f, 0.10f, CHEST_D + 0.10f, 0.03f) } }
    /** Le couvercle bombé ; charnière à l'arrière, à zéro. */
    val lid by lz { val r = CHEST_D / 2; for (k in 0..6) { val a = (k - 3) / 7f * PIF * 0.94f; wood(blend(0x96613A, 0xB07A4C, rnd(k, 9))); keep { move(0f, 0f, r); rotX(a); move(0f, r * 0.80f, 0f); box(CHEST_W, 0.09f, r * 0.40f, 0.025f, 2) } }
        for (s in intArrayOf(-1, 1)) { wood(0x8A5834); keep { move(s * (CHEST_W / 2 - 0.05f), 0f, r); val n = 24; val p = FloatArray(n * 2 + 0) { 0f }; for (i in 0 until n) { val a = i * PIF / (n - 1); p[i * 2] = cs(a) * r * 0.93f; p[i * 2 + 1] = sn(a) * r * 0.80f }; rotY(PIF / 2); plate(p, 0.09f, 0.01f) }; iron(); keep { move(s * (CHEST_W / 2 - 0.14f), 0f, r); tube(FloatArray(39) { val a = (it / 3) / 12f * PIF; when (it % 3) { 0 -> 0f; 1 -> sn(a) * r * 0.87f; else -> cs(a) * r } }, 8, 36, flat = 4.2f) { 0.022f } } } }
    /** La plaque du cadenas pour [n] roues ; les roues passent par ses fenêtres. */
    fun lockW(n: Int) = n * PITCH + 0.22f
    const val PITCH = 0.80f; const val WHEEL = 0.42f; const val LOCK_H = 1.36f
    private fun Shaper.lock(n: Int) { val w = lockW(n); brass(0.40f, 0xAE8443)
        keep { move(0f, LOCK_H / 2 - 0.21f, 0f); box(w, 0.42f, 0.30f, 0.05f) }; keep { move(0f, -LOCK_H / 2 + 0.10f, 0f); box(w, 0.20f, 0.30f, 0.05f) }; for (k in 0..n) keep { move((k - n / 2f) * PITCH, -0.11f, 0f); box(if (k == 0 || k == n) 0.17f else 0.14f, LOCK_H - 0.5f, 0.30f, 0.03f) }
        look(0x2A2220, Mat.DUST, 0.9f); keep { move(0f, -0.1f, -0.13f); box(w - 0.1f, LOCK_H - 0.4f, 0.04f, 0.01f, 1) }
        brass(0.3f, 0xCBA05A); for (s in intArrayOf(-1, 1)) for (q in intArrayOf(-1, 1)) keep { move(s * (w / 2 - 0.07f), q * (LOCK_H / 2 - 0.07f), 0.15f); ball(0.03f, 0.03f, 0.02f, 10) } }
    val lock2 by lz { lock(2) }
    val lock3 by lz { lock(3) }
    val shackle by lz { look(0xA9A49A, Mat.STEEL, 0.30f, 1f, 0.2f, 1.2f); tube(floatArrayOf(-0.46f, -0.25f, 0f, -0.46f, 0.12f, 0f, -0.33f, 0.42f, 0f, 0f, 0.55f, 0f, 0.33f, 0.42f, 0f, 0.46f, 0.12f, 0f, 0.46f, -0.05f, 0f), 14, 48) { 0.085f } }
    /** Une roue d'ivoire cannelée sur les côtés ; son axe suit x. */
    val drum by lz { look(0xEFE4CB, Mat.DUST, 0.42f, bump = 0.2f, tile = 0.8f); keep { rotZ(PIF / 2); lathe(0f, -0.31f, WHEEL - 0.05f, -0.31f, WHEEL, -0.27f, WHEEL, 0.27f, WHEEL - 0.05f, 0.31f, 0f, 0.31f, seg = 64) }; brass(0.32f); for (s in intArrayOf(-1, 1)) keep { move(s * 0.285f, 0f, 0f); rotZ(PIF / 2); lathe(WHEEL - 0.02f, -0.022f, WHEEL + 0.022f, -0.018f, WHEEL + 0.022f, 0.018f, WHEEL - 0.02f, 0.022f, seg = 72) { a, _ -> 1f + 0.012f * (if (sn(a * 36f) > 0) 1f else -1f) } } }
    /** Les trois formes, gravées ou peintes : contour épais, hauteur 1. */
    val shapes: Map<Shape, Mesh> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { Shape.entries.associateWith { f -> shape { look(0xFFFFFF, Mat.DUST, 0.55f, bump = 0.1f); val p = when (f) { Shape.CIRCLE -> FloatArray(72) { val a = (it / 2) * 2 * PIF / 36; if (it % 2 == 0) cs(a) * 0.5f else sn(a) * 0.5f }; Shape.SQUARE -> soft(floatArrayOf(-0.46f, -0.46f, 0.46f, -0.46f, 0.46f, 0.46f, -0.46f, 0.46f)); Shape.TRIANGLE -> soft(floatArrayOf(-0.56f, -0.46f, 0.56f, -0.46f, 0f, 0.52f)) }; plate(p, 0.10f, 0.03f) } } }
    /** Un contour dont les coins sont arrondis. */
    private fun soft(c: FloatArray): FloatArray { val n = c.size / 2; val o = ArrayList<Float>(); for (k in 0 until n) {
        fun q(i: Int, e: Int): Float { return c[((i + n) % n) * 2 + e] }
        for (s in 0..6) { val t = s / 6f; val r = 0.16f; for (e in 0..1) { val a = q(k, e) + (q(k - 1, e) - q(k, e)) * r; val b = q(k, e) + (q(k + 1, e) - q(k, e)) * r; val m = q(k, e); o += (1 - t) * (1 - t) * a + 2 * t * (1 - t) * m + t * t * b } } }; return o.toFloatArray() }
    fun warm() { gallows; bell; clapper; grip; rope; paper; note; post; desk; lantern; flame; chimney; loupe; lens; bay3; upper; glass; eave; door; plaque; yarn; chest; lid; lock2; shackle; drum; shapes; hanky; wire; stump; badge; Garden.hedge; Hides.warm(); Garden.ground; Garden.tuft; Garden.daisy; Garden.slab }
}
