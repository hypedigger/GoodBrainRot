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

import kotlin.math.min

private const val TAU = 6.2831853f

/** Le jardin aux lanternes, à la tombée du jour : de vieilles dalles, un puits, un banc de pierre, une grande jarre, un arbre en fleurs, un terrier. */
internal class Garden(b: MB) : Place(b, 111, Site.GARDEN) {
    private val land = Clearing(MB()).also { it.lanterns() }; private val slab: SMesh; private val under: SMesh; private val well: SMesh; private val wellRoof: SMesh; private val lid: SMesh; private val bench: SMesh; private val throwOver: SMesh; private val jar: SMesh; private val plant: SMesh; private val mound: SMesh; private val hatch: SMesh; private val tree: SMesh; private val crown: SMesh; private val bush: SMesh; private val stake: SMesh; private val beds: SMesh
    override val all: List<SMesh>
    override val hero = floatArrayOf(-0.42f, 0.45f, -0.50f)
    override val painting = "arena_jardin"; override val horizon = floatArrayOf(0.66f, 0.66f)
    override val frame = floatArrayOf(0.98f, -0.5f, 4.4f, 3.0f); override val frameTall = floatArrayOf(1.12f, -0.5f, 3.75f, 3.2f)
    override val marks = Marks(friend = floatArrayOf(-1.52f, 0.56f, 28f), friendTall = floatArrayOf(-1.28f, 0.72f, 28f), other = floatArrayOf(0.42f, -1.22f, -14f), aside = mapOf(Spot.TREE to floatArrayOf(-0.92f, 0.86f)),
        guests = listOf(floatArrayOf(-1.12f, -0.40f), floatArrayOf(1.02f, 0.88f), floatArrayOf(0.34f, -0.72f)), guestsTall = listOf(floatArrayOf(-1.08f, -0.35f), floatArrayOf(1.04f, 0.88f), floatArrayOf(0.34f, -0.72f)), feast = floatArrayOf(0.10f, 0.42f), feastTall = floatArrayOf(0.10f, 0.42f), sorry = floatArrayOf(0.04f, 0.74f), otherFeast = floatArrayOf(0.96f, -0.02f), otherFeastTall = floatArrayOf(0.92f, -0.02f))
    private val grey = rgb(0x8C8894)
    /** Un bloc de pierre taillée à la main. */
    private fun MB.stone(x: Float, y: Float, z: Float, w: Float, h: Float, d: Float, k: Int, c: FloatArray = grey, e: Float = 5f, lat: Int = 9, lon: Int = 20) { val q = nv; wild(STONE, 0.08f) { pebble(x, y, z, w, h, d, lat, lon, e) { _, dy, _ -> paint(c, 0.86f + 0.24f * SN.hash(k, 1, 3), 0.55f + 0.45f * sstep(-1f, 0.4f, dy)) } }; for (i in q until nv) { val o = i * 12; val n = SN.fbm3(v[o] * 3.3f + k, v[o + 1] * 3.3f, v[o + 2] * 3.3f, 3, k) - 0.5f; for (a in 0..2) v[o + a] += v[o + 3 + a] * n * 0.16f * min(h, min(w, d)) } }

