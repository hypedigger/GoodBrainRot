package com.goodbrainrot.app.ui.jelly

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.res.ResourcesCompat
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.GameMusic
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.AgeBand
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.data.HighScores
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.GamePauseMenu
import com.goodbrainrot.app.ui.rememberGamePause
import com.goodbrainrot.app.ui.BigStars
import com.goodbrainrot.app.ui.DarkEdges
import com.goodbrainrot.app.ui.PaperTitle
import com.goodbrainrot.app.ui.PurseChip
import com.goodbrainrot.app.ui.QuizSpeaker
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.RewardParty
import com.goodbrainrot.app.ui.RewardStrip
import com.goodbrainrot.app.ui.RunRewardParty
import com.goodbrainrot.app.ui.fx.Party
import com.goodbrainrot.app.ui.fx.partyStage
import com.goodbrainrot.app.ui.Routes
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.quizStar
import com.goodbrainrot.app.ui.shopGoals
import com.goodbrainrot.app.ui.unbleed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

// ===========================================================================
// Animaux en gelée — l'écran : la vue 3D plein écran, et posés dessus le chemin, le bandeau de jeu et la fête de fin.
// Aucune vie, aucun compte à rebours : on finit toujours. Progression par enfant (ChildData), pièces par Rewards.
// ===========================================================================

/** Ce qu'un enfant a déjà réussi. */
internal object JellyProgress {
    private const val STARS = "jelly_stars"; private const val CHAIN = "jelly_chain"
    fun stars(): IntArray { val m = ChildData.map(STARS); return IntArray(JellyLevels.COUNT) { m["${it + 1}"]?.toIntOrNull() ?: 0 } }
    fun total(): Int = stars().sum()
    /** Le niveau à jouer : le premier jamais fini. */
    fun open(stars: IntArray): Int = min(stars.indexOfFirst { it == 0 }.let { if (it < 0) JellyLevels.COUNT else it + 1 }, JellyLevels.COUNT)
    fun keep(level: Int, got: Int) { val m = HashMap(ChildData.map(STARS)); m["$level"] = "$got"; ChildData.put(STARS to m) }
    var chain: Int get() = ChildData.int(CHAIN, 0); set(v) { ChildData.put(CHAIN to v) }
}

private class JellyResult(val level: Int, val stars: Int, val earned: Int, val before: Int, val score: Int, val chain: Int, val record: Boolean)

