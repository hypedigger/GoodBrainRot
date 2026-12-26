package com.goodbrainrot.app.ui.house

import com.goodbrainrot.app.ui.clay.Fur
import com.goodbrainrot.app.ui.clay.FurMesh
import com.goodbrainrot.app.ui.clay.ToySink
import com.goodbrainrot.app.ui.clay.ToySprites
import com.goodbrainrot.app.ui.clay.palette
import com.goodbrainrot.app.ui.dino.Companions
import com.goodbrainrot.app.ui.dino.DinoBody
import com.goodbrainrot.app.ui.dino.DinoMesh
import com.goodbrainrot.app.ui.dino.M4
import com.goodbrainrot.app.ui.dino.Plan
import com.goodbrainrot.app.ui.dino.RAD
import com.goodbrainrot.app.ui.dino.Toy as Ball
import com.goodbrainrot.app.ui.dino.ease
import com.goodbrainrot.app.ui.dino.smooth
import com.goodbrainrot.app.ui.dino.wrap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

/** Une couleur de pelage : par quoi multiplier le gris du poil, quelle part de sa propre couleur il garde ; et sa pastille. */
internal class Dye(val r: Float, val g: Float, val b: Float, val own: Float, val dot: HouseToys.Hue)

/**
 * Les animaux de la maison. Ils y vivent seuls : ils se promènent d'une pièce à l'autre, dorment où c'est moelleux, boivent, jouent,
 * viennent voir la mascotte et se laissent caresser. Rien à entretenir : jamais faim, jamais tristes, jamais malades.
 */
internal class HousePets(private val h: HouseScene) {
    val all = listOf(HousePet(h, this, Piece.CAT), HousePet(h, this, Piece.DOG))
    fun of(p: Piece) = all.firstOrNull { it.piece == p }
    private var hatch = 0f; private var held = 0f
    /** De combien la trappe de l'escalier est ouverte. */
    val open get() = hatch

    fun update(dt: Float) {
        for (p in all) p.update(dt); apart(dt)
        hatch = min(1f, max(0f, hatch + dt * (if (all.any { it.needsHatch() }) 3.2f else -2.2f)))
    }
    private val near = FloatArray(3)
    /** De combien leurs corps se touchent (0 : pas du tout), et par où les écarter ([near]). Un corps : de la croupe au museau. */
    fun touching(): Float {
        val a = all[0]; val b = all[1]; if (!a.walking || !b.walking || a.level != b.level) return 0f
        var d = 9f; for (i in 0..5) for (j in 0..5) { val x = b.along(j, true) - a.along(i, true); val z = b.along(j, false) - a.along(i, false); val q = hypot(x, z); if (q < d) { d = q; near[0] = x; near[1] = z } }
        return max(0f, a.girth + b.girth - d)
    }
    /** Le sol est-il libre, là, pour [by] ? (l'autre n'y est pas, et n'y saute pas) */
    fun free(by: HousePet, level: Int, x: Float, z: Float, room: Float = 0.38f): Boolean {
        val o = all.first { it !== by }; if (!o.here || o.level != level) return true; if (o.lands) return hypot(o.landX - x, o.landZ - z) > 0.60f; if (!o.walking) return true
        for (i in 0..5) if (hypot(o.along(i, true) - x, o.along(i, false) - z) < room) return false; return true
    }
    /** Ils ne se traversent pas : celui qui peut fait un pas de côté, le chat vers le fond, le chien vers le bord. */
    private fun apart(dt: Float) {
        val k = touching(); if (k <= 0f) return; val a = all[0]; val b = all[1]; var x = near[0]; var z = near[1] + 0.10f; val d = max(0.02f, hypot(x, z)); x /= d; z /= d
        val step = min(k, min(1f, k / 0.03f) * 3.2f * dt); val u = if (a.busy == b.busy) 0.5f else if (a.busy) 0f else 1f; a.nudge(-x * step * u, -z * step * u); b.nudge(x * step * (1f - u), z * step * (1f - u))
    }
    /** Quelqu'un d'autre est-il installé là, ou en chemin ? */
    fun taken(s: Nest, by: HousePet) = all.any { it !== by && it.here && it.nest === s }
    /** Un animal sur ce meuble : la mascotte se pousse un peu. */
    fun on(p: Piece) = all.any { it.here && it.nest?.piece == p }
    /** La mascotte attend-elle qu'un animal ait fini de traverser devant elle ? */
    fun blocks(x: Float, to: Float, row: Int, dt: Float): Boolean {
        val way = sign(to - x); val stop = all.any { it.here && it.row == row && !it.settled && it.wz < 0.72f && (it.wx - x) * way in 0.05f..0.95f }
        held = if (stop) held + dt else 0f; return stop && held < 3f
    }
    fun hit(x: Float, y: Float): HousePet? = all.filter { it.here && it.hit(x, y) }.maxByOrNull { it.wz }

    // ------------------------------------------------------------------------------------------ le dessin
    private val m = FloatArray(16); private val o = FloatArray(3)
    fun draw(s: ToySink, seen: BooleanArray, dusk: Float) {
        for (p in all) {
            val owned = p.here; if (!owned && (h.distant || !seen[p.piece.room.ordinal])) continue
            val g = h.g; val k = g.project(p.wx, p.wy + 0.2f, p.wz, o); if (o[0] < -0.4f * k || o[0] > 1f + 0.4f * k || o[1] < -0.35f * k - 0.05f || o[1] > 1.05f + 0.35f * k || !s.has(p.fur)) continue
            if (owned) p.shadow(s)
            paint(s, h, p.fur, p.frame, p.scale * (if (owned) p.pop else 1f), p.body, if (owned) coats(p.piece)[h.thing(p.piece).hue] else null, p.room, dusk, if (h.focus < 0) 0 else 9)
        }
        // la balle du chien, la pelote du chat
        h.g.begin(s, ToySink.TOY); for (p in all) { val b = p.rolls ?: continue; if (!p.here || b.size <= 0.02f) continue; h.lit(s, p.room, dusk); p.ballAt(o); val g = h.g
            g.at(o[0], o[1], o[2], scale = Ball.RADIUS * p.scale * b.size / (if (p.piece == Piece.CAT) 1f else 0.15f)); M4.copy(g.m, m); M4.mul(g.m, 0, m, b.turn); g.toy(s, if (p.piece == Piece.CAT) HousePetToys.YARN else HouseToys.BALL, if (p.piece == Piece.CAT) YARN else BALL) }
    }

