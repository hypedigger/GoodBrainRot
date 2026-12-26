package com.goodbrainrot.app.ui.school

import android.content.Context
import android.util.Log
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.QuizType
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.QuizRules
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.data.Stats
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.CorrectCelebration
import com.goodbrainrot.app.ui.LevelUpOverlay
import com.goodbrainrot.app.ui.QuizAnswer
import com.goodbrainrot.app.ui.QuizEndScreen
import com.goodbrainrot.app.ui.QuizItem
import com.goodbrainrot.app.ui.QuizPhotos
import com.goodbrainrot.app.ui.QuizQuestionCard
import com.goodbrainrot.app.ui.QuizScenery
import com.goodbrainrot.app.ui.QuizScorePill
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.QuizTrail
import com.goodbrainrot.app.ui.QuizInk
import com.goodbrainrot.app.ui.TRAIL_FIRST
import com.goodbrainrot.app.ui.TRAIL_LATER
import com.goodbrainrot.app.ui.TRAIL_TODO
import com.goodbrainrot.app.ui.WinFrame
import com.goodbrainrot.app.ui.quizPaper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

// ===========================================================================
// Ce que partagent les activités « lettres » et « nombres » : une série de questions qui se déroule comme un quiz (mêmes
// étoiles, mêmes pièces, même écran de fin, rien de punitif), avec une scène et des réponses propres à chaque activité.
// ===========================================================================

/** Attend la fin de la phrase en cours : au moins [min] ms, au plus [max]. */
internal suspend fun awaitVoice(min: Long, max: Long) {
    delay(min)
    var left = max - min
    while (left > 0 && Tts.isSpeaking) { delay(40); left -= 40 }
}

private const val ENTER_MS = 350L
private const val WRONG_MS = 1100L
private const val RIGHT_MS = 1500L
private const val FADE_EVERY_MS = 1500L
private const val HELP_AFTER = 2

/** Où en est la série. [cat] : catégorie des statistiques ; [choices] : réponses proposées (pour le barème des étoiles). */
@Stable
internal class Series(private val context: Context, private val scope: CoroutineScope, val total: Int, private val cat: String, private val choices: Int) {
    /** Change à chaque question, même quand la série recommence. */
    var round by mutableIntStateOf(0); private set
    var index by mutableIntStateOf(0); private set
    /** Numéro de la série : change quand on rejoue. */
    var serial by mutableIntStateOf(0); private set
    val answers = mutableStateListOf<QuizAnswer>()
    val tried = mutableStateListOf<String>()
    val faded = mutableStateListOf<String>()
    /** Autocollants gagnés pendant la série. */
    val won = ArrayList<QuizItem>()
    var solved by mutableStateOf(false); private set
    var busy by mutableStateOf(true); internal set
    var score by mutableIntStateOf(0); private set
    var earned = 0; private set
    var over by mutableStateOf(false); private set
    var party by mutableIntStateOf(0); private set
    var levelUp by mutableIntStateOf(0); private set
    var asks by mutableIntStateOf(0); private set
    /** Où faire partir la fête : la bonne réponse. */
    var target by mutableStateOf(Rect.Zero)
    val open get() = !busy && !solved && !over
    val stars get() = QuizRules.stars(Profiles.current().age, answers.count { it.firstTry }, answers.size, choices)

    /** Fin de série, avec ses étoiles : l'autocollant qu'elle gagne, s'il y en a un. */
    var finish: (Int) -> QuizItem? = { null }

    /** Pose la question ; fourni par l'activité. */
    var say: () -> Unit = {}
    fun ask() { asks++; say() }

    private fun gainXp(n: Int): Int {
        if (n <= 0) return 0
        val before = Profiles.level(Profiles.current().xp); Profiles.addXp(n)
        return Profiles.level(Profiles.current().xp).let { if (it > before) it else 0 }
    }

