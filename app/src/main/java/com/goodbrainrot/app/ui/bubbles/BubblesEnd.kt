package com.goodbrainrot.app.ui.bubbles

import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.HighScores
import com.goodbrainrot.app.ui.ArcadeController
import com.goodbrainrot.app.ui.clickableNoRipple
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import com.goodbrainrot.app.ui.fx.Celebration
import com.goodbrainrot.app.ui.fx.Party
import com.goodbrainrot.app.ui.fx.partyKeep

// ===========================================================================
// « Les bulles » — écran de fin. Le score est écrit DANS une grosse bulle de savon (une vraie, dessinée
// par OpenGL avec les autres) qui gonfle à mesure que le compteur monte ; les meilleurs scores sont cinq
// bulles de plus en plus petites qui remontent du fond se ranger en ligne. On peut toutes les toucher :
// elles tremblotent comme de la gelée.
//
// Trois ambiances : record battu (bulle dorée, rayons, confettis, et le canard de bain qui danse dessus),
// partie ordinaire (bulle irisée, gerbe de gouttelettes), zéro point (petite bulle, le canard vient encourager).
//
// L'écran calcule à chaque image la place et la taille des bulles et les donne au monde (BubblesWorld) ;
// les textes Compose suivent exactement le même calcul, donc ils restent collés à leur bulle.
// ===========================================================================

private const val BEST = 5
/** Taille du canard du record (fraction du rayon de la grosse bulle), en portrait et en paysage. */
private const val DUCK_K_PORTRAIT = 0.36f
private const val DUCK_K_LAND = 0.30f
/**
 * Hauteur que le canard du record atteint au-dessus du centre de la grosse bulle, en rayons de bulle : le rayon, plus
 * son perchoir (0,62 s), son saut (0,60 s) et le haut de sa tête (~1,05 s), s = taille du canard.
 */
private const val DUCK_REACH_PORTRAIT = 1f + (0.62f + 0.60f + 1.05f) * DUCK_K_PORTRAIT
private const val DUCK_REACH_LAND = 1f + (0.62f + 0.60f + 1.05f) * DUCK_K_LAND
private val Navy = Color(0xFF0B2A5B)
private val DATE_RE = Regex("""\d{2}/\d{2}/\d{2}""")

private class BubLayout(val w: Float, val h: Float, val dp: Float) {
    val land = w > h
    val titleCx: Float; val titleCy: Float; val titleMaxW: Float
    val bigCx: Float; val bigCy: Float; val bigR: Float
    val labelCx: Float; val labelCy: Float
    val bx = FloatArray(BEST); val by = FloatArray(BEST); val br = FloatArray(BEST)
    val replayW: Float; val replayH: Float; val replayCx: Float; val replayCy: Float
    val backW: Float; val backH: Float; val backCx: Float; val backCy: Float

