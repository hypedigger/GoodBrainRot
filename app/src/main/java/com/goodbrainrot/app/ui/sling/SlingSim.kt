package com.goodbrainrot.app.ui.sling

import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// Le lance-pastèque — la partie jouée par le moteur : cubes et matières, fruits et leurs pouvoirs, ce qui est tombé.
//
// Repère : la tour est au centre (0, 0, 0), le lance-pierre devant elle en z = [SLING_Z], on tire vers les z négatifs.
// Une unité = l'arête d'un cube. Tout est déterministe : une copie ([copyFrom]) jouée d'avance donne exactement la suite.
// ===========================================================================

/** Matières des cubes. */
internal object Mat {
    const val WOOD = 0; const val JELLY = 1; const val ICE = 2; const val BALLOON = 3
}

/** Les fruits, dans l'ordre du panier. */
internal object Fruit {
    const val WATERMELON = 0; const val MELON = 1; const val GRAPES = 2; const val PINEAPPLE = 3; const val COCONUT = 4; const val BANANA = 5
    const val COUNT = 6
    val RADIUS = floatArrayOf(0.74f, 0.62f, 0.58f, 0.56f, 0.52f, 0.46f)
    val DENSITY = floatArrayOf(5.2f, 3.6f, 3.4f, 9.0f, 10.0f, 9.0f)
    const val GRAPE_R = 0.27f
    const val GRAPE_N = 9
}

internal class SlingSim {
    companion object {
        const val SLING_Z = 15f
        const val SLING_Y = 2.3f
        const val GRAVITY = -13f
        const val MAX_BLOCKS = 72
        /** Part des cubes à faire tomber pour gagner (les derniers sautent tout seuls). */
        const val GOAL = 0.75f
        /** Après [GOAL_THROWS] tirs, chaque tir de plus baisse la barre : la tour finit toujours par céder. */
        const val GOAL_THROWS = 3; const val GOAL_EASE = 0.06f; const val GOAL_MIN = 0.35f

        /** Plus grand angle de tir vers les côtés (radians). */
        const val YAW = 0.42f
        fun yaw(pullX: Float) = -pullX * YAW

        /**
         * Vitesse d'un fruit lâché après avoir tiré de [pullX] (-1..1, à droite) et [pull] (0..1, en arrière). Tirer plus fort :
         * plus vite et plus haut, mais toujours sur la tour, du pied au sommet de ce qui tient encore ([height]). Un enfant
         * qui tire de toutes ses forces ne passe donc jamais par-dessus. Quand un cube attend plus près ([nearD], visé à la
         * hauteur [nearY]), tirer peu abaisse le tir jusqu'à lui : sans cela le fruit passait au-dessus du premier domino.
         */
        fun aim(pullX: Float, pull: Float, height: Float, out: FloatArray, nearD: Float = SLING_Z - 1f, nearY: Float = 0.35f) {
            val v = 17f + 10f * pull; val y = yaw(pullX)
            val d = SLING_Z - 1f; val to = 0.35f + (max(height, 2.2f) * 0.94f - 0.35f) * pull - SLING_Y
            val low = min(0f, angle(v, nearD, nearY) - angle(v, d, 0.35f)); val ease = ((1f - pull) / 0.85f).coerceIn(0f, 1f)
            val th = angle(v, d, to + SLING_Y) + low * ease; val c = cos(th)
            out[0] = sin(y) * c * v; out[1] = sin(th) * v; out[2] = -cos(y) * c * v
        }

        /** Angle de départ pour passer à la hauteur [y], à la distance [d], à la vitesse [v]. */
        private fun angle(v: Float, d: Float, y: Float): Float {
            val k = -GRAVITY * d * d / (2f * v * v)
            return atan((d - sqrt(max(d * d - 4f * k * (y - SLING_Y + k), 0f))) / (2f * k))
        }

        // rôles des corps
        const val R_BLOCK = 0; const val R_FRUIT = 1; const val R_HALF = 2; const val R_GRAPE = 3; const val R_SHARD = 4
        /** Support mobile, poteau, poutre (voir [Rides]) : rangés juste après les cubes, ils y restent toute la partie. */
        const val R_PROP = 5

        // évènements
        const val E_HIT = 1          // choc : b = corps, k = force (0..1), m = matière (-1 : fruit)
        const val E_SHATTER = 2      // un glaçon éclate
        const val E_POP = 3          // un ballon éclate
        const val E_BURST = 4        // le melon explose
        const val E_SPLIT = 5        // la grappe s'ouvre
        const val E_CRACK = 6        // la pastèque s'ouvre en deux
        const val E_DRILL = 7        // l'ananas se met à percer
        const val E_TURN = 8         // la banane revient
        const val E_BOING = 9        // la noix de coco rebondit
        const val E_FIRST = 10       // premier contact du fruit avec la tour
        const val E_GONE = 11        // un corps a quitté le décor (dans les nuages)

        fun rnd(i: Int, k: Int): Float {
            var h = i * 374761393 + k * 668265263
            h = (h xor (h ushr 13)) * 1274126177; h = h xor (h ushr 16)
            return (h and 0xFFFFFF) / 16777216f
        }
    }

