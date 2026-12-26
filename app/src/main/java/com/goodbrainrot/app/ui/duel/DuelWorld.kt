package com.goodbrainrot.app.ui.duel

import com.goodbrainrot.app.ui.forest.puffy
import com.goodbrainrot.app.ui.forest.rope
import com.goodbrainrot.app.ui.forest.starEdge
import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.garden.SN
import com.goodbrainrot.app.ui.garden.SV
import com.goodbrainrot.app.ui.garden.sstep
import com.goodbrainrot.app.ui.toy.brick
import com.goodbrainrot.app.ui.toy.drum
import com.goodbrainrot.app.ui.toy.paint
import com.goodbrainrot.app.ui.toy.paintMix
import com.goodbrainrot.app.ui.toy.pebble
import com.goodbrainrot.app.ui.toy.rgb
import com.goodbrainrot.app.ui.toy.turned
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val TAU = 6.2831855f

/** Souplesse (à partir de la hauteur [from], [per] par mètre) et lumière propre des sommets ajoutés par [block]. */
private inline fun MB.stuff(from: Float = 99f, per: Float = 0f, glow: Float = 0f, block: () -> Unit) {
    val s = nv; block()
    for (k in s until nv) { v[k * SV + 6] = max(0f, v[k * SV + 1] - from) * per; v[k * SV + 7] = glow }
}
/** Vernis des sommets ajoutés (personnages). */
private inline fun MB.shine(gloss: Float, glow: Float = 0f, block: () -> Unit) { val s = nv; block(); for (k in s until nv) { v[k * SV + 6] = gloss; v[k * SV + 7] = glow } }

/** Relief commun aux deux mondes : une prairie douce devant, des collines au fond ; le chemin est un peu creusé. */
internal fun duelPath(z: Float): Float = 0.55f * sin(z * 0.42f + 0.6f) + 0.10f * z * sin(z * 0.13f)
internal fun duelGround(x: Float, z: Float): Float {
    val far = sstep(-3.5f, -15f, z)
    val roll = (SN.vn(x * 0.28f + 40f, z * 0.28f + 40f, 5) - 0.5f) * 0.55f
    val hills = (SN.vn(x * 0.17f + 11f, z * 0.13f + 23f, 9) * 0.75f + 0.25f * SN.vn(x * 0.4f + 3f, z * 0.3f + 60f, 11)) * 3.1f * far
    val side = 0.05f * abs(x).pow(1.5f) * sstep(4f, -4f, z)
    val dip = 0.10f * sstep(0.95f, 0.30f, abs(x - duelPath(z)))
    return roll + hills + side - dip
}

/** Un des deux mondes : ses maillages, sa lumière, ses lampes. */
internal class DuelLand(val night: Boolean) {
    val solid = ArrayList<SMesh>()
    /** Herbe et fleurs du premier plan : dessinées, mais sans ombre portée. */
    val grass = ArrayList<SMesh>()
    val vane: SMesh; val balloon: SMesh; val clouds = ArrayList<SMesh>()
    val vaneAt = FloatArray(3)
    val keyDir = norm(if (night) floatArrayOf(-0.42f, 0.66f, 0.50f) else floatArrayOf(-0.62f, 0.58f, 0.46f))
    val keyCol = if (night) floatArrayOf(0.62f, 0.78f, 1.42f) else floatArrayOf(3.25f, 2.55f, 1.78f)
    val sky = if (night) floatArrayOf(0.30f, 0.32f, 0.72f) else floatArrayOf(0.60f, 0.70f, 0.92f)
    val ground = if (night) floatArrayOf(0.14f, 0.13f, 0.28f) else floatArrayOf(0.36f, 0.34f, 0.20f)
    val fog = if (night) floatArrayOf(0.30f, 0.24f, 0.56f) else floatArrayOf(1.05f, 0.92f, 0.78f)
    /** Quatre lampes au plus : place et portée (0 = éteinte), couleur. */
    val lampPos = FloatArray(16); val lampCol = FloatArray(12)
    /** D'où montent les lucioles (nuit) ou les graines de pissenlit (jour). */
    val motes = FloatArray(3 * 14)

    private val b = MB(); private val rng = Random(if (night) 71 else 33)
    private fun r(a: Float, z: Float) = a + rng.nextFloat() * (z - a)
    private fun take(block: () -> Unit): SMesh { b.clear(); block(); return b.build() }
    private fun lamp(i: Int, x: Float, y: Float, z: Float, reach: Float, c: FloatArray) { lampPos[i * 4] = x; lampPos[i * 4 + 1] = y; lampPos[i * 4 + 2] = z; lampPos[i * 4 + 3] = reach; for (k in 0..2) lampCol[i * 3 + k] = c[k] }

    init {
        solid.add(take { terrain() })
        solid.add(take { ridges() })
        solid.add(take { if (night) firs() else trees() })
        solid.add(take { if (night) mushroomHouse() else mill() })
        solid.add(take { bits() })
        vane = if (night) take { lanternString() } else take { sails() }
        balloon = take { if (night) lanternKite() else balloon() }
        grass.add(take { tufts(1500, 5.4f, -7f) })
        grass.add(take { if (night) bells() else sunflowers() })
        for (k in 0..3) clouds.add(take { cloud(k) })
        for (k in 0 until 14) { val x = r(-3.4f, 3.4f); val z = r(-6f, 3.6f); motes[k * 3] = x; motes[k * 3 + 1] = duelGround(x, z) + r(0.4f, 1.9f); motes[k * 3 + 2] = z }
    }