@Composable
fun JellyScreen(onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val band = remember { Profiles.current().age }
    val world = remember { JellyWorld() }
    val renderer = remember { JellyRenderer(world, runCatching { ResourcesCompat.getFont(context, R.font.rubik_black) }.getOrNull()) }
    val glView = remember { JellyModels.prewarm(); JellyGlView(context, renderer) }
    val sound = remember { JellySound(context, scope) }
    var mode by remember { mutableIntStateOf(JellyWorld.MAP) }
    var level by remember { mutableIntStateOf(1) }
    var stars by remember { mutableStateOf(JellyProgress.stars()) }
    var result by remember { mutableStateOf<JellyResult?>(null) }
    var intro by remember { mutableStateOf(false) }
    var goals by remember { mutableStateOf<List<JGoal>>(emptyList()) }
    var room by remember { mutableIntStateOf(0) }
    var par by remember { mutableIntStateOf(0) }
    var speak by remember { mutableIntStateOf(0) }
    val hand = remember { mutableStateOf<FloatArray?>(null) }

    DisposableEffect(glView) { onDispose { glView.onPause(); sound.close(); GameMusic.stop() } }
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(owner, glView) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            when (e) {
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> { glView.onPause(); sound.hush() }
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> glView.onResume()
                else -> {}
            }
        }
        owner.lifecycle.addObserver(obs); onDispose { owner.lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(Unit) { GameMusic.playRes(context, R.raw.gz_lofi) }

    fun toMap() {
        val s = JellyProgress.stars(); stars = s; mode = JellyWorld.MAP; result = null; sound.hush()
        synchronized(world) { world.toMap(s, JellyProgress.open(s), jump = true) }
    }
    fun aim() { sound.say(goals.flatMap { g -> listOf(context.getString(goalText(g))) + (if (g.type == JGoalType.ANIMAL || g.type == JGoalType.EGG) listOf("${g.count}") else emptyList()) }); speak++ }
    fun start(n: Int) {
        sound.hush(); if (n != level || mode != JellyWorld.PLAY) par = 0      // (« recommencer » : la référence du niveau reste bonne)
        level = n; result = null; mode = JellyWorld.PLAY
        synchronized(world) { world.startLevel(n, band, System.nanoTime()); goals = world.board!!.goals }
        intro = goals.isNotEmpty()
        if (goals.isNotEmpty()) aim()
    }
    fun finish(moves: Int, chain: Int, score: Int) {
        val before = Settings.coins.intValue
        if (level > 0) {
            val got = JellyLevels.stars(moves, if (par > 0) par else JellyLevels.par(JellyLevels.of(level), band)); val old = stars[level - 1]
            val earned = Rewards.jellyLevel(old == 0, got - old)
            if (got > old) JellyProgress.keep(level, got)
            Settings.addCoins(earned); result = JellyResult(level, got, earned, before, score, chain, false)
        } else {
            val earned = Rewards.jellyCalm(score); val best = HighScores.record(HighScores.Games.JELLY_CALM, score)
            if (earned > 0) Settings.addCoins(earned)
            result = JellyResult(0, 0, earned, before, score, chain, best)
        }
        if (chain > JellyProgress.chain) JellyProgress.chain = chain
        stars = JellyProgress.stars()
        val hero = goals.firstOrNull { it.type == JGoalType.ANIMAL }?.kind ?: (level * 5 + 4) % JKind.ANIMALS
        mode = JellyWorld.END; synchronized(world) { world.toEnd(hero, result!!.stars) }
    }
    // quitter le mode calme, c'est finir la partie (si l'on a joué)
    fun leave() {
        when (mode) {
            JellyWorld.MAP -> onBack()
            JellyWorld.PLAY -> { val b = world.board; if (level == 0 && b != null && b.score > 0) finish(b.moves, b.bestCombo, b.score) else toMap() }
            else -> toMap()
        }
    }
    BackHandler(enabled = mode != JellyWorld.MAP && mode != JellyWorld.PLAY) { leave() }
    val pause = rememberGamePause(mode == JellyWorld.PLAY)
    LaunchedEffect(pause.open) { if (pause.open) sound.quiet() }

    LaunchedEffect(Unit) { val s = stars; synchronized(world) { world.toMap(s, JellyProgress.open(s), jump = false) } }
    LaunchedEffect(level, mode) { if (mode == JellyWorld.PLAY && level > 0) par = withContext(Dispatchers.Default) { JellyLevels.par(JellyLevels.of(level), band) } }

    // ce que le monde vient de vivre : sons, voix, vibrations, fin de partie
    val cheers = listOf(stringResource(R.string.vroum_cheer1), stringResource(R.string.vroum_cheer2), stringResource(R.string.vroum_cheer3))
    LaunchedEffect(cheers) {
        val line = FloatArray(5); var taught = false
        while (true) {
            withFrameNanos { }
            while (true) {
                val e = world.events.poll() ?: break
                sound.play(e)
                when (e.type) {
                    JEvent.READY -> intro = false
                    JEvent.BURST -> if (e.a == 1) Haptics.tap(context)
                    JEvent.BLAST -> Haptics.success(context)
                    JEvent.COMBO -> if (e.a >= 4 && !sound.talking) sound.say(listOf(cheers[e.a % 3]))
                    // le compte se dit à voix haute, pour apprendre à compter avec le but
                    JEvent.COUNT -> if (level > 0 && !sound.talking) sound.say(listOf("${e.a}"))
                    JEvent.BORN -> if (!taught && level in 1..12) { taught = true; sound.say(listOf(context.getString(R.string.jelly_tap_power)), 500L) }
                    JEvent.WON -> { val b = world.board; if (mode == JellyWorld.PLAY && b != null) finish(e.a, e.b, b.score) }
                    JEvent.NODE -> start(e.a)
                    JEvent.CRY -> { sound.cry(e.a, 0.8f, 0L); val k = e.a; sound.say(listOf(context.getString(com.goodbrainrot.app.data.Animals.byKey(JELLY_KEYS[k])!!.nameRes)), 1150L) }
                }
            }
            if (room != world.room) room = world.room
            val show = mode == JellyWorld.PLAY && (level in 1..3 || band == AgeBand.AGE_3_4) && synchronized(world) { world.hintLine(line) }
            hand.value = if (show) line.copyOf() else null
        }
    }

    DarkEdges()
    Box(Modifier.bleed().fillMaxSize().background(Color(0xFF6A4A94))) {
        val density = LocalDensity.current; val dir = LocalLayoutDirection.current; val safe = WindowInsets.safeDrawing
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
            val il = safe.getLeft(density, dir).toFloat(); val it = safe.getTop(density).toFloat(); val ir = safe.getRight(density, dir).toFloat(); val ib = safe.getBottom(density).toFloat()
            remember(w, h, il, it, ir, ib) { JellyLayout(w, h, density.density, il, it, ir, ib).also { l -> synchronized(world) { world.relayout(l) } } }
        }
        AndroidView(factory = { glView.also { it.onResume() } }, modifier = Modifier.fillMaxSize())
        // un seul doigt joue ; une paume ou un deuxième doigt posé à côté ne dérange pas
        Box(Modifier.fillMaxSize().pointerInput(world) {
            awaitPointerEventScope {
                var id = -1L
                while (true) {
                    val ev = awaitPointerEvent()
                    for (c in ev.changes) {
                        val p = c.position
                        if (id < 0 && c.pressed && !c.previousPressed) { id = c.id.value; synchronized(world) { world.down(p.x, p.y) } }
                        else if (c.id.value == id) {
                            if (c.pressed) { if (c.position != c.previousPosition) synchronized(world) { world.move(p.x, p.y) } }
                            else { id = -1L; synchronized(world) { world.up(p.x, p.y) } }
                        }
                        c.consume()
                    }
                }
            }
        })
        HintHand(hand)
        BoxWithConstraints(Modifier.fillMaxSize().unbleed()) {
            val land = maxWidth > maxHeight; val big = (min(maxWidth.value, maxHeight.value) / 400f).coerceIn(0.85f, 1.6f)
            when (mode) {
                JellyWorld.MAP -> JellyMapUi(stars, JellyProgress.open(stars), room, land, big, onPlay = { start(it) }, onCalm = { start(0) }, onAlbum = { onOpenReward(Routes.album()) })
                JellyWorld.PLAY -> {
                    Box(Modifier.align(if (land) Alignment.TopStart else Alignment.TopCenter).padding(start = if (land) 58.dp else 0.dp, top = 10.dp)) {
                        Box(Modifier.menuGlass(14.dp).height(40.dp).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                            QuizText(if (level > 0) stringResource(R.string.jelly_level, level) else stringResource(R.string.jelly_calm), maxSp = 18f, modifier = Modifier.widthIn(max = if (land) 130.dp else 210.dp))
                        }
                    }
                    if (goals.isNotEmpty()) QuizSpeaker(44.dp, speak, Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 10.dp)) { aim() }
                    if (intro) IntroText(goals, land, big, Modifier.align(Alignment.Center))
                }
                else -> result?.let { r ->
                    JellyEnd(r, land, big, onNext = { if (r.level in 1 until JellyLevels.COUNT) start(r.level + 1) else toMap() }, onReplay = { start(r.level) }, onMap = { toMap() }, onOpenReward = onOpenReward)
                }
            }
            BackButton(onBack = { if (mode == JellyWorld.PLAY) pause.show() else leave() }, modifier = Modifier.align(Alignment.TopStart))
        }
        GamePauseMenu(pause, Color(0xFF7A3FA8), onRestart = { start(level) }, onQuit = { leave() })
    }
}

