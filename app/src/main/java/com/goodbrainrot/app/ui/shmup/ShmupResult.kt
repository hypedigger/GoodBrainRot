package com.goodbrainrot.app.ui.shmup

import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.Haptics
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.ui.clickableNoRipple
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

// Crimson Sky : bilan de fin de stage.

/** Petite icône de trésor (pièce/gemme/lingot) qui tourne, pour le récap. */
@Composable
private fun SpinningTreasure(value: Int) {
    val inf = androidx.compose.animation.core.rememberInfiniteTransition(label = "tr")
    val t by inf.animateFloat(
        0f, 6.2832f,
        androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(1400, easing = androidx.compose.animation.core.LinearEasing),
            androidx.compose.animation.core.RepeatMode.Restart
        ), label = "t"
    )
    Canvas(modifier = Modifier.size(22.dp)) {
        drawCoin(size.width / 2f, size.height / 2f, size.minDimension / 7.5f, t, value)
    }
}

/**
 * Vaisseau du joueur en vol de parade dans sa zone : il louvoie, penche dans les virages, sème une traîne
 * d'étincelles, et fait un tonneau une fois par cycle — ou tout de suite quand [kick] saute à 1 (il retombe
 * ensuite à 0 : c'est l'avancement du tonneau commandé).
 */
internal fun DrawScope.drawParadeShip(img: ImageBitmap, t: Float, kick: Float, shipPx: Float) {
    val w = size.width
    val h = size.height
    val cx = w * (0.5f + 0.34f * sin(t * 0.9f))
    val cy = h * (0.5f + 0.16f * sin(t * 1.8f + 0.6f))
    with(ShmupFx) {
        // traîne : des étincelles restent un instant le long du chemin déjà parcouru, et retombent un peu
        for (k in 9 downTo 1) {
            val tt = t - k * 0.07f
            val life = 1f - k / 10f
            val tw = 0.6f + 0.4f * sin(t * 19f + k * 2.3f)
            drawGlow(w * (0.5f + 0.34f * sin(tt * 0.9f)) + sin(k * 5.1f) * shipPx * 0.16f,
                h * (0.5f + 0.16f * sin(tt * 1.8f + 0.6f)) + shipPx * (0.30f + 0.045f * k), shipPx * (0.07f + 0.10f * life) * tw, 0.75f * life)
        }
        drawGlow(cx, cy, shipPx * 0.95f, 0.30f + 0.06f * sin(t * 3f))
    }
    val q = (t / 5.5f) % 1f
    val auto = if (q > 0.84f) (q - 0.84f) / 0.16f else 0f
    val roll = if (kick > 0.001f) 1f - kick else auto
    val sx = cos(roll * 2f * PI.toFloat())
    val c = Offset(cx, cy)
    rotate(cos(t * 0.9f) * 13f, pivot = c) {
        // (vu de dessus, le tonneau écrase le vaisseau sur son axe ; jamais tout à fait plat : il resterait un trait)
        scale(if (abs(sx) < 0.10f) (if (sx < 0f) -0.10f else 0.10f) else sx, 1f, pivot = c) {
            drawImage(img, IntOffset.Zero, IntSize(img.width, img.height),
                IntOffset((cx - shipPx / 2f).toInt(), (cy - shipPx / 2f).toInt()), IntSize(shipPx.toInt(), shipPx.toInt()),
                filterQuality = FilterQuality.Low)
        }
    }
}

/**
 * Médaille de fin de stage, frappée à la fin du récap : rosace dorée à festons, émail cramoisi, étoile, deux
 * rubans. [perfect] (aucun dégât) : des ailes, trois petites étoiles et un reflet qui la balaie. Elle arrive de
 * devant l'écran ([slam] 0 → 1) et claque ([impact] saute à 1 puis retombe : éclair et éclats).
 */
