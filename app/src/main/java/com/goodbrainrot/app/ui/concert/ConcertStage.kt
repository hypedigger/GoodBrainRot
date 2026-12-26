package com.goodbrainrot.app.ui.concert

import com.goodbrainrot.app.ui.forest.BARK
import com.goodbrainrot.app.ui.forest.CLOTH
import com.goodbrainrot.app.ui.forest.LEAF
import com.goodbrainrot.app.ui.forest.MOSS
import com.goodbrainrot.app.ui.forest.SMOOTH
import com.goodbrainrot.app.ui.forest.STONE
import com.goodbrainrot.app.ui.forest.WOOD
import com.goodbrainrot.app.ui.forest.frond
import com.goodbrainrot.app.ui.forest.lantern
import com.goodbrainrot.app.ui.forest.leaflet
import com.goodbrainrot.app.ui.forest.rope
import com.goodbrainrot.app.ui.forest.shroom
import com.goodbrainrot.app.ui.forest.wild
import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.garden.SN
import com.goodbrainrot.app.ui.garden.SV
import com.goodbrainrot.app.ui.garden.sstep
import com.goodbrainrot.app.ui.toy.brick
import com.goodbrainrot.app.ui.toy.paint
import com.goodbrainrot.app.ui.toy.paintMix
import com.goodbrainrot.app.ui.toy.pebble
import com.goodbrainrot.app.ui.toy.rgb
import com.goodbrainrot.app.ui.toy.turned
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val TAU = 6.2831853f

/**
 * Le décor du concert : une petite scène de planches dans la clairière, le soir. Le plancher est à y = 0, l'herbe à [LOW]. Autour : pierres,
 * fougères, champignons, vieux troncs, lanternes de papier, et un rideau de lin sur sa perche.
 */
internal class ConcertStage(private val b: MB) {
    private fun take(block: MB.() -> Unit): SMesh { b.clear(); b.block(); return b.build() }
    private val rnd = Random(21)
    companion object {
        /** Le sol de la clairière, plus bas que le plancher ; demi-largeur, avant et arrière du plancher. */
        const val LOW = -0.40f; const val HALF = 3.45f; const val FRONT = 1.62f; const val BACK = -2.35f
        fun height(x: Float, z: Float): Float { val dx = max(0f, abs(x) - HALF); val dz = max(max(0f, z - FRONT), BACK - z); val d = sqrt(dx * dx + dz * dz); return LOW + sstep(0.2f, 3.5f, d) * ((SN.fbm(x * 0.55f + 40f, z * 0.55f + 40f, 3, 5) - 0.40f) * 0.7f) + 0.03f * (SN.vn(x * 2.7f + 50f, z * 2.7f + 50f, 8) - 0.5f) }
        private val BARKC = rgb(0xB9846A)
    }