// ---------------------------------------------------------------------------
// En jeu
// ---------------------------------------------------------------------------

/** La consigne du niveau, écrite sous les animaux demandés pendant que la voix la dit. */
@Composable
private fun IntroText(goals: List<JGoal>, land: Boolean, big: Float, modifier: Modifier) {
    val pop = remember { Animatable(0f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 260f)) }
    Column(
        modifier.graphicsLayer { translationY = size.height * 0f + (if (land) 118f else 178f) * big * density; scaleX = pop.value; scaleY = pop.value; alpha = pop.value.coerceIn(0f, 1f) }
            .menuGlass(22.dp).padding(horizontal = 20.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) { for (g in goals) QuizText(stringResource(goalText(g)), maxSp = (if (goals.size > 2) 17f else 22f) * big, maxLines = 2, modifier = Modifier.widthIn(max = (if (land) 420 else 310).dp * big)) }
}

/** La main de verre qui montre le premier geste. */
@Composable
private fun HintHand(line: androidx.compose.runtime.State<FloatArray?>) {
    Canvas(Modifier.fillMaxSize()) {
        val l = line.value ?: return@Canvas
        val t = (l[4] % 1.5f) / 1.5f; val u = ((t - 0.15f) / 0.5f).coerceIn(0f, 1f); val e = u * u * (3f - 2f * u)
        val a = (min(t / 0.12f, (1f - t) / 0.2f)).coerceIn(0f, 1f); val s = 46.dp.toPx() * (1f + 0.12f * (1f - (t / 0.15f).coerceIn(0f, 1f)))
        val c = Offset(l[0] + (l[2] - l[0]) * e, l[1] + (l[3] - l[1]) * e)
        glove(Offset(c.x + s * 0.10f, c.y + s * 0.55f), s, a)
    }
}

