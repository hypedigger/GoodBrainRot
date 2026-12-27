package com.goodbrainrot.app.ui.boat

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.data.ScoreEntry
import com.goodbrainrot.app.ui.EndButton
import com.goodbrainrot.app.ui.PaperRain
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.RewardParty
import com.goodbrainrot.app.ui.RewardStrip
import com.goodbrainrot.app.ui.RunRewardParty
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.quizStar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ===========================================================================
// Turbo Bateau — l'affichage de la course : la place en très grand, les feux du départ, le bouton du bonus, l'arrivée.
// ===========================================================================
private val Heavy = FontFamily(Font(R.font.rubik_black, FontWeight.Black))
private val Navy = Color(0xFF0F3550)
private val PlaceColors = arrayOf(Color(0xFFFFD34A), Color(0xFFE9F1F6), Color(0xFFF0A56A), Color(0xFFFFFFFF))

/** La place, lisible d'un coup d'œil ; elle saute quand on double. */
@Composable
internal fun PlaceBadge(place: Int, modifier: Modifier) {
    val hop = remember { Animatable(1f) }
    LaunchedEffect(place) { hop.snapTo(1.35f); hop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 420f)) }
    val desc = stringResource(R.string.boat_place_desc, place, BoatRace.BOATS)
    val shadow = Shadow(Color(0xE6062338), Offset(0f, 4f), 9f)
    Row(modifier.clearAndSetSemantics { contentDescription = desc }, verticalAlignment = Alignment.Bottom) {
        Text("$place", color = PlaceColors[(place - 1).coerceIn(0, 3)], style = TextStyle(fontFamily = Heavy, fontWeight = FontWeight.Black, shadow = shadow), fontSize = 66.sp, lineHeight = 66.sp, maxLines = 1,
            modifier = Modifier.graphicsLayer { scaleX = hop.value; scaleY = hop.value })
        Text("/${BoatRace.BOATS}", color = Color.White, style = TextStyle(fontFamily = Heavy, fontWeight = FontWeight.Black, shadow = shadow), fontSize = 23.sp, lineHeight = 30.sp, maxLines = 1, modifier = Modifier.padding(start = 3.dp, bottom = 9.dp))
    }
}

/** Trois feux sur une barre ; au départ ils passent tous au vert. */
@Composable
internal fun StartLamps(lit: Int, gone: Boolean, modifier: Modifier) {
    Canvas(modifier.size(196.dp, 72.dp)) {
        val r = 24.dp.toPx(); val cy = size.height / 2f
        drawRoundRect(Color(0xCC0E2B3D), size = size, cornerRadius = CornerRadius(size.height / 2f))
        drawRoundRect(Color(0x99FFFFFF), size = size, cornerRadius = CornerRadius(size.height / 2f), style = Stroke(1.5.dp.toPx()))
        for (k in 0 until 3) {
            val c = Offset(size.width * (0.20f + 0.30f * k), cy); val on = gone || k < lit
            val col = if (gone) Color(0xFF66D08A) else if (k == 2) Color(0xFFFFC23D) else Color(0xFFF0744E)
            if (on) drawCircle(Brush.radialGradient(listOf(col.copy(alpha = 0.55f), Color.Transparent), c, r * 1.5f), r * 1.5f, c)
            drawCircle(if (on) col else Color(0xFF35505F), r, c); drawCircle(Color(0x40000000), r, c, style = Stroke(2.dp.toPx()))
            if (on) drawCircle(Color.White.copy(alpha = 0.35f), r * 0.55f, c + Offset(-r * 0.18f, -r * 0.2f))
        }
    }
}

internal val ITEM_D = 76.dp

