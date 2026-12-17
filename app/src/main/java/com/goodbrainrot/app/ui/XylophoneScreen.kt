package com.goodbrainrot.app.ui

import com.goodbrainrot.app.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.Instruments
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.ui.theme.PastelRainbow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * À poser dans chaque écran d'instrument : coupe toutes les notes en cours
 * ([SoundEngine.stopAll] : synthèse + échantillons) quand l'écran est quitté ou que l'app
 * passe en arrière-plan. Sans ça, les échantillons (jusqu'à 18 s) continuaient de sonner
 * après « Accueil » ou après le retour au menu. [onStop] : pour annuler ses propres sons
 * différés (écho…).
 */
@Composable
fun StopInstrumentSoundsOnLeave(onStop: () -> Unit = {}) {
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    val currentOnStop by rememberUpdatedState(onStop)
    DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_PAUSE || e == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                currentOnStop()
                SoundEngine.stopAll()
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose {
            owner.lifecycle.removeObserver(obs)
            currentOnStop()
            SoundEngine.stopAll()
        }
    }
}

/**
 * Xylophone : 8 lames colorées (Do5→Do6). On tape une lame ou on **glisse** le
 * doigt d'une lame à l'autre (glissando), multi-touch. Timbre métallique
 * synthétisé, ou échantillon réaliste si disponible.
 */
@Composable
fun XylophoneScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val frequencies = remember { SoundEngine.whiteKeyFrequencies(15).drop(7) } // Do5→Do6
    val count = frequencies.size
    val pressed = remember { mutableStateOf(emptySet<Int>()) }

    // Les échantillons sont chargés AVANT d'autoriser le jeu : sinon les premières lames sortaient
    // en synthèse, puis le timbre changeait d'un coup une fois le décodage terminé.
    val samplesReady = remember { mutableStateOf(Instruments.xylophone.isReady) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { Instruments.xylophone.preload(context) }
        var waited = 0
        while (!Instruments.xylophone.isReady && waited < 4000) {   // borné : au pire on joue quand même
            delay(40)
            waited += 40
        }
        samplesReady.value = true
    }
    val loading = Settings.realisticInstruments.value && !samplesReady.value

    StopInstrumentSoundsOnLeave()

    fun strike(freq: Double) {
        if (!(Settings.realisticInstruments.value && Instruments.xylophone.play(freq))) {
            SoundEngine.playXylo(freq)
        }
    }

    val babyMode by Settings.babyMode
    var showOptions by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(end = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BackButton(onBack = { SoundEngine.stopAll(); onBack() })
                if (!babyMode) {
                    GlassIconButton(R.drawable.ic_gear, stringResource(R.string.inst_opt_settings)) { showOptions = !showOptions }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                    .pointerInput(count) {
                        awaitPointerEventScope {
                            val pointerToBar = HashMap<PointerId, Int>()
                            fun barAt(y: Float): Int =
                                (y / size.height * count).toInt().coerceIn(0, count - 1)
                            while (true) {
                                val event = awaitPointerEvent()
                                // échantillons pas encore prêts : on attend (voir samplesReady)
                                if (Settings.realisticInstruments.value && !samplesReady.value) continue
                                for (change in event.changes) {
                                    if (change.pressed) {
                                        val b = barAt(change.position.y)
                                        if (pointerToBar[change.id] != b) {
                                            pointerToBar[change.id] = b
                                            strike(frequencies[b])
                                            Haptics.tap(context)
                                        }
                                    } else {
                                        pointerToBar.remove(change.id)
                                    }
                                }
                                pressed.value = pointerToBar.values.toSet()
                            }
                        }
                    }
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = if (loading) 0.4f else 1f },
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    frequencies.forEachIndexed { index, _ ->
                        val widthFraction = 1f - index * 0.055f
                        val isOn = index in pressed.value
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(widthFraction)
                                .weight(1f)
                                .graphicsLayer {
                                    scaleX = if (isOn) 0.97f else 1f
                                    scaleY = if (isOn) 0.9f else 1f
                                }
                                .clip(RoundedCornerShape(16.dp))
                                .background(PastelRainbow[index % PastelRainbow.size])
                        )
                    }
                }
                if (loading) {
                    // court état de chargement des échantillons : lames estompées et inactives
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }
        }
        // réglages sur l'écran (hors mode bébé) : son réel ou jouet
        InstrumentOptionsOverlay(visible = showOptions && !babyMode, onDismiss = { showOptions = false }) { m ->
            OptPanel(modifier = m, title = stringResource(R.string.activity_xylophone), onClose = { showOptions = false }) {
                OptSoundChoice()
            }
        }
    }
}
