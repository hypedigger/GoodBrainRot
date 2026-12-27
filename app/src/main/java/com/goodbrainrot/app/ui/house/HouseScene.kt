package com.goodbrainrot.app.ui.house

import com.goodbrainrot.app.ui.house.HouseToys.HD
import com.goodbrainrot.app.ui.house.HouseToys.HH
import com.goodbrainrot.app.ui.house.HouseToys.HW
import com.goodbrainrot.app.ui.house.HouseToys.LANE
import com.goodbrainrot.app.ui.house.HouseToys.STOREY
import com.goodbrainrot.app.ui.mascot.Mascot
import com.goodbrainrot.app.ui.mascot.MascotDraw
import com.goodbrainrot.app.ui.mascot.MascotGeo.smooth
import com.goodbrainrot.app.ui.clay.Toy
import com.goodbrainrot.app.ui.clay.ToyDraw
import com.goodbrainrot.app.ui.clay.ToyScene
import com.goodbrainrot.app.ui.clay.ToySink
import com.goodbrainrot.app.ui.clay.ToySprites
import com.goodbrainrot.app.ui.clay.glow
import com.goodbrainrot.app.ui.clay.palette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * La maison de poupée de la mascotte, ouverte devant l'enfant. De loin, toute la maison ; de près, une pièce, ses meubles
 * qui réagissent, et ceux qui restent à gagner, en transparence. La mascotte s'y promène et essaie tout ce qu'on touche.
 */
internal class HouseScene(val mascot: Mascot, hues: IntArray, walls: IntArray, internal val night: Boolean = false, seed: Int = 7) : ToyScene {
    enum class What { ROOM, PIECE, GHOST, WALL, FLOOR, MASCOT, NOTE, SPLASH, CAR, FLY }
    /** Appelé depuis le fil du dessin ou du doigt ; le nombre : la pièce, le meuble, ou la note jouée. */
    @Volatile var onEvent: (What, Int) -> Unit = { _, _ -> }

    internal class Thing(val p: Piece) {
        var hue = -1; var pop = 1f; var popV = 0f; var sq = 0f; var sqV = 0f; var since = 99f; var on = false; var open = 0f; var spin = 0f; var spinV = 0f; var hop = 0f; var hopV = 0f; var pal = FloatArray(32)
        /** Une voiture : secondes depuis son départ (-1 : garée), et si elle attend pour partir. */
        var trip = -1f; var wants = false; var openV = 0f
        /** De combien l'eau l'a poussé : la bouée s'écarte quand elle nage. */
        var dx = 0f
        val cx = p.room.x + p.x; val cy = p.room.y + p.y
    }
    internal val things = Piece.entries.map { Thing(it) }
    private val walls = walls.copyOf()
    private val wallPals = Array(Room.entries.size) { FloatArray(32) }
    internal val rnd = kotlin.random.Random(seed)
    internal val g = ToyDraw(); private val sprites = ToySprites(460); private val o = FloatArray(3)
    internal var time = 0f; private set
    private var aspect = 0.5f; private var points = 1000; private var idle = 0f

    private val wings = HouseWings(this)
    internal val pets = HousePets(this)
    internal val pad = HousePad(this)
    internal val shape get() = aspect

    /** La pièce regardée ; -1 : toute la maison. */
    @Volatile var focus = -1; private set
    /** Toute la maison à l'écran : de loin, ou pendant qu'une machine en fait le tour. */
    internal val distant: Boolean get() = focus < 0 || focus == Room.PAD.ordinal && pad.away
    private var camX = 0f; private var camY = 3.4f; private var camT = 12f; private var camS = 0f; private var placed = false
    /** Haut et bas de l'écran pris par l'interface, en part de la hauteur : la pièce se cadre entre les deux. */
    @Volatile var top = 0.10f; @Volatile var bottom = 0.10f

    init { for (p in listOf(Piece.LAMP, Piece.PENDANT, Piece.STAR, Piece.LANTERNS, Piece.HELIPAD)) things[p.ordinal].on = night; things[Piece.NEON.ordinal].on = true; set(hues, walls, false) }      // (allumées d'abord : la teinte en dépend)

    @Synchronized fun set(hues: IntArray, walls: IntArray, show: Boolean = true) {
        for (t in things) { val h = hues[t.p.ordinal]
            if (h != t.hue || !show) { if (show && t.hue < 0 && h >= 0) { t.pop = 0.02f; t.popV = 0f; t.since = 0f; if (t.p == Piece.LAMP || t.p == Piece.PENDANT || t.p == Piece.STAR || t.p == Piece.LANTERNS || t.p == Piece.HELIPAD) t.on = true; sparkle(t, 26); visit(t) } else if (show) { t.sqV += 1.8f; sparkle(t, 8) }; t.hue = h; tint(t) } }
        for (r in this.walls.indices) { this.walls[r] = walls[r]; val p = House.PAPERS[walls[r]]; wallPals[r] = palette(p.base to 0.30f, p.trim to 0.6f) }
    }
    internal fun tint(t: Thing) {
        val h = HouseToys.HUES[max(0, t.hue)]
        t.pal = when (t.p) {
            Piece.FRIDGE -> HouseToys.paint(h, six = 0xFF7A5C, seven = 0x7CCB5A)
            Piece.STOVE -> HouseToys.paint(h, six = if (t.since < 5f) 0xFF8A2E else 0x5A4A60, sixGloss = if (t.since < 5f) glow(0.8f) else 1f)
            Piece.LAMP, Piece.PENDANT -> HouseToys.paint(h, six = 0xFFE9B0, sixGloss = if (t.on) glow(1f) else 0.6f)
            Piece.STAR -> HouseToys.paint(h, six = 0xFFD84A, sixGloss = if (t.on) glow(0.95f) else 0.9f)
            Piece.TANK -> HouseToys.paint(h, six = 0xFFE3AE, seven = 0x4FC47A, one = 0xFF8A6A)
            Piece.PLANT -> HouseToys.paint(h, six = 0x5CC36B, seven = 0xFFE27A)
            Piece.SOFA -> HouseToys.paint(h, six = 0xFFC93E)
            Piece.GLOBE -> HouseToys.paint(h, six = 0x4FA6F2, seven = 0x6CCB6A)
            Piece.CHEST -> HouseToys.paint(h, seven = 0xFFD33E)
            Piece.DRUM -> HouseToys.paint(h, seven = 0xFFD33E)
            Piece.ROCKET -> HouseToys.paint(h, six = 0x7FD3FF, sixGloss = glow(0.35f))
            Piece.TUB, Piece.TOILET -> HouseToys.paint(h, six = 0x9FDDF7)
            Piece.SINK -> HouseToys.paint(h, six = 0xCDEBFA, sixGloss = glow(0.25f), seven = 0xFF7F9A)
            Piece.WASHER -> HouseToys.paint(h, six = 0xFFC93E, seven = 0x5CC3E8)
            Piece.BUBBLES -> HouseToys.paint(h, seven = 0xFF8FB0)
            else -> wings.tint(t, h) ?: HouseToys.paint(h)
        }
    }

