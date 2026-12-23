package com.goodbrainrot.app.ui.jelly

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Les règles une à une, sur de petits plateaux posés à la main. */
class JellyBoardTest {
    /** Lettres de JellyLevels.LETTERS ; les rangées de haut en bas. */
    private fun board(map: String, goals: List<JGoal> = emptyList(), ice: Map<Int, Int> = emptyMap(), honey: Map<Int, Int> = emptyMap(), balloons: Set<Int> = emptySet()): JellyBoard {
        val rows = map.split("/"); val w = rows[0].length; val h = rows.size; val n = w * h
        val b = JellyBoard(w, h, BooleanArray(n) { true }, IntArray(n) { ice[it] ?: 0 }, IntArray(n) { honey[it] ?: 0 }, BooleanArray(n) { it in balloons },
            IntArray(7) { it }, goals, Random(4), 0f)
        for (c in 0 until n) b.cells[c]?.let { p -> val ch = rows[c / w][c % w]; p.power = 0; p.kind = if (ch == 'e') JKind.EGG else JellyLevels.LETTERS.indexOf(ch) }
        return b
    }

    @Test
    fun a_useless_swap_is_refused_and_changes_nothing() {
        val b = board("DFE/FED/EDF")
        assertFalse(b.trySwap(0, 1)); assertNull(b.step()); assertEquals(0, b.moves)
        assertFalse("pas voisines", b.trySwap(0, 4))
    }

    @Test
    fun three_in_a_row_burst_and_are_counted() {
        val goal = JGoal(JGoalType.ANIMAL, JKind.LION, 5)
        val b = board("LLDO/DFLP/FDPB/OBFE", listOf(goal))
        assertTrue(b.trySwap(2, 6))
        val s = b.step()!!
        assertEquals(3, s.clears.size); assertTrue(s.clears.all { it.kind == JKind.LION && it.collected })
        assertEquals(3, goal.done); assertEquals(1, s.combo); assertEquals(3, s.spawns.size)
        assertTrue(b.cells.all { it != null })
    }

    @Test
    fun four_make_a_ring_five_a_star_and_a_corner_a_puff() {
        val b = board("LLDL/DFLP/FDPB/OBFE")
        assertTrue(b.trySwap(6, 2)); val s = b.step()!!
        assertEquals(JPower.COL, s.born.single().power); assertEquals(JKind.LION, s.born.single().kind); assertEquals(2, s.born.single().cell)
        val c = board("LLDLL/DFLPF/FDPBD/OBFEP/DEOFB")
        assertTrue(c.trySwap(7, 2)); assertEquals(JPower.STAR, c.step()!!.born.single().power)
        val d = board("LLDO/DFLP/FDLB/OBFE".replace("DFLP", "DFOL").replace("FDLB", "FDLB"))
        // LLD. + colonne : l'échange (2)-(6) n'aligne rien ; on construit l'équerre à la main
        d.cells[2]!!.kind = JKind.DUCK; d.cells[6]!!.kind = JKind.LION; d.cells[10]!!.kind = JKind.LION; d.cells[3]!!.kind = JKind.LION; d.cells[7]!!.kind = JKind.PIG
        d.cells[1]!!.kind = JKind.LION; d.cells[0]!!.kind = JKind.LION; d.cells[14]!!.kind = JKind.FROG
        assertTrue(d.trySwap(3, 2)); assertEquals(JPower.PUFF, d.step()!!.born.single().power)
    }

    @Test
    fun a_touched_ring_clears_its_whole_line() {
        val b = board("DFE/FED/EDF"); b.cells[4]!!.power = JPower.ROW
        assertFalse(b.tryFire(0)); assertTrue(b.tryFire(4))
        val s = b.step()!!
        assertEquals(setOf(3, 4, 5), s.clears.map { it.cell }.toSet()); assertEquals(1, s.blasts.size)
    }

    @Test
    fun a_star_takes_every_animal_of_the_swapped_kind() {
        val b = board("DFED/FEDF/EDFE/DFED"); b.cells[5]!!.kind = JKind.STAR; b.cells[5]!!.power = JPower.STAR
        val frogs = b.cells.count { it!!.kind == JKind.FROG }
        assertTrue(b.trySwap(5, 4)); val s = b.step()!!
        assertEquals(frogs, s.clears.count { it.kind == JKind.FROG }); assertEquals(frogs + 1, s.clears.size)
    }

    @Test
    fun ice_keeps_its_animal_until_it_breaks() {
        val goal = JGoal(JGoalType.ICE, -1, 1)
        // la glace est à côté de l'alignement : elle se fend, puis casse, et l'animal est toujours là
        val b = board("LLDO/DFLP/FDPB/OBFE", listOf(goal), ice = mapOf(5 to 2))
        val frozen = b.cells[5]!!.id
        assertFalse("un animal gelé ne bouge pas", b.trySwap(5, 9))
        assertTrue(b.trySwap(2, 6)); val s = b.step()!!
        assertEquals(1, s.hits.single { it.type == JGoalType.ICE }.left); assertEquals(1, b.ice[5]); assertEquals(frozen, b.cells[5]!!.id); assertEquals(0, goal.done)
    }

    @Test
    fun honey_goes_under_a_match_and_balloons_pop_beside_it() {
        val honey = JGoal(JGoalType.HONEY, -1, 1); val pop = JGoal(JGoalType.BALLOON, -1, 1)
        val b = board("LLDO/DFLP/FDPB/OBFE", listOf(honey, pop), honey = mapOf(0 to 1), balloons = setOf(5))
        assertNull(b.cells[5])
        assertTrue(b.trySwap(2, 6)); b.step()
        assertEquals(1, honey.done); assertEquals(1, pop.done); assertTrue(b.won); assertNotNull(b.cells[5])
    }

    @Test
    fun an_egg_at_the_bottom_falls_into_its_basket() {
        val goal = JGoal(JGoalType.EGG, JKind.EGG, 1)
        val b = board("DFE/FED/EeF", listOf(goal))
        // (aucun autre œuf en attente)
        for (c in 0 until 9) if (c != 7 && b.cells[c]!!.kind == JKind.EGG) b.cells[c]!!.kind = JKind.BEAR
        val s = b.step()!!
        assertEquals(7, s.eggs.single().cell); assertTrue(goal.complete)
    }

    @Test
    fun a_blocked_board_reshuffles_itself() {
        val b = board("DFE/PLO/BDF")
        if (!b.hasMove()) b.reshuffle()
        assertTrue(b.hasMove())
        // tout est pris dans la glace : une étoile arrive en cadeau
        val f = board("DFE/PLO/BDF", ice = (0..8).associateWith { 1 })
        assertFalse(f.hasMove()); f.reshuffle(); assertTrue(f.hasMove())
    }
}