@Composable
private fun StageMedal(perfect: Boolean, sizeDp: Float, slam: () -> Float, impact: () -> Float,
                       clock: androidx.compose.runtime.FloatState, modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(sizeDp.dp)) {
        Canvas(modifier = Modifier.matchParentSize()) {
            with(ShmupFx) {
                drawStampBurst(size.width / 2f, size.height * 0.40f, size.minDimension * 0.36f,
                    if (perfect) Color(0xFFFFE94A) else Color(0xFFFF9DB4), impact())
            }
        }
        Box(modifier = Modifier.matchParentSize().graphicsLayer {
            val on = slam().coerceIn(0f, 1f)
            val s = 3.6f - 2.6f * on + 0.10f * impact()
            scaleX = s; scaleY = s
            alpha = (on * 3f).coerceIn(0f, 1f)
            rotationZ = -34f + 24f * on
        }.drawWithCache {
            val s = size.minDimension
            val c = Offset(size.width / 2f, s * 0.40f)
            val r = s * 0.265f
            val round = androidx.compose.ui.graphics.StrokeJoin.Round
            val rosette = Path().apply {
                for (k in 0 until 32) {
                    val a = k * PI.toFloat() / 16f
                    val rr = if (k % 2 == 0) r * 1.14f else r * 0.99f
                    if (k == 0) moveTo(c.x + cos(a) * rr, c.y + sin(a) * rr) else lineTo(c.x + cos(a) * rr, c.y + sin(a) * rr)
                }
                close()
            }
            val star = starPath(c, r * 0.58f)
            fun tail(dir: Float) = Path().apply {
                moveTo(c.x + dir * r * 0.10f, c.y + r * 0.60f); lineTo(c.x + dir * r * 0.78f, c.y + r * 0.60f)
                lineTo(c.x + dir * r * 1.02f, c.y + r * 2.02f); lineTo(c.x + dir * r * 0.58f, c.y + r * 1.72f)
                lineTo(c.x + dir * r * 0.20f, c.y + r * 2.02f); close()
            }
            val tails = listOf(tail(-1f), tail(1f))
            // aile : trois plumes qui s'ouvrent vers l'extérieur et le haut
            fun feather(dir: Float, k: Int) = Path().apply {
                val a0 = (-0.34f - 0.33f * k)
                val len = r * (1.28f - 0.17f * k)
                val bx = c.x + dir * r * 0.86f
                val by = c.y + r * (0.22f - 0.20f * k)
                val tx = c.x + dir * (r * 0.86f + cos(a0) * len)
                val ty = by + sin(a0) * len
                moveTo(bx, by - r * 0.16f); quadraticBezierTo((bx + tx) / 2f, by - r * 0.52f + sin(a0) * len * 0.5f, tx, ty)
                quadraticBezierTo((bx + tx) / 2f, by + r * 0.20f + sin(a0) * len * 0.5f, bx, by + r * 0.22f); close()
            }
            val feathers = if (perfect) listOf(feather(-1f, 2), feather(1f, 2), feather(-1f, 1), feather(1f, 1), feather(-1f, 0), feather(1f, 0)) else emptyList()
            val minis = if (perfect) listOf(starPath(Offset(c.x, c.y - r * 1.50f), r * 0.24f),
                starPath(Offset(c.x - r * 0.64f, c.y - r * 1.34f), r * 0.18f), starPath(Offset(c.x + r * 0.64f, c.y - r * 1.34f), r * 0.18f)) else emptyList()
            val gold = Brush.verticalGradient(listOf(Color(0xFFFFF8C8), Color(0xFFFFD43A), Color(0xFFE0870E)), c.y - r * 1.2f, c.y + r * 1.2f)
            val wing = Brush.verticalGradient(listOf(Color.White, Color(0xFFFFE9A0), Color(0xFFF0A020)), c.y - r * 1.4f, c.y + r * 0.6f)
            val ribbon = Brush.verticalGradient(listOf(Color(0xFFFF5A7A), Color(0xFFE2102E), Color(0xFF8E1230)), c.y + r * 0.6f, c.y + r * 2f)
            val enamel = Brush.radialGradient(listOf(Color(0xFFFF7A8C), Color(0xFFE2102E), Color(0xFF8E1230)), Offset(c.x - r * 0.2f, c.y - r * 0.3f), r * 0.95f)
            val ink = Stroke(s * 0.035f, join = round)
            onDrawBehind {
                val t = clock.floatValue
                for (p in tails) { drawPath(p, HUD_INK, style = ink); drawPath(p, ribbon) }
                for (p in feathers) { drawPath(p, HUD_INK, style = ink); drawPath(p, wing) }
                drawPath(rosette, HUD_INK, style = ink)
                drawPath(rosette, gold)
                drawCircle(Color(0xFFB06A08), r * 0.84f, c)
                drawCircle(enamel, r * 0.78f, c)
                drawPath(star, Color(0xFF8A3A00), style = Stroke(s * 0.03f, join = round))
                drawPath(star, gold)
                drawArc(Color.White.copy(alpha = 0.75f), 200f, 62f, false, Offset(c.x - r * 0.68f, c.y - r * 0.68f),
                    Size(r * 1.36f, r * 1.36f), style = Stroke(r * 0.07f, cap = StrokeCap.Round))
                for (p in minis) { drawPath(p, HUD_INK, style = Stroke(s * 0.028f, join = round)); drawPath(p, gold) }
                if (perfect) {
                    // un reflet traverse la médaille, une fois par cycle
                    val q = (t / 2.2f) % 1f
                    if (q < 0.34f) {
                        val k = q / 0.34f
                        val x = c.x - r * 1.5f + k * r * 3f
                        clipPath(rosette) {
                            drawLine(Color.White.copy(alpha = 0.60f * sin(k * PI.toFloat())), Offset(x + r * 0.5f, c.y - r * 1.3f),
                                Offset(x - r * 0.5f, c.y + r * 1.3f), strokeWidth = r * 0.34f)
                        }
                    }
                }
            }
        }) {}
    }
}

