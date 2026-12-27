package com.goodbrainrot.app.ui.trail

import com.goodbrainrot.app.ui.lab.Look
import com.goodbrainrot.app.ui.lab.M4
import com.goodbrainrot.app.ui.lab.Shot
import com.goodbrainrot.app.ui.lab.cs
import com.goodbrainrot.app.ui.lab.rnd
import com.goodbrainrot.app.ui.lab.sn
import com.goodbrainrot.app.ui.lab.ss
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

// ===========================================================================
// Les scènes qui posent l'énigme, une par affaire ; chacune revient à la fin, réparée et en fête.
// ===========================================================================
/** Le bonhomme de neige est encore plus près de la maison : on le touche, et il glisse. */
internal class SnowmanOpening(st: TrailStage, party: Boolean) : Opening(st, party) {
    private var slide = if (party) 1f else 0f; private var lean = 0f
    private fun x() = if (party) 0f else -0.95f + 1.30f * slide
    override fun look(tall: Boolean) = if (tall) Look(0f, 1.95f, 0f, 9f, 2.3f, 2.5f, 36f, 2.4f) else Look(0f, 1.62f, 0f, 9f, 3.4f, 2.05f, 34f, 2.4f)
    override fun spot() = floatArrayOf(x(), 1.45f, 0.4f)
    override fun live(dt: Float) { if (done >= 0f && !party) { val v = ss(0.15f, 1.3f, done); lean = 0.10f * sn(PIF * v) + 0.03f * TrailStage.wobble(done - 1.3f); slide = v } }
    override fun draw(s: Shot) {
        st.land { x, z -> x > 0.2f && x < 3.6f && z < 0.2f && z > -2.6f || abs(z) < 0.9f && x > -2.2f && x < 1.6f }
        // la maisonnette, tout près, une fenêtre allumée au-dessus de la porte
        val hx = if (st.tall) 1.35f else 2.25f; val hz = -1.35f; for (k in 0..1) { if (k == 1 && st.tall) break; val bx = hx + 1.52f * k; st.put(TrailProps.bay3, bx, 0f, hz); st.put(TrailProps.eave, bx, 0f, hz) }; M4.set(m, hx - TrailProps.DOOR_W / 2, 0.02f, hz + 0.02f); st.on(m, TrailProps.door, 0f, 0f, 0f, tint = 0x8E4A38); if (!st.tall) { M4.set(m, hx + 1.52f - TrailProps.DOOR_W / 2, 0.02f, hz + 0.02f); st.on(m, TrailProps.door, 0f, 0f, 0f, tint = 0x4F7F86) }
        // les traces dans la neige, à la place qu'il vient de quitter
        if (!party) for (k in 0 until 9) { val px = -2.5f + k * 0.34f; if (px > x() - 0.75f && k > 4) continue; st.put(Gear.paw, px, 0.04f + Land.drift(px, 0.75f) + 0.02f, 0.75f + (if (k % 2 == 0) 0.12f else -0.12f), 0.9f, PIF / 2 + 0.2f, tint = 0x7C95BC, cast = 0f) }
        val bob = if (party) 0.03f * abs(sn(age * 5f)) else 0f; st.put(Things.sled, x(), 0.10f, 0.1f, 1.65f, 0.55f).also { M4.set(it.m, x(), 0.16f, 0.1f, 1.7f, 0.55f, -0.45f) }
        M4.set(m, x(), 0.18f + bob, 0f, 1f, 0.12f * sn(st.time * 0.7f), 0f, -lean); st.on(m, Things.snowman, 0f, 0f, 0f)
        if (party) { st.on(m, Things.scarf, 0f, 0f, 0f); st.put(Things.parasol, if (st.tall) -0.72f else -1.15f, 0f, -0.35f, 1.08f, 0f, 0f, 0.10f); val h = 0.10f * abs(sn(age * 5f + 1f)); st.put(Hides.chick, x() + 0.02f, 3.30f + h + bob, 0f, 0.95f, 0.3f * sn(age), 0f, 0.10f * sn(age * 5f)); st.put(Things.jug, x() + 1.15f, 0f, 0.95f, 1.1f, -0.6f) }
        for (i in 0 until 60) { val t = (st.time * (0.10f + 0.06f * rnd(i, 1)) + rnd(i, 2)) % 1f; s.bit(Shot.GRAIN, -3.4f + 6.8f * rnd(i, 3) + 0.25f * sn(st.time * 0.8f + i), 5.6f * (1f - t), -1.6f + 3.2f * rnd(i, 4), 0.030f + 0.022f * rnd(i, 5), 0xFFFFFF, 0.85f * ss(0f, 0.08f, t) * ss(1f, 0.9f, t)) }
        s.lamp(0, -1.0f, 3.2f, 1.8f, 3.0f, 0.9f, 0.75f, 0.55f); s.lamp(2, hx, 1.4f, hz + 1.0f, 1.8f, 1.4f, 0.8f, 0.35f); trim(s)
    }
}