    companion object {
        private fun rgb(s: ToySink, n: String, c: Int) = s.vec(n, (c shr 16 and 255) / 255f, (c shr 8 and 255) / 255f, (c and 255) / 255f, 1f)
        private val place = FloatArray(16); private val look = FloatArray(44)
        /** Un corps à poil, debout dans [frame] à l'échelle [e], de la couleur [d] ; null : encore à gagner, pâle et transparent. */
        fun paint(s: ToySink, h: HouseScene, f: Fur, frame: FloatArray, e: Float, body: DinoBody, d: Dye?, room: Room, dusk: Float, layers: Int) { val g = h.g
            s.program(ToySink.FUR); s.mat("uVP", g.vp); s.vec("uEye", g.eye[0], g.eye[1], g.eye[2]); h.lit(s, room, dusk); s.vec("uHot", 0f)
            M4.copy(frame, place); M4.size(place, e); s.mat("uM", place)
            rgb(s, "uInk", f.ink); rgb(s, "uMark", f.mark); rgb(s, "uTrimA", f.trimA); rgb(s, "uTrimB", f.trimB); s.vec("uMuzzle", f.muzzle[0], f.muzzle[1], f.muzzle[2], f.muzzle[3]); s.vec("uPix", g.px / e)
            f.face.copyInto(look); body.face.copyInto(look, 36)
            if (d != null) { s.vec("uDye", d.r, d.g, d.b, d.own); s.vec("uAlpha", 1f); s.fur(f, body.bones, look, layers, 1f) }
            else { s.vec("uDye", 1.35f, 1.33f, 1.55f, 0f); s.vec("uHot", 0.92f, 0.90f, 1f, 0.22f); val a = 0.56f; s.vec("uAlpha", a); s.fur(f, body.bones, look, 0, a) }
        }
        /** Les cinq pelages de chacun. */
        fun coats(p: Piece): List<Dye> = if (p == Piece.CAT) CATS else DOGS
        fun isPet(p: Piece) = p == Piece.CAT || p == Piece.DOG
        /** La pastille [k] de ce qui a un pelage plutôt qu'une peinture. */
        fun dot(p: Piece, k: Int): HouseToys.Hue? = if (isPet(p)) coats(p)[k].dot else if (p == Piece.DRAGON) HousePad.COATS[k].dot else null
        private fun dye(r: Float, g: Float, b: Float, own: Float, main: Int, light: Int) = Dye(r, g, b, own, HouseToys.Hue(main, light))
        private val CATS = listOf(dye(1f, 1f, 1f, 1f, 0x8E9DB0, 0xD5DEEA), dye(1.52f, 0.99f, 0.58f, 0f, 0xE49A55, 0xFFDDB0), dye(0.44f, 0.43f, 0.48f, 0.2f, 0x46444E, 0x8C8996), dye(1.48f, 1.36f, 1.17f, 0f, 0xEBD9BC, 0xFFF8EA), dye(0.98f, 0.79f, 0.62f, 0f, 0x94775E, 0xD9C2AB))
        private val DOGS = listOf(dye(1f, 1f, 1f, 1f, 0xD98E45, 0xFFD9A6), dye(0.40f, 0.38f, 0.41f, 0.15f, 0x413D45, 0x8A8590), dye(0.86f, 0.58f, 0.44f, 0f, 0x8A5A40, 0xD3A98E), dye(1.44f, 1.30f, 1.06f, 0f, 0xEBD5AE, 0xFFF6E2), dye(1.02f, 1.07f, 1.16f, 0f, 0xA3AAB8, 0xE3E8F0))

        private val YARN = palette(0xE8806E to 0.10f); private val BALL = palette(0x5BB5A6 to 0.22f, 0xF6C35A to 0.22f, 0xFFF6E8 to 0.25f)
        fun fur(name: String, p: Plan): Fur {
            val c = p.coat!!; val f = p.face; val look = FloatArray(44); fun put(k: Int, v: FloatArray, n: Int = v.size) { for (i in 0 until n) look[k * 4 + i] = v[i] }
            put(0, f.eye); put(1, f.axis); look[7] = f.brow[4]; put(2, f.eyeR); look[10] = f.brow[5]; look[11] = 0.20f; put(3, f.iris); put(4, f.cheek); put(5, f.nose); put(6, f.brow, 4); put(7, f.mouth); put(8, f.open)
            return Fur(name, look, floatArrayOf(c.long, c.fine, 0f, c.lay), floatArrayOf(0f, f.mouth[1] + 0.06f, f.nose[2] - 0.12f, f.lip), p.ink.toInt(), c.mark.toInt(), c.trimA.toInt(), c.trimB.toInt()) {
                val q = DinoMesh.plain(p, 1.42f); val n = q.v.size / 12; val v = FloatArray(n * FurMesh.STRIDE); for (i in 0 until n) { System.arraycopy(q.v, i * 12, v, i * 20, 12); System.arraycopy(q.w, i * 8, v, i * 20 + 12, 8) }; FurMesh(v, q.ix, q.furry) }
        }
        val CAT by lazy { fur("pet_cat", Companions.HOUSE_CAT) }
        val DOG by lazy { fur("pet_dog", Companions.HOUSE_DOG) }
    }
}

/** Un endroit moelleux au-dessus du sol : le meuble, son niveau, d'où l'on y saute (sol), où l'on s'y pose. [via] : on y monte depuis un autre. */
internal class Nest(val piece: Piece?, val level: Int, val fromX: Float, val fromZ: Float, val x: Float, val y: Float, val z: Float, val yaw: Float, val dog: Boolean = false, val via: Nest? = null)

internal class HousePet(private val h: HouseScene, private val pets: HousePets, val piece: Piece) {
    private enum class Act { IDLE, SIT, STROLL, GREET, NAP, WINDOW, LOOKOUT, DRINK, BALL, STRETCH, JOY, BELLY, HOME }
    private val cat = piece == Piece.CAT; private val rnd = kotlin.random.Random(if (cat) 31 else 47)
    val fur get() = if (cat) HousePets.CAT else HousePets.DOG
    /** Sa taille : unités de la maison pour une unité de son squelette. */
    val scale = if (cat) 0.44f else 0.51f
    val body = DinoBody(if (cat) Companions.HOUSE_CAT else Companions.HOUSE_DOG, kotlin.random.Random(if (cat) 5 else 9))
    /** Le repère dans lequel il marche : un sol, une pente, un coussin, ou l'air pendant un saut. */
    val frame = FloatArray(16)
    var here = false; private set
    var pop = 1f; private set
    var level = HouseTrail.GROUND; private set
    private val own = if (cat) 0.90f else 1.12f          // sa voie, au bord des pièces
    var nest: Nest? = null; private set
    /** Posé sur [nest]. */
    var settled = false; private set
    private var climb: HouseTrail.Link? = null; private var up = true
    private var act = Act.IDLE; private var t = 0f; private var step = 0; private var last = Act.IDLE; private var long = 6f; private var stuck = 0f
    private var goLevel = HouseTrail.GROUND; private var goX = 0f; private var goZ = 0f; private var goYaw = Float.NaN; private var pace = 1f
    private var time = 0f; private var landed = 9f; private var ground = 0f

    /** Où il est, dans la maison. */
    var wx = 0f; private set
    var wy = 0f; private set
    var wz = 0f; private set
    val row get() = if (climb != null || air >= 0f && nest == null && next != null) 8 else HouseTrail.LEVELS[level].row
    val room: Room get() = when (level) { HouseTrail.CELLAR -> Room.at(-1, wx); HouseTrail.GROUND -> Room.at(0, wx); HouseTrail.UP -> Room.at(1, wx); else -> Room.CABIN }
    fun needsHatch() = here && (climb?.head == true || next?.head == true || aim?.head == true && abs(wx - HouseWings.HOLE_X) < 1.2f)
    private var aim: HouseTrail.Link? = null

    private val basket = Nest(piece, HouseTrail.GROUND, piece.room.x + piece.x + HOME_X, 0.34f, piece.room.x + piece.x + HOME_X, 0.075f, piece.z, if (cat) 62f else -62f, true)
    private val bowlX = piece.room.x + piece.x + BOWL_X; private val bowlZ = piece.z + BOWL_Z


    private fun put(l: Int, x: Float, z: Float, yaw: Float) { level = l; ground = rug(h, l, x, z); HouseTrail.stand(frame, 0f, HouseTrail.LEVELS[l].y + ground, 0f, 0f); body.place(x / scale, z / scale, yaw); spot() }
    private fun spot() { M4.point(frame, body.x * scale, 0f, body.z * scale, v3); wx = v3[0]; wy = v3[1]; wz = v3[2] }
    private val v3 = FloatArray(3); private val v4 = FloatArray(3)

