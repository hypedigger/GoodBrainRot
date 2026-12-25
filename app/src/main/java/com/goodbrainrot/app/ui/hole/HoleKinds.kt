package com.goodbrainrot.app.ui.hole

import com.goodbrainrot.app.ui.ball.BallKind
import com.goodbrainrot.app.ui.ball.BallKinds
import com.goodbrainrot.app.ui.ball.BallMesh
import com.goodbrainrot.app.ui.ball.Clay
import com.goodbrainrot.app.ui.ball.KindBook
import com.goodbrainrot.app.ui.ball.TWO_PI
import com.goodbrainrot.app.ui.ball.door
import com.goodbrainrot.app.ui.ball.window
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// « Le trou gourmand » — le catalogue : tous les objets de Roulacolle, plus ce qu'il faut pour un château, une plage et une
// ferme. Le devant regarde vers +z, le pied est en y = 0.
// ===========================================================================

private const val STONE = 0xEAD8BC
private const val WOOD = 0xBE8450
private const val CREAM = 0xFFF3DC
private const val GOLD = 0xF2C04A

/** Toile en quartiers de deux couleurs (parasol) : [p] = rayon, hauteur, de haut en bas. */
private fun Clay.gores(n: Int, a: Int?, b: Int, vararg p: Float) {
    val t = kotlin.math.tan(TWO_PI / n / 2f)
    for (i in 0 until n) at(0f, 0f, 0f, ry = i * 360f / n) {
        if (i % 2 == 0) { if (a == null) ct() else c(a) } else c(b); mat(0.35f, 0.2f)
        for (k in 0 until p.size / 2 - 1) {
            val r0 = p[2 * k]; val y0 = p[2 * k + 1]; val r1 = p[2 * k + 2]; val y1 = p[2 * k + 3]; val dy = y0 - y1; val dr = r1 - r0
            for (s in intArrayOf(1, -1)) {      // (dessus et dessous)
                val e = vtx(-r0 * t, y0, r0, 0f, dr * s, dy * s); val f = vtx(r0 * t, y0, r0, 0f, dr * s, dy * s); val g = vtx(r1 * t, y1, r1, 0f, dr * s, dy * s); val h = vtx(-r1 * t, y1, r1, 0f, dr * s, dy * s)
                tri(e, f, g); tri(e, g, h)
            }
        }
    }
}

private fun Clay.flag(x: Float, y: Float, z: Float, h: Float, col: Int) {
    c(WOOD).mat(0.3f); rod(x, y, z, x, y + h, z, h * 0.035f); c(col).mat(0.4f); at(x + h * 0.33f, y + h * 0.8f, z) { cut(floatArrayOf(-h * 0.31f, -h * 0.19f, h * 0.35f, 0f, -h * 0.31f, h * 0.19f), h * 0.03f, h * 0.01f) }
}

