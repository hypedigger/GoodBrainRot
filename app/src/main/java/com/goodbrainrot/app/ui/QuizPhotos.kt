package com.goodbrainrot.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.data.ContentCategory
import com.goodbrainrot.app.data.loadContentImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

// ===========================================================================
// Images des cases. Une photo REMPLIT toujours sa case, cadrée sur son sujet : plus de bandes floues. Seules les
// images détourées sur fond blanc et les très longues (panoramas) sont montrées entières, sur le papier de la case.
// ===========================================================================

/** Au-delà de ce rapport, remplir la case couperait trop du sujet. */
private const val MAX_FILL = 2.1f
private const val THUMB = 40

/**
 * Photos dont la tête touche un bord : le cadrage automatique garderait plutôt le corps. 0 = garder la gauche de la
 * photo, 1 = la droite. (Toutes les photos ont été regardées ; les autres se cadrent bien toutes seules.)
 */
private val HEAD_SIDE = mapOf(
    "animals/cat" to 1f, "animals/ferret" to 1f, "animals/jaguar" to 1f, "animals/moose" to 1f, "animals/kangaroo" to 1f, "animals/shark" to 1f,
    "animals/donkey" to 0f, "animals/hippopotamus" to 0f
)

/** Une photo prête à être posée dans une case : où se trouve son sujet, et s'il est détouré sur du blanc. */
internal class QuizPhoto(
    val image: ImageBitmap, val cutout: Boolean, private val across: FloatArray, private val down: FloatArray, private val headSide: Float?
) {
    /** Début (0..1 de la course possible) de la fenêtre large de [share] qui contient le plus de sujet. */
    private fun window(profile: FloatArray, share: Float): Float {
        val n = profile.size
        val w = (share * n).roundToInt().coerceIn(1, n)
        if (w >= n) return 0.5f
        var sum = 0f
        for (i in 0 until w) sum += profile[i]
        var best = sum; var at = 0
        for (i in 1..n - w) {
            sum += profile[i + w - 1] - profile[i - 1]
            if (sum > best) { best = sum; at = i }
        }
        return at / (n - w).toFloat()
    }

    /** Position de la photo mise à l'échelle [s] dans une case ([w] × [h]) qu'elle remplit. */
    fun place(w: Float, h: Float, s: Float): Offset {
        val iw = image.width * s; val ih = image.height * s
        return Offset(
            if (iw > w + 1f) -(iw - w) * (headSide ?: window(across, w / iw)) else (w - iw) / 2f,
            if (ih > h + 1f) -(ih - h) * window(down, h / ih) else (h - ih) / 2f
        )
    }
}

internal object QuizPhotos {
    private val cache = LruCache<String, QuizPhoto>(28)   // deux ou trois questions d'avance : ~1 Mo par photo

    fun cached(folder: String, key: String): QuizPhoto? = cache.get("$folder/$key")

    /** Lit la photo (hors du fil d'affichage) ; null si l'image n'existe pas. */
    suspend fun load(context: Context, folder: String, key: String): QuizPhoto? {
        cached(folder, key)?.let { return it }
        return withContext(Dispatchers.IO) {
            loadContentImage(context, folder, key)?.let { read(it, HEAD_SIDE["$folder/$key"]) }?.also { cache.put("$folder/$key", it) }
        }
    }

    /** Une nouvelle série peut montrer d'autres photos des mêmes mots. */
    fun forget() = cache.evictAll()

    private fun read(image: ImageBitmap, headSide: Float?): QuizPhoto {
        val flat = FloatArray(THUMB) { 1f }
        return try {
            val bmp = Bitmap.createScaledBitmap(image.asAndroidBitmap(), THUMB, THUMB, true)
            val px = IntArray(THUMB * THUMB); bmp.getPixels(px, 0, THUMB, 0, 0, THUMB, THUMB)
            fun ch(p: Int, s: Int) = (p shr s) and 0xFF
            fun gap(a: Int, b: Int) = (abs(ch(a, 16) - ch(b, 16)) + abs(ch(a, 8) - ch(b, 8)) + abs(ch(a, 0) - ch(b, 0))).toFloat()
            // couleur moyenne du décor : le tour de l'image
            var r = 0; var g = 0; var b = 0; var n = 0
            for (i in 0 until THUMB) for (p in intArrayOf(px[i], px[(THUMB - 1) * THUMB + i], px[i * THUMB], px[i * THUMB + THUMB - 1])) {
                r += ch(p, 16); g += ch(p, 8); b += ch(p, 0); n++
            }
            val around = (r / n shl 16) or (g / n shl 8) or (b / n)
            val across = FloatArray(THUMB); val down = FloatArray(THUMB)
            // une photo en hauteur garde plutôt son haut : la tête de l'animal
            val middle = if (image.height > image.width) 0.34f else 0.46f
            for (y in 0 until THUMB) for (x in 0 until THUMB) {
                val p = px[y * THUMB + x]
                val edge = (if (x > 0) gap(p, px[y * THUMB + x - 1]) else 0f) + (if (y > 0) gap(p, px[(y - 1) * THUMB + x]) else 0f)
                // le sujet : ce qui tranche sur le décor, plutôt au milieu
                val dx = (x + 0.5f) / THUMB - 0.5f; val dy = (y + 0.5f) / THUMB - middle
                val e = (gap(p, around) + 0.7f * edge) * exp(-5f * (dx * dx + dy * dy))
                across[x] += e; down[y] += e
            }
            val cut = listOf(1 to 1, THUMB - 2 to 1, 1 to THUMB - 2, THUMB - 2 to THUMB - 2).all { (x, y) ->
                val p = px[y * THUMB + x]; ch(p, 16) > 232 && ch(p, 8) > 232 && ch(p, 0) > 232
            }
            QuizPhoto(image, cut, across, down, headSide)
        } catch (_: Exception) {
            QuizPhoto(image, false, flat, flat, headSide)
        }
    }
}

