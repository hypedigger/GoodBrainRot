package com.goodbrainrot.app.data

import com.goodbrainrot.app.QuizType
import com.goodbrainrot.app.ui.Routes

/**
 * Tranche d'âge d'un profil. [UNSET] = « non précisé » : l'appli se comporte exactement comme avant l'existence de
 * ce réglage. [code] est enregistré en base : ne jamais le changer.
 */
enum class AgeBand(val code: String) {
    UNSET(""), AGE_3_4("3-4"), AGE_5_6("5-6"), AGE_7_PLUS("7+");

    companion object {
        /** Les tranches proposées aux parents. */
        val CHOICES = listOf(AGE_3_4, AGE_5_6, AGE_7_PLUS)

        /** Relit un code enregistré ; absent (profil d'avant) ou inconnu = [UNSET]. */
        fun of(code: String?): AgeBand = entries.firstOrNull { it.code == code } ?: UNSET
    }
}

/**
 * Tout ce que l'âge change dans l'appli, en un seul tableau ([table]). L'âge ne fixe que des points de DÉPART : la
 * progression (XP, items maîtrisés) continue par-dessus, et un choix fait à la main (options, réglages d'un jeu,
 * activité réaffichée par un parent) passe toujours devant.
 */
object AgeRules {
    /** Activité « virtuelle » de la liste des parents : les morceaux moyens et difficiles de Musique › Apprentissage. */
    const val HARD_SONGS = "learn_hard_songs"

    /** Items proposés par un quiz : [base] au départ, plus [perLearned] par item déjà maîtrisé dans la catégorie. */
    class Window(val base: Int, val perLearned: Int)

    /**
     * Animaux en gelée : [kinds] animaux de plus ou de moins que prévu sur le plateau ([maxKinds] au plus), [goal] sur
     * les nombres à atteindre, [hint] secondes avant qu'un geste possible se montre, [luck] part d'arrivées heureuses.
     */
    class Jelly(val kinds: Int, val maxKinds: Int, val goal: Float, val hint: Float, val luck: Float)

    /**
     * Cubidou : [kit] la boîte de matières (0 six, 1 quatorze, 2 toutes), [plans] le niveau des plans proposés, [hint]
     * secondes d'hésitation avant que les cubes manquants d'un plan se montrent (0 : toujours visibles).
     */
    class Cubes(val kit: Int, val plans: Int, val hint: Float)

    /**
     * [answers] / [flagAnswers] : réponses proposées, par niveau du profil (« jusqu'au niveau N → tant »).
     * [windows] : quiz dont le contenu démarre réduit (les autres montrent tout).
     * [hidden] : activités masquées (routes, ou [HARD_SONGS]), qu'un parent peut réafficher.
     * [vroumDifficulty] : 0 facile, 1 moyen, 2 difficile. [arcadeSeconds] : durée d'une partie (Bulles, Pluie d'étoiles).
     * [matters] : richesse de la boîte à matières (1 : six matières douces, 2 : dix, 3 : toutes, voir ui.matter.Matter).
     * [stars] : part de bonnes réponses du premier coup pour deux, puis trois étoiles (voir [QuizRules.starTargets]).
     */
    class Rules(
        val answers: List<Pair<Int, Int>>,
        val flagAnswers: List<Pair<Int, Int>>,
        val windows: Map<QuizType, Window>,
        val hidden: List<String>,
        val vroumDifficulty: Int,
        val arcadeSeconds: Int,
        val stars: Pair<Float, Float> = 0.5f to 0.8f,
        val jelly: Jelly = Jelly(kinds = 0, maxKinds = 5, goal = 1f, hint = 5f, luck = 0.18f),
        val cubes: Cubes = Cubes(kit = 2, plans = 2, hint = 12f),
        val matters: Int = 3
    )

    private const val MAX = Int.MAX_VALUE
    private val IMAGE_TYPES = listOf(QuizType.IMG_ANIMAL, QuizType.IMG_VEHICLE, QuizType.IMG_DINO, QuizType.IMG_FLOWER, QuizType.IMG_MIXED)
    private fun images(w: Window) = IMAGE_TYPES.associateWith { w }

    /** Le comportement d'origine de l'appli. */
    private val LEGACY = Rules(
        answers = listOf(2 to 4, 5 to 6, MAX to 8),
        flagAnswers = listOf(2 to 4, 5 to 9, MAX to 15),
        windows = images(Window(8, 2)) + (QuizType.FLAG to Window(16, 2)),
        hidden = emptyList(),
        vroumDifficulty = 1,
        arcadeSeconds = 30
    )

