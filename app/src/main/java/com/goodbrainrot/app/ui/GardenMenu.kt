package com.goodbrainrot.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.ui.garden.GMode
import com.goodbrainrot.app.ui.garden.GTool
import com.goodbrainrot.app.ui.garden.GardenMenuPreview
import com.goodbrainrot.app.ui.garden.toolById
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// ===========================================================================
// Jardinier Zen — écran de choix du mode.
// Fond de sable ratissé (jardin sec) ; trois cartes dont la fenêtre montre le VRAI jardin 3D du mode, vivant
// (garden/GardenMenuPreview.kt : une surface GL derrière l'interface, le menu y découpe les fenêtres) ;
// gros boutons Jouer, choix Facile / Classique de la Tranche, pièces et série en pastilles, outil en main
// dessiné avec l'accès à l'Atelier. Entrée échelonnée, retour au toucher, mouvement discret (pétales, flamme).
// Aucun émoji : toutes les icônes sont dessinées.
// ===========================================================================

private val GM_FONT = FontFamily(Font(R.font.rubik_medium, FontWeight.Medium), Font(R.font.rubik_bold, FontWeight.Bold), Font(R.font.rubik_black, FontWeight.Black))
private val GM_INK = Color(0xFF1B2A22)
private val GM_PILL = Color(0xD9261F3A); private val GM_EDGE = Color(0x66FFFFFF)
private val GM_GOLD = Color(0xFFFFD23F)
private val GM_CREAM = Color(0xFFFFF8E8)
private val SAND_TOP = Color(0xFFF1E8D3); private val SAND_BOT = Color(0xFFE3D4B3)
private val SAND_GROOVE = Color(0xFFCDBB95); private val SAND_RIDGE = Color(0xFFFBF6EA)

private fun gmDay(): Int = (System.currentTimeMillis() / 86_400_000L).toInt()

/** Début (s) de l'entrée de chaque élément : en-tête, cartes 0..2, pied. */
private const val T_HEAD = 0f
private fun tCard(i: Int) = 0.10f + i * 0.11f
private const val T_FOOT = 0.42f
private const val ENTER = 0.55f

private fun easeOutBack(x: Float): Float { val t = x.coerceIn(0f, 1f) - 1f; return 1f + 2.70158f * t * t * t + 1.70158f * t * t }
private fun easeOut(x: Float): Float { val t = 1f - x.coerceIn(0f, 1f); return 1f - t * t * t }
private fun elastic(x: Float): Float = if (x <= 0f) 0f else if (x >= 1f) 1f else 1f - kotlin.math.exp(-6.5f * x) * cos(x * 12f)

/** Horloge de l'écran (lue seulement pendant le dessin : rien n'est recomposé à chaque image) + moments où chaque fenêtre s'ouvre. */
private class GmClock {
    val t = mutableFloatStateOf(0f)
    val reveal = FloatArray(3) { -1f }
}

