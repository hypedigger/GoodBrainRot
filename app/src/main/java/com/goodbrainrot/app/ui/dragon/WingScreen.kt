package com.goodbrainrot.app.ui.dragon

import com.goodbrainrot.app.ui.quizStar
import com.goodbrainrot.app.ui.title.Titles
import com.goodbrainrot.app.ui.title.TouchStart
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.GameMusic
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.AgeBand
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.data.HighScores
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.DarkEdges
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.GamePauseMenu
import com.goodbrainrot.app.ui.KeepFullFrameRate
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.rememberGamePause
import com.goodbrainrot.app.ui.unbleed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

// ===========================================================================
// « Ailes de braise » — l'écran : le monde dessous ; par-dessus, la carte des vols, les repères, la fin.
// ===========================================================================
internal enum class WingPhase { MAP, PLAY, END }

/** Ce que l'enfant a déjà fait, gardé par profil. */
internal object WingBook {
    const val LEVELS = 8
    /** Étoiles qu'il faut pour chaque dragon. */
    val LOOKS = intArrayOf(0, 4, 9, 15, 21)
    fun stars(i: Int) = ChildData.int("wing_s$i", 0).coerceIn(0, 3)
    fun rings(i: Int) = ChildData.int("wing_r$i", 0) == 1
    fun lights(i: Int) = ChildData.int("wing_b$i", 0) == 1
    /** La grande créature de ce pays, apaisée. */
    fun calm(i: Int) = ChildData.int("wing_g$i", 0) == 1
    fun total() = (0 until LEVELS).sumOf { stars(it) }
    fun medals() = (0 until LEVELS).count { rings(it) } + (0 until LEVELS).count { lights(it) } + (0 until LEVELS).count { calm(it) }
    /** Les deux premiers pays sont ouverts ; chaque arrivée ouvre le suivant. */
    fun open(i: Int) = i < 2 || stars(i) > 0 || stars(i - 1) > 0
    val look: Int get() = ChildData.int("wing_look", 0).coerceIn(0, LOOKS.size - 1).let { if (total() >= LOOKS[it]) it else 0 }
    val pal: Boolean get() = ChildData.int("wing_pal", 0) == 1
}

internal val WING_NAMES = intArrayOf(R.string.wing_l0, R.string.wing_l1, R.string.wing_l2, R.string.wing_l3, R.string.wing_l4, R.string.wing_l5, R.string.wing_l6, R.string.wing_l7)
/** La forêt géante a deux musiques : flûte, violon et tambours, puis la chasse, une partie sur deux. */
private const val WOODS = 1; private val WOODS_MUSIC = intArrayOf(R.raw.dg_m_celtic, R.raw.dg_m_hunt)
private val MUSIC = intArrayOf(R.raw.vv_m_tropic, R.raw.dg_m_celtic, R.raw.vv_m_frost, R.raw.vv_m_works, R.raw.vv_m_gp, R.raw.vv_m_west, R.raw.cs_stage5, R.raw.vv_m_night)

@Stable
internal class WingHud {
    var orbs by mutableIntStateOf(0); var all by mutableIntStateOf(1); var progress by mutableFloatStateOf(0f)
    var free by mutableStateOf(false)
    var aim by mutableStateOf(false); var over by mutableStateOf(false); var perched by mutableStateOf(false); var hand by mutableIntStateOf(0); var how by mutableIntStateOf(0)
    /** Les lanternes de la grande créature : combien, combien d'allumées (0 : pas de rencontre). */
    /** La réserve de feu (faux [gauge] : à volonté), vide ou non, et la super flamme gagnée (0 : aucune). */
    var gauge by mutableStateOf(false); var fuel by mutableFloatStateOf(1f); var dry by mutableStateOf(false); var sup by mutableFloatStateOf(0f)
    var lamps by mutableIntStateOf(0); var lit by mutableIntStateOf(0)
    fun reset() { orbs = 0; all = 1; progress = 0f; free = false; aim = false; over = false; perched = false; hand = 0; how = 0; lamps = 0; lit = 0; fuel = 1f; dry = false; sup = 0f }
}
internal class WingResult(val level: Int, val stars: Int, val before: Int, val score: Int, val best: Int, val record: Boolean, val rings: Boolean, val lights: Boolean, val hasRings: Boolean, val hasLights: Boolean, val earned: Int, val newLook: Int, val newLevel: Boolean, val calm: Boolean, val hasCalm: Boolean, val foe: Int)

