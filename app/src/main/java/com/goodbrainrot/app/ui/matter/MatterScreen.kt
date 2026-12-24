package com.goodbrainrot.app.ui.matter

import android.app.ActivityManager
import android.content.Context
import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.MenuSfx
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.AgeRules
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.MenuTheme
import com.goodbrainrot.app.ui.PaperScenery
import com.goodbrainrot.app.ui.QuizInk
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.clickableNoRipple
import com.goodbrainrot.app.ui.goldCoin
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.quizStar
import com.goodbrainrot.app.ui.turnIcon
import com.goodbrainrot.app.ui.unbleed
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.min

// ===========================================================================
// « La boîte à matières » : du sable, de l'eau, du feu… que l'on verse du bout des doigts. Un jouet, sans score ni perte.
// Ici, seulement les boutons et les doigts ; les règles sont dans MatterSim et MatterBox, le dessin dans MatterGl.
// ===========================================================================

private val Matter.nameRes get() = when (this) {
    Matter.SAND -> R.string.matter_sand; Matter.RAINBOW -> R.string.matter_rainbow; Matter.WATER -> R.string.matter_water; Matter.SEEDS -> R.string.matter_seeds
    Matter.SNOW -> R.string.matter_snow; Matter.STONES -> R.string.matter_stones; Matter.DYE -> R.string.matter_dye; Matter.FIRE -> R.string.matter_fire
    Matter.FROST -> R.string.matter_frost; Matter.LAVA -> R.string.matter_lava; Matter.SPOON -> R.string.matter_spoon
}

/** Un défi en dessins : ce qu'on prend, ce qu'on y ajoute, ce qui arrive. */
private class Recipe(val goal: Int, val fact: Int, val a: Any, val b: Any, val makes: Pic)
private val RECIPES = mapOf(
    Wonder.FLOWER to Recipe(R.string.wonder_flower, R.string.fact_flower, Matter.SEEDS, Matter.WATER, Pic.FLOWER),
    Wonder.POOL to Recipe(R.string.wonder_pool, R.string.fact_pool, Matter.WATER, Matter.WATER, Pic.FULL),
    Wonder.FLOAT to Recipe(R.string.wonder_float, R.string.fact_float, Pic.DUCK, Pic.POND, Pic.AFLOAT),
    Wonder.LILY to Recipe(R.string.wonder_lily, R.string.fact_lily, Pic.POND, Matter.SEEDS, Pic.LILY),
    Wonder.ICE to Recipe(R.string.wonder_ice, R.string.fact_ice, Pic.POND, Matter.FROST, Pic.ICE),
    Wonder.GREEN to Recipe(R.string.wonder_green, R.string.fact_green, Pic.POND, Pic.DROPS, Pic.GREEN),
    Wonder.RAIN to Recipe(R.string.wonder_rain, R.string.fact_rain, Matter.FIRE, Pic.POND, Pic.RAIN),
    Wonder.STONE to Recipe(R.string.wonder_stone, R.string.fact_stone, Matter.LAVA, Matter.WATER, Pic.ROCK),
    Wonder.GLASS to Recipe(R.string.wonder_glass, R.string.fact_glass, Matter.SAND, Matter.LAVA, Pic.GLASS)
)
private fun DrawScope.any(p: Any) { if (p is Matter) matterIcon(p) else pic(p as Pic) }

@Composable
fun MatterScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val am = remember { context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager }
    var broken by remember { mutableStateOf(am.deviceConfigurationInfo.reqGlEsVersion < 0x30000) }
    if (broken) {
        PaperScenery(MenuTheme.CREATE) {
            Box(Modifier.unbleed().fillMaxSize()) {
                BackButton(onBack)
                Box(Modifier.align(Alignment.Center).padding(24.dp).quizPaper(5, 22.dp).padding(22.dp)) { QuizText(stringResource(R.string.matter_no_gl), 20f, maxLines = 4) }
            }
        }
    } else MatterTable(remember { am.isLowRamDevice || Runtime.getRuntime().availableProcessors() <= 4 }, onBack) { broken = true }
}

