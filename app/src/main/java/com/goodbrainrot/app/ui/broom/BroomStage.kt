package com.goodbrainrot.app.ui.broom

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// ===========================================================================
// « Balai volant » — la mise en scène : caméra, lumières, décor qui défile, obstacles, étoiles, arches et étincelles. Elle lit le
// vol ([BroomFlight]) et remplit la prise de vue ([Shot]). Le décor est tiré du numéro de sa travée : rien à garder en mémoire.
// ===========================================================================
internal class BroomStage(var flight: BroomFlight) {
    val rider = Rider(); private var eyeY = 5.4f; private var lookY = 4.6f; private var shake = 0f; private var time = 0f; private var fresh = true; private var tail = 0f
    /** Largeur sur hauteur de l'écran. */
    var asp = 0.46f
    /** L'accueil : le balai flotte, la caméra tourne autour. */
    var idle = 0f

    // ------------------------------------------------------------------ étincelles
    private val p = FloatArray(PARTS * 11); private var pi = 0
    private fun part(kind: Int, x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, size: Float, life: Float, rgb: Int, g: Float) { val o = pi * 11; pi = (pi + 1) % PARTS; p[o] = x; p[o + 1] = y; p[o + 2] = z; p[o + 3] = vx; p[o + 4] = vy; p[o + 5] = vz; p[o + 6] = size; p[o + 7] = life; p[o + 8] = life; p[o + 9] = rgb.toFloat(); p[o + 10] = kind + g * 0.01f }
    private var salt = 0; private fun r() = rnd(salt++, 77)
    private fun burst(n: Int, x: Float, y: Float, z: Float, speed: Float, size: Float, life: Float, rgb: Int, g: Float = 3f) { repeat(n) { val a = r() * 6.283f; val b = r() * 2f - 1f; val c = sqrt(1f - b * b); val v = speed * (0.35f + 0.65f * r()); part(Shot.SPARK, x, y, z, cs(a) * c * v, b * v, sn(a) * c * v, size * (0.6f + 0.7f * r()), life * (0.6f + 0.6f * r()), rgb, g) } }
    /** Ce qui se passe en vol se voit : [e] vient de [BroomFlight.heard]. */
    fun show(e: BroomFlight.Ev, x: Float, y: Float) { val f = flight; val v = f.speed
        when (e) {
            BroomFlight.Ev.STAR -> burst(7, x + 0.2f, y, 0f, 2.6f, 0.13f, 0.5f, 0xFFD878)
            BroomFlight.Ev.BUMP -> { shake = 1f; burst(16, x + 0.5f, y, 0f, 4.5f, 0.16f, 0.6f, 0xFFE9B8); repeat(min(14, f.lastLost)) { part(STARLET, x, y, 0f, v * 0.55f + 3f * (r() - 0.5f), 3f + 3f * r(), 3.2f * (r() - 0.5f), 0.55f, 1.5f, 0xFFFFFF, 9f) } }
            BroomFlight.Ev.SAVED -> { shake = 0.5f; burst(34, x, y, 0f, 5f, 0.15f, 0.8f, 0x9FD8FF, 1f) }
            BroomFlight.Ev.SMASH -> { shake = 0.4f; burst(20, x, y, 0f, 6f, 0.2f, 0.7f, 0xFFC878) }
            BroomFlight.Ev.RIGHT -> burst(46, x + 0.6f, y, 0f, 6f, 0.2f, 1.1f, 0xFFDC86, 1f)
            BroomFlight.Ev.RECORD, BroomFlight.Ev.HOME -> burst(60, x + 1f, y + 0.6f, 0f, 6.5f, 0.2f, 1.6f, 0xFFD070, 1.5f)
            else -> Unit
        } }

