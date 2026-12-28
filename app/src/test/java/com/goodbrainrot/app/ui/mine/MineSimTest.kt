package com.goodbrainrot.app.ui.mine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

/** « Mine de rien » : toute galerie se finit, le wagonnet ne gêne jamais, ce qui est caché est toujours trouvé. */
class MineSimTest {
    private val dt = 1f / 50f
    private fun plan(depth: Int, seed: Int) = MinePlan(depth, seed, intArrayOf(1, 4), intArrayOf(2))
    private fun MineSim.drain(on: (MineEvent) -> Unit = {}) { while (true) on(poll() ?: break) }

    /** Le plan en lettres, pour comprendre un échec : # mur, + bloc, = rails, M mineur, W wagonnet, H trémie. */
    private fun MineSim.map(): String { val p = plan; val c = Array(p.h) { j -> CharArray(p.w) { i -> if (!p.inside(i, j)) '#' else if (p.isRail(i, j)) '=' else '.' } }
        fun at(x: Float, z: Float, k: Char) { val i = p.col(x); val j = p.row(z); if (i in 0 until p.w && j in 0 until p.h) c[j][i] = k }
        for (b in blocks) if (b.alive) at(b.x, b.z, '+'); for (e in 0..1) at(p.hopX[e], p.hopZ[e], 'H'); at(cartX, cartZ, 'W'); at(x, z, 'M'); return "\nmineur $x $z vers $tx $tz, sortie ${p.exitI} ${p.exitJ}, wagonnet $cartState\n" + c.joinToString("\n") { String(it) } }

    /** Joue en visant le bloc le plus proche, jusqu'au passage ; renvoie le temps mis, en secondes. */
    private fun play(sim: MineSim, wild: Random? = null, max: Float = 900f, on: (MineEvent) -> Unit = {}): Float {
        var t = 0f; var goal = 0f
        while (!sim.done && t < max) {
            goal -= dt
            if (goal <= 0f && !sim.opened) { goal = 0.4f; val b = sim.closest(); if (wild != null && wild.nextFloat() < 0.35f) { goal = 1.5f; sim.goTo((wild.nextFloat() - 0.5f) * 18f, (wild.nextFloat() - 0.5f) * 18f) } else if (b != null) { val w = sim.way(sim.x, sim.z, b.spot.j * sim.plan.w + b.spot.i); if (hypot(b.x - sim.x, b.z - sim.z) < 1.9f) sim.goTo(b.x, b.z) else sim.goTo(w.first, w.second) } }
            sim.step(dt); sim.drain(on); t += dt
            assertTrue("sorti de la galerie", sim.passable(sim.plan.col(sim.x), sim.plan.row(sim.z)))
            assertTrue(!sim.x.isNaN() && !sim.z.isNaN())
        }
        return t
    }

    @Test fun everyGalleryCanBeFinished() {
        for (depth in 0..13) for (seed in 1..8) {
            val sim = MineSim(plan(depth, seed), minOf(depth, 4), seed); val t = play(sim)
            assertTrue("galerie $depth, tirage $seed : reste ${sim.left} sur ${sim.total} après $t s${sim.map()}", sim.done); assertEquals(0, sim.left)
        }
    }
    @Test fun aWanderingFingerFinishesToo() { for (seed in 1..10) { val sim = MineSim(plan(seed, seed * 3), minOf(seed, 4), seed); play(sim, Random(seed)); assertTrue("tirage $seed : reste ${sim.left}${sim.map()}", sim.done) } }