    init {
        val r1: Float; val rowCx: Float; val rowCy: Float; val zig: Float
        if (!land) {
            titleCx = w / 2f; titleCy = h * 0.105f; titleMaxW = w * 0.90f
            bigR = min(w * 0.29f, h * 0.140f)
            // le canard du record danse sur la bulle : on la descend assez pour qu'il ne passe jamais sous le titre
            // (la vue GL est dessinée sous les textes Compose : seul l'espacement peut l'empêcher)
            val titleBottom = titleCy + 0.75f * min(44f * dp, h * 0.062f)
            bigCx = w / 2f; bigCy = max(h * 0.175f + bigR * 1.25f, titleBottom + 8f * dp + DUCK_REACH_PORTRAIT * bigR)
            r1 = min(w * 0.098f, h * 0.056f); zig = h * 0.011f
            replayW = min(w * 0.80f, 330f * dp); replayH = min(72f * dp, h * 0.098f)
            backW = min(w * 0.50f, 210f * dp); backH = min(58f * dp, h * 0.080f)
            replayCx = w / 2f; backCx = w / 2f
            backCy = h - backH * 0.5f - h * 0.022f
            replayCy = backCy - backH * 0.5f - replayH * 0.5f - h * 0.012f
            // (écran court : la rangée remonte, pour que les dates, sous les bulles, ne passent jamais sous « Rejouer »)
            val floor = replayCy - replayH * 0.52f - 20f * dp - zig - r1; val wish = bigCy + bigR + h * 0.060f
            rowCx = w / 2f; rowCy = min(wish + h * 0.035f + r1, floor)
            labelCx = w / 2f; labelCy = min(wish, rowCy - r1 - zig * 0.4f - 15f * dp)
        } else {
            val split = w * 0.45f
            titleCx = (62f * dp + split) / 2f; titleCy = h * 0.130f; titleMaxW = split - 72f * dp
            bigR = min(h * 0.235f, split * 0.30f)          // (plus petite : le canard doit tenir sous le titre)
            val titleBottom = titleCy + 0.75f * min(44f * dp, h * 0.15f)
            bigCx = split / 2f + 10f * dp
            bigCy = max(h * 0.670f, titleBottom + 8f * dp + DUCK_REACH_LAND * bigR).coerceAtMost(h - bigR * 1.04f)
            val x0 = split + w * 0.02f; val x1 = w * 0.975f
            labelCx = (x0 + x1) / 2f; labelCy = h * 0.090f
            r1 = min((x1 - x0) / BEST * 0.46f, h * 0.150f)
            rowCx = labelCx; rowCy = labelCy + h * 0.075f + r1; zig = h * 0.018f
            replayH = min(66f * dp, h * 0.190f); backH = replayH * 0.86f
            val zone = x1 - x0
            replayW = zone * 0.58f; backW = zone * 0.36f
            replayCx = x0 + replayW / 2f; backCx = x1 - backW / 2f
            replayCy = h - replayH * 0.5f - h * 0.050f; backCy = replayCy
        }
        // rangée des meilleurs scores : de la plus grosse à la plus petite, en léger zigzag
        val gap = 9f * dp
        var total = 0f
        for (i in 0 until BEST) { br[i] = r1 * (1f - 0.085f * i); total += 2f * br[i] }
        total += gap * (BEST - 1)
        var x = rowCx - total / 2f
        for (i in 0 until BEST) { bx[i] = x + br[i]; by[i] = rowCy + (if (i % 2 == 1) zig else -zig * 0.4f); x += 2f * br[i] + gap }
    }
}

private fun backOut(x: Float): Float { val u = x.coerceIn(0f, 1f) - 1f; return 1f + 2.70158f * u * u * u + 1.70158f * u * u }
private fun smooth(x: Float): Float { val u = x.coerceIn(0f, 1f); return u * u * (3f - 2f * u) }
private fun easeOut(x: Float): Float { val u = 1f - x.coerceIn(0f, 1f); return 1f - u * u * u }

private const val T_BIG = 0.25f        // la grosse bulle arrive
private const val T_COUNT = 0.85f      // le compteur démarre
private const val T_BEST = 0.60f       // les bulles des meilleurs scores remontent
private const val T_BUTTONS = 0.80f

/** Chorégraphie de l'écran de fin : tout est fonction du temps, pour que le monde GL et les textes soient d'accord. */
private class BubAnim(var lay: BubLayout, val score: Int, val record: Boolean, val nBest: Int, val mine: Int) {
    val time = mutableFloatStateOf(0f)
    val shown = mutableIntStateOf(0)
    val zero = score <= 0
    private val countDur = if (zero) 0f else (0.45f + score * 0.012f).coerceIn(0.6f, 1.7f)
    val tEnd = if (zero) T_COUNT else T_COUNT + countDur
    var stamped = false
    var lastTick = -9f
    var mineLanded = false
    var confettiLeft = 0
    /** Bas du titre tel qu'il est vraiment dessiné (px, repère de l'écran de jeu ; < 0 = pas encore mesuré). */
    var titleBottom = -1f
    var titleRowBottomInRoot = -1f
    var originYInRoot = 0f
    var confettiAt = 0f

