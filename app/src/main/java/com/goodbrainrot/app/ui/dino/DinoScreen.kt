package com.goodbrainrot.app.ui.dino

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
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
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.GameMusic
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.AgeRules
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.KeepFullFrameRate
import com.goodbrainrot.app.ui.PurseChip
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.Routes
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.toy.ToyView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private val INK = Color(0xFF3D3550)
private val LEAF = Brush.verticalGradient(listOf(Color(0xFF7BE3A0), Color(0xFF35B56A)))
private fun granted(c: Context) = c.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

/**
 * Un dinosaure à la maison. L'enfant pose un œuf sur le tapis, toque dessus, et un bébé dinosaure à sa vraie taille en sort :
 * il vient quand on l'appelle, mange dans la main, se fait gratter. Avec la caméra, il est dans la vraie pièce ; sans elle
 * (refusée, absente, ou choix du parent), le même animal vit dans un salon dessiné.
 */
@Composable
fun DinoScreen(onBack: () -> Unit, onOpenActivity: (String) -> Unit) {
    val context = LocalContext.current; val scope = rememberCoroutineScope()
    val rules = remember { AgeRules.of(Profiles.current().age).dino }
    val can = remember { SensorPose.works(context) }
    var kind by remember { mutableStateOf(DinoStory.kind) }
    val scene = remember { DinoScene(kind, rules.knocks) }
    val view = remember { ToyView(context, scene) }
    // la caméra ne sert que si un parent l'a choisie ET qu'elle est permise ; sinon on repose la question une fois par ouverture
    var cam by remember { mutableStateOf(can && DinoStory.place == "cam" && granted(context)) }
    var asking by remember { mutableStateOf(can && !cam && DinoStory.place != "room") }
    var pose by remember { mutableStateOf<SensorPose?>(null) }
    var stage by remember { mutableStateOf(Stage.SEEK) }
    var real by remember { mutableStateOf(false) }
    var leaf by remember { mutableStateOf(false) }
    var asleep by remember { mutableStateOf(false) }
    var away by remember { mutableFloatStateOf(Float.NaN) }
    var fact by remember { mutableStateOf<Fact?>(null) }; var told by remember { mutableIntStateOf(0) }; var last by remember { mutableStateOf<String?>(null) }; var fresh by remember { mutableStateOf(false) }
    var warn by remember { mutableStateOf(false) }; var warned by remember { mutableStateOf(false) }
    var album by remember { mutableStateOf(false) }; var photos by remember { mutableIntStateOf(DinoAlbum.list().size) }
    var failed by remember { mutableStateOf(false) }; var ready by remember { mutableStateOf(false) }
    val flash = remember { Animatable(0f) }
    KeepFullFrameRate()

    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> DinoStory.place = if (ok) "cam" else "room"; cam = ok; asking = false; view.preserveEGLContextOnPause = true }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(cam) {
        if (cam) { val c = DinoCamera(context); val p = SensorPose(context, c) { @Suppress("DEPRECATION") (view.display?.rotation ?: 0) }; scene.source(p, c); pose = p; if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) p.start() }
        else scene.source(null, null)
        view.keepScreenOn = cam
        onDispose { pose?.stop(); pose = null }
    }
    DisposableEffect(owner) {
        Sfx.prefer("gz_", "gt_leaf", "vv_", "br_squeeze", "powerup"); GameMusic.playRes(context, R.raw.gz_lofi)
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_PAUSE) { pose?.stop(); view.onPause() }
            if (e == Lifecycle.Event.ON_RESUME) { view.onResume(); if (cam && !granted(context)) cam = false else pose?.start() } }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs); pose?.stop(); view.onPause(); GameMusic.stop(); Tts.stop() }
    }
    // (pendant la question d'Android, l'image 3D rend sa mémoire : voir preserveEGLContextOnPause)
    LaunchedEffect(ready, asking) { if (ready && !asking) scene.spare() }
    LaunchedEffect(Unit) { var w = 0; while (!scene.failed && scene.frames < 3 && w < 15000) { delay(30); w += 30 }; failed = scene.failed; ready = true }
    // téléphone modeste : on dessine un peu moins fin plutôt que de perdre en fluidité
    LaunchedEffect(ready) {
        if (!ready || failed) return@LaunchedEffect
        var k = 1f; scene.pace = 16f; delay(2500)
        while (k > 0.60f) { delay(1500); if (scene.pace > 20f && view.width > 0) { k *= 0.86f; val s = k * minOf(1f, kotlin.math.sqrt(1_700_000f / (view.width.toFloat() * view.height))); view.holder.setFixedSize((view.width * s).toInt(), (view.height * s).toInt()); scene.pace = 17f; delay(1500) } }
    }

    fun tell(hatching: Boolean) { val f = DinoStory.next(kind, rules.facts, DinoStory.known, last, hatching) { Random.nextInt(it) }; last = f.key; fresh = DinoStory.learn(f); if (fresh) Settings.addCoins(Rewards.DINO_FACT); fact = f; told++ }
    fun snap() {
        val r = view.holder.surfaceFrame; if (r.width() <= 0) return; val b = Bitmap.createBitmap(r.width(), r.height(), Bitmap.Config.ARGB_8888)
        Sfx.play("vv_ui_confirm", 0.6f); Haptics.tap(context); scope.launch { flash.snapTo(0.85f); flash.animateTo(0f, tween(420)) }
        try { PixelCopy.request(view, b, { ok -> if (ok == PixelCopy.SUCCESS) scope.launch { withContext(Dispatchers.IO) { DinoAlbum.save(b) }; photos = DinoAlbum.list().size } }, Handler(Looper.getMainLooper())) } catch (_: IllegalArgumentException) {}
    }
    /** L'enfant appuie : le petit se tourne, sourit, et la photo se prend. */
    fun shoot() { if (DinoAlbum.full()) album = true else scene.smile() }
    // la scène raconte ce qui s'y passe : bruits, vibrations, moments où l'on apprend quelque chose
    LaunchedEffect(Unit) {
        var quiet = 0
        while (true) {
            withFrameNanos { }
            stage = scene.stage; real = scene.real; leaf = scene.leafOut; asleep = scene.mood == Mood.SLEEP; val a = scene.away; away = if (a.isNaN()) a else (a / 5f).toInt() * 5f
            if (scene.lost && cam) cam = false
            quiet++
            while (true) { when (scene.cues.poll() ?: break) {
                Cue.KNOCK -> { Sfx.play("gz_tchak", 0.7f, 1.1f + Random.nextFloat() * 0.2f); Haptics.tap(context) }
                Cue.CRACK -> { Sfx.play("gz_bamboo", 0.8f, 1.2f); SoundEngine.playMagic(); Haptics.success(context) }
                Cue.HATCHED -> { if (DinoStory.born(kind)) Settings.addCoins(Rewards.DINO_HATCH); Sfx.play("br_squeeze", 0.5f, 1.5f); tell(true); quiet = 0 }
                Cue.STEP -> Sfx.play("vv_land", 0.07f, 1.3f + Random.nextFloat() * 0.3f)
                Cue.SNIFF -> Sfx.play("gz_swish", 0.16f, 1.6f)
                Cue.MUNCH -> { Sfx.play(listOf("gz_chew", "gz_chew_2", "gz_chew_3").random(), 0.8f, 0.95f + Random.nextFloat() * 0.15f); Haptics.tap(context) }
                Cue.YUM -> Sfx.play("vv_pick2", 0.5f)
                Cue.COO -> Sfx.play("br_squeeze", 0.35f, 1.25f + Random.nextFloat() * 0.3f)
                Cue.HOP -> Sfx.play("vv_jump", 0.22f, 1.4f)
                Cue.YAWN -> Sfx.play("br_squeeze", 0.3f, 0.7f)
                Cue.SHAKE -> Sfx.play("gt_leaf", 0.5f, 0.9f)
                Cue.SMILE -> snap()
                Cue.FACT -> if (quiet > 500) { quiet = 0; tell(false) }
            } }
        }
    }
    val line = fact?.let { stringResource(it.text) }
    LaunchedEffect(told) { if (told > 0 && line != null) { Tts.speak(line); delay(7500); fact = null } }
    val watch = stringResource(R.string.dino_watch)
    LaunchedEffect(real) { if (real && !warned) { warned = true; warn = true; Tts.speak(watch); delay(4500); warn = false } }
    BackHandler(album) { album = false }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight; val low = maxHeight < 420.dp; val big = min(maxWidth.value, maxHeight.value) >= 600f; val btn = if (big) 84.dp else if (maxHeight < 380.dp) 53.dp else if (low) 58.dp else 68.dp; val w = maxWidth; val h = maxHeight
        Box(Modifier.bleed().fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFF7EEE2), Color(0xFFE9CDA4))))) {
            if (!failed) AndroidView(factory = { view.also { it.onResume() } }, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitEachGesture {
                val d = awaitFirstDown()
                val nx = { o: Offset -> o.x / size.width }; val ny = { o: Offset -> o.y / size.height }
                scene.down(nx(d.position), ny(d.position)); var two = false; var at = d.position
                while (true) { val e = awaitPointerEvent(); val on = e.changes.filter { it.pressed }; if (on.size >= 2) { two = true; scene.pinch(e.calculateZoom()) }
                    if (on.isEmpty()) break; if (!two) { at = on[0].position; scene.move(nx(at), ny(at)) } }
                if (!two) scene.up(nx(at), ny(at)) } }.clearAndSetSemantics { })
            if (flash.value > 0.01f) Box(Modifier.fillMaxSize().alpha(flash.value).background(Color.White))
        }
        if (failed) Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { Box(Modifier.quizPaper(5, 24.dp).padding(24.dp)) { QuizText(stringResource(R.string.dino_no_gl), 22f, maxLines = 4) } }

        // ---- en haut : retour, bourse, caméra ou salon, album
        Row(Modifier.fillMaxWidth().padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BackButton(onBack = { if (album) album = false else onBack() })
            Spacer(Modifier.weight(1f))
            PurseChip(height = 42.dp) { onOpenActivity(Routes.album()) }
            if (can && !failed) Small(stringResource(if (cam) R.string.dino_room else R.string.dino_use_camera), {
                Sfx.play("vv_ui_select", 0.5f); if (cam) { DinoStory.place = "room"; cam = false } else if (granted(context)) { DinoStory.place = "cam"; cam = true } else asking = true
            }) { if (cam) sofa() else lens() }
            if (photos > 0) Small(stringResource(R.string.dino_photos), { album = true }) { pictures() }
        }

        if (!failed && !asking && ready) {
            // ---- l'indication du moment, courte
            val tip = when { warn -> null; fact != null -> null; cam && !real -> null; stage == Stage.SEEK -> if (real) R.string.dino_point else null; stage == Stage.AIM -> R.string.dino_tap; stage == Stage.EGG -> R.string.dino_knock; !away.isNaN() -> R.string.dino_find; else -> null }
            val top = if (wide && w > 640.dp) 8.dp else 62.dp
            Box(Modifier.fillMaxWidth().padding(top = top, start = if (top == 8.dp) 70.dp else 14.dp, end = if (top == 8.dp) 230.dp else 14.dp), contentAlignment = Alignment.TopCenter) {
                if (warn) Row(Modifier.quizPaper(23, 20.dp, color = Color(0xFFFFE9A8)).padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Canvas(Modifier.size(30.dp)) { feet() }; QuizText(watch, 21f, Modifier.weight(1f, fill = false), maxLines = 2, color = INK) }
                else if (tip != null) Box(Modifier.menuGlass(18.dp).padding(horizontal = 18.dp, vertical = 9.dp)) { QuizText(stringResource(tip), 20f, maxLines = 2, color = INK) }
                androidx.compose.animation.AnimatedVisibility(fact != null && !warn, enter = scaleIn(spring(dampingRatio = 0.6f, stiffness = 350f), 0.7f) + fadeIn(), exit = scaleOut(tween(160), 0.9f) + fadeOut(tween(160))) {
                    val f = remember { fact }; val s = f?.let { stringResource(it.text) } ?: ""
                    Row(Modifier.widthIn(max = 520.dp).quizPaper(41, 24.dp, lift = 7.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { Tts.speak(s) }.padding(horizontal = 16.dp, vertical = if (low) 8.dp else 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Canvas(Modifier.size(if (low) 32.dp else 40.dp)) { bone() }
                        QuizText(s, if (low) 18f else 21f, Modifier.weight(1f, fill = false), maxLines = 3, color = INK)
                        if (fresh) Row(verticalAlignment = Alignment.CenterVertically) { QuizText("+${Rewards.DINO_FACT}", 17f, color = Color(0xFFC77700)); Canvas(Modifier.size(20.dp)) { coin() } }
                    }
                }
            }
            if (!away.isNaN() && stage != Stage.SEEK && stage != Stage.AIM) Pointer(away, w, h)

            // ---- en bas : choisir l'œuf, puis les gestes
            if (stage == Stage.SEEK || stage == Stage.AIM) Row(Modifier.align(Alignment.BottomCenter).padding(bottom = if (low) 8.dp else 18.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                for (s in Species.entries) { val on = s == kind; val name = stringResource(if (s == Species.TRI) R.string.dino_tri else R.string.dino_dip)
                    Column(Modifier.quizPaper(60 + s.ordinal, 22.dp, color = if (on) Color(0xFFFFEFB0) else Color(0xFFFFFBF2), lift = if (on) 7.dp else 3.dp).then(if (on) Modifier.border(3.dp, Color(0xFFFFB31F), RoundedCornerShape(22.dp)) else Modifier)
                        .clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { if (!on) { kind = s; DinoStory.kind = s; scene.choose(s); Sfx.play("vv_pick1", 0.5f) }; Tts.speak(name) }.padding(horizontal = 12.dp, vertical = 6.dp).widthIn(min = 96.dp, max = 140.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Canvas(Modifier.size(if (low) 38.dp else 52.dp)) { egg(Plan.of(s)) }; QuizText(name, 16f, color = INK) } }
            }
            if (stage == Stage.ALIVE) {
                val acts: @Composable () -> Unit = {
                    Round(stringResource(R.string.dino_call), btn, Color(0xFFFFE08A), 71, { scene.call(); Sfx.play("vv_pick3", 0.5f, 1.2f) }) { bell() }
                    Round(stringResource(R.string.dino_leaf), btn, if (leaf) Color(0xFFFFB31F) else Color(0xFFD6F3C2), 72, { scene.leaf(!leaf); Sfx.play("gt_leaf", 0.6f, 1.2f) }) { leaves() }
                    Round(stringResource(R.string.dino_photo), btn, Color(0xFFCFE9FF), 73, { shoot() }) { lens() }
                    Round(stringResource(R.string.dino_new_egg), btn, Color(0xFFFFDCE6), 74, { fact = null; scene.again(); Sfx.play("vv_ui_back", 0.5f) }) { egg(Plan.of(if (kind == Species.TRI) Species.DIP else Species.TRI)) }
                }
                if (wide) Column(Modifier.align(Alignment.CenterEnd).padding(end = 14.dp, top = if (low) 52.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(if (low) 5.dp else 14.dp)) { acts() }
                else Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(if (w < 370.dp) 10.dp else 16.dp)) { acts() }
            }
        }
        if (asking && ready && !failed) Ask(low, onCamera = { if (granted(context)) { DinoStory.place = "cam"; cam = true; asking = false } else { view.preserveEGLContextOnPause = false; ask.launch(Manifest.permission.CAMERA) } }, onRoom = { DinoStory.place = "room"; asking = false })
        if (album) Album({ photos = DinoAlbum.list().size }) { album = false }
    }
}

/** La question au parent : une phrase, deux boutons. Jamais reposée toute seule après un « non ». */
@Composable
private fun Ask(low: Boolean, onCamera: () -> Unit, onRoom: () -> Unit) {
    Box(Modifier.bleed().fillMaxSize().background(Color(0x66302418)).clickable(remember { MutableInteractionSource() }, null) { }.clearAndSetSemantics { })
    Box(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = if (low) 8.dp else 66.dp, bottom = if (low) 8.dp else 16.dp), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 520.dp).quizPaper(12, 28.dp, lift = 9.dp).padding(horizontal = 20.dp, vertical = if (low) 10.dp else 18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (low) 7.dp else 13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Image(painterResource(R.drawable.dino_home_icon), null, Modifier.size(if (low) 58.dp else 92.dp)); QuizText(stringResource(R.string.activity_dino), if (low) 23f else 28f, Modifier.weight(1f, fill = false), maxLines = 2, color = INK) }
            QuizText(stringResource(R.string.dino_parent), if (low) 15f else 17f, maxLines = 6, weight = androidx.compose.ui.text.font.FontWeight.Bold, color = INK.copy(alpha = 0.85f))
            if (low) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Choice(stringResource(R.string.dino_room), false, Modifier.weight(1f), onRoom) { sofa() }; Choice(stringResource(R.string.dino_use_camera), true, Modifier.weight(1f), onCamera) { lens() } }
            else { Choice(stringResource(R.string.dino_use_camera), true, Modifier.fillMaxWidth(), onCamera) { lens() }; Choice(stringResource(R.string.dino_room), false, Modifier.fillMaxWidth(), onRoom) { sofa() } }
        }
    }
}
@Composable
private fun Choice(label: String, main: Boolean, modifier: Modifier, onClick: () -> Unit, art: DrawScope.() -> Unit) {
    val pill = RoundedCornerShape(50)
    Row(modifier.heightIn(min = 56.dp).shadow(4.dp, pill).background(if (main) LEAF else Brush.verticalGradient(listOf(Color.White, Color(0xFFF3EAD8))), pill).border(2.dp, Color.White, pill).clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick).padding(horizontal = 18.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
        Canvas(Modifier.size(30.dp)) { art() }; QuizText(label, 20f, Modifier.weight(1f, fill = false), maxLines = 2, color = if (main) Color.White else INK)
    }
}

