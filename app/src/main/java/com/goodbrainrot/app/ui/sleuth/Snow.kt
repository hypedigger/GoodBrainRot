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

/** La cour sous la neige : une petite maison de planches, un grand sapin et son nid, une luge, un seau, une boîte, un bonnet sur une souche. */
internal class Snow(b: MB) : Place(b, 71, Site.SNOW) {
    private val land = Clearing(MB()); private val drifts: SMesh; private val fir: SMesh; private val needles: List<SMesh>; private val firs: List<SMesh>; private val nest: SMesh; private val hut: SMesh; private val roof: SMesh; private val door: SMesh; private val sled: SMesh; private val pail: SMesh; private val pailLid: SMesh; private val box: SMesh; private val boxLid: SMesh; private val stump: SMesh; private val bonnet: SMesh; private val fence: SMesh
    override val all: List<SMesh>
    override val hero = floatArrayOf(-0.42f, 0.60f, -0.42f)
    override val painting = "sleuth_neige"; override val horizon = floatArrayOf(0.70f, 0.64f); override val dapple = 0.35f
    override val frame = floatArrayOf(0.98f, -0.5f, 4.4f, 3.0f); override val frameTall = floatArrayOf(1.12f, -0.5f, 3.75f, 3.2f)
    override val marks = Marks(friend = floatArrayOf(-1.42f, 0.66f, 28f), friendTall = floatArrayOf(-1.28f, 0.74f, 28f), other = floatArrayOf(0.42f, -1.22f, -14f), aside = mapOf(Spot.FIR to floatArrayOf(-0.80f, 0.84f)),
        guests = listOf(floatArrayOf(-1.05f, -0.05f), floatArrayOf(1.10f, 0.86f), floatArrayOf(0.56f, 0.94f)), guestsTall = listOf(floatArrayOf(-1.02f, 0.0f), floatArrayOf(1.10f, 0.80f), floatArrayOf(0.56f, 0.94f)), otherFeast = floatArrayOf(0.34f, -0.62f), otherFeastTall = floatArrayOf(0.34f, -0.62f), feast = floatArrayOf(0.04f, 0.44f), feastTall = floatArrayOf(0.04f, 0.44f), sorry = floatArrayOf(0.0f, 0.74f))
    private val snow = rgb(0xF1F5FA)
    /** De la neige posée, ronde, bleutée dans les creux. */
    private fun MB.drift(x: Float, y: Float, z: Float, w: Float, h: Float, d: Float, lat: Int = 9, lon: Int = 18) = wild(CLOTH, 0f) { val q = nv; pebble(x, y, z, w, h, d, lat, lon, 2.4f) { _, k, _ -> paint(snow, 0.94f + 0.06f * k, 0.66f + 0.34f * sstep(-0.3f, 0.4f, k)) }; for (i in q until nv) { val o = i * 12; val n = SN.fbm3(v[o] * 3.7f, v[o + 1] * 3.7f, v[o + 2] * 3.7f, 2, 5) - 0.5f; for (e in 0..2) v[o + e] += v[o + 3 + e] * n * 0.22f * min(h, min(w, d)) } }
    /** Un étage du sapin : des rameaux d'aiguilles autour du tronc, chacun chargé d'un peu de neige. */
    private fun MB.tier(y: Float, r: Float, n: Int, drop: Float, k: Int, seed: Int) { val lite = rgb(0x5E8A5C); val deep = rgb(0x1F4238); for (i in 0 until n) { val a = i * 360f / n + seed * 31f + 9f * SN.hash(i, seed, 1); val l = r * (0.86f + 0.26f * SN.hash(i, seed, 2)); push(); translate(0f, y + 0.03f * SN.hash(i, seed, 3), 0f); rotate(a, 0f, 1f, 0f); rotate(90f + drop, 1f, 0f, 0f)
        val sh = 0.80f + 0.35f * SN.hash(i, seed, 4); val q = { c: FloatArray -> FloatArray(3) { c[it] * sh } }; frond(l, l * 0.34f, k, 1, 0.16f, 0f, q(lite), q(deep), 0.10f, 0.010f, seed + i, 0.34f); pop()
        if (i % 2 == 0) { push(); translate(0f, y + 0.03f, 0f); rotate(a, 0f, 1f, 0f); rotate(drop, 1f, 0f, 0f); drift(0f, 0.012f, l * 0.62f, l * 0.13f, 0.026f, l * 0.30f, 6, 12); pop() } } }