    fun reset() { rider.reset(); fresh = true; p.fill(0f); time = 0f }
    fun step(dt: Float) {
        val f = flight; time += dt; val v = f.speed; rider.roll = 0.05f * sn(time * 1.9f) + 0.35f * sn(time * 15f) * f.wobble * f.wobble; rider.facing = 0.55f + 0.10f * sn(time * 0.7f); rider.yaw = 0f
        rider.step(dt, f.x, f.y + 0.06f * sn(time * 2.2f), 0f, f.vy, f.pitch, v, f.size)
        val ty = lerp(4.9f, f.mid, 0.42f); if (fresh) { fresh = false; eyeY = ty; lookY = ty }; eyeY += (ty - eyeY) * min(1f, dt * 2.2f); lookY += (lerp(4.7f, f.mid, 0.55f) - lookY) * min(1f, dt * 3.2f); shake = max(0f, shake - dt * 2.4f)
        for (i in 0 until PARTS) { val o = i * 11; if (p[o + 7] <= 0f) continue; p[o + 7] -= dt; val g = (p[o + 10] % 1f) * 100f; p[o + 4] -= g * dt; for (k in 0..2) p[o + k] += p[o + 3 + k] * dt }
        // la traîne du balai
        tail += dt * (if (f.spell != null) 46f else 22f); while (tail > 1f) { tail -= 1f; part(Shot.SPARK, f.x - 1.75f * f.size + 0.3f * r(), f.y + 0.05f + 0.25f * (r() - 0.5f), 0.25f * (r() - 0.5f), v * 0.45f, 0.5f * (r() - 0.6f), 0.4f * (r() - 0.5f), 0.075f, 0.9f, if (r() < 0.5f) 0xFFC46A else 0xBFD6FF, 0.6f) }
    }

    // ------------------------------------------------------------------ une prise de vue
    fun fill(s: Shot) {
        val f = flight; val x = f.x; s.clear(); s.time = time
        val wide = ((asp - 0.5f) / 0.9f).coerceIn(0f, 1f); val k = shake * shake * 0.16f; val jx = sn(time * 47f) * k; val jy = sn(time * 39f + 1f) * k
        s.eye[0] = x + lerp(-8.6f, -2.2f, wide) + jx; s.eye[1] = eyeY + lerp(1.5f, 0.9f, wide) + jy; s.eye[2] = lerp(8.6f, 11.8f, wide); s.look[0] = x + lerp(2.35f, 4.4f, wide) + jx; s.look[1] = lookY + lerp(0.35f, 0.1f, wide) + jy; s.look[2] = 0f; s.fov = lerp(53f, 42f, wide); s.roll = 0.012f * sn(time * 0.8f) - 0.03f * f.pitch
        val dx = x - s.eye[0]; val dy = f.mid - s.eye[1]; s.focus = sqrt(dx * dx + dy * dy + s.eye[2] * s.eye[2]) + 1.5f; s.free = 5f; s.far = 0.035f; s.near = 0.12f; s.shAt[0] = x + 3.2f; s.shAt[1] = 4.2f; s.shAt[2] = -0.5f; s.shR = 9.5f
        Moods.at(f.course, x + 2f, s.mood)
        rider.emit(s); val flick = 1f + 0.07f * sn(time * 11f) + 0.05f * sn(time * 17.3f); val lit = if (f.spell == Spell.LIGHT) 1.9f else 1f; s.glowAt[3] = 4.8f * lit; s.glowC[0] = 1.75f * flick * lit; s.glowC[1] = 1.08f * flick * lit; s.glowC[2] = 0.50f * flick * lit; s.spark(Shot.HALO, rider.lamp[0], rider.lamp[1], rider.lamp[2], 0.95f * lit, 0xFFB050, 0.50f * flick)
        s.flash[0] = 1f; s.flash[1] = 0.86f; s.flash[2] = 0.55f; s.flash[3] = if (f.shield > 0f) 0.35f * (0.5f + 0.5f * sn(time * 20f)) * min(1f, f.shield) else 0f
        decor(s, x); course(s, x); magic(s, x); parts(s)
    }

