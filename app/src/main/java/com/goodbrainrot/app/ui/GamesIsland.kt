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
 * logique (aéroport → Crimson Sky, circuit → Vroum, port → Turbo Glisse…). Toucher un lieu le sélectionne
 * (pastille rouge + anneau qui pulse), la carte du bas montre le jeu et son bouton « Jouer » ; toucher à
 * nouveau le lieu déjà choisi lance le jeu directement.
 */

/** Dernier jeu lancé depuis l'île (mémoire du processus) : il est présélectionné à la prochaine visite. */
object GamesIslandMemory {
    var lastRoute: String = Routes.SHMUP
}

// Image source : 832 × 1216 px. Toutes les positions des lieux sont en pixels de cette image.
private const val SRC_W = 832f
private const val SRC_H = 1216f
/** Portrait : bas de l'île (y source) qui doit rester au-dessus de la carte (anneaux du port et du phare). */
private const val KEEP_BOTTOM = 1090f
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
 * Un lieu de l'île. [tipX]/[tipY] : pointe de l'étiquette (juste au-dessus du repère) ;
 * [ringX]/[ringY]/[ringR] : anneau de sélection posé au sol (ellipse, l'île est vue en plongée).
 */
private class IslandPlace(
    val route: String,
    val placeRes: Int,
    val gameRes: Int,
    val iconRes: Int,
    val tint: Color,
    val tipX: Float, val tipY: Float,
    val ringX: Float, val ringY: Float, val ringR: Float
)

private val PLACES = listOf(
    IslandPlace(Routes.SHMUP, R.string.place_airport, R.string.activity_shmup, R.drawable.ic_shmup, Color(0xFFFFD5DB), 212f, 250f, 215f, 318f, 100f),
    IslandPlace(Routes.VROUM, R.string.place_circuit, R.string.activity_vroum, R.drawable.ic_vroum, Color(0xFFFFE6A6), 612f, 228f, 610f, 385f, 130f),
    IslandPlace(Routes.STARS, R.string.place_observatory, R.string.activity_stars, R.drawable.ic_star, Color(0xFFDCD5FF), 425f, 396f, 425f, 500f, 110f),
    IslandPlace(Routes.GARDEN, R.string.place_zen_garden, R.string.activity_garden, R.drawable.ic_garden, Color(0xFFD3F0C8), 200f, 622f, 195f, 720f, 125f),
    IslandPlace(Routes.BUBBLES, R.string.place_lagoon, R.string.activity_bubbles, R.drawable.ic_bubbles, Color(0xFFCCEBFF), 590f, 624f, 590f, 760f, 140f),
    IslandPlace(Routes.BOAT, R.string.place_port, R.string.activity_boat, R.drawable.ic_boat, Color(0xFFC4ECE8), 335f, 912f, 300f, 1010f, 120f),
    IslandPlace(Routes.TROPHIES, R.string.place_lighthouse, R.string.trophies_title, R.drawable.ic_trophy, Color(0xFFFFEBB0), 695f, 892f, 695f, 1040f, 80f)
)

/** Géométrie de l'écran (pixels) : où l'île est posée, à quelle échelle, où vont la carte et l'en-tête. */
private class IslandGeometry(
    val s: Float, val imgLeft: Float, val imgTop: Float,
    val pillMinX: Float, val pillMaxX: Float, val pillScale: Float
) {
    fun x(src: Float) = imgLeft + src * s
    fun y(src: Float) = imgTop + src * s
}

@Composable
fun GamesIslandScreen(onOpenActivity: (String) -> Unit, onBack: () -> Unit) {
    var selected by rememberSaveable {
        mutableStateOf(PLACES.indexOfFirst { it.route == GamesIslandMemory.lastRoute }.coerceAtLeast(0))
    }
    val open: (Int) -> Unit = { i ->
        GamesIslandMemory.lastRoute = PLACES[i].route
        onOpenActivity(PLACES[i].route)
    }
    // Premier toucher : on choisit le lieu ; second toucher sur le même lieu : on joue.
    val tapPlace: (Int) -> Unit = { i -> if (i == selected) open(i) else selected = i }

    // Entrée : l'île apparaît en douceur, les étiquettes sautent une à une (voir IslandPill).
    val intro = remember { Animatable(0f) }
    LaunchedEffect(Unit) { intro.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }
    // Deux horloges légères partagées (lues seulement au dessin : pas de recomposition par image).
    val loop = rememberInfiniteTransition(label = "island")
    val bob = loop.animateFloat(0f, 6.2831855f, infiniteRepeatable(tween(3600, easing = LinearEasing)), label = "bob")
    val pulse = loop.animateFloat(0f, 1f, infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart), label = "pulse")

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
            val margin = 14f * px

            // ---- Géométrie ----
            val cardH = 124f * px
            val sideW = 250f * px
            val geo: IslandGeometry
            if (!landscape) {
                val cardTop = h - botI - margin - cardH
                val space = cardTop - topI
                // 1,10 × la largeur (5 % rognés de chaque côté), réduit si le bas de l'île passerait sous la carte
                // (jamais plus étroit que l'écran : pas de bord d'image visible sur les côtés).
                val s = maxOf(minOf(1.10f * w / SRC_W, (space - 6f * px) / KEEP_BOTTOM), w / SRC_W)
                val imgH = SRC_H * s
                // Téléphone haut : l'île est centrée entre l'en-tête et la carte (la mer prolonge l'image).
                val imgTop = topI + ((space - imgH) / 2f).coerceAtLeast(0f)
                geo = IslandGeometry(
                    s, (w - SRC_W * s) / 2f, imgTop,
                    leftI + 6f * px, w - rightI - 6f * px,
                    (s / px / REF_SCALE).coerceIn(0.82f, 1.2f)
                )
            } else {
                val areaL = leftI
                val areaR = w - rightI - margin - sideW - 8f * px
                val areaT = topI
                val areaB = h - botI
                // Paysage : l'île est ajustée sur la hauteur, de la place des étiquettes du haut (au-dessus des
                // pointes les plus hautes) au pied du phare ; seule la mer du haut et du bas peut être rognée.
                val head = 36f * px
                val s = minOf((areaB - areaT - head) / (LAND_BOTTOM - LAND_TOP), (areaR - areaL) / SRC_W)
                val contentTop = LAND_TOP * s - head
                val contentH = LAND_BOTTOM * s - contentTop
                geo = IslandGeometry(
                    s, areaL + (areaR - areaL - SRC_W * s) / 2f, areaT + (areaB - areaT - contentH) / 2f - contentTop,
                    areaL + 6f * px, areaR,
                    (s / px / REF_SCALE).coerceIn(0.72f, 1.2f)
                )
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

            // Voile de mer sous la barre d'état et l'en-tête (sous les étiquettes : elles restent nettes).
            Box(
                Modifier.fillMaxWidth().height(with(density) { (topI + 84f * px).toDp() })
                    .background(Brush.verticalGradient(listOf(SEA_TOP.copy(alpha = 0.92f), SEA_TOP.copy(alpha = 0f))))
            )

            // ---- Anneau du lieu choisi (glisse d'un lieu à l'autre, pulse doucement) ----
            val sel = PLACES[selected]
            val ringPos by animateOffsetAsState(Offset(geo.x(sel.ringX), geo.y(sel.ringY)), spring(dampingRatio = 0.8f, stiffness = 300f), label = "ringPos")
            val ringR by animateFloatAsState(sel.ringR * geo.s, spring(dampingRatio = 0.8f, stiffness = 300f), label = "ringR")
            Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = intro.value }) {
                val p = pulse.value
                val rx = ringR; val ry = ringR * 0.66f
                drawOval(Color.White.copy(alpha = 0.18f), Offset(ringPos.x - rx, ringPos.y - ry), Size(rx * 2, ry * 2))
                drawOval(Color.White.copy(alpha = 0.95f), Offset(ringPos.x - rx, ringPos.y - ry), Size(rx * 2, ry * 2), style = Stroke(3.2f * px))
                val g = 1f + 0.35f * p
                drawOval(
                    Color.White.copy(alpha = 0.75f * (1f - p)),
                    Offset(ringPos.x - rx * g, ringPos.y - ry * g), Size(rx * 2 * g, ry * 2 * g),
                    style = Stroke((3.5f - 2.5f * p) * px)
                )
            }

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
                IslandPill(
                    place = pl, index = i, selected = i == selected,
                    tipX = geo.x(pl.tipX), tipY = geo.y(pl.tipY),
                    minX = geo.pillMinX, maxX = geo.pillMaxX, scale = geo.pillScale,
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
                if (!landscape) IslandTitle()
            }

            // ---- Carte du jeu choisi ----
            val cardIntro = Modifier.graphicsLayer {
                alpha = intro.value
                translationY = (1f - intro.value) * 36f * px
            }
            if (!landscape) {
                Box(
                    Modifier
                        .padding(start = dp(leftI + margin), end = dp(rightI + margin), top = dp(h - botI - margin - cardH))
                        .fillMaxWidth()
                        .height(dp(cardH))
                        .then(cardIntro)
                ) {
                    GameCard(selected, landscape = false, onPlay = { open(selected) })
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .padding(start = dp(w - rightI - margin - sideW), top = dp(topI) + 10.dp, bottom = dp(botI + margin))
                        .width(dp(sideW))
                        .fillMaxHeight()
                        .then(cardIntro)
                ) {
                    IslandTitle()
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        GameCard(selected, landscape = true, onPlay = { open(selected) })
                    }
                }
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
 */
