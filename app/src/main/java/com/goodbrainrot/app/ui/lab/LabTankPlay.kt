package com.goodbrainrot.app.ui.lab

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Flotte ou coule. On plonge ce qu'on veut dans l'aquarium. La boule de pâte à modeler coule ; un toucher en fait un bateau, qui
 * flotte et porte des billes, jusqu'à la bille de trop.
 */
internal class TankPlay(st: LabStage) : Play(st) {
    override val lab = Lab.TANK
    override fun look(tall: Boolean) = if (tall) Look(0f, 1.16f, 0.92f, 38f, 2.12f, 2.9f, 44f, 3.0f) else Look(0f, 0.86f, 0.30f, 27f, 4.10f, 2.16f, 34f, 2.6f)

    private class Item(val b: Bather, val mesh: Mesh, val word: Word?, val tint: Int = 0xFFFFFF, val scale: Float = 1f) { /** Où en est son saut vers l'eau ; -1 : il ne saute pas. */ var hop = -1f; var gx = 0f; var gz = 0f; var fizz = 0f; var lap = 0f }
    private val tall = st.tall; private val tk = if (tall) TankProps.TALL else TankProps.LOW; private val cz = if (tall) 0.36f else 0.50f; private val items: List<Item>; private val clay: Item
    private var carry: Item? = null; private var fx = 0f; private var fy = 0f; private var level = tk.full; private var over = 0f; private var used = false
    /** La pâte change de forme : 0 boule, 1 bateau. */
    private var shape = 0f; private var all = false; private var sailed = false; private var loaded = false; /** Le bateau a flotté avec sa charge. */ private var bore = false; private val o3 = FloatArray(3); private val m = FloatArray(16)
    // ---- l'eau qui bouge : ronds à la surface, gouttes
    private val rings = FloatArray(12 * 4); private var ring = 0; private val drops = FloatArray(DROPS * 7); private var drop = 0; private var seed = 0; private val lines = Spectrum(6000); private var wave = 0f; private var hint = 0f

    init {
        val P = TankProps; val flat = Q.euler(0f); val lie = -PI.toFloat() / 2
        fun a(w: Stuff, mesh: Mesh, word: Word?, x: Float, z: Float, yaw: Float, tall: Float, r: Float, v: Float, tint: Int = 0xFFFFFF, scale: Float = 1f, rest: FloatArray = Q.euler(yaw), wet: FloatArray = Q.euler(yaw + 0.7f)) = Item(Bather(w, x, z, tall, r, rest, wet, v), mesh, word, tint, scale)
        val s = if (tall) floatArrayOf(-1.55f, 1.78f, -0.72f, 1.86f, 0.20f, 1.84f, 1.35f, 1.84f, -1.42f, 2.82f, -0.30f, 2.86f, 0.62f, 2.66f, 1.02f, 2.98f, 1.40f, 2.62f)
            else floatArrayOf(-2.62f, -0.35f, -3.30f, 0.30f, -2.58f, 0.72f, -3.05f, 1.50f, 2.85f, -0.20f, 3.10f, 0.70f, 2.35f, 1.30f, 2.75f, 1.62f, 3.20f, 1.52f)
        clay = a(Stuff.CLAY, P.lump, null, s[10], s[11], 0.2f, 0.49f, 0.30f, 0.055f)
        items = listOf(a(Stuff.CORK, P.cork, Word.CORK, s[0], s[1], 0f, 0.36f, 0.20f, 0.022f, wet = Q.euler(0.4f, 0f, 0.18f)), a(Stuff.APPLE, P.apple, Word.APPLE, s[2], s[3], 0.5f, 0.44f, 0.27f, 0.055f, scale = 1.05f, wet = Q.euler(1.1f, 0.15f, -0.35f)), a(Stuff.WOOD, P.block, Word.BLOCK, s[4], s[5], -0.35f, 0.26f, 0.34f, 0.055f),
            a(Stuff.PEBBLE, P.pebble, Word.PEBBLE, s[6], s[7], 0.4f, 0.34f, 0.28f, 0.045f), a(Stuff.KEY, MagnetProps.key, Word.IRON_KEY, s[8], s[9], 0f, 0.09f, 0.34f, 0.006f, scale = 1.15f, rest = Q.euler(0.8f, lie), wet = Q.euler(1.7f, lie)), clay,
            a(Stuff.MARBLE, P.marble, Word.BALL, s[12], s[13], 0.3f, 0.27f, 0.15f, 0.010f, 0x1D3F9C), a(Stuff.MARBLE, P.marble, Word.BALL, s[14], s[15], 1.9f, 0.27f, 0.15f, 0.010f, 0xB06A0A), a(Stuff.MARBLE, P.marble, Word.BALL, s[16], s[17], 3.1f, 0.27f, 0.15f, 0.010f, 0x941E12))
    }
    override val messy: Boolean get() = items.any { it.b.at != Bather.At.HOME }
    override fun reset() { for (i in items) i.b.home(); clay.b.boat = false; all = false; sailed = false; loaded = false; bore = false }
    override fun state() = "niveau $level ; " + items.joinToString { "${it.b.what}:${it.b.at}:%.2f".format(it.b.y) } + " ; bateau ${clay.b.boat} billes ${clay.b.cargo}"

