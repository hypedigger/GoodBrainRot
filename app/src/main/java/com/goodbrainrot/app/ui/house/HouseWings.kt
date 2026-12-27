package com.goodbrainrot.app.ui.house

import com.goodbrainrot.app.ui.clay.Toy
import com.goodbrainrot.app.ui.clay.ToySink
import com.goodbrainrot.app.ui.clay.ToySprites
import com.goodbrainrot.app.ui.clay.glow
import com.goodbrainrot.app.ui.clay.palette
import com.goodbrainrot.app.ui.house.HouseToys.HD
import com.goodbrainrot.app.ui.house.HouseToys.HH
import com.goodbrainrot.app.ui.house.HouseToys.HW
import com.goodbrainrot.app.ui.house.HouseToys.STOREY
import com.goodbrainrot.app.ui.mascot.MascotDraw
import com.goodbrainrot.app.ui.mascot.MascotGeo.smooth
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Les ailes de la maison : ce qui entoure les pièces nouvelles (terre, toits, vitrages, bassin, cabane), leurs meubles et
 * ce qu'ils font. [HouseScene] garde la caméra, le doigt et la mascotte.
 */
internal class HouseWings(private val h: HouseScene) {
    private val g get() = h.g; private val time get() = h.time; private val night get() = h.night
    private fun every(rate: Float, dt: Float) = h.rnd.nextFloat() < dt * rate
    private fun ease(from: Float, to: Float, k: Float, dt: Float) = from + (to - from) * (1f - exp(-dt * k))

    // ------------------------------------------------------------------------------------------ les couleurs
    fun tint(t: HouseScene.Thing, hue: HouseToys.Hue): FloatArray? = when (t.p) {
        Piece.CABINET -> HouseWingToys.soft(hue, six = 0xFFD86A, sixGloss = glow(0.55f), seven = 0x3A4E9A, sevenGloss = glow(0.75f))
        Piece.PINBALL -> HouseWingToys.soft(hue, six = 0xFFD25A, sixGloss = glow(if (t.since < 2.6f) 0.9f else 0.35f), seven = 0xFF8C6E, sevenGloss = glow(0.35f))
        Piece.CLAW -> HouseWingToys.soft(hue, six = 0xFFD978, sixGloss = glow(0.45f), seven = 0xFF9FB2)
        Piece.JUKEBOX -> HouseWingToys.soft(hue, six = 0xFF9A62, sixGloss = glow(if (t.since < JUKE) 0.95f else 0.45f), seven = 0x7FE0D0, sevenGloss = glow(if (t.since < JUKE) 0.95f else 0.45f))
        Piece.NEON -> if (t.on) palette(mix(hue.main, 0xFFFFFF, 0.25f) to glow(1f), 0x2E2946 to 0.3f, 0xFFFFFF to 0.3f, 0x8A6A4A to 0.3f, 0x2E2946 to 0.3f, 0xCFD3DE to 0.6f, 0xFFE08A to glow(1f), 0x8CF0DC to glow(1f)) else HouseWingToys.soft(hue, six = 0xB9AE92, seven = 0x92B5AE, zero = mix(hue.main, 0x8A84A0, 0.55f))
        Piece.FOOSBALL -> HouseWingToys.soft(hue, six = 0xFF7A5C, seven = 0x6DBE77, sevenGloss = 0.2f)
        Piece.HOCKEY -> HouseWingToys.soft(hue, six = 0xF2705E, seven = 0x4C9BE0)
        Piece.TEATABLE -> HouseWingToys.soft(hue, six = 0xA8643A)
        Piece.PALM -> HouseWingToys.soft(hue, six = 0x57A864, three = 0xA9805A)
        Piece.HANGPOT -> HouseWingToys.soft(hue, six = 0x63B56C, seven = 0xFFF0C2)
        Piece.WICKER, Piece.HAMMOCK -> HouseWingToys.soft(hue, three = 0xCFA068)
        Piece.CITY, Piece.OFFROAD, Piece.RACER -> palette(hue.main to 0.55f, hue.light to 0.40f, 0xF6EFE4 to 0.35f, 0xD8463C to (if (t.trip >= 0f || t.since < 2f) glow(0.6f) else 0.4f), 0x3E3949 to 0.30f, 0xCFD3DE to 0.8f, 0xFFF0C0 to (if (t.trip >= 0f || t.since < 2f) glow(0.95f) else 0.5f), 0x7E9FB8 to 0.95f)
        Piece.PODIUM -> HouseWingToys.soft(hue, six = 0xFFE6A8, sixGloss = glow(if (t.since < 3f) 1f else 0.5f), zero = mix(hue.main, 0xFFFFFF, 0.12f))
        Piece.PEGBOARD -> HouseWingToys.soft(hue, six = 0x5E93C9)
        Piece.CUSHIONS -> HouseWingToys.soft(hue, six = 0xFFD98A, seven = 0xF59A86, zeroGloss = 0.18f)
        Piece.SCOPE -> HouseWingToys.soft(hue, six = 0xBFE6FF, sixGloss = 0.9f)
        Piece.LANTERNS -> HouseWingToys.soft(hue, six = mix(hue.light, 0xFFDFA0, 0.55f), sixGloss = if (t.on) glow(1f) else 0.3f)
        Piece.FLAG -> HouseWingToys.soft(hue, seven = 0xF2C04A)
        Piece.PANNIER -> HouseWingToys.soft(hue, six = 0xE8604E, seven = 0xF0B24A)
        Piece.BEANBAG -> HouseWingToys.soft(hue, zeroGloss = 0.16f)
        Piece.SLIDE, Piece.RING, Piece.BALLOON -> HouseWingToys.soft(hue, zeroGloss = 0.5f, one = mix(hue.main, 0xFFFFFF, 0.35f))
        // (la couleur choisie est celle du pelage ; le panier, lui, reste d'osier)
        Piece.CAT -> HouseWingToys.soft(HouseToys.HUES[0], zero = 0xF0A193, zeroGloss = 0.12f, one = 0xF7EDE0, three = 0xC79A66, six = 0xA9DDEE, sixGloss = 0.9f)
        Piece.DOG -> HouseWingToys.soft(HouseToys.HUES[1], zero = 0x6FB0A8, zeroGloss = 0.12f, one = 0xF7EDE0, three = 0xB98A58, six = 0xA9DDEE, sixGloss = 0.9f)
        Piece.HELI, Piece.HELIPAD, Piece.SAUCER, Piece.DRAGON -> h.pad.tint(t, hue)
        else -> if (t.p.ordinal >= Piece.BEANBAG.ordinal) HouseWingToys.soft(hue) else null
    }
    private fun mix(a: Int, b: Int, k: Float): Int { fun c(s: Int) = ((a shr s and 255) + ((b shr s and 255) - (a shr s and 255)) * k).toInt() shl s
        return c(16) or c(8) or c(0) }

