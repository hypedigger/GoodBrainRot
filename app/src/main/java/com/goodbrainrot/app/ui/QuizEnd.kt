package com.goodbrainrot.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.QuizType
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.AnimalSoundPlayer
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.ui.fx.Party
import com.goodbrainrot.app.ui.fx.partyKeep
import com.goodbrainrot.app.ui.fx.partyStage
import com.goodbrainrot.app.ui.mascot.CheerMascot
import com.goodbrainrot.app.ui.mascot.Mascot
import com.goodbrainrot.app.ui.mascot.MascotLines
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// ===========================================================================
// Fin d'une série de quiz. Le décor du quiz reste là, sans voile : un titre en lettres de papier découpé, une à trois
// étoiles qui se posent l'une après l'autre, puis l'album de la série (les images revues ou apprises aujourd'hui,
// à toucher pour les réentendre), et deux boutons.
// ===========================================================================

private val LetterPaper = listOf(
    Color(0xFFFF6B8B), Color(0xFFFF9A3D), Color(0xFFFFC421), Color(0xFF3FCB7C), Color(0xFF2FBDB4), Color(0xFF4A97F5), Color(0xFFA06BF0)
)
private const val T_STARS = 650L      // la première étoile se pose
private const val STAR_EVERY = 430L

/** Les images de l'album : d'abord ce qui vient d'être acquis, puis les réussites du premier coup, puis le reste. */
internal fun albumOf(answers: List<QuizAnswer>): List<QuizAnswer> =
    answers.groupBy { it.item.id }.values
        .map { same -> same.firstOrNull { it.newlyLearned } ?: same.firstOrNull { it.firstTry } ?: same.first() }
        .sortedBy { when { it.newlyLearned -> 0; it.firstTry -> 1; else -> 2 } }

