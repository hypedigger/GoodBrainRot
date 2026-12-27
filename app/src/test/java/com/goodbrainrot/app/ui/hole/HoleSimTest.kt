package com.goodbrainrot.app.ui.hole

import com.goodbrainrot.app.ui.ball.BallEvent
import com.goodbrainrot.app.ui.ball.BallObjects
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

/** Le trou gourmand : des enfants-robots plus ou moins habiles jouent chaque lieu jusqu'au bout. */
class HoleSimTest {
    private class Play(val time: Float, val levels: List<Float>, val eaten: Int, val quests: Int, val done: Boolean, val sim: HoleSim)

    /** [skill] : part du temps où il va droit au but ; sinon il flâne ou lâche l'écran. */
    private fun play(town: Int, skill: Float, seed: Int, limit: Float = 420f, questMax: Int = 5, race: Boolean = false): Play {
        val sim = HoleSim(HoleTown.of(town, seed * 131), questMax, seed, race); val rnd = Random(seed); var goal = -1; var goalT = 0f; var mood = 0; val at = ArrayList<Float>(); var quests = 0
        while (!sim.done && sim.time < limit) {
            goalT -= DT
            if (goalT <= 0f || goal < 0 || !sim.world(goal)) { goal = sim.nearest(); goalT = 1.2f; mood = if (rnd.nextFloat() < skill) 0 else 1 + rnd.nextInt(2); if (mood == 1) { sim.inX = rnd.nextFloat() * 2f - 1f; sim.inY = rnd.nextFloat() * 2f - 1f } }
            if (mood == 0 && goal >= 0) { val dx = sim.midX(goal) - sim.x; val dz = sim.midZ(goal) - sim.z; val d = sqrt(dx * dx + dz * dz).coerceAtLeast(1e-3f); val k = minOf(1f, d / (0.5f * sim.r)) * 0.9f; sim.inX = dx / d * k; sim.inY = -dz / d * k } else if (mood == 2) { sim.inX = 0f; sim.inY = 0f }
            sim.step(DT)
            while (true) { val e = sim.poll() ?: break; if (e.type == BallEvent.STEP) at.add(sim.time); if (e.type == BallEvent.QUEST_DONE) quests++ }
            assertTrue("position", sim.x.isFinite() && sim.z.isFinite())
        }
        return Play(sim.time, at, sim.eaten, quests, sim.done, sim)
    }

    @Test fun everyPlaceCanBeFinishedAtEverySkill() {
        val counts = IntArray(HoleTown.COUNT)
        for (t in 0 until HoleTown.COUNT) for (skill in floatArrayOf(1f, 0.6f, 0.3f)) for (seed in 1..4) {
            val t0 = System.nanoTime(); val p = play(t, skill, seed); val ms = (System.nanoTime() - t0) / 1e6
            println("place $t skill $skill: ${p.time.toInt()} s, ${p.eaten} eaten, ${p.quests} counts, score ${p.sim.score.points}, ${p.sim.score.rare.count { it }} rares, steps ${p.levels.map { it.toInt() }}, stood up ${p.sim.stoodUp}, ${"%.2f".format(ms / (p.time / DT))} ms/step")
            assertTrue("place $t skill $skill not finished", p.done); assertTrue("place $t skill $skill: ${p.time} s", p.time in 50f..260f)
            assertEquals(7, p.levels.size); assertTrue(p.sim.world(p.sim.finalIndex).not()); if (skill > 0.5f) counts[t] += p.quests
            for (i in 0 until p.sim.o.n) for (k in 0..3) assertTrue(p.sim.q[i * 4 + k].isFinite())
        }
        println("counts by place, 8 games: ${counts.toList()}"); assertTrue("counts ${counts.toList()}", counts.all { it >= 8 })      // (une partie peut n'en offrir aucune, pas un lieu)
    }