    /** La lampe d'une pièce qui n'en a pas à gagner : place, portée, force ; null : rien d'allumé. */
    private val lamp = FloatArray(5)
    fun light(r: Room): FloatArray? { when (r) {
        Room.GAMES, Room.ARCADE -> lamp(r.x, r.y + 2.05f, 0.25f, 3.1f, if (night) 0.62f else 0.46f)
        Room.GARAGE, Room.STAND -> if (night) lamp(r.x - (if (r == Room.GARAGE) BULB else 0f), 1.95f, 0.35f, 3.1f, 0.75f) else return null
        Room.VERANDA -> if (night) lamp(r.x, 2.0f, 0.2f, 3.2f, 0.70f) else return null
        Room.POOL -> if (night) lamp(r.x + 1f, -0.7f, 0.2f, 2.8f, 0.45f) else return null
        Room.CABIN -> if (night) lamp(r.x, r.y + 1.2f, 0.4f, 2.2f, 0.40f) else return null
        Room.PAD -> if (night) lamp(r.x - 0.2f, r.y + 0.35f, 0.5f, 2.7f, if (h.pad.lamps) 0.60f else 0.28f) else return null
        else -> return null }; return lamp }
    private fun lamp(x: Float, y: Float, z: Float, reach: Float, force: Float) { lamp[0] = x; lamp[1] = y; lamp[2] = z; lamp[3] = reach; lamp[4] = force }

    // ------------------------------------------------------------------------------------------ ce qui se passe
    private var door = 0f; private var dropX = 0f; private var dropZ = 0f; private var dropAge = 9f; private var dropForce = 0f; private var sound = 0f
    private val road = FloatArray(3); private val spot = FloatArray(3)
    fun splash(x: Float, z: Float, force: Float) { dropX = x; dropZ = z; dropAge = 0f; dropForce = force
        repeat((26 * force).toInt()) { h.bit(ToySprites.BLUR, x + h.r1() * 0.25f, HouseRooms.WATER + 0.03f, z + h.r1() * 0.2f, h.r1() * 0.9f, 1.2f + 1.5f * h.rnd.nextFloat() * force, 0.3f * h.r1(), 0.9f, 0.022f + 0.022f * h.rnd.nextFloat(), if (it % 3 == 0) 0xFFFFFF else 0xBFEBFA, 0.85f, pull = 5.5f) } }
    fun drop(x: Float, z: Float) = h.bit(ToySprites.BLUR, x + h.r1() * 0.35f, HouseRooms.WATER + 0.02f, z + 0.25f, h.r1() * 0.3f, 0.55f + 0.4f * h.rnd.nextFloat(), 0.1f, 0.4f, 0.018f, 0xFFFFFF, 0.8f, pull = 4.5f)
    /** Le niveau de l'eau, là. */
    private fun wave(x: Float) = 0.016f * sin(x * 3.3f + time * 1.6f) + 0.011f * sin(x * 6.1f - time * 2.2f) + 0.05f * dropForce * exp(-dropAge * 1.5f) * sin((abs(x - dropX) - dropAge * 1.15f) * 11f)

    fun update(dt: Float) { dropAge += dt; h.thing(Piece.RING).let { val room = HouseRooms.BASIN_R - 0.52f - it.cx; it.dx = ease(it.dx, if (h.swims) (h.mx + 0.92f - it.cx).coerceIn(0f, room) else 0f, if (h.swims) 4f else 0.7f, dt) }
        door = ease(door, if (h.things.any { it.trip >= 0f || it.wants }) 1f else 0f, 3.2f, dt) }

    /** Quand la mascotte est assise dessus, un meuble qui bouge l'emporte. */
    fun carry(t: HouseScene.Thing): FloatArray? = when (t.p) {
        Piece.HAMMOCK -> { spot[0] = t.cx; spot[1] = t.cy + 1f - 0.53f * cos(t.open); spot[2] = t.p.z + 0.53f * sin(t.open); spot }
        Piece.RING -> { spot[0] = t.cx + t.dx + drift(); spot[1] = t.cy + t.p.seat + wave(t.cx); spot[2] = t.p.z; spot }
        Piece.HELI, Piece.SAUCER, Piece.DRAGON -> h.pad.carry(t.p)
        else -> null
    }
    private fun drift() = 0.07f * sin(time * 0.42f)

    fun play(t: HouseScene.Thing) { when (t.p) {
        Piece.CITY, Piece.OFFROAD, Piece.RACER -> { h.tint(t); if (t.trip < 0f && h.things.none { it.trip >= 0f || it.wants }) t.wants = true }
        Piece.NEON, Piece.LANTERNS -> { t.on = !t.on; h.tint(t); t.spinV += 1.6f }
        Piece.PINBALL, Piece.JUKEBOX, Piece.PODIUM -> { h.tint(t); if (t.p == Piece.PODIUM) { t.spinV += 5f; HouseKart.next() } }
        Piece.TEATABLE -> t.hopV = 2.0f
        Piece.HAMMOCK -> t.openV += 2.4f
        Piece.CHIME, Piece.HANGPOT -> t.openV += 3.2f
        Piece.PALM -> { t.sqV += 4f; h.hearts(t, 3, 1.1f) }
        Piece.PARASOL -> t.spinV += 5f
        Piece.BALLOON, Piece.TYRES -> t.hopV = 2.9f
        Piece.SCOPE -> t.spinV = 0f
        Piece.CAT, Piece.DOG -> h.pets.of(t.p)?.call()
        Piece.HELI, Piece.HELIPAD, Piece.SAUCER, Piece.DRAGON -> h.pad.play(t.p)
        else -> Unit
    } }

