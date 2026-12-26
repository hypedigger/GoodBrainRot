package com.goodbrainrot.app.ui.bubbles

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.findActivity
import com.goodbrainrot.app.ui.ParentSheet
import kotlinx.coroutines.delay
import java.util.Random

// ===========================================================================
// « Les bulles » sans toucher l'écran : le téléphone tient debout devant l'enfant, qui agite les mains ; il se voit en
// reflet dans la vitre du monde choisi, et ses mains laissent une trace de lumière. Avant la partie, une mise en place très
// courte : deux bulles à éclater, une de chaque côté. Si l'enfant y arrive, tout le reste marchera aussi.
// ===========================================================================

private fun handsAllowed(c: Context) = ContextCompat.checkSelfPermission(c, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

/** Tout ce que l'écran partage avec le fil de la caméra. */
internal class HandsPlay(val camera: HandsCamera, private val world: BubblesWorld) {
    private val reach = HandsReach(); private val rnd = Random()
    /** Une bulle touchée : (x, y) en pixels, sur le fil de la caméra. */
    @Volatile var onHit: ((Float, Float) -> Unit)? = null
    /** La touche à agiter (px, repère de l'écran du jeu), et sa part agitée à la dernière image. */
    @Volatile var key: Rect? = null
    @Volatile var stir = 0f; private set
    private val hits = ArrayList<FloatArray>()
    init {
        camera.onLook = { m, t ->
            hits.clear()
            synchronized(world) { reach.touch(m, world, t) { x, y -> hits += floatArrayOf(x, y) }; if (world.w > 0f) reach.dust(m, world, rnd) }
            for (h in hits) onHit?.invoke(h[0], h[1])
            val k = key; stir = if (k == null || m.state != HandMotion.CALM || world.w <= 0f) 0f else reach.over(m, k.left, k.top, k.right, k.bottom, world.w, world.h)
        }
    }
}

/** La caméra suit la vie de l'écran : allumée tant que [on], éteinte dès qu'on en sort. */
@Composable
internal fun HandsLife(play: HandsPlay, on: Boolean, onBroken: () -> Unit) {
    val context = LocalContext.current; val owner = LocalLifecycleOwner.current; var front by remember { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(owner, play) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) front = true else if (e == Lifecycle.Event.ON_PAUSE) { front = false; play.camera.stop() } }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o); play.camera.stop() }
    }
    val broken by rememberUpdatedState(onBroken); val live = on && front
    LaunchedEffect(live, play) {
        if (!live) { play.camera.stop(); return@LaunchedEffect }
        var tries = 0
        while (true) {
            @Suppress("DEPRECATION") context.findActivity()?.windowManager?.defaultDisplay?.let { play.camera.turned(it.rotation) }
            if (play.camera.failed) { play.camera.stop(); if (tries++ < 2) delay(1100) else { broken(); return@LaunchedEffect } }
            play.camera.start(); delay(250)
        }
    }
    // (personne ne touche l'écran : il doit rester allumé)
    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(on) { view.keepScreenOn = on; onDispose { view.keepScreenOn = false } }
    // (Android garde une vignette du dernier écran pour les « applis récentes » : pas de photo de l'enfant là non plus)
    DisposableEffect(on) { if (on) context.findActivity()?.let { noThumbnail(it, true) }; onDispose { if (on) context.findActivity()?.let { noThumbnail(it, false) } } }
}

private fun noThumbnail(a: android.app.Activity, on: Boolean) {
    if (android.os.Build.VERSION.SDK_INT >= 33) a.setRecentsScreenshotEnabled(!on)
    else if (on) a.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) else a.window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
}

