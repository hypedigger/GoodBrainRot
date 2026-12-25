package com.goodbrainrot.app.ui.lab

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * L'aimant. On le décroche et on le promène : ce qui est en fer saute et reste collé, le reste ne bouge pas. On peut aussi porter
 * un objet jusqu'à lui. Un trombone collé en attire un autre ; la limaille, sous sa vitre, dessine les lignes de l'aimant.
 */
internal class MagnetPlay(st: LabStage) : Play(st) {
    override val lab = Lab.MAGNET
    override fun look(tall: Boolean) = if (tall) Look(0f, 1.16f, 0.98f, 47f, 2.12f, 2.9f, 44f, 3.1f) else Look(0f, 0.80f, 0.20f, 29f, 4.42f, 2.12f, 34f, 2.4f)

    private class Item(val p: Piece, val mesh: Mesh, val name: Word, val no: Word? = null) { var told = false; var near = 0f }
    private val items: List<Item>; private val tall = st.tall
    // ---- l'aimant : son milieu entre les pôles
    private val px = if (tall) -1.05f else -3.12f; private val pz = if (tall) -0.95f else 1.05f; private val py = MagnetProps.hookY(tall) - MagnetProps.HOOK + 0.02f
    private var mx = px; private var my = py; private var mz = pz; private var wx = px; private var wy = py; private var wz = pz; private var lx = px; private var lz = pz; private var vx = 0f; private var vz = 0f; private var ax = 0f; private var az = 0f; private var roll = 0f; private var tilt = 0f; private var away = true; private val mm = FloatArray(16)
    private var held = false; private var carry: Item? = null; private var fx = 0f; private var fy = 0f; private var used = false; private var shake = 0f
    // ---- la limaille
    private val tw = if (tall) MagnetProps.TALL_W else MagnetProps.LOW_W; private val td = if (tall) MagnetProps.TALL_D else MagnetProps.LOW_D; private val tx = if (tall) 0f else 2.42f; private val tz = if (tall) 2.60f else 1.10f
    private val dust = Filings(if (tall) 6000 else 3800, tw - 0.12f, td - 0.12f); private val fuzz = Fuzz(dust.n, 0.037f); private var fresh = true; private var chained = false; private var seenLines = false; private var all = false; private var first = false
    private val o3 = FloatArray(3)

    init {
        val P = MagnetProps; val lie = { yaw: Float -> Q.euler(yaw, -PI.toFloat() / 2) }
        fun iron(m: Mesh, w: Word, x: Float, z: Float, yaw: Float, half: Float, rest: Float, chain: Boolean = false) = Item(Piece(Matter.IRON, x, z, half * SIZE, rest * SIZE, lie(yaw), chain), m, w)
        fun other(mt: Matter, m: Mesh, w: Word, no: Word, x: Float, z: Float, half: Float, rest: Float, q: FloatArray) = Item(Piece(mt, x, z, half * SIZE, rest * SIZE, q), m, w, no)
        val s = if (tall) floatArrayOf(0.30f, -0.60f, 1.45f, -0.70f, -1.66f, 0.26f, -0.55f, 0.25f, 0.62f, 0.42f, 1.62f, 0.30f, -1.14f, 1.20f, -0.05f, 1.18f, 0.72f, 1.20f, 1.55f, 1.14f)
            else floatArrayOf(-1.55f, -0.55f, 0.45f, -0.75f, -0.55f, -0.62f, 1.55f, -0.62f, -0.85f, 0.45f, 0.10f, 0.52f, -1.90f, 0.66f, -1.45f, 1.55f, -0.30f, 1.50f, 0.75f, 1.45f)
        items = listOf(
            other(Matter.WOOD, P.top, Word.TOP, Word.NO_WOOD, s[0], s[1], 0.24f, 0.15f, LEAN), other(Matter.FOIL, P.foil, Word.FOIL, Word.NO_FOIL, s[2], s[3], 0.2f, 0.175f, Q.euler(0.6f)),
            iron(P.clip, Word.CLIP, s[4], s[5], 0.5f, 0.30f, 0.018f, true), iron(P.key, Word.KEY, s[6], s[7], -0.6f, 0.42f, 0.040f), other(Matter.GLASS, P.marble, Word.MARBLE, Word.NO_GLASS, s[8], s[9], 0.2f, 0.2f, Q.euler(0.4f, 0.5f, 0.6f)),
            iron(P.clip, Word.CLIP, s[10], s[11], -0.7f, 0.30f, 0.018f, true), iron(P.nail, Word.NAIL, s[12], s[13], 0.9f, 0.40f, 0.055f), other(Matter.PLASTIC, P.cap, Word.CAP, Word.NO_PLASTIC, s[14], s[15], 0.2f, 0.082f, Q.euler(0.3f)),
            iron(P.nut, Word.NUT, s[16], s[17], 0.3f, 0.17f, 0.066f), iron(P.clip, Word.CLIP, s[18], s[19], 1.3f, 0.30f, 0.018f, true))
        place()
    }
    override val messy: Boolean get() = items.any { it.p.at != Piece.At.BENCH } || seenLines
    override fun reset() { drop(); dust.shake(); seenLines = false; all = false }
    override fun state() = "aimant $mx $my $mz tenu $held ; " + items.joinToString { "${it.name}:${it.p.at}" } + " ; dessin ${dust.drawn}"
    private fun drop() { for (i in items) if (i.p.at == Piece.At.STUCK || i.p.at == Piece.At.FLY) i.p.drop() }