    init {
        // ---- la neige au sol : des congères au bord, des bosses au loin
        drifts = take { for (i in 0 until 40) { val a = i * TAU / 40f; val c = cos(a); if (c > 0.72f) continue; val r = 2.62f + 0.35f * SN.hash(i, 1, 1); drift(sin(a) * r, -0.05f, c * r, 0.34f + 0.20f * SN.hash(i, 2, 1), 0.14f + 0.13f * SN.hash(i, 3, 1), 0.26f + 0.12f * SN.hash(i, 4, 1)) }
            for (i in 0 until 16) { val x = -6.5f + 13f * i / 15f; drift(x, -0.25f, -5.6f - 1.4f * SN.hash(i, 5, 1), 1.0f, 0.55f + 0.35f * SN.hash(i, 6, 1), 0.8f, 9, 18) }
            for (q in listOf(floatArrayOf(-2.35f, -1.95f, 0.55f), floatArrayOf(-1.15f, -2.2f, 0.45f), floatArrayOf(2.45f, -2.1f, 0.55f), floatArrayOf(0.35f, -2.35f, 0.5f))) drift(q[0], -0.06f, q[1], q[2], q[2] * 0.42f, q[2] * 0.7f, 10, 22) }
        // ---- le grand sapin : tronc, cinq étages ; et trois autres derrière
        fir = take { wild(BARK, 0.02f) { spun(FloatArray(12) { 3.4f * it / 11f }, FloatArray(12) { val y = 3.4f * it / 11f; 0.130f * (1f + 0.6f * exp(-y / 0.12f) - 0.24f * y) }, 30) { _, _ -> paint(rgb(0x9A7A64)) }; paint(rgb(0x9A7A64)); rope(floatArrayOf(0f, 0.98f, 0.05f, 0.18f, 1.02f, 0.26f, 0.34f, 1.08f, 0.44f), 0.036f, 0.020f, 10, 4) }; drift(0f, -0.02f, 0.05f, 0.42f, 0.12f, 0.36f) }
        needles = listOf(take { tier(0.92f, 0.98f, 14, 16f, 12, 1); tier(1.14f, 0.88f, 13, 20f, 11, 6) }, take { tier(1.36f, 0.82f, 13, 19f, 11, 2); tier(1.58f, 0.76f, 12, 21f, 10, 3) }, take { tier(1.80f, 0.68f, 12, 22f, 10, 7); tier(2.04f, 0.58f, 11, 23f, 9, 4); tier(2.28f, 0.48f, 10, 25f, 8, 5); tier(2.52f, 0.38f, 9, 28f, 8, 8) })
        firs = listOf(floatArrayOf(-2.75f, -3.6f, 1.25f), floatArrayOf(-0.55f, -4.4f, 1.10f), floatArrayOf(2.9f, -3.9f, 1.35f)).mapIndexed { k, q -> take { push(); translate(q[0], 0f, q[1]); scale(q[2]); wild(BARK, 0.02f) { paint(rgb(0x7A6050)); spun(floatArrayOf(-0.4f, 0.4f, 2.5f), floatArrayOf(0.13f, 0.09f, 0.02f), 14) }; for (s in 0..6) tier(0.45f + s * 0.30f, 0.90f - s * 0.112f, 11 - s, 24f, 7, 10 * k + s + 20); pop() } }
        // ---- le nid, sur la branche basse : des brindilles en couronne
        nest = take { for (k in 0 until 5) for (i in 0 until 15) { val a = i * TAU / 15f + k * 0.4f; val r = 0.105f + 0.012f * k + 0.010f * SN.hash(i, k, 5); wild(BARK, 0.03f) { paint(rgb(if ((i + k) % 3 == 0) 0xC9A470 else 0x8A6844), 0.8f + 0.3f * SN.hash(i, k, 6)); rope(floatArrayOf(sin(a) * r, -0.05f + k * 0.022f, cos(a) * r, sin(a + 0.35f) * (r + 0.012f), -0.045f + k * 0.022f, cos(a + 0.35f) * (r + 0.012f), sin(a + 0.75f) * r, -0.05f + k * 0.022f + 0.014f, cos(a + 0.75f) * r), 0.0075f, 0.004f, 5, 2) } }; wild(CLOTH, 0f) { paint(rgb(0xD8C49A), 0.8f); pebble(0f, -0.035f, 0f, 0.100f, 0.030f, 0.100f, 8, 16) }; drift(0.02f, 0.050f, -0.115f, 0.05f, 0.016f, 0.03f, 6, 10) }
        // ---- la petite maison : des planches, un toit chargé de neige, une porte ronde et son petit carreau
        val red = rgb(0xA8523C); val w = 0.62f; val h = 1.18f; val d = 0.55f
        hut = take { for (i in 0 until 9) { val x = -w + (i + 0.5f) * 2f * w / 9f; val top = h + 0.42f * (1f - abs(x) / w); if (abs(x) > DW) board(x, top / 2f, d, w / 9f * 0.97f, top / 2f, 0.020f, red, 0.008f) else board(x, (top + DH) / 2f, d, w / 9f * 0.97f, (top - DH) / 2f, 0.020f, red, 0.008f); board(x, top / 2f, -d, w / 9f, top / 2f, 0.02f, walnut, 0.008f) }
            for (s in intArrayOf(-1, 1)) { for (i in 0 until 7) board(s * w, h / 2f, -d + (i + 0.5f) * 2f * d / 7f, 0.020f, h / 2f, d / 7f * 0.97f, red, 0.008f); board(s * w, h / 2f, d + 0.012f, 0.040f, h / 2f, 0.034f, cream, 0.010f); board(s * (DW + 0.012f), DH / 2f, d + 0.022f, 0.030f, DH / 2f, 0.022f, cream, 0.008f) }; board(0f, DH + 0.015f, d + 0.022f, DW + 0.045f, 0.030f, 0.026f, cream, 0.008f); board(0f, 0.022f, d + 0.12f, DW + 0.06f, 0.030f, 0.13f, oak, 0.012f)
            // dedans : un fond sombre et tiède, une étagère, deux pelotes
            wild(SMOOTH, 0f) { paint(rgb(0x4A2A1A)); brick(0f, h / 2f, -d + 0.05f, w * 0.95f, h / 2f, 0.01f, 0.004f); paint(rgb(0x3A2114)); brick(0f, 0.012f, 0f, w * 0.95f, 0.01f, d * 0.95f, 0.004f) }; board(0f, 0.62f, -0.18f, 0.52f, 0.018f, 0.16f, honey); for ((x, c) in listOf(-0.12f to rgb(0x4F7F86), 0.10f to rgb(0xD9A23C))) wild(CLOTH, 0f) { pebble(x, 0.72f, -0.12f, 0.085f, 0.085f, 0.085f, 12, 18) { a, y, _ -> paint(c, 0.78f + 0.25f * abs(sin(a * 14f + y * 9f))) } }
            // une lampe au-dessus de la porte
            wild(SMOOTH, 0.3f) { paint(rgb(0x4A4440)); rope(floatArrayOf(0.44f, 1.12f, d + 0.02f, 0.44f, 1.20f, d + 0.10f, 0.44f, 1.16f, d + 0.16f), 0.010f, 0.010f, 7, 4); drum(0.44f, 1.105f, d + 0.16f, 0.050f, 0.020f, 0.006f, 20); drum(0.44f, 0.955f, d + 0.16f, 0.044f, 0.014f, 0.005f, 20) }; wild(SMOOTH, 0.2f, 0.95f) { paint(rgb(0xFFC86A)); pebble(0.44f, 1.035f, d + 0.16f, 0.036f, 0.062f, 0.036f, 12, 16, 3f) } }
        roof = take { for (s in intArrayOf(-1, 1)) { push(); translate(0f, h + 0.47f, 0f); rotate(s * -34f, 0f, 0f, 1f); board(s * 0.43f, 0f, 0.02f, 0.45f, 0.022f, d + 0.16f, walnut, 0.010f); for (k in 0 until 5) for (i in 0 until 1) board(s * (0.08f + k * 0.17f), 0.030f + 0.004f * (k % 2), d + 0.13f, 0.080f, 0.012f, 0.05f, oak, 0.006f); drift(s * 0.42f, 0.055f, 0f, 0.47f, 0.085f, d + 0.18f, 12, 30); pop() }; drift(0f, h + 0.505f, 0f, 0.24f, 0.075f, d + 0.17f, 10, 24)
            // la cheminée, des glaçons au bord
            for (k in 0..3) for (i in 0..1) wild(STONE, 0.05f) { paint(rgb(0x8A7F78), 0.85f + 0.3f * rnd.nextFloat()); brick(0.34f + (i - 0.5f) * 0.13f, h + 0.30f + k * 0.115f, -0.10f, 0.063f, 0.054f, 0.10f, 0.014f) }; drift(0.34f, h + 0.74f, -0.10f, 0.15f, 0.05f, 0.12f)
            wild(SMOOTH, 0.7f) { paint(rgb(0xBFDCEB)); for (s in intArrayOf(-1, 1)) for (i in 0 until 7) { val u = 0.16f + i * 0.10f; val x = s * u; val y = h + 0.44f - u * 0.675f; val l = 0.05f + 0.10f * SN.hash(i, s + 2, 8); rope(floatArrayOf(x, y, d + 0.165f, x, y - l * 0.5f, d + 0.165f, x, y - l, d + 0.165f), 0.013f, 0.002f, 7, 2) } } }
        door = take { for (i in 0 until 4) board(DW * (0.25f + 0.5f * i), DH / 2f, 0f, DW * 0.245f, DH / 2f - 0.008f, 0.016f, rgb(0x4F7F86), 0.008f, 0.16f); for (y in floatArrayOf(0.20f, 0.78f)) board(DW, y, 0.022f, DW * 0.90f, 0.036f, 0.012f, rgb(0x3E676E), 0.008f); wild(SMOOTH, 0.5f) { paint(brass); pebble(DW * 1.80f, 0.50f, 0.040f, 0.026f, 0.026f, 0.022f, 10, 14) }
            // une petite couronne de sapin
            wild(LEAF, 0.1f) { for (i in 0 until 46) { val a = i * TAU / 46f; push(); translate(DW + sin(a) * 0.115f, 0.50f + cos(a) * 0.115f, 0.040f); rotate(-a * 57.3f + 90f + 40f * (i % 3 - 1), 0f, 0f, 1f); rotate(-24f, 1f, 0f, 0f); paintMix(rgb(0x2C5A40), rgb(0x6E9A58), SN.hash(i, 1, 9)); leaflet(0.085f, 0.013f, 0.3f, 0.2f); pop() } }; wild(SMOOTH, 0.4f) { paint(rgb(0xB8322A)); for (i in 0 until 6) { val a = i * TAU / 6f + 0.3f; pebble(DW + sin(a) * 0.115f, 0.50f + cos(a) * 0.115f, 0.062f, 0.015f, 0.015f, 0.013f, 8, 10) } } }
        // ---- la luge : deux patins recourbés, cinq lattes, sa corde
        sled = take { for (s in intArrayOf(-1, 1)) { wild(WOOD, 0.16f) { paint(rgb(0xB8493C)); rope(floatArrayOf(s * 0.17f, 0.030f, -0.42f, s * 0.17f, 0.022f, 0f, s * 0.17f, 0.026f, 0.34f, s * 0.17f, 0.080f, 0.50f, s * 0.17f, 0.190f, 0.54f, s * 0.17f, 0.235f, 0.46f), 0.021f, 0.018f, 10, 6) }; for (z in floatArrayOf(-0.28f, 0.10f)) board(s * 0.17f, 0.095f, z, 0.018f, 0.070f, 0.024f, walnut, 0.007f) }; for (i in 0..4) board((i - 2) * 0.092f, 0.180f, -0.06f, 0.042f, 0.013f, 0.42f, pale, 0.010f, 0.18f); for (z in floatArrayOf(-0.28f, 0.10f)) board(0f, 0.160f, z, 0.215f, 0.015f, 0.026f, walnut, 0.007f); wild(CLOTH, 0f) { paint(rgb(0xE3CFA6)); rope(floatArrayOf(-0.17f, 0.225f, 0.46f, -0.12f, 0.08f, 0.66f, 0f, 0.020f, 0.74f, 0.12f, 0.08f, 0.66f, 0.17f, 0.225f, 0.46f), 0.008f, 0.008f, 6, 6) }; drift(0.05f, 0.205f, -0.22f, 0.15f, 0.028f, 0.16f, 7, 16) }
        // ---- le seau de fer et son anse ; son chapeau de neige se soulève
        pail = take { wild(SMOOTH, 0.42f) { spun(floatArrayOf(0f, 0.010f, 0.012f, 0.09f, 0.10f, 0.11f, 0.27f, 0.285f, 0.290f, 0.284f), floatArrayOf(0f, 0.130f, 0.132f, 0.148f, 0.153f, 0.149f, 0.176f, 0.183f, 0.180f, 0.170f), 44) { _, v -> paint(rgb(0x8FA3AD), 0.82f + 0.24f * v) }; paint(rgb(0x5E6A72)); rope(FloatArray(33) { val i = it / 3; val a = -1.45f + 2.9f * i / 10f; when (it % 3) { 0 -> sin(a) * 0.186f; 1 -> 0.255f - 0.02f; else -> 0.02f + cos(a) * 0.150f } }, 0.007f, 0.007f, 6, 1) }; wild(SMOOTH, 0f) { paint(rgb(0x2A3238)); drum(0f, 0.262f, 0f, 0.166f, 0.006f, 0.002f, 30) } }
        pailLid = take { drift(0f, 0.02f, 0f, 0.170f, 0.075f, 0.165f, 12, 24); drift(0.04f, 0.075f, 0.01f, 0.09f, 0.05f, 0.09f, 8, 16) }
        // ---- la boîte ronde : du carton rayé, un ruban
        box = take { wild(CLOTH, 0f) { spun(floatArrayOf(0f, 0.006f, 0.21f, 0.212f), floatArrayOf(0.196f, 0.200f, 0.200f, 0.190f), 64) { u, _ -> paint(if ((u * 24f).toInt() % 2 == 0) rgb(0xE9DDC2) else rgb(0x7FA0A8)) } }; wild(SMOOTH, 0f) { paint(rgb(0x3A2A20)); drum(0f, 0.18f, 0f, 0.190f, 0.010f, 0.002f, 30) } }
        boxLid = take { wild(CLOTH, 0f) { spun(floatArrayOf(-0.045f, -0.045f, 0f, 0.010f, 0.014f), floatArrayOf(0.200f, 0.213f, 0.213f, 0.200f, 0f), 64) { _, v -> paint(rgb(0x7FA0A8), if (v < 0.6f) 0.9f else 1.05f) }; paint(rgb(0xB8443A)); for (a in 0..1) { push(); rotate(a * 90f, 0f, 1f, 0f); brick(0f, 0.014f, 0f, 0.022f, 0.004f, 0.206f, 0.002f); pop() }; for (s in intArrayOf(-1, 1)) rope(floatArrayOf(0f, 0.020f, 0f, s * 0.050f, 0.075f, 0.02f, s * 0.095f, 0.060f, 0f, s * 0.050f, 0.025f, -0.01f, 0f, 0.020f, 0f), 0.013f, 0.013f, 8, 5) } }
        // ---- la souche et le bonnet de laine à pompon
        stump = take { wild(BARK, 0.02f) { spun(floatArrayOf(-0.02f, 0.03f, 0.12f, 0.27f, 0.29f), floatArrayOf(0.27f, 0.235f, 0.205f, 0.200f, 0.190f), 36, { u, v -> 1f + 0.10f * (SN.fbm(u * 6f, v * 3f, 3, 8, 6, 0) - 0.5f) }) { _, _ -> paint(rgb(0xA07C62)) } }; wild(WOOD, 0.08f) { for (i in 0 until 6) { val r = 0.19f * (1f - i / 6f); paint(if (i % 2 == 0) pale else honey); drum(0f, 0.286f + i * 0.0012f, 0f, r, 0.004f, 0.001f, 30) } }; drift(0.02f, -0.02f, 0.12f, 0.34f, 0.07f, 0.24f) }
        bonnet = take { val y = rgb(0xE0A62A); val c = rgb(0xF0E6D0); wild(CLOTH, 0f) { spun(FloatArray(14) { val t = it / 13f; 0.045f + 0.20f * sin(t * 1.571f) }, FloatArray(14) { val t = it / 13f; 0.152f * cos(t * 1.571f).coerceAtLeast(0.001f).pow(0.72f) }, 80, { u, _ -> 1f + 0.030f * sin(u * TAU * 20f) }) { u, v -> val band = v > 0.34f && v < 0.50f; paint(if (band) c else y, 0.80f + 0.22f * (0.5f + 0.5f * sin(u * TAU * 20f))) }
            spun(floatArrayOf(0f, 0.004f, 0.050f, 0.062f, 0.055f), floatArrayOf(0.150f, 0.168f, 0.172f, 0.160f, 0.140f), 80, { u, _ -> 1f + 0.035f * sin(u * TAU * 26f) }) { u, _ -> paint(c, 0.82f + 0.2f * (0.5f + 0.5f * sin(u * TAU * 26f))) } }; wild(CLOTH, 0f) { paint(c); for (i in 0 until 90) { val hh = 1f - 2f * SN.hash(i, 1, 4); val a = i * 2.4f; val q = sqrt(max(0f, 1f - hh * hh)); rope(floatArrayOf(0f, 0.268f, 0f, sin(a) * q * 0.052f, 0.268f + hh * 0.052f, cos(a) * q * 0.052f), 0.009f, 0.006f, 5, 1) } } }
        // ---- une barrière de rondins au fond
        fence = take { for (i in 0 until 6) { val x = -2.1f + i * 0.80f; if (i == 4) continue; wild(BARK, 0.02f) { paint(rgb(0xA08066)); rope(floatArrayOf(x, -0.1f, -1.95f - 0.12f * i, x + 0.02f, 0.62f, -1.95f - 0.12f * i), 0.045f, 0.040f, 10, 3) }; drift(x + 0.02f, 0.635f, -1.95f - 0.12f * i, 0.065f, 0.045f, 0.065f, 6, 12); if (i in intArrayOf(0, 1, 2)) for (y in floatArrayOf(0.26f, 0.47f)) { wild(BARK, 0.02f) { paint(rgb(0xB08C70)); rope(floatArrayOf(x - 0.08f, y, -1.90f - 0.12f * i, x + 0.4f, y + 0.02f, -1.96f - 0.12f * i, x + 0.88f, y - 0.01f, -2.02f - 0.12f * i), 0.028f, 0.026f, 8, 3) }; drift(x + 0.40f, y + 0.040f, -1.95f - 0.12f * i, 0.36f, 0.018f, 0.030f, 6, 14) } } }
        all = land.all + listOf(drifts, fir, nest, hut, roof, door, sled, pail, pailLid, box, boxLid, stump, bonnet, fence) + needles + firs
    }

