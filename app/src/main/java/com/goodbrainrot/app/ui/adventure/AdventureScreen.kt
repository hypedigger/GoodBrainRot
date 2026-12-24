package com.goodbrainrot.app.ui.adventure

import android.content.res.Configuration
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.QuizType
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.Instruments
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.ui.fx.Party
import com.goodbrainrot.app.ui.RunRewardParty
import com.goodbrainrot.app.ui.RewardParty
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.DrawingStore
import com.goodbrainrot.app.ui.LearnInstrument
import com.goodbrainrot.app.ui.QUIZ_PAGES
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.RewardStrip
import com.goodbrainrot.app.ui.Routes
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.learnSongs
import com.goodbrainrot.app.ui.little.LittleKind
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.shopGoals
import com.goodbrainrot.app.ui.toy.ToyView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** Nom et image d'une étape. */
private class Face(val titleRes: Int, val iconRes: Int)
private fun faceOf(s: Step): Face {
    if (s.type != null) {
        val d = QUIZ_PAGES.first { it.type == s.type }
        val icon = when (s.type) { QuizType.IMG_FLOWER -> R.drawable.ic_flower; QuizType.COUNT -> R.drawable.ic_abacus; QuizType.SHAPE -> R.drawable.ic_shape; QuizType.JOB -> R.drawable.ic_jobs; QuizType.FLAG -> R.drawable.ic_flags; else -> d.iconRes }
        return Face(d.titleRes, icon)
    }
    if (s.made == SCRIBBLES) return Face(R.string.activity_scribble, R.drawable.ic_scribble)
    if (s.made == DRAWINGS) return Face(R.string.activity_drawing, R.drawable.ic_hub_create)
    LittleKind.entries.firstOrNull { it.key == s.made }?.let { return Face(it.titleRes, when (it) { LittleKind.PAIRS -> R.drawable.ic_little_pairs; LittleKind.BASKETS -> R.drawable.ic_little_baskets; LittleKind.SIZES -> R.drawable.ic_little_sizes; LittleKind.PUZZLE -> R.drawable.ic_little_puzzle }) }
    val (i, id) = s.song!!.split(":"); val inst = LearnInstrument.entries.first { it.key == i }
    return Face(learnSongs(inst).first { it.id == id }.titleRes, inst.iconRes)
}
private fun worldName(w: World) = when (w) {
    World.MEADOW -> R.string.adventure_world_meadow; World.BEACH -> R.string.adventure_world_beach; World.FOREST -> R.string.adventure_world_forest
    World.VOLCANO -> R.string.adventure_world_volcano; World.CASTLE -> R.string.adventure_world_castle
}
private val INK = mapOf(World.MEADOW to Color(0xFF43A047), World.BEACH to Color(0xFFEE8A2B), World.FOREST to Color(0xFF2E8B63), World.VOLCANO to Color(0xFFE4572E), World.CASTLE to Color(0xFF6C6BE0))

/**
 * La carte de l'aventure : un chemin d'îles qui relie les activités de l'appli, dans un ordre fait pour l'âge de l'enfant.
 * Il commence là où l'enfant en est déjà ([AdventureLog]). Rien n'est perdu, rien ne presse, et tout reste ouvert ailleurs.
 */
@Composable
fun AdventureScreen(onOpen: (String) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    var journey by remember { mutableStateOf<Journey?>(null) }
    var visit by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    // au retour d'une activité, les progrès ont pu changer : on relit
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) visit++ }
        owner.lifecycle.addObserver(obs); onDispose { owner.lifecycle.removeObserver(obs) }
    }
    // (un dessin s'enregistre en tâche de fond : il peut arriver juste après le retour)
    val drawn = DrawingStore.version.intValue
    LaunchedEffect(visit, drawn) { journey = withContext(Dispatchers.Default) { AdventureLog.journey(context) } }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.bleed().fillMaxSize().background(Color(0xFF6CCFDC)))
        val j = journey
        if (j != null && j.spots.isNotEmpty()) Voyage(j, onOpen) { visit++ }
        BackButton(onBack = onBack)
    }
}

