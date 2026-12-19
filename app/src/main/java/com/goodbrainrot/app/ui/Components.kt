package com.goodbrainrot.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.data.Animal
import com.goodbrainrot.app.data.ContentCategory
import com.goodbrainrot.app.data.ContentItem
import com.goodbrainrot.app.data.loadAnimalImage
import com.goodbrainrot.app.data.loadContentImage

/** Résout une icône IA dessinée « ic_<clé> » (0 si absente). */
fun contentIconRes(context: android.content.Context, key: String): Int =
    context.resources.getIdentifier("ic_$key", "drawable", context.packageName)

/** Avatar de profil : les emoji stockés en base sont rendus avec l'icône IA correspondante. */
private val AVATAR_ICONS = mapOf(
    "🐣" to "ic_chick", "🦊" to "ic_fox", "🐱" to "ic_cat", "🐯" to "ic_tiger",
    "🐰" to "ic_rabbit", "🐻" to "ic_bear", "🦁" to "ic_lion", "🐸" to "ic_frog",
    "🐵" to "ic_monkey", "🐧" to "ic_penguin", "🦄" to "ic_unicorn", "🐨" to "ic_koala"
)

@Composable
fun AvatarIcon(avatar: String, size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val res = remember(avatar) {
        AVATAR_ICONS[avatar]?.let {
            context.resources.getIdentifier(it, "drawable", context.packageName)
        } ?: 0
    }
    if (res != 0) {
        Image(
            painter = painterResource(res),
            contentDescription = null,
            modifier = modifier.then(Modifier.size(size)),
            contentScale = ContentScale.Fit
        )
    } else {
        Text(text = avatar, fontSize = (size.value * 0.72f).sp, modifier = modifier)
    }
}

/**
 * Visuel d'un animal : photo depuis les assets si disponible,
 * sinon icône IA « mignonne » (ic_<clé>), sinon fallback emoji.
 */
@Composable
fun AnimalVisual(animal: Animal, modifier: Modifier = Modifier, emojiSize: Int = 52, photoScale: ContentScale = ContentScale.Fit) {
    val context = LocalContext.current
    val usePhotos = Settings.useContentPhotos.value
    val bitmap = remember(animal.key, usePhotos) { if (usePhotos) loadAnimalImage(context, animal.key) else null }
    val iconId = remember(animal.key) { contentIconRes(context, animal.key) }
    when {
        bitmap != null -> FramedPhoto(bitmap, stringResource(animal.nameRes), modifier, photoScale)
        iconId != 0 -> Image(
            painter = painterResource(iconId),
            contentDescription = stringResource(animal.nameRes),
            modifier = modifier,
            contentScale = ContentScale.Fit
        )
        else -> Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(text = animal.emoji, fontSize = emojiSize.sp)
        }
    }
}

/**
 * Visuel d'un item de contenu (animal/véhicule/dino/fleur) : image d'asset si présente,
 * sinon dessin vectoriel, sinon emoji, sinon le nom en texte.
 * Les fleurs n'ont ni dessin ni emoji : toujours en photo, même quand l'option « photos » est coupée
 * (sinon la case afficherait le nom, c'est-à-dire la réponse).
 */
@Composable
fun ContentVisual(item: ContentItem, modifier: Modifier = Modifier, emojiSize: Int = 56, photoScale: ContentScale = ContentScale.Fit) {
    val context = LocalContext.current
    val usePhotos = Settings.useContentPhotos.value || item.folder == ContentCategory.FLOWER.folder
    val bitmap = remember(item.key, item.folder, usePhotos) {
        if (usePhotos) loadContentImage(context, item.folder, item.key) else null
    }
    val drawableId = remember(item.key) { item.drawableRes(context) }
    val iconId = remember(item.key) { contentIconRes(context, item.key) }
    when {
        // dinosaures : des illustrations cadrées au plus juste (cou, queue) → toujours entières
        bitmap != null -> FramedPhoto(bitmap, item.displayName(context), modifier, photoScale, whole = item.folder == "dinos")
        drawableId != 0 -> Image(
            painter = painterResource(drawableId),
            contentDescription = item.displayName(context),
            modifier = modifier,
            contentScale = ContentScale.Fit
        )
        iconId != 0 -> Image(
            painter = painterResource(iconId),
            contentDescription = item.displayName(context),
            modifier = modifier,
            contentScale = ContentScale.Fit
        )
        item.emoji != null -> Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(text = item.emoji, fontSize = emojiSize.sp)
        }
        else -> Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(
                text = item.displayName(context),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(4.dp)
            )
        }
    }
}

