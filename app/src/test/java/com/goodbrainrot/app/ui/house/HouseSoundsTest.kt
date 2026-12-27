package com.goodbrainrot.app.ui.house

import com.goodbrainrot.app.audio.Sfx
import org.junit.Assert.assertTrue
import org.junit.Test

class HouseSoundsTest {
    /** Ces sons sont empruntés à d'autres jeux : si l'un changeait de nom, la maison deviendrait muette sans rien dire. */
    @Test fun everyGestureHasItsSound() { for (k in listOf(HouseSounds.AIR, *HouseSounds.WOOD)) assertTrue(k, Sfx.has(k)) }
}
