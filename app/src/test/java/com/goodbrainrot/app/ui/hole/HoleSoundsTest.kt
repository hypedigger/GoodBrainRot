package com.goodbrainrot.app.ui.hole

import com.goodbrainrot.app.audio.Sfx
import org.junit.Assert.assertEquals
import org.junit.Test

class HoleSoundsTest {
    @Test fun everyNoiseHasItsFile() = assertEquals(emptyList<String>(), HoleSounds.keys().filter { !Sfx.has(it) })
    @Test fun thingsSoundAsHeavyAsTheyAre() {
        for (id in listOf("castle", "bus", "tree")) assertEquals(id, HoleSounds.Weight.BIG, HoleSounds.weight(id))
        for (id in listOf("sheep", "barrel", "bicycle")) assertEquals(id, HoleSounds.Weight.MID, HoleSounds.weight(id))
        for (id in listOf("strawberry", "cup", "daisy", "duckling")) assertEquals(id, HoleSounds.Weight.SMALL, HoleSounds.weight(id))
    }
}
