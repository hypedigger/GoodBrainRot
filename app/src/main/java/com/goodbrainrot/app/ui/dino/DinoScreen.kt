package com.goodbrainrot.app.ui.dino

import com.goodbrainrot.app.ui.Quality
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.PixelCopy
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.layout.width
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
import androidx.core.app.ActivityCompat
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
import com.goodbrainrot.app.data.AnimalSoundPlayer
import com.goodbrainrot.app.data.Animals
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.findActivity
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.EyeKey
import com.goodbrainrot.app.ui.KeepFullFrameRate
import com.goodbrainrot.app.ui.ParentSheet
import com.goodbrainrot.app.ui.PurseChip
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.Routes
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.rememberEye
import com.goodbrainrot.app.ui.toy.ToyView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
 * Un ami à la maison. L'enfant choisit un compagnon, pose son œuf (ou son carton) sur le tapis, toque dessus, et un petit en sort :
 * dinosaure, chiot, chat, manchot ou tigre, il vient quand on l'appelle, mange dans la main, joue, se fait gratter. Avec la caméra, il est dans la vraie pièce ; sans elle
 * (refusée, absente, ou choix du parent), le même animal vit dans un salon dessiné.
 */
@Composable
fun DinoScreen(onBack: () -> Unit, onOpenActivity: (String) -> Unit) {
    val context = LocalContext.current; val scope = rememberCoroutineScope()
    val rules = remember { AgeRules.of(Profiles.current().age).dino }
    val eye = rememberEye(front = false); val can = eye != null
    var kind by remember { mutableStateOf(DinoStory.kind) }
    val scene = remember { DinoScene(kind, rules.knocks) }
    val view = remember { ToyView(context, scene) }
    // la caméra ne sert que si un parent l'a choisie ET qu'elle est permise ; sinon on repose la question une fois par ouverture
    var cam by remember { mutableStateOf(can && DinoStory.place == "cam" && granted(context)) }
    // (en mode bébé, on ne demande rien à l'enfant : le bouton du haut est là pour le parent)
    fun propose() = can && !cam && DinoStory.place != "room" && !Settings.babyMode.value
    var asking by remember { mutableStateOf(propose()) }
    var blocked by remember { mutableStateOf(false) }; var busy by remember { mutableStateOf(false) }; var asked by remember { mutableStateOf(0L) }
    // (la liste des caméras a mis du temps à venir)
    val late = remember { !can }; LaunchedEffect(can) { if (can && late) { if (DinoStory.place == "cam" && granted(context)) cam = true else asking = propose() } }
    LaunchedEffect(busy) { if (busy) { delay(9000); busy = false } }
    var pose by remember { mutableStateOf<SensorPose?>(null) }
    var stage by remember { mutableStateOf(Stage.SEEK) }
    var real by remember { mutableStateOf(false) }
    var leaf by remember { mutableStateOf(false) }
    var able by remember { mutableStateOf(emptySet<Species>()) }
    var away by remember { mutableFloatStateOf(Float.NaN) }
    var fact by remember { mutableStateOf<Fact?>(null) }; var told by remember { mutableIntStateOf(0) }; var last by remember { mutableStateOf<String?>(null) }; var fresh by remember { mutableStateOf(false) }
    var warn by remember { mutableStateOf(false) }; var warned by remember { mutableStateOf(false) }
    var album by remember { mutableStateOf(false) }; var photos by remember { mutableIntStateOf(DinoAlbum.list().size) }
    var failed by remember { mutableStateOf(false) }; var ready by remember { mutableStateOf(false) }
    val flash = remember { Animatable(0f) }
    // les bruits des amis ont leur propre lecteur (FRIENDS_NEW)
    val sounds = remember { if (FRIENDS_NEW) FriendSounds(context) else null }
    LaunchedEffect(kind) { sounds?.load(kind) }; DisposableEffect(Unit) { onDispose { sounds?.release() } }
    KeepFullFrameRate()

    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> 
        DinoStory.place = if (ok) "cam" else "room"; cam = ok; asking = false; view.preserveEGLContextOnPause = true
        // (réponse immédiate sans question : Android ne la pose plus, seuls ses réglages peuvent changer ça)
        blocked = !ok && SystemClock.uptimeMillis() - asked < 400 && context.findActivity()?.let { !ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.CAMERA) } == true
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(cam) {
        if (cam) { val c = DinoCamera(context, eye); val p = SensorPose(context, c) { @Suppress("DEPRECATION") (view.display?.rotation ?: 0) }; scene.source(p, c); pose = p; if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) p.start() }
        else scene.source(null, null)
        view.keepScreenOn = cam
        onDispose { pose?.stop(); pose = null }
    }
    DisposableEffect(owner) {
        Sfx.prefer("gz_", "gt_leaf", "vv_", "br_squeeze", "powerup"); GameMusic.playRes(context, R.raw.gz_lofi)
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_PAUSE) { pose?.stop(); view.onPause() }
            if (e == Lifecycle.Event.ON_RESUME) { view.onResume(); if (cam && !granted(context)) cam = false else pose?.start(); if (blocked && granted(context)) { blocked = false; DinoStory.place = "cam"; cam = true } } }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs); pose?.stop(); view.onPause(); GameMusic.stop(); Tts.stop(); AnimalSoundPlayer.stop() }
    }
    // (pendant la question d'Android, l'image 3D rend sa mémoire : voir preserveEGLContextOnPause)
    LaunchedEffect(ready, asking) { if (ready && !asking) scene.spare() }
    LaunchedEffect(Unit) { var w = 0; while (!scene.failed && scene.frames < 3 && w < 15000) { delay(30); w += 30 }; failed = scene.failed; ready = true }
    // téléphone modeste : on dessine un peu moins fin plutôt que de perdre en fluidité
    LaunchedEffect(ready) {
        if (!ready || failed || Quality.fine) return@LaunchedEffect
        var k = 1f; scene.pace = 16f; delay(2500)
        while (k > 0.60f) { delay(1500); if (scene.pace > 20f && scene.bare && view.width > 0) { k *= 0.86f; val s = k * minOf(1f, kotlin.math.sqrt(Quality.pixels(1_700_000f) / (view.width.toFloat() * view.height))); view.holder.setFixedSize((view.width * s).toInt(), (view.height * s).toInt()); scene.pace = 17f; delay(1500) } }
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
        var quiet = 0; var hush: Job? = null
        while (true) {
            withFrameNanos { }
            stage = scene.stage; real = scene.real; leaf = scene.leafOut; able = scene.able; val a = scene.away; away = if (a.isNaN()) a else (a / 5f).toInt() * 5f
            if (scene.lost && cam) { cam = false; busy = true }
            quiet++
            while (true) { val c = scene.cues.poll() ?: break
              if (sounds != null) { sounds.cue(c, kind); when (c) {
                Cue.KNOCK, Cue.MUNCH, Cue.THUD, Cue.SPLASHBIG -> Haptics.tap(context); Cue.CRACK -> { SoundEngine.playMagic(); Haptics.success(context) }; Cue.SMILE -> snap()
                Cue.HATCHED -> { if (DinoStory.born(kind)) Settings.addCoins(Rewards.DINO_HATCH); tell(true); quiet = 0 }
                Cue.FACT -> if (quiet > 500) { quiet = 0; tell(false) }
                else -> {} } } else when (c) {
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
                Cue.THROW -> Sfx.play("gz_swish", 0.4f, 1.1f)
                Cue.BOUNCE -> Sfx.play("vv_land", 0.22f, 1.5f)
                Cue.SLIDE -> Sfx.play("gz_swish", 0.4f, 0.75f)
                Cue.CRY -> { val a = if (fact == null && !warn) kind.cry?.let { Animals.byKey(it) } else null
                    if (a != null) { AnimalSoundPlayer.play(context, a, sayNameAfter = false, speakIfMissing = false); hush?.cancel(); hush = scope.launch { delay(1200); AnimalSoundPlayer.stop() } } else Sfx.play("br_squeeze", 0.35f, 1.5f) }
                Cue.FACT -> if (quiet > 500) { quiet = 0; tell(false) }
                else -> {}
            } }
        }
    }
    val line = fact?.let { stringResource(it.text) }
    LaunchedEffect(told) { if (told > 0 && line != null) { Tts.speak(line); delay(7500); fact = null } }
    val watch = stringResource(R.string.dino_watch)
    LaunchedEffect(real) { if (real && !warned) { warned = true; warn = true; Tts.speak(watch); delay(4500); warn = false } }
    BackHandler(album || blocked) { album = false; blocked = false }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight; val low = maxHeight < 420.dp; val big = min(maxWidth.value, maxHeight.value) >= 600f; val count = if (FRIENDS_NEW) 4 else if (kind.dino) 4 else 5; val btn = (if (big) 84.dp else if (maxHeight < 380.dp) 53.dp else if (low) 58.dp else 68.dp).coerceAtMost(if (wide) (maxHeight - 64.dp - 5.dp * (count - 1)) / count else (maxWidth - 24.dp - 8.dp * (count - 1)) / count); val w = maxWidth; val h = maxHeight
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
            if (can && !failed) { if (cam) Small(stringResource(R.string.dino_room), { Sfx.play("vv_ui_select", 0.5f); DinoStory.place = "room"; cam = false }) { sofa() }
                else EyeKey(stringResource(R.string.dino_use_camera), { Sfx.play("vv_ui_select", 0.5f); busy = false; if (granted(context)) { DinoStory.place = "cam"; cam = true } else asking = true }) { lens() } }
            if (photos > 0) Small(stringResource(R.string.dino_photos), { album = true }) { pictures() }
        }

        if (!failed && !asking && ready) {
            // ---- l'indication du moment, courte
            val tip = when { warn -> null; fact != null -> null; busy -> R.string.cam_busy; cam && !real -> null; stage == Stage.SEEK -> if (real) R.string.dino_point else null; stage == Stage.AIM -> if (kind.egg) R.string.dino_tap else if (kind == Species.BAN) R.string.dino_tap_crate else R.string.dino_tap_box; stage == Stage.EGG -> if (kind.egg) R.string.dino_knock else if (kind == Species.BAN) R.string.dino_knock_crate else R.string.dino_knock_box; !away.isNaN() -> R.string.dino_find; else -> null }
            val top = if (wide && w > 640.dp) 8.dp else 62.dp
            // téléphone couché : en haut, la carte cacherait la tête de l'ami ; elle descend sur le sol libre, à côté des boutons
            val foot = wide && low && (stage == Stage.EGG || stage == Stage.ALIVE); val hint = if (foot && stage == Stage.EGG) null else tip
            val card: @Composable () -> Unit = {
                androidx.compose.animation.AnimatedVisibility(fact != null && !warn, enter = scaleIn(spring(dampingRatio = 0.6f, stiffness = 350f), 0.7f) + fadeIn(), exit = scaleOut(tween(160), 0.9f) + fadeOut(tween(160))) {
                    val f = remember { fact }; val s = f?.let { stringResource(it.text) } ?: ""
                    Row(Modifier.widthIn(max = 520.dp).quizPaper(41, 24.dp, lift = 7.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { Tts.speak(s) }.padding(horizontal = 16.dp, vertical = if (low) 8.dp else 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (kind.dino) Canvas(Modifier.size(if (low) 32.dp else 40.dp)) { bone() } else Image(painterResource(kind.portrait), null, Modifier.size(if (low) 40.dp else 50.dp))
                        QuizText(s, if (low) 18f else 21f, Modifier.weight(1f, fill = false), maxLines = 3, color = INK)
                        if (fresh) Row(verticalAlignment = Alignment.CenterVertically) { QuizText("+${Rewards.DINO_FACT}", 17f, color = Color(0xFFC77700)); Canvas(Modifier.size(20.dp)) { coin() } }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().padding(top = top, start = if (top == 8.dp) 70.dp else 14.dp, end = if (top == 8.dp) (if (cam) 230.dp else 296.dp) else 14.dp), contentAlignment = Alignment.TopCenter) {
                if (warn) Row(Modifier.quizPaper(23, 20.dp, color = Color(0xFFFFE9A8)).padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Canvas(Modifier.size(30.dp)) { feet() }; QuizText(watch, 21f, Modifier.weight(1f, fill = false), maxLines = 2, color = INK) }
                else if (hint != null) Box(Modifier.menuGlass(18.dp).padding(horizontal = 18.dp, vertical = 9.dp)) { QuizText(stringResource(hint), 20f, maxLines = 2, color = INK) }
                if (!foot) card()
            }
            if (foot) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 14.dp, end = (if (FRIENDS_NEW && stage == Stage.ALIVE) btn * 2 + 5.dp else btn) + 26.dp, bottom = 12.dp), contentAlignment = Alignment.BottomCenter) {
                if (tip != null && hint == null) Box(Modifier.menuGlass(18.dp).padding(horizontal = 18.dp, vertical = 9.dp)) { QuizText(stringResource(tip), 20f, maxLines = 2, color = INK) }
                card()
            }
            if (!away.isNaN() && stage != Stage.SEEK && stage != Stage.AIM) Pointer(away, w, h)

            // ---- en bas : choisir son ami, puis les gestes
            if (stage == Stage.SEEK || stage == Stage.AIM) Friends(kind, able, wide, w, h, Modifier.align(Alignment.BottomCenter)) { s, name -> if (s != kind) { kind = s; DinoStory.kind = s; scene.choose(s); Sfx.play("vv_pick1", 0.5f) }; Tts.speak(name) }
            // les boutons cachent un bout de l'image, la carte des secrets un autre : la scène se cale entre les deux
            if (FRIENDS_NEW) { val on = stage == Stage.ALIVE || stage == Stage.EGG; val vx = if (on && wide) (btn * 2 + 32.dp) / w else 0f; val vy = if (on && !wide) ((btn * 2 + 40.dp - 62.dp - 74.dp) / h).coerceAtLeast(0f) else 0f; LaunchedEffect(vx, vy) { scene.veilX = vx; scene.veilY = vy } }
            if (stage == Stage.ALIVE && FRIENDS_NEW) {
                val gap = if (low) 5.dp else if (wide) 14.dp else if (w < 370.dp) 8.dp else 12.dp
                val tricks: @Composable () -> Unit = { for ((i, a) in kind.acts.withIndex()) Round(stringResource(a.label(kind)), btn, TRICK[i], 80 + i, { fact = null; scene.play(a); Sfx.play("vv_pick3", 0.35f) }) { trick(a, kind) } }
                val care: @Composable () -> Unit = {
                    Round(stringResource(R.string.dino_call), btn, Color(0xFFFFE08A), 71, { scene.call(); Sfx.play("vv_pick3", 0.5f, 1.2f) }) { bell() }
                    Round(stringResource(kind.food), btn, if (leaf) Color(0xFFFFB31F) else Color(0xFFD6F3C2), 72, { scene.leaf(!leaf); Sfx.play("vv_ui_select", 0.4f) }) { food(kind) }
                    Round(stringResource(R.string.dino_photo), btn, Color(0xFFCFE9FF), 73, { shoot() }) { lens() }
                    Box(contentAlignment = Alignment.Center) { Round(stringResource(R.string.dino_new_egg), btn, Color(0xFFFFDCE6), 74, { fact = null; scene.again(); Sfx.play("vv_ui_back", 0.5f) }) { }; Others(kind, btn) }
                }
                if (wide) Row(Modifier.align(Alignment.CenterEnd).padding(end = 14.dp, top = if (low) 52.dp else 0.dp), horizontalArrangement = Arrangement.spacedBy(gap)) { Column(verticalArrangement = Arrangement.spacedBy(gap)) { tricks() }; Column(verticalArrangement = Arrangement.spacedBy(gap)) { care() } }
                else Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(gap)) { Row(horizontalArrangement = Arrangement.spacedBy(gap)) { tricks() }; Row(horizontalArrangement = Arrangement.spacedBy(gap)) { care() } }
            } else if (stage == Stage.ALIVE) {
                val acts: @Composable () -> Unit = {
                    Round(stringResource(R.string.dino_call), btn, Color(0xFFFFE08A), 71, { scene.call(); Sfx.play("vv_pick3", 0.5f, 1.2f) }) { bell() }
                    Round(stringResource(kind.food), btn, if (leaf) Color(0xFFFFB31F) else Color(0xFFD6F3C2), 72, { scene.leaf(!leaf); Sfx.play("gt_leaf", 0.6f, 1.2f) }) { food(kind) }
                    if (!kind.dino) Round(stringResource(R.string.dino_play), btn, Color(0xFFE6DBFF), 75, { scene.play(); Sfx.play("vv_pick3", 0.5f) }) { game(kind) }
                    Round(stringResource(R.string.dino_photo), btn, Color(0xFFCFE9FF), 73, { shoot() }) { lens() }
                    Box(contentAlignment = Alignment.Center) { Round(stringResource(R.string.dino_new_egg), btn, Color(0xFFFFDCE6), 74, { fact = null; scene.again(); Sfx.play("vv_ui_back", 0.5f) }) { }; Others(kind, btn) }
                }
                if (wide) Column(Modifier.align(Alignment.CenterEnd).padding(end = 14.dp, top = if (low) 52.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(if (low) 5.dp else 14.dp)) { acts() }
                else Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(if (w < 370.dp || !kind.dino && w < 460.dp) 8.dp else 16.dp)) { acts() }
            }
        }
        if (asking && ready && !failed) Ask(low, onCamera = { if (granted(context)) { DinoStory.place = "cam"; cam = true; asking = false } else { view.preserveEGLContextOnPause = false; asked = SystemClock.uptimeMillis(); ask.launch(Manifest.permission.CAMERA) } }, onRoom = { DinoStory.place = "room"; asking = false })
        if (blocked) Box(Modifier.bleed().fillMaxSize()) { ParentSheet(stringResource(R.string.mirror_blocked), stringResource(R.string.parrot_settings), stringResource(R.string.dino_room), canYes = !Settings.babyMode.value, icon = { lens() }, onYes = {
            try { context.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) } catch (_: Exception) { blocked = false } }, onNo = { blocked = false }) }
        if (album) Album({ photos = DinoAlbum.list().size }) { album = false }
    }
}

