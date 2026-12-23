package com.goodbrainrot.app.ui.little

import com.goodbrainrot.app.R
import com.goodbrainrot.app.data.AgeBand
import com.goodbrainrot.app.ui.Routes
import com.goodbrainrot.app.ui.ShapeKind
import kotlin.random.Random

// ===========================================================================
// « Petites mains » : quatre petits jeux pour les 3-4 ans, où l'on attrape les choses avec le doigt.
// Ici, seulement ce qu'on propose à chaque manche selon l'âge : du calcul pur, vérifié par LittleModelTest.
// Rien n'est jamais perdu : une chose mal posée revient à sa place, et l'on recommence tant qu'on veut.
// ===========================================================================

internal enum class LittleKind(val key: String, val route: String, val titleRes: Int, val rounds: Int) {
    PAIRS("pairs", Routes.LITTLE_PAIRS, R.string.activity_little_pairs, 4),
    BASKETS("baskets", Routes.LITTLE_BASKETS, R.string.activity_little_baskets, 4),
    SIZES("sizes", Routes.LITTLE_SIZES, R.string.activity_little_sizes, 4),
    PUZZLE("puzzle", Routes.LITTLE_PUZZLE, R.string.activity_little_puzzle, 3)
}

/** 0 pour les 3-4 ans, 1 pour les 5-6 ans (et un âge non précisé), 2 à partir de 7 ans. */
internal fun littleStep(band: AgeBand): Int = when (band) { AgeBand.AGE_3_4 -> 0; AgeBand.AGE_7_PLUS -> 2; else -> 1 }

// ---------------------------------------------------------------------------
// Les paires : des chaussettes et des moufles à raccrocher à côté de leur jumelle
// ---------------------------------------------------------------------------

internal enum class SockKind { SOCK, MITTEN }
internal enum class SockPattern { PLAIN, STRIPES, DOTS, ZIGZAG, HEARTS, STARS, CHECKS }
internal data class SockLook(val kind: SockKind, val color: Int, val pattern: SockPattern)

/** Couleurs de laine disponibles (voir WOOL dans LittleArt). */
internal const val WOOLS = 6

private val PAIR_COUNT = listOf(listOf(2, 2, 3, 3), listOf(3, 4, 4, 5), listOf(4, 5, 6, 6))

/** Les paires d'une manche, toutes différentes. D'abord on les reconnaît à la couleur ; ensuite il faut regarder le motif. */
internal fun pairsRound(band: AgeBand, round: Int, rnd: Random): List<SockLook> {
    val step = littleStep(band)
    val n = PAIR_COUNT[step][round.coerceIn(0, 3)]
    val colors = (0 until WOOLS).shuffled(rnd)
    val patterns = SockPattern.entries.shuffled(rnd)
    // combien de couleurs pour ces paires : une par paire chez les petits, de moins en moins ensuite
    val shades = when { step == 0 || round == 0 -> n; step == 1 -> (n + 1) / 2; round < 3 -> 2; else -> 1 }
    val kinds = SockKind.entries.shuffled(rnd)
    return List(n) { i -> SockLook(kinds[if (step == 0) round % 2 else i % 2], colors[i % shades], patterns[i % patterns.size]) }
}

// ---------------------------------------------------------------------------
// Les paniers : trier par couleur, par famille ou par forme
// ---------------------------------------------------------------------------

internal enum class SortBy { COLOR, FAMILY, SHAPE }
internal enum class ToyShape { BALL, CUBE, STAR, HEART, BUTTON, KITE }
/** [basket] : le numéro du bon panier ; [art] : forme du jouet, ou nom de son dessin ; [color] : couleur (tri par forme). */
internal class SortToy(val basket: Int, val art: String, val color: Int = 0)
internal class SortRound(val by: SortBy, val baskets: List<String>, val toys: List<SortToy>)

