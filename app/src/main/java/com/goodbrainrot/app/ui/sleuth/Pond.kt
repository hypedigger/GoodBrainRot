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

/** L'étang et son ponton. De jour il est clair ; [night] : la brume et la lune, pour le fantôme. L'eau reflète tout ce qui la borde. */
internal class Pond(b: MB, private val night: Boolean) : Place(b, 131, Site.POND) {
    private val land = Clearing(MB()); private val shore: SMesh; private val water: SMesh; private val rocks: SMesh; private val tufts: List<SMesh>; private val jetty: SMesh; private val hatch: SMesh; private val boat: SMesh; private val sail: SMesh; private val posts: SMesh; private val net: SMesh; private val pail: SMesh; private val scoop: SMesh; private val lily: SMesh; private val lilies: SMesh; private val basket: SMesh; private val basketLid: SMesh; private val reeds: SMesh; private val back: SMesh; private val lamp: SMesh; private val moon: SMesh
    override val all: List<SMesh>
    override val hero = floatArrayOf(-0.42f, 0.55f, -0.62f)
    override val painting = if (night) "arena_jardin" else "arena_clairiere"; override val horizon = if (night) floatArrayOf(0.66f, 0.66f) else floatArrayOf(0.74f, 0.70f); override val tone = if (night) floatArrayOf(0.62f, 0.72f, 1.0f) else floatArrayOf(1f, 1f, 1f)
    override val mirror = LEVEL; override val dapple = if (night) 0f else 0.55f
    override val frame = floatArrayOf(0.94f, -0.6f, 4.4f, 3.0f); override val frameTall = floatArrayOf(1.08f, -0.6f, 3.75f, 3.2f)
    override val marks = Marks(friend = floatArrayOf(-1.46f, 0.70f, 28f), friendTall = floatArrayOf(-1.28f, 0.80f, 28f), other = floatArrayOf(0.02f, -0.92f, -10f), aside = mapOf(Spot.REEDS to floatArrayOf(-0.86f, 0.92f)),
        guests = listOf(floatArrayOf(-0.80f, 0.10f), floatArrayOf(1.10f, 0.86f), floatArrayOf(0.60f, 0.98f)), guestsTall = listOf(floatArrayOf(-0.80f, 0.10f), floatArrayOf(1.12f, 0.82f), floatArrayOf(0.60f, 0.98f)), joker = floatArrayOf(0.58f, 0.80f), feast = floatArrayOf(0.08f, 0.52f), feastTall = floatArrayOf(0.08f, 0.52f), sorry = floatArrayOf(0.0f, 0.78f), otherFeast = floatArrayOf(-0.02f, -0.40f), otherFeastTall = floatArrayOf(-0.02f, -0.40f))
    /** Où l'on est par rapport à la rive : moins de 1, dans l'eau. */
    private fun lake(x: Float, z: Float): Float { val a = atan2(x, z + 2.6f); val w = 1f + 0.05f * sin(a * 3f + 1f) + 0.03f * sin(a * 7f); return sqrt((x / 3.9f).pow(2) + ((z + 2.6f) / 2.75f).pow(2)) / w }
    private fun ground(x: Float, z: Float): Float { val r = lake(x, z); val far = sstep(2.2f, 4.5f, sqrt(x * x + z * z)); return -0.62f * sstep(1.04f, 0.80f, r) + far * (SN.fbm(x * 0.55f + 40f, z * 0.55f + 40f, 3, 5) - 0.42f) * 0.6f * sstep(1.05f, 1.5f, r) - 0.13f * max(0f, -z - 6.2f) }

