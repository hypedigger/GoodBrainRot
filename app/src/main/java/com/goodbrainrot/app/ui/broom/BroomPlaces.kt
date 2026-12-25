package com.goodbrainrot.app.ui.broom

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

// ===========================================================================
// « Balai volant » — les cinq lieux : leur lumière ([Moods]), leur décor, leurs obstacles et leur surprise ([Sets]).
// 0 la bibliothèque, 1 les couloirs aux escaliers qui bougent, 2 la cave aux potions, 3 la forêt qui s'allume, 4 le ciel.
// ===========================================================================

/** Lumière et air de chaque lieu. */
internal object Moods {
    private fun of(key: FloatArray, keyC: FloatArray, sky: FloatArray, gnd: FloatArray, fogA: FloatArray, fogB: FloatArray, fogP: FloatArray, moon: FloatArray, moonC: FloatArray, rim: FloatArray, win: FloatArray, stars: FloatArray, hero: FloatArray) = Mood(*(key + keyC + sky + gnd + fogA + fogB + fogP + moon + moonC + rim + win + stars + hero))
    private fun f(vararg a: Float) = a
    private val LIBRARY = of(f(-0.45f, 0.75f, 0.62f), f(1.10f, 1.45f, 2.30f), f(0.17f, 0.19f, 0.32f), f(0.17f, 0.11f, 0.09f), f(0.060f, 0.060f, 0.105f), f(0.030f, 0.042f, 0.095f), f(11f, 0.024f, 0.10f, 0.2f), f(0.4f, 0.5f, -0.8f, 1f), f(0.25f, 0.35f, 0.6f), f(0.30f, 0.42f, 0.75f), f(1f, 7f, 3.2f), f(0f, 0f), f(1.10f, 0.93f, 0.74f))
    private val HALLS = of(f(-0.40f, 0.72f, 0.66f), f(1.05f, 1.45f, 2.50f), f(0.17f, 0.21f, 0.38f), f(0.13f, 0.11f, 0.13f), f(0.058f, 0.072f, 0.140f), f(0.026f, 0.040f, 0.105f), f(12f, 0.024f, 0.22f, 0.3f), f(0.4f, 0.5f, -0.8f, 1f), f(0.28f, 0.42f, 0.75f), f(0.32f, 0.46f, 0.85f), f(1f, 8f, 3.2f), f(0f, 0f), f(1.10f, 0.94f, 0.76f))
    private val CELLAR = of(f(-0.35f, 0.80f, 0.62f), f(0.78f, 0.70f, 0.78f), f(0.12f, 0.12f, 0.17f), f(0.12f, 0.085f, 0.06f), f(0.060f, 0.078f, 0.066f), f(0.046f, 0.036f, 0.052f), f(11f, 0.026f, 0.30f, 0.4f), f(0.4f, 0.5f, -0.8f, 0.3f), f(0.20f, 0.35f, 0.25f), f(0.34f, 0.58f, 0.46f), f(0f, 7f, 3.2f), f(0f, 0f), f(1.12f, 0.92f, 0.72f))
    private val FOREST = of(f(-0.45f, 0.74f, 0.50f), f(0.85f, 1.35f, 2.05f), f(0.13f, 0.22f, 0.31f), f(0.07f, 0.13f, 0.11f), f(0.044f, 0.112f, 0.138f), f(0.018f, 0.042f, 0.092f), f(10f, 0.030f, 0.42f, 0.4f), f(0.6f, 0.3f, -0.74f, 1f), f(0.34f, 0.58f, 0.74f), f(0.30f, 0.62f, 0.74f), f(0f, 7f, 3.2f), f(0.8f, 0.085f), f(1.06f, 0.96f, 0.82f))
    private val SKY = of(f(0.20f, 0.72f, 0.66f), f(0.95f, 1.15f, 1.75f), f(0.17f, 0.23f, 0.46f), f(0.15f, 0.17f, 0.36f), f(0.055f, 0.085f, 0.215f), f(0.012f, 0.022f, 0.080f), f(16f, 0.016f, 0.30f, 0.2f), f(0.6f, 0.3f, -0.74f, 1f), f(0.26f, 0.32f, 0.50f), f(0.46f, 0.62f, 1.0f), f(0f, 7f, 3.2f), f(1f, 0.125f), f(1.08f, 0.98f, 0.86f))
    val ALL = arrayOf(LIBRARY, HALLS, CELLAR, FOREST, SKY)
    /** De combien le décor recule derrière le vol : à l'intérieur les murs sont près, dehors l'air suffit ; et son flou. */
    private val BACK = floatArrayOf(1f, 0.85f, 0.85f, 0.60f, 0.15f); private val BLUR = floatArrayOf(0.32f, 0.28f, 0.30f, 0.22f, 0.08f)
    fun at(c: BroomCourse, x: Float, s: Shot) {
        val g = c.mode.seg; val n = floor(x / g).toInt(); val t = x - n * g; val here = Math.floorMod(max(0, n), 5); val other = if (n < 1 && t < 7f) here else if (t < 7f) Math.floorMod(n - 1, 5) else if (t > g - 7f) Math.floorMod(n + 1, 5) else here
        val k = if (t < 7f) 1f - step01(-7f, 7f, t) else if (t > g - 7f) step01(-7f, 7f, t - g) else 0f; ALL[here].mix(ALL[other], k, s.mood); s.back = lerp(BACK[here], BACK[other], k); s.far = 0.010f + 0.025f * min(1f, s.back * 1.2f); s.backBlur = lerp(BLUR[here], BLUR[other], k)
    }
}