    val p = Phys(128)
    val role = IntArray(128); val mat = IntArray(128); val color = IntArray(128)
    val x0 = FloatArray(MAX_BLOCKS); val y0 = FloatArray(MAX_BLOCKS); val z0 = FloatArray(MAX_BLOCKS)
    val fallen = BooleanArray(MAX_BLOCKS)
    /** Pas restants d'un éclat de glace. */
    val life = IntArray(128)
    private val free = IntArray(128)          // pas depuis lesquels un ballon ne touche plus rien
    val rides = Rides()
    /** Les supports mobiles sont en marche. */
    var go = true
    private val was = FloatArray(256)         // vitesse des fruits avant le pas (x, z) : ce qu'ils en perdent bouscule les supports
    var blocks = 0; private set
    var fallenN = 0; private set
    var top = 0f; private set                 // hauteur de la tour au départ
    var throws = 0; private set
    val need: Int get() = max(1, min(blocks, ceil(blocks * max(GOAL_MIN, GOAL - GOAL_EASE * max(0, throws - GOAL_THROWS)))))
    private fun ceil(v: Float): Int { val i = v.toInt(); return if (v > i + 1e-4f) i + 1 else i }

    // ---- le fruit lancé
    var fruit = -1; private set               // corps du fruit (-1 : aucun)
    var kind = 0; private set
    var fly = 0; private set                  // pas depuis le lancer
    var hitAt = -1; private set               // pas du premier contact avec un cube (-1 : pas encore)
    var used = false; private set             // pouvoir déclenché
    private var phase = 0; private var left = 0
    private var dirX = 0f; private var dirY = 0f; private var dirZ = -1f
    private var hops = 0

    // ---- évènements du dernier pas
    val evT = IntArray(96); val evB = IntArray(96); val evM = IntArray(96)
    val evX = FloatArray(96); val evY = FloatArray(96); val evZ = FloatArray(96); val evK = FloatArray(96)
    var evN = 0; private set
    private fun ev(t: Int, b: Int, x: Float, y: Float, z: Float, k: Float = 1f, m: Int = -1) {
        if (evN >= evT.size) return
        val e = evN++
        evT[e] = t; evB[e] = b; evM[e] = m; evX[e] = x; evY[e] = y; evZ[e] = z; evK[e] = k
    }

    fun copyFrom(o: SlingSim) {
        p.copyFrom(o.p)
        o.role.copyInto(role); o.mat.copyInto(mat); o.color.copyInto(color); o.x0.copyInto(x0); o.y0.copyInto(y0); o.z0.copyInto(z0)
        o.fallen.copyInto(fallen); o.life.copyInto(life); o.free.copyInto(free)
        blocks = o.blocks; fallenN = o.fallenN; top = o.top
        fruit = o.fruit; kind = o.kind; fly = o.fly; hitAt = o.hitAt; used = o.used; phase = o.phase; left = o.left
        dirX = o.dirX; dirY = o.dirY; dirZ = o.dirZ; hops = o.hops; throws = o.throws; evN = 0; rides.copyFrom(o.rides); go = o.go
    }