/** Sélecteur numérique simple « − valeur + ». */
@Composable
fun Stepper(label: String, value: Int, range: IntRange, step: Int = 1, onChange: (Int) -> Unit) {
    Column(modifier = Modifier.padding(vertical = 12.dp)) {
        Text(text = label, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier.padding(top = 8.dp)
        ) {
            FilledTonalButton(
                onClick = { onChange((value - step).coerceIn(range)) },
                enabled = value > range.first
            ) {
                Text(text = "−", fontSize = 24.sp)
            }
            Text(text = "$value", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
            FilledTonalButton(
                onClick = { onChange((value + step).coerceIn(range)) },
                enabled = value < range.last
            ) {
                Text(text = "+", fontSize = 24.sp)
            }
        }
    }
}

/** Au-delà de ce rapport largeur/hauteur, remplir la case couperait trop du sujet : la photo est montrée entière. */
private const val MAX_CROP = 1.55f

private class PhotoFrame(val cutout: Boolean, val soft: ImageBitmap?)

/** Version minuscule de la photo : étirée sur toute la case, elle donne un fond flou aux mêmes couleurs. */
private fun photoFrame(bitmap: ImageBitmap): PhotoFrame {
    if (hasWhiteCorners(bitmap)) return PhotoFrame(true, null)
    val soft = try {
        val src = bitmap.asAndroidBitmap()
        val k = 20f / maxOf(src.width, src.height)
        val mid = android.graphics.Bitmap.createScaledBitmap(src, (src.width * k * 4).toInt().coerceAtLeast(4), (src.height * k * 4).toInt().coerceAtLeast(4), true)
        android.graphics.Bitmap.createScaledBitmap(mid, (src.width * k).toInt().coerceAtLeast(2), (src.height * k).toInt().coerceAtLeast(2), true).asImageBitmap()
    } catch (_: Exception) {
        null
    }
    return PhotoFrame(false, soft)
}

/**
 * Photo dans une case. Avec [wanted] = Crop (les cases des quiz), la case est toujours entièrement remplie,
 * sans bande de couleur :
 *  - photo proche du carré → elle remplit la case (léger recadrage) ;
 *  - photo très large ou très haute, ou [whole] → montrée entière sur un fond flou tiré de la photo elle-même ;
 *  - sujet détouré sur fond blanc → montré entier sur une case blanche (il touche souvent le bord de l'image).
 */
@Composable
internal fun FramedPhoto(bitmap: ImageBitmap, description: String, modifier: Modifier, wanted: ContentScale, whole: Boolean = false) {
    if (wanted != ContentScale.Crop || bitmap.width < 8 || bitmap.height < 8) {
        Image(bitmap = bitmap, contentDescription = description, modifier = modifier, contentScale = wanted)
        return
    }
    val frame = remember(bitmap) { photoFrame(bitmap) }
    Canvas(modifier = modifier.semantics { contentDescription = description; role = Role.Image }) {
        val iw = bitmap.width.toFloat()
        val ih = bitmap.height.toFloat()
        val fit = minOf(size.width / iw, size.height / ih)
        val fill = maxOf(size.width / iw, size.height / ih)
        val fills = !whole && !frame.cutout && fill / fit <= MAX_CROP
        // photo entière : un léger zoom réduit les marges (sauf [whole] et sujets détourés, jamais rognés)
        val s = if (fills) fill else if (whole || frame.cutout) fit else fit * 1.16f
        val dw = iw * s
        val dh = ih * s
        val left = (size.width - dw) / 2f
        // une photo en hauteur recadrée garde plutôt son haut : la tête de l'animal
        val top = (size.height - dh) * (if (fills) 0.325f else 0.5f)
        val soft = frame.soft
        clipRect {
            if (!fills) {
                if (soft == null) {
                    drawRect(Color.White)
                } else {
                    // fond : la photo en tout petit, agrandie au-delà de la case → un flou aux mêmes couleurs
                    val bs = maxOf(size.width / soft.width, size.height / soft.height) * 1.25f
                    val bw = soft.width * bs
                    val bh = soft.height * bs
                    drawImage(
                        image = soft,
                        dstOffset = IntOffset(((size.width - bw) / 2f).toInt(), ((size.height - bh) / 2f).toInt()),
                        dstSize = IntSize(bw.toInt(), bh.toInt()),
                        filterQuality = FilterQuality.High
                    )
                    drawRect(Color(0xFF1A1426), alpha = 0.10f)
                }
            }
            drawIntoCanvas { canvas ->
                val feather = !fills && soft != null
                if (feather) canvas.saveLayer(Rect(0f, 0f, size.width, size.height), Paint())
                drawImage(
                    image = bitmap,
                    dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                    dstSize = IntSize(dw.roundToInt(), dh.roundToInt()),
                    filterQuality = FilterQuality.Medium
                )
                if (feather) {
                    // les bords de la photo se fondent dans le flou : pas de bande ni de couture visibles
                    val clear = Color.Transparent
                    val solid = Color.Black
                    if (dw < size.width - 1f) {
                        val f = dw * 0.16f
                        drawRect(
                            Brush.horizontalGradient(
                                0f to clear, (left / size.width) to clear, ((left + f) / size.width) to solid,
                                ((left + dw - f) / size.width) to solid, ((left + dw) / size.width) to clear, 1f to clear
                            ),
                            blendMode = BlendMode.DstIn
                        )
                    }
                    if (dh < size.height - 1f) {
                        val f = dh * 0.16f
                        drawRect(
                            Brush.verticalGradient(
                                0f to clear, (top / size.height) to clear, ((top + f) / size.height) to solid,
                                ((top + dh - f) / size.height) to solid, ((top + dh) / size.height) to clear, 1f to clear
                            ),
                            blendMode = BlendMode.DstIn
                        )
                    }
                    canvas.restore()
                }
            }
        }
    }
}

private fun hasWhiteCorners(bitmap: ImageBitmap): Boolean = try {
    val bmp = bitmap.asAndroidBitmap()
    val w = bmp.width
    val h = bmp.height
    listOf(2 to 2, w - 3 to 2, 2 to h - 3, w - 3 to h - 3).all { (x, y) ->
        val c = bmp.getPixel(x, y)
        android.graphics.Color.red(c) > 235 && android.graphics.Color.green(c) > 235 && android.graphics.Color.blue(c) > 235
    }
} catch (_: Exception) {
    false
}
