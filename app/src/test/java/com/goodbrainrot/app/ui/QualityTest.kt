package com.goodbrainrot.app.ui

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QualityTest {
    @After fun back() { Quality.choice = Quality.NORMAL }

    @Test fun normal_leaves_every_engine_alone() {
        for (t in 0..3) { assertEquals(t, Quality.tier(t)); assertTrue(Quality.allows(t)); assertEquals(t, Quality.level(t, 3)) }
        assertEquals(1_700_000f, Quality.pixels(1_700_000f), 0f)
    }

    @Test fun light_starts_low_and_may_still_go_lower() {
        Quality.choice = Quality.LIGHT
        assertEquals(listOf(0, 1, 1, 1), (0..3).map { Quality.tier(it) })
        assertTrue(Quality.allows(0)); assertFalse(Quality.allows(2))
        assertEquals(listOf(2, 2, 2, 3, 4), (0..4).map { Quality.level(it, 4) })
        assertTrue(Quality.pixels(1f) < 1f)
    }

    @Test fun fine_is_the_top_and_never_goes_down() {
        Quality.choice = Quality.FINE
        for (t in 0..3) { assertEquals(3, Quality.tier(t)); assertEquals(0, Quality.level(t, 3)) }
        assertFalse(Quality.allows(2)); assertTrue(Quality.allows(3)); assertTrue(Quality.pixels(1f) > 1f)
    }
}
