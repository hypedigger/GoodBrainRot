package com.goodbrainrot.app.ui.shmup

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.Haptics
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.HighScores
import com.goodbrainrot.app.ui.clickableNoRipple
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.launch

// Crimson Sky : tableau des scores.

/** Une entrée datée (jj/mm/aa) ? Les anciennes entrées portent encore un nom de trois lettres. */
private val SCORE_DATE = Regex("""\d{2}/\d{2}/\d{2}""")

/**
 * Passage de victoire du vaisseau du joueur : il traverse l'écran de bas en haut en serpentant, enchaîne
 * deux tonneaux et sème des étincelles. [p] = avancement du passage (0 → 1) ; rien n'est dessiné hors de là.
 */
private fun DrawScope.drawVictoryPass(img: ImageBitmap, p: Float, t: Float, shipPx: Float) {
    if (p <= 0.001f || p >= 0.999f) return
    val w = size.width
    val h = size.height
    val cx = w * (0.5f + 0.34f * sin(p * 5.2f + 0.8f))
    val cy = h * 1.10f - (h * 1.28f) * p
    with(ShmupFx) {
        for (k in 12 downTo 1) {
            val pp = p - k * 0.011f
            val life = 1f - k / 13f
            drawGlow(w * (0.5f + 0.34f * sin(pp * 5.2f + 0.8f)) + sin(k * 5.1f) * shipPx * 0.20f, h * 1.10f - (h * 1.28f) * pp + shipPx * 0.30f,
                shipPx * (0.08f + 0.14f * life) * (0.6f + 0.4f * sin(t * 19f + k * 2.3f)), 0.80f * life)
        }
        drawGlow(cx, cy, shipPx * 1.05f, 0.36f)
    }
    val sx = cos(p * 4f * PI.toFloat())
    val c = Offset(cx, cy)
    rotate(cos(p * 5.2f + 0.8f) * 20f, pivot = c) {
        scale(if (abs(sx) < 0.10f) (if (sx < 0f) -0.10f else 0.10f) else sx, 1f, pivot = c) {
            drawImage(img, IntOffset.Zero, IntSize(img.width, img.height),
                IntOffset((cx - shipPx / 2f).toInt(), (cy - shipPx / 2f).toInt()), IntSize(shipPx.toInt(), shipPx.toInt()),
                filterQuality = FilterQuality.Low)
        }
    }
}

