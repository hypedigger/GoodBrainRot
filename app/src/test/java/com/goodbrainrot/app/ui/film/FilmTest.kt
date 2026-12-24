package com.goodbrainrot.app.ui.film

import com.goodbrainrot.app.ui.clay.Toy
import com.goodbrainrot.app.ui.clay.ToySink
import com.goodbrainrot.app.ui.film.FilmScene.Cue
import com.goodbrainrot.app.ui.mascot.Mascot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Le film d'ouverture, sans écran : sa durée, son ordre, ce qu'on y voit sur chaque forme d'écran. */
class FilmTest {
    /** [each] : le temps de modeler un jouet, quand rien n'est prêt d'avance (deux à la fois, dans l'ordre des demandes). */
    private class Sink(val missing: Set<String> = emptySet(), val body: Boolean = true, val each: Float = 0f) : ToySink {
        var open = false; var now = 0f; private val due = HashMap<String, Float>(); private val worker = floatArrayOf(0f, 0f)
        private fun built(t: Toy) = now >= due.getOrPut(t.name) { val k = if (worker[0] <= worker[1]) 0 else 1; worker[k] = maxOf(now, worker[k]) + each; worker[k] }
        override fun program(kind: Int) {}
        override fun mat(name: String, m: FloatArray) { assertTrue(name, m.none { it.isNaN() }) }
        override fun vec(name: String, x: Float, y: Float, z: Float, w: Float) { assertTrue(name, !x.isNaN() && !y.isNaN() && !z.isNaN() && !w.isNaN()) }
        override fun palette(p: FloatArray) {}
        override fun draw(mesh: String) {}
        override fun sprites(v: FloatArray, n: Int) {}
        override fun has(t: Toy) = t.name !in missing && (each == 0f || built(t))
        override fun ready(c: Mascot, fine: Boolean) = body
        override fun sharp() = true
        override fun window(left: Float, top: Float, right: Float, bottom: Float) { open = !(left <= 0f && top <= 0f && right >= 1f && bottom >= 1f) }
    }

    /** Joue tout le film ; [each] à chaque image. Renvoie sa durée et ses signaux. */
    private fun play(aspect: Float = 0.5f, sink: Sink = Sink(), strain: Int = 0, dt: Float = 1f / 60f, each: (FilmScene, Float) -> Unit = { _, _ -> }): Pair<Float, List<Cue>> {
        val s = FilmScene(Mascot(5)); val cues = ArrayList<Cue>(); s.onCue = { cues.add(it) }; s.strain = { strain }; s.shape(aspect, 1000)
        var t = 0f
        while (Cue.END !in cues && t < 60f) { sink.now = t; s.draw(sink); assertTrue("fenêtre refermée", !sink.open); s.update(dt); t += dt; if (s.started) each(s, t) }
        repeat(30) { s.update(1f / 60f); s.draw(sink) }
        assertEquals("une seule fin", 1, cues.count { it == Cue.END }); return t to cues
    }

    @Test fun passesThroughEveryWorldInAboutTwentySeconds() {
        val (t, cues) = play()
        assertTrue("$t s", t in 18f..23.5f)
        val worlds = cues.filter { it in listOf(Cue.START, Cue.ISLAND, Cue.ROAD, Cue.ARENA, Cue.BOOK, Cue.HOUSE, Cue.OUT, Cue.LAND, Cue.HELLO, Cue.END) }
        assertEquals(listOf(Cue.START, Cue.ISLAND, Cue.ROAD, Cue.ARENA, Cue.BOOK, Cue.HOUSE, Cue.OUT, Cue.LAND, Cue.HELLO, Cue.END), worlds)
    }

    @Test fun shorterOnASlowPhone() {
        val (t, cues) = play(strain = 2)
        assertTrue("$t s", t in 10f..16f)
        assertTrue(Cue.ROAD !in cues && Cue.ARENA !in cues && Cue.BOOK !in cues && Cue.ISLAND in cues && Cue.HELLO in cues)
    }

    @Test fun onlyTheStartAndTheEndWhenThePhoneCannotFollow() {
        val (t, cues) = play(dt = 0.05f, strain = 1)
        assertTrue("$t s", t < 13f); assertTrue(Cue.ISLAND !in cues && Cue.ROAD !in cues && Cue.HOUSE in cues && Cue.OUT in cues && Cue.HELLO in cues)
        // trente images par seconde suffisent pour tout voir
        assertTrue(Cue.BOOK in play(dt = 0.034f).second)
    }

