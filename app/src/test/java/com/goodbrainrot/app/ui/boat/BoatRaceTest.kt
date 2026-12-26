package com.goodbrainrot.app.ui.boat

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.math.abs

/** Turbo Bateau en course : circuits, adversaires, classement, bonus, départ. De vraies courses, sur la simulation complète. */
class BoatRaceTest {
    private val dt = 1f / 60f

    @Before fun defaults() { BoatTuning.apply(0); BoatTuning.scheme = BoatTuning.PAD; BoatTuning.autopilot = false; BoatTrack.ensure(BoatCourses.LAGOON) }
    @After fun back() { BoatTuning.autopilot = false; BoatTrack.ensure(BoatCourses.LAGOON) }

    private enum class Child { HANDS_OFF, BEGINNER, STEERS, GOOD }

    /**
     * Joue une course entière. HANDS_OFF : personne ne touche l'écran ; BEGINNER : un petit qui réagit en retard, appuie trop
     * longtemps, se trompe de côté une fois sur huit et rêve par moments, sans glisser ni se servir des bonus ;
     * STEERS : dirige bien mais ne glisse pas ; GOOD : le pilote automatique.
     */
    private fun play(level: Int, seed: Long, child: Child, until: Float = 260f): BoatWorld {
        val race = BoatRace(seed); race.level = level
        val w = BoatWorld(race); BoatTuning.autopilot = child == Child.GOOD
        var t = 0f; var held = 0; var again = 0f; val rnd = java.util.Random(seed)
        while (t < until && race.rivals.any { it.finish == 0f } || race.result == 0 && t < until) {
            if (child == Child.BEGINNER || child == Child.STEERS) {
                again -= dt
                if (again <= 0f) {
                    val weak = child == Child.BEGINNER
                    again = if (weak) 0.45f + 0.5f * rnd.nextFloat() else 0.22f
                    val i = BoatTrack.nearest(w.x, w.z, -1); val la = (i + (if (weak) 20 else 36)) % BoatTrack.n      // il regarde juste devant lui
                    val err = BoatWorld.wrap(kotlin.math.atan2(BoatTrack.px[la] - w.x, BoatTrack.pz[la] - w.z) - w.vHead)
                    held = if (abs(err) < (if (weak) 0.30f else 0.16f)) 0 else if (err > 0f) -1 else 1
                    if (weak && rnd.nextInt(8) == 0) held = -held
                    if (weak && rnd.nextInt(6) == 0) held = 0
                }
                w.input = held; if (child == Child.STEERS && race.me.item != 0 && race.me.itemWait <= 0f) w.useRequested = true
            }
            w.step(dt); t += dt
            for (b in race.all) {
                assertTrue("dans l'eau", BoatTrack.groundAt(b.x, b.z) < 0.15f)
                assertTrue("sur le circuit", abs(BoatTrack.lateral(b.x, b.z, b.idx)) < 24f)
            }
        }
        BoatTuning.autopilot = false
        return w
    }

    @Test fun everyCircuitIsClosedWideAndNeverCrossesItself() {
        for (c in BoatCourses.ALL) {
            BoatTrack.ensure(c); val n = BoatTrack.n
            val gap = kotlin.math.hypot(BoatTrack.px[0] - BoatTrack.px[n - 1], BoatTrack.pz[0] - BoatTrack.pz[n - 1])
            assertTrue("${c.id} fermé ($gap)", gap < 1.2f)
            assertTrue("${c.id} départ droit", abs(BoatWorld.wrap(BoatTrack.heading(0) - BoatTrack.heading(n - 1))) < 0.05f)
            var narrow = 99f; var near = 999f
            for (i in 0 until n step 4) {
                narrow = minOf(narrow, BoatTrack.edge[0][i] + BoatTrack.edge[1][i])
                for (j in i + 160 until n step 4) {
                    if (n - (j - i) < 160) continue
                    near = minOf(near, kotlin.math.hypot(BoatTrack.px[i] - BoatTrack.px[j], BoatTrack.pz[i] - BoatTrack.pz[j]))
                }
            }
            println("${c.id}: ${BoatTrack.length.toInt()} m, narrowest $narrow m, sections apart $near m")
            assertTrue("${c.id} assez large pour quatre", narrow >= 20f)
            assertTrue("${c.id} tronçons séparés", near > 34f)
        }
    }