    // ------------------------------------------------------------------ le doigt
    private fun mid(i: Item) = i.b.y + (if (i.b.boat) 0.18f else i.b.tall * 0.5f)
    override fun down(x: Float, y: Float): Boolean { fx = x; fy = y; var g = 48f; var best: Item? = null; for (i in items) { if (i.b.at == Bather.At.BACK) continue; val q = st.gap(x, y, i.b.x, mid(i), i.b.z) * (if (i.b.at == Bather.At.ABOARD) 0.8f else 1f); if (q < g) { g = q; best = i } }; carry = best; if (best != null) { st.cue(Cue.GRAB); return true }; if (inTank(x, y)) { splash(o3[0], o3[2], 0.25f); st.cue(Cue.DROP) }; return false }
    private fun inTank(x: Float, y: Float): Boolean { val r = st.aim(x, y); val k = (level - r[1]) / r[4]; o3[0] = r[0] + r[3] * k; o3[2] = r[2] + r[5] * k; return abs(o3[0]) < tk.w && abs(o3[2] - cz) < tk.d }
    override fun move(x: Float, y: Float) { fx = x; fy = y; used = true; val c = carry ?: return; if (c.b.at != Bather.At.HAND) { leave(c); if (c === clay) spill(); c.b.at = Bather.At.HAND } }
    /** Une bille quitte le bateau. */
    private fun leave(i: Item) { if (i.b.at == Bather.At.ABOARD) clay.b.cargo = max(0, clay.b.cargo - 1) }
    private fun spill() { for (i in items) if (i.b.at == Bather.At.ABOARD) i.b.release(); clay.b.cargo = 0 }
    override fun up(tap: Boolean) {
        val c = carry ?: return; carry = null; used = true
        if (c.b.at == Bather.At.HAND) { if (over > 0.5f) c.b.release() else c.b.home(); return }; if (!tap) return
        // la pâte sort de l'eau et change de forme : la boule devient bateau, le bateau redevient boule (sauf s'il a coulé : on peut réessayer)
        if (c === clay && c.b.at != Bather.At.HOME) { spill(); if (!c.b.full) c.b.boat = !c.b.boat; bore = false; c.b.home(); st.cue(Cue.SQUISH); return }
        if (c.b.at == Bather.At.HOME) { c.hop = 0f; c.gx = c.b.x; c.gz = c.b.z; c.b.at = Bather.At.HAND } else { leave(c); c.b.home(); st.cue(Cue.SLIDE) }
    }
    // un toucher suffit : la chose saute toute seule dans l'eau
    private fun leap(c: Item, dt: Float) { if (c.b.at != Bather.At.HAND || c === carry) { c.hop = -1f; return }; c.hop = min(1f, c.hop + dt / 0.65f); val hop = c.hop; val n = items.indexOf(c); val aim = if (c.b.what == Stuff.MARBLE && clay.b.boat && clay.b.at == Bather.At.WATER) clay.b.x else SPOTS[n] * 1.15f; val az = if (aim == clay.b.x && c.b.what == Stuff.MARBLE) clay.b.z else cz + (rnd(n, 8) - 0.5f) * 0.5f; c.b.x = mixf(c.gx, aim, hop); c.b.z = mixf(c.gz, az, hop); c.b.y = mixf(0f, tk.h + 0.12f, hop) + 4f * 0.55f * hop * (1 - hop); if (hop >= 1f) { c.hop = -1f; c.b.release() } }
    /** Porté du bout du doigt : au-dessus de l'établi, puis au-dessus de l'eau dès qu'on monte vers l'aquarium. */
    private fun bring(i: Item, dt: Float) {
        val b = i.b; val r = st.aim(fx, fy - 20f * st.dp * st.aspect); var k = (cz - r[2]) / r[5]; val ty = r[1] + r[4] * k; val tx = r[0] + r[3] * k; k = (0.35f - r[1]) / r[4]; val gx = r[0] + r[3] * k; val gz = r[2] + r[5] * k
        val inside = ss(tk.w + 0.30f, tk.w - 0.10f, abs(tx)); val f = (if (gz < cz + tk.d + 0.10f) 1f else ss(cz + tk.d + 0.75f, cz + tk.d + 0.15f, gz)) * inside; over = f; val lx = tk.w - b.r - 0.05f
        b.x = ease(b.x, mixf(gx, tx.coerceIn(-lx, lx), f), 18f, dt); b.y = ease(b.y, mixf(0.30f, max(tk.h + 0.10f, min(ty, 2.35f)), f), 14f, dt); b.z = ease(b.z, mixf(gz.coerceIn(-1.2f, st.edge - 0.3f), cz, f), 16f, dt); Q.turn(b.q, b.rest, 1f - Math.exp(-6.0 * dt).toFloat())
    }

