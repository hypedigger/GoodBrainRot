package com.goodbrainrot.app.ui.trail

import com.goodbrainrot.app.ui.lab.Look
import com.goodbrainrot.app.ui.lab.M4
import com.goodbrainrot.app.ui.lab.Shot
import com.goodbrainrot.app.ui.lab.sn
import com.goodbrainrot.app.ui.lab.ss
import kotlin.math.abs

/** Trois suspects en rang, leur prénom au cou ; devant eux, le mouchoir brodé et la pelote. L'enfant montre le bon. */
internal class LineupPlace(st: TrailStage) : Place(st) {
    private val plan = st.plan; private val letter = plan.joker.letter; private val misses = Misses(st); private val m = FloatArray(16); private var won = -1f; private val no = FloatArray(3) { 9f }
    private val step get() = if (st.tall) 1.46f else 1.80f
    private fun x(i: Int) = (i - 1) * step + if (st.tall) 0f else 1.15f
    override fun look(tall: Boolean) = if (tall) Look(0f, 2.0f, 0f, 9f, 2.2f, 2.35f, 34f, 3f) else Look(0f, 1.55f, 0f, 9f, 3.9f, 1.7f, 32f, 3f)
    override fun enter() { st.say(Line.HANKY) }
    override fun down(x: Float, y: Float): Boolean {
        if (won >= 0f) return false; if (st.gap(x, y, hx, hy - 0.8f, hz) < 62f) { st.name(letter); return false }
        val i = (0..2).minByOrNull { st.gap(x, y, x(it), 1.1f, 0.2f) }!!; val p = st.onWall(x, y, 0.2f); if (abs(p[0] - x(i)) > step / 2 || p[1] !in -0.1f..2.4f) return false
        st.name(plan.suspects[i].letter); if (i == plan.culprit) { won = 0f; st.cue(Noise.PEEP) } else { no[i] = 0f; misses.miss(letter); if (misses.n == 1) st.say(Line.WRONG) }
        return false
    }
    override fun next(): Gesture? = if (won < 0f) st.tap(x(plan.culprit), 1.02f, 0.62f) else null
    override fun step(dt: Float) { for (i in 0..2) no[i] += dt; if (won >= 0f) { val a = won; won += dt; if (a < 1.4f && won >= 1.4f) st.say(Line.WHY); if (won > 7.4f) st.go() } }
    private val hx get() = if (st.tall) 0f else -2.80f; private val hy get() = if (st.tall) TrailProps.LINE - 0.02f else 2.55f; private val hz get() = if (st.tall) -0.55f else 0.2f
    override fun draw(s: Shot) {
        st.lawn { x, z -> abs(x) < 2.4f && z > -0.6f && z < 0.9f }
        if (st.tall) st.put(TrailProps.wire, 0f, 0f, hz) else { val t = st.put(TrailProps.wire, hx, 0f, hz); st.stretch(t, 0.52f, 0.685f, 1f) }
        M4.set(m, hx, hy, hz, 1f, 0f, 0.05f * sn(st.time * 1.2f)); st.on(m, TrailProps.hanky, 0f, 0f, 0f); val g = if (misses.glow && won < 0f) 0.35f + 0.3f * sn(st.time * 4f) else 0f; st.sign(m, letter, 0f, -0.80f, 0.045f, 1.02f, 0x8E3340, g); if (g > 0f) s.lamp(1, hx, hy - 0.7f, hz + 1f, 1.6f, 3f * g, 2f * g, 0.9f * g)
        for (i in 0..2) { val q = plan.suspects[i]; val lit = misses.glow && i == plan.culprit && won < 0f; val out = if (i == plan.culprit && won >= 0f) ss(0f, 0.7f, won) else 0f; M4.set(m, x(i) + 0.05f * TrailStage.wobble(no[i]), 1.02f, 0.62f + 0.5f * out, if (st.tall) 1.0f else 1.2f, 0f, -0.10f, 0.03f * sn(st.time * 1.5f + i)); st.on(m, TrailProps.badge, 0f, 0f, 0f); val t = st.on(m, Relief.name(q.name), 0f, 0f, 0.045f, tint = 0x26304A, cast = 0f); if (lit) { t.glow[0] = 1f; t.glow[1] = 0.6f; t.glow[2] = 0.2f; t.glow[3] = 0.2f + 0.2f * sn(st.time * 4f) } }
        val sx = if (st.tall) 0f else hx; val sz = if (st.tall) 1.75f else 0.55f; st.put(TrailProps.stump, sx, 0f, sz, 0.95f); st.put(TrailProps.yarn, sx - 0.08f, 0.66f, sz, 1.15f, 0.4f, tint = plan.clue.rgb)
        s.lamp(0, 0f, 3.0f, 2.6f, 4f, 1.5f, 1.1f, 0.7f)
    }
}