/** Petites photos des pays et des dragons (dossier assets/dragon). */
internal class WingPhotos(private val ctx: Context) {
    private val done = HashMap<String, ImageBitmap?>()
    fun get(k: String): ImageBitmap? = done.getOrPut(k) { try { ctx.assets.open("dragon/$k.jpg").use { BitmapFactory.decodeStream(it) }?.asImageBitmap() } catch (_: Exception) { null } }
}

@Composable
fun WingScreen(onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current; val stage = remember { WingStage() }; val renderer = remember { WingRenderer(context, stage) }; val view = remember { WingGlView(context, renderer) }; val sound = remember { WingSound() }; val photos = remember { WingPhotos(context) }
    val hud = remember { WingHud() }; var phase by remember { mutableStateOf(WingPhase.MAP) }; var title by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(true) }; var level by remember { mutableIntStateOf(ChildData.int("wing_level", 0).coerceIn(0, WingBook.LEVELS - 1).let { if (WingBook.open(it)) it else 0 }) }
    var round by remember { mutableIntStateOf(0) }; var token by remember { mutableIntStateOf(0) }; var result by remember { mutableStateOf<WingResult?>(null) }; var failed by remember { mutableStateOf(false) }; var look by remember { mutableIntStateOf(WingBook.look) }
    val band = remember { when (Profiles.current().age) { AgeBand.AGE_3_4 -> 0; AgeBand.AGE_7_PLUS -> 2; else -> 1 } }
    stage.look1 = look; stage.title = title; var easy by remember { mutableStateOf(ChildData.int("wing_easy", 0) == 1) }; stage.easy = easy

    fun load(show: Boolean) { val turn = ChildData.int("wing_rival", 0); if (!show) ChildData.put("wing_rival" to (turn + 1) % 2); token = stage.open(level, show, band, (System.nanoTime() / 1000 % 100000).toInt(), if (show) -1 else turn) }
    val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(lifecycle, view) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) { stage.sim?.release(); sound.stop(); view.onPause() } else if (e == Lifecycle.Event.ON_RESUME) { view.onResume(); sound.start() } }
        lifecycle.lifecycle.addObserver(obs)
        onDispose { lifecycle.lifecycle.removeObserver(obs); view.onPause(); sound.close(); GameMusic.stop(); Tts.stop() }
    }
    LaunchedEffect(Unit) { stage.withPal = WingBook.pal; load(true); while (true) { delay(300); if (renderer.failed || stage.broken) failed = true } }

    fun choose(i: Int) { if (i == level) return; level = i; load(true) }
    fun play(i: Int) { level = i; ChildData.put("wing_level" to i); Tts.stop(); hud.reset(); result = null; stage.withPal = WingBook.pal; load(false); phase = WingPhase.PLAY; round++; GameMusic.playRes(context, if (i == WOODS) WOODS_MUSIC[round % WOODS_MUSIC.size] else MUSIC[i]) }
    fun map() { stage.sim?.release(); Tts.stop(); GameMusic.stop(); result = null; stage.withPal = WingBook.pal; phase = WingPhase.MAP; round++; load(true) }
    BackHandler(enabled = phase == WingPhase.END) { map() }
    val pause = rememberGamePause(phase == WingPhase.PLAY && !failed && !hud.over)
    LaunchedEffect(pause.open) { stage.sim?.release() }
    KeepFullFrameRate(phase != WingPhase.MAP)
    LaunchedEffect(phase, round) { if (phase == WingPhase.PLAY) follow(context, stage, hud, sound, level, token, band) { r -> result = r; phase = WingPhase.END } else { sound.tone.fire = 0f } }
    LaunchedEffect(phase) { if (phase == WingPhase.MAP) while (true) { sound.tone.speed = 0.10f; delay(500) } }

    DarkEdges(level == 3 || level == 7)
    Box(Modifier.bleed().fillMaxSize().background(Color(0xFFA9BFD6))) {
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
        Cover(level, stage, renderer, failed)
        if (phase == WingPhase.PLAY) Box(Modifier.fillMaxSize().pointerInput(round) {
            awaitPointerEventScope {
                var id = -1L; var down = 0L; var gone = 0f
                while (true) {
                    val e = awaitPointerEvent(); val s = stage.sim ?: continue; val c = e.changes.firstOrNull { it.pressed && it.id.value == id } ?: e.changes.firstOrNull { it.pressed }
                    if (c == null) { if (id != -1L) { id = -1L; s.holding = false; if (e.changes.any() && e.changes.first().uptimeMillis - down < 260 && gone < 0.03f) s.tap() }; continue }
                    if (c.id.value != id) { id = c.id.value; down = c.uptimeMillis; gone = 0f; s.holding = true; hud.hand = 0 } else { val d = c.position - c.previousPosition; gone += (abs(d.x) + abs(d.y)) / size.width; s.drag(d.x / size.width, -d.y / size.height) }
                    c.consume()
                }
            }
        })
        Box(Modifier.fillMaxSize().unbleed()) {
            when {
                failed -> Box(Modifier.align(Alignment.Center).padding(24.dp).menuGlass(20.dp).padding(18.dp)) { QuizText(stringResource(R.string.wing_unsupported), maxSp = 20f, maxLines = 4) }
                phase == WingPhase.MAP && title -> { val total = remember { WingBook.total() }; TouchStart(Titles.DRAGON, stringResource(R.string.activity_dragon), minOf(LocalConfiguration.current.screenWidthDp, LocalConfiguration.current.screenHeightDp).let { (it / 400f).coerceIn(0.84f, 1.5f) }, if (total > 0) "$total / ${WingBook.LEVELS * 3}" else null, 0.56f, { quizStar(center, size.minDimension * 0.46f, true) }) { title = false } }
                phase == WingPhase.MAP -> WingMap(level, look, photos, if (band == 0) null else easy, { easy = it; ChildData.put("wing_easy" to (if (it) 1 else 0)) }, onChoose = ::choose, onLook = { look = it; ChildData.put("wing_look" to it) }, onPlay = { play(level) })
                phase == WingPhase.PLAY -> WingHudLayer(hud, band) { stage.sim?.fireHeld = it }
                else -> result?.let { r -> WingEnd(r, photos, sound, onReplay = { play(r.level) }, onNext = { val n = r.level + 1; if (n < WingBook.LEVELS) play(n) else map() }, onMap = { map() }, onOpenReward = onOpenReward) }
            }
            if (phase != WingPhase.PLAY || !hud.over) BackButton(onBack = { if (phase == WingPhase.MAP) onBack() else if (phase == WingPhase.PLAY && !failed) pause.show() else map() })
        }
        GamePauseMenu(pause, Color(0xFF1F5A6E), onRestart = { play(level) }, onQuit = { map() })
    }
}