/** Dossier et clé de la photo d'une réponse, ou null si elle se montre autrement (dessin, texte, photos coupées). */
internal fun photoKey(display: QuizDisplay): Pair<String, String>? = when (display) {
    is QuizDisplay.AnimalImage -> if (Settings.useContentPhotos.value) "animals" to display.animal.key else null
    // les fleurs n'ont ni dessin ni emoji : toujours en photo
    is QuizDisplay.Content ->
        if (Settings.useContentPhotos.value || display.item.folder == ContentCategory.FLOWER.folder) display.item.folder to display.item.key else null
    is QuizDisplay.AssetImage -> display.folder to display.key
    else -> null
}

/** Photo cadrée sur son sujet. [missing] : dessin de remplacement quand le fichier n'existe pas. */
@Composable
internal fun QuizPhotoView(folder: String, key: String, description: String, modifier: Modifier = Modifier, missing: @Composable () -> Unit = {}) {
    val context = LocalContext.current
    val state by produceState<Pair<Boolean, QuizPhoto?>>(QuizPhotos.cached(folder, key).let { (it != null) to it }, folder, key) {
        if (value.second == null || !value.first) value = true to QuizPhotos.load(context, folder, key)
    }
    val photo = state.second
    if (photo == null) { if (state.first) missing(); return }
    Canvas(modifier.semantics { contentDescription = description; role = Role.Image }.clipToBounds()) {
        val iw = photo.image.width.toFloat(); val ih = photo.image.height.toFloat()
        val fit = minOf(size.width / iw, size.height / ih); val fill = maxOf(size.width / iw, size.height / ih)
        val fills = !photo.cutout && fill / fit <= MAX_FILL
        if (photo.cutout) drawRect(Color.White)
        val s = when { fills -> fill; photo.cutout -> fit * 0.97f; else -> fit * 0.94f }
        val at = photo.place(size.width, size.height, s)
        val dst = IntSize((iw * s).roundToInt(), (ih * s).roundToInt())
        fun draw() = drawImage(photo.image, dstOffset = IntOffset(at.x.roundToInt(), at.y.roundToInt()), dstSize = dst, filterQuality = FilterQuality.Medium)
        if (fills || photo.cutout) draw()
        else {
            // panorama : une photo posée sur le papier, aux coins ronds
            val box = Rect(at, Size(iw * s, ih * s)).intersect(Rect(Offset.Zero, size))
            clipPath(Path().apply { addRoundRect(RoundRect(box, CornerRadius(12.dp.toPx()))) }) { draw() }
        }
    }
}

// ---------------------------------------------------------------------------
// Contenu d'une case
// ---------------------------------------------------------------------------

/** Fond de la case : teinté pour les autocollants, du papier blanc pour ce qui a déjà son fond. */
internal fun tileTint(item: QuizItem, index: Int): Color = when (val d = item.display) {
    // couleurs : case teintée de la couleur, la tache de peinture en couleur franche par-dessus
    is QuizDisplay.ColorTile -> lerp(d.color, Color.White, 0.74f)
    is QuizDisplay.Flag, is QuizDisplay.AssetImage, is QuizDisplay.Content, is QuizDisplay.AnimalImage -> Color.White
    else -> TileTints[index % TileTints.size]
}
private val TileTints = listOf(
    Color(0xFFFFC2CE), Color(0xFFFFD9B0), Color(0xFFFFF0A8), Color(0xFFC1F0D0), Color(0xFFBDEBEA), Color(0xFFC6DEFF), Color(0xFFDCCBFA), Color(0xFFFFCDE6)
)

