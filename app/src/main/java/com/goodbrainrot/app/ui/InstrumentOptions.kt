package com.goodbrainrot.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.ui.theme.InkColor

/*
 * Réglages d'instrument affichés SUR l'écran de l'instrument (roue dentée, hors mode bébé) :
 * de gros boutons pensés pour le pouce, et l'effet se voit tout de suite derrière le panneau.
 * Ces réglages n'existent QUE là : ils ne sont plus dans les options générales.
 */

private val OptAccent = Color(0xFFE2659A)
private val OptIdle = Color(0xFFF1ECF7)

/** Bouton d'en-tête « verre » (même pastille que le bouton retour) portant une icône. */
@Composable
internal fun GlassIconButton(iconRes: Int, description: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    GlassButton(modifier, onClick) {
        Image(painter = painterResource(iconRes), contentDescription = description, modifier = Modifier.size(25.dp))
    }
}

/** La même pastille « verre », pour une icône dessinée ([content]) plutôt qu'une image. */
@Composable
internal fun GlassButton(modifier: Modifier = Modifier, onClick: () -> Unit, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .padding(horizontal = 4.dp, vertical = 10.dp)
            .size(40.dp)
            .shadow(6.dp, shape, clip = false, ambientColor = Color(0x33000000), spotColor = Color(0x44000000))
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xB8FFFFFF), Color(0x8CFFFFFF))))
            .border(1.dp, Color(0xCCFFFFFF), shape)
            .clickableNoRipple(onClick),
        contentAlignment = Alignment.Center
    ) { content() }
}

/**
 * Voile + panneau de réglages posé en haut à droite, sous la roue dentée. À placer en dernier
 * dans le Box racine de l'écran. Toucher le voile referme.
 */
@Composable
internal fun BoxScope.InstrumentOptionsOverlay(visible: Boolean, onDismiss: () -> Unit, panel: @Composable (Modifier) -> Unit) {
    // le bouton Retour du téléphone referme d'abord le panneau
    BackHandler(enabled = visible, onBack = onDismiss)
    if (!visible) return
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x40000000))
            .clickableNoRipple(onDismiss)
    )
    Box(
        Modifier
            .align(Alignment.TopEnd)
            .padding(top = 56.dp, start = 10.dp, end = 10.dp, bottom = 10.dp)
    ) {
        panel(
            Modifier
                .widthIn(max = 360.dp)
                .verticalScroll(rememberScrollState())
                .clickableNoRipple { } // un appui sur le panneau ne le referme pas
        )
    }
}

/** Carte blanche d'un panneau de réglages, avec titre et croix de fermeture facultatifs. */
@Composable
internal fun OptPanel(
    modifier: Modifier = Modifier,
    title: String? = null,
    onClose: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier = modifier
            .shadow(14.dp, shape, clip = false)
            .clip(shape)
            .background(Color(0xFFFDFBFF))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        if (title != null || onClose != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title ?: "", color = InkColor, fontWeight = FontWeight.Bold, fontSize = 20.sp,
                    maxLines = 1, modifier = Modifier.weight(1f)
                )
                if (onClose != null) {
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFEDE7F6))
                            .clickableNoRipple(onClose),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(Modifier.size(14.dp)) {
                            val w = 2.4.dp.toPx()
                            drawLine(InkColor, Offset(0f, 0f), Offset(size.width, size.height), w, StrokeCap.Round)
                            drawLine(InkColor, Offset(size.width, 0f), Offset(0f, size.height), w, StrokeCap.Round)
                        }
                    }
                }
            }
        }
        content()
    }
}

@Composable
internal fun OptLabel(text: String) {
    Text(
        text = text.uppercase(), color = InkColor.copy(alpha = 0.62f),
        fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 1.sp, maxLines = 1
    )
}

/** Deux (ou trois) grandes tuiles à choix unique. [icon] = 0 : pas d'icône. */
@Composable
internal fun OptTile(label: String, icon: Int, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = modifier
            .height(54.dp)
            .clip(shape)
            .background(
                if (selected) Brush.verticalGradient(listOf(Color(0xFFFFC6DC), Color(0xFFFFA6C6)))
                else Brush.verticalGradient(listOf(OptIdle, OptIdle))
            )
            .border(2.5.dp, if (selected) OptAccent else Color.Transparent, shape)
            .clickableNoRipple(onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != 0) {
            Image(painterResource(icon), null, Modifier.size(26.dp))
            Spacer(Modifier.width(6.dp))
        }
        ShrinkText(text = label, maxSp = 16f, minSp = 10f, modifier = Modifier.weight(1f, fill = false))
    }
}

/** Compteur à gros boutons ronds − / +. */
@Composable
internal fun OptCounter(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        ShrinkText(
            text = label, maxSp = 17f, minSp = 11f, alignment = Alignment.CenterStart,
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp)
        )
        OptRound(plus = false, enabled = value > range.first) { onChange((value - 1).coerceIn(range)) }
        Text(
            text = "$value", color = InkColor, fontWeight = FontWeight.Bold, fontSize = 24.sp,
            modifier = Modifier.width(50.dp), textAlign = TextAlign.Center
        )
        OptRound(plus = true, enabled = value < range.last) { onChange((value + 1).coerceIn(range)) }
    }
}

@Composable
private fun OptRound(plus: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(if (enabled) OptAccent else Color(0xFFE6DFEE))
            .clickableNoRipple { if (enabled) onClick() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(18.dp)) {
            val w = 3.dp.toPx()
            drawLine(Color.White, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), w, StrokeCap.Round)
            if (plus) drawLine(Color.White, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), w, StrokeCap.Round)
        }
    }
}

/** Choix du son d'un instrument : enregistrements réels ([real]) ou son « jouet » synthétisé. */
@Composable
internal fun OptSoundChoice(real: Boolean, onChange: (Boolean) -> Unit) {
    OptLabel(stringResource(R.string.inst_opt_sound))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        OptTile(stringResource(R.string.inst_opt_sound_real), 0, real, Modifier.weight(1f)) { onChange(true) }
        OptTile(stringResource(R.string.inst_opt_sound_toy), 0, !real, Modifier.weight(1f)) { onChange(false) }
    }
}
