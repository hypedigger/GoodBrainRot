package com.goodbrainrot.app.ui.dragon

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// ===========================================================================
// Ce que l'on voit quand le feu touche le rival : l'appel qui montre qu'on peut l'atteindre, la suie et ses ronds de fumée, les deux flammes
// qui se rencontrent dans une boule d'étincelles, la queue en feu et ses cerceaux.
// ===========================================================================
internal class WingBurnView(private val s: WingSim, private val stage: WingStage, private val b: Burn, private val q: Rival) {
    private class Hoot { var x = 0f; var y = 0f; var z = 0f; var vx = 0f; var vy = 0f; var vz = 0f; var age = 9f; var seed = 0f }
    private val rings = Array(6) { Hoot() }; private var ring = 0; private var hacked = 0; private var hack = 0f; private var clock = 0f
    private val maw = Vec(); private val tip = Vec(); private val ball = Vec(); private var wasCount = 0; private var wasWon = false; private var wasFizz = 0; private var cloud = 0f; private var glow = 0f; private var wasTail = 0f
    private val fx get() = stage.fx; private val sp get() = stage.sprites

    /** Ses gestes, avant que le corps ne prenne sa pose. */
    fun act(f: Flight, dt: Float) {
        clock += dt; hack = max(0f, hack - dt); if (b.coughs > hacked) { hacked = b.coughs; hack = 0.42f }
        // la culbute : un seul tour, vif ; le demi-tour pour nous faire face
        f.spin = if (b.kind == Burn.SOOT) TAU_F * step01(0.25f, 1.20f, b.time) else 0f
        f.about = if (b.clashing) PI.toFloat() * step01(0f, 0.55f, b.time) else if (b.kind == Burn.CLASH) PI.toFloat() * step01(0.75f, 0.15f, b.time) else if (f.about > 0f) max(0f, f.about - dt * 6f) else 0f
        if (b.clashing) { f.pitch *= 1f - min(1f, dt * 6f); f.beat = 0.8f; f.lookX = 0f; f.fire = if (b.time > 0.45f) 1f else 0f }
        if (b.kind == Burn.SOOT && b.time < 1.3f) f.beat = 1f
        if (hack > 0f) { f.fire = if (hack > 0.16f) 0.7f else 0f; f.lookY = 1.1f * sin(hack * 22f); f.shake = hack * 1.2f; if (b.kind == Burn.SOOT) f.lookX = (s.x - f.pos.x).coerceIn(-1.3f, 1.3f) } else { f.lookY = 0f; f.shake = 0f }
        if (b.kind == Burn.TRAIL) { f.beat = 1f; f.shake = 0.5f * (1f - step01(0.2f, 0.7f, b.time)) }; stage.rivalSoot = b.soot
    }

