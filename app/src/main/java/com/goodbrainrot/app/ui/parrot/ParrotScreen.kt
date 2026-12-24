package com.goodbrainrot.app.ui.parrot

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.goodbrainrot.app.R
import com.goodbrainrot.app.ui.ParentSheet
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.BrainRotSfx
import com.goodbrainrot.app.audio.FunPlayer
import com.goodbrainrot.app.data.Animal
import com.goodbrainrot.app.data.Animals
import com.goodbrainrot.app.data.animalsWithSound
import com.goodbrainrot.app.findActivity
import com.goodbrainrot.app.ui.AnimalVisual
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.DarkEdges
import com.goodbrainrot.app.ui.KeepFullFrameRate
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.mascot.Mascot
import com.goodbrainrot.app.ui.mascot.MascotFinger
import com.goodbrainrot.app.ui.mascot.MascotLines
import com.goodbrainrot.app.ui.mascot.MascotTouch
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.unbleed
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private enum class Sheet { NONE, ASK, BLOCKED }

private fun micAllowed(c: Context) = ContextCompat.checkSelfPermission(c, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

/**
 * Le perroquet farceur : l'enfant parle, BrainRot tend l'oreille, puis répète avec la voix de l'enfant, telle quelle. Rien à
 * réussir. Sans micro (refusé, coupé ou absent), on la touche et elle dit des phrases que l'appli sait déjà dire.
 */
@Composable
internal fun ParrotScreen(onBack: () -> Unit) {
    val context = LocalContext.current; val owner = LocalLifecycleOwner.current
    val brain = remember { ParrotBrain(context) }
    val stage = brain.stage
    val view = remember { ParrotGlView(context, stage) }
    val hasMic = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE) }
    var allowed by remember { mutableStateOf(micAllowed(context)) }
    var wanted by remember { mutableStateOf(true) }              // (un parent peut couper le micro d'un doigt)
    var front by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf(Sheet.NONE) }
    var hearing by remember { mutableStateOf(false) }
    var talking by remember { mutableStateOf(false) }
    var touched by remember { mutableStateOf(false) }
    var asked by remember { mutableLongStateOf(0L) }
    val listening = hasMic && allowed && wanted

    // ---- le micro : l'explication aux parents d'abord, la question du téléphone ensuite, une seule fois
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        allowed = ok
        // (réponse immédiate sans question : le téléphone ne la pose plus, seuls ses réglages peuvent changer ça)
        val silent = !ok && SystemClock.uptimeMillis() - asked < 400 && context.findActivity()?.let { !ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.RECORD_AUDIO) } == true
        sheet = if (silent) Sheet.BLOCKED else Sheet.NONE
    }
    LaunchedEffect(Unit) {
        delay(500)
        if (hasMic && !allowed && !Settings.micAsked() && !Settings.babyMode.value) { Settings.setMicAsked(); sheet = Sheet.ASK }
    }

    DisposableEffect(owner) {
        val watch = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> view.onResume()
                Lifecycle.Event.ON_RESUME -> { stage.mascot.enter(); allowed = micAllowed(context); if (allowed && sheet == Sheet.BLOCKED) sheet = Sheet.NONE; front = true }
                Lifecycle.Event.ON_PAUSE -> { front = false; brain.ear.stop(); brain.hush() }
                Lifecycle.Event.ON_STOP -> view.onPause()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(watch)
        onDispose { owner.lifecycle.removeObserver(watch); brain.close(); view.onPause() }
    }
    LaunchedEffect(listening, front) { if (listening && front) brain.ear.start() else brain.ear.stop() }
    remember { stage.ear = { if (brain.ear.open) brain.ear.level else -1f }; stage.hearing = { brain.ear.speaking }; true }

    // ---- le petit jeu : un animal à imiter
    val pool = remember { val s = animalsWithSound(context); Animals.ALL.filter { it.key in s }.shuffled() }
    var card by remember { mutableIntStateOf(-1) }
    fun play(i: Int) { val a = pool[i % pool.size]; brain.animal(a, cry = i % 3 != 2) }     // (un nom à dire de temps en temps)
    fun next() { card = if (card < 0) Random.nextInt(pool.size) else card + 1; play(card) }

    // ---- la vie du studio : quand elle a fini de parler, une bêtise ; quand il ne se passe rien, une grimace
    LaunchedEffect(Unit) {
        delay(700); stage.mascot.act(Mascot.Act.WAVE)
        var free = 0L; var idle = 0; var was = false; var face = 0
        while (true) {
            delay(50)
            val now = SystemClock.uptimeMillis(); val busy = brain.busy
            if (busy || sheet != Sheet.NONE) free = now + 220
            brain.ear.deaf = now < free
            hearing = brain.ear.speaking; talking = FunPlayer.playing
            if (hearing || busy || MascotFinger.idle() < 1_500) idle = 0 else idle += 50
            if (was && !talking && !busy) {
                if (Random.nextInt(3) == 0) repeat(4) { stage.mascot.tickle(1f) } else stage.mascot.act((ParrotBrain.FACES + Mascot.Act.CLAP + Mascot.Act.HOP).random())
                if (card >= 0 && brain.lastWasChild) { delay(1_500); if (!brain.ear.speaking && !brain.busy) next() }
            }
            was = talking
            if (idle > 6_500) { idle = -Random.nextInt(3_500); stage.mascot.act(if (face++ % 2 == 0) ParrotBrain.FACES.random() else listOf(Mascot.Act.LOOK_AROUND, Mascot.Act.HOP, Mascot.Act.TAP_FOOT).random()) }
        }
    }
    KeepFullFrameRate(hearing || talking)
    DarkEdges()

    var spoke by remember { mutableLongStateOf(0L) }
    var whole by remember { mutableStateOf(Rect.Zero) }; var room by remember { mutableStateOf(Rect.Zero) }
    LaunchedEffect(whole, room) {
        if (whole.width > 0f && room.width > 0f) {
            stage.left0 = whole.left; stage.top0 = whole.top
            stage.free = floatArrayOf((room.left - whole.left) / whole.width, (room.top - whole.top) / whole.height, (room.right - whole.left) / whole.width, (room.bottom - whole.top) / whole.height)
        }
    }

    Box(Modifier.bleed().fillMaxSize()) {
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize().onGloballyPositioned { whole = it.boundsInWindow() })
        BoxWithConstraints(Modifier.fillMaxSize().unbleed()) {
            val land = maxWidth > maxHeight; val wide = maxWidth; val high = maxHeight; val low = maxHeight < 480.dp || maxWidth < 380.dp && maxHeight < 680.dp
            // deux grands boutons : redire, et le jeu des animaux ; côte à côte debout, l'un sous l'autre couché (refaits quand la place change : leur texte se remesure)
            val again: @Composable (Modifier) -> Unit = { m -> key(wide, high) { WideKey(stringResource(R.string.parrot_again), Color(0xFF3FB673), 41, brain.canRepeat, false, m, { againIcon() }) { touched = true; brain.again() } } }
            val game: @Composable (Modifier) -> Unit = { m -> key(wide, high) { WideKey(stringResource(R.string.parrot_game), if (card >= 0) Color(0xFFE0742E) else Color(0xFFFF9A5C), 57, true, card >= 0, m, { paw(Color.White) }) { touched = true; if (card >= 0) { card = -1; brain.hush() } else next() } } }
            val scene: @Composable (Modifier) -> Unit = { mod ->
                // (couché, une bande reste libre en haut pour le mot : il ne couvre pas la huppe)
                Box(mod) {
                    BoxWithConstraints(Modifier.fillMaxSize().padding(top = if (land) 50.dp else 0.dp).onGloballyPositioned { room = it.boundsInWindow() }) {
                        val tall = ParrotStage.tall(maxWidth / maxHeight); val u = maxHeight / tall
                        MascotTouch(stage.mascot, Modifier.offset(maxWidth / 2 + u * (ParrotStage.BODY_X - 1.25f), maxHeight * (1f - ParrotStage.floor(tall)) - u * 2.35f).size(u * 2.5f, u * 2.4f)) { tickled ->
                            touched = true
                            val now = SystemClock.uptimeMillis()
                            if (tickled && !brain.busy && now - spoke > 4_500) { spoke = now; brain.sample(MascotLines.TOUCH) }
                            else if (!listening && !brain.busy) { spoke = now; brain.sample() }
                            else if (!tickled && !brain.busy) { brain.noise(450); BrainRotSfx.squeeze(Random.nextInt(1, 6)) }
                        }
                        if (card >= 0 && !land) AnimalCard(pool[card % pool.size], minOf(maxWidth * 0.30f, maxHeight * (if (low) 0.21f else 0.26f), 190.dp), Modifier.align(Alignment.TopEnd).padding(top = 62.dp, end = 10.dp), { play(card) }, { next() })
                    }
                    // à qui le tour : vert, c'est à l'enfant ; rose, c'est à elle (les lampes du casque et du micro disent la même chose)
                    val hint = when {
                        sheet != Sheet.NONE -> 0
                        hearing -> R.string.parrot_listening
                        talking -> R.string.parrot_mine
                        listening && card < 0 && brain.repeated < 2 -> R.string.parrot_hint
                        listening -> R.string.parrot_turn
                        !listening && !touched -> R.string.parrot_hint_touch
                        else -> 0
                    }
                    if (hint != 0) {
                        Box(Modifier.align(Alignment.TopCenter).padding(top = 10.dp, bottom = 8.dp, start = if (land && hasMic) 122.dp else 62.dp, end = if (land) 12.dp else 62.dp).menuGlass(24.dp).height(48.dp).padding(start = 12.dp, end = 18.dp), contentAlignment = Alignment.Center) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                val beat by animateFloatAsState(if (hearing || talking) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 300f), label = "beat")
                                Canvas(Modifier.size(30.dp)) { drawCircle(if (talking) Color(0xFFE85C9A) else if (listening) Color(0xFF2E9C68) else Color(0xFF9A8FA8), size.minDimension * (0.43f + 0.07f * beat)); scale(0.58f) { if (talking) wavesIcon() else micGlyph(Color.White) } }
                                QuizText(stringResource(hint), maxSp = 21f, modifier = Modifier.weight(1f, fill = false))
                            }
                        }
                    }
                }
            }
            if (land) Row(Modifier.fillMaxSize()) {
                scene(Modifier.weight(1f).fillMaxHeight())
                // (couché, la carte est au-dessus des boutons : elle ne cache jamais BrainRot)
                Column(Modifier.width(minOf(wide * 0.27f, 260.dp)).fillMaxHeight().padding(end = 14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (card >= 0) 10.dp else 14.dp, Alignment.CenterVertically)) {
                    if (card >= 0) AnimalCard(pool[card % pool.size], minOf(wide * 0.20f, high * 0.33f, 190.dp), Modifier, { play(card) }, { next() })
                    val tall = minOf(high * (if (card >= 0) 0.20f else 0.30f), 130.dp); again(Modifier.fillMaxWidth().height(tall)); if (pool.isNotEmpty()) game(Modifier.fillMaxWidth().height(tall))
                }
            } else Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                scene(Modifier.weight(1f).fillMaxWidth())
                Row(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 16.dp).height(if (low) 84.dp else minOf(high * 0.13f, 120.dp)), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    again(Modifier.weight(1f).fillMaxHeight()); if (pool.isNotEmpty()) game(Modifier.weight(1f).fillMaxHeight())
                }
            }
            BackButton(onBack = onBack)
            if (hasMic) MicKey(listening, Modifier.align(if (land) Alignment.TopStart else Alignment.TopEnd).padding(start = if (land) 58.dp else 0.dp)) {
                if (allowed) wanted = !wanted else sheet = Sheet.ASK
            }
        }
        val blocked = sheet == Sheet.BLOCKED
        // (épinglé en mode bébé, le téléphone n'ouvre pas ses réglages)
        if (sheet != Sheet.NONE) ParentSheet(stringResource(if (blocked) R.string.parrot_blocked else R.string.parrot_why), stringResource(if (blocked) R.string.parrot_settings else R.string.parrot_allow),
            stringResource(R.string.parrot_without), canYes = !blocked || !Settings.babyMode.value, icon = { micIcon(true) }, onYes = {
            if (blocked) {
                sheet = Sheet.NONE
                try { context.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) } catch (_: Exception) { }
            } else { asked = SystemClock.uptimeMillis(); ask.launch(Manifest.permission.RECORD_AUDIO) }
        }, onNo = { sheet = Sheet.NONE })
    }
}

