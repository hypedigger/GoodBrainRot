package com.goodbrainrot.app.ui.arena

import com.goodbrainrot.app.ui.forest.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.quizPaper
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sin

// ===========================================================================
// Pendant le match : deux jauges de fou rire, un ou deux gros boutons, et le nom du pouvoir avec le quiz qui l'a appris.
// ===========================================================================

internal val ArenaInk = Color(0xFF3B2C20)
private val GOLD = Color(0xFFF0B63A)

/** Tout ce qui se joue au-dessus de la scène ; [k] : grossissement (tablette) ; [oneButton] : un seul bouton qui fait ce qu'il faut (petits) ; [teach] : premiers matchs, la voix dit quoi faire. */
@Composable
internal fun ArenaHud(scene: ArenaScene, mine: Buddy, foe: Buddy, oneButton: Boolean, teach: Boolean, wide: Boolean, room: Dp, k: Float) {
    val tick = remember { mutableLongStateOf(0L) }; val view = LocalView.current
    var banner by remember { mutableStateOf<Shout?>(null) }; var bannerId by remember { mutableIntStateOf(0) }
    var power by remember { mutableStateOf(Power.START) }; var phase by remember { mutableStateOf(Phase.INTRO) }
    LaunchedEffect(scene) { while (true) withFrameNanos { t ->
        tick.longValue = t; phase = scene.phase
        scene.sim?.let { power = it.me.power }
        while (true) { val s = scene.shouts.poll() ?: break; banner = s; bannerId++ }
    } }
    val hopWord = stringResource(R.string.arena_hop); val goWord = stringResource(R.string.arena_go)
    LaunchedEffect(scene, teach) { if (teach) { var hops = 0; var casts = 0; while (hops < 2 || casts < 1) { delay(40)
        if (hops < 2 && scene.danger in 0.45f..0.95f) { hops++; Tts.speak(hopWord); delay(2500) } else if (casts < 1 && scene.ring in 0f..0.30f) { casts++; Tts.speak(goWord); delay(1500) } } } }
    LaunchedEffect(bannerId) { if (banner != null) { delay(if (banner?.dodge == true) 900 else 1900); banner = null } }
    val key: Dp = if (wide) minOf(112.dp, room * 0.30f) else if (room < 380.dp) 104.dp else if (room > 700.dp) 150.dp else 122.dp
    Box(Modifier.fillMaxSize()) {
        // les jauges, sous la barre du haut ; elles laissent la place à la fête
        if (phase != Phase.PARTY) Row(Modifier.align(Alignment.TopCenter).onGloballyPositioned { val all = view.height; if (all > 0) scene.roof = (it.boundsInWindow().bottom / all).coerceIn(0f, 0.4f) }.padding(top = if (wide) 2.dp else 62.dp / k, start = if (wide) 70.dp / k else 12.dp, end = 12.dp).widthIn(max = if (wide) 860.dp else 640.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (wide) maxOf(40.dp, room * 0.42f - 90.dp) else 12.dp)) {
            Giggle(mine, tick, { scene.laughMe }, { scene.energy }, false, wide, Modifier.weight(1f)); Giggle(foe, tick, { scene.laughFoe }, { scene.foeEnergy }, true, wide, Modifier.weight(1f))
        }
        // l'annonce : de quel pouvoir il s'agit, et d'où il vient
        banner?.let { b -> key(bannerId) { Banner(b, if (wide) Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp, start = key * 1.3f, end = key * 1.3f) else Modifier.align(Alignment.TopCenter).padding(top = 66.dp + 62.dp / k, start = 14.dp, end = 14.dp)) } }
        if (phase == Phase.INTRO) Intro(mine, foe, tick, Modifier.align(Alignment.Center))
        if (phase == Phase.FIGHT) {
            val pad = if (wide) 10.dp else 14.dp
            if (oneButton) ActKey(scene, tick, power, true, true, key * 1.18f, Modifier.align(if (wide) Alignment.BottomEnd else Alignment.BottomCenter).padding(pad)) { scene.act() }
            else Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = if (wide) 6.dp else 10.dp, vertical = pad), horizontalArrangement = Arrangement.SpaceBetween) {
                ActKey(scene, tick, power, true, false, key, Modifier) { scene.hop() }; ActKey(scene, tick, power, false, true, key, Modifier) { scene.power() }
            }
        }
    }
}

