package com.goodbrainrot.app.ui.jelly

import com.goodbrainrot.app.data.AgeBand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/** Chaque niveau du chemin, joué pour de bon à chaque âge : il se finit, vite, et ne se coince jamais. */
class JellyLevelsTest {
    private val bands = AgeBand.entries

    /** Rien ne manque ni ne traîne sur le plateau après chaque pas. */
    private fun sane(b: JellyBoard) {
        val ids = HashSet<Int>()
        for (c in 0 until b.n) {
            val p = b.cells[c]
            if (!b.open[c]) { assertEquals(null, p); continue }
            if (b.balloon[c]) assertEquals(null, p) else { assertNotNull("case vide $c", p); assertTrue("doublon", ids.add(p!!.id)) }
            assertTrue(b.ice[c] in 0..2 && b.honey[c] in 0..2)
        }
        assertTrue(b.cells.count { it?.kind == JKind.EGG } <= JellyBoard.EGGS_AT_ONCE)
    }

    @Test
    fun there_are_at_least_sixty_levels() {
        assertTrue(JellyLevels.COUNT >= 60)
        assertEquals(0, JellyLevels.COUNT % JellyLevels.PER_WORLD)
        JellyLevels.ALL.forEachIndexed { i, l -> assertEquals(i + 1, l.number) }
        for (l in JellyLevels.ALL) for (b in bands) {
            val board = l.build(b, 1)
            assertTrue("${l.number}", board.goals.isNotEmpty() && board.goals.size <= 4 && !board.won)
        }
    }

    /** Même en ne jouant QUE des gestes au hasard, tout niveau finit ; en regardant un peu, il est court. */
    @Test
    fun every_level_can_be_finished_at_every_age() {
        val table = StringBuilder("niveau;" + bands.joinToString(";") { "$it hasard(moy,max);malin(moy);repère" } + "\n")
        val bad = ArrayList<String>()
        for (l in JellyLevels.ALL) {
            table.append(l.number)
            for (band in bands) {
                val random = (1..12).map { JellyPlayer.play(l.build(band, it.toLong()), Random(it), 0f, 400) { b -> sane(b) } }
                val smart = (1..12).map { JellyPlayer.play(l.build(band, 100L + it), Random(it), 1f, 400) { b -> sane(b) } }
                val par = JellyLevels.par(l, band)
                table.append(";${random.average().toInt()},${random.max()};${smart.average().toInt()};$par")
                if (random.max() >= 400) bad.add("${l.number} $band hasard ${random.max()}")
                if (smart.average() > 32) bad.add("${l.number} $band trop long ${smart.average()}")
                if (smart.average() < 1.5) bad.add("${l.number} $band trop court ${smart.average()}")
                // bien jouer donne trois étoiles la plupart du temps
                if (smart.count { JellyLevels.stars(it, par) == 3 } < 7) bad.add("${l.number} $band étoiles $par ${smart}")
            }
            table.append("\n")
        }
        File("build").mkdirs(); File("build/jelly_levels.csv").writeText(table.toString())
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    @Test
    fun the_calm_mode_never_ends_and_never_blocks() {
        for (band in bands) {
            val b = JellyLevels.calm(band, 3)
            JellyPlayer.play(b, Random(5), 0.5f, 600) { sane(it) }
            assertEquals(600, b.moves)
            assertTrue(b.score > 0)
        }
    }
}