@Composable
private fun BoxScope.Voyage(j: Journey, onOpen: (String) -> Unit, refresh: () -> Unit) {
    val context = LocalContext.current
    val land = LocalConfiguration.current.let { it.orientation == Configuration.ORIENTATION_LANDSCAPE }
    val scene = remember(j.spots.size) {
        AdventureScene(j.spots).also { s ->
            s.gifts = j.gifts.fold(0) { a, w -> a or (1 shl w) }
            s.place(min(AdventureLog.seen() ?: j.here, j.here))
        }
    }
    val view = remember(scene) { ToyView(context, scene) }
    var tick by remember { mutableIntStateOf(0) }            // une image de plus : les pastilles suivent la 3D
    var time by remember { mutableFloatStateOf(0f) }
    var walking by remember { mutableStateOf(true) }
    var away by remember { mutableStateOf(false) }
    var flat by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }
    var won by remember { mutableIntStateOf(0) }             // pièces du cadeau qui vient de s'ouvrir
    var nudge by remember { mutableIntStateOf(-1) }

    LaunchedEffect(scene, j.here) { delay(450); scene.goal = j.here; AdventureLog.see(j.here) }
    LaunchedEffect(Unit) { withContext(Dispatchers.Default) { Instruments.xylophone.preload(context) } }
    LaunchedEffect(scene) {
        var planks = scene.planks; val t0 = withFrameNanos { it }
        while (true) withFrameNanos { now ->
            time = (now - t0) / 1e9f; tick++; flat = scene.failed; shown = flat || scene.frames > 3; walking = !flat && (scene.walking || scene.isle < j.here); away = abs(scene.away) > 0.75f
            // chaque planche posée sonne une lame du xylophone, de plus en plus haut
            val p = scene.planks; if (p != planks) { planks = p; val f = 261.63 * 2.0.pow(SCALE[(p - 1).mod(SCALE.size)] / 12.0); if (!Instruments.xylophone.play(f, 0.6f)) SoundEngine.playXylo(f, 350, 0.6f) }
        }
    }
    val big = (min(LocalConfiguration.current.screenWidthDp, LocalConfiguration.current.screenHeightDp) / 420f).coerceIn(1f, 1.5f)   // tablette : pastilles et carte plus grandes
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, view) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) view.onPause(); if (e == Lifecycle.Event.ON_RESUME) view.onResume() }
        owner.lifecycle.addObserver(obs); onDispose { owner.lifecycle.removeObserver(obs); view.onPause() }
    }

    fun gift(w: Int) {
        if (w in j.gifts || !j.crossed(w)) return
        won = AdventureLog.openGift(j.legs[w].world); scene.openGift(w); Sfx.play("vv_success", 0.7f); Haptics.tap(context)
    }
    fun touch(i: Int) {
        val s = j.spots[i]
        when {
            s.step < 0 -> if (j.crossed(s.leg) && s.leg !in j.gifts && won == 0) gift(s.leg) else nudge = i
            s.step == j.at && !scene.walking || j.done[s.step] -> onOpen(j.steps[s.step].route)
            else -> { nudge = i; scene.drag = 0f }           // plus loin : la pastille hoche la tête, et la carte revient à l'enfant
        }
    }

    // ---- la mer et les îles
    BoxWithConstraints(Modifier.bleed().fillMaxSize()) {
        val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
        val isle = if (w > h * 1.15f) w * 0.34f else h * 0.36f
        val pull = rememberDraggableState { d -> scene.drag += (if (w > h * 1.15f) -d else d) / isle }
        Box(Modifier.fillMaxSize().draggable(pull, if (w > h * 1.15f) Orientation.Horizontal else Orientation.Vertical, onDragStarted = { scene.held = true }, onDragStopped = { scene.held = false })) {
            if (!flat) key(view) { AndroidView(factory = { view.also { it.onResume() } }, modifier = Modifier.fillMaxSize()) }
            // la mer, le temps que la 3D se prépare
            val veil by androidx.compose.animation.core.animateFloatAsState(if (shown) 0f else 1f, androidx.compose.animation.core.tween(500), label = "veil")
            if (veil > 0f) Box(Modifier.fillMaxSize().graphicsLayer { alpha = veil }.background(Color(0xFF14A9D6)))
            for (i in j.spots.indices) key(i) { Medal(j, i, scene, { tick }, { time }, i == nudge, won > 0 && i == j.here, big, flat, w, h, onNudged = { nudge = -1 }) { touch(i) } }
        }
    }

    // ---- en haut : le monde où l'on est, une pastille par étape
    val here = j.spots[j.here]
    Row(Modifier.padding(start = 64.dp, end = 12.dp).height(56.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.heightIn(min = 40.dp).widthIn(max = 420.dp).menuGlass(14.dp).padding(horizontal = 14.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            QuizText(stringResource(worldName(here.world)), maxSp = 20f, modifier = Modifier.weight(1f, fill = false))
            val n = j.legs[here.leg].steps.size; val s0 = AdventurePath.startOf(j.legs, here.leg)
            Canvas(Modifier.size((16 * (n + 1)).dp, 16.dp)) {
                for (k in 0 until n) { val c = Offset((k + 0.5f) * 16.dp.toPx(), size.height / 2f); drawCircle(Color(0x33402A5C), 5.5.dp.toPx(), c); if (j.at > s0 + k) { drawCircle(Color(0xFFF2A51E), 5.5.dp.toPx(), c); drawCircle(Color(0xCCFFFFFF), 1.6.dp.toPx(), c + Offset(-1.6.dp.toPx(), -1.6.dp.toPx())) } }
                giftSign(Offset((n + 0.5f) * 16.dp.toPx(), size.height / 2f), 7.dp.toPx(), here.leg in j.gifts)
            }
        }
    }
    if (away) FindMe(Modifier.align(if (land) Alignment.TopEnd else Alignment.CenterEnd).padding(12.dp)) { scene.drag = 0f }

    // ---- en bas : ce qui attend l'enfant, et le grand bouton
    val foot = Modifier.align(if (land) Alignment.BottomEnd else Alignment.BottomCenter).padding(12.dp).widthIn(max = (if (land) 330.dp else 460.dp) * big).fillMaxWidth()
    if (won > 0) Box(foot, contentAlignment = Alignment.Center) { val party = remember(won) { RewardParty(won, Settings.coins.intValue.let { now -> Rewards.justWithinReach(shopGoals(), now - won, now) }, emptyList(), Party.MEDIUM) }; RunRewardParty(party, 700L); LaunchedEffect(party.done) { if (party.done) { delay(4500); won = 0; refresh() } }
        RewardStrip(party, modifier = Modifier.fillMaxWidth(), onGoal = { onOpen(it.route) }, onAlbum = { onOpen(Routes.ALBUM) }) }
    else if (!walking) key(j.here, j.over) { Card(j, big, foot) { if (here.step < 0 && !j.over) gift(here.leg) else onOpen((if (j.over) j.steps[(System.nanoTime() / 1000 % j.steps.size).toInt()] else j.steps[here.step]).route) } }
}
private val SCALE = intArrayOf(0, 2, 4, 5, 7, 9, 11, 12, 14, 16, 17)

