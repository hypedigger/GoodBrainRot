package com.goodbrainrot.app.ui.words

import java.util.Random

/**
 * Le jeu des mots de BrainRot, sans rien savoir de l'écran. On relie des lettres qui se touchent, BrainRot mange le
 * mot, le plateau s'écroule et de nouvelles lettres tombent. Tout ce qu'un coup provoque est raconté par [Meal], dans
 * l'ordre où l'écran le joue. Même graine, mêmes coups : même partie.
 *
 * Nos règles :
 *  - un mot long fait tomber une tuile à saveur (voir [Flavour]) ; un mot court chauffe la cuisine ([heat]), et une
 *    cuisine trop chaude laisse tomber une braise ;
 *  - chaque colonne repose sur un bloc de glace : la première braise qui arrive en bas le fait fondre et s'éteint, la
 *    suivante dans la même colonne finit la partie ;
 *  - BrainRot a une envie ([wish]) : ses lettres tombent plus souvent, et la satisfaire regèle un bloc ;
 *  - secouer le plateau est toujours possible, au prix d'une braise ;
 *  - en mode affamé, son ventre se vide avec le temps : à vide, les braises avancent et une autre tombe.
 */
class WordGame(private val book: WordBook, wishes: List<String>, val mode: Mode = Mode.CALM, seed: Long = System.nanoTime()) {
    enum class Mode { CALM, HUNGRY }

    /** Ce qu'un coup a fait. Les tuiles sont citées par leur [Tile.id]. */
    class Meal {
        var word = ""; var score = 0; var wish = false
        /** Mangées, dans l'ordre du mot ; emportées par une tuile qui éclate ; rongées par les braises ; éteintes. */
        val eaten = ArrayList<Int>(); val burst = ArrayList<Int>(); val burnt = ArrayList<Int>(); val cooled = ArrayList<Int>()
        /** Colonnes dont la glace vient de fondre, de regeler. */
        val melted = ArrayList<Int>(); val frozen = ArrayList<Int>()
        /** Nouvelles tuiles, de bas en haut dans chaque colonne. */
        val fresh = ArrayList<Int>()
        var bonus: Flavour? = null; var ember = false
        /** Le plateau n'avait plus de mot : il a été mélangé gratuitement. */
        var mixed = false
        var levelUp = false; var over = false
        /** La fournée vient de finir : son mot le plus long. */
        var longest = ""
    }

    val board = WordBoard()
    val finder = WordFinder(book)
    private val rnd = Random(seed)
    private var nextId = 0
    private val basket = wishes.filter { it.length in 3..8 && it in book }

    var score = 0; private set
    var level = 1; private set
    /** Points gagnés dans ce lieu, et ce qu'il en faut pour passer au suivant. */
    var inLevel = 0; private set
    val goal get() = goalOf(level)
    var words = 0; private set
    var longest = ""; private set
    /** Le mot le plus long de cette fournée (à longueur égale, le premier trouvé). */
    var longestHere = ""; private set
    var best = 0; private set
    /** La glace sous chaque colonne. */
    val ice = BooleanArray(board.cols) { true }
    var wish = ""; private set
    var heat = 0f; private set
    /** Mode affamé : de 1 (rassasié) à 0. */
    var belly = 1f; private set
    var over = false; private set

    init { wish = pickWish(); for (i in 0 until board.size) board.tiles[i] = newTile(); enrich((0 until board.size).toList()) }

    // ------------------------------------------------------------------ garder une partie en cours
    /** Toute la partie en une ligne ; voir [resume]. */
    fun save(): String = listOf(FORMAT, mode.name, score, level, inLevel, words, longest, best, ice.joinToString("") { if (it) "1" else "0" }, wish, (heat * 1000).toInt(), (belly * 1000).toInt(), longestHere,
        board.tiles.joinToString("") { t -> "${book.letters[t!!.letter]}${t.flavour.ordinal}" }).joinToString(";")