internal object HoleKinds : KindBook {
    private val EXTRA = listOf(
        // ---- le bourg
        BallKind("castle", "s:hole_w_castle", boxy = true) {
            c(0xCDB894).mat(0.2f); box(0f, 0.28f, 0f, 4.5f, 0.28f, 4.5f, 0.16f)
            for (k in 0..3) at(0f, 0f, 0f, ry = k * 90f) {
                c(STONE).mat(0.22f); box(0f, 2.7f, 3.55f, 3.2f, 2.5f, 0.42f, 0.1f); for (j in -3..3) box(j * 0.86f, 5.45f, 3.62f, 0.27f, 0.36f, 0.42f, 0.07f)
                // quelques pierres plus foncées dans le mur
                for (j in 0..8) { c(STONE, 0.88f + 0.04f * (j % 3)); box(-2.2f + (j * 1.37f) % 4.6f, 1.1f + (j * 0.83f) % 3.6f, 3.96f, 0.34f, 0.17f, 0.05f, 0.04f) }
            }
            for (sx in intArrayOf(-1, 1)) for (sz in intArrayOf(-1, 1)) at(sx * 3.5f, 0f, sz * 3.5f) {
                c(STONE, 0.97f).mat(0.22f); pot(0f, 0f, 1.24f, 0f, 1.14f, 0.7f, 1.04f, 6.4f, 1.34f, 6.95f, 1.34f, 7.7f, 0f, 7.7f, seg = 18)
                c(0x3F7F9A).mat(0.35f); pot(1.5f, 7.6f, 1.46f, 7.8f, 0.78f, 9.5f, 0.12f, 11.3f, 0f, 11.4f, seg = 18); c(GOLD).mat(0.7f); ball(0f, 11.45f, 0f, 0.17f, lat = 6, lon = 10)
                for (k in 0..1) { c(0x5A4A56).mat(0.3f); val a = if (sz > 0) 1f else -1f; box(0f, 2.8f + k * 2.2f, a * (1.12f - 0.05f * k), 0.13f, 0.42f, 0.05f, 0.04f) }
            }
            c(STONE, 1.03f).mat(0.22f); box(0f, 4.9f, -0.7f, 2.05f, 4.9f, 1.95f, 0.16f); c(0xD8C3A0); box(0f, 9.9f, -0.7f, 2.35f, 0.26f, 2.25f, 0.1f)
            for (k in 0..3) at(0f, 10.4f, -0.7f, ry = k * 90f) { c(STONE); for (j in -1..1) box(j * 1.35f, 0f, 2.05f, 0.42f, 0.36f, 0.24f, 0.07f) }
            c(0xD9694A).mat(0.35f); at(0f, 10.15f, -0.7f, ry = 45f) { pot(2.5f, 0f, 2.4f, 0.2f, 0.1f, 3.6f, 0f, 3.65f, seg = 4, crease = 0.93f) }; flag(0f, 13.7f, -0.7f, 1.7f, 0xE2503F)
            window(-0.85f, 7.6f, 1.25f, 0.42f, 0.7f, sill = false); window(0.85f, 7.6f, 1.25f, 0.42f, 0.7f, sill = false)
            // la grande porte, sous son arche
            at(0f, 0f, 3.98f) { c(0xCDB894).mat(0.2f); at(0f, 1.75f, 0f) { cut(FloatArray(2 * 14) { i -> val j = i / 2; if (j == 0) (if (i % 2 == 0) -1.35f else -1.75f) else if (j == 13) (if (i % 2 == 0) 1.35f else -1.75f) else { val a = Math.PI.toFloat() * (1f - (j - 1) / 11f); if (i % 2 == 0) cos(a) * 1.35f else sin(a) * 1.35f + 0.35f } }, 0.12f, 0.05f) }
                c(0x8A5734).mat(0.25f); at(0f, 1.6f, 0.1f) { cut(FloatArray(2 * 14) { i -> val j = i / 2; if (j == 0) (if (i % 2 == 0) -1.08f else -1.6f) else if (j == 13) (if (i % 2 == 0) 1.08f else -1.6f) else { val a = Math.PI.toFloat() * (1f - (j - 1) / 11f); if (i % 2 == 0) cos(a) * 1.08f else sin(a) * 1.08f + 0.35f } }, 0.09f, 0.03f) }
                c(0x5F3B25); for (j in -2..2) box(j * 0.42f, 1.35f, 0.2f, 0.03f, 1.25f, 0.02f, 0.01f); c(GOLD).mat(0.6f); for (s in intArrayOf(-1, 1)) ball(s * 0.22f, 1.35f, 0.24f, 0.09f, lat = 6, lon = 8) }
            for (s in intArrayOf(-1, 1)) { c(0xE2503F).mat(0.3f); box(s * 2.15f, 3.2f, 4.02f, 0.36f, 1.05f, 0.04f, 0.03f); c(GOLD); at(s * 2.15f, 3.5f, 4.07f) { val p = starPath(); cut(FloatArray(20) { p[it] * 0.24f }, 0.02f, 0.01f) } }
        },
        // ---- la plage
        BallKind("lighthouse", "s:hole_w_lighthouse", glow = 0xFFE2A0) {
            c(0x9C9088).mat(0.2f); for (i in 0..8) { val a = i * TWO_PI / 9; c(0x9C9088, 0.9f + 0.05f * (i % 4)); ball(cos(a) * 2.3f, 0.35f + 0.12f * (i % 3), sin(a) * 2.3f, 0.95f, 0.72f, 0.95f, 7, 10, 0.35f) }; c(0xA89C92); log(0f, 0f, 0f, 2.7f, 0.95f, 2.4f, seg = 20)
            val y = floatArrayOf(0.9f, 3.3f, 5.7f, 8.1f, 10.5f, 12.4f); val r = floatArrayOf(2.05f, 1.86f, 1.68f, 1.52f, 1.38f, 1.28f)
            for (k in 0..4) { c(if (k % 2 == 0) 0xFBF4E6 else 0xDC4A3C).mat(0.3f, 0.2f); pot(r[k], y[k], r[k + 1], y[k + 1], seg = 22) }
            c(0xDC4A3C).mat(0.35f); pot(1.28f, 12.3f, 1.85f, 12.6f, 1.9f, 12.75f, 1.9f, 12.95f, 0f, 12.95f, seg = 22)
            c(0xFFF3C0).mat(0.8f, 0.6f).lit(0.55f); log(0f, 12.95f, 0f, 0.92f, 1.75f, seg = 16); c(0x4A5160).mat(0.4f); for (k in 0..7) { val a = k * TWO_PI / 8; rod(cos(a) * 0.95f, 12.95f, sin(a) * 0.95f, cos(a) * 0.95f, 14.7f, sin(a) * 0.95f, 0.05f, seg = 5) }
            for (k in 0..15) { val a = k * TWO_PI / 16; rod(cos(a) * 1.78f, 12.95f, sin(a) * 1.78f, cos(a) * 1.78f, 13.75f, sin(a) * 1.78f, 0.035f, seg = 5) }; ring(0f, 13.75f, 0f, 1.78f, 0.05f, n = 26, m0 = 6)
            c(0xDC4A3C).mat(0.35f); pot(1.35f, 14.6f, 1.3f, 14.8f, 0.9f, 15.6f, 0.25f, 16.2f, 0f, 16.3f, seg = 20); c(GOLD).mat(0.6f); ball(0f, 16.45f, 0f, 0.25f, lat = 7, lon = 10)
            door(0f, 2.0f, 0.55f, 1.0f, 0x3E8FC4); for (k in 0..1) window(0f, 5.6f + 3.7f * k, 1.68f - 0.2f * k, 0.32f, 0.5f, sill = false)
        },
        BallKind("palm", "s:hole_w_palm") {
            for (i in 0..7) { val a = i / 7f; val b = (i + 1) / 7f; c(0xB98A5C, if (i % 2 == 0) 1f else 0.88f).mat(0.18f); at(0.55f * a * a, 3.7f * a, 0f, rz = -11f * a) { pot(0f, 0f, 0.27f - 0.1f * a, 0f, 0.31f - 0.1f * b, 0.5f, 0f, 0.55f, seg = 11) } }
            for (i in 0..8) at(0.6f, 4.15f, 0f, ry = i * 40f + 7f) {
                val n = 6; val px = FloatArray(n + 1); val py = FloatArray(n + 1); val dr = 0.95f + 0.22f * (i % 3)
                for (k in 0..n) { val u = k / n.toFloat(); px[k] = 1.85f * u; py[k] = 0.42f * sin(u * 2.6f) - dr * u * u }
                for (s in intArrayOf(-1, 1)) for (k in 0 until n) {     // une palme : deux pans en gouttière
                    c(if (i % 2 == 0) 0x4FA04A else 0x63B352, 0.86f + 0.05f * k).mat(0.25f, 0.12f); fun w(j: Int) = 0.36f * sin((0.18f + 0.82f * j / n) * 3.05f)
                    for (f in intArrayOf(1, -1)) { val a = vtx(px[k], py[k], 0f, 0.2f * f, 1f * f, -0.35f * s * f); val b = vtx(px[k + 1], py[k + 1], 0f, 0.2f * f, 1f * f, -0.35f * s * f); val d = vtx(px[k + 1], py[k + 1] - w(k + 1) * 0.5f, s * w(k + 1), 0.2f * f, 1f * f, 0.5f * s * f); val e = vtx(px[k], py[k] - w(k) * 0.5f, s * w(k), 0.2f * f, 1f * f, 0.5f * s * f); tri(a, b, d); tri(a, d, e) }
                }
            }
            c(0x7A4B2C).mat(0.35f); for (i in 0..3) { val a = i * 1.571f; ball(0.6f + cos(a) * 0.24f, 3.98f, sin(a) * 0.24f, 0.2f, lat = 7, lon = 10) }
        },
        BallKind("parasol", "s:hole_w_parasol", tints = intArrayOf(0xE4574C, 0x2F9DB8, 0xF0A93A, 0x5BAE72)) {
            c(0xF4E9D4).mat(0.3f); rod(0f, 0f, 0f, 0f, 2.75f, 0f, 0.05f); at(0f, 0f, 0f) { gores(10, null, 0xFFF6E6, 0.02f, 2.72f, 0.62f, 2.56f, 1.15f, 2.24f, 1.5f, 1.86f) }; ct().mat(0.5f); ball(0f, 2.76f, 0f, 0.09f, lat = 6, lon = 8)
            for (i in 0..9) { val a = (i + 0.5f) * TWO_PI / 10; if (i % 2 == 0) ct() else c(0xFFF6E6); ball(cos(a) * 1.47f, 1.84f, sin(a) * 1.47f, 0.13f, 0.09f, 0.13f, 5, 8) }
        },
        BallKind("sandcastle", "s:hole_w_sandcastle") {
            c(0xE6C080).mat(0.1f, 0.03f); log(0f, 0f, 0f, 0.5f, 0.16f, 0.46f, seg = 18); pot(0f, 0.1f, 0.25f, 0.1f, 0.2f, 0.62f, 0.24f, 0.66f, 0.24f, 0.74f, 0f, 0.74f, seg = 14)
            for (k in 0..4) { val a = k * TWO_PI / 5 + 0.3f; at(cos(a) * 0.35f, 0.1f, sin(a) * 0.35f) { c(0xE6C080, 0.95f); pot(0f, 0f, 0.13f, 0f, 0.1f, 0.3f, 0.125f, 0.32f, 0.125f, 0.38f, 0f, 0.38f, seg = 10); c(0xEFCB8C); pot(0.13f, 0.37f, 0f, 0.55f, seg = 10) } }
            for (k in 0..5) { val a = k * TWO_PI / 6; c(0xEFCB8C); box(cos(a) * 0.19f, 0.78f, sin(a) * 0.19f, 0.045f, 0.045f, 0.045f, 0.015f) }; c(0x6B4A32).mat(0.1f); at(0f, 0.3f, 0.22f) { cut(discPath(10, 0.07f, 0.12f), 0.02f, 0.01f) }; flag(0f, 0.74f, 0f, 0.36f, 0xE4574C)
        },
        BallKind("shell", "s:hole_w_shell", tints = intArrayOf(0xF7A79A, 0xFAD0A8, 0xE9A8C0, 0xFBE7CC)) {
            for (k in -3..3) { val a = k * 0.36f; ct(if (k % 2 == 0) 1f else 0.9f).mat(0.4f, 0.25f); rod(0f, 0.03f, 0.09f, sin(a) * 0.15f, 0.055f, 0.09f - cos(a) * 0.19f, 0.02f, 0.036f, 7) }; ct(0.85f); ball(0f, 0.035f, 0.1f, 0.06f, 0.035f, 0.035f, 6, 9)
        },
        BallKind("bucket", "s:hole_w_bucket", tints = intArrayOf(0xE4574C, 0x2F9DB8, 0xF0B43A, 0x5BAE72)) {
            ct().mat(0.4f, 0.25f); pot(0f, 0f, 0.17f, 0f, 0.235f, 0.36f, 0.26f, 0.37f, 0.26f, 0.41f, 0.225f, 0.41f, 0.215f, 0.34f, seg = 18); c(0xE6C080).mat(0.1f, 0.02f); ball(0f, 0.33f, 0f, 0.215f, 0.12f, 0.215f, 7, 14, 0.45f)
            c(0xFFF6E6).mat(0.3f); at(0f, 0.4f, 0f, rx = -28f) { arc(0f, 0f, 0f, 0.245f, 0f, 180f, 0.016f, 12, 6) }; c(0xF4E9D4); rod(0.08f, 0.38f, 0.02f, 0.2f, 0.72f, -0.05f, 0.018f); ct(0.8f); ball(0.21f, 0.74f, -0.055f, 0.05f, 0.07f, 0.03f, 6, 9)
        },
        BallKind("deckchair", "s:hole_w_deckchair", tints = intArrayOf(0x2F9DB8, 0xE4574C, 0xF0A93A)) {
            c(WOOD).mat(0.25f); for (s in intArrayOf(-1, 1)) { rod(s * 0.42f, 0.05f, 0.75f, s * 0.42f, 1.15f, -0.62f, 0.035f); rod(s * 0.36f, 0.05f, -0.55f, s * 0.36f, 0.62f, 0.42f, 0.035f) }; rod(-0.44f, 1.15f, -0.62f, 0.44f, 1.15f, -0.62f, 0.035f); rod(-0.44f, 0.32f, 0.42f, 0.44f, 0.32f, 0.42f, 0.035f); rod(-0.4f, 0.05f, -0.55f, 0.4f, 0.05f, -0.55f, 0.03f)
            val py = floatArrayOf(1.13f, 0.66f, 0.40f, 0.30f, 0.33f); val pz = floatArrayOf(-0.62f, -0.40f, -0.12f, 0.16f, 0.42f)
            for (k in 0..3) for (j in -2..2) { val dy = py[k + 1] - py[k]; val dz = pz[k + 1] - pz[k]; val l = sqrt(dy * dy + dz * dz); if (j % 2 == 0) ct() else c(0xFFF6E6); mat(0.2f, 0.08f); at(j * 0.15f, (py[k] + py[k + 1]) / 2f, (pz[k] + pz[k + 1]) / 2f, rx = -Math.toDegrees(kotlin.math.atan2(dy, dz).toDouble()).toFloat()) { box(0f, 0f, 0f, 0.075f, 0.016f, l / 2f + 0.01f, 0.01f) } }
        },
        // ---- la ferme
        BallKind("pumpkin", "s:hole_w_pumpkin", tints = intArrayOf(0xEE8A2C, 0xE5732A, 0xF2A23C)) {
            for (i in 0..8) { val a = i * TWO_PI / 9; ct(if (i % 2 == 0) 1f else 0.93f).mat(0.3f, 0.15f); ball(cos(a) * 0.15f, 0.2f, sin(a) * 0.15f, 0.145f, 0.2f, 0.145f, 9, 11) }
            c(0x6E8A3C).mat(0.2f); worm(floatArrayOf(0f, 0.34f, 0f, 0.01f, 0.43f, 0f, 0.05f, 0.5f, 0.02f), 0.035f, 0.025f, 7); c(0x5F9A44); at(0.09f, 0.38f, 0.05f, rz = -18f, ry = 30f) { ball(0.06f, 0f, 0f, 0.09f, 0.012f, 0.07f, 5, 9) }
        },
        BallKind("hay", "s:hole_w_hay") {
            at(-0.55f, 0.72f, 0f, rz = -90f) { c(0xDDB35A).mat(0.08f, 0.02f); pot(0f, 0f, 0.66f, 0f, 0.72f, 0.07f, 0.72f, 1.03f, 0.66f, 1.1f, 0f, 1.1f, seg = 22)
                for (s in intArrayOf(-1, 1)) for (k in 0..3) { c(if (k % 2 == 0) 0xC99A45 else 0xEBCB7C).mat(0.08f, 0f); ring(0f, if (s < 0) 0.0f else 1.1f, 0f, 0.14f + 0.14f * k, 0.035f, 0.022f, 20, 5) }
                c(0xC08F3E); for (y in floatArrayOf(0.3f, 0.8f)) ring(0f, y, 0f, 0.722f, 0.018f, 0.03f, 24, 5) }
            c(0xE9C873).mat(0.05f, 0f); for (i in 0..16) { val a = i * 2.4f; val x = -0.5f + (i * 0.37f) % 1.0f; rod(x, 0.72f + sin(a) * 0.71f, cos(a) * 0.71f, x + 0.08f * sin(i * 1.3f), 0.72f + sin(a) * 0.8f, cos(a) * 0.8f, 0.012f, 0.006f, 5) }
        },
        BallKind("corn", "s:hole_w_corn") {
            c(0x7FA04A).mat(0.2f); rod(0f, 0f, 0f, 0f, 1.35f, 0f, 0.035f, 0.022f, 7); for (i in 0..5) at(0f, 0.25f + i * 0.17f, 0f, ry = i * 137f, rz = -38f) { c(if (i % 2 == 0) 0x86AA4C else 0xA3B957).mat(0.2f, 0.08f); ball(0.24f, 0f, 0f, 0.27f, 0.012f, 0.05f, 5, 9) }
            c(0xF3C23C).mat(0.35f); at(0.06f, 0.72f, 0.03f, rz = -14f) { ball(0f, 0.1f, 0f, 0.062f, 0.16f, 0.062f, 8, 9) }; c(0xE2C27C).mat(0.1f); for (i in 0..4) { val a = i * 1.257f; rod(0f, 1.32f, 0f, cos(a) * 0.1f, 1.56f, sin(a) * 0.1f, 0.012f, 0.008f, 5) }
        },
        BallKind("fence", "s:hole_w_fence", boxy = true) {
            for (s in intArrayOf(-1, 1)) { c(0xF3E8D2).mat(0.15f, 0.08f); box(s * 0.72f, 0.44f, 0f, 0.075f, 0.44f, 0.075f, 0.03f); pot(0.1f, 0.87f, 0f, 1.0f, seg = 4, x = s * 0.72f) }
            for (k in 0..1) { c(0xF3E8D2, 0.95f).mat(0.15f, 0.08f); box(0f, 0.34f + 0.3f * k, 0.09f, 0.94f, 0.07f, 0.03f, 0.02f) }
        },
        BallKind("barn", "s:hole_w_barn", boxy = true) {
            val w = 3.1f; val d = 3.7f; c(0xB9AC9C).mat(0.15f); box(0f, 0.22f, 0f, w + 0.08f, 0.22f, d + 0.08f, 0.08f); c(0xBF463A).mat(0.2f, 0.1f); box(0f, 2.1f, 0f, w, 1.9f, d, 0.1f)
            c(0xBF463A).mat(0.2f, 0.1f); for (s in intArrayOf(-1, 1)) at(0f, 3.95f, s * (d - 0.12f)) { cut(floatArrayOf(-w, 0f, w, 0f, w * 0.72f, 1.75f, 0f, 2.75f, -w * 0.72f, 1.75f), 0.12f, 0.03f) }
            // toit à deux pentes de chaque côté
            for (s in intArrayOf(-1, 1)) { c(0x6D7480).mat(0.22f, 0.1f); at(s * w * 0.88f, 4.82f, 0f, rz = -s * 64f) { box(0f, 0.1f, 0f, 1.12f, 0.11f, d + 0.35f, 0.08f) }; at(s * w * 0.36f, 6.25f, 0f, rz = -s * 24.5f) { box(0f, 0.1f, 0f, 1.26f, 0.11f, d + 0.35f, 0.08f) } }; rod(0f, 6.88f, -d - 0.32f, 0f, 6.88f, d + 0.32f, 0.13f)
            for (x in -5..5) { c(0xA83A30).mat(0.15f); box(x * 0.55f, 2.4f, d + 0.01f, 0.025f, 1.6f, 0.03f, 0.01f) }
            for (s in intArrayOf(-1, 1)) at(s * 0.78f, 1.7f, d + 0.06f) { c(0xCB5245).mat(0.2f); box(0f, 0f, 0f, 0.74f, 1.4f, 0.06f, 0.03f); c(CREAM).mat(0.2f); for (k in intArrayOf(-1, 1)) { box(k * 0.68f, 0f, 0.07f, 0.08f, 1.4f, 0.03f, 0.02f); box(0f, k * 1.32f, 0.07f, 0.74f, 0.08f, 0.03f, 0.02f); at(0f, 0f, 0.07f, rz = k * 62f) { box(0f, 0f, 0f, 1.42f, 0.07f, 0.02f, 0.015f) } } }
            at(0f, 5.0f, d + 0.05f) { c(CREAM).mat(0.2f); box(0f, 0f, 0f, 0.62f, 0.62f, 0.06f, 0.04f); c(0x5F3B25); box(0f, 0f, 0.05f, 0.5f, 0.5f, 0.04f, 0.02f); c(0xDDB35A).mat(0.05f, 0f); ball(0f, -0.25f, 0.08f, 0.44f, 0.26f, 0.14f, 6, 10) }
            for (s in intArrayOf(-1, 1)) at(s * w, 0f, 0f, ry = s * 90f) { for (x in floatArrayOf(-1.9f, 0f, 1.9f)) window(x, 2.5f, 0f, 0.42f, 0.5f, sill = false) }
        }
    )
    override val ALL: List<BallKind> = BallKinds.ALL + EXTRA.onEachIndexed { i, k -> k.index = BallKinds.ALL.size + i }
    private val byId = ALL.associateBy { it.id }
    override operator fun get(id: String): BallKind = byId.getValue(id)