/** La jauge de fou rire : elle monte et se met à trembler ; pleine, on s'envole. */
@Composable
private fun Giggle(who: Buddy, tick: State<Long>, laugh: () -> Float, energy: () -> Float, right: Boolean, slim: Boolean, modifier: Modifier) {
    val c = Color(COATS[who.coat].main or 0xFF000000)
    val name = stringResource(who.kind.label)
    // écran couché : le nom à côté de la jauge, pour laisser la hauteur au jeu
    if (slim) Row(modifier.menuGlass(14.dp).padding(horizontal = 9.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!right) QuizText(name, maxSp = 14f, color = ArenaInk, modifier = Modifier.heightIn(max = 20.dp))
        Column(Modifier.weight(1f)) { Bars(c, tick, laugh, energy, right) }
        if (right) QuizText(name, maxSp = 14f, color = ArenaInk, modifier = Modifier.heightIn(max = 20.dp))
    } else Column(modifier.menuGlass(16.dp).padding(horizontal = 9.dp, vertical = 5.dp), horizontalAlignment = if (right) Alignment.End else Alignment.Start) {
        QuizText(name, maxSp = 14f, color = ArenaInk, modifier = Modifier.heightIn(max = 20.dp))
        Bars(c, tick, laugh, energy, right)
    }
}

/** Le fou rire (grande barre et sa bouche), puis l'élan du pouvoir (filet). */
@Composable
private fun Bars(c: Color, tick: State<Long>, laugh: () -> Float, energy: () -> Float, right: Boolean) {
    Canvas(Modifier.fillMaxWidth().height(24.dp)) {
        val t = tick.value / 1e9f; val k = laugh().coerceIn(0f, 1f); val h = 15.dp.toPx(); val hot = ((k - 0.62f) / 0.38f).coerceIn(0f, 1f); val y = (size.height - h) / 2f + hot * 1.4.dp.toPx() * sin(t * 46f); val mouth = 21.dp.toPx(); val w = size.width - mouth * 0.6f; val x0 = if (right) mouth * 0.6f else 0f
        drawRoundRect(Color(0x33402A5C), Offset(x0, y), Size(w, h), CornerRadius(h / 2f)); val f = (w * k).coerceAtLeast(if (k > 0.01f) h else 0f)
        if (f > 0f) { val x = if (right) x0 + w - f else x0; drawRoundRect(Brush.verticalGradient(listOf(lerp(Color(0xFFFFE27A), Color(0xFFFF9DB8), hot), lerp(Color(0xFFD99A2B), Color(0xFFFF4F7F), hot)), startY = y, endY = y + h), Offset(x, y), Size(f, h), CornerRadius(h / 2f)); drawRoundRect(Color(0x66FFFFFF), Offset(x + h * 0.35f, y + h * 0.18f), Size((f - h * 0.7f).coerceAtLeast(0f), h * 0.22f), CornerRadius(h)) }
        drawRoundRect(Color.White, Offset(x0, y), Size(w, h), CornerRadius(h / 2f), style = Stroke(1.6.dp.toPx()))
        // au bout, une bouche qui rit de plus en plus grand
        val cx = if (right) mouth * 0.5f else size.width - mouth * 0.5f; val cy = size.height / 2f; val r = mouth * (0.44f + 0.10f * hot * abs(sin(t * 14f)))
        drawCircle(Color.White, r + 1.6.dp.toPx(), Offset(cx, cy)); drawCircle(c, r, Offset(cx, cy)); val m = r * (0.35f + 0.5f * k)
        drawPath(Path().apply { moveTo(cx - r * 0.62f, cy - r * 0.18f); lineTo(cx + r * 0.62f, cy - r * 0.18f); quadraticTo(cx + r * 0.55f, cy - r * 0.18f + m, cx, cy - r * 0.18f + m); quadraticTo(cx - r * 0.55f, cy - r * 0.18f + m, cx - r * 0.62f, cy - r * 0.18f); close() }, Color(0xFF7E1B2E))
    }
    Canvas(Modifier.fillMaxWidth().height(5.dp)) { val k = energy().coerceIn(0f, 1f); tick.value; val r = CornerRadius(size.height / 2f); drawRoundRect(Color(0x26402A5C), size = size, cornerRadius = r); val w = size.width * k; drawRoundRect(if (k >= 1f) GOLD else Color(0xFF5E9C78), Offset(if (right) size.width - w else 0f, 0f), Size(w, size.height), r) }
}