    /**
     * Bonne réponse à la question [id] ; [item] la représente sur l'écran de fin. [sticker] : elle vient de gagner cet
     * autocollant. [tell] : ce que l'appli dit ou montre avant de passer à la suite.
     * [cry] : l'animal trouvé, qui pousse son cri à la place de l'arpège s'il en a un.
     */
    fun right(id: String, item: QuizItem, sticker: QuizItem? = null, cry: com.goodbrainrot.app.data.Animal? = null, tell: suspend () -> Unit) {
        if (solved) return
        solved = true; busy = true
        val mistakes = tried.size
        val knew = id in Stats.learnedKeys(cat)
        if (mistakes == 0) Stats.recordAnswer(cat, id, true)
        val learned = !knew && id in Stats.learnedKeys(cat)
        if (sticker != null) won.add(sticker)
        answers.add(QuizAnswer(item, mistakes == 0, newlyLearned = learned || sticker != null))
        val points = Settings.quizPointsCorrect.intValue
        score += points
        val age = Profiles.current().age
        val last = index >= total - 1
        var coins = Rewards.answer(age, firstTry = mistakes == 0, newItem = learned || sticker != null)
        var up = gainXp(QuizRules.xp(mistakes, points))
        if (last) { finish(stars)?.let { won.add(it) }; coins += Rewards.finish(age, total); up = max(up, gainXp(QuizRules.bonusXp(stars, points))) }
        Settings.addCoins(coins); earned += coins
        party++
        Haptics.success(context)
        Tts.stop()
        if (cry != null && cry.key in com.goodbrainrot.app.data.animalsWithSound(context)) com.goodbrainrot.app.data.AnimalSoundPlayer.play(context, cry, sayNameAfter = false, speakIfMissing = false)
        else SoundEngine.playVictory()
        val now = round
        scope.launch {
            val start = System.currentTimeMillis()
            delay(550)
            tell()
            delay((RIGHT_MS - (System.currentTimeMillis() - start)).coerceAtLeast(300))
            if (now != round) return@launch
            if (up > 0) { levelUp = up; delay(2100); levelUp = 0 }
            if (now != round) return@launch
            if (last) over = true else { index++; next() }
        }
    }

    /** Mauvaise réponse [key] : l'appli dit doucement ce qui a été touché ([told]), puis repose la question. */
    fun wrong(id: String, key: String, told: String?) {
        busy = true
        score = max(0, score - Settings.quizPointsWrong.intValue)
        if (tried.isEmpty()) Stats.recordAnswer(cat, id, false)
        tried.add(key)
        Haptics.tap(context)
        val now = round
        scope.launch {
            delay(120)
            if (now != round) return@launch
            if (told != null) Tts.speak(told)
            awaitVoice(if (told != null) WRONG_MS - 120 else 500, 2800)
            if (now != round || solved) return@launch
            busy = false
            delay(450)
            if (now == round && open) ask()
        }
    }

    private fun next() { tried.clear(); faded.clear(); solved = false; busy = true; round++ }
    fun restart() { Tts.stop(); answers.clear(); won.clear(); score = 0; earned = 0; index = 0; levelUp = 0; serial++; QuizPhotos.forget(); next(); over = false }
}

@Composable
internal fun rememberSeries(total: Int, cat: String, choices: Int): Series {
    val context = LocalContext.current; val scope = rememberCoroutineScope()
    return remember { Series(context, scope, total, cat, choices) }
}

/**
 * L'écran d'une série : la question et la [stage] en haut (à gauche quand l'écran est couché), les [answers] dessous (à
 * droite). [stageShare] : place de la scène par rapport aux réponses, écran debout ; [side] : sa largeur, écran couché.
 */
