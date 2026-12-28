package com.goodbrainrot.app.ui.boa

import com.goodbrainrot.app.ui.broom.PIF
import com.goodbrainrot.app.ui.broom.cs
import com.goodbrainrot.app.ui.broom.lerp
import com.goodbrainrot.app.ui.broom.rnd
import com.goodbrainrot.app.ui.broom.sn
import com.goodbrainrot.app.ui.broom.step01
import com.goodbrainrot.app.ui.mascot.Mascot
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.math.tan

/** La mascotte à cheval : ses gestes habituels gardent la main, le corps suit la monture. */
internal class BoaRider(val m: Mascot) {
    private val t = FloatArray(Mascot.COUNT); private val now = FloatArray(Mascot.COUNT); private var fresh = true; private var joy = 0f; private var ouch = 0f; private var air = 0f; private var turn = 0f; private var wave = 0f
    private fun mix(c: Int, v: Float, w: Float) { t[c] += (v - t[c]) * w }
    private fun arm(s: Int, x: Float, y: Float, z: Float, dx: Float, dy: Float, dz: Float, w: Float) { val o = if (s < 0) Mascot.ARM_L else Mascot.ARM_R; mix(o, x, w); mix(o + 1, y, w); mix(o + 2, z, w); mix(o + 3, dx, w); mix(o + 4, dy, w); mix(o + 5, dz, w) }
    private fun foot(s: Int, x: Float, y: Float, z: Float, p: Float) { val o = if (s < 0) Mascot.FOOT_L else Mascot.FOOT_R; mix(o, x, 1f); mix(o + 1, y, 1f); mix(o + 2, z, 1f); mix(o + 3, p, 1f) }
    fun cheer() { joy = 1f }
    fun update(dt: Float, time: Float, spin: Float, dizzy: Boolean, hop: Float, face: Float) {
        m.walk = 0f; m.update(dt); fun go(a: Float, b: Float, k: Float) = a + (b - a) * (1f - exp(-dt * k))
        joy = max(0f, joy - dt * 1.1f); ouch = go(ouch, if (dizzy) 1f else 0f, 12f); air = go(air, step01(0.2f, 0.9f, hop), 14f); turn = go(turn, spin.coerceIn(-3f, 3f) / 3f, 7f); wave += dt
        val q = m.cur; for (c in 0 until Mascot.COUNT) t[c] = q[c]; val j = step01(0f, 0.35f, joy); val b = sn(time * 6.5f)
        mix(Mascot.SQUASH, 0.99f + 0.018f * b + 0.07f * j * abs(sn(joy * 14f)), 1f); mix(Mascot.PITCH, lerp(0.14f, -0.34f, face), 1f); mix(Mascot.ROLL, -0.26f * turn + 0.03f * b, 1f); mix(Mascot.TWIST, 0.18f * turn, 1f); mix(Mascot.LEAN, -0.10f * turn, 1f); mix(Mascot.BODY_X, 0f, 1f); mix(Mascot.YAW, 0f, 1f)
        for (s in intArrayOf(-1, 1)) foot(s, 0.66f, 0.02f - 0.10f * b * 0.3f, 0.34f, -0.1f)
        // une main tient l'encolure, l'autre salue ; les deux en l'air pour un fruit
        val up = 0.5f + 0.5f * sn(time * 0.55f + 1f); arm(1, 1.16f, 0.02f, 0.60f, 0.10f, -0.15f, 0.98f, 1f); arm(-1, 1.10f, lerp(0.02f, 0.52f, step01(0.35f, 0.65f, up)) + 0.05f * b, lerp(0.60f, 0.12f, step01(0.35f, 0.65f, up)), 0.25f, lerp(-0.1f, 0.95f, step01(0.35f, 0.65f, up)), lerp(0.95f, 0.1f, step01(0.35f, 0.65f, up)), 1f)
        val h = max(j, air); if (h > 0.01f) for (s in intArrayOf(-1, 1)) arm(s, 1.16f, 0.58f + 0.08f * sn(time * 17f + s), 0.12f, 0.35f, 0.92f, 0.08f, h)
        if (ouch > 0.01f) { val w = sn(time * 15f); mix(Mascot.ROLL, 0.16f * w, ouch); mix(Mascot.PITCH, 0.30f, ouch); for (s in intArrayOf(-1, 1)) arm(s, 1.30f, 0.20f + 0.15f * w * s, 0.45f, 0.5f, 0.6f, 0.5f, ouch) }
        mix(Mascot.M_OPEN, 0.45f + 0.35f * j, 0.8f); mix(Mascot.M_WIDE, 0.2f, 0.8f); mix(Mascot.CHEEK, 0.7f, 0.8f)
        val e = if (fresh) 1f else 1f - exp(-dt * 20f); fresh = false; for (c in 0 until Mascot.COUNT) { now[c] += (t[c] - now[c]) * e; q[c] = now[c] }
    }
}