    /** La course : deux minutes pile, monument avalé ou non, et l'adresse se voit au score. */
    @Test fun raceLastsTwoMinutesAndSkillPays() {
        for (t in 0 until HoleTown.COUNT) {
            val mean = floatArrayOf(1f, 0.3f).map { skill -> (1..4).map { seed -> val p = play(t, skill, seed, race = true); println("race $t skill $skill: ${p.time} s, level ${p.sim.level}, ${p.eaten} eaten, score ${p.sim.score.points} x${p.sim.score.bestTimes} rares ${p.sim.score.rare.count { it }} crown ${!p.sim.world(p.sim.finalIndex)}"); assertTrue(p.done); assertTrue("race lasts ${p.time}", p.time in 119f..125f); assertEquals(0, p.quests); p.sim.score.points }.average() }
            assertTrue("skill does not pay: $mean", mean[0] > 1.15 * mean[1])
        }
    }

    @Test fun leavingTheScreenAloneNeverLoses() { val p = play(0, 0f, 3, limit = 60f); assertTrue(p.sim.eaten >= 0 && p.sim.r >= p.sim.town.radii[0]) }

    @Test fun eachStepOpensTheNextSize() {
        for (t in 0 until HoleTown.COUNT) for (seed in 1..25) {
            val w = HoleTown.of(t, seed * 57); assertEquals(w.steps.size + 1, w.radii.size); val o = w.objects()
            for (i in w.steps.indices) {
                assertTrue(w.radii[i + 1] > w.radii[i] * 1.18f); val fits = (0 until o.n).filter { o.state[it] == BallObjects.WORLD && o.kind[it] == w.steps[i] }.map { HoleKinds.shapes[o.kind[it]].fit * o.scale[it] }
                assertTrue("place $t step $i absent", fits.isNotEmpty()); val f = fits.max()
                assertTrue("place $t step $i: ${fits.min()} ${w.radii[i]} ${w.radii[i + 1]}", (if (i == w.steps.size - 1) f else fits.min()) in w.radii[i] * 0.85f..w.radii[i + 1])
            }
            if (seed < 4) println("place $t: ${o.n} objects, by level " + (1..7).map { l -> (0 until o.n).count { o.state[it] == BallObjects.WORLD && HoleKinds.shapes[o.kind[it]].fit * o.scale[it] in w.radii[l - 1]..w.radii[l] } })
            assertTrue(o.n < 1400)
        }
    }

    /** Une petite scène : le trou, un seul objet. */
    private fun alone(kind: String, r: Float, at: Float): Pair<HoleSim, Int> {
        val sim = HoleSim(HoleTown.of(0)); val k = HoleKinds[kind].index; val i = (0 until sim.o.n).first { sim.o.kind[it] == k && sim.o.lapR[it] == 0f }
        for (j in 0 until sim.o.n) if (j != i) sim.o.state[j] = BallObjects.DECO
        sim.o.scale[i] = 1f; sim.r = r; sim.rv = r; sim.x = sim.o.x[i] - at; sim.z = sim.o.z[i]; return sim to i
    }

    /** Un monument renversé en travers du trou, comme un pont, finit toujours par y passer. */
    @Test fun aMonumentLyingAcrossTheHoleStillFallsIn() {
        for (t in 0 until HoleTown.COUNT) {
            val sim = HoleSim(HoleTown.of(t)); val i = sim.finalIndex; for (j in 0 until sim.o.n) if (j != i) sim.o.state[j] = BallObjects.DECO
            val h = HoleKinds.shapes[sim.o.kind[i]].h * sim.o.scale[i]; sim.r = sim.town.radii.last(); sim.rv = sim.r; sim.level = sim.town.steps.size; val side = if (sim.o.x[i] > 0f) 1f else -1f; sim.o.y[i] = 0.4f * sim.r
            sim.q[i * 4] = 0f; sim.q[i * 4 + 1] = 0f; sim.q[i * 4 + 2] = side * sqrt(0.5f); sim.q[i * 4 + 3] = sqrt(0.5f); sim.x = sim.o.x[i] - side * h / 2f; sim.z = sim.o.z[i]      // (couché vers le milieu du lieu, le trou dessous)
            var s = 0f; while (s < 6f && sim.world(i)) { sim.step(DT); s += DT }
            println("monument $t lying: $s s"); assertTrue("monument $t stays across the hole", !sim.world(i))
        }
    }

