package com.goodbrainrot.app.ui.alive

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** À quoi sert un membre : [LEG] porte, [ARM] balance, [TOP] (cornes, cheveux, chapeau, tête) suit, [TAIL] traîne derrière, [SPINE] relie. */
internal enum class Role { LEG, ARM, TOP, TAIL, SPINE }

/** Un os : son articulation et sa direction au repos (points, y vers le haut), son parent, son membre et son rang dedans. */
internal class Bone(val x: Float, val y: Float, val dx: Float, val dy: Float, val len: Float, val parent: Int, val limb: Int, val k: Int)

/** Un membre deviné : ses os (à la suite), sa longueur, sa demi-épaisseur, son bout (points, y vers le haut). */
internal class Limb(val role: Role, val bone: Int, val count: Int, val len: Float, val thick: Float, val rootX: Float, val rootY: Float, val tipX: Float, val tipY: Float)

/**
 * Le squelette deviné d'une silhouette. Le cœur est le plus grand cercle qui tient dedans ; un membre est ce qui dépasse :
 * on va chercher le point le plus loin en restant dans le papier, on y trace un chemin par le milieu, et l'on recommence
 * tant que quelque chose dépasse encore. Un gribouillis rond n'a pas de membre : il sautille.
 *
 * Repère : points de la feuille, y vers le HAUT (l'opposé de celui de la feuille).
 */
