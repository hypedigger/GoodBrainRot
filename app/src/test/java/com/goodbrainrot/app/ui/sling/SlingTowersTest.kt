package com.goodbrainrot.app.ui.sling

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

/** Les tours : assez nombreuses, bien construites, debout avant le tir, et toujours gagnables. */
class SlingTowersTest {
    @Test fun thereAreElevenTowersInEachOfTheFourSettings() {
        for (w in 0 until Worlds.COUNT) assertEquals(11, Towers.of(w).size)
        assertEquals(Towers.ALL.size, Towers.ALL.map { it.id }.toSet().size)
        for (t in Towers.ALL) {
            assertTrue("${t.id} ${t.blocks.size}", t.blocks.size in 5..SlingSim.MAX_BLOCKS)
            assertTrue("${t.id} is ${t.width} wide", t.width < 11.5f); assertTrue("${t.id} is ${t.height} high", t.height in 4f..9f || t.id == "s_domino")
            for (b in t.blocks) assertTrue("${t.id} colour", b.color >= 0)
            for (e in t.eyes) { val b = t.blocks[e.block]; assertTrue("${t.id}: an eye off its block", kotlin.math.abs(e.dx) <= b.w / 2 && kotlin.math.abs(e.dy) <= b.h / 2) }
        }
    }

    @Test fun blocksNeverStartInsideEachOther() {
        for (t in Towers.ALL) for ((i, a) in t.blocks.withIndex()) for (b in t.blocks.drop(i + 1)) if (a.yaw == 0f && b.yaw == 0f) {
            val ox = (a.w + b.w) / 2 - kotlin.math.abs(a.x - b.x); val oy = (a.h + b.h) / 2 - kotlin.math.abs(a.y - b.y); val oz = (a.d + b.d) / 2 - kotlin.math.abs(a.z - b.z)
            assertTrue("${t.id}: overlap", minOf(ox, oy, oz) < 0.02f)
        }
    }

    @Test fun everyTowerWaitsWithoutMoving() {
        for (t in Towers.ALL) {
            val s = SlingSim(); s.load(t, if (t.world == Worlds.SKY) 9f else 0f)
            repeat(120) { s.step() }
            assertEquals(t.id, 0, s.fallenN); assertTrue(t.id, s.calm())
        }
    }

    /** La réaction en chaîne : un seul tir bien visé couche presque tout. */
    @Test fun oneThrowStartsTheWholeChain() {
        for (id in listOf("m_giants", "b_spiral", "s_domino", "s_fan", "k_bridge")) { val t = Towers.byId(id)!!; var best = 0; val line = StringBuilder("%-9s %2d blocks, one throw:".format(id, t.blocks.size))
            for (f in 0 until Fruit.COUNT) { val s = SlingSim(); s.load(t, if (t.world == Worlds.SKY) 9f else 0f); val a = t.blocks.maxByOrNull { it.z }!!; shoot(s, f, a.x, a.y); settle(s); best = maxOf(best, s.fallenN); line.append(" ${s.fallenN}") }
            println(line); assertTrue("$id: $best of ${t.blocks.size}", best >= t.blocks.size * 0.6f) }
    }

    @Test fun towersThatStandReallyStand() {
        for (t in Towers.ALL.filter { it.stands }) {
            val s = SlingSim(); s.load(t, if (t.world == Worlds.SKY) 9f else 0f)
            for (i in 0 until s.blocks) s.p.wake(i)          // réveillée : elle doit tenir par elle-même
            var worst = 0f
            repeat(420) { s.step() }
            for (i in 0 until s.blocks) if (s.p.alive[i]) { val x = s.p.px[i] - s.x0[i]; val y = s.p.py[i] - s.y0[i]; val z = s.p.pz[i] - s.z0[i]; worst = maxOf(worst, sqrt(x * x + y * y + z * z)) }
            println("%-11s stands: worst drift %.3f, awake %d, fallen %d".format(t.id, worst, s.p.awakeCount, s.fallenN))
            assertEquals("${t.id} falls on its own", 0, s.fallenN); assertTrue("${t.id} drifts $worst", worst < 0.3f)
        }
    }

