package com.goodbrainrot.app.ui.lab

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Ce qui vit autour de la mousse : grosses bulles qui voyagent dessus et éclatent, paquets lancés en l'air, bulles qui s'envolent, gouttes du bord. */
internal class Fizz(private val foam: Foam) {
    private class Dot { var kind = 0; var x = 0f; var y = 0f; var z = 0f; var vx = 0f; var vy = 0f; var vz = 0f; var r = 0f; var t = 0f; var life = 0f; var rgb = 0; var seed = 0f; var vol = 0f }
    private val dots = Array(760) { Dot() }; private var seq = 1; private val o = FloatArray(9); private var owe = 0f; private var oweFly = 0f; private var time = 0f
    /** Bulles qui ont éclaté depuis la dernière lecture (pour le son). */
    var pops = 0
    private fun r() = rnd(seq++, 9)
    fun clear() { for (d in dots) d.kind = 0; owe = 0f; oweFly = 0f }
    private fun spare(): Dot? { for (d in dots) if (d.kind == 0) return d; return null }

    /** Un paquet lancé du cratère ; en retombant il rejoint la mousse. */
    fun toss(force: Float, vol: Float, rgb: Int) { val d = spare() ?: return; val a = r() * TAU; val out = (0.25f + 0.75f * r()) * force; d.kind = TOSS; d.x = Cone.X + sn(a) * 0.10f; d.z = Cone.Z + cs(a) * 0.10f; d.y = Cone.TOP + 0.05f; d.vx = sn(a) * out * 1.9f; d.vz = cs(a) * out * 1.9f; d.vy = (3.2f + 3.6f * r()) * force; d.r = 0.020f + 0.060f * r() * r(); d.t = 0f; d.life = 4f; d.rgb = rgb; d.seed = r(); d.vol = vol }
    /** Une bulle de savon qui part en l'air. */
    fun fly(x: Float, y: Float, z: Float, rgb: Int) { val d = spare() ?: return; d.kind = FLY; d.x = x; d.y = y; d.z = z; d.vx = (r() - 0.5f) * 0.9f; d.vz = (r() - 0.5f) * 0.6f + 0.15f; d.vy = 0.5f + 0.9f * r(); d.r = 0.034f + 0.09f * r() * r(); d.t = 0f; d.life = 1.6f + 2.6f * r(); d.rgb = rgb; d.seed = r() * 6f }
    fun drip(x: Float, y: Float, z: Float, rgb: Int, size: Float = 0.05f) { val d = spare() ?: return; d.kind = DRIP; d.x = x; d.y = y; d.z = z; d.vx = 0f; d.vy = 0f; d.vz = 0.1f; d.r = size * (0.6f + 0.7f * r()); d.t = 0f; d.life = 2f; d.rgb = rgb; d.seed = r() }

    /** [rate] : mousse qui sort (dm³ par seconde) ; [body] : tient-elle. */
    fun step(dt: Float, rate: Float, body: Float, rgb: Int) {
        time += dt; owe += dt * min(260f, foam.live * 0.045f) * (0.35f + 0.65f * body); var k = 0
        while (owe >= 1f && k++ < 24) { owe -= 1f; if (!foam.pick(r(), r(), o)) continue; val d = spare() ?: break; d.kind = SIT; d.x = o[7]; d.z = o[8]; d.r = 0.022f + 0.075f * r() * r() * r(); d.t = 0f; d.life = 0.7f + 2.6f * r(); d.rgb = rgb; d.seed = r() }
        if (owe > 4f) owe = 4f; oweFly += dt * rate * 14f * body; if (oweFly > 1f) { oweFly -= 1f; val a = r() * TAU; fly(Cone.X + sn(a) * 0.3f, Cone.TOP + 0.12f, Cone.Z + cs(a) * 0.3f, rgb) }
        for (d in dots) if (d.kind != 0) { d.t += dt; when (d.kind) {
            SIT -> { if (!foam.place(d.x, d.z, o)) d.kind = 0 else { d.x += o[7] * dt; d.z += o[8] * dt; d.r += dt * 0.004f; if (d.t > d.life) { d.kind = POP; d.t = 0f; d.x = o[0] + o[3] * d.r * 0.5f; d.y = o[1] + o[4] * d.r * 0.5f; d.z = o[2] + o[5] * d.r * 0.5f; pops++ } } }
            TOSS -> { d.vy -= 9.8f * dt * 1.15f; d.x += d.vx * dt; d.y += d.vy * dt; d.z += d.vz * dt; if (d.vy < 0f && d.y < foam.top(d.x, d.z) + d.r * 0.3f) { foam.add(d.x, d.z, max(0.10f, d.r * 2.2f), d.vol, d.rgb); d.kind = 0 } else if (d.y < -6f) d.kind = 0 }
            FLY -> { d.vx += (0.35f * sn(time * 1.3f + d.seed) - d.vx) * dt; d.vz += (0.25f * cs(time * 1.1f + d.seed) - d.vz) * dt; d.vy += (0.34f - d.vy) * dt * 0.9f; d.x += d.vx * dt; d.y += d.vy * dt; d.z += d.vz * dt; if (d.t > d.life) { d.kind = POP; d.t = 0f; pops++ } }
            DRIP -> { d.vy -= 9.8f * dt; d.y += d.vy * dt; d.z += d.vz * dt; if (d.y < -7f) d.kind = 0 }
            POP -> if (d.t > 0.12f) d.kind = 0
        } }
    }
    fun draw(s: Shot) { for (d in dots) when (d.kind) {
        SIT -> if (foam.place(d.x, d.z, o)) { val k = min(1f, d.t * 5f); val q = d.r * k; s.bit(Shot.BUBBLE, o[0] + o[3] * q * 0.45f, o[1] + o[4] * q * 0.45f, o[2] + o[5] * q * 0.45f, q, d.rgb, 1f, 0f, 1f, 1f) }
        TOSS -> s.bit(Shot.FROTH, d.x, d.y, d.z, d.r, d.rgb, 1f, d.seed * 6f + d.t * 3f, 1f + min(0.5f, 0.04f * hypot(d.vy, d.vx)) * 0.4f, d.seed)
        FLY -> { val w = 1f + 0.07f * sn(time * 9f + d.seed); s.bit(Shot.BUBBLE, d.x, d.y, d.z, d.r * min(1f, d.t * 5f) / sqrt(w), blend(0xFFFFFF, d.rgb, 0.4f), 1f, 0f, w) }
        DRIP -> s.bit(Shot.FROTH, d.x, d.y, d.z, d.r, d.rgb, 1f, 0f, 1f + min(0.6f, -d.vy * 0.07f), d.seed)
        POP -> { val k = d.t / 0.12f; s.bit(Shot.BUBBLE, d.x, d.y, d.z, d.r * (1f + 0.7f * k), 0xFFFFFF, (1f - k) * 0.8f) }
    } }
    companion object { private const val SIT = 1; private const val TOSS = 2; private const val FLY = 3; private const val DRIP = 4; private const val POP = 5 }
}
