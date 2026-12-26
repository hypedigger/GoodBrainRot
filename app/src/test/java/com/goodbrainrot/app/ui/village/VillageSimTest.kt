package com.goodbrainrot.app.ui.village

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VillageSimTest {
    private val quiet = VillageMode(0, 999, 0f, 0)
    private val letters = mapOf('.' to Piece.NONE, 'g' to Piece.GRASS, 'b' to Piece.BUSH, 't' to Piece.TREE, 'h' to Piece.HOUSE, 'm' to Piece.MANOR, 'c' to Piece.CASTLE, 'p' to Piece.PALACE, 'D' to Piece.DOG, 'z' to Piece.SLEEPER, 'k' to Piece.KENNEL, 'G' to Piece.GUARDIAN)

    /** Un plateau écrit à la main, relu par la sauvegarde. */
    private fun board(rows: String, hand: Piece, basket: Piece = Piece.NONE, mode: VillageMode = quiet): VillageSim {
        val r = rows.trim().split(Regex("\\s+")); var id = 1; val cells = r.joinToString("").map { letters.getValue(it) }; val ids = cells.map { if (it == Piece.DOG || it == Piece.SLEEPER) id++ else 0 }
        return VillageSim.load(listOf(1, r.size, hand.name, basket.name, 0, 20, 7L, id, "GRASS", cells.joinToString("") { ('a' + it.ordinal).toString() }, ids.joinToString(",")).joinToString(";"), mode)!!
    }

    @Test fun threeAlikeBecomeOneFinerWhereTheLastWasPut() {
        val v = board("gg... ..... ..... ..... .....", Piece.GRASS); assertEquals(listOf(1, 0), v.preview(2)); val e = v.play(2)
        assertEquals(Piece.BUSH, v.at(2)); assertEquals(Piece.NONE, v.at(0)); assertEquals(Piece.NONE, v.at(1)); assertEquals(10, v.score); assertTrue(e[1] is Ev.Merge)
    }

    @Test fun cornersDoNotTouch() { val v = board("g.... .g... ..... ..... .....", Piece.GRASS); v.play(12); assertEquals(Piece.GRASS, v.at(12)); assertEquals(0, v.score) }

    @Test fun oneMergeLeadsToTheNext() {
        val v = board("gg.b. ...b. ..... ..... .....", Piece.GRASS); val m = v.play(2).filterIsInstance<Ev.Merge>()
        assertEquals(listOf(Piece.BUSH, Piece.TREE), m.map { it.piece }); assertEquals(listOf(1, 2), m.map { it.chain }); assertEquals(Piece.TREE, v.at(2)); assertEquals(10 + 45, v.score); assertEquals(Piece.TREE, v.finest)
    }

    @Test fun fourAreWorthMoreThanThree() { val v = board("gg.g. ..... ..... ..... .....", Piece.GRASS); v.play(2); assertEquals(15, v.score) }

    @Test fun theFinestOnesStay() { val v = board("pp... ..... ..... ..... .....", Piece.GRASS); v.play(2); assertEquals(Piece.PALACE, v.at(0)); assertNull(Piece.PALACE.next); assertNull(Piece.GUARDIAN.next) }

    @Test fun nothingIsPutOnATakenPlace() { val v = board("gg... ..... ..... ..... .....", Piece.GRASS); assertTrue(v.play(0).isEmpty()); assertTrue(v.play(-1).isEmpty()); assertTrue(v.play(25).isEmpty()); assertEquals(20, v.turn); assertFalse(v.canUndo) }

    @Test fun aCorneredCerberusFallsAsleep() { val v = board("Dg... ..... ..... ..... .....", Piece.TREE); val e = v.play(5); assertEquals(Piece.SLEEPER, v.at(0)); assertTrue(e.any { it is Ev.Sleep && it.cell == 0 }) }

    @Test fun aPackIsCorneredOnlyWhenAllAre() {
        val v = board("DDg.. g.... ..... ..... .....", Piece.TREE); v.play(12); assertEquals(Piece.DOG, v.at(0)); assertEquals(Piece.DOG, v.at(1)); v.play(6); assertEquals(Piece.SLEEPER, v.at(0)); assertEquals(Piece.SLEEPER, v.at(1))
    }

    @Test fun threeSleepersMakeAKennelAndThreeKennelsAGuardian() {
        val v = board("DDDt. gbh.. ..... ..... .....", Piece.TREE); v.play(24); assertEquals(Piece.KENNEL, v.at(2)); assertEquals(Piece.NONE, v.at(0)); assertEquals(3 * 5 + 80, v.score)
        val w = board("kkzz. ..D.. ..... ..... .....", Piece.BONE); val m = w.play(7).filterIsInstance<Ev.Merge>(); assertEquals(listOf(Piece.KENNEL), m.map { it.piece })
        val x = board("kkDzz ..... ..... ..... .....", Piece.BONE); assertEquals(listOf(Piece.KENNEL, Piece.GUARDIAN), x.play(2).filterIsInstance<Ev.Merge>().map { it.piece }); assertEquals(Piece.GUARDIAN, x.at(2))
    }

    @Test fun theBoneOnlyGoesToAnAwakeCerberus() { val v = board("D.g.. ..... ..... ..... .....", Piece.BONE); assertFalse(v.fits(1)); assertFalse(v.fits(2)); assertTrue(v.fits(0)); val e = v.play(0); assertTrue((e[0] as Ev.Sleep).bone); assertEquals(Piece.SLEEPER, v.at(0)) }

    @Test fun theSeedBecomesWhatPaysMost() {
        val v = board("gg.hh ..... ..... ..... .....", Piece.SEED); v.play(2); assertEquals(Piece.MANOR, v.at(2)); assertEquals(300, v.score)
        val w = board("g.... ..... ..... ..... .....", Piece.SEED); w.play(12); assertEquals(Piece.BUSH, w.at(12))
        // l'herbe d'abord, quand elle entraîne la suite
        val x = board("gg.b. ...b. ..... ..... .....", Piece.SEED); x.play(2); assertEquals(Piece.TREE, x.at(2)); assertEquals(55, x.score)
    }

    @Test fun aStepIsOneFreePlaceAndKeepsItsNumber() {
        val v = board("..... ..... ..D.. ..... .....", Piece.TREE, mode = VillageMode(1, 0, 1f, 0)); val w = v.play(0).filterIsInstance<Ev.Walk>().single(); assertEquals(12, w.from); assertTrue(w.to in listOf(7, 11, 13, 17)); assertEquals(1, v.dog(w.to)); assertEquals(0, v.dog(12)); assertEquals(Piece.NONE, v.at(12))
    }

    @Test fun undoGivesBackTheSameTurnAndTheSameLuck() {
        val v = VillageSim.fresh(5, VillageMode.ALL[2], 42L); repeat(12) { v.play((0 until 25).first { v.fits(it) }) }; val was = v.save().substringBefore("/"); val c = (0 until 25).last { v.fits(it) }
        v.play(c); val after = v.save().substringBefore("/"); assertTrue(v.undo()); assertEquals(was, v.save()); assertFalse(v.undo()); v.play(c); assertEquals(after, v.save().substringBefore("/"))
    }

    @Test fun theBasketKeepsOneAndExchanges() { val v = board("..... ..... ..... ..... .....", Piece.TREE); v.swap(); assertEquals(Piece.TREE, v.basket); val h = v.hand; v.swap(); assertEquals(Piece.TREE, v.hand); assertEquals(h, v.basket); assertEquals(20, v.turn); assertTrue(v.undo()); assertEquals(h, v.hand) }

    @Test fun aSavedGameComesBackWithItsUndo() {
        val v = VillageSim.fresh(6, VillageMode.ALL[1], 5L); repeat(9) { v.play((0 until 36).first { v.fits(it) }) }; val w = VillageSim.load(v.save(), VillageMode.ALL[1]); assertNotNull(w); assertEquals(v.save(), w!!.save()); assertTrue(w.canUndo)
        for (bad in listOf(null, "", "1;5", v.save().replace("1;6", "1;5"), v.save().drop(9), "2" + v.save().drop(1))) assertNull(VillageSim.load(bad, VillageMode.ALL[1]))
    }

    /** Un joueur qui prend la fusion quand il y en a une, et sinon pose près de ses semblables. */
    private fun bot(v: VillageSim, clever: Boolean): Int {
        val r = java.util.Random(v.side.toLong()); var n = 0
        while (!v.over && n < 5000) {
            var fit = (0 until v.size).filter { v.fits(it) }; if (fit.isEmpty()) { v.swap(); fit = (0 until v.size).filter { v.fits(it) } }; assertTrue("nowhere to put ${v.hand}", fit.isNotEmpty())
            val c = if (!clever) fit[r.nextInt(fit.size)] else fit.maxByOrNull { c -> v.preview(c).size * 10 + v.near(c).count { v.at(it) == v.hand } * 3 - v.near(c).count { v.at(it) == Piece.NONE } + r.nextFloat() }!!
            assertTrue(v.play(c).isNotEmpty()); n++
            for (i in 0 until v.size) { assertEquals(v.at(i) == Piece.DOG || v.at(i) == Piece.SLEEPER, v.dog(i) != 0); if (v.at(i) == Piece.DOG && !v.over) { val pack = HashSet<Int>(); val todo = ArrayDeque(listOf(i)); while (todo.isNotEmpty()) { val q = todo.removeFirst(); if (pack.add(q)) todo += v.near(q).filter { v.at(it) == Piece.DOG } }; assertTrue(pack.any { p -> v.near(p).any { v.at(it) == Piece.NONE } }) } }
        }
        return n
    }

    @Test fun everyGameEndsAndLastsAFewMinutes() {
        for (side in listOf(5, 6)) for (m in 0..2) for (clever in listOf(false, true)) {
            val g = (1L..60L).map { seed -> val v = VillageSim.fresh(side, VillageMode.ALL[m], seed * 7919); val n = bot(v, clever); assertTrue(v.over); Triple(n, v.score, v.finest) }; val turns = g.map { it.first }.sorted()
            println("side $side mode $m clever $clever : turns ${turns[6]}/${turns[30]}/${turns[53]} score ${g.map { it.second }.sorted().let { "${it[6]}/${it[30]}/${it[53]}" }} finest ${g.groupingBy { it.third }.eachCount()}")
            assertTrue(turns.last() < 5000); if (clever) assertTrue("too short: ${turns[30]}", turns[30] >= 25)
        }
    }
}
