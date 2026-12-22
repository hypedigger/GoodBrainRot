package com.goodbrainrot.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.data.HighScores
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// « Pluie d'étoiles » — le choix du niveau. La lunette de l'observatoire montre trois morceaux de ciel : dans
// chacun, on VOIT ce qui va tomber (quelques étoiles lentes, plein d'étoiles, une tempête). Pas besoin de savoir
// lire : on touche le ciel qui plaît, et la lunette y plonge. Le record est une étoile d'or couronnée accrochée
// au bord, la même que sur la guirlande de fin. En bas, un cadran qui se remplit règle la durée.
// ===========================================================================

private val LEVELS = arrayOf(ArcadeLevel.BABY, ArcadeLevel.CHILD, ArcadeLevel.EXPERT)
/** Anneaux : menthe, ciel, rose — chaque niveau a sa couleur. */
private val RING_WAX = arrayOf(WaxGarland[3], WaxGarland[2], WaxGarland[1])
/** Durée de la plongée dans la lunette, avant que la partie ne commence (s). */
private const val DIVE_S = 0.55f
// réglage de la durée (dp) : galet du cadran, galets − et +
private const val DUR_W = 112f
private const val DUR_H = 54f
private const val DUR_BTN = 54f
private const val DUR_TOTAL = DUR_W + 2f * DUR_BTN + 8f

/** Mise en page (px) : portrait = trois lunettes en quinconce ; paysage = côte à côte, l'observatoire à droite. */
internal class StarsMenuLayout(val w: Float, val h: Float, val dp: Float) {
    val land = w > h
    val titleCx: Float; val titleCy: Float; val titleMaxW: Float; val titlePx: Float
    /** Diamètre des lunettes, et leurs centres. */
    val d: Float
    val cx = FloatArray(3); val cy = FloatArray(3)
    val pillH: Float
    /** Titre sur deux lignes (grand écran en portrait : de grosses lettres, comme sur l'écran de fin). */
    val titleTwo get() = !land && h > 700f * dp
    val durCx: Float; val durCy: Float

    init {
        val side = 62f * dp                                       // place du bouton retour
        if (!land) {
            val tall = h > 700f * dp
            if (tall) { titleCx = w / 2f; titleCy = 74f * dp; titleMaxW = w * 0.74f; titlePx = 52f * dp }
            else { titleCx = (side + w - 10f * dp) / 2f; titleCy = 32f * dp; titleMaxW = w - 10f * dp - side; titlePx = 38f * dp }
            durCy = h - (if (tall) 0.045f * h else 0f) - 34f * dp
            durCx = max((8f + DUR_TOTAL / 2f) * dp, w * 0.36f)
            pillH = 46f * dp
            val top = titleCy + (if (tall) 58f else 26f) * dp
            val bot = durCy - DUR_H * dp / 2f - 6f * dp - pillH * 0.45f
            val m = 14f * dp; val zone = bot - top
            var dd = min(zone / 2.2f, (w - 2f * m) * 0.575f); var s: Float
            while (true) {
                // écart vertical entre deux lunettes ; elles ne doivent jamais se toucher
                s = min((zone - dd) / 2f, dd * 0.90f)
                val dx = w - 2f * m - dd
                if (sqrt(dx * dx + s * s) >= dd * 1.05f + 4f * dp || dd < 60f * dp) break
                dd *= 0.98f
            }
            d = dd
            val y0 = top + (zone - (dd + 2f * s)) / 2f + dd / 2f
            for (i in 0..2) { cx[i] = if (i == 1) w - m - dd / 2f else m + dd / 2f; cy[i] = y0 + i * s }
        } else {
            titleCx = w / 2f; titleCy = 30f * dp; titleMaxW = w - 2f * side; titlePx = min(40f * dp, h * 0.13f)
            val right = w * 0.815f
            durCy = h - 32f * dp; durCx = right / 2f
            pillH = 44f * dp
            val top = titleCy + titlePx * 0.5f + 8f * dp
            val bot = durCy - DUR_H * dp / 2f - 4f * dp - pillH * 0.45f
            d = min((right - 64f * dp) / 3f, bot - top)
            val g = min((right - 3f * d) / 4f, d * 0.30f)
            val x0 = (right - (3f * d + 2f * g)) / 2f
            for (i in 0..2) { cx[i] = x0 + d / 2f + i * (d + g); cy[i] = (top + bot) / 2f }
        }
    }
    fun badgeX(i: Int) = cx[i] + d * 0.375f
    fun badgeY(i: Int) = cy[i] - d * 0.335f
    val badge get() = d * 0.36f
}