/** Gros bouton rond : il réagit dès que le doigt se pose. */
@Composable
private fun ActKey(scene: ArenaScene, tick: State<Long>, power: Power, hops: Boolean, casts: Boolean, d: Dp, modifier: Modifier, onPress: () -> Unit) {
    val press = remember { mutableFloatStateOf(0f) }
    // ce que le bouton propose en ce moment
    var state by remember { mutableIntStateOf(0) }           // 0 rien, 1 sauter, 2 pouvoir
    LaunchedEffect(scene) { while (true) withFrameNanos { press.floatValue *= 0.86f; state = if (hops && scene.danger in 0f..0.95f) 1 else if (casts && scene.ring >= 0f) 2 else 0 } }
    val label = stringResource(if (casts && !hops || state == 2) power.label else R.string.arena_hop)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(d).semantics { contentDescription = label; role = Role.Button; onClick { onPress(); true } }
                .pointerInput(scene) { awaitEachGesture { awaitFirstDown(); press.floatValue = 1f; onPress(); waitForUpOrCancellation() } },
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val t = tick.value / 1e9f; val r = size.minDimension * 0.36f * (1f - 0.12f * press.floatValue) * (if (state != 0) 1f + 0.03f * sin(t * 12f) else 1f); val c = center
                val hop = hops && (state == 1 || !casts || (casts && state == 0 && scene.energy < 1f)); val hue = if (hop) Color(0xFF3F8A6B) else Color(0xFFD27A2A); val on = state != 0
                // l'anneau qui se referme : c'est le bon moment quand il touche le bouton
                if (state == 1) { val k = scene.danger; val now = k < 0.42f; drawCircle((if (now) Color(0xFF4FD67A) else Color.White).copy(alpha = 0.9f), r * (1.08f + 0.62f * (k / 0.95f)), c, style = Stroke((if (now) 7.dp else 5.dp).toPx())) }
                if (state == 2) { val k = scene.ring; val near = k < 0.12f || k > 0.93f; if (near) drawCircle(GOLD.copy(alpha = 0.45f), r * 1.34f, c); drawCircle((if (near) GOLD else Color.White).copy(alpha = 0.95f), r * (1.08f + 0.56f * k), c, style = Stroke((if (near) 7.dp else 5.dp).toPx())) }
                drawCircle(Color(0x403C2814), r * 1.06f, c + Offset(0f, 5.dp.toPx()))
                drawCircle(Color(0xFFFAEFD2), r * 1.08f, c)
                drawCircle(Brush.verticalGradient(listOf(lerp(hue, Color.White, 0.14f), hue), startY = c.y - r, endY = c.y + r), r * 0.97f, c, alpha = if (on || hop) 1f else 0.72f)
                if (hop) springShoe(c, r)
                if (casts && !hop) drawCircle(Color.White, r * 0.70f, c, alpha = if (on) 0.96f else 0.70f)
                // l'énergie fait le tour du bouton
                if (casts && !hop) { val e = scene.energy.coerceIn(0f, 1f); val w = r * 0.15f; drawArc(Color(0x55FFFFFF), -90f, 360f, false, Offset(c.x - r * 0.88f, c.y - r * 0.88f), Size(r * 1.76f, r * 1.76f), style = Stroke(w)); drawArc(GOLD, -90f, 360f * e, false, Offset(c.x - r * 0.88f, c.y - r * 0.88f), Size(r * 1.76f, r * 1.76f), style = Stroke(w, cap = StrokeCap.Round)) }
            }
            if (casts && !(hops && (state == 1 || (state == 0 && scene.energy < 1f)))) Image(painterResource(power.icon), null, Modifier.size(d * 0.40f).graphicsLayer { alpha = if (state == 2) 1f else 0.72f; val s = 1f - 0.12f * press.floatValue; scaleX = s; scaleY = s })
        }
        Box(Modifier.width(d * 1.12f).menuGlass(12.dp).padding(horizontal = 7.dp, vertical = 3.dp), contentAlignment = Alignment.Center) { QuizText(label, maxSp = if (d > 130.dp) 19f else 15f, minSp = 9f, maxLines = if (casts) 2 else 1, color = ArenaInk) }
    }
}

