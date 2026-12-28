package com.goodbrainrot.app.ui.cubes

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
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
import com.goodbrainrot.app.data.AgeRules
import com.goodbrainrot.app.data.AnimalSoundPlayer
import com.goodbrainrot.app.data.Animals
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.KeepFullFrameRate
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.unbleed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.hypot

// ===========================================================================
// « Cubidou » — l'écran : la vue OpenGL dessous, et par-dessus le choix de l'île, la boîte de matières, la promenade, les
// plans et la fin. Ici aussi : les sons, la voix, et l'enregistrement (trois îles par enfant, chacune avec sa photo).
// ===========================================================================

internal enum class CubePhase { MENU, PLANS, PLAY, PLAN, END }

/** Ce que les boutons affichent. */
@Stable
internal class CubeHud {
    var tool by mutableStateOf(Cube.RED); var taking by mutableStateOf(false); var night by mutableStateOf(false); var walking by mutableStateOf(false)
    var canUndo by mutableStateOf(false); var canRedo by mutableStateOf(false); var filled by mutableIntStateOf(0)
    /** Le nombre qu'on vient de dire ; [tick] change à chaque fois. */
    var number by mutableIntStateOf(0); var tick by mutableIntStateOf(0)
    /** Plan : réussi, il se compte ; bouton faux touché ; la main qui montre. */
    var won by mutableStateOf(false); var counting by mutableStateOf(false); var wrong by mutableIntStateOf(-1); var hand by mutableStateOf(false)
    fun reset(k: Cube) { tool = k; taking = false; night = false; walking = false; canUndo = false; canRedo = false; filled = 0; number = 0; won = false; counting = false; wrong = -1 }
}

internal val LANDS = arrayOf(Land.MEADOW, Land.BEACH, Land.SNOW)
internal val LAND_NAMES = intArrayOf(R.string.cube_land_meadow, R.string.cube_land_beach, R.string.cube_land_snow)
internal fun cubeName(k: Cube): Int = when (k) {
    Cube.RED -> R.string.color_red; Cube.ORANGE -> R.string.color_orange; Cube.YELLOW -> R.string.color_yellow; Cube.GREEN -> R.string.color_green; Cube.BLUE -> R.string.color_blue; Cube.PINK -> R.string.color_pink
    Cube.WHITE -> R.string.cube_m_white; Cube.GRASS -> R.string.cube_m_grass; Cube.SAND -> R.string.cube_m_sand; Cube.STONE -> R.string.cube_m_stone; Cube.WOOD -> R.string.cube_m_wood; Cube.BRICK -> R.string.cube_m_brick; Cube.GLASS -> R.string.cube_m_glass
    Cube.ROOF -> R.string.cube_m_roof; Cube.DOOR -> R.string.cube_m_door; Cube.FENCE -> R.string.cube_m_fence; Cube.LAMP -> R.string.ball_w_lantern; Cube.TREE -> R.string.ball_w_tree; Cube.FIR -> R.string.ball_w_firtree; Cube.FLOWER -> R.string.cube_m_flower
    else -> R.string.cube_m_water
}

/** Les îles d'un enfant, sur le disque. */
internal object CubeStore {
    fun code(i: Int) = ChildData.text("cubes_w$i")
    fun load(i: Int): CubeWorld = code(i)?.let { CubeWorld.decode(LANDS[i], it) } ?: CubeWorld(LANDS[i]).start()
    private val fresh by lazy { LANDS.map { CubeWorld(it).start().encode() } }
    /** (une île où rien n'a changé ne s'enregistre pas : il n'y a rien à recommencer) */
    fun save(i: Int, code: String) { if (i !in 0..2 || code.isEmpty()) return; val old = code(i); if (code != old && !(old == null && code == fresh[i])) ChildData.put("cubes_w$i" to code) }
    fun forget(i: Int) { ChildData.put("cubes_w$i" to null, "cubes_p$i" to null) }
    private fun file(i: Int): File? = ChildData.folder("cubes")?.let { it.mkdirs(); File(it, "island$i.jpg") }
    /** La photo, si elle montre bien l'île telle qu'elle est. */
    fun photo(i: Int): Bitmap? = try { if (ChildData.text("cubes_p$i") == "${(code(i) ?: "").hashCode()}") file(i)?.takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) } else null } catch (_: Exception) { null }
    fun keep(i: Int, b: Bitmap, of: String) { try { file(i)?.outputStream()?.use { b.compress(Bitmap.CompressFormat.JPEG, 88, it) }; ChildData.put("cubes_p$i" to "${of.hashCode()}") } catch (_: Exception) {} }
    val plans: Set<String> get() = ChildData.set("cubes_plans")
}

