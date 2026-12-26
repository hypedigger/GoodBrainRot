package com.goodbrainrot.app.ui.ball

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Le score d'une partie de Roulacolle ou du trou gourmand (calcul pur, sans Android).
 *
 * Chaque chose vaut sa taille : une bille un point, une maison une vingtaine. Les trois trouvailles de la partie rapportent
 * gros. En course ([race]) : deux minutes, des prises qui s'enchaînent multiplient les points (jusqu'à cinq), et tout compte
 * double pendant les dix dernières secondes.
 */
internal class ToyScore(val race: Boolean) {
    var points = 0; private set
    /** Temps qui reste (s) ; il ne part qu'au premier geste (ou un peu après le départ). */
    var left = RACE_T; private set
    var running = false; private set
    /** Prises enchaînées, et temps qui reste pour la suivante (s). */
    var chain = 0; private set
    var hold = 0f; private set
    val times: Int get() = if (race) min(TOP, 1 + chain / LINK) else 1
    var bestTimes = 1; private set
    /** Les dix dernières secondes. */
    val last: Boolean get() = race && left <= LAST
    /** Les trouvailles ramassées. */
    val rare = BooleanArray(3)

    /** Avance le temps ; vrai quand la course est finie. */
    fun tick(dt: Float, moving: Boolean, time: Float): Boolean {
        if (!race) return false
        if (!running) { if (moving || time > 4f) running = true else return false }
        left = max(0f, left - dt)
        // la chaîne se défait un maillon à la fois : une hésitation ne ruine pas tout
        if (chain > 0) { hold -= dt; if (hold <= 0f) { chain = max(0, (chain / LINK - 1) * LINK); hold = if (chain > 0) 0.9f else 0f } }
        return left <= 0f
    }

    /** Une prise : [need], la taille qu'elle demande ; [rel], sa taille par rapport au joueur ; [slot], son rang de trouvaille (-1 : aucune). Renvoie les points gagnés. */
    fun pick(need: Float, rel: Float, slot: Int, monument: Boolean): Int {
        if (race && rel >= 0.11f) { chain++; hold = HOLD; bestTimes = max(bestTimes, times) }
        var gain = value(need) * times; if (monument) gain += MONUMENT; if (slot in 0..2) { rare[slot] = true; gain += RARE[slot] }; if (last) gain *= 2
        points += gain; return gain
    }
    fun bonus(n: Int) { points += n }

    companion object {
        const val RACE_T = 120f; const val LAST = 10f
        /** Une prise de plus avant [HOLD] secondes garde la chaîne ; tous les [LINK] maillons, un cran de plus, jusqu'à [TOP]. */
        const val HOLD = 1.5f; const val LINK = 10; const val TOP = 5
        const val MONUMENT = 250
        /** Un défi réussi, en partie tranquille. */
        const val QUEST = 50
        val RARE = intArrayOf(100, 200, 300)
        fun value(need: Float) = max(1, (6f * need.pow(1.1f)).roundToInt())
        /** Les clés des records : un tableau par lieu et par mode. L'ancien tableau (le nombre d'objets) garde la sienne. */
        fun key(place: String, race: Boolean) = place + (if (race) "_race" else "_calm")
    }
}
