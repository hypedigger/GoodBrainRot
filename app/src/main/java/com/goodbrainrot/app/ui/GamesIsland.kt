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
import com.goodbrainrot.app.ui.theme.InkColor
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

private val PLACES = listOf(
    IslandPlace(Routes.SHMUP, R.string.place_airport, R.string.activity_shmup, R.drawable.ic_shmup, Color(0xFFFFD5DB), 212f, 250f, 215f, 318f, 100f, -1, 200f, 325f),
    IslandPlace(Routes.VROUM, R.string.place_circuit, R.string.activity_vroum, R.drawable.ic_vroum, Color(0xFFFFE6A6), 612f, 228f, 610f, 385f, 130f, 1, 745f, 400f),
    // (au centre de l'île : son étiquette y reste, un trait vers une colonne traverserait la piste ou le circuit)
    IslandPlace(Routes.STARS, R.string.place_observatory, R.string.activity_stars, R.drawable.ic_star, Color(0xFFDCD5FF), 425f, 396f, 425f, 500f, 110f, 0, 425f, 396f),
    IslandPlace(Routes.GARDEN, R.string.place_zen_garden, R.string.activity_garden, R.drawable.ic_garden, Color(0xFFD3F0C8), 200f, 622f, 195f, 720f, 125f, -1, 150f, 720f),
    IslandPlace(Routes.BUBBLES, R.string.place_lagoon, R.string.activity_bubbles, R.drawable.ic_bubbles, Color(0xFFCCEBFF), 590f, 624f, 590f, 760f, 140f, 1, 690f, 760f),
    IslandPlace(Routes.BOAT, R.string.place_port, R.string.activity_boat, R.drawable.ic_boat, Color(0xFFC4ECE8), 335f, 912f, 300f, 1010f, 120f, -1, 250f, 1000f),
    IslandPlace(Routes.TROPHIES, R.string.place_lighthouse, R.string.trophies_title, R.drawable.ic_trophy, Color(0xFFFFEBB0), 695f, 892f, 695f, 1040f, 80f, 1, 700f, 1020f)
)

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

