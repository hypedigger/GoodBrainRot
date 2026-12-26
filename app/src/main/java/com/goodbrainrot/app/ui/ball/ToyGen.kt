package com.goodbrainrot.app.ui.ball

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// ===========================================================================
// Le lieu change à chaque partie : un nombre (la graine) décide des rues, des quartiers et de ce qui y est posé. Même graine,
// même lieu. Tout passe par [Placer.put] : rien ne se chevauche, rien n'est sur la route des voitures, rien ne flotte.
// ===========================================================================

/** Un bout de terrain libre, rond, prêt à recevoir un quartier ; [yaw] : vers la rue la plus proche. */
internal class Zone(val x: Float, val z: Float, val r: Float, val yaw: Float) {
    /** Le point à [u] mètres sur la droite et [v] mètres vers la rue. */
    fun px(u: Float, v: Float) = x + u * cos(yaw) + v * sin(yaw)
    fun pz(u: Float, v: Float) = z - u * sin(yaw) + v * cos(yaw)
}

/** L'anneau où tournent des voitures : on n'y pose rien. */
private class Lane(val x: Float, val z: Float, val r: Float, val w: Float)

internal typealias Ground = (Float, Float) -> Boolean

/** Pose les objets, sans qu'ils se chevauchent. */
internal class Placer(val town: ToyPlan) {
    val o = BallObjects(CAP)
    val rnd = Random(town.seed)
    /** Les trois trouvailles de la partie : une moyenne, une grande, une énorme (-1 : pas de place). */
    val rares = intArrayOf(-1, -1, -1)
    private val lanes = ArrayList<Lane>()
    private val head = IntArray(GRID * GRID) { -1 }; private val next = IntArray(CAP); private val wide = ArrayList<Int>()
    private val seen = IntArray(town.book.ALL.size)
    /** Où l'on a le droit de poser : presque partout, les maisons, les arbres. */
    val land: Ground = town::land; val plot: Ground = town::plot; val lawn: Ground = town::lawn

    fun f() = rnd.nextFloat()
    fun f(a: Float, b: Float) = a + (b - a) * rnd.nextFloat()
    fun n(a: Int, b: Int) = a + rnd.nextInt(max(1, b - a + 1))
    fun pick(ids: String): String { val l = ids.split(' '); return l[rnd.nextInt(l.size)] }
    /** [n] mots au hasard parmi [ids]. */
    fun some(ids: String, n: Int) = ids.split(' ').shuffled(rnd).take(n).joinToString(" ")
    fun count(id: String) = seen[town.book[id].index]
    private fun tint(k: BallKind) = k.tints[rnd.nextInt(k.tints.size)]
    private fun cell(v: Float) = ((v / CELL) + GRID / 2f).toInt().coerceIn(0, GRID - 1)

    // ------------------------------------------------------------------ la place que prend un objet
    private fun long(k: BallKind) = k.boxy || max(k.hx, k.hz) > 1.3f * min(k.hx, k.hz)
    /** Les feuillages peuvent se toucher un peu : une forêt n'est pas un verger. */
    private fun leaf(k: BallKind) = if (k.id in LEAFY) 0.8f else 1f

