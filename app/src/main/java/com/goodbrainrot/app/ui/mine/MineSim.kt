package com.goodbrainrot.app.ui.mine

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Un bloc vivant : où il est, ce qu'il lui reste de solidité. */
internal class Block(val spot: Spot, val x: Float, val z: Float, val look: Int, val yaw: Float, val size: Float, val shade: Float) {
    var level = spot.level; var y = level * MinePlan.STEP; var vy = 0f; val full = spot.rock.hp; var hp = full; var alive = true
    /** Éclat du dernier coup, et tremblement. */
    var flash = 0f; var shake = 0f; var fuse = -1f
    val crack get() = (1f - hp / full).coerceIn(0f, 1f)
    /** Ce qu'on voit de ses fentes : déjà un peu fendu au départ, c'est ce qui dit « ça se casse » (la roche des murs, elle, est lisse). */
    val seam get() = SEAM + (1f - SEAM) * crack
    companion object { const val SEAM = 0.20f }
}
/** Un morceau tombé d'un bloc : il saute, se pose, puis file dans le wagonnet. */
internal class Piece {
    var state = NONE; var kind = 0; var look = 0; var tint = 0f; var x = 0f; var y = 0f; var z = 0f; var vx = 0f; var vy = 0f; var vz = 0f; var size = 0f; var t = 0f; var spin = 0f; var ang = 0f; var slot = 0; var fx = 0f; var fy = 0f; var fz = 0f
    companion object { const val NONE = 0; const val FLY = 1; const val REST = 2; const val GO = 3; const val IN = 4; const val POUR = 5; const val STONE = 0; const val GEM = 1; const val GOLD = 2; const val JEWEL = 3 }
}
/** Ce qui vient d'être découvert et se montre un instant : coffre, fossile ou os. */
internal class Find(val hide: Int, val what: Int, val x: Float, val z: Float) { var t = 0f; var given = 0 }
internal class MineEvent(val type: Int, val a: Int, val x: Float, val z: Float) { companion object { const val HIT = 0; const val BREAK = 1; const val STREAK = 2; const val LOAD = 3; const val LEAVE = 4; const val TIP = 5; const val FOUND = 6; const val CHEST = 7; const val CLEAR = 8; const val OPEN = 9; const val DONE = 10; const val DROP = 11; const val BACK = 12; const val JEWEL = 13; /** L'outil bute sur ce qui ne se casse pas : la roche des murs (0) ou la porte fermée (1). */ const val KNOCK = 14 } }

// ===========================================================================
// « Mine de rien » — le jeu, sans dessin ni Android : le mineur va vers le doigt et casse ce qu'il touche ; les morceaux partent dans
// le wagonnet, qui va se vider quand il est plein ; quand tout est cassé, le passage s'ouvre. Rien ne se perd, rien ne bloque.
// ===========================================================================
internal class MineSim(val plan: MinePlan, val tool: Int, seed: Int = 1) {
    companion object {
        /** Force, largeur du geste et rayon du mineur, outil par outil. */
        val POWER = floatArrayOf(1f, 1.45f, 1.95f, 2.6f, 3.4f); val WIDE = floatArrayOf(0.30f, 0.30f, 0.62f, 0.55f, 1f); val BODY = floatArrayOf(0.36f, 0.36f, 0.36f, 0.38f, 0.52f); val SPEED = floatArrayOf(3.3f, 3.4f, 3.5f, 3.6f, 3.9f)
        /** Longueur de l'outil devant lui : il s'arrête à cette distance du bloc qu'il attaque. */
        /** La foreuse : son tambour, devant elle, compte aussi pour garder ses distances avec le wagonnet (avance, rayon ; rayon du wagonnet). */
        const val DRUM = 0.95f; const val DRUM_R = 0.52f; const val HULL_R = 0.64f; const val CART_R = 0.46f; const val CART_L = 0.40f
        val FRONT = floatArrayOf(0.42f, 0.48f, 0.50f, 0.52f, 0.70f)
        /** Casses d'affilée pour passer à deux, trois, quatre et cinq fois les points. */
        val STEPS = intArrayOf(4, 9, 16, 26)
        /** À cette distance des rails, le wagonnet passe à côté du mineur. */
        private const val PASS = 0.72f; private const val CLEARANCE = 1.10f
        const val HOLD = 2.6f; const val PIECES = 280; const val REACH = 0.15f
        const val FOLLOW = 0; const val LEAVE = 1; const val TIPPING = 2; const val BACK = 3
        /** Places dans la caisse du wagonnet (x, y, z). */
        fun slot(i: Int, o: FloatArray) { val l = i / 9; val k = i % 9; o[0] = ((k % 3) - 1) * (0.20f - 0.025f * l) + 0.05f * sin(i * 2.4f); o[2] = ((k / 3) - 1) * (0.34f - 0.05f * l) + 0.06f * cos(i * 1.7f); o[1] = 0.14f + 0.135f * l + 0.03f * sin(i * 3.1f) }
    }
    private val rnd = Random(seed * 13 + plan.depth)
    val blocks: List<Block> = plan.spots.map { s ->
        var bx = plan.x(s.i) + (rnd.nextFloat() - 0.5f) * 0.14f; var bz = plan.z(s.j) + (rnd.nextFloat() - 0.5f) * 0.14f; var small = 1f
        // au bord des rails : un peu plus petit et décalé, pour que le wagonnet passe sans toucher la pierre
        for (n in 0 until 3) { var qx = 0f; var qz = 0f; var q = 1e9f; for (i in 0 until plan.rail.size / 2) { val dx = bx - plan.rail[2 * i]; val dz = bz - plan.rail[2 * i + 1]; val d = sqrt(dx * dx + dz * dz); if (d < q) { q = d; qx = dx; qz = dz } }; if (q >= CLEARANCE || q < 1e-3f) break; small = 0.88f; val k = (CLEARANCE - q) / q; bx += qx * k; bz += qz * k }
        Block(s, bx, bz, rnd.nextInt(100), rnd.nextFloat() * 6.283f, (0.97f + 0.11f * rnd.nextFloat()) * small, rnd.nextFloat())
    }
    private val cell = Array(plan.w * plan.h) { k -> blocks.filter { it.spot.i == k % plan.w && it.spot.j == k / plan.w }.sortedBy { it.level } }
    var left = blocks.size; private set
    val total = blocks.size

