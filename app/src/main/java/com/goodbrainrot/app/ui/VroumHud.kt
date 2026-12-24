package com.goodbrainrot.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.R
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

// ===========================================================================
// Vroum — l'affichage en course, réduit à l'essentiel : la place et le score en haut, la série accrochée au score, et la
// frise d'arrivée debout, collée au bord droit, dont le repère DESCEND vers le damier (à la hauteur du bolide, là où se
// pose déjà le regard). Rien d'autre n'est affiché en permanence : le reste du ciel est aux messages.
// ===========================================================================

private val RAIL_NIGHT = Color(0xFF150E30)
internal val RAIL_AHEAD = Color(0xFFFF9A5C)   // un concurrent devant nous
private const val RAIL_TOP = 12f         // dp : départ de la course sur la frise
private const val RAIL_FLAG = 34f        // dp : hauteur gardée en bas pour le damier
private const val RAIL_SOON = 300f       // m : la fin approche, le repère annonce les mètres

/** Hauteur (px) d'un point de la course [f] (0 = départ, 1 = arrivée) sur une frise haute de [h]. */
internal fun railY(f: Float, h: Float, density: Float): Float {
    val a = RAIL_TOP * density; val b = h - RAIL_FLAG * density
    return a + (b - a) * f.coerceIn(0f, 1f)
}

/** La frise d'arrivée : à poser contre le bord droit ([floating] : les boutons du téléphone sont entre elle et le bord). */
@Composable
internal fun VroumRail(g: VroumGame, frame: Int, floating: Boolean, modifier: Modifier = Modifier) {
    val len = VroumGame.LEVEL_LEN
    FinishRail(g.dist, len, frame, floating, modifier) { dot ->
        // les autres : de petits points DANS la frise (devant nous en orange, derrière en blanc) ; contre-la-montre : les allures des médailles
        if (g.trial) for (i in 0..2) dot(g.raceT / g.medalTimes[i], MEDAL_COLORS[i], 4.8f)
        for (r in g.racers) dot(r.d / len, if (r.d > g.dist) RAIL_AHEAD else Color.White, 4f)
        if (g.ghostFrac >= 0f) dot(g.ghostFrac, Color(0xFFBFE6FF), 4.8f)
    }
}

/** La même frise pour toute course de [dist] m parcourus sur [len] ; [others] y pose les points des autres (place 0..1, couleur, rayon). */
@Composable
internal fun FinishRail(dist: Float, len: Float, frame: Int, floating: Boolean, modifier: Modifier = Modifier, others: (dot: (Float, Color, Float) -> Unit) -> Unit) {
    @Suppress("UNUSED_EXPRESSION") frame
    val clock = remember { HudClock() }
    val now = clock.now
    val left = (len - dist).coerceAtLeast(0f)
    val soon = left <= RAIL_SOON
    Box(modifier.width(104.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            val d = density; val h = size.height; val w = size.width
            val rail = 15f * d; val x0 = w - rail; val mid = w - rail / 2f
            val end = railY(1f, h, d); val me = railY(dist / len, h, d)
            val body = Path().apply { addRoundRect(RoundRect(Rect(x0, 0f, w, h), topLeft = CornerRadius(rail, rail), bottomLeft = CornerRadius(rail * 0.7f, rail * 0.7f), topRight = CornerRadius(if (floating) rail * 0.5f else 0f), bottomRight = CornerRadius(if (floating) rail * 0.5f else 0f))) }
            drawPath(body, RAIL_NIGHT.copy(alpha = 0.62f))
            clipPath(body) {
                // le chemin parcouru : du vert au doré, comme le jour qui avance
                drawRect(Brush.verticalGradient(listOf(V_CYAN, V_GREEN, V_GOLD), 0f, end), Offset(x0, 0f), Size(rail, me))
                for (k in 1..3) { val y = railY(k / 4f, h, d); drawLine(Color.White.copy(alpha = 0.55f), Offset(mid - 3f * d, y), Offset(mid + 3f * d, y), 2f * d, StrokeCap.Round) }
            }
            drawPath(body, Color.White.copy(alpha = 0.55f), style = Stroke(1.5f * d))
            others { f, c, r -> drawCircle(RAIL_NIGHT, (r + 1.2f) * d, Offset(mid, railY(f, h, d))); drawCircle(c, r * d, Offset(mid, railY(f, h, d))) }
            checker(w, end, d, if (soon) 1f + 0.10f * sin(now * 9f) else 1f, now)
            // notre repère : une goutte ronde qui déborde de la frise
            val c = Offset(x0 - 1f * d, me); val r = 11.5f * d
            if (soon) drawCircle(V_GOLD.copy(alpha = 0.35f + 0.25f * sin(now * 9f)), r * 1.7f, c)
            drawCircle(Color(0x55000000), r * 1.12f, Offset(c.x, c.y + 1.5f * d))
            drawCircle(Color.White, r, c); drawCircle(if (soon) V_ORANGE else V_PINK, r * 0.66f, c)
            drawCircle(Color.White.copy(alpha = 0.75f), r * 0.2f, Offset(c.x - r * 0.2f, c.y - r * 0.24f))
        }
        // les derniers mètres s'affichent à côté du repère, et seulement eux
        if (soon && left > 0f) Text(stringResource(R.string.vroum_distance, left.toInt()), color = V_GOLD, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, fontSize = 14.sp, maxLines = 1, softWrap = false,
            style = TextStyle(fontFamily = VROUM_FONT),
            modifier = Modifier.align(Alignment.TopEnd).padding(end = 33.dp).railOffset(dist / len).clip(RoundedCornerShape(50)).background(RAIL_NIGHT.copy(alpha = 0.80f)).padding(horizontal = 9.dp, vertical = 3.dp))
    }
}