@Composable
fun CubeScreen(onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current
    val child = remember { Profiles.current() }; val rules = remember { AgeRules.of(child.age).cubes }; val kit = remember { CubeKits.of(rules.kit) }
    val stage = remember { CubeStage() }
    val renderer = remember { CubeRenderer.prewarm(child.avatar); CubeRenderer(stage, child.avatar) }
    val view = remember { CubeGlView(context, renderer) }
    val icons = remember { mutableStateMapOf<Int, ImageBitmap>() }; val photos = remember { mutableStateMapOf<Int, ImageBitmap>() }
    val hud = remember { CubeHud() }; val scope = rememberCoroutineScope()
    var phase by remember { mutableStateOf(CubePhase.MENU) }
    var slot by remember { mutableIntStateOf(ChildData.int("cubes_last", 0).coerceIn(0, 2)) }
    var plan by remember { mutableStateOf<CubePlan?>(null) }; var earned by remember { mutableIntStateOf(0) }
    var round by remember { mutableIntStateOf(0) }; var failed by remember { mutableStateOf(false) }
    val shown = remember { CubePlans.upTo(rules.plans) }

    fun keep() { val s = stage.saved; CubeStore.save(s.slot, s.code) }
    val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(lifecycle, view) {
        val main = Handler(Looper.getMainLooper())
        renderer.onIcon = { k -> renderer.icons[k]?.let { b -> main.post { icons[k] = b.asImageBitmap() } } }
        renderer.onPhoto = { i, b -> main.post { photos[i] = b.asImageBitmap() }; CubeStore.keep(i, b, CubeStore.code(i) ?: "") }
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) { keep(); CubeSound.quiet(); view.setPreserveEGLContextOnPause(!renderer.failed); view.onPause() } else if (e == Lifecycle.Event.ON_RESUME) view.onResume() }
        lifecycle.lifecycle.addObserver(obs)
        onDispose { keep(); lifecycle.lifecycle.removeObserver(obs); view.onPause(); renderer.onIcon = null; renderer.onPhoto = null; stage.close(); CubeSound.quiet(); GameMusic.stop(); Tts.stop(); AnimalSoundPlayer.stop() }
    }
    fun show(i: Int) { slot = i; val w = CubeStore.load(i); stage.post { stage.day(false); stage.open(w, i, CubeStage.Mode.SHOW) } }
    LaunchedEffect(Unit) {
        CubeSound.prepare(); show(slot); for (k in kit) if (k != Cube.WATER) renderer.wantIcon(k.code); renderer.wantIcon(CubeRenderer.HERO)
        withContext(Dispatchers.Default) { for (i in 0..2) { val b = CubeStore.photo(i); if (b != null) withContext(Dispatchers.Main) { photos[i] = b.asImageBitmap() } else renderer.shoot(i, CubeStore.load(i)) } }
    }
    // toutes les secondes : on enregistre ce qui a changé ; une 3D en panne est refaite à neuf au retour dans l'appli, et le message s'en va si elle marche
    LaunchedEffect(Unit) { while (true) { delay(1000); failed = renderer.failed; if (phase == CubePhase.PLAY) keep() } }

    fun pick(k: Cube, speak: Boolean) { hud.tool = k; hud.taking = false; stage.post { stage.tool = k; stage.taking = false }; if (speak) { CubeSound.ui(); Tts.speak(context.getString(cubeName(k))) } }
    fun take(on: Boolean) { hud.taking = on; stage.post { stage.taking = on }; CubeSound.ui() }
    fun play(i: Int) {
        slot = i; ChildData.put("cubes_last" to i); val k = Cube.of(ChildData.int("cubes_tool", kit[0].code)).takeIf { it in kit } ?: kit[0]; hud.reset(k); hud.hand = !ChildData.flag("cubes_seen"); phase = CubePhase.PLAY; round++
        val w = CubeStore.load(i); stage.events.clear(); stage.post { stage.tool = k; stage.day(false); stage.open(w, i, CubeStage.Mode.BUILD) }; GameMusic.playRes(context, R.raw.gz_lofi)
    }
    fun menu() {
        Tts.stop(); AnimalSoundPlayer.stop(); GameMusic.stop(); hud.walking = false; phase = CubePhase.MENU; round++
        keep()
        if (stage.slot == slot) { renderer.shoot(slot); stage.post { stage.day(false, true); stage.show() } } else show(slot)
    }
    fun start(p: CubePlan) {
        plan = p; val k = p.tools.firstOrNull() ?: Cube.RED; hud.reset(k); hud.hand = p.kind != PlanKind.COUNT && p.id !in CubeStore.plans && p.level == 0; phase = CubePhase.PLAN; round++
        stage.events.clear(); val w = p.world(); stage.post { stage.tool = k; stage.day(false); stage.hintAfter = rules.hint; stage.open(w, -1, CubeStage.Mode.BUILD, p, rules.hint <= 0f) }
        for (t in p.tools) renderer.wantIcon(t.code); GameMusic.playRes(context, R.raw.gz_lofi); Tts.speak(context.getString(p.title))
    }
    fun plans() { if (phase == CubePhase.MENU) keep(); Tts.stop(); GameMusic.stop(); phase = CubePhase.PLANS; round++; if (stage.slot !in 0..2) show(slot) }
    fun back() { when (phase) { CubePhase.MENU -> onBack(); CubePhase.PLANS -> menu(); CubePhase.PLAY -> if (hud.walking) { hud.walking = false; stage.post { stage.build() } } else menu(); else -> plans() } }
    BackHandler(enabled = phase != CubePhase.MENU) { back() }
    KeepFullFrameRate(phase == CubePhase.END)

    // ce qui se passe dans l'île : sons, voix, vibrations, repères
    LaunchedEffect(phase, round) {
        CubeSound.quiet()
        while (phase == CubePhase.PLAY || phase == CubePhase.PLAN) {
            withFrameNanos { }; CubeSound.frame(stage.baked)
            if (hud.canUndo != stage.canUndo) hud.canUndo = stage.canUndo; if (hud.canRedo != stage.canRedo) hud.canRedo = stage.canRedo; if (hud.filled != stage.filled) hud.filled = stage.filled
            while (true) {
                val e = stage.events.poll() ?: break
                when (e.type) {
                    CubeEvent.PLACE -> { CubeSound.place(Cube.of(e.a), e.b, phase == CubePhase.PLAN); Haptics.tap(context); if (hud.hand) { hud.hand = false; ChildData.put("cubes_seen" to true) } }
                    CubeEvent.REMOVE -> { CubeSound.remove(Cube.of(e.b)); Haptics.tap(context) }
                    CubeEvent.UNDO -> CubeSound.undo(e.a == 0); CubeEvent.TOCK -> CubeSound.tock(); CubeEvent.DOOR -> CubeSound.door(e.a == 1); CubeEvent.STEP -> CubeSound.step(Cube.of(e.a)); CubeEvent.HOP -> CubeSound.hop(); CubeEvent.LAND -> CubeSound.land(); CubeEvent.SPLASH -> CubeSound.splash()
                    CubeEvent.CRY -> Animals.byKey(CubeStage.petId(e.a))?.let { AnimalSoundPlayer.play(context, it, sayNameAfter = true, speakIfMissing = true) }
                    CubeEvent.PLAN_GOOD -> CubeSound.fits(e.a)
                    CubeEvent.PLAN_TINT -> { CubeSound.tock(); Tts.speak(context.getString(cubeName(Cube.of(e.a)))) }
                    CubeEvent.PLAN_DONE -> {
                        hud.won = true; hud.hand = false; CubeSound.good(); Haptics.success(context)
                        // (gagné dès maintenant : revenir pendant que les cubes se comptent ne fait rien perdre)
                        plan?.let { p -> val first = p.id !in CubeStore.plans; earned = Rewards.cubePlan(p.level, first); Settings.addCoins(earned); if (first) ChildData.put("cubes_plans" to CubeStore.plans + p.id) }
                    }
                    CubeEvent.COUNT -> { hud.number = e.a; hud.tick++; CubeSound.count(e.a); Tts.speak("${e.a}") }
                    CubeEvent.COUNTED -> { hud.counting = false; hud.wrong = -1; hud.number = 0 }
                    CubeEvent.PLAN_END -> { CubeSound.win(); Haptics.success(context); delay(1500); phase = CubePhase.END; return@LaunchedEffect }
                }
            }
        }
    }

    Box(Modifier.bleed().fillMaxSize().background(Color(0xFF9FD6F7))) {
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
        if (phase == CubePhase.PLAY || phase == CubePhase.PLAN) Box(Modifier.fillMaxSize().pointerInput(round) { hands(stage) { hud.walking } })
        if (phase == CubePhase.PLAY || phase == CubePhase.PLAN) DoorKnob(stage)
        Box(Modifier.fillMaxSize().unbleed()) {
            when {
                failed -> Box(Modifier.align(Alignment.Center).padding(24.dp).menuGlass(20.dp).padding(18.dp)) { QuizText(stringResource(R.string.ball_unsupported), maxSp = 20f, maxLines = 4) }
                phase == CubePhase.MENU -> CubeMenu(photos, shown, onPlay = ::play, onPlans = { CubeSound.ui(); plans() }) { i -> CubeStore.forget(i); photos.remove(i); show(i); scope.launch(Dispatchers.Default) { renderer.shoot(i, CubeStore.load(i)) } }
                phase == CubePhase.PLANS -> CubePlanList(shown) { CubeSound.ui(); start(it) }
                phase == CubePhase.PLAY -> CubePlayLayer(hud, stage, kit, icons, onPick = { pick(it, true); ChildData.put("cubes_tool" to it.code) }, onTake = ::take, onWalk = { on -> hud.walking = on; CubeSound.ui(); stage.post { if (on) stage.walk() else stage.build() } }) { hud.night = it; CubeSound.night(it); stage.post { stage.day(it) } }
                phase == CubePhase.PLAN -> plan?.let { p -> CubePlanLayer(hud, stage, p, icons, onPick = { pick(it, true) }, onTake = ::take) { i, n -> if (!hud.counting && !hud.won) { hud.counting = true; hud.number = 0; val ok = n == p.size; if (!ok) hud.wrong = i; Haptics.tap(context); Tts.stop(); stage.post { stage.countAll(ok) } } } }
                else -> plan?.let { p -> val next = shown.getOrNull(shown.indexOf(p) + 1) ?: shown.first(); CubeEnd(p, earned, onPlans = { plans() }, onNext = { start(next) }, onOpenReward = onOpenReward) }
            }
            BackButton(onBack = ::back)
        }
    }
}