    fun countFrac(t: Float): Float = if (zero) 0f else smooth((t - T_COUNT) / countDur)

    /** Taille de la grosse bulle (fraction de son rayon final) : elle gonfle avec le compteur. */
    fun bigScale(t: Float): Float = backOut((t - T_BIG) / 0.55f) * (if (zero) 0.62f else 0.56f + 0.44f * countFrac(t))
    fun bigX(t: Float): Float = lay.bigCx + sin(t * 0.9f) * 3f * lay.dp
    fun bigY(t: Float): Float = lay.bigCy + sin(t * 1.3f) * 5f * lay.dp + (1f - easeOut((t - T_BIG) / 0.7f)) * lay.h * 0.22f

    /** Arrivée de la bulle du rang [i] (0 → 1) ; celle de la partie jouée arrive en dernier, une fois le score compté. */
    fun bestA(i: Int, t: Float): Float {
        val t0 = if (i == mine) max(tEnd + 0.15f, T_BEST + 0.3f) else T_BEST + 0.13f * i
        return ((t - t0) / 0.8f).coerceIn(0f, 1f)
    }
    fun bestX(i: Int, t: Float): Float = lay.bx[i] + sin(t * 1.1f + i * 1.7f) * 2.5f * lay.dp
    fun bestY(i: Int, t: Float): Float =
        lay.by[i] + sin(t * 1.5f + i * 2.1f) * 4f * lay.dp + (1f - backOut(bestA(i, t))) * (lay.h - lay.by[i] + lay.br[i] * 2f)
    fun bestR(i: Int, t: Float): Float = lay.br[i] * (0.7f + 0.3f * smooth(bestA(i, t) * 1.4f)) * (if (i == mine) 1.06f else 1f)
}

