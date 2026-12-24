package com.goodbrainrot.app.ui

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.ui.kart.kartCardArt
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.SoundEngine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sin
import com.goodbrainrot.app.ui.fx.Celebration
import com.goodbrainrot.app.ui.fx.Party
import com.goodbrainrot.app.ui.fx.partyKeep
import com.goodbrainrot.app.ui.fx.partyStage

// ===========================================================================
// Vroum Vrouuuuuuum — MENUS (Garage puis Course), façon jeu de console :
// un seul sujet par écran, le choix en GRAND au centre (carrousel à glisser), des boutons épais
// qui s'enfoncent, un fond sombre animé pour faire ressortir les couleurs, un gros GO en bas.
// ===========================================================================

private val M_NIGHT = Color(0xFF120C2E)
private val M_GLASS = Color(0x33FFFFFF)
private val DIFF_COLORS = listOf(V_GREEN to V_TEAL, V_CYAN to V_BLUE, V_ORANGE to V_RED)
private val TITLE_SHADOW = Shadow(Color(0x99000000), Offset(0f, 4f), 10f)

/** Fond des menus : illustration floue et assombrie (fondu quand on change), bandes diagonales qui défilent. */
@Composable
internal fun MenuBackdrop(art: ImageBitmap?, glow: Color) {
    // (l'illustration suivante se décode encore : on garde celle d'avant, pas de trou)
    val shown = remember { mutableStateOf(art) }
    if (art != null && shown.value !== art) shown.value = art
    Box(Modifier.bleed().fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1A1247), Color(0xFF2E1A66))))) {
        Crossfade(targetState = shown.value, animationSpec = tween(400), label = "bg") { a ->
            if (a != null) Image(BitmapPainter(a), null, Modifier.fillMaxSize().blur(22.dp), contentScale = ContentScale.Crop, alpha = 0.6f)
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(M_NIGHT.copy(alpha = 0.78f), M_NIGHT.copy(alpha = 0.35f), M_NIGHT.copy(alpha = 0.92f)))))
        val t = rememberInfiniteTransition(label = "stripes").animateFloat(0f, 1f, infiniteRepeatable(tween(14000, easing = LinearEasing)), label = "t")
        // (le temps n'est lu qu'au dessin : pas de recomposition par image)
        Spacer(Modifier.fillMaxSize().drawWithCache {
            val w = size.width; val h = size.height; val band = w * 0.22f
            val stripe = Path().apply { moveTo(0f, h); lineTo(band, h); lineTo(band + h * 0.55f, 0f); lineTo(h * 0.55f, 0f); close() }
            val halo = Brush.radialGradient(listOf(glow.copy(alpha = 0.28f), Color.Transparent), center = Offset(w / 2f, h * 0.42f), radius = w * 0.75f)
            onDrawBehind {
                var x = -h - band * 2f + t.value * band * 2f
                while (x < w + band) { translate(x, 0f) { drawPath(stripe, Color.White.copy(alpha = 0.035f)) }; x += band * 2f }
                drawRect(halo)
            }
        })
    }
}

/** Bouton « console » : épais, avec une tranche sombre dessous ; il s'enfonce quand on appuie. */
@Composable
internal fun ChunkyButton(label: String, top: Color, bottom: Color, modifier: Modifier = Modifier, enabled: Boolean = true,
                          height: Dp = 64.dp, fontSize: TextUnit = 24.sp, trail: VIc? = null, onLocked: (() -> Unit)? = null, onClick: () -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    val locked by androidx.compose.runtime.rememberUpdatedState(onLocked)
    val dy by animateDpAsState(if (pressed) 6.dp else 0.dp, spring(stiffness = 1200f), label = "press")
    val shape = RoundedCornerShape(24.dp)
    Box(modifier.height(height + 7.dp).partyKeep().alpha(if (enabled) 1f else 0.45f).pointerInput(enabled) {
        detectTapGestures(onPress = { if (enabled) { pressed = true; val ok = tryAwaitRelease(); pressed = false; if (ok) onClick() }
                                      else if (locked != null && tryAwaitRelease()) locked?.invoke() })
    }) {
        Box(Modifier.fillMaxWidth().height(height).offset(y = 7.dp).clip(shape).background(lerpColor(bottom, Color.Black, 0.45f)))
        Box(Modifier.fillMaxWidth().height(height).offset(y = dy).clip(shape).background(Brush.verticalGradient(listOf(top, bottom)))
            .border(2.dp, Color.White.copy(alpha = 0.45f), shape), contentAlignment = Alignment.Center) {
            // reflet en haut du bouton
            Box(Modifier.fillMaxWidth(0.92f).height(height * 0.42f).align(Alignment.TopCenter).padding(top = 5.dp).clip(RoundedCornerShape(18.dp))
                .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.28f), Color.Transparent))))
            // éclat de lumière qui traverse le bouton de temps en temps (il appelle le doigt)
            if (enabled) {
                val shS = rememberInfiniteTransition(label = "shine").animateFloat(0f, 1f, infiniteRepeatable(tween(3200, easing = LinearEasing)), label = "s")
                Canvas(Modifier.matchParentSize()) {
                    val k = shS.value / 0.32f
                    if (k < 1f) {
                        val w = size.width; val h = size.height; val x = -w * 0.25f + w * 1.5f * k
                        val p = Path().apply { moveTo(x, 0f); lineTo(x + w * 0.09f, 0f); lineTo(x + w * 0.09f - h * 0.5f, h); lineTo(x - h * 0.5f, h); close() }
                        drawPath(p, Color.White.copy(alpha = 0.32f))
                    }
                }
            }
            Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f, fill = false)) { FitText(label, fontSize.value, weight = FontWeight.Black, italic = true, spacing = 1.5f, shadow = Shadow(Color(0x66000000), Offset(0f, 3f), 5f)) }
                if (trail != null) VIcon(trail, (fontSize.value * 0.82f).dp, modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

private fun lerpColor(a: Color, b: Color, t: Float) = Color(a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t, 1f)

@Composable
internal fun MenuHeader(title: String, step: Int, onBack: () -> Unit, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        BackButton(onBack = onBack)
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            FitText(title.uppercase(), 25f, weight = FontWeight.Black, italic = true, spacing = 1f, shadow = TITLE_SHADOW)
            // étapes : ● ○  /  ● ●
            Row(Modifier.padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                for (i in 1..3) Box(Modifier.size(width = if (i == step) 26.dp else 10.dp, height = 5.dp).clip(CircleShape).background(if (i <= step) V_GOLD else Color.White.copy(alpha = 0.3f)))
            }
        }
        trailing()
    }
}