/** Objets de dessin réutilisés (aucune allocation pendant l'animation). */
private class GmInk(val dp: Float) {
    val p = Path(); val p2 = Path()
    val s1 = Stroke(width = 1f * dp); val s15 = Stroke(width = 1.5f * dp, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val s3 = Stroke(width = 3f * dp, cap = StrokeCap.Round, join = StrokeJoin.Round)
    /** Trait d'icône dont l'épaisseur suit la taille de l'icône (recréé seulement si la taille change). */
    private var ksz = -1f; var ks = Stroke(1f)
    fun k(size: Float): Stroke { if (size != ksz) { ksz = size; ks = Stroke(width = size * 0.045f, cap = StrokeCap.Round, join = StrokeJoin.Round) }; return ks }
    /** Reflet qui balaie une carte (bande verticale ; déplacée et inclinée au dessin). */
    val glint = Brush.horizontalGradient(0f to Color.Transparent, 0.5f to Color(0x99FFFFFF), 1f to Color.Transparent, startX = 0f, endX = 70f * dp)
}

@Composable
internal fun GardenMenu(onBack: () -> Unit, onWorkshop: () -> Unit, onPlay: (GMode, Boolean) -> Unit) {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val coins by Settings.coins
    val streak by Settings.gardenStreak
    val toolId by Settings.gardenActiveTool
    val tool = toolById(toolId)
    val preview = remember { GardenMenuPreview(ctx, tool, gmDay()) }
    val clock = remember { GmClock() }
    val ink = remember(density.density) { GmInk(density.density) }
    var glOrigin by remember { mutableStateOf(Offset.Zero) }

    // surface GL : pause quand l'app passe en arrière-plan, arrêt quand le menu s'en va (la vue est alors détruite)
    DisposableEffect(preview) { onDispose { preview.onPause() } }
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(preview, lifecycleOwner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            when (e) {
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> preview.onPause()
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> preview.onResume()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(preview) {
        var t0 = -1L
        while (true) withFrameNanos { n ->
            if (t0 < 0L) t0 = n
            val t = (n - t0) / 1_000_000_000f
            clock.t.floatValue = t
            // une fenêtre s'ouvre quand sa scène est prête ET que sa carte est arrivée
            val m = preview.readyMask
            for (i in 0 until 3) if (clock.reveal[i] < 0f && (m and (1 shl i)) != 0) clock.reveal[i] = max(t, tCard(i) + ENTER * 0.8f)
        }
    }

    val sEasy = stringResource(R.string.gz_slice_easy)
    val sClassic = stringResource(R.string.gz_menu_classic)
    val sPlay = stringResource(R.string.gz_menu_play)

    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { preview.view.also { it.onResume() } }, modifier = Modifier.fillMaxSize().onGloballyPositioned { glOrigin = it.positionInRoot() })
        // tout le menu dans un calque à part : les cartes y EFFACENT le sable à l'endroit de leur fenêtre (la 3D apparaît dessous)
        BoxWithConstraints(Modifier.bleed().fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.sandBackdrop(clock, ink)) {
            val land = maxWidth > maxHeight
            val header: @Composable (Modifier) -> Unit = { mod ->
                Row(mod.graphicsLayer {
                    val e = easeOut((clock.t.floatValue - T_HEAD) / 0.45f)
                    translationY = (1f - e) * -28f * density.density; alpha = e
                }, verticalAlignment = Alignment.CenterVertically) {
                    BackButton(onBack = onBack)
                    // paysage : le titre prend la place qui reste et rétrécit au besoin (russe, italien : jamais collé aux pastilles)
                    if (land) Title(28.sp, Modifier.weight(1f).padding(start = 2.dp, end = 10.dp)) else Spacer(Modifier.weight(1f))
                    CoinBadge(coins, ink)
                    if (streak > 0) { Spacer(Modifier.width(8.dp)); StreakBadge(streak, ink, clock) }
                    if (land) { Spacer(Modifier.width(10.dp)); WorkshopButton(tool, ink, compact = true, onClick = onWorkshop) }
                    Spacer(Modifier.width(12.dp))
                }
            }
            val card: @Composable (Int, Modifier) -> Unit = { i, mod ->
                when (i) {
                    0 -> ModeCard(0, preview, glOrigin, clock, ink, stringResource(R.string.gz_mode_zen), stringResource(R.string.gz_target_hint), "1:00", land, sPlay, mod,
                        onPlay = { onPlay(GMode.ZEN, false) })
                    1 -> ModeCard(1, preview, glOrigin, clock, ink, stringResource(R.string.gz_mode_rush), stringResource(R.string.gz_mode_rush_desc), "3:00", land, sPlay, mod,
                        onPlay = { onPlay(GMode.RUSH, false) })
                    else -> ModeCard(2, preview, glOrigin, clock, ink, stringResource(R.string.gz_mode_slice), stringResource(R.string.gz_mode_slice_desc), "1:00", land, sPlay, mod,
                        onPlay = { onPlay(GMode.SLICE, true) }, sliceEasy = sEasy, sliceClassic = sClassic, onClassic = { onPlay(GMode.SLICE, false) })
                }
            }
            if (land) {
                Column(Modifier.fillMaxSize().unbleed()) {
                    header(Modifier.fillMaxWidth().height(58.dp))
                    Row(Modifier.fillMaxWidth().weight(1f).padding(start = 12.dp, end = 12.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        card(0, Modifier.weight(1f).fillMaxHeight()); card(1, Modifier.weight(1f).fillMaxHeight()); card(2, Modifier.weight(1.14f).fillMaxHeight())
                    }
                }
            } else {
                Column(Modifier.fillMaxSize().unbleed()) {
                    header(Modifier.fillMaxWidth().height(60.dp))
                    Box(Modifier.fillMaxWidth().height(50.dp).graphicsLayer {
                        val e = easeOutBack((clock.t.floatValue - 0.05f) / 0.5f)
                        scaleX = 0.7f + 0.3f * e; scaleY = scaleX; alpha = e.coerceIn(0f, 1f)
                    }, contentAlignment = Alignment.Center) { Title(32.sp) }
                    Column(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        card(0, Modifier.fillMaxWidth().weight(1f)); card(1, Modifier.fillMaxWidth().weight(1f)); card(2, Modifier.fillMaxWidth().weight(1.3f))
                    }
                    ToolBar(tool, ink, clock, onWorkshop, Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp))
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------- fond : sable ratissé + pétales

private fun Modifier.sandBackdrop(clock: GmClock, ink: GmInk): Modifier = drawWithCache {
    val w = size.width; val h = size.height; val dp = ink.dp
    val sand = Brush.verticalGradient(listOf(SAND_TOP, SAND_BOT), 0f, h)
    // sillons de râteau : lignes ondulées parallèles, et des cercles concentriques autour de deux « rochers » hors champ
    val gap = 13f * dp
    val lines = Path()
    var y = gap * 0.6f
    while (y < h + gap) {
        val ph = y * 0.013f
        lines.moveTo(-10f, y)
        var x = -10f
        while (x < w + 20f) { x += 18f * dp; lines.lineTo(x, y + sin(x / (w * 0.32f) * 2f * PI.toFloat() + ph) * 3.2f * dp) }
        y += gap
    }
    val c1x = w * 1.02f; val c1y = if (w > h) h * 0.06f else h * 0.16f
    val r1 = min(w, h) * 0.36f
    val rings = Path()
    val rocks = w < h
    if (rocks) for (k in 1..6) {
        rings.addOval(androidx.compose.ui.geometry.Rect(Offset(c1x, c1y), r1 * 0.35f + k * gap))
    }
    val groove = Stroke(width = 1.7f * dp); val ridge = Stroke(width = 1.1f * dp)
    // le sable ne bouge pas : peint une fois dans une image (redessiner ces longs tracés à chaque image coûtait cher)
    val bmp = ImageBitmap(max(1, w.toInt()), max(1, h.toInt()))
    CanvasDrawScope().draw(this, layoutDirection, androidx.compose.ui.graphics.Canvas(bmp), size) {
        drawRect(sand)
        // les lignes s'arrêtent là où commencent les cercles (on repeint le sable par-dessus)
        drawPath(lines, SAND_GROOVE, style = groove); translate(0f, 1.6f * dp) { drawPath(lines, SAND_RIDGE, style = ridge) }
        if (rocks) drawCircle(sand, r1 * 0.35f + 6.6f * gap, Offset(c1x, c1y))
        drawPath(rings, SAND_GROOVE, style = groove); translate(0f, 1.6f * dp) { drawPath(rings, SAND_RIDGE, style = ridge) }
        // rocher moussu (on n'en voit qu'un bout)
        if (rocks) stone(ink, c1x, c1y, r1 * 0.33f)
    }
    onDrawBehind {
        drawImage(bmp)
        petals(ink, clock.t.floatValue, w, h)
    }
}

private fun DrawScope.stone(ink: GmInk, cx: Float, cy: Float, r: Float) {
    drawOval(Color(0x33000000), Offset(cx - r * 1.05f, cy - r * 0.55f), Size(r * 2.2f, r * 1.35f))
    drawOval(Color(0xFF6F7377), Offset(cx - r, cy - r * 0.78f), Size(r * 2f, r * 1.5f))
    drawOval(Color(0xFF8C9094), Offset(cx - r * 0.82f, cy - r * 0.74f), Size(r * 1.5f, r * 1.0f))
    drawOval(Color(0xFF6E9A4E), Offset(cx - r * 0.7f, cy - r * 0.8f), Size(r * 1.2f, r * 0.42f))
    drawOval(Color(0xFF8DBA62), Offset(cx - r * 0.5f, cy - r * 0.78f), Size(r * 0.7f, r * 0.22f))
}

/** Pétales de cerisier qui dérivent lentement (positions calculées à partir du temps : rien n'est stocké ni alloué). */
private fun DrawScope.petals(ink: GmInk, t: Float, w: Float, h: Float) {
    val dp = ink.dp
    for (k in 0 until 7) {
        val sx = 0.13f + 0.11f * k; val sy = 0.17f + 0.07f * ((k * 5) % 7)
        val vx = (14f + 5f * (k % 3)) * dp; val vy = (22f + 7f * (k % 4)) * dp
        val span = w + 60f * dp; val spanY = h + 60f * dp
        val x = ((sx * w + t * vx + sin(t * 0.7f + k) * 18f * dp) % span + span) % span - 30f * dp
        val y = ((sy * h + t * vy) % spanY + spanY) % spanY - 30f * dp
        val s = (5.5f + (k % 3) * 1.6f) * dp
        rotate(t * (25f + k * 9f) + k * 40f, Offset(x, y)) {
            val p = ink.p; p.rewind()
            p.moveTo(x, y - s); p.quadraticTo(x + s * 0.95f, y - s * 0.2f, x, y + s); p.quadraticTo(x - s * 0.95f, y - s * 0.2f, x, y - s)
            drawPath(p, Color(0xFFF6B8C8), alpha = 0.92f)
            drawLine(Color(0xFFE48FA9), Offset(x, y - s * 0.55f), Offset(x, y + s * 0.6f), strokeWidth = 0.9f * dp, alpha = 0.7f)
        }
    }
}

// ---------------------------------------------------------------------------- en-tête

@Composable
private fun Title(size: TextUnit, modifier: Modifier = Modifier) {
    val dens = LocalDensity.current.density
    val text = stringResource(R.string.activity_garden)
    var fs by remember(text, size) { mutableFloatStateOf(1f) }
    val base = TextStyle(fontFamily = GM_FONT, fontWeight = FontWeight.Black, fontSize = size * fs, letterSpacing = 0.5.sp)
    Box(modifier) {
        Text(text, maxLines = 1, softWrap = false, style = base.copy(color = GM_INK, drawStyle = Stroke(width = 7f * dens * fs, join = StrokeJoin.Round),
            shadow = Shadow(Color(0x55000000), Offset(0f, 3.5f * dens), 0f)))
        Text(text, maxLines = 1, softWrap = false, style = base.copy(brush = Brush.verticalGradient(listOf(Color(0xFFD9FA8F), Color(0xFF7CD65A), Color(0xFF3FA548)))),
            onTextLayout = { if (it.didOverflowWidth && fs > 0.6f) fs *= 0.93f })
    }
}

@Composable
private fun CoinBadge(coins: Int, ink: GmInk) {
    Row(Modifier.height(38.dp).pillBg(19.dp).padding(start = 6.dp, end = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(28.dp).drawBehind { coin(ink, size.width / 2f, size.height / 2f, size.width * 0.46f) })
        Spacer(Modifier.width(6.dp))
        Text("$coins", color = GM_GOLD, fontFamily = GM_FONT, fontWeight = FontWeight.Black, fontSize = 18.sp, maxLines = 1)
    }
}

@Composable
private fun StreakBadge(streak: Int, ink: GmInk, clock: GmClock) {
    Row(Modifier.height(38.dp).pillBg(19.dp).padding(start = 6.dp, end = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(26.dp).drawBehind { flame(ink, size.width / 2f, size.height / 2f, size.width, clock.t.floatValue) })
        Spacer(Modifier.width(4.dp))
        Text(androidx.compose.ui.res.pluralStringResource(R.plurals.gz_streak_p, streak, streak), color = Color.White, fontFamily = GM_FONT, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1,
            softWrap = false, overflow = TextOverflow.Ellipsis)
    }
}

/** Pastille sombre des HUD du jardin (translucide, liseré clair, reflet en haut, ombre). */
private fun Modifier.pillBg(radius: Dp): Modifier = drawBehind {
    val r = CornerRadius(radius.toPx(), radius.toPx())
    drawRoundRect(Color(0x33000000), Offset(0f, 2.5f * density), size, r)
    drawRoundRect(GM_PILL, Offset.Zero, size, r)
    drawRoundRect(Color(0x1FFFFFFF), Offset(3f * density, 2f * density), Size(size.width - 6f * density, size.height * 0.42f), CornerRadius(r.x * 0.6f, r.y * 0.6f))
    drawRoundRect(GM_EDGE, Offset.Zero, size, r, style = Stroke(1.2f * density))
}

// ---------------------------------------------------------------------------- cartes des modes

@Composable
private fun ModeCard(
    i: Int, preview: GardenMenuPreview, glOrigin: Offset, clock: GmClock, ink: GmInk, title: String, desc: String, duration: String,
    land: Boolean, sPlay: String, modifier: Modifier, onPlay: () -> Unit,
    sliceEasy: String? = null, sliceClassic: String? = null, onClassic: (() -> Unit)? = null,
) {
    val press = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val dens = LocalDensity.current.density
    val radius = 22f * dens
    val clip = remember { CardClip() }
    // couverture (couleur de la saison du mode) tant que la 3D n'est pas prête
    val cover = remember(i) {
        Brush.verticalGradient(when (i) {
            0 -> listOf(Color(0xFFFBE3EA), Color(0xFFCDE8C0))       // printemps
            1 -> listOf(Color(0xFFFFF0B8), Color(0xFFA9D979))       // été
            else -> listOf(Color(0xFFFFD39A), Color(0xFFE0784E))    // automne
        })
    }
    val scrim = remember { Brush.verticalGradient(0f to Color(0xE0101A14), 0.55f to Color(0x9914201A), 1f to Color.Transparent) }
    // cadrage de la 3D dans la fenêtre : le texte est en haut, l'action doit se jouer dans la moitié du bas
    // (rallonges du viewport au-dessus / au-dessous en fractions de la hauteur, recul de la caméra)
    val fr = when (i) {
        0 -> if (land) floatArrayOf(0f, 0.30f, 1.25f) else floatArrayOf(0f, 0.42f, 1.45f)
        1 -> if (land) floatArrayOf(0f, 0.10f, 1.05f) else floatArrayOf(0f, 0.12f, 1.10f)
        else -> if (land) floatArrayOf(0f, 0.25f, 1.15f) else floatArrayOf(0f, 0.30f, 1.20f)
    }
    Box(modifier.onGloballyPositioned { c ->
        val b = c.boundsInRoot()
        preview.setRect(i, b.left - glOrigin.x, b.top - glOrigin.y, b.width, b.height, fr[0], fr[1], fr[2])
    }) {
        Box(Modifier.fillMaxSize()
            .graphicsLayer {
                val t = clock.t.floatValue - tCard(i)
                val e = easeOutBack(t / ENTER)
                alpha = if (t >= 0f) 1f else 0f              // (jamais entre les deux : un calque translucide n'effacerait plus le sable)
                translationY = (1f - e) * 70f * dens
                val s = (0.86f + 0.14f * e) * press.value
                scaleX = s; scaleY = s
            }
            .drawWithContent {
                val w = size.width; val h = size.height
                val cr = CornerRadius(radius, radius)
                // ombre portée, puis la fenêtre : on efface le sable -> la surface 3D apparaît
                drawRoundRect(Color(0x40000000), Offset(0f, 5f * dens), size, cr)
                drawRoundRect(Color.Black, Offset.Zero, size, cr, blendMode = BlendMode.Clear)
                val t = clock.t.floatValue
                val rv = clock.reveal[i]
                val open = if (rv < 0f) 0f else easeOut((t - rv) / 0.5f)
                if (open < 1f) drawRoundRect(cover, Offset.Zero, size, cr, alpha = 1f - open)
                // en attendant la 3D : un reflet passe régulièrement ; à l'ouverture, un grand reflet balaie la carte
                val gl = if (rv < 0f) ((t * 0.8f + i * 0.3f) % 1.4f) / 1.0f else (t - rv) / 0.75f
                if (gl in 0f..1f) {
                    val gx = -90f * dens + gl * (w + 180f * dens)
                    val a = if (rv < 0f) 0.5f else 0.9f * sin(gl * PI.toFloat())
                    drawContext.canvas.save()
                    drawContext.canvas.clipPath(clip.of(w, h, radius))
                    rotate(18f, Offset(gx, h / 2f)) { translate(gx - 35f * dens, -h) { drawRect(ink.glint, Offset.Zero, Size(70f * dens, h * 3f), alpha = a) } }
                    drawContext.canvas.restore()
                }
                drawContent()
                // cadre crème épais + liseré intérieur sombre
                drawRoundRect(GM_CREAM, Offset(1.5f * dens, 1.5f * dens), Size(w - 3f * dens, h - 3f * dens), CornerRadius(radius - 1.5f * dens, radius - 1.5f * dens), style = ink.s3)
                drawRoundRect(Color(0x33000000), Offset(3.6f * dens, 3.6f * dens), Size(w - 7.2f * dens, h - 7.2f * dens), CornerRadius(radius - 3.6f * dens, radius - 3.6f * dens), style = ink.s1)
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = { scope.launch { press.animateTo(0.965f, spring(stiffness = 900f)) }; tryAwaitRelease(); scope.launch { press.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 500f)) } },
                    onTap = { onPlay() })
            }
        ) {
            // bandeau du haut : nom + durée, consigne (sur un voile sombre qui s'efface vers le bas)
            Column(Modifier.align(Alignment.TopStart).fillMaxWidth().drawBehind {
                drawRoundRect(scrim, Offset.Zero, size, CornerRadius(radius, radius))
            }.padding(start = 14.dp, end = 12.dp, top = 9.dp, bottom = if (land) 22.dp else 24.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedText(title, if (land) 23.sp else 25.sp, Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(8.dp))
                    Row(Modifier.height(26.dp).pillBg(13.dp).padding(start = 4.dp, end = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(19.dp).drawBehind { clockIcon(ink, size.width / 2f, size.height / 2f, size.width * 0.42f) })
                        Spacer(Modifier.width(4.dp))
                        Text(duration, color = Color.White, fontFamily = GM_FONT, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                    }
                }
                var dk by remember(desc, land) { mutableFloatStateOf(1f) }      // (rétrécit au lieu d'être coupée)
                Text(desc, color = Color.White.copy(alpha = 0.94f), fontFamily = GM_FONT, fontWeight = FontWeight.Medium, fontSize = (if (land) 12.5.sp else 13.5.sp) * dk,
                    lineHeight = (if (land) 15.5.sp else 17.sp) * dk, maxLines = 3, overflow = TextOverflow.Ellipsis, onTextLayout = { if ((it.hasVisualOverflow || !land && it.lineCount > 2) && dk > 0.62f) dk *= 0.94f }, modifier = Modifier.padding(top = 2.dp, end = if (!land && onClassic == null) 62.dp else 4.dp),   // (portrait : le bouton Jouer est à droite)
                    style = TextStyle(shadow = Shadow(Color(0x99000000), Offset(0f, 1.5f * dens), 3f * dens)))
            }
            // en bas : gros bouton Jouer à droite, ou les deux façons de jouer la Tranche
            if (onClassic == null) PlayButton(i, clock, ink, sPlay, if (land) 54.dp else 58.dp, onPlay, Modifier.align(Alignment.BottomEnd).padding(10.dp))
            else Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // les deux libellés gardent la même taille (si l'un doit rétrécir, l'autre aussi)
                val fit = remember(sliceEasy, sliceClassic, land) { mutableFloatStateOf(1f) }
                ChoiceButton(i, 0, clock, ink, sliceEasy ?: "", land, fit, Modifier.weight(1f), onPlay)
                ChoiceButton(i, 1, clock, ink, sliceClassic ?: "", land, fit, Modifier.weight(1f), onClassic)
            }
        }
    }
}

/** Contour arrondi d'une carte, refait seulement quand sa taille change. */
private class CardClip {
    private val p = Path(); private var w = -1f; private var h = -1f
    fun of(w0: Float, h0: Float, r: Float): Path {
        if (w0 != w || h0 != h) { w = w0; h = h0; p.rewind(); p.addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, w0, h0, CornerRadius(r, r))) }
        return p
    }
}

@Composable
private fun OutlinedText(text: String, size: TextUnit, modifier: Modifier = Modifier) {
    val dens = LocalDensity.current.density
    var fs by remember(text, size) { mutableFloatStateOf(1f) }
    val base = TextStyle(fontFamily = GM_FONT, fontWeight = FontWeight.Black, fontSize = size * fs)
    Box(modifier) {
        Text(text, maxLines = 1, softWrap = false, style = base.copy(color = GM_INK, drawStyle = Stroke(width = 5f * dens, join = StrokeJoin.Round)))
        // (le nom rétrécit s'il ne tient pas : jamais coupé)
        Text(text, maxLines = 1, softWrap = false, style = base.copy(color = Color.White), onTextLayout = { if (it.didOverflowWidth && fs > 0.6f) fs *= 0.92f })
    }
}

/** Gros bouton rond « Jouer » : apparaît après sa carte avec un rebond, respire doucement, s'enfonce au toucher. */
@Composable
private fun PlayButton(i: Int, clock: GmClock, ink: GmInk, label: String, size: Dp, onPlay: () -> Unit, modifier: Modifier = Modifier) {
    val press = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    Box(modifier.size(size)
        .semantics { contentDescription = label; role = Role.Button }
        .graphicsLayer {
            val t = clock.t.floatValue
            val pop = elastic((t - tCard(i) - 0.28f) / 0.7f)
            val breath = 1f + 0.035f * sin((t - i * 0.6f) * 2.6f)
            val s = pop * breath * press.value
            scaleX = s; scaleY = s
        }
        .drawBehind { playDisc(ink, size.toPx() / 2f, size.toPx() / 2f, size.toPx() * 0.46f) }
        .pointerInput(Unit) {
            detectTapGestures(
                onPress = { scope.launch { press.animateTo(0.86f, spring(stiffness = 1200f)) }; tryAwaitRelease(); scope.launch { press.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 600f)) } },
                onTap = { onPlay() })
        })
}