    private val table: Map<AgeBand, Rules> = mapOf(
        AgeBand.UNSET to LEGACY,
        AgeBand.AGE_3_4 to Rules(
            answers = listOf(2 to 2, 5 to 3, 9 to 4, MAX to 6),
            flagAnswers = listOf(2 to 2, 5 to 3, 9 to 4, MAX to 6),
            windows = images(Window(6, 1)) + mapOf(
                QuizType.FLAG to Window(8, 1),
                QuizType.COUNT to Window(5, 1),      // compter de 1 à 5
                QuizType.NUMBER to Window(6, 1),     // chiffres 0 à 5
                QuizType.LETTER to Window(8, 1),
                QuizType.COLOR to Window(6, 1),      // sans rose ni marron
                QuizType.SHAPE to Window(5, 1),      // rond, carré, triangle, étoile, cœur
                QuizType.JOB to Window(8, 1),
                QuizType.SOUND to Window(10, 1)
            ),
            hidden = listOf(Routes.SHMUP, Routes.QUIZ_FLAG, Routes.HUB_LETTERS, Routes.HUB_MATHS, HARD_SONGS),
            vroumDifficulty = 0,
            arcadeSeconds = 60,                      // deux fois plus long : les étoiles accélèrent deux fois moins vite
            stars = 0.5f to 0.7f,                    // plus doux : trois étoiles dès 7 sur 10
            jelly = Jelly(kinds = -1, maxKinds = 4, goal = 0.6f, hint = 3f, luck = 0.25f),
            cubes = Cubes(kit = 0, plans = 0, hint = 0f),
            matters = 1                              // sable, eau, graines, neige, cuillère : ni feu ni lave
        ),
        AgeBand.AGE_5_6 to Rules(
            answers = LEGACY.answers,
            flagAnswers = LEGACY.flagAnswers,
            windows = LEGACY.windows,
            hidden = listOf(Routes.SHMUP, Routes.HUB_MATHS),
            vroumDifficulty = 0,
            arcadeSeconds = 30,
            cubes = Cubes(kit = 1, plans = 1, hint = 6f),
            matters = 2
        ),
        AgeBand.AGE_7_PLUS to Rules(
            answers = listOf(2 to 6, MAX to 8),
            flagAnswers = listOf(2 to 9, MAX to 15),
            windows = images(Window(16, 3)) + (QuizType.FLAG to Window(32, 3)),
            hidden = emptyList(),
            vroumDifficulty = 1,
            arcadeSeconds = 30,
            stars = 0.6f to 0.9f,
            jelly = Jelly(kinds = 1, maxKinds = 6, goal = 1.3f, hint = 8f, luck = 0.16f)
        )
    )

    fun of(band: AgeBand): Rules = table.getValue(band)

    /** Nombre de réponses proposées en difficulté automatique, au niveau [level] du profil. */
    fun answers(band: AgeBand, type: QuizType, level: Int): Int =
        of(band).let { if (type == QuizType.FLAG) it.flagAnswers else it.answers }.first { level <= it.first }.second

    /**
     * Combien d'items (les plus familiers d'abord) le quiz met en jeu, sur [poolSize] ; jamais moins que [choices],
     * le nombre de réponses à afficher.
     */
    fun poolSize(band: AgeBand, type: QuizType, learned: Int, choices: Int, poolSize: Int): Int {
        val w = of(band).windows[type] ?: return poolSize
        return (w.base + w.perLearned * learned).coerceIn(choices.coerceAtMost(poolSize), poolSize)
    }

    /** L'activité [id] (route ou [HARD_SONGS]) est-elle affichée ? [allowed] = celles qu'un parent a réaffichées. */
    fun isShown(band: AgeBand, allowed: Set<String>, id: String): Boolean = id !in of(band).hidden || id in allowed

    /** Niveau de difficulté maximal des morceaux à apprendre (1 facile … 3 difficile). */
    fun maxSongLevel(band: AgeBand, allowed: Set<String>): Int = if (isShown(band, allowed, HARD_SONGS)) 3 else 1

    // Activités réaffichées par un parent, telles qu'enregistrées en base.
    fun encodeAllowed(allowed: Set<String>): String = allowed.sorted().joinToString("|")
    fun decodeAllowed(raw: String?): Set<String> = (raw ?: "").split("|").filter { it.isNotEmpty() }.toSet()
}

/** L'activité [id] (route ou [AgeRules.HARD_SONGS]) est-elle affichée pour ce profil ? */
fun ChildProfile.shows(id: String): Boolean = AgeRules.isShown(age, allowed, id)
