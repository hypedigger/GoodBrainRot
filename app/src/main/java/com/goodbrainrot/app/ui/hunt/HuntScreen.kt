package com.goodbrainrot.app.ui.hunt

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.AgeRules
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.findActivity
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.EndButton
import com.goodbrainrot.app.ui.EndIcon
import com.goodbrainrot.app.ui.EyeKey
import com.goodbrainrot.app.ui.KeepFullFrameRate
import com.goodbrainrot.app.ui.ParentSheet
import com.goodbrainrot.app.ui.PurseChip
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.RewardParty
import com.goodbrainrot.app.ui.RewardStrip
import com.goodbrainrot.app.ui.Routes
import com.goodbrainrot.app.ui.RunRewardParty
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.drawSparkle
import com.goodbrainrot.app.ui.fx.Party
import com.goodbrainrot.app.ui.fx.partyStage
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.rememberEye
import com.goodbrainrot.app.ui.shopGoals
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private enum class Sheet { NONE, ASK, BLOCKED }
private fun granted(c: Context) = c.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

/** L'autocollant qui vient d'être découpé, entre le rond et l'album. */
private class Fresh(val pic: ImageBitmap, val coins: Int, val from: Offset, val color: Color) { val pop = Animatable(0f); val fly = Animatable(0f); val spark = Animatable(0f) }

/**
 * Le chasseur de couleurs : « Trouve-moi quelque chose de rouge ! ». L'enfant vise un objet de la maison ; le rond se remplit, et
 * l'objet découpé rejoint son album. Sans caméra (refusée, absente ou choix du parent), il cherche dans une maison dessinée.
 */