/** Flèche ronde translucide (précédent / suivant du carrousel). */
@Composable
internal fun ArrowButton(left: Boolean, enabled: Boolean, modifier: Modifier = Modifier, fill: Color = M_GLASS, onClick: () -> Unit) {
    val name = stringResource(if (left) R.string.vroum_prev else R.string.vroum_next)
    Box(modifier.size(46.dp).semantics { contentDescription = name; role = androidx.compose.ui.semantics.Role.Button }.partyKeep().alpha(if (enabled) 1f else 0.25f).clip(CircleShape).background(fill).border(1.5.dp, Color.White.copy(alpha = 0.5f), CircleShape)
        .clickableNoRipple { if (enabled) onClick() else SoundEngine.playVvUiLocked() }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(20.dp)) {
            val w = size.width; val h = size.height
            val p = Path().apply {
                if (left) { moveTo(w * 0.66f, h * 0.12f); lineTo(w * 0.28f, h * 0.5f); lineTo(w * 0.66f, h * 0.88f) }
                else { moveTo(w * 0.34f, h * 0.12f); lineTo(w * 0.72f, h * 0.5f); lineTo(w * 0.34f, h * 0.88f) }
            }
            drawPath(p, Color.White, style = Stroke(w * 0.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** Contenu centré qui RÉTRÉCIT d'un bloc, au lieu d'être coupé, quand il est plus haut que la place disponible. */
@Composable
private fun ShrinkToFit(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, c ->
        val p = measurables.first().measure(c.copy(minWidth = 0, minHeight = 0, maxHeight = Constraints.Infinity))
        val k = if (p.height > c.maxHeight) c.maxHeight.toFloat() / p.height else 1f
        layout(c.maxWidth, c.maxHeight) { p.placeWithLayer((c.maxWidth - p.width) / 2, (c.maxHeight - p.height) / 2) { scaleX = k; scaleY = k } }
    }
}

private fun PagerState.offsetOf(page: Int): Float = abs((currentPage - page) + currentPageOffsetFraction)

/** Cliquet des carrousels (bolides, circuits, coupes) : un cran à chaque page franchie — glissé, flèches ou vignettes —,
 *  rien à l'ouverture de l'écran (le bouton qui y mène a déjà fait son bruit). */
@Composable
private fun PagerTicks(pager: PagerState) {
    LaunchedEffect(pager) { androidx.compose.runtime.snapshotFlow { pager.currentPage }.drop(1).collect { SoundEngine.playVvUiSelect() } }
}

// ---------------------------------------------------------------------------
// Écran 1 — GARAGE : le bolide en grand sur son podium, on glisse pour en changer
// ---------------------------------------------------------------------------

@Composable
internal fun GarageScreen(spr: VSprites, vehicle: Int, colors: List<Color>, onBack: () -> Unit, onPick: (Int) -> Unit, onNext: () -> Unit, title: String? = null) {
    val pager = rememberPagerState(initialPage = vehicle) { VEHICLES.size }
    val strip = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // on entend le klaxon du bolide sur lequel on s'arrête
    LaunchedEffect(pager.settledPage) { if (pager.settledPage != vehicle) onPick(pager.settledPage) }
    LaunchedEffect(pager.currentPage) { strip.animateScrollToItem((pager.currentPage - 2).coerceAtLeast(0)) }
    PagerTicks(pager)
    val cur = pager.currentPage
    val owned by Settings.vroumOwned; val look by Settings.vroumLook; val coins by Settings.coins
    val curOwned = vroumOwnsVehicle(cur, owned); val curPrice = VROUM_VEHICLE_PRICE[VEHICLES[cur].key] ?: 0
    val bob = rememberInfiniteTransition(label = "bob").animateFloat(0f, 6.2832f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "b")
    // volet des couleurs (peintures + traînées) : fermé par défaut, ouvert par le bouton de la fiche
    var paletteOpen by remember { mutableStateOf(false) }

    // le bolide en grand sur son podium (carrousel) + flèches
    val hero: @Composable (Modifier) -> Unit = { m ->
        Box(m.partyStage()) {
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 56.dp)) { page ->
                val off = pager.offsetOf(page).coerceIn(0f, 1f)
                val img = spr.fronts.getOrNull(page)
                BoxWithConstraints(Modifier.fillMaxSize().clickableNoRipple { if (page == pager.currentPage) onPick(page) else scope.launch { pager.animateScrollToPage(page) } },
                    contentAlignment = Alignment.Center) {
                    // carré le plus grand qui tient : limité par la largeur en portrait, par la hauteur en paysage
                    val side = if (maxWidth < maxHeight) maxWidth else maxHeight
                    val mine = vroumOwnsVehicle(page, owned)
                    // changement de peinture : la teinte GLISSE jusqu'à la nouvelle couleur, le bolide rebondit et une onde part de lui
                    val paint = vroumPaintOf(page, look)
                    val hue = remember { Animatable(paint.hue) }
                    val pop = remember { Animatable(0f) }
                    LaunchedEffect(paint.key) {
                        if (hue.targetValue != paint.hue) {
                            launch { pop.snapTo(1f); pop.animateTo(0f, tween(560)) }
                            val turn = ((paint.hue - hue.value) % 360f + 540f) % 360f - 180f          // par le plus court chemin
                            hue.animateTo(hue.value + turn, tween(420)); hue.snapTo(paint.hue)
                        }
                    }
                    val splash = paintColor(spr.paintBase[page], paint)
                    // podium : disque lumineux à la couleur du bolide + ombre au sol
                    Canvas(Modifier.size(side).scale(1f - 0.25f * off).alpha(1f - 0.6f * off)) {
                        val k = pop.value
                        if (k > 0.01f) {
                            // l'onde reste DANS le carré du podium : en paysage il touche le bas de l'écran, rien ne doit en déborder
                            val o = Offset(size.width / 2f, size.height * 0.47f)
                            drawCircle(Brush.radialGradient(listOf(splash.copy(alpha = 0.6f * k), Color.Transparent), center = o, radius = size.width * 0.46f), size.width * 0.46f, o)
                            drawCircle(splash.copy(alpha = 0.85f * k), size.width * (0.26f + 0.18f * (1f - k)), o, style = Stroke(size.width * 0.04f * k + 1f))
                        }
                        val c = Offset(size.width / 2f, size.height * 0.80f)
                        drawOval(Brush.radialGradient(listOf(colors[page].copy(alpha = 0.55f), Color.Transparent), center = c, radius = size.width * 0.52f),
                            topLeft = Offset(c.x - size.width * 0.52f, c.y - size.width * 0.13f), size = Size(size.width * 1.04f, size.width * 0.26f))
                        drawOval(Color.White.copy(alpha = 0.16f), topLeft = Offset(c.x - size.width * 0.40f, c.y - size.width * 0.075f), size = Size(size.width * 0.80f, size.width * 0.15f))
                        drawOval(Color.Black.copy(alpha = 0.35f), topLeft = Offset(c.x - size.width * 0.26f, c.y - size.width * 0.035f), size = Size(size.width * 0.52f, size.width * 0.07f))
                    }
                    ArtImage(img, contentScale = ContentScale.Fit,
                        colorFilter = if (mine) hueFilter(hue.value) else androidx.compose.ui.graphics.ColorFilter.tint(Color(0xE6140F2B), androidx.compose.ui.graphics.BlendMode.SrcAtop),
                        modifier = Modifier.size(side * 0.86f).scale((1f - 0.32f * off) * (1f + 0.07f * sin(pop.value * 3.1416f))).alpha(1f - 0.55f * off)
                            .graphicsLayer { translationY = (if (page == cur) sin(bob.value) * 5f - 8f else -8f) * density })
                    // bolide pas encore acheté : silhouette + cadenas
                    if (!mine) VIcon(VIc.LOCK, side * 0.2f, modifier = Modifier.alpha(1f - 0.7f * off))
                }
            }
            ArrowButton(true, cur > 0, Modifier.align(Alignment.CenterStart).padding(start = 10.dp)) { scope.launch { pager.animateScrollToPage(cur - 1) } }
            ArrowButton(false, cur < VEHICLES.size - 1, Modifier.align(Alignment.CenterEnd).padding(end = 10.dp)) { scope.launch { pager.animateScrollToPage(cur + 1) } }
        }
    }
    // fiche du bolide : son nom en grand, souligné à sa couleur, ses stats ([compact] = paysage, où la hauteur est comptée)
    val name: @Composable (Boolean) -> Unit = { compact ->
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            FitText(stringResource(VEHICLES[cur].nameRes).uppercase(), if (compact) 27f else 32f, weight = FontWeight.Black, italic = true, spacing = 1f, shadow = TITLE_SHADOW)
            Box(Modifier.padding(top = 4.dp).size(width = 86.dp, height = 6.dp).clip(CircleShape).background(Brush.horizontalGradient(listOf(colors[cur], V_GOLD))))
            StatBars(VEHICLES[cur], Modifier.padding(top = if (compact) 6.dp else 7.dp))
            // à moi : le bouton des couleurs (couleur portée + compteur de couleurs débloquées) ; sinon son prix
            if (curOwned) PaintButton(cur, spr.paintBase[cur], Modifier.padding(top = if (compact) 8.dp else 11.dp, bottom = 2.dp)) { SoundEngine.playVvUiSelect(); paletteOpen = true }
            else CoinChip(curPrice, Modifier.padding(top = 10.dp, bottom = 6.dp))
        }
    }
    // tous les bolides d'un coup d'œil : on tape pour y aller directement
    val thumbs: @Composable () -> Unit = {
        LazyRow(state = strip, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            items(VEHICLES.size) { i ->
                val sel = i == cur
                val sc by animateFloatAsState(if (sel) 1.12f else 1f, spring(dampingRatio = 0.55f), label = "thumb")
                val ride = stringResource(VEHICLES[i].nameRes)
                Box(Modifier.size(62.dp).semantics { contentDescription = ride; role = androidx.compose.ui.semantics.Role.Button }.scale(sc).clip(RoundedCornerShape(18.dp))
                    .background(if (sel) Brush.verticalGradient(listOf(colors[i], lerpColor(colors[i], Color.Black, 0.35f))) else Brush.verticalGradient(listOf(M_GLASS, M_GLASS)))
                    .border(if (sel) 3.dp else 1.dp, if (sel) Color.White else Color.White.copy(alpha = 0.25f), RoundedCornerShape(18.dp))
                    .clickableNoRipple { scope.launch { pager.animateScrollToPage(i) } }, contentAlignment = Alignment.Center) {
                    val mine = vroumOwnsVehicle(i, owned)
                    spr.fronts.getOrNull(i)?.let { Image(BitmapPainter(it), null, Modifier.fillMaxSize().padding(7.dp), contentScale = ContentScale.Fit,
                        colorFilter = if (mine) paintFilter(vroumPaintOf(i, look)) else androidx.compose.ui.graphics.ColorFilter.tint(Color(0xD9140F2B), androidx.compose.ui.graphics.BlendMode.SrcAtop)) }
                    if (!mine) VIcon(VIc.LOCK, 18.dp)
                }
            }
        }
    }
    // SUIVANT si le bolide est à moi ; sinon DÉBLOQUER (assez de pièces) ou ce qu'il manque
    val action: @Composable (Modifier) -> Unit = { m ->
        if (curOwned) ChunkyButton(stringResource(R.string.vroum_next).uppercase(), V_GREEN, V_TEAL, trail = VIc.RIGHT, modifier = m, onClick = onNext)
        else if (coins >= curPrice) ChunkyButton(stringResource(R.string.vroum_unlock, curPrice).uppercase(), Color(0xFFFFC83D), Color(0xFFE08A00), trail = VIc.COIN, modifier = m) {
            if (Settings.buyVroum("v_${VEHICLES[cur].key}", curPrice)) { SoundEngine.playVvUiConfirm(); SoundEngine.playVvFanfare(); Celebration.burst(Party.BIG); onPick(cur) } }
        else ChunkyButton(stringResource(R.string.vroum_missing, curPrice - coins).uppercase(), Color(0xFF8A8AA0), Color(0xFF5A5A70), trail = VIc.COIN, modifier = m, enabled = false,
            onLocked = { SoundEngine.playVvUiLocked() }) { }
    }
    Box(Modifier.fillMaxSize()) {
        MenuBackdrop(spr.title, colors[cur])
        BoxWithConstraints(Modifier.fillMaxSize()) {
            if (maxWidth > maxHeight) Row(Modifier.fillMaxSize()) {
                // paysage : le titre et le bolide à gauche ; à droite, sur TOUTE la hauteur, le porte-monnaie, la fiche et le
                // bouton d'action. Un téléphone couché n'a que ~280 dp de haut : le bouton d'action garde toujours sa place,
                // la fiche rétrécit d'un bloc plutôt que d'être coupée, et la bande de vignettes n'apparaît que s'il reste
                // de la place (tablette) — les flèches et le glissé changent déjà de bolide.
                Column(Modifier.weight(1.1f).fillMaxHeight()) {
                    MenuHeader(title ?: stringResource(R.string.vroum_choose), 2, onBack)
                    hero(Modifier.fillMaxWidth().weight(1f))
                }
                BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().padding(end = 8.dp)) {
                    val roomy = maxHeight >= 372.dp
                    Column(Modifier.fillMaxSize()) {
                        CoinChip(coins, Modifier.align(Alignment.End).padding(top = 16.dp, end = 8.dp))
                        ShrinkToFit(Modifier.fillMaxWidth().weight(1f)) { Column { name(!roomy); if (roomy) thumbs() } }
                        action(Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 6.dp, bottom = 8.dp))
                    }
                }
            } else Column(Modifier.fillMaxSize()) {
                MenuHeader(title ?: stringResource(R.string.vroum_choose), 2, onBack) { CoinChip(coins) }
                hero(Modifier.fillMaxWidth().weight(1f))
                name(false); thumbs()
                action(Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 12.dp, bottom = 18.dp))
            }
            // le volet des couleurs passe devant tout le reste (le bolide reste visible : au-dessus en portrait, à gauche en paysage)
            PaintSheet(paletteOpen && curOwned, cur, spr.paintBase[cur], landscape = maxWidth > maxHeight,
                onPicked = { bought -> if (bought) { SoundEngine.playVvUiConfirm(); Celebration.burst(Party.SMALL) } else SoundEngine.playVvUiSelect() }, onRefused = { SoundEngine.playVvUiLocked() },
                onClose = { SoundEngine.playVvUiBack(); paletteOpen = false })
        }
    }
}