/** Le puits : on tourne la manivelle, le seau remonte une étoile en papier. Au fond, la lune. */
internal class WellOpening(st: TrailStage, party: Boolean) : Opening(st, party) {
    private var turn = 0f; private var up = 0f
    override fun look(tall: Boolean) = if (tall) Look(0f, 1.95f, 0f, 20f, 2.1f, 2.45f, 36f, 2.4f) else Look(0f, 1.80f, 0f, 20f, 3.4f, 1.95f, 34f, 2.4f)
    override fun spot() = floatArrayOf(-1.40f, 2.35f, 0f); override val reach = 150f; override val wait = 2.4f; override val leave = 6.2f
    override fun act() { st.cue(Noise.WINCH) }
    override fun live(dt: Float) { if (done >= 0f) { val a = up; up = ss(0f, 2.0f, done); turn += (up - a) * 14f } }
    override fun draw(s: Shot) {
        st.land { x, z -> hypot(x, z) < 1.35f }; st.put(Things.well, 0f, 0f, 0f); st.put(Things.pool, 0f, 0.62f, 0f, cast = 0f)
        val shim = 0.03f * sn(st.time * 1.7f); if (!party) { val t = st.put(Things.moon, 0.02f + shim, 0.60f, 0.10f, 0.78f, 0f, -PIF / 2 + 0.35f, cast = 0f); st.stretch(t, 1f, 1f, 0.12f); t.glow[0] = 1f; t.glow[1] = 0.86f; t.glow[2] = 0.55f; t.glow[3] = 0.75f; s.lamp(1, 0f, 1.0f, 0.2f, 1.3f, 1.6f, 1.35f, 0.8f) }
        st.put(Things.crank, 0f, 2.35f, 0f, 1f, 0f, turn)
        val by = 0.80f + 0.72f * up; val rope = st.put(TrailProps.rope, 0f, 2.27f, 0.10f); st.stretch(rope, 1f, max(0.1f, 2.27f - by - 0.32f), 1f); st.put(Gear.cabin(1), 0f, by + 0.06f, 0.10f, 1.35f, 0.4f, 0f, 0.05f * sn(st.time * 2f)); if (up > 0f && !party) st.put(Things.star, 0.02f, by + 0.20f + 0.45f * ss(1.9f, 2.7f, done), 0.12f + 0.5f * ss(1.9f, 2.7f, done), 0.75f + 0.4f * ss(1.9f, 2.7f, done), 0.4f * sn(st.time * 1.3f), 0f, 0.15f * sn(st.time * 1.9f))
        if (party) { val mx = if (st.tall) 0f else 2.2f; val my = if (st.tall) 4.55f else 3.15f; val t = st.put(Things.moon, mx, my + 0.05f * sn(age * 1.2f), -1.8f, 1.45f, 0.15f * sn(age * 0.6f), 0.2f, 0.08f * sn(age * 0.9f), cast = 0f); t.glow[0] = 1f; t.glow[1] = 0.86f; t.glow[2] = 0.55f; t.glow[3] = 0.55f; s.bit(Shot.HALO, mx, my, -1.9f, 2.4f, 0xFFE2A0, 0.35f)
            val c = (age % 1.7f) / 1.1f; if (c < 1f) { val k = (age / 1.7f).toInt() % 2 * 2 - 1; st.put(Things.fish, k * (-0.45f + 0.9f * c), 0.55f + 2.1f * 4f * c * (1f - c) * 0.42f + 0.25f, 0.55f, 1.25f, if (k > 0) 0f else PIF, 0f, 1.1f * (0.5f - c)); for (q in 0..14) s.bit(Shot.DROP, k * -0.45f + 0.5f * (rnd(q, 1) - 0.5f) * (0.3f + c), 1.0f + 0.8f * rnd(q, 2) * sn(PIF * min(1f, c * 1.5f)), 0.5f, 0.035f, 0xCFE6EC, 0.8f * (1f - c)) }
            st.put(Things.mirror, if (st.tall) 1.35f else -1.9f, 0.62f, if (st.tall) 1.05f else 0.5f, 1.15f, -0.3f, -0.15f, 0.08f); st.put(Hides.chick, if (st.tall) -1.3f else 1.75f, 0.26f + 0.12f * abs(sn(age * 5f)), if (st.tall) 1.15f else 0.45f, 1.1f, 0.4f) }
        s.lamp(0, 1.4f, 3.0f, 2.2f, 3.4f, 1.5f, 1.0f, 0.55f); trim(s)
    }
}