    // ---- le mineur
    var x = plan.startX; var z = plan.startZ; var yaw = Math.PI.toFloat(); var speed = 0f; var walk = 0f; var working = 0f; var workT = 0f
    var tx = x; var tz = z; var going = false; var idle = 0f
    val body = BODY[tool]; private val front = FRONT[tool]; private val rig = tool == 4
    /** Le doigt montre un point du sol ; le mineur y va même une fois le doigt levé. */
    fun goTo(ax: Float, az: Float) { if (abs(ax - tx) + abs(az - tz) > 0.9f) knocks = 0; tx = ax; tz = az; going = true; idle = 0f }
    fun halt() { going = false }

    // ---- suite de casses, points
    var streak = 0; private set; var hold = 0f; private set; var score = 0; private set
    val times: Int get() { var m = 1; for (s in STEPS) if (streak >= s) m++; return m }
    var broken = 0; private set

    // ---- morceaux, trouvailles
    val pieces = Array(PIECES) { Piece() }; val finds = ArrayList<Find>()
    // ---- wagonnet
    val room = 18 + 4 * min(tool, 3); var load = 0; private set; private var coming = 0
    var cart = plan.railLen * 0.5f; var cartV = 0f; var cartState = FOLLOW; private set; var tilt = 0f; private set; var tipT = 0f; private set
    /** Bout des rails où il va se vider : -1 ouest, 1 est. */
    var side = 1; private set; var bump = 0f; private set; private val p4 = FloatArray(4); private val p5 = FloatArray(4); private val s3 = FloatArray(3)
    val cartX: Float get() { plan.railAt(cart, p4); return p4[0] }; val cartZ: Float get() { plan.railAt(cart, p4); return p4[1] }

    // ---- la sortie
    var clear = false; private set; var clearT = 0f; private set; var opened = false; private set; var done = false; private set
    /** Secondes depuis que la porte s'est ouverte ; négatif tant qu'elle est fermée. */
    var openT = -1f; private set
    val exitX = plan.x(plan.exitI); val exitZ = plan.z(plan.exitJ)

    private val news = ArrayDeque<MineEvent>()
    fun poll(): MineEvent? = news.removeFirstOrNull()
    private fun tell(type: Int, a: Int = 0, ax: Float = x, az: Float = z) { if (news.size < 200) news.add(MineEvent(type, a, ax, az)) }
    /** Le bloc à montrer quand l'enfant ne sait plus où aller. */
    var hint: Block? = null; private set; private var hintT = 0f

    init { cart = near(x, z).coerceIn(1.3f, plan.railLen - 1.3f); cart = away(cart) }