/** Le metteur en scène : de la partie ([sim]) à l'image ([shot]) — le corps, la tête, la caméra, les traces, les éclats. */
internal class BoaStage(var sim: BoaSim, scene: BoaScene) {
    val shot = BoaShot()
    var scene = scene; set(v) { field = v; shot.wear(v.place) }
    init { shot.wear(scene.place) }
    /** Le portail : 0 fermé, 1 ouvert ; [lure] : ce qui montre le chemin quand il vient de s'ouvrir. */
    private var gate = 0f; private var lure = 0f
    val hero = BoaRider(Mascot()); var time = 0f; private val g get() = sim.garden
    private class Bit(val kind: Int, var x: Float, var y: Float, var z: Float, var vx: Float, var vy: Float, var vz: Float, val life: Float, val size: Float, val rgb: Int, val seed: Float) { var age = 0f }
    private class Leaf(val i: Int) { var x = 0f; var y = -1f; var z = 0f; var rest = 0f; var turn = 0f }
    private val bits = ArrayList<Bit>(); private val leaves = List(9) { Leaf(it) }; private val dice = java.util.Random(5)
    private var cx = 0f; private var cz = 0f; private var wide = 1f; private var cut = true; private var lead = 0f; private var leadZ = 0f; private var shake = 0f; private var jawUp = 0f; private var jawLow = 0f; private var chew = 0f; private var blink = 0f; private var nextBlink = 2f; private var gx = 0f; private var gy = 0f; private var yaw = 0f; private var seat = SEAT; private var tongue = 0f; private var nextTongue = 1.2f; private var clock = 0f; private var endX = 0f; private var endZ = 0f
    private var mark = -1f; private var tailMark = -1f; private val lastA = FloatArray(6); private val lastB = FloatArray(6); private val o4 = FloatArray(4)

    fun reset() { cut = true; gate = if (sim.coming) 1f else 0f; lure = 0f; bits.clear(); mark = -1f; tailMark = -1f; clock = 0f; for (l in leaves) l.y = -1f }
    private fun r() = dice.nextFloat() * 2f - 1f
    private fun bit(k: Int, x: Float, y: Float, z: Float, v: Float, up: Float, life: Float, size: Float, rgb: Int) { if (bits.size < 260) bits.add(Bit(k, x, y, z, r() * v, up * (0.5f + 0.5f * dice.nextFloat()), r() * v, life * (0.7f + 0.6f * dice.nextFloat()), size * (0.7f + 0.6f * dice.nextFloat()), rgb, dice.nextFloat())) }

