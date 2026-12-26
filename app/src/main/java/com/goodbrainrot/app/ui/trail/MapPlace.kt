package com.goodbrainrot.app.ui.trail

import com.goodbrainrot.app.ui.lab.Look
import com.goodbrainrot.app.ui.lab.M4
import com.goodbrainrot.app.ui.lab.Shot
import com.goodbrainrot.app.ui.lab.cs
import com.goodbrainrot.app.ui.lab.rnd
import com.goodbrainrot.app.ui.lab.sn
import com.goodbrainrot.app.ui.lab.ss
import kotlin.math.abs
import kotlin.math.min

/** La carte quadrillée : une lettre pour la colonne, un chiffre pour la rangée. Dans le jardin on creuse ; à la bibliothèque on tire le livre. */
internal class MapPlace(st: TrailStage, i: Int) : Mech<Puzzle.Map>(st, i) {
    private val c = z.cols.size; private val rw = z.rows; private val wall = case.decor == Decor.LIBRARY; private val tall get() = st.tall; private val misses = Misses(st); private val hit = FloatArray(c * rw) { -1f }; private var last = -1; private var dig = 9f; private var wait = 0f
    private val sx get() = if (wall && !tall) 1.12f else 1.0f; private val sy get() = if (wall) (if (tall) 1.0f else 0.80f) else 1f; private val cx get() = if (tall) 0.30f else 0.72f
    private fun x(q: Int) = cx + (q - (c - 1) / 2f) * sx
    /** La rangée [q] (1 en haut), en hauteur sur le mur ou en profondeur au sol. */
    private fun v(q: Int) = ((rw + 1) / 2f - q) * sy
    private val mid get() = if (tall) 1.72f + (rw - 3) * 0.30f else 1.28f + (rw - 3) * 0.32f
    private fun px(q: Int) = x(q % c); private fun py(q: Int) = if (wall) mid + v(q / c + 1) else 0.05f; private fun pz(q: Int) = if (wall) 0.10f else -v(q / c + 1) + GZ
    override fun look(tall: Boolean) = if (wall) (if (tall) Look(0f, 2.35f + (rw - 3) * 0.3f, 0f, 4f, 2.12f, 2.6f + (rw - 3) * 0.3f, 34f, 2.6f) else Look(0f, 1.52f + (rw - 3) * 0.40f, 0f, 4f, 3.5f, 1.56f + (rw - 3) * 0.42f, 32f, 2.6f)) else if (tall) Look(0f, 0.25f, -0.25f, 50f, 2.12f, 2.9f, 34f, 3f) else Look(-0.35f, 0.05f, GZ - 0.24f, 58f, 3.3f, 1.98f + (rw - 3) * 0.42f, 34f, 3f)
    override fun enter() { st.say(if (wall) Line.SHELF else Line.MAP); wait = 3.8f }
    override fun repeat() { wait = 3.8f }
    private fun spell() = st.name(z.cols[z.col], "${z.row}")
    override fun down(x: Float, y: Float): Boolean {
        if (opened) return false; if (st.gap(x, y, noteX, noteY, noteZ) < 58f) { spell(); wait = 0f; return false }
        val q = (0 until c * rw).minByOrNull { st.gap(x, y, px(it), py(it), pz(it)) }!!; if (st.gap(x, y, px(q), py(q), pz(q)) > 64f) return false; wait = 0f; st.name(z.cols[q % c], "${q / c + 1}"); if (hit[q] >= 0f || dig < 0.8f) return false; hit[q] = 0f; last = q; dig = 0f; st.cue(if (wall) Noise.BOOKS else Noise.DIG)
        if (q == (z.row - 1) * c + z.col) win() else { st.cue(Noise.PEEP); if (misses.miss(z.cols[z.col]) == Help.NAME) spell() }; return false
    }
    override fun next(): Gesture? { if (opened || dig < 0.9f) return null; val q = (z.row - 1) * c + z.col; return st.tap(px(q), py(q), pz(q)) }
    override fun step(dt: Float) { dig += dt; if (wait > 0f) { wait -= dt; if (wait <= 0f) spell() }; for (q in hit.indices) if (hit[q] >= 0f) hit[q] += dt; after(dt, 1.7f) }
    private val noteX get() = if (tall) (if (wall) 0.2f else 0.15f) else -2.45f; private val noteY get() = if (wall) (if (tall) mid + (rw / 2f) * sy + 1.22f else 1.75f) else if (tall) 1.30f else 0.75f; private val noteZ get() = if (wall) 0.25f else if (tall) -2.62f else GZ + 0.1f
    override fun draw(s: Shot) {
        st.land { x, z -> if (wall) z > -0.9f && z < 1.2f && abs(x) < 3.4f else abs(x - cx) < c / 2f + 0.95f && abs(z - GZ) < rw / 2f + 0.75f || abs(x - noteX) < 0.8f && abs(z - noteZ) < 0.6f }
        if (wall) st.put(Gear.shelves(c, rw, sx, sy), cx, mid, 0f) else st.put(Gear.plot(c, rw), cx, 0f, GZ)
        for (q in hit.indices) { val h = hit[q]; val right = q == (z.row - 1) * c + z.col; val o = if (h < 0f) 0f else ss(0.30f, 0.75f, h); if (wall) { val b = st.put(Gear.books(q % 4), px(q), py(q), 0.02f + 0.42f * TrailStage.back(o) * (if (h < 0f) 0f else 1f), 1f, 0f, 0.35f * o); st.stretch(b, sx * 0.95f, sy * 0.95f, 1f) } else { if (o < 1f) st.put(Gear.soil, px(q), -0.16f * o, pz(q), 1f, (q * 7 % 4) * PIF / 2, cast = 0.6f); if (o > 0f) { st.put(Gear.hole, px(q), 0.012f, pz(q), 0.6f + 0.4f * o, cast = 0f); st.put(Gear.heap, px(q) + 0.36f, 0f, pz(q) + 0.30f, o.coerceAtLeast(0.01f), q.toFloat()) } }
            if (!right && h >= 0.4f) peep(h - 0.4f, q, px(q), py(q) + (if (wall) 0f else -0.05f), pz(q) + (if (wall) 0.45f else 0.05f), if (wall) 0.85f else 1.0f, if (wall) 0.05f else 0.28f) }
        // les lettres en haut, les chiffres à gauche
        val lit = misses.glow && !opened; for (q in 0 until c) { val g = if (lit && q == z.col) beat() else 0f; if (wall) M4.set(m, x(q), mid + (rw / 2f) * sy + 0.30f, 0.30f, 0.92f) else M4.set(m, x(q), 0.30f, GZ - rw / 2f - 0.32f, 1f, 0f, -0.55f); st.on(m, Gear.tab, 0f, 0f, 0f); st.sign(m, z.cols[q], 0f, 0f, 0.05f, 0.46f, 0x8E3340, g) }
        for (q in 1..rw) { val g = if (lit && q == z.row) beat() else 0f; if (wall) M4.set(m, cx - c / 2f * sx - 0.36f, mid + v(q), 0.30f, 0.92f * min(1f, sy * 1.1f)) else M4.set(m, cx - c / 2f - 0.34f, 0.18f, GZ - v(q), 1f, 0f, -0.75f); st.on(m, Gear.tab, 0f, 0f, 0f); st.sign(m, "$q", 0f, 0f, 0.05f, 0.46f, 0x26304A, g) }
        // la carte : la case à trouver
        val pitch = if (wall) -0.04f else if (tall) -0.62f else -0.95f; M4.set(m, noteX, noteY, noteZ, if (tall) 0.98f else 1.12f, 0f, pitch, 0.03f * sn(st.time * 1.1f)); if (!wall) st.put(TrailProps.post, noteX, noteY - 2.34f, noteZ - 0.10f); else st.put(Gear.hook, noteX, noteY + 0.52f, noteZ - 0.16f); st.on(m, Gear.chart, 0f, 0f, 0f); st.sign(m, z.cols[z.col], -0.30f, 0f, 0.03f, 0.60f, 0x8E3340); st.sign(m, "${z.row}", 0.32f, 0f, 0.03f, 0.60f, 0x26304A)
        // la pelle donne un coup à la case touchée
        if (!wall && last >= 0 && dig < 0.95f) { val a = dig / 0.95f; val d = sn(PIF * min(1f, a * 1.3f)); st.put(Gear.spade, px(last) + 0.30f, 0.85f - 0.55f * d, pz(last) + 0.25f, 0.9f, -0.5f, 0.25f, 0.45f + 0.5f * a); for (k in 0 until 26) { val t = dig - 0.35f - 0.1f * rnd(k, 1); if (t < 0f || t > 0.6f) continue; val a2 = rnd(k, 2) * 6.28f; val v = 0.5f + 0.9f * rnd(k, 3); s.bit(Shot.GRAIN, px(last) + sn(a2) * v * t, 0.05f + 2.6f * t - 4.6f * t * t, pz(last) + cs(a2) * v * t, 0.045f, 0x5A3E28, 1f, a2) } }
        if (opened) gift(s, px(last), py(last) + 0.1f, pz(last) + 0.2f, 1.0f); s.shAt[1] = if (wall) 1.6f else 0.6f; s.lamp(0, 1.2f, 3.4f, 2.4f, 4.4f, 1.2f, 0.92f, 0.62f)
    }
    private companion object { const val GZ = 0.35f }
}