    private fun terrain() {
        val rows = 74; val cols = 57; val n = rows * cols
        val p = FloatArray(n * 3); val uv = FloatArray(n * 2); val ref = FloatArray(n * 3); val cl = FloatArray(n * 4)
        val lit = if (night) rgb(0x5E9C8E) else rgb(0xA9CF5C); val deep = if (night) rgb(0x3C6F7E) else rgb(0x6FAE48); val dry = if (night) rgb(0x7C86B8) else rgb(0xD9D06A)
        val path = if (night) rgb(0x9C92C4) else rgb(0xF0D3A0); val edge = if (night) rgb(0x55608F) else rgb(0xC09A63)
        for (i in 0 until rows) for (j in 0 until cols) {
            val t = i / (rows - 1f); val z = 8.5f - 27f * t.pow(1.25f); val u = (j / (cols - 1f) - 0.5f) * 2f; val x = duelPath(z) * (1f - u * u) + (0.30f * u + 0.70f * u * u * u) * (6.5f + 11f * t); val k = i * cols + j
            p[k * 3] = x; p[k * 3 + 1] = duelGround(x, z); p[k * 3 + 2] = z; ref[k * 3 + 1] = 1f
            val m = SN.fbm3(x * 0.45f, 3f, z * 0.45f, 3, 4); val d = abs(x - duelPath(z)) + (SN.vn(x * 1.7f + 50f, z * 1.7f + 50f, 8) - 0.5f) * 0.30f
            val c = FloatArray(3) { q -> var v = deep[q] + (lit[q] - deep[q]) * sstep(0.34f, 0.62f, m); v += (dry[q] - v) * 0.55f * sstep(0.60f, 0.74f, m)
                val on = sstep(0.62f, 0.46f, d) * sstep(-13f, -8f, z); v += (edge[q] - v) * 0.55f * sstep(0.86f, 0.62f, d) * sstep(-13f, -8f, z); v + (path[q] - v) * on }
            for (q in 0..2) cl[k * 4 + q] = c[q]; cl[k * 4 + 3] = 1f
        }
        b.grid(rows, cols, p, uv, ref, cl, false)
        for (k in 0 until b.nv) { b.v[k * SV + 6] = 0f; b.v[k * SV + 7] = 0f }
    }
    /** Deux rangs de collines lointaines, déjà dans la brume. */
    private fun ridges() = b.stuff {
        val a = if (night) rgb(0x4E6296) else rgb(0x9CC47A); val c = if (night) rgb(0x5A5C9E) else rgb(0xB7CFA0)
        for (k in 0 until 7) { b.paint(a, r(0.94f, 1.06f)); b.pebble((k - 3) * 6.2f + r(-1f, 1f), -1.5f, -21f + r(-1f, 1f), r(4.2f, 5.6f), r(3.6f, 5.0f), 3f, 14, 24, 2f) }
        for (k in 0 until 6) { b.paint(c, r(0.95f, 1.05f)); b.pebble((k - 2.5f) * 8.6f + r(-1.5f, 1.5f), -1.5f, -29f, r(6f, 8f), r(5.4f, 7.4f), 3f, 14, 24, 2f) }
    }

    /** Places des arbres : des deux côtés, le milieu reste dégagé ; (x, z, taille). */
    private val woods get() = if (night) listOf(-3.0f to -2.6f, -4.1f to -4.4f, -2.7f to -6.4f, -5.2f to -6.6f, -4.2f to -9f, 4.4f to -3.0f, 5.4f to -6.2f, 4.0f to -9.6f, 0.9f to -11f, -1.6f to -11.5f, 2.4f to -12.5f, -6.4f to -9.5f, 6.6f to -9.8f)
        else listOf(-3.1f to -2.4f, -4.4f to -5.0f, -2.9f to -7.2f, 4.5f to -2.9f, 5.2f to -6.4f, 3.9f to -9.8f, -5.6f to -9.0f, -1.3f to -11.6f, 1.5f to -12.2f, 6.4f to -10.4f)
    private fun trees() {
        val greens = listOf(rgb(0x7DBB4A), rgb(0x5FA548), rgb(0xA6C94E), rgb(0xF2A6B4), rgb(0x6DB266), rgb(0xF0B453))
        for ((i, w) in woods.withIndex()) { val (x, z) = w; val y = duelGround(x, z); val s = r(0.86f, 1.22f); val g = greens[i % greens.size]
            b.push(); b.translate(x, y, z); b.scale(s)
            b.stuff(y + 0.9f, 0.10f) { b.paint(rgb(0x9A6A44)); b.rope(floatArrayOf(0f, -0.1f, 0f, 0.05f, 0.5f, 0f, -0.02f, 1.2f, 0f), 0.15f, 0.10f, 12, 5)
                for (k in 0 until 6) { val a = k * 2.4f + i; val rr = if (k == 0) 0f else r(0.36f, 0.50f); val q = r(0.44f, 0.60f) * (if (k == 0) 1.25f else 1f); val h = 1.55f + (if (k == 0) 0.30f else r(-0.20f, 0.45f))
                    b.pebble(cos(a) * rr, h, sin(a) * rr, q, q * 0.92f, q, 14, 20, 2.1f) { _, dy, _ -> b.paint(g, r(0.965f, 1.035f) * (0.90f + 0.14f * dy), 0.55f + 0.45f * sstep(-0.9f, 0.3f, dy)) } } }
            b.pop() }
    }
    private fun firs() {
        val greens = listOf(rgb(0x3E7F7C), rgb(0x356A7A), rgb(0x4E8F82))
        for ((i, w) in woods.withIndex()) { val (x, z) = w; val y = duelGround(x, z); val s = r(0.95f, 1.40f); val g = greens[i % 3]; val tip = rgb(0xA9C8DC)
            b.push(); b.translate(x, y, z); b.scale(s); b.rotate(r(-3f, 3f), 0f, 0f, 1f)
            b.stuff(y + 0.8f, 0.05f) { b.paint(rgb(0x6E5470)); b.drum(0f, -0.1f, 0f, 0.13f, 0.6f, 0.03f, 14)
                for (k in 0 until 4) { val h = 0.36f + k * 0.50f; val rad = 0.86f - k * 0.18f; b.push(); b.translate(0f, h, 0f); b.rotate(k * 41f + i * 30f, 0f, 1f, 0f)
                    // jupe en feutrine, le bord un peu festonné
                    val ys = floatArrayOf(0.05f, 0f, 0.05f, 0.30f, 0.62f, 0.86f); val rs = floatArrayOf(0f, rad * 0.93f, rad, rad * 0.60f, rad * 0.24f, 0f)
                    b.lathe(ys, rs, 34, { u, v -> 1f + 0.05f * sin(u * TAU * 9f) * sstep(0.75f, 0.35f, v) }, { _, v -> b.paintMix(g, tip, 0.42f * sstep(0.46f, 0.52f, v) * sstep(0.66f, 0.54f, v), 0.42f + 0.58f * sstep(0.30f, 0.55f, v)) }); b.pop() } }
            b.pop() }
    }