/** La boîte aux lettres : on l'ouvre, et tout le courrier s'envole. */
internal class PostOpening(st: TrailStage, party: Boolean) : Opening(st, party) {
    private var open = 0f; private val tint = intArrayOf(0xB8402F, 0x3F7288, 0xD0962E)
    override fun look(tall: Boolean) = if (tall) Look(0f, 1.75f, 0f, 13f, 2.05f, 2.35f, 36f, 2.4f) else Look(0f, 1.42f, 0f, 13f, if (party) 3.8f else 3.3f, 1.85f, 34f, 2.4f)
    override fun spot() = floatArrayOf(0f, 1.6f, 0.3f); override val leave = 6.0f
    override fun act() { st.cue(Noise.RATTLE); st.cue(Noise.PAPER) }
    override fun live(dt: Float) { open += ((if (done >= 0f) 1f else 0f) - open) * (1f - exp(-6f * dt)) }
    private fun box(x: Float, z: Float, k: Float, c: Int, o: Float) { st.put(Things.mailbox, x, 0f, z, k, tint = c); M4.set(m, x - 0.5f * k, 0f, z + 0.03f, k, -1.9f * o); st.on(m, Things.flap, 0f, 0f, 0f, tint = c) }
    override fun draw(s: Shot) {
        st.land { _, z -> z > -1.2f && z < 1.6f }
        if (!party) { val sh = if (done < 0f) 0.02f * TrailStage.wobble((st.time + 2f) % 3f) else 0f; box(sh, 0f, 1.45f, 0xB8402F, open)
            for (k in 0 until 15) { val t = done - 0.25f - 0.07f * k; if (done < 0f) { if (k > 2) continue; st.put(Things.envelope, sh - 0.20f + 0.20f * k, 2.00f - 0.03f * (k % 2), 0.15f + 0.035f * k, 1.05f, 0f, -0.10f, 0.30f * (1 - k)); continue }; if (t < 0f) continue; val u = min(1f, t / 1.5f); val ex = (rnd(k, 1) - 0.5f) * (if (st.tall) 3.3f else 5.4f); val ez = 0.9f + 1.0f * rnd(k, 2); val y = 1.7f + 5.2f * u - 6.85f * u * u; val fl = 1f - u; st.put(Things.envelope, ex * u, max(0.05f, y), ez * u + 0.1f, 1.1f, 6f * fl * (rnd(k, 3) - 0.5f) + rnd(k, 4) - 0.5f, -PIF / 2 * u + 3f * fl * rnd(k, 5), (rnd(k, 6) - 0.5f) * 1.6f).also { it.tint[0] *= 0.96f } } }
        else { for (k in 0..2) box((k - 1) * (if (st.tall) 1.28f else 1.9f), 0f, 1.08f, tint[k], 0.12f * abs(sn(age * 4f + k))); for (k in 0 until 9) { val t = (age - 1.0f - 0.55f * k) / 1.1f; if (t < 0f || t > 1f) continue; val tx = (k % 3 - 1) * (if (st.tall) 1.28f else 1.9f); val sx = if (k % 2 == 0) -2.6f else 2.6f; st.put(Things.envelope, sx + (tx - sx) * t, 2.4f + 1.4f * sn(PIF * t) - 0.85f * t, 1.6f - 1.5f * t, 1f - 0.35f * t, 2f * (1f - t), 0f, 3f * (1f - t)) }
            st.put(Things.satchel, if (st.tall) 0.95f else 2.8f, 0.52f, if (st.tall) 1.15f else 0.35f, 1.0f, -0.35f); st.put(Hides.chick, if (st.tall) -0.95f else -2.8f, 0.27f + 0.14f * abs(sn(age * 5f)), if (st.tall) 1.2f else 0.4f, 1.15f, 0.35f, 0f, 0.1f * sn(age * 5f)) }
        s.lamp(0, 1.2f, 2.8f, 2.2f, 3.4f, 1.2f, 0.95f, 0.62f); trim(s)
    }
}