/** Ce qu'on affiche un moment : un défi réussi, ou une explication. */
private class Note(val text: String, val pic: Pic?, val coins: Int)

@Composable
private fun MatterTable(lowEnd: Boolean, onBack: () -> Unit, onBroken: () -> Unit) {
    val context = LocalContext.current
    val profile by Profiles.version
    val grid = MATTER_GRIDS[if (lowEnd) 0 else 1]
    val link = remember(profile) { MatterHome.enter(grid.first, grid.second) }
    val glView = remember(link) { MatterGlView(context, MatterRenderer(link, lowEnd)) }
    val sfx = remember { MatterSfx() }
    val level = remember(profile) { AgeRules.of(Profiles.current().age).matters }
    val tools = remember(level) { Matter.upTo(level) }
    val wonders = remember(level) { Wonder.upTo(level) }
    if (MatterHome.tool !in tools) SideEffect { MatterHome.tool = Matter.SAND }

    var undos by remember { mutableIntStateOf(0) }
    var ink by remember { mutableIntStateOf(0) }
    var ready by remember(link) { mutableStateOf(false) }
    var draining by remember { mutableStateOf(false) }
    var goal by remember(profile) { mutableStateOf(wonders.firstOrNull { it !in MatterHome.done } ?: wonders.first()) }
    var note by remember { mutableStateOf<Note?>(null) }
    var noteUntil by remember { mutableStateOf(0L) }
    val facts = wonders.associateWith { stringResource(RECIPES.getValue(it).fact) }

    com.goodbrainrot.app.ui.DarkEdges()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, glView) {
        fun rest() { for (i in 0 until MatterBox.FINGERS) link.touches.add(MatterLink.Touch(i, MatterLink.UP, 0f, 0f, Matter.SAND)); glView.onPause(); sfx.stop(); MatterHome.keep(link) }
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) rest() else if (e == Lifecycle.Event.ON_RESUME) glView.onResume() }
        lifecycle.addObserver(o)
        onDispose { lifecycle.removeObserver(o); rest() }
    }
    LaunchedEffect(Unit) { Sfx.prefer("mn_create", "gt_leaf", "vv_splash", "bt_spray", "gt_flame", "gz_watered", "mn_music") }

    // ce que raconte le rendu, une fois par image
    LaunchedEffect(link) {
        var met = -1
        val told = ArrayDeque<Wonder>(); var praise = 0L      // merveilles gagnées à raconter, l'une après l'autre
        while (true) withFrameNanos {
            val now = SystemClock.uptimeMillis()
            if (link.failed) onBroken()
            undos = link.undos; ink = link.ink; ready = link.ready; draining = link.draining
            var bloomed = 0
            while (true) { val e = link.heard.poll() ?: break; sfx.event(e, now); if (e == MatterSim.BLOOM) bloomed = bloomed or (1 shl Wonder.FLOWER.ordinal); if (e == MatterSim.LILY) bloomed = bloomed or (1 shl Wonder.LILY.ordinal) }
            sfx.flow(link.flowing, now)
            if (link.metKnown) {
                // seulement ce que l'enfant vient de faire, pas ce que la boîte contenait déjà
                val fresh = (if (met < 0) 0 else link.met and met.inv()) or bloomed; met = link.met
                if (fresh != 0) for (w in wonders) if (fresh and (1 shl w.ordinal) != 0 && MatterHome.achieve(w)) { Settings.addCoins(Rewards.WONDER); told.add(w) }
                if (told.isNotEmpty() && now >= praise) {
                    val w = told.removeFirst(); goal = w; praise = now + 6500
                    note = Note(facts.getValue(w), RECIPES.getValue(w).makes, Rewards.WONDER); noteUntil = now + 6500
                    link.orders.add(MatterLink.CHEER); SoundEngine.playMagic(); Tts.speak(facts.getValue(w))
                }
            }
            if (note != null && now > noteUntil) { note = null; wonders.firstOrNull { it !in MatterHome.done }?.let { goal = it } }
        }
    }

    BoxWithConstraints(Modifier.bleed().fillMaxSize().background(Color(0xFF9E73A8))) {
        val land = maxWidth > maxHeight
        val density = LocalDensity.current; val dir = LocalLayoutDirection.current; val safe = WindowInsets.safeDrawing
        val l = with(density) { safe.getLeft(this, dir).toDp() }; val r = with(density) { safe.getRight(this, dir).toDp() }
        val t = with(density) { safe.getTop(this).toDp() }; val b = with(density) { safe.getBottom(this).toDp() }
        val w = maxWidth - l - r; val h = maxHeight - t - b
        // les matières : en bas quand l'écran est debout, à droite quand il est couché
        val lines = if (land) ceil(tools.size * 62f / (h.value - 16f)).toInt().coerceIn(1, 3) else if (tools.size <= 6) (if (h > 700.dp && w < 560.dp) 2 else 1) else if (tools.size * 62f <= w.value - 16f) 1 else 2
        val per = ceil(tools.size / lines.toFloat()).toInt()
        val cell = min(if (land && lines == 3) 62f else 88f, ((if (land) h.value else w.value) - 20f) / per).dp
        val palette = cell * lines + 12.dp
        val left = if (land) 74.dp else 0.dp
        SideEffect {
            with(density) {
                val m = 8.dp
                val region = if (land) floatArrayOf((l + left).toPx(), (t + m).toPx(), (l + w - palette - m).toPx(), (t + h - m).toPx())
                    else floatArrayOf((l + m).toPx(), (t + 66.dp).toPx(), (l + w - m).toPx(), (t + h - palette - 8.dp).toPx())
                if (!region.contentEquals(link.region)) link.region = region
            }
        }
        AndroidView(factory = { glView.also { it.onResume() } }, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().pointerInput(link) { fingers(link) })
        val veil by animateFloatAsState(if (ready) 0f else 1f, tween(450), label = "veil")
        if (veil > 0f) Box(Modifier.fillMaxSize().alpha(veil).background(Brush.verticalGradient(listOf(Color(0xFF8E6BA6), Color(0xFFC79AB4)))))

        Box(Modifier.unbleed().fillMaxSize()) {
            BackButton(onBack)
            val undo = @Composable { RoundButton(stringResource(R.string.matter_undo), undos > 0 && !draining, { MenuSfx.tap("create"); SoundEngine.playUndo(); link.orders.add(MatterLink.UNDO) }) { turnIcon(true, QuizInk) } }
            val how = stringResource(R.string.matter_empty_how)
            val empty = @Composable { EmptyButton(!draining, { note = Note(how, null, 0); noteUntil = SystemClock.uptimeMillis() + 2600 }) { note = null; sfx.drain(); link.orders.add(MatterLink.EMPTY) } }
            val card = @Composable { v: Boolean, tight: Boolean -> GoalCard(goal, goal in MatterHome.done, v, tight) { goal = wonders[(wonders.indexOf(goal) + 1) % wonders.size]; MenuSfx.tap("create"); speakGoal(context, goal) } }
            if (land) {
                Column(Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                    if (h >= 296.dp) card(true, h < 322.dp)
                    undo(); empty()
                }
            } else {
                Box(Modifier.align(Alignment.TopCenter).padding(top = 6.dp, start = 60.dp, end = 112.dp)) { card(false, false) }
                Row(Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 8.dp), Arrangement.spacedBy(6.dp)) { undo(); empty() }
            }
            val choose = { m: Matter -> if (m != MatterHome.tool) MatterHome.choose(m); MenuSfx.tap("create"); Tts.speak(context.getString(m.nameRes)); Unit }
            val rows = tools.chunked(per)
            if (land) Row(Modifier.align(Alignment.CenterEnd).padding(end = 4.dp).menuGlass(24.dp).padding(4.dp), Arrangement.Center, Alignment.CenterVertically) {
                for (c in rows) Column { for (m in c) ToolButton(m, m == MatterHome.tool, cell, ink) { choose(m) } }
            } else Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).menuGlass(24.dp).padding(4.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                for (c in rows) Row { for (m in c) ToolButton(m, m == MatterHome.tool, cell, ink) { choose(m) } }
            }
            val shown = remember { mutableStateOf(Note("", null, 0)) }
            note?.let { shown.value = it }
            AnimatedVisibility(
                note != null, enter = fadeIn() + scaleIn(spring(Spring.DampingRatioMediumBouncy), 0.7f), exit = fadeOut() + scaleOut(targetScale = 0.8f),
                modifier = if (land) Modifier.align(Alignment.TopCenter).padding(top = 10.dp, start = left, end = palette) else Modifier.align(Alignment.BottomCenter).padding(bottom = palette + 14.dp, start = 12.dp, end = 12.dp)
            ) { NoteCard(shown.value) }
        }
    }
}