/** Le décor de chaque lieu, travée par travée. */
internal object Sets {
    private val LOW = arrayOf(arrayOf(Props.pile1, Props.pile2, Props.pile1), arrayOf(Halls.spiral, Halls.lampPost, Halls.spiral), arrayOf(Halls.barrels, Halls.flask, Halls.flask), arrayOf(Wilds.shroom1, Wilds.shroom2, Wilds.shroom1), arrayOf(Wilds.spire, Wilds.spire, Wilds.spire))
    private val HIGH = arrayOf(arrayOf(Props.chandelier, Props.bundle, Props.bundle), arrayOf(Halls.bell, Halls.cage, Halls.cage), arrayOf(Halls.pans, Halls.herbs, Halls.pipe), arrayOf(Wilds.vine, Wilds.root, Wilds.vine), arrayOf(Wilds.islet, Wilds.lampions, Wilds.lampions))
    fun obstacle(place: Int, low: Boolean, seed: Int): Kind = (if (low) LOW else HIGH)[place][(rnd(seed, 7) * 2.999f).toInt()]
    fun turnOf(place: Int, low: Boolean) = if (place == 4) 0.5f else if (low) 0.8f else 0.5f
    /** La lumière que porte un obstacle : flammes, globe, fiole, champignon… */
    fun obstacleLights(g: BroomStage, s: Shot, k: Kind, x: Float, y: Float, yaw: Float, t: Float, seed: Int) {
        val c = cs(yaw); val d = sn(yaw)
        when (k) {
            Props.chandelier -> { val f = Props.FLAMES; for (i in 0 until 12) { val a = f[i * 3]; val b = f[i * 3 + 2]; g.flame(s, x + a * c + b * d, y + f[i * 3 + 1], -a * d + b * c, 0.85f, i + seed * 0.3f) }; s.light(x, y + 0.7f, 0.4f, 9f, 8.0f, 4.2f, 1.6f) }
            Halls.lampPost -> { s.spark(Shot.HALO, x, y - 0.42f, 0.1f, 1.9f, 0xFFB050, 0.34f); s.light(x, y - 0.1f, 0.9f, 8f, 7.0f, 4.0f, 1.7f) }
            Halls.cage -> { g.flame(s, x, y + 0.92f, 0f, 1.1f, seed * 0.3f); g.flame(s, x + 0.17f * c + 0.10f * d, y + 0.72f, 0.10f * c - 0.17f * d, 0.8f, seed * 0.5f); s.light(x, y + 0.9f, 0.5f, 7.5f, 7.0f, 3.7f, 1.4f) }
            Halls.flask -> { s.spark(Shot.HALO, x, y - 1.6f, 0.2f, 2.0f, 0x58E090, 0.26f); s.light(x, y - 1.4f, 1.1f, 6.5f, 1.0f, 4.6f, 2.0f); for (i in 0..3) { val u = (t * 0.35f + i * 0.25f + rnd(seed, i)) % 1f; s.spark(Shot.BUBBLE, x + 0.22f * sn(t * 2f + i * 2f), y + 0.1f + 1.6f * u, 0.1f, 0.10f + 0.06f * rnd(seed, i + 5), 0x8CF0B0, 0.9f * (1f - u)) } }
            Wilds.shroom1, Wilds.shroom2 -> { val fx = Wilds.lean(y); val h = ((y - 1.0f) / 1.95f).coerceIn(0.35f, 1f); s.put(Wilds.foot, x + fx * c, -0.24f, -fx * d, 1f, yaw, stretch = h); s.light(x, y - 1.35f, 0.9f, 6f, 2.9f, 1.7f, 0.75f); s.spark(Shot.HALO, x, y - 1.0f, 0.2f, 1.5f, 0xFFB868, 0.20f) }
            Wilds.vine -> { s.light(x, y + 0.6f, 0.6f, 6f, 4.6f, 2.8f, 1.0f); s.spark(Shot.HALO, x, y + 0.4f, 0.2f, 1.4f, 0xFFC060, 0.26f) }
            Wilds.lampions -> { s.light(x, y + 1.2f, 0.9f, 7f, 5.2f, 2.9f, 1.3f); s.spark(Shot.HALO, x, y + 1.4f, 0f, 2.4f, 0xFF9A50, 0.22f) }
            Wilds.spire -> { s.light(x - 0.1f, y - 1.1f, 1.2f, 4.5f, 4.2f, 2.3f, 0.9f); for (i in 0..3) { val u = (t * 0.16f + i * 0.25f + rnd(seed, 9)) % 1f; s.spark(Shot.SMOKE, x + 0.15f + 0.9f * u, y + 0.1f + 1.5f * u, -0.1f, 0.16f + 0.5f * u, 0xB8C2E0, 0.20f * sn(u * PIF)) } }
            else -> Unit
        }
    }
    /** Remplit de [a] à [b] le lieu [place] qui commence à [s0]. */
    fun fill(g: BroomStage, s: Shot, place: Int, a: Float, b: Float, s0: Float, x: Float, t: Float) { from = s0; end = s0 + g.flight.course.mode.seg; when (place) { 0 -> library(g, s, a, b, s0, x, t); 1 -> halls(g, s, a, b, s0, x, t); 2 -> cellar(g, s, a, b, s0, x, t); 3 -> forest(g, s, a, b, s0, x, t); else -> sky(g, s, a, b, s0, x, t) } }
    /** Le seuil entre deux lieux : une arche de pierre ; dedans, un mur la porte. */
    fun gate(s: Shot, to: Int, x: Float) { if (to == 4) { s.put(Halls.ruin, x, 0f, 0f); return }; if (to == 0) { s.put(Halls.front, x - 0.02f, 0f, 0f); s.light(x - 4.6f, 11f, -12f, 11f, 3.4f, 4.6f, 8.0f); s.light(x - 1.5f, 6.8f, -7.6f, 5.5f, 7.5f, 3.9f, 1.4f); s.light(x - 1.5f, 11.4f, 2.4f, 5f, 5f, 2.6f, 1.0f) }; s.put(Halls.gate, x, 0f, 0f); if (to != 3) s.put(Halls.wall, x + 0.42f, 0f, -10.2f, 1f, PIF / 2f); if (to != 0) s.put(Halls.wall, x - 0.42f, 0f, -10.2f, 1f, -PIF / 2f) }
    /** Où en est la surprise du lieu, de 0 à 1, [lead] mètres avant et [after] après sa zone ; hors de là, -1. */
    private fun part(g: BroomStage, x: Float, s0: Float, lead: Float, after: Float): Float { val c = g.flight.course; val at = s0 + c.mode.seg * 0.70f; val k = (x - at + lead) / (c.surpriseLong + lead + after); return if (k <= 0f || k >= 1f) -1f else k }