// ---------------------------------------------------------------------------
// Écran 2 — COURSE : mode, circuit (carrousel), difficulté, GO
// ---------------------------------------------------------------------------

/** Pictogrammes dessinés (pas d'emoji) : 0 drapeau à damier, 1 infini, 2 deux joueurs, 3 cadenas. */
private fun DrawScope.modeIcon(kind: Int, col: Color) {
    val w = size.width; val h = size.height
    when (kind) {
        0 -> {
            drawLine(col, Offset(w * 0.2f, h * 0.1f), Offset(w * 0.2f, h * 0.95f), w * 0.09f, StrokeCap.Round)
            val cw = w * 0.2f; val ch = h * 0.17f
            for (r in 0..2) for (c in 0..2) if ((r + c) % 2 == 0) drawRect(col, Offset(w * 0.27f + c * cw, h * 0.12f + r * ch), Size(cw, ch))
            drawRect(col, Offset(w * 0.27f, h * 0.12f), Size(cw * 3f, ch * 3f), style = Stroke(w * 0.04f))
        }
        1 -> {
            val s = Stroke(w * 0.12f, cap = StrokeCap.Round)
            drawCircle(col, w * 0.2f, Offset(w * 0.28f, h * 0.5f), style = s); drawCircle(col, w * 0.2f, Offset(w * 0.72f, h * 0.5f), style = s)
        }
        2 -> for (x in listOf(0.3f, 0.7f)) {
            drawCircle(col, w * 0.14f, Offset(w * x, h * 0.3f))
            drawRoundRect(col, Offset(w * (x - 0.19f), h * 0.5f), Size(w * 0.38f, h * 0.42f), CornerRadius(w * 0.16f, w * 0.16f))
        }
        4 -> {   // coupe : bol, deux anses, pied, socle
            drawArc(col, 0f, 180f, true, Offset(w * 0.24f, h * -0.22f), Size(w * 0.52f, h * 0.84f))
            drawArc(col, 90f, 180f, false, Offset(w * 0.06f, h * 0.12f), Size(w * 0.3f, h * 0.3f), style = Stroke(w * 0.08f))
            drawArc(col, -90f, 180f, false, Offset(w * 0.64f, h * 0.12f), Size(w * 0.3f, h * 0.3f), style = Stroke(w * 0.08f))
            drawRect(col, Offset(w * 0.44f, h * 0.58f), Size(w * 0.12f, h * 0.2f))
            drawRoundRect(col, Offset(w * 0.26f, h * 0.78f), Size(w * 0.48f, h * 0.16f), CornerRadius(w * 0.05f, w * 0.05f))
        }
        else -> {
            drawArc(col, 180f, 180f, false, Offset(w * 0.3f, h * 0.12f), Size(w * 0.4f, h * 0.5f), style = Stroke(w * 0.11f, cap = StrokeCap.Round))
            drawRoundRect(col, Offset(w * 0.18f, h * 0.42f), Size(w * 0.64f, h * 0.5f), CornerRadius(w * 0.1f, w * 0.1f))
        }
    }
}

@Composable
private fun ModeTab(kind: Int, label: String, selected: Boolean, locked: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val sc by animateFloatAsState(if (selected) 1f else 0.94f, spring(dampingRatio = 0.6f), label = "mode")
    val shape = RoundedCornerShape(20.dp)
    Column(modifier.scale(sc).clip(shape)
        .background(if (selected) Brush.verticalGradient(listOf(V_GOLD, V_ORANGE)) else Brush.verticalGradient(listOf(M_GLASS, Color(0x1AFFFFFF))))
        .border(if (selected) 2.5.dp else 1.dp, if (selected) Color.White else Color.White.copy(alpha = 0.22f), shape)
        .clickableNoRipple(onClick).padding(vertical = 9.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val col = if (selected) M_NIGHT else Color.White.copy(alpha = if (locked) 0.45f else 0.92f)
        Canvas(Modifier.size(26.dp)) { modeIcon(if (locked) 3 else kind, col) }
        Text(label, color = col, fontWeight = FontWeight.Black, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
    }
}

@Composable
private fun StarRow(stars: Int, size: TextUnit, dim: Color = Color.White.copy(alpha = 0.3f)) {
    Row { for (k in 0 until 3) Text("★", color = if (k < stars) V_GOLD else dim, fontSize = size, style = TextStyle(fontFamily = VROUM_FONT, shadow = Shadow(Color(0x77000000), Offset(0f, 1.5f), 3f))) }
}

/** Bouton de difficulté : 1, 2 ou 3 barres allumées (langage universel des jeux), le nom, les étoiles déjà gagnées ici. */
@Composable
internal fun DiffButton(level: Int, label: String, selected: Boolean, stars: Int, enabled: Boolean, modifier: Modifier, compact: Boolean = false, onClick: () -> Unit) {
    val (c1, c2) = DIFF_COLORS[level]
    val sc by animateFloatAsState(if (selected) 1.04f else 0.96f, spring(dampingRatio = 0.6f), label = "diff")
    val shape = RoundedCornerShape(20.dp)
    Column(modifier.scale(sc).alpha(if (enabled) 1f else 0.3f).clip(shape)
        .background(if (selected) Brush.verticalGradient(listOf(c1, c2)) else Brush.verticalGradient(listOf(M_GLASS, Color(0x1AFFFFFF))))
        .border(if (selected) 2.5.dp else 1.dp, if (selected) Color.White else Color.White.copy(alpha = 0.22f), shape)
        .clickableNoRipple { if (enabled) onClick() else SoundEngine.playVvUiLocked() }.padding(vertical = if (compact) 5.dp else 9.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(width = 30.dp, height = 20.dp)) {
            val bw = size.width / 4.2f
            for (i in 0..2) {
                val bh = size.height * (0.45f + 0.275f * i)
                drawRoundRect(if (i <= level) (if (selected) Color.White else c1) else Color.White.copy(alpha = 0.22f),
                    Offset(i * bw * 1.6f, size.height - bh), Size(bw, bh), CornerRadius(bw * 0.3f, bw * 0.3f))
            }
        }
        FitText(label, 14f, weight = FontWeight.Black, modifier = Modifier.padding(top = 3.dp, start = if (compact) 4.dp else 0.dp, end = if (compact) 4.dp else 0.dp))
        if (stars >= 0) StarRow(stars, 12.sp) else if (!compact) Text(" ", fontSize = 12.sp)
    }
}

/** Record du circuit pour ce mode et cette difficulté, tiré du fantôme enregistré (temps en Course, distance en Arcade). */
private fun bestLabel(themeKey: String, endless: Boolean, diff: Int): String? {
    val v = Settings.vroumGhost(if (endless) "${themeKey}_a$diff" else "${themeKey}_$diff")?.split(";")?.getOrNull(1)?.toFloatOrNull() ?: return null
    return if (endless) "${v.toInt()} m" else "%d:%04.1f".format(java.util.Locale.US, (v / 60f).toInt(), v % 60f)
}

@Composable
private fun CircuitPager(spr: VSprites, pager: PagerState, endless: Boolean, duel: Boolean, diff: Int, starsMap: Map<String, Int>, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    PagerTicks(pager)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(horizontal = 44.dp), pageSpacing = 14.dp) { page ->
            val off = pager.offsetOf(page).coerceIn(0f, 1f)
            val th = THEMES[page]
            val shape = RoundedCornerShape(30.dp)
            Box(Modifier.fillMaxSize().padding(vertical = 6.dp).scale(1f - 0.08f * off).alpha(1f - 0.45f * off)
                .shadow(18.dp, shape, clip = false).clip(shape).background(Color(0xFF3B2F6B))
                .border(3.dp, if (off < 0.5f) Color.White else Color.White.copy(alpha = 0.25f), shape)
                .clickableNoRipple { if (page != pager.currentPage) scope.launch { pager.animateScrollToPage(page) } }) {
                ArtImage(spr.cards.getOrNull(page), Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color(0xE6000000))))
                Column(Modifier.align(Alignment.BottomStart).padding(18.dp)) {
                    Text(stringResource(th.nameRes).uppercase(), color = Color.White, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, fontSize = 25.sp, lineHeight = 27.sp,
                        letterSpacing = 0.5.sp, style = TextStyle(fontFamily = VROUM_FONT, shadow = TITLE_SHADOW))
                    // la spécificité du circuit, en une phrase
                    if (th.tip != 0) Box(Modifier.padding(top = 4.dp).clip(RoundedCornerShape(10.dp)).background(Color(0x99000000)).padding(horizontal = 9.dp, vertical = 3.dp)) {
                        Text(stringResource(th.tip), color = V_GOLD, fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 15.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    if (!duel) Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        StarRow(starsMap["${th.key}_${if (endless) "a" else "c"}$diff"] ?: 0, 22.sp)
                        bestLabel(th.key, endless, diff)?.let { rec ->
                            Box(Modifier.padding(start = 10.dp).clip(RoundedCornerShape(10.dp)).background(Color(0x66000000)).padding(horizontal = 9.dp, vertical = 3.dp)) {
                                Text(stringResource(R.string.vroum_best) + "  " + rec, color = V_GOLD, fontWeight = FontWeight.Black, fontSize = 13.sp, maxLines = 1)
                            }
                        }
                    }
                }
                Box(Modifier.align(Alignment.TopEnd).padding(12.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x77000000)).padding(horizontal = 10.dp, vertical = 3.dp)) {
                    Text("${page + 1} / ${THEMES.size}", color = Color.White, fontWeight = FontWeight.Black, fontSize = 13.sp)
                }
            }
        }
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (i in THEMES.indices) Box(Modifier.size(width = if (i == pager.currentPage) 18.dp else 6.dp, height = 7.dp).clip(CircleShape)
                .background(if (i == pager.currentPage) V_GOLD else Color.White.copy(alpha = 0.35f)).clickableNoRipple { scope.launch { pager.animateScrollToPage(i) } })
        }
    }
}