/** La réserve : un seul bonus, un gros bouton. Vide, il se fait oublier ; la roulette tourne avant de s'arrêter. */
@Composable
internal fun ItemButton(item: Int, rolling: Boolean, pulse: MutableFloatState, modifier: Modifier) {
    val desc = stringResource(R.string.boat_item_desc)
    Canvas(modifier.size(ITEM_D).clearAndSetSemantics { contentDescription = desc }) {
        val t = pulse.floatValue; val c = center; val r0 = size.minDimension / 2f - 4.dp.toPx()
        if (item == BoatItems.NONE) {
            drawCircle(Color(0x4D0B2A40), r0, c); drawCircle(Color(0x73FFFFFF), r0, c, style = Stroke(1.5.dp.toPx()))
            return@Canvas
        }
        val r = r0 * (if (rolling) 1f else 1f + 0.035f * sin(t * 6f))
        drawCircle(Color(0x660A1E30), r, c + Offset(0f, 4.dp.toPx())); drawCircle(Color(0xFFFFF6E2), r, c)
        drawCircle(if (rolling) Color(0xFFB9C7CF) else Color(0xFFF2A32B), r - 1.5.dp.toPx(), c, style = Stroke(4.dp.toPx()))
        itemIcon(if (rolling) 1 + ((t * 11f).toInt() % BoatItems.COUNT) else item, c, r * 0.68f, t)
    }
}

/** Les cinq bonus, en silhouettes franches. [r] : demi-largeur du dessin. */
internal fun DrawScope.itemIcon(item: Int, c: Offset, r: Float, t: Float = 0f) {
    fun p(x: Float, y: Float) = Offset(c.x + x * r, c.y + y * r)
    fun line(col: Color, w: Float, a: Offset, b: Offset) = drawLine(col, a, b, w * r, StrokeCap.Round)
    when (item) {
        BoatItems.FAN -> {
            line(Navy, 0.16f, p(0f, 0.2f), p(0f, 0.92f)); line(Navy, 0.18f, p(-0.42f, 0.95f), p(0.42f, 0.95f))
            rotate(t * 300f, p(0f, -0.12f)) { for (k in 0 until 4) rotate(k * 90f, p(0f, -0.12f)) { drawOval(Color(0xFFEE9A2C), p(-0.20f, -0.80f), Size(r * 0.42f, r * 0.62f)) } }
            drawCircle(Navy, r * 0.80f, p(0f, -0.12f), style = Stroke(r * 0.12f)); drawCircle(Color(0xFFE2603F), r * 0.17f, p(0f, -0.12f))
        }
        BoatItems.SOAP -> for ((x, y, q) in listOf(Triple(-0.45f, 0.35f, 0.44f), Triple(0.38f, 0.42f, 0.50f), Triple(0.02f, -0.02f, 0.50f), Triple(0.55f, -0.38f, 0.26f), Triple(-0.50f, -0.42f, 0.32f), Triple(0.08f, -0.74f, 0.20f))) {
            drawCircle(Color(0xFFD6EEF7), r * q, p(x, y)); drawCircle(Color(0xFF3F8CB4), r * q, p(x, y), style = Stroke(r * 0.09f)); drawCircle(Color.White, r * q * 0.26f, p(x - q * 0.34f, y - q * 0.36f))
        }
        BoatItems.WAVE -> {
            val w = Path().apply {
                moveTo(p(-1f, 0.72f).x, p(-1f, 0.72f).y); cubicTo(p(-0.75f, -0.45f).x, p(0f, -0.35f).y, p(-0.1f, 0f).x, p(0f, -1.05f).y, p(0.50f, 0f).x, p(0f, -0.62f).y)
                cubicTo(p(0.88f, 0f).x, p(0f, -0.34f).y, p(0.80f, 0f).x, p(0f, 0.10f).y, p(0.46f, 0f).x, p(0f, 0.04f).y); cubicTo(p(0.55f, 0f).x, p(0f, -0.28f).y, p(0.12f, 0f).x, p(0f, -0.34f).y, p(0.10f, 0f).x, p(0f, 0.10f).y)
                cubicTo(p(0.10f, 0f).x, p(0f, 0.52f).y, p(0.60f, 0f).x, p(0f, 0.72f).y, p(1f, 0f).x, p(0f, 0.72f).y); close()
            }
            drawPath(w, Color(0xFF2B8FBF)); drawPath(w, Navy, style = Stroke(r * 0.10f, join = StrokeJoin.Round))
            for (k in 0 until 3) drawCircle(Color(0xFF9AD6EA), r * 0.08f, p(0.62f + 0.17f * k, -0.72f + 0.20f * (k % 2)))
        }
        BoatItems.RING -> {
            for (k in 0 until 8) drawArc(if (k % 2 == 0) Color(0xFFE2603F) else Color(0xFFFDF4E0), k * 45f - 22.5f, 45.5f, false, p(-0.66f, -0.66f), Size(r * 1.32f, r * 1.32f), style = Stroke(r * 0.44f))
            drawCircle(Navy, r * 0.90f, c, style = Stroke(r * 0.08f)); drawCircle(Navy, r * 0.43f, c, style = Stroke(r * 0.08f))
        }
        BoatItems.DOLPHINS -> {
            val d = Path().apply {
                moveTo(p(0.98f, 0.18f).x, p(0f, 0.18f).y); cubicTo(p(0.70f, 0f).x, p(0f, -0.10f).y, p(0.62f, 0f).x, p(0f, -0.62f).y, p(0.10f, 0f).x, p(0f, -0.62f).y); lineTo(p(-0.06f, 0f).x, p(0f, -0.98f).y); lineTo(p(-0.26f, 0f).x, p(0f, -0.52f).y)
                cubicTo(p(-0.62f, 0f).x, p(0f, -0.32f).y, p(-0.74f, 0f).x, p(0f, 0.10f).y, p(-0.72f, 0f).x, p(0f, 0.44f).y); lineTo(p(-1f, 0f).x, p(0f, 0.74f).y); lineTo(p(-0.60f, 0f).x, p(0f, 0.70f).y); lineTo(p(-0.34f, 0f).x, p(0f, 0.92f).y); lineTo(p(-0.46f, 0f).x, p(0f, 0.46f).y)
                cubicTo(p(-0.30f, 0f).x, p(0f, 0.06f).y, p(0.20f, 0f).x, p(0f, 0.02f).y, p(0.52f, 0f).x, p(0f, 0.24f).y); close()
            }
            drawPath(d, Color(0xFF5B86A6)); drawPath(d, Navy, style = Stroke(r * 0.09f, join = StrokeJoin.Round)); drawCircle(Navy, r * 0.065f, p(0.52f, -0.12f))
        }
    }
}