/** Les doigts : un seul tourne l'île (ou montre où marcher), une tape pose, deux écartent et tournent. */
private suspend fun PointerInputScope.hands(stage: CubeStage, walking: () -> Boolean) {
    val slop = 11.dp.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false); val walk = walking(); var at = down.position; val from = at; var moved = false; var two = false; var spread = 0f; var time = down.uptimeMillis
        if (walk) stage.post { if (!stage.poke(from.x, from.y)) stage.lead(from.x, from.y) } else stage.post { stage.hold(true); stage.point(from.x, from.y) }
        while (true) {
            val e = awaitPointerEvent(); val on = e.changes.filter { it.pressed }; e.changes.forEach { it.consume() }
            if (on.isEmpty()) break
            val now = on[0].uptimeMillis; val dt = ((now - time) / 1000f).coerceIn(0.004f, 0.1f); time = now
            if (on.size >= 2) {
                val c = Offset((on[0].position.x + on[1].position.x) / 2f, (on[0].position.y + on[1].position.y) / 2f); val s = hypot(on[0].position.x - on[1].position.x, on[0].position.y - on[1].position.y).coerceAtLeast(20f)
                if (!two) { two = true; moved = true; stage.post { stage.hold(true); stage.unpoint(); stage.stay() } } else { val d = c - at; val k = s / spread; stage.post { stage.drag(d.x, d.y, dt); stage.zoom(c.x, c.y, k) } }
                spread = s; at = c; continue
            }
            val p = on[0].position; if (two) { at = p; continue }          // (un doigt levé après deux : plus rien ne bouge)
            if (walk) { if (p != at) stage.post { stage.lead(p.x, p.y) }; at = p; continue }
            if (!moved && (p - from).getDistance() > slop) { moved = true; at = p; stage.post { stage.unpoint() } }
            if (moved) { val d = p - at; at = p; if (d != Offset.Zero) stage.post { stage.drag(d.x, d.y, dt) } }
        }
        val tap = !moved && !walk
        stage.post { stage.hold(false); if (walk) stage.arrive() else if (tap) stage.tap(from.x, from.y) else stage.unpoint() }
    }
}
