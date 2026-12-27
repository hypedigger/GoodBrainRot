package com.goodbrainrot.app.ui.dragon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** Le rival se dépasse et revient ; la grande créature se contourne sans jamais la toucher, et s'apaise. */
class WingFoesTest {
    private val withFoe = (0 until WingBook.LEVELS).filter { WingSimTest.land(it).plan.foe != null }
    private fun good(s: WingSim) {
        if (s.state != WingSim.State.FLY) { if (s.state == WingSim.State.WAIT) s.tap(); return }
        val o = s.orbs.firstOrNull { it.got == 0f && it.t > s.r + 6f }; val tx = o?.x ?: 0f; val ty = o?.y ?: 0f; val ex = tx - (s.ox + s.vx * 0.25f); if (abs(ex) > 0.8f) s.drag((ex * 0.012f).coerceIn(-0.03f, 0.03f)); s.holding = s.oy + s.vy * 0.25f < ty; s.fireHeld = s.aim != null
    }
    private fun fly(s: WingSim, play: (WingSim) -> Unit, look: (WingEvent, Float) -> Unit): Float { var n = 0; var done = false; while (!done && n++ < 30 * 260) { play(s); s.step(1 / 30f); while (true) { val e = s.poll() ?: break; look(e, n / 30f); if (e.type == WingEvent.DONE) done = true } }; assertTrue(done); return n / 30f }

