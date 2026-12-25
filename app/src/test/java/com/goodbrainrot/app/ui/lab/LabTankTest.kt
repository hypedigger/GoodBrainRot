package com.goodbrainrot.app.ui.lab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class LabTankTest {
    private val dt = 1f / 60f
    private fun drop(w: Stuff, boat: Boolean = false, marbles: Int = 0): Bather { val b = Bather(w, 0f, 0f, 0.4f, 0.2f, Q.euler(0f), Q.euler(0f), 0.03f); b.y = 1.6f; b.boat = boat; b.release(); b.cargo = marbles; for (i in 0 until 900) b.swim(1f, 0f, dt); return b }

    @Test fun lightThingsFloatAndHeavyOnesSink() { for (w in Stuff.entries) { val b = drop(w); assertEquals(w.name, w.floats, b.afloat(1f)); if (!w.floats) assertEquals(w.name, 0f, b.y, 0.01f) } }
    @Test fun corkFloatsHigherThanWoodAndWoodThanApple() { val c = drop(Stuff.CORK).y; val w = drop(Stuff.WOOD).y; val a = drop(Stuff.APPLE).y; assertTrue(c > w); assertTrue(w > a) }
    /** La part sous l'eau d'une chose qui flotte est égale à sa densité : la poussée d'Archimède. */
    @Test fun floatingThingsPushAwayTheirOwnWeight() { for (w in Stuff.entries.filter { it.floats }) { val b = drop(w); assertEquals(w.name, w.density, Buoy.under(1f - b.y, b.tall), 0.02f) } }
    @Test fun sameClayBallSinksBoatFloats() { assertFalse(drop(Stuff.CLAY).afloat(1f)); assertTrue(drop(Stuff.CLAY, boat = true).afloat(1f)) }
    @Test fun twoMarblesFloatThreeSink() { assertTrue(drop(Stuff.CLAY, true, 1).afloat(1f)); assertTrue(drop(Stuff.CLAY, true, 2).afloat(1f)); assertFalse(drop(Stuff.CLAY, true, 3).afloat(1f)); assertTrue(Buoy.boatFloats(2)); assertFalse(Buoy.boatFloats(3)) }
    /** Posé d'un peu haut, un bateau vide plonge puis remonte ; façonné sous l'eau, il est plein et reste au fond. */
    @Test fun emptyBoatBobsBackButAFloodedOneStaysDown() { val b = drop(Stuff.CLAY, true); assertFalse(b.full); val c = drop(Stuff.CLAY); c.boat = true; c.full = true; for (i in 0 until 300) c.swim(1f, 0f, dt); assertFalse(c.afloat(1f)); assertEquals(0f, c.y, 0.01f) }
    @Test fun boatSinksDeeperWithEachMarble() { var last = 9f; for (n in 0..2) { val y = drop(Stuff.CLAY, true, n).y; assertTrue(y < last - 0.02f); last = y } }
    @Test fun everythingCalmsDown() { for (w in Stuff.entries) { val b = drop(w); assertTrue(w.name, abs(b.vy) < 0.02f); assertTrue(b.calm > 1f) } }
    @Test fun thingsComeHome() { val b = Bather(Stuff.APPLE, 1f, 2f, 0.4f, 0.2f, Q.euler(0f), Q.euler(0f), 0.03f); b.x = 0f; b.z = 0f; b.y = 1f; b.release(); b.home(); var n = 0; while (!b.back(dt) && n < 400) n++; assertEquals(Bather.At.HOME, b.at); assertEquals(1f, b.x, 1e-3f); assertEquals(2f, b.z, 1e-3f); assertEquals(0f, b.y, 1e-3f) }
}
