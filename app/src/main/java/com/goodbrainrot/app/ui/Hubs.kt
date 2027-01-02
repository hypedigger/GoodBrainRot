package com.goodbrainrot.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.produceState
import kotlinx.coroutines.delay
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.goodbrainrot.app.ui.fx.Tilt
import com.goodbrainrot.app.ui.fx.seasonTop
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.data.AgeBand
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.shows
import com.goodbrainrot.app.ui.theme.InkColor
import com.goodbrainrot.app.ui.theme.PastelRainbow
import com.goodbrainrot.app.ui.trail.TRAIL_OPEN

/** Une tuile de menu : un emoji (ou une icône dessinée), un libellé, une destination. */
data class MenuEntry(val route: String, val emoji: String, val labelRes: Int, val iconRes: Int? = null)

/** Hubs de premier niveau (page d'accueil). */
val TOP_HUBS = listOf(
    MenuEntry(Routes.HUB_MUSIC, "🎵", R.string.hub_music, iconRes = R.drawable.ic_hub_music),
    MenuEntry(Routes.HUB_GUESS, "🦁🚗🦖", R.string.hub_guess, iconRes = R.drawable.ic_hub_recognize),
    MenuEntry(Routes.HUB_DEVINE, "🔤", R.string.hub_devine, iconRes = R.drawable.ic_hub_guess),
    MenuEntry(Routes.HUB_LISTEN, "🔊", R.string.hub_listen, iconRes = R.drawable.ic_hub_discover),
    MenuEntry(Routes.HUB_GAMES, "🎮", R.string.hub_games, iconRes = R.drawable.ic_hub_games),
    MenuEntry(Routes.HUB_CREATE, "🖍️", R.string.hub_create, iconRes = R.drawable.ic_hub_create),
    MenuEntry(Routes.HUB_LITTLE, "", R.string.hub_little, iconRes = R.drawable.ic_hub_little)
)

/** L'accueil : les « Petites mains » passent en premier chez les 3-4 ans. */
fun homeHubs(age: AgeBand): List<MenuEntry> = (if (age == AgeBand.AGE_3_4) TOP_HUBS.sortedBy { it.route != Routes.HUB_LITTLE } else TOP_HUBS) +
    MenuEntry(Routes.HOUSE, "", R.string.house_open, iconRes = R.drawable.ic_house)

/** Le concert : ouvert depuis que ses sons ont été écoutés et validés (25 décembre 2026). */
internal const val CONCERT_OPEN = true
/** Le perroquet farceur : ouvert depuis qu'il répète la voix de l'enfant telle quelle. */
internal const val PARROT_OPEN = true

/** Drôles d'enquêtes : les affaires ne sont écrites et dites qu'en français pour l'instant ; ailleurs, le jeu n'existe nulle part. */
internal fun sleuthOpen(language: String = com.goodbrainrot.app.audio.Tts.currentLocale().language) = language in setOf("fr", "en", "it", "es", "ru")

