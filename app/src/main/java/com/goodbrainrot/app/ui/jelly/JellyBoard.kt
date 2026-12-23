package com.goodbrainrot.app.ui.jelly

import kotlin.math.abs
import kotlin.math.max
import kotlin.random.Random

// ===========================================================================
// Animaux en gelée — les règles, en Kotlin pur (aucune dépendance Android : les tests jouent tous les niveaux).
//
// Le plateau avance pas à pas : un geste ([trySwap] ou [tryFire]) puis [step] tant qu'il rend quelque chose. Chaque pas
// décrit tout ce qui s'est passé (gelées éclatées, glace fendue, chutes, arrivées) ; l'écran l'anime, puis demande la
// suite. Quand plus rien ne bouge et qu'aucun geste n'est possible, le plateau se remélange tout seul : on n'est
// jamais coincé.
// ===========================================================================

/** Les animaux, dans l'ordre où ils entrent en jeu (les plus différents d'abord), puis l'œuf et l'étoile. */
internal object JKind {
    const val DUCK = 0; const val FROG = 1; const val ELEPHANT = 2; const val PIG = 3; const val LION = 4; const val OWL = 5; const val BEAR = 6
    const val ANIMALS = 7
    /** L'œuf ne s'aligne pas : il descend jusqu'aux paniers. */
    const val EGG = 7
    /** L'étoile arc-en-ciel, née de cinq animaux alignés. */
    const val STAR = 8
}

/** Pouvoirs : anneau couché (toute la ligne), anneau debout (toute la colonne), ballon (tout autour), étoile. */
internal object JPower { const val NONE = 0; const val ROW = 1; const val COL = 2; const val PUFF = 3; const val STAR = 4 }

internal class JPiece(val id: Int, var kind: Int, var power: Int = JPower.NONE)

/** Ce qu'il faut réussir. */
internal enum class JGoalType { ANIMAL, ICE, HONEY, BALLOON, EGG, POWER }
internal class JGoal(val type: JGoalType, val kind: Int, val count: Int) {
    var done = 0
    val left: Int get() = max(0, count - done)
    val complete: Boolean get() = done >= count
}

/** Une gelée qui éclate : [delay] en « cases » (l'onde d'un anneau court le long de la ligne). */
internal class JClear(val cell: Int, val id: Int, val kind: Int, val power: Int, val delay: Float, val collected: Boolean)
internal class JBorn(val cell: Int, val id: Int, val kind: Int, val power: Int, val from: IntArray)
internal class JHit(val type: JGoalType, val cell: Int, val left: Int, val delay: Float)
internal class JBlast(val power: Int, val cell: Int, val kind: Int, val delay: Float, val reach: Int)
internal class JFall(val id: Int, val from: Int, val to: Int)
/** Une arrivée : [above] rangées au-dessus du plateau, ou 0 si elle gonfle sur place (sous un obstacle). */
internal class JSpawn(val id: Int, val kind: Int, val cell: Int, val above: Int)

/** Un pas : [combo] = rang dans la réaction en chaîne (1 = le geste lui-même). */
internal class JStep(val combo: Int) {
    val clears = ArrayList<JClear>(); val born = ArrayList<JBorn>(); val hits = ArrayList<JHit>(); val blasts = ArrayList<JBlast>()
    val eggs = ArrayList<JClear>(); val falls = ArrayList<JFall>(); val spawns = ArrayList<JSpawn>()
    /** Nombre d'alignements de ce pas. */
    var groups = 0
    var points = 0
}

/** Un geste possible : échange de [a] et [b], ou toucher d'un pouvoir ([b] = -1). */
internal class JMove(val a: Int, val b: Int, val value: Float)

