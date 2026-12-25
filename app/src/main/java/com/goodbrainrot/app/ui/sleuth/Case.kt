package com.goodbrainrot.app.ui.sleuth

import com.goodbrainrot.app.ui.forest.Actor
import com.goodbrainrot.app.ui.forest.Buddy
import com.goodbrainrot.app.ui.forest.Dress
import com.goodbrainrot.app.ui.forest.Foam
import com.goodbrainrot.app.ui.forest.Hat
import com.goodbrainrot.app.ui.forest.Kind
import kotlin.random.Random

// ===========================================================================
// Une enquête, sans image ni son : les suspects, ce qu'ils portent, les phrases qui disent vrai, et l'ordre des indices.
// Tout est tiré d'une graine : la même affaire rejouée a un autre farceur.
// ===========================================================================

internal enum class Tint(val scarf: Long, val hat: Long) { RED(0xB5302A, 0xB23A28), BLUE(0x2C5FA6, 0x3568B4), GREEN(0x4B8A38, 0x4F8C3C), YELLOW(0xE2A824, 0xE0A62A) }

/** Ce qu'on a sur la tête. Une couronne ou une fleur ne sont pas des chapeaux, mais on pourrait en discuter : voir [Clue]. */
internal enum class Head(val tint: Tint?) { NONE(null), RED(Tint.RED), BLUE(Tint.BLUE), GREEN(Tint.GREEN), YELLOW(Tint.YELLOW), CROWN(null), FLOWER(null), GLASSES(null) }
internal enum class Neck(val tint: Tint?) { NONE(null), RED(Tint.RED), BLUE(Tint.BLUE), GREEN(Tint.GREEN), YELLOW(Tint.YELLOW) }
internal enum class Hand(val foam: Foam) { NONE(Foam.HAND), MUSHROOM(Foam.MALLET), LEAF(Foam.HAND), STICK(Foam.FISH) }
internal enum class Part { HEAD, NECK, HAND }

/** Les habitants : leur espèce, et le pelage qui leur va. */
internal enum class Folk(val kind: Kind, val coat: Int) { RABBIT(Kind.FLOP, 3), OWL(Kind.CYCLO, 0), HEDGEHOG(Kind.SPROUT, 1), BEAVER(Kind.PLATES, 7), LAMB(Kind.CLOUD, 6), BEAR(Kind.TUFT, 7), SQUIRREL(Kind.CREST, 0), CAT(Kind.PRANCE, 1), OTTER(Kind.DROP, 4), FOX(Kind.ASTRO, 1) }

internal data class Suspect(val folk: Folk, val head: Head, val neck: Neck, val hand: Hand, /** Chapeau de champignon (vrai) ou de campanule. */ val round: Boolean = true) {
    /** L'animal qui porte exactement cela : ce que disent les phrases se vérifie ici. */
    val hat: Hat get() = when (head) { Head.NONE -> Hat.NONE; Head.CROWN -> Hat.CROWN; Head.FLOWER -> Hat.FLOWER; Head.GLASSES -> Hat.GLASSES; else -> if (round) Hat.COOK else Hat.WIZARD }
    val dress: Dress get() = Dress(scarf = neck.tint?.scarf, hat = if (head == Head.GLASSES) 0x35C4BC else head.tint?.hat, scarfless = neck == Neck.NONE)
    fun actor(fine: Float = 1f) = Actor(Buddy(folk.kind, folk.coat, hat, hand.foam), dress, 1, fine).also { it.holds = hand != Hand.NONE }
}

