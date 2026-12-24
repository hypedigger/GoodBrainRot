package com.goodbrainrot.app.ui.dragon

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// ===========================================================================
// Les huit pays du royaume.
// ===========================================================================
internal object WingPlans { fun of(i: Int): WingPlan = when (i) { else -> BridgesPlan() } }

/** 1. La vallée des ponts : matin d'or, cascades, falaises claires et ponts très fins. */
internal class BridgesPlan : WingPlan("bridges", 11, 2900f) {
    override val mood = WingMood(yaw = 0.62f, pitch = 0.42f, sunC = lin(0xFFDDA6, 3.7f), skyC = lin(0x8FBBEF, 0.92f), gndC = lin(0x76804E, 0.40f), zenith = lin(0x2F6FC4, 0.85f), horizon = lin(0xBFD6E8, 1.0f), glow = lin(0xFFC67A, 2.0f),
        air = floatArrayOf(0.00100f, 0.0050f, 0f, 1f), clouds = floatArrayOf(0.50f, 0.22f), sea = floatArrayOf(150f, 70f, 0.32f), expo = 0.92f)
    override val soil = Soil(lin(0x506B2B), lin(0x8A9440), lin(0x6E685E), lin(0xB4A892), lin(0xF4F8FF), lin(0xA89A78), lin(0x2C4A26), lin(0x6A7E30), 330f, 70f, lin(0x0E3A44), lin(0x3FA79A))
    override val grove = Grove(110, 0.55f, 1.55f)
    override val water = 0f
    override fun px(t: Float) = 95f * sin(t * 0.00235f + 0.4f) + 38f * sin(t * 0.0061f + 1.9f) - 74f
    override fun py(t: Float) = 34f + 9f * sin(t * 0.0052f + 0.7f) + 6f * sin(t * 0.0131f)
    private fun river(t: Float) = px(t) + 17f * sin(t * 0.0125f + 0.8f)

    override fun ground(x: Float, t: Float): Float {
        val n = noise; val dx = x - px(t); val warp = n.fbm(x * 0.0105f, t * 0.0105f, 4)
        val side = if (dx > 0f) 1f else -1f; val d = abs(dx) + warp * 44f
        val open = 0.5f + 0.5f * sin(t * 0.0043f + side * 1.3f)                              // la vallée s'ouvre et se resserre
        val w = 46f + 30f * open; val bed = abs(x - river(t) + warp * 14f)
        var y = 2.2f + 3.5f * step01(18f, 60f, bed) + 2.2f * n.fbm(x * 0.03f, t * 0.03f, 3) - 6.5f * (1f - step01(9f, 24f, bed))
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
        if (y < 3.4f || y > 300f) return 0f
        val c = noise.fbm(x * 0.012f + 40f, t * 0.012f, 3); return step01(0.80f, 0.93f, flat) * step01(-0.14f, 0.12f, c + (if (y > 45f) 0.10f else -0.04f)) * (1f - step01(230f, 300f, y))
    }
    override fun leafy(x: Float, t: Float, y: Float) = 1f - step01(8f, 70f, y + noise.n(x * 0.02f, t * 0.02f) * 30f)
}