    // ------------------------------------------------------------------ le temps qui passe
    override fun step(dt: Float) {
        shape = ease(shape, if (clay.b.boat) 1f else 0f, 11f, dt); wave = ease(wave, 0f, 0.7f, dt); for (i in items) if (i.hop >= 0f) leap(i, dt); val floor = TankProps.FLOOR; var full = 0f
        for (i in items) { val b = i.b; when (b.at) {
            Bather.At.HAND -> { if (i === carry) bring(i, dt) }
            Bather.At.BACK -> if (b.back(dt)) st.cue(Cue.TICK, 0.7f)
            Bather.At.FALL, Bather.At.WATER -> { if (board(i)) continue; val old = b.vy; val plop = b.swim(level + tide(b.x, b.z), under(i, floor), dt); if (plop > 0f) { splash(b.x, b.z, 0.35f + 0.65f * plop * min(1f, b.r * 3.4f)); st.cue(Cue.SPLASH, plop) }; if (old < -0.8f && b.vy >= 0f && b.y < floor + 0.2f) st.cue(Cue.CLINK, 0.35f)
                // une traînée de bulles tant qu'elle descend
                if (b.at == Bather.At.WATER && b.vy < -0.35f && b.y + b.tall * 0.4f < level) { i.fizz += dt * (16f + 34f * sat(-b.vy * 0.5f)); while (i.fizz > 1f) { i.fizz -= 1f; bubble(b.x, min(level - 0.05f, b.y + b.tall * (0.3f + 0.8f * rnd(seed, 3))), b.z, b.r) } }
                walls(b, dt); settled(i) }
            Bather.At.ABOARD -> { val n = b.seat; val c = clay.b; val u = (n - 1) * 0.30f; val yaw = 0.35f; b.x = ease(b.x, c.x + cs(yaw) * u, 20f, dt); b.z = ease(b.z, c.z - sn(yaw) * u, 20f, dt); val want = c.y + 0.075f; b.y = if (b.y > want) max(want, b.y - 5f * dt) else want; if (!c.boat || c.at != Bather.At.WATER) b.release() }
            else -> {} }
            // ce qui flotte fait de petits ronds
            if (b.at == Bather.At.WATER && b.y < level && b.afloat(level)) { i.lap += dt * (1f + 2f * abs(b.vy)); if (i.lap > 1.7f) { i.lap = 0f; ripple(b.x, b.z, 0.22f) } }
            if (b.at == Bather.At.WATER) full += b.volume * (if (b.boat) 1.6f * sat((level - b.y) / Buoy.DEEP) else Buoy.under(level - b.y, b.tall)) * 3f }
        apart(dt); level = ease(level, tk.full + full / (4 * tk.w * tk.d), 3f, dt)
        for (k in 0 until 12) if (rings[k * 4 + 3] > 0f) { rings[k * 4 + 2] += dt; if (rings[k * 4 + 2] > 2f) rings[k * 4 + 3] = 0f }
        for (k in 0 until DROPS) { val o = k * 7; if (drops[o + 6] <= 0f) continue; drops[o + 6] -= dt; if (drops[o + 5] >= 90f) { drops[o + 1] += dt * (0.55f + 9f * drops[o + 3]); drops[o] += 0.16f * dt * sn(st.time * 8f + k * 1.7f); if (drops[o + 1] > level - 0.02f) { drops[o + 6] = 0f; ripple(drops[o], drops[o + 2], 0.10f) } } else { drops[o + 4] -= Buoy.G * dt; drops[o] += drops[o + 3] * dt; drops[o + 1] += drops[o + 4] * dt; drops[o + 2] += drops[o + 5] * dt; if (drops[o + 1] < level && abs(drops[o]) < tk.w && abs(drops[o + 2] - cz) < tk.d && drops[o + 4] < 0f) { drops[o + 6] = 0f; if (k % 5 == 0) ripple(drops[o], drops[o + 2], 0.12f) } else if (drops[o + 1] < 0.02f) drops[o + 6] = 0f } }
        hint = if (st.idle > 4f && !used) { val p = (st.idle - 4f) % 3.4f; ss(0f, 0.2f, p) * ss(1.3f, 0.8f, p) } else 0f
    }
    /** Le clapot : léger, il s'amplifie après un plouf puis se calme. */
    private fun tide(x: Float, z: Float) = (0.005f + 0.022f * wave) * (sn(st.time * 2.3f + x * 1.6f) + 0.6f * sn(st.time * 3.4f - x * 2.3f + z * 2f))
    /** Ce qui repose déjà au fond, juste dessous : on se pose dessus. */
    private fun under(i: Item, floor: Float): Float { var f = floor; for (o in items) { if (o === i || o.b.at != Bather.At.WATER || o.b.what == Stuff.KEY || o.b.y > floor + 0.05f || i.b.y < o.b.y + o.b.tall * 0.55f || o.b.boat) continue; val d = hypot(o.b.x - i.b.x, o.b.z - i.b.z); val r = (o.b.r + i.b.r) * 0.62f; if (d < r) f = max(f, floor + o.b.tall * 0.8f * sqrt(1f - d * d / (r * r))) }; return f }
    /** Une bille lâchée au-dessus du bateau tombe dedans. */
    private fun board(i: Item): Boolean {
        val b = i.b; val c = clay.b; if (b.what != Stuff.MARBLE || !c.boat || c.at != Bather.At.WATER || c.cargo >= 3 || b.y > c.y + 0.42f || b.y < c.y + 0.10f || b.vy > 0f || abs(b.x - c.x) > 0.52f || abs(b.z - c.z) > 0.32f) return false
        b.at = Bather.At.ABOARD; b.vy = 0f; b.seat = (0..2).first { n -> items.none { it !== i && it.b.at == Bather.At.ABOARD && it.b.seat == n } }; c.cargo++; c.calm = 0f; if (c.afloat(level)) { bore = true; c.vy -= 0.5f; ripple(c.x, c.z, 0.5f); wave = max(wave, 0.3f) }; st.cue(Cue.CLINK, 0.5f); return true
    }
    private fun walls(b: Bather, dt: Float) { val r = if (b.boat) TankProps.WIDE * TankProps.LONG else b.r; val lx = tk.w - r - 0.04f; val lz = max(0f, tk.d - (if (b.boat) 0.52f else b.r) - 0.04f); b.x = ease(b.x, b.x.coerceIn(-lx, lx), 12f, dt); b.z = ease(b.z, b.z.coerceIn(cz - lz, cz + lz), 12f, dt); if (b.y > TankProps.FLOOR + 0.1f) { b.vx += (sn(st.time * 0.7f + b.hx * 3f) * 0.10f) * dt; b.vz += (cs(st.time * 0.6f + b.hz * 2f) * 0.06f) * dt } }
    /** Deux choses dans l'eau ne se traversent pas : elles se poussent. */
    private fun apart(dt: Float) { for (i in items.indices) for (j in i + 1 until items.size) { val a = items[i].b; val b = items[j].b; if (a.at != Bather.At.WATER || b.at != Bather.At.WATER) continue; val ta = if (a.boat) 0.37f else a.tall; val tb = if (b.boat) 0.37f else b.tall; if (a.y > b.y + tb * 0.85f || b.y > a.y + ta * 0.85f) continue; val ra = if (a.boat) 0.50f else a.r; val rb = if (b.boat) 0.50f else b.r; var dx = b.x - a.x; var dz = b.z - a.z; var d = hypot(dx, dz); if (d < 1e-3f) { dx = 1f; dz = 0.3f; d = 1f }; val gap = (ra + rb) * 0.94f - d; if (gap > 0f) { val k = min(gap, gap * 9f * dt + 0.001f) / d * 0.5f; a.x -= dx * k; a.z -= dz * k; b.x += dx * k; b.z += dz * k; a.vx -= dx * k * 2f; b.vx += dx * k * 2f } } }
    /** Calmée : on dit ce qui s'est passé, une fois par chose. */
    private fun settled(i: Item) {
        val b = i.b; if (b.calm < 0.35f && !(b.boat && b.wetFor > 1.1f)) return
        if (i === clay) { if (b.boat) { if (!sailed && b.afloat(level)) { sailed = true; b.tried = true; st.find(Find.CLAY_BOAT) } else if (bore && !loaded && b.full) { loaded = true; st.find(Find.OVERLOAD) } } else if (!b.tried) { b.tried = true; st.say(Word.LUMP) } }
        else if (!b.tried) { b.tried = true; if (i.b.what != Stuff.MARBLE || items.none { it !== i && it.b.what == Stuff.MARBLE && it.b.tried }) i.word?.let { st.say(it) } }
        if (!all && b.calm > 3f && items.all { o -> o.b.tried || (o.b.what == Stuff.MARBLE && items.any { it.b.what == Stuff.MARBLE && it.b.tried }) }) { all = true; st.find(Find.ALL_WET) }
    }