private val Species.portrait get() = when (this) { Species.TRI -> R.drawable.dino_pick_tri; Species.DIP -> R.drawable.dino_pick_dip; Species.PUP -> R.drawable.dino_pick_pup; Species.CAT -> R.drawable.dino_pick_cat; Species.PEN -> R.drawable.dino_pick_pen; Species.TIG -> R.drawable.dino_pick_tig; Species.DRA -> R.drawable.dino_pick_dra; Species.BAN -> R.drawable.dino_pick_ban }
private val Species.title get() = when (this) { Species.TRI -> R.string.dino_tri; Species.DIP -> R.string.dino_dip; Species.PUP -> R.string.dino_pup; Species.CAT -> R.string.dino_cat; Species.PEN -> R.string.dino_pen; Species.TIG -> R.string.dino_tig; Species.DRA -> R.string.dino_dra; Species.BAN -> R.string.dino_ban }
private val Species.food get() = when (this) { Species.TRI, Species.DIP -> R.string.dino_leaf; Species.PUP -> R.string.dino_biscuit; Species.TIG -> R.string.dino_meat; Species.DRA -> R.string.dino_berries; Species.BAN -> R.string.dino_drink; else -> R.string.dino_fish }

/** Qui vient à la maison ? Les portraits en deux rangées, ou une seule quand l'écran est couché. Un point tourne sur celui qu'on prépare encore. */
@Composable
private fun Friends(kind: Species, able: Set<Species>, wide: Boolean, w: Dp, h: Dp, modifier: Modifier, onPick: (Species, String) -> Unit) {
    val cols = Species.shown.size.let { if (wide) it else (it + 1) / 2 }; val gap = if (h < 420.dp) 7.dp else 10.dp; val cell = ((w - 20.dp - gap * (cols - 1)) / cols).coerceAtMost(if (h < 420.dp) 92.dp else if (min(w.value, h.value) >= 600f) 150.dp else 112.dp)
    // sans jamais couvrir le rond au sol, un peu plus bas que le milieu de l'écran
    val art = minOf(cell - 14.dp, if (wide) h * 0.21f else h * 0.125f - 16.dp).coerceAtLeast(40.dp)
    Column(modifier.padding(bottom = if (h < 420.dp) 6.dp else 14.dp), verticalArrangement = Arrangement.spacedBy(gap)) {
        for (row in Species.shown.chunked(cols)) Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            for (s in row) { val on = s == kind; val name = stringResource(s.title)
                Column(Modifier.width(cell).quizPaper(60 + s.ordinal, 20.dp, color = if (on) Color(0xFFFFEFB0) else Color(0xFFFFFBF2), lift = if (on) 7.dp else 3.dp).then(if (on) Modifier.border(3.dp, Color(0xFFFFB31F), RoundedCornerShape(20.dp)) else Modifier)
                    .clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { onPick(s, name) }.semantics { contentDescription = name }.padding(horizontal = if (cell < 80.dp) 2.dp else 6.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(contentAlignment = Alignment.Center) { Image(painterResource(s.portrait), null, Modifier.size(art).clip(RoundedCornerShape(14.dp)).alpha(if (on && s !in able) 0.45f else 1f)); if (on && s !in able) Waiting(art * 0.5f) }
                    if (cell >= 72.dp) QuizText(name, 16f, color = INK) } }   // trop étroit pour un nom entier : le portrait suffit, et la voix le dit
        }
    }
}
@Composable
private fun Waiting(s: Dp) { val a by rememberInfiniteTransition(label = "wait").animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "turn"); Canvas(Modifier.size(s)) { drawArc(Color(0xFFFFB31F), a, 250f, false, style = Stroke(size.width * 0.14f, cap = StrokeCap.Round)) } }
/** Changer d'ami : deux autres têtes, l'une derrière l'autre. */
@Composable
private fun Others(kind: Species, s: Dp) { val all = Species.shown; val a = all[(kind.ordinal + 2) % all.size]; val b = all[(kind.ordinal + 3) % all.size]
    Box(Modifier.size(s * 0.86f)) { Image(painterResource(a.portrait), null, Modifier.align(Alignment.TopEnd).size(s * 0.50f).clip(CircleShape)); Image(painterResource(b.portrait), null, Modifier.align(Alignment.BottomStart).size(s * 0.56f).clip(CircleShape)) } }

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
private fun DrawScope.food(k: Species) = when (k) { Species.PUP -> rotate(76f) { bone(Color(0xFFE3A65C), Color(0xFFB97334)) }; Species.TIG -> drumstick(); Species.CAT -> fish(Color(0xFFF0795A), Color(0xFFD9573F)); Species.PEN -> fish(Color(0xFF6FA3CC), Color(0xFF3F75A6)); Species.DRA -> berries(); Species.BAN -> milk(); else -> leaves() }
private fun DrawScope.fish(c: Color, d: Color) { val s = size.width; rotate(-18f) {
    drawPath(Path().apply { moveTo(s * 0.68f, s * 0.5f); lineTo(s * 0.97f, s * 0.24f); quadraticTo(s * 0.88f, s * 0.5f, s * 0.97f, s * 0.76f); close() }, d)
    drawPath(Path().apply { moveTo(s * 0.04f, s * 0.52f); quadraticTo(s * 0.34f, s * 0.08f, s * 0.78f, s * 0.5f); quadraticTo(s * 0.34f, s * 0.92f, s * 0.04f, s * 0.52f); close() }, c)
    drawPath(Path().apply { moveTo(s * 0.36f, s * 0.36f); quadraticTo(s * 0.46f, s * 0.5f, s * 0.36f, s * 0.66f) }, d, style = ink(0.05f)); drawPath(Path().apply { moveTo(s * 0.48f, s * 0.52f); lineTo(s * 0.60f, s * 0.60f) }, d, style = ink(0.06f)); drawCircle(Color.White, s * 0.055f, Offset(s * 0.22f, s * 0.45f)); drawCircle(INK, s * 0.032f, Offset(s * 0.215f, s * 0.45f)) } }
