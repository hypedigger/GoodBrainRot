package com.goodbrainrot.app.ui.forest

import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.garden.SN
import com.goodbrainrot.app.ui.garden.sstep
import com.goodbrainrot.app.ui.toy.ToyScene
import com.goodbrainrot.app.ui.toy.paint
import com.goodbrainrot.app.ui.toy.paintMix
import com.goodbrainrot.app.ui.toy.pebble
import com.goodbrainrot.app.ui.toy.rgb
import com.goodbrainrot.app.ui.toy.turned
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val TAU = 6.2831853f

/** La clairière : un rond de terre battue bordé de pierres plates, la mousse, les fougères, et les grands troncs autour. */
internal class Clearing(private val b: MB) {
    private fun take(block: MB.() -> Unit): SMesh { b.clear(); b.block(); return b.build() }
    private val ground: SMesh; private val stones: SMesh; private val bed: SMesh; private val grass = ArrayList<SMesh>(); private val ferns = ArrayList<SMesh>(); private val flank = ArrayList<SMesh>(); private val trunks = ArrayList<SMesh>(); private val bits: SMesh
    val all: List<SMesh> get() = listOf(ground, stones, bed, bits) + grass + ferns + flank + trunks
    private val rnd = Random(12)

    /** Hauteur du sol ; 0 dans le rond. */
    fun height(x: Float, z: Float): Float { val r = sqrt(x * x + z * z); val k = sstep(2.55f, 5.5f, r); val bumps = (SN.fbm(x * 0.55f + 40f, z * 0.55f + 40f, 3, 5) - 0.42f) * 0.75f; return k * bumps + 0.020f * max(0f, -z - 3.4f) * k - 0.02f * sstep(2.0f, 2.5f, r) + 0.03f * (SN.vn(x * 2.7f + 50f, z * 2.7f + 50f, 8) - 0.5f) * sstep(2.3f, 3f, r) }

    private fun MB.slab(x: Float, y: Float, z: Float, w: Float, h: Float, d: Float, turn: Float, seed: Int, c: FloatArray, lat: Int = 9, lon: Int = 17) {
        push(); translate(x, y, z); rotate(turn, 0f, 1f, 0f); rotate(rnd.nextInt(9) - 4f, 1f, 0f, 0f); val q = nv
        wild(STONE, 0.10f) { pebble(0f, 0f, 0f, w, h, d, lat, lon, 3.6f) { _, dy, _ -> paint(c, 0.92f + 0.12f * SN.hash(seed, 1, 1), 0.45f + 0.55f * sstep(-0.5f, 0.6f, dy)) } }
        for (i in q until nv) { val o = i * 12; val nn = SN.fbm3(v[o] * 3.1f + seed, v[o + 1] * 3.1f + 7f, v[o + 2] * 3.1f + 3f, 3, seed) - 0.5f; for (e in 0..2) v[o + e] += v[o + 3 + e] * nn * 0.16f * minOf(w, d) * (if (e == 1) 0.35f else 1f) }
        pop()
    }
    private val lf = rgb(0x6E9236); private val df = rgb(0x2C5030)
    private fun MB.fern(x: Float, z: Float, s: Float, fronds: Int, pairs: Int, teeth: Int, seed: Int) { val y = height(x, z)
        for (i in 0 until fronds) { push(); translate(x, y - 0.03f, z); rotate(i * 360f / fronds + 30f * SN.hash(i, seed, 2), 0f, 1f, 0f); rotate(-(24f + 30f * SN.hash(i, seed, 3)), 1f, 0f, 0f); val k = s * (0.75f + 0.45f * SN.hash(i, seed, 4)); val sh = 0.72f + 0.38f * SN.hash(i, seed, 5); fun q(c: FloatArray) = FloatArray(3) { c[it] * sh }
            frond(k, k * 0.27f, pairs, teeth, 0.42f, 0.10f * (SN.hash(i, seed, 6) - 0.5f), q(lf), q(df), 0.14f, 0.008f * s, seed + i); pop() } }
    /** Vieux tronc : base évasée, écorce sillonnée. */
    private fun trunk(x: Float, z: Float, r: Float, tilt: Float, h: Float, seed: Int) { trunks.add(take {
        val n = 26; val ys = FloatArray(n) { val t = it / (n - 1f); h * t * t }; val rs = FloatArray(n) { val y = ys[it]; r * (1f + 1.15f * exp(-y / (r * 0.75f)) - 0.020f * y).coerceAtLeast(0.4f) }
        translate(x, height(x, z) - 0.12f, z); rotate(tilt, 0f, 0f, 1f)
        wild(BARK, 0.02f) { lathe(ys, rs, 44, disp = { u, w -> 1f + exp(-w * 9f) * 0.30f * (SN.vn(u * 7f, 1f, seed, 7) - 0.5f) * 2f + 0.07f * (SN.fbm(u * 9f, w * 7f, 3, seed + 3, 9, 0) - 0.5f) * 2f + 0.028f * sin(u * TAU * 23f + 6f * SN.vn(u * 5f, w * 9f, seed, 5)) }, color = { _, _ -> paint(rgb(0xB9846A)) }) } }) }