/** Une ligne de trésor du récap : icône, nom, quantité qui monte, valeur. Elle glisse en place ([enter] 0 → 1),
 *  est surlignée pendant son comptage ([active]) et sa valeur « claque » à la fin ([pop] 1 → 0). */
@Composable
private fun TallyRow(value: Int, name: String, count: Int, rowH: Float, active: Boolean,
                     enter: () -> Float, pop: () -> Float, clock: androidx.compose.runtime.FloatState) {
    val fs = (rowH * 0.56f).coerceIn(12.5f, 17f)
    val slide = with(androidx.compose.ui.platform.LocalDensity.current) { 44.dp.toPx() }
    val shadow = androidx.compose.ui.graphics.Shadow(Color(0xCC000000), Offset(0f, 2f), 3f)
    Row(
        modifier = Modifier.fillMaxWidth().height(rowH.dp).graphicsLayer {
            val e = enter().coerceIn(0f, 1f)
            alpha = e
            translationX = (1f - e) * (1f - e) * slide
        }.drawWithCache {
            val w = size.width
            val h = size.height
            val sk = h * 0.24f
            val band = Path().apply { moveTo(sk, 1f); lineTo(w, 1f); lineTo(w - sk, h - 1f); lineTo(0f, h - 1f); close() }
            val fill = Brush.horizontalGradient(listOf(coinColor(value).copy(alpha = 0.25f), coinColor(value)))
            onDrawBehind {
                val k = pop()
                if (active || k > 0.01f) drawPath(band, fill, alpha = if (active) 0.30f + 0.10f * sin(clock.floatValue * 14f) else 0.55f * k)
                else drawRect(Color(0x14FFFFFF), Offset(h * 0.3f, h - 1f), Size(w - h * 0.6f, 1f))
            }
        }.padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Canvas(modifier = Modifier.size((rowH * 0.84f).dp)) {
            drawCoin(size.width / 2f, size.height / 2f, size.minDimension / 7.2f, clock.floatValue * 0.9f + value, value)
        }
        Spacer(Modifier.width(8.dp))
        androidx.compose.foundation.text.BasicText(
            text = name, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Clip,
            modifier = Modifier.weight(1f),
            style = androidx.compose.ui.text.TextStyle(color = coinColor(value), fontFamily = PixelHud, fontSize = dpText(fs),
                letterSpacing = dpText(0.6f), shadow = shadow))
        androidx.compose.foundation.text.BasicText(
            text = "×$count", maxLines = 1, softWrap = false,
            style = androidx.compose.ui.text.TextStyle(color = Color.White, fontFamily = Arcade, fontSize = dpText(fs), shadow = shadow))
        Box(modifier = Modifier.width((fs * 4.6f).dp).graphicsLayer {
            val s = 1f + 0.30f * pop()
            scaleX = s; scaleY = s
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0.5f)
        }, contentAlignment = Alignment.CenterEnd) {
            androidx.compose.foundation.text.BasicText(
                text = "$${value * count}", maxLines = 1, softWrap = false,
                style = androidx.compose.ui.text.TextStyle(
                    brush = Brush.verticalGradient(listOf(Color.White, coinColor(value))), fontFamily = Arcade, fontSize = dpText(fs), shadow = shadow))
        }
    }
}

