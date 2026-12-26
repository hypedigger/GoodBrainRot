package com.goodbrainrot.app.ui.dragon

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// Les pays 2 à 8 : leur relief, leur lumière, leurs merveilles, et ce qui s'y passe.
// ===========================================================================

private fun Course.fires(set: WingSet, ids: List<Int>) { for (i in ids) { val h = set.hearths[i]; torch(-h.z, h.x, h.y, i); blocks += Block(-h.z, h.x, h.y - 90f, h.y + 1.5f, 2.6f, 2.6f) } }
/** Une vasque à allumer, sur une haute colonne plantée à côté du chemin. */
private fun WingPlan.post(set: WingSet, ids: ArrayList<Int>, t: Float, off: Float, dy: Float = -5f, tint: Int = 0xFFFFFF, wet: Boolean = false) { val x = px(t) + off; val y = py(t) + dy; set.pillar(x, y, t, water, wet, tint); ids += set.fire(x, y + 3.6f, -t, 1.5f, lit = 0f, reach = 34f) }

/** 2. La forêt géante : des troncs de cent mètres dans la brume verte, des rais de soleil, un petit dragon prisonnier des racines. */
internal class GiantsPlan : WingPlan("giants", 23, 2800f), WingAlive {
    override val foe = Foe(Foe.SERPENT, 2610f, 0f, 8f)
    override val post = floatArrayOf(610f, 1000f, -0.25f, 0.35f)
    override val mood = WingMood(yaw = 0.55f, pitch = 0.62f, sunC = lin(0xFFE9B4, 3.0f), skyC = lin(0x9CC8A8, 0.62f), gndC = lin(0x5C7038, 0.42f), zenith = lin(0x5E9C8E, 0.9f), horizon = lin(0xCFE2B8, 0.95f), glow = lin(0xFFE79A, 1.9f), air = floatArrayOf(0.0040f, 0.0075f, 0f, 1f), clouds = floatArrayOf(0.35f, 0.25f), sea = floatArrayOf(0f, 1f, 0f), expo = 1.0f, grade = floatArrayOf(1.16f, 1.12f, 0.03f, 0.02f))
    override val soil = Soil(lin(0x3E6426), lin(0x7C9438), lin(0x4E5240), lin(0x8E9474), lin(0xF4F8FF), lin(0x8E8A60), lin(0x2C5428), lin(0x86A83C), 900f, 60f, lin(0x123A34), lin(0x4E9A7C)); override val grove = Grove(70, 0.30f, 0.85f); override val water = 0f; override val drift = WingAir.POLLEN
    override fun px(t: Float) = 70f * sin(t * 0.0031f + 1.2f) + 30f * sin(t * 0.0078f); override fun py(t: Float) = 30f + 8f * sin(t * 0.0047f + 2f) + 5f * sin(t * 0.0118f); override fun half(t: Float) = 23f; override fun lift(t: Float) = 11f
    private fun brook(t: Float) = px(t) + 14f * sin(t * 0.011f)
    override fun ground(x: Float, t: Float): Float { val n = noise; val bed = abs(x - brook(t) + 6f * n.n(x * 0.03f, t * 0.03f)); val d = abs(x - px(t)); val lake = 1f - step01(92f, 150f, away(x, t) + 16f * n.fbm(x * 0.012f, t * 0.012f, 3)); return mix(1f, 0f, lake) * (4.5f + 11f * n.fbm(x * 0.0062f, t * 0.0062f, 4) + 5f * step01(20f, 90f, d) - 8f * (1f - step01(5f, 20f, bed)) + 1.4f * n.fbm(x * 0.05f, t * 0.05f, 2) + 260f * step01(420f, 1500f, d) * (0.4f + n.ridge(x * 0.0016f, t * 0.0016f, 5))) - 18f * lake }
    override fun wood(x: Float, t: Float, y: Float, flat: Float) = if (y < 1.6f) 0f else step01(0.72f, 0.9f, flat) * (0.25f + 0.75f * step01(-0.1f, 0.25f, noise.fbm(x * 0.017f, t * 0.017f, 3))); override fun leafy(x: Float, t: Float, y: Float) = 0.75f
    private class Big(val x: Float, val t: Float, val y: Float, val s: Float, val k: Int, val yaw: Float)
    private val bigs: List<Big> by lazy { val o = ArrayList<Big>(); val c = 47f; for (j in -4..66) for (i in -9..9) { val x = (i + 0.5f + 0.75f * (chance2(i, j, 31) - 0.5f)) * c; val t = (j + 0.5f + 0.75f * (chance2(i, j, 32) - 0.5f)) * c; if (chance2(i, j, 33) > 0.80f || t < -120f) continue; val d = abs(x - px(t)); val quiet = t < 130f || t > length - 260f || floatArrayOf(700f, 1620f, 2060f).any { t in it - 110f..it + 30f }; val free = if (t > 2230f) 62f else if (quiet) 34f else 8f; if (d < free || away(x, t) < 138f || (t in 2390f..2620f && d < 96f)) continue; o += Big(x, t, ground(x, t), 0.82f + 0.45f * chance2(i, j, 34), (chance2(i, j, 35) * 2.99f).toInt(), 0f) }; o }
    override fun groves(): List<FloatArray> { val o = ArrayList<FloatArray>(); for (b in bigs) { val l = WingWorks.limbs(b.k); for ((j, q) in l.withIndex()) if (abs(b.x - px(b.t)) < 170f || j > 3) o += floatArrayOf(b.x + q[0] * b.s, b.y + q[1] * b.s - 3f, b.t - q[2] * b.s, q[3] * b.s * 1.12f, 1f) }; return o }
    private val torches = ArrayList<Int>(); private var cage = -1; private val cageAt = 1480f
    override fun furnish(land: Land, set: WingSet) {
        for (b in bigs) set.put(set.row(WingWorks.giant(b.k), 900f), b.x, b.y, -b.t, 0f, b.s)
        for ((i, t) in floatArrayOf(300f, 960f, 1230f, 1900f, 2190f).withIndex()) set.put(set.row(WingWorks.root(), 900f), px(t), py(t) + 6f, -t, 0.3f * (chance(i, 3) - 0.5f), 1.12f)
        for ((i, t) in floatArrayOf(420f, 560f, 1080f, 1330f, 1760f, 1980f, 2130f).withIndex()) post(set, torches, t, if (i % 2 == 0) 13f else -13f)
        set.put(WingWorks.rock(), px(cageAt) + 4f, py(cageAt) + 0.3f, -cageAt, 1f, 0.8f); cage = set.put(WingWorks.cage("wood", 0x7A5E44, Mat.BARK), px(cageAt) + 4f, py(cageAt) + 1.2f, -cageAt)
        WingFinish.perch(set, land, length); val gx = px(length); for (j in 0 until 46) { val a = j * 2.39996f; val r = 9f + 34f * chance(j, 7); set.fire(gx + cos(a) * r * 1.4f, py(length) + 12f + 40f * chance(j, 8), -length - 26f + sin(a) * r * 0.7f, 0.30f, WingSet.GOLDEN, 0f, 20f) }
    }
    override fun script(c: Course, set: WingSet) { c.fires(set, torches); c.openAt += listOf(700f, 1620f, 2060f); for (b in bigs) { val d = abs(b.x - px(b.t)); if (d < 40f) { val y = py(b.t); val r = (5.9f - 1.6f * sat(y / 120f)) * b.s; c.blocks += Block(b.t, b.x, -20f, b.y + 110f, r, r) } }
        c.melt(Target.FRIEND, cageAt, px(cageAt) + 4f, py(cageAt) + 1.8f, 4f, set.row(WingWorks.cage("wood", 0x7A5E44, Mat.BARK)), cage); c.drafts += Draft(1150f, -8f, 0f, 9f); c.drafts += Draft(2150f, 8f, 0f, 9f) }
    override fun begin(s: WingSim, stage: WingStage) {}
    override fun live(s: WingSim, stage: WingStage, dt: Float) { // rais de soleil entre les cimes
        val m = (s.t / 21f).toInt(); for (j in m - 1..m + 13) { val t = j * 21f + 9f * chance(j, 51); val x = px(t) + (chance(j, 52) - 0.5f) * 120f; val d = t - s.t; val k = step01(8f, 45f, d) * step01(290f, 170f, d) * (0.65f + 0.35f * sin(stage.clock * 0.4f + j)); stage.sprites.add(x, py(t) + 26f, -t, 40f, 1f, 0.90f, 0.62f, 0.105f * k, 0f, Sprites.FAN, 0.42f, chance(j, 53)); stage.sprites.stretch(1.5f) }
        stage.near = 0.35f }
}

