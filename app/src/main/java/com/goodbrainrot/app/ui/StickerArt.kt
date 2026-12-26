package com.goodbrainrot.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.data.loadContentImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// ===========================================================================
// Dessin des autocollants de l'album : l'image gagnée, ou la silhouette de ce qui manque.
// ===========================================================================

/** La couleur des silhouettes et des pointillés. */
internal val StickerShade = Color(0xFFBFB3D1)

/** Images des autocollants, réduites à la taille d'une vignette et décodées hors du fil d'affichage. */
internal object StickerImages {
    private const val SIDE = 220
    private const val CUT_SIDE = 150
    private const val BACK_GAP = 48      // écart de couleur (somme des trois canaux) au-delà duquel ce n'est plus le fond
    private val cache = LruCache<String, ImageBitmap>(90)
    fun cached(key: String): ImageBitmap? = cache.get(key)
    fun forget() = cache.evictAll()

    suspend fun drawable(context: Context, name: String): ImageBitmap? = get(name) {
        val id = context.resources.getIdentifier(name, "drawable", context.packageName)
        if (id == 0) return@get null
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true; inScaled = false }
        BitmapFactory.decodeResource(context.resources, id, o)
        o.inSampleSize = (maxOf(o.outWidth, o.outHeight) / SIDE).coerceAtLeast(1).takeHighestOneBit()
        o.inJustDecodeBounds = false
        BitmapFactory.decodeResource(context.resources, id, o)
    }

    /** Silhouette d'une image posée sur un fond uni : tout ce qui touche le bord et a sa couleur devient transparent. */
    suspend fun cutout(context: Context, folder: String, key: String): ImageBitmap? = get("cut/$folder/$key") {
        val photo = loadContentImage(context, folder, key)?.asAndroidBitmap() ?: return@get null
        val k = CUT_SIDE.toFloat() / maxOf(photo.width, photo.height)
        val w = (photo.width * k).toInt().coerceAtLeast(2); val h = (photo.height * k).toInt().coerceAtLeast(2)
        val px = IntArray(w * h)
        Bitmap.createScaledBitmap(photo, w, h, true).getPixels(px, 0, w, 0, 0, w, h)
        val back = px[0]
        fun isBack(p: Int) = intArrayOf(16, 8, 0).sumOf { s -> abs(((p shr s) and 255) - ((back shr s) and 255)) } <= BACK_GAP
        val stack = ArrayDeque<Int>()
        fun visit(i: Int) { if (px[i] != 0 && isBack(px[i])) { px[i] = 0; stack.addLast(i) } }
        for (x in 0 until w) { visit(x); visit((h - 1) * w + x) }
        for (y in 0 until h) { visit(y * w); visit(y * w + w - 1) }
        while (stack.isNotEmpty()) {
            val i = stack.removeLast(); val x = i % w
            if (x > 0) visit(i - 1)
            if (x < w - 1) visit(i + 1)
            if (i >= w) visit(i - w)
            if (i < (h - 1) * w) visit(i + w)
        }
        Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    private suspend fun get(key: String, make: () -> Bitmap?): ImageBitmap? = cache.get(key) ?: withContext(Dispatchers.IO) {
        try { make()?.asImageBitmap()?.also { cache.put(key, it) } } catch (_: Exception) { null }
    }
}

@Composable
private fun rememberImage(key: String, load: suspend (Context) -> ImageBitmap?): ImageBitmap? {
    val context = LocalContext.current
    val img by produceState(StickerImages.cached(key), key) { value = StickerImages.cached(key) ?: load(context) }
    return img
}

/** Une image de Vroum (carte de circuit, coupe, surprise) ; [tint] la réduit à sa silhouette. */
@Composable
internal fun DrawableSticker(name: String, modifier: Modifier, crop: Boolean = false, tint: Color? = null) {
    val img = rememberImage(name) { StickerImages.drawable(it, name) } ?: return
    Image(BitmapPainter(img), null, modifier, contentScale = if (crop) ContentScale.Crop else ContentScale.Fit, colorFilter = tint?.let { ColorFilter.tint(it) })
}

/** La silhouette de ce qui manque ; à défaut de silhouette lisible (paysage, fleur, arbre, drapeau, bébé), un dessin de sa famille. */
@Composable
internal fun MissingSticker(s: Sticker, modifier: Modifier) {
    val context = LocalContext.current
    val d = s.item?.display
    when {
        s.drawable != null -> if (s.crop) Canvas(modifier) { postcard() } else DrawableSticker(s.drawable, modifier, tint = StickerShade)
        d is QuizDisplay.AssetImage && d.folder == "babies" -> {
            val mother = remember(d.key) { contentIconRes(context, d.key) }
            if (mother != 0) Image(painterResource(mother), null, modifier.padding(4.dp), colorFilter = ColorFilter.tint(StickerShade))
            else Canvas(modifier) { paw() }
        }
        d is QuizDisplay.AssetImage -> Cutout(d.folder, d.key, modifier)
        d is QuizDisplay.Content && d.item.folder == "flowers" -> Canvas(modifier) { flower() }
        d is QuizDisplay.Content && d.item.folder == "trees" -> Canvas(modifier) { tree() }
        d is QuizDisplay.Content -> Cutout(d.item.folder, d.item.key, modifier)
        d is QuizDisplay.Flag -> Canvas(modifier) { blankFlag() }
        s.item != null -> QuizTileContent(s.item, modifier.silhouette())
    }
}