    /** Le filet de sécurité : un monument renversé hors d'atteinte se remet debout à sa place, et la partie se finit. */
    @Test fun aLostMonumentStandsUpAgain() {
        for (t in 0 until HoleTown.COUNT) {
            val sim = HoleSim(HoleTown.of(t)); val i = sim.finalIndex; sim.r = sim.town.radii.last(); sim.rv = sim.r; sim.level = sim.town.steps.size; sim.beacon = true
            sim.o.x[i] = 3f * sim.town.radius; sim.q[i * 4 + 2] = sqrt(0.5f); sim.q[i * 4 + 3] = sqrt(0.5f); var s = 0f; while (s < HoleSim.RESCUE + 1f && sim.stoodUp == 0) { sim.step(DT); s += DT }
            assertEquals("monument $t", 1, sim.stoodUp); assertEquals(sim.homeX[i], sim.o.x[i], 0f); assertEquals(sim.homeZ[i], sim.o.z[i], 0f); assertEquals(0f, sim.q[i * 4 + 2], 0f)
            while (s < 90f && !sim.done) { sim.step(DT); s += DT }; println("monument $t lost: finished in $s s, stood up ${sim.stoodUp}"); assertTrue("monument $t never swallowed", sim.done)
        }
    }

    @Test fun smallThingsTipOverTheRimAndFall() {
        for (kind in listOf("apple", "cat", "barrel", "horse", "roundtree", "shop", "castle", "stand", "bench")) {
            val f = HoleKinds.shapes[HoleKinds[kind].index].fit; val (sim, i) = alone(kind, f * 1.15f, 0f); sim.x = sim.o.x[i] - f * 1.9f; sim.z = sim.o.z[i]; val x0 = sim.o.x[i]; var tilt = 0f; var t = 0f
            while (t < 9f && sim.o.state[i] != BallObjects.GONE) { sim.inX = ((sim.o.x[i] - sim.x) / (0.5f * f)).coerceIn(0f, 0.5f); sim.step(DT); t += DT; val q = i * 4; tilt = maxOf(tilt, 2f * (sim.q[q] * sim.q[q] + sim.q[q + 2] * sim.q[q + 2])) }
            println("$kind falls in ${"%.1f".format(t)} s, tilt ${"%.2f".format(tilt)}")
            assertEquals("$kind swallowed", BallObjects.GONE, sim.o.state[i]); assertEquals(1, sim.eaten); assertTrue(abs(sim.o.x[i] - x0) < 6f * f)
        }
    }

    @Test fun tooBigOnlyWobbles() {
        val (sim, i) = alone("house", 1f, 3.2f); val x = sim.o.x[i]; var lean = 0f
        repeat(240) { sim.step(DT); lean = maxOf(lean, abs(sim.leanX[i])) }
        assertEquals(0, sim.eaten); assertEquals(x, sim.o.x[i], 0f); assertTrue("lean $lean", lean in 0.005f..0.25f)
        sim.x += 30f; repeat(400) { sim.step(DT) }; assertEquals(0f, sim.leanX[i], 0f)
    }

    @Test fun aNudgedObjectComesToRest() {
        val f = HoleKinds.shapes[HoleKinds["barrel"].index].fit; val (sim, i) = alone("barrel", f * 1.1f, f * 1.45f)
        repeat(20) { sim.step(DT) }; sim.x -= 20f; repeat(420) { sim.step(DT) }
        if (sim.world(i)) { assertEquals(HoleSim.REST, sim.mode[i]); assertTrue("y ${sim.o.y[i]}", sim.o.y[i] in -0.1f..1f) }
    }

    @Test fun countingFollowsTheAge() { for (m in intArrayOf(3, 5, 10)) { val sim = play(0, 1f, 9, questMax = m).sim; assertTrue(sim.questN in 1..m) } }

    @Test fun everyThingHasItsOwnNoise() = org.junit.Assert.assertEquals(emptyList<String>(), HoleKinds.ALL.filter { !it.deco && !com.goodbrainrot.app.ui.ball.BallSounds.known(it.id) }.map { it.id })

    private companion object { const val DT = 1f / 60f }
}
