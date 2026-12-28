package com.goodbrainrot.app.ui.cubes

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CubeWorldTest {
    private val g = CubeWorld.GROUND + 1
    private fun flat() = CubeWorld(Land.PLAN).start()

    @Test fun savedWorldsComeBack() {
        for (l in Land.entries) { val w = CubeWorld(l).start(); val s = w.encode(); assertArrayEquals(w.c, CubeWorld.decode(l, s)!!.c); assertTrue("${s.length}", s.length < 9000) }
        assertNull(CubeWorld.decode(Land.MEADOW, "")); assertNull(CubeWorld.decode(Land.MEADOW, "1x7199")); assertNull(CubeWorld.decode(Land.MEADOW, "1x99999")); assertNull(CubeWorld.decode(Land.MEADOW, "a,b"))
    }

    /** Une sauvegarde abîmée rend une île neuve, jamais un plantage. */
    @Test fun aDamagedSaveIsRefused() {
        for (s in listOf("1,1x2147483647", "1x-5", "1x0", "x", "1x", ",", "1x7200,1")) assertNull(s, CubeWorld.decode(Land.MEADOW, s))
    }

    /** Ce qui s'enregistre suit chaque geste, sans attendre les maillages, et nomme toujours l'île dont c'est le contenu. */
    @Test fun whatIsSavedFollowsEveryChange() {
        val s = CubeStage(); val a = flat(); a.place(Cube.RED, 10, g, 10); val b = flat()
        s.open(a, 1, CubeStage.Mode.BUILD); val full = a.encode(); assertEquals(1, s.saved.slot); assertEquals(full, s.saved.code)
        s.undo(); assertEquals(b.encode(), s.saved.code); s.redo(); assertEquals(full, s.saved.code); assertEquals(1, s.saved.slot)
        s.open(b, 2, CubeStage.Mode.SHOW); assertEquals(2, s.saved.slot); assertEquals(b.encode(), s.saved.code); s.close()
    }

    @Test fun undoAndRedo() {
        val w = flat(); val a = w.encode(); assertFalse(w.canUndo)
        assertNotNull(w.place(Cube.RED, 10, g, 10)); assertNotNull(w.place(Cube.BLUE, 10, g + 1, 10)); val b = w.encode()
        w.undo(); w.undo(); assertEquals(a, w.encode()); assertNull(w.undo()); w.redo(); w.redo(); assertEquals(b, w.encode()); assertNull(w.redo())
        w.undo(); w.place(Cube.PINK, 11, g, 10); assertFalse(w.canRedo)
    }

    /** Une porte suit ses murs, se tourne dans les quatre sens, et s'en souvient ; celles d'avant ne bougent pas. */
    @Test fun doorsTurnAndRemember() {
        val w = flat(); val i = CubeWorld.ix(10, g, 10)
        // sans mur : face à celui qui regarde ; entre deux murs : dans leur alignement, d'où qu'on regarde
        assertEquals(0, w.facing(10, g, 10, 0.3f, 2f)); assertEquals(1, w.facing(10, g, 10, 2f, 0.3f))
        w.place(Cube.RED, 10, g, 9); w.place(Cube.RED, 10, g, 11); assertEquals(1, w.facing(10, g, 10, 0f, 2f))
        w.place(Cube.DOOR, 10, g, 10, 1); assertEquals(Cube.DOOR, w.at(i)); assertEquals(1, w.turnOf(i))
        for (q in listOf(2, 3, 0, 1)) { assertNotNull(w.turn(i)); assertEquals(q, w.turnOf(i)); assertEquals(q, CubeWorld.decode(Land.PLAN, w.encode())!!.turnOf(i)) }
        w.undo(); assertEquals(0, w.turnOf(i)); assertNull("only doors turn", w.turn(CubeWorld.ix(10, g, 9)))
        // elle descend avec son support sans changer de sens
        val f = flat(); f.place(Cube.RED, 6, g, 6); f.place(Cube.DOOR, 6, g + 1, 6, 3); f.remove(6, g, 6); assertEquals(3, f.turnOf(CubeWorld.ix(6, g, 6)))
        // une île d'avant : la porte suit toujours ses murs
        val o = flat(); o.set(6, g, 6, Cube.DOOR); assertEquals(0, o.turnOf(CubeWorld.ix(6, g, 6))); o.set(6, g, 7, Cube.RED); assertEquals(1, o.turnOf(CubeWorld.ix(6, g, 6)))
        assertEquals(1, CubeWorld.decode(Land.PLAN, o.encode())!!.turnOf(CubeWorld.ix(6, g, 6)))
    }

    @Test fun softThingsFallToTheGround() {
        val w = flat(); val i = w.place(Cube.FLOWER, 10, g + 4, 10)!!.at[0]; assertEquals(CubeWorld.ix(10, g, 10), i)
        w.place(Cube.RED, 11, g, 10); w.place(Cube.LAMP, 11, g + 1, 10); w.remove(11, g, 10); assertEquals(Cube.LAMP, w.at(11, g, 10)); assertEquals(Cube.AIR, w.at(11, g + 1, 10))
        w.undo(); assertEquals(Cube.RED, w.at(11, g, 10)); assertEquals(Cube.LAMP, w.at(11, g + 1, 10))
    }

    @Test fun theIslandKeepsItsBottom() {
        val w = flat(); assertNull(w.remove(10, 0, 10)); assertNull(w.remove(10, 2, 10)); assertNotNull(w.remove(10, CubeWorld.GROUND, 10)); assertNull(w.place(Cube.RED, 10, CubeWorld.H, 10)); assertNull(w.place(Cube.RED, -1, g, 3))
    }

    @Test fun waterFallsSpreadsAndLeavesTheIsland() {
        val w = flat(); w.place(Cube.RED, 10, g, 10); w.place(Cube.RED, 10, g + 1, 10); w.place(Cube.WATER, 10, g + 2, 10); val f = w.flow(CubeWorld.Water())
        assertTrue(f.wet(11, g + 2, 10)); assertTrue(f.wet(11, g, 10)); assertTrue(f.fall[CubeWorld.ix(11, g, 10)]); assertTrue(f.wet(13, g, 10)); assertFalse(f.wet(10, g, 10))
        assertEquals(CubeWorld.ix(10, g + 2, 10), f.src[CubeWorld.ix(11, g, 10)]); assertTrue(f.void.isEmpty())
        val e = flat(); e.place(Cube.WATER, 15, g, 10); assertTrue(e.flow(CubeWorld.Water()).void.isNotEmpty())
        assertTrue("the meadow has its waterfall", CubeWorld(Land.MEADOW).start().flow(CubeWorld.Water()).void.isNotEmpty())
        val pool = CubeWorld(Land.BEACH).start().flow(CubeWorld.Water()); assertTrue("the lagoon stays full", pool.void.isEmpty() && pool.wet(12, CubeWorld.GROUND, 13))
    }

    @Test fun theFingerFindsTheFace() {
        val w = flat(); w.place(Cube.RED, 10, g, 10); val h = CubeWorld.Hit()
        assertTrue(w.ray(0.5f, 9f, 0.5f, 0f, -1f, 0f, h)); assertEquals(CubeWorld.ix(10, g, 10), h.i); assertEquals(2, h.face); assertEquals(1f, h.py, 0.01f)
        assertTrue(w.ray(9f, 0.5f, 0.5f, -1f, 0f, 0f, h)); assertEquals(CubeWorld.ix(10, g, 10), h.i); assertEquals(0, h.face)
        assertFalse(w.ray(30f, 30f, 30f, 0f, 1f, 0f, h)); assertTrue(w.ray(3f, 9f, 0.5f, 0f, -1f, 0f, h, null, setOf(CubeWorld.ix(13, g + 2, 10)))); assertEquals(CubeWorld.ix(13, g + 2, 10), h.i)
    }

    @Test fun walkingClimbsOneStepAndUsesDoors() {
        val w = flat(); for (z in 0 until CubeWorld.N) for (y in 0..1) if (w.at(12, CubeWorld.GROUND, z).solid) w.set(12, g + y, z, Cube.RED)
        val a = CubeWorld.ix(10, g, 10); val b = CubeWorld.ix(14, g, 10); val blocked = w.path(a, b); assertTrue(blocked.isEmpty() || CubeWorld.x(blocked.last()) < 12)
        w.set(12, g, 10, Cube.DOOR); assertEquals(b, w.path(a, b).last())
        w.set(12, g, 10, Cube.RED); w.set(11, g, 10, Cube.BLUE); assertEquals("a step, then the wall, then a jump down", b, w.path(a, b).last())
        for (l in Land.entries) { val s = CubeWorld(l).start(); val n = s.near(10, 15); assertTrue(n >= 0 && s.stand(CubeWorld.x(n), CubeWorld.y(n), CubeWorld.z(n))) }
    }

    @Test fun roofsMeetTheirNeighbours() {
        val w = flat(); for (x in 9..11) w.set(x, g, 10, Cube.ROOF)
        assertEquals("the ridge runs through", w.roofHeight(9, g, 10, 1f, 0.5f), w.roofHeight(10, g, 10, 0f, 0.5f), 0.001f); assertEquals(0f, w.roofHeight(10, g, 10, 0.5f, 0f), 0.001f); assertEquals(0.5f, w.roofHeight(10, g, 10, 0.5f, 0.5f), 0.001f)
        w.set(4, g, 8, Cube.ROOF); assertTrue("alone, it is a pointed hat", w.roofHeight(4, g, 8, 0.5f, 0.5f) > 1.2f)
    }

    @Test fun meshesFitTheirBuffers() {
        for (l in Land.entries) { val w = CubeWorld(l).start(); val b = CubeBaked(1, emptySet()).bake(w, null, 0f); assertTrue(b.faces.round + b.faces.flat in 200..4000); assertTrue(b.water.nv < 60000); assertEquals(w.encode(), b.code) }
        // une île pleine jusqu'en haut, tout en damier : le pire des cas
        val w = flat(); for (y in g until CubeWorld.H) for (z in 0 until CubeWorld.N) for (x in 0 until CubeWorld.N) if ((x + y + z) % 2 == 0) w.set(x, y, z, if (y % 3 == 0) Cube.ROOF else Cube.WATER); val b = CubeBaked(1, emptySet()).bake(w, null, 0f); assertTrue(b.water.nv <= 65535); assertTrue((b.roof?.verts ?: 0) <= 65535)
    }
}