/** Un gant blanc, l'index tendu vers le haut. */
private fun DrawScope.glove(c: Offset, s: Float, alpha: Float) {
    fun p(x: Float, y: Float) = Offset(c.x + x * s, c.y + y * s)
    val hand = Path().apply {
        moveTo(p(-0.13f, 0.05f).x, p(-0.13f, 0.05f).y)
        fun q(x1: Float, y1: Float, x: Float, y: Float) { val a = p(x1, y1); val b = p(x, y); quadraticTo(a.x, a.y, b.x, b.y) }
        q(-0.14f, -0.30f, -0.13f, -0.50f); q(-0.10f, -0.64f, 0.02f, -0.50f); q(0.04f, -0.30f, 0.04f, -0.12f)
        q(0.14f, -0.24f, 0.21f, -0.08f); q(0.31f, -0.17f, 0.37f, 0f); q(0.48f, -0.05f, 0.48f, 0.12f); q(0.50f, 0.50f, 0.24f, 0.64f); q(-0.05f, 0.72f, -0.20f, 0.48f); q(-0.32f, 0.32f, -0.42f, 0.18f); q(-0.40f, 0.02f, -0.26f, 0.08f); close()
    }
    rotate(-14f, c) {
        drawPath(hand, Color(0xFF4A2A6A), alpha * 0.9f, style = Stroke(s * 0.13f, join = StrokeJoin.Round))
        drawPath(hand, Brush.verticalGradient(listOf(Color.White, Color(0xFFE7DDF7)), startY = c.y - s * 0.6f, endY = c.y + s * 0.7f), alpha)
        for (x in listOf(0.05f, 0.22f)) drawLine(Color(0xFFB9A6D6), p(x, 0.02f), p(x + 0.01f, 0.16f), s * 0.035f, StrokeCap.Round, alpha = alpha)
    }
}

