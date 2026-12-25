package com.goodbrainrot.app.ui.sleuth

import android.opengl.Matrix
import com.goodbrainrot.app.ui.forest.BARK
import com.goodbrainrot.app.ui.forest.CLOTH
import com.goodbrainrot.app.ui.forest.ForestLight
import com.goodbrainrot.app.ui.forest.LEAF
import com.goodbrainrot.app.ui.forest.MOSS
import com.goodbrainrot.app.ui.forest.SMOOTH
import com.goodbrainrot.app.ui.forest.STONE
import com.goodbrainrot.app.ui.forest.WOOD
import com.goodbrainrot.app.ui.forest.frond
import com.goodbrainrot.app.ui.forest.heartEdge
import com.goodbrainrot.app.ui.forest.leaflet
import com.goodbrainrot.app.ui.forest.puffy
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

/** Le grenier aux livres, sous le toit d'une cabane perchée : on y entre par le pignon ouvert. Une grande fenêtre ronde, une bibliothèque, une malle. */
internal class Attic(b: MB) : Place(b, 91, Site.ATTIC) {
    private val shell: SMesh; private val floor: SMesh; private val front: SMesh; private val beams: SMesh; private val sky: SMesh; private val pane: SMesh; private val shutter: SMesh; private val shelves: SMesh; private val books: List<SMesh>; private val drawer: SMesh; private val rod: SMesh; private val drape: SMesh; private val nook: SMesh
    private val trunk: SMesh; private val trunkLid: SMesh; private val cushion: SMesh; private val rug: SMesh; private val big: SMesh; private val basket: SMesh; private val basketLid: SMesh; private val clutter: SMesh; private val lamp: SMesh; private val greens: SMesh; private val land: SMesh
    override val all: List<SMesh>
    override val hero = floatArrayOf(-0.42f, 0.30f, -0.42f)
    override val horizon = floatArrayOf(0.60f, 0.55f)
    override val frame = floatArrayOf(1.02f, -0.5f, 4.4f, 3.05f); override val frameTall = floatArrayOf(1.20f, -0.5f, 3.65f, 3.3f)
    override val marks = Marks(friend = floatArrayOf(-1.52f, 0.52f, 28f), other = floatArrayOf(0.30f, -1.18f, -14f), aside = mapOf(Spot.CURTAIN to floatArrayOf(-0.72f, 0.76f)),
        guests = listOf(floatArrayOf(-1.10f, -0.95f), floatArrayOf(0.72f, 0.98f), floatArrayOf(0.84f, -0.86f)), guestsTall = listOf(floatArrayOf(-1.00f, -0.95f), floatArrayOf(0.74f, 0.98f), floatArrayOf(0.80f, -0.86f)), otherFeast = floatArrayOf(1.02f, -0.14f), otherFeastTall = floatArrayOf(0.96f, -0.14f), feast = floatArrayOf(-0.02f, 0.36f), feastTall = floatArrayOf(-0.02f, 0.36f), sorry = floatArrayOf(0.02f, 0.80f))

    /** Le dessous du toit, à cette distance du milieu. */
    private fun under(x: Float) = APEX - abs(x) * SLOPE
    /** Un livre debout : son dos vers nous, des nerfs et une étiquette. */
    private fun MB.book(x: Float, y: Float, z: Float, w: Float, h: Float, d: Float, c: FloatArray, lean: Float = 0f) { push(); translate(x, y, z); rotate(lean, 0f, 0f, 1f); wild(CLOTH, 0.05f) { paint(c); brick(0f, h / 2f, 0f, w * 0.5f, h / 2f, d / 2f, 0.008f) }; wild(SMOOTH, 0.02f) { paint(cream, 0.94f); brick(0f, h / 2f, -0.004f, w * 0.40f, h / 2f + 0.002f, d / 2f - 0.010f, 0.003f) }; wild(SMOOTH, 0.25f) { paint(brass); for (q in floatArrayOf(0.14f, 0.20f, 0.84f)) brick(0f, h * q, d / 2f + 0.001f, w * 0.49f, 0.004f, 0.003f, 0.001f); paint(cream); if (w > 0.05f) brick(0f, h * 0.60f, d / 2f + 0.001f, w * 0.34f, h * 0.075f, 0.003f, 0.001f) }; pop() }