internal class JellyBoard(
    val w: Int, val h: Int,
    val open: BooleanArray, val ice: IntArray, val honey: IntArray, val balloon: BooleanArray,
    /** Animaux présents dans ce niveau. */
    val kinds: IntArray,
    val goals: List<JGoal>,
    private val rnd: Random,
    /** Part des arrivées choisies pour plaire (animal demandé, ou même animal qu'à côté : plus de cascades). */
    private val luck: Float = 0.15f
) {
    val n = w * h
    val cells = arrayOfNulls<JPiece>(n)
    var score = 0; private set
    var moves = 0; private set
    var bestCombo = 0; private set
    private var nextId = 1
    private var combo = 0
    private var swapA = -1; private var swapB = -1
    /** Pouvoirs déclenchés par le geste, à faire partir au prochain pas : case, puis réglage. */
    private var pending: (() -> Unit)? = null

    fun cx(c: Int) = c % w
    fun cy(c: Int) = c / w
    fun at(x: Int, y: Int): Int = if (x in 0 until w && y in 0 until h) y * w + x else -1
    private fun fixed(c: Int) = balloon[c] || (ice[c] > 0 && cells[c] != null)
    fun movable(c: Int): Boolean = c in 0 until n && open[c] && !balloon[c] && ice[c] == 0 && cells[c] != null
    val won: Boolean get() = goals.isNotEmpty() && goals.all { it.complete }

    init { deal() }

    // ------------------------------------------------------------------ mise en place
    private fun deal() {
        for (c in 0 until n) if (open[c] && !balloon[c]) {
            var k: Int; var tries = 0
            do { k = kinds[rnd.nextInt(kinds.size)]; tries++ } while (tries < 40 && makesRun(c, k))
            cells[c] = JPiece(nextId++, k)
        }
        goals.firstOrNull { it.type == JGoalType.EGG }?.let { g ->
            // les premiers œufs attendent en haut
            val tops = (0 until w).mapNotNull { x -> (0 until h).map { at(x, it) }.firstOrNull { open[it] && !fixed(it) } }.shuffled(rnd)
            for (c in tops.take(minOf(EGGS_AT_ONCE, g.count))) cells[c]!!.kind = JKind.EGG
        }
        if (!hasMove()) reshuffle()
    }

    /** Poser [k] en [c] ferait-il un alignement avec ce qui est déjà posé à gauche et au-dessus (ou autour) ? */
    private fun makesRun(c: Int, k: Int): Boolean {
        val x = cx(c); val y = cy(c)
        fun same(px: Int, py: Int): Boolean { val q = at(px, py); return q >= 0 && cells[q]?.kind == k }
        var a = 0; var i = 1; while (same(x - i, y)) { a++; i++ }; i = 1; while (same(x + i, y)) { a++; i++ }
        if (a >= 2) return true
        a = 0; i = 1; while (same(x, y - i)) { a++; i++ }; i = 1; while (same(x, y + i)) { a++; i++ }
        return a >= 2
    }

    // ------------------------------------------------------------------ gestes
    fun adjacent(a: Int, b: Int) = abs(cx(a) - cx(b)) + abs(cy(a) - cy(b)) == 1

    /** Le geste donne-t-il quelque chose ? (sinon les deux gelées reviennent à leur place, sans reproche) */
    fun swapWorks(a: Int, b: Int): Boolean {
        if (a < 0 || b < 0 || !movable(a) || !movable(b) || !adjacent(a, b)) return false
        val p = cells[a]!!; val q = cells[b]!!
        if (p.power != 0 && q.power != 0) return true
        if ((p.power == JPower.STAR && q.kind < JKind.ANIMALS) || (q.power == JPower.STAR && p.kind < JKind.ANIMALS)) return true
        cells[a] = q; cells[b] = p
        val ok = inRun(a) || inRun(b)
        cells[a] = p; cells[b] = q
        return ok
    }

    private fun inRun(c: Int): Boolean { val k = cells[c]?.kind ?: return false; return k < JKind.ANIMALS && makesRun(c, k) }

    /** Échange deux voisines si cela donne quelque chose ; puis appeler [step] jusqu'à null. */
    fun trySwap(a: Int, b: Int): Boolean {
        if (!swapWorks(a, b)) return false
        val p = cells[a]!!; val q = cells[b]!!
        cells[a] = q; cells[b] = p
        combo = 0; moves++; swapA = b; swapB = a      // (la gelée tenue par le doigt est maintenant en b)
        if ((p.power != 0 && q.power != 0) || p.power == JPower.STAR || q.power == JPower.STAR) pending = { fuse(b, a) }
        return true
    }

    /** Toucher une gelée à pouvoir la fait partir tout de suite. */
    fun tryFire(c: Int): Boolean {
        if (!movable(c) || cells[c]!!.power == 0) return false
        combo = 0; moves++; swapA = c; swapB = -1
        pending = { hit(c, 0f) }
        return true
    }

    // ------------------------------------------------------------------ un pas
    private lateinit var cur: JStep
    private val hitAt = FloatArray(n)              // < 0 : pas touchée pendant ce pas
    private val queue = ArrayDeque<Int>()
    private val touched = BooleanArray(n)          // obstacle déjà entamé pendant ce pas

    /** Marque la case [c] : ce qu'elle contient éclate (ou l'obstacle s'entame), [delay] cases plus tard. */
    private fun hit(c: Int, delay: Float) {
        if (c < 0 || !open[c] || hitAt[c] >= 0f) return
        hitAt[c] = delay; queue.add(c)
    }

    private fun blast(power: Int, c: Int, kind: Int, delay: Float, reach: Int) {
        cur.blasts.add(JBlast(power, c, kind, delay, reach))
        val x = cx(c); val y = cy(c)
        when (power) {
            JPower.ROW -> for (dy in -reach..reach) for (i in 0 until w) hit(at(i, y + dy), delay + abs(i - x) + 0.01f)
            JPower.COL -> for (dx in -reach..reach) for (i in 0 until h) hit(at(x + dx, i), delay + abs(i - y) + 0.01f)
            JPower.PUFF -> for (dy in -reach..reach) for (dx in -reach..reach)
                if (abs(dx) + abs(dy) <= reach * 2 - (if (reach > 1) 1 else 0)) hit(at(x + dx, y + dy), delay + max(abs(dx), abs(dy)) * 0.8f)
            JPower.STAR -> {
                val all = (0 until n).filter { cells[it]?.kind == kind }
                all.forEachIndexed { i, q -> hit(q, delay + 1.5f + i * 0.45f) }
            }
        }
    }

    /** L'animal le plus présent : la cible d'une étoile touchée sans voisine. */
    private fun commonest(): Int {
        val want = goals.firstOrNull { it.type == JGoalType.ANIMAL && !it.complete && cells.any { p -> p?.kind == it.kind } }
        return want?.kind ?: kinds.maxBy { k -> cells.count { it?.kind == k } }
    }

    /** Deux pouvoirs réunis (ou une étoile et un animal) : [a] = la gelée tenue par le doigt. */
    private fun fuse(a: Int, b: Int) {
        val p = cells[a]!!; val q = cells[b]!!
        val pp = p.power; val qp = q.power
        fun spend(c: Int) { cells[c]!!.power = JPower.NONE }
        when {
            pp == JPower.STAR && qp == JPower.STAR -> {
                spend(a); spend(b)
                cur.blasts.add(JBlast(JPower.STAR, a, -1, 0f, 9))
                for (c in 0 until n) hit(c, 0.6f + 0.55f * (abs(cx(c) - cx(a)) + abs(cy(c) - cy(a))))
            }
            pp == JPower.STAR || qp == JPower.STAR -> {
                val s = if (pp == JPower.STAR) a else b; val o = if (s == a) b else a
                val k = cells[o]!!.kind; val pow = cells[o]!!.power
                spend(s); hit(s, 0f)
                // l'étoile donne le pouvoir de sa voisine à tous ses semblables, puis tout part
                if (pow != 0) for (c in 0 until n) { val r = cells[c]; if (r != null && r.kind == k && r.power == 0)
                    r.power = if (pow == JPower.PUFF) pow else if (rnd.nextBoolean()) JPower.ROW else JPower.COL }
                blast(JPower.STAR, s, k, 0f, 0)
            }
            pp == JPower.PUFF && qp == JPower.PUFF -> { spend(a); spend(b); hit(a, 0f); hit(b, 0f); blast(JPower.PUFF, a, p.kind, 0f, 2) }
            pp == JPower.PUFF || qp == JPower.PUFF -> { spend(a); spend(b); hit(a, 0f); hit(b, 0f); blast(JPower.ROW, a, p.kind, 0f, 1); blast(JPower.COL, a, p.kind, 0f, 1) }
            else -> { spend(a); spend(b); hit(a, 0f); hit(b, 0f); blast(JPower.ROW, a, p.kind, 0f, 0); blast(JPower.COL, a, p.kind, 0f, 0) }
        }
    }

    private class Group(val cells: IntArray, val kind: Int, val run: Int, val horizontal: Boolean, val bent: Boolean)

    /** Alignements présents : les lignes et colonnes qui se croisent ne font qu'un. */
    private fun groups(): List<Group> {
        val runs = ArrayList<Pair<IntArray, Boolean>>()
        for (dir in 0..1) {
            val outer = if (dir == 0) h else w; val inner = if (dir == 0) w else h
            for (o in 0 until outer) {
                var i = 0
                while (i < inner) {
                    val c = if (dir == 0) at(i, o) else at(o, i)
                    val k = cells[c]?.kind ?: -1
                    var j = i + 1
                    while (j < inner && k in 0 until JKind.ANIMALS && cells[if (dir == 0) at(j, o) else at(o, j)]?.kind == k) j++
                    if (k in 0 until JKind.ANIMALS && j - i >= 3) runs.add(IntArray(j - i) { if (dir == 0) at(i + it, o) else at(o, i + it) } to (dir == 0))
                    i = j
                }
            }
        }
        val out = ArrayList<Group>(); val used = BooleanArray(runs.size)
        for (r in runs.indices) {
            if (used[r]) continue
            used[r] = true
            val set = LinkedHashSet<Int>().apply { runs[r].first.forEach { add(it) } }
            var best = runs[r]; var hor = runs[r].second; var ver = !runs[r].second; var grew = true
            while (grew) {
                grew = false
                for (s in runs.indices) if (!used[s] && runs[s].first.any { it in set }) {
                    used[s] = true; grew = true; runs[s].first.forEach { set.add(it) }
                    if (runs[s].second) hor = true else ver = true
                    if (runs[s].first.size > best.first.size) best = runs[s]
                }
            }
            out.add(Group(set.toIntArray(), cells[runs[r].first[0]]!!.kind, best.first.size, best.second, hor && ver))
        }
        return out
    }

    /** Le pas suivant de la réaction, ou null quand tout est calme (le plateau a alors toujours un geste possible). */
    fun step(): JStep? {
        val found = groups()
        val act = pending; pending = null
        val eggs = if (found.isEmpty() && act == null) eggsHome() else emptyList()
        if (found.isEmpty() && act == null && eggs.isEmpty()) { swapA = -1; swapB = -1; combo = 0; return null }
        combo++
        val s = JStep(combo); cur = s
        s.groups = found.size
        hitAt.fill(-1f); touched.fill(false); queue.clear()

        for (c in eggs) {
            s.eggs.add(JClear(c, cells[c]!!.id, JKind.EGG, 0, 0f, true)); cells[c] = null
            goals.firstOrNull { it.type == JGoalType.EGG }?.let { it.done++ }
        }
        val births = ArrayList<Triple<Int, Int, Group>>()          // case, pouvoir, alignement
        for (g in found) {
            for (c in g.cells) hit(c, 0f)
            val power = when { g.run >= 5 -> JPower.STAR; g.bent -> JPower.PUFF; g.run == 4 -> if (swapA >= 0 && swapB >= 0) (if (cy(swapA) == cy(swapB)) JPower.ROW else JPower.COL)
                else if (g.horizontal) JPower.COL else JPower.ROW; else -> JPower.NONE }
            if (power != 0) {
                val free = g.cells.filter { ice[it] == 0 && !hadIce[it] }
                val c = when { swapA in free -> swapA; swapB in free -> swapB; else -> free.getOrNull(free.size / 2) ?: -1 }
                if (c >= 0) births.add(Triple(c, power, g))
            }
            // l'onde de l'alignement fend la glace et éclate les ballons d'à côté
            for (c in g.cells) for (d in DIRS) { val q = at(cx(c) + d[0], cy(c) + d[1]); if (q >= 0 && (balloon[q] || ice[q] > 0)) chip(q, 0.4f) }
        }
        act?.invoke()

        while (queue.isNotEmpty()) {
            val c = queue.removeFirst(); val t = hitAt[c]
            // un obstacle prend le coup à la place de ce qu'il protège
            if (balloon[c] || ice[c] > 0 || hadIce[c]) { chip(c, t); continue }
            val p = cells[c]
            if (p == null) { sweep(c, t); continue }
            if (p.kind == JKind.EGG) continue
            sweep(c, t)
            val pow = p.power
            if (pow != 0) { p.power = 0; blast(pow, c, if (pow == JPower.STAR) commonest() else p.kind, t, if (pow == JPower.PUFF) 1 else 0) }
            var wanted = false
            for (g in goals) if (g.type == JGoalType.ANIMAL && g.kind == p.kind && !g.complete) { g.done++; wanted = true; break }
            s.clears.add(JClear(c, p.id, p.kind, pow, t, wanted))
            cells[c] = null
        }
        hadIce.fill(false)
        for ((c, power, g) in births) {
            if (cells[c] != null) continue
            val p = JPiece(nextId++, if (power == JPower.STAR) JKind.STAR else g.kind, power)
            cells[c] = p
            s.born.add(JBorn(c, p.id, p.kind, power, g.cells))
            goals.firstOrNull { it.type == JGoalType.POWER && !it.complete }?.let { it.done++ }
        }
        s.points = (s.clears.size + s.hits.size + 5 * s.eggs.size) * 10 * combo
        score += s.points
        bestCombo = max(bestCombo, combo)
        gravity(s)
        swapA = -1; swapB = -1
        return s
    }

    private val hadIce = BooleanArray(n)

    /** Entame l'obstacle de la case [c], une seule fois par pas. */
    private fun chip(c: Int, t: Float) {
        if (touched[c]) return
        touched[c] = true
        if (balloon[c]) { balloon[c] = false; count(JGoalType.BALLOON); cur.hits.add(JHit(JGoalType.BALLOON, c, 0, t)) }
        else if (ice[c] > 0) { ice[c]--; hadIce[c] = true; if (ice[c] == 0) count(JGoalType.ICE); cur.hits.add(JHit(JGoalType.ICE, c, ice[c], t)) }
    }
    /** Le miel d'une case part quand une gelée y éclate. */
    private fun sweep(c: Int, t: Float) {
        if (honey[c] > 0) { honey[c]--; if (honey[c] == 0) count(JGoalType.HONEY); cur.hits.add(JHit(JGoalType.HONEY, c, honey[c], t)) }
    }
    private fun count(type: JGoalType) { goals.firstOrNull { it.type == type && !it.complete }?.let { it.done++ } }

    /** Les œufs arrivés tout en bas de leur colonne : ils tombent dans le panier. */
    private fun eggsHome(): List<Int> = (0 until w).mapNotNull { x ->
        val c = (h - 1 downTo 0).map { at(x, it) }.firstOrNull { open[it] } ?: return@mapNotNull null
        if (cells[c]?.kind == JKind.EGG && ice[c] == 0) c else null
    }

    private fun gravity(s: JStep) {
        for (x in 0 until w) {
            // on remplit du bas vers le haut ; un obstacle coupe la colonne
            val col = (h - 1 downTo 0).map { at(x, it) }.filter { open[it] }
            var i = 0
            while (i < col.size) {
                if (fixed(col[i])) { i++; continue }
                var j = i; while (j < col.size && !fixed(col[j])) j++
                val top = j == col.size
                var write = i
                for (r in i until j) { val p = cells[col[r]] ?: continue
                    if (write != r) { cells[col[write]] = p; cells[col[r]] = null; s.falls.add(JFall(p.id, col[r], col[write])) }
                    write++ }
                var above = 1
                for (r in write until j) {
                    val k = if (top && wantEgg()) JKind.EGG else pick(col[r], s.combo)
                    val p = JPiece(nextId++, k); cells[col[r]] = p
                    s.spawns.add(JSpawn(p.id, k, col[r], if (top) above++ else 0))
                }
                i = j
            }
        }
    }

    private fun wantEgg(): Boolean {
        val g = goals.firstOrNull { it.type == JGoalType.EGG } ?: return false
        val on = cells.count { it?.kind == JKind.EGG }
        return on < minOf(EGGS_AT_ONCE, g.left) && rnd.nextInt(3) == 0
    }

    private fun pick(c: Int, combo: Int): Int {
        // au bout d'une longue cascade, le calme revient : les arrivées ne s'alignent plus toutes seules
        if (combo >= CALM_COMBO) { repeat(12) { val k = kinds[rnd.nextInt(kinds.size)]; if (!makesRun(c, k)) return k } }
        if (rnd.nextFloat() < luck) {
            val want = goals.filter { it.type == JGoalType.ANIMAL && !it.complete }
            if (want.isNotEmpty() && rnd.nextBoolean()) return want[rnd.nextInt(want.size)].kind
            val d = DIRS[rnd.nextInt(4)]; val q = at(cx(c) + d[0], cy(c) + d[1])
            val k = if (q >= 0) cells[q]?.kind ?: -1 else -1
            if (k in 0 until JKind.ANIMALS) return k
        }
        return kinds[rnd.nextInt(kinds.size)]
    }

    // ------------------------------------------------------------------ jamais coincé
    fun hasMove(): Boolean {
        for (c in 0 until n) {
            if (!movable(c)) continue
            if (cells[c]!!.power != 0) return true
            if (cx(c) + 1 < w && swapWorks(c, c + 1)) return true
            if (cy(c) + 1 < h && swapWorks(c, c + w)) return true
        }
        return false
    }

    /**
     * Remélange les animaux libres jusqu'à ce qu'il y ait un geste possible, sans alignement tout fait. Rend les
     * déplacements à animer. Si vraiment rien ne va (presque tout est gelé), une étoile arrive en cadeau.
     */
    fun reshuffle(): List<JFall> {
        val free = (0 until n).filter { movable(it) && cells[it]!!.kind < JKind.ANIMALS && cells[it]!!.power == 0 }
        val from = HashMap<Int, Int>(); for (c in free) from[cells[c]!!.id] = c
        val pieces = free.map { cells[it]!! }.toMutableList()
        for (attempt in 0 until 120) {
            // après beaucoup d'essais, on change aussi quelques animaux
            if (attempt > 60) for (p in pieces) if (rnd.nextInt(3) == 0) p.kind = kinds[rnd.nextInt(kinds.size)]
            pieces.shuffle(rnd)
            free.forEachIndexed { i, c -> cells[c] = pieces[i] }
            if (groups().isEmpty() && hasMove()) return moved(free, from)
        }
        val gift = free.ifEmpty { (0 until n).filter { cells[it] != null && cells[it]!!.kind < JKind.ANIMALS } }
        if (gift.isNotEmpty()) gift[rnd.nextInt(gift.size)].let { c ->
            if (ice[c] > 0) { ice[c] = 0; count(JGoalType.ICE) }
            cells[c]!!.kind = JKind.STAR; cells[c]!!.power = JPower.STAR
        }
        return moved(free, from)
    }
    private fun moved(free: List<Int>, from: Map<Int, Int>) = free.map { JFall(cells[it]!!.id, from.getValue(cells[it]!!.id), it) }

    // ------------------------------------------------------------------ coup de pouce
    /** Tous les gestes possibles, le plus utile au but d'abord. */
    fun possibleMoves(): List<JMove> {
        val out = ArrayList<JMove>()
        for (c in 0 until n) {
            if (!movable(c)) continue
            if (cells[c]!!.power != 0) out.add(JMove(c, -1, 5f + powerValue(c)))
            for (q in intArrayOf(if (cx(c) + 1 < w) c + 1 else -1, if (cy(c) + 1 < h) c + w else -1)) if (q >= 0 && swapWorks(c, q)) out.add(JMove(c, q, value(c, q)))
        }
        out.sortByDescending { it.value }
        return out
    }
    fun bestMove(): JMove? = possibleMoves().firstOrNull()

    private fun worth(c: Int): Float {
        var v = 0f
        val k = cells[c]?.kind ?: -1
        for (g in goals) if (!g.complete) when (g.type) {
            JGoalType.ANIMAL -> if (g.kind == k) v += 4f
            JGoalType.HONEY -> if (honey[c] > 0) v += 4f
            JGoalType.EGG -> {
                // sous un œuf : d'autant mieux qu'il est déjà bas
                for (y in 0 until cy(c)) if (cells[at(cx(c), y)]?.kind == JKind.EGG) { v += 3f + 6f * y / h; break }
                if (balloon[c] || ice[c] > 0) v += 2f
            }
            JGoalType.ICE -> if (ice[c] > 0) v += 5f
            JGoalType.BALLOON -> if (balloon[c]) v += 5f
            else -> {}
        }
        return v
    }
    private fun powerValue(c: Int): Float {
        var v = 0f
        when (cells[c]!!.power) {
            JPower.ROW -> for (i in 0 until w) v += worth(at(i, cy(c)))
            JPower.COL -> for (i in 0 until h) v += worth(at(cx(c), i))
            JPower.PUFF -> for (dy in -1..1) for (dx in -1..1) at(cx(c) + dx, cy(c) + dy).let { if (it >= 0) v += worth(it) }
            else -> v += 20f
        }
        return v * 0.8f
    }

    private fun value(a: Int, b: Int): Float {
        val p = cells[a]!!; val q = cells[b]!!
        if (p.power != 0 && q.power != 0) return 40f
        if (p.power == JPower.STAR || q.power == JPower.STAR) return 25f
        cells[a] = q; cells[b] = p
        var v = 0f
        for (g in groups()) {
            if (a !in g.cells && b !in g.cells) continue
            v += g.cells.size
            if (g.run >= 5) v += 12f else if (g.bent) v += 8f else if (g.run == 4) v += 6f
            if (g.cells.size > 3 && goals.any { it.type == JGoalType.POWER && !it.complete }) v += 20f
            for (c in g.cells) {
                v += worth(c)
                for (d in DIRS) { val o = at(cx(c) + d[0], cy(c) + d[1]); if (o >= 0 && (balloon[o] || ice[o] > 0)) v += worth(o) }
            }
        }
        cells[a] = p; cells[b] = q
        return v
    }

    companion object {
        const val EGGS_AT_ONCE = 3
        const val CALM_COMBO = 9
        private val DIRS = arrayOf(intArrayOf(1, 0), intArrayOf(-1, 0), intArrayOf(0, 1), intArrayOf(0, -1))
    }
}