    init {
        val straw = rgb(0xC9A25E); val blue = rgb(0x4F7F92)
        shore = take { val rr = floatArrayOf(.965f, .98f, 1.0f, 1.03f, 1.09f, 1.18f, 1.32f, 1.5f, 1.75f, 2.1f, 2.6f, 3.3f, 4.4f, 6.5f, 14f); val n = 110; val q = FloatArray(rr.size * (n + 1) * 3); val ref = FloatArray(q.size) { if (it % 3 == 1) 1f else 0f }; val cl = FloatArray(rr.size * (n + 1) * 4)
            for (i in rr.indices) for (j in 0..n) { val a = (j % n) * TAU / n; val x = sin(a) * rr[i] * 3.9f; val z = -2.6f + cos(a) * rr[i] * 2.75f; val k = i * (n + 1) + j; q[k * 3] = x; q[k * 3 + 1] = ground(x, z); q[k * 3 + 2] = z; val r = lake(x, z)
                cl[k * 4] = max(sstep(1.09f, 0.99f, r), sstep(1.5f, 0.5f, abs(x - 0.1f)) * sstep(-0.2f, 0.4f, z)) * 0.95f; cl[k * 4 + 3] = 0.55f + 0.45f * sstep(0.98f, 1.10f, r) }; grid(rr.size, n + 1, q, FloatArray(rr.size * (n + 1) * 2), ref, cl, true) }
        water = take { val n = 72; val rr = floatArrayOf(0f, 0.3f, 0.6f, 0.85f, 1.0f, 1.06f); val q = FloatArray(rr.size * (n + 1) * 3); val ref = FloatArray(q.size) { if (it % 3 == 1) 1f else 0f }; val cl = FloatArray(rr.size * (n + 1) * 4); for (i in rr.indices) for (j in 0..n) { val a = (j % n) * TAU / n; val k = i * (n + 1) + j; q[k * 3] = sin(a) * rr[i] * 3.9f; q[k * 3 + 1] = LEVEL; q[k * 3 + 2] = -2.6f + cos(a) * rr[i] * 2.75f; cl[k * 4] = rr[i].coerceAtMost(1f); cl[k * 4 + 1] = 1f; cl[k * 4 + 2] = 1f; cl[k * 4 + 3] = 1f }; grid(rr.size, n + 1, q, FloatArray(rr.size * (n + 1) * 2), ref, cl, true) }
        // ---- des galets ronds le long de l'eau, et des touffes d'herbe
        rocks = take { for (i in 0 until 64) { val a = i * TAU / 64f + 0.05f * SN.hash(i, 1, 2); val r = 1.01f + 0.06f * SN.hash(i, 2, 2); val x = sin(a) * r * 3.9f; val z = -2.6f + cos(a) * r * 2.75f; if (z > -0.1f && x > -1.05f && x < 0.25f) continue; val s = 0.07f + 0.13f * SN.hash(i, 3, 2).pow(1.5f); val q = nv; wild(STONE, 0.12f) { pebble(x, LEVEL + 0.07f + s * 0.25f, z, s * 1.3f, s * 0.72f, s, 10, 18, 2.7f) { _, y, _ -> paint(if (i % 3 == 0) rgb(0x8A7F70) else rgb(0x6F7C88), 0.85f + 0.25f * SN.hash(i, 4, 2), 0.5f + 0.5f * sstep(-0.6f, 0.4f, y)) } }; for (e in q until nv) { val o = e * 12; val nn = SN.fbm3(v[o] * 4f + i, v[o + 1] * 4f, v[o + 2] * 4f, 2, i) - 0.5f; for (c in 0..2) v[o + c] += v[o + 3 + c] * nn * 0.2f * s } } }
        tufts = List(2) { g -> take { val lite = rgb(0x93AC3E); val deep = rgb(0x3F5A20); var made = 0; while (made < 170) { val a = rnd.nextFloat() * TAU; val r = 1.10f + 1.3f * rnd.nextFloat().pow(1.7f); val x = sin(a) * r * 3.9f; val z = -2.6f + cos(a) * r * 2.75f; if (z > 0.15f && abs(x) < 1.75f) { made++; continue }; if (z > 1.4f) { made++; continue }; made++; val y = ground(x, z); val h = 0.14f + 0.17f * rnd.nextFloat(); val tn = rnd.nextFloat()
            wild(LEAF, 0.15f) { for (q in 0 until 7) { val an = rnd.nextFloat() * TAU; val sp = 0.07f * sqrt(rnd.nextFloat()); push(); translate(x + cos(an) * sp, y - 0.01f, z + sin(an) * sp); rotate(an * 57.3f, 0f, 1f, 0f); rotate(8f + 26f * rnd.nextFloat(), 1f, 0f, 0f); paintMix(deep, lite, (0.35f + tn * 0.5f)); leaflet(h * (0.6f + 0.6f * rnd.nextFloat()), 0.0085f, 0.3f, 0.5f); pop() } } } } }
        // ---- le ponton : des planches grises en travers de deux poutres, des pieux ; la dernière planche du devant se lève
        jetty = take { val g = rgb(0xA8937A); var k = 0; var z = DZ1; while (z > DZ0) { if (z < DZ1 - 0.30f || z > DZ1 - 0.02f) board(DX + 0.012f * (SN.hash(k, 1, 3) - 0.5f), -0.018f, z, DW + 0.03f * SN.hash(k, 2, 3), 0.020f, 0.068f, g, 0.010f, 0.08f); z -= 0.145f; k++ }; for (s in intArrayOf(-1, 1)) { board(DX + s * (DW - 0.10f), -0.075f, (DZ0 + DZ1) / 2f, 0.040f, 0.036f, (DZ1 - DZ0) / 2f, walnut, 0.010f)
                for (q in floatArrayOf(DZ0 + 0.10f, (DZ0 + DZ1) / 2f)) { wild(BARK, 0.03f) { paint(rgb(0xA58A70)); rope(floatArrayOf(DX + s * DW, LEVEL - 0.02f, q, DX + s * DW, 0f, q, DX + s * DW, if (q < -1.2f) 0.30f else 0.12f, q), 0.052f, 0.048f, 12, 3) }; wild(WOOD, 0.05f) { paint(pale); drum(DX + s * DW, if (q < -1.2f) 0.295f else 0.115f, q, 0.047f, 0.010f, 0.003f, 16) } }
                wild(CLOTH, 0f) { paint(rgb(0xD0B98A)); at(DX + s * DW, 0.20f, DZ0 + 0.10f) { for (i in 0..2) hoop(0.056f, i * 0.016f, 0.009f, 6, 18) } } }; wild(CLOTH, 0f) { paint(rgb(0xD0B98A)); rope(floatArrayOf(DX - DW, 0.21f, DZ0 + 0.10f, DX, 0.12f, DZ0 + 0.09f, DX + DW, 0.21f, DZ0 + 0.10f), 0.010f, 0.010f, 7, 8) } }
        hatch = take { for (i in 0..1) board(0f, 0f, i * -0.145f, DW + 0.02f, 0.020f, 0.068f, rgb(0xB29C82), 0.010f, 0.08f); for (s in intArrayOf(-1, 1)) board(s * 0.36f, -0.030f, -0.072f, 0.030f, 0.012f, 0.13f, walnut, 0.006f) }
        // ---- la barque : une coque à clins, un banc, une bâche qui la couvre
        boat = take { val n = 26; val rows = 9; fun half(t: Float) = 0.30f * (1f - abs(2f * t - 1f).pow(2.6f)).coerceAtLeast(0f).pow(0.75f)
            for (f in 0..1) wild(WOOD, 0.16f) { sheet(rows + 1, 2 * n + 1, floatArrayOf(0f, if (f == 0) -0.4f else 0.6f, 0f), { u, v, r -> val t = (v + 1f) / 2f; val h = half(t) * (if (f == 0) 1f else 0.93f); val a = (u * 2f - 1f) * 1.45f; val sheer = 0.10f * abs(2f * t - 1f).pow(2f); r[0] = sin(a) / sin(1.45f) * h; r[1] = (if (f == 0) 0f else 0.012f) + (0.27f + sheer) * (1f - cos(a) / 1f).coerceIn(0f, 1f) / (1f - cos(1.45f)); r[2] = (t - 0.5f) * 1.30f }) { u, _ -> val strake = abs(((u * 10f) % 1f) - 0.5f) * 2f; val rim = abs(u * 2f - 1f) > 0.82f; paint(if (rim) cream else if (f == 0) blue else honey, 0.80f + 0.22f * sstep(0f, 0.25f, 1f - strake)) } }
            for (s in intArrayOf(-1, 1)) wild(WOOD, 0.16f) { paint(walnut); val q = FloatArray((n + 1) * 3); for (i in 0..n) { val t = i / n.toFloat(); q[i * 3] = s * half(t); q[i * 3 + 1] = 0.27f + 0.10f * abs(2f * t - 1f).pow(2f) + 0.006f; q[i * 3 + 2] = (t - 0.5f) * 1.30f }; rope(q, 0.018f, 0.018f, 8, 1) }; board(0f, 0.20f, 0.02f, 0.255f, 0.014f, 0.075f, pale, 0.008f); wild(SMOOTH, 0.4f) { paint(brass); pebble(0f, 0.385f, 0.64f, 0.028f, 0.028f, 0.028f, 10, 14) } }
        sail = take { val c = rgb(0xD9C49A); wild(CLOTH, 0f) { sheet(20, 26, floatArrayOf(0f, 1f, 0f), { u, v, r -> val t = 0.10f + 0.62f * u; val h = 0.30f * (1f - abs(2f * t - 1f).pow(2.6f)).pow(0.75f) + 0.022f; val droop = sstep(0.86f, 1f, abs(v)); r[0] = v * h; r[1] = 0.315f + 0.10f * abs(2f * t - 1f).pow(2f) + 0.055f * (1f - v * v) - 0.085f * droop + 0.010f * sin(u * 17f) * (1f - v * v); r[2] = (t - 0.5f) * 1.30f }) { u, v -> val st = abs(v) in 0.30f..0.44f; paint(if (st) rgb(0xB8493C) else c, 0.92f + 0.10f * sin(u * 17f)) } } }
        // ---- le filet de pêche qui sèche sur deux piquets, avec ses flotteurs
        posts = take { for (x in floatArrayOf(-0.40f, 0.40f)) { wild(BARK, 0.03f) { paint(rgb(0xA58A70)); rope(floatArrayOf(x, -0.05f, 0f, x * 1.02f, 0.40f, 0f, x * 1.03f, 0.74f, 0f), 0.032f, 0.026f, 10, 4) } }; wild(BARK, 0.03f) { paint(rgb(0xB99A7C)); rope(floatArrayOf(-0.50f, 0.66f, 0.01f, 0f, 0.665f, 0.01f, 0.50f, 0.655f, 0.01f), 0.020f, 0.020f, 8, 2) } }
        net = take { val c = rgb(0xD8C08E); fun px(u: Float, v: Float) = floatArrayOf(v * (0.42f - 0.03f * u), -0.62f * u , 0.030f + 0.20f * u * u + 0.018f * sin(v * 7f) * u)
            wild(CLOTH, 0f) { paint(c); val m = 13; for (d in intArrayOf(-1, 1)) for (k in -m..m) { val pts = ArrayList<Float>(); for (i in 0..12) { val u = i / 12f; val v = (k / m.toFloat()) * 2f + d * (u * 1.5f - 0.75f); if (v < -1f || v > 1f) continue; val q = px(u, v); pts.add(q[0]); pts.add(q[1]); pts.add(q[2]) }; if (pts.size >= 6) rope(pts.toFloatArray(), 0.0046f, 0.0046f, 4, 1) }
                val e = FloatArray(25 * 3); for (i in 0..24) { val q = px(1f, i / 12f - 1f); for (z in 0..2) e[i * 3 + z] = q[z] }; rope(e, 0.011f, 0.011f, 6, 1); for (s in intArrayOf(-1, 1)) { val w = FloatArray(13 * 3); for (i in 0..12) { val q = px(i / 12f, s.toFloat()); for (z in 0..2) w[i * 3 + z] = q[z] }; rope(w, 0.009f, 0.009f, 6, 1) } }
            wild(SMOOTH, 0.2f) { for (i in 0 until 6) { val q = px(1f, -0.92f + i * 0.368f); paint(if (i % 2 == 0) rgb(0xC24A34) else cream); pebble(q[0], q[1], q[2] + 0.004f, 0.034f, 0.026f, 0.026f, 10, 14) } } }
        // ---- le seau de bois, et la feuille posée dessus
        pail = take { wild(WOOD, 0.10f) { spun(floatArrayOf(0f, 0.004f, 0.14f, 0.27f, 0.275f, 0.27f), floatArrayOf(0f, 0.135f, 0.155f, 0.172f, 0.165f, 0.150f), 64, { u, _ -> 1f - 0.02f * (1f - abs(sin(u * 3.14159f * 14f))).pow(6) }) { u, _ -> paint(honey, 0.84f + 0.3f * SN.hash((u * 14f).toInt() % 14, 3, 5)) } }; wild(SMOOTH, 0.4f) { paint(rgb(0x5A5856)); for ((y, r) in listOf(0.06f to 0.146f, 0.21f to 0.166f)) spun(floatArrayOf(y - 0.014f, y - 0.012f, y + 0.012f, y + 0.014f), floatArrayOf(r - 0.004f, r + 0.006f, r + 0.007f, r - 0.003f), 50); rope(FloatArray(33) { val i = it / 3; val a = -1.45f + 2.9f * i / 10f; when (it % 3) { 0 -> sin(a) * 0.174f; 1 -> 0.225f; else -> 0.02f + cos(a) * 0.140f } }, 0.006f, 0.006f, 6, 1) }; wild(SMOOTH, 0f) { paint(rgb(0x20303A)); drum(0f, 0.245f, 0f, 0.152f, 0.006f, 0.002f, 30) } }
        fun MB.pad(r: Float, c: FloatArray) { wild(LEAF, 0.35f) { val n = 40; sheet(8, n + 1, floatArrayOf(0f, 1f, 0f), { u, w, q -> val a = 0.16f + (w + 1f) / 2f * (TAU - 0.32f); q[0] = sin(a) * r * u; q[1] = 0.010f + 0.030f * u.pow(5) + 0.006f * sin(a * 9f) * u * u; q[2] = cos(a) * r * u }) { u, w -> val vein = abs((((w + 1f) * 6f) % 1f) - 0.5f) > 0.45f; paint(c, (if (vein) 1.15f else 0.94f) * (0.86f + 0.14f * u)) } } }
        fun MB.lotus(x: Float, y: Float, z: Float, s: Float, c: FloatArray) { push(); translate(x, y, z); for (k in 0 until 16) { push(); rotate(k * 45f + (if (k >= 8) 22f else 0f), 0f, 1f, 0f); rotate(if (k >= 8) 34f else 62f, 1f, 0f, 0f); wild(LEAF, 0.18f) { paint(c, if (k >= 8) 1.05f else 0.94f); leaf(s, s * 0.30f, 0.35f, 0.7f) }; pop() }; wild(SMOOTH, 0.05f) { paint(rgb(0xF0C24A)); pebble(0f, s * 0.18f, 0f, s * 0.18f, s * 0.15f, s * 0.18f, 8, 12) }; pop() }
        scoop = take { pad(0.21f, rgb(0x6E9A48)) }; lily = take { pad(0.36f, rgb(0x5F9150)); lotus(0.14f, 0.02f, -0.12f, 0.13f, rgb(0xF2D8E4)) }
        lilies = take { for ((i, q) in listOf(floatArrayOf(2.35f, -2.15f, 0.30f), floatArrayOf(1.90f, -2.75f, 0.25f), floatArrayOf(-1.72f, -2.05f, 0.30f), floatArrayOf(-1.35f, -2.75f, 0.22f), floatArrayOf(0.85f, -3.35f, 0.28f), floatArrayOf(-2.45f, -1.75f, 0.22f), floatArrayOf(-0.55f, -3.9f, 0.26f), floatArrayOf(2.85f, -3.2f, 0.28f)).withIndex()) { push(); translate(q[0], LEVEL + 0.004f, q[1]); rotate(i * 77f, 0f, 1f, 0f); pad(q[2], if (i % 2 == 0) rgb(0x5F9150) else rgb(0x7A9A48)); if (i % 3 == 1) lotus(0f, 0.015f, 0f, 0.11f, rgb(0xF2D8E4)); pop() } }
        basket = take { wicker(0.23f, false) }; basketLid = take { wicker(0.23f, true) }
        // ---- les roseaux : de longues feuilles, des quenouilles brunes ; devant à gauche, puis au fond
        fun MB.cane(x: Float, y: Float, z: Float, h: Float, k: Int) { wild(LEAF, 0.12f) { paint(rgb(0x8FA558), 0.85f + 0.2f * SN.hash(k, 1, 8)); rope(floatArrayOf(x, y, z, x + 0.02f * sin(k * 2f), y + h * 0.6f, z, x + 0.05f * sin(k * 2f), y + h, z), 0.010f, 0.006f, 6, 3); for (i in 0..2) { push(); translate(x, y + 0.02f, z); rotate(k * 61f + i * 120f, 0f, 1f, 0f); rotate(7f + 9f * SN.hash(k, i, 8), 1f, 0f, 0f); paintMix(rgb(0x5E8040), rgb(0xA8B85A), SN.hash(k, i + 4, 8)); leaflet(h * (0.7f + 0.3f * SN.hash(k, i + 7, 8)), 0.019f, 0.3f, 0.35f); pop() } }; if (k % 2 == 0) wild(CLOTH, 0f) { paint(rgb(0x7A4A30)); rope(floatArrayOf(x + 0.05f * sin(k * 2f), y + h - 0.02f, z, x + 0.052f * sin(k * 2f), y + h + 0.13f, z), 0.024f, 0.022f, 10, 2) } }
        reeds = take { for (i in 0 until 34) { val a = i * 2.4f; val r = 0.055f * sqrt(i.toFloat()); cane(sin(a) * r * 1.25f, -0.04f, cos(a) * r * 0.75f, 0.78f + 0.42f * SN.hash(i, 1, 9), i) } }
        back = take { for (i in 0 until 44) { val q = if (i < 16) floatArrayOf(2.75f + 0.6f * SN.hash(i, 1, 1), -4.15f - 0.4f * SN.hash(i, 2, 1)) else if (i < 30) floatArrayOf(-0.9f + 1.1f * SN.hash(i, 1, 1), -5.15f - 0.2f * SN.hash(i, 2, 1)) else floatArrayOf(-3.2f + 0.6f * SN.hash(i, 1, 1), -4.0f - 0.4f * SN.hash(i, 2, 1)); cane(q[0], -0.22f, q[1], 0.85f + 0.55f * SN.hash(i, 3, 1), i) } }
        // ---- une lanterne au bout du ponton ; la lune, la nuit
        lamp = take { wild(BARK, 0.03f) { paint(rgb(0x8A6A58)); rope(floatArrayOf(0f, 0f, 0f, 0f, 0.70f, 0f, 0.03f, 0.86f, 0f, 0.15f, 0.86f, 0f), 0.022f, 0.014f, 9, 5) }; wild(SMOOTH, 0.05f, if (night) 0.9f else 0.2f) { pebble(0.15f, 0.72f, 0f, 0.062f, 0.080f, 0.062f, 16, 22, 2.6f) { _, y, _ -> paintMix(rgb(0xE08A3A), rgb(0xFFD080), 1f - abs(y) * 0.8f) } }; wild(SMOOTH, 0.3f) { paint(rgb(0x4A4440)); for (y in floatArrayOf(0.635f, 0.795f)) drum(0.15f, y - 0.008f, 0f, 0.050f, 0.016f, 0.005f, 20); rope(floatArrayOf(0.15f, 0.80f, 0f, 0.15f, 0.86f, 0f), 0.005f, 0.005f, 5, 1) } }
        moon = take { wild(SMOOTH, 0f, 0.9f) { pebble(0f, 0f, 0f, 0.42f, 0.42f, 0.05f, 16, 40) { x, y, _ -> val c = SN.fbm(x * 2.2f + 5f, y * 2.2f + 5f, 3, 4); paint(rgb(0xF2ECD0), 0.86f + 0.2f * c) } } }
        all = land.all + listOf(shore, water, rocks, jetty, hatch, boat, sail, posts, net, pail, scoop, lily, lilies, basket, basketLid, reeds, back, lamp, moon) + tufts
    }