@Composable
private fun RaceOptions(diff: Int, endless: Boolean, duel: Boolean, themeKey: String, themeIdx: Int, starsMap: Map<String, Int>, unlocked: Boolean,
                        onDiff: (Int) -> Unit, onEndless: (Boolean) -> Unit, onDuel: (Boolean) -> Unit, modifier: Modifier, compact: Boolean = false) {
    Column(modifier) {
        // une phrase qui dit ce qu'on va faire (hauteur fixe : rien ne saute quand on change de mode)
        // Course : les trois MISSIONS du circuit (cochées quand elles sont réussies) ; sinon la phrase du mode
        if (!duel && !endless) Box(Modifier.fillMaxWidth().height(66.dp).padding(top = 5.dp), contentAlignment = Alignment.Center) {
            if (VroumOpts.trial) Text(stringResource(R.string.vroum_mod_trial_hint), color = Color.White.copy(alpha = 0.9f), fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 16.sp,
                textAlign = TextAlign.Center, maxLines = 3, modifier = Modifier.padding(horizontal = 12.dp))
            else MissionList(themeIdx)
        }
        else Box(Modifier.fillMaxWidth().height(40.dp).padding(top = 5.dp), contentAlignment = Alignment.Center) {
            Text(if (duel) stringResource(R.string.vroum_duel_hint) else if (endless) stringResource(R.string.vroum_mode_arcade_hint)
                 else if (!unlocked) stringResource(R.string.vroum_mode_race_hint) + "  " + stringResource(R.string.vroum_endless_locked) else stringResource(R.string.vroum_mode_race_hint),
                color = Color.White.copy(alpha = 0.85f), fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 14.sp, textAlign = TextAlign.Center, maxLines = 4, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(6.dp))
        val labels = listOf(R.string.vroum_diff_easy, R.string.vroum_diff_medium, R.string.vroum_diff_hard)
        val descs = listOf(R.string.vroum_diff_easy_desc, R.string.vroum_diff_medium_desc, R.string.vroum_diff_hard_desc)
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (i in 0..2) DiffButton(i, stringResource(labels[i]), i == diff && !duel, if (duel) -1 else (starsMap["${themeKey}_${if (endless) "a" else if (VroumOpts.trial) "t" else "c"}$i"] ?: -1), !duel, Modifier.weight(1f).fillMaxHeight(), compact) { onDiff(i) }
        }
        if (!duel) RaceMods(showTrial = !endless, showHint = !compact, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        if (!compact) Text(if (duel) " " else stringResource(descs[diff]), color = Color.White.copy(alpha = 0.85f), fontWeight = FontWeight.Medium, fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 1,
            modifier = Modifier.fillMaxWidth().padding(top = 5.dp))
    }
}

@Composable
internal fun RaceSetupScreen(spr: VSprites, vehicle: Int, themeIdx: Int, diff: Int, endless: Boolean, duel: Boolean,
                             onDiff: (Int) -> Unit, onEndless: (Boolean) -> Unit, onDuel: (Boolean) -> Unit, onBack: () -> Unit, onPlay: (Int) -> Unit) {
    val unlocked by Settings.vroumEndlessUnlocked
    val starsMap by Settings.vroumStars
    val pager = rememberPagerState(initialPage = themeIdx.coerceIn(0, THEMES.size - 1)) { THEMES.size }
    val cur = pager.currentPage
    // les circuits voisins se décodent d'avance : on glisse d'une carte à l'autre sans jamais voir de carte vide
    LaunchedEffect(cur) { spr.cards.warm(listOf(cur - 2, cur + 2, cur - 1, cur + 1, cur)) }
    val pulse = rememberInfiniteTransition(label = "go").animateFloat(1f, 1.035f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "p")
    Box(Modifier.fillMaxSize()) {
        MenuBackdrop(spr.cards.getOrNull(cur), Color(0xFF7B4DFF))
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val landscape = maxWidth > maxHeight
            val header: @Composable () -> Unit = {
                MenuHeader(stringResource(R.string.vroum_pick_level), 3, onBack) {
                    // rappel du bolide choisi : on tape dessus pour revenir au garage
                    spr.fronts.getOrNull(vehicle)?.let {
                        val ride = stringResource(R.string.vroum_choose)
                        Box(Modifier.size(50.dp).semantics { contentDescription = ride; role = androidx.compose.ui.semantics.Role.Button }.clip(CircleShape).background(M_GLASS).border(2.dp, Color.White.copy(alpha = 0.6f), CircleShape).clickableNoRipple(onBack), contentAlignment = Alignment.Center) {
                            Image(BitmapPainter(it), null, Modifier.fillMaxSize().padding(6.dp), contentScale = ContentScale.Fit)
                        }
                    }
                }
            }
            val tight = landscape && maxHeight < 480.dp
            val go: @Composable (Modifier, Dp) -> Unit = { m, high ->
                ChunkyButton(stringResource(R.string.vroum_go), V_PINK, V_ORANGE, m.graphicsLayer { scaleX = pulse.value; scaleY = pulse.value }, height = high, fontSize = if (high < 60.dp) 26.sp else 32.sp) { onPlay(cur) }
            }
            if (landscape) Column(Modifier.fillMaxSize()) {
                header()
                Row(Modifier.fillMaxSize().padding(start = 12.dp, end = 20.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    CircuitPager(spr, pager, endless, duel, diff, starsMap, Modifier.weight(1.15f).fillMaxHeight())
                    // le bouton du départ reste toujours à l'écran ; ce sont les options qui défilent si la hauteur manque
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                        RaceOptions(diff, endless, duel, THEMES[cur].key, cur, starsMap, unlocked, onDiff, onEndless, onDuel,
                            Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()), compact = tight)
                        Spacer(Modifier.height(if (tight) 8.dp else 12.dp))
                        go(Modifier.fillMaxWidth(), if (tight) 54.dp else 72.dp)
                    }
                }
            } else Column(Modifier.fillMaxSize()) {
                header()
                Spacer(Modifier.height(10.dp))
                CircuitPager(spr, pager, endless, duel, diff, starsMap, Modifier.fillMaxWidth().weight(1f))
                RaceOptions(diff, endless, duel, THEMES[cur].key, cur, starsMap, unlocked, onDiff, onEndless, onDuel, Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp))
                go(Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 12.dp, bottom = 18.dp), 72.dp)
            }
        }
    }
}

