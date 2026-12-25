package com.goodbrainrot.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.shows
import androidx.compose.ui.viewinterop.AndroidView
import com.goodbrainrot.app.ui.theme.InkColor
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * L'île aux jeux : le menu des Jeux est une île en pâte à modeler vue de haut, où chaque jeu est un lieu
 * logique (aéroport → Crimson Sky, circuit → Vroum, port → Turbo Glisse…). Toucher un lieu ou son
 * étiquette lance le jeu tout de suite ; l'île occupe tout l'écran.
 */

/** Dernier jeu lancé depuis l'île (mémoire du processus). */
object GamesIslandMemory {
    var lastRoute: String = Routes.SHMUP
}

// Image source : 832 × 1216 px. Toutes les positions des lieux sont en pixels de cette image.
private const val SRC_W = 832f
private const val SRC_H = 1216f
/** Portrait : bande utile de l'image (pixels source) : du haut des étiquettes au pied du phare, du jardin zen au lagon. */
private const val CONTENT_TOP = 150f
private const val CONTENT_BOTTOM = 1185f
private const val CONTENT_W = 660f
private const val CONTENT_CX = 405f
/** Paysage : bande ajustée sur la hauteur, de la pointe d'étiquette la plus haute au pied du phare. */
private const val LAND_TOP = 228f
private const val LAND_BOTTOM = 1150f
/** Mer prélevée sur les bords de l'image (haut / bas) : le fond prolonge l'image sans raccord visible. */
private val SEA_TOP = Color(0xFF6ED2CF)
private val SEA_BOTTOM = Color(0xFF3A9FAD)
private fun Color.shaded(t: Color) = Color(red * t.red, green * t.green, blue * t.blue, alpha)

/** Garde [day] à l'heure du téléphone ; la valeur rendue change avec elle (pour refaire les couleurs de l'interface). */
@Composable
private fun rememberIslandHour(day: com.goodbrainrot.app.ui.island.IslandDay): Int {
    val tick = remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(day) {
        while (true) {
            val h = com.goodbrainrot.app.ui.island.IslandDay.now()
            if (kotlin.math.abs(h - day.hour) > 0.003f) { day.set(h); tick.intValue++ }
            kotlinx.coroutines.delay(if (com.goodbrainrot.app.ui.island.IslandDay.racing) 50L else 6000L)
        }
    }
    return tick.intValue
}

/** Étoiles, lune, soleil du soir et du matin au-dessus de l'horizon [hy] (visibles quand le regard descend). */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.nightSky(
    day: com.goodbrainrot.app.ui.island.IslandDay, turn: Float, hy: Float, k: Float, t: Float, px: Float
) {
    fun wrap(x: Float) = x - kotlin.math.floor(x)
    if (day.stars > 0.02f) for (i in 0 until 46) {
        val a = wrap(sin(i * 12.9898f) * 437.585f); val b = wrap(sin(i * 78.233f) * 437.585f); val c = wrap(a * 91.7f + b)
        val x = (wrap(a + turn * 0.9f) * 1.1f - 0.05f) * size.width; val y = b * b.coerceAtLeast(0.35f) * hy * 1.02f
        val f = day.stars * k * (0.55f + 0.45f * sin(t * (0.8f + 2f * c) + i)) * (1f - 0.7f * (y / hy))
        val r = (0.7f + 1.1f * c * c) * px
        drawCircle(Color(0.86f, 0.93f, 1f, 0.22f * f), r * 2.6f, Offset(x, y))
        drawCircle(Color(1f, 1f, 0.96f, f), r, Offset(x, y))
    }
    if (day.sun > 0.02f) {
        val c = Offset(wrap(0.27f + turn) * size.width, hy - 4f * px); val r = 22f * px; val f = day.sun * k
        drawCircle(Brush.radialGradient(listOf(Color(1f, 0.82f, 0.5f, 0.75f * f), Color(0x00FFB070)), c, r * 4.2f), r * 4.2f, c)
        drawCircle(Color(1f, 0.95f, 0.78f, f), r, c)
    }
    if (day.moon > 0.02f) {
        val c = Offset(wrap(0.74f + turn) * size.width, hy * 0.5f); val r = minOf(hy * 0.26f, 26f * px); val f = day.moon * k
        drawCircle(Brush.radialGradient(listOf(Color(0.8f, 0.88f, 1f, 0.45f * f), Color(0x00A8C4FF)), c, r * 3.2f), r * 3.2f, c)
        drawCircle(Color(1f, 0.98f, 0.89f, f), r, c)
        for (m in 0 until 5) {
            val a = m * 2.1f + 0.5f; val d = r * (0.2f + 0.11f * m)
            drawCircle(Color(0.83f, 0.82f, 0.78f, 0.55f * f), r * (0.2f - 0.025f * m), c + Offset(kotlin.math.cos(a) * d, sin(a) * d))
        }
    }
}
private val PILL_RED = Color(0xFFFF5A6E)
/** Taille de référence : l'image à 1,10 × la largeur d'un téléphone de 360 dp (dp par pixel source). */
private const val REF_SCALE = 0.476f
/**
 * Paysage, étiquettes en légende : bande de l'image qui doit tenir dans la zone sûre (de l'avion de l'aéroport
 * au bateau du port et au rocher du phare). Les étiquettes n'étant plus posées au-dessus des lieux, l'île peut
 * remplir toute la hauteur ; le reste du dessin (mer, haut de la tour) passe sous les barres système.
 */
private const val CALLOUT_TOP = 262f
private const val CALLOUT_BOTTOM = 1095f
/** Paysage, légende : bord intérieur des colonnes d'étiquettes (pixels source, dans le fondu des bords de l'image). */
private const val CALLOUT_LEFT = 40f
private const val CALLOUT_RIGHT = 792f

/**
 * Un lieu de l'île. [tipX]/[tipY] : pointe de l'étiquette (juste au-dessus du repère) ;
 * [ringX]/[ringY]/[ringR] : anneau de sélection posé au sol (ellipse, l'île est vue en plongée) ;
 * [side] / [dotX]/[dotY] : en paysage, colonne de la légende (-1 à gauche, 1 à droite, 0 : étiquette laissée sur
 * l'île) et point du lieu où aboutit son trait.
 */
private class IslandPlace(
    val route: String,
    val placeRes: Int,
    val gameRes: Int,
    val iconRes: Int,
    val tint: Color,
    val tipX: Float, val tipY: Float,
    val ringX: Float, val ringY: Float, val ringR: Float,
    val side: Int, val dotX: Float, val dotY: Float
)

/** Lieux ouverts pour le profil : celui d'un jeu masqué à son âge reste dans le décor, sans étiquette ni toucher. */
@Composable
private fun rememberOpenPlaces(): BooleanArray {
    val v by Profiles.version
    return remember(v) { Profiles.current().let { p -> BooleanArray(PLACES.size) { i -> p.shows(PLACES[i].route) } } }
}

private val HOME_PLACES = listOf(
    IslandPlace(Routes.SHMUP, R.string.place_airport, R.string.activity_shmup, R.drawable.ic_shmup, Color(0xFFFFD5DB), 212f, 250f, 215f, 318f, 100f, -1, 200f, 325f),
    IslandPlace(Routes.VROUM, R.string.place_circuit, R.string.activity_vroum, R.drawable.ic_vroum, Color(0xFFFFE6A6), 612f, 228f, 610f, 385f, 130f, 1, 745f, 400f),
    // (au centre de l'île : son étiquette y reste, un trait vers une colonne traverserait la piste ou le circuit)
    IslandPlace(Routes.STARS, R.string.place_observatory, R.string.activity_stars, R.drawable.ic_star, Color(0xFFDCD5FF), 425f, 396f, 425f, 500f, 110f, 0, 425f, 396f),
    IslandPlace(Routes.GARDEN, R.string.place_zen_garden, R.string.activity_garden, R.drawable.ic_garden, Color(0xFFD3F0C8), 200f, 622f, 195f, 720f, 125f, -1, 150f, 720f),
    IslandPlace(Routes.BUBBLES, R.string.place_lagoon, R.string.activity_bubbles, R.drawable.ic_bubbles, Color(0xFFCCEBFF), 590f, 624f, 590f, 760f, 140f, 1, 690f, 760f),
    IslandPlace(Routes.BOAT, R.string.place_port, R.string.activity_boat, R.drawable.ic_boat, Color(0xFFC4ECE8), 335f, 912f, 300f, 1010f, 120f, -1, 250f, 1000f),
    IslandPlace(Routes.TROPHIES, R.string.place_lighthouse, R.string.trophies_title, R.drawable.ic_trophy, Color(0xFFFFEBB0), 695f, 892f, 695f, 1040f, 80f, 1, 700f, 1020f),
    IslandPlace(Routes.JELLY, R.string.place_jelly, R.string.activity_jelly, R.drawable.ic_jelly, Color(0xFFFFE0B8), 105f, 1090f, 100f, 1160f, 110f, -1, 100f, 1140f)
)
/** Lieux de l'île principale ; les suivants de [PLACES] sont sur l'île d'à côté, puis sur l'île aux merveilles. */
private val HOME = HOME_PLACES.size
/** Nom du lieu (pas du jeu) de chaque emplacement de l'île d'à côté, dans l'ordre de EastWorld.Slot. */
private val EAST_NAMES = intArrayOf(R.string.place_snow, R.string.place_star_tower, R.string.place_arena, R.string.place_toy_town, R.string.place_meadow, R.string.place_floating)
/** Les mêmes, pour l'île aux merveilles, dans l'ordre de WonderWorld.Slot (0 : ce jeu n'existe pas encore). */
private val WONDER_NAMES = intArrayOf(R.string.place_dragon, R.string.place_broom, R.string.place_duel, R.string.place_workshop, R.string.place_hole)
/**
 * L'île d'à côté : un jeu y a sa place dès qu'il est dans le menu des jeux ([hubChildren]) et que sa route est celle d'un
 * emplacement de [com.goodbrainrot.app.ui.island.EastWorld.Slot]. Rien d'autre à écrire ; un jeu absent ne laisse ni étiquette ni trou.
 */
private val EAST_PLACES = hubChildren(Routes.HUB_GAMES).mapNotNull { e ->
    val s = com.goodbrainrot.app.ui.island.EastWorld.slotOf(e.route) ?: return@mapNotNull null
    IslandPlace(e.route, EAST_NAMES[s.ordinal], e.labelRes, e.iconRes ?: R.drawable.ic_star, Color(0xFFFFE6A6), 0f, 0f, 0f, 0f, 0f, if (s.x < 0f) -1 else 1, 0f, 0f)
}
private val WONDER_PLACES = hubChildren(Routes.HUB_GAMES).mapNotNull { e ->
    val s = com.goodbrainrot.app.ui.island.WonderWorld.slotOf(e.route)?.takeIf { WONDER_NAMES[it.ordinal] != 0 } ?: return@mapNotNull null
    IslandPlace(e.route, WONDER_NAMES[s.ordinal], e.labelRes, e.iconRes ?: R.drawable.ic_star, Color(0xFFE4D6FF), 0f, 0f, 0f, 0f, 0f, if (s.x < 0f) -1 else 1, 0f, 0f)
}
private val PLACES = HOME_PLACES + EAST_PLACES + WONDER_PLACES
/** Île du lieu [i] : 0 l'île aux jeux, 1 l'île d'à côté, 2 l'île aux merveilles ; et son emplacement là-bas (-1 sur la première). */
private val ISLE = IntArray(PLACES.size) { i -> if (i < HOME) 0 else if (i < HOME + EAST_PLACES.size) 1 else 2 }
private val SLOTS = IntArray(PLACES.size) { i -> when (ISLE[i]) { 0 -> -1; 1 -> com.goodbrainrot.app.ui.island.EastWorld.slotOf(PLACES[i].route)!!.ordinal; else -> com.goodbrainrot.app.ui.island.WonderWorld.slotOf(PLACES[i].route)!!.ordinal } }
/** Premier lieu de chaque île : ses étiquettes sautent dans l'ordre à partir de lui. */
private val FIRST = intArrayOf(0, HOME, HOME + EAST_PLACES.size)
private val ISLE_TITLES = intArrayOf(R.string.island_title, R.string.island_title_2, R.string.island_title_3)
/** Où se trouve le lieu [i] dans la scène 3D. */
private fun spot(i: Int) = when (ISLE[i]) { 0 -> com.goodbrainrot.app.ui.island.IslandWorld.PLACES[i]; 1 -> com.goodbrainrot.app.ui.island.EastWorld.PLACES[SLOTS[i]]; else -> com.goodbrainrot.app.ui.island.WonderWorld.PLACES[SLOTS[i]] }
/** L'île du dernier jeu lancé, si elle fait partie de [open]. */
private fun lastIsle(shown: BooleanArray): Int = PLACES.indices.firstOrNull { shown[it] && PLACES[it].route == GamesIslandMemory.lastRoute }?.let { ISLE[it] } ?: 0