@Composable
internal fun SeriesScreen(
    s: Series, decor: QuizType, endType: QuizType, albumPage: String, text: String, onBack: () -> Unit, onOpenReward: (String) -> Unit,
    stageShare: Float = 1f, side: Float = 0.42f, stage: (@Composable (Modifier) -> Unit)?, answers: @Composable (Modifier) -> Unit
) {
    DisposableEffect(Unit) { SoundEngine.warmJingles(); onDispose { com.goodbrainrot.app.data.AnimalSoundPlayer.stop(); Tts.stop(); QuizPhotos.forget() } }
    var resumed by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        var away = false
        val observer = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_PAUSE) away = true
            if (e == Lifecycle.Event.ON_RESUME && away) { away = false; resumed++ }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(s.round, s.over, resumed) {
        if (s.over || s.solved) return@LaunchedEffect
        delay(ENTER_MS)
        if (s.tried.isEmpty() && !s.solved) s.busy = false
        delay(150)
        if (s.open) s.ask()
    }

    QuizScenery(decor) {
        if (s.over) {
            QuizEndScreen(
                type = endType, answers = s.answers, stars = s.stars, score = s.score, earned = s.earned,
                onRestart = { s.restart() }, onBack = onBack, onOpenReward = onOpenReward, albumPage = albumPage, won = s.won
            )
            return@QuizScenery
        }
        var scoreAt by remember { mutableStateOf(Offset.Zero) }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val land = maxWidth > maxHeight; val sideWidth = (maxWidth * side).coerceAtLeast(236.dp)
            val unit = (72.dp * (minOf(maxWidth, maxHeight) / 400.dp)).coerceIn(58.dp, 112.dp)
            val trail = List(s.total) { i -> s.answers.getOrNull(i)?.let { if (it.firstTry) TRAIL_FIRST else TRAIL_LATER } ?: TRAIL_TODO }
            val pill: @Composable () -> Unit = {
                QuizScorePill(s.score, Modifier.onGloballyPositioned { val b = it.boundsInRoot(); scoreAt = Offset(b.left + b.height * 0.55f, b.center.y) })
            }
            // couché et sans scène : une carte haute, où une longue question tient toujours
            val tall = land && stage == null
            val question: @Composable (Modifier) -> Unit = { m ->
                QuizQuestionCard(text = text, byEar = true, pulse = s.asks, unit = unit * 0.92f, stacked = tall, tall = tall, modifier = m, onSpeak = { if (s.open) s.ask() })
            }
            if (land) {
                Row(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.width(sideWidth).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BackButton(onBack = onBack)
                            QuizTrail(trail, s.index, Modifier.weight(1f).height(22.dp))
                            pill()
                        }
                        if (tall) Spacer(Modifier.weight(1f))
                        question(Modifier.fillMaxWidth().padding(top = 4.dp))
                        if (tall) Spacer(Modifier.weight(1f))
                        if (stage != null) stage(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp, bottom = 4.dp))
                    }
                    answers(Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BackButton(onBack = onBack)
                        QuizTrail(trail, s.index, Modifier.weight(1f).widthIn(max = 620.dp).height(unit * 0.36f))
                        pill()
                    }
                    val wide = Modifier.padding(horizontal = 14.dp).widthIn(max = 700.dp).fillMaxWidth()
                    question(Modifier.padding(top = 6.dp).then(wide))
                    if (stage != null) stage(Modifier.weight(stageShare).padding(top = 12.dp).then(wide))
                    answers(Modifier.weight(1f).padding(top = 12.dp, bottom = 16.dp).then(wide))
                }
            }
        }
        CorrectCelebration(trigger = s.party, tile = s.target, scoreAt = scoreAt, modifier = Modifier.fillMaxSize())
        if (s.levelUp > 0) LevelUpOverlay(level = s.levelUp)
    }
}

/** Une tablette : les nombres, les pièces et les boutons grandissent avec elle. */
@Composable
internal fun bigScreen(): Boolean = LocalConfiguration.current.smallestScreenWidthDp >= 600

/** Nombre de colonnes et côté des cases qui remplissent le mieux [w] × [h] (en dp). [aspect] : largeur / hauteur d'une case. */
internal fun bestGrid(n: Int, w: Float, h: Float, gap: Float, aspect: Float = 1f, maxW: Float = 260f, minCols: Int = 1): Triple<Int, Float, Float> =
    (minCols.coerceAtMost(n)..n).map { c ->
        val rows = ceil(n / c.toFloat())
        val cw = minOf((w - gap * (c - 1)) / c, (h - gap * (rows - 1)) / rows * aspect, maxW).coerceAtLeast(1f)
        Triple(c, cw, cw / aspect)
    }.maxBy { it.second * (if (n % it.first == 0) 1f else 0.93f) }