// ===========================================================================
// MENU façon Mario Kart : 1) MODE de jeu (Championnat, Course, Arcade) puis nombre de joueurs quand le mode le
// permet · 2) bolide · 3) coupe (Championnat) ou circuit (Course, Arcade).
// CHAMPIONNAT : 5 coupes de 4 courses enchaînées ; chaque course donne 0 à 3 étoiles, la coupe une NOTE GLOBALE.
// ===========================================================================

internal enum class VMode { CUP, RACE, ARCADE, KART }

internal class VCup(val key: String, val nameRes: Int, val themes: List<String>, val color: Color)

internal val CUPS = listOf(
    VCup("acorn", R.string.vroum_cup_acorn, listOf("forest", "night", "farm", "beach"), Color(0xFF58C46A)),
    VCup("sun", R.string.vroum_cup_sun, listOf("desert", "jungle", "dino", "volcano"), Color(0xFFFF8A3D)),
    VCup("snow", R.string.vroum_cup_snow, listOf("snow", "ice", "sky", "candy"), Color(0xFF5CC8FF)),
    VCup("neon", R.string.vroum_cup_neon, listOf("city", "tokyo", "cyber", "works"), Color(0xFFFF5DA2)),
    VCup("star", R.string.vroum_cup_star, listOf("ocean", "spooky", "space", "circuit"), Color(0xFFFFC83D)),
)

/** Indice (dans THEMES) du circuit n° [race] (0..3) de la coupe. */
internal fun cupThemeIdx(cup: VCup, race: Int): Int = THEMES.indexOfFirst { it.key == cup.themes[race] }.coerceAtLeast(0)

/** Note globale d'une coupe : la somme des étoiles des 4 courses (0..12) donne 0 à 3 étoiles. */
internal fun cupGlobalStars(sum: Int): Int = when { sum >= 11 -> 3; sum >= 8 -> 2; sum >= 4 -> 1; else -> 0 }

// ---------------------------------------------------------------------------
// Écran 1 — CHOIX DU MODE, façon jeu de course de console : la route du générique défile derrière (vue 3D vivante),
// cartes illustrées en biseau qui entrent l'une après l'autre, la carte choisie se redresse, s'illumine et son contour
// scintille ; bandeau du pilote, bascule 1 / 2 joueurs, gros bouton SUIVANT.
// ---------------------------------------------------------------------------

private val CARD_SHAPE = CutCornerShape(topStart = 6.dp, topEnd = 24.dp, bottomEnd = 6.dp, bottomStart = 24.dp)
private val GRAY = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/** Voile des menus posé SUR la route 3D vivante : haut et bas assombris, lueur de la couleur du mode, rayons de vitesse. */
@Composable
private fun CineScrim(glow: Color) {
    val g by androidx.compose.animation.animateColorAsState(glow, tween(450), label = "glow")
    val tS = rememberInfiniteTransition(label = "scrim").animateFloat(0f, 1f, infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "t")
    Canvas(Modifier.bleed().fillMaxSize().clipToBounds()) {
        val w = size.width; val h = size.height; val t = tS.value
        drawRect(Brush.verticalGradient(0f to Color(0xF0120C2E), 0.18f to Color(0xB8120C2E), 0.55f to Color(0x8C120C2E), 1f to Color(0xF20A0620)))
        drawRect(Brush.radialGradient(listOf(g.copy(alpha = 0.30f), Color.Transparent), center = Offset(w * 0.5f, h * 0.45f), radius = maxOf(w, h) * 0.65f))
        // bandes obliques lentes (même langage que les autres menus)
        val band = w * 0.22f; var x = -h - band * 2f + t * band * 2f
        while (x < w + band) {
            val p = Path().apply { moveTo(x, h); lineTo(x + band, h); lineTo(x + band + h * 0.55f, 0f); lineTo(x + h * 0.55f, 0f); close() }
            drawPath(p, Color.White.copy(alpha = 0.03f)); x += band * 2f
        }
    }
}

/** Illustration d'une carte : 3 = la course en 3D (dessinée) ; 0 coupe (trophée sur rayons de lumière), 1 course (route au crépuscule), 2 arcade (grille néon). */
@Composable
private fun CardArt(kind: Int, spr: VSprites, color: Color, active: Boolean, locked: Boolean, t: () -> Float, modifier: Modifier, tile: Boolean = false) {
    val img = when (kind) {
        0 -> spr.cups.getOrNull(CUPS.indexOfFirst { it.key == "star" }.coerceAtLeast(0))
        1 -> spr.title
        else -> spr.cards.getOrNull(THEMES.indexOfFirst { it.key == "cyber" })
    }
    // (l'image se fond vers la gauche sous le dégradé sombre posé par la carte)
    Box(modifier) {
        if (kind == 3) {
            Canvas(Modifier.fillMaxSize()) { kartCardArt(t(), active) }
            ArtImage(spr.fronts.getOrNull(Settings.vroumVehicle.value.coerceIn(0, VEHICLES.size - 1)), Modifier.align(if (tile) Alignment.TopEnd else Alignment.CenterEnd).padding(end = if (tile) 20.dp else 26.dp, top = if (tile) 10.dp else 0.dp).fillMaxHeight(if (tile) 0.52f else 0.62f).graphicsLayer {
                val tt = t(); translationY = size.height * (if (tile) 0.04f else 0.16f) + (if (active) sin(tt * 6.28f * 3f) * 2f * density else 0f); rotationZ = if (active) sin(tt * 6.28f) * 4f else 0f }, contentScale = ContentScale.Fit)
        } else if (kind == 0) {
            Canvas(Modifier.fillMaxSize()) {
                val c = Offset(size.width * (if (tile) 0.72f else 0.8f), size.height * (if (tile) 0.34f else 0.5f)); val r = size.maxDimension
                drawRect(Brush.radialGradient(listOf(color.copy(alpha = 0.85f), lerpColor(color, M_NIGHT, 0.6f)), center = c, radius = r * 0.7f))
                val n = 14
                for (i in 0 until n) {
                    val a0 = (i * 2f / n + (if (active) t() * 0.08f else 0f)) * 3.14159f; val a1 = a0 + 3.14159f / n * 0.55f
                    val p = Path().apply { moveTo(c.x, c.y); lineTo(c.x + kotlin.math.cos(a0) * r, c.y + kotlin.math.sin(a0) * r); lineTo(c.x + kotlin.math.cos(a1) * r, c.y + kotlin.math.sin(a1) * r); close() }
                    drawPath(p, Color.White.copy(alpha = 0.13f))
                }
            }
            ArtImage(img, Modifier.align(if (tile) Alignment.TopEnd else Alignment.CenterEnd).padding(end = if (tile) 22.dp else 14.dp, top = if (tile) 8.dp else 4.dp).fillMaxHeight(if (tile) 0.56f else 0.8f).graphicsLayer {
                val tt = t(); val b = if (active) sin(tt * 6.28f * 1.6f) * 3f else 0f; translationY = b * density; rotationZ = if (active) sin(tt * 6.28f) * 3f else 0f },
                contentScale = ContentScale.Fit, colorFilter = if (locked) GRAY else null)
        } else {
            ArtImage(img, Modifier.fillMaxSize().graphicsLayer { val z = if (active) 1.06f else 1.02f; scaleX = z; scaleY = z; clip = true },
                contentScale = ContentScale.Crop, colorFilter = if (locked) GRAY else null)
        }
    }
}