@Composable
fun GamesIslandScreen(onOpenActivity: (String) -> Unit, onBack: () -> Unit) {
    // Lieu touché : son étiquette passe en rouge le temps de lancer le jeu (aucun lieu choisi à l'ouverture).
    var selected by remember { mutableStateOf(-1) }
    val open: (Int) -> Unit = { i ->
        GamesIslandMemory.lastRoute = PLACES[i].route
        onOpenActivity(PLACES[i].route)
    }
    // Toucher un lieu (ou son étiquette) lance son jeu tout de suite.
    val tapPlace: (Int) -> Unit = { i -> selected = i; open(i) }

    // Entrée : l'île apparaît en douceur, les étiquettes sautent une à une (voir IslandPill).
    val intro = remember { Animatable(0f) }
    LaunchedEffect(Unit) { intro.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }
    // bande-son du générique de Vroum décodée d'avance : le film démarre dès la tape sur le circuit
    val islandCtx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) { com.goodbrainrot.app.audio.GameMusic.preload(islandCtx, com.goodbrainrot.app.R.raw.vv_intro) }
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
                    val ys = FloatArray(PLACES.size) { top + PLACES[it].dotY * s }
                    val half = 17f * px * scale
                    val gap = 2f * half + 10f * px
                    // à gauche, sous l'en-tête (bouton retour et titre) ; à droite, dès le haut de la zone sûre
                    val headBottom = areaT + 58f * px
                    stackColumn(ys, PLACES.indices.filter { PLACES[it].side < 0 }, gap, headBottom + half, areaB - half - 4f * px)
                    stackColumn(ys, PLACES.indices.filter { PLACES[it].side > 0 }, gap, areaT + half + 6f * px, areaB - half - 4f * px)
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
                    Brush.verticalGradient(listOf(SEA_TOP, SEA_BOTTOM), startY = geo.imgTop, endY = imgBottom)
                )
            )
            Image(
                painter = painterResource(R.drawable.games_island),
                contentDescription = null,
                modifier = Modifier
                    .layout { m, c ->
                        val p = m.measure(Constraints.fixed((SRC_W * geo.s).roundToInt(), (SRC_H * geo.s).roundToInt()))
                        layout(c.maxWidth, c.maxHeight) { p.place(geo.imgLeft.roundToInt(), geo.imgTop.roundToInt()) }
                    }
                    .graphicsLayer {
                        alpha = intro.value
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

            // Voile de mer sous la barre d'état et l'en-tête (sous les étiquettes : elles restent nettes). En légende,
            // l'île monte jusque sous la barre d'état : le voile s'arrête juste sous elle pour ne pas la délaver.
            Box(
                Modifier.fillMaxWidth().height(with(density) { (topI + (if (geo.labelY != null) 14f else 84f) * px).toDp() })
                    .background(Brush.verticalGradient(listOf(SEA_TOP.copy(alpha = 0.92f), SEA_TOP.copy(alpha = 0f))))
            )

            // ---- Toucher un repère sur l'île (pas seulement son étiquette) ----
            val geoState = rememberUpdatedState(geo)
            val tapState = rememberUpdatedState(tapPlace)
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    detectTapGestures { pos ->
                        val g = geoState.value
                        var best = -1
                        var bestD = 1.15f
                        PLACES.forEachIndexed { i, pl ->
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
            PLACES.forEachIndexed { i, pl ->
                val ly = geo.labelY
                if (ly != null && pl.side != 0) IslandPill(
                    place = pl, index = i, selected = i == selected,
                    tipX = geo.x(pl.dotX), tipY = geo.y(pl.dotY),
                    minX = geo.pillMinX, maxX = geo.pillMaxX, scale = geo.pillScale,
                    bob = bob, onClick = { tapPlace(i) },
                    side = pl.side, edgeX = if (pl.side < 0) geo.leftEdge else geo.rightEdge, labelCy = ly[i]
                ) else IslandPill(
                    place = pl, index = i, selected = i == selected,
                    tipX = geo.x(pl.tipX), tipY = geo.y(pl.tipY),
                    minX = geo.pillMinX, maxX = geo.pillMaxX,
                    // (posée sur l'île en légende : un peu plus petite que celles des colonnes, l'île reste lisible)
                    scale = if (ly != null) geo.pillScale * 0.85f else geo.pillScale,
                    bob = bob, onClick = { tapPlace(i) }
                )
            }

            // ---- En-tête : bouton retour, titre ----
            val dp = { v: Float -> with(density) { v.toDp() } }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = dp(leftI) + 6.dp, top = dp(topI) + 4.dp)
            ) {
                BackButton(onBack = onBack)
                IslandTitle()
            }

        }
    }
}

@Composable
private fun IslandTitle() {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.padding(start = 2.dp).heightIn(min = 40.dp).menuGlass(14.dp).padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        FitText(
            text = stringResource(R.string.island_title),
            maxSize = 22.sp, minSize = 15.sp,
            style = TextStyle(fontWeight = FontWeight.ExtraBold, color = InkColor)
        )
    }
}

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
    tipX: Float, tipY: Float, minX: Float, maxX: Float, scale: Float,
    bob: State<Float>, onClick: () -> Unit,
    side: Int = 0, edgeX: Float = 0f, labelCy: Float = 0f
) {
    val callout = side != 0
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(260L + 70L * index)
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
                transformOrigin = TransformOrigin(tipX / size.width, tipY / size.height)
            }
            .drawBehind {
                if (callout) {
                    // trait de légende : il part de sous l'étiquette et finit sur une pastille posée sur le lieu
                    val from = Offset(edgeX + side * 12f * density, labelCy)
                    val to = Offset(tipX, tipY)
                    val sh = Offset(0f, 1.5f * density)
                    drawLine(Color(0x38000000), from + sh, to + sh, 4.2f * density * scale, cap = StrokeCap.Round)
                    drawLine(fill, from, to, 2.4f * density * scale, cap = StrokeCap.Round)
                    drawCircle(Color(0x38000000), 7.5f * density * scale, to + sh)
                    drawCircle(fill, 6.5f * density * scale, to)
                    drawCircle(ink, 3f * density * scale, to)
                } else {
                    pointer.reset()
                    pointer.moveTo(tipX - ptrW / 2f, tipY - ptrH - 1.5f * density)
                    pointer.lineTo(tipX + ptrW / 2f, tipY - ptrH - 1.5f * density)
                    pointer.lineTo(tipX, tipY)
                    pointer.close()
                    drawPath(pointer, fill)
                }
            }
    ) { measurables, constraints ->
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
            val y = tipY - ptrH - p.height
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