    @Test fun every_land_has_its_great_creature_and_never_twice_the_same_in_a_row() { assertEquals(WingBook.LEVELS, withFoe.size); val k = withFoe.map { WingSimTest.land(it).plan.foe!!.kind }; assertEquals(setOf(0, 1, 2), k.toSet()); for (i in 1 until k.size) assertTrue("pays $i", k[i] != k[i - 1]) }
    @Test fun the_way_round_is_smooth_and_clear_of_the_ground() {
        for (i in withFoe) { val l = WingSimTest.land(i); val g = l.ring!!; println("${l.plan.id} tour ${g.length} m, yeux y ${g.y.minOrNull()}..${g.y.maxOrNull()}")
            var turn = 0f; for (k in 5 until g.n - 5) { turn = max(turn, abs(g.psi[k + 1] - g.psi[k]) / Ring.STEP); assertTrue("sol ${k * Ring.STEP}", g.y[k] > l.at(g.x[k], g.t[k]) + 10f); assertTrue("pente $k", abs(g.y[k + 1] - g.y[k]) < 1.3f) }; println("  virage le plus serré ${1f / turn} m, fin (${g.x.last() - g.cx}, ${g.y.last()}, ${g.t.last() - g.foe.t})"); assertTrue("virage ${1f / turn}", turn < 1f / 26f)
            // serpent et harfang : jamais dans le corps ni contre une lanterne
            if (g.foe.kind == Foe.SERPENT) { val c = Coil(); val o = FloatArray(3); c.shape(0f, 1f, FloatArray(4) { 1f }, 0f); val co = kotlin.math.cos(g.turn); val si = kotlin.math.sin(g.turn); for (b in 0 until 40) { c.at(b * Coil.GAP, o); val rx = -o[0] * g.foe.scale; val rt = o[2] * g.foe.scale; val x = g.cx + rx * co + rt * si; val t = g.foe.t - rx * si + rt * co; val y = g.foe.y + o[1] * g.foe.scale; var m = 1e9f; for (a in 0 until g.n) m = minOf(m, sqrt((g.x[a] - x) * (g.x[a] - x) + (g.t[a] - t) * (g.t[a] - t) + (g.y[a] - y) * (g.y[a] - y))); assertTrue("anneau $b : $m", m > 16f) } }
            if (g.foe.kind == Foe.OWL) for (a in 0 until g.n) { val dx = g.x[a] - g.cx; val dt = g.t[a] - g.foe.t; val d = sqrt(dx * dx + dt * dt); assertTrue("harfang $d ${g.y[a] - g.foe.y}", d > 50f || g.y[a] - g.foe.y < Giant.HOVER - 24f) }
            if (g.foe.kind == Foe.TORTOISE) for (a in 0 until g.n step 4) { val dx = (g.x[a] - g.cx) / g.foe.scale; val dt = (g.t[a] - g.foe.t) / g.foe.scale; val y = (g.y[a] - g.foe.y) / g.foe.scale; val h = sqrt(dx * dx / (4.6f * 4.6f) + dt * dt / (5.6f * 5.6f)); if (h < 1f && y < 11.6f && sqrt(dx * dx + dt * dt) < 2.9f) println("  au-dessus de la tour : $dx $y $dt"); assertTrue("carapace $dx $y $dt", h > 1.05f || y > 7.6f) } }
    }
    @Test fun a_good_child_soothes_it_and_an_idle_one_passes_all_the_same() {
        for (i in withFoe) for (band in 0..2) for (seed in intArrayOf(7, 1234)) for (idle in booleanArrayOf(false, true)) {
            val l = WingSimTest.land(i); val s = WingSim(l.plan, l, band, false, seed, seed % 2); val say = StringBuilder(); var from = 0f; var to = 0f
            val t = fly(s, { if (!idle) good(it) else if (it.state == WingSim.State.WAIT) it.tap() }) { e, a -> val k = when (e.type) { WingEvent.OVERTAKE -> "double"; WingEvent.PASSED -> "passe"; WingEvent.RACE -> "gagne"; WingEvent.GIANT -> { from = a; "eveil" }; WingEvent.SOOTHED -> "apaisee"; WingEvent.STOMP -> "pas"; WingEvent.DODGE -> "evite"; WingEvent.NEAR_PERCH -> { to = a; "perchoir" }; WingEvent.BUMP -> "choc"; WingEvent.LAMP -> "l"; else -> null }; if (k != null) say.append(" $k@${"%.0f".format(a)}") }
            println("${l.plan.id} âge $band ${if (idle) "sans rien faire" else "bien"} graine $seed : ${s.duel!!.lit}/${s.duel!!.lamps.size} lanternes, doublé ${s.rival!!.passes}, ${s.score}/${s.par}, ${s.bumps} chocs, duel ${to - from} s, vol $t s ;$say")
            if (!idle) { assertTrue("apaisée", s.duel!!.calm); assertTrue("doublé", s.rival!!.passes >= 1) } else if (band == 0) assertTrue("les petits l'apaisent toujours", s.duel!!.calm)
        }
    }
    /** Autour de la créature, la vraie caméra : le dragon de l'enfant reste entier dans l'image, couché comme debout. */
    @Test fun the_child_dragon_stays_in_the_picture_around_the_creature() {
        val home = listOf("src/main/assets/dragon", "app/src/main/assets/dragon").map { java.io.File(it) }.first { it.isDirectory }; val before = WingArt.files
        WingArt.files = object : WingFiles { override fun rgb(name: String): java.nio.ByteBuffer { return raw(name) }
            override fun raw(name: String): java.nio.ByteBuffer = java.nio.ByteBuffer.wrap(java.io.File(home, name).readBytes()) }
        try { val ready = WingStage::class.java.getDeclaredField("ready").apply { isAccessible = true }; val beast = Beast(WingArt.files!!.raw("dragon.bin"))
            for (shape in floatArrayOf(2.17f, 1.6f, 0.75f, 0.46f)) for (i in withFoe) { val l = WingSimTest.land(i); val st = WingStage(); st.aspect = shape; st.beast = beast; st.covered = true; val s = WingSim(l.plan, l, 0, false, 137, i % 2); ready.set(st, s); var done = false; var n = 0; var low = 0f
                while (!done && n++ < 30 * 260) { if (st.sim != null) good(s); st.update(1 / 30f); while (true) { val e = s.poll() ?: break; if (e.type == WingEvent.DONE) done = true }; if (!s.dueling) continue
                    val e = st.eye; val k = st.look; val tilt = { x: Float, y: Float, z: Float -> kotlin.math.atan2(y - e.y, sqrt((x - e.x) * (x - e.x) + (z - e.z) * (z - e.z))) }; low = max(low, kotlin.math.tan(tilt(k.x, k.y, k.z) - tilt(s.x, s.y, -s.t)) / kotlin.math.tan(st.fov * 0.0087266f)) }
                assertTrue(done); assertTrue("${l.plan.id} $shape : $low", low < 0.62f) }
        } finally { WingArt.files = before }
    }
}
