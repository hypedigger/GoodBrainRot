package com.goodbrainrot.app.ui.words

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class WordGameTest {
    private val langs = listOf("en", "fr", "it", "es", "ru")
    private fun open(l: String) = books.getOrPut(l) { WordBook(File("src/main/assets/words/$l.words").readBytes(), File("src/main/assets/words/$l.known").readBytes()) }
    private fun wishes(l: String) = File("src/main/assets/words/wishes.txt").readLines(Charsets.UTF_8).first { it.startsWith("$l:") }.substringAfter(": ").split(" ")
    private fun game(l: String = "fr", mode: WordGame.Mode = WordGame.Mode.CALM, seed: Long = 1) = WordGame(open(l), wishes(l), mode, seed)

    /** Écrit des colonnes de bas en haut ; tout le reste devient « w », qui ne forme rien en français. */
    private fun WordGame.lay(vararg cols: String) {
        val b = open("fr"); var id = 100_000
        for (c in 0 until board.cols) for (r in 0 until board.rows) board.tiles[board.at(c, r)] = Tile(id++, b.letter(cols.getOrNull(c)?.getOrNull(r) ?: 'w'))
    }
    private fun WordGame.ember(c: Int, r: Int) { board[board.at(c, r)]!!.flavour = Flavour.EMBER }
    private fun WordGame.whole() { for (i in 0 until board.size) assertNotNull(board[i]); assertEquals(board.size, board.tiles.map { it!!.id }.toSet().size) }

    @Test fun booksKnowPluralsAndVerbsButNoNamesNorInsults() {
        val yes = mapOf("en" to "cat cats running quizzes zebra", "fr" to "chat chats mangeaient oeuf ecole maman papa monsieur zebre connexion salopette kiwi", "it" to "gatto gattini mangiavano segreto piscina capra noci zebra",
            "es" to "gato gatos cantaban niño pajaro", "ru" to "кошка кошки собакой жидкость большой ссылка")
        val no = mapOf("en" to "london xqz ab shit nigger", "fr" to "lyon marseille xqz merde pute negre foute foutent foutez refoutre", "it" to "milano xqz cazzo negro scopando", "es" to "barcelona xqz puta mierda", "ru" to "москва ъъъ сука жид")
        for (l in langs) { for (w in yes.getValue(l).split(" ")) assertTrue("$l $w", w in open(l)); for (w in no.getValue(l).split(" ")) assertFalse("$l $w", w in open(l)) }
    }

    /** Les mots courants viennent d'une autre source, sous une autre licence : le grand dictionnaire n'en garde aucune trace. */
    @Test fun commonWordsLiveInTheirOwnFile() {
        for (l in langs) { val all = WordBook(File("src/main/assets/words/$l.words").readBytes()); val w = wishes(l).first(); assertEquals(1, all.level(w)); assertTrue(l, wishes(l).count { open(l).level(it) > 1 } > 60)
            val g = game(l); g.finder.visit(g.board, 2, 5) { _, _, x, v -> assertTrue("$l $x", v >= 2 && x.toString() in all); false } }
    }

    /** On peut écrire ces mots, mais le jeu ne les montre jamais de lui-même : l'indice ne lit que les mots connus. */
    @Test fun hintsNeverShowHatredOrViolence() {
        val shy = mapOf("en" to "racist violence kidnap overdose", "fr" to "raciste violence viole overdose", "it" to "razzista violenza rapire overdose", "es" to "racista violencia matanza", "ru" to "насилие казнь бандит")
        for (l in langs) for (w in shy.getValue(l).split(" ")) assertEquals("$l $w", 1, open(l).level(w))
    }

    @Test fun everyWishIsAWordTheBookKnows() { for (l in langs) { assertTrue(wishes(l).size > 90); assertEquals(l, emptyList<String>(), wishes(l).filter { it !in open(l) || it.length !in 3..9 }) } }

    @Test fun neighboursAgreeAndInnerTilesHaveSix() {
        val b = WordBoard()
        for (i in 0 until b.size) { for (j in b.around[i]) assertTrue(b.touching(j, i)); assertTrue(b.around[i].size in 2..6) }
        assertEquals(6, b.around[b.at(2, 3)].size)
        // une colonne impaire est plus haute d'un demi-rang : elle touche le même rang et celui du dessus dans la paire
        assertTrue(b.touching(b.at(1, 2), b.at(0, 2))); assertTrue(b.touching(b.at(1, 2), b.at(0, 3))); assertFalse(b.touching(b.at(1, 2), b.at(0, 1)))
    }

    @Test fun onlyLinkedPathsAreRead() {
        val g = game(); g.lay("chat"); val b = g.board
        assertEquals("chat", g.read(listOf(0, 1, 2, 3))!!.word)
        assertNull(g.read(listOf(0, 1, 3))); assertNull(g.read(listOf(0, 1, 1, 2))); assertNull(g.read(listOf(0, 1)))
        assertNull(g.eat(listOf(b.at(3, 0), b.at(3, 1), b.at(3, 2))))
    }

    @Test fun quTileCountsForTwoLettersAndRainbowForAny() {
        val g = game(); g.lay("qi" + "wwwww"); assertEquals("qui", g.read(listOf(0, 1))!!.word)
        g.lay("cwat"); g.board[1]!!.flavour = Flavour.RAINBOW; val f = g.read(listOf(0, 1, 2, 3))!!
        assertEquals(4, f.word.length); assertTrue(f.word in open("fr"))
    }

    @Test fun longWordsAreWorthFarMoreAndHoneyDoubles() {
        val g = game(); g.lay("chaton"); val short = g.worth(g.read(listOf(0, 1, 2, 3))!!); val long = g.worth(g.read(listOf(0, 1, 2, 3, 4, 5))!!)
        assertTrue(long > 3 * short); g.board[0]!!.flavour = Flavour.HONEY; assertEquals(2 * long, g.worth(g.read(listOf(0, 1, 2, 3, 4, 5))!!))
    }

    @Test fun longWordsDropFlavours() {
        for ((w, f) in listOf("lire" to null, "livre" to Flavour.HONEY, "chaton" to Flavour.MINT, "chatons" to Flavour.POP)) {
            val g = game(); g.lay(w); val m = g.eat(w.indices.toList())!!
            assertEquals(w, m.word); assertEquals(f, m.bonus); g.whole()
            if (f != null) assertEquals(1, m.fresh.count { id -> g.board.tiles.first { it!!.id == id }!!.flavour == f })
        }
    }

    @Test fun anEmberEatsItsWayDownThenMeltsTheIceThenEndsTheGame() {
        val g = game(); g.lay("chat", "chat", "chat", "chat"); g.ember(5, 2)
        val id = g.board[g.board.at(5, 2)]!!.id; fun at() = g.board.tiles.indexOfFirst { it!!.id == id }
        var m = g.eat(listOf(0, 1, 2, 3))!!; assertEquals(g.board.at(5, 1), at()); assertEquals(1, m.burnt.size); g.whole()
        fun again(c: Int): WordGame.Meal { for (r in 0..3) g.board.tiles[g.board.at(c, r)] = Tile(200_000 + c * 10 + r, open("fr").letter("chat"[r])); return g.eat((0..3).map { g.board.at(c, it) })!! }
        again(1); assertEquals(g.board.at(5, 0), at())
        m = again(2); assertEquals(listOf(5), m.melted); assertFalse(g.ice[5]); assertFalse(g.over); assertEquals(Flavour.PLAIN, g.board.tiles[at()]!!.flavour)
        g.ember(5, 0); assertTrue(g.danger() == 1f); m = again(3); assertTrue(m.over); assertTrue(g.over); assertNull(g.eat(listOf(0, 1, 2)))
    }

    @Test fun twoStackedEmbersGoDownTogether() {
        val g = game(); g.lay("chat"); g.ember(4, 3); g.ember(4, 4); val a = g.board[g.board.at(4, 3)]!!.id; val b = g.board[g.board.at(4, 4)]!!.id
        val m = g.eat(listOf(0, 1, 2, 3))!!
        // celle du bas ronge une tuile ; celle du dessus la suit d'un rang
        assertEquals(a, g.board[g.board.at(4, 2)]!!.id); assertEquals(b, g.board[g.board.at(4, 3)]!!.id); assertEquals(1, m.burnt.size); g.whole()
    }

    @Test fun eatingAnEmberPutsItOutMintCoolsAroundAndPopBursts() {
        val g = game(); g.lay("chat"); g.ember(0, 1); g.eat(listOf(0, 1, 2, 3)); assertEquals(0f, g.danger(), 0f)
        val h = game(); h.lay("chat"); h.ember(1, 1); h.board[0]!!.flavour = Flavour.MINT; val m = h.eat(listOf(0, 1, 2, 3))!!; assertEquals(1, m.cooled.size); assertEquals(0f, h.danger(), 0f)
        val p = game(); p.lay("chat"); p.ember(1, 2); p.board[2]!!.flavour = Flavour.POP; val n = p.eat(listOf(0, 1, 2, 3))!!; assertTrue(n.burst.size >= 2); assertEquals(0f, p.danger(), 0f); p.whole()
    }

    @Test fun shakingCostsAnEmber() { val g = game(); assertEquals(0f, g.danger(), 0f); val before = g.board.tiles.map { it!!.id }.sorted(); assertTrue(g.shake()!!.ember)
        assertEquals(1, g.board.tiles.count { it!!.flavour == Flavour.EMBER }); assertEquals(before, g.board.tiles.map { it!!.id }.sorted()) }

    @Test fun grantingTheWishFreezesTheIceAgain() {
        val g = game(); val w = g.wish; val b = open("fr"); g.ice[3] = false; g.lay(w); val plain = g.board.tiles.take(w.length).sumOf { b.points[it!!.letter] } * WordGame.stretch(w.length) * 5
        val m = g.eat(w.indices.toList())!!; assertTrue(m.wish); assertEquals(3 * plain, m.score); assertEquals(listOf(3), m.frozen); assertTrue(g.ice[3]); assertTrue(g.wish != w)
    }

    @Test fun theFirstBoardIsFullOfEasyWordsInEveryLanguage() {
        for (l in langs) for (s in 1L..25L) { val g = game(l, seed = s); g.whole(); val n = g.finder.count(g.board, 3, 99); assertTrue("$l $s: $n", n >= 5); val h = g.hint()!!; assertTrue(h.word in open(l)); assertTrue(h.word.length <= 5) }
    }

    @Test fun hungerOnlyBitesInItsOwnMode() {
        val calm = game(); assertNull(calm.tick(500f))
        val g = game(mode = WordGame.Mode.HUNGRY); var m: WordGame.Meal? = null; var t = 0f; while (m == null && t < 60f) { m = g.tick(0.1f); t += 0.1f }
        assertTrue("$t", t in 25f..40f); assertTrue(m!!.ember); g.whole()
        repeat(20_000) { g.tick(0.1f) }; assertTrue(g.over)
    }

    /** Des centaines de parties entières : le plateau reste plein, un mot connu existe toujours, les bons joueurs vont plus loin. */
    @Test fun wholeGamesNeverGetStuck() {
        val report = StringBuilder()
        for (l in langs) {
            val means = ArrayList<Double>()
            for ((skill, most) in listOf("child" to 3, "reader" to 5, "adult" to 7)) {
                val levels = ArrayList<Int>(); val scores = ArrayList<Int>(); val turns = ArrayList<Int>()
                for (s in 1L..12L) {
                    val g = game(l, seed = s); val r = java.util.Random(s)
                    while (!g.over && g.words < 160) {
                        // le joueur voit quelques mots au hasard parmi ceux de sa force, et prend le plus rentable
                        val pick = g.finder.best(g.board, if (most > 5) 2 else 3, most) { p, n, _, _ -> if (r.nextInt(4) > 0) -1 else (0 until n).sumOf { k -> if (g.board[p[k]]!!.flavour == Flavour.EMBER) 6 else 1 } }
                            ?: g.hint() ?: g.finder.best(g.board, 1, 8) { _, _, _, _ -> 0 }
                        assertNotNull("$l $s: no word", pick)
                        val m = g.eat(pick!!.path.toList())!!; if (!m.over) g.whole()
                    }
                    levels += g.level; scores += g.score; turns += g.words
                }
                report.append("$l $skill: words ${turns.average().toInt()}, level ${"%.1f".format(levels.average())}, score ${scores.average().toInt()}\n"); means += scores.average()
            }
            assertTrue(l, means[0] < means[2])
        }
        File("build/words_report.txt").apply { parentFile.mkdirs() }.writeText(report.toString())
    }

    @Test fun coinsStayNearARace() {
        assertEquals(0, com.goodbrainrot.app.data.Rewards.words(0, 0)); assertEquals(110, com.goodbrainrot.app.data.Rewards.words(99_999, 30)); assertTrue(com.goodbrainrot.app.data.Rewards.words(1500, 2) in 40..60)
    }

    @Test fun searchingIsFast() { val g = game("ru"); g.finder.count(g.board, 1, 9999, 8); val t = System.nanoTime(); repeat(20) { g.finder.count(g.board, 1, 9999, 8) }; val ms = (System.nanoTime() - t) / 2e7; assertTrue("$ms ms", ms < 60) }

    private companion object { val books = HashMap<String, WordBook>() }
}