/** Panneau du tableau : deux pans coupés soulignés de cramoisi, fond sombre, liseré clair. */
internal fun DrawScope.drawScorePanel() {
    val w = size.width
    val h = size.height
    val c = 16.dp.toPx()
    val p = Path().apply { moveTo(c, 0f); lineTo(w, 0f); lineTo(w, h - c); lineTo(w - c, h); lineTo(0f, h); lineTo(0f, c); close() }
    drawPath(p, Brush.verticalGradient(listOf(Color(0xEB1C0F2A), Color(0xF20A0614))))
    drawPath(p, Brush.verticalGradient(listOf(Color(0x70FFFFFF), Color(0x1FFFFFFF))), style = Stroke(1.5f.dp.toPx()))
    drawLine(CRIM, Offset(0f, c), Offset(c, 0f), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
    drawLine(CRIM, Offset(w - c, h), Offset(w, h - c), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
}

/**
 * Une ligne du tableau : rang (médaille inclinée pour le podium), date, score. [entry] nul = rang encore
 * libre, dessiné en pointillés. [mine] = la partie qui vient de finir : bande cyan qui clignote comme sur une
 * borne, repère dans la marge, et un éclair blanc quand elle s'insère ([flash] 1 → 0).
 */
@Composable
private fun ScoreRow(
    rank: Int, entry: com.goodbrainrot.app.data.ScoreEntry?, mine: Boolean, rowH: Float,
    clock: androidx.compose.runtime.FloatState, flash: () -> Float, modifier: Modifier
) {
    val fs = (rowH * 0.54f).coerceIn(12.5f, 20f)
    val podium = entry != null && rank <= 3
    Row(
        modifier = modifier.fillMaxWidth().height(rowH.dp).drawWithCache {
            val w = size.width
            val h = size.height
            val sk = h * 0.24f
            val m = 1.5f.dp.toPx()
            val band = Path().apply { moveTo(sk, m); lineTo(w, m); lineTo(w - sk, h - m); lineTo(0f, h - m); close() }
            val fill = Brush.horizontalGradient(listOf(CYAN.copy(alpha = 0.42f), CYAN.copy(alpha = 0.12f)))
            val a = 5.dp.toPx()
            val tip = Path().apply { moveTo(-a, h / 2f - a); lineTo(0f, h / 2f); lineTo(-a, h / 2f + a); close() }
            val edge = Stroke(1.5f.dp.toPx(), join = androidx.compose.ui.graphics.StrokeJoin.Round)
            onDrawBehind {
                if (mine) {
                    val t = clock.floatValue
                    // clignotement de borne : deux niveaux nets, adoucis par une respiration
                    val glow = (if ((t * 2.6f) % 1f < 0.55f) 1f else 0.55f) * (0.90f + 0.10f * sin(t * 3.4f))
                    drawPath(band, fill, alpha = glow)
                    drawPath(band, CYAN.copy(alpha = 0.90f * glow), style = edge)
                    val k = flash()
                    if (k > 0.01f) drawPath(band, Color.White.copy(alpha = k * 0.85f))
                    // repère : une pointe qui désigne la ligne, depuis la marge du panneau
                    translate(-4.dp.toPx() + 1.5f.dp.toPx() * sin(t * 5.2f), 0f) { drawPath(tip, CYAN_HOT) }
                } else {
                    drawRect(Color(0x12FFFFFF), Offset(h * 0.3f, h - 1f), Size(w - h * 0.6f, 1f))
                }
            }
        }.padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.width((fs * 2.1f).dp).height((fs * 1.36f).dp).drawWithCache {
                val sk = size.height * 0.26f
                val medal = Path().apply { moveTo(sk, 0f); lineTo(size.width, 0f); lineTo(size.width - sk, size.height); lineTo(0f, size.height); close() }
                val metal = Brush.verticalGradient(when (rank) {
                    1 -> listOf(Color(0xFFFFF6B0), Color(0xFFFFC21A))
                    2 -> listOf(Color(0xFFF6F8FF), Color(0xFF98A3BA))
                    else -> listOf(Color(0xFFFFD2A6), Color(0xFFBA6A2C))
                })
                val ink = Stroke(3.dp.toPx(), join = androidx.compose.ui.graphics.StrokeJoin.Round)
                onDrawBehind {
                    if (!podium) return@onDrawBehind
                    drawPath(medal, HUD_INK, style = ink)
                    drawPath(medal, metal)
                    clipPath(medal) { drawRect(Color.White.copy(alpha = 0.35f), Offset.Zero, Size(size.width, size.height * 0.38f)) }
                }
            },
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.foundation.text.BasicText(
                text = "$rank", maxLines = 1, softWrap = false,
                style = androidx.compose.ui.text.TextStyle(
                    color = when { podium -> HUD_INK; entry != null -> Color(0xA6FFFFFF); else -> Color(0x47FFFFFF) },
                    fontFamily = Arcade, fontSize = dpText(fs * 0.86f)
                )
            )
        }
        Spacer(Modifier.width(12.dp))
        if (entry != null) {
            // (ancienne entrée sans date : la colonne garde sa forme, en pointillés discrets)
            val dated = SCORE_DATE.matches(entry.name)
            androidx.compose.foundation.text.BasicText(
                text = if (dated) entry.name else "--/--/--", maxLines = 1, softWrap = false, modifier = Modifier.weight(1f),
                style = androidx.compose.ui.text.TextStyle(
                    color = when { mine -> Color.White; dated -> Color(0xFFCDBFDB); else -> Color(0x73CDBFDB) }, fontFamily = PixelHud,
                    fontSize = dpText(fs * 0.78f), letterSpacing = dpText(0.8f),
                    shadow = androidx.compose.ui.graphics.Shadow(Color(0xCC000000), Offset(0f, 2f), 3f)
                )
            )
            if (rank == 1) ScoreDigits(entry.score, fs, Color(0xFFFFF6B0), Color(0xFFFFC21A))
            else ScoreDigits(entry.score, fs, Color.White, Color(0xFFB9ECFF))
        } else {
            // rang libre : la date et le score sont des pointillés
            Canvas(modifier = Modifier.weight(1f).height(rowH.dp)) {
                val y = size.height / 2f
                val seg = fs.dp.toPx() * 0.42f
                for (k in 0..2) drawLine(Color(0x33FFFFFF), Offset(k * seg * 1.7f, y), Offset(k * seg * 1.7f + seg, y),
                    strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            }
            Canvas(modifier = Modifier.width((fs * 0.66f * 7f).dp).height(rowH.dp)) {
                val y = size.height / 2f
                val cell = size.width / 7f
                for (k in 0 until 7) drawCircle(Color(0x38FFFFFF), 1.8f.dp.toPx(), Offset(cell * (k + 0.5f), y))
            }
        }
    }
}

/**
 * Tableau des dix meilleurs scores, en colonnes. Les lignes arrivent l'une après l'autre ([appear] 0 → 1) ;
 * celle du joueur ne s'insère qu'une fois son score compté ([mineIn] 0 → 1, puis [mineFlash] 1 → 0).
 * Si la hauteur manque, le tableau montre moins de rangs — et garde toujours la ligne du joueur.
 */
@Composable
private fun ScoreTable(
    scores: List<com.goodbrainrot.app.data.ScoreEntry>, mine: Int, clock: androidx.compose.runtime.FloatState,
    appear: () -> Float, mineIn: () -> Float, mineFlash: () -> Float, modifier: Modifier
) {
    androidx.compose.foundation.layout.BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val padV = 10f
        val room = maxHeight.value - padV * 2f
        val n = (room / 24f).toInt().coerceIn(3, 10)
        val rowH = (room / n).coerceIn(20f, 40f)
        val slide = with(androidx.compose.ui.platform.LocalDensity.current) { 46.dp.toPx() }
        Column(
            modifier = Modifier.fillMaxWidth()
                // le panneau se déplie depuis le haut au début de l'entrée, puis les lignes s'y rangent
                .graphicsLayer {
                    val p = (appear() * 3.2f).coerceIn(0f, 1f)
                    val e = 1f - (1f - p) * (1f - p) * (1f - p)
                    alpha = e
                    scaleY = 0.90f + 0.10f * e
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                }
                .drawBehind { drawScorePanel() }.padding(vertical = padV.dp, horizontal = 12.dp)
        ) {
            for (slot in 0 until n) {
                val i = if (slot == n - 1 && mine >= n) mine else slot
                ScoreRow(
                    rank = i + 1, entry = scores.getOrNull(i), mine = i == mine, rowH = rowH, clock = clock, flash = mineFlash,
                    modifier = Modifier.graphicsLayer {
                        if (i == mine) {
                            // la ligne du joueur arrive de loin, vite, et se cale d'un coup
                            val e = mineIn().coerceIn(0f, 1f)
                            alpha = (e * 3f).coerceIn(0f, 1f)
                            translationX = (1f - e) * (1f - e) * slide * 6f
                        } else {
                            val p = (appear() * (1f + n * 0.09f) - slot * 0.09f).coerceIn(0f, 1f)
                            val e = 1f - (1f - p) * (1f - p)
                            alpha = e
                            translationX = (1f - e) * slide
                        }
                    }
                )
            }
        }
    }
}

/**
 * Plaque du rang obtenu, frappée sous le score une fois celui-ci compté : métal du podium (or, argent,
 * bronze) ou acier bleuté. Elle arrive de devant l'écran ([slam] 0 → 1) et claque ([impact] 1 → 0).
 */
@Composable
private fun RankBadge(rank: Int, sizeDp: Float, slam: () -> Float, impact: () -> Float, clock: androidx.compose.runtime.FloatState) {
    val metal = when (rank) {
        1 -> listOf(Color(0xFFFFF8C8), Color(0xFFFFD43A), Color(0xFFFF9A1A))
        2 -> listOf(Color.White, Color(0xFFDDE4F2), Color(0xFF98A3BA))
        3 -> listOf(Color(0xFFFFE7CC), Color(0xFFFFB877), Color(0xFFBA6A2C))
        else -> listOf(Color(0xFFF2FDFF), Color(0xFF9BE9FF), Color(0xFF3FA9D6))
    }
    Box(contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.matchParentSize()) {
            with(ShmupFx) { drawStampBurst(center.x, center.y, size.height * 0.95f, metal[1], impact()) }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.graphicsLayer {
                val on = slam().coerceIn(0f, 1f)
                val s = 3.4f - 2.4f * on + 0.10f * impact()
                scaleX = s; scaleY = s
                alpha = (on * 3f).coerceIn(0f, 1f)
                rotationZ = -4f
            }.drawWithCache {
                val w = size.width
                val h = size.height
                val sk = h * 0.26f
                val plate = Path().apply { moveTo(sk, 0f); lineTo(w, 0f); lineTo(w - sk, h); lineTo(0f, h); close() }
                val face = Brush.verticalGradient(metal)
                val ink = Stroke(3.5f.dp.toPx() * 2f, join = androidx.compose.ui.graphics.StrokeJoin.Round)
                onDrawBehind {
                    drawPath(plate, HUD_INK, style = ink)
                    translate(0f, 4.dp.toPx()) { drawPath(plate, HUD_INK) }
                    drawPath(plate, face)
                    clipPath(plate) {
                        drawRect(Color.White.copy(alpha = 0.40f), Offset.Zero, Size(w, h * 0.42f))
                        // un reflet balaie la plaque, une fois par cycle
                        val q = (clock.floatValue / 2.4f) % 1f
                        if (q < 0.32f) {
                            val x = -w * 0.2f + q / 0.32f * w * 1.4f
                            drawLine(Color.White.copy(alpha = 0.60f * sin(q / 0.32f * PI.toFloat())), Offset(x + sk, 0f), Offset(x - sk, h), strokeWidth = h * 0.5f)
                        }
                    }
                }
            }.padding(horizontal = (sizeDp * 0.95f).dp, vertical = (sizeDp * 0.20f).dp)
        ) {
            androidx.compose.foundation.text.BasicText(
                text = "RANK", maxLines = 1, softWrap = false,
                style = androidx.compose.ui.text.TextStyle(color = HUD_INK, fontFamily = Arcade, fontSize = dpText(sizeDp * 0.62f), letterSpacing = dpText(2f)))
            Spacer(Modifier.width((sizeDp * 0.36f).dp))
            androidx.compose.foundation.text.BasicText(
                text = "$rank", maxLines = 1, softWrap = false,
                style = androidx.compose.ui.text.TextStyle(color = HUD_INK, fontFamily = Arcade, fontSize = dpText(sizeDp * 1.12f),
                    shadow = androidx.compose.ui.graphics.Shadow(Color(0x8CFFFFFF), Offset(0f, 2.5f), 0.5f)))
        }
    }
}

