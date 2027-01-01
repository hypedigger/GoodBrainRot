package com.goodbrainrot.app.ui.marble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.sqrt

/** La pluie de billes, après la réussite : elle se termine toujours, rien ne reste coincé, et la réussite ne change pas. */
class MarbleRainTest {
    private class Seen(val sim: MarbleSim) { var deep = 0f; var bad = 0; var pairs = 0; var longest = 0f; var end = 0f; val said = HashMap<Ev, Int>() }
    private fun crossed(b: Board): MarbleSim { val m = MarbleSim(b); while (m.t < 60f && !m.over) { m.tick(); m.events.clear() }; return m }
    private fun rain(m: MarbleSim, n: Int = 60, sky: Float = m.board.h + 4f, stay: Boolean = false): Seen {
        val s = Seen(m); val still = HashMap<Int, Float>(); m.sky = sky; m.pour(n, stay); var k = 0
        while (!m.rained) {
            m.tick(); for (e in m.events) s.said[e.ev] = (s.said[e.ev] ?: 0) + 1; m.events.clear(); assertTrue("never ends", m.rainT < 10f)
            for (q in m.balls) if (q.rain && !q.out) { assertTrue("lost", !q.x.isNaN() && !q.y.isNaN() && !q.z.isNaN() && q.y > -1f); if (q.moving && q.speed < 0.05f) { still[q.id] = (still[q.id] ?: 0f) + MarbleSim.DT; s.longest = max(s.longest, still[q.id]!!) } else still[q.id] = 0f }
            if (++k % 8 == 0) for (i in m.balls.indices) for (j in i + 1 until m.balls.size) { val a = m.balls[i]; val b = m.balls[j]; if (a.out || b.out || a.fade > 0f || b.fade > 0f || (!a.moving && !b.moving)) continue; val d = sqrt((a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y) + (a.z - b.z) * (a.z - b.z)); if (d > 2f * BR) continue; s.pairs++; s.deep = max(s.deep, 2f * BR - d); if (d < 1.5f * BR) s.bad++ }
        }
        s.end = m.rainT; return s
    }
    private fun all(): List<Pair<String, Board>> = Puzzles.ALL.map { "puzzle ${it.index + 1}" to it.solved() } + Machines.ALL.filter { it.id != "endless" }.map { it.id to it.board() }

    /** Le son parcourt la liste des billes sur un autre fil pendant que la pluie en ajoute. */
    @Test fun theSoundListensWhileItRains() {
        val m = crossed(Puzzles.ALL[0].solved()); m.sky = m.board.h + 4f; val stop = java.util.concurrent.atomic.AtomicBoolean(false); val err = java.util.concurrent.atomic.AtomicReference<Throwable?>(null)
        val ear = Thread { val e = MarbleEar(); try { while (!stop.get()) e.read(m) } catch (x: Throwable) { err.set(x) } }; ear.start(); Thread.sleep(50)
        m.pour(60); while (!m.rained) { m.tick(); m.events.clear() }; stop.set(true); ear.join(5000); err.get()?.let { throw AssertionError("the sound crashed", it) }
    }
    @Test fun onEveryPlan() {
        for ((name, b) in all()) {
            val m = crossed(b); val home = m.home; val rung = m.rung; val n0 = m.balls.size; val s = rain(m); val drops = m.balls.filter { it.rain }
            println("$name end %.1f drops ${drops.size} bucket ${drops.count { it.mode == Marble.Mode.BUCKET }} table ${drops.count { it.hop && !it.out }} out ${drops.count { it.out }} deep %.2f bad ${s.bad}/${s.pairs} still %.2f ${s.said}".format(s.end, s.deep, s.longest))
            assertEquals("$name home", home, m.home); assertEquals("$name rung", rung, m.rung)
            // celles qui roulent encore sur l’établi s’arrêtent toutes seules : la plus rapide met un peu plus de quatre secondes
            repeat(1440) { m.tick() }; m.events.clear()
            for (q in drops) assertTrue("$name: a marble hangs ${q.mode}", !q.moving || q.out)
            assertEquals(n0 + drops.size, m.balls.size); assertTrue("$name: ${drops.size} drops", drops.size >= 25); assertTrue("$name: hung ${s.longest} s", s.longest < 1.5f); assertTrue("$name: ${s.bad} overlaps", s.bad < 0.02f * drops.size * s.end * 30f)
        }
        for (z in Puzzles.ALL) { val m = MarbleSim(z.solved()); while (!z.won(m)) m.tick(); rain(m, 25, stay = true); repeat(240 * 14) { m.tick(); m.events.clear() }; assertTrue("puzzle ${z.index + 1} still running", m.balls.none { it.moving }); assertEquals("puzzle ${z.index + 1}", z.script.all.sumOf { if (it.part == Part.START) Blueprints.COUNTS[it.dial] else if (it.part == Part.GATE) 1 else 0 }, m.home) }
    }
}