/** Petit drapeau à damier et tour en cours, à côté du chrono. */
@Composable
internal fun LapMark(lap: Int, laps: Int, style: TextStyle) {
    val desc = stringResource(R.string.boat_lap_desc, lap, laps)
    Row(Modifier.clearAndSetSemantics { contentDescription = desc }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(Modifier.size(17.dp)) {
            val u = size.width; drawLine(Navy, Offset(u * 0.12f, u * 0.04f), Offset(u * 0.12f, u * 0.98f), u * 0.11f, StrokeCap.Round)
            drawRect(Color.White, Offset(u * 0.18f, u * 0.08f), Size(u * 0.80f, u * 0.56f))
            for (i in 0 until 4) for (j in 0 until 3) if ((i + j) % 2 == 0) drawRect(Navy, Offset(u * (0.18f + 0.20f * i), u * (0.08f + 0.187f * j)), Size(u * 0.20f, u * 0.187f))
        }
        Text("$lap/$laps", style = style, fontSize = 16.sp, maxLines = 1)
    }
}

private val PACES = intArrayOf(R.string.vroum_diff_easy, R.string.vroum_diff_medium, R.string.vroum_diff_hard)
private val PaceColors = arrayOf(Color(0xFF4FA98B), Color(0xFFE0992F), Color(0xFFCB5A3E))