/** Grande carte de mode illustrée. Choisie : redressée, plus grande, halo et contour lumineux qui file autour. */
@Composable
private fun ModeCard(kind: Int, spr: VSprites, title: String, desc: String, selected: Boolean, locked: Boolean, color: Color, enterDelay: Int, t: () -> Float,
                     modifier: Modifier, small: Boolean = false, tile: Boolean = false, onClick: () -> Unit) {
    val sel by animateFloatAsState(if (selected) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = 320f), label = "sel")
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(enterDelay.toLong()); enter.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 180f)) }
    var pressed by remember { mutableStateOf(false) }
    val press by animateFloatAsState(if (pressed) 1f else 0f, spring(stiffness = 900f), label = "press")
    Box(modifier
        .graphicsLayer {
            val e = enter.value
            translationX = (1f - e) * size.width * 0.9f; alpha = e.coerceIn(0f, 1f)
            val sc = 0.93f + 0.07f * sel - 0.03f * press; scaleX = sc; scaleY = sc
            // les cartes au repos reculent un peu sur la droite (profondeur) ; la choisie avance et s'incline légèrement
            translationX += (1f - sel) * 10f * density; rotationZ = -1.1f * sel
        }
        .shadow((4f + 14f * sel).dp, CARD_SHAPE, clip = false, ambientColor = color, spotColor = color)
        .clip(CARD_SHAPE)
        .background(Brush.horizontalGradient(listOf(lerpColor(color, M_NIGHT, 0.55f - 0.25f * sel), lerpColor(color, M_NIGHT, 0.82f))))
        .pointerInput(Unit) { detectTapGestures(onPress = { pressed = true; val ok = tryAwaitRelease(); pressed = false; if (ok) onClick() }) }
    ) {
        CardArt(kind, spr, color, selected, locked, t, Modifier.fillMaxSize().alpha(if (locked) 0.45f else 0.55f + 0.45f * sel), tile)
        // lisibilité du texte : dégradé sombre à gauche (en bas quand la carte est presque carrée)
        Box(Modifier.matchParentSize().background(if (tile) Brush.verticalGradient(0.30f to Color.Transparent, 0.62f to Color(0xB0120C2E), 1f to Color(0xF5120C2E))
            else Brush.horizontalGradient(0f to Color(0xF0120C2E), 0.38f to Color(0xA6120C2E), 0.75f to Color.Transparent)))
        // contour : fin quand la carte dort, lumineux et animé (un éclat qui en fait le tour) quand elle est choisie
        Canvas(Modifier.matchParentSize()) {
            val o = CARD_SHAPE.createOutline(size, layoutDirection, this)
            val sw = (1.2f + 2.3f * sel) * density
            drawOutline(o, Color.White.copy(alpha = 0.18f + 0.5f * sel), style = Stroke(sw))
            if (sel > 0.05f) {
                val ang = t() * 6.2832f
                val cx = size.width / 2f; val cy = size.height / 2f; val r = size.maxDimension
                drawOutline(o, Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = sel), V_GOLD.copy(alpha = sel), Color.Transparent),
                    start = Offset(cx + kotlin.math.cos(ang) * r, cy + kotlin.math.sin(ang) * r), end = Offset(cx - kotlin.math.cos(ang) * r * 0.2f, cy - kotlin.math.sin(ang) * r * 0.2f)), style = Stroke(sw * 1.6f))
            }
        }
        val badge: @Composable () -> Unit = {
            Box(Modifier.size(if (small) 40.dp else 50.dp).graphicsLayer { rotationZ = -8f }.clip(CutCornerShape(12.dp))
                .background(if (selected) Brush.verticalGradient(listOf(Color.White, Color(0xFFE6E0FF))) else Brush.verticalGradient(listOf(Color(0x40FFFFFF), Color(0x1AFFFFFF)))),
                contentAlignment = Alignment.Center) {
                if (kind == 3) Text("3D", color = if (selected) lerpColor(color, M_NIGHT, 0.35f) else Color.White.copy(alpha = 0.92f), fontWeight = FontWeight.Black, fontSize = if (small) 17.sp else 21.sp, maxLines = 1, softWrap = false, modifier = Modifier.graphicsLayer { rotationZ = 8f }, style = TextStyle(fontFamily = VROUM_FONT))
                else Canvas(Modifier.size(if (small) 24.dp else 30.dp).graphicsLayer { rotationZ = 8f }) { modeIcon(if (locked) 3 else kind.let { listOf(4, 0, 1)[it] }, if (selected) lerpColor(color, M_NIGHT, 0.35f) else Color.White.copy(alpha = 0.92f)) }
            }
        }
        if (tile) {
            // carte presque carrée (écran couché) : l'illustration en haut, le nom sur toute la largeur en bas
            Box(Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 12.dp)) { badge() }
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 9.dp)) {
                FitText(title.uppercase(), if (small) 20f else 27f, weight = FontWeight.Black, italic = true, spacing = 0.5f, shadow = TITLE_SHADOW)
                if (!small || locked) CardHint(desc, small)
            }
        } else Row(Modifier.fillMaxSize().padding(start = if (small) 10.dp else 16.dp, end = if (small) 8.dp else 12.dp, top = if (small) 4.dp else 8.dp, bottom = if (small) 4.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
            badge()
            // le texte laisse la droite à l'illustration (ni le trophée ni le bolide ne passent sous les mots)
            Column(Modifier.weight(1f).padding(start = if (small) 9.dp else 12.dp, end = if (small) 60.dp else if (kind == 3) 104.dp else 78.dp)) {
                // petit écran : le nom seul, sauf pour dire comment ouvrir une carte fermée
                FitText(title.uppercase(), if (!small) 27f else if (locked) 17f else 20f, weight = FontWeight.Black, italic = true, spacing = 0.5f, shadow = TITLE_SHADOW)
                if (!small || locked) CardHint(desc, small)
            }
        }
        // pastille « choisi » (coche dessinée) dans le coin
        if (sel > 0.02f) Box(Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 16.dp).size(26.dp).graphicsLayer { scaleX = sel; scaleY = sel }
            .clip(CircleShape).background(V_GOLD).border(2.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(14.dp)) {
                val p = Path().apply { moveTo(size.width * 0.12f, size.height * 0.55f); lineTo(size.width * 0.42f, size.height * 0.82f); lineTo(size.width * 0.9f, size.height * 0.18f) }
                drawPath(p, M_NIGHT, style = Stroke(size.width * 0.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

/** La phrase d'une carte : elle rétrécit un peu si la place manque, et s'efface plutôt que de finir coupée. */
@Composable
private fun CardHint(text: String, small: Boolean) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val top = if (small) 11f else 13f
        var sp by remember(text, small, maxWidth, maxHeight) { mutableStateOf(top) }; var state by remember(text, small, maxWidth, maxHeight) { mutableStateOf(0) }
        if (state < 2) Text(text, color = Color.White.copy(alpha = 0.92f), fontWeight = FontWeight.SemiBold, fontSize = sp.sp, lineHeight = (sp * 1.14f).sp, maxLines = 3, overflow = TextOverflow.Clip,
            modifier = Modifier.fillMaxWidth().alpha(if (state == 1) 1f else 0f), style = TextStyle(shadow = Shadow(Color(0xAA000000), Offset(0f, 1.5f), 3f)),
            onTextLayout = { l -> val cut = (0 until l.lineCount - 1).any { i -> val e = l.getLineEnd(i); e in 1 until text.length && !text[e - 1].isWhitespace() && text[e - 1] != '-' }
                if (l.hasVisualOverflow || cut) { if (sp > 9.6f) sp *= 0.94f else state = 2 } else state = 1 })
    }
}

/** Bandeau du pilote : son bolide dans un écusson à la couleur de son rang, le rang, la progression, étoiles, pièces, album. */
@Composable
private fun PilotBanner(spr: VSprites, vehicle: Int, modifier: Modifier, narrow: Boolean = false, onClick: () -> Unit) {
    val total by Settings.vroumCoinsTotal
    val coins by Settings.coins
    val look by Settings.vroumLook
    val stickers by Settings.vroumStickers
    val rank = vroumRank(total)
    val col = VROUM_RANK_COLORS[rank]
    val next = VROUM_RANKS.getOrNull(rank + 1)
    val frac = if (next == null) 1f else ((total - VROUM_RANKS[rank]).toFloat() / (next - VROUM_RANKS[rank])).coerceIn(0f, 1f)
    val shape = CutCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomEnd = 4.dp, bottomStart = 18.dp)
    Row(modifier.height(70.dp).clip(shape).clickableNoRipple(onClick)
        .background(Brush.horizontalGradient(listOf(Color(0xE61B1240), Color(0xCC2A1A5C))))
        .border(1.5.dp, Brush.horizontalGradient(listOf(col, col.copy(alpha = 0.2f))), shape)
        .padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        // écusson incliné du bolide
        Box(Modifier.fillMaxHeight().width(if (narrow) 58.dp else 78.dp).clip(CutCornerShape(topEnd = 18.dp, bottomStart = 18.dp))
            .background(Brush.linearGradient(listOf(col, lerpColor(col, M_NIGHT, 0.55f)))), contentAlignment = Alignment.Center) {
            spr.fronts.getOrNull(vehicle)?.let {
                Image(BitmapPainter(it), null, Modifier.padding(6.dp), contentScale = ContentScale.Fit, colorFilter = paintFilter(vroumPaintOf(vehicle, look)))
            }
        }
        Column(Modifier.weight(1f).padding(start = if (narrow) 8.dp else 12.dp)) {
            if (!narrow) FitText(stringResource(R.string.vroum_licence).uppercase(), 10f, color = col, weight = FontWeight.Black, spacing = 2f)
            FitText(stringResource(VROUM_RANK_NAMES[rank]).uppercase(), 20f, weight = FontWeight.Black, italic = true, shadow = TITLE_SHADOW)
            Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(6.dp).clip(CircleShape).background(Color(0x33FFFFFF))) {
                Box(Modifier.fillMaxWidth(frac.coerceAtLeast(0.03f)).fillMaxHeight().clip(CircleShape).background(Brush.horizontalGradient(listOf(col, V_GOLD))))
            }
        }
        Column(Modifier.padding(start = if (narrow) 6.dp else 12.dp), horizontalAlignment = Alignment.End) {
            Row { for (k in 1..5) VIcon(VIc.STAR, 12.dp, if (k <= rank) V_GOLD else Color(0x40FFFFFF)) }
            CoinChip(coins, Modifier.padding(top = 4.dp))
            Text(stringResource(R.string.vroum_album_short).uppercase() + " ${stickers.size}/$VROUM_STICKER_TOTAL", color = Color.White.copy(alpha = 0.7f),
                fontWeight = FontWeight.Black, fontSize = 9.sp, letterSpacing = 1.sp, maxLines = 1, modifier = Modifier.padding(top = 3.dp), style = TextStyle(fontFamily = VROUM_FONT))
        }
    }
}