    fun show(e: BoaSim.Ev, x: Float, z: Float) { when (e) {
        BoaSim.Ev.BITE -> { chew = 1f; hero.cheer(); repeat(14) { bit(BoaShot.DROP, x, 0.45f, z, 2.6f, 4.2f, 0.65f, 0.055f, if (it % 3 == 0) 0xF6A04A else 0xE67A20) }; repeat(4) { bit(BoaShot.PUFF, x, 0.1f, z, 0.9f, 0.5f, 0.8f, 0.38f, puff) } }
        // (le gaz du dîner : seulement quand BrainRot est en zombie)
        BoaSim.Ev.FART -> if (hero.m.undead) { repeat(11) { bit(BoaShot.PUFF, x, 0.25f, z, 1.1f, 1.0f, 1.25f, 0.42f, if (it % 2 == 0) 0xB9B06A else 0x9FA45A) }; repeat(8) { bit(BoaShot.DROP, x, 0.1f, z, 2.0f, 2.4f, 0.5f, 0.030f, 0xB59F80) } }
        BoaSim.Ev.BONK -> { shake = 1f; repeat(7) { bit(BoaShot.PUFF, x, 0.3f, z, 1.6f, 0.8f, 0.8f, 0.45f, puff) }; repeat(10) { bit(BoaShot.DROP, x, 0.2f, z, 2.6f, 3.2f, 0.6f, 0.035f, if (scene.place.snow > 0f) 0xD8E0EA else 0x8F7F68) } }
        BoaSim.Ev.KNOT -> { shake = 1.4f; repeat(12) { bit(BoaShot.PUFF, x, 0.3f, z, 2.0f, 1.0f, 1.0f, 0.55f, puff) } }
        BoaSim.Ev.HOP -> repeat(6) { bit(BoaShot.PUFF, x, 0.1f, z, 1.4f, 0.5f, 0.7f, 0.36f, puff) }
        BoaSim.Ev.GATE -> repeat(16) { bit(BoaShot.PUFF, x + r() * 1.1f, 0.2f, z + 0.3f, 1.2f, 0.7f, 1.1f, 0.42f, puff) }
        BoaSim.Ev.LEAVE -> hero.cheer()
        else -> {} } }
    /** La poussière que soulève le boa : du sable, ou de la neige. */
    private val puff get() = if (scene.place.snow > 0f) 0xE4EAF2 else 0xB9A488

    fun step(dt: Float) {
        time += dt; clock += dt; val s = sim; hero.update(dt, time, s.spin, s.dizzy > 0f || s.over, s.air, step01(-0.2f, 0.7f, sn(s.head + yaw))); shake = max(0f, shake - dt * 3f)
        var i = 0; while (i < bits.size) { val b = bits[i]; b.age += dt; if (b.age > b.life) { bits.removeAt(i); continue }; if (b.kind == BoaShot.PUFF) { val k = exp(-dt * 2.2f); b.vx *= k; b.vz *= k; b.vy *= k } else { b.vy -= 13f * dt; if (b.y < b.size) { b.y = b.size; b.vy = -b.vy * 0.35f; b.vx *= 0.5f; b.vz *= 0.5f } }; b.x += b.vx * dt; b.y += b.vy * dt; b.z += b.vz * dt; i++ }
        // la gueule : elle s'ouvre devant un fruit, claque, mâche un peu
        fun go(a: Float, b: Float, k: Float) = a + (b - a) * (1f - exp(-dt * k))
        chew = max(0f, chew - dt * 2.4f); val c = if (chew > 0f) 0.30f * abs(sn(chew * 9f)) * chew else 0f; val open = if (chew > 0.75f) 0f else s.hungry; jawUp = go(jawUp, 0.50f * open + c * 0.5f, 24f); jawLow = go(jawLow, 0.36f * open + c, 24f)
        nextBlink -= dt; if (nextBlink < 0f) nextBlink = 1.8f + 2.6f * dice.nextFloat(); val bl = if (nextBlink < 0.16f) sn(PIF * nextBlink / 0.16f) else 0f; blink = if (s.dizzy > 0f) 0.45f + 0.25f * sn(time * 20f) else max(bl, if (s.over) 0.5f else 0f)
        nextTongue -= dt; if (nextTongue < 0f) { nextTongue = 1.6f + 2.4f * dice.nextFloat(); tongue = 1f; if (jawLow < 0.12f && s.dizzy <= 0f && !s.over) s.heard(BoaSim.Ev.TONGUE, s.x, s.z) }; tongue = max(0f, tongue - dt * 1.7f)
        // le regard : le fruit le plus proche, sinon là où va la route
        val co = cs(s.head); val si = sn(s.head); var tx = 0.55f * (s.spin / 3f).coerceIn(-1f, 1f); var ty = 0.30f; var near = 6.5f; for (f in s.fruits) if (f.gulp < 0f) { val dx = f.x - s.x; val dz = f.z - s.z; val d = hypot(dx, dz); val fr = dx * co + dz * si; if (d < near && fr > -0.3f * d) { near = d; tx = (-dx * si + dz * co) / d * 0.9f; ty = lerp(-0.05f, 0.35f, step01(1f, 6f, d)) } }
        if (s.dizzy > 0f) { tx = 0.6f * cs(time * 13f); ty = 0.3f + 0.5f * sn(time * 13f) }; gx = go(gx, tx, 11f); gy = go(gy, ty, 11f)
        if (scene.place.fall != null) for (l in leaves) drift(l, dt)
        val to = if (s.open || s.coming) 1f else 0f; gate += (to - gate) * (1f - exp(-dt * (if (to > gate) 2.6f else 3.5f))); lure += ((if (s.open && s.leaving < 0f && !s.over) 1f else 0f) - lure) * (1f - exp(-dt * 4f))
    }
    private fun drift(l: Leaf, dt: Float) {
        if (l.y < -0.5f) { l.x = cx + r() * 10f; l.z = cz + r() * 7f; l.y = if (cut) 6f * dice.nextFloat() else 6f + 3f * dice.nextFloat(); l.rest = 0f; l.turn = r() * 3f }
        if (l.y > 0.05f) { l.y -= dt * (0.55f + 0.25f * sn(time * 2.1f + l.i)); l.x += dt * (0.55f + 0.7f * sn(time * 1.3f + l.i * 2f)); l.z += dt * (0.2f + 0.5f * cs(time * 1.1f + l.i)); l.turn += dt * 0.9f } else { l.y = 0.045f; l.rest += dt; if (l.rest > 6f) l.y = -1f }
    }