@Composable
fun HuntScreen(onBack: () -> Unit, onOpenActivity: (String) -> Unit) {
    val context = LocalContext.current; val owner = LocalLifecycleOwner.current; val scope = rememberCoroutineScope(); val root = LocalView.current
    val rules = remember { AgeRules.of(Profiles.current().age).hunt }
    val game = remember { HuntGame(rules) { Random.nextInt(it) }.also { it.next(HuntBook.found) } }
    val watcher = remember { Watcher() }; val eye = rememberEye(front = false); val can = eye != null; val camera = remember(eye) { HuntCamera(context, eye, watcher) }
    var cam by remember { mutableStateOf(can && HuntBook.place == "cam" && granted(context)) }
    fun propose() = if (can && !cam && HuntBook.place != "room" && !Settings.babyMode.value) Sheet.ASK else Sheet.NONE
    var sheet by remember { mutableStateOf(propose()) }; var refused by remember { mutableStateOf(false) }
    // (la liste des caméras a mis du temps à venir)
    val late = remember { !can }; LaunchedEffect(can) { if (can && late) { if (HuntBook.place == "cam" && granted(context)) cam = true else sheet = propose() } }
    LaunchedEffect(refused) { if (refused) { delay(9000); refused = false } }
    var asked by remember { mutableStateOf(0L) }; var front by remember { mutableStateOf(false) }
    var room by remember { mutableStateOf<HuntRoom?>(null) }; val pan = remember(room) { room?.let { RoomPan(it.w.toFloat(), it.h.toFloat()) } }
    var texture by remember { mutableStateOf<TextureView?>(null) }

    var no by remember { mutableIntStateOf(0) }                      // (une nouvelle demande, ou sa seconde couleur)
    var found by remember { mutableStateOf(HuntBook.found) }; var count by remember { mutableIntStateOf(HuntFinds.list().size) }; var last by remember { mutableStateOf<ImageBitmap?>(null) }
    var fresh by remember { mutableStateOf<Fresh?>(null) }; var busy by remember { mutableStateOf(false) }
    var album by remember { mutableStateOf(false) }; var full by remember { mutableStateOf(false) }; var rainbow by remember { mutableIntStateOf(0) }
    var chip by remember { mutableStateOf<Pair<String?, Int>>(null to 0) }; var tip by remember { mutableStateOf<Int?>(null) }; var moved by remember { mutableStateOf(false) }
    var live by remember { mutableStateOf(false) }
    val fill = remember { mutableFloatStateOf(0f) }; val warm = remember { mutableFloatStateOf(0f) }; val clock = remember { mutableFloatStateOf(0f) }; val ring = remember { mutableStateOf(Offset.Zero) }
    val flash = remember { Animatable(0f) }; val hop = remember { Animatable(1f) }
    val stage = remember { mutableStateOf(Offset.Zero) }; val home = remember { mutableStateOf(Offset.Zero) }
    val paused = sheet != Sheet.NONE || album || rainbow > 0 || !front
    KeepFullFrameRate()

    // ---- la caméra : le parent d'abord, la question du téléphone ensuite ; un « non » n'est jamais redemandé tout seul
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        HuntBook.place = if (ok) "cam" else "room"; cam = ok
        val silent = !ok && SystemClock.uptimeMillis() - asked < 400 && context.findActivity()?.let { !ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.CAMERA) } == true
        sheet = if (silent) Sheet.BLOCKED else Sheet.NONE
    }
    fun useCamera() { if (granted(context)) { HuntBook.place = "cam"; cam = true; sheet = Sheet.NONE } else { asked = SystemClock.uptimeMillis(); ask.launch(Manifest.permission.CAMERA) } }
    DisposableEffect(owner, camera) {
        Sfx.prefer("vv_ui", "vv_pick", "vv_star", "gz_coin")
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_PAUSE) { front = false; camera.close(); Tts.stop() }
            if (e == Lifecycle.Event.ON_RESUME) { front = true; if (granted(context)) { if (sheet == Sheet.BLOCKED) useCamera() } else cam = false } }
        owner.lifecycle.addObserver(obs); onDispose { owner.lifecycle.removeObserver(obs); camera.close(); Tts.stop() }
    }
    LaunchedEffect(cam, front, camera) { watcher.forget(); live = false; if (cam && front) camera.open() else camera.close() }
    LaunchedEffect(cam) { game.drawn = !cam; root.keepScreenOn = cam; if (!cam && room == null) room = withContext(Dispatchers.IO) { HuntRoom.load(context.resources) } }
    DisposableEffect(Unit) { onDispose { root.keepScreenOn = false } }
    // le découpage tourne une fois à vide : le premier objet n'attend pas
    LaunchedEffect(Unit) { withContext(Dispatchers.Default) { Scissors.cut(Photo(120, 120).also { p -> for (i in p.px.indices) p.px[i] = if ((i % 120 - 60) * (i % 120 - 60) + (i / 120 - 60) * (i / 120 - 60) < 900) 0xFFD03020.toInt() else 0xFFE8E4DC.toInt() }, 60f, 60f, 10f) } }
    LaunchedEffect(count) { if (last == null) last = withContext(Dispatchers.IO) { HuntFinds.list().firstOrNull()?.let { HuntFinds.load(it.file, true)?.asImageBitmap() } } }

    // ---- la voix : la règle du jeu une seule fois, puis la demande
    val how = stringResource(R.string.hunt_say_how); val line = stringResource(lineOf(game.quest, game.step)).also { no }
    LaunchedEffect(no, paused, line) {
        if (paused) return@LaunchedEffect
        if (!HuntBook.told) { HuntBook.told = true; delay(400); Tts.speak(how); delay(700); val t = SystemClock.uptimeMillis(); while (Tts.isSpeaking && SystemClock.uptimeMillis() - t < 6000) delay(80); delay(250) }
        else if (no > 0) { val t = SystemClock.uptimeMillis(); while (Tts.isSpeaking && SystemClock.uptimeMillis() - t < 2500) delay(60) } else delay(300)
        Tts.speak(line)
    }
    fun other(h: Hue? = null) { if (busy || paused) return; SoundEngine.playUi(); if (h != null) game.start(Quest(Ask.ONE, h)) else game.next(found); Tts.stop(); no++ }

    // ---- l'objet est attrapé : la photo, le découpage, l'album
    fun take() {
        if (busy) return
        if (count >= HuntFinds.MAX) { full = true; album = true; return }
        busy = true; val hue = if (game.quest.ask == Ask.ROUND) null else game.hue; val extra = game.quest.ask != Ask.ONE; val light = watcher.lamp; val from = ring.value; val was = watcher.seen?.name
        scope.launch {
            Haptics.success(context); if (!Sfx.play("vv_ui_confirm", 0.7f)) SoundEngine.playUi(); launch { flash.snapTo(0.7f); flash.animateTo(0f, tween(360)) }
            val shot: Triple<Photo, Float, Float>?; var ar = 0f
            if (cam) { val got = CompletableDeferred<Triple<Photo, Float, Float>>(); camera.grab { p, x, y, r -> ar = r; got.complete(Triple(p, x, y)) }; shot = withTimeoutOrNull(1500) { got.await() } }
            else { val r = room; val q = pan; shot = if (r != null && q != null) withContext(Dispatchers.Default) { r.close(q.x, q.y) } else null; ar = READ_ROOM }
            val made = shot?.let { s -> withContext(Dispatchers.Default) { val c = Scissors.cut(s.first, s.second, s.third, ar, light); val b = Bitmap.createBitmap(c.px, c.side, c.side, Bitmap.Config.ARGB_8888); withContext(Dispatchers.IO) { HuntFinds.save(b, hue) }; b } }
            if (made == null) { game.start(game.quest); busy = false; return@launch }       // (la caméra vient d'être coupée : on recommence)
            val won = HuntBook.add(hue ?: was, extra, java.time.LocalDate.now().toEpochDay()); Settings.addCoins(won.coins + won.rainbow)
            val f = Fresh(made.asImageBitmap(), won.coins, from, paint(hue, game.quest.tone)); fresh = f; count++
            SoundEngine.playMagic(); launch { f.spark.animateTo(1f, tween(900, easing = LinearEasing)) }
            f.pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 260f)); delay(650)
            Sfx.play("vv_pick2", 0.45f, 1.1f); f.fly.animateTo(1f, tween(620, easing = FastOutSlowInEasing)); last = f.pic; fresh = null
            Sfx.play("gz_coin", 0.4f, 1.15f); found = if (won.rainbow > 0) Hue.RAINBOW.toSet() else HuntBook.found; launch { hop.snapTo(1.25f); hop.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 400f)) }
            if (won.rainbow > 0) { game.caught(); delay(350); rainbow = won.rainbow; busy = false }
            else { if (!game.caught()) game.next(found); no++; busy = false }
        }
    }

    // ---- chaque image : où est le rond, ce qu'il voit, et ce que ça change
    val names = Hue.entries.associateWith { stringResource(it.label) }
    LaunchedEffect(room, cam) { val r = room; if (!cam && r != null) withContext(Dispatchers.Default) { while (isActive) { pan?.let { r.look(it.x, it.y, READ_ROOM, watcher) }; delay(75) } } }
    LaunchedEffect(paused, cam, pan) {
        if (paused) { fill.floatValue = 0f; return@LaunchedEffect }
        var t0 = withFrameNanos { it }; var calm = 0f; var shown: Reading? = null; var turned = 0f
        while (true) {
            val t = withFrameNanos { it }; val dt = ((t - t0) / 1e9f).coerceIn(0f, 0.1f); t0 = t; clock.floatValue += dt
            if (cam) { live = camera.live; if (camera.failed) { cam = false; refused = true; continue }; turned += dt; if (turned > 0.5f) { turned = 0f; texture?.let { camera.fit(it) } } }     // (un demi-tour ne prévient personne)
            else if (pan != null) { pan.step(dt); ring.value = Offset(pan.sx, pan.sy); live = watcher.seen != null }
            watcher.wantsRound = game.quest.ask == Ask.ROUND
            if (!cam && pan?.moving == true && !busy) { warm.floatValue *= 0.9f; game.rest(dt); fill.floatValue = game.fill; continue }
            if (busy) { warm.floatValue *= 0.9f; if (fresh != null) fill.floatValue = 0f; continue }
            if (!live) continue
            val r = watcher.seen; var caught = false
            game.look(r, watcher.round, dt) { c -> when (c) {
                Cue.QUARTER -> { SoundEngine.playXylo(NOTES[(game.fill * 4f).toInt().coerceIn(1, 3) - 1], 260, 0.45f); Haptics.tap(context) }
                Cue.OTHER -> if (!Tts.isSpeaking) r?.name?.let { h -> context.getString(labelOf(h, r.tone)).let { Tts.speak(it) } }
                Cue.CAUGHT -> caught = true } }
            fill.floatValue = game.fill; warm.floatValue += ((if (game.warm) 1f else 0f) - warm.floatValue) * (1f - kotlin.math.exp(-dt * 10f))
            // le nom sous le rond ne change que s'il tient un instant
            if (r?.name != shown?.name || r?.maybe != shown?.maybe || r?.tone != shown?.tone) { calm += dt; if (calm > 0.16f) { shown = r; calm = 0f } } else calm = 0f
            val s = shown; val text = if (s?.name != null) context.getString(labelOf(s.name, s.tone)) else s?.maybe?.let { m -> context.getString(R.string.hunt_or, names[m.first], (names[m.second] ?: "").lowercase()) }
            if (text != chip.first || text != null && r != null && r.rgb != chip.second) chip = text to (r?.rgb ?: 0)
            val hint = when { refused -> R.string.cam_busy; game.dark > 1.5f -> R.string.hunt_dark; !cam && !moved -> R.string.hunt_drag; cam && game.lost > 5f -> if (game.quest.ask == Ask.ROUND) R.string.hunt_front else R.string.hunt_closer; else -> null }
            if (hint != tip) tip = hint
            if (caught) take()
        }
    }

    Box(Modifier.fillMaxSize()) {
        // ---- l'image, le rond et l'autocollant : tout l'écran
        BoxWithConstraints(Modifier.bleed().fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFF7EEE2), Color(0xFFE9CDA4)))).onGloballyPositioned { stage.value = it.boundsInRoot().topLeft }) {
            val px = with(LocalDensity.current) { min(maxWidth.toPx(), maxHeight.toPx()) }; val wpx = with(LocalDensity.current) { maxWidth.toPx() }; val hpx = with(LocalDensity.current) { maxHeight.toPx() }; val r = px * 0.155f
            // ce que la demande et les gouttes cachent, en haut et en bas
            val bars = WindowInsets.safeDrawing.asPaddingValues(); val d = LocalDensity.current; val lie = maxWidth > maxHeight; val large = minOf(maxWidth, maxHeight) >= 600.dp
            val head = with(d) { (bars.calculateTopPadding() + if (lie) 62.dp else if (large) 146.dp else 134.dp).toPx() }; val foot = with(d) { (bars.calculateBottomPadding() + if (lie) (if (large) 96.dp else 66.dp) else if (large) 190.dp else 158.dp).toPx() }
            // (sous le rond, il y a encore le nom de la couleur)
            val mid = (head + hpx - foot) / 2f - with(d) { 14.dp.toPx() }
            if (cam) { camera.radius = 0.085f; camera.middle = mid / hpx; ring.value = Offset(wpx / 2f, mid)
                AndroidView(factory = { c -> TextureView(c).also { camera.plug(it); texture = it } }, modifier = Modifier.fillMaxSize(), onRelease = { texture = null })
                Box(Modifier.fillMaxSize().clearAndSetSemantics { })
            } else { val pic = room; val p = pan
                if (pic != null && p != null) { val img = remember(pic) { pic.pic.asImageBitmap() }
                    LaunchedEffect(p, wpx, hpx, head, foot) { p.size(wpx, hpx, head, foot) }
                    Canvas(Modifier.fillMaxSize().pointerInput(p) { detectTapGestures { moved = true; p.tap(it.x, it.y) } }.pointerInput(p) { detectDragGestures { c, d -> c.consume(); moved = true; p.drag(d.x, d.y) } }) {
                        clock.floatValue; val s = p.scale; val sw = (size.width / s).toInt().coerceAtMost(img.width); val sh = (size.height / s).toInt().coerceAtMost(img.height)
                        // (l'image entière est posée décalée : son bord ne tremble pas d'un point à l'autre)
                        val x = p.left.toInt().coerceIn(0, img.width - sw); val y = p.top.toInt().coerceIn(0, (img.height - sh).coerceAtLeast(0)); val w = (sw + 2).coerceAtMost(img.width - x); val h = (sh + 2).coerceAtMost(img.height - y)
                        drawImage(img, IntOffset(x, y), IntSize(w, h), IntOffset(((x - p.left) * s).toInt(), ((y - p.top) * s).toInt()), IntSize((w * s).toInt() + 1, (h * s).toInt() + 1), filterQuality = FilterQuality.Medium)
                        // au-delà de l'image, le mur continue vers le haut et le sol vers le bas
                        val up = -p.top * s; if (up > 0f) drawImage(img, IntOffset(x, 0), IntSize(w, 2), IntOffset(((x - p.left) * s).toInt(), 0), IntSize((w * s).toInt() + 1, up.toInt() + 1))
                        val end = (img.height - p.top) * s; if (end < size.height) drawImage(img, IntOffset(x, img.height - 2), IntSize(w, 2), IntOffset(((x - p.left) * s).toInt(), end.toInt() - 1), IntSize((w * s).toInt() + 1, (size.height - end).toInt() + 2))
                    } }
            }
            val ink = paint(game.hue, game.quest.tone).also { no }
            if (live || fresh != null) Canvas(Modifier.fillMaxSize().clearAndSetSemantics { }) { if (fresh == null && !paused) finder(ring.value, r * (1f + 0.04f * warm.floatValue), fill.floatValue, ink, warm.floatValue, clock.floatValue) }
            // ce que le rond voit, ou un conseil
            val advice = tip?.let { stringResource(it) }; val under = advice ?: chip.first
            if (live && fresh == null && !paused && under != null) Box(Modifier.offset { IntOffset(0, if (lie && !large) ring.value.y.toInt() else (ring.value.y + r * 1.22f).toInt()) }.fillMaxWidth()) {
                Row(Modifier.graphicsLayer {
                    // téléphone couché : la place manque dessous, le nom se met à côté du rond
                    if (lie && !large) { val at = ring.value.x + r * 1.25f; translationX = if (at + size.width < wpx * 0.84f) at else ring.value.x - r * 1.25f - size.width; translationY = -size.height / 2f }
                    else translationX = (ring.value.x - size.width / 2f).coerceIn(0f, (wpx - size.width).coerceAtLeast(0f)) }.menuGlass(16.dp).padding(start = if (advice != null) 14.dp else 8.dp, end = 14.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (advice == null) Canvas(Modifier.size(24.dp)) { drawCircle(Color.White); drawCircle(Color(chip.second), size.minDimension * 0.42f) }; QuizText(under, 19f, Modifier.weight(1f, fill = false), maxLines = if (advice != null) 2 else 1, color = INK) } }
            if (flash.value > 0.01f) Box(Modifier.fillMaxSize().alpha(flash.value).background(Color.White))
            fresh?.let { f -> Sticker(f, r) { home.value - stage.value } }
        }

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth > maxHeight; val low = maxHeight < 440.dp; val big = minOf(maxWidth, maxHeight) >= 600.dp; val room1 = wide && maxWidth > 500.dp; val key = keySize(low || maxWidth < 370.dp, big)
            // ---- en haut : retour, demande, bourse, caméra ou maison
            Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BackButton(onBack = onBack)
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { if (room1 && !paused) Banner(game, line, no, low, big) }
                PurseChip(height = 42.dp) { onOpenActivity(Routes.album()) }
                if (can) { if (cam) Small(stringResource(R.string.hunt_room), { SoundEngine.playUi(); HuntBook.place = "room"; cam = false }) { house() }
                    else EyeKey(stringResource(R.string.hunt_use_camera), { SoundEngine.playUi(); refused = false; if (granted(context)) useCamera() else sheet = Sheet.ASK }) { lens() } }
            }
            if (!paused) {
                if (!room1) Box(Modifier.fillMaxWidth().padding(top = 60.dp, start = 14.dp, end = 14.dp), contentAlignment = Alignment.TopCenter) { Banner(game, line, no, low, big) }
                // ---- en bas : l'arc-en-ciel en gouttes, une autre demande, l'album
                val more: @Composable () -> Unit = { val say = stringResource(R.string.hunt_other); Key(say, key, Color(0xFFFFF0C2), 31, { other() }) { around() } }
                val mine: @Composable () -> Unit = { AlbumKey(key, count, last, hop.value, { home.value = it }) { SoundEngine.playUi(); Tts.stop(); full = false; album = true } }
                val gap = if (low) 8.dp else 14.dp; val across = maxWidth
                if (wide) {
                    Drops(found, game.hue.also { no }, Modifier.align(Alignment.BottomCenter).padding(bottom = if (low) 6.dp else 16.dp), ((across - key * 2 - 90.dp) / 6).coerceIn(34.dp, if (big) 70.dp else 52.dp)) { other(it) }
                    Column(Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = if (low) 8.dp else 18.dp), verticalArrangement = Arrangement.spacedBy(gap), horizontalAlignment = Alignment.CenterHorizontally) { more(); mine() }
                } else Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.widthIn(max = 620.dp).fillMaxWidth().padding(horizontal = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) { more(); mine() }
                    Drops(found, game.hue.also { no }, Modifier, ((across - 60.dp) / 6).coerceIn(34.dp, if (big) 76.dp else 54.dp)) { other(it) }
                }
            }
        }

        if (rainbow > 0) RainbowEnd(rainbow, { rainbow = 0; found = HuntBook.found; game.next(found); no++ }, { rainbow = 0; found = HuntBook.found; game.next(found); no++; album = true }, onOpenActivity)
        if (album) HuntAlbum(full, { count = HuntFinds.list().size; last = null }) { album = false; full = false; count = HuntFinds.list().size }
        if (sheet != Sheet.NONE) { val blocked = sheet == Sheet.BLOCKED
            Box(Modifier.bleed().fillMaxSize()) { ParentSheet(stringResource(if (blocked) R.string.mirror_blocked else R.string.hunt_why), stringResource(if (blocked) R.string.parrot_settings else R.string.hunt_use_camera), stringResource(R.string.hunt_room), canYes = true, icon = { lens() }, onYes = {
                if (blocked) try { context.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) } catch (_: Exception) { sheet = Sheet.NONE } else useCamera()
            }, onNo = { HuntBook.place = "room"; cam = false; sheet = Sheet.NONE }) } }
        BackHandler(sheet != Sheet.NONE || rainbow > 0) { if (sheet != Sheet.NONE) { HuntBook.place = "room"; sheet = Sheet.NONE } else { rainbow = 0; found = HuntBook.found; game.next(found); no++ } }
    }
}

