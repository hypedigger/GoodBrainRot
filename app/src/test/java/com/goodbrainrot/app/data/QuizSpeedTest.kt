package com.goodbrainrot.app.data

import com.goodbrainrot.app.QuizType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuizSpeedTest {
    @Test fun theGoldenLightLeavesTimeToListenAndLook() {
        for (type in QuizType.entries) for (band in AgeBand.entries) for (choices in 2..15) {
            val ms = QuizSpeed.goldMs(type, choices, band, 5)
            assertTrue("$type $band $choices : $ms", ms in 2200L..11000L)
        }
        // un petit a plus de temps, une question plus chargée aussi
        assertTrue(QuizSpeed.goldMs(QuizType.IMG_ANIMAL, 6, AgeBand.AGE_3_4) > QuizSpeed.goldMs(QuizType.IMG_ANIMAL, 6, AgeBand.AGE_7_PLUS))
        assertTrue(QuizSpeed.goldMs(QuizType.FLAG, 15, AgeBand.AGE_7_PLUS) > QuizSpeed.goldMs(QuizType.FLAG, 4, AgeBand.AGE_7_PLUS))
        assertTrue(QuizSpeed.goldMs(QuizType.COUNT, 4, AgeBand.AGE_5_6, 9) > QuizSpeed.goldMs(QuizType.COUNT, 4, AgeBand.AGE_5_6, 2))
    }

    @Test fun threeFastAnswersEarnTheMedalAndSlowOnesLoseNothing() {
        var n = 0
        n = QuizSpeed.next(n, 0, true); n = QuizSpeed.next(n, 0, false); n = QuizSpeed.next(n, 0, true)
        assertEquals(2, n)
        n = QuizSpeed.next(n, 0, true)
        assertEquals(QuizSpeed.MEDAL_AT, n)
        assertEquals("a medal is never taken back", QuizSpeed.MEDAL_AT, QuizSpeed.next(n, 2, false))
        assertEquals("a mistake starts again", 0, QuizSpeed.next(2, 1, false))
    }

    @Test fun whatIsAlreadyKnownNeedsOneFastAnswerOnly() {
        assertEquals(QuizSpeed.MEDAL_AT, QuizSpeed.next(QuizSpeed.start(5), 0, true))
        assertEquals(0, QuizSpeed.start(0))
        assertTrue((0..5).all { QuizSpeed.start(it) < QuizSpeed.MEDAL_AT })
    }

    @Test fun medalsLeaveTheirPlaceToNewOnesInOrder() {
        val pool = (1..40).toList()
        assertEquals((6..40).toList(), QuizSpeed.active(pool, 10) { it <= 5 })
    }

    @Test fun aSmallFamilyNeverRunsDry() {
        val digits = (0..9).toList()
        for (won in 0..10) {
            val left = QuizSpeed.active(digits, 10) { it < won }
            assertEquals(digits, left.sorted())
        }
        val letters = ('A'..'Z').toList()
        val left = QuizSpeed.active(letters, 10) { it < 'X' }
        assertEquals(10, left.size); assertEquals(listOf('X', 'Y', 'Z'), left.take(3)); assertEquals(10, left.toSet().size)
    }

    @Test fun anAnimalIsTheSameInEveryPhotoQuizButItsCryIsNot() {
        val a = ContentCategory.ANIMAL.folder
        assertEquals(QuizSpeed.key(QuizType.IMG_ANIMAL, "animals", "lion", a), QuizSpeed.key(QuizType.IMG_MIXED, "mixed", "lion", a))
        assertEquals(QuizSpeed.key(QuizType.IMG_ANIMAL, "animals", "lion", a), QuizSpeed.key(QuizType.ANIMAL, "animal", "lion", null))
        assertFalse(QuizSpeed.key(QuizType.SOUND, "sound", "lion", null) == QuizSpeed.key(QuizType.ANIMAL, "animal", "lion", null))
        assertFalse(QuizSpeed.key(QuizType.FLAG, "flag", "a:b|c", null).any { it == ':' || it == '|' })
    }
}