@Composable
internal fun BubblesGameOver(controller: ArcadeController, world: BubblesWorld, hands: HandsPlay? = null, onReplay: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current
    @Suppress("UNUSED_EXPRESSION") HighScores.version.value
    val scores = remember(HighScores.version.value, controller.scoreKey) { HighScores.top(controller.scoreKey).take(BEST) }
    val score = controller.score
    val record = controller.isNewTopScore
    // place de la partie qui vient de se jouer dans le top 5 (-1 : elle n'y est pas)
    val mine = remember(scores, score) {
        if (score <= 0) -1 else scores.indexOfLast { it.score == score && it.name == HighScores.today() }
    }
    val titleText = stringResource(if (record) R.string.champion else if (score <= 0) R.string.end_try_again else R.string.end_well_done).uppercase()

    val originY = remember { FloatArray(1) }
    // le monde des bulles va jusqu'aux bords du téléphone, cet écran s'arrête aux barres : décalage entre les deux repères
    val safe = WindowInsets.safeDrawing
    val ox = safe.getLeft(density, LocalLayoutDirection.current).toFloat(); val oy = safe.getTop(density).toFloat()
    BoxWithConstraints(modifier = Modifier.fillMaxSize().onGloballyPositioned { originY[0] = it.positionInRoot().y }) {
        val wPx = constraints.maxWidth.toFloat(); val hPx = constraints.maxHeight.toFloat()
        val lay = remember(wPx, hPx, density.density) { BubLayout(wPx, hPx, density.density) }
        // (l'animation survit à une rotation de l'écran : seule la mise en page change)
        val anim = remember(controller.startToken) { BubAnim(lay, score, record, scores.size, mine) }
        anim.lay = lay
        anim.originYInRoot = originY[0]

        // les bulles de scène quittent le monde avec l'écran
        DisposableEffect(world) { onDispose { synchronized(world) { world.stageClear() } } }
        LaunchedEffect(anim) {
            var last = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                val dt = ((now - last) / 1e9f).coerceIn(0f, 0.05f); last = now
                val t = anim.time.floatValue + dt
                val lay = anim.lay                     // (la mise en page du moment : elle change si l'écran tourne)
                val duckS = lay.bigR * (if (lay.land) DUCK_K_LAND else DUCK_K_PORTRAIT)
                synchronized(world) {
                    world.stagePlace(0, anim.bigX(t) + ox, anim.bigY(t) + oy, lay.bigR * anim.bigScale(t), 0.58f, if (record) 2f else 0f)
                    for (i in 0 until BEST) {
                        if (i < anim.nBest && anim.bestA(i, t) > 0f)
                            world.stagePlace(i + 1, anim.bestX(i, t) + ox, anim.bestY(i, t) + oy, anim.bestR(i, t), (i * 2 % 6) / 6f, if (i == mine) 2f else 0f)
                        else world.stagePlace(i + 1, 0f, 0f, 0f, 0f, 0f)
                    }
                    // le canard suit la grosse bulle : perché dessus (record) ou venu se poser à côté (zéro point)
                    // (plafond : le bas du titre mesuré + une marge — la vue GL est sous les textes, le canard ne doit pas y passer)
                    val ceil = if (anim.titleRowBottomInRoot > 0f) anim.titleRowBottomInRoot - anim.originYInRoot + 6f * lay.dp + oy else -1f
                    if (anim.stamped && record) world.stageDuck(1, anim.bigX(t) + ox, anim.bigY(t) + oy - lay.bigR - duckS * 0.62f, duckS, ceil)
                    else if (anim.zero && t > T_COUNT) world.stageDuck(2, anim.bigX(t) + ox + lay.bigR * 0.98f, anim.bigY(t) + oy + lay.bigR * 0.12f, duckS * 1.1f, ceil)
                }
                // le compteur monte : la bulle fait « bloup », un ton plus haut à chaque fois
                val frac = anim.countFrac(t)
                val v = if (anim.stamped) score else (score * frac).toInt()
                if (v != anim.shown.intValue) {
                    anim.shown.intValue = v
                    if (!anim.stamped && t - anim.lastTick > 0.12f) {
                        anim.lastTick = t
                        SoundEngine.playBubbleHit(1 + (frac * 6f).toInt())
                        synchronized(world) { world.stagePoke(0, 0.30f) }
                    }
                }
                if (!anim.stamped && t >= anim.tEnd) {
                    anim.stamped = true
                    anim.shown.intValue = score
                    if (anim.zero) {
                        SoundEngine.playZenPop()
                    } else {
                        synchronized(world) { world.stagePoke(0, 1.3f); world.stageSparkle(0, if (record) 26 else 12) }
                        if (record) {
                            SoundEngine.playFanfare(); Celebration.burst(Party.BIG)
                            synchronized(world) { world.celebrate(); world.stageRays(true) }
                            anim.confettiLeft = 4; anim.confettiAt = t
                        } else {
                            SoundEngine.playMagic(); Haptics.tap(context)
                        }
                    }
                }
                if (anim.confettiLeft > 0 && t >= anim.confettiAt) {
                    anim.confettiLeft--; anim.confettiAt = t + 0.85f
                    synchronized(world) { world.stageConfetti(46) }
                }
                // la bulle de la partie jouée prend sa place parmi les meilleures
                if (mine >= 0 && !anim.mineLanded && anim.bestA(mine, t) >= 0.80f) {
                    anim.mineLanded = true
                    synchronized(world) { world.stagePoke(mine + 1, 1f); world.stageSparkle(mine + 1, 10) }
                    SoundEngine.playChime()
                }
                anim.time.floatValue = t
            }
        }

        // toucher : les bulles de scène tremblotent, le vide fait un rond de lumière
        Box(modifier = Modifier.fillMaxSize().pointerInput(world) {
            awaitPointerEventScope {
                while (true) {
                    val ev = awaitPointerEvent()
                    for (c in ev.changes) if (c.changedToDown()) {
                        val hit = synchronized(world) { world.stageTap(c.position.x + ox, c.position.y + oy) }
                        if (hit >= 0) { Haptics.tap(context); SoundEngine.playBubbleHit(if (hit == 0) 2 else 3 + hit) }
                    }
                }
            }
        })

        BubbleTitle(titleText, record, anim)

        // ---- le score, dans la grosse bulle
        val bigD = with(density) { (lay.bigR * 2f).toDp() }
        Box(
            modifier = Modifier
                .offset { IntOffset((lay.bigCx - lay.bigR).roundToInt(), (lay.bigCy - lay.bigR).roundToInt()) }
                .size(bigD)
                .graphicsLayer {
                    val t = anim.time.floatValue
                    translationX = anim.bigX(t) - lay.bigCx; translationY = anim.bigY(t) - lay.bigCy
                    val s = anim.bigScale(t).coerceAtLeast(0f)
                    scaleX = s; scaleY = s
                    // (le nombre apparaît quand la bulle a presque fini de monter : il ne la devance jamais)
                    alpha = ((t - T_BIG - 0.30f) / 0.3f).coerceIn(0f, 1f)
                },
            contentAlignment = Alignment.Center
        ) {
            // ombre douce au cœur de la bulle : le nombre se lit sur n'importe quel décor
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f
                drawCircle(Brush.radialGradient(0f to Color(0x8A06183C), 0.62f to Color(0x4D06183C), 1f to Color.Transparent, radius = r * 0.86f), r * 0.86f)
            }
            val digits = score.toString().length
            val numPx = lay.bigR * (if (digits <= 2) 0.86f else if (digits == 3) 0.70f else if (digits == 4) 0.54f else 0.44f)
            val subPx = lay.bigR * 0.21f
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "${anim.shown.intValue}", color = if (record) Gold else Color.White, fontFamily = BubbleFont, fontWeight = FontWeight.Black,
                    fontSize = with(density) { numPx.toSp() }, lineHeight = with(density) { (numPx * 1.02f).toSp() }, maxLines = 1,
                    style = TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color(0xB3041230), Offset(0f, numPx * 0.05f), numPx * 0.10f))
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BubbleIcon(Modifier.size(with(density) { (subPx * 0.95f).toDp() }))
                    Text(
                        "${controller.pops}", color = Color.White, fontFamily = BubbleFont, fontWeight = FontWeight.Bold,
                        fontSize = with(density) { subPx.toSp() }, maxLines = 1, style = TextStyle(shadow = SoftShadow),
                        modifier = Modifier.padding(start = with(density) { (subPx * 0.35f).toDp() })
                    )
                }
            }
        }

        // ---- les meilleurs scores : une bulle par rang
        if (scores.isNotEmpty()) {
            val wide = if (lay.land) 0.5f else 0.92f          // (« MEJORES PUNTUACIONES » ne tient pas dans une moitié d'écran debout)
            Box(
                modifier = Modifier.offset { IntOffset((lay.labelCx - lay.w * wide / 2f).roundToInt(), (lay.labelCy - 11f * lay.dp).roundToInt()) }
                    .width(with(density) { (lay.w * wide).toDp() })
                    .graphicsLayer { alpha = smooth((anim.time.floatValue - T_BEST) / 0.4f) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    stringResource(R.string.high_scores), color = Color.White, fontFamily = BubbleFont, fontWeight = FontWeight.Bold,
                    fontSize = 13.sp, letterSpacing = 1.2.sp, maxLines = 1, textAlign = TextAlign.Center, style = TextStyle(shadow = SoftShadow)
                )
            }
        }
        scores.forEachIndexed { i, e ->
            val r = lay.br[i]
            val isMine = i == mine
            val digits = e.score.toString().length
            val numPx = r * (if (digits <= 2) 0.84f else if (digits == 3) 0.64f else 0.50f)
            val dateH = 18.dp
            Column(
                modifier = Modifier
                    .offset { IntOffset((lay.bx[i] - r).roundToInt(), (lay.by[i] - r).roundToInt()) }
                    .graphicsLayer {
                        val t = anim.time.floatValue
                        translationX = anim.bestX(i, t) - lay.bx[i]; translationY = anim.bestY(i, t) - lay.by[i]
                        alpha = smooth((anim.bestA(i, t) - 0.45f) / 0.3f)
                    },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(modifier = Modifier.size(with(density) { (r * 2f).toDp() }), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val rr = size.minDimension / 2f
                        drawCircle(Brush.radialGradient(0f to Color(0x7A06183C), 0.6f to Color(0x4006183C), 1f to Color.Transparent, radius = rr * 0.84f), rr * 0.84f)
                    }
                    Text(
                        "${e.score}", color = if (isMine) Gold else Color.White, fontFamily = BubbleFont, fontWeight = FontWeight.Black,
                        fontSize = with(density) { numPx.toSp() }, maxLines = 1, style = TextStyle(shadow = SoftShadow)
                    )
                }
                // la date de la partie (les anciennes entrées « AAA », d'avant les scores datés, n'en ont pas)
                if (DATE_RE.matches(e.name)) {
                    Text(
                        e.name, color = if (isMine) Gold else Color.White.copy(alpha = 0.88f), fontFamily = BubbleFont, fontWeight = FontWeight.Bold,
                        fontSize = with(density) { (10f * lay.dp).toSp() }, maxLines = 1, softWrap = false, style = TextStyle(shadow = SoftShadow),
                        modifier = Modifier.padding(top = 3.dp).graphicsLayer { alpha = smooth((anim.bestA(i, anim.time.floatValue) - 0.8f) / 0.2f) }
                    )
                } else Spacer(Modifier.size(dateH))
            }
        }

        GlossButton(stringResource(R.string.replay), true, lay.replayCx, lay.replayCy, lay.replayW, lay.replayH, anim, T_BUTTONS, onReplay)
        GlossButton(stringResource(R.string.back), false, lay.backCx, lay.backCy, lay.backW, lay.backH, anim, T_BUTTONS + 0.12f, onBack)
        if (hands != null) {
            // sans toucher l'écran : « Rejouer » est tout en bas, hors de portée des mains ; une bulle à leur hauteur fait pareil
            val free = lay.w - lay.bigCx - lay.bigR; val r = if (lay.land) lay.h * 0.115f else free * 0.45f
            val cx = if (lay.land) lay.w * 0.93f - r else lay.w - free / 2f; val cy = if (lay.land) lay.h * 0.60f else lay.bigCy
            DisposableEffect(hands, cx, cy, r, ox, oy) { hands.key = androidx.compose.ui.geometry.Rect(cx + ox - r * 1.15f, cy + oy - r * 1.15f, cx + ox + r * 1.15f, cy + oy + r * 1.15f); onDispose { hands.key = null } }
            val side = with(density) { (r * 2f).toDp() }
            HandsReplay(hands, (anim.tEnd * 1000f).toLong() + 1600L, Modifier.offset { IntOffset((cx - r).roundToInt(), (cy - r).roundToInt()) }.size(side), onReplay) { replayIcon(Color(0xFF07294A)) }
        }
        BubbleBackButton(onBack = onBack, modifier = Modifier.align(Alignment.TopStart))
    }
}

