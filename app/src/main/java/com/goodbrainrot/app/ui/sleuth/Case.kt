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
    /** « une écharpe, mais pas la bleue ». */
    data class But(val on: Part, val t: Tint) : Clue(on) { override fun fits(s: Suspect): Boolean? = if (on == Part.HEAD) hat(s)?.let { it && s.head.tint != t } else s.neck != Neck.NONE && s.neck.tint != t }
    data object AnyScarf : Clue(Part.NECK) { override fun fits(s: Suspect) = s.neck != Neck.NONE }
    data object NoScarf : Clue(Part.NECK) { override fun fits(s: Suspect) = s.neck == Neck.NONE }
    data object NoGlasses : Clue(Part.HEAD) { override fun fits(s: Suspect) = s.head != Head.GLASSES }
    /** Deux détails dans la même phrase. */
    data class Two(val a: Clue, val b: Clue) : Clue(a.part) { override fun fits(s: Suspect): Boolean? { val x = a.fits(s); val y = b.fits(s); return if (x == false || y == false) (if (x == null || y == null) null else false) else if (x == null || y == null) null else true } }
    companion object { private fun hat(s: Suspect): Boolean? = if (s.head == Head.CROWN || s.head == Head.FLOWER) null else s.head.tint != null }
}

/** Toutes les cachettes, d'un lieu à l'autre. [hard] : un mot long, pas pour le premier échelon. */
internal enum class Spot(val hard: Boolean = false) {
    TABLE, RUG, BASKET, OVEN, POT, CUPBOARD, DRAWER(true), CURTAIN(true),
    CLOTH, CRATE, BARREL, BENCH, SACK, TREE(true),
    SLED, PAIL, FIR(true), DOOR(true), BOX, BONNET, NEST,
    TRUNK, CUSHION, BOOK, WINDOW,
    STONE, WELL, HOLE,
    BOAT, JETTY, NET, LILY, REEDS(true) }
/** Ce qui sort d'une mauvaise cachette. */
internal enum class Joke { FROG, SOCK, SNAIL, FLOUR, SPOON, MOUSE, BUTTERFLY, FISH, DUCK, SNOW }

/** Les lieux : ce qui s'y ouvre, les cachettes assez grandes pour la chose cherchée ([big]), et les surprises qu'on y trouve. */
internal enum class Site(val spots: List<Spot>, val big: Set<Spot>, val jokes: List<Joke>) {
    KITCHEN(listOf(Spot.TABLE, Spot.RUG, Spot.BASKET, Spot.OVEN, Spot.POT, Spot.CUPBOARD, Spot.DRAWER, Spot.CURTAIN), setOf(Spot.TABLE, Spot.BASKET, Spot.OVEN, Spot.CUPBOARD, Spot.CURTAIN), listOf(Joke.FROG, Joke.SOCK, Joke.SNAIL, Joke.FLOUR, Joke.SPOON)),
    MARKET(listOf(Spot.CLOTH, Spot.CRATE, Spot.BARREL, Spot.BENCH, Spot.SACK, Spot.BASKET, Spot.TREE), setOf(Spot.CLOTH, Spot.CRATE, Spot.BARREL, Spot.BENCH, Spot.BASKET, Spot.TREE), listOf(Joke.FROG, Joke.SNAIL, Joke.SOCK, Joke.MOUSE, Joke.BUTTERFLY)),
    SNOW(listOf(Spot.SLED, Spot.PAIL, Spot.BOX, Spot.BONNET, Spot.FIR, Spot.DOOR), setOf(Spot.SLED, Spot.PAIL, Spot.BOX, Spot.FIR, Spot.DOOR), listOf(Joke.SNOW, Joke.SOCK, Joke.MOUSE, Joke.SPOON, Joke.DUCK)),
    ATTIC(listOf(Spot.TRUNK, Spot.CUSHION, Spot.RUG, Spot.BOOK, Spot.BASKET, Spot.DRAWER, Spot.CURTAIN), setOf(Spot.TRUNK, Spot.BASKET, Spot.CURTAIN), listOf(Joke.MOUSE, Joke.SOCK, Joke.BUTTERFLY, Joke.SPOON, Joke.SNAIL)),
    GARDEN(listOf(Spot.STONE, Spot.WELL, Spot.BENCH, Spot.POT, Spot.HOLE, Spot.TREE), setOf(Spot.WELL, Spot.BENCH, Spot.POT, Spot.TREE), listOf(Joke.FROG, Joke.SNAIL, Joke.MOUSE, Joke.BUTTERFLY, Joke.SOCK)),
    POND(listOf(Spot.BOAT, Spot.JETTY, Spot.NET, Spot.PAIL, Spot.LILY, Spot.BASKET, Spot.REEDS), setOf(Spot.BOAT, Spot.JETTY, Spot.PAIL, Spot.BASKET, Spot.REEDS), listOf(Joke.FROG, Joke.FISH, Joke.DUCK, Joke.SNAIL, Joke.SPOON)) }

