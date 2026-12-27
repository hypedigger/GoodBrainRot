package com.goodbrainrot.app.data

import com.goodbrainrot.app.QuizType
import com.goodbrainrot.app.ui.countRows
import com.goodbrainrot.app.ui.fitGrid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/** Étoiles, XP, mauvaises réponses et mises en page des quiz. */
class QuizRulesTest {

    // ---- étoiles : seules comptent les réponses trouvées du premier coup ----

    @Test
    fun stars_follow_first_try_answers() {
        fun s(first: Int, band: AgeBand = AgeBand.UNSET, choices: Int = 4) = QuizRules.stars(band, first, 10, choices)
        assertEquals(listOf(1, 1, 2, 2, 3, 3), listOf(0, 4, 5, 7, 8, 10).map { s(it) })
        assertEquals(listOf(1, 2, 2, 3), listOf(5, 6, 8, 9).map { s(it, AgeBand.AGE_7_PLUS, 8) })
        assertEquals(listOf(1, 2, 2, 3), listOf(4, 5, 6, 7).map { s(it, AgeBand.AGE_3_4) })
    }

    @Test
    fun small_children_are_never_judged_harder_than_older_ones() {
        for (n in 3..20) for (choices in 3..8) for (first in 0..n) {
            val young = QuizRules.stars(AgeBand.AGE_3_4, first, n, choices)
            val mid = QuizRules.stars(AgeBand.AGE_5_6, first, n, choices)
            val old = QuizRules.stars(AgeBand.AGE_7_PLUS, first, n, choices)
            assertTrue("$n $choices $first", young >= mid && mid >= old)
        }
    }

    @Test
    fun tapping_every_tile_is_worth_one_star() {
        // taper au hasard ne trouve du premier coup qu'une fois sur N : la moyenne reste sous le seuil de deux étoiles
        for (band in AgeBand.entries) for (choices in 2..15) for (n in 3..20) {
            val (two, three) = QuizRules.starTargets(band, n, choices)
            assertTrue("$band $choices $n", two > n.toFloat() / choices && three >= two && three <= n)
        }
        // deux réponses, dix questions : trois étoiles par pur hasard moins d'une fois sur quinze
        val rnd = Random(5)
        val lucky = (1..20_000).count { QuizRules.stars(AgeBand.AGE_3_4, (1..10).count { rnd.nextBoolean() }, 10, 2) == 3 }
        assertTrue("$lucky", lucky < 20_000 / 15)
    }

    // ---- XP ----

    @Test
    fun first_try_earns_as_before_and_mistakes_earn_little() {
        assertEquals(5, QuizRules.xp(0, 5))
        assertEquals(1, QuizRules.xp(1, 5))
        assertEquals(0, QuizRules.xp(2, 5))
        for (points in 1..10) {
            assertEquals(points, QuizRules.xp(0, points))
            assertTrue((0..6).all { QuizRules.xp(it, points) >= 0 && QuizRules.xp(it + 1, points) <= QuizRules.xp(it, points) })
        }
        assertEquals(5, QuizRules.bonusXp(3, 5))
        assertEquals(0, QuizRules.bonusXp(2, 5))
    }

    // ---- mauvaises réponses ----

    private fun pick(
        type: QuizType, target: String, near: List<String>, far: List<String> = emptyList(), count: Int = 3,
        met: Set<String> = emptySet(), band: AgeBand = AgeBand.UNSET, seed: Int = 1
    ) = QuizRules.distractors(type, target, near, far, count, met, band, Random(seed))

    @Test
    fun look_alikes_never_share_a_question() {
        val near = listOf("cat", "cow", "deer", "elk", "seal", "sea_lion", "frog", "toad", "bee", "wasp", "hornet", "rabbit", "hare", "leopard", "jaguar", "llama", "alpaca", "bird", "pigeon")
        for (target in near) for (seed in 0..40) {
            val q = pick(QuizType.IMG_ANIMAL, target, near, count = 5, seed = seed) + target
            for (a in q) for (b in q) assertFalse("$a + $b", QuizRules.areTwins(QuizType.IMG_ANIMAL, a, b))
            assertEquals(q.size, q.toSet().size)
        }
        assertTrue(QuizRules.areTwins(QuizType.FLAG, "fl_ro", "fl_td"))
        // tous les drapeaux du catalogue : jamais deux sosies, et toujours de quoi remplir la question
        val flags = Regex("\"code\"\\s*:\\s*\"(\\w+)\"").findAll(File("src/main/assets/content/flags.json").readText()).map { "fl_" + it.groupValues[1] }.toList()
        assertTrue(flags.size > 150)
        for (window in listOf(8, 20, flags.size)) for (target in flags.take(window)) for (seed in 0..5) {
            val q = pick(QuizType.FLAG, target, flags.take(window), far = flags.drop(window), count = 5, seed = seed) + target
            assertEquals(6, q.size)
            for (a in q) for (b in q) assertFalse("$a + $b", QuizRules.areTwins(QuizType.FLAG, a, b))
        }
        assertTrue(QuizRules.areTwins(QuizType.FLAG, "fl_au", "fl_nz") && QuizRules.areTwins(QuizType.IMG_ANIMAL, "seagull", "albatross"))
        assertTrue(QuizRules.areTwins(QuizType.IMG_MIXED, "boat", "ship") && QuizRules.areTwins(QuizType.IMG_MIXED, "lilac", "wisteria"))
    }

