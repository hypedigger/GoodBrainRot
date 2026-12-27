package com.goodbrainrot.app.ui.pinball

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** The pinball rules, played for hours by a simple robot: nothing escapes, nothing sticks, everything can be reached. */
class PinWorldTest {
    private class Tally { var time = 0f; val n = HashMap<String, Int>(); var score = 0; var stuck = 0f; fun of(k: String) = n[k] ?: 0 }

    /** Flips when a ball comes down on a flipper; [skill] 0 never plays, 1 plays decently, 2 waits and aims. */
    private fun play(theme: PinTheme, rules: PinRules, seed: Long, skill: Int, limit: Float = 900f): Tally {
        val t = PinTable.of(theme, rules); val w = PinWorld(t, rules, seed); val r = java.util.Random(seed); val out = Tally(); val dt = 1f / 60f
        val hold = floatArrayOf(0f, 0f); val aim = floatArrayOf(0.6f, 0.6f); var idle = 0f
        while (!w.over && out.time < limit) {
            if (w.waiting && !w.pulling) { w.pulling = true; idle = r.nextFloat() }
            if (w.pulling) { idle -= dt; if (idle <= 0f) w.release() }
            for (s in 0..1) {
                val f = w.flippers[s]
                if (hold[s] > 0f) { hold[s] -= dt; if (hold[s] <= 0f) w.flip(f.side, false); continue }
                if (skill == 0) continue
                val u = cos(f.angle(0f)); val v = sin(f.angle(0f))
                if (w.balls.any { b -> val px = b.x - f.x; val py = b.y - f.y; val along = px * u + py * v; val off = -f.side * (py * u - px * v) * (if (f.side < 0) 1f else 1f)
                        !b.gone && !b.inLane && along in aim[s] * Flipper.LEN..Flipper.LEN + 0.35f && abs(off) < 0.75f && b.vy < 3f }) {
                    w.flip(f.side, true); hold[s] = 0.16f; aim[s] = if (skill == 2) 0.35f + 0.55f * r.nextFloat() else 0.2f + 0.8f * r.nextFloat()
                }
            }
            w.step(dt); out.time += dt
            for (b in w.balls) {
                assertFalse("not a number", b.x.isNaN() || b.y.isNaN() || b.vx.isNaN() || b.spin.isNaN())
                assertTrue("escaped at ${b.x}, ${b.y} (seed $seed)", b.x in -4.75f..4.75f && b.y in -1f..18.75f)
                for (s in t.bars) if (!(s.role == Role.GATE && b.inLane) && !(s.role == Role.BOWL)) {
                    val ex = s.x2 - s.x1; val ey = s.y2 - s.y1; val l = ex * ex + ey * ey; val k = if (l == 0f) 0f else (((b.x - s.x1) * ex + (b.y - s.y1) * ey) / l).coerceIn(0f, 1f)
                    val d = hypot(b.x - s.x1 - ex * k, b.y - s.y1 - ey * k); assertTrue("ball inside ${s.role} ${s.id} at ${b.x}, ${b.y}: $d", d > s.r + PinWorld.R - 0.12f)
                }
            }
            while (w.events.isNotEmpty()) { val e = w.events.removeFirst(); val k = e::class.simpleName!!; out.n[k] = out.of(k) + 1 }
        }
        out.score = w.score; return out
    }

    @Test fun `hours of play without an escape, and every feature is reached`() {
        for (theme in PinTheme.entries) for ((name, rules) in listOf("small" to PinRules.SMALL, "middle" to PinRules.MIDDLE, "big" to PinRules.BIG)) for (skill in 0..2) {
            val all = (1L..14L).map { play(theme, rules, it * 7919, skill) }
            val sum = { k: String -> all.sumOf { it.of(k) } }
            println("PIN $theme $name skill $skill: ${"%.0f".format(all.map { it.time }.average())} s a game, score ${all.map { it.score }.sorted()[7]}, knocks from being stuck ${"%.2f".format(all.sumOf { it.time.toDouble() } / 60)} min, " +
                listOf("Flip", "Launch", "Bumper", "Sling", "Target", "Open", "Swallow", "Pearl", "Lane", "Multiplier", "Behind", "Wake", "Rescue", "Saved", "Lost").joinToString { "$it ${sum(it)}" })
            if (skill > 0) { for (k in listOf("Bumper", "Sling", "Target", "Open", "Swallow", "Lane", "Behind")) assertTrue("$theme $name skill $skill never saw $k", sum(k) > 0) }
        }
    }

