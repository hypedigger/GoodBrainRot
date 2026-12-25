package com.goodbrainrot.app.ui.lab

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * La lumière. Un fin faisceau blanc traverse un prisme qu'on fait tourner du doigt : bien placé, il s'ouvre en arc-en-ciel sur le
 * carton blanc. Un verre d'eau, glissé en travers, le fait aussi, en plus petit. Trois lampes de couleur se mélangent sur l'écran.
 */
internal class RainbowPlay(st: LabStage) : Play(st) {
    override val lab = Lab.RAINBOW
    override fun look(tall: Boolean) = if (tall) Look(0f, 1.12f, 0.92f, 45f, 2.12f, 2.9f, 44f, 3.1f) else Look(0f, 0.86f, 0.26f, 33f, 4.10f, 2.16f, 34f, 2.6f)

    private val tall = st.tall; private val cz = if (tall) 1.12f else 0.90f; private val R = RainbowProps.R
    // ---- le faisceau blanc
    private val sx = if (tall) -1.42f else -1.72f; private val sz = cz + (if (tall) 1.22f else 0.92f); private val dx: Float; private val dz: Float
    private val fan = Fan(40, 5); private val sp = Spectrum(9000); private val prism = Optic(false); private val glass = Optic(true); private var round = false
    /** 0 : à sa place de repos ; 1 : dans la lumière. */
    private var kp = 1f; private var kg = 0f; private var slide = 0f; private val parkX = if (tall) -0.62f else -2.95f; private val parkZ = if (tall) 3.06f else 0.60f; private var rest = 0f
    private var push = 0f; private var drawnTurn = 0f; private var reach = 0f; private var got = 0f; private var used = false
    // ---- les lampes de couleur : ronds sur l'écran, en (angle, hauteur)
    private val on = BooleanArray(3); private val glow = FloatArray(3); private val ang = floatArrayOf(-0.62f, 0.02f, 0.66f); private val high = floatArrayOf(1.10f, 1.10f, 1.10f); private val flat = FloatArray(3); private var mixed = 0
    private val tx = FloatArray(3) { if (tall) 0.46f + it * 0.62f else 2.42f + it * 0.62f }; private val tz = if (tall) 3.10f else 1.35f
    private var grab = NONE; private var which = 0; private var fx = 0f; private var fy = 0f; private var ox = 0f; private var oy = 0f; private val o3 = FloatArray(3); private val was = FloatArray(12) { 99f }; private var last = false; private val keep = FloatArray(40); private val hat = FloatArray(40); private val mids = Array(40) { FloatArray(5) }

    init {
        val l = hypot(sx, sz - cz); dx = -sx / l; dz = (cz - sz) / l
        // on commence avec un large arc-en-ciel bien clair, au milieu de l'écran
        // et de la marge des deux côtés : un petit mouvement ne doit pas l'éteindre d'un coup
        val good = FloatArray(360); for (k in 0 until 360) { prism.x = 0f; prism.z = cz; prism.turn = k * TAU / 360; fan.trace(prism, sx, sz, dx, dz, WIDE, 0f, cz, R); var on = 0; var mid = 0f; val m = fan.rays / 2; for (c in 0 until fan.colours) { val p = fan.paths[c][m]; val a = angle(p.x[p.n - 1], p.z[p.n - 1]); if (p.n == 4 && p.power > 0.35f && abs(a) < 0.95f && fan.paths[c][0].n == 4 && fan.paths[c][fan.rays - 1].n == 4) { on++; mid += a / fan.colours } }
            good[k] = if (on < fan.colours) -1f else min(spread(), 0.62f) + 0.30f * fan.bright - 0.12f * abs(mid) }
        var best = -9f; for (k in 0 until 360) { if (good[k] < 0f) continue; var q = good[k]; for (e in 1..MARGIN) { if (good[(k + e) % 360] < 0f || good[(k + 360 - e) % 360] < 0f) q -= 0.5f / MARGIN * (MARGIN + 1 - e) }; if (q > best) { best = q; rest = k * TAU / 360 } }
        prism.turn = rest; light()
    }
    override val messy: Boolean get() = on.any { it } || round
    override fun reset() { on.fill(false); round = false; prism.turn = rest; slide = 0f; mixed = 0; got = 0f }
    override fun state() = "tour ${prism.turn} verre $round $slide ouverture $reach clarté ${fan.bright} lampes ${on.joinToString()}"

