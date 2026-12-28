package com.goodbrainrot.app.ui.dragon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

/** L'elfe des runes, seul cavalier livré : un fichier lisible, des bras à la bonne longueur, une cape qui ne s'étire ni ne s'envole, du départ jusqu'à la fête. */
class WingRiderTest {
    private val home = listOf("src/main/assets/dragon", "app/src/main/assets/dragon").map { java.io.File(it) }.first { it.isDirectory }
    private fun beast(name: String) = Beast(java.nio.ByteBuffer.wrap(java.io.File(home, name).readBytes()))

    @Test fun the_bones_and_the_sheet_fit_in_the_shader() { assertTrue("${K.ALL}", K.ALL <= 183); assertEquals(3, Riders.COATS.size); assertEquals(3, Rider.CUTS.size); assertEquals(K.COUNT, beast("rider${Riders.CHOICE}.bin").bones) }
    @Test fun only_the_shipped_rider_is_in_the_app() { val l = home.list()!!.filter { it.startsWith("rider") }; assertEquals(listOf("rider${Riders.CHOICE}.bin"), l); assertTrue(java.io.File(home, "engrave.jpg").exists()) }
    @Test fun the_dragon_flies_alone_in_its_file() { val b = beast("dragon.bin"); assertEquals(B.COUNT, b.bones); assertEquals(b.count, b.parts.last()); b.data.position(0)
        for (v in 0 until b.verts) for (k in 0..3) if (b.data.get(v * Beast.STRIDE + 20 + k).toInt() != 0) assertTrue("os ${b.data.get(v * Beast.STRIDE + 16 + k)}", b.data.get(v * Beast.STRIDE + 16 + k) < 54) }

    @Test fun cape_and_arms_hold_during_a_whole_flight() {
        val before = WingArt.files; WingArt.files = object : WingFiles { override fun rgb(name: String) = raw(name); override fun raw(name: String): java.nio.ByteBuffer = java.nio.ByteBuffer.wrap(java.io.File(home, name).readBytes()) }
        try {
            val ready = WingStage::class.java.getDeclaredField("ready").apply { isAccessible = true }; val dragon = beast("dragon.bin"); val l = WingSimTest.land(0)
            val kind = Riders.CHOICE; for (dt in floatArrayOf(1 / 60f, 1 / 24f)) {
                val st = WingStage(); st.aspect = 0.46f; st.beast = dragon; st.covered = true; val s = WingSim(l.plan, l, 1, false, 137); ready.set(st, s); val r = Rider(beast("rider$kind.bin"), kind); val row = r.cut.long / (K.NV - 1); var t = 0f; var done = false; var worst = 0f; var hand = 0f; val j = r.m.joint
                fun len(a: Int) = sqrt((j[a * 3] - j[a * 3 + 3]).let { it * it } + (j[a * 3 + 1] - j[a * 3 + 4]).let { it * it } + (j[a * 3 + 2] - j[a * 3 + 5]).let { it * it })
                while (!done && t < 260f) {
                    if (s.state == WingSim.State.WAIT) s.tap(); s.holding = t % 3f < 1.6f; if (s.state == WingSim.State.FLY) s.drag(0.05f * kotlin.math.sin(t * 1.9f)); st.update(dt); t += dt
                    while (true) { val e = s.poll() ?: break; if (e.type == WingEvent.RING) st.dragon?.cheer(); if (e.type == WingEvent.DONE) done = true }
                    val d = st.dragon ?: continue; r.step(d, s.speed, dt); for (v in r.out) assertTrue("cavalier $kind à $t s", v.isFinite())
                    for (v in 1 until K.NV) for (u in 0 until K.NU) { val a = (K.SHEET + (v + 1) * (K.NU + 2) + u + 1) * 4; val b = a - (K.NU + 2) * 4; val x = r.out[a] - r.out[b]; val y = r.out[a + 1] - r.out[b + 1]; val z = r.out[a + 2] - r.out[b + 2]; if (v > 1) worst = maxOf(worst, sqrt(x * x + y * y + z * z) / row); assertTrue("cape $kind sous la selle : ${r.out[a + 1]}", r.out[a + 1] > 0.3f) }
                    // le coude et le poignet restent attachés
                    val o = r.bones.out; for (k in 0..1) { val a = K.ARM + k * K.LEFT; for (q in 0..1) { val c = (a + q + 1) * 3; fun at(i: Int, row: Int) = o[i * 12 + row * 4] * j[c] + o[i * 12 + row * 4 + 1] * j[c + 1] + o[i * 12 + row * 4 + 2] * j[c + 2] + o[i * 12 + row * 4 + 3]
                        for (w in 0..2) hand = maxOf(hand, abs(at(a + q, w) - at(a + q + 1, w))) } }
                    assertTrue(len(K.ARM) in 0.2f..0.6f)
                }
                // une image arrêtée, puis un nouveau départ ailleurs : la cape reste dans le dos
                fun back(w: String) { for (v in 2 until K.NV) for (u in 0 until K.NU) { val a = (K.SHEET + (v + 1) * (K.NU + 2) + u + 1) * 4; val b = (K.SHEET + 2 * (K.NU + 2) + u + 1) * 4; assertTrue("$w : cape devant ${r.out[a + 2] - r.out[b + 2]}", r.out[a + 2] > r.out[b + 2] - 0.03f); assertTrue("$w : cape trop haute ${r.out[a + 1]}", r.out[a + 1] < 1.95f) } }
                val s2 = WingSim(l.plan, l, 1, false, 99); ready.set(st, s2); repeat(150) { st.update(dt); r.step(st.dragon!!, s2.speed, dt); back("départ $it") }; repeat(40) { r.step(st.dragon!!, s2.speed, dt); back("pause $it") }; repeat(90) { st.update(dt); r.step(st.dragon!!, s2.speed, dt); back("reprise $it") }
                println("cavalier $kind à ${(1 / dt).toInt()} images : étirement $worst, jointures $hand, vol $t s"); assertTrue(done); assertTrue("étirement $worst", worst < 1.25f); assertTrue("jointures $hand", hand < 0.004f)
            }
        } finally { WingArt.files = before }
    }
}