/** La corde à linge : une chaussette de chaque paire a disparu. */
internal class SocksOpening(st: TrailStage, party: Boolean) : Opening(st, party) {
    private var pull = 0f
    override fun look(tall: Boolean) = if (tall) Look(0f, 1.95f, 0f, 8f, 2.15f, 2.4f, 36f, 2.4f) else Look(0f, 1.62f, 0f, 8f, 3.2f, 2.0f, 34f, 2.4f)
    override fun spot() = floatArrayOf(0f, 2.35f, 0f); override val reach = 170f
    override fun act() { st.cue(Noise.ROPE) }
    override fun live(dt: Float) { if (done >= 0f) pull = 0.7f * sn(min(done, 1.9f) * PIF / 1.9f * 2f) * (1f - ss(1.2f, 1.9f, done)) }
    override fun draw(s: Shot) {
        st.land { x, z -> party && abs(z - 0.9f) < 0.6f || abs(abs(x) - 2.0f) < 0.3f && abs(z) < 0.3f }; val w = if (st.tall) 1f else 1.45f; val hy = if (st.tall) 3.35f else 2.85f; st.stretch(st.put(Gear.poles, 0f, 0f, 0f), w, (hy + 0.35f) / 4f, 1f); st.stretch(st.put(Gear.string, 0f, hy, 0f), w, 1f, 1f)
        val n = if (st.tall) 4 else 5; val step = if (st.tall) 0.98f else 1.12f
        for (k in 0 until n) { val x = (k - (n - 1) / 2f) * step + pull; val sw = 0.06f * sn(st.time * 1.4f + k) + 0.5f * pull * sn(st.time * 9f + k) * 0.3f; M4.set(m, x, hy - 0.02f + 0.015f * x * x / w, 0f, 1.12f, 0f, 0f, sw); st.on(m, Things.many(Case.SOCKS).mesh, 0f, 0.05f, 0f, 0.62f); st.on(m, Things.sock(k), 0f, -0.16f, 0f)
            if (!party && k < n - 1) { M4.set(m, x + step / 2, hy - 0.01f + 0.015f * (x + step / 2) * (x + step / 2) / w, 0f, 1.12f, 0f, 0f, 0.5f * sw); st.on(m, Things.many(Case.SOCKS).mesh, 0f, 0.05f, 0f, 0.62f) } }
        // le mille-pattes défile, une chaussette à chaque pied
        if (party) { val run = (age - 1.0f) * 0.85f - (if (st.tall) 3.2f else 4.2f); for (k in 0..6) { val x = run - k * 0.36f; val y = 0.50f + 0.09f * sn(age * 7f - k * 0.9f); if (k == 0) st.put(Things.head, x + 0.05f, y + 0.12f, 0.95f, 1f, -0.35f, 0f, 0.06f * sn(age * 7f)) else { st.put(Things.ringlet, x, y, 0.95f, 1f); for (q in intArrayOf(-1, 1)) st.put(Things.sock(k + q + 5), x, y - 0.10f, 0.95f + q * 0.20f, 0.36f, 0f, 0f, 0.45f * sn(age * 7f - k * 0.9f + (if (q > 0) 0f else PIF))) } } }
        s.lamp(0, 1.2f, 3.4f, 2.2f, 3.6f, 1.2f, 0.92f, 0.6f); trim(s)
    }
}

