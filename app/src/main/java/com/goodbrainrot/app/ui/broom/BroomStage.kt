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
    val rider = Rider(); private var eyeY = 5.4f; private var lookY = 4.6f; private var near = 4.9f; private var shake = 0f; private var time = 0f; private var fresh = true; private var tail = 0f; private var turn = 0f
    /** Largeur sur hauteur de l'écran. */
    var asp = 0.46f
    /** L'accueil (1) : en portrait, la caméra suit la sorcière, qui reste entre le titre et les boutons. */
    var idle = 1f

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
            BroomFlight.Ev.GRAZE -> { shake = max(shake, 0.3f); burst(9, x, y, 0f, 3.5f, 0.13f, 0.45f, 0xFFE9B8) }
            BroomFlight.Ev.OVER -> { shake = 1f; burst(26, x + 0.5f, y, 0f, 5f, 0.18f, 0.9f, 0xFF9A86) }
            BroomFlight.Ev.POP -> { shake = 0.5f; burst(26, x - 0.4f, y, 0f, 5.5f, 0.15f, 0.55f, 0xBFEBFF) }
            BroomFlight.Ev.CROSS -> burst(14, x, y, 0f, 2.2f, 0.20f, 0.8f, 0xCFC4FF)
            BroomFlight.Ev.BOLT -> { shake = 0.5f; burst(30, x, y, 0f, 7f, 0.19f, 0.7f, 0xBFD2FF) }
            BroomFlight.Ev.SMASH -> { shake = 0.4f; burst(20, x, y, 0f, 6f, 0.2f, 0.7f, 0xFFC878); repeat(BroomFlight.LOOT) { part(STARLET, x, y, 0.4f, flight.speed * 0.8f + 2f * r(), 3f + 2f * r(), 0.5f - r(), 0.7f, 0.8f, 0xFFFFFF, 7f) } }
            BroomFlight.Ev.POWER -> burst(46, x + 0.6f, y, 0f, 6f, 0.17f, 1.1f, flight.spell?.rgb ?: 0xFFB53C, 1f)
            BroomFlight.Ev.RECORD, BroomFlight.Ev.HOME -> burst(60, x + 1f, y + 0.6f, 0f, 6.5f, 0.2f, 1.6f, 0xFFD070, 1.5f)
            else -> Unit
        } }

    fun reset() { rider.reset(); fresh = true; p.fill(0f); time = 0f }
    fun step(dt: Float) {
        val f = flight; time += dt; val v = f.speed; rider.roll = 0.05f * sn(time * 1.9f) + 0.35f * sn(time * 15f) * f.wobble * f.wobble; rider.facing = 0.55f + 0.10f * sn(time * 0.7f); rider.yaw = 0f
        // il suit des yeux la prochaine étoile
        val st = f.course.stars.firstOrNull { !it.got && it.x > f.x + 0.8f && it.x < f.x + 7f }; rider.starPull = if (st == null) 0f else 1f; if (st != null) rider.starUp = kotlin.math.atan2(st.y - f.mid - 0.4f, st.x - f.x + 0.6f).coerceIn(-0.7f, 0.8f)
        rider.step(dt, f.x, f.y + 0.06f * sn(time * 2.2f), 0f, f.vy, f.pitch, v, f.size)
        val ty = lerp(4.9f, f.mid, 0.42f); if (fresh) { fresh = false; eyeY = ty; lookY = ty; near = f.y }; near += (f.y - near) * min(1f, dt * 1.6f); eyeY += (ty - eyeY) * min(1f, dt * 2.2f); lookY += (lerp(4.7f, f.mid, 0.55f) - lookY) * min(1f, dt * 3.2f); shake = max(0f, shake - dt * 2.4f)
        // la caméra se tourne vers l'avant quand on va vite, et plus encore quand des arches arrivent : on les voit de loin
        val soon = f.course.arches.any { it.chosen == -2 && it.x > f.x && it.x - f.x < v * 4.6f }; val want = if (soon) 1f else ((v - 5f) / 12f).coerceIn(0f, 0.5f); turn += (want - turn) * min(1f, dt * (if (soon) 1.5f else 0.8f))
        for (i in 0 until PARTS) { val o = i * 11; if (p[o + 7] <= 0f) continue; p[o + 7] -= dt; val g = (p[o + 10] % 1f) * 100f; p[o + 4] -= g * dt; for (k in 0..2) p[o + k] += p[o + 3 + k] * dt }
        // la traîne du balai
        tail += dt * (if (f.spell != null) 46f else 22f); while (tail > 1f) { tail -= 1f; part(Shot.SPARK, f.x - 1.75f * f.size + 0.3f * r(), f.y + 0.05f + 0.25f * (r() - 0.5f), 0.25f * (r() - 0.5f), v * 0.45f, 0.5f * (r() - 0.6f), 0.4f * (r() - 0.5f), 0.075f, 0.9f, if (r() < 0.5f) f.spell?.rgb ?: 0xFFC46A else 0xBFD6FF, 0.6f) }
    }

    // ------------------------------------------------------------------ une prise de vue
    fun fill(s: Shot) {
        val f = flight; val x = f.x; s.clear(); s.time = time
        val wide = wide(asp); val k = shake * shake * 0.16f; val jx = sn(time * 47f) * k; val jy = sn(time * 39f + 1f) * k
        val tu = turn * (1f - wide); s.eye[0] = x + lerp(-8.6f, -2.2f, wide) - 4.1f * tu + jx; val up = idle * (1f - wide); s.eye[1] = lerp(eyeY + lerp(0.75f, 0.9f, wide), near + 1.85f, up) + jy; s.eye[2] = lerp(8.6f, 11.8f, wide) - 2.0f * tu; s.look[0] = x + lerp(2.35f, 4.4f, wide) + 0.1f * tu + jx; s.look[1] = lerp(lookY + lerp(0.95f, 0.1f, wide), near + 1.3f, up) + jy; s.look[2] = 0f; s.fov = if (asp < 0.52f) 2f * kotlin.math.atan(0.4986f * 0.52f / asp) * 180f / PIF else lerp(53f, 42f, wide); s.roll = 0.012f * sn(time * 0.8f) - 0.03f * f.pitch
        val dx = x - s.eye[0]; val dy = f.mid - s.eye[1]; s.focus = sqrt(dx * dx + dy * dy + s.eye[2] * s.eye[2]) + 1.5f; s.free = 5f + 9f * turn; s.far = 0.035f; s.near = 0.12f; s.shAt[0] = x + 3.2f; s.shAt[1] = 4.2f; s.shAt[2] = -0.5f; s.shR = 9.5f
        Moods.at(f.course, x + 2f, s); run { val az = lerp(0.98f, 0.62f, wide); val el = lerp(0.27f, 0.23f, wide); val m = s.mood.a; m[Mood.MOON] = sn(az) * cs(el); m[Mood.MOON + 1] = sn(el); m[Mood.MOON + 2] = -cs(az) * cs(el) }
        rider.emit(s); val flick = 1f + 0.07f * sn(time * 11f) + 0.05f * sn(time * 17.3f); val lit = 1f; s.glowAt[3] = 4.8f * lit; s.glowC[0] = 1.75f * flick * lit; s.glowC[1] = 1.08f * flick * lit; s.glowC[2] = 0.50f * flick * lit; s.spark(Shot.HALO, rider.lamp[0], rider.lamp[1], rider.lamp[2], 0.95f * lit, 0xFFB050, 0.50f * flick)
        s.flash[0] = 1f; s.flash[1] = 0.86f; s.flash[2] = 0.55f; s.flash[3] = if (f.shield > 0f) 0.35f * (0.5f + 0.5f * sn(time * 20f)) * min(1f, f.shield) else 0f
        // la cape de fantôme : le balai devient une lueur qu'on voit au travers
        if (f.ghost && (f.left > 1.8f || sn(time * 14f) > -0.2f)) { s.flash[0] = 0.66f; s.flash[1] = 0.74f; s.flash[2] = 1.25f; s.flash[3] = 2f }
        decor(s, x); course(s, x); magic(s, x); parts(s)
    }

    /** Une bougie allumée : flamme et halo ; sa lumière, si [near] est positif. */
    fun flame(s: Shot, x: Float, y: Float, z: Float, k: Float, seed: Float) { s.spark(Shot.FLAME, x, y + 0.03f * k, z, 0.12f * k, 0xFFFFFF, 1f, seed = seed); s.spark(Shot.HALO, x, y, z, 1.05f * k, 0xFF9A3C, 0.26f + 0.03f * sn(time * 9f + seed * 7f)) }

    private fun decor(s: Shot, x: Float) { val c = flight.course; val a = floor((x - 13f) / c.mode.seg).toInt(); val b = floor((x + 62f) / c.mode.seg).toInt()
        for (n in a..b) { val s0 = n * c.mode.seg; Sets.fill(this, s, c.placeOf(n), max(x - 13f, s0), min(x + 62f, s0 + c.mode.seg), s0, x, time); if (n > 0 && s0 > x - 13f) Sets.gate(s, c.placeOf(n), s0) } }

    private val q = FloatArray(4); private val lean = FloatArray(4)
    private fun course(s: Shot, x: Float) {
        val f = flight; val c = f.course
        // à l'accueil, rien ne passe derrière le titre ni les lanternes
        if (idle < 0.5f) for (o in c.obst) { if (o.x < x - 11f || o.x > x + 46f) continue; val k = Sets.obstacle(c.place(o.x), o.low, o.seed); val ph = rnd(o.seed, 3); val yaw = Sets.turnOf(c.place(o.x), o.low) * (rnd(o.seed, 5) - 0.5f); val y = o.tipAt(f.time)
            if (o.hitAt >= 0f) { val t = f.time - o.hitAt; if (t > 1.6f) continue; Frame3.euler(yaw + t * 1.5f, -t * 2.6f, t * 1.2f, q); s.put(k, o.x + t * 11f, y + t * 5f - t * t * 5f, -t * 5f, 1f, q[0], q[1], q[2], q[3], 0xFFFFFF, 1f, ph, -1f, fade = 1f - t / 1.6f); continue }
            if (o.leanAt >= 0f) { val t = f.time - o.leanAt; val w = step01(0f, 0.22f, t) * (1f - step01(1.6f, 3.2f, t)) * (1f + 0.10f * sn(t * 9f) * max(0f, 1f - t)); val a = 0.36f * w; val h = 9f; Frame3.euler(yaw, 0f, 0f, q); val l = floatArrayOf(sn((if (o.low) -a else a) / 2f), 0f, 0f, cs(a / 2f)); Frame3.mulQ(l, q, lean); s.put(k, o.x, if (o.low) y - h * (1f - cs(a)) else y + h * (1f - cs(a)), -h * sn(a), 1f, lean[0], lean[1], lean[2], lean[3], 0xFFFFFF, 1f, ph, -1f); continue }
            s.put(k, o.x, y, 0f, 1f, yaw, 0xFFFFFF, 1f, ph, -1f); Sets.obstacleLights(this, s, k, o.x, y, yaw, time, o.seed) }
        for (e in c.stars) { if (e.got || e.x < x - 10f || e.x > x + 34f) continue; val yaw = kotlin.math.atan2(s.eye[0] - e.x, s.eye[2]) * 0.85f + 0.42f * sn(time * 1.7f + e.x * 0.8f); val y = e.y + e.dy + 0.07f * sn(time * 2.4f + e.x); s.put(Props.star, e.x + e.dx, y, 0f, 0.95f, yaw, 0xFFFFFF); if (e.x < x + 22f) s.spark(Shot.HALO, e.x + e.dx, y, 0.05f, 0.62f, 0xFFC45A, 0.34f); val tw = sn(time * 2.1f + e.x * 5f); if (tw > 0.86f) s.spark(Shot.SPARK, e.x + e.dx + 0.12f, y + 0.12f, 0.2f, 0.22f * (tw - 0.86f) / 0.14f, 0xFFFFFF, 0.9f) }
        for (a in c.arches) { if (a.x < x - 9f || a.x > x + 44f) continue; val seen = f.speed * BroomFlight.seen(f.mode.gentle); val near = if (a.chosen != -2) 1f else step01(seen * 1.12f, seen * 0.92f, a.x - x); if (near <= 0f) continue; for ((i, e) in a.gates.withIndex()) { val y = e.yAt(f.time); val done = a.chosen != -2; val since = (x - a.x) / max(1f, f.speed); val win = a.chosen == i; val fade = if (!done) 1f else (1f - since * (if (win) 1.1f else 2.2f)).coerceIn(0f, 1f); if (fade <= 0f) continue; val pulse = 1f + (if (e.best) 0.035f else 0.018f) * sn(time * 3f + i); val grow = 0.5f + 0.5f * near; val rgb = e.spell.rgb
            s.put(Props.arch, a.x, y, 0f, e.r * pulse * grow * (if (win) 1f + since * 0.8f else 1f), lerp(0.45f, 0.88f, wide(asp)), rgb, 1f, 0f, if (win) 1.2f else 0f); s.spark(Shot.HALO, a.x, y, 0f, e.r * (if (e.best) 2.3f else 1.75f), rgb, (if (e.best) 0.34f else 0.20f) * fade * near); if (!done || win) s.spark(Shot.SIGN, a.x, y, 0f, e.r * 0.98f * grow, rgb, fade * near, seed = e.spell.ordinal.toFloat())
            for (j in 0 until 7) { val t = time * 0.5f + j / 7f * 6.283f + i; s.spark(Shot.SPARK, a.x + 0.05f * sn(t * 3f), y + cs(t) * e.r, sn(t) * e.r, 0.16f, Loom.mix(rgb, 0xFFFFFF, 0.5f), 0.75f * fade * near) }
            // la meilleure porte une ronde d'étoiles
            if (e.best) for (j in 0 until 4) { val t = -time * 0.9f + j * 1.5708f; val d = e.r * 1.22f; s.put(Props.star, a.x, y + cs(t) * d, sn(t) * d, 0.62f * grow * fade, 0.6f + time) } }; s.light(a.x, 4.6f, 0.8f, 8f, 3.4f * near, 2.2f * near, 1.0f * near) }
        if (f.best > 5f && abs(f.best - x) < 40f) s.put(Props.banner, f.best, 8.6f, -1.75f, 1f, 0f, phase = 0.3f)
    }

    private fun magic(s: Shot, x: Float) {
        val f = flight; val z = f.size; val fade = if (f.left < 2.4f && f.spell != null) 0.55f + 0.45f * sn(time * 12f) else 1f
        if (f.shield > 0f) s.spark(Shot.BUBBLE, x, f.mid, 0f, 1.75f * z, 0xFFD080, 0.55f * min(1f, f.shield * 1.6f)); 
        if (f.carried > 0.02f) s.spark(Shot.BUBBLE, x, f.mid, 0f, 2.05f * (0.2f + 0.8f * f.carried) * (1f + 0.025f * sn(time * 5f)), 0x9FF0B0, 1.15f * f.carried)
        when (f.spell) {
            // des rubans d'étoiles : de la poussière d'or file avec elles
            Spell.SHOWER -> for (i in 0 until 30) { val t = (time * (0.9f + 0.5f * rnd(i, 41)) + rnd(i, 42)) % 1f; val a = rnd(i, 43) * 6.283f; val d = 2.2f * (1f - t); s.spark(Shot.SPARK, x + 0.3f + 7f * (1f - t), f.mid + d * sn(a), 1.4f * cs(a) * (1f - t), 0.14f * (0.5f + 0.5f * t), 0xFFC860, 0.9f * step01(0f, 0.25f, t) * (1f - step01(0.85f, 1f, t)) * fade) }
            Spell.BUBBLE -> { val k = 1f + 0.03f * sn(time * 4f); s.spark(Shot.BUBBLE, x + 0.1f, f.mid + 0.1f, 0f, 1.85f * k, 0x8FDCFF, 1.05f * fade); s.spark(Shot.SPARK, x - 0.75f, f.mid + 0.95f, 0.6f, 0.34f * k, 0xFFFFFF, 0.9f * fade) }
            Spell.TINY -> for (i in 0 until 10) { val t = (time * 0.9f + rnd(i, 51)) % 1f; val a = rnd(i, 52) * 6.283f; s.spark(Shot.SPARK, x + cs(a) * 1.1f * t - t, f.mid + sn(a) * 1.1f * t, 0f, 0.13f * (1f - t), 0x9CF0AC, 0.9f * fade) }
            Spell.GHOST -> { s.spark(Shot.HALO, x, f.mid, -0.3f, 2.6f * (1f + 0.05f * sn(time * 3f)), 0xB6A6FF, 0.42f * fade); for (i in 0 until 12) { val t = (time * 0.7f + rnd(i, 61)) % 1f; s.spark(Shot.SMOKE, x - 0.4f - 3.4f * t, f.mid + 0.5f * sn(i * 2.1f + time * 2f) * (0.4f + t), 0f, 0.35f + 0.7f * t, 0xCFC6FF, 0.30f * (1f - t) * fade) } }
            // la baguette : une étoile au bout, et autant de lueurs que d'éclairs qui restent
            Spell.WAND -> { s.spark(Shot.SPARK, x + 1.15f, f.mid + 0.35f, 0.2f, 0.55f + 0.08f * sn(time * 15f), 0xFFE0F0, 1f); s.spark(Shot.HALO, x + 1.15f, f.mid + 0.35f, 0.2f, 0.9f, 0x9FC2FF, 0.6f * fade); for (i in 0 until f.bolts) { val a = time * 2.4f + i * 6.283f / f.bolts; s.spark(Shot.SPARK, x + 1.25f * cs(a), f.mid + 0.1f + 1.25f * sn(a), 0.3f, 0.34f, 0xC9DAFF, 0.95f) } }
            null -> Unit
        }
        bolt(s, x)
    }
    /** L'éclair : une ligne brisée qui change de chemin deux fois, et de petites branches. */
    private fun bolt(s: Shot, x: Float) {
        val f = flight; val t = f.time - f.boltAt; if (t !in 0f..0.26f) return; val k = 1f - t / 0.26f; val n = 9; val turn = (t * 24f).toInt(); var px = x + 1.15f; var py = f.mid + 0.35f; val x0 = px; val y0 = py
        for (i in 1..n) { val u = i / n.toFloat(); val w = 0.75f * sn(u * PIF); val qx = x0 + (f.boltX - x0) * u; val qy = y0 + (f.boltY - y0) * u + w * (rnd(i + turn * 17, 71) - 0.5f) * 1.6f; s.beam(px, py, 0.3f, 0.085f * k, qx, qy, 0.3f, 0.070f * k, 0xEAF1FF, k); s.beam(px, py, 0.28f, 0.26f * k, qx, qy, 0.28f, 0.22f * k, 0x6F9CFF, 0.5f * k); if (i % 3 == 1) s.beam(qx, qy, 0.3f, 0.045f * k, qx + 0.9f, qy + 1.3f * (rnd(i + turn * 7, 72) - 0.5f), 0.3f, 0.012f, 0xBFD4FF, 0.9f * k); px = qx; py = qy }
        s.spark(Shot.HALO, f.boltX, f.boltY, 0.4f, 2.6f * k, 0xA8C4FF, 0.9f * k)
    }
    private fun parts(s: Shot) { for (i in 0 until PARTS) { val o = i * 11; val l = p[o + 7]; if (l <= 0f) continue; val t = l / p[o + 8]; val k = p[o + 10].toInt(); if (k == STARLET) s.put(Props.star, p[o], p[o + 1], p[o + 2], p[o + 6] * min(1f, t * 3f), l * 7f) else s.spark(k, p[o], p[o + 1], p[o + 2], p[o + 6] * (0.4f + 0.6f * t), p[o + 9].toInt(), min(1f, t * 2f)) } }
    companion object { fun wide(asp: Float) = ((asp - 0.5f) / 0.9f).coerceIn(0f, 1f)
        private const val PARTS = 260; private const val STARLET = 20 }
}
