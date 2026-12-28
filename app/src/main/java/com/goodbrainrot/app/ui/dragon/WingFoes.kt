package com.goodbrainrot.app.ui.dragon

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

// ===========================================================================
// Ce que l'on voit du rival et de la grande créature : le vol de l'un, le poids de l'autre, la poussière, les pierres, les lanternes.
// ===========================================================================
internal class WingFoes(private val s: WingSim, private val stage: WingStage) {
    private val at = FloatArray(3); private val v = Vec(); private val dir = Vec(); private var clock = 0f; private var gone = 0f; private val from = FloatArray(3); private var wasPass = 0; private var gust = 0f
    private var rLamp: Row? = null; private var rStone: Row? = null; private var lampAt = -1; private var lampS = 1.45f; private var rIsle: Row? = null; private var isleAt = -1; private val struck = BooleanArray(8); private var bloom = 0f; private var sleep = true
    private val fx get() = stage.fx; /** Ce que le feu de l'enfant fait au rival. */ private val burn = s.rival?.let { q -> s.burn?.let { WingBurnView(s, stage, it, q) } }
    /** Ses cerceaux de flammes. */
    fun hoops(r: Row, from: Int) { burn?.hoops(r, from) }

    init {
        val d = s.duel; if (d != null) { val set = s.land.set
            if (d.foe.kind == Foe.OWL) { rIsle = set.row(WingWorks.island(1), 1300f); if (set.lampAt < 0) { isleAt = rIsle!!.n; for (l in d.lamps) set.put(rIsle!!, l.x, l.y, -l.t, 0f, ISLE, 0f, 0f, 0x8C98B0); set.isleRow = isleAt } else isleAt = set.isleRow; for (i in d.lamps.indices) rIsle!!.size(isleAt + i, ISLE) }
            lampS = if (d.foe.kind == Foe.OWL) 0.85f else 1.45f; val cup = cup(d.foe.kind); rLamp = set.row(cup, 1200f); lampAt = rLamp!!.n; if (set.lampAt < 0) { set.lampAt = set.hearths.size; for (l in d.lamps) { set.put(rLamp!!, l.x, l.y - LAMP_H, -l.t, 0f, lampS); set.fire(l.x, l.y - 0.5f, -l.t, 1.5f, lit = 0f, reach = if (d.foe.kind == Foe.OWL) 13f else 34f) }; set.lampRow = lampAt } else lampAt = set.lampRow
            for (i in d.lamps.indices) rLamp!!.size(lampAt + i, lampS); rStone = set.row(WingKit.boulder(), 900f).also { it.n = 0; for (q in d.stones) set.put(it, 0f, -500f, 0f, 0f, 0f) }
        } else { val set = s.land.set; if (set.lampAt >= 0) for (i in 0 until Giants.lamps(s.plan.foe!!.kind).size) { set.row(cup(s.plan.foe!!.kind), 1200f).size(set.lampRow + i, 0f); if (set.isleRow >= 0) set.row(WingWorks.island(1), 1300f).size(set.isleRow + i, 0f) } }
    }