    // ------------------------------------------------------------------------------------------ une image
    fun update(dt: Float) {
        time += dt; val owned = h.thing(piece).hue >= 0
        if (!owned) { ghost(dt); return }
        if (!here) { here = true; if (h.time > 0.5f) { nest = basket; settled = true; set(Act.HOME); step = 9; pop = 0.3f } else put(level, if (cat) 2.70f else -1.55f, own, if (cat) 25f else 75f) }
        pop += (1f - pop) * ease(5f, dt); t += dt; landed += dt; heat = max(0f, heat - dt * 0.42f); touched += dt
        val b = body; b.nod = 0f; b.tilt = 0f; b.lean = 0f; b.jaw = 0f; b.wantSpeed = 0f; b.squash = 1f; b.hop = 0f; b.shake = 0f; b.drowsy = 0f; b.squint = 0f; b.turnMax = if (cat) 130f else 120f
        b.crouch = 0f; b.sit = 0f; b.bow = 0f; b.loose = 0f; b.leap = 0f; b.curl = 0f; b.roll3 = 0f; b.tip = 0f; b.earBack = 0f; b.dash = 1.3f; b.lie = 0f; b.look = 0.8f; b.size = 1f; b.happy = 0.12f
        seeChild(); moving = false
        if (air >= 0f) fly(dt) else if (wind >= 0f) crouchFirst(dt) else { if (landed < 0.5f) { b.loose = 0.4f * (1f - smooth(0f, 0.14f, landed)); b.crouch = 0.55f * (1f - smooth(0.05f, 0.45f, landed)) }; if (climb != null) climbing(dt) else live(dt) }
        petted()
        val before = b.x; val beforeZ = b.z; b.update(dt)
        if (air >= 0f || settled) { b.halt(); b.x = before; b.z = beforeZ }
        if (climb == null && air < 0f && !settled) { ground += (rug(h, level, b.x * scale, b.z * scale) - ground) * ease(12f, dt); HouseTrail.stand(frame, 0f, HouseTrail.LEVELS[level].y + ground, 0f, 0f) }
        if (settled) carried()
        spot(); toy(dt)
    }
    private var moving = false; private var patience = 0f; private var waited = 0f
    /** Attend que la place au sol soit libre (pas indéfiniment). */
    private fun blocked(l: Int, x: Float, z: Float, dt: Float): Boolean { if (waited < 9f && !pets.free(this, l, x, z)) { waited += dt; if (waited > 1.2f) pets.all.first { it !== this }.makeRoom(x); return true }; waited = 0f; return false }
    /** L'autre attend de sauter là, en [x] : s'il n'y fait que se reposer, il va s'asseoir plus loin. */
    private fun makeRoom(x: Float) {
        if (!walking || busy || act != Act.SIT && act != Act.STRETCH && act != Act.IDLE) return; val q = HouseTrail.LEVELS[level]
        val to = floatArrayOf(1f, -1f, 1.8f, -1.8f).map { x + it }.firstOrNull { it in q.lo..q.hi && !(with() && abs(it - h.mx) < 0.7f) } ?: return
        set(Act.STROLL); goal(level, to)
    }
    /** Son épaisseur ; un point de son corps, de la croupe (0) au museau (5) ; ne peut-il pas se pousser ? */
    val girth = if (cat) 0.075f else 0.105f
    fun along(i: Int, x: Boolean): Float { val f = (-0.34f + i * 0.17f) * scale; return if (x) wx + sin(body.yaw * RAD) * f else wz + cos(body.yaw * RAD) * f }
    val busy get() = act == Act.BELLY || act == Act.DRINK && step > 0 || act == Act.BALL && (if (cat) step == 4 else step == 3) || step2 || wind >= 0f
    fun nudge(x: Float, z: Float) {
        val l = HouseTrail.LEVELS[level]; val b = body; val gate = l.gates.any { abs(it - wx) < 0.45f }; b.x = (wx + x).coerceIn(min(wx, l.lo), max(wx, l.hi)) / scale; b.z = (wz + (if (gate) min(0f, z) else z)).coerceIn(min(wz, 0.60f), max(wz, 1.20f)) / scale; spot()
    }
    /** Pas encore gagné : il dort dans son panier, en transparence. */
    private fun ghost(dt: Float) { here = false; nest = basket; settled = true; val b = body; b.lie = 1f; b.drowsy = 1f; b.look = 0f; HouseTrail.stand(frame, basket.x, basket.y, basket.z, basket.yaw); if (b.x != 0f || b.z != 0f) b.place(0f, 0f, 0f); b.update(dt); spot() }
    private fun set(a: Act) { last = act; act = a; t = 0f; step = 0; aim = null; seen[a.name] = (seen[a.name] ?: 0) + 1 }
    /** Pour les essais : ce qu'il fait, tout ce qu'il a fait, et s'il marche sur un sol. */
    val what get() = "$act $step"; val seen = java.util.TreeMap<String, Int>(); val walking get() = here && !settled && climb == null && air < 0f
    private fun next(s: Int = step + 1) { step = s; t = 0f }

    // ------------------------------------------------------------------------------------------ regarder
    private fun see(x: Float, y: Float, z: Float) { M4.local(frame, x, y, z, v4); body.lookX = v4[0] / scale; body.lookY = v4[1] / scale; body.lookZ = v4[2] / scale }
    private fun seeChild() = see(h.g.eye[0], h.g.eye[1] * 0.6f + wy * 0.4f, max(4f, h.g.eye[2] * 0.6f))
    private fun seeMascot() = see(h.mx, h.my + 0.5f, h.mz)
    private fun with(): Boolean = h.home && h.here != Room.PAD && HouseTrail.LEVELS[level].row == h.here.row
    /** Peut-il rejoindre la mascotte ? Le chien ne monte pas ; l'héliport, à la hauteur de l'étage mais dehors, n'est relié à aucun sol des animaux. */
    private fun joins(): Boolean = h.home && h.here != Room.PAD && (cat || h.here.row <= 0)

    // ------------------------------------------------------------------------------------------ marcher
    /** Va vers (x, z) sur ce niveau, par le bord ; vrai quand il y est. */
    private fun walk(x: Float, z: Float, speed: Float, dt: Float): Boolean {
        val b = body; val px = b.x * scale; val pz = b.z * scale; val dx = x - px; val dz = z - pz; val d = hypot(dx, dz); if (d < 0.055f || d < 0.11f && stuck > 0.6f) { stuck = 0f; return true }
        val l = HouseTrail.LEVELS[level]; var ax = x; var az = z; var v = speed
        if (abs(dx) > 0.30f) { val s = sign(dx); ax = px + s * 0.30f; val near = 1f - smooth(0.05f, 0.55f, abs(x - ax)); az = HouseTrail.lane(l, ax, own); az += (z - az) * near
            // sous une arche, un seul à la fois
            val g = l.gates.firstOrNull { (it - px) * s in 0.30f..0.78f && (x - it) * s > 0f }
            if (g != null && (with() && abs(h.mx - g) < 0.46f && h.mz > 0.1f || pets.all.any { o -> o !== this && o.here && o.level == level && o.climb == null && abs(o.wx - g) < 0.42f && !o.settled })) { v = 0f; if (with()) seeMascot() } }
        // jamais nez à nez : le chien laisse passer le chat
        if (!cat) pets.all[0].let { o -> if (o.here && o.level == level && o.climb == null && !o.settled && o.moving && (o.wx - px) * sign(dx) in 0f..0.70f && abs(o.wz - pz) < 0.13f) v = 0f }
        // l'autre est juste devant : s'il bouge, le chien (ou celui qui n'est pas pressé) attend ; sinon on le contourne
        val far = max(0.001f, hypot(ax - px, az - pz)); val ux = (ax - px) / far; val uz = (az - pz) / far; val o = pets.all.first { it !== this }
        if (o.here && o.level == level && o.walking && d > 0.12f) {
            var near = 9f; var cx = 0f; var cz = 0f; for (i in 0..5) for (q in 0..1) { val nx = px + ux * (0.24f + 0.16f * q); val nz = pz + uz * (0.24f + 0.16f * q); val e = hypot(o.along(i, true) - nx, o.along(i, false) - nz); if (e < near) { near = e; cx = o.along(i, true); cz = o.along(i, false) } }
            if (near < girth + o.girth + 0.05f && (cx - px) * ux + (cz - pz) * uz > 0f) {
                if (o.moving && !cat && patience < 2.5f) { v = 0f; patience += dt } else { val side = if (cz > pz + 0.02f || cat && abs(cz - pz) <= 0.02f) -1f else 1f; az = (cz + side * (girth + o.girth + 0.10f)).coerceIn(if (with() && abs(h.mx - px) < 0.75f) 0.84f else 0.62f, 1.16f); if (abs(az - cz) < girth + o.girth && patience < 2.5f) { v = 0f; patience += dt } }
            } else patience = max(0f, patience - dt) }
        if (o.here && o.lands && o.level == level && hypot(o.landX - px, o.landZ - pz) < 0.80f && (o.landX - px) * ux + (o.landZ - pz) * uz > 0f) v = 0f
        val yaw = atan2(ax - px, az - pz) / RAD; b.wantYaw = yaw; b.turnMax = 150f; b.wantSpeed = v * min(1f, 0.30f + d / 0.45f); moving = v > 0f; if (d < 0.2f) stuck += dt else stuck = 0f
        if (v > 0f) { val r = yaw * RAD; b.lookX = b.x + sin(r) * 3f; b.lookY = 0.55f; b.lookZ = b.z + cos(r) * 3f; b.look = 0.6f }
        return false
    }
    /** Va jusqu'au but, d'un étage à l'autre s'il le faut ; vrai quand il y est, tourné comme il faut. */
    private fun travel(dt: Float): Boolean {
        val n = nest; if (n != null && settled) { if (n.via != null || !blocked(n.level, n.fromX, n.fromZ + 0.10f, dt)) down(n); return false }
        val v = pace * (if (cat) 1.25f else 1.30f)
        if (goLevel != level) {
            val rise = goLevel > level; val k = HouseTrail.LINKS[if (rise) level else level - 1]; if (!cat && !k.dog) { goLevel = level; return false }; aim = k
            val side = if (k.sided && !(k.a == HouseTrail.UP && !rise)) (if (body.x * scale >= k.x) 1f else -1f) else 1f; val x = k.x + side * (if (rise) k.footX else k.topX); val z = if (rise) k.footZ else k.topZ
            if (step2) { if (face(-90f * sign(x - k.x))) { if ((!k.head || pets.open > 0.95f) && pets.all.none { it !== this && it.climb === k }) { step2 = false; mount(k, rise) } }; return false }
            if (walk(x, z, v, dt)) step2 = true; return false
        }
        step2 = false; aim = null; if (!there && walk(goX, goZ, v, dt)) there = true; return there && (goYaw.isNaN() || face(goYaw))
    }
    private var step2 = false; private var there = false
    private fun face(deg: Float): Boolean { body.wantYaw = deg; body.turnMax = 170f; return abs(wrap(deg - body.yaw)) < 7f }
    private fun goal(l: Int, x: Float, z: Float = own, yaw: Float = Float.NaN, speed: Float = 1f) { goLevel = l; val q = HouseTrail.LEVELS[l]; goX = x.coerceIn(q.lo, q.hi); goZ = z; goYaw = yaw; pace = speed; there = false; step2 = false; stuck = 0f }