    /** Largeur d'écran couverte par les couleurs (radians). */
    private fun spread(): Float { var lo = 9f; var hi = -9f; val m = fan.rays / 2; for (c in 0 until fan.colours) { val p = fan.paths[c][m]; if (p.power < 0.12f) continue; val a = angle(p.x[p.n - 1], p.z[p.n - 1]); if (abs(a) > RainbowProps.SPAN) continue; lo = min(lo, a); hi = max(hi, a) }; return if (hi < lo) 0f else hi - lo }
    /** Place sur l'écran : 0 au fond, positif à droite. */
    private fun angle(x: Float, z: Float) = kotlin.math.atan2(x, cz - z)

    // ------------------------------------------------------------------ le doigt
    /** Le point de l'écran sous le doigt : (angle, hauteur). */
    private fun onScreen(x: Float, y: Float): Boolean { val r = st.aim(x, y); val a = r[0]; val b = r[2] - cz; val q = r[3] * r[3] + r[5] * r[5]; val h = a * r[3] + b * r[5]; val d = h * h - q * (a * a + b * b - R * R); if (d <= 0f) return false; val t = (-h + sqrt(d)) / q; o3[0] = angle(a + r[3] * t, cz + b + r[5] * t); o3[1] = r[1] + r[4] * t; return true }
    private fun ground(x: Float, y: Float) { val r = st.aim(x, y); val k = (0.3f - r[1]) / r[4]; o3[0] = r[0] + r[3] * k; o3[1] = r[2] + r[5] * k }
    override fun down(x: Float, y: Float): Boolean {
        fx = x; fy = y; grab = NONE
        if (onScreen(x, y)) { var g = SPOT * 1.05f; for (k in 0..2) if (on[k]) { val d = hypot((o3[0] - ang[k]) * R, o3[1] - high[k]); if (d < g) { g = d; which = k; grab = DISC; ox = ang[k] - o3[0]; oy = high[k] - o3[1] } }; if (grab == DISC) return true }
        var g = 40f; for (k in 0..2) { val d = st.gap(x, y, tx[k], 0.30f, tz); if (d < g) { g = d; which = k; grab = TORCH } }; if (st.gap(x, y, parkX, 0.32f, parkZ) < 52f) grab = PARK; if (grab != NONE) { st.cue(Cue.GRAB); return true }
        ground(x, y); if (hypot(o3[0], o3[1] - cz) < 1.25f) { grab = OPTIC; ox = o3[0]; oy = o3[1]; st.cue(Cue.GRAB); return true }; return false
    }
    override fun move(x: Float, y: Float) {
        when (grab) {
            OPTIC -> { used = true; ground(x, y); val a = o3[0]; val b = o3[1]; if (round) slide = (slide + (a - ox) * -dz + (b - oy) * dx).coerceIn(-0.62f, 0.62f) else { val rx = (a + ox) / 2; val rz = (b + oy) / 2 - cz; val q = max(0.30f, rx * rx + rz * rz); prism.turn += (rz * (a - ox) - rx * (b - oy)) / q }; ox = a; oy = b }
            DISC -> if (onScreen(x, y)) { ang[which] = (o3[0] + ox).coerceIn(-1.05f, 1.05f); high[which] = (o3[1] + oy).coerceIn(0.46f, 1.18f) }
            TORCH -> { if (!on[which]) toggle(which); ang[which] = (ang[which] + (x - fx) / st.dp * 0.0075f).coerceIn(-1.05f, 1.05f); high[which] = (high[which] - (y - fy) / st.aspect / st.dp * 0.008f).coerceIn(0.46f, 1.18f) }
        }
        fx = x; fy = y
    }
    override fun up(tap: Boolean) { if (tap) { if (grab == TORCH) toggle(which) else if (grab == PARK) swap() else if (grab == OPTIC && !round) push = 0.52f } else if (grab == PARK) swap(); grab = NONE }
    
    private fun toggle(k: Int) { on[k] = !on[k]; st.cue(Cue.TICK); if (!on[k]) mixed = 0 }
    private fun swap() { round = !round; got = 0f; st.cue(Cue.SLIDE) }

