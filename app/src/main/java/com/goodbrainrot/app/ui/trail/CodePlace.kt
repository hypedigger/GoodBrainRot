package com.goodbrainrot.app.ui.trail

import com.goodbrainrot.app.ui.lab.Look
import com.goodbrainrot.app.ui.lab.M4
import com.goodbrainrot.app.ui.lab.Shot
import com.goodbrainrot.app.ui.lab.rnd
import com.goodbrainrot.app.ui.lab.sn
import com.goodbrainrot.app.ui.lab.ss
import kotlin.math.abs
import kotlin.math.max

/** La serrure à lettres : on remet les cubes dans l'ordre du billet ; la voix dit le mot, et le mot prend vie. */
internal class CodePlace(st: TrailStage, i: Int) : Mech<Puzzle.Code>(st, i) {
    private val n = z.word.length; private val tall get() = st.tall; private val misses = Misses(st); private var k = 0; private val home = IntArray(n) { -1 }; private val fly = FloatArray(n) { 9f }; private val bad = FloatArray(n) { 9f }; private var full = -1f; private var said = false
    private val pitch get() = if (tall) (if (n > 3) 0.90f else 1.05f) else 1.05f; private val by get() = if (tall) 1.92f else 1.62f; private val ty get() = if (tall) 0.62f else 0.44f
    private fun slotX(q: Int) = (q - (n - 1) / 2f) * pitch
    private fun tileX(q: Int) = (q - (n - 1) / 2f) * (if (tall) pitch else if (n > 3) 1.08f else 1.20f)
    private val noteY get() = if (tall) 4.42f else 1.75f; private val noteX get() = if (tall) 0f else if (n > 3) -3.50f else -2.95f
    override fun look(tall: Boolean) = if (tall) Look(0f, 2.42f, 0f, 9f, 1.98f, 2.75f, 34f, 2.6f) else Look(if (n > 3) -1.02f else -0.92f, 1.52f, 0f, 9f, if (n > 3) 3.92f else 3.25f, 1.86f, 32f, 2.6f)
    override fun enter() { st.say(Line.CODE) }
    override fun down(x: Float, y: Float): Boolean {
        if (full >= 0f) return false; for (q in 0 until n) if (st.gap(x, y, noteX + (q - (n - 1) / 2f) * NP, noteY, 0.3f) < 30f) { st.name("${z.word[q]}"); return false }
        val t = (0 until n).filter { home[it] < 0 }.minByOrNull { st.gap(x, y, tileX(it), ty, 0.95f) } ?: return false; if (st.gap(x, y, tileX(t), ty, 0.95f) > 60f) return false; st.name(z.tiles[t])
        if (z.tiles[t] == "${z.word[k]}") { home[t] = k; fly[t] = 0f; k++; st.cue(Noise.CLICK); if (k == n) full = 0f } else { bad[t] = 0f; st.cue(Noise.PEEP); misses.miss("${z.word[k]}") }
        return false
    }
    override fun next(): Gesture? = if (k >= n) null else (0 until n).first { home[it] < 0 && z.tiles[it] == "${z.word[k]}" }.let { st.tap(tileX(it), ty, 0.95f) }
    override fun step(dt: Float) { for (q in 0 until n) { fly[q] += dt; bad[q] += dt }; if (full >= 0f) { full += dt; if (!said && full > 0.9f) { said = true; st.say(Line.WORD); st.cue(Noise.UNLOCK) }; if (full > 3.4f) win() }; after(dt) }
    override fun draw(s: Shot) {
        st.land { x, z -> abs(x) < 2.6f && z > -0.8f && z < 1.6f }; st.put(Gear.board(n, pitch), 0f, by, 0f); st.put(Gear.trestle, 0f, 0f, 0f, by - 0.62f); st.put(Gear.bench, 0f, ty - 0.20f, 0.95f, 1f).also { st.stretch(it, if (tall) 1f else 1.32f, 1f, 1f) }
        // le billet
        M4.set(m, noteX, noteY, 0.25f, 1f, 0f, -0.06f, 0.025f * sn(st.time * 1.1f)); if (!tall) st.put(TrailProps.post, noteX, 0f, 0.05f) else st.put(Gear.lace, noteX, noteY + 0.42f, 0.2f); st.on(m, Gear.strip, 0f, 0f, 0f).also { st.stretch(it, n / 4f, 1f, 1f) }
        for (q in 0 until n) { val g = if (misses.glow && q == k && full < 0f) beat() else 0f; st.sign(m, "${z.word[q]}", (q - (n - 1) / 2f) * NP, 0f, 0.03f, 0.50f, 0x4A2A18, g) }
        for (q in 0 until n) { val h = home[q]; val a = if (h < 0) 0f else ss(0f, 0.45f, fly[q]); val x = tileX(q) + (slotX(max(h, 0)) - tileX(q)) * a; val wave = if (full >= 0f) TrailStage.pulse(full - 0.35f - 0.16f * h, 0.45f) else 0f; val y = ty + 0.10f + (by - ty - 0.10f) * a + 0.55f * sn(PIF * a) + 0.22f * wave; val z = 0.95f + (0.17f - 0.95f) * a + 0.55f * sn(PIF * a) + 0.25f * wave; val lit = misses.glow && h < 0 && full < 0f && this.z.tiles[q] == "${this.z.word[k]}"; val g = if (lit) beat() else 0.5f * wave
            M4.set(m, x, y, z, 1f, 0f, -0.22f * (1f - a), 0.10f * TrailStage.wobble(bad[q]) + 0.04f * (rnd(q, 3) - 0.5f) * (1f - a)); st.on(m, Gear.cube, 0f, 0f, 0f); st.sign(m, this.z.tiles[q], 0f, 0f, 0.27f, 0.50f, COLORS[q % 4], g); peep(bad[q], q, x + 0.1f, 0.62f, 0.45f, 0.9f, 0.45f) }
        // le mot prend vie au-dessus de la serrure
        if (full > 0.9f) { val a = TrailStage.back(ss(0.9f, 1.8f, full)) * (if (opened) ss(0.9f, 0.3f, won) else 1f); val y = if (tall) by + 1.46f else by + 1.12f; if (a > 0.01f) { val w = Things.word(z.what); val t = st.put(w, if (tall) 0f else 0.0f, y + 0.08f * abs(sn(full * 3.4f)), 0.75f, (if (tall) 1.30f else 0.95f) * a, 0.35f * sn(full * 1.6f), 0f, 0.12f * sn(full * 3.4f)); if (z.what == Word.MOON || z.what == Word.SUN) { t.glow[0] = 1f; t.glow[1] = 0.80f; t.glow[2] = 0.42f; t.glow[3] = 0.55f; s.bit(Shot.HALO, 0f, y, 0.6f, 1.9f * a, 0xFFD27A, 0.35f) }; s.lamp(1, 0f, y + 0.4f, 2.0f, 2.4f, 2.6f * a, 2.0f * a, 1.1f * a) } }
        if (opened) gift(s, 0f, by, 0.3f, 0.5f); s.shAt[1] = 1.5f; s.lamp(0, 1.4f, 3.4f, 2.8f, 4.2f, 1.2f, 0.92f, 0.62f)
    }
    private companion object { const val NP = 0.48f; val COLORS = intArrayOf(0x8E3340, 0x26506E, 0x3F6A34, 0x8A5A1C) }
}