@Composable
private fun IslandPill(
    place: IslandPlace, index: Int, selected: Boolean,
    tipX: Float, tipY: Float, minX: Float, maxX: Float, scale: Float,
    bob: State<Float>, onClick: () -> Unit
) {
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
                translationY = sin(bob.value + index * 0.9f) * 2.2f * density
                val z = a * grow * press
                scaleX = z; scaleY = z
                alpha = a.coerceIn(0f, 1f)
                transformOrigin = TransformOrigin(tipX / size.width, tipY / size.height)
            }
            .drawBehind {
                pointer.reset()
                pointer.moveTo(tipX - ptrW / 2f, tipY - ptrH - 1.5f * density)
                pointer.lineTo(tipX + ptrW / 2f, tipY - ptrH - 1.5f * density)
                pointer.lineTo(tipX, tipY)
                pointer.close()
                drawPath(pointer, fill)
            }
    ) { measurables, constraints ->
        val maxW = (minOf(170f * density * scale, maxX - minX)).roundToInt().coerceAtLeast(1)
        val p = measurables[0].measure(Constraints(maxWidth = maxW))
        val x = (tipX - p.width / 2f).coerceIn(minX, (maxX - p.width).coerceAtLeast(minX))
        val y = tipY - ptrH - p.height
        layout(constraints.maxWidth, constraints.maxHeight) { p.place(x.roundToInt(), y.roundToInt()) }
    }
}

