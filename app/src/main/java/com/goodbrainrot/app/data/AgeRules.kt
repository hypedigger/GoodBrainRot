package com.goodbrainrot.app.data

import com.goodbrainrot.app.QuizType
import com.goodbrainrot.app.ui.Routes
import com.goodbrainrot.app.ui.trail.TRAIL_OPEN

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
        fun ofYears(years: Int): AgeBand = if (years <= 4) AGE_3_4 else if (years <= 6) AGE_5_6 else AGE_7_PLUS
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

    /** Un dinosaure à la maison : [knocks] coups pour casser l'œuf, [facts] choses à apprendre par espèce (les plus simples d'abord). */
    class Dino(val knocks: Int, val facts: Int)

    /**
     * Le chasseur de couleurs : [colours] couleurs demandées, [extras] ce qui s'y ajoute (0 rien, 1 deux couleurs à la suite, clair et
     * foncé, 2 aussi « quelque chose de rond »), [hold] secondes à viser sans bouger.
     */
    class Hunt(val colours: Int = 8, val extras: Int = 1, val hold: Float = 1.1f)

    /**
     * Cubidou : [kit] la boîte de matières (0 six, 1 quatorze, 2 toutes), [plans] le niveau des plans proposés, [hint]
     * secondes d'hésitation avant que les cubes manquants d'un plan se montrent (0 : toujours visibles).
     */
    class Cubes(val kit: Int, val plans: Int, val hint: Float)

    /**
     * La machine à billes : [kit] les pièces et les défis proposés (0 les plus simples, 1, 2 tous), [easy] les pièces s'attirent
     * de plus loin et se tournent seules, [near] le panneau vu de plus près au début d'une machine, [hint] secondes d'hésitation
     * avant que les pièces manquantes d'un défi se montrent (0 : toujours visibles).
     */
    class Marbles(val kit: Int, val easy: Boolean, val near: Float, val hint: Float)

    /**
     * [answers] / [flagAnswers] : réponses proposées, par niveau du profil (« jusqu'au niveau N → tant »).
     * [windows] : quiz dont le contenu démarre réduit (les autres montrent tout).
     * [hidden] : activités masquées (routes, ou [HARD_SONGS]), qu'un parent peut réafficher.
     * [vroumDifficulty] : 0 facile, 1 moyen, 2 difficile. [arcadeSeconds] : durée d'une partie (Bulles, Pluie d'étoiles).
     * [jump] : Saut vers les étoiles, voir [Jump].
     * [matters] : richesse de la boîte à matières (1 : six matières douces, 2 : dix, 3 : toutes, voir ui.matter.Matter).
     * [toss] : Le grand lancer, voir [Toss].
     * [broom] : Balai volant, le niveau proposé au premier vol : 0 doux (passages larges, le balai se redresse, on n'est jamais arrêté), 1 normal, 2 corsé.
     * [rivals] : Le trou gourmand, voir [Rivals].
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
        val dino: Dino = Dino(knocks = 3, facts = 7),
        val hunt: Hunt = Hunt(),
        val cubes: Cubes = Cubes(kit = 2, plans = 2, hint = 12f),
        val marbles: Marbles = Marbles(kit = 2, easy = false, near = 1f, hint = 40f),
        val matters: Int = 3,
        val jump: Jump = Jump(),
        val toss: Toss = Toss(),
        val broom: Int = 1,
        val rivals: Rivals = Rivals()
    )

    /**
     * Le trou gourmand : les petits trous rivaux. [levels] : pour chacun, le palier où l'enfant est plus gros que lui quoi qu'il
     * ait volé. [start] : taille au départ, et [lead] taille permise, par rapport au palier suivant de l'enfant ; [grow] : à quelle allure il la rejoint (par seconde) ; [pace] vitesse et
     * [flee] vitesse de fuite, par rapport à celle de l'enfant.
     */
    class Rivals(val levels: List<Int> = listOf(2, 4, 5), val start: Float = 1.10f, val lead: Float = 0.94f, val grow: Float = 0.45f, val pace: Float = 0.55f, val flee: Float = 0.50f)

    /**
     * Le grand lancer. [window] : secondes d'écart permises autour du bon moment ; [patient] : touché trop tôt, le yéti
     * attend l'instant au lieu de rater ; [floor] : force du coup le moins bien ajusté. [metre] : longueur de piste d'une
     * unité affichée, [posts] : un panneau toutes les tant d'unités (1 : on compte les panneaux). [puffs] : coups de vent
     * à donner en vol. [tricks] : glace et congères en plus des trampolines.
     */
    class Toss(
        val window: Float = 0.30f, val floor: Float = 0.35f, val patient: Boolean = false, val period: Float = 2.2f,
        val metre: Float = 0.5f, val posts: Int = 10, val puffs: Int = 1, val tricks: Boolean = true, val throws: Int = 3
    )

    /**
     * Saut vers les étoiles. [saves] : rattrapages par la montgolfière avant la fin (-1 : toujours). [goal] : nuage où
     * l'ascension s'achève sur la lune (0 : sans fin). [magnet] : aide à viser le nuage suivant (0 à 1). [half] :
     * demi-largeur où l'on se pose. [forks] : deux nuages côte à côte, l'un facile, l'autre plein d'étoiles. [tricks] :
     * nuages qui voyagent ou qui fondent.
     */
    class Jump(
        val saves: Int = 3, val goal: Int = 0, val magnet: Float = 0.5f, val half: Float = 1.15f, val gap: Float = 2.2f,
        val forks: Boolean = true, val tricks: Boolean = false
    )

    private const val MAX = Int.MAX_VALUE
    private val IMAGE_TYPES = listOf(QuizType.IMG_ANIMAL, QuizType.IMG_VEHICLE, QuizType.IMG_DINO, QuizType.IMG_FLOWER, QuizType.IMG_TREE, QuizType.IMG_MIXED)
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
            hidden = listOfNotNull(Routes.SHMUP, Routes.QUIZ_FLAG, Routes.HUB_LETTERS, Routes.HUB_MATHS, Routes.TRAIL.takeIf { TRAIL_OPEN }, HARD_SONGS),
            vroumDifficulty = 0,
            arcadeSeconds = 60,                      // deux fois plus long : les étoiles accélèrent deux fois moins vite
            stars = 0.5f to 0.7f,                    // plus doux : trois étoiles dès 7 sur 10
            jelly = Jelly(kinds = -1, maxKinds = 4, goal = 0.6f, hint = 3f, luck = 0.25f),
            dino = Dino(knocks = 2, facts = 4),
            hunt = Hunt(colours = 6, extras = 0, hold = 0.9f),
            cubes = Cubes(kit = 0, plans = 0, hint = 0f),
            marbles = Marbles(kit = 0, easy = true, near = 1.6f, hint = 0f),
            matters = 1,                              // sable, eau, graines, neige, cuillère : ni feu ni lave
            jump = Jump(saves = -1, goal = 20, magnet = 1f, half = 1.35f, gap = 2.0f, forks = false),
            toss = Toss(window = 0.55f, floor = 0.6f, patient = true, period = 2.6f, metre = 5.5f, posts = 1, puffs = 2, tricks = false),
            broom = 0,
            rivals = Rivals(levels = listOf(1, 3), start = 0.90f, lead = 0.62f, grow = 0.12f, pace = 0.32f, flee = 0.25f)      // deux, plus petits que l'enfant et plus lents
        ),
        AgeBand.AGE_5_6 to Rules(
            answers = LEGACY.answers,
            flagAnswers = LEGACY.flagAnswers,
            windows = LEGACY.windows,
            hidden = listOf(Routes.SHMUP, Routes.HUB_MATHS),
            vroumDifficulty = 0,
            arcadeSeconds = 30,
            dino = Dino(knocks = 3, facts = 6),
            cubes = Cubes(kit = 1, plans = 1, hint = 6f),
            marbles = Marbles(kit = 1, easy = true, near = 1.25f, hint = 20f),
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
            jelly = Jelly(kinds = 1, maxKinds = 6, goal = 1.3f, hint = 8f, luck = 0.16f),
            jump = Jump(saves = 2, magnet = 0.2f, half = 1.05f, gap = 2.4f, tricks = true),
            hunt = Hunt(extras = 2),
            toss = Toss(window = 0.20f, floor = 0.15f, period = 1.9f, puffs = 2),
            broom = 2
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