    /** Reprend la partie écrite par [save] ; faux, et rien ne change, si elle n'est pas lisible (autre langue, autre version). */
    fun resume(text: String): Boolean {
        // (une partie gardée avant la 9.8 n'a pas le mot de la fournée)
        val p = text.split(";").let { if (it.size == 13) it.take(12) + "" + it[12] else it }; if (p.size != 14 || p[0] != FORMAT || p[1] != mode.name) return false
        val n = intArrayOf(2, 3, 4, 5, 7, 10, 11).map { p[it].toIntOrNull() ?: return false }
        if (n[1] < 1 || p[8].length != board.cols || p[13].length != 2 * board.size) return false
        val t = List(board.size) { i -> val l = book.letter(p[13][2 * i]); val f = Flavour.entries.getOrNull(p[13][2 * i + 1] - '0'); if (l < 0 || f == null) return false; l to f }
        score = n[0]; level = n[1]; inLevel = n[2]; words = n[3]; longest = p[6]; longestHere = p[12]; best = n[4]; for (c in ice.indices) ice[c] = p[8][c] == '1'
        wish = p[9].takeIf { it in book } ?: pickWish(); heat = n[5] / 1000f; belly = n[6] / 1000f; over = false
        for (i in t.indices) board.tiles[i] = Tile(nextId++, t[i].first, t[i].second)
        return true
    }

    // ------------------------------------------------------------------ jouer
    fun read(path: List<Int>): Found? = finder.read(board, path)

    /** Ce que rapporte ce mot s'il est mangé maintenant. */
    fun worth(f: Found): Int {
        var sum = 0; var times = 1
        for (i in f.path) { val t = board[i]!!; if (t.flavour != Flavour.RAINBOW) sum += book.points[t.letter]; if (t.flavour == Flavour.HONEY) times *= 2 }
        return sum * stretch(f.word.length) * times * (if (f.word == wish) 3 else 1) * 5
    }

    /** Mange le mot écrit par [path] ; nul si ce n'en est pas un. */
    fun eat(path: List<Int>): Meal? {
        if (over) return null
        val f = read(path) ?: return null
        val m = Meal(); m.word = f.word; m.score = worth(f); m.wish = f.word == wish
        words++; if (f.word.length > longest.length) longest = f.word; if (f.word.length > longestHere.length) longestHere = f.word; if (m.score > best) best = m.score
        belly = (belly + 0.16f + 0.09f * (f.word.length - 3)).coerceAtMost(1f)
        // la menthe d'abord : elle éteint les braises qui touchent le mot
        if (path.any { board[it]!!.flavour == Flavour.MINT }) for (i in path) for (j in board.around[i]) if (j !in path) cool(j, m)
        // puis les tuiles qui éclatent emportent leurs voisines
        for (i in path) if (board[i]!!.flavour == Flavour.POP) for (j in board.around[i]) if (j !in path) board[j]?.let { m.burst += it.id; m.score += 5 * book.points[it.letter]; board.tiles[j] = null }
        for (i in path) { m.eaten += board[i]!!.id; board.tiles[i] = null }
        settle()
        burn(m)
        if (m.wish) { ice.indexOfFirst { !it }.let { if (it >= 0) { ice[it] = true; m.frozen += it } }; wish = pickWish() }
        if (!m.over) {
            m.bonus = when (f.word.length) { in 0..4 -> null; 5 -> Flavour.HONEY; 6 -> Flavour.MINT; 7 -> Flavour.POP; else -> Flavour.RAINBOW }
            heat = (heat + heatOf(f.word.length, level)).coerceAtLeast(0f)
            if (heat >= 1f) { heat -= 1f; m.ember = true }
            refill(m)
            gain(m)
        }
        return m
    }

    /** Secoue le plateau : les lettres changent de place, une braise tombe en haut. */
    fun shake(): Meal? {
        if (over) return null
        val m = Meal(); mix(); val top = topPlain()
        if (top.isNotEmpty()) { board[top[rnd.nextInt(top.size)]]!!.flavour = Flavour.EMBER; m.ember = true }
        ensure(m)
        return m
    }

    /** Le temps passe (mode affamé seulement) ; renvoie ce que la faim provoque, sinon nul. */
    fun tick(dt: Float): Meal? {
        if (mode != Mode.HUNGRY || over) return null
        belly -= dt / (34f - 1.6f * (level - 1).coerceAtMost(10))
        if (belly > 0f) return null
        belly = 0.55f
        val m = Meal(); burn(m); if (!m.over) { m.ember = true; refill(m) }
        return m
    }