/** Un indice sur le farceur. [fits] répond null quand on pourrait en discuter : un tel indice n'est jamais donné. */
internal sealed class Clue(val part: Part) {
    abstract fun fits(s: Suspect): Boolean?
    data class HasHead(val h: Head) : Clue(Part.HEAD) { override fun fits(s: Suspect) = s.head == h }
    data class HasNeck(val n: Neck) : Clue(Part.NECK) { override fun fits(s: Suspect) = s.neck == n }
    data class HasHand(val h: Hand) : Clue(Part.HAND) { override fun fits(s: Suspect) = s.hand == h }
    /** « un chapeau », sans dire lequel : une couronne prêterait à discussion. */
    data object AnyHat : Clue(Part.HEAD) { override fun fits(s: Suspect) = hat(s) }
    data object NoHat : Clue(Part.HEAD) { override fun fits(s: Suspect) = hat(s)?.not() }
    data object AnyScarf : Clue(Part.NECK) { override fun fits(s: Suspect) = s.neck != Neck.NONE }
    data object NoScarf : Clue(Part.NECK) { override fun fits(s: Suspect) = s.neck == Neck.NONE }
    data object NoGlasses : Clue(Part.HEAD) { override fun fits(s: Suspect) = s.head != Head.GLASSES }
    /** Deux détails dans la même phrase. */
    data class Two(val a: Clue, val b: Clue) : Clue(a.part) { override fun fits(s: Suspect): Boolean? { val x = a.fits(s); val y = b.fits(s); return if (x == false || y == false) (if (x == null || y == null) null else false) else if (x == null || y == null) null else true } }
    companion object { private fun hat(s: Suspect): Boolean? = if (s.head == Head.CROWN || s.head == Head.FLOWER) null else s.head.tint != null }
}

/** Les cachettes de la cuisine. [big] : un gâteau y tient. */
internal enum class Spot(val big: Boolean) { TABLE(true), RUG(false), BASKET(true), OVEN(true), POT(false), CUPBOARD(true), DRAWER(false), CURTAIN(true) }
/** Ce qui sort d'une mauvaise cachette. */
internal enum class Joke { FROG, SOCK, SNAIL, FLOUR, SPOON }

/** Les étapes, dans l'ordre : fouiller une cachette, ou écouter un témoin ; chacune donne un indice. */
internal enum class Step { SEARCH, WITNESS }

/** Difficulté de lecture : des mots (1), une phrase (2), la négation et deux détails (3). */
internal class Case(val level: Int, val suspects: List<Suspect>, val culprit: Int, val clues: List<Clue>, val steps: List<Step>, /** Où chercher, à chaque étape de fouille ; [away] : là où ce n'est pas (niveau 3). */ val spots: List<Spot?>, val away: List<Spot?>, val witness: Folk, val sleeper: Folk, private val cakes: List<Spot>, val jokes: List<Joke>) {
    /** Ceux qui tiennent encore après les [n] premiers indices. */
    fun left(n: Int): List<Int> = suspects.indices.filter { i -> (0 until n).all { clues[it].fits(suspects[i]) == true } }
    /** Le premier des [n] indices qui écarte ce suspect ; -1 s'il les vérifie tous. */
    fun against(i: Int, n: Int): Int = (0 until n).firstOrNull { clues[it].fits(suspects[i]) != true } ?: -1
    /** Où était le gâteau : une grande cachette que l'enfant n'a pas ouverte. null : il les a toutes ouvertes, le gâteau était dehors. */
    fun cake(opened: Set<Spot>): Spot? = cakes.firstOrNull { it !in opened }