    /**
     * Un objet vu par la physique : deux boîtes (le pied, puis le reste), tirées du maillage, à l'échelle 1.
     * Chaque boîte : centre x, y, z puis demi-côtés x, y, z. [fit] : rayon du trou à partir duquel il y passe.
     */
    class Shape(val box: Array<FloatArray>, val fit: Float, val h: Float) { val long = max(box[0][3], box[0][5]); val wide = box.maxOf { max(it[3], it[5]) }; val slim = min(box[0][3], box[0][5]) }
    lateinit var shapes: Array<Shape>; private set
    /** Modelage extra-fin, pour ce qu'un tout petit trou regarde de tout près (null : le modèle de près suffit). */
    val close = arrayOfNulls<BallMesh>(ALL.size)
    private const val SPLIT = 0.30f

    private fun shape(k: BallKind): Shape {
        val lo = Array(2) { floatArrayOf(1e9f, 1e9f, 1e9f) }; val hi = Array(2) { floatArrayOf(-1e9f, -1e9f, -1e9f) }; val d = k.near.data; val p = FloatArray(3)
        for (i in 0 until k.near.verts) { for (a in 0..2) p[a] = d.getFloat(i * BallMesh.STRIDE + 4 * a); val b = if (p[1] < SPLIT * k.h) 0 else 1; for (a in 0..2) { lo[b][a] = min(lo[b][a], p[a]); hi[b][a] = max(hi[b][a], p[a]) } }
        for (b in 0..1) if (lo[b][0] > hi[b][0]) { lo[b] = k.near.lo.copyOf(); hi[b] = k.near.hi.copyOf() }
        lo[0][1] = 0f; hi[0][1] = max(hi[0][1], min(SPLIT * k.h, lo[1][1])); lo[1][1] = min(lo[1][1], hi[0][1])
        val box = Array(2) { b -> floatArrayOf((lo[b][0] + hi[b][0]) / 2f, (lo[b][1] + hi[b][1]) / 2f, (lo[b][2] + hi[b][2]) / 2f, (hi[b][0] - lo[b][0]) / 2f, max(1e-3f, (hi[b][1] - lo[b][1]) / 2f), (hi[b][2] - lo[b][2]) / 2f) }
        // un objet long bascule et glisse dans un trou plus étroit que lui ; une maison passe à plat ; un grand mât attend un grand trou
        val a = min(k.hx, k.hz); val c = max(k.hx, k.hz); val f = box[0]; val flat = if (k.boxy) 0.98f * sqrt(f[3] * f[3] + f[5] * f[5]) else max(1.05f * a, 0.74f * c)
        return Shape(box, max(flat, 0.22f * k.h), k.h)
    }

    @Volatile var ready = false; private set
    @Volatile var refined = false; private set
    fun forget() = synchronized(close) { refined = false; close.fill(null) }
    /** Les modèles extra-fins, préparés après tout le reste : le jeu s'affiche sans les attendre. */
    fun refine() = synchronized(close) {      // (son propre verrou : un lieu qui s'ouvre n'attend pas)
        if (refined) return@synchronized
        for (k in ALL) if (k.size < 2.2f && k.near.count < 16000) close[k.index] = Clay(1.9f).also { k.make(it) }.bake()
        refined = true
    }
    /** Modèle tout (une fois par processus, hors du fil principal). */
    @Synchronized fun build() {
        if (ready) return
        BallKinds.build(); EXTRA.forEach { it.build() }; shapes = Array(ALL.size) { shape(ALL[it]) }
        ready = true
    }
}