// ---------------------------------------------------------------------------
// Boutons
// ---------------------------------------------------------------------------

internal enum class JellyIcon { PLAY, REPLAY, PATH, MOON }

/** Bouton de gelée : brillant, il s'écrase sous le doigt. */
@Composable
internal fun JellyButton(label: String, icon: JellyIcon, primary: Boolean, modifier: Modifier, maxSp: Float = 23f, appearAt: Long = 0L, onClick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }; val pressed by touch.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 1f else 0f, spring(dampingRatio = 0.32f, stiffness = 420f), label = "jelly")
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(appearAt); appear.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 280f)) }
    val shape = RoundedCornerShape(50)
    val top = if (primary) Color(0xFFFF8FC0) else Color(0xFFB79CFF); val low = if (primary) Color(0xFFE9307F) else Color(0xFF7C55E0)
    BoxWithConstraints(
        modifier.graphicsLayer { scaleX = appear.value * (1f + 0.05f * press); scaleY = appear.value * (1f - 0.12f * press); alpha = appear.value.coerceIn(0f, 1f) }
            .shadow(8.dp, shape, clip = false, ambientColor = low, spotColor = low).clip(shape)
            .background(Brush.verticalGradient(0f to top, 0.55f to low, 1f to top)).border(2.dp, Color.White.copy(alpha = 0.55f), shape)
            .clickable(touch, null, role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        val side = maxHeight * 0.36f
        Canvas(Modifier.fillMaxSize()) {
            // la fenêtre de studio qui se reflète dans la gelée
            drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.75f), Color.White.copy(alpha = 0.06f)), startY = size.height * 0.08f, endY = size.height * 0.46f),
                Offset(size.height * 0.32f, size.height * 0.09f), Size(size.width - size.height * 0.64f, size.height * 0.34f), androidx.compose.ui.geometry.CornerRadius(size.height * 0.17f))
        }
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Canvas(Modifier.size(side)) { jellyIcon(icon) }
            // (les petits boutons passent sur deux lignes : « Modalità calma », « Спокойный режим »)
            QuizText(label, maxSp = maxSp, maxLines = if (primary) 1 else 2, color = Color.White, modifier = Modifier.weight(1f, fill = false))
        }
    }
}

private fun DrawScope.jellyIcon(i: JellyIcon) {
    val w = size.minDimension; val c = Color.White
    when (i) {
        JellyIcon.PLAY -> { val p = Path().apply { moveTo(w * 0.24f, w * 0.14f); lineTo(w * 0.88f, w * 0.5f); lineTo(w * 0.24f, w * 0.86f); close() }; drawPath(p, c); drawPath(p, c, style = Stroke(w * 0.14f, join = StrokeJoin.Round)) }
        JellyIcon.REPLAY -> {
            val r = w * 0.36f; drawArc(c, -20f, 285f, false, Offset(center.x - r, center.y - r), Size(2f * r, 2f * r), style = Stroke(w * 0.15f, cap = StrokeCap.Round))
            val a = -20f * PI.toFloat() / 180f; val t = Offset(center.x + r * kotlin.math.cos(a), center.y + r * sin(a))
            drawPath(Path().apply { moveTo(t.x + w * 0.06f, t.y - w * 0.30f); lineTo(t.x + w * 0.15f, t.y + w * 0.14f); lineTo(t.x - w * 0.29f, t.y + w * 0.05f); close() }, c)
        }
        JellyIcon.PATH -> { val pts = listOf(0.16f to 0.84f, 0.42f to 0.64f, 0.34f to 0.36f, 0.62f to 0.18f); for ((k, q) in pts.withIndex()) drawCircle(c, w * (0.13f - 0.012f * k), Offset(q.first * w, q.second * w)); drawCircle(c, w * 0.10f, Offset(w * 0.88f, w * 0.30f)) }
        JellyIcon.MOON -> { val m = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(w * 0.46f, w * 0.52f), w * 0.40f)) }; val h = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(w * 0.66f, w * 0.40f), w * 0.34f)) }
            drawPath(Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, m, h), c); quizStar(Offset(w * 0.76f, w * 0.30f), w * 0.15f, true) }
    }
}

