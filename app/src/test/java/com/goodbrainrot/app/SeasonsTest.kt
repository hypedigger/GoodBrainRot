package com.goodbrainrot.app

import com.goodbrainrot.app.ui.fx.Feast
import com.goodbrainrot.app.ui.fx.Season
import com.goodbrainrot.app.ui.fx.Seasons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SeasonsTest {
    private fun d(m: Int, day: Int, y: Int = 2027) = LocalDate.of(y, m, day)

    @Test fun seasonsFollowTheMonthOnBothSidesOfTheEarth() {
        assertEquals(Season.WINTER, Seasons.seasonOf(d(12, 1), false))
        assertEquals(Season.WINTER, Seasons.seasonOf(d(2, 28), false))
        assertEquals(Season.SPRING, Seasons.seasonOf(d(3, 1), false))
        assertEquals(Season.SUMMER, Seasons.seasonOf(d(8, 31), false))
        assertEquals(Season.AUTUMN, Seasons.seasonOf(d(9, 1), false))
        assertEquals(Season.SUMMER, Seasons.seasonOf(d(12, 25), true))
        assertEquals(Season.WINTER, Seasons.seasonOf(d(7, 1), true))
        assertTrue(Seasons.southern("Australia/Sydney")); assertTrue(Seasons.southern("Indian/Reunion"))
        assertFalse(Seasons.southern("Europe/Paris")); assertFalse(Seasons.southern("Europe/Moscow"))
    }

    @Test fun easterDatesAreRight() {
        assertEquals(d(4, 5, 2026), Seasons.easter(2026)); assertEquals(d(3, 28), Seasons.easter(2027)); assertEquals(d(4, 16, 2028), Seasons.easter(2028))
        assertEquals(d(4, 12, 2026), Seasons.orthodoxEaster(2026)); assertEquals(d(5, 2), Seasons.orthodoxEaster(2027)); assertEquals(d(4, 16, 2028), Seasons.orthodoxEaster(2028))
    }

    @Test fun partiesStartAndStopOnTheirDays() {
        assertNull(Seasons.partyOf(d(12, 9))); assertEquals(Feast.LIGHTS, Seasons.partyOf(d(12, 10)))
        assertEquals(Feast.NEW_YEAR, Seasons.partyOf(d(12, 31))); assertEquals(Feast.NEW_YEAR, Seasons.partyOf(d(1, 2)))
        assertEquals(Feast.LIGHTS, Seasons.partyOf(d(1, 8))); assertNull(Seasons.partyOf(d(1, 9)))
        assertEquals(Feast.PUMPKINS, Seasons.partyOf(d(10, 31))); assertNull(Seasons.partyOf(d(11, 6)))
        assertEquals(Feast.EGGS, Seasons.partyOf(d(3, 28))); assertEquals(Feast.EGGS, Seasons.partyOf(d(5, 2)))
        assertNull(Seasons.partyOf(d(4, 10))); assertNull(Seasons.partyOf(d(7, 14)))
    }
}
