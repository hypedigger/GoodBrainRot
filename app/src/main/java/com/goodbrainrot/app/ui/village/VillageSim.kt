package com.goodbrainrot.app.ui.village

// ===========================================================================
// Le village aux cerbères — les règles, sans une ligne d'Android. Une pièce par tour ; trois pareilles côte à côte n'en font
// plus qu'une, plus belle, là où la dernière a été posée. Les cerbères se promènent et prennent la place ; coincés, ils prennent feu,
// et trois feux voisins font une grotte à la gueule ouverte. Le hasard fait partie de l'état : reprendre son coup ne change pas la suite.
// ===========================================================================

/** Ce qui peut se trouver sur une case, ou dans la main ([SEED] et [BONE] n'existent que dans la main). */
internal enum class Piece(val points: Int) {
    NONE(0), GRASS(0), BUSH(10), TREE(30), HOUSE(100), MANOR(300), CASTLE(1000), PALACE(3000),
    /** Un cerbère éveillé. */
    DOG(0),
    /** Un cerbère coincé (un feu à trois têtes), la grotte en gueule de chien, puis le mont aux trois têtes de lave. */
    SLEEPER(5), KENNEL(80), GUARDIAN(500),
    /** Graine magique : devient ce qui manque. Os : change un cerbère en feu, où qu'il soit. */
    SEED(0), BONE(0);

    /** Ce que trois pareilles deviennent ; null : elles restent comme elles sont. */
    val next: Piece? get() = when (this) {
        GRASS -> BUSH; BUSH -> TREE; TREE -> HOUSE; HOUSE -> MANOR; MANOR -> CASTLE; CASTLE -> PALACE
        SLEEPER -> KENNEL; KENNEL -> GUARDIAN; else -> null
    }
}

/** [dogs] : cerbères éveillés au plus ; [calm] : tours sans cerbère au début ; [walk] : chance qu'un cerbère bouge à chaque tour. */
internal class VillageMode(val dogs: Int, val calm: Int, val walk: Float, val dogOdds: Int) {
    companion object {
        /** Doux, normal, corsé (voir AgeRules). */
        val ALL = listOf(VillageMode(2, 7, 0.6f, 10), VillageMode(4, 4, 0.85f, 15), VillageMode(6, 2, 1f, 19))
    }
}

/** Ce qui vient de se passer, dans l'ordre : l'écran le rejoue. Une case vaut ligne × côté + colonne. */
internal sealed class Ev {
    class Put(val cell: Int, val piece: Piece, val id: Int = 0) : Ev()
    /** [from] glissent vers [to], qui devient [piece] ; [chain] : 1, puis 2, 3… quand une fusion en entraîne une autre. */
    class Merge(val from: List<Int>, val to: Int, val piece: Piece, val points: Int, val chain: Int) : Ev()
    class Walk(val id: Int, val from: Int, val to: Int) : Ev()
    class Sleep(val id: Int, val cell: Int, val bone: Boolean) : Ev()
    object Over : Ev()
}

internal class VillageSim(val side: Int, private val mode: VillageMode, seed: Long) {
    private class State(var cells: Array<Piece>, var ids: IntArray, var hand: Piece, var basket: Piece, var score: Int, var turn: Int, var rnd: Long, var nextId: Int, var finest: Piece) {
        fun copy() = State(cells.copyOf(), ids.copyOf(), hand, basket, score, turn, rnd, nextId, finest)
        fun same(o: State) = cells.contentEquals(o.cells) && ids.contentEquals(o.ids) && hand == o.hand && basket == o.basket && score == o.score && turn == o.turn && rnd == o.rnd
    }
    private var s = State(Array(side * side) { Piece.NONE }, IntArray(side * side), Piece.GRASS, Piece.NONE, 0, 0, seed, 1, Piece.GRASS)
    private var before: State? = null

    val hand get() = s.hand; val basket get() = s.basket; val score get() = s.score; val turn get() = s.turn
    /** La plus belle construction de la partie. */
    val finest get() = s.finest
    val canUndo get() = before != null
    val size get() = side * side
    fun at(cell: Int) = s.cells[cell]
    /** Numéro du cerbère de la case, 0 s'il n'y en a pas : le même toute sa vie. */
    fun dog(cell: Int) = s.ids[cell]
    /** Plus une case libre : les cerbères aussi sont tous coincés, donc endormis. */
    val over get() = s.cells.none { it == Piece.NONE }