    @Test fun everythingHiddenIsFound() {
        for (depth in 0..6) { val p = plan(depth, 5); val seen = HashSet<Int>(); play(MineSim(p, 1, 3)) { if (it.type == MineEvent.FOUND) seen.add(it.a) }
            assertEquals(p.spots.filter { it.hide != Hide.NONE }.map { it.hide * 100 + it.what }.toSet(), seen); assertTrue(seen.containsAll(listOf(Hide.BONE * 100 + 1, Hide.BONE * 100 + 4, Hide.FOSSIL * 100 + 2))) }
    }
    @Test fun railsStayFreeAndTheRoomIsOnePiece() {
        val o = FloatArray(4)
        for (depth in 0..13) for (seed in 1..12) {
            val p = plan(depth, seed); assertTrue("rails trop courts", p.railLen > 5.5f); var s = 0f
            while (s < p.railLen) { p.railAt(s, o); for (b in p.spots) assertTrue("bloc sur les rails ($depth, $seed)", hypot(p.x(b.i) - o[0], p.z(b.j) - o[1]) > 0.70f); s += 0.2f }
            for (e in 0..1) for (b in p.spots) assertTrue("bloc dans la trémie ($depth, $seed)", hypot(p.x(b.i) - p.hopX[e], p.z(b.j) - p.hopZ[e]) > 1.2f)
            val r = p.reach(p.startI, p.startJ, true); for (b in p.spots) assertTrue(r[b.j * p.w + b.i]); assertTrue("peu de blocs : ${p.spots.size}", p.spots.size in 24..110)
            assertTrue(p.inside(p.exitI, p.exitJ + 1)); assertTrue(!p.inside(p.exitI, p.exitJ))
        }
    }
    @Test fun theWagonAlwaysComesBackAndTakesEverything() {
        for (seed in 1..6) {
            val sim = MineSim(plan(seed, seed), minOf(seed, 4), seed); var trips = 0; var backs = 0
            var t = 0f; while (sim.left > sim.total / 3 && t < 400f) { sim.closest()?.let { b -> val w = sim.way(sim.x, sim.z, b.spot.j * sim.plan.w + b.spot.i); if (hypot(b.x - sim.x, b.z - sim.z) < 1.9f) sim.goTo(b.x, b.z) else sim.goTo(w.first, w.second) }; sim.step(dt); t += dt; sim.drain { if (it.type == MineEvent.TIP) trips++; if (it.type == MineEvent.BACK) backs++ } }
            assertTrue("aucun voyage", trips > 0); sim.halt(); for (k in 0 until 3000) sim.step(dt)
            assertEquals(MineSim.FOLLOW, sim.cartState); assertTrue("des morceaux restent par terre", sim.pieces.none { it.state == Piece.FLY || it.state == Piece.REST || it.state == Piece.GO })
        }
    }
    /** Le mineur poursuit le wagonnet et se jette dessus : ni l'un ni l'autre ne reste coincé. */
    @Test fun chasingTheWagonNeverTrapsTheMiner() {
        for (seed in 1..6) {
            val sim = MineSim(plan(2, seed), 1, seed); for (k in 0 until 2500) { sim.goTo(sim.cartX, sim.cartZ); sim.step(dt); sim.drain() }
            play(sim); assertTrue("coincé après la poursuite, tirage $seed${sim.map()}", sim.done)
        }
    }
    /** Un doigt posé loin, de l'autre côté d'un mur : le mineur fait le tour tout seul. */
    @Test fun aFarFingerIsAlwaysReached() {
        for (depth in 1..6) for (seed in 1..4) {
            val sim = MineSim(plan(depth, seed), minOf(depth, 4), seed); val p = sim.plan; val far = p.spots.maxByOrNull { hypot(p.x(it.i) - sim.x, p.z(it.j) - sim.z) }!!; val gx = p.x(far.i); val gz = p.z(far.j); var t = 0f; var near = 99f
            while (t < 120f && near > 1.7f) { sim.goTo(gx, gz); sim.step(dt); sim.drain(); t += dt; near = minOf(near, hypot(sim.x - gx, sim.z - gz)) }
            assertTrue("galerie $depth, tirage $seed : resté à $near${sim.map()}", near <= 1.7f)
        }
    }
    /** La foreuse est large : elle et le wagonnet s'évitent. */
    @Test fun theDiggerKeepsClearOfTheWagon() {
        var on = 0; var all = 0
        for (depth in 4..11) for (seed in 1..6) for (wild in 0..1) { val s2 = MineSim(plan(depth, seed), 4, seed); val rnd = Random(seed * 7); var goal = 0f; var gx = 0f; var gz = 0f
            for (k in 0 until 6000) { goal -= dt; if (goal <= 0f) { goal = 0.8f; if (wild == 1 && rnd.nextFloat() < 0.4f) { gx = (rnd.nextFloat() - 0.5f) * 16f; gz = (rnd.nextFloat() - 0.5f) * 16f } else { val b = s2.closest(); if (b == null) { gx = s2.cartX; gz = s2.cartZ } else { val w = s2.way(s2.x, s2.z, b.spot.j * s2.plan.w + b.spot.i); if (hypot(b.x - s2.x, b.z - s2.z) < 1.9f) { gx = b.x; gz = b.z } else { gx = w.first; gz = w.second } } }; s2.goTo(gx, gz) }; s2.step(dt); s2.drain(); all++; if (s2.touching()) { on++ } } }
        println("mineur contacts : $on sur $all"); assertTrue("trop de contacts : $on sur $all", on == 0)
    }
    @Test fun aLongStreakIsWorthMore() {
        val sim = MineSim(plan(3, 2), 3, 1); var best = 1; play(sim) { if (it.type == MineEvent.STREAK) best = maxOf(best, it.a) }
        assertTrue("suite jamais montée", best >= 3); assertTrue(sim.score > sim.total * 10)
    }
    @Test fun aGalleryTakesAFewMinutesAtMost() { for (depth in 0..5) { val t = play(MineSim(plan(depth, 4), minOf(depth, 4), 2)); println("galerie $depth : ${t.toInt()} s"); assertTrue("trop long : $t s", t < 260f); assertTrue(abs(t) > 15f) } }
    /** Le doigt vise la roche des murs, ou la porte fermée : l'outil bute, rien ne se casse, et cela ne se répète pas sans fin. */
    @Test fun whatCannotBreakAnswersWithADullKnock() {
        for (depth in 0..6) for (seed in 1..4) {
            val sim = MineSim(plan(depth, seed), minOf(depth, 4), seed); val p = sim.plan; for (b in sim.blocks) b.alive = false
            fun push(ax: Float, az: Float, sec: Float): List<MineEvent> { val l = ArrayList<MineEvent>(); var t = 0f; while (t < sec) { sim.goTo(ax, az); sim.step(dt); sim.drain { if (it.type == MineEvent.KNOCK) l.add(it) else assertTrue(it.type != MineEvent.BREAK && it.type != MineEvent.HIT) }; t += dt }; return l }
            val wall = push(sim.x, p.z(p.h) + 1f, 9f); assertTrue("aucun choc contre le mur ($depth, $seed)", wall.isNotEmpty()); assertTrue("trop de chocs : ${wall.size}", wall.size <= 3); assertTrue(wall.all { it.a == 0 })
            val door = push(sim.exitX, sim.exitZ, 40f); assertTrue("aucun choc contre la porte ($depth, $seed)${sim.map()}", door.any { it.a == 1 }); assertTrue(!sim.opened && !sim.done)
        }
    }
    /** Casser un bloc ne fait jamais entendre le choc sourd du mur. */
    @Test fun diggingNeverSoundsLikeAWall() {
        for (seed in 1..4) { val sim = MineSim(plan(1, seed), 1, seed); var knocks = 0; var breaks = 0; play(sim) { if (it.type == MineEvent.KNOCK) knocks++; if (it.type == MineEvent.BREAK) breaks++ }; assertEquals(0, knocks); assertTrue(breaks > 20) }
    }
    @Test fun theDoorCountsItsOwnTime() {
        val sim = MineSim(plan(0, 2), 0, 2); assertEquals(-1f, sim.openT, 0f); play(sim, max = 900f) { if (it.type == MineEvent.OPEN) { assertTrue(sim.opened); assertEquals(0f, sim.openT, 0.05f) } else if (it.type == MineEvent.CLEAR) assertTrue(sim.openT < 0f) }; assertTrue(sim.openT > 0.2f)
    }
}