    @Test fun aWorldThatIsNotReadyIsSkipped() {
        val (_, cues) = play(sink = Sink(setOf("f_castle", "f_sea")))
        assertTrue(Cue.BOOK !in cues && Cue.ISLAND !in cues && Cue.ROAD in cues && Cue.HELLO in cues)
    }

    @Test fun worldsStillBeingModelledAreWaitedFor() {
        // revu depuis l'espace parents : rien n'est prêt quand le film s'ouvre
        for (each in floatArrayOf(0.1f, 0.25f)) { val (t, cues) = play(sink = Sink(each = each))
            for (c in listOf(Cue.ISLAND, Cue.ROAD, Cue.ARENA, Cue.BOOK, Cue.HOUSE, Cue.HELLO)) assertTrue("$each $c", c in cues)
            assertTrue("$each : $t s", t < 30f) }
        // appareil très lent : le film peut perdre des mondes, jamais sa fin
        val (t, cues) = play(sink = Sink(each = 0.55f)); assertTrue(Cue.HELLO in cues); assertTrue("$t s", t < 34f)
    }

    @Test fun neverKeepsTheChildWaiting() {
        val (t, cues) = play(sink = Sink(setOf("f_rocket")))
        assertTrue("$t s", t < 10f); assertEquals(listOf(Cue.END), cues)
        assertTrue(play(sink = Sink(body = false)).first < 10f)
    }

    @Test fun theRocketStaysInThePicture() {
        for (a in floatArrayOf(0.46f, 0.5625f, 0.625f, 1.6f, 1.78f, 2.17f)) {
            var seen = 0; var all = 0; val o = FloatArray(3)
            play(a) { s, _ -> all++; s.g.project(s.pos[0], s.pos[1], s.pos[2], o); if (o[0] in 0.02f..0.98f && o[1] in 0.0f..1f) seen++ }
            assertTrue("$a : $seen / $all", seen > all * 0.86f)
        }
    }

    @Test fun atTheEndThePhoneAndTheMascotAreWhole() {
        for (a in floatArrayOf(0.46f, 0.5625f, 0.625f, 1.6f, 1.78f, 2.17f)) {
            val o = FloatArray(3); var last: FilmScene? = null; play(a) { s, _ -> last = s }; val s = last!!; val h = s.home
            for (x in intArrayOf(-1, 1)) for (y in intArrayOf(-1, 1)) { s.g.project(x * (h.w / 2f + 0.48f), y * (h.h / 2f + 0.48f), 0.2f, o); assertTrue("$a téléphone ${o[0]} ${o[1]}", o[0] in 0f..1f && o[1] in 0f..1f) }
            // le téléphone a la forme de l'écran
            assertEquals(a, h.w / h.h, 0.01f)
            s.g.project(-0.55f, h.ground, 4.6f, o); val feet = o[1]; s.g.project(-0.55f, h.ground + 2.2f * 1.22f, 4.6f, o)
            assertTrue("$a pieds $feet", feet < 0.97f); assertTrue("$a tête ${o[1]}", o[1] > 0.12f)
        }
    }

    @Test fun theTracksAreSmooth() {
        val t = Track(0f, 1f, 2f, 3f, 1f, 4f, 0f, 1f, 3f, 5f, 5f, 5f); val o = FloatArray(3); val p = FloatArray(3)
        t.at(1f, o); assertEquals(4f, o[0], 1e-4f); t.at(-1f, o); assertEquals(1f, o[0], 0f); t.at(9f, o); assertEquals(5f, o[2], 0f)
        var x = 0f; t.at(0f, p); while (x < 3f) { x += 0.01f; t.at(x, o); for (k in 0..2) { assertTrue(abs(o[k] - p[k]) < 0.12f); p[k] = o[k] } }
    }

    @Test fun theRoadIsNeverUpsideDown() {
        val q = FloatArray(6); var s = 0f
        while (s <= FilmToys.WAY_LAST) { FilmToys.frame(s, q); assertTrue("$s", q[4] > 0.75f); assertEquals(1f, q[0] * q[0] + q[1] * q[1] + q[2] * q[2], 0.02f); assertEquals(0f, q[0] * q[3] + q[1] * q[4] + q[2] * q[5], 0.02f); s += 0.05f }
    }
}