    /** Vide entre l'objet [k] posé en (x, z) et l'objet [i] (négatif : ils se touchent). */
    fun gap(k: BallKind, x: Float, z: Float, yaw: Float, s: Float, i: Int): Float {
        val e = town.book.ALL[o.kind[i]]; val fa = leaf(k) * s; val fb = leaf(e) * o.scale[i]; val dx = o.x[i] - x; val dz = o.z[i] - z; val la = long(k); val lb = long(e)
        if (!la && !lb) return sqrt(dx * dx + dz * dz) - max(k.hx, k.hz) * fa - max(e.hx, e.hz) * fb
        if (!la) return box(-dx, -dz, o.yaw[i], e.hx * fb, e.hz * fb) - max(k.hx, k.hz) * fa
        if (!lb) return box(dx, dz, yaw, k.hx * fa, k.hz * fa) - max(e.hx, e.hz) * fb
        var best = -1e9f; val ca = cos(yaw); val sa = sin(yaw); val cb = cos(o.yaw[i]); val sb = sin(o.yaw[i])
        for (t in 0..3) {
            val ax = when (t) { 0 -> ca; 1 -> sa; 2 -> cb; else -> sb }; val az = when (t) { 0 -> -sa; 1 -> ca; 2 -> -sb; else -> cb }
            val ra = abs(ax * ca - az * sa) * k.hx * fa + abs(ax * sa + az * ca) * k.hz * fa; val rb = abs(ax * cb - az * sb) * e.hx * fb + abs(ax * sb + az * cb) * e.hz * fb
            best = max(best, abs(dx * ax + dz * az) - ra - rb)
        }
        return best
    }
    private fun box(px: Float, pz: Float, yaw: Float, hx: Float, hz: Float): Float {
        val c = cos(yaw); val e = sin(yaw); val qx = abs(px * c - pz * e) - hx; val qz = abs(px * e + pz * c) - hz
        return if (qx < 0f && qz < 0f) max(qx, qz) else sqrt(max(qx, 0f).let { it * it } + max(qz, 0f).let { it * it })
    }

    fun free(k: BallKind, x: Float, z: Float, yaw: Float, s: Float, room: Float): Boolean {
        val a = max(k.hx, k.hz) * s * (if (long(k)) 1.42f else 1f) + room
        for (i in wide) if (gap(k, x, z, yaw, s, i) < room) return false
        for (gz in cell(z - a - WIDE)..cell(z + a + WIDE)) for (gx in cell(x - a - WIDE)..cell(x + a + WIDE)) { var i = head[gz * GRID + gx]; while (i >= 0) { if (gap(k, x, z, yaw, s, i) < room) return false; i = next[i] } }
        return true
    }
    /** Le sol sous l'objet est-il permis, de son centre à ses coins ? */
    private fun ground(k: BallKind, x: Float, z: Float, yaw: Float, s: Float, ok: Ground): Boolean {
        val lim = town.radius - 0.8f; if (x * x + z * z > lim * lim || !ok(x, z) || !clearLanes(x, z)) return false
        if (max(k.hx, k.hz) * s < 0.3f) return true
        val c = cos(yaw); val e = sin(yaw); val m = if (k.id in LEAFY) 0.45f else 1f; val round = !long(k)
        for (t in 0..7) {
            val a = t * TWO_PI / 8f; val u = (if (round) cos(a) else SIDE_X[t]) * (if (round) max(k.hx, k.hz) else k.hx) * s * m; val v = (if (round) sin(a) else SIDE_Z[t]) * (if (round) max(k.hx, k.hz) else k.hz) * s * m
            val px = x + u * c + v * e; val pz = z - u * e + v * c; if (px * px + pz * pz > (lim + 0.4f) * (lim + 0.4f) || !ok(px, pz) || !clearLanes(px, pz)) return false
        }
        return true
    }
    private fun clearLanes(x: Float, z: Float): Boolean { for (l in lanes) if (abs(sqrt((x - l.x) * (x - l.x) + (z - l.z) * (z - l.z)) - l.r) < l.w) return false; return true }

    /** Pose [id] si la place est libre (à [room] mètres près) et le sol permis ; renvoie son numéro, ou -1. */
    fun put(id: String, x: Float, z: Float, yaw: Float = f() * TWO_PI, s: Float = 1f, room: Float = 0.04f, tint: Int = -1, ok: Ground = land): Int {
        val k = town.book[id]; if (o.n >= CAP - SPARE && !k.deco || !ground(k, x, z, yaw, s, ok) || !free(k, x, z, yaw, s, room)) return -1
        return add(k, x, z, yaw, s, if (tint >= 0) tint else tint(k))
    }
    /** Pose sans rien vérifier (le monument, le décor). */
    fun force(id: String, x: Float, z: Float, yaw: Float = f() * TWO_PI, s: Float = 1f): Int { val k = town.book[id]; return add(k, x, z, yaw, s, tint(k)) }
    private fun add(k: BallKind, x: Float, z: Float, yaw: Float, s: Float, tint: Int): Int {
        val i = o.add(k, x, z, yaw, s, tint); if (i < 0 || k.deco) return i
        seen[k.index]++; if (max(k.hx, k.hz) * s * (if (long(k)) 1.42f else 1f) > WIDE) wide.add(i) else { val c = cell(z) * GRID + cell(x); next[i] = head[c]; head[c] = i }
        return i
    }