    // ------------------------------------------------------------------ aider
    /** Un mot facile à montrer : court, connu des enfants, de préférence celui qui mange la braise la plus basse. */
    fun hint(): Found? {
        finder.where(board, wish)?.let { return Found(it, wish, 3) }
        fun rate(p: IntArray, n: Int): Int { var s = -4 * n; for (k in 0 until n) if (board[p[k]]!!.flavour == Flavour.EMBER) s += 3 * (board.rows - board.row(p[k])); return s }
        for (least in 3 downTo 1) finder.best(board, least, if (least == 1) 6 else 5) { p, n, _, _ -> rate(p, n) }?.let { return it }
        return null
    }
    /** Le danger, de 0 à 1 : la braise la plus basse, plus grave si la glace a déjà fondu dessous. BrainRot s'en affole. */
    fun danger(): Float {
        var d = 0f
        for (i in 0 until board.size) if (board[i]?.flavour == Flavour.EMBER) d = maxOf(d, (1f - board.row(i) / (board.rows - 1f)) * (if (ice[board.col(i)]) 0.55f else 1f))
        return d
    }

    // ------------------------------------------------------------------ les conséquences
    private fun cool(i: Int, m: Meal) { val t = board[i] ?: return; if (t.flavour == Flavour.EMBER) { t.flavour = Flavour.PLAIN; m.cooled += t.id } }

    /** Chaque braise ronge la tuile du dessous et descend ; de bas en haut, pour que deux braises superposées descendent ensemble. */
    private fun burn(m: Meal) {
        for (c in 0 until board.cols) {
            var r = 0
            while (r < board.rows) {
                val i = board.at(c, r); val t = board[i]
                if (t?.flavour != Flavour.EMBER) { r++; continue }
                if (r == 0) {
                    if (ice[c]) { ice[c] = false; m.melted += c; t.flavour = Flavour.PLAIN; m.cooled += t.id } else { m.over = true; over = true }
                    r++; continue
                }
                val below = board.at(c, r - 1)
                // la tuile du dessous est une braise qui attend son tour en bas : on ne la ronge pas
                if (board[below]?.flavour == Flavour.EMBER) { r++; continue }
                board[below]?.let { m.burnt += it.id }
                for (k in r - 1 until board.rows - 1) board.tiles[board.at(c, k)] = board.tiles[board.at(c, k + 1)]
                board.tiles[board.at(c, board.rows - 1)] = null
                // la braise est maintenant en r - 1 ; la case r tient la tuile qui la suivait
            }
        }
    }

    private fun settle() {
        for (c in 0 until board.cols) { var to = 0
            for (r in 0 until board.rows) { val t = board.tiles[board.at(c, r)] ?: continue; board.tiles[board.at(c, r)] = null; board.tiles[board.at(c, to++)] = t } }
    }

    private fun topPlain(): List<Int> = (0 until board.cols).map { board.at(it, board.rows - 1) }.filter { board[it]?.flavour == Flavour.PLAIN }

    private fun refill(m: Meal) {
        val holes = (0 until board.size).filter { board[it] == null }
        for (i in holes) board.tiles[i] = newTile()
        enrich(holes)
        // la braise et la saveur tombent avec les nouvelles lettres, dans deux colonnes si possible
        val free = holes.toMutableList()
        fun put(f: Flavour): Boolean { if (free.isEmpty()) return false; val i = free.removeAt(rnd.nextInt(free.size)); board[i]!!.flavour = f; return true }
        if (m.ember) {
            // rien ne tombe (la faim, sans autre braise) : une tuile du haut prend feu toute seule
            val spots = if (free.isEmpty()) topPlain() else { val r = free.maxOf { board.row(it) }; free.filter { board.row(it) == r } }
            m.ember = spots.isNotEmpty(); if (m.ember) { val i = spots[rnd.nextInt(spots.size)]; free.remove(i); board[i]!!.flavour = Flavour.EMBER }
        }
        m.bonus?.let { if (!put(it)) m.bonus = null }
        for (i in holes) m.fresh += board[i]!!.id
        ensure(m)
    }

    private fun gain(m: Meal) {
        score += m.score; inLevel += m.score
        if (inLevel < goal) return
        inLevel = 0; level++; m.levelUp = true; m.longest = longestHere; longestHere = ""; heat = 0f; belly = 1f
        for (c in ice.indices) if (!ice[c]) { ice[c] = true; m.frozen += c }
    }

    // ------------------------------------------------------------------ les lettres
    private fun newTile() = Tile(nextId++, draw())

