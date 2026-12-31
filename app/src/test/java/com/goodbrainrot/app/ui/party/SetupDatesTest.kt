package com.goodbrainrot.app.ui.party

import com.goodbrainrot.app.data.AgeBand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.Month
import java.time.Period

/** Premier lancement : l'âge et l'anniversaire donnent toujours une date de naissance juste. */
class SetupDatesTest {
    @Test fun birthGivesTheAgeAsked() {
        for (now in listOf("2026-12-25", "2027-01-01", "2028-02-28", "2028-02-29", "2027-02-28", "2028-12-31").map(LocalDate::parse))
            for (age in 1..99) for (m in 1..12) {
                val last = Birthday.lastDay(age, m, now)
                for (d in 1..last) {
                    val b = Birthday.birthOf(age, m, d, now); assertNotNull("$now $age $d/$m", b); b!!
                    assertEquals(m, b.monthValue); assertEquals(d, b.dayOfMonth)
                    // (un 29 février se fête le 28 les autres années : ce jour-là, l'appli compte déjà l'année de plus)
                    val eve = m == 2 && d == 29 && now.monthValue == 2 && now.dayOfMonth == 28
                    if (!eve) assertEquals("$now $age $b", age, Period.between(b, now).years)
                }
                assertEquals(if (m == 2) last else Month.of(m).maxLength(), last)
            }
    }
    @Test fun impossibleDaysAreRefused() {
        val now = LocalDate.parse("2026-12-25")
        assertNull(Birthday.birthOf(5, 2, 30, now)); assertNull(Birthday.birthOf(5, 4, 31, now)); assertNull(Birthday.birthOf(5, 2, 29, now))
        assertEquals(LocalDate.parse("2024-02-29"), Birthday.birthOf(2, 2, 29, now)); assertEquals(LocalDate.parse("2021-12-25"), Birthday.birthOf(5, 12, 25, now))
        assertEquals(LocalDate.parse("2020-12-26"), Birthday.birthOf(5, 12, 26, now))
    }
    /** Adolescents et adultes : chaque âge de 13 à 99 ans se choisit une fois, et une seule. */
    @Test fun everyOlderAgeCanBeChosen() { assertEquals((13..99).toList(), (1..9).flatMap { com.goodbrainrot.app.ui.agesOf(it * 10) }) }
    @Test fun ageBands() {
        assertEquals(listOf(AgeBand.AGE_3_4, AgeBand.AGE_3_4, AgeBand.AGE_5_6, AgeBand.AGE_5_6, AgeBand.AGE_7_PLUS, AgeBand.AGE_7_PLUS), listOf(1, 4, 5, 6, 7, 40).map(AgeBand::ofYears))
    }
}