    override fun spot(s: Spot): FloatArray = when (s) { Spot.SLED -> floatArrayOf(LX, 0.18f, LZ, 0.42f); Spot.PAIL -> floatArrayOf(PX, 0.18f, PZ, 0.28f); Spot.BOX -> floatArrayOf(BX, 0.16f, BZ, 0.28f); Spot.BONNET -> floatArrayOf(SX, 0.38f, SZ, 0.28f); Spot.FIR -> floatArrayOf(FX + 0.05f, 0.95f, FZ, 0.55f); Spot.DOOR -> floatArrayOf(HX - 0.06f, 0.55f, HZ + 0.55f, 0.50f); Spot.NEST -> floatArrayOf(FX + 0.36f, 1.16f, FZ + 0.46f, 0.34f); else -> floatArrayOf(0f, 0.5f, 0f, 0.3f) }
    override fun mouth(s: Spot): FloatArray = when (s) { Spot.SLED -> floatArrayOf(LX - 0.16f, 0.12f, LZ + 0.30f); Spot.PAIL -> floatArrayOf(PX, 0.33f, PZ + 0.03f); Spot.BOX -> floatArrayOf(BX, 0.24f, BZ + 0.04f); Spot.BONNET -> floatArrayOf(SX, 0.38f, SZ + 0.06f); Spot.FIR -> floatArrayOf(FX + 0.42f, 0.14f, FZ + 0.62f); Spot.DOOR -> floatArrayOf(HX - 0.06f, 0.36f, HZ + 0.62f); Spot.NEST -> floatArrayOf(FX + 0.36f, 1.22f, FZ + 0.48f); else -> floatArrayOf(0f, 0.5f, 0f) }

