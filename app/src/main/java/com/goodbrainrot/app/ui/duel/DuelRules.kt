package com.goodbrainrot.app.ui.duel

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

// ===========================================================================
// « Soleil contre Lune », le duel sur un seul écran — les règles, sans aucun dessin ni son (tout se teste).
// Le téléphone est posé à plat entre deux joueurs. À chaque manche, la même demande pour les deux ; le premier qui touche
// la bonne réponse envoie une vague chez l'autre et gagne du terrain. Chaque côté a SON niveau : un enfant de quatre ans
// peut battre ses parents, parce que ses réponses sont plus simples et arrivent un peu avant celles d'en face.
// ===========================================================================

/** Côté [SUN] : en bas du téléphone ; [MOON] : en face, dessiné à l'envers. */
internal const val SUN = 0
internal const val MOON = 1

/**
 * Niveau d'un côté. [delay] : ses réponses se montrent tant de millisecondes après celles du niveau le plus doux ;
 * [choices] : réponses proposées ; [colours], [animals], [letters] : combien des plus connus sont en jeu (0 = tous).
 */
internal enum class DuelLevel(val delay: Int, val choices: Int, val colours: Int, val animals: Int, val letters: Int, val numbers: IntRange, val counts: IntRange) {
    TINY(0, 3, 5, 9, 8, 1..5, 1..4),
    SMALL(250, 4, 8, 16, 0, 0..9, 2..6),
    BIG(550, 5, 8, 0, 0, 0..9, 4..9),
    GROWN(1000, 6, 8, 0, 0, 0..9, 7..12);
}

/** Les épreuves ; [heard] : la demande s'entend (la même pour les deux), sinon chacun lit la sienne. */
internal enum class DuelTask(val heard: Boolean) { COLOUR(true), NUMBER(true), ANIMAL(true), LETTER(true), SUM(false), COUNT(false), ODD(false) }

/** Ce que l'appli sait montrer et dire, du plus connu au plus rare (identifiants seulement). */
internal class DuelContent(val colours: List<String>, val animals: List<String>, val letters: List<String>, val things: List<String>)

/**
 * Ce que voit un côté pour une manche : ses réponses, la bonne ([right]), et selon l'épreuve son calcul ([sum]) ou le
 * nombre d'objets à compter ([count]). [wait] : retard de ses réponses, en millisecondes.
 */
internal class DuelHalf(val choices: List<String>, val right: Int, val wait: Int, val sum: DuelSum? = null, val count: Int = 0)

internal class DuelSum(val a: Int, val b: Int, val op: Char) {
    val result: Int get() = when (op) { '+' -> a + b; '−' -> a - b; else -> a * b }
}

/** Une manche. [asked] : ce qui est demandé à voix haute (épreuves entendues) ; [subject] : l'objet à compter. */
internal class DuelRound(val task: DuelTask, val asked: String, val sides: List<DuelHalf>, val subject: Int = 0)

/** Ce qu'un doigt vient de faire. */
internal enum class DuelTap { IGNORED, WRONG, RIGHT }

/** Fin d'une manche : le côté qui a envoyé la vague, ou -1 si les deux ont trouvé en même temps. */
internal class DuelResult(val winner: Int, val lead: Int, val over: Boolean)

internal class DuelGame(val levels: List<DuelLevel>, private val content: DuelContent, private val rng: Random = Random.Default) {
    /** Terrain gagné : positif pour le soleil, négatif pour la lune, de -[GOAL] à [GOAL]. */
    var lead = 0; private set
    /** Vagues envoyées par chaque côté. */
    val waves = IntArray(2)
    var played = 0; private set
    var round: DuelRound? = null; private set
    var over = false; private set
    val winner: Int get() = if (lead >= 0) SUN else MOON
    /** L'égalité tient encore à la dernière manche : la suivante décide. */
    val golden: Boolean get() = !over && played >= ROUNDS

    private val bag = ArrayList<DuelTask>()
    private var lastAsked = ""
    private val until = LongArray(2)                          // pause d'un côté après une erreur
    private val tried = arrayOf(HashSet<Int>(), HashSet())
    private val found = longArrayOf(NEVER, NEVER)
    private var shownAt = 0L

    // ------------------------------------------------------------------ composer une manche

    fun next(): DuelRound {
        val task = draw(); val r = compose(task)
        round = r; lastAsked = r.asked
        for (i in 0..1) { until[i] = 0L; tried[i].clear(); found[i] = NEVER }
        shownAt = Long.MAX_VALUE
        return r
    }

    /** Les réponses apparaissent maintenant (celles d'un côté peuvent attendre encore son retard). */
    fun show(now: Long) { shownAt = now }

    private fun draw(): DuelTask {
        // la première manche est toujours la plus simple à comprendre : les bulles de couleur
        if (played == 0) { bag.clear(); return DuelTask.COLOUR }
        if (bag.isEmpty()) {
            bag.addAll(DuelTask.entries.filter { it != DuelTask.LETTER || content.letters.size >= 6 }.filter { it != DuelTask.ANIMAL || content.animals.size >= 6 }); bag.shuffle(rng)
            // jamais deux fois la même épreuve de suite, même d'un paquet à l'autre
            if (bag.last() == round?.task) bag.add(0, bag.removeAt(bag.size - 1))
        }
        return bag.removeAt(bag.size - 1)
    }