/** 3. Les pics de glace : un canyon de neige, une montée à travers les nuages jusqu'au soleil, des murs de glace à faire fondre. */
internal class PeaksPlan : WingPlan("peaks", 37, 2900f) {
    override val foe = Foe(Foe.OWL, 2710f, 12f, 6.4f)
    override val post = floatArrayOf(1620f, 1810f, 2.45f, 0.30f)
    override val mood = WingMood(yaw = -0.70f, pitch = 0.40f, sunC = lin(0xFFE6C4, 3.5f), skyC = lin(0x88B4F0, 0.86f), gndC = lin(0xA4BCDC, 0.46f), zenith = lin(0x2C66B8, 0.9f), horizon = lin(0xC4DCF2, 1.0f), glow = lin(0xFFD6A0, 1.7f), air = floatArrayOf(0.00105f, 0.0050f, 0f, 1f), clouds = floatArrayOf(0.42f, 0.22f), sea = floatArrayOf(118f, 62f, 0.80f), expo = 0.80f, grade = floatArrayOf(1.14f, 1.14f, 0.025f, 0.045f))
    override val soil = Soil(lin(0x7A8A70), lin(0xA0A890), lin(0x4C5666), lin(0x9AA4B2), lin(0xF2F7FF), lin(0xC8D4E2), lin(0x24463C), lin(0x4A6A50), 2f, 26f, lin(0x1C4A66), lin(0x7CC4DC)); override val grove = Grove(46, 0.6f, 1.5f); override val drift = WingAir.SNOW; override val water = -1.5f
    override fun px(t: Float) = 88f * sin(t * 0.0037f) + 26f * sin(t * 0.0098f + 1f); private fun up(t: Float) = step01(1330f, 1720f, t) * (1f - step01(2010f, 2300f, t)); override fun py(t: Float) = 34f + 7f * sin(t * 0.0061f + 1f) + 176f * up(t)
    override fun half(t: Float) = mix(15f, 24f, max(up(t), step01(2400f, 2600f, t))); override fun lift(t: Float) = 10f
    override fun ground(x: Float, t: Float): Float { val n = noise; val dx = x - px(t); val d = abs(dx) + 22f * n.fbm(x * 0.012f, t * 0.012f, 4); val open = step01(2350f, 2700f, t) * 46f + 14f * sin(t * 0.006f); val w = mix(24f + open, 128f, room(t)); val c = n.ridge(x * 0.018f, t * 0.018f, 4); val bed = abs(dx + 9f * sin(t * 0.02f)); var y = 1.5f + 3f * n.fbm(x * 0.03f, t * 0.03f, 3) - 5f * (1f - step01(5f, 16f, bed)); y += ((74f + 30f * n.n(t * 0.006f, 4f)) * step01(w, w + 24f, d + c * 10f) + c * 9f * step01(w, w + 12f, d)) * step01(11f, 27f, bed); val m = step01(w + 20f, w + 330f, d); y += m * (300f * n.ridge(x * 0.0026f, t * 0.0026f, 6) + 60f * n.worn(x * 0.006f, t * 0.006f, 4)); y += step01(500f, 2200f, abs(dx) + max(0f, t - length) * 0.8f) * 620f * n.ridge(x * 0.0007f + 3f, t * 0.0007f, 6)
        // au col, la montagne passe sous les nuages, quelques aiguilles les percent
        return y * (1f - 0.35f * up(t) * step01(300f, 60f, abs(dx))) + up(t) * 60f * n.ridge(x * 0.007f, t * 0.007f, 4) * step01(24f, 90f, abs(dx)) }
    override fun wood(x: Float, t: Float, y: Float, flat: Float) = if (y < 2f || y > 150f) 0f else step01(0.80f, 0.93f, flat) * step01(-0.1f, 0.15f, noise.fbm(x * 0.015f, t * 0.015f, 3)); override fun leafy(x: Float, t: Float, y: Float) = 0f
    private val torches = ArrayList<Int>(); private val walls = floatArrayOf(560f, 1240f, 2320f); private val wallAt = ArrayList<Int>(); private var cage = -1; private val cageAt = 1860f
    override fun furnish(land: Land, set: WingSet) {
        for (t in walls) { set.put(set.row(WingWorks.arch("ice", 0xB8C8D8, Mat.ROCK), 1400f), px(t), py(t), -t + 2f, 0f, 1.0f); wallAt += set.put(WingWorks.ice(), px(t), py(t) + 1f, -t) }
        for (t in floatArrayOf(330f, 900f)) set.put(set.row(WingWorks.arch("ice", 0xB8C8D8, Mat.ROCK), 1400f), px(t), py(t) + 4f, -t, 0f, 1.15f)
        for (i in 0 until 150) { val t = 120f + i * 18f; val s = if (chance(i, 1) < 0.5f) -1f else 1f; val x = px(t) + s * (14f + 26f * chance(i, 2)); val y = land.at(x, t); if (y < py(t) - 12f) set.put(WingWorks.crystals(), x, y, -t, chance(i, 3) * 6f, 0.5f + 0.9f * chance(i, 4).pow(2)) }
        for (i in 0 until 14) { val t = 190f + i * 160f; val s = if (i % 2 == 0) -1f else 1f; val x = set.rim(land, t, s, 60f); if (!x.isNaN() && up(t) < 0.1f) set.cascade(land, x + s * 5f, t, -s, 0f, 18f + 12f * chance(i, 7), 1f) }
        for ((i, t) in floatArrayOf(430f, 1060f, 1700f, 2010f, 2210f).withIndex()) post(set, torches, t, if (i % 2 == 0) 11f else -11f)
        set.put(WingWorks.rock(), px(cageAt) - 4f, py(cageAt) + 0.3f, -cageAt, 1f, 0.8f); cage = set.put(WingWorks.cage("ice", 0xC8E8FA, Mat.ICE), px(cageAt) - 4f, py(cageAt) + 1.2f, -cageAt); WingFinish.perch(set, land, length)
    }
    override fun script(c: Course, set: WingSet) { c.fires(set, torches); for ((i, t) in walls.withIndex()) c.melt(Target.ICE, t, px(t), py(t), 14f, set.row(WingWorks.ice()), wallAt[i]); c.melt(Target.FRIEND, cageAt, px(cageAt) - 4f, py(cageAt) + 1.8f, 4f, set.row(WingWorks.cage("ice", 0xC8E8FA, Mat.ICE)), cage); c.openAt += listOf(780f, 2170f); c.drafts += Draft(1370f, 0f, 0f, 14f) }
}