private fun speakGoal(context: Context, w: Wonder) { Tts.speak(context.getString(RECIPES.getValue(w).goal)) }

/** Jusqu'à six doigts à la fois, chacun sa place. */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.fingers(link: MatterLink) = awaitPointerEventScope {
    val held = arrayOfNulls<PointerId>(MatterBox.FINGERS)
    fun send(i: Int, what: Int, p: Offset) { link.touches.add(MatterLink.Touch(i, what, p.x / size.width * 2f - 1f, 1f - p.y / size.height * 2f, MatterHome.tool)) }
    try {
        while (true) {
            val e = awaitPointerEvent()
            for (c in e.changes) {
                if (c.changedToDownIgnoreConsumed()) { val i = held.indexOfFirst { it == null }; if (i >= 0) { held[i] = c.id; send(i, MatterLink.DOWN, c.position) } }
                else { val i = held.indexOf(c.id); if (i >= 0) if (c.pressed) { if (c.position != c.previousPosition) send(i, MatterLink.MOVE, c.position) } else { held[i] = null; send(i, MatterLink.UP, c.position) } }
                c.consume()
            }
        }
    } finally { for (i in held.indices) if (held[i] != null) link.touches.add(MatterLink.Touch(i, MatterLink.UP, 0f, 0f, Matter.SAND)) }
}