// ------------------------------------------------------------------ les boutons
/** S'enfonce sous le doigt et revient en rebondissant. */
@Composable
internal fun pressed(touch: MutableInteractionSource): Float {
    val down by touch.collectIsPressedAsState()
    return animateFloatAsState(if (down) 0.91f else 1f, spring(dampingRatio = 0.42f, stiffness = 520f), label = "press").value
}

/** Un grand bouton : son dessin au-dessus de son nom. */
@Composable
private fun WideKey(label: String, color: Color, seed: Int, enabled: Boolean, on: Boolean, modifier: Modifier, icon: DrawScope.() -> Unit, onClick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }; val press = pressed(touch); val fade by animateFloatAsState(if (enabled) 1f else 0.50f, label = "on")
    Column(
        modifier.graphicsLayer { scaleX = press; scaleY = press; alpha = fade }.quizPaper(seed, 26.dp, color = color, lift = if (on) 1.dp else 5.dp)
            .clickable(touch, null, enabled, role = Role.Button, onClick = onClick).semantics { selected = on }.padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
    ) {
        Canvas(Modifier.weight(1f).aspectRatio(1f)) { icon() }
        QuizText(label, maxSp = 21f, minSp = 9f, color = Color.White)
    }
}

@Composable
private fun MicKey(on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val label = stringResource(if (on) R.string.parrot_mic_on else R.string.parrot_mic_off)
    Box(modifier.clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick).semantics { contentDescription = label }.padding(10.dp).menuGlass(14.dp).size(40.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(24.dp)) { micIcon(on) }
    }
}