/**
 * Géométrie de l'écran (pixels) : où l'île est posée, à quelle échelle, où vont la carte et l'en-tête.
 * [labelY] : en légende (paysage), hauteur du centre de chaque étiquette rangée dans sa colonne (null : étiquettes
 * posées sur l'île) ; [leftEdge]/[rightEdge] : bords intérieurs des colonnes.
 */
private class IslandGeometry(
    val s: Float, val imgLeft: Float, val imgTop: Float,
    val pillMinX: Float, val pillMaxX: Float, val pillScale: Float,
    val labelY: FloatArray? = null, val leftEdge: Float = 0f, val rightEdge: Float = 0f
) {
    fun x(src: Float) = imgLeft + src * s
    fun y(src: Float) = imgTop + src * s
}

/**
 * Range les étiquettes d'une colonne de la légende : chacune au plus près de la hauteur de son lieu, sans se
 * chevaucher, entre [minY] et [maxY] (centres).
 */
private fun stackColumn(ys: FloatArray, idx: List<Int>, gap: Float, minY: Float, maxY: Float) {
    val order = idx.sortedBy { ys[it] }
    var prev = Float.NEGATIVE_INFINITY
    for (i in order) { ys[i] = maxOf(ys[i], minY, prev + gap); prev = ys[i] }
    var next = Float.POSITIVE_INFINITY
    for (i in order.reversed()) { ys[i] = minOf(ys[i], maxY, next - gap); next = ys[i] }
}

/** L'île en 3D a échoué une fois (shader refusé…) : on reste ensuite sur l'illustration 2D pour tout le processus. */
private object Island3DState { @Volatile var disabled = false }

@Composable
fun GamesIslandScreen(onOpenActivity: (String) -> Unit, onBack: () -> Unit) {
    // bande-son du générique de Vroum décodée d'avance : le film démarre dès la tape sur le circuit
    val islandCtx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) { com.goodbrainrot.app.audio.GameMusic.preload(islandCtx, com.goodbrainrot.app.R.raw.vv_intro) }
    var use3d by remember { mutableStateOf(!Island3DState.disabled) }
    if (use3d) GamesIsland3D(onOpenActivity, onBack, onFail = { Island3DState.disabled = true; use3d = false })
    else GamesIsland2D(onOpenActivity, onBack)
}

/** Illustration 2D d'origine : repli si le rendu 3D est impossible sur l'appareil. */
@Composable
private fun GamesIsland2D(onOpenActivity: (String) -> Unit, onBack: () -> Unit) {
    // Lieu touché : son étiquette passe en rouge le temps de lancer le jeu (aucun lieu choisi à l'ouverture).
    var selected by remember { mutableStateOf(-1) }
    val shown = rememberOpenPlaces()
    // les îles qui ont au moins un jeu à montrer, dans l'ordre du voyage
    val stops = remember(shown) { (0..2).filter { k -> k == 0 || PLACES.indices.any { shown[it] && ISLE[it] == k } } }
    var isle by remember { mutableStateOf(lastIsle(shown)) }
    if (isle !in stops) isle = 0
    val away = isle > 0
    val open: (Int) -> Unit = { i ->
        GamesIslandMemory.lastRoute = PLACES[i].route
        onOpenActivity(PLACES[i].route)
    }
    // Toucher un lieu (ou son étiquette) lance son jeu tout de suite.
    val tapPlace: (Int) -> Unit = { i -> selected = i; open(i) }

    val day = remember { com.goodbrainrot.app.ui.island.IslandDay().also { it.set(com.goodbrainrot.app.ui.island.IslandDay.now()) } }
    val hourTick = rememberIslandHour(day)
    val tint = remember(hourTick) { day.shade() }
    DarkEdges(day.lamp > 0.6f)

    // Entrée : l'île apparaît en douceur, les étiquettes sautent une à une (voir IslandPill).
    val intro = remember { Animatable(0f) }
    LaunchedEffect(Unit) { intro.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }
    // Deux horloges légères partagées (lues seulement au dessin : pas de recomposition par image).
    val loop = rememberInfiniteTransition(label = "island")
    val bob = loop.animateFloat(0f, 6.2831855f, infiniteRepeatable(tween(3600, easing = LinearEasing)), label = "bob")

    val density = LocalDensity.current
    val dir = LocalLayoutDirection.current
    val safe = WindowInsets.safeDrawing
    // L'île s'étend derrière les barres système (comme les jeux) : on annule le safeDrawingPadding du parent
    // et on garde les insets pour placer l'en-tête et la carte.
    Box(
        modifier = Modifier
            .layout { measurable, constraints ->
                val t = safe.getTop(this); val b = safe.getBottom(this)
                val l = safe.getLeft(this, layoutDirection); val r = safe.getRight(this, layoutDirection)
                val p = measurable.measure(Constraints.fixed(constraints.maxWidth + l + r, constraints.maxHeight + t + b))
                layout(constraints.maxWidth, constraints.maxHeight) { p.place(-l, -t) }
            }
            .fillMaxSize()
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = constraints.maxWidth.toFloat()
            val h = constraints.maxHeight.toFloat()
            val topI = safe.getTop(density).toFloat()
            val botI = safe.getBottom(density).toFloat()
            val leftI = safe.getLeft(density, dir).toFloat()
            val rightI = safe.getRight(density, dir).toFloat()
            val landscape = w > h
            val px = density.density

            // ---- Géométrie ----
            val geo: IslandGeometry
            if (!landscape) {
                // L'île occupe tout l'écran sous l'en-tête : la bande utile (étiquettes du haut → pied du phare)
                // remplit la hauteur, limitée par la largeur utile (du jardin zen au lagon) ; la mer des bords est rognée.
                val head = 64f * px
                val space = h - botI - (topI + head)
                val s = maxOf(minOf(space / (CONTENT_BOTTOM - CONTENT_TOP), w / CONTENT_W), w / SRC_W)
                val left = (w / 2f - CONTENT_CX * s).coerceIn(w - SRC_W * s, 0f)
                val imgTop = topI + head + (space - (CONTENT_BOTTOM - CONTENT_TOP) * s) / 2f - CONTENT_TOP * s
                geo = IslandGeometry(
                    s, left, imgTop,
                    leftI + 6f * px, w - rightI - 6f * px,
                    (s / px / REF_SCALE).coerceIn(0.82f, 1.25f)
                )
            } else {
                val areaL = leftI
                val areaR = w - rightI
                val areaT = topI
                val areaB = h - botI
                // Paysage, étiquettes sur l'île (repli) : l'île est ajustée sur la hauteur, de la place des étiquettes
                // du haut (au-dessus des pointes les plus hautes) au pied du phare ; seule la mer peut être rognée.
                val head = 36f * px
                val sOn = minOf((areaB - areaT - head) / (LAND_BOTTOM - LAND_TOP), (areaR - areaL) / SRC_W)
                // Paysage, légende : les étiquettes quittent l'île pour deux colonnes dans la mer, de part et d'autre,
                // reliées à leur lieu par un trait. L'île n'a plus à leur réserver de place au-dessus d'elle : elle
                // grandit jusqu'à remplir la hauteur, et la mer des côtés n'est plus vide.
                val margin = 3f * px
                val sTall = (areaB - areaT - 2f * margin) / (CALLOUT_BOTTOM - CALLOUT_TOP)
                val scale = (sTall / px / REF_SCALE).coerceIn(0.95f, 1.12f)
                val colW = 132f * px * scale
                val s = minOf(sTall, (areaR - areaL - 2f * colW) / (CALLOUT_RIGHT - CALLOUT_LEFT))
                if (s > sOn * 1.08f) {
                    val left = (areaL + areaR) / 2f - SRC_W / 2f * s
                    val top = areaT + (areaB - areaT - (CALLOUT_BOTTOM - CALLOUT_TOP) * s) / 2f - CALLOUT_TOP * s
                    val ys = FloatArray(HOME) { top + PLACES[it].dotY * s }
                    val half = 17f * px * scale
                    val gap = 2f * half + 10f * px
                    // à gauche, sous l'en-tête (bouton retour et titre) ; à droite, dès le haut de la zone sûre
                    val headBottom = areaT + 58f * px
                    stackColumn(ys, HOME_PLACES.indices.filter { shown[it] && PLACES[it].side < 0 }, gap, headBottom + half, areaB - half - 4f * px)
                    stackColumn(ys, HOME_PLACES.indices.filter { shown[it] && PLACES[it].side > 0 }, gap, areaT + half + 6f * px, areaB - half - 4f * px)
                    geo = IslandGeometry(
                        s, left, top, areaL + 6f * px, areaR - 6f * px, scale,
                        ys, left + CALLOUT_LEFT * s, left + CALLOUT_RIGHT * s
                    )
                } else {
                    val contentTop = LAND_TOP * sOn - head
                    val contentH = LAND_BOTTOM * sOn - contentTop
                    geo = IslandGeometry(
                        sOn, areaL + (areaR - areaL - SRC_W * sOn) / 2f, areaT + (areaB - areaT - contentH) / 2f - contentTop,
                        areaL + 6f * px, areaR,
                        (sOn / px / REF_SCALE).coerceIn(0.72f, 1.2f)
                    )
                }
            }

            // ---- Mer + île ----
            val imgBottom = geo.imgTop + SRC_H * geo.s
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(SEA_TOP.shaded(tint), SEA_BOTTOM.shaded(tint)), startY = geo.imgTop, endY = imgBottom)
                )
            )
            Image(
                painter = painterResource(R.drawable.games_island),
                contentDescription = null,
                colorFilter = if (tint == Color.White) null else androidx.compose.ui.graphics.ColorFilter.tint(tint, BlendMode.Modulate),
                modifier = Modifier
                    .layout { m, c ->
                        val p = m.measure(Constraints.fixed((SRC_W * geo.s).roundToInt(), (SRC_H * geo.s).roundToInt()))
                        layout(c.maxWidth, c.maxHeight) { p.place(geo.imgLeft.roundToInt(), geo.imgTop.roundToInt()) }
                    }
                    .graphicsLayer {
                        alpha = if (away) 0f else intro.value
                        val z = 1.05f - 0.05f * intro.value
                        scaleX = z; scaleY = z
                        // bords fondus dans la mer (pas de raccord si l'écran est plus haut / plus large que l'image)
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .drawWithContent {
                        drawContent()
                        val f = 28f * px
                        drawRect(
                            Brush.verticalGradient(
                                0f to Color.Transparent, (f / size.height) to Color.Black,
                                (1f - f / size.height) to Color.Black, 1f to Color.Transparent
                            ),
                            blendMode = BlendMode.DstIn
                        )
                        if (landscape) drawRect(
                            Brush.horizontalGradient(
                                0f to Color.Transparent, (f / size.width) to Color.Black,
                                (1f - f / size.width) to Color.Black, 1f to Color.Transparent
                            ),
                            blendMode = BlendMode.DstIn
                        )
                    }
            )

            // la nuit, chaque lieu brille d'une lumière chaude
            if (day.lamp > 0.02f && !away) Canvas(Modifier.fillMaxSize()) {
                HOME_PLACES.forEachIndexed { i, pl ->
                    if (!shown[i]) return@forEachIndexed
                    val c = Offset(geo.x(pl.ringX), geo.y(pl.ringY)); val r = pl.ringR * geo.s * 1.15f
                    drawCircle(Brush.radialGradient(listOf(Color(1f, 0.72f, 0.34f, 0.5f * day.lamp * intro.value), Color(0x00FFB457)), c, r), r, c, blendMode = BlendMode.Plus)
                }
            }

            // Voile de mer sous la barre d'état et l'en-tête (sous les étiquettes : elles restent nettes). En légende,
            // l'île monte jusque sous la barre d'état : le voile s'arrête juste sous elle pour ne pas la délaver.
            Box(
                Modifier.fillMaxWidth().height(with(density) { (topI + (if (geo.labelY != null) 14f else 84f) * px).toDp() })
                    .background(Brush.verticalGradient(listOf(SEA_TOP.shaded(tint).copy(alpha = 0.92f), SEA_TOP.shaded(tint).copy(alpha = 0f))))
            )

            // ---- Toucher un repère sur l'île (pas seulement son étiquette) ----
            val geoState = rememberUpdatedState(geo)
            val tapState = rememberUpdatedState(tapPlace)
            val awayNow by rememberUpdatedState(away)
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    detectTapGestures { pos ->
                        if (awayNow) return@detectTapGestures
                        val g = geoState.value
                        var best = -1
                        var bestD = 1.15f
                        HOME_PLACES.forEachIndexed { i, pl ->
                            if (!shown[i]) return@forEachIndexed
                            val dx = (pos.x - g.x(pl.ringX)) / (pl.ringR * g.s)
                            val dy = (pos.y - g.y(pl.ringY)) / (pl.ringR * g.s * 0.8f)
                            val d = kotlin.math.sqrt(dx * dx + dy * dy)
                            if (d < bestD) { bestD = d; best = i }
                        }
                        if (best >= 0) tapState.value(best)
                    }
                }
            )

            // ---- Étiquettes ----
            if (!away) HOME_PLACES.forEachIndexed { i, pl ->
                if (!shown[i]) return@forEachIndexed
                val ly = geo.labelY
                if (ly != null && pl.side != 0) IslandPill(
                    place = pl, index = i, selected = i == selected,
                    tip = { Offset(geo.x(pl.dotX), geo.y(pl.dotY)) },
                    minX = geo.pillMinX, maxX = geo.pillMaxX, scale = geo.pillScale,
                    bob = bob, onClick = { tapPlace(i) },
                    side = pl.side, edgeX = if (pl.side < 0) geo.leftEdge else geo.rightEdge, labelCy = { ly[i] }
                ) else IslandPill(
                    place = pl, index = i, selected = i == selected,
                    tip = { Offset(geo.x(pl.tipX), geo.y(pl.tipY)) },
                    minX = geo.pillMinX, maxX = geo.pillMaxX,
                    // (posée sur l'île en légende : un peu plus petite que celles des colonnes, l'île reste lisible)
                    scale = if (ly != null) geo.pillScale * 0.85f else geo.pillScale,
                    bob = bob, onClick = { tapPlace(i) }
                )
            }

            // ---- l'autre île : ses jeux sur de grandes pastilles ; une flèche en bois mène de l'une à l'autre ----
            if (away) EastCards(PLACES.indices.filter { ISLE[it] == isle && shown[it] }, selected, Modifier.fillMaxSize().padding(
                start = with(density) { leftI.toDp() } + 16.dp, end = with(density) { rightI.toDp() } + 16.dp,
                top = with(density) { topI.toDp() } + 72.dp, bottom = with(density) { botI.toDp() } + 66.dp), tapPlace)
            for (dirX in intArrayOf(-1, 1)) stops.getOrNull(stops.indexOf(isle) + dirX)?.let { to -> androidx.compose.runtime.key(isle, dirX) {
                WoodArrow(
                    toRight = dirX > 0, icons = PLACES.indices.filter { ISLE[it] == to && shown[it] }.take(if (isle == 1) 2 else 3).map { PLACES[it].iconRes },
                    label = stringResource(ISLE_TITLES[to]), bob = bob,
                    modifier = Modifier.align(if (dirX < 0) Alignment.BottomStart else Alignment.BottomEnd)
                        .padding(start = with(density) { leftI.toDp() } + 8.dp, end = with(density) { rightI.toDp() } + 8.dp, bottom = with(density) { botI.toDp() } + 10.dp)
                ) { isle = to }
            } }

            // ---- En-tête : bouton retour, titre ----
            val dp = { v: Float -> with(density) { v.toDp() } }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = dp(leftI) + 6.dp, top = dp(topI) + 4.dp)
            ) {
                BackButton(onBack = onBack)
                androidx.compose.runtime.key(isle) { IslandTitle(title = ISLE_TITLES[isle]) }
            }

        }
    }
}

