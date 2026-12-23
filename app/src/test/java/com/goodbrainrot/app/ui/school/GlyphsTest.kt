package com.goodbrainrot.app.ui.school

import com.goodbrainrot.app.data.Alphabets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot
import kotlin.random.Random

/** Chaque lettre des cinq langues se trace, un doigt maladroit y arrive, et on ne peut ni sauter une boucle ni partir à l'envers. */
class GlyphsTest {
    private val all = listOf("en", "fr", "it", "es", "ru").flatMap { Alphabets.forLanguage(it) }.distinct().flatMap { listOf(it, it.lowercase()) } + (0..9).map { "$it" }
    private val tol = 15f      // la plus petite tolérance de l'écran

    /** Fait passer le doigt sur tous les traits, à [wobble] près. */
    private fun trace(g: Glyphs.Glyph, wobble: Float = 0f, every: Int = 2, seed: Int = 1): Tracer {
        val t = Tracer(g); val rnd = Random(seed)
        fun w() = (rnd.nextFloat() - 0.5f) * 2f * wobble
        for (s in g.strokes) {
            for (i in 0 until s.n step every) t.follow(s.x[i] + w(), s.y[i] + w(), tol)
            repeat(3) { if (t.stroke == g.strokes.indexOf(s)) t.follow(s.x.last() + w(), s.y.last() + w(), tol) }    // le doigt ralentit en arrivant
        }
        return t
    }

    @Test
    fun every_letter_of_every_language_has_strokes() {
        for (l in all) assertNotNull("pas de tracé pour $l", Glyphs.of(l))
        for (l in all) for (s in Glyphs.of(l)!!.strokes) {
            assertTrue("$l sort de la feuille", s.x.min() >= -2f && s.x.max() <= 100f && s.y.min() >= -32f && s.y.max() <= 142f)
            for (i in 1 until s.n) assertTrue(hypot(s.x[i] - s.x[i - 1], s.y[i] - s.y[i - 1]) < Glyphs.STEP * 1.6f)
        }
    }

    @Test
    fun small_letters_stay_between_their_lines() {
        for (l in all.filter { it[0].isLowerCase() }) assertTrue(l, Glyphs.of(l)!!.bottom >= 80f)
        for (l in "acemnorsuvwxz".map { "$it" }) assertTrue(l, Glyphs.of(l)!!.top >= 40f && Glyphs.of(l)!!.bottom <= 101f)
    }

    @Test
    fun a_careful_finger_finishes_every_letter() {
        for (l in all) assertTrue(l, trace(Glyphs.of(l)!!).finished)
    }

    @Test
    fun a_clumsy_finger_finishes_too() {
        for (l in all) for (seed in 1..8) assertTrue("$l $seed", trace(Glyphs.of(l)!!, wobble = 7f, every = 3, seed = seed).finished)
    }

    @Test
    fun the_wrong_way_round_lights_nothing_much() {
        // un rond commencé dans le mauvais sens : la lumière attend au départ
        val o = Glyphs.of("O")!!; val t = Tracer(o); val s = o.strokes[0]
        for (i in s.n - 1 downTo s.n / 4) t.follow(s.x[i], s.y[i], tol)
        assertFalse(t.finished)
        assertTrue(t.done < s.len * 0.3f)
    }

    @Test
    fun a_loop_cannot_be_skipped() {
        // départ et arrivée du O se touchent : rester sur place ne le termine pas
        for (l in listOf("O", "o", "0", "8", "Q")) {
            val g = Glyphs.of(l)!!; val t = Tracer(g); val s = g.strokes[0]
            repeat(300) { t.follow(s.x[0], s.y[0], 22f) }
            assertEquals(l, 0, t.stroke)
            assertTrue(l, t.done < 30f)
        }
    }

    @Test
    fun lifting_the_finger_loses_nothing() {
        val g = Glyphs.of("S")!!; val t = Tracer(g); val s = g.strokes[0]
        for (i in 0 until s.n / 2) t.follow(s.x[i], s.y[i], tol)
        val half = t.done
        assertTrue(half > s.len * 0.4f)
        t.follow(500f, 500f, tol)
        assertEquals(half, t.done, 0f)
        assertTrue(t.near(s.xAt(half) + 5f, s.yAt(half), tol))
        assertFalse(t.near(s.x[0], s.y[0], tol) && half > 60f)
        for (i in s.n / 2 until s.n) t.follow(s.x[i], s.y[i], tol)
        assertTrue(t.finished)
    }
}