@Composable
private fun Round(label: String, s: Dp, color: Color, seed: Int, onClick: () -> Unit, art: DrawScope.() -> Unit) {
    Box(Modifier.size(s).quizPaper(seed, s / 2, color = color, lift = 6.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) { Canvas(Modifier.size(s * 0.62f)) { art() } }
}
@Composable
private fun Small(label: String, onClick: () -> Unit, art: DrawScope.() -> Unit) {
    Box(Modifier.size(48.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) { Box(Modifier.size(42.dp).menuGlass(14.dp), contentAlignment = Alignment.Center) { Canvas(Modifier.size(28.dp)) { art() } } }
}
/** Une flèche au bord de l'écran, du côté où se trouve l'animal. */
@Composable
private fun Pointer(deg: Float, w: Dp, h: Dp) {
    val a = deg * PI.toFloat() / 180f; val x = w / 2 - 46.dp; val y = h / 2 - 130.dp
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Box(Modifier.offset(x * cos(a), y * sin(a)).size(56.dp).shadow(5.dp, CircleShape).background(Color(0xFFFFB31F), CircleShape).border(3.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(28.dp).graphicsLayer { rotationZ = deg }) { val s = size.width; drawPath(Path().apply { moveTo(s * 0.12f, s / 2); lineTo(s * 0.86f, s / 2); moveTo(s * 0.54f, s * 0.16f); lineTo(s * 0.88f, s / 2); lineTo(s * 0.54f, s * 0.84f) }, Color.White, style = Stroke(s * 0.17f, cap = StrokeCap.Round, join = StrokeJoin.Round)) } } }
}

// ---------------------------------------------------------------------------
// Les photos
// ---------------------------------------------------------------------------
@Composable
private fun Album(onChange: () -> Unit, onClose: () -> Unit) {
    var all by remember { mutableStateOf(DinoAlbum.list()) }; var open by remember { mutableStateOf<File?>(null) }
    BackHandler { if (open != null) open = null else onClose() }
    Box(Modifier.bleed().fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFFFF3DC), Color(0xFFF4D9B4)))).clickable(remember { MutableInteractionSource() }, null) { })
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) { BackButton(onBack = { if (open != null) open = null else onClose() }); QuizText(stringResource(R.string.dino_photos), 24f, color = INK) }
        val f = open
        if (f != null) Column(Modifier.fillMaxSize().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { picture(f, 1000)?.let { Image(it, null, Modifier.quizPaper(8, 10.dp, color = Color.White).padding(8.dp), contentScale = ContentScale.Fit) } }
            Hold(stringResource(R.string.dino_hold)) { if (f.delete()) { all = DinoAlbum.list(); onChange(); open = null } }
        } else if (all.isEmpty()) Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { QuizText(stringResource(R.string.dino_no_photo), 22f, maxLines = 3, color = INK) }
        else LazyVerticalGrid(GridCells.Adaptive(138.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(all, key = { it.name }) { p -> Box(Modifier.aspectRatio(0.86f).quizPaper(p.name.hashCode() and 63, 8.dp, color = Color.White).clickable(role = Role.Image) { open = p }.padding(7.dp)) { picture(p, 260)?.let { Image(it, null, Modifier.fillMaxSize().clip(RoundedCornerShape(4.dp)), contentScale = ContentScale.Crop) } } }
        }
    }
}
@Composable
private fun picture(f: File, side: Int): ImageBitmap? = produceState<ImageBitmap?>(null, f, side) { value = withContext(Dispatchers.IO) { DinoAlbum.load(f, side)?.asImageBitmap() } }.value
/** Effacer demande de garder le doigt posé une seconde : jamais par accident. */
@Composable
private fun Hold(label: String, onDone: () -> Unit) {
    val k = remember { Animatable(0f) }; val scope = rememberCoroutineScope()
    Row(Modifier.quizPaper(17, 22.dp, color = Color(0xFFFFE3DC)).semantics { contentDescription = label }.pointerInput(Unit) { detectTapGestures(onPress = { val j = scope.launch { k.animateTo(1f, tween(1100)); onDone() }; tryAwaitRelease(); j.cancel(); k.snapTo(0f) }) }.padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Canvas(Modifier.size(34.dp)) { bin(); drawArc(Color(0xFFE5533D), -90f, 360f * k.value, false, style = Stroke(size.width * 0.1f, cap = StrokeCap.Round)) }; QuizText(label, 17f, Modifier.weight(1f, fill = false), maxLines = 2, color = INK)
    }
}

