package com.goodbrainrot.app.ui.sling

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SlingRecordsTest {
    @Test
    fun a_win_is_worth_one_to_three_stars_and_never_grows_with_throws() {
        for (t in Towers.ALL) {
            val s = (1..40).map { SlingRecords.stars(it, t.blocks.size) }
            assertEquals(t.id, 3, s.first()); assertEquals(t.id, 1, s.last())
            assertTrue(t.id, s.zipWithNext().all { (a, b) -> a >= b })
        }
    }

    /** Les étoiles sont rangées en « tour:étoiles|… » : une tour dont le nom contiendrait ces signes perdrait les siennes. */
    @Test
    fun tower_names_can_be_stored() { assertTrue(Towers.ALL.all { ':' !in it.id && '|' !in it.id }); assertEquals(Towers.ALL.size, Towers.ALL.map { it.id }.toSet().size) }
}
