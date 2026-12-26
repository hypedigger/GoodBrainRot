package com.goodbrainrot.app.ui.dino

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

/** Les tours et les caresses : chacun va jusqu'au bout, reste sur le tapis, et personne n'y perd une patte. */
class FriendActsTest {
    private fun friend(s: Species, seed: Int): DinoMind { val m = DinoMind(DinoBody(Plan.of(s), Random(seed)), Random(seed), true); m.childX = 0f; m.childY = 2.2f; m.childZ = 4.6f; m.roam = 1.2f; m.close = 3.2f; m.lay(0f, 0f); repeat(3) { m.knock() }; repeat(60 * 8) { m.update(1f / 60f) }; while (m.poll() != null) Unit; return m }

    @Test fun every_act_is_played_to_the_end() {
        for (s in Species.entries) { assertEquals("$s", 4, s.acts.distinct().size)
            for (a in s.acts) { var long = 0f; var far = 0f; var low = 9f; var torn = 0f; val seen = LinkedHashSet<Cue>()
                for (seed in 1..5) { val m = friend(s, seed); m.play(a); assertEquals("$s $a", Mood.PLAY, m.mood); var t = 0f; val b = m.body
                    while (m.mood == Mood.PLAY && t < 40f) { m.update(1f / 60f); t += 1f / 60f; far = max(far, sqrt(b.x * b.x + b.z * b.z)); for (q in b.bones) assertTrue("$s $a", q.isFinite()); low = min(low, b.belly[1]); torn = max(torn, gap(b)); while (true) seen += m.poll() ?: break }
                    long = max(long, t); assertFalse("$s $a still held", m.game!!.locked); repeat(120) { m.update(1f / 60f) }; assertTrue("$s $a back on its feet", b.loose < 0.01f && b.hop < 0.2f && abs(wrap(b.roll3)) < 1f && abs(b.tip) < 1f); assertEquals("$s $a tidied up", null, m.acts!!.thing) }
                println("$s $a %.1f s, up to %.2f away, belly %.2f, gap %.3f, $seen".format(long, far, low, torn)); assertTrue("$s $a took $long s", long in 3f..21f); assertTrue("$s $a went $far away", far < 2.5f); assertTrue("$s $a legs torn by $torn", torn < 0.10f); assertTrue("$s $a is silent", seen.any { it != Cue.STEP && it != Cue.FACT }) } }
    }
    /** L'écart entre chaque patte et son pied. */
    private fun gap(b: DinoBody): Float { var worst = 0f; if (b.plan.rig.arms) return 0f; val p = FloatArray(3); val q = FloatArray(3)
        for (i in 0..3) { val k = b.feet[i]; if (b.plan.rig.biped && k.front) continue; val r = (if (k.front) b.plan.front else b.plan.rear)[2]; val x = if (k.left) r[0] else -r[0]
            M4.point(b.bones.copyOfRange(Bones.leg(i, 1) * 16, Bones.leg(i, 1) * 16 + 16), x, r[1], r[2], p); M4.point(b.bones.copyOfRange(Bones.leg(i, 2) * 16, Bones.leg(i, 2) * 16 + 16), x, r[1], r[2], q); worst = max(worst, sqrt((p[0] - q[0]) * (p[0] - q[0]) + (p[1] - q[1]) * (p[1] - q[1]) + (p[2] - q[2]) * (p[2] - q[2]))) }
        return worst }

    @Test fun another_button_is_followed_as_soon_as_the_paws_are_down() {
        for (s in Species.entries) for (a in s.acts) { val m = friend(s, 2); m.play(a); repeat(150) { m.update(1f / 60f) }; val n = s.acts.first { it != a }; m.play(n); var w = 0; while (m.acts!!.doing != n && w++ < 60 * 8) m.update(1f / 60f); assertTrue("$s $a then $n after $w frames", w < 60 * 8)
            m.play(a); m.call(); w = 0; while (m.mood != Mood.COME && w++ < 60 * 8) m.update(1f / 60f); assertEquals("$s $a then called", Mood.COME, m.mood) }
    }

