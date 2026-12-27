package com.goodbrainrot.app.ui.trail

import kotlin.random.Random

/** Les formes gravées au-dessus des roues du cadenas. */
internal enum class Shape { CIRCLE, SQUARE, TRIANGLE }
/** Ce que portent les suspects : la couleur de leur écharpe. Le brin de laine trouvé en route a la même. */
internal enum class Wool(val rgb: Int) { RED(0xB8402F), BLUE(0x2F6C9E), GOLD(0xD9A02E), GREEN(0x4C8A4A) }
/** Une famille de mécanismes ; [spoken] : le signe est aussi dit, on peut l'avoir à l'oreille. */
internal enum class Kind { INK, DOORS, PADLOCK, STEPS, TORN, COUNT, LIFT, MAP, CODE, HANKY }

/** Un objet à ouvrir, avec sa clé. */
internal sealed class Puzzle(val kind: Kind) {
    /** Papier à l'encre invisible : la lampe fait venir [sign]. */
    class Ink(val sign: String) : Puzzle(Kind.INK)
    /** Des portes marquées [signs] ; la bonne est [at]. [small] : la clé trouvée est écrite en petit. */
    class Doors(val signs: List<String>, val at: Int, val key: String) : Puzzle(Kind.DOORS)
    /** Une roue par forme ; le chiffre de chaque forme est caché à l'endroit [spots] du décor. */
    class Padlock(val shapes: List<Shape>, val digits: List<Int>, val spots: List<Int>, val top: Int) : Puzzle(Kind.PADLOCK)
    /** Des traces, à suivre dans l'ordre [order]. */
    class Steps(val order: List<Int>) : Puzzle(Kind.STEPS)
    /** Un signe déchiré en trois morceaux, chacun tourné et posé ailleurs. */
    class Torn(val sign: String, val places: List<Int>, val turns: List<Int>) : Puzzle(Kind.TORN)
    class Count(val n: Int, val choices: List<Int>) : Puzzle(Kind.COUNT)
    /** Un étage à demander ; [written] : le numéro vient d'être trouvé, sinon on l'entend. */
    class Lift(val floors: Int, val to: Int, val written: Boolean) : Puzzle(Kind.LIFT)
    class Map(val cols: List<String>, val rows: Int, val col: Int, val row: Int) : Puzzle(Kind.MAP)
    /** [tiles] : les tuiles mélangées ; [word] : leur ordre. */
    class Code(val what: Word, val word: String, val tiles: List<String>) : Puzzle(Kind.CODE)
    /** Le mouchoir brodé. */
    class Hanky(val letter: String) : Puzzle(Kind.HANKY)
}

/** Les mots de la serrure à lettres : courts, chaque lettre s'y prononce comme elle s'écrit, et on les voit s'animer. */
internal enum class Word(private val forms: String) { MOON("fr LUNE en MOON it LUNA es LUNA ru ЛУНА"), SUN("en SUN it SOLE es SOL"), NEST("fr NID en NEST it NIDO es NIDO"), FROG("en FROG"), BOWL("fr BOL"), POPPY("ru МАК"), HOUSE("ru ДОМ");
    fun of(lang: String): String? { val f = forms.split(' '); val i = f.indexOf(lang); return if (i < 0) null else f[i + 1] } }
/** Ce que donne un mécanisme, en plus du signe qui mène au suivant. */
internal enum class Prize { NONE, WOOL, FOUND }

internal class Suspect(val name: String, val who: Int, val wool: Wool) { val letter get() = name.substring(0, 1) }

/** Une affaire tirée au sort : la même graine redonne la même. */
internal class Plan(val seed: Long, val case: Case, val lang: String, val level: Int, val puzzles: List<Puzzle>, val suspects: List<Suspect>, val culprit: Int, val clue: Wool) {
    val joker get() = suspects[culprit]
    /** Qui va avec la lettre du mouchoir ET le brin de laine. */
    fun fits(): List<Int> { val h = puzzles.filterIsInstance<Puzzle.Hanky>().first(); return suspects.indices.filter { suspects[it].letter == h.letter && suspects[it].wool == clue } }
}