    companion object {
        fun of(level: Int, seed: Long): Case {
            val r = Random(seed * 7919L + level); val folks = Folk.entries.shuffled(r); val n = intArrayOf(4, 5, 6)[level - 1]
            while (true) {
                val bad = r.nextInt(n); val bare = if (level == 3) r.nextInt(5) else 9      // 0 à 2 : le farceur n'a pas de chapeau ; 3 : pas d'écharpe
                val m = if (bare == 4) 4 else 3; val steps = when { level == 1 -> listOf(Step.SEARCH, Step.SEARCH, Step.WITNESS); m == 3 -> listOf(Step.SEARCH, Step.WITNESS, Step.SEARCH); else -> listOf(Step.SEARCH, Step.WITNESS, Step.SEARCH, Step.WITNESS) }
                val who = List(n) { i -> var s = dress(folks[i], level, r); if (bare < 3) { if (s.head == Head.CROWN || s.head == Head.FLOWER) s = s.copy(head = Head.GLASSES); if (i == bad) s = s.copy(head = Head.NONE) } else if (bare == 3 && i == bad) s = s.copy(neck = Neck.NONE); s }; if (who.map { Triple(it.head, it.neck, it.hand) }.distinct().size < n) continue
                val found = clues(who, bad, m, level, r) ?: continue
                val spots = Spot.entries.filter { level > 1 || (it != Spot.CURTAIN && it != Spot.DRAWER) }.shuffled(r); var k = 0
                // une grande cachette au moins reste au farceur
                val search = steps.map { if (it == Step.SEARCH) spots[k++] else null }; val decoy = steps.map { if (it == Step.SEARCH && level == 3) spots[k++] else null }
                val cakes = Spot.entries.filter { it.big && it !in search && it !in decoy && (level > 1 || it != Spot.CURTAIN) }.shuffled(r); if (cakes.isEmpty()) continue
                return Case(level, who, bad, found, steps, search, decoy, folks[n], folks[n + 1], cakes, Joke.entries.shuffled(r))
            }
        }
        private fun dress(f: Folk, level: Int, r: Random): Suspect {
            val h = when (r.nextInt(10)) { in 0..5 -> listOf(Head.RED, Head.BLUE, Head.GREEN, Head.YELLOW).random(r); 6 -> Head.CROWN; 7 -> Head.GLASSES; 8 -> if (level == 1) Head.NONE else Head.FLOWER; else -> Head.NONE }
            return Suspect(f, h, if (r.nextInt(5) == 0) Neck.NONE else Neck.entries.drop(1).random(r), if (r.nextInt(4) == 0) Hand.NONE else Hand.entries.drop(1).random(r), r.nextBoolean())
        }
        /** Tous les indices vrais du farceur que ce niveau sait dire, sans discussion possible pour personne. */
        private fun pool(who: List<Suspect>, c: Suspect, level: Int): List<Clue> {
            val out = ArrayList<Clue>()
            if (c.head != Head.NONE) out.add(Clue.HasHead(c.head)); if (c.neck != Neck.NONE) out.add(Clue.HasNeck(c.neck)); if (c.hand != Hand.NONE) out.add(Clue.HasHand(c.hand))
            if (level == 3) { out.addAll(listOf(Clue.NoHat, Clue.NoScarf, Clue.NoGlasses))
                for (x in listOf(Clue.AnyScarf, Clue.HasNeck(c.neck).takeIf { c.neck != Neck.NONE })) if (x != null) out.add(Clue.Two(x, Clue.NoHat)); for (x in listOf(Clue.AnyHat, Clue.HasHead(c.head).takeIf { c.head.tint != null })) if (x != null) out.add(Clue.Two(x, Clue.NoScarf)) }
            return out.filter { q -> q.fits(c) == true && who.all { q.fits(it) != null } }
        }
        /** Le second indice redirait le premier. */
        private fun echo(a: Clue, b: Clue): Boolean { fun flat(c: Clue): List<Clue> = if (c is Clue.Two) flat(c.a) + flat(c.b) else listOf(c)
            return flat(a).any { x -> flat(b).any { y -> x == y || (x is Clue.NoHat && y is Clue.NoGlasses) || (y is Clue.NoHat && x is Clue.NoGlasses) } } }
        /** [m] indices : chacun écarte quelqu'un, le dernier ne laisse que le farceur ; jamais deux fois la même chose. */
        private fun clues(who: List<Suspect>, bad: Int, m: Int, level: Int, r: Random): List<Clue>? {
            repeat(12) { val p = pool(who, who[bad], level).shuffled(r).let { q -> if (it % 2 == 0) q.sortedBy { c -> if (c is Clue.Two) 0 else 1 } else q }; val out = ArrayList<Clue>(); var left = who.indices.toList(); val rest = p.toMutableList()
                for (k in 0 until m) { val last = k == m - 1
                    val c = rest.firstOrNull { q -> val l = left.filter { q.fits(who[it]) == true }; l.size < left.size && (if (last) l.size == 1 else l.size >= m - k) && out.none { (it.part == q.part && level < 3) || echo(it, q) } && (level < 3 || out.count { it is Clue.Two } == 0 || q !is Clue.Two) } ?: return@repeat
                    rest.remove(c); out.add(c); left = left.filter { c.fits(who[it]) == true } }
                if (level < 3 || out.any { it is Clue.NoHat || it is Clue.NoScarf || it is Clue.Two } || (out.any { it is Clue.NoGlasses } && r.nextInt(12) == 0)) return out }
            return null
        }
    }
}