private val NOTES = doubleArrayOf(523.25, 659.26, 783.99)
/** Le rayon lu dans la maison dessinée, en points de son image. */
private const val READ_ROOM = 27f

// ---------------------------------------------------------------------------
/** La demande : ses couleurs, et sa phrase ; un toucher la répète. */
@Composable
private fun Banner(game: HuntGame, line: String, no: Int, low: Boolean, big: Boolean) {
    val q = game.quest; val pop = remember { Animatable(1f) }; LaunchedEffect(no) { if (no > 0) { pop.snapTo(0.86f); pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 380f)) } }
    val s = if (big) 52.dp else if (low) 34.dp else 42.dp
    Row(Modifier.widthIn(max = if (big) 760.dp else 600.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }.quizPaper(27, 24.dp, lift = 6.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { Tts.speak(line) }.padding(start = 10.dp, end = 16.dp, top = if (low) 4.dp else 8.dp, bottom = if (low) 4.dp else 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (q.ask == Ask.ROUND) Canvas(Modifier.size(s)) { hoop() }
        else { Box { Canvas(Modifier.size(s)) { drop(paint(q.hue, q.tone)) }; if (game.step == 1) Canvas(Modifier.align(Alignment.BottomEnd).size(s * 0.46f)) { tick() } }; if (q.then != null) Canvas(Modifier.size(s)) { drop(q.then.color, full = game.step == 1) } }
        QuizText(line, if (big) 27f else if (low) 20f else 22f, Modifier.weight(1f, fill = false), maxLines = 2, color = INK)
    }
}

/** Les six couleurs de l'arc-en-ciel : trouvées ou non. Toucher une goutte la choisit. */
@Composable
private fun Drops(found: Set<Hue>, now: Hue?, modifier: Modifier, s: Dp, onPick: (Hue) -> Unit) {
    val all = stringResource(R.string.hunt_progress, found.size, Hue.RAINBOW.size)
    Row(modifier.quizPaper(14, 24.dp, color = Color(0xF5FFFBF2), lift = 5.dp).padding(horizontal = 8.dp, vertical = 5.dp).semantics { contentDescription = all }) {
        for (h in Hue.RAINBOW) { val name = stringResource(h.label); val on = h == now; val k by animateFloatAsState(if (on) 1f else 0.80f, spring(dampingRatio = 0.5f, stiffness = 350f), label = "drop")
            Box(Modifier.size(s).clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { onPick(h) }.semantics { contentDescription = name }, contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize().graphicsLayer { scaleX = k; scaleY = k }) { if (on) drawCircle(lerp(h.color, Color(0xFFFFFBF2), 0.72f)); val i = size.minDimension * 0.08f; inset(i, i, i, i) { drop(h.color, h in found) } } } }
    }
}
private inline fun androidx.compose.ui.graphics.drawscope.DrawScope.inset(l: Float, t: Float, r: Float, b: Float, block: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit) { drawContext.transform.inset(l, t, r, b); try { block() } finally { drawContext.transform.inset(-l, -t, -r, -b) } }