/** Le coffre qui rigole : on tape dessus, il se secoue de rire. */
internal class GiggleOpening(st: TrailStage, party: Boolean) : Opening(st, party) {
    private val lk = FloatArray(16)
    override fun look(tall: Boolean) = if (tall) Look(0f, 1.45f, 0f, 16f, 1.95f, 2.2f, 36f, 2.4f) else Look(0f, 1.12f, 0f, 14f, 3.0f, 1.62f, 34f, 2.4f)
    override fun spot() = floatArrayOf(0f, 0.85f, 0.7f); override val reach = 130f
    override fun act() { st.cue(Noise.CHEST) }
    override fun draw(s: Shot) {
        st.land { x, z -> hypot(x / 2.2f, z / 1.5f) < 1f }; st.put(Things.dune, 0f, 0f, 0f)
        val beat = if (party) 0f else if (done < 0f) { val c = st.time % 2.6f; TrailStage.wobble(c) } else sn(st.time * 24f) * ss(0f, 0.2f, done) * ss(3.0f, 1.4f, done); val op = if (party) TrailStage.back(ss(0.5f, 1.2f, age)) else if (done < 0f) 0.09f * abs(beat) else (0.17f + 0.03f * beat) * ss(0f, 0.3f, done) * ss(3.4f, 2.9f, done); M4.set(m, 0.02f * beat, 0.22f + 0.03f * abs(beat), 0f, 1f, 0.10f, -0.06f, 0.05f + 0.035f * beat); st.on(m, TrailProps.chest, 0f, 0f, 0f); st.on(m, TrailProps.lid, 0f, TrailProps.CHEST_H, -TrailProps.CHEST_D / 2, 1f, 0f, -1.9f * min(op, 1.1f))
        if (!party) { M4.set(m, 0.02f * beat, 0.22f, 0f, 1f, 0.10f, -0.06f, 0.05f); val peek = ss(0.1f, 0.5f, done) * ss(3.2f, 2.8f, done); if (peek > 0f) st.on(m, Hides.frog, -0.55f, 0.72f + 0.34f * peek, 0.12f, 1.5f, 0.2f * sn(st.time * 5f), 0f, 0.05f * beat); M4.mul(lk, m, FloatArray(16).also { M4.set(it, 0f, 0.50f, TrailProps.CHEST_D / 2 + 0.22f, 0.50f, 0f, 0f, 0.05f * beat) }); st.on(lk, TrailProps.lock2, 0f, 0f, 0f); st.on(lk, TrailProps.shackle, 0f, 0.69f, -0.06f); for (k in 0..1) { val x = (k - 0.5f) * TrailProps.PITCH; st.on(lk, TrailProps.drum, x, -0.11f, 0f); st.on(lk, TrailStage.bold("${3 + 4 * k}"), x, -0.11f, TrailProps.WHEEL, 0.47f, tint = 0x26304A, cast = 0f) }; val g = abs(beat); s.lamp(2, 0f, 1.4f, 0.9f, 1.6f, 1.6f * g, 1.1f * g, 0.5f * g) }
        else { val h = abs(sn(age * 3.6f)); st.put(Hides.frog, 0f, 1.35f + 1.05f * h, 0.05f, 1.75f, 0.3f * sn(age * 1.8f), 0f, 0.12f * sn(age * 3.6f)); st.put(Hides.chick, -1.45f, 0.26f + 0.16f * abs(sn(age * 5f)), 1.0f, 1.15f, 0.4f); st.put(Hides.snail, 1.40f, 0.20f, 1.1f, 1.15f, -0.4f, 0f, 0.06f * sn(age * 5f)); s.lamp(2, 0f, 1.3f, 0.2f, 1.8f, 2.6f, 1.8f, 0.8f) }
        s.lamp(0, 1.2f, 2.8f, 2.2f, 3.4f, 1.3f, 0.95f, 0.6f); trim(s, high = 4.6f)
    }
}

/** L'orgue des grenouilles : l'une d'elles chante faux. */
internal class FrogsOpening(st: TrailStage, party: Boolean) : Opening(st, party) {
    override fun look(tall: Boolean) = if (tall) Look(0f, 1.35f, 0f, 21f, 2.15f, 2.3f, 36f, 2.4f) else Look(0f, 1.02f, 0f, 20f, 3.3f, 1.75f, 34f, 2.4f)
    override fun spot() = floatArrayOf(0f, 0.6f, 0.9f); override val reach = 170f; override val wait = 2.6f; override val leave = 6.4f; private var sung = -1
    override fun live(dt: Float) { val t = if (party) age - 1f else done; if (t >= 0f && (t < 2.4f || party) && (t / 0.45f).toInt() != sung) { sung = (t / 0.45f).toInt(); st.cue(Noise.PEEP, 0.5f) } }
    override fun draw(s: Shot) {
        st.land { x, z -> hypot(x / 3.2f, z / 1.9f) < 1f || abs(x) < 1.7f && z < -0.9f }; st.stretch(st.put(Land.water, 0f, 0.03f, 0.35f, cast = 0f), 3.1f, 1f, 1.75f)
        val t = if (party) age - 1f else done; val on = t >= 0f && (t < 2.4f || party); val who = if (on) (t / 0.45f).toInt() % 4 else -1; val f = if (on) (t / 0.45f) % 1f else 0f
        for (k in 0..6) { val beat = if (on && k % 4 == who) 0.10f * sn(PIF * f) else 0f; st.put(Things.pipe(k), (k - 3) * 0.42f, beat, -0.95f) }; st.put(Things.lash, 0f, 0.55f, -0.95f)
        for (k in 0..3) { val x = (k - 1.5f) * (if (st.tall) 0.98f else 1.25f); val z = 0.55f + (if (k % 2 == 0) 0.35f else 0f); val sing = if (k == who) sn(PIF * f) else 0f; val off = k == 2 && !party; st.put(Land.pad, x, 0.065f, z, 1.05f, k * 1.7f); val g = st.put(Hides.frog, x, 0.28f + 0.28f * sing, z, 1.25f, 0f, -0.05f, if (off) 0.45f * sing * sn(st.time * 30f) else 0f); st.stretch(g, 1f + 0.16f * sing, 1f - 0.08f * sing, 1f + 0.10f * sing)
            if (sing > 0f || party) { val u = (t / 0.45f + k * 0.3f) % 1.6f; if (u < 1.2f) { val n = st.put(Things.note, x + 0.25f * sn(u * 3f + k), 0.95f + 1.1f * u, z + 0.1f, 0.75f * sn(PIF * u / 1.2f).coerceAtLeast(0.01f), 0f, 0f, if (off) 2.6f * u else 0.25f * sn(u * 5f), tint = if (off) 0xD9654B else 0xFFFFFF, cast = 0f); n.cast = 0f } }
            if (party && k == 2) st.put(Things.kazoo, x - 0.10f, 0.22f + 0.28f * sing, z + 0.40f, 0.50f, -1.1f, 0f, -0.30f) }
        s.lamp(0, 1.4f, 2.8f, 2.4f, 3.6f, 1.25f, 0.95f, 0.6f); trim(s, high = 4.6f)
    }
}

