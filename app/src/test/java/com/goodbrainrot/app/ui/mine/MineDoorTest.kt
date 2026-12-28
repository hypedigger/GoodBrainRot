package com.goodbrainrot.app.ui.mine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs

/** « Mine de rien » : la porte se lit d'un coup d'œil, et ce qui ne se casse pas ne ressemble jamais à ce qui se casse. */
class MineDoorTest {
    private val o = FloatArray(4)

    @Test fun `fermee elle ne bouge pas et n'eclaire pas`() {
        for (t in floatArrayOf(-1f, 0f)) { assertEquals(0f, MineDoor.leaf(t), 1e-4f); assertEquals(0f, MineDoor.light(t), 0f); assertEquals(0f, MineDoor.wave(t), 0f); MineDoor.lock(t, o); assertEquals(MineDoor.LOCK, o[0], 1e-4f); assertEquals(1f, o[3], 0f) }
    }
    @Test fun `une fois ouverte la lumiere ne s'eteint jamais`() {
        var t = 0.6f; while (t < 600f) { assertTrue("trop faible à $t", MineDoor.light(t) > 0.85f); assertTrue(MineDoor.light(t) < 2.2f); t += 0.13f }
        assertEquals(MineDoor.WIDE, MineDoor.leaf(2f), 0.01f); MineDoor.lock(1f, o); assertEquals(0f, o[3], 1e-3f)
    }
    @Test fun `rien ne saute d'une image a l'autre`() {
        var t = 0f; val a = FloatArray(4); MineDoor.lock(0f, a); val d = 1f / 60f
        while (t < 3f) { MineDoor.lock(t + d, o); for (k in 0..3) assertTrue("cadenas $k à $t", abs(o[k] - a[k]) < 0.16f); assertTrue(o[0] >= MineDoor.LYING); o.copyInto(a)
            assertTrue(abs(MineDoor.leaf(t + d) - MineDoor.leaf(t)) < 0.25f); assertTrue(abs(MineDoor.light(t + d) - MineDoor.light(t)) < 0.12f); assertTrue(abs(MineDoor.wave(t + d) - MineDoor.wave(t)) < 0.35f); t += d }
    }
    @Test fun `l'onde passe partout dans la salle en moins d'une seconde et demie`() {
        for (depth in 0..8) for (seed in 1..6) { val p = MinePlan(depth, seed)
            for (j in 0 until p.h) for (i in 0 until p.w) if (p.inside(i, j)) { val far = kotlin.math.hypot(p.x(i) - p.x(p.exitI), p.z(j) - p.z(p.exitJ)); var seen = false; var t = 0f; while (t < 1.5f) { if (abs(MineDoor.waveAt(t) - far) < 1f && MineDoor.wave(t) > 0.12f) seen = true; t += 0.01f }; assertTrue("coin oublié à $far m", seen) } }
        assertEquals(0f, MineDoor.wave(1.5f), 0f)
    }
    @Test fun `le repere n'apparait que si la porte est hors de l'image et montre le bon cote`() {
        fun at(x: Float, y: Float) = MineDoor.edge(x, y, 1000f, 500f, 60f, 120f, 940f, 440f, o)
        assertFalse(at(500f, 250f)); assertFalse(at(30f, 30f))
        assertTrue(at(500f, -300f)); assertEquals(500f, o[0], 0f); assertEquals(120f, o[1], 0f); assertEquals(-PI.toFloat() / 2f, o[2], 1e-3f)
        assertTrue(at(1600f, 200f)); assertEquals(940f, o[0], 0f); assertEquals(0f, o[2], 1e-3f)
        assertTrue(at(-400f, -400f)); assertEquals(60f, o[0], 0f); assertEquals(120f, o[1], 0f); assertTrue(o[2] < -PI.toFloat() / 2f)
    }

    private fun lum(c: Int) = 0.30f * ((c shr 16) and 255) + 0.59f * ((c shr 8) and 255) + 0.11f * (c and 255)
    @Test fun `la roche mere est toujours plus sombre et plus froide que ce qui se casse`() {
        for ((d, l) in MineLook.ALL.withIndex()) {
            for (c in intArrayOf(l.rock, l.hard)) assertTrue("galerie $d : ${lum(l.bed)} contre ${lum(c)}", lum(l.bed) < 0.66f * lum(c))
            assertTrue("galerie $d : bleu avant rouge", (l.bed and 255) > ((l.bed shr 16) and 255) + 8)
        }
    }
    @Test fun `autour de la salle rien ne ressemble a un bloc ni a une caisse`() {
        val same = listOf("rock", "hard", "vein", "ore", "cluster", "crate", "barrel", "gem", "nugget")
        for (depth in 0..5) for (seed in 1..3) {
            val sim = MineSim(MinePlan(depth, seed), 0, seed); val s = MineScene(sim, MineLook.of(depth), 1, depth, seed); var walls = 0
            for (p in s.props) { val id = MineKinds.ALL[p.kind].id; assertTrue("$id au bord de la galerie $depth", same.none { id.startsWith(it) }); if (id.startsWith("bed") || id.startsWith("sill")) walls++ }
            assertTrue("trop peu de murs : $walls", walls > 40); assertTrue("trop d'objets : ${s.props.size}", s.props.size < 900)
            // toute lumière de couleur vient d'un bloc qui se casse
            for (g in s.glows) if (g.color == s.look.vein) assertTrue(g.of != null); assertEquals(3, s.glows.count { it.gate })
        }
    }
    @Test fun `un bloc intact montre deja des fentes et elles s'ouvrent a chaque coup`() {
        val b = MineSim(MinePlan(0, 3), 0).blocks[0]; val a = b.seam; assertTrue(a in 0.1f..0.35f); b.hp *= 0.5f; assertTrue(b.seam > a + 0.2f); b.hp = 0f; assertEquals(1f, b.seam, 1e-4f)
    }
}
