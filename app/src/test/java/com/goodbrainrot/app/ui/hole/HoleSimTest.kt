package com.goodbrainrot.app.ui.hole

import com.goodbrainrot.app.data.AgeBand
import com.goodbrainrot.app.data.AgeRules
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

    // ------------------------------------------------------------------ les petits trous rivaux
    /** Avec les rivaux, un enfant-robot qui ne s'occupe pas d'eux ([hunt] : il court après ceux qu'il peut avaler) finit toujours. */
    private fun duel(town: Int, band: AgeBand, skill: Float, seed: Int, race: Boolean = false, hunt: Boolean = false) {
        val sim = HoleSim(HoleTown.of(town, seed * 131), 5, seed, race, AgeRules.of(band).rivals); val all = sim.rivals!!.all; val rnd = Random(seed); var goal = -1; var goalT = 0f; var mood = 0
        val name = "rivals $town $band skill $skill hunt $hunt race $race seed $seed"; val markX = FloatArray(all.size) { all[it].x }; val markZ = FloatArray(all.size) { all[it].z }; val still = FloatArray(all.size); val at = ArrayList<String>(); var worst = 0f; var slowest = 0f; val was = FloatArray(all.size) { all[it].r }; val t0 = System.nanoTime()
        while (!sim.done && sim.time < 420f) {
            goalT -= DT; if (goalT <= 0f || goal < 0 || !sim.world(goal)) { goal = sim.nearest(); goalT = 1.2f; mood = if (rnd.nextFloat() < skill) 0 else 1; if (mood == 1) { sim.inX = rnd.nextFloat() * 2f - 1f; sim.inY = rnd.nextFloat() * 2f - 1f } }
            val prey = if (hunt) all.filter { it.prey && !it.out }.minByOrNull { (it.x - sim.x) * (it.x - sim.x) + (it.z - sim.z) * (it.z - sim.z) } else null
            if (prey != null || mood == 0 && goal >= 0) { val dx = (prey?.x ?: sim.midX(goal)) - sim.x; val dz = (prey?.z ?: sim.midZ(goal)) - sim.z; val d = sqrt(dx * dx + dz * dz).coerceAtLeast(1e-3f); val k = minOf(1f, d / (0.5f * sim.r)) * 0.9f; sim.inX = dx / d * k; sim.inY = -dz / d * k }
            val gone = sim.eaten; val r0 = sim.r; val level = sim.level; val belly = all.sumOf { if (it.out) 0 else it.belly.size }; sim.step(DT)
            assertTrue("$name: the child shrinks", sim.level >= level && sim.r > 0.6f * r0); assertTrue(sim.eaten >= gone)
            while (true) { val e = sim.poll() ?: break; if (e.type == BallEvent.RIVAL) { at.add("${e.n}@${sim.time.toInt()}s(+${all[e.n].belly.size})"); assertTrue("$name: nothing given back", sim.eaten - gone >= all[e.n].belly.size); assertTrue("$name: more than was stolen", belly + 6 >= all[e.n].belly.size) } }
            for ((k, v) in all.withIndex()) {
                if (v.out) continue
                assertTrue("$name: position", v.x.isFinite() && v.z.isFinite()); val p = sim.town.keep(v.x, v.z, v.rv); assertTrue("$name: out of town", abs(p[0] - v.x) + abs(p[1] - v.z) < 0.02f * v.rv + 0.01f)
                assertTrue("$name: size", v.r >= was[k] - 1e-5f && v.r <= v.cap + 1e-3f); was[k] = v.r
                // (deux bords ne se chevauchent pas quand il est trop gros pour être avalé)
                if (!v.prey) { val d = sqrt((v.x - sim.x) * (v.x - sim.x) + (v.z - sim.z) * (v.z - sim.z)); if (sim.time > 1f) worst = maxOf(worst, (v.rv + sim.rv) - d) }
                val mx = v.x - markX[k]; val mz = v.z - markZ[k]; if (mx * mx + mz * mz > 0.25f * v.r * v.r) { markX[k] = v.x; markZ[k] = v.z; still[k] = 0f } else { still[k] += DT; slowest = maxOf(slowest, still[k]) }
                for (i in v.belly) assertTrue("$name: took what it must not", i != sim.finalIndex && !sim.town.rares.contains(i))
            }
        }
        val left = all.filter { !it.out }; println("$name: ${sim.time.toInt()} s, ${sim.eaten} eaten, score ${sim.score.points}, swallowed $at, kept ${left.map { "${it.slot}:${"%.2f".format(it.r)}(${it.belly.size})" }}, overlap ${"%.2f".format(worst)}, still ${"%.1f".format(slowest)} s, ${"%.2f".format((System.nanoTime() - t0) / 1e6 / (sim.time / DT))} ms/step")
        assertTrue("$name not finished", sim.done); if (!race) assertTrue("$name: ${sim.time} s", sim.time in 40f..260f) else assertTrue(sim.time in 119f..125f)
        if (!race) assertTrue(!sim.world(sim.finalIndex)); assertTrue("$name: overlap $worst", worst < 0.25f); assertTrue("$name: stuck $slowest s", slowest < 12f); assertTrue("$name: nobody swallowed", !hunt || at.isNotEmpty())
        // tout est compté une fois et une seule
        assertEquals(sim.order.size, sim.order.toSet().size); assertEquals(sim.eaten, sim.order.size); for (v in left) for (i in v.belly) assertTrue(!sim.order.contains(i))
    }
    @Test fun withRivalsEveryPlaceIsStillFinished() { for (t in 0 until HoleTown.COUNT) for (band in listOf(AgeBand.AGE_3_4, AgeBand.AGE_5_6)) for (seed in 1..2) for (skill in floatArrayOf(1f, 0.3f)) duel(t, band, skill, seed) }
    @Test fun rivalsCanBeHunted() { for (t in 0 until HoleTown.COUNT) for (band in listOf(AgeBand.AGE_3_4, AgeBand.AGE_7_PLUS)) for (seed in 1..2) duel(t, band, 0.8f, seed, hunt = true) }
    @Test fun theRaceStillLastsTwoMinutesWithRivals() { for (t in 0 until HoleTown.COUNT) { duel(t, AgeBand.AGE_7_PLUS, 0.9f, 3, race = true); duel(t, AgeBand.AGE_7_PLUS, 0.9f, 3, race = true, hunt = true) } }
    /** Chaque rival commence loin de l'enfant et des autres, et trouve chez lui de quoi grandir autant que l'enfant chez le sien. */
    @Test fun rivalsStartFarAwayWithEnoughToEat() {
        val poor = ArrayList<String>()
        for (t in 0 until HoleTown.COUNT) for (band in listOf(AgeBand.AGE_3_4, AgeBand.AGE_5_6)) for (seed in 1..12) {
            val sim = HoleSim(HoleTown.of(t, seed * 97), 5, seed, false, AgeRules.of(band).rivals); val foes = sim.rivals!!; val town = sim.town; val r0 = foes.all[0].r; val own = foes.food(town.startX, town.startZ, r0)
            val away = foes.all.map { sqrt((it.x - town.startX) * (it.x - town.startX) + (it.z - town.startZ) * (it.z - town.startZ)) }; val food = foes.all.map { foes.food(it.x, it.z, r0) }
            val apart = foes.all.flatMap { v -> foes.all.filter { it.slot > v.slot }.map { w -> sqrt((v.x - w.x) * (v.x - w.x) + (v.z - w.z) * (v.z - w.z)) } }.min()
            val name = "starts $t $band seed $seed: away ${away.map { it.toInt() }}, apart ${apart.toInt()}, food $food, child $own"; println(name); if (food.min() < 15f) poor.add(name)
            assertTrue(name, away.min() >= HoleRivals.AWAY && away.max() <= HoleRivals.FAR && apart >= HoleRivals.SPREAD)
        }
        assertTrue(poor.joinToString("\n"), poor.isEmpty())
    }
    /** Tant que l'enfant n'a pas grandi, chacun vit dans son quartier : il y mange, y grandit, et ne vient pas chercher l'enfant. */
    @Test fun rivalsGrowInTheirOwnQuarterFirst() {
        for (t in 0 until HoleTown.COUNT) for (seed in 1..4) {
            val sim = HoleSim(HoleTown.of(t, seed * 97), 5, seed, false, AgeRules.of(AgeBand.AGE_5_6).rivals); val all = sim.rivals!!.all; val r0 = all.map { it.r }; var near = 99f
            repeat((40f / DT).toInt()) { sim.step(DT); near = minOf(near, all.minOf { sqrt((it.x - sim.x) * (it.x - sim.x) + (it.z - sim.z) * (it.z - sim.z)) }) }
            val name = "quarters $t seed $seed: ate ${all.map { it.belly.size }}, grew ${all.indices.map { "%.2f".format(all[it].r / r0[it]) }}, nearest ${near.toInt()}"; println(name)
            assertEquals(name, 0, sim.level); assertTrue(name, all.all { it.belly.size >= 10 } && all.indices.all { all[it].r > 1.03f * r0[it] } && near > 6f)
        }
    }
    @Test fun noRivalsUnlessAsked() = org.junit.Assert.assertNull(HoleSim(HoleTown.of(0)).rivals)
    @Test fun theYoungestMeetFewerSmallerSlowerRivals() { val a = AgeRules.of(AgeBand.AGE_3_4).rivals; val b = AgeRules.of(AgeBand.AGE_5_6).rivals; assertTrue(a.levels.size == 2 && b.levels.size == 3 && a.pace < b.pace && a.flee < b.flee && a.start < 1f && a.levels.max() < b.levels.max()) }

    private companion object { const val DT = 1f / 60f }
}