/** Couleurs bien distinctes, y compris pour qui voit mal le rouge et le vert (les deux ne sont jamais ensemble). */
internal val SORT_COLORS = listOf("red", "blue", "yellow", "green")
internal val SORT_SHAPES = listOf(ShapeKind.CIRCLE, ShapeKind.SQUARE, ShapeKind.TRIANGLE, ShapeKind.STAR, ShapeKind.HEART)
/** Familles : l'image de l'étiquette du panier, puis ses membres (des dessins sans visage pour les objets). */
internal class Family(val key: String, val sign: String, val members: List<String>)
internal val FAMILIES = listOf(
    Family("animals", "ic_lion", listOf("ic_cat", "ic_dog", "ic_cow", "ic_pig", "ic_frog", "ic_elephant", "ic_rabbit", "ic_duck", "ic_owl", "ic_sheep")),
    Family("vehicles", "ic_car", listOf("ic_bus", "ic_plane", "ic_motorboat", "ic_fire_truck", "ic_police", "ic_ambulance", "ic_helicopter", "ic_rocket")),
    Family("music", "ic_notes", listOf("ic_drum", "ic_guitar", "ic_piano", "ic_xylophone"))
)

private val SORT_ORDER = listOf(SortBy.COLOR, SortBy.FAMILY, SortBy.COLOR, SortBy.SHAPE)
private val SORT_BASKETS = listOf(listOf(2, 2, 3, 2), listOf(3, 2, 3, 3), listOf(3, 3, 3, 3))
private val SORT_EACH = listOf(listOf(2, 2, 2, 3), listOf(2, 3, 3, 2), listOf(3, 3, 3, 4))

internal fun sortRound(band: AgeBand, round: Int, rnd: Random): SortRound {
    val r = round.coerceIn(0, 3); val step = littleStep(band)
    val n = SORT_BASKETS[step][r]; val each = SORT_EACH[step][r]
    return when (val by = SORT_ORDER[r]) {
        SortBy.COLOR -> {
            val spare = if (rnd.nextBoolean()) "red" else "green"
            val colors = (SORT_COLORS - spare).shuffled(rnd).take(n)
            SortRound(by, colors, colors.flatMapIndexed { b, _ -> ToyShape.entries.shuffled(rnd).take(each).map { SortToy(b, it.name) } }.shuffled(rnd))
        }
        SortBy.FAMILY -> {
            val fam = (if (n < 3) FAMILIES.take(2) else FAMILIES).shuffled(rnd)
            SortRound(by, fam.map { it.key }, fam.flatMapIndexed { b, f -> f.members.shuffled(rnd).take(each).map { SortToy(b, it) } }.shuffled(rnd))
        }
        SortBy.SHAPE -> {
            val shapes = SORT_SHAPES.shuffled(rnd).take(n)
            // les couleurs se mélangent d'un panier à l'autre : c'est bien la forme qu'il faut regarder
            val shift = rnd.nextInt(WOOLS)
            SortRound(by, shapes.map { it.name }, shapes.flatMapIndexed { b, s -> List(each) { k -> SortToy(b, s.name, (shift + k + b) % WOOLS) } }.shuffled(rnd))
        }
    }
}

// ---------------------------------------------------------------------------
// Petit, moyen, grand : des coussins à la bonne taille, ou une tour d'anneaux
// ---------------------------------------------------------------------------

/** Animaux dessinés en entier : leur taille se voit d'un coup d'œil. */
internal val SIZE_ANIMALS = listOf("ic_elephant", "ic_penguin", "ic_duck", "ic_owl", "ic_dino", "ic_duckling", "ic_bear", "ic_frog", "ic_cat", "ic_rabbit")

/**
 * [tower] : des anneaux à enfiler du plus grand au plus petit ; sinon des coussins. [sizes] : de la plus petite à la
 * plus grande (1 = la plus grande). [places] : rang de taille du coussin posé à chaque place, de gauche à droite.
 * [outline] : la silhouette attend au-dessus de son coussin.
 */
internal class SizeRound(val tower: Boolean, val sizes: List<Float>, val places: List<Int>, val tray: List<Int>, val outline: Boolean, val art: String)