    // ------------------------------------------------------------------ les couloirs
    private fun halls(g: BroomStage, s: Shot, a: Float, b: Float, s0: Float, x: Float, t: Float) {
        slabs(a, b) { cx, d -> s.put(Halls.flags, cx, d, 0f); if (d == 0f) s.put(Props.rug, cx, 0f, 0f, tint = 0xA8B4FF) }
        every(a, b, 9.2f) { i, c0 -> val cx = c0 - 0.7f; for (e in 0..1) s.put(Halls.wall, c0 - 2.3f, 10.7f * e, -9.6f, 0.7667f); s.put(Props.window, cx + 3f, 0f, -9.6f); s.put(Halls.wall, cx + 3f, 10.7f, -9.62f, 0.7667f); for (k in 0..1) s.beam(cx + 2.5f + k, 9f, -9.4f, 0.6f, cx + 0.8f + k * 1.2f, 0.2f, -3.0f, 1.7f, 0x9CC0FF, 0.52f); s.light(cx + 3f, 6f, -7.6f, 6.5f, 0.6f, 1.0f, 2.1f); s.light(cx - 2.6f, 4.9f, -7.0f, 9.5f, 15f, 7.4f, 2.6f)
            for (e in -1..1) { val h = 1.2f - 0.25f * abs(e); s.put(Props.candleBig, cx - 2.6f + 0.42f * e, 3.7f, -8.2f + 0.12f * abs(e), h); g.flame(s, cx - 2.6f + 0.42f * e, 3.7f + 0.68f * h, -8.2f + 0.12f * abs(e), 1.3f, i * 0.7f + e) }; s.spark(Shot.HALO, cx - 2.6f, 4.8f, -8.0f, 3.4f, 0xFF9A40, 0.34f) }
        every(a, b, 9.2f) { _, cx -> s.put(Halls.pillar, cx - 4.6f, 0f, -4.3f); s.put(Halls.vault, cx, 0f, -4.3f) }
        // les escaliers flottent entre les piliers et changent de cap d'un quart de tour, chacun à son heure
        every(a, b, 5.4f) { i, cx -> run { val u = t * 0.16f + rnd(i, 71); val n = floor(u); val yaw = (n + step01(0.62f, 1f, u - n)) * PIF / 2f + 0.35f; val up = Math.floorMod(i, 2) == 0; val y = (if (up) 7.6f else 2.9f) + 1.1f * rnd(i, 72) + 0.22f * sn(t * 0.7f + i * 1.9f); val z = -6.6f + 0.7f * rnd(i, 73); s.put(if (Math.floorMod(i, 3) == 0) Halls.stairsLong else Halls.stairs, cx, y, z, 0.92f, yaw); s.light(cx + 0.6f, y + 1.5f, z + 1.5f, 5.5f, 4.4f, 2.3f, 0.9f) } }
        // les bougies flottent par nappes, bien derrière le vol
        every(a, b, 1.55f) { i, cx -> val y = 5.4f + 4.8f * rnd(i, 74) + 0.16f * sn(t * 0.9f + i * 2.1f); val z = -3.0f - 2.6f * rnd(i, 75); s.put(Props.candle, cx, y, z, 0.9f); g.flame(s, cx, y + 0.44f, z, 0.85f, i * 0.37f); if (Math.floorMod(i, 4) == 0) s.light(cx, y + 0.7f, z + 0.3f, 7.5f, 8.6f, 4.3f, 1.5f) }
        every(a, b, 5f) { i, cx -> val z = if (rnd(i, 76) < 0.5f) 2.0f + 0.5f * rnd(i, 77) else -2.2f; val k = Math.floorMod(i, 4); if (k == 1) s.put(Props.heap, cx, 0f, z, 1f, 6.28f * rnd(i, 78)); if (k == 1 || k == 3) { for (j in 0..2) { val px = cx + 0.7f + 0.26f * j; val pz = z + 0.22f * (j % 2); val h = 0.9f - 0.2f * j; s.put(Props.candleBig, px, 0f, pz, h); g.flame(s, px, 0.70f * h, pz, 0.9f * h, i + j * 0.3f) }; s.light(cx + 0.9f, 1.2f, z + 0.3f, 6.5f, 10f, 5.0f, 1.8f); s.spark(Shot.HALO, cx + 0.9f, 0.9f, z, 2.2f, 0xFF9A40, 0.26f) } }
        dust(s, x, t, 0xC8D4FF, 60, 0.45f)
        // la surprise : les escaliers s'assemblent en une grande roue qui tourne comme une horloge
        val k = part(g, x, s0, 7f, 3f); if (k < 0f) return; val hold = step01(0f, 0.28f, k) * (1f - step01(0.88f, 1f, k)); val bx = x + lerp(3.0f, 5.6f, step01(0.1f, 1f, k)); val by = 5.3f; val bz = -3.9f; val turn = t * 0.55f; val rr = 4.55f
        for (i in 0 until 8) { val w = step01(0f, 1f, (hold * 1.5f - 0.5f * i / 7f).coerceIn(0f, 1f)); val th = turn + i * PIF / 4f; val hx = x - 4f + 17f * rnd(i, 81); val hy = 1.5f + 8f * rnd(i, 82); Frame3.euler(0.5f * (1f - w), (th + PIF / 2f - 0.528f) * w, 0.16f * w, q); s.put(Halls.stairs, lerp(hx, bx + cs(th) * rr, w), lerp(hy, by + sn(th) * rr, w), lerp(-7f, bz, w), 0.76f, q[0], q[1], q[2], q[3], 0xFFFFFF, 1f, 0f, 0f, fade = min(1f, hold * 6f)) }
        for (i in 0 until 12) { val th = -turn * 0.8f + i * PIF / 6f; val w = step01(0.3f, 1f, hold); val px = bx + cs(th) * 2.7f * w; val py = by + sn(th) * 2.7f * w; s.put(Props.candle, px, py - 0.4f, bz, w); g.flame(s, px, py + 0.04f, bz, 0.95f * w, i * 0.4f) }; s.light(bx, by, bz + 1.6f, 9f, 9f * hold, 4.8f * hold, 1.9f * hold); s.light(bx + 3f, by + 2f, bz + 1.8f, 7f, 5f * hold, 2.7f * hold, 1.1f * hold); s.light(bx - 3f, by - 2f, bz + 1.8f, 7f, 5f * hold, 2.7f * hold, 1.1f * hold); s.spark(Shot.HALO, bx, by, bz - 0.5f, 4.6f, 0xFFB860, 0.20f * hold)
        for (i in 0 until 30) { val u = (t * 0.3f + rnd(i, 83)) % 1f; val th = turn * 1.4f + i * 0.21f * 6.283f; s.spark(Shot.SPARK, bx + cs(th) * (3f + 2.4f * u), by + sn(th) * (3f + 2.4f * u), bz + 0.6f, 0.13f * (1f - u), 0xFFD890, hold * (1f - u)) }
    }

