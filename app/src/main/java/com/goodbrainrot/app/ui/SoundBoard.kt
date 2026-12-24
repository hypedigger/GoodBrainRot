package com.goodbrainrot.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.data.loadContentImage
import com.goodbrainrot.app.ui.theme.InkColor
import kotlin.math.abs
import kotlin.math.ln
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * Briques communes aux imagiers sonores (animaux, véhicules) : une grille qui remplit
 * l'écran sans défilement, des tuiles où la photo occupe toute la place et un nom
 * qui rétrécit au lieu d'être tronqué.
 */

/**
 * Interrupteur d'en-tête des imagiers sonores : dire ou non le nom une fois le son terminé.
 * Même pastille « verre » que le bouton retour ; caché en mode bébé (comme les autres réglages).
 */
@Composable
internal fun SayNameToggle(modifier: Modifier = Modifier) {
    if (Settings.babyMode.value) return
    val on by Settings.sayAnimalName
    val shape = RoundedCornerShape(14.dp)
    val thumb by animateFloatAsState(targetValue = if (on) 1f else 0f, animationSpec = spring(stiffness = 700f), label = "sayName")
    Row(
        modifier = modifier
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .height(40.dp)
            .shadow(6.dp, shape, clip = false, ambientColor = Color(0x33000000), spotColor = Color(0x44000000))
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xB8FFFFFF), Color(0x8CFFFFFF))))
            .border(1.dp, Color(0xCCFFFFFF), shape)
            .toggleable(value = on, role = Role.Switch, onValueChange = { Settings.setSayAnimalName(it) })
            .padding(start = 12.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.listen_say_name), color = InkColor,
            fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1
        )
        Spacer(Modifier.width(9.dp))
        Canvas(Modifier.size(width = 36.dp, height = 21.dp)) {
            val r = size.height / 2f
            drawRoundRect(lerp(Color(0xFFCFC7DA), Color(0xFFE2659A), thumb), cornerRadius = CornerRadius(r, r))
            drawCircle(Color.White, r * 0.78f, Offset(r + (size.width - 2 * r) * thumb, r))
        }
    }
}

/** Texte sur une seule ligne qui rétrécit jusqu'à tenir en largeur (jamais de « … »). */
@Composable
internal fun ShrinkText(
    text: String,
    maxSp: Float,
    modifier: Modifier = Modifier,
    minSp: Float = 8f,
    color: Color = InkColor,
    weight: FontWeight = FontWeight.Bold,
    alignment: Alignment = Alignment.Center
) {
    BoxWithConstraints(modifier = modifier, contentAlignment = alignment) {
        val measurer = rememberTextMeasurer()
        // mesure avec le style RÉEL du thème (police, interlettrage) : sinon le texte mesuré est plus
        // étroit que le texte affiché et la dernière lettre est coupée (« Touches par rangé »)
        val base = androidx.compose.material3.LocalTextStyle.current
        val maxPx = constraints.maxWidth - 2
        val sp = remember(text, maxPx, maxSp, base) {
            var s = maxSp
            while (s > minSp) {
                val w = measurer.measure(
                    text, base.merge(TextStyle(fontSize = s.sp, fontWeight = weight)), maxLines = 1, softWrap = false
                ).size.width
                if (w <= maxPx) break
                s -= 0.5f
            }
            s
        }
        Text(
            text = text, style = base.merge(TextStyle(fontSize = sp.sp, fontWeight = weight)), color = color,
            maxLines = 1, softWrap = false, textAlign = TextAlign.Center
        )
    }
}

/**
 * Grille de [count] tuiles qui occupe tout l'espace disponible, sans défilement.
 * Le nombre de colonnes est choisi pour que les tuiles soient au plus près de [aspect] (largeur / hauteur).
 */
@Composable
internal fun SoundGrid(
    count: Int,
    aspect: Float,
    modifier: Modifier = Modifier,
    tile: @Composable (index: Int, modifier: Modifier) -> Unit
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        if (count <= 0) return@BoxWithConstraints
        val gap = 8.dp
        var cols = 1
        var best = Float.MAX_VALUE
        for (c in 1..8) {
            val r = (count + c - 1) / c
            val w = (maxWidth - gap * (c - 1)) / c
            val h = (maxHeight - gap * (r - 1)) / r
            if (w <= 0.dp || h <= 0.dp) continue
            // écart à la forme voulue + pénalité pour les cases vides de la dernière ligne
            val score = abs(ln((w / h).toDouble()) - ln(aspect.toDouble())).toFloat() + (c * r - count) * 0.08f
            if (score < best) {
                best = score
                cols = c
            }
        }
        val rows = (count + cols - 1) / cols
        val tileW = (maxWidth - gap * (cols - 1)) / cols
        // une tuile ne s'étire pas indéfiniment en hauteur : la grille reste alors centrée
        val tileH = minOf((maxHeight - gap * (rows - 1)) / rows, tileW / (aspect * 0.8f))
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            for (r in 0 until rows) {
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    for (c in 0 until cols) {
                        val i = r * cols + c
                        if (i < count) tile(i, Modifier.size(tileW, tileH)) else Spacer(Modifier.size(tileW, tileH))
                    }
                }
            }
        }
    }
}

/** Repli d'une tuile sans photo : un emoji centré. */
@Composable
internal fun TileEmoji(emoji: String, modifier: Modifier = Modifier, sizeSp: Int = 46) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Text(text = emoji, fontSize = sizeSp.sp)
    }
}

/**
 * Carte des imagiers sonores (animaux, véhicules), au style des quiz « Devine l'animal » : la photo remplit toute la carte (coins arrondis,
 * ombre portée), le nom est posé en bas sur un dégradé sombre. Pendant le son, la carte gonfle,
 * s'entoure d'un liseré lumineux et des ondes sonores partent du coin.
 */
@Composable
internal fun SoundPhotoCard(
    folder: String,
    key: String,
    name: String,
    color: Color,
    playing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fallback: @Composable (Modifier) -> Unit
) {
    val context = LocalContext.current
    val usePhotos = Settings.useContentPhotos.value
    // photo lue hors du fil d'affichage : une planche en montre jusqu'à dix-huit d'un coup
    val loaded by produceState<Pair<Boolean, ImageBitmap?>>(false to null, folder, key, usePhotos) {
        value = true to if (usePhotos) withContext(Dispatchers.IO) { loadContentImage(context, folder, key) } else null
    }
    val bitmap = loaded.second.takeIf { usePhotos }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = when { pressed -> 0.95f; playing -> 1.04f; else -> 1f },
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 520f), label = "soundCard"
    )
    val glow by animateFloatAsState(if (playing) 1f else 0f, tween(220), label = "soundGlow")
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
        } else if (loaded.first || !usePhotos) {
            fallback(Modifier.fillMaxSize().padding(bottom = 26.dp, top = 6.dp))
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
