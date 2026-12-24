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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.BrainRotSfx
import com.goodbrainrot.app.audio.FunPlayer
import com.goodbrainrot.app.audio.FunVoice
import com.goodbrainrot.app.data.Animal
import com.goodbrainrot.app.data.Animals
import com.goodbrainrot.app.data.animalsWithSound
import com.goodbrainrot.app.findActivity
import com.goodbrainrot.app.ui.AnimalVisual
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.DarkEdges
import com.goodbrainrot.app.ui.KeepFullFrameRate
import com.goodbrainrot.app.ui.QuizInk
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.fitGrid
import com.goodbrainrot.app.ui.mascot.Mascot
import com.goodbrainrot.app.ui.mascot.MascotDraw
import com.goodbrainrot.app.ui.mascot.MascotFinger
import com.goodbrainrot.app.ui.mascot.MascotLines
import com.goodbrainrot.app.ui.mascot.MascotThumbs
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
 * Le perroquet farceur : l'enfant parle, BrainRot tend l'oreille, puis répète avec une drôle de voix. Rien à réussir.
 * Sans micro (refusé, coupé ou absent), elle joue avec des phrases que l'appli sait déjà dire.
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

    val pictures = remember { mutableStateMapOf<FunVoice, ImageBitmap>() }
    LaunchedEffect(Unit) { for (v in FunVoice.entries) VoicePictures.load(context, v)?.let { pictures[v] = it } }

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
            val keys: @Composable (Modifier) -> Unit = { mod ->
                Column(mod.menuGlass(28.dp).padding(if (low) 8.dp else 12.dp), verticalArrangement = Arrangement.spacedBy(if (low) 8.dp else 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        val gap = if (low) 7.dp else 10.dp
                        val fit = remember(maxWidth, maxHeight) { fitGrid(6, maxWidth.value, maxHeight.value, gap.value, 0.94f, 210f, 2) }
                        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                            FunVoice.entries.chunked(fit.cols).forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                                    for (v in row) VoiceKey(v, pictures[v], fit.w.dp, fit.h.dp, v == brain.voice) { touched = true; brain.pick(v) }
                                }
                            }
                        }
                    }
                    Row(Modifier.widthIn(max = 460.dp).fillMaxWidth().height(if (low) 48.dp else 58.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        WideKey(stringResource(R.string.parrot_again), brain.canRepeat, Modifier.weight(1f).fillMaxHeight()) { brain.again() }
                        if (pool.isNotEmpty()) GameKey(card >= 0, Modifier.width(if (low) 60.dp else 72.dp).fillMaxHeight()) { touched = true; if (card >= 0) { card = -1; brain.hush() } else next() }
                    }
                }
            }
            val scene: @Composable (Modifier) -> Unit = { mod ->
                BoxWithConstraints(mod.onGloballyPositioned { room = it.boundsInWindow() }) {
                    val tall = ParrotStage.tall(maxWidth / maxHeight); val u = maxHeight / tall
                    MascotTouch(stage.mascot, Modifier.offset(maxWidth / 2 + u * (ParrotStage.BODY_X - 1.25f), maxHeight * (1f - ParrotStage.floor(tall)) - u * 2.35f).size(u * 2.5f, u * 2.4f)) { tickled ->
                        touched = true
                        val now = SystemClock.uptimeMillis()
                        if (tickled && !brain.busy && now - spoke > 4_500) { spoke = now; brain.sample(lines = MascotLines.TOUCH) }
                        else if (!tickled && !brain.busy) { brain.noise(450); BrainRotSfx.squeeze(Random.nextInt(1, 6)) }
                    }
                    if (card >= 0) AnimalCard(pool[card % pool.size], minOf(maxWidth * 0.30f, maxHeight * (if (land) 0.40f else 0.26f), 190.dp), Modifier.align(Alignment.TopEnd).padding(top = if (land) 8.dp else 62.dp, end = 10.dp), { play(card) }, { next() })
                    val hint = when {
                        sheet != Sheet.NONE -> 0
                        hearing -> R.string.parrot_listening
                        card >= 0 && listening && !talking -> R.string.parrot_turn
                        listening && brain.repeated < 2 && !talking -> R.string.parrot_hint
                        !listening && !touched -> R.string.parrot_hint_touch
                        else -> 0
                    }
                    if (hint != 0) {
                        // (couché, la carte prend le haut : le mot passe en bas)
                        val under = land && card >= 0
                        Box(Modifier.align(if (under) Alignment.BottomCenter else Alignment.TopCenter).padding(top = 10.dp, bottom = 8.dp, start = if (under) 12.dp else if (land && hasMic) 122.dp else 62.dp, end = if (land) 12.dp else 62.dp).menuGlass(20.dp).height(42.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) { QuizText(stringResource(hint), maxSp = 19f) }
                    }
                }
            }
            if (land) Row(Modifier.fillMaxSize()) {
                scene(Modifier.weight(1f).fillMaxHeight())
                keys(Modifier.width(minOf(wide * 0.44f, 520.dp)).fillMaxHeight().padding(end = 10.dp, top = 10.dp, bottom = 10.dp))
            } else Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                scene(Modifier.weight(1f).fillMaxWidth())
                keys(Modifier.widthIn(max = 720.dp).fillMaxWidth().height(minOf(high * 0.47f, wide * 0.94f, 600.dp)).padding(start = 10.dp, end = 10.dp, bottom = 10.dp))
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

// ------------------------------------------------------------------ les images des voix
/** La mascotte déguisée en chaque voix, photographiée une fois par le même rendu 3D. */
private object VoicePictures {
    suspend fun load(context: Context, v: FunVoice): ImageBitmap? {
        val phones = ParrotProps.phones(); val look = ParrotProps.look(v, phones)
        val meshes = look.disguise.extras.map { it.mesh } + (if (v == FunVoice.GIANT) listOf(ParrotProps.VILLAGE) else emptyList())
        val dress: (Mascot) -> Unit = { it.disguise = look.disguise }
        val shot = when (v) {
            FunVoice.HELIUM -> MascotThumbs.Shot(tall = 3.95f, dress = dress)
            FunVoice.GIANT -> MascotThumbs.Shot(tall = 4.25f, scale = 1.24f, dress = dress, around = { gl, vp, x, y, z ->
                val m = FloatArray(16); MascotDraw.id(m); gl.prop(ParrotProps.VILLAGE, m, ParrotProps.VILLAGE_COLORS, vp, x, y, z)
            })
            FunVoice.ECHO -> MascotThumbs.Shot(tall = 4.10f, scale = 0.92f, dress = dress, around = { gl, vp, x, y, z ->
                for ((i, s) in floatArrayOf(-1f, 1f).withIndex()) {
                    val e = Mascot(8L + i); e.disguise = ParrotProps.look(v, phones).disguise; e.presence = 1f; e.enter(); repeat(150) { e.look(-s * 0.5f, 0f); e.update(1f / 60f) }
                    val k = 0.52f; val px = s * 1.28f; val py = 1.62f; val pz = -1.3f; val own = vp.copyOf(); MascotDraw.translate(own, px, py, pz); MascotDraw.scale(own, k)
                    gl.draw(e, own, (x - px) / k, (y - py) / k, (z - pz) / k, 0.02f, false)
                }
            })
            FunVoice.MOUSE -> MascotThumbs.Shot(tall = 3.45f, dress = dress)
            else -> MascotThumbs.Shot(tall = 3.25f, dress = dress)
        }
        return MascotThumbs.portrait(context, "parrot_${v.name}", meshes, shot)
    }
}

private fun paper(v: FunVoice) = when (v) {
    FunVoice.MOUSE -> Color(0xFFE6D8F7); FunVoice.ROBOT -> Color(0xFFCFE6FB); FunVoice.BEAR -> Color(0xFFFFE0B8)
    FunVoice.GIANT -> Color(0xFFD3F0C6); FunVoice.HELIUM -> Color(0xFFFFD6E2); FunVoice.ECHO -> Color(0xFFD9D9FA)
}
private fun nameOf(v: FunVoice) = when (v) {
    FunVoice.MOUSE -> R.string.parrot_mouse; FunVoice.ROBOT -> R.string.parrot_robot; FunVoice.BEAR -> R.string.parrot_bear
    FunVoice.GIANT -> R.string.parrot_giant; FunVoice.HELIUM -> R.string.parrot_helium; FunVoice.ECHO -> R.string.parrot_echo
}

// ------------------------------------------------------------------ les boutons
/** S'enfonce sous le doigt et revient en rebondissant. */
@Composable
internal fun pressed(touch: MutableInteractionSource): Float {
    val down by touch.collectIsPressedAsState()
    return animateFloatAsState(if (down) 0.91f else 1f, spring(dampingRatio = 0.42f, stiffness = 520f), label = "press").value
}

@Composable
private fun VoiceKey(v: FunVoice, picture: ImageBitmap?, w: Dp, h: Dp, picked: Boolean, onPick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }; val press = pressed(touch); val name = stringResource(nameOf(v))
    val lift by animateFloatAsState(if (picked) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 380f), label = "lift")
    Column(
        Modifier.size(w, h).graphicsLayer { val k = press * (1f + 0.035f * lift); scaleX = k; scaleY = k; rotationZ = (if (v.ordinal % 2 == 0) -1.3f else 1.3f) * lift }
            .quizPaper(v.ordinal * 5 + 2, w * 0.18f, color = if (picked) Color(0xFFFFDC6E) else paper(v), lift = if (picked) 6.dp else 3.dp)
            .clickable(touch, null, role = Role.Button, onClick = onPick).semantics { contentDescription = name; selected = picked }.padding(horizontal = w * 0.05f),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Box(Modifier.weight(1f).fillMaxWidth().padding(top = h * 0.03f), contentAlignment = Alignment.Center) { if (picture != null) Image(picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
        Box(Modifier.height(h * 0.21f).padding(bottom = h * 0.035f), contentAlignment = Alignment.Center) { QuizText(name, maxSp = (h.value * 0.135f).coerceIn(11f, 22f), minSp = 8f) }
    }
}

@Composable
private fun WideKey(label: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }; val press = pressed(touch)
    Row(
        modifier.graphicsLayer { scaleX = press; scaleY = press; alpha = if (enabled) 1f else 0.45f }.quizPaper(41, 20.dp, color = Color(0xFF3FB673), lift = 3.dp)
            .clickable(touch, null, role = Role.Button) { if (enabled) onClick() }.padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
    ) {
        Canvas(Modifier.size(28.dp)) { againIcon() }
        QuizText(label, maxSp = 21f, color = Color.White, modifier = Modifier.weight(1f, fill = false))
    }
}

