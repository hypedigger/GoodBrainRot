package com.goodbrainrot.app.ui.space

import android.content.res.Configuration
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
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
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.RewardStrip
import com.goodbrainrot.app.ui.Routes
import com.goodbrainrot.app.ui.bleed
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
import kotlin.math.pow
import kotlin.math.sin

/** Ce que le voyage garde, par enfant : les astres rencontrés, et la récompense déjà reçue. */
internal const val SPACE_SEEN = "space_seen"; internal const val SPACE_DONE = "space_done"

/** Le collier d'astres : dans l'ordre depuis le Soleil ; le jardin d'abord, toute la famille à la fin. */
private val BEADS = listOf(Stop.GARDEN, Stop.SUN, Stop.MERCURY, Stop.VENUS, Stop.EARTH, Stop.MOON, Stop.MARS, Stop.JUPITER, Stop.SATURN, Stop.URANUS, Stop.NEPTUNE, Stop.FAMILY)
private fun nameOf(s: Stop) = when (s) { Stop.GARDEN -> R.string.space_garden; Stop.FAMILY -> R.string.space_family; else -> s.orb!!.nameRes }

/**
 * « Le voyage dans l'espace » : la fusée décolle du jardin et recule jusqu'aux planètes, sans une seule coupure. Une étape,
 * une idée ; on touche un astre pour entendre son nom, sa note et voir ce qu'il a de spécial. Rien à réussir, rien à perdre.
 */