private fun DrawScope.drumstick() { val s = size.width; rotate(42f) { val o = Color(0xFFC9A46A); val b = Color(0xFFFFF7E6)
    for ((c, g) in listOf(o to 0.03f, b to 0f)) { drawLine(c, Offset(s * 0.5f, s * 0.55f), Offset(s * 0.5f, s * 0.94f), s * (0.11f + 2 * g), StrokeCap.Round); for (x in floatArrayOf(0.43f, 0.57f)) drawCircle(c, s * (0.075f + g), Offset(s * x, s * 0.97f)) }
    drawPath(Path().apply { moveTo(s * 0.5f, s * 0.76f); cubicTo(s * 0.32f, s * 0.70f, s * 0.20f, s * 0.42f, s * 0.24f, s * 0.24f); cubicTo(s * 0.28f, s * -0.04f, s * 0.72f, s * -0.04f, s * 0.76f, s * 0.24f); cubicTo(s * 0.80f, s * 0.42f, s * 0.68f, s * 0.70f, s * 0.5f, s * 0.76f); close() }, Color(0xFFC4702F)); drawPath(Path().apply { moveTo(s * 0.36f, s * 0.40f); quadraticTo(s * 0.32f, s * 0.20f, s * 0.46f, s * 0.13f) }, Color(0x99FFE0B0), style = ink(0.07f)) } }