    fun live(t: HouseScene.Thing, dt: Float) { val s = t.since; val p = t.p
        when (p) {
            Piece.CITY, Piece.OFFROAD, Piece.RACER -> {
                if (t.wants && s > 0.55f) { if (h.clear(t)) { t.wants = false; t.trip = 0f; h.onEvent(HouseScene.What.CAR, 0) } else if (s > 7f) t.wants = false }
                if (t.trip >= 0f) { val far = HouseRoad.far(t.cx); val was = t.spin; t.trip += dt; val q = HouseRoad.trip(t.trip, far); if (q < 0f) { t.trip = -1f; t.spin = 0f; h.tint(t); h.onEvent(HouseScene.What.CAR, 1) } else { t.spin = q; if (q > was + 0.002f && every(14f, dt)) { HouseRoad.at(t.cx, q, road); h.bit(ToySprites.SMOKE, road[0] + 0.70f, 0.14f, road[1], 0.35f, 0.18f, 0f, 0.8f, 0.07f, 0xF2EEF2, 0.45f, grow = 1.3f) } } }
                else if (s in 2f..2.1f) h.tint(t)
            }
            Piece.HAMMOCK, Piece.CHIME, Piece.HANGPOT -> { val k = if (p == Piece.HAMMOCK) 9f else if (p == Piece.CHIME) 22f else 15f; t.openV += (-k * t.open - 0.55f * t.openV) * dt; t.open += t.openV * dt }
            Piece.PINBALL -> { if (s < 2.6f && every(9f, dt)) h.bit(ToySprites.SPARK, t.cx + h.r1() * 0.22f, t.cy + 0.85f, p.z + 0.35f * h.r1(), 0f, 0.35f, 0f, 0.5f, 0.11f, HouseToys.HUES[h.rnd.nextInt(5)].light); if (s in 2.6f..2.7f) h.tint(t) }
            Piece.JUKEBOX -> { t.open = ease(t.open, if (s < JUKE) 1f else 0f, 3f, dt); t.spin += t.open * 3.4f * dt; if (s < JUKE) { sound -= dt; if (sound <= 0f) { sound = 0.29f; val n = TUNE[(s / 0.29f).toInt() % TUNE.size]; if (n > 0) { h.onEvent(HouseScene.What.NOTE, n); h.mascot.dance((n - 60) / 12f, 0.8f); h.bit(ToySprites.NOTE, t.cx + h.r1() * 0.3f, t.cy + 1.1f, p.z + 0.35f, h.r1() * 0.25f, 0.7f, 0.1f, 1.5f, 0.10f, HouseToys.HUES[n % 5].main) } } } else { sound = 0f; if (s < JUKE + 0.1f) h.tint(t) } }
            Piece.TEATABLE -> if (s < 3.5f && every(9f, dt)) h.bit(ToySprites.SMOKE, t.cx + 0.10f + h.r1() * 0.02f, t.cy + 0.68f, p.z + 0.1f, 0.05f, 0.36f, 0f, 1.2f, 0.05f, 0xFFFFFF, 0.5f, grow = 1.4f)
            Piece.HOCKEY, Piece.FOOSBALL -> t.open = ease(t.open, if (s < 3.4f) 1f else 0f, 4f, dt)
            Piece.SCOPE -> { t.open = ease(t.open, if (s < 3.6f) 1f else 0f, 2.6f, dt); if (s < 3.4f && every(4.5f, dt)) h.bit(ToySprites.SPARK, t.cx + 0.4f + 2.6f * h.rnd.nextFloat(), t.cy + 2.0f + 1.2f * h.rnd.nextFloat(), -1.6f, -2.0f, -0.75f, 0f, 0.9f, 0.20f, 0xFFF3C0) }
            Piece.PANNIER -> t.open = if (s < 4.4f) smooth(s / 1.5f) * smooth((4.4f - s) / 1.5f) else 0f
            Piece.PODIUM -> { if (s in 3f..3.1f) h.tint(t) }
            Piece.RING, Piece.BALLOON -> if (p == Piece.BALLOON && t.hop <= 0f && t.hopV > 0.5f) splash(t.cx, p.z, 0.25f)
            else -> Unit
        }
    }

    // ------------------------------------------------------------------------------------------ autour des pièces
    private val inner = floatArrayOf(HouseRooms.BASIN_L, HouseRooms.BASIN_R)
    /** Dehors : la terre en coupe, la pelouse, le chemin, les toits du garage. */
    /** Le gros œuvre d'abord : les maillages se font dans l'ordre où on les demande, et une maison sans toit se remarque plus qu'une chaise en retard. */
    private var asked = false
    private fun shellFirst(s: ToySink) {
        if (asked) return; asked = true
        HouseWingToys.run { for (t in arrayOf(EARTH, HouseToys.FLOOR, HouseToys.WALL, HouseToys.ROOF, HouseToys.TILES, HouseToys.ATTIC, HouseToys.SIDE, HouseToys.ARCH, DENROOF, DENBACK, DENSIDE, PERCH, GROOF, DOORWALL, VBACK, VROOF, VSIDE, LAWN, DECK, RIM, BASINBACK, BASINFLOOR, BASINSIDE, STAIR, LADDER, HousePadToys.DECK)) s.has(t) }
    }
    fun outside(s: ToySink) {
        shellFirst(s)
        s.vec("uPat", 8f, 1f, 1f, 0f); rgb(s, "uPatC", 0xB89A86, 0.55f); g.at(0f, 0f, 0f); g.toy(s, HouseWingToys.EARTH, EARTH); s.vec("uPat", 0f)
        for (k in 0..8) { g.at(-14.16f - 2.2f * k, 0.09f, 0f); g.toy(s, HouseWingToys.LAWN, LAWN); if (k < 9) { g.at(15.22f + 2.2f * k, 0.09f, 0f, PI.toFloat()); g.at(15.22f + 2.2f * k, 0.09f, 0f); g.toy(s, HouseWingToys.LAWN, LAWN) } }
        for (k in 0..3) { g.at(-14.62f - 3.2f * k, 0.09f, HouseRoad.OUT); g.toy(s, HouseWingToys.DRIVE, STONE) }
        for (k in 0..4) { g.at(5.6f + 2.12f * k, -0.12f, -2.05f - 0.12f * (k % 2), scale = 1.0f + 0.10f * (k % 2)); g.toy(s, HouseWingToys.HEDGE, HEDGE) }
        climbs(s)
        // le garage : son plafond et son toit
        for (r in arrayOf(Room.GARAGE, Room.STAND)) { g.at(r.x, STOREY, 0f); g.toy(s, HouseToys.FLOOR, CREAM); g.toy(s, HouseWingToys.GROOF, ROOF) }
    }
    /** La trappe de l'escalier, qui se lève quand un animal passe ; sa charnière est à gauche, contre le mur. */
    fun hatch(s: ToySink) { val a = 1.50f * smooth(h.pets.open); if (a > 0.01f) { g.at(HOLE_X, 0.003f, 0f); g.toy(s, HousePetToys.PIT, WOOD) }; g.at(HOLE_X - 0.38f + 0.38f * cos(a), 0.38f * sin(a), 0f, roll = a); g.toy(s, HouseWingToys.HATCH, WOOD) }
    /** Le poteau à griffer, du rez-de-chaussée au bord du toit, et le palier sous l'échelle. */
    private fun climbs(s: ToySink) {
        for (k in 0..1) { g.at(0f, k * STOREY + 0.05f, HD + 0.055f, squash = 0.985f); val m = g.m; m[0] = 1f; m[10] = 1f; g.toy(s, HousePetToys.SISAL, SISAL); g.at(0f, k * STOREY + 0.05f, HD + 0.055f); g.toy(s, HousePetToys.CAP, WOOD) }
        g.at(0f, 2 * STOREY - 0.02f, HD + 0.055f); g.toy(s, HousePetToys.CAP, WOOD); g.at(-0.87f, HouseTrail.PLANK, HouseTrail.PLANK_Z - 0.03f); g.toy(s, HousePetToys.PLANK, WOOD)
    }

