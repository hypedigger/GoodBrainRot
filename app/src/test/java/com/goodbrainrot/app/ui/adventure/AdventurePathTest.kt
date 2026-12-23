package com.goodbrainrot.app.ui.adventure

import com.goodbrainrot.app.QuizType
import com.goodbrainrot.app.data.AgeBand
import com.goodbrainrot.app.data.AgeRules
import com.goodbrainrot.app.ui.Routes
import com.goodbrainrot.app.ui.categoryKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le chemin de l'aventure : adapté à l'âge, il part de ce que l'enfant sait et n'avance jamais à reculons. */
class AdventurePathTest {
    private val plenty: (QuizType) -> Int = { 200 }
    private fun path(a: AgeBand, pool: (QuizType) -> Int = plenty) = AdventurePath.of(a, emptySet(), pool)
    private val nothing = Known(emptyMap(), emptySet())

    @Test
    fun every_age_has_five_worlds_without_twice_the_same_step() {
        for (a in AgeBand.entries) {
            val p = path(a); val ids = p.flatMap { it.steps }.map { it.id }
            assertEquals("$a", World.entries.toList(), p.map { it.world })
            assertEquals("$a", ids.size, ids.toSet().size)
            assertTrue("$a", p.all { it.steps.size in 3..5 })
        }
    }

    @Test
    fun nothing_hidden_at_this_age_is_on_the_path() {
        for (a in AgeBand.entries) for (s in path(a).flatMap { it.steps }) assertTrue("$a ${s.id}", AgeRules.isShown(a, emptySet(), s.route))
        assertFalse(path(AgeBand.AGE_3_4).flatMap { it.steps }.any { it.route == Routes.QUIZ_FLAG })
    }

    /** Une même matière demande toujours plus en avançant : aucune étape n'est déjà faite par une précédente. */
    @Test
    fun a_subject_only_grows() {
        for (a in AgeBand.entries) for ((t, s) in path(a).flatMap { it.steps }.filter { it.type != null }.groupBy { it.type }) {
            val n = s.map { it.need }; assertEquals("$a $t", n.sorted().distinct(), n)
        }
    }

    @Test
    fun a_step_never_asks_for_more_than_there_is() {
        val p = path(AgeBand.AGE_7_PLUS) { if (it == QuizType.SOUND) 0 else 5 }
        assertTrue(p.flatMap { it.steps }.all { it.type == null || it.need <= 5 })
        assertFalse(p.flatMap { it.steps }.any { it.type == QuizType.SOUND })
        val ids = p.flatMap { it.steps }.map { it.id }; assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun the_path_starts_where_the_child_is() {
        val p = path(AgeBand.AGE_5_6)
        assertEquals(0, AdventurePath.progress(p, nothing).at)
        val k = Known(mapOf(categoryKey(QuizType.IMG_ANIMAL) to 9, categoryKey(QuizType.LETTER) to 6, categoryKey(QuizType.IMG_DINO) to 5), emptySet())
        val g = AdventurePath.progress(p, k)
        assertEquals(2, g.at)                       // animaux et premières lettres sus : il est devant « compter »
        val dinos = p.flatMap { it.steps }.indexOfFirst { it.type == QuizType.IMG_DINO }
        assertTrue(dinos > 2 && g.open[dinos])      // déjà sus plus loin : il les traversera
    }

    /** Apprendre une chose de plus, n'importe où dans l'appli, ne fait jamais reculer. */
    @Test
    fun learning_never_moves_the_child_back() {
        val r = java.util.Random(3)
        for (a in AgeBand.entries) {
            val p = path(a); val all = p.flatMap { it.steps }
            val learned = HashMap<String, Int>(); val songs = HashSet<String>(); var at = 0
            repeat(900) {
                val s = all[r.nextInt(all.size)]
                if (s.type != null) learned.merge(categoryKey(s.type), 1, Int::plus) else songs.add(s.song!!)
                val now = AdventurePath.progress(p, Known(learned, songs)).at
                assertTrue(now >= at); at = now
            }
            assertEquals("$a", all.size, at)
            assertTrue(p.indices.all { AdventurePath.crossed(p, it, at) })
        }
    }
}
