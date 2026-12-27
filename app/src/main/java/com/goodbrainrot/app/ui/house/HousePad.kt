package com.goodbrainrot.app.ui.house

import com.goodbrainrot.app.ui.clay.Toy
import com.goodbrainrot.app.ui.clay.ToySink
import com.goodbrainrot.app.ui.clay.ToySprites
import com.goodbrainrot.app.ui.clay.glow
import com.goodbrainrot.app.ui.clay.palette
import com.goodbrainrot.app.ui.dino.DinoBody
import com.goodbrainrot.app.ui.dino.Fantasy
import com.goodbrainrot.app.ui.dino.M4
import com.goodbrainrot.app.ui.mascot.MascotGeo.smooth
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * L'héliport, au-dessus du garage. L'hélicoptère, la soucoupe et le bébé dragon y ont leur place ; touchés, ils attendent que la
 * mascotte soit montée, font le tour de la maison et reviennent se poser. Un seul à la fois.
 */
internal class HousePad(private val h: HouseScene) {
    private val g get() = h.g; private val time get() = h.time
    /** Celui qui est en l'air ; celui qui se prépare. */
    var out: Piece? = null; private set
    private var wants: Piece? = null; private var wait = 0f; private var t = 0f; private var landed = 9f; private var waved = false
    /** Place, cap et élan de celui qui vole ; sa vitesse, et de combien il penche dans les virages. */
    private val at = FloatArray(5); private var was = 0f; private var bank = 0f
    private var spin = 0f; private var speed = 0f; private var turn = 0f; private var blink = false
    private val v = FloatArray(3); private val seat = FloatArray(3)

    /** Au-dessus de la maison, on la regarde de plus loin. */
    val away: Boolean get() = out != null
    /** Où la caméra doit regarder. */
    val fx get() = at[0]; val fy get() = at[1]

    fun play(p: Piece) { if (p == Piece.HELIPAD) { h.thing(p).let { it.on = !it.on; h.tint(it) } } else if (p != out && p != wants) { wants = p; wait = 0f } }
    /** De combien [p] est monté : son ombre s'efface. */
    fun lift(p: Piece) = if (p == out) max(0f, at[1] - h.thing(p).cy) * 2.5f else 0f
    /** Le dragon doit d'abord se réveiller pour qu'elle monte sur son dos. */
    fun ready(p: Piece) = p != Piece.DRAGON || rise > 0.85f
    private fun rest(p: Piece) = when (p) { Piece.HELI -> -0.35f; Piece.DRAGON -> -0.62f; else -> 0f }

    fun update(dt: Float) {
        landed += dt; val p = wants
        if (p != null && out == null) { wait += dt; val coming = h.boards(p)
            if (ready(p) && (h.seatOf() == p && h.settled && wait > 1.1f || !coming && wait > 1.6f || wait > 9f)) { out = p; wants = null; t = 0f; was = rest(p); bank = 0f; waved = false; h.onEvent(HouseScene.What.FLY, p.ordinal) } }
        val q = out; if (q != null) { t += dt; val th = h.thing(q)
            if (!HouseSky.at(t, th.cx, th.cy, th.p.z, rest(q), at)) { out = null; landed = 0f; th.sqV -= if (q == Piece.DRAGON) 0f else 1.6f; h.onEvent(HouseScene.What.FLY, -1) }
            else { val rate = (at[3] - was) / max(dt, 0.004f); was = at[3]; bank += (rate.coerceIn(-1.6f, 1.6f) * -0.11f * at[4] - bank) * (1f - exp(-dt * 3f))
                if (!waved && t > HouseSky.RISE + HouseSky.LOOP * 0.27f && h.seatOf() == q) { waved = true; h.wave() }
                if (q != Piece.DRAGON && (t < 1.5f || t > HouseSky.TOTAL - 1.8f) && h.rnd.nextFloat() < dt * 26f) { val a = h.r1() * PI.toFloat(); h.bit(ToySprites.SMOKE, th.cx + 0.7f * cos(a), th.cy + 0.08f, th.p.z + 0.5f * sin(a), 0.9f * cos(a), 0.10f, 0.5f * sin(a), 0.8f, 0.09f, 0xFFFFFF, 0.38f, grow = 1.5f) }
                if (q == Piece.SAUCER && h.rnd.nextFloat() < dt * 15f) h.bit(ToySprites.SPARK, at[0] + h.r1() * 0.55f, at[1] - 0.02f, at[2] + h.r1() * 0.4f, 0f, -0.35f, 0f, 0.9f, 0.10f, if (h.rnd.nextBoolean()) 0xCFFFF0 else 0xFFF2C0) } }
        val run = out == Piece.HELI || wants == Piece.HELI; speed += ((if (run) 27f else 0f) - speed) * (1f - exp(-dt * (if (run) 1.9f else 0.9f))); if (speed < 0.05f) speed = 0f; spin = (spin + speed * dt) % (2f * PI.toFloat())
        turn = (turn + dt * (if (out == Piece.SAUCER || wants == Piece.SAUCER) 2.6f else 0.5f)) % (2f * PI.toFloat())
        val b = (wants != null || out != null && (t < 2.2f || t > HouseSky.TOTAL - 3.2f)) && sin(time * 7f) > 0f; if (b != blink) { blink = b; h.tint(h.thing(Piece.HELIPAD)) }
        if (h.thing(Piece.DRAGON).hue >= 0 || h.focus == Room.PAD.ordinal) dragon(dt)
    }