/** Le jeu de chacun : la balle, la pelote, la glissade du manchot, la roulade du tigre. */
private fun DrawScope.game(k: Species) { val s = size.width; val c = Offset(s / 2, s / 2); when (k) {
    Species.PUP -> { drawCircle(Color(0xFF2FA79C), s * 0.44f, c); rotate(-28f) { drawRect(Color(0xFFFFF1D6), Offset(s * 0.07f, s * 0.36f), Size(s * 0.86f, s * 0.28f)); drawRect(Color(0xFFEE6B55), Offset(s * 0.065f, s * 0.42f), Size(s * 0.87f, s * 0.16f)) }; drawPath(Path().apply { moveTo(s * 0.24f, s * 0.36f); quadraticTo(s * 0.28f, s * 0.22f, s * 0.42f, s * 0.18f) }, Color(0x99FFFFFF), style = ink(0.06f)) }
    Species.CAT -> { drawCircle(Color(0xFFC75B8E), s * 0.40f, Offset(s * 0.47f, s * 0.46f)); for (i in 0..2) { val g = s * (0.14f + 0.11f * i); drawPath(Path().apply { moveTo(s * 0.13f + g * 0.4f, s * 0.30f + g); quadraticTo(s * 0.42f + g * 0.2f, s * 0.10f + g, s * 0.80f - g * 0.15f, s * 0.36f + g * 0.55f) }, Color(0xFFF0A9C6), style = ink(0.045f)) }; drawPath(Path().apply { moveTo(s * 0.62f, s * 0.82f); quadraticTo(s * 0.76f, s * 0.98f, s * 0.95f, s * 0.84f) }, Color(0xFFC75B8E), style = ink(0.06f)) }
    Species.PEN -> { drawLine(Color(0xFF86A9D6), Offset(s * 0.06f, s * 0.60f), Offset(s * 0.94f, s * 0.90f), s * 0.09f, StrokeCap.Round); rotate(19f, Offset(s * 0.5f, s * 0.5f)) { drawOval(Color(0xFF46618C), Offset(s * 0.12f, s * 0.26f), Size(s * 0.66f, s * 0.36f)); drawOval(Color(0xFFFFFBF2), Offset(s * 0.22f, s * 0.42f), Size(s * 0.52f, s * 0.20f)); drawCircle(Color(0xFF46618C), s * 0.17f, Offset(s * 0.78f, s * 0.34f)); drawCircle(Color.White, s * 0.045f, Offset(s * 0.82f, s * 0.30f)); drawPath(Path().apply { moveTo(s * 0.91f, s * 0.30f); lineTo(s * 1.02f, s * 0.38f); lineTo(s * 0.90f, s * 0.43f); close() }, Color(0xFFF5A623)) } }
    else -> { drawArc(Color(0xFFF08A2E), -60f, 285f, false, Offset(s * 0.14f, s * 0.14f), Size(s * 0.72f, s * 0.72f), style = Stroke(s * 0.14f, cap = StrokeCap.Round)); drawPath(Path().apply { moveTo(s * 0.40f, s * 0.02f); lineTo(s * 0.40f, s * 0.34f); lineTo(s * 0.64f, s * 0.17f); close() }, Color(0xFFF08A2E)); drawCircle(INK, s * 0.07f, c) } } }