    // ------------------------------------------------------------------ semer, ranger
    /** Sème [n] objets tirés dans [ids], entre [r0] et [r1] mètres de ([cx], [cz]), plus serrés près du centre. */
    fun sow(n: Int, ids: String, cx: Float, cz: Float, r0: Float, r1: Float, room: Float = 0.08f, s0: Float = 0.92f, s1: Float = 1.1f, ok: Ground = land): Int {
        val list = ids.split(' '); var got = 0
        for (i in 0 until n) for (t in 0 until 30) { val a = f() * TWO_PI; val d = f(r0, r1); if (put(list[i % list.size], cx + cos(a) * d, cz + sin(a) * d, s = f(s0, s1), room = room, ok = ok) >= 0) { got++; break } }
        return got
    }
    /** Une famille d'objets semblables regroupés (un troupeau, une rangée de quilles) : de quoi compter. */
    fun flock(id: String, n: Int, cx: Float, cz: Float, r: Float, s: Float = 1f, ok: Ground = land) = sow(n, id, cx, cz, 0f, r, 0.10f, 0.92f * s, 1.08f * s, ok)
    /** Des rangs bien droits, tournés vers la rue. */
    fun rows(ids: String, q: Zone, cols: Int, lines: Int, du: Float, dv: Float, turn: Float = 0f, s: Float = 1f, v0: Float = 0f, skip: Float = 0f, ok: Ground = land) {
        val list = ids.split(' '); for (j in 0 until lines) for (i in 0 until cols) { val u = (i - (cols - 1) / 2f) * du; val v = v0 + (j - (lines - 1) / 2f) * dv; if (f() >= skip) put(list[(i + j) % list.size], q.px(u, v), q.pz(u, v), q.yaw + turn, s * f(0.96f, 1.04f), ok = ok) }
    }
    /** Un cercle ; [face] : 1 regarde le milieu, -1 lui tourne le dos, 0 n'importe comment. */
    fun ring(ids: String, cx: Float, cz: Float, r: Float, n: Int, face: Int = 0, s: Float = 1f, from: Float = f() * TWO_PI, room: Float = 0.04f, ok: Ground = land) {
        val list = ids.split(' '); for (i in 0 until n) { val a = from + i * TWO_PI / n; put(list[i % list.size], cx + cos(a) * r, cz + sin(a) * r, if (face == 0) f() * TWO_PI else atan2(-cos(a) * face, -sin(a) * face), s * f(0.96f, 1.04f), room, ok = ok) }
    }
    fun line(ids: String, x: Float, z: Float, a: Float, step: Float, n: Int, s: Float = 1f, turn: Float = Float.NaN, ok: Ground = land) {
        val list = ids.split(' '); for (i in 0 until n) put(list[i % list.size], x + cos(a) * step * i, z + sin(a) * step * i, if (turn.isNaN()) f() * TWO_PI else turn, s * f(0.95f, 1.05f), ok = ok)
    }

    /** Les voitures qui tournent en rond ; [v] > 0 : sens des aiguilles vu d'en haut (x vers z). La file est réservée avant tout le reste. */
    fun lane(r: Float, w: Float = 1.5f) { lanes.add(Lane(town.lapX, town.lapZ, r, w)) }
    fun lap(id: String, r: Float, a: Float, v: Float, tint: Int = -1) {
        val k = town.book[id]; val i = o.add(k, town.lapX + cos(a) * r, town.lapZ + sin(a) * r, atan2(-sin(a) * (if (v > 0f) 1f else -1f), cos(a) * (if (v > 0f) 1f else -1f)), 1f, if (tint >= 0) tint else tint(k))
        if (i >= 0) { o.lapR[i] = r; o.lapV[i] = v; o.lapA[i] = a; o.lapS[i] = abs(v); seen[k.index]++ }
    }

