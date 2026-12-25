package com.goodbrainrot.app.ui.mascot

import com.goodbrainrot.app.QuizType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WardrobeTest {
    private fun won(learned: (QuizType) -> Int, songs: Int, total: Int) =
        CostumeRules.ALL.filter { CostumeRules.progress(it, learned, songs, total) >= it.need }.map { it.costume }

    @Test fun everyCostumeButNoneHasExactlyOneRule() =
        assertEquals(Costume.entries.toSet() - Costume.NONE - Costume.PARTY, CostumeRules.ALL.also { assertEquals(it.size, it.distinctBy { r -> r.costume }.size) }.map { it.costume }.toSet())

    @Test fun aNewChildOwnsNothing() = assertTrue(won({ 0 }, 0, 0).isEmpty())

    @Test fun learningColoursGivesTheSunglassesOnly() = assertEquals(listOf(Costume.SUNGLASSES), won({ if (it == QuizType.COLOR) 4 else 0 }, 0, 4))

    @Test fun numbersAndCountingAddUp() = assertTrue(Costume.NIGHTCAP in won({ if (it == QuizType.NUMBER) 3 else if (it == QuizType.COUNT) 2 else 0 }, 0, 5))

    @Test fun theCrownNeedsAllTheOthers() {
        assertFalse(Costume.CROWN in won({ 99 }, 1, 999))
        assertEquals(CostumeRules.ALL.size, won({ 99 }, 2, 999).size)
    }

    @Test fun boughtCostumesCountForTheCrownWhichCannotBeBought() {
        val crown = CostumeRules.ALL.first { it.costume == Costume.CROWN }; val others = CostumeRules.ALL - crown
        assertEquals(crown.need, CostumeRules.progress(crown, { 0 }, 0, 0, others.map { it.costume.name }.toSet()))
        assertEquals(1, CostumeRules.progress(crown, { 0 }, 0, 0, setOf(Costume.COOK.name)))
        assertEquals(0, crown.price); assertTrue(others.all { it.price in 50..500 })
    }

    @Test fun theProgressNeverExceedsTheGoal() { for (r in CostumeRules.ALL) assertEquals(r.need, CostumeRules.progress(r, { 99 }, 99, 999)) }

    @Test fun itIsSleepyInTheEveningAndBoredWhenLeftAlone() {
        assertTrue(MascotClock.evening(20)); assertTrue(MascotClock.evening(5)); assertFalse(MascotClock.evening(6)); assertFalse(MascotClock.evening(19))
        assertEquals(Mascot.Mood.HAPPY, MascotClock.mood(false, 0)); assertEquals(Mascot.Mood.BORED, MascotClock.mood(false, 60_000))
        assertEquals(Mascot.Mood.ASLEEP, MascotClock.mood(false, 200_000)); assertEquals(Mascot.Mood.SLEEPY, MascotClock.mood(true, 1_000))
        assertEquals(Mascot.Mood.ASLEEP, MascotClock.mood(true, 40_000))
    }
}