/** Les douze enquêtes, en trois chapitres de quatre. [home] : la chose cherchée est toujours là ; sinon sa cachette est tirée au sort. */
internal enum class Affair(val site: Site, val home: Spot? = null) {
    CAKE(Site.KITCHEN), CARROTS(Site.MARKET), SCARF(Site.SNOW, Spot.NEST), TEDDY(Site.ATTIC, Spot.WINDOW),
    BELL(Site.GARDEN), LANTERNS(Site.GARDEN), SNOWMAN(Site.SNOW), GHOST(Site.POND),
    LETTER(Site.MARKET), LIBRARY(Site.ATTIC), SOCKS(Site.POND), PARTY(Site.GARDEN);
    val chapter get() = ordinal / 4
}

/** Les étapes, dans l'ordre : fouiller une cachette, ou écouter un témoin ; chacune donne un indice. */
internal enum class Step { SEARCH, WITNESS }

/** Difficulté de lecture : des mots (1), une phrase (2), la négation et deux détails (3), « mais pas » (4). */
internal class Case(val affair: Affair, val level: Int, val suspects: List<Suspect>, val culprit: Int, val clues: List<Clue>, val steps: List<Step>, /** Où chercher, à chaque étape de fouille ; [away] : là où ce n'est pas (niveau 3). */ val spots: List<Spot?>, val away: List<Spot?>, val witness: Folk, val sleeper: Folk, private val cakes: List<Spot>, val jokes: List<Joke>) {
    /** Ceux qui tiennent encore après les [n] premiers indices. */
    fun left(n: Int): List<Int> = suspects.indices.filter { i -> (0 until n).all { clues[it].fits(suspects[i]) == true } }
    /** Le premier des [n] indices qui écarte ce suspect ; -1 s'il les vérifie tous. */
    fun against(i: Int, n: Int): Int = (0 until n).firstOrNull { clues[it].fits(suspects[i]) != true } ?: -1
    /** Où est la chose cherchée : une grande cachette que l'enfant n'a pas ouverte. null : il les a toutes ouvertes, le farceur l'a sur lui. */
    fun goal(opened: Set<Spot>): Spot? = affair.home ?: cakes.firstOrNull { it !in opened }