// ---------------------------------------------------------------------------------------------------------------
// L'île aux jeux en 3D : la même île, en vraie 3D animée (voir ui/island). Les étiquettes restent celles de Compose ; elles
// suivent la projection de leur lieu à chaque image. Toucher l'île vise le lieu (rayon jusqu'au sol), il rebondit,
// étincelle, puis le jeu s'ouvre. Une montgolfière posée en bas de l'écran sert de manette : la tirer fait tourner l'île
// autour de son centre (gauche / droite) et monter ou descendre le regard (haut / bas). Le décor réagit au doigt.
// ---------------------------------------------------------------------------------------------------------------

/** [stackColumn] sans allocation (appelée à chaque image) : [order] sert de tableau de travail ; [n] premiers de [idx]. */
private fun stackColumnInPlace(ys: FloatArray, idx: IntArray, n: Int, order: IntArray, gap: Float, minY: Float, maxY: Float) {
    for (k in 0 until n) order[k] = idx[k]
    for (a in 1 until n) { var b = a; while (b > 0 && ys[order[b - 1]] > ys[order[b]]) { val s = order[b]; order[b] = order[b - 1]; order[b - 1] = s; b-- } }
    var prev = Float.NEGATIVE_INFINITY
    for (k in 0 until n) { val i = order[k]; ys[i] = maxOf(ys[i], minY, prev + gap); prev = ys[i] }
    var next = Float.POSITIVE_INFINITY
    for (k in n - 1 downTo 0) { val i = order[k]; ys[i] = minOf(ys[i], maxY, next - gap); next = ys[i] }
}

/**
 * Manette « montgolfière » : décalage du doigt (pixels), position affichée du ballon (ressort au lâcher), vitesses de
 * rotation (degrés/s) avec accélération et inertie, brûleur, retour au point de vue d'origine (double tape).
 */
private class IslandOrbit {
    var dragging = false
    var rawX = 0f; var rawY = 0f
    var offX = 0f; var offY = 0f; var velX = 0f; var velY = 0f
    // (chaque retour sur l'île repart de la vue d'origine : le point de vue n'est pas gardé)
    var yaw = 0f
    var pitch = com.goodbrainrot.app.ui.island.IslandCam.PITCH
    var yawVel = 0f; var pitchVel = 0f
    var burn = 0f; var puffAt = 0L
    var resetAt = 0L; var resetYaw = 0f; var resetPitch = 0f
    var last = 0L

    /** Avance d'une image ([now] en ms) ; [radius] : course maximale du ballon (pixels). */
    fun step(now: Long, radius: Float) {
        val dt = if (last == 0L) 0.016f else ((now - last) / 1000f).coerceIn(0f, 0.05f)
        last = now
        if (dragging) {
            // course élastique : le ballon suit le doigt puis résiste au bord
            val len = kotlin.math.sqrt(rawX * rawX + rawY * rawY)
            val k = if (len > 1e-3f) radius * kotlin.math.tanh(len / radius) / len else 0f
            offX = rawX * k; offY = rawY * k; velX = 0f; velY = 0f
        } else {
            // retour au repos : ressort un peu rebondissant
            val ks = 130f; val c = 2f * 0.55f * kotlin.math.sqrt(ks)
            velX += (-ks * offX - c * velX) * dt; velY += (-ks * offY - c * velY) * dt
            offX += velX * dt; offY += velY * dt
        }
        val vx = offX / radius; val vy = offY / radius
        fun shape(v: Float): Float {
            val a = ((kotlin.math.abs(v) - 0.1f) / 0.85f).coerceIn(0f, 1f)
            return kotlin.math.sign(v) * a.toDouble().pow(1.35).toFloat()
        }
        val tYaw = if (dragging) -shape(vx) * 90f else 0f
        val tPitch = if (dragging) -shape(vy) * 50f else 0f
        val tau = if (dragging) 0.16f else 0.5f
        val f = 1f - kotlin.math.exp(-dt / tau)
        yawVel += (tYaw - yawVel) * f; pitchVel += (tPitch - pitchVel) * f
        if (resetAt != 0L) {
            val u = ((now - resetAt) / 850f).coerceIn(0f, 1f)
            val e = u * u * (3f - 2f * u)
            yaw = resetYaw * (1f - e)
            pitch = resetPitch + (com.goodbrainrot.app.ui.island.IslandCam.PITCH - resetPitch) * e
            yawVel = 0f; pitchVel = 0f
            if (u >= 1f) resetAt = 0L
        } else {
            yaw += yawVel * dt; pitch += pitchVel * dt
        }
        val pMin = com.goodbrainrot.app.ui.island.IslandCam.PITCH_MIN; val pMax = com.goodbrainrot.app.ui.island.IslandCam.PITCH_MAX
        if (pitch < pMin) { pitch = pMin; if (pitchVel < 0f) pitchVel = 0f }
        if (pitch > pMax) { pitch = pMax; if (pitchVel > 0f) pitchVel = 0f }
        if (yaw > 180f) yaw -= 360f
        if (yaw < -180f) yaw += 360f
        // brûleur : flamme pendant qu'on tire, petite bouffée à la tape
        val mag = kotlin.math.sqrt(vx * vx + vy * vy)
        var tb = if (dragging && mag > 0.15f) 0.55f + 0.45f * kotlin.math.min(1f, mag) else 0f
        if (puffAt != 0L && now - puffAt < 380L) tb = maxOf(tb, 1f)
        burn += (tb - burn) * (1f - kotlin.math.exp(-dt / (if (tb > burn) 0.06f else 0.35f)))
    }

    fun startReset(now: Long) {
        var y = yaw % 360f; if (y > 180f) y -= 360f; if (y < -180f) y += 360f
        resetYaw = y; resetPitch = pitch; resetAt = now
    }
}

private fun distToSegment(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
    val dx = bx - ax; val dy = by - ay
    val l2 = dx * dx + dy * dy
    val t = if (l2 < 1e-6f) 0f else (((px - ax) * dx + (py - ay) * dy) / l2).coerceIn(0f, 1f)
    val qx = ax + dx * t - px; val qy = ay + dy * t - py
    return kotlin.math.sqrt(qx * qx + qy * qy)
}

/** Sons du décor touché (sons déjà présents dans l'appli, volume de décor) ; les rebonds suivent l'animation. */
private fun decorSound(scope: kotlinx.coroutines.CoroutineScope, kind: Int, inst: Int) {
    val fn = com.goodbrainrot.app.ui.island.IslandFun
    val sfx = com.goodbrainrot.app.audio.Sfx
    fun later(ms: Long, block: () -> Unit) { scope.launch { kotlinx.coroutines.delay(ms); block() } }
    val v = 1 + kotlin.random.Random.nextInt(4)
    val r = 0.95f + kotlin.random.Random.nextFloat() * 0.1f
    when (kind) {
        fn.K_PALM -> {
            sfx.play("gt_leaf", 0.45f, r)
            val hit = (fn.cocoFirstHit(inst) * 1000f).toLong()
            later(hit) { sfx.play("gz_bamboo", 0.42f, 1.15f) }
            later(hit + 260L) { sfx.play("gz_bamboo", 0.22f, 1.35f) }
        }
        fn.K_TREE -> sfx.play("gt_leaf_" + (2 + kotlin.random.Random.nextInt(4)), 0.45f, r)
        fn.K_SPY -> { sfx.play("gz_swish", 0.3f, 0.8f); later(1500L) { sfx.play("mn_games_$v", 0.45f, 1f) } }
        fn.K_SOCK -> { sfx.play("gz_swish_3", 0.4f, 0.75f); later(520L) { sfx.play("gz_swish_2", 0.3f, 0.85f) } }
        fn.K_GULL -> {
            sfx.play("mn_listen_$v", 0.4f, r)
            later(140L) { sfx.play("gz_swish", 0.25f, 1.2f) }
            later(3050L) { sfx.play("mn_listen_" + (1 + (v % 4)), 0.28f, 1.05f) }
        }
        fn.K_CRAB -> { for (k in 0 until 3) later(820L + k * 230L) { sfx.play("gt_clip", 0.3f, 1.35f + k * 0.08f) } }
        fn.K_MOUND -> sfx.play("mn_create_$v", 0.55f, r)
        fn.K_PEBBLE -> { sfx.play("mn_home_$v", 0.45f, r * 1.1f); later(500L) { sfx.play("gz_bamboo_2", 0.22f, 1.6f) } }
    }
}