    /** Les corps, avant la caméra. */
    fun move(dt: Float) {
        clock += dt; var rOn = false; var gOn = false; val q = s.rival; val f = stage.rival; if (q != null && f != null) rOn = fly(q, f, dt)
        val d = s.duel; val g = stage.giant; if (d != null && g != null) { gOn = s.r > s.stopAt - 700f; if (gOn) { g.step(d, s, dt); val set = s.land.set; for ((i, l) in d.lamps.withIndex()) { rLamp!!.move(lampAt + i, l.x, l.y - LAMP_H, -l.t); rIsle?.move(isleAt + i, l.x, l.y - LAMP_H - 1.0f, -l.t); val h = set.hearths[set.lampAt + i]; h.x = l.x; h.y = l.y - 0.5f; h.z = -l.t } } }
        stage.show(rOn, gOn)
    }
    private fun fly(q: Rival, f: Flight, dt: Float): Boolean {
        if (q.mood == Rival.Mood.WAIT) return false; val px = f.pos.x; val py = f.pos.y; val pz = f.pos.z; val d = s.duel; val k = max(dt, 1e-3f)
        if (q.mood == Rival.Mood.AWAY) { // il prend de la hauteur et fait la ronde, de bonne humeur
            if (gone == 0f) { from[0] = px; from[1] = py; from[2] = pz }; gone += dt; val feast = s.state != WingSim.State.FLY; val u = step01(0f, 7f, gone); val cx = d?.ring?.cx ?: s.plan.px(s.perchT); val ct = d?.foe?.t ?: s.perchT; val a = 0.4f + clock * 0.19f; val r = if (d != null) 150f else 60f; val tx = if (feast) s.x + sin(clock * 0.45f) * 34f else cx + sin(a) * r; val ty = if (feast) s.perchY + 21f + 4f * sin(clock * 0.8f) else (d?.foe?.y ?: s.perchY) + 112f + 7f * sin(clock * 0.6f); val tz = if (feast) -s.perchT - 46f + 16f * cos(clock * 0.45f) else -ct + cos(a) * r
            val e = 1f - kotlin.math.exp(-dt * (if (feast) 0.8f else 0.5f + 1.5f * u)); val step = 44f * dt; var mx = (tx - px) * e; var my = (ty - py) * e; var mz = (tz - pz) * e; val l = kotlin.math.sqrt(mx * mx + my * my + mz * mz); if (l > step) { val o = step / l; mx *= o; my *= o; mz *= o }; f.pos.set(px + mx, py + my, pz + mz)
        } else { s.route(q.r, q.ox, q.oy, at); f.pos.set(at[0], at[1], -at[2]) }
        val vx = (f.pos.x - px) / k; val vy = (f.pos.y - py) / k; val vz = (f.pos.z - pz) / k; val run = max(8f, kotlin.math.sqrt(vx * vx + vz * vz)); val first = gone == 0f && abs(vx) + abs(vz) > 400f
        val yaw = if (first) 0f else if (q.mood == Rival.Mood.AWAY) atan2(-vx, -vz) else -s.heading(q.r) - q.vx / 40f; while (yaw - f.yaw > PI_F) f.wrap(TAU_F); while (yaw - f.yaw < -PI_F) f.wrap(-TAU_F)
        val turn = yaw - f.yaw; f.yaw = approach(f.yaw, yaw, 4f, dt); f.pitch = approach(f.pitch, if (first) 0f else (atan2(vy, run) * 0.8f).coerceIn(-0.6f, 0.6f), 4f, dt); f.roll = approach(f.roll, (if (q.mood == Rival.Mood.AWAY) turn * 1.2f else -q.vx * 0.045f).coerceIn(-0.8f, 0.8f), 4f, dt)
        val near = abs(q.gap) < 34f && q.mood != Rival.Mood.AWAY; val dx = s.x - f.pos.x; f.lookX = approach(f.lookX, if (near && abs(q.gap) < 16f) (dx * 0.10f).coerceIn(-1f, 1f) else 0f, 4f, dt); val prey = q.prey; f.fire = if (prey != null) 1f else 0f
        f.beat = if (q.mood == Rival.Mood.COMING || q.speed > s.base + 3f) 1f else 0.42f + 0.40f * step01(-0.2f, 0.7f, sin(clock * 0.7f + 1f)); f.fold = 0f; f.joy = if (q.mood == Rival.Mood.AWAY) 0.8f else if (q.since < 2f) 0.7f else 0.2f; f.land = 0f; burn?.act(f, dt); f.step(dt)
        if (prey != null) { f.bones.world(B.HEAD, 0f, 0.98f, -4.05f, v); dir.set(prey.x - v.x, prey.y - v.y, -prey.t - v.z).unit(); for (i in 0..1) fx.add(v.x, v.y, v.z, dir.x * 56f + (fx.rnd() - 0.5f) * 5f, dir.y * 56f + (fx.rnd() - 0.5f) * 5f, dir.z * 56f - q.speed * 0.6f, 0.55f + 0.2f * fx.rnd(), 0.4f, 2.2f, WingFx.FIRE); stage.sprites.add(v.x + dir.x, v.y + dir.y, v.z + dir.z, 2.2f, 1f, 0.62f, 0.25f, 0.7f, 0f, Sprites.GLOW) }
        return true
    }

