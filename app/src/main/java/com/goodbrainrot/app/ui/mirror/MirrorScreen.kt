package com.goodbrainrot.app.ui.mirror

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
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
import com.goodbrainrot.app.BuildConfig
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.AnimalSoundPlayer
import com.goodbrainrot.app.data.Animals
import com.goodbrainrot.app.findActivity
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.DarkEdges
import com.goodbrainrot.app.ui.EyeKey
import com.goodbrainrot.app.ui.KeepFullFrameRate
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.fitGrid
import com.goodbrainrot.app.ui.mascot.MascotMeshes
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.ParentSheet
import com.goodbrainrot.app.ui.parrot.pressed
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.rememberEye
import com.goodbrainrot.app.ui.unbleed
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.launch

private enum class CamSheet { NONE, ASK, BLOCKED }

private fun camAllowed(c: Context) = ContextCompat.checkSelfPermission(c, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

/**
 * Le miroir magique : un animal ou un dinosaure, au choix, fait les mêmes grimaces que l'enfant, en même temps que lui. Rien à réussir : une
 * grimace reconnue fait jaillir des étoiles. Sans caméra (refusée, coupée ou absente), on touche une grimace et l'animal la
 * fait ; à l'enfant de l'imiter. L'image de la caméra n'est jamais montrée, gardée ni envoyée (voir MirrorCamera).
 */
@Composable
internal fun MirrorScreen(onBack: () -> Unit) {
    val context = LocalContext.current; val owner = LocalLifecycleOwner.current
    val eye = rememberEye(front = true); val camera = remember(eye) { MirrorCamera(context, eye) }
    val stage = remember { MascotMeshes.store = File(context.cacheDir, "mascot_${BuildConfig.VERSION_NAME}_3"); MirrorStage().also { it.face = camera::face } }
    remember(camera) { stage.face = camera::face; true }
    val view = remember { MirrorGlView(context, stage) }
    var allowed by remember { mutableStateOf(camAllowed(context)) }
    var wanted by remember { mutableStateOf(true) }              // (un parent peut couper la caméra d'un doigt)
    var front by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf(CamSheet.NONE) }
    var asked by remember { mutableLongStateOf(0L) }
    var broken by remember { mutableStateOf(false) }             // (caméra prise ailleurs, ou processeur non pris en charge)
    var tries by remember { mutableIntStateOf(0) }
    // (prise ailleurs un instant : deux nouveaux essais avant de le dire)
    LaunchedEffect(broken) { if (broken) { if (tries < 2) { tries++; delay(1200); broken = false } else { delay(9000); tries = 3 } } }
    var sees by remember { mutableStateOf(false) }; var alone by remember { mutableStateOf(false) }
    val watching = camera.exists && allowed && wanted && !broken

    var kind by remember { mutableStateOf(Beast.LION) }
    var wish by remember { mutableStateOf<Funny?>(null) }
    val done = remember { mutableStateMapOf<Funny, Boolean>() }
    /** Combien de fois chaque grimace a été refaite : son bouton bondit à chaque fois. */
    val again = remember { mutableStateMapOf<Funny, Int>() }
    var touched by remember { mutableStateOf(false) }
    val pictures = remember { mutableStateMapOf<Pair<Beast, Funny>, ImageBitmap>() }
    remember { Sfx.prefer("vv_roar"); true }
    /** Son cri à lui ; le renard n'en a pas. */
    fun roar() {
        val cry = kind.cry ?: return
        if (cry == ROAR) { AnimalSoundPlayer.stop(); Sfx.play("vv_roar", 0.9f, kind.rate) } else Animals.byKey(cry)?.let { AnimalSoundPlayer.play(context, it, sayNameAfter = false, speakIfMissing = false) }
    }

    // ---- la caméra : l'explication aux parents d'abord, la question du téléphone ensuite, une seule fois
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        allowed = ok
        // (réponse immédiate sans question : le téléphone ne la pose plus, seuls ses réglages peuvent changer ça)
        val silent = !ok && SystemClock.uptimeMillis() - asked < 400 && context.findActivity()?.let { !ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.CAMERA) } == true
        sheet = if (silent) CamSheet.BLOCKED else CamSheet.NONE
    }
    LaunchedEffect(camera) {
        delay(500)
        if (camera.exists && !allowed && !Settings.camAsked() && !Settings.babyMode.value) { Settings.setCamAsked(); sheet = CamSheet.ASK }
    }
    DisposableEffect(owner, camera) {
        val watch = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> view.onResume()
                Lifecycle.Event.ON_RESUME -> { allowed = camAllowed(context); if (allowed && sheet == CamSheet.BLOCKED) sheet = CamSheet.NONE; broken = false; front = true }
                Lifecycle.Event.ON_PAUSE -> { front = false; camera.stop(); AnimalSoundPlayer.stop() }
                Lifecycle.Event.ON_STOP -> view.onPause()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(watch)
        onDispose { owner.lifecycle.removeObserver(watch); camera.stop(); AnimalSoundPlayer.stop(); view.onPause() }
    }
    LaunchedEffect(watching, front, camera) { if (watching && front) camera.start() else camera.stop() }
    LaunchedEffect(camera) {
        val f = FloatArray(FaceMood.COUNT); var away = 0
        while (true) {
            @Suppress("DEPRECATION") view.display?.let { camera.turned(it.rotation) }      // (un demi-tour ne prévient personne)
            if (camera.failed && !broken) broken = true
            if (camera.open) tries = 0
            sees = watching && stage.face(f); away = if (!watching || sees) 0 else away + 200; alone = away > 2_600
            delay(200)
        }
    }

    // ---- une grimace réussie : des étoiles, un saut, et l'étoile sur son bouton ; refaite, elle fait encore réagir l'animal, avec sa note à elle
    val made: (Funny) -> Unit = { f ->
        val new = done[f] != true; val asked2 = wish == f
        if (new || asked2) {
            done[f] = true; if (asked2) wish = null
            val all = done.size == Funny.entries.size && new
            stage.party(if (all) 4 else if (asked2) 2 else 1)
            if (all) SoundEngine.playVictory() else SoundEngine.playChime()
            if (f == Funny.ROAR) roar()
        } else {
            stage.party(1); SoundEngine.playXylo(NOTES[f.ordinal], 700, 0.7f)
            if (f == Funny.ROAR) roar()
        }
        again[f] = (again[f] ?: 0) + 1
    }
    // (en attendant les images du nouvel animal, celles d'avant restent)
    val last = remember { mutableStateMapOf<Funny, ImageBitmap>() }
    remember {
        stage.onMade = { f -> view.post { made(f) } }
        stage.onPicture = { b, f, p -> view.post { val i = p.asImageBitmap(); pictures[b to f] = i; last[f] = i } }
        true
    }
    fun pick(f: Funny) {
        touched = true; stage.show(f); if (watching) wish = f
        if (f == Funny.ROAR) roar() else SoundEngine.playUi()
    }
    KeepFullFrameRate(sees)
    DarkEdges()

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
                            Funny.entries.chunked(fit.cols).forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(gap)) { for (f in row) FunnyKey(f, pictures[kind to f] ?: last[f], fit.w.dp, fit.h.dp, wish == f, done[f] == true, again[f] ?: 0) { pick(f) } }
                            }
                        }
                    }
                    BeastShelf(kind, low, wide >= 600.dp && high >= 600.dp, waiting = Funny.entries.none { (kind to it) in pictures }) { b ->
                        touched = true; if (kind != b) { AnimalSoundPlayer.stop(); kind = b; stage.kind = b; SoundEngine.playWhoosh() } else stage.party(1)
                    }
                }
            }
            val scene: @Composable (Modifier) -> Unit = { mod ->
                // (le mot du haut a sa place à lui : il ne cache jamais la tête)
                Box(mod) { BoxWithConstraints(Modifier.fillMaxSize().padding(top = if (land) 40.dp else 46.dp).onGloballyPositioned { room = it.boundsInWindow() }) {
                    val tall = MirrorStage.tall(maxWidth / maxHeight); val u = maxHeight / tall
                    // toucher l'animal : il se fait tout petit puis rebondit
                    Box(Modifier.offset(maxWidth / 2 - u * 1.1f, maxHeight * (1f - MirrorStage.floor(tall)) - u * 2.9f).size(u * 2.2f, u * 2.9f).pointerInput(Unit) { detectTapGestures { touched = true; stage.poke(); SoundEngine.playZenPop() } })
                    }
                    val hint = when {
                        sheet != CamSheet.NONE -> 0
                        broken && tries == 2 -> R.string.cam_busy
                        watching && alone -> R.string.mirror_where
                        watching && wish != null -> R.string.mirror_turn
                        watching && sees && done.size < 2 -> R.string.mirror_hint
                        !watching && !touched -> R.string.mirror_hint_touch
                        else -> 0
                    }
                    if (hint != 0) Box(Modifier.align(Alignment.TopCenter).padding(top = 10.dp, start = if (land && camera.exists) (if (watching) 122.dp else 198.dp) else 62.dp, end = if (land) 12.dp else if (camera.exists && !watching) 150.dp else 62.dp).menuGlass(20.dp).heightIn(min = 42.dp).padding(horizontal = 16.dp, vertical = 4.dp), contentAlignment = Alignment.Center) { QuizText(stringResource(hint), maxSp = 19f, maxLines = if (watching) 1 else 2) }
                }
            }
            if (land) Row(Modifier.fillMaxSize()) {
                scene(Modifier.weight(1f).fillMaxHeight())
                keys(Modifier.width(minOf(wide * 0.44f, 520.dp)).fillMaxHeight().padding(end = 10.dp, top = 10.dp, bottom = 10.dp))
            } else Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                scene(Modifier.weight(1f).fillMaxWidth())
                keys(Modifier.widthIn(max = 720.dp).fillMaxWidth().height(minOf(high * 0.47f, wide * 0.98f, 640.dp)).padding(start = 10.dp, end = 10.dp, bottom = 10.dp))
            }
            BackButton(onBack = onBack)
            if (camera.exists) {
                val place = Modifier.align(if (land) Alignment.TopStart else Alignment.TopEnd).padding(start = if (land) 58.dp else 0.dp)
                val press = { tries = 0; if (!allowed) sheet = CamSheet.ASK else if (broken) { broken = false; wanted = true } else { wanted = !wanted; wish = null } }
                if (watching) CamKey(true, place, press) else EyeKey(stringResource(R.string.mirror_cam_off), press, place.padding(top = 6.dp, start = 6.dp, end = 10.dp)) { camIcon(false) }
            }
        }
        if (sheet != CamSheet.NONE) {
            val blocked = sheet == CamSheet.BLOCKED
            ParentSheet(
                stringResource(if (blocked) R.string.mirror_blocked else R.string.mirror_why), if (blocked) stringResource(R.string.parrot_settings) else stringResource(R.string.mirror_allow), stringResource(R.string.mirror_without),
                // (épinglé en mode bébé, le téléphone n'ouvre pas ses réglages)
                canYes = !blocked || !Settings.babyMode.value, icon = { camIcon(true) },
                onYes = {
                    if (blocked) {
                        sheet = CamSheet.NONE
                        try { context.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) } catch (_: Exception) { }
                    } else { asked = SystemClock.uptimeMillis(); ask.launch(Manifest.permission.CAMERA) }
                }, onNo = { sheet = CamSheet.NONE })
        }
    }
}