    // ------------------------------------------------------------------ la cave aux potions
    private fun cellar(g: BroomStage, s: Shot, a: Float, b: Float, s0: Float, x: Float, t: Float) {
        val k = part(g, x, s0, 3f, 3f); val fete = if (k < 0f) 0f else step01(0f, 0.12f, k) * (1f - step01(0.85f, 1f, k))
        slabs(a, b) { cx, d -> s.put(Halls.flags, cx, d, 0f, tint = 0xC09A82); s.put(Props.ceiling, cx, 11.2f - d, 0f) }
        every(a, b, CELL_W) { i, cx -> s.put(Halls.cellar, cx, 0f, -4.6f, CELL_W / 6f)
            val c = Halls.POTION[Math.floorMod(i * 3, Halls.POTION.size)]; val m = 0.55f + 0.15f * sn(t * 0.8f + i) + 2.4f * fete * (0.5f + 0.5f * sn(t * 5f - i * 1.3f)); val cr = ((c shr 16) and 255) / 255f; val cg = ((c shr 8) and 255) / 255f; val cb = (c and 255) / 255f; s.light(cx, 2.4f, -3.3f, 5f, 3.4f * cr * cr * m, 3.4f * cg * cg * m, 3.4f * cb * cb * m); s.light(cx, 6.8f, -3.3f, 5f, 2.8f * cg * m, 2.8f * cr * cr * m, 2.8f * cb * m)
            when (Math.floorMod(i, 4)) {
                0 -> { s.put(Halls.cauldron, cx + 0.4f, 0f, -2.7f, 0.95f, 0.7f * i); s.light(cx + 0.4f, 2.3f, -2.4f, 5.5f, 1.4f, 5.0f, 1.7f); s.light(cx + 0.4f, 0.4f, -1.4f, 3.5f, 5f, 1.9f, 0.4f); s.spark(Shot.HALO, cx + 0.4f, 1.8f, -2.4f, 1.9f, 0x70F090, 0.22f); steam(s, cx + 0.4f, 1.7f, -2.6f, t, i, 0x9CE0A8) }
                1 -> { s.put(Halls.keg, cx - 1.0f, 0f, -3.0f, 1f, 0.15f); s.put(Halls.keg, cx + 0.3f, 0f, -3.0f, 1f, -0.1f); s.put(Halls.keg, cx - 0.35f, 1.12f, -3.0f, 1f, 0.05f); s.put(Props.candleBig, cx + 1.3f, 0f, -2.4f, 1.1f); g.flame(s, cx + 1.3f, 0.78f, -2.4f, 1.1f, i * 0.4f); s.light(cx + 1.2f, 1.3f, -1.9f, 5f, 5.4f, 2.8f, 1.0f) }
                2 -> { s.put(Halls.barrels, cx - 0.7f, 2.32f, -3.1f, 1f, i * 1f); s.put(Halls.barrels, cx + 0.7f, 1.16f, -2.9f, 1f, i * 2f); s.put(Props.candleBig, cx + 0.7f, 1.16f, -2.9f); g.flame(s, cx + 0.7f, 1.80f, -2.9f, 1f, i * 0.4f); s.light(cx + 0.7f, 2.3f, -2.3f, 6f, 6.4f, 3.3f, 1.2f) }
                else -> { s.put(Props.heap, cx, 0f, 2.1f, 1f, i * 1.3f); s.put(Props.candleBig, cx + 1f, 0f, 2.0f, 0.9f); g.flame(s, cx + 1f, 0.62f, 2.0f, 0.9f, i * 0.7f); s.light(cx + 1f, 1f, 2.2f, 4.5f, 4f, 2.1f, 0.8f); s.put(Halls.cauldron, cx + 0.2f, 0f, -2.8f, 0.7f, 1.1f * i); s.light(cx + 0.2f, 1.7f, -2.4f, 4.5f, 1.2f, 3.8f, 1.5f); steam(s, cx + 0.2f, 1.2f, -2.7f, t, i, 0x9CE0A8) }
            }
            // des bougies hautes, contre le mur
            val y = 9.2f + 0.8f * rnd(i, 86) + 0.1f * sn(t + i); s.put(Props.candle, cx + 2.9f, y, -3.6f, 0.9f); g.flame(s, cx + 2.9f, y + 0.44f, -3.6f, 0.85f, i * 0.3f); s.light(cx + 2.9f, y - 0.6f, -2.9f, 7f, 6.6f, 3.4f, 1.2f) }
        // des bulles de couleur montent un peu partout ; bien plus pendant la fête du chaudron
        val n = 16 + (44 * fete).toInt(); for (i in 0 until n) { val px = x - 5f + ((rnd(i, 87) * 24f - x) % 24f + 24f) % 24f; if (px < a || px > b) continue; val u = (t * (0.07f + 0.07f * rnd(i, 88)) * (1f + 0.6f * (i % 3)) + rnd(i, 89)) % 1f; s.spark(Shot.BUBBLE, px + 0.25f * sn(t * 1.3f + i), 0.4f + 10f * u, -2.4f + (if (i >= 16) 4.4f else 0.6f) * rnd(i, 90), 0.10f + 0.24f * rnd(i, 91) * rnd(i, 92), PASTEL[i % PASTEL.size], 0.9f * sn(u * PIF)) }
        dust(s, x, t, 0xFFD9A0, 40, 0.4f)
        // la surprise : le plus grand chaudron de la cave souffle une bulle qui emporte le balai
        val at = s0 + g.flight.course.mode.seg * 0.70f; if (at > x - 11f && at < x + 40f) { s.put(Halls.cauldron, at + 0.6f, 0f, 0.1f, 1.45f, 0.4f); s.light(at + 0.6f, 3.4f, 0.8f, 8f, 2.0f, 8.0f, 2.8f); s.light(at + 0.6f, 0.4f, 1.6f, 4f, 6f, 2.2f, 0.4f); s.spark(Shot.HALO, at + 0.6f, 2.9f, 0.2f, 3.0f, 0x70F090, 0.30f); steam(s, at + 0.6f, 2.7f, 0f, t, 5, 0xA0F0B0); steam(s, at + 0.3f, 2.7f, 0.1f, t + 1.7f, 8, 0xA0F0B0) }
    }
    private const val CELL_W = 6.1333f
    private val PASTEL = intArrayOf(0x9FF0B0, 0xF0A8D0, 0x9AD0FF, 0xFFD890, 0xC8A8FF)
    private fun steam(s: Shot, x: Float, y: Float, z: Float, t: Float, sd: Int, rgb: Int) { for (i in 0..4) { val u = (t * 0.17f + i * 0.2f + rnd(sd, 85)) % 1f; s.spark(Shot.SMOKE, x + 0.35f * sn(u * 5f + i) * u, y + 2.3f * u, z, 0.4f + 0.75f * u, rgb, 0.13f * sn(u * PIF)) } }