private fun DrawScope.feet() { for (k in 0..1) { val s = size.width; val x = s * (0.28f + 0.44f * k); val y = s * (0.62f - 0.18f * k); drawOval(INK, Offset(x - s * 0.13f, y - s * 0.22f), Size(s * 0.26f, s * 0.36f)); drawOval(INK, Offset(x - s * 0.10f, y + s * 0.19f), Size(s * 0.20f, s * 0.19f)) } }
private fun DrawScope.bone(c: Color = Color(0xFFFFF7E6), e: Color = Color(0xFFC9A46A)) { val s = size.width; rotate(-38f) {
    for ((col, g) in listOf(e to 0.035f, c to 0f)) { drawRoundRect(col, Offset(s * (0.22f - g), s * (0.42f - g)), Size(s * (0.56f + 2 * g), s * (0.16f + 2 * g)), CornerRadius(s * 0.05f)); for (x in floatArrayOf(0.20f, 0.80f)) for (y in floatArrayOf(0.40f, 0.60f)) drawCircle(col, s * (0.12f + g), Offset(s * x, s * y)) } } }
private fun DrawScope.coin() { val r = size.width * 0.46f; drawCircle(Color(0xFFE59A12), r); drawCircle(Color(0xFFFFC93C), r * 0.82f); drawCircle(Color(0x99FFFFFF), r * 0.22f, center + Offset(-r * 0.3f, -r * 0.32f)) }
private fun DrawScope.bin() { val s = size.width; val c = Color(0xFFD9573F); drawLine(c, Offset(s * 0.28f, s * 0.32f), Offset(s * 0.72f, s * 0.32f), s * 0.07f, StrokeCap.Round); drawLine(c, Offset(s * 0.44f, s * 0.24f), Offset(s * 0.56f, s * 0.24f), s * 0.07f, StrokeCap.Round); drawPath(Path().apply { moveTo(s * 0.33f, s * 0.42f); lineTo(s * 0.37f, s * 0.75f); lineTo(s * 0.63f, s * 0.75f); lineTo(s * 0.67f, s * 0.42f); close() }, c) }