/** Le grand chêne : l'ascenseur descend tout seul, et son panier est vide. */
internal class OakOpening(st: TrailStage, party: Boolean) : Opening(st, party) {
    private val lx get() = if (st.tall) 0f else -1.7f; private var y = 3.05f
    override fun look(tall: Boolean) = if (party) (if (tall) Look(0f, 1.15f, 0.3f, 24f, 2.15f, 2.3f, 36f, 2.4f) else Look(0f, 0.95f, 0.3f, 22f, 3.2f, 1.75f, 34f, 2.4f)) else if (tall) Look(0f, 2.05f, 0f, 7f, 1.95f, 2.5f, 36f, 2.4f) else Look(-0.4f, 1.70f, 0f, 7f, 3.2f, 1.95f, 34f, 2.4f)
    /** La cloche d'appel, à côté de la porte. */
    override fun spot() = floatArrayOf(lx + 1.42f, 1.55f, 0.3f); override val reach = 130f; override val wait = 2.5f; override val leave = 6.2f
    override fun act() { st.cue(Noise.BELL); st.cue(Noise.WINCH) }
    override fun live(dt: Float) { if (done >= 0f) y = 3.05f - 2.35f * ss(0.2f, 1.7f, done) }
    override fun draw(s: Shot) {
        st.land { x, z -> party && abs(x) < 2.1f && z > -0.6f && z < 1.9f || abs(x - lx) < 1.4f && z < 0.4f }; val tx = if (party && !st.tall) -2.3f else lx; val tz = if (party) -1.9f else 0f; st.put(Gear.shaft(0, 5, false), tx, 0f, tz, 1.18f)
        if (!party) { val tip = ss(1.9f, 2.4f, done) * (1f - ss(3.6f, 4.2f, done)); st.stretch(st.put(TrailProps.rope, lx, 3.75f, 0.28f), 1f, max(0.1f, 3.75f - y - 0.28f), 1f); st.put(Gear.cabin(0), lx, y, 0.30f + 0.25f * tip, 1.42f, 0f, 0.75f * tip, 0.04f * sn(st.time * 2f)); if (done > 2.0f) for (k in 0 until 22) { val t = done - 2.0f - 0.04f * k; if (t < 0f) continue; val f = max(0.02f, y + 0.1f + 0.5f * t - 3.2f * t * t); s.bit(Shot.GRAIN, lx + (rnd(k, 1) - 0.5f) * (0.35f + 0.5f * min(t, 0.6f)), f, 0.62f + 0.5f * rnd(k, 2), 0.035f + 0.02f * rnd(k, 3), 0xD9A55E, 1f, rnd(k, 4) * 6f, 1.3f) }
            st.put(Gear.niche, lx + 1.42f, 1.62f, 0.05f, 1.0f); st.put(TrailProps.post, lx + 1.42f, -0.5f, -0.05f); M4.set(m, lx + 1.42f, 1.92f, 0.22f, 0.30f, 0f, 0f, 0.35f * TrailStage.wobble(done) + (if (done < 0f) 0.06f * sn(st.time * 3f) else 0f)); st.on(m, TrailProps.bell, 0f, 0f, 0f) }
        else { st.put(Things.cloth, 0f, 0.02f, 0.65f, if (st.tall) 0.98f else 1.15f); st.put(Things.hamper, 0f, 0.47f, 0.05f, 1.05f, 0.2f); for (k in 0..4) { val a = (k - 2) * 0.62f; st.put(Things.tart, sn(a) * 1.35f, 0.05f, 0.45f + 0.62f * cs(a), 0.95f, a) }; st.put(Things.jug, -0.85f, 0.04f, 0.15f, 1f, 0.5f)
            for (k in 0..3) { val h = 0.16f * abs(sn(age * 5f + k * 0.8f)); val x = floatArrayOf(-1.45f, 1.45f, -0.55f, 0.72f)[k]; val z = floatArrayOf(0.35f, 0.40f, 1.75f, 1.75f)[k]; st.put(listOf(Hides.chick, Hides.frog, Hides.bug, Hides.snail)[k], x, 0.27f + h, z, 1.15f, floatArrayOf(0.7f, -0.7f, 0.3f, -0.3f)[k], 0f, 0.1f * sn(age * 5f + k)) } }
        s.lamp(0, 1.2f, 3.0f, 2.4f, 3.8f, 1.25f, 0.95f, 0.6f); trim(s)
    }
}