/** Titre : chaque lettre tombe à son tour puis ondule ; contour bleu nuit, remplissage clair (doré pour un record). */
@Composable
private fun BubbleTitle(text: String, record: Boolean, anim: BubAnim) {
    val density = LocalDensity.current
    val lay = anim.lay
    // taille : la plus grande qui tient sur une ligne (largeur moyenne d'une lettre de Rubik Black ≈ 0,70 em)
    val units = text.sumOf { if (it == ' ') 0.30 else if (it == '!' || it == '?' || it == '¡' || it == '¿') 0.42 else 0.72 }.toFloat()
    val px = min(lay.titleMaxW / units, min(44f * lay.dp, lay.h * (if (lay.land) 0.15f else 0.062f)))
    val fs = with(density) { px.toSp() }
    val fill = remember(record) {
        if (record) Brush.verticalGradient(listOf(Color(0xFFFFF6C2), Color(0xFFFFC93C)))
        else Brush.verticalGradient(listOf(Color.White, Color(0xFFBDF1FF)))
    }
    val outline = remember(px) { TextStyle(drawStyle = Stroke(width = px * 0.20f, join = StrokeJoin.Round)) }
    val boxH = px * 1.5f
    Box(
        modifier = Modifier
            .offset { IntOffset((lay.titleCx - lay.titleMaxW / 2f).roundToInt(), (lay.titleCy - boxH / 2f).roundToInt()) }
            .size(with(density) { lay.titleMaxW.toDp() }, with(density) { boxH.toDp() }),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.onGloballyPositioned { anim.titleRowBottomInRoot = it.boundsInRoot().bottom }) {
            text.forEachIndexed { i, ch ->
                if (ch == ' ') { Spacer(Modifier.width(with(density) { (px * 0.28f).toDp() })); return@forEachIndexed }
                Box(modifier = Modifier.graphicsLayer {
                    val t = anim.time.floatValue
                    val a = ((t - 0.04f - i * 0.045f) / 0.38f).coerceIn(0f, 1f)
                    val s = backOut(a)
                    scaleX = s; scaleY = s; alpha = min(1f, a * 3f)
                    val party = record && t > anim.tEnd
                    translationY = (1f - a) * -px * 1.2f +
                        (if (party) -abs(sin(t * 4.4f - i * 0.45f)) * px * 0.20f else sin(t * 2.2f - i * 0.55f) * px * 0.07f)
                    rotationZ = sin(t * 2.2f - i * 0.55f) * (if (party) 7f else 3.5f)
                }) {
                    val c = ch.toString()
                    Text(c, color = Navy, fontFamily = BubbleFont, fontWeight = FontWeight.Black, fontSize = fs, maxLines = 1, style = outline)
                    Text(c, fontFamily = BubbleFont, fontWeight = FontWeight.Black, fontSize = fs, maxLines = 1, style = TextStyle(brush = fill))
                }
            }
        }
    }
}