    // ------------------------------------------------------------------------------- la caméra
    @Synchronized override fun shape(aspect: Float, height: Int) { this.aspect = aspect; points = height; placed = false }
    /** De loin, sur un écran étroit : le milieu de ce qu'on voit de la maison, que le doigt fait glisser. */
    private var pan = 0f
    private fun wide() = aspect >= 1.3f
    private fun far(o: FloatArray) {
        val free = (1f - top - bottom).coerceIn(0.4f, 1f); val tall = HouseRooms.HIGH - HouseRooms.LOW
        // debout, la maison prend les trois quarts de la hauteur et le doigt la fait glisser ; couché, on la voit toute
        val t = if (wide()) max(tall / free, (HouseRooms.RIGHT - HouseRooms.LEFT) / aspect) else tall / min(FILL, free); val half = t * aspect / 2f
        val a = HouseRooms.LEFT + half; val b = HouseRooms.RIGHT - half; pan = if (a < b) pan.coerceIn(a, b) else (a + b) / 2f
        // (s'il reste de la hauteur, du ciel plutôt que de la terre)
        o[0] = pan; o[1] = max((HouseRooms.HIGH + HouseRooms.LOW) / 2f + (top - bottom) * 0.5f * t, HouseRooms.LOW - 1.5f + t * 0.5f); o[2] = t
    }
    /** Fait glisser la vue d'ensemble de [dx] largeurs d'écran. */
    @Synchronized fun slide(dx: Float) { if (focus < 0) { pan -= dx * camT * aspect; idle = 0f } }
    /** Y a-t-il encore de la maison de ce côté (-1 à gauche, 1 à droite) ? */
    fun more(side: Int): Boolean { if (focus >= 0 || wide()) return false; val half = camT * aspect / 2f; return if (side < 0) camX - half > HouseRooms.LEFT + 0.8f else camX + half < HouseRooms.RIGHT - 0.8f }
    /** La machine à laquelle on va jouer : la caméra s'en approche. */
    @Volatile var close: Piece? = null
    private fun aim(o: FloatArray) {
        if (focus < 0) { far(o); return }
        close?.let { p -> val t = thing(p); val free = (1f - top - bottom).coerceIn(0.4f, 1f); o[2] = max(2.05f / free, 1.7f / aspect); o[0] = t.cx; o[1] = t.cy + 0.88f + (top - bottom) * 0.5f * o[2]; return }
        if (distant) { val free = (1f - top - bottom).coerceIn(0.4f, 1f); val t = max(10.5f / free, 7.6f / aspect); o[0] = pad.fx * 0.94f; o[1] = max(HouseRooms.LOW - 0.6f + t * 0.5f, pad.fy - 0.9f + (top - bottom) * 0.5f * t); o[2] = t; return }
        val r = Room.entries[focus]; val free = (1f - top - bottom).coerceIn(0.4f, 1f); val w = 2 * r.hw + (if (r == Room.PAD) 0.26f else 0.34f); val h = r.hh + (when (r) { Room.POOL -> 1.75f; Room.CABIN -> 1.62f; else -> 0.42f }); val t = max(h / free, w / aspect)
        // debout, il reste de la place : la maison la remplit, plutôt que la terre ou le ciel
        val low = when { r.row != 0 -> -3.5f; r == Room.POOL -> -2.3f; r.col in 0..1 -> -3.5f; else -> -1.5f }
        val mid = r.y + r.hh / 2f - (when (r) { Room.POOL -> 0.62f; Room.CABIN -> -0.60f; else -> 0.02f }) + (top - bottom) * 0.5f * t
        o[0] = r.x; o[1] = if (t * free > h * 1.3f) max(mid, min(low + t * (0.5f - bottom), mid + 0.30f * t)) else mid; o[2] = t
    }
    private fun camera(dt: Float) {
        aim(o); val k = if (placed) 1f - exp(-dt * (if (focus >= 0 && distant) 2.6f else 5.2f)) else 1f; placed = true
        camX += (o[0] - camX) * k; camY += (o[1] - camY) * k; camT += (o[2] - camT) * k
        val fov = 0.42f; val d = camT / 2f / tan(fov / 2f); val up = 0.165f
        g.eye[0] = camX * 0.96f; g.eye[1] = camY + d * up; g.eye[2] = d
        MascotDraw.camera(g.vp, fov, aspect, g.eye[0], g.eye[1], d, camX, camY, 0f, near = max(0.5f, d - 9f), far = d + 16f); g.px = camT / points * 1.2f
    }
    @Synchronized fun go(room: Int) { if (room == focus) return; if (room < 0) pan = Room.entries[focus].x; focus = room; idle = 0f; if (room >= 0 && (Room.entries[room] != here || away != null)) travel(Room.entries[room]) }
    /** La pièce voisine, s'il y en a une de ce côté. */
    fun neighbour(dx: Int, dy: Int): Int = Room.beside(Room.entries[max(0, focus)], dx, dy)?.ordinal ?: -1

    // ------------------------------------------------------------------------------- le doigt
    @Synchronized fun touch(x: Float, y: Float) {
        idle = 0f
        val room = roomAt(x, y, 0.2f)
        if (focus < 0) { if (room >= 0) onEvent(What.ROOM, room); return }
        // elle d'abord, puis le meuble le plus proche du doigt
        val s = g.project(mx, my + 0.48f, mz, o)
        if (mascot.presence > 0.5f && hypot((x - o[0]) * aspect / 0.44f, (y - o[1]) / 0.56f) < s) { mascot.poke((x - o[0]) * aspect / s, (o[1] - y) / s); mascot.tickle(0.8f); onEvent(What.MASCOT, 0); return }
        var best: Thing? = null; var score = 1f
        for (t in things) if (t.p != pad.out && shown(t.p.room)) {
            val k = g.project(t.cx + t.dx, t.cy + (t.p.low + t.p.high) / 2f, t.p.z + 0.15f, o); val ex = abs(x - o[0]) * aspect / k / (t.p.a + 0.07f); val ey = abs(y - o[1]) / k / ((t.p.high - t.p.low) / 2f + 0.07f); val e = max(ex, ey)
            if (e < 1f) { val q = 0.35f * e + 0.10f * hypot(ex, ey) - 0.12f * t.p.z + (if (t.hue < 0) 0.06f else 0f); if (best == null || q < score) { score = q; best = t } }
        }
        val b = best
        if (b != null) { if (b.p.room.ordinal != focus) { go(b.p.room.ordinal); onEvent(What.ROOM, focus) }; if (b.hue < 0) { b.sqV += 1.4f; onEvent(What.GHOST, b.p.ordinal) } else { play(b); visit(b); onEvent(What.PIECE, b.p.ordinal) }; return }
        if (room >= 0 && room != focus) { onEvent(What.ROOM, room); return }
        // l'eau : elle plonge ou elle nage ; le sol : elle vient ; le mur : on peut changer son papier peint
        val r = Room.entries[focus]; val fy = r.y; val sc = g.project(r.x, fy, r.lane, o); val at = r.x + (x - o[0]) * aspect / sc
        if (r == Room.POOL && at > HouseRooms.BASIN_L - 0.1f) { val top = o[1] - 0.45f * sc; if (y > top) { swim(at); onEvent(What.FLOOR, focus) } else onEvent(What.FLOOR, -1); return }
        g.project(r.x, fy, -r.hd, o); val skirt = o[1]
        if (y > skirt) { goal = at.coerceIn(r.x + r.lo, r.x + r.hi); using = null; dive = Float.NaN; onEvent(What.FLOOR, focus) } else if (r.walls) onEvent(What.WALL, focus) else onEvent(What.FLOOR, -1)
    }
    private fun roomAt(x: Float, y: Float, z: Float): Int {
        for (r in Room.entries) { g.project(r.x - r.hw, r.y - (if (r == Room.POOL) 1.3f else 0f), z, o); val l = o[0]; val b = o[1]; g.project(r.x + r.hw, r.y + r.hh, z, o); if (x in l..o[0] && y in o[1]..b) return r.ordinal }
        return -1
    }

    // ------------------------------------------------------------------------------- les meubles réagissent
    private fun play(t: Thing) {
        t.since = 0f; t.sqV -= if (t.p in CARS || pad.flies(t.p)) 0.9f else 2.2f
        when (t.p) {
            Piece.LAMP, Piece.PENDANT, Piece.STAR -> { t.on = !t.on; tint(t) }
            Piece.STOVE -> { t.hopV = 1.7f; tint(t) }
            Piece.TOASTER -> t.hopV = 3.1f
            Piece.CHEST -> t.hopV = 3.6f
            Piece.CLOCK, Piece.GLOBE -> t.spinV += 13f
            Piece.TABLE -> t.hopV = 1.9f
            Piece.PLANT -> { t.sqV += 5f; hearts(t, 3, 0.45f) }
            Piece.SINK, Piece.TOILET, Piece.WASHER, Piece.ROCKET, Piece.FRIDGE, Piece.DRUM, Piece.PIANO -> Unit
            Piece.TUB, Piece.BUBBLES -> Unit
            else -> wings.play(t)
        }
    }
    private class Bit { var x = 0f; var y = 0f; var z = 0f; var vx = 0f; var vy = 0f; var vz = 0f; var life = 0f; var age = 9f; var size = 0f; var kind = 0; var rgb = 0; var force = 1f; var pull = 0f; var grow = 0f }
    private val bits = Array(240) { Bit() }; private var bitAt = 0
    internal fun bit(kind: Int, x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, life: Float, size: Float, rgb: Int, force: Float = 1f, pull: Float = 0f, grow: Float = 0f) {
        val b = bits[bitAt++ % bits.size]; b.kind = kind; b.x = x; b.y = y; b.z = z; b.vx = vx; b.vy = vy; b.vz = vz; b.life = life; b.age = 0f; b.size = size; b.rgb = rgb; b.force = force; b.pull = pull; b.grow = grow
    }
    internal fun r1() = rnd.nextFloat() * 2f - 1f
    internal fun sparkle(t: Thing, n: Int) = repeat(n) { bit(ToySprites.SPARK, t.cx + r1() * t.p.a, t.cy + t.p.low + (t.p.high - t.p.low) * rnd.nextFloat(), t.p.z + 0.35f, r1() * 0.5f, 0.3f + 0.5f * rnd.nextFloat(), 0.1f, 0.6f + 0.6f * rnd.nextFloat(), 0.07f + 0.07f * rnd.nextFloat(), if (it % 2 == 0) 0xFFE9A0 else 0xFFFFFF) }
    internal fun hearts(t: Thing, n: Int, up: Float) = repeat(n) { bit(ToySprites.HEART, t.cx + r1() * 0.2f, t.cy + up, t.p.z + 0.2f, r1() * 0.25f, 0.55f + 0.2f * it, 0.05f, 1.4f, 0.075f, 0xFF7F9E, 1f) }
    private var noteAt = 0; private var beat = 0f