    // ------------------------------------------------------------------------------------------ sauter
    private var air = -1f; private var span = 1f; private var high = 0f; private var bulge = 0f; private var wind = -1f; private var next: HouseTrail.Link? = null
    private val p0 = FloatArray(16); private val p1 = FloatArray(16); private val q0 = FloatArray(4); private val q1 = FloatArray(4); private var then: () -> Unit = {}
    private val onto = FloatArray(16); private var toX = 0f; private var toZ = 0f; private var toYaw = 0f
    /** Un bond vers la place ([x], [z], [yaw]) du repère [f] : il se ramasse, puis s'élance. */
    private fun leap(f: FloatArray, x: Float, z: Float, yaw: Float, over: Float, out: Float, done: () -> Unit) { M4.copy(f, onto); lands = false; toX = x; toZ = z; toYaw = yaw; high = over; bulge = out; then = done; wind = 0f }
    /** Il se ramasse ou vole vers cette place au sol : elle est à lui, l'autre s'arrête avant. */
    var lands = false; private set
    val landX get() = toX; val landZ get() = toZ
    private fun pose(f: FloatArray, x: Float, z: Float, yaw: Float, m: FloatArray) { M4.copy(f, m); M4.move(m, x, 0f, z); M4.ry(m, yaw) }
    private fun crouchFirst(dt: Float) {
        wind += dt; val b = body; pose(onto, toX, toZ, toYaw, p1); see(p1[12], p1[13] + 0.1f, p1[14]); b.look = 1f; b.crouch = 0.95f * smooth(0f, 0.22f, wind); b.earBack = 0.2f; b.wantYaw = b.yaw
        if (wind < (if (climb != null) 0.12f else 0.30f)) return
        wind = -1f; pose(frame, b.x * scale, b.z * scale, b.yaw, p0); HouseTrail.quat(p0, q0); HouseTrail.quat(p1, q1); val d = sqrt((p1[12] - p0[12]) * (p1[12] - p0[12]) + (p1[13] - p0[13]) * (p1[13] - p0[13]) + (p1[14] - p0[14]) * (p1[14] - p0[14])); span = 0.34f + 0.17f * d; air = 0f
        // il quitte le sol : son repère le suit désormais
        val c = cos(b.yaw * RAD); val s = sin(b.yaw * RAD); for (f in b.feet) { val x = f.x - b.x; val z = f.z - b.z; f.x = c * x - s * z; f.z = s * x + c * z; f.yaw = wrap(f.yaw - b.yaw) }; b.halt(); b.x = 0f; b.z = 0f; b.yaw = 0f; b.wantYaw = 0f; M4.copy(p0, frame); settled = false
    }
    private fun fly(dt: Float) {
        air += dt; val u = min(1f, air / span); val b = body; val arc = 4f * u * (1f - u); b.wantYaw = 0f
        HouseTrail.turn(q0, q1, smooth(0f, 1f, u), frame); frame[12] = p0[12] + (p1[12] - p0[12]) * u; frame[13] = p0[13] + (p1[13] - p0[13]) * u + high * arc; frame[14] = p0[14] + (p1[14] - p0[14]) * u + bulge * arc
        b.loose = smooth(0f, 0.16f, u) * (1f - 0.6f * smooth(0.86f, 1f, u)); b.leap = sin(PI.toFloat() * u).coerceAtLeast(0f); b.crouch = 0.95f * (1f - smooth(0f, 0.25f, u)) + 0.55f * smooth(0.8f, 1f, u); see(p1[12], p1[13], p1[14]); b.look = 0.7f
        if (u < 1f) return
        air = -1f; landed = 0f; lands = false; M4.copy(onto, frame); b.place(toX / scale, toZ / scale, toYaw); val f = then; then = {}; f()
    }
    private fun floor(l: Int, x: Float, z: Float) = FloatArray(16).also { HouseTrail.stand(it, 0f, HouseTrail.LEVELS[l].y + rug(h, l, x, z), 0f, 0f) }
    private fun mount(k: HouseTrail.Link, rise: Boolean) { next = k; up = rise; leap(k.frame, 0f, (if (rise) k.s0 else k.s1) / 1f, if (rise || !k.head) 0f else 180f, if (rise) 0.10f else if (k.head) 0.34f else 0.16f, k.out) { climb = k; next = null } }
    private fun climbing(dt: Float) {
        val k = climb!!; val b = body; val s = b.z * scale; val back = !up && !k.head; b.wantYaw = if (!up && k.head) 180f else 0f; b.x -= b.x * ease(4f, dt); b.crouch = if (k.head) 0.10f else 0.42f; b.dash = 2f; moving = true
        b.wantSpeed = (if (k.head) 1.15f else 1.75f) * (if (back) -0.70f else 1f); b.lookX = 0f; b.lookY = 0.8f; b.lookZ = b.z + (if (up || back) 3f else -3f); b.look = 0.5f
        if (up && s >= k.s1) { level = k.a + 1; val on = HouseTrail.LINKS.getOrNull(level); if (goLevel > level && k.sided && on!!.sided) { climb = on; return }; if (foot(k, true, dt)) off(k, true) else { b.wantSpeed = 0f; b.halt() } }
        else if (!up && s <= k.s0) { level = k.a; val on = HouseTrail.LINKS.getOrNull(level - 1); if (goLevel < level && k.sided && on!!.sided) { climb = on; return }; if (foot(k, false, dt)) off(k, false) else { b.wantSpeed = 0f; b.halt() } }
    }
    /** Quitte la pente pour le sol d'en haut ou d'en bas. */
    private fun side(k: HouseTrail.Link, top: Boolean) = if (k.sided && !(k.a == HouseTrail.UP && top)) (if (goLevel == level && goX < k.x) -1f else if (goLevel == level) 1f else -1f) else 1f
    private fun foot(k: HouseTrail.Link, top: Boolean, dt: Float) = !blocked(level, k.x + side(k, top) * (if (top) k.topX else k.footX), if (top) k.topZ else k.footZ, dt)
    private fun off(k: HouseTrail.Link, top: Boolean) {
        val side = side(k, top); val x = k.x + side * (if (top) k.topX else k.footX); val z = if (top) k.topZ else k.footZ
        val to = level; leap(floor(to, x, z), x, z, 90f * sign(x - k.x), if (top) (if (k.head) 0.34f else 0.22f) else 0.06f, k.out) { climb = null; ground = rug(h, to, x, z); there = false }; lands = true
    }

