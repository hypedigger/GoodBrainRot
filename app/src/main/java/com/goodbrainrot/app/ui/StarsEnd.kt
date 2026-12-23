package com.goodbrainrot.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.HighScores
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import com.goodbrainrot.app.ui.fx.Celebration
import com.goodbrainrot.app.ui.fx.Party
import com.goodbrainrot.app.ui.fx.partyKeep

// ===========================================================================
// « Pluie d'étoiles » — écran de fin. Tout est dessiné au crayon gras, comme le décor de la nuit :
// le titre, la grande étoile qui porte le score, et les meilleurs scores accrochés à un fil comme
// une guirlande d'étoiles. Les étoiles attrapées pendant la partie retombent du ciel et se versent
// dans la grande étoile : c'est elles qui font monter le compteur.
//
// Trois ambiances : record battu (couronne, rayons, étoiles filantes, pluie d'étoiles, fanfare),
// partie ordinaire (ciel calme qui scintille), zéro point (une étoile endormie sous son bonnet de nuit, « On réessaie ? »).
//
// Les dessins au crayon sont préparés une seule fois (hors du fil d'affichage) dans des images ;
// l'animation ne fait ensuite que les poser, les tourner et les agrandir : rien n'est alloué par image.
// ===========================================================================

/** Voile de l'écran de fin : la nuit s'assombrit un peu, surtout en haut. */
private val NightVeil = Brush.verticalGradient(listOf(Color(0x7514124A), Color(0x4214124A), Color(0x5714124A)))
private const val GARLAND = 5
private const val MAX_RAIN = 28
/** Hauteur de la couronne du record au-dessus du centre de la grande étoile (en rayons, coup de tampon compris). */
private const val CROWN_UP = 1.46f
/** Pointes du bas de la grande étoile sous son centre (en rayons). */
private const val STAR_DOWN = 0.86f
/** Écart entre le titre et la couronne (dp), rebond de la fête compris. */
private const val CROWN_GAP = 20f

/**
 * Les images de l'écran de fin. Elles arrivent dans l'ordre où l'animation en a besoin (titre, grande étoile,
 * chiffres, boutons, puis la guirlande, les rayons et les variantes du trait) : l'écran démarre dès que les
 * premières sont prêtes, sans attendre les autres.
 */
private class EndSprites {
    val title = arrayOfNulls<ImageBitmap>(STAR_BOIL)
    val bigStar = arrayOfNulls<ImageBitmap>(STAR_BOIL)
    val digits = Array(2) { arrayOfNulls<ImageBitmap>(10) }      // [variante][chiffre]
    @Volatile var digitSets = 0                                  // jeux de chiffres complets
    val garland = arrayOfNulls<ImageBitmap>(GARLAND)             // une par rang
    @Volatile var garlandEmpty: ImageBitmap? = null
    @Volatile var rays: ImageBitmap? = null
    @Volatile var halo: ImageBitmap? = null
    @Volatile var replay: ImageBitmap? = null
    @Volatile var back: ImageBitmap? = null
    /** 1 : le titre est prêt, l'animation commence ; 2 : la grande étoile, les chiffres et les boutons aussi. */
    val ready = androidx.compose.runtime.mutableIntStateOf(0)
}

// ---------------------------------------------------------------------------
// Mise en page (pixels) : portrait = tout empilé ; paysage = l'étoile à gauche, la guirlande et les boutons à droite
// ---------------------------------------------------------------------------

private class EndLayout(val w: Float, val h: Float, val dp: Float) {
    val land = w > h
    val titleCx: Float; val titleCy: Float; val titleMaxW: Float; val titlePx: Float
    val starCx: Float; val starCy: Float; val starR: Float
    val tagCy: Float; val tagH: Float
    val gX0: Float; val gX1: Float; val gY: Float; val gSag: Float; val gBase: Float; val gLabelCy: Float
    val replayW: Float; val replayH: Float; val replayCx: Float; val replayCy: Float
    val backW: Float; val backH: Float; val backCx: Float; val backCy: Float