    private fun live(t: Thing, dt: Float) {
        val p = t.p; t.since += dt; val s = t.since
        t.popV += (130f * (1f - t.pop) - 11f * t.popV) * dt; t.pop = max(0.02f, t.pop + t.popV * dt)
        t.sqV += (-190f * t.sq - 9f * t.sqV) * dt; t.sq = (t.sq + t.sqV * dt).coerceIn(-0.35f, 0.35f)
        if (t.hopV != 0f || t.hop > 0f) { t.hopV -= 9.8f * dt; t.hop += t.hopV * dt; if (t.hop <= 0f) { t.hop = 0f; t.hopV = if (t.hopV < -1.0f) -0.32f * t.hopV else 0f } }
        t.spinV *= exp(-dt * 1.1f); t.spin += t.spinV * dt
        if (t.hue < 0) return
        fun every(rate: Float) = rnd.nextFloat() < dt * rate
        when (p) {
            Piece.FRIDGE -> { t.open += ((if (s < 2.6f) 1f else 0f) - t.open) * (1f - exp(-dt * 6f)); if (t.open > 0.5f && every(9f)) bit(ToySprites.SMOKE, t.cx + r1() * 0.25f, t.cy + 0.3f + rnd.nextFloat(), p.z + 0.35f, 0f, -0.18f, 0.2f, 1.1f, 0.11f, 0xE6F6FF, 0.35f, grow = 0.8f) }
            Piece.STOVE -> { if (s in 4.9f..5.2f) tint(t); if (s < 4.5f) { if (every(16f)) bit(ToySprites.SMOKE, t.cx - 0.17f + r1() * 0.07f, t.cy + 1.02f, p.z + 0.05f, r1() * 0.08f, 0.55f, 0f, 1.3f, 0.075f, 0xFFFFFF, 0.55f, grow = 1.3f); if (t.hop <= 0f && every(4f)) t.hopV = 0.75f } }
            Piece.CLOCK, Piece.GLOBE -> Unit
            Piece.PIANO -> if (s < 2.4f) { beat -= dt; if (beat <= 0f) { beat = 0.30f; val n = NOTES[noteAt++ % NOTES.size]; onEvent(What.NOTE, n); mascot.dance((n - 60) / 12f, 0.75f); bit(ToySprites.NOTE, t.cx - 0.3f + 0.05f * (n - 60), t.cy + 0.75f, p.z + 0.35f, r1() * 0.2f, 0.75f, 0.1f, 1.5f, 0.10f, HouseToys.HUES[noteAt % 5].main) } }
            Piece.CHEST -> t.open += ((if (t.hop > 0.05f || t.hopV > 0f || s < 0.7f) 1f else 0f) - t.open) * (1f - exp(-dt * 12f))
            Piece.ROCKET -> { t.open = if (s < 3.2f) smooth(s / 1.2f) * smooth((3.2f - s) / 1.1f) else 0f; if (s < 2.9f && every(55f)) bit(ToySprites.SMOKE, t.cx + r1() * 0.05f, t.cy + t.open * ROCKET_UP + 0.02f, p.z + 0.03f, r1() * 0.35f, -0.35f, r1() * 0.2f + 0.1f, 0.9f, 0.08f, if (every(20f)) 0xFFE2B8 else 0xFFFFFF, 0.75f, grow = 1.4f) }
            Piece.TUB -> if (s < 4f && every(12f)) bubble(t.cx + r1() * 0.6f, t.cy + 0.65f, p.z + 0.2f)
            Piece.BUBBLES -> if (s < 2.2f && every(22f)) bubble(t.cx + r1() * 0.25f, t.cy + 0.38f, p.z + 0.2f)
            Piece.SINK -> { t.open += ((if (s < 2.8f) 1f else 0f) - t.open) * (1f - exp(-dt * 10f)); if (t.open > 0.3f && every(45f)) bit(ToySprites.GLOW, t.cx + r1() * 0.012f, t.cy + 0.88f, p.z, r1() * 0.05f, -0.3f, 0.02f, 0.22f, 0.030f, 0x9ADFFF, 1f, pull = 3f); if (t.open > 0.5f && every(14f)) bubble(t.cx + r1() * 0.2f, t.cy + 0.84f, p.z + 0.1f, 0.6f) }
            Piece.WASHER -> { val run = if (s < 4.2f) smooth(s / 0.8f) * smooth((4.2f - s) / 0.9f) else 0f; t.open = run; t.spin += (0.0f + 9f * run) * dt; if (run > 0.4f && every(7f)) bubble(t.cx + r1() * 0.25f, t.cy + 0.86f, p.z + 0.1f, 0.7f) }
            Piece.TOILET -> { t.open += ((if (s < 1.8f) 1f else 0f) - t.open) * (1f - exp(-dt * 9f)); if (s in 0.45f..0.75f && every(70f)) bit(ToySprites.GLOW, t.cx + r1() * 0.08f, t.cy + 0.45f, p.z + 0.15f, r1() * 0.7f, 1.5f + 0.6f * rnd.nextFloat(), 0.25f * r1(), 0.7f, 0.040f, 0x8FD8FF, 1f, pull = 5.5f) }
            Piece.TANK -> if (every(if (s < 2.5f) 14f else 0.9f)) bit(ToySprites.BLUR, t.cx + 0.13f + r1() * 0.03f, t.cy + 0.68f, p.z + 0.16f, r1() * 0.03f, 0.26f, 0f, 1.35f, 0.016f, 0xFFFFFF, 0.85f)
            else -> wings.live(t, dt)
        }
    }
    internal fun bubble(x: Float, y: Float, z: Float, k: Float = 1f) = bit(ToySprites.BLUR, x, y, z, r1() * 0.16f, 0.35f + 0.2f * rnd.nextFloat(), 0.12f, 1.7f + rnd.nextFloat(), (0.035f + 0.055f * rnd.nextFloat()) * k, intArrayOf(0xFFFFFF, 0xD6F2FF, 0xFFE1F0)[rnd.nextInt(3)], 0.75f)

    // ------------------------------------------------------------------------------- la mascotte chez elle
    /** La pièce où elle est. */
    var here = Room.LIVING; private set
    internal var mx = here.x + 0.2f; private set
    internal var my = 0f; private set
    internal var mz = LANE; private set
     private var yaw = 0f
    private var goal = mx; private var using: Thing? = null; private var on: Thing? = null; private var jump = -1f; private var jx = 0f; private var jy = 0f; private var jz = 0f; private var tx = 0f; private var ty = 0f; private var tz = 0f; private var stay = 0f; private var away: Room? = null
    /** Dans l'eau ; où elle va nager (NaN : nulle part) ; sur le toboggan (0 à 1, -1 : non) ; la pièce où aller quand la voiture sera rentrée. */
    private var wet = false; private var dive = Float.NaN; private var ride = -1f; private var later: Room? = null
    val position: Int get() = here.ordinal

    // ce que les animaux savent d'elle
    internal val home: Boolean get() = away == null
    internal fun seatOf(): Piece? = on?.p
    internal fun wants(): Piece? = using?.p
    /** Un animal vient la voir, ou lui rend la balle. */
    internal fun met(p: HousePet) { if (jump < 0f && ride < 0f && !wet && mascot.walk < 0.05f && mascot.mood != Mascot.Mood.ASLEEP) { mascot.look((p.wx - mx) / 0.8f, 0.6f); mascot.act(if (rnd.nextBoolean()) Mascot.Act.WAVE else Mascot.Act.CLAP) } }
    internal fun throwing(way: Float) { mascot.look(way * 1.4f, 0.2f); mascot.act(Mascot.Act.CHEER) }
    internal fun hearts(p: HousePet, n: Int) = repeat(n) { bit(ToySprites.HEART, p.wx + r1() * 0.14f, p.wy + 0.42f, p.wz + 0.12f, r1() * 0.16f, 0.45f + 0.15f * rnd.nextFloat(), 0.04f, 1.3f, 0.058f, 0xFF7F9E, 0.95f) }
    @Volatile private var petted: HousePet? = null
    /** Le doigt se pose : sur un animal ? Alors il le caresse, et la pièce ne glisse pas. */
    @Synchronized fun pat(x: Float, y: Float): Boolean { petted = null; if (focus < 0) return false; val p = pets.hit(x, y) ?: return false; petted = p; idle = 0f; p.touch(); return true }
    @Synchronized fun stroke(dx: Float, dy: Float) { petted?.stroke(hypot(dx * aspect, dy), dx) }
    /** Le meuble de l'animal qu'on vient de toucher. */
    internal fun patted(): Piece? = petted?.piece

    /** A-t-elle fini de s'asseoir ? Est-elle à bord de [p], ou en chemin ? */
    internal val settled: Boolean get() = on != null && jump < 0f
    internal fun boards(p: Piece) = (away ?: here) == Room.PAD && (using?.p == p || on?.p == p)
    /** De là-haut, elle nous fait signe. */
    internal fun wave() = mascot.act(Mascot.Act.WAVE)
    /** Elle sort de la trappe de l'héliport (0 à 1, -1 : non). */
    private var rung = -1f