    // ------------------------------------------------------------------ le temps qui passe
    override fun step(dt: Float) {
        kp = (kp + (if (round) -dt else dt) * 1.7f).coerceIn(0f, 1f); kg = (kg + (if (round) dt else -dt) * 1.7f).coerceIn(0f, 1f); if (push > 0f) { val d = min(push, dt * 1.6f); push -= d; prism.turn += d }
        hint = if (st.idle > 4f && !used && !round) { val p = (st.idle - 4f) % 3.6f; 0.055f * sn(p * 5f) * ss(0f, 0.2f, p) * ss(1.5f, 0.9f, p) } else 0f
        val turn = prism.turn; prism.turn += hint; val a = ss(0f, 1f, kp); val b = ss(0f, 1f, kg); prism.x = parkX * (1 - a); prism.z = mixf(parkZ, cz, a); val u = slide * b; glass.x = parkX * (1 - b) - dz * u; glass.z = mixf(parkZ, cz, b) + dx * u; light(); drawnTurn = prism.turn; prism.turn = turn
        val open = if (round) reach > 0.065f && kg > 0.99f else reach > 0.24f && kp > 0.99f; got = if (open && fan.bright > 0.45f && used) got + dt else 0f; if (got > 0.35f && got < 9f) { got = 10f; st.find(if (round) Find.WATER else Find.RAINBOW); st.cue(Cue.CLINK, 0.6f) }
        for (k in 0..2) { glow[k] = ease(glow[k], if (on[k]) 1f else 0f, 12f, dt); flat[k] = ang[k] * R }
        var m = 0; for (k in 0..2) if (on[k]) m = m or (1 shl k); var pair = 0; if (m == 7 && Spots.meet(flat, high, SPOT, 7, 0.60f)) pair = 2 else for (q in intArrayOf(3, 5, 6)) if (m and q == q && Spots.meet(flat, high, SPOT, q, 0.78f)) pair = max(pair, 1)
        if (pair > mixed) { hold += dt; if (hold > 0.3f) { mixed = pair; hold = 0f; st.find(if (pair == 2) Find.WHITE else Find.MIX) } } else hold = 0f
    }
    private var hold = 0f; private var hint = 0f

