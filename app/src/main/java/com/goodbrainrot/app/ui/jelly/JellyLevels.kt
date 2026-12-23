package com.goodbrainrot.app.ui.jelly

import com.goodbrainrot.app.data.AgeBand
import com.goodbrainrot.app.data.AgeRules
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

// ===========================================================================
// Animaux en gelée — le chemin : 72 niveaux en six mondes de douze. Chaque monde apporte UNE idée (la glace, le miel,
// les ballons, les œufs), d'abord seule et facile, puis mêlée au reste. Aucun nombre de coups imposé : on finit toujours,
// les étoiles disent seulement si on a trouvé de beaux gestes. JellyLevelsTest joue chaque niveau à chaque âge.
// ===========================================================================

/** Un niveau tel qu'écrit dans la table, avant d'être réglé pour l'âge de l'enfant. */
internal class JellyLevel(
    val number: Int, private val shape: String, private val kinds: Int, private val wants: String,
    private val ice: String = "", private val thick: String = "", private val honey: String = "", private val deep: String = "", private val balloons: String = ""
) {
    val world: Int get() = (number - 1) / JellyLevels.PER_WORLD
    val step: Int get() = (number - 1) % JellyLevels.PER_WORLD + 1

    private val rows = JellyLevels.SHAPES.getValue(shape).split("/")
    val w = rows[0].length
    val h = rows.size

    fun build(band: AgeBand, seed: Long): JellyBoard {
        val tune = AgeRules.of(band).jelly
        val n = w * h
        val open = BooleanArray(n) { rows[it / w][it % w] == 'o' }
        fun pick(mask: String, c: Int) = open[c] && mask.isNotEmpty() && JellyLevels.inMask(mask, c % w, c / w, w, h)
        val little = band == AgeBand.AGE_3_4
        val bal = BooleanArray(n) { pick(balloons, it) }
        val iceA = IntArray(n) { if (bal[it]) 0 else if (pick(thick, it)) (if (little) 1 else 2) else if (pick(ice, it)) 1 else 0 }
        val hon = IntArray(n) { if (bal[it]) 0 else if (pick(deep, it)) (if (little) 1 else 2) else if (pick(honey, it)) 1 else 0 }
        val goals = ArrayList<JGoal>()
        for (word in wants.split(" ").filter { it.isNotEmpty() }) {
            // (les œufs prennent du temps à descendre : leur nombre ne monte pas avec l'âge)
            val count = (word.drop(1).toInt() * (if (word[0] == 'e') minOf(1f, tune.goal) else tune.goal)).roundToInt()
            goals.add(when (word[0]) {
                'e' -> JGoal(JGoalType.EGG, JKind.EGG, max(1, count))
                '*' -> JGoal(JGoalType.POWER, -1, max(1, count))
                else -> JGoal(JGoalType.ANIMAL, JellyLevels.LETTERS.indexOf(word[0]), max(3, count))
            })
        }
        if (iceA.any { it > 0 }) goals.add(JGoal(JGoalType.ICE, -1, iceA.count { it > 0 }))
        if (hon.any { it > 0 }) goals.add(JGoal(JGoalType.HONEY, -1, hon.count { it > 0 }))
        if (bal.any { it }) goals.add(JGoal(JGoalType.BALLOON, -1, bal.count { it }))
        return JellyBoard(w, h, open, iceA, hon, bal, cast(goals, tune), goals, Random(seed), tune.luck)
    }

    /** Les animaux du niveau : ceux qu'on demande, puis d'autres, qui changent d'un niveau à l'autre. */
    private fun cast(goals: List<JGoal>, tune: AgeRules.Jelly): IntArray {
        val out = LinkedHashSet<Int>()
        for (g in goals) if (g.type == JGoalType.ANIMAL) out.add(g.kind)
        // (avec des œufs à faire descendre, pas d'animal de plus : il faut pouvoir creuser dessous)
        val more = if (goals.any { it.type == JGoalType.EGG }) minOf(0, tune.kinds) else tune.kinds
        val size = (kinds + more).coerceIn(4, tune.maxKinds)
        var k = number * 3
        while (out.size < size) { out.add(k % JKind.ANIMALS); k++ }
        return out.toIntArray()
    }
}

internal object JellyLevels {
    const val PER_WORLD = 12
    const val LETTERS = "DFEPLOB"        // canard (Duck), grenouille, éléphant, cochon, lion, hibou (Owl), ours (Bear)