    private fun visit(t: Thing) { if (on === t) { mascot.act(Mascot.Act.HOP); stay = 0f; return }; using = t; goal = beside(t); dive = Float.NaN }
    /** Où se tenir pour s'en servir sans le cacher : à côté, du côté du milieu de la pièce ; derrière une voiture, qui part vers la gauche. */
    private fun beside(t: Thing): Float { val r = t.p.room; val lo = r.x + r.lo; val hi = r.x + r.hi
        if (t.p in CARS) return (t.cx + t.p.a + 0.30f).coerceIn(lo, hi); if (t.p.sits || t.p == Piece.RUG || t.p == Piece.MAT || r == Room.POOL) return t.cx.coerceIn(lo, hi)
        val side = if (t.p.x > 0f) -1f else 1f; return (t.cx + side * (t.p.a + 0.36f)).coerceIn(lo, hi) }
    /** La voiture qui roule, ou qui attend que la voie soit libre. */
    private fun busy(): Thing? = things.firstOrNull { it.trip >= 0f || it.wants }
    private fun travel(r: Room) {
        later = null; if ((r == Room.GARAGE || r == Room.STAND) && busy() != null) { later = r; return }
        using = null; dive = Float.NaN; if (away == null && r.row == here.row && abs(r.col - here.col) == 1 && r != Room.PAD && here != Room.PAD) goal = r.x + r.home else { away = r; mascot.leave() } }
    private fun leap(x: Float, y: Float, z: Float) { jump = 0f; jx = mx; jy = my; jz = mz; tx = x; ty = y; tz = z; mascot.act(Mascot.Act.HOP) }
    /** Vers l'eau : elle saute depuis le bord, ou nage si elle y est déjà. */
    private fun swim(x: Float) { using = null; dive = x.coerceIn(HouseRooms.BASIN_L + 0.55f, SWIM); goal = Room.POOL.x + Room.POOL.hi }
    /** Nage-t-elle (ou plonge-t-elle) ? */
    internal val swims: Boolean get() = wet || here == Room.POOL && jump >= 0f && on == null && tx > HouseRooms.BASIN_L + 0.3f
    private fun plouf(force: Float) { wings.splash(mx, mz, force); onEvent(What.SPLASH, 0) }
    /** La voie du garage est-elle libre devant [t] ? */
    internal fun clear(t: Thing) = things.none { it !== t && it.trip >= 0f } && (away != null || (here != Room.GARAGE && here != Room.STAND) || mx > t.cx + t.p.a - 0.10f)

    private fun walk(dt: Float) {
        idle += dt; stay += dt
        later?.let { r -> if (busy() == null) { if (focus == r.ordinal) travel(r) else later = null } }
        away?.let { r ->
            if (mascot.presence < 0.06f) { here = r; mx = r.x + r.home; mz = r.lane; my = r.y; on = null; wet = false; ride = -1f; jump = -1f; away = null; yaw = 0f; rung = -1f; if (r == Room.PAD) { rung = 0f; mx = r.x + HousePadToys.HATCH; mz = HousePadToys.HATCH_Z; my = r.y - 1.05f }; goal = using?.takeIf { it.p.room == r }?.let { beside(it) } ?: (r.x + r.home); mascot.enter() }
            mascot.walk = 0f; return
        }
        if (rung >= 0f) { rung += dt / 1.15f; my = here.y - 1.05f * (1f - min(1f, rung)); mascot.walk = 0.8f; if (rung >= 1f) { rung = -1f; leap(here.x + here.home, here.y, here.lane) }; return }
        if (jump >= 0f) {
            val l = hypot(tx - jx, ty - jy); jump += dt / (0.42f + 0.10f * l); val k = min(1f, jump); val e = smooth(k); mx = jx + (tx - jx) * (if (l > 1.2f) k else e); mz = jz + (tz - jz) * e; my = jy + (ty - jy) * k + (0.43f + 0.10f * l) * 4f * k * (1f - k); mascot.walk = 0f
            yaw += ((if (l > 1.2f) (if (tx > jx) 0.5f else -0.5f) else 0f) - yaw) * (1f - exp(-dt * 9f))
            if (k >= 1f) { jump = -1f; my = ty; if (on != null) goal = mx; here = Room.at(here.row, mx); val q = on
                if (q?.p == Piece.SLIDE) { on = null; ride = 0f } else if (q != null) { q.sqV -= 3.2f; q.since = 0f; stay = 0f; if (q.p == Piece.RING) plouf(0.5f) } else if (tx > HouseRooms.BASIN_L + 0.3f && here == Room.POOL) { wet = true; stay = 0f; plouf(1f); if (dive.isNaN()) dive = mx } }
            return
        }
        if (ride >= 0f) {
            val q = thing(Piece.SLIDE); ride += dt * (0.55f + 1.5f * ride); val u = -0.46f + 1.0f * min(1f, ride); mx = q.cx + u; mz = q.p.z + 0.02f; my = q.cy + HouseWingToys.slideY(u) + 0.02f; mascot.walk = 0f; yaw += (0.95f - yaw) * (1f - exp(-dt * 9f))
            if (ride >= 1f) { ride = -1f; dive = min(SWIM, mx + 0.95f); leap(mx + 0.80f, HouseRooms.WATER + SUNK, 0.10f) }
            return
        }
        val u = using; val r = here; val car = if (r == Room.GARAGE || r == Room.STAND) busy() else null
        if (wet) {
            // elle nage ; dès qu'on lui demande autre chose, elle ressort sur la terrasse
            if (!dive.isNaN()) { val d = dive - mx; mx += (if (d > 0) 1f else -1f) * min(abs(d), dt * min(0.95f, 0.2f + abs(d) * 1.6f)); mascot.walk = min(0.55f, abs(d)); yaw += ((if (abs(d) > 0.08f) (if (d > 0) 0.85f else -0.85f) else 0f) - yaw) * (1f - exp(-dt * 5f)); if (abs(d) > 0.2f && rnd.nextFloat() < dt * 7f) wings.drop(mx, mz) }
            mz += (0.10f - mz) * (1f - exp(-dt * 3f)); my = HouseRooms.WATER + SUNK + 0.028f * sin(time * 1.9f); if (stay > 9f && idle > 9f) mascot.look(0f, 0.2f)
            if (dive.isNaN()) { if (u != null && u.p == Piece.RING) { using = null; on = u; wet = false; seat(u) } else { wet = false; plouf(0.35f); leap(r.x + r.hi, r.y, r.lane) } }
            return
        }
        // en l'air, elle ne descend pas ; ce qu'on lui a demandé attendra
        on?.let { q -> if (q.p == pad.out) { mascot.walk = 0f; stay = 0f; board(q, dt); goal = mx; return } }
        val leave = on != null && u !== on && (u != null || !dive.isNaN() || abs(goal - mx) > 0.15f)
        if (leave) { val q = on!!; on = null; if (q.p == Piece.RING && !dive.isNaN()) { wet = true; plouf(0.5f); return }; leap(q.cx.coerceIn(r.x + r.lo, r.x + r.hi), r.y, r.lane); return }
        on?.let { q -> mascot.walk = 0f; if (pad.flies(q.p)) { board(q, dt); return }; yaw += (0f - yaw) * (1f - exp(-dt * 6f)); if (q.p == Piece.SOFA || q.p == Piece.BED) mx += (q.cx + aside(q.p) - mx) * (1f - exp(-dt * 3f)); wings.carry(q)?.let { c -> mx = c[0]; my = c[1]; mz = c[2] }; return }
        val to = if (car != null) max(goal, min(car.cx + car.p.a + 0.30f, Room.GARAGE.x + Room.GARAGE.hi)) else goal; val d = to - mx
        mz += (r.lane - mz) * (1f - exp(-dt * 6f))
        if (abs(d) > 0.025f && pets.blocks(mx, to, r.row, dt)) { mascot.walk = max(0f, mascot.walk - dt * 5f); return }
        if (abs(d) > 0.025f) {
            val v = min(1.35f, 0.25f + abs(d) * 2.6f); mx += (if (d > 0) 1f else -1f) * min(abs(d), v * dt); mascot.walk = min(1f, mascot.walk + dt * 5f) * min(1f, 0.35f + abs(d) * 3f); here = Room.at(r.row, mx)
            val face = if (d > 0) 1.05f else -1.05f; yaw += (face * min(1f, abs(d) * 4f) - yaw) * (1f - exp(-dt * 8f)); return
        }
        mascot.walk = max(0f, mascot.walk - dt * 6f)
        if (!dive.isNaN() && r == Room.POOL) { leap(max(HouseRooms.BASIN_L + 0.65f, min(dive, mx + 1.3f)), HouseRooms.WATER + SUNK, 0.10f); return }
        val face = if (u != null && !u.p.sits) ((u.cx - mx) * 0.9f).coerceIn(-0.6f, 0.6f) else 0f; yaw += (face - yaw) * (1f - exp(-dt * 7f))
        if (u != null && !pad.ready(u.p)) { stay = 0f; return }
        if (u != null) {
            using = null; stay = 0f
            if (u.p == Piece.SLIDE) { on = u; leap(u.cx - 0.48f, u.cy + 1.07f, u.p.z + 0.02f) }
            else if (u.p.sits) { on = u; seat(u) }
            else { mascot.look(((u.cx - mx) / 1.2f), 0.2f); mascot.act(when (u.p) { Piece.RUG, Piece.MAT, Piece.JUKEBOX, Piece.CHIME -> Mascot.Act.SPIN; Piece.CLOCK, Piece.GLOBE, Piece.SCOPE, Piece.PEGBOARD, Piece.CLAW -> Mascot.Act.THINK; Piece.TANK, Piece.PLANT, Piece.PALM, Piece.HANGPOT, Piece.CITY, Piece.OFFROAD, Piece.RACER, Piece.CAT, Piece.DOG -> Mascot.Act.WAVE; Piece.ROCKET, Piece.TOASTER, Piece.CHEST, Piece.PANNIER, Piece.BALLOON -> Mascot.Act.CLAP; else -> Mascot.Act.CHEER }) }
        } else if (idle > 7f && stay > 6f) {        // personne ne touche : elle se promène chez elle
            stay = 0f; val at = if (focus >= 0) focus else position; val some = things.filter { it.hue >= 0 && it.p.room.ordinal == at && it !== on && it.p !in CARS && !pad.flies(it.p) }
            if (some.isNotEmpty() && at == position) visit(some[rnd.nextInt(some.size)])
        }
        if (night && on?.p == Piece.BED && stay > 5f) mascot.mood = Mascot.Mood.ASLEEP
    }
    /** Sur le canapé ou le lit, elle laisse sa place à l'animal qui s'y couche. */
    private fun aside(p: Piece) = if (pets.on(p)) -0.28f else 0.1f
    /** À bord d'une machine : elle va où elle va, et regarde devant elle. */
    private fun board(q: Thing, dt: Float) { val c = pad.carry(q.p); mx = c[0]; my = c[1]; mz = c[2]; val n = 2f * PI.toFloat(); var d = (pad.facing(q.p) - yaw) % n; if (d > n / 2f) d -= n; if (d < -n / 2f) d += n; yaw = (yaw + d * (1f - exp(-dt * 7f))) % n; if (yaw > n / 2f) yaw -= n; if (yaw < -n / 2f) yaw += n }
    private fun seat(u: Thing) = if (pad.flies(u.p)) pad.carry(u.p).let { leap(it[0], it[1], it[2]) } else leap(u.cx + u.dx + (if (u.p == Piece.TUB) -0.05f else if (u.p == Piece.HAMMOCK || u.p == Piece.RING || u.p == Piece.WICKER || u.p == Piece.BEANBAG) 0f else aside(u.p)), u.cy + u.p.seat, u.p.z + (if (u.p == Piece.TUB || u.p == Piece.HAMMOCK || u.p == Piece.RING) 0f else 0.10f))

