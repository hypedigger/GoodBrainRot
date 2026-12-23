package com.goodbrainrot.app.ui.ball

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** La boule jouée par des robots : un enfant habile, un petit qui va un peu n'importe où. */
class BallSimTest {
    private class Run(val time: Float, val r: Float, val stuck: Int, val quests: Int, val done: Boolean, val log: String, val longestWait: Float)

    /** [skill] 1 : va droit au but ; 0 : au hasard. */
    private fun play(town: Int, skill: Float, seed: Int, limit: Float = 420f): Run {
        val s = BallSim(BallTown.of(town), 5, seed); val rnd = Random(seed); val dt = 1f / 60f
        var goal = -1; var wander = 0f; var wx = 0f; var wy = 1f; val log = StringBuilder(); var next = 10f; var last = 0f; var wait = 0f; var count = 0; var stall = 0f
        while (!s.done && s.time < limit) {
            wander -= dt
            val slow = s.time > 1f && sqrt(s.vx * s.vx + s.vz * s.vz) < 0.25f * BallSim.speed(s.r); stall = if (slow) stall + dt else 0f
            if (stall > 0.5f) { val a = rnd.nextFloat() * 6.283f; wx = cos(a); wy = sin(a); goal = -1; wander = 0.9f; stall = 0f }      // coincé : on part ailleurs
            if (wander <= 0f) { wander = 0.6f + rnd.nextFloat() * 1.4f; if (rnd.nextFloat() < skill) goal = s.nearestWanted() else { goal = -1; val a = rnd.nextFloat() * 6.283f; wx = cos(a); wy = 0.3f + sin(a) } }
            if (goal >= 0 && s.o.state[goal] != BallObjects.WORLD) goal = if (skill > 0.8f) s.nearestWanted() else -1
            if (goal >= 0) {
                val dx = s.o.x[goal] - s.x; val dz = s.o.z[goal] - s.z; val d = sqrt(dx * dx + dz * dz).coerceAtLeast(1e-3f)
                wx = (cos(s.yaw) * dx + sin(s.yaw) * dz) / d; wy = (sin(s.yaw) * dx - cos(s.yaw) * dz) / d
            }
            s.inX = wx; s.inY = wy; s.step(dt)
            if (s.stuck != count) { count = s.stuck; wait = maxOf(wait, s.time - last); last = s.time }
            assertTrue("NaN", !s.x.isNaN() && !s.r.isNaN() && !s.y.isNaN())
            if (s.time > next) { log.append("%.0fs R=%.2f n=%d | ".format(s.time, s.r, s.stuck)); next += 10f }
        }
        return Run(s.time, s.r, s.stuck, s.questsDone, s.done, log.toString(), wait)
    }

    @Test fun rounds() {
        for (t in 0 until BallTown.COUNT) {
            val sim = BallSim(BallTown.of(t)); println("town $t : ${sim.o.n} objects")
            for (skill in floatArrayOf(1f, 0.7f, 0.35f)) for (seed in 1..3) {
                val r = play(t, skill, seed); println("town $t skill $skill : ${r.time}s R=${r.r} stuck=${r.stuck} quests=${r.quests} wait=${r.longestWait} done=${r.done}\n   ${r.log}")
                assertTrue("town $t skill $skill never ends", r.done)
                assertTrue("town $t skill $skill lasts ${r.time}", r.time in 55f..260f)
            }
        }
    }

    @Test fun catalogue() {
        BallKinds.build(); var near = 0
        for (k in BallKinds.ALL) { near += k.near.count / 3; println("%-12s need=%.3f size=%.3f foot=%.2f h=%.2f tris=%d/%d/%d verts=%d".format(k.id, k.need, k.size, k.foot, k.h, k.near.count / 3, k.far.count / 3, k.mini.count / 3, k.near.verts)) }
        println("total $near triangles")
        // la version minuscule reste légère et garde la silhouette (elle fait aussi les ombres)
        for (k in BallKinds.ALL) { assertTrue(k.id + " mini is heavy: ${k.mini.count / 3}", k.mini.count / 3 in 4..900); for (a in 0..2) { val full = k.near.hi[a] - k.near.lo[a]; assertTrue(k.id + " mini lost its shape", k.mini.hi[a] - k.mini.lo[a] > 0.7f * full) } }
        for (k in BallKinds.ALL) if (!k.deco) { assertTrue(k.id + " floats", abs(k.near.lo[1]) < 0.15f * maxOf(1f, k.h)); assertTrue(k.id, k.need > 0f && k.word.isNotEmpty()) }
    }
}