/** Ligne de synthèse du récap (trésors, temps, bonus) : elle apparaît d'un coup, avec un éclat ([show] 0 → 1). */
@Composable
private fun SummaryRow(label: String, value: String, color: Color, rowH: Float, show: () -> Float, shine: Boolean,
                       clock: androidx.compose.runtime.FloatState) {
    val fs = (rowH * 0.60f).coerceIn(12.5f, 17f)
    val shadow = androidx.compose.ui.graphics.Shadow(Color(0xCC000000), Offset(0f, 2f), 3f)
    Row(
        modifier = Modifier.fillMaxWidth().height(rowH.dp).graphicsLayer {
            val e = show()
            alpha = e.coerceIn(0f, 1f)
            val s = 1f + 0.16f * (1f - e).coerceIn(0f, 1f)
            scaleX = s; scaleY = s
        }.drawWithCache {
            // bonus « aucun dégât » : une bande dorée, balayée par un reflet
            val w = size.width
            val h = size.height
            val sk = h * 0.24f
            val band = Path().apply { moveTo(sk, 1f); lineTo(w, 1f); lineTo(w - sk, h - 1f); lineTo(0f, h - 1f); close() }
            val fill = Brush.horizontalGradient(listOf(Color(0x59FFC233), Color(0x1FFFC233)))
            val edge = Stroke(1.5f.dp.toPx(), join = androidx.compose.ui.graphics.StrokeJoin.Round)
            onDrawBehind {
                if (!shine) return@onDrawBehind
                drawPath(band, fill)
                drawPath(band, Color(0xD9FFE08A), style = edge)
                val q = (clock.floatValue / 1.9f) % 1f
                if (q < 0.40f) clipPath(band) {
                    val x = -w * 0.1f + q / 0.40f * w * 1.2f
                    drawLine(Color.White.copy(alpha = 0.50f * sin(q / 0.40f * PI.toFloat())), Offset(x + sk, 0f), Offset(x - sk, h), strokeWidth = h * 0.55f)
                }
            }
        }.padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        androidx.compose.foundation.text.BasicText(
            text = label, maxLines = 1, softWrap = false, modifier = Modifier.weight(1f).padding(start = 4.dp),
            style = androidx.compose.ui.text.TextStyle(color = color, fontFamily = PixelHud, fontSize = dpText(fs),
                letterSpacing = dpText(1.2f), shadow = shadow))
        androidx.compose.foundation.text.BasicText(
            text = value, maxLines = 1, softWrap = false,
            style = androidx.compose.ui.text.TextStyle(
                brush = Brush.verticalGradient(listOf(Color.White, color)), fontFamily = Arcade, fontSize = dpText(fs * 1.08f), shadow = shadow))
    }
}