    // ------------------------------------------------------------------ le doigt
    private fun toMagnet(x: Float, y: Float): Float { var g = 1e9f; for (k in 0..3) { val a = MARK[k * 2]; val b = MARK[k * 2 + 1]; M4.apply(mm, a, b, 0f, o3); g = min(g, st.gap(x, y, o3[0], o3[1], o3[2])) }; return g }
    override fun down(x: Float, y: Float): Boolean {
        fx = x; fy = y; var g = 46f; var best: Item? = null; for (i in items) { val q = st.gap(x, y, i.p.x, i.p.y, i.p.z); if (q < g) { g = q; best = i } }; val m = toMagnet(x, y)
        if (m < 60f && (best == null || m < g * 1.6f)) { held = true; st.cue(Cue.GRAB); return true }
        if (best != null) { carry = best; st.cue(Cue.GRAB); return true }; return onTray(x, y)
    }
    private fun onTray(x: Float, y: Float): Boolean { val r = st.aim(x, y); val k = (0.13f - r[1]) / r[4]; val a = r[0] + r[3] * k - tx; val b = r[2] + r[5] * k - tz; return abs(a) < tw / 2 + 0.1f && abs(b) < td / 2 + 0.1f }
    override fun move(x: Float, y: Float) { fx = x; fy = y; if (held) { away = false; used = true }; val c = carry ?: return; if (c.p.at == Piece.At.STUCK) return; if (c.p.at != Piece.At.HAND) { c.p.at = Piece.At.HAND; c.p.t = 0f } }
    override fun up(tap: Boolean) {
        val c = carry; carry = null
        if (held) { held = false; away = true; if (tap) { if (items.any { it.p.at == Piece.At.STUCK }) { shake = 0.4f; drop(); all = false; st.cue(Cue.SLIDE) } else shake = 0.3f }; return }
        if (c != null) { if (c.p.at == Piece.At.HAND) { val q = c.p; touch(c); q.drop() } else if (c.p.at == Piece.At.STUCK) { below(c.p); c.p.drop(); all = false; st.cue(Cue.TICK) } else if (tap) { c.p.hop = 0.4f; st.say(c.name) }; return }
        if (tap) { dust.shake(); seenLines = false; st.cue(Cue.POWDER) }
    }
    /** Ce qui pendait à [p] tombe avec. */
    private fun below(p: Piece) { for (i in items) if (i.p.parent === p) { below(i.p); i.p.drop() } }
    /** L'enfant a porté un objet jusqu'à l'aimant : s'il n'est pas en fer, on le lui dit une fois. */
    private fun touch(c: Item) { if (c.no != null && !c.told && toPole(c.p.x, c.p.z) < 0.45f && abs(c.p.y - my) < 0.7f) { c.told = true; st.say(c.no) } }
    private fun toPole(x: Float, z: Float) = min(hypot(x - mx + Magnet.GAP, z - mz), hypot(x - mx - Magnet.GAP, z - mz))