// ---------------------------------------------------------------------------
// Petits dessins
// ---------------------------------------------------------------------------
private fun DrawScope.ink(w: Float = 0.08f) = Stroke(size.width * w, cap = StrokeCap.Round, join = StrokeJoin.Round)
private fun DrawScope.lens() { val s = size.width; drawRoundRect(INK, Offset(s * 0.04f, s * 0.24f), Size(s * 0.92f, s * 0.62f), CornerRadius(s * 0.14f)); drawRoundRect(INK, Offset(s * 0.32f, s * 0.12f), Size(s * 0.36f, s * 0.2f), CornerRadius(s * 0.07f)); val c = Offset(s / 2, s * 0.55f); drawCircle(Color.White, s * 0.22f, c); drawCircle(Color(0xFF59B7EE), s * 0.155f, c); drawCircle(Color.White, s * 0.045f, c + Offset(-s * 0.05f, -s * 0.05f)); drawCircle(Color(0xFFFFD257), s * 0.045f, Offset(s * 0.82f, s * 0.36f)) }
private fun DrawScope.sofa() { val s = size.width; val c = Color(0xFFF2946E); val d = Color(0xFFD9744E); drawRoundRect(d, Offset(s * 0.14f, s * 0.18f), Size(s * 0.72f, s * 0.46f), CornerRadius(s * 0.14f)); drawRoundRect(c, Offset(s * 0.18f, s * 0.46f), Size(s * 0.64f, s * 0.24f), CornerRadius(s * 0.07f)); for (x in floatArrayOf(0.02f, 0.78f)) drawRoundRect(c, Offset(s * x, s * 0.38f), Size(s * 0.2f, s * 0.38f), CornerRadius(s * 0.09f)); for (x in floatArrayOf(0.12f, 0.80f)) drawRoundRect(INK, Offset(s * x, s * 0.76f), Size(s * 0.08f, s * 0.12f), CornerRadius(s * 0.03f)) }
private fun DrawScope.pictures() { val s = size.width; rotate(-9f) { drawRoundRect(Color(0xFFB9AED0), Offset(s * 0.06f, s * 0.10f), Size(s * 0.70f, s * 0.70f), CornerRadius(s * 0.08f)) }; drawRoundRect(INK, Offset(s * 0.2f, s * 0.2f), Size(s * 0.74f, s * 0.72f), CornerRadius(s * 0.09f)); drawRoundRect(Color(0xFFBFE6FF), Offset(s * 0.27f, s * 0.27f), Size(s * 0.6f, s * 0.48f), CornerRadius(s * 0.04f)); drawCircle(Color(0xFFFFC93C), s * 0.07f, Offset(s * 0.74f, s * 0.39f)); drawPath(Path().apply { moveTo(s * 0.27f, s * 0.75f); lineTo(s * 0.46f, s * 0.48f); lineTo(s * 0.6f, s * 0.64f); lineTo(s * 0.7f, s * 0.56f); lineTo(s * 0.87f, s * 0.75f); close() }, Color(0xFF58B86B)) }
private fun DrawScope.bell() { val s = size.width; val c = Color(0xFFF5A623); drawCircle(INK, s * 0.085f, Offset(s / 2, s * 0.88f)); drawCircle(c, s * 0.07f, Offset(s / 2, s * 0.12f)); drawPath(Path().apply { moveTo(s * 0.10f, s * 0.78f); quadraticTo(s * 0.24f, s * 0.66f, s * 0.24f, s * 0.44f); cubicTo(s * 0.24f, s * 0.04f, s * 0.76f, s * 0.04f, s * 0.76f, s * 0.44f); quadraticTo(s * 0.76f, s * 0.66f, s * 0.90f, s * 0.78f); close() }, c); drawLine(INK.copy(alpha = 0.55f), Offset(s * 0.12f, s * 0.78f), Offset(s * 0.88f, s * 0.78f), s * 0.07f, StrokeCap.Round); drawPath(Path().apply { moveTo(s * 0.36f, s * 0.52f); quadraticTo(s * 0.35f, s * 0.32f, s * 0.46f, s * 0.26f) }, Color(0xB3FFFFFF), style = ink(0.06f)) }
private fun DrawScope.leaves() { val s = size.width; drawLine(Color(0xFF8A6A3C), Offset(s * 0.36f, s * 0.96f), Offset(s * 0.56f, s * 0.26f), s * 0.07f, StrokeCap.Round)
    fun one(x: Float, y: Float, d: Float, l: Float, c: Color) = rotate(d, Offset(s * x, s * y)) { val o = Offset(s * x, s * y); drawPath(Path().apply { moveTo(o.x, o.y); quadraticTo(o.x - s * 0.20f, o.y - s * l * 0.5f, o.x, o.y - s * l); quadraticTo(o.x + s * 0.20f, o.y - s * l * 0.5f, o.x, o.y); close() }, c); drawLine(Color(0x66FFFFFF), Offset(o.x, o.y - s * 0.05f), Offset(o.x, o.y - s * l * 0.75f), s * 0.025f, StrokeCap.Round) }
    one(0.44f, 0.66f, -68f, 0.42f, Color(0xFF3FA24A)); one(0.48f, 0.54f, 62f, 0.46f, Color(0xFF58B84E)); one(0.52f, 0.38f, -42f, 0.38f, Color(0xFF6CC95A)); one(0.56f, 0.30f, 22f, 0.32f, Color(0xFF8FD65A)) }