/**
 * Les réponses possibles, sur des découpes de papier : la bonne bondit, une mauvaise pâlit en faisant « non », et après
 * deux erreurs les autres mauvaises s'effacent une à une. [content] dessine une réponse.
 */
@Composable
internal fun <T> Choices(
    s: Series, items: List<T>, keyOf: (T) -> String, target: String, modifier: Modifier, aspect: Float = 1f, maxTile: Dp = 220.dp, minCols: Int = 2,
    nameOf: (T) -> String = keyOf, onTap: (T) -> Unit, content: @Composable BoxScope.(T) -> Unit
) {
    // la réponse dans le journal (tests automatisés) : adb shell setprop log.tag.SchoolRound DEBUG
    LaunchedEffect(s.round) { if (Log.isLoggable("SchoolRound", Log.DEBUG)) Log.d("SchoolRound", "${s.round} $target") }
    LaunchedEffect(s.round, s.tried.size >= HELP_AFTER) {
        if (s.tried.size < HELP_AFTER) return@LaunchedEffect
        while (true) {
            delay(FADE_EVERY_MS)
            if (s.solved) return@LaunchedEffect
            s.faded.add(items.map(keyOf).filter { it != target && it !in s.tried && it !in s.faded }.randomOrNull() ?: return@LaunchedEffect)
        }
    }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val gap = 12.dp
        val (cols, w, h) = remember(items.size, maxWidth, maxHeight, aspect) { bestGrid(items.size, maxWidth.value, maxHeight.value, gap.value, aspect, maxTile.value, minCols) }
        Column(verticalArrangement = Arrangement.spacedBy(gap), horizontalAlignment = Alignment.CenterHorizontally) {
            items.chunked(cols).forEachIndexed { r, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap), modifier = Modifier.zIndex(if (s.solved && row.any { keyOf(it) == target }) 1f else 0f)) {
                    row.forEachIndexed { c, item ->
                        val k = keyOf(item)
                        key(s.round, k) {
                            ChoiceTile(s, k, nameOf(item), k == target, r * cols + c, Modifier.size(w.dp, h.dp), last = k == target && items.all { val o = keyOf(it); o == k || o in s.tried || o in s.faded }, onTap = { if (s.open) onTap(item) }) { content(item) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChoiceTile(s: Series, k: String, name: String, target: Boolean, index: Int, modifier: Modifier, last: Boolean, onTap: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    val tried = k in s.tried; val faded = k in s.faded; val solved = s.solved
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(40L * index); appear.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 340f)) }
    val scale by animateFloatAsState(
        when { solved -> if (target) 1.08f else 0.93f; tried -> 0.90f; pressed -> 0.95f; else -> 1f },
        if (solved && target) spring(dampingRatio = 0.36f, stiffness = 380f) else spring(dampingRatio = 0.6f, stiffness = 380f), label = "choice"
    )
    val alpha by animateFloatAsState(when { target -> 1f; faded -> 0.10f; solved || tried -> 0.42f; else -> 1f }, tween(if (faded) 900 else 350), label = "choiceAlpha")
    val shake = remember { Animatable(0f) }
    LaunchedEffect(tried) { if (tried) for (a in listOf(5f, -4f, 2.5f, 0f)) shake.animateTo(a, tween(95, easing = FastOutSlowInEasing)) }
    // seule encore possible : elle se fait remarquer
    val breathe = if (!last || solved || s.tried.isEmpty()) 1f else rememberInfiniteTransition(label = "last").animateFloat(
        1f, 1.07f, infiniteRepeatable(tween(520, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "last"
    ).value
    Box(
        modifier.zIndex(if (solved && target) 1f else 0f)
            .then(if (target) Modifier.onGloballyPositioned { s.target = it.boundsInRoot() } else Modifier)
            .graphicsLayer {
                val z = scale * breathe * (0.6f + 0.4f * appear.value)
                scaleX = z; scaleY = z; rotationZ = shake.value; this.alpha = alpha * (appear.value * 1.5f).coerceIn(0f, 1f)
            }
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, enabled = !faded && !tried, onClick = onTap)
            .semantics { contentDescription = name }
    ) {
        Box(Modifier.fillMaxSize().quizPaper(index * 7 + 3, 22.dp).padding(5.dp).clip(RoundedCornerShape(17.dp)).background(ChoiceTints[index % ChoiceTints.size]), contentAlignment = Alignment.Center, content = content)
        if (solved && target) WinFrame(Modifier.fillMaxSize(), corner = 22.dp)
    }
}

internal val ChoiceTints = listOf(Color(0xFFFFE0E7), Color(0xFFFFEBD2), Color(0xFFFFF6C9), Color(0xFFDDF6E5), Color(0xFFD9F3F3), Color(0xFFDFECFF), Color(0xFFEBE1FC), Color(0xFFFFE3F1))

// ---------------------------------------------------------------------------
// Boutons et pictogrammes
// ---------------------------------------------------------------------------

/** Gros bouton de papier : [primary] vert et brillant, sinon blanc. [label] vide : le pictogramme seul ([name] pour les lecteurs d'écran). */
@Composable
internal fun PaperButton(name: String, label: String, primary: Boolean, modifier: Modifier, icon: DrawScope.(Color) -> Unit, iconAfter: Boolean = false, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.92f else 1f, spring(dampingRatio = 0.42f, stiffness = 520f), label = "paperButton")
    val pill = RoundedCornerShape(50)
    BoxWithConstraints(
        modifier.graphicsLayer { scaleX = press; scaleY = press }
            .shadow(6.dp, pill, clip = false, ambientColor = Color(0x553C2814), spotColor = Color(0x663C2814)).clip(pill)
            .background(Brush.verticalGradient(if (primary) listOf(Color(0xFF7BE3A0), Color(0xFF35B56A)) else listOf(Color.White, Color(0xFFF1EAF5))))
            .border(if (primary) 3.dp else 2.dp, if (primary) Color.White else Color(0xFFD9CFE3), pill)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClickLabel = name, onClick = onClick)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center
    ) {
        val ink = if (primary) Color.White else QuizInk
        val side = maxHeight * 0.40f
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.padding(horizontal = 14.dp)) {
            if (!iconAfter) Canvas(Modifier.size(side)) { icon(ink) }
            if (label.isNotEmpty()) QuizText(label, maxSp = if (primary) 23f else 18f, color = ink, modifier = Modifier.weight(1f, fill = false))
            if (iconAfter) Canvas(Modifier.size(side)) { icon(ink) }
        }
    }
}

