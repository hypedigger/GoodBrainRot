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
    private class Run(val time: Float, val r: Float, val stuck: Int, val quests: Int, val done: Boolean, val log: String, val longestWait: Float, val score: ToyScore, val crown: Boolean)

    /** [skill] 1 : va droit au but ; 0 : au hasard. */
    private fun play(town: Int, skill: Float, seed: Int, limit: Float = 420f, race: Boolean = false): Run {
        val s = BallSim(BallTown.of(town, seed * 131), 5, seed, race); val rnd = Random(seed); val dt = 1f / 60f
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
        return Run(s.time, s.r, s.stuck, s.questsDone, s.done, log.toString(), wait, s.score, s.o.state[s.finalIndex] != BallObjects.WORLD)
    }

    @Test fun rounds() {
        for (t in 0 until BallTown.COUNT) {
            val sim = BallSim(BallTown.of(t)); println("town $t : ${sim.o.n} objects")
            for (skill in floatArrayOf(1f, 0.7f, 0.35f)) for (seed in 1..6) {
                val r = play(t, skill, seed); println("town $t skill $skill : ${r.time}s R=${r.r} stuck=${r.stuck} quests=${r.quests} score=${r.score.points} rares=${r.score.rare.count { it }} wait=${r.longestWait} done=${r.done}\n   ${r.log}")
                assertTrue("town $t skill $skill never ends", r.done)
                assertTrue("town $t skill $skill lasts ${r.time}", r.time in 55f..260f)
            }
        }
    }

    /** La course : deux minutes pile, et l'adresse se voit au score. */
    @Test fun raceLastsTwoMinutesAndSkillPays() {
        for (t in 0 until BallTown.COUNT) {
            val mean = floatArrayOf(1f, 0.35f).map { skill -> (1..5).map { seed -> val r = play(t, skill, seed, race = true); println("race $t skill $skill : ${r.time}s R=${r.r} stuck=${r.stuck} score=${r.score.points} x${r.score.bestTimes} rares=${r.score.rare.count { it }} crown=${r.crown}"); assertTrue(r.done); assertTrue("race lasts ${r.time}", r.time in 119f..125f); assertTrue("too small ${r.r}", r.r > 1.2f); r.score.points }.average() }
            assertTrue("skill does not pay: $mean", mean[0] > 1.15 * mean[1])
        }
    }

    private fun dist(s: BallSim, i: Int): Float { val dx = s.o.x[i] - s.x; val dz = s.o.z[i] - s.z; return sqrt(dx * dx + dz * dz) }
    /** Place entre le bord de la boule et le mur de la maison [i] (négatif : elle est dedans). */
    private fun wall(s: BallSim, i: Int): Float {
        val k = BallKinds.ALL[s.o.kind[i]]; val c = cos(s.o.yaw[i]); val e = sin(s.o.yaw[i]); val px = s.x - s.o.x[i]; val pz = s.z - s.o.z[i]; val m = s.o.scale[i] * 0.93f
        val x = abs(px * c - pz * e) - k.hx * m; val z = abs(px * e + pz * c) - k.hz * m
        return (if (x < 0f && z < 0f) maxOf(x, z) else sqrt(maxOf(x, 0f).let { it * it } + maxOf(z, 0f).let { it * it })) - s.r
    }
    private fun tight(s: BallSim) = (0 until s.o.n).filter { BallKinds.ALL[s.o.kind[it]].boxy && s.o.state[it] == BallObjects.WORLD }.minOf { wall(s, it) } / s.r

    /**
     * Un tout-petit pousse contre une maison, puis tout droit vers l'objet que montre la main, sans jamais contourner.
     * La main ne doit donc pas montrer ce qui est caché derrière la maison : il y resterait contre le mur.
     */
    @Test fun handNeverLeadsIntoAHouse() {
        val dt = 1f / 60f; var tries = 0; val lost = ArrayList<String>()
        for (t in 0 until BallTown.COUNT) for (r in floatArrayOf(0.5f, 0.9f, 1.4f)) {
            val plan = BallSim(BallTown.of(t, 11 + t)).o
            for (h in 0 until plan.n) {
                val k = BallKinds.ALL[plan.kind[h]]; if (!k.boxy || plan.state[h] != BallObjects.WORLD || k.need * plan.scale[h] < 1.7f * r) continue
                for (side in 0 until 4) {
                    val s = BallSim(BallTown.of(t, 11 + t)); val a = s.o.yaw[h] + side * 1.5708f; val d = (if (side % 2 == 0) k.hz else k.hx) * s.o.scale[h] + r * 1.05f
                    s.r = r; s.rv = r; s.x = s.o.x[h] + sin(a) * d; s.z = s.o.z[h] + cos(a) * d
                    if (sqrt(s.x * s.x + s.z * s.z) > s.town.radius - r || tight(s) < 0f) continue      // (hors de la ville, ou une ruelle où elle ne passe pas)
                    val x0 = s.x; val z0 = s.z; var turns = 0; var hold = -1; var shown = -1; var since = 0f; var picked = false
                    while (since < 20f && s.time < 40f) {
                        if (s.hint >= 0) shown = s.hint; if (shown != hold) { hold = shown; turns++ }
                        val to = if (shown >= 0) shown else h
                        val dx = s.o.x[to] - s.x; val dz = s.o.z[to] - s.z; val l = sqrt(dx * dx + dz * dz).coerceAtLeast(1e-3f)
                        s.inX = (cos(s.yaw) * dx + sin(s.yaw) * dz) / l; s.inY = (sin(s.yaw) * dx - cos(s.yaw) * dz) / l
                        val before = s.stuck; s.step(dt)
                        if (s.stuck != before) { picked = true; break }
                        if (shown >= 0) since += dt
                    }
                    if (shown < 0) continue      // (quelque chose s'est collé avant même que la main ne se montre)
                    tries++; if (!picked) lost += "town $t r=$r ${k.id} side $side -> ${BallKinds.ALL[s.o.kind[shown]].id} at ${dist(s, shown)}, moved ${sqrt((s.x - x0) * (s.x - x0) + (s.z - z0) * (s.z - z0))}, $turns targets"
                }
            }
        }
        println("hand: $tries tries, ${lost.size} pinned"); lost.take(40).forEach { println("   $it") }
        assertTrue("only $tries tries", tries > 50)
        // (il reste de vrais recoins : une ruelle à peine plus étroite que la boule)
        assertTrue("${lost.size} of $tries pinned: ${lost.take(8)}", lost.size * 100 <= 1.5f * tries)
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