/** 4. La montagne creuse : on entre dans la roche, entre des piliers taillés à facettes, au-dessus d'un fleuve de métal fondu. */
internal class HallsPlan : WingPlan("halls", 41, 2840f), WingAlive {
    override val foe = Foe(Foe.TORTOISE, 2650f, 38.5f, 7.5f, 4)
    override val post = floatArrayOf(430f, 800f, 2.76f, 0.18f)
    private val lvl = 60f; private val a0 = 330f; private val a1 = 960f; private val b1 = 1860f; private val c1 = 2220f
    override val mood = WingMood(yaw = 2.75f, pitch = 0.42f, sunC = lin(0xFFB47C, 2.8f), skyC = lin(0x8496D8, 0.95f), gndC = lin(0xFF9A44, 1.15f), zenith = lin(0x1E2C5E, 0.8f), horizon = lin(0xB88494, 0.95f), glow = lin(0xFFB070, 1.0f), air = floatArrayOf(0.0021f, 0.010f, 40f, 1f), clouds = floatArrayOf(0.45f, 0.25f), sea = floatArrayOf(0f, 1f, 0f), expo = 1.12f, stars = 0.35f, grade = floatArrayOf(1.12f, 1.12f, 0.05f, 0.03f))
    override val soil = Soil(lin(0x4A4A3A), lin(0x6A6046), lin(0x56505A), lin(0x9C8C88), lin(0xDCE0F0), lin(0x5A4A40), lin(0x24362C), lin(0x46543A), 330f, 60f, lin(0x40100A), lin(0xFF8A26), 0.97f); override val drift = WingAir.SPARKS; override val water = lvl - 22f
    override fun px(t: Float) = 0f + 46f * (1f - step01(120f, 300f, t)) * sin(t * 0.012f) + 60f * step01(2260f, 2600f, t) * sin((t - 2260f) * 0.006f); override fun py(t: Float) = lvl + 1.5f * sin(t * 0.009f) + 9f * step01(1050f, 1300f, t) * (1f - step01(1500f, 1720f, t))
    private fun big(t: Float) = t in a1 + 18f..b1 - 24f; private fun inside(t: Float) = t in a0 - 20f..c1 + 12f
    override fun half(t: Float) = if (big(t)) 25f else if (inside(t)) 12.5f else 18f; override fun lift(t: Float) = if (big(t)) 17f else 8f
    override fun ground(x: Float, t: Float): Float { val n = noise; val d = abs(x); val m = 250f * n.ridge(x * 0.003f, t * 0.003f, 6) + 40f * n.worn(x * 0.01f, t * 0.01f, 3)
        if (t > a0 - 12f && t < c1 + 8f) { val w = if (t < a1 + 4f) 40f else if (t < b1 + 8f) 60f else 40f; return if (d < w) lvl - 40f else lvl - 40f + step01(w, w + 26f, d) * (150f + m) }
        val side = abs(x - px(t)) + 20f * n.fbm(x * 0.014f, t * 0.014f, 3); val w = if (t < a0) 40f + 62f * step01(a0 - 230f, a0 - 60f, t) else 70f + 66f * step01(c1, c1 + 230f, t); val end = if (t > length + 120f) step01(length + 120f, length + 420f, t) * 260f else 0f; return lvl - 27f + max(step01(8f, 22f, side), room(t, 60f, 120f)) * 7f + step01(w, w + 60f, side) * (90f + m) + end }
    private val torches = ArrayList<Int>()
    override fun furnish(land: Land, set: WingSet) {
        val L = WingWorks.LONG; var t = a0 + L / 2f; while (t < c1) { val b = t > a1 && t < b1; val p = if (t < a1) a1 else if (b) b1 else c1; if (t + L / 2f <= p + 1f) { val r = set.row(WingWorks.hall(b), 1500f, false); r.shade(set.put(r, 0f, lvl, -t)) }; t += L }
        for (q in floatArrayOf(a0, b1)) set.put(set.row(WingWorks.wall(), 2600f, false), 0f, lvl, -q); set.put(set.row(WingWorks.wall(), 2600f, false), 0f, lvl, -c1, PI_F)
        var i = 0; t = a0 + 45f; while (t < c1 - 20f) { val b = big(t); set.put(WingWorks.lamp(), 0f, lvl + (if (b) 46f else 23f), -t, 0f, if (b) 1.9f else 1f); set.fire(0f, lvl + (if (b) 45f else 22.5f), -t, 0.34f, WingSet.GOLDEN, 1f, if (b) 60f else 44f); t += if (b) 90f else 60f; i++ }
        for ((j, q) in floatArrayOf(1110f, 1200f, 1290f, 1480f, 1570f, 1660f).withIndex()) set.put(WingWorks.pillar(), (if (j % 2 == 0) 1f else -1f) * 11f, lvl, -q)
        // le métal en fusion tombe des murs de la grande salle
        for (j in 0 until 9) for (s in intArrayOf(-1, 1)) { val q = a1 + 60f + j * 90f; set.spout(s * 48f, lvl + 30f, q, -s.toFloat(), 0f, 7f, lvl - 22f, hot = true) }
        for ((j, q) in floatArrayOf(250f, 465f, 645f, 825f, 1035f, 1395f, 1740f, 1935f, 2115f).withIndex()) { val b = big(q); val off = (if (j % 2 == 0) 1f else -1f) * (if (b) 21f else 11.5f); if (inside(q)) { val x = px(q) + off; val y = lvl - 9f; set.put(WingKit.plinth(), x, y, -q, 0f, 1f, 0x8A7C80); torches += set.fire(x, y + 3.6f, -q, 1.5f, lit = 0f, reach = 40f) } else post(set, torches, q, off) }
        for (j in 0 until 30) { val q = c1 + 40f + j * 20f; val s = if (j % 2 == 0) 1f else -1f; if (room(q, 118f, 119f) > 0f) continue; val x = px(q) + s * (30f + 26f * chance(j, 4)); set.put(WingWorks.basalt(j % 3), x, land.at(x, q) + 4f, -q, 0f, 0.6f + 0.5f * chance(j, 5), 0xE8DCD0) }
        WingFinish.perch(set, land, length)
    }
    override fun script(c: Course, set: WingSet) { c.fires(set, torches); c.openAt += listOf(730f, 1800f, 2050f); for ((j, q) in floatArrayOf(1110f, 1200f, 1290f, 1480f, 1570f, 1660f).withIndex()) c.blocks += Block(q, (if (j % 2 == 0) 1f else -1f) * 11f, lvl - 30f, lvl + 70f, 4.2f, 4.2f); c.drafts += Draft(1040f, 0f, 0f, 12f) }
    override fun perchY() = lvl - 4f
    override fun begin(s: WingSim, stage: WingStage) {}
    override fun live(s: WingSim, stage: WingStage, dt: Float) { if (stage.fx.rnd() < dt * 9f) { val q = s.t + 30f + 130f * stage.fx.rnd(); val x = px(q) + (stage.fx.rnd() - 0.5f) * 20f; for (k in 0..5) stage.fx.add(x, water, -q, (stage.fx.rnd() - 0.5f) * 5f, 8f + 9f * stage.fx.rnd(), (stage.fx.rnd() - 0.5f) * 5f, 1.4f, 0.20f, 0.03f, WingFx.EMBER) } }
}