    /** Ce qui vole, brille et retombe. */
    fun effects(dt: Float) {
        val d0 = stage.dragon ?: return; val q = s.rival
        if (q != null) { if (q.passes > wasPass) { wasPass = q.passes; gust = 1f; d0.cheer(1.6f); val f = stage.rival!!; stage.burst(mix(d0.pos.x, f.pos.x, 0.5f), d0.pos.y + 1f, d0.pos.z - 3f, 26, WingFx.GOLD, 13f) }
            if (stage.rivalOn) stage.rival?.let { burn?.effects(it, dt) }
            if (gust > 0f) { gust = max(0f, gust - dt * 0.9f); val h = s.heading(s.r); for (i in 0..2) { val a = fx.rnd() * TAU_F; val r = 5f + 5f * fx.rnd(); val f = 16f + 22f * fx.rnd(); fx.add(s.x + cos(a) * r * cos(h) + sin(h) * f, s.y + sin(a) * r, -s.t - cos(h) * f + cos(a) * r * sin(h), -sin(h) * 12f, 0f, cos(h) * 12f, 0.55f, 0.5f + 0.4f * gust, 2.4f, WingFx.PUFF) } } }
        val d = s.duel ?: return; val g = stage.giant ?: return; if (!stage.giantOn) return; val set = s.land.set
        // l'éveil : la terre tombe de ses flancs, le sol tremble
        val kind = d.foe.kind; if (d.awake && d.rise < 1f && kind == Foe.OWL) { for (i in 0..2) { val a = fx.rnd() * TAU_F; val r = 30f + 40f * fx.rnd(); fx.add(g.pos.x + cos(a) * r, g.pos.y - 14f, g.pos.z + sin(a) * r, cos(a) * 14f, -9f, sin(a) * 14f, 2.2f, 3f, 12f, WingFx.PUFF) } } else if (d.awake && d.rise < 1f && kind == Foe.SERPENT) { stage.quake = max(stage.quake, 0.24f * sin(d.rise * PI_F)); for (i in 0..4) { val a = fx.rnd() * TAU_F; val r = if (i < 2) 4f + 7f * fx.rnd() else 32f + 10f * fx.rnd(); val w = 5f + 9f * fx.rnd(); fx.add(g.pos.x + cos(a) * r, g.foe.y + 0.5f, g.pos.z + sin(a) * r, cos(a) * w, 9f + 15f * fx.rnd(), sin(a) * w, 1.9f, 2.4f, 8f, WingFx.PUFF) } } else if (d.awake && d.rise < 1f) { stage.quake = max(stage.quake, 0.30f * sin(d.rise * PI_F)); for (i in 0..3) { val a = fx.rnd() * TAU_F; val r = (4.2f + 0.8f * fx.rnd()) * g.foe.scale; val x = g.pos.x + cos(a) * r; val z = g.pos.z + sin(a) * r; fx.add(x, s.land.at(x, -z) + 2f, z, cos(a) * 5f, 2f + 5f * fx.rnd(), sin(a) * 5f, 2.6f, 4f, 13f, WingFx.PUFF) } }
        // un pas
        for ((i, p) in d.stomps.withIndex()) if (p.struck && !struck[i]) { struck[i] = true; stage.quake = max(stage.quake, if (kind == Foe.TORTOISE) 0.85f else 0.45f); g.foot(p.leg, v); val y = if (kind == Foe.OWL) g.foe.y + 34f else max(s.land.at(v.x, -v.z), s.plan.water); if (kind == Foe.SERPENT) for (k in 0 until 26) fx.add(v.x + (fx.rnd() - 0.5f) * 14f, y, v.z + (fx.rnd() - 0.5f) * 14f, (fx.rnd() - 0.5f) * 14f, 14f + 20f * fx.rnd(), (fx.rnd() - 0.5f) * 14f, 1.7f, 1.6f, 5f, WingFx.PUFF); for (k in 0 until 40) { val a = k * TAU_F / 40f; val w = 9f + 12f * fx.rnd(); fx.add(v.x + cos(a) * 8f, y + 1.5f, v.z + sin(a) * 8f, cos(a) * w, 2f + 5f * fx.rnd(), sin(a) * w, 1.8f + fx.rnd(), 3f, 11f, WingFx.PUFF) } }
        if (kind != Foe.TORTOISE) for (p in d.stones) veil(p, kind); val rs = rStone!!; if (kind == Foe.TORTOISE) for ((i, p) in d.stones.withIndex()) { if (p.u < 0f || p.u > 2.15f) { rs.size(i, 0f); continue }; rs.move(i, p.x, p.y, -p.t); rs.turn(i, p.spin, p.spin * 0.7f, p.spin * 0.4f); rs.size(i, p.size * step01(0f, 0.08f, p.u)); if (p.u < 1.2f && fx.rnd() < 0.4f) fx.add(p.x, p.y - p.size, -p.t, 0f, -2f, 0f, 1.1f, 0.8f, 2.6f, WingFx.PUFF); if (p.hit && p.u < 1.1f) { for (k in 0..5) fx.add(p.x, p.y, -p.t, (fx.rnd() - 0.5f) * 12f, 5f * fx.rnd(), (fx.rnd() - 0.5f) * 12f, 0.9f, 0.8f, 2.6f, WingFx.PUFF) } }
        // le grand souffle tiède
        if (d.breath > 0.1f) { g.mouth(v); val h = s.heading(s.r); val ex = s.x - v.x; val ey = s.y - v.y; val ez = -s.t - v.z; val l = kotlin.math.sqrt(ex * ex + ey * ey + ez * ez).coerceAtLeast(1f); val w = 46f; if (fx.rnd() < 0.6f) fx.add(v.x + (fx.rnd() - 0.5f) * 6f, v.y + (fx.rnd() - 0.5f) * 3f, v.z + (fx.rnd() - 0.5f) * 6f, ex / l * w + sin(h) * 6f + (fx.rnd() - 0.5f) * 7f, ey / l * w + (fx.rnd() - 0.5f) * 7f, ez / l * w + (fx.rnd() - 0.5f) * 7f, 1.4f, 1.1f, 4.2f, WingFx.PUFF) }
        // les lanternes
        if (d.rise > 0.7f) for ((i, l) in d.lamps.withIndex()) { val h = set.hearths[set.lampAt + i]
            if (l.done) { h.lit = 1f; if (l.age < 0.05f) { stage.burst(l.x, l.y + 1f, -l.t, 46, WingFx.GOLD, 13f) } } else { val on = l === s.aim; val ex = l.x - s.x; val et = l.t - s.t; val far = kotlin.math.sqrt(ex * ex + et * et); if (l === d.next) call(l, on, far) else if (far < 230f) stage.sprites.add(l.x, l.y + 0.4f, -l.t, 3.0f, 1f, 0.72f, 0.32f, 0.26f, 0f, Sprites.HALO) } }
        // apaisée : la mousse fleurit, des lueurs montent de la carapace
        if (d.calm) { bloom = d.calmT; if (bloom < 9f) for (k in 0..2) { val a = fx.rnd() * TAU_F; val r = sqrt01(fx.rnd()) * 3.9f * g.foe.scale; val c = intArrayOf(WingFx.GOLD, WingFx.ROSE, WingFx.PETAL, WingFx.LIME)[(fx.rnd() * 3.99f).toInt()]; fx.add(g.pos.x + cos(a) * r, if (kind == Foe.TORTOISE) g.foe.y + (6.6f - 1.4f * r / (3.9f * g.foe.scale)) * g.foe.scale else if (kind == Foe.OWL) g.pos.y - 8f + 16f * fx.rnd() else g.foe.y + 3f + 24f * fx.rnd(), g.pos.z + sin(a) * r, 0f, 5f + 6f * fx.rnd(), 0f, 3f, 0.34f, 0.12f, c) }; if (bloom - dt <= 0f) { stage.flash[0] = 1f; stage.flash[1] = 0.85f; stage.flash[2] = 0.55f; stage.flash[3] = 0.35f } }
    }
    /** La prochaine lanterne appelle : une haute colonne de lumière chaude, et des cercles qui se referment sur elle ; plus vif quand le feu peut l'atteindre. */
    private fun call(l: Target, on: Boolean, far: Float) {
        val k = step01(420f, 300f, far) * (if (on) 1f else 0.72f); if (k <= 0f) return; val sp = stage.sprites; val z = -l.t; val beat = 0.88f + 0.12f * sin(clock * (if (on) 9f else 5f))
        sp.add(l.x, l.y + 15f, z, 3.0f, 1f, 0.62f, 0.24f, 0.75f * k * beat, 0.15f, Sprites.GLOW); sp.stretch(6.5f); sp.add(l.x, l.y + 0.6f, z, 6.5f, 1f, 0.66f, 0.28f, 0.60f * k * beat, 0f, Sprites.GLOW)
        for (j in 0..1) { val u = (clock * (if (on) 1.1f else 0.7f) + j * 0.5f) % 1f; sp.add(l.x, l.y + 0.4f, z, mix(10f, 3.2f, u), 1f, 0.70f, 0.28f, k * sin(u * PI_F), 0.25f, Sprites.HALO) }
        if (far < 180f && fx.rnd() < 0.6f) fx.add(l.x + (fx.rnd() - 0.5f) * 2.4f, l.y, z + (fx.rnd() - 0.5f) * 2.4f, 0f, 9f + 5f * fx.rnd(), 0f, 1.5f, 0.24f, 0.05f, WingFx.EMBER)
    }
    /** Ce qu'il faut contourner chez les deux autres : une colonne d'eau (le serpent), une boule d'orage (le harfang). */
    private fun veil(p: Stone, kind: Int) {
        if (p.u < 0f || p.u > 1.9f) return; val sp = stage.sprites; val k = step01(0f, 0.25f, p.u) * step01(1.9f, 1.35f, p.u); val z = -p.t; val w = p.size
        if (kind == Foe.SERPENT) { val g = s.plan.water; val h = max(2f, p.y - g); for (j in 0..6) { val u = j / 6f; val sway = sin(clock * 5f + j * 1.3f + p.spin) * 0.5f; sp.add(p.x + sway, g + h * u, z, w * (1.9f - 0.7f * u), 0.80f, 0.93f, 0.98f, 0.62f * k, 1f, Sprites.SMOKE, p.spin + j + clock * 0.8f, chance(j, 8)); sp.stretch(1.35f) }
            sp.add(p.x, p.y, z, w * 1.9f, 0.95f, 0.99f, 1f, 0.85f * k, 1f, Sprites.SMOKE, -p.spin - clock, 0.4f); if (fx.rnd() < 0.7f) fx.add(p.x, p.y, z, (fx.rnd() - 0.5f) * 11f, 3f + 5f * fx.rnd(), (fx.rnd() - 0.5f) * 11f, 1f, 0.5f, 1.6f, WingFx.PUFF) }
        else { val on = step01(0.55f, 1f, sin(clock * 7f + p.spin * 3f)); for (j in 0..5) { val a = p.spin + j * TAU_F / 6f; val e = if (j % 2 == 0) 0.6f else -0.5f; sp.add(p.x + cos(a) * w * 0.75f, p.y + e * w * 0.6f, z + sin(a) * w * 0.75f, w * 1.5f, 0.20f + 0.25f * on, 0.25f + 0.28f * on, 0.38f + 0.30f * on, 0.80f * k, 1f, Sprites.SMOKE, a + clock * 0.5f, chance(j, 9)) }
            sp.add(p.x, p.y, z, w * (2.0f + 1.2f * on), 0.66f, 0.82f, 1f, (0.18f + 0.55f * on) * k, 0f, Sprites.GLOW); if (on > 0.6f) sp.add(p.x, p.y, z, w * 1.7f, 0.85f, 0.93f, 1f, on * k, 0f, Sprites.BOLT, p.spin, chance((clock * 8f).toInt(), 3)) }
        if (p.hit && p.u < 1.1f) for (j in 0..5) fx.add(p.x, p.y, z, (fx.rnd() - 0.5f) * 12f, 5f * fx.rnd(), (fx.rnd() - 0.5f) * 12f, 0.9f, 0.8f, 2.6f, WingFx.PUFF)
    }
    private fun cup(kind: Int) = if (kind == Foe.OWL) WingKit.bowl() else WingKit.brazier()
    private fun sqrt01(a: Float) = kotlin.math.sqrt(a)
    private companion object { const val ISLE = 0.24f }
}