    /** Les murs, le sol et le plafond d'une pièce nouvelle ; la lumière et le papier peint sont déjà réglés. */
    fun shell(s: ToySink, r: Room) { when (r) {
        Room.GAMES -> { g.at(0f, r.y, 0f); g.toy(s, HouseWingToys.BEAM, WOOD); g.at(HOLE_X, r.y, 0f); g.toy(s, HouseWingToys.STAIR, WOOD); g.toy(s, HouseWingToys.HOLE, WOOD); g.at(r.x + 0.4f, r.y, 0.1f); g.toy(s, HouseWingToys.STRIP, STRIP) }
        Room.ARCADE -> { g.at(r.x, r.y, 0.1f); g.toy(s, HouseWingToys.STRIP, STRIP) }
        Room.GARAGE -> { g.at((Room.GARAGE.x + Room.STAND.x) / 2f, 0f, 0f); g.toy(s, HouseWingToys.BEAM, WOOD); h.pad.ladder(s); g.at(r.x - BULB, HH, 0.25f); g.toy(s, HouseWingToys.LAMPION, if (night) LAMP_ON else LAMP_OFF) }
        Room.STAND -> { g.at(HouseRooms.DOOR_X, 0f, 0f); g.toy(s, HouseWingToys.DOORWALL, CREAM); g.at(HouseRooms.DOOR_X + 0.13f, 1.60f, 0.02f, roll = door * 3f, scale = 1f + 0.12f * door); g.toy(s, HouseWingToys.DRUMBOX, STEEL)
            for (k in 0..10) { val y = 0.07f + 0.138f * k + 1.5f * door; if (y < 1.56f) { g.at(HouseRooms.DOOR_X, y, 0.02f); g.toy(s, HouseWingToys.SLAT, SHUTTER) } }; g.at(r.x, HH, 0.25f); g.toy(s, HouseWingToys.LAMPION, if (night) LAMP_ON else LAMP_OFF) }
        Room.VERANDA -> { g.at(r.x, 0f, -HD); g.toy(s, HouseWingToys.VBACK, FRAME); g.at(r.x, 0f, 0f); g.toy(s, HouseWingToys.VROOF, FRAME); g.at(r.x + HW + 0.08f, 0f, 0f); g.toy(s, HouseWingToys.VSIDE, FRAME); g.at(r.x, 0f, 0f); g.toy(s, HouseWingToys.BULBS, if (night) LAMP_ON else LAMP_OFF) }
        Room.POOL -> {
            g.at(8.62f + HouseRooms.DECK_W + 0.04f, 0f, 0f); s.vec("uPat", 1f, 0.16f, 0f, 0f); rgb(s, "uPatC", 0x9C6B40, 0.5f); g.toy(s, HouseWingToys.DECK, WOODEN); val m = (inner[0] + inner[1]) / 2f; val mid = HouseRooms.BASIN_Y / 2f
            s.vec("uPat", 4f, 0.26f, 1f, 0f); rgb(s, "uPatC", 0xD9F3F5, 0.65f); g.at(m, mid, -HD + 0.04f); g.toy(s, HouseWingToys.BASINBACK, TILES)
            s.vec("uPat", 4f, 0.26f, 0f, 0f); rgb(s, "uPatC", 0xD9F3F5, 0.65f); g.at(m, HouseRooms.BASIN_Y - 0.07f, 0f); g.toy(s, HouseWingToys.BASINFLOOR, TILES)
            s.vec("uPat", 4f, 0.26f, 2f, 0f); rgb(s, "uPatC", 0xD9F3F5, 0.65f); for (e in inner) { g.at(e, mid, 0f); g.toy(s, HouseWingToys.BASINSIDE, TILES) }; s.vec("uPat", 0f)
            g.at(m, 0f, 0f); g.toy(s, HouseWingToys.RIM, STONE_PALE)
            sheet(s, m, mid, -HD + 0.105f, (inner[1] - inner[0]) / 2f, 0f, 0f, 0f, -HouseRooms.BASIN_Y / 2f, 0f, 2f, if (night) 0.34f else 0.42f, 0xEFFFF6, 0xEFFFF6, HouseRooms.WATER, -HD + 0.105f)
            sheet(s, m, HouseRooms.BASIN_Y + 0.012f, 0f, (inner[1] - inner[0]) / 2f, 0f, 0f, 0f, 0f, HD, 2f, if (night) 0.34f else 0.46f, 0xEFFFF6, 0xEFFFF6, HouseRooms.WATER, 9f)
            s.program(ToySink.TOY); s.mat("uVP", g.vp)
        }
        Room.CABIN -> {
            g.at(0f, r.y, 0f); g.toy(s, HouseWingToys.PERCH, WOOD); s.vec("uPat", 1f, 0.20f, 1f, 1.7f); rgb(s, "uPatC", 0xA87650, 0.42f); g.at(0f, r.y, -HouseWingToys.CD + 0.02f); g.toy(s, HouseWingToys.DENBACK, WOODEN); s.vec("uPat", 0f)
            for (e in intArrayOf(-1, 1)) { g.at(e * HouseWingToys.CW, r.y, 0f); g.toy(s, HouseWingToys.DENSIDE, WOODEN) }; g.at(0f, r.y, 0f); g.toy(s, HouseWingToys.DENROOF, DEN)
            g.at(LADDER_X, 2 * STOREY + 0.02f, HD + 0.10f); g.toy(s, HouseWingToys.LADDER, WOOD)
        }
        Room.PAD -> h.pad.shell(s)
        else -> Unit
    } }