    // ------------------------------------------------------------------ les rues
    private val at = FloatArray(4)
    /** Amène un point à [d] mètres du bord de la rue la plus proche ; [at] : le point, et la direction qui s'en éloigne. */
    private fun beside(x: Float, z: Float, d: Float): Boolean {
        var px = x; var pz = z; val e = 0.05f
        for (t in 0 until 7) {
            val gx = town.road(px + e, pz) - town.road(px - e, pz); val gz = town.road(px, pz + e) - town.road(px, pz - e); val l = sqrt(gx * gx + gz * gz); if (l < 0.03f) return false
            at[2] = gx / l; at[3] = gz / l; val m = (town.road(px, pz) - d).coerceIn(-9f, 9f); px -= at[2] * m; pz -= at[3] * m
        }
        at[0] = px; at[1] = pz; return abs(town.road(px, pz) - d) < 0.2f
    }
    /** Direction de la rue la plus proche. */
    fun toRoad(x: Float, z: Float): Float { val e = 0.3f; return atan2(town.road(x - e, z) - town.road(x + e, z), town.road(x, z - e) - town.road(x, z + e)) }

    /** Une rangée de [n] maisons au plus, tournées vers la rue la plus proche de (x, z) ; renvoie combien ont trouvé leur place. */
    fun street(ids: List<String>, x: Float, z: Float, n: Int, back: Float, between: Float, s: Float = 1f, ok: Ground = plot): Int {
        var px = x; var pz = z; var got = 0; val way = if (f() < 0.5f) 1f else -1f
        for (i in 0 until n) {
            val id = ids[i % ids.size]; val k = town.book[id]; val m = s * f(0.97f, 1.02f); if (!beside(px, pz, back + k.hz * m)) break
            val hx = at[0]; val hz = at[1]; val ux = at[2]; val uz = at[3]
            if (put(id, hx, hz, atan2(-ux, -uz), m, 0.5f, ok = ok) >= 0) got++ else if (i > 0) break
            val step = k.hx * m + town.book[ids[(i + 1) % ids.size]].hx * s + between; px = hx + uz * way * step; pz = hz - ux * way * step
        }
        return got
    }
    /** Des rangées de maisons ici et là, jusqu'à en avoir [n] ; serrées, ou séparées d'un vrai passage (jamais une ruelle où l'on se coince). */
    fun houses(n: Int, ids: String, back: Float = 1.3f, s: Float = 1f, long: Int = 4, ok: Ground = plot): Int {
        var got = 0; for (t in 0 until 260) { if (got >= n) break; val a = f() * TWO_PI; val d = town.radius * sqrt(f()); val l = List(2) { pick(ids) }; got += street(l, cos(a) * d, sin(a) * d, min(n(min(2, long), long), n - got), back, if (f() < 0.6f) 0.6f else f(2.2f, 3.2f), s, ok) }
        return got
    }
    /** Réverbères (ou autre) le long des rues, bien espacés. */
    fun along(ids: String, n: Int, d: Float, apart: Float, s: Float = 1f, turn: Float = 0f, ok: Ground = land) {
        val list = ids.split(' '); val xs = ArrayList<Float>(); var got = 0
        for (t in 0 until n * 14) {
            if (got >= n) break; val a = f() * TWO_PI; val r = town.radius * sqrt(f()); if (!beside(cos(a) * r, sin(a) * r, d)) continue; val x = at[0]; val z = at[1]; val ux = at[2]; val uz = at[3]
            if ((0 until xs.size step 2).any { (xs[it] - x) * (xs[it] - x) + (xs[it + 1] - z) * (xs[it + 1] - z) < apart * apart }) continue
            if (put(list[got % list.size], x, z, atan2(-ux, -uz) + turn, s, ok = ok) >= 0) { xs.add(x); xs.add(z); got++ }
        }
    }

