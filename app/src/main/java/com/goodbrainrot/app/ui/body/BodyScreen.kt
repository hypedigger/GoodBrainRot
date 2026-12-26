package com.goodbrainrot.app.ui.body

import android.content.res.Configuration
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.BODY_SOUNDS_NEW
import com.goodbrainrot.app.audio.BodySfx
import com.goodbrainrot.app.audio.DrumKind
import com.goodbrainrot.app.audio.GameMusic
import com.goodbrainrot.app.audio.Instruments
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.ui.fx.Party
import com.goodbrainrot.app.ui.RunRewardParty
import com.goodbrainrot.app.ui.RewardParty
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.DarkEdges
import com.goodbrainrot.app.ui.RewardStrip
import com.goodbrainrot.app.ui.Routes
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.shopGoals
import com.goodbrainrot.app.ui.toy.ToyView
import com.goodbrainrot.app.ui.toy.TripBeads
import com.goodbrainrot.app.ui.toy.TripFurther
import com.goodbrainrot.app.ui.toy.TripName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/** Ce que le voyage garde, par enfant : les lieux visités, et la récompense déjà reçue. */
internal const val BODY_SEEN = "body_seen"; internal const val BODY_DONE = "body_done"
private val VEIL = listOf(Color(0xFFFF9DB0), Color(0xFFE8567A))

/**
 * « Le voyage dans le corps » : un petit sous-marin suit une bouchée de pomme, de la bouche jusqu'au cerveau. On conduit du
 * doigt, on touche : le lieu montre ce qu'il fait, les globules rient. Rien à réussir, rien à perdre.
 */
