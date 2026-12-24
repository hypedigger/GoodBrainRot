package com.goodbrainrot.app.ui.ball

import com.goodbrainrot.app.audio.Sfx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Chaque objet a son bruit, chaque bruit a son fichier, et une longue suite reste dans l'octave du lecteur. */
class BallSoundsTest {
    @Test fun everyThingHasItsOwnNoise() = assertEquals(emptyList<String>(), BallKinds.ALL.filter { !it.deco && !BallSounds.known(it.id) }.map { it.id })
    @Test fun everyNoiseHasItsFile() = assertEquals(emptyList<String>(), BallSounds.keys().filter { !Sfx.has(it) })
    @Test fun aLongRunStaysInRange() { for (k in BallKinds.ALL.indices) for (c in 0..60) assertTrue(BallSounds.rate(BallSounds.family(k), c) in 0.5f..2f) }
    @Test fun aRunClimbs() { for (c in 1..5) assertTrue(BallSounds.step(c) > BallSounds.step(c - 1)) }
}