    // ------------------------------------------------------------------------------------------ l'eau et les vitres
    private val plane = FloatArray(16)
    /** Un rectangle : son milieu, ses deux demi-côtés, puis ce que [com.goodbrainrot.app.ui.clay.ToyShaders.PANE_FRAG] en fait. */
    private fun sheet(s: ToySink, x: Float, y: Float, z: Float, ux: Float, uy: Float, uz: Float, wx: Float, wy: Float, wz: Float, kind: Float, force: Float, rgb: Int, deep: Int, level: Float, extra: Float) {
        s.program(ToySink.PANE); s.mat("uVP", g.vp); val m = plane; java.util.Arrays.fill(m, 0f); m[0] = ux; m[1] = uy; m[2] = uz; m[8] = wx; m[9] = wy; m[10] = wz; m[12] = x; m[13] = y; m[14] = z; m[15] = 1f; s.mat("uM", m)
        s.vec("uEye", g.eye[0], g.eye[1], g.eye[2]); s.vec("uPane", kind, time, force, level); rgb(s, "uShade", rgb, if (night) 0.45f else 1f); rgb(s, "uDeep", deep, extra); s.vec("uDrop", dropX, dropZ, dropAge, if (dropAge < 4f) dropForce else 0f); s.draw(MascotDraw.QUAD)
    }
    fun panes(s: ToySink, seen: BooleanArray) {
        val sky = if (night) 0x9AA6E8 else 0xFFFFFF
        if (seen[Room.VERANDA.ordinal]) { val r = Room.VERANDA; val v = HouseWingToys.VTOP
            sheet(s, r.x, (0.44f + v) / 2f, -HD, HW, 0f, 0f, 0f, (v - 0.44f) / 2f, 0f, 3f, if (night) 0.16f else 0.30f, sky, sky, 0f, 0f)
            sheet(s, r.x, (HH + v) / 2f + 0.04f, 0f, HW, 0f, 0f, 0f, (v - HH) / 2f, -HD, 3f, if (night) 0.20f else 0.42f, sky, sky, 0f, 0f) }
        if (seen[Room.ARCADE.ordinal]) h.thing(Piece.CLAW).let { if (it.hue >= 0) sheet(s, it.cx, it.cy + 1.15f * it.pop, it.p.z + 0.325f, 0.37f * it.pop, 0f, 0f, 0f, 0.40f * it.pop, 0f, 3f, 0.24f, 0xFFFFFF, 0xFFFFFF, 0f, 0f) }
        if (seen[Room.POOL.ordinal]) { val m = (inner[0] + inner[1]) / 2f; val w = (inner[1] - inner[0]) / 2f - 0.03f; val b = HouseRooms.BASIN_Y; val l = HouseRooms.WATER
            if (night) sheet(s, m + 0.3f, b + 0.45f, 0f, 1.5f, 0f, 0f, 0f, 0.75f, 0f, 4f, 0.30f, 0x8FF2E6, 0x8FF2E6, 0f, 0f)
            sheet(s, m, l, 0f, w, 0f, 0f, 0f, 0f, HD, 0f, if (night) 0.62f else 0.66f, if (night) 0x6FB4E0 else 0xBDEBF6, if (night) 0x2C6FA8 else 0x4FBFD8, l, b)
            sheet(s, m, (b + l + 0.14f) / 2f, HD, w, 0f, 0f, 0f, (l + 0.14f - b) / 2f, 0f, 1f, if (night) 0.40f else 0.34f, if (night) 0x4FA6D8 else 0x7FD8EA, if (night) 0x1F4F8C else 0x3AA6CC, l, b) }
    }