@Composable
private fun Key(label: String, s: Dp, color: Color, seed: Int, onClick: () -> Unit, art: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit) {
    Box(Modifier.size(s).quizPaper(seed, s / 2, color = color, lift = 6.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) { Canvas(Modifier.size(s * 0.60f)) { art() } }
}
/** L'album : le dernier autocollant dépasse du bouton, et le compte à côté. */
@Composable
private fun AlbumKey(s: Dp, count: Int, last: ImageBitmap?, hop: Float, onPlace: (Offset) -> Unit, onClick: () -> Unit) {
    val name = stringResource(R.string.hunt_finds)
    Box(Modifier.size(s).onGloballyPositioned { onPlace(it.boundsInRoot().center) }.graphicsLayer { scaleX = hop; scaleY = hop }.clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick).semantics { contentDescription = "$name, $count" }) {
        Box(Modifier.fillMaxSize().quizPaper(33, s / 2, color = Color(0xFFDDF1FF), lift = 6.dp), contentAlignment = Alignment.Center) { if (last == null) Canvas(Modifier.size(s * 0.62f)) { book() } else Image(last, null, Modifier.size(s * 0.80f).graphicsLayer { rotationZ = -7f }) }
        if (count > 0) Box(Modifier.align(Alignment.BottomEnd).offset(5.dp, 3.dp).widthIn(min = 28.dp).height(26.dp).background(Color.White, CircleShape).padding(2.dp).background(Color(0xFF7E57C2), CircleShape).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) { QuizText("$count", 14f, color = Color.White) }
    }
}