/** Bascule 1 joueur / 2 joueurs : une capsule, un curseur lumineux qui glisse d'un côté à l'autre. */
@Composable
private fun PlayersToggle(players: Int, duoAllowed: Boolean, label1: String, label2: String, modifier: Modifier, onPick: (Int) -> Unit) {
    val pos by animateFloatAsState(if (players == 2 && duoAllowed) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 420f), label = "seg")
    val shape = RoundedCornerShape(22.dp)
    BoxWithConstraints(modifier.height(58.dp).clip(shape).background(Color(0xB30E0826)).border(1.5.dp, Color.White.copy(alpha = 0.2f), shape).padding(5.dp)) {
        val half = maxWidth / 2
        Box(Modifier.offset(x = half * pos).width(half).fillMaxHeight().shadow(8.dp, RoundedCornerShape(18.dp), spotColor = V_CYAN).clip(RoundedCornerShape(18.dp))
            .background(Brush.verticalGradient(listOf(V_CYAN, V_BLUE))).border(2.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(18.dp)))
        Row(Modifier.fillMaxSize()) {
            for (n in 1..2) {
                val on = (n == 1 && pos < 0.5f) || (n == 2 && pos >= 0.5f)
                val enabled = n == 1 || duoAllowed
                Row(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 8.dp).alpha(if (enabled) 1f else 0.35f).clickableNoRipple { if (enabled) onPick(n) else SoundEngine.playVvUiLocked() },
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(width = if (n == 2) 32.dp else 18.dp, height = 22.dp)) {
                        val h = size.height; val u = if (n == 2) size.width / 2f else size.width
                        val c = if (on) Color.White else Color.White.copy(alpha = 0.75f)
                        for (i in 0 until n) { val cx = u * (i + 0.5f)
                            drawCircle(c, h * 0.2f, Offset(cx, h * 0.24f))
                            drawRoundRect(c, Offset(cx - u * 0.36f, h * 0.5f), Size(u * 0.72f, h * 0.5f), CornerRadius(u * 0.3f, u * 0.3f)) }
                    }
                    Box(Modifier.weight(1f, fill = false).padding(start = 8.dp)) {
                        FitText((if (n == 1) label1 else label2).uppercase(), 16f, color = if (on) Color.White else Color.White.copy(alpha = 0.8f), weight = FontWeight.Black, italic = true)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ModeSelectScreen(spr: VSprites, vehicle: Int, mode: VMode, players: Int, onMode: (VMode) -> Unit, onPlayers: (Int) -> Unit, onBack: () -> Unit, onAlbum: () -> Unit, onNext: () -> Unit) {
    val unlocked by Settings.vroumEndlessUnlocked
    val glow = when (mode) { VMode.CUP -> V_GOLD; VMode.RACE -> V_PINK; VMode.ARCADE -> V_CYAN; VMode.KART -> Color(0xFFB565FF) }
    val tState = rememberInfiniteTransition(label = "modes").animateFloat(0f, 1f, infiniteRepeatable(tween(4000, easing = LinearEasing)), label = "t")
    val t = { tState.value }
    Box(Modifier.fillMaxSize()) {
        CineScrim(glow)
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val landscape = maxWidth > maxHeight
            // petits écrans : les quatre cartes se serrent (deux par deux quand l'écran est couché)
            val small = if (landscape) maxHeight < 480.dp else maxHeight < 720.dp
            val narrow = landscape && maxWidth < 700.dp
            val one: @Composable (Int, Modifier) -> Unit = { k, m -> when (k) {
                    0 -> ModeCard(0, spr, stringResource(R.string.vroum_cup), stringResource(R.string.vroum_cup_hint), mode == VMode.CUP, false, Color(0xFFFFB300), 60, t,
                        m, small, landscape) { onMode(VMode.CUP) }
                    1 -> ModeCard(1, spr, stringResource(R.string.vroum_race), stringResource(R.string.vroum_mode_race_hint), mode == VMode.RACE, false, V_PINK, 150, t,
                        m, small, landscape) { onMode(VMode.RACE) }
                    2 -> ModeCard(2, spr, stringResource(R.string.vroum_endless), if (unlocked) stringResource(R.string.vroum_mode_arcade_hint) else stringResource(R.string.vroum_endless_locked),
                        mode == VMode.ARCADE, !unlocked, Color(0xFF39A8FF), 240, t, m, small, landscape) { if (unlocked) onMode(VMode.ARCADE) else SoundEngine.playVvUiLocked() }
                    else -> ModeCard(3, spr, stringResource(R.string.vroum_3d), stringResource(R.string.vroum_3d_hint), mode == VMode.KART, false, Color(0xFF8A3FF0), 330, t, m, small, landscape) { onMode(VMode.KART) }
            } }
            val cards: @Composable (Modifier) -> Unit = { m ->
                Column(m, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (landscape) for (r in 0..1) Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) { for (k in 0..1) one(r * 2 + k, Modifier.weight(1f).fillMaxHeight()) }
                    else for (k in 0..3) one(k, Modifier.fillMaxWidth().weight(1f))
                }
            }
            val bottom: @Composable (Modifier) -> Unit = { m ->
                Column(m) {
                    // deux joueurs : seulement en Course (écran partagé)
                    PlayersToggle(if (mode == VMode.RACE) players else 1, mode == VMode.RACE, stringResource(R.string.vroum_players_1), stringResource(R.string.vroum_duel),
                        Modifier.fillMaxWidth()) { onPlayers(it) }
                    ChunkyButton(stringResource(R.string.vroum_next).uppercase(), V_GREEN, V_TEAL, trail = VIc.RIGHT, height = 66.dp, fontSize = 26.sp,
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp), onClick = onNext)
                }
            }
            if (landscape) Column(Modifier.fillMaxSize()) {
                MenuHeader(stringResource(R.string.vroum_pick_mode), 1, onBack)
                Row(Modifier.fillMaxSize().padding(start = 16.dp, end = 20.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    cards(Modifier.weight(if (small) 1.05f else 1.25f).fillMaxHeight())
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                        PilotBanner(spr, vehicle, Modifier.fillMaxWidth().padding(bottom = 12.dp), narrow, onAlbum); bottom(Modifier.fillMaxWidth())
                    }
                }
            } else Column(Modifier.fillMaxSize()) {
                MenuHeader(stringResource(R.string.vroum_pick_mode), 1, onBack)
                PilotBanner(spr, vehicle, Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp), onClick = onAlbum)
                cards(Modifier.fillMaxWidth().weight(1f).padding(start = 16.dp, end = 16.dp, top = 12.dp))
                bottom(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp))
            }
        }
    }
}

/** Vignette d'un circuit dans une carte de coupe (image + nom, et ses étoiles si on en donne). */
@Composable
private fun CupRaceThumb(spr: VSprites, themeIdx: Int, n: Int, stars: Int, modifier: Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Box(modifier.clip(shape).background(Color(0xFF3B2F6B)).border(1.5.dp, Color.White.copy(alpha = 0.55f), shape)) {
        ArtImage(spr.thumbs.getOrNull(themeIdx), Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color(0xE6000000))))
        Box(Modifier.align(Alignment.TopStart).padding(5.dp).size(22.dp).clip(CircleShape).background(Color(0xCC000000)), contentAlignment = Alignment.Center) {
            Text("$n", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp)
        }
        Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 7.dp, vertical = 5.dp)) {
            if (stars >= 0) StarRow(stars, 13.sp)
            FitWords(stringResource(THEMES[themeIdx].nameRes), 12f, 2)
        }
    }
}

/**
 * Écran 3 du Championnat — LA CARTE DU MONDE (VroumMap.kt) en fond, et par-dessus : la coupe choisie (trophée, nom, note, ses
 * quatre courses), la difficulté, les variantes et le départ, toujours visible. On choisit en touchant une île, avec les
 * flèches ou en glissant : le bolide y roule.
 */