    init {
        val lite = rgb(0xD98AA8); val deep = rgb(0x7A3A5E); val teal = rgb(0x4F7F86)
        slab = take { stone(0f, 0.045f, 0f, 0.34f, 0.048f, 0.27f, 3, rgb(0x9A94A0), 4f, 10, 30) }; under = take { wild(MOSS, 0f) { paint(rgb(0x4A3428)); pebble(0f, 0.004f, 0f, 0.29f, 0.010f, 0.22f, 6, 24) } }
        // ---- le puits : trois rangs de pierres, deux montants, un treuil, un petit toit de bardeaux
        well = take { for (r in 0 until 3) for (i in 0 until 11) { val a = (i + 0.5f * (r % 2)) * TAU / 11f; push(); rotate(a * 57.3f, 0f, 1f, 0f); stone(0f, 0.085f + r * 0.155f, 0.37f, 0.112f, 0.080f, 0.085f, r * 11 + i); pop() }; for (i in 0 until 12) { push(); rotate(i * 30f, 0f, 1f, 0f); stone(0f, 0.515f, 0.37f, 0.106f, 0.038f, 0.115f, 40 + i, rgb(0xA49EAA)); pop() }
            wild(SMOOTH, 0f) { paint(rgb(0x14101A)); drum(0f, 0.30f, 0f, 0.31f, 0.02f, 0.004f, 30) }; for (s in intArrayOf(-1, 1)) board(s * 0.40f, 0.86f, 0f, 0.035f, 0.42f, 0.040f, oak, 0.012f); wild(BARK, 0.03f) { paint(rgb(0xA98566)); rope(floatArrayOf(-0.46f, 1.05f, 0f, 0.48f, 1.05f, 0f), 0.042f, 0.040f, 12, 1) }; wild(CLOTH, 0f) { paint(cream, 0.9f); for (i in 0 until 7) { push(); translate(-0.10f + i * 0.030f, 1.05f, 0f); rotate(90f, 0f, 0f, 1f); hoop(0.050f, 0f, 0.013f, 6, 18); pop() } }
            wild(SMOOTH, 0.3f) { paint(rgb(0x4A4440)); rope(floatArrayOf(0.48f, 1.05f, 0f, 0.55f, 1.05f, 0f, 0.55f, 0.93f, 0f, 0.62f, 0.93f, 0f), 0.013f, 0.013f, 8, 3) } }
        wellRoof = take { for (s in intArrayOf(-1, 1)) { push(); translate(0f, 1.60f, 0f); rotate(s * 38f, 1f, 0f, 0f); board(0f, -0.012f, s * 0.24f, 0.50f, 0.012f, 0.25f, walnut, 0.006f); for (r in 0..3) for (i in 0 until 9) board(-0.46f + i * 0.115f + 0.03f * (r % 2), 0.014f + r * 0.006f, s * (0.44f - r * 0.125f), 0.053f, 0.011f, 0.078f, if ((i + r) % 4 == 0) rgb(0x7A5A78) else rgb(0x8A5A62), 0.006f, 0.06f); pop() }; board(0f, 1.625f, 0f, 0.52f, 0.022f, 0.030f, oak, 0.010f) }
        lid = take { for (i in -2..2) { val w = 0.37f * sqrt(max(0f, 1f - (i / 2.7f).pow(2))); board(0f, 0.014f, i * 0.148f, w, 0.014f, 0.070f, honey, 0.008f) }; for (x in intArrayOf(-1, 1)) board(x * 0.18f, 0.038f, 0f, 0.028f, 0.012f, 0.30f, walnut, 0.006f); wild(SMOOTH, 0.4f) { paint(brass); push(); translate(0f, 0.055f, 0.10f); rotate(70f, 1f, 0f, 0f); hoop(0.045f, 0f, 0.008f, 7, 20); pop() } }
        // ---- le banc de pierre et son plaid
        bench = take { stone(0f, 0.375f, 0f, 0.52f, 0.050f, 0.19f, 61, rgb(0x9C96A4), 6f, 10, 30); for (s in intArrayOf(-1, 1)) { stone(s * 0.34f, 0.165f, 0f, 0.085f, 0.170f, 0.135f, 63 + s, grey, 6f); stone(s * 0.34f, 0.030f, 0f, 0.115f, 0.040f, 0.160f, 66 + s, grey, 6f) } }
        throwOver = take { val a = rgb(0x8A4A5A); val c = rgb(0xE9C78A); wild(CLOTH, 0f) { sheet(22, 30, floatArrayOf(0f, 0.6f, 1f), { u, v, r -> val w = 0.5f + 0.5f * sin(v * 9f); r[0] = v * 0.31f; if (u < 0.35f) { r[1] = 0.014f; r[2] = -0.17f + 0.17f * u / 0.35f } else { val t = (u - 0.35f) / 0.65f; r[1] = 0.014f - 0.32f * t - 0.010f * sstep(0f, 0.1f, t); r[2] = 0.014f * sin(min(1f, t * 8f) * 1.57f) + 0.030f * t * w } }) { u, v -> val d = abs(((u * 5f + v * 4f + 20f) % 1f) - 0.5f) < 0.10f || abs(((u * 5f - v * 4f + 20f) % 1f) - 0.5f) < 0.10f; paint(if (u > 0.93f || abs(v) > 0.93f) teal else if (d) c else a) }; for (i in 0 until 24) { val v = i / 23f * 2f - 1f; paint(c); rope(floatArrayOf(v * 0.305f, -0.312f, 0.030f * (0.5f + 0.5f * sin(v * 9f)), v * 0.307f, -0.345f, 0.034f * (0.5f + 0.5f * sin(v * 9f))), 0.005f, 0.003f, 5, 1) } } }
        // ---- la grande jarre de terre cuite ; la plante se soulève comme un chapeau
        jar = take { wild(SMOOTH, 0.16f) { spun(floatArrayOf(0f, 0.008f, 0.03f, 0.16f, 0.30f, 0.40f, 0.425f, 0.43f, 0.475f, 0.485f, 0.475f), floatArrayOf(0f, 0.135f, 0.145f, 0.215f, 0.225f, 0.185f, 0.180f, 0.215f, 0.220f, 0.205f, 0.180f), 60) { u, v -> val zig = v in 0.42f..0.62f && abs(((u * 16f) % 1f) - 0.5f) * 2f > (v - 0.42f) / 0.20f; paint(if (zig) rgb(0xE0A878) else rgb(0xB5653E), 0.84f + 0.22f * SN.vn(u * 14f, v * 9f, 3, 14)) } }; wild(MOSS, 0f) { paint(rgb(0x3A281C)); drum(0f, 0.44f, 0f, 0.180f, 0.014f, 0.004f, 30) } }
        plant = take { wild(MOSS, 0f) { paint(rgb(0x4A3626)); pebble(0f, 0f, 0f, 0.165f, 0.050f, 0.165f, 8, 20) }; for (i in 0 until 15) { push(); rotate(i * 137.5f, 0f, 1f, 0f); rotate(14f + 46f * (i / 15f), 1f, 0f, 0f); wild(LEAF, 0.2f) { paintMix(rgb(0x3E7A6A), rgb(0x86B06A), SN.hash(i, 1, 5)); leaf(0.36f - 0.08f * (i / 15f), 0.055f, 0.3f, 0.6f) }; pop() }; for (i in 0 until 5) { val a = i * 2.4f; val x = sin(a) * 0.09f; val z = cos(a) * 0.09f; val h = 0.34f + 0.05f * (i % 3); wild(LEAF, 0.1f) { paint(rgb(0x5E8A4C)); rope(floatArrayOf(x * 0.3f, 0f, z * 0.3f, x, h, z), 0.007f, 0.005f, 6, 3) }; wild(LEAF, 0.12f) { for (k in 0 until 6) { push(); translate(x, h, z); rotate(k * 60f, 0f, 1f, 0f); rotate(62f, 1f, 0f, 0f); paint(rgb(0xF0D8A0)); leaf(0.075f, 0.030f, 0.2f, 0.5f); pop() } }; wild(SMOOTH, 0.05f) { paint(rgb(0xD98A3C)); pebble(x, h + 0.014f, z, 0.018f, 0.018f, 0.018f, 8, 12) } } }
        // ---- le terrier : une butte de terre, un trou, une grande feuille en guise de porte
        mound = take { wild(MOSS, 0f) { val q = nv; pebble(0f, -0.02f, -0.06f, 0.36f, 0.24f, 0.30f, 16, 30, 2.2f) { _, y, z -> paintMix(rgb(0x5A4030), rgb(0x55703A), sstep(0.15f, 0.8f, y - 0.4f * z)) }; for (i in q until nv) { val o = i * 12; val n = SN.fbm3(v[o] * 7f, v[o + 1] * 7f, v[o + 2] * 7f, 3, 4) - 0.5f; for (e in 0..2) v[o + e] += v[o + 3 + e] * n * 0.05f } }; push(); translate(0f, 0.085f, 0.205f); rotate(-28f, 1f, 0f, 0f); wild(SMOOTH, 0f) { paint(rgb(0x120C10)); disc(0.115f, 0.3f, 0.030f) }; wild(MOSS, 0f) { paint(rgb(0x6A4C38)); push(); rotate(90f, 1f, 0f, 0f); hoop(0.122f, 0.018f, 0.024f, 8, 26); pop() }; pop(); for (i in 0 until 6) { val a = 0.8f + i * 0.9f; stone(sin(a) * 0.33f, 0.012f, 0.02f + cos(a) * 0.30f, 0.030f + 0.018f * SN.hash(i, 1, 4), 0.022f, 0.028f, 80 + i, grey, 2.6f, 6, 10) }
            for (i in 0 until 5) { push(); translate(-0.18f + 0.09f * i, 0.16f + 0.03f * (i % 2), -0.10f); rotate(-30f + i * 15f, 0f, 0f, 1f); wild(LEAF, 0.1f) { paint(rgb(0x7E9A4A)); for (k in 0..3) { push(); rotate(k * 90f, 0f, 1f, 0f); rotate(20f, 1f, 0f, 0f); leaflet(0.10f, 0.012f, 0.2f, 0.4f); pop() } }; pop() } }
hatch = take { for (i in -2..2) { val h = 0.140f * sqrt(max(0f, 1f - (i / 2.75f).pow(2))); board(i * 0.055f, -0.135f, 0f, 0.0265f, h, 0.013f, rgb(0x4F7F86), 0.008f, 0.14f) }; for (y in floatArrayOf(-0.075f, -0.195f)) board(0f, y, 0.015f, 0.105f, 0.013f, 0.008f, rgb(0x3E676E), 0.005f); wild(SMOOTH, 0.5f) { paint(brass); pebble(0.075f, -0.135f, 0.026f, 0.017f, 0.017f, 0.014f, 10, 12) } }
        tree = take { sapling() }; crown = take { foliage(lite, deep, 460) }; bush = take { thicket(rgb(0x7E9A5A), rgb(0x2C4A44)) }
        // ---- deux lanternes de jardin sur leur piquet, et des massifs au pied des pierres
        stake = take { wild(BARK, 0.03f) { paint(rgb(0x8A6A58)); rope(floatArrayOf(0f, -0.02f, 0f, 0.01f, 0.45f, 0f, 0f, 0.86f, 0f, 0.05f, 0.97f, 0f, 0.15f, 0.97f, 0f), 0.022f, 0.015f, 9, 5) }; wild(SMOOTH, 0.05f, 0.75f) { pebble(0.15f, 0.80f, 0f, 0.088f, 0.108f, 0.088f, 18, 26, 2.2f) { _, y, _ -> val rib = abs((((y + 1f) * 5f) % 1f) - 0.5f) * 2f; paintMix(rgb(0xD0682A), rgb(0xFFC060), 1f - abs(y) * 0.8f); paint(floatArrayOf(cr, cg, cb), 0.72f + 0.30f * sstep(0.02f, 0.35f, 1f - rib)) } }; wild(WOOD, 0.1f) { paint(rgb(0x5A3524)); for (y in floatArrayOf(0.69f, 0.91f)) drum(0.15f, y - 0.008f, 0f, 0.046f, 0.016f, 0.005f, 20); rope(floatArrayOf(0.15f, 0.91f, 0f, 0.15f, 0.97f, 0f), 0.004f, 0.004f, 5, 1) } }
        beds = take { val hues = hue(0xD9B8E8, 0xF0E2C6, 0xE98BA4); for (i in 0 until 52) { val a = i * 2.4f; val r = 2.28f + 0.16f * SN.hash(i, 1, 6); val x = sin(a) * r; val z = cos(a) * r; if (z > 1.35f || (z < -1.2f && abs(x) < 1.0f)) continue; val h = 0.09f + 0.10f * SN.hash(i, 2, 6); wild(LEAF, 0.1f) { paint(rgb(0x5E8250)); rope(floatArrayOf(x, 0f, z, x + 0.01f, h, z), 0.005f, 0.004f, 5, 2); for (s in intArrayOf(-1, 1)) { push(); translate(x, 0.02f, z); rotate(s * 52f, 0f, 0f, 1f); leaflet(0.09f, 0.018f, 0.3f, 0.4f); pop() }; for (k in 0 until 6) { push(); translate(x + 0.01f, h, z); rotate(k * 60f, 0f, 1f, 0f); rotate(58f, 1f, 0f, 0f); paint(hues[i % 3]); leaflet(0.045f, 0.015f, 0.2f, 0.4f); pop() } }; wild(SMOOTH, 0.05f) { paint(rgb(0xE8A92E)); pebble(x + 0.01f, h + 0.008f, z, 0.010f, 0.010f, 0.010f, 6, 8) } } }
        all = land.all + listOf(slab, under, well, wellRoof, lid, bench, throwOver, jar, plant, mound, hatch, tree, crown, bush, stake, beds)
    }