// ------------------------------------------------------------------ les boutons
private fun nameOf(f: Funny) = when (f) {
    Funny.ROAR -> R.string.mirror_roar; Funny.SMILE -> R.string.mirror_smile; Funny.TONGUE -> R.string.mirror_tongue
    Funny.KISS -> R.string.mirror_kiss; Funny.WINK -> R.string.mirror_wink; Funny.SURPRISE -> R.string.mirror_surprise
}
private fun paper(f: Funny) = when (f) {
    Funny.ROAR -> Color(0xFFFFD9B0); Funny.SMILE -> Color(0xFFD3F0C6); Funny.TONGUE -> Color(0xFFFFD6E2)
    Funny.KISS -> Color(0xFFE6D8F7); Funny.WINK -> Color(0xFFCFE6FB); Funny.SURPRISE -> Color(0xFFD5F1EE)
}

/** Une note par grimace, toutes joyeuses ensemble (gamme de cinq notes). */
private val NOTES = doubleArrayOf(523.25, 783.99, 880.0, 1046.5, 1174.66, 1318.51)

@Composable
private fun FunnyKey(f: Funny, picture: ImageBitmap?, w: Dp, h: Dp, wanted: Boolean, done: Boolean, again: Int, onPick: () -> Unit) {
    val jump = remember { Animatable(0f) }
    LaunchedEffect(again) { if (again > 0) { jump.snapTo(1f); jump.animateTo(0f, tween(620)) } }
    val touch = remember { MutableInteractionSource() }; val press = pressed(touch); val name = stringResource(nameOf(f))
    val lift by animateFloatAsState(if (wanted) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 380f), label = "lift")
    val star by animateFloatAsState(if (done) 1f else 0f, spring(dampingRatio = 0.4f, stiffness = 300f), label = "star")
    Box(Modifier.size(w, h).graphicsLayer { val j = jump.value; val k = press * (1f + 0.035f * lift + 0.13f * sin(j * PI.toFloat())); scaleX = k; scaleY = k; rotationZ = (if (f.ordinal % 2 == 0) -1.3f else 1.3f) * lift + 5f * sin(j * 4f * PI.toFloat()) * j }) {
        Column(
            Modifier.fillMaxSize().quizPaper(f.ordinal * 5 + 3, w * 0.18f, color = if (wanted) Color(0xFFFFDC6E) else paper(f), lift = if (wanted) 6.dp else 3.dp)
                .clickable(touch, null, role = Role.Button, onClick = onPick).semantics { contentDescription = name; selected = wanted }.padding(horizontal = w * 0.05f),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
        ) {
            Box(Modifier.weight(1f).fillMaxWidth().padding(top = h * 0.03f), contentAlignment = Alignment.Center) { if (picture != null) Image(picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            Box(Modifier.height(h * 0.21f).padding(bottom = h * 0.035f), contentAlignment = Alignment.Center) { QuizText(name, maxSp = (h.value * 0.135f).coerceIn(11f, 22f), minSp = 8f) }
        }
        if (star > 0.01f) Canvas(Modifier.align(Alignment.TopEnd).padding(w * 0.03f).size(w * 0.24f).graphicsLayer { val j = jump.value; val s = star * (1f + 0.6f * sin(j * PI.toFloat())); scaleX = s; scaleY = s; rotationZ = 12f - 90f * (1f - star) + 360f * j }) { starIcon() }
    }
}

/** Tous les animaux : deux rangées quand il y a la place, sinon une seule qui se fait glisser, fondue aux bords. */
@Composable
private fun BeastShelf(kind: Beast, low: Boolean, roomy: Boolean, waiting: Boolean, onPick: (Beast) -> Unit) {
    val gap = if (low) 6.dp else 8.dp
    if (roomy) Column(Modifier.widthIn(max = 700.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) {
        Beast.entries.chunked(6).forEach { row -> Row(Modifier.fillMaxWidth().height(94.dp), horizontalArrangement = Arrangement.spacedBy(gap)) { for (b in row) BeastKey(b, kind == b, waiting, Modifier.weight(1f).fillMaxHeight()) { onPick(b) } } }
    } else {
        val at = rememberLazyListState(); val scope = rememberCoroutineScope(); val tall = if (low) 64.dp else 84.dp
        LazyRow(
            Modifier.fillMaxWidth().height(tall).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                drawContent(); val w = 22.dp.toPx() / size.width
                drawRect(Brush.horizontalGradient(0f to if (at.canScrollBackward) Color.Transparent else Color.Black, w to Color.Black, 1f - w to Color.Black, 1f to if (at.canScrollForward) Color.Transparent else Color.Black), blendMode = BlendMode.DstIn)
            }, at, horizontalArrangement = Arrangement.spacedBy(gap)
        ) {
            items(Beast.entries, key = { it.name }) { b ->
                BeastKey(b, kind == b, waiting, Modifier.width(tall * 1.10f).fillMaxHeight()) {
                    // (à moitié caché au bord : il vient se montrer en entier)
                    scope.launch { val i = at.layoutInfo.visibleItemsInfo.firstOrNull { it.index == b.ordinal } ?: return@launch; val end = at.layoutInfo.viewportEndOffset; if (i.offset < 0 || i.offset + i.size > end) at.animateScrollToItem(b.ordinal, -(end - i.size) / 2) }
                    onPick(b)
                }
            }
        }
    }
}

@Composable
private fun BeastKey(b: Beast, picked: Boolean, waiting: Boolean, modifier: Modifier, onPick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }; val press = pressed(touch); val name = stringResource(b.title)
    // (le temps de sculpter le nouvel animal, son image respire)
    val breath by animateFloatAsState(if (picked && waiting) 0.86f else 1f, if (picked && waiting) infiniteRepeatable(tween(420), RepeatMode.Reverse) else tween(200), label = "breath")
    Column(
        modifier.graphicsLayer { scaleX = press; scaleY = press }.quizPaper(41 + b.ordinal * 7, 18.dp, color = if (picked) Color(0xFFFFDC6E) else Color(0xFFF3ECFA), lift = if (picked) 4.dp else 2.dp)
            .clickable(touch, null, role = Role.Button, onClick = onPick).semantics { contentDescription = name; selected = picked }.padding(horizontal = 3.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(painterResource(b.icon), null, Modifier.weight(1f).fillMaxWidth().graphicsLayer { scaleX = breath; scaleY = breath }, contentScale = ContentScale.Fit)
        Box(Modifier.fillMaxWidth().height(16.dp), contentAlignment = Alignment.Center) { QuizText(name, maxSp = 13f, minSp = 6f, modifier = Modifier.padding(horizontal = 2.dp)) }
    }
}

@Composable
private fun CamKey(on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val label = stringResource(if (on) R.string.mirror_cam_on else R.string.mirror_cam_off)
    Box(modifier.clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick).semantics { contentDescription = label }.padding(10.dp).menuGlass(14.dp).size(40.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(24.dp)) { camIcon(on) }
    }
}