/** L'autocollant bondit du rond, on l'admire, puis il file vers l'album. */
@Composable
private fun Sticker(f: Fresh, r: Float, home: () -> Offset) {
    val side = with(LocalDensity.current) { (r * 3.1f).toDp() }
    Canvas(Modifier.fillMaxSize().clearAndSetSemantics { }) { val t = f.spark.value; if (t < 1f) { val rnd = Random(7)
        repeat(18) { i -> val a = (i / 18f + rnd.nextFloat() * 0.05f) * 2f * PI.toFloat(); val d = r * (1.0f + (1.1f + 0.9f * rnd.nextFloat()) * (1f - (1f - t) * (1f - t))); val q = r * (0.13f + 0.11f * rnd.nextFloat()) * (1f - t)
            val c = when (i % 3) { 0 -> Color(0xFFFFD257); 1 -> Color.White; else -> lerp(f.color, Color.White, 0.25f) }; drawSparkle(f.from + Offset(cos(a), sin(a)) * d, q, c) } } }
    Box(Modifier.offset { val g = f.fly.value; val to = home(); val x = f.from.x + (to.x - f.from.x) * g; val y = f.from.y + (to.y - f.from.y) * g - sin(g * PI.toFloat()) * r * 1.2f; val h = side.toPx() / 2f; IntOffset((x - h).toInt(), (y - h).toInt()) }.size(side).graphicsLayer { val k = (0.45f + 0.55f * f.pop.value) * (1f - 0.80f * f.fly.value); scaleX = k; scaleY = k; rotationZ = -5f * f.pop.value + 14f * f.fly.value }) {
        Image(f.pic, null, Modifier.fillMaxSize())
        Box(Modifier.align(Alignment.TopEnd).graphicsLayer { alpha = (1f - f.fly.value * 2.5f).coerceIn(0f, 1f) * f.pop.value.coerceIn(0f, 1f) }.background(Color(0xFFFFF0B8), CircleShape).padding(horizontal = 10.dp, vertical = 3.dp)) { QuizText("+${f.coins}", 18f, color = Color(0xFFB56A00)) }
    }
}