    /** Une lettre au hasard selon la langue ; assez de voyelles, pas trop, et un coup de pouce aux lettres de l'envie. */
    private fun draw(): Int {
        var vowels = 0; var n = 0; val seen = IntArray(book.letters.size)
        for (t in board.tiles) if (t != null) { n++; seen[t.letter]++; if (book.vowel[t.letter]) vowels++ }
        val share = if (n < 6) 0.42f else vowels.toFloat() / n
        val push = when { share < 0.36f -> 2.2f; share > 0.50f -> 0.45f; else -> 1f }
        var sum = 0f; val w = FloatArray(book.letters.size) { l ->
            var k = book.weight[l] * (if (book.vowel[l]) push else 1f)
            if (seen[l] >= 5) k *= 0.25f
            if (book.points[l] >= 7 && seen[l] > 0) k = 0f                       // jamais deux lettres très rares pareilles
            if (wish.isNotEmpty() && wish.count { it == book.letters[l] } > seen[l]) k = k * 1.6f + 9f
            sum += k; k }
        var x = rnd.nextFloat() * sum
        for (l in w.indices) { x -= w[l]; if (x < 0f) return l }
        return w.indices.maxBy { w[it] }
    }

    /** Refait les tuiles [holes] (pas encore montrées) jusqu'à ce que le plateau offre assez de mots faciles. */
    private fun enrich(holes: List<Int>) {
        val want = plenty(level); var kept: List<Tile>? = null; var most = -1
        repeat(12) {
            val n = finder.count(board, 3, want)
            if (n > most) { most = n; kept = holes.map { board[it]!! } }
            if (n >= want) return
            for (i in holes) board.tiles[i] = null
            for (i in holes) board.tiles[i] = newTile()
        }
        kept?.let { k -> for ((j, i) in holes.withIndex()) board.tiles[i] = k[j] }
    }

    /** Il reste toujours un mot connu ; sinon on mélange, et au pire on écrit un mot facile sur le plateau. */
    private fun ensure(m: Meal) {
        var tries = 0
        while (finder.count(board, 2, 1) == 0) { m.mixed = true; if (++tries > 20) { plant(); return }; mix() }
    }
    private fun mix() {
        val spots = (0 until board.size).filter { board[it]!!.flavour != Flavour.EMBER }; val t = spots.map { board[it]!! }.shuffled(rnd)
        for ((k, i) in spots.withIndex()) board.tiles[i] = t[k]
    }
    private fun plant() {
        val w = basket.firstOrNull { it.length == 3 && 'q' !in it } ?: return
        val c = rnd.nextInt(board.cols)
        for (k in 0..2) { val i = board.at(c, board.rows - 1 - k); board.tiles[i] = Tile(nextId++, book.letter(w[k])) }
    }

    /** D'abord des envies courtes ; elles s'allongent avec les lieux. */
    private fun pickWish(): String {
        val most = when (level) { 1 -> 4; 2, 3 -> 5; in 4..6 -> 6; else -> 8 }
        val pool = basket.filter { it.length <= most && it != wish }.ifEmpty { basket }
        return if (pool.isEmpty()) "" else pool[rnd.nextInt(pool.size)]
    }

    companion object {
        private const val FORMAT = "1"
        /** Le multiplicateur d'un mot de [n] lettres : les longs valent beaucoup plus. */
        fun stretch(n: Int): Int = when (n) { in 0..3 -> 1; 4 -> 2; 5 -> 4; 6 -> 7; 7 -> 11; else -> 16 + 6 * (n - 8) }
        fun goalOf(level: Int): Int = 300 + 200 * (level - 1) + 25 * (level - 1) * (level - 1)
        /** Mots connus des enfants qu'un nouveau plateau doit offrir : beaucoup au début. */
        fun plenty(level: Int): Int = when (level) { 1 -> 8; 2 -> 6; 3 -> 5; else -> 3 }
        /** Ce qu'un mot de [n] lettres ajoute à la chaleur. Le premier lieu ne chauffe jamais. */
        fun heatOf(n: Int, level: Int): Float {
            if (level <= 1) return if (n > 4) -0.3f else 0f
            val hot = (0.14f + 0.035f * (level - 2)).coerceAtMost(0.50f)
            return when (n) { 3 -> hot; 4 -> hot * 0.45f; 5 -> -0.10f; else -> -0.35f }
        }
    }
}
