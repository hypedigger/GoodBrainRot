package com.goodbrainrot.app.ui.film

import android.os.Handler
import android.os.Looper
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.GameMusic
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.ui.DarkEdges
import com.goodbrainrot.app.ui.KeepFullFrameRate
import com.goodbrainrot.app.ui.PaperTitle
import com.goodbrainrot.app.ui.QuizInk
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.clay.ToySurface
import com.goodbrainrot.app.ui.mascot.Mascot
import com.goodbrainrot.app.ui.mascot.Thrift
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.unbleed
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Le film d'ouverture : une vingtaine de secondes, une seule fois, à la toute première ouverture de l'appli (et à la
 * demande dans l'espace parents). Un doigt n'importe où, ou le bouton retour, et l'on passe à la suite.
 */
@Composable
fun FilmScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val left = remember { AtomicBoolean(false) }
    val leave = { if (left.compareAndSet(false, true)) onDone() }
    val mascot = remember { Mascot().apply { enter() } }
    val scene = remember { FilmScene(mascot).apply { strain = { Thrift.level } } }
    var title by remember { mutableStateOf(false) }
    KeepFullFrameRate(); DarkEdges(); BackHandler { leave() }

    val main = remember { Handler(Looper.getMainLooper()) }
    DisposableEffect(scene) {
        scene.onCue = { c -> main.post { if (!left.get()) when (c) {
            FilmScene.Cue.START -> GameMusic.playRes(context, R.raw.vv_m_tropic)
            FilmScene.Cue.WAVE -> SoundEngine.playChime()
            FilmScene.Cue.IGNITE -> Sfx.play("vv_accel", 0.45f, 1.1f)
            FilmScene.Cue.TAKE_OFF -> SoundEngine.playTurbo()
            FilmScene.Cue.CLOUD -> SoundEngine.playWhoosh()
            FilmScene.Cue.COIN -> Sfx.play("vv_pick1", 0.35f, 1.15f)
            FilmScene.Cue.ARENA -> Sfx.play("vv_applause", 0.8f)
            FilmScene.Cue.BOOK -> SoundEngine.playMagic()
            FilmScene.Cue.OUT -> SoundEngine.playSplash()
            FilmScene.Cue.LAND -> SoundEngine.playLand()
            FilmScene.Cue.HELLO -> { title = true; SoundEngine.playVvFanfare() }
            FilmScene.Cue.END -> leave()
            else -> Unit
        } } }
        onDispose { scene.onCue = {}; main.removeCallbacksAndMessages(null); GameMusic.stop() }
    }
    LaunchedEffect(Unit) { Settings.filmSeen(); GameMusic.preload(context, R.raw.vv_m_tropic); Sfx.prefer("vv_") }

    val label = stringResource(R.string.film_skip)
    Box(
        Modifier.bleed().fillMaxSize().background(Color(0xFFDDF1FF))
            .clickable(remember { MutableInteractionSource() }, null, onClickLabel = label) { leave() }
            .semantics { contentDescription = label }
    ) {
        ToySurface(scene, Modifier.fillMaxSize())
        BoxWithConstraints(Modifier.fillMaxSize().unbleed().clearAndSetSemantics { }) {
            val big = minOf(maxWidth, maxHeight) >= 600.dp
            val land = maxWidth > maxHeight
            if (title) {
                val pop = remember { Animatable(0.2f) }; LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow)) }
                PaperTitle("GoodBrainRot", Modifier.align(Alignment.TopCenter).padding(horizontal = 12.dp).padding(top = if (land) 0.dp else maxHeight * 0.05f).fillMaxWidth().height(if (big) 104.dp else if (land) 60.dp else 76.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value })
            }
            Row(
                Modifier.align(Alignment.BottomEnd).padding(12.dp).menuGlass(22.dp).heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = QuizInk, maxLines = 1)
                Canvas(Modifier.size(15.dp)) {
                    val p = Path().apply { moveTo(size.width * 0.08f, size.height * 0.12f); lineTo(size.width * 0.62f, size.height / 2f); lineTo(size.width * 0.08f, size.height * 0.88f); close() }
                    drawPath(p, QuizInk); drawPath(p, QuizInk, style = Stroke(2.dp.toPx(), join = StrokeJoin.Round)); drawLine(QuizInk, Offset(size.width * 0.90f, size.height * 0.10f), Offset(size.width * 0.90f, size.height * 0.90f), 3.dp.toPx(), StrokeCap.Round)
                }
            }
        }
    }
}