    private fun mill() {
        val x = 2.35f; val z = -5.4f; val y = duelGround(x, z); vaneAt[0] = x - 0.22f; vaneAt[1] = y + 2.42f; vaneAt[2] = z + 0.92f
        b.push(); b.translate(x, y - 0.1f, z); b.rotate(-14f, 0f, 1f, 0f)
        b.stuff { val wall = rgb(0xFBF0DC); val low = rgb(0xE7CFA8)
            b.turned(floatArrayOf(0f, 0.02f, 0.30f, 1.1f, 2.0f, 2.25f, 2.27f), floatArrayOf(0f, 0.92f, 0.90f, 0.76f, 0.62f, 0.58f, 0f), 40, 30) { _, v -> b.paintMix(low, wall, sstep(0.22f, 0.42f, v), 0.6f + 0.4f * sstep(0.2f, 0.45f, v)) }
            val roof = rgb(0xE8694A); val hem = rgb(0xC94C38)
            b.push(); b.translate(0f, 2.18f, 0f); b.turned(floatArrayOf(0f, -0.04f, 0.04f, 0.42f, 0.84f, 0.98f), floatArrayOf(0.2f, 0.80f, 0.84f, 0.52f, 0.13f, 0f), 40, 30) { _, v -> b.paintMix(hem, roof, sstep(0.36f, 0.46f, v)) }; b.pop()
            b.paint(rgb(0x8A5A3C)); b.push(); b.translate(0f, 0.42f, 0.86f); b.rotate(-6f, 1f, 0f, 0f); b.pebble(0f, 0f, 0f, 0.26f, 0.44f, 0.07f, 18, 22, 3f); b.paint(rgb(0xF4C64C)); b.pebble(0.14f, 0f, 0.075f, 0.035f, 0.035f, 0.03f, 8, 10); b.pop()
            for ((a, h) in listOf(-34f to 1.30f, 40f to 1.15f)) { b.push(); b.rotate(a, 0f, 1f, 0f); b.translate(0f, h, 0.745f - 0.05f * h); b.paint(rgb(0xD9B27C)); b.pebble(0f, 0f, 0f, 0.20f, 0.20f, 0.06f, 14, 20, 2f); b.paint(rgb(0x6FA8C8)); b.pebble(0f, 0f, 0.035f, 0.14f, 0.14f, 0.05f, 14, 20, 2f); b.pop() }
            b.paint(rgb(0x9A6A44)); b.push(); b.translate(0f, 2.50f, 0.55f); b.rotate(90f, 1f, 0f, 0f); b.drum(0f, 0f, 0f, 0.08f, 0.45f, 0.02f, 14); b.pop() }
        b.pop()
        fence(-2.0f, 0.2f, -3.2f, 5)
    }
    private fun sails() = b.stuff {
        b.paint(rgb(0x8A5A3C)); b.pebble(0f, 0f, 0f, 0.15f, 0.15f, 0.12f, 12, 16)
        for (k in 0 until 4) { b.push(); b.rotate(k * 90f + 20f, 0f, 0f, 1f); b.paint(rgb(0xA9784E)); b.brick(0f, 0.78f, 0f, 0.035f, 0.78f, 0.03f, 0.02f)
            b.paint(if (k % 2 == 0) rgb(0xFFF3DD) else rgb(0xF6BE5B)); b.brick(0.19f, 0.95f, 0.015f, 0.16f, 0.52f, 0.02f, 0.02f); b.paint(rgb(0xA9784E)); for (q in 0..2) b.brick(0.19f, 0.58f + q * 0.36f, 0.04f, 0.17f, 0.014f, 0.012f, 0.008f); b.pop() }
    }
    private fun mushroomHouse() {
        val x = 2.45f; val z = -5.0f; val y = duelGround(x, z); val cap = rgb(0xA05CC0); val dark = rgb(0x6E3F9A); val cream = rgb(0xE9DDF2)
        b.push(); b.translate(x, y - 0.1f, z); b.rotate(-16f, 0f, 1f, 0f)
        b.stuff { b.turned(floatArrayOf(0f, 0.02f, 0.35f, 1.0f, 1.5f, 1.52f), floatArrayOf(0f, 0.96f, 0.88f, 0.70f, 0.66f, 0f), 40, 26) { _, v -> b.paint(cream, 0.86f + 0.14f * v, 0.6f + 0.4f * sstep(0.2f, 0.5f, v)) }
            b.push(); b.translate(0f, 1.32f, 0f); b.turned(floatArrayOf(0.10f, 0.02f, 0.0f, 0.12f, 0.62f, 1.12f, 1.36f), floatArrayOf(0.5f, 1.15f, 1.45f, 1.54f, 1.32f, 0.70f, 0f), 48, 40) { _, v -> b.paintMix(dark, cap, sstep(0.40f, 0.56f, v), 0.45f + 0.55f * sstep(0.28f, 0.50f, v)) }
            b.paint(rgb(0xF3E7FA)); for (k in 0 until 9) { val a = k * 2.4f; val h = 0.36f + (k % 3) * 0.30f; val rad = 1.50f * sqrt(max(0f, 1f - (h / 1.40f).pow(2))); b.push(); b.translate(cos(a) * rad, h, sin(a) * rad); b.pebble(0f, 0f, 0f, 0.17f, 0.14f, 0.17f, 10, 14, 2f); b.pop() }
            b.pop()
            b.paint(rgb(0x6B4A6E)); b.push(); b.translate(-0.10f, 0.44f, 0.84f); b.rotate(-8f, 1f, 0f, 0f); b.pebble(0f, 0f, 0f, 0.27f, 0.46f, 0.07f, 18, 22, 3f); b.pop()
            b.paint(rgb(0x8A6A5E)); b.drum(0.55f, 2.2f, -0.35f, 0.13f, 0.62f, 0.03f, 16) }
        // les fenêtres sont allumées
        b.stuff(glow = 1.5f) { b.paint(rgb(0xFFC766)); for ((a, h) in listOf(36f to 0.92f, -44f to 0.98f)) { b.push(); b.rotate(a, 0f, 1f, 0f); b.translate(0f, h, 0.715f); b.pebble(0f, 0f, 0f, 0.17f, 0.19f, 0.05f, 14, 20, 2.6f); b.pop() } ; b.push(); b.translate(-0.10f, 0.62f, 0.90f); b.pebble(0f, 0f, 0f, 0.08f, 0.08f, 0.03f, 10, 14); b.pop() }
        b.pop()
        lamp(0, x - 0.1f, y + 0.95f, z + 1.75f, 0.55f, floatArrayOf(3.2f, 1.75f, 0.62f))
        // deux poteaux, une guirlande de lampions en travers du fond
        val ax = -2.15f; val az = -3.6f; val bx = 1.0f; val bz = -6.4f
        b.stuff { b.paint(rgb(0x7A5C74)); for ((px, pz) in listOf(ax to az, bx to bz)) { val g = duelGround(px, pz); b.rope(floatArrayOf(px, g - 0.1f, pz, px + 0.03f, g + 1f, pz, px, g + 1.95f, pz), 0.065f, 0.045f, 10, 5) } }
        fence(-2.0f, 1.2f, -2.2f, 4)
    }
    /** Le fil et ses lampions (points lumineux) : un seul maillage qui se balance avec la brise. */
    private fun lanternString() {
        val ax = -2.15f; val az = -3.6f; val bx = 1.0f; val bz = -6.4f; val ya = duelGround(ax, az) + 1.9f; val yb = duelGround(bx, bz) + 1.9f
        fun at(t: Float) = floatArrayOf(ax + (bx - ax) * t, ya + (yb - ya) * t - 0.55f * 4f * t * (1f - t), az + (bz - az) * t)
        b.stuff { b.paint(rgb(0x4A3A5C)); b.rope(FloatArray(27) { at((it / 3) / 8f)[it % 3] }, 0.014f, 0.014f, 6, 4) }
        val cols = listOf(0xFFB04A, 0xFF7E6B, 0xFFD36A, 0xF58AC0, 0xFFB04A)
        for (k in 0 until 5) { val p = at((k + 0.6f) / 5.2f); b.stuff(glow = 1.25f) { b.paint(rgb(cols[k].toLong())); b.pebble(p[0], p[1] - 0.17f, p[2], 0.13f, 0.155f, 0.13f, 14, 18, 2.1f) }; b.stuff { b.paint(rgb(0x5A4468)); b.drum(p[0], p[1] - 0.05f, p[2], 0.05f, 0.05f, 0.01f, 10) }
            if (k == 1 || k == 3) lamp(1 + k / 2, p[0], p[1] - 0.2f, p[2] + 0.2f, 0.85f, floatArrayOf(1.9f, 1.0f, 0.42f)) }
    }
    private fun fence(z0: Float, z1: Float, x: Float, n: Int) = b.stuff {
        val wood = if (night) rgb(0x8A7298) else rgb(0xE9D6B2)
        for (k in 0 until n) { val z = z0 + (z1 - z0) * k / (n - 1f); val px = x + 0.25f * sin(z); val y = duelGround(px, z); b.paint(wood, r(0.94f, 1.04f)); b.pebble(px, y + 0.27f, z, 0.075f, 0.38f, 0.075f, 12, 14, 3f)
            if (k > 0) { val zb = z0 + (z1 - z0) * (k - 1) / (n - 1f); val pb = x + 0.25f * sin(zb); val yb = duelGround(pb, zb); for (h in floatArrayOf(0.20f, 0.44f)) b.rope(floatArrayOf(pb, yb + h, zb, (pb + px) / 2, (y + yb) / 2 + h + 0.015f, (z + zb) / 2, px, y + h, z), 0.032f, 0.032f, 8, 4) } }
    }

