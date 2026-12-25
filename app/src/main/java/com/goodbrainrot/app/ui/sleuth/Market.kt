package com.goodbrainrot.app.ui.sleuth

import android.opengl.Matrix
import com.goodbrainrot.app.ui.forest.BARK
import com.goodbrainrot.app.ui.forest.CLOTH
import com.goodbrainrot.app.ui.forest.Clearing
import com.goodbrainrot.app.ui.forest.ForestLight
import com.goodbrainrot.app.ui.forest.LEAF
import com.goodbrainrot.app.ui.forest.MOSS
import com.goodbrainrot.app.ui.forest.SMOOTH
import com.goodbrainrot.app.ui.forest.STONE
import com.goodbrainrot.app.ui.forest.WOOD
import com.goodbrainrot.app.ui.forest.frond
import com.goodbrainrot.app.ui.forest.leaflet
import com.goodbrainrot.app.ui.forest.rope
import com.goodbrainrot.app.ui.forest.sheet
import com.goodbrainrot.app.ui.forest.shroom
import com.goodbrainrot.app.ui.forest.wild
import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.garden.SN
import com.goodbrainrot.app.ui.garden.sstep
import com.goodbrainrot.app.ui.toy.ToyLight
import com.goodbrainrot.app.ui.toy.ToyScene
import com.goodbrainrot.app.ui.toy.brick
import com.goodbrainrot.app.ui.toy.drum
import com.goodbrainrot.app.ui.toy.paint
import com.goodbrainrot.app.ui.toy.paintMix
import com.goodbrainrot.app.ui.toy.pebble
import com.goodbrainrot.app.ui.toy.rgb
import com.goodbrainrot.app.ui.toy.turned
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random


private const val TAU = 6.2831853f

/** Le marché de la clairière, par un bel après-midi : un étal sous sa toile rayée, des caisses, un tonneau, un banc, un sac. */
internal class Market(b: MB) : Place(b, 51, Site.MARKET) {
    private val land = Clearing(MB())
    private val stall: SMesh; private val awning: SMesh; private val skirt: SMesh; private val goods: SMesh; private val crate: SMesh; private val crateLid: SMesh; private val barrel: SMesh; private val barrelLid: SMesh
    private val bench: SMesh; private val rugOnBench: SMesh; private val sack: SMesh; private val sackTop: SMesh; private val basket: SMesh; private val basketLid: SMesh; private val tree: SMesh; private val crown: SMesh; private val bush: SMesh; private val flags: SMesh; private val barrow: SMesh
    override val all: List<SMesh>
    override val hero = floatArrayOf(-0.42f, 0.700f, -0.72f)
    override val dapple = 0.85f
    override val frame = floatArrayOf(0.98f, -0.5f, 4.4f, 3.0f); override val frameTall = floatArrayOf(1.12f, -0.5f, 3.75f, 3.2f)
    override val marks = Marks(other = floatArrayOf(0.62f, -1.30f, -12f), otherTall = floatArrayOf(0.60f, -1.25f, -12f), friend = floatArrayOf(-1.62f, 0.52f, 28f), friendTall = floatArrayOf(-1.34f, 0.70f, 28f), aside = mapOf(Spot.TREE to floatArrayOf(-0.95f, 0.80f)),
        guests = listOf(floatArrayOf(-1.42f, -0.55f), floatArrayOf(1.42f, 0.72f), floatArrayOf(-0.62f, 0.36f)), guestsTall = listOf(floatArrayOf(-1.30f, -0.60f), floatArrayOf(1.22f, 0.70f), floatArrayOf(-0.52f, 0.36f)), feast = floatArrayOf(0.40f, 0.42f), otherFeast = floatArrayOf(0.98f, -0.10f), otherFeastTall = floatArrayOf(0.90f, -0.10f))