    /** Un rayon vers son ventre, son dos, sa tête le trouve ; à côté, il ne trouve rien ; et la caresse lui plaît. */
    @Test fun the_hand_lies_on_the_skin() {
        for (s in Species.entries) { val m = friend(s, 3); m.call(); repeat(60 * 8) { m.update(1f / 60f) }; val b = m.body; val e = floatArrayOf(m.childX, m.childY, m.childZ); val out = FloatArray(9); val zones = HashSet<Zone>()
            for (i in 0..400) { val y = 0.1f + 1.4f * (i / 20) / 20f; val x = b.belly[0] - 0.6f + 1.2f * (i % 21) / 20f; val r = floatArrayOf(x - e[0], y - e[1], b.belly[2] - e[2]); val l = sqrt(r[0] * r[0] + r[1] * r[1] + r[2] * r[2]); for (k in 0..2) r[k] /= l
                val bone = b.hit(e, r, out); if (bone >= 0) { assertEquals("$s normal", 1f, sqrt(out[3] * out[3] + out[4] * out[4] + out[5] * out[5]), 0.02f); assertTrue("$s faces the child", out[3] * r[0] + out[4] * r[1] + out[5] * r[2] < 0.35f); zones += b.zone(bone, out[6], out[7], out[8]) } }
            println("$s: $zones"); assertTrue("$s: $zones", Zone.HEAD in zones && zones.size >= 2)
            val off = floatArrayOf(0.7f, 0.3f, -0.65f); assertEquals("$s far away", -1, b.hit(e, off, out))
            for (z in Zone.entries) { val f = friend(s, 4); repeat(90) { f.stroke(z, 1f, 0.02f, 0.1f); f.update(1f / 60f) }; assertEquals("$s $z", Mood.PET, f.mood); val seen = HashSet<Cue>(); repeat(200) { f.stroke(z, 1f, 0.02f, 0.1f); f.update(1f / 60f); for (q in f.body.bones) assertTrue(q.isFinite()); while (true) seen += f.poll() ?: break }; assertTrue("$s $z $seen", Cue.STROKE in seen && seen.any { it == Cue.PURR || it == Cue.HAPPY || it == Cue.GIGGLE }); repeat(60 * 5) { f.update(1f / 60f) }; assertNotEquals(Mood.PET, f.mood) }
        }
    }
    /** La glissade : il tombe pour de bon (la peau touche le tapis), rebondit un peu, puis reste posé. Mesuré sur les vrais sommets. */
    @Test fun the_banana_lands_on_the_carpet() {
        val mesh = DinoMesh.of(Species.BAN); val m = friend(Species.BAN, 1); m.play(Act.SLIP); val b = m.body; val high = ArrayList<Float>(); var t = 0f; var hit = -1f
        fun skin(): Float { var low = 9f; for (k in 0 until mesh.v.size / 12 step 3) { val i = k * 8; if (mesh.w[i].toInt() >= Bones.JAW) continue; var y = 0f; for (q in 0..2) { val g = mesh.w[i + 4 + q]; val o = mesh.w[i + q].toInt() * 16; if (g > 0f) y += g * (b.bones[o + 1] * mesh.v[k * 12] + b.bones[o + 5] * mesh.v[k * 12 + 1] + b.bones[o + 9] * mesh.v[k * 12 + 2] + b.bones[o + 13]) }; low = min(low, y) }; return low }
        while (m.mood == Mood.PLAY && t < 20f) { m.update(1f / 60f); t += 1f / 60f; if (b.tip < -70f) { val y = skin(); if (hit < 0f && y < 0.01f) hit = t; if (hit >= 0f && t - hit < 2.6f) high += y } }
        println("slip: down at %.2f s, %s".format(hit, high.filterIndexed { i, _ -> i % 4 == 0 }.joinToString(" ") { "%.3f".format(it) }))
        assertTrue("never touches", hit > 0f); val jump = high.take(18).max(); assertTrue("bounce of $jump", jump in 0.03f..0.12f); for (y in high.drop(36)) assertTrue("floats or sinks at $y", y in -0.045f..0.008f)
    }
    @Test fun new_friends_wait_for_the_go_ahead() { assertEquals(FRIENDS_NEW, Species.DRA in Species.shown); assertEquals(FRIENDS_NEW, Species.of("ban") == Species.BAN); assertEquals(6, Species.entries.indexOf(Species.DRA)) }
}