/** Une, deux ou trois vagues : l'allure se lit sans savoir lire. */
private fun DrawScope.paceWaves(n: Int, col: Color) {
    val u = size.minDimension; val gap = u * 0.27f; val y0 = size.height / 2f - gap * (n - 1) / 2f; val w = u * 0.86f; val x0 = (size.width - w) / 2f
    for (k in 0 until n) {
        val y = y0 + gap * k; val p = Path().apply { moveTo(x0, y); for (q in 0 until 3) { val x = x0 + w * q / 3f; cubicTo(x + w / 9f, y - u * 0.15f, x + w * 2f / 9f, y + u * 0.15f, x + w / 3f, y) } }
        drawPath(p, col, style = Stroke(u * 0.10f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Avant la course : trois allures, un seul toucher et les feux s'allument. [last] : celle de la dernière fois. */
@Composable
internal fun BoatPaces(last: Int, course: Int, onCourse: (Int) -> Unit, wide: Boolean, onPick: (Int) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.BottomCenter) {
        val low = maxHeight < 400.dp; val h = if (low) 88.dp else 124.dp
        val pop = remember { Animatable(0f) }; LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.65f, stiffness = 260f)) }
        Column(Modifier.padding(bottom = if (wide) 4.dp else 40.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        SiteRow(course, if (low) 104.dp else 132.dp, onCourse)
        Row(Modifier.widthIn(max = 560.dp).fillMaxWidth().graphicsLayer { alpha = pop.value.coerceIn(0f, 1f); translationY = (1f - pop.value) * 60f * density }, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (k in 0..2) Column(
                Modifier.weight(1f).height(h).quizPaper(311 + k, 22.dp, color = if (k == last) Color(0xFFFFF8E8) else Color(0xF2F3EAD6), lift = if (k == last) 9.dp else 5.dp)
                    .clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { com.goodbrainrot.app.audio.Haptics.medium(); onPick(k) }.padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
            ) {
                Canvas(Modifier.size(if (low) 46.dp else 62.dp)) { paceWaves(k + 1, PaceColors[k]) }
                QuizText(stringResource(PACES[k]), maxSp = if (low) 18f else 20f, color = Navy)
            }
        }
        }
    }
}

private val SITES = intArrayOf(R.string.boat_site_lagoon, R.string.boat_site_canyon, R.string.boat_site_ice, R.string.boat_site_lava)

/** Les circuits : le ciel, l'eau et la berge de chacun, et son tracé vu du dessus. */
@Composable
private fun SiteRow(course: Int, h: Dp, onCourse: (Int) -> Unit) {
    fun col(v: FloatArray) = Color(v[0].coerceIn(0f, 1f), v[1].coerceIn(0f, 1f), v[2].coerceIn(0f, 1f))
    Row(Modifier.widthIn(max = 640.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BoatCourses.ALL.forEachIndexed { k, c ->
            val on = k == course; val l = c.look
            Column(
                Modifier.weight(1f).height(h).quizPaper(351 + k, 20.dp, color = if (on) Color(0xFFFFF8E8) else Color(0xE6F3EAD6), lift = if (on) 9.dp else 4.dp)
                    .selectable(on, remember { MutableInteractionSource() }, null, role = Role.RadioButton) { if (!on) { com.goodbrainrot.app.audio.Haptics.light(); onCourse(k) } }.padding(7.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Canvas(Modifier.weight(1f).fillMaxWidth().graphicsLayer { shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp); clip = true }) {
                    drawRect(Brush.verticalGradient(listOf(col(l.shallow), col(l.mid), col(l.deep))))
                    // tracé : les coins du circuit, arrondis
                    val m = c.corners.size / 3; val xs = FloatArray(m) { -c.corners[it * 3] }; val zs = FloatArray(m) { -c.corners[it * 3 + 1] }
                    val sc = minOf(size.width * 0.80f / (xs.max() - xs.min()), size.height * 0.76f / (zs.max() - zs.min())); val ox = size.width / 2f - (xs.max() + xs.min()) / 2f * sc; val oy = size.height / 2f - (zs.max() + zs.min()) / 2f * sc
                    val p = Path()
                    fun px(i: Int) = xs[(i + m) % m] * sc + ox
                    fun py(i: Int) = zs[(i + m) % m] * sc + oy
                    for (i in 0 until m) { val ax = (px(i - 1) + px(i)) / 2f; val ay = (py(i - 1) + py(i)) / 2f; if (i == 0) p.moveTo(ax, ay); p.quadraticTo(px(i), py(i), (px(i) + px(i + 1)) / 2f, (py(i) + py(i + 1)) / 2f) }
                    p.close(); val w = size.minDimension
                    drawPath(p, if (l.lava) Color(0xFFE8722C) else col(l.bank), style = Stroke(w * 0.17f, join = StrokeJoin.Round)); drawPath(p, col(l.sand), style = Stroke(w * 0.115f, join = StrokeJoin.Round)); drawPath(p, col(l.mid), style = Stroke(w * 0.065f, join = StrokeJoin.Round))
                    if (on) drawRoundRect(Color(0xFFE0992F), style = Stroke(5.dp.toPx()), cornerRadius = CornerRadius(14.dp.toPx()))
                }
                QuizText(stringResource(SITES[k]), maxSp = 16f, color = Navy)
            }
        }
    }
}

/** Les mêmes allures à l'arrivée, en petit : pour la course suivante. */
@Composable
private fun PaceRow(pace: Int, h: Dp, onPace: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().height(h), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (k in 0..2) Row(
            Modifier.weight(1f).fillMaxHeight().quizPaper(331 + k, 16.dp, color = if (k == pace) PaceColors[k] else Color(0xE6F3EAD6), lift = 3.dp)
                .selectable(k == pace, remember { MutableInteractionSource() }, null, role = Role.RadioButton) { com.goodbrainrot.app.audio.Haptics.light(); onPace(k) }.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
        ) { QuizText(stringResource(PACES[k]), maxSp = 16f, color = if (k == pace) Color.White else Navy) }
    }
}

/** Ce qu'il faut pour l'écran d'arrivée. [times] : les meilleurs temps datés de l'enfant sur ce circuit. */
internal class BoatDone(val place: Int, val centis: Int, val record: Boolean, val times: List<ScoreEntry>, val coins: Int)

private val WORDS = intArrayOf(R.string.boat_place_1, R.string.boat_place_2, R.string.boat_place_3, R.string.boat_place_4)

/** L'arrivée : la place, le temps, les records datés, les pièces, et rejouer aussitôt. Le bateau continue derrière. */
@Composable
internal fun BoatFinish(d: BoatDone, wide: Boolean, time: (Int) -> String, pace: Int, onPace: (Int) -> Unit, onAgain: () -> Unit, onQuit: () -> Unit) {
    val prize = remember(d) { RewardParty(d.coins, null, emptyList(), if (d.place == 1) com.goodbrainrot.app.ui.fx.Party.MEDIUM else com.goodbrainrot.app.ui.fx.Party.SMALL) }
    if (d.coins > 0) RunRewardParty(prize, 1200L)
    if (d.place == 1) PaperRain(Modifier.bleed().fillMaxSize())
    BoxWithConstraints(Modifier.fillMaxSize().padding(12.dp), contentAlignment = if (wide) Alignment.Center else Alignment.BottomCenter) {
        val low = maxHeight < 400.dp
        val pop = remember { Animatable(0f) }; LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 260f)) }
        Column(Modifier.widthIn(max = if (low) 600.dp else 480.dp).fillMaxWidth().graphicsLayer { alpha = pop.value.coerceIn(0f, 1f); translationY = (1f - pop.value) * 80f * density }, verticalArrangement = Arrangement.spacedBy(if (low) 8.dp else 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.fillMaxWidth().quizPaper(207, 24.dp, color = Color(0xFFFBF3E0), lift = 7.dp).padding(horizontal = 16.dp, vertical = if (low) 8.dp else 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (low) 6.dp else 10.dp)) {
                if (low) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Medal(d.place, 104.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) { Headline(d, time, 24f); Times(d, time) }
                } else { Medal(d.place, 128.dp); Headline(d, time, 28f); Times(d, time) }
            }
            if (d.coins > 0) RewardStrip(prize, Modifier.fillMaxWidth(), if (low) 48.dp else 58.dp, onGoal = {}, onAlbum = {})
            PaceRow(pace, if (low) 40.dp else 48.dp, onPace)
            Row(Modifier.fillMaxWidth().height(if (low) 52.dp else 62.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                EndButton(stringResource(R.string.back), false, 400, Modifier.weight(0.8f).fillMaxHeight(), onClick = onQuit)
                EndButton(stringResource(R.string.replay), true, 250, Modifier.weight(1.3f).fillMaxHeight(), onClick = onAgain)
            }
        }
    }
}