/** Contenu de chaque hub. */
fun hubChildren(hubRoute: String): List<MenuEntry> = when (hubRoute) {
    Routes.HUB_MUSIC -> listOf(
        MenuEntry(Routes.PIANO, "🎹", R.string.activity_piano, iconRes = R.drawable.ic_piano),
        MenuEntry(Routes.XYLOPHONE, "🎶", R.string.activity_xylophone, iconRes = R.drawable.ic_xylophone),
        MenuEntry(Routes.GUITAR, "🎸", R.string.activity_guitar, iconRes = R.drawable.ic_guitar),
        MenuEntry(Routes.MPC_HIPHOP, "🎛️", R.string.activity_mpc_hiphop, iconRes = R.drawable.ic_pad_vinyl),
        MenuEntry(Routes.MPC_ELECTRO, "🎚️", R.string.activity_mpc_electro, iconRes = R.drawable.ic_pad_synth),
        MenuEntry(Routes.LEARN, "", R.string.activity_learn, iconRes = R.drawable.ic_learn),
        MenuEntry(Routes.CONCERT, "", R.string.activity_concert, iconRes = R.drawable.ic_concert)
    ).filter { CONCERT_OPEN || it.route != Routes.CONCERT }
    // Musique › Apprentissage : on choisit l'instrument sur lequel apprendre
    Routes.LEARN -> listOf(
        MenuEntry(Routes.learnList(LearnInstrument.PIANO.key), "", R.string.activity_piano, iconRes = R.drawable.ic_piano),
        MenuEntry(Routes.learnList(LearnInstrument.XYLOPHONE.key), "", R.string.activity_xylophone, iconRes = R.drawable.ic_xylophone)
    )
    Routes.HUB_GUESS -> listOf(
        MenuEntry(Routes.QUIZ_IMG_ANIMAL, "🦁", R.string.album_animals, iconRes = R.drawable.ic_lion),
        MenuEntry(Routes.QUIZ_IMG_VEHICLE, "🚗", R.string.activity_vehicles, iconRes = R.drawable.ic_car),
        MenuEntry(Routes.QUIZ_IMG_DINO, "🦖", R.string.album_dinos, iconRes = R.drawable.ic_dino),
        MenuEntry(Routes.QUIZ_IMG_FLOWER, "🌷", R.string.album_flowers, iconRes = R.drawable.ic_flower),
        MenuEntry(Routes.QUIZ_IMG_TREE, "🌳", R.string.album_trees, iconRes = R.drawable.ic_tree),
        MenuEntry(Routes.QUIZ_SOUND, "🔊", R.string.activity_sound_quiz, iconRes = R.drawable.ic_hub_listen),
        MenuEntry(Routes.QUIZ_INSTRUMENT, "🥁", R.string.activity_instruments, iconRes = R.drawable.ic_drum),
        MenuEntry(Routes.QUIZ_MAMA, "🐥", R.string.activity_mama, iconRes = R.drawable.ic_chick),
        MenuEntry(Routes.QUIZ_FLAG, "🏳️", R.string.activity_flags, iconRes = R.drawable.ic_flags),
        MenuEntry(Routes.QUIZ_JOB, "👩‍🚒", R.string.activity_jobs, iconRes = R.drawable.ic_jobs),
        // (toujours en dernier : en bas à droite)
        MenuEntry(Routes.QUIZ_IMG_MIXED, "🎲", R.string.activity_guess_mixed, iconRes = R.drawable.ic_dice)
    )
    Routes.HUB_DEVINE -> listOf(
        MenuEntry(Routes.ADVENTURE, "", R.string.activity_adventure, iconRes = R.drawable.ic_adventure),
        MenuEntry(Routes.QUIZ_LETTER, "🔤", R.string.album_letters, iconRes = R.drawable.ic_hub_guess),
        MenuEntry(Routes.QUIZ_NUMBER, "🔢", R.string.album_numbers, iconRes = R.drawable.ic_numbers),
        MenuEntry(Routes.QUIZ_COLOR, "🎨", R.string.activity_color, iconRes = R.drawable.ic_palette),
        MenuEntry(Routes.QUIZ_SHAPE, "🔷", R.string.activity_shape, iconRes = R.drawable.ic_shape),
        MenuEntry(Routes.QUIZ_COUNT, "🧮", R.string.activity_count, iconRes = R.drawable.ic_abacus),
        MenuEntry(Routes.HUB_LETTERS, "", R.string.hub_letters, iconRes = R.drawable.school_letters),
        MenuEntry(Routes.HUB_MATHS, "", R.string.hub_maths, iconRes = R.drawable.school_maths)
    )
    Routes.HUB_LETTERS -> listOf(
        MenuEntry(Routes.TRACE, "", R.string.activity_trace, iconRes = R.drawable.school_trace),
        MenuEntry(Routes.FIRST_SOUND, "", R.string.activity_first_sound, iconRes = R.drawable.school_sound),
        MenuEntry(Routes.FIRST_WORDS, "", R.string.activity_words, iconRes = R.drawable.school_words),
        MenuEntry(Routes.SLEUTH, "", R.string.activity_sleuth, iconRes = R.drawable.ic_sleuth)
    ).filter { it.route != Routes.SLEUTH || sleuthOpen() }
    Routes.HUB_MATHS -> listOf(
        MenuEntry(Routes.COUNT_FAR, "", R.string.activity_count_far, iconRes = R.drawable.school_count),
        MenuEntry(Routes.COMPARE, "", R.string.activity_compare, iconRes = R.drawable.school_compare),
        MenuEntry(Routes.SUMS, "", R.string.activity_sums, iconRes = R.drawable.school_sums),
        MenuEntry(Routes.CLOCK, "", R.string.activity_clock, iconRes = R.drawable.school_clock),
        MenuEntry(Routes.SHOP, "", R.string.activity_shop, iconRes = R.drawable.school_shop)
    )
    // « Découvre » : ce qu'on explore ou qu'on écoute, sans question ni score (les quiz sont dans Reconnais et Devine)
    Routes.HUB_LISTEN -> listOf(
        MenuEntry(Routes.MUSEUM, "", R.string.activity_museum, iconRes = R.drawable.ic_museum),
        MenuEntry(Routes.BODY, "", R.string.activity_body, iconRes = R.drawable.ic_body),
        MenuEntry(Routes.LAB, "", R.string.activity_lab, iconRes = R.drawable.ic_lab),
        MenuEntry(Routes.TRAIL, "", R.string.activity_trail, iconRes = R.drawable.ic_trail),
        MenuEntry(Routes.SPACE, "", R.string.activity_space, iconRes = R.drawable.ic_space),
        MenuEntry(Routes.DINO, "", R.string.activity_dino, iconRes = R.drawable.dino_home_icon),
        MenuEntry(Routes.HUNT, "", R.string.activity_hunt, iconRes = R.drawable.ic_hunt),
        MenuEntry(Routes.ANIMAL_SOUNDS, "🐮", R.string.activity_animal_sounds, iconRes = R.drawable.ic_cow),
        MenuEntry(Routes.VEHICLES, "🚒", R.string.activity_vehicles, iconRes = R.drawable.ic_firetruck),
        MenuEntry(Routes.PARROT, "", R.string.activity_parrot, iconRes = R.drawable.ic_parrot),
        MenuEntry(Routes.STORIES, "", R.string.stories_title, iconRes = R.drawable.ic_story_popup),
        MenuEntry(Routes.BEDTIME, "", R.string.bedtime_title, iconRes = R.drawable.ic_story_evening)
    ).filter { (PARROT_OPEN || it.route != Routes.PARROT) && (TRAIL_OPEN || it.route != Routes.TRAIL) }
    Routes.HUB_GAMES -> listOf(
        MenuEntry(Routes.SHMUP, "🚀", R.string.activity_shmup, iconRes = R.drawable.ic_shmup),
        MenuEntry(Routes.VROUM, "🚗", R.string.activity_vroum, iconRes = R.drawable.ic_vroum),
        MenuEntry(Routes.DRAGON, "", R.string.activity_dragon, iconRes = R.drawable.ic_dragon),
        MenuEntry(Routes.BOAT, "🚤", R.string.activity_boat, iconRes = R.drawable.ic_boat),
        MenuEntry(Routes.GARDEN, "✂️", R.string.activity_garden, iconRes = R.drawable.ic_garden),
        MenuEntry(Routes.ARENA, "", R.string.activity_arena, iconRes = R.drawable.ic_arena),
        MenuEntry(Routes.DUEL, "", R.string.activity_duel, iconRes = R.drawable.ic_duel),
        MenuEntry(Routes.BUBBLES, "💦", R.string.activity_bubbles, iconRes = R.drawable.ic_bubbles),
        MenuEntry(Routes.BALL, "", R.string.activity_ball, iconRes = R.drawable.ic_ball),
        MenuEntry(Routes.BROOM, "", R.string.activity_broom, iconRes = R.drawable.ic_broom),
        MenuEntry(Routes.RUN, "", R.string.activity_run, iconRes = R.drawable.ic_run),
        MenuEntry(Routes.HOLE, "", R.string.activity_hole, iconRes = R.drawable.ic_hole),
        MenuEntry(Routes.MINE, "", R.string.activity_mine, iconRes = R.drawable.ic_mine),
        MenuEntry(Routes.WORDS, "", R.string.activity_goulu, iconRes = R.drawable.ic_goulu),
        MenuEntry(Routes.CUBES, "", R.string.activity_cubes, iconRes = R.drawable.ic_cubes),
        MenuEntry(Routes.MARBLE, "", R.string.activity_marble, iconRes = R.drawable.ic_marble),
        MenuEntry(Routes.BOA, "", R.string.activity_boa, iconRes = R.drawable.ic_boa),
        MenuEntry(Routes.PEGS, "", R.string.activity_pegs, iconRes = R.drawable.ic_pegs),
        MenuEntry(Routes.VILLAGE, "", R.string.activity_village, iconRes = R.drawable.ic_village),
        MenuEntry(Routes.JELLY, "", R.string.activity_jelly, iconRes = R.drawable.ic_jelly),
        MenuEntry(Routes.STARS, "⭐", R.string.activity_stars, iconRes = R.drawable.ic_star),
        MenuEntry(Routes.JUMP, "", R.string.activity_jump, iconRes = R.drawable.ic_jump),
        MenuEntry(Routes.TOSS, "", R.string.activity_toss, iconRes = R.drawable.ic_toss),
        MenuEntry(Routes.SLING, "🍉", R.string.activity_sling, iconRes = R.drawable.ic_sling),
        MenuEntry(Routes.TROPHIES, "🏆", R.string.trophies_title, iconRes = R.drawable.ic_trophy)
    )
    Routes.HUB_CREATE -> listOf(
        MenuEntry(Routes.DRAWING, "🖍️", R.string.activity_drawing, iconRes = R.drawable.ic_hub_create),
        MenuEntry(Routes.SCRIBBLE, "", R.string.activity_scribble, iconRes = R.drawable.ic_scribble),
        MenuEntry(Routes.MATTER, "", R.string.activity_matter, iconRes = R.drawable.ic_matter),
        MenuEntry(Routes.MIRROR, "", R.string.activity_mirror, iconRes = R.drawable.ic_mirror)
    )
    Routes.HUB_LITTLE -> listOf(
        MenuEntry(Routes.LITTLE_PAIRS, "", R.string.activity_little_pairs, iconRes = R.drawable.ic_little_pairs),
        MenuEntry(Routes.LITTLE_BASKETS, "", R.string.activity_little_baskets, iconRes = R.drawable.ic_little_baskets),
        MenuEntry(Routes.LITTLE_SIZES, "", R.string.activity_little_sizes, iconRes = R.drawable.ic_little_sizes),
        MenuEntry(Routes.LITTLE_PUZZLE, "", R.string.activity_little_puzzle, iconRes = R.drawable.ic_little_puzzle)
    )
    else -> emptyList()
}