    /** Une planche vue de dessus : le plat, l'arrondi des bords et les flancs, sans le dessous que personne ne voit. */
    private fun MB.plank(cx: Float, cy: Float, top: Float, hx: Float, hy: Float, deep: Float, r: Float) {
        fun line(h: Float) = floatArrayOf(-h, -h, -h + r * 0.3f, -h + r, h - r, h - r * 0.3f, h, h)
        val xs = line(hx); val ys = line(hy); val drop = floatArrayOf(deep, r, r * 0.3f, 0f, 0f, r * 0.3f, r, deep)
        val p = FloatArray(8 * 8 * 3); val ref = FloatArray(p.size); for (i in 0..7) for (j in 0..7) { val k = (i * 8 + j) * 3; p[k] = cx + xs[i]; p[k + 1] = cy + ys[j]; p[k + 2] = top - max(drop[i], drop[j]); ref[k] = xs[i] / hx * 0.2f; ref[k + 1] = ys[j] / hy * 0.2f; ref[k + 2] = 1f }
        grid(8, 8, p, FloatArray(8 * 8 * 2), ref, null, false)
    }
    /** Les planches, couchées : y du maillage de gauche à droite, x vers le public, z vers le haut. */
    fun deck(): SMesh = take {
        val w = 0.215f; val gap = 0.007f; val n = ((FRONT - BACK) / w).toInt(); val c = rgb(0x85583A); val grey = rgb(0x6E5C50)
        for (i in 0 until n) { val x = FRONT - (i + 0.5f) * w; var y = -HALF - 0.6f * rnd.nextFloat(); while (y < HALF) { val l = 1.1f + 1.3f * rnd.nextFloat(); val y0 = max(y, -HALF - 0.03f * rnd.nextFloat()); val y1 = minOf(y + l, HALF + 0.05f * rnd.nextFloat()); y += l; if (y1 - y0 < 0.12f) continue
                val tone = 0.80f + 0.32f * rnd.nextFloat(); val t = 0.45f * rnd.nextFloat(); val col = FloatArray(3) { c[it] + (grey[it] - c[it]) * t }; wild(WOOD, 0.20f) { paint(col, tone); plank(x, (y0 + y1) * 0.5f, 0.003f * (rnd.nextFloat() - 0.5f), w * 0.5f - gap * 0.5f, (y1 - y0) * 0.5f - 0.003f, 0.05f, 0.009f) }
                wild(SMOOTH, 0.3f) { paint(rgb(0x3E342E)); for (e in intArrayOf(-1, 1)) for (s in intArrayOf(-1, 1)) { val q = if (e < 0) y0 + 0.05f else y1 - 0.05f; pebble(x + s * w * 0.27f, q, 0.0005f, 0.0085f, 0.0085f, 0.0022f, 3, 6) } } } }
    }
    /** Le devant de la scène : une palissade de rondins coupés à fleur, et des pierres à son pied. */
    fun skirt(): SMesh = take {
        var x = -HALF; var i = 0; while (x < HALF) { val r = 0.052f + 0.020f * SN.hash(i, 1, 4); x += r; val top = -0.055f - 0.02f * SN.hash(i, 2, 4)
            wild(WOOD, 0.02f) { push(); translate(x, 0f, FRONT - 0.02f); lathe(floatArrayOf(LOW - 0.1f, LOW + 0.1f, top - 0.012f, top), floatArrayOf(r * 1.05f, r, r, r * 0.86f), 14, null, { _, _ -> paint(rgb(0x6E4E38), 0.75f + 0.30f * SN.hash(i, 3, 4), 0.45f) }); pop() }; x += r; i++ }
        wild(WOOD, 0.15f) { paint(rgb(0x7A4E30)); for (s in intArrayOf(-1, 1)) brick(s * HALF, LOW * 0.5f, (FRONT + BACK) * 0.5f, 0.03f, -LOW * 0.5f, (FRONT - BACK) * 0.5f, 0.01f) }
    }
    /** Une tranche de tronc : écorce autour, cernes dessus ; rayon et hauteur d'une unité, à mettre à l'échelle (la hauteur part de y = 0). */
    fun slice(seed: Int): SMesh = take {
        val edge = { u: Float -> 1f + 0.022f * sin(u * TAU * 5f + seed) + 0.016f * sin(u * TAU * 11f + seed * 2f) }
        val crease = { u: Float, v: Float -> abs(sin(u * TAU * 34f + 2.6f * SN.vn(u * 14f, v * 2f, seed, 14) + 0.5f * sin(v * 3f + seed))) }
        wild(WOOD, 0.02f) { lathe(FloatArray(9) { it / 8f }, FloatArray(9) { 1.015f - 0.03f * it / 8f }, 230, { u, v -> edge(u) * (0.985f + 0.022f * crease(u, v * 1.6f)) }, { u, v -> val c = crease(u, v * 1.6f); val g = sstep(0.52f, 0.72f, SN.vn(u * 11f, v * 2f, seed + 2, 11)) * sstep(0.35f, 0.9f, v); paintMix(rgb(0x2A211C), rgb(0x57463A), sstep(0.05f, 0.75f, c)); cr += (0.25f - cr) * g * 0.7f; cg += (0.33f - cg) * g * 0.7f; cb += (0.14f - cb) * g * 0.7f; ca = (0.35f + 0.65f * c) * (0.6f + 0.4f * sstep(0f, 0.3f, v)) }) }
        val n = 44; wild(WOOD, 0.16f) { lathe(FloatArray(n + 1) { 1.0f + 0.002f * sstep(0f, 0.1f, it / n.toFloat()) }, FloatArray(n + 1) { 0.985f * (1f - it / n.toFloat()) }, 96, { u, _ -> edge(u) }, { u, v -> val q = v * 15f + 0.55f * SN.vn(u * 6f, v * 5f, seed, 6); val ring = sstep(0.55f, 1f, abs(q % 1f - 0.5f) * 2f); val crack = sstep(0.020f, 0.004f, abs(u - 0.12f) * (1f - v)) * sstep(0.02f, 0.3f, v) * sstep(0.9f, 0.4f, v); paintMix(rgb(0xB98A58), rgb(0x80542F), 0.25f * v + 0.55f * ring); val k = (1f - 0.18f * sstep(0.10f, 0f, v)) * (1f - 0.55f * crack); cr *= k; cg *= k; cb *= k }) }
    }