    /** Le cadre : la tête, un peu en avant ; il recule quand le boa s'allonge. [asp] : largeur sur hauteur ; [ui] : part du bas prise par le doigt. */
    private fun frame(dt: Float, asp: Float) {
        val s = sim; val want = 1f + 0.34f * step01(11f, 46f, s.len); if (!s.over) wide = if (cut) want else wide + (want - wide) * (1f - exp(-dt * 0.8f)); val tall = asp < 1f; val fov = 32f; val t = tan(fov * PIF / 360f)
        // debout : 8,4 de large ; couché : 9,6 de haut
        val d0 = (if (tall) lerp(7.4f, 10f, step01(0.5f, 0.8f, asp)) / (2f * t * asp) else max(8.0f, 13.5f / asp) / (2f * t));
        if (s.over && s.knot > 0.6f) { var a = 99f; var b = -99f; var c = 99f; var e = -99f; var q = 0f; while (q < s.len) { val x = s.path.x(s.path.far - q); val z = s.path.z(s.path.far - q); a = min(a, x); b = max(b, x); c = min(c, z); e = max(e, z); q += 0.5f }; endX = (a + b) / 2f; endZ = (c + e) / 2f; val fit = max((b - a + 3f) / (2f * d0 * t * asp), (e - c + 4f) * 0.84f / (2f * d0 * t)); wide += (fit.coerceIn(wide, 2.1f) - wide) * (1f - exp(-dt * 1.4f)) }; val d = d0 * wide; val pitch = (if (tall) 60f else 56f) * PIF / 180f
        val hw = d * t * asp; val hz = d * t / sn(pitch); val lx = cs(s.head) * 1.5f; val lz = sn(s.head) * 1.5f; val k = if (cut) 1f else 1f - exp(-dt * 1.6f); lead += (lx - lead) * k; leadZ += (lz - leadZ) * k
        fun hold(v: Float, a: Float, b: Float, h: Float): Float { val m = h - 1.5f; return if (b - a <= 2f * m) (a + b) / 2f else v.coerceIn(a + m, b - m) }
        val show = s.over && s.knot > 0.6f; val tx = hold(if (show) endX else s.x + lead, g.x0, g.x1, hw); val by = if (s.open || s.coming) 1.5f * step01(9f, 4f, hypot(s.x - g.gate, s.z - g.z0)) else 0f; val tz = hold(if (show) endZ else s.z + leadZ, g.z0 - by, g.z1, hz); val q = if (cut) 1f else 1f - exp(-dt * (if (show) 1.6f else 3.6f)); cx += (tx - cx) * q; cz += (tz - cz) * q; val f = shot; val sx = shake * shake * 0.10f * sn(time * 47f); val sz = shake * shake * 0.10f * cs(time * 39f)
        f.fov = fov; f.look[0] = cx + sx; f.look[1] = 0.2f; f.look[2] = cz + sz; f.eye[0] = cx + sx; f.eye[1] = 0.2f + d * sn(pitch); f.eye[2] = cz + d * cs(pitch) + sz; val far = hypot(hw * 1.12f, hz * 1.12f); f.shR = min(far + 0.8f, 20f); f.shAt[0] = cx; f.shAt[2] = cz - 0.3f; cut = false
    }