@Composable
fun SpaceScreen(onOpen: (String) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val land = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val tablet = min(LocalConfiguration.current.screenWidthDp, LocalConfiguration.current.screenHeightDp) >= 600
    var kept by rememberSaveable { mutableIntStateOf(0) }                       // on reprend là où l'on était
    val scene = remember { SpaceScene().also { it.startAt(Stop.entries[kept]) } }
    val view = remember(scene) { ToyView(context, scene) }
    var stop by remember { mutableStateOf(scene.stop) }; var going by remember { mutableStateOf<Stop?>(null) }
    var landed by remember { mutableIntStateOf(0) }
    var shown by remember { mutableStateOf(false) }; var flat by remember { mutableStateOf(false) }
    var seen by remember { mutableStateOf(ChildData.set(SPACE_SEEN)) }
    var said by remember { mutableStateOf<Orb?>(null) }                          // l'astre dont on raconte le secret
    var count by remember { mutableIntStateOf(0) }; var starting by remember { mutableStateOf(false) }
    var won by remember { mutableIntStateOf(0) }; var idle by remember { mutableFloatStateOf(0f) }
    scene.offY = if (!land) 0.14f else if ((going ?: stop) == Stop.FAMILY) 0.34f else 0.12f
    scene.offX = if (land && !tablet && stop != Stop.GARDEN && (going ?: stop) != Stop.FAMILY) 0.10f else 0f
    DarkEdges(stop != Stop.GARDEN)

    LaunchedEffect(scene) {
        var last = withFrameNanos { it }; var lined = 0
        while (true) withFrameNanos { now ->
            idle += (now - last) / 1e9f; last = now; flat = scene.failed; shown = flat || scene.frames > 3 && !scene.hidden
            if (!flat) { stop = scene.stop; going = scene.going; landed = scene.landed } else going = null
            val l = scene.lined; if (l > lined) { val f = 261.63 * 2.0.pow(SCALE[(l - 1) % SCALE.size] / 12.0); if (!Instruments.xylophone.play(f, 0.7f)) SoundEngine.playXylo(f, 400, 0.7f) }; lined = l
        }
    }
    LaunchedEffect(Unit) { withContext(Dispatchers.Default) { Instruments.xylophone.preload(context) } }
    val owner = LocalLifecycleOwner.current
    val boosters = remember { IntArray(1) }                 // le vrai décollage : il se tait si l'on quitte en route
    DisposableEffect(owner, view) {
        Sfx.prefer("sp_")
        GameMusic.playRes(context, R.raw.gz_lofi)
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) view.onPause(); if (e == Lifecycle.Event.ON_RESUME) view.onResume() }   // (la musique : AudioGuard ; la couper ici, où l'on passe aussi en quittant l'écran, rendait muets les jeux suivants)
        owner.lifecycle.addObserver(obs); onDispose { owner.lifecycle.removeObserver(obs); view.onPause(); GameMusic.stop(); Tts.stop(); Sfx.stopStream(boosters[0]) }
    }

    fun travel(to: Stop) {
        if (!shown || going != null || to == stop || starting) return              // (sous le voile, la scène n'a pas encore de caméra)
        said = null; won = 0; idle = 0f
        if (flat) { stop = to; landed++; return }
        if (stop == Stop.GARDEN) { starting = true; kept = to.ordinal; return }   // d'abord le décompte
        Sfx.play("gz_launch", 0.55f, 0.9f); SoundEngine.playWhoosh(); scene.go(to)
    }
    LaunchedEffect(starting) {
        if (!starting) return@LaunchedEffect
        val to = Stop.entries[kept]; scene.board()
        for (n in 3 downTo 1) { count = n; Tts.speak(n.toString()); Haptics.tap(context); delay(1000) }
        count = 0; boosters[0] = Sfx.playEx("sp_liftoff", 1f, priority = 9); scene.go(to); delay(300); starting = false
    }
    // arrivé : le nom de l'astre, tout haut
    LaunchedEffect(landed, shown) {
        if (landed == 0 || !shown) return@LaunchedEffect
        kept = stop.ordinal; idle = 0f; SoundEngine.playChime(); delay(350)
        if (stop == Stop.FAMILY) { Tts.speak(context.getString(R.string.space_say_family)) } else stop.orb?.let { Tts.speak(context.getString(it.nameRes)) }
        val now = seen + listOfNotNull(stop.orb?.name); if (now.size > seen.size) { seen = now; ChildData.put(SPACE_SEEN to now) }
        if (stop == Stop.FAMILY && SpaceTrip.complete(seen) && !ChildData.flag(SPACE_DONE)) { ChildData.put(SPACE_DONE to true); Settings.addCoins(Rewards.SPACE_TRIP); delay(8500); won = Rewards.SPACE_TRIP; Sfx.play("vv_success", 0.7f) }
    }
    // le secret d'un astre est lu une seule fois par arrêt, au premier toucher ; le réécouter : toucher le bandeau
    fun tell(o: Orb) { idle = 0f; said = o; Haptics.tap(context); scene.show(o); Tts.speak(context.getString(if (stop.orb == o) o.sayRes else o.nameRes)) }
    fun touch(o: Orb) {
        if (said == o && stop.orb == o) { idle = 0f; Haptics.tap(context); scene.show(o) } else tell(o)
        SoundEngine.playTone(o.note, 1600, 0.9f); Instruments.xylophone.play(o.note * 2, 0.4f)
    }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.bleed().fillMaxSize().background(Brush.verticalGradient(if (stop == Stop.GARDEN) listOf(Color(0xFF6FA8D0), Color(0xFFC9E2E4), Color(0xFF9DBB5A)) else listOf(Color(0xFF0B0B1E), Color(0xFF17153A)))))
        BoxWithConstraints(Modifier.bleed().fillMaxSize()) {
            val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat(); val finger = 38.dp
            if (!flat) AndroidView(factory = { view.also { it.onResume() } }, modifier = Modifier.fillMaxSize())
            else FlatSky(stop, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().pointerInput(scene, w, h) {
                awaitEachGesture {
                    val d = awaitFirstDown(); var far = 0f; scene.held = true; idle = 0f; var p = d.position
                    while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == d.id } ?: break; if (!c.pressed) break
                        val m = c.positionChange(); far += hypot(m.x, m.y); p = c.position; if (far > viewConfiguration.touchSlop && scene.going == null) scene.drag(m.x / min(w, h), m.y / min(w, h)); c.consume() }
                    scene.held = false
                    if (far <= viewConfiguration.touchSlop) when {
                        scene.going != null -> scene.hurry()
                        flat -> stop.orb?.let { touch(it) }
                        scene.stop == Stop.GARDEN -> travel(Stop.EARTH)
                        else -> { var best: Orb? = null; var gap = finger.toPx()
                            for (o in Orb.entries) { val i = o.ordinal * 3; val r = scene.marks[i + 2] * w; if (r <= 0f) continue; val q = hypot(p.x - scene.marks[i] * w, p.y - scene.marks[i + 1] * h) - r.coerceAtMost(w); val g = if (q < 0) q / 1000f else q; if (g < gap && (o != Orb.SUN || q < 0 || stop == Stop.SUN)) { gap = g; best = o } }
                            best?.let { touch(it) } }
                    }
                }
            })
            // un cercle qui respire autour de l'astre : « touche-moi »
            val o = stop.orb
            if (o != null && going == null && said == null && shown && !flat) Canvas(Modifier.fillMaxSize()) { val t = idle; if (t < 2.5f) return@Canvas; val i = o.ordinal * 3; val s = (t * 0.55f) % 1f; val r = (scene.marks[i + 2] * w).coerceAtMost(min(w, h) * 0.48f)
                drawCircle(Color.White.copy(alpha = 0.55f * (1f - s) * min(1f, (t - 2.5f))), r * (1f + 0.16f * s), Offset(scene.marks[i] * w, scene.marks[i + 1] * h), style = Stroke(3.dp.toPx())) }
        }
        // le voile du chargement : la fusée qui trépigne
        val veil by animateFloatAsState(if (shown) 0f else 1f, tween(500), label = "veil")
        if (veil > 0.01f) Box(Modifier.bleed().fillMaxSize().graphicsLayer { alpha = veil }.background(Brush.verticalGradient(if (kept == 0) listOf(Color(0xFF6FA8D0), Color(0xFFC9E2E4), Color(0xFF9DBB5A)) else listOf(Color(0xFF0B0B1E), Color(0xFF17153A)))), contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.ic_space), null, Modifier.size(120.dp).graphicsLayer { translationY = -abs(sin(idle * 4f)) * 18.dp.toPx(); rotationZ = 4f * sin(idle * 9f) })
        }

        BackButton(onBack = onBack)
        // ---- en haut : le nom de l'astre, et son secret quand on l'a touché
        if (shown && going == null && !starting && stop != Stop.GARDEN) {
            val text = said?.let { stringResource(if (stop.orb == it) it.sayRes else it.nameRes) }; val title = stringResource(nameOf(stop)); val who = said ?: stop.orb
            Column(Modifier.align(if (land) Alignment.TopStart else Alignment.TopCenter).padding(start = 64.dp, end = 12.dp).heightIn(min = 56.dp).widthIn(max = if (land) (if (tablet) 350.dp else 232.dp) else if (tablet) 560.dp else 430.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                TripName(if (said != null && text != null) text else title, if (said != null && said == stop.orb) text else null, tablet) { if (who != null) tell(who) else Tts.speak(context.getString(R.string.space_say_family)) }
            }
        }
        if (count > 0) Count(count)

        // ---- en bas : le collier d'astres et la fusée
        if (shown && !starting) {
            val next = stop.next
            if (won > 0) Box(Modifier.align(Alignment.BottomCenter).padding(12.dp).widthIn(max = 460.dp), contentAlignment = Alignment.Center) {
                val party = remember(won) { RewardParty(won, Settings.coins.intValue.let { now -> Rewards.justWithinReach(shopGoals(), now - won, now) }, emptyList(), Party.BIG) }
                RunRewardParty(party, 300L)
                RewardStrip(party, modifier = Modifier.fillMaxWidth(), onGoal = { onOpen(it.route) }, onAlbum = { onOpen(Routes.ALBUM) })
                LaunchedEffect(party.done) { if (party.done) { delay(6000); won = 0 } }
            }
            else if (stop == Stop.GARDEN && going == null) Launch(Modifier.align(Alignment.BottomCenter).padding(16.dp), if (tablet) 1.3f else 1f, idle) { travel(Stop.EARTH) }
            else {
                val big = if (tablet) 88.dp else if (land) 64.dp else 74.dp
                val label = stringResource(if (going != null) R.string.space_faster else if (next == Stop.GARDEN) R.string.space_home else R.string.space_next); val beads = stringResource(R.string.activity_space) + " : " + stringResource(nameOf(going ?: stop))
                val further = @Composable { TripFurther(label, going != null, big, idle, { if (going != null) scene.hurry() else travel(next) }) { c, r -> bead(next, c, r, 1f) } }
                val necklace = @Composable { m: Modifier -> TripBeads(BEADS.size, BEADS.indexOf(going ?: stop), beads, m, { travel(BEADS[it]) }) { i, c, r, over -> val s = BEADS[i]; val known = over || s.orb == null || s.orb.name in seen
                    if (!known) drawCircle(Color(0xFF23213F), r * SHOWN[s.ordinal], c)
                    bead(s, c, r * SHOWN[s.ordinal], if (known) 1f else 0.5f) } }
                if (land) Row(Modifier.align(Alignment.BottomCenter).padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    necklace(Modifier.weight(1f, fill = false).widthIn(max = if (tablet) 860.dp else 620.dp).fillMaxWidth().height(if (tablet) 72.dp else 54.dp)); further()
                } else Column(Modifier.align(Alignment.BottomCenter).padding(10.dp).widthIn(max = 760.dp).fillMaxWidth(), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    further(); necklace(Modifier.fillMaxWidth().height(if (tablet) 84.dp else 58.dp))
                }
            }
        }
    }
}
private val SCALE = intArrayOf(0, 2, 4, 5, 7, 9, 11, 12, 14, 16, 17)

