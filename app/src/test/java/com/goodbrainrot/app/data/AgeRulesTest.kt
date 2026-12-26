package com.goodbrainrot.app.data

import com.goodbrainrot.app.QuizType
import com.goodbrainrot.app.ui.Routes
import com.goodbrainrot.app.ui.TOP_HUBS
import com.goodbrainrot.app.ui.hubChildren
import com.goodbrainrot.app.ui.trail.TRAIL_OPEN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Règles d'âge : un profil d'avant ne change en rien, et chaque tranche a les valeurs prévues. */
class AgeRulesTest {
    private val images = listOf(QuizType.IMG_ANIMAL, QuizType.IMG_VEHICLE, QuizType.IMG_DINO, QuizType.IMG_FLOWER, QuizType.IMG_TREE, QuizType.IMG_MIXED)
    private val everyRoute = TOP_HUBS.flatMap { hubChildren(it.route) }.map { it.route }

    // ---- profils existants ----

    @Test
    fun existing_profile_without_saved_age_is_unset() {
        assertEquals(AgeBand.UNSET, AgeBand.of(null))
        assertEquals(AgeBand.UNSET, AgeBand.of(""))
        assertEquals(AgeBand.UNSET, AgeBand.of("12-15"))          // code d'une version future ou abîmé
        assertEquals(emptySet<String>(), AgeRules.decodeAllowed(null))
        // les champs d'avant suffisent : pas d'âge, et l'ancienne colonne « mois » n'en donne pas un
        val old = ChildProfile("id", "Léo", "🦊", ageMonths = 40, xp = 730)
        assertEquals(AgeBand.UNSET, old.age)
        assertFalse(old.ageAsked)
        assertTrue((everyRoute + AgeRules.HARD_SONGS).all { old.shows(it) })
    }

    @Test
    fun unset_age_keeps_the_original_quiz_formulas() {
        for (level in 1..40) for (type in QuizType.entries) {
            // formule d'origine : palier 1 jusqu'au niveau 2, palier 2 jusqu'au niveau 5, puis 3
            val tier = when { level <= 2 -> 0; level <= 5 -> 1; else -> 2 }
            val expected = (if (type == QuizType.FLAG) listOf(4, 9, 15) else listOf(4, 6, 8))[tier]
            assertEquals(expected, AgeRules.answers(AgeBand.UNSET, type, level))
        }
        for (learned in listOf(0, 1, 7, 60, 200)) for (type in QuizType.entries) for (pool in listOf(8, 16, 50, 229)) {
            val expected = when (type) {
                in images -> (8 + 2 * learned).coerceIn(4, pool)
                QuizType.FLAG -> (16 + 2 * learned).coerceIn(4, pool)
                else -> pool
            }
            assertEquals("$type $learned $pool", expected, AgeRules.poolSize(AgeBand.UNSET, type, learned, 4, pool))
        }
    }

    @Test
    fun unset_age_keeps_the_original_game_defaults() {
        val r = AgeRules.of(AgeBand.UNSET)
        assertEquals(1, r.vroumDifficulty)
        assertEquals(30, r.arcadeSeconds)
        assertTrue(r.hidden.isEmpty())
        assertEquals(3, AgeRules.maxSongLevel(AgeBand.UNSET, emptySet()))
    }

    // ---- tranches ----

    @Test
    fun saved_codes_read_back() {
        assertEquals(listOf("3-4", "5-6", "7+"), AgeBand.CHOICES.map { it.code })
        for (b in AgeBand.entries) assertEquals(b, AgeBand.of(b.code))
        val allowed = setOf(Routes.SHMUP, AgeRules.HARD_SONGS)
        assertEquals(allowed, AgeRules.decodeAllowed(AgeRules.encodeAllowed(allowed)))
        assertEquals(emptySet<String>(), AgeRules.decodeAllowed(AgeRules.encodeAllowed(emptySet())))
    }