    init {
        ground = take { val rr = floatArrayOf(0f, .4f, .8f, 1.2f, 1.6f, 1.9f, 2.1f, 2.25f, 2.4f, 2.55f, 2.7f, 2.9f, 3.1f, 3.4f, 3.7f, 4.1f, 4.6f, 5.2f, 6f, 7f, 8.2f, 9.6f, 11f, 30f); val n = 96; val p = FloatArray(rr.size * (n + 1) * 3); val ref = FloatArray(p.size) { if (it % 3 == 1) 1f else 0f }; val cl = FloatArray(rr.size * (n + 1) * 4)
            for (i in rr.indices) for (j in 0..n) { val a = (j % n) * TAU / n; val k = i * (n + 1) + j; val far = if (rr[i] > 11f) 11f + (rr[i] - 11f) * max(0f, cos(a)) else rr[i]      // la dernière couronne ne va que vers nous : la caméra des pouvoirs recule loin
                val x = sin(a) * far; val z = cos(a) * far; p[k * 3] = x; p[k * 3 + 1] = height(x, z); p[k * 3 + 2] = z
                val e = (1f - 0.62f * sstep(2.05f, 2.55f, rr[i]) - 0.38f * sstep(2.6f, 3.4f, rr[i])).coerceIn(0f, 1f); cl[k * 4] = e; cl[k * 4 + 1] = 0f; cl[k * 4 + 3] = 1f - 0.35f * sstep(0.12f, 0f, abs(rr[i] - 2.62f)) }
            grid(rr.size, n + 1, p, FloatArray(rr.size * (n + 1) * 2), ref, cl, true) }
        val slate = rgb(0x6F7C88); val warm = rgb(0x8A7F70)
        stones = take {
            var a = 0.05f; var i = 0; while (a < TAU - 0.10f) { val w = 0.20f + 0.17f * rnd.nextFloat(); val half = w / 2.62f; a += half; val r = 2.60f + 0.07f * (rnd.nextFloat() - 0.5f); slab(sin(a) * r, 0.015f, cos(a) * r, w, 0.055f + 0.03f * rnd.nextFloat(), 0.17f + 0.06f * rnd.nextFloat(), a * 57.3f + rnd.nextInt(9) - 4f, i++, if (rnd.nextInt(4) == 0) warm else slate); a += half + 0.018f + 0.02f * rnd.nextFloat() }
            // des dalles isolées, puis de gros rochers ronds au fond et sur les côtés
            for ((x, z, w) in listOf(Triple(-3.2f, 1.2f, 0.36f), Triple(3.3f, 0.9f, 0.34f))) slab(x, height(x, z) + 0.01f, z, w, 0.07f, w * 0.62f, rnd.nextInt(60) - 30f, i++, slate)
            for ((x, z, w) in listOf(Triple(-1.95f, -2.75f, 0.30f), Triple(2.05f, -2.85f, 0.27f), Triple(-2.35f, -2.45f, 0.20f), Triple(2.55f, -2.35f, 0.18f), Triple(-3.5f, -1.4f, 0.34f), Triple(3.6f, -1.7f, 0.40f), Triple(1.72f, 2.62f, 0.19f), Triple(-4.6f, 0.6f, 0.5f), Triple(4.7f, 0.4f, 0.45f), Triple(-1.2f, -4.6f, 0.30f), Triple(1.5f, -4.9f, 0.36f))) slab(x, height(x, z) + w * 0.35f, z, w, w * 0.78f, w * 0.86f, rnd.nextInt(180).toFloat(), i++, if (rnd.nextInt(3) == 0) warm else slate, 14, 24) }
        // le lit de mousse où l'on atterrit
        bed = take { wild(MOSS, 0f) { for (i in 0 until 15) { val x = (i - 7) * 0.24f + 0.10f * (rnd.nextFloat() - 0.5f); val z = -3.22f - 0.34f * (i % 3) + 0.1f * rnd.nextFloat() - 0.05f * abs(x); val s = 0.24f + 0.10f * rnd.nextFloat(); val q = 0.85f + 0.25f * rnd.nextFloat(); pebble(x, 0.02f, z, s * 1.2f, s * 0.62f, s * 0.9f, 12, 18, 2.2f) { _, y, _ -> paint(rgb(0x6A7F30), q, 0.45f + 0.55f * sstep(-0.3f, 0.7f, y)) } } } }
        // herbes : des brins courbes, par touffes, serrés au bord des pierres
        for (g in 0..2) grass.add(take { val lite = rgb(0x93AC3E); val deep = rgb(0x3F5A20); var made = 0
            while (made < 200) { val a = rnd.nextFloat() * TAU; val near = rnd.nextFloat(); val r = if (near < 0.55f) 2.78f + 0.5f * rnd.nextFloat() else if (near < 0.62f) 2.42f + 0.10f * rnd.nextFloat() else 3.2f + 5f * rnd.nextFloat().pow(1.5f); val x = sin(a) * r; val z = cos(a) * r; if (abs(x) < 1.7f && z < -2.8f && z > -4.1f) continue; made++
                val y = height(x, z); val n = 6 + rnd.nextInt(7); val hh = (if (r < 2.7f) 0.10f else 0.16f + 0.17f * rnd.nextFloat()); val tone = rnd.nextFloat()
                wild(LEAF, 0.15f) { for (q in 0 until n) { val an = rnd.nextFloat() * TAU; val sp = 0.07f * sqrt(rnd.nextFloat()); val bx = x + cos(an) * sp; val bz = z + sin(an) * sp; val l = hh * (0.6f + 0.6f * rnd.nextFloat()); val lean = 0.25f + 0.55f * rnd.nextFloat(); val dx = cos(an) * lean * l; val dz = sin(an) * lean * l; val w = 0.0065f + 0.004f * rnd.nextFloat(); val px = -sin(an) * w; val pz = cos(an) * w; val m = nv
                    for (s in 0..2) { val t = s / 2f; val ww = 1f - t * t; paintMix(deep, lite, (t * 0.8f + tone * 0.35f).coerceIn(0f, 1f)); val k = 0.55f + 0.45f * t; cr *= k; cg *= k; cb *= k; ca = t * t; for (e in intArrayOf(-1, 1)) vtx(bx + dx * t * t + px * ww * e, y + l * t * (1f - 0.18f * t * lean) - 0.01f, bz + dz * t * t + pz * ww * e, px * e * 30f - dx * 0.4f, 0.9f, pz * e * 30f - dz * 0.4f + 0.5f, 0f, 0f) }
                    for (s in 0..1) { val o = m + s * 2; tri(o, o + 1, o + 3); tri(o, o + 3, o + 2) } } } } })
        ferns.add(take { fern(-1.85f, -3.35f, 0.95f, 7, 14, 2, 3); fern(1.95f, -3.45f, 1.05f, 7, 14, 2, 5) })
        flank.add(take { fern(-2.75f, -1.9f, 0.85f, 7, 14, 2, 7); fern(2.95f, -2.1f, 0.95f, 7, 14, 2, 9); fern(-3.3f, 0.2f, 0.8f, 7, 13, 2, 11); fern(3.5f, -0.2f, 0.85f, 7, 13, 2, 13) })
        val far = listOf(Triple(-0.9f, -5.2f, 1.1f), Triple(0.7f, -5.6f, 1.2f), Triple(-2.9f, -4.9f, 1.3f), Triple(3.2f, -5.0f, 1.3f), Triple(-4.4f, -3.2f, 1.2f), Triple(4.6f, -3.4f, 1.2f), Triple(-1.9f, -6.8f, 1.5f), Triple(2.0f, -7.2f, 1.5f), Triple(0.1f, -7.6f, 1.4f), Triple(-4.9f, -5.9f, 1.5f), Triple(5.1f, -6.2f, 1.5f), Triple(-6.2f, -2.4f, 1.3f), Triple(6.4f, -2.2f, 1.3f), Triple(-5.4f, 0.4f, 1.1f), Triple(5.6f, 0.2f, 1.1f), Triple(-7.4f, -5.0f, 1.6f), Triple(7.6f, -5.0f, 1.6f)).withIndex()
        // au fond, quelques feuilles larges suffisent ; celles des côtés ne se voient qu'en largeur
        for (side in 0..1) (if (side == 0) ferns else flank).add(take { for ((i, q) in far) if ((abs(q.first) > 3.6f) == (side == 1)) fern(q.first, q.second, q.third, 6, if (q.second < -5.5f) 7 else 9, 1, 20 + i) })
        trunk(-2.55f, -5.3f, 0.52f, 3f, 11f, 4); trunk(2.75f, -4.9f, 0.50f, -3f, 11f, 6); trunk(-5.6f, -4.6f, 0.72f, 2f, 11f, 9); trunk(5.9f, -4.4f, 0.70f, -2f, 11f, 13); trunk(-8.6f, -3.0f, 0.8f, 1f, 11f, 15); trunk(8.9f, -2.8f, 0.8f, -1f, 11f, 19)
        // la branche de la chouette, sur le tronc de droite
        trunks.add(take { wild(BARK, 0.02f) { paint(rgb(0xB9846A)); rope(floatArrayOf(2.75f, 2.10f, -4.75f, 2.35f, 2.34f, -4.62f, 1.95f, 2.40f, -4.55f, 1.55f, 2.52f, -4.50f, 1.22f, 2.50f, -4.45f), 0.115f, 0.040f, 14, 5); rope(floatArrayOf(1.60f, 2.50f, -4.50f, 1.42f, 2.68f, -4.42f, 1.34f, 2.90f, -4.40f), 0.036f, 0.014f, 8, 4) }
            wild(LEAF, 0.15f) { for (i in 0 until 9) { val t = i / 8f; push(); translate(1.55f - 0.34f * t, 2.53f + 0.10f * SN.hash(i, 3, 3), -4.45f); rotate(i * 137f, 0f, 1f, 0f); rotate(70f + 50f * SN.hash(i, 1, 3), 1f, 0f, 0f); paint(rgb(if (i % 2 == 0) 0xD08F30 else 0xB6602C)); leaf(0.20f, 0.075f, 0.3f, 0.35f); pop() } } })
        // champignons, feuilles mortes, petites fleurs
        bits = take { val caps = listOf(rgb(0xD9773A), rgb(0xC9553A), rgb(0xE0A24E)); for ((i, q) in listOf(floatArrayOf(-1.05f, -2.86f, .16f), floatArrayOf(-0.93f, -2.92f, .11f), floatArrayOf(1.25f, -2.80f, .15f), floatArrayOf(1.36f, -2.88f, .10f), floatArrayOf(2.80f, 0.62f, .17f), floatArrayOf(2.90f, 0.48f, .12f), floatArrayOf(-2.86f, 0.95f, .16f), floatArrayOf(-2.98f, 0.80f, .11f), floatArrayOf(-1.32f, 2.93f, .15f), floatArrayOf(-1.42f, 2.86f, .10f), floatArrayOf(2.15f, -3.0f, .13f)).withIndex()) { push(); translate(q[0], height(q[0], q[1]) - 0.01f, q[1]); rotate(8f * SN.hash(i, 1, 1), 0f, 0f, 1f); shroom(q[2], q[2] * 0.52f, caps[i % 3], i % 4 == 0, 14); pop() }
            val fall = listOf(rgb(0xC98A3A), rgb(0xB5572E), rgb(0xD9B04A), rgb(0x8A5A34)); for (i in 0 until 90) { val a = rnd.nextFloat() * TAU; val r = if (i < 26) 2.35f * sqrt(rnd.nextFloat()).coerceAtLeast(0.55f) else 2.75f + 3f * rnd.nextFloat(); val x = sin(a) * r; val z = cos(a) * r; push(); translate(x, height(x, z) + 0.012f, z); rotate(rnd.nextInt(360).toFloat(), 0f, 1f, 0f); rotate(72f + rnd.nextInt(26), 1f, 0f, 0f); wild(LEAF, 0.1f) { paint(fall[rnd.nextInt(4)], 0.75f + 0.3f * rnd.nextFloat()); leaflet(0.075f + 0.05f * rnd.nextFloat(), 0.022f + 0.012f * rnd.nextFloat(), 0.35f, 0.25f) }; pop() }
            wild(SMOOTH, 0.05f) { for (i in 0 until 34) { val a = rnd.nextFloat() * TAU; val r = 2.85f + 2.2f * rnd.nextFloat(); val x = sin(a) * r; val z = cos(a) * r; if (abs(x) < 1.8f && z < -2.8f) continue; val y = height(x, z) + 0.09f + 0.08f * rnd.nextFloat(); val c = listOf(rgb(0xF4F0E2), rgb(0xE9C64A), rgb(0xC9A6E0))[i % 3]; push(); translate(x, y, z); rotate(rnd.nextInt(360).toFloat(), 0f, 1f, 0f); rotate(30f, 1f, 0f, 0f); for (k in 0 until 5) { push(); rotate(k * 72f, 0f, 1f, 0f); translate(0f, 0f, 0.019f); paint(c); pebble(0f, 0f, 0f, 0.011f, 0.004f, 0.017f, 3, 5); pop() }; paint(rgb(0xE8A92E)); pebble(0f, 0.004f, 0f, 0.008f, 0.006f, 0.008f, 4, 6); pop() } } }
    }