    /** Une caisse à claire-voie, ouverte en haut. */
    private fun MB.slats(w: Float, h: Float, d: Float, c: FloatArray, n: Int = 3) { for (s in intArrayOf(-1, 1)) for (i in 0 until n) { val y = h * (i + 0.5f) / n; board(0f, y, s * d, w, h / n / 2f * 0.86f, 0.012f, c, 0.008f); board(s * w, y, 0f, 0.012f, h / n / 2f * 0.86f, d, c, 0.008f) }
        for (x in intArrayOf(-1, 1)) for (z in intArrayOf(-1, 1)) board(x * (w - 0.012f), h / 2f, z * (d - 0.012f), 0.022f, h / 2f, 0.022f, walnut, 0.006f); board(0f, 0.012f, 0f, w, 0.010f, d, oak, 0.004f) }
    private fun MB.apple(x: Float, y: Float, z: Float, r: Float, c: FloatArray, k: Int) { wild(SMOOTH, 0.38f) { pebble(x, y, z, r, r * 0.94f, r, 12, 16, 2.1f) { a, q, d -> val s = SN.vn(atan2(a, d) * 3f + k, q * 3f, 7); paintMix(c, rgb(0xE8C860), 0.45f * sstep(0.55f, 0.85f, s)) } }; wild(WOOD, 0.05f) { paint(walnut); rope(floatArrayOf(x, y + r * 0.85f, z, x + 0.004f, y + r * 1.25f, z), 0.004f, 0.005f, 5, 1) } }
    private fun MB.cabbage(x: Float, y: Float, z: Float, r: Float) { wild(LEAF, 0.12f) { paint(rgb(0xB9D07A)); pebble(x, y + r * 0.8f, z, r * 0.72f, r * 0.72f, r * 0.72f, 12, 16); for (i in 0 until 14) { push(); translate(x, y + r * 0.10f, z); rotate(i * 137.5f, 0f, 1f, 0f); rotate(16f + 42f * (i / 14f), 1f, 0f, 0f); paintMix(rgb(0xA9C66A), rgb(0x5E8A44), i / 14f); translate(0f, 0f, r * (0.36f + 0.28f * i / 14f)); leaf(r * 1.35f, r * 0.62f, 0.42f, -0.55f); pop() } } }
    private fun MB.gourd(x: Float, y: Float, z: Float, r: Float) { wild(SMOOTH, 0.22f) { val s = nv; pebble(x, y + r * 0.70f, z, r, r * 0.72f, r, 18, 44, 2.15f) { a, _, d -> paint(rgb(0xD9782C), 0.80f + 0.24f * abs(cos(atan2(a, d) * 5f))) }; for (i in s until nv) { val o = i * 12; val dx = v[o] - x; val dz = v[o + 2] - z; if (dx * dx + dz * dz > 4f * r * r) continue; val k = 1f - 0.075f * abs(sin(atan2(dx, dz) * 5f)).let { 1f - it }.pow(3); v[o] = x + dx * k; v[o + 2] = z + dz * k } }; wild(BARK, 0.02f) { paint(rgb(0x7A7A48)); rope(floatArrayOf(x, y + r * 1.30f, z, x + 0.01f, y + r * 1.55f, z, x + 0.05f, y + r * 1.72f, z), 0.024f, 0.014f, 8, 3) } }