    /** Place, cap et rayon du corps à [s] de la tête, dans [o4] : x, y, z, cap ; renvoie la montée. */
    private fun at(s: Float, up: Float): Float {
        val p = sim.path; val q = p.far - s; val a = max(0f, s - 0.14f); val b = s + 0.14f; val hx = p.x(p.far - a) - p.x(p.far - b); val hz = p.z(p.far - a) - p.z(p.far - b); o4[0] = p.x(q); o4[2] = p.z(q); o4[3] = atan2(hz, hx)
        val y0 = sim.lift(q); val y1 = sim.lift(q + 0.12f); val y2 = sim.lift(q - 0.12f); val breath = 1f + 0.012f * sn(time * 2.2f - s * 0.5f); val rr = (sim.radius(s) * breath + sim.swell(s)); o4[1] = rr * 0.80f - 0.02f + y0 + up * step01(1.25f, 0.1f, s); return atan2((y1 - y2), 0.24f) + (if (up > 0f) -up * 0.25f * step01(1.25f, 0.4f, s) * step01(0f, 0.4f, s) else 0f)
    }

    fun fill(dt: Float, asp: Float) {
        val f = shot; val s = sim; f.clear(); f.time = time; frame(dt, asp); val p = f.path; val row = BoaShaders.RINGS * 4; val up = 0.34f * step01(0f, 0.35f, s.knot) + 0.10f * s.hungry + 0.02f + 0.02f * sn(time * 2.2f)
        // ---- le corps
        val s0 = BoaHead.BACK - 0.04f; val long = s.shown; val n = min(BoaShaders.RINGS, ((long - s0) / 0.115f).toInt() + 2); val ds = (long - s0) / (n - 1); f.rings = n; var u = s0 / BoaHead.R; var pr = 0f; val breath = { q: Float -> 1f + 0.012f * sn(time * 2.2f - q * 0.5f) }
        for (i in 0 until n) { val q = s0 + i * ds; val pitch = at(q, up); val o = i * 4; val base = s.radius(q); val sw = s.swell(q); val r = base * breath(q) + sw; if (i > 0) u += ds * 2f / (base + pr); pr = base; val e = 0.05f; val dr = (s.radius(q - e) + s.swell(q - e) - s.radius(min(s.len, q + e)) - s.swell(q + e)) / (2f * e)
            p[o] = o4[0]; p[o + 1] = o4[1]; p[o + 2] = o4[2]; p[o + 3] = r; p[row + o] = o4[3]; p[row + o + 1] = pitch; p[row + o + 2] = u; p[row + o + 3] = dr.coerceIn(-1.5f, 1.5f) }
        // ---- le cou et la tête
        for (i in 0 until BoaShaders.NECK) { val q = i * BoaShaders.NECK_DS; val pitch = at(q, up); val o = row * 2 + i * 4; p[o] = o4[0]; p[o + 1] = o4[1]; p[o + 2] = o4[2]; p[o + 3] = breath(q) + s.swell(q) / BoaHead.R; p[row + o] = o4[3]; p[row + o + 1] = pitch; p[row + o + 2] = q / BoaHead.R; p[row + o + 3] = 0f }
        f.jaw[0] = jawUp; f.jaw[1] = jawLow; run { val co = cs(s.head); val si = sn(s.head); var ex = f.eye[0] - s.x; var ey = f.eye[1]; var ez = f.eye[2] - s.z; val l = sqrt(ex * ex + ey * ey + ez * ez); ex /= l; ey /= l; ez /= l; val cx = -ex * si + ez * co; val cz = ex * co + ez * si
            // le regard, ramené un peu vers l'enfant : on voit toujours où il regarde
            for (k in 0..1) { f.gaze[k * 4] = cx * 0.72f + gx * 0.95f + (if (k == 0) -0.10f else 0.10f); f.gaze[k * 4 + 1] = ey * 0.72f + gy * 0.4f + 0.10f; f.gaze[k * 4 + 2] = cz * 0.72f + 0.42f } }; f.lid[0] = blink; f.lid[1] = lerp(0.50f, 0.57f, s.hungry)
        // ---- la langue
        at(0f, up); val hy = o4[3]; val hx = o4[0]; val hh = o4[1]; val hz = o4[2]; if (tongue > 0f && jawLow < 0.12f) { val e = sn(PIF * tongue); val w = 0.10f * sn(time * 42f) * e; val a = PIF / 2f - hy; f.put(BoaProps.tongue, hx + cs(hy) * (0.70f + 0.42f * e), hh - 0.10f + w * 0.5f, hz + sn(hy) * (0.70f + 0.42f * e), 0.62f, sn(w) * cs(a / 2f), sn(a / 2f), -sn(w) * sn(a / 2f), cs(a / 2f)) }
        // ---- les fruits
        for ((i, q) in s.fruits.withIndex()) { var x = q.x; var z = q.z; var y = -0.025f; val b = min(1f, q.age * 3.2f); var k = q.size * step01(0f, 1f, b); val st = 1f + 0.16f * exp(-q.age * 5f) * sn(q.age * 17f);   // il pousse sur place, assis dans le sable
             if (q.gulp >= 0f) { val t = min(1f, q.gulp * 1.25f); x = lerp(x, hx + cs(hy) * 0.30f, t); z = lerp(z, hz + sn(hy) * 0.30f, t); y = lerp(-0.025f, hh - 0.22f, t); k *= 1f - 0.45f * t; if (q.gulp > 0.8f) continue }; val tl = 0.03f * sn(time * 1.6f + i * 2.1f); f.put(BoaProps.kaki, x, y, z, k, sn(tl) * cs(q.turn / 2f), sn(q.turn / 2f), -sn(tl) * sn(q.turn / 2f), cs(q.turn / 2f), 0xFFFFFF, st) }
        scene.place.fall?.let { kind -> val tints = scene.place.tints; val big = if (kind === BoaProps.petal) 0.22f else if (kind === BoaProps.blade) 0.46f else 0.36f; for (l in leaves) if (l.y > -0.5f) { val a = l.turn; val t = if (l.y > 0.05f) 0.5f * sn(time * 1.7f + l.i) else 0.05f; val c = cs(t / 2f); val d = sn(t / 2f); val k = if (l.y <= 0.05f) step01(6f, 5f, l.rest) else 1f; f.put(kind, l.x, l.y, l.z, big * k, d * cs(a / 2f), c * sn(a / 2f), -d * sn(a / 2f), c * cs(a / 2f), tints[l.i % tints.size], 1f, l.i * 0.13f) } }
        for (l in scene.lamps) f.lamp(l[0], l[1], l[2], l[3] * (0.94f + 0.06f * sn(time * 7f + l[0]) * sn(time * 4.3f + l[1]))); doorway(); air()
        rider(hy); marks()
        // ---- ronds pour l'ombre proche : (x, z, force, largeur ; 0 : celle du corps)
        for (q in s.fruits) if (q.gulp < 0f && f.nn < BoaShot.NEAR) { val o = f.nn++ * 4; val k = q.size * step01(0f, 1f, min(1f, q.age * 3.2f)); f.near[o] = q.x; f.near[o + 1] = q.z; f.near[o + 2] = 1.5f * k; f.near[o + 3] = 1.05f * max(0.1f, k) }
        var q = -0.5f; while (q < long && f.nn < BoaShot.NEAR) { val o = f.nn++ * 4; val b = max(0f, q); val far = s.path.far - b; f.near[o] = s.path.x(far) + (if (q < 0f) cs(s.head) * -q else 0f); f.near[o + 1] = s.path.z(far) + (if (q < 0f) sn(s.head) * -q else 0f); f.near[o + 2] = (s.radius(b) / BoaSim.THICK) * (1f - min(1f, s.lift(far) * 0.75f)); f.near[o + 3] = 0f; q += 0.34f }
        for (b in bits) { val t = b.age / b.life; if (b.kind == BoaShot.PUFF) f.spark(b.kind, b.x, b.y, b.z, b.size * (0.55f + 1.5f * sqrt(t)), b.rgb, 0.60f * (1f - t) * (1f - t), b.seed * 6f, 1f, b.seed) else f.spark(b.kind, b.x, b.y, b.z, b.size, b.rgb, min(1f, (1f - t) * 3f)) }
        if (s.dizzy > 0f || s.over) for (i in 0..4) { val a = time * 5f + i * 1.2566f; f.spark(BoaShot.STAR, hx + cs(a) * 0.72f, hh + 0.85f, hz + sn(a) * 0.72f, 0.15f, 0xFFC93C, 1f, a) }
    }

