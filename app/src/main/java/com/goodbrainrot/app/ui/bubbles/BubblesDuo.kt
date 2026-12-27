package com.goodbrainrot.app.ui.bubbles

import android.content.pm.ActivityInfo
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.findActivity
import com.goodbrainrot.app.ui.ArcadeController
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.clickableNoRipple
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// ===========================================================================
// « Les bulles » à deux enfants, sur le même écran. Téléphone debout, posé à plat : une moitié chacun, face à face,
// celle du haut est retournée. En paysage : côte à côte. Chaque côté est un monde à part (BubblesWorld), avec sa couleur
// et son score ; le chrono est commun. À la fin, personne ne perd : les deux bulles se rejoignent et n'en font plus
// qu'une, qui porte le total. Rien n'entre dans les records (ils appartiennent à un seul enfant).
// ===========================================================================

/** Les couleurs des deux côtés : orange et bleu, qui se distinguent aussi pour un enfant daltonien. */
internal val SideColors = listOf(Color(0xFFFF9A3C), Color(0xFF4DB2FF))
/** Les mêmes, claires, pour les chiffres. */
private val SideInks = listOf(Color(0xFFFFC58A), Color(0xFFA6DBFF))

/** Un côté de l'écran : son monde et son score. */
internal class BubbleSide(val index: Int, val world: BubblesWorld) {
    var score by mutableIntStateOf(0)
    val jackpot = BubblesJackpot()
    val tally = BubbleTally({ score += it }, {})
    fun reset() { score = 0; jackpot.pendingPts = 0; jackpot.pendingPops = 0; jackpot.token = 0 }
}

/** Place du côté [i] sur un écran de [w] × [h] : gauche, haut, largeur, hauteur, et -1 s'il est retourné. */
internal fun halfOf(i: Int, w: Float, h: Float): FloatArray =
    if (w > h) { val m = (w / 2f).roundToInt().toFloat(); if (i == 0) floatArrayOf(0f, 0f, m, h, 1f) else floatArrayOf(m, 0f, w - m, h, 1f) }
    else { val m = (h / 2f).roundToInt().toFloat(); if (i == 0) floatArrayOf(0f, m, w, h - m, 1f) else floatArrayOf(0f, 0f, w, m, -1f) }

/** Tant que [on], l'écran ne tourne pas tout seul : un téléphone posé à plat ne sait plus où est le haut. */
@Composable
internal fun KeepOrientation(on: Boolean) {
    val activity = LocalContext.current.findActivity() ?: return
    if (on) DisposableEffect(activity) {
        val before = activity.requestedOrientation
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
        onDispose { activity.requestedOrientation = before }
    }
}

// ---------------------------------------------------------------------------
// Un ou deux joueurs
// ---------------------------------------------------------------------------

private fun DrawScope.child(c: Offset, r: Float, color: Color) {
    drawCircle(color, r * 0.44f, Offset(c.x, c.y - r * 0.42f))
    drawArc(color, 180f, 180f, true, Offset(c.x - r * 0.72f, c.y + r * 0.12f), Size(r * 1.44f, r * 1.50f))
}

/** Façon de jouer : un enfant au doigt, deux enfants, ou un enfant les mains en l'air devant la caméra. */
internal enum class BubbleMode { ONE, TWO, HANDS }