/** Tranche : Facile (visage souriant) / Classique (cœur « 3 »). */
@Composable
private fun ChoiceButton(i: Int, k: Int, clock: GmClock, ink: GmInk, label: String, land: Boolean, fit: androidx.compose.runtime.MutableFloatState, modifier: Modifier, onClick: () -> Unit) {
    val press = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val top = if (k == 0) Color(0xFF6BDB7C) else Color(0xFFFF8A63)
    val bot = if (k == 0) Color(0xFF2E9E4A) else Color(0xFFD9432D)
    val dark = if (k == 0) Color(0xFF1E6B33) else Color(0xFF8E2617)
    val fill = remember(k) { Brush.verticalGradient(listOf(top, bot)) }
    BoxWithConstraints(modifier) {
    val roomy = maxWidth >= 104.dp          // (bouton étroit : le mot en entier plutôt que le dessin)
    Row(Modifier.fillMaxWidth().height(if (land) 42.dp else 44.dp)
        .semantics { role = Role.Button }
        .graphicsLayer {
            val t = clock.t.floatValue
            val pop = elastic((t - tCard(i) - 0.30f - k * 0.08f) / 0.7f)
            val s = (0.6f + 0.4f * pop) * press.value
            scaleX = s; scaleY = s; alpha = pop.coerceIn(0f, 1f)
        }
        .drawBehind {
            val r = CornerRadius(size.height / 2f, size.height / 2f)
            drawRoundRect(dark, Offset(0f, 3.5f * density), size, r)
            drawRoundRect(fill, Offset.Zero, size, r)
            drawRoundRect(Color(0x33FFFFFF), Offset(5f * density, 3f * density), Size(size.width - 10f * density, size.height * 0.4f), CornerRadius(r.x * 0.7f, r.y * 0.7f))
            drawRoundRect(Color(0xCCFFFFFF), Offset.Zero, size, r, style = ink.s15)
        }
        .pointerInput(Unit) {
            detectTapGestures(
                onPress = { scope.launch { press.animateTo(0.92f, spring(stiffness = 1200f)) }; tryAwaitRelease(); scope.launch { press.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 600f)) } },
                onTap = { onClick() })
        }
        .padding(start = 8.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        if (roomy) Box(Modifier.size(26.dp).drawBehind {
            val c = size.width / 2f
            if (k == 0) smiley(ink, c, c, size.width * 0.46f) else heart3(ink, c, c + 1f * density, size.width * 0.95f)
        })
        if (roomy) Spacer(Modifier.width(6.dp))
        OutlinedSmall(label, if (land) 15.sp else 16.sp, fit)
    }
    }
}

