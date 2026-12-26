package com.goodbrainrot.app.ui.sleuth

import com.goodbrainrot.app.data.AgeBand
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.data.Profiles

/** Ce que l'enfant actif garde d'une enquête à l'autre : son échelon de lecture, choisi tout seul d'après ses réussites, et ses affaires résolues. */
internal object SleuthProgress {
    private const val LEVEL = "sleuth_level"; private const val EASY = "sleuth_easy"; private const val SOLVED = "sleuth_solved"; private const val PLAIN = "sleuth_plain"; private const val LAST = "sleuth_last"; private const val CASES = "sleuth_cases"; private const val STARS = "sleuth_stars"
    val level: Int get() = ChildData.int(LEVEL, if (Profiles.current().age == AgeBand.AGE_7_PLUS) 2 else 1).coerceIn(1, Case.LEVELS)
    val solved: Int get() = ChildData.int(SOLVED, 0)
    /** Les affaires résolues, un bit chacune. Avant qu'il y en ait douze, il n'y avait que le gâteau. */
    val cases: Int get() = ChildData.int(CASES, if (solved > 0) 1 else 0)
    /** La meilleure récolte d'étoiles de chaque affaire, deux bits chacune. */
    private val harvest: Int get() = ChildData.int(STARS, 0)
    fun stars(a: Affair): Int = if (done(a)) ((harvest shr (2 * a.ordinal)) and 3).coerceAtLeast(1) else 0
    /** Pour la salle des trophées : affaires résolues, étoiles gagnées. */
    fun trophies() = Affair.entries.count(::done) to Affair.entries.sumOf(::stars)
    fun done(a: Affair) = has(cases, a)
    fun open(a: Affair) = open(cases, a)
    /** La prochaine affaire à résoudre ; null : elles le sont toutes. */
    val next: Affair? get() = next(cases)
    /** Les syllabes en deux couleurs ; un bouton les retire. */
    var colours: Boolean get() = ChildData.int(PLAIN, 0) == 0; set(v) = ChildData.put(PLAIN to (if (v) 0 else 1))
    /** Le dernier farceur de cette affaire : rejouée, elle en a un autre. */
    fun last(a: Affair): String = ChildData.text(LAST + a.ordinal) ?: (if (a == Affair.CAKE) ChildData.text(LAST) else null) ?: ""

    fun has(cases: Int, a: Affair) = cases shr a.ordinal and 1 == 1
    fun next(cases: Int): Affair? = Affair.entries.firstOrNull { !has(cases, it) }
    /** On rejoue ce qu'on a résolu ; la suivante s'ouvre quand toutes celles d'avant le sont. */
    fun open(cases: Int, a: Affair) = has(cases, a) || a == next(cases)
    /** Ce chapitre est fini : sa récompense est gagnée. */
    fun won(cases: Int, chapter: Int) = Affair.entries.all { it.chapter != chapter || has(cases, it) }
    fun won(chapter: Int) = won(cases, chapter)

    /** Après deux enquêtes faciles de suite, un échelon de plus ; une enquête trop dure, un de moins. */
    fun next(level: Int, easy: Int, wrong: Int, alone: Float): Pair<Int, Int> {
        if (wrong <= 2 && alone >= 0.6f) return if (easy >= 1 && level < Case.LEVELS) level + 1 to 0 else level to (easy + 1).coerceAtMost(1)
        if ((wrong >= 7 || alone < 0.15f) && level > 1) return level - 1 to 0
        return level to 0
    }
    /** Pour les essais : il ne manque que la dernière affaire de chaque chapitre. */
    fun almost() { if (cases == 0) ChildData.put(CASES to 0x777) }
    /** Range l'enquête finie ; renvoie le chapitre qu'elle termine pour la première fois, -1 sinon. */
    fun finish(a: Affair, stars: Int, wrong: Int, alone: Float, joker: Folk): Int {
        val (l, e) = next(level, ChildData.int(EASY, 0), wrong, alone); val before = cases; val after = before or (1 shl a.ordinal); val s = 2 * a.ordinal; val best = maxOf(stars, harvest shr s and 3)
        ChildData.put(LEVEL to l, EASY to e, SOLVED to solved + 1, LAST + a.ordinal to joker.name, CASES to after, STARS to ((harvest and (3 shl s).inv()) or (best shl s)))
        return if (won(after, a.chapter) && !won(before, a.chapter)) a.chapter else -1
    }
}
