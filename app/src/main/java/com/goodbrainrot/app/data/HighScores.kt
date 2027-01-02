package com.goodbrainrot.app.data

import androidx.compose.runtime.mutableStateOf

/** Une entrée de tableau des scores : libellé (date du jour) + score. */
data class ScoreEntry(val name: String, val score: Int)

/**
 * Tableaux des meilleurs scores (top 10) par jeu, PAR ENFANT (voir [ChildData]).
 * Format stocké : "AAA:123|BOB:99|..." (au plus 10 entrées triées décroissant).
 */
object HighScores {
    private const val MAX = 10

    // Bump pour forcer la recomposition après une mise à jour
    val version = mutableStateOf(0)

    fun top(game: String): List<ScoreEntry> {
        val raw = ChildData.text(ChildKeys.SCORE + game) ?: ""
        if (raw.isBlank()) return emptyList()
        return raw.split("|").mapNotNull { token ->
            val parts = token.split(":")
            if (parts.size == 2) parts[1].toIntOrNull()?.let { ScoreEntry(parts[0], it) } else null
        }.sortedByDescending { it.score }.take(MAX)
    }

    /** Le score entrerait-il dans le top 10 ? */
    fun qualifies(game: String, score: Int): Boolean {
        if (score <= 0) return false
        val list = top(game)
        return list.size < MAX || score > (list.lastOrNull()?.score ?: 0)
    }

    /** Meilleur score actuel (0 si vide). */
    fun best(game: String): Int = top(game).firstOrNull()?.score ?: 0

    /** Enregistre un score daté (plus de saisie de nom : le « nom » est la date du jour, ex. 06/09/26). */
    fun add(game: String, name: String, score: Int) {
        val label = name.replace(":", "").replace("|", "").ifBlank { today() }
        val updated = (top(game) + ScoreEntry(label, score))
            .sortedByDescending { it.score }
            .take(MAX)
        save(game, updated)
    }
    /** Enregistre le score avec la date du jour s'il entre dans le top ; renvoie true si c'est le nouveau meilleur. */
    fun record(game: String, score: Int): Boolean {
        val isBest = score > best(game)
        if (qualifies(game, score)) add(game, today(), score)
        return isBest && score > 0
    }
    fun today(): String = java.text.SimpleDateFormat("dd/MM/yy", java.util.Locale.getDefault()).format(java.util.Date())

    // Turbo Glisse : meilleur tour (centièmes de seconde) et plus d'étoiles de mer en un tour ; effacés avec les records
    val boatLap: Int get() = ChildData.int(ChildKeys.SCORE + "boat_lap", 0)
    val boatStars: Int get() = ChildData.int(ChildKeys.SCORE + "boat_stars", 0)
    fun recordBoatLap(centis: Int, stars: Int) {
        if (centis > 0 && (boatLap == 0 || centis < boatLap)) ChildData.put(ChildKeys.SCORE + "boat_lap" to centis)
        if (stars > boatStars) ChildData.put(ChildKeys.SCORE + "boat_stars" to stars)
        version.value++
    }

    /** Turbo Bateau, course entière : les meilleurs temps datés (centièmes) sur ce circuit, du plus court au plus long. */
    fun boatTimes(course: String): List<ScoreEntry> = top(BOAT_RACE + course).map { ScoreEntry(it.name, BOAT_MAX - it.score) }
    /** Vrai si c'est le nouveau meilleur temps (le tout premier compte aussi). */
    fun recordBoatTime(course: String, centis: Int): Boolean = record(BOAT_RACE + course, BOAT_MAX - centis)
    private const val BOAT_RACE = "boat_race_"; private const val BOAT_MAX = 360_000

    fun reset(game: String) = save(game, emptyList())

    /** Efface tous les records de l'enfant actif (ses pièces, étoiles et achats restent ; les autres enfants aussi). */
    fun resetAll() {
        ChildData.removeAll(ChildKeys.SCORE)
        version.value++
    }

