package com.goodbrainrot.app.ui.sleuth

import com.goodbrainrot.app.data.AgeBand
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.data.Profiles

/** Ce que l'enfant actif garde d'une enquête à l'autre : son échelon de lecture, choisi tout seul d'après ses réussites. */
internal object SleuthProgress {
    private const val LEVEL = "sleuth_level"; private const val EASY = "sleuth_easy"; private const val SOLVED = "sleuth_solved"; private const val PLAIN = "sleuth_plain"; private const val LAST = "sleuth_last"
    val level: Int get() = ChildData.int(LEVEL, if (Profiles.current().age == AgeBand.AGE_7_PLUS) 2 else 1).coerceIn(1, 3)
    val solved: Int get() = ChildData.int(SOLVED, 0)
    /** Les syllabes en deux couleurs ; un bouton les retire. */
    var colours: Boolean get() = ChildData.int(PLAIN, 0) == 0; set(v) = ChildData.put(PLAIN to (if (v) 0 else 1))
    /** Le dernier farceur : la même affaire rejouée en a un autre. */
    val last: String get() = ChildData.text(LAST) ?: ""

    /** Après deux enquêtes faciles de suite, un échelon de plus ; une enquête trop dure, un de moins. */
    fun next(level: Int, easy: Int, wrong: Int, alone: Float): Pair<Int, Int> {
        if (wrong <= 2 && alone >= 0.6f) return if (easy >= 1 && level < 3) level + 1 to 0 else level to (easy + 1).coerceAtMost(1)
        if ((wrong >= 7 || alone < 0.15f) && level > 1) return level - 1 to 0
        return level to 0
    }
    fun finish(wrong: Int, alone: Float, joker: Folk) { val (l, e) = next(level, ChildData.int(EASY, 0), wrong, alone); ChildData.put(LEVEL to l, EASY to e, SOLVED to solved + 1, LAST to joker.name) }
}
