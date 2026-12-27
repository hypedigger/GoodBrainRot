package com.goodbrainrot.app.ui.boa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

/** Le boa : ses courbes, ses chocs, son appétit, et l'arrêt du jeu selon l'âge. */
class BoaSimTest {
    private val garden = Garden.first(); private val gardens = Garden.ALL.map { it() }
    /** La même allure, portail toujours fermé : la partie dure. */
    private fun shut(m: BoaMode) = BoaMode(m.speed, m.rise, m.most, m.curve, m.guard, m.ends, m.chain, 9999)
    private fun play(mode: BoaMode, seed: Int, secs: Float, garden: Garden = this.garden, each: (BoaSim) -> Unit = {}): BoaSim { val s = BoaSim(garden, shut(mode), seed); var t = 0f; while (t < secs && !s.over) { s.pilot(); s.step(1 / 60f); each(s); t += 1 / 60f }; return s }

    @Test fun `the head turns in wide curves, never on the spot`() { for (m in BoaMode.ALL) { val s = BoaSim(garden, m, 3); s.led = true; for (i in 0 until 240) { s.aim = if (i / 40 % 2 == 0) 3f else 0f; val a = s.head; s.step(1 / 60f); if (s.dizzy <= 0f) assertTrue("turn", abs(BoaSim.wrap(s.head - a)) <= s.speed / m.curve / 60f * 1.6f + 0.02f) } } }
    @Test fun `without a finger the head keeps its way`() { val s = BoaSim(garden, BoaMode.CHILD, 1); s.step(0.2f); val a = s.head; s.step(0.5f); assertEquals(a, s.head, 0.35f) }
    @Test fun `the body follows the very path of the head`() { val s = BoaSim(garden, BoaMode.CHILD, 2); s.led = true; val xs = ArrayList<FloatArray>(); repeat(180) { s.aim = it * 0.02f; s.step(1 / 60f); xs.add(floatArrayOf(s.path.far, s.x, s.z)) }; for (p in xs) if (s.path.far - p[0] < s.len) assertTrue(hypot(s.path.x(p[0]) - p[1], s.path.z(p[0]) - p[2]) < 0.05f) }
    @Test fun `the head never enters a rock nor leaves the garden`() { val n = FloatArray(2); for (garden in gardens) for (m in BoaMode.ALL) for (seed in 1..4) play(m, seed, 40f, garden) { s -> if (s.leaving < 0f) for (l in garden.lumps) assertTrue("rock", hypot(s.x - l.x, s.z - l.z) > l.r + BoaSim.NOSE - 0.12f); if (s.leaving < 0f) assertTrue("wall", garden.wallAt(s.x, s.z, n) > BoaSim.NOSE - 0.05f) } }
    @Test fun `a corner is never a trap, whatever the child asks`() { for (garden in gardens) for (m in BoaMode.ALL) for (k in 0 until 16) { val s = BoaSim(garden, BoaMode(m.speed, 0f, m.most, m.curve, m.guard, false, 5f, 99), k); s.led = true; s.aim = k * 0.3927f; s.step(9f); val x = s.x; val z = s.z; s.aim += 3.1416f; var gone = 0f; repeat(300) { s.step(1 / 60f); gone = maxOf(gone, hypot(s.x - x, s.z - z)) }; assertTrue("stuck $k at $x $z", gone > 3f) } }
    /** Des enfants maladroits : droit sur le fruit sans rien contourner, toujours le même côté, au hasard. Entre un rocher et le mur, la tête restait prise. */
    @Test fun `no clumsy finger ever gets the boa stuck`() { for (garden in gardens) for (m in BoaMode.ALL) for (kind in 0..2) for (seed in 1..12) { val r = java.util.Random(seed * 7919L); val s = BoaSim(garden, shut(m), seed); s.led = true; var hx = s.x; var hz = s.z; var since = 0f; var t = 0f; var next = 0f; s.aim = BoaSim.wrap(r.nextFloat() * 6.28f)
        while (t < 45f && !s.over) { if (t >= next) { next = t + 0.1f + 0.9f * r.nextFloat(); if (kind == 0) s.fruits.filter { it.gulp < 0f }.minByOrNull { hypot(it.x - s.x, it.z - s.z) }?.let { s.aim = kotlin.math.atan2(it.z - s.z, it.x - s.x) } else if (kind == 2) s.aim = BoaSim.wrap(r.nextFloat() * 6.28f) }
            s.step(1 / 60f); t += 1 / 60f; if (hypot(s.x - hx, s.z - hz) > 0.8f) { hx = s.x; hz = s.z; since = t }; assertTrue("finger $kind, seed $seed, stuck at ${s.x} ${s.z}", t - since < 2.5f) } } }
    @Test fun `a fruit grows the body and becomes a bump that ends at the tail`() { val heard = ArrayList<BoaSim.Ev>(); val s = BoaSim(garden, BoaMode.BABY, 5); s.heard = { e, _, _ -> heard.add(e) }; val l = s.len; var t = 0f; while (t < 60f && BoaSim.Ev.FART !in heard) { s.pilot(); s.step(1 / 60f); t += 1 / 60f }; assertTrue(BoaSim.Ev.BITE in heard && BoaSim.Ev.GULP in heard && BoaSim.Ev.FART in heard); assertTrue(s.len > l); assertTrue(s.score >= 10) }
    @Test fun `there is always something to eat within reach`() { for (garden in gardens) for (seed in 1..6) play(BoaMode.CHILD, seed, 60f, garden) { s -> assertTrue(s.fruits.size >= BoaSim.FRUITS - 1); for (f in s.fruits) assertTrue(garden.free(f.x, f.z, 0.9f)) } }
    /** Le voyage : après assez de fruits le portail s'ouvre, le boa sort, et reparaît dans le jardin suivant avec sa longueur et ses points. */
    @Test fun `the gate opens after the feast and leads to the next garden`() { for (m in BoaMode.ALL) { var s = BoaSim(gardens[0], m, 11); for (k in 1..6) {
        val heard = ArrayList<BoaSim.Ev>(); s.heard = { e, _, _ -> heard.add(e) }; var t = 0f; while (!s.gone && !s.over && t < 150f) { s.pilot(); s.step(1 / 60f); t += 1 / 60f }; if (s.over) break; assertTrue("garden $k, ${s.here} fruits, open ${s.open}", s.gone); assertTrue(s.here >= m.feast); assertEquals(1, heard.count { it == BoaSim.Ev.GATE }); assertEquals(1, heard.count { it == BoaSim.Ev.LEFT })
        val g = gardens[k % 4]; val n = BoaSim(g, m, 20 + k, s); assertEquals(s.len, n.len, 1e-3f); assertEquals(s.score, n.score); assertTrue(n.coming); assertFalse(n.open); assertTrue(n.shown < n.len || n.len < 4f); s = n } } }
    @Test fun `a closed gate holds`() { val s = BoaSim(garden, BoaMode.BABY, 3); s.drop(garden.gate, garden.z0 + 3f, -1.5708f); s.led = true; repeat(240) { s.aim = -1.5708f; s.step(1 / 60f); assertTrue(s.z > garden.z0) }; assertTrue(s.leaving < 0f) }
    @Test fun `the whole gate can be reached`() { for (g in gardens) for (i in -4..4) { val s = BoaSim(g, BoaMode.CHILD, 3); s.drop(g.gate + i * 0.45f, g.z0 + 3.4f, -1.5708f); s.unlock(); s.led = true; var t = 0f; while (!s.gone && t < 4f) { s.aim = -1.5708f; s.step(1 / 60f); t += 1 / 60f }; assertTrue("from $i", s.gone); assertEquals(g.gate, s.x, 0.25f) } }
    @Test fun `the youngest never lose, they climb over themselves`() { for (seed in 1..6) assertFalse(play(BoaMode.BABY, seed, 120f).over) }
    @Test fun `for the others, biting oneself ends the game`() { val s = BoaSim(garden, shut(BoaMode.EXPERT), 4); s.led = true; for (i in 0 until 60 * 90) { if (s.eaten < 12) s.pilot() else s.aim = s.head + 2.4f; s.step(1 / 60f); if (s.over) break }; assertTrue(s.over); val x = s.x; s.step(1f); assertEquals(x, s.x, 1e-4f) }
}