/** Sons du décor de l'île aux merveilles : les mêmes que ceux des autres îles, jamais de nouveaux. */
private fun wonderSound(scope: kotlinx.coroutines.CoroutineScope, kind: Int, inst: Int) {
    val o = com.goodbrainrot.app.ui.island.WonderWorld; val sfx = com.goodbrainrot.app.audio.Sfx
    fun later(ms: Long, block: () -> Unit) { scope.launch { kotlinx.coroutines.delay(ms); block() } }
    val v = 1 + kotlin.random.Random.nextInt(4); val r = 0.95f + kotlin.random.Random.nextFloat() * 0.1f
    when (kind) {
        o.K_ORRERY -> { sfx.play("gz_swish", 0.35f, 0.75f); for (k in 0 until 3) later(160L + 190L * k) { sfx.play("mn_games_" + (1 + (v + k) % 4), 0.38f, 0.95f + 0.08f * k) } }
        o.K_SHROOM -> { sfx.play("mn_create_$v", 0.5f, r + 0.08f * inst); later(260L) { sfx.play("gz_swish_2", 0.18f, 1.3f) } }
        o.K_CRYSTAL -> { sfx.play("mn_home_$v", 0.45f, r * 1.1f); later(170L) { sfx.play("mn_home_" + (1 + v % 4), 0.3f, 1.3f) } }
        o.K_TURTLE -> { sfx.play("vv_splash", 0.3f, 1.2f); later(1550L) { sfx.play("vv_splash", 0.24f, 1.35f) } }
    }
}