    // ------------------------------------------------------------------ la forêt
    private fun forest(g: BroomStage, s: Shot, a: Float, b: Float, s0: Float, x: Float, t: Float) {
        // la surprise : une vague de lumière court dans la forêt, et le grand papillon nous accompagne
        val k = part(g, x, s0, 6f, 5f); val front = if (k < 0f) -99f else x - 14f + 62f * step01(0f, 0.45f, k); val out = if (k < 0f) 0f else 1f - step01(0.82f, 1f, k)
        fun lit(px: Float) = if (k < 0f) 0f else step01(front + 2f, front - 5f, px) * out
        slabs(a, b) { cx, d -> s.put(Wilds.ground, cx, d * 4f, 0f) }
        val at = s0 + g.flight.course.mode.seg * 0.70f; val way = g.flight.course.surpriseLong
        // là où vole le papillon, les arbres se reculent : aucune branche ne le croise
        every(a, b, 7.4f) { i, cx -> val px = cx + 1.6f * rnd(i, 101); val w = lit(px); val back = if (px > at - 5f && px < at + way + 15f) 3.6f else 0f; s.put(if (i and 1 == 0) Wilds.tree1 else Wilds.tree2, px, 0f, -4.7f - 0.8f * rnd(i, 102) - back, 1f, 6.28f * rnd(i, 103), glow = 0.5f * w); s.put(Wilds.leaves, px + 0.3f, 14.6f, -5.2f - 0.8f * rnd(i, 102), 1.9f, 6.28f * rnd(i, 93), phase = rnd(i, 92)); if (w > 0.02f) s.light(px, 3.2f, -3.0f, 7.5f, 0.6f * w, 4.6f * w, 4.0f * w) else s.light(px, 2.2f, -3.2f, 4f, 0.2f, 1.4f, 1.1f) }
        every(a, b, 5.6f) { i, cx -> s.put(if (i and 1 == 0) Wilds.tree2 else Wilds.tree1, cx + 2f * rnd(i, 104), 0f, -8.6f - 1.5f * rnd(i, 105), 1.1f, 6.28f * rnd(i, 106)) }
        every(a, b, 6.4f) { i, cx -> s.put(if (i and 1 == 0) Wilds.tree1 else Wilds.tree2, cx + 2f * rnd(i, 107), 0f, -14f - 3f * rnd(i, 108), 1.25f, 6.28f * rnd(i, 109)) }
        every(a, b, 3.1f) { i, cx -> s.put(Wilds.leaves, cx + rnd(i, 110), 11.2f + 1.6f * rnd(i, 111), -3.6f - 3.4f * rnd(i, 112), 1.25f + 0.4f * rnd(i, 113), 6.28f * rnd(i, 114), phase = rnd(i, 115)); s.put(Wilds.leaves, cx + 2f * rnd(i, 98), 14.2f + 1.2f * rnd(i, 97), -6.5f - 6f * rnd(i, 96), 2.0f, 6.28f * rnd(i, 95), phase = rnd(i, 94)) }
        every(a, b, 1.7f) { i, cx -> val z = if (Math.floorMod(i, 3) == 0) 1.9f + 1.2f * rnd(i, 116) else -2.0f - 1.8f * rnd(i, 116); s.put(Wilds.fern, cx + rnd(i, 117), 0f, z, 0.8f + 0.5f * rnd(i, 118), 6.28f * rnd(i, 119)) }
        every(a, b, 3.3f) { i, cx -> val z = if (Math.floorMod(i, 2) == 0) 1.7f + 0.8f * rnd(i, 120) else -2.1f - 1.4f * rnd(i, 120); val px = cx + rnd(i, 121); val w = lit(px); s.put(if (rnd(i, 129) < 0.5f) Wilds.glows else Wilds.glows2, px, 0f, z, 0.75f + 0.95f * rnd(i, 122), 6.28f * rnd(i, 123), glow = 0.9f * w); s.light(px, 0.9f, z + 0.3f, 3.6f + 1.6f * w, 0.4f, 2.4f + 3f * w, 2.0f + 2.4f * w); s.spark(Shot.HALO, px, 0.6f, z, 0.9f + 0.8f * w, 0x60F0D8, 0.16f + 0.22f * w) }
        every(a, b, 9.5f) { i, cx -> s.beam(cx + 2.4f, 13f, -7f, 0.35f, cx - 0.6f, 0f, -2.2f, 1.25f, 0x86D0F0, 0.17f + 0.04f * sn(t * 0.5f + i)) }
        // lucioles
        for (i in 0 until 46) { val px = x - 5f + ((rnd(i, 124) * 24f - x) % 24f + 24f) % 24f; if (px < a || px > b) continue; val blink = step01(0.1f, 0.7f, sn(t * (0.8f + rnd(i, 125)) + i * 2.4f)); s.spark(Shot.SPARK, px + 0.5f * sn(t * 0.6f + i), 0.7f + 7.5f * rnd(i, 126) * rnd(i, 127) + 0.4f * sn(t * 0.8f + i * 1.7f), -3.2f + 5.4f * rnd(i, 128), 0.10f, if (i % 3 == 0) 0xFFE08A else 0xA8FFC8, 0.95f * blink) }
        dust(s, x, t, 0xBFE8F0, 40, 0.35f); if (k < 0f) return
        for (i in 0 until 60) { val px = x - 6f + 26f * rnd(i, 131); val w = lit(px); val u = (t * 0.22f + rnd(i, 132)) % 1f; s.spark(Shot.SPARK, px + 0.3f * sn(u * 9f + i), 8f * u, -3.4f + 5f * rnd(i, 133), 0.14f * (1f - u), if (i % 2 == 0) 0x90FFE0 else 0xFFE8A0, w * (1f - u)) }
        val come = step01(0.12f, 0.45f, k); val go = step01(0.80f, 1f, k); val wide = BroomStage.wide(g.asp); val mx = x + lerp(-13f, 4.2f + 1.8f * wide, come) + 15f * go; val my = 7.1f - 0.9f * wide + 0.4f * sn(t * 1.3f) + 4f * go; val mz = -1.3f + 0.2f * sn(t * 0.6f); Frame3.euler(0.12f * sn(t * 0.6f), 0.16f + 0.10f * cs(t * 1.3f), 0.80f, q); s.put(Wilds.moth, mx, my, mz, 1.35f, q[0], q[1], q[2], q[3], 0xFFFFFF, 1f, 0f, 0f)
        s.light(mx, my - 1.2f, mz + 2.4f, 8f, 0.7f, 2.4f, 2.4f); s.spark(Shot.HALO, mx, my, mz - 0.8f, 4.0f, 0x70E8E0, 0.18f); for (i in 0 until 34) { val u = (t * 0.45f + rnd(i, 134)) % 1f; s.spark(Shot.SPARK, mx - 0.6f - 6.5f * u, my + 3.0f * (rnd(i, 135) - 0.5f) - 1.4f * u, mz + 2.5f * (rnd(i, 136) - 0.5f), 0.13f * (1f - u), if (i % 3 == 0) 0xFFF0B0 else 0x9CF4F0, 1f - u) }
    }