    /** Le portail : ses deux vantaux, ses lanternes qui s'allument, et des lueurs qui y mènent quand il est ouvert. */
    private fun doorway() {
        val f = shot; val x = g.gate; val z = g.z0 - 0.25f; val a = 1.72f * gate * gate * (3f - 2f * gate)
        f.put(BoaProps.door, x - 0.93f, 0f, z, 1f, 0f, sn(a / 2f), 0f, cs(a / 2f)); val b = PIF - a; f.put(BoaProps.door, x + 0.93f, 0f, z, 1f, 0f, sn(b / 2f), 0f, cs(b / 2f))
        val lit = max(gate, if (scene.place.lit) 0.8f else 0f) * (0.95f + 0.05f * sn(time * 6f)); for (s in intArrayOf(-1, 1)) { val w = 0.05f * sn(time * 1.3f + s); f.put(BoaProps.paper, x + s * 1.38f, 2.50f, z + 0.72f, 1.05f, 0f, 0f, sn(w / 2f), cs(w / 2f), glow = 0.40f * lit); f.spark(BoaShot.HALO, x + s * 1.38f, 2.02f, z + 0.76f, 1.15f, 0xFF9A48, 0.42f * lit) }
        f.lamp(x, z + 1.0f, 4.6f, 0.95f * lit); for (q in scene.flames) { f.put(BoaProps.flame, q[0], q[1], q[2], 1f, 0f, sn(q[3] / 2f), 0f, cs(q[3] / 2f), glow = 1.25f); f.spark(BoaShot.HALO, q[0], q[1], q[2], 1.5f, 0xFF9C46, 0.40f) }
        if (lure > 0.01f) { val s = sim; val dx = x - s.x; val dz = g.z0 + 0.4f - s.z; val l = hypot(dx, dz); val n = min(16, (l / 0.62f).toInt()); for (i in 2 until n) { val t = i * 0.62f / l; val k = 0.35f + 0.65f * step01(0.1f, 1f, sn(time * 5.5f - i * 0.62f)); f.spark(BoaShot.HALO, s.x + dx * t, 0.16f, s.z + dz * t, 0.30f + 0.10f * k, 0xFFC860, 0.95f * k * lure * step01(0f, 0.12f, t)) } }
    }
    /** Ce qui flotte dans l'air : flocons, lucioles. */
    private fun air() {
        val f = shot; val p = scene.place; fun wrap(v: Float, m: Float): Float { val a = v % m; return if (a < 0f) a + m else a }
        for (i in 0 until p.flakes) { val y = wrap(9f * rnd(i, 81) - time * (0.85f + 0.5f * rnd(i, 82)), 8f); val w = 15f; val d = 13f; val x = cx - w / 2f + wrap(w * rnd(i, 83) + time * 0.35f + 0.35f * sn(time * 0.9f + i) - cx, w); val z = cz - d / 2f + wrap(d * rnd(i, 84) + 0.3f * cs(time * 0.7f + i * 2f) - cz, d); f.spark(BoaShot.FLAKE, x, y, z, 0.035f + 0.035f * rnd(i, 85), 0xF8FBFF, 0.95f * step01(0f, 0.5f, y) * step01(8f, 6.5f, y)) }
        for (i in 0 until p.flies) { val a = time * (0.16f + 0.10f * rnd(i, 91)) + 6.28f * rnd(i, 92); val x = lerp(g.x0 + 2f, g.x1 - 2f, rnd(i, 93)) + 1.6f * sn(a) + 0.4f * sn(a * 3.7f); val z = lerp(g.z0 + 2f, g.z1 - 2f, rnd(i, 94)) + 1.3f * cs(a * 1.2f) + 0.4f * cs(a * 3.1f); val k = step01(-0.2f, 0.9f, sn(time * (0.9f + 0.5f * rnd(i, 95)) + i * 2.1f)); f.spark(BoaShot.HALO, x, 0.9f + 0.5f * sn(a * 2.3f), z, 0.34f, 0xC8F060, 0.95f * k); f.spark(BoaShot.HALO, x, 0.9f + 0.5f * sn(a * 2.3f), z, 0.09f, 0xFFFFD0, 1.0f * k) }
    }