/** La permission : une phrase pour les parents, puis la question du téléphone. [onDone] : vrai si la caméra peut servir. */
@Composable
internal fun HandsAsk(onDone: (Boolean) -> Unit) {
    val context = LocalContext.current; var blocked by remember { mutableStateOf(false) }; var asked by remember { mutableLongStateOf(0L) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        // (réponse immédiate sans question : le téléphone ne la pose plus, seuls ses réglages peuvent changer ça)
        val silent = !ok && SystemClock.uptimeMillis() - asked < 400 && context.findActivity()?.let { !ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.CAMERA) } == true
        if (ok) onDone(true) else if (silent) blocked = true else onDone(false)
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) { val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME && handsAllowed(context)) onDone(true) }; owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) } }
    ParentSheet(
        stringResource(if (blocked) R.string.mirror_blocked else R.string.bubbles_hands_why), stringResource(if (blocked) R.string.parrot_settings else R.string.mirror_allow), stringResource(R.string.bubbles_hands_finger),
        canYes = !blocked || !Settings.babyMode.value, icon = { handIcon(center, size.minDimension * 0.5f, Color(0xFF2B4C8C)) },
        onYes = {
            if (blocked) try { context.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) } catch (_: Exception) { }
            else { asked = SystemClock.uptimeMillis(); ask.launch(Manifest.permission.CAMERA) }
        }, onNo = { onDone(false) })
}
internal fun handsReady(c: Context) = handsAllowed(c)

/** Une main ouverte, vue de face, qui remue un peu : trois petits traits d'air de chaque côté. */
internal fun DrawScope.handIcon(c: Offset, r: Float, color: Color) {
    val w = r * 0.27f
    rotate(-8f, c) {
        for ((i, len) in listOf(0.72f, 0.92f, 0.88f, 0.66f).withIndex()) { val x = c.x + (i - 1.5f) * r * 0.31f; drawLine(color, Offset(x, c.y + r * 0.20f), Offset(x + (i - 1.5f) * r * 0.05f, c.y + r * 0.02f - r * len * 0.88f), w, StrokeCap.Round) }
        drawRoundRect(color, Offset(c.x - r * 0.60f, c.y - r * 0.12f), Size(r * 1.20f, r * 0.98f), androidx.compose.ui.geometry.CornerRadius(r * 0.40f))
        drawLine(color, Offset(c.x + r * 0.42f, c.y + r * 0.52f), Offset(c.x + r * 0.90f, c.y + r * 0.02f), w * 1.1f, StrokeCap.Round)
    }
}

/** La mise en place : où se tenir, quoi faire, et ce qui cloche s'il fait trop sombre ou si le téléphone bouge. */
@Composable
internal fun HandsPlacing(play: HandsPlay, world: BubblesWorld, onReady: () -> Unit) {
    var dark by remember { mutableStateOf(false) }; var shaky by remember { mutableStateOf(false) }; val ready by rememberUpdatedState(onReady)
    LaunchedEffect(Unit) {
        while (true) {
            delay(120); val c = play.camera
            if (synchronized(world) { world.placed }) { delay(650); ready(); return@LaunchedEffect }
            dark = c.open && c.clarity < (if (dark) 0.13f else 0.09f); shaky = c.restless > (if (shaky) 0.4f else 1.2f)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight
        // la silhouette où se glisser, bras levés vers les deux bulles
        Canvas(Modifier.fillMaxSize()) { standHere(land) }
        HandsNote(stringResource(if (shaky) R.string.bubbles_hands_moved else if (dark) R.string.bubbles_hands_dark else R.string.bubbles_hands_place), Modifier.align(Alignment.BottomCenter).padding(start = 62.dp, end = 62.dp, bottom = if (land) 12.dp else 26.dp))
    }
}

@Composable
internal fun HandsNote(text: String, modifier: Modifier = Modifier) {
    // (lue de loin : plus grande sur une tablette)
    val k = (androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp / 420f).coerceIn(1f, 1.7f)
    Box(modifier.widthIn(max = 560.dp * k).glass(RoundedCornerShape(22.dp * k)).heightIn(min = 44.dp).padding(horizontal = 18.dp * k, vertical = 10.dp * k), contentAlignment = Alignment.Center) {
        Text(text, color = Color.White, fontFamily = BubbleFont, fontWeight = FontWeight.Bold, fontSize = 18.sp * k, lineHeight = 22.sp * k, textAlign = TextAlign.Center, style = TextStyle(shadow = SoftShadow, lineBreak = LineBreak.Heading))
    }
}

private fun DrawScope.standHere(land: Boolean) {
    val w = size.width; val h = size.height; val u = if (land) h * 0.94f else minOf(h * 0.62f, w * 1.35f); val cx = w / 2f; val base = if (land) h * 1.02f else h * 0.80f; val top = base - u
    val hx = w * (if (land) 0.225f else 0.31f); val hy = h * 0.36f; val s = u * 0.15f; val neck = top + u * 0.36f
    val p = Path().apply {
        for (k in listOf(-1f, 1f)) {
            // du cou à la main levée, puis de l'aisselle aux pieds
            moveTo(cx + k * u * 0.045f, neck); quadraticTo(cx + k * s, neck + u * 0.02f, cx + k * (s + (hx - s) * 0.45f), neck + (hy - neck) * 0.15f + u * 0.02f); lineTo(cx + k * hx * 0.80f, hy + h * 0.06f)
            moveTo(cx + k * hx * 0.84f, hy + h * 0.15f); lineTo(cx + k * (s + (hx - s) * 0.40f), neck + u * 0.15f); quadraticTo(cx + k * s, neck + u * 0.17f, cx + k * s * 0.98f, neck + u * 0.26f); lineTo(cx + k * s * 0.94f, base)
        }
    }
    val dash = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 11.dp.toPx())); val pen = Stroke(4.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = dash)
    for ((c, o) in listOf(Color(0x59061230) to 1.5.dp.toPx(), Color(0xD9FFFFFF) to 0f)) { drawPath(Path().apply { addPath(p, Offset(0f, o)) }, c, style = pen); drawCircle(c, u * 0.115f, Offset(cx, top + u * 0.225f + o), style = pen) }
}