/** Les images du menu, gardées tant que le jeu est ouvert : le retour au menu est immédiat. */
@Stable
internal class StarsMenuArt(val lay: StarsMenuLayout) {
    var obsBase by mutableStateOf<ImageBitmap?>(null)
    var obsScope by mutableStateOf<ImageBitmap?>(null)
    val title = arrayOfNulls<ImageBitmap>(STAR_BOIL)
    val sky = arrayOfNulls<ImageBitmap>(3)
    val ring = arrayOfNulls<ImageBitmap>(3)
    val names = arrayOfNulls<ImageBitmap>(3)
    @Volatile var badge: ImageBitmap? = null
    @Volatile var durPill: ImageBitmap? = null
    @Volatile var durBtn: ImageBitmap? = null
    /** Nombre d'étapes prêtes : 1 = observatoire et titre, 2 à 4 = les lunettes, 5 = la durée. */
    var ready by mutableIntStateOf(0)
}

@Composable
private fun levelNames() = arrayOf(stringResource(R.string.stars_lv_baby), stringResource(R.string.stars_lv_child), stringResource(R.string.stars_lv_expert))

@Composable
internal fun rememberStarsMenuArt(w: Float, h: Float, scene: StarScene): StarsMenuArt {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val title = stringResource(R.string.activity_stars).uppercase()
    val names = levelNames()
    val art = remember(w, h, density, title) { StarsMenuArt(StarsMenuLayout(w, h, density)) }
    LaunchedEffect(art) {
        withContext(Dispatchers.Default) {
            val kit = crayonKit(context, density)
            val l = art.lay
            val obsW = scene.obsW.roundToInt()
            val base = kit.obsBase(obsW, 401); art.obsScope = kit.obsScope(obsW, 411); art.obsBase = base
            art.title[0] = kit.title(title, l.titlePx, l.titleMaxW, WaxGold, 421, l.titleTwo)
            art.ready = 1
            val side = ceil(l.d).toInt()
            // les trois noms à la même taille : celle qui va au plus long
            val px = kit.fitText(names, 19f * density, l.d * (if (l.land) 1.10f else 0.98f) - 26f * density)
            for (i in 0..2) {
                art.sky[i] = kit.lensSky(side, 431 + i * 7)
                art.names[i] = kit.label(names[i], px, l.pillH, RING_WAX[i], 451 + i)
                if (i == 1) art.badge = kit.smallStar(ceil(l.badge).toInt(), WaxGold, 455, false, 3f)
                art.ring[i] = kit.lensRing(side, RING_WAX[i], 441 + i)
                art.ready = 2 + i
            }
            art.durPill = kit.pill((DUR_W * density).toInt(), (DUR_H * density).toInt(), WaxCream, 461)
            art.durBtn = kit.disc((DUR_BTN * density).toInt(), WaxLilac, 463)
            art.ready = 5
            for (v in 1 until STAR_BOIL) art.title[v] = kit.title(title, l.titlePx, l.titleMaxW, WaxGold, 421 + v, l.titleTwo)
        }
    }
    return art
}

// ---------------------------------------------------------------------------
// Ce qui tombe dans chaque lunette : place (largeur), décalage dans le temps, vitesse, taille
// ---------------------------------------------------------------------------

private val RAIN_N = intArrayOf(3, 7, 16)
private val RAIN_SPEED = floatArrayOf(0.17f, 0.34f, 0.85f)
private val RAIN_SIZE = floatArrayOf(0.32f, 0.225f, 0.165f)       // par rapport au diamètre
private val RAIN_X = floatArrayOf(-0.38f, 0.34f, 0.02f, -0.62f, 0.62f, -0.16f, 0.48f, -0.50f, 0.20f, 0.72f, -0.74f, -0.28f, 0.10f, 0.56f, -0.06f, 0.36f)
private val RAIN_T = floatArrayOf(0.10f, 0.76f, 0.43f, 0.92f, 0.27f, 0.60f, 0.02f, 0.35f, 0.84f, 0.52f, 0.68f, 0.18f, 0.97f, 0.40f, 0.23f, 0.73f)

