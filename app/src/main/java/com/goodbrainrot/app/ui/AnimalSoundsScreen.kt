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

    Column(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxWidth()) {
            BackButton(onBack = onBack)
            // dire ou non le nom après le son : réglable ici, sans passer par les options
            SayNameToggle(Modifier.align(Alignment.CenterEnd))
        }
        SoundGrid(count = tiles.size, aspect = 0.86f) { index, tileModifier ->
            val animal = Animals.byKey(tiles[index]) ?: return@SoundGrid
            val name = stringResource(animal.nameRes)
            AnimalSoundCard(
                animal = animal,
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
            )
        }
    }
}

/**
 * Carte d'animal au style des quiz « Devine l'animal » : la photo remplit toute la carte (coins arrondis,
 * ombre portée), le nom est posé en bas sur un dégradé sombre. Pendant le son, la carte gonfle,
 * s'entoure d'un liseré lumineux et des ondes sonores partent du coin.
 */
@Composable
private fun AnimalSoundCard(
    animal: com.goodbrainrot.app.data.Animal,
    name: String,
    color: Color,
    playing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val usePhotos = Settings.useContentPhotos.value
    val bitmap = remember(animal.key, usePhotos) { if (usePhotos) loadContentImage(context, "animals", animal.key) else null }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = when { pressed -> 0.95f; playing -> 1.04f; else -> 1f },
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 520f), label = "animalCard"
    )
    val glow by animateFloatAsState(if (playing) 1f else 0f, tween(220), label = "animalGlow")
    val waves = rememberInfiniteTransition(label = "waves")
    val wave by waves.animateFloat(0f, 1f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "wave")
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .shadow(6.dp + 6.dp * glow, shape, clip = false)
            .clip(shape)
            .background(lerp(color, Color.White, 0.35f))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
    ) {
        if (bitmap != null) {
            FramedPhoto(bitmap, name, Modifier.fillMaxSize(), ContentScale.Crop)
        } else {
            AnimalVisual(animal = animal, modifier = Modifier.fillMaxSize().padding(bottom = 26.dp, top = 6.dp), emojiSize = 44)
        }
        // nom en bas, blanc sur un dégradé sombre : lisible sur toutes les photos
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x993A1D5C), Color(0xCC2A1440))))
                .padding(start = 6.dp, end = 6.dp, top = 16.dp, bottom = 6.dp)
        ) {
            ShrinkText(
                text = name, maxSp = 16f, color = Color.White, weight = FontWeight.ExtraBold,
                modifier = Modifier.fillMaxWidth()
            )
        }
        // pendant le son : liseré lumineux + ondes sonores dans le coin haut-droit
        if (glow > 0.01f) {
            Canvas(Modifier.matchParentSize()) {
                val sw = 4.dp.toPx()
                drawRoundRect(
                    Color.White.copy(alpha = glow), topLeft = Offset(sw / 2, sw / 2),
                    size = Size(size.width - sw, size.height - sw),
                    cornerRadius = CornerRadius(20.dp.toPx() - sw / 2), style = Stroke(sw)
                )
                // pastille haut-parleur dont les ondes s'allument l'une après l'autre
                val u = 1.dp.toPx()
                val c = Offset(size.width - 22f * u, 22f * u)
                drawCircle(Color(0xCC2A1440).copy(alpha = 0.8f * glow), 16f * u, c)
                val w = Color.White.copy(alpha = glow)
                val sx = c.x - 3f * u
                drawRect(w, topLeft = Offset(sx - 6f * u, c.y - 3.5f * u), size = Size(4f * u, 7f * u))
                drawPath(Path().apply {
                    moveTo(sx - 2.5f * u, c.y - 3.5f * u); lineTo(sx + 3f * u, c.y - 8f * u)
                    lineTo(sx + 3f * u, c.y + 8f * u); lineTo(sx - 2.5f * u, c.y + 3.5f * u); close()
                }, w)
                for (k in 0..1) {
                    val r = (5f + 5f * k) * u
                    val on = ((wave * 2f - k).let { if (it < 0f) it + 2f else it } % 2f).let { 1f - (it / 2f) }
                    drawArc(
                        Color.White.copy(alpha = glow * (0.35f + 0.65f * on)),
                        startAngle = -50f, sweepAngle = 100f, useCenter = false,
                        topLeft = Offset(sx + 3f * u - r, c.y - r), size = Size(r * 2, r * 2),
                        style = Stroke(2.2f * u, cap = StrokeCap.Round)
                    )
                }
            }
        }
    }
}
