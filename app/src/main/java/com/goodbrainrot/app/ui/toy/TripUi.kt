package com.goodbrainrot.app.ui.toy

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.menuGlass
import kotlin.math.min
import kotlin.math.sin

// ===========================================================================
// Ce que partagent les voyages en 3D (l'espace, le corps) : le nom du lieu qui se fait lire, le grand bouton « plus loin »
// et le collier d'étapes sur lequel on glisse le doigt.
// ===========================================================================

@Composable
internal fun Speaker() = Canvas(Modifier.size(20.dp)) {
    val u = size.width; val c = Color(0xFFE8702A)
    drawPath(Path().apply { moveTo(u * 0.06f, u * 0.36f); lineTo(u * 0.26f, u * 0.36f); lineTo(u * 0.52f, u * 0.12f); lineTo(u * 0.52f, u * 0.88f); lineTo(u * 0.26f, u * 0.64f); lineTo(u * 0.06f, u * 0.64f); close() }, c)
    for (k in 1..2) drawArc(c, -45f, 90f, false, Offset(u * (0.52f - 0.17f * k), u * (0.5f - 0.19f * k)), Size(u * 0.38f * k, u * 0.38f * k), style = Stroke(u * 0.09f, cap = StrokeCap.Round))
}

/** Le nom du lieu ; quand l'enfant l'a touché, [secret] : une seule phrase, à la place du nom ou dessous ([both]). Un toucher la redit. */
@Composable
internal fun TripName(title: String, secret: String?, tablet: Boolean, lines: Int = 1, both: Boolean = false, onClick: () -> Unit) =
    Row(Modifier.menuGlass(16.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Speaker()
        if (secret != null && both) androidx.compose.foundation.layout.Column(Modifier.weight(1f, fill = false)) {
            QuizText(title, maxSp = if (tablet) 26f else 19f, maxLines = 1)
            QuizText(secret, maxSp = if (tablet) 19f else 14f, maxLines = 5, weight = androidx.compose.ui.text.font.FontWeight.Medium, align = androidx.compose.ui.text.style.TextAlign.Start)
        }
        else if (secret != null) QuizText(secret, maxSp = if (tablet) 20f else 15f, maxLines = 5, modifier = Modifier.weight(1f, fill = false)) else QuizText(title, maxSp = if (tablet) 28f else 22f, maxLines = lines, modifier = Modifier.weight(1f, fill = false))
    }

private fun DrawScope.chevron(c: Offset, r: Float) = drawPath(Path().apply { moveTo(c.x - r * 0.5f, c.y - r); lineTo(c.x + r * 0.5f, c.y); lineTo(c.x - r * 0.5f, c.y + r) }, Color.White, style = Stroke(r * 0.62f, cap = StrokeCap.Round, join = StrokeJoin.Round))

/** Le grand bouton rond : la prochaine étape, dessinée par [icon] (centre, rayon) ; en route, il fait aller plus vite. */
@Composable
internal fun TripFurther(label: String, moving: Boolean, size: Dp, idle: Float, onClick: () -> Unit, icon: DrawScope.(Offset, Float) -> Unit) =
    Canvas(Modifier.size(size).graphicsLayer { val k = if (moving) 0.86f else 1f + 0.05f * sin(idle * 3.2f) * min(1f, idle / 3f); scaleX = k; scaleY = k }.shadow(6.dp, CircleShape).clip(CircleShape).background(Brush.verticalGradient(listOf(Color(0xFFFF9A4D), Color(0xFFF0603A)))).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }) {
        val u = this.size.width
        if (!moving) { icon(Offset(u * 0.41f, u * 0.5f), u * 0.21f); chevron(Offset(u * 0.80f, u * 0.5f), u * 0.10f) }
        else for (k in -1..1) chevron(Offset(u * (0.5f + 0.19f * k), u * 0.5f), u * 0.12f)
    }

/** Le collier de [n] étapes : on glisse le doigt dessus, celle qu'il survole grossit ; on lâche, on y va. [bead](rang, centre, rayon, survolée) la dessine. */
@Composable
internal fun TripBeads(n: Int, here: Int, label: String, modifier: Modifier, onGo: (Int) -> Unit, bead: DrawScope.(Int, Offset, Float, Boolean) -> Unit) {
    var over by remember { mutableIntStateOf(-1) }; val place by animateFloatAsState(here.toFloat(), tween(700), label = "bead"); val go by rememberUpdatedState(onGo)
    Canvas(modifier.clip(RoundedCornerShape(50)).background(Color(0x59181640)).semantics { contentDescription = label }.pointerInput(n) {
        awaitEachGesture {
            val pad = size.height * 0.24f
            fun at(x: Float) = ((x - pad) / (size.width - 2 * pad) * n).toInt().coerceIn(0, n - 1)
            val d = awaitFirstDown(); d.consume(); over = at(d.position.x)
            while (true) { val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break; c.consume(); if (!c.pressed) break; over = at(c.position.x) }
            val o = over; over = -1; if (o >= 0) go(o)
        }
    }) {
        val pad = size.height * 0.24f; val step = (size.width - 2 * pad) / n; val cy = size.height / 2f; val r = min(step * 0.42f, size.height * 0.30f)
        drawLine(Color(0x66FFFFFF), Offset(pad + step / 2, cy), Offset(size.width - pad - step / 2, cy), 2.dp.toPx())
        val at = Offset(pad + (place + 0.5f) * step, cy); drawCircle(Color(0x55FFD36A), r * 1.36f, at); drawCircle(Color(0xFFFFD36A), r * 1.36f, at, style = Stroke(2.5.dp.toPx()))
        for (i in 0 until n) { val k = if (i == over) 1.7f else if (i == here) 1.08f else 1f; bead(i, Offset(pad + (i + 0.5f) * step, if (i == over) cy - r * 1.4f else cy), r * k, i == over) }
    }
}
