package com.goodbrainrot.app.ui.mascot

import androidx.annotation.StringRes
import androidx.compose.runtime.mutableIntStateOf
import com.goodbrainrot.app.QuizType
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.data.Stats
import com.goodbrainrot.app.ui.categoryKey

/**
 * Un costume s'achète avec les pièces de tous les jeux ([price]) : chacun les gagne à ce qui lui plaît, à son niveau.
 * Ce que l'enfant apprend compte aussi, sans qu'on le lui demande : avec [need] choses sues, il est offert. La couronne
 * ne s'achète pas : elle vient quand tous les autres sont là.
 */
internal class CostumeRule(val costume: Costume, val price: Int, val need: Int, @StringRes val nameRes: Int, val types: List<QuizType> = emptyList())

internal object CostumeRules {
    val ALL = listOf(
        CostumeRule(Costume.SUNGLASSES, 80, 4, R.string.costume_sunglasses, listOf(QuizType.COLOR)),
        CostumeRule(Costume.RAIN, 120, 4, R.string.costume_rain, listOf(QuizType.IMG_FLOWER)),
        CostumeRule(Costume.HEADPHONES, 150, 2, R.string.costume_headphones),
        CostumeRule(Costume.COOK, 180, 4, R.string.costume_cook, listOf(QuizType.JOB)),
        CostumeRule(Costume.NIGHTCAP, 100, 5, R.string.costume_nightcap, listOf(QuizType.NUMBER, QuizType.COUNT)),
        CostumeRule(Costume.EXPLORER, 200, 6, R.string.costume_explorer, listOf(QuizType.IMG_ANIMAL)),
        CostumeRule(Costume.DINO, 260, 5, R.string.costume_dino, listOf(QuizType.IMG_DINO)),
        CostumeRule(Costume.GRADUATE, 220, 8, R.string.costume_graduate, listOf(QuizType.LETTER)),
        CostumeRule(Costume.ASTRONAUT, 400, 50, R.string.costume_astronaut),
        CostumeRule(Costume.CROWN, 0, 9, R.string.costume_crown)
    )

    /** Où en est l'enfant : ([learned] par catégorie, [songs] morceaux, [total] tout compris, [bought] costumes achetés). */
    fun progress(rule: CostumeRule, learned: (QuizType) -> Int, songs: Int, total: Int, bought: Set<String> = emptySet()): Int = when (rule.costume) {
        Costume.HEADPHONES -> songs
        Costume.ASTRONAUT -> total
        Costume.CROWN -> ALL.count { it.costume != Costume.CROWN && (it.costume.name in bought || progress(it, learned, songs, total) >= it.need) }
        else -> rule.types.sumOf(learned)
    }.coerceAtMost(rule.need)
}

/** La garde-robe de l'enfant qui joue. */
internal object Wardrobe {
    private const val BOUGHT = "mascot_costumes_bought"; private const val WORN = "mascot_costume"; private const val SEEN = "mascot_costumes_seen"
    /** Change quand un costume est acheté, mis ou vu. */
    val version = mutableIntStateOf(0)

    fun progress(r: CostumeRule): Int = CostumeRules.progress(r, { Stats.learnedCount(categoryKey(it)) }, Settings.learnedSongs().size, Stats.totalLearned(), ChildData.set(BOUGHT))
    fun owns(c: Costume): Boolean = c == Costume.NONE || c.name in ChildData.set(BOUGHT) || CostumeRules.ALL.firstOrNull { it.costume == c }?.let { progress(it) >= it.need } == true
    /** Achète et enfile ; faux s'il manque des pièces. */
    fun buy(r: CostumeRule): Boolean {
        if (owns(r.costume)) return true
        if (r.price <= 0 || !Settings.spendCoins(r.price, BOUGHT to ChildData.set(BOUGHT) + r.costume.name, SEEN to ChildData.set(SEEN) + r.costume.name)) return false
        worn = r.costume; return true
    }
    /** Offerts, mais pas encore montrés à l'enfant. */
    fun fresh(): List<Costume> { val seen = ChildData.set(SEEN); return CostumeRules.ALL.map { it.costume }.filter { it.name !in seen && owns(it) } }
    fun markSeen(list: List<Costume>) { if (list.isNotEmpty()) { ChildData.put(SEEN to ChildData.set(SEEN) + list.map { it.name }); version.intValue++ } }

    var worn: Costume
        get() = Costume.entries.firstOrNull { it.name == ChildData.text(WORN) }?.takeIf { owns(it) } ?: Costume.NONE
        set(c) { ChildData.put(WORN to c.name); version.intValue++ }
}