@Composable
private fun GamesIsland3D(onOpenActivity: (String) -> Unit, onBack: () -> Unit, onFail: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val sync = remember { com.goodbrainrot.app.ui.island.IslandSync() }
    val renderer = remember { com.goodbrainrot.app.ui.island.IslandRenderer(sync) }
    val glView = remember { com.goodbrainrot.app.ui.island.IslandGlView(context, renderer) }
    // la vue GL suit le cycle de vie : rien ne tourne quand l'écran n'est pas visible
    androidx.compose.runtime.DisposableEffect(glView) { onDispose { glView.onPause() } }
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner, glView) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            when (e) {
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> glView.onPause()
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> glView.onResume()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }
    // shader refusé ou scène impossible : retour à l'illustration 2D
    val failNow by rememberUpdatedState(onFail)
    LaunchedEffect(renderer) {
        while (true) {
            kotlinx.coroutines.delay(200)
            if (renderer.failed || sync.failed) { failNow(); break }
        }
    }

    var selected by remember { mutableStateOf(-1) }
    val shown = rememberOpenPlaces()
    // une île n'existe que si l'un de ses jeux convient au profil ; on revient sur la bonne en sortant d'un jeu
    fun maskOf(k: Int): Int { var m = 0; for (i in PLACES.indices) if (shown[i] && ISLE[i] == k) m = m or (1 shl SLOTS[i]); return m }
    val wonderMask = remember(shown) { maskOf(2) }
    val eastMask = remember(shown) { maskOf(1).let { if (it != 0 && wonderMask != 0) it or com.goodbrainrot.app.ui.island.EastWorld.LINK else it } }
    val trip = remember { IslandTrip(lastIsle(shown).toFloat()).also { sync.trip = it.pos; sync.day.mood = (it.pos - 1f).coerceIn(0f, 1f) } }
    trip.east = eastMask != 0; trip.wonder = wonderMask != 0
    sync.eastMask = eastMask; sync.wonderMask = wonderMask
    val islands = eastMask or wonderMask != 0
    LaunchedEffect(eastMask, wonderMask) { if (!trip.exists(trip.goal.roundToInt())) trip.go(0f, android.os.SystemClock.uptimeMillis()) }
    /** L'île dont on voit les étiquettes : 0, 1, 2, ou -1 pendant le voyage. */
    var here by remember { mutableStateOf(trip.isle) }
    // (le nombre d'îles prêtes : on ne part que vers une île dessinée)
    var readyBits by remember { mutableStateOf(0) }
    fun ready(k: Int) = k == 0 || readyBits and (1 shl k) != 0
    /** L'île voisine, à gauche (-1) ou à droite (1) de [k] : -1 s'il n'y en a pas, ou si elle n'est pas prête. */
    fun beside(k: Int, dir: Int) = trip.beside(k, dir).let { if (it >= 0 && ready(it)) it else -1 }
    fun seen(i: Int) = shown[i] && ISLE[i] == trip.isle
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val tapPlace: (Int) -> Unit = { i ->
        if (selected < 0) {
            selected = i
            val at = android.os.SystemClock.uptimeMillis()
            when (ISLE[i]) { 0 -> { sync.tapAt = at; sync.tapPlace = i }; 1 -> { sync.eastTap = SLOTS[i]; sync.eastTapAt = at }; else -> { sync.wonderTap = SLOTS[i]; sync.wonderTapAt = at } }
            if (PLACES[i].route == Routes.JELLY) for (k in com.goodbrainrot.app.ui.island.IslandFun.MOUNDS.indices)
                sync.decorAt[com.goodbrainrot.app.ui.island.IslandFun.FIRST_MOUND + k] = sync.tapAt
            // le lieu rebondit et étincelle, puis le jeu s'ouvre
            scope.launch {
                kotlinx.coroutines.delay(230)
                GamesIslandMemory.lastRoute = PLACES[i].route
                onOpenActivity(PLACES[i].route)
                kotlinx.coroutines.delay(900)
                selected = -1
            }
        }
    }
    val tapState = rememberUpdatedState(tapPlace)
    val sail: (Float) -> Unit = { to ->
        if (selected < 0) { trip.go(to, android.os.SystemClock.uptimeMillis()); com.goodbrainrot.app.Haptics.tap(context); com.goodbrainrot.app.audio.Sfx.play("gz_swish", 0.35f, 0.8f) }
    }
    val sailNow by rememberUpdatedState(sail)
    val orbit = remember { IslandOrbit() }
    com.goodbrainrot.app.ui.fx.UseTilt()

    // l'heure du téléphone donne la lumière de l'île (voir IslandDay) ; elle change si lentement qu'on la relit de temps en temps
    val day = sync.day
    val hourTick = rememberIslandHour(day)
    val dark = remember(hourTick) { day.lamp > 0.6f }
    DarkEdges(dark)

    // Horloge d'image : les étiquettes relisent la projection de leur lieu à chaque image (mise en page seulement).
    val tick = remember { mutableStateOf(0L) }
    var introDone by remember { mutableStateOf(false) }
    var mistGone by remember { mutableStateOf(false) }
    val loop = rememberInfiniteTransition(label = "island3d")
    val bob = loop.animateFloat(0f, 6.2831855f, infiniteRepeatable(tween(3600, easing = LinearEasing)), label = "bob")

    val density = LocalDensity.current
    val dir = LocalLayoutDirection.current
    val safe = WindowInsets.safeDrawing
    // ordre de dessin des étiquettes (de la plus lointaine à la plus proche) et colonne de chacune en légende (paysage)
    val pillOrder = remember { mutableStateOf(IntArray(PLACES.size) { it }) }
    val sides = remember { IntArray(PLACES.size) { PLACES[it].side } }
    val sidesVer = remember { mutableStateOf(0) }
    Box(
        modifier = Modifier
            .layout { measurable, constraints ->
                val t = safe.getTop(this); val b = safe.getBottom(this)
                val l = safe.getLeft(this, layoutDirection); val r = safe.getRight(this, layoutDirection)
                val p = measurable.measure(Constraints.fixed(constraints.maxWidth + l + r, constraints.maxHeight + t + b))
                layout(constraints.maxWidth, constraints.maxHeight) { p.place(-l, -t) }
            }
            .fillMaxSize()
            .background(remember(hourTick) { day.color(com.goodbrainrot.app.ui.island.IslandDay.SEA) })
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().pointerInput(Unit) {
            // glisser de côté, même en partant d'une étiquette ou de la flèche : on passe d'une île à l'autre
            // (la montgolfière garde son geste à elle)
            // (jamais relancé en route : un doigt posé pendant qu'une île se prépare resterait « tenu », et les lieux ne répondraient plus)
            var sum = 0f; var held = false
            detectHorizontalDragGestures(
                onDragStart = { sum = 0f; held = selected < 0 && readyBits != 0 && sync.intro(android.os.SystemClock.uptimeMillis()) >= 1f; if (held) trip.grab { a, b -> beside(a, b) } },
                onDragEnd = { if (held && trip.release(android.os.SystemClock.uptimeMillis())) com.goodbrainrot.app.audio.Sfx.play("gz_swish", 0.35f, 0.8f) },
                onDragCancel = { if (held) trip.release(android.os.SystemClock.uptimeMillis()) }
            ) { c, dx -> c.consume(); sum += dx; if (held) trip.pull(-sum / size.width * 0.75f) }
        }) {
            val w = constraints.maxWidth.toFloat()
            val h = constraints.maxHeight.toFloat()
            val topI = safe.getTop(density).toFloat()
            val botI = safe.getBottom(density).toFloat()
            val leftI = safe.getLeft(density, dir).toFloat()
            val rightI = safe.getRight(density, dir).toFloat()
            val landscape = w > h
            val px = density.density

            // ---- zone où cadrer l'île, géométrie des étiquettes ----
            val reg = FloatArray(4)
            val pillScale: Float; val pillMinX: Float; val pillMaxX: Float
            var leftEdge = 0f; var rightEdge = 0f
            val areaT = topI; val areaB = h - botI
            if (!landscape) {
                pillScale = (w / px / CONTENT_W / REF_SCALE).coerceIn(0.82f, 1.25f) * (if (w / px < 380f) 0.92f else 1f)   // petit téléphone : deux noms tiennent côte à côte
                reg[0] = leftI + 2f * px; reg[1] = topI + 82f * px; reg[2] = w - rightI - 2f * px; reg[3] = h - botI - 2f * px
                pillMinX = leftI + 6f * px; pillMaxX = w - rightI - 6f * px
            } else {
                val areaL = leftI; val areaR = w - rightI
                pillScale = ((areaB - areaT) / px / 397f).coerceIn(0.95f, 1.12f)
                val colW = 132f * px * pillScale
                reg[0] = areaL + colW; reg[1] = areaT + 4f * px; reg[2] = areaR - colW; reg[3] = areaB - 4f * px
                // colonnes au plus près de l'île (cadrée sur la hauteur, plus étroite que la zone) : traits courts
                val isl = 0.43f * (reg[3] - reg[1]); val cx = (reg[0] + reg[2]) * 0.5f
                // (les îles voisines sont cadrées un peu plus à droite, pour que l'enseigne ne cache pas leur nord : voir FIT_LANDSCAPE)
                val slide = if (here > 0) com.goodbrainrot.app.ui.island.EastWorld.SLIDE * 0.0955f * (reg[3] - reg[1]) else 0f
                leftEdge = maxOf(reg[0], cx - isl - 14f * px) + slide; rightEdge = minOf(reg[2], cx + isl + 14f * px) + slide
                pillMinX = areaL + 6f * px; pillMaxX = areaR - 6f * px
            }
            // montgolfière : en bas au milieu (portrait), en bas à droite dans la mer libre (paysage), au-dessus de la barre de gestes
            val balloonH = (if (landscape) 80f else 92f) * px
            val balloonX = if (landscape) w - rightI - 64f * px else w / 2f
            val balloonY = h - botI - (if (landscape) 10f else 12f) * px - balloonH / 2f
            val touch = 112f * px
            val stickR = 44f * px
            val labelPadPx = (30f * pillScale + 7f * pillScale + 4f) * px
            val reservePx = if (landscape) 0f else balloonH + 18f * px
            androidx.compose.runtime.SideEffect {
                sync.region = floatArrayOf(reg[0] / w, reg[1] / h, reg[2] / w, reg[3] / h)
                sync.landscape = landscape
                sync.labelPad = labelPadPx / h
                sync.reserve = reservePx / h
                sync.bX = balloonX / w; sync.bY = balloonY / h; sync.bH = balloonH / h
                sync.balloonOn = true
            }

            // ---- projection des lieux (une fois par image, partagée par les étiquettes et le toucher) ----
            val cam = remember { com.goodbrainrot.app.ui.island.IslandCam() }
            val proj = remember { FloatArray(PLACES.size * 4) }
            val aims = remember { FloatArray(PLACES.size * 4) }
            val depth = remember { FloatArray(PLACES.size) }
            // (les deux dernières cases sont pour les flèches en bois, à gauche et à droite, rangées avec les étiquettes en paysage)
            val arrow = PLACES.size
            val labelYs = remember { FloatArray(PLACES.size + 2) }
            val order = remember { IntArray(PLACES.size + 2) }
            val colL = remember { IntArray(PLACES.size + 2) }; val colR = remember { IntArray(PLACES.size + 2) }
            val shore = remember { FloatArray(2) }
            // étiquettes posées sur l'île : taille mesurée, soulèvement voulu et affiché (pour ne jamais se recouvrir)
            val pillSize = remember { FloatArray(PLACES.size * 2) }
            val liftT = remember { FloatArray(PLACES.size) }; val liftS = remember { FloatArray(PLACES.size) }
            val placed = remember { FloatArray(PLACES.size * 4) }
            val near = remember { IntArray(PLACES.size) }
            val onIslandScale = if (landscape) pillScale * 0.85f else pillScale
            val ptrHpx = 7f * px * onIslandScale
            val topLimit = topI + (if (landscape) 62f else 66f) * px
            val last = remember { LongArray(1) }
            androidx.compose.runtime.SideEffect { last[0] = -1L }
            val half = 17f * px * pillScale
            val gap = 2f * half + 10f * px
            val islTop = remember { FloatArray(1) }
            val anchors: () -> FloatArray = {
                val now = tick.value
                if (last[0] != now) {
                    last[0] = now
                    cam.update(w, h, reg, landscape, (now - sync.t0) / 1000f, sync.intro(now), sync.yaw, sync.pitch, labelPadPx / h, reservePx / h, sync.tiltX, sync.tiltY, sync.trip)
                    for (i in PLACES.indices) {
                        val p = spot(i)
                        cam.project(p.tip[0], p.tip[1], p.tip[2], w, h, proj, i * 4, upright = true)
                        depth[i] = cam.lastW
                        cam.project(p.dot[0], p.dot[1], p.dot[2], w, h, proj, i * 4 + 2, upright = true)
                        // la pointe et le trait, eux, suivent leur lieu quand on penche le téléphone
                        cam.project(p.tip[0], p.tip[1], p.tip[2], w, h, aims, i * 4)
                        cam.project(p.dot[0], p.dot[1], p.dot[2], w, h, aims, i * 4 + 2)
                    }
                    if (landscape) {
                        for (i in PLACES.indices) labelYs[i] = proj[i * 4 + 3]
                        var nl = 0; var nr = 0
                        for (i in PLACES.indices) { if (!seen(i)) continue; if (sides[i] < 0) colL[nl++] = i else if (sides[i] > 0) colR[nr++] = i }
                        // chaque flèche se range à la hauteur du pont ou du gué où l'on part
                        val e = com.goodbrainrot.app.ui.island.EastWorld; val o = com.goodbrainrot.app.ui.island.WonderWorld; val k = trip.isle
                        if (trip.beside(k, -1) >= 0) {
                            if (k == 2) cam.project(o.X + o.LK_X1, 0.5f, o.Z + o.LK_Z1, w, h, shore, 0, upright = true) else cam.project(e.X + e.BR_X1, 0.5f, e.Z + e.BR_Z, w, h, shore, 0, upright = true)
                            labelYs[arrow] = shore[1]; colL[nl++] = arrow
                        }
                        if (trip.beside(k, 1) >= 0) {
                            if (k == 1) cam.project(o.X + o.LK_X0, 0.5f, o.Z + o.LK_Z0, w, h, shore, 0, upright = true) else cam.project(e.X + e.BR_X0, 0.5f, e.Z + e.BR_Z, w, h, shore, 0, upright = true)
                            labelYs[arrow + 1] = shore[1]; colR[nr++] = arrow + 1
                        }
                        // (un peu plus d'air autour des flèches, s'il y a la place)
                        fun air(n: Int, y0: Float, y1: Float) = if (k == 0 || n < 2) gap else (gap + 9f * px).coerceAtMost(maxOf(gap, (y1 - y0) / (n - 1)))
                        stackColumnInPlace(labelYs, colL, nl, order, air(nl, areaT + 98f * px + half, areaB - half - 4f * px), areaT + (if (k > 0) (if (w / px < 720f) 76f else 98f) else 58f) * px + half, areaB - half - 4f * px)
                        // (loin de la première île, une étiquette qui atteindrait la montgolfière s'arrête au-dessus de sa zone de toucher)
                        val clear = k > 0 && rightEdge + 180f * px * pillScale > balloonX - 56f * px
                        val low = if (clear) balloonY - 56f * px - half else areaB - half - 4f * px
                        stackColumnInPlace(labelYs, colR, nr, order, air(nr, areaT + half + 6f * px, low), areaT + half + 6f * px, low)
                    }
                    // étiquettes posées sur l'île : de la plus proche à la plus lointaine, chacune monte au-dessus de celles
                    // déjà placées qu'elle recouvrirait ; le soulèvement affiché suit en douceur
                    for (i in PLACES.indices) near[i] = i
                    for (a in 1 until PLACES.size) { var b = a; while (b > 0 && depth[near[b - 1]] > depth[near[b]]) { val s = near[b]; near[b] = near[b - 1]; near[b - 1] = s; b-- } }
                    // debout, celles que l'enseigne retient passent d'abord : elles ne peuvent pas monter, les autres s'écartent
                    if (!landscape) { var top = 0; for (o in PLACES.indices) { val i = near[o]; if (proj[i * 4 + 1] - ptrHpx - pillSize[i * 2 + 1] < topLimit) { for (b in o downTo top + 1) near[b] = near[b - 1]; near[top++] = i } } }
                    var np = 0
                    val gapPx = 3f * px
                    for (o in PLACES.indices) {
                        val i = near[o]
                        liftT[i] = 0f
                        if (!seen(i)) continue
                        if (landscape && sides[i] != 0) continue
                        val pw = pillSize[i * 2]; val ph = pillSize[i * 2 + 1]
                        if (pw <= 0f) continue
                        val x0 = (proj[i * 4] - pw / 2f).coerceIn(pillMinX, (pillMaxX - pw).coerceAtLeast(pillMinX)); val x1 = x0 + pw
                        val base = proj[i * 4 + 1] - ptrHpx
                        var bottom = base
                        for (pass in 0 until 5) {
                            var moved = false
                            for (q in 0 until np) {
                                val qx0 = placed[q * 4]; val qy0 = placed[q * 4 + 1]; val qx1 = placed[q * 4 + 2]; val qy1 = placed[q * 4 + 3]
                                if (x0 < qx1 + gapPx && x1 > qx0 - gapPx && bottom - ph < qy1 + gapPx && bottom > qy0 - gapPx) { bottom = qy0 - gapPx; moved = true }
                            }
                            if (!moved) break
                        }
                        bottom = maxOf(bottom, topLimit + ph).let { if (landscape) it.coerceAtMost(base) else it }
                        // plus de place sous l'enseigne : elle passe juste sous celles qu'elle recouvrirait (celles d'en bas ne comptent pas)
                        var down = bottom
                        for (pass in 0 until 5) {
                            var moved = false
                            for (q in 0 until np) {
                                val qy1 = placed[q * 4 + 3]; if (placed[q * 4 + 1] > base - ph * 0.5f) continue
                                if (x0 < placed[q * 4 + 2] + gapPx && x1 > placed[q * 4] - gapPx && down - ph < qy1 && down > placed[q * 4 + 1]) { down = qy1 + px + ph; moved = true }
                            }
                            if (!moved) break
                        }
                        if (down - base < ph * 1.3f) bottom = down
                        liftT[i] = base - bottom
                        placed[np * 4] = x0; placed[np * 4 + 1] = bottom - ph; placed[np * 4 + 2] = x1; placed[np * 4 + 3] = bottom
                        np++
                    }
                    for (i in PLACES.indices) liftS[i] += (liftT[i] - liftS[i]) * 0.22f
                    islTop[0] = cam.islandTop(w, h)
                }
                proj
            }

            // horloge d'image : manette, point de vue, ordre des étiquettes, colonnes de la légende
            val sortBuf = remember { IntArray(PLACES.size) }
            LaunchedEffect(landscape, w, h, eastMask, wonderMask) {
                // (calculé DANS l'image : les étiquettes se posent à l'instant où la scène 3D dessine)
                while (true) androidx.compose.runtime.withFrameMillis {
                    val now = android.os.SystemClock.uptimeMillis()
                    orbit.step(now, stickR); trip.step(now)
                    sync.trip = if (islands) trip.pos else 0f
                    day.mood = (trip.pos - 1f).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
                    val bits = (if (sync.eastReady) 2 else 0) or (if (sync.wonderReady) 4 else 0)
                    if (bits != readyBits) readyBits = bits
                    val at = if (trip.still || kotlin.math.abs(trip.pos - trip.goal) < 0.015f) trip.isle else -1
                    if (at != here) here = at
                    sync.tiltX = com.goodbrainrot.app.ui.fx.Tilt.x.floatValue; sync.tiltY = com.goodbrainrot.app.ui.fx.Tilt.y.floatValue
                    sync.yaw = orbit.yaw; sync.pitch = orbit.pitch
                    // (vers le bas, le ballon ne descend que de 3 dp : la nacelle reste au-dessus de la barre de gestes)
                    sync.bDx = orbit.offX / h; sync.bDy = (if (orbit.offY > 0f) minOf(orbit.offY * 0.3f, 3f * px) else orbit.offY) / h
                    sync.bRoll = -16f * orbit.offX / stickR; sync.bTilt = 9f * orbit.offY / stickR
                    sync.bBurn = orbit.burn; sync.dragging = orbit.dragging
                    tick.value = now
                    if (!introDone && sync.readyAt != 0L && sync.intro(now) >= 0.72f) introDone = true
                    if (!mistGone && sync.readyAt != 0L && sync.intro(now) >= 1f) mistGone = true
                    if (sync.readyAt == 0L) return@withFrameMillis
                    anchors()
                    // de l'arrière vers l'avant
                    for (i in PLACES.indices) sortBuf[i] = i
                    for (a in 1 until PLACES.size) { var b = a; while (b > 0 && depth[sortBuf[b - 1]] < depth[sortBuf[b]]) { val s = sortBuf[b]; sortBuf[b] = sortBuf[b - 1]; sortBuf[b - 1] = s; b-- } }
                    if (!sortBuf.contentEquals(pillOrder.value)) pillOrder.value = sortBuf.copyOf()
                    if (landscape) {
                        var changed = false
                        val cx = (reg[0] + reg[2]) * 0.5f; val hyst = 0.05f * w
                        for (i in PLACES.indices) {
                            if (PLACES[i].side == 0) continue
                            val x = proj[i * 4 + 2]
                            val ns = if (x < cx - hyst) -1 else if (x > cx + hyst) 1 else sides[i]
                            if (ns != sides[i]) { sides[i] = ns; changed = true }
                        }
                        if (changed) { sidesVer.value++; last[0] = -1L }
                    }
                }
            }

            AndroidView(factory = { glView.also { it.onResume() } }, modifier = Modifier.fillMaxSize())

            // Ciel lointain : quand le regard descend et que l'île laisse du vide en haut, un horizon brumeux (ciel pâle,
            // brume qui se fond dans la mer, petits nuages qui glissent quand on tourne) remplit cet espace.
            val sky = com.goodbrainrot.app.ui.island.IslandDay
            // (la mer de l'île aux merveilles est bleue, jusque sous l'enseigne)
            val seaTop by androidx.compose.animation.animateColorAsState(if (here == 2 || (here < 0 && trip.goal > 1.5f)) Color(0xFF5B97D2) else SEA_TOP, androidx.compose.animation.core.tween(700), label = "seaTop")
            val skyBrush = remember(hourTick, here) { Brush.verticalGradient(listOf(day.color(sky.TOP), day.color(sky.MID), day.color(sky.HAZE)), 0f, 1000f) }
            val hazeBrush = remember(hourTick, here) {
                val tint = day.shade()
                fun c(argb: Long, k: Float): Color { val q = Color(argb); val z = day.color(sky.HAZE); return Color(z.red * (1f - k) + q.red * tint.red * k, z.green * (1f - k) + q.green * tint.green * k, z.blue * (1f - k) + q.blue * tint.blue * k, q.alpha) }
                Brush.verticalGradient(listOf(c(0xF2E9F7F3, 0f), c(0x99D2F0F0, 0.6f), c(0x00BDE8EC, 1f)), 0f, 1000f)
            }
            val cloudCol = remember(hourTick, here) { androidx.compose.ui.graphics.lerp(Color.White, day.color(sky.MID), (day.lamp * 0.75f + day.sun * 0.25f).coerceAtMost(1f)) }
            val skyK = remember { FloatArray(1) }
            Box(
                Modifier.fillMaxSize().drawBehind {
                    val tk = tick.value
                    val top = islTop[0]
                    val empty = top - (topI + 70f * px)
                    val u = ((empty - 0.05f * h) / (0.16f * h)).coerceIn(0f, 1f)
                    skyK[0] += (u * u * (3f - 2f * u) - skyK[0]) * 0.12f
                    val k = skyK[0]
                    if (k < 0.01f) return@drawBehind
                    val hy = maxOf(topI + 36f * px, top * 0.42f)
                    val fadeEnd = hy + (top - hy) * 0.8f
                    scale(1f, hy / 1000f, pivot = Offset.Zero) { drawRect(skyBrush, size = Size(size.width, 1000f), alpha = k) }
                    translate(0f, hy) {
                        scale(1f, (fadeEnd - hy).coerceAtLeast(1f) / 1000f, pivot = Offset.Zero) { drawRect(hazeBrush, size = Size(size.width, 1000f), alpha = k) }
                    }
                    // nuages lointains posés sur l'horizon : ils défilent avec la rotation de l'île
                    val yawF = sync.yaw / 360f
                    nightSky(day, yawF + sync.tiltX * 0.012f, hy, k, (tk - sync.t0) / 1000f, px)
                    for (c in 0 until 6) {
                        var fx = (c * 0.29f + 0.07f + yawF * 1.6f + sync.tiltX * 0.03f) % 1.45f
                        if (fx < 0f) fx += 1.45f
                        val cx = (fx - 0.2f) * size.width
                        val sc = (0.75f + 0.35f * ((c * 37) % 5) / 4f) * px
                        val cy = hy - (4f + (c % 3) * 5f) * px
                        val a = 0.75f * k
                        drawOval(cloudCol.copy(alpha = a), Offset(cx - 34f * sc, cy - 7f * sc), Size(68f * sc, 16f * sc))
                        drawOval(cloudCol.copy(alpha = a), Offset(cx - 18f * sc, cy - 17f * sc), Size(30f * sc, 22f * sc))
                        drawOval(cloudCol.copy(alpha = a), Offset(cx + 2f * sc, cy - 13f * sc), Size(24f * sc, 17f * sc))
                    }
                }
            )

            // Voile de mer sous la barre d'état (les icônes système restent lisibles).
            Box(
                Modifier.fillMaxWidth().height(with(density) { (topI + 18f * px).toDp() })
                    .background(remember(hourTick, seaTop) { (if (dark) day.color(sky.TOP) else seaTop).let { Brush.verticalGradient(listOf(it.copy(alpha = 0.55f), it.copy(alpha = 0f))) } })
            )

            // Nuages qui flottent sur la mer tant que l'île se prépare, puis s'écartent pour la découvrir.
            if (!mistGone) com.goodbrainrot.app.ui.island.IslandMist(reveal = { sync.intro(tick.value) }, time = { (tick.value - sync.t0) / 1000f }, tint = remember(hourTick) { day.shade(0.8f) })

            // ---- toucher : un lieu de l'île (rayon jusqu'au sol), sinon le décor, sinon la mer (dauphin) ; ou passer l'entrée ----
            val hit = remember { FloatArray(2) }
            val sp = remember { FloatArray(6) }
            Box(
                Modifier.fillMaxSize().pointerInput(w, h, landscape, eastMask, wonderMask) {
                    detectTapGestures { pos ->
                        val now = android.os.SystemClock.uptimeMillis()
                        if (sync.readyAt == 0L) return@detectTapGestures
                        if (sync.intro(now) < 1f) { if (sync.skipAt == 0L) sync.skipAt = now; return@detectTapGestures }
                        if (!trip.still) return@detectTapGestures
                        val isle = trip.isle
                        anchors()
                        var best = -1; var bestD = 1f
                        for (i in PLACES.indices) {
                            if (!seen(i)) continue
                            val pk = spot(i).pick
                            if (cam.rayToPlane(pos.x, pos.y, w, h, pk[1], hit)) {
                                val dx = hit[0] - pk[0]; val dz = hit[1] - pk[2]
                                val d = kotlin.math.sqrt(dx * dx + dz * dz) / pk[3]
                                if (d < bestD) { bestD = d; best = i }
                            }
                        }
                        if (best >= 0) { tapState.value(best); return@detectTapGestures }
                        // décor : capsule projetée de chaque élément, rayon au moins 24 dp
                        val far = isle == 2; val decorAt = if (far) sync.wonderAt else sync.decorAt
                        val taps = if (far) com.goodbrainrot.app.ui.island.WonderWorld.TAPS else com.goodbrainrot.app.ui.island.IslandFun.TAPS
                        var bk = -1; var bs = 1f
                        if (isle != 1) for (k in taps.indices) {
                            val tp = taps[k]
                            if (!cam.project(tp.a[0], tp.a[1], tp.a[2], w, h, sp, 0)) continue
                            if (!cam.project(tp.b[0], tp.b[1], tp.b[2], w, h, sp, 2)) continue
                            val rr = cam.right
                            cam.project(tp.a[0] + rr[0] * tp.r, tp.a[1] + rr[1] * tp.r, tp.a[2] + rr[2] * tp.r, w, h, sp, 4)
                            val rad = maxOf(kotlin.math.hypot(sp[4] - sp[0], sp[5] - sp[1]), 24f * px)
                            val s = distToSegment(pos.x, pos.y, sp[0], sp[1], sp[2], sp[3]) / rad
                            if (s < bs) { bs = s; bk = k }
                        }
                        if (bk >= 0) {
                            if (now - decorAt[bk] >= taps[bk].durMs) {
                                decorAt[bk] = now
                                com.goodbrainrot.app.Haptics.tap(context)
                                if (far) wonderSound(scope, taps[bk].kind, taps[bk].inst) else decorSound(scope, taps[bk].kind, taps[bk].inst)
                            }
                            return@detectTapGestures
                        }
                        // vue rasante : le lieu se dresse au-dessus de son sol (phare, observatoire…) -> capsule à l'écran
                        for (i in PLACES.indices) {
                            if (!seen(i)) continue
                            val p = spot(i); val pk = p.pick
                            if (cam.project(pk[0], pk[1], pk[2], w, h, sp, 0) && cam.project(pk[0], p.tip[1] - 0.35f, pk[2], w, h, sp, 2)) {
                                val rr = cam.right; val rw = pk[3] * 0.55f
                                cam.project(pk[0] + rr[0] * rw, pk[1] + rr[1] * rw, pk[2] + rr[2] * rw, w, h, sp, 4)
                                val rad = maxOf(kotlin.math.hypot(sp[4] - sp[0], sp[5] - sp[1]), 28f * px)
                                val d = distToSegment(pos.x, pos.y, sp[0], sp[1], sp[2], sp[3]) / rad
                                if (d < bestD) { bestD = d; best = i }
                            }
                        }
                        if (best >= 0) { tapState.value(best); return@detectTapGestures }
                        // le pont, le gué de pierres : on les traverse
                        val east = com.goodbrainrot.app.ui.island.EastWorld; val wonder = com.goodbrainrot.app.ui.island.WonderWorld
                        if (cam.rayToPlane(pos.x, pos.y, w, h, 0.9f, hit)) {
                            val to = if (eastMask != 0 && east.onBridge(hit[0], hit[1])) (if (isle == 0) 1 else 0) else if (wonderMask != 0 && eastMask != 0 && wonder.onLink(hit[0], hit[1])) (if (isle == 2) 1 else 2) else -1
                            if (to >= 0 && ready(to)) { sailNow(to.toFloat()); return@detectTapGestures }
                        }
                        // la mer : un dauphin saute là où on a touché
                        if (cam.rayToPlane(pos.x, pos.y, w, h, 0f, hit) && (if (wonderMask != 0 && hit[0] > wonder.SEAM) wonder.deepSea(hit[0], hit[1])
                                else if (eastMask != 0 && hit[0] > east.SEAM) east.deepSea(hit[0], hit[1], eastMask) && !(wonderMask != 0 && wonder.onLink(hit[0], hit[1]))
                                else com.goodbrainrot.app.ui.island.IslandFun.deepSea(hit[0], hit[1])) &&
                            now - sync.dolphinAt >= com.goodbrainrot.app.ui.island.IslandFun.DOLPHIN_MS) {
                            val rr = cam.right
                            val l = kotlin.math.sqrt(rr[0] * rr[0] + rr[2] * rr[2]).coerceAtLeast(1e-4f)
                            val sg = if (kotlin.random.Random.nextBoolean()) 1f else -1f
                            sync.dolphinX = hit[0]; sync.dolphinZ = hit[1]; sync.dolphinDx = rr[0] / l * sg; sync.dolphinDz = rr[2] / l * sg
                            sync.dolphinAt = now
                            com.goodbrainrot.app.Haptics.tap(context)
                            com.goodbrainrot.app.audio.Sfx.play("vv_splash", 0.35f, 1.1f)
                            scope.launch { kotlinx.coroutines.delay(1120L); com.goodbrainrot.app.audio.Sfx.play("vv_splash", 0.42f, 0.95f) }
                        }
                    }
                }
            )

            // ---- étiquettes : elles sautent une à une quand la caméra s'est posée ; les plus proches par-dessus ----
            @Suppress("UNUSED_VARIABLE") val sv = sidesVer.value
            if (introDone) for (i in pillOrder.value) if (shown[i] && here == ISLE[i]) androidx.compose.runtime.key(i) {
                val pl = PLACES[i]
                val side = sides[i]
                if (landscape && side != 0) IslandPill(
                    place = pl, index = i, selected = i == selected,
                    tip = { val a = anchors(); Offset(a[i * 4 + 2], a[i * 4 + 3]) },
                    aim = { anchors(); Offset(aims[i * 4 + 2], aims[i * 4 + 3]) },
                    minX = pillMinX, maxX = pillMaxX, scale = pillScale,
                    bob = bob, onClick = { tapPlace(i) },
                    side = side, edgeX = if (side < 0) leftEdge else rightEdge,
                    labelCy = { anchors(); labelYs[i] }, delayMs = -70L * FIRST[ISLE[i]]
                ) else IslandPill(
                    place = pl, index = i, selected = i == selected,
                    tip = { val a = anchors(); Offset(a[i * 4], a[i * 4 + 1]) },
                    aim = { anchors(); Offset(aims[i * 4], aims[i * 4 + 1]) },
                    minX = pillMinX, maxX = pillMaxX,
                    scale = if (landscape) pillScale * 0.85f else pillScale,
                    bob = bob, onClick = { tapPlace(i) }, delayMs = -70L * FIRST[ISLE[i]],
                    lift = { anchors(); liftS[i] }, sizeOut = pillSize, minY = if (landscape) 0f else topLimit
                )
            }

            // ---- flèches en bois vers les îles voisines : dans les coins du bas (portrait), avec les étiquettes à la hauteur du pont (paysage) ----
            if (introDone && here >= 0) for (dirX in intArrayOf(-1, 1)) {
                val from = here; val to = beside(from, dirX)
                if (to >= 0) androidx.compose.runtime.key(from, dirX) {
                    // (entre deux îles, une flèche de chaque côté : deux jeux sur chacune suffisent)
                    val icons = remember(shown, to) { PLACES.indices.filter { shown[it] && ISLE[it] == to }.take(if (from == 1) 2 else 3).map { PLACES[it].iconRes } }
                    val slot = arrow + (if (dirX > 0) 1 else 0)
                    WoodArrow(
                        toRight = dirX > 0, icons = icons, label = stringResource(ISLE_TITLES[to]), bob = bob,
                        modifier = Modifier.layout { m, c ->
                            val p = m.measure(Constraints())
                            layout(c.maxWidth, c.maxHeight) {
                                if (landscape) { anchors(); p.place((if (dirX < 0) leftEdge - p.width else rightEdge).roundToInt(), (labelYs[slot] - p.height / 2f).roundToInt()) }
                                else p.place((if (dirX < 0) leftI + 6f * px else w - rightI - 6f * px - p.width).roundToInt(), (h - botI - 14f * px - p.height).roundToInt())
                            }
                        }
                    ) { sail(to.toFloat()) }
                }
            }

            // ---- montgolfière : zone de toucher (le ballon est dessiné par la scène 3D) ----
            val balloonLabel = stringResource(R.string.island_balloon)
            Box(
                Modifier
                    .offset { IntOffset((balloonX - touch / 2f).roundToInt(), (balloonY - touch / 2f).roundToInt()) }
                    .size(with(density) { touch.toDp() })
                    .semantics { contentDescription = balloonLabel }
                    .pointerInput(Unit) {
                        var lastUp = 0L
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            val t0 = android.os.SystemClock.uptimeMillis()
                            if (sync.readyAt == 0L || sync.intro(t0) < 1f) {
                                if (sync.readyAt != 0L && sync.skipAt == 0L) sync.skipAt = t0
                                return@awaitEachGesture
                            }
                            var moved = false
                            orbit.rawX = 0f; orbit.rawY = 0f
                            while (true) {
                                val ev = awaitPointerEvent()
                                val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!c.pressed) { c.consume(); break }
                                val dx = c.position.x - down.position.x; val dy = c.position.y - down.position.y
                                if (!moved && dx * dx + dy * dy > viewConfiguration.touchSlop * viewConfiguration.touchSlop) {
                                    moved = true
                                    orbit.dragging = true; orbit.resetAt = 0L
                                    com.goodbrainrot.app.Haptics.tap(context)
                                    com.goodbrainrot.app.audio.Sfx.play("gt_flame_ignite", 0.22f, 1.15f)
                                }
                                if (moved) { orbit.rawX = dx; orbit.rawY = dy }
                                c.consume()
                            }
                            orbit.dragging = false
                            val now = android.os.SystemClock.uptimeMillis()
                            if (!moved && now - t0 < 450L) {
                                com.goodbrainrot.app.Haptics.tap(context)
                                orbit.puffAt = now; sync.bHopAt = now
                                if (now - lastUp < 380L) {
                                    // double tape : retour au point de vue d'origine
                                    orbit.startReset(now); lastUp = 0L
                                    com.goodbrainrot.app.audio.Sfx.play("gz_swish", 0.3f, 0.9f)
                                } else {
                                    lastUp = now
                                    com.goodbrainrot.app.audio.Sfx.play("gt_flame_ignite", 0.18f, 1.3f)
                                }
                            }
                        }
                    }
            )

            // ---- En-tête : bouton retour, enseigne en bois ----
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = with(density) { leftI.toDp() } + 6.dp, end = with(density) { rightI.toDp() } + 12.dp, top = with(density) { topI.toDp() } + 4.dp)
            ) {
                BackButton(onBack = onBack)
                // petit téléphone couché : une enseigne plus petite, pour ne pas cacher l'étiquette de l'observatoire
                val conf = androidx.compose.ui.platform.LocalConfiguration.current; val dn = LocalDensity.current
                val k = if (conf.screenWidthDp > conf.screenHeightDp && conf.screenWidthDp < 720) 0.76f else 1f
                androidx.compose.runtime.CompositionLocalProvider(LocalDensity provides androidx.compose.ui.unit.Density(dn.density * k, dn.fontScale)) {
                    val far = if (here >= 0) here else trip.goal.roundToInt().coerceIn(0, 2)
                    androidx.compose.runtime.key(far) { IslandTitle(bob, Modifier.weight(1f, fill = false), ISLE_TITLES[far], if (far > 0 && landscape) (if (w / px < 700f) 14 else 16) else 21) }
                }
            }
        }
    }
}