/** 5. La cité sous l'orage : la mer noire, les éclairs ; puis le ciel s'ouvre sur une ville claire. */
internal class StormPlan : WingPlan("storm", 53, 2900f), WingAlive {
    override val foe = Foe(Foe.OWL, 2710f, 14f, 6.4f)
    override val post = floatArrayOf(2330f, 2690f, -0.3f, 0.25f)
    override val mood = WingMood(yaw = 0.48f, pitch = 0.36f, sunC = lin(0xFFE2B0, 3.6f), skyC = lin(0x8CB8EC, 0.80f), gndC = lin(0x6E8088, 0.40f), zenith = lin(0x3A78C8, 0.9f), horizon = lin(0xC8DCEA, 1.0f), glow = lin(0xFFD894, 1.9f), air = floatArrayOf(0.00085f, 0.0050f, 0f, 1f), clouds = floatArrayOf(0.50f, 0.22f), sea = floatArrayOf(130f, 90f, 0.60f), expo = 0.88f, grade = floatArrayOf(1.14f, 1.14f, 0.03f, 0.035f))
    override val soil = Soil(lin(0x4E6C34), lin(0x86924A), lin(0x55565A), lin(0xB4AEA2), lin(0xF4F8FF), lin(0x9A9078), lin(0x2C4A2C), lin(0x667C38), 420f, 70f, lin(0x0C3044), lin(0x3C98A4)); override val grove = Grove(60, 0.5f, 1.2f); override val water = 0f
    override val drift: Int get() = if (wild > 0.35f) WingAir.RAIN else 0
    private val cx = 150f; private val ct = 3010f; private val dx2 = -345f; private val dt2 = 2950f
    override fun px(t: Float) = 64f * sin(t * 0.0034f + 2f) + 24f * sin(t * 0.0083f) ; override fun py(t: Float) = 30f + 8f * sin(t * 0.0056f) + 34f * step01(2450f, 2850f, t); override fun lift(t: Float) = 11f; override fun gust(t: Float) = if (t < 1650f) 7f * noise.n(t * 0.02f, 9f) else 0f
    private fun hill(x: Float, t: Float, hx: Float, ht: Float, r: Float, h: Float): Float { val n = noise; val d = sqrt((x - hx) * (x - hx) + (t - ht) * (t - ht)) + 24f * n.fbm(x * 0.012f, t * 0.012f, 3); val u = sat(1f - d / r); val s = u * 5f; val k = s.toInt(); return h * (k + step01(0.45f, 0.95f, s - k)) / 5f + 6f * step01(0f, 0.2f, u) }
    override fun ground(x: Float, t: Float): Float { val n = noise; val dx = x - px(t); val left = -(x + 190f + 110f * room(t) + 60f * n.fbm(t * 0.006f, 2f, 3)); val c = n.ridge(x * 0.02f, t * 0.02f, 4); var y = -16f + 5f * n.fbm(x * 0.01f, t * 0.01f, 3); y = max(y, -16f + (82f + 34f * n.n(t * 0.004f, 1f)) * step01(0f, 34f, left + c * 16f) + max(0f, left) * 0.12f + step01(120f, 900f, left) * 380f * n.ridge(x * 0.0018f, t * 0.0018f, 6)); val st = n.n(x * 0.016f + 9f, t * 0.016f); y = max(y, -16f + 95f * step01(0.52f, 0.64f, st + c * 0.05f).let { it * it } * step01(26f, 42f, abs(dx)) * step01(520f, 260f, abs(dx)) * step01(2360f, 2180f, t)); y = max(y, -16f + hill(x, t, cx, ct, 300f, 190f)); y = max(y, -16f + hill(x, t, dx2, dt2, 190f, 120f)); return y - 40f * step01(2700f, 5000f, t) * step01(300f, 800f, abs(x)) }
    override fun wood(x: Float, t: Float, y: Float, flat: Float) = if (y < 8f || y > 260f) 0f else step01(0.82f, 0.94f, flat) * step01(-0.05f, 0.2f, noise.fbm(x * 0.014f, t * 0.014f, 3)) * (if (t > 2400f && x > -330f) 0.35f else 0.9f); override fun leafy(x: Float, t: Float, y: Float) = 0.6f
    private val torches = ArrayList<Int>()
    override fun furnish(land: Land, set: WingSet) {
        for ((i, t) in floatArrayOf(360f, 900f, 1330f, 1960f).withIndex()) set.put(set.row(WingWorks.arch("cliff", 0xB4AA9A, Mat.ROCK), 1600f), px(t), py(t) + 5f, -t, 0.2f * (i % 3 - 1), 1.2f)
        for ((i, t) in floatArrayOf(300f, 520f, 760f, 1060f, 1260f, 1500f, 1720f, 1900f, 2080f, 2220f).withIndex()) post(set, torches, t, if (i % 2 == 0) 14f else -14f)
        val sl = FloatArray(2); val kinds = arrayOf(WingKit.house(), WingKit.tower(), WingKit.pavilion())
        fun town(hx: Float, ht: Float, r: Float, n: Int, s0: Int) { for (i in 0 until n) { val a = i * 2.39996f; val d = r * sqrt((i + 0.5f) / n); val x = hx + cos(a) * d; val t = ht + sin(a) * d; val y = land.at(x, t); land.slope(x, t, sl); if (y < 5f || abs(sl[0]) + abs(sl[1]) > 0.50f || set.splash(x, t, 19f) || abs(x - px(length)) < 24f && abs(t - length) < 34f) continue; val k = chance(i, s0); set.put(set.row(kinds[if (k < 0.62f) 0 else if (k < 0.90f) 1 else 2], 2600f), x, y + (if (k > 0.62f) 1.5f else 0.8f), -t, chance(i, s0 + 1) * TAU_F, 1.0f + 0.5f * chance(i, s0 + 2)) } }
        for (i in 0 until 5) { val t = 2820f + i * 40f; val x = set.rim(land, t, 1f, 60f); if (!x.isNaN()) set.cascade(land, x + 5f, t, -1f, 0f, 24f, 0f) }
        town(cx, ct, 285f, 330, 60); town(dx2, dt2, 180f, 130, 70)
        for ((i, q) in arrayOf(floatArrayOf(cx + 6f, ct, 1.25f), floatArrayOf(cx + 70f, ct + 58f, 0.85f), floatArrayOf(cx - 58f, ct + 74f, 0.75f), floatArrayOf(cx + 96f, ct - 64f, 0.7f), floatArrayOf(dx2, dt2, 0.85f), floatArrayOf(dx2 - 52f, dt2 + 44f, 0.6f)).withIndex()) set.put(set.row(WingWorks.keep(), 4200f), q[0], land.at(q[0], q[1]) + 3f, -q[1], i * 0.9f, q[2])
        for (i in 0 until 16) { val t = 2180f + i * 44f; val s = if (i % 2 == 0) 1f else -1f; val x = px(t) + s * (36f + 60f * chance(i, 81)); if (land.at(x, t) < -3f && away(x, t) > 60f) set.put(set.row(WingWorks.boat(), 1600f), x, 0.4f, -t, chance(i, 82) * TAU_F, 1.2f) }
        WingFinish.perch(set, land, length)
    }
    override fun script(c: Course, set: WingSet) { c.fires(set, torches); c.openAt += listOf(640f, 1610f, 2090f); c.drafts += Draft(1180f, 7f, 0f, 9f); c.moments += 1660f }
    // l'orage : lumière d'ardoise, pluie, éclairs ; il se déchire vers t = 1700
    private var wild = 1f; private var next = 3f; private var bolt = 9f; private var bx = 0f; private var bt0 = 0f; private var bk = 0f; private var ready = false; private val keep = ArrayList<Pair<FloatArray, FloatArray>>(); private val dark = ArrayList<FloatArray>(); private var expo0 = 0f
    override fun begin(s: WingSim, stage: WingStage) { if (!ready) { ready = true; expo0 = mood.expo; val m = mood; for ((a, b) in listOf(m.sunC to lin(0xA8BCD4, 0.85f), m.skyC to lin(0x6E86A0, 0.62f), m.gndC to lin(0x3A4A54, 0.40f), m.zenith to lin(0x28343F, 0.75f), m.horizon to lin(0x6C8490, 0.62f), m.glow to lin(0xA8B8C0, 0.4f), m.air to floatArrayOf(0.0022f, 0.0036f, 0f, 1f), m.clouds to floatArrayOf(0.98f, 0.30f), m.sea to floatArrayOf(96f, 110f, 0.98f))) { keep += a to a.copyOf(); dark += b } }; wild = if (s.show) 0f else 1f; paint(wild); next = 2.5f }
    private fun paint(k: Float) { for ((i, p) in keep.withIndex()) for (j in p.first.indices) p.first[j] = mix(p.second[j], dark[i][j], k); mood.expo = mix(expo0, 1.22f, k) }
    override fun live(s: WingSim, stage: WingStage, dt: Float) {
        val w = if (s.show) 0f else max(1f - step01(1640f, 2080f, s.r), s.duel?.let { step01(s.stopAt - 200f, s.stopAt + 40f, s.r) * (1f - step01(0.4f, 5f, it.calmT)) } ?: 0f); if (abs(w - wild) > 0.002f) { wild = approach(wild, w, 1.4f, dt); paint(wild) }; stage.wet = wild * 0.9f; stage.near = 0.4f * (1f - wild); bolt += dt; next -= dt
        if (wild > 0.4f && next < 0f) { next = 3.4f + 4f * stage.fx.rnd(); bolt = 0f; val d = 190f + 420f * stage.fx.rnd(); bt0 = s.t + d; bx = px(bt0) + (if (stage.fx.rnd() < 0.5f) -1f else 1f) * (90f + 200f * stage.fx.rnd()); bk = stage.fx.rnd(); s.tell(WingEvent.THUNDER, 1f - d / 700f) }
        if (bolt < 0.42f) { val f = if (bolt < 0.07f) 1f else if (bolt < 0.13f) 0.35f else (1f - (bolt - 0.13f) / 0.29f).coerceAtLeast(0f); stage.sprites.add(bx, 62f, -bt0, 74f, 0.78f, 0.88f, 1f, f * 1.2f, 0f, Sprites.BOLT, 0f, bk); stage.sprites.add(bx, 108f, -bt0, 130f, 0.62f, 0.76f, 1f, f * 0.6f, 0f, Sprites.GLOW); stage.flash[0] = 0.7f; stage.flash[1] = 0.82f; stage.flash[2] = 1f; stage.flash[3] = f * 0.8f }
    }
}