internal class Skeleton(val bones: List<Bone>, val limbs: List<Limb>, val coreX: Float, val coreY: Float, val coreR: Float, val left: Float, val right: Float, val top: Float, val bottom: Float,
                        /** Par case : os principal et position le long du membre (en os, 0 : l'attache). */ val owner: IntArray, val along: FloatArray) {
    val legs = limbs.filter { it.role == Role.LEG }.sortedBy { it.rootX }
    val height get() = top - bottom
    val width get() = right - left

    private class Node(val cell: Int, val up: Int, val r: Float) { var tips = 0; val kids = ArrayList<Int>(3) }
    private class Seg(val nodes: List<Int>, val from: Int, val parent: Int) { var bone = -1; var bones = 0; var limb = -1 }

    companion object {
        private const val LIMBS = 10

        fun of(c: Cutout): Skeleton {
            val w = c.w; val n = c.field.size; val dt = FloatArray(n) { max(0f, c.field[it] / CELL) }
            var core = 0; for (i in 0 until n) if (dt[i] > dt[core] + 0.05f) core = i
            var x0 = w; var x1 = 0; var y0 = c.h; var y1 = 0
            for (i in 0 until n) if (dt[i] > 0f) { val x = i % w; val y = i / w; x0 = min(x0, x); x1 = max(x1, x); y0 = min(y0, y); y1 = max(y1, y) }
            val tall = y1 - y0 + 1f; val size = max(tall, x1 - x0 + 1f); val R = dt[core]; val least = max(8f, max(0.24f * R, 0.055f * size))
            val nodes = ArrayList<Node>().apply { add(Node(core, -1, R)) }; val nodeAt = IntArray(n) { -1 }; nodeAt[core] = 0
            val flow = Flow(w, dt)
            // le corps : tout ce que couvrent les cercles presque aussi grands que le cœur, sans aller trop loin de lui (un
            // serpent, un long dos restent souples) ; ce qui en sort est un membre
            flow.run(listOf(core), false)
            val fat = 0.55f * R; val span = Grid.distance(BooleanArray(n) { dt[it] >= fat }, w, c.h)
            val body = BooleanArray(n) { dt[it] > 0f && span[it] < fat && flow.d[it] < 2.6f * R }
            flow.run((0 until n).filter { body[it] }, false); val away = flow.d.copyOf()
            for (round in 0 until LIMBS + 4) {
                // le point qui dépasse le plus, au-delà du cercle de l'endroit d'où il part
                flow.run(nodes.map { it.cell }, false)
                var tip = -1; var best = least
                for (i in 0 until n) if (away[i] >= least * 0.8f && away[i] < Flow.FAR && flow.d[i] < Flow.FAR) { val p = flow.d[i] - 1.12f * dt[flow.src[i]]; if (p > best) { best = p; tip = i } }
                if (tip < 0) break
                flow.run(nodes.map { it.cell }, true)
                val path = ArrayList<Int>(); var p = tip; while (nodeAt[p] < 0) { path.add(p); p = flow.from[p]; if (p < 0) break }
                if (p < 0) break
                var up = nodeAt[p]
                for (q in path.asReversed()) { nodeAt[q] = nodes.size; nodes[up].kids.add(nodes.size); nodes.add(Node(q, up, dt[q])); up = nodeAt[q] }
            }
            // ---- les tronçons, du cœur vers les bouts
            val alive = BooleanArray(nodes.size) { true }
            fun count() { for (e in nodes) e.tips = 0; for (i in nodes.indices.reversed()) { val e = nodes[i]; if (!alive[i]) continue; if (e.kids.none { alive[it] }) e.tips = 1; if (e.up >= 0) nodes[e.up].tips += e.tips } }
            fun segments(): List<Seg> {
                count(); val out = ArrayList<Seg>(); val todo = ArrayDeque<Pair<Int, Int>>(); todo.add(0 to -1)
                while (todo.isNotEmpty()) { val (j, parent) = todo.removeFirst()
                    for (k in nodes[j].kids) { if (!alive[k]) continue; val run = ArrayList<Int>(); var q = k; while (true) { run.add(q); val a = nodes[q].kids.filter { alive[it] }; if (a.size != 1) break; q = a[0] }
                        out.add(Seg(run, j, parent)); if (nodes[q].kids.any { alive[it] }) todo.add(q to out.size - 1) } }
                return out
            }
            // des doigts, des orteils, un pied en travers : le bout d'un membre, pas des membres
            var segs = segments()
            while (true) {
                val small = segs.filter { s -> s.parent >= 0 && nodes[s.nodes.last()].kids.none { alive[it] } && s.nodes.size < 0.17f * size && s.nodes.size < 0.62f * segs[s.parent].nodes.size }.minByOrNull { it.nodes.size } ?: break
                for (q in small.nodes) alive[q] = false
                segs = segments()
            }
            // ---- les os : chaque tronçon commence au bord du cercle d'où il part
            fun X(q: Int) = c.x(nodes[q].cell)
            fun Y(q: Int) = -c.y(nodes[q].cell)
            val bones = ArrayList<Bone>(); val limbs = ArrayList<Limb>(); val owner = IntArray(n); val along = FloatArray(n)
            bones.add(Bone(X(0), Y(0), 0f, 1f, R * CELL, -1, -1, 0))
            val bottom = -(y1 - RIM + 1f) * CELL; val top = -(y0 - RIM).toFloat() * CELL; val seedCells = ArrayList<Int>(); val seedBone = HashMap<Int, Int>(); val seedAt = HashMap<Int, Float>()
            seedCells.add(core); seedBone[core] = 0
            fun legs(s: Seg): Boolean { val q = s.nodes.last(); val a = nodes[q].kids.filter { alive[it] }; return if (a.isEmpty()) isLeg(X(s.from), Y(s.from), X(q), Y(q), bottom, tall * CELL) else segs.any { it.from == q && legs(it) } }
            for (s in segs) {
                val j = s.from; val reach = 0.75f * min(nodes[j].r, fat)
                val run = s.nodes.dropWhile { body[nodes[it].cell] || !body[nodes[j].cell] && hypot(X(it) - X(j), Y(it) - Y(j)) < reach * CELL }
                val mother = if (s.parent < 0) 0 else segs[s.parent].let { if (it.bones > 0) it.bone + it.bones - 1 else if (it.parent < 0) 0 else it.bone }
                s.bone = mother; for (q in s.nodes) { seedCells.add(nodes[q].cell); seedBone[nodes[q].cell] = mother }
                if (run.size < 5) continue
                val leaf = nodes[s.nodes.last()].kids.none { alive[it] }
                // longueur vraie, le long du chemin lissé
                val px = smooth(FloatArray(run.size) { X(run[it]) }); val py = smooth(FloatArray(run.size) { Y(run[it]) }); val arc = FloatArray(run.size)
                for (i in 1 until run.size) arc[i] = arc[i - 1] + hypot(px[i] - px[i - 1], py[i] - py[i - 1])
                val len = arc.last(); if (leaf && len < 0.085f * size * CELL) continue
                val thick = run.map { nodes[it].r }.sorted()[run.size / 2] * CELL
                val m = (len / max(1.7f * thick, 34f)).let { (it + 0.5f).toInt() }.coerceIn(1, if (leaf) 4 else 3)
                s.bone = bones.size; s.bones = m; s.limb = limbs.size
                fun at(d: Float): Int { var i = 0; while (i < run.size - 1 && arc[i] < d) i++; return i }
                for (b in 0 until m) { val a = at(len * b / m); val e = at(len * (b + 1) / m); val l = max(hypot(px[e] - px[a], py[e] - py[a]), 1f); bones.add(Bone(px[a], py[a], (px[e] - px[a]) / l, (py[e] - py[a]) / l, l, if (b == 0) mother else bones.size - 1, limbs.size, b)) }
                val rx = px[0]; val ry = py[0]; val tx = px.last(); val ty = py.last(); val dx = tx - rx; val dy = ty - ry
                val role = when {
                    !leaf && legs(s) -> Role.SPINE
                    isLeg(rx, ry, tx, ty, bottom, tall * CELL) -> Role.LEG
                    dy > abs(dx) * 0.9f || thick > 0.45f * R * CELL && dy > 0f -> Role.TOP
                    else -> Role.ARM
                }
                limbs.add(Limb(role, s.bone, m, len, thick, rx, ry, tx, ty))
                for (i in run.indices) { seedBone[nodes[run[i]].cell] = s.bone; seedAt[nodes[run[i]].cell] = arc[i] / len * m }
            }
            // une queue : un bras seul de son côté, sur un animal à quatre pattes
            val nl = limbs.count { it.role == Role.LEG }
            if (nl >= 3 && x1 - x0 > 1.05f * tall) for (i in limbs.indices) { val l = limbs[i]; val mid = limbs.filter { it.role == Role.LEG }.let { q -> q.minOf { it.rootX } to q.maxOf { it.rootX } }
                if ((l.role == Role.ARM || l.role == Role.TOP) && l.len > 2.5f * l.thick && l.thick < 0.6f * R * CELL && (l.rootX < mid.first + 20f || l.rootX > mid.second - 20f) && l.len > 0.22f * size * CELL) limbs[i] = Limb(Role.TAIL, l.bone, l.count, l.len, l.thick, l.rootX, l.rootY, l.tipX, l.tipY) }
            // ---- chaque case suit le membre dont elle est la plus proche en restant dans le papier
            flow.run(seedCells, false)
            for (i in 0 until n) if (dt[i] > 0f && flow.d[i] < Flow.FAR) { val s = flow.src[i]; owner[i] = seedBone[s]!!; along[i] = seedAt[s] ?: -1f }
            return Skeleton(bones, limbs, X(0), Y(0), R * CELL, (x0 - RIM).toFloat() * CELL, (x1 - RIM + 1f) * CELL, top, bottom, owner, along)
        }

        /** Une jambe descend, et son bout est tout en bas. */
        private fun isLeg(rx: Float, ry: Float, tx: Float, ty: Float, bottom: Float, tall: Float) = ty - bottom < 0.20f * tall && ry - ty > 0.45f * abs(tx - rx) && ry - ty > 0.05f * tall

        private fun smooth(a: FloatArray): FloatArray { var v = a; repeat(4) { val b = v.copyOf(); for (i in 1 until v.size - 1) b[i] = (v[i - 1] + 2f * v[i] + v[i + 1]) / 4f; v = b }; return v }
    }
}