    init {
        if (!land) {
            titleCx = w / 2f; titleCy = h * 0.085f; titleMaxW = w * 0.92f; titlePx = min(h * 0.070f, 52f * dp)
            gX0 = w * 0.035f; gX1 = w * 0.965f
            gSag = h * 0.022f
            gBase = min((gX1 - gX0) / GARLAND * 1.06f, h * 0.096f)
            replayW = min(w * 0.80f, 330f * dp); replayH = min(72f * dp, h * 0.098f)
            backW = min(w * 0.50f, 210f * dp); backH = min(58f * dp, h * 0.080f)
            replayCx = w / 2f; backCx = w / 2f
            backCy = h - backH * 0.5f - h * 0.022f
            replayCy = backCy - backH * 0.5f - replayH * 0.5f - h * 0.012f
            tagH = min(30f * dp, h * 0.040f)
            // la couronne du record reste sous le titre : l'étoile descend (et rapetisse s'il le faut pour que la
            // guirlande et ses dates tiennent encore au-dessus des boutons)
            val crownTop = titleBottom() + CROWN_GAP * dp
            val floor = replayCy - replayH * 0.5f - 10f * dp
            var r = min(w * 0.33f, h * 0.150f) / 0.95f
            var cy: Float; var tc: Float; var lc: Float; var gy: Float
            var k = 0
            do {
                r *= 0.95f
                cy = max(h * 0.150f + r * 1.12f, crownTop + r * CROWN_UP)
                tc = cy + r * 1.02f + tagH * 0.75f
                lc = tc + tagH * 0.5f + h * 0.036f
                gy = lc + h * 0.030f
                // bas de la guirlande : fil qui pend, étoile et étiquette de date
            } while (gy + gSag + gBase * 1.2f + 18f * dp > floor && ++k < 12)
            starR = r; starCx = w / 2f; starCy = cy
            tagCy = tc; gLabelCy = lc; gY = gy
        } else {
            val split = w * 0.44f
            titleCx = split / 2f; titleCy = h * 0.135f; titleMaxW = split * 0.96f; titlePx = min(h * 0.15f, 46f * dp)
            tagH = min(28f * dp, h * 0.085f); tagCy = h * 0.925f
            // l'étoile (et la couronne du record) entre le titre et la pastille du compteur
            val top = titleBottom() + CROWN_GAP * dp
            val bottom = tagCy - tagH * 0.62f - 8f * dp
            starR = min(min(h * 0.255f, split * 0.36f), (bottom - top) / (CROWN_UP + STAR_DOWN))
            starCx = split / 2f
            starCy = (top + starR * CROWN_UP + bottom - starR * STAR_DOWN) / 2f
            gX0 = split + w * 0.01f; gX1 = w * 0.975f
            gLabelCy = h * 0.075f
            gY = h * 0.150f; gSag = h * 0.035f
            gBase = min((gX1 - gX0) / GARLAND * 0.86f, h * 0.235f)
            replayH = min(66f * dp, h * 0.190f); backH = replayH * 0.86f
            val zone = gX1 - gX0
            replayW = zone * 0.58f; backW = zone * 0.36f
            replayCx = gX0 + replayW / 2f; backCx = gX1 - backW / 2f
            replayCy = h - replayH * 0.5f - h * 0.045f; backCy = replayCy
        }
    }

    /** Bas visible du titre (capitales posées sur la ligne de base, ombre et contour compris). */
    private fun titleBottom() = titleCy + titlePx * 0.30f + 3f * dp

    /** Taille de l'étoile du rang [i] sur la guirlande. */
    fun gSize(i: Int) = gBase * (1f - 0.065f * i)
    fun gX(i: Int) = gX0 + (gX1 - gX0) * (i + 0.5f) / GARLAND
    fun stringY(s: Float) = gY + gSag * 4f * s * (1f - s)
    fun gThread(i: Int) = gBase * (0.10f + 0.10f * (i % 2))
}

// ---------------------------------------------------------------------------
// État de l'animation
// ---------------------------------------------------------------------------

private const val T_STAR = 0.22f        // la grande étoile arrive
private const val T_RAIN = 0.70f        // les étoiles attrapées commencent à tomber
private const val FLY = 0.52f           // durée du vol d'une étoile
private const val T_STRING = 0.55f      // le fil de la guirlande se trace
private const val T_BUTTONS = 0.75f

private class EndAnim(val score: Int, val pops: Int, val record: Boolean, seed: Long) {
    val time = mutableFloatStateOf(0f)
    val zero = score <= 0
    val n = if (zero) 0 else min(MAX_RAIN, max(pops, min(score, 6)))
    private val rainSpan = (0.050f * n).coerceIn(0.45f, 1.55f)
    /** Instant où la dernière étoile est versée : le score est complet, l'étoile « tamponne ». */
    val tEnd = if (zero) T_STAR + 0.55f else T_RAIN + rainSpan + FLY
    // étoiles qui tombent : départ (fraction de largeur), décalage latéral de la trajectoire, taille, image, instant de départ
    val rx = FloatArray(MAX_RAIN); val rBend = FloatArray(MAX_RAIN); val rSize = FloatArray(MAX_RAIN)
    val rImg = IntArray(MAX_RAIN); val rT0 = FloatArray(MAX_RAIN); val rAim = FloatArray(MAX_RAIN); val rSpin = FloatArray(MAX_RAIN)
    var landed = 0
    var lastLand = -9f
    var lastTick = -9f
    var stamped = false
    var kick = -9f                          // toucher sur la grande étoile
    val swing = FloatArray(GARLAND) { -9f } // toucher sur une étoile de la guirlande
    // scintillements du ciel
    val twX = FloatArray(16); val twY = FloatArray(16); val twP = FloatArray(16)