/** La carte à imiter : on la touche pour réentendre, la flèche (posée sous le nom, sans le cacher) pour en changer. */
@Composable
private fun AnimalCard(a: Animal, side: Dp, modifier: Modifier, onHear: () -> Unit, onNext: () -> Unit) {
    val drop = remember(a.key) { Animatable(0f) }; val name = stringResource(a.nameRes); val more = stringResource(R.string.parrot_next)
    LaunchedEffect(a.key) { drop.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 260f)) }
    Box(modifier.graphicsLayer { rotationZ = 3f - 26f * (1f - drop.value); translationY = -size.height * 0.5f * (1f - drop.value); alpha = (drop.value * 2f).coerceIn(0f, 1f) }) {
        Column(
            Modifier.padding(end = side * 0.10f, bottom = maxOf(side * 0.32f, 42.dp) * 0.84f).width(side).quizPaper(a.key.hashCode() and 63, 16.dp, color = Color.White, lift = 6.dp)
                .clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onHear).padding(side * 0.06f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AnimalVisual(a, Modifier.fillMaxWidth().height(side * 0.80f), photoScale = ContentScale.Crop)
            Box(Modifier.height(side * 0.24f), contentAlignment = Alignment.Center) { QuizText(name, maxSp = (side.value * 0.15f).coerceIn(12f, 24f), minSp = 8f) }
        }
        Box(Modifier.align(Alignment.BottomEnd).size(maxOf(side * 0.32f, 42.dp)).quizPaper(12, 30.dp, color = Color(0xFFFF9A5C), lift = 4.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onNext).semantics { contentDescription = more }, contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize(0.42f)) { val p = Path().apply { moveTo(size.width * 0.30f, 0f); lineTo(size.width * 0.80f, size.height / 2f); lineTo(size.width * 0.30f, size.height) }; drawPath(p, Color.White, style = Stroke(size.width * 0.24f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
        }
    }
}

// ------------------------------------------------------------------ les dessins
private fun DrawScope.againIcon() {
    val r = size.minDimension * 0.36f; val sw = size.minDimension * 0.15f; val c = center
    drawArc(Color.White, -50f, 285f, false, Offset(c.x - r, c.y - r), Size(2 * r, 2 * r), style = Stroke(sw, cap = StrokeCap.Round))
    // la pointe, posée au bout de l'arc et tournée dans son sens
    val e = -50f * PI.toFloat() / 180f; val nx = cos(e); val ny = sin(e); val p = Offset(c.x + r * nx, c.y + r * ny); val l = sw * 1.25f
    drawPath(Path().apply { moveTo(p.x + ny * l * 1.5f, p.y - nx * l * 1.5f); lineTo(p.x + nx * l - ny * l * 0.3f, p.y + ny * l + nx * l * 0.3f); lineTo(p.x - nx * l - ny * l * 0.3f, p.y - ny * l + nx * l * 0.3f); close() }, Color.White)
}

private fun DrawScope.paw(c: Color) {
    val w = size.width; val h = size.height
    for ((x, y, r) in listOf(Triple(0.17f, 0.42f, 0.105f), Triple(0.37f, 0.20f, 0.120f), Triple(0.63f, 0.20f, 0.120f), Triple(0.83f, 0.42f, 0.105f)))
        drawOval(c, Offset(w * (x - r), h * (y - r * 1.25f)), Size(w * r * 2f, h * r * 2.5f))
    drawPath(Path().apply { moveTo(w * 0.50f, h * 0.44f); cubicTo(w * 0.72f, h * 0.44f, w * 0.86f, h * 0.72f, w * 0.78f, h * 0.86f); cubicTo(w * 0.70f, h * 0.98f, w * 0.60f, h * 0.88f, w * 0.50f, h * 0.88f); cubicTo(w * 0.40f, h * 0.88f, w * 0.30f, h * 0.98f, w * 0.22f, h * 0.86f); cubicTo(w * 0.14f, h * 0.72f, w * 0.28f, h * 0.44f, w * 0.50f, h * 0.44f); close() }, c)
}

/** Le son qui sort : trois ondes. */
private fun DrawScope.wavesIcon() {
    val w = size.width; val h = size.height; drawCircle(Color.White, w * 0.13f, Offset(w * 0.16f, h * 0.5f))
    for (k in 1..2) { val r = w * 0.32f * k; drawArc(Color.White, -48f, 96f, false, Offset(w * 0.16f - r, h * 0.5f - r), Size(2 * r, 2 * r), style = Stroke(w * 0.13f, cap = StrokeCap.Round)) }
}
private fun DrawScope.micGlyph(ink: Color) {
    val w = size.width; val h = size.height; val s = Stroke(w * 0.10f, cap = StrokeCap.Round)
    drawRoundRect(ink, Offset(w * 0.34f, h * 0.04f), Size(w * 0.32f, h * 0.54f), CornerRadius(w * 0.16f))
    drawArc(ink, 0f, 180f, false, Offset(w * 0.19f, h * 0.18f), Size(w * 0.62f, h * 0.58f), style = s)
    drawLine(ink, Offset(w * 0.5f, h * 0.78f), Offset(w * 0.5f, h * 0.94f), w * 0.10f, StrokeCap.Round); drawLine(ink, Offset(w * 0.32f, h * 0.95f), Offset(w * 0.68f, h * 0.95f), w * 0.10f, StrokeCap.Round)
}
private fun DrawScope.micIcon(on: Boolean) {
    val w = size.width; val h = size.height; micGlyph(if (on) Color(0xFF2E9C68) else Color(0xFF9A8FA8))
    if (!on) { drawLine(Color.White, Offset(w * 0.10f, h * 0.10f), Offset(w * 0.92f, h * 0.90f), w * 0.22f, StrokeCap.Round); drawLine(Color(0xFFE5484D), Offset(w * 0.10f, h * 0.10f), Offset(w * 0.92f, h * 0.90f), w * 0.11f, StrokeCap.Round) }
}