    init {
        val wallW = rgb(0xC79A6C); val roofW = rgb(0xA87A50); val spines = hue(0xA8453A, 0x3F6F78, 0xD09A3C, 0x5F7F48, 0x7A4F78, 0x35568A, 0xB9683C, 0x8A5A3A)
        // ---- le mur du fond : des planches debout, percées d'une fenêtre ronde ; les deux petits murs ; le dessous du toit
        shell = take { val n = 23; for (i in 0 until n) { val x = -HALF + (i + 0.5f) * 2f * HALF / n; val hw = HALF / n * 0.985f; val top = under(x) + 0.04f; val k = 0.92f + 0.14f * SN.hash(i, 1, 3); val dx = abs(x - WX); val c = FloatArray(3) { wallW[it] * k }
                if (dx < WR + hw) { val e = sqrt(max(0f, WR * WR - max(0f, dx - hw * 0.5f).pow(2))) * 0.96f; board(x, (WY - e) / 2f, BACK, hw, (WY - e) / 2f, 0.02f, c, 0.006f, 0.06f); board(x, (WY + e + top) / 2f, BACK, hw, (top - WY - e) / 2f, 0.02f, c, 0.006f, 0.06f) } else board(x, top / 2f, BACK, hw, top / 2f, 0.02f, c, 0.006f, 0.06f) }
            for (s in intArrayOf(-1, 1)) { val low = under(HALF); for (i in 0 until 5) board(s * HALF, low * (i + 0.5f) / 5f, (BACK + EDGE) / 2f, 0.02f, low / 10f * 0.98f, (EDGE - BACK) / 2f, wallW, 0.006f, 0.05f)
                val m = 13; val l = sqrt(HALF * HALF * (1f + SLOPE * SLOPE)); push(); translate(0f, APEX, 0f); rotate(-s * Math.toDegrees(kotlin.math.atan(SLOPE.toDouble())).toFloat(), 0f, 0f, 1f); for (i in 0 until m) board(s * l * (i + 0.5f) / m, 0.022f, (BACK + EDGE) / 2f, l / m / 2f * 0.98f, 0.018f, (EDGE - BACK) / 2f, roofW, 0.005f, 0.04f); pop() } }
        floor = take { board(0f, -0.040f, (BACK + EDGE + 0.12f) / 2f, HALF, 0.012f, (EDGE + 0.12f - BACK) / 2f - 0.01f, rgb(0x4A3020), 0.002f); for (i in 0 until 17) { val x = -HALF - 0.05f + (i + 0.5f) * (2f * HALF + 0.1f) / 17f; board(x, -0.022f, (BACK + EDGE + 0.12f) / 2f, HALF / 17f * 0.985f, 0.022f, (EDGE + 0.12f - BACK) / 2f + 0.03f * SN.hash(i, 2, 2), honey, 0.008f, 0.14f) }
            // sous le plancher, une grosse branche et sa mousse portent la cabane
            board(0f, -0.10f, EDGE + 0.02f, HALF + 0.12f, 0.055f, 0.05f, walnut, 0.014f); wild(BARK, 0.02f) { paint(rgb(0xB9846A)); rope(floatArrayOf(-4.4f, -0.75f, 0.9f, -2.2f, -0.42f, 0.95f, 0f, -0.44f, 0.9f, 2.1f, -0.40f, 0.95f, 4.6f, -0.66f, 0.8f), 0.30f, 0.26f, 26, 8) }; for (x in floatArrayOf(-1.7f, -0.2f, 1.5f)) { board(x, -0.24f, 1.16f, 0.05f, 0.13f, 0.05f, oak, 0.012f) } }
        // ---- le pignon : deux planches de rive taillées, des bardeaux au bout, et du lierre
        front = take { val a = Math.toDegrees(kotlin.math.atan(SLOPE.toDouble())).toFloat(); val l = sqrt(HALF * HALF * (1f + SLOPE * SLOPE)); for (s in intArrayOf(-1, 1)) { push(); translate(0f, APEX, EDGE); rotate(-s * a, 0f, 0f, 1f); board(s * (l / 2f + 0.10f), -0.035f, 0.03f, l / 2f + 0.14f, 0.095f, 0.035f, rgb(0x4F7F86), 0.016f, 0.14f); board(s * (l / 2f + 0.10f), 0.080f, 0.0f, l / 2f + 0.20f, 0.018f, 0.10f, walnut, 0.008f)
                    for (i in 0 until 26) { val x = s * (0.05f + i * (l + 0.28f) / 26f); board(x, 0.120f + 0.018f * (i % 2), 0.02f, 0.060f, 0.016f, 0.11f + 0.02f * SN.hash(i, s + 2, 4), if (i % 3 == 0) rgb(0x8A5A44) else rgb(0x9A6A50), 0.007f, 0.05f) }; pop(); board(s * (HALF + 0.02f), under(HALF) / 2f - 0.04f, EDGE + 0.01f, 0.055f, under(HALF) / 2f + 0.04f, 0.045f, rgb(0x4F7F86), 0.014f, 0.14f) } }
        beams = take { for (z in floatArrayOf(BACK + 0.10f, -0.72f, 0.62f)) { for (s in intArrayOf(-1, 1)) { push(); translate(0f, APEX - 0.06f, z); rotate(-s * Math.toDegrees(kotlin.math.atan(SLOPE.toDouble())).toFloat(), 0f, 0f, 1f); val l = sqrt(HALF * HALF * (1f + SLOPE * SLOPE)); board(s * l / 2f, -0.02f, 0f, l / 2f, 0.045f, 0.045f, oak, 0.012f, 0.08f); pop() } }; board(0f, 2.36f, -0.72f, 0.66f, 0.042f, 0.042f, oak, 0.012f, 0.08f); board(0f, APEX - 0.05f, (BACK + EDGE) / 2f, 0.05f, 0.06f, (EDGE - BACK) / 2f, walnut, 0.014f) }
        // ---- la fenêtre ronde : le ciel derrière, le cadre et ses croisillons, le rebord
        sky = take { push(); translate(WX, WY, BACK - 0.16f); wild(SMOOTH, 0f, 0.55f) { val s = nv; disc(WR * 1.2f, 0.45f, 0.004f); for (i in s until nv) { val o = i * 12; val y = (v[o + 1] - WY + WR) / (2f * WR); val h = SN.fbm((v[o] - WX) * 4f + 9f, 3f, 3, 5) * 0.55f; val c = if (y < h) rgb(0x9DB878) else rgb(0xF6E8B4); for (e in 0..2) v[o + 8 + e] = c[e] * (0.88f + 0.12f * y) } }; pop() }
        pane = take { push(); translate(WX, WY, BACK + 0.02f); rotate(90f, 1f, 0f, 0f); wild(WOOD, 0.12f) { paint(walnut); hoop(WR + 0.010f, -0.012f, 0.042f, 10, 48); paint(oak); hoop(WR - 0.030f, 0.0f, 0.016f, 8, 48); rope(floatArrayOf(-WR + 0.02f, 0f, 0f, WR - 0.02f, 0f, 0f), 0.013f, 0.013f, 8, 1); rope(floatArrayOf(0f, 0f, -WR + 0.02f, 0f, 0f, WR - 0.02f), 0.013f, 0.013f, 8, 1) }; pop(); board(WX, WY - WR - 0.06f, BACK + 0.11f, WR * 0.92f, 0.020f, 0.10f, oak, 0.010f, 0.12f)
            // une corde à linge devant la fenêtre
            wild(CLOTH, 0f) { paint(cream); rope(floatArrayOf(WX - WR - 0.10f, WY + WR * 0.62f, BACK + 0.17f, WX, WY + WR * 0.50f, BACK + 0.18f, WX + WR + 0.10f, WY + WR * 0.62f, BACK + 0.17f), 0.006f, 0.006f, 6, 5) }; wild(SMOOTH, 0.3f) { paint(rgb(0x4A4440)); for (s in intArrayOf(-1, 1)) pebble(WX + s * (WR + 0.10f), WY + WR * 0.62f, BACK + 0.12f, 0.014f, 0.014f, 0.06f, 8, 10) } }
        // un volet : une moitié de disque, en planches, un cœur découpé
        shutter = take { for (i in 0 until 4) { val w = WR * 1.04f / 4f; val x = (i + 0.5f) * w; val e = sqrt(max(0f, (WR * 1.04f).pow(2) - (x + (if (i == 3) 0.02f else 0f)).pow(2))); push(); translate(WR * 1.04f - x, 0f, 0f); board(0f, 0f, 0f, w * 0.49f, e, 0.012f, rgb(0x4F7F86), 0.008f, 0.12f); pop() }; for (y in floatArrayOf(-0.17f, 0.17f)) board(WR * 0.60f, y, 0.018f, WR * 0.42f, 0.024f, 0.010f, rgb(0x3E676E), 0.006f); wild(SMOOTH, 0.02f) { paint(rgb(0x24363A)); push(); translate(WR * 0.62f, 0f, 0.013f); puffy(0.003f, 32, 3, heartEdge(0.048f)); pop() } }
        // ---- la bibliothèque : trois rayons pleins, un tiroir en bas
        shelves = take { at(LX, 0f, LZ) { for (s in intArrayOf(-1, 1)) board(s * LW, 0.78f, 0f, 0.028f, 0.78f, 0.17f, oak, 0.010f, 0.12f); for (y in floatArrayOf(0.03f, 0.36f, 0.75f, 1.13f, 1.54f)) board(0f, y, 0f, LW + (if (y > 1.5f) 0.06f else 0f), 0.022f, 0.175f + (if (y > 1.5f) 0.02f else 0f), honey, 0.010f, 0.12f); wild(SMOOTH, 0f) { paint(rgb(0x5A3A26)); brick(0f, 0.78f, -0.15f, LW, 0.76f, 0.01f, 0.004f) }; hole(0f, 0.20f, 0.10f, LW - 0.03f, 0.13f)
            // sur le dessus : un globe, des livres couchés
            at(-0.30f, 1.562f, 0f) { wild(WOOD, 0.2f) { paint(walnut); drum(0f, 0f, 0f, 0.070f, 0.018f, 0.006f, 24); rope(floatArrayOf(0f, 0.01f, 0f, 0f, 0.05f, 0f), 0.012f, 0.012f, 8, 1) }; wild(SMOOTH, 0.35f) { pebble(0f, 0.155f, 0f, 0.105f, 0.105f, 0.105f, 20, 28, 2f) { x, y, z -> val q = SN.fbm3(x * 1.6f + 4f, y * 1.6f + 2f, z * 1.6f + 7f, 3, 6); paint(if (q > 0.52f) rgb(0x9DB05A) else rgb(0x5E9AAE)) } }; wild(SMOOTH, 0.4f) { paint(brass); push(); translate(0f, 0.155f, 0f); rotate(90f, 1f, 0f, 0f); rotate(20f, 0f, 1f, 0f); hoop(0.116f, 0f, 0.006f, 7, 36); pop() } }
            for ((i, c) in listOf(1, 4, 2).withIndex()) { wild(CLOTH, 0.05f) { paint(spines[c]); brick(0.28f - 0.02f * i, 1.585f + i * 0.048f, 0f, 0.15f - 0.012f * i, 0.021f, 0.11f, 0.006f) }; wild(SMOOTH, 0f) { paint(cream); brick(0.285f - 0.02f * i, 1.585f + i * 0.048f, 0.004f, 0.145f - 0.012f * i, 0.016f, 0.108f, 0.003f) } } } }
        books = floatArrayOf(0.382f, 0.772f, 1.152f).mapIndexed { row, y -> take { var k = row * 14; var x = LX - LW + 0.05f; val end = LX + LW - 0.05f; while (x < end - 0.03f) { val w = 0.034f + 0.034f * SN.hash(k, 1, 6); if (x + w > end) break; if (k % 9 == 7) { x += 0.075f; k++; continue }; val h = (if (y > 1f) 0.27f else 0.24f) + 0.075f * SN.hash(k, 2, 6); val lean = if (k % 9 == 8) 13f else 0f; book(x + w / 2f + (if (lean > 0f) 0.02f else 0f), y, LZ + 0.02f + 0.02f * SN.hash(k, 3, 6), w, h, 0.22f, spines[(SN.hash(k, 4, 6) * 7.99f).toInt()], lean); x += w + 0.003f + (if (lean > 0f) 0.05f else 0f); k++ } } }
        drawer = take { board(0f, 0f, 0f, LW - 0.035f, 0.130f, 0.016f, pale, 0.012f, 0.14f); board(0f, 0f, 0.014f, LW - 0.10f, 0.085f, 0.008f, honey, 0.010f); board(0f, -0.10f, -0.17f, LW - 0.05f, 0.010f, 0.17f, oak, 0.004f); for (s in intArrayOf(-1, 1)) board(s * (LW - 0.05f), -0.02f, -0.17f, 0.010f, 0.090f, 0.17f, oak, 0.004f); wild(SMOOTH, 0.5f) { paint(brass); for (s in intArrayOf(-1, 1)) pebble(s * 0.22f, 0f, 0.036f, 0.022f, 0.022f, 0.018f, 10, 14) } }
        // ---- le coin lecture : une tringle, un rideau, et derrière un matelas et deux coussins
        rod = take { wild(WOOD, 0.2f) { paint(walnut); rope(floatArrayOf(NX - NW - 0.05f, NY, NZ, NX + NW + 0.06f, NY, NZ), 0.018f, 0.018f, 10, 1); pebble(NX + NW + 0.08f, NY, NZ, 0.034f, 0.034f, 0.034f, 12, 16) }; wild(CLOTH, 0f) { paint(cream); rope(floatArrayOf(NX + NW, NY, NZ, NX + NW, NY + 0.24f, NZ - 0.02f), 0.005f, 0.005f, 5, 1) } }
        nook = take { wild(CLOTH, 0f) { paint(rgb(0xD9C8A8)); brick(NX, 0.12f, NZ - 0.40f, NW, 0.10f, 0.32f, 0.05f); pebble(NX - 0.18f, 0.32f, NZ - 0.50f, 0.17f, 0.12f, 0.08f, 12, 20, 3f) { _, _, _ -> paint(rgb(0xD09A3C)) }; pebble(NX + 0.14f, 0.31f, NZ - 0.46f, 0.15f, 0.11f, 0.08f, 12, 20, 3f) { _, _, _ -> paint(rgb(0xA8453A)) } } }
        drape = take { wild(CLOTH, 0f) { sheet(18, 70, floatArrayOf(0f, 0.1f, 1f), { u, v, r -> val w = sin(v * 24f) + 0.35f * sin(v * 41f + 2f); r[0] = v * NW; r[1] = -(NY - 0.03f) * u; r[2] = 0.030f * w * (0.55f + 0.45f * u) }) { u, v -> val w = 0.5f + 0.5f * sin(v * 24f); val star = SN.hash(((v + 1f) * 9f).toInt(), (u * 14f).toInt(), 5) > 0.86f && abs((((v + 1f) * 9f) % 1f) - 0.5f) < 0.16f && abs(((u * 14f) % 1f) - 0.5f) < 0.10f; paint(if (star) rgb(0xF0DCA0) else if (u > 0.93f) rgb(0xD09A3C) else rgb(0x3F5A86), 1f, 0.62f + 0.38f * w) } }; wild(SMOOTH, 0.4f) { paint(brass); for (i in 0 until 8) { push(); translate(-NW + (i + 0.5f) * 2f * NW / 8f, 0.0f, 0f); rotate(90f, 0f, 0f, 1f); hoop(0.028f, 0f, 0.0055f, 6, 18); pop() } } }
        // ---- la malle de voyage : lattes, cuir, deux ferrures
        trunk = take { val lea = rgb(0x8A5236); wild(HIDEISH, 0.18f) { paint(lea); brick(0f, 0.20f, 0f, 0.40f, 0.19f, 0.25f, 0.022f) }; wild(SMOOTH, 0f) { paint(rgb(0x2E1C12)); brick(0f, 0.388f, 0f, 0.37f, 0.006f, 0.22f, 0.002f) }; for (y in floatArrayOf(0.04f, 0.35f)) for (s in intArrayOf(-1, 1)) { board(0f, y, s * 0.252f, 0.405f, 0.022f, 0.010f, honey, 0.006f); board(s * 0.402f, y, 0f, 0.010f, 0.022f, 0.255f, honey, 0.006f) }; for (x in intArrayOf(-1, 1)) for (z in intArrayOf(-1, 1)) wild(SMOOTH, 0.4f) { paint(brass); for (y in floatArrayOf(0.05f, 0.34f)) pebble(x * 0.385f, y, z * 0.238f, 0.040f, 0.040f, 0.040f, 8, 12, 3f) }
            // deux étiquettes de voyage
            wild(SMOOTH, 0.02f) { for ((x, y, c) in listOf(Triple(-0.20f, 0.20f, rgb(0xE9C77A)), Triple(0.24f, 0.18f, rgb(0x9FC0C4)))) { push(); translate(x, y, 0.252f); rotate(x * 40f, 0f, 0f, 1f); paint(c); brick(0f, 0f, 0f, 0.075f, 0.048f, 0.003f, 0.002f); paint(rgb(0xB8443A)); pebble(-0.03f, 0f, 0.003f, 0.024f, 0.024f, 0.002f, 5, 14); paint(cream, 0.7f); for (k in 0..1) brick(0.030f, 0.012f - 0.024f * k, 0.003f, 0.030f, 0.004f, 0.002f, 0.001f); pop() } } }
        trunkLid = take { wild(HIDEISH, 0.18f) { val n = 18; sheet(2, n + 1, floatArrayOf(0f, 1f, 0f), { u, v, r -> val a = v * 1.5708f; r[0] = (u - 0.5f) * 0.80f; r[1] = cos(a) * 0.12f; r[2] = 0.25f + sin(a) * 0.25f }) { _, _ -> paint(rgb(0x8A5236)) }; for (s in intArrayOf(-1, 1)) { paint(rgb(0x8A5236), 0.9f); val c0 = vtx(s * 0.40f, 0f, 0.25f, s.toFloat(), 0f, 0f, 0f, 0f); var p0 = -1; for (i in 0..n) { val a = (i / n.toFloat() * 2f - 1f) * 1.5708f; val q = vtx(s * 0.40f, cos(a) * 0.12f, 0.25f + sin(a) * 0.25f, s.toFloat(), 0f, 0f, 0f, 0f); if (p0 >= 0) tri(c0, p0, q); p0 = q } } }
            for (x in floatArrayOf(-0.27f, 0f, 0.27f)) { wild(WOOD, 0.14f) { paint(honey); val q = FloatArray(13 * 3); for (i in 0..12) { val a = (i / 6f - 1f) * 1.5708f; q[i * 3] = x; q[i * 3 + 1] = cos(a) * 0.124f; q[i * 3 + 2] = 0.25f + sin(a) * 0.254f }; rope(q, 0.017f, 0.017f, 8, 1) } }; board(0f, 0.004f, 0.506f, 0.405f, 0.018f, 0.010f, honey, 0.006f); wild(SMOOTH, 0.45f) { paint(brass); brick(0f, -0.012f, 0.520f, 0.042f, 0.040f, 0.008f, 0.006f); paint(rgb(0x3A2A1C)); pebble(0f, -0.018f, 0.529f, 0.009f, 0.012f, 0.003f, 6, 9) } }
        // ---- le grand coussin rapiécé, le tapis tressé, le livre géant, le panier
        cushion = take { wild(CLOTH, 0f) { pebble(0f, 0.095f, 0f, 0.31f, 0.100f, 0.27f, 16, 40, 2.9f) { x, y, z -> val q = (if (x > 0f) 1 else 0) + (if (z > 0f) 2 else 0); val c = listOf(rgb(0xA8453A), rgb(0xD9B25A), rgb(0x3F6F78), rgb(0xE3CFA6))[q]; val seam = min(abs(x), abs(z)); paint(c, if (seam < 0.030f) 0.62f else 0.92f + 0.08f * y) }; paint(rgb(0xB9683C)); pebble(0f, 0.192f, 0f, 0.030f, 0.014f, 0.030f, 8, 14) }; wild(CLOTH, 0f) { for (sx in intArrayOf(-1, 1)) for (sz in intArrayOf(-1, 1)) for (k in 0..4) { paint(rgb(0xD9B25A)); rope(floatArrayOf(sx * 0.27f, 0.09f, sz * 0.23f, sx * (0.32f + 0.01f * k), 0.05f, sz * (0.27f + 0.012f * (k - 2)), sx * (0.34f + 0.008f * k), 0.012f, sz * (0.28f + 0.016f * (k - 2))), 0.006f, 0.004f, 5, 2) } } }
        rug = take { val cs = hue(0x3F6F78, 0xE3CFA6, 0xA8453A, 0xD09A3C, 0xE3CFA6); wild(CLOTH, 0f) { for (i in 0 until 13) { val r = 0.030f + i * 0.026f; val n = 44; val q = FloatArray((n + 1) * 3); for (j in 0..n) { val a = j * TAU / n; q[j * 3] = sin(a) * r * 1.35f + 0.12f * (if (sin(a) > 0f) 1f else -1f) * min(1f, abs(sin(a)) * 3f); q[j * 3 + 1] = 0.012f + 0.003f * sin(j * 3.1f); q[j * 3 + 2] = cos(a) * r }; val k = nv; paint(cs[i % 5]); rope(q, 0.0150f, 0.0150f, 6, 1); for (e in k until nv) { val s = 0.84f + 0.2f * abs(sin(atan2(v[e * 12], v[e * 12 + 2]) * (10f + i * 3f))); for (z in 8..10) v[e * 12 + z] *= s } }; paint(rgb(0xB79A6C)); pebble(0f, 0.007f, 0f, 0.545f, 0.005f, 0.325f, 6, 40, 2.3f) } }
        big = take { wild(HIDEISH, 0.12f) { paint(rgb(0x35568A)); brick(0f, 0.012f, 0f, 0.30f, 0.012f, 0.22f, 0.006f); brick(0f, 0.132f, 0f, 0.30f, 0.012f, 0.22f, 0.006f); push(); translate(-0.30f, 0.072f, 0f); rotate(90f, 1f, 0f, 0f); drum(0f, -0.22f, 0f, 0.071f, 0.44f, 0.008f, 20); pop() }; wild(SMOOTH, 0.02f) { for (i in 0 until 7) { paint(cream, 0.88f + 0.10f * (i % 2)); brick(0.004f, 0.030f + i * 0.0145f, 0f, 0.283f - 0.003f * (i % 2), 0.0068f, 0.205f - 0.003f * (i % 2), 0.002f) } }
            wild(SMOOTH, 0.35f) { paint(brass); for (x in floatArrayOf(-0.255f, 0.255f)) for (z in floatArrayOf(-0.18f, 0.18f)) pebble(x, 0.146f, z, 0.028f, 0.004f, 0.026f, 5, 12, 4f); rope(floatArrayOf(-0.20f, 0.146f, -0.14f, 0.21f, 0.146f, -0.14f, 0.21f, 0.146f, 0.14f, -0.20f, 0.146f, 0.14f, -0.20f, 0.146f, -0.14f), 0.0035f, 0.0035f, 5, 1); push(); translate(0.005f, 0.146f, 0f); rotate(-90f, 1f, 0f, 0f); puffy(0.007f, 50, 4, com.goodbrainrot.app.ui.forest.starEdge(0.070f)); pop() } }
        basket = take { wicker(0.24f, false) }; basketLid = take { wicker(0.24f, true) }
        // ---- ce qui traîne : une pile de livres, un tableau, une guirlande d'étoiles
        clutter = take { at(-1.98f, 0f, 0.10f, 12f) { for ((i, c) in listOf(2, 5, 0, 3).withIndex()) { push(); rotate(i * 23f - 20f, 0f, 1f, 0f); wild(CLOTH, 0.05f) { paint(spines[c]); brick(0f, 0.034f + i * 0.066f, 0f, 0.155f - 0.010f * i, 0.030f, 0.115f, 0.007f) }; wild(SMOOTH, 0f) { paint(cream); brick(0.006f, 0.034f + i * 0.066f, 0.004f, 0.151f - 0.010f * i, 0.022f, 0.114f, 0.003f) }; pop() }; at(0f, 0.27f, 0f) { mug(0f, 0f, 0f, rgb(0xA8453A)) } }
            at(0.24f, 1.62f, BACK + 0.03f) { for (s in intArrayOf(-1, 1)) { board(s * 0.17f, 0f, 0.01f, 0.016f, 0.225f, 0.014f, walnut, 0.005f); board(0f, s * 0.21f, 0.01f, 0.185f, 0.016f, 0.014f, walnut, 0.005f) }; wild(CLOTH, 0f) { paint(rgb(0xEBDDBE)); brick(0f, 0f, 0.004f, 0.16f, 0.20f, 0.003f, 0.001f) }; wild(SMOOTH, 0.02f) { paint(rgb(0xD9773A)); push(); translate(0f, 0.01f, 0.008f); rotate(-28f, 0f, 0f, 1f); pebble(0f, 0f, 0f, 0.085f, 0.055f, 0.004f, 6, 20); pop(); paint(rgb(0x4B6A44)); brick(0f, -0.135f, 0.008f, 0.13f, 0.022f, 0.003f, 0.001f) } }
            wild(CLOTH, 0f) { paint(cream); val n = 22; val q = FloatArray((n + 1) * 3); for (i in 0..n) { val t = i / n.toFloat(); q[i * 3] = -0.66f + 1.32f * t; q[i * 3 + 1] = 2.33f - 0.18f * 4f * t * (1f - t); q[i * 3 + 2] = -0.66f }; rope(q, 0.005f, 0.005f, 5, 1) }; wild(SMOOTH, 0.12f, 0.25f) { for (i in 0 until 7) { val t = (i + 0.5f) / 7f; paint(if (i % 2 == 0) rgb(0xF0C860) else rgb(0xF6EAC8)); push(); translate(-0.66f + 1.32f * t, 2.33f - 0.18f * 4f * t * (1f - t) - 0.055f, -0.655f); rotate(8f * (i % 3 - 1), 0f, 0f, 1f); puffy(0.010f, 40, 4, com.goodbrainrot.app.ui.forest.starEdge(0.050f)); pop() } } }
        lamp = take { wild(CLOTH, 0f) { paint(rgb(0x4A3A2C)); rope(floatArrayOf(0f, 0.18f, 0f, 0f, 1.2f, 0f), 0.006f, 0.006f, 6, 1) }; wild(SMOOTH, 0.10f, 0.55f) { spun(floatArrayOf(0.19f, 0.17f, 0.06f, 0f), floatArrayOf(0.035f, 0.060f, 0.130f, 0.150f), 40, { u, _ -> 1f + 0.03f * sin(u * TAU * 12f) }) { u, v -> paint(rgb(0xF0B95A), 0.80f + 0.2f * v + 0.08f * sin(u * TAU * 12f)) } }; wild(SMOOTH, 0f, 1f) { paint(rgb(0xFFE2A0)); pebble(0f, 0.035f, 0f, 0.048f, 0.055f, 0.048f, 12, 16) } }
        // ---- dehors : le feuillage du grand arbre, tout autour ; loin dessous, le sol de la forêt
        greens = take { val lite = rgb(0xA3B84A); val deep = rgb(0x3E6230); wild(LEAF, 0.12f) { for (i in 0 until 900) { val s = if (i % 2 == 0) -1f else 1f; val t = SN.hash(i, 1, 9); val x: Float; val y: Float; val z: Float; if (i % 9 < 5) { x = s * (HALF + 0.35f + 1.5f * SN.hash(i, 2, 9)); y = -0.95f + 2.6f * t * t; z = 0.5f + 0.9f * SN.hash(i, 3, 9) - 1.5f * t } else if (i % 9 < 7) { x = s * (HALF - 2.2f * SN.hash(i, 2, 9)); y = -0.62f + 0.20f * t; z = EDGE + 0.05f + 0.25f * SN.hash(i, 3, 9) } else { x = s * (1.1f + 1.8f * t); y = APEX - x * s * SLOPE + 0.25f + 0.35f * SN.hash(i, 3, 9); z = EDGE - 0.1f - 0.8f * SN.hash(i, 4, 9) }
                push(); translate(x, y, z); rotate(rnd.nextInt(360).toFloat(), 0f, 1f, 0f); rotate(80f + 70f * rnd.nextFloat(), 1f, 0f, 0f); paintMix(deep, lite, (0.2f + 0.8f * rnd.nextFloat())); leaflet(0.13f + 0.07f * rnd.nextFloat(), 0.052f, 0.3f, 0.4f); pop() } } }
        land = take { wild(MOSS, 0f) { for (i in 0 until 12) pebble(-6f + i * 1.1f, -2.7f, -1.5f - 1.5f * SN.hash(i, 1, 4), 1.4f, 0.7f, 1.4f, 10, 18) { _, y, _ -> paint(rgb(0x54682C), 0.6f + 0.4f * y) }; for (k in 0 until 3) for (i in 0 until 9) pebble(-6.4f + i * 1.6f + 0.7f * (k % 2), -3.75f - 1.05f * k, -0.9f + 0.75f * k + 0.5f * SN.hash(i, k, 6), 1.75f, 1.0f, 1.5f, 9, 16) { _, y, _ -> paint(rgb(0x54682C), 0.56f + 0.36f * y) } } }
        all = listOf(shell, floor, front, beams, sky, pane, shutter, shelves, drawer, rod, drape, nook, trunk, trunkLid, cushion, rug, big, basket, basketLid, clutter, lamp, greens, land) + books
    }