/** Les phrases d'une langue. Chaque texte se lit, se touche et s'écoute ; aucun ne se tait sur une image. */
internal interface Speech {
    val words: Lexicon
    val mystery: String; val pardonMe: String; val question: String; val nothing: String; val you: String; val seek: String
    fun hint(level: Int, at: Spot, away: Spot?): String
    fun clue(level: Int, c: Clue): String
    /** Les mots de la phrase qui décident pour ce suspect : ils s'allument quand il se relève. */
    fun keys(c: Clue): List<String>
    fun place(at: Spot?): String
    fun joke(j: Joke): String
    fun letter(level: Int, at: Spot?): List<String>
    fun folk(f: Folk): String
    /** Qui a vu quelque chose : il faut lire son nom pour le trouver. */
    fun who(level: Int, f: Folk): String
    /** Le mot de cette phrase qui dit où, ou qui. */
    fun last(t: String): List<String> = listOf(t.trimEnd('.', '!', '?', ' ').substringAfterLast(' ').substringAfterLast('\''))
    /** Tout ce qui peut s'écrire à un niveau (pour les voix et les tests). */
    fun everything(): Set<String> {
        val out = LinkedHashSet<String>(); out.addAll(listOf(mystery, pardonMe, question, nothing, you, seek)); Spot.entries.forEach { out.add(place(it)) }; out.add(place(null)); Joke.entries.forEach { out.add(joke(it)) }; Folk.entries.forEach { out.add(folk(it)); for (l in 1..3) out.add(who(l, it)) }
        val some = Head.entries.drop(1).map { Clue.HasHead(it) } + Neck.entries.drop(1).map { Clue.HasNeck(it) } + Hand.entries.drop(1).map { Clue.HasHand(it) }
        for (l in 1..3) { for (a in Spot.entries) { out.add(hint(l, a, null)); if (l == 3) for (b in Spot.entries) if (a != b) out.add(hint(l, a, b)); out.addAll(letter(l, a)) }; out.addAll(letter(l, null)); some.forEach { out.add(clue(l, it)) } }
        val no = listOf(Clue.AnyHat, Clue.NoHat, Clue.AnyScarf, Clue.NoScarf, Clue.NoGlasses); no.forEach { out.add(clue(3, it)) }
        for (x in listOf(Clue.AnyScarf) + Neck.entries.drop(1).map { Clue.HasNeck(it) }) out.add(clue(3, Clue.Two(x, Clue.NoHat))); for (x in listOf(Clue.AnyHat) + Head.entries.filter { it.tint != null }.map { Clue.HasHead(it) }) out.add(clue(3, Clue.Two(x, Clue.NoScarf)))
        return out
    }
}

