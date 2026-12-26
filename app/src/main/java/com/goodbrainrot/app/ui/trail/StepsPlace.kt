package com.goodbrainrot.app.ui.trail

import com.goodbrainrot.app.ui.lab.Look
import com.goodbrainrot.app.ui.lab.M4
import com.goodbrainrot.app.ui.lab.Shot
import com.goodbrainrot.app.ui.lab.cs
import com.goodbrainrot.app.ui.lab.sn
import com.goodbrainrot.app.ui.lab.ss
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/** Des traces numérotées, éparpillées : on les suit dans l'ordre, et une petite bête saute de l'une à l'autre. Sous la dernière, une cachette. */
internal class StepsPlace(st: TrailStage, i: Int) : Mech<Puzzle.Steps>(st, i) {
    private val n = z.order.size; private val back = n > 1 && z.order[1] < z.order[0]; private val snow = case.decor == Decor.SNOW; private val pond = case.decor == Decor.POND
    /** À quelle case du sol va le k-ième pas : les nombres ne se suivent pas à l'œil. */
    private val slot = (0 until n).shuffled(r); private val jit = FloatArray(n * 2) { r.nextFloat() - 0.5f }
    private var k = 0; private var misses = Misses(st); private val hit = FloatArray(n) { 9f }; private val bad = FloatArray(n) { 9f }; private var hop = 9f; private var fx = 0f; private var fz = 0f; private var tx = 0f; private var tz = 0f; private var set: Boolean? = null
    private fun x(p: Int): Float { val c = slot[p]; val j = jit[p * 2]; return if (st.tall) (if (n <= 5) FEW_X else MANY_X)[c] + 0.12f * j else if (n <= 5) (c - 2) * 1.55f + 0.2f * j else (c % 5 - 2) * 1.50f + (if (c < 5) -0.18f else 0.18f) + 0.12f * j }
    private fun z(p: Int): Float { val c = slot[p]; val j = jit[p * 2 + 1]; return if (st.tall) (if (n <= 5) FEW_Z else MANY_Z)[c] + 0.10f * j else if (n <= 5) (if (c % 2 == 0) 0.55f else -0.75f) + 0.15f * j else (if (c < 5) -0.95f else 0.75f) + 0.12f * j }
    private val size get() = if (n <= 5) 1.18f else 0.98f
    override fun look(tall: Boolean) = if (tall) Look(0f, 0f, -0.1f, 55f, 1.90f, 2.75f, 34f, 3f) else Look(0f, 0f, 0.05f, 50f, 4.45f, 1.62f, 34f, 3f)
    override fun enter() { st.say(if (back) Line.BACK else Line.STEPS) }
    override fun down(x: Float, y: Float): Boolean {
        if (opened) return false; val p = (0 until n).minByOrNull { st.gap(x, y, x(it), 0.1f, z(it)) }!!; if (st.gap(x, y, x(p), 0.1f, z(p)) > 62f) return false; st.name("${z.order[p]}")
        if (p == k) { hit[p] = 0f; fx = tx; fz = tz; tx = x(p); tz = z(p); hop = 0f; k++; misses = Misses(st); st.cue(if (case.decor == Decor.POND) Noise.PAD else Noise.CLICK); if (k == n) win() } else if (p > k) { bad[p] = 0f; st.cue(Noise.PEEP); misses.miss("${z.order[k]}") }
        return false
    }
    override fun next(): Gesture? = if (opened) null else st.tap(x(k), 0.1f, z(k))
    override fun step(dt: Float) { if (set != st.tall) { set = st.tall; tx = if (k > 0) x(k - 1) else if (st.tall) 0.2f else -1.25f; tz = if (k > 0) z(k - 1) else if (st.tall) 2.75f else 1.28f; fx = tx; fz = tz }; for (p in 0 until n) { hit[p] += dt; bad[p] += dt }; hop += dt; after(dt, 1.6f) }
    override fun draw(s: Shot) {
        st.land { x, z -> (0 until n).any { hypot(x - x(it), z - z(it)) < 0.85f } || pond && (if (st.tall) hypot(x / 2.9f, (z + 0.1f) / 4.5f) else hypot(x / 5.8f, (z + 0.1f) / 2.7f)) < 1f }
        if (pond) { val w = st.put(Land.water, 0f, 0.03f, -0.1f, 1f, cast = 0f); if (st.tall) st.stretch(w, 2.7f, 1f, 4.2f) else st.stretch(w, 5.4f, 1f, 2.4f) }
        // les pas déjà faits laissent leur trace entre deux pierres
        for (p in 1 until k) { val ax = x(p - 1); val az = z(p - 1); val bx = x(p); val bz = z(p); val l = hypot(bx - ax, bz - az); val c = (l / 0.42f).toInt(); val yaw = kotlin.math.atan2(bx - ax, bz - az); for (q in 1 until c) { val f = q / c.toFloat(); if (f * l < 0.5f * size || (1 - f) * l < 0.5f * size) continue; val side = if (q % 2 == 0) 0.07f else -0.07f; st.put(if (pond) Gear.ring else Gear.paw, ax + (bx - ax) * f + cs(yaw) * side, 0.045f, az + (bz - az) * f - sn(yaw) * side, if (pond) 0.5f else 0.62f, yaw, tint = if (snow) 0x8FA6C8 else if (pond) 0xBFD6CF else 0x5B4430, cast = 0f) } }
        for (p in 0 until n) {
            val on = ss(0f, 0.25f, hit[p]) * (if (p < k) 1f else 0f); val lift = if (p == n - 1 && opened) TrailStage.back(ss(0.5f, 1.2f, won)) else 0f; val dip = 0.05f * TrailStage.pulse(hit[p], 0.35f) + (if (pond) 0.012f * sn(st.time * 1.6f + p) else 0f); val lit = misses.glow && p == k && !opened; val g = if (lit) beat() else 0f
            M4.set(m, x(p), (if (pond) 0.075f else 0.05f) - dip + 0.10f * lift, z(p) - 0.45f * lift, size, if (pond) p * 0.9f else 0f, (if (pond) 0f else 0.10f) - 1.1f * lift, 0.05f * TrailStage.wobble(bad[p])); val y = when { pond -> { st.on(m, Land.pad, 0f, 0f, 0f, 1.16f); 0.10f }; snow -> { st.on(m, Gear.iced, 0f, 0f, 0f); 0.135f }; case.decor == Decor.HALL -> { st.on(m, TrailProps.plaque, 0f, 0.02f, 0f, 1.34f, 0f, -PIF / 2); 0.12f }; else -> { st.on(m, Gear.step, 0f, 0f, 0f, 1f, p * 1.3f); 0.115f } }
            if (pond) M4.set(m, x(p), 0.075f - dip + 0.10f * lift, z(p) - 0.45f * lift, size, 0f, -1.1f * lift)
            M4.mul(q, m, M4.set(tmp, 0f, y, 0.0f, 1f, 0f, -PIF / 2)); val num = "${z.order[p]}"; st.sign(q, num, 0f, 0f, 0f, if (num.length > 1) 0.46f else 0.62f, if (on > 0.5f) 0xB98232 else if (pond) 0xF5EEDC else 0x26304A, max(g, 0.7f * TrailStage.pulse(hit[p], 0.6f)))
            if (lit) s.lamp(1, x(p), 0.9f, z(p) + 0.5f, 1.4f, 3f * g, 2f * g, 0.9f * g); peep(bad[p], p, x(p) + 0.42f, 0f, z(p) - 0.35f, 1.0f, 0.30f)
        }
        // la bête qui suit la piste
        val a = (hop / 0.42f).coerceIn(0f, 1f); val e = ss(0f, 1f, a); val hx = fx + (tx - fx) * e; val hz = fz + (tz - fz) * e; val top = 0.32f + 0.75f * sn(PIF * a) + (if (a >= 1f) 0.03f * abs(sn(st.time * 3f)) else 0f); val away = if (opened) ss(0.4f, 0.9f, won) else 0f; val beast = when (case.decor) { Decor.SNOW -> Hides.chick; Decor.HALL -> Hides.bug; else -> Hides.frog }
        st.put(beast, hx + 0.50f * size * (1f - away) + 0.80f * away, top, hz + 0.34f, 0.95f, 0.2f * sn(st.time * 0.8f), 0f, 0.14f * sn(PIF * a))
        if (opened) gift(s, x(n - 1), 0.1f, z(n - 1), 0.7f); s.lamp(0, 0f, 3.2f, 1.6f, 4.4f, 1.2f, 0.95f, 0.65f)
    }
    private val q = FloatArray(16); private val tmp = FloatArray(16)
    private companion object { val FEW_X = floatArrayOf(-0.92f, 0.92f, 0f, -0.92f, 0.92f); val FEW_Z = floatArrayOf(-1.75f, -1.60f, -0.05f, 1.55f, 1.70f); val MANY_X = floatArrayOf(-1.22f, 0f, 1.22f, -0.62f, 0.62f, -1.22f, 0f, 1.22f, -0.62f, 0.62f); val MANY_Z = floatArrayOf(-2.35f, -2.45f, -2.35f, -0.95f, -0.95f, 0.45f, 0.40f, 0.45f, 1.90f, 1.90f) }
}