    override fun spot(s: Spot): FloatArray = when (s) { Spot.TRUNK -> floatArrayOf(TX, 0.28f, TZ, 0.46f); Spot.CUSHION -> floatArrayOf(CX, 0.11f, CZ, 0.36f); Spot.RUG -> floatArrayOf(RX, 0.03f, RZ, 0.42f); Spot.BOOK -> floatArrayOf(GX, 0.09f, GZ, 0.36f); Spot.BASKET -> floatArrayOf(PX, 0.20f, PZ, 0.30f); Spot.DRAWER -> floatArrayOf(LX, 0.21f, LZ + 0.2f, 0.42f); Spot.CURTAIN -> floatArrayOf(NX, 0.62f, NZ, 0.52f); Spot.WINDOW -> floatArrayOf(WX, WY, BACK + 0.1f, 0.46f); else -> floatArrayOf(0f, 0.5f, 0f, 0.3f) }
    override fun mouth(s: Spot): FloatArray = when (s) { Spot.TRUNK -> floatArrayOf(TX, 0.44f, TZ + 0.05f); Spot.CUSHION -> floatArrayOf(CX, 0.12f, CZ + 0.18f); Spot.RUG -> floatArrayOf(RX, 0.05f, RZ + 0.12f); Spot.BOOK -> floatArrayOf(GX, 0.12f, GZ + 0.18f); Spot.BASKET -> floatArrayOf(PX, 0.30f, PZ + 0.04f); Spot.DRAWER -> floatArrayOf(LX - 0.16f, 0.27f, LZ + 0.22f); Spot.CURTAIN -> floatArrayOf(NX, 0.34f, NZ + 0.02f); Spot.WINDOW -> floatArrayOf(WX, WY - 0.08f, BACK + 0.20f); else -> floatArrayOf(0f, 0.5f, 0f) }
    override fun light(l: ToyLight, away: Float, lit: Float, t: Float) { ForestLight.indoor(l, away, lit); l.set(l.keyDir, -0.42f, 0.55f, 0.72f); l.keyCol[0] *= 1.08f; l.keyCol[1] *= 1.02f }
    override fun draw(g: ToyScene, t: Float, open: FloatArray, lit: Float, wide: Boolean) {
        val id = ToyScene.IDENT; fun o(s: Spot) = open[s.ordinal].coerceIn(0f, 1.15f)
        g.put(shell, id, 0f, false, false).twoSided = true; g.put(floor, id, 0f, false, false); g.put(front, id, 0f, false, false); g.put(beams, id, 0f, false, false); g.put(sky, id, 0f, false, false).glow = 0.10f; g.put(pane, id, 0f, true, false)
        val w = o(Spot.WINDOW); for (s in intArrayOf(-1, 1)) g.put(shutter, set { mv(WX + s * WR * 1.04f, WY, BACK + 0.075f); if (s < 0) scl(1f, 1f, 1f) else scl(-1f, 1f, 1f); turn(-128f * w, 0f, 1f, 0f) }, 0f, true, false).twoSided = true
        g.put(shelves, id, 0f, true, false); for (q in books) g.put(q, id, 0f, true, false); g.put(drawer, set { mv(LX, 0.20f, LZ + 0.175f + 0.29f * o(Spot.DRAWER)) }, 0f, true, false)
        g.put(nook, id, 0f, true, false); g.put(rod, id, 0f, true, false); g.put(drape, set { val k = o(Spot.CURTAIN); mv(NX - NW * 0.72f * k, NY, NZ); scl(1f - 0.72f * k, 1f, 1f + 0.8f * k) }, 0f, true, false).twoSided = true
        g.put(trunk, set { mv(TX, 0f, TZ); turn(-22f, 0f, 1f, 0f) }, 0f, true, false); g.put(trunkLid, set { mv(TX, 0f, TZ); turn(-22f, 0f, 1f, 0f); mv(0f, 0.392f, -0.25f); turn(-72f * o(Spot.TRUNK), 1f, 0f, 0f) }, 0f, true, false).twoSided = true
        g.put(cushion, set { mv(CX, 0f, CZ - 0.24f); turn(14f, 0f, 1f, 0f); turn(-52f * o(Spot.CUSHION), 1f, 0f, 0f); mv(0f, 0f, 0.24f) }, 0f, true, false); g.put(rug, set { mv(RX, 0f, RZ - 0.32f); turn(-58f * o(Spot.RUG), 1f, 0f, 0f); mv(0f, 0f, 0.32f) }, 0f, true, false)
        g.put(big, set { mv(GX, 0f, GZ - 0.20f); turn(-18f, 0f, 1f, 0f); turn(-50f * o(Spot.BOOK), 1f, 0f, 0f); mv(0f, 0f, 0.20f) }, 0f, true, false).twoSided = true
        g.put(basket, set { mv(PX, 0f, PZ) }, 0f, true, false); g.put(basketLid, set { mv(PX, 0.312f, PZ - 0.24f); turn(-78f * o(Spot.BASKET), 1f, 0f, 0f) }, 0f, true, false)
        g.put(clutter, id, 0f, true, false); g.put(lamp, set { mv(-0.10f, 1.98f, -0.70f); turn(1.6f * sin(t * 0.9f), 0f, 0f, 1f) }, 0f, false, false).also { it.twoSided = true; it.glow = 0.15f * (lit - 0.5f) }
        g.put(greens, set { mv(0.01f * sin(t * 0.7f), 0f, 0f) }, 0f, false, false).also { it.kind = 5f; it.twoSided = true }; g.put(land, id, 0f, false, false).kind = 5f
    }

    private companion object { const val HIDEISH = 7; const val HALF = 2.20f; const val APEX = 2.98f; const val SLOPE = 0.98f; const val BACK = -2.0f; const val EDGE = 1.12f; const val WX = -0.72f; const val WY = 1.42f; const val WR = 0.36f
        const val LX = 1.02f; const val LZ = -1.78f; const val LW = 0.60f; const val NX = -1.70f; const val NZ = -1.12f; const val NW = 0.36f; const val NY = 1.12f; const val TX = 1.62f; const val TZ = -0.72f; const val CX = 0.56f; const val CZ = 0.34f; const val RX = -0.62f; const val RZ = 0.66f; const val GX = 1.38f; const val GZ = 0.46f; const val PX = 0.34f; const val PZ = -0.42f }
}