    /** Cailloux, champignons, buissons. */
    private fun bits() {
        for (k in 0 until 16) { val z = r(-7f, 3.4f); var x = r(-4.6f, 4.6f); if (abs(x - duelPath(z)) < 1.05f) x = duelPath(z) + 1.15f * (if (k % 2 == 0) 1f else -1f); val y = duelGround(x, z); val s = r(0.10f, 0.23f)
            when (k % 4) {
                0 -> b.stuff { b.paint(if (night) rgb(0x7E86B4) else rgb(0xCFC3AE), r(0.92f, 1.05f)); b.pebble(x, y + s * 0.3f, z, s * 1.3f, s * 0.9f, s, 12, 16, 2.3f) }
                1, 2 -> { b.stuff { b.paint(rgb(0xF6EBDA)); b.pebble(x, y + s * 0.6f, z, s * 0.34f, s * 0.85f, s * 0.34f, 10, 12) }
                    b.stuff(glow = if (night) 0.55f else 0f) { b.paint(if (night) rgb(0x7CE0D8) else rgb(0xE8604A)); b.push(); b.translate(x, y + s * 1.1f, z); b.turned(floatArrayOf(0.02f, 0f, 0.3f, 0.75f, 0.9f).map { it * s }.toFloatArray(), floatArrayOf(0.2f, 1.0f, 0.98f, 0.5f, 0f).map { it * s }.toFloatArray(), 20, 12); b.pop() } }
                else -> b.stuff(y, 0.12f) { val g = if (night) rgb(0x47857F) else rgb(0x86B94E); for (q in 0 until 4) { val a = q * 1.7f; b.pebble(x + cos(a) * s, y + s * 0.8f, z + sin(a) * s, s * 1.2f, s * 1.2f, s * 1.2f, 12, 16, 2.1f) { _, dy, _ -> b.paint(g, 0.90f + 0.12f * dy, 0.5f + 0.5f * sstep(-0.8f, 0.3f, dy)) } } }
            } }
    }