// ---------------------------------------------------------------------------
// Le chemin
// ---------------------------------------------------------------------------

@Composable
private fun JellyMapUi(stars: IntArray, open: Int, room: Int, land: Boolean, big: Float, onPlay: (Int) -> Unit, onCalm: () -> Unit, onAlbum: () -> Unit) {
    val worlds = listOf(R.string.jelly_world_1, R.string.jelly_world_2, R.string.jelly_world_3, R.string.jelly_world_4, R.string.jelly_world_5, R.string.jelly_world_6)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val slim = maxWidth < 430.dp        // téléphone debout : le nom du jeu passe sur deux lignes plutôt que d'être coupé
        Row(Modifier.fillMaxWidth().padding(start = 58.dp, end = if (slim) 6.dp else 10.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (slim) 5.dp else 8.dp)) {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                Column(Modifier.menuGlass(16.dp).padding(horizontal = if (slim) 9.dp else 14.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    QuizText(stringResource(R.string.activity_jelly), maxSp = if (slim) 15f else 20f * big.coerceAtMost(1.3f), maxLines = if (slim) 2 else 1, modifier = Modifier.widthIn(max = 420.dp))
                    QuizText(stringResource(worlds[room.coerceIn(0, 5)]), maxSp = 13f * big.coerceAtMost(1.3f), weight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = if (slim) 2 else 1, color = Color(0xFF7A4FA8), modifier = Modifier.widthIn(max = 420.dp))
                }
            }
            Row(Modifier.menuGlass(16.dp).height(44.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Canvas(Modifier.size(24.dp)) { quizStar(center, size.minDimension * 0.46f, true) }
                QuizText("${stars.sum()}", maxSp = 18f)
            }
            PurseChip(height = 44.dp, onClick = onAlbum)
        }
        val h = 64.dp * big.coerceAtMost(1.4f)
        Row(
            Modifier.align(Alignment.BottomCenter).padding(horizontal = 16.dp, vertical = if (land) 10.dp else 18.dp).widthIn(max = 640.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            JellyButton(stringResource(R.string.jelly_calm), JellyIcon.MOON, primary = false, Modifier.weight(0.44f).height(h * 0.86f), maxSp = 17f * big.coerceAtMost(1.3f), appearAt = 250L, onClick = onCalm)
            JellyButton(stringResource(R.string.jelly_level, open), JellyIcon.PLAY, primary = true, Modifier.weight(0.56f).height(h), maxSp = 23f * big.coerceAtMost(1.3f), appearAt = 120L) { onPlay(open) }
        }
    }
}

// ---------------------------------------------------------------------------
// La fête de fin
// ---------------------------------------------------------------------------

@Composable
private fun JellyEnd(r: JellyResult, land: Boolean, big: Float, onNext: () -> Unit, onReplay: () -> Unit, onMap: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current
    val calm = r.level == 0
    val title = stringResource(if (calm) R.string.end_well_done else when (r.stars) { 3 -> R.string.quiz_end_three_stars; 2 -> R.string.quiz_end_two_stars; else -> R.string.quiz_end_one_star })
    var landed by remember(r) { mutableIntStateOf(0) }
    val counted = remember(r) { mutableFloatStateOf(0f) }
    LaunchedEffect(r) {
        delay(700)
        if (calm) { val t0 = withFrameNanos { it }; while (counted.floatValue < 1f) withFrameNanos { counted.floatValue = ((it - t0) / 1.1e9f).coerceAtMost(1f) }; if (JELLY_SOUNDS_NEW) JellySfx.calm() else SoundEngine.playMagic() }
        else {
            for (k in 1..r.stars) { landed = k; if (JELLY_SOUNDS_NEW) JellySfx.medal(k) else SoundEngine.playXylo(listOf(1046.5, 1318.5, 1568.0)[k - 1], 700, 0.75f); Haptics.tap(context); delay(380) }
            if (r.stars == 3) Haptics.success(context)
        }
    }
    val goal = remember(r) { Settings.coins.intValue.let { now -> Rewards.justWithinReach(shopGoals(), r.before, now) } }
    val party = remember(r) { RewardParty(r.earned, goal, emptyList(), when { calm || r.stars < 2 -> Party.SMALL; r.stars == 2 -> Party.MEDIUM; else -> Party.BIG }) }
    if (r.earned > 0) RunRewardParty(party, 900L + 380L * r.stars)
    val unit = (72.dp * big).coerceIn(56.dp, 104.dp)
    val medal: @Composable (Modifier) -> Unit = { m ->
        if (calm) Column(m, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Column(Modifier.menuGlass(24.dp).padding(horizontal = 24.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (r.record) QuizText(stringResource(R.string.champion), maxSp = 17f * big, color = Color(0xFFE9307F))
                QuizText("${(r.score * counted.floatValue).toInt()}", maxSp = 44f * big)
                QuizText(stringResource(R.string.jelly_chain, r.chain), maxSp = 15f * big, weight = androidx.compose.ui.text.font.FontWeight.Bold)
            }
        } else BigStars(r.stars, landed, m)
    }
    val strip: @Composable (Modifier) -> Unit = { m -> if (r.earned > 0) RewardStrip(party, modifier = m, height = (unit * 0.86f).coerceIn(52.dp, 84.dp), onGoal = { onOpenReward(it.route) }, onAlbum = { onOpenReward(Routes.album()) }) }
    val buttons: @Composable (Modifier) -> Unit = { m ->
        Column(m, verticalArrangement = Arrangement.spacedBy(9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            JellyButton(stringResource(if (calm) R.string.replay else R.string.jelly_next), if (calm) JellyIcon.REPLAY else JellyIcon.PLAY, primary = true, Modifier.fillMaxWidth().height(unit * 0.94f), maxSp = 25f * big, appearAt = 900L, onClick = if (calm) onReplay else onNext)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                JellyButton(stringResource(R.string.jelly_path), JellyIcon.PATH, primary = false, Modifier.weight(1f).height(unit * 0.72f), maxSp = 17f * big, appearAt = 1050L, onClick = onMap)
                if (!calm) JellyButton(stringResource(R.string.replay), JellyIcon.REPLAY, primary = false, Modifier.weight(1f).height(unit * 0.72f), maxSp = 17f * big, appearAt = 1150L, onClick = onReplay)
            }
        }
    }
    if (land) Row(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Box(Modifier.weight(0.54f).fillMaxHeight().partyStage()) { PaperTitle(title, Modifier.fillMaxWidth().height(unit * 0.95f).padding(start = 48.dp)) }
        Column(Modifier.weight(0.46f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
            medal(Modifier.fillMaxWidth().weight(1f, fill = false).height(unit * 1.7f)); strip(Modifier.widthIn(max = 560.dp).fillMaxWidth()); buttons(Modifier.widthIn(max = 560.dp).fillMaxWidth())
        }
    } else Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(top = 48.dp, bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PaperTitle(title, Modifier.fillMaxWidth().height(unit * 1.05f))
        Spacer(Modifier.weight(1f).fillMaxWidth().partyStage())
        medal(Modifier.fillMaxWidth().height(unit * 1.55f)); strip(Modifier.widthIn(max = 640.dp).fillMaxWidth()); buttons(Modifier.widthIn(max = 520.dp).fillMaxWidth())
    }
}
