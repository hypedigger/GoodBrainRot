package com.goodbrainrot.app.ui.mascot

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MascotDanceTest {
    @Test fun itSpeaksOnlyOnceTheMusicIsOver() { assertFalse(danceOver(3, 5_000)); assertFalse(danceOver(30, 500)); assertTrue(danceOver(30, 3_000)) }
}