@Composable
private fun Cutout(folder: String, key: String, modifier: Modifier) {
    val img = rememberImage("cut/$folder/$key") { StickerImages.cutout(it, folder, key) } ?: return
    Image(BitmapPainter(img), null, modifier.padding(2.dp), contentScale = ContentScale.Fit, colorFilter = ColorFilter.tint(StickerShade))
}

/** Dessine le contenu d'une seule couleur. */
private fun Modifier.silhouette(): Modifier = drawWithContent {
    drawIntoCanvas {
        it.saveLayer(Rect(Offset.Zero, size), Paint().apply { colorFilter = ColorFilter.tint(StickerShade, BlendMode.SrcIn) })
        drawContent()
        it.restore()
    }
}

private fun DrawScope.flower() {
    val r = size.minDimension * 0.19f
    val c = Offset(center.x, center.y - r * 0.75f)
    drawLine(StickerShade, c, Offset(center.x, c.y + r * 3.2f), r * 0.32f, StrokeCap.Round)
    drawOval(StickerShade, Offset(center.x, c.y + r * 1.85f), Size(r * 1.5f, r * 0.7f))
    for (k in 0 until 6) { val a = k * PI.toFloat() / 3f; drawCircle(StickerShade, r * 0.72f, Offset(c.x + r * 1.05f * cos(a), c.y + r * 1.05f * sin(a))) }
    drawCircle(QuizPaper, r * 0.52f, c)
}

private fun DrawScope.tree() {
    val r = size.minDimension * 0.19f
    val c = Offset(center.x, center.y - r * 0.8f)
    drawRoundRect(StickerShade, Offset(c.x - r * 0.26f, c.y), Size(r * 0.52f, r * 3f), CornerRadius(r * 0.2f))
    for ((x, y) in listOf(-0.95f to 0.35f, 0.95f to 0.35f, -0.55f to -0.6f, 0.6f to -0.6f, 0f to 0.2f)) drawCircle(StickerShade, r * 0.92f, Offset(c.x + x * r, c.y + y * r))
}

private fun DrawScope.paw() {
    val r = size.minDimension * 0.18f
    drawOval(StickerShade, Offset(center.x - r * 1.35f, center.y - r * 0.1f), Size(r * 2.7f, r * 2.1f))
    for ((x, y) in listOf(-1.75f to -0.35f, -0.68f to -1.3f, 0.68f to -1.3f, 1.75f to -0.35f)) drawCircle(StickerShade, r * 0.62f, Offset(center.x + x * r, center.y + y * r))
}

private fun DrawScope.blankFlag() {
    val w = size.width * 0.92f; val h = w * 0.66f; val o = Offset(center.x - w / 2f, center.y - h / 2f)
    drawRoundRect(StickerShade, o, Size(w, h), CornerRadius(w * 0.07f))
    drawRoundRect(QuizPaper.copy(alpha = 0.6f), o + Offset(w * 0.08f, w * 0.08f), Size(w * 0.84f, h - w * 0.16f), CornerRadius(w * 0.04f), style = Stroke(w * 0.035f))
}

private fun DrawScope.postcard() {
    val w = size.width * 0.96f; val h = w * 0.72f; val o = Offset(center.x - w / 2f, center.y - h / 2f)
    drawRoundRect(StickerShade, o, Size(w, h), CornerRadius(w * 0.08f))
    val ink = QuizPaper.copy(alpha = 0.85f)
    drawCircle(ink, w * 0.09f, o + Offset(w * 0.74f, h * 0.30f))
    drawPath(Path().apply {
        moveTo(o.x + w * 0.10f, o.y + h * 0.84f); lineTo(o.x + w * 0.36f, o.y + h * 0.36f); lineTo(o.x + w * 0.55f, o.y + h * 0.66f)
        lineTo(o.x + w * 0.68f, o.y + h * 0.50f); lineTo(o.x + w * 0.90f, o.y + h * 0.84f); close()
    }, ink)
}

/** L'album fermé : une couverture rose, une étoile. */
internal fun DrawScope.albumBook() {
    val w = size.minDimension
    drawRoundRect(Color(0xFF8E3557), Offset(w * 0.12f, w * 0.05f), Size(w * 0.80f, w * 0.92f), CornerRadius(w * 0.10f))
    drawRoundRect(QuizPaper, Offset(w * 0.20f, w * 0.80f), Size(w * 0.72f, w * 0.11f), CornerRadius(w * 0.03f))
    drawRoundRect(Color(0xFFE2659A), Offset(w * 0.12f, w * 0.05f), Size(w * 0.80f, w * 0.77f), CornerRadius(w * 0.10f))
    drawRect(Color(0xFFB9436F), Offset(w * 0.22f, w * 0.05f), Size(w * 0.05f, w * 0.77f))
    quizStar(Offset(w * 0.59f, w * 0.44f), w * 0.21f, true)
}
