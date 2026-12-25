package com.goodbrainrot.app.ui

import com.goodbrainrot.app.ui.cubes.CubeTextures
import com.goodbrainrot.app.ui.marble.MarbleTextures
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpareMemoryTest {
    private fun fill() { MarbleTextures.build(); CubeTextures.build(); assertNotNull(MarbleTextures.layers); assertTrue(CubeTextures.ready) }

    /** 20 : l'appli quitte l'écran. 5 : mémoire un peu juste. Rien de long à refaire n'est jeté. */
    @Test fun ordinaryMomentsKeepTheModels() {
        fill(); SpareMemory.trim(20); SpareMemory.trim(5)
        assertNotNull(MarbleTextures.layers); assertTrue(CubeTextures.ready)
    }

    /** 10 et 15 : mémoire basse pendant qu'on joue. 40 et plus : l'appli attend derrière, elle serait la prochaine fermée. */
    @Test fun shortageDropsThemAndTheyComeBack() {
        for (level in intArrayOf(10, 15, 40, 80)) {
            fill(); SpareMemory.trim(level)
            assertNull("level $level", MarbleTextures.layers); assertFalse("level $level", CubeTextures.ready)
        }
        fill()
    }
}
