package com.goodbrainrot.app.ui.trail

import com.goodbrainrot.app.ui.lab.Look
import com.goodbrainrot.app.ui.lab.M4
import com.goodbrainrot.app.ui.lab.Shot
import com.goodbrainrot.app.ui.lab.sn
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/** Combien y en a-t-il ? On les touche une à une, la voix compte ; le nombre ouvre un des trois tiroirs. */
internal class CountPlace(st: TrailStage, i: Int) : Mech<Puzzle.Count>(st, i) {
    private val n = z.n; private val kind = Things.many(case); private val hung = kind.hung; private val tall get() = st.tall
    private fun cols(tall: Boolean) = if (tall) when { n <= 5 -> 3; n <= 12 -> 4; else -> 5 } else when { n <= 5 -> 3; n <= 10 -> 4; else -> 5 }; private fun cells(tall: Boolean) = cols(tall).let { (n + it - 1) / it * it }
    private val cols get() = cols(tall); private val rows get() = cells(tall) / cols
    private val slots = listOf(false, true).map { t -> (0 until cells(t)).shuffled(r).take(n).sorted() }; private val slot get() = slots[if (tall) 1 else 0]; private val jx = FloatArray(n) { r.nextFloat() - 0.5f }; private val jz = FloatArray(n) { r.nextFloat() - 0.5f }
    private val told = IntArray(n); private var count = 0; private val hit = FloatArray(n) { 9f }; private val misses = Misses(st); private val out = FloatArray(3); private val bad = FloatArray(3) { 9f }; private val at = z.choices.indexOf(z.n)
    private val wide get() = if (tall) 3.4f else 3.5f; private val deep get() = if (tall) (if (hung) 3.3f else 3.2f) else if (hung) 2.7f else 3.0f; private val left get() = if (tall) 0f else -1.95f
    private fun x(k: Int) = left + ((slot[k] % cols) - (cols - 1) / 2f + 0.16f * jx[k]) * wide / cols + (if (rows > 1 && (slot[k] / cols) % 2 == 1) 0.16f else -0.16f) * wide / cols
    private fun v(k: Int) = ((slot[k] / cols) - (rows - 1) / 2f) * deep / max(rows, 2)
    private val high get() = if (tall) 3.12f else 1.75f; private val floor get() = if (tall) -1.10f else -0.15f
    private fun y(k: Int): Float { return if (hung) high - v(k) + 0.10f * jz[k] * 0.4f else 0f }
    private fun z(k: Int): Float { return if (hung) -0.25f else floor + v(k) + 0.14f * jz[k] }
    private val big get() = kind.size * min(wide / cols, deep / max(rows, 2) * (if (hung) 0.92f else 1.05f)) * (if (n <= 5) 1.22f else 1.02f)
    // le meuble aux trois tiroirs
    private val bx get() = if (tall) 0f else 2.10f; private val by get() = if (hung) (if (tall) 0.50f else 1.35f) else if (tall) 0.42f else 0.46f; private val bz get() = if (hung) (if (tall) 0.95f else 0.2f) else if (tall) 1.62f else 0.50f; private val lean = if (hung) -0.10f else -0.42f; private val bk get() = if (tall) 1f else 0.92f
    override fun look(tall: Boolean) = if (hung) (if (tall) Look(0f, 2.35f, 0f, 7f, 1.95f, 2.75f, 34f, 3f) else Look(0.12f, 1.62f, 0f, 7f, 4.2f, 1.66f, 32f, 3f)) else if (tall) Look(0f, 0.15f, 0.05f, 42f, 1.95f, 2.60f, 34f, 3f) else Look(0.14f, 0.15f, 0.0f, 38f, 4.45f, 1.72f, 34f, 3f)
    override fun enter() { st.say(Line.COUNT) }
    private fun dx(c: Int) = bx + (c - 1) * Gear.DRAWER * bk
    private fun dy() = by; private fun dz() = bz + 0.42f
    override fun down(x: Float, y: Float): Boolean {
        if (opened) return false; var b = -1; var d = 62f; for (k in 0 until n) { val e = st.gap(x, y, x(k), y(k) + kind.mid * big, z(k)); if (e < d) { d = e; b = k } }; var c = -1; for (q in 0..2) { val e = st.gap(x, y, dx(q), dy(), dz()); if (e < d.coerceAtMost(56f) || (b < 0 && e < 62f)) { d = e; c = q; b = -1 } }
        if (b >= 0) { hit[b] = 0f; if (told[b] == 0) { count++; told[b] = count }; st.name("${told[b]}"); st.cue(Noise.PEEP, 0.7f); return false }
        if (c < 0) return false; st.name("${z.choices[c]}"); if (c == at) { win(); st.cue(Noise.DRAWER) } else { bad[c] = 0f; st.cue(Noise.RATTLE); if (misses.miss("$n") != Help.NAME) Unit }
        return false
    }
    override fun next(): Gesture? = if (opened) null else (0 until n).firstOrNull { told[it] == 0 }?.let { st.tap(x(it), y(it) + kind.mid * big, z(it)) } ?: st.tap(dx(at), dy(), dz())
    override fun step(dt: Float) { for (k in 0 until n) hit[k] += dt; for (c in 0..2) { bad[c] += dt; val o = if (c == at && opened) 1f else if (bad[c] in 0.1f..2.0f) 0.7f else 0f; out[c] += (o - out[c]) * (1f - exp(-7f * dt)) }; after(dt) }
    override fun draw(s: Shot) {
        val pond = kind.wet
        st.land { x, z -> if (hung) abs(z - bz) < 0.9f && abs(x - bx) < 1.9f || abs(x - left) < 2.0f && z > -0.7f && z < 0.5f else abs(x - left) < wide / 2 + 0.35f && abs(z - floor) < deep / 2 + 0.55f || abs(x - bx) < 2.0f && abs(z - bz) < 0.9f }
        if (pond) { val w = st.put(Land.water, left, 0.03f, floor, 1f, cast = 0f); st.stretch(w, wide / 2 + 0.75f, 1f, deep / 2 + 0.75f) }
        if (hung) { val a = if (tall) 0.90f else 0.86f; val t = st.put(Gear.poles, left, 0f, -0.3f); st.stretch(t, a, (high + deep / 2 + 0.7f) / 4f, 1f); for (q in 0 until rows) { val l = st.put(Gear.string, left, high - (q - (rows - 1) / 2f) * deep / max(rows, 2) + 0.02f, -0.3f, cast = 0.6f); st.stretch(l, a, 1f, 1f) } }
        for (k in 0 until n) { val h = hit[k]; val b = 0.14f * TrailStage.pulse(h, 0.4f); val on = told[k] > 0; val sway = 0.05f * sn(st.time * 1.3f + k * 1.7f); if (kind.wet) st.put(Land.pad, x(k), 0.065f, z(k), big * 1.18f, k * 1.4f)
            M4.set(m, x(k), y(k) + (if (hung) 0f else b * 1.6f + (if (pond) 0.24f * big else 0f)), z(k), big * (1f + 0.5f * b), if (hung) 0.2f * jz[k] else 0.9f * jx[k], if (hung) 0f else -0.12f, (if (hung) sway else 0f) + 0.16f * TrailStage.wobble(h)); val t = st.on(m, kind.mesh, 0f, 0f, 0f); if (kind.light) { val g = if (on) 0.85f + 0.1f * sn(st.time * 9f + k) else 0.10f; t.glow[0] = 1f; t.glow[1] = 0.66f; t.glow[2] = 0.30f; t.glow[3] = g; if (on) s.bit(Shot.HALO, x(k), y(k) - 0.25f * big, z(k) + 0.1f, 0.9f * big, 0xFFB45C, 0.22f) }
            else if (on) { t.glow[0] = 1f; t.glow[1] = 0.75f; t.glow[2] = 0.35f; t.glow[3] = 0.05f + 0.3f * TrailStage.pulse(h, 0.6f) } }
        // le meuble
        M4.set(m, bx, by, bz, bk, 0f, lean); st.on(m, Gear.cabinet, 0f, 0f, 0f); if (hung) { st.on(m, Gear.legs, 0f, -0.42f, 0f).also { st.stretch(it, 1f, max(0.05f, (by - 0.36f) / bk), 1f) } } else st.put(Gear.block, bx, 0f, bz - 0.10f, bk)
        for (c in 0..2) { val lit = misses.glow && c == at && !opened; val g = if (lit) beat() else 0f; val o = 0.62f * out[c]; val u = (c - 1) * Gear.DRAWER; st.on(m, Gear.drawer, u, 0f, o + 0.012f * TrailStage.wobble(bad[c])); st.on(m, TrailProps.plaque, u, 0.03f, 0.375f + o, 0.80f); val num = "${z.choices[c]}"; st.sign(m, num, u, 0.03f, 0.425f + o, if (num.length > 1) 0.36f else 0.46f, 0x26304A, g); if (lit) s.lamp(1, dx(c), by + 0.4f, bz + 1.2f, 1.3f, 3f * g, 2f * g, 0.9f * g)
            if (c != at) peep(bad[c], c, dx(c), by - 0.10f, bz + 0.62f, 0.95f, 0.62f) }
        if (opened) gift(s, dx(at), by + 0.1f, bz + 0.7f, 0.5f); s.shAt[2] = 0.4f; s.lamp(0, if (tall) 0.8f else bx, by + 2.4f, bz + 2.4f, 3.6f, 1.2f, 0.92f, 0.62f)
    }
}