    fun step(dt: Float) {
        if (done) return
        idle += dt; for (b in blocks) { if (b.flash > 0f) b.flash = max(0f, b.flash - dt * 5f); if (b.shake > 0f) b.shake = max(0f, b.shake - dt * 4f); fall(b, dt); if (b.fuse >= 0f && b.alive) { b.fuse -= dt; if (b.fuse < 0f) smash(b) } }
        if (hold > 0f && working <= 0f) { hold -= dt; if (hold <= 0f) { streak = 0; hold = 0f } }
        move(dt); drops(dt); haul(dt); shown(dt)
        if (left == 0 && !clear) { clear = true; clearT = 0f; score += 200 * (plan.depth + 1); tell(MineEvent.CLEAR) }
        if (clear) { clearT += dt; if (opened) openT += dt; if (clearT > 0.9f && !opened) { opened = true; openT = 0f; tell(MineEvent.OPEN, 0, exitX, exitZ) }; if (opened && z < exitZ - 0.35f && abs(x - exitX) < 0.9f) finish() }
        hintT -= dt; if (hintT <= 0f) { hintT = 0.5f; hint = if (left in 1..4 || idle > 4f) closest() else null }
    }
    private fun finish() { done = true; for (p in pieces) if (p.state != Piece.NONE && p.state != Piece.POUR) score += 5; tell(MineEvent.DONE) }

    /** Le bloc du bas le plus proche du mineur. */
    fun closest(): Block? { var b: Block? = null; var bd = 1e9f; for (q in blocks) if (q.alive && q.level == 0) { val d = (q.x - x) * (q.x - x) + (q.z - z) * (q.z - z); if (d < bd) { bd = d; b = q } }; return b }
    private fun fall(b: Block, dt: Float) { if (!b.alive) return; val g = b.level * MinePlan.STEP; if (b.y > g) { b.vy -= 16f * dt; b.y += b.vy * dt; if (b.y <= g) { b.y = g; val v = b.vy; b.vy = 0f; b.shake = 1f; if (v < -2f) tell(MineEvent.DROP, 0, b.x, b.z) } } }