/** 6. Le port du soir : mer d'or, voiliers, phare, maisons claires sur les collines. */
internal class HarbourPlan : WingPlan("harbour", 61, 2700f), WingAlive {
    override val foe = Foe(Foe.SERPENT, 2510f, 0f, 8f)
    override val post = floatArrayOf(2135f, 2560f, -0.45f, 0.35f)
    override val mood = WingMood(yaw = 0.16f, pitch = 0.115f, sunC = lin(0xFFA860, 3.3f), skyC = lin(0xA494C8, 0.66f), gndC = lin(0xA07060, 0.40f), zenith = lin(0x3E5AA0, 0.85f), horizon = lin(0xFFB684, 1.0f), glow = lin(0xFF9E50, 1.7f), air = floatArrayOf(0.00095f, 0.0060f, 0f, 1f), clouds = floatArrayOf(0.62f, 0.24f), sea = floatArrayOf(0f, 1f, 0f), expo = 0.92f, grade = floatArrayOf(1.16f, 1.12f, 0.045f, 0.035f))
    override val soil = Soil(lin(0x5C6C30), lin(0xA09444), lin(0x6A5850), lin(0xC0A488), lin(0xFFF4EC), lin(0xC8AC80), lin(0x3A5028), lin(0x8A8834), 900f, 60f, lin(0x123A50), lin(0x58A8A8)); override val grove = Grove(80, 0.45f, 1.15f); override val water = 0f
    override fun px(t: Float) = 76f * sin(t * 0.0029f + 0.6f) + 30f * sin(t * 0.0071f + 2f); override fun py(t: Float) = 27f + 8f * sin(t * 0.0052f + 1f); override fun lift(t: Float) = 11f; override fun half(t: Float) = 23f
    override fun ground(x: Float, t: Float): Float { val n = noise; val dx = x - px(t); val e = n.fbm(x * 0.0042f, t * 0.0042f, 4) + 0.10f * n.ridge(x * 0.015f, t * 0.015f, 3); val g = step01(34f, 130f, abs(dx)) * step01(105f, 190f, away(x, t)); val i = step01(-0.10f, 0.26f, e - 0.05f + 0.20f * step01(1500f, 2300f, t)); var y = -14f + g * i * (24f + 90f * step01(0.0f, 0.6f, e)); y += g * i * step01(150f, 700f, abs(dx)) * 170f * n.ridge(x * 0.002f, t * 0.002f, 5); if (t > length + 150f) y = mix(y, -14f, step01(length + 150f, length + 500f, t)); return y + (if (y > 0f) 1.6f * n.fbm(x * 0.04f, t * 0.04f, 2) else 0f) }
    override fun wood(x: Float, t: Float, y: Float, flat: Float) = if (y < 5f) 0f else step01(0.80f, 0.93f, flat) * step01(0.0f, 0.22f, noise.fbm(x * 0.016f, t * 0.016f, 3)); override fun leafy(x: Float, t: Float, y: Float) = 0.8f
    private val torches = ArrayList<Int>(); private var boats: Row? = null; private var lights: Row? = null; private val houses = ArrayList<Int>()
    override fun furnish(land: Land, set: WingSet) {
        for ((i, t) in floatArrayOf(420f, 1010f, 1540f).withIndex()) set.put(set.row(WingWorks.arch("warm", 0xC8AE92, Mat.ROCK), 1600f), px(t), py(t) + 6f, -t, 0.25f * (i - 1), 1.2f)
        val kinds = arrayOf(WingKit.house(), WingKit.tower(), WingKit.pavilion()); val sl = FloatArray(2)
        for (i in 0 until 1100) { val t = 500f + 2350f * chance(i, 11).pow(0.75f); val s = if (chance(i, 12) < 0.5f) -1f else 1f; val x = px(t) + s * (44f + 190f * chance(i, 13)); val y = land.at(x, t); land.slope(x, t, sl); if (y < 3f || y > 110f || abs(sl[0]) + abs(sl[1]) > 0.62f) continue; val k = chance(i, 14); set.put(set.row(kinds[if (k < 0.80f) 0 else if (k < 0.94f) 1 else 2], 2200f), x, y + 0.8f, -t, chance(i, 15) * TAU_F, 0.95f + 0.4f * chance(i, 16)) }
        for ((i, t) in floatArrayOf(620f, 1840f, 2860f).withIndex()) { val x = px(t) + floatArrayOf(58f, -52f, -86f)[i]; set.put(set.row(WingWorks.beacon(), 3000f), x, 1f, -t, 0f, floatArrayOf(1f, 1f, 1.5f)[i]); set.fire(x, 1f + 43.4f * floatArrayOf(1f, 1f, 1.5f)[i], -t, 0.34f, WingSet.GOLDEN, 1f, 60f) }
        val b = set.row(WingWorks.boat(), 1800f); boats = b; b.n = 0; for (i in 0 until 46) set.put(b, 0f, 0f, 0f)
        for (i in 0 until 12) { val t = 1700f + i * 95f; val s = if (i % 2 == 0) 1f else -1f; val x = set.rim(land, t, s, 1f); if (!x.isNaN()) set.put(set.row(WingWorks.pier(), 1400f), x - s * 16f, 0.4f, -t) }
        for ((i, t) in floatArrayOf(300f, 540f, 860f, 1130f, 1420f, 1700f, 1950f, 2110f).withIndex()) post(set, torches, t, if (i % 2 == 0) 14f else -14f, -7f, wet = true); WingFinish.perch(set, land, length)
        val l = set.row(WingWorks.lantern(), 900f, false); lights = l; l.n = 0; for (i in 0 until 90) set.put(l, 0f, -50f, 0f, 0f, 0f)
    }
    override fun script(c: Course, set: WingSet) { c.fires(set, torches); c.openAt += listOf(740f, 1300f, 1980f); c.drafts += Draft(960f, 9f, 0f, 9f); c.drafts += Draft(2030f, -9f, 0f, 9f) }
    override fun begin(s: WingSim, stage: WingStage) { val l = lights; if (l != null) for (i in 0 until l.n) l.size(i, 0f) }
    override fun live(s: WingSim, stage: WingStage, dt: Float) {
        val t0 = stage.clock; stage.near = 0.5f; val b = boats; if (b != null) for (i in 0 until b.n) { val sp = if (chance(i, 21) < 0.5f) 2.2f else -2.6f; val t = 90f + (((i * 61f + t0 * sp) % 2900f) + 2900f) % 2900f; var x = px(t) + (if (i % 2 == 0) 1f else -1f) * (15f + 52f * chance(i, 22)); x += (if (i % 2 == 0) 1f else -1f) * 78f * room(t, 90f, 190f); if (s.land.at(x, t) > -4f) x = px(t) + 8f * (chance(i, 23) - 0.5f); val yaw = (if (sp > 0) 0f else PI_F) - kotlin.math.atan2(px(t + 4f) - px(t - 4f), 8f); b.move(i, x, 0.35f + 0.16f * sin(t0 * 1.1f + i), -t); b.turn(i, yaw, 0.03f * sin(t0 * 0.9f + i), 0.05f * sin(t0 * 1.3f + i * 2f)); b.size(i, 0.95f + 0.5f * chance(i, 24)) }
        // le faisceau du phare
        val hs = s.land.set.hearths; for (j in 0..2) { val h = hs[j]; val a = t0 * 0.7f + j; stage.sprites.add(h.x + cos(a) * 26f, h.y, h.z + sin(a) * 26f, 30f, 1f, 0.82f, 0.5f, 0.10f * abs(cos(a)), 0f, Sprites.GLOW); stage.sprites.stretch(0.35f) }
        val l = lights; if (l != null && s.state == WingSim.State.FEAST) for (i in 0 until l.n) { val u = (s.since - 1.2f - i * 0.05f).coerceAtLeast(0f); if (u <= 0f) continue; val a = i * 2.39996f; val r = 12f + 62f * chance(i, 31); l.move(i, s.x + cos(a + u * 0.02f) * r, s.perchY - 12f + u * (1.8f + 1.3f * chance(i, 32)) + 0.4f * sin(u + i), -s.perchT + sin(a + u * 0.02f) * r - 12f); l.size(i, 0.9f * step01(0f, 1f, u)); l.turn(i, u * 0.3f + i) }
    }
}

