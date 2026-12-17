package com.goodbrainrot.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.ui.theme.DeepRainbow
import kotlin.random.Random

/**
 * Un trait : couleur, épaisseur en dp (même rendu sur tous les écrans), et son tracé, construit au fil
 * des points — il n'est plus reconstruit point par point à chaque image.
 */
private class DrawStroke(val color: Color, val widthDp: Float) {
    val path = Path()
    var first = Offset.Zero
    /** Nombre de points ; état observable : c'est sa lecture dans le Canvas qui déclenche le redessin. */
    var count by mutableIntStateOf(0)
    fun add(p: Offset) {
        if (count == 0) { first = p; path.moveTo(p.x, p.y) } else path.lineTo(p.x, p.y)
        count++
    }
}

/**
 * Le dessin en cours, gardé en mémoire tant que l'app tourne : il survit aux recompositions, à la rotation,
 * à une recréation de l'activité et à un aller-retour vers l'accueil (aucune sauvegarde sur disque).
 */
private object DrawingHolder {
    val strokes = mutableStateListOf<DrawStroke>()
    val colorIndex = mutableIntStateOf(0)
}

/**
 * Gribouillage : dessin au doigt, chaque trait prend la couleur suivante de
 * l'arc-en-ciel et déclenche une petite note. La poubelle efface tout (après confirmation).
 */
@Composable
fun DrawingScreen(onBack: () -> Unit) {
    val strokes = DrawingHolder.strokes
    val colorIndex = DrawingHolder.colorIndex
    // Notes pentatoniques douces jouées au début de chaque trait
    val notes = listOf(523.25, 587.33, 659.25, 783.99, 880.0)
    // Poubelle : un premier appui ne fait qu'afficher la confirmation (elle se referme seule)
    var confirmClear by remember { mutableStateOf(false) }
    LaunchedEffect(confirmClear) {
        if (confirmClear) { kotlinx.coroutines.delay(4000); confirmClear = false }
    }

    fun startStroke(offset: Offset): DrawStroke {
        confirmClear = false
        val stroke = DrawStroke(
            color = DeepRainbow[colorIndex.intValue % DeepRainbow.size],
            widthDp = Random.nextInt(6, 12).toFloat()   // 6 à 11 dp (avant : 14 à 29 pixels bruts)
        )
        stroke.add(offset)
        strokes.add(stroke)
        colorIndex.intValue++
        SoundEngine.playXylo(notes.random(), 400, 0.35f)
        return stroke
    }

    val babyMode by Settings.babyMode

    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { offset -> startStroke(offset) },
                        onDrag = { change, _ ->
                            strokes.lastOrNull()?.add(change.position)
                        }
                    )
                }
                .pointerInput(Unit) {
                    // Un simple tap pose un point
                    detectTapGestures(onTap = { offset -> startStroke(offset) })
                }
        ) {
            strokes.forEach { stroke ->
                val n = stroke.count
                val w = stroke.widthDp.dp.toPx()
                if (n == 1) {
                    drawCircle(stroke.color, w / 2, stroke.first)
                } else if (n > 1) {
                    drawPath(
                        stroke.path,
                        stroke.color,
                        style = Stroke(
                            width = w,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            BackButton(onBack = onBack)
            Row {
                if (!babyMode) {
                    IconButton(
                        onClick = {
                            if (strokes.removeLastOrNull() != null) SoundEngine.playUndo()
                        },
                        enabled = strokes.isNotEmpty()
                    ) {
                        Text(text = "↩", fontSize = 24.sp)
                    }
                }
                IconButton(onClick = {
                    // un appui n'efface plus rien : il ouvre (ou referme) la confirmation
                    if (strokes.isNotEmpty()) { confirmClear = !confirmClear }
                }) {
                    androidx.compose.foundation.Image(
                        painter = androidx.compose.ui.res.painterResource(R.drawable.ic_trash),
                        contentDescription = null,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
        // Confirmation : une pastille rouge SOUS la barre (pas au même endroit que la poubelle : un double
        // appui accidentel d'un petit doigt ne fait qu'ouvrir puis refermer). Elle disparaît seule après 4 s.
        if (confirmClear && strokes.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 64.dp, end = 12.dp)
                    .shadow(6.dp, RoundedCornerShape(22.dp), clip = false)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFFE5484D))
                    .clickableNoRipple { SoundEngine.playErase(); strokes.clear(); confirmClear = false }
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                androidx.compose.foundation.Image(
                    painter = androidx.compose.ui.res.painterResource(R.drawable.ic_trash),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = stringResource(R.string.draw_clear_confirm),
                    color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 1,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }
    }
}