    /** Tir vers le point (x, y) de la face avant de la tour, comme le fait un enfant qui vise. */
    private fun shoot(s: SlingSim, fruit: Int, x: Float, y: Float) {
        val sp = 22f; val dz = SlingSim.SLING_Z - 0.7f; val t = dz / sp
        s.launch(fruit, 0f, SlingSim.SLING_Y, SlingSim.SLING_Z, x / t, (y - SlingSim.SLING_Y) / t - SlingSim.GRAVITY * t / 2f, -sp)
    }

    /** Le vrai geste du jeu : quelle que soit la force, le fruit arrive entre le pied et le sommet de la tour. */
    @Test fun pullingHarderNeverFliesOverTheTower() {
        val v = FloatArray(3)
        for (h in listOf(1f, 4f, 6f, 9f)) {
            var before = -1f
            for (p in 1..10) {
                SlingSim.aim(0f, p / 10f, h, v)
                val t = (SlingSim.SLING_Z - 1f) / -v[2]; val y = SlingSim.SLING_Y + v[1] * t + SlingSim.GRAVITY * t * t / 2f
                assertTrue("height $h pull $p: $y", y > 0.3f && y < maxOf(h, 2.2f) && y > before); before = y
            }
        }
    }

    /** Un petit qui tire n'importe comment, à peu près tout droit, finit toujours par gagner. */
    @Test fun aClumsyChildAlwaysWins() {
        val v = FloatArray(3); var sum = 0; var worst = 0
        for (t in Towers.ALL) for (f in 0 until Fruit.COUNT) {
            val s = SlingSim(); s.load(t, if (t.world == Worlds.SKY) 9f else 0f); var throws = 0
            while (s.fallenN < s.need && throws < 25) {
                val a = SlingSim.rnd(throws * 7 + f, 11); val b = SlingSim.rnd(throws * 5 + f, 12)
                SlingSim.aim((a - 0.5f) * 0.7f, 0.25f + 0.75f * b, s.height(), v)
                s.launch(f, 0f, SlingSim.SLING_Y, SlingSim.SLING_Z, v[0], v[1], v[2]); throws++; settle(s)
            }
            assertTrue("${t.id} fruit $f: ${s.fallenN}/${s.need} after $throws clumsy throws", s.fallenN >= s.need)
            sum += throws; worst = maxOf(worst, throws)
        }
        println("clumsy child: mean %.1f throws, worst %d".format(sum / (Towers.ALL.size * Fruit.COUNT.toFloat()), worst))
    }

    private fun settle(s: SlingSim) { var k = 0; while (k < 480 && (k < 60 || !s.calm())) { s.step(); k++ } }

    @Test fun everyFruitCanBeatEveryTower() {
        val ns = LongArray(Towers.ALL.size); var steps = 0
        for ((ti, t) in Towers.ALL.withIndex()) {
            val line = StringBuilder("%-11s %2d blocks (need %2d):".format(t.id, t.blocks.size, SlingSim().also { it.load(t, 0f) }.need))
            for (f in 0 until Fruit.COUNT) {
                val s = SlingSim(); s.load(t, if (t.world == Worlds.SKY) 9f else 0f)
                var throws = 0; var first = 0
                while (s.fallenN < s.need && throws < 9) {
                    // on vise le cube debout le plus proche du milieu de ce qui reste
                    val up = (0 until s.blocks).filter { s.p.alive[it] && !s.fallen[it] }
                    val aim = up.minByOrNull { kotlin.math.abs(s.p.py[it] - s.height() * 0.55f) + 0.3f * kotlin.math.abs(s.p.px[it]) }!!
                    shoot(s, f, s.p.px[aim], s.p.py[aim]); throws++
                    val t0 = System.nanoTime(); settle(s); ns[ti] += System.nanoTime() - t0; steps++
                    if (throws == 1) first = s.fallenN
                }
                line.append("  %d:%d(%d)".format(f, throws, first))
                assertTrue("${t.id} fruit $f: ${s.fallenN}/${s.need} after $throws throws", s.fallenN >= s.need)
            }
            println(line)
        }
        println("mean time to simulate one throw: %.1f ms".format(ns.sum() / 1e6 / steps))
    }
}