    @Test fun cratesFloatInOpenWater() {
        BoatItems.ensure()
        assertEquals(BoatItems.MAX, BoatItems.n)
        for (k in 0 until BoatItems.n) {
            assertTrue(BoatTrack.groundAt(BoatItems.cx[k], BoatItems.cz[k]) < -1.5f)
            for (b in 0 until BoatPickups.bubN) assertTrue(kotlin.math.hypot(BoatItems.cx[k] - BoatPickups.bx[b], BoatItems.cz[k] - BoatPickups.bz[b]) > 8f)
        }
    }

    /** Chaque circuit se court d'un bout à l'autre, à chaque allure, par un enfant habile comme par un petit ; les caisses y flottent. */
    @Test fun everyCircuitCanBeRaced() {
        for (c in BoatCourses.ALL) {
            BoatTrack.ensure(c); BoatPickups.ensure(); cratesFloatInOpenWater()
            for (level in BoatRace.PACE_START) for (child in arrayOf(Child.GOOD, Child.BEGINNER)) {
                val r = play(level, 5L, child).race!!
                println("${c.id} level $level $child: %.0f s, place ${r.result}, rivals ${r.rivals.joinToString { "%.0f".format(it.finish) }}".format(r.me.finish))
                assertTrue("${c.id}: tous arrivent", r.all.all { it.finish > 40f })
            }
        }
    }

    @Test fun everyRivalFinishesAtEveryLevelAndTheySpreadOut() {
        var closest = 0; val wins = IntArray(3)
        for (level in intArrayOf(0, 3, 6, 10)) for (seed in 1L..4L) {
            val w = play(level, seed, Child.GOOD); val r = w.race!!
            val t = r.rivals.map { it.finish }
            println("level $level seed $seed: child %.1f (place ${r.result}), rivals ${t.joinToString { "%.1f".format(it) }}, mistakes ${r.rivals.map { it.mistakes }}, drifts ${r.rivals.map { it.drifts }}".format(r.me.finish))
            for (f in t) assertTrue("tous arrivent (niveau $level) : $t", f > 60f)
            assertTrue("ils ne sont pas collés ni perdus : $t", t.max() - t.min() in 0.3f..32f)
            wins[t.indexOf(t.min())]++
            if (t.max() - t.min() < 12f) closest++
            assertEquals("quatre places différentes", 4, r.all.map { r.rankOf(it) }.toSet().size)
            for (b in r.rivals) assertTrue("il lui arrive de se tromper", b.mistakes >= 2)
        }
        println("first of the rivals: ${wins.toList()}, close races: $closest / 16")
        assertTrue("aucun ne gagne toujours : ${wins.toList()}", wins.max() <= 12)
    }

    private fun season(child: Child, seed: Long): List<Int> {
        var level = BoatRace.FIRST_LEVEL; val places = ArrayList<Int>(); val sb = StringBuilder("$child: ")
        for (k in 1..12) {
            val r = play(level, seed + k, child).race!!
            places.add(r.result); sb.append("L$level %.0f s place ${r.result} (%.0f m); ".format(r.me.finish, r.gap)); level = BoatRace.nextLevel(level, r.result, r.gap)
        }
        println(sb); return places
    }

    /** Un débutant qui réagit en retard, sans glissade ni bonus : il gagne quand même, souvent. */
    @Test fun aBeginnerWinsOften() {
        for (seed in longArrayOf(40, 400)) {
            val p = season(Child.BEGINNER, seed)
            assertTrue("il gagne souvent : $p", p.count { it == 1 } >= 4)
            assertTrue("rarement dernier : $p", p.drop(2).count { it == 4 } <= 2)
        }
    }

    /** Même sans toucher l'écran, on arrive au bout. */
    @Test fun handsOffStillFinishes() { for (r in season(Child.HANDS_OFF, 7)) assertTrue(r in 1..4) }
    @Test fun aChildWhoOnlySteersGetsCloseRaces() { val p = season(Child.STEERS, 40); assertTrue("$p", p.count { it == 1 } >= 4) }