/** Une pointe vers la droite : la suite. */
internal fun DrawScope.nextArrow(color: Color) {
    val w = size.minDimension
    drawPath(Path().apply { moveTo(w * 0.34f, w * 0.12f); lineTo(w * 0.74f, w * 0.5f); lineTo(w * 0.34f, w * 0.88f) }, color, style = Stroke(w * 0.19f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** Une flèche qui tourne : on recommence. */
internal fun DrawScope.againArrow(color: Color) {
    val r = size.minDimension / 2f; val sw = r * 0.32f; val ra = r - sw * 0.8f
    drawArc(color, -20f, 285f, false, Offset(center.x - ra, center.y - ra), androidx.compose.ui.geometry.Size(2f * ra, 2f * ra), style = Stroke(sw, cap = StrokeCap.Round))
    val a = -20f * PI.toFloat() / 180f
    val tip = Offset(center.x + ra * cos(a), center.y + ra * sin(a))
    drawPath(Path().apply { moveTo(tip.x + r * 0.12f, tip.y - r * 0.62f); lineTo(tip.x + r * 0.30f, tip.y + r * 0.26f); lineTo(tip.x - r * 0.58f, tip.y + r * 0.10f); close() }, color)
}

/** Une coche : c'est prêt. */
internal fun DrawScope.checkMark(color: Color) {
    val w = size.minDimension
    drawPath(Path().apply { moveTo(w * 0.12f, w * 0.54f); lineTo(w * 0.40f, w * 0.82f); lineTo(w * 0.90f, w * 0.20f) }, color, style = Stroke(w * 0.19f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