    /** Touffes d'herbe : trois brins de feutrine chacune, clairsemées sur le chemin, denses près du joueur. */
    private fun tufts(n: Int, z0: Float, z1: Float) {
        val a = if (night) rgb(0x5FA08E) else rgb(0xB9D765); val c = if (night) rgb(0x3A6C78) else rgb(0x74B24A); val tip = if (night) rgb(0x9CC9C0) else rgb(0xE6E98A)
        for (k in 0 until n) { val z = z0 + (z1 - z0) * rng.nextFloat().pow(0.8f); val x = r(-1f, 1f) * (3.0f + (5.4f - z) * 0.36f); if (abs(x - duelPath(z)) < 0.66f) continue
            val y = duelGround(x, z) - 0.02f; val t = rng.nextFloat(); val s = r(0.10f, 0.24f) * (1f + 0.35f * sstep(1f, 5f, z))
            for (q in 0 until 3) { val an = r(0f, TAU); val lean = r(0.10f, 0.55f) * s; val wx = cos(an + 1.57f) * s * 0.16f; val wz = sin(an + 1.57f) * s * 0.16f; val h = s * r(0.75f, 1.15f); val nx = cos(an) * 0.35f; val nz = sin(an) * 0.35f + 0.25f
                fun p(u: Float, side: Float, col: FloatArray, col2: FloatArray, m: Float, ao: Float): Int { b.paintMix(col, col2, m, ao); val w = side * (1f - u * u); return b.vtx(x + cos(an) * lean * u * u + wx * w, y + h * u, z + sin(an) * lean * u * u + wz * w, nx, 0.9f, nz, u * u * 0.9f * h * 3f, 0f) }
                val i0 = p(0f, -1f, c, a, t, 0.55f); val i1 = p(0f, 1f, c, a, t, 0.55f); val i2 = p(0.55f, -1f, a, tip, 0.1f + 0.2f * t, 0.9f); val i3 = p(0.55f, 1f, a, tip, 0.1f + 0.2f * t, 0.9f); val i4 = p(1f, 0f, a, tip, 0.6f, 1f)
                b.tri(i0, i1, i3); b.tri(i0, i3, i2); b.tri(i2, i3, i4) } }
    }
    /** Premier plan du jour : trois tournesols à gauche, des tulipes à droite. */
    private fun sunflowers() {
        for ((x, z, h) in listOf(Triple(-2.30f, 2.6f, 1.45f), Triple(-1.85f, 3.7f, 1.05f), Triple(-2.75f, 1.6f, 1.75f))) { val y = duelGround(x, z)
            b.stuff(y, 0.16f) { b.paint(rgb(0x5FA045)); b.rope(floatArrayOf(x, y - 0.1f, z, x + 0.05f, y + h * 0.5f, z, x, y + h, z), 0.045f, 0.035f, 10, 6)
                for (s in intArrayOf(-1, 1)) { b.push(); b.translate(x + s * 0.03f, y + h * (0.42f + 0.10f * s), z); b.rotate(-s * 62f, 0f, 0f, 1f); b.paint(rgb(0x7DBB4A)); b.pebble(0f, 0.20f, 0f, 0.10f, 0.22f, 0.03f, 12, 14, 1.8f); b.pop() }
                b.push(); b.translate(x, y + h, z + 0.05f); b.rotate(-10f, 1f, 0f, 0f); for (k in 0 until 14) { b.push(); b.rotate(k * 360f / 14f, 0f, 0f, 1f); b.paint(if (k % 2 == 0) rgb(0xFFC53A) else rgb(0xF9AE2B)); b.pebble(0f, 0.31f, if (k % 2 == 0) 0f else -0.02f, 0.075f, 0.16f, 0.025f, 10, 12, 1.8f); b.pop() }
                b.paint(rgb(0x7A4A2E)); b.pebble(0f, 0f, 0.02f, 0.21f, 0.21f, 0.09f, 16, 22, 2.2f); b.pop() } }
        for ((k, p) in listOf(2.1f to 3.5f, 2.55f to 2.7f, 1.75f to 4.1f, 2.95f to 3.4f).withIndex()) { val (x, z) = p; val y = duelGround(x, z); val h = 0.62f + 0.12f * (k % 3); val c = listOf(rgb(0xF07A8A), rgb(0xFF9A5C), rgb(0xE86A9A), rgb(0xFFC0A8))[k]
            b.stuff(y, 0.22f) { b.paint(rgb(0x63A84C)); b.rope(floatArrayOf(x, y - 0.1f, z, x + 0.03f, y + h * 0.5f, z, x, y + h, z), 0.03f, 0.026f, 8, 5); b.push(); b.translate(x, y + h, z)
                for (q in 0 until 4) { b.push(); b.rotate(q * 90f + 20f, 0f, 1f, 0f); b.paint(c, if (q % 2 == 0) 1f else 0.93f); b.pebble(0f, 0.12f, 0.055f, 0.10f, 0.17f, 0.055f, 12, 14, 1.9f, 0.35f); b.pop() }; b.pop() } }
    }
    /** Premier plan de la nuit : des clochettes qui éclairent un peu. */
    private fun bells() {
        for ((k, p) in listOf(-2.25f to 2.9f, -1.85f to 3.8f, -2.75f to 1.8f, 2.2f to 3.4f, 2.7f to 2.4f, 1.85f to 4.1f).withIndex()) { val (x, z) = p; val y = duelGround(x, z); val h = 0.95f + 0.22f * (k % 3); val s = if (x < 0) 1f else -1f; val c = if (k % 2 == 0) rgb(0x8FB8FF) else rgb(0xC79CFF)
            b.stuff(y, 0.18f) { b.paint(rgb(0x3F7F78)); b.rope(floatArrayOf(x, y - 0.1f, z, x, y + h * 0.6f, z, x + s * 0.12f, y + h * 0.98f, z, x + s * 0.34f, y + h, z, x + s * 0.44f, y + h * 0.88f, z), 0.034f, 0.018f, 10, 6) }
            for ((q, g) in listOf(0.44f to 0.88f, 0.26f to 0.92f).withIndex()) { val bs = if (q == 0) 0.17f else 0.13f; val s0 = b.nv; b.push(); b.translate(x + s * g.first, y + h * g.second - bs * 1.2f, z)
                b.lathe(floatArrayOf(0f, -0.02f, 0.25f, 0.75f, 1.05f, 1.15f).map { it * bs }.toFloatArray(), floatArrayOf(0.85f, 1.0f, 0.74f, 0.62f, 0.36f, 0f).map { it * bs }.toFloatArray(), 24, { u, v -> 1f + 0.09f * cos(u * TAU * 5f) * sstep(0.7f, 0.1f, v) }, { _, v -> b.paintMix(rgb(0xF4F0FF), c, sstep(0.05f, 0.55f, v)) })
                for (j in s0 until b.nv) { b.v[j * SV + 6] = max(0f, b.v[j * SV + 1] - y) * 0.18f; b.v[j * SV + 7] = 0.42f }; b.pop() } }
        lamp(3, -2.2f, duelGround(-2.2f, 2.9f) + 0.7f, 2.9f, 1.6f, floatArrayOf(0.45f, 0.55f, 1.25f))
    }