    // ------------------------------------------------------------------------------------------ s'installer
    /** Saute sur [n] (en passant par [Nest.via]) ; vrai quand il y est posé. */
    private fun settle(n: Nest, dt: Float): Boolean {
        val at = nest; if (settled && at === n) return true
        if (settled && at !== n.via) { travel(dt); return false }
        val from = n.via; if (from != null && !(settled && at === from)) { settle(from, dt); return false }
        if (from == null) { if (goLevel != n.level || goX != n.fromX || goZ != n.fromZ) goal(n.level, n.fromX, n.fromZ, 180f); if (!travel(dt)) return false }
        if (!settled) nest = n; perch(n, p1); leap(p1.copyOf(), 0f, 0f, 0f, if (n.y > 0.3f) 0.16f else 0.10f, 0f) { nest = n; settled = true }; return false
    }
    private fun perch(n: Nest, m: FloatArray) { HouseTrail.stand(m, n.x, HouseTrail.LEVELS[n.level].y + n.y, n.z, n.yaw); if (n.piece == Piece.HAMMOCK) { val q = h.thing(Piece.HAMMOCK); m[13] = q.cy + 1f - (1f - HAMMOCK_Y) * cos(q.open); m[14] = q.p.z + (1f - HAMMOCK_Y) * sin(q.open) } }
    /** Ce qui bouge l'emporte. */
    private fun carried() { val n = nest ?: return; perch(n, frame) }
    private fun down(n: Nest) { val v = n.via; if (v != null) { perch(v, p1); leap(p1.copyOf(), 0f, 0f, 0f, 0.05f, 0f) { nest = v; settled = true }; return }
        leap(floor(n.level, n.fromX, n.fromZ + 0.10f), n.fromX, n.fromZ + 0.10f, 0f, 0.10f, 0f) { nest = null; settled = false; ground = rug(h, n.level, n.fromX, n.fromZ + 0.10f); there = false }; lands = true }

    // ------------------------------------------------------------------------------------------ vivre
    private fun nests(): List<Nest> = (if (cat) listOf(basket, SOFA, BED, HAMMOCK, CUSHIONS) else listOf(basket, SOFA)).filter { n -> h.thing(n.piece!!).hue >= 0 && free(n) }
    /** (la mascotte se pousse sur le canapé et sur le lit) */
    private fun free(n: Nest) = !pets.taken(n, this) && (n.piece == Piece.SOFA || n.piece == Piece.BED || h.seatOf() != n.piece)
    private var plan: Nest = basket

    private fun choose() {
        val w = ArrayList<Pair<Float, Act>>(); fun may(k: Float, a: Act) { if (k > 0f) w.add((if (a == last) k * 0.15f else k) to a) }
        val near = with() && (cat || level <= HouseTrail.GROUND); val f = h.focus
        may(if (!joins()) 0f else if (near) 2.2f else 2.8f, Act.GREET)
        if (nests().isNotEmpty()) may(if (h.night) 2.2f else 0.8f, Act.NAP)
        if (cat && free(SOFA) && free(SILL)) may(if (h.night) 0.6f else 1.3f, Act.WINDOW)
        may(0.8f, Act.LOOKOUT); may(0.9f, Act.DRINK); if (near && (cat || h.here.row <= 0) && playable(h.here)) may(1.9f, Act.BALL)
        // là où l'enfant regarde, s'il n'y a personne : on vient voir
        may(if (visits(f)) 4.0f else 1.6f, Act.STROLL); if (nest == null) may(0.7f, Act.STRETCH)
        var r = rnd.nextFloat() * w.sumOf { it.first.toDouble() }.toFloat(); for ((k, a) in w) { r -= k; if (r <= 0f) { start(a); return } }; start(w.last().second)
    }
    /** La pièce [f], que l'enfant regarde, vaut-elle le détour ? */
    private fun visits(f: Int) = f >= 0 && Room.entries[f].let { it != room && it != Room.STAND && it != Room.PAD && (cat || it.row <= 0) }
    private fun start(a: Act, on: Piece? = null) { set(a); when (a) {
        Act.NAP -> { val soft = nests().filter { on == null || it.piece == on }; if (soft.isEmpty()) { set(Act.IDLE); return }; plan = soft[rnd.nextInt(soft.size)]; long = 22f + 20f * rnd.nextFloat() }
        Act.WINDOW -> long = 14f + 10f * rnd.nextFloat()
        Act.LOOKOUT -> goal(HouseTrail.GROUND, Room.VERANDA.x - 0.05f, own, 180f)
        Act.DRINK -> goal(HouseTrail.GROUND, bowlX, bowlZ + DRINK * scale, 180f)
        Act.STROLL -> { val f = h.focus; val some = Room.entries.filter { it != Room.STAND && it != Room.PAD && (cat || it.row <= 0) && it != room }; stroll(if (visits(f) && rnd.nextFloat() < 0.6f) Room.entries[f] else some[rnd.nextInt(some.size)]) }
        else -> Unit } }
    /** Pour les essais : fais ceci (là). */
    fun ask(name: String, on: Piece? = null, room: Room? = null) { start(Act.valueOf(name), on); room?.let { stroll(it) } }
    private fun playable(r: Room) = r != Room.POOL && r != Room.STAND && r != Room.GARAGE && r != Room.CABIN && r != Room.PAD
    private fun stroll(r: Room) { val l = when (r.row) { -1 -> HouseTrail.CELLAR; 0 -> HouseTrail.GROUND; 1 -> HouseTrail.UP; else -> HouseTrail.CABIN }; val side = if (rnd.nextBoolean()) 1f else -1f; var x = r.x + (if (r == Room.CABIN) 0.5f else 0.55f + 0.7f * rnd.nextFloat()) * side; if (r == Room.POOL) x = 9.5f + 0.5f * rnd.nextFloat()
        // pas là où la mascotte se tient
        if (h.home && h.here == r && abs(x - h.mx) < 0.7f) x = h.mx + (if (h.mx > r.x) -1.1f else 1.1f); goal(l, x, if (r == Room.CABIN) 0.72f else own) }