    val SHAPES: Map<String, String> = mapOf(
        "small" to "ooooo/ooooo/ooooo/ooooo/ooooo",
        "six" to "oooooo/oooooo/oooooo/oooooo/oooooo/oooooo",
        "round" to " oooo /oooooo/oooooo/oooooo/oooooo/ oooo ",
        "seven" to "ooooooo/ooooooo/ooooooo/ooooooo/ooooooo/ooooooo/ooooooo",
        "soft" to " ooooo /ooooooo/ooooooo/ooooooo/ooooooo/ooooooo/ ooooo ",
        "heart" to " oo oo /ooooooo/ooooooo/ooooooo/ooooooo/ ooooo /  ooo  ",
        "cross" to "  ooo  /  ooo  /ooooooo/ooooooo/ooooooo/  ooo  /  ooo  ",
        "diamond" to "  ooo  / ooooo /ooooooo/ooooooo/ooooooo/ ooooo /  ooo  ",
        "donut" to "ooooooo/ooooooo/ooooooo/ooo ooo/ooooooo/ooooooo/ooooooo",
        "bear" to "oo   oo/ooooooo/ooooooo/ooooooo/ooooooo/ooooooo/ ooooo ",
        "bow" to "ooo ooo/ooooooo/ooooooo/ ooooo /ooooooo/ooooooo/ooo ooo",
        "steps" to "ooooo  /oooooo /ooooooo/ooooooo/ooooooo/ oooooo/  ooooo",
        "house" to "  ooo  / ooooo /ooooooo/ooooooo/ooooooo/ooooooo/ooooooo",
        "eyes" to "ooooooo/ooooooo/o o o o/ooooooo/ooooooo/ooooooo/ ooooo ",
    )

    /** Dessins pour poser la glace, le miel et les ballons : « mid », « row3 », « x »… plusieurs séparés par « + ». */
    fun inMask(mask: String, x: Int, y: Int, w: Int, h: Int): Boolean = mask.split("+").any { m ->
        val cx = (w - 1) / 2f; val cy = (h - 1) / 2f
        val dx = abs(x - cx); val dy = abs(y - cy)
        val arg = m.dropWhile { !it.isDigit() }.toIntOrNull() ?: 0
        when (m.takeWhile { !it.isDigit() }) {
            "mid" -> dx <= 1f && dy <= 1f
            "heart" -> dx < 0.6f && dy < 0.6f
            "plus" -> (dx < 0.6f && dy <= 2f) || (dy < 0.6f && dx <= 2f)
            "x" -> abs(dx - dy) < 0.1f && dx <= 2f
            "row" -> y == arg
            "col" -> x == arg
            "bottom" -> y >= h - arg
            "top" -> y < arg
            "sides" -> x < arg || x >= w - arg
            "ring" -> max(dx, dy) in (arg - 0.6f)..(arg + 0.1f)
            "corners" -> dx > cx - 1.1f && dy > cy - 1.1f && dx + dy > cx + cy - 1.1f
            "dots" -> x % 2 == 1 && y % 2 == 1
            "four" -> dx in 1.4f..2.1f && dy in 1.4f..2.1f
            "pair" -> dx in 1.4f..2.1f && dy < 0.6f
            "check" -> (x + y) % 2 == 0 && y in 2..h - 3
            "smile" -> (y == h - 2 && dx <= 1f) || (y == h - 3 && dx in 1.5f..2.1f)
            else -> error("dessin inconnu : $m")
        }
    }

    private var made = 0
    private fun L(shape: String, kinds: Int, wants: String, ice: String = "", thick: String = "", honey: String = "", deep: String = "", balloons: String = "") =
        JellyLevel(++made, shape, kinds, wants, ice, thick, honey, deep, balloons)

