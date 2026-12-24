package com.goodbrainrot.app.ui.toybox

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.EndButton
import com.goodbrainrot.app.ui.PaperRain
import com.goodbrainrot.app.ui.PaperTitle
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.RewardParty
import com.goodbrainrot.app.ui.RewardStrip
import com.goodbrainrot.app.ui.RunRewardParty
import com.goodbrainrot.app.ui.fx.Party
import com.goodbrainrot.app.ui.fx.partyStage
import com.goodbrainrot.app.ui.Routes
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.shopGoals
import kotlinx.coroutines.delay
import kotlin.math.sin

/**
 * La vue 3D d'un jeu de l'atelier, bord à bord, et ce qui l'entoure : pause et retour, voile d'attente pendant la
 * préparation, toucher. [onTouch] reçoit x et y de -1 à 1 (y vers le haut) et si le doigt est posé. [onFail] : l'appareil
 * n'a pas pu préparer la 3D ; on quitte le jeu plutôt que de laisser l'enfant devant une attente sans fin.
 */
@Composable
internal fun ToyStage(renderer: ToyRenderer, sky: List<Color>, onFail: () -> Unit, onTouch: (Float, Float, Boolean) -> Unit): Boolean {
    val context = LocalContext.current
    val view = remember { ToyView(context, renderer) }
    DisposableEffect(view) { onDispose { view.onPause() } }
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(owner, view) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) view.onPause() else if (e == Lifecycle.Event.ON_RESUME) view.onResume() }
        owner.lifecycle.addObserver(obs); onDispose { owner.lifecycle.removeObserver(obs) }
    }
    var ready by remember { mutableStateOf(renderer.ready) }
    LaunchedEffect(renderer) {
        while (!renderer.failed) { if (ready != renderer.ready) ready = renderer.ready; delay(if (ready) 250 else 50) }
        onFail()
    }
    val veil by animateFloatAsState(if (ready) 0f else 1f, tween(420), label = "veil")
    Box(Modifier.bleed().fillMaxSize().background(sky.last())) {
        AndroidView(factory = { view.also { it.onResume() } }, modifier = Modifier.fillMaxSize())
        if (veil > 0f) Box(Modifier.fillMaxSize().alpha(veil).background(Brush.verticalGradient(sky)), contentAlignment = Alignment.Center) { Waiting() }
        Box(Modifier.fillMaxSize().pointerInput(renderer) {
            awaitEachGesture {
                val d = awaitFirstDown(requireUnconsumed = false)
                fun tell(p: Offset, on: Boolean) = onTouch(p.x / size.width * 2f - 1f, 1f - p.y / size.height * 2f, on)
                tell(d.position, true); var last = d.position
                while (true) { val e = awaitPointerEvent(); val c = e.changes.lastOrNull { it.pressed } ?: break; last = c.position; tell(last, true) }
                tell(last, false)
            }
        })
    }
    return ready
}

/**
 * La voix d'un jeu 3D, hors du fil de l'interface : ouvrir puis rendre un lecteur à chaque nombre peut prendre du temps
 * sur un appareil chargé. Une seule parole attend : la plus récente.
 */
internal object ToyVoice {
    private val lane = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "toy-voice").apply { isDaemon = true } }
    private val turn = java.util.concurrent.atomic.AtomicInteger()
    fun say(text: String) { val n = turn.incrementAndGet(); lane.execute { if (n == turn.get()) { Tts.speak(text); if (n != turn.get()) Tts.stop() } } }
    fun hush() { turn.incrementAndGet(); Tts.stop() }
}

/** Trois boules qui sautillent, le temps de sculpter les jouets. */
@Composable
private fun Waiting() {
    var t by remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) { val t0 = withFrameNanos { it }; while (true) t = (withFrameNanos { it } - t0) / 1e9f }
    Canvas(Modifier.size(120.dp, 60.dp)) {
        for (i in 0..2) { val h = kotlin.math.abs(sin(t * 4f - i * 0.55f)); val r = size.height * 0.17f; val c = Offset(size.width * (0.2f + 0.3f * i), size.height * (0.8f - 0.45f * h))
            drawCircle(Brush.radialGradient(listOf(Color.White, Color(0xFFFFD0E2)), c - Offset(r * 0.4f, r * 0.4f), r * 1.8f), r, c) }
    }
}

/** Pastille de verre où tient un compteur de jeu. */
@Composable
internal fun GlassChip(modifier: Modifier = Modifier, height: Dp, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val pill = RoundedCornerShape(50)
    Row(
        modifier.height(height).shadow(5.dp, pill, clip = false, ambientColor = Color(0x33000000), spotColor = Color(0x44000000)).clip(pill)
            .background(Brush.verticalGradient(listOf(Color(0xEBFFFFFF), Color(0xC4FFFFFF)))).border(1.dp, Color(0xE6FFFFFF), pill).padding(horizontal = height * 0.32f),
        horizontalArrangement = Arrangement.spacedBy(height * 0.16f), verticalAlignment = Alignment.CenterVertically, content = content
    )
}

