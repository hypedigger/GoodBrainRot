package com.goodbrainrot.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.goodbrainrot.app.R
import com.goodbrainrot.app.data.AnimalSoundPlayer
import com.goodbrainrot.app.audio.AudioGuard
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.findActivity
import com.goodbrainrot.app.ui.theme.InkColor

// ===========================================================================
// LA PAUSE, la même dans tous les jeux : le geste « retour », le bouton retour, ou l'appli qui passe en arrière-plan
// l'ouvrent ; le temps du jeu, la musique et les sons s'arrêtent (FramePacer, AudioGuard), rien ne bouge derrière.
// Une feuille de papier découpée, à la couleur de chaque jeu : continuer, recommencer, quitter, et le son.
//
// Dans un jeu :  val pause = rememberGamePause(playing = <une partie est en cours>)
//                BackButton(onBack = pause::show)
//                GamePauseMenu(pause, <couleur>, onRestart = ..., onQuit = ...)     // en dernier, par-dessus tout
// ===========================================================================

/** Son des jeux, coupé depuis le menu pause : vaut pour tous les jeux qui ont ce menu, jusqu'à la fermeture de l'appli. */
private object GameSound {
    var off by mutableStateOf(false)
        private set
    private var screens = 0                  // écrans de jeu affichés (la course à deux est un écran dans l'écran)

    fun toggle() { off = !off; apply() }
    fun enter() { screens++; apply() }
    fun leave() { screens--; apply() }
    private fun apply() { AudioGuard.gameMuted = off && screens > 0 }
}

@Stable
internal class GamePause {
    var open by mutableStateOf(false)
        private set
    internal var playing = false
    /** On vient de toucher Quitter : l'écran s'en va, la pause ne se rouvre plus. */
    internal var leaving = false

    /** Ouvre la pause (sans effet hors d'une partie). */
    fun show() {
        if (!playing || open || leaving) return
        open = true
        FramePacer.holdTime(true); AudioGuard.gamePaused = true
        Tts.stop(); AnimalSoundPlayer.stop()      // (une phrase ou un cri en cours se taisent aussi)
    }

    /** Referme : le temps et le son repartent tout de suite (avant ce que fait le bouton touché). */
    fun close() {
        if (!open) return
        open = false
        FramePacer.holdTime(false); AudioGuard.gamePaused = false
    }
}

/** La pause d'un écran de jeu. [playing] : une partie est en cours (ailleurs, « retour » garde son rôle). */
@Composable
internal fun rememberGamePause(playing: Boolean): GamePause {
    val pause = remember { GamePause() }
    pause.playing = playing
    if (!playing) LaunchedEffect(Unit) { pause.close(); pause.leaving = false }
    DisposableEffect(Unit) {
        GameSound.enter()
        onDispose { pause.close(); GameSound.leave() }
    }
    // l'appli passe en arrière-plan (cycle de vie de l'ACTIVITÉ : celui d'un écran s'arrête aussi quand on le quitte)
    val activity = LocalContext.current.findActivity() as? LifecycleOwner
    DisposableEffect(activity) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) pause.show() }
        activity?.lifecycle?.addObserver(obs)
        onDispose { activity?.lifecycle?.removeObserver(obs) }
    }
    // un premier « retour » ouvre la pause, le suivant la referme : on ne quitte jamais une partie sans le bouton Quitter
    BackHandler(enabled = playing) { if (pause.open) pause.close() else pause.show() }
    return pause
}

private val PauseFont = FontFamily(Font(R.font.rubik_bold, FontWeight.Bold), Font(R.font.rubik_black, FontWeight.Black))
private val Paper = Color(0xFFFFFAF0)
private const val SHEET_W = 300f
private const val SHEET_H = 262f

/**
 * Le menu, posé par-dessus le jeu. [tint] = couleur du jeu (assez foncée pour un texte blanc). [faceToFace] : deux
 * joueurs de part et d'autre du téléphone, chacun a le sien à l'endroit.
 */