    // ------------------------------------------------------------------------------- le temps qui passe
    @Synchronized override fun update(dt: Float) {
        time += dt; camera(dt); walk(dt)
        val b = on
        if (night && b != null && b.p == Piece.BED && jump < 0f && stay > 6f && idle > 6f) mascot.mood = Mascot.Mood.ASLEEP else if (mascot.mood == Mascot.Mood.ASLEEP) mascot.mood = Mascot.Mood.HAPPY
        mascot.update(dt); wings.update(dt); pets.update(dt); pad.update(dt)
        for (t in things) live(t, dt)
        for (q in bits) if (q.age < q.life) { q.age += dt; q.vy -= q.pull * dt; q.x += (q.vx + (if (q.kind == ToySprites.BLUR || q.kind == ToySprites.NOTE) 0.10f * sin(q.age * 4f + q.size * 200f) else 0f)) * dt; q.y += q.vy * dt; q.z += q.vz * dt }
        if (rnd.nextFloat() < dt * 1.7f) bit(ToySprites.SMOKE, CHIM_X + r1() * 0.05f, 2 * STOREY + 1.58f, 0.1f, 0.10f, 0.42f, 0f, 3.2f, 0.16f, 0xFFFFFF, 0.55f, grow = 1.6f)
    }

    // ------------------------------------------------------------------------------- le dessin
    private fun rgb(s: ToySink, n: String, c: Int, w: Float) = s.vec(n, (c shr 16 and 255) / 255f, (c shr 8 and 255) / 255f, (c and 255) / 255f, w)
    private fun shown(r: Room): Boolean {
        g.project(r.x - r.hw, r.y - (if (r == Room.POOL) 1.5f else if (r == Room.CABIN) 0.4f else 0.1f), HD, o); val l = o[0]; val b = o[1]; g.project(r.x + r.hw, r.y + r.hh + 0.6f, HD, o); return o[0] > -0.02f && l < 1.02f && b > -0.02f && o[1] < 1.02f
    }
    @Synchronized override fun draw(s: ToySink) {
        g.coarse = distant
        // dehors : le ciel, la pelouse
        s.program(ToySink.BACK); g.project(0f, 0f, -9f, o); val horizon = 1f - 2f * o[1]
        rgb(s, "uTop", if (night) 0x2E3A86 else 0x7CC6F7, horizon); rgb(s, "uMid", if (night) 0x8E86D8 else 0xDDF3FF, 0.05f); rgb(s, "uLow", if (night) 0x4F8F86 else 0xA6DE86, aspect); rgb(s, "uFront", if (night) 0x33695E else 0x74C062, 0f)
        g.project(2.6f, 7.4f, -9f, o); s.vec("uHalo", (2f * o[0] - 1f) * aspect, 1f - 2f * o[1], 0.9f, 0.10f); s.draw(MascotDraw.QUAD)
        sprites.clear(g.vp)
        for (k in 0 until 9) { val x = ((k * 5.3f + time * 0.09f) % 47.7f) - 23.8f; val y = 5.2f + (k * 2.7f) % 6.4f; val a = if (night) 0.18f else 0.80f; for (q in 0..3) for (e in 0..1) sprites.add(ToySprites.SMOKE, x + CLOUD[q * 3], y + CLOUD[q * 3 + 1], -8.5f, CLOUD[q * 3 + 2] * 1.55f, CLOUD[q * 3 + 2] * 1.15f, if (night) 0xB9B4F0 else 0xFFFFFF, a) }
        if (night) for (k in 0 until 60) sprites.add(ToySprites.SPARK, ((k * 7.7f) % 43f) - 21.5f, 3.6f + (k * 3.1f) % 11.7f, -8.8f, 0.17f, 0.17f, 0xFFF6CF, 0.55f + 0.35f * sin(time * 1.4f + k))
        s.program(ToySink.SPRITE); s.mat("uVP", g.vp); s.sprites(sprites.v, sprites.n)

        val seen = BooleanArray(Room.entries.size) { shown(Room.entries[it]) }
        s.program(ToySink.DECAL); s.mat("uVP", g.vp); g.decal(s, 0f, -0.15f, 0.1f, 2 * HW + 0.35f, HD + 0.25f, 0.5f, 0.3f, 0x1F4A2A, 0.42f)
        // la maison
        val dusk = if (night) 0.55f else 0f
        fun tint(k: Float) = if (night) s.vec("uTint", 0.72f, 0.70f, 0.98f, k) else s.vec("uTint", 1.11f, 1.14f, 1.06f, 1f)      // (le jour : la lumière du dehors)
        g.begin(s, ToySink.TOY); tint(dusk)
        wings.outside(s); for (k in TREES.indices step 3) { g.at(TREES[k], -0.15f, TREES[k + 1], k * 0.7f, TREES[k + 2]); g.toy(s, HouseToys.TREE, TREE_PAL) }
        for (k in 0 until BUSHES.size / 3) { g.at(BUSHES[k * 3], -0.17f, BUSHES[k * 3 + 1], k * 0.4f, BUSHES[k * 3 + 2]); g.toy(s, HouseToys.BUSH, BUSH_PALS[k % 2]) }
        g.at(0f, 2 * STOREY - 0.02f, 0f); val far = g.coarse; g.coarse = false; g.toy(s, HouseToys.ROOF, ROOF_PAL); g.toy(s, HouseToys.TILES, ROOF_PAL); g.at(0f, 2 * STOREY + 0.78f, HD - 0.08f); g.toy(s, HouseToys.ATTIC, ROOF_PAL); g.coarse = far; for (c in intArrayOf(-1, 1)) { g.at(c * (HW + HouseToys.GAP), 2 * STOREY, 0f); g.toy(s, HouseToys.FLOOR, SIDE_PAL) }; g.at(CHIM_X, 2 * STOREY + 0.58f, 0.1f); g.toy(s, HouseToys.CHIMNEY, CHIMNEY_PAL)
        for (row in -1..1) for (side in intArrayOf(-1, 1)) { g.at(side * (2 * HW + 0.15f), row * STOREY, 0f); g.toy(s, if (row == 0) HouseToys.ARCH else HouseToys.SIDE, SIDE_PAL) }        // (au rez-de-chaussée, on passe au garage et à la véranda)
        // chaque pièce : murs, sol, fenêtre, meubles, avec ses lampes
        for (r in Room.entries) if (seen[r.ordinal]) room(s, r, dusk)
        s.vec("uRoomH", 0f); s.vec("uLampA", 0f); s.vec("uLampB", 0f)

        if (pad.away) { g.begin(s, ToySink.TOY); tint(dusk); pad.fly(s) }

        val lamp = lampOf(here); val lit = wings.light(here)
        val fine = focus >= 0 && points * 1.05f / camT > 230f
        if (s.ready(mascot, fine)) { val sink = if (wet || jump >= 0f && here == Room.POOL || ride >= 0f || on?.p == Piece.RING || on != null && pad.flies(on!!.p)) bare.of(s) else s
            val q = on?.p?.takeIf { jump < 0f && pad.flies(it) }
            if (q != null && pad.aboard(sink, q, yaw, fine, dusk)) Unit else
            if (lamp?.on != true && lit != null) g.mascot(sink, mascot, mx, my, mz, yaw, SIZE, fine, 0x9A94D8, 0.18f * dusk, lit[0], lit[1], lit[2], lit[3], 0xFFC884, lit[4] * 0.7f)
            else g.mascot(sink, mascot, mx, my, mz, yaw, SIZE, fine, 0x9A94D8, if (lamp?.on == true) 0.15f * dusk else 0.6f * dusk, lamp?.cx ?: 0f, (lamp?.cy ?: 0f) + 1.2f, (lamp?.p?.z ?: 0f) + 0.2f, 2.8f, 0xFFC884, if (lamp?.on == true) (if (night) 0.6f else 0.25f) else 0f) }
        pets.draw(s, seen, dusk); pad.fur(s, seen[Room.PAD.ordinal], dusk)
        // la mousse, devant elle ; l'eau et les vitres, en dernier
        g.begin(s, ToySink.TOY); tint(dusk * 0.7f)
        thing(Piece.TUB).let { if (seen[Room.BATH.ordinal]) { place(it); g.toy(s, HouseToys.FOAM, it.pal) } }
        if (seen[Room.LIVING.ordinal]) thing(Piece.TANK).let { if (it.hue >= 0) { place(it); s.vec("uAlpha", 0.24f); g.toy(s, HouseToys.WATER, WATER_PAL) } }
        if (seen[Room.BATH.ordinal]) thing(Piece.WASHER).let { if (it.hue >= 0) { g.at(it.cx + shake(it), it.cy + 0.36f, it.p.z + 0.30f, scale = it.pop); s.vec("uAlpha", 0.30f); g.toy(s, HouseToys.PORT, WATER_PAL) } }
        if (Room.entries.any { seen[it.ordinal] && it.ordinal > 3 }) { wings.panes(s, seen); g.begin(s, ToySink.TOY); tint(dusk * 0.7f) }
        pad.glass(s, seen[Room.PAD.ordinal])
        // ce qu'on peut encore gagner, en transparence, sous sa pièce d'or
        val near = !distant
        if (near) for (t in things) if (t.hue < 0 && seen[t.p.room.ordinal]) { s.vec("uAlpha", 0.56f + 0.05f * sin(time * 1.8f + t.p.ordinal)); piece(s, t, GHOST) }
        if (near) { s.vec("uAlpha", 1f); s.vec("uTint", 1f, 1f, 1f, 0f); for (t in things) if (t.hue < 0 && seen[t.p.room.ordinal]) { val k = t.p.ordinal; val y = if (t.p.high < 0.3f) t.p.high + 0.10f else t.p.low + (t.p.high - t.p.low) * 0.62f
            g.at(t.cx, t.cy + y + 0.03f * sin(time * 1.7f + k), t.p.z + 0.42f, 0.75f * sin(time * 0.9f + k * 1.3f), 0.95f + t.sq); g.toy(s, HouseToys.COIN, COIN_PAL) } }

        lights(s, seen); effects(s, seen)
    }