/** Carte du bas (ou du côté en paysage) : icône du jeu, lieu, nom du jeu, gros bouton « Jouer ». */
@Composable
private fun GameCard(selected: Int, landscape: Boolean, onPlay: () -> Unit) {
    val shape = RoundedCornerShape(26.dp)
    val cardMod = Modifier
        .shadow(12.dp, shape, clip = false, ambientColor = Color(0x33000000), spotColor = Color(0x55003A44))
        .clip(shape)
        .background(Brush.verticalGradient(listOf(Color(0xFAFFFFFF), Color(0xEEF4FBFB))))
        .border(1.5.dp, Color.White, shape)
    if (!landscape) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxSize().then(cardMod).padding(start = 12.dp, end = 12.dp)
        ) {
            AnimatedContent(
                targetState = selected,
                transitionSpec = {
                    (fadeIn(tween(240, delayMillis = 60)) + slideInVertically(tween(300)) { it / 4 }) togetherWith
                        (fadeOut(tween(140)) + slideOutVertically(tween(200)) { -it / 5 }) using SizeTransform(clip = false)
                },
                modifier = Modifier.weight(1f),
                label = "card"
            ) { i ->
                val pl = PLACES[i]
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(pl, 60.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(pl.placeRes), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = InkColor.copy(alpha = 0.62f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        FitText(
                            text = stringResource(pl.gameRes), maxSize = 22.sp, minSize = 13.sp, maxLines = 2,
                            style = TextStyle(fontWeight = FontWeight.ExtraBold, color = InkColor)
                        )
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            PlayButton(onPlay, Modifier.height(62.dp).widthIn(min = 92.dp, max = 112.dp))
        }
    } else {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth().then(cardMod).padding(14.dp)
        ) {
            AnimatedContent(
                targetState = selected,
                transitionSpec = {
                    (fadeIn(tween(240, delayMillis = 60)) + slideInVertically(tween(300)) { it / 6 }) togetherWith
                        (fadeOut(tween(140)) + slideOutVertically(tween(200)) { -it / 8 }) using SizeTransform(clip = false)
                },
                label = "card"
            ) { i ->
                val pl = PLACES[i]
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    IconTile(pl, 60.dp)
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(pl.placeRes), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = InkColor.copy(alpha = 0.62f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    FitText(
                        text = stringResource(pl.gameRes), maxSize = 21.sp, minSize = 13.sp, maxLines = 2,
                        style = TextStyle(fontWeight = FontWeight.ExtraBold, color = InkColor, textAlign = TextAlign.Center)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            PlayButton(onPlay, Modifier.fillMaxWidth().height(56.dp))
        }
    }
}

@Composable
private fun IconTile(pl: IslandPlace, size: androidx.compose.ui.unit.Dp) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(lerpWhite(pl.tint, 0.35f), pl.tint)))
            .border(1.5.dp, Color.White, shape)
    ) {
        Image(painterResource(pl.iconRes), contentDescription = null, modifier = Modifier.size(size * 0.78f))
    }
}

