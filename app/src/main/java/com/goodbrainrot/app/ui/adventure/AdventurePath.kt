package com.goodbrainrot.app.ui.adventure

import com.goodbrainrot.app.QuizType
import com.goodbrainrot.app.data.AgeBand
import com.goodbrainrot.app.data.AgeRules
import com.goodbrainrot.app.ui.LearnInstrument
import com.goodbrainrot.app.ui.PIANO_SONGS
import com.goodbrainrot.app.ui.Routes
import com.goodbrainrot.app.ui.XYLOPHONE_SONGS
import com.goodbrainrot.app.ui.categoryKey
import com.goodbrainrot.app.ui.little.LittleKind

/**
 * Le chemin de l'aventure : l'ordre des activités pour chaque âge, et ce que l'enfant sait déjà. Du calcul pur
 * (AdventurePathTest).
 *
 * Une étape n'a pas de mémoire à elle : elle est franchie quand l'enfant SAIT ce qu'elle demande, où qu'il l'ait appris.
 * Le chemin commence donc là où il en est, et rien ne se perd. Aucune activité n'est fermée ailleurs dans l'appli.
 */

/**
 * Une étape : une activité ([route]) et ce qu'il y faut en tout : [need] mots d'un quiz ([type]), un morceau de musique
 * ([song]), ou [need] fois une chose faite de ses mains ([made] : un jeu des « Petites mains », [DRAWINGS] ou [SCRIBBLES]).
 */
internal class Step(val route: String, val type: QuizType?, val need: Int, val song: String? = null, val made: String? = null) {
    val id: String get() = song ?: "${made ?: type!!.name}:$need"
}
/** Clé des dessins gardés, parmi les choses faites de ses mains. */
internal const val DRAWINGS = "drawings"
/** Clé des gribouillis des tout-petits : une feuille où l'on a tracé quelques gestes. */
internal const val SCRIBBLES = "scribbles"

/** Une île du voyage ; au bout, une surprise. L'ordre des valeurs est enregistré : ne jamais les renommer. */
internal enum class World { MEADOW, BEACH, FOREST, VOLCANO, CASTLE }

internal class Leg(val world: World, val steps: List<Step>)

/**
 * Ce que l'enfant sait : mots acquis par catégorie de quiz, morceaux appris. [begun] : mots trouvés une fois, pas encore
 * acquis. [made] : puzzles et dessins faits, petits jeux terminés. [crossed] : étapes franchies un jour ; elles le restent, même si l'âge du profil ou les images changent.
 */
internal class Known(val learned: Map<String, Int>, val songs: Set<String>, val begun: Map<String, Int> = emptyMap(), val crossed: Set<String> = emptySet(), val made: Map<String, Int> = emptyMap()) {
    fun has(s: Step): Boolean = s.id in crossed || when { s.made != null -> (made[s.made] ?: 0) >= s.need; s.type != null -> (learned[categoryKey(s.type)] ?: 0) >= s.need; else -> s.song in songs }
    /** Avancement de l'étape, de 0 à 1 : un mot trouvé une première fois compte déjà pour moitié. */
    fun share(s: Step): Float = when {
        has(s) -> 1f
        s.made != null -> (made[s.made] ?: 0).toFloat() / s.need
        s.type == null -> 0f
        else -> categoryKey(s.type).let { k -> (((learned[k] ?: 0) + 0.5f * (begun[k] ?: 0)) / s.need).coerceIn(0f, 0.95f) }
    }
}

/** Où en est l'enfant. [at] : l'étape en cours (rang dans tout le chemin), ou le nombre d'étapes quand tout est franchi. */
internal class Progress(val at: Int, val open: BooleanArray)