/** Titre du jeu, en grosses lettres blanches bordées d'encre. Seule la couche blanche se lit : le contour est muet pour les lecteurs d'écran. */
@Composable
internal fun ToyTitle(text: String, ink: Color, maxSp: Float, modifier: Modifier = Modifier) = Box(modifier, contentAlignment = Alignment.Center) {
    for (k in 0..8) { val a = k * 0.785f; val r = if (k == 8) 0f else 2.4f
        QuizText(text, maxSp = maxSp, maxLines = 2, minSp = 18f, color = if (k == 8) Color.White else ink, modifier = (if (k == 8) Modifier else Modifier.clearAndSetSemantics { }).graphicsLayer { translationX = kotlin.math.cos(a) * r * density; translationY = (sin(a) * r + (if (k == 8) 0f else 1.6f)) * density }) }
}

/** Grand bouton rond « jouer », qui respire. */
@Composable
internal fun PlayButton(side: Dp, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val label = stringResource(R.string.gz_menu_play); val src = remember { MutableInteractionSource() }; val pressed by src.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.88f else 1f, spring(dampingRatio = 0.4f, stiffness = 500f), label = "play")
    val breath = remember { Animatable(0f) }
    LaunchedEffect(Unit) { while (true) { breath.animateTo(1f, tween(760)); breath.animateTo(0f, tween(760)) } }
    val shape = RoundedCornerShape(50)
    Box(
        modifier.graphicsLayer { val s = press * (1f + 0.045f * breath.value); scaleX = s; scaleY = s }.size(side).shadow(10.dp, shape, clip = false).clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF8BEBAD), Color(0xFF2FAF63)))).border(side * 0.05f, Color.White, shape)
            .clickable(src, null, role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(side * 0.44f)) {
            val w = size.width; val p = Path().apply { moveTo(w * 0.26f, w * 0.12f); lineTo(w * 0.92f, w * 0.5f); lineTo(w * 0.26f, w * 0.88f); close() }
            drawPath(p, Color.White); drawPath(p, Color.White, style = Stroke(w * 0.16f, join = StrokeJoin.Round))
        }
    }
}

/**
 * Fin de partie : titre, résultat dessiné par le jeu ([result]), pièces gagnées, rejouer. Même famille que la fin des quiz,
 * posée sur la scène 3D assombrie.
 */
@Composable
internal fun ToyEnd(title: String, earned: Int, record: Boolean, onBack: () -> Unit, onReplay: () -> Unit, onOpenReward: (String) -> Unit, result: @Composable (Modifier, Dp) -> Unit) {
    val goal = remember { Settings.coins.intValue.let { now -> Rewards.justWithinReach(shopGoals(), now - earned, now) } }
    val party = remember { RewardParty(earned, goal, emptyList(), if (record) Party.BIG else Party.MEDIUM) }
    if (earned > 0) RunRewardParty(party, 1100L)
    val show = remember { Animatable(0f) }
    LaunchedEffect(Unit) { SoundEngine.playFanfare(); show.animateTo(1f, tween(350)) }
    Box(Modifier.bleed().fillMaxSize().alpha(show.value * 0.62f).background(Brush.verticalGradient(listOf(Color(0xFF241B4D), Color(0xFF4A2F73)))).pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume() } })
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight; val unit = (72.dp * (minOf(maxWidth, maxHeight) / 400.dp)).coerceIn(56.dp, 112.dp)
        PaperRain(Modifier.fillMaxSize())
        val head: @Composable (Modifier) -> Unit = { PaperTitle(title, it) }
        val coins: @Composable (Modifier) -> Unit = { m -> if (earned > 0) RewardStrip(party, modifier = m, height = (unit * 0.88f).coerceIn(52.dp, 84.dp), onGoal = { onOpenReward(it.route) }, onAlbum = { onOpenReward(Routes.album()) }) }
        val buttons: @Composable (Modifier) -> Unit = { m ->
            Row(m, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                EndButton(stringResource(R.string.back), primary = false, appearAt = 1000L, modifier = Modifier.weight(0.40f).height(unit * 0.86f), onClick = onBack)
                EndButton(stringResource(R.string.replay), primary = true, appearAt = 850L, modifier = Modifier.weight(0.60f).height(unit * 0.94f), onClick = onReplay)
            }
        }
        if (land) Row(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(0.46f).padding(start = 46.dp).partyStage(), contentAlignment = Alignment.Center) { result(Modifier.fillMaxWidth(), unit) }
            Column(Modifier.weight(0.54f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                head(Modifier.widthIn(max = 620.dp).fillMaxWidth().height(unit * 1.2f)); coins(Modifier.widthIn(max = 620.dp).fillMaxWidth()); buttons(Modifier.widthIn(max = 560.dp).fillMaxWidth())
            }
        } else Column(Modifier.fillMaxSize().padding(horizontal = 14.dp).padding(top = 52.dp, bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            head(Modifier.fillMaxWidth().height(unit * 1.2f))
            Box(Modifier.weight(1f).fillMaxWidth().partyStage(), contentAlignment = Alignment.Center) { result(Modifier.widthIn(max = unit * 6.4f).fillMaxWidth(), unit) }
            coins(Modifier.widthIn(max = 700.dp).fillMaxWidth()); buttons(Modifier.widthIn(max = 560.dp).fillMaxWidth())
        }
        BackButton(onBack = onBack, modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp))
    }
}