private fun lerpWhite(c: Color, t: Float) = androidx.compose.ui.graphics.lerp(c, Color.White, t)

/** Gros bouton « Jouer » : rouge en relief (tranche plus sombre dessous), s'enfonce sous le doigt. */
@Composable
private fun PlayButton(onClick: () -> Unit, modifier: Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val sink by animateFloatAsState(if (pressed) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 900f), label = "sink")
    val shape = RoundedCornerShape(20.dp)
    val label = stringResource(R.string.island_play)
    Box(
        modifier = modifier
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .semantics { role = Role.Button }
            .drawBehind {
                // tranche du bouton (relief)
                val r = 20.dp.toPx()
                drawRoundRect(Color(0xFFC72C47), topLeft = Offset(0f, 4.dp.toPx()), size = Size(size.width, size.height - 4.dp.toPx()),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r))
            }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .padding(bottom = 4.dp)
                .offset { IntOffset(0, (sink * 4.dp.toPx()).roundToInt()) }
                .clip(shape)
                .background(Brush.verticalGradient(listOf(Color(0xFFFF8A98), Color(0xFFFF5A6E), Color(0xFFF2405A))))
                .border(1.5.dp, Color(0x55FFFFFF), shape)
                .padding(horizontal = 12.dp)
        ) {
            Canvas(Modifier.size(15.dp)) {
                val p = Path().apply {
                    moveTo(size.width * 0.12f, 0f); lineTo(size.width, size.height / 2f); lineTo(size.width * 0.12f, size.height); close()
                }
                drawPath(p, Color.White)
            }
            Spacer(Modifier.width(7.dp))
            FitText(
                text = label, maxSize = 21.sp, minSize = 13.sp,
                style = TextStyle(
                    fontWeight = FontWeight.ExtraBold, color = Color.White,
                    shadow = Shadow(Color(0x55A01030), Offset(0f, 2f), 3f)
                )
            )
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