    // ------------------------------------------------------------------ le ciel
    private fun sky(g: BroomStage, s: Shot, a: Float, b: Float, s0: Float, x: Float, t: Float) {
        fun row(z: Float, y: Float, w: Float, size: Float, sd: Int, slow: Float) = every(a, b, w) { i, cx -> s.put(if (rnd(i, sd) < 0.5f) Wilds.cloud1 else Wilds.cloud2, cx + w * 0.5f * (rnd(i, sd + 1) - 0.5f), y + 0.5f * size * (rnd(i, sd + 2) - 0.5f) + 0.10f * sn(t * 0.4f + i * 1.7f + sd), z + 0.8f * size * (rnd(i, sd + 3) - 0.5f), size * (0.85f + 0.4f * rnd(i, sd + 4)), slow * (rnd(i, sd + 5) - 0.5f)) }
        row(2.6f, -1.1f, 4.4f, 1.15f, 141, 0.8f); row(-0.6f, -1.0f, 3.6f, 1.25f, 151, 0.8f); row(-4.0f, -0.6f, 4.2f, 1.7f, 161, 0.7f); row(-9f, -0.6f, 6.0f, 2.5f, 171, 0.6f); row(-16f, -0.6f, 8.0f, 3.6f, 181, 0.5f); row(-27f, -0.8f, 12f, 5.4f, 191, 0.4f)
        if (b > end - 1f) for (i in 0..8) s.put(if (i % 2 == 0) Wilds.cloud1 else Wilds.cloud2, end - 1.6f + 0.8f * rnd(i, 241), -1.0f + 0.2f * rnd(i, 242), 5.5f - 2.3f * i, 1.35f, 1.5f)
        every(a, b, 1.3f) { i, cx -> val z = 2.2f - 9f * rnd(i, 231); s.spark(Shot.SMOKE, cx + 1.5f * sn(t * 0.13f + i), -0.05f + 0.7f * rnd(i, 232) - 0.03f * z, z, 1.5f + 1.3f * rnd(i, 233), 0x8C9FD6, 0.12f) }
        every(a, b, 17f) { i, cx -> val y = 2.6f + 3.4f * rnd(i, 201) + 0.25f * sn(t * 0.5f + i); val z = -9.5f - 2f * rnd(i, 202); s.put(Wilds.village, cx + 3f * rnd(i, 203), y, z, 1.05f, 0.8f * (rnd(i, 204) - 0.5f)); s.light(cx + 3f * rnd(i, 203), y + 1.2f, z + 1.4f, 4f, 3.4f, 1.9f, 0.8f) }
        every(a, b, 23f) { i, cx -> s.put(Wilds.village, cx + 5f, 6.6f + 3f * rnd(i, 205) + 0.3f * sn(t * 0.4f + i), -21f - 4f * rnd(i, 206), 1.6f, 1.2f * (rnd(i, 207) - 0.5f)) }
        every(a, b, 13f) { i, cx -> s.put(Wilds.cloud1, cx + 6f * rnd(i, 208), 7.5f + 3f * rnd(i, 209), -13f - 8f * rnd(i, 210), 1.5f, 0.4f, stretch = 0.55f) }
        // des étoiles tombent doucement
        for (i in 0 until 26) { val px = x - 5f + ((rnd(i, 211) * 26f - x) % 26f + 26f) % 26f; if (px < a || px > b) continue; val u = (t * (0.05f + 0.05f * rnd(i, 212)) + rnd(i, 213)) % 1f; s.spark(Shot.SPARK, px - 1.5f * u, 10.5f - 10f * u, -4f + 5f * rnd(i, 214), 0.12f, if (i % 3 == 0) 0xFFE8B0 else 0xCFE0FF, 0.9f * sn(u * PIF) * (0.6f + 0.4f * sn(t * 5f + i))) }
        // la surprise : la baleine des nuages bondit devant la lune
        // elle passe en entier sur le disque, au-dessus et devant le balai : son chemin est réglé sur la direction de la lune
        val at = s0 + g.flight.course.mode.seg * 0.70f; val k = (x - at + 17f) / 32f; if (k <= 0f || k >= 1f) return
        val m = s.mood.a; val mx = m[Mood.MOON]; val my = m[Mood.MOON + 1]; val mz = m[Mood.MOON + 2]; val far = (s.eye[2] + 8.5f) / -mz; val px = s.eye[0] + mx * far; val py = s.eye[1] + my * far - 1.2f * BroomStage.wide(g.asp); val head = 0.30f * kotlin.math.atan2(mx, -mz) + 0.10f; val ch = cs(head); val sh = sn(head)
        val c = 2f * k - 1f; val way = 8.5f * (0.35f * c + 0.65f * c * c * c); val arc = 1f - c * c * c * c; val by = -5.5f + (py + 4.6f) * arc; val bx = px + way * ch; val bz = -8.5f + way * sh; val slope = kotlin.math.atan2(-4f * c * c * c * (py + 4.6f), 8.5f * (0.35f + 1.95f * c * c)); Frame3.euler(-head, slope, 0.10f + 0.08f * sn(t), q)
        s.put(Wilds.whale, bx, by, bz, 1.12f, q[0], q[1], q[2], q[3], 0xFFFFFF, 1f, 0f, 0f); s.light(bx - 1f, by + 2.0f, bz + 4.6f, 10f, 1.7f, 2.0f, 2.9f)
        for (e in 0..1) { val v = (k - (if (e == 0) 0.10f else 0.86f)) / 0.16f; if (v > 0f && v < 1f) { val o = (if (e == 0) -5.6f else 5.6f); val ex = px + o * ch; val ez = -8.5f + o * sh; for (i in 0 until 18) { val n = i * 0.349f; s.spark(Shot.SMOKE, ex + cs(n) * (1.2f + 3.6f * v), 0.6f + sn(v * PIF) * (0.8f + 2.2f * rnd(i, 221)), ez + sn(n) * 1.8f, 0.7f + 1.1f * v, 0xC8D2F4, 0.34f * (1f - v)) } } }
        val u = min(1f, arc * 1.2f)
        for (i in 0 until 44) { val w = (t * 0.5f + rnd(i, 222)) % 1f; s.spark(Shot.SPARK, bx - 4f + 7.5f * rnd(i, 223) - 2f * w, by + 1.0f - 3.6f * w, bz + 1.6f + rnd(i, 224), 0.15f * (1f - w), if (i % 2 == 0) 0xFFE9B0 else 0xBFD8FF, (1f - w) * step01(0.05f, 0.25f, u)) }
    }