    /** La mascotte sur l'encolure, tournée un peu vers l'enfant. */
    private fun rider(hy: Float) {
        val back = step01(0.15f, 0.85f, -sn(sim.head)); seat += (lerp(SEAT, 1.95f, back) - seat) * 0.05f; val f = shot; val pitch = at(seat, 0f); val a = o4[3]; val dh = BoaSim.wrap(PIF / 2f - a); val want = dh.coerceIn(-1.25f, 1.25f) * 0.72f * step01(PIF, 2.2f, abs(dh)); yaw += (want - yaw) * 0.06f; val y = a + yaw; val r = sim.radius(seat) + sim.swell(seat); val k = f.heroS; val m = f.heroM
        val cp = cs(pitch); val sp = sn(pitch); val fx = cs(y) * cp; val fy = sp; val fz = sn(y) * cp; val ux = -cs(y) * sp; val uy = cp; val uz = -sn(y) * sp; val rx = uy * fz - uz * fy; val ry = uz * fx - ux * fz; val rz = ux * fy - uy * fx
        m[0] = rx * k; m[1] = ry * k; m[2] = rz * k; m[3] = 0f; m[4] = ux * k; m[5] = uy * k; m[6] = uz * k; m[7] = 0f; m[8] = fx * k; m[9] = fy * k; m[10] = fz * k; m[11] = 0f; m[12] = o4[0]; m[13] = o4[1] + r * SIT; m[14] = o4[2]; m[15] = 1f; f.hero = hero.m; f.see[0] = lerp(o4[0], sim.x, 0.45f); f.see[1] = 0.9f; f.see[2] = lerp(o4[2], sim.z, 0.45f)
    }