/** La statue du musée : on la touche, elle éternue. */
internal class StatueOpening(st: TrailStage, party: Boolean) : Opening(st, party) {
    override fun look(tall: Boolean) = if (tall) Look(0f, 1.85f, 0f, 8f, 1.95f, 2.35f, 36f, 2.4f) else Look(0f, 1.60f, 0f, 8f, 3.2f, 2.0f, 34f, 2.4f)
    override fun spot() = floatArrayOf(0f, 2.0f, 0.4f); override val reach = 140f; override val wait = 2.0f; override val leave = 5.6f
    override fun act() { st.cue(Noise.PAPER) }
    private var burst = false
    override fun live(dt: Float) { if (!burst && done > 0.95f) { burst = true; st.cue(Noise.PEEP); st.cue(Noise.THUD) } }
    override fun draw(s: Shot) {
        st.land { x, z -> hypot(x, z) < (if (party) 2.7f else 1.2f) }; val gap = if (party) (if (st.tall) 0.92f else 1.35f) else 0f; val k = if (party) (if (st.tall) 0.86f else 0.94f) else 1f; st.put(Things.plinth, -gap, 0f, 0f, k)
        // elle prend son souffle, penche en arrière, et… atchoum
        val inn = if (party || done < 0f) 0f else ss(0f, 0.85f, done) * (1f - ss(0.90f, 1.0f, done)); val out = if (party || done < 0f) 0f else ss(0.90f, 1.0f, done) * ss(1.7f, 1.1f, done); val shy = if (done > 1.8f) 0.02f * sn(st.time * 20f) * ss(2.6f, 2.0f, done) else if (done < 0f && !party) 0.05f * TrailStage.wobble(st.time % 3.4f) else 0f
        M4.set(m, -gap, 1.20f * k, -0.05f, 1.02f * k, shy, -0.22f * inn + 0.34f * out, shy); val t = st.on(m, Things.statue(false), 0f, 0f, 0f); st.stretch(t, 1f - 0.03f * inn, 1f + 0.05f * inn - 0.05f * out, 1f)
        if (party) { st.on(m, Things.seams, 0f, 0f, 0f); st.put(Things.plinth, gap, 0f, 0f, k * 0.86f, 0f).also { st.stretch(it, 1f, 0.82f, 1f) }; val hop = 0.10f * abs(sn(age * 4.5f)); st.put(Things.statue(true), gap, 0.85f * k * 0.96f + hop, -0.02f, 0.95f * k, 0.12f * sn(age * 1.2f), 0f, 0.06f * sn(age * 4.5f)); st.put(Things.glue, 0f, 0.42f, 1.15f, 0.85f, 0.2f) }
        else if (done > 0.92f) for (q in 0 until 34) { val u = (done - 0.92f) / (1.1f + 0.7f * rnd(q, 1)); if (u > 1f) continue; val a = (rnd(q, 2) - 0.5f) * 1.5f; val d = 1.9f * (1f - (1f - u) * (1f - u)) * (0.5f + 0.5f * rnd(q, 3)); s.bit(if (q % 3 == 0) Shot.GRAIN else Shot.CLOUD, sn(a) * d, 2.52f + 0.7f * (rnd(q, 4) - 0.5f) * d - 0.35f * u, 0.55f + cs(a) * d * 0.9f, if (q % 3 == 0) 0.035f else 0.26f + 0.5f * u, 0xE6DAC4, 0.42f * (1f - u) * ss(0f, 0.08f, u), a, 1f, q.toFloat()) }
        s.lamp(0, 1.4f, 3.2f, 2.4f, 3.6f, 0.85f, 0.66f, 0.45f); trim(s)
    }
}