    private fun next(n: Int): Int { s.rnd = s.rnd * 6364136223846793005L + 1442695040888963407L; return ((s.rnd ushr 33) % n).toInt() }
    private fun awake() = s.cells.count { it == Piece.DOG }
    fun near(cell: Int): List<Int> { val r = cell / side; val c = cell % side; return buildList(4) { if (r > 0) add(cell - side); if (c > 0) add(cell - 1); if (c < side - 1) add(cell + 1); if (r < side - 1) add(cell + side) } }

    /** Les cases qui touchent [cell] de proche en proche et portent [kind] ; [cell] est comptée, quoi qu'elle porte. */
    private fun group(cell: Int, kind: Piece): List<Int> { val seen = LinkedHashSet<Int>(); seen += cell; val todo = ArrayDeque(listOf(cell)); while (todo.isNotEmpty()) for (n in near(todo.removeFirst())) if (s.cells[n] == kind && seen.add(n)) todo += n; return seen.toList() }

    fun start() {
        // un terrain déjà un peu habité, sans trois pareilles côte à côte
        repeat(side * side / 4) {
            val free = s.cells.indices.filter { s.cells[it] == Piece.NONE }; val cell = free[next(free.size)]; val k = next(10)
            val kind = if (k < 6) Piece.GRASS else if (k < 9) Piece.BUSH else Piece.TREE
            if (group(cell, kind).size < 3) s.cells[cell] = kind
        }
        s.hand = deal(); before = null
    }

    private fun deal(): Piece {
        val dogs = awake(); val roll = next(100); val dogOdds = if (s.turn < mode.calm || dogs >= mode.dogs) 0 else mode.dogOdds
        if (roll < dogOdds) return Piece.DOG
        if (roll < dogOdds + 4 && dogs > 0) return Piece.BONE
        val k = next(100); return if (k < 5 && s.turn > 3) Piece.SEED else if (k < 72) Piece.GRASS else if (k < 92) Piece.BUSH else if (k < 98) Piece.TREE else Piece.HOUSE
    }

    /** Peut-on poser la pièce en main ici ? L'os va sur un cerbère éveillé, tout le reste sur une case libre. */
    fun fits(cell: Int) = if (s.hand == Piece.BONE) s.cells[cell] == Piece.DOG else s.cells[cell] == Piece.NONE

    /** Les voisines qui viendraient se fondre si l'on posait la pièce ici (vide : rien ne se passerait). */
    fun preview(cell: Int): List<Int> {
        if (!fits(cell)) return emptyList(); val k = when (s.hand) { Piece.SEED -> bloom(cell); Piece.BONE -> Piece.SLEEPER; else -> s.hand }
        if (k.next == null) return emptyList(); val g = group(cell, k); return if (g.size >= 3) g - cell else emptyList()
    }

    /** Ce que devient la graine : la fusion qui rapporte le plus ; un buisson si rien ne s'assemble. */
    private fun bloom(cell: Int): Piece {
        var best = Piece.BUSH; var top = -1; val keep = s
        for (k in near(cell).map { keep.cells[it] }.distinct()) { if (k.next == null || group(cell, k).size < 3) continue; s = keep.copy(); s.cells[cell] = k; settle(cell, ArrayList()); if (s.score > top) { top = s.score; best = k }; s = keep }
        return best
    }

    /** Pose la pièce en main, puis laisse vivre les cerbères. Rien ne se passe (liste vide) si elle ne va pas là. */
    fun play(cell: Int): List<Ev> {
        if (cell !in s.cells.indices || !fits(cell)) return emptyList()
        before = s.copy(); val out = ArrayList<Ev>()
        when (val h = s.hand) {
            Piece.BONE -> sleep(cell, true, out)
            Piece.DOG -> { s.cells[cell] = h; s.ids[cell] = s.nextId++; out += Ev.Put(cell, h, s.ids[cell]) }
            else -> { val k = if (h == Piece.SEED) bloom(cell) else h; s.cells[cell] = k; out += Ev.Put(cell, k); if (k <= Piece.PALACE && k > s.finest) s.finest = k; settle(cell, out) }
        }
        s.turn++; live(if (s.ids[cell] == s.nextId - 1) cell else -1, out); s.hand = deal(); if (over) out += Ev.Over
        return out
    }