    // ------------------------------------------------------------------ la bibliothèque
    /** Le début et la fin du lieu en cours de remplissage : rien ne dépasse d'un lieu dans l'autre. */
    private var from = 0f; private var end = 0f
    /** Une chose tous les [w] mètres depuis le début du lieu ; [go] reçoit un numéro qui ne revient pas ailleurs, et le milieu. */
    private inline fun every(a: Float, b: Float, w: Float, go: (Int, Float) -> Unit) { val n0 = floor(from / w).toInt() + 3; var i = max(0, floor((a - from) / w).toInt()); while (true) { val c = from + (i + 0.5f) * w; if (c - w * 0.5f > b || c + w * 0.45f > end) break; go(n0 + i, c); i++ } }
    /** Des carreaux de 8 : le dernier recouvre un peu l'avant-dernier pour finir juste, un cheveu plus bas. */
    private inline fun slabs(a: Float, b: Float, go: (Float, Float) -> Unit) { every(a, b, 8f) { _, c -> go(c, 0f) }; if (b > end - 8f && ((end - from) % 8f) > 0.1f) go(end - 4f, -0.012f) }

    private fun library(g: BroomStage, s: Shot, a: Float, b: Float, s0: Float, x: Float, t: Float) {
        slabs(a, b) { cx, d -> s.put(Props.parquet, cx, d, 0f); if (d == 0f) s.put(Props.rug, cx, 0f, 0f); s.put(Props.ceiling, cx, 13.25f - d, 0f) }
        every(a, b, Props.CASE_W) { i, cx ->
            if (Math.floorMod(i, 4) == 2) { s.put(Props.window, cx, 0f, -5.0f); s.put(if (i and 4 == 0) Props.desk else Props.globe, cx, 0f, -3.4f); for (k in 0..1) s.beam(cx - 0.5f + k, 9f, -4.8f, 0.55f, cx - 2.2f + k * 1.1f, 0.2f, -0.6f, 1.25f, 0x7FA0EA, 0.20f); s.light(cx, 6f, -3.4f, 5.5f, 0.55f, 0.85f, 1.7f) }
            else { s.put(if (i and 1 == 0) Props.case1 else Props.case2, cx, 0f, -4.6f); s.put(if (i and 1 == 0) Props.case2 else Props.case1, cx, 6.65f, -4.6f); if (Math.floorMod(i, 4) == 0) s.put(Props.ladder, cx + 0.6f, 0f, -3.55f) }
            s.put(Props.gallery, cx, 6.35f, -4.6f)
            // la vie au ras du sol, sous le vol : des livres oubliés, des bougies, et de temps en temps un chat qui dort
            val e = Math.floorMod(i, 9); val fz = if (rnd(i, 61) < 0.5f) 2.0f + 0.5f * rnd(i, 62) else -1.9f; if (e == 4) { s.put(Props.cat, cx, 0f, 2.05f, 1.1f, -1.0f, phase = 0.2f); s.put(Props.candleBig, cx + 1.0f, 0f, 1.7f, 0.9f); g.flame(s, cx + 1.0f, 0.62f, 1.7f, 0.9f, i * 0.7f); s.light(cx + 1f, 1f, 2f, 4.5f, 4f, 2.1f, 0.8f) } else if (e % 2 == 0) { s.put(Props.heap, cx + rnd(i, 63), 0f, fz, 1f, 6.28f * rnd(i, 64)); if (e == 2 || e == 6) { s.put(Props.candleBig, cx + rnd(i, 63) - 0.9f, 0f, fz + 0.1f, 0.8f); g.flame(s, cx + rnd(i, 63) - 0.9f, 0.55f, fz + 0.1f, 0.85f, i * 0.7f); s.light(cx - 0.6f, 1f, fz + 0.2f, 4.5f, 3.6f, 1.9f, 0.7f) } }
            // des bougies le long des rayons, bien derrière le vol ; peu, mais elles éclairent large
            for (k in 0..1) { val y = 2.2f + 6.6f * rnd(i * 2 + k, 1) + 0.12f * sn(t * 0.9f + i * 2f + k); val z = -3.5f + 0.5f * rnd(i * 2 + k, 2); val px = cx + (k - 0.5f) * 2.3f + rnd(i * 2 + k, 3); s.put(Props.candle, px, y, z, 0.85f); g.flame(s, px, y + 0.42f, z, 0.8f, i + k * 0.5f); if (k == 0) s.light(px, y + 0.8f, z + 0.35f, 7f, 7.6f, 3.9f, 1.4f) }
        }
        // des livres volent le long des rayons, dans le même sens que nous
        every(a, b, 7f) { i, cx -> val px = cx + 5f * sn(t * 0.25f + i * 1.7f); if (px > a && px < b) s.put(Props.flyer, px, 3f + 5f * rnd(i, 31) + 0.5f * sn(t * 1.3f + i), -3.5f + 0.4f * rnd(i, 32), 0.95f, 0.5f * cs(t * 0.25f + i * 1.7f) - 0.15f, Loom.mix(Props.BIND[Math.floorMod(i, 12)], 0xFFFFFF, 0.12f), phase = rnd(i, 33)) }
        dust(s, x, t, 0xFFD9A0, 70, 0.5f)
        bird(g, s, x, t, s0)
    }
    /** La surprise : les livres quittent les rayons et font un oiseau immense, qui nous double en battant des ailes. */
    private fun bird(g: BroomStage, s: Shot, x: Float, t: Float, s0: Float) {
        val c = g.flight.course; val at = s0 + c.mode.seg * 0.70f; val k = (x - at + 6f) / (c.surpriseLong + 8f); if (k <= 0f || k >= 1f) return
        val join = step01(0f, 0.30f, k); val part = step01(0.86f, 1f, k); val hold = join * (1f - part); val w3 = t * 3.0f; val beat = sn(w3); val wide = BroomStage.wide(g.asp); val bx = x + lerp(3.4f, 9.5f, step01(0.15f, 1f, k)) + 1.8f * wide; val by = 8.5f - 1.5f * wide + 0.3f * sn(t * 1.1f) - 0.30f * beat; val bz = -2.2f; val big = 1.18f; var n = 0; val ca = cs(0.30f); val sa = sn(0.30f)
        fun put(dx: Float, dy: Float, dz: Float, yaw: Float, roll: Float, size: Float, rgb: Int, flap: Float) { val i = n++; val yy = (dy * ca - dz * sa) * big; val zz = (dz * ca + dy * sa) * big; val hx = x + 1f + 15f * (rnd(i, 51) - 0.3f); val hy = 1f + 9f * rnd(i, 52); val w = step01(0f, 1f, (hold * 1.5f - 0.5f * rnd(i, 53)).coerceIn(0f, 1f)); Frame3.euler(yaw * w, 0.12f, (roll + 0.30f) * w, q); s.put(Props.flyer, lerp(hx, bx + dx * big, w), lerp(hy, by + yy, w), lerp(-4.2f, bz + zz, w), size * big, q[0], q[1], q[2], q[3], rgb, 1f, flap, 0f) }
        val blue = 0x35589E; val teal = 0x3C8088; val amber = 0xCF8A35; val red = 0xA8452F
        // le corps en fuseau, la tête et son bec, la queue en éventail
        for (i in 0 until 10) { val u = i / 9f; val w = sn(0.35f + u * 2.6f); for (e in intArrayOf(-1, 1)) put(1.35f - 2.7f * u, 0.10f * w + 0.05f * e, 0.20f * w * e, 0.05f * e, 0f, 0.80f + 0.25f * w, if (i < 3) teal else blue, rnd(i, 54)) }
        put(1.85f, 0.32f, 0f, 0f, 0f, 0.95f, teal, 0.1f); put(2.25f, 0.42f, 0f, 0f, 0f, 0.85f, teal, 0.3f); put(2.68f, 0.33f, 0f, 0f, 0f, 0.50f, amber, 0.2f)
        for (i in -3..3) { val a = abs(i) / 3f; put(-1.9f + 0.35f * a, 0.05f, i * 0.30f, i * -0.13f, 0f, 1.0f, if (i % 2 == 0) amber else red, 0.5f + 0.06f * i); put(-2.45f + 0.45f * a, 0.02f, i * 0.42f, i * -0.17f, 0f, 1.0f, if (i % 2 == 0) red else amber, 0.55f + 0.06f * i) }
        // les ailes : trois rangs de livres, du bleu au rouge, qui ondulent jusqu'au bout
        for (side in intArrayOf(-1, 1)) for (row in 0..2) for (i in 0 until 9 - row) { val u = (i + 1f) / 9f; val wave = sn(w3 - u * 0.9f); val up = wave * (0.75f * u + 0.75f * u * u) + 0.22f * u; val slope = wave * (0.75f + 1.5f * u) / 3.4f; put(0.75f - row * 0.56f - 1.5f * u * u, up * 1.45f, side * (0.30f + 3.4f * u), side * 0.34f * u, side * -slope * 0.9f, 1.02f - 0.05f * row, if (row == 0) (if (i < 5) blue else teal) else if (row == 1) amber else red, (rnd(i + row * 9, 55) * 0.25f)) }
        s.light(bx, by - 0.6f, 0f, 7f, 3.6f * hold, 2.6f * hold, 1.3f * hold); s.spark(Shot.HALO, bx, by, bz - 1f, 4.2f, 0xFFC070, 0.14f * hold); for (i in 0 until 26) { val u = (t * 0.35f + rnd(i, 56)) % 1f; s.spark(Shot.SPARK, bx - 1f - 5f * u, by + 2.2f * (rnd(i, 57) - 0.5f) - 1.2f * u, bz + 5f * (rnd(i, 58) - 0.5f), 0.12f * (1f - u), 0xFFD890, hold * (1f - u)) }
    }
    private val q = FloatArray(4)
    /** La poussière qui flotte, prise dans la lumière. */
    fun dust(s: Shot, x: Float, t: Float, rgb: Int, n: Int, a: Float) { for (i in 0 until n) { val px = x - 5f + ((rnd(i, 21) * 22f - x * 1f + t * 0.12f) % 22f + 22f) % 22f; s.spark(Shot.DOT, px, 9f * rnd(i, 22) + 0.3f * sn(t * 0.6f + i), -3f + 7f * rnd(i, 23), 0.014f + 0.012f * rnd(i, 24), rgb, a * (0.5f + 0.5f * sn(t + i * 1.3f))) } }
}
