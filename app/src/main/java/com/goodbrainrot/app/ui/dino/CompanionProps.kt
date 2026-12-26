package com.goodbrainrot.app.ui.dino

import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.toy.brick
import com.goodbrainrot.app.ui.toy.drum
import com.goodbrainrot.app.ui.toy.mat
import com.goodbrainrot.app.ui.toy.paint
import com.goodbrainrot.app.ui.toy.paintMix
import com.goodbrainrot.app.ui.toy.pebble
import com.goodbrainrot.app.ui.toy.rgb
import com.goodbrainrot.app.ui.toy.turned
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Le carton d'où sortent le chiot, le chat et le tigre : un fond, quatre côtés qui tombent, quatre rabats. Chaque panneau est
 * modelé debout, sa charnière en y = 0, la face extérieure vers +z ; [place] le range autour du fond.
 */
internal class Crate(plan: Plan) {
    /** Côté long (deux fois, à gauche et à droite), côté court (devant, derrière), rabats long et court, fond. */
    val long: SMesh; val short: SMesh; val lidLong: SMesh; val lidShort: SMesh; val base: SMesh

    init {
        val b = MB(); val kraft = rgb(plan.shell); val edge = rgb(0xF0CE9C); val dark = rgb(0x6B4A2C); val print = rgb(plan.shellSpot); val tape = rgb(0xF4E3BE)
        // la banane arrive dans une cagette de fruits : des lattes clouées sur un fond sombre, une étiquette devant
        val slats = plan.species == Species.BAN; val wood = rgb(0xE2B983); val nail = rgb(0x8C7A66)
        fun boards(w: Float, h: Float, label: Boolean): SMesh { b.mat(0.03f) {
                b.paint(rgb(0x7A5433)); b.brick(0f, h / 2f, 0f, w, h / 2f, T * 0.35f, T * 0.3f); val n = max(2, (h / 0.155f).toInt()); val p = h / n
                for (i in 0 until n) { b.paint(wood, 0.93f + 0.09f * ((i * 5 + (w * 100f).toInt()) % 3) / 2f); b.brick(0f, p * (i + 0.5f), T * 0.55f, w, p * 0.43f, T * 0.6f, T * 0.5f) }
                for (s in intArrayOf(-1, 1)) { b.paint(wood, 0.86f); b.brick(s * (w - 0.036f), h / 2f, T * 1.7f, 0.030f, h / 2f, T * 0.55f, T * 0.5f); b.paint(nail); for (i in 0 until n) b.pebble(s * (w - 0.036f), p * (i + 0.5f), T * 2.25f, 0.007f, 0.007f, 0.003f, 6, 10) }
                if (label) { b.paint(rgb(0xFFF6E2)); b.pebble(0f, h * 0.5f, T * 1.2f, 0.165f, 0.105f, 0.006f, 10, 36, 2.6f); b.paint(rgb(0x1F9C97)); b.pebble(0f, h * 0.5f, T * 1.5f, 0.148f, 0.090f, 0.006f, 10, 36, 2.6f)
                    b.paint(rgb(0xF6C63C)); for (i in 0..8) { val a = (-62f + i * 15.5f) * RAD; val q = 0.020f * (1f - 0.55f * abs(i - 4) / 4f); b.pebble(0.105f * kotlin.math.sin(a), h * 0.5f + 0.066f - 0.105f * kotlin.math.cos(a), T * 1.5f + 0.006f, 0.019f, q, 0.005f, 8, 14) } } }
            return b.build().also { b.clear() } }
        fun panel(w: Float, h: Float, extra: () -> Unit): SMesh { if (slats) return boards(w, h, w == HX && h == H); b.mat(0.02f) { b.paint(kraft); b.brick(0f, h / 2f, 0f, w, h / 2f, T, T * 0.9f); b.paint(edge); b.brick(0f, h - 0.006f, 0f, w * 0.995f, 0.007f, T * 1.06f, T * 0.5f); extra() }; return b.build().also { b.clear() } }
        fun bar(x0: Float, y0: Float, x1: Float, y1: Float) { val dx = x1 - x0; val dy = y1 - y0; val l = sqrt(dx * dx + dy * dy); b.push(); b.translate((x0 + x1) / 2f, (y0 + y1) / 2f, T); b.rotate(-atan2(dx, dy) / RAD, 0f, 0f, 1f); b.brick(0f, 0f, 0f, 0.013f, l / 2f + 0.011f, 0.0022f, 0.002f); b.pop() }
        long = panel(HZ, H) { b.paint(dark); for (i in -2..2) b.pebble(i * 0.105f, H * 0.80f, T * 0.55f, 0.024f, 0.024f, T * 0.6f, 10, 20, 2f) }
        short = panel(HX, H) { b.paint(print); for (s in intArrayOf(-1, 1)) { val x = s * 0.075f; bar(x, 0.22f, x, 0.36f); bar(x, 0.365f, x - 0.042f, 0.315f); bar(x, 0.365f, x + 0.042f, 0.315f) }; bar(-0.13f, 0.175f, 0.13f, 0.175f); b.paint(dark); b.pebble(0f, H * 0.80f, T * 0.55f, 0.075f, 0.024f, T * 0.6f, 10, 24, 2.6f) }
        lidLong = panel(HZ, HX - 0.004f) { b.paint(tape); b.brick(0f, HX - 0.036f, T, HZ, 0.028f, 0.0025f, 0.002f) }
        lidShort = panel(HX - 0.02f, HZ * 0.62f) { }
        b.mat(0.02f) { b.paint(kraft, 0.86f); b.brick(0f, 0.005f, 0f, HX, 0.005f, HZ, 0.004f) }; base = b.build(); b.clear()
    }