    // ------------------------------------------------------------------ le temps qui passe
    private fun place() { M4.set(mm, mx, my, mz, 1f, 0f, tilt, roll) }
    override fun step(dt: Float) {
        // l'aimant suit le doigt, un peu au-dessus de l'établi ; il se lève pour passer sur ce qui est haut
        if (held && !away) { var h = LOW; for (i in items) if (i.p.at == Piece.At.BENCH && !i.p.matter.magnetic) { val d = min(toPole(i.p.x, i.p.z), hypot(i.p.x - mx, i.p.z - mz)); h = max(h, LOW + (i.p.rest * 2f + 0.06f - LOW).coerceAtLeast(0f) * ss(0.62f, 0.34f, d)) }; if (abs(mx - tx) < tw / 2 + 0.3f && abs(mz - tz) < td / 2 + 0.2f) h = max(h, 0.40f)
            val r = st.aim(fx, fy - 14f * st.dp * st.aspect); val k = (LOW + 0.62f - r[1]) / r[4]; wx = (r[0] + r[3] * k).coerceIn(if (tall) -1.85f else -3.6f, if (tall) 1.85f else 3.6f); wz = (r[2] + r[5] * k).coerceIn(-1.35f, st.edge - 0.45f); wy = h }
        else { wx = px; wy = py; wz = pz }
        val far = hypot(wx - mx, wz - mz); val lift = if (away) min(0.5f, far * 0.5f) else 0f; val q = if (held) 15f else 5.5f; mx = ease(mx, wx, q, dt); mz = ease(mz, wz, q, dt); my = ease(my, wy + lift, if (held) 11f else 6f, dt); shake = max(0f, shake - dt); if (shake > 0f) mx += 0.05f * sn(st.time * 60f)
        val ux = (mx - lx) / dt; val uz = (mz - lz) / dt; lx = mx; lz = mz; ax = ((ux - vx) / dt).coerceIn(-60f, 60f); az = ((uz - vz) / dt).coerceIn(-60f, 60f); vx = ux; vz = uz; roll = ease(roll, (-vx * 0.05f).coerceIn(-0.28f, 0.28f) + (if (hint) 0.10f * sn(st.time * 15f) * hintK else 0f), 9f, dt); tilt = ease(tilt, (vz * 0.05f).coerceIn(-0.28f, 0.28f) + (if (held) 0.10f else 0f), 9f, dt); place()
        for (i in items) { val p = i.p; if (p.at == Piece.At.HAND) bring(i, dt) else if (p.at != Piece.At.STUCK) { if (p.drawn(mx, my, mz, dt)) join(i) else { if (!p.matter.magnetic) p.still(); val hit = p.settle(dt); if (hit > 0.08f) st.cue(if (p.matter == Matter.IRON) Cue.TINK else Cue.TICK, hit) } } }
        for (i in items) if (i.p.at == Piece.At.STUCK && i.p.parent == null) hang(i.p, dt)
        // il est passé tout près d'un objet qui n'est pas en fer
        if (held) for (i in items) { val no = i.no ?: continue; if (i.told || i.p.at != Piece.At.BENCH) continue; if (toPole(i.p.x, i.p.z) < 0.42f) { i.near += dt; if (i.near > 0.55f) { i.told = true; st.say(no) } } else i.near = 0f }
        val moved = dust.step(mx - tx, my - 0.037f, mz - tz, dt); if (moved || fresh) { fresh = false; fill() }
        if (!seenLines && dust.drawn > 0.75f) { seenLines = true; st.find(Find.FIELD) }
        hint = st.idle > 4f && !held && !used; hintK = if (hint) { val p = (st.idle - 4f) % 3.4f; ss(0f, 0.2f, p) * ss(1.3f, 0.8f, p) } else 0f
    }
    private var hint = false; private var hintK = 0f
    /** Un objet porté du bout du doigt ; s'il est en fer, l'aimant finit par l'arracher. */
    private fun bring(i: Item, dt: Float) {
        val p = i.p; val r = st.aim(fx, fy - 22f * st.dp * st.aspect); val zp = p.hz.coerceAtLeast(mz + 0.12f); var k = (zp - r[2]) / r[5]; var x = r[0] + r[3] * k; var y = r[1] + r[4] * k; var z = zp; val low = p.rest + 0.12f
        if (y < low) { k = (low - r[1]) / r[4]; x = r[0] + r[3] * k; y = low; z = r[2] + r[5] * k } else if (hypot(x - mx, y - my) < 1.3f) z = mixf(zp, mz + 0.05f, ss(1.3f, 0.6f, hypot(x - mx, y - my)))
        p.x = ease(p.x, x, 16f, dt); p.y = ease(p.y, min(y, 2.3f), 16f, dt); p.z = ease(p.z, z, 16f, dt); Q.turn(p.q, p.lying, 0.1f); if (!p.matter.magnetic) { if (toPole(p.x, p.z) < 0.34f && p.y > my - 0.30f) p.y = min(p.y, my - p.rest * 0.9f - 0.06f); return }
        val d = min(dist(p, -1), dist(p, 1)); if (d < Magnet.REACH * 0.85f) { carry = null; join(i) }
    }
    private fun dist(p: Piece, s: Int): Float { val a = p.x - mx - s * Magnet.GAP; val b = p.y - my; val c = p.z - mz; return kotlin.math.sqrt(a * a + b * b + c * c) }
    /** Clac : elle prend une place libre, ou s'accroche au bout d'un trombone déjà collé. */
    private fun join(i: Item) {
        val p = i.p; val side = if (p.x < mx) -1 else 1; val end = if (p.chain) items.firstOrNull { o -> o.p.chain && o.p.at == Piece.At.STUCK && items.none { it.p.parent === o.p } && depth(o.p) < 2 }?.p else null
        fun used(s: Int) = (0..2).filter { k -> items.any { it.p.at == Piece.At.STUCK && it.p.parent == null && it.p.pole == s && it.p.slot == k } }
        val pole = if (end != null) end.pole else if (used(side).size < 3) side else -side; val slot = if (end != null) 1 else ORDER.first { it !in used(pole) }; p.stick(pole, slot, end); st.cue(Cue.SNAP, 0.7f + 0.3f * rnd(i.name.ordinal, 3))
        if (end != null && !chained) { chained = true; st.find(Find.CHAIN) } else if (!first) { first = true; st.find(Find.IRON) }
        if (!all && items.all { !it.p.matter.magnetic || it.p.at == Piece.At.STUCK }) { all = true; st.find(Find.ALL_IRON) }
    }
    private fun depth(p: Piece): Int { var d = 0; var q = p.parent; while (q != null) { d++; q = q.parent }; return d }
    private fun hang(p: Piece, dt: Float) {
        M4.apply(mm, p.pole * (Magnet.GAP + if (p.slot == 1) 0.15f else -0.07f), -0.004f, (p.slot - 1) * 0.17f, o3); p.hang(o3[0], o3[1], o3[2], ax * 0.1f, az * 0.1f, dt); var a = p
        while (true) { val b = items.firstOrNull { it.p.parent === a && it.p.at == Piece.At.STUCK }?.p ?: break; b.hang(a.endX, a.endY + 0.02f, a.endZ, ax * 0.1f, az * 0.1f, dt); a = b }
    }
    private fun fill() { val v = fuzz.v; v.clear(); for (i in 0 until dust.n) { val l = dust.size[i] * 1.7f; val up = dust.dy[i]; v.put(tx + dust.x[i]); v.put(0.041f + 0.5f * l * up); v.put(tz + dust.z[i]); v.put(0.0045f + 0.05f * dust.size[i]); v.put(dust.dx[i] * l); v.put(up * l); v.put(dust.dz[i] * l); v.put(0.25f + 0.75f * rnd(i, 21)) }; v.clear(); fuzz.n = dust.n }