    // ------------------------------------------------------------------ la lumière, morceau par morceau
    private fun v(x: Float, y: Float, z: Float, e: Float, r: Float, g: Float, b: Float, s: Float) { val o = sp.v; if (sp.n >= sp.max) return; o.put(x); o.put(y); o.put(z); o.put(e); o.put(r); o.put(g); o.put(b); o.put(s); sp.n++ }
    private fun floor(p: Path, q: Path, i: Int, e0: Float, e1: Float, r: Float, g: Float, b: Float, s0: Float, s1: Float, f0: Float = e0, f1: Float = e1) {
        val y = 0.014f; v(p.x[i], y, p.z[i], e0, r, g, b, s0); v(q.x[i], y, q.z[i], e1, r, g, b, s0); v(q.x[i + 1], y, q.z[i + 1], f1, r, g, b, s1); v(p.x[i], y, p.z[i], e0, r, g, b, s0); v(q.x[i + 1], y, q.z[i + 1], f1, r, g, b, s1); v(p.x[i + 1], y, p.z[i + 1], f0, r, g, b, s1)
    }
    /** Le faisceau dans l'air : à peine visible, de la table jusqu'à sa hauteur. */
    private fun air(p: Path, i: Int, r: Float, g: Float, b: Float, s0: Float, s1: Float) {
        val h = RainbowProps.TALL - 0.02f; val a = p.x[i]; val c = p.z[i]; val d = p.x[i + 1]; val f = p.z[i + 1]; v(a, 0.014f, c, 0f, r, g, b, s0); v(d, 0.014f, f, 0f, r, g, b, s1); v(d, h, f, 1f, r, g, b, s1); v(a, 0.014f, c, 0f, r, g, b, s0); v(d, h, f, 1f, r, g, b, s1); v(a, h, c, 1f, r, g, b, s0)
    }
    private fun wall(a0: Float, a1: Float, e0: Float, e1: Float, r: Float, g: Float, b: Float, s: Float) {
        if (abs(a0) > RainbowProps.SPAN - 0.02f || abs(a1) > RainbowProps.SPAN - 0.02f) return; val q = R - 0.008f; val n = max(1, (abs(a1 - a0) / 0.12f + 0.99f).toInt())
        for (k in 0 until n) { val u = k / n.toFloat(); val w = (k + 1f) / n; val a = mixf(a0, a1, u); val c = mixf(a0, a1, w); val ea = mixf(e0, e1, u); val ec = mixf(e0, e1, w); val xa = sn(a) * q; val za = cz - cs(a) * q; val xc = sn(c) * q; val zc = cz - cs(c) * q
            for (j in 0..1) { val y0 = if (j == 0) 0.012f else 0.54f; val y1 = if (j == 0) 0.54f else 0.68f; val s1 = if (j == 0) s else 0f; v(xa, y0, za, ea, r, g, b, s); v(xc, y0, zc, ec, r, g, b, s); v(xc, y1, zc, ec, r, g, b, s1); v(xa, y0, za, ea, r, g, b, s); v(xc, y1, zc, ec, r, g, b, s1); v(xa, y1, za, ea, r, g, b, s1) } }
    }
    /** Vers l'avant, il n'y a plus d'écran : la trace s'éteint. */
    private fun out(x: Float, z: Float) = if (abs(angle(x, z)) < RainbowProps.SPAN) 1f else 0f
    private fun same(i: Int, a: Float): Boolean { val s = abs(was[i] - a) < 1e-5f; was[i] = a; return s }
    private fun light() {
        // rien n'a bougé : la lumière d'avant sert encore
        val o = if (round) glass else prism; var k0 = same(0, o.x) and same(1, o.z) and same(2, o.turn); for (k in 0..2) k0 = k0 and same(3 + k * 3, ang[k]) and same(4 + k * 3, high[k]) and same(5 + k * 3, glow[k]); if (k0 && was[2] == o.turn && sp.n > 0 && last == round) return; last = round; fan.trace(o, sx + dx * 0.02f, sz + dz * 0.02f, dx, dz, WIDE, 0f, cz, R); reach = spread(); sp.v.clear(); sp.n = 0; val end1 = fan.rays - 1; val m = fan.rays / 2; val gain = min(4.2f, 1f + reach * R / WIDE * 0.42f)
        for (c in 0 until fan.colours) { val p = fan.paths[c][m]; val o = mids[c]; o[0] = p.x[p.n - 1]; o[1] = p.z[p.n - 1]; o[2] = p.n.toFloat(); o[3] = p.dx; o[4] = p.dz }; for (c in 0 until fan.colours) join(c)
        // une couleur seule qui rebondit dans le verre s'éteint : on ne montre un chemin que si presque toutes les couleurs le suivent
        for (c in 0 until fan.colours) { val a = fan.paths[c][m]; var with = 0; for (d in 0 until fan.colours) { val b = fan.paths[d][m]; if (b.n == a.n && a.dx * b.dx + a.dz * b.dz > 0.3f) with++ }; keep[c] = ss(0.40f, 0.75f, with / fan.colours.toFloat()) }; for (c in 0 until fan.colours) for (p in fan.paths[c]) p.power *= keep[c]
        for (c in 0 until fan.colours) { val ps = fan.paths[c]; val r = fan.tints[c * 3]; val g = fan.tints[c * 3 + 1]; val b = fan.tints[c * 3 + 2]
            for (k in 0 until end1) { val p = ps[k]; val q = ps[k + 1]; val e0 = 2f * k / end1 - 1; val e1 = 2f * (k + 1) / end1 - 1; val f0 = mixf(e0, 0.62f + 0.38f * abs(e0), hat[c]); val f1 = mixf(e1, 0.62f + 0.38f * abs(e1), hat[c]); val same = p.n == q.n && p.dx * q.dx + p.dz * q.dz > (if (round) 0.80f else 0.985f)
                // deux rayons voisins restent une bande tant qu'ils suivent le même chemin
                for (i in 0 until min(p.n, q.n) - 1) { val end = i == p.n - 2 || i == q.n - 2; if (i > 0 && (if (end) !same else hypot(p.x[i + 1] - q.x[i + 1], p.z[i + 1] - q.z[i + 1]) > 0.30f)) break
                    val w = if (end && p.through) sat(WIDE / end1 / max(1e-3f, hypot(p.x[i + 1] - q.x[i + 1], p.z[i + 1] - q.z[i + 1]))) else 1f; val s = 0.80f * (if (i == 0) 1f else p.power); floor(p, q, i, e0, e1, r, g, b, s, s * (if (end && p.through) gain * mixf(0.45f, 1f, w) else 1f) * (if (end) out(p.x[i + 1], p.z[i + 1]) else 1f), if (end) f0 else e0, if (end) f1 else e1) }
                if (same && p.power > 0.02f) { var a0 = angle(p.x[p.n - 1], p.z[p.n - 1]); var a1 = angle(q.x[q.n - 1], q.z[q.n - 1]); if (abs(a1 - a0) < 0.6f) { val w = abs(a1 - a0); if (w < 0.003f && hat[c] < 0.01f) { val c1 = (a0 + a1) / 2; a0 = c1 - 0.0015f; a1 = c1 + 0.0015f }; wall(a0, a1, f0, f1, r, g, b, 0.95f * p.power * gain * mixf(0.40f, 1f, sat(WIDE / end1 / (w * R + 1e-3f)))) } } }
            val p = ps[m]; for (i in 0 until p.n - 1) { if (i > 0 && i < p.n - 2) continue; val s = 0.10f * (if (i == 0) 1f else p.power); air(p, i, r, g, b, s, s * (if (i > 0) gain else 1f)) } }
        val p = fan.mirror[0]; val q = fan.mirror[1]; if (p.power > 0f && q.power > 0f && p.n == 3 && q.n == 3 && p.dx * q.dx + p.dz * q.dz > 0.9f) { val s = min(0.55f, p.power * 1.6f); floor(p, q, 1, -1f, 1f, 1f, 1f, 1f, s, s * 0.8f * out(p.x[2], p.z[2])); wall(angle(p.x[2], p.z[2]), angle(q.x[2], q.z[2]), -1f, 1f, 1f, 1f, 1f, s) }
        for (k in 0..2) if (glow[k] > 0.01f) { val r = if (k == 0) 1f else 0.02f; val g = if (k == 1) 1f else if (k == 2) 0.10f else 0.02f; val b = if (k == 2) 1f else 0.02f; val s = 0.90f * glow[k]; val n = 40; val f = R - 0.010f
            for (i in 0 until n) { val a = i * TAU / n; val c = (i + 1) * TAU / n; val u = ang[k] + cs(a) * SPOT / R; val w = ang[k] + cs(c) * SPOT / R; v(sn(ang[k]) * f, high[k], cz - cs(ang[k]) * f, 0f, r, g, b, s); v(sn(u) * f, high[k] + sn(a) * SPOT, cz - cs(u) * f, 1f, r, g, b, s); v(sn(w) * f, high[k] + sn(c) * SPOT, cz - cs(w) * f, 1f, r, g, b, s)
                // le cône dans l'air
                if (i % 2 == 0) { val t = nose(k); v(t[0], t[1], t[2], 0f, r, g, b, 0.030f * glow[k]); v(sn(u) * f, high[k] + sn(a) * SPOT, cz - cs(u) * f, 0f, r, g, b, 0.012f * glow[k]); val a2 = (i + 2) * TAU / n; val w2 = ang[k] + cs(a2) * SPOT / R; v(sn(w2) * f, high[k] + sn(a2) * SPOT, cz - cs(w2) * f, 0f, r, g, b, 0.012f * glow[k]) } } }
        sp.v.clear()
    }
    /**
     * Deux couleurs voisines qui s'écartent : chaque bande devient une bosse douce qui va jusqu'au milieu de ses voisines (ou un
     * nombre rond de fois plus loin). Leur somme est alors égale partout, et l'arc-en-ciel reste continu quelle que soit sa largeur.
     */
    private fun join(c: Int) {
        val ps = fan.paths[c]; val e = fan.rays - 1; val m = e / 2; val mid = ps[m]; hat[c] = 0f; if (!mid.through) return; val a = if (ps[0].n == mid.n) ps[0] else mid; val b = if (ps[e].n == mid.n) ps[e] else mid; val wide = if (a === mid || b === mid) 1f else 2f; if (a === b) return; val l = mid.n - 1; val x = mids[c][0]; val z = mids[c][1]; val sx = a.x[l] - b.x[l]; val sz = a.z[l] - b.z[l]
        // vers la voisine de chaque côté ; au bout de l'arc-en-ciel, le même écart de l'autre côté
        var ux = 0f; var uz = 0f; var vx = 0f; var vz = 0f; var n = 0
        for (d in intArrayOf(-1, 1)) { val o = mids.getOrNull(c + d) ?: continue; if (o[2] != a.n.toFloat() || o[3] * a.dx + o[4] * a.dz < 0.9f) continue; val gx = o[0] - x; val gz = o[1] - z; if (hypot(gx, gz) > 0.5f) continue; if (gx * sx + gz * sz > 0f) { ux = gx; uz = gz; n = n or 1 } else { vx = gx; vz = gz; n = n or 2 } }
        if (n == 0) return; if (n == 2) { ux = -vx; uz = -vz } else if (n == 1) { vx = -ux; vz = -uz }; val half = hypot(sx, sz) / wide; val g = (hypot(ux, uz) + hypot(vx, vz)) / 2; if (g < 1e-5f) return; hat[c] = ss(0.06f, 0.20f, g / max(half, 1e-5f)); if (hat[c] <= 0f) return
        val times = max(1f, kotlin.math.ceil(half / g - 0.02f)); for (k in 0..e) { if (ps[k].n != mid.n) { if (hat[c] < 0.5f) continue; for (j in 0 until l) { ps[k].x[j] = if (j == 0) ps[k].x[0] else mid.x[j]; ps[k].z[j] = if (j == 0) ps[k].z[0] else mid.z[j] }; ps[k].x[l] = x; ps[k].z[l] = z; ps[k].n = mid.n; ps[k].power = mid.power; ps[k].dx = mid.dx; ps[k].dz = mid.dz; ps[k].through = true }; val t = (2f * k / e - 1); val q = abs(t) * times; ps[k].x[l] = mixf(ps[k].x[l], x + (if (t < 0f) ux else vx) * q, hat[c]); ps[k].z[l] = mixf(ps[k].z[l], z + (if (t < 0f) uz else vz) * q, hat[c]) }
    }
    /** Les arêtes du cristal accrochent la lumière. */
    private val shine = Spectrum(400); private val top = FloatArray(6)
    private fun edges(hop: Float) {
        prism.place(); val q = shine.v; q.clear(); shine.n = 0; val e = st.shot.eye; val y0 = 0.035f + hop; val y1 = y0 + RainbowProps.TALL - 0.03f; val mx = prism.x; val mz = prism.z; for (k in 0..5) top[k] = if (k % 2 == 0) mx + (prism.pts[k] - mx) * 0.965f else mz + (prism.pts[k] - mz) * 0.965f
        fun line(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, s: Float, t: Float = s * 0.55f) { val ux = bx - ax; val uy = by - ay; val uz = bz - az; val vx = e[0] - ax; val vy = e[1] - ay; val vz = e[2] - az; var nx = uy * vz - uz * vy; var ny = uz * vx - ux * vz; var nz = ux * vy - uy * vx; val l = 0.011f / sqrt(nx * nx + ny * ny + nz * nz); nx *= l; ny *= l; nz *= l
            fun p(x: Float, y: Float, z: Float, d: Float, f: Float) { q.put(x + nx * d); q.put(y + ny * d); q.put(z + nz * d); q.put(d); q.put(0.95f); q.put(0.97f); q.put(1f); q.put(f); shine.n++ }; p(ax, ay, az, -1f, s); p(ax, ay, az, 1f, s); p(bx, by, bz, 1f, t); p(ax, ay, az, -1f, s); p(bx, by, bz, 1f, t); p(bx, by, bz, -1f, t) }
        for (k in 0..2) { val j = (k + 1) % 3; val a = top[k * 2]; val b = top[k * 2 + 1]; val c = top[j * 2]; val d = top[j * 2 + 1]; val face = ((a + c) / 2 - mx) * (e[0] - mx) + ((b + d) / 2 - mz) * (e[2] - mz); line(a, y1, b, c, y1, d, if (face > 0f) 0.80f else 0.52f); if (face > 0f) line(a, y0, b, c, y0, d, 0.22f); val near = (a - mx) * (e[0] - mx) + (b - mz) * (e[2] - mz); line(a, y1, b, a, y0, b, if (near > 0f) 0.70f else 0.16f) }
        // le bord de l'eau
        val wy = 0.057f + LEVEL + 0.55f * sn(kg * PI.toFloat()); for (k in 0 until 32) { val a = k * TAU / 32; val c = (k + 1) * TAU / 32; val l = Optic.R - 0.012f; line(glass.x + sn(a) * l, wy, glass.z + cs(a) * l, glass.x + sn(c) * l, wy, glass.z + cs(c) * l, 0.20f + 0.14f * cs(a), 0.20f + 0.14f * cs(c)) }; q.clear()
    }
    private fun yaw(k: Int): Float { val a = sn(ang[k]) * R; val b = cz - cs(ang[k]) * R; return kotlin.math.atan2(tx[k] - a, tz - b) }
    private fun nose(k: Int): FloatArray { val y = yaw(k); val f = RainbowProps.NOSE * cs(RainbowProps.LEAN); o3[0] = tx[k] - sn(y) * f; o3[1] = RainbowProps.HIGH + RainbowProps.NOSE * sn(RainbowProps.LEAN); o3[2] = tz - cs(y) * f; return o3 }