    override fun spot(s: Spot): FloatArray = when (s) { Spot.STONE -> floatArrayOf(SX, 0.05f, SZ, 0.36f); Spot.WELL -> floatArrayOf(WX, 0.55f, WZ + 0.1f, 0.48f); Spot.BENCH -> floatArrayOf(BX, 0.24f, BZ + 0.1f, 0.44f); Spot.POT -> floatArrayOf(PX, 0.34f, PZ, 0.36f); Spot.HOLE -> floatArrayOf(HX, 0.10f, HZ + 0.12f, 0.32f); Spot.TREE -> floatArrayOf(TX, 0.75f, TZ, 0.55f); else -> floatArrayOf(0f, 0.5f, 0f, 0.3f) }
    override fun mouth(s: Spot): FloatArray = when (s) { Spot.STONE -> floatArrayOf(SX, 0.08f, SZ + 0.14f); Spot.WELL -> floatArrayOf(WX - 0.05f, 0.62f, WZ + 0.26f); Spot.BENCH -> floatArrayOf(BX - 0.12f, 0.12f, BZ + 0.34f); Spot.POT -> floatArrayOf(PX - 0.04f, 0.52f, PZ + 0.08f); Spot.HOLE -> floatArrayOf(HX, 0.12f, HZ + 0.26f); Spot.TREE -> floatArrayOf(TX + 0.42f, 0.16f, TZ + 0.42f); else -> floatArrayOf(0f, 0.5f, 0f) }
    override fun out(s: Spot) = if (s == Spot.WELL) 0.30f else 0.12f