    /** Une bougie allumée : flamme et halo ; sa lumière, si [near] est positif. */
    fun flame(s: Shot, x: Float, y: Float, z: Float, k: Float, seed: Float) { s.spark(Shot.FLAME, x, y + 0.03f * k, z, 0.12f * k, 0xFFFFFF, 1f, seed = seed); s.spark(Shot.HALO, x, y, z, 1.05f * k, 0xFF9A3C, 0.26f + 0.03f * sn(time * 9f + seed * 7f)) }

    private fun decor(s: Shot, x: Float) { val c = flight.course; val a = floor((x - 13f) / c.mode.seg).toInt(); val b = floor((x + 62f) / c.mode.seg).toInt()
        for (n in a..b) { val s0 = n * c.mode.seg; Sets.fill(this, s, Math.floorMod(n, 5), max(x - 13f, s0), min(x + 62f, s0 + c.mode.seg), s0, x, time) } }

    private val q = FloatArray(4); private val lean = FloatArray(4)
    private fun course(s: Shot, x: Float) {
        val f = flight; val c = f.course
        for (o in c.obst) { if (o.x < x - 11f || o.x > x + 46f) continue; val k = Sets.obstacle(c.place(o.x), o.low, o.sort); val ph = rnd(o.seed, 3); val yaw = Sets.turnOf(c.place(o.x), o.low) * (rnd(o.seed, 5) - 0.5f); val y = o.tipAt(f.time)
            if (o.hitAt >= 0f) { val t = f.time - o.hitAt; if (t > 1.6f) continue; Frame3.euler(yaw + t * 1.5f, -t * 2.6f, t * 1.2f, q); s.put(k, o.x + t * 11f, y + t * 5f - t * t * 5f, -t * 5f, 1f, q[0], q[1], q[2], q[3], 0xFFFFFF, 1f, ph, -1f, fade = 1f - t / 1.6f); continue }
            if (o.leanAt >= 0f) { val t = f.time - o.leanAt; val w = step01(0f, 0.22f, t) * (1f - step01(1.6f, 3.2f, t)) * (1f + 0.10f * sn(t * 9f) * max(0f, 1f - t)); val a = 0.36f * w; val h = 9f; Frame3.euler(yaw, 0f, 0f, q); val l = floatArrayOf(sn((if (o.low) -a else a) / 2f), 0f, 0f, cs(a / 2f)); Frame3.mulQ(l, q, lean); s.put(k, o.x, if (o.low) y - h * (1f - cs(a)) else y + h * (1f - cs(a)), -h * sn(a), 1f, lean[0], lean[1], lean[2], lean[3], 0xFFFFFF, 1f, ph, -1f); continue }
            s.put(k, o.x, y, 0f, 1f, yaw, 0xFFFFFF, 1f, ph, -1f); Sets.obstacleLights(this, s, k, o.x, y, yaw, time, o.seed) }
        for (e in c.stars) { if (e.got || e.x < x - 10f || e.x > x + 34f) continue; val yaw = kotlin.math.atan2(s.eye[0] - e.x, s.eye[2]) * 0.85f + 0.42f * sn(time * 1.7f + e.x * 0.8f); val y = e.y + e.dy + 0.07f * sn(time * 2.4f + e.x); s.put(Props.star, e.x + e.dx, y, 0f, 0.95f, yaw, 0xFFFFFF); if (e.x < x + 22f) s.spark(Shot.HALO, e.x + e.dx, y, 0.05f, 0.62f, 0xFFC45A, 0.34f); val tw = sn(time * 2.1f + e.x * 5f); if (tw > 0.86f) s.spark(Shot.SPARK, e.x + e.dx + 0.12f, y + 0.12f, 0.2f, 0.22f * (tw - 0.86f) / 0.14f, 0xFFFFFF, 0.9f) }
        for (a in c.arches) { if (a.x < x - 9f || a.x > x + 44f) continue; val near = 1f - ((a.x - x) / 30f).coerceIn(0f, 1f); for (i in a.ys.indices) { val y = a.ys[i]; val done = a.chosen != -2; val since = (x - a.x) / max(1f, f.speed); val win = a.chosen == i && i == a.good; val fade = if (!done) 1f else (1f - since * (if (win) 1.1f else 2.2f)).coerceIn(0f, 1f); if (fade <= 0f) continue; val pulse = 1f + 0.018f * sn(time * 3f + i)
            s.put(Props.arch, a.x, y, 0f, a.r * pulse * (if (win) 1f + since * 0.8f else 1f), 0f, 0xFFFFFF, 1f, 0f, if (win) 1.2f else 0f); s.spark(Shot.HALO, a.x, y, 0f, a.r * 1.75f, 0xFFB454, 0.20f * fade); if (!done || i == a.chosen) s.spark(Shot.SIGN, a.x, y, 0f, a.r * 0.98f, 0xFFC870, fade * (0.6f + 0.4f * near), seed = i.toFloat())
            for (j in 0 until 7) { val t = time * 0.5f + j / 7f * 6.283f + i; s.spark(Shot.SPARK, a.x + 0.05f * sn(t * 3f), y + cs(t) * a.r, sn(t) * a.r, 0.16f, 0xFFE0A0, 0.75f * fade) } }; s.light(a.x, 4.6f, 0.8f, 8f, 3.4f * near, 2.2f * near, 1.0f * near) }
        if (f.best > 5f && abs(f.best - x) < 40f) s.put(Props.banner, f.best, 8.6f, -1.75f, 1f, 0f, phase = 0.3f)
    }