    /** Pose le décor dans l'image, du plus proche au plus lointain. */
    /** Le jardin aux lanternes : fabriquées à la première visite. */
    @Volatile private var lamp: SMesh? = null
    @Volatile private var arch: SMesh? = null
    /** La vieille porte du jardin : piliers de blocs, arc de pierres taillées, deux marches, et le lierre qui a tout repris. */
    private fun gate(m: MB): SMesh { val c = rgb(0x8C8088); val r = Random(5); val zz = -4.75f; val sp = 1.18f; val foot = 1.42f; var s = 40
        fun block(x: Float, y: Float, w: Float, h: Float, d: Float, tilt: Float) { m.push(); m.translate(x, y, zz); m.rotate(tilt, 0f, 0f, 1f); val q = m.nv; val tone = 0.80f + 0.30f * r.nextFloat(); s++
            m.wild(STONE, 0.06f) { m.pebble(0f, 0f, 0f, w, h, d, 8, 20, 6f) { _, dy, _ -> m.paint(c, tone, 0.50f + 0.50f * sstep(-1f, 0.3f, dy)) } }
            for (i in q until m.nv) { val o = i * 12; val nn = SN.fbm3(m.v[o] * 2.9f + s, m.v[o + 1] * 2.9f + 7f, m.v[o + 2] * 2.9f + 3f, 3, s) - 0.5f; for (e in 0..2) m.v[o + e] += m.v[o + 3 + e] * nn * 0.09f * w }; m.pop() }
        for (sd in intArrayOf(-1, 1)) { block(sd * (foot + 0.34f), 0.10f, 0.50f, 0.16f, 0.44f, 0f); var y = 0.26f; var i = 0; while (y < sp) { val h = 0.150f + 0.03f * r.nextFloat(); if (i % 2 == 0) block(sd * (foot + 0.32f), y + h, 0.385f, h, 0.33f, r.nextFloat() * 2f - 1f) else { block(sd * (foot + 0.13f), y + h, 0.185f, h, 0.33f, r.nextFloat() * 2f - 1f); block(sd * (foot + 0.51f), y + h, 0.190f, h, 0.32f, r.nextFloat() * 2f - 1f) }; y += 2f * h; i++ }
            block(sd * (foot + 0.32f), y + 0.075f, 0.45f, 0.085f, 0.39f, 0f) }
        val n = 13; val top = sp + 0.28f; for (i in 0 until n) { val a = (i + 0.5f) / n * 3.14159f; val rr = foot + 0.26f; block(cos(a) * rr, top + sin(a) * rr, 0.290f + (if (i == n / 2) 0.07f else 0f), 1.10f * rr * 3.14159f / n / 2f, 0.34f, a * 57.3f) }
        for (i in 0..1) for (k in -2..2) block(k * 0.62f + 0.05f * i, 0.05f + 0.13f * i, 0.30f, 0.075f, 0.62f - 0.24f * i, r.nextFloat() * 2f - 1f)
        // le lierre : des feuilles qui courent sur l'arc et pendent le long des piliers
        val lite = rgb(0x5C7F38); val deep = rgb(0x26402A)
        m.wild(LEAF, 0.18f) { for (i in 0 until 420) { val u = r.nextFloat(); val side = if (r.nextFloat() < 0.62f) -1f else 1f; val x: Float; val y: Float
                if (u < 0.62f) { val a = 1.5708f - side * 1.5708f * (r.nextFloat() * 1.12f - 0.12f); val rr = foot + 0.14f + 0.46f * r.nextFloat(); x = cos(a) * rr; y = top + sin(a) * rr } else { x = side * (foot + 0.08f + 0.50f * r.nextFloat()); y = top - 1.5f * r.nextFloat().pow(1.6f) + 0.1f }
                m.push(); m.translate(x, y, zz + 0.30f + 0.09f * r.nextFloat()); m.rotate(150f + 60f * r.nextFloat(), 0f, 0f, 1f); m.rotate(-(18f + 40f * r.nextFloat()), 1f, 0f, 0f); m.paintMix(deep, lite, r.nextFloat()); val l = 0.10f + 0.07f * r.nextFloat(); m.leaflet(l, l * 0.46f, 0.3f, 0.35f); m.pop() } }
        return m.build() }
    fun lanterns() { if (lamp != null) return; arch = gate(MB()); val m = MB(); m.lantern(); lamp = m.build() }
    private val hang = listOf(floatArrayOf(-1.42f, 2.62f, -2.2f, 1f), floatArrayOf(1.62f, 2.80f, -2.6f, 1.05f), floatArrayOf(-2.45f, 2.15f, -3.9f, 0.9f), floatArrayOf(2.75f, 2.05f, -4.2f, 0.9f), floatArrayOf(-3.9f, 2.7f, -3.2f, 1f), floatArrayOf(4.1f, 2.6f, -3.0f, 1f)); private val lm = FloatArray(16)