@Composable
private fun ToolButton(m: Matter, on: Boolean, cell: Dp, ink: Int, onClick: () -> Unit) {
    val name = stringResource(m.nameRes)
    val k by animateFloatAsState(if (on) 1f else 0.84f, spring(0.45f, 500f), label = "tool")
    Box(
        Modifier.size(cell).clickableNoRipple(onClick).semantics { contentDescription = name; selected = on; role = Role.Button }.padding(2.dp)
            .then(if (on) Modifier.background(Color.White, RoundedCornerShape(18.dp)).border(3.dp, QuizInk, RoundedCornerShape(18.dp)) else Modifier),
        Alignment.Center
    ) { Canvas(Modifier.size((cell - 16.dp)).scale(k)) { matterIcon(m, if (m == Matter.DYE) ink else 0) } }
}

@Composable
private fun RoundButton(label: String, enabled: Boolean, onClick: () -> Unit, draw: DrawScope.() -> Unit) = Box(
    Modifier.size(48.dp).alpha(if (enabled) 1f else 0.45f).menuGlass(16.dp).clickableNoRipple { if (enabled) onClick() }.semantics { contentDescription = label; role = Role.Button },
    Alignment.Center
) { Canvas(Modifier.size(26.dp), draw) }

/** Il faut rester appuyé le temps que l'anneau se ferme : un doigt posé là par mégarde ne vide rien. */
@Composable
private fun EmptyButton(enabled: Boolean, onHint: () -> Unit, onEmpty: () -> Unit) {
    val scope = rememberCoroutineScope()
    val ring = remember { Animatable(0f) }
    val label = stringResource(R.string.matter_empty)
    val hint = androidx.compose.runtime.rememberUpdatedState(onHint); val go = androidx.compose.runtime.rememberUpdatedState(onEmpty); val can = androidx.compose.runtime.rememberUpdatedState(enabled)
    Box(
        Modifier.size(48.dp).scale(1f + 0.12f * ring.value).menuGlass(16.dp)
            .semantics { contentDescription = label; role = Role.Button; onClick { go.value(); true } }
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    if (!can.value) return@detectTapGestures
                    var fired = false
                    val job = scope.launch { ring.snapTo(0f); ring.animateTo(1f, tween(HOLD_MS, easing = LinearEasing)); fired = true; go.value() }
                    tryAwaitRelease()
                    if (!fired) { job.cancel(); hint.value() }
                    scope.launch { ring.animateTo(0f, tween(220)) }
                })
            },
        Alignment.Center
    ) {
        Canvas(Modifier.size(26.dp)) { emptyIcon(QuizInk) }
        Canvas(Modifier.size(42.dp)) { if (ring.value > 0.01f) drawArc(Color(0xFFE8658A), -90f, 360f * ring.value, false, Offset.Zero, Size(size.width, size.height), style = Stroke(4.dp.toPx(), cap = StrokeCap.Round)) }
    }
}
private const val HOLD_MS = 900