    /** Un poteau écorcé, haut de [h] au-dessus du plancher, avec sa ligature et son lierre. */
    fun post(h: Float): SMesh = take {
        wild(WOOD, 0.10f) { lathe(FloatArray(15) { LOW - 0.1f + (h - LOW + 0.1f) * it / 14f }, FloatArray(15) { (0.082f - 0.018f * it / 14f) * (1f + 0.05f * sin(it * 1.9f)) }, 24, { u, v -> 1f + 0.05f * sin(u * TAU * 3f + v * 7f) }, { _, v -> paint(rgb(0x8A5E3C), 0.9f + 0.15f * sin(v * 23f)) }); pebble(0f, h, 0f, 0.066f, 0.030f, 0.066f, 8, 18) }
        wild(LEAF, 0.18f) { val lite = rgb(0x6C8C3C); val deep = rgb(0x2C4A2C); for (i in 0 until 130) { val t = (i + 0.5f) / 130f; val y = LOW + (h * 0.97f - LOW) * t; val a = t * 22f + 1.4f * SN.hash(i, 4, 4); if (SN.hash(i, 7, 7) > 0.92f - 0.45f * abs(sin(t * 5f))) continue; push(); translate(cos(a) * 0.082f, y, sin(a) * 0.082f); rotate(90f - a * 57.3f, 0f, 1f, 0f); rotate(120f + 70f * SN.hash(i, 2, 2), 0f, 0f, 1f); rotate(-(16f + 36f * SN.hash(i, 3, 3)), 1f, 0f, 0f); paintMix(deep, lite, SN.hash(i, 5, 5)); val l = 0.075f + 0.055f * SN.hash(i, 6, 6); leaflet(l, l * 0.46f, 0.3f, 0.35f); pop() }
            paint(rgb(0x5A4A2A)); rope(FloatArray(41 * 3) { i -> val t = (i / 3) / 40f; val a = t * 22f + 0.7f; when (i % 3) { 0 -> cos(a) * 0.078f; 1 -> LOW + (h * 0.97f - LOW) * t; else -> sin(a) * 0.078f } }, 0.008f, 0.005f, 6, 3) }
        wild(CLOTH, 0f) { paint(rgb(0xCDB48A)); for (k in 0..4) { val m = 16; rope(FloatArray((m + 1) * 3) { i -> val t = (i / 3) * TAU / m; when (i % 3) { 0 -> cos(t) * 0.074f; 1 -> h - 0.16f + 0.021f * k; else -> sin(t) * 0.074f } }, 0.011f, 0.011f, 6, 1) } }
    }
    /** La perche du rideau, couchée le long de y, longue de deux unités de [half]. */
    fun beam(half: Float): SMesh = take { wild(WOOD, 0.10f) { paint(rgb(0x8A5E3C)); rope(FloatArray(9 * 3) { i -> val t = (i / 3) / 8f; when (i % 3) { 0 -> 0.010f * sin(t * 9f); 1 -> (t * 2f - 1f) * half; else -> 0.012f * sin(t * 7f + 1f) } }, 0.042f, 0.038f, 14, 4) } }
    /** Un pan de rideau : attache en x = 0, large de [w], le haut en y = 0, haut de [h]. [tied] : ramassé par une cordelière. */
    fun drape(tied: Boolean, w: Float, h: Float): SMesh = take {
        val c = rgb(0x8E2F38); val deep = rgb(0x4E1626); val gold = rgb(0xC9963E); val folds = if (tied) 8f else 22f; val cols = (folds * 12).toInt() + 1; val rows = if (tied) 28 else 14; val p = FloatArray(rows * cols * 3); val ref = FloatArray(p.size) { if (it % 3 == 2) 1f else 0f }; val cl = FloatArray(rows * cols * 4); val knot = 0.60f
        for (i in 0 until rows) for (j in 0 until cols) { val v = i / (rows - 1f); val u = j / (cols - 1f); val k = i * cols + j; val pinch = if (tied) exp(-((v - knot) / 0.085f).pow(2)) else 0f; val open = if (tied) (if (v < knot) 1f - 0.62f * sstep(0f, knot, v).pow(1.3f) else 0.38f + 0.34f * sstep(knot, 1f, v)) * (1f - 0.42f * pinch) else 1f
            val f = sin(u * folds * TAU + 0.8f * sin(v * 2.4f + u * 3f)); val amp = (if (tied) 0.050f + 0.040f * v else 0.030f + 0.018f * v) * (1f - 0.45f * pinch) * sstep(0f, 0.03f, v + 0.012f); p[k * 3] = u * open * w; p[k * 3 + 1] = -v * h; p[k * 3 + 2] = f * amp + (if (tied) 0.05f * sin(u * PI.toFloat()) else 0f)
            val lit = 0.5f + 0.5f * f; val hem = sstep(0.945f, 0.950f, v) * sstep(0.985f, 0.980f, v); for (q in 0..2) { val t = deep[q] + (c[q] - deep[q]) * (0.25f + 0.75f * lit); cl[k * 4 + q] = t + (gold[q] * (0.6f + 0.4f * lit) - t) * hem }; cl[k * 4 + 3] = (0.40f + 0.60f * lit) * (1f - 0.35f * pinch) }
        wild(CLOTH, 0f) { grid(rows, cols, p, FloatArray(rows * cols * 2), ref, cl, false)
            if (tied) { paint(gold); val x0 = -0.005f; val x1 = 0.235f * w; rope(FloatArray(13 * 3) { i -> val t = (i / 3) / 12f; when (i % 3) { 0 -> x0 + (x1 - x0) * t; 1 -> (-knot + 0.012f) * h - 0.050f * sin(t * PI.toFloat()); else -> 0.055f + 0.045f * sin(t * PI.toFloat()) } }, 0.014f, 0.014f, 8, 3) } }
        wild(WOOD, 0.15f) { paint(rgb(0xC48848)); val n = folds.toInt(); for (i in 0..n) { val x = i / n.toFloat() * w; val m = 14; rope(FloatArray((m + 1) * 3) { q -> val t = (q / 3) * TAU / m; when (q % 3) { 0 -> x; 1 -> 0.036f + cos(t) * 0.052f; else -> sin(t) * 0.052f } }, 0.0085f, 0.0085f, 6, 1) } }
    }
    fun lantern(kind: Int): SMesh = take { when (kind) { 0 -> lantern(cord = 0.6f); 1 -> lantern(rgb(0xF2B45A), rgb(0xD07A2A), 0.6f); else -> lantern(rgb(0xE0694A), rgb(0xA83A2C), 0.6f) } }
    fun bulb(): SMesh = take { wild(SMOOTH, 0.1f, 0.9f) { paint(rgb(0xFFC873)); pebble(0f, 0f, 0f, 0.030f, 0.036f, 0.030f, 10, 14) }; wild(WOOD, 0.1f) { paint(rgb(0x5A3524)); pebble(0f, 0.036f, 0f, 0.015f, 0.014f, 0.015f, 6, 10) } }