    // ------------------------------------------------------------------------------------------ où ils sont
    /** Pose [p] là où il est : le dernier objet de [HouseScene.g]. */
    private fun pose(p: Piece) { val th = h.thing(p); val fly = p == out; val x = if (fly) at[0] else th.cx; val y = if (fly) at[1] else th.cy; val z = if (fly) at[2] else th.p.z; val yaw = if (fly) at[3] else rest(p); val e = if (fly) at[4] else 0f; val air = if (fly) min(1f, (at[1] - th.cy) / 0.8f) else 0f
        when (p) {
            Piece.SAUCER -> { val own = if (th.hue >= 0) 1f else 0f; val w = 0.25f + 0.75f * air; g.at(x, y + own * (0.09f + 0.025f * sin(time * 1.5f)) + 0.10f * air * sin(time * 2.3f), z, yaw, th.pop, roll = own * 0.11f * w * sin(time * 2.7f) - 0.06f * e, pitch = own * 0.10f * w * cos(time * 2.2f) + bank, squash = 1f + th.sq * 0.5f) }
            else -> g.at(x, y + air * 0.035f * sin(time * 1.9f), z, yaw, th.pop, roll = -0.10f * e + (if (fly || speed < 1f) 0f else 0.004f * sin(time * 50f)), pitch = bank, squash = 1f + th.sq * 0.5f)
        } }
    private fun seatX(p: Piece) = if (p == Piece.HELI) 0.09f else 0f
    fun flies(p: Piece) = p == Piece.HELI || p == Piece.SAUCER || p == Piece.DRAGON
    /** Où sont ses pieds quand elle est à bord de [p]. */
    fun carry(p: Piece): FloatArray {
        if (p == Piece.DRAGON) { val a = if (out == p) at[3] else rest(p); M4.point(frame, body.belly[0] * SCALE - BACK * cos(a), body.belly[1] * SCALE + 0.13f, body.belly[2] * SCALE + BACK * sin(a), seat); return seat }
        pose(p); M4.point(g.m, seatX(p), p.seat, 0f, seat); return seat }
    /** Vers où elle regarde, à bord : devant elle, un peu vers nous. */
    fun facing(p: Piece): Float { val a = if (p == out) at[3] else rest(p); return a + PI.toFloat() / 2f - (if (p == out) 0.45f else 0.75f) * cos(a) }
    /** La mascotte à bord : elle penche avec la machine. Faux : le dragon, sur lequel elle se tient toute seule. */
    fun aboard(s: ToySink, p: Piece, yaw: Float, fine: Boolean, dusk: Float): Boolean { if (p == Piece.DRAGON) return false
        pose(p); M4.move(g.m, seatX(p), 0f, 0f); g.aboard(s, h.mascot, p.seat, 0f, yaw - (if (p == out) at[3] else rest(p)), HouseScene.SIZE, fine, 0x9A94D8, 0.45f * dusk); return true }