/** Les six couleurs réunies : les trouvailles en arc-en-ciel, le coffre, puis on repart. */
@Composable
private fun RainbowEnd(earned: Int, onNext: () -> Unit, onAlbum: () -> Unit, onOpen: (String) -> Unit) {
    val title = stringResource(R.string.hunt_say_rainbow); val party = remember { RewardParty(earned, Settings.coins.intValue.let { now -> Rewards.justWithinReach(shopGoals(), now - earned, now) }, emptyList(), if (earned > 50) Party.BIG else Party.SMALL) }
    RunRewardParty(party, 1500L); LaunchedEffect(Unit) { SoundEngine.playVictory(); delay(900); Tts.speak(title) }
    val finds = remember { val l = HuntFinds.list(); Hue.RAINBOW.map { h -> h to l.firstOrNull { it.hue == h } } }
    Box(Modifier.bleed().fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFBFE4FA), Color(0xFFFDF3DF)))).clickable(remember { MutableInteractionSource() }, null) { })
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp)) {
        val land = maxWidth > maxHeight; val unit = (72.dp * (minOf(maxWidth, maxHeight) / 400.dp)).coerceIn(54.dp, 100.dp)
        val foot: @Composable (Modifier) -> Unit = { m -> Column(m, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            RewardStrip(party, Modifier.fillMaxWidth(), (unit * 0.82f).coerceIn(50.dp, 78.dp), onGoal = { onOpen(it.route) }, onAlbum = { onOpen(Routes.album()) })
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                EndButton(stringResource(R.string.hunt_finds), false, 1100L, Modifier.weight(0.5f).height(unit * 0.84f), sign = EndIcon.NEXT, onClick = onAlbum)
                EndButton(stringResource(R.string.replay), true, 950L, Modifier.weight(0.5f).height(unit * 0.92f), onClick = onNext) } } }
        if (land) Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Bow(finds, Modifier.weight(1f).fillMaxSize().partyStage())
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) { Title(title, unit); foot(Modifier.fillMaxWidth()) } }
        else Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) { Spacer(Modifier.height(unit * 0.35f)); Title(title, unit); Bow(finds, Modifier.weight(1f).fillMaxWidth().partyStage()); foot(Modifier.widthIn(max = 620.dp).fillMaxWidth()) }
    }
}
/** (une phrase entière : deux lignes de papier plutôt qu'un titre en lettres découpées minuscules) */
@Composable
private fun Title(text: String, unit: Dp) = Box(Modifier.quizPaper(19, 24.dp, lift = 6.dp).padding(horizontal = 20.dp, vertical = unit * 0.14f)) { QuizText(text, 27f * (unit / 72.dp).coerceIn(0.8f, 1.3f), maxLines = 2, color = INK) }