    /** Fumées, flammes, étincelles. [f] a pris sa pose. */
    fun effects(f: Flight, dt: Float) {
        f.bones.world(B.HEAD, 0f, 0.98f, -4.05f, maw); val j = f.m.joint; val e = (B.TAIL + 8) * 3; val g = e - 3
        f.bones.world(B.TAIL + 8, 2f * j[e] - j[g], 2f * j[e + 1] - j[g + 1], 2f * j[e + 2] - j[g + 2], tip)
        val h = s.heading(q.r); val fw = sin(h) * q.speed; val fz = -cos(h) * q.speed
        if (b.count > wasCount) { wasCount = b.count; if (b.kind == Burn.SOOT) { for (i in 0 until 16) puff(f.pos, 7f, 10f, fw * 0.75f, fz * 0.75f, WingFx.SOOT, 0.7f + 0.4f * fx.rnd(), 1.0f, 3.0f); stage.burst(f.pos.x, f.pos.y, f.pos.z, 34, WingFx.GOLD, 12f) } else if (b.kind == Burn.TRAIL) stage.burst(tip.x, tip.y, tip.z, 26, WingFx.EMBER, 10f) }
        if (b.open && s.r < s.stopAt) call(f)
        soot(f, fw, fz); if (b.clashing) clash(dt); fire(dt, fw, fz)
        if (b.won && !wasWon) { stage.burst(maw.x, maw.y, maw.z, 30, WingFx.GOLD, 15f); for (i in 0 until 16) puff(maw, 3f, 7f, fw, fz, WingFx.PUFF, 1.2f, 1.2f, 4f); glow = 1f }; wasWon = b.won
        // le duel perdu : une petite fumée sur nous, rien de plus
        if (b.fizzles > wasFizz) { wasFizz = b.fizzles; cloud = 0.30f }
        if (cloud > 0f) { cloud -= dt; val hs = s.heading(s.r); val d = stage.dragon; if (d != null) if (fx.rnd() < dt * 60f) puff(d.pos, 4f, 4f, sin(hs) * s.speed, -cos(hs) * s.speed, if (fx.rnd() < 0.4f) WingFx.SOOT else WingFx.PUFF, 0.5f + 0.3f * fx.rnd(), 0.8f, 2.4f) }
    }
    private fun puff(p: Vec, r: Float, v: Float, fw: Float, fz: Float, kind: Int, life: Float, a: Float, z: Float) { val t = fx.rnd() * TAU_F; val u = fx.rnd() * 2f - 1f; val c = kotlin.math.sqrt(1f - u * u); fx.add(p.x + cos(t) * c * r * 0.5f, p.y + u * r * 0.4f, p.z + sin(t) * c * r * 0.5f, cos(t) * c * v + fw, u * v * 0.6f + 1.5f, sin(t) * c * v + fz, life, a, z, kind) }