/**
 * Titre de l'île : enseigne en bois peint suspendue à deux cordes (elles montent hors de l'écran), qui se balance
 * doucement ; lettres crème à l'ombre portée brune, liseré corail. Tout est dessiné (aucune image), le texte est la
 * chaîne traduite et rétrécit s'il le faut.
 */
@Composable
private fun IslandTitle(bob: State<Float>? = null, modifier: Modifier = Modifier, title: Int = R.string.island_title, maxSize: Int = 21) {
    val drop = remember { Animatable(0f) }
    LaunchedEffect(Unit) { drop.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 170f)) }
    val shape = RoundedCornerShape(13.dp)
    val grain = remember { Path() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .padding(start = 4.dp, top = 2.dp)
            .graphicsLayer {
                val a = drop.value
                translationY = (1f - a) * -90f * density
                alpha = a.coerceIn(0f, 1f)
                val ph = bob?.value ?: 0f
                rotationZ = 1.3f * sin(ph + 0.7f) + (1f - a) * 6f
                // pivot au-dessus de l'enseigne (là où les cordes se rejoignent)
                transformOrigin = TransformOrigin(0.5f, -1.4f)
            }
            .drawBehind {
                // cordes qui montent hors de l'écran (torsades), ombre portée
                val dp1 = density
                val top = -size.height * 3f
                for (fx in floatArrayOf(0.17f, 0.83f)) {
                    val x = size.width * fx
                    drawLine(Color(0x33000000), Offset(x + 1.5f * dp1, top), Offset(x + 1.5f * dp1, 6f * dp1), 3.2f * dp1)
                    drawLine(Color(0xFFE6CD98), Offset(x, top), Offset(x, 6f * dp1), 2.6f * dp1)
                    var y = 6f * dp1
                    while (y > top) { drawLine(Color(0x55A0763E), Offset(x - 1.2f * dp1, y), Offset(x + 1.2f * dp1, y - 2.2f * dp1), 1f * dp1); y -= 4.5f * dp1 }
                }
            }
            .shadow(6.dp, shape, clip = false, ambientColor = Color(0x44000000), spotColor = Color(0x66000000))
            .clip(shape)
            .drawBehind {
                val dp1 = density
                val w = size.width; val h = size.height
                // bois chaud, deux planches
                drawRect(Brush.verticalGradient(listOf(Color(0xFFF2B46C), Color(0xFFE39A51), Color(0xFFD7873F))))
                val mid = h * 0.52f
                drawLine(Color(0x55945224), Offset(0f, mid), Offset(w, mid), 1.6f * dp1)
                drawLine(Color(0x40FFE2B8), Offset(0f, mid + 1.6f * dp1), Offset(w, mid + 1.6f * dp1), 1f * dp1)
                // veinures douces
                for (k in 0 until 5) {
                    val y0 = h * (0.12f + 0.19f * k) + (if (k % 2 == 0) 1f else -1f) * dp1
                    grain.reset()
                    grain.moveTo(w * 0.04f, y0)
                    grain.cubicTo(w * 0.3f, y0 - 2.5f * dp1, w * 0.55f, y0 + 2.5f * dp1, w * 0.96f, y0 - 0.5f * dp1)
                    drawPath(grain, Color(0x1F7A3E14), style = Stroke(1.1f * dp1, cap = StrokeCap.Round))
                }
                // nœud du bois
                drawOval(Color(0x24834418), Offset(w * 0.78f, h * 0.66f), Size(9f * dp1, 4.5f * dp1))
                // biseau : lumière en haut, ombre en bas
                drawRect(Brush.verticalGradient(0f to Color(0x55FFF3DC), 0.18f to Color(0x00FFF3DC), 0.8f to Color(0x00000000), 1f to Color(0x40683010)))
                // liseré corail peint, clous des cordes
                drawRoundRect(Color(0xFFE8675A), Offset(4f * dp1, 4f * dp1), Size(w - 8f * dp1, h - 8f * dp1),
                    androidx.compose.ui.geometry.CornerRadius(9f * dp1), style = Stroke(1.6f * dp1))
                for (fx in floatArrayOf(0.17f, 0.83f)) {
                    val c = Offset(w * fx, 7.5f * dp1)
                    drawCircle(Color(0xFF7A4A26), 2.6f * dp1, c)
                    drawCircle(Color(0x99FFE9C4), 1f * dp1, c - Offset(0.7f * dp1, 0.7f * dp1))
                }
            }
            .border(1.5.dp, Color(0xFFA9622C), shape)
            .heightIn(min = 44.dp)
            .padding(start = 18.dp, end = 18.dp, top = 9.dp, bottom = 6.dp)
    ) {
        FitText(
            text = stringResource(title),
            maxSize = maxSize.sp, minSize = 13.sp,
            style = TextStyle(
                fontFamily = ISLAND_TITLE_FONT, fontWeight = FontWeight.Black, color = Color(0xFFFFF6E2),
                shadow = Shadow(Color(0xCC7A3B12), Offset(0f, 2.2f), 1.5f), letterSpacing = 0.3.sp
            )
        )
    }
}