    // ------------------------------------------------------------------ les terrains libres
    /** Jusqu'à [n] ronds libres, les plus grands d'abord, de [r0] à [r1] mètres de rayon ; [clear] : distance au bord du terrain permis. */
    fun zones(n: Int, r0: Float, r1: Float, clear: (Float, Float) -> Float = town::clear): List<Zone> {
        val out = ArrayList<Zone>(); val big = (0 until o.n).filter { o.lapR[it] <= 0f && !town.book.ALL[o.kind[it]].deco && max(town.book.ALL[o.kind[it]].hx, town.book.ALL[o.kind[it]].hz) * o.scale[it] > 0.8f }
        for (i in 0 until n) {
            var bx = 0f; var bz = 0f; var br = 0f; var best = 0f
            for (t in 0 until 130) {
                val a = f() * TWO_PI; val d = town.radius * sqrt(f()); val x = cos(a) * d; val z = sin(a) * d
                var c = min(clear(x, z), town.radius - 1.2f - d); if (c < r0) continue
                c = min(c, far(x, z, town.startX, town.startZ) - town.home); for (q in out) c = min(c, far(x, z, q.x, q.z) - q.r - 0.7f)
                if (c < r0) continue
                for (j in big) { val k = town.book.ALL[o.kind[j]]; c = min(c, if (k.boxy) box(x - o.x[j], z - o.z[j], o.yaw[j], k.hx * o.scale[j], k.hz * o.scale[j]) - 0.4f else far(x, z, o.x[j], o.z[j]) - max(k.hx, k.hz) * o.scale[j]); if (c < r0) break }
                if (c < r0) continue; c = min(c, r1); val m = c + 0.25f * r1 * f(); if (m > best) { best = m; bx = x; bz = z; br = c }
            }
            if (br > 0f) out.add(Zone(bx, bz, br, toRoad(bx, bz)))
        }
        return out.sortedByDescending { it.r }
    }
    private fun far(x: Float, z: Float, a: Float, b: Float) = sqrt((x - a) * (x - a) + (z - b) * (z - b))

    /** Une trouvaille de la partie, entre [r0] et [r1] mètres du départ, à découvert. */
    fun rare(slot: Int, ids: String, r0: Float, r1: Float, s: Float = 1f, ok: Ground = plot) {
        val id = pick(ids); for (m in 0..1) for (t in 0 until 400) {
            val a = f() * TWO_PI; val d = f(r0, r1 + m * 30f); val x = town.startX + cos(a) * d; val z = town.startZ + sin(a) * d; val i = put(id, x, z, toRoad(x, z), s, if (m == 0) 0.9f else 0.3f, ok = ok); if (i >= 0) { rares[slot] = i; return }
        }
    }
    /** Il en faut au moins [n] : ce qui manque est semé dans tout le lieu. */
    fun atLeast(id: String, n: Int, s: Float = 1f, ok: Ground = land) { for (m in 0..2) { val miss = n - count(id); if (miss > 0) sow(miss, id, 0f, 0f, town.home, town.radius - 2f, 0.04f, s, s, ok) } }