@Composable
internal fun QuizEndScreen(
    type: QuizType, answers: List<QuizAnswer>, stars: Int, score: Int, earned: Int, onRestart: () -> Unit, onBack: () -> Unit, onOpenReward: (String) -> Unit,
    albumPage: String = albumPageOf(type), won: List<QuizItem>? = null    // activités qui tiennent leurs propres autocollants (lettres, nombres)
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val album = remember { albumOf(answers) }
    val first = remember { answers.count { it.firstTry } }
    val title = stringResource(when (stars) { 3 -> R.string.quiz_end_three_stars; 2 -> R.string.quiz_end_two_stars; else -> R.string.quiz_end_one_star })
    val caption = stringResource(R.string.quiz_end_first_try, first, answers.size)
    // ce que ces pièces viennent de rendre possible, et les autocollants gagnés pendant la série
    val goal = remember { Settings.coins.intValue.let { now -> Rewards.justWithinReach(shopGoals(), now - earned, now) } }
    val fresh = won ?: remember {
        val won = withSticker(context, type, album.filter { it.newlyLearned }.map { it.item.id })
        album.map { it.item }.filter { it.id in won }
    }
    val party = remember { RewardParty(earned, goal, fresh, when (stars) { 3 -> Party.BIG; 2 -> Party.MEDIUM; else -> Party.SMALL }) }
    RunRewardParty(party, T_STARS + STAR_EVERY * stars + 250L)
    var landed by remember { mutableIntStateOf(0) }           // étoiles déjà posées
    LaunchedEffect(Unit) {
        delay(T_STARS)
        for (k in 1..stars) {
            landed = k
            SoundEngine.playXylo(listOf(1046.5, 1318.5, 1568.0)[k - 1], 700, 0.75f)
            Haptics.tap(context)
            delay(STAR_EVERY)
        }
        if (stars == 3) { SoundEngine.playFanfare(); Haptics.success(context) } else SoundEngine.playMagic()
    }
    // réécouter une image de l'album : le cri ou l'instrument d'abord, s'il en faut un, puis le nom
    val telling = remember { arrayOfNulls<Job>(1) }          // le nom d'un instrument attend la fin de son air
    fun hear(item: QuizItem) {
        telling[0]?.cancel()
        AnimalSoundPlayer.stop(); EarInstrumentPlayer.stop(); Tts.stop()
        val cry = item.animal?.takeIf { type == QuizType.SOUND || type == QuizType.MAMA }
        when {
            cry != null -> AnimalSoundPlayer.play(context, cry, sayNameAfter = true)
            type == QuizType.INSTRUMENT -> telling[0] = scope.launch { EarInstrumentPlayer.play(context, item.id.removePrefix("in_")); delay(1900); Tts.speak(item.spoken) }
            else -> Tts.speak(item.spoken)
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight
        val short = !land && maxHeight < 660.dp     // petit téléphone debout : le titre monte à côté du bouton retour, les étoiles laissent de la place aux images
        val unit = (72.dp * (minOf(maxWidth, maxHeight) / 400.dp)).coerceIn(56.dp, 112.dp)
        if (stars == 3) PaperRain(Modifier.fillMaxSize())

        val summary: @Composable () -> Unit = {
            Row(
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.menuGlass(20.dp).padding(horizontal = 16.dp, vertical = 7.dp)
            ) {
                Column(Modifier.weight(1f, fill = false), horizontalAlignment = Alignment.CenterHorizontally) {
                    val trail = answers.map { if (it.fast) TRAIL_FAST else if (it.firstTry) TRAIL_FIRST else TRAIL_LATER }
                    QuizTrail(trail, answers.size, Modifier.widthIn(max = (22 * answers.size).coerceAtMost(230).dp).fillMaxWidth().height(22.dp))
                    QuizText(caption, maxSp = 15f, minSp = 8f, maxLines = if (land) 2 else 1, weight = FontWeight.Bold, modifier = Modifier.padding(top = 2.dp).widthIn(max = 260.dp))
                }
                Box(Modifier.width(2.dp).height(34.dp).background(Color(0x333D3550)))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Canvas(Modifier.size(24.dp)) { quizStar(center, size.minDimension * 0.44f, true) }
                    QuizText("$score", maxSp = 24f)
                }
            }
        }
        val buttons: @Composable (Modifier) -> Unit = { m ->
            Row(m, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                EndButton(stringResource(R.string.back), primary = false, appearAt = 1500L, modifier = Modifier.weight(0.40f).height(unit * 0.86f), onClick = onBack)
                EndButton(stringResource(R.string.replay), primary = true, appearAt = 1350L, modifier = Modifier.weight(0.60f).height(unit * 0.94f), onClick = onRestart)
            }
        }

        val rewards: @Composable (Modifier) -> Unit = { m ->
            RewardStrip(
                party, modifier = m, height = (unit * 0.88f).coerceIn(52.dp, 84.dp),
                onGoal = { onOpenReward(it.route) }, onAlbum = { onOpenReward(Routes.album(albumPage)) }
            )
        }

        // la mascotte fête la série à côté des étoiles
        val mascot: @Composable (Dp) -> Unit = { s ->
            CheerMascot(
                s, when (stars) { 3 -> Mascot.Act.CHEER; 2 -> Mascot.Act.CLAP; else -> Mascot.Act.WAVE },
                when (stars) { 3 -> MascotLines.STARS_3; 2 -> MascotLines.STARS_2; else -> MascotLines.STARS_1 },
                at = T_STARS + STAR_EVERY * stars, sayAt = T_STARS + STAR_EVERY * stars + (if (stars == 3) 1700L else 1000L)
            )
        }

        if (land) {
            Row(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.weight(0.42f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    PaperTitle(title, Modifier.fillMaxWidth().weight(0.26f).padding(start = 46.dp))
                    BoxWithConstraints(Modifier.fillMaxWidth().weight(0.50f)) {
                        val s = minOf(maxHeight * 0.96f, maxWidth * 0.32f)
                        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                            mascot(s)
                            BigStars(stars, landed, Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                    Box(Modifier.weight(0.24f), contentAlignment = Alignment.Center) { summary() }
                }
                Column(Modifier.weight(0.58f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Album(album, type, party.done, Modifier.weight(1f).fillMaxWidth().partyStage(), ::hear)
                    rewards(Modifier.fillMaxWidth())
                    buttons(Modifier.fillMaxWidth())
                }
            }
        } else {
            Column(
                Modifier.fillMaxSize().padding(horizontal = 14.dp).padding(top = if (short) 2.dp else 44.dp, bottom = if (short) 8.dp else 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (short) 6.dp else 10.dp)
            ) {
                PaperTitle(title, if (short) Modifier.fillMaxWidth().padding(start = 46.dp, end = 10.dp).height(unit * 0.85f) else Modifier.fillMaxWidth().height(unit * 1.05f))
                Row(Modifier.widthIn(max = 700.dp).fillMaxWidth().height(unit * (if (short) 1.3f else 1.75f)), verticalAlignment = Alignment.CenterVertically) {
                    mascot(unit * (if (short) 1.25f else 1.65f))
                    BigStars(stars, landed, Modifier.weight(1f).fillMaxHeight())
                }
                summary()
                rewards(Modifier.widthIn(max = 700.dp).fillMaxWidth())
                Album(album, type, party.done, Modifier.weight(1f).widthIn(max = 700.dp).fillMaxWidth().partyStage(), ::hear)
                buttons(Modifier.widthIn(max = 560.dp).fillMaxWidth())
            }
        }
        BackButton(onBack = onBack, modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp))
    }
}

// ---------------------------------------------------------------------------
// Titre et étoiles
// ---------------------------------------------------------------------------

/** Titre en lettres de papier découpé, chacune de sa couleur : elles tombent une à une, puis se balancent à peine. */
@Composable
internal fun PaperTitle(text: String, modifier: Modifier) {
    val t by rememberClock()
    BoxWithConstraints(modifier.clearAndSetSemantics { contentDescription = text }, contentAlignment = Alignment.Center) {
        val density = LocalDensity.current
        val units = text.sumOf { if (it == ' ' || it == '\u00A0') 0.32 else if (it in "!¡?.") 0.44 else if (it.isUpperCase()) 0.90 else 0.80 }.toFloat()
        val px = with(density) { minOf(maxWidth.toPx() / units, maxHeight.toPx() * 0.72f, 62.dp.toPx()) }
        val sp = with(density) { px.toSp() }
        val edge = remember(px) { TextStyle(drawStyle = Stroke(width = px * 0.36f, join = StrokeJoin.Round)) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            text.forEachIndexed { i, ch ->
                if (ch == ' ' || ch == '\u00A0') { Spacer(Modifier.width(with(density) { (px * 0.28f).toDp() })); return@forEachIndexed }
                Box(Modifier.padding(horizontal = with(density) { (px * 0.05f).toDp() }).graphicsLayer {
                    val a = ((t - 0.10f - i * 0.05f) / 0.40f).coerceIn(0f, 1f)
                    val u = a - 1f; val back = 1f + 2.7f * u * u * u + 1.7f * u * u
                    scaleX = back; scaleY = back; alpha = (a * 3f).coerceAtMost(1f)
                    translationY = (1f - a) * -px * 1.1f + sin(t * 2f - i * 0.6f) * px * 0.035f
                    rotationZ = (if (i % 2 == 0) -4f else 3.5f) + sin(t * 1.7f - i * 0.5f) * 2f
                }) {
                    val c = ch.toString()
                    val ink = LetterPaper[i % LetterPaper.size]
                    Text(c, color = Color(0x4D3C2814), fontFamily = QuizFont, fontWeight = FontWeight.Black, fontSize = sp, lineHeight = sp, maxLines = 1, softWrap = false, style = edge, modifier = Modifier.offset(y = 3.dp))
                    Text(c, color = QuizPaper, fontFamily = QuizFont, fontWeight = FontWeight.Black, fontSize = sp, lineHeight = sp, maxLines = 1, softWrap = false, style = edge)
                    Text(c, color = ink, fontFamily = QuizFont, fontWeight = FontWeight.Black, fontSize = sp, lineHeight = sp, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

/** Secondes écoulées depuis l'arrivée de l'écran (lues seulement au dessin). */
@Composable
private fun rememberClock(): androidx.compose.runtime.MutableFloatState {
    val time = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val t0 = withFrameNanos { it }
        while (true) withFrameNanos { time.floatValue = (it - t0) / 1e9f }
    }
    return time
}

/** Trois grandes étoiles en arc : les gagnées se posent en rebondissant, les autres restent des places à prendre. */
@Composable
internal fun BigStars(stars: Int, landed: Int, modifier: Modifier) {
    // (déjà posées quand on tourne le téléphone : elles restent là)
    val pops = remember { List(3) { Animatable(if (it < landed - 1) 1f else 0f) } }
    val rings = remember { List(3) { Animatable(1f) } }
    // (une animation par étoile : la suivante ne coupe jamais celle d'avant)
    for (k in 0 until 3) LaunchedEffect(landed > k) {
        if (landed <= k || pops[k].value >= 1f) return@LaunchedEffect
        launch { rings[k].snapTo(0f); rings[k].animateTo(1f, tween(620, easing = FastOutSlowInEasing)) }
        pops[k].animateTo(1f, spring(dampingRatio = 0.38f, stiffness = 260f))
    }
    val t by rememberClock()
    val label = "$stars / 3"
    Canvas(modifier.clearAndSetSemantics { contentDescription = label }) {
        val r = minOf(size.height * 0.40f, size.width / 6.6f)
        for (k in listOf(0, 2, 1)) {
            val big = if (k == 1) 1.22f else 0.94f
            val c = Offset(center.x + (k - 1) * r * 2.12f, center.y + (if (k == 1) -r * 0.02f else r * 0.26f))
            val rr = r * big
            val tilt = (k - 1) * 9f
            // la place : une étoile de papier pâle
            rotate(tilt, c) {
                val path = goldStar(c, rr * 0.92f)
                drawPath(path, Color(0x333C2814), style = Stroke(rr * 0.30f, join = StrokeJoin.Round))
                drawPath(path, QuizPaper, style = Stroke(rr * 0.24f, join = StrokeJoin.Round))
                drawPath(path, Color(0xFFE9E2EF))
            }
            if (k >= stars) continue
            val p = pops[k].value
            if (p > 0.01f) {
                val sway = sin(t * 1.8f + k) * 2.5f
                rotate(tilt + sway + (1f - p) * 70f, c) { scale(p, p, c) { goldenStar(c, rr * 0.92f) } }
            }
            val e = rings[k].value
            if (e < 1f) {
                for (j in 0 until 10) {
                    val a = j / 10f * 2f * PI.toFloat() + k
                    val d = rr * (0.9f + 0.75f * e)
                    drawSparkle(Offset(c.x + d * cos(a), c.y + d * sin(a)), rr * 0.17f * (1f - e), if (j % 2 == 0) Color.White else QuizGold)
                }
            }
        }
    }
}

private fun DrawScope.goldenStar(c: Offset, r: Float) {
    val path = goldStar(c, r)
    drawPath(path, QuizPaper, style = Stroke(r * 0.34f, join = StrokeJoin.Round))
    drawPath(path, Color(0xFFD98200), style = Stroke(r * 0.15f, join = StrokeJoin.Round))
    drawPath(path, Brush.verticalGradient(listOf(Color(0xFFFFEE9C), Color(0xFFFFC52E), Color(0xFFFFA31A)), startY = c.y - r, endY = c.y + r))
    // reflet en croissant et petit point : le brillant d'un autocollant
    drawArc(Color.White.copy(alpha = 0.8f), 195f, 62f, false, Offset(c.x - r * 0.40f, c.y - r * 0.42f), Size(r * 0.8f, r * 0.8f), style = Stroke(r * 0.085f, cap = StrokeCap.Round))
    drawCircle(Color.White.copy(alpha = 0.8f), r * 0.045f, Offset(c.x + r * 0.06f, c.y - r * 0.44f))
}

// ---------------------------------------------------------------------------
// L'album de la série
// ---------------------------------------------------------------------------

@Composable
private fun Album(album: List<QuizAnswer>, type: QuizType, on: Boolean, modifier: Modifier, onHear: (QuizItem) -> Unit) {
    Column(
        modifier.quizPaper(21, 28.dp, color = Color(0xF2FFFDF6)).padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        QuizText(stringResource(R.string.quiz_end_tap_to_hear), maxSp = 16f, weight = FontWeight.Bold, modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp))
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val gap = 7.dp
            val aspect = if (named(type)) 0.80f else 1f        // l'image carrée, et son nom dessous s'il en faut un
            val all = remember(maxWidth, maxHeight) { fitGrid(album.size, maxWidth.value, maxHeight.value, gap.value, aspect, 150f, 1) }
            // pas la place de tout montrer lisiblement (petit écran, longue série) : les premières images seulement
            val shown = remember(maxWidth, maxHeight) {
                var n = album.size; var f = all
                while (n > 3 && f.w < 56f) { n--; f = fitGrid(n, maxWidth.value, maxHeight.value, gap.value, aspect, 150f, 1) }
                n to f
            }
            val (n, fit) = shown
            Column(verticalArrangement = Arrangement.spacedBy(gap), horizontalAlignment = Alignment.CenterHorizontally) {
                album.take(n).chunked(fit.cols).forEachIndexed { r, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        row.forEachIndexed { c, a -> AlbumPicture(a, r * fit.cols + c, type, on, Modifier.size(fit.w.dp, fit.h.dp)) { onHear(a.item) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumPicture(answer: QuizAnswer, index: Int, type: QuizType, on: Boolean, modifier: Modifier, onHear: () -> Unit) {
    val scope = rememberCoroutineScope()
    val hop = remember { Animatable(0f) }
    val appear = remember { Animatable(0f) }
    var poke by remember { mutableIntStateOf(0) }
    // (les images prennent la place du coffre, une fois les pièces dans la bourse)
    LaunchedEffect(on) { if (on) { delay(55L * index); appear.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 300f)) } }
    Column(
        modifier
            .graphicsLayer {
                val s = appear.value * (1f + 0.10f * hop.value)
                scaleX = s; scaleY = s; alpha = appear.value.coerceIn(0f, 1f)
                rotationZ = (if (index % 2 == 0) -1.4f else 1.4f) + hop.value * (if (index % 2 == 0) 7f else -7f)
            }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button) {
                poke++
                scope.launch { hop.animateTo(1f, tween(110)); hop.animateTo(0f, spring(dampingRatio = 0.35f, stiffness = 420f)) }
                onHear()
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.weight(1f).aspectRatio(1f)) {
            Box(Modifier.fillMaxSize().quizPaper(index * 5 + 2, 15.dp, lift = 3.dp).padding(4.dp).clip(RoundedCornerShape(11.dp)).background(tileTint(answer.item, index))) {
                QuizTileContent(answer.item, Modifier.fillMaxSize(), poke = poke)
            }
            // l'étoile de ce qui a été trouvé du premier coup ; acquis pour de bon aujourd'hui : elle est grande et brille
            if (answer.firstTry) Canvas(Modifier.align(Alignment.TopEnd).offset(x = 5.dp, y = (-5).dp).fillMaxSize(if (answer.newlyLearned) 0.42f else 0.30f)) {
                val r = size.minDimension * 0.40f
                quizStar(center, r, true)
                if (answer.newlyLearned) {
                    drawSparkle(Offset(center.x - r * 1.05f, center.y - r * 0.75f), r * 0.34f, Color.White)
                    drawSparkle(Offset(center.x + r * 0.95f, center.y + r * 0.95f), r * 0.28f, Color.White)
                }
            }
        }
        if (named(type)) QuizText(answer.item.spoken, maxSp = 13f, minSp = 7f, weight = FontWeight.Bold, modifier = Modifier.padding(top = 2.dp).fillMaxWidth())
    }
}

// ---------------------------------------------------------------------------
// Boutons et confettis
// ---------------------------------------------------------------------------

internal enum class EndIcon { BACK, REPLAY, NEXT, BIN }

/** Bouton de papier : le choix principal, vert et brillant ; l'autre, en papier blanc. */
@Composable
internal fun EndButton(label: String, primary: Boolean, appearAt: Long, modifier: Modifier, sign: EndIcon = if (primary) EndIcon.REPLAY else EndIcon.BACK, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.92f else 1f, spring(dampingRatio = 0.42f, stiffness = 520f), label = "endPress")
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(appearAt); appear.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 300f)) }
    val pill = RoundedCornerShape(50)
    BoxWithConstraints(
        modifier
            .partyKeep()
            .graphicsLayer { val s = press * appear.value; scaleX = s; scaleY = s; alpha = appear.value.coerceIn(0f, 1f) }
            .shadow(6.dp, pill, clip = false, ambientColor = Color(0x553C2814), spotColor = Color(0x663C2814))
            .clip(pill)
            .background(if (primary) Brush.verticalGradient(listOf(Color(0xFF7BE3A0), Color(0xFF35B56A))) else Brush.verticalGradient(listOf(Color.White, Color(0xFFF1EAF5))))
            .border(if (primary) 3.dp else 2.dp, if (primary) Color.White else Color(0xFFD9CFE3), pill)
            .clickable(interactionSource = interaction, indication = null, enabled = appear.value > 0.5f, role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        val ink = if (primary) Color.White else QuizInk
        val tight = maxWidth < 180.dp     // (bouton étroit : la place va au texte, qui ne doit jamais être coupé)
        val icon: Dp = maxHeight * (if (tight) 0.34f else 0.38f)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (tight) 6.dp else 9.dp), modifier = Modifier.padding(horizontal = if (tight) 11.dp else 16.dp)) {
            Canvas(Modifier.size(icon)) { when (sign) { EndIcon.REPLAY -> replayArrow(ink); EndIcon.BACK -> backArrow(ink); EndIcon.BIN -> binIcon(ink); EndIcon.NEXT -> scale(-1f, 1f, center) { backArrow(ink) } } }
            QuizText(label, maxSp = if (primary) 23f else 19f, minSp = if (tight) 8f else 10f, color = ink, modifier = Modifier.weight(1f, fill = false))
        }
    }
}

private fun DrawScope.replayArrow(color: Color) {
    val r = size.minDimension / 2f; val sw = r * 0.32f; val ra = r - sw * 0.8f
    drawArc(color, -20f, 285f, false, Offset(center.x - ra, center.y - ra), Size(2f * ra, 2f * ra), style = Stroke(sw, cap = StrokeCap.Round))
    val a = -20f * PI.toFloat() / 180f
    val tip = Offset(center.x + ra * cos(a), center.y + ra * sin(a))
    drawPath(Path().apply {
        moveTo(tip.x + r * 0.12f, tip.y - r * 0.62f); lineTo(tip.x + r * 0.30f, tip.y + r * 0.26f); lineTo(tip.x - r * 0.58f, tip.y + r * 0.10f); close()
    }, color)
}

private fun DrawScope.backArrow(color: Color) {
    val w = size.minDimension
    drawPath(Path().apply { moveTo(w * 0.62f, w * 0.14f); lineTo(w * 0.28f, w * 0.5f); lineTo(w * 0.62f, w * 0.86f) }, color, style = Stroke(w * 0.17f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** Une corbeille. */
internal fun DrawScope.binIcon(c: Color) { val w = size.minDimension; val o = Offset((size.width - w) / 2f, (size.height - w) / 2f); val s = Stroke(w * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round); fun p(x: Float, y: Float) = Offset(o.x + x * w, o.y + y * w)
    drawLine(c, p(0.14f, 0.26f), p(0.86f, 0.26f), w * 0.09f, StrokeCap.Round); drawPath(Path().apply { moveTo(p(0.38f, 0.24f).x, p(0f, 0.24f).y); lineTo(p(0.40f, 0f).x, p(0f, 0.12f).y); lineTo(p(0.60f, 0f).x, p(0f, 0.12f).y); lineTo(p(0.62f, 0f).x, p(0f, 0.24f).y) }, c, style = s)
    drawPath(Path().apply { moveTo(p(0.23f, 0f).x, p(0f, 0.28f).y); lineTo(p(0.29f, 0f).x, p(0f, 0.90f).y); lineTo(p(0.71f, 0f).x, p(0f, 0.90f).y); lineTo(p(0.77f, 0f).x, p(0f, 0.28f).y) }, c, style = s); for (x in floatArrayOf(0.42f, 0.58f)) drawLine(c, p(x, 0.42f), p(x, 0.75f), w * 0.075f, StrokeCap.Round) }

private class Slip(val x: Float, val delay: Float, val speed: Float, val size: Float, val color: Color, val spin: Float, val sway: Float, val round: Boolean)

/** Trois étoiles : une pluie de petits papiers derrière l'album, qui s'arrête d'elle-même. */
@Composable
internal fun PaperRain(modifier: Modifier) {
    val slips = remember {
        val rnd = Random(77)
        List(70) {
            Slip(rnd.nextFloat(), rnd.nextFloat() * 3.2f, 0.26f + rnd.nextFloat() * 0.22f, 4f + rnd.nextFloat() * 5f, LetterPaper[rnd.nextInt(LetterPaper.size)],
                (rnd.nextFloat() - 0.5f) * 420f, rnd.nextFloat() * 6.28f, rnd.nextInt(3) == 0)
        }
    }
    val time = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        delay(T_STARS + 2 * STAR_EVERY)
        val t0 = withFrameNanos { it }
        while (time.floatValue < 8f) withFrameNanos { time.floatValue = (it - t0) / 1e9f }
    }
    Canvas(modifier) {
        val t = time.floatValue
        if (t <= 0f || t >= 8f) return@Canvas
        val u = 1.dp.toPx()
        for (s in slips) {
            val a = t - s.delay
            if (a <= 0f) continue
            val y = -20f * u + a * s.speed * size.height
            if (y > size.height + 20f * u) continue
            val x = s.x * size.width + sin(a * 2.2f + s.sway) * 18f * u
            val flip = cos(a * 5f + s.sway)
            withTransform({
                translate(x, y); rotate(a * s.spin, Offset.Zero); scale(1f, abs(flip).coerceAtLeast(0.15f), Offset.Zero)
            }) {
                val w = s.size * u
                if (s.round) drawCircle(s.color, w * 0.75f, Offset.Zero)
                else drawRoundRect(s.color, Offset(-w, -w * 0.55f), Size(w * 2f, w * 1.1f), CornerRadius(w * 0.25f, w * 0.25f))
            }
        }
    }
}