private fun DrawScope.egg(p: Plan) { val s = size.height; val x = size.width / 2; fun c(l: Long) = Color(l or 0xFF000000)
    val o = Path().apply { moveTo(x, s * 0.03f); cubicTo(x + s * 0.25f, s * 0.03f, x + s * 0.38f, s * 0.40f, x + s * 0.38f, s * 0.61f); cubicTo(x + s * 0.38f, s * 0.84f, x + s * 0.21f, s * 0.97f, x, s * 0.97f); cubicTo(x - s * 0.21f, s * 0.97f, x - s * 0.38f, s * 0.84f, x - s * 0.38f, s * 0.61f); cubicTo(x - s * 0.38f, s * 0.40f, x - s * 0.25f, s * 0.03f, x, s * 0.03f); close() }
    drawPath(o, c(p.shell)); val d = c(p.shellSpot); for ((a, b, r) in listOf(Triple(-0.13f, 0.32f, 0.085f), Triple(0.13f, 0.46f, 0.11f), Triple(-0.17f, 0.64f, 0.10f), Triple(0.06f, 0.78f, 0.08f), Triple(0.08f, 0.18f, 0.05f), Triple(0.26f, 0.70f, 0.055f))) drawCircle(d, s * r, Offset(x + s * a, s * b)); drawPath(o, INK.copy(alpha = 0.6f), style = Stroke(s * 0.045f)) }