    // ------------------------------------------------------------------ autour du départ : du plus petit au plus grand
    /**
     * Le jardin du départ. Les quantités ne changent guère d'une partie à l'autre (la boule doit toujours pouvoir grossir) ;
     * les dessins, si : spirale, anneaux, chemins, tas, étoile. [k] : échelle des distances.
     */
    fun garden(tiny: String, nTiny: Int, small: String, nSmall: Int, medium: String, nMedium: Int, herds: String, nHerds: Int, k: Float = 1f, ok: Ground = land) {
        val x = town.startX; val z = town.startZ
        // les miettes
        var left = nTiny
        for (shape in listOf(0, 1, 2, 3, 4).shuffled(rnd).take(2)) {
            val ids = some(tiny, 2); val n0 = o.n; val a0 = f() * TWO_PI
            when (shape) {
                0 -> { val way = if (f() < 0.5f) 1f else -1f; for (i in 0 until 30) { val a = a0 + way * i * 0.52f; val r = (0.42f + i * 0.082f) * k; put(ids.split(' ')[(i / 5) % 2], x + cos(a) * r, z + sin(a) * r, ok = ok) } }
                1 -> for (j in 0..1) ring(ids.split(' ')[j], x, z, (0.75f + 0.85f * j) * k, 11 + 7 * j, from = a0, ok = ok)
                2 -> { val m = n(4, 6); for (j in 0 until m) line(ids.split(' ')[j % 2], x + cos(a0 + j * TWO_PI / m) * 0.45f, z + sin(a0 + j * TWO_PI / m) * 0.45f, a0 + j * TWO_PI / m, 0.36f * k, 6, ok = ok) }
                3 -> for (j in 0 until 5) { val a = a0 + j * TWO_PI / 5; flock(ids.split(' ')[j % 2], 6, x + cos(a) * 1.7f * k, z + sin(a) * 1.7f * k, 0.42f, ok = ok) }
                else -> for (j in 0 until 10) for (t in 0..2) { val a = a0 + j * PI_F / 5f; val b = a + PI_F / 5f; val p = (if (j % 2 == 0) 2f else 1.04f) * k; val q = (if (j % 2 == 0) 1.04f else 2f) * k; put(ids.split(' ')[0], x + cos(a) * p + (cos(b) * q - cos(a) * p) * t / 3f, z + sin(a) * p + (sin(b) * q - sin(a) * p) * t / 3f, ok = ok) }
            }
            left -= o.n - n0
        }
        sow(left, tiny, x, z, 0.32f, 3.5f * k, 0.03f, ok = ok)
        // les petits : quelques dessins, et le reste au hasard
        val fav = small.split(' ').shuffled(rnd); val turn = f() * TWO_PI
        for (i in 0 until 5) {
            val a = turn + i * TWO_PI / 5 + f(-0.3f, 0.3f); val d = f(1.7f, 3.6f) * k; val cx = x + cos(a) * d; val cz = z + sin(a) * d
            when (n(0, 2)) { 0 -> flock(fav[i], n(6, 8), cx, cz, 0.9f, ok = ok); 1 -> ring(fav[i], cx, cz, 0.7f, 7, 1, ok = ok); else -> line(fav[i], cx, cz, a + f(-0.7f, 0.7f), 0.56f, 7, ok = ok) }
        }
        sow(nSmall, some(small, 9), x, z, 0.8f, 7.3f * k, 0.05f, ok = ok)
        // les moyens : des familles tout autour, et le reste plus loin
        val fam = herds.split(' ').shuffled(rnd); val round = f() * TWO_PI
        for (i in 0 until nHerds) {
            val a = round + i * TWO_PI / nHerds + f(-0.25f, 0.25f); val d = f(4.6f, 8.6f) * k; val cx = x + cos(a) * d; val cz = z + sin(a) * d; val id = fam[i % fam.size]
            when (n(0, 4)) { 0 -> ring(id, cx, cz, 1.25f, 7, 1, ok = ok); 1 -> line(id, cx, cz, a + f(-0.9f, 0.9f), 1.0f, n(6, 7), ok = ok); else -> flock(id, n(6, 9), cx, cz, f(1.4f, 1.9f), ok = ok) }
        }
        sow(nMedium, some(medium, 8), x, z, 2.4f * k, 14.5f * k, 0.10f, ok = ok)
    }