    @Test
    fun first_answers_by_age() {
        fun start(b: AgeBand) = AgeRules.answers(b, QuizType.IMG_ANIMAL, 1)
        assertEquals(2, start(AgeBand.AGE_3_4))
        assertEquals(3, AgeRules.answers(AgeBand.AGE_3_4, QuizType.IMG_ANIMAL, 3))
        assertEquals(4, start(AgeBand.AGE_5_6))
        assertEquals(6, start(AgeBand.AGE_7_PLUS))
    }

    @Test
    fun answers_only_grow_with_level_and_with_age() {
        for (type in QuizType.entries) for (level in 1..40) {
            for (b in AgeBand.entries) assertTrue(AgeRules.answers(b, type, level) <= AgeRules.answers(b, type, level + 1))
            val byAge = AgeBand.CHOICES.map { AgeRules.answers(it, type, level) }
            assertEquals(byAge.sorted(), byAge)
        }
    }

    @Test
    fun youngest_count_to_five_then_go_further_as_they_learn() {
        fun count(b: AgeBand, learned: Int) = AgeRules.poolSize(b, QuizType.COUNT, learned, AgeRules.answers(b, QuizType.COUNT, 1), 10)
        assertEquals(5, count(AgeBand.AGE_3_4, 0))
        assertEquals(7, count(AgeBand.AGE_3_4, 2))
        assertEquals(10, count(AgeBand.AGE_3_4, 10))
        assertEquals(10, count(AgeBand.AGE_5_6, 0))
        assertEquals(10, count(AgeBand.AGE_7_PLUS, 0))
    }

    @Test
    fun pool_always_holds_the_wanted_answers() {
        // un parent a fixé 8 réponses à la main : la série réduite des 3-4 ans s'élargit pour les fournir
        assertEquals(8, AgeRules.poolSize(AgeBand.AGE_3_4, QuizType.COUNT, 0, 8, 10))
        for (b in AgeBand.entries) for (t in QuizType.entries) for (pool in 2..60) for (choices in 2..15)
            assertTrue(AgeRules.poolSize(b, t, 0, choices, pool) in minOf(choices, pool)..pool)
    }

    @Test
    fun hidden_activities_by_age_and_parent_override() {
        assertEquals(setOfNotNull(Routes.SHMUP, Routes.QUIZ_FLAG, Routes.HUB_LETTERS, Routes.HUB_MATHS, Routes.TRAIL.takeIf { TRAIL_OPEN }), everyRoute.filter { !AgeRules.isShown(AgeBand.AGE_3_4, emptySet(), it) }.toSet())
        assertEquals(setOf(Routes.SHMUP, Routes.HUB_MATHS), everyRoute.filter { !AgeRules.isShown(AgeBand.AGE_5_6, emptySet(), it) }.toSet())
        assertTrue(everyRoute.all { AgeRules.isShown(AgeBand.AGE_7_PLUS, emptySet(), it) })
        assertTrue(AgeRules.isShown(AgeBand.AGE_3_4, setOf(Routes.SHMUP), Routes.SHMUP))
        assertFalse(AgeRules.isShown(AgeBand.AGE_3_4, setOf(Routes.SHMUP), Routes.QUIZ_FLAG))
        assertEquals(1, AgeRules.maxSongLevel(AgeBand.AGE_3_4, emptySet()))
        assertEquals(3, AgeRules.maxSongLevel(AgeBand.AGE_3_4, setOf(AgeRules.HARD_SONGS)))
    }

    @Test
    fun hidden_ids_exist_and_no_hub_becomes_empty() {
        for (b in AgeBand.entries) {
            assertTrue(AgeRules.of(b).hidden.all { it == AgeRules.HARD_SONGS || it in everyRoute })
            for (hub in TOP_HUBS) assertTrue(hubChildren(hub.route).any { AgeRules.isShown(b, emptySet(), it.route) })
        }
    }

    @Test
    fun game_defaults_by_age() {
        assertEquals(listOf(0, 0, 1), AgeBand.CHOICES.map { AgeRules.of(it).vroumDifficulty })
        assertEquals(listOf(60, 30, 30), AgeBand.CHOICES.map { AgeRules.of(it).arcadeSeconds })
        assertEquals(listOf(0, 1, 2), AgeBand.CHOICES.map { AgeRules.of(it).broom })
    }
}