    // ------------------------------------------------------------------------------------------ les meubles
    private val wheels = mapOf(Piece.CITY to floatArrayOf(0.395f, 0.395f, 0.150f), Piece.OFFROAD to floatArrayOf(0.385f, 0.385f, 0.200f), Piece.RACER to floatArrayOf(0.415f, 0.400f, 0.158f))
    fun piece(s: ToySink, t: HouseScene.Thing, pal: FloatArray, ghost: Boolean) {
        val k = t.pop; val x = t.cx; val y = t.cy; val z = t.p.z; val up = 1f + t.sq * 0.8f; val st = t.since
        fun one(a: Toy) { h.place(t); g.toy(s, a, pal) }
        fun part(a: Toy, dx: Float, dy: Float, dz: Float, yaw: Float = 0f, scale: Float = 1f, roll: Float = 0f, pitch: Float = 0f, p: FloatArray = pal) { g.at(x + dx * k, y + dy * k * up, z + dz * k, yaw, scale * k, roll, pitch); g.toy(s, a, if (ghost) pal else p) }
        val float = if (t.p.room == Room.POOL && t.p.y < 0f) wave(x) else 0f
        when (t.p) {
            Piece.BEANBAG -> one(HouseWingToys.BEANBAG)
            Piece.FOOSBALL -> { one(HouseWingToys.FOOSBALL); for (q in 0..3) { val a = 0.28f * sin(time * 0.9f + q) * 0.2f + t.open * 1.5f * sin(st * (7f + q) + q * 1.7f); part(HouseWingToys.FOOSROD, -0.375f + 0.25f * q, 0.72f, 0.05f * t.open * sin(st * 5f + q * 2f), roll = a, p = if (q % 2 == 0) TEAM_A else TEAM_B) }
                val bx = 0.40f * sin(st * 4.1f) * t.open; val bz = 0.20f * sin(st * 6.7f + 1f) * t.open; part(HouseWingToys.PUCK, bx, 0.615f, bz, scale = 0.55f, p = BONE) }
            Piece.HOCKEY -> { one(HouseWingToys.HOCKEY); val px = 0.34f * saw(st * 1.45f) * t.open; val pz = 0.21f * saw(st * 1.05f + 0.3f) * t.open; part(HouseWingToys.PUCK, px, 0.607f, pz, p = DARK)
                part(HouseWingToys.MALLET, min(-0.16f, -0.36f + 0.16f * max(0f, -px / 0.34f)), 0.606f, pz * 0.9f, p = RED); part(HouseWingToys.MALLET, max(0.16f, 0.36f - 0.16f * max(0f, px / 0.34f)), 0.606f, pz * 0.9f, p = BLUE) }
            Piece.NEON -> { g.at(x, y, z, scale = k, roll = 0.02f * t.sq); g.toy(s, HouseWingToys.NEON, pal) }
            Piece.CABINET -> { val j = if (st < 0.8f) 0.02f * sin(st * 40f) * (0.8f - st) else 0f; g.at(x, y, z, scale = k, roll = j, squash = up); g.toy(s, HouseWingToys.CABINET, pal) }
            Piece.PINBALL -> one(HouseWingToys.PINBALL)
            Piece.CLAW -> { one(HouseWingToys.CLAW); val run = st < 4.4f; val down = if (run) smooth((st - 0.2f) / 0.9f) * smooth((2.3f - st) / 0.9f) else 0f; val go = if (run) smooth((st - 2.2f) / 0.8f) * smooth((4.4f - st) / 0.7f) else 0f; val px = -0.12f + 0.30f * go + (if (run) 0f else 0.10f * sin(time * 0.6f)); val py = 1.40f - 0.34f * down
                part(HouseWingToys.CABLE, px, 1.39f, 0.02f); part(HouseWingToys.PINCE, px, py, 0.02f, roll = 0.05f * sin(time * 2.1f) * (if (run) 1f else 0.4f)); if (!ghost && st > 1.15f && st < 3.25f) part(HouseWingToys.PLUSH, px, py - 0.17f, 0.02f, scale = 1.05f, p = PLUSH)
                if (!ghost && st in 3.25f..3.55f) { val f = (st - 3.25f) / 0.3f; part(HouseWingToys.PLUSH, px, py - 0.17f - 0.35f * f * f, 0.02f, scale = 1.05f, p = PLUSH) } else if (!ghost && st in 3.55f..9f) { val f = min(1f, (st - 3.55f) / 0.35f); val out = smooth((9f - st) / 0.4f); part(HouseWingToys.PLUSH, 0.19f, 0.30f + 0.09f * sin(f * PI.toFloat()), 0.30f + 0.12f * f, scale = 1.25f * max(0.02f, out), p = PLUSH) } }
            Piece.JUKEBOX -> { val b = if (t.open > 0.05f) 1f + 0.018f * t.open * sin(st * 10.8f) else 1f; g.at(x, y, z, scale = k, squash = up * b); g.toy(s, HouseWingToys.JUKEBOX, pal); part(HouseWingToys.RECORD, 0f, 0.90f * b, 0.285f, roll = -t.spin) }
            Piece.WICKER -> one(HouseWingToys.WICKER)
            Piece.TEATABLE -> { one(HouseWingToys.TEATABLE); part(HouseWingToys.TEAPOT, -0.06f, 0.482f, -0.02f, roll = 0.05f * h.bump(st, 1.2f) * sin(st * 22f)); part(HouseWingToys.TEALID, -0.06f, 0.652f + t.hop, -0.02f, roll = 0.4f * sin(time * 19f) * min(1f, t.hop * 8f)) }
            Piece.HAMMOCK -> { one(HouseWingToys.HAMMOCK); part(HouseWingToys.CLOTH, 0f, 1.0f, 0f, pitch = -t.open - 0.03f * sin(time * 0.9f)) }
            Piece.PALM -> { g.at(x, y, z, scale = k * 0.98f, roll = 0.018f * sin(time * 0.8f) + t.sq * 0.4f, squash = up); g.toy(s, HouseWingToys.PALM, pal) }
            Piece.HANGPOT -> { g.at(x, y, z, scale = k, roll = t.open * 0.5f + 0.02f * sin(time * 0.9f)); g.toy(s, HouseWingToys.HANGPOT, pal) }
            Piece.CHIME -> { g.at(x, y, z, scale = k, roll = t.open * 0.35f + 0.02f * sin(time * 1.3f), pitch = t.open * 0.2f); g.toy(s, HouseWingToys.CHIME, pal) }
            Piece.RING -> { g.at(x + t.dx + drift() * (if (ghost) 0f else 1f), y + float + 0.02f, z, yaw = 0.3f * sin(time * 0.3f), scale = k, roll = 0.05f * sin(time * 1.2f), squash = up); g.toy(s, HouseWingToys.RING, pal) }
            Piece.SUNBED -> one(HouseWingToys.SUNBED)
            Piece.PARASOL -> { one(HouseWingToys.PARASOL); g.at(x, y, z, yaw = t.spin, scale = k, squash = 1f + t.sq * 0.3f); g.toy(s, HouseWingToys.CANOPY, pal) }
            Piece.SLIDE -> one(HouseWingToys.SLIDE)
            Piece.BALLOON -> { g.at(x + 0.06f * sin(time * 0.5f), y + float + 0.07f + t.hop, z, yaw = time * 0.2f + t.hop * 4f, scale = k, roll = 0.35f + 0.1f * sin(time) + t.hop * 3f); g.toy(s, HouseWingToys.BALLOON, pal) }
            Piece.CITY, Piece.OFFROAD, Piece.RACER -> car(s, t, pal)
            Piece.PODIUM -> { h.place(t); g.toy(s, HouseWingToys.PODIUM, pal); if (!ghost) HouseKart.draw(s, g, x, y + 0.115f * k, z, 0.55f + time * 0.22f + t.spin, KART * k * (0.6f + 0.4f * smooth(min(1f, st * 2.2f))), t.pop) }
            Piece.PEGBOARD -> { g.at(x, y, z, scale = k, roll = 0.03f * sin(st * 26f) * h.bump(st, 0.9f)); g.toy(s, HouseWingToys.PEGBOARD, pal) }
            Piece.TYRES -> { one(HouseWingToys.RACK); for (q in 0..1) { val u = max(0f, t.hop - 0.10f * q); part(HouseWingToys.TYRE, -0.38f + 0.46f * q, 0.235f + u, 0.02f, roll = u * (if (q == 0) 3f else -3f)) } }
            Piece.CUSHIONS -> one(HouseWingToys.CUSHIONS)
            Piece.SCOPE -> { one(HouseWingToys.TRIPOD); part(HouseWingToys.SCOPE, 0f, 0.665f, 0f, yaw = 0.12f * sin(time * 0.5f) + t.open * 0.55f * sin(st * 1.5f), roll = t.open * 0.16f * sin(st * 2.1f)) }
            Piece.LANTERNS -> { one(HouseWingToys.STRING); for (q in 0..4) { val lx = -1.12f + 0.56f * q; part(HouseWingToys.LANTERN, lx, HouseWingToys.garland(lx), 0f, roll = 0.07f * sin(time * 1.1f + q) + 0.4f * h.bump(st, 1.4f) * sin(st * 9f + q)) } }
            Piece.FLAG -> { one(HouseWingToys.FLAGPOLE); part(HouseWingToys.FLAG, 0.02f, 0.80f, 0f, yaw = 0.30f * sin(time * 1.4f) + 0.5f * h.bump(st, 1.8f) * sin(st * 11f), roll = 0.04f * sin(time * 2.3f)) }
            Piece.PANNIER -> { one(HouseWingToys.HOIST); val l = 0.62f + 0.95f * t.open; g.at(x, y - 0.09f, z, scale = k, squash = l); val m = g.m; m[0] = k; m[10] = k; m[5] = l * k; g.toy(s, HouseWingToys.ROPE, pal); part(HouseWingToys.PANNIER, 0f, -0.09f - l - 0.32f, 0f, yaw = 0.3f * sin(time * 0.7f), roll = 0.04f * sin(time * 1.6f)) }
            Piece.CAT, Piece.DOG -> { val e = if (t.p == Piece.CAT) 0.86f else 1f; part(HousePetToys.BASKET, HousePet.HOME_X, 0f, 0f, scale = e * (1f + 0.3f * t.sq)); part(HousePetToys.BOWL, HousePet.BOWL_X, 0f, HousePet.BOWL_Z, scale = if (t.p == Piece.CAT) 0.92f else 1.08f) }
            Piece.HELI, Piece.HELIPAD, Piece.SAUCER, Piece.DRAGON -> h.pad.piece(s, t, pal, ghost)
            else -> Unit
        }
    }
    private fun saw(x: Float): Float { val f = ((x % 2f) + 2f) % 2f; return if (f < 1f) 2f * f - 1f else 3f - 2f * f }
    private fun car(s: ToySink, t: HouseScene.Thing, pal: FloatArray) {
        val body = when (t.p) { Piece.CITY -> HouseWingToys.CITY; Piece.OFFROAD -> HouseWingToys.OFFROAD; else -> HouseWingToys.RACER }; val w = wheels.getValue(t.p); val k = t.pop; val go = if (t.trip >= 0f) t.spin else 0f
        HouseRoad.at(t.cx, go, road); val x = road[0]; val z = road[1]; val yaw = road[2]; val c = cos(yaw); val n = sin(yaw)
        val shiver = if (t.wants || t.trip in 0f..0.4f) 0.006f * sin(time * 52f) else 0f
        if (t.trip >= 0f) { s.program(ToySink.DECAL); s.mat("uVP", g.vp); g.decal(s, x, (if (x < HouseRooms.DOOR_X) 0.055f else 0.006f), z, 0.62f, 0.28f, 0.12f, 0.1f, 0x3A2440, 0.40f, yaw = yaw); s.program(ToySink.TOY); s.mat("uVP", g.vp) }
        val lift = if (x < HouseRooms.DOOR_X - 0.4f) 0.045f else 0f
        g.at(x, t.cy + shiver + lift, z, yaw, k, squash = 1f + t.sq * 0.5f); g.toy(s, body, pal)
        for (q in 0..3) { val lx = if (q < 2) -w[0] else w[1]; val lz = if (q % 2 == 0) 0.265f else -0.265f; g.at(x + (lx * c + lz * n) * k, t.cy + w[2] * k + lift, z + (lz * c - lx * n) * k, yaw + (if (q < 2) 0.35f * sin(min(1f, go / 2.1f) * 2f * PI.toFloat()) else 0f), w[2] * k, roll = go / w[2]); g.toy(s, HouseWingToys.WHEEL, if (pal[3] > 3.9f) pal else TYRES) }
    }

