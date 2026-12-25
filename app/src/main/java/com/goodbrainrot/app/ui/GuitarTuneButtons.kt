package com.goodbrainrot.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.data.GuitarTune

/**
 * Les airs de la guitare, dans les bandes libres de chaque côté du manche : debout, un à gauche et un à droite, titre
 * dessous ; couché, côte à côte au-dessus du manche. [progress] (0 à 1) : le morceau qui joue, [playing] son numéro.
 */
@Composable
internal fun GuitarTuneButtons(tunes: List<GuitarTune>, look: GuitarLook, playing: Int, progress: () -> Float, onTap: (Int) -> Unit) {
    if (tunes.isEmpty()) return
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight
        val across = if (land) maxHeight else maxWidth
        val along = if (land) maxWidth else maxHeight
        val head = (along * 0.115f).coerceIn(76.dp, 112.dp)   // même mesure que GuitarGeom
        val strip = across * ((1f - look.nutW) / 2f)
        if (land) {
            val button = min(strip - 12.dp, if (across > 560.dp) 64.dp else 52.dp)
            val room = (along * 0.62f - head) / tunes.size
            tunes.forEachIndexed { i, t ->
                Row(
                    Modifier.offset(x = head + 10.dp + room * i, y = 2.dp).width(room - 10.dp).height(strip - 8.dp).tuneTap(t, playing == i) { onTap(i) },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TuneKey(button, look, playing == i, progress)
                    TuneTitle(t, if (across > 560.dp) 20f else 14f, TextAlign.Start, 2, room - button - 20.dp)
                }
            }
        } else {
            val button = min(strip * 0.74f, 72.dp)
            val lane = strip * 0.77f   // le manche s'élargit vers la caisse
            tunes.forEachIndexed { i, t ->
                Column(
                    Modifier.offset(x = if (i == 0) 4.dp else maxWidth - lane - 4.dp, y = head + 14.dp).width(lane).tuneTap(t, playing == i) { onTap(i) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    TuneKey(button, look, playing == i, progress)
                    TuneTitle(t, if (lane > 110.dp) 16f else 12f, TextAlign.Center, 3, lane)
                }
            }
        }
    }
}

@Composable
private fun Modifier.tuneTap(tune: GuitarTune, on: Boolean, tap: () -> Unit): Modifier {
    val label = if (on) stringResource(R.string.tune_stop) else stringResource(R.string.tune_play, stringResource(tune.titleRes))
    return this.clickableNoRipple(tap).clearAndSetSemantics { contentDescription = label; role = Role.Button; onClick { tap(); true } }
}

@Composable
private fun TuneTitle(tune: GuitarTune, most: Float, align: TextAlign, lines: Int, room: Dp) {
    val title = stringResource(tune.titleRes)
    // jamais un mot coupé en deux : le plus long doit tenir dans la bande
    val measurer = rememberTextMeasurer()
    // le même style pour mesurer et pour écrire, espacement compris
    val style = LocalTextStyle.current.merge(TextStyle(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp))
    val wide = with(LocalDensity.current) { room.toPx() }
    val size = remember(title, wide, most) {
        val widest = title.split(' ').maxOf { measurer.measure(it, style.copy(fontSize = most.sp)).size.width }
        if (widest <= wide) most else most * wide / (widest + 2f)
    }
    Text(title, color = Color(0xFFF3ECE2), style = style, fontSize = size.sp, lineHeight = (size * 1.15f).sp, textAlign = align, maxLines = lines, overflow = TextOverflow.Ellipsis)
}

/** La pastille « verre » de l'appli : une double croche ; pendant l'air, un carré d'arrêt et le chemin parcouru. */
@Composable
private fun TuneKey(size: Dp, look: GuitarLook, on: Boolean, progress: () -> Float) {
    val shape = RoundedCornerShape(size * 0.34f)
    Box(
        Modifier.padding(2.dp).size(size - 4.dp).clip(shape)
            .background(Brush.verticalGradient(if (on) listOf(Color.White, Color(0xFFE9E4F2)) else listOf(Color(0xD0FFFFFF), Color(0x9CFFFFFF))))
            .border(if (on) 2.dp else 1.dp, if (on) look.accent else Color(0xCCFFFFFF), shape)
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val s = this.size.minDimension
            val ink = Color(0xFF3A3150)
            if (on) {
                val p = progress().coerceIn(0f, 1f)
                val r = s * 0.34f
                val o = Offset(s / 2 - r, s / 2 - r)
                drawArc(ink, 0f, 360f, false, o, Size(2 * r, 2 * r), alpha = 0.14f, style = Stroke(s * 0.075f))
                drawArc(ink, -90f, 360f * p, false, o, Size(2 * r, 2 * r), style = Stroke(s * 0.075f, cap = StrokeCap.Round))
                drawRoundRect(ink, Offset(s * 0.385f, s * 0.385f), Size(s * 0.23f, s * 0.23f), CornerRadius(s * 0.045f, s * 0.045f))
            } else {
                val w = s * 0.062f
                for (x in floatArrayOf(0.33f, 0.66f)) rotate(-20f, Offset(s * x, s * 0.70f)) { drawOval(ink, Offset(s * (x - 0.105f), s * 0.625f), Size(s * 0.21f, s * 0.15f)) }
                drawLine(ink, Offset(s * 0.405f, s * 0.67f), Offset(s * 0.405f, s * 0.29f), w); drawLine(ink, Offset(s * 0.735f, s * 0.67f), Offset(s * 0.735f, s * 0.23f), w)
                drawLine(ink, Offset(s * 0.405f, s * 0.31f), Offset(s * 0.735f, s * 0.25f), s * 0.095f, StrokeCap.Square); drawLine(ink, Offset(s * 0.405f, s * 0.45f), Offset(s * 0.735f, s * 0.39f), s * 0.06f)
            }
        }
    }
}