/** Pictogramme du saut : une flèche qui bondit sur un ressort. */
internal fun DrawScope.springShoe(c: Offset, r: Float) {
    val w = Stroke(r * 0.15f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    drawPath(Path().apply { moveTo(c.x, c.y - r * 0.62f); lineTo(c.x + r * 0.42f, c.y - r * 0.14f); lineTo(c.x + r * 0.17f, c.y - r * 0.14f); lineTo(c.x + r * 0.17f, c.y + r * 0.10f); lineTo(c.x - r * 0.17f, c.y + r * 0.10f); lineTo(c.x - r * 0.17f, c.y - r * 0.14f); lineTo(c.x - r * 0.42f, c.y - r * 0.14f); close() }, Color.White)
    drawPath(Path().apply { moveTo(c.x - r * 0.30f, c.y + r * 0.26f); lineTo(c.x + r * 0.30f, c.y + r * 0.36f); lineTo(c.x - r * 0.30f, c.y + r * 0.48f); lineTo(c.x + r * 0.30f, c.y + r * 0.60f) }, Color.White, style = w)
}

@Composable
private fun Banner(b: Shout, modifier: Modifier) {
    val pop = remember { Animatable(0f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 420f)) }
    val p = b.power; val mine = b.side < 0
    Row(modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value; alpha = pop.value.coerceIn(0f, 1f); rotationZ = if (mine) -2f else 2f }.quizPaper(if (mine) 31 else 37, 20.dp, color = if (mine) Color(0xFFFAEFD2) else Color(0xFFE6EBD6), lift = 6.dp).padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (p == null) QuizText(stringResource(R.string.arena_nice_jump), maxSp = 21f, color = Color(0xFF2F7560)) else {
            Image(painterResource(p.icon), null, Modifier.size(46.dp))
            Column(Modifier.weight(1f, fill = false)) {
                QuizText(stringResource(p.label), maxSp = 21f, color = if (mine) Color(0xFFA94E22) else ArenaInk)
                if (mine) QuizText(if (b.timing == Timing.PERFECT) stringResource(R.string.arena_perfect) else if (p == Power.START) stringResource(R.string.arena_since_ever) else stringResource(p.lesson), maxSp = 14f, color = if (b.timing == Timing.PERFECT) Color(0xFFB97300) else ArenaInk.copy(alpha = 0.72f))
            }
        }
    }
}

/** Les deux noms entrent chacun de son côté pendant que les compagnons tombent du ciel. */
@Composable
private fun Intro(mine: Buddy, foe: Buddy, tick: State<Long>, modifier: Modifier) {
    val t0 = remember { mutableLongStateOf(0L) }
    fun age(): Float { val n = tick.value; if (t0.longValue == 0L) t0.longValue = n; return (n - t0.longValue) / 1e9f }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val top = maxHeight * 0.24f
        Row(Modifier.fillMaxWidth().padding(top = top, start = 14.dp, end = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            for ((i, b) in listOf(mine, foe).withIndex()) Box(Modifier.weight(1f, fill = false).widthIn(max = 220.dp).graphicsLayer { val a = ((age() - 0.45f - i * 0.6f) / 0.4f).coerceIn(0f, 1f); val u = a - 1f; val e = 1f + 2.7f * u * u * u + 1.7f * u * u; val out = ((age() - 2.35f) / 0.35f).coerceIn(0f, 1f); translationX = (if (i == 0) -1f else 1f) * ((1f - e) + out) * 260.dp.toPx(); rotationZ = if (i == 0) -4f else 4f }
                .quizPaper(41 + i, 20.dp, color = lerp(Color(COATS[b.coat].main or 0xFF000000), Color.White, 0.55f), lift = 6.dp).padding(horizontal = 18.dp, vertical = 8.dp)) { QuizText(stringResource(b.kind.label), maxSp = 25f, color = ArenaInk) }
        }
        Box(Modifier.fillMaxSize().padding(bottom = maxHeight * (if (maxWidth > maxHeight) 0.03f else 0.20f)), contentAlignment = Alignment.BottomCenter) { Box(Modifier.graphicsLayer { val a = ((age() - 2.35f) / 0.25f).coerceIn(0f, 1f); alpha = a; val s = 1.9f - 0.9f * a; scaleX = s; scaleY = s; rotationZ = -5f }.quizPaper(53, 26.dp, color = Color(0xFFFFE27A), lift = 8.dp).padding(horizontal = 28.dp, vertical = 10.dp)) { QuizText(stringResource(R.string.arena_go), maxSp = 40f, color = Color(0xFFA94E22)) } }
    }
}