/** Gros bouton « goutte d'eau » : Rejouer plein et brillant, Retour en verre. */
@Composable
private fun GlossButton(
    label: String, primary: Boolean, cx: Float, cy: Float, wPx: Float, hPx: Float,
    anim: BubAnim, appearAt: Float, onClick: () -> Unit
) {
    val density = LocalDensity.current
    val press = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val pill = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .offset { IntOffset((cx - wPx / 2f).roundToInt(), (cy - hPx / 2f).roundToInt()) }
            .size(with(density) { wPx.toDp() }, with(density) { hPx.toDp() })
            .partyKeep()
            .graphicsLayer {
                val t = anim.time.floatValue
                val a = ((t - appearAt) / 0.34f).coerceIn(0f, 1f)
                // Rejouer « respire » une fois le score compté : c'est le bouton à toucher
                val breathe = if (primary && t > anim.tEnd + 0.4f) 1f + 0.035f * sin((t - anim.tEnd) * 3.4f) else 1f
                val s = backOut(a) * press.value * breathe
                scaleX = s; scaleY = s; alpha = min(1f, a * 3f)
            }
            .semantics { contentDescription = label; role = Role.Button }
            .clickableNoRipple {
                if (anim.time.floatValue < appearAt) return@clickableNoRipple
                scope.launch { press.snapTo(0.88f); press.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier.fillMaxSize()
                .then(if (primary) Modifier.shadow(10.dp, pill, clip = false, ambientColor = Color(0xFF04264A), spotColor = Color(0xFF04264A)) else Modifier)
                .clip(pill)
                .background(
                    if (primary) Brush.verticalGradient(listOf(Color(0xFFA6FBEA), Color(0xFF4CC4F7), Color(0xFF2B96E4)))
                    else Brush.verticalGradient(listOf(Color(0x66143A6E), Color(0x7A081430)))
                )
                .border(if (primary) 2.5.dp else 1.5.dp, Color.White.copy(alpha = if (primary) 0.85f else 0.50f), pill)
        ) {
            // reflets : un voile clair sur la moitié haute, et le croissant de lumière d'une bulle
            Canvas(modifier = Modifier.fillMaxSize()) {
                val h = size.height; val w = size.width
                val inset = h * 0.09f
                drawRoundRect(
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = if (primary) 0.62f else 0.22f), Color.Transparent), startY = inset, endY = h * 0.52f),
                    Offset(inset * 1.6f, inset), Size(w - inset * 3.2f, h * 0.44f), CornerRadius(h * 0.22f, h * 0.22f)
                )
                drawArc(Color.White.copy(alpha = if (primary) 0.9f else 0.5f), 190f, 55f, false, Offset(h * 0.16f, h * 0.16f), Size(h * 0.68f, h * 0.68f),
                    style = Stroke(h * 0.055f, cap = StrokeCap.Round))
            }
        }
        val ink = if (primary) Color(0xFF07294A) else Color.White
        // le mot tient toujours en entier : sur une touche étroite les marges se serrent, puis la lettre rapetisse
        val edge = min(with(density) { 16.dp.toPx() }, wPx * 0.08f); val gap = min(with(density) { 10.dp.toPx() }, wPx * 0.05f)
        val full = min(hPx * (if (primary) 0.34f else 0.32f), 24f * anim.lay.dp); val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        // (l'écart entre les lettres suit leur taille : celui du thème, fixe, ne serait ni mesuré ni réduit)
        val apart = 0.028.em
        val letter = remember(label, wPx, hPx, full, density) {
            val wide = measurer.measure(label, androidx.compose.ui.text.TextStyle(fontFamily = BubbleFont, fontWeight = FontWeight.Black, fontSize = with(density) { full.toSp() }, letterSpacing = apart), softWrap = false, maxLines = 1).size.width
            full * min(1f, (wPx - 2f * edge - gap - hPx * 0.40f) * 0.98f / wide.coerceAtLeast(1))
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = with(density) { edge.toDp() })) {
            Canvas(modifier = Modifier.size(with(density) { (hPx * 0.40f).toDp() })) { if (primary) replayIcon(ink) else backIcon(ink) }
            Text(
                label, color = ink, fontFamily = BubbleFont, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false,
                fontSize = with(density) { letter.toSp() }, letterSpacing = apart, modifier = Modifier.padding(start = with(density) { gap.toDp() })
            )
        }
    }
}

