package com.goodbrainrot.app.ui.house

import com.goodbrainrot.app.audio.Sfx
import org.junit.Assert.assertTrue
import org.junit.Test

class HouseSoundsTest {
    /** Ces sons sont empruntés à d'autres jeux : si l'un changeait de nom, la maison deviendrait muette sans rien dire. */
    @Test fun everyGestureHasItsSound() { for (k in listOf(HouseSounds.AIR, *HouseSounds.WOOD) + HouseSounds.OBJECTS.values.flatten().map { it.key }) assertTrue(k, Sfx.has(k)) }
    /** Les coups d'un même objet se suivent dans l'ordre, et un son coupé a le temps de s'éteindre. */
    @Test fun hitsComeInOrder() { for ((p, l) in HouseSounds.OBJECTS) { assertTrue(p.name, l.zipWithNext().all { (a, b) -> a.at < b.at }); assertTrue(p.name, l.all { it.cut == 0L || it.cut > 1000L }) } }
}
