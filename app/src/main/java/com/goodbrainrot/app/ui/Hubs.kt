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
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.ui.theme.InkColor
import com.goodbrainrot.app.ui.theme.PastelRainbow

/** Une tuile de menu : un emoji (ou une icône dessinée), un libellé, une destination. */
data class MenuEntry(val route: String, val emoji: String, val labelRes: Int, val iconRes: Int? = null)

/** Hubs de premier niveau (page d'accueil). */
val TOP_HUBS = listOf(
    MenuEntry(Routes.HUB_MUSIC, "🎵", R.string.hub_music, iconRes = R.drawable.ic_hub_music),
    MenuEntry(Routes.HUB_GUESS, "🦁🚗🦖", R.string.hub_guess, iconRes = R.drawable.ic_hub_recognize),
    MenuEntry(Routes.HUB_DEVINE, "🔤", R.string.hub_devine, iconRes = R.drawable.ic_hub_guess),
    MenuEntry(Routes.HUB_LISTEN, "🔊", R.string.hub_listen, iconRes = R.drawable.ic_hub_listen),
    MenuEntry(Routes.HUB_GAMES, "🎮", R.string.hub_games, iconRes = R.drawable.ic_hub_games),
    MenuEntry(Routes.HUB_CREATE, "🖍️", R.string.hub_create, iconRes = R.drawable.ic_hub_create)
)

/** Contenu de chaque hub. */
fun hubChildren(hubRoute: String): List<MenuEntry> = when (hubRoute) {
    Routes.HUB_MUSIC -> listOf(
        MenuEntry(Routes.PIANO, "🎹", R.string.activity_piano, iconRes = R.drawable.ic_piano),
        MenuEntry(Routes.XYLOPHONE, "🎶", R.string.activity_xylophone, iconRes = R.drawable.ic_notes),
        MenuEntry(Routes.GUITAR, "🎸", R.string.activity_guitar, iconRes = R.drawable.ic_guitar),
        MenuEntry(Routes.MPC_HIPHOP, "🎛️", R.string.activity_mpc_hiphop, iconRes = R.drawable.ic_mpc),
        MenuEntry(Routes.MPC_ELECTRO, "🎚️", R.string.activity_mpc_electro, iconRes = R.drawable.ic_mpc)
    )
    Routes.HUB_GUESS -> listOf(
        MenuEntry(Routes.QUIZ_IMG_ANIMAL, "🦁", R.string.activity_guess_animal, iconRes = R.drawable.ic_lion),
        MenuEntry(Routes.QUIZ_IMG_VEHICLE, "🚗", R.string.activity_guess_vehicle, iconRes = R.drawable.ic_car),
        MenuEntry(Routes.QUIZ_IMG_DINO, "🦖", R.string.activity_guess_dino, iconRes = R.drawable.ic_dino),
        MenuEntry(Routes.QUIZ_IMG_FLOWER, "🌷", R.string.activity_guess_flower, iconRes = R.drawable.ic_flower),
        MenuEntry(Routes.QUIZ_SOUND, "🔊", R.string.activity_sound_quiz, iconRes = R.drawable.ic_hub_listen),
        MenuEntry(Routes.QUIZ_INSTRUMENT, "🥁", R.string.activity_instruments, iconRes = R.drawable.ic_drum),
        MenuEntry(Routes.QUIZ_IMG_MIXED, "🎲", R.string.activity_guess_mixed, iconRes = R.drawable.ic_dice),
        MenuEntry(Routes.QUIZ_MAMA, "🐥", R.string.activity_mama, iconRes = R.drawable.ic_chick),
        MenuEntry(Routes.QUIZ_FLAG, "🏳️", R.string.activity_flags, iconRes = R.drawable.ic_flags),
        MenuEntry(Routes.QUIZ_JOB, "👩‍🚒", R.string.activity_jobs, iconRes = R.drawable.ic_jobs)
    )
    Routes.HUB_DEVINE -> listOf(
        MenuEntry(Routes.QUIZ_LETTER, "🔤", R.string.activity_guess_letter, iconRes = R.drawable.ic_hub_guess),
        MenuEntry(Routes.QUIZ_NUMBER, "🔢", R.string.activity_guess_number, iconRes = R.drawable.ic_numbers),
        MenuEntry(Routes.QUIZ_COLOR, "🎨", R.string.activity_color, iconRes = R.drawable.ic_palette),
        MenuEntry(Routes.QUIZ_SHAPE, "🔷", R.string.activity_shape, iconRes = R.drawable.ic_shape),
        MenuEntry(Routes.QUIZ_COUNT, "🧮", R.string.activity_count, iconRes = R.drawable.ic_abacus)
    )
    Routes.HUB_LISTEN -> listOf(
        MenuEntry(Routes.ANIMAL_SOUNDS, "🐮", R.string.activity_animal_sounds, iconRes = R.drawable.ic_cow),
        MenuEntry(Routes.VEHICLES, "🚒", R.string.activity_vehicles, iconRes = R.drawable.ic_firetruck)
    )
    Routes.HUB_GAMES -> listOf(
        MenuEntry(Routes.SHMUP, "🚀", R.string.activity_shmup, iconRes = R.drawable.ic_shmup),
        MenuEntry(Routes.VROUM, "🚗", R.string.activity_vroum, iconRes = R.drawable.ic_vroum),
        MenuEntry(Routes.BOAT, "🚤", R.string.activity_boat, iconRes = R.drawable.ic_boat),
        MenuEntry(Routes.GARDEN, "✂️", R.string.activity_garden, iconRes = R.drawable.ic_garden),
        MenuEntry(Routes.BUBBLES, "💦", R.string.activity_bubbles, iconRes = R.drawable.ic_bubbles),
        MenuEntry(Routes.STARS, "⭐", R.string.activity_stars, iconRes = R.drawable.ic_star),
        MenuEntry(Routes.TROPHIES, "🏆", R.string.trophies_title, iconRes = R.drawable.ic_trophy)
    )
    Routes.HUB_CREATE -> listOf(
        MenuEntry(Routes.DRAWING, "🖍️", R.string.activity_drawing, iconRes = R.drawable.ic_hub_create)
    )
    else -> emptyList()
}