/** La photo du pays choisi cache la scène tant que ce pays n'est pas vraiment dessiné : on ne voit jamais le précédent. */
@Composable
private fun Cover(level: Int, stage: WingStage, renderer: WingRenderer, failed: Boolean) {
    val context = LocalContext.current; val conf = LocalConfiguration.current; val wide = conf.screenWidthDp > conf.screenHeightDp; val shots = remember(wide) { mutableStateMapOf<Int, ImageBitmap>() }
    LaunchedEffect(wide) { for (i in listOf(level) + (0 until WingBook.LEVELS).filter { it != level && WingBook.open(it) }) { val b = withContext(Dispatchers.IO) { try { context.assets.open("dragon/${if (wide) "w" else "t"}$i.jpg").use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }) }?.asImageBitmap() } catch (_: Exception) { null } }; if (b != null) shots[i] = b } }
    var on by remember { mutableIntStateOf(level) }; var under by remember { mutableIntStateOf(-1) }; val veil = remember { Animatable(1f) }
    LaunchedEffect(level, failed) {
        if (failed) { stage.covered = false; veil.snapTo(0f); return@LaunchedEffect }
        if (renderer.place == level && veil.value == 0f) return@LaunchedEffect
        if (on != level) { stage.covered = false; under = if (veil.value > 0.5f) on else -1; veil.snapTo(0f); on = level; var n = 0; while (shots[level] == null && n++ < 20) delay(16) }
        veil.animateTo(1f, tween(190)); under = -1; withFrameNanos { }; stage.covered = true
        while (renderer.place != level) delay(30)
        delay(90); stage.covered = false; veil.animateTo(0f, tween(380))
    }
    if (under >= 0) shots[under]?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    if (veil.value > 0f) shots[on]?.let { Image(it, null, Modifier.fillMaxSize().graphicsLayer { alpha = veil.value }, contentScale = ContentScale.Crop) }
}

private fun ms() = FramePacer.playTime() / 1_000_000L

/** Dit plusieurs choses à la suite (la voix ne sait en dire qu'une à la fois). */
private fun CoroutineScope.tell(vararg what: String): Job = launch { for (w in what) { if (!Tts.speak(w)) return@launch; delay(260); var left = 6000; while (left > 0 && Tts.isSpeaking) { delay(40); left -= 40 }; delay(60) } }