@Composable
internal fun QuizTileContent(item: QuizItem, modifier: Modifier = Modifier, pressed: Boolean = false, poke: Int = 0) {
    val context = LocalContext.current
    Box(modifier, contentAlignment = Alignment.Center) {
        when (val display = item.display) {
            is QuizDisplay.AnimalImage, is QuizDisplay.Content, is QuizDisplay.AssetImage -> {
                val drawn: @Composable () -> Unit = {
                    val inside = Modifier.fillMaxSize().padding(8.dp)
                    when (display) {
                        is QuizDisplay.AnimalImage -> AnimalVisual(display.animal, inside, emojiSize = 64)
                        is QuizDisplay.Content -> ContentVisual(display.item, inside, emojiSize = 64)
                        else -> {}
                    }
                }
                val photo = photoKey(display)
                if (photo == null) drawn()
                else QuizPhotoView(photo.first, photo.second, item.spoken, Modifier.fillMaxSize(), missing = drawn)
            }
            is QuizDisplay.BigText -> BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                // Taille tirée de la case : une taille fixe débordait des petites cases (8 propositions en russe).
                val sp = with(LocalDensity.current) { (minOf(maxWidth, maxHeight) * 0.66f).toSp() }
                val edge = with(LocalDensity.current) { (minOf(maxWidth, maxHeight) * 0.12f).toPx() }
                // même famille que les lettres dessinées : liseré blanc épais, contour, remplissage franc
                for (k in 0..1) Text(
                    display.text, fontSize = sp, lineHeight = sp, fontWeight = FontWeight.Black, fontFamily = QuizFont, maxLines = 1,
                    color = if (k == 0) Color.White else Color(0xFF3A1D5C),
                    style = androidx.compose.ui.text.TextStyle(drawStyle = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = edge * (if (k == 0) 1.25f else 0.62f), join = androidx.compose.ui.graphics.StrokeJoin.Round
                    ))
                )
                Text(
                    display.text, fontSize = sp, lineHeight = sp, fontWeight = FontWeight.Black, fontFamily = QuizFont, maxLines = 1,
                    style = androidx.compose.ui.text.TextStyle(brush = androidx.compose.ui.graphics.Brush.linearGradient(
                        listOf(Color(0xFFFF9DBD), Color(0xFFC79BFF), Color(0xFF7CC4FF), Color(0xFF8BE8C0))
                    ))
                )
            }
            is QuizDisplay.IconImage -> Image(painterResource(display.res), item.spoken, Modifier.fillMaxSize(0.88f), contentScale = ContentScale.Fit)
            is QuizDisplay.ColorTile -> ColorBlobToy(
                color = display.color, seed = item.id.hashCode() and 0xFFFF, pressed = pressed, poke = poke, modifier = Modifier.fillMaxSize(0.88f)
            )
            is QuizDisplay.ShapeIcon -> ShapeToy(kind = display.kind, pressed = pressed, poke = poke, modifier = Modifier.fillMaxSize(0.84f))
            is QuizDisplay.IconRow -> DigitRow(display.res)
            is QuizDisplay.Drawn -> display.draw(Modifier.fillMaxSize(0.88f))
            is QuizDisplay.Flag -> FlagView(display.code, modifier = Modifier.fillMaxSize(0.90f))
        }
    }
}

/** Partie visible d'un dessin aux larges marges transparentes (les icônes et les chiffres générés). */
internal class Trimmed(val image: ImageBitmap, val offset: IntOffset, val size: IntSize)

internal fun trimmed(context: Context, id: Int): Trimmed {
    val bmp = android.graphics.BitmapFactory.decodeResource(context.resources, id)
    var x0 = bmp.width; var y0 = bmp.height; var x1 = 0; var y1 = 0
    val px = IntArray(bmp.width * bmp.height); bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
    for (y in 0 until bmp.height) for (x in 0 until bmp.width) if ((px[y * bmp.width + x] ushr 24) > 24) {
        if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y
    }
    return Trimmed(bmp.asImageBitmap(), IntOffset(x0, y0), IntSize(x1 - x0 + 1, y1 - y0 + 1))
}

/**
 * Nombre à plusieurs chiffres (10) avec les chiffres générés, accolés, à la MÊME hauteur qu'un chiffre seul ;
 * on ne réduit que si l'ensemble ne tient pas dans la case avec une petite marge.
 */
@Composable
private fun DigitRow(res: List<Int>) {
    val context = LocalContext.current
    val digits = remember(res) { res.map { trimmed(context, it) } }
    Canvas(Modifier.fillMaxSize()) {
        val first = digits.first()
        // hauteur visible d'un chiffre seul affiché à 88 % de la case (comme les autres réponses)
        var h = size.minDimension * 0.88f * first.size.height / first.image.height
        val gap = h * 0.04f
        var total = digits.sumOf { (it.size.width * h / it.size.height).toDouble() }.toFloat() + gap * (digits.size - 1)
        val maxW = size.width * 0.92f
        if (total > maxW) { h *= maxW / total; total = maxW }
        var x = (size.width - total) / 2f
        for (d in digits) {
            val w = d.size.width * h / d.size.height
            drawImage(d.image, srcOffset = d.offset, srcSize = d.size,
                dstOffset = IntOffset(x.toInt(), ((size.height - h) / 2f).toInt()), dstSize = IntSize(w.toInt(), h.toInt()))
            x += w + gap
        }
    }
}
