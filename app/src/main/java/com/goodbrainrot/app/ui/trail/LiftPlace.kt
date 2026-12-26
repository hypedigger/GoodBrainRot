package com.goodbrainrot.app.ui.trail

import com.goodbrainrot.app.ui.lab.Look
import com.goodbrainrot.app.ui.lab.M4
import com.goodbrainrot.app.ui.lab.Shot
import com.goodbrainrot.app.ui.lab.sn
import com.goodbrainrot.app.ui.lab.ss
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** L'ascenseur du chêne, le seau du puits, le monte-colis de la poste : on appuie sur le numéro, la cabine y va, et la trappe s'ouvre. */
internal class LiftPlace(st: TrailStage, i: Int) : Mech<Puzzle.Lift>(st, i) {
    private val f = z.floors; private val tall get() = st.tall; private val skin = when (case.decor) { Decor.WELL -> 1; Decor.STREET -> 2; else -> 0 }; private val down = skin == 1
    private val misses = Misses(st); private var goal = 0f; private var pos = 0f; private var ask = 0; private var here = 0f; private val press = FloatArray(f + 1) { 9f }; private var who = 0; private var named = false; private var wait = 0f
    private val lx get() = if (tall) (if (f > 5) -1.24f else -0.92f) else -1.95f; private val gap get() = Gear.gap(f, tall); private val base get() = if (tall) 0.62f else 0.44f
    private fun fy(k: Float) = if (down) base + gap * (f + 1 - k) else base + gap * k
    private val cols get() = if (tall) (if (f > 5) 2 else 1) else (if (f > 5) 5 else 3); private val rows get() = (f + cols - 1) / cols
    private val kw get() = if (tall) (if (f > 5) 0.90f else 0f) else 1.0f; private val kh get() = if (tall) (if (f > 5) 0.92f else 0.93f) else 1.06f
    private val px get() = if (tall) (if (f > 5) 1.10f else 0.98f) else lx + (if (f > 5) 3.72f else 3.0f); private val py get() = if (tall) (if (f > 5) 2.45f else 2.36f) else 1.40f
    private fun bx(k: Int): Float { val c = (k - 1) % cols; val row = (k - 1) / cols; val inRow = min(cols, f - row * cols); return px + (c - (inRow - 1) / 2f) * kw }
    private fun by(k: Int) = py + ((rows - 1) / 2f - (k - 1) / cols) * kh
    override fun look(tall: Boolean) = if (tall) Look(0.02f, 2.55f, 0f, 5f, if (f > 5) 2.12f else 1.98f, 2.85f, 34f, 2.6f) else run { val l = if (z.written) noteX - 0.72f else lx - 1.35f; val e = px + (cols - 1) / 2f * kw + 0.72f; Look((l + e) / 2, 1.68f, 0f, 5f, (e - l) / 2, 1.78f, 32f, 2.6f) }
    override fun enter() { st.say(if (z.written) Line.LIFT else Line.FLOOR); wait = if (z.written) 0f else 3.3f }
    override fun repeat() { if (!z.written) wait = 3.3f }
    override fun down(x: Float, y: Float): Boolean {
        if (opened) return false; if (z.written && st.gap(x, y, noteX, noteY, 0.4f) < 44f) { st.name("${z.to}"); return false }; val k = (1..f).minByOrNull { st.gap(x, y, bx(it), by(it), 0.3f) }!!; if (st.gap(x, y, bx(k), by(k), 0.3f) > 60f) return false
        press[k] = 0f; wait = 0f; st.name("$k"); st.cue(Noise.CLICK); if (ask == 0) { ask = k; goal = k.toFloat(); here = 0f; st.cue(Noise.WINCH) }; return false
    }
    override fun next(): Gesture? = if (opened || ask != 0) null else st.tap(bx(z.to), by(z.to), 0.3f)
    override fun step(dt: Float) {
        if (wait > 0f) { wait -= dt; if (wait <= 0f) st.name("${z.to}") }; for (k in 1..f) press[k] += dt; val v = 3.4f * dt; pos += (goal - pos).coerceIn(-v, v)
        if (ask != 0 && abs(goal - pos) < 0.01f) { val a = here; here += dt; if (a < 0.15f && here >= 0.15f) { if (ask == z.to) { win(); st.cue(Noise.BELL) } else { who++; st.cue(Noise.PEEP); misses.miss("${z.to}") } }; if (!opened && here > 2.3f) ask = 0 }
        after(dt)
    }
    private val noteX get() = if (tall) px else lx - 1.95f; private val noteY get() = if (tall) (if (f > 5) 5.28f else 5.08f) else 2.10f
    override fun draw(s: Shot) {
        st.land { x, z -> abs(x - lx) < 1.2f && abs(z) < 1f || abs(x - px) < 1.6f && z > -0.6f && z < 0.8f }
        val top = base + gap * (f + 1); st.put(Gear.shaft(skin, f, tall), lx, 0f, 0f); val cy = fy(pos)
        // les trappes, une par étage ; celle où la cabine s'arrête s'ouvre
        for (k in 1..f) { val o = if (k == ask && abs(goal - pos) < 0.01f) (if (opened) TrailStage.back(ss(0.1f, 0.7f, here)) else TrailStage.back(ss(0.1f, 0.5f, here)) * ss(2.3f, 1.9f, here)) else 0f; val hk = min(gap / 0.56f, 1.15f); val y = fy(k.toFloat()); val lit = misses.glow && k == z.to && !opened; st.put(Gear.niche, lx + SIDE, y, 0.20f, hk); st.put(Gear.trap, lx + SIDE + 0.21f * hk, y, 0.28f, hk, 2.1f * o); if (o > 0.02f && k != z.to) st.put(Hides.guests[(who + k) % 3], lx + SIDE, y - 0.02f, 0.22f + 0.25f * o, 0.62f * hk * o.coerceAtLeast(0.01f), 0.2f, 0f, 0.1f * sn(st.time * 5f)); if (lit) s.lamp(1, lx + SIDE, y, 0.9f, 0.7f, 2f, 1.4f, 0.6f) }
        val rope = st.put(TrailProps.rope, lx, top + 0.25f, 0.24f); st.stretch(rope, 1f, max(0.05f, top + 0.25f - cy - 0.2f), 1f); st.put(Gear.cabin(skin), lx, cy, 0.24f, min(gap / 0.56f, 1.25f).coerceAtLeast(0.72f), 0f, 0f, 0.05f * sn(st.time * 2f) * (if (abs(goal - pos) > 0.01f) 1f else 0.3f))
        // le clavier : un bouton d'émail par étage
        st.put(Gear.keys(cols, rows, kw, kh), px, py, 0f)
        for (k in 1..f) { val d = 0.07f * TrailStage.pulse(press[k], 0.3f); val lit = misses.glow && k == z.to && !opened; val g = if (lit) beat() else 0f; val on = k == ask; val t = st.put(TrailProps.plaque, bx(k), by(k), 0.13f - d, 0.92f); if (on) { t.glow[0] = 1f; t.glow[1] = 0.7f; t.glow[2] = 0.3f; t.glow[3] = 0.16f }; M4.set(m, bx(k), by(k), 0.19f - d); st.sign(m, "$k", 0f, 0f, 0f, 0.52f, 0x26304A, g); if (lit) s.lamp(1, bx(k), by(k) + 0.3f, 1.0f, 1.1f, 3f * g, 2f * g, 0.9f * g) }
        if (z.written) { M4.set(m, noteX, noteY, 0.30f, 0.84f, 0f, -0.05f, 0.05f * sn(st.time * 1.1f)); if (!tall) st.put(TrailProps.post, noteX, 0f, 0.14f, 1.2f) else st.put(Gear.hook, noteX, noteY + 0.40f, 0.12f); st.on(m, TrailProps.note, 0f, -0.05f, 0f); st.sign(m, "${z.to}", 0f, -0.08f, 0.02f, 0.66f, 0x4A2A18) }
        if (opened) gift(s, lx + SIDE, fy(z.to.toFloat()), 0.5f, 0.6f); s.shAt[1] = 1.8f; s.lamp(0, 0.4f, top * 0.8f, 2.6f, 4f, 1.15f, 0.88f, 0.6f)
    }
    private companion object { const val SIDE = 0.60f }
}
