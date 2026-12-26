package com.goodbrainrot.app.ui.boat

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Test

/** Changer de circuit : le fil qui prépare le décor et celui qui crée la partie se croisent sans jamais se bloquer. */
class BoatLoadTest {
    @After fun back() { BoatTrack.ensure(BoatCourses.LAGOON) }

    @Test fun `preparer un circuit et creer la partie en meme temps ne bloque jamais`() {
        for (c in BoatCourses.ALL + BoatCourses.ALL) {
            BoatTrack.ensure(c); val held = java.util.concurrent.CountDownLatch(1)
            val game = Thread { held.await(); BoatPickups.ensure(); BoatItems.ensure(); BoatWorld(BoatRace(3)) }.apply { isDaemon = true }
            // comme BoatRenderer.prewarm : le tracé est tenu pendant toute la préparation ; l'autre fil, déjà passé par le tracé, en est aux ramassages
            val decor = Thread { synchronized(BoatTrack) { held.countDown(); Thread.sleep(150); BoatPickups.ensure(); BoatItems.ensure() } }.apply { isDaemon = true }
            game.start(); decor.start(); decor.join(8000); game.join(8000)
            assertFalse("${c.id} : le décor attend la partie, qui attend le décor", decor.isAlive || game.isAlive)
        }
    }
}