    private fun live(dt: Float) {
        val b = body; val n = nest
        // la mascotte veut s'y asseoir et il n'y a pas la place : il la lui laisse
        if (settled && n != null && n.piece != Piece.SOFA && n.piece != Piece.BED && n !== basket && h.wants() == n.piece && act != Act.IDLE) { set(Act.STROLL); stroll(room); }
        when (act) {
            Act.IDLE -> if (t > 0.3f) choose()
            Act.STROLL -> if (travel(dt)) { set(Act.SIT); long = 3.5f + 5f * rnd.nextFloat(); lean = (rnd.nextFloat() - 0.5f) * 70f; if (!cat && rnd.nextFloat() < 0.35f) HousePetSounds.sniff() }
            Act.SIT -> { rest(dt); if (t > long && heat < 0.05f) { if (rnd.nextFloat() < 0.30f && !settled) set(Act.STRETCH) else choose() } }
            Act.GREET -> greet(dt)
            Act.NAP -> nap(dt)
            Act.WINDOW -> if (settle(SILL, dt)) { b.sit = smooth(0.1f, 0.7f, t2(dt)); val a = time * 0.5f; see(SILL.x + 1.6f * sin(a), 1.9f + 0.25f * sin(a * 1.7f), -4f); b.look = 1f; b.earBack = 0f; b.tilt = 6f * sin(time * 0.4f); if (settledFor > long) { set(Act.IDLE) } }
            Act.LOOKOUT -> if (travel(dt)) { b.wantYaw = 180f; b.sit = 1f; val a = time * 0.42f; see(Room.VERANDA.x + 2.2f * sin(a), 1.3f + 0.4f * sin(a * 1.9f), -5f); b.look = 1f; if (step == 0) next(); if (t > 9f) { set(Act.IDLE) } } else t = 0f
            Act.DRINK -> if (step > 0 || travel(dt)) drink() else t = 0f
            Act.STRETCH -> { val k = bump(t, 2.2f); b.bow = 30f * k; b.nod = -16f * k; b.jaw = 0.8f * bump(t - 0.5f, 1.2f); b.squint = bump(t - 0.4f, 1.4f); if (t > 2.3f) { set(Act.SIT); long = 2f + 2f * rnd.nextFloat(); lean = body.yaw.coerceIn(-60f, 60f) } }
            Act.JOY -> { b.happy = 1f; b.jaw = 0.6f * bump(t, 1.6f); val u = t / 0.40f; if (u < 2f && !settled) { val s = sin(PI.toFloat() * (u - kotlin.math.floor(u))); b.hop = 0.10f * s; b.squash = 1f + 0.05f * s - 0.06f * (1f - s) * smooth(0f, 0.3f, u) }; if (t > 1.6f) { set(Act.SIT); long = 4f; lean = 10f } }
            Act.HOME -> when (step) { 9 -> { b.lie = 1f - smooth(0.5f, 1.1f, t); b.happy = 0.8f; if (t > 1.3f) { goal(basket.level, basket.fromX, own, 8f); next(1) } }     // il vient d'arriver : il se lève, sort du panier et fait fête
                1 -> if (travel(dt)) set(Act.JOY) else t = 0f
                else -> { goal(basket.level, basket.fromX, own, 8f, 1.4f); next(1) } }
            Act.BALL -> if (cat) pounce(dt) else fetch(dt)
            Act.BELLY -> belly(dt)
        }
    }
    private var lean = 0f; private var settledFor = 0f
    private fun t2(dt: Float): Float { if (step == 0) { next(); settledFor = 0f }; settledFor += dt; return settledFor }
    private fun bump(t: Float, len: Float) = smooth(0f, 0.35f, t) * (1f - smooth(len - 0.4f, len, t))

    /** Assis, tranquille : il regarde l'enfant, la mascotte, ou ce qui se passe. */
    private fun rest(dt: Float) {
        val b = body; if (!settled) b.wantYaw = lean; b.sit = smooth(0.15f, 0.8f, t); val k = ((time * 0.17f + (if (cat) 0f else 0.4f)) % 1f); if (k < 0.45f && with() && abs(h.mx - wx) < 3f) seeMascot() else if (k > 0.8f) see(wx + (if (cat) -2f else 2f), wy + 0.4f, wz + 1f); b.look = 1f; b.tilt = 9f * bump((time % 7f) - 3f, 1.8f)
        if (!cat) { b.jaw = 0.26f + 0.10f * sin(time * 8.5f); b.happy = 0.35f }
    }
    private fun greet(dt: Float) {
        val b = body; if (!joins()) { set(Act.IDLE); return }
        val l = when (h.here.row) { -1 -> HouseTrail.CELLAR; 0 -> HouseTrail.GROUND; 1 -> HouseTrail.UP; else -> HouseTrail.CABIN }
        when (step) {
            0 -> { val r = h.here; val lo = max(r.x - r.hw + 0.40f, HouseTrail.LEVELS[l].lo); val hi = min(r.x + r.hw - 0.40f, HouseTrail.LEVELS[l].hi); var side = if (level != l) (if (h.mx > r.x) -1f else 1f) else if (wx < h.mx) -1f else 1f; if (h.mx + side * 0.72f !in lo..hi) side = -side
                val x = (h.mx + side * 0.72f).coerceIn(lo, hi); if (goLevel != l || abs(x - goX) > 0.12f) goal(l, x, if (l == HouseTrail.CABIN) 0.66f else own - 0.06f, speed = if (cat) 1f else 1.25f); goYaw = -90f * side + side * 38f; b.happy = 0.5f; if (travel(dt)) { next(); h.met(this); if (cat) HousePetSounds.hello(true) else HousePetSounds.bark(true) } }
            1 -> { if (abs(h.mx - wx) > 1.15f) { if (rnd.nextFloat() < 0.6f && t < 12f) { step = 0 } else set(Act.IDLE); return }
                seeMascot(); b.look = 1f; b.happy = if (cat) 0.5f else 1f; b.sit = smooth(if (cat) 0.8f else 1.6f, if (cat) 1.4f else 2.2f, t); b.squint = if (cat) bump(t - 1.2f, 2f) else 0f; b.tilt = 12f * bump(t - 0.4f, 2.4f) * sign(h.mx - wx); if (!cat) b.jaw = 0.5f * bump(t, 3.5f); if (t > 4.5f) { if (rnd.nextFloat() < 0.5f && playable(h.here)) set(Act.BALL) else { set(Act.SIT); long = 4f + 4f * rnd.nextFloat(); lean = body.yaw.coerceIn(-60f, 60f) } } }
        }
    }
    private fun nap(dt: Float) {
        if (!settled && !free(plan) && air < 0f) { set(Act.IDLE); return }; if (!settle(plan, dt)) return
        val b = body; val s = t2(dt); b.lie = smooth(0.5f, 1.4f, s); val awake = if (touched < 3f) 1f - smooth(2f, 3f, touched) else 0f; b.drowsy = smooth(2.2f, 4.5f, s) * (1f - smooth(long - 1.2f, long, s)) * (1f - 0.85f * awake); b.look = (1f - b.drowsy) * 0.8f; if (s in 1.6f..2.6f) b.jaw = 0.8f * bump(s - 1.6f, 1f)
        if (s > long + 0.8f) { b.lie = 1f - smooth(long + 0.8f, long + 1.6f, s) }; if (s > long + 1.8f && heat < 0.05f) { val l = plan; goal(l.level, l.fromX + (if (rnd.nextBoolean()) 0.5f else -0.5f), own); set(Act.STROLL) }
    }
    private fun drink() {
        val b = body; if (step == 0) next(); b.wantYaw = 180f; val k = smooth(0f, 0.6f, t) * (1f - smooth(4.4f, 5f, t)); see(bowlX, 0.05f, bowlZ); b.look = 1f; b.bow = (if (cat) 15f else 17f) * k; b.crouch = 0.42f * k; b.nod = (if (cat) 20f else 18f) * k; b.jaw = k * (0.28f + 0.24f * sin(t * (if (cat) 21f else 15f)))
        if (k > 0.9f && rnd.nextFloat() < 0.10f) h.bit(ToySprites.BLUR, bowlX + h.r1() * 0.03f, 0.10f, bowlZ + 0.02f, h.r1() * 0.12f, 0.32f, 0.1f, 0.28f, 0.007f, 0xE2F6FF, 0.8f, pull = 3f)
        if (t > 5.2f) { set(Act.SIT); long = 2.5f; lean = 160f * (if (rnd.nextBoolean()) 1f else -1f) * 0.2f }
    }

    // ------------------------------------------------------------------------------------------ jouer
    val ball = Ball(); private var bx = 0f; private var way = 1f; private var turns = 0; private var ax = 0f; private var ay = 0f; private var az = 0f; private var tossed = false
    private fun toy(dt: Float) {
        if (ball.size <= 0f) return; if (act != Act.BALL) { ball.held = false; ball.size = max(0f, ball.size - dt * 1.8f) }
        ball.update(dt)
        // elle ne roule ni sous les meubles ni hors de la maison
        if (!ball.held) { val z = ball.z.coerceIn(0.46f / scale, 1.13f / scale); if (z != ball.z) { ball.z = z; ball.vz = 0f } }
    }
    /** Le milieu de la balle, dans la maison. */
    fun ballAt(o: FloatArray) { o[0] = ball.x * scale; o[1] = HouseTrail.LEVELS[level].y + (if (ball.held) ground else rug(h, level, ball.x * scale, ball.z * scale)) + (ball.y - Ball.RADIUS * (1f - ball.size)) * scale; o[2] = ball.z * scale }
    private fun span(r: Room): FloatArray { val l = HouseTrail.LEVELS[level]; return floatArrayOf(max(l.lo + 0.15f, r.x - r.hw + 0.55f), min(l.hi - 0.15f, r.x + r.hw - 0.55f)) }
    private fun toBall() = atan2(ball.x - body.x, ball.z - body.z) / RAD
    private fun seeBall() { body.lookX = ball.x; body.lookY = ball.y; body.lookZ = ball.z; body.look = 1f }