/** Place l'étiquette à la hauteur du repère, centrée dessus. */
private fun Modifier.railOffset(f: Float): Modifier = layout { measurable, limits ->
    val p = measurable.measure(limits.copy(minHeight = 0))
    layout(p.width, p.height) { p.place(0, (railY(f, limits.maxHeight.toFloat(), density) - p.height / 2f).roundToInt()) }
}

/** Le damier d'arrivée, collé au bord, au pied de la frise. */
private fun DrawScope.checker(right: Float, y: Float, d: Float, k: Float, now: Float) {
    val s = 7f * d * k; val cols = 4; val rows = 3
    val wv = { i: Int -> sin(now * 3.2f + i * 0.9f) * 1.1f * d }
    val x0 = right - cols * s
    drawRoundRect(Color.White, Offset(x0 - 2f * d, y - 2.5f * d), Size(cols * s + 4f * d, rows * s + 5f * d), CornerRadius(3f * d, 3f * d))
    for (i in 0 until cols) for (j in 0 until rows) if ((i + j) % 2 == 0) drawRect(Color(0xFF1B1630), Offset(x0 + i * s, y + j * s + wv(i) * 0.35f), Size(s, s))
}

/** Couleur de la série : elle chauffe avec le multiplicateur. */
internal fun comboColor(mult: Int): Color = when { mult <= 2 -> V_CYAN; mult == 3 -> Color(0xFF9C7BFF); mult == 4 -> V_PINK; else -> V_GOLD }

/**
 * La SÉRIE : une médaille accrochée au score, dont l'anneau se vide avec le temps qu'il reste pour la prolonger. Elle
 * n'existe qu'à partir de ×2, et saute à chaque cran gagné.
 */
@Composable
internal fun ComboMedal(g: VroumGame, frame: Int, modifier: Modifier = Modifier) {
    @Suppress("UNUSED_EXPRESSION") frame
    val clock = remember(g) { HudClock() }
    val mem = remember(g) { floatArrayOf(1f, -9f) }          // [cran précédent, instant du dernier cran gagné]
    val m = if (g.combo > 0) g.mult else 1
    val now = clock.now
    if (m > mem[0]) mem[1] = now
    mem[0] = m.toFloat()
    if (m < 2) return
    val age = now - mem[1]
    val col = comboColor(m)
    Box(modifier.size(48.dp).graphicsLayer { val k = 1f + 0.55f * exp(-7f * age) * (if (age < 0f) 0f else 1f); scaleX = k; scaleY = k; rotationZ = -10f * exp(-6f * age) }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f; val sw = r * 0.17f
            drawReadyBurst(age / 0.5f, center, r * 0.92f, col, reach = 0.5f, rays = 10)
            drawCircle(RAIL_NIGHT.copy(alpha = 0.88f), r)
            drawCircle(Color.White.copy(alpha = 0.22f), r - sw, style = Stroke(sw))
            drawArc(col, -90f, 360f * (g.comboTimer / VroumGame.COMBO_T).coerceIn(0f, 1f), false, Offset(sw, sw), Size((r - sw) * 2f, (r - sw) * 2f), style = Stroke(sw, cap = StrokeCap.Round))
        }
        Text("×$m", color = Color.White, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, fontSize = 18.sp, maxLines = 1, softWrap = false, style = TextStyle(fontFamily = VROUM_FONT))
    }
}

/** Halo coloré sur les deux bords de l'écran (géant, canon) : on sent le pouvoir sans encadrer la course. */
internal fun DrawScope.edgeGlow(c: Color, a: Float) {
    val w = size.width * 0.13f
    drawRect(Brush.horizontalGradient(listOf(c.copy(alpha = a), Color.Transparent), 0f, w), Offset.Zero, Size(w, size.height))
    drawRect(Brush.horizontalGradient(listOf(Color.Transparent, c.copy(alpha = a)), size.width - w, size.width), Offset(size.width - w, 0f), Size(w, size.height))
}
