package com.goodbrainrot.app.ui.trail

import com.goodbrainrot.app.ui.lab.How
import com.goodbrainrot.app.ui.lab.Look
import com.goodbrainrot.app.ui.lab.M4
import com.goodbrainrot.app.ui.lab.Mat
import com.goodbrainrot.app.ui.lab.Mesh
import com.goodbrainrot.app.ui.lab.Props
import com.goodbrainrot.app.ui.lab.Shot
import com.goodbrainrot.app.ui.lab.blend
import com.goodbrainrot.app.ui.lab.shape
import com.goodbrainrot.app.ui.lab.sn
import com.goodbrainrot.app.ui.lab.ss
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** L'encre invisible : la lanterne chauffe le papier, et le signe vient trait par trait, là où elle passe. */
internal class InkPlace(st: TrailStage) : Place(st) {
    private val sign = (st.plan.puzzles.first { it is Puzzle.Ink } as Puzzle.Ink).sign
    private class Bit(val mesh: Mesh, val x: Float, val y: Float) { var heat = 0f }
    private val bits: List<Bit> = Relief.runs(sign).flatMap { r -> val n = r.p.size / 2; val out = ArrayList<Bit>(); var a = 0; while (a < n - 1) { val b = min(n - 1, a + 2); val span = b - a; val q = FloatArray((b - a + 1) * 3) { i -> if (i % 3 == 2) 0f else r.p[(a + i / 3) * 2 + i % 3] * H }; val key = "$sign${r.p[0]}${r.p[1]}$a"; out += Bit(Relief.mesh(key, "ink") { look(0xFFFFFF, Mat.FIBRE, 0.95f, bump = 0.4f); keep { scale(1f, 1f, 0.10f); tube(q, 10, span * 3, caps = false) { WIDE }; for (e in intArrayOf(0, span)) keep { move(q[e * 3], q[e * 3 + 1], 0f); ball(WIDE, WIDE, WIDE, 14) } } }, (q[0] + q[q.size - 3]) / 2, (q[1] + q[q.size - 2]) / 2); a = b }; out }
    private var lx = 1.35f; private var ly = 0.35f; private var wx = lx; private var wy = ly; private var held = false; private var done = -1f; private val m = FloatArray(16); private var hint = 0f
    override fun look(tall: Boolean) = if (tall) Look(0f, 1.36f, 0.3f, 27f, 1.62f, 2.0f, 34f, 1.8f) else Look(0f, 1.42f, 0f, 20f, 2.6f, 1.75f, 32f, 1.6f)
    override fun enter() { st.say(Line.LAMP) }
    override fun down(x: Float, y: Float): Boolean { if (done >= 0f) { st.name(sign); return false }; val p = st.onWall(x, y, 0.55f); wx = p[0]; wy = p[1]; held = true; return true }
    override fun move(x: Float, y: Float) { val p = st.onWall(x, y, 0.55f); wx = p[0]; wy = p[1] }
    override fun up(tap: Boolean) { held = false }
    override fun next(): Gesture? { if (done >= 0f) return null; val i = bits.indexOfFirst { it.heat < 0.55f }; if (i < 0) return null; val p = bits[i]; val q = bits[min(bits.size - 1, i + 3)]; val a = st.tap(p.x, p.y + CY - 0.42f, 0.55f); val b = st.tap(q.x, q.y + CY - 0.42f, 0.55f); return Gesture(a.x, a.y, b.x, b.y, 1f) }
    override fun step(dt: Float) {
        if (!held && done < 0f) { hint += dt; if (hint > 5f) { wx = 1.25f - 0.5f * sn((hint - 5f) * 0.9f).coerceAtLeast(0f); wy = 0.6f } } else hint = 0f
        if (done >= 0f) { wx = if (st.tall) 1.30f else 1.95f; wy = 0.52f }; val k = 1f - exp(-9f * dt); lx += (wx.coerceIn(-1.7f, 2f) - lx) * k; ly += (wy.coerceIn(-0.1f, 2.9f) - ly) * k
        var got = 0; for (b in bits) { val d = hypot(b.x - lx, b.y + CY - (ly + 0.42f)); val near = ss(0.72f, 0.18f, d); if (b.heat < 1f && (held || done >= 0f)) b.heat = min(1f, b.heat + dt * (if (done >= 0f) 1.6f else 2.4f * near)); if (b.heat in 0.30f..0.999f) b.heat = min(1f, b.heat + dt * 1.3f); if (b.heat > 0.55f) got++ }
        // la chaleur gagne le bout voisin : le trait se dessine sans à-coups
        for (k in 1 until bits.size) { val a = bits[k - 1]; val b = bits[k]; if (hypot(a.x - b.x, a.y - b.y) < 0.4f) { val q = (a.heat - b.heat) * min(1f, dt * 5f) * 0.5f; if (a.heat < 1f) a.heat -= min(q, 0f); if (b.heat < 1f) b.heat += max(q, 0f) } }
        if (done < 0f && got >= bits.size * 0.82f) { done = 0f; st.cue(Noise.INK); st.name(sign) }
        if (done >= 0f) { done += dt; if (done > 3.6f) st.go() }
    }
    override fun draw(s: Shot) {
        st.put(if (st.tall) Props.benchTall else Props.benchLow, 0f, 0f, 0f, how = How.BENCH); if (st.tall) st.put(Props.front, 0f, 0f, 0f, cast = 0.95f)
        M4.set(m, 0f, 0.17f, 0f, 1f, 0f, -0.17f); st.on(m, TrailProps.desk, 0f, 0f, 0f); st.on(m, TrailProps.paper, 0f, CY - 0.17f, 0.02f)
        // chaque bout de trait passe du papier au brun, avec un liseré de braise quand il vient de naître
        for (b in bits) { if (b.heat <= 0.02f) continue; val c = blend(0xEBD9B0, 0x4A2A18, ss(0.05f, 0.85f, b.heat)); val t = st.on(m, b.mesh, 0f, CY - 0.17f, 0.030f, tint = c, cast = 0f); val e = ss(0.1f, 0.5f, b.heat) * ss(1f, 0.6f, b.heat); t.glow[0] = 1f; t.glow[1] = 0.42f; t.glow[2] = 0.10f; t.glow[3] = 0.7f * e }
        val fl = 1f + 0.05f * sn(st.time * 11f) + 0.03f * sn(st.time * 23f); val ang = 0.10f * sn(st.time * 1.6f) + (wx - lx) * 0.25f; st.put(TrailProps.lantern, lx, ly, 0.75f, 1f, 0f, 0f, ang); val f = st.put(TrailProps.flame, lx, ly - 0.05f, 0.75f, 1f + 0.08f * sn(st.time * 9f), 0f, 0f, 0f, cast = 0f); f.glow[0] = 1f; f.glow[1] = 0.70f; f.glow[2] = 0.30f; f.glow[3] = 5f; st.put(TrailProps.chimney, lx, ly, 0.75f, 1f, 0f, 0f, ang, How.GLASS)
        s.bit(Shot.HALO, lx, ly + 0.02f, 0.85f, 0.95f, 0xFFB45C, 0.34f * fl); s.lamp(0, lx, ly + 0.34f, 0.95f, 2.0f, 2.5f * fl, 1.5f * fl, 0.55f * fl); s.dim = 0.52f
        if (st.tall) { st.put(TrailProps.loupe, -0.55f, 0f, 2.05f, 0.95f, 0.45f); st.put(TrailProps.lens, -0.55f, 0f, 2.05f, 0.95f, 0.45f, how = How.GLASS) }
        if (done >= 0f) { val g = max(0f, TrailStage.pulse(done, 1.6f)); s.lamp(2, 0f, 1.7f, 1.0f, 2.4f, 4f * g, 2.8f * g, 1.4f * g) }
    }
    private companion object { const val H = 1.72f; const val WIDE = 0.105f; const val CY = 1.50f }
}