    /** Un joueur adroit monte de niveau, et trouve en haut des courses disputées. */
    @Test fun aGoodPlayerGetsRealRaces() {
        var level = BoatRace.FIRST_LEVEL; val places = ArrayList<Int>(); var top = 0
        for (k in 1..12) {
            val r = play(level, 80L + k, Child.GOOD).race!!
            places.add(r.result); print("L$level: place ${r.result}, gap %.0f m; ".format(r.gap)); level = BoatRace.nextLevel(level, r.result, r.gap); top = maxOf(top, level)
        }
        println()
        assertTrue("il monte ($top)", top >= 6)
        assertTrue("il ne gagne pas tout, il ne perd pas tout : $places", places.takeLast(8).count { it == 1 } in 1..7)
    }

    @Test fun rankingFollowsTheWaterAndTheFinish() {
        val r = BoatRace(5); BoatWorld(r)
        assertEquals("l'enfant part dernier", 4, r.rankOf(r.me))
        r.me.dist = 500f; assertEquals(1, r.rankOf(r.me))
        r.rivals[0].finish = 80f; assertEquals("un bateau arrivé est devant", 2, r.rankOf(r.me))
        r.me.finish = 79f; assertEquals(1, r.rankOf(r.me)); assertEquals(2, r.rankOf(r.rivals[0]))
    }

    @Test fun adaptationStaysGentle() {
        var g = -400f
        while (g <= 400f) { assertTrue(BoatRival.adapt(g) in 0.88f..1.036f); g += 5f }
        assertTrue("ils ne rattrapent pas l'enfant à toute allure", BoatRival.adapt(300f) - 1f < 1f - BoatRival.adapt(-300f))
        assertEquals(1f, BoatRival.adapt(0f), 0.001f)
    }

    @Test fun startLampsAndTheTrick() {
        assertEquals(0, BoatRace.lamps(3.5f)); assertEquals(1, BoatRace.lamps(2.6f)); assertEquals(2, BoatRace.lamps(1.7f)); assertEquals(3, BoatRace.lamps(0.8f))
        assertEquals(0, BoatRace.startBoost(3.2f)); assertEquals(1, BoatRace.startBoost(1.2f)); assertEquals(3, BoatRace.startBoost(0.4f))
        // appuyer trop tôt puis recommencer au bon moment marche aussi
        fun start(press: List<Float>): BoatWorld {
            val w = BoatWorld(BoatRace(9)); var t = 0f
            while (t < BoatRace.START_T + 0.5f) { w.inputDrift = press.any { t >= it && t < it + 0.2f }; w.step(dt); t += dt }
            return w
        }
        val late = start(listOf(0.3f, BoatRace.START_T - 0.5f)); val none = start(emptyList())
        assertEquals(3, late.startLevel); assertEquals(0, none.startLevel)
        assertTrue("il part plus vite", late.speed > none.speed * 1.3f)
    }

    @Test fun itemsHelpThoseBehindAndNeverLockTheChild() {
        val n = 4000; val by = Array(4) { IntArray(BoatItems.COUNT + 1) }
        for (rank in 1..4) for (k in 0 until n) by[rank - 1][BoatItems.draw(rank, k / n.toFloat())]++
        assertEquals("pas de dauphins pour le premier", 0, by[0][BoatItems.DOLPHINS]); assertEquals("pas de vague pour le premier", 0, by[0][BoatItems.WAVE])
        assertTrue(by[3][BoatItems.DOLPHINS] > by[2][BoatItems.DOLPHINS])
        for (k in 0..3) assertEquals(n, by[k].sum())
        assertTrue(BoatItems.WOBBLE_T <= 1f && BoatItems.SLOW_T <= 1f)
    }

    private fun lined(): Pair<BoatWorld, BoatRace> {
        val r = BoatRace(3); val w = BoatWorld(r); var t = 0f
        while (t < BoatRace.START_T + 3f) { w.step(dt); t += dt }
        return w to r
    }