    // ------------------------------------------------------------------------------------------ le dragon
    private val body = DinoBody(Fantasy.DRA, kotlin.random.Random(4)); private val frame = FloatArray(16)
    /** Réveillé (0 à 1) ; où en sont ses ailes. */
    private var rise = 0f; private var beat = 0f; private var last = 0f
    private fun bump(x: Float, n: Float) = h.bump(max(0f, x), n)
    private fun dragon(dt: Float) { val th = h.thing(Piece.DRAGON); val b = body; val fly = out == Piece.DRAGON; val up = fly || wants == Piece.DRAGON || landed < 1.6f && rise > 0.5f || h.seatOf() == Piece.DRAGON
        val before = rise; rise = (rise + dt * (if (up) 0.62f else -0.45f)).coerceIn(0f, 1f); if (up && before < 0.18f && rise >= 0.18f && th.hue >= 0) h.onEvent(HouseScene.What.FLY, YAWN)
        b.calm(); b.crouch = 0f; b.sit = 0f; b.bow = 0f; b.loose = 0f; b.leap = 0f; b.curl = 0f; b.roll3 = 0f; b.tip = 0f; b.look = 0f; b.jaw = 0f; b.nod = 0f; b.squint = 0f; b.hop = 0f; b.happy = 0.15f
        b.lie = 1f - smooth((rise - 0.10f) / 0.45f); b.drowsy = 1f - smooth(rise / 0.35f)
        val x: Float; val y: Float; val z: Float; val yaw: Float; var tilt = 0f
        if (fly) {
            // il pousse sur ses pattes, bat fort pour monter, puis plus calmement ; il freine des ailes pour se poser
            x = at[0]; y = at[1]; z = at[2]; yaw = at[3]; val lift = smooth(t / 0.7f) * smooth((HouseSky.TOTAL - t) / 0.5f); val hard = max(1f - smooth((t - HouseSky.RISE) / 1.5f), smooth((t - HouseSky.TOTAL + 2.6f) / 1f)); beat += dt * (1.5f + 1.4f * hard)
            b.spread = min(1f, 0.25f + lift); val f = sin(beat * 2f * PI.toFloat()); b.wing = 16f + (17f + 15f * hard) * f; if (f < 0f && last >= 0f) h.onEvent(HouseScene.What.FLY, FLAP); last = f
            b.loose = lift; b.curl = 0.55f * lift; tilt = 11f * hard * lift - 6f * at[4] * (1f - hard); b.happy = 0.8f; b.hop = -0.035f * f * lift
            b.crouch = 0.8f * bump(t, 0.5f)
        } else { x = th.cx; y = th.cy; z = th.p.z; yaw = rest(Piece.DRAGON); last = 0f
            val k = bump(rise - 0.42f, 0.55f); if (up) { b.bow = 24f * k; b.jaw = 0.8f * bump(rise - 0.12f, 0.45f); b.spread = 0.9f * k; b.wing = 26f * k; b.nod = -14f * k } else b.spread = 0.3f * k
            if (landed < 0.6f) { b.crouch = 0.7f * bump(landed, 0.6f); b.spread = max(b.spread, 1f - landed / 0.6f) }
            val sleep = 1f - smooth(rise / 0.5f); b.nod += 12f * sleep
            if (sleep > 0.01f) { b.look = sleep; b.lookX = 1.1f; b.lookY = 0.1f; b.lookZ = 2.4f }      // la tête posée vers nous
            if (rise > 0.9f && h.seatOf() != Piece.DRAGON) { b.look = 0.7f; M4.local(frame, h.mx, h.my + 0.6f, h.mz, v); b.lookX = v[0] / SCALE; b.lookY = v[1] / SCALE; b.lookZ = v[2] / SCALE; b.happy = 0.6f } }
        M4.id(frame); M4.move(frame, x, y + 0.105f * (1f - (if (fly) smooth(t / 0.8f) * smooth((HouseSky.TOTAL - t) / 0.8f) else 0f)), z); if (fly) { M4.ry(frame, yaw / RAD); M4.rz(frame, tilt); M4.rx(frame, bank / RAD); M4.ry(frame, -yaw / RAD) }
        b.place(0f, 0f, 90f + yaw / RAD); b.update(dt)
    }