    /** On peut l'atteindre : les mêmes cercles chauds qui se referment, comme sur une lanterne ou un cerf-volant. */
    private fun call(f: Flight) {
        val on = s.aim === b.mark; val k = step01(52f, 40f, q.gap) * (if (on) 1f else 0.55f); val x = f.pos.x; val y = f.pos.y + 0.5f; val z = f.pos.z + 1.5f; val beat = 0.86f + 0.14f * sin(clock * 8f)
        sp.add(x, y, z, 8.5f, 1f, 0.60f, 0.22f, 0.16f * k * beat, 0f, Sprites.GLOW); sp.add(x, y, z, 6.6f + 0.4f * sin(clock * 6f), 1f, 0.66f, 0.26f, 0.34f * k, 0f, Sprites.HALO)
        for (i in 0..1) { val u = (clock * 0.9f + i * 0.5f) % 1f; sp.add(x, y, z, mix(12f, 6.2f, u), 1f, 0.62f, 0.22f, 0.50f * k * sin(u * PI_F), 0.15f, Sprites.HALO) }
        if (fx.rnd() < 0.5f) { val a = fx.rnd() * TAU_F; val h = s.heading(q.r); fx.add(x + cos(a) * 6f, y + sin(a) * 5f, z, sin(h) * q.speed - cos(a) * 5f, -sin(a) * 4f, -cos(h) * q.speed, 0.8f, 0.24f, 0.05f, WingFx.EMBER) }
    }
    /** Il traîne de la fumée noire, et chaque quinte de toux lâche un rond bien rond. */
    private fun soot(f: Flight, fw: Float, fz: Float) {
        if (b.soot > 0.3f && fx.rnd() < 0.16f) fx.add(f.pos.x + (fx.rnd() - 0.5f) * 4f, f.pos.y + 1.2f, f.pos.z + 3f, fw * 0.7f, 4f + 2f * fx.rnd(), fz * 0.7f, 0.9f, 0.5f, 1.7f, WingFx.SOOT)
        if (ring < hacked) { ring = hacked; val o = rings[hacked % rings.size]; o.x = maw.x; o.y = maw.y + 0.6f; o.z = maw.z; o.vx = fw * 0.80f; o.vy = 2.6f; o.vz = fz * 0.80f; o.age = 0f; o.seed = fx.rnd() * 6f }
    }
    private fun rounds(dt: Float) {
        for (o in rings) { if (o.age > 1.9f) continue; o.age += dt; o.x += o.vx * dt; o.y += o.vy * dt; o.z += o.vz * dt; val u = o.age / 1.9f; val r = 0.7f + 3.4f * (1f - (1f - u) * (1f - u)); val k = step01(0f, 0.06f, u) * step01(1f, 0.55f, u); val z = 1.15f + 0.9f * u; val c = mix(0.16f, 0.34f, u)
            for (i in 0 until 16) { val a = i * TAU_F / 16f; val w = 1f + 0.05f * sin(a * 3f + o.seed + clock * 2f); sp.add(o.x + cos(a) * r * w, o.y + sin(a) * r * w, o.z, z, c, c * 0.96f, c * 0.98f, 0.80f * k, 1f, Sprites.SMOKE, a + o.seed + clock * 0.8f, (i * 0.37f) % 1f) } }
    }
    /** Un jet de flamme d'une gueule à la boule, qui coule vers elle. */
    private fun jet(a: Vec, violet: Boolean, k: Float) {
        val n = 18; val dx = ball.x - a.x; val dy = ball.y - a.y; val dz = ball.z - a.z
        for (i in 0 until n) { val u = ((i + clock * 16f) % n) / n; val w = u * (1f - u) * 1.3f + 0.10f; val id = ((i * 7) % 17) / 17f; val j = sin(clock * 9f + i * 2.4f) * w; val l = cos(clock * 11f + i * 1.7f) * w; val z = mix(0.7f, 3.0f, u)
            if (violet) sp.add(a.x + dx * u + j, a.y + dy * u + l, a.z + dz * u, z, mix(0.44f, 0.24f, u), mix(0.18f, 0.05f, u), 1f, 0.55f * k, 0.80f, Sprites.SMOKE, clock * 3f + i, id) else sp.add(a.x + dx * u + j, a.y + dy * u + l, a.z + dz * u, z, 1f, mix(0.56f, 0.24f, u), mix(0.18f, 0.03f, u), 0.55f * k, 0.80f, Sprites.SMOKE, clock * 3f + i, id) }
        if (violet) sp.add(a.x, a.y, a.z, 2.4f, 0.60f, 0.30f, 1f, 0.30f * k, 0f, Sprites.GLOW) else sp.add(a.x, a.y, a.z, 2.4f, 1f, 0.55f, 0.20f, 0.30f * k, 0f, Sprites.GLOW)
    }
    private fun clash(dt: Float) {
        val m = stage.mouth; val his = step01(0.45f, 0.75f, b.time); val mine = step01(0.05f, 0.6f, s.fire); val u = mix(0.20f, 0.74f, b.meet); ball.set(mix(m.x, maw.x, u), mix(m.y, maw.y, u), mix(m.z, maw.z, u)); if (mine > 0.02f) jet(m, false, mine); if (his > 0.02f) jet(maw, true, his)
        val k = his * (0.35f + 0.65f * mine); if (k <= 0.02f) return; val beat = 1f + 0.12f * sin(clock * 23f)
        sp.add(ball.x, ball.y, ball.z, 7.5f * beat, 1f, 0.60f, 0.34f, 0.12f * k, 0f, Sprites.GLOW); sp.add(ball.x, ball.y, ball.z, 3.4f * beat, 1f, 0.80f, 0.50f, 0.50f * k, 0.3f, Sprites.GLOW); sp.add(ball.x, ball.y, ball.z, 4.8f, 1f, 0.82f, 0.50f, 0.45f * k, 0f, Sprites.STAR, clock * 2f)
        sp.add(ball.x, ball.y, ball.z, 4.6f, 0.80f, 0.66f, 1f, 0.50f * k, 0f, Sprites.BOLT, clock * 5f, chance((clock * 14f).toInt(), 4)); val hs = s.heading(s.r); val fw = sin(hs) * s.speed; val fz = -cos(hs) * s.speed
        for (i in 0..2) { val a = fx.rnd() * TAU_F; val v = 9f + 9f * fx.rnd(); fx.add(ball.x, ball.y, ball.z, cos(a) * v + fw, sin(a) * v + 2f, fz + (fx.rnd() - 0.5f) * 8f, 0.7f, 0.26f, 0.03f, if (i == 0) WingFx.VIOLET else if (i == 1) WingFx.GOLD else WingFx.EMBER) }
    }
    /** Le bout de sa queue flambe. */
    private fun fire(dt: Float, fw: Float, fz: Float) {
        rounds(dt); val k = b.tail; if (k < 0.02f) { wasTail = 0f; return }; val far = 1f + 0.5f * step01(25f, 90f, q.gap)
        for (i in 0..4) { val u = i / 4f; sp.add(tip.x + 0.4f * sin(clock * 9f + i * 2f), tip.y + 0.2f + 0.7f * u, tip.z + u * 1.8f, (2.6f - 1.2f * u) * k * far, 1f, 0.50f, 0.15f, 0.80f, 1f, Sprites.FLAME, 0.2f * sin(clock * 7f + i), (i * 0.29f + 0.1f) % 1f) }
        sp.add(tip.x, tip.y + 0.6f, tip.z, 6f * k * far, 1f, 0.50f, 0.18f, 0.20f * k, 0f, Sprites.GLOW)
        if (fx.rnd() < 0.35f) fx.add(tip.x, tip.y + 0.5f, tip.z, fw * 0.8f, 2f, fz * 0.8f, 0.8f, 0.5f, 1.5f, WingFx.SOOT); fx.add(tip.x, tip.y, tip.z, fw * 0.5f + (fx.rnd() - 0.5f) * 5f, 1f + 4f * fx.rnd(), fz * 0.5f, 1.0f, 0.22f, 0.04f, WingFx.EMBER)
        // elle s'éteint : un petit nuage
        if (k < wasTail && wasTail > 0.98f) for (i in 0 until 8) fx.add(tip.x, tip.y, tip.z, fw * 0.8f + (fx.rnd() - 0.5f) * 5f, 2f + 3f * fx.rnd(), fz * 0.8f, 1.2f, 0.8f, 2.8f, WingFx.PUFF); wasTail = k
    }
    private val at = FloatArray(3)
    /** Les cerceaux de flammes : un anneau de braise, et du feu tout autour. [r] : la forme des anneaux, [from] : les places gardées pour eux. */
    fun hoops(r: Row, from: Int) {
        for (i in 0 until Burn.SLOTS) {
            val o = b.flares.getOrNull(i); val d = if (o == null) 0f else o.t - s.r; if (o == null || o.state == 0 || d < -30f || (o.state == 2 && o.age > 0.6f)) { r.size(from + i, 0f); continue }
            s.route(o.t, o.x, o.y, at); val x = at[0]; val y = at[1]; val z = -at[2]; val yaw = -s.heading(o.t); val gone = o.state == 2; val born = if (gone) 1f else step01(0f, 0.30f, o.age); val k = if (gone) 1f - step01(0.1f, 0.6f, o.age) else born * step01(13f, 11f, o.age); val rad = o.r * (if (gone) 1f + 0.9f * step01(0f, 0.5f, o.age) else 0.4f + 0.6f * born); if (k < 0.02f) { r.size(from + i, 0f); continue }
            r.move(from + i, x, y, z); r.size(from + i, rad * k); r.turn(from + i, yaw, 0f, clock * 0.4f); r.tint(from + i, 0.42f, 0.17f, 0.09f); val n = 18; val c = cos(yaw); val v = sin(yaw)
            for (m in 0 until n) { val a = m * TAU_F / n + clock * 0.5f; val w = 0.92f + 0.16f * sin(clock * 8f + m * 2.1f); sp.add(x + cos(a) * rad * c, y + sin(a) * rad + 0.5f, z - cos(a) * rad * v, 2.2f * w * k * o.r / 6f, 1f, 0.46f, 0.12f, 0.85f * k, 1f, Sprites.FLAME, 0.1f * sin(clock * 6f + m), (m * 0.283f) % 1f) }
            sp.add(x, y, z, rad * 1.2f, 1f, 0.45f, 0.14f, 0.20f * k, 0f, Sprites.HALO); sp.add(x, y, z, rad * 1.9f, 1f, 0.40f, 0.10f, 0.05f * k, 0f, Sprites.GLOW)
            if (gone && o.age < 0.05f) { stage.burst(x, y, z, 22, WingFx.EMBER, 12f) }
        }
    }
}