    @Test fun `a ball never goes through a flipper, wherever and however fast it comes`() {
        val r = java.util.Random(5)
        repeat(4000) { n ->
            val w = PinWorld(PinTable.of(PinTheme.LAGOON, PinRules.BIG), PinRules.BIG, 3); val f = w.flippers[n % 2]; val b = w.balls[0]
            val along = 0.25f + r.nextFloat() * (Flipper.LEN - 0.25f); val rest = f.angle(0f)
            b.inLane = false; b.x = f.x + along * cos(rest) + (r.nextFloat() - 0.5f) * 0.3f; b.y = f.y + along * sin(rest) + 1.3f; b.vx = (r.nextFloat() - 0.5f) * 8f; b.vy = -r.nextFloat() * PinWorld.TOP_SPEED
            val at = r.nextInt(14); var before = true
            for (k in 0 until 40) {
                if (k == at) w.flip(f.side, true)
                w.step(1f / 240f)
                // under the flipper while still along its length: it went through
                val a = f.a; val px = b.x - f.x; val py = b.y - f.y; val t = px * cos(a) + py * sin(a); val off = (py * cos(a) - px * sin(a)) * (if (f.side < 0) 1f else -1f)
                if (t in 0.1f..Flipper.LEN - 0.05f && hypot(px, py) < Flipper.LEN) { if (before) assertTrue("through the flipper (case $n, step $k): $off", off > 0f) } else before = false
            }
        }
    }

    @Test fun `the place where the ball is struck decides where it goes`() {
        val at = listOf(0.45f, 0.65f, 0.85f, 1.0f).map { k ->
            val w = PinWorld(PinTable.of(PinTheme.LAGOON, PinRules.MIDDLE), PinRules.MIDDLE, 3); val f = w.flippers[0]; val b = w.balls[0]; val a = f.angle(0f); val d = Flipper.BASE + PinWorld.R + 0.01f
            b.inLane = false; b.x = f.x + k * Flipper.LEN * cos(a) - d * sin(a); b.y = f.y + k * Flipper.LEN * sin(a) + d * cos(a); b.vx = 0f; b.vy = 0f
            // read when the flipper has finished rising: later the ball has already bounced off something else
            w.flip(-1, true); var n = 0; while (f.k < 1f && n++ < 120) w.step(1f / 600f)
            println("PIN struck at $k: direction ${"%.0f".format(Math.toDegrees(kotlin.math.atan2(b.vy, b.vx).toDouble()))} degrees, speed ${"%.1f".format(b.speed)}")
            assertTrue("too weak: ${b.speed}", b.speed > 14f); kotlin.math.atan2(b.vy, b.vx)
        }
        for (i in 1 until at.size) assertTrue("aim must change steadily: $at", abs(at[i] - at[i - 1]) > 0.04f)
    }

    @Test fun `the first seconds are forgiven, then three balls make a game`() {
        val w = PinWorld(PinTable.of(PinTheme.LAGOON, PinRules.BIG), PinRules.BIG, 9); var saved = 0; var lost = 0
        repeat(60 * 400) {
            if (w.waiting) { w.pulling = true; w.step(0.02f); w.release() }
            for (b in w.balls) if (!b.inLane && !b.gone && b.y > 1f) { b.x = w.table.center; b.y = 1f; b.vx = 0f; b.vy = -5f }   // dropped between the flippers, then left to fall
            w.step(1f / 60f); while (w.events.isNotEmpty()) when (w.events.removeFirst()) { is PinEvent.Saved -> saved++; is PinEvent.Lost -> lost++; else -> {} }
        }
        assertTrue(w.over); assertEquals(3, lost); assertEquals("each ball is given back once", 3, saved)
    }

    @Test fun `each table is its own, and nothing on it traps or blocks the ball`() {
        val all = PinTheme.entries.map { PinTable.of(it, PinRules.MIDDLE) }
        assertEquals(PinTheme.entries, all.map { it.theme }); assertEquals(3, PinTheme.entries.map { it.key }.distinct().size)
        assertEquals("the three layouts must differ", 3, all.map { t -> t.bars.filter { it.role == Role.BUMPER || it.role == Role.BOWL }.map { it.x1 to it.y1 } }.distinct().size)
        for (t in all) {
            assertEquals(t.targets.indices.toList(), t.targets.map { it.id }.sorted())
            val round = t.bars.filter { it.role == Role.BUMPER || it.role == Role.BOWL || it.role == Role.SLEEPER && it.x1 == it.x2 }
            for ((i, a) in round.withIndex()) for (b in round.drop(i + 1)) { val gap = hypot(a.x1 - b.x1, a.y1 - b.y1) - a.r - b.r; assertTrue("${t.theme}: $gap between ${a.role} and ${b.role}", gap > 2f * PinWorld.R + 0.05f || a.role == Role.BUMPER && b.role == Role.BUMPER) }
        }
    }

    /** Une petite tablette n'a que 256 Mo pour toute l'appli : sculpter une pièce ne demande jamais une grille pleine de vide. */
    @Test fun `no part of a table needs a lot of memory to be made`() {
        // (absent du SDK Android : le compteur de la machine Java, par son nom)
        val bean = Class.forName("java.lang.management.ManagementFactory").getMethod("getThreadMXBean").invoke(null); val count = Class.forName("com.sun.management.ThreadMXBean").getMethod("getThreadAllocatedBytes", Long::class.javaPrimitiveType); val me = Thread.currentThread().id
        fun used() = count.invoke(bean, me) as Long
        for (theme in PinTheme.entries) { PinArt.jobs(PinTable.of(theme, PinRules.MIDDLE)).forEachIndexed { i, job ->
            val a = used(); job(); val mb = (used() - a) / 1048576
            println("MADE $theme ${PinPart.entries[i]} $mb MB"); assertTrue("$theme ${PinPart.entries[i]} : $mb Mo", mb < 64) } }
    }
}
