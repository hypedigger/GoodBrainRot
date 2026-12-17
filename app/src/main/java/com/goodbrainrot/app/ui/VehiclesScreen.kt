package com.goodbrainrot.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.VehicleSounds
import com.goodbrainrot.app.data.Vehicles
import com.goodbrainrot.app.ui.theme.PastelRainbow

/**
 * Imagier des véhicules : la photo du véhicule, son enregistrement (ou, à défaut, un son
 * synthétisé), puis son nom prononcé une fois le son terminé si l'option est active.
 */
@Composable
fun VehiclesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var playingKey by remember { mutableStateOf<String?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            VehicleSounds.stop()
            Tts.stop()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxWidth()) {
            BackButton(onBack = onBack)
            // dire ou non le nom après le son : réglable ici, sans passer par les options
            SayNameToggle(Modifier.align(Alignment.CenterEnd))
        }
        SoundGrid(count = Vehicles.ALL.size, aspect = 1.3f) { index, tileModifier ->
            val vehicle = Vehicles.ALL[index]
            val name = stringResource(vehicle.nameRes)
            SoundTile(
                name = name,
                color = PastelRainbow[index % PastelRainbow.size],
                playing = playingKey == vehicle.key,
                modifier = tileModifier,
                onClick = {
                    Haptics.tap(context)
                    Tts.stop()
                    playingKey = vehicle.key
                    // enregistrement réel tiré au hasard, sinon synthèse ; le nom vient APRÈS le son
                    VehicleSounds.playThen(context, vehicle.key, onMissing = { vehicle.playSound() }) {
                        if (playingKey == vehicle.key) playingKey = null
                        if (Settings.sayAnimalName.value) Tts.speak(name)
                    }
                }
            ) { visualModifier ->
                TilePhoto("vehicles", vehicle.key, name, visualModifier) { m ->
                    TileEmoji(vehicle.emoji, m)
                }
            }
        }
    }
}