@Composable
fun BodyScreen(onOpen: (String) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current; val conf = LocalConfiguration.current
    val land = conf.orientation == Configuration.ORIENTATION_LANDSCAPE; val tablet = min(conf.screenWidthDp, conf.screenHeightDp) >= 600
    var kept by rememberSaveable { mutableIntStateOf(0) }
    val scene = remember { BodyScene().also { it.startAt(Place.entries[kept]) } }
    val view = remember(scene) { ToyView(context, scene) }
    var stop by remember { mutableStateOf(scene.stop) }; var going by remember { mutableStateOf<Place?>(null) }; var landed by remember { mutableIntStateOf(0) }
    var shown by remember { mutableStateOf(false) }; var flat by remember { mutableStateOf(false) }; var way by remember { mutableFloatStateOf(scene.s) }
    var seen by remember { mutableStateOf(ChildData.set(BODY_SEEN)) }; var told by remember { mutableStateOf(false) }
    var won by remember { mutableIntStateOf(0) }; var idle by remember { mutableFloatStateOf(0f) }
    scene.offY = if (land) 0.06f else 0.10f
    DarkEdges()

    LaunchedEffect(scene) {
        if (BODY_SOUNDS_NEW) Sfx.prefer(BodySfx.PREFIX) else Sfx.prefer("gz_chew", "bt_bubble")
        var last = withFrameNanos { it }; var beats = scene.beats; var chews = scene.chews; var second = -1f; var lubs = scene.lubs; var dubs = scene.dubs
        while (true) withFrameNanos { now ->
            val dt = (now - last) / 1e9f; idle += dt; last = now; flat = scene.failed; shown = flat || scene.frames > 3 && !scene.hidden
            if (!flat) { stop = scene.stop; going = scene.going; landed = scene.landed; way = scene.s }
            // le cœur s'entend quand on en approche : boum-boum
            val near = (1f - abs(way - BodyTrip.HEART_S) / 42f).coerceIn(0f, 1f)
            if (BODY_SOUNDS_NEW) {
                if (scene.lubs != lubs) { lubs = scene.lubs; if (shown && near > 0.02f) BodySfx.lub(near) }
                if (scene.dubs != dubs) { dubs = scene.dubs; if (shown && near > 0.02f) BodySfx.dub(near) }
                if (scene.chews != chews) { chews = scene.chews; BodySfx.bite(scene.mouthful); Haptics.tap(context) }
                BodySfx.breath.follow(if (shown && !flat) scene.air else 0f)
                return@withFrameNanos
            }
            if (scene.beats != beats) { beats = scene.beats; if (shown && near > 0.02f) { SoundEngine.playDrum(DrumKind.KICK); second = 0.24f } }
            if (second > 0f) { second -= dt; if (second <= 0f && near > 0.3f) SoundEngine.playDrum(DrumKind.TOM) }
            if (scene.chews != chews) { chews = scene.chews; Sfx.play(listOf("gz_chew", "gz_chew_2", "gz_chew_3", "gz_chew_4")[chews % 4], 1f, 0.9f); Haptics.tap(context) }
        }
    }
    if (!BODY_SOUNDS_NEW) LaunchedEffect(Unit) { withContext(Dispatchers.Default) { Instruments.xylophone.preload(context) } }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, view) {
        GameMusic.playRes(context, R.raw.gz_lofi)
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) { view.onPause(); GameMusic.pause(); BodySfx.hush() }; if (e == Lifecycle.Event.ON_RESUME) { view.onResume(); GameMusic.resume() } }
        owner.lifecycle.addObserver(obs); onDispose { owner.lifecycle.removeObserver(obs); view.onPause(); GameMusic.stop(); Tts.stop(); BodySfx.hush() }
    }

    fun travel(to: Place) {
        if (going != null || to == stop) return
        told = false; won = 0; idle = 0f; Tts.stop()
        if (flat) { stop = to; way = to.s; landed++; return }
        if (BODY_SOUNDS_NEW) BodySfx.leave() else { Sfx.play("bt_bubble", 0.8f, 0.7f); SoundEngine.playWhoosh() }; scene.go(to)
    }
    LaunchedEffect(landed, shown) {
        if (!shown) return@LaunchedEffect
        kept = stop.ordinal; idle = 0f; if (landed > 0) { if (BODY_SOUNDS_NEW) BodySfx.arrive() else SoundEngine.playChime() }; delay(350); Tts.speak(context.getString(stop.nameRes))
        val now = seen + stop.name; if (now.size > seen.size) { seen = now; ChildData.put(BODY_SEEN to now) }
        if (stop == Place.BRAIN && BodyTrip.complete(seen) && !ChildData.flag(BODY_DONE)) { delay(5000); ChildData.put(BODY_DONE to true); Settings.addCoins(Rewards.BODY_TRIP); won = Rewards.BODY_TRIP; Sfx.play("vv_success", 0.7f) }
    }
    // l'explication est lue une seule fois par étape, au premier toucher ; la réécouter : toucher le bandeau
    fun explain() { idle = 0f; told = true; Haptics.tap(context); Tts.speak(context.getString(stop.sayRes)) }
    fun touch() {
        if (!told) explain() else { idle = 0f; Haptics.tap(context) }; scene.act()
        if (BODY_SOUNDS_NEW) {
            // dents, cœur et poumons s'entendent avec leur mouvement (voir la boucle plus haut) ; sans la 3D, au toucher
            when (stop) { Place.THROAT -> BodySfx.swallow(); Place.STOMACH -> BodySfx.rumble(); Place.INTESTINE -> BodySfx.drops(); Place.BLOOD -> BodySfx.surge(); Place.BRAIN -> BodySfx.ideas(); Place.MOUTH -> if (flat) BodySfx.bite(2); Place.HEART -> if (flat) BodySfx.lub(1f); Place.LUNGS -> {} }
            return
        }
        SoundEngine.playTone(stop.note, 1100, 0.6f)
        when (stop) { Place.THROAT -> SoundEngine.playSweep(300.0, 620.0, 500, 0.35f); Place.LUNGS -> SoundEngine.playSweep(180.0, 420.0, 1400, 0.25f); Place.BRAIN, Place.INTESTINE -> SoundEngine.playMagic(); Place.STOMACH -> Sfx.play("bt_bubble", 0.9f, 0.55f); else -> {} }
    }
    fun laugh(k: Int) { idle = 0f; scene.poke(k); Haptics.tap(context); if (BODY_SOUNDS_NEW) { BodySfx.cell(); return }; Sfx.play("bt_bubble", 0.7f, 1.3f + (k % 5) * 0.12f); Instruments.xylophone.play(523.25 * Math.pow(2.0, SCALE[k % SCALE.size] / 12.0), 0.8f) }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.bleed().fillMaxSize().background(Brush.verticalGradient(VEIL)))
        BoxWithConstraints(Modifier.bleed().fillMaxSize()) {
            val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
            if (!flat) AndroidView(factory = { view.also { it.onResume() } }, modifier = Modifier.fillMaxSize())
            else Canvas(Modifier.fillMaxSize()) { organ(stop, center - Offset(0f, h * 0.04f), min(w, h) * 0.27f, 1f) }
            Box(Modifier.fillMaxSize().pointerInput(scene) {
                awaitEachGesture {
                    val d = awaitFirstDown(); var far = 0f; scene.held = true; idle = 0f; var p = d.position
                    while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == d.id } ?: break; if (!c.pressed) break
                        val m = c.positionChange(); far += hypot(m.x, m.y); p = c.position; if (far > viewConfiguration.touchSlop) scene.drag(m.x / min(w, h), m.y / min(w, h)); c.consume() }
                    scene.held = false
                    if (far <= viewConfiguration.touchSlop) {
                        var best = -1; var gap = 14.dp.toPx()
                        if (!flat) for (k in 0 until scene.marks.size / 3) { val r = scene.marks[k * 3 + 2] * w; if (r < 9.dp.toPx()) continue; val q = hypot(p.x - scene.marks[k * 3] * w, p.y - scene.marks[k * 3 + 1] * h) - r; if (q < gap) { gap = q; best = k } }
                        if (best >= 0) laugh(best) else if (scene.going != null) scene.hurry() else touch()
                    }
                }
            })
            // un cercle qui respire : « touche-moi »
            if (going == null && !told && shown && !flat) Canvas(Modifier.fillMaxSize()) { val t = idle; if (t < 2.5f) return@Canvas; val q = (t * 0.55f) % 1f
                drawCircle(Color.White.copy(alpha = 0.60f * (1f - q) * min(1f, t - 2.5f)), min(w, h) * (0.16f + 0.10f * q), Offset(scene.subject[0] * w, scene.subject[1] * h), style = Stroke(3.dp.toPx())) }
        }
        val veil by animateFloatAsState(if (shown) 0f else 1f, tween(500), label = "veil")
        if (veil > 0.01f) Box(Modifier.bleed().fillMaxSize().graphicsLayer { alpha = veil }.background(Brush.verticalGradient(VEIL)), contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.ic_body), null, Modifier.size(120.dp).graphicsLayer { translationX = sin(idle * 2.4f) * 16.dp.toPx(); translationY = sin(idle * 4.1f) * 7.dp.toPx(); rotationZ = 6f * sin(idle * 2.4f + 1f) })
        }

        BackButton(onBack = onBack)
        if (shown && going == null) Column(Modifier.align(if (land) Alignment.TopStart else Alignment.TopCenter).padding(start = 64.dp, end = 12.dp).heightIn(min = 56.dp).widthIn(max = if (land) (if (tablet) 380.dp else 250.dp) else if (tablet) 560.dp else 430.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            TripName(stringResource(stop.nameRes), if (told) stringResource(stop.sayRes) else null, tablet) { explain() }
        }
        // où suis-je ? le petit bonhomme, et un point qui descend
        if (shown) Plan(way, stop, going, idle, Modifier.align(Alignment.TopEnd).padding(top = if (land) 8.dp else if (tablet) 96.dp else 104.dp, end = 12.dp).size(if (tablet) 104.dp else 66.dp, if (tablet) 190.dp else 120.dp))

        if (shown) {
            val next = stop.next; val big = if (tablet) 88.dp else if (land) 64.dp else 74.dp
            val label = stringResource(if (going != null) R.string.space_faster else if (next == Place.MOUTH) R.string.body_again else R.string.space_next); val beads = stringResource(R.string.activity_body) + " : " + stringResource((going ?: stop).nameRes)
            val further = @Composable { TripFurther(label, going != null, big, idle, { if (going != null) scene.hurry() else travel(next) }) { c, r -> drawCircle(Color(0xFFFFF1EA), r * 1.22f, c); organ(next, c, r * 0.88f, 1f) } }
            val necklace = @Composable { m: Modifier -> TripBeads(Place.entries.size, (going ?: stop).ordinal, beads, m, { travel(Place.entries[it]) }) { i, c, r, over -> val p = Place.entries[i]; val known = p.name in seen || over
                drawCircle(Color(if (known) 0xFFFFF1EA else 0xFF6B3550), r * 1.12f, c); organ(p, c, r * 0.80f, if (known) 1f else 0.45f) } }
            if (won > 0) Box(Modifier.align(Alignment.BottomCenter).padding(12.dp).widthIn(max = 460.dp), contentAlignment = Alignment.Center) {
                val party = remember(won) { RewardParty(won, Settings.coins.intValue.let { now -> Rewards.justWithinReach(shopGoals(), now - won, now) }, emptyList(), Party.BIG) }
                RunRewardParty(party, 300L)
                RewardStrip(party, modifier = Modifier.fillMaxWidth(), onGoal = { onOpen(it.route) }, onAlbum = { onOpen(Routes.ALBUM) })
                LaunchedEffect(party.done) { if (party.done) { delay(6000); won = 0 } }
            } else if (land) Row(Modifier.align(Alignment.BottomCenter).padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                necklace(Modifier.weight(1f, fill = false).widthIn(max = if (tablet) 760.dp else 520.dp).fillMaxWidth().height(if (tablet) 72.dp else 54.dp)); further()
            } else Column(Modifier.align(Alignment.BottomCenter).padding(10.dp).widthIn(max = 700.dp).fillMaxWidth(), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                further(); necklace(Modifier.fillMaxWidth().height(if (tablet) 84.dp else 60.dp))
            }
        }
    }
}
private val SCALE = intArrayOf(0, 2, 4, 7, 9, 12, 14, 16)

