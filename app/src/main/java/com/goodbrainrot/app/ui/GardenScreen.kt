package com.goodbrainrot.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.GardenSfx
import com.goodbrainrot.app.audio.GameMusic
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.HighScores
import com.goodbrainrot.app.ui.garden.GMode
import com.goodbrainrot.app.ui.garden.GardenGame
import com.goodbrainrot.app.ui.garden.GardenGlView
import com.goodbrainrot.app.ui.garden.GardenRenderer
import com.goodbrainrot.app.ui.garden.toolById
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

// ===========================================================================
// Jardinier Zen — écrans Compose : accueil (GardenMenu.kt), atelier (GardenWorkshopUi.kt),
// partie (vue 3D + HUD + traînée de coupe), résultats (GardenResultUi.kt).
// ===========================================================================


private enum class GPhase { MENU, WORKSHOP, PLAY, RESULT }

private fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
private fun dayNumber(): Int = (System.currentTimeMillis() / 86_400_000L).toInt()

/** Taille (dp) du jardinier sur l'écran de fin du Rush. */
private const val RUSH_PORTRAIT_W = 150f
private const val RUSH_PORTRAIT_H = 181.5f

@Composable
fun GardenScreen(onBack: () -> Unit, workshopTool: Int = -1) {
    androidx.compose.runtime.LaunchedEffect(Unit) { com.goodbrainrot.app.audio.Sfx.prefer("gt_", "gz_") }
    val ctx = LocalContext.current
    var phase by remember { mutableStateOf(if (workshopTool >= 0) GPhase.WORKSHOP else GPhase.MENU) }   // [workshopTool] : on vient acheter cet outil
    var mode by remember { mutableStateOf(GMode.ZEN) }
    var runToken by remember { mutableIntStateOf(0) }
    var tick by remember { mutableIntStateOf(0) }
    var earned by remember { mutableIntStateOf(0) }
    var dailyBonus by remember { mutableStateOf(false) }
    val lofiRes = remember { ctx.resources.getIdentifier("gz_lofi", "raw", ctx.packageName) }
    val gameKey = when (mode) { GMode.ZEN -> HighScores.Games.GARDEN_ZEN; GMode.RUSH -> HighScores.Games.GARDEN_RUSH; GMode.SLICE -> HighScores.Games.GARDEN_SLICE }
    val controller = remember(runToken, gameKey) { ArcadeController(gameKey, 0, withLevels = false, speedRamp = false) }
    val tool = toolById(Settings.gardenActiveTool.intValue)
    val labels = mapOf("bushdone" to stringResource(R.string.gz_bush_done), "combo" to stringResource(R.string.gz_combo),
        "missed" to stringResource(R.string.gz_missed), "fast" to stringResource(R.string.gz_fast),
        "great" to stringResource(R.string.gz_great), "good" to stringResource(R.string.gz_good),
        "triple" to stringResource(R.string.gz_triple), "quadruple" to stringResource(R.string.gz_quadruple), "mega" to stringResource(R.string.gz_mega),
        "bloom" to stringResource(R.string.gz_bloom), "nuke" to stringResource(R.string.gz_nuke), "gold" to stringResource(R.string.gz_gold),
        "again" to stringResource(R.string.gz_again))
    var sliceEasy by remember { mutableStateOf(true) }
    val density = LocalDensity.current.density
    val game = remember(runToken) {
        if (phase == GPhase.PLAY) GardenGame(mode, tool, dayNumber(), labels, easy = mode == GMode.SLICE && sliceEasy).also { g ->
            // Rush : taille (pixels) du jardinier que l'écran de fin affichera (la scène 3D le prépare à la fin de la partie)
            val k = minOf(density, 450f / RUSH_PORTRAIT_W)
            g.portraitW = (RUSH_PORTRAIT_W * k).toInt(); g.portraitH = (RUSH_PORTRAIT_H * k).toInt()
        } else null
    }
    val renderer = remember(game) { game?.let { g -> GardenRenderer(ctx).also { r -> r.onFrame = { rr, dt -> g.update(dt, rr); g.render(rr) } } } }
    val glView = remember(renderer) { renderer?.let { GardenGlView(ctx, it) } }

    DisposableEffect(Unit) { onDispose { GameMusic.stop() } }
    DisposableEffect(glView) { onDispose { glView?.onPause() } }
    // économie de batterie : met le thread GL en pause quand l'app passe en arrière-plan
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(glView, lifecycleOwner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            when (e) {
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> glView?.onPause()
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> glView?.onResume()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(Unit) { if (lofiRes != 0) GameMusic.playRes(ctx, lofiRes) }
    val pause = rememberGamePause(phase == GPhase.PLAY)
    // (un geste en cours au moment de la pause s'arrête là)
    LaunchedEffect(pause.open) { game?.run { fingerDown = false; holding = false; swipe.clear(); swipe.add(floatArrayOf(0f, 0f, 0f)) } }

    LaunchedEffect(game) {
        val g = game ?: return@LaunchedEffect
        val ts = GardenSfx.forTool(g.tool.id)
        val viewW = ctx.resources.displayMetrics.widthPixels.toFloat().coerceAtLeast(1f)
        var motor = 0
        var fading = 0; var fadeT = 0f          // moteur qui s'éteint (doigt levé) : fondu court au lieu d'une coupure sèche
        var motorOffT = 10f                     // depuis combien de temps le moteur est arrêté
        var lastNs = 0L
        var lx = -1f; var ly = -1f; var speed = 0f; var load = 0f; var swingCd = 0f
        val frameEv = ArrayList<String>()
        var rewarded = false
        try {
            while (true) {
                val now = withFrameNanos { tick++; it }
                val dt = if (lastNs == 0L) 0.016f else ((now - lastNs) / 1e9f).coerceIn(0f, 0.1f)
                lastNs = now
                // shader refusé par le pilote : rien ne serait dessiné et la partie ne démarrerait jamais -> retour au menu
                if (renderer?.failed == true) { phase = GPhase.MENU; break }
                // vitesse du doigt (largeurs d'écran par seconde, lissée) : elle fait monter le moteur et déclenche les élans
                val fx = g.fingerX; val fy = g.fingerY
                val inst = if (g.fingerDown && fx >= 0f && lx >= 0f && dt > 0f) kotlin.math.hypot(fx - lx, fy - ly) / viewW / dt else 0f
                if (g.fingerDown && fx >= 0f) { lx = fx; ly = fy } else { lx = -1f; ly = -1f }
                speed += (inst.coerceAtMost(6f) - speed) * (dt * 12f).coerceAtMost(1f)
                load = (load - dt * 4f).coerceAtLeast(0f)
                swingCd -= dt
                // élan d'un geste rapide (hache du titan, sabre laser) : un souffle par élan
                val swing = ts.swing
                // Topiaire : pendant l'arrosage, le doigt tient l'arrosoir, pas l'outil -> ni élan ni moteur
                val watering = g.waterPhase >= 0f
                if (swing != null && g.fingerDown && !g.over && !watering && speed > 1.4f && swingCd <= 0f) { swing.play(ts.swingVol, 0.92f, 1.08f); swingCd = 0.4f }
                if (!g.fingerDown) swingCd = minOf(swingCd, 0.05f)
                // moteur des outils électriques : boucle tant que le doigt est posé, qui suit la vitesse du geste
                val wantMotor = ts.loop != null && g.fingerDown && !g.over && !watering
                if (wantMotor && motor == 0) {
                    if (fading != 0) { Sfx.stopStream(fading); fading = 0 }
                    motor = GardenSfx.startMotor(ts)
                    // accent de démarrage seulement après une vraie pause (pas à chaque geste d'une rafale)
                    if (motor != 0 && motorOffT > 0.8f) ts.start?.play(ts.startVol, 0.96f, 1.04f)
                }
                motorOffT = if (motor != 0) 0f else motorOffT + dt
                if (motor != 0) {
                    if (wantMotor) GardenSfx.driveMotor(ts, motor, speed, load)
                    else { fading = motor; fadeT = 0f; motor = 0 }
                }
                if (fading != 0) {
                    fadeT += dt
                    val k = 1f - fadeT / 0.14f
                    if (k <= 0f) { Sfx.stopStream(fading); fading = 0 }
                    else { Sfx.setStreamVolume(fading, ts.loopVol * k * k); Sfx.setStreamRate(fading, 0.8f + 0.2f * k) }
                }
                // évènements de l'image : relevés d'abord (la hache joue son « TCHAK » à la place de sa coupe du même instant)
                frameEv.clear()
                while (true) frameEv.add(g.events.poll() ?: break)
                val tchakNow = "tchak" in frameEv
                for (e in frameEv) {
                    when (e) {
                        // Tous les sons du jardin ont leurs variantes (GardenSfx) : jamais deux fois le même fichier de suite.
                        "begin" -> GardenSfx.roundStart(ts)
                        "swish" -> if (!g.tool.electric && ts.swing == null) GardenSfx.SWISH.play(0.6f, 0.93f, 1.1f)
                        "launch" -> GardenSfx.LAUNCH.play(0.55f, 0.9f, 1.12f)
                        "cut" -> {
                            // le son de l'outil équipé + brindille et feuilles ; la lame qui mord fait peiner le moteur
                            if (!tchakNow) GardenSfx.cut(ts)
                            load = 1f
                            Haptics.tap(ctx)
                        }
                        "bamboo" -> { GardenSfx.BAMBOO.play(0.9f, 0.98f, 1.02f); Haptics.tap(ctx) }   // (accordé : hauteur à peine variée)
                        "chew" -> GardenSfx.CHEW.play(0.6f, 0.92f, 1.1f)
                        "oops" -> GardenSfx.UHOH.play(0.8f)                     // le « non » : deux notes de bois qui descendent
                        "miss" -> GardenSfx.MISS.play(0.85f, 0.96f, 1.04f)
                        "sting" -> { GardenSfx.STING.play(0.95f); Haptics.tap(ctx) }
                        "nest" -> { GardenSfx.NEST.play(0.9f); Haptics.tap(ctx) }
                        "dead" -> GardenSfx.DEAD.play(1f)
                        "done" -> GardenSfx.DONE.play(0.9f)
                        "newbush" -> GardenSfx.NEWBUSH.play(0.85f)
                        "multi" -> { GardenSfx.SLOWMO.play(0.8f); Haptics.tap(ctx) }
                        "combo3" -> GardenSfx.combo(3)
                        "combo4" -> GardenSfx.combo(4)
                        "combo5" -> GardenSfx.combo(5)
                        "combo6" -> GardenSfx.combo(6)
                        "combo7" -> GardenSfx.combo(7)
                        "combo8" -> GardenSfx.combo(8)
                        "timeup" -> GardenSfx.TIMEUP.play(1f)
                        "tchak" -> { GardenSfx.TCHAK.play(1f, 0.97f, 1.04f); Haptics.tap(ctx) }
                        "nuke" -> { GardenSfx.NUKE.play(1f); Haptics.tap(ctx) }
                        "splat" -> { GardenSfx.SPLAT.play(0.9f, 0.94f, 1.08f); Haptics.tap(ctx) }
                        "gold" -> { GardenSfx.GOLD.play(1f); GardenSfx.cut(ts, 0.6f); load = 1f; Haptics.tap(ctx) }
                        "watered" -> { GardenSfx.WATERED.play(0.95f); Haptics.tap(ctx) }
                    }
                }
                if (g.over && phase == GPhase.PLAY && !rewarded) {
                    rewarded = true
                    // récompenses : pièces = score/10, bonus x2 sur la première partie du jour, streak
                    val day = today()
                    var coins = g.score / 10
                    dailyBonus = Settings.gardenDailyBonusDay.value != day
                    if (dailyBonus) { coins *= 2; Settings.setGardenDailyBonusDay(day) }
                    if (Settings.gardenLastDay.value != day) {
                        val yesterday = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(System.currentTimeMillis() - 86_400_000L))
                        val streak = if (Settings.gardenLastDay.value == yesterday) Settings.gardenStreak.intValue + 1 else 1
                        Settings.setGardenStreak(streak, day)
                    }
                    earned = coins
                    Settings.addCoins(coins)
                    for ((shape, prec) in g.plantPrecisions) Settings.setGardenPrecision(shape, prec)
                    controller.score = g.score; controller.finish()
                }
                // Rush : le jardinier fête la fin devant la haie pendant deux secondes avant l'écran de score
                // (le score et les pièces sont déjà enregistrés : quitter pendant la fête ne fait rien perdre)
                // Tranche : le bandeau de fin et le jardin au ralenti restent ~2 s à l'écran
                if (rewarded && phase == GPhase.PLAY && g.overT >= (when (g.mode) { GMode.RUSH -> 2.1f; GMode.ZEN -> 2.2f; else -> 2.4f })) { phase = GPhase.RESULT; break }
                if (phase != GPhase.PLAY) break
            }
        } finally { Sfx.stopStream(motor); Sfx.stopStream(fading) }
    }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.bleed().fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFCDEBC7), Color(0xFF8CC7A1)))))
        when (phase) {
            GPhase.MENU -> GardenMenu(onBack = onBack, onWorkshop = { Sfx.play("gz_tick"); phase = GPhase.WORKSHOP },
                onPlay = { m, easy -> Sfx.play("gz_tick"); mode = m; sliceEasy = easy; phase = GPhase.PLAY; runToken++ })
            GPhase.WORKSHOP -> WorkshopScreen(onBack = { phase = GPhase.MENU }, show = workshopTool)   // GardenWorkshopUi.kt
            // PLAY et RESULT partagent la même vue 3D : à la fin de la partie le jardin continue de vivre derrière l'écran de fin
            GPhase.PLAY, GPhase.RESULT -> {
                val g = game
                if (g != null && glView != null) {
                    // (clé : « Rejouer » crée une nouvelle vue 3D, la précédente doit quitter l'écran)
                    androidx.compose.runtime.key(glView) { AndroidView(factory = { glView.also { it.onResume() } }, modifier = Modifier.bleed().fillMaxSize()) }
                    if (phase == GPhase.PLAY) {
                        SwipeLayer(g, glView, tick)
                        // le Rush et la Tranche ont leur interface à eux : HUD dessiné (GardenRushUi.kt, GardenSliceUi.kt)
                        when (g.mode) {
                            GMode.RUSH -> { FloatingTexts(g, tick); RushOverlay(g) { m -> Sfx.play("gz_coin", 0.65f, (0.9f + m * 0.07f).coerceAtMost(1.5f)) } }
                            GMode.SLICE -> SliceOverlay(g)
                            else -> TopiaryOverlay(g)
                        }
                    }
                }
                if (phase == GPhase.PLAY) BackButton(onBack = pause::show, modifier = Modifier.align(Alignment.TopStart))
                // écran de fin (GardenResultUi.kt) : une scène par mode, posée sur le jardin
                else GardenResult(g, mode, controller.score, earned, dailyBonus, controller.isNewTopScore, gameKey,
                    onReplay = { phase = GPhase.PLAY; runToken++ }, onBack = { phase = GPhase.MENU }, onWorkshop = { phase = GPhase.WORKSHOP })
            }
        }
        GamePauseMenu(pause, Color(0xFF2E7A40), onRestart = { runToken++ }, onQuit = { phase = GPhase.MENU })
    }
}

