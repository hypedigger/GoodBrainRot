package com.goodbrainrot.app.ui.mine

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Le carnet des trouvailles : rien ne se perd, et tout finit par se trouver. */
class MineBookTest {
    @Test fun findsSurviveBeingWrittenAndRead() {
        val b = MineBook(IntArray(0), 0); b.keep(3); b.keep(MineBones.PARTS * 2 + 6); b.keepFossil(4)
        val c = MineBook.read(b.toString(), b.fossils); assertArrayEquals(b.bones, c.bones); assertEquals(b.fossils, c.fossils); assertTrue(c.has(3)); assertFalse(c.has(4)); assertTrue(c.has(MineBones.PARTS * 2 + 6))
    }
    @Test fun aDamagedOrOldBookIsStillRead() { val b = MineBook.read("127,x,", 9999); assertTrue(b.whole(0)); assertEquals(0, b.bones[1]); assertEquals(0, b.bones[3]); assertEquals(31, b.fossils); assertEquals(0, MineBook.read(null, 0).bones.sum()) }
    @Test fun everySkeletonGetsFinishedOneAfterTheOther() {
        val b = MineBook(IntArray(0), 0); val r = Random(4); var rounds = 0; var finished = 0
        while (b.done < MineBones.DINOS && rounds < 60) {
            rounds++; val l = b.hide(2, r); assertTrue(l.isNotEmpty()); assertEquals("un seul animal à la fois", 1, l.map { it / MineBones.PARTS }.toSet().size); for (w in l) { assertFalse("déjà trouvé", b.has(w)); if (b.keep(w)) finished++ }
        }
        assertEquals(MineBones.DINOS, finished); assertTrue("trop de galeries : $rounds", rounds <= 16); assertEquals(0, b.hide(2, r).size); assertFalse(b.keep(0))
    }
    @Test fun fossilsAllComeOut() { val b = MineBook(IntArray(0), 0); val r = Random(1); repeat(MineKinds.FOSSILS) { val f = b.hideFossil(r); assertEquals(1, f.size); b.keepFossil(f[0]) }; assertEquals(31, b.fossils); assertEquals(0, b.hideFossil(r).size) }
    @Test fun theSkeletonInProgressIsShown() { val all = MineBones.ALL; assertEquals(0, MineBook(IntArray(0), 0).shown); assertEquals(0, MineBook(intArrayOf(all), 0).shown); assertEquals(1, MineBook(intArrayOf(all, 1), 0).shown); assertEquals(3, MineBook(IntArray(4) { all }, 0).shown) }
    /** Les modèles : aucun trou de calcul, aucun morceau vide, des tailles raisonnables. */
    @Test fun everyModelIsSound() {
        MineKinds.build()
        for (k in MineKinds.ALL) for (m in listOf(k.near, k.far, k.mini)) {
            assertTrue(k.id, m.count > 0); assertTrue("${k.id} : ${m.verts} sommets", m.verts < 65000); for (i in 0..2) assertTrue(k.id, m.lo[i].isFinite() && m.hi[i].isFinite() && m.hi[i] - m.lo[i] < 9f)
            for (v in 0 until m.verts) for (c in 0..2) assertTrue(k.id, m.data.getFloat(v * 24 + 4 * c).isFinite())
        }
        println("modèles : " + MineKinds.ALL.joinToString(" ") { "${it.id}=${it.near.count / 3}" })
    }
}