/** La pluie d'aperçu du niveau [lv], dans une lunette centrée en (cx, cy), de rayon intérieur [r]. */
private fun DrawScope.rainPreview(art: StarArt, lv: Int, cx: Float, cy: Float, r: Float, t: Float, alpha: Float, dp: Float) {
    val size = RAIN_SIZE[lv] * 2f * r
    for (i in 0 until RAIN_N[lv]) {
        val p = t * RAIN_SPEED[lv] * (if (lv == 0) 1f else 0.88f + 0.06f * (i % 5)) + RAIN_T[i]; val u = p - p.toInt()
        val x = RAIN_X[i] * r * 0.92f; val y = -r * 1.25f + 2.35f * r * u
        // elles s'effacent au bord du verre
        val edge = ((r - sqrt(x * x + y * y)) / (size * 0.55f)).coerceIn(0f, 1f) * alpha
        if (edge <= 0.01f) continue
        val kind = (i * 2 + (if (lv == 1) i / 3 else 0)) % StarKind.all.size
        val img = art.big[kind][0] ?: continue
        // traînée de craie, coupée au bord du verre
        val y1 = y - size * 0.55f; val y0 = max(y1 - size * (if (lv == 0) 0.45f else if (lv == 1) 0.8f else 1.7f), -sqrt(r * r - x * x) + 3f * dp)
        if (y0 < y1) drawLine(StarCream.copy(alpha = 0.55f * edge), Offset(cx + x, cy + y1), Offset(cx + x, cy + y0), (if (lv == 0) 3f else 2.4f) * dp, StrokeCap.Round)
        crayonSprite(img, cx + x, cy + y, size, 9f * sin(t * 1.5f + i * 2f), edge)
    }
}

// ---------------------------------------------------------------------------
// L'écran
// ---------------------------------------------------------------------------