    override fun spot(s: Spot): FloatArray = when (s) { Spot.BOAT -> floatArrayOf(BX, 0.16f, BZ, 0.46f); Spot.JETTY -> floatArrayOf(DX + 0.10f, 0.0f, DZ1 - 0.17f, 0.36f); Spot.NET -> floatArrayOf(NX, 0.32f, NZ + 0.1f, 0.42f); Spot.PAIL -> floatArrayOf(PX, 0.16f, PZ, 0.28f); Spot.LILY -> floatArrayOf(LX, LEVEL + 0.04f, LZ, 0.36f); Spot.BASKET -> floatArrayOf(KX, 0.18f, KZ, 0.30f); Spot.REEDS -> floatArrayOf(RX, 0.55f, RZ, 0.46f); else -> floatArrayOf(0f, 0.5f, 0f, 0.3f) }
    override fun mouth(s: Spot): FloatArray = when (s) { Spot.BOAT -> floatArrayOf(BX - 0.05f, 0.30f, BZ + 0.10f); Spot.JETTY -> floatArrayOf(DX + 0.10f, 0.05f, DZ1 - 0.10f); Spot.NET -> floatArrayOf(NX - 0.08f, 0.12f, NZ + 0.28f); Spot.PAIL -> floatArrayOf(PX, 0.32f, PZ + 0.04f); Spot.LILY -> floatArrayOf(LX - 0.02f, 0.05f, LZ + 0.12f); Spot.BASKET -> floatArrayOf(KX, 0.29f, KZ + 0.04f); Spot.REEDS -> floatArrayOf(RX + 0.34f, 0.16f, RZ + 0.44f); else -> floatArrayOf(0f, 0.5f, 0f) }