/** Le chemin sur le petit bonhomme : distance parcourue, x, y (en largeurs de la carte). */
private val ROUTE = floatArrayOf(0f, 0.50f, 0.37f, 14f, 0.50f, 0.46f, 48f, 0.52f, 0.80f, 60f, 0.60f, 0.92f, 80f, 0.52f, 1.02f, 90f, 0.38f, 1.10f, 100f, 0.60f, 1.14f, 112f, 0.40f, 1.20f, 124f, 0.50f, 1.20f, 140f, 0.47f, 0.98f, 178f, 0.56f, 0.76f, 204f, 0.52f, 0.72f, 226f, 0.36f, 0.76f, 248f, 0.48f, 0.66f, 268f, 0.50f, 0.30f, 276f, 0.50f, 0.17f, 300f, 0.50f, 0.17f)

/** Le petit plan : un enfant de papier découpé, ses organes, et l'endroit où navigue le sous-marin. */
@Composable
private fun Plan(way: Float, stop: Place, going: Place?, idle: Float, modifier: Modifier) = Canvas(modifier.menuGlass(16.dp).padding(5.dp)) {
    val u = min(size.width, size.height / 1.86f); val o = Offset((size.width - u) / 2, (size.height - u * 1.86f) / 2); fun at(x: Float, y: Float) = o + Offset(x * u, y * u)
    val skin = Color(0xFFFFD9B8); val edge = Color(0xFFE9A77F)
    fun limb(x0: Float, y0: Float, x1: Float, y1: Float, w: Float) { drawLine(edge, at(x0, y0), at(x1, y1), (w + 0.045f) * u, StrokeCap.Round); drawLine(skin, at(x0, y0), at(x1, y1), w * u, StrokeCap.Round) }
    limb(0.30f, 0.64f, 0.10f, 1.04f, 0.13f); limb(0.70f, 0.64f, 0.90f, 1.04f, 0.13f); limb(0.40f, 1.22f, 0.37f, 1.70f, 0.17f); limb(0.60f, 1.22f, 0.63f, 1.70f, 0.17f)
    val r = CornerRadius(0.2f * u); drawRoundRect(edge, at(0.2275f, 0.5175f), Size(0.545f * u, 0.845f * u), r); drawRoundRect(skin, at(0.25f, 0.54f), Size(0.50f * u, 0.80f * u), r)
    drawCircle(edge, 0.2825f * u, at(0.5f, 0.27f)); drawCircle(skin, 0.26f * u, at(0.5f, 0.27f))
    drawArc(Color(0xFF7A3B34), 20f, 140f, false, at(0.43f, 0.29f), Size(0.14f * u, 0.12f * u), style = Stroke(0.03f * u, cap = StrokeCap.Round))
    val here = going ?: stop; val k = 1f + 0.16f * sin(idle * 5f).coerceAtLeast(0f)
    drawLine(Color(0xFFFF8FA3), at(0.5f, 0.44f), at(0.53f, 0.84f), 0.05f * u, StrokeCap.Round)
    for ((p, x, y, s) in listOf(Spot(Place.BRAIN, 0.50f, 0.15f, 0.125f), Spot(Place.LUNGS, 0.47f, 0.74f, 0.155f), Spot(Place.INTESTINE, 0.50f, 1.15f, 0.135f), Spot(Place.STOMACH, 0.60f, 0.95f, 0.10f), Spot(Place.HEART, 0.57f, 0.76f, 0.085f))) organ(p, at(x, y), s * u * (if (p == here) k else 1f), 1f)
    var i = 0; while (i < ROUTE.size - 6 && ROUTE[i + 3] < way) i += 3; val t = ((way - ROUTE[i]) / (ROUTE[i + 3] - ROUTE[i])).coerceIn(0f, 1f)
    val d = at(ROUTE[i + 1] + (ROUTE[i + 4] - ROUTE[i + 1]) * t, ROUTE[i + 2] + (ROUTE[i + 5] - ROUTE[i + 2]) * t)
    drawCircle(Color(0x663F9BEF), (0.10f + 0.03f * sin(idle * 5f)) * u, d); drawCircle(Color.White, 0.068f * u, d); drawCircle(Color(0xFF2F86E0), 0.046f * u, d)
}
private data class Spot(val p: Place, val x: Float, val y: Float, val s: Float)