    @Test
    fun mixed_quiz_never_offers_two_pictures_with_the_same_name() {
        // « grue » / « crane » / « gru » : l'oiseau et l'engin
        assertTrue(QuizRules.areTwins(QuizType.IMG_MIXED, "crane_bird", "crane_vehicle"))
        for (seed in 1..50) {
            val got = pick(QuizType.IMG_MIXED, "crane_vehicle", listOf("crane_vehicle", "crane_bird", "cat", "bus", "tulip"), far = listOf("lion"), count = 3, seed = seed)
            assertEquals(3, got.size); assertFalse("crane_bird" in got)
        }
    }

    @Test
    fun missing_answers_come_from_further_down_the_catalogue() {
        val near = listOf("hen", "rooster", "cat", "dog")
        val got = pick(QuizType.IMG_ANIMAL, "hen", near, far = listOf("lion", "zebra"), count = 3)
        assertEquals(3, got.size)
        assertFalse("rooster" in got)
        // les sosies vrais : une réponse de moins ; ce qui se différencie (rouge / orange) complète la question
        assertEquals(1, pick(QuizType.IMG_ANIMAL, "hen", listOf("hen", "rooster", "cat"), count = 4).size)
        assertEquals(2, pick(QuizType.COLOR, "col_red", listOf("col_red", "col_orange", "col_pink"), count = 2).size)
        assertEquals(listOf("elk"), pick(QuizType.IMG_ANIMAL, "deer", listOf("deer", "elk"), count = 3))   // jamais une seule case
    }

    @Test
    fun animals_the_child_has_met_are_preferred() {
        val near = listOf("cat", "cow", "lion", "zebra", "panda", "koala", "shark", "crab", "snail", "ant")
        val met = setOf("cow", "lion", "zebra")
        val hits = (0 until 600).flatMap { pick(QuizType.IMG_ANIMAL, "cat", near, count = 3, met = met, seed = it) }.groupingBy { it }.eachCount()
        val known = met.sumOf { hits[it] ?: 0 } / 3f
        val unknown = (near - met - "cat").sumOf { hits[it] ?: 0 } / 6f
        assertTrue("$known $unknown", known > 1.7f * unknown)
        assertTrue((near - "cat").all { it in hits })   // les autres restent possibles
    }

    @Test
    fun counting_proposes_distant_numbers_to_small_children_and_close_ones_later() {
        val near = (1..10).map { "c$it" }
        fun gap(band: AgeBand) = (0 until 500).flatMap { pick(QuizType.COUNT, "c5", near, count = 2, band = band, seed = it) }.map { kotlin.math.abs(it.drop(1).toInt() - 5) }.average()
        assertTrue(gap(AgeBand.AGE_3_4) > gap(AgeBand.AGE_5_6) + 0.4)
    }

    @Test
    fun every_look_alike_exists_in_the_catalogue() {
        val keys = listOf("animals", "vehicles", "dinos", "flowers", "trees").flatMap { f ->
            Regex("\"key\"\\s*:\\s*\"(\\w+)\"").findAll(File("src/main/assets/content/$f.json").readText()).map { it.groupValues[1] }
        }.toSet()
        assertTrue(keys.size > 250)
        val src = File("src/main/java/com/goodbrainrot/app/data/QuizRules.kt").readText()
        val body = src.substring(src.indexOf("private val BIRDS"), src.indexOf("private val MIXED"))
        val named = Regex("\"([a-z_ ]+)\"").findAll(body).flatMap { it.groupValues[1].trim().split(' ') }.toSet()
        assertEquals(emptySet<String>(), named - keys)
    }

    /** Deux fichiers pour une même clé : l'appli en tirerait un au hasard (une ancienne photo pourrait ressortir). */
    @Test
    fun one_picture_per_word() {
        for (folder in listOf("animals", "vehicles", "dinos", "flowers", "trees", "babies", "jobs", "flags")) {
            val names = File("src/main/assets/$folder").list()!!.map { it.substringBeforeLast('.') }
            assertEquals(folder, emptyList<String>(), names.groupBy { it }.filter { it.value.size > 1 }.keys.toList())
        }
    }

    @Test
    fun at_least_ten_mommy_and_baby_pairs() {
        val photos = File("src/main/assets/babies").list()!!.map { it.substringBeforeLast('.') }
        assertTrue(photos.toString(), MamaPairs.KEYS.count { it in photos } >= 10)
        assertTrue(MamaPairs.KEYS.all { Animals.byKey(it) != null })
    }

    // ---- mises en page ----

    @Test
    fun counting_rows_hold_every_object() {
        for (n in 1..10) for ((w, h) in listOf(400f to 300f, 330f to 230f, 700f to 150f, 308f to 260f)) {
            val rows = countRows(n, w, h)
            assertEquals(n, rows.sum())
            assertTrue(rows.all { it in 1..6 })
            // au moins une fois et demie les 40 dp d'avant, même à dix sur un petit téléphone
            assertTrue("$n in $w x $h: $rows", minOf(w / rows.max(), h / rows.size) >= 60f)
        }
    }

    @Test
    fun answers_stay_big_enough_to_touch() {
        // petit téléphone (360 × 640 dp) : place laissée aux réponses en portrait et en paysage
        for (n in listOf(2, 3, 4, 6, 8)) {
            for ((w, h) in listOf(332f to 380f, 360f to 270f)) assertTrue("$n", fitGrid(n, w, h, 12f, 1f, 300f, 2).w >= 72f)
        }
        for ((w, h, c) in listOf(Triple(332f, 400f, 3), Triple(360f, 270f, 2))) assertTrue(fitGrid(15, w, h, 8f, 1.35f, 300f, c).w >= 60f)
        val g = fitGrid(4, 400f, 500f, 12f, 1f, 300f, 2)
        assertEquals(2, g.cols)
    }
}