    // ------------------------------------------------------------------ ce qu'on voit
    override fun draw(s: Shot) {
        val P = MagnetProps; s.key[0] = -0.60f; val m = s.put(P.horseshoe); mm.copyInto(m.m); st.put(if (tall) P.standTall else P.standLow, How.SOLID, px, 0f, pz)
        for (i in items) { val p = i.p; if (i.mesh === P.marble) { val t = s.put(i.mesh, How.CLEAR, 0xE4F6F2); p.put(t.m, SIZE); t.glow[0] = 1.45f; t.tint[3] = 0.45f; p.put(s.put(P.swirl).m, SIZE) } else p.put(s.put(i.mesh).m, SIZE) }
        st.put(if (tall) P.trayTall else P.trayLow, How.SOLID, tx, 0f, tz); s.fuzz = fuzz; st.put(if (tall) P.paneTall else P.paneLow, How.GLASS, tx, P.TRAY_H - 0.012f, tz)
        if (hintK > 0f) { M4.apply(mm, 0.2f, 0.95f, 0.16f, o3); s.bit(Shot.HALO, o3[0], o3[1], o3[2], 0.30f, 0xFFE9BE, 0.5f * hintK); s.bit(Shot.HALO, o3[0], o3[1], o3[2], 0.035f, 0xFFFFFF, hintK, 0.6f, 9f); s.bit(Shot.HALO, o3[0], o3[1], o3[2], 0.035f, 0xFFFFFF, hintK, 2.17f, 9f) }
    }
    override fun mini(s: Shot, x: Float, y: Float, z: Float, k: Float) { val q = 0.52f * k; val t = s.put(MagnetProps.horseshoe); M4.set(t.m, x, y + 0.004f, z, q, 0.35f, 0f, 0f); val c = s.put(MagnetProps.clip); M4.set(c.m, x + 0.05f * k, y + 0.012f, z + 0.27f * k, q * 0.9f, 1.1f, -1.5708f) }

    companion object {
        private const val SIZE = 1.2f
        /** Hauteur des pôles au-dessus du bois quand on le promène. */
        private const val LOW = 0.34f; private val MARK = floatArrayOf(0f, 0.95f, -0.36f, 0.5f, 0.36f, 0.5f, 0f, 0.55f); private val ORDER = intArrayOf(1, 2, 0)
        /** La toupie couchée sur sa pointe et son bord. */
        val LEAN = Q.euler(0.5f, 0f, -0.907f)
    }
}
