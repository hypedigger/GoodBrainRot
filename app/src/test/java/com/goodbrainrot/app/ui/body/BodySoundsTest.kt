package com.goodbrainrot.app.ui.body

import com.goodbrainrot.app.audio.BodySfx
import com.goodbrainrot.app.audio.BreathVoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.sin

class BodySoundsTest {
    @Test fun `every take has its file and every file is used`() {
        assertEquals(BodySfx.FILES.keys, BodySfx.ALL.flatMap { t -> (0 until t.count).map { t.key(it) } }.toSet())
        assertEquals(BodySfx.FILES.size, BodySfx.FILES.values.toSet().size)
    }

    @Test fun `a repeated touch never plays the same take twice in a row`() {
        for (t in BodySfx.ALL) { assertTrue(t.count >= 2); val heard = HashSet<String>(); var last = ""; repeat(400) { val k = t.next(); assertNotEquals(last, k); assertTrue(k in BodySfx.FILES); heard.add(k); last = k }; assertEquals(t.count, heard.size) }
    }

    @Test fun `the apple cracks, then crunches, then is chewed`() {
        assertEquals(listOf("bite", "munch", "munch", "chew", "chew"), (1..5).map { BodySfx.teeth(it).name })
    }

    @Test fun `each heartbeat has one lub then one dub, when the heart tightens`() {
        for (rate in listOf(0.95f, 1.85f)) for (fps in listOf(15f, 60f)) {
            var t = 0f; val said = StringBuilder(); while (t < 40f) { val a = t; t += rate / fps; if (BodyTrip.struck(a, t, BodyTrip.LUB)) said.append('l'); if (BodyTrip.struck(a, t, BodyTrip.DUB)) said.append('d') }
            assertTrue(said.length >= 79); assertTrue("ld".repeat(41).startsWith(said))
        }
        assertTrue(BodyTrip.beat(BodyTrip.LUB + 0.08f) > BodyTrip.beat(BodyTrip.LUB)); assertTrue(BodyTrip.beat(BodyTrip.DUB + 0.06f) > BodyTrip.beat(BodyTrip.DUB))
        // le saut jusqu'au battement suivant ne se voit pas : le cœur est immobile à ce moment-là
        for (k in 58..100) assertEquals(0f, BodyTrip.beat(k / 100f), 1e-3f)
    }

    @Test fun `the breath is one voice that follows the lungs and leaves nothing behind`() {
        val on = HashMap<Int, Float>(); val way = HashMap<Int, Boolean>(); var next = 1; var ready = false; var starts = 0
        val b = BreathVoice({ i -> if (!ready) 0 else { starts++; way[next] = i; on[next] = 0f; next++ } }, { id, v -> assertTrue(id in on); assertTrue(v in 0f..1f); on[id] = v }, { on.remove(it) })
        for (k in 0 until 2000) { if (k == 100) ready = true; val t = k / 60f; val air = sin(t * 1.6f) * max(0f, 1f - t / 25f); b.follow(air); assertTrue(on.size <= 1); for (id in on.keys) assertEquals(air > 0f, way[id]) }
        assertTrue(on.isEmpty()); assertTrue(starts in 8..16); b.follow(0.8f); b.hush(); assertTrue(on.isEmpty())
    }
}