@Composable
private fun OutlinedSmall(text: String, size: TextUnit, fit: androidx.compose.runtime.MutableFloatState? = null) {
    val dens = LocalDensity.current.density
    val own = remember(text, size) { mutableFloatStateOf(1f) }
    var fs by (fit ?: own)
    val base = TextStyle(fontFamily = GM_FONT, fontWeight = FontWeight.Black, fontSize = size * fs)
    Box {
        Text(text, maxLines = 1, softWrap = false, style = base.copy(color = Color(0x88000000), drawStyle = Stroke(width = 3.5f * dens, join = StrokeJoin.Round)))
        Text(text, maxLines = 1, softWrap = false, style = base.copy(color = Color.White), onTextLayout = { if (it.didOverflowWidth && fs > 0.6f) fs *= 0.92f })
    }
}

// ---------------------------------------------------------------------------- outil en main + atelier

@Composable
private fun ToolBar(tool: GTool, ink: GmInk, clock: GmClock, onWorkshop: () -> Unit, modifier: Modifier) {
    val dens = LocalDensity.current.density
    Row(modifier.graphicsLayer {
        val e = easeOut((clock.t.floatValue - T_FOOT) / 0.5f)
        translationY = (1f - e) * 40f * dens; alpha = e
    }.height(66.dp).pillBg(24.dp).pointerInput(Unit) { detectTapGestures(onTap = { onWorkshop() }) }.padding(start = 7.dp, end = 7.dp),
        verticalAlignment = Alignment.CenterVertically) {
        ToolMedal(tool, ink, 52.dp)
        Column(Modifier.weight(1f).padding(start = 10.dp, end = 8.dp)) {
            Text(stringResource(R.string.gz_equipped), color = Color.White.copy(alpha = 0.68f), fontFamily = GM_FONT, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 14.sp, maxLines = 1)
            ToolName(stringResource(tool.nameRes))
        }
        WorkshopButton(tool, ink, compact = false, onClick = onWorkshop)
    }
}