    private fun magic(s: Shot, x: Float) {
        val f = flight; val z = f.size; val fade = if (f.left < 2.4f && f.spell != null) 0.55f + 0.45f * sn(time * 12f) else 1f
        if (f.shield > 0f) s.spark(Shot.BUBBLE, x, f.mid, 0f, 1.75f * z, 0xFFD080, 0.55f * min(1f, f.shield * 1.6f)); if (f.spell == Spell.BUBBLE) s.spark(Shot.BUBBLE, x, f.mid, 0f, 1.9f * z * (1f + 0.02f * sn(time * 4f)), 0x8FC8FF, 1.0f * fade)
        if (f.carried > 0.02f) s.spark(Shot.BUBBLE, x, f.mid, 0f, 2.05f * (0.2f + 0.8f * f.carried) * (1f + 0.025f * sn(time * 5f)), 0x9FF0B0, 1.15f * f.carried)
        if (f.spell == Spell.LIGHT) for (i in 0 until 46) { val t = i * 0.36f; val px = x + 1.7f + t + (0.36f - (x + time * 3f) % 0.36f); val y = f.course.path(px); s.spark(if (i % 3 == 0) Shot.SPARK else Shot.DOT, px, y + 0.06f * sn(px * 3f + time * 4f), 0f, if (i % 3 == 0) 0.22f else 0.05f, 0xFFE29A, 0.85f * (1f - i / 46f) * fade) }
        if (f.spell == Spell.MAGNET) for (i in 0..2) { val t = ((time * 0.8f + i / 3f) % 1f); s.spark(Shot.RING, x + 0.2f, f.mid, 0.1f, 0.7f + 3.4f * (1f - t), 0xFFC45A, 0.13f * t * (1f - t) * 4f * fade) }
        if (f.spell == Spell.GIANT || z > 1.03f) s.spark(Shot.HALO, x, f.mid, -0.6f, 3.2f * z, 0xFFB860, 0.22f * fade)
    }
    private fun parts(s: Shot) { for (i in 0 until PARTS) { val o = i * 11; val l = p[o + 7]; if (l <= 0f) continue; val t = l / p[o + 8]; val k = p[o + 10].toInt(); if (k == STARLET) s.put(Props.star, p[o], p[o + 1], p[o + 2], p[o + 6] * min(1f, t * 3f), l * 7f) else s.spark(k, p[o], p[o + 1], p[o + 2], p[o + 6] * (0.4f + 0.6f * t), p[o + 9].toInt(), min(1f, t * 2f)) } }
    companion object { private const val PARTS = 260; private const val STARLET = 20 }
}

