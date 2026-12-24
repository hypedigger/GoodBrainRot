package com.goodbrainrot.app.ui.mascot

import androidx.annotation.StringRes
import androidx.compose.runtime.mutableIntStateOf
import com.goodbrainrot.app.QuizType
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.data.Stats
import com.goodbrainrot.app.ui.Routes
import com.goodbrainrot.app.ui.categoryKey

/**
 * Comment se gagne un costume : [need] choses vraiment apprises (acquises dans un quiz, ou morceaux joués en entier).
 * Jamais de pièces, jamais de délai : seulement ce que l'enfant sait. [route] : là où ça s'apprend.
 */
internal class CostumeRule(val costume: Costume, val need: Int, @StringRes val nameRes: Int, @StringRes val howRes: Int, val route: String, val types: List<QuizType> = emptyList())

internal object CostumeRules {
    val ALL = listOf(
        CostumeRule(Costume.SUNGLASSES, 4, R.string.costume_sunglasses, R.string.costume_how_colors, Routes.QUIZ_COLOR, listOf(QuizType.COLOR)),
        CostumeRule(Costume.RAIN, 4, R.string.costume_rain, R.string.costume_how_flowers, Routes.QUIZ_IMG_FLOWER, listOf(QuizType.IMG_FLOWER)),
        CostumeRule(Costume.HEADPHONES, 2, R.string.costume_headphones, R.string.costume_how_songs, Routes.LEARN),
        CostumeRule(Costume.COOK, 4, R.string.costume_cook, R.string.costume_how_jobs, Routes.QUIZ_JOB, listOf(QuizType.JOB)),
        CostumeRule(Costume.NIGHTCAP, 5, R.string.costume_nightcap, R.string.costume_how_numbers, Routes.QUIZ_NUMBER, listOf(QuizType.NUMBER, QuizType.COUNT)),
        CostumeRule(Costume.EXPLORER, 6, R.string.costume_explorer, R.string.costume_how_animals, Routes.QUIZ_IMG_ANIMAL, listOf(QuizType.IMG_ANIMAL)),
        CostumeRule(Costume.DINO, 5, R.string.costume_dino, R.string.costume_how_dinos, Routes.QUIZ_IMG_DINO, listOf(QuizType.IMG_DINO)),
        CostumeRule(Costume.GRADUATE, 8, R.string.costume_graduate, R.string.costume_how_letters, Routes.QUIZ_LETTER, listOf(QuizType.LETTER)),
        CostumeRule(Costume.ASTRONAUT, 50, R.string.costume_astronaut, R.string.costume_how_all, Routes.HUB_GUESS),
        CostumeRule(Costume.CROWN, 9, R.string.costume_crown, R.string.costume_how_crown, "")
    )

    /** Où en est l'enfant : ([learned] par catégorie, [songs] morceaux, [total] tout compris). */
    fun progress(rule: CostumeRule, learned: (QuizType) -> Int, songs: Int, total: Int): Int = when (rule.costume) {
        Costume.HEADPHONES -> songs
        Costume.ASTRONAUT -> total
        Costume.CROWN -> ALL.count { it.costume != Costume.CROWN && progress(it, learned, songs, total) >= it.need }
        else -> rule.types.sumOf(learned)
    }.coerceAtMost(rule.need)
}

/** La garde-robe de l'enfant qui joue. */
internal object Wardrobe {
    private const val WORN = "mascot_costume"; private const val SEEN = "mascot_costumes_seen"
    /** Change quand un costume est mis ou vu. */
    val version = mutableIntStateOf(0)

    fun progress(r: CostumeRule): Int = CostumeRules.progress(r, { Stats.learnedCount(categoryKey(it)) }, Settings.learnedSongs().size, Stats.totalLearned())
    fun owns(c: Costume): Boolean = c == Costume.NONE || CostumeRules.ALL.firstOrNull { it.costume == c }?.let { progress(it) >= it.need } == true
    /** Gagnés, mais pas encore montrés à l'enfant. */
    fun fresh(): List<Costume> { val seen = ChildData.set(SEEN); return CostumeRules.ALL.map { it.costume }.filter { it.name !in seen && owns(it) } }
    fun markSeen(list: List<Costume>) { if (list.isNotEmpty()) { ChildData.put(SEEN to ChildData.set(SEEN) + list.map { it.name }); version.intValue++ } }

    var worn: Costume
        get() = Costume.entries.firstOrNull { it.name == ChildData.text(WORN) }?.takeIf { owns(it) } ?: Costume.NONE
        set(c) { ChildData.put(WORN to c.name); version.intValue++ }
}
