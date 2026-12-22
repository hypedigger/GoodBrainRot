package com.goodbrainrot.app.ui

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Fils réservés au décodage des images : trois au plus, le jeu qui s'ouvre garde les autres pour lui. */
@OptIn(ExperimentalCoroutinesApi::class)
internal val ArtDecoder = Dispatchers.Default.limitedParallelism(3)

/** Identifiant du drawable [name], 0 s'il n'existe pas. */
internal fun Context.drawableId(name: String): Int = resources.getIdentifier(name, "drawable", packageName)

/**
 * Décode une image (hors du fil principal, de préférence). [wantPx] > 0 : largeur d'affichage, l'image est réduite de
 * moitié tant qu'elle reste au moins aussi large. Sauf [readable] (ses pixels seront lus), elle va directement dans la
 * mémoire graphique : une seule copie, et aucun envoi à la carte au premier affichage.
 */
internal fun decodeArt(res: Resources, id: Int, wantPx: Int = 0, readable: Boolean = false): ImageBitmap? {
    if (id == 0) return null
    val o = BitmapFactory.Options().apply { inScaled = false }
    try {
        if (wantPx > 0) {
            o.inJustDecodeBounds = true
            BitmapFactory.decodeResource(res, id, o)
            o.inJustDecodeBounds = false
            while (o.outWidth / (o.inSampleSize.coerceAtLeast(1) * 2) >= wantPx) o.inSampleSize = o.inSampleSize.coerceAtLeast(1) * 2
        }
        if (!readable) {
            o.inPreferredConfig = Bitmap.Config.HARDWARE
            BitmapFactory.decodeResource(res, id, o)?.let { return it.asImageBitmap() }
            o.inPreferredConfig = Bitmap.Config.ARGB_8888      // (mémoire graphique pleine : image ordinaire)
        }
        return BitmapFactory.decodeResource(res, id, o)?.asImageBitmap()
    } catch (_: Exception) { return null } catch (_: OutOfMemoryError) { return null }
}

/**
 * Famille d'images décodées à la demande, hors du fil principal, et libérées quand elles ne servent plus : seules les
 * [keep] dernières demandées restent en mémoire. [getOrNull] rend l'image, ou null le temps de la décoder ; qui la lit
 * (composition ou dessin) est rafraîchi à son arrivée. À utiliser depuis le fil principal.
 */
internal class ArtList(
    private val res: Resources, private val scope: CoroutineScope, private val ids: List<Int>,
    private val keep: Int = Int.MAX_VALUE, private val wantPx: Int = 0, private val readable: Boolean = false
) {
    private class Slot { var image by mutableStateOf<ImageBitmap?>(null) }
    /** Du moins récemment demandé au plus récent. */
    private val slots = LinkedHashMap<Int, Slot>(16, 0.75f, true)
    val size get() = ids.size

    fun getOrNull(i: Int): ImageBitmap? {
        if (i !in ids.indices || ids[i] == 0) return null
        slots[i]?.let { return it.image }
        val s = Slot()
        slots[i] = s
        // (ceux qui affichent encore une image retirée la gardent : ils ont leur propre référence)
        if (slots.size > keep) slots.entries.iterator().let { it.next(); it.remove() }
        scope.launch { s.image = withContext(ArtDecoder) { decodeArt(res, ids[i], wantPx, readable) } }
        return s.image      // (lire l'état, même vide, abonne l'appelant à l'arrivée de l'image)
    }

    /** Décode d'avance les images [which] (la voisine, la suivante). */
    fun warm(which: Iterable<Int>) { for (i in which) getOrNull(i) }
    fun warm(i: Int) { getOrNull(i) }
    fun warmAll() = warm(ids.indices)
}

/**
 * Affiche une image de [ArtList] : déjà prête, elle est là tout de suite ; arrivée après coup, elle apparaît en fondu à
 * sa place (jamais d'image qui surgit).
 */
@Composable
internal fun ArtImage(
    image: ImageBitmap?, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center, colorFilter: ColorFilter? = null, description: String? = null
) {
    val shown = remember { Animatable(if (image == null) 0f else 1f) }
    LaunchedEffect(image != null) { if (image != null && shown.value < 1f) shown.animateTo(1f, tween(260)) }
    if (image == null) Box(modifier)
    else Image(remember(image) { BitmapPainter(image) }, description, modifier.graphicsLayer { alpha = shown.value },
        contentScale = contentScale, alignment = alignment, colorFilter = colorFilter)
}