@Composable
internal fun StarsMenu(controller: ArcadeController, art: StarArt, menu: StarsMenuArt, scene: StarScene, onBack: () -> Unit) {
    val lay = menu.lay
    val dens = LocalDensity.current.density
    val time = remember(menu) { mutableFloatStateOf(0f) }
    // instant d'apparition de chaque élément (titre, lunettes, durée) : dès que son dessin est prêt
    val born = remember(menu) { FloatArray(5) { -1f } }
    var picked by remember(menu) { mutableIntStateOf(-1) }
    val dive = remember(menu) { mutableFloatStateOf(0f) }
    val press = remember { Array(3) { Animatable(1f) } }
    val scope = rememberCoroutineScope()
    // records de chaque niveau, à la durée réglée (le premier niveau est un jeu libre, sans score)
    val bests = remember(controller, HighScores.version.value) {
        IntArray(3) { if (it == 0) 0 else HighScores.best(arcadeScoreKey(controller.gameKey, LEVELS[it], controller.durationSec)) }
    }
    // niveau mis en avant : celui de la dernière partie (ou le niveau par défaut) ; la lunette le regarde
    val focus = if (picked >= 0) picked else controller.level.ordinal
    LaunchedEffect(scene, focus) { scene.aim(lay.cx[focus], lay.cy[focus]) }

    LaunchedEffect(menu, controller) {
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1e9f).coerceIn(0f, 0.05f); last = now
            val t = time.floatValue + dt
            // (les étoiles d'abord ; puis un élément à la fois, à 0,08 s d'intervalle au moins)
            val ok = if (art.stage < 1) min(menu.ready, 1) else menu.ready
            for (k in 0 until ok) if (born[k] < 0f) born[k] = if (k == 0) t else max(t, born[k - 1] + 0.08f)
            scene.step(dt)
            time.floatValue = t
            if (picked >= 0) {
                dive.floatValue += dt / DIVE_S
                if (dive.floatValue >= 1f) { controller.startGame(LEVELS[picked]); break }
            }
        }
    }

    Canvas(Modifier.fillMaxSize()) {
        val t = time.floatValue
        val z = dive.floatValue.coerceIn(0f, 1f)
        val rest = 1f - starSmooth(z / 0.40f)                      // tout ce qui n'est pas la lunette choisie s'efface
        val dp = dens
        for (pass in 0..1) for (i in 0..2) {
            // la lunette choisie passe devant les autres
            if ((i == picked) != (pass == 1) || born[i + 1] < 0f) continue
            val a = ((t - born[i + 1]) / 0.42f).coerceIn(0f, 1f)
            if (a <= 0f) continue
            drawLens(art, menu, i, t, starBackOut(a) * press[i].value, min(1f, a * 3f) * (if (i == picked) 1f else rest), i == focus, if (i == picked) z else 0f, bests[i], rest)
        }
        val img = menu.title[((t * 5f).toInt()) % STAR_BOIL] ?: menu.title[0]
        if (img != null && born[0] >= 0f) {
            val a = ((t - born[0]) / 0.45f).coerceIn(0f, 1f)
            crayonSprite(img, lay.titleCx, lay.titleCy - (1f - starBackOut(a)) * 70f * dp - z * 60f * dp, img.width.toFloat(), sin(t * 1.4f) * 1.1f, min(1f, a * 3f) * rest)
        }
    }

    // zones de toucher : un grand carré par lunette
    val names = levelNames()
    for (i in 0..2) {
        val best = if (bests[i] > 0) ". " + stringResource(R.string.best, bests[i]) else ""
        Box(
            Modifier.offset { IntOffset((lay.cx[i] - lay.d / 2f).roundToInt(), (lay.cy[i] - lay.d / 2f).roundToInt()) }
                .size((lay.d / dens).dp)
                .semantics { contentDescription = names[i] + best; role = Role.Button }
                .clickableNoRipple {
                    if (picked < 0 && born[i + 1] >= 0f) {
                        picked = i
                        scope.launch { press[i].snapTo(0.92f); press[i].animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }
                    }
                }
        )
    }
    if (menu.ready >= 5) DurationDial(
        controller.durationSec, menu,
        // (l'horloge est lue d'abord : c'est elle qui fait redessiner)
        appear = { val t = time.floatValue; if (born[4] < 0f) 0f else ((t - born[4]) / 0.35f).coerceIn(0f, 1f) },
        rest = { 1f - starSmooth(dive.floatValue / 0.4f) }
    ) { if (picked < 0) Settings.chooseStarsDuration(it) }
    BackButton(onBack = onBack)
}

/** Une lunette : le ciel, ce qui y tombe, l'anneau, le record accroché au bord, le nom. [z] : plongée (0 à 1). */
private fun DrawScope.drawLens(art: StarArt, menu: StarsMenuArt, i: Int, t: Float, scale: Float, alpha: Float, focus: Boolean, z: Float, best: Int, rest: Float) {
    val lay = menu.lay; val dp = lay.dp
    val sky = menu.sky[i] ?: return; val ring = menu.ring[i] ?: return
    // la lunette mise en avant respire
    val breathe = if (focus && z <= 0f) 1f + 0.018f * sin(t * 3.1f) else 1f
    // plongée : elle grandit jusqu'à ce que son anneau sorte de l'écran, le ciel peint laisse place au vrai
    val full = sqrt(lay.w * lay.w + lay.h * lay.h) / (lay.d * 0.80f)
    val d = lay.d * scale * breathe * (1f + (full - 1f) * z * z * (0.35f + 0.65f * z))
    val mv = starSmooth(z)
    val cx = lay.cx[i] + (lay.w / 2f - lay.cx[i]) * mv; val cy = lay.cy[i] + (lay.h / 2f - lay.cy[i]) * mv
    if (focus && z <= 0f) art.glow?.let { crayonSprite(it, cx, cy, d * 1.50f, 0f, alpha * (0.62f + 0.22f * sin(t * 3.1f))) }
    crayonSprite(sky, cx, cy, d, 0f, alpha * (1f - starSmooth((z - 0.30f) / 0.45f)))
    rainPreview(art, i, cx, cy, d * 0.5f * 0.86f, t, alpha * (1f - starSmooth(z / 0.6f)), dp)
    crayonSprite(ring, cx, cy, d, 0f, alpha)
    val a = alpha * rest
    if (a <= 0.01f) return
    if (best > 0) {
        val b = lay.badge; val bx = lay.badgeX(i); val by = lay.badgeY(i) + 1.2f * dp * sin(t * 2.2f + i)
        menu.badge?.let { crayonSprite(it, bx, by, b * scale, 0f, a) }
        art.crown?.let { crayonSprite(it, bx - b * 0.07f, by - b * 0.45f, b * 0.60f * scale, -12f, a) }
        crayonNumber(art.digits, best, bx, by + b * 0.05f, b * 0.46f * scale, b * 0.62f, a)
    }
    menu.names[i]?.let { crayonSprite(it, lay.cx[i], lay.cy[i] + lay.d * 0.5f - lay.pillH * 0.34f, it.width * scale, 0f, a) }
}

