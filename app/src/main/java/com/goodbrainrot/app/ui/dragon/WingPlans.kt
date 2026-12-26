package com.goodbrainrot.app.ui.dragon

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// ===========================================================================
// Les huit pays du royaume.
// ===========================================================================
internal object WingPlans { fun of(i: Int): WingPlan = when (i) { 1 -> GiantsPlan(); 2 -> PeaksPlan(); 3 -> HallsPlan(); 4 -> StormPlan(); 5 -> HarbourPlan(); 6 -> FirePlan(); 7 -> IslesPlan(); else -> BridgesPlan() } }

/** 1. La vallée des ponts : matin d'or, cascades, falaises claires et ponts très fins. */
internal class BridgesPlan : WingPlan("bridges", 11, 2670f) {
    override val foe = Foe(Foe.TORTOISE, 2480f, 0.6f, 7.5f)
    /** La vallée s'élargit autour de la tortue. */
    private fun wide(t: Float) = 1f - step01(95f, 250f, abs(t - foe.t))
    override val post = floatArrayOf(200f, 620f, 2.72f, 0.22f)
    override val mood = WingMood(yaw = 0.62f, pitch = 0.42f, sunC = lin(0xFFDDA6, 3.7f), skyC = lin(0x86B4EE, 0.74f), gndC = lin(0x76804E, 0.40f), zenith = lin(0x2A78D8, 0.95f), horizon = lin(0xC2DEF2, 1.0f), glow = lin(0xFFCF86, 1.9f),
        air = floatArrayOf(0.00088f, 0.0055f, 0f, 1f), clouds = floatArrayOf(0.50f, 0.22f), sea = floatArrayOf(125f, 95f, 0.62f), expo = 0.88f, grade = floatArrayOf(1.16f, 1.16f, 0.035f, 0.03f))
    override val soil = Soil(lin(0x47682A), lin(0x87923E), lin(0x5E5A54), lin(0xB2A690), lin(0xF4F8FF), lin(0xA89A78), lin(0x2C4A26), lin(0x6A7E30), 330f, 70f, lin(0x0E3A44), lin(0x3FA79A))
    override val grove = Grove(110, 0.55f, 1.55f)
    override val water = 0f
    override fun px(t: Float) = 95f * sin(t * 0.00235f + 0.4f) + 38f * sin(t * 0.0061f + 1.9f) - 74f
    override fun py(t: Float) = 34f + 9f * sin(t * 0.0052f + 0.7f) + 6f * sin(t * 0.0131f)
    private fun river(t: Float) = px(t) + 17f * sin(t * 0.0125f + 0.8f)

    override fun ground(x: Float, t: Float): Float {
        val n = noise; val dx = x - px(t); val warp = n.fbm(x * 0.0105f, t * 0.0105f, 4)
        val side = if (dx > 0f) 1f else -1f; val d = abs(dx) + warp * 44f
        val open = 0.5f + 0.5f * sin(t * 0.0043f + side * 1.3f)                              // la vallée s'ouvre et se resserre
        val pad = wide(t); val w = 46f + 30f * open + pad * (86f - 30f * open); val bed = abs(x - river(t) + warp * 14f)
        var y = 2.2f + 3.5f * step01(18f, 60f, bed) + 2.2f * n.fbm(x * 0.03f, t * 0.03f, 3) - 6.5f * (1f - step01(9f, 24f, bed)); if (pad > 0f) y = mix(y, y * 0.35f + 0.2f, pad * (1f - step01(60f, 100f, d)))
        // falaises en gradins
        val gap = step01(-0.10f, 0.25f, n.n(side * 7f + 3f, t * 0.0062f))                    // vallons latéraux
        val top = (62f + 40f * n.n(t * 0.0045f, side * 5f)) * (0.30f + 0.70f * gap); val chip = n.ridge(x * 0.022f, t * 0.022f, 4)
        val c1 = step01(w, w + 17f, d + chip * 9f); val c2 = step01(w + 34f, w + 56f, d + chip * 14f)
        y += top * (0.56f * c1 + 0.44f * c2) + 5f * chip * c1
        // au-dessus : prés en pente, puis la montagne
        val up = max(0f, d - w - 50f); y += up * 0.20f * (0.5f + 0.9f * n.n(x * 0.004f + 5f, t * 0.004f).let { abs(it) })
        val m = step01(95f, 560f, up); if (m > 0f) y += m * (430f * n.ridge(x * 0.00165f + 2f, t * 0.00165f, 7) + 90f * n.worn(x * 0.004f, t * 0.004f, 5))
        // tout au loin, la grande chaîne
        val fa = step01(700f, 2600f, abs(dx) + max(0f, t - length) * 0.9f); if (fa > 0f) y += fa * 760f * n.ridge(x * 0.00052f + 8f, t * 0.00052f + 3f, 6)
        return y
    }
    override fun wood(x: Float, t: Float, y: Float, flat: Float): Float {
        if (y < 3.4f || y > 300f || abs(x - px(t)) < 78f && abs(t - foe.t) < 105f) return 0f
        val c = noise.fbm(x * 0.012f + 40f, t * 0.012f, 3); return step01(0.80f, 0.93f, flat) * step01(-0.14f, 0.12f, c + (if (y > 45f) 0.10f else -0.04f)) * (1f - step01(230f, 300f, y))
    }
    override fun leafy(x: Float, t: Float, y: Float) = 1f - step01(8f, 70f, y + noise.n(x * 0.02f, t * 0.02f) * 30f)