    // ------------------------------------------------------------------ marcher et casser
    private fun move(dt: Float) {
        // une fois le passage ouvert, il y va de lui-même si personne ne le guide
        if (opened && idle > 2.2f) { val w = way(x, z); tx = w.first; tz = w.second; going = true }
        // un mur le sépare du doigt : il fait le tour
        var ax = tx; var az = tz; if (detour > 0f && going) { detour -= dt; val g = cellNear(tx, tz); if (g != plan.row(z) * plan.w + plan.col(x)) { val w = way(x, z, g); ax = w.first; az = w.second } }
        var dx = ax - x; var dz = az - z; val d = sqrt(dx * dx + dz * dz); var want = 0f
        if (going && d > 0.10f) { dx /= d; dz /= d; want = SPEED[tool] * min(1f, 0.35f + d / 0.7f) } else { going = going && d > 0.10f; dx = sin(yaw); dz = cos(yaw) }
        working = 0f; var first: Block? = null; var fa = 0.30f
        if (want > 0f) {
            val i0 = plan.col(x); val j0 = plan.row(z)
            for (j in j0 - 2..j0 + 2) for (i in i0 - 2..i0 + 2) {
                if (i !in 0 until plan.w || j !in 0 until plan.h) continue; val b = cell[j * plan.w + i].firstOrNull { it.alive } ?: continue; if (b.fuse >= 0f) continue
                val bx = b.x - x; val bz = b.z - z; val l = sqrt(bx * bx + bz * bz).coerceAtLeast(1e-3f); if (l > body + 0.60f * b.size + front + REACH) continue; val a = (bx * dx + bz * dz) / l; if (a > fa) { fa = a; first = b }
            }
            first?.let { f ->
                working = 1f; workT += dt; hit(f, POWER[tool] * dt)
                for (j in j0 - 2..j0 + 2) for (i in i0 - 2..i0 + 2) { if (i !in 0 until plan.w || j !in 0 until plan.h) continue; val b = cell[j * plan.w + i].firstOrNull { it.alive } ?: continue; if (b === f || b.fuse >= 0f) continue; val bx = b.x - x; val bz = b.z - z; val l = sqrt(bx * bx + bz * bz).coerceAtLeast(1e-3f); if (l < body + 0.60f * b.size + front + REACH && (bx * dx + bz * dz) / l > 0.25f) hit(b, POWER[tool] * dt * WIDE[tool]) }
            }
        }
        if (first == null) workT = max(0f, workT - dt * 3f)
        // il se tourne vers ce qu'il fait
        val f = first; val face = if (f != null) atan2(f.x - x, f.z - z) else atan2(dx, dz); if (want > 0f) { var e = face - yaw; while (e > 3.1416f) e -= 6.2832f; while (e < -3.1416f) e += 6.2832f; val old = yaw; val was = if (rig) space(cart) else 0f; yaw += e * (1f - exp(-dt * (if (rig) 9f else 13f))); if (rig && cartSeen > 0f && worse(was, space(cart))) { yaw = old; if (abs(e) > 0.15f) { held += dt; if (held > 0.35f) { held = 0f; hop() } } } else held = max(0f, held - dt) }
        // droit sur un bloc, il ne glisse pas à côté
        val k = if (f != null && fa > 0.72f) 0.30f else 1f; speed += (want * k - speed) * (1f - exp(-dt * 12f)); val ox = x; val oz = z; val was = if (rig) space(cart) else 0f; x += dx * speed * dt; z += dz * speed * dt
        wallX = 0f; wallZ = 0f; for (n in 0..3) solve(); if (rig && cartSeen > 0f && worse(was, space(cart))) { x = ox; z = oz }; val mx = x - ox; val mz = z - oz; walk += sqrt(mx * mx + mz * mz); butt(dt, first, dx, dz, sqrt(mx * mx + mz * mz))
        if (going && first == null && !opened && sqrt(mx * mx + mz * mz) < SPEED[tool] * dt * 0.30f) { stuck += dt; if (stuck > 0.22f) { stuck = 0f; detour = 1.4f; val s = near(x, z); if (cartState == FOLLOW && (if (rig) !room(cart, 0.30f) else (cartX - x) * (cartX - x) + (cartZ - z) * (cartZ - z) < (body + 1.0f) * (body + 1.0f)) && ++jam >= 2) { jam = 0; hop() } } } else stuck = max(0f, stuck - dt * 2f)
    }
    private var stuck = 0f; private var detour = 0f
    private var wallX = 0f; private var wallZ = 0f; private var wallDoor = false; private var knocks = 0; private var knockT = 0f; private var off = 0f
    /** Le doigt vise la roche lisse ou la porte fermée, et le mineur y est : l'outil bute net, il recule d'un rien. Trois fois, puis il attend. */
    private fun butt(dt: Float, first: Block?, dx: Float, dz: Float, moved: Float) {
        knockT -= dt; val l = sqrt(wallX * wallX + wallZ * wallZ); val on = l > 1e-4f && first == null && going && !passable(plan.col(tx), plan.row(tz)) && moved < SPEED[tool] * dt * 0.45f && (dx * wallX + dz * wallZ) / l < -0.55f
        if (!on) { off += dt; if (off > 0.5f) knocks = 0; return }
        off = 0f; if (knockT > 0f || knocks >= 3) return
        knocks++; knockT = 0.62f; val nx = wallX / l; val nz = wallZ / l; val ox = x; val oz = z; val was = space(cart); x += nx * 0.07f; z += nz * 0.07f; if (cartSeen > 0f && worse(was, space(cart))) { x = ox; z = oz }; speed = 0f; tell(MineEvent.KNOCK, if (wallDoor) 1 else 0, x - nx * body, z - nz * body)
    }
    /** Le wagonnet coincé par le mineur : il s'efface en douceur et reparaît de l'autre côté. */
    private var held = 0f; private var shut = 0f; private var jam = 0; private var hopT = 0f; private var moved = false
    /** Combien on voit le wagonnet et ce qu'il porte (1 : tout à fait). */
    var cartSeen = 1f; private set
    private fun hop() { if (hopT <= 0f && cartState != TIPPING) { hopT = 1f; moved = false } }
    private fun hopping(dt: Float) {
        if (hopT <= 0f || (!moved && coming > 0)) return
        cartV = 0f
        if (!moved) { cartSeen = max(0f, cartSeen - dt / 0.24f); if (cartSeen > 0f) return; moved = true
            if (cartState == LEAVE) { fun end(): Float { return if (side > 0) plan.railLen - 0.62f else 0.62f }; if (!clearAt(end(), 0f)) side = -side; cart = end() - side * 0.05f } else { cart = far(); cartState = FOLLOW } }
        else { if (rig && !room(cart, 0f)) { if (cartState == FOLLOW) cart = far(); return }; cartSeen = min(1f, cartSeen + dt / 0.24f); if (cartSeen >= 1f) hopT = 0f }
    }
    private fun clearAt(a: Float, gap: Float): Boolean { if (rig) return room(a, gap); plan.railAt(a, p5); val n = body + 0.90f + gap; return (p5[0] - x) * (p5[0] - x) + (p5[1] - z) * (p5[1] - z) > n * n }
    /** De l'autre côté du mineur, avec de la place ; à défaut, là où il y en a le plus. */
    private fun far(): Float {
        val lo = 1.25f; val hi = plan.railLen - 1.25f; val s = near(x, z); val k = if (cart >= s) -0.1f else 0.1f; var a = s.coerceIn(lo, hi); while (a in lo..hi) { if (clearAt(a, 0.45f)) return a; a += k }
        var b = lo; var bd = -1f; a = lo; while (a <= hi) { plan.railAt(a, p5); val d = (p5[0] - x) * (p5[0] - x) + (p5[1] - z) * (p5[1] - z); if (d > bd) { bd = d; b = a }; a += 0.1f }; return b
    }
    /** La case où l'on peut marcher la plus proche de ce point. */
    private fun cellNear(ax: Float, az: Float): Int { var b = 0; var bd = 1e9f; for (j in 0 until plan.h) for (i in 0 until plan.w) if (plan.inside(i, j) && plan.walkable(i, j)) { val d = (plan.x(i) - ax) * (plan.x(i) - ax) + (plan.z(j) - az) * (plan.z(j) - az); if (d < bd) { bd = d; b = j * plan.w + i } }; return b }
    private fun push(cx: Float, cz: Float, r: Float) { val dx = x - cx; val dz = z - cz; val d2 = dx * dx + dz * dz; if (d2 >= r * r) return; val d = sqrt(d2); if (d < 1e-4f) { z += r; return }; x += dx / d * (r - d); z += dz / d * (r - d) }
    fun passable(i: Int, j: Int) = plan.inside(i, j) || (opened && i == plan.exitI && j <= plan.exitJ)
    private fun solve() {
        val i0 = plan.col(x); val j0 = plan.row(z)
        if (cartSeen > 0.5f && (cartState != LEAVE || abs(cartV) < 1f)) { plan.railAt(cart, p4); for (s in -1..1) push(p4[0] + p4[2] * 0.38f * s, p4[1] + p4[3] * 0.38f * s, body + 0.42f); if (rig) for (s in -1..1) { val fx = sin(yaw) * DRUM; val fz = cos(yaw) * DRUM; val cx = p4[0] + p4[2] * CART_L * s; val cz = p4[1] + p4[3] * CART_L * s; push(cx, cz, HULL_R + CART_R); push(cx - fx, cz - fz, DRUM_R + CART_R) } }
        for (e in 0..1) push(plan.hopX[e], plan.hopZ[e], body + 0.66f)
        for (j in j0 - 2..j0 + 2) for (i in i0 - 2..i0 + 2) { if (i !in 0 until plan.w || j !in 0 until plan.h) continue; for (b in cell[j * plan.w + i]) if (b.alive && b.level == 0) { val bx = b.x - x; val bz = b.z - z; val l = sqrt(bx * bx + bz * bz).coerceAtLeast(1e-3f); push(b.x, b.z, body + 0.60f * b.size + front * (((bx * sin(yaw) + bz * cos(yaw)) / l - 0.45f) / 0.4f).coerceIn(0f, 1f)) } }
        // les murs : la case ne se traverse pas, ses coins sont ronds
        for (j in j0 - 1..j0 + 1) for (i in i0 - 1..i0 + 1) {
            if (passable(i, j)) continue; val h = MinePlan.C * 0.5f - 0.10f; val cx = plan.x(i); val cz = plan.z(j); val qx = x.coerceIn(cx - h, cx + h); val qz = z.coerceIn(cz - h, cz + h); val dx = x - qx; val dz = z - qz; val d = sqrt(dx * dx + dz * dz); val r = body * 0.92f; if (d < r) { wallX += dx; wallZ += dz; wallDoor = i == plan.exitI && j == plan.exitJ }
            if (d < 1e-4f) { if (abs(x - cx) > abs(z - cz)) x = cx + (h + r) * (if (x > cx) 1f else -1f) else z = cz + (h + r) * (if (z > cz) 1f else -1f) } else if (d < r) { x += dx / d * (r - d); z += dz / d * (r - d) }
        }
    }