private val SIZE_COUNT = listOf(listOf(3, 3, 3, 4), listOf(3, 4, 4, 5), listOf(4, 5, 4, 6))

internal fun sizeRound(band: AgeBand, round: Int, rnd: Random): SizeRound {
    val r = round.coerceIn(0, 3); val step = littleStep(band)
    val n = SIZE_COUNT[step][r]; val tower = r % 2 == 1
    val small = if (tower) 0.42f else if (n == 3) 0.48f else 0.42f
    val sizes = List(n) { small + (1f - small) * it / (n - 1) }
    val inOrder = (0 until n).toList()
    fun mixed(): List<Int> { var l = inOrder.shuffled(rnd); while (l == inOrder) l = inOrder.shuffled(rnd); return l }
    return SizeRound(tower, sizes, if (tower || step == 0 && r == 0) inOrder else mixed(), mixed(), outline = step == 0, art = SIZE_ANIMALS[rnd.nextInt(SIZE_ANIMALS.size)])
}

// ---------------------------------------------------------------------------
// Puzzles
// ---------------------------------------------------------------------------

/** Photos déjà dans l'appli dont on reconnaît chaque morceau : un sujet net, des couleurs partout. (dossier, clé) */
internal val PUZZLE_PHOTOS = listOf(
    "animals" to "dog", "animals" to "lion", "animals" to "butterfly", "animals" to "clownfish", "animals" to "squirrel", "animals" to "fox",
    "animals" to "elephant", "animals" to "tiger", "animals" to "panda", "animals" to "rooster", "animals" to "turtle", "animals" to "zebra",
    "vehicles" to "fire_truck", "vehicles" to "train", "vehicles" to "helicopter", "vehicles" to "tractor", "flowers" to "sunflower", "animals" to "bear"
)

/** Nombre de pièces -> (colonnes, rangées) ; les pièces sont carrées. */
internal val PIECES: Map<Int, Pair<Int, Int>> = mapOf(4 to (2 to 2), 6 to (3 to 2), 9 to (3 to 3), 12 to (4 to 3))
private val PIECE_COUNT = listOf(listOf(4, 4, 6), listOf(6, 9, 9), listOf(9, 12, 12))
internal fun puzzlePieces(band: AgeBand, round: Int): Int = PIECE_COUNT[littleStep(band)][round.coerceIn(0, 2)]

/** Les photos d'une série : d'abord celles qui manquent à l'album. */
internal fun puzzlePhotos(done: Set<String>, count: Int, rnd: Random): List<Pair<String, String>> {
    val (seen, fresh) = PUZZLE_PHOTOS.shuffled(rnd).partition { it.second in done }
    return (fresh + seen).take(count)
}

/** Découpe d'un puzzle : 1 = tenon, -1 = creux, 0 = bord droit. Deux voisines s'emboîtent toujours. */
internal class Jigsaw(val cols: Int, val rows: Int, rnd: Random) {
    private val across = List(rows) { List(cols - 1) { if (rnd.nextBoolean()) 1 else -1 } }
    private val down = List(rows - 1) { List(cols) { if (rnd.nextBoolean()) 1 else -1 } }
    fun top(c: Int, r: Int) = if (r == 0) 0 else -down[r - 1][c]
    fun bottom(c: Int, r: Int) = if (r == rows - 1) 0 else down[r][c]
    fun left(c: Int, r: Int) = if (c == 0) 0 else -across[r][c - 1]
    fun right(c: Int, r: Int) = if (c == cols - 1) 0 else across[r][c]
}

// ---------------------------------------------------------------------------
// Autocollants
// ---------------------------------------------------------------------------

/** Les « petits copains » : un de plus à chaque série menée au bout, toujours dans cet ordre (rien n'est tiré au sort). */
internal val LITTLE_FRIENDS = listOf("fox", "penguin", "koala", "hamster", "dolphin", "bee", "unicorn", "duckling")
internal fun nextFriend(owned: Set<String>): String? = LITTLE_FRIENDS.firstOrNull { it !in owned }