/** Plus courts chemins à l'intérieur du papier, depuis plusieurs cases à la fois. */
internal class Flow(private val w: Int, private val dt: FloatArray) {
    val d = FloatArray(dt.size); val src = IntArray(dt.size); val from = IntArray(dt.size)
    private var hk = FloatArray(4096); private var hv = IntArray(4096); private var n = 0
    private fun push(k: Float, v: Int) {
        if (n == hk.size) { hk = hk.copyOf(n * 2); hv = hv.copyOf(n * 2) }
        var i = n++; while (i > 0) { val p = (i - 1) / 2; if (hk[p] <= k) break; hk[i] = hk[p]; hv[i] = hv[p]; i = p }; hk[i] = k; hv[i] = v
    }
    private fun pop(): Int {
        val v = hv[0]; n--; val k = hk[n]; val x = hv[n]; var i = 0
        while (true) { var c = 2 * i + 1; if (c >= n) break; if (c + 1 < n && hk[c + 1] < hk[c]) c++; if (hk[c] >= k) break; hk[i] = hk[c]; hv[i] = hv[c]; i = c }
        hk[i] = k; hv[i] = x; return v
    }
    /** [middle] : le chemin préfère le milieu du papier à ses bords ; sinon, la vraie distance. */
    fun run(starts: List<Int>, middle: Boolean) {
        d.fill(FAR); src.fill(-1); from.fill(-1); n = 0
        for (s in starts) { d[s] = 0f; src[s] = s; push(0f, s) }
        while (n > 0) {
            val k = hk[0]; val c = pop(); if (k > d[c]) continue
            for (j in 0..7) {
                val q = c + DX[j] + DY[j] * w; if (q < 0 || q >= d.size || dt[q] <= 0f) continue
                val step = if (j < 4) 1f else 1.4142f; val e = k + if (middle) step * (1f + 60f / (dt[q] * dt[q] + 0.2f)) else step
                if (e < d[q]) { d[q] = e; src[q] = src[c]; from[q] = c; push(e, q) }
            }
        }
    }
    companion object { const val FAR = 1e8f; private val DX = intArrayOf(1, -1, 0, 0, 1, 1, -1, -1); private val DY = intArrayOf(0, 0, 1, -1, 1, -1, 1, -1) }
}