    private fun hit(b: Block, dmg: Float) {
        val was = (b.crack * 4f).toInt(); b.hp -= dmg; b.shake = 1f; if (b.hp <= 0f) { smash(b); return }
        if ((b.crack * 4f).toInt() > was) { b.flash = 0.5f; tell(MineEvent.HIT, b.spot.rock.ordinal, b.x, b.z) }
    }
    private fun smash(b: Block) {
        if (!b.alive) return
        b.alive = false; b.fuse = -1f; left--; broken++; val was = times; streak++; hold = HOLD; val m = times; score += b.spot.rock.points * m
        for (o in cell[b.spot.j * plan.w + b.spot.i]) if (o.alive && o.level > b.level) { o.level--; o.vy = 0.6f }
        val n = when (b.spot.rock) { Rock.STONE -> 2; Rock.HARD -> 3; else -> 2 }; for (k in 0 until n) spawn(Piece.STONE, b, 0.17f + 0.09f * rnd.nextFloat()); if (b.spot.rock == Rock.VEIN) repeat(3) { spawn(Piece.GEM, b, 0.21f + 0.06f * rnd.nextFloat()) } else if (b.spot.rock == Rock.ORE) repeat(3) { spawn(Piece.GOLD, b, 0.20f + 0.06f * rnd.nextFloat()) }
        tell(MineEvent.BREAK, b.spot.rock.ordinal, b.x, b.z)
        if (b.spot.hide != Hide.NONE) { finds.add(Find(b.spot.hide, b.spot.what, b.x, b.z)); score += intArrayOf(0, 150, 300, 500)[b.spot.hide]; tell(MineEvent.FOUND, b.spot.hide * 100 + b.spot.what, b.x, b.z) }
        // la suite monte : une onde fend tout autour, et peut en faire sauter d'autres
        if (m > was) { tell(MineEvent.STREAK, m, b.x, b.z); shock(b, 1.9f + 0.35f * m, 0.42f) } else if (m >= 4) shock(b, 1.55f, 0.22f)
    }
    private fun shock(b: Block, r: Float, part: Float) { for (o in blocks) if (o.alive && o !== b && o.fuse < 0f) { val d = sqrt((o.x - b.x) * (o.x - b.x) + (o.z - b.z) * (o.z - b.z)); if (d < r) { o.hp -= o.full * part; o.shake = 1f; o.flash = 0.6f; if (o.hp <= 0f) { o.hp = 0.01f; o.fuse = 0.10f + 0.10f * d } } } }