    // ------------------------------------------------------------------ ce qu'on voit
    override fun draw(s: Shot) {
        val P = RainbowProps; s.dim = DARK; s.room = 0.60f; s.spectrum = sp; st.put(P.screen, How.SOLID, 0f, 0f, cz, cast = 0.5f); st.put(P.paper, How.SOLID, 0f, 0f, cz, cast = 0.3f)
        val y = kotlin.math.atan2(-dz, dx); st.put(P.lantern, How.SOLID, sx, 0f, sz, 1f, y); val t = st.put(P.slit, How.SOLID, sx, 0f, sz, 1f, y); t.glow[0] = 1f; t.glow[1] = 0.94f; t.glow[2] = 0.82f; t.glow[3] = 3f
        val hopP = 0.55f * sn(kp * PI.toFloat()); val hopG = 0.55f * sn(kg * PI.toFloat()); val c = s.put(P.prism, How.CLEAR, 0xF6FBFF); M4.set(c.m, prism.x, hopP, prism.z, 1f, drawnTurn); c.glow[0] = 1.5f; c.tint[3] = 0.42f; edges(hopP); s.spark = shine
        val g = P.tumbler; val gy = 0.057f + hopG; st.put(g.shell, How.GLASS, glass.x, gy, glass.z); val w = st.put(g.inside, How.CLEAR, glass.x, gy, glass.z, tint = 0xA6D0E2); w.cut[1] = 1f; w.cut[3] = gy + LEVEL; w.glow[0] = 1.33f; w.glow[1] = 0.13f; w.tint[3] = 0.55f
        for (k in 0..2) { val a = yaw(k); st.put(P.torch, How.SOLID, tx[k], 0f, tz, 1f, a, PAINT[k]); st.put(P.torchRim, How.SOLID, tx[k], 0f, tz, 1f, a); val l = st.put(P.lens, How.SOLID, tx[k], 0f, tz, 1f, a, PAINT[k]); l.glow[0] = if (k == 0) 1f else 0.10f; l.glow[1] = if (k == 1) 1f else 0.10f; l.glow[2] = if (k == 2) 1f else 0.10f; l.glow[3] = 2.6f * glow[k] }
        s.lamp(1, sx + dx * 0.5f, 0.45f, sz + dz * 0.5f, 1.6f, 0.9f, 0.85f, 0.75f); val m = fan.paths[fan.colours / 2][fan.rays / 2]; if (m.power > 0.1f) { val a = angle(m.x[m.n - 1], m.z[m.n - 1]); s.lamp(2, sn(a) * R * 0.72f, 0.5f, cz - cs(a) * R * 0.72f, 1.8f, 0.55f, 0.6f, 0.55f) }
    }
    override fun mini(s: Shot, x: Float, y: Float, z: Float, k: Float) { val q = 0.62f * k; val c = s.put(RainbowProps.arc); M4.set(c.m, x, y, z, q * 1.75f, 0.12f); c.glow[0] = 1f; c.glow[1] = 1f; c.glow[2] = 1f; c.glow[3] = 0.12f }

    companion object {
        /** Largeur du faisceau ; rayon des ronds de couleur ; ce qui reste de la grande lampe quand on joue avec la lumière. */
        const val MARGIN = 8; const val WIDE = 0.10f; const val SPOT = 0.42f; const val DARK = 0.24f; const val LEVEL = 0.60f
        private const val NONE = 0; private const val OPTIC = 1; private const val DISC = 2; private const val TORCH = 3; private const val PARK = 4; private val PAINT = intArrayOf(0xB01E1C, 0x1F8A3A, 0x2450B4)
    }
}