    override fun light(l: ToyLight, away: Float, lit: Float, t: Float) { if (!night) { ForestLight.golden(l, away); l.fogStart = away + 3f; l.rim[0] = 2.2f; l.rim[1] = 1.5f; l.rim[2] = 0.9f; return }
        ForestLight.dusk(l, away); l.set(l.keyDir, 0.34f, 0.66f, 0.52f); l.set(l.keyCol, 0.74f, 0.94f, 1.40f); l.set(l.sky, 0.19f, 0.26f, 0.46f); l.set(l.ground, 0.10f, 0.12f, 0.18f); l.set(l.rim, 1.4f, 1.8f, 3.0f); l.set(l.fog, 0.045f, 0.070f, 0.120f); l.fogK = 0.20f; l.fogStart = away + 2f; l.expo = 0.82f
        val c = ForestLight.LANTERN; val f = 0.94f + 0.06f * sin(t * 7f) * sin(t * 3.1f); l.spot(0, DX + DW + 0.3f, 1.5f, 0.55f, DX + 0.3f, 0f, 0.3f, 1.35f, c[0] * f * 0.62f, c[1] * f * 0.62f, c[2] * f * 0.62f) }
    override fun draw(g: ToyScene, t: Float, open: FloatArray, lit: Float, wide: Boolean) {
        val id = ToyScene.IDENT; fun o(s: Spot) = open[s.ordinal].coerceIn(0f, 1.15f)
        g.put(shore, id, 0f, false, false).kind = 6f; g.put(water, id, 0f, false, false).also { it.kind = 1f; it.gloss = t; it.tint[0] = if (night) 0f else 1f }
        g.put(rocks, id, 0f, false, true).closed = true; for ((i, q) in tufts.withIndex()) { val it = g.put(q, id, 0f, false, true); it.twoSided = true; it.wave[0] = 0.016f; it.wave[1] = 2.3f; it.wave[2] = t * 1.6f + i; it.wave[3] = 1f }
        g.put(jetty, id, 0f, true, true); g.put(hatch, set { mv(DX, -0.018f, DZ1 - 0.145f + 0.07f); mv(0f, 0f, -0.21f); turn(-62f * o(Spot.JETTY), 1f, 0f, 0f); mv(0f, 0f, 0.21f) }, 0f, true, true)
        val bob = 0.012f * sin(t * 1.3f); val rock = 2.2f * sin(t * 1.1f + 0.5f); val b0 = { mv(BX, LEVEL - 0.055f + bob, BZ); turn(-52f, 0f, 1f, 0f); turn(rock, 0f, 0f, 1f) }; g.put(boat, set { b0() }, 0f, true, true).twoSided = true; g.put(sail, set { val k = o(Spot.BOAT); b0(); mv(-0.30f, 0.33f, 0f); turn(62f * k, 0f, 0f, 1f); scl(1f - 0.25f * k, 1f, 1f); mv(0.30f, -0.33f, 0f) }, 0f, true, true).twoSided = true
        val n0 = { mv(NX, 0f, NZ); turn(-20f, 0f, 1f, 0f) }; g.put(posts, set { n0() }, 0f, true, true); g.put(net, set { n0(); mv(0f, 0.665f, 0.01f); turn(-70f * o(Spot.NET), 1f, 0f, 0f) }, 0f, true, true).twoSided = true
        g.put(pail, set { mv(PX, 0f, PZ) }, 0f, true, true).twoSided = true; g.put(scoop, set { val k = o(Spot.PAIL); mv(PX + 0.24f * k, 0.272f + 0.10f * k, PZ - 0.05f * k); turn(-64f * k, 0f, 0f, 1f) }, 0f, true, true).twoSided = true
        g.put(lily, set { val k = o(Spot.LILY); mv(LX, LEVEL + 0.004f + 0.4f * bob, LZ - 0.30f); turn(-58f * k, 1f, 0f, 0f); mv(0f, 0f, 0.30f); turn(200f, 0f, 1f, 0f) }, 0f, true, true).twoSided = true; g.put(lilies, set { mv(0f, 0.3f * bob, 0f) }, 0f, false, true).twoSided = true
        g.put(basket, set { mv(KX, 0f, KZ) }, 0f, true, true); g.put(basketLid, set { mv(KX, 0.312f, KZ - 0.23f); turn(-78f * o(Spot.BASKET), 1f, 0f, 0f) }, 0f, true, true)
        val sway = 1.6f * sin(t * 0.9f); val k = o(Spot.REEDS); g.put(reeds, set { mv(RX, 0f, RZ); turn(sway - 24f * k, 0f, 0f, -1f); if (k > 0f) turn(3f * sin(t * 14f) * max(0f, 1f - k), 0f, 0f, 1f) }, 0f, true, true).twoSided = true; g.put(back, set { turn(0.4f * sway, 0f, 0f, 1f) }, 0f, false, true).twoSided = true
        g.put(lamp, set { mv(DX + DW + 0.18f, 0f, 0.34f) }, 0f, true, true).twoSided = true; if (night) g.put(moon, set { mv(0.55f, 2.75f, -7.5f) }, 0f, false, true).kind = 7f
        land.woods(g, wide, night)
    }
    /** De jour des grains de soleil ; la nuit, une brume basse sur l'eau et quelques lucioles. */
    override fun air(g: SleuthScene, dt: Float, lit: Float) { if (!night) { super.air(g, dt, lit); return }
        if (g.rf(0f, 1f) < dt * 2.6f) g.part(com.goodbrainrot.app.ui.forest.ForestScene.PUFF, g.rf(-2.4f, 2.4f), LEVEL + 0.10f, g.rf(-2.9f, -0.5f), g.rf(0.22f, 0.36f), g.rf(-0.08f, 0.08f), 0.015f, 0f, 5f, 0f, 0f, 0.42f, 0.52f, 0.68f).also { it.grow = 0.2f; it.floor = false }
        if (g.rf(0f, 1f) < dt * 1.8f) g.glow(g.rf(-2.2f, 2.2f), g.rf(0.2f, 1.4f), g.rf(-2.4f, 0.4f), g.rf(0.014f, 0.026f), 0.85f, 1f, 0.45f, g.rf(-0.12f, 0.12f), g.rf(0.02f, 0.14f), 0f, 4f) }

    private companion object { const val LEVEL = -0.20f; const val DX = -0.42f; const val DW = 0.60f; const val DZ0 = -1.55f; const val DZ1 = 0.28f; const val BX = 1.32f; const val BZ = -0.92f; const val NX = 1.66f; const val NZ = 0.42f; const val PX = 0.66f; const val PZ = 0.34f; const val LX = 0.66f; const val LZ = -0.62f; const val KX = -0.92f; const val KZ = 0.62f; const val RX = -1.86f; const val RZ = -0.55f }
}