    // ------------------------------------------------------------------ morceaux
    private var nextP = 0
    private fun piece(): Piece? { for (k in 0 until PIECES) { nextP = (nextP + 1) % PIECES; if (pieces[nextP].state == Piece.NONE) return pieces[nextP] }; return null }
    private fun spawn(kind: Int, b: Block, size: Float) = spawn(kind, b.x, b.y + 0.55f, b.z, size, 2.4f)
    private fun spawn(kind: Int, ax: Float, ay: Float, az: Float, size: Float, v: Float) {
        val p = piece() ?: run { score += 5; return }; val a = rnd.nextFloat() * 6.283f; val s = v * (0.5f + 0.5f * rnd.nextFloat()); p.state = Piece.FLY; p.kind = kind; p.look = rnd.nextInt(3); p.tint = rnd.nextFloat(); p.x = ax + cos(a) * 0.25f; p.y = ay; p.z = az + sin(a) * 0.25f; p.vx = cos(a) * s; p.vz = sin(a) * s; p.vy = 2.6f + 2.2f * rnd.nextFloat(); p.size = size; p.t = 0f; p.spin = (rnd.nextFloat() - 0.5f) * 14f; p.ang = rnd.nextFloat() * 6.283f
    }
    private fun drops(dt: Float) {
        val ready = cartState == FOLLOW && hopT <= 0f
        for (p in pieces) when (p.state) {
            Piece.FLY, Piece.REST -> {
                p.t += dt
                if (p.state == Piece.FLY) {
                    p.vy -= 13f * dt; p.x += p.vx * dt; p.y += p.vy * dt; p.z += p.vz * dt; p.ang += p.spin * dt; val i = plan.col(p.x); val j = plan.row(p.z)
                    if (!plan.inside(i, j)) { p.x -= p.vx * dt * 1.5f; p.z -= p.vz * dt * 1.5f; p.vx *= -0.4f; p.vz *= -0.4f }
                    val g = p.size * 0.10f; if (p.y < g) { p.y = g; if (abs(p.vy) > 1.2f) { p.vy = -p.vy * 0.34f; p.vx *= 0.55f; p.vz *= 0.55f; p.spin *= 0.6f } else { p.vy = 0f; p.vx = 0f; p.vz = 0f; p.state = Piece.REST } }
                }
                if (ready && p.t > 0.55f + 0.35f * p.tint && load + coming < room) { p.state = Piece.GO; p.t = 0f; p.fx = p.x; p.fy = p.y; p.fz = p.z; coming++ }
            }
            Piece.GO -> { p.t += dt / 0.55f; p.ang += dt * 9f; val u = min(1f, p.t); inBox(load + 3, s3); p.x = p.fx + (s3[0] - p.fx) * u; p.z = p.fz + (s3[2] - p.fz) * u; p.y = p.fy + (s3[1] - p.fy) * u + 4f * 1.05f * u * (1f - u); if (u >= 1f) { coming--; p.state = Piece.IN; p.slot = load++; score += 5; bump = 1f; tell(MineEvent.LOAD, p.kind, p.x, p.z) } }
            Piece.POUR -> { p.t += dt; if (p.t > 0f) { p.vy -= 13f * dt; p.x += p.vx * dt; p.y += p.vy * dt; p.z += p.vz * dt; p.ang += p.spin * dt; if (p.y < 0.24f) p.state = Piece.NONE } }
            else -> {}
        }
    }
    /** Point de la caisse du wagonnet (place [i]) dans la galerie. */
    fun inBox(i: Int, o: FloatArray) { slot(i, o); plan.railAt(cart, p4); val ax = o[0]; val az = o[2]; o[0] = p4[0] - p4[3] * ax + p4[2] * az; o[2] = p4[1] + p4[2] * ax + p4[3] * az; o[1] += 0.40f }