    /** La pièce où la partie a commencé : si la mascotte la quitte, on arrête là. */
    private var field = Room.LIVING
    /** Le chien : la mascotte lance la balle, il la rapporte. */
    private fun fetch(dt: Float) {
        val b = body; val r = h.here; if (!h.home || r.row > 0 || !playable(r) || HouseTrail.LEVELS[level].row != r.row && step > 0 || step > 0 && r != field) { set(Act.IDLE); return }; b.happy = 1f; val e = span(r)
        when (step) {
            0 -> { way = if (h.mx > r.x) -1f else 1f; bx = if (way < 0f) e[0] + 0.1f else e[1] - 0.1f; val x = h.mx + way * 0.80f; val l = if (r.row < 0) HouseTrail.CELLAR else HouseTrail.GROUND; if (goLevel != l || abs(goX - x) > 0.15f) goal(l, x, own, -90f * way, 1.3f); if (t > 40f) set(Act.IDLE) else if (travel(dt)) { turns = 0; field = r; next() } }
            1 -> { b.wantYaw = -90f * way; seeMascot(); b.look = 1f; b.bow = 24f * smooth(0f, 0.3f, t); b.jaw = 0.5f; if (t > 0.6f && !tossed) { tossed = true; h.throwing(way) }
                if (t > 1.15f) { tossed = false; ball.toss((h.mx + way * 0.36f) / scale, (h.my - HouseTrail.LEVELS[level].y + 0.55f) / scale, (h.mz + 0.10f) / scale, bx / scale, own / scale, 0.95f); next() } }
            2 -> { seeBall(); b.jaw = 0.25f; b.dash = 2.4f; if (t < 0.30f) b.wantYaw = 90f * way else { val gap = GRAB * scale; val x = ball.x * scale - way * gap; if ((x - wx) * way < 0.05f && !ball.rolling && abs(b.speed) < 0.2f || t > 8f) next() else if (!walk(x, ball.z * scale, 2.15f, dt)) { ball.x.let { q -> ball.x = q.coerceIn((e[0] - 0.2f) / scale, (e[1] + 0.2f) / scale) }; seeBall() } } }
            3 -> { seeBall(); b.wantYaw = toBall(); val k = smooth(0f, 0.40f, t); b.bow = 22f * k; b.nod = 20f * k; b.crouch = 0.6f * k; b.jaw = 0.75f * smooth(0.1f, 0.35f, t); if (t > 0.42f) { ax = ball.x; ay = ball.y; az = ball.z; ball.held = true; next() } }
            4 -> { carry(smooth(0f, 0.16f, t)); if (t > 0.25f) { val x = h.mx + way * 0.74f; if (walk(x, own, 1.7f, dt) || t > 9f) next() }; b.jaw = 0.62f }
            5 -> { carry(1f); b.wantYaw = -90f * way; b.turnMax = 200f; if (abs(wrap(b.wantYaw - b.yaw)) < 12f && t > 0.25f || t > 2.5f) next() }
            6 -> { val k = smooth(0f, 0.3f, t); seeMascot(); if (t < 0.32f) { carry(1f); b.nod = 26f * k; b.bow = 12f * k } else { if (ball.held) { ball.held = false; val q = h.mx + way * 0.10f - ball.x * scale; ball.vx = q / scale / 0.42f; ball.vz = (h.mz + 0.18f - ball.z * scale) / scale / 0.42f; ball.vy = 2.6f }; if (t > 0.66f) { ball.vx = 0f; ball.vz = 0f; ball.size = max(0f, ball.size - dt * 5f) }; b.sit = smooth(0.4f, 0.7f, t); b.jaw = 0.45f }
                if (t > 1.7f) { turns++; if (turns < 2 + (if (rnd.nextFloat() < 0.4f) 1 else 0)) { next(1) } else { h.met(this); HousePetSounds.bark(true); set(Act.SIT); long = 4f; lean = -50f * way } } }
        }
    }
    private fun carry(k: Float) { val s = sin(body.yaw * RAD); val c = cos(body.yaw * RAD); val p = body.snout; val x = p[0] + s * 0.035f; val y = p[1] - 0.075f; val z = p[2] + c * 0.035f; ball.x = ax + (x - ax) * k; ball.y = ay + (y - ay) * k; ball.z = az + (z - az) * k }

    /** Le chat : une pelote roule, il la guette, remue l'arrière-train et bondit. */
    private fun pounce(dt: Float) {
        val b = body; val r = room; val e = span(r); if (!playable(r)) { set(Act.IDLE); return }
        when (step) {
            0 -> { if (settled) { travel(dt); return }; way = if (wx > r.x) -1f else 1f; turns = 0; val x = (wx).coerceIn(e[0], e[1]); if (abs(goX - x) > 0.3f || goLevel != level) goal(level, x, own); if (abs(wz - own) > 0.10f) { goal(level, x + way * 0.2f, own); if (!walk(goX, own, 1.1f, dt)) return }
                val to = (x + way * 1.05f); val from = to + way * 0.75f; ball.toss(from / scale, Ball.RADIUS + 0.02f, own / scale, to / scale, own / scale, 1f); ball.vy = 0f; ball.vx *= 1.5f; next() }
            1 -> { seeBall(); b.crouch = 0.4f * smooth(0.2f, 0.6f, t); b.wantYaw = toBall(); if (t > 1.1f) next() }
            2 -> { seeBall(); b.crouch = 0.85f; b.earBack = 0.35f; val d = abs(ball.x - b.x); if (d < 1.30f || t > 3.5f) next() else { walk(ball.x * scale, own, 0.55f, dt); b.crouch = 0.85f; seeBall() } }
            3 -> { seeBall(); b.crouch = 1f; b.earBack = 0.35f; b.nod = 5f; b.lean = 6f * sin(t * 15f) * smooth(0.15f, 0.4f, t); b.wantYaw = toBall(); if (t > 1.15f) { ax = b.x; az = b.z; val d = (abs(ball.x - ax) - 0.50f).coerceIn(0.1f, 1.3f); ay = ax + sign(ball.x - ax) * d; if (!blocked(level, ay * scale, b.z * scale, dt)) next() } }
            4 -> { seeBall(); val u = min(1f, t / 0.46f); b.loose = smooth(0f, 0.18f, u) * (1f - 0.6f * smooth(0.85f, 1f, u)); b.leap = sin(PI.toFloat() * u).coerceAtLeast(0f); b.hop = 0.34f * 4f * u * (1f - u); b.tip = -24f * cos(PI.toFloat() * u) * sin(PI.toFloat() * u).coerceAtLeast(0f); b.x = ax + (ay - ax) * u; b.wantYaw = b.yaw; b.crouch = 1f - smooth(0f, 0.3f, u) + 0.5f * smooth(0.8f, 1f, u)
                if (u >= 1f) { landed = 0f; turns++; val w = sign(ball.x - b.x); ball.vx = w * (if (turns < 3) 2.6f else 0.1f); if (ball.x * scale + w * 0.7f !in e[0]..e[1]) ball.vx = -w * 1.9f; next() } }
            5 -> { seeBall(); b.crouch = 0.6f; b.wantYaw = toBall(); b.nod = 10f * bump(t, 0.7f); ball.x = ball.x.coerceIn((e[0] - 0.25f) / scale, (e[1] + 0.25f) / scale); if (t > 0.9f) next(if (turns < 3) 2 else 6) }
            6 -> { seeBall(); b.lie = smooth(0f, 0.6f, t) * (1f - smooth(2.6f, 3.1f, t)); b.squint = smooth(0.8f, 1.2f, t) * (1f - smooth(2.3f, 2.6f, t)); if (t > 3.2f) set(Act.STRETCH) }
        }
    }
    val rolls get() = if (act == Act.BALL && step > 0 || ball.size > 0f) ball else null