    init {
        val cloth = rgb(0xE9DDC2); val brick = rgb(0xB5503A)
        // ---- l'étal : quatre poteaux, un plateau, une étagère dessous
        stall = take { at(SX, 0f, SZ) { for (x in intArrayOf(-1, 1)) { for (z in intArrayOf(-1, 1)) wild(BARK, 0.03f) { paint(rgb(0xA98566)); rope(floatArrayOf(x * 0.84f, -0.02f, z * 0.30f, x * 0.845f, 0.9f, z * 0.30f, x * 0.84f, if (z < 0) 1.98f else 1.72f, z * 0.32f), 0.036f, 0.030f, 12, 5) }
                wild(CLOTH, 0f) { paint(rgb(0xC9AE7C)); at(x * 0.84f, 0.62f, 0.30f) { for (k in 0..3) hoop(0.041f, -0.02f + k * 0.014f, 0.008f, 6, 20) } } }
            for (i in 0..3) board(0f, 0.665f, -0.27f + i * 0.18f, 0.92f, 0.022f, 0.087f, pale, 0.012f, 0.14f); board(0f, 0.60f, 0.30f, 0.86f, 0.045f, 0.018f, oak, 0.012f)
            for (z in intArrayOf(-1, 1)) wild(BARK, 0.03f) { paint(rgb(0xA98566)); rope(floatArrayOf(-0.98f, if (z < 0) 1.96f else 1.70f, z * 0.32f, 0f, if (z < 0) 1.97f else 1.70f, z * 0.32f, 0.98f, if (z < 0) 1.96f else 1.70f, z * 0.32f), 0.028f, 0.028f, 10, 3) } } }
        // la toile rayée, son bord festonné qui pend devant
        awning = take { at(SX, 0f, SZ) { val stripe = { v: Float, k: Float -> paint(if ((((v + 1f) * 4.5f).toInt()) % 2 == 0) brick else cloth, k) }
            wild(CLOTH, 0f) { sheet(14, 73, floatArrayOf(0f, 1f, 0.3f), { u, v, r -> r[0] = v * 1.04f; r[2] = -0.46f + 0.98f * u; r[1] = 2.02f - 0.34f * u - 0.045f * sin(PIF * u) * (0.7f + 0.3f * cos(v * 7f)) + 0.006f * sin(v * 28.27f) }) { u, v -> stripe(v, 0.92f + 0.08f * u) }
                sheet(5, 145, floatArrayOf(0f, 0.1f, 1f), { u, v, r -> val sc = abs(sin((v + 1f) * 4.5f * PIF)).pow(0.55f); r[0] = v * 1.04f; r[1] = 1.683f - u * (0.055f + 0.095f * sc); r[2] = 0.52f + 0.020f * u + 0.006f * sin(v * 28.27f) }) { u, v -> stripe(v, 0.94f - 0.10f * u) } } } }
        // la nappe de l'étal : elle se relève
        skirt = take { val rows = 9; val cols = 90; wild(CLOTH, 0f) { sheet(rows + 1, cols + 1, floatArrayOf(0f, 0.1f, 1f), { u, v, r -> val w = sin(v * 21f) + 0.35f * sin(v * 34f + 1f); r[0] = v * 0.90f; r[1] = -0.53f * u * (1f + 0.02f * w); r[2] = 0.012f + u * (0.028f + 0.026f * w) }) { u, v -> val w = 0.5f + 0.5f * sin(v * 21f); val band = u > 0.80f && u < 0.92f; paint(if (band) rgb(0x4F7F86) else cloth, 1f, 0.70f + 0.30f * w) } } }
        // ---- sur l'étal, de chaque côté : des pommes, des choux, une citrouille
        goods = take { at(SX - 0.60f, 0.687f, SZ) { slats(0.21f, 0.13f, 0.20f, honey, 2); wild(SMOOTH, 0f) { paint(rgb(0x4A3422)); brick(0f, 0.05f, 0f, 0.19f, 0.03f, 0.18f, 0.004f) }; for (i in 0 until 15) { val x = -0.135f + 0.068f * (i % 5); val z = -0.11f + 0.11f * (i / 5); apple(x + 0.012f * (i / 5 % 2), 0.125f + 0.012f * SN.hash(i, 2, 2), z, 0.048f, if (i % 4 == 3) rgb(0xA9B84A) else rgb(0xB8322A), i) }; for (i in 0 until 5) apple(-0.09f + 0.075f * i * 0.62f, 0.190f, -0.05f + 0.06f * (i % 2), 0.046f, rgb(0xBE382C), 30 + i) }
            at(SX + 0.62f, 0.687f, SZ) { cabbage(-0.12f, 0f, 0.08f, 0.125f); cabbage(0.13f, 0f, 0.12f, 0.115f); gourd(0.02f, 0f, -0.12f, 0.150f) }
            // par terre, devant : deux citrouilles
            gourd(SX - 1.02f, 0f, SZ + 0.52f, 0.17f); gourd(SX - 1.28f, 0f, SZ + 0.30f, 0.12f) }
        // ---- la caisse et son couvercle
        crate = take { slats(0.29f, 0.36f, 0.23f, honey); wild(SMOOTH, 0f) { paint(rgb(0x2E2015)); brick(0f, 0.17f, 0f, 0.272f, 0.155f, 0.212f, 0.004f) }; wild(SMOOTH, 0.02f) { paint(rgb(0xD0702E)); pebble(0f, 0.19f, 0.244f, 0.032f, 0.075f, 0.006f, 8, 14, 1.7f, -0.5f) }; wild(LEAF, 0.1f) { for (s in -1..1) { push(); translate(0f, 0.255f, 0.246f); rotate(s * 26f, 0f, 0f, 1f); paint(rgb(0x5E8A3C)); leaf(0.060f, 0.012f, 0.2f, 0f); pop() } } }
        crateLid = take { for (i in 0..2) board(0f, 0.014f, 0.08f + i * 0.155f, 0.305f, 0.013f, 0.073f, pale, 0.008f); for (x in intArrayOf(-1, 1)) board(x * 0.20f, 0.034f, 0.235f, 0.028f, 0.010f, 0.225f, oak, 0.006f) }
        // ---- le tonneau : des douves, deux cercles de fer
        barrel = take { wild(WOOD, 0.12f) { spun(FloatArray(15) { 0.70f * it / 14f }, FloatArray(15) { val t = it / 14f * 2f - 1f; 0.285f - 0.055f * t * t }, 96, { u, _ -> 1f - 0.028f * (1f - abs(sin(u * PIF * 16f))).pow(6) }) { u, v -> paint(oak, (0.84f + 0.30f * SN.hash((u * 16f).toInt() % 16, 3, 5)) * (0.72f + 0.28f * sstep(0f, 0.2f, v))) } }
            wild(SMOOTH, 0.40f) { paint(rgb(0x5A5856)); for ((y, r) in listOf(0.10f to 0.262f, 0.23f to 0.283f, 0.47f to 0.283f, 0.60f to 0.262f)) spun(floatArrayOf(y - 0.024f, y - 0.022f, y + 0.022f, y + 0.024f), floatArrayOf(r - 0.004f, r + 0.007f, r + 0.007f, r - 0.004f), 60) }
            wild(SMOOTH, 0f) { paint(rgb(0x24180F)); drum(0f, 0.655f, 0f, 0.212f, 0.020f, 0.004f, 40) } }
        barrelLid = take { for (i in -2..2) { val w = 0.205f * sqrt(max(0f, 1f - (i / 2.6f).pow(2))); board(0f, 0.012f, i * 0.083f, w, 0.012f, 0.039f, pale, 0.007f) }; board(0f, 0.032f, 0f, 0.026f, 0.010f, 0.185f, walnut, 0.006f); wild(WOOD, 0.2f) { paint(walnut); pebble(0f, 0.062f, 0f, 0.030f, 0.026f, 0.030f, 10, 14) } }
        // ---- le banc, et le plaid qui pend devant
        bench = take { for (z in floatArrayOf(-0.075f, 0.075f)) board(0f, 0.345f, z, 0.47f, 0.022f, 0.070f, honey, 0.014f, 0.16f); for (x in intArrayOf(-1, 1)) { board(x * 0.36f, 0.165f, 0f, 0.026f, 0.165f, 0.125f, walnut, 0.012f); board(x * 0.36f, 0.300f, 0f, 0.030f, 0.024f, 0.140f, oak, 0.008f) }; board(0f, 0.15f, 0f, 0.34f, 0.022f, 0.018f, oak, 0.008f) }
        rugOnBench = take { val a = rgb(0x4F7F86); val c = rgb(0xE3CFA6); val r0 = rgb(0xB8493C)
            fun tartan(u: Float, v: Float) { val p = abs(((v * 5f + 20f) % 1f) - 0.5f) < 0.13f; val q = abs(((u * 4f) % 1f) - 0.5f) < 0.15f; if (p && q) paint(r0) else if (p || q) paint(c) else paint(a, 0.92f + 0.12f * SN.hash((u * 40f).toInt(), (v * 40f + 80f).toInt(), 3)) }
            wild(CLOTH, 0f) { sheet(22, 30, floatArrayOf(0f, 0.6f, 1f), { u, v, r -> val w = 0.5f + 0.5f * sin(v * 9f); r[0] = v * 0.30f; if (u < 0.35f) { r[1] = 0.012f; r[2] = -0.15f + 0.15f * u / 0.35f } else { val t = (u - 0.35f) / 0.65f; r[1] = 0.012f - 0.31f * t - 0.010f * sstep(0f, 0.1f, t); r[2] = 0.012f * sin(min01(t * 8f) * 1.57f) + 0.030f * t * w } }) { u, v -> tartan(u, v) }
                for (i in 0 until 24) { val v = i / 23f * 2f - 1f; paint(c); rope(floatArrayOf(v * 0.295f, -0.300f, 0.030f * (0.5f + 0.5f * sin(v * 9f)), v * 0.297f, -0.330f, 0.034f * (0.5f + 0.5f * sin(v * 9f))), 0.005f, 0.003f, 5, 1) } } }
        // ---- le sac de toile et son col, qui s'ouvre
        sack = take { wild(CLOTH, 0f) { pebble(0f, 0.17f, 0f, 0.185f, 0.19f, 0.150f, 18, 30, 2.7f, 0.12f) { x, y, z -> val f = 0.5f + 0.5f * sin(atan2(x, z) * 9f + y * 3f); paint(rgb(0xC9AE7C), 0.84f + 0.16f * f, 0.7f + 0.3f * sstep(-0.8f, 0f, y)) } }; wild(SMOOTH, 0.02f) { paint(rgb(0x7A4A34)); for (i in 0..5) { val a = i * TAU / 6f; pebble(0.045f * sin(a), 0.18f + 0.045f * cos(a), 0.148f, 0.018f, 0.026f, 0.004f, 6, 10) }; paint(rgb(0xD9A23C)); pebble(0f, 0.18f, 0.150f, 0.018f, 0.018f, 0.005f, 6, 10) } }
        sackTop = take { wild(CLOTH, 0f) { spun(floatArrayOf(0f, 0.018f, 0.045f, 0.075f, 0.105f), floatArrayOf(0.115f, 0.075f, 0.058f, 0.085f, 0.115f), 60, { u, v -> 1f + 0.13f * sin(u * TAU * 10f) * sstep(0f, 0.5f, v) }) { u, _ -> paint(rgb(0xC9AE7C), 0.82f + 0.18f * (0.5f + 0.5f * sin(u * TAU * 10f))) }; paint(rgb(0xB8443A)); at(0f, 0.045f, 0f) { hoop(0.062f, 0f, 0.010f, 7, 24); for (s in intArrayOf(-1, 1)) rope(floatArrayOf(0f, 0f, 0.064f, s * 0.035f, 0.022f, 0.085f, s * 0.050f, -0.015f, 0.090f, 0f, 0f, 0.068f, s * 0.030f, -0.055f, 0.085f), 0.007f, 0.005f, 6, 4) } } }
        basket = take { wicker(0.25f, false) }; basketLid = take { wicker(0.25f, true) }
        // ---- le jeune arbre, à gauche : un tronc, un houppier qu'on ne voit que d'en bas, un buisson au pied
        tree = take { wild(BARK, 0.02f) { val n = 16; spun(FloatArray(n) { 3.6f * (it / (n - 1f)).pow(1.3f) }, FloatArray(n) { val y = 3.6f * (it / (n - 1f)).pow(1.3f); 0.150f * (1f + 0.75f * exp(-y / 0.14f) - 0.10f * y) }, 40, { u, v -> 1f + 0.10f * (SN.fbm(u * 7f, v * 6f, 3, 8, 7, 0) - 0.5f) * 2f + exp(-v * 14f) * 0.25f * sin(u * TAU * 4f) }) { _, _ -> paint(rgb(0xAF8A70)) } }
            wild(BARK, 0.02f) { paint(rgb(0xAF8A70)); rope(floatArrayOf(0f, 1.75f, 0f, 0.28f, 2.10f, 0.08f, 0.62f, 2.34f, 0.12f), 0.055f, 0.022f, 10, 4); rope(floatArrayOf(0f, 2.05f, 0f, -0.22f, 2.36f, 0.12f, -0.42f, 2.70f, 0.18f), 0.048f, 0.022f, 10, 4) } }
        crown = take { val lite = rgb(0xA9BE4C); val deep = rgb(0x4C6E30); wild(LEAF, 0.12f) { for (i in 0 until 420) { val k = i % 5; val c = listOf(floatArrayOf(0.62f, 2.46f, 0.14f, 0.40f), floatArrayOf(-0.42f, 2.78f, 0.18f, 0.44f), floatArrayOf(0.12f, 2.95f, 0.05f, 0.52f), floatArrayOf(0.95f, 2.72f, 0.0f, 0.38f), floatArrayOf(-0.05f, 2.62f, 0.28f, 0.34f))[k]; val h = 1f - 2f * rnd.nextFloat(); val a = rnd.nextFloat() * TAU; val q = sqrt(1f - h * h); val r = c[3] * (0.72f + 0.28f * rnd.nextFloat())
                push(); translate(c[0] + q * sin(a) * r, c[1] + h * r * 0.72f, c[2] + q * cos(a) * r); rotate(a * 57.3f, 0f, 1f, 0f); rotate(100f + 60f * rnd.nextFloat(), 1f, 0f, 0f); paintMix(deep, lite, (0.45f + 0.4f * h + 0.35f * rnd.nextFloat()).coerceIn(0f, 1f)); leaflet(0.13f + 0.05f * rnd.nextFloat(), 0.050f, 0.3f, 0.4f); pop() } } }
        bush = take { val lf = rgb(0x86A640); val df = rgb(0x35582E); for (i in 0 until 13) { push(); rotate(i * 47f, 0f, 1f, 0f); rotate(18f + 34f * SN.hash(i, 2, 7), 1f, 0f, 0f); frond(0.46f + 0.20f * SN.hash(i, 3, 7), 0.15f, 12, 2, 0.40f, 0.05f, lf, df, 0.12f, 0.007f, i); pop() } }
        // ---- une guirlande de fanions entre les arbres, et une charrette de foin au fond
        flags = take { val c = hue(0xB5503A, 0xE3CFA6, 0x4F7F86, 0xD9A23C); val n = 40; val p = FloatArray((n + 1) * 3); for (i in 0..n) { val t = i / n.toFloat(); p[i * 3] = -2.05f + 4.55f * t; p[i * 3 + 1] = 2.62f - 0.42f * 4f * t * (1f - t) + 0.10f * t; p[i * 3 + 2] = -1.25f - 0.75f * t }; wild(CLOTH, 0f) { paint(rgb(0xC9AE7C)); rope(p, 0.007f, 0.007f, 6, 1) }
            wild(CLOTH, 0f) { for (i in 0 until 19) { val k = 1 + i * 2; val x = p[k * 3]; val y = p[k * 3 + 1]; val z = p[k * 3 + 2]; sheet(6, 7, floatArrayOf(0f, 0f, 1f), { u, v, r -> r[0] = x + v * 0.072f * (1f - u); r[1] = y - 0.005f - 0.165f * u; r[2] = z + 0.018f * sin(u * 3f + i) }) { u, _ -> paint(c[i % 4], 1f - 0.08f * u) } } } }
        barrow = take { at(2.35f, 0f, -2.15f, -28f) { board(0f, 0.42f, 0f, 0.46f, 0.025f, 0.30f, honey, 0.012f); for (s in intArrayOf(-1, 1)) { board(0f, 0.55f, s * 0.30f, 0.46f, 0.10f, 0.016f, oak, 0.010f); at(s * 0f + 0.10f, 0.30f, s * 0.36f) { push(); rotate(90f, 1f, 0f, 0f); wild(WOOD, 0.08f) { paint(walnut); hoop(0.27f, 0f, 0.028f, 8, 36); for (k in 0 until 4) { val a = k * PIF / 4f; rope(floatArrayOf(-sin(a) * 0.26f, 0f, -cos(a) * 0.26f, 0f, 0f, 0f, sin(a) * 0.26f, 0f, cos(a) * 0.26f), 0.012f, 0.012f, 6, 1) }; paint(oak); pebble(0f, 0f, 0f, 0.05f, 0.05f, 0.05f, 10, 14) }; pop() } }; for (s in intArrayOf(-1, 1)) wild(WOOD, 0.1f) { paint(oak); rope(floatArrayOf(-0.40f, 0.40f, s * 0.24f, -0.75f, 0.36f, s * 0.24f, -1.05f, 0.30f, s * 0.24f), 0.022f, 0.020f, 8, 3) }
                wild(CLOTH, 0f) { pebble(0f, 0.60f, 0f, 0.42f, 0.26f, 0.27f, 14, 24, 2.3f) { _, y, _ -> paint(rgb(0xD0AA58), 0.80f + 0.2f * y) } }; wild(LEAF, 0.05f) { for (i in 0 until 190) { val a = rnd.nextFloat() * TAU; val h = rnd.nextFloat(); push(); translate(sin(a) * 0.40f * sqrt(1f - h * h * 0.8f), 0.60f + 0.24f * h, cos(a) * 0.25f * sqrt(1f - h * h * 0.8f)); rotate(rnd.nextInt(360).toFloat(), 0f, 1f, 0f); rotate(40f + 80f * rnd.nextFloat(), 1f, 0f, 0f); paint(rgb(0xDDB964), 0.75f + 0.4f * rnd.nextFloat()); leaflet(0.16f, 0.006f, 0.2f, 0.3f); pop() } } } }
        all = land.all + listOf(stall, awning, skirt, goods, crate, crateLid, barrel, barrelLid, bench, rugOnBench, sack, sackTop, basket, basketLid, tree, crown, bush, flags, barrow)
    }
    private fun min01(x: Float) = x.coerceIn(0f, 1f)