    override fun light(l: ToyLight, away: Float, lit: Float, t: Float) { ForestLight.dusk(l, away); l.fogStart = away + 3f; val q = 0.30f + 0.70f * lit; for (i in 0..2) { l.keyCol[i] *= q; l.sky[i] *= 0.62f + 0.38f * lit; l.rim[i] *= 0.6f + 0.4f * lit }; val c = ForestLight.LANTERN; val f = (0.94f + 0.06f * sin(t * 7f) * sin(t * 3.1f)) * lit
        l.spot(0, -1.42f, 2.5f, -1.6f, -0.9f, 0f, -0.2f, 1.15f, c[0] * f * 0.55f, c[1] * f * 0.55f, c[2] * f * 0.55f); l.spot(1, 1.55f, 2.4f, -0.6f, 0.9f, 0f, 0f, 1.15f, c[0] * f * 0.55f, c[1] * f * 0.55f, c[2] * f * 0.55f) }
    override fun draw(g: ToyScene, t: Float, open: FloatArray, lit: Float, wide: Boolean) {
        val id = ToyScene.IDENT; fun o(s: Spot) = open[s.ordinal].coerceIn(0f, 1.15f)
        g.put(under, set { mv(SX, 0f, SZ) }, 0f, false, false); g.put(slab, set { mv(SX, 0f, SZ - 0.25f); turn(-9f, 0f, 1f, 0f); turn(-58f * o(Spot.STONE), 1f, 0f, 0f); mv(0f, 0f, 0.25f) }, 0f, true, false)
        val w0 = { mv(WX, 0f, WZ); turn(-20f, 0f, 1f, 0f) }; g.put(well, set { w0() }, 0f, true, false); g.put(wellRoof, set { w0() }, 0f, true, false); g.put(lid, set { val k = o(Spot.WELL); w0(); mv(0f, 0.555f, -0.36f); turn(-66f * k, 1f, 0f, 0f); mv(0f, 0f, 0.36f) }, 0f, true, false)
        g.put(bench, set { mv(BX, 0f, BZ); turn(-22f, 0f, 1f, 0f) }, 0f, true, false); g.put(throwOver, set { mv(BX, 0.418f, BZ); turn(-22f, 0f, 1f, 0f); mv(0f, 0f, 0.180f); turn(-96f * o(Spot.BENCH), 1f, 0f, 0f) }, 0f, true, false).twoSided = true
        g.put(jar, set { mv(PX, 0f, PZ) }, 0f, true, false); g.put(plant, set { val k = o(Spot.POT); mv(PX + 0.26f * k, 0.455f + 0.14f * k, PZ - 0.04f * k); turn(-48f * k + 1.5f * sin(t), 0f, 0f, 1f) }, 0f, true, false).twoSided = true
        g.put(mound, set { mv(HX, 0f, HZ); turn(12f, 0f, 1f, 0f) }, 0f, true, false).twoSided = true; g.put(hatch, set { mv(HX, 0f, HZ); turn(12f, 0f, 1f, 0f); mv(0f, 0.222f, 0.165f); turn(-28f - 95f * o(Spot.HOLE), 1f, 0f, 0f) }, 0f, true, false).twoSided = true
        val sway = 0.5f * sin(t * 0.8f); val k = o(Spot.TREE); g.put(tree, set { mv(TX, -0.03f, TZ); turn(7f * k + 0.15f * sway, 0f, 0f, 1f) }, 0f, true, false); g.put(crown, set { mv(TX, -0.03f, TZ); turn(7f * k + sway, 0f, 0f, 1f) }, 0f, true, false).twoSided = true; g.put(bush, set { mv(TX + 0.24f, -0.02f, TZ + 0.20f); turn(-34f * k + sway, 0f, 0f, 1f); scl(1f, 1f - 0.25f * k, 1f) }, 0f, true, false).twoSided = true
        for ((x, z, s) in STAKES) g.put(stake, set { mv(x, 0f, z); scl(s, 1f, 1f); turn(1.2f * sin(t * 1.1f + x), 0f, 0f, 1f) }, 0f, true, false).also { it.twoSided = true; dim(it, lit) }
        g.put(beds, id, 0f, false, false).twoSided = true; land.draw(g, t, true, wide, lamps = lit)
    }
    private fun dim(i: ToyScene.Item, lit: Float) { i.glow = -0.72f * (1f - lit); val q = 0.45f + 0.55f * lit; for (e in 0..2) i.tint[e] = q }
    /** Des lucioles, et quelques pétales. */
    override fun air(g: SleuthScene, dt: Float, lit: Float) { if (g.rf(0f, 1f) < dt * 2.2f) g.glow(g.rf(-2f, 2f), g.rf(0.2f, 1.6f), g.rf(-2.4f, 0.6f), g.rf(0.014f, 0.028f), 1f, 0.86f, 0.42f, g.rf(-0.12f, 0.12f), g.rf(0.02f, 0.16f), 0f, 4f); if (g.rf(0f, 1f) < dt * 0.5f) g.part(com.goodbrainrot.app.ui.forest.ForestScene.PETAL, g.rf(-2.2f, -0.8f), 2.6f, g.rf(-1.4f, 0f), g.rf(0.022f, 0.034f), g.rf(0.05f, 0.35f), -0.32f, 0.05f, 6f, 0.04f, 0.4f, 0.90f, 0.56f, 0.68f) }

    private companion object { val STAKES = listOf(floatArrayOf(-2.28f, 0.12f, 1f), floatArrayOf(2.16f, -0.30f, -1f)); const val SX = 0.68f; const val SZ = 0.30f; const val WX = 1.38f; const val WZ = -1.18f; const val BX = 1.56f; const val BZ = 0.36f; const val PX = 0.72f; const val PZ = -0.52f; const val HX = -0.76f; const val HZ = 0.52f; const val TX = -1.98f; const val TZ = -0.92f }
}
