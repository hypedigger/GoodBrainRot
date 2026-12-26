package com.goodbrainrot.app.ui.trail

import com.goodbrainrot.app.ui.lab.Look
import com.goodbrainrot.app.ui.lab.M4
import com.goodbrainrot.app.ui.lab.Shot
import com.goodbrainrot.app.ui.lab.sn
import com.goodbrainrot.app.ui.lab.ss
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot

/** Un papier déchiré en trois, épinglé en désordre sur un panneau de liège : on fait glisser chaque morceau à sa place, et le signe revient. */
internal class TornPlace(st: TrailStage, i: Int) : Mech<Puzzle.Torn>(st, i) {
    private class Bit3(var x: Float, var y: Float, val a: Float) { var px = x; var py = y; var turn = a; var home = false; var since = 9f; var k = 0.74f }
    private val tall get() = st.tall; private val cx = 0f; private val cy get() = if (tall) 3.02f else 1.66f
    private val pins get() = if (tall) arrayOf(floatArrayOf(-0.78f, 1.50f), floatArrayOf(0.80f, 1.20f), floatArrayOf(-0.42f, 0.64f)) else arrayOf(floatArrayOf(-1.98f, 2.22f), floatArrayOf(-2.05f, 1.02f), floatArrayOf(2.02f, 1.62f))
    private val bits = List(3) { k -> val p = pins[z.places[k]]; Bit3(p[0], p[1], (if (z.turns[k] % 2 == 0) -1 else 1) * (0.22f + 0.14f * z.turns[k])) }
    private var held = -1; private var ox = 0f; private var oy = 0f; private val misses = Misses(st); private var bad = 9f; private var full = -1f
    private fun slotY(k: Int) = cy + Gear.bandY(k)
    override fun look(tall: Boolean) = if (tall) Look(0f, 2.05f, 0f, 5f, 1.78f, 2.35f, 34f, 2.4f) else Look(0f, 1.60f, 0f, 5f, 3.35f, 1.62f, 32f, 2.4f)
    override fun enter() { st.say(Line.TORN) }
    override fun down(x: Float, y: Float): Boolean {
        if (full >= 0f) { if (!opened) st.name(z.sign); return false }; val p = st.onWall(x, y, Z); var b = -1; var d = 0.95f; for (k in 0..2) if (!bits[k].home) { val e = hypot((p[0] - bits[k].px) * 0.8f, p[1] - bits[k].py); if (e < d) { d = e; b = k } }
        if (b < 0) return false; held = b; ox = bits[b].px - p[0]; oy = bits[b].py - p[1]; st.cue(Noise.PAPER, 0.7f); return true
    }
    override fun move(x: Float, y: Float) { if (held < 0) return; val p = st.onWall(x, y, Z); val b = bits[held]; b.px = (p[0] + ox).coerceIn(-2.9f, 2.9f); b.py = (p[1] + oy).coerceIn(0f, 4.2f) }
    override fun up(tap: Boolean) {
        val k = held; if (k < 0) return; held = -1; val b = bits[k]; if (tap) return
        if (abs(b.px - cx) < 0.75f && abs(b.py - slotY(k)) < 0.42f) { b.home = true; b.since = 0f; st.cue(Noise.CLICK); if (bits.all { it.home }) { full = 0f; st.name(z.sign) } }
        else if (abs(b.px - cx) < 0.85f && b.py in cy - 1.2f..cy + 1.2f) { bad = 0f; st.cue(Noise.PEEP); misses.miss(z.sign) }
    }
    override fun next(): Gesture? { val k = (0..2).firstOrNull { !bits[it].home } ?: return null; if (held >= 0) return null; val a = st.tap(bits[k].px, bits[k].py, Z); val b = st.tap(cx, slotY(k), Z); return Gesture(a.x, a.y, b.x, b.y, 0.5f) }
    override fun step(dt: Float) {
        bad += dt; for ((k, b) in bits.withIndex()) { val p = pins[z.places[k]]; b.x = p[0]; b.y = p[1]; b.since += dt; val f = 1f - exp(-9f * dt); b.k += ((if (b.home || held == k) 1f else 0.74f) - b.k) * f; if (b.home) { b.px += (cx - b.px) * f * 1.4f; b.py += (slotY(k) - b.py) * f * 1.4f; b.turn += -b.turn * f * 1.4f } else if (held == k) b.turn += -b.turn * f else { b.px += (b.x - b.px) * f; b.py += (b.y - b.py) * f; b.turn += (b.a - b.turn) * f } }
        if (full >= 0f) { full += dt; if (full > 1.0f) win() }; after(dt)
    }
    override fun draw(s: Shot) {
        st.land { x, z -> abs(x) < 3.2f && z > -0.6f && z < 0.7f }; st.put(if (tall) Gear.corkTall else Gear.corkWide, 0f, if (tall) 0.13f else 0f, 0f)
        for (k in 0..2) st.put(Gear.ghost(k), cx, slotY(k), 0.062f, cast = 0f)
        val fly = if (opened) ss(0f, 1.1f, won) else 0f; val wait = st.time * 1.3f
        for (k in 0..2) { val b = bits[k]; val up = if (held == k) 0.24f else if (b.home) 0f else 0.02f; val sway = if (b.home || held == k) 0f else 0.03f * sn(wait + k * 2f); val z = 0.085f + 0.004f * k + up + 0.9f * fly; val grow = 1f + 0.10f * fly; M4.set(m, cx + (b.px - cx) * grow, cy + (b.py - cy) * grow, z, b.k * (1f + 0.10f * fly), 0f, 0f, b.turn + sway + 0.06f * (if (b.home) 0f else TrailStage.wobble(bad)))
            val g = if (misses.glow && !b.home) 0.10f + 0.10f * sn(st.time * 4f) else 0.35f * TrailStage.pulse(full, 1.2f); val t = st.on(m, Gear.scrap(z0, k), 0f, 0f, 0f); if (g > 0f) { t.glow[0] = 1f; t.glow[1] = 0.75f; t.glow[2] = 0.4f; t.glow[3] = g }; if (!b.home && held != k) st.on(m, Gear.pin, 0f, 0.20f, 0.03f, tint = intArrayOf(0xB8402F, 0x2F6C9E, 0xD9A02E)[k]) }
        peep(bad, 1, if (tall) 1.15f else 1.25f, if (tall) 3.55f else 2.3f, 0.35f, 1.1f, 0.10f)
        s.shAt[1] = 1.8f; if (full >= 0f) { val g = TrailStage.pulse(full, 1.6f); s.lamp(1, 0f, cy, 1.4f, 2.4f, 2.4f * g, 1.8f * g, 1.0f * g) }; if (opened) gift(s, cx, cy, 0.4f, 0.3f); s.lamp(0, 1.4f, 3.6f, 2.4f, 4f, 1.1f, 0.85f, 0.58f)
    }
    private val z0 get() = z.sign
    private companion object { const val Z = 0.25f }
}
