package com.goodbrainrot.app.ui.mirror

import com.goodbrainrot.app.ui.mascot.MascotDraw
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class BeastTest {
    @Test fun everythingIsSculpted() {
        for (n in Beast.entries.flatMap { it.meshes } + BeastGeo.TONGUE + BeastGeo.DECOR) {
            val t0 = System.nanoTime(); val g = MascotDraw.build(n); println("$n ${g.vertices} sommets ${(System.nanoTime() - t0) / 1_000_000} ms")
            assertTrue("$n ${g.vertices}", g.vertices in 200 until 65536); for (f in g.v) assertTrue(n, f.isFinite())
        }
    }

    /** Chaque grimace montrée par l'animal est celle qu'on reconnaît, et elle seule. */
    @Test fun everyFaceIsItsOwn() {
        val p = FloatArray(FaceMood.COUNT)
        for (f in Funny.entries) { f.pose(p); if (f == Funny.SMILE || f == Funny.KISS) { p[FaceMood.BLINK_L] = 0f; p[FaceMood.BLINK_R] = 0f }; assertEquals(f.name, listOf(f), Funny.entries.filter { it.seen(p) }) }
        p.fill(0f); assertTrue(Funny.entries.none { it.seen(p) })
    }

    /** Une grimace déjà réussie compte encore : une fois à chaque fois qu'on la refait, jamais en boucle tant qu'on la tient. */
    @Test fun aFaceMadeAgainCountsAgain() {
        for (f in Funny.entries) {
            val w = FunnyWatch(); val made = ArrayList<Funny>(); val p = FloatArray(FaceMood.COUNT); val calm = FloatArray(FaceMood.COUNT)
            f.pose(p); if (f == Funny.SMILE || f == Funny.KISS) { p[FaceMood.BLINK_L] = 0f; p[FaceMood.BLINK_R] = 0f }
            for (n in 1..4) {
                repeat(120) { w.update(1f / 60f, p) { made.add(it) } }; assertEquals("$f tenue", List(n) { f }, made)
                repeat(30) { w.update(1f / 60f, if (n % 2 == 0) calm else null) { made.add(it) } }; assertEquals("$f", n, made.size)
            }
        }
    }

    @Test fun itCopiesThenLivesItsOwnLife() {
        val m = BeastMotion(4); m.enter(); val face = FloatArray(FaceMood.COUNT); face[FaceMood.OPEN] = 1f; face[FaceMood.YAW] = 0.4f; face[FaceMood.BLINK_L] = 1f
        repeat(30) { m.update(1f / 60f, face) }
        assertTrue(m.live > 0.95f && m.cur[FaceMood.OPEN] > 0.95f && m.cur[FaceMood.YAW] > 0.35f && m.cur[FaceMood.BLINK_L] > 0.95f && m.cur[FaceMood.BLINK_R] < 0.05f)
        var faces = 0; var was = false
        repeat(60 * 40) { m.update(1f / 60f, null); if (m.busy && !was) faces++; was = m.busy }
        assertTrue("$faces", faces in 4..12 && m.live < 0.01f)
    }

    @Test fun nothingEverExplodes() {
        val m = BeastMotion(9); m.enter(); val r = java.util.Random(3); val face = FloatArray(FaceMood.COUNT)
        repeat(60 * 60) { i ->
            for (k in face.indices) face[k] = r.nextFloat() * 6f - 3f
            if (i % 37 == 0) m.show(Funny.entries[i % 6]); if (i % 91 == 0) m.party(3); if (i % 53 == 0) m.poke()
            m.update(if (i % 11 == 0) 0.05f else 1f / 60f, if (i % 300 < 200) face else null)
            for (x in m.cur) assertTrue(x.isFinite() && abs(x) < 4f); for (x in m.lag) assertTrue(abs(x) < 3f)
            assertTrue(m.squash in 0.7f..1.3f && m.hop < 1.5f && abs(m.spin) < 7f && m.presence in 0f..1f)
        }
        m.leave(); repeat(60) { m.update(1f / 60f, null) }; assertTrue(m.gone); m.enter(); repeat(90) { m.update(1f / 60f, null) }; assertFalse(m.gone); assertTrue(m.presence > 0.98f)
    }
}
