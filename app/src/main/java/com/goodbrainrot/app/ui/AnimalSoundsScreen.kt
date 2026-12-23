package com.goodbrainrot.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.data.loadContentImage
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import com.goodbrainrot.app.data.AnimalSoundPlayer
import com.goodbrainrot.app.data.Animals
import com.goodbrainrot.app.data.animalsWithSound
import com.goodbrainrot.app.ui.theme.PastelRainbow

private const val GRID_SIZE = 18

/**
 * Imagier sonore des animaux. Seuls les animaux qui ont un vrai enregistrement sont proposés :
 * une tuile ne reste jamais muette. Une tuile garde son animal tant qu'on la rejoue ;
 * elle n'en change que lorsqu'on passe à une autre.
 */
@Composable
fun AnimalSoundsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val pool = remember {
        val recorded = animalsWithSound(context)
        // sans aucun enregistrement (assets retirés), on garde tout : la voix dira le nom
        Animals.ALL.filter { it.key in recorded }.ifEmpty { Animals.ALL }
    }
    val tiles = remember {
        mutableStateListOf(*pool.shuffled().take(GRID_SIZE).map { it.key }.toTypedArray())
    }
    var lastIndex by remember { mutableIntStateOf(-1) }
    var playingIndex by remember { mutableStateOf<Int?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            AnimalSoundPlayer.stop()
            Tts.stop()
        }
    }

    PaperScenery(MenuTheme.LISTEN) { Column(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxWidth()) {
            BackButton(onBack = onBack)
            // dire ou non le nom après le son : réglable ici, sans passer par les options
            SayNameToggle(Modifier.align(Alignment.CenterEnd))
        }
        SoundGrid(count = tiles.size, aspect = 0.86f) { index, tileModifier ->
            val animal = Animals.byKey(tiles[index]) ?: return@SoundGrid
            val name = stringResource(animal.nameRes)
            SoundPhotoCard(
                folder = "animals",
                key = animal.key,
                name = name,
                color = PastelRainbow[index % PastelRainbow.size],
                playing = playingIndex == index,
                modifier = tileModifier,
                onClick = {
                    Haptics.tap(context)
                    // la tuile qu'on vient de quitter reçoit un nouvel animal (jamais celle qu'on écoute)
                    val previous = lastIndex
                    if (previous >= 0 && previous != index) {
                        val candidates = pool.filter { it.key !in tiles }
                        if (candidates.isNotEmpty()) tiles[previous] = candidates.random().key
                    }
                    lastIndex = index
                    playingIndex = index
                    AnimalSoundPlayer.play(context, animal, Settings.sayAnimalName.value) {
                        if (playingIndex == index) playingIndex = null
                    }
                }
            ) { m ->
                AnimalVisual(animal = animal, modifier = m, emojiSize = 44)
            }
        }
    } }
}