    override fun spot(s: Spot): FloatArray = when (s) { Spot.CLOTH -> floatArrayOf(SX, 0.34f, SZ + 0.38f, 0.40f); Spot.CRATE -> floatArrayOf(CX, 0.22f, CZ, 0.36f); Spot.BARREL -> floatArrayOf(BX, 0.42f, BZ, 0.40f); Spot.BENCH -> floatArrayOf(NX, 0.26f, NZ + 0.1f, 0.42f); Spot.SACK -> floatArrayOf(KX, 0.20f, KZ, 0.28f); Spot.BASKET -> floatArrayOf(PX, 0.20f, PZ, 0.30f); Spot.TREE -> floatArrayOf(TX, 0.75f, TZ, 0.55f); else -> floatArrayOf(0f, 0.5f, 0f, 0.3f) }
    override fun mouth(s: Spot): FloatArray = when (s) { Spot.CLOTH -> floatArrayOf(SX + 0.10f, 0.12f, SZ + 0.62f); Spot.CRATE -> floatArrayOf(CX, 0.40f, CZ + 0.05f); Spot.BARREL -> floatArrayOf(BX - 0.05f, 0.74f, BZ + 0.08f); Spot.BENCH -> floatArrayOf(NX - 0.10f, 0.12f, NZ + 0.32f); Spot.SACK -> floatArrayOf(KX, 0.40f, KZ + 0.03f); Spot.BASKET -> floatArrayOf(PX, 0.30f, PZ + 0.04f); Spot.TREE -> floatArrayOf(TX + 0.42f, 0.16f, TZ + 0.42f); else -> floatArrayOf(0f, 0.5f, 0f) }