@Composable
internal fun GamePauseMenu(pause: GamePause, tint: Color, onRestart: () -> Unit, onQuit: () -> Unit, faceToFace: Boolean = false) {
    if (!pause.open) return
    val restart by rememberUpdatedState(onRestart); val quit by rememberUpdatedState(onQuit)
    Box(
        Modifier.bleed().fillMaxSize().background(lerp(tint, Color.Black, 0.72f).copy(alpha = 0.66f))
            // le jeu dessous ne reçoit plus aucun toucher
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }
    ) {
        val sheet: @Composable (Modifier) -> Unit = { m ->
            BoxWithConstraints(m, contentAlignment = Alignment.Center) {
                // la feuille entière suit la place disponible : jamais coupée sur un petit téléphone couché, plus grande sur tablette
                val k = minOf(maxWidth.value / (SHEET_W + 24f), maxHeight.value / (SHEET_H + 16f), 1.55f)
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density * k, 1f)) {
                    PauseSheet(tint, onResume = { pause.close() }, onRestart = { pause.close(); restart() }, onQuit = { pause.leaving = true; pause.close(); quit() })
                }
            }
        }
        if (faceToFace) Column(Modifier.fillMaxSize().unbleed()) {
            sheet(Modifier.weight(1f).fillMaxWidth().graphicsLayer { rotationZ = 180f })
            sheet(Modifier.weight(1f).fillMaxWidth())
        } else sheet(Modifier.fillMaxSize().unbleed())
    }
}

@Composable
private fun PauseSheet(tint: Color, onResume: () -> Unit, onRestart: () -> Unit, onQuit: () -> Unit) {
    Column(
        Modifier.size(SHEET_W.dp, SHEET_H.dp).quizPaper(seed = 11, radius = 30.dp, color = Paper, lift = 10.dp).padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.fillMaxWidth().height(52.dp)) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.pause_title), color = InkColor, fontFamily = PauseFont, fontWeight = FontWeight.Black, fontSize = 27.sp, lineHeight = 30.sp, maxLines = 1,
                    modifier = Modifier.semantics { heading() })
                Canvas(Modifier.size(104.dp, 9.dp)) { crayonLine(tint) }
            }
            SoundToggle(tint, Modifier.align(Alignment.CenterEnd))
        }
        PauseButton(stringResource(R.string.pause_resume), tint, Color.White, Modifier.fillMaxWidth().height(70.dp), seed = 3, onResume) { playIcon(it) }
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val soft = lerp(tint, Color.White, 0.84f); val dark = lerp(tint, Color.Black, 0.25f)
            PauseButton(stringResource(R.string.pause_restart), soft, dark, Modifier.weight(1f).fillMaxSize(), seed = 5, onRestart, tall = true) { againIcon(it) }
            PauseButton(stringResource(R.string.pause_quit), soft, dark, Modifier.weight(1f).fillMaxSize(), seed = 8, onQuit, tall = true) { doorIcon(it) }
        }
    }
}

/** Un morceau de papier de couleur, son dessin et son mot. [tall] : le dessin au-dessus du mot. */
@Composable
private fun PauseButton(label: String, paper: Color, ink: Color, modifier: Modifier, seed: Int, onClick: () -> Unit, tall: Boolean = false, icon: DrawScope.(Color) -> Unit) {
    // (le temps est arrêté : l'appui se voit d'un coup, sans animation)
    val touch = remember { MutableInteractionSource() }
    val down by touch.collectIsPressedAsState()
    Box(
        modifier.graphicsLayer { val s = if (down) 0.95f else 1f; scaleX = s; scaleY = s }
            .quizPaper(seed, 20.dp, paper, lift = if (down) 1.dp else 4.dp)
            .clickable(touch, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        val text: @Composable () -> Unit = {
            Text(label, color = ink, fontFamily = PauseFont, fontWeight = FontWeight.Bold, fontSize = if (tall) 15.sp else 22.sp, lineHeight = if (tall) 17.sp else 25.sp,
                textAlign = TextAlign.Center, maxLines = if (tall) 2 else 1)
        }
        if (tall) Column(Modifier.padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Canvas(Modifier.size(27.dp)) { icon(ink) }
            text()
        } else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Canvas(Modifier.size(30.dp)) { icon(ink) }
            text()
        }
    }
}