/** Lumière et air de chaque lieu. */
internal object Moods {
    private fun of(key: FloatArray, keyC: FloatArray, sky: FloatArray, gnd: FloatArray, fogA: FloatArray, fogB: FloatArray, fogP: FloatArray, moon: FloatArray, moonC: FloatArray, rim: FloatArray, win: FloatArray, stars: FloatArray, hero: FloatArray) = Mood(*(key + keyC + sky + gnd + fogA + fogB + fogP + moon + moonC + rim + win + stars + hero))
    private fun f(vararg a: Float) = a
    val LIBRARY = of(f(-0.45f, 0.75f, 0.62f), f(1.10f, 1.45f, 2.30f), f(0.17f, 0.19f, 0.32f), f(0.17f, 0.11f, 0.09f), f(0.060f, 0.060f, 0.105f), f(0.030f, 0.042f, 0.095f), f(11f, 0.024f, 0.10f, 0.2f), f(0.4f, 0.5f, -0.8f, 1f), f(0.25f, 0.35f, 0.6f), f(0.30f, 0.42f, 0.75f), f(1f, 7f, 3.2f), f(0f, 0f), f(1.10f, 0.93f, 0.74f))
    val ALL = arrayOf(LIBRARY, LIBRARY, LIBRARY, LIBRARY, LIBRARY)
    fun at(c: BroomCourse, x: Float, o: Mood) { val g = c.mode.seg; val n = floor(x / g).toInt(); val t = x - n * g; val a = ALL[Math.floorMod(n, 5)]; if (t < 7f) ALL[Math.floorMod(n - 1, 5)].mix(a, 0.5f + 0.5f * step01(-7f, 7f, t).let { it * 2f - 1f }, o) else if (t > g - 7f) a.mix(ALL[Math.floorMod(n + 1, 5)], step01(-7f, 7f, t - g), o) else a.mix(a, 0f, o) }
}

/** Le décor de chaque lieu, travée par travée. */
internal object Sets {
    fun obstacle(place: Int, low: Boolean, sort: Int): Kind = if (low) (if (sort == 0) Props.pile1 else Props.pile2) else (if (sort == 0) Props.chandelier else Props.bundle)
    fun turnOf(place: Int, low: Boolean) = if (low) 0.8f else 0.5f
    fun obstacleLights(g: BroomStage, s: Shot, k: Kind, x: Float, y: Float, yaw: Float, t: Float, seed: Int) {
        if (k === Props.chandelier) { val f = Props.FLAMES; val c = cs(yaw); val d = sn(yaw); for (i in 0 until 12) { val a = f[i * 3]; val b = f[i * 3 + 2]; g.flame(s, x + a * c + b * d, y + f[i * 3 + 1], -a * d + b * c, 0.85f, i + seed * 0.3f) }; s.light(x, y + 0.7f, 0.4f, 9f, 8.0f, 4.2f, 1.6f) }
    }
    /** Remplit de [a] à [b] le lieu [place] qui commence à [s0]. */
    fun fill(g: BroomStage, s: Shot, place: Int, a: Float, b: Float, s0: Float, x: Float, t: Float) { library(g, s, a, b, s0, x, t) }
    private inline fun every(a: Float, b: Float, w: Float, go: (Int, Float) -> Unit) { var i = floor(a / w).toInt(); while (i * w < b) { go(i, (i + 0.5f) * w); i++ } }