@Composable
internal fun CupSelectScreen(spr: VSprites, vehicle: Int, cupIdx: Int, diff: Int, onDiff: (Int) -> Unit, onBack: () -> Unit, onPlay: (Int) -> Unit) {
    val starsMap by Settings.vroumStars
    val look by Settings.vroumLook
    var cur by remember { mutableIntStateOf(cupIdx.coerceIn(0, CUPS.size - 1)) }
    val pick: (Int) -> Unit = { i -> if (i in CUPS.indices && i != cur) { cur = i; SoundEngine.playVvUiSelect() } else if (i != cur) SoundEngine.playVvUiLocked() }
    val noted = remember(starsMap, diff) { IntArray(CUPS.size) { starsMap["cup_${CUPS[it].key}_$diff"] ?: 0 } }
    val best = remember(starsMap) { IntArray(CUPS.size) { c -> (0..2).maxOf { d -> starsMap["cup_${CUPS[c].key}_$d"] ?: 0 } } }
    // les vignettes de la coupe suivante, et l'illustration de la course qui va démarrer
    LaunchedEffect(cur) {
        for (c in intArrayOf(cur + 1, cur - 1, cur)) CUPS.getOrNull(c)?.let { cup -> for (r in 0..3) spr.thumbs.warm(cupThemeIdx(cup, r)) }
        for (c in intArrayOf(cur + 1, cur)) CUPS.getOrNull(c)?.let { spr.cards.warm(cupThemeIdx(it, 0)) }
    }
    val pulse = rememberInfiniteTransition(label = "goCup").animateFloat(1f, 1.035f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "p")
    var focus by remember { mutableStateOf(Rect.Zero) }
    Box(Modifier.fillMaxSize()) {
        VroumWorldMap(spr, vehicle, remember(vehicle, look) { paintFilter(vroumPaintOf(vehicle, look)) }, cur, noted, best, focus, pick, Modifier.bleed())
        // le haut de la carte s'assombrit un peu sous le titre
        Box(Modifier.bleed().fillMaxSize()) { Box(Modifier.fillMaxWidth().height(150.dp).background(Brush.verticalGradient(listOf(Color(0xB30F1C46), Color.Transparent)))) }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val landscape = maxWidth > maxHeight
            val tight = landscape && maxHeight < 480.dp
            val low = !landscape && maxHeight < 680.dp
            val big = maxHeight > 900.dp || (landscape && maxHeight > 640.dp)
            val header: @Composable () -> Unit = {
                MenuHeader(stringResource(R.string.vroum_pick_cup), 3, onBack) {
                    spr.fronts.getOrNull(vehicle)?.let {
                        val ride = stringResource(R.string.vroum_choose)
                        Box(Modifier.size(50.dp).semantics { contentDescription = ride; role = androidx.compose.ui.semantics.Role.Button }.clip(CircleShape).background(Color(0x55120C2E)).border(2.dp, Color.White.copy(alpha = 0.6f), CircleShape).clickableNoRipple(onBack), contentAlignment = Alignment.Center) {
                            Image(BitmapPainter(it), null, Modifier.fillMaxSize().padding(6.dp), contentScale = ContentScale.Fit, colorFilter = paintFilter(vroumPaintOf(vehicle, look)))
                        }
                    }
                }
            }
            // la fenêtre sur la carte : c'est là que la caméra cadre l'île (le doigt passe au travers, sauf sur les flèches)
            val window: @Composable (Modifier) -> Unit = { m ->
                Box(m.onGloballyPositioned { focus = it.boundsInRoot() }) {
                    ArrowButton(true, cur > 0, Modifier.align(Alignment.CenterStart).padding(start = 10.dp), Color(0x8C1B1240)) { pick(cur - 1) }
                    ArrowButton(false, cur < CUPS.size - 1, Modifier.align(Alignment.CenterEnd).padding(end = 10.dp), Color(0x8C1B1240)) { pick(cur + 1) }
                }
            }
            val title: @Composable (Modifier) -> Unit = { m ->
                Row(m, verticalAlignment = Alignment.CenterVertically) {
                    ArtImage(spr.cups.getOrNull(cur), Modifier.size(if (tight) 38.dp else if (low) 42.dp else 54.dp), contentScale = ContentScale.Fit)
                    Box(Modifier.weight(1f).padding(horizontal = if (tight) 6.dp else 10.dp)) { FitText(stringResource(CUPS[cur].nameRes).uppercase(), if (big) 28f else 23f, weight = FontWeight.Black, italic = true, shadow = TITLE_SHADOW) }
                    StarRow(noted[cur], if (tight) 17.sp else if (low) 22.sp else 27.sp)
                }
            }
            // ses quatre courses, dans l'ordre
            val races: @Composable (Modifier, Dp) -> Unit = { m, high ->
                Row(m, horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (n in 0..3) CupRaceThumb(spr, cupThemeIdx(CUPS[cur], n), n + 1, -1, Modifier.weight(1f).height(high)) }
            }
            val options: @Composable () -> Unit = {
                val labels = listOf(R.string.vroum_diff_easy, R.string.vroum_diff_medium, R.string.vroum_diff_hard)
                Row(Modifier.fillMaxWidth().padding(top = 4.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (i in 0..2) DiffButton(i, stringResource(labels[i]), i == diff, starsMap["cup_${CUPS[cur].key}_$i"] ?: -1, true, Modifier.weight(1f).fillMaxHeight(), tight || low) { onDiff(i) }
                }
                RaceMods(showTrial = false, showHint = !tight && !low, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                Text(stringResource(R.string.vroum_cup_hint), color = Color.White.copy(alpha = 0.85f), fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 14.sp, textAlign = TextAlign.Center, maxLines = 2,
                    modifier = Modifier.fillMaxWidth().padding(top = 5.dp))
            }
            val go: @Composable () -> Unit = {
                val small = tight || low
                ChunkyButton(stringResource(R.string.vroum_go), V_PINK, V_ORANGE, Modifier.fillMaxWidth().padding(top = if (small) 6.dp else 10.dp).graphicsLayer { scaleX = pulse.value; scaleY = pulse.value },
                    height = if (small) 54.dp else 72.dp, fontSize = if (small) 26.sp else 32.sp) { onPlay(cur) }
            }
            if (landscape) Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(1.2f).fillMaxHeight()) {
                    header()
                    window(Modifier.fillMaxWidth().weight(1f))
                    Box(Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, bottom = 10.dp).clip(RoundedCornerShape(20.dp)).background(Color(0x8C1B1240)).padding(6.dp)) { races(Modifier.fillMaxWidth(), if (tight) 58.dp else 104.dp) }
                }
                Column(Modifier.weight(1f).fillMaxHeight().mapPanel(left = true).padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 10.dp), verticalArrangement = Arrangement.Center) {
                    title(Modifier.fillMaxWidth())
                    Spacer(Modifier.height(if (tight) 6.dp else 18.dp))
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) { options() }
                    go()
                }
            } else Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                header()
                window(Modifier.fillMaxWidth().weight(1f))
                Column(Modifier.fillMaxWidth().mapPanel(left = false), horizontalAlignment = Alignment.CenterHorizontally) {
                    Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = if (low) 8.dp else 12.dp, bottom = if (low) 8.dp else 14.dp)) {
                        title(Modifier.fillMaxWidth())
                        races(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = if (low) 8.dp else 12.dp), if (low) 60.dp else if (big) 118.dp else 82.dp)
                        options()
                        go()
                    }
                }
            }
        }
    }
}

/** Panneau de verre sombre posé sur la carte ; son fond se prolonge derrière les barres du système. [left] : arrondi à gauche. */
private fun Modifier.mapPanel(left: Boolean): Modifier = this.drawBehind {
    val r = 28.dp.toPx(); val over = 400.dp.toPx()
    val o = if (left) Offset(0f, -over) else Offset(-over, 0f); val s = if (left) Size(size.width + over, size.height + 2 * over) else Size(size.width + 2 * over, size.height + over)
    if (left) {
        drawRect(Brush.horizontalGradient(listOf(Color(0xD61B1240), Color(0xF0120C2E)), 0f, size.width), o, s)
        drawRect(Color.White.copy(alpha = 0.35f), o, Size(1.5.dp.toPx(), s.height))
    } else {
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xDB1B1240), Color(0xF5120C2E)), 0f, size.height), Offset(0f, 0f), Size(size.width, size.height + over), CornerRadius(r, r))
        drawRoundRect(Color.White.copy(alpha = 0.35f), Offset(0f, 0f), Size(size.width, size.height + over), CornerRadius(r, r), style = Stroke(1.5.dp.toPx()))
    }
}

/** Texte centré sur deux ou trois lignes qui rétrécit jusqu'à ce qu'aucun mot ne soit coupé en deux. */
@Composable
private fun FitWords(text: String, maxSp: Float, maxLines: Int, modifier: Modifier = Modifier) {
    var sp by remember(text, maxSp) { mutableStateOf(maxSp) }
    var fits by remember(text, maxSp) { mutableStateOf(false) }
    Text(text, color = Color.White, fontWeight = FontWeight.Black, fontSize = sp.sp, lineHeight = (sp * 1.08f).sp, maxLines = maxLines, modifier = modifier.alpha(if (fits) 1f else 0f),
        style = TextStyle(fontFamily = VROUM_FONT, shadow = Shadow(Color(0xCC000000), Offset(0f, 1.5f), 3f)),
        onTextLayout = { l ->
            val cut = (0 until l.lineCount - 1).any { i -> val e = l.getLineEnd(i); e in 1 until text.length && !text[e - 1].isWhitespace() && text[e - 1] != '-' }
            if ((cut || l.hasVisualOverflow) && sp > maxSp * 0.55f) sp *= 0.94f else fits = true
        })
}

/** Texte sur UNE ligne, jamais coupé : la taille part de [maxSp] et rétrécit tant que le texte déborde (« CHOISIS TON
 *  BOLIDE », « Résultats de la coupe »… tiennent aussi sur un petit téléphone et dans les langues longues). */
@Composable
internal fun FitText(text: String, maxSp: Float, color: Color = Color.White, weight: FontWeight = FontWeight.ExtraBold, italic: Boolean = false,
                     spacing: Float = 0f, shadow: Shadow? = null, modifier: Modifier = Modifier) {
    var sp by remember(text, maxSp) { mutableStateOf(maxSp) }
    var fits by remember(text, maxSp) { mutableStateOf(false) }
    Text(text, color = color, fontWeight = weight, fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal, fontSize = sp.sp,
        letterSpacing = (spacing * sp / maxSp).sp, maxLines = 1, softWrap = false, style = TextStyle(fontFamily = VROUM_FONT, shadow = shadow),
        modifier = modifier.alpha(if (fits) 1f else 0f),
        onTextLayout = { if (it.hasVisualOverflow && sp > maxSp * 0.5f) sp *= 0.93f else fits = true })
}