fun hubTitleRes(hubRoute: String): Int = if (hubRoute == Routes.LEARN) R.string.activity_learn
    else if (hubRoute == Routes.HUB_LETTERS) R.string.hub_letters
    else if (hubRoute == Routes.HUB_MATHS) R.string.hub_maths
    else TOP_HUBS.firstOrNull { it.route == hubRoute }?.labelRes ?: R.string.app_name

/** Sous-menu d'un hub : titre, flèche retour, grille des activités. */
@Composable
fun HubScreen(hubRoute: String, onOpenActivity: (String) -> Unit, onBack: () -> Unit) {
    // les activités masquées à l'âge du profil n'y sont pas du tout (voir AgeRules)
    val profileVersion by Profiles.version
    val all = hubChildren(hubRoute)
    val children = remember(hubRoute, profileVersion) { Profiles.current().let { p -> all.filter { p.shows(it.route) } } }
    // Chaque section a son décor au crayon et ses petits objets animés (voir MenuBackdrop).
    MenuBackdrop(menuThemeFor(hubRoute)) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            BackButton(onBack = onBack)
            // titre sur une pastille de verre : lisible sur tous les décors, y compris la nuit des Jeux
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(start = 2.dp).heightIn(min = 40.dp).menuGlass(14.dp).padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Text(
                    text = stringResource(hubTitleRes(hubRoute)),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = InkColor
                )
            }
        }
        // Toutes les tuiles tiennent dans la hauteur disponible (plus de tuiles coupées en bas),
        // et la grille est centrée verticalement quand le hub en a peu.
        MenuGrid(
            entries = children,
            modifier = Modifier.fillMaxSize().padding(top = 12.dp),
            centerLastRow = children.size < all.size,   // pas de trou à la place d'une activité masquée
            onOpen = onOpenActivity
        )
    }
    }
}