/** Un vol, vu de l'écran : sons, voix, repères, puis le bilan. */
private suspend fun follow(context: Context, stage: WingStage, hud: WingHud, sound: WingSound, level: Int, token: Int, band: Int, done: (WingResult) -> Unit) = coroutineScope {
    while (stage.opened != token || stage.sim.let { it == null || it.show }) withFrameNanos { }
    // (l'ancien vol peut encore être là le temps du fondu)
    val first = stage.sim; if (stage.changing) { while (stage.changing) withFrameNanos { } }; val sim = stage.sim ?: first!!
    hud.all = sim.par; hud.hand = 1; val t0 = ms(); var voice: Job? = null; var strokes = stage.strokes; var rung = false; var called = false; val s = context.resources
    fun speak(vararg w: String) { voice?.cancel(); voice = tell(*w) }
    if (ChildData.int("wing_told", 0) < 2) { hud.how = 1; ChildData.put("wing_told" to ChildData.int("wing_told", 0) + 1); launch { delay(1300); speak(s.getString(R.string.wing_how)); delay(10500); if (hud.how == 1) hud.how = 0 } }
    while (true) {
        withFrameNanos { }
        if (stage.sim !== sim) return@coroutineScope
        val now = ms(); val fly = sim.state == WingSim.State.FLY || sim.state == WingSim.State.LAND
        sound.tone.speed = if (fly) (sim.speed / 46f).coerceIn(0.1f, 1f) else 0.12f; sound.tone.fire = if (sim.fire > 0.3f || sim.burn?.clashing == true) 1f else 0f; sound.tone.hush = Tts.isSpeaking; sound.tone.rain = stage.wet; sound.tone.water = stage.near
        if (stage.strokes != strokes) { strokes = stage.strokes; sound.tone.stroke() }
        hud.free = sim.hands // les conseils attendent que l'enfant tienne les rênes : ils cacheraient son visage au départ
        while (true) {
            val e = sim.poll() ?: break
            when (e.type) {
                WingEvent.ORB -> sound.orb()
                WingEvent.RING -> { sound.ring(false); Haptics.tap(context) }
                WingEvent.HARD -> { sound.ring(true); Haptics.success(context) }
                WingEvent.BUMP -> { sound.bump(); Haptics.tap(context) }
                WingEvent.LIGHT -> { sound.light(); Haptics.tap(context) }
                WingEvent.LIFT -> sound.lift()
                WingEvent.MELT -> sound.melt()
                WingEvent.CAGE -> speak(s.getString(R.string.wing_cage))
                WingEvent.FRIEND -> { sound.friend(); Haptics.success(context); ChildData.put("wing_pal" to 1); speak(s.getString(R.string.wing_free)) }
                WingEvent.KITE -> { sound.kite(e.n); Haptics.tap(context) }
                WingEvent.FLOCK -> { sound.flock(); Haptics.success(context) }
                WingEvent.THUNDER -> sound.thunder(e.v)
                WingEvent.RUMBLE -> sound.rumble()
                WingEvent.PASSED -> sound.lift()
                WingEvent.OVERTAKE -> { sound.lift(); sound.ring(true); Haptics.success(context) }
                WingEvent.RACE -> sound.flock()
                WingEvent.GIANT -> { sound.rumble(); Haptics.tap(context) }
                WingEvent.STOMP -> { sound.rumble(); Haptics.tap(context) }
                WingEvent.LAMP -> { sound.light(); sound.kite((e.v * 6f).toInt()); Haptics.tap(context) }
                WingEvent.DODGE -> sound.orb()
                WingEvent.SOOTY -> { sound.soot(); Haptics.tap(context) }
                WingEvent.COUGH -> sound.cough(sim.burn?.coughs ?: 0)
                WingEvent.CLASH -> { sound.ignite(0.6f); Haptics.tap(context) }
                WingEvent.GAVE -> { sound.gave(); Haptics.success(context) }
                WingEvent.FIZZ -> sound.fizz()
                WingEvent.SINGED -> { sound.ignite(0.5f); Haptics.tap(context) }
                WingEvent.HOOP -> { sound.hoop(e.n); Haptics.tap(context) }
                WingEvent.TRAIL -> { sound.flock(); Haptics.success(context) }
                WingEvent.PRIZE -> { when (e.n) { Prize.MAGNET -> sound.friend(); Prize.BLAZE -> { sound.kite(6); sound.flock() }; Prize.RUSH -> { sound.lift(); sound.flock() }; else -> { sound.ring(true); sound.light() } }; Haptics.success(context) }
                WingEvent.EMPTY -> { sound.fizz(); Haptics.tap(context); if (ChildData.int("wing_gauge", 0) < 2 && hud.how == 0) { ChildData.put("wing_gauge" to ChildData.int("wing_gauge", 0) + 1); hud.how = 5; launch { delay(5500); if (hud.how == 5) hud.how = 0 } } }
                WingEvent.SUPER -> { sound.ignite(0.6f); sound.flock(); Haptics.success(context); if (hud.how == 0 && band > 0) { hud.how = 6; launch { delay(2600); if (hud.how == 6) hud.how = 0 } } }
                WingEvent.SOOTHED -> { sound.friend(); sound.beacon(); Haptics.success(context) }
                WingEvent.NEAR_PERCH -> { hud.over = true; hud.how = 0 }
                WingEvent.LANDED -> { hud.perched = true; speak(s.getString(R.string.wing_beacon)) }
                WingEvent.BEACON -> { sound.beacon(); Haptics.success(context) }
                WingEvent.FIRE -> hud.perched = false
                WingEvent.DONE -> {
                    val before = WingBook.stars(level); val total = WingBook.total(); val rings = sim.hardAll > 0 && sim.hardN == sim.hardAll; val lights = sim.lightAll > 0 && sim.lightN == sim.lightAll; val calm = sim.duel?.calm == true; val earned = Rewards.wings(sim.stars, before, sim.kiteN); val board = HighScores.Games.WINGS + level; val old = HighScores.best(board); val record = HighScores.record(board, sim.score) && old > 0; val next = level + 1 < WingBook.LEVELS && !WingBook.open(level + 1)
                    ChildData.put("wing_s$level" to maxOf(before, sim.stars)); if (rings) ChildData.put("wing_r$level" to 1); if (lights) ChildData.put("wing_b$level" to 1); if (calm) ChildData.put("wing_g$level" to 1); Settings.addCoins(earned); val after = WingBook.total(); val fresh = WingBook.LOOKS.indexOfLast { it in (total + 1)..after }
                    done(WingResult(level, sim.stars, before, sim.score, maxOf(old, sim.score), record, rings, lights, band > 0 && sim.hardAll > 0, sim.lightAll > 0, earned, fresh, next, calm, sim.duel != null, sim.duel?.foe?.kind ?: 0)); return@coroutineScope
                }
            }
        }
        if (hud.orbs != sim.score) hud.orbs = sim.score
        if (hud.gauge == sim.endless) hud.gauge = !sim.endless; if (abs(sim.fuel - hud.fuel) > 0.008f || (sim.fuel == 1f && hud.fuel != 1f)) hud.fuel = sim.fuel; if (hud.dry != sim.dry) hud.dry = sim.dry; val sup = (sim.blaze / 6f).coerceAtMost(1f); if (abs(sup - hud.sup) > 0.01f || (sup == 0f && hud.sup != 0f)) hud.sup = sup
        val duel = sim.duel; if (duel != null) { val n = if (sim.dueling && duel.rise > 0.6f) duel.lamps.size else 0; if (hud.lamps != n) hud.lamps = n; if (hud.lit != duel.lit) hud.lit = duel.lit }
        // la première fois autour d'une grande créature, une phrase dit quoi faire ; elle s'en va dès la première lanterne
        if (hud.lamps > 0 && hud.lit == 0 && !called) { called = true; if (ChildData.int("wing_lamp", 0) == 0) { ChildData.put("wing_lamp" to 1); hud.how = if (band == 0) 4 else 3; launch { delay(9000); if (hud.how in 3..4) hud.how = 0 } } }; if (hud.how in 3..4 && hud.lit > 0) hud.how = 0
        val p = (sim.t / sim.plan.length).coerceIn(0f, 1f); if (abs(p - hud.progress) > 0.004f) hud.progress = p
        val aim = sim.aim != null && sim.fire < 0.3f; if (aim != hud.aim) hud.aim = aim
        if (aim && !rung && band > 0 && sim.aim!!.kind.let { it == Target.TORCH || it == Target.KITE } && ChildData.int("wing_fire", 0) < 2) { rung = true; ChildData.put("wing_fire" to ChildData.int("wing_fire", 0) + 1); hud.how = 2; speak(s.getString(R.string.wing_fire)); launch { delay(6000); if (hud.how == 2) hud.how = 0 } }
        if (hud.hand == 1 && now - t0 > 10000) hud.hand = 0
    }
}