/** La carte de papier : l'étape en cours, son avancement en couronne, et « Jouer ». */
@Composable
private fun Card(j: Journey, big: Float, modifier: Modifier, onGo: () -> Unit) {
    val spot = j.spots[j.here]; val gift = spot.step < 0; val ink = INK.getValue(spot.world)
    val pop = remember { Animatable(0f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 260f)) }
    Row(
        modifier.graphicsLayer { translationY = (1f - pop.value) * 120.dp.toPx(); alpha = pop.value.coerceIn(0f, 1f) }.quizPaper(21 + j.here, 20.dp).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val face = if (gift) null else faceOf(j.steps[spot.step]); val share = if (gift) 1f else j.known.share(j.steps[spot.step])
        Box(Modifier.size(70.dp * big), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) { drawCircle(Color(0xFFFFF6DE)); crown(share, ink, 6.dp.toPx()); if (gift) giftSign(center, size.minDimension * 0.30f, j.over) }
            if (face != null && face.iconRes != 0) Image(painterResource(face.iconRes), null, Modifier.size(44.dp * big))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            QuizText(if (face != null) stringResource(face.titleRes) else stringResource(if (j.over) R.string.adventure_done else worldName(spot.world)), maxSp = 20f * big, minSp = 10f, maxLines = 2, modifier = Modifier.fillMaxWidth())
            Box(
                Modifier.fillMaxWidth().height(50.dp * big).clip(RoundedCornerShape(50)).background(Brush.verticalGradient(listOf(lerp(ink, Color.White, 0.18f), ink))).clickable(role = Role.Button, onClick = onGo).padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) { QuizText(stringResource(if (gift && !j.over) R.string.adventure_open_gift else R.string.island_play), maxSp = 22f * big, minSp = 9f, color = Color.White) }
        }
    }
}