internal object French : Speech {
    override val words = FrenchWords.LEXICON
    override val mystery = "Le gâteau a disparu !"; override val pardonMe = "Pardon !"; override val question = "Où était le gâteau ?"; override val nothing = "Je dormais."; override val you = "C'est toi !"; override val seek = "Cherche-moi !"
    override fun place(at: Spot?) = when (at) { Spot.TABLE -> "sous la table"; Spot.RUG -> "sous le tapis"; Spot.BASKET -> "dans le panier"; Spot.OVEN -> "dans le four"; Spot.POT -> "dans le pot"; Spot.CUPBOARD -> "dans le placard"; Spot.DRAWER -> "dans le tiroir"; Spot.CURTAIN -> "derrière le rideau"; null -> "dehors" }
    override fun hint(level: Int, at: Spot, away: Spot?) = when (level) { 1 -> place(at); 2 -> "Regarde ${place(at)}."; else -> (if (away != null) "Ce n'est pas ${place(away)}. " else "") + "Regarde ${place(at)}." }
    private fun tint(t: Tint, f: Boolean) = when (t) { Tint.RED -> "rouge"; Tint.BLUE -> if (f) "bleue" else "bleu"; Tint.GREEN -> if (f) "verte" else "vert"; Tint.YELLOW -> "jaune" }
    private fun thing(c: Clue): String = when (c) {
        is Clue.HasHead -> when (c.h) { Head.CROWN -> "une couronne"; Head.FLOWER -> "une fleur"; Head.GLASSES -> "des lunettes"; else -> "un chapeau " + tint(c.h.tint!!, false) }
        is Clue.HasNeck -> "une écharpe " + tint(c.n.tint!!, true)
        is Clue.HasHand -> when (c.h) { Hand.MUSHROOM -> "un champignon"; Hand.LEAF -> "une feuille"; else -> "un bâton" }
        Clue.AnyHat -> "un chapeau"; Clue.AnyScarf -> "une écharpe"; Clue.NoHat -> "pas de chapeau"; Clue.NoScarf -> "pas d'écharpe"; Clue.NoGlasses -> "pas de lunettes"
        is Clue.Two -> thing(c.a) + " et " + thing(c.b) }
    override fun clue(level: Int, c: Clue): String = if (level == 1) thing(c) else when (c) {
        Clue.NoHat, Clue.NoScarf, Clue.NoGlasses -> "Il n'a ${thing(c)}."
        is Clue.HasHand -> "Il tient ${thing(c)}."
        is Clue.HasNeck -> "Il porte ${thing(c)}."
        else -> "Il a ${thing(c)}." }
    override fun keys(c: Clue): List<String> = when (c) { is Clue.Two -> keys(c.a) + keys(c.b); Clue.NoHat, Clue.NoScarf, Clue.NoGlasses -> listOf("pas", thing(c).substringAfterLast(' ')); else -> thing(c).split(" ").drop(1) }
    override fun who(level: Int, f: Folk) = if (level == 1) folk(f) else "Où est ${folk(f)} ?"
    override fun joke(j: Joke) = when (j) { Joke.FROG -> "Une grenouille !"; Joke.SOCK -> "Une chaussette !"; Joke.SNAIL -> "Un escargot !"; Joke.FLOUR -> "De la farine !"; Joke.SPOON -> "Une cuillère !" }
    override fun letter(level: Int, at: Spot?): List<String> = if (level == 1) listOf("Pardon !", if (at == null) "Le gâteau est dehors." else "Le gâteau est ${place(at)}.", "Je voulais des bougies.") else listOf("Pardon !", "J'ai caché le gâteau ${place(at)}.", "Je voulais ajouter les bougies.")
    override fun folk(f: Folk) = when (f) { Folk.RABBIT -> "le lapin"; Folk.OWL -> "la chouette"; Folk.HEDGEHOG -> "le hérisson"; Folk.BEAVER -> "le castor"; Folk.LAMB -> "le mouton"; Folk.BEAR -> "l'ours"; Folk.SQUIRREL -> "l'écureuil"; Folk.CAT -> "le chat"; Folk.OTTER -> "la loutre"; Folk.FOX -> "le renard" }
}