/** Pastille de verre : un enfant, deux, ou les mains en l'air. [tight] : petit téléphone, cases plus étroites. */
@Composable
internal fun PlayersSwitch(mode: BubbleMode, modes: List<BubbleMode>, tight: Boolean, modifier: Modifier = Modifier, onMode: (BubbleMode) -> Unit) {
    Row(modifier.glass(RoundedCornerShape(28.dp)).padding(5.dp)) {
        for (m in modes) {
            val on = mode == m
            val label = stringResource(when (m) { BubbleMode.ONE -> R.string.vroum_players_1; BubbleMode.TWO -> R.string.vroum_duel; BubbleMode.HANDS -> R.string.bubbles_hands })
            Canvas(
                Modifier.size(if (tight) 41.dp else 48.dp, 44.dp).clip(RoundedCornerShape(22.dp))
                    .background(if (on) Color(0xF2FFFFFF) else Color.Transparent)
                    .semantics { contentDescription = label; role = Role.Button; selected = on }
                    .clickableNoRipple { if (!on) onMode(m) }
            ) {
                val r = size.height * (if (tight) 0.28f else 0.31f)
                val ink = if (on) Color(0xFF2B4C8C) else Color.White.copy(alpha = 0.85f)
                when (m) {
                    BubbleMode.TWO -> {
                        child(center.copy(x = center.x - r * 0.72f), r, if (on) SideColors[0] else ink)
                        child(center.copy(x = center.x + r * 0.72f), r, if (on) Color(0xFF2C93E8) else ink)
                    }
                    BubbleMode.HANDS -> handIcon(center, r, ink)
                    BubbleMode.ONE -> child(center, r, ink)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// La partie
// ---------------------------------------------------------------------------

@Composable
internal fun BubblesDuoPlay(controller: ArcadeController, sides: List<BubbleSide>, onBack: () -> Unit) {
    val safe = WindowInsets.safeDrawing.asPaddingValues()
    val dir = LocalLayoutDirection.current
    val density = LocalDensity.current
    val left = safe.calculateLeftPadding(dir); val right = safe.calculateRightPadding(dir); val top = safe.calculateTopPadding()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
        val land = w > h
        for (s in sides) {
            // le bandeau est du côté du milieu ; il laisse la place du bouton retour
            val pad = when {
                land && s.index == 0 -> PaddingValues(start = left + 62.dp, end = 12.dp, top = top + 12.dp)
                land -> PaddingValues(start = 12.dp, end = right + 12.dp, top = top + 12.dp)
                s.index == 0 -> PaddingValues(start = 62.dp, end = 12.dp, top = 12.dp)
                else -> PaddingValues(start = 12.dp, end = 62.dp, top = 12.dp)
            }
            Half(s.index, w, h) { SidePlay(controller, s, pad) }
        }
        Canvas(Modifier.fillMaxSize()) { ribbon(land) }
        if (land) BubbleBackButton(onBack, Modifier.padding(start = left, top = top))
        else BubbleBackButton(onBack, Modifier.offset { IntOffset(0, (h / 2f - with(density) { 33.dp.toPx() }).roundToInt()) }.padding(start = left))
    }
}

/** Une moitié d'écran, exactement là où son monde est dessiné ; celle d'en face est retournée, doigts compris. */
@Composable
private fun Half(i: Int, w: Float, h: Float, content: @Composable () -> Unit) {
    val r = halfOf(i, w, h)
    with(LocalDensity.current) {
        Box(
            Modifier.offset { IntOffset(r[0].roundToInt(), r[1].roundToInt()) }.size(r[2].toDp(), r[3].toDp())
                .graphicsLayer { rotationZ = if (r[4] < 0f) 180f else 0f }
        ) { content() }
    }
}

/** Le ruban de lumière entre les deux côtés, de la couleur de l'un à celle de l'autre. */
private fun DrawScope.ribbon(land: Boolean) {
    val a = if (land) Offset(size.width / 2f, 0f) else Offset(0f, size.height / 2f)
    val b = if (land) Offset(size.width / 2f, size.height) else Offset(size.width, size.height / 2f)
    val across = if (land) Offset(1.dp.toPx(), 0f) else Offset(0f, -1.dp.toPx())
    drawLine(SideColors[0].copy(alpha = 0.45f), a - across * 2.4f, b - across * 2.4f, 5.dp.toPx())
    drawLine(SideColors[1].copy(alpha = 0.45f), a + across * 2.4f, b + across * 2.4f, 5.dp.toPx())
    drawLine(Color.White.copy(alpha = 0.92f), a, b, 3.dp.toPx())
}

@Composable
private fun SidePlay(controller: ArcadeController, side: BubbleSide, hud: PaddingValues) {
    var pane by remember { mutableStateOf<LayoutCoordinates?>(null) }
    WorldEcho(controller, side.world, side.jackpot, side.tally)
    Box(Modifier.fillMaxSize().onGloballyPositioned { pane = it }) {
        TapLayer(controller, side.world, side.jackpot, side.tally)
        if (controller.scored) {
            JackpotTally(side.jackpot)
            SideHud(controller, side, hud) { coords ->
                val p = pane
                if (p != null && p.isAttached && coords.isAttached) {
                    val c = p.localBoundingBoxOf(coords, clipBounds = false).center
                    side.jackpot.scoreAt = c
                    synchronized(side.world) { side.world.anchorX = c.x; side.world.anchorY = c.y }
                }
            }
        }
    }
}

/** Le temps qui reste et le score du côté, à sa couleur. */
@Composable
private fun SideHud(controller: ArcadeController, side: BubbleSide, pad: PaddingValues, onScoreAt: (LayoutCoordinates) -> Unit) {
    val secs = ((controller.timeLeftMs + 999) / 1000).toInt()
    val urgent = controller.timeLeftMs in 1..5000
    val chip = RoundedCornerShape(18.dp)
    val punch = remember { Animatable(1f) }
    LaunchedEffect(side.score) {
        if (side.score > 0) { punch.snapTo(1.22f); punch.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }
    }
    Row(Modifier.fillMaxWidth().padding(pad), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.glass(chip).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TimerRing((controller.timeLeftMs / (controller.durationSec * 1000f)).coerceIn(0f, 1f), if (urgent) Urgent else Color.White, Modifier.size(18.dp))
            Text("%d:%02d".format(secs / 60, secs % 60), color = if (urgent) Urgent else Color.White, fontFamily = BubbleFont,
                fontWeight = FontWeight.Black, fontSize = 20.sp, maxLines = 1, modifier = Modifier.padding(start = 7.dp))
        }
        ScoreChip(side.index, side.score, Modifier.onGloballyPositioned(onScoreAt).graphicsLayer { scaleX = punch.value; scaleY = punch.value })
    }
}

@Composable
private fun ScoreChip(i: Int, score: Int, modifier: Modifier = Modifier) {
    val chip = RoundedCornerShape(20.dp)
    Row(
        modifier.clip(chip).background(Color(0x80081430)).border(2.dp, SideColors[i], chip).padding(horizontal = 13.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BubbleIcon(Modifier.size(20.dp))
        Text("$score", color = SideInks[i], fontFamily = BubbleFont, fontWeight = FontWeight.Black, fontSize = 24.sp, lineHeight = 26.sp, maxLines = 1,
            modifier = Modifier.padding(start = 7.dp).widthIn(min = 18.dp))
    }
}

// ---------------------------------------------------------------------------
// La fin : deux bulles n'en font plus qu'une
// ---------------------------------------------------------------------------

private const val T_COUNT = 0.55f       // chaque bulle compte ses points
private const val T_MEET = 1.55f        // elles se mettent en route
private const val T_ONE = 2.25f         // elles se touchent

private class DuoLayout(val w: Float, val h: Float, val dp: Float) {
    val land = w > h
    val r = if (land) min(h * 0.25f, w * 0.15f) else min(w * 0.27f, h * 0.145f)
    val cx = w / 2f; val cy = if (land) h * 0.50f else h / 2f
    fun sideX(i: Int) = if (!land) w / 2f else if (i == 0) w * 0.20f else w * 0.80f
    fun sideY(i: Int) = if (land) cy else if (i == 0) h * 0.79f else h * 0.21f
    val sideR = r * 0.66f
}

private fun smooth(x: Float): Float { val u = x.coerceIn(0f, 1f); return u * u * (3f - 2f * u) }
private fun backOut(x: Float): Float { val u = x.coerceIn(0f, 1f) - 1f; return 1f + 2.70158f * u * u * u + 1.70158f * u * u }

/** Position d'une bulle de côté : elle attend chez elle, puis file vers le milieu. */
private fun meet(t: Float): Float { val u = ((t - T_MEET) / (T_ONE - T_MEET)).coerceIn(0f, 1f); return u * u * (1.6f - 0.6f * u) }

private const val TURN_EVERY = 3f
private const val TURN_LASTS = 0.7f

/** Angle du total : il regarde un côté, puis fait un demi-tour vers l'autre, toujours dans le même sens. */
internal fun turn(t: Float): Float {
    if (t <= 0f) return 0f
    val n = (t / TURN_EVERY).toInt()
    return (n % 2) * 180f + 180f * smooth((t - n * TURN_EVERY - (TURN_EVERY - TURN_LASTS)) / TURN_LASTS)
}

/** 9 à l'envers se lit 6 : ces nombres-là sont soulignés, comme sur les dés. */
internal fun readsUpsideDown(n: Int): Boolean = n.toString().let { s -> s.all { it in "01689" } && s.any { it in "69" } }

@Composable
internal fun BubblesDuoEnd(token: Int, world: BubblesWorld, sides: List<BubbleSide>, onReplay: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val dp1 = LocalDensity.current.density
    val scores = remember(token) { sides.map { it.score } }
    val total = scores.sum()
    val time = remember(token) { mutableFloatStateOf(0f) }
    val counted = remember(token) { mutableFloatStateOf(0f) }
    DisposableEffect(world) { onDispose { synchronized(world) { world.stageClear() } } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val lay = DuoLayout(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat(), dp1)
        val now by rememberUpdatedState(lay)
        LaunchedEffect(token) {
            var last = withFrameNanos { it }
            var one = false; var tick = 0; var confetti = 3; var confettiAt = T_ONE
            while (true) {
                val n = withFrameNanos { it }
                val t = time.floatValue + ((n - last) / 1e9f).coerceIn(0f, 0.05f); last = n
                val l = now
                synchronized(world) {
                    for (i in 0..1) {
                        val e = meet(t)
                        if (t < T_ONE) world.stagePlace(i + 1, l.sideX(i) + (l.cx - l.sideX(i)) * e, l.sideY(i) + (l.cy - l.sideY(i)) * e, l.sideR * backOut(t / 0.5f).coerceAtLeast(0f),
                            if (i == 0) 0.92f else 0.38f, 0f)
                        else world.stagePlace(i + 1, 0f, 0f, 0f, 0f, 0f)
                    }
                    if (t >= T_ONE) world.stagePlace(0, l.cx + sin(t * 0.9f) * 3f * l.dp, l.cy + sin(t * 1.3f) * 4f * l.dp, l.r * (0.70f + 0.30f * backOut((t - T_ONE) / 0.5f)), 0.10f, 2f)
                }
                val c = smooth((t - T_COUNT) / 0.8f)
                counted.floatValue = c
                if (total > 0 && c > 0f && c < 1f && (c * 5f).toInt() > tick) {
                    tick = (c * 5f).toInt(); SoundEngine.playBubbleHit(tick)
                    synchronized(world) { world.stagePoke(1, 0.35f); world.stagePoke(2, 0.35f) }
                }
                if (!one && t >= T_ONE) {
                    one = true
                    synchronized(world) { world.stagePoke(0, 1.6f); world.stageSparkle(0, 26); if (total > 0) { world.stageRays(true); world.celebrate() } }
                    if (total > 0) SoundEngine.playFanfare() else SoundEngine.playZenPop()
                    Haptics.success(context)
                }
                if (total > 0 && confetti > 0 && t >= confettiAt) { confetti--; confettiAt = t + 0.9f; synchronized(world) { world.stageConfetti(44) } }
                time.floatValue = t
            }
        }
        // toucher les bulles : elles tremblotent, comme à la fin d'une partie seul
        Box(Modifier.fillMaxSize().pointerInput(world) {
            awaitPointerEventScope {
                while (true) for (c in awaitPointerEvent().changes) if (c.changedToDown()) {
                    if (synchronized(world) { world.stageTap(c.position.x, c.position.y) } >= 0) { Haptics.tap(context); SoundEngine.playBubbleHit(3) }
                }
            }
        })
        // les scores de chacun, dans leur bulle ; on les lit de sa place
        for (i in 0..1) StageNumber(lay.sideR, scores[i], SideInks[i], SideColors[i], if (!lay.land && i == 1) 180f else 0f, { counted.floatValue }) {
            val t = time.floatValue; val e = meet(t)
            translationX = lay.sideX(i) + (lay.cx - lay.sideX(i)) * e - size.width / 2f
            translationY = lay.sideY(i) + (lay.cy - lay.sideY(i)) * e - size.height / 2f
            alpha = smooth((t - 0.25f) / 0.25f) * (1f - smooth((t - T_ONE + 0.12f) / 0.12f))
        }
        // le total ; face à face, il se tourne doucement vers l'un, puis vers l'autre
        StageNumber(lay.r, total, Gold, null, 0f, { 1f }, underline = !lay.land && readsUpsideDown(total)) {
            val t = time.floatValue
            val s = backOut((t - T_ONE) / 0.5f).coerceAtLeast(0f)
            scaleX = s; scaleY = s
            translationX = lay.cx + sin(t * 0.9f) * 3f * lay.dp - size.width / 2f
            translationY = lay.cy + sin(t * 1.3f) * 4f * lay.dp - size.height / 2f
            rotationZ = if (lay.land) 0f else turn(t - T_ONE)
            alpha = if (t < T_ONE) 0f else 1f
        }
        val safe = WindowInsets.safeDrawing.asPaddingValues()
        val dir = LocalLayoutDirection.current
        val title = stringResource(if (total > 0) R.string.bubbles_duo_together else R.string.end_try_again)
        val after = { d: Float -> backOut((time.floatValue - T_ONE - d) / 0.35f).coerceAtLeast(0f) }
        if (lay.land) {
            Box(Modifier.fillMaxSize().padding(safe)) {
                EndTitle(title, Modifier.align(Alignment.TopCenter).padding(top = 6.dp).fillMaxWidth(0.66f), 38.dp) { after(0.15f) }
                Replay(Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp).width(250.dp).height(54.dp), { after(0.5f) }, onReplay)
            }
            for (i in 0..1) Box(Modifier.graphicsLayer {
                val s = after(0.3f); scaleX = s; scaleY = s
                translationX = lay.sideX(i) - size.width / 2f; translationY = lay.cy - size.height / 2f
            }) { ScoreChip(i, scores[i]) }
        } else {
            val hole = with(LocalDensity.current) { lay.r.toDp() }
            val tight = with(LocalDensity.current) { (lay.h / 2f).toDp() } < 360.dp      // petit téléphone
            for (i in 0..1) Half(i, lay.w, lay.h) {
                // de son milieu d'écran vers soi : le titre, son score, le bouton
                Column(
                    Modifier.fillMaxSize().padding(top = hole + if (tight) 9.dp else 16.dp, start = 16.dp, end = 16.dp, bottom = (if (tight) 8.dp else 14.dp) + if (i == 0) safe.calculateBottomPadding() else safe.calculateTopPadding()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    EndTitle(title, Modifier.fillMaxWidth(), if (tight) 34.dp else 42.dp) { after(0.15f) }
                    Spacer(Modifier.height(if (tight) 3.dp else 8.dp))
                    Box(Modifier.graphicsLayer { val s = after(0.3f); scaleX = s; scaleY = s }) { ScoreChip(i, scores[i]) }
                    Spacer(Modifier.weight(1f))
                    Replay(Modifier.widthIn(max = 280.dp).fillMaxWidth(0.72f).height(if (tight) 50.dp else 58.dp), { after(0.5f) }, onReplay)
                }
            }
        }
        BubbleBackButton(onBack, Modifier.padding(start = safe.calculateLeftPadding(dir), top = safe.calculateTopPadding()))
    }
}

/** Un nombre dans une bulle de la scène ; [place] le tient collé à sa bulle, image par image. */
@Composable
private fun StageNumber(
    r: Float, value: Int, ink: Color, ring: Color?, rotation: Float, counted: () -> Float, underline: Boolean = false,
    place: androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit
) {
    val density = LocalDensity.current
    val digits = value.toString().length
    val px = r * (if (digits <= 2) 0.90f else if (digits == 3) 0.72f else 0.56f)
    val d = with(density) { (r * 2f).toDp() }
    Box(Modifier.size(d).graphicsLayer { rotationZ = rotation; place() }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = size.minDimension / 2f
            drawCircle(Brush.radialGradient(0f to Color(0x8A06183C), 0.62f to Color(0x4D06183C), 1f to Color.Transparent, radius = c * 0.86f), c * 0.86f)
            if (ring != null) drawCircle(ring.copy(alpha = 0.90f), c * 0.91f, style = Stroke(c * 0.10f))
            if (underline) {
                val y = center.y + px * 0.52f; val half = px * 0.27f * digits
                drawLine(ink, Offset(center.x - half, y), Offset(center.x + half, y), px * 0.09f, StrokeCap.Round)
            }
        }
        Text(
            "${(value * counted() + 0.001f).toInt()}", color = ink, fontFamily = BubbleFont, fontWeight = FontWeight.Black,
            fontSize = with(density) { px.toSp() }, lineHeight = with(density) { (px * 1.02f).toSp() }, maxLines = 1,
            style = TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color(0xB3041230), Offset(0f, px * 0.05f), px * 0.10f))
        )
    }
}

@Composable
private fun EndTitle(text: String, modifier: Modifier, height: Dp, pop: () -> Float) {
    QuizText(text, maxSp = height.value * 0.86f, minSp = 14f, color = Color.White,
        modifier = modifier.graphicsLayer { val s = pop(); scaleX = s; scaleY = s }
            .drawBehind {
                // un halo sombre, fondu de partout : le titre se lit sur tous les ciels
                val r = max(size.width * 0.42f, 1f)
                scale(1f, size.height * 0.95f / r, center) { drawCircle(Brush.radialGradient(listOf(Color(0x8006183C), Color(0x5206183C), Color.Transparent), center, r), r) }
            })
}

/** Rejouer : la même goutte d'eau qu'à la fin d'une partie seul. */
@Composable
private fun Replay(modifier: Modifier, pop: () -> Float, onClick: () -> Unit) {
    val label = stringResource(R.string.replay)
    val pill = RoundedCornerShape(50)
    val press = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    Row(
        modifier
            .graphicsLayer { val s = pop() * press.value; scaleX = s; scaleY = s }
            .shadow(8.dp, pill, clip = false).clip(pill)
            .background(Brush.verticalGradient(listOf(Color(0xFFA6FBEA), Color(0xFF4CC4F7), Color(0xFF2B96E4))))
            .border(2.5.dp, Color.White.copy(alpha = 0.85f), pill)
            .semantics { contentDescription = label; role = Role.Button }
            .clickableNoRipple {
                if (pop() < 0.5f) return@clickableNoRipple
                scope.launch { press.snapTo(0.88f); press.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }
                onClick()
            }.padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        Canvas(Modifier.size(24.dp)) { replayIcon(Color(0xFF07294A)) }
        QuizText(label, maxSp = 22f, minSp = 11f, color = Color(0xFF07294A), modifier = Modifier.padding(start = 10.dp))
    }
}