// ------------------------------------------------------------------ les dessins
private fun DrawScope.camIcon(on: Boolean) {
    val w = size.width; val h = size.height; val ink = if (on) Color(0xFF2E9C68) else Color(0xFF9A8FA8)
    drawRoundRect(ink, Offset(w * 0.32f, h * 0.10f), Size(w * 0.36f, h * 0.26f), CornerRadius(w * 0.09f))
    drawRoundRect(ink, Offset(w * 0.04f, h * 0.22f), Size(w * 0.92f, h * 0.66f), CornerRadius(w * 0.16f))
    drawCircle(Color.White, w * 0.225f, Offset(w * 0.5f, h * 0.55f)); drawCircle(ink, w * 0.13f, Offset(w * 0.5f, h * 0.55f)); drawCircle(Color.White, w * 0.045f, Offset(w * 0.81f, h * 0.36f))
    if (!on) { drawLine(Color.White, Offset(w * 0.10f, h * 0.10f), Offset(w * 0.92f, h * 0.90f), w * 0.22f, StrokeCap.Round); drawLine(Color(0xFFE5484D), Offset(w * 0.10f, h * 0.10f), Offset(w * 0.92f, h * 0.90f), w * 0.11f, StrokeCap.Round) }
}

private fun DrawScope.starIcon() {
    val p = Path(); val c = center; val r = size.minDimension * 0.44f
    for (i in 0 until 10) { val a = (-90f + 36f * i) * PI.toFloat() / 180f; val q = if (i % 2 == 0) r else r * 0.52f; val x = c.x + q * cos(a); val y = c.y + q * sin(a); if (i == 0) p.moveTo(x, y) else p.lineTo(x, y) }
    p.close(); drawPath(p, Color(0xFFB87414), style = Stroke(r * 0.34f, join = StrokeJoin.Round)); drawPath(p, Color(0xFFFFC533), style = Stroke(r * 0.14f, join = StrokeJoin.Round)); drawPath(p, Color(0xFFFFC533))
}