    /** Coup de pouce caché : un côté mené d'au moins deux terrains a une réponse de moins, et celui qui mène attend un peu plus. */
    internal fun behind(side: Int): Int = max(0, if (side == SUN) -lead else lead)
    internal fun choicesOf(side: Int): Int = max(2, levels[side].choices - (if (behind(side) >= 2) 1 else 0))
    internal fun waitOf(side: Int): Int {
        val base = levels[side].delay - min(levels[0].delay, levels[1].delay)
        return base + CATCH_UP * max(0, behind(1 - side) - 1)
    }

    private fun <T> window(all: List<T>, n: Int): List<T> = if (n <= 0 || n >= all.size) all else all.take(n)
    private fun heard(asked: String, pool: (DuelLevel) -> List<String>): List<DuelHalf> = List(2) { s ->
        val others = pool(levels[s]).filter { it != asked }.shuffled(rng).take(choicesOf(s) - 1)
        val all = (others + asked).shuffled(rng); DuelHalf(all, all.indexOf(asked), waitOf(s))
    }
    /** Cible connue des DEUX côtés : prise dans la plus petite des deux listes, jamais la même deux fois de suite. */
    private fun target(pool: (DuelLevel) -> List<String>): String {
        val a = pool(levels[0]); val b = pool(levels[1]).toSet()
        val both = a.filter { it in b }.ifEmpty { a }
        return (both.filter { it != lastAsked }.ifEmpty { both }).random(rng)
    }

    internal fun compose(task: DuelTask): DuelRound = when (task) {
        DuelTask.COLOUR -> byEar(task) { window(content.colours, it.colours) }
        DuelTask.NUMBER -> byEar(task) { l -> l.numbers.map { "$it" } }
        DuelTask.ANIMAL -> byEar(task) { window(content.animals, it.animals) }
        DuelTask.LETTER -> byEar(task) { window(content.letters, it.letters) }
        DuelTask.SUM -> DuelRound(task, "", List(2) { s -> val q = sum(levels[s]); val all = around(q.result, min(4, choicesOf(s))); DuelHalf(all, all.indexOf("${q.result}"), waitOf(s), sum = q) })
        DuelTask.COUNT -> DuelRound(task, "", List(2) { s -> val n = levels[s].counts.random(rng); val all = around(n, min(4, choicesOf(s)), 1); DuelHalf(all, all.indexOf("$n"), waitOf(s), count = n) }, rng.nextInt(1 shl 16))
        DuelTask.ODD -> DuelRound(task, "", List(2) { s -> odd(s) })
    }
    private fun byEar(task: DuelTask, pool: (DuelLevel) -> List<String>): DuelRound { val a = target(pool); return DuelRound(task, a, heard(a, pool)) }

    /** Un calcul du niveau : jamais de résultat négatif, jamais zéro. */
    internal fun sum(l: DuelLevel): DuelSum = when (l) {
        DuelLevel.TINY -> { val a = rng.nextInt(1, 4); DuelSum(a, rng.nextInt(1, 5 - a), '+') }
        DuelLevel.SMALL -> { val a = rng.nextInt(1, 7); DuelSum(a, rng.nextInt(1, 10 - a), '+') }
        DuelLevel.BIG -> if (rng.nextInt(3) > 0) { val a = rng.nextInt(4, 13); DuelSum(a, rng.nextInt(3, 21 - a), '+') } else { val a = rng.nextInt(8, 19); DuelSum(a, rng.nextInt(2, a - 1), '−') }
        DuelLevel.GROWN -> if (rng.nextInt(3) > 0) DuelSum(rng.nextInt(3, 10), rng.nextInt(4, 10), '×') else { val a = rng.nextInt(24, 61); DuelSum(a, rng.nextInt(13, 100 - a), '+') }
    }
    /** Le bon nombre et ses voisins (de vrais pièges : à un ou deux près, et à dix près pour les grands). */
    private fun around(n: Int, choices: Int, low: Int = 0): List<String> {
        val near = (listOf(1, -1, 2, -2, 3) + if (n >= 20) listOf(10, -10) else emptyList()).map { n + it }.filter { it >= low }.shuffled(rng)
        // au moins un voisin immédiat, sinon la réponse saute aux yeux
        val close = near.first { abs(it - n) == 1 }
        return (listOf(n, close) + near.filter { it != close }.take(max(0, choices - 2))).shuffled(rng).map { "$it" }
    }
    /** L'intrus : un animal différent parmi des pareils (petits), un objet parmi des animaux tous différents (grands). */
    private fun odd(s: Int): DuelHalf {
        val l = levels[s]; val pool = window(content.animals, l.animals).shuffled(rng); val less = if (behind(s) >= 2) 1 else 0
        val (same, other) = when (l) {
            DuelLevel.TINY -> List(3) { pool[0] } to pool[1]
            DuelLevel.SMALL -> List(5) { pool[0] } to pool[1]
            DuelLevel.BIG -> pool.take(5 - less) to content.things.random(rng)
            DuelLevel.GROWN -> pool.take(8 - 2 * less) to content.things.random(rng)
        }
        val at = rng.nextInt(same.size + 1)
        return DuelHalf(same.toMutableList().apply { add(at, other) }, at, waitOf(s))
    }