    /** Écrans, lampions, phares, néons : ce qui luit. */
    fun glows(p: ToySprites, seen: BooleanArray) { val n = if (night) 1f else 0.6f
        if (seen[Room.ARCADE.ordinal]) {
            h.thing(Piece.CABINET).let { if (it.hue >= 0 && it.pop > 0.9f) { val x = it.cx; val y = it.cy + 1.13f; val z = it.p.z + 0.21f
                for (q in 0..5) { val f = (time * (0.22f + 0.05f * (q % 3)) + q * 0.37f) % 1f; p.add(ToySprites.BLUR, x - 0.17f + 0.068f * q, y + 0.16f - 0.30f * f, z - 0.05f * f * -1f, 0.017f, 0.017f, HouseToys.HUES[q % 5].light, 0.95f) }
                val c = 0.13f * sin(time * 1.3f); for (q in 0..2) p.add(ToySprites.BLUR, x + c + (q - 1) * 0.026f, y - 0.155f, z + 0.045f, 0.016f, 0.013f, 0xFFF6D8, 1f); p.add(ToySprites.GLOW, x, y, z + 0.08f, 0.50f, 0.42f, 0x7F9BFF, 0.22f); p.add(ToySprites.GLOW, x, it.cy + 1.48f, z + 0.12f, 0.50f, 0.24f, 0xFFD27A, 0.22f) } }
            h.thing(Piece.JUKEBOX).let { if (it.hue >= 0) p.add(ToySprites.GLOW, it.cx, it.cy + 0.85f, it.p.z + 0.34f, 0.75f, 0.80f, 0xFFB27A, 0.14f + 0.18f * it.open * (0.7f + 0.3f * sin(time * 10f))) }
            h.thing(Piece.PINBALL).let { if (it.hue >= 0) p.add(ToySprites.GLOW, it.cx, it.cy + 1.17f, it.p.z - 0.25f, 0.45f, 0.40f, 0xFFC08A, if (it.since < 2.6f) 0.35f else 0.14f) } }
        if (seen[Room.GAMES.ordinal]) h.thing(Piece.NEON).let { if (it.hue >= 0 && it.on) { val c = HouseToys.HUES[it.hue].main; val f = if (it.since < 0.5f && sin(it.since * 60f) < 0f) 0.3f else 1f; p.add(ToySprites.GLOW, it.cx, it.cy, it.p.z + 0.10f, 0.95f, 0.62f, c, 0.42f * f); p.add(ToySprites.GLOW, it.cx, it.cy, it.p.z + 0.12f, 1.5f, 1.0f, c, 0.14f * f) } }
        for (r in arrayOf(Room.GAMES, Room.ARCADE)) if (seen[r.ordinal]) p.add(ToySprites.GLOW, r.x + (if (r == Room.GAMES) 0.4f else 0f), r.y + HH - 0.12f, 0.2f, 1.1f, 0.32f, 0xFFE2B8, 0.30f)
        if (night) { for (r in arrayOf(Room.GARAGE, Room.STAND)) if (seen[r.ordinal]) p.add(ToySprites.GLOW, r.x - (if (r == Room.GARAGE) BULB else 0f), HH - 0.30f, 0.38f, 0.85f, 0.65f, 0xFFD08A, 0.42f)
            if (seen[Room.VERANDA.ordinal]) for (q in 0..8) { val x = Room.VERANDA.x - 2.0f + 0.5f * q; p.add(ToySprites.GLOW, x, HH - 0.122f, HD + 0.08f, 0.17f, 0.17f, 0xFFD890, 0.75f); Unit } }
        if (seen[Room.CABIN.ordinal]) { h.thing(Piece.LANTERNS).let { if (it.hue >= 0 && it.on) for (q in 0..4) { val x = -1.12f + 0.56f * q; p.add(ToySprites.GLOW, it.cx + x, it.cy + HouseWingToys.garland(x) - 0.14f, it.p.z + 0.1f, 0.34f, 0.34f, 0xFFCB7A, 0.55f * n) } } }
        for (q in HouseScene.CARS) h.thing(q).let { if (it.hue >= 0 && (it.trip >= 0f || it.since < 2f)) { HouseRoad.at(it.cx, if (it.trip >= 0f) it.spin else 0f, road); val c = cos(road[2]); val f = sin(road[2]); p.add(ToySprites.GLOW, road[0] - 0.80f * c + 0.2f * f, it.cy + 0.31f, road[1] + 0.80f * f + 0.25f, 0.42f, 0.24f, 0xFFE9A8, 0.55f * n) } }
        h.thing(Piece.PODIUM).let { if (seen[Room.STAND.ordinal]) p.add(ToySprites.GLOW, it.cx, it.cy + 0.35f, it.p.z + 0.2f, 1.0f, 0.65f, 0xFFE2A0, if (it.since < 3f) 0.30f else 0.10f) }
        h.pad.glows(p, seen[Room.PAD.ordinal])
    }
    private fun rgb(s: ToySink, n: String, c: Int, w: Float) = s.vec(n, (c shr 16 and 255) / 255f, (c shr 8 and 255) / 255f, (c and 255) / 255f, w)