/** La bibliothèque : une ombre géante tourne les pages ; quand la lampe recule, elle rapetisse. */
internal class ShadowOpening(st: TrailStage, party: Boolean) : Opening(st, party) {
    private var far = if (party) 1f else 0f; private val bx get() = if (st.tall) -0.35f else -0.55f; private val lz get() = -0.10f + 0.55f * far; private val lampX get() = bx + 0.95f + 0.45f * far
    override fun look(tall: Boolean) = if (tall) Look(0f, 2.0f, 0f, 9f, 1.95f, 2.45f, 36f, 3.0f) else Look(0f, 1.80f, 0f, 9f, 3.3f, 1.95f, 34f, 3.0f)
    override fun spot() = floatArrayOf(lampX, 1.5f, lz); override val reach = 120f; override val wait = 2.0f; override val leave = 5.8f
    override fun act() { st.cue(Noise.CLICK) }
    override fun live(dt: Float) { if (!party) far = ss(0.1f, 1.6f, done) }
    override fun draw(s: Shot) {
        st.land { x, z -> abs(x) < 2.0f && z > -1.6f }; st.put(Things.wall, 0f, 0f, 0f); st.put(Things.table, 0f, 0f, 0.15f, 1f)
        val turn = (st.time % 2.4f) / 0.9f; val top = 1.015f; val tz = 0.35f
        // l'ombre : grande quand la lampe est tout contre la petite bête
        val k = if (party) 1.0f else (if (st.tall) 3.0f else 2.35f) * (1f - far) + far; val sx = bx - 0.30f - 0.15f * (1f - far); val sh = st.put(Things.shade, sx, 1.05f, -1.535f, k, 0f, 0f, 0.03f * sn(st.time * 1.7f), cast = 0f); sh.cast = 0f; if (turn < 1f && !party) { val a = PIF * turn; st.stretch(st.put(Things.shadePage, sx + 0.42f * k, 1.05f + 0.34f * k, -1.53f, k, 0f, 0f, a, cast = 0f), 1f, 1f, 1f) }
        st.put(Things.tome, bx + 0.10f, top, tz, 0.80f, 0.05f, if (party) 0f else 0.06f); if (turn < 1f) { M4.set(m, bx + 0.10f, top + 0.06f, tz, 0.80f, 0.05f); st.on(m, Things.page, 0f, 0.02f, 0f, 1f, 0f, 0f, PIF * ss(0f, 1f, turn)) }
        st.put(Hides.bug, bx + 0.10f, top + 0.20f + (if (party) 0.10f * abs(sn(age * 5f)) else 0.01f * sn(st.time * 3f)), tz + (if (party) 0.10f else -0.02f), if (party) 1.35f else 0.85f, 0.25f * sn(st.time * 1.1f), 0.10f)
        st.put(Things.lamp, lampX, top, lz, 0.92f); val b = st.put(Things.bulb, lampX, top, lz, 0.92f, cast = 0f); b.glow[0] = 1f; b.glow[1] = 0.78f; b.glow[2] = 0.42f; b.glow[3] = 5f; s.bit(Shot.HALO, lampX, top + 0.60f, lz + 0.1f, 1.1f, 0xFFC36A, 0.35f)
        if (party) for (q in 0..4) { val c = listOf(st.plan.joker.letter) + st.plan.suspects.map { it.letter } + "1"; val u = ((age - 1f) * 0.32f + q * 0.2f); if (age < 1f) continue; val f = u % 1f; M4.set(m, bx + 0.1f + (q - 2) * 0.55f * (0.4f + f), 1.5f + 2.1f * f, 0.45f, 1f, 0.5f * sn(age * 2f + q), 0f, 0.25f * sn(age * 1.7f + q)); st.sign(m, c[q], 0f, 0f, 0f, (0.62f * ss(0f, 0.15f, f) * ss(1f, 0.85f, f)).coerceAtLeast(0.01f), PAPERS[q], 0.12f) }
        s.dim = 0.62f; s.lamp(0, lampX, top + 0.75f, lz + 0.25f, 3.0f, 2.6f, 1.75f, 0.85f); s.lamp(2, -1.8f, 3.6f, 2.4f, 4.4f, 1.0f, 0.72f, 0.42f); trim(s)
    }
}
