package com.goodbrainrot.app.ui.arena

import com.goodbrainrot.app.ui.forest.*
import com.goodbrainrot.app.QuizType
import com.goodbrainrot.app.data.AgeBand
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

// ===========================================================================
// Les Copains Boing — les règles : ce que l'enfant apprend donne des pouvoirs à son compagnon et le fait grandir ;
// les rivaux sont tirés à sa mesure. Du calcul pur, sans Android, vérifié par ArenaTest.
//
// Personne ne se bat pour de vrai : on se chatouille à coups de fougère. Une jauge de fou rire monte ; celui qui
// n'en peut plus de rire s'envole hors du rond en rebondissant.
// ===========================================================================

/**
 * Un pouvoir. [quiz] : le quiz qui l'apprend (null : [START], donné d'office, [SNOW], celui du yéti à sa place, et [LULLABY], appris avec les morceaux de musique).
 * [laugh] fou rire donné ; [hold] secondes où l'autre est occupé (danse, dodo, vertige) ; [calm] fou rire repris ;
 * [hit] instant du contact et [dur] durée du numéro (s). [key] est enregistré : ne jamais le changer.
 */
internal enum class Power(val key: String, val quiz: QuizType?, val laugh: Float, val hold: Float, val calm: Float, val hit: Float, val dur: Float) {
    START("spin", null, 0.165f, 0.5f, 0f, 1.10f, 2.0f),
    LETTERS("letters", QuizType.LETTER, 0.186f, 0f, 0f, 1.35f, 2.4f),
    NUMBERS("numbers", QuizType.NUMBER, 0.187f, 0f, 0f, 1.70f, 2.5f),
    RAINBOW("rainbow", QuizType.COLOR, 0.181f, 0.3f, 0f, 1.45f, 2.4f),
    SHAPES("shapes", QuizType.SHAPE, 0.172f, 1.2f, 0f, 1.20f, 2.3f),
    TWINS("twins", QuizType.COUNT, 0.186f, 0f, 0f, 1.35f, 2.6f),
    SHOUT("shout", QuizType.SOUND, 0.178f, 0.5f, 0f, 1.15f, 2.1f),
    GIANT("giant", QuizType.IMG_ANIMAL, 0.190f, 0f, 0f, 1.50f, 2.7f),
    BUMPER("bumper", QuizType.IMG_VEHICLE, 0.187f, 0f, 0f, 1.55f, 2.6f),
    DINO("dino", QuizType.IMG_DINO, 0.180f, 0.4f, 0f, 1.45f, 2.5f),
    FLOWER("flower", QuizType.IMG_FLOWER, 0.172f, 0.8f, 0f, 1.10f, 2.7f),
    DANCE("dance", QuizType.INSTRUMENT, 0.184f, 1.8f, 0f, 0.95f, 2.0f),
    GLOBE("globe", QuizType.FLAG, 0.188f, 0f, 0f, 1.50f, 2.6f),
    FOAM("foam", QuizType.JOB, 0.170f, 0.9f, 0f, 1.25f, 2.5f),
    HUG("hug", QuizType.MAMA, 0.110f, 0f, 0.17f, 1.10f, 2.2f),
    LULLABY("lullaby", null, 0.186f, 2.4f, 0f, 1.20f, 2.0f),
    SNOW("snow", null, 0.165f, 0.6f, 0f, 1.35f, 2.4f);

    companion object {
        /** Mots sus pour de bon qu'il faut pour les niveaux 1, 2 et 3 ; pour la berceuse, des morceaux appris. */
        val WORDS = intArrayOf(3, 5, 8)
        val SONGS = intArrayOf(1, 2, 4)
        val LEARNT = entries.filter { it != START && it != SNOW }
        fun of(key: String?): Power? = entries.firstOrNull { it.key == key }
    }

    /** Su depuis toujours, sans quiz. */
    val innate: Boolean get() = this == START || this == SNOW
    /** Le même pouvoir, chez ce compagnon : le yéti ne fait pas la toupie, il roule une boule de neige. */
    fun by(k: Kind?): Power = if (this == START && k == Kind.YETI) SNOW else this
    val steps: IntArray get() = if (this == LULLABY) SONGS else WORDS
    /** Niveau (0 : pas encore appris) pour [n] mots sus. */
    fun level(n: Int): Int = if (innate) 1 else steps.count { n >= it }
    /** Combien il manque pour le niveau suivant (0 : tout est appris). */
    fun missing(n: Int): Int = steps.firstOrNull { it > n }?.minus(n) ?: 0
}

/** Ce que l'enfant sait : mots acquis par pouvoir, et au total. */
internal class Learning(private val words: Map<Power, Int>, val total: Int) {
    fun words(p: Power): Int = words[p] ?: 0
    fun level(p: Power): Int = p.level(words(p))
    val known: List<Power> get() = Power.entries.filter { it != Power.SNOW && level(it) > 0 }
    /** Taille du compagnon : 0 bébé … 4 champion. */
    val growth: Int get() = GROWTH.count { total >= it }
    /** Mots qu'il manque pour grandir encore (0 : il est au plus grand). */
    val toGrow: Int get() = GROWTH.firstOrNull { it > total }?.minus(total) ?: 0
    /** Le pouvoir le plus proche d'être appris ou amélioré, de préférence tout neuf. */
    fun nearest(shown: (Power) -> Boolean): Power? = Power.LEARNT.filter { shown(it) && it.missing(words(it)) > 0 }
        .minByOrNull { it.missing(words(it)) * 10 + (if (level(it) == 0) 0 else 15) + (if (it == Power.LULLABY) 25 else 0) + it.ordinal * 0.1f }

