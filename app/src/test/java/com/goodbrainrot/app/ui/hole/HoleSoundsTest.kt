package com.goodbrainrot.app.ui.hole

import com.goodbrainrot.app.ui.ball.BallSounds
import org.junit.Assert.assertEquals
import org.junit.Test

class HoleSoundsTest {
    /** Une chose sans matière connue sonnerait comme une perle : chacune a la sienne. */
    @Test fun everyThingHasItsOwnMaterial() = assertEquals(emptyList<String>(), HoleKinds.ALL.map { it.id }.filterNot { BallSounds.known(it) })
}