/** Le jeu des animaux : une patte. */
@Composable
private fun GameKey(on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }; val press = pressed(touch); val label = stringResource(R.string.parrot_game)
    Box(
        modifier.graphicsLayer { scaleX = press; scaleY = press }.quizPaper(57, 20.dp, color = if (on) Color(0xFFFFDC6E) else Color(0xFFFF9A5C), lift = 3.dp)
            .clickable(touch, null, role = Role.Button, onClick = onClick).semantics { contentDescription = label; selected = on },
        contentAlignment = Alignment.Center
    ) { Canvas(Modifier.size(34.dp)) { paw(if (on) Color(0xFFB5561B) else Color.White) } }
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

/** Une phrase pour les parents, avant la question du téléphone. */
@Composable
internal fun ParentSheet(why: String, yes: String, no: String, canYes: Boolean, icon: DrawScope.() -> Unit, onYes: () -> Unit, onNo: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0x99201536)).clickable(remember { MutableInteractionSource() }, null) { }.unbleed().padding(18.dp), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 500.dp).quizPaper(23, 28.dp, lift = 10.dp).verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Canvas(Modifier.size(30.dp)) { icon() }
                QuizText(stringResource(R.string.parrot_parents), maxSp = 22f)
            }
            QuizText(why, maxSp = 17f, minSp = 13f, maxLines = 9, weight = FontWeight.Medium)
            if (canYes) SheetKey(yes, Color(0xFF3FB673), Color.White, onYes)
            SheetKey(no, Color(0xFFEDE6F5), QuizInk, onNo)
        }
    }
}

