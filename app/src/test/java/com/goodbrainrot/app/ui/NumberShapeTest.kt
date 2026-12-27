package com.goodbrainrot.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Un nombre qui défile ne redemande sa taille que s'il gagne un chiffre. */
class NumberShapeTest {
    @Test fun a_running_score_keeps_its_shape() { for (n in 100..999) assertEquals("000", numberShape("$n")) }
    @Test fun a_new_digit_changes_it() = assertNotEquals(numberShape("99"), numberShape("100"))
    @Test fun words_stay_themselves() { assertEquals("Le chat", numberShape("Le chat")); assertEquals("00 / 00 m", numberShape("12 / 30 m")); assertNotEquals(numberShape("3 pommes"), numberShape("3 poires")) }
}