/** 7. Le grand volcan : orgues de basalte, fleuve de lave, braises ; au bout, la montagne gronde. */
internal class FirePlan : WingPlan("fire", 71, 2800f), WingAlive {
    override val foe = Foe(Foe.TORTOISE, 2610f, 1.5f, 7.5f, 3)
    override val post = floatArrayOf(2250f, 2400f, 2.83f, 0.16f)
    override val mood = WingMood(yaw = -0.35f, pitch = 0.16f, sunC = lin(0xFF9A5A, 1.9f), skyC = lin(0x9A90C8, 1.35f), gndC = lin(0xFF6A26, 1.15f), zenith = lin(0x2A2A4C, 0.85f), horizon = lin(0x9C5A6C, 0.80f), glow = lin(0xFF8A40, 1.0f), air = floatArrayOf(0.0010f, 0.0050f, 0f, 1f), clouds = floatArrayOf(0.80f, 0.28f), sea = floatArrayOf(0f, 1f, 0f), expo = 1.04f, grade = floatArrayOf(1.12f, 1.14f, 0.045f, 0.03f))
    override val soil = Soil(lin(0x4C4442), lin(0x6A5E54), lin(0x423A3C), lin(0x8A786C), lin(0xE8E0DC), lin(0x4A342C), lin(0x2A2A24), lin(0x3E3A2C), 1500f, 60f, lin(0x40100A), lin(0xFF7A20), 1f); override val drift = WingAir.EMBERS; override val water = 0f
    private val vx = 40f; private val vt = 4050f; private fun river(t: Float) = px(t) + 12f * sin(t * 0.012f)
    override fun px(t: Float) = 72f * sin(t * 0.0033f + 0.9f) + 26f * sin(t * 0.0090f); override fun py(t: Float) = 31f + 8f * sin(t * 0.0058f) + 14f * step01(2350f, 2750f, t); override fun half(t: Float) = 20f; override fun lift(t: Float) = 10f
    override fun ground(x: Float, t: Float): Float { val n = noise; val dx = x - px(t); val c = n.ridge(x * 0.017f, t * 0.017f, 4); val d = abs(dx) + 26f * n.fbm(x * 0.011f, t * 0.011f, 3); val bed = abs(x - river(t)) + 9f * n.n(x * 0.03f, t * 0.03f); val pad = room(t); val w = mix(38f + 24f * (0.5f + 0.5f * sin(t * 0.0052f)), 126f, pad); var y = 3f + 3f * n.fbm(x * 0.03f, t * 0.03f, 3) * (1f - 0.7f * pad) - 9f * (1f - step01(13f, 26f, bed)) * (1f - room(t, 60f, 110f)); y += (56f + 26f * n.n(t * 0.005f, 7f)) * step01(w, w + 22f, d + c * 10f); y += step01(w + 40f, w + 480f, d) * 300f * n.ridge(x * 0.0021f, t * 0.0021f, 6)
        val r = sqrt((x - vx) * (x - vx) + (t - vt) * (t - vt)); val k = step01(1250f, 900f, r); if (r < 1300f) { val cone = 820f * (1f - r / 1250f).coerceAtLeast(0f).pow(1.55f) * (1f + 0.10f * n.ridge(x * 0.006f, t * 0.006f, 4)); val top = 560f; y = mix(y, max(3f, if (r < 170f) top - 70f * step01(170f, 90f, r) else min(cone + 60f * c * step01(1000f, 600f, r), top + 30f)), k) }; return y }
    private val torches = ArrayList<Int>(); private var cage = -1; private val cageAt = 1560f; private val towers = ArrayList<FloatArray>()
    override fun furnish(land: Land, set: WingSet) {
        for (i in 0 until 210) { val t = 90f + i * 14f; val s = if (chance(i, 1) < 0.5f) -1f else 1f; val x = px(t) + s * (24f + 74f * chance(i, 2)); if (away(x, t) < 112f || t in 2300f..2620f && abs(x - px(t)) < 70f) continue; set.put(set.row(WingWorks.basalt(i % 3), 1500f), x, land.at(x, t) + 2f, -t, chance(i, 3) * 6f, 0.7f + 0.8f * chance(i, 4)) }
        for ((i, t) in floatArrayOf(480f, 1000f, 1090f, 1330f, 1800f, 1890f, 2140f).withIndex()) { val x = px(t) + (if (i % 2 == 0) 9f else -9f); set.put(set.row(WingWorks.basalt(i % 3), 1500f), x, py(t) - 15f, -t, 0f, 0.62f); towers += floatArrayOf(t, x) }
        for (t in floatArrayOf(330f, 900f, 1680f)) set.put(set.row(WingWorks.arch("fire", 0x5A5250, Mat.ROCK), 1600f), px(t), py(t) + 5f, -t, 0f, 1.15f)
        for (i in 0 until 26) { val t = 180f + i * 98f; val s = if (chance(i, 5) < 0.5f) -1f else 1f; val x = set.rim(land, t, s, 38f); if (!x.isNaN()) set.spout(x - s * 1f, 40f, t, -s, 0f, 7f + 6f * chance(i, 6), 0f, hot = true) }
        for ((i, t) in floatArrayOf(410f, 800f, 1200f, 1450f, 1980f, 2210f).withIndex()) post(set, torches, t, if (i % 2 == 0) -13f else 13f, -5f, 0x82746E); set.put(WingWorks.rock(), px(cageAt) + 4f, py(cageAt) + 0.3f, -cageAt, 1f, 0.8f, 0x8A7E78); for (j in 0 until 6) { val a = -PI_F / 2f + (j - 2.5f) * 0.30f; set.flow(land, vx + cos(a) * 172f, vt + sin(a) * 172f, cos(a), sin(a), 8f + 7f * chance(j, 9), 36 + (18 * chance(j, 10)).toInt(), 13f, 9f) }; cage = set.put(WingWorks.cage("stone", 0x4A4442, Mat.ROCK), px(cageAt) + 4f, py(cageAt) + 1.2f, -cageAt); WingFinish.perch(set, land, length)
    }
    override fun script(c: Course, set: WingSet) { c.fires(set, torches); for (q in towers) c.blocks += Block(q[0], q[1], -40f, py(q[0]) + 7f, 5f, 5f); c.melt(Target.FRIEND, cageAt, px(cageAt) + 4f, py(cageAt) + 1.8f, 4f, set.row(WingWorks.cage("stone", 0x4A4442, Mat.ROCK)), cage); c.openAt += listOf(660f, 1250f, 2040f); c.drafts += Draft(720f, 0f, 0f, 12f); c.drafts += Draft(1740f, 8f, 0f, 9f) }
    private var next = 2f; private var hot = 0f; private class Rock(val x: Float, val y: Float, val t: Float, val vx: Float, val vy: Float, val vt: Float) { var a = 0f }; private val rocks = ArrayList<Rock>()
    override fun begin(s: WingSim, stage: WingStage) { rocks.clear(); next = 2f; hot = 0f }
    override fun live(s: WingSim, stage: WingStage, dt: Float) {
        val sp = stage.sprites; val c = stage.clock; val y0 = 575f; val feast = s.state == WingSim.State.FEAST && s.since > 1f; hot = max(0f, hot - dt * 0.35f); next -= dt; if (next < 0f || (feast && next > 1.2f)) { next = if (feast) 1.0f else 9f + 6f * stage.fx.rnd(); hot = 1f; stage.quake = max(stage.quake, if (feast) 0.5f else 0.7f); s.tell(WingEvent.RUMBLE); for (i in 0 until 26) { val a = stage.fx.rnd() * TAU_F; val v = 12f + 40f * stage.fx.rnd(); rocks += Rock(vx, y0, vt - 60f, cos(a) * v, 75f + 75f * stage.fx.rnd(), sin(a) * v) } }
        // la colonne de fumée, rougie d'en dessous
        for (i in 0 until 26) { val u = (c * 0.018f + i / 26f) % 1f; val h = u * 620f; val r = 60f + 190f * u; val lit = (1f - u).pow(4f) * (0.16f + 0.8f * hot); sp.add(vx + 190f * u * u + 34f * sin(i * 2.3f + c * 0.05f), y0 + h, -vt + 30f * cos(i * 1.7f), r * 1.35f, 0.23f + 1.5f * lit, 0.15f + 0.55f * lit, 0.17f + 0.08f * lit, 0.96f * step01(0f, 0.08f, u) * step01(1f, 0.25f, u), 1f, Sprites.SMOKE, i + c * 0.02f, (i * 0.37f) % 1f); sp.stretch(-1f) }
        sp.add(vx, y0 + 60f, -vt, 330f, 1f, 0.40f, 0.12f, 0.45f + 0.75f * hot, 0f, Sprites.GLOW); sp.stretch(-1f); for (i in 0..4) sp.add(vx + (i - 2) * 30f, y0 + 70f + 90f * hot, -vt, (70f + 110f * hot) * (1f - 0.16f * abs(i - 2)), 1f, 0.46f, 0.13f, 0.4f + 0.6f * hot, 0.6f, Sprites.FLAME, (2 - i) * 0.13f, i * 0.21f); sp.stretch(-1f)
        val it = rocks.iterator(); while (it.hasNext()) { val r = it.next(); r.a += dt; val x = r.x + r.vx * r.a; val y = r.y + r.vy * r.a - 11f * r.a * r.a; val t = r.t + r.vt * r.a; if (y < 60f || r.a > 14f) { it.remove(); continue }; for (k in 0..2) { val a = (r.a - k * 0.16f).coerceAtLeast(0f); sp.add(r.x + r.vx * a, r.y + r.vy * a - 11f * a * a, -(r.t + r.vt * a), 17f - 4f * k, 1f, 0.48f, 0.14f, (0.95f - 0.3f * k) * step01(14f, 9f, r.a), 0f, Sprites.GLOW); sp.stretch(-1f) } }
    }
}