@Composable
private fun SheetKey(label: String, color: Color, ink: Color, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min = 50.dp).quizPaper(label.length, 18.dp, color = color, lift = 2.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
        QuizText(label, maxSp = 18f, color = ink, weight = FontWeight.Bold)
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

private fun DrawScope.micIcon(on: Boolean) {
    val w = size.width; val h = size.height; val ink = if (on) Color(0xFF2E9C68) else Color(0xFF9A8FA8); val s = Stroke(w * 0.10f, cap = StrokeCap.Round)
    drawRoundRect(ink, Offset(w * 0.34f, h * 0.04f), Size(w * 0.32f, h * 0.54f), CornerRadius(w * 0.16f))
    drawArc(ink, 0f, 180f, false, Offset(w * 0.19f, h * 0.18f), Size(w * 0.62f, h * 0.58f), style = s)
    drawLine(ink, Offset(w * 0.5f, h * 0.78f), Offset(w * 0.5f, h * 0.94f), w * 0.10f, StrokeCap.Round); drawLine(ink, Offset(w * 0.32f, h * 0.95f), Offset(w * 0.68f, h * 0.95f), w * 0.10f, StrokeCap.Round)
    if (!on) { drawLine(Color.White, Offset(w * 0.10f, h * 0.10f), Offset(w * 0.92f, h * 0.90f), w * 0.22f, StrokeCap.Round); drawLine(Color(0xFFE5484D), Offset(w * 0.10f, h * 0.10f), Offset(w * 0.92f, h * 0.90f), w * 0.11f, StrokeCap.Round) }
}