internal object AdventurePath {
    private val ROUTE = mapOf(
        QuizType.IMG_ANIMAL to Routes.QUIZ_IMG_ANIMAL, QuizType.IMG_VEHICLE to Routes.QUIZ_IMG_VEHICLE, QuizType.IMG_DINO to Routes.QUIZ_IMG_DINO,
        QuizType.IMG_FLOWER to Routes.QUIZ_IMG_FLOWER, QuizType.LETTER to Routes.QUIZ_LETTER, QuizType.NUMBER to Routes.QUIZ_NUMBER, QuizType.COUNT to Routes.QUIZ_COUNT,
        QuizType.COLOR to Routes.QUIZ_COLOR, QuizType.SHAPE to Routes.QUIZ_SHAPE, QuizType.SOUND to Routes.QUIZ_SOUND, QuizType.MAMA to Routes.QUIZ_MAMA,
        QuizType.JOB to Routes.QUIZ_JOB, QuizType.FLAG to Routes.QUIZ_FLAG, QuizType.INSTRUMENT to Routes.QUIZ_INSTRUMENT
    )
    private fun q(t: QuizType, n: Int) = Step(ROUTE.getValue(t), t, n)
    private fun m(i: LearnInstrument, id: String) = Step(Routes.learnLesson(i.key, id), null, 0, "${i.key}:$id")
    private fun l(k: LittleKind, n: Int = 1) = Step(k.route, null, n, made = k.key)
    private val draw = Step(Routes.DRAWING, null, 1, made = DRAWINGS)
    private val scribble = Step(Routes.SCRIBBLE, null, 1, made = SCRIBBLES)
    private val X = LearnInstrument.XYLOPHONE
    private val P = LearnInstrument.PIANO

    /** 3-4 ans : ce qu'on voit, ce qu'on entend, ce qu'on attrape ; puis formes, compter jusqu'à cinq, premières lettres. */
    private val LITTLE = listOf(
        Leg(World.MEADOW, listOf(q(QuizType.IMG_ANIMAL, 3), scribble, l(LittleKind.PAIRS), q(QuizType.COLOR, 3), q(QuizType.SOUND, 3))),
        Leg(World.BEACH, listOf(q(QuizType.IMG_VEHICLE, 3), l(LittleKind.BASKETS), q(QuizType.COUNT, 3), q(QuizType.IMG_ANIMAL, 6), m(X, "au_clair"))),
        Leg(World.FOREST, listOf(q(QuizType.MAMA, 3), l(LittleKind.SIZES), q(QuizType.SHAPE, 3), q(QuizType.NUMBER, 3), q(QuizType.IMG_FLOWER, 3))),
        Leg(World.VOLCANO, listOf(q(QuizType.IMG_DINO, 3), l(LittleKind.PUZZLE, 3), q(QuizType.COUNT, 5), q(QuizType.LETTER, 3), q(QuizType.INSTRUMENT, 3))),
        Leg(World.CASTLE, listOf(q(QuizType.JOB, 3), q(QuizType.COLOR, 6), draw, q(QuizType.NUMBER, 6), q(QuizType.LETTER, 6)))
    )
    /** 5-6 ans (et âge non précisé) : lettres et nombres dès le début, en alternance avec les images et la musique. */
    private val MIDDLE = listOf(
        Leg(World.MEADOW, listOf(q(QuizType.IMG_ANIMAL, 4), q(QuizType.LETTER, 4), q(QuizType.COUNT, 4), draw, q(QuizType.COLOR, 5))),
        Leg(World.BEACH, listOf(q(QuizType.IMG_VEHICLE, 4), q(QuizType.NUMBER, 5), q(QuizType.SHAPE, 5), m(X, "au_clair"), q(QuizType.LETTER, 8))),
        Leg(World.FOREST, listOf(q(QuizType.MAMA, 5), q(QuizType.IMG_FLOWER, 4), q(QuizType.SOUND, 6), q(QuizType.LETTER, 13), q(QuizType.COUNT, 8))),
        Leg(World.VOLCANO, listOf(q(QuizType.IMG_DINO, 5), q(QuizType.NUMBER, 9), q(QuizType.INSTRUMENT, 5), m(P, "twinkle"), q(QuizType.LETTER, 19))),
        Leg(World.CASTLE, listOf(q(QuizType.JOB, 6), l(LittleKind.PUZZLE, 3), q(QuizType.IMG_ANIMAL, 14), q(QuizType.FLAG, 4), q(QuizType.LETTER, 26)))
    )
    /** 7 ans et plus : l'alphabet et les nombres se confirment vite, puis le vaste monde. */
    private val BIG = listOf(
        Leg(World.MEADOW, listOf(q(QuizType.IMG_ANIMAL, 8), q(QuizType.LETTER, 13), q(QuizType.NUMBER, 8), draw, q(QuizType.SHAPE, 6))),
        Leg(World.BEACH, listOf(q(QuizType.IMG_VEHICLE, 8), q(QuizType.COUNT, 9), q(QuizType.FLAG, 5), m(X, "jingle"), q(QuizType.LETTER, 26))),
        Leg(World.FOREST, listOf(q(QuizType.IMG_FLOWER, 6), q(QuizType.MAMA, 8), l(LittleKind.PUZZLE, 6), q(QuizType.SOUND, 10), q(QuizType.FLAG, 12))),
        Leg(World.VOLCANO, listOf(q(QuizType.IMG_DINO, 8), q(QuizType.INSTRUMENT, 8), m(P, "ode"), q(QuizType.JOB, 10), q(QuizType.FLAG, 20))),
        Leg(World.CASTLE, listOf(q(QuizType.IMG_ANIMAL, 24), q(QuizType.IMG_DINO, 14), q(QuizType.FLAG, 32), m(P, "elise")))
    )