@Composable
private fun Headline(d: BoatDone, time: (Int) -> String, sp: Float) {
    QuizText(stringResource(WORDS[(d.place - 1).coerceIn(0, 3)]), maxSp = sp, color = Color(0xFFA94E22))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (d.record) Canvas(Modifier.size(28.dp)) { quizStar(center, size.width * 0.46f, true) }
        QuizText(time(d.centis), maxSp = 34f, color = Navy)
    }
}

@Composable
private fun Times(d: BoatDone, time: (Int) -> String) {
    if (d.times.size < 2) return
    Column(Modifier.widthIn(max = 250.dp).fillMaxWidth()) {
        d.times.take(3).forEachIndexed { k, e ->
            val now = e.score == d.centis
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                QuizText("${k + 1}.  ${time(e.score)}", maxSp = 16f, color = if (now) Color(0xFFA94E22) else Navy); QuizText(e.name, maxSp = 14f, color = Navy.copy(alpha = 0.65f))
            }
        }
    }
}

/** Médaille de la place : or, argent, bronze ; un ruban de marin pour la quatrième. */
@Composable
private fun Medal(place: Int, d: Dp) {
    Box(Modifier.size(d), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().drawWithCache { onDrawBehind {
            val r = size.minDimension / 2f; val base = arrayOf(Color(0xFFE9B23C), Color(0xFFB9C6CE), Color(0xFFCB8450), Color(0xFF6FA8BF))[(place - 1).coerceIn(0, 3)]
            for (e in -1..1 step 2) rotate(e * 16f, center) { drawRect(if (e < 0) Color(0xFFC8553A) else Color(0xFFB04630), Offset(center.x - r * 0.24f, center.y + r * 0.2f), Size(r * 0.48f, r * 0.78f)) }
            val petals = 16; for (k in 0 until petals) { val a = k * 2f * PI.toFloat() / petals; drawCircle(base, r * 0.16f, Offset(center.x + cos(a) * r * 0.66f, center.y - r * 0.08f + sin(a) * r * 0.66f)) }
            val c = Offset(center.x, center.y - r * 0.08f); drawCircle(base, r * 0.68f, c); drawCircle(Color(0xFFFFF8E8), r * 0.54f, c); drawCircle(Color(0x33000000), r * 0.54f, c, style = Stroke(r * 0.03f))
        } }) {}
        Text("$place", color = Navy, style = TextStyle(fontFamily = Heavy, fontWeight = FontWeight.Black), fontSize = (d.value * 0.40f).sp, lineHeight = (d.value * 0.42f).sp, modifier = Modifier.padding(bottom = d * 0.08f))
    }
}