/** Flèche « encore un tour » : un arc ouvert en haut à droite, terminé par une pointe. */
internal fun DrawScope.replayIcon(color: Color) {
    val r = size.minDimension / 2f; val sw = r * 0.30f
    val ra = r - sw * 0.9f
    drawArc(color, 20f, 290f, false, Offset(r - ra, r - ra), Size(2f * ra, 2f * ra), style = Stroke(sw, cap = StrokeCap.Round))
    val th = 310f * PI.toFloat() / 180f
    val px = r + ra * cos(th); val py = r + ra * sin(th)
    val tx = -sin(th); val ty = cos(th); val nx = cos(th); val ny = sin(th)
    val l = r * 0.52f
    val tip = Offset(px + tx * l * 0.35f, py + ty * l * 0.35f)
    drawLine(color, tip, Offset(px - tx * l * 0.65f + nx * l * 0.8f, py - ty * l * 0.65f + ny * l * 0.8f), sw, StrokeCap.Round)
    drawLine(color, tip, Offset(px - tx * l * 0.65f - nx * l * 0.8f, py - ty * l * 0.65f - ny * l * 0.8f), sw, StrokeCap.Round)
}

private fun DrawScope.backIcon(color: Color) {
    val r = size.minDimension / 2f; val sw = r * 0.30f
    drawLine(color, Offset(r * 1.25f, r * 0.45f), Offset(r * 0.65f, r), sw, StrokeCap.Round)
    drawLine(color, Offset(r * 0.65f, r), Offset(r * 1.25f, r * 1.55f), sw, StrokeCap.Round)
}