    /** Le côté numéro [i] (0 droite, 1 gauche, 2 devant, 3 derrière), tombé de [fall] degrés, dans le repère [at] ; puis son rabat, relevé de [lift]. */
    fun place(at: FloatArray, i: Int, fall: Float, out: FloatArray) { M4.copy(at, out); M4.ry(out, YAW[i]); M4.move(out, 0f, T, if (i < 2) HX else HZ); M4.rx(out, fall) }
    fun lid(side: FloatArray, i: Int, lift: Float, out: FloatArray) { M4.copy(side, out); M4.move(out, 0f, H - (if (i < 2) 0f else T * 2.2f), -T * 0.5f); M4.rx(out, -90f + lift) }

    companion object { const val HX = 0.40f; const val HZ = 0.48f; const val H = 0.70f; const val T = 0.011f; private val YAW = floatArrayOf(90f, -90f, 0f, 180f) }
}

/** Ce qu'on tend au bout du bâton (il en reste [n] bouchées) et la couleur de ses miettes. */
internal fun meal(b: MB, s: Species, n: Int) {
    b.mat(0.3f) { b.paint(rgb(0x8A6A3C)); b.tube(0f, -0.42f, 0f, 0f, if (s == Species.PEN && n > 0) 0.06f else if (s == Species.BAN) -0.14f else -0.05f, 0f, 0.024f, 0.017f, 10) }
    when (s) {
        Species.PUP -> { // un biscuit en forme d'os
            val gold = rgb(0xE3A65C); val bake = rgb(0xB97334); val crumb = rgb(0xF6D9A2)
            fun lobe(x: Float, y: Float, z: Float, rx: Float, ry: Float) = b.pebble(x, y, z, rx, ry, 0.034f, 18, 28, 2.3f) { _, _, q -> b.paintMix(bake, gold, smooth(0.02f, 0.45f, abs(q))) }
            b.mat(0.10f) {
                if (n > 0) { for (x in floatArrayOf(-0.050f, 0.050f)) lobe(x, -0.045f, 0f, 0.064f, 0.062f); lobe(0f, if (n > 1) 0.10f else 0f, 0f, 0.052f, if (n > 1) 0.155f else 0.060f) }
                if (n > 2) for (x in floatArrayOf(-0.050f, 0.050f)) lobe(x, 0.245f, 0f, 0.064f, 0.062f)
                if (n in 1..2) { b.paint(crumb); for (k in -1..1) b.pebble(k * 0.026f, (if (n == 2) 0.238f else 0.045f) + 0.007f * (k and 1), 0f, 0.019f, 0.017f, 0.028f, 8, 12) }
                b.paint(bake, 0.7f); for (k in 0 until (if (n > 1) 3 else 0)) for (z in intArrayOf(-1, 1)) b.pebble(0f, 0.03f + k * 0.07f, z * 0.0325f, 0.010f, 0.010f, 0.004f, 8, 12)
            }
        }
        Species.CAT -> { // un poisson de saumon, la queue en l'air
            val back = rgb(0xF0795A); val belly = rgb(0xFFD3B0); val fin = rgb(0xE05F45); val cut = rgb(0xFFB08C)
            fun part(y: Float, rx: Float, ry: Float) = b.pebble(0f, y, 0f, rx, ry, rx * 0.55f, 22, 32, 2.1f) { x, _, _ -> b.paintMix(belly, back, smooth(-0.55f, 0.35f, x)) }
            b.mat(0.28f) {
                if (n > 0) { if (n == 1) part(0f, 0.088f, 0.095f) else part(0.060f, 0.088f, 0.165f); b.paint(rgb(0x3A2A2A)); for (z in intArrayOf(-1, 1)) b.pebble(0.014f, -0.035f, z * 0.043f, 0.013f, 0.013f, 0.006f, 10, 14); b.paint(fin); for (z in intArrayOf(-1, 1)) b.pebble(-0.01f, 0.03f, z * 0.050f, 0.018f, 0.032f, 0.006f, 10, 14) }
                if (n > 1) { b.paint(fin); b.pebble(0.082f, 0.075f, 0f, 0.030f, 0.060f, 0.009f, 12, 18) }
                if (n > 2) { b.paint(fin); for (q in intArrayOf(-1, 1)) { b.push(); b.translate(q * 0.034f, 0.262f, 0f); b.rotate(-q * 34f, 0f, 0f, 1f); b.pebble(0f, 0f, 0f, 0.027f, 0.066f, 0.011f, 14, 18); b.pop() } }
                if (n in 1..2) { b.paint(cut); b.pebble(0f, if (n == 2) 0.205f else 0.072f, 0f, if (n == 2) 0.046f else 0.064f, 0.020f, if (n == 2) 0.024f else 0.036f, 10, 18) }
            }
        }
        Species.PEN -> { // trois petits poissons d'argent
            val back = rgb(0x4F86B8); val belly = rgb(0xEAF2F6); val fin = rgb(0x6FA3CC); val at = listOf(floatArrayOf(0f, 0.115f, 0f, 0f), floatArrayOf(-0.075f, 0.055f, 0.012f, 34f), floatArrayOf(0.075f, 0.055f, -0.012f, -34f))
            b.mat(0.45f) { for (i in 0 until n) { val q = at[i]; b.push(); b.translate(q[0], q[1], q[2]); b.rotate(q[3], 0f, 0f, 1f); b.scale(1.3f)
                b.pebble(0f, 0.045f, 0f, 0.036f, 0.105f, 0.026f, 20, 26, 2.05f) { x, _, _ -> b.paintMix(belly, back, smooth(-0.2f, 0.45f, x)) }
                b.paint(fin); for (s2 in intArrayOf(-1, 1)) { b.push(); b.translate(s2 * 0.015f, -0.073f, 0f); b.rotate(s2 * 32f, 0f, 0f, 1f); b.pebble(0f, 0f, 0f, 0.013f, 0.034f, 0.006f, 10, 14); b.pop() }
                b.paint(rgb(0x23303C)); for (z in intArrayOf(-1, 1)) b.pebble(0.006f, 0.108f, z * 0.019f, 0.008f, 0.008f, 0.005f, 8, 12); b.pop() } }
        }
        Species.DRA -> { // une grappe de fruits rouges, encore à leur tige
            val red = rgb(0xC93A4B); val lit = rgb(0xEE7A78); val deep = rgb(0x8E2238); val green = rgb(0x6FA64E); val at = listOf(floatArrayOf(-0.062f, 0.020f, 0.010f), floatArrayOf(0.066f, 0.050f, -0.008f), floatArrayOf(0f, 0.165f, 0f))
            b.mat(0.28f) { for (i in 0 until n) { val q = at[i]
                b.paintMix(deep, red, 0.5f); b.pebble(q[0], q[1], q[2], 0.058f, 0.068f, 0.058f, 12, 18, 2f)
                // chaque framboise : des petites perles serrées
                for (k in 0 until 54) { val v = 1f - 2f * (k + 0.5f) / 54f; val a = k * 2.39996f; val w = sqrt(1f - v * v); b.paintMix(red, lit, 0.12f + 0.45f * smooth(-0.4f, 1f, v)); b.pebble(q[0] + cos(a) * w * 0.060f, q[1] + v * 0.070f, q[2] + sin(a) * w * 0.060f, 0.0165f, 0.0165f, 0.0165f, 6, 9, 2f) } } }
            b.mat(0.05f) { for (i in 0 until n) { val q = at[i]; for (k in 0..4) { b.push(); b.translate(q[0], q[1] + 0.070f, q[2]); b.rotate(k * 72f, 0f, 1f, 0f); b.rotate(74f, 1f, 0f, 0f); b.paint(green); b.leaf(0.070f, 0.018f, 0.2f, 0.3f); b.pop() } }
                b.paint(green, 0.85f); b.tube(0f, -0.05f, 0f, 0.0f, 0.02f + 0.02f * n, 0f, 0.012f, 0.009f, 8); if (n == 0) for (s2 in intArrayOf(-1, 1)) { b.push(); b.translate(0f, -0.02f, 0f); b.rotate(s2 * 50f, 0f, 0f, 1f); b.paint(green); b.leaf(0.15f, 0.045f, 0.3f, 0.2f); b.pop() } }
        }
        Species.BAN -> { // un grand verre de lait, avec sa paille
            val glass = rgb(0xDDEFF2); val milk = rgb(0xFFFBF0); val coral = rgb(0xEE6B55); val linen = rgb(0xFFF1D6); val top = floatArrayOf(-0.100f, -0.030f, 0.055f, 0.130f)[n]
            b.mat(0.45f) { b.paint(glass); b.drum(0f, -0.150f, 0f, 0.092f, 0.040f, 0.012f, 40)
                // le lait d'abord, puis le verre vide au-dessus, d'un bleu très pâle
                b.lathe(floatArrayOf(-0.115f, -0.112f, top - 0.004f, top), floatArrayOf(0.086f, 0.090f, 0.094f, 0.094f), 40, null, { _, _ -> b.paint(milk) })
                b.lathe(floatArrayOf(top, top + 0.003f, 0.150f, 0.156f, 0.156f, 0.150f, 0.146f), floatArrayOf(0.094f, 0.095f, 0.098f, 0.096f, 0.088f, 0.085f, 0f), 40, null, { _, v -> b.paintMix(glass, milk, if (v > 0.75f) 0.35f else 0f) }) }
            b.mat(0.12f) { for (k in 0..9) { b.paint(if (k % 2 == 0) coral else linen); val u0 = k / 10f; val u1 = (k + 1) / 10f; b.tube(-0.045f + 0.10f * u0, -0.10f + 0.42f * u0, 0f, -0.045f + 0.10f * u1, -0.10f + 0.42f * u1, 0f, 0.0125f, 0.0125f, 10) } }
        }
        else -> { // un pilon bien doré, autour de son os
            val roast = rgb(0xB5622E); val gold = rgb(0xE39A4C); val inside = rgb(0xF3C39A); val bone = rgb(0xFFF3DC)
            b.mat(0.25f) { b.paint(bone); b.tube(0f, -0.20f, 0f, 0f, 0.20f, 0f, 0.022f, 0.022f, 14); for (x in floatArrayOf(-0.020f, 0.020f)) b.pebble(x, -0.205f, 0f, 0.028f, 0.028f, 0.026f, 12, 18); for (x in floatArrayOf(-0.018f, 0.018f)) if (n < 2) b.pebble(x, 0.205f, 0f, 0.026f, 0.026f, 0.024f, 12, 18) }
            if (n > 0) b.mat(0.34f) { val top = floatArrayOf(0f, 0.075f, 0.185f, 0.300f)[n]; val wide = floatArrayOf(0f, 0.082f, 0.112f, 0.120f)[n]
                b.push(); b.turned(floatArrayOf(-0.125f, -0.10f, -0.03f, top * 0.45f, top * 0.85f, top), floatArrayOf(0.022f, 0.040f, wide * 0.72f, wide, wide * 0.72f, 0f), 36, 30) { u, v -> b.paintMix(roast, gold, 0.5f + 0.5f * sin(u * 2f * PI.toFloat() * 2f + v * 5f) * smooth(0f, 0.3f, v)) }; b.pop()
                if (n < 3) { b.paint(inside); for (k in 0..2) { val a = k * 2.1f; b.pebble(cos(a) * wide * 0.33f, top - 0.022f, sin(a) * wide * 0.33f, wide * 0.42f, 0.030f, wide * 0.42f, 10, 16) } } }
        }
    }
}
internal fun crumbColour(s: Species): FloatArray? = when (s) { Species.PUP -> rgb(0xE3A65C); Species.CAT -> rgb(0xF59A78); Species.PEN -> rgb(0xA9C8DE); Species.TIG -> rgb(0xC98044); Species.DRA -> rgb(0xD04A58); Species.BAN -> rgb(0xFFFBF0); else -> null }