    override fun light(l: ToyLight, away: Float, lit: Float, t: Float) { ForestLight.golden(l, away); l.fogStart = away + 3f; l.rim[0] = 2.2f; l.rim[1] = 1.5f; l.rim[2] = 0.9f }
    override fun draw(g: ToyScene, t: Float, open: FloatArray, lit: Float, wide: Boolean) {
        val id = ToyScene.IDENT; fun o(s: Spot) = open[s.ordinal].coerceIn(0f, 1.15f)
        g.put(stall, id, 0f, true, false); g.put(goods, id, 0f, true, false).twoSided = true; g.put(awning, set { mv(0f, 0.004f * sin(t * 1.3f), 0f) }, 0f, true, false).twoSided = true
        g.put(skirt, set { mv(SX, 0.645f, SZ + 0.325f); turn(-10f * o(Spot.CLOTH), 1f, 0f, 0f); scl(1f, 1f - 0.72f * o(Spot.CLOTH), 1f + 1.2f * o(Spot.CLOTH)) }, 0f, true, false).twoSided = true
        g.put(crate, set { mv(CX, 0f, CZ); turn(-16f, 0f, 1f, 0f) }, 0f, true, false); g.put(crateLid, set { mv(CX, 0f, CZ); turn(-16f, 0f, 1f, 0f); mv(0f, 0.362f, -0.235f); turn(-82f * o(Spot.CRATE), 1f, 0f, 0f) }, 0f, true, false)
        g.put(barrel, set { mv(BX, 0f, BZ); turn(40f, 0f, 1f, 0f) }, 0f, true, false); g.put(barrelLid, set { val k = o(Spot.BARREL); mv(BX + 0.24f * k, 0.678f + 0.16f * k, BZ - 0.05f * k); turn(-58f * k, 0f, 0f, 1f) }, 0f, true, false)
        g.put(bench, set { mv(NX, 0f, NZ); turn(-20f, 0f, 1f, 0f) }, 0f, true, false); g.put(rugOnBench, set { val k = o(Spot.BENCH); mv(NX, 0.368f, NZ); turn(-20f, 0f, 1f, 0f); mv(0f, 0f, 0.150f); turn(-96f * k, 1f, 0f, 0f) }, 0f, true, false).twoSided = true
        g.put(sack, set { mv(KX, 0f, KZ); turn(18f, 0f, 1f, 0f); val k = o(Spot.SACK); scl(1f + 0.05f * k, 1f - 0.06f * k, 1f + 0.05f * k) }, 0f, true, false); g.put(sackTop, set { val k = o(Spot.SACK); mv(KX, 0.325f, KZ); turn(18f, 0f, 1f, 0f); turn(-64f * k, 1f, 0f, 0f); scl(1f + 0.4f * k, 1f, 1f + 0.4f * k) }, 0f, true, false).twoSided = true
        g.put(basket, set { mv(PX, 0f, PZ) }, 0f, true, false); g.put(basketLid, set { mv(PX, 0.312f, PZ - 0.25f); turn(-78f * o(Spot.BASKET), 1f, 0f, 0f) }, 0f, true, false)
        val sway = 0.5f * sin(t * 0.8f); val k = o(Spot.TREE); g.put(tree, set { mv(TX, -0.03f, TZ); turn(7f * k + 0.15f * sway, 0f, 0f, 1f) }, 0f, true, false); g.put(crown, set { mv(TX, -0.03f, TZ); turn(7f * k + sway, 0f, 0f, 1f) }, 0f, true, false).twoSided = true; g.put(bush, set { mv(TX + 0.24f, -0.02f, TZ + 0.20f); turn(-34f * k + sway, 0f, 0f, 1f); scl(1f, 1f - 0.25f * k, 1f) }, 0f, true, false).twoSided = true
        g.put(flags, set { mv(0f, 0.01f * sin(t * 1.1f), 0f) }, 0f, false, false).twoSided = true; g.put(barrow, id, 0f, true, false).twoSided = true
        land.draw(g, t, false, wide)
    }
    override fun air(g: SleuthScene, dt: Float, lit: Float) { super.air(g, dt, lit); if (g.rf(0f, 1f) < dt * 0.35f) g.part(com.goodbrainrot.app.ui.forest.ForestScene.PAPER, g.rf(-2f, 2f), 3f, g.rf(-2.2f, 0.4f), g.rf(0.030f, 0.045f), g.rf(-0.2f, 0.2f), -0.35f, 0f, 6f, 0.05f, 0.4f, 0.80f, 0.52f, 0.20f) }

    private companion object { const val PIF = 3.1415927f; const val SX = -0.42f; const val SZ = -0.86f; const val CX = 1.12f; const val CZ = -0.55f; const val BX = 1.72f; const val BZ = -1.02f; const val NX = 1.52f; const val NZ = 0.36f; const val KX = 0.42f; const val KZ = 0.28f; const val PX = -0.62f; const val PZ = 0.40f; const val TX = -1.98f; const val TZ = -0.92f }
}