    // ------------------------------------------------------------------ le wagonnet
    private fun near(ax: Float, az: Float): Float { var b = 0; var bd = 1e9f; for (i in 0 until plan.rail.size / 2) { val dx = plan.rail[2 * i] - ax; val dz = plan.rail[2 * i + 1] - az; val d = dx * dx + dz * dz; if (d < bd) { bd = d; b = i } }; return b * plan.railStep }
    /** Une place libre près de [s], jamais sur le mineur : du côté où le wagonnet se trouve déjà. */
    private fun away(s: Float): Float {
        if (rig) {
            val lo = 1.25f; val hi = plan.railLen - 1.25f; val right = cart >= s
            for (w in 0..1) { val up = right == (w == 0); var a = s.coerceIn(lo, hi); while (a in lo..hi) { if (room(a, 0.28f)) { if (w == 0 || open(a)) return a else break }; a += if (up) 0.08f else -0.08f } }
            return if (right) hi else lo
        }
        plan.railAt(s, p4); val lat = sqrt((p4[0] - x) * (p4[0] - x) + (p4[1] - z) * (p4[1] - z)); val need = 1.30f + body + 0.9f * (front - 0.42f).coerceAtLeast(0f); if (lat > need) return s
        val o = sqrt(need * need - lat * lat); val lo = 1.25f; val hi = plan.railLen - 1.25f; val right = cart >= s; val a = s + (if (right) o else -o); return if (a in lo..hi) a else if (lat > PASS) s + (if (right) -o else o) else a.coerceIn(lo, hi)
    }
    /** La foreuse tient à côté du wagonnet placé en [a], avec [gap] de marge. */
    private fun room(a: Float, gap: Float) = space(a) >= gap
    /** L'espace libre entre la foreuse et le wagonnet placé en [a] (négatif : ils se touchent). */
    private fun space(a: Float): Float {
        plan.railAt(a, p5); val fx = x + sin(yaw) * DRUM; val fz = z + cos(yaw) * DRUM; var m = 9f
        for (s in -1..1) { val cx = p5[0] + p5[2] * CART_L * s; val cz = p5[1] + p5[3] * CART_L * s; m = min(m, min(sqrt((cx - x) * (cx - x) + (cz - z) * (cz - z)) - HULL_R, sqrt((cx - fx) * (cx - fx) + (cz - fz) * (cz - fz)) - DRUM_R) - CART_R) }
        return m
    }
    /** Ce mouvement rapproche deux choses qui se touchent déjà : refusé. */
    private fun worse(was: Float, now: Float) = now < 0f && now < was - 1e-4f
    /** Le wagonnet peut rouler jusqu'à [a] sans rien toucher. */
    private fun open(a: Float): Boolean { var c = cart; val k = if (a > cart) 0.12f else -0.12f; while ((a - c) * k > 0f) { if (!room(c, 0f)) return false; c += k }; return true }
    /** La foreuse et le wagonnet se touchent-ils ? (essais) */
    fun touching(): Boolean = rig && cartSeen > 0.05f && !room(cart, -0.04f)
    private fun haul(dt: Float) {
        bump = max(0f, bump - dt * 6f); val lo = 1.25f; val hi = plan.railLen - 1.25f
        fun roll(to: Float, max: Float, acc: Float) { val d = to - cart; val v = (d * 3.2f).coerceIn(-max, max); cartV += (v - cartV).coerceIn(-acc * dt, acc * dt); val old = cart; cart = (cart + cartV * dt).coerceIn(0.45f, plan.railLen - 0.45f); if (rig && worse(space(old), space(cart))) { cart = old; cartV = 0f; if (cartState != FOLLOW) { shut += dt; if (shut > 0.35f) { shut = 0f; hop() } } } }
        if (hopT > 0f) { hopping(dt); if (moved || coming == 0) return }
        when (cartState) {
            FOLLOW -> { roll(away(near(x, z)).coerceIn(lo, hi), if (rig) 6.2f else 4.4f, if (rig) 16f else 9f); if (load + coming >= room && coming == 0) { val s = near(x, z); side = if (cart >= s) 1 else -1; cartState = LEAVE; tell(MineEvent.LEAVE, side, cartX, cartZ) } }
            LEAVE -> { val end = if (side > 0) plan.railLen - 0.62f else 0.62f; roll(end + side * 0.3f, 7.5f, 11f); if ((end - cart) * side <= 0.04f) { cart = end; cartV = 0f; cartState = TIPPING; tipT = 0f } }
            TIPPING -> {
                val was = tipT; tipT += dt; tilt = if (tipT < 0.45f) smooth(tipT / 0.45f) else if (tipT < 1.15f) 1f else 1f - smooth((tipT - 1.15f) / 0.45f)
                if (was < 0.34f && tipT >= 0.34f) { val e = if (side > 0) 1 else 0; val hx = plan.hopX[e]; val hz = plan.hopZ[e]; var n = 0; for (p in pieces) if (p.state == Piece.IN) { inBox(p.slot, s3); val u = 0.30f + 0.10f * rnd.nextFloat(); p.state = Piece.POUR; p.t = -0.022f * n++; p.x = s3[0]; p.y = s3[1] + 0.25f; p.z = s3[2]; p.vx = (hx + (rnd.nextFloat() - 0.5f) * 0.6f - p.x) / u; p.vz = (hz + (rnd.nextFloat() - 0.5f) * 0.7f - p.z) / u; p.vy = 1.0f }; score += load * 5 * times; tell(MineEvent.TIP, load, cartX, cartZ); load = 0 }
                if (tipT > 1.6f) { tilt = 0f; cartState = BACK; tell(MineEvent.BACK, 0, cartX, cartZ) }
            }
            else -> { val to = away(near(x, z)).coerceIn(lo, hi); val s = near(x, z); plan.railAt(s, p4); val on = sqrt((p4[0] - x) * (p4[0] - x) + (p4[1] - z) * (p4[1] - z)) < PASS; roll(if (on && (to - s) * (cart - s) < 0f) s + (if (cart > s) 1.75f else -1.75f) else to, 6.2f, 10f); if (abs(cart - to) < 0.6f || on) cartState = FOLLOW }
        }
    }
    private fun smooth(a: Float): Float { val t = a.coerceIn(0f, 1f); return t * t * (3f - 2f * t) }