    /** Seulement les bois : les fougères du fond et les troncs, autour d'un autre sol. */
    fun woods(g: ToyScene, wide: Boolean, dusk: Boolean) { val id = ToyScene.IDENT
        g.put(ferns[1], id, 0f, false, true).kind = 5f; if (wide) g.put(flank[1], id, 0f, false, true).kind = 5f
        for ((i, q) in trunks.withIndex()) if (wide || i !in 2..5) { val it = g.put(q, id, 0f, false, true); it.closed = true; it.kind = 5f; if (dusk) { it.tint[0] = 0.60f; it.tint[1] = 0.70f; it.tint[2] = 0.92f } } }
    /** [snow] : la même clairière sous la neige, sans herbe ni fougère ; [lamps] : les lanternes du jardin (0 éteintes, 1 allumées). */
    fun draw(g: ToyScene, t: Float, dusk: Boolean, wide: Boolean, snow: Boolean = false, lamps: Float = 1f) {
        val id = ToyScene.IDENT
        if (snow) { for ((i, q) in trunks.withIndex()) if (i < trunks.size - 1 && (wide || i !in 2..5)) { val it = g.put(q, id, 0f, false, false); it.closed = true; it.kind = 5f; it.tint[0] = 0.80f; it.tint[1] = 0.88f; it.tint[2] = 1.0f }; g.put(ground, id, 0f, false, false).kind = 6.4f; return }
        g.put(stones, id, 0f, true, false).closed = true; g.put(bits, id, 0f, false, false).twoSided = true; g.put(bed, id, 0f, false, false).closed = true
        for ((i, q) in grass.withIndex()) { val it = g.put(q, id, 0f, false, false); it.wave[0] = 0.022f; it.wave[1] = 2.3f; it.wave[2] = t * 1.6f + i * 2f; it.wave[3] = 1f; if (dusk) { it.tint[0] = 0.62f; it.tint[1] = 0.78f; it.tint[2] = 0.95f } }
        // genre 5 : au loin, hors de portée des ombres et du contact des animaux
        for (q in ferns) g.put(q, id, 0f, false, false).kind = 5f; if (wide) for (q in flank) g.put(q, id, 0f, false, false).kind = 5f; if (!dusk) for ((i, q) in trunks.withIndex()) if (wide || i !in 2..5) { val it = g.put(q, id, 0f, false, false); it.closed = true; it.kind = 5f }      // debout, les troncs des côtés sont hors de l'image
        val l = lamp; if (dusk && l != null) for ((i, q) in hang.withIndex()) { android.opengl.Matrix.setIdentityM(lm, 0); android.opengl.Matrix.translateM(lm, 0, q[0], q[1] + 4f, q[2]); android.opengl.Matrix.rotateM(lm, 0, 1.3f * sin(t * 0.9f + i * 1.7f), 0f, 0f, 1f); android.opengl.Matrix.translateM(lm, 0, 0f, -4f, 0f); android.opengl.Matrix.scaleM(lm, 0, q[3], q[3], q[3]); val it = g.put(l, lm, 0f, false, false); it.kind = 5f; if (lamps < 1f) { it.glow = -0.58f * (1f - lamps); for (e in 0..2) it.tint[e] = 0.45f + 0.55f * lamps } }
        val w = arch; if (dusk && w != null) { val it = g.put(w, id, 0f, false, false); it.twoSided = true; it.kind = 5f }
        g.put(ground, id, 0f, false, false).kind = if (dusk) 6.2f else 6f
    }
}