private val ISLAND_TITLE_FONT = androidx.compose.ui.text.font.FontFamily(
    androidx.compose.ui.text.font.Font(R.font.rubik_bold, FontWeight.Bold), androidx.compose.ui.text.font.Font(R.font.rubik_black, FontWeight.Black)
)

/**
 * Étiquette d'un lieu : pastille blanche (rouge si choisie) avec l'icône du jeu et le nom du lieu, et une
 * petite pointe qui touche le repère. Elle reste entière à l'écran (décalée si besoin, la pointe ne bouge
 * pas), flotte doucement, et arrive en sautant à l'ouverture.
 *
 * En légende ([side] ≠ 0) : l'étiquette est rangée dans une colonne, contre le bord [edgeX] (son bord droit à
 * gauche de l'île, son bord gauche à droite), centrée en hauteur sur [labelCy] ; un trait la relie au point
 * ([tipX], [tipY]) du lieu, marqué d'une pastille.
 */
@Composable
private fun IslandPill(
    place: IslandPlace, index: Int, selected: Boolean,
    tip: () -> Offset, minX: Float, maxX: Float, scale: Float,
    bob: State<Float>, onClick: () -> Unit,
    side: Int = 0, edgeX: Float = 0f, labelCy: () -> Float = { 0f }, delayMs: Long = 260L,
    lift: () -> Float = { 0f }, minY: Float = 0f, sizeOut: FloatArray? = null, aim: () -> Offset = tip
) {
    val callout = side != 0
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(delayMs + 70L * index)
        appear.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 320f))
    }
    val fill by animateColorAsState(if (selected) PILL_RED else Color.White, tween(220), label = "pill")
    val ink by animateColorAsState(if (selected) Color.White else InkColor, tween(220), label = "ink")
    val grow by animateFloatAsState(if (selected) 1.1f else 1f, spring(dampingRatio = 0.5f, stiffness = 400f), label = "grow")
    val dens = LocalDensity.current
    val ptrH = with(dens) { 7.dp.toPx() } * scale
    val ptrW = with(dens) { 16.dp.toPx() } * scale
    val shape = RoundedCornerShape(50)
    val label = stringResource(place.placeRes)
    val a11y = label + " — " + stringResource(place.gameRes)
    val pointer = remember { Path() }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.92f else 1f, spring(dampingRatio = 0.5f, stiffness = 600f), label = "press")
    Layout(
        content = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .then(
                        // en légende, seule l'étiquette flotte et réagit au doigt : le trait et sa pastille restent posés
                        if (callout) Modifier.graphicsLayer {
                            translationY = sin(bob.value + index * 0.9f) * 2.2f * density
                            val z = grow * press
                            scaleX = z; scaleY = z
                        } else Modifier
                    )
                    .shadow(5.dp * scale, shape, clip = false, ambientColor = Color(0x33000000), spotColor = Color(0x55000000))
                    .clip(shape)
                    .background(fill)
                    .border(1.dp, if (selected) Color(0x66FFFFFF) else Color(0x1A5D4E6D), shape)
                    .clickable(interactionSource = interaction, indication = null, onClick = onClick)
                    .semantics { role = Role.Button; contentDescription = a11y }
                    .padding(start = 5.dp * scale, end = 11.dp * scale, top = 4.dp * scale, bottom = 4.dp * scale)
            ) {
                Image(
                    painter = painterResource(place.iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp * scale)
                )
                Spacer(Modifier.width(4.dp * scale))
                FitText(
                    text = label,
                    maxSize = (13.5f * scale).sp, minSize = (9f * scale).sp,
                    style = TextStyle(fontWeight = FontWeight.ExtraBold, color = ink)
                )
            }
        },
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val a = appear.value
                if (!callout) translationY = sin(bob.value + index * 0.9f) * 2.2f * density
                // (en légende, l'étiquette jaillit de la pastille posée sur son lieu)
                val z = if (callout) a else a * grow * press
                scaleX = z; scaleY = z
                alpha = a.coerceIn(0f, 1f)
                val tp = tip()
                transformOrigin = TransformOrigin(tp.x / size.width, tp.y / size.height)
            }
            .drawBehind {
                val tp = tip(); val tipX = tp.x; val tipY = tp.y; val labelCy = labelCy(); val end = aim()
                if (callout) {
                    // trait de légende : il part de sous l'étiquette et finit sur une pastille posée sur le lieu
                    val from = Offset(edgeX + side * 12f * density, labelCy)
                    val to = end
                    val sh = Offset(0f, 1.5f * density)
                    drawLine(Color(0x38000000), from + sh, to + sh, 4.2f * density * scale, cap = StrokeCap.Round)
                    drawLine(fill, from, to, 2.4f * density * scale, cap = StrokeCap.Round)
                    drawCircle(Color(0x38000000), 7.5f * density * scale, to + sh)
                    drawCircle(fill, 6.5f * density * scale, to)
                    drawCircle(ink, 3f * density * scale, to)
                } else {
                    // étiquette soulevée pour ne pas en cacher une autre : la pointe finit sur une tige jusqu'au lieu
                    val l = lift()
                    if (l > 0.5f * density) {
                        val sh = Offset(0f, 1.2f * density)
                        drawLine(Color(0x33000000), Offset(tipX, tipY - l) + sh, end + sh, 3.4f * density * scale, cap = StrokeCap.Round)
                        drawLine(fill, Offset(tipX, tipY - l), end, 2.2f * density * scale, cap = StrokeCap.Round)
                        val k = (l / (6f * density)).coerceIn(0f, 1f)
                        drawCircle(Color(0x33000000), 4.6f * density * scale * k, end + sh)
                        drawCircle(fill, 4f * density * scale * k, end)
                        drawCircle(ink, 1.8f * density * scale * k, end)
                    }
                    pointer.reset()
                    pointer.moveTo(tipX - ptrW / 2f, tipY - l - ptrH - 1.5f * density)
                    pointer.lineTo(tipX + ptrW / 2f, tipY - l - ptrH - 1.5f * density)
                    if (l > 0.5f * density) pointer.lineTo(tipX, tipY - l) else pointer.lineTo(end.x, maxOf(end.y, tipY - ptrH * 0.5f))
                    pointer.close()
                    drawPath(pointer, fill)
                }
            }
    ) { measurables, constraints ->
        val tp = tip(); val tipX = tp.x; val tipY = tp.y; val labelCy = labelCy()
        if (callout) {
            val room = if (side < 0) edgeX - minX else maxX - edgeX
            val maxW = minOf(170f * density * scale, room).roundToInt().coerceAtLeast(1)
            val p = measurables[0].measure(Constraints(maxWidth = maxW))
            val x = if (side < 0) edgeX - p.width else edgeX
            val y = labelCy - p.height / 2f
            layout(constraints.maxWidth, constraints.maxHeight) { p.place(x.roundToInt(), y.roundToInt()) }
        } else {
            val maxW = (minOf(170f * density * scale, maxX - minX)).roundToInt().coerceAtLeast(1)
            val p = measurables[0].measure(Constraints(maxWidth = maxW))
            val x = (tipX - p.width / 2f).coerceIn(minX, (maxX - p.width).coerceAtLeast(minX))
            val y = (tipY - ptrH - p.height - lift()).coerceAtLeast(minY)      // (jamais derrière l'enseigne)
            if (sizeOut != null) { sizeOut[index * 2] = p.width.toFloat(); sizeOut[index * 2 + 1] = p.height.toFloat() }
            layout(constraints.maxWidth, constraints.maxHeight) { p.place(x.roundToInt(), y.roundToInt()) }
        }
    }
}