    // ------------------------------------------------------------------ la tour
    fun load(t: Tower, groundR: Float) {
        p.clear(); evN = 0; fruit = -1; go = true; fallenN = 0; blocks = 0; top = 0f; throws = 0
        fallen.fill(false); life.fill(0); free.fill(0)
        p.gx = 0f; p.gy = GRAVITY; p.gz = 0f
        p.groundR2 = if (groundR > 0f) groundR * groundR else Float.MAX_VALUE
        for (b in t.blocks) {
            if (blocks >= MAX_BLOCKS) break
            val i = p.box(b.x, b.y, b.z, b.w * 0.5f - 0.015f, b.h * 0.5f, b.d * 0.5f - 0.015f, density(b.mat))
            if (b.yaw != 0f) p.orient(i, 0f, b.qy, 0f, b.qw)
            role[i] = R_BLOCK; mat[i] = b.mat; color[i] = b.color
            x0[i] = b.x; y0[i] = b.y; z0[i] = b.z
            when (b.mat) {
                Mat.JELLY -> { p.friction[i] = 0.9f; p.bounce[i] = 0.55f; p.hertz[i] = 13f }
                Mat.ICE -> { p.friction[i] = 0.09f; p.bounce[i] = 0.02f }
                Mat.BALLOON -> { p.friction[i] = 0.8f; p.bounce[i] = 0.6f; p.hertz[i] = 15f; p.linDamp[i] = 0.9f; p.angDamp[i] = 1.2f; p.gravity[i] = 0.3f }
                else -> { p.friction[i] = 0.55f; p.bounce[i] = 0.08f }
            }
            if (b.y + b.h * 0.5f > top) top = b.y + b.h * 0.5f
            blocks++
        }
        // les cubes d'un support qui n'attend pas au milieu de sa course partent de là où il est
        for (r in t.rides) for (i in r.first until min(r.first + r.count, blocks)) { val ox = r.dx(r.start); val oy = r.dy(r.start, 0f); p.px[i] += ox; p.py[i] += oy; x0[i] += ox; y0[i] += oy; top = max(top, p.py[i] + p.hy[i]) }
        rides.load(t.rides, p) { i -> role[i] = R_PROP; mat[i] = -1 }
        p.base = p.n
        p.sleepAll()
    }

    private fun density(m: Int) = when (m) { Mat.JELLY -> 0.8f; Mat.ICE -> 0.9f; Mat.BALLOON -> 0.14f; else -> 1f }

    // ------------------------------------------------------------------ le tir
    /** Range les restes du fruit précédent. */
    fun clearFruit() {
        for (i in p.base until p.n) if (p.alive[i] && role[i] != R_SHARD) p.remove(i)
        fruit = -1
    }

    fun launch(k: Int, x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float) {
        clearFruit()
        val i = p.ball(x, y, z, Fruit.RADIUS[k], Fruit.DENSITY[k])
        if (i < 0) return
        role[i] = R_FRUIT; mat[i] = -1
        p.vx[i] = vx; p.vy[i] = vy; p.vz[i] = vz
        p.linDamp[i] = 0f; p.angDamp[i] = 0.6f; p.friction[i] = 0.5f; p.bounce[i] = if (k == Fruit.COCONUT) 0.86f else 0.18f
        p.wx[i] = -7f; p.wz[i] = 1.5f
        throws++
        fruit = i; kind = k; fly = 0; hitAt = -1; used = false; phase = 0; left = 0; hops = 0
    }

    /** L'enfant touche l'écran pendant le vol : le pouvoir part tout de suite. Sans effet s'il a déjà servi. */
    fun trigger(): Boolean {
        val f = fruit
        if (f < 0 || used || !p.alive[f]) return false
        when (kind) {
            Fruit.MELON -> burst(f)
            Fruit.GRAPES -> split(f)
            Fruit.PINEAPPLE -> drill(f)
            Fruit.BANANA -> turn(f)
            else -> return false
        }
        return true
    }

    // ------------------------------------------------------------------ un pas
    fun step() {
        evN = 0
        val f = fruit
        if (f >= 0 && p.alive[f]) before(f)
        balloons()
        if (rides.n > 0) { rides.drive(p, go, fallen, x0, y0, z0); for (i in p.base until p.n) { was[i * 2] = p.vx[i]; was[i * 2 + 1] = p.vz[i] } }
        p.step()
        fly++
        if (rides.n > 0) shove()
        hits()
        if (fruit >= 0 && p.alive[fruit]) after(fruit)
        shards()
        bounds()
        fallenScan()
    }