/** La pastille d'une île : elle flotte au-dessus, à la taille que lui donne la distance. */
@Composable
private fun Medal(j: Journey, i: Int, scene: AdventureScene, tick: () -> Int, time: () -> Float, nudged: Boolean, opened: Boolean, big: Float, flat: Boolean, w: Float, h: Float, onNudged: () -> Unit, onClick: () -> Unit) {
    val s = j.spots[i]; val gift = s.step < 0; val now = i == j.here && !j.over
    val done = if (gift) s.leg in j.gifts || opened else j.done[s.step]
    if (gift && done || now && !gift) return                                                  // l'ami sorti de la boîte suffit ; et sur l'île de l'enfant, la carte du bas dit tout
    val face = if (gift) null else faceOf(j.steps[s.step]); val ink = INK.getValue(s.world)
    val shake = remember { Animatable(0f) }
    LaunchedEffect(nudged) { if (nudged) { shake.snapTo(1f); shake.animateTo(0f, spring(dampingRatio = 0.18f, stiffness = 420f)); onNudged() } }
    val dp = 60.dp; val name = face?.let { stringResource(it.titleRes) } ?: stringResource(R.string.adventure_open_gift)
    Box(
        Modifier.size(dp).graphicsLayer {
            tick(); val l = scene.labels; val k = if (flat) 1f else l[i * 3 + 2]
            if (k <= 0f) { alpha = 0f; translationX = -9999f; return@graphicsLayer }
            val px = if (flat) 0.5f + 0.28f * sin(i * 1.2f) else l[i * 3]; val py = if (flat) 0.62f - 0.16f * (i - j.here) else l[i * 3 + 1]
            val bob = if (now) 5.dp.toPx() * sin(time() * 3.4f) else 2.dp.toPx() * sin(time() * 1.6f + i)
            translationX = px * w - size.width / 2f; translationY = py * h - size.height + bob
            val z = big * k * (if (now) 1.12f else if (done) 0.80f else 0.92f); scaleX = z; scaleY = z; rotationZ = shake.value * 16f; alpha = 1f
        }.semantics { contentDescription = name }.clip(CircleShape).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        val share = if (gift) 0f else j.known.share(j.steps[s.step]); val open = done || now || gift && j.crossed(s.leg)
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Color(0x33203A4A), size.minDimension * 0.47f, center + Offset(0f, 3.dp.toPx())); drawCircle(if (open) Color(0xFFFFFCF3) else Color(0xFFE6F1F2), size.minDimension * 0.46f)
            crown(if (done) 1f else share, if (done) Color(0xFFF2A51E) else ink, 4.5.dp.toPx())
            if (gift) giftSign(center, size.minDimension * 0.25f, false)
        }
        if (face != null && face.iconRes != 0) Image(painterResource(face.iconRes), null, Modifier.size(35.dp), alpha = if (open) 1f else 0.55f)
        if (done && !gift) Canvas(Modifier.align(Alignment.BottomEnd).size(22.dp)) { drawCircle(Color.White); drawCircle(Color(0xFF43A047), size.minDimension * 0.42f); val u = size.width
            drawPath(Path().apply { moveTo(u * 0.31f, u * 0.52f); lineTo(u * 0.45f, u * 0.65f); lineTo(u * 0.70f, u * 0.37f) }, Color.White, style = Stroke(u * 0.12f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    }
}

private fun DrawScope.crown(share: Float, color: Color, width: Float) {
    val r = size.minDimension / 2f - width * 0.9f; val o = Offset(center.x - r, center.y - r); val s = Size(r * 2, r * 2)
    drawCircle(Color(0x1F402A5C), r, style = Stroke(width)); if (share > 0f) drawArc(color, -90f, 360f * share, false, o, s, style = Stroke(width, cap = StrokeCap.Round))
}

/** Un paquet cadeau dessiné ; ouvert, son couvercle est de travers. */
private fun DrawScope.giftSign(c: Offset, r: Float, open: Boolean) {
    val red = Color(0xFFFF6F91); val gold = Color(0xFFFFD75E); val round = androidx.compose.ui.geometry.CornerRadius(r * 0.16f)
    drawRoundRect(red, c + Offset(-r * 0.78f, -r * 0.18f), Size(r * 1.56f, r * 1.12f), round); drawRect(gold, c + Offset(-r * 0.17f, -r * 0.18f), Size(r * 0.34f, r * 1.12f))
    val up = if (open) -r * 0.42f else 0f
    drawRoundRect(lerp(red, Color.White, 0.2f), c + Offset(-r * 0.92f, -r * 0.52f + up), Size(r * 1.84f, r * 0.42f), round); drawRect(gold, c + Offset(-r * 0.17f, -r * 0.52f + up), Size(r * 0.34f, r * 0.42f))
    for (k in intArrayOf(-1, 1)) drawOval(gold, c + Offset(if (k < 0) -r * 0.56f else r * 0.04f, -r * 0.94f + up), Size(r * 0.52f, r * 0.42f), style = Stroke(r * 0.17f))
}

/** La tête du lapin, au bord : un toucher ramène la carte sur l'enfant. */
@Composable
private fun FindMe(modifier: Modifier, onClick: () -> Unit) {
    val label = stringResource(R.string.adventure_back)
    Canvas(modifier.size(58.dp).shadow(5.dp, CircleShape).clip(CircleShape).background(Color(0xFFFFFCF3)).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }) {
        val u = size.width; val fur = Color(0xFFF6DDBB); val inner = Color(0xFFFFB9C4); val ink = Color(0xFF3B2A4A)
        for (k in intArrayOf(-1, 1)) { drawOval(fur, Offset(u * (0.5f + 0.13f * k) - u * 0.075f, u * 0.12f), Size(u * 0.15f, u * 0.40f)); drawOval(inner, Offset(u * (0.5f + 0.13f * k) - u * 0.035f, u * 0.18f), Size(u * 0.07f, u * 0.28f)) }
        drawOval(fur, Offset(u * 0.24f, u * 0.40f), Size(u * 0.52f, u * 0.44f))
        for (k in intArrayOf(-1, 1)) { drawCircle(ink, u * 0.035f, Offset(u * (0.5f + 0.12f * k), u * 0.60f)); drawCircle(inner, u * 0.04f, Offset(u * (0.5f + 0.18f * k), u * 0.69f)) }
        drawOval(ink, Offset(u * 0.47f, u * 0.655f), Size(u * 0.06f, u * 0.04f))
    }
}
