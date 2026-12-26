package com.goodbrainrot.app.ui.puffer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PufferWorldTest {
    /** Looks ahead and holds when the next thing of interest is higher, or an urchin is about to touch. */
    private fun play(rules: PufferRules, seed: Long, skill: Boolean, limit: Float = 600f): PufferWorld {
        val w = PufferWorld(rules, seed)
        while (!w.over && w.time < limit) {
            if (skill) {
                val u = w.urchins.firstOrNull { !it.hit && it.x - w.x in -0.5f..(w.speed * 0.42f + 1.5f) && abs(it.y - w.y) < 2.1f }
                val p = w.passes.firstOrNull { it.x > w.x - 1.8f && it.x - w.x < 5f }; val g = w.glows.firstOrNull { !it.eaten && it.x > w.x + 0.2f }
                val aim = p?.let { (it.low + it.high) / 2f } ?: g?.y ?: 5f
                w.hold = u != null || w.y + w.vy * 0.16f < aim - 0.1f
            }
            w.step(1f / 60f); assertTrue(w.y in 0f..10f); while (w.events.isNotEmpty()) w.events.removeFirst()
        }
        return w
    }

    @Test fun `playing pays, doing nothing ends the game`() {
        for ((name, rules) in listOf("small" to PufferRules.SMALL, "middle" to PufferRules.MIDDLE, "big" to PufferRules.BIG)) {
            val good = (1L..20L).map { play(rules, it, true) }; val idle = (1L..20L).map { play(rules, it, false) }
            println("PUFFER $name: robot ${good.map { it.time }.sorted()[10].toInt()} s, score ${good.map { it.score }.sorted()[10]} ; idle ${idle.map { it.time }.sorted()[10].toInt()} s, score ${idle.map { it.score }.sorted()[10]}")
            assertTrue("$name: the robot should do better", good.sumOf { it.score } > idle.sumOf { it.score } * 1.5)
            assertTrue("$name: doing nothing must end", idle.count { it.over } >= 15)
        }
    }

    @Test fun `round he bounces urchins and cannot eat, slim he eats and is hurt`() {
        fun meet(hold: Boolean): Pair<Int, Int> { val w = PufferWorld(PufferRules.MIDDLE, 1); w.hold = hold; repeat(60) { w.step(1f / 60f) }; w.glows.clear(); w.urchins.clear(); w.events.clear()
            w.urchins.add(Urchin(w.x + 0.6f, w.y, 0.52f, 1f)); w.step(0.02f); val e = w.events.toList(); return e.count { it is PufferEvent.Boing } to e.count { it is PufferEvent.Ouch } }
        assertEquals(1 to 0, meet(true)); assertEquals(0 to 1, meet(false))
        val w = PufferWorld(PufferRules.MIDDLE, 1); w.hold = true; repeat(60) { w.step(1f / 60f) }; w.glows.clear(); w.glows.add(Glow(w.x + 0.4f, w.y, 1)); w.step(0.02f); assertTrue(!w.glows[0].eaten)
    }

    @Test fun `every passage lets the slim fish through`() {
        for (rules in listOf(PufferRules.SMALL, PufferRules.MIDDLE, PufferRules.BIG)) for (seed in 1L..20L) { val w = play(rules, seed, true, 60f); for (p in w.passes) assertTrue(p.high - p.low > 2f * PufferWorld.ROUND + 0.5f) }
    }
}