    /** Trois pareilles et plus autour de [cell] : une plus belle, et ainsi de suite tant que cela s'enchaîne. */
    private fun settle(cell: Int, out: MutableList<Ev>) {
        var chain = 1
        while (true) {
            val up = s.cells[cell].next ?: return; val g = group(cell, s.cells[cell]); if (g.size < 3) return
            val rest = g - cell; for (c in rest) { s.cells[c] = Piece.NONE; s.ids[c] = 0 }; s.cells[cell] = up; s.ids[cell] = 0
            val points = up.points * (2 + (g.size - 3) + (chain - 1)) / 2; s.score += points; out += Ev.Merge(rest, cell, up, points, chain); chain++
            if (up <= Piece.PALACE && up > s.finest) s.finest = up
        }
    }

    private fun sleep(cell: Int, bone: Boolean, out: MutableList<Ev>) { s.cells[cell] = Piece.SLEEPER; s.score += Piece.SLEEPER.points; out += Ev.Sleep(s.ids[cell], cell, bone); if (bone) settle(cell, out) }

    /** Les cerbères coincés prennent feu, les autres font un pas ; celui qu'on vient de poser ([fresh]) regarde d'abord autour de lui. */
    private fun live(fresh: Int, out: MutableList<Ev>) {
        val seen = HashSet<Int>()
        for (c in s.cells.indices) if (s.cells[c] == Piece.DOG && c !in seen) {
            val pack = group(c, Piece.DOG); seen += pack; if (pack.any { p -> near(p).any { s.cells[it] == Piece.NONE } }) continue
            val order = pack.sortedBy { s.ids[it] }; for (p in order) sleep(p, false, out); settle(order.last(), out)
            // le dernier venu n'a pas trouvé trois voisins : un autre de la bande en a peut-être
            for (p in order) if (s.cells[p] == Piece.SLEEPER) settle(p, out)
        }
        for (c in s.cells.indices.filter { s.cells[it] == Piece.DOG && it != fresh }.sortedBy { s.ids[it] }) {
            val ways = near(c).filter { s.cells[it] == Piece.NONE }; val go = next(100) < mode.walk * 100f; if (ways.isEmpty() || !go) continue
            val to = ways[next(ways.size)]; s.cells[to] = Piece.DOG; s.ids[to] = s.ids[c]; s.cells[c] = Piece.NONE; s.ids[c] = 0; out += Ev.Walk(s.ids[to], c, to)
        }
    }

    /** La main et le panier s'échangent ; un panier vide garde la pièce, et l'on en reçoit une autre. */
    fun swap() { before = s.copy(); val h = s.hand; if (s.basket == Piece.NONE) s.hand = deal() else s.hand = s.basket; s.basket = h }
    /** Reprend le dernier coup (un seul). */
    fun undo(): Boolean { s = before ?: return false; before = null; return true }

    // ------------------------------------------------------------------ la partie s'enregistre en une ligne, le coup à reprendre aussi
    fun save(): String = listOfNotNull(line(s), before?.let { line(it) }).joinToString("/")
    private fun line(t: State) = listOf(1, side, t.hand.name, t.basket.name, t.score, t.turn, t.rnd, t.nextId, t.finest.name, t.cells.joinToString("") { ('a' + it.ordinal).toString() }, t.ids.joinToString(",")).joinToString(";")

    companion object {
        /** Relit une partie ; null si la ligne est absente ou abîmée : on en commence une neuve. */
        fun load(text: String?, mode: VillageMode): VillageSim? = try {
            val states = text!!.split("/").map { read(it) }; val side = states[0].first; require(states.all { it.first == side })
            VillageSim(side, mode, 0L).also { it.s = states[0].second; it.before = states.getOrNull(1)?.second }
        } catch (_: Exception) { null }
        private fun read(line: String): Pair<Int, State> {
            val p = line.split(";"); require(p.size == 11 && p[0] == "1"); val side = p[1].toInt(); require(side in 3..8)
            val cells = Array(p[9].length) { Piece.entries[p[9][it] - 'a'] }; val ids = p[10].split(",").map { it.toInt() }.toIntArray(); require(cells.size == side * side && ids.size == cells.size); require(cells.none { it == Piece.SEED || it == Piece.BONE })
            require(cells.indices.all { (ids[it] != 0) || cells[it] != Piece.DOG })
            return side to State(cells, ids, Piece.valueOf(p[2]), Piece.valueOf(p[3]), p[4].toInt(), p[5].toInt(), p[6].toLong(), p[7].toInt(), Piece.valueOf(p[8]))
        }
        /** Une petite partie : cinq cases de côté. Une grande : six. */
        const val SMALL = 5; const val LARGE = 6
        fun fresh(side: Int, mode: VillageMode, seed: Long) = VillageSim(side, mode, seed).also { it.start() }
    }
}