    private fun shown(dt: Float) {
        for (f in finds) { f.t += dt; if (f.hide == Hide.CHEST) { if (f.t > 0.75f && f.given == 0) tell(MineEvent.CHEST, f.what, f.x, f.z); while (f.t > 0.75f + f.given * 0.05f && f.given < 14) { spawn(Piece.JEWEL, f.x, 0.45f, f.z, 0.19f + 0.05f * rnd.nextFloat(), 1.5f); f.given++; tell(MineEvent.JEWEL, f.given, f.x, f.z) } } }
        finds.removeAll { it.t > 3.4f }
    }

    // ------------------------------------------------------------------ le chemin
    private val dist = IntArray(plan.w * plan.h); private var distOf = -1
    /** Prochain point où aller, d'ici, pour rejoindre la sortie (ou [goal], une case), en contournant les murs. */
    fun way(ax: Float, az: Float, goal: Int = max(0, plan.exitJ) * plan.w + plan.exitI): Pair<Float, Float> {
        val w = plan.w; if (distOf != goal) { distOf = goal; dist.fill(9999); val q = ArrayDeque<Int>(); dist[goal] = 0; q.add(goal); while (q.isNotEmpty()) { val k = q.removeFirst(); for (d in 0..3) { val i = k % w + (if (d == 0) 1 else if (d == 1) -1 else 0); val j = k / w + (if (d == 2) 1 else if (d == 3) -1 else 0); if (plan.walkable(i, j) && dist[j * w + i] == 9999) { dist[j * w + i] = dist[k] + 1; q.add(j * w + i) } } } }
        val i = plan.col(ax).coerceIn(0, w - 1); val j = plan.row(az).coerceIn(0, plan.h - 1); var b = j * w + i; val out = goal == plan.exitJ * w + plan.exitI
        if (dist[b] <= 1) return if (!out) Pair(plan.x(goal % w), plan.z(goal / w)) else Pair(exitX, if (b == goal || abs(ax - exitX) < 0.3f) exitZ - 1.6f else exitZ + MinePlan.C)
        for (d in 0..3) { val a = i + (if (d == 0) 1 else if (d == 1) -1 else 0); val c = j + (if (d == 2) 1 else if (d == 3) -1 else 0); if (a in 0 until w && c in 0 until plan.h && dist[c * w + a] < dist[b]) b = c * w + a }
        return Pair(plan.x(b % w), plan.z(b / w))
    }
}