/** Nom de l'outil sur deux lignes au plus, sans jamais couper un mot (« ЯДЕРНАЯ бензопила ») : la police rétrécit. */
@Composable
private fun ToolName(name: String) {
    var fs by remember(name) { mutableFloatStateOf(1f) }
    Text(name, color = Color.White, fontFamily = GM_FONT, fontWeight = FontWeight.Bold, fontSize = 16.sp * fs, lineHeight = 18.sp * fs, maxLines = 2,
        overflow = TextOverflow.Clip, onTextLayout = { l ->
            var cut = l.hasVisualOverflow
            for (k in 0 until l.lineCount - 1) {
                val e = l.getLineEnd(k)
                if (e in 1 until name.length && !name[e - 1].isWhitespace() && !name[e].isWhitespace() && name[e - 1] != '-') cut = true
            }
            if (cut && fs > 0.62f) fs *= 0.92f
        })
}

@Composable
private fun ToolMedal(tool: GTool, ink: GmInk, size: Dp) {
    // illustration de l'Atelier (GardenWorkshopUi.kt) ; pictogramme dessiné en secours
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val art = remember(tool.id) { GardenToolArt.get(ctx, tool.id) }
    Box(Modifier.size(size).drawBehind {
        val c = this.size.width / 2f
        drawCircle(Color(0x40000000), c, Offset(c, c + 2f * density))
        drawCircle(Color(tool.r, tool.g, tool.b), c)
        drawCircle(Color(0xFFFFF6E2), c - 3f * density)
        drawCircle(Color(0x14000000), c - 3f * density, Offset(c, c + 2.5f * density))
        drawCircle(Color(0xFFFFFBF2), c - 5f * density)
        if (art != null) {
            val d = (this.size.width * 0.80f).toInt(); val o = ((this.size.width - d) / 2f).toInt()
            drawImage(art, dstOffset = androidx.compose.ui.unit.IntOffset(o, o), dstSize = androidx.compose.ui.unit.IntSize(d, d), filterQuality = androidx.compose.ui.graphics.FilterQuality.High)
        } else toolIcon(ink, tool.id, c, c, this.size.width * 0.74f)
    })
}

/** Bouton bois de l'Atelier (caisse à outils dessinée) ; version compacte en paysage : l'outil en main à la place du texte « En main ». */
@Composable
private fun WorkshopButton(tool: GTool, ink: GmInk, compact: Boolean, onClick: () -> Unit) {
    val press = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val wood = remember { Brush.verticalGradient(listOf(Color(0xFFC58A4E), Color(0xFF8A5528))) }
    Row(Modifier.height(if (compact) 42.dp else 50.dp)
        .semantics { role = Role.Button }
        .graphicsLayer { scaleX = press.value; scaleY = press.value }
        .drawBehind {
            val r = CornerRadius(size.height / 2f, size.height / 2f)
            drawRoundRect(Color(0xFF4E2C12), Offset(0f, 3.5f * density), size, r)
            drawRoundRect(wood, Offset.Zero, size, r)
            // veinure du bois
            for (k in 1..3) drawLine(Color(0x22000000), Offset(size.height * 0.5f, size.height * (0.22f * k + 0.08f)), Offset(size.width - size.height * 0.5f, size.height * (0.22f * k + 0.08f) + (k - 2) * 1.5f * density), strokeWidth = 1.2f * density)
            drawRoundRect(Color(0x33FFFFFF), Offset(5f * density, 3f * density), Size(size.width - 10f * density, size.height * 0.38f), CornerRadius(r.x * 0.7f, r.y * 0.7f))
            drawRoundRect(Color(0x99FFE6C4), Offset.Zero, size, r, style = ink.s15)
        }
        .pointerInput(Unit) {
            detectTapGestures(
                onPress = { scope.launch { press.animateTo(0.92f, spring(stiffness = 1200f)) }; tryAwaitRelease(); scope.launch { press.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 600f)) } },
                onTap = { onClick() })
        }
        .padding(start = if (compact) 4.dp else 10.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        if (compact) ToolMedal(tool, ink, 34.dp)
        else Box(Modifier.size(30.dp).drawBehind { toolbox(ink, size.width / 2f, size.height / 2f, size.width) })
        Spacer(Modifier.width(7.dp))
        OutlinedSmall(stringResource(R.string.gz_workshop), if (compact) 15.sp else 16.sp)
    }
}

// ---------------------------------------------------------------------------- icônes dessinées

private fun DrawScope.coin(ink: GmInk, cx: Float, cy: Float, r: Float) {
    drawCircle(Color(0xFF9C5B10), r, Offset(cx, cy + r * 0.12f))
    drawCircle(Color(0xFFE59A1E), r, Offset(cx, cy))
    drawCircle(Color(0xFFFFC93C), r * 0.8f, Offset(cx, cy))
    drawCircle(Color(0xFFFFDE73), r * 0.62f, Offset(cx - r * 0.05f, cy - r * 0.06f))
    // feuille gravée
    val p = ink.p; p.rewind()
    p.moveTo(cx - r * 0.32f, cy + r * 0.34f); p.cubicTo(cx - r * 0.45f, cy - r * 0.2f, cx, cy - r * 0.5f, cx + r * 0.36f, cy - r * 0.38f)
    p.cubicTo(cx + r * 0.42f, cy + r * 0.08f, cx + r * 0.05f, cy + r * 0.4f, cx - r * 0.32f, cy + r * 0.34f); p.close()
    drawPath(p, Color(0xFFE39A16))
    drawLine(Color(0xFFFFE9A6), Offset(cx - r * 0.2f, cy + r * 0.22f), Offset(cx + r * 0.22f, cy - r * 0.24f), strokeWidth = r * 0.09f, cap = StrokeCap.Round)
    drawArc(Color(0xAAFFFFFF), 200f, 70f, false, Offset(cx - r * 0.86f, cy - r * 0.86f), Size(r * 1.72f, r * 1.72f), style = Stroke(r * 0.11f, cap = StrokeCap.Round))
}

private fun DrawScope.flame(ink: GmInk, cx: Float, cy: Float, s: Float, t: Float) {
    // flamme en goutte, pointe qui ondule ; cœur jaune
    val f = sin(t * 8.3f) * 0.045f + sin(t * 13.1f) * 0.025f
    val g = sin(t * 10.7f + 1.3f) * 0.04f
    val p = ink.p
    for (layer in 0..1) {
        val k = if (layer == 0) 1f else 0.56f
        val by = cy + s * 0.46f; val w = s * 0.38f * k; val top = by - s * (0.98f * k) ; val tx = cx + s * (if (layer == 0) f else g)
        p.rewind()
        p.moveTo(cx, by)
        p.cubicTo(cx - w * 1.0f, by, cx - w * 1.1f, by - s * 0.42f * k, cx - w * 0.45f, by - s * 0.62f * k)
        p.cubicTo(cx - w * 0.2f, by - s * 0.72f * k, tx - w * 0.05f, top + s * 0.14f * k, tx, top)
        p.cubicTo(tx + w * 0.35f, top + s * 0.2f * k, cx + w * 1.15f, by - s * 0.5f * k, cx + w * 0.95f, by - s * 0.2f * k)
        p.cubicTo(cx + w * 0.85f, by - s * 0.02f * k, cx + w * 0.4f, by, cx, by)
        p.close()
        drawPath(p, if (layer == 0) Color(0xFFFF6A2B) else Color(0xFFFFCB3D))
    }
    drawOval(Color(0x88FFF6D0), Offset(cx - s * 0.07f, cy + s * 0.14f), Size(s * 0.14f, s * 0.2f))
}