    /** Le fruit pousse le support qu'il heurte, un peu aussi à travers les cubes posés dessus. */
    private fun shove() {
        for (i in p.base until p.n) if (p.alive[i] && role[i] != R_SHARD && p.hitJ[i] > 3f) {
            val by = p.hitBy[i]; if (by < 0 || by >= p.base) continue
            val on = rides.ofBody(by); val k = if (on >= 0) on else if (by < blocks) rides.ofBlock(by) else -1; if (k < 0) continue
            val m = (if (on >= 0) 1f else 0.3f) / p.invM[i]
            rides.kick(k, (was[i * 2] - p.vx[i]) * m, (was[i * 2 + 1] - p.vz[i]) * m)
        }
    }

    /** Ce que font les pouvoirs avant le pas : l'ananas avance tout droit, la banane vise son point. */
    private fun before(f: Int) {
        if (kind == Fruit.PINEAPPLE && left > 0) {
            left--
            p.vx[f] = dirX * 17f; p.vy[f] = dirY * 17f; p.vz[f] = dirZ * 17f
            p.wx[f] = dirX * 24f; p.wy[f] = dirY * 24f; p.wz[f] = dirZ * 24f
            if (left == 0) {
                p.massScale(f, 1f / 9f); p.gravity[f] = 1f; p.friction[f] = 0.5f
                p.vx[f] *= 0.45f; p.vz[f] *= 0.45f; p.vy[f] = 3f
            }
        }
        if (kind == Fruit.BANANA && phase > 0) {
            // 1 : elle contourne la tour par le côté sans rien toucher ; 2 : elle la prend par-derrière
            val tx: Float; val ty: Float; val tz: Float
            if (phase == 1) { tx = dirX * 4.5f; ty = max(top * 0.6f, 2f) + 1.5f; tz = -7f } else { tx = 0f; ty = max(height() * 0.6f, 1f); tz = 2f }
            val ux = tx - p.px[f]; val uy = ty - p.py[f]; val uz = tz - p.pz[f]
            val d = sqrt(ux * ux + uy * uy + uz * uz)
            val sp = 19f / max(d, 0.5f)
            val k = if (phase == 1) 0.16f else 0.22f
            p.vx[f] += (ux * sp - p.vx[f]) * k; p.vy[f] += (uy * sp - p.vy[f]) * k; p.vz[f] += (uz * sp - p.vz[f]) * k
            p.wx[f] = 0f; p.wy[f] = 20f; p.wz[f] = 0f
            left--
            if (phase == 1 && (d < 1.6f || left <= 0)) { phase = 2; left = 60; p.ghost[f] = false; p.massScale(f, 4f) }
            else if (phase == 2 && (p.pz[f] > 1f || left <= 0)) { phase = 0; p.gravity[f] = 1f; p.massScale(f, 0.25f) }
        }
    }

    /** Hauteur actuelle de ce qui tient encore debout. */
    fun height(): Float {
        var h = 0f
        for (i in 0 until blocks) if (p.alive[i] && !fallen[i]) h = max(h, p.py[i] + p.hy[i])
        return h
    }

    /** Le cube debout qui demande le tir le plus bas : sa distance, et la hauteur où le viser (voir [aim]). */
    var nearD = SLING_Z - 1f; private set
    var nearY = 0.35f; private set
    fun near() {
        nearD = SLING_Z - 1f; nearY = 0.35f; var low = angle(18f, nearD, nearY)
        for (i in 0 until blocks) if (p.alive[i] && !fallen[i]) {
            val d = SLING_Z - p.pz[i] - p.hz[i]; val y = max(p.py[i], 0.6f); if (d < 3f) continue
            val a = angle(18f, d, y); if (a < low) { low = a; nearD = d; nearY = y }
        }
    }