    // ------------------------------------------------------------------ la clairière autour
    fun ground(): SMesh = take { val rr = floatArrayOf(0f, 1f, 2f, 2.8f, 3.3f, 3.7f, 4.1f, 4.6f, 5.2f, 6f, 7f, 8.2f, 9.6f, 11f); val n = 96; val p = FloatArray(rr.size * (n + 1) * 3); val ref = FloatArray(p.size) { if (it % 3 == 1) 1f else 0f }; val cl = FloatArray(rr.size * (n + 1) * 4)
        for (i in rr.indices) for (j in 0..n) { val a = (j % n) * TAU / n; val k = i * (n + 1) + j; val x = sin(a) * rr[i] * 1.25f; val z = cos(a) * rr[i]; p[k * 3] = x; p[k * 3 + 1] = height(x, z); p[k * 3 + 2] = z; val front = sstep(1.2f, 2.2f, z) * sstep(4.2f, 2.4f, abs(x)); cl[k * 4] = 0.55f * front; val d = max(max(0f, abs(x) - HALF), max(max(0f, z - FRONT), BACK - z)); cl[k * 4 + 3] = 0.45f + 0.55f * sstep(0f, 0.5f, d) }
        grid(rr.size, n + 1, p, FloatArray(rr.size * (n + 1) * 2), ref, cl, true) }
    private fun off(x: Float, z: Float, m: Float) = abs(x) > HALF + m || z > FRONT + m || z < BACK - m
    fun grass(): List<SMesh> = List(3) { g -> take { val lite = rgb(0x93AC3E); val deep = rgb(0x3F5A20); var made = 0
        while (made < 170) { val x = (rnd.nextFloat() * 2f - 1f) * 7.5f; val z = -6.5f + 9.6f * rnd.nextFloat().pow(0.8f); if (!off(x, z, 0.05f)) continue; val near = !off(x, z, 0.5f); if (!near && rnd.nextFloat() < 0.45f) continue; made++
            val y = height(x, z); val n = 6 + rnd.nextInt(7); val hh = 0.17f + 0.19f * rnd.nextFloat(); val tone = rnd.nextFloat()
            wild(LEAF, 0.15f) { for (q in 0 until n) { val an = rnd.nextFloat() * TAU; val sp = 0.07f * sqrt(rnd.nextFloat()); val bx = x + cos(an) * sp; val bz = z + sin(an) * sp; val l = hh * (0.6f + 0.6f * rnd.nextFloat()); val lean = 0.25f + 0.55f * rnd.nextFloat(); val dx = cos(an) * lean * l; val dz = sin(an) * lean * l; val w = 0.0065f + 0.004f * rnd.nextFloat(); val px = -sin(an) * w; val pz = cos(an) * w; val m = nv
                for (s in 0..2) { val t = s / 2f; val ww = 1f - t * t; paintMix(deep, lite, (t * 0.8f + tone * 0.35f).coerceIn(0f, 1f)); val k = 0.55f + 0.45f * t; cr *= k; cg *= k; cb *= k; ca = t * t; for (e in intArrayOf(-1, 1)) vtx(bx + dx * t * t + px * ww * e, y + l * t * (1f - 0.18f * t * lean) - 0.01f, bz + dz * t * t + pz * ww * e, px * e * 30f - dx * 0.4f, 0.9f, pz * e * 30f - dz * 0.4f + 0.5f, 0f, 0f) }
                for (s in 0..1) { val o = m + s * 2; tri(o, o + 1, o + 3); tri(o, o + 3, o + 2) } } } } } }
    private val lf = rgb(0x6E9236); private val df = rgb(0x2C5030)
    private fun MB.fern(x: Float, z: Float, s: Float, fronds: Int, pairs: Int, teeth: Int, seed: Int) { val y = height(x, z)
        for (i in 0 until fronds) { push(); translate(x, y - 0.03f, z); rotate(i * 360f / fronds + 30f * SN.hash(i, seed, 2), 0f, 1f, 0f); rotate(-(24f + 30f * SN.hash(i, seed, 3)), 1f, 0f, 0f); val k = s * (0.75f + 0.45f * SN.hash(i, seed, 4)); val sh = 0.72f + 0.38f * SN.hash(i, seed, 5); fun q(c: FloatArray) = FloatArray(3) { c[it] * sh }
            frond(k, k * 0.27f, pairs, teeth, 0.42f, 0.10f * (SN.hash(i, seed, 6) - 0.5f), q(lf), q(df), 0.14f, 0.008f * s, seed + i); pop() } }
    /** Les fougères derrière la scène, puis celles des côtés, qu'on ne voit que couché. */
    fun ferns(): List<SMesh> = listOf(
        take { for ((i, q) in listOf(Triple(-1.9f, -3.0f, 1.0f), Triple(1.7f, -3.1f, 1.1f), Triple(-0.2f, -3.5f, 1.1f), Triple(-3.0f, -3.3f, 1.2f), Triple(3.1f, -3.4f, 1.2f), Triple(0.9f, -4.4f, 1.4f), Triple(-1.2f, -4.6f, 1.4f)).withIndex()) fern(q.first, q.second, q.third, 7, 9, 1, 3 + i * 2) },
        take { for ((i, q) in listOf(Triple(-4.2f, -2.4f, 1.2f), Triple(4.3f, -2.6f, 1.2f), Triple(-4.35f, -0.4f, 0.95f), Triple(4.4f, -0.2f, 1.0f), Triple(-5.4f, -3.4f, 1.4f), Triple(5.5f, -3.2f, 1.4f), Triple(-5.6f, -1.0f, 1.2f), Triple(5.8f, -0.8f, 1.2f), Triple(-4.5f, 1.1f, 0.8f), Triple(4.6f, 1.2f, 0.8f)).withIndex()) fern(q.first, q.second, q.third, 6, 9, 1, 31 + i * 2) })
    fun trunks(): List<SMesh> = listOf(floatArrayOf(-2.9f, -5.0f, 0.42f, 3f), floatArrayOf(3.1f, -5.2f, 0.44f, -3f), floatArrayOf(-5.5f, -4.6f, 0.52f, 2f), floatArrayOf(5.7f, -4.8f, 0.54f, -2f), floatArrayOf(-7.9f, -4.0f, 0.7f, 1f), floatArrayOf(8.1f, -3.8f, 0.7f, -1f)).mapIndexed { i, q -> take { val seed = 4 + i * 3; val r = q[2]; val h = 10f; val n = 26; val ys = FloatArray(n) { val t = it / (n - 1f); h * t * t }; val rs = FloatArray(n) { val y = ys[it]; r * (1f + 1.15f * exp(-y / (r * 0.75f)) - 0.020f * y).coerceAtLeast(0.4f) }
        translate(q[0], height(q[0], q[1]) - 0.12f, q[1]); rotate(q[3], 0f, 0f, 1f)
        wild(BARK, 0.02f) { lathe(ys, rs, 44, { u, w -> 1f + exp(-w * 9f) * 0.30f * (SN.vn(u * 7f, 1f, seed, 7) - 0.5f) * 2f + 0.07f * (SN.fbm(u * 9f, w * 7f, 3, seed + 3, 9, 0) - 0.5f) * 2f + 0.028f * sin(u * TAU * 23f + 6f * SN.vn(u * 5f, w * 9f, seed, 5)) }, { _, _ -> paint(BARKC) }) } } }
    private fun MB.stone(x: Float, z: Float, w: Float, h: Float, d: Float, seed: Int, c: FloatArray) { val q = nv; push(); translate(x, height(x, z) + h * 0.45f, z); rotate(seed * 67f, 0f, 1f, 0f)
        wild(STONE, 0.10f) { pebble(0f, 0f, 0f, w, h, d, 12, 20, 3.2f) { _, dy, _ -> paint(c, 0.92f + 0.12f * SN.hash(seed, 1, 1), 0.45f + 0.55f * sstep(-0.5f, 0.6f, dy)) } }
        for (i in q until nv) { val o = i * SV; val nn = SN.fbm3(v[o] * 3.1f + seed, v[o + 1] * 3.1f + 7f, v[o + 2] * 3.1f + 3f, 3, seed) - 0.5f; for (e in 0..2) v[o + e] += v[o + 3 + e] * nn * 0.16f * minOf(w, d) }; pop() }
    /** Pierres au pied de la scène, champignons, mousse et feuilles mortes ; [leaves] : celles tombées sur les planches. */
    fun bits(): SMesh = take { val slate = rgb(0x6F7C88); val warm = rgb(0x8A7F70); var i = 0
        for (x in floatArrayOf(-3.35f, -2.62f, -2.2f, -1.15f, 1.0f, 1.42f, 2.5f, 3.2f)) stone(x, FRONT + 0.10f + 0.06f * SN.hash(i, 8, 8), 0.13f + 0.10f * SN.hash(i, 2, 8), 0.09f + 0.06f * SN.hash(i, 3, 8), 0.11f, ++i, if (i % 3 == 0) warm else slate)
        for (q in listOf(floatArrayOf(-4.0f, 0.4f, 0.30f), floatArrayOf(4.05f, 0.6f, 0.28f), floatArrayOf(-3.9f, -1.6f, 0.36f), floatArrayOf(4.0f, -1.5f, 0.38f), floatArrayOf(-2.3f, -2.8f, 0.32f), floatArrayOf(2.4f, -2.8f, 0.30f), floatArrayOf(0.3f, -2.85f, 0.24f))) stone(q[0], q[1], q[2], q[2] * 0.72f, q[2] * 0.85f, ++i, if (i % 3 == 0) warm else slate)
        val caps = listOf(rgb(0xD9773A), rgb(0xC9553A), rgb(0xE0A24E)); for ((k, q) in listOf(floatArrayOf(-3.0f, 1.80f, .17f), floatArrayOf(-2.88f, 1.86f, .12f), floatArrayOf(2.86f, 1.80f, .16f), floatArrayOf(2.98f, 1.88f, .11f), floatArrayOf(-3.75f, 1.0f, .19f), floatArrayOf(-3.86f, 0.84f, .13f), floatArrayOf(3.78f, 1.1f, .18f), floatArrayOf(3.9f, 0.95f, .12f), floatArrayOf(1.75f, 1.84f, .12f)).withIndex()) { push(); translate(q[0], height(q[0], q[1]) - 0.01f, q[1]); rotate(8f * SN.hash(k, 1, 1), 0f, 0f, 1f); shroom(q[2], q[2] * 0.52f, caps[k % 3], k % 4 == 0, 16); pop() }
        wild(MOSS, 0f) { for (k in 0 until 26) { val x = -HALF + 2f * HALF * (k + 0.5f) / 26f; val s = 0.05f + 0.06f * SN.hash(k, 4, 9); if (SN.hash(k, 6, 9) < 0.35f) continue; pebble(x, -0.012f, FRONT - 0.005f, s * 1.3f, s * 0.32f, s * 0.42f, 8, 12) { _, y, _ -> paint(rgb(0x6A7F30), 0.9f, 0.45f + 0.55f * sstep(-0.3f, 0.7f, y)) } } } }
    fun leaves(): SMesh = take { val fall = listOf(rgb(0xC98A3A), rgb(0xB5572E), rgb(0xD9B04A), rgb(0x8A5A34)); for (i in 0 until 110) { val x: Float; val z: Float; val y: Float; if (i < 30) { x = (rnd.nextFloat() * 2f - 1f) * HALF; z = if (rnd.nextFloat() < 0.6f) FRONT - 0.5f * rnd.nextFloat() else BACK + 0.6f * rnd.nextFloat(); y = 0.010f } else { x = (rnd.nextFloat() * 2f - 1f) * 5.5f; z = -4f + 6.6f * rnd.nextFloat(); if (!off(x, z, 0.1f)) continue; y = height(x, z) + 0.012f }
        push(); translate(x, y, z); rotate(rnd.nextInt(360).toFloat(), 0f, 1f, 0f); rotate(78f + rnd.nextInt(18), 1f, 0f, 0f); wild(LEAF, 0.1f) { paint(fall[rnd.nextInt(4)], 0.75f + 0.3f * rnd.nextFloat()); leaflet(0.07f + 0.05f * rnd.nextFloat(), 0.022f + 0.012f * rnd.nextFloat(), 0.35f, 0.25f) }; pop() } }

    // ------------------------------------------------------------------ les fleurs du public
    fun daisy(): SMesh = take { wild(LEAF, 0.10f) { for (k in 0 until 12) { push(); rotate(k * 30f, 0f, 1f, 0f); rotate(74f, 1f, 0f, 0f); paint(floatArrayOf(1f, 1f, 1f), 0.92f + 0.08f * (k % 2)); leaflet(0.115f, 0.021f, 0.25f, 0.2f); pop() } } }
    fun heart(): SMesh = take { wild(MOSS, 0f) { paint(rgb(0xE8A92C)); pebble(0f, 0.010f, 0f, 0.034f, 0.022f, 0.034f, 10, 14) }; wild(LEAF, 0.1f) { paint(rgb(0x5F7F36)); rope(floatArrayOf(0f, 0f, 0f, 0.008f, -0.15f, 0f, 0f, -0.32f, 0f), 0.0075f, 0.006f, 7, 3); push(); translate(0.004f, -0.18f, 0f); rotate(-50f, 0f, 0f, 1f); leaflet(0.12f, 0.030f, 0.3f, 0.3f); pop() } }
}