    // ------------------------------------------------------------------ les quartiers
    /** Un pré et son troupeau. */
    fun meadow(q: Zone, animal: String, n: Int, trees: String, extra: String = "") {
        if (extra.isNotEmpty()) put(extra, q.px(q.r * 0.6f, q.r * 0.3f), q.pz(q.r * 0.6f, q.r * 0.3f)); if (trees.isNotEmpty()) for (i in 0 until n(1, 3)) { val a = f() * TWO_PI; put(pick(trees), q.x + cos(a) * q.r * 0.85f, q.z + sin(a) * q.r * 0.85f, s = f(0.8f, 1.05f)) }
        flock(animal, n, q.x, q.z, q.r * 0.8f)
    }
    /** Un petit marché : deux rangs d'étals face à face, des caisses, des fruits. */
    fun market(q: Zone, goods: String) {
        val c = max(2, (q.r * 1.5f / 3.1f).toInt()); rows("stand", q, c, 1, 3.1f, 1f, PI_F, v0 = 2.3f); rows("stand", q, c, 1, 3.1f, 1f, 0f, v0 = -2.3f)
        rows(goods, q, c * 2, 2, 1.5f, 1.3f); flock(pick("crate barrel"), n(4, 7), q.px(q.r * 0.7f, 0f), q.pz(q.r * 0.7f, 0f), 1.6f)
    }
    /** Des véhicules garés en épi ; un gros au bout. */
    fun parking(q: Zone, small: String, large: String) {
        if (large.isNotEmpty()) put(pick(large), q.px(0f, -q.r * 0.62f), q.pz(0f, -q.r * 0.62f), q.yaw + PI_F / 2f)
        val c = max(2, (q.r * 1.7f / 2.9f).toInt()); rows(small, q, c, if (q.r > 5.6f) 2 else 1, 2.9f, 5.0f, if (f() < 0.5f) 0f else PI_F, v0 = if (q.r > 5.6f) 1f else 0.6f, skip = 0.12f); line(pick("cone hydrant"), q.px(-q.r * 0.7f, q.r * 0.75f), q.pz(-q.r * 0.7f, q.r * 0.75f), -q.yaw, 1.5f, n(4, 6))
    }
    /** Un bois, et ce qu'on y trouve par terre. */
    fun wood(q: Zone, trees: String, under: String, s: Float = 1f) { sow((q.r * 1.7f).toInt(), trees, q.x, q.z, 0f, q.r, 0f, 0.8f * s, 1.12f * s); sow(9, under, q.x, q.z, 0f, q.r, 0.04f, 1f, 1.3f) }
    fun orchard(q: Zone, tree: String, fruit: String) { val c = (q.r * 1.5f / 3.4f).toInt() + 1; rows(tree, q, c, c, 3.4f, 3.4f, s = 0.8f); sow(10, fruit, q.x, q.z, 0f, q.r, 0.05f, 1f, 1.4f) }
    /** Des plates-bandes : un rond, des rangs, ou des anneaux de couleur. */
    fun flowers(q: Zone, ids: String) {
        val l = ids.split(' ').shuffled(rnd); if (f() < 0.5f) for (j in 0..2) ring(l[j % l.size], q.x, q.z, 0.7f + j * 0.95f, 5 + 5 * j) else rows(l.joinToString(" "), q, 7, 4, 0.85f, 1.0f)
        ring("bench", q.x, q.z, min(q.r * 0.92f, 4.4f), 4, 1); if (q.r > 5f) sow(5, "bush", q.x, q.z, q.r * 0.7f, q.r, 0.1f)
    }
    /** Un terrain de jeu : ballons, plots en ligne, bancs, vélos rangés. */
    fun playground(q: Zone) {
        line("cone", q.px(-q.r * 0.6f, 0f), q.pz(-q.r * 0.6f, 0f), -q.yaw, q.r * 1.2f / 6f, 7); flock("football", n(6, 9), q.px(0f, q.r * 0.4f), q.pz(0f, q.r * 0.4f), q.r * 0.42f)
        for (s in intArrayOf(-1, 1)) put("bench", q.px(s * q.r * 0.4f, -q.r * 0.7f), q.pz(s * q.r * 0.4f, -q.r * 0.7f), q.yaw); for (i in 0 until 6) put("bicycle", q.px(-q.r * 0.5f + i * 1.0f, -q.r * 0.36f), q.pz(-q.r * 0.5f + i * 1.0f, -q.r * 0.36f), q.yaw + 0.25f)
        flock("teddy", 4, q.px(q.r * 0.5f, q.r * 0.1f), q.pz(q.r * 0.5f, q.r * 0.1f), 1.3f)
    }
    /** Des tentes autour d'un cercle de lanternes. */
    fun camp(q: Zone, s: Float = 0.8f) { ring("tent", q.x, q.z, q.r * 0.68f, if (q.r > 6f) 5 else if (q.r > 4.4f) 4 else 3, 1, s); ring("lantern", q.x, q.z, 1.2f, 6); put("guitar", q.x, q.z); sow(7, "crate drum book barrel", q.x, q.z, 0f, q.r, 0.08f) }
    /** Un concert : les musiciens, et des bancs en rang pour écouter. */
    fun concert(q: Zone, who: String) { rows("drum xylophone guitar", q, 5, 1, 1.3f, 1f, PI_F, v0 = q.r * 0.7f); rows(who, q, 5, 1, 1.15f, 1f, PI_F, v0 = q.r * 0.4f); rows("bench", q, max(2, (q.r * 1.5f / 2.1f).toInt()), 2, 2.1f, 1.5f, 0f, v0 = -q.r * 0.3f) }
    /** Un dépôt : tonneaux et caisses en rangs, un camion. */
    fun depot(q: Zone, truck: String) { put(pick(truck), q.px(0f, q.r * 0.5f), q.pz(0f, q.r * 0.5f), q.yaw + PI_F / 2f); rows(pick("barrel crate"), q, max(3, (q.r * 1.3f / 1.05f).toInt()), 2, 1.05f, 1.05f, v0 = -q.r * 0.25f, skip = 0.1f); sow(5, "hydrant cone crate mailbox", q.x, q.z, 0f, q.r, 0.1f) }
    /** La fête d'anniversaire : des cadeaux au milieu, ballons et clowns autour. */
    fun party(q: Zone) { flock("gift", n(6, 9), q.x, q.z, 1.5f); ring("balloons clown", q.x, q.z, min(q.r * 0.7f, 3.8f), 7, 1); if (q.r > 4.6f) ring("stand", q.x, q.z, q.r * 0.85f, 3, 1) }