    @Test fun soapWobblesOnceAndTheRingSaves() {
        val (w, r) = lined(); val a = r.rivals[0]
        for (k in 1..2) { r.rivals[k].dist = 300f; r.rivals[k].idx = BoatTrack.at(300f + 20f * k); r.rivals[k].x = BoatTrack.px[r.rivals[k].idx]; r.rivals[k].z = BoatTrack.pz[r.rivals[k].idx] }      // les autres sont loin
        a.x = w.x + kotlin.math.sin(w.vHead) * 9f; a.z = w.z + kotlin.math.cos(w.vHead) * 9f; a.vHead = w.vHead
        a.item = BoatItems.SOAP; a.itemWait = 0f; assertEquals(BoatItems.SOAP, r.use(a)); assertEquals(BoatItems.NONE, a.item)
        var hit = 0f; var t = 0f; val v0 = w.speed; var slowest = 99f
        while (t < 2.5f) { w.step(dt); t += dt; if (r.me.wobble > 0f) hit += dt; slowest = minOf(slowest, w.speed) }
        assertTrue("savonné moins d'une seconde ($hit)", hit in 0.3f..1f); assertTrue("jamais arrêté", slowest > v0 * 0.7f)
        assertTrue("la mousse est partie", r.soapT.all { it == 0f })
        r.me.calm = 0f; r.me.item = BoatItems.RING; r.me.itemWait = 0f; r.use(r.me)
        a.item = BoatItems.SOAP; a.itemWait = 0f; a.x = w.x + kotlin.math.sin(w.vHead) * 9f; a.z = w.z + kotlin.math.cos(w.vHead) * 9f; a.vHead = w.vHead; r.use(a)
        t = 0f; while (t < 1.5f) { w.step(dt); t += dt; assertEquals("protégé", 0f, r.me.wobble, 0f) }
        assertEquals("la bouée a servi", 0f, r.me.shield, 0f)
    }

    @Test fun waveRollsToTheBoatsAheadAndNotToItsOwner() {
        val (w, r) = lined(); val a = r.rivals[1]
        val i = BoatTrack.at(w.race!!.me.dist + 25f); a.x = BoatTrack.px[i]; a.z = BoatTrack.pz[i]; a.idx = i; a.dist = r.me.dist + 25f; a.vHead = BoatTrack.heading(i); a.shield = 0f; a.calm = 0f
        r.me.item = BoatItems.WAVE; r.me.itemWait = 0f; w.useRequested = true
        var t = 0f; var got = false
        while (t < BoatItems.WAVE_T) { w.step(dt); t += dt; got = got || a.slow > 0f; assertEquals(0f, r.me.slow, 0f) }
        assertTrue("la vague l'a rattrapé", got)
    }

    @Test fun theRouletteMustStopFirst() {
        val (w, r) = lined(); r.me.item = BoatItems.FAN; r.me.itemWait = 0.5f; w.useRequested = true; w.step(dt)
        assertEquals("pas encore", BoatItems.FAN, r.me.item)
        repeat(40) { w.step(dt) }; w.useRequested = true; w.step(dt)
        assertEquals(BoatItems.NONE, r.me.item); assertTrue(w.boost > 0.9f)
    }

    /** Les trois allures : le niveau s'ajuste sans jamais en sortir, et chacune commence dans sa plage. */
    @Test
    fun each_pace_keeps_its_range() {
        for (p in 0..2) {
            assertTrue(BoatRace.PACE_START[p] in BoatRace.PACE_LOW[p]..BoatRace.PACE_HIGH[p])
            var up = BoatRace.PACE_START[p]; var down = up
            repeat(20) { up = BoatRace.nextLevel(up, 1, 300f, p); down = BoatRace.nextLevel(down, 4, 300f, p) }
            assertEquals(BoatRace.PACE_HIGH[p], up); assertEquals(BoatRace.PACE_LOW[p], down)
        }
    }

    /** Tant que l'allure n'est pas choisie, personne ne part ; ensuite les feux font leur temps entier. */
    @Test
    fun nobody_leaves_before_the_pace_is_chosen() {
        val race = BoatRace(3); val w = BoatWorld(race).also { it.waiting = true }
        repeat(600) { w.step(1f / 60f) }
        assertEquals(0f, race.time, 0f); assertEquals(BoatRace.START_T, w.startLeft, 0.001f)
        w.waiting = false; repeat((BoatRace.START_T * 60).toInt() + 30) { w.step(1f / 60f) }
        assertTrue(race.time > 0f)
    }
}