/**
 * Texte qui rétrécit jusqu'à tenir (une ligne, ou [maxLines] lignes sans couper un mot) : aucune étiquette
 * ne déborde, quelle que soit la langue. Rien n'est dessiné tant que la bonne taille n'est pas trouvée.
 */
@Composable
private fun FitText(
    text: String, maxSize: TextUnit, minSize: TextUnit, style: TextStyle,
    maxLines: Int = 1, modifier: Modifier = Modifier
) {
    var size by remember(text, maxSize) { mutableStateOf(maxSize) }
    var ready by remember(text, maxSize) { mutableStateOf(false) }
    Text(
        text = text,
        style = style.copy(fontSize = size, lineHeight = size * 1.12f),
        maxLines = maxLines,
        softWrap = maxLines > 1,
        overflow = TextOverflow.Clip,
        modifier = modifier.drawWithContent { if (ready) drawContent() },
        onTextLayout = { r ->
            var overflow = r.hasVisualOverflow
            if (!overflow && maxLines > 1) {
                // un mot trop long coupé en plein milieu compte comme un débordement
                for (l in 0 until r.lineCount - 1) {
                    val end = r.getLineEnd(l)
                    if (end in 1 until text.length && text[end - 1].isLetterOrDigit() && text[end].isLetterOrDigit()) { overflow = true; break }
                }
            }
            if (overflow && size.value > minSize.value + 0.01f) {
                size = (size.value * 0.92f).coerceAtLeast(minSize.value).sp
            } else ready = true
        }
    )
}

/** Flèche en bois (comme l'enseigne) qui mène à l'autre île ; elle montre les jeux qui s'y trouvent et se penche vers eux. */
@Composable
private fun WoodArrow(toRight: Boolean, icons: List<Int>, label: String, bob: State<Float>, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = remember(toRight) {
        androidx.compose.foundation.shape.GenericShape { s, _ ->
            val r = s.height * 0.2f; val tip = s.height * 0.46f; val h = s.height; val w = s.width
            fun x(v: Float) = if (toRight) v else w - v
            moveTo(x(r), 0f); lineTo(x(w - tip - r * 0.6f), 0f); quadraticTo(x(w - tip), 0f, x(w - tip + r * 0.5f), r * 0.55f)
            lineTo(x(w - r * 0.5f), h / 2f - r * 0.5f); quadraticTo(x(w), h / 2f, x(w - r * 0.5f), h / 2f + r * 0.5f)
            lineTo(x(w - tip + r * 0.5f), h - r * 0.55f); quadraticTo(x(w - tip), h, x(w - tip - r * 0.6f), h)
            lineTo(x(r), h); quadraticTo(x(0f), h, x(0f), h - r); lineTo(x(0f), r); quadraticTo(x(0f), 0f, x(r), 0f); close()
        }
    }
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(320); appear.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 260f)) }
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.92f else 1f, spring(dampingRatio = 0.5f, stiffness = 600f), label = "arrow")
    val dir = if (toRight) 1f else -1f
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .graphicsLayer {
                val v = appear.value
                translationX = dir * ((1f - v) * 70f + 3f * (0.5f + 0.5f * sin(bob.value * 2f))) * density
                alpha = v.coerceIn(0f, 1f); scaleX = press; scaleY = press; rotationZ = -dir * 2f
            }
            .shadow(6.dp, shape, clip = false, ambientColor = Color(0x44000000), spotColor = Color(0x66000000))
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFFF2B46C), Color(0xFFE39A51), Color(0xFFD7873F))))
            .drawBehind {
                val d = density
                for (k in 1..2) { val y = size.height * (0.12f + 0.29f * k); drawLine(Color(0x33945224), Offset(0f, y), Offset(size.width, y + 1.5f * d * dir), 1.3f * d) }
                drawRect(Brush.verticalGradient(0f to Color(0x66FFF3DC), 0.2f to Color(0x00FFF3DC), 0.8f to Color(0x00000000), 1f to Color(0x40683010)))
            }
            .border(1.5.dp, Color(0xFFA9622C), shape)
            .clickable(interactionSource = touch, indication = null, onClick = onClick)
            .semantics { role = Role.Button; contentDescription = label }
            .height(48.dp)
            .padding(start = if (toRight) 9.dp else 24.dp, end = if (toRight) 24.dp else 9.dp)
    ) {
        Box(contentAlignment = Alignment.CenterStart) {
            icons.forEachIndexed { k, res ->
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(start = 19.dp * k).size(32.dp).shadow(2.dp, androidx.compose.foundation.shape.CircleShape).clip(androidx.compose.foundation.shape.CircleShape).background(Color(0xFFFFF8E9))
                ) { Image(painterResource(res), null, Modifier.size(24.dp)) }
            }
        }
    }
}

/** Repli en 2D : les jeux de l'île d'à côté sur de grandes pastilles, au milieu de la mer. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun EastCards(places: List<Int>, selected: Int, modifier: Modifier, onTap: (Int) -> Unit) {
    Box(modifier, contentAlignment = Alignment.Center) {
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
            maxItemsInEachRow = if (androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }) 6 else 2
        ) {
            for (i in places) {
                val shape = RoundedCornerShape(26.dp); val name = stringResource(PLACES[i].placeRes); val game = stringResource(PLACES[i].gameRes)
                androidx.compose.foundation.layout.Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(132.dp).shadow(7.dp, shape, clip = false, spotColor = Color(0x66000000)).clip(shape)
                        .background(if (i == selected) PILL_RED else Color(0xF5FFFFFF)).clickable { onTap(i) }
                        .semantics { role = Role.Button; contentDescription = "$name — $game" }.padding(horizontal = 8.dp, vertical = 12.dp)
                ) {
                    Image(painterResource(PLACES[i].iconRes), null, Modifier.size(66.dp))
                    Spacer(Modifier.height(6.dp))
                    FitText(name, 16.sp, 11.sp, TextStyle(fontWeight = FontWeight.ExtraBold, color = if (i == selected) Color.White else InkColor))
                }
            }
        }
    }
}