    init {
        val rnd = java.util.Random(seed)
        for (i in 0 until MAX_RAIN) {
            rx[i] = 0.04f + 0.92f * rnd.nextFloat(); rBend[i] = (rnd.nextFloat() - 0.5f) * 0.7f
            rSize[i] = 0.78f + 0.5f * rnd.nextFloat(); rImg[i] = rnd.nextInt(1000)
            rT0[i] = T_RAIN + (if (n > 1) rainSpan * i / (n - 1f) else 0f)
            rAim[i] = rnd.nextFloat() * 6.283f; rSpin[i] = (rnd.nextFloat() - 0.5f) * 240f
        }
        for (i in 0 until 16) { twX[i] = rnd.nextFloat(); twY[i] = rnd.nextFloat(); twP[i] = rnd.nextFloat() * 6.283f }
    }

    /** Score affiché à l'instant [t] : il monte au rythme des étoiles versées. */
    fun shown(): Int = if (n == 0 || stamped) score else (score.toLong() * landed / n).toInt()
}

private val COUNT_NOTES = doubleArrayOf(523.25, 587.33, 659.25, 783.99, 880.0, 1046.5, 1174.7, 1318.5, 1568.0, 1760.0)
private val GARLAND_NOTES = doubleArrayOf(1568.0, 1318.5, 1174.7, 1046.5, 880.0)
private val DATE_RE = Regex("""\d{2}/\d{2}/\d{2}""")

// ---------------------------------------------------------------------------
// L'écran
// ---------------------------------------------------------------------------

