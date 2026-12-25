package com.goodbrainrot.app.ui.trail

import com.goodbrainrot.app.ui.lab.Look
import com.goodbrainrot.app.ui.lab.M4
import com.goodbrainrot.app.ui.lab.Shot
import com.goodbrainrot.app.ui.lab.cs
import com.goodbrainrot.app.ui.lab.rnd
import com.goodbrainrot.app.ui.lab.sn
import com.goodbrainrot.app.ui.lab.ss
import kotlin.math.abs
import kotlin.math.max

/** La cloche du goûter : on tire la corde, elle fait « pof ». À la place du battant pend un papier tout blanc. */
internal class BellPlace(st: TrailStage, private val party: Boolean = false) : Place(st) {
    private var pull = 0f; private var want = 0f; private var from = 0f; private var swing = 0f; private var speed = 0f; private var rung = 0; private var since = -1f; private var fall = -1f; private val m = FloatArray(16); private var low = false; private var told = false
    override fun look(tall: Boolean) = if (tall) Look(0.0f, 2.45f, 0f, 9f, 2.42f, 2.75f, 36f, 2.2f) else Look(0.2f, 2.55f, 0f, 8f, 2.4f, 2.55f, 34f, 2.2f)
    override fun enter() { if (!party) st.say(Line.RIDDLE) }
    private val gripY get() = 1.62f - pull * 0.52f
    override fun down(x: Float, y: Float): Boolean { if (fall >= 0f || party) return false; if (st.gap(x, y, ROPE, gripY, 0.05f) < 62f || st.gap(x, y, ROPE, gripY + 0.8f, 0.05f) < 48f) { from = st.onWall(x, y, 0f)[1]; return true }; if (st.gap(x, y, 0f, 2.4f, 0.5f) < 90f) { st.cue(Noise.THUD, 0.4f); speed += 0.5f }; return false }
    override fun move(x: Float, y: Float) { want = ((from - st.onWall(x, y, 0f)[1]) / 0.52f).coerceIn(0f, 1f) }
    override fun up(tap: Boolean) { if (tap) { pull = max(pull, 0.6f); ring() }; want = 0f }
    override fun next(): Gesture? { if (party || since >= 0f) return null; val a = st.tap(ROPE, gripY, 0f); val b = st.tap(ROPE, gripY - 0.6f, 0f); return Gesture(a.x, a.y, b.x, b.y, 0.5f) }
    private fun ring() { speed += 2.6f; rung++; st.cue(Noise.THUD); if (since < 0f) since = 0f }
    override fun step(dt: Float) {
        // la fête : l'oisillon, posé sur la poignée, tire lui-même la corde
        if (party) { val w = want; want = if (age > 1.6f && (age - 1.6f) % 1.5f < 0.55f && age < 7f) 1f else 0f; if (w == 0f && want == 1f) { speed += 2.8f; st.cue(Noise.BELL); if (!told) { told = true; st.say(Line.SOLVED) } }; if (age > 8f) st.go(99) }
        pull += (want - pull) * (1f - kotlin.math.exp(-14f * dt)); if (!party && pull > 0.72f && !low) { low = true; st.cue(Noise.ROPE); ring() }; if (pull < 0.3f) low = false
        speed += (-22f * swing - 1.5f * speed) * dt; swing += speed * dt
        if (since >= 0f) { since += dt; if (since > 1.5f && fall < 0f) { fall = 0f; st.say(Line.CLUE); st.cue(Noise.PAPER) } }
        if (fall >= 0f) { fall += dt; if (fall > 4.2f) st.go() }
    }
    override fun draw(s: Shot) {
        st.land { x, z -> abs(abs(x) - 1.32f) < 0.35f && abs(z) < 0.4f || abs(x) < 0.55f && z > -1.5f }; for (k in 0..3) st.put(Garden.slab, 0.25f * sn(k * 2.1f), 0f, 3.1f - k * 1.05f, 0.95f, k * 1.7f)
        st.put(TrailProps.gallows, 0f, 0f, 0f); M4.set(m, 0f, TrailProps.PIVOT, 0f, 1f, 0f, 0f, swing * 0.34f); st.on(m, TrailProps.bell, 0f, 0f, 0f)
        // la corde part du levier et descend droit
        val tx = m[0] * 1.12f + m[12]; val ty = m[1] * 1.12f + m[13] - 0.05f; val y1 = gripY + 0.12f; val t = st.put(TrailProps.rope, tx + (ROPE - tx) * 0.5f, ty, 0f); st.stretch(t, 1f, max(0.2f, ty - y1), 1f); t.m[4] = -(ROPE - tx) * 0.5f * -1f; st.put(TrailProps.grip, ROPE, gripY, 0f, 1.15f, 0f, 0f, 0.05f * sn(st.time * 1.4f))
        if (party) { st.on(m, TrailProps.clapper, 0f, -0.50f, 0f, 0.92f, 0f, 0f, -swing * 0.9f); val hop = 0.06f * abs(sn(age * 6f)) * (1f - pull); st.put(Hides.chick, ROPE, gripY + 0.30f + hop, 0.20f, 1.05f, -0.35f + 0.2f * sn(age * 1.3f), 0f, 0.12f * sn(age * 5f))
            for (i in 0 until 90) { val t = age - 1.7f - 0.9f * rnd(i, 1); if (t < 0f) continue; val f = t * (0.42f + 0.25f * rnd(i, 2)); s.bit(Shot.GRAIN, -2.3f + 4.6f * rnd(i, 3) + 0.18f * sn(t * 2f + i), 5.4f - f * 1.7f, -0.8f + 2.2f * rnd(i, 4), 0.045f + 0.03f * rnd(i, 5), PAPERS[i % PAPERS.size], ss(0f, 0.2f, t) * ss(0.1f, 0.6f, 5.2f - f * 1.7f), t * 3f + i, 1.6f) }
        } else
        // le papier : pendu à un fil dans la cloche, puis il se décroche et vient vers nous
        if (fall < 0f) { st.on(m, TrailProps.note, 0f, -1.62f, 0f, 0.62f, 0.25f * sn(st.time * 0.9f), 0f, -swing * 0.5f) } else {
            val a = ss(0f, 1.5f, fall); val side = sn(fall * 3.2f) * (1f - ss(1.1f, 2.2f, fall)); st.put(TrailProps.note, 0.42f * side + 0.05f, 1.80f + 0.65f * ss(0.8f, 2.2f, fall) - 0.55f * sn(PIF * ss(0f, 1.4f, fall)), 0.2f + 3.1f * ss(0.5f, 2.2f, fall), 0.62f + 0.75f * a, 0.5f * side, -0.12f, 0.35f * side) }
        s.lamp(0, -0.9f, 3.0f, 1.2f, 2.6f, 2.2f, 1.45f, 0.7f); if (!party && since < 0f && st.time > 5f) { val g = 0.25f + 0.25f * cs(st.time * 4f); s.lamp(1, ROPE, gripY, 0.5f, 1.0f, 5f * g, 3.4f * g, 1.4f * g) }
    }
    private companion object { const val ROPE = 1.02f; val PAPERS = intArrayOf(0xE8B33C, 0xD9654B, 0x5F94B8, 0x7FA653, 0xF3E6CB) }
}