@Composable
private fun BoxScope.Count(n: Int) {
    val pop = remember(n) { Animatable(0.3f) }
    LaunchedEffect(n) { pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 380f)) }
    Box(Modifier.align(Alignment.Center).size(170.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value; translationY = -60.dp.toPx() }.shadow(10.dp, CircleShape).background(Color(0xFFFFFCF3), CircleShape), contentAlignment = Alignment.Center) {
        QuizText("$n", maxSp = 104f, color = Color(0xFFF0503C)) }
}

/** « Décoller ! » : le grand bouton du jardin. */
@Composable
private fun Launch(modifier: Modifier, big: Float, idle: Float, onClick: () -> Unit) {
    Row(modifier.graphicsLayer { val k = 1f + 0.035f * sin(idle * 3.4f); scaleX = k; scaleY = k }.shadow(8.dp, RoundedCornerShape(50)).clip(RoundedCornerShape(50)).background(Brush.verticalGradient(listOf(Color(0xFFFF9A4D), Color(0xFFF0603A)))).clickable(role = Role.Button, onClick = onClick).height(72.dp * big).padding(start = 18.dp, end = 28.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Image(painterResource(R.drawable.ic_space), null, Modifier.size(54.dp * big)); QuizText(stringResource(R.string.space_launch), maxSp = 26f * big, color = Color.White, modifier = Modifier.widthIn(max = 230.dp * big))
    }
}

/** Tailles au collier : l'ordre des grandeurs est juste, pas les proportions (Mercure ne se verrait plus). */
private val SHOWN = floatArrayOf(1f, 0.86f, 0.58f, 1.16f, 0.62f, 0.84f, 0.72f, 1.08f, 0.74f, 0.90f, 0.90f, 0.86f)

/** Un astre dessiné en petit. */
private fun DrawScope.bead(s: Stop, c: Offset, r: Float, a: Float) {
    fun ball(light: Color, dark: Color, k: Float = 1f, at: Offset = c) = drawCircle(Brush.radialGradient(listOf(light, dark), at + Offset(-r * 0.35f * k, -r * 0.4f * k), r * 1.7f * k), r * k, at, alpha = a)
    fun inside(k: Float = 1f, block: DrawScope.() -> Unit) = clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, r * k)) }) { block() }
    when (s) {
        Stop.GARDEN -> { val roof = Path().apply { moveTo(c.x - r, c.y - r * 0.05f); lineTo(c.x, c.y - r * 0.95f); lineTo(c.x + r, c.y - r * 0.05f); close() }
            drawRoundRect(Color(0xFFFFE9C4), c + Offset(-r * 0.72f, -r * 0.1f), Size(r * 1.44f, r * 0.98f), androidx.compose.ui.geometry.CornerRadius(r * 0.1f), alpha = a); drawPath(roof, Color(0xFFE4573D), alpha = a); drawRoundRect(Color(0xFF3F8FA8), c + Offset(-r * 0.2f, r * 0.26f), Size(r * 0.4f, r * 0.62f), androidx.compose.ui.geometry.CornerRadius(r * 0.18f), alpha = a) }
        Stop.SUN -> { for (k in 0 until 8) rotate(k * 45f, c) { drawLine(Color(0xFFFFB62E), c + Offset(r * 1.12f, 0f), c + Offset(r * 1.36f, 0f), r * 0.2f, StrokeCap.Round, alpha = a) }; ball(Color(0xFFFFE680), Color(0xFFFF9A1F)) }
        Stop.MERCURY -> ball(Color(0xFFD8C3AE), Color(0xFF7D6554)); Stop.VENUS -> ball(Color(0xFFFFE7A8), Color(0xFFD08A34))
        Stop.EARTH -> { ball(Color(0xFF5FB8F2), Color(0xFF1C4FA8)); inside { drawOval(Color(0xFF63B84E), c + Offset(-r * 0.75f, -r * 0.7f), Size(r * 0.9f, r * 0.75f), alpha = a); drawOval(Color(0xFF63B84E), c + Offset(-r * 0.1f, 0f), Size(r * 0.75f, r * 0.8f), alpha = a) } }
        Stop.MOON -> { ball(Color(0xFFF4F2EC), Color(0xFF9B9A9C)); drawCircle(Color(0x33404050), r * 0.26f, c + Offset(-r * 0.25f, -r * 0.2f), alpha = a); drawCircle(Color(0x33404050), r * 0.18f, c + Offset(r * 0.35f, r * 0.3f), alpha = a) }
        Stop.MARS -> { ball(Color(0xFFF59A5E), Color(0xFFAF3F1C)); inside { drawOval(Color(0xE6FFFFFF), c + Offset(-r * 0.4f, -r * 1.1f), Size(r * 0.8f, r * 0.35f), alpha = a) } }
        Stop.JUPITER -> { ball(Color(0xFFFBE5C2), Color(0xFFC08A58)); inside { for (k in 0..2) drawRect(Color(0xB3B0622F), c + Offset(-r, r * (-0.55f + 0.45f * k)), Size(r * 2, r * 0.17f), alpha = a); drawOval(Color(0xFFD5482A), c + Offset(r * 0.15f, r * 0.42f), Size(r * 0.5f, r * 0.3f), alpha = a) } }
        Stop.SATURN -> rotate(-20f, c) { val w = Size(r * 3.0f, r * 0.95f); val o = c - Offset(w.width / 2, w.height / 2); val st = Stroke(r * 0.26f); drawArc(Color(0xFFD9B98A), 180f, 180f, false, o, w, alpha = a, style = st); ball(Color(0xFFFFE9B0), Color(0xFFC9934E), 0.82f); drawArc(Color(0xFFEFD9B0), 0f, 180f, false, o, w, alpha = a, style = st) }
        Stop.URANUS -> { ball(Color(0xFFC6F3F2), Color(0xFF4FA9B8)); rotate(8f, c) { drawOval(Color(0xB3E8FBFF), c - Offset(r * 0.26f, r * 1.35f), Size(r * 0.52f, r * 2.7f), alpha = a, style = Stroke(r * 0.09f)) } }
        Stop.NEPTUNE -> { ball(Color(0xFF6FA6FF), Color(0xFF1E3FB0)); inside { drawOval(Color(0xB3FFFFFF), c + Offset(-r * 0.5f, r * 0.1f), Size(r * 0.8f, r * 0.14f), alpha = a) } }
        Stop.FAMILY -> { val cs = listOf(Color(0xFFFFC23D), Color(0xFFE98A4A), Color(0xFF5FB8F2)); for (k in 0..2) drawCircle(lerp(cs[k], Color.White, 0.1f), r * (0.62f - 0.13f * k), c + Offset(r * (-0.62f + 0.74f * k), r * (0.18f - 0.22f * k)), alpha = a) }
    }
}

/** Si le téléphone refuse la 3D : le même voyage, en images dessinées. */
@Composable
private fun FlatSky(s: Stop, modifier: Modifier) = Canvas(modifier) {
    if (s != Stop.GARDEN) for (k in 0 until 90) drawCircle(Color.White.copy(alpha = 0.3f + 0.6f * ((k * 37 % 50) / 50f)), (1f + k % 3) * 0.8f.dp.toPx(), Offset((k * 0.618f % 1f) * size.width, (k * 0.414f % 1f) * size.height))
    bead(s, center - Offset(0f, size.height * 0.05f), min(size.width, size.height) * 0.27f, 1f)
}