fun hubTitleRes(hubRoute: String): Int = TOP_HUBS.firstOrNull { it.route == hubRoute }?.labelRes
    ?: R.string.app_name

/** Sous-menu d'un hub : titre, flèche retour, grille des activités. */
@Composable
fun HubScreen(hubRoute: String, onOpenActivity: (String) -> Unit, onBack: () -> Unit) {
    val children = hubChildren(hubRoute)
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
            onOpen = onOpenActivity
        )
    }
    }
}

/** Largeur mini d'une tuile dans la disposition normale, écart entre tuiles, rapport largeur / hauteur. */
private val MENU_TILE_MIN = 150.dp
private val MENU_TILE_GAP = 12.dp
private const val MENU_TILE_ASPECT = 1.05f
/** En dessous de cette largeur, une tuile est illisible : on préfère revenir à une grille défilante. */
private val MENU_TILE_FLOOR = 72.dp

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
        val baseW = (availW - gap * (baseCols - 1)) / baseCols
        // Plus grande largeur de tuile possible avec c colonnes (jamais plus que la taille normale).
        fun fittingWidth(c: Int): Dp {
            val rows = (n + c - 1) / c
            val byWidth = (availW - gap * (c - 1)) / c
            val byHeight = (availH - gap * (rows - 1)) / rows * MENU_TILE_ASPECT
            return minOf(byWidth, byHeight, baseW)
        }
        var cols = baseCols.coerceAtMost(n.coerceAtLeast(1))
        var tileW = baseW
        if (n > 0 && fittingWidth(cols) < baseW) {
            // Ça ne rentre pas en hauteur : on garde le nombre de colonnes qui donne les plus grandes tuiles.
            var bestW = fittingWidth(cols)
            for (c in 1..n) {
                val w = fittingWidth(c)
                if (w > bestW + 0.5.dp) { bestW = w; cols = c }
            }
            tileW = bestW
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
            val scale = (tileH / (MENU_TILE_MIN / MENU_TILE_ASPECT)).coerceIn(0.5f, 1f)
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                entries.chunked(cols).forEachIndexed { rowIndex, rowEntries ->
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        rowEntries.forEachIndexed { colIndex, entry ->
                            val index = rowIndex * cols + colIndex
                            MenuCard(
                                entry = entry,
                                color = PastelRainbow[index % PastelRainbow.size],
                                modifier = Modifier.size(tileW, tileH),
                                iconSize = 84.dp * scale,
                                labelSize = (17f * scale).coerceAtLeast(11f).sp,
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
 * Carte d'activité/hub réutilisable. [iconSize] / [labelSize] : réduits par [MenuGrid] sur les petites tuiles.
 * La carte arrive en rebondissant ([index] décale les arrivées en cascade), s'enfonce sous le doigt, et son
 * icône flotte doucement.
 */
@Composable
fun MenuCard(
    entry: MenuEntry,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier.aspectRatio(MENU_TILE_ASPECT),
    iconSize: Dp = 84.dp,
    labelSize: TextUnit = 17.sp,
    index: Int = 0,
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
    val shape = RoundedCornerShape(22.dp)
    Card(
        onClick = onClick,
        // (lus dans graphicsLayer : l'animation ne relance ni composition ni mise en page)
        modifier = modifier.graphicsLayer {
            val s = press * (0.55f + 0.45f * appear.value)
            scaleX = s; scaleY = s
            alpha = (appear.value * 1.6f).coerceIn(0f, 1f)
        },
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = color),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp, pressedElevation = 2.dp),
        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.8f)),
        interactionSource = interaction
    ) {
        Column(
            // léger volume : haut de carte plus clair, bas à peine plus sombre
            modifier = Modifier.fillMaxSize().background(
                Brush.verticalGradient(0f to Color.White.copy(alpha = 0.42f), 0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.06f))
            ),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Icône dessinée si disponible, sinon emoji (taille réduite si plusieurs)
            if (entry.iconRes != null) {
                androidx.compose.foundation.Image(
                    painter = androidx.compose.ui.res.painterResource(entry.iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(iconSize).graphicsLayer { translationY = bob * 2.5f * density }
                )
            } else {
                Text(text = entry.emoji, fontSize = if (entry.emoji.length > 3) 34.sp else 52.sp)
            }
            Text(
                text = stringResource(entry.labelRes),
                fontSize = labelSize,
                // petite tuile : interligne resserré, sinon deux lignes de libellé débordent de la carte
                lineHeight = if (labelSize < 17.sp) labelSize * 1.3f else TextUnit.Unspecified,
                fontWeight = FontWeight.Bold,
                color = InkColor,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}