/** Largeur mini d'une tuile dans la disposition normale, écart entre tuiles, rapport largeur / hauteur. */
private val MENU_TILE_MIN = 150.dp
/** Largeur maxi d'une tuile sur un grand écran. */
private val MENU_TILE_BIG = 270.dp
private val MENU_TILE_GAP = 12.dp
private const val MENU_TILE_ASPECT = 1.05f
/** En dessous de cette largeur, une tuile est illisible : on préfère revenir à une grille défilante. */
private val MENU_TILE_FLOOR = 64.dp
/** Taille du contenu d'une tuile haute de [height] (1 : la tuile normale). */
internal fun menuTileScale(height: Dp): Float = (height / (MENU_TILE_MIN / MENU_TILE_ASPECT)).coerceIn(0.5f, 1.8f)
internal fun menuTileLabel(scale: Float): TextUnit = (17f * scale).coerceAtLeast(11f).sp

/**
 * Grille de tuiles qui TIENT dans l'espace disponible, sans défilement. Quand tout rentre, la disposition
 * est celle de toujours (autant de colonnes de 150 dp mini que la largeur en accepte) ; sinon les tuiles
 * rétrécissent, sur le nombre de colonnes qui leur laisse la plus grande taille, pour rester toutes visibles.
 * [centerVertically] : centre la grille dans la hauteur (hubs) au lieu de la coller en haut (accueil).
 */