/** Une lanterne de papier plissé, son pompon et sa corde, longue de [cord] ; son milieu est à l'origine. */
internal fun MB.lantern(paper: FloatArray = rgb(0xF08A34), deep: FloatArray = rgb(0xC2541C), cord: Float = 6f) { val m = this
    m.wild(SMOOTH, 0.05f, 0.60f) { m.turned(floatArrayOf(-0.27f, -0.25f, -0.12f, 0.06f, 0.23f, 0.27f), floatArrayOf(0.085f, 0.115f, 0.172f, 0.190f, 0.130f, 0.085f), 24, 30) { _, v -> val rib = abs(((v * 15f) % 1f) - 0.5f) * 2f; val c = 1f - abs(v - 0.45f) * 1.25f; m.paintMix(deep, paper, sstep(0f, 0.8f, c)); m.paint(floatArrayOf(m.cr, m.cg, m.cb), 0.62f + 0.40f * sstep(0.02f, 0.30f, 1f - rib) + 0.25f * c) } }
    m.wild(WOOD, 0.10f) { m.paint(rgb(0x5A3524)); for (y in floatArrayOf(-0.275f, 0.275f)) m.pebble(0f, y, 0f, 0.098f, 0.020f, 0.098f, 8, 28, 3f); m.rope(floatArrayOf(0f, 0.28f, 0f, 0f, cord / 3f, 0f, 0f, cord, 0f), 0.008f, 0.008f, 6, 2) }
    m.wild(CLOTH, 0f) { m.paint(rgb(0xB0442C)); m.pebble(0f, -0.32f, 0f, 0.018f, 0.022f, 0.018f, 8, 10); for (k in 0 until 7) { val a = k * TAU / 7f; m.rope(floatArrayOf(0f, -0.33f, 0f, 0.014f * cos(a), -0.40f, 0.014f * sin(a), 0.016f * cos(a), -0.50f, 0.016f * sin(a)), 0.006f, 0.004f, 5, 2) } }
}