    private fun after(f: Int) {
        val by = p.hitBy[f]
        val block = by in 0 until p.base            // un cube, ou ce qui le porte
        if (block && hitAt < 0) { hitAt = fly; ev(E_FIRST, f, p.hitX[f], p.hitY[f], p.hitZ[f], min(p.hitJ[f] / 60f, 1f)) }
        when (kind) {
            Fruit.MELON -> if (!used && (block || (by == p.ground && fly > 8))) burst(f)
            Fruit.GRAPES -> if (!used && (p.pz[f] < 6f || by >= 0)) split(f)
            Fruit.PINEAPPLE -> if (!used && block) drill(f)
            Fruit.BANANA -> if (!used && (block || p.pz[f] < -2f)) turn(f)
            Fruit.COCONUT -> if (by >= 0 && p.hitJ[f] > 6f && hops < 6) {
                // elle rebondit, et chaque rebond la ramène vers la tour
                hops++; used = true
                ev(E_BOING, f, p.px[f], p.py[f], p.pz[f], 1f - hops * 0.12f)
                val d = sqrt(p.px[f] * p.px[f] + p.pz[f] * p.pz[f])
                if (d > 0.5f) { p.vx[f] = p.vx[f] * 0.5f - p.px[f] / d * 5f; p.vz[f] = p.vz[f] * 0.5f - p.pz[f] / d * 5f }
                if (by == p.ground) p.vy[f] = max(p.vy[f], 9.5f - hops * 0.8f)
                if (hops == 6) p.bounce[f] = 0.3f
            }
            Fruit.WATERMELON -> if (!used && p.hitJ[f] > 22f && (by == p.ground || (hitAt >= 0 && fly > hitAt + 10))) crack(f)
        }
    }

    private fun turn(f: Int) {
        used = true; phase = 1; left = 80; p.ghost[f] = true; p.gravity[f] = 0f; p.linDamp[f] = 0f
        dirX = if (p.vx[f] + p.px[f] * 0.5f >= 0f) 1f else -1f
        ev(E_TURN, f, p.px[f], p.py[f], p.pz[f])
    }

    private fun drill(f: Int) {
        used = true; left = 58
        var dx = p.vx[f]; var dy = p.vy[f] * 0.25f; var dz = p.vz[f]
        if (dz > -2f) { dx = -p.px[f] * 0.3f; dy = 0f; dz = -3f }          // un choc l'a déjà freiné : tout droit
        val l = 1f / max(sqrt(dx * dx + dy * dy + dz * dz), 0.01f)
        dirX = dx * l; dirY = dy * l; dirZ = dz * l
        p.gravity[f] = 0f; p.friction[f] = 0.12f; p.massScale(f, 9f)
        ev(E_DRILL, f, p.px[f], p.py[f], p.pz[f])
    }

    private fun crack(f: Int) {
        used = true
        val x = p.px[f]; val y = p.py[f]; val z = p.pz[f]; val vx = p.vx[f]; val vy = p.vy[f]; val vz = p.vz[f]
        ev(E_CRACK, f, x, y, z)
        p.remove(f); fruit = -1
        for (s in 0 until 2) {
            val sg = if (s == 0) -1f else 1f
            val i = p.ball(x + sg * 0.45f, y + 0.05f, z, Fruit.RADIUS[0] * 0.78f, Fruit.DENSITY[0])
            if (i < 0) continue
            role[i] = R_HALF; mat[i] = -1; color[i] = s; life[i] = 0
            p.vx[i] = vx * 0.8f + sg * 2.6f; p.vy[i] = max(vy, 0f) * 0.6f + 3.2f; p.vz[i] = vz * 0.75f
            p.wx[i] = -3f; p.wz[i] = -sg * 4f; p.angDamp[i] = 1.6f; p.bounce[i] = 0.25f; p.linDamp[i] = 0.1f
        }
    }

    private fun split(f: Int) {
        used = true
        val x = p.px[f]; val y = p.py[f]; val z = p.pz[f]; val vx = p.vx[f]; val vy = p.vy[f]; val vz = p.vz[f]
        ev(E_SPLIT, f, x, y, z)
        p.remove(f); fruit = -1
        // un grain au milieu, les autres en couronne qui s'ouvre
        for (g in 0 until Fruit.GRAPE_N) {
            var ox = 0f; var oy = 0f
            if (g > 0) { ox = RING[(g - 1) * 2]; oy = RING[(g - 1) * 2 + 1] }
            val i = p.ball(x + ox * 0.42f, y + oy * 0.42f, z + (rnd(g, 3) - 0.5f) * 0.5f, Fruit.GRAPE_R, 13f)
            if (i < 0) continue
            role[i] = R_GRAPE; mat[i] = -1; color[i] = g; life[i] = 0
            p.vx[i] = vx + ox * 3.4f; p.vy[i] = vy + oy * 2.6f + 0.6f; p.vz[i] = vz * (1.06f + 0.1f * rnd(g, 5))
            p.linDamp[i] = 0f; p.angDamp[i] = 0.8f; p.bounce[i] = 0.45f; p.friction[i] = 0.4f
            if (fruit < 0) fruit = i
        }
    }