/**
 * Récap de fin de stage, monté comme une séquence « RESULT » de borne d'arcade : le titre s'écrase sur le décor
 * de fête (feux d'artifice sans fin), le panneau se déplie, chaque trésor se compte à son tour, puis le total,
 * le temps, le bonus « aucun dégât » ; le score défile jusqu'à sa valeur, la médaille est frappée (dorée et
 * ailée, sous une pluie de confettis, si le stage est PERFECT), et le bouton arrive. Le vaisseau du joueur
 * parade pendant tout ce temps. Un toucher pendant le comptage va droit à la médaille.
 */
@Composable
internal fun StageResult(
    level: Int, coinsByValue: Map<Int, Int>, timeSec: Float, hitless: Boolean,
    score: Int, scored: Boolean, shipImg: ImageBitmap, onContinue: () -> Unit
) {
    val names = listOf(1 to stringResource(R.string.shmup_tr_silver), 5 to stringResource(R.string.shmup_tr_gold), 10 to stringResource(R.string.shmup_tr_ruby),
        20 to stringResource(R.string.shmup_tr_sapphire), 50 to stringResource(R.string.shmup_tr_ingot), 100 to stringResource(R.string.shmup_tr_diamond))
    // (figé à l'entrée : le récap ne change pas sous les yeux du joueur)
    val rows = remember { names.mapNotNull { (v, _) -> val c = coinsByValue[v] ?: 0; if (c > 0) v to c else null } }
    val mm = (timeSec / 60f).toInt(); val ss = (timeSec % 60f).toInt()
    val bonus = if (hitless && scored) 5000 else 0
    val total = rows.sumOf { it.first * it.second }
    val art = shArtNow(shWinArt(level))
    val clock = rememberFxClock()
    val scene = rememberEntrance(0, 700)
    val chipIn = rememberEntrance(120)
    val panelIn = rememberEntrance(520, 420)
    val slam = remember { androidx.compose.animation.core.Animatable(0f) }
    val impact = remember { androidx.compose.animation.core.Animatable(0f) }
    // comptage : quantités affichées, entrée et « claque » de chaque ligne
    val shown = remember { androidx.compose.runtime.mutableStateListOf<Int>().apply { repeat(rows.size) { add(0) } } }
    val rowIn = remember { List(rows.size) { androidx.compose.animation.core.Animatable(0f) } }
    val rowPop = remember { List(rows.size) { androidx.compose.animation.core.Animatable(0f) } }
    var active by remember { mutableIntStateOf(-1) }
    val sumIn = remember { List(3) { androidx.compose.animation.core.Animatable(0f) } }   // trésors, temps, bonus
    val heroIn = remember { androidx.compose.animation.core.Animatable(0f) }
    val heroPop = remember { androidx.compose.animation.core.Animatable(0f) }
    val count = remember { androidx.compose.animation.core.Animatable(score.toFloat()) }
    val medal = remember { androidx.compose.animation.core.Animatable(0f) }
    val medalHit = remember { androidx.compose.animation.core.Animatable(0f) }
    val party = remember { androidx.compose.animation.core.Animatable(0f) }     // confettis du PERFECT
    val buttonIn = remember { androidx.compose.animation.core.Animatable(0f) }
    var skip by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    val tw = androidx.compose.animation.core.tween<Float>(240, easing = androidx.compose.animation.core.FastOutSlowInEasing)
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(300)
        slam.animateTo(1f, androidx.compose.animation.core.tween(210, easing = androidx.compose.animation.core.FastOutLinearInEasing))
        Haptics.heavy()
        impact.snapTo(1f)
        impact.animateTo(0f, androidx.compose.animation.core.tween(650, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        // la médaille est frappée, puis le bouton arrive : la fin commune du comptage et du raccourci
        suspend fun finale() {
            medal.animateTo(1f, androidx.compose.animation.core.tween(230, easing = androidx.compose.animation.core.FastOutLinearInEasing))
            Haptics.heavy()
            if (hitless) SoundEngine.playLevelUp() else SoundEngine.playPowerUp()
            launch { medalHit.snapTo(1f); medalHit.animateTo(0f, androidx.compose.animation.core.tween(750, easing = androidx.compose.animation.core.LinearOutSlowInEasing)) }
            if (hitless) launch { party.animateTo(1f, androidx.compose.animation.core.tween(500)) }
            shDelay(260)
            done = true
            buttonIn.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.52f, stiffness = 420f))
        }
        val seq = launch {
            shDelay(950)                                   // le titre et le panneau d'abord
            for (i in rows.indices) {
                active = i
                launch { rowIn[i].animateTo(1f, tw) }
                val target = rows[i].second
                val steps = target.coerceIn(1, 12)
                for (s in 1..steps) {
                    shown[i] = target * s / steps
                    SoundEngine.playTick()                 // un « tic » à chaque incrément du compteur
                    shDelay(46)
                }
                SoundEngine.playCoin(coinTier(rows[i].first))
                launch { rowPop[i].snapTo(1f); rowPop[i].animateTo(0f, androidx.compose.animation.core.tween(380)) }
                shDelay(150)
            }
            active = -1
            if (scored) { SoundEngine.playCoin(1); sumIn[0].animateTo(1f, tw) }
            SoundEngine.playTick(); sumIn[1].animateTo(1f, tw)
            if (bonus > 0) { shDelay(120); SoundEngine.playCoin(3); Haptics.heavy(); sumIn[2].animateTo(1f, tw); shDelay(260) }
            heroIn.animateTo(1f, tw)
            if (bonus > 0) {
                val ticks = launch { while (true) { SoundEngine.playTick(); kotlinx.coroutines.delay(70) } }
                count.animateTo((score + bonus).toFloat(), androidx.compose.animation.core.tween(800, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                ticks.cancel()
            }
            launch { heroPop.snapTo(1f); heroPop.animateTo(0f, androidx.compose.animation.core.tween(420)) }
            shDelay(300)
            finale()
        }
        // un toucher pendant le comptage : tout est révélé d'un coup, et la médaille tombe
        androidx.compose.runtime.snapshotFlow { skip }.first { it }
        if (!done && seq.isActive) {
            seq.cancel()
            active = -1
            for (i in rows.indices) { shown[i] = rows[i].second; rowIn[i].snapTo(1f); rowPop[i].snapTo(0f) }
            for (a in sumIn) a.snapTo(1f)
            heroIn.snapTo(1f); heroPop.snapTo(0f)
            count.snapTo((score + bonus).toFloat())
            SoundEngine.playCoin(2)
            finale()
        }
    }
    val heroLabel = if (scored) "SCORE" else stringResource(R.string.shmup_treasures)
    androidx.compose.foundation.layout.BoxWithConstraints(
        // (le fond capte les touchers : rien ne traverse vers le jeu resté dessous)
        modifier = Modifier.fillMaxSize().background(HUD_INK).clickableNoRipple { if (!done) skip = true }
    ) {
        val wide = maxWidth > maxHeight
        val screenH = maxHeight
        val screenW = maxWidth
        val shake = with(androidx.compose.ui.platform.LocalDensity.current) { 5.dp.toPx() }
        Box(modifier = Modifier.fillMaxSize().graphicsLayer {
            // tremblement aux deux impacts (titre, médaille), amorti jusqu'à zéro ; léger grossissement : aucun bord découvert
            val k = max(impact.value, medalHit.value * 0.8f)
            translationX = sin(k * 43f) * k * shake
            translationY = sin(k * 31f + 1f) * k * shake * 0.7f
            scaleX = 1.035f; scaleY = 1.035f
        }.drawWithCache {
            val w = size.width
            val h = size.height
            // voiles de lisibilité : le haut (titre) et le bas (bouton) ; en paysage, les deux côtés
            val sides = Brush.horizontalGradient(0f to HUD_INK.copy(alpha = 0.55f), 0.45f to HUD_INK.copy(alpha = 0.25f), 1f to HUD_INK.copy(alpha = 0.60f))
            val top = Brush.verticalGradient(0f to HUD_INK.copy(alpha = 0.78f), 1f to Color.Transparent, startY = 0f, endY = h * 0.30f)
            val bottom = Brush.verticalGradient(0f to Color.Transparent, 1f to HUD_INK.copy(alpha = 0.80f), startY = h * 0.80f, endY = h)
            onDrawBehind {
                val t = clock.floatValue
                val f = drawArtCover(art, 1.04f + 0.10f * (1f - scene.value) + 0.02f * sin(t * 0.23f), 0.5f, 0.5f, 0.5f, 0.5f)
                if (wide) drawRect(sides)
                else {
                    drawRect(top, Offset.Zero, Size(w, h * 0.30f))
                    drawRect(bottom, Offset(0f, h * 0.80f), Size(w, h * 0.20f))
                }
                with(ShmupFx) {
                    // feux d'artifice en gros pixels, à l'échelle de ceux de l'illustration ; plus nourris pour un PERFECT
                    drawFireworks(t, if (hitless) 7 else 4, h * 0.04f, h * (if (wide) 0.60f else 0.40f), scene.value, pixel = f.w / art.width * 4f)
                    drawConfetti(t, party.value)
                    drawScanlines(t, 0.10f)
                }
                // révélation : on sort de l'éclat blanc de la victoire
                val k = 1f - scene.value
                if (k > 0.004f) drawRect(Color.White.copy(alpha = (0.85f * k * k).coerceIn(0f, 1f)))
            }
        }) {}
        val title: @Composable (androidx.compose.ui.unit.Dp) -> Unit = { width ->
            HudText("STAGE $level", dpText(if (wide) 19f else 23f), CYAN_HOT, CYAN, spacing = dpText(3f),
                modifier = Modifier.riseIn({ chipIn.value }, from = 14.dp))
            if (hitless) ImpactTitle("PERFECT!", width, if (wide) 44f else 56f, { slam.value }, { impact.value }, clock,
                top = Color.White, bottom = Color(0xFFFFC21A), glow = Color(0xFFFFB02E), glowGain = 1.2f)
            else ImpactTitle("CLEAR!", width, if (wide) 46f else 60f, { slam.value }, { impact.value }, clock,
                top = Color.White, bottom = Color(0xFFFFC21A), glow = Color(0xFFFF7A1E), glowGain = 0.9f)
        }
        val hero: @Composable (Float) -> Unit = { sz ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.graphicsLayer {
                alpha = heroIn.value.coerceIn(0f, 1f)
                val s = 1f + 0.13f * heroPop.value
                scaleX = s; scaleY = s
            }) {
                RuledLabel(heroLabel, Color(0xFFB9ECFF), 12f)
                if (scored) ScoreDigits(if (count.value >= score + bonus) score + bonus else count.value.toInt(), sz, Color.White, Color(0xFF8FE3FF), big = true)
                else HudText("$$total", dpText(sz), Color(0xFFFFF7B0), Color(0xFFFFB02E))
            }
        }
        val medalView: @Composable (Float) -> Unit = { sz ->
            StageMedal(hitless, sz, { medal.value }, { medalHit.value }, clock)
        }
        // panneau du comptage ; [rowH] = hauteur d'une ligne de trésor, [inside] = score et médaille dans le panneau
        val panel: @Composable (Modifier, Float, Boolean) -> Unit = { m, rowH, inside ->
            Column(
                modifier = m.graphicsLayer {
                    val p = panelIn.value
                    alpha = p.coerceIn(0f, 1f)
                    scaleY = 0.86f + 0.14f * p
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                }.drawBehind { drawScorePanel() }.padding(horizontal = 12.dp, vertical = 12.dp)
            ) {
                rows.forEachIndexed { i, (value, _) ->
                    TallyRow(value, names.first { it.first == value }.second, shown[i], rowH, active == i,
                        { rowIn[i].value }, { rowPop[i].value }, clock)
                }
                if (rows.isNotEmpty()) Spacer(Modifier.height(5.dp))
                val sumH = (rowH * 0.92f).coerceAtLeast(21f)
                if (scored) SummaryRow(stringResource(R.string.shmup_treasures), "$$total", GOLD, sumH, { sumIn[0].value }, false, clock)
                SummaryRow(stringResource(R.string.shmup_time), "%d:%02d".format(mm, ss), CYAN, sumH, { sumIn[1].value }, false, clock)
                if (bonus > 0) SummaryRow(stringResource(R.string.shmup_no_damage), "+$bonus", Color(0xFFFFE08A), sumH, { sumIn[2].value }, true, clock)
                if (inside) {
                    Spacer(Modifier.height(if (hitless) 14.dp else 6.dp))
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) { hero(36f) }
                        medalView(108f)
                    }
                }
            }
        }
        val button: @Composable (Modifier) -> Unit = { m ->
            ArcadeButton(stringResource(R.string.shmup_continue), primary = true, icon = ArcIcon.NEXT, clock = clock,
                modifier = m.riseIn({ buttonIn.value }), enabled = { done && buttonIn.value > 0.6f }, onClick = onContinue)
        }
        // zone de parade du vaisseau : la place laissée libre, au-dessus de la foule en liesse
        val parade: @Composable (Modifier) -> Unit = { m ->
            Canvas(modifier = m.graphicsLayer { alpha = (scene.value * 1.5f).coerceIn(0f, 1f) }) {
                val px = min(size.height * 0.80f, 100.dp.toPx())
                if (px > 30.dp.toPx()) drawParadeShip(shipImg, clock.floatValue, medalHit.value, px)
            }
        }
        val safe = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
        if (wide) {
            Row(modifier = safe.padding(horizontal = 26.dp, vertical = 12.dp)) {
                val colW = ((screenW - 52.dp - 22.dp) * 0.44f).coerceAtMost(360.dp)
                Column(modifier = Modifier.width(colW).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    title(colW)
                    Row(modifier = Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) { hero(30f) }
                        medalView(min(96f, (screenH.value - 215f).coerceAtLeast(60f)))
                    }
                    button(Modifier.fillMaxWidth())
                }
                Spacer(Modifier.width(22.dp))
                androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    val lines = rows.size + (if (scored) 2 else 1) + (if (bonus > 0) 1 else 0)
                    val rowH = ((maxHeight.value - 34f) / max(1, lines)).coerceIn(20f, 32f)
                    panel(Modifier.fillMaxWidth(), rowH, false)
                }
            }
            // (en paysage, le vaisseau parade en haut du panneau, au-dessus du décor)
        } else {
            val colW = (screenW - 28.dp).coerceAtMost(420.dp)
            Column(modifier = safe, horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(screenH * 0.035f))
                title(colW)
                Spacer(Modifier.height(8.dp))
                panel(Modifier.width(colW), if (screenH < 700.dp) 26f else 30f, true)
                parade(Modifier.weight(1f).fillMaxWidth())
                button(Modifier.width(colW.coerceAtMost(330.dp)))
                Spacer(Modifier.height(22.dp))
            }
        }
    }
}
