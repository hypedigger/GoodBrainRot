package com.goodbrainrot.app.ui.words

/**
 * Ce qu'une tuile a de spécial. Chaque saveur FAIT quelque chose, au lieu de seulement valoir plus :
 *  - [HONEY] (mot de 5 lettres) : le mot qui la contient vaut double ;
 *  - [MINT] (6 lettres) : sa fraîcheur éteint les braises autour du mot ;
 *  - [POP] (7 lettres) : elle éclate et emporte ses voisines, braises comprises ;
 *  - [RAINBOW] (8 lettres et plus) : elle remplace n'importe quelle lettre.
 *  - [EMBER] : une braise. À chaque mot elle ronge la tuile du dessous et descend d'un rang.
 */
enum class Flavour { PLAIN, HONEY, MINT, POP, RAINBOW, EMBER }

/** Une tuile. [id] ne change jamais : l'écran suit ainsi chaque tuile dans sa chute. [q] : la tuile « Qu ». */
class Tile(val id: Int, val letter: Int, var flavour: Flavour = Flavour.PLAIN) {
    /** La lettre choisie pour une tuile arc-en-ciel dans le dernier mot trouvé ; sinon [letter]. */
    override fun toString() = "$id:$letter/$flavour"
}

/**
 * Le plateau : des colonnes en nid d'abeille, les colonnes impaires décalées d'un demi-rang vers le haut. La case (c, 0)
 * est en bas, posée sur la glace. Aucune case vide entre deux coups.
 *
 * Six colonnes de sept : sur le plus petit téléphone, chaque tuile reste plus large qu'un doigt d'enfant.
 */
class WordBoard(val cols: Int = COLS, val rows: Int = ROWS) {
    val size = cols * rows
    val tiles = arrayOfNulls<Tile>(size)

    fun at(c: Int, r: Int) = c * rows + r
    fun col(i: Int) = i / rows
    fun row(i: Int) = i % rows
    operator fun get(i: Int): Tile? = tiles[i]

    /** Les cases voisines, calculées une fois : dessus, dessous, et deux de chaque côté. */
    val around: Array<IntArray> = Array(size) { i ->
        val c = col(i); val r = row(i); val low = if (c % 2 == 1) r else r - 1
        intArrayOf(c, r + 1, c, r - 1, c - 1, low, c - 1, low + 1, c + 1, low, c + 1, low + 1).toList().chunked(2)
            .filter { (x, y) -> x in 0 until cols && y in 0 until rows }.map { (x, y) -> at(x, y) }.toIntArray()
    }
    fun touching(a: Int, b: Int): Boolean = around[a].any { it == b }

    /** Un chemin valable : au moins une case, toutes différentes, chacune touche la précédente. */
    fun linked(path: List<Int>): Boolean =
        path.isNotEmpty() && path.toSet().size == path.size && path.all { it in 0 until size && tiles[it] != null } && path.zipWithNext().all { (a, b) -> touching(a, b) }

    companion object { const val COLS = 6; const val ROWS = 7 }
}

/** Un mot trouvé sur le plateau : ses cases dans l'ordre, ses lettres (jokers remplacés), sa familiarité (voir [WordBook.level]). */
class Found(val path: IntArray, val word: String, val level: Int)

/** Tout ce qui suit à la fois les tuiles et le dictionnaire. */
class WordFinder(private val book: WordBook) {
    private val q = if (book.letter('u') >= 0) book.letter('q') else -1
    private val u = book.letter('u')
    /** La tuile Q se lit toujours « Qu », comme sur les dés : une lettre de moins à chercher pour un enfant. */
    fun isQu(letter: Int) = letter >= 0 && letter == q

    /** La lettre [l] à partir de [node] : la flèche atteinte (après « qu » pour la tuile Qu), ou -1. */
    private fun follow(g: WordBook, node: Int, l: Int): Int { val e = g.step(node, l); return if (l == q && e >= 0) g.step(g.next(e), u) else e }

    /** Lit le [path] ; les jokers prennent la lettre qui donne le mot le plus connu. Nul : pas un mot. */
    fun read(b: WordBoard, path: List<Int>): Found? {
        if (!b.linked(path)) return null
        var best: Found? = null; val sb = StringBuilder()
        fun go(k: Int, node: Int) {
            if (node < 0) return
            val t = b[path[k]]!!; val wild = t.flavour == Flavour.RAINBOW
            for (l in if (wild) book.letters.indices else t.letter..t.letter) {
                val e = follow(book, node, l); if (e < 0) continue
                val n = sb.length; write(sb, l)
                if (k == path.size - 1) { val v = if (book.level(e) > 0) book.level(sb) else 0; if (v > (best?.level ?: 0) && sb.length >= SHORTEST) best = Found(path.toIntArray(), sb.toString(), v) }
                else go(k + 1, book.next(e))
                sb.setLength(n)
            }
        }
        go(0, WordBook.ROOT)
        return best
    }
    private fun write(sb: StringBuilder, l: Int) { sb.append(book.letters[l]); if (l == q) sb.append('u') }

    /**
     * Visite les mots du plateau d'au moins [least] de familiarité ; [see] renvoie vrai pour arrêter là.
     * [longest] : nombre de tuiles au plus. Les jokers ne sont pas essayés (le joueur s'en sert lui-même).
     */
    fun visit(b: WordBoard, least: Int = 1, longest: Int = 8, see: (path: IntArray, n: Int, word: CharSequence, level: Int) -> Boolean): Boolean {
        val g = if (least > 1) book.known ?: book else book          // (les mots courants ont leur propre graphe, bien plus petit)
        val path = IntArray(longest); val used = BooleanArray(b.size); val sb = StringBuilder()
        fun go(k: Int, i: Int, node: Int): Boolean {
            val t = b[i] ?: return false; if (used[i] || t.flavour == Flavour.RAINBOW) return false
            val e = follow(g, node, t.letter); if (e < 0) return false
            val n = sb.length; write(sb, t.letter); path[k] = i; used[i] = true
            val v = g.level(e)
            var stop = v >= least && sb.length >= SHORTEST && see(path, k + 1, sb, v)
            val next = g.next(e)
            if (!stop && k + 1 < longest && next >= 0) for (j in b.around[i]) if (go(k + 1, j, next)) { stop = true; break }
            used[i] = false; sb.setLength(n); return stop
        }
        for (i in 0 until b.size) if (go(0, i, WordBook.ROOT)) return true
        return false
    }

    /** Nombre de mots différents d'au moins [least], compté jusqu'à [enough]. */
    fun count(b: WordBoard, least: Int, enough: Int, longest: Int = 5): Int {
        val seen = HashSet<String>(); visit(b, least, longest) { _, _, w, _ -> seen.add(w.toString()); seen.size >= enough }; return seen.size
    }

    /** Un mot à montrer : le mieux noté par [rate]. */
    fun best(b: WordBoard, least: Int, longest: Int, rate: (path: IntArray, n: Int, word: CharSequence, level: Int) -> Int): Found? {
        var top = Int.MIN_VALUE; var f: Found? = null
        visit(b, least, longest) { p, n, w, v -> val s = rate(p, n, w, v); if (s > top) { top = s; f = Found(p.copyOf(n), w.toString(), v) }; false }
        return f
    }

    /** Où lire exactement [word] sur le plateau. */
    fun where(b: WordBoard, word: String): IntArray? {
        var r: IntArray? = null
        visit(b, 1, minOf(word.length, 10)) { p, n, w, _ -> if (w.length == word.length && w.contentEquals(word)) { r = p.copyOf(n); true } else false }
        return r
    }

    companion object { const val SHORTEST = 3 }
}