/**
 * Tableau des scores de fin de partie, sous le « Soleil rouge » : les rayons du soleil tournent, des braises
 * montent, le vaisseau du joueur traverse l'écran en tonneaux. Le score se compte ; s'il dépasse le record,
 * tout bascule à cet instant (éclair doré, chiffres dorés, feux d'artifice, confettis, second passage du
 * vaisseau). Puis la ligne du joueur s'insère dans le tableau, la plaque de son rang est frappée, et la
 * mention du champion arrive. Sans classement : un mot gentil à la place. En paysage : en-tête et boutons
 * à gauche, tableau à droite.
 */
@Composable
internal fun ScoreBoard(score: Int, scored: Boolean, newBest: Boolean, shipImg: ImageBitmap,
                       gameKey: String = SHMUP_KEY, subtitle: String? = null, extra: String? = null,
                       onReplay: () -> Unit, onBack: () -> Unit) {
    @Suppress("UNUSED_EXPRESSION") HighScores.version.value
    val scores = remember(HighScores.version.value, gameKey) { HighScores.top(gameKey) }
    // la ligne du joueur : le score de cette partie, enregistré à la date du jour
    val mine = remember(scores, score, scored) {
        if (scored && score > 0) HighScores.today().let { d -> scores.indexOfFirst { it.score == score && it.name == d } } else -1
    }
    // le record à battre : le meilleur des AUTRES scores du tableau
    val prevBest = remember(scores, mine) { scores.filterIndexed { i, _ -> i != mine }.firstOrNull()?.score ?: 0 }
    val art = shArtNow(shArt(R.drawable.cs_intro))
    val clock = rememberFxClock()
    val scene = rememberEntrance(0, 900)
    val slam = remember { androidx.compose.animation.core.Animatable(0f) }
    val impact = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(120)
        slam.animateTo(1f, androidx.compose.animation.core.tween(200, easing = androidx.compose.animation.core.FastOutLinearInEasing))
        Haptics.heavy()
        impact.snapTo(1f)
        impact.animateTo(0f, androidx.compose.animation.core.tween(600, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
    }
    val heroIn = rememberEntrance(330)
    val tableIn = rememberEntrance(520, 900)
    val buttonsIn = rememberEntrance(900, bounce = true)
    val count = remember { androidx.compose.animation.core.Animatable(0f) }
    val pop = remember { androidx.compose.animation.core.Animatable(0f) }
    val champion = remember { androidx.compose.animation.core.Animatable(0f) }
    val kind = remember { androidx.compose.animation.core.Animatable(0f) }         // le mot gentil (pas de rang)
    val rankSlam = remember { androidx.compose.animation.core.Animatable(0f) }
    val rankHit = remember { androidx.compose.animation.core.Animatable(0f) }
    val mineIn = remember { androidx.compose.animation.core.Animatable(0f) }
    val mineFlash = remember { androidx.compose.animation.core.Animatable(0f) }
    val party = remember { androidx.compose.animation.core.Animatable(0f) }        // fête du record
    val flash = remember { androidx.compose.animation.core.Animatable(0f) }
    val fly = remember { androidx.compose.animation.core.Animatable(0f) }          // passage du vaisseau
    var gilded by remember { mutableStateOf(false) }
    LaunchedEffect(score, scored) {
        val pass = androidx.compose.animation.core.tween<Float>(1900, easing = androidx.compose.animation.core.LinearEasing)
        val bounce = androidx.compose.animation.core.spring<Float>(dampingRatio = 0.5f, stiffness = 420f)
        launch { kotlinx.coroutines.delay(350); fly.animateTo(1f, pass) }
        if (!scored) { kotlinx.coroutines.delay(900); kind.animateTo(1f, bounce); return@LaunchedEffect }
        kotlinx.coroutines.delay(520)
        // le record tombe : tout l'écran bascule dans la fête
        fun record() {
            gilded = true
            Haptics.heavy()
            SoundEngine.playCoin(3)
            launch { flash.snapTo(1f); flash.animateTo(0f, androidx.compose.animation.core.tween(800)) }
            launch { party.animateTo(1f, androidx.compose.animation.core.tween(600)) }
            launch { kotlinx.coroutines.delay(500); fly.snapTo(0f); fly.animateTo(1f, pass) }
        }
        if (score > 0) {
            val ticks = launch { while (true) { SoundEngine.playTick(); kotlinx.coroutines.delay(85) } }
            if (newBest && prevBest in 1 until score) {
                count.animateTo(prevBest.toFloat(), androidx.compose.animation.core.tween(800, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                record()
                count.animateTo(score.toFloat(), androidx.compose.animation.core.tween(700, easing = androidx.compose.animation.core.FastOutSlowInEasing))
            } else {
                count.animateTo(score.toFloat(), androidx.compose.animation.core.tween(1100, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                if (newBest) record()
            }
            ticks.cancel()
        }
        pop.snapTo(1f)
        launch { pop.animateTo(0f, androidx.compose.animation.core.tween(450)) }
        if (mine >= 0) {
            mineIn.animateTo(1f, androidx.compose.animation.core.tween(260, easing = androidx.compose.animation.core.FastOutLinearInEasing))
            launch { mineFlash.snapTo(1f); mineFlash.animateTo(0f, androidx.compose.animation.core.tween(500)) }
            rankSlam.animateTo(1f, androidx.compose.animation.core.tween(210, easing = androidx.compose.animation.core.FastOutLinearInEasing))
            Haptics.heavy()
            SoundEngine.playCoin(2)
            launch { rankHit.snapTo(1f); rankHit.animateTo(0f, androidx.compose.animation.core.tween(700, easing = androidx.compose.animation.core.LinearOutSlowInEasing)) }
            if (newBest) champion.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.48f, stiffness = 520f))
        } else kind.animateTo(1f, bounce)
    }
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier = Modifier.fillMaxSize().background(HUD_INK).clickableNoRipple { }
    ) {
        val wide = maxWidth > maxHeight
        val screenW = maxWidth
        val shake = with(androidx.compose.ui.platform.LocalDensity.current) { 4.dp.toPx() }
        Box(modifier = Modifier.fillMaxSize().graphicsLayer {
            val k = max(impact.value, rankHit.value * 0.7f)
            translationX = sin(k * 43f) * k * shake
            translationY = sin(k * 31f + 1f) * k * shake * 0.7f
            scaleX = 1.03f; scaleY = 1.03f
        }.drawWithCache {
            val w = size.width
            val h = size.height
            val veil = if (wide) Brush.horizontalGradient(0f to HUD_INK.copy(alpha = 0.30f), 0.40f to HUD_INK.copy(alpha = 0.42f),
                    0.56f to HUD_INK.copy(alpha = 0.80f), 1f to HUD_INK.copy(alpha = 0.90f))
                else Brush.verticalGradient(0f to HUD_INK.copy(alpha = 0.20f), 0.20f to HUD_INK.copy(alpha = 0.34f),
                    0.42f to HUD_INK.copy(alpha = 0.74f), 1f to HUD_INK.copy(alpha = 0.90f))
            val corners = Brush.radialGradient(0.55f to Color.Transparent, 1f to Color(0x80000000), center = Offset(w / 2f, h / 2f), radius = hypot(w, h) / 2f)
            onDrawBehind {
                val t = clock.floatValue
                val fete = party.value
                val zoom = (if (wide) 1.36f else 1.05f) + 0.10f * (1f - scene.value) + 0.012f * sin(t * 0.27f)
                // le soleil rouge : derrière le titre en portrait, derrière l'en-tête (à gauche) en paysage
                val f = if (wide) drawArtCover(art, zoom, 0.5f, 0.087f, 0.27f, 0.42f) else drawArtCover(art, zoom, 0.5f, 0.087f, 0.5f, 0.105f)
                val sx = f.x(0.5f)
                val sy = f.y(0.087f)
                val sr = f.w * 0.26f
                with(ShmupFx) {
                    drawSunRays(t, sx, sy, sr * 3.4f, if (fete > 0.5f) Color(0xFFFFC24A) else Color(0xFFFF6A3C), 0.14f + 0.04f * sin(t * 1.1f) + 0.20f * fete, 14, 3f)
                    drawGlow(sx, sy, sr * (1.5f + 0.06f * sin(t * 1.7f)), 0.20f + 0.20f * fete)
                }
                drawRect(veil)
                with(ShmupFx) {
                    drawRisingSparks(t, Color(0xFFFFD9A0), 0.9f)
                    drawFireworks(t, 6, h * 0.03f, h * 0.52f, fete)
                    drawConfetti(t, fete)
                }
                drawVictoryPass(shipImg, fly.value, t, min(w, h) * 0.26f)
                with(ShmupFx) { drawScanlines(t, 0.12f) }
                drawRect(corners)
                val k = flash.value
                if (k > 0.004f) drawRect(Color(0xFFFFE9A0).copy(alpha = (0.75f * k * k).coerceIn(0f, 1f)))
                val r = 1f - scene.value
                if (r > 0.004f) drawRect(HUD_INK.copy(alpha = (r * r).coerceIn(0f, 1f)))
            }
        }) {}
        val header: @Composable (androidx.compose.ui.unit.Dp) -> Unit = { width ->
            ImpactTitle("HI-SCORES", width, if (wide) 36f else 44f, { slam.value }, { impact.value }, clock,
                top = Color.White, bottom = Color(0xFFFFC21A), glow = Color(0xFFFF7A1E), glowGain = 0.6f)
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.riseIn({ heroIn.value }, from = 16.dp)) {
                if (subtitle != null) {
                    Spacer(Modifier.height(if (wide) 4.dp else 8.dp))
                    ModeChip(subtitle)
                }
                if (extra != null) {
                    Spacer(Modifier.height(4.dp))
                    HudText(extra, dpText(min(if (wide) 14f else 16f, (width.value - 12f) / (extra.length * 0.62f))), Color(0xFFFFF7B0), Color(0xFFFFB02E))
                }
                if (scored) {
                    Spacer(Modifier.height(if (wide) 6.dp else 12.dp))
                    RuledLabel(stringResource(R.string.shmup_your_score), Color(0xFFB9ECFF), 12f)
                    val heroSize = min(if (wide) 40f else 50f, (width.value - 16f) / (7f * 0.66f))
                    Box(modifier = Modifier.graphicsLayer { val s = 1f + 0.12f * pop.value; scaleX = s; scaleY = s }) {
                        // (le dernier chiffre affiché est exactement le score, jamais un arrondi du comptage)
                        ScoreDigits(if (count.value >= score) score else count.value.toInt(), heroSize,
                            if (gilded) Color(0xFFFFFBD6) else Color.White, if (gilded) Color(0xFFFFB81A) else Color(0xFF8FE3FF), big = true)
                    }
                    Spacer(Modifier.height(if (wide) 2.dp else 6.dp))
                }
                // sous le score : la plaque du rang, ou un mot gentil quand la partie n'entre pas au tableau
                Box(contentAlignment = Alignment.Center, modifier = Modifier.height(if (wide) 38.dp else 46.dp)) {
                    if (mine >= 0) RankBadge(mine + 1, if (wide) 21f else 25f, { rankSlam.value }, { rankHit.value }, clock)
                    else {
                        val words = stringResource(R.string.shmup_nice_try)
                        HudText(words, dpText(min(if (wide) 17f else 20f, (width.value - 12f) / (words.length * 0.60f))), Color.White, Color(0xFFFFB9C8),
                            modifier = Modifier.graphicsLayer { val c = kind.value; alpha = c.coerceIn(0f, 1f); scaleX = 0.6f + 0.4f * c; scaleY = 0.6f + 0.4f * c })
                    }
                }
                if (newBest) {
                    Spacer(Modifier.height(if (wide) 2.dp else 5.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.graphicsLayer {
                            val c = champion.value
                            alpha = c.coerceIn(0f, 1f); scaleX = 0.5f + 0.5f * c; scaleY = 0.5f + 0.5f * c
                        }
                    ) {
                        for (side in 0..1) {
                            if (side == 1) HudText(stringResource(R.string.champion), dpText(if (wide) 18f else 22f),
                                Color(0xFFFFF7B0), Color(0xFFFFB02E), modifier = Modifier.padding(horizontal = 9.dp))
                            Canvas(modifier = Modifier.size(if (wide) 16.dp else 20.dp)) {
                                // les deux étoiles scintillent en alternance
                                val k = 0.86f + 0.14f * sin(clock.floatValue * 4.2f + side * PI.toFloat())
                                val star = starPath(center, size.minDimension / 2f * k)
                                drawPath(star, HUD_INK, style = Stroke(size.minDimension * 0.16f, join = androidx.compose.ui.graphics.StrokeJoin.Round))
                                drawPath(star, Brush.verticalGradient(listOf(Color(0xFFFFF7B0), Color(0xFFFFB02E))))
                            }
                        }
                    }
                }
            }
        }
        val buttons: @Composable () -> Unit = {
            Row(
                modifier = Modifier.fillMaxWidth().riseIn({ buttonsIn.value }),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically
            ) {
                ArcadeButton(stringResource(R.string.shmup_menu), primary = false, icon = ArcIcon.MENU, clock = clock,
                    modifier = Modifier.weight(0.7f), enabled = { buttonsIn.value > 0.6f }, onClick = onBack)
                ArcadeButton(stringResource(R.string.shmup_replay), primary = true, icon = ArcIcon.REPLAY, clock = clock,
                    modifier = Modifier.weight(1.45f), enabled = { buttonsIn.value > 0.6f }, onClick = onReplay)
            }
        }
        val safe = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
        if (wide) {
            Row(modifier = safe.padding(horizontal = 26.dp, vertical = 12.dp)) {
                val colW = ((screenW - 52.dp - 22.dp) * 0.47f).coerceAtMost(400.dp)
                Column(modifier = Modifier.width(colW).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    header(colW)
                    Spacer(Modifier.weight(1f))
                    buttons()
                }
                Spacer(Modifier.width(22.dp))
                ScoreTable(scores, mine, clock, { tableIn.value }, { mineIn.value }, { mineFlash.value }, Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            val colW = (screenW - 32.dp).coerceAtMost(440.dp)
            Column(modifier = safe.padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(modifier = Modifier.width(colW).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    header(colW)
                    Spacer(Modifier.height(8.dp))
                    ScoreTable(scores, mine, clock, { tableIn.value }, { mineIn.value }, { mineFlash.value }, Modifier.weight(1f).fillMaxWidth())
                    Spacer(Modifier.height(14.dp))
                    buttons()
                }
            }
        }
    }
}
