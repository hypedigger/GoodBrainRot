package com.goodbrainrot.app.ui.toybox

import com.goodbrainrot.app.ui.jump.JumpArt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

/** La pâte à modeler : aller vite en ne regardant que les formes voisines ne doit rien changer à la peau obtenue. */
class ToySculptTest {
    private val toys = mapOf("frog" to JumpArt.frog(), "moon" to JumpArt.moon(), "cloud" to ToyParts.cloud(3), "balloon" to ToyParts.balloon(), "eight" to ToyParts.digit(8))

    @Test fun nearby_shapes_give_the_same_skin() {
        for ((name, s) in toys) {
            val r = Nets.mesh(s, s.lo, s.hi, 0.08f, 0.2f); assertTrue("$name ${r.n}", r.n > 200)
            for (i in 0 until r.n) {
                val x = r.pos[i * 3]; val y = r.pos[i * 3 + 1]; val z = r.pos[i * 3 + 2]
                assertEquals("$name $i", s.d(x, y, z), s.d(x, y, z, r.near[i]), 0.004f)
            }
        }
    }

    @Test fun skin_is_closed_and_normals_are_unit() {
        for ((name, s) in toys) {
            val r = Nets.mesh(s, s.lo, s.hi, 0.08f); val edges = HashMap<Long, Int>()
            for (t in r.ix.indices step 3) for (k in 0..2) { val a = r.ix[t + k]; val b = r.ix[t + (k + 1) % 3]; edges.merge(a.toLong() * r.n + b, 1, Int::plus) }
            assertTrue(name, edges.keys.all { e -> val a = e / r.n; val b = e % r.n; edges.containsKey(b * r.n + a) })
            for (i in 0 until r.n) { val l = sqrt(r.nrm[i * 3] * r.nrm[i * 3] + r.nrm[i * 3 + 1] * r.nrm[i * 3 + 1] + r.nrm[i * 3 + 2] * r.nrm[i * 3 + 2]); assertTrue(name, abs(l - 1f) < 0.01f) }
        }
    }

    @Test fun a_whole_game_stays_light() {
        val t0 = System.nanoTime(); val all = JumpArt.jobs().map { it() }; val ms = (System.nanoTime() - t0) / 1_000_000; val tri = all.sumOf { it.count } / 3
        println("jump: $tri triangles, $ms ms on one thread"); assertTrue("$tri", tri < 260_000)
    }
}

/** Les maillages gardés d'une visite à l'autre : relus à l'identique, ignorés s'ils viennent d'une autre version ou sont abîmés. */
class ToyCacheTest {
    @Test fun meshes_come_back_identical_and_bad_files_are_ignored() {
        val f = java.io.File("build/tmp/toys_test.bin").also { it.parentFile?.mkdirs() }; val all = listOf(ToyMesh.sculpt(ToyParts.digit(3), 0.08f), ToyMesh.globe(0xFFFFFF, 1f, 12))
        ToyCache(f, 7L).write(all); val back = ToyCache(f, 7L).read(2)!!
        for (i in all.indices) { assertEquals(all[i].count, back[i].count); assertEquals(all[i].vb.duplicate().also { it.clear() }, back[i].vb.duplicate().also { it.clear() }); assertEquals(all[i].ib.duplicate().also { it.clear() }, back[i].ib.duplicate().also { it.clear() }) }
        assertEquals(null, ToyCache(f, 8L).read(2)); assertEquals(null, ToyCache(f, 7L).read(3))
        f.writeBytes(f.readBytes().copyOf(500)); assertEquals(null, ToyCache(f, 7L).read(2))
    }
}