/** Les dix affaires : leur décor, lequel des mécanismes donne le brin de laine, et ces mécanismes dans l'ordre. */
internal enum class Case(val decor: Decor, private val wool: Int, vararg val trail: Kind) {
    BELL(Decor.GARDEN, 1, Kind.INK, Kind.DOORS, Kind.PADLOCK, Kind.HANKY),
    SNOWMAN(Decor.SNOW, 2, Kind.STEPS, Kind.TORN, Kind.DOORS, Kind.COUNT, Kind.HANKY),
    MOON(Decor.WELL, 1, Kind.COUNT, Kind.LIFT, Kind.CODE, Kind.HANKY),
    POSTMAN(Decor.STREET, 0, Kind.DOORS, Kind.INK, Kind.LIFT, Kind.HANKY),
    SOCKS(Decor.GARDEN, 1, Kind.STEPS, Kind.DOORS, Kind.COUNT, Kind.HANKY),
    GIGGLE(Decor.GARDEN, 1, Kind.TORN, Kind.MAP, Kind.PADLOCK, Kind.HANKY),
    FROGS(Decor.POND, 1, Kind.COUNT, Kind.STEPS, Kind.CODE, Kind.DOORS, Kind.HANKY),
    OAK(Decor.OAK, 2, Kind.LIFT, Kind.TORN, Kind.DOORS, Kind.COUNT, Kind.HANKY),
    MUSEUM(Decor.HALL, 1, Kind.PADLOCK, Kind.STEPS, Kind.CODE, Kind.HANKY),
    SHADOWS(Decor.LIBRARY, 1, Kind.INK, Kind.MAP, Kind.COUNT, Kind.CODE, Kind.HANKY);
    /** Le numéro de l'endroit des suspects, après l'ouverture et les mécanismes ; le suivant est la fête. */
    val lineup get() = trail.size
    fun prize(i: Int) = when (i) { wool -> Prize.WOOL; trail.size - 2 -> Prize.FOUND; else -> Prize.NONE }
}

internal object TrailMaker {
    const val SPOTS = 6; const val FRIENDS = 8