    companion object { val GROWTH = intArrayOf(6, 20, 45, 90) }
}

/** Ce que vaut un compagnon dans le rond. */
internal class Boxer(
    val punch: Float, val haste: Float, val soft: Float, val wit: Float,
    /** Pouvoirs emportés, dans l'ordre où ils viennent, et leur niveau. */
    val powers: List<Pair<Power, Int>>,
    /** Chance de sauter de lui-même à temps ; pour un rival, justesse de ses pouvoirs (0..1). */
    val reflex: Float = 0f, val aim: Float = 0f,
    /** Durée de l'élan avant un coup : c'est ce que l'enfant regarde pour sauter. */
    val windup: Float = 0.62f
)

/** L'aide au jeu selon l'âge. */
internal class ArenaHelp(val oneButton: Boolean, val window: Float, val start: Float, val windup: Float) {
    companion object {
        fun of(age: AgeBand): ArenaHelp = when (age) {
            AgeBand.AGE_3_4 -> ArenaHelp(true, 1.7f, 0.05f, 1.18f)
            AgeBand.AGE_5_6 -> ArenaHelp(false, 1.35f, 0.25f, 1.08f)
            AgeBand.AGE_7_PLUS -> ArenaHelp(false, 1f, 0.45f, 0.95f)
            AgeBand.UNSET -> ArenaHelp(false, 1.25f, 0.30f, 1.03f)
        }
    }
}

/** Le rival du prochain match : son allure se déduit de [seed], sa force de l'enfant. */
internal class Rival(val seed: Int, val boxer: Boxer, val growth: Int)

internal object ArenaRules {
    const val CARRIED = 3

    /** Le compagnon de l'enfant : grandir le rend un peu plus fort, chaque pouvoir su aussi. */
    fun champion(l: Learning, order: List<Power>, kind: Kind? = null): Boxer {
        val mine = carried(l, order)
        val g = strength(l.growth, mine)
        return Boxer(punch = g * heft(kind), haste = 1f / heft(kind), soft = 1f, wit = 1f + 0.02f * min(10, l.known.size - 1), powers = mine.map { it.by(kind) to l.level(it) }, reflex = 0.22f)
    }

    /** Les pouvoirs emportés : ceux que l'enfant a choisis, puis les plus forts qu'il connaît. */
    fun carried(l: Learning, order: List<Power>): List<Power> {
        val known = l.known
        val mine = order.filter { it in known }.distinct().take(CARRIED)
        val rest = known.filter { it !in mine }.sortedByDescending { l.level(it) * 10 + (if (it == Power.START) -20 else 0) + it.laugh }
        return (mine + rest).take(CARRIED)
    }

    /** Le yéti est lourd : il frappe plus fort et moins souvent, ni meilleur ni moins bon que les autres. */
    fun heft(k: Kind?): Float = if (k == Kind.YETI) 1.08f else 1f

    private fun strength(growth: Int, powers: List<Power>): Float = 1f + 0.025f * growth + 0.02f * (powers.size - 1)

    /**
     * Un rival à la mesure de l'enfant. [grade] (0..1) suit ses réussites ; [losses] : défaites de suite. Une défaite
     * amène un rival plus tendre, deux un rival à moitié endormi : jamais de longue série perdue.
     * Le rival grandit avec l'enfant, un peu moins vite : apprendre donne toujours un avantage.
     */
    fun rival(l: Learning, grade: Float, losses: Int, boss: Boolean, help: ArenaHelp, seed: Int, kind: Kind? = null): Rival {
        val rnd = Random(seed * 7919L + 17)
        val g = (grade - 0.15f * losses + (if (boss) 0.06f else 0f)).coerceIn(0f, 1f)
        val sleepy = losses >= 2
        val growth = (l.growth + (if (boss) 1 else rnd.nextInt(3) - 1)).coerceIn(0, 4)
        val n = min(CARRIED, max(1, l.known.size - (if (g < 0.3f) 1 else 0)))
        val level = (Power.LEARNT.maxOf { l.level(it) } - (if (g < 0.5f) 1 else 0)).coerceIn(1, 3)
        val powers = Power.LEARNT.shuffled(rnd).take(n).mapIndexed { i, p -> (if (i == 0) Power.START.by(kind).takeIf { it != Power.START } ?: p else p) to level }
        val mine = strength(l.growth, l.known.take(CARRIED))
        val punch = (1f + 0.7f * (mine - 1f)) * (if (sleepy) 0.30f else 0.74f + 1.42f * g)
        return Rival(
            seed, Boxer(
                punch = punch * heft(kind), haste = (if (sleepy) 0.55f else 0.92f + 0.22f * g) / heft(kind), soft = 1f, wit = if (sleepy) 0.6f else 0.85f + 0.25f * g,
                powers = powers, reflex = if (sleepy) 0f else 0.04f + 0.42f * g, aim = if (sleepy) 0f else 0.25f + 0.55f * g,
                windup = (1.02f - 0.36f * g) * help.windup
            ), growth
        )
    }

    /** Le niveau des rivaux après un match : il monte doucement, et redescend vite. */
    fun regrade(grade: Float, won: Boolean, margin: Float): Float =
        (if (won) grade + 0.03f + 0.09f * margin.coerceIn(0f, 1f) else grade - 0.16f).coerceIn(0f, 1f)
}