/** Pendant la partie : seulement si le téléphone n'arrête pas de bouger. */
@Composable
internal fun HandsWarning(play: HandsPlay, modifier: Modifier) {
    var shaky by remember { mutableStateOf(false) }; LaunchedEffect(Unit) { while (true) { delay(200); shaky = play.camera.restless > (if (shaky) 0.3f else 1.4f) } }
    val a by animateFloatAsState(if (shaky) 1f else 0f, tween(260), label = "shaky"); if (a > 0.01f) HandsNote(stringResource(R.string.bubbles_hands_moved), modifier.graphicsLayer { alpha = a })
}

/** À la fin : agiter la main sur cette bulle suffit ; son anneau se remplit d'or, puis la partie repart. [icon] : la flèche « rejouer », dans sa case. */
@Composable
internal fun HandsReplay(play: HandsPlay, after: Long, modifier: Modifier, onReplay: () -> Unit, icon: DrawScope.() -> Unit) {
    var full by remember { mutableFloatStateOf(0f) }; var ready by remember { mutableIntStateOf(0) }; var wave by remember { mutableFloatStateOf(0f) }; val go by rememberUpdatedState(onReplay)
    LaunchedEffect(Unit) {
        delay(after); ready = 1; var last = SystemClock.uptimeMillis(); val t0 = last
        while (true) {
            delay(33); val now = SystemClock.uptimeMillis(); val dt = (now - last) / 1000f; last = now; wave = kotlin.math.sin((now - t0) / 1000f * 5.2f)
            full = (full + (if (play.stir > 0.10f) dt / 1.1f else -dt / 1.6f)).coerceIn(0f, 1f); if (full >= 1f) { go(); return@LaunchedEffect }
        }
    }
    val a by animateFloatAsState(if (ready == 1) 1f else 0f, tween(300), label = "hand")
    Box(modifier.graphicsLayer { alpha = a; val s = 0.8f + 0.2f * a; scaleX = s; scaleY = s }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f; val pen = r * 0.13f
            drawCircle(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFFA6FBEA), Color(0xFF4CC4F7), Color(0xFF2B96E4))), r * 0.86f); drawCircle(Color.White.copy(alpha = 0.85f), r * 0.86f, style = Stroke(r * 0.05f))
            if (full > 0.01f) drawArc(Color(0xFFFFD66B), -90f, 360f * full, false, Offset(pen / 2f, pen / 2f), Size(size.width - pen, size.height - pen), style = Stroke(pen, cap = StrokeCap.Round))
            val c = Offset(size.width * 0.80f, size.height * 0.80f); drawCircle(Color(0xFF0E3C70), r * 0.40f, c); drawCircle(Color.White, r * 0.40f, c, style = Stroke(r * 0.045f)); rotate(wave * 14f, c) { handIcon(c, r * 0.27f, Color.White) }
        }
        Canvas(Modifier.fillMaxSize(0.46f)) { icon() }
    }
}