    // ------------------------------------------------------------------------------------------ la main de l'enfant
    private var heat = 0f; private var touched = 99f; private var side = 1f
    private val o = FloatArray(3)
    fun hit(x: Float, y: Float): Boolean {
        val g = h.g; M4.point(frame, body.belly[0] * scale, body.belly[1] * scale, body.belly[2] * scale, v3); val k = g.project(v3[0], v3[1], v3[2], o); val ax = o[0]; val ay = o[1]
        M4.point(frame, body.snout[0] * scale, (body.snout[1] + 0.06f) * scale, body.snout[2] * scale, v3); g.project(v3[0], v3[1], v3[2], o)
        // le corps est un boudin, du ventre au museau : le doigt a droit à un peu de marge
        val px = (x - ax) * h.shape; val py = y - ay; val qx = (o[0] - ax) * h.shape; val qy = o[1] - ay; val u = ((px * qx + py * qy) / max(1e-6f, qx * qx + qy * qy)).coerceIn(-0.35f, 1f); return hypot(px - qx * u, py - qy * u) < k * (if (cat) 0.17f else 0.20f)
    }
    /** Le doigt vient de se poser : il s'arrête et se tourne vers l'enfant. */
    fun touch() {
        touched = 0f; heat = min(1f, heat + 0.30f); h.hearts(this, 1); if (cat) HousePetSounds.hello(true) else HousePetSounds.bark(false)
        if (climb != null || air >= 0f || wind >= 0f || settled || act == Act.BELLY || act == Act.JOY || act == Act.BALL && !cat && step > 0) return
        if (act != Act.SIT) set(Act.SIT) else t = max(t, 0.8f); long = 5f; lean = (body.yaw).coerceIn(-40f, 40f)
    }
    /** Il le caresse : [amount], de 0 à 1 par largeur d'écran ; [to] : de quel côté va le doigt. */
    fun stroke(amount: Float, to: Float) { heat = min(1f, heat + amount * 3.2f); touched = min(touched, 1.2f); if (abs(to) > 0.0005f) side += (sign(to) - side) * 0.12f; loved += amount; if (loved > 0.45f) { loved = 0f; h.hearts(this, 1); if (cat) HousePetSounds.purr() else HousePetSounds.pant() } }
    private var loved = 0f; private var held = 0f
    private fun petted() {
        val k = smooth(0.05f, 0.5f, heat); if (k <= 0f || climb != null || air >= 0f || act == Act.BALL) { held = 0f; return }
        val b = body; b.happy = max(b.happy, k * (if (cat) 0.55f else 1f)); b.squint = max(b.squint, smooth(0.35f, 0.75f, heat)); b.tilt += side * 13f * k; b.lean += -side * 5f * k; b.nod += (if (b.drowsy > 0.5f) 0f else -7f) * k; b.jaw *= 1f - 0.7f * k; if (cat) b.earBack = 0.3f * k
        held = if (heat > 0.8f) held + 1f / 60f else 0f; if (!cat && act == Act.SIT && !settled && held > 1.6f && level != HouseTrail.EAVE) { set(Act.BELLY); held = 0f; way = if (wx > room.x) -1f else 1f }
    }
    /** Le chien adore ça : il roule sur le dos, le ventre à l'air. */
    private var was = 0f
    private fun belly(dt: Float) {
        val b = body; b.happy = 1f; b.wantYaw = 35f * way; fun drift(k: Float) { val d = -way * (k - was) * 0.40f; was = k; b.x += cos(b.yaw * RAD) * d; b.z -= sin(b.yaw * RAD) * d }
        when (step) {
            0 -> { was = 0f; b.crouch = smooth(0f, 0.4f, t); if (abs(wrap(b.wantYaw - b.yaw)) < 8f && t > 0.4f || t > 1.5f) next() }
            1 -> { b.wantYaw = b.yaw; b.loose = smooth(0f, 0.35f, t); b.curl = smooth(0f, 0.4f, t); b.crouch = 1f - smooth(0.1f, 0.5f, t); val k = smooth(0.15f, 1.15f, t); b.roll3 = way * 165f * k; drift(k); b.nod = 24f * k; if (t > 1.2f) next() }
            2 -> { b.wantYaw = b.yaw; b.loose = 1f; b.curl = 1f; b.roll3 = way * (165f + 12f * sin(t * 4.6f)); b.nod = 24f; b.jaw = 0.35f; if (t > 2.6f && heat < 0.3f || t > 9f) next() }
            3 -> { b.wantYaw = b.yaw; val k = smooth(0f, 0.95f, t); b.loose = 1f - smooth(0.80f, 1.15f, t); b.curl = 1f - smooth(0.6f, 1.05f, t); b.roll3 = way * 165f * (1f - k); drift(1f - k); b.nod = 24f * (1f - k); if (t > 1.2f) next() }
            4 -> { b.shake = bump(t, 0.9f); if (t > 1f) { set(Act.SIT); long = 4f; lean = 20f * way } }
        }
    }
    /** On a touché son panier : il y vient. */
    fun call() { if (climb == null && air < 0f && wind < 0f) set(Act.HOME) }

    fun shadow(s: ToySink) {
        if (climb != null) return; val lift = if (air >= 0f) 0.5f else 1f; val y = if (settled) wy else HouseTrail.LEVELS[level].y + rug(h, level, wx, wz); val f = atan2(frame[8], frame[10]) + body.yaw * RAD
        s.program(ToySink.DECAL); s.mat("uVP", h.g.vp); h.g.decal(s, wx, y + 0.006f, wz, 0.10f * scale / 0.4f, 0.20f * scale / 0.4f, 0.07f, 0.10f, 0x3A2440, (if (settled) 0.30f else 0.40f) * lift, yaw = f)
    }

    init { body.under = { x, z -> if (settled || climb != null || air >= 0f) 0f else (rug(h, level, x * scale, z * scale) - ground) / scale }; put(HouseTrail.GROUND, if (cat) 2.70f else -1.55f, own, if (cat) 25f else 75f); act = Act.SIT; long = if (cat) 5f else 1.2f }

    companion object {
        /** Le panier et la gamelle, de part et d'autre du milieu du meuble. */
        const val HOME_X = -0.13f; const val BOWL_X = 0.37f; const val BOWL_Z = 0.12f; private const val DRINK = 0.70f; private const val HAMMOCK_Y = 0.51f; private const val GRAB = 0.80f
        private val SOFA = Nest(Piece.SOFA, HouseTrail.GROUND, 1.82f, 0.26f, 1.82f, 0.535f, -0.60f, -14f, true)
        /** Sur le dossier, devant la fenêtre du salon. */
        private val SILL = Nest(Piece.SOFA, HouseTrail.GROUND, 1.82f, 0.26f, 1.74f, 0.875f, -0.955f, -90f, via = SOFA)
        private val BED = Nest(Piece.BED, HouseTrail.UP, -2.66f, 0.26f, -2.68f, 0.485f, -0.60f, -90f, true)
        private val HAMMOCK = Nest(Piece.HAMMOCK, HouseTrail.GROUND, 7.12f, 0.24f, 7.20f, HAMMOCK_Y, -0.60f, 90f)
        private val CUSHIONS = Nest(Piece.CUSHIONS, HouseTrail.CABIN, -0.86f, 0.62f, -0.92f, 0.170f, -0.16f, 90f)
        /** L'épaisseur du tapis, là. */
        fun rug(h: HouseScene, level: Int, x: Float, z: Float): Float = when (level) {
            HouseTrail.GROUND -> if (h.thing(Piece.RUG).hue >= 0) 0.040f * (1f - smooth(0.74f, 0.84f, hypot(x - 1.60f, z - 0.40f))) else 0f
            HouseTrail.UP -> if (h.thing(Piece.MAT).hue >= 0) 0.040f * (1f - smooth(0.50f, 0.60f, abs(x - 1.40f))) * (1f - smooth(0.26f, 0.36f, abs(z - 0.46f))) else 0f
            else -> 0f
        }
    }
}