@Composable
private fun SoundToggle(tint: Color, modifier: Modifier) {
    val off = GameSound.off
    val label = stringResource(if (off) R.string.pause_sound_off else R.string.pause_sound_on)
    val ink = if (off) Color(0xFF7A7285) else lerp(tint, Color.Black, 0.25f)
    Box(
        modifier.size(48.dp).quizPaper(seed = 6, radius = 17.dp, color = if (off) Color(0xFFE9E4DC) else lerp(tint, Color.White, 0.84f), lift = 3.dp)
            .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Switch) { GameSound.toggle() }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) { Canvas(Modifier.size(28.dp)) { speakerIcon(ink, off) } }
}

// ------------------------------------------------------------------ petits dessins (au feutre, bouts ronds)

private fun DrawScope.crayonLine(c: Color) {
    val w = size.width; val h = size.height
    val p = Path().apply { moveTo(w * 0.02f, h * 0.55f); cubicTo(w * 0.3f, h * 0.05f, w * 0.55f, h * 0.95f, w * 0.98f, h * 0.35f) }
    drawPath(p, c, style = Stroke(h * 0.46f, cap = StrokeCap.Round))
}

private fun DrawScope.playIcon(c: Color) {
    val w = size.width; val h = size.height
    val p = Path().apply { moveTo(w * 0.27f, h * 0.17f); lineTo(w * 0.83f, h * 0.5f); lineTo(w * 0.27f, h * 0.83f); close() }
    drawPath(p, c); drawPath(p, c, style = Stroke(w * 0.16f, join = StrokeJoin.Round))
}

/** Flèche qui fait le tour : la boucle s'ouvre en haut à droite, la pointe au bout, dans le sens des aiguilles. */
private fun DrawScope.againIcon(c: Color) {
    val w = size.width; val r = w * 0.37f; val sw = w * 0.13f
    drawArc(c, -5f, 265f, false, Offset(center.x - r, center.y - r), Size(2 * r, 2 * r), style = Stroke(sw, cap = StrokeCap.Round))
    val y = center.y - r; val x = center.x + w * 0.02f; val a = w * 0.17f
    val p = Path().apply { moveTo(x, y - a); lineTo(x + a * 1.45f, y); lineTo(x, y + a); close() }
    drawPath(p, c); drawPath(p, c, style = Stroke(sw * 0.5f, join = StrokeJoin.Round))
}

/** Une porte et la flèche qui en sort. */
private fun DrawScope.doorIcon(c: Color) {
    val w = size.width; val h = size.height; val s = Stroke(w * 0.12f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    drawPath(Path().apply { moveTo(w * 0.52f, h * 0.12f); lineTo(w * 0.14f, h * 0.12f); lineTo(w * 0.14f, h * 0.88f); lineTo(w * 0.52f, h * 0.88f) }, c, style = s)
    drawPath(Path().apply { moveTo(w * 0.42f, h * 0.5f); lineTo(w * 0.92f, h * 0.5f); moveTo(w * 0.71f, h * 0.29f); lineTo(w * 0.92f, h * 0.5f); lineTo(w * 0.71f, h * 0.71f) }, c, style = s)
}

private fun DrawScope.speakerIcon(c: Color, off: Boolean) {
    val w = size.width; val h = size.height; val s = Stroke(w * 0.10f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val p = Path().apply {
        moveTo(w * 0.08f, h * 0.37f); lineTo(w * 0.24f, h * 0.37f); lineTo(w * 0.47f, h * 0.16f); lineTo(w * 0.47f, h * 0.84f); lineTo(w * 0.24f, h * 0.63f); lineTo(w * 0.08f, h * 0.63f); close()
    }
    drawPath(p, c); drawPath(p, c, style = Stroke(w * 0.08f, join = StrokeJoin.Round))
    if (off) {
        drawLine(c, Offset(w * 0.66f, h * 0.37f), Offset(w * 0.92f, h * 0.63f), s.width, StrokeCap.Round)
        drawLine(c, Offset(w * 0.92f, h * 0.37f), Offset(w * 0.66f, h * 0.63f), s.width, StrokeCap.Round)
    } else for (k in 1..2) {
        val r = w * (0.02f + 0.17f * k)
        drawArc(c, -48f, 96f, false, Offset(w * 0.52f - r, h * 0.5f - r), Size(2 * r, 2 * r), style = s)
    }
}