    // ------------------------------------------------------------------ l'eau
    private fun ripple(x: Float, z: Float, a: Float) { val o = ring * 4; rings[o] = x; rings[o + 1] = z; rings[o + 2] = 0f; rings[o + 3] = a; ring = (ring + 1) % 12 }
    /** Une couronne de gouttes, puis un jet au milieu, et de l'air entraîné sous l'eau. */
    private fun splash(x: Float, z: Float, a: Float) {
        ripple(x, z, a); wave = min(1f, wave + a * 0.7f); val n = (84 * a).toInt(); val r0 = 0.10f + 0.12f * a
        for (k in 0 until n) { val o = drop * 7; drop = (drop + 1) % DROPS; val jet = k % 5 == 0; val t = k * TAU / n + rnd(seed, 1) * 0.5f; val s = (if (jet) 0.25f else 0.9f + 0.9f * rnd(seed, 2)) * sqrt(a); drops[o] = x + cs(t) * (if (jet) 0.03f else r0); drops[o + 1] = level + 0.02f; drops[o + 2] = z + sn(t) * (if (jet) 0.03f else r0); drops[o + 3] = cs(t) * s; drops[o + 4] = (if (jet) 3.8f + 2.4f * rnd(seed, 4) else 2.4f + 2.9f * rnd(seed, 4)) * sqrt(a); drops[o + 5] = sn(t) * s * 0.8f; drops[o + 6] = 1.5f; seed++ }
        if (a > 0.3f) for (k in 0 until (20 * a).toInt()) bubble(x, level - 0.08f - 0.30f * a * rnd(seed, 3), z, 0.16f + 0.14f * a)
    }
    private fun bubble(x: Float, y: Float, z: Float, r: Float) { val o = drop * 7; drop = (drop + 1) % DROPS; val a = rnd(seed, 5) * TAU; val q = r * (0.3f + 0.7f * rnd(seed, 6)); drops[o] = (x + cs(a) * q).coerceIn(-tk.w + 0.06f, tk.w - 0.06f); drops[o + 1] = max(TankProps.FLOOR + 0.03f, y); drops[o + 2] = (z + sn(a) * q).coerceIn(cz - tk.d + 0.06f, cz + tk.d - 0.06f); val g = rnd(seed, 7); drops[o + 3] = 0.016f + 0.044f * g * g; drops[o + 4] = 0f; drops[o + 5] = 99f; drops[o + 6] = 4f; seed++ }
    private fun v(x: Float, y: Float, z: Float, e: Float, s: Float) { val o = lines.v; if (lines.n >= lines.max) return; o.put(x); o.put(y); o.put(z); o.put(e); o.put(0.86f); o.put(0.97f); o.put(1f); o.put(s); lines.n++ }
    // ------------------------------------------------------------------ ce qu'on voit
    override fun draw(s: Shot) {
        val P = TankProps; st.put(tk.stand, How.SOLID, 0f, 0f, cz).air = -1f
        s.pondA[0] = 0f; s.pondA[1] = cz; s.pondA[2] = tk.w - 0.020f; s.pondA[3] = tk.d - 0.020f; s.pondB[0] = P.FLOOR - 0.012f; s.pondB[1] = level; s.pondB[2] = 0.0045f + 0.016f * wave; s.pondB[3] = 1f; rings.copyInto(s.rings)
        for (i in items) { val b = i.b; val lift = if (hint > 0f && i === items[1]) 0.10f * hint * abs(sn(st.time * 7f)) else 0f
            val from = s.n; if (i === clay) { val k = shape; val bob = if (b.at == Bather.At.WATER && b.afloat(level)) 0.05f * wave * sn(st.time * 3.1f) + 0.012f * sn(st.time * 1.9f) else 0f
                if (k < 0.5f) { val t = s.put(P.lump); Q.mat(b.q, t.m, b.x, b.y, b.z); squash(t.m, 1f + 0.7f * k, 1f - 0.9f * k, 1f + 0.35f * k) } else { val q = (k - 0.5f) * 2; val t = s.put(P.hull); M4.set(t.m, b.x, b.y, b.z, 1f, 0.35f, bob, bob * 0.7f); squash(t.m, mixf(0.72f, 1f, q), mixf(0.8f, 1f, q), mixf(0.78f, 1f, q)); if (b.at == Bather.At.WATER && b.afloat(level)) t.m.copyInto(s.put(P.lid, How.MASK).m) } }
            else { val key = b.what == Stuff.KEY; val up = if (key) 0.045f else 0f; val t = s.put(i.mesh, How.SOLID, i.tint); if (key) Q.mat(b.q, t.m, b.x, b.y + up + lift, b.z, i.scale) else { Q.apply(b.q, 0f, -b.tall / 2, 0f, o3); Q.mat(b.q, t.m, b.x + o3[0], b.y + b.tall / 2 + o3[1] + lift, b.z + o3[2], i.scale) } }
            for (k in from until s.n) if (s.things[k].how == How.SOLID) { s.things[k].afloat = level; s.things[k].air = if (b.at == Bather.At.ABOARD && clay.b.afloat(level)) 1f else if (i === clay && b.boat && b.at == Bather.At.WATER && b.afloat(level)) 2f else 0f } }
        st.put(P.water, How.WATER, 0f, 0f, cz); st.put(tk.glass, How.GLASS, 0f, 0f, cz)
        lines.v.clear(); lines.n = 0; for (sx in intArrayOf(-1, 1)) for (sz in intArrayOf(-1, 1)) { val x = sx * tk.w; val z = cz + sz * tk.d; val f = if (sz > 0) 0.42f else 0.20f; v(x - 0.010f, P.FLOOR, z, -1f, f * 0.5f); v(x + 0.010f, P.FLOOR, z, 1f, f * 0.5f); v(x + 0.010f, tk.h, z, 1f, f); v(x - 0.010f, P.FLOOR, z, -1f, f * 0.5f); v(x + 0.010f, tk.h, z, 1f, f); v(x - 0.010f, tk.h, z, -1f, f) }
        lines.v.clear(); s.spark = lines
        for (k in 0 until DROPS) { val o = k * 7; if (drops[o + 6] > 0f && drops[o + 5] >= 90f) s.bit(Shot.AIR, drops[o], drops[o + 1], drops[o + 2], drops[o + 3], 0xFFFFFF, 0.95f) }; s.deep = s.nb
        for (k in 0 until DROPS) { val o = k * 7; if (drops[o + 6] > 0f && drops[o + 5] < 90f) s.bit(Shot.WATER, drops[o], drops[o + 1], drops[o + 2], 0.012f + 0.024f * rnd(k, 8) * rnd(k, 9), 0xFFFFFF, 1f, kotlin.math.atan2(-drops[o + 3], drops[o + 4]), 1f + 0.18f * min(3f, abs(drops[o + 4]))) }
    }
    private fun squash(m: FloatArray, x: Float, y: Float, z: Float) { for (k in 0..2) { m[k] *= x; m[4 + k] *= y; m[8 + k] *= z } }
    override fun mini(s: Shot, x: Float, y: Float, z: Float, k: Float) { val P = TankProps; val w = s.put(P.sip, How.CLEAR, 0x8FCFE0); M4.set(w.m, x, y + 0.004f, z, k); w.glow[0] = 1.2f; w.glow[1] = 0.25f; w.tint[3] = 0.5f; val b = s.put(P.hull); M4.set(b.m, x, y + 0.13f * k, z, 0.42f * k, 0.5f); val g = s.put(P.bowl, How.GLASS); M4.set(g.m, x, y + 0.004f, z + 0.001f, k) }
    /** Où chaque chose tombe d'elle-même, pour ne pas s'empiler. */
    private companion object { const val DROPS = 260; val SPOTS = floatArrayOf(-1.0f, 0.95f, 0.30f, 0.56f, -0.95f, 0f, -0.45f, 0.30f, 0.62f) }
}