    internal companion object {
        /** La lampe du garage laisse la place à l'échelle. */
        private const val BULB = 1.05f
        const val HOLE_X = -3.77f; const val LADDER_X = -1.12f; const val JUKE = 5.6f; const val KART = 0.47f
        /** « Ah ! vous dirai-je, maman », pour le juke-box ; 0 : un silence. */
        val TUNE = intArrayOf(60, 60, 67, 67, 69, 69, 67, 0, 65, 65, 64, 64, 62, 62, 60, 0)
        val EARTH = palette(0x9C6F4E to 0.05f)
        val SISAL = palette(0xFFFFFF to 0.1f, 0xFFFFFF to 0.1f, 0xFFFFFF to 0.1f, 0xDABF96 to 0.10f)
        val LAWN = palette(0x79C267 to 0.14f, 0xF7E9A0 to 0.2f)
        val HEDGE = palette(0x5FAE60 to 0.16f, 0xF4A6B4 to 0.25f)
        val STONE = palette(0xC9BDB2 to 0.12f, 0xE0D6CA to 0.14f)
        val STONE_PALE = palette(0xF3E9DC to 0.25f, 0xCFD3DE to 0.8f)
        val ROOF = palette(0xE2705E to 0.30f, 0xFFF1DA to 0.30f)
        val CREAM = palette(0xF7E8D0 to 0.28f, 0xFFFAF0 to 0.32f)
        val WOOD = palette(0xC98F58 to 0.24f, 0xE8D2B0 to 0.24f, 0xFFF8EE to 0.3f, 0xC0854E to 0.24f, 0x4B4358 to 0.3f, 0xCFD3DE to 0.7f, 0xFFE3A8 to glow(0.9f))
        val WOODEN = palette(0xD3A06C to 0.22f, 0xB67E4C to 0.22f, 0xFFF8EE to 0.3f, 0xB67E4C to 0.24f)
        val DEN = palette(0x5FA59A to 0.24f, 0x7FBDB0 to 0.24f, 0xFFF8EE to 0.3f, 0xB67E4C to 0.24f)
        val FRAME = palette(0xFBF6EC to 0.34f, 0xA9CDB8 to 0.28f)
        val TILES = palette(0x6FCBD6 to 0.4f)
        val STEEL = palette(0xCFD3DE to 0.6f, 0xDAD6DC to 0.4f, 0xFFFFFF to 0.4f, 0xFFFFFF to 0.4f, 0x4B4358 to 0.3f, 0xAEB2C0 to 0.6f)
        val SHUTTER = palette(0x86B7C9 to 0.35f)
        val STRIP = palette(0xFFFFFF to 0.3f, 0xFFFFFF to 0.3f, 0xFFFFFF to 0.3f, 0xFFFFFF to 0.3f, 0x4B4358 to 0.3f, 0xFFFFFF to 0.3f, 0xFFE9C4 to glow(1f))
        val LAMP_ON = palette(0xFFFFFF to 0.3f, 0xFFFFFF to 0.3f, 0xFFFFFF to 0.3f, 0xFFFFFF to 0.3f, 0x4C7F86 to 0.35f, 0xFFFFFF to 0.3f, 0xFFE2A0 to glow(1f))
        val LAMP_OFF = palette(0xFFFFFF to 0.3f, 0xFFFFFF to 0.3f, 0xFFFFFF to 0.3f, 0xFFFFFF to 0.3f, 0x4C7F86 to 0.35f, 0xFFFFFF to 0.3f, 0xFFF4DC to 0.4f)
        val TYRES = palette(0x3A3642 to 0.2f, 0xF2EADF to 0.4f, 0xF2EADF to 0.4f, 0x3A3642 to 0.2f, 0x3A3642 to 0.2f, 0xC9CDD8 to 0.7f)
        val PLUSH = palette(0xF7A6B4 to 0.12f, 0xF7B0A0 to 0.12f, 0xFFF1E2 to 0.12f, 0xFFF1E2 to 0.12f, 0x2E2438 to 0.6f)
        val TEAM_A = palette(0xE8604E to 0.4f, 0xF6D2B0 to 0.3f, 0xFFFFFF to 0.3f, 0xFFFFFF to 0.3f, 0x3A3642 to 0.3f, 0xD5D9E2 to 0.8f); val TEAM_B = palette(0x4A8FD8 to 0.4f, 0xF6D2B0 to 0.3f, 0xFFFFFF to 0.3f, 0xFFFFFF to 0.3f, 0x3A3642 to 0.3f, 0xD5D9E2 to 0.8f)
        val BONE = palette(0xFFFAF0 to 0.4f); val DARK = palette(0x3A3642 to 0.4f); val RED = palette(0xE8604E to 0.45f); val BLUE = palette(0x4A8FD8 to 0.45f)
    }
}