    private fun cloud(k: Int) = b.stuff {
        val a = if (night) rgb(0x8E8AC6) else rgb(0xFFF8EC); val low = if (night) rgb(0x5E5CA0) else rgb(0xF3D9C4); val n = 5 + k % 2; val rr = Random(90 + k)
        for (q in 0 until n) { val t = q / (n - 1f) * 2f - 1f; val s = (0.62f - 0.30f * t * t) * (0.86f + 0.28f * rr.nextFloat())
            b.pebble(t * 1.15f, s * 0.42f, (rr.nextFloat() - 0.5f) * 0.3f, s * 1.05f, s * 0.86f, s * 0.8f, 16, 22, 2.1f) { _, dy, _ -> b.paintMix(low, a, sstep(-0.75f, 0.15f, dy), 0.80f + 0.20f * sstep(-0.9f, 0f, dy)) } }
        b.paintMix(low, a, 0.4f); b.pebble(0f, 0.02f, 0f, 1.35f, 0.20f, 0.42f, 12, 26, 2.4f)
    }
    private fun balloon() = b.stuff {
        val c = listOf(rgb(0xF07A5A), rgb(0xFFF1D6), rgb(0xF6B84C), rgb(0xFFF1D6), rgb(0x5FB4B0), rgb(0xFFF1D6))
        b.turned(floatArrayOf(-0.72f, -0.66f, -0.30f, 0.12f, 0.50f, 0.66f), floatArrayOf(0.08f, 0.13f, 0.42f, 0.60f, 0.40f, 0f), 48, 30) { u, v -> b.paint(c[(u * 11.999f).toInt() % 6], 1f, 0.7f + 0.3f * v) }
        b.paint(rgb(0xB07A48)); b.pebble(0f, -1.02f, 0f, 0.13f, 0.10f, 0.13f, 12, 16, 3f); b.paint(rgb(0x7A5838)); for (k in 0 until 4) { val a = k * 1.571f + 0.78f; b.rope(floatArrayOf(cos(a) * 0.11f, -0.95f, sin(a) * 0.11f, cos(a) * 0.11f, -0.82f, sin(a) * 0.11f, cos(a) * 0.12f, -0.68f, sin(a) * 0.12f), 0.009f, 0.009f, 5, 3) }
    }
    /** La nuit : une lanterne volante. */
    private fun lanternKite() {
        b.stuff(glow = 1.15f) { b.turned(floatArrayOf(-0.40f, -0.38f, 0.10f, 0.42f, 0.50f), floatArrayOf(0f, 0.24f, 0.36f, 0.24f, 0f), 30, 20) { _, v -> b.paintMix(rgb(0xFFD27A), rgb(0xF08A50), v) } }
        b.stuff { b.paint(rgb(0x8A4A48)); b.push(); b.translate(0f, -0.40f, 0f); b.turned(floatArrayOf(-0.03f, -0.02f, 0.02f, 0.03f), floatArrayOf(0.20f, 0.25f, 0.25f, 0.2f), 26, 8); b.pop() }
    }

    companion object { fun norm(a: FloatArray): FloatArray { val l = sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]); return FloatArray(3) { a[it] / l } } }
}

/** Les deux champions, en feutrine : le Soleil et sa couronne de rayons, la Lune et son bonnet. Rayon du corps : 1. */
internal class DuelCast {
    private val b = MB()
    private fun take(block: () -> Unit): SMesh { b.clear(); block(); return b.build() }
    val sun: SMesh; val rays: SMesh; val moon: SMesh; val cap: SMesh; val sunSeat: SMesh; val moonSeat: SMesh
    val sunHand: SMesh; val moonHand: SMesh; val eye: SMesh; val joy: SMesh; val squeeze: SMesh; val smile: SMesh; val open: SMesh; val ooh: SMesh; val brow: SMesh
    val cup: SMesh; val medal: SMesh