    internal fun lampOf(r: Room): Thing? = when (r) { Room.KITCHEN -> thing(Piece.PENDANT); Room.LIVING -> thing(Piece.LAMP); Room.BEDROOM -> thing(Piece.STAR); Room.CABIN -> thing(Piece.LANTERNS); else -> null }?.takeIf { it.hue >= 0 }
    private fun lampY(t: Thing) = t.cy + when (t.p) { Piece.PENDANT -> -0.70f; Piece.LAMP -> 1.36f; Piece.LANTERNS -> -0.25f; else -> 0.80f }
    /** La lumière d'une pièce, pour tout ce qui s'y dessine. */
    internal fun lit(s: ToySink, r: Room, dusk: Float) {
        val x = r.x; val y = r.y; val lamp = lampOf(r); val lit = lamp?.on == true; val own = if (lit) null else wings.light(r); val shade = dusk * (if (lit) 0.35f else if (own != null) 0.45f else 0.85f); val open = !r.walls
        if (night) s.vec("uTint", 0.72f, 0.70f, 0.98f, shade) else if (r.row < 0) s.vec("uTint", 0.97f, 0.93f, 0.96f, 1f) else s.vec("uTint", 1.11f, 1.14f, 1.06f, 1f)
        s.vec("uAlpha", 1f); s.vec("uRoom", x, y + r.hh / 2f, 0f, 0f); s.vec("uRoomH", if (open) 9f else if (r.twin != null) 2 * HW else HW, r.hh / 2f, HD, if (open) 0.22f else 0.58f); if (r.twin != null) s.vec("uRoom", x + (if (r.twin!!.x > x) HW else -HW), y + r.hh / 2f, 0f, 0f)
        if (lit) { s.vec("uLampA", lamp!!.cx, lampY(lamp), lamp.p.z + 0.25f, 2.7f); s.vec("uLampC", 1f, 0.78f, 0.46f, (if (night) 0.85f else 0.42f)) } else if (own != null) { s.vec("uLampA", own[0], own[1], own[2], own[3]); s.vec("uLampC", 1f, 0.80f, 0.56f, own[4]) } else s.vec("uLampA", 0f)
    }
    private fun room(s: ToySink, r: Room, dusk: Float) {
        val x = r.x; val y = r.y; lit(s, r, dusk)
        // sol, mur du fond et son papier peint
        if (r != Room.POOL && r != Room.CABIN && r != Room.PAD) { val f = FLOORS[r.ordinal]; s.vec("uPat", f.kind.toFloat(), f.step, 0f, 0f); rgb(s, "uPatC", f.ink, f.force); g.at(x, y, 0f); g.toy(s, HouseToys.FLOOR, FLOOR_PALS[r.ordinal]) }
        if (r.walls) { val w = House.PAPERS[walls[r.ordinal]]; s.vec("uPat", w.kind.toFloat(), w.step, 1f, 0f); rgb(s, "uPatC", w.ink, w.force); g.at(x, y, -HD); g.toy(s, HouseToys.WALL, wallPals[r.ordinal]) }; s.vec("uPat", 0f)
        if (r.ordinal > 3) wings.shell(s, r) else { if (r.col == 0) { g.at(0f, y, 0f); g.toy(s, HouseToys.ARCH, SIDE_PAL) }; if (r == Room.KITCHEN) wings.hatch(s)
            g.at(x + WIN_X[r.ordinal], y + 1.62f, -HD + 0.06f, scale = 0.86f); g.toy(s, HouseToys.WINDOW, if (night) WIN_NIGHT else WIN_DAY) }
        // les ombres posées, puis les meubles gagnés
        s.program(ToySink.DECAL); s.mat("uVP", g.vp)
        for (t in things) if (t.p.room == r && t.hue >= 0 && t.p.y == 0f && t.p != Piece.RUG && t.p != Piece.MAT && t.p != Piece.HELIPAD && t.trip < 0f) { val up = if (t.p == Piece.ROCKET) t.open * 2f else pad.lift(t.p); g.decal(s, t.cx, y + 0.004f, t.p.z + 0.05f, t.p.a * 0.94f, DEEP[t.p.ordinal], 0.13f, 0.12f, 0x3A2440, 0.42f * min(1f, t.pop) / (1f + up)) }
        if (away == null && r == here && !wet && ride < 0f && on?.p != Piece.RING) g.decal(s, mx, y + 0.045f, mz + 0.02f, 0.24f, 0.19f, 0.15f, 0.19f, 0x3A2440, (if (on != null && jump < 0f || my < y - 0.02f) 0f else 0.42f) / (1f + 2.5f * max(0f, my - y)) * mascot.presence)
        s.program(ToySink.TOY); s.mat("uVP", g.vp)
        for (t in things) if (t.p.room == r && t.hue >= 0) piece(s, t, t.pal)
    }
    internal fun place(t: Thing) = g.at(t.cx, t.cy, t.p.z, scale = t.pop, squash = 1f + t.sq * (if (t.p.y > 0f || t.p == Piece.RUG || t.p == Piece.MAT || t.p == Piece.HELIPAD) 0.6f else 0.8f))
    /** Un dessin sans l'ombre que la mascotte pose à ses pieds (dans l'eau, il n'y a pas de sol). */
    private class Bare { private var to: ToySink? = null; private var made: ToySink? = null
        fun of(s: ToySink): ToySink { if (to !== s) { to = s; made = object : ToySink by s { private var off = false
            override fun program(kind: Int) { off = kind == com.goodbrainrot.app.ui.mascot.MascotSink.SHADOW; s.program(kind) }
            override fun draw(mesh: String) { if (!off) s.draw(mesh) } } }; return made!! } }
    private val bare = Bare()
    private fun shake(t: Thing) = if (t.open > 0f) 0.012f * t.open * sin(time * 47f) else 0f
    /** Un meuble et ses parties mobiles. */
    private fun piece(s: ToySink, t: Thing, pal: FloatArray) {
        val x = t.cx; val y = t.cy; val z = t.p.z; val k = t.pop; val up = 1f + t.sq * 0.8f; val ghost = pal === GHOST
        fun one(a: Toy) { place(t); g.toy(s, a, pal) }
        fun part(a: Toy, dx: Float, dy: Float, dz: Float, yaw: Float = 0f, scale: Float = 1f, roll: Float = 0f, pitch: Float = 0f, p: FloatArray = pal) { g.at(x + dx * k, y + dy * k * up, z + dz * k, yaw, scale * k, roll, pitch); g.toy(s, a, p) }
        when (t.p) {
            Piece.FRIDGE -> { one(HouseToys.FRIDGE); part(HouseToys.FRIDGE_DOOR, -0.36f, 0f, 0.29f, yaw = -1.75f * t.open) }
            Piece.STOVE -> { one(HouseToys.STOVE); part(HouseToys.POT, -0.17f, 0.785f, 0.02f); part(HouseToys.POT_LID, -0.17f, 0.995f + t.hop, 0.02f, roll = 0.35f * sin(time * 21f) * min(1f, t.hop * 9f)) }
            Piece.TOASTER -> { one(HouseToys.CABINET); part(HouseToys.TOASTER, 0f, 0.775f, 0f); for (q in 0..1) part(HouseToys.TOAST, 0f, 0.99f + max(0f, t.hop - 0.03f * q), 0.042f - 0.084f * q, roll = min(1f, t.hop * 2f) * (if (q == 0) 0.5f else -0.4f), p = if (ghost) pal else TOAST_PAL) }
            Piece.TABLE -> { one(HouseToys.TABLE); part(HouseToys.BOWL, 0f, 0.665f, 0.05f); for (q in 0..4) { val a = q * 1.6f; val u = max(0f, t.hop - 0.05f * (q % 3)); part(HouseToys.FRUIT, if (q == 4) 0f else 0.10f * cos(a), 0.86f + (if (q == 4) 0.09f else 0f) + u * (1f + 0.15f * q), 0.05f + (if (q == 4) 0f else 0.10f * sin(a)), yaw = a + u * 5f, scale = 0.92f, p = if (ghost) pal else FRUIT_PALS[q % 3]) } }
            Piece.CLOCK -> { val a = clock(); one(HouseToys.CLOCK); part(HouseToys.HAND, 0f, 0f, 0.085f, scale = 0.80f, roll = -a / 12f - t.spin); part(HouseToys.HAND, 0f, 0f, 0.105f, scale = 1.18f, roll = -a - t.spin * 3f) }
            Piece.LAMP -> one(HouseToys.LAMP)
            Piece.PENDANT -> { g.at(x, y, z, scale = k, roll = 0.55f * t.sq); g.toy(s, HouseToys.PENDANT, pal) }
            Piece.SOFA -> one(HouseToys.SOFA)
            Piece.RUG -> one(HouseToys.RUG)
            Piece.TANK -> { one(HouseToys.TANK); if (!ghost) for (q in 0..2) { val w = 0.55f + 0.16f * q + (if (t.since < 2.5f) 1.6f else 0f) * 0f; val a = time * w + q * 2.1f; val right = cos(a) > 0f; part(HouseToys.FISH, 0.23f * sin(a), 0.76f + 0.10f * q + 0.02f * sin(time * 1.7f + q), 0.05f - 0.05f * q, yaw = (if (right) 0f else PI.toFloat()) + 0.18f * sin(time * 9f + q), scale = 1.25f, p = FISH_PALS[q]) } }
            Piece.PIANO -> one(HouseToys.PIANO)
            Piece.PLANT -> { part(HouseToys.SHELF, 0f, 0f, 0f, p = if (ghost) pal else t.pal); part(HouseToys.PLANT_POT, 0f, 0.03f, 0.02f); g.at(x, y + 0.23f * k, z + 0.02f, scale = k * (1f + 0.35f * bump(t.since, 1.6f)), roll = 0.05f * sin(time * 1.1f) + t.sq * 0.5f); g.toy(s, HouseToys.PLANT, pal) }
            Piece.BED -> one(HouseToys.BED)
            Piece.STAR -> { one(HouseToys.STAND); part(HouseToys.STAR, 0f, 0.505f, 0.01f, yaw = 0.25f * sin(time * 0.8f)) }
            Piece.CHEST -> { one(HouseToys.CHEST); if (!ghost) part(HouseToys.BALL, 0f, 0.27f + t.hop, 0f, yaw = t.hop * 3f, roll = t.hop * 4f, scale = 0.95f); part(HouseToys.CHEST_LID, 0f, 0.40f, -0.23f, pitch = -1.35f * t.open) }
            Piece.DRUM -> { one(HouseToys.DRUM); val b = if (t.since < 1.5f) abs(sin(t.since * 13f)) else 0f; val c = if (t.since < 1.5f) abs(cos(t.since * 13f)) else 0f; part(HouseToys.STICK, -0.36f, 0.50f, 0.10f, yaw = 0.25f, roll = 0.55f * b - 0.22f); part(HouseToys.STICK, 0.36f, 0.50f, 0.10f, yaw = PI.toFloat() - 0.25f, roll = 0.55f * c - 0.22f) }
            Piece.ROCKET -> { g.at(x, y + t.open * ROCKET_UP, z, 0.25f + t.open * 3f, k, squash = up); g.toy(s, HouseToys.ROCKET, pal) }
            Piece.GLOBE -> { part(HouseToys.SHELF, 0f, 0f, 0f); part(HouseToys.GLOBE_FOOT, 0f, 0.03f, 0.02f); part(HouseToys.GLOBE, 0f, 0.33f, 0.02f, yaw = time * 0.25f + t.spin, roll = 0f) }
            Piece.TUB -> one(HouseToys.TUB)
            Piece.SINK -> { one(HouseToys.SINK); part(HouseToys.MIRROR, 0f, 1.58f, -0.20f) }
            Piece.WASHER -> { val j = shake(t); g.at(x + j, y, z, scale = k, roll = j * 0.8f, squash = up); g.toy(s, HouseToys.WASHER, pal); if (!ghost) part(HouseToys.LAUNDRY, j, 0.36f, 0.20f, roll = -t.spin) }
            Piece.TOILET -> { one(HouseToys.TOILET); part(HouseToys.TOILET_LID, 0f, 0.45f, -0.08f, pitch = -1.45f * t.open) }
            Piece.BUBBLES -> { part(HouseToys.SHELF, 0f, 0f, 0f); part(HouseToys.BOTTLES, 0f, 0.03f, 0.01f, roll = 0.10f * sin(time * 30f) * bump(t.since, 0.7f)) }
            Piece.MAT -> one(HouseToys.MAT)
            else -> wings.piece(s, t, pal, ghost)
        }
    }
    /** Lueurs des lampes, étoiles projetées, lumière du réfrigérateur. */
    private fun lights(s: ToySink, seen: BooleanArray) {
        sprites.clear(g.vp)
        for (r in Room.entries) if (seen[r.ordinal]) { val t = lampOf(r) ?: continue; if (!t.on || t.p == Piece.LANTERNS) continue
            val y = lampY(t); val k = if (night) 1f else 0.5f; val e = if (t.p == Piece.STAR) 0.55f else 0.95f; sprites.add(ToySprites.GLOW, t.cx, y, t.p.z + 0.32f, e, e, 0xFFC46A, (if (t.p == Piece.STAR) 0.20f else 0.34f) * k); sprites.add(ToySprites.GLOW, t.cx, y, t.p.z + 0.34f, e * 0.45f, e * 0.45f, 0xFFE9B8, (if (t.p == Piece.STAR) 0.12f else 0.30f) * k)
            if (t.p == Piece.STAR) for (q in 0 until 12) { val a = q * 2.399f + time * 0.06f; val d = 0.45f + 0.115f * q; val sx = r.x + ((t.p.x + d * cos(a) * 1.5f)).coerceIn(-HW + 0.15f, HW - 0.15f); val sy = r.y + (1.55f + d * sin(a) * 0.62f).coerceIn(1.05f, HH - 0.15f); val z = 0.055f + 0.03f * (q % 3); sprites.add(ToySprites.SPARK, sx, sy, -HD + 0.12f, z * 2f, z * 2f, 0xFFE58A, (0.65f + 0.35f * sin(time * 2f + q)) * (0.55f + 0.45f * k)) }
        }
        thing(Piece.FRIDGE).let { if (it.open > 0.05f && seen[0]) sprites.add(ToySprites.GLOW, it.cx, it.cy + 0.85f, it.p.z + 0.30f, 0.62f, 0.95f, 0xDDF4FF, 0.40f * it.open) }
        thing(Piece.STOVE).let { if (it.hue >= 0 && it.since < 5f && seen[0]) sprites.add(ToySprites.GLOW, it.cx, it.cy + 0.28f, it.p.z + 0.36f, 0.42f, 0.32f, 0xFF9A3C, 0.40f) }
        thing(Piece.ROCKET).let { if (it.hue >= 0 && it.since < 2.9f && seen[2]) { val y = it.cy + it.open * ROCKET_UP; sprites.add(ToySprites.FLAME, it.cx, y - 0.02f, it.p.z + 0.03f, 0.10f, 0.19f, 0xFFFFFF, 1f, turn = PI.toFloat(), p = time) } }
        wings.glows(sprites, seen)
        s.program(ToySink.SPRITE); s.mat("uVP", g.vp); s.sprites(sprites.v, sprites.n)
    }
    private fun effects(s: ToySink, seen: BooleanArray) {
        sprites.clear(g.vp)
        for (q in bits) if (q.age < q.life) { val k = q.age / q.life; val e = q.size * (1f + q.grow * k); val a = q.force * min(1f, k * 7f) * min(1f, (1f - k) * (if (q.kind == ToySprites.BLUR) 9f else 2.2f)); sprites.add(q.kind, q.x, q.y, q.z, e, e, q.rgb, a, turn = if (q.kind == ToySprites.NOTE) 0.2f * sin(q.age * 5f) else 0f, p = q.x * 9f + time) }
        s.program(ToySink.SPRITE); s.mat("uVP", g.vp); s.sprites(sprites.v, sprites.n)
    }