    private fun library(g: BroomStage, s: Shot, a: Float, b: Float, s0: Float, x: Float, t: Float) {
        every(a, b, 8f) { _, cx -> s.put(Props.parquet, cx, 0f, 0f); s.put(Props.rug, cx, 0f, 0f); s.put(Props.ceiling, cx, 13.25f, 0f) }
        every(a, b, Props.CASE_W) { i, cx ->
            if (Math.floorMod(i, 4) == 2) { s.put(Props.window, cx, 0f, -5.0f); s.put(if (i and 4 == 0) Props.desk else Props.globe, cx, 0f, -3.4f); for (k in 0..1) s.beam(cx - 0.5f + k, 9f, -4.8f, 0.55f, cx - 2.2f + k * 1.1f, 0.2f, -0.6f, 1.25f, 0x7FA0EA, 0.20f); s.light(cx, 6f, -3.4f, 5.5f, 0.55f, 0.85f, 1.7f) }
            else { s.put(if (i and 1 == 0) Props.case1 else Props.case2, cx, 0f, -4.6f); s.put(if (i and 1 == 0) Props.case2 else Props.case1, cx, 6.65f, -4.6f); if (Math.floorMod(i, 4) == 0) s.put(Props.ladder, cx + 0.6f, 0f, -3.55f) }
            s.put(Props.gallery, cx, 6.35f, -4.6f)
            // des bougies le long des rayons, bien derrière le vol ; peu, mais elles éclairent large
            for (k in 0..1) { val y = 2.2f + 6.6f * rnd(i * 2 + k, 1) + 0.12f * sn(t * 0.9f + i * 2f + k); val z = -3.5f + 0.5f * rnd(i * 2 + k, 2); val px = cx + (k - 0.5f) * 2.3f + rnd(i * 2 + k, 3); s.put(Props.candle, px, y, z, 0.85f); g.flame(s, px, y + 0.42f, z, 0.8f, i + k * 0.5f); if (k == 0) s.light(px, y + 0.8f, z + 0.5f, 7f, 4.4f, 2.3f, 0.9f) }
        }
        // des livres volent le long des rayons, dans le même sens que nous
        every(a - 6f, b + 6f, 7f) { i, cx -> val px = cx + 5f * sn(t * 0.25f + i * 1.7f); if (px > a && px < b) s.put(Props.flyer, px, 3f + 5f * rnd(i, 31) + 0.5f * sn(t * 1.3f + i), -3.5f + 0.4f * rnd(i, 32), 0.95f, 0.5f * cs(t * 0.25f + i * 1.7f) - 0.15f, Loom.mix(Props.BIND[Math.floorMod(i, 12)], 0xFFFFFF, 0.12f), phase = rnd(i, 33)) }
        dust(s, x, t, 0xFFD9A0, 70, 0.5f)
        bird(g, s, x, t, s0)
    }
    /** La surprise : les livres quittent les rayons et font un oiseau immense, qui nous double en battant des ailes. */
    private fun bird(g: BroomStage, s: Shot, x: Float, t: Float, s0: Float) {
        val c = g.flight.course; val at = s0 + c.mode.seg * 0.70f; val k = (x - at + 6f) / (c.surpriseLong + 8f); if (k <= 0f || k >= 1f) return
        val join = step01(0f, 0.30f, k); val part = step01(0.86f, 1f, k); val hold = join * (1f - part); val w3 = t * 3.0f; val beat = sn(w3); val bx = x + lerp(1.5f, 9.5f, step01(0.15f, 1f, k)); val by = 6.9f + 0.4f * sn(t * 1.1f) - 0.30f * beat; val bz = -2.2f; val big = 1.18f; var n = 0; val ca = cs(0.30f); val sa = sn(0.30f)
        fun put(dx: Float, dy: Float, dz: Float, yaw: Float, roll: Float, size: Float, rgb: Int, flap: Float) { val i = n++; val yy = (dy * ca - dz * sa) * big; val zz = (dz * ca + dy * sa) * big; val hx = x + 1f + 15f * (rnd(i, 51) - 0.3f); val hy = 1f + 9f * rnd(i, 52); val w = step01(0f, 1f, (hold * 1.5f - 0.5f * rnd(i, 53)).coerceIn(0f, 1f)); Frame3.euler(yaw * w, 0.12f, (roll + 0.30f) * w, q); s.put(Props.flyer, lerp(hx, bx + dx * big, w), lerp(hy, by + yy, w), lerp(-4.2f, bz + zz, w), size * big, q[0], q[1], q[2], q[3], rgb, 1f, flap, 0f) }
        val blue = 0x35589E; val teal = 0x3C8088; val amber = 0xCF8A35; val red = 0xA8452F
        // le corps en fuseau, la tête et son bec, la queue en éventail
        for (i in 0 until 10) { val u = i / 9f; val w = sn(0.35f + u * 2.6f); for (e in intArrayOf(-1, 1)) put(1.35f - 2.7f * u, 0.10f * w + 0.05f * e, 0.20f * w * e, 0.05f * e, 0f, 0.80f + 0.25f * w, if (i < 3) teal else blue, rnd(i, 54)) }
        put(1.85f, 0.32f, 0f, 0f, 0f, 0.95f, teal, 0.1f); put(2.25f, 0.42f, 0f, 0f, 0f, 0.85f, teal, 0.3f); put(2.68f, 0.33f, 0f, 0f, 0f, 0.50f, amber, 0.2f)
        for (i in -3..3) { val a = abs(i) / 3f; put(-1.9f + 0.35f * a, 0.05f, i * 0.30f, i * -0.13f, 0f, 1.0f, if (i % 2 == 0) amber else red, 0.5f + 0.06f * i); put(-2.45f + 0.45f * a, 0.02f, i * 0.42f, i * -0.17f, 0f, 1.0f, if (i % 2 == 0) red else amber, 0.55f + 0.06f * i) }
        // les ailes : trois rangs de livres, du bleu au rouge, qui ondulent jusqu'au bout
        for (side in intArrayOf(-1, 1)) for (row in 0..2) for (i in 0 until 9 - row) { val u = (i + 1f) / 9f; val wave = sn(w3 - u * 0.9f); val up = wave * (0.75f * u + 0.75f * u * u) + 0.22f * u; val slope = wave * (0.75f + 1.5f * u) / 3.4f; put(0.75f - row * 0.56f - 1.5f * u * u, up * 1.45f, side * (0.30f + 3.4f * u), side * 0.34f * u, side * -slope * 0.9f, 1.02f - 0.05f * row, if (row == 0) (if (i < 5) blue else teal) else if (row == 1) amber else red, (rnd(i + row * 9, 55) * 0.25f)) }
        s.light(bx, by - 0.6f, 0f, 7f, 3.6f * hold, 2.6f * hold, 1.3f * hold); s.spark(Shot.HALO, bx, by, bz - 1f, 4.2f, 0xFFC070, 0.14f * hold); for (i in 0 until 26) { val u = (t * 0.35f + rnd(i, 56)) % 1f; s.spark(Shot.SPARK, bx - 1f - 5f * u, by + 2.2f * (rnd(i, 57) - 0.5f) - 1.2f * u, bz + 5f * (rnd(i, 58) - 0.5f), 0.12f * (1f - u), 0xFFD890, hold * (1f - u)) }
    }
    private val q = FloatArray(4)
    /** La poussière qui flotte, prise dans la lumière. */
    fun dust(s: Shot, x: Float, t: Float, rgb: Int, n: Int, a: Float) { for (i in 0 until n) { val px = x - 5f + ((rnd(i, 21) * 22f - x * 1f + t * 0.12f) % 22f + 22f) % 22f; s.spark(Shot.DOT, px, 9f * rnd(i, 22) + 0.3f * sn(t * 0.6f + i), -3f + 7f * rnd(i, 23), 0.014f + 0.012f * rnd(i, 24), rgb, a * (0.5f + 0.5f * sn(t + i * 1.3f))) } }
}