@Composable
fun StarsGameOver(
    controller: ArcadeController,
    starImages: List<ImageBitmap?>,
    onReplay: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    @Suppress("UNUSED_EXPRESSION") HighScores.version.value
    val scores = remember(HighScores.version.value, controller.scoreKey) { HighScores.top(controller.scoreKey).take(GARLAND) }
    val score = controller.score
    val record = controller.isNewTopScore
    // place de la partie qui vient de se jouer dans le top 5 (-1 : elle n'y est pas)
    val mine = remember(scores, score) {
        if (score <= 0) -1 else scores.indexOfLast { it.score == score && it.name == HighScores.today() }
    }
    // (en capitales : les grosses lettres se découpent mieux dans la cire)
    val titleText = stringResource(if (record) R.string.champion else if (score <= 0) R.string.end_try_again else R.string.end_well_done).uppercase()
    val labelText = stringResource(R.string.high_scores)
    val replayText = stringResource(R.string.replay)
    val backText = stringResource(R.string.back)
    val images = remember(starImages) { starImages.filterNotNull() }
    val measurer = rememberTextMeasurer()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val wPx = constraints.maxWidth.toFloat(); val hPx = constraints.maxHeight.toFloat()
        val lay = remember(wPx, hPx, density) { EndLayout(wPx, hPx, density) }
        val anim = remember(controller.startToken) { EndAnim(score, controller.pops, record, System.nanoTime()) }

        // les dessins au crayon, préparés hors du fil d'affichage (quelques dizaines de millisecondes)
        val sp = remember(lay, titleText, record, score <= 0) { EndSprites() }
        LaunchedEffect(sp) {
            withContext(Dispatchers.Default) {
                val face = runCatching { androidx.core.content.res.ResourcesCompat.getFont(context, R.font.rubik_black) }.getOrNull()
                val kit = CrayonKit(density, face)
                val mood = if (record) 2 else if (score <= 0) 1 else 0
                val titleWax = if (record) WaxGold else if (score <= 0) WaxLilac else WaxCream
                val starWax = if (mood == 1) WaxSleepy else WaxGold
                val gSide = ceil(lay.gBase).toInt().coerceAtLeast(8)
                fun digitSet(v: Int) {
                    for (d in 0 until 10) sp.digits[v][d] = kit.text(d.toString(), lay.starR * 0.62f, 4000f, WaxCream, 31 + v + d * 3, 3.6f)
                    sp.digitSets = v + 1
                }
                // 1) de quoi commencer : le titre, puis ce qui arrive juste derrière lui
                sp.title[0] = kit.text(titleText, lay.titlePx, lay.titleMaxW, titleWax, 11, 3.8f)
                sp.ready.intValue = 1
                sp.bigStar[0] = kit.bigStar(lay.starR, starWax, mood, 21)
                digitSet(0)
                sp.replay = kit.pill(lay.replayW.roundToInt(), lay.replayH.roundToInt(), WaxGold, 71)
                sp.back = kit.pill(lay.backW.roundToInt(), lay.backH.roundToInt(), WaxLilac, 73)
                sp.ready.intValue = 2
                // 2) la suite, pendant que le titre tombe et que l'étoile arrive
                for (i in 0 until GARLAND) sp.garland[i] = kit.smallStar(gSide, WaxGarland[i], 41 + i, false)
                sp.garlandEmpty = kit.smallStar(gSide, WaxCream, 47, true)
                sp.halo = kit.glow(gSide, 0xFFFFF3A6.toInt())
                if (record) sp.rays = kit.rays(ceil(lay.starR * 2.1f).toInt(), 61)
                // 3) les variantes du trait (le dessin se met à « vibrer »)
                for (v in 1 until STAR_BOIL) {
                    sp.title[v] = kit.text(titleText, lay.titlePx, lay.titleMaxW, titleWax, 11 + v, 3.8f)
                    sp.bigStar[v] = kit.bigStar(lay.starR, starWax, mood, 21 + v)
                }
                digitSet(1)
            }
        }
        // dates des meilleurs scores (les anciennes entrées « AAA », d'avant les scores datés, n'ont pas d'étiquette)
        val dateStyle = remember { TextStyle(fontFamily = StarFont, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = StarCream) }
        val dates: List<TextLayoutResult?> = remember(scores, measurer) {
            scores.map { e -> if (DATE_RE.matches(e.name)) measurer.measure(e.name, dateStyle, maxLines = 1) else null }
        }

        // horloge : démarre quand les dessins sont prêts ; elle déclenche aussi les sons
        val stage = sp.ready.intValue
        val ready = stage > 0
        LaunchedEffect(ready, anim) {
            if (!ready) return@LaunchedEffect
            if (anim.zero) SoundEngine.playZenPop()
            var last = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                val dt = ((now - last) / 1e9f).coerceIn(0f, 0.05f); last = now
                // (téléphone lent : l'horloge attend la grande étoile juste avant son entrée)
                val t = if (sp.ready.intValue < 2) min(anim.time.floatValue + dt, T_STAR) else anim.time.floatValue + dt
                // étoiles versées : le compteur monte, une note de xylophone grimpe avec lui
                var l = 0
                for (i in 0 until anim.n) if (t >= anim.rT0[i] + FLY) l++
                if (l > anim.landed) {
                    anim.landed = l; anim.lastLand = t
                    if (t - anim.lastTick > 0.075f) {
                        anim.lastTick = t
                        SoundEngine.playXylo(COUNT_NOTES[(l * COUNT_NOTES.size / (anim.n + 1)).coerceIn(0, COUNT_NOTES.size - 1)], 260, 0.42f)
                    }
                }
                if (!anim.stamped && t >= anim.tEnd) {
                    anim.stamped = true
                    if (record) { SoundEngine.playFanfare(); Celebration.burst(Party.BIG) }
                    else if (!anim.zero) { SoundEngine.playChime(); Haptics.tap(context) }
                }
                anim.time.floatValue = t
            }
        }

        val labelStyle = remember {
            TextStyle(fontFamily = StarFont, fontWeight = FontWeight.Black, fontSize = 13.sp, color = StarCream, letterSpacing = 1.2.sp,
                shadow = androidx.compose.ui.graphics.Shadow(StarInk, Offset(0f, 2f * density), 4f * density))
        }
        val label = remember(labelText, measurer) { measurer.measure(labelText, labelStyle, maxLines = 1) }
        if (ready) {
            Canvas(
                modifier = Modifier.fillMaxSize().pointerInput(lay, anim) {
                    detectTapGestures { pos ->
                        val t = anim.time.floatValue
                        // la grande étoile et celles de la guirlande réagissent au doigt
                        val dx = pos.x - lay.starCx; val dy = pos.y - lay.starCy
                        if (dx * dx + dy * dy < lay.starR * lay.starR * 0.85f && t > T_STAR + 0.4f) {
                            anim.kick = t; SoundEngine.playChime(); Haptics.tap(context)
                        } else for (i in 0 until GARLAND) {
                            val gx = lay.gX(i); val gy = lay.stringY((i + 0.5f) / GARLAND) + lay.gThread(i) + lay.gSize(i) * 0.5f
                            val r = lay.gBase * 0.62f
                            if (abs(pos.x - gx) < r && abs(pos.y - gy) < r && i < scores.size) {
                                anim.swing[i] = t; SoundEngine.playXylo(GARLAND_NOTES[i], 700, 0.55f); Haptics.tap(context)
                                break
                            }
                        }
                    }
                }
            ) {
                drawEnd(lay, anim, sp, images, scores.size, mine, dates, label) { scores[it].score }
            }
            // boutons : gros galets de cire, Rejouer d'abord
            val replayBg = sp.replay; val backBg = sp.back
            if (stage >= 2 && replayBg != null && backBg != null) {
            CrayonButton(replayBg, replayText, true, lay.replayCx, lay.replayCy, lay.replayW, lay.replayH, anim, T_BUTTONS, onReplay)
            CrayonButton(backBg, backText, false, lay.backCx, lay.backCy, lay.backW, lay.backH, anim, T_BUTTONS + 0.12f, onBack)
            }
        }
    }
}