    /**
     * Le chemin d'un enfant. [pool] : combien de mots chaque quiz contient sur ce téléphone (une étape ne demande jamais
     * plus que ce qui existe) ; les activités masquées à son âge n'y figurent pas, sauf si un parent les a réaffichées.
     */
    fun of(age: AgeBand, allowed: Set<String>, pool: (QuizType) -> Int): List<Leg> {
        val legs = when (age) { AgeBand.AGE_3_4 -> LITTLE; AgeBand.AGE_7_PLUS -> BIG; else -> MIDDLE }
        val top = AgeRules.maxSongLevel(age, allowed)
        val seen = HashSet<String>()
        return legs.mapNotNull { l ->
            val s = l.steps.mapNotNull { s ->
                if (s.made != null) s.takeIf { AgeRules.isShown(age, allowed, it.route) }
                else if (s.type == null) s.takeIf { level(it.song!!) <= top }
                else { val n = minOf(s.need, pool(s.type)); if (n <= 0 || !AgeRules.isShown(age, allowed, s.route)) null else Step(s.route, s.type, n) }
            }.filter { seen.add(it.id) }
            if (s.isEmpty()) null else Leg(l.world, s)
        }
    }
    private fun level(song: String): Int = song.split(":").let { (i, id) -> (if (i == X.key) XYLOPHONE_SONGS else PIANO_SONGS).first { it.id == id }.level }

    /**
     * L'enfant se tient devant la première étape qu'il ne sait pas encore ; les ponts d'avant sont tous ouverts. Une étape
     * plus loin qu'il sait déjà est marquée faite : en y arrivant, il la traverse sans la refaire.
     */
    fun progress(legs: List<Leg>, known: Known): Progress {
        val all = legs.flatMap { it.steps }
        val done = BooleanArray(all.size) { known.has(all[it]) }
        val at = done.indexOfFirst { !it }.let { if (it < 0) all.size else it }
        return Progress(at, done)
    }

    /** Rang de la première étape du monde [w] dans tout le chemin. */
    fun startOf(legs: List<Leg>, w: Int): Int = legs.take(w).sumOf { it.steps.size }
    /**
     * L'île où se tient l'enfant, dans la liste des îles (les étapes de chaque monde, puis son cadeau). Au bout d'un
     * monde il s'arrête devant le cadeau ; celui-ci ouvert ([gifts], par rang de monde), il repart.
     */
    fun standing(legs: List<Leg>, at: Int, gifts: Set<Int>): Int {
        var step = 0; var isle = 0
        for ((w, l) in legs.withIndex()) {
            val end = step + l.steps.size
            if (at < end) return isle + (at - step)
            isle += l.steps.size
            if (at == end && w !in gifts || w == legs.lastIndex) return isle
            step = end; isle++
        }
        return 0
    }
    /** Le monde [w] est-il traversé ? */
    fun crossed(legs: List<Leg>, w: Int, at: Int): Boolean = at >= startOf(legs, w) + legs[w].steps.size
}