private fun DrawScope.clockIcon(ink: GmInk, cx: Float, cy: Float, r: Float) {
    drawRoundRect(Color.White, Offset(cx - r * 0.24f, cy - r * 1.12f), Size(r * 0.48f, r * 0.34f), CornerRadius(r * 0.1f, r * 0.1f))
    drawCircle(Color.White, r, Offset(cx, cy))
    drawCircle(Color(0xFF3FA45B), r * 0.76f, Offset(cx, cy))
    drawLine(Color.White, Offset(cx, cy), Offset(cx, cy - r * 0.52f), strokeWidth = r * 0.2f, cap = StrokeCap.Round)
    drawLine(Color.White, Offset(cx, cy), Offset(cx + r * 0.38f, cy + r * 0.12f), strokeWidth = r * 0.2f, cap = StrokeCap.Round)
    drawCircle(Color.White, r * 0.13f, Offset(cx, cy))
}

private fun DrawScope.playDisc(ink: GmInk, cx: Float, cy: Float, r: Float) {
    drawCircle(Color(0x55000000), r, Offset(cx, cy + r * 0.12f))
    drawCircle(Color.White, r, Offset(cx, cy))
    drawCircle(Color(0xFF1E7A36), r * 0.86f, Offset(cx, cy))
    drawCircle(Color(0xFF3DBA5A), r * 0.84f, Offset(cx, cy - r * 0.04f))
    drawOval(Color(0x40FFFFFF), Offset(cx - r * 0.58f, cy - r * 0.74f), Size(r * 1.16f, r * 0.62f))
    val p = ink.p; p.rewind()
    val tx = cx + r * 0.1f
    p.moveTo(tx - r * 0.3f, cy - r * 0.42f); p.lineTo(tx + r * 0.44f, cy); p.lineTo(tx - r * 0.3f, cy + r * 0.42f); p.close()
    translate(0f, r * 0.07f) { drawPath(p, Color(0xFF1E7A36)); drawPath(p, Color(0xFF1E7A36), style = Stroke(r * 0.16f, join = StrokeJoin.Round)) }
    drawPath(p, Color.White); drawPath(p, Color.White, style = Stroke(r * 0.16f, join = StrokeJoin.Round))
}

private fun DrawScope.smiley(ink: GmInk, cx: Float, cy: Float, r: Float) {
    drawCircle(Color(0xFF7A4A00), r, Offset(cx, cy + r * 0.08f))
    drawCircle(Color(0xFFFFD23F), r * 0.92f, Offset(cx, cy))
    drawOval(Color(0x66FFFFFF), Offset(cx - r * 0.5f, cy - r * 0.72f), Size(r * 0.9f, r * 0.4f))
    drawOval(GM_INK, Offset(cx - r * 0.4f, cy - r * 0.32f), Size(r * 0.2f, r * 0.3f))
    drawOval(GM_INK, Offset(cx + r * 0.2f, cy - r * 0.32f), Size(r * 0.2f, r * 0.3f))
    drawArc(GM_INK, 25f, 130f, false, Offset(cx - r * 0.5f, cy - r * 0.42f), Size(r * 1.0f, r * 0.95f), style = Stroke(r * 0.15f, cap = StrokeCap.Round))
}