/** Durée de la partie : un cadran qui se remplit entre deux gros galets − et +, par pas de 10 s (10 s à 3 min). */
@Composable
private fun DurationDial(seconds: Int, menu: StarsMenuArt, appear: () -> Float, rest: () -> Float, onChange: (Int) -> Unit) {
    val lay = menu.lay
    val label = stringResource(R.string.game_duration_label)
    val pill = menu.durPill ?: return; val btn = menu.durBtn ?: return
    Row(
        Modifier.offset { IntOffset((lay.durCx - DUR_TOTAL / 2f * lay.dp).roundToInt(), (lay.durCy - DUR_H / 2f * lay.dp).roundToInt()) }
            .graphicsLayer { val s = starBackOut(appear()); scaleX = s; scaleY = s; alpha = min(1f, appear() * 3f) * rest() },
        verticalAlignment = Alignment.CenterVertically
    ) {
        StepDisc(btn, false, seconds > ARCADE_DURATION_MIN, "$label −") { onChange((seconds - ARCADE_DURATION_STEP).coerceAtLeast(ARCADE_DURATION_MIN)) }
        val time = "%d:%02d".format(seconds / 60, seconds % 60)
        Box(
            Modifier.padding(horizontal = 4.dp).size(DUR_W.dp, DUR_H.dp).semantics { contentDescription = "$label $time" },
            contentAlignment = Alignment.Center
        ) {
            Image(pill, null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
            Row(Modifier.padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                val fill = remember { Animatable(seconds / ARCADE_DURATION_MAX.toFloat()) }
                LaunchedEffect(seconds) { fill.animateTo(seconds / ARCADE_DURATION_MAX.toFloat(), spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }
                Canvas(Modifier.size(28.dp)) { val r = size.minDimension / 2f; crayonClock(r, r, r, fill.value, Color(0xFFFFB32E)) }
                Text(time, color = StarInk, fontFamily = StarFont, fontWeight = FontWeight.Black, fontSize = crayonTextSize(22f), maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 6.dp))
            }
        }
        StepDisc(btn, true, seconds < ARCADE_DURATION_MAX, "$label +") { onChange((seconds + ARCADE_DURATION_STEP).coerceAtMost(ARCADE_DURATION_MAX)) }
    }
}

@Composable
private fun StepDisc(bg: ImageBitmap, plus: Boolean, enabled: Boolean, description: String, onClick: () -> Unit) {
    val press = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    Box(
        Modifier.size(DUR_BTN.dp)
            .semantics { contentDescription = description; role = Role.Button }
            .graphicsLayer { scaleX = press.value; scaleY = press.value; alpha = if (enabled) 1f else 0.42f }
            .clickableNoRipple {
                if (enabled) {
                    scope.launch { press.snapTo(0.82f); press.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }
                    onClick()
                }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f; val cy = r - 1.5f * density; val l = r * 0.36f; val sw = r * 0.21f
            crayonSprite(bg, r, r, 2f * r)
            drawLine(StarInk, Offset(r - l, cy), Offset(r + l, cy), sw, StrokeCap.Round)
            if (plus) drawLine(StarInk, Offset(r, cy - l), Offset(r, cy + l), sw, StrokeCap.Round)
        }
    }
}