    // ------------------------------------------------------------------------------------------ le dessin
    /** La plateforme. */
    fun shell(s: ToySink) { val r = Room.PAD
        g.at(r.x, r.y, 0f); s.vec("uPat", 4f, 0.73f, 0f, 0f); s.vec("uPatC", 0.38f, 0.50f, 0.54f, 0.45f); g.toy(s, HousePadToys.DECK, DECK); s.vec("uPat", 0f)
        g.at(h.thing(Piece.HELIPAD).cx, r.y - 0.018f, Piece.HELIPAD.z); g.toy(s, HousePadToys.MARK, MARK); g.at(r.x + HousePadToys.HATCH, r.y, HousePadToys.HATCH_Z); g.toy(s, HousePadToys.HATCHWAY, HouseWings.WOOD) }
    /** Dans le garage : l'échelle, et la trappe au plafond. */
    fun ladder(s: ToySink) { g.at(LADDER_X, 0f, -1.00f, scale = 0.925f); g.toy(s, HouseWingToys.LADDER, HouseWings.WOOD); g.at(LADDER_X, HouseToys.HH - 0.035f, -0.98f); g.toy(s, HousePadToys.TRAP, HouseWings.WOOD) }
    fun tint(t: HouseScene.Thing, hue: HouseToys.Hue): FloatArray? = when (t.p) {
        Piece.HELI -> HouseWingToys.soft(hue, zeroGloss = 0.42f, one = 0xFFF6E8, six = 0xC6E4EE, sixGloss = 0.8f)
        Piece.SAUCER -> HouseWingToys.soft(hue, zeroGloss = 0.5f, one = 0xF4F0EA, three = 0xB98A6A, six = 0xFFEFB8, sixGloss = glow(0.9f))
        Piece.HELIPAD -> HouseWingToys.soft(hue, one = 0xE9EEF0, six = hue.light, sixGloss = if (t.on != blink) glow(1f) else 0.4f)
        Piece.DRAGON -> HouseWingToys.soft(HouseToys.HUES[4], zero = 0x7F94B8, zeroGloss = 0.12f, one = 0xF4E8D6)
        else -> null }
    val lamps get() = h.thing(Piece.HELIPAD).let { it.hue >= 0 && it.on != blink }

