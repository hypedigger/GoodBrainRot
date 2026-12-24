package com.goodbrainrot.app.ui.parrot

import com.goodbrainrot.app.audio.FunVoice
import com.goodbrainrot.app.ui.mascot.Mascot
import com.goodbrainrot.app.ui.mascot.MascotDraw
import com.goodbrainrot.app.ui.mascot.MascotMeshes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer

class ParrotPropsTest {
    @Test fun everyPropIsSculpted() {
        for (n in ParrotProps.ALL) {
            val t0 = System.nanoTime(); val g = MascotDraw.build(n)
            println("$n ${g.vertices} sommets ${(System.nanoTime() - t0) / 1_000_000} ms")
            val back = MascotMeshes.read(ByteBuffer.wrap(MascotMeshes.write(g))); assertTrue(n, back.v.contentEquals(g.v) && back.idx.contentEquals(g.idx))
            assertTrue(n, g.vertices in 200 until 65536); for (f in g.v) assertTrue(n, f.isFinite())
        }
    }

    @Test fun everyVoiceHasItsOwnLook() {
        val looks = FunVoice.entries.map { ParrotProps.look(it, ParrotProps.phones()) }
        for (l in looks) for (e in l.disguise.extras) { assertTrue(e.mesh in ParrotProps.ALL); assertEquals(32, e.palette.size) }
        assertEquals(looks.size, looks.map { l -> l.disguise.extras.map { it.mesh } to l.scale }.distinct().size)
    }

    @Test fun listeningFacesAndDisguisesKeepItInOnePiece() {
        val m = Mascot(3); m.enter()
        for (v in FunVoice.entries) for (a in ParrotBrain.FACES) {
            m.disguise = ParrotProps.look(v, ParrotProps.phones()).disguise; m.act(a)
            repeat(240) { i -> m.listen(if (i % 90 < 60) (i % 30) / 30f else -1f); m.update(1f / 60f); for (x in m.cur) assertTrue(x.isFinite() && kotlin.math.abs(x) < 12f) }
        }
        assertTrue(m.hover < 0.6f)
    }
}