    companion object {
        const val LEVELS = 4
        fun of(level: Int, seed: Long, affair: Affair = Affair.CAKE): Case {
            val r = Random(seed * 7919L + level + affair.ordinal * 104729L); val folks = Folk.entries.shuffled(r); val n = intArrayOf(4, 5, 6, 6)[level - 1]; val site = affair.site
            while (true) {
                val bad = r.nextInt(n); val bare = if (level >= 3) r.nextInt(5) else 9      // 0 à 2 : le farceur n'a pas de chapeau ; 3 : pas d'écharpe
                val m = if (bare == 4 || level == 4) 4 else 3; val steps = when { level == 1 -> listOf(Step.SEARCH, Step.SEARCH, Step.WITNESS); m == 3 -> listOf(Step.SEARCH, Step.WITNESS, Step.SEARCH); else -> listOf(Step.SEARCH, Step.WITNESS, Step.SEARCH, Step.WITNESS) }
                val who = List(n) { i -> var s = dress(folks[i], level, r); if (bare < 3) { if (s.head == Head.CROWN || s.head == Head.FLOWER) s = s.copy(head = Head.GLASSES); if (i == bad) s = s.copy(head = Head.NONE) } else if (bare == 3 && i == bad) s = s.copy(neck = Neck.NONE); s }; if (who.map { Triple(it.head, it.neck, it.hand) }.distinct().size < n) continue
                val found = clues(who, bad, m, level, r) ?: continue
                val spots = site.spots.filter { level > 1 || !it.hard }.shuffled(r); var k = 0
                // une grande cachette au moins reste au farceur
                val search = steps.map { if (it == Step.SEARCH) spots[k++] else null }; val decoy = steps.map { if (it == Step.SEARCH && level >= 3) spots[k++] else null }
                val cakes = site.spots.filter { it in site.big && it !in search && it !in decoy && (level > 1 || !it.hard) }.shuffled(r); if (cakes.isEmpty()) continue
                return Case(affair, level, who, bad, found, steps, search, decoy, folks[n], folks[n + 1], cakes, site.jokes.shuffled(r))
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
            if (level >= 3) { out.addAll(listOf(Clue.NoHat, Clue.NoScarf, Clue.NoGlasses)); if (level == 4) for (t in Tint.entries) { if (who.any { it.neck.tint == t }) out.add(Clue.But(Part.NECK, t)); if (who.any { it.head.tint == t }) out.add(Clue.But(Part.HEAD, t)) }
                for (x in listOf(Clue.AnyScarf, Clue.HasNeck(c.neck).takeIf { c.neck != Neck.NONE })) if (x != null) out.add(Clue.Two(x, Clue.NoHat)); for (x in listOf(Clue.AnyHat, Clue.HasHead(c.head).takeIf { c.head.tint != null })) if (x != null) out.add(Clue.Two(x, Clue.NoScarf)) }
            return out.filter { q -> q.fits(c) == true && who.all { q.fits(it) != null } }
        }
        /** « Il a une écharpe » après « une écharpe, mais pas la bleue » n'apprend rien, ni l'inverse après la couleur. */
        private fun same(x: Clue, y: Clue) = x is Clue.But && (if (x.on == Part.NECK) y is Clue.AnyScarf || y is Clue.HasNeck else y is Clue.AnyHat || y is Clue.HasHead || y is Clue.NoGlasses)
        /** Le second indice redirait le premier. */
        private fun echo(a: Clue, b: Clue): Boolean { fun flat(c: Clue): List<Clue> = if (c is Clue.Two) flat(c.a) + flat(c.b) else listOf(c)
            return flat(a).any { x -> flat(b).any { y -> x == y || same(x, y) || same(y, x) || (x is Clue.NoHat && y is Clue.NoGlasses) || (y is Clue.NoHat && x is Clue.NoGlasses) } } }
        /** [m] indices : chacun écarte quelqu'un, le dernier ne laisse que le farceur ; jamais deux fois la même chose. */
        private fun clues(who: List<Suspect>, bad: Int, m: Int, level: Int, r: Random): List<Clue>? {
            repeat(12) { val p = pool(who, who[bad], level).shuffled(r).let { q -> if (it % 2 == 0) q.sortedBy { c -> if (c is Clue.Two) 0 else 1 } else q }; val out = ArrayList<Clue>(); var left = who.indices.toList(); val rest = p.toMutableList()
                for (k in 0 until m) { val last = k == m - 1
                    val c = rest.firstOrNull { q -> val l = left.filter { q.fits(who[it]) == true }; l.size < left.size && (if (last) l.size == 1 else l.size >= m - k) && out.none { (it.part == q.part && level < 3) || echo(it, q) } && (level < 3 || out.count { it is Clue.Two } == 0 || q !is Clue.Two) } ?: return@repeat
                    rest.remove(c); out.add(c); left = left.filter { c.fits(who[it]) == true } }
                if (level == 4) { if (out.any { it is Clue.But }) return out else return@repeat }
                if (level < 3 || out.any { it is Clue.NoHat || it is Clue.NoScarf || it is Clue.Two } || (out.any { it is Clue.NoGlasses } && r.nextInt(12) == 0)) return out }
            return null
        }
    }
}