/** Un organe dessiné en petit : simple, rond, reconnaissable. */
private fun DrawScope.organ(p: Place, c: Offset, r: Float, a: Float) {
    fun at(x: Float, y: Float) = c + Offset(x * r, y * r)
    fun path(vararg v: Float): Path = Path().apply { moveTo(at(v[0], v[1]).x, at(v[0], v[1]).y); var i = 2; while (i < v.size) { val q = at(v[i], v[i + 1]); val s = at(v[i + 2], v[i + 3]); val e = at(v[i + 4], v[i + 5]); cubicTo(q.x, q.y, s.x, s.y, e.x, e.y); i += 6 } }
    fun line(col: Color, w: Float, pth: Path) = drawPath(pth, col, alpha = a, style = Stroke(w * r, cap = StrokeCap.Round, join = StrokeJoin.Round))
    fun blob(light: Color, dark: Color, pth: Path) = drawPath(pth, Brush.radialGradient(listOf(light, dark), at(-0.3f, -0.4f), r * 1.6f), alpha = a)
    when (p) {
        Place.MOUTH -> { val lips = path(-1f, -0.15f, -0.6f, -0.75f, 0.6f, -0.75f, 1f, -0.15f, 0.7f, 0.95f, -0.7f, 0.95f, -1f, -0.15f); drawPath(lips, Color(0xFF9C1F3C), alpha = a); clipPath(lips) { drawRoundRect(Color.White, at(-0.8f, -0.8f), Size(1.6f * r, 0.72f * r), CornerRadius(0.2f * r), alpha = a); drawOval(Color(0xFFFF7F92), at(-0.55f, 0.25f), Size(1.1f * r, 0.8f * r), alpha = a) }; line(Color(0xFFF0506E), 0.17f, lips) }
        Place.THROAT -> { line(Color(0xFFE8567A), 0.72f, path(-0.1f, -0.9f, 0.25f, -0.3f, -0.3f, 0.3f, 0.1f, 0.9f)); line(Color(0xFFFFA9B8), 0.40f, path(-0.1f, -0.9f, 0.25f, -0.3f, -0.3f, 0.3f, 0.1f, 0.9f)); drawCircle(Color(0xFFE8322C), 0.24f * r, at(-0.02f, 0.02f), alpha = a) }
        Place.STOMACH -> { val s = path(-0.25f, -1f, -0.2f, -0.6f, -0.1f, -0.55f, 0.1f, -0.65f, 0.75f, -0.95f, 1.1f, -0.2f, 0.75f, 0.35f, 0.4f, 0.95f, -0.4f, 1.0f, -0.95f, 0.6f, -0.95f, 0.35f, -0.8f, 0.2f, -0.6f, 0.25f, -0.2f, 0.35f, -0.35f, -0.4f, -0.6f, -0.95f, -0.45f, -1.05f, -0.35f, -1.05f, -0.25f, -1f); blob(Color(0xFFFFB07A), Color(0xFFE8652E), s) }
        Place.INTESTINE -> { val s = path(-0.8f, -0.75f, 0.2f, -0.95f, 0.9f, -0.85f, 0.8f, -0.45f, 0.7f, -0.1f, -0.7f, -0.45f, -0.8f, -0.05f, -0.85f, 0.3f, 0.7f, -0.05f, 0.8f, 0.35f, 0.8f, 0.8f, -0.4f, 0.4f, -0.6f, 0.85f); line(Color(0xFFD9487E), 0.46f, s); line(Color(0xFFFF9DC0), 0.26f, s) }
        Place.BLOOD -> { drawCircle(Brush.radialGradient(listOf(Color(0xFFFF6A62), Color(0xFFD3152B)), at(-0.3f, -0.4f), r * 1.6f), r * 0.98f, c, alpha = a); drawCircle(Color(0x33700010), r * 0.62f, c, alpha = a); for (s in intArrayOf(-1, 1)) { drawCircle(Color.White, 0.25f * r, at(0.28f * s, -0.14f), alpha = a); drawCircle(Color(0xFF1C1420), 0.13f * r, at(0.25f * s, -0.12f), alpha = a) }; drawArc(Color(0xFF6A0D1C), 15f, 150f, true, at(-0.24f, 0.08f), Size(0.48f * r, 0.42f * r), alpha = a) }
        Place.HEART -> { val s = path(0f, 0.95f, -0.5f, 0.6f, -1.05f, 0.15f, -1f, -0.35f, -0.95f, -0.9f, -0.2f, -1.0f, 0f, -0.42f, 0.2f, -1.0f, 0.95f, -0.9f, 1f, -0.35f, 1.05f, 0.15f, 0.5f, 0.6f, 0f, 0.95f); blob(Color(0xFFFF6B7E), Color(0xFFD3153A), s); drawOval(Color(0x99FFFFFF), at(-0.72f, -0.62f), Size(0.42f * r, 0.26f * r), alpha = a) }
        Place.LUNGS -> { for (s in intArrayOf(-1, 1)) { val f = s.toFloat(); blob(Color(0xFFBFC4FF), Color(0xFF7A78E8), path(0.16f * f, -0.35f, 0.35f * f, -0.95f, 0.75f * f, -0.8f, 0.95f * f, 0.2f, 1.1f * f, 0.95f, 0.7f * f, 1.0f, 0.3f * f, 0.65f, 0.1f * f, 0.45f, 0.18f * f, 0f, 0.16f * f, -0.35f)) }; line(Color(0xFFF08CA8), 0.16f, path(0f, -1f, 0f, -0.7f, 0f, -0.5f, 0f, -0.3f)); line(Color(0xFFF08CA8), 0.13f, path(-0.42f, 0.1f, -0.3f, -0.15f, -0.1f, -0.2f, 0f, -0.3f, 0.1f, -0.2f, 0.3f, -0.15f, 0.42f, 0.1f)) }
        Place.BRAIN -> { val s = path(-0.95f, 0.1f, -1.05f, -0.5f, -0.5f, -0.95f, 0f, -0.85f, 0.5f, -0.98f, 1.08f, -0.5f, 0.98f, 0.1f, 0.95f, 0.55f, 0.55f, 0.75f, 0.2f, 0.65f, 0f, 0.85f, -0.95f, 0.8f, -0.95f, 0.1f); blob(Color(0xFFFFC4DA), Color(0xFFF07FB0), s); val g = Color(0xFFD9538E); line(g, 0.10f, path(0f, -0.8f, 0.1f, -0.4f, -0.12f, 0f, 0.02f, 0.45f)); line(g, 0.10f, path(-0.7f, -0.25f, -0.5f, -0.45f, -0.35f, -0.1f, -0.2f, -0.35f)); line(g, 0.10f, path(-0.65f, 0.3f, -0.45f, 0.05f, -0.3f, 0.45f, -0.15f, 0.2f)); line(g, 0.10f, path(0.7f, -0.25f, 0.5f, -0.45f, 0.35f, -0.1f, 0.2f, -0.35f)); line(g, 0.10f, path(0.65f, 0.3f, 0.45f, 0.05f, 0.3f, 0.45f, 0.15f, 0.2f)) }
    }
}
