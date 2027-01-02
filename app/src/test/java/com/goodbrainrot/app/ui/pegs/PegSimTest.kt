package com.goodbrainrot.app.ui.pegs

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/** Chaque plateau se finit, la bille ne reste jamais coincée, et un joueur qui vise un peu gagne le plus souvent. */
class PegSimTest {
    /** Essaie [n] visées sur une copie de la partie et garde la meilleure, avec une main qui tremble de [shake]. */
    private fun play(i: Int, tier: Int, seed: Int, looks: Int, shake: Float, field: Field = TALL): PegSim {
        val r = java.util.Random(seed * 131L + i); val s = Boards.game(i, tier, seed, field); var shots = 0
        while (!s.won && !s.lost && shots++ < 60) {
            // le joueur regarde où va le tir jusqu'au premier rebond, et vise une perle à allumer
            val goals = s.pegs.filter { it.kind == Kind.GOAL && !it.gone }; val pts = FloatArray(200); var best = 0f; var bd = 99f
            repeat(looks) { val a = (r.nextFloat() * 2f - 1f) * PegSim.AIM_MAX; s.aim = a; val n = s.path(pts); if (n > 0) { val x = pts[2 * n - 2]; val y = pts[2 * n - 1]; val d = goals.minOf { hypot(it.x - x, it.y - y) }; if (d < bd) { bd = d; best = a } } }
            s.aim = best + (r.nextFloat() * 2f - 1f) * shake; s.shoot(); var k = 0; while (s.flying) { s.tick(); s.events.clear(); assertTrue("board $i never ends", ++k < 240 * 40) }
        }
        return s
    }
    @Test fun everyBoardIsFairAtEveryAge() {
        val hard = ArrayList<String>()
        for (field in listOf(TALL, WIDE)) for (i in 0 until Boards.count) for (tier in 0..3) {
            var won = 0; var balls = 0; val n = 30; for (seed in 1..n) { val s = play(i, tier, seed, 14, 0.03f, field); if (s.won) { won++; balls += s.left } }
            println("${if (field.wide) "wide" else "tall"} board $i tier $tier pegs ${Boards.pegs(i, field).size} goals ${Boards.game(i, tier, i, field).goals} won $won/$n left ${if (won > 0) balls / won else 0}")
            if (won < (if (tier == 0) n else n / 3)) hard += "${if (field.wide) "wide" else "tall"} board $i tier $tier: $won/$n"
        }
        assertTrue(hard.toString(), hard.isEmpty())
    }
    @Test fun nothingOverlapsAndEverythingIsInside() {
        for (f in listOf(TALL, WIDE)) for (i in 0 until Boards.count) { val l = Boards.pegs(i, f); assertTrue("board $i: ${l.size}", l.size in 30..75); for (p in l) assertTrue("board $i", p.x in 0.3f..(f.w - 0.3f) && p.y in 2f..(f.h - 1.4f)) }
    }
    /** La fête : toute perle encore là s'allume et s'envole, et elle finit toujours. */
    @Test fun theLastPegWakesAllTheOthers() {
        for (field in listOf(TALL, WIDE)) for (i in 0 until Boards.count) { val s = play(i, 0, 3, 14, 0.03f, field); assertTrue(s.won); var k = 0; while (!s.feastOver) { s.tick(); s.events.clear(); assertTrue(++k < 240 * 10) }; assertTrue("board $i", s.pegs.all { it.gone && it.lit }) }
    }
    @Test fun theShotIsTheSameTwice() { val a = play(2, 2, 5, 10, 0.05f); val b = play(2, 2, 5, 10, 0.05f); assertTrue(a.score == b.score && a.left == b.left) }
}