/** Un brin de laine : un anneau d'axe vertical, à la hauteur [h]. */
private fun MB.strand(c: Float, h: Float, r: Float) {
    val rows = 41; val cols = 8; val p = FloatArray(rows * cols * 3); val uv = FloatArray(rows * cols * 2); val ref = FloatArray(p.size)
    for (i in 0 until rows) for (j in 0 until cols) { val a = i * 2f * PI.toFloat() / (rows - 1); val e = j * 2f * PI.toFloat() / (cols - 1); val o = (i * cols + j) * 3; val q = cos(e); ref[o] = cos(a) * q; ref[o + 1] = sin(e); ref[o + 2] = sin(a) * q; p[o] = cos(a) * (c + r * q); p[o + 1] = h + r * sin(e); p[o + 2] = sin(a) * (c + r * q) }
    grid(rows, cols, p, uv, ref, null, true)
}

/** La balle, la pelote des félins, le caillou du manchot. */
internal fun plaything(b: MB, s: Species, all: Boolean = FRIENDS_NEW): SMesh? {
    val r = Toy.RADIUS; if (!all && s != Species.PUP && s != Species.CAT) return null
    when (s) {
        Species.PEN -> { val slate = rgb(0x7F93A6); val pale = rgb(0xC3CFD8); val vein = rgb(0xF3F0E6)
            b.mat(0.20f) { b.pebble(0f, 0f, 0f, r * 0.98f, r * 0.86f, r, 40, 56, 2.1f) { x, y, z -> val w = sin(x * 5f + 2f * sin(z * 4f)) + 0.6f * sin(y * 9f + z * 3f); b.paintMix(slate, pale, 0.45f + 0.28f * w); if (abs(x * 0.7f + y - 0.25f + 0.08f * sin(z * 6f)) < 0.055f) b.paint(vein) } } }
        Species.PUP, Species.TRI, Species.DIP, Species.DRA -> { val teal = rgb(0x2FA79C); val linen = rgb(0xFFF1D6); val coral = rgb(0xEE6B55)
            b.mat(0.12f) { b.pebble(0f, 0f, 0f, r, r, r, 48, 64, 2f) { _, y, _ -> b.paint(if (abs(y) < 0.17f) coral else if (abs(y) < 0.30f) linen else teal) } } }
        Species.CAT, Species.TIG -> { val wool = rgb(0xB8527F); val lit = rgb(0xD97FA4); val deep = rgb(0x84365E); val rnd = java.util.Random(4)
            b.mat(0.02f) { b.paint(deep); b.pebble(0f, 0f, 0f, r * 0.93f, r * 0.93f, r * 0.93f, 20, 28, 2f)
                // des tours de laine, par paquets de quatre brins
                for (k in 0 until 13) { b.push(); b.rotate(rnd.nextFloat() * 360f, 0f, 1f, 0f); b.rotate(rnd.nextFloat() * 180f, 1f, 0f, 0f)
                    for (q in 0..3) { val h = (q - 1.5f) * 0.0165f + (rnd.nextFloat() - 0.5f) * 0.03f; val c = sqrt(max(0f, (r - 0.007f) * (r - 0.007f) - h * h)); b.paintMix(wool, lit, 0.15f + 0.7f * rnd.nextFloat()); b.strand(c, h, 0.0088f) }
                    b.pop() } } }
        Species.BAN -> return null
    }
    return b.build().also { b.clear() }
}