/** Cœur avec un « 3 » : trois vies. */
private fun DrawScope.heart3(ink: GmInk, cx: Float, cy: Float, s: Float) {
    fun heart(p: Path, k: Float) {
        p.rewind()
        p.moveTo(cx, cy + s * 0.38f * k)
        p.cubicTo(cx - s * 0.62f * k, cy - s * 0.02f * k, cx - s * 0.36f * k, cy - s * 0.56f * k, cx, cy - s * 0.24f * k)
        p.cubicTo(cx + s * 0.36f * k, cy - s * 0.56f * k, cx + s * 0.62f * k, cy - s * 0.02f * k, cx, cy + s * 0.38f * k); p.close()
    }
    val p = ink.p
    heart(p, 1.06f); translate(0f, s * 0.05f) { drawPath(p, Color(0xFF7A1020)) }
    drawPath(p, Color.White)
    heart(p, 0.86f); drawPath(p, Color(0xFFFF4D5E))
    drawOval(Color(0x66FFFFFF), Offset(cx - s * 0.3f, cy - s * 0.3f), Size(s * 0.2f, s * 0.14f))
    // « 3 » tracé
    val q = ink.p2; q.rewind()
    val w3 = s * 0.13f; val y0 = cy - s * 0.2f; val y1 = cy + s * 0.12f
    q.moveTo(cx - w3, y0); q.quadraticTo(cx + w3 * 1.3f, y0 - s * 0.03f, cx + w3 * 0.9f, (y0 + y1) / 2f - s * 0.04f)
    q.quadraticTo(cx + w3 * 0.5f, (y0 + y1) / 2f, cx - w3 * 0.2f, (y0 + y1) / 2f)
    q.moveTo(cx + w3 * 0.5f, (y0 + y1) / 2f); q.quadraticTo(cx + w3 * 1.5f, y1 - s * 0.02f, cx - w3, y1)
    drawPath(q, Color.White, style = Stroke(s * 0.075f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.toolbox(ink: GmInk, cx: Float, cy: Float, s: Float) {
    val k = ink.k(s)
    drawArc(GM_INK, 180f, 180f, false, Offset(cx - s * 0.18f, cy - s * 0.4f), Size(s * 0.36f, s * 0.3f), style = Stroke(s * 0.085f, cap = StrokeCap.Round))
    drawRoundRect(Color(0xFFE04A3A), Offset(cx - s * 0.44f, cy - s * 0.24f), Size(s * 0.88f, s * 0.6f), CornerRadius(s * 0.08f, s * 0.08f))
    drawRect(Color(0xFFB8321F), Offset(cx - s * 0.44f, cy - s * 0.04f), Size(s * 0.88f, s * 0.07f))
    drawRoundRect(Color(0xFFFFD23F), Offset(cx - s * 0.09f, cy - s * 0.08f), Size(s * 0.18f, s * 0.15f), CornerRadius(s * 0.03f, s * 0.03f))
    drawRoundRect(GM_INK, Offset(cx - s * 0.44f, cy - s * 0.24f), Size(s * 0.88f, s * 0.6f), CornerRadius(s * 0.08f, s * 0.08f), style = k)
}

// ---- outils (dessinés dans une boîte de côté [s] centrée sur (cx, cy))

private val STEEL = Color(0xFFDCE3EA); private val STEEL_D = Color(0xFF9AA6B2)

private fun DrawScope.toolIcon(ink: GmInk, id: Int, cx: Float, cy: Float, s: Float) {
    val k = ink.k(s)
    when (id) {
        0 -> rotate(-35f, Offset(cx, cy)) {   // coupe-ongles
            drawRoundRect(STEEL_D, Offset(cx - s * 0.42f, cy - s * 0.02f), Size(s * 0.82f, s * 0.13f), CornerRadius(s * 0.06f, s * 0.06f))
            drawRoundRect(GM_INK, Offset(cx - s * 0.42f, cy - s * 0.02f), Size(s * 0.82f, s * 0.13f), CornerRadius(s * 0.06f, s * 0.06f), style = k)
            rotate(-9f, Offset(cx + s * 0.36f, cy - s * 0.02f)) {
                drawRoundRect(STEEL, Offset(cx - s * 0.36f, cy - s * 0.16f), Size(s * 0.76f, s * 0.1f), CornerRadius(s * 0.05f, s * 0.05f))
                drawRoundRect(GM_INK, Offset(cx - s * 0.36f, cy - s * 0.16f), Size(s * 0.76f, s * 0.1f), CornerRadius(s * 0.05f, s * 0.05f), style = k)
            }
            drawCircle(Color(0xFF5B6772), s * 0.05f, Offset(cx - s * 0.2f, cy - s * 0.05f))
            drawCircle(Color(0xFFE85D75), s * 0.075f, Offset(cx + s * 0.36f, cy + s * 0.05f), style = Stroke(s * 0.04f))
        }
        1 -> rotate(-40f, Offset(cx, cy)) {   // ciseaux de cuisine
            blade(ink, cx, cy, s, -1f, 0.47f, STEEL, k); blade(ink, cx, cy, s, 1f, 0.47f, STEEL, k)
            for (sg in -1..1 step 2) {
                drawLine(Color(0xFFD7392B), Offset(cx, cy), Offset(cx - s * 0.2f, cy + sg * s * 0.1f), strokeWidth = s * 0.09f, cap = StrokeCap.Round)
                drawCircle(Color(0xFFD7392B), s * 0.12f, Offset(cx - s * 0.31f, cy + sg * s * 0.14f), style = Stroke(s * 0.075f))
                drawCircle(GM_INK, s * 0.155f, Offset(cx - s * 0.31f, cy + sg * s * 0.14f), style = Stroke(s * 0.025f))
            }
            drawCircle(GM_INK, s * 0.04f, Offset(cx, cy))
        }
        2, 11 -> rotate(-40f, Offset(cx, cy)) {   // sécateur (batterie : bloc vert et éclair)
            val grip = if (id == 2) Color(0xFFF08A24) else Color(0xFF3E9E57)
            for (sg in -1..1 step 2) {
                drawLine(GM_INK, Offset(cx - s * 0.02f, cy), Offset(cx - s * 0.46f, cy + sg * s * 0.15f), strokeWidth = s * 0.15f, cap = StrokeCap.Round)
                drawLine(grip, Offset(cx - s * 0.02f, cy), Offset(cx - s * 0.46f, cy + sg * s * 0.15f), strokeWidth = s * 0.1f, cap = StrokeCap.Round)
            }
            val p = ink.p; p.rewind()
            p.moveTo(cx - s * 0.04f, cy - s * 0.06f); p.quadraticTo(cx + s * 0.26f, cy - s * 0.2f, cx + s * 0.46f, cy - s * 0.04f)
            p.quadraticTo(cx + s * 0.22f, cy - s * 0.02f, cx - s * 0.02f, cy + s * 0.04f); p.close()
            drawPath(p, STEEL); drawPath(p, GM_INK, style = k)
            p.rewind(); p.moveTo(cx - s * 0.04f, cy + s * 0.03f); p.quadraticTo(cx + s * 0.2f, cy + s * 0.13f, cx + s * 0.3f, cy + s * 0.02f)
            p.quadraticTo(cx + s * 0.12f, cy + s * 0.02f, cx - s * 0.02f, cy - s * 0.02f); p.close()
            drawPath(p, Color(0xFF5B6772)); drawPath(p, GM_INK, style = k)
            drawCircle(GM_INK, s * 0.045f, Offset(cx, cy))
            if (id == 11) {
                drawRoundRect(Color(0xFF2F3A44), Offset(cx - s * 0.34f, cy - s * 0.14f), Size(s * 0.2f, s * 0.28f), CornerRadius(s * 0.04f, s * 0.04f))
                bolt(ink, cx - s * 0.24f, cy, s * 0.2f, Color(0xFFFFD23F))
            }
        }
        3, 4 -> rotate(-40f, Offset(cx, cy)) {   // cisaille à haie (requin : lames bleues dentées et aileron)
            val bl = if (id == 3) STEEL else Color(0xFF8FB3CF)
            for (sg in -1..1 step 2) {
                drawLine(GM_INK, Offset(cx, cy), Offset(cx - s * 0.47f, cy + sg * s * 0.12f), strokeWidth = s * 0.12f, cap = StrokeCap.Round)
                drawLine(Color(0xFFB9783E), Offset(cx, cy), Offset(cx - s * 0.47f, cy + sg * s * 0.12f), strokeWidth = s * 0.075f, cap = StrokeCap.Round)
                drawLine(Color(0xFF3FA45B), Offset(cx - s * 0.33f, cy + sg * s * 0.085f), Offset(cx - s * 0.47f, cy + sg * s * 0.12f), strokeWidth = s * 0.085f, cap = StrokeCap.Round)
            }
            blade(ink, cx, cy, s, -1f, 0.52f, bl, k, teeth = id == 4, wide = true); blade(ink, cx, cy, s, 1f, 0.52f, bl, k, teeth = id == 4, wide = true)
            if (id == 4) {
                val p = ink.p; p.rewind()
                p.moveTo(cx + s * 0.1f, cy - s * 0.07f); p.quadraticTo(cx + s * 0.2f, cy - s * 0.28f, cx + s * 0.3f, cy - s * 0.3f); p.lineTo(cx + s * 0.26f, cy - s * 0.08f); p.close()
                drawPath(p, Color(0xFF6E93B0)); drawPath(p, GM_INK, style = k)
            }
            drawCircle(GM_INK, s * 0.045f, Offset(cx, cy))
        }
        5 -> rotate(30f, Offset(cx, cy)) {   // hache du titan
            drawLine(GM_INK, Offset(cx, cy - s * 0.4f), Offset(cx, cy + s * 0.48f), strokeWidth = s * 0.13f, cap = StrokeCap.Round)
            drawLine(Color(0xFF9C6331), Offset(cx, cy - s * 0.4f), Offset(cx, cy + s * 0.48f), strokeWidth = s * 0.085f, cap = StrokeCap.Round)
            val p = ink.p
            for (sg in -1..1 step 2) {
                p.rewind()
                p.moveTo(cx, cy - s * 0.34f); p.lineTo(cx + sg * s * 0.18f, cy - s * 0.3f)
                p.quadraticTo(cx + sg * s * 0.44f, cy - s * 0.46f, cx + sg * s * 0.4f, cy - s * 0.2f)
                p.quadraticTo(cx + sg * s * 0.44f, cy + s * 0.04f, cx + sg * s * 0.18f, cy - s * 0.1f)
                p.lineTo(cx, cy - s * 0.08f); p.close()
                drawPath(p, STEEL); drawPath(p, GM_INK, style = k)
            }
            drawRoundRect(Color(0xFFFFC93C), Offset(cx - s * 0.09f, cy - s * 0.38f), Size(s * 0.18f, s * 0.32f), CornerRadius(s * 0.04f, s * 0.04f))
            drawRoundRect(GM_INK, Offset(cx - s * 0.09f, cy - s * 0.38f), Size(s * 0.18f, s * 0.32f), CornerRadius(s * 0.04f, s * 0.04f), style = k)
        }
        10 -> rotate(30f, Offset(cx, cy)) {   // tondeuse à moustache
            drawRoundRect(Color(0xFF3C4652), Offset(cx - s * 0.13f, cy - s * 0.24f), Size(s * 0.26f, s * 0.7f), CornerRadius(s * 0.13f, s * 0.13f))
            drawRoundRect(Color(0xFF5F6B78), Offset(cx - s * 0.06f, cy - s * 0.18f), Size(s * 0.07f, s * 0.56f), CornerRadius(s * 0.035f, s * 0.035f))
            drawRoundRect(GM_INK, Offset(cx - s * 0.13f, cy - s * 0.24f), Size(s * 0.26f, s * 0.7f), CornerRadius(s * 0.13f, s * 0.13f), style = k)
            drawRoundRect(STEEL, Offset(cx - s * 0.17f, cy - s * 0.42f), Size(s * 0.34f, s * 0.17f), CornerRadius(s * 0.03f, s * 0.03f))
            for (t in 0 until 6) { val x = cx - s * 0.14f + t * s * 0.056f; drawLine(GM_INK, Offset(x, cy - s * 0.42f), Offset(x, cy - s * 0.34f), strokeWidth = s * 0.02f) }
            drawRoundRect(GM_INK, Offset(cx - s * 0.17f, cy - s * 0.42f), Size(s * 0.34f, s * 0.17f), CornerRadius(s * 0.03f, s * 0.03f), style = k)
            drawCircle(Color(0xFF4CD964), s * 0.05f, Offset(cx, cy + s * 0.12f))
        }
        12 -> rotate(-35f, Offset(cx, cy)) {   // taille-haie
            val p = ink.p; p.rewind()
            p.moveTo(cx - s * 0.02f, cy - s * 0.05f)
            var x = cx - s * 0.02f
            while (x < cx + s * 0.44f) { p.lineTo(x + s * 0.035f, cy - s * 0.1f); p.lineTo(x + s * 0.07f, cy - s * 0.05f); x += s * 0.07f }
            p.lineTo(cx + s * 0.5f, cy); p.lineTo(x, cy + s * 0.05f)
            while (x > cx) { p.lineTo(x - s * 0.035f, cy + s * 0.1f); p.lineTo(x - s * 0.07f, cy + s * 0.05f); x -= s * 0.07f }
            p.close()
            drawPath(p, STEEL); drawPath(p, GM_INK, style = k)
            drawRoundRect(Color(0xFFFF9F1C), Offset(cx - s * 0.48f, cy - s * 0.12f), Size(s * 0.5f, s * 0.24f), CornerRadius(s * 0.1f, s * 0.1f))
            drawRoundRect(GM_INK, Offset(cx - s * 0.48f, cy - s * 0.12f), Size(s * 0.5f, s * 0.24f), CornerRadius(s * 0.1f, s * 0.1f), style = k)
            drawArc(GM_INK, 180f, 180f, false, Offset(cx - s * 0.36f, cy - s * 0.3f), Size(s * 0.3f, s * 0.36f), style = Stroke(s * 0.06f, cap = StrokeCap.Round))
        }
        13 -> rotate(-45f, Offset(cx, cy)) {   // sabre laser de jardin
            drawLine(Color(0x553BE6FF), Offset(cx - s * 0.1f, cy), Offset(cx + s * 0.5f, cy), strokeWidth = s * 0.2f, cap = StrokeCap.Round)
            drawLine(Color(0xFF3BE6FF), Offset(cx - s * 0.1f, cy), Offset(cx + s * 0.48f, cy), strokeWidth = s * 0.11f, cap = StrokeCap.Round)
            drawLine(Color.White, Offset(cx - s * 0.1f, cy), Offset(cx + s * 0.46f, cy), strokeWidth = s * 0.045f, cap = StrokeCap.Round)
            drawRoundRect(STEEL, Offset(cx - s * 0.48f, cy - s * 0.07f), Size(s * 0.38f, s * 0.14f), CornerRadius(s * 0.03f, s * 0.03f))
            for (t in 0 until 3) drawRect(Color(0xFF2F3A44), Offset(cx - s * 0.42f + t * s * 0.09f, cy - s * 0.07f), Size(s * 0.045f, s * 0.14f))
            drawRoundRect(GM_INK, Offset(cx - s * 0.48f, cy - s * 0.07f), Size(s * 0.38f, s * 0.14f), CornerRadius(s * 0.03f, s * 0.03f), style = k)
        }
        else -> rotate(-30f, Offset(cx, cy)) {   // tronçonneuse (14) ; NUCLÉAIRE (15) : verte, symbole radioactif
            val nuke = id == 15
            if (nuke) drawRoundRect(Color(0x557CFF6B), Offset(cx - s * 0.06f, cy - s * 0.15f), Size(s * 0.6f, s * 0.3f), CornerRadius(s * 0.15f, s * 0.15f))
            drawRoundRect(Color(0xFF6F7A85), Offset(cx - s * 0.04f, cy - s * 0.08f), Size(s * 0.54f, s * 0.16f), CornerRadius(s * 0.08f, s * 0.08f))
            drawRoundRect(if (nuke) Color(0xFF7CFF6B) else GM_INK, Offset(cx - s * 0.04f, cy - s * 0.08f), Size(s * 0.54f, s * 0.16f), CornerRadius(s * 0.08f, s * 0.08f), style = k)
            var x = cx; while (x < cx + s * 0.46f) { drawLine(if (nuke) Color(0xFF2E7D32) else GM_INK, Offset(x, cy - s * 0.08f), Offset(x + s * 0.03f, cy - s * 0.11f), strokeWidth = s * 0.025f); x += s * 0.06f }
            val body = if (nuke) Color(0xFF2C3A2F) else Color(0xFFE5482F)
            drawRoundRect(body, Offset(cx - s * 0.46f, cy - s * 0.16f), Size(s * 0.46f, s * 0.32f), CornerRadius(s * 0.08f, s * 0.08f))
            drawRoundRect(GM_INK, Offset(cx - s * 0.46f, cy - s * 0.16f), Size(s * 0.46f, s * 0.32f), CornerRadius(s * 0.08f, s * 0.08f), style = k)
            drawArc(GM_INK, 180f, 180f, false, Offset(cx - s * 0.4f, cy - s * 0.34f), Size(s * 0.3f, s * 0.36f), style = Stroke(s * 0.06f, cap = StrokeCap.Round))
            if (nuke) {
                val rx = cx - s * 0.23f; val r = s * 0.11f
                drawCircle(Color(0xFFFFD23F), r, Offset(rx, cy))
                for (q in 0 until 3) drawArc(GM_INK, -90f + q * 120f - 30f, 60f, true, Offset(rx - r * 0.85f, cy - r * 0.85f), Size(r * 1.7f, r * 1.7f))
                drawCircle(Color(0xFFFFD23F), r * 0.26f, Offset(rx, cy)); drawCircle(GM_INK, r * 0.16f, Offset(rx, cy))
            } else drawRoundRect(Color(0xFFFFFFFF), Offset(cx - s * 0.36f, cy - s * 0.02f), Size(s * 0.22f, s * 0.06f), CornerRadius(s * 0.03f, s * 0.03f))
        }
    }
}

/** Lame de ciseaux le long de +x à partir du pivot (côté [sg] : -1 dessus, +1 dessous). */
private fun DrawScope.blade(ink: GmInk, cx: Float, cy: Float, s: Float, sg: Float, len: Float, col: Color, k: Stroke, teeth: Boolean = false, wide: Boolean = false) {
    val p = ink.p; p.rewind()
    p.moveTo(cx - s * 0.04f, cy + sg * s * 0.02f)
    p.lineTo(cx + s * len, cy + sg * s * 0.015f)
    if (wide && !teeth) {   // lame droite et large (cisaille à haie)
        p.lineTo(cx + s * (len - 0.06f), cy + sg * s * 0.10f); p.lineTo(cx - s * 0.04f, cy + sg * s * 0.10f); p.close()
        drawPath(p, col); drawPath(p, GM_INK, style = k)
        drawLine(Color(0x88FFFFFF), Offset(cx + s * 0.02f, cy + sg * s * 0.045f), Offset(cx + s * (len - 0.08f), cy + sg * s * 0.04f), strokeWidth = s * 0.02f, cap = StrokeCap.Round)
        return
    }
    if (teeth) {
        var x = cx + s * len
        while (x > cx + s * 0.06f) { p.lineTo(x - s * 0.03f, cy + sg * s * 0.09f); p.lineTo(x - s * 0.06f, cy + sg * s * 0.06f); x -= s * 0.06f }
    } else p.lineTo(cx + s * len * 0.2f, cy + sg * s * 0.08f)
    p.lineTo(cx - s * 0.04f, cy + sg * s * 0.06f); p.close()
    drawPath(p, col); drawPath(p, GM_INK, style = k)
}

private fun DrawScope.bolt(ink: GmInk, cx: Float, cy: Float, s: Float, col: Color) {
    val p = ink.p2; p.rewind()
    p.moveTo(cx + s * 0.1f, cy - s * 0.5f); p.lineTo(cx - s * 0.25f, cy + s * 0.06f); p.lineTo(cx, cy + s * 0.06f)
    p.lineTo(cx - s * 0.1f, cy + s * 0.5f); p.lineTo(cx + s * 0.25f, cy - s * 0.08f); p.lineTo(cx, cy - s * 0.08f); p.close()
    drawPath(p, col)
}