    private val RING = floatArrayOf(1f, 0f, 0.707f, 0.707f, 0f, 1f, -0.707f, 0.707f, -1f, 0f, -0.707f, -0.707f, 0f, -1f, 0.707f, -0.707f)

    private fun burst(f: Int) {
        used = true
        val x = p.px[f]; val y = p.py[f]; val z = p.pz[f]
        ev(E_BURST, f, x, y, z)
        p.remove(f); fruit = -1
        blast(x, y - 0.4f, z, 5.2f, 24f)
    }

    /** Souffle : pousse tout ce qui est à moins de [r] ; [j] : impulsion au centre. */
    fun blast(x: Float, y: Float, z: Float, r: Float, j: Float) {
        for (i in 0 until p.n) {
            if (!p.alive[i] || p.invM[i] == 0f) continue
            val ux = p.px[i] - x; val uy = p.py[i] - y; val uz = p.pz[i] - z
            val d = sqrt(ux * ux + uy * uy + uz * uz)
            if (d >= r) continue
            val k = 1f - d / r
            if (role[i] == R_BLOCK && mat[i] == Mat.BALLOON && k > 0.35f) { pop(i); continue }
            if (role[i] == R_BLOCK && mat[i] == Mat.ICE && k > 0.62f) { shatter(i); continue }
            val l = 1f / max(d, 0.3f)
            val dv = min(j * k * min(p.invM[i], 1.2f), 17f)
            p.wake(i)
            p.vx[i] += ux * l * dv; p.vy[i] += uy * l * dv + dv * 0.42f; p.vz[i] += uz * l * dv
            p.wx[i] += (rnd(i, 11) - 0.5f) * dv * 1.4f; p.wy[i] += (rnd(i, 12) - 0.5f) * dv * 1.4f; p.wz[i] += (rnd(i, 13) - 0.5f) * dv * 1.4f
        }
    }

    /** La tour est vaincue : les derniers cubes encore debout sautent de joie. */
    fun party() {
        for (i in 0 until blocks) if (p.alive[i] && !fallen[i]) {
            p.wake(i)
            p.vx[i] += (rnd(i, 21) - 0.5f) * 5f + (if (p.px[i] >= 0f) 1.4f else -1.4f)
            p.vy[i] += 6f + 3f * rnd(i, 22)
            p.vz[i] += (rnd(i, 23) - 0.3f) * 5f
            p.wx[i] += (rnd(i, 24) - 0.5f) * 14f; p.wz[i] += (rnd(i, 25) - 0.5f) * 14f
        }
    }

    // ------------------------------------------------------------------ après le pas : chocs, casse, limites
    private fun hits() {
        for (i in 0 until p.n) {
            val j = p.hitJ[i]
            if (!p.alive[i] || j < 0.9f || role[i] == R_PROP) continue
            val m = if (role[i] == R_BLOCK) mat[i] else -1
            val by = p.hitBy[i]
            if (m == Mat.BALLOON && ((by >= p.base && by != p.ground) || j > 7f)) { pop(i); continue }
            if (m == Mat.ICE && j > 8.5f) { shatter(i); continue }
            if (role[i] == R_SHARD) continue
            // un choc entre deux cubes n'est annoncé qu'une fois (par celui de plus petit numéro)
            if (by in 0 until i && by < blocks && i < blocks) continue
            // ce que pèse une pile au repos n'est pas un choc
            val rest = 0.25f / max(p.invM[i], 0.02f) * (1f + 0.5f * (top + 1f))
            if (j > 1.6f + rest) ev(E_HIT, i, p.hitX[i], p.hitY[i], p.hitZ[i], min((j - 1.6f) / 26f, 1f), m)
        }
    }

    private fun pop(i: Int) {
        ev(E_POP, i, p.px[i], p.py[i], p.pz[i], 1f, color[i])
        fall(i); p.remove(i)
    }