    override fun furnish(land: Land, set: WingSet) {
        // les ponts : le dragon passe dessous
        for ((i, t) in floatArrayOf(330f, 610f, 1020f, 1080f, 1560f, 2020f, 2080f).withIndex()) {
            val y = py(t) + floatArrayOf(15f, 12f, 11f, 25f, 14f, 12f, 27f, 14f)[i]; val a = set.rim(land, t, -1f, y - 1f); val b = set.rim(land, t, 1f, y - 1f); val l = if (a.isNaN()) px(t) - 78f else a; val r = if (b.isNaN()) px(t) + 78f else b
            set.put(set.row(WingKit.bridge(r - l + 6f, min(26f, (r - l) * 0.24f)), 2200f), (l + r) / 2f, y, -t)
        }
        // les cascades
        for (i in 0 until 13) { val t = 210f + i * 150f + 60f * chance(i, 5); val s = if (chance(i, 6) < 0.5f) -1f else 1f; val x = set.rim(land, t, s, 40f); if (!x.isNaN()) set.cascade(land, x + s * 5f, t, -s, 0f, 22f + 18f * chance(i, 7), water) }
        // tours, pavillons et maisons au bord des falaises
        val town = arrayOf(WingKit.tower(), WingKit.pavilion(), WingKit.house()); val sl = FloatArray(2)
        for (i in 0 until 190) { val t = 120f + i * 15.5f; val s = if (chance(i, 8) < 0.5f) -1f else 1f; val d = 52f + 110f * chance(i, 9); val x = px(t) + s * d; val y = land.at(x, t); land.slope(x, t, sl); if (y < 26f || y > 170f || abs(sl[0]) + abs(sl[1]) > 0.55f || abs(t - foe.t) < 190f && d < 110f || set.splash(x, t, 17f)) continue; val k = chance(i, 10); if (noise.n(t * 0.004f + s * 9f, 3f) < -0.15f) continue
            set.put(town[if (k < 0.16f) 0 else if (k < 0.34f) 1 else 2], x, y + (if (k < 0.34f) 1.5f else 0.8f), -t, chance(i, 11) * TAU_F, if (k < 0.16f) 0.8f + 0.5f * chance(i, 12) else 0.85f + 0.3f * chance(i, 12)) }
        // vasques le long de la rivière, à allumer d'un souffle
        for ((i, t) in floatArrayOf(470f, 880f, 1240f, 1420f, 1740f, 1900f).withIndex()) { val s = if (i % 2 == 0) 1f else -1f; val x = px(t) + s * 20f; val y = py(t) - 5f; set.pillar(x, y, t, water, land.at(x, t) < water); torches += set.fire(x, y + 3.6f, -t, 1.5f, lit = 0f, reach = 34f) }
        WingFinish.perch(set, land, length)
    }
    private val torches = ArrayList<Int>()
    override fun script(c: Course, set: WingSet) { for (i in torches) { val h = set.hearths[i]; c.torch(-h.z, h.x, h.y, i) }; c.openAt += listOf(740f, 1660f, 1960f); c.drafts += Draft(1180f, 8f, 0f, 9f); c.drafts += Draft(1850f, -8f, 0f, 9f) }
}

/** Ce qui se retrouve dans chaque niveau. */
internal object WingFinish {
    fun perch(set: WingSet, l: Land, t: Float, x: Float = l.plan.px(t), y: Float = l.plan.perchY()) { set.put(set.row(WingKit.perch(), 2600f), x, y, -t, tint = if (l.plan.soil.lava > 0.5f) 0xA89892 else 0xFFFFFF); set.put(WingKit.bowl(), x, y - 0.4f, -t - 9f, 0f, 0.70f) }
}
