package com.goodbrainrot.app.ui.sling

import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.data.ChildKeys
import com.goodbrainrot.app.data.HighScores

/**
 * Ce que l'enfant actif a gagné au lance-pastèque : ses étoiles par tour (elles restent), et le plus de cubes tombés
 * d'un seul tir (effacé avec les autres records).
 */
internal object SlingRecords {
    private const val STARS = "sling_stars"
    private const val BEST = ChildKeys.SCORE + "sling_best"

    fun all(): Map<String, Int> = ChildData.map(STARS).mapNotNull { (k, v) -> v.toIntOrNull()?.let { k to it.coerceIn(0, 3) } }.toMap()
    fun best(): Int = ChildData.int(BEST, 0)

    /** Range une tour vaincue ; renvoie (étoiles d'avant, nouveau record du plus beau tir). */
    fun save(tower: String, stars: Int, bestThrow: Int): Pair<Int, Boolean> {
        val have = all(); val before = have[tower] ?: 0
        if (stars > before) ChildData.put(STARS to (have + (tower to stars)))
        val record = bestThrow > best()
        if (record) ChildData.put(BEST to bestThrow)
        HighScores.version.value++
        return before to record
    }

    /** Étoiles d'une victoire en [throws] tirs, pour une tour de [blocks] cubes : trois en un à trois tirs selon sa taille, jamais zéro. */
    fun stars(throws: Int, blocks: Int): Int { val par = if (blocks > 20) 3 else if (blocks > 9) 2 else 1; return if (throws <= par) 3 else if (throws <= par + 2) 2 else 1 }
}

/** Pour la salle des trophées : étoiles gagnées, étoiles possibles, plus beau tir. */
internal fun slingTrophies() = Triple(SlingRecords.all().values.sum(), Towers.ALL.size * 3, SlingRecords.best())
