package com.goodbrainrot.app.ui.words

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

class WordsStageTest {
    private val book by lazy { WordBook(File("src/main/assets/words/fr.words").readBytes(), File("src/main/assets/words/fr.known").readBytes()) }
    private val wishes = File("src/main/assets/words/wishes.txt").readLines(Charsets.UTF_8).first { it.startsWith("fr:") }.substringAfter(": ").split(" ")
    private fun game(mode: WordGame.Mode = WordGame.Mode.CALM, seed: Long = 3) = WordGame(book, wishes, mode, seed)
    private fun WordsStage.rest() { var n = 0; do step(1 / 60f) while (!quiet && ++n < 900); assertTrue("never quiet", quiet) }
    private fun WordsStage.matches(g: WordGame) {
        assertEquals(g.board.size, bits.size)
        for (i in 0 until g.board.size) { val t = g.board[i]!!; val b = bits.first { it.id == t.id }; assertEquals(t.flavour, b.flavour); assertEquals(WordsLayout.cx(g.board.col(i)), b.x, 0.05f); assertEquals(WordsLayout.cy(g.board.col(i), g.board.row(i)), b.y, 0.01f); assertFalse(b.moving) }
        for (c in g.ice.indices) assertEquals(if (g.ice[c]) 1f else 0f, ice[c], 0f)
    }

    @Test fun whatIsShownIsAlwaysTheRealBoard() {
        for (seed in 1L..4L) { val g = game(seed = seed); val s = WordsStage(); s.lay(g); s.rest(); s.matches(g)
            repeat(40) { k -> if (g.over) return@repeat; val m = (if (k % 9 == 8) g.shake() else g.hint()?.let { g.eat(it.path.toList()) }) ?: return@repeat; s.play(m, g); if (!m.over) { s.rest(); s.matches(g) } } }
    }

    @Test fun aSavedGameComesBackAsItWas() {
        for (mode in WordGame.Mode.entries) { val g = game(mode); repeat(12) { g.hint()?.let { h -> g.eat(h.path.toList()) } }; val text = g.save(); val b = game(mode, 99); assertTrue(b.resume(text)); assertEquals(text, b.save()); assertEquals(g.score, b.score); assertEquals(g.wish, b.wish) }
        val g = game(); val before = g.save(); for (bad in listOf("", "x", before.replace("CALM", "HUNGRY"), before.dropLast(3), before.replaceFirst("1;", "9;"))) assertFalse(bad, g.resume(bad)); assertEquals(before, g.save())
    }

    @Test fun aFinishedBatchTellsItsLongestWord() {
        val g = game(); var here = ""; var told = 0
        repeat(120) { if (g.over) return@repeat; val m = g.hint()?.let { g.eat(it.path.toList()) } ?: return@repeat
            if (m.word.length > here.length) here = m.word
            if (m.levelUp) { assertEquals(here, m.longest); assertEquals("", g.longestHere); here = ""; told++ } else { assertEquals("", m.longest); assertEquals(here, g.longestHere) } }
        assertTrue("no batch finished", told > 0)
    }

    @Test fun aGameKeptByAnOlderVersionStillOpens() {
        val g = game(); repeat(5) { g.hint()?.let { h -> g.eat(h.path.toList()) } }; val p = g.save().split(";"); val b = game(seed = 99)
        assertTrue(b.resume((p.take(12) + p.last()).joinToString(";"))); assertEquals(g.score, b.score); assertEquals("", b.longestHere)
    }

    @Test fun everythingFitsOnEveryScreen() {
        // largeur, hauteur, points par dp
        for ((w, h, d) in listOf(Triple(1080, 2340, 2.8f), Triple(1440, 3120, 3.5f), Triple(720, 1280, 2f), Triple(480, 800, 1.5f), Triple(1600, 2560, 2f), Triple(1200, 1920, 1.5f), Triple(1080, 1920, 2.6f))) for (turned in listOf(false, true)) {
            val l = if (turned) WordsLayout(h.toFloat(), w.toFloat(), 30 * d, 0f, 0f, 16 * d, d) else WordsLayout(w.toFloat(), h.toFloat(), 0f, 30 * d, 0f, 16 * d, d); val at = "$w x $h $turned"
            assertTrue(at, l.tray.x >= l.l - 1 && l.tray.right <= l.w - l.r + 1 && l.tray.y >= l.t - 1 && l.tray.bottom <= l.h - l.b + 1)
            assertTrue(at, l.hero.y >= l.t - 1 && l.hero.h > 70 * d && l.hero.x >= l.l - 1 && l.hero.right <= l.w - l.r + 1)
            if (turned) assertTrue(at, l.hero.right < l.tray.x + 0.1f * l.hero.w) else assertTrue(at, l.tray.bottom <= l.h - l.b - l.foot + 15 * d)
            // la ligne du haut : le score (cinq chiffres) et le ventre laissent à la fournée de quoi se lire, et rien ne passe sur la toque ni la plaque
            val batch = l.head - ((88f + 12f + 12f) * l.u + l.belly) * d; assertTrue("$at head ${batch / d}", batch >= 78f * l.u * d); assertTrue("$at hat", l.hero.y >= l.t + 54f * l.u * d); if (turned) assertTrue(at, l.l + 64f * d + l.head < l.tray.x)
            val e = l.alone(262f * l.u * d, l.endTitle); assertTrue("$at end ${e.h / d}", e.y >= l.t + l.endTitle + (if (turned) 11f else 3f) * d && e.h > 84 * d && e.bottom <= l.h - l.b - (if (turned) 0f else 262f * l.u * d))
            val z = l.alone(260f * l.u * d); assertTrue("$at alone ${z.h / d}", z.x >= l.l - 1 && z.y >= l.t - 1 && z.right <= l.w - l.r + 1 && z.bottom <= l.h - l.b + 1 && z.h > 84 * d); if (!turned) assertTrue(at, z.bottom <= l.h - l.b - 252f * l.u * d)
            assertTrue("$at finger ${l.k * 2 / d}", l.k * 2 / d > 34f)
            for (c in 0 until WordBoard.COLS) for (r in 0 until WordBoard.ROWS) { val i = WordsLayout.hit(l.bx(l.sx(WordsLayout.cx(c))), l.by(l.sy(WordsLayout.cy(c, r))), 0.74f); assertEquals(c * WordBoard.ROWS + r, i) }
        }
    }

    @Test fun dustNeverRunsAway() { val s = WordsStage(); val g = game(); s.lay(g); s.rest(); s.feast(500); repeat(600) { s.step(1 / 60f) }; assertTrue(s.dust.kind.count { it >= 0 } <= s.motes); assertTrue(abs(s.mouth) <= 1f) }
}