@Composable
private fun CrayonButton(
    bg: ImageBitmap, label: String, primary: Boolean, cx: Float, cy: Float, wPx: Float, hPx: Float,
    anim: EndAnim, appearAt: Float, onClick: () -> Unit
) {
    val dens = LocalDensity.current.density
    val press = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    // le mot entier tient toujours dans le galet : la taille suit le bouton (jamais le réglage de police), et rétrécit au besoin
    val measurer = rememberTextMeasurer()
    val wish = (hPx / dens * (if (primary) 0.34f else 0.32f)).coerceAtMost(26f)
    val ref = crayonTextSize(20f)
    val textDp = remember(label, wPx, hPx, ref) {
        val room = wPx / dens - hPx / dens * 0.40f - 10f - 36f
        val at20 = measurer.measure(label, TextStyle(fontFamily = StarFont, fontWeight = FontWeight.Black, fontSize = ref), maxLines = 1).size.width / dens
        min(wish, 19.4f * room / at20.coerceAtLeast(1f))
    }
    Box(
        modifier = Modifier
            .offset { IntOffset((cx - wPx / 2f).roundToInt(), (cy - hPx / 2f).roundToInt()) }
            .size((wPx / dens).dp, (hPx / dens).dp)
            .partyKeep()
            .graphicsLayer {
                val t = anim.time.floatValue
                val a = ((t - appearAt) / 0.32f).coerceIn(0f, 1f)
                // Rejouer « respire » une fois le score compté : c'est le bouton à toucher
                val breathe = if (primary && t > anim.tEnd + 0.4f) 1f + 0.035f * sin((t - anim.tEnd) * 3.4f) else 1f
                val s = starBackOut(a) * press.value * breathe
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
        Image(bitmap = bg, contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 18.dp).padding(bottom = 3.dp)) {
            val icon = (hPx / dens * 0.40f).dp
            Canvas(modifier = Modifier.size(icon)) {
                val r = size.minDimension / 2f; val sw = r * 0.30f
                if (primary) {
                    // flèche « encore un tour »
                    // flèche « encore un tour » : un arc ouvert en haut à droite, terminé par une pointe
                    val ra = r - sw * 0.9f
                    drawArc(StarInk, 20f, 290f, false, Offset(r - ra, r - ra), androidx.compose.ui.geometry.Size(2f * ra, 2f * ra),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(sw, cap = StrokeCap.Round))
                    val th = 310f * PI.toFloat() / 180f
                    val px = r + ra * cos(th); val py = r + ra * sin(th)
                    val tx = -sin(th); val ty = cos(th)            // sens de la flèche (le long de l'arc)
                    val nx = cos(th); val ny = sin(th)
                    val l = r * 0.52f
                    drawLine(StarInk, Offset(px + tx * l * 0.35f, py + ty * l * 0.35f), Offset(px - tx * l * 0.65f + nx * l * 0.8f, py - ty * l * 0.65f + ny * l * 0.8f), sw, StrokeCap.Round)
                    drawLine(StarInk, Offset(px + tx * l * 0.35f, py + ty * l * 0.35f), Offset(px - tx * l * 0.65f - nx * l * 0.8f, py - ty * l * 0.65f - ny * l * 0.8f), sw, StrokeCap.Round)
                } else {
                    drawLine(StarInk, Offset(r * 1.25f, r * 0.45f), Offset(r * 0.65f, r), sw, StrokeCap.Round)
                    drawLine(StarInk, Offset(r * 0.65f, r), Offset(r * 1.25f, r * 1.55f), sw, StrokeCap.Round)
                }
            }
            Text(
                label, color = StarInk, fontFamily = StarFont, fontWeight = FontWeight.Black,
                fontSize = crayonTextSize(textDp), letterSpacing = 0.sp, maxLines = 1, softWrap = false,
                modifier = Modifier.padding(start = 10.dp)
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Dessin
// ---------------------------------------------------------------------------

private fun DrawScope.drawEnd(
    lay: EndLayout, anim: EndAnim, sp: EndSprites, images: List<ImageBitmap>,
    entries: Int, mine: Int, dates: List<TextLayoutResult?>, label: TextLayoutResult, scoreOf: (Int) -> Int
) {
    val digits0 = sp.digits[0]
    val t = anim.time.floatValue
    val dp = lay.dp
    val boil = ((t * 6.5f).toInt()) % STAR_BOIL
    val after = t - anim.tEnd                       // > 0 : le score est compté
    val party = anim.record && after > 0f

    // ---- voile : la nuit s'assombrit un peu en haut, le décor reste bien visible
    val veil = starSmooth(t / 0.4f)
    drawRect(NightVeil, alpha = veil)

    // ---- le ciel scintille
    for (i in 0 until 16) {
        val a = 0.35f + 0.65f * sin(t * (1.3f + (i % 5) * 0.35f) + anim.twP[i])
        crayonTwinkle(anim.twX[i] * lay.w, anim.twY[i] * lay.h * (if (lay.land) 1f else 0.62f), (2.5f + (i % 4) * 1.3f) * dp, StarCream, a * 0.75f * veil)
    }

    // ---- record : étoiles filantes qui traversent le ciel
    if (party) {
        for (k in 0 until 3) {
            val period = 1.5f + 0.35f * k
            val ph = (after + k * 0.55f) / period
            val cyc = ph.toInt(); val u = ph - cyc
            if (u < 0.62f) {
                val e = u / 0.62f
                val seedY = ((cyc * 37 + k * 53) % 100) / 100f
                val x0 = -lay.w * 0.1f; val y0 = lay.h * (0.03f + 0.30f * seedY)
                val x1 = lay.w * 1.15f; val y1 = y0 + lay.h * 0.17f
                val x = x0 + (x1 - x0) * e; val y = y0 + (y1 - y0) * e
                val len = lay.w * 0.26f
                val ux = (x1 - x0); val uy = (y1 - y0); val ul = kotlin.math.sqrt(ux * ux + uy * uy)
                val a = sin(e * PI.toFloat())
                drawLine(StarCream.copy(alpha = 0.85f * a), Offset(x, y), Offset(x - ux / ul * len, y - uy / ul * len), 5f * dp, StrokeCap.Round)
                drawLine(Color(0xFFFFD84A).copy(alpha = 0.55f * a), Offset(x, y - 5f * dp), Offset(x - ux / ul * len * 0.7f, y - uy / ul * len * 0.7f - 5f * dp), 3f * dp, StrokeCap.Round)
                drawLine(Color(0xFFFF9EC4).copy(alpha = 0.55f * a), Offset(x, y + 5f * dp), Offset(x - ux / ul * len * 0.55f, y - uy / ul * len * 0.55f + 5f * dp), 3f * dp, StrokeCap.Round)
                if (images.isNotEmpty()) crayonSprite(images[(cyc + k * 3) % images.size], x, y, 27f * dp, e * 300f, a)
            }
        }
    }

    // ---- la guirlande des meilleurs scores
    val gs = starSmooth((t - T_STRING) / 0.5f)
    if (gs > 0f) {
        drawText(label, topLeft = Offset((lay.gX0 + lay.gX1) / 2f - label.size.width / 2f, lay.gLabelCy - label.size.height / 2f), alpha = gs)
        val seg = 28
        val lim = (gs * seg).toInt()
        for (j in 0 until lim) {
            val s0 = j / seg.toFloat(); val s1 = (j + 1) / seg.toFloat()
            val x0 = lay.gX0 + (lay.gX1 - lay.gX0) * s0; val x1 = lay.gX0 + (lay.gX1 - lay.gX0) * s1
            drawLine(StarInk.copy(alpha = 0.55f), Offset(x0, lay.stringY(s0) + 1.5f * dp), Offset(x1, lay.stringY(s1) + 1.5f * dp), 4.2f * dp, StrokeCap.Round)
            drawLine(StarCream, Offset(x0, lay.stringY(s0)), Offset(x1, lay.stringY(s1)), 2.4f * dp, StrokeCap.Round)
        }
        for (i in 0 until GARLAND) {
            val has = i < entries
            val isMine = has && i == mine
            // chaque étoile s'accroche l'une après l'autre ; celle de la partie arrive en dernier, quand le score est compté
            val t0 = if (isMine) max(anim.tEnd + 0.10f, T_STRING + 0.3f) else T_STRING + 0.22f + 0.09f * i
            val a = ((t - t0) / 0.38f).coerceIn(0f, 1f)
            if (a <= 0f) continue
            val s = (i + 0.5f) / GARLAND
            val px = lay.gX(i); val py = lay.stringY(s)
            val size = lay.gSize(i) * (if (isMine) 1.10f else 1f)
            val thread = lay.gThread(i)
            // balancement de pendule ; un toucher (ou l'arrivée) lui donne un élan qui s'amortit
            val sw = t - anim.swing[i]
            val push = if (sw in 0f..3f) 22f * exp(-1.6f * sw) * sin(sw * 9f) else 0f
            val arrive = (1f - a) * 26f * (if (i % 2 == 0) 1f else -1f)
            val ang = sin(t * 1.5f + i * 1.3f) * (if (isMine) 6.5f else 3.2f) + push + arrive
            val pop = starBackOut(a)
            withTransform({ rotate(ang, Offset(px, py)) }) {
                drawLine(StarCream.copy(alpha = min(1f, a * 2f)), Offset(px, py), Offset(px, py + thread + size * 0.12f), 1.8f * dp, StrokeCap.Round)
                val cy = py + thread + size * 0.5f
                if (!has) {
                    sp.garlandEmpty?.let { crayonSprite(it, px, cy, size * pop, 0f, 0.75f * a) }
                } else {
                    if (isMine) {
                        // halo qui bat : « c'est toi »
                        val pulse = 0.5f + 0.5f * sin(t * 4.2f)
                        sp.halo?.let { crayonSprite(it, px, cy, size * (1.56f + 0.20f * pulse), 0f, 0.62f + 0.25f * pulse) }
                    }
                    sp.garland[i]?.let { crayonSprite(it, px, cy, size * pop, 0f, 1f) }
                    crayonNumber(digits0, scoreOf(i), px, cy + size * 0.045f, size * 0.41f * pop, size * 0.60f * pop, a)
                    val d = dates.getOrNull(i)
                    if (d != null && a >= 1f) {
                        val tw = d.size.width.toFloat(); val th = d.size.height.toFloat()
                        val ty = py + thread + size + 2f * dp
                        drawRoundRect(StarInk.copy(alpha = 0.62f), Offset(px - tw / 2f - 5f * dp, ty), androidx.compose.ui.geometry.Size(tw + 10f * dp, th + 3f * dp),
                            androidx.compose.ui.geometry.CornerRadius(th * 0.55f, th * 0.55f))
                        drawText(d, topLeft = Offset(px - tw / 2f, ty + 1.5f * dp))
                    }
                }
            }
            if (isMine && a > 0f && a < 1f) {
                // éclats à l'accrochage
                for (k in 0 until 8) {
                    val an = k / 8f * 6.283f
                    crayonTwinkle(px + cos(an) * size * (0.5f + 0.7f * a), py + thread + size * 0.5f + sin(an) * size * (0.5f + 0.7f * a), 5f * dp * (1f - a) + dp, StarCream, 1f - a)
                }
            }
        }
    }

    // ---- la grande étoile
    val sa = ((t - T_STAR) / 0.5f).coerceIn(0f, 1f)
    if (sa > 0f) {
        val frac = if (anim.n == 0) 1f else anim.landed / anim.n.toFloat()
        val grow = if (anim.zero) 0.80f else 0.76f + 0.24f * (if (anim.stamped) 1f else frac)
        val punch = 1f + 0.075f * exp(-9f * (t - anim.lastLand).coerceAtLeast(0f))
        val stamp = if (after > 0f) 1f + 0.20f * exp(-4.2f * after) * cos(after * 15f) else 1f
        val kd = t - anim.kick
        val kickS = if (kd in 0f..2f) 1f + 0.16f * exp(-4.5f * kd) * cos(kd * 17f) else 1f
        val sc = starBackOut(sa) * grow * punch * stamp * kickS
        val rock = if (anim.zero) sin(t * 1.1f) * 7f else sin(t * 1.25f) * 2.6f + (if (party) sin(after * 5.2f) * 3.2f else 0f)
        val bob = sin(t * 1.9f) * 3.5f * dp - (if (party) abs(sin(after * 5.2f)) * 10f * dp else 0f)
        val cx = lay.starCx; val cy = lay.starCy + bob
        val rays = sp.rays
        if (party && rays != null) {
            val ra = starSmooth(after / 0.5f)
            crayonSprite(rays, cx, cy, lay.starR * 4.3f * (0.9f + 0.1f * ra), after * 22f, ra)
        }
        val img = sp.bigStar[boil] ?: sp.bigStar[0]
        if (img != null) crayonSprite(img, cx, cy, lay.starR * 2.6f * sc, rock, min(1f, sa * 3f))
        if (anim.zero) {
            // elle dort : des petits « z » montent
            for (k in 0 until 3) {
                val u = ((t * 0.45f + k / 3f) % 1f)
                val zx = cx + lay.starR * (0.55f + 0.28f * u); val zy = cy - lay.starR * (0.35f + 0.75f * u)
                val zs = (5f + 7f * u) * dp; val za = sin(u * PI.toFloat()) * sa
                val c = StarCream.copy(alpha = za)
                drawLine(c, Offset(zx - zs, zy - zs), Offset(zx + zs, zy - zs), 2.6f * dp, StrokeCap.Round)
                drawLine(c, Offset(zx + zs, zy - zs), Offset(zx - zs, zy + zs), 2.6f * dp, StrokeCap.Round)
                drawLine(c, Offset(zx - zs, zy + zs), Offset(zx + zs, zy + zs), 2.6f * dp, StrokeCap.Round)
            }
        } else {
            withTransform({ rotate(rock, Offset(cx, cy)) }) {
                crayonNumber(if (sp.digitSets > 1 && boil % 2 == 1) sp.digits[1] else digits0, anim.shown(), cx, cy + lay.starR * 0.10f * sc, lay.starR * 0.80f * sc, lay.starR * 1.08f * sc, min(1f, sa * 2f))
            }
        }
        // sous l'étoile : nombre d'étoiles attrapées (ou le zéro de l'étoile endormie)
        val ta = starSmooth((t - T_STAR - 0.35f) / 0.3f)
        if (ta > 0f) {
            val hgt = lay.tagH
            val pops = if (anim.zero) 0 else if (anim.stamped || anim.n == 0) anim.pops else (anim.pops.toLong() * anim.landed / anim.n).toInt()
            val numW = hgt * 0.62f * (if (pops >= 100) 3 else if (pops >= 10) 2 else 1)
            val iconW = if (images.isEmpty()) 0f else hgt * 1.15f
            val totalW = iconW + numW + 22f * dp
            drawRoundRect(StarInk.copy(alpha = 0.55f * ta), Offset(lay.starCx - totalW / 2f, lay.tagCy - hgt * 0.62f), androidx.compose.ui.geometry.Size(totalW, hgt * 1.24f),
                androidx.compose.ui.geometry.CornerRadius(hgt * 0.62f, hgt * 0.62f))
            if (iconW > 0f) crayonSprite(images[0], lay.starCx - totalW / 2f + 9f * dp + iconW / 2f, lay.tagCy, iconW * 0.86f, sin(t * 2f) * 8f, ta)
            crayonNumber(digits0, pops, lay.starCx + (iconW) / 2f + 1f * dp, lay.tagCy, hgt * 0.95f, numW * 1.3f, ta)
        }
    }

    // ---- les étoiles attrapées tombent du ciel et se versent dans la grande
    if (images.isNotEmpty()) for (i in 0 until anim.n) {
        val u = (t - anim.rT0[i]) / FLY
        if (u <= 0f || u >= 1f) continue
        val e = u * u * (0.6f + 0.4f * u)
        val x0 = anim.rx[i] * lay.w; val y0 = -40f * dp
        val x2 = lay.starCx + cos(anim.rAim[i]) * lay.starR * 0.22f; val y2 = lay.starCy + sin(anim.rAim[i]) * lay.starR * 0.22f
        val x1 = (x0 + x2) / 2f + anim.rBend[i] * lay.w; val y1 = y0 + (y2 - y0) * 0.25f
        val o = 1f - e
        val x = o * o * x0 + 2f * o * e * x1 + e * e * x2
        val y = o * o * y0 + 2f * o * e * y1 + e * e * y2
        // traînée de craie derrière l'étoile
        val e0 = max(0f, e - 0.10f); val o0 = 1f - e0
        val xb = o0 * o0 * x0 + 2f * o0 * e0 * x1 + e0 * e0 * x2
        val yb = o0 * o0 * y0 + 2f * o0 * e0 * y1 + e0 * e0 * y2
        drawLine(StarCream.copy(alpha = 0.55f * (1f - u * 0.5f)), Offset(x, y), Offset(xb, yb), 4f * dp, StrokeCap.Round)
        val size = 31f * dp * anim.rSize[i] * (1f - 0.55f * starSmooth((u - 0.6f) / 0.4f))
        crayonSprite(images[anim.rImg[i] % images.size], x, y, size, anim.rSpin[i] * u, min(1f, u * 6f))
    }

    // ---- le score est compté : gerbe d'éclats autour de l'étoile
    if (after > 0f && after < 0.9f && !anim.zero) {
        val e = after / 0.9f
        val nRay = if (anim.record) 18 else 12
        for (k in 0 until nRay) {
            val an = k / nRay.toFloat() * 6.283f + 0.3f
            val r0 = lay.starR * (0.95f + 0.75f * starSmooth(e)); val r1 = r0 + lay.starR * 0.22f * (1f - e)
            drawLine((if (k % 2 == 0) StarCream else Color(0xFFFFD84A)).copy(alpha = 1f - e), Offset(lay.starCx + cos(an) * r0, lay.starCy + sin(an) * r0),
                Offset(lay.starCx + cos(an) * r1, lay.starCy + sin(an) * r1), 4.5f * dp, StrokeCap.Round)
        }
    }
    val kd = t - anim.kick
    if (kd in 0f..0.6f) {
        val e = kd / 0.6f
        for (k in 0 until 10) {
            val an = k / 10f * 6.283f
            val r = lay.starR * (0.8f + 0.7f * starSmooth(e))
            crayonTwinkle(lay.starCx + cos(an) * r, lay.starCy + sin(an) * r, (7f * (1f - e) + 1f) * dp, StarCream, 1f - e)
        }
    }

    // ---- record : petites étoiles qui pleuvent sans fin, comme des confettis
    if (party && images.isNotEmpty()) {
        for (k in 0 until 14) {
            val period = 2.6f + (k % 5) * 0.33f
            val ph = (after * 0.9f + k * 0.37f) / period
            val u = ph - ph.toInt()
            val x = lay.w * (((k * 61) % 100) / 100f) + sin(after * 1.7f + k) * 16f * dp
            val y = -30f * dp + (lay.h + 60f * dp) * u
            crayonSprite(images[(k * 5 + 1) % images.size], x, y, (13f + (k % 4) * 4f) * dp, after * (60f + k * 13f) * (if (k % 2 == 0) 1f else -1f), 0.90f * min(1f, after * 2f))
        }
    }

    // ---- le titre, tombé du ciel
    val ta = ((t - 0.02f) / 0.5f).coerceIn(0f, 1f)
    val timg = sp.title[boil] ?: sp.title[0]
    if (ta > 0f && timg != null) {
        val img = timg
        val drop = (1f - starBackOut(ta)) * -lay.h * 0.16f
        val hop = if (party) -abs(sin(after * 5.2f)) * 7f * dp else 0f
        val tilt = sin(t * 1.6f) * 1.6f + (1f - ta) * -7f
        crayonSprite(img, lay.titleCx, lay.titleCy + drop + hop, img.width.toFloat() * (if (party) 1f + 0.03f * sin(after * 5.2f) else 1f), tilt, min(1f, ta * 3f))
    }
}