@Composable
fun MenuGrid(
    entries: List<MenuEntry>,
    modifier: Modifier = Modifier,
    centerVertically: Boolean = true,
    centerLastRow: Boolean = false,
    /** Tuile dont l'arrivée est encore en train de se jouer : sa place l'attend, vide, et se fait connaître par [onPlace]. */
    arriving: String? = null,
    onPlace: (androidx.compose.ui.geometry.Rect) -> Unit = {},
    onOpen: (String) -> Unit
) {
    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = if (centerVertically) Alignment.Center else Alignment.TopCenter
    ) {
        val n = entries.size
        val gap = MENU_TILE_GAP
        val availW = maxWidth
        val availH = maxHeight
        // Disposition normale : colonnes adaptatives, tuiles sur toute la largeur.
        val baseCols = ((availW + gap) / (MENU_TILE_MIN + gap)).toInt().coerceAtLeast(1)
        // grand écran (tablette) : les tuiles grandissent avec lui au lieu de rester à la taille d'un téléphone
        val big = availW >= 600.dp && availH >= 360.dp
        val baseW = if (big) MENU_TILE_BIG else (availW - gap * (baseCols - 1)) / baseCols
        // Plus grande largeur de tuile possible avec c colonnes (jamais plus que la taille normale).
        fun fittingWidth(c: Int): Dp {
            val rows = (n + c - 1) / c
            val byWidth = (availW - gap * (c - 1)) / c
            val byHeight = (availH - gap * (rows - 1)) / rows * MENU_TILE_ASPECT
            return minOf(byWidth, byHeight, baseW)
        }
        var cols = baseCols.coerceAtMost(n.coerceAtLeast(1))
        var tileW = baseW
        if (n > 0 && (big || fittingWidth(cols) < baseW)) {
            // Ça ne rentre pas en hauteur : on garde le nombre de colonnes qui donne les plus grandes tuiles.
            // à taille presque égale, on préfère des rangées pleines (3 + 3 plutôt que 4 + 2)
            // une tuile toute seule sur sa rangée est ce qu'il y a de moins joli
            // (petit écran : la taille compte plus que la rangée pleine)
            fun rank(c: Int): Dp { val w = fittingWidth(c); return w * (if (n % c == 0) 1f else if (w < 90.dp) 0.97f else if (n > c && n % c == 1) 0.87f else 0.9f) }
            cols = (n downTo 1).maxBy { rank(it).value }     // (à égalité : côte à côte plutôt qu'empilées)
            tileW = fittingWidth(cols)
        }

        if (n == 0) {
            // hub vide : rien à afficher
        } else if (tileW < MENU_TILE_FLOOR) {
            // Espace vraiment trop petit (fenêtre scindée…) : grille défilante plutôt que des tuiles illisibles.
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = MENU_TILE_MIN),
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalArrangement = Arrangement.spacedBy(gap)
            ) {
                itemsIndexed(entries) { index, entry ->
                    MenuCard(entry, PastelRainbow[index % PastelRainbow.size], index = index) { onOpen(entry.route) }
                }
            }
        } else {
            val tileH = tileW / MENU_TILE_ASPECT
            // Contenu (icône + libellé) à l'échelle de la tuile quand elle est plus petite que la normale.
            val scale = menuTileScale(tileH)
            Column(
                verticalArrangement = Arrangement.spacedBy(gap),
                horizontalAlignment = if (centerLastRow) Alignment.CenterHorizontally else Alignment.Start
            ) {
                entries.chunked(cols).forEachIndexed { rowIndex, rowEntries ->
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        rowEntries.forEachIndexed { colIndex, entry ->
                            val index = rowIndex * cols + colIndex
                            // « Tout mélangé » garde le coin en bas à droite et s'élargit quand la dernière rangée n'est pas pleine
                            val wide = if (entry.route == Routes.QUIZ_IMG_MIXED && index == entries.lastIndex) cols - rowEntries.size else 0
                            MenuCard(
                                entry = entry,
                                color = PastelRainbow[index % PastelRainbow.size],
                                modifier = (if (entry.route == arriving) Modifier.onGloballyPositioned { onPlace(it.boundsInRoot()) }.graphicsLayer { alpha = 0f } else Modifier).size(tileW + (tileW + gap) * wide, tileH),
                                iconSize = 84.dp * scale,
                                labelSize = menuTileLabel(scale),
                                index = index
                            ) { onOpen(entry.route) }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Bouton de menu « papier découpé » : une tache de couleur collée sur une découpe de papier blanc aux
 * bords irréguliers (chaque bouton a sa forme, tirée de son [index]), avec une petite ombre portée, et le
 * nom sur une étiquette sombre légèrement de travers. Le décor au crayon reste visible autour.
 * [iconSize] / [labelSize] : réduits par [MenuGrid] sur les petites tuiles. Le bouton arrive en rebondissant
 * ([index] décale les arrivées en cascade), s'enfonce sous le doigt, et son icône flotte doucement.
 * [color] n'est plus utilisé pour le fond (palette papier ci-dessous), gardé pour la compatibilité des appels.
 */
@Composable
fun MenuCard(
    entry: MenuEntry,
    @Suppress("UNUSED_PARAMETER") color: Color,
    modifier: Modifier = Modifier.aspectRatio(MENU_TILE_ASPECT),
    iconSize: Dp = 84.dp,
    labelSize: TextUnit = 17.sp,
    index: Int = 0,
    /** Décalage du dessin dans la tuile : la grande tuile de l'accueil laisse de la place à la mascotte. */
    iconShift: androidx.compose.ui.unit.DpOffset = androidx.compose.ui.unit.DpOffset.Zero,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.92f else 1f, spring(dampingRatio = 0.42f, stiffness = 520f), label = "press")
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(45L * index)
        appear.animateTo(1f, spring(dampingRatio = 0.52f, stiffness = 240f))
    }
    val bob by rememberInfiniteTransition(label = "bob").animateFloat(
        initialValue = -1f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1500 + (index % 4) * 170, easing = androidx.compose.animation.core.FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bob"
    )
    val fill = PaperColors[index % PaperColors.size]
    val tilt = if (index % 2 == 0) -2f else 1.6f
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .graphicsLayer {
                val s = press * (0.55f + 0.45f * appear.value)
                scaleX = s; scaleY = s
                alpha = (appear.value * 1.6f).coerceIn(0f, 1f)
            }
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
    ) {
        // le bouton touché ne bouge jamais ; son dessin pivote à peine et son icône se détache quand on penche le téléphone
        Box(Modifier.fillMaxSize().graphicsLayer {
            rotationY = Tilt.x.floatValue * 10f; rotationX = -Tilt.y.floatValue * 8f; cameraDistance = 9f * density
        }, contentAlignment = Alignment.Center) {
        // découpe de papier (forme propre à chaque bouton) + tache de couleur collée dessus, qui « frémit » comme
        // un dessin d'enfant animé image par image : 4 découpes voisines qui se succèdent par saccades
        val papers = remember(index) { Array(BOIL_FRAMES) { f -> PaperBlobShape(seed = index * 7 + 3, inset = 0f, frame = f) } }
        val blobs = remember(index) { Array(BOIL_FRAMES) { f -> PaperBlobShape(seed = index * 7 + 5, inset = 0.075f, frame = f) } }
        val boil by produceState(index % BOIL_FRAMES, index) {
            delay(BOIL_MS / 2 * (index % 3))   // les boutons ne changent pas de dessin tous au même instant
            while (true) { delay(BOIL_MS); value = (value + 1) % BOIL_FRAMES }
        }
        val paper = papers[boil]
        val blob = blobs[boil]
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = labelSize.value.dp * 0.9f)
                .seasonTop(com.goodbrainrot.app.ui.fx.Seasons.look.value, index)   // bonnet de neige, feuilles ou fleurs
                .shadow(5.dp, paper, clip = false, ambientColor = Color(0x553C2814), spotColor = Color(0x553C2814))
                .background(PaperWhite, paper)
        ) {
            Box(
                modifier = Modifier.fillMaxSize().background(
                    Brush.verticalGradient(0f to lerp(fill, Color.White, 0.18f), 1f to fill), blob
                )
            )
            if (entry.iconRes != null) {
                androidx.compose.foundation.Image(
                    painter = androidx.compose.ui.res.painterResource(entry.iconRes),
                    contentDescription = null,
                    modifier = Modifier.align(Alignment.Center).offset(iconShift.x, iconShift.y).size(iconSize).graphicsLayer {
                        translationX = -Tilt.x.floatValue * 9f * density
                        translationY = (bob * 2.5f - Tilt.y.floatValue * 7f) * density
                    }
                )
            } else {
                Text(text = entry.emoji, fontSize = if (entry.emoji.length > 3) 34.sp else 52.sp, modifier = Modifier.align(Alignment.Center))
            }
        }
        // étiquette du nom, à cheval sur le bas de la découpe ; elle rétrécit plutôt que de couper un mot en deux
        val label = stringResource(entry.labelRes)
        val tiny = labelSize.value <= 11.5f                               // petite tuile : presque toute sa largeur pour le nom
        var labelSp by remember(label, labelSize) { mutableStateOf(labelSize.value * 0.92f) }
        var lines by remember(label, labelSize) { mutableStateOf(1) }     // une ligne si possible : deux cachent le dessin
        Text(
            text = label,
            fontSize = labelSp.sp,
            onTextLayout = { l ->
                val broken = (0 until l.lineCount - 1).any { i -> val e = l.getLineEnd(i); e in 1 until label.length && label[e - 1].isLetterOrDigit() && label[e].isLetterOrDigit() }
                if (lines == 1 && l.hasVisualOverflow && labelSp < labelSize.value * (if (tiny) 0.68f else 0.76f)) { lines = 2; labelSp = labelSize.value * 0.92f }
                else if ((broken || l.hasVisualOverflow) && labelSp > 7f) labelSp *= 0.95f
            },
            lineHeight = labelSize * 1.12f,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.Center,
            maxLines = lines, softWrap = lines > 1,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = if (tiny) 0.dp else 4.dp)
                .graphicsLayer { rotationZ = tilt }
                .background(LabelInk, RoundedCornerShape(12.dp))
                .padding(horizontal = if (tiny) 6.dp else 12.dp, vertical = 2.dp)
        )
        }
    }
}