/** L'arc : six bandes mates, et chaque trouvaille posée sur la sienne. */
@Composable
private fun Bow(finds: List<Pair<Hue, Find?>>, modifier: Modifier) {
    val grow = remember { Animatable(0f) }; LaunchedEffect(Unit) { grow.animateTo(1f, tween(1100, easing = FastOutSlowInEasing)) }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val w = minOf(maxWidth, maxHeight * 1.55f); val h = w * 0.62f
        Box(Modifier.size(w, h)) {
            Canvas(Modifier.fillMaxSize()) { val b = size.width * 0.052f; val c = Offset(size.width / 2f, size.height * 0.94f)
                for ((i, h1) in Hue.RAINBOW.withIndex()) { val r = size.width * 0.44f - i * b; drawArc(lerp(h1.color, Color(0xFFFFF3DC), 0.18f), 180f, 180f * grow.value, false, Offset(c.x - r, c.y - r), androidx.compose.ui.geometry.Size(2 * r, 2 * r), style = Stroke(b * 1.02f)) } }
            val s = w * 0.20f; for ((i, p) in finds.withIndex()) { val f = p.second ?: continue; val a = PI.toFloat() * (1f - (i + 0.5f) / 6f); val rr = w * 0.33f
                val on by animateFloatAsState(if (grow.value > (i + 0.6f) / 6f) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 300f), label = "find")
                Box(Modifier.offset(w / 2 + rr * cos(a) - s / 2, h * 0.94f - rr * sin(a) - s / 2).size(s).graphicsLayer { scaleX = on; scaleY = on; rotationZ = (i - 2.5f) * 7f }) { picture(f.file, true)?.let { Image(it, null, Modifier.fillMaxSize()) } } }
        }
    }
}