    val ALL: List<JellyLevel> = listOf(
        // ---- 1. La chambre arc-en-ciel : aligner trois, puis découvrir les pouvoirs
        L("small", 4, "L8"), L("small", 4, "F10"), L("six", 4, "E14"), L("six", 4, "*3"),
        L("six", 4, "P16"), L("round", 4, "D10 L10"), L("six", 5, "*3"), L("round", 5, "O15"),
        L("seven", 5, "B14 F14"), L("soft", 5, "*4"), L("heart", 5, "P16 E14"), L("seven", 5, "L18 *2"),
        // ---- 2. La banquise : libérer les animaux pris dans la glace
        L("six", 4, "", ice = "heart+pair"), L("six", 4, "", ice = "mid+pair"), L("round", 4, "E12", ice = "corners"), L("seven", 5, "", ice = "plus"),
        L("seven", 5, "O12", ice = "x"), L("soft", 5, "", ice = "row3"), L("seven", 5, "", thick = "heart+pair"), L("heart", 5, "D14", ice = "mid"),
        L("cross", 5, "", ice = "ring1"), L("seven", 5, "F15", thick = "four"), L("diamond", 5, "", ice = "ring2"), L("seven", 6, "B8", ice = "ring2", thick = "heart"),
        // ---- 3. La ruche : nettoyer le miel en alignant par-dessus
        L("six", 4, "", honey = "heart+pair"), L("six", 4, "", honey = "mid+corners"), L("round", 5, "B6", honey = "plus"), L("seven", 5, "", honey = "mid+four"),
        L("soft", 5, "D9", honey = "x"), L("bear", 5, "", honey = "row3+row4"), L("seven", 5, "", deep = "mid"), L("heart", 5, "L9", honey = "ring1"),
        L("seven", 5, "", honey = "check"), L("bow", 5, "P9", honey = "mid+pair"), L("donut", 5, "", honey = "ring1", deep = "four"), L("seven", 6, "*2", honey = "mid+ring2"),
        // ---- 4. Le ciel des ballons : les faire éclater en alignant à côté
        L("six", 4, "", balloons = "heart+pair"), L("six", 4, "F10", balloons = "corners"), L("round", 5, "", balloons = "row3"), L("seven", 5, "", balloons = "x"),
        L("seven", 5, "P9", balloons = "dots"), L("soft", 5, "", balloons = "ring1+four"), L("house", 5, "O12", balloons = "row3"), L("seven", 5, "", balloons = "plus", ice = "four"),
        L("steps", 5, "D8 E8", balloons = "x"), L("seven", 5, "", balloons = "four+heart", honey = "ring1"), L("eyes", 5, "B9", balloons = "smile"), L("seven", 6, "*2", balloons = "ring2"),
        // ---- 5. Le poulailler : faire descendre les œufs dans les paniers
        L("small", 4, "e2"), L("six", 4, "e2"), L("six", 4, "e2 D12"), L("seven", 5, "e3"),
        L("soft", 5, "e2 P12"), L("house", 5, "e3", honey = "mid"), L("seven", 5, "e3", balloons = "pair+heart"), L("heart", 5, "e3 L12"),
        L("seven", 5, "e2", ice = "row4"), L("bear", 5, "e4"), L("seven", 5, "e2", honey = "row3"), L("seven", 5, "e4 *2"),
        // ---- 6. La grande fête : toutes les idées ensemble
        L("seven", 5, "F9", ice = "corners", honey = "mid"), L("soft", 5, "", honey = "plus", balloons = "four"), L("seven", 5, "e2 O12", ice = "x"), L("heart", 5, "*3", honey = "mid"),
        L("cross", 5, "B8", balloons = "ring1"), L("donut", 5, "e2", honey = "four", ice = "ring1"), L("seven", 6, "D8 P8", balloons = "pair", ice = "plus"), L("diamond", 5, "e2", honey = "ring2"),
        L("eyes", 6, "L9 E9", thick = "row4"), L("bow", 5, "*2 P9", balloons = "row3", honey = "mid"), L("house", 5, "e3 F12", ice = "ring1", honey = "row6"), L("seven", 5, "e2", honey = "mid", ice = "four", balloons = "corners"),
    )
    val COUNT = ALL.size
    val WORLDS = COUNT / PER_WORLD

    fun of(number: Int): JellyLevel = ALL[(number - 1).coerceIn(0, COUNT - 1)]

    /** Le mode calme : un grand plateau sans but ni fin. */
    fun calm(band: AgeBand, seed: Long): JellyBoard {
        val tune = AgeRules.of(band).jelly
        val rnd = Random(seed)
        val kinds = (0 until JKind.ANIMALS).shuffled(rnd).take((5 + tune.kinds).coerceIn(4, tune.maxKinds)).toIntArray()
        return JellyBoard(7, 7, BooleanArray(49) { true }, IntArray(49), IntArray(49), BooleanArray(49), kinds, emptyList(), rnd, tune.luck + 0.10f)
    }

    // ------------------------------------------------------------------ étoiles
    /**
     * Combien de gestes un enfant ordinaire met à finir ce niveau à cet âge : quelques parties jouées à blanc, moitié
     * au hasard, moitié bien vues. Les étoiles se mesurent à cela, jamais à un chronomètre.
     */
    fun par(level: JellyLevel, band: AgeBand): Int {
        val runs = (1..9).map { JellyPlayer.play(level.build(band, 7919L * level.number + it), Random(it), 0.5f) }.sorted()
        return max(4, runs[4])
    }

    fun stars(moves: Int, par: Int): Int = if (moves <= par * 1.3f + 2f) 3 else if (moves <= par * 2.3f + 4f) 2 else 1
}

/** Joue tout seul : sert à étalonner les étoiles, à montrer le jeu, et aux tests. */
internal object JellyPlayer {
    /** Nombre de gestes pour gagner (ou [limit] si ce n'est pas fini). [skill] : part de gestes bien choisis. */
    fun play(b: JellyBoard, rnd: Random, skill: Float, limit: Int = 400, check: (JellyBoard) -> Unit = {}): Int {
        settle(b, check)
        while (!b.won && b.moves < limit) {
            val all = b.possibleMoves()
            if (all.isEmpty()) error("plateau coincé")
            val m = if (rnd.nextFloat() < skill) all[0] else all[rnd.nextInt(all.size)]
            if (m.b < 0) b.tryFire(m.a) else b.trySwap(m.a, m.b)
            settle(b, check)
        }
        return b.moves
    }

    fun settle(b: JellyBoard, check: (JellyBoard) -> Unit = {}) {
        while (b.step() != null) check(b)
        if (!b.hasMove()) b.reshuffle()
        check(b)
    }
}