/** 8. La nuit des îles : l'aurore, des îles qui flottent au-dessus des nuages, des lanternes, et de grandes baleines. */
internal class IslesPlan : WingPlan("isles", 83, 2900f), WingAlive {
    override val foe = Foe(Foe.OWL, 2710f, 14f, 6.4f)
    override val post = floatArrayOf(860f, 1300f, 2.6f, 0.4f)
    override val mood = WingMood(yaw = -0.50f, pitch = 0.52f, sunC = lin(0xA8C4FF, 1.35f), skyC = lin(0x5674C8, 0.62f), gndC = lin(0x4A5C98, 0.45f), zenith = lin(0x0C1638, 0.75f), horizon = lin(0x3A5A94, 0.62f), glow = lin(0x9CC0FF, 0.7f), air = floatArrayOf(0.00095f, 0.0030f, 0f, 1f), clouds = floatArrayOf(0.30f, 0.20f), sea = floatArrayOf(-62f, 78f, 0.92f), expo = 1.28f, night = 1f, aurora = 1f, stars = 1f, grade = floatArrayOf(1.14f, 1.08f, 0.01f, 0.05f))
    override val soil = Soil(lin(0x4E7040), lin(0x7C9458), lin(0x54546A), lin(0x9C98A8), lin(0xE8F0FF), lin(0x8A8A90), lin(0x2A4A3A), lin(0x5C8058), 2000f, 60f, lin(0x0E2A44), lin(0x3FA79A)); override val airy = true; override val drift = WingAir.FIREFLIES
    override fun px(t: Float) = 80f * sin(t * 0.0032f) + 34f * sin(t * 0.0076f + 1f); override fun py(t: Float) = 66f + 16f * sin(t * 0.0041f) + 9f * sin(t * 0.0103f); override fun half(t: Float) = 25f; override fun lift(t: Float) = 14f; override fun ground(x: Float, t: Float) = -420f; override fun perchY() = py(length) - 6f
    private class Isle(val x: Float, val y: Float, val t: Float, val s: Float, val k: Int, val yaw: Float); private val isles: List<Isle> by lazy { val o = ArrayList<Isle>(); for (i in 0 until 86) { val t = 60f + i * 38f + 26f * (chance(i, 1) - 0.5f); val g = if (i % 2 == 0) 1f else -1f; val far = chance(i, 2); val s = 0.55f + 1.5f * chance(i, 3).pow(2) + far * 0.9f; val d = 30f + 21f * s + 190f * far * far; if (t > length - 90f && d < 90f || room(t, 200f, 201f) > 0f && d < 175f || t > 2340f && d < 85f) continue; o += Isle(px(t) + g * d, py(t) + (chance(i, 4) - 0.55f) * (34f + 60f * far), t, s, i % 3, chance(i, 5) * TAU_F) }; o += Isle(px(length), perchY() - 9.4f, length + 6f, 2.5f, 1, 0.6f); o }
    override fun groves(): List<FloatArray> { val o = ArrayList<FloatArray>(); for ((i, e) in isles.withIndex()) { val home = e.t > length - 10f; for (j in 0 until (4 + 7 * e.s).toInt()) { val a = j * 2.39996f + i; val r = 20f * e.s * (if (home) 0.86f else sqrt((j + 0.6f) / (4 + 7 * e.s)) * 0.78f); if (home && sin(a) > -0.15f) continue; o += floatArrayOf(e.x + cos(a) * r, e.y + e.s * (3.3f - 2.4f * (r / (20f * e.s)).pow(2)) - 0.8f, e.t + sin(a) * r, 0.55f + 0.75f * chance2(i, j, 6), if (chance(i, 7) < 0.55f) 1f else 0f) } }; return o }
    private val torches = ArrayList<Int>(); private var whales: Row? = null; private var lights: Row? = null
    override fun furnish(land: Land, set: WingSet) {
        for ((i, e) in isles.withIndex()) { set.put(set.row(WingWorks.island(e.k), 1500f), e.x, e.y, -e.t, e.yaw, e.s); val k = chance(i, 8); if (e.t < length - 10f) { if (e.s > 1.0f && k < 0.5f) set.put(set.row(if (k < 0.18f) WingKit.tower() else if (k < 0.34f) WingKit.pavilion() else WingKit.house(), 1500f), e.x, e.y + 3.4f * e.s + 0.6f, -e.t, k * 40f, 0.8f); if (k > 0.45f) { val a = if (e.x > px(e.t)) PI_F else 0f; set.spout(e.x + cos(a) * 19.5f * e.s, e.y + 0.2f * e.s, e.t, cos(a), 0f, 2.6f * e.s, e.y - 85f, fade = true) } } }
        for ((i, t) in floatArrayOf(360f, 600f, 1010f, 1260f, 1500f, 1900f, 2150f).withIndex()) { val x = px(t) + (if (i % 2 == 0) 15f else -15f); val y = py(t) - 7f; set.put(set.row(WingWorks.island(i % 3), 1500f), x, y - 1.6f, -t, i * 1f, 0.40f); set.put(WingKit.brazier(), x, y, -t); torches += set.fire(x, y + 3.5f, -t, 1.4f, lit = 0f, reach = 34f) }
        set.put(set.row(WingKit.bridge(120f, 20f), 1600f), px(1700f), py(1700f) + 15f, -1700f); set.put(WingKit.bowl(), px(length), perchY() - 0.4f, -length - 9f, 0f, 0.70f); set.put(set.row(WingKit.perch(), 2600f), px(length), perchY(), -length)
        val w = set.row(WingWorks.whale(), 2600f, false, WingWorks.SWIM); whales = w; w.n = 0; for (i in 0 until 4) set.put(w, 0f, 0f, 0f, 0f, 5f); val l = set.row(WingWorks.lantern(), 700f, false); lights = l; l.n = 0; for (i in 0 until 230) set.put(l, 0f, 0f, 0f, 0f, 0.8f)
    }
    override fun script(c: Course, set: WingSet) { c.fires(set, torches); c.openAt += listOf(820f, 1600f, 2230f); c.drafts += Draft(700f, 9f, 0f, 9f); c.drafts += Draft(1420f, -9f, 0f, 9f); c.drafts += Draft(2060f, 0f, 0f, 9f) }
    override fun begin(s: WingSim, stage: WingStage) {}
    override fun live(s: WingSim, stage: WingStage, dt: Float) {
        val c = stage.clock; val w = whales; if (w != null) for (i in 0 until w.n) { val lag = floatArrayOf(60f, 170f, -30f, 330f)[i]; val g = floatArrayOf(-1f, 1f, 1f, -1f)[i]; val f = if (s.state == WingSim.State.FEAST) step01(0f, 9f, s.since) else 0f; val t = s.t + lag + 34f * sin(c * 0.05f + i * 2f) - f * 0f; val wide = 95f * room(t, 200f, 380f); val x = px(t) + g * (wide + 62f + 26f * i + 9f * sin(c * 0.11f + i)); val y = py(t) - 26f + 9f * i + 9f * sin(c * 0.17f + i * 1.7f) + f * 30f; val x2 = px(t + 8f) + g * (wide + 62f + 26f * i + 9f * sin((c + 0.3f) * 0.11f + i)); w.move(i, x, y, -t); w.turn(i, -kotlin.math.atan2(x2 - x, 8f), 0.10f * cos(c * 0.17f + i * 1.7f), 0.08f * sin(c * 0.2f + i)); w.size(i, floatArrayOf(5.5f, 7f, 3.2f, 8f)[i]) }
        val l = lights; if (l != null) { val base = (s.t / 5f).toInt() - 10; for (i in 0 until l.n) { val j = base + ((i - base) % l.n + l.n) % l.n; val t = j * 5f; val a = chance(j, 41) * TAU_F; val r = 28f + 95f * chance(j, 42) + 70f * room(t, 130f, 230f); val y = py(t) + sin(a) * r * 0.55f + 2.5f * sin(c * 0.4f + j); l.move(i, px(t) + cos(a) * r, y, -t); l.size(i, 0.55f + 0.7f * chance(j, 43)); l.turn(i, c * 0.2f + j) } }
        mood.aurora = 1f + (if (s.state == WingSim.State.FEAST) 0.9f * step01(1f, 4f, s.since) else 0f)
    }
}