    fun piece(s: ToySink, th: HouseScene.Thing, pal: FloatArray, ghost: Boolean) { val p = th.p
        fun one(a: Toy) { h.place(th); g.toy(s, a, pal) }
        when (p) { Piece.HELIPAD -> one(HousePadToys.LAMPS); Piece.DRAGON -> one(HousePadToys.NEST); Piece.HELI, Piece.SAUCER -> if (p != out) machine(s, p, pal, ghost); else -> Unit } }
    private fun machine(s: ToySink, p: Piece, pal: FloatArray, ghost: Boolean) {
        pose(p); if (p == Piece.SAUCER) { M4.ry(g.m, turn / RAD); g.toy(s, HousePadToys.SAUCER, pal); if (ghost) { pose(p); g.toy(s, HousePadToys.BUBBLE, pal) }; return }
        g.toy(s, HousePadToys.HELI, pal); pose(p); M4.move(g.m, HousePadToys.HUB_X, HousePadToys.HUB_Y, 0f); M4.ry(g.m, spin / RAD); g.toy(s, HousePadToys.ROTOR, pal)
        pose(p); M4.move(g.m, HousePadToys.TAIL_X, HousePadToys.TAIL_Y, 0.085f); M4.rz(g.m, spin * 1.7f / RAD); g.toy(s, HousePadToys.PROP, pal) }
    /** Celui qui vole se dessine à part : il n'est plus dans sa pièce. */
    fun fly(s: ToySink) { val p = out ?: return; if (p != Piece.DRAGON) machine(s, p, h.thing(p).pal, false) }
    /** Ce qu'on voit à travers : la bulle, l'air que brassent les pales. Après la mascotte. */
    fun glass(s: ToySink, seen: Boolean) {
        h.thing(Piece.SAUCER).let { if (it.hue >= 0 && (seen || out == Piece.SAUCER)) { pose(Piece.SAUCER); s.vec("uAlpha", 0.20f); g.toy(s, HousePadToys.BUBBLE, BUBBLE) } }
        if (speed > 8f && h.thing(Piece.HELI).hue >= 0 && (seen || out == Piece.HELI)) { pose(Piece.HELI); M4.move(g.m, HousePadToys.HUB_X, HousePadToys.HUB_Y, 0f); s.vec("uAlpha", 0.16f * smooth((speed - 8f) / 12f)); g.toy(s, HousePadToys.BLUR, MARK) }
        s.vec("uAlpha", 1f) }
    /** Le dragon : sa fourrure rase se dessine comme celle des animaux ; à gagner, il attend, tout pâle. */
    fun fur(s: ToySink, seen: Boolean, dusk: Float) { val th = h.thing(Piece.DRAGON); val own = th.hue >= 0; if (!(seen || out == Piece.DRAGON) || !own && h.distant || !s.has(DRA)) return
        HousePets.paint(s, h, DRA, frame, SCALE * (if (own) th.pop else 1f), body, if (own) COATS[th.hue] else null, Room.PAD, dusk, if (h.focus < 0) 0 else if (h.distant) 5 else 9) }
    fun glows(p: ToySprites, seen: Boolean) { val n = if (h.night) 1f else 0.55f
        if (seen && lamps) h.thing(Piece.HELIPAD).let { val c = HouseToys.HUES[max(0, it.hue)].light; for (q in 0..9) { val a = 2f * PI.toFloat() * (q + 0.5f) / 10f; p.add(ToySprites.GLOW, it.cx + 0.95f * cos(a), it.cy + 0.10f, it.p.z + 0.95f * sin(a) + 0.03f, 0.19f, 0.17f, c, 0.70f * n) } }
        h.thing(Piece.SAUCER).let { if (it.hue >= 0 && (seen || out == Piece.SAUCER)) { pose(Piece.SAUCER); val m = g.m; val f = if (out == Piece.SAUCER) 1f else 0.6f; p.add(ToySprites.GLOW, m[12], m[13] - 0.02f, m[14] + 0.45f, 0.95f, 0.24f, 0xBFFFE6, 0.38f * f * (0.85f + 0.15f * sin(time * 3f))); if (f == 1f) p.add(ToySprites.GLOW, m[12], m[13] - 0.35f, m[14], 0.70f, 0.60f, 0xCFFFF0, 0.22f * n); Unit } }
        if (out == Piece.HELI) { pose(Piece.HELI); M4.point(g.m, 0.50f, 0.25f, 0f, v); p.add(ToySprites.GLOW, v[0], v[1], v[2] + 0.05f, 0.34f, 0.26f, 0xFFF0C0, 0.55f * n) } }

    companion object {
        /** Les événements du dragon : il bâille, il bat des ailes. */
        const val YAWN = 1000; const val FLAP = 1001
        private const val SCALE = 1.02f; /** Elle s'assoit sur les reins, derrière les ailes : la tête du dragon reste devant elle. */ private const val BACK = 0.24f; private const val RAD = PI.toFloat() / 180f; private val LADDER_X = Room.PAD.x + HousePadToys.HATCH
        private val DRA by lazy { HousePets.fur("pet_dragon", Fantasy.DRA) }
        /** Ses cinq robes ; la première est la sienne. */
        val COATS = listOf(Dye(1f, 1f, 1f, 1f, HouseToys.Hue(0xCC5F6B, 0xF3B0B0)), Dye(0.72f, 1.34f, 1.00f, 0.12f, HouseToys.Hue(0x5DB386, 0xC2EBD2)), Dye(0.80f, 1.18f, 1.66f, 0.12f, HouseToys.Hue(0x6297D8, 0xC4DDFA)), Dye(1.80f, 1.36f, 0.66f, 0.12f, HouseToys.Hue(0xE8B352, 0xFFE8B4)), Dye(1.24f, 1.02f, 1.62f, 0.12f, HouseToys.Hue(0x9C82CF, 0xDCCDF6)))
        private val DECK = palette(0x7F9DA6 to 0.20f, 0xF6E8D2 to 0.28f, 0xFFF8EE to 0.3f, 0xB67E4C to 0.24f, 0x4B4358 to 0.3f, 0xF6E8D2 to 0.34f)
        private val MARK = palette(0xFFF4DE to 0.24f); private val BUBBLE = palette(0xD8F2F6 to 1.1f)
    }
}