    fun make(seed: Long, case: Case, language: String, level: Int): Plan {
        val r = Random(seed * 31 + case.ordinal); val lang = Signs.lang(language); val lv = level.coerceIn(1, 4)
        // d'abord les suspects : trois lettres qui ne se confondent pas, dont une seule est celle du mouchoir
        val letters = apart(Signs.letters(lang, lv), 3, lang, lv, emptyList(), r); val whos = (0 until FRIENDS).shuffled(r).take(3)
        val culprit = r.nextInt(3); val wools = Wool.entries.shuffled(r); val clue = wools[0]; val pair = (0..2).filter { it != culprit }.random(r)
        // un autre porte la même écharpe : la laine seule ne suffit pas, ni ne ment ; le troisième, une autre
        val suspects = List(3) { k -> Suspect(Signs.name(lang, letters[k]), whos[k], if (k == culprit || k == pair) clue else wools[1]) }
        val puzzles = ArrayList<Puzzle>(); var key: String? = null
        for ((i, k) in case.trail.withIndex()) {
            val next = case.trail.getOrNull(i + 1)
            fun sign(): String = apart(Signs.letters(lang, lv), 1, lang, 1, letters, r)[0]
            puzzles += when (k) {
                Kind.INK, Kind.TORN -> { val s = if (next == Kind.DOORS || next == Kind.MAP) sign() else "${r.nextInt(1, Signs.digitTop(lv) + 1)}"; key = s; if (k == Kind.INK) Puzzle.Ink(s) else Puzzle.Torn(s, (0..2).shuffled(r), List(3) { r.nextInt(1, 4) }) }
                Kind.DOORS -> { val s = key?.takeIf { it[0].isLetter() } ?: sign(); key = null; val n = if (lv == 1) 3 else 4; val all = (apart(Signs.letters(lang, lv), n - 1, lang, lv, listOf(s), r) + s).shuffled(r); Puzzle.Doors(all, all.indexOf(s), if (lv >= 3) Signs.small(s) else s) }
                Kind.PADLOCK -> { val n = if (lv == 1) 2 else 3; val d = (0..Signs.digitTop(lv)).shuffled(r).take(n); Puzzle.Padlock(Shape.entries.shuffled(r).take(n), d, (0 until SPOTS).shuffled(r).take(n), Signs.digitTop(lv)) }
                Kind.STEPS -> { val n = when (lv) { 1 -> 5; 2 -> 10; else -> 10 }; val from = if (lv >= 3) r.nextInt(1, 11) else 1; val o = List(n) { from + it }; Puzzle.Steps(if (lv >= 3 && r.nextBoolean()) o.reversed() else o) }
                Kind.COUNT -> { val n = r.nextInt(3, Signs.countTop(lv) + 1); key = "$n"; val o = (1..Signs.countTop(lv)).filter { it != n }.sortedBy { kotlin.math.abs(it - n) * 10 + r.nextInt(10) }.take(2); Puzzle.Count(n, (o + n).shuffled(r)) }
                Kind.LIFT -> { val f = Signs.digitTop(lv).coerceAtMost(9); val got = key?.toIntOrNull()?.takeIf { i > 0 && case.trail[i - 1] != Kind.COUNT && it in 1..f }; key = null; Puzzle.Lift(f, got ?: r.nextInt(2, f + 1), got != null) }
                Kind.MAP -> { val s = key?.takeIf { it[0].isLetter() } ?: sign(); key = null; val c = (apart(Signs.letters(lang, lv), 2, lang, lv, listOf(s), r) + s).sorted(); val rows = if (lv == 1) 3 else 4; Puzzle.Map(c, rows, c.indexOf(s), r.nextInt(1, rows + 1)) }
                Kind.CODE -> { val all = Word.entries.filter { it.of(lang) != null && (it != Word.MOON || case == Case.MOON) }; val what = if (case == Case.MOON) Word.MOON else all.random(r); val w = what.of(lang)!!; val t = w.map { "$it" }; var m = t.shuffled(r); while (m == t) m = t.shuffled(r); Puzzle.Code(what, w, m) }
                Kind.HANKY -> Puzzle.Hanky(letters[culprit])
            }
        }
        return Plan(seed, case, lang, lv, puzzles, suspects, culprit, clue)
    }
    /** [n] lettres qui ne se confondent ni entre elles, ni avec [with]. */
    private fun apart(from: List<String>, n: Int, lang: String, level: Int, with: List<String>, r: Random): List<String> {
        repeat(400) { val got = ArrayList<String>(); for (l in from.shuffled(r)) { if (got.size == n) break; if ((got + with).none { Signs.clash(lang, l, it, level) }) got += l }; if (got.size == n) return got }
        // jamais atteint par les réserves actuelles (TrailTest) ; plutôt des lettres différentes que rien
        return from.filter { it !in with }.shuffled(r).take(n)
    }
}

/** Le palier suit les réussites, sans rien dire : deux affaires presque sans aide font monter, une affaire très aidée fait redescendre. */
internal class Ladder(val level: Int = 1, val good: Int = 0) {
    /** [named] : combien de fois la voix a dû nommer le signe à trouver. */
    fun after(named: Int): Ladder = when { named <= 1 -> if (good >= 1 && level < 4) Ladder(level + 1, 0) else Ladder(level, (good + 1).coerceAtMost(1)); named >= 3 -> Ladder((level - 1).coerceAtLeast(1), 0); else -> Ladder(level, 0) }
}
/** Ce que l'aide fait après chaque erreur sur le même signe. */
internal enum class Help { PEEP, GLOW, NAME; companion object { fun of(misses: Int) = when { misses <= 1 -> PEEP; misses == 2 -> GLOW; else -> NAME } } }