// ---------------------------------------------------------------------------
// Les tours : un bouton, un dessin, pas besoin de savoir lire
// ---------------------------------------------------------------------------
private val TRICK = arrayOf(Color(0xFFE6DBFF), Color(0xFFFFD9C2), Color(0xFFC9EFE6), Color(0xFFFFE9B8))
private fun Act.label(s: Species) = when (this) { Act.BALL -> R.string.dino_act_ball; Act.ROLL -> R.string.dino_act_roll; Act.DIG -> R.string.dino_act_dig; Act.TAIL -> R.string.dino_act_tail; Act.BEG -> R.string.dino_act_beg; Act.SCRATCH -> R.string.dino_act_scratch; Act.YARN -> R.string.dino_act_yarn; Act.BOX -> R.string.dino_act_box; Act.LASER -> R.string.dino_act_laser; Act.BATH -> R.string.dino_act_bath; Act.SLIDE -> R.string.dino_act_slide; Act.DANCE -> R.string.dino_act_dance; Act.PEBBLE -> R.string.dino_act_pebble; Act.ROAR -> R.string.dino_act_roar; Act.FLY -> R.string.dino_act_fly; Act.PUFF -> R.string.dino_act_puff; Act.SLIP -> R.string.dino_act_slip; Act.WAVE -> R.string.dino_act_wave; Act.HUG -> R.string.dino_act_hug }
private fun DrawScope.trick(a: Act, k: Species) { val s = size.width; fun at(x: Float, y: Float) = Offset(s * x, s * y)
        fun path(c: Color, w: Float, build: Path.() -> Unit) = drawPath(Path().apply(build), c, style = ink(w))
        fun fill(c: Color, build: Path.() -> Unit) = drawPath(Path().apply(build), c)
    val hide = when (k) { Species.TRI -> Color(0xFF5FA777); Species.DIP -> Color(0xFF6C9FCB); Species.PUP -> Color(0xFFD99A5B); Species.CAT -> Color(0xFF8A9BB4); Species.PEN -> Color(0xFF46618C); Species.TIG -> Color(0xFFF08A2E); Species.DRA -> Color(0xFFCC5F6B); Species.BAN -> Color(0xFFF4BE3A) }
    when (a) {
        Act.BALL -> game(Species.PUP); Act.YARN -> game(Species.CAT); Act.SLIDE -> game(Species.PEN)
        Act.ROLL -> { // sur le dos, les quatre pattes en l'air
            drawOval(hide, at(0.12f, 0.52f), Size(s * 0.66f, s * 0.34f)); drawCircle(hide, s * 0.17f, at(0.80f, 0.66f)); for (x in floatArrayOf(0.24f, 0.36f, 0.56f, 0.68f)) drawLine(hide, at(x, 0.60f), at(x + (if (x < 0.5f) -0.05f else 0.05f), 0.36f), s * 0.105f, StrokeCap.Round); drawCircle(Color.White, s * 0.045f, at(0.83f, 0.70f)); drawCircle(INK, s * 0.026f, at(0.83f, 0.70f)); path(INK, 0.055f) { moveTo(s * 0.20f, s * 0.20f); quadraticTo(s * 0.48f, s * -0.02f, s * 0.76f, s * 0.18f) }; fill(INK) { moveTo(s * 0.86f, s * 0.29f); lineTo(s * 0.66f, s * 0.24f); lineTo(s * 0.83f, s * 0.08f); close() } }
        Act.DIG -> { fill(Color(0xFFB4602F)) { moveTo(s * 0.04f, s * 0.92f); quadraticTo(s * 0.50f, s * 0.26f, s * 0.96f, s * 0.92f); close() }
            fun leaf(x: Float, y: Float, d: Float, c: Color) = rotate(d, at(x, y)) { fill(c) { moveTo(s * x, s * (y - 0.16f)); quadraticTo(s * (x + 0.13f), s * y, s * x, s * (y + 0.14f)); quadraticTo(s * (x - 0.13f), s * y, s * x, s * (y - 0.16f)); close() }; drawLine(Color(0x66FFFFFF), at(x, y - 0.09f), at(x, y + 0.09f), s * 0.025f, StrokeCap.Round) }
            leaf(0.30f, 0.76f, -50f, Color(0xFFE8A93F)); leaf(0.52f, 0.66f, 20f, Color(0xFFD9793A)); leaf(0.72f, 0.80f, 64f, Color(0xFFF0C05A)); leaf(0.20f, 0.30f, -28f, Color(0xFFE8A93F)); leaf(0.54f, 0.18f, 24f, Color(0xFFD9793A)); leaf(0.82f, 0.38f, 58f, Color(0xFFC94F33)) }
        Act.TAIL -> { drawArc(hide, 20f, 290f, false, at(0.12f, 0.12f), Size(s * 0.76f, s * 0.76f), style = Stroke(s * 0.17f, cap = StrokeCap.Round)); drawCircle(hide, s * 0.175f, at(0.86f, 0.63f)); drawCircle(Color.White, s * 0.05f, at(0.90f, 0.60f)); drawCircle(INK, s * 0.03f, at(0.91f, 0.595f)); for (r in floatArrayOf(0.13f, 0.21f)) drawArc(INK.copy(alpha = 0.6f), 200f, 110f, false, at(0.5f - r, 0.5f - r), Size(s * 2 * r, s * 2 * r), style = ink(0.045f)) }
        Act.BEG -> { drawOval(hide, at(0.27f, 0.40f), Size(s * 0.46f, s * 0.54f)); drawOval(Color(0xFFFFF3DC), at(0.36f, 0.50f), Size(s * 0.28f, s * 0.38f)); drawCircle(hide, s * 0.21f, at(0.5f, 0.24f)); for (x in floatArrayOf(-1f, 1f)) { drawLine(hide, at(0.5f + x * 0.20f, 0.54f), at(0.5f + x * 0.12f, 0.64f), s * 0.10f, StrokeCap.Round); drawCircle(INK, s * 0.033f, at(0.5f + x * 0.085f, 0.22f)); drawOval(hide, at(0.5f + x * 0.20f - 0.12f, 0.86f), Size(s * 0.24f, s * 0.12f)) }; path(INK, 0.04f) { moveTo(s * 0.43f, s * 0.31f); quadraticTo(s * 0.5f, s * 0.37f, s * 0.57f, s * 0.31f) } }
        Act.SCRATCH -> { fill(hide) { moveTo(s * 0.10f, s * 0.86f); lineTo(s * 0.26f, s * 0.20f); quadraticTo(s * 0.33f, s * 0.10f, s * 0.42f, s * 0.20f); lineTo(s * 0.66f, s * 0.62f); close() }; fill(Color(0xFFFFC9B0)) { moveTo(s * 0.24f, s * 0.68f); lineTo(s * 0.32f, s * 0.32f); lineTo(s * 0.50f, s * 0.60f); close() }; drawCircle(hide, s * 0.17f, at(0.78f, 0.66f)); for (i in -1..1) drawCircle(hide, s * 0.066f, at(0.66f + 0.10f * (i + 1), 0.49f - 0.03f * (1 - i * i))); for (i in 0..2) drawLine(INK, at(0.58f + 0.12f * i, 0.12f + 0.03f * i), at(0.52f + 0.12f * i, 0.30f + 0.03f * i), s * 0.05f, StrokeCap.Round) }
        Act.BOX -> { val c = Color(0xFFD8AE78); val d = Color(0xFFB98A50); fill(hide) { moveTo(s * 0.26f, s * 0.54f); lineTo(s * 0.28f, s * 0.10f); lineTo(s * 0.43f, s * 0.24f); lineTo(s * 0.57f, s * 0.24f); lineTo(s * 0.72f, s * 0.10f); lineTo(s * 0.74f, s * 0.54f); close() }; for (x in floatArrayOf(0.39f, 0.61f)) { drawCircle(Color.White, s * 0.062f, at(x, 0.41f)); drawCircle(INK, s * 0.036f, at(x, 0.41f)) }; drawRoundRect(c, at(0.12f, 0.50f), Size(s * 0.76f, s * 0.44f), CornerRadius(s * 0.04f)); fill(d) { moveTo(s * 0.12f, s * 0.52f); lineTo(s * 0.00f, s * 0.68f); lineTo(s * 0.10f, s * 0.72f); lineTo(s * 0.18f, s * 0.54f); close() }; fill(d) { moveTo(s * 0.88f, s * 0.52f); lineTo(s * 1.00f, s * 0.68f); lineTo(s * 0.90f, s * 0.72f); lineTo(s * 0.82f, s * 0.54f); close() } }
        Act.LASER -> { drawCircle(Color(0x33E5332D), s * 0.44f, at(0.5f, 0.5f)); drawCircle(Color(0x66E5332D), s * 0.29f, at(0.5f, 0.5f)); drawCircle(Color(0xFFE5332D), s * 0.17f, at(0.5f, 0.5f)); drawCircle(Color(0xFFFFD6CF), s * 0.06f, at(0.46f, 0.46f)); for (d in 0..3) rotate(45f + 90f * d) { drawLine(Color(0xFFE5332D), at(0.5f, 0.01f), at(0.5f, 0.12f), s * 0.055f, StrokeCap.Round) } }
        Act.BATH -> { fill(Color(0xFFD0A066)) { moveTo(s * 0.06f, s * 0.54f); lineTo(s * 0.94f, s * 0.54f); lineTo(s * 0.84f, s * 0.94f); lineTo(s * 0.16f, s * 0.94f); close() }; drawLine(Color(0xFFB07C3E), at(0.12f, 0.74f), at(0.88f, 0.74f), s * 0.06f); for ((x, y, r) in listOf(Triple(0.18f, 0.48f, 0.13f), Triple(0.38f, 0.42f, 0.17f), Triple(0.62f, 0.44f, 0.16f), Triple(0.82f, 0.49f, 0.12f))) { drawCircle(Color(0xFFBFE1F0), s * r, at(x, y)); drawCircle(Color.White, s * (r - 0.02f), at(x, y - 0.015f)) }; for ((x, y, r) in listOf(Triple(0.24f, 0.17f, 0.075f), Triple(0.56f, 0.11f, 0.095f), Triple(0.80f, 0.22f, 0.06f))) { drawCircle(Color(0xFF7CC4E4), s * r, at(x, y), style = ink(0.04f)); drawCircle(Color.White, s * 0.02f, at(x - 0.025f, y - 0.03f)) } }
        Act.DANCE -> { val c = Color(0xFF7A55C7); drawLine(c, at(0.36f, 0.18f), at(0.36f, 0.76f), s * 0.085f, StrokeCap.Round); drawLine(c, at(0.82f, 0.08f), at(0.82f, 0.66f), s * 0.085f, StrokeCap.Round); fill(c) { moveTo(s * 0.32f, s * 0.14f); lineTo(s * 0.86f, s * 0.04f); lineTo(s * 0.86f, s * 0.22f); lineTo(s * 0.32f, s * 0.32f); close() }; rotate(-18f, at(0.25f, 0.79f)) { drawOval(c, at(0.09f, 0.68f), Size(s * 0.32f, s * 0.23f)) }; rotate(-18f, at(0.71f, 0.69f)) { drawOval(c, at(0.55f, 0.58f), Size(s * 0.32f, s * 0.23f)) } }
        Act.PEBBLE -> { fill(Color(0xFF8CA0B3)) { moveTo(s * 0.08f, s * 0.66f); cubicTo(s * 0.06f, s * 0.36f, s * 0.36f, s * 0.20f, s * 0.60f, s * 0.26f); cubicTo(s * 0.90f, s * 0.32f, s * 1.00f, s * 0.62f, s * 0.88f, s * 0.80f); cubicTo(s * 0.78f, s * 0.94f, s * 0.14f, s * 0.96f, s * 0.08f, s * 0.66f); close() }; path(Color(0xFFF3F0E6), 0.06f) { moveTo(s * 0.22f, s * 0.80f); quadraticTo(s * 0.50f, s * 0.62f, s * 0.80f, s * 0.44f) }; path(Color(0x99FFFFFF), 0.06f) { moveTo(s * 0.24f, s * 0.52f); quadraticTo(s * 0.34f, s * 0.38f, s * 0.50f, s * 0.36f) }; for (d in 0..2) rotate(-30f + 30f * d, at(0.5f, 0.5f)) { drawLine(Color(0xFFF5A623), at(0.5f, 0.00f), at(0.5f, 0.10f), s * 0.055f, StrokeCap.Round) } }
        Act.ROAR -> { drawCircle(hide, s * 0.36f, at(0.38f, 0.52f)); for (x in floatArrayOf(0.12f, 0.60f)) drawCircle(hide, s * 0.11f, at(x + 0.02f, 0.22f)); for (x in floatArrayOf(0.26f, 0.50f)) drawCircle(INK, s * 0.04f, at(x, 0.42f)); for (i in -1..1) drawLine(INK, at(0.38f + 0.09f * i, 0.18f), at(0.38f + 0.07f * i, 0.30f), s * 0.05f, StrokeCap.Round); drawOval(Color(0xFF7A2A33), at(0.24f, 0.54f), Size(s * 0.28f, s * 0.26f)); drawOval(Color(0xFFF08A8A), at(0.29f, 0.68f), Size(s * 0.18f, s * 0.11f)); for (r in floatArrayOf(0.44f, 0.57f)) drawArc(INK, -34f, 68f, false, at(0.38f - r, 0.55f - r), Size(s * 2 * r, s * 2 * r), style = ink(0.06f)) }
        Act.FLY -> for (m in 0..1) { fun x(v: Float) = s * (if (m == 0) 0.5f - v else 0.5f + v)
        fill(Color(0xFFF2A65A)) { moveTo(x(0.03f), s * 0.44f); quadraticTo(x(0.16f), s * 0.10f, x(0.50f), s * 0.12f); quadraticTo(x(0.42f), s * 0.34f, x(0.46f), s * 0.60f); quadraticTo(x(0.34f), s * 0.52f, x(0.28f), s * 0.72f); quadraticTo(x(0.18f), s * 0.60f, x(0.03f), s * 0.72f); close() }; path(hide, 0.075f) { moveTo(x(0.03f), s * 0.44f); quadraticTo(x(0.16f), s * 0.10f, x(0.49f), s * 0.13f) }; path(hide, 0.045f) { moveTo(x(0.22f), s * 0.22f); lineTo(x(0.29f), s * 0.68f); moveTo(x(0.22f), s * 0.22f); lineTo(x(0.45f), s * 0.57f) }; path(INK.copy(alpha = 0.55f), 0.045f) { moveTo(x(0.30f), s * 0.94f); quadraticTo(x(0.38f), s * 0.90f, x(0.44f), s * 0.80f) } }
        Act.PUFF -> { val c = Color(0xFFFFF7F0); val d = Color(0xFFC9B4C6); for ((q, g) in listOf(d to 0.035f, c to 0f)) for ((x, y, r) in listOf(Triple(0.34f, 0.60f, 0.20f), Triple(0.60f, 0.62f, 0.22f), Triple(0.48f, 0.42f, 0.21f), Triple(0.20f, 0.68f, 0.12f), Triple(0.80f, 0.68f, 0.13f))) drawCircle(q, s * (r + g), at(x, y)); fun star(x: Float, y: Float, r: Float) = fill(Color(0xFFF5A623)) { for (i in 0..7) { val g = i * PI.toFloat() / 4f; val h = s * (if (i % 2 == 0) r else r * 0.36f); val px = s * x + sin(g) * h; val py = s * y - cos(g) * h; if (i == 0) moveTo(px, py) else lineTo(px, py) }; close() }
        star(0.84f, 0.24f, 0.17f); star(0.16f, 0.28f, 0.12f) }
        Act.SLIP -> { // une peau de banane par terre, évidemment
            for (d in floatArrayOf(-78f, -28f, 28f, 78f)) rotate(d, at(0.5f, 0.52f)) { fill(if (d < 0f) Color(0xFFF4BE3A) else Color(0xFFFFD257)) { moveTo(s * 0.43f, s * 0.50f); quadraticTo(s * 0.36f, s * 0.76f, s * 0.50f, s * 0.97f); quadraticTo(s * 0.64f, s * 0.76f, s * 0.57f, s * 0.50f); close() } }; drawLine(Color(0xFFF4BE3A), at(0.5f, 0.52f), at(0.5f, 0.26f), s * 0.17f, StrokeCap.Round); drawLine(Color(0xFF7A5230), at(0.5f, 0.17f), at(0.5f, 0.11f), s * 0.11f, StrokeCap.Round); path(INK.copy(alpha = 0.6f), 0.05f) { moveTo(s * 0.80f, s * 0.12f); quadraticTo(s * 0.92f, s * 0.22f, s * 0.92f, s * 0.38f) }; path(INK.copy(alpha = 0.6f), 0.05f) { moveTo(s * 0.20f, s * 0.12f); quadraticTo(s * 0.08f, s * 0.22f, s * 0.08f, s * 0.38f) } }
        Act.WAVE -> rotate(14f) { hand(hide); for (m in floatArrayOf(-1f, 1f)) drawArc(INK, if (m < 0f) 150f else -30f, 60f, false, at(0.5f - 0.46f, 0.02f), Size(s * 0.92f, s * 0.92f), style = ink(0.05f)) }
        Act.HUG -> { fill(Color(0xFFE85C6A)) { moveTo(s * 0.5f, s * 0.90f); cubicTo(s * -0.10f, s * 0.50f, s * 0.10f, s * 0.04f, s * 0.5f, s * 0.32f); cubicTo(s * 0.90f, s * 0.04f, s * 1.10f, s * 0.50f, s * 0.5f, s * 0.90f); close() }; for (m in 0..1) { fun x(v: Float) = s * (if (m == 0) v else 1f - v)
        path(hide, 0.13f) { moveTo(x(0.02f), s * 0.40f); quadraticTo(x(0.06f), s * 0.70f, x(0.44f), s * (0.58f + 0.10f * m)) } } }
    } }