private fun DrawScope.feet() { for (k in 0..1) { val s = size.width; val x = s * (0.28f + 0.44f * k); val y = s * (0.62f - 0.18f * k); drawOval(INK, Offset(x - s * 0.13f, y - s * 0.22f), Size(s * 0.26f, s * 0.36f)); drawOval(INK, Offset(x - s * 0.10f, y + s * 0.19f), Size(s * 0.20f, s * 0.19f)) } }
private fun DrawScope.bone() { val s = size.width; rotate(-38f) { val c = Color(0xFFFFF7E6); val e = Color(0xFFC9A46A)
    for ((col, g) in listOf(e to 0.035f, c to 0f)) { drawRoundRect(col, Offset(s * (0.22f - g), s * (0.42f - g)), Size(s * (0.56f + 2 * g), s * (0.16f + 2 * g)), CornerRadius(s * 0.05f)); for (x in floatArrayOf(0.20f, 0.80f)) for (y in floatArrayOf(0.40f, 0.60f)) drawCircle(col, s * (0.12f + g), Offset(s * x, s * y)) } } }
private fun DrawScope.coin() { val r = size.width * 0.46f; drawCircle(Color(0xFFE59A12), r); drawCircle(Color(0xFFFFC93C), r * 0.82f); drawCircle(Color(0x99FFFFFF), r * 0.22f, center + Offset(-r * 0.3f, -r * 0.32f)) }
private fun DrawScope.bin() { val s = size.width; val c = Color(0xFFD9573F); drawLine(c, Offset(s * 0.28f, s * 0.32f), Offset(s * 0.72f, s * 0.32f), s * 0.07f, StrokeCap.Round); drawLine(c, Offset(s * 0.44f, s * 0.24f), Offset(s * 0.56f, s * 0.24f), s * 0.07f, StrokeCap.Round); drawPath(Path().apply { moveTo(s * 0.33f, s * 0.42f); lineTo(s * 0.37f, s * 0.75f); lineTo(s * 0.63f, s * 0.75f); lineTo(s * 0.67f, s * 0.42f); close() }, c) }