    // ------------------------------------------------------------------ les traces
    private fun marks() { val p = sim.path; if (mark < 0f) { shot.wipe = true; mark = max(0f, p.far - sim.len); tailMark = mark; section(mark, lastA); section(mark, lastB) }
        mark = rake(mark, p.far - 0.45f, lastA); tailMark = rake(tailMark, p.far - sim.len, lastB) }
    private fun section(q: Float, o: FloatArray) { val p = sim.path; val hx = p.x(q + 0.12f) - p.x(q - 0.12f); val hz = p.z(q + 0.12f) - p.z(q - 0.12f); val l = max(1e-5f, hypot(hx, hz)); o[0] = p.x(q); o[1] = p.z(q); o[2] = -hz / l; o[3] = hx / l; o[4] = if (sim.lift(q) > 0.12f) 0f else 1f }
    private fun rake(from: Float, to: Float, last: FloatArray): Float { var q = from; val d = 0.10f; val f = shot; val c = FloatArray(6)
        while (q + d <= to) { if (f.nr >= BoaShot.RAKE) break; q += d; section(q, c); val o = f.nr++ * 32; for (e in 0..1) { val s = if (e == 0) last else c; for (k in 0..1) { val x = if (k == 0) -1f else 1f; val i = o + (e * 2 + k) * 8; f.rake[i] = s[0] + s[2] * x * HALF; f.rake[i + 1] = s[1] + s[3] * x * HALF; f.rake[i + 2] = x; f.rake[i + 3] = 0f; f.rake[i + 4] = s[2]; f.rake[i + 5] = s[3]; f.rake[i + 6] = s[4]; f.rake[i + 7] = 0f } }; c.copyInto(last) }
        return q }

    /** Point du sol sous un point de l'écran (-1..1, y vers le haut) : pour le doigt et les essais. */
    fun ground(sx: Float, sy: Float, asp: Float, out: FloatArray) { val f = shot; val t = tan(f.fov * PIF / 360f); val dx = f.look[0] - f.eye[0]; val dy = f.look[1] - f.eye[1]; val dz = f.look[2] - f.eye[2]; val l = sqrt(dx * dx + dy * dy + dz * dz); val fy = dy / l; val fz = dz / l; val ry = fy + -fz * sy * t; val rz = fz + fy * sy * t; val k = -f.eye[1] / ry; out[0] = f.eye[0] + sx * t * asp * k; out[1] = f.eye[2] + rz * k }

    companion object { const val HALF = 0.92f; const val SEAT = 1.22f; const val SIT = 0.62f }
}