/** Une main ouverte, cinq doigts ronds. */
private fun DrawScope.hand(c: Color) { val s = size.width; drawCircle(c, s * 0.215f, Offset(s * 0.5f, s * 0.64f)); for ((x, y) in listOf(0.31f to 0.30f, 0.44f to 0.20f, 0.58f to 0.21f, 0.70f to 0.33f)) drawLine(c, Offset(s * (0.5f + (x - 0.5f) * 0.72f), s * 0.58f), Offset(s * x, s * y), s * 0.115f, StrokeCap.Round); drawLine(c, Offset(s * 0.36f, s * 0.68f), Offset(s * 0.19f, s * 0.53f), s * 0.12f, StrokeCap.Round); drawRoundRect(Color(0xFFEE6B55), Offset(s * 0.33f, s * 0.83f), Size(s * 0.34f, s * 0.13f), CornerRadius(s * 0.05f)) }
private fun DrawScope.berries() { val s = size.width; val c = Color(0xFFD03F50); drawPath(Path().apply { moveTo(s * 0.50f, s * 0.10f); quadraticTo(s * 0.34f, s * 0.26f, s * 0.30f, s * 0.46f); moveTo(s * 0.50f, s * 0.10f); quadraticTo(s * 0.66f, s * 0.26f, s * 0.70f, s * 0.40f) }, Color(0xFF6FA64E), style = ink(0.055f)); for ((x, y) in listOf(0.29f to 0.66f, 0.70f to 0.60f)) { drawOval(c, Offset(s * (x - 0.21f), s * (y - 0.22f)), Size(s * 0.42f, s * 0.48f)); for (i in 0..6) { val a = i * 1.05f; val r = if (i == 6) 0f else 0.125f; drawCircle(Color(0xFFF08A8E), s * 0.045f, Offset(s * (x + cos(a) * r), s * (y + 0.02f + sin(a) * r * 1.15f))) } }; rotate(-34f, Offset(s * 0.5f, s * 0.12f)) { drawOval(Color(0xFF6FA64E), Offset(s * 0.50f, s * 0.05f), Size(s * 0.34f, s * 0.15f)) } }
private fun DrawScope.milk() { val s = size.width; drawLine(Color(0xFFEE6B55), Offset(s * 0.52f, s * 0.60f), Offset(s * 0.74f, s * 0.04f), s * 0.075f, StrokeCap.Round); drawPath(Path().apply { moveTo(s * 0.18f, s * 0.24f); lineTo(s * 0.82f, s * 0.24f); lineTo(s * 0.74f, s * 0.96f); lineTo(s * 0.26f, s * 0.96f); close() }, Color(0xFFBFDDE6)); drawPath(Path().apply { moveTo(s * 0.245f, s * 0.40f); lineTo(s * 0.755f, s * 0.40f); lineTo(s * 0.70f, s * 0.90f); lineTo(s * 0.30f, s * 0.90f); close() }, Color(0xFFFFFDF6)); drawLine(Color(0xCCFFFFFF), Offset(s * 0.29f, s * 0.32f), Offset(s * 0.34f, s * 0.80f), s * 0.05f, StrokeCap.Round) }