    override fun light(l: ToyLight, away: Float, lit: Float, t: Float) { ForestLight.golden(l, away); l.set(l.keyCol, 2.35f, 1.78f, 1.26f); l.set(l.sky, 0.34f, 0.49f, 0.78f); l.set(l.ground, 0.34f, 0.38f, 0.48f); l.set(l.rim, 1.5f, 1.4f, 1.5f); l.set(l.fog, 0.30f, 0.36f, 0.44f); l.fogK = 0.12f; l.fogStart = away + 1.6f; l.expo = 0.50f; l.set(l.fade, 0.55f, 0.62f, 0.70f) }
    override fun draw(g: ToyScene, t: Float, open: FloatArray, lit: Float, wide: Boolean) {
        val id = ToyScene.IDENT; fun o(s: Spot) = open[s.ordinal].coerceIn(0f, 1.15f)
        g.put(drifts, id, 0f, false, false); for (q in firs) g.put(q, id, 0f, false, false).also { it.kind = 5f; it.twoSided = true }; g.put(fence, id, 0f, true, false)
        val k = o(Spot.FIR); val sway = 0.35f * sin(t * 0.7f); g.put(fir, set { mv(FX, 0f, FZ); turn(4f * k, 0f, 0f, -1f) }, 0f, true, false); for ((i, q) in needles.withIndex()) g.put(q, set { mv(FX, 0f, FZ); turn(4f * k + sway * (0.4f + i), 0f, 0f, -1f); mv(0f, 0.92f, 0f); scl(1f, 1f + 0.07f * k * sin(t * 16f) * (1f - k.coerceAtMost(1f)), 1f); mv(0f, -0.92f, 0f); if (i == 0) turn(0f, 0f, 1f, 0f) }, 0f, true, false).twoSided = true
        g.put(nest, set { mv(FX + 0.36f, 1.13f, FZ + 0.46f); turn(2f * sin(t * 1.2f), 0f, 0f, 1f) }, 0f, true, false)
        val h0 = { mv(HX, 0f, HZ); turn(-14f, 0f, 1f, 0f) }; g.put(hut, set { h0() }, 0f, true, false); g.put(roof, set { h0() }, 0f, true, false); g.put(door, set { h0(); mv(-DW, 0.04f, 0.555f); turn(-104f * o(Spot.DOOR), 0f, 1f, 0f) }, 0f, true, false).twoSided = true
        g.put(sled, set { val q = o(Spot.SLED); mv(LX, 0f, LZ); turn(-62f, 0f, 1f, 0f); mv(-0.2f, 0f, 0f); turn(52f * q, 0f, 0f, 1f); mv(0.2f, 0f, 0f) }, 0f, true, false)
        val q = o(Spot.PAIL); g.put(pail, set { mv(PX, 0f, PZ); turn(24f, 0f, 1f, 0f) }, 0f, true, false).twoSided = true; g.put(pailLid, set { mv(PX + 0.25f * q, 0.275f + 0.20f * q * (2f - q) - 0.40f * max(0f, q - 0.55f), PZ - 0.10f * q); turn(-40f * q, 0f, 0f, 1f) }, 0f, true, false)
        g.put(box, set { mv(BX, 0f, BZ); turn(20f, 0f, 1f, 0f) }, 0f, true, false); g.put(boxLid, set { val u = o(Spot.BOX); mv(BX, 0.215f, BZ); turn(20f, 0f, 1f, 0f); mv(0f, 0f, -0.2f); turn(-80f * u, 1f, 0f, 0f); mv(0f, 0f, 0.2f) }, 0f, true, false).twoSided = true
        g.put(stump, set { mv(SX, 0f, SZ) }, 0f, true, false); g.put(bonnet, set { val u = o(Spot.BONNET); mv(SX + 0.22f * u, 0.290f + 0.16f * u, SZ - 0.04f * u); turn(-46f * u, 0f, 0f, 1f); turn(20f, 0f, 1f, 0f) }, 0f, true, false).twoSided = true
        land.draw(g, t, false, wide, true)
    }
    /** La neige qui tombe, sans hâte. */
    override fun air(g: SleuthScene, dt: Float, lit: Float) { if (g.rf(0f, 1f) < dt * 14f) g.part(com.goodbrainrot.app.ui.forest.ForestScene.PUFF, g.rf(-2.2f, 2.2f), 2.9f, g.rf(-2.4f, 1.0f), g.rf(0.012f, 0.024f), g.rf(-0.15f, 0.10f), g.rf(-0.55f, -0.35f), 0f, 6f, 0f, 0f, 1f, 1f, 1f).also { it.grow = 0f; it.floor = false } }

    private companion object { const val FX = -1.80f; const val FZ = -0.98f; const val HX = 1.42f; const val HZ = -1.25f; const val LX = 1.66f; const val LZ = 0.42f; const val PX = 0.80f; const val PZ = -0.52f; const val BX = 0.62f; const val BZ = 0.16f; const val SX = -0.78f; const val SZ = 0.46f; const val DW = 0.23f; const val DH = 0.98f }
}