    internal fun thing(p: Piece) = things[p.ordinal]
    internal fun bump(t: Float, n: Float) = if (t < n) sin(PI.toFloat() * t / n) else 0f
    /** L'aiguille des minutes à l'heure qu'il est vraiment, en radians depuis midi. */
    private var clockAt = -99f; private var clockV = 0f
    private fun clock(): Float { if (time - clockAt > 5f) { clockAt = time; val c = java.util.Calendar.getInstance(); clockV = (c.get(java.util.Calendar.HOUR) + c.get(java.util.Calendar.MINUTE) / 60f) * 2f * PI.toFloat() }; return clockV }
    /** Le milieu d'un meuble à l'écran (0 à 1). */
    @Synchronized fun middle(p: Piece): FloatArray { val t = thing(p); g.project(t.cx, t.cy + (p.low + p.high) / 2f, p.z + 0.15f, o); return floatArrayOf(o[0], o[1]) }

    companion object {
        const val SIZE = 0.37f; private const val ROCKET_UP = 1.15f; private const val CHIM_X = 3.42f
        /** De loin et debout : la part de l'écran que prend la maison, du drapeau au sous-sol. */
        private const val FILL = 0.78f
        /** Quand elle nage : ses pieds sous l'eau, sa tête au-dessus. */
        private const val SUNK = -0.44f
        /** Jusqu'où elle nage vers la droite : la bouée et le ballon flottent au-delà. */
        private const val SWIM = 12.46f
        val CARS = java.util.EnumSet.of(Piece.CITY, Piece.OFFROAD, Piece.RACER)
        private val TREES = floatArrayOf(-16.5f, -2.1f, 1.55f, -19.2f, -2.8f, 1.9f, 16.9f, -2.3f, 1.7f, 20.2f, -3.0f, 1.9f, -14.1f, -3.6f, 1.45f)
        /** Au clair de la lune, sur le piano. */
        private val NOTES = intArrayOf(60, 60, 60, 62, 64, 62, 60, 64, 62, 62, 60)
        private val CLOUD = floatArrayOf(0f, 0f, 0.62f, -0.70f, -0.12f, 0.46f, 0.72f, -0.10f, 0.50f, 0.15f, 0.22f, 0.48f)
        private val BUSHES = floatArrayOf(-17.4f, -1.0f, 1.0f, 14.9f, 0.5f, 0.75f, -21.5f, -0.4f, 1.2f, 17.6f, -0.2f, 1.15f)
        private val WIN_X = floatArrayOf(-0.62f, -0.72f, -1.02f, -1.02f)
        private val DEEP = FloatArray(Piece.entries.size) { when (Piece.entries[it]) { Piece.BED, Piece.TUB -> 0.44f; Piece.SOFA -> 0.38f; Piece.TABLE -> 0.50f; Piece.LAMP, Piece.STAR, Piece.ROCKET, Piece.DRUM -> 0.20f; Piece.FOOSBALL, Piece.HOCKEY -> 0.36f; Piece.PINBALL -> 0.46f; Piece.WICKER, Piece.BEANBAG, Piece.PODIUM -> 0.40f; Piece.SCOPE, Piece.PARASOL, Piece.PALM -> 0.22f; Piece.SAUCER -> 0.52f; Piece.DRAGON -> 0.48f; Piece.HELI -> 0.32f; else -> 0.28f } }
        private val FLOORS = listOf(Paper(0xFFF6E6, 5, 0.42f, 0xF7B8A0, 0.9f, 0), Paper(0xE0A868, 1, 0.20f, 0xB97F45, 0.55f, 0), Paper(0xE8BC86, 1, 0.20f, 0xC08A52, 0.50f, 0), Paper(0xEAF8FB, 4, 0.35f, 0x8FD0DC, 0.85f, 0),
            Paper(0x7B6FA8, 3, 0.30f, 0x9C90C8, 0.65f, 0), Paper(0x7B6FA8, 3, 0.30f, 0x9C90C8, 0.65f, 0), Paper(0xE9D3B4, 5, 0.34f, 0xD08E68, 0.85f, 0), Paper(0xC98F58, 1, 0.16f, 0xA06C3C, 0.5f, 0), Paper(0xC9C5CC, 4, 1.05f, 0xA5A0AC, 0.75f, 0), Paper(0xC9C5CC, 4, 1.05f, 0xA5A0AC, 0.75f, 0), Paper(0xC98F58, 1, 0.16f, 0xA06C3C, 0.5f, 0), Paper(0x7F9DA6, 4, 0.73f, 0x60808A, 0.45f, 0))
        private val FLOOR_PALS = Array(Room.entries.size) { palette(FLOORS[it].base to (if (it > 3) 0.22f else 0.55f)) }
        private val ROOF_PAL = palette(0xF0705E to 0.65f, 0xFFF1DA to 0.45f, 0xFFFFFF to 0.8f, 0xD69A5E to 0.5f, 0x4B4460 to 0.7f, 0xDCE1EC to 1f, 0xFFE9A8 to glow(0.75f))
        private val CHIMNEY_PAL = palette(0xE59A7A to 0.4f, 0xFFF1DA to 0.4f, 0xFFF6EA to 0.6f)
        private val SIDE_PAL = palette(0xFFF1DA to 0.45f, 0xFFFFFF to 0.6f)
        private val WIN_DAY = palette(0xFF9FB3 to 0.4f, 0xFFFFFF to 0.5f, 0xFFFFFF to 0.8f, 0xD69A5E to 0.6f, 0x4B4460 to 0.5f, 0xDCE1EC to 1f, 0x9ADBFF to glow(1f))
        private val WIN_NIGHT = palette(0xC58FD8 to 0.4f, 0xFFFFFF to 0.5f, 0xFFFFFF to 0.8f, 0xD69A5E to 0.6f, 0x4B4460 to 0.5f, 0xDCE1EC to 1f, 0x3C4BA0 to glow(1f))
        private val TREE_PAL = palette(0x6CC46A to 0.16f, 0xF2705E to 0.35f, 0xFFFFFF to 0.5f, 0xB07A4E to 0.35f)
        private val BUSH_PALS = arrayOf(palette(0x5DBB62 to 0.16f, 0xFFD24A to 0.3f, 0xFFFFFF to 0.3f), palette(0x79CC6E to 0.16f, 0xFF8FB0 to 0.3f, 0xFFFFFF to 0.3f))
        private val COIN_PAL = palette(0xFFC93A to 1.2f, 0xFFE68A to 1.2f)
        private val GHOST = palette(0xFFFFFF to glow(0.35f), 0xF1F0FF to glow(0.3f), 0xFFFFFF to glow(0.35f), 0xE9ECFF to glow(0.3f), 0xC9C6EE to glow(0.3f), 0xF0F2FF to glow(0.3f), 0xF4F2FF to glow(0.3f), 0xE4E4FB to glow(0.3f))
        private val WATER_PAL = palette(0x8FDCFF to 1.2f)
        private val TOAST_PAL = palette(0xC98544 to 0.35f, 0xF6D69A to 0.25f)
        private val FRUIT_PALS = arrayOf(palette(0xF2574E to 1f, 0x63B855 to 0.6f, 0xFFFFFF to 0.5f, 0x7A5236 to 0.3f), palette(0xFFA63A to 0.7f, 0x63B855 to 0.6f, 0xFFFFFF to 0.5f, 0x7A5236 to 0.3f), palette(0x9BD24F to 1f, 0x4FA648 to 0.6f, 0xFFFFFF to 0.5f, 0x7A5236 to 0.3f))
        private val FISH_PALS = arrayOf(palette(0xFF8A3A to 1f, 0xFFC46A to 0.8f, 0xFFFFFF to 0.8f, 0xFFFFFF to 0.5f, 0x2B2440 to 1f), palette(0xFFD23F to 1f, 0xFFF0A0 to 0.8f, 0xFFFFFF to 0.8f, 0xFFFFFF to 0.5f, 0x2B2440 to 1f), palette(0xF26AA0 to 1f, 0xFFB8D4 to 0.8f, 0xFFFFFF to 0.8f, 0xFFFFFF to 0.5f, 0x2B2440 to 1f))
    }
}