    /** Avancée du visage au point (x, y) du corps. */
    fun surf(x: Float, y: Float): Float = 0.86f * sqrt(max(0.02f, 1f - x * x - y * y))

    init {
        val blush = rgb(0xFF7A6A); val ink = rgb(0x2A1A22)
        fun cheek(x: Float, y: Float, z: Float): Float { val d = sqrt((abs(x) - 0.56f).pow(2) + (y + 0.20f).pow(2) + (z - 0.78f).pow(2)); return 1f - sstep(0.05f, 0.24f, d) }
        sun = take { b.shine(0f) { val hi = rgb(0xFFD84E); val lo = rgb(0xF79A2C)
            b.pebble(0f, 0f, 0f, 1f, 0.97f, 0.86f, 40, 52, 2.12f) { x, y, z -> b.paintMix(lo, hi, sstep(-0.95f, 0.25f, y), 0.70f + 0.30f * sstep(-1f, -0.3f, y)); val k = cheek(x, y, z) * 0.72f; if (k > 0f) b.paintMix(floatArrayOf(b.cr, b.cg, b.cb), blush, k, b.ca) } } }
        rays = take { b.shine(0f) { for (k in 0 until 14) { b.push(); b.rotate(k * 360f / 14f, 0f, 0f, 1f); val big = k % 2 == 0
            b.pebble(0f, if (big) 1.16f else 1.09f, -0.12f, if (big) 0.21f else 0.17f, if (big) 0.36f else 0.25f, 0.13f, 14, 18, 2.0f, 0.62f) { _, dy, _ -> b.paintMix(rgb(0xF2852A), if (big) rgb(0xFFC23A) else rgb(0xFFDD78), sstep(-0.6f, 0.7f, dy), 0.55f + 0.45f * sstep(-0.7f, 0.1f, dy)) }; b.pop() } } }
        moon = take { b.shine(0f) { val hi = rgb(0xF3F1FF); val lo = rgb(0x9FA6E6); val hole = rgb(0xBFC2EE)
            val spots = listOf(floatArrayOf(-0.62f, 0.42f, 0.62f, 0.20f), floatArrayOf(0.74f, -0.42f, 0.50f, 0.17f), floatArrayOf(-0.42f, -0.72f, 0.52f, 0.15f), floatArrayOf(0.86f, 0.20f, 0.42f, 0.13f), floatArrayOf(-0.88f, -0.08f, 0.42f, 0.11f))
            b.pebble(0f, 0f, 0f, 1f, 0.97f, 0.86f, 48, 64, 2.12f) { x, y, z -> b.paintMix(lo, hi, sstep(-1.0f, 0.15f, y - x * 0.25f), 0.70f + 0.30f * sstep(-1f, -0.3f, y))
                for (s in spots) { val d = sqrt((x - s[0]).pow(2) + (y - s[1]).pow(2) + (z - s[2]).pow(2)); val k = 1f - sstep(s[3] * 0.80f, s[3], d); if (k > 0f) b.paintMix(floatArrayOf(b.cr, b.cg, b.cb), hole, k * 0.85f, b.ca) }
                val k = cheek(x, y, z) * 0.62f; if (k > 0f) b.paintMix(floatArrayOf(b.cr, b.cg, b.cb), rgb(0xFF8FA6), k, b.ca) } } }
        // bonnet rayé qui retombe sur le côté, revers de laine, étoile au bout
        cap = take {
            b.shine(0f) { val s0 = b.nv; b.rope(floatArrayOf(0f, 0.42f, -0.04f, 0.02f, 0.80f, -0.05f, 0.16f, 1.14f, -0.04f, 0.50f, 1.34f, 0f, 0.92f, 1.26f, 0.05f, 1.20f, 0.96f, 0.08f), 0.90f, 0.10f, 34, 9)
                val rows = (b.nv - s0) / 35; val c1 = rgb(0x5C6BD8); val c2 = rgb(0x8E9BF2)
                for (i in 0 until rows) { val t = i / (rows - 1f); val m = sstep(-0.25f, 0.25f, sin(t * TAU * 3.6f)); for (j in 0 until 35) { val o = (s0 + i * 35 + j) * SV; for (q in 0..2) b.v[o + 8 + q] = c1[q] + (c2[q] - c1[q]) * m } } }
            b.shine(0f) { b.paint(rgb(0xF6F2FF)); for (k in 0 until 26) { val a = k * TAU / 26f; b.pebble(cos(a) * 0.86f, 0.52f + 0.05f * cos(a) - 0.05f * sin(a), sin(a) * 0.76f - 0.02f, 0.165f, 0.165f, 0.165f, 10, 12, 2f) } }
            b.shine(0f, 0.25f) { b.paint(rgb(0xFFD65A)); b.push(); b.translate(1.22f, 0.80f, 0.12f); b.rotate(-14f, 0f, 0f, 1f); b.puffy(0.12f, 50, 6, starEdge(0.27f, 0.60f)); b.pop() } }
        fun seat(a: FloatArray, low: FloatArray) = take { b.shine(0f) { for ((k, s) in floatArrayOf(0.42f, 0.55f, 0.66f, 0.55f, 0.42f).withIndex()) { val x = (k - 2) * 0.54f; b.pebble(x, -1.02f - abs(k - 2) * 0.03f, -0.10f + 0.14f * (k % 2), s, s * 0.72f, s * 0.8f, 18, 24, 2.1f) { _, dy, _ -> b.paintMix(low, a, sstep(-0.8f, 0.2f, dy)) } } } }
        sunSeat = seat(rgb(0xFFF6E8), rgb(0xF0CDB4)); moonSeat = seat(rgb(0xB9B6EA), rgb(0x7472BC))
        fun hand(c: FloatArray) = take { b.shine(0f) { b.paint(c); b.pebble(0f, 0f, 0f, 0.235f, 0.25f, 0.20f, 16, 20, 2.1f); b.pebble(-0.17f, 0.10f, 0.06f, 0.085f, 0.13f, 0.085f, 12, 14, 2f) } }
        sunHand = hand(rgb(0xFFB63A)); moonHand = hand(rgb(0xCFD0FA))
        eye = take { b.shine(0.85f) { b.paint(ink); b.pebble(0f, 0f, 0f, 0.135f, 0.185f, 0.06f, 18, 24, 2.1f) }; b.shine(0f, 0.6f) { b.paint(rgb(0xFFFFFF)); b.pebble(-0.04f, 0.075f, 0.052f, 0.048f, 0.055f, 0.016f, 10, 14); b.pebble(0.045f, -0.075f, 0.052f, 0.022f, 0.025f, 0.012f, 8, 10) } }
        fun line(p: FloatArray, r: Float) = take { b.shine(0.15f) { b.paint(ink); b.rope(p, r, r, 12, 5) } }
        joy = line(FloatArray(27) { i -> val a = PI.toFloat() * (0.06f + 0.88f * (i / 3) / 8f); when (i % 3) { 0 -> cos(a) * 0.15f; 1 -> sin(a) * 0.14f - 0.05f; else -> 0.03f } }, 0.036f)
        squeeze = line(floatArrayOf(0.12f, 0.12f, 0.02f, 0f, 0.06f, 0.03f, -0.10f, 0f, 0.03f, 0f, -0.06f, 0.03f, 0.12f, -0.12f, 0.02f), 0.036f)
        smile = line(FloatArray(27) { i -> val x = ((i / 3) / 8f - 0.5f) * 2f; when (i % 3) { 0 -> x * 0.20f; 1 -> -0.10f * (1f - x * x); else -> 0.02f - 0.03f * x * x } }, 0.030f)
        open = take { val lip = rgb(0x8E2A35); val deep = rgb(0x4E1420)
            // demi-lune : haut presque droit, bas rond ; la langue au fond
            b.shine(0.12f) { b.paintMix(lip, deep, 0.45f); b.puffy(0.035f, 48, 5) { u -> val a = u * TAU; cos(a) * 0.25f to (if (sin(a) > 0f) sin(a) * 0.05f else sin(a) * 0.27f) } }
            b.shine(0.15f) { b.paint(rgb(0xFF7F86)); b.push(); b.translate(0f, -0.165f, 0.030f); b.puffy(0.020f, 36, 4) { u -> val a = u * TAU; cos(a) * 0.135f to sin(a) * 0.075f }; b.pop() } }
        ooh = take { b.shine(0.12f) { b.paint(rgb(0x5E1A28)); b.pebble(0f, -0.06f, 0f, 0.105f, 0.13f, 0.035f, 14, 20) } }
        brow = take { b.shine(0f) { b.paint(rgb(0x7A4A3A)); b.rope(floatArrayOf(-0.12f, -0.015f, 0f, 0f, 0.025f, 0.02f, 0.12f, -0.015f, 0f), 0.034f, 0.034f, 10, 5) } }
        cup = take { val g = rgb(0xF6B93A); val hi = rgb(0xFFDC7A); val dk = rgb(0xC97F22)
            b.shine(0.35f) { b.turned(floatArrayOf(-0.62f, -0.60f, -0.52f, -0.44f, -0.20f, -0.02f, 0.22f, 0.60f, 0.66f, 0.62f, 0.20f, 0.02f), floatArrayOf(0f, 0.34f, 0.34f, 0.14f, 0.09f, 0.24f, 0.46f, 0.54f, 0.50f, 0.46f, 0.34f, 0f), 48, 60) { _, v -> b.paintMix(dk, hi, sstep(0.05f, 0.62f, v)) }
                b.paint(g); for (s in intArrayOf(-1, 1)) b.rope(floatArrayOf(s * 0.48f, 0.50f, 0f, s * 0.74f, 0.52f, 0f, s * 0.80f, 0.28f, 0f, s * 0.60f, 0.08f, 0f, s * 0.36f, 0.06f, 0f), 0.055f, 0.045f, 12, 6)
                b.paint(rgb(0x8A5A3C)); b.push(); b.translate(0f, -0.76f, 0f); b.brick(0f, 0f, 0f, 0.36f, 0.14f, 0.30f, 0.05f); b.pop() }
            b.shine(0.1f, 0.12f) { b.paint(rgb(0xFFF6DC)); b.push(); b.translate(0f, 0.30f, 0.50f); b.rotate(-10f, 1f, 0f, 0f); b.puffy(0.045f, 46, 5, starEdge(0.20f, 0.58f)); b.pop() } }
        medal = take {
            b.shine(0f) { for (s in intArrayOf(-1, 1)) { b.push(); b.translate(s * 0.13f, 0.42f, -0.02f); b.rotate(-s * 20f, 0f, 0f, 1f); b.paint(if (s < 0) rgb(0xEE6A6A) else rgb(0x5C9BEA)); b.brick(0f, 0f, 0f, 0.12f, 0.34f, 0.03f, 0.02f); b.pop() } }
            b.shine(0.32f) { b.push(); b.translate(0f, -0.12f, 0.04f); b.paint(rgb(0xE9A23A)); b.puffy(0.09f, 60, 6) { u -> val r = 0.43f + 0.022f * cos(u * TAU * 14f); cos(u * TAU) * r to sin(u * TAU) * r }; b.paint(rgb(0xFFD774)); b.translate(0f, 0f, 0.045f); b.puffy(0.07f, 48, 6) { u -> cos(u * TAU) * 0.33f to sin(u * TAU) * 0.33f }; b.pop() }
            b.shine(0.1f, 0.12f) { b.paint(rgb(0xFFF8E4)); b.push(); b.translate(0f, -0.12f, 0.13f); b.puffy(0.05f, 46, 5, starEdge(0.22f, 0.58f)); b.pop() } }
    }
}