    // ------------------------------------------------------------------ jouer

    /** Les réponses du côté sont-elles arrivées ? */
    fun open(side: Int, now: Long): Boolean { val r = round ?: return false; return !over && shownAt != Long.MAX_VALUE && now >= shownAt + r.sides[side].wait }
    fun paused(side: Int, now: Long): Boolean = now < until[side]
    fun wrong(side: Int): Set<Int> = tried[side]
    fun hasFound(side: Int): Boolean = found[side] != NEVER

    /** Le côté [side] touche sa réponse [index] à l'instant [now] (heure du doigt, pas celle de l'image). */
    fun tap(side: Int, index: Int, now: Long): DuelTap {
        val r = round ?: return DuelTap.IGNORED
        if (!open(side, now) || paused(side, now) || found[side] != NEVER || index in tried[side] || index !in r.sides[side].choices.indices) return DuelTap.IGNORED
        // l'autre a trouvé depuis plus longtemps que la marge : trop tard, même si la vague n'est pas encore partie
        if (found[1 - side] != NEVER && now - found[1 - side] > TOGETHER) return DuelTap.IGNORED
        if (index == r.sides[side].right) { found[side] = now; return DuelTap.RIGHT }
        tried[side].add(index); until[side] = now + PAUSE
        return DuelTap.WRONG
    }

    /** La manche est-elle jouée ? La marge laisse aux deux doigts d'un même instant le temps d'arriver. */
    fun settle(now: Long): DuelResult? {
        if (round == null || over) return null
        val a = found[SUN]; val b = found[MOON]
        if (a == NEVER && b == NEVER) return null
        if ((a == NEVER || b == NEVER) && now - min(if (a == NEVER) Long.MAX_VALUE else a, if (b == NEVER) Long.MAX_VALUE else b) <= TOGETHER) return null
        val w = when { a == NEVER -> MOON; b == NEVER -> SUN; abs(a - b) <= TOGETHER -> -1; a < b -> SUN; else -> MOON }
        played++
        if (w >= 0) { waves[w]++; lead += if (w == SUN) 1 else -1 } else { waves[SUN]++; waves[MOON]++ }
        over = abs(lead) >= GOAL || (played >= ROUNDS && lead != 0)
        shownAt = Long.MAX_VALUE
        return DuelResult(w, lead, over)
    }

    companion object {
        /** Terrains d'avance qui finissent la partie, et nombre de manches au plus (ensuite, la première vague décide). */
        const val GOAL = 5
        const val ROUNDS = 14
        /** Deux bonnes réponses à moins de tant de millisecondes : ensemble. */
        const val TOGETHER = 60L
        /** Une erreur arrête son côté, un instant seulement. */
        const val PAUSE = 1000L
        const val CATCH_UP = 200
        /** Personne ne trouve : après ce temps, la bonne réponse se met à briller des deux côtés. */
        const val HINT = 9000L
        private const val NEVER = Long.MIN_VALUE
    }
}

/**
 * L'écran vu comme une table : le soleil joue toujours au même bout du téléphone et la lune à l'autre, quel que soit le
 * sens que le système donne à l'image. [turn] : de combien tourner le dessin (degrés, sens des aiguilles d'une montre)
 * pour que « bas » soit le bout du soleil. [rotation] : quarts de tour du système (Display.rotation) ; [tall] : la fenêtre
 * est plus haute que large ; [tallAtRest] : l'appareil l'est aussi dans sa position naturelle (téléphones).
 */
internal object DuelTable {
    fun turn(rotation: Int, tall: Boolean, tallAtRest: Boolean): Int {
        val a = (if (tallAtRest) 0 else -90) - 90 * rotation
        // fenêtre partagée, appareil pliant : le dessin suit d'abord le grand côté de la fenêtre
        val upright = Math.floorMod(a, 180) == 0
        return Math.floorMod(if (upright == tall) a else a + 90, 360).let { if (it == 270) -90 else it }
    }

    /** Rangées et colonnes de [n] cartes dans [w] × [h] qui donnent les plus grandes cartes (carrées, espacées de [gap]). */
    fun grid(n: Int, w: Float, h: Float, gap: Float): Triple<Int, Int, Float> {
        var best = Triple(1, n, 0f)
        for (rows in 1..n) {
            val cols = (n + rows - 1) / rows
            val s = min((w - gap * (cols - 1)) / cols, (h - gap * (rows - 1)) / rows)
            if (s > best.third + 0.5f) best = Triple(rows, cols, s)
        }
        return best
    }
}