/** Le défi du moment, en dessins. Le toucher en montre un autre. */
@Composable
private fun GoalCard(w: Wonder, done: Boolean, upright: Boolean, tight: Boolean, onNext: () -> Unit) {
    val q = RECIPES.getValue(w); val label = stringResource(q.goal)
    val base = Modifier.quizPaper(w.ordinal + 3, 14.dp).clickableNoRipple(onNext).semantics { contentDescription = label; role = Role.Button }
    val small = if (tight) 22.dp else 26.dp; val big = if (tight) 28.dp else 34.dp
    val items: @Composable () -> Unit = {
        Canvas(Modifier.size(small)) { any(q.a) }
        Canvas(Modifier.size(11.dp)) { val s = Stroke(size.width * 0.24f, cap = StrokeCap.Round).width; drawLine(QuizInk, Offset(size.width / 2, s), Offset(size.width / 2, size.height - s), s, StrokeCap.Round); drawLine(QuizInk, Offset(s, size.height / 2), Offset(size.width - s, size.height / 2), s, StrokeCap.Round) }
        Canvas(Modifier.size(small)) { any(q.b) }
        Canvas(Modifier.size(12.dp)) {
            val s = size.width * 0.22f; val c = size.width / 2
            if (upright) { drawLine(QuizInk, Offset(c, s), Offset(c, size.height - s), s, StrokeCap.Round); drawLine(QuizInk, Offset(s, c), Offset(c, size.height - s), s, StrokeCap.Round); drawLine(QuizInk, Offset(size.width - s, c), Offset(c, size.height - s), s, StrokeCap.Round) }
            else { drawLine(QuizInk, Offset(s, c), Offset(size.width - s, c), s, StrokeCap.Round); drawLine(QuizInk, Offset(c, s), Offset(size.width - s, c), s, StrokeCap.Round); drawLine(QuizInk, Offset(c, size.height - s), Offset(size.width - s, c), s, StrokeCap.Round) }
        }
        Box { Canvas(Modifier.size(big)) { pic(q.makes) }; if (done) Canvas(Modifier.size(17.dp).align(Alignment.BottomEnd)) { quizStar(center, size.width * 0.44f, true) } }
    }
    if (upright) Column(base.width(50.dp).padding(vertical = if (tight) 6.dp else 8.dp), Arrangement.spacedBy(if (tight) 2.dp else 4.dp), Alignment.CenterHorizontally) { items() }
    else Row(base.height(48.dp).padding(horizontal = 10.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) { items() }
}

@Composable
private fun NoteCard(n: Note) = Row(Modifier.widthIn(max = 460.dp).quizPaper(11, 20.dp).padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    n.pic?.let { p -> Canvas(Modifier.size(52.dp)) { pic(p) } }
    QuizText(n.text, 20f, Modifier.weight(1f, fill = false), maxLines = 3)
    if (n.coins > 0) Column(horizontalAlignment = Alignment.CenterHorizontally) { Canvas(Modifier.size(28.dp)) { goldCoin(center, size.width * 0.46f) }; QuizText("+${n.coins}", 16f) } else Spacer(Modifier.width(0.dp))
}