// ---------------------------------------------------------------------------

/** Textes flottants du monde 3D (+10, COMBO, Parfait !) projetés à l'écran par le renderer. */
@Composable
private fun FloatingTexts(g: GardenGame, frame: Int) {
    @Suppress("UNUSED_EXPRESSION") frame
    val density = LocalDensity.current
    Box(Modifier.bleed().fillMaxSize()) {
        for (t in g.textSnap) {
            if (t.sx < -500f) continue
            val a = (t.life / 0.5f).coerceIn(0f, 1f)
            val w = with(density) { if (t.big) 260.dp.roundToPx() else 120.dp.roundToPx() }
            Text(t.text, color = Color(t.r, t.g, t.b).copy(alpha = a), fontWeight = FontWeight.ExtraBold, fontSize = if (t.big) 30.sp else 20.sp, textAlign = TextAlign.Center,
                modifier = Modifier.offset { IntOffset((t.sx - w / 2).toInt(), (t.sy - 40).toInt()) }.width(with(density) { w.toDp() }))
        }
    }
}

/** Couche tactile : envoie les points du swipe au jeu (thread GL) et dessine la traînée de coupe. */
@Composable
private fun SwipeLayer(g: GardenGame, glView: GardenGlView, tick: Int) {
    val pts = remember { ArrayList<Offset>() }
    var ver by remember { mutableIntStateOf(0) }
    Box(Modifier.bleed().fillMaxSize().pointerInput(g) {
        // doigt simplement posé (sans glisser) : sert à l'arrosoir de la Topiaire
        detectTapGestures(onPress = { g.holding = true; try { tryAwaitRelease() } finally { g.holding = false } })
    }.pointerInput(g) {
        // Topiaire : un glisser qui COMMENCE dans le bas de l'écran (sous la plante) TOURNE la plante
        // au lieu de couper — la rotation auto se met alors en pause quelques secondes.
        var rotMode = false
        detectDragGestures(
            onDragStart = { p ->
                rotMode = g.mode == GMode.ZEN && p.y > size.height * 0.76f
                if (!rotMode) { pts.clear(); pts.add(p); g.fingerDown = true; g.fingerX = p.x; g.fingerY = p.y; g.swipe.add(floatArrayOf(p.x, p.y, 1f)) }
                ver++
            },
            onDrag = { change, drag -> change.consume()
                if (rotMode) { glView.queueEvent { g.rotateBy(-drag.x * 0.35f) } }
                else { val p = change.position; pts.add(p); if (pts.size > 18) pts.removeAt(0)
                    g.fingerX = p.x; g.fingerY = p.y; g.swipe.add(floatArrayOf(p.x, p.y, 1f)) }
                ver++ },
            onDragEnd = { rotMode = false; g.fingerDown = false; g.fingerX = -1f; g.swipe.add(floatArrayOf(0f, 0f, 0f)); pts.clear(); ver++ },
            onDragCancel = { rotMode = false; g.fingerDown = false; g.fingerX = -1f; g.swipe.add(floatArrayOf(0f, 0f, 0f)); pts.clear(); ver++ }
        )
    }) {
        @Suppress("UNUSED_EXPRESSION") tick; @Suppress("UNUSED_EXPRESSION") ver
        Canvas(Modifier.fillMaxSize()) {
            // (la Tranche dessine sa lame et son voile rouge dans la scène 3D / son interface)
            val slice = g.glTrail
            if (pts.size >= 2 && !slice) {
                val p = Path(); p.moveTo(pts[0].x, pts[0].y); for (i in 1 until pts.size) p.lineTo(pts[i].x, pts[i].y)
                drawPath(p, if (g.tool.id == 15) Color(0xFF7CFF6B).copy(alpha = 0.22f) else Color.White.copy(alpha = 0.35f), style = Stroke(width = size.width * g.tool.band * 2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(p, if (g.tool.electric && g.tool.tier == 5) Color(0xFF7CFF6B) else Color.White, style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            if (g.flash > 0f && !slice) drawRect(Color(0xFFFF6B6B).copy(alpha = g.flash * 0.35f))
            // laser de la tronçonneuse nucléaire : voile vert + faisceau prolongé d'un bord à l'autre de l'écran
            val la = g.laser
            if (la > 0f) {
                drawRect(Color(0xFF7CFF6B).copy(alpha = la * 0.22f))
                var dx = g.laserX1 - g.laserX0; var dy = g.laserY1 - g.laserY0
                val l = kotlin.math.sqrt(dx * dx + dy * dy)
                if (l < 1f) { dx = 1f; dy = 0f } else { dx /= l; dy /= l }
                val ext = size.width + size.height
                val s = Offset(g.laserX0 - dx * ext, g.laserY0 - dy * ext); val e = Offset(g.laserX1 + dx * ext, g.laserY1 + dy * ext)
                drawLine(Color(0xFF7CFF6B).copy(alpha = la * 0.55f), s, e, strokeWidth = size.width * 0.07f * la, cap = StrokeCap.Round)
                drawLine(Color.White.copy(alpha = la), s, e, strokeWidth = 10f * la + 2f, cap = StrokeCap.Round)
            }
        }
    }
}
