package com.goodbrainrot.app.ui.trail

import com.goodbrainrot.app.ui.lab.Look
import com.goodbrainrot.app.ui.lab.M4
import com.goodbrainrot.app.ui.lab.Shot
import com.goodbrainrot.app.ui.lab.sn
import com.goodbrainrot.app.ui.lab.ss
import kotlin.math.abs
import kotlin.math.min

/** Les petites portes du jardin, une lettre d'émail sur chacune. La bonne s'ouvre ; derrière les autres, quelqu'un pointe le nez. */
internal class DoorsPlace(st: TrailStage) : Place(st) {
    private val z = st.plan.puzzles.first { it is Puzzle.Doors } as Puzzle.Doors; private val n = z.signs.size; private val step = if (n > 3) 1.34f else 1.52f; private val misses = Misses(st)
    private val open = FloatArray(n); private val knock = FloatArray(n) { 9f }; private val peep = FloatArray(n) { 9f }; private var won = -1f; private val m = FloatArray(16); private val col = intArrayOf(0x4F7F86, 0xB4573C, 0x6F8A4A, 0x8A6A9A)
    private fun x(i: Int) = (i - (n - 1) / 2f) * step
    /** Couché, la feuille est sur un poteau à gauche de la maison : elle doit tenir dans l'image, elle aussi. */
    override fun look(tall: Boolean) = if (tall) Look(0f, 2.45f, 0f, 8f, n * step / 2f + 0.08f, 2.9f, 34f, 2.4f) else Look(-0.66f, 1.60f, 0f, 8f, n * step / 2f + 0.90f, 1.75f, 34f, 2.4f)
    /** Le tour de la feuille à l'écran (pour les essais). */
    fun sheet(): FloatArray { val a = st.tap(noteX - 0.36f, noteY + 0.42f, 0.42f); val b = st.tap(noteX + 0.36f, noteY - 0.45f, 0.42f); return floatArrayOf(a.x, a.y, b.x, b.y) }
    override fun enter() { st.say(Line.DOOR) }
    override fun down(x: Float, y: Float): Boolean {
        if (st.gap(x, y, noteX, noteY, 0.45f) < 40f && !(won >= 0f)) { st.name(z.key); return false }
        if (won >= 0f) return false; val i = (0 until n).minByOrNull { st.gap(x, y, x(it), 0.95f, 0.05f) }!!; val p = st.onWall(x, y, 0.05f); if (abs(p[0] - x(i)) > step / 2 || p[1] !in 0f..2.2f) return false
        st.name(z.signs[i]); knock[i] = 0f
        if (i == z.at) { won = 0f; st.cue(Noise.CREAK) } else { peep[i] = 0f; st.cue(Noise.PEEP); misses.miss(z.signs[z.at]) }
        return false
    }
    override fun next(): Gesture? = if (won < 0f) st.tap(x(z.at), 0.75f, 0.05f) else null
    override fun step(dt: Float) {
        for (i in 0 until n) { knock[i] += dt; peep[i] += dt; val o = if (i == z.at && won > 0.35f) 1f else if (peep[i] in 0.25f..2.4f) 0.88f else 0f; open[i] += (o - open[i]) * (1f - kotlin.math.exp(-(if (o > open[i]) 5.5f else 8f) * dt)) }
        if (won >= 0f) { val a = won; won += dt; if (a < 1.6f && won >= 1.6f) { st.say(Line.WOOL); st.cue(Noise.ROLL) }; if (won > 5.6f) st.go() }
    }
    override fun draw(s: Shot) {
        st.lawn { x, z -> z < 0.35f && abs(x) < n * step / 2 + 0.3f || z < -0.2f }
        if (st.tall) { st.put(TrailProps.upper, 0f, 0f, 0f); val g = st.put(TrailProps.glass, 0f, 0f, 0f, cast = 0f); g.glow[0] = 1f; g.glow[1] = 0.62f; g.glow[2] = 0.26f; g.glow[3] = 1.5f }
        for (i in 0 until n) { val cx = x(i); st.put(if (n > 3) TrailProps.bay4 else TrailProps.bay3, cx, 0f, 0f); val e = st.put(TrailProps.eave, cx, 0f, 0f); st.stretch(e, step / 1.52f, 1f, 1f); st.put(Garden.slab, cx, 0.0f, 0.62f, 0.86f, i * 1.9f)
            val kn = TrailStage.wobble(knock[i]) * (if (i == z.at) 0f else 0.03f); M4.set(m, cx - TrailProps.DOOR_W / 2, 0.02f, 0.02f, 1f, -open[i] * 1.95f + kn); st.on(m, TrailProps.door, 0f, 0f, 0f, tint = col[(i + (st.plan.seed and 3).toInt()) % 4])
            val lit = misses.glow && i == z.at && won < 0f; val g = if (lit) 0.35f + 0.30f * sn(st.time * 4f) else 0f; val bx = TrailProps.DOOR_W / 2; st.on(m, TrailProps.plaque, bx, 1.08f, 0.022f, 1.05f); st.sign(m, z.signs[i], bx, 1.08f, 0.072f, 0.60f, 0x26304A, g)
            // quelqu'un derrière la porte
            if (peep[i] < 2.6f && i != z.at) { val a = ss(0.35f, 0.85f, peep[i]) * ss(2.55f, 2.05f, peep[i]); val hop = 0.05f * abs(sn(peep[i] * 7f)); st.put(guest(i), cx + 0.12f, 0.30f + hop, -0.62f + 0.95f * a, 1.35f, 0.25f, 0f, 0.10f * sn(peep[i] * 5f)) }
            if (lit) s.lamp(1, cx, 1.3f, 0.9f, 1.5f, 3f * g, 2.1f * g, 0.9f * g) }
        // la feuille trouvée reste accrochée sous le toit : on peut toujours la regarder
        M4.set(m, noteX, noteY, 0.42f, if (st.tall) 0.92f else 1.05f, 0f, -0.10f, 0.05f * sn(st.time * 1.1f)); if (!st.tall) st.put(TrailProps.post, noteX, 0f, 0.26f); st.on(m, TrailProps.note, 0f, -0.05f, 0f); st.sign(m, z.key, 0f, -0.08f, 0.02f, 0.66f, 0x4A2A18)
        if (won >= 0.6f) { val a = ss(0.6f, 2.2f, won); val yx = x(z.at) + (0f - x(z.at)) * ss(1.2f, 2.6f, won) * 0.4f; val yz = -0.5f + 1.95f * a; val hop = 0.16f * abs(sn(PIF * 2.5f * a)) * (1f - a); st.put(TrailProps.yarn, yx, 0.24f + 0.08f * a + hop, yz, 1.1f + 0.25f * a, 0.3f, yz / 0.22f, 0f, tint = st.plan.clue.rgb); s.lamp(1, yx, 1.0f, yz + 0.8f, 2f, 1.8f * a, 1.3f * a, 0.8f * a) }
        for (i in 0 until n) if (open[i] > 0.05f) s.lamp(2, x(i), 1.0f, -0.35f, 1.3f, 2.4f * min(1f, open[i] * 2f), 1.5f * min(1f, open[i] * 2f), 0.7f * min(1f, open[i] * 2f))
        s.shAt[1] = 1f; s.lamp(0, 1.8f, 3.2f, 2.0f, 3.6f, 1.3f, 1.0f, 0.66f)
    }
    private fun guest(i: Int) = Hides.guests[(i + (st.plan.seed % 3 + 3).toInt()) % 3]
    private val noteX get() = if (st.tall) 0f else -(n * step / 2f + 0.72f)
    private val noteY get() = if (st.tall) 3.18f else 1.78f
}