    private fun save(game: String, list: List<ScoreEntry>) {
        val raw = list.joinToString("|") { "${it.name}:${it.score}" }
        ChildData.put(ChildKeys.SCORE + game to raw.ifEmpty { null })
        version.value++
    }

    object Games {
        const val BUBBLES = "bubbles"
        /** Les bulles éclatées en l'air, devant la caméra : ni la même taille, ni les mêmes gestes, donc ses records à elles. */
        const val BUBBLES_HANDS = "bubbles_hands"
        const val STARS = "stars"
        const val JUMP = "jump"
        /** Le lancer du yéti ; les autres lieux ont leur tableau (« toss_floe », « toss_small_moon »…). */
        const val TOSS = "toss"
        /** Le grand lancer des petits : compté en panneaux, pas en mètres. */
        const val TOSS_SMALL = "toss_small"
        const val SHMUP = "shmup"
        const val SHMUP_HARD = "shmup_hard" // Crimson Sky en difficile : tableau séparé du mode normal
        const val SHMUP_TIMED = "shmup_timed"
        const val SHMUP_BOSSRUSH = "shmup_bossrush"
        const val VROUM = "vroum"
        const val VROUM_ENDLESS = "vroum_endless"
        const val GARDEN_ZEN = "garden_zen"
        const val GARDEN_RUSH = "garden_rush"
        const val GARDEN_SLICE = "garden_slice"
        const val ARENA = "arena" // Les Copains Boing : bravos du public en un match
        /** La boule qui ramasse tout : un score par ville et par mode (« ball_sunny_calm », « ball_sunny_race »…) ; « ball_sunny » : l'ancien record, le plus d'objets collés. */
        const val BALL = "ball_"
        /** Balai volant : la distance (« broom_1 » moyen, « broom_2 » difficile), et les étoiles du tour facile (« broom_tour »). */
        const val BROOM = "broom_"
        /** La course dans la mine : le score, une clé par niveau, comme le balai. */
        const val RUN = "run_"
        /** Boa glouton : les points, une clé par allure (« boa_0 » doux, 1 normal, 2 corsé). */
        const val BOA = "boa_"
        /** Le vol du dragon : les points, une clé par pays (« wings_0 »…). */
        const val WINGS = "wings_"
        /** Le trou gourmand : pareil, par lieu et par mode (« hole_castle_calm »…). */
        const val HOLE = "hole_"
        /** Le village aux cerbères : les points, une clé par grandeur (« village_5 », « village_6 »). */
        const val VILLAGE = "village_"
        /** Le jeu de billes : les points, une clé par âge (« pegs_0 » les petits, « pegs_3 » les grands). */
        const val PEGS = "pegs_"
        /** Mine de rien : le score d'une descente, de galerie en galerie. */
        const val MINE = "mine"
        /** Le dessin qui prend vie : les étoiles de papier attrapées en une course. */
        const val ALIVE = "alive"
        /** Le flipper de la maison : une clé par table (« pinball_lagoon »…). */
        const val PINBALL = "pinball_"
        /** Le poisson-lune de la borne d'arcade. */
        const val PUFFER = "puffer"
        const val JELLY_CALM = "jelly_calm"
        /** Drôles d'enquêtes : le plus de phrases lues sans aide dans une affaire. */
        const val SLEUTH = "sleuth"
        val ALL = listOf(BUBBLES, STARS, JUMP, TOSS, TOSS_SMALL, SHMUP, SHMUP_HARD, SHMUP_TIMED, SHMUP_BOSSRUSH, VROUM, VROUM_ENDLESS, GARDEN_ZEN, GARDEN_RUSH, GARDEN_SLICE, JELLY_CALM, ARENA, MINE, SLEUTH, ALIVE, BUBBLES_HANDS, WORDS, WORDS_HUNGRY) + listOf("floe", "beach", "moon").flatMap { listOf(TOSS + "_" + it, TOSS_SMALL + "_" + it) }
        const val WORDS = "words_calm"
        const val WORDS_HUNGRY = "words_hungry"
    }
}