    private fun shatter(i: Int) {
        ev(E_SHATTER, i, p.px[i], p.py[i], p.pz[i], 1f, color[i])
        fall(i)
        val o = i * 9; val hx = p.hx[i]; val hy = p.hy[i]; val hz = p.hz[i]
        val x = p.px[i]; val y = p.py[i]; val z = p.pz[i]; val vx = p.vx[i]; val vy = p.vy[i]; val vz = p.vz[i]
        val r0 = p.rot[o]; val r3 = p.rot[o + 3]; val r6 = p.rot[o + 6]; val r1 = p.rot[o + 1]; val r4 = p.rot[o + 4]; val r7 = p.rot[o + 7]
        val qx = p.qx[i]; val qy = p.qy[i]; val qz = p.qz[i]; val qw = p.qw[i]
        val c = color[i]
        p.remove(i)
        if (p.n > 104) return
        // quatre éclats, dans les quarts de la face avant ; ils fondent en deux secondes
        for (k in 0 until 4) {
            val u = if (k and 1 == 0) -0.5f else 0.5f; val v = if (k and 2 == 0) -0.5f else 0.5f
            val s = p.box(x + r0 * u * hx + r1 * v * hy, y + r3 * u * hx + r4 * v * hy, z + r6 * u * hx + r7 * v * hy, hx * 0.42f, hy * 0.42f, hz * 0.7f, 0.5f)
            if (s < 0) return
            p.orient(s, qx, qy, qz, qw)
            role[s] = R_SHARD; mat[s] = Mat.ICE; color[s] = c; life[s] = 110 + (rnd(i, k) * 40f).toInt()
            p.friction[s] = 0.1f; p.bounce[s] = 0.3f
            p.vx[s] = vx + u * 5f; p.vy[s] = vy + 1.5f + v * 3f; p.vz[s] = vz + (rnd(i, k + 9) - 0.5f) * 5f
            p.wx[s] = (rnd(i, k + 20) - 0.5f) * 18f; p.wz[s] = (rnd(i, k + 30) - 0.5f) * 18f
        }
    }

    private fun shards() { for (i in p.base until p.n) if (p.alive[i] && role[i] == R_SHARD && --life[i] <= 0) p.remove(i) }

    /** Un ballon libre s'envole doucement. */
    private fun balloons() {
        for (i in 0 until blocks) if (p.alive[i] && mat[i] == Mat.BALLOON && p.awake[i]) {
            if (p.touch[i] == 0) free[i]++ else free[i] = 0
            p.gravity[i] = if (free[i] > 14 || (fallen[i] && free[i] > 2)) -0.34f else if (p.gravity[i] < 0f) -0.34f else 0.3f
        }
    }

    private fun bounds() {
        for (i in 0 until p.n) if (p.alive[i] && role[i] != R_PROP && (p.py[i] < -16f || p.py[i] > 26f || abs(p.px[i]) > 42f || abs(p.pz[i]) > 42f)) {
            if (i < blocks) { fall(i); if (mat[i] == Mat.BALLOON) ev(E_POP, i, p.px[i], p.py[i], p.pz[i], 0.3f, color[i]) }
            ev(E_GONE, i, p.px[i], p.py[i], p.pz[i])
            p.remove(i)
            if (i == fruit) fruit = -1
        }
    }

    private fun fall(i: Int) { if (i < blocks && !fallen[i]) { fallen[i] = true; fallenN++ } }

    private fun fallenScan() {
        for (i in 0 until blocks) if (!fallen[i] && p.alive[i] && p.awake[i]) {
            val ux = p.px[i] - x0[i]; val uz = p.pz[i] - z0[i]
            if (p.py[i] < y0[i] - 0.42f || ux * ux + uz * uz > 0.5f || p.rot[i * 9 + 4] < 0.62f) fall(i)
        }
    }

    /** Plus rien ne bouge (les ballons qui montent ne comptent pas). */
    fun calm(): Boolean {
        for (i in 0 until p.n) if (p.alive[i] && p.awake[i] && p.invM[i] > 0f) {
            if (role[i] == R_BLOCK && mat[i] == Mat.BALLOON) continue
            if (role[i] != R_BLOCK && abs(p.vx[i]) + abs(p.vy[i]) + abs(p.vz[i]) < 1.2f && p.touch[i] > 0) continue
            return false
        }
        return true
    }
}