/** Couleurs des taches (dans l'ordre des boutons) : rose, orange, jaune, vert, turquoise, bleu. */
private val PaperColors = listOf(
    Color(0xFFFF8FA8), Color(0xFFFFB27A), Color(0xFFFFD94F),
    Color(0xFF6FDB9C), Color(0xFF5ECFC7), Color(0xFF7FB3FF)
)
private val PaperWhite = Color(0xFFFFFDF6)
/** Animation « dessin d'enfant » des découpes : nombre de dessins et durée de chacun (saccadé exprès, ~6 images/s). */
private const val BOIL_FRAMES = 4
private const val BOIL_MS = 170L
private val LabelInk = Color(0xFF3D3550)

/**
 * Forme de tache découpée à la main : un carré très arrondi (super-ellipse) dont le bord ondule doucement
 * (quelques sinusoïdes de phases tirées de [seed]), rentrée de [inset] (fraction de la taille) pour la tache
 * de couleur posée sur le papier. Le contour est recalé pour remplir exactement sa boîte.
 */
private class PaperBlobShape(seed: Int, private val inset: Float, frame: Int = 0) : Shape {
    private val n = 72
    private val ux = FloatArray(n)
    private val uy = FloatArray(n)

    init {
        val r = java.util.Random(seed.toLong())
        val p1 = r.nextFloat() * 6.283f; val p2 = r.nextFloat() * 6.283f; val p3 = r.nextFloat() * 6.283f
        val a1 = 0.030f + r.nextFloat() * 0.02f; val a2 = 0.018f + r.nextFloat() * 0.015f; val a3 = 0.006f + r.nextFloat() * 0.006f
        // [frame] : même découpe, redessinée « à la main » — petits écarts tirés au sort par dessin (comme les
        // 3-4 dessins successifs d'un soleil d'enfant) ; le dessin 0 reste un peu tremblé lui aussi
        val fr = java.util.Random(seed * 131L + frame * 7919L + 17L)
        val q1 = fr.nextFloat() * 6.283f; val q2 = fr.nextFloat() * 6.283f; val q3 = fr.nextFloat() * 6.283f
        val f1 = 4 + fr.nextInt(3); val f2 = 7 + fr.nextInt(3); val f3 = 11 + fr.nextInt(4)
        val b1 = 0.010f + fr.nextFloat() * 0.004f; val b2 = 0.006f + fr.nextFloat() * 0.003f; val b3 = 0.003f + fr.nextFloat() * 0.002f
        var minX = 9f; var maxX = -9f; var minY = 9f; var maxY = -9f
        for (i in 0 until n) {
            val t = i * 6.2831855f / n
            val c = kotlin.math.cos(t); val s = kotlin.math.sin(t)
            // super-ellipse d'exposant 2,7 : coins bien ronds, côtés presque droits
            val ex = 2f / 2.7f
            val bx = kotlin.math.sign(c) * Math.pow(kotlin.math.abs(c).toDouble(), ex.toDouble()).toFloat()
            val by = kotlin.math.sign(s) * Math.pow(kotlin.math.abs(s).toDouble(), ex.toDouble()).toFloat()
            val k = 1f + a1 * kotlin.math.sin(2 * t + p1) + a2 * kotlin.math.sin(3 * t + p2) + a3 * kotlin.math.sin(7 * t + p3) +
                b1 * kotlin.math.sin(f1 * t + q1) + b2 * kotlin.math.sin(f2 * t + q2) + b3 * kotlin.math.sin(f3 * t + q3)
            ux[i] = bx * k; uy[i] = by * k
            minX = minOf(minX, ux[i]); maxX = maxOf(maxX, ux[i]); minY = minOf(minY, uy[i]); maxY = maxOf(maxY, uy[i])
        }
        for (i in 0 until n) { ux[i] = (ux[i] - minX) / (maxX - minX); uy[i] = (uy[i] - minY) / (maxY - minY) }
    }

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val m = minOf(size.width, size.height) * inset
        val w = size.width - 2 * m; val h = size.height - 2 * m
        val path = Path()
        // courbe lissée : on passe par les milieux des segments, chaque sommet sert de point de contrôle
        fun px(i: Int) = m + ux[(i + n) % n] * w
        fun py(i: Int) = m + uy[(i + n) % n] * h
        path.moveTo((px(-1) + px(0)) / 2f, (py(-1) + py(0)) / 2f)
        for (i in 0 until n) path.quadraticTo(px(i), py(i), (px(i) + px(i + 1)) / 2f, (py(i) + py(i + 1)) / 2f)
        path.close()
        return Outline.Generic(path)
    }
}