    /** Touffes d'herbe et collines boisées tout autour, nuages : jamais ramassés. */
    fun backdrop() {
        val t = town.mood.snow; if (!t) for (i in 0 until 240) {
            val a = f() * TWO_PI; val d = 0.3f + 13f * f() * f(); val x = town.startX + cos(a) * d; val z = town.startZ + sin(a) * d
            if (town.road(x, z) > 0.4f && town.pave(x, z) < -0.1f && town.spot(x, z) < -0.1f && town.soil(x, z) < 0f && town.wild(x, z)) force("grass", x, z, s = 0.8f + 0.9f * f())
        }
        val tree = town.book[if (t) "hillfir" else "hilltree"]
        for (i in 0 until 120) { val a = f() * TWO_PI; val d = town.radius + 8f + 46f * f(); val x = cos(a) * d; val z = sin(a) * d; val s = 1.1f + 1.1f * f(); val yaw = f() * TWO_PI; val c = tint(tree); if (town.wild(x, z)) o.add(tree, x, z, yaw, s, c, town.height(x, z) - 0.3f) }
        for (i in 0 until 13) { val a = (i + 0.6f * f()) * TWO_PI / 13; val d = 170f + 60f * f(); o.add(town.book["cloud"], cos(a) * d, sin(a) * d, -a + PI_F / 2f, 11f + 9f * f(), 0xFFFFFF, 34f + 42f * f()) }
    }

    companion object {
        private const val CAP = 1400
        /** Gardé pour l'herbe, les collines et les nuages. */
        private const val SPARE = 380
        private const val CELL = 4f; private const val GRID = 48; private const val WIDE = 4f
        private val SIDE_X = floatArrayOf(1f, 1f, 0f, -1f, -1f, -1f, 0f, 1f); private val SIDE_Z = floatArrayOf(0f, 1f, 1f, 1f, 0f, -1f, -1f, -1f)
        val LEAFY = setOf("tree", "roundtree", "fir", "palm", "bush", "corn", "sunflower", "tulip", "daisy", "parasol")
    }
}
