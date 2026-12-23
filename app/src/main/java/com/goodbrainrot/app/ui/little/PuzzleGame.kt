package com.goodbrainrot.app.ui.little

import android.content.Context
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.goodbrainrot.app.ui.QuizPaper
import com.goodbrainrot.app.ui.QuizPhoto
import com.goodbrainrot.app.ui.QuizPhotos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Un puzzle fait d'une photo de l'appli. Les pièces sont droites et s'aimantent à leur place ; [ghost] : la photo se
 * devine sous les pièces (1 : bien visible, 0 : seulement la découpe). [onWhole] : l'image est entière (son nom, son cri).
 */
internal class PuzzleGame(
    private val photo: Pair<String, String>, pieces: Int, private val ghost: Float, rnd: Random, private val onWhole: () -> Unit
) : LittleGame() {
    private val cols = PIECES.getValue(pieces).first; private val rows = PIECES.getValue(pieces).second
    private val cut = Jigsaw(cols, rows, rnd)
    private var source: QuizPhoto? = null
    private var whole: ImageBitmap? = null
    private var at = Offset.Zero; private var s = 0f
    private var mat: Mat? = null
    private var seams = emptyList<Path>()
    private var shown = 0f            // la photo entière recouvre peu à peu les pièces
    private var finished = false
    private val over = Bounce()
    private var overCell = -1

    init { (0 until cols * rows).shuffled(rnd).forEach { toys.add(Toy(it, "piece$it")) } }

    override suspend fun load(context: Context) { source = QuizPhotos.load(context, photo.first, photo.second) }

    override fun arrange() {
        val b = area.box; val n = toys.size
        val gap = 12f * dp; val frame = 9f * dp
        // debout : le puzzle en haut, les pièces dessous ; couché : les pièces à droite
        s = if (area.land) minOf((b.height - 2 * frame) / rows, (b.width * 0.56f - 2 * frame) / cols)
            else minOf((b.width - 2 * frame) / cols, (b.height * (if (n > 6) 0.54f else 0.56f) - 2 * frame) / rows)
        s = minOf(s, 250f * dp)
        val pw = s * cols; val ph = s * rows
        val heap: Rect
        if (area.land) {
            val left = b.left + frame + (b.width * 0.56f - 2 * frame - pw) * 0.5f
            at = Offset(left, b.center.y - ph / 2f)
            heap = Rect(b.left + b.width * 0.56f + gap, b.top, b.right, b.bottom)
        } else {
            at = Offset(b.center.x - pw / 2f, b.top + frame)
            heap = Rect(b.left, at.y + ph + frame + gap, b.right, b.bottom)
        }
        whole = picture(pw.roundToInt(), ph.roundToInt(), dp) { photoIn(pw, ph) }
        for (t in toys) t.sprite = pieceSprite(whole!!, cut, t.id % cols, t.id / cols, s, dp)
        seams = (0 until n).map { piecePath(cut, it % cols, it / cols, s) }
        mat = Mat(heap, dp, seed = 23)
        val pad = 10f * dp; val big = s * (1f + 1.7f * TAB)     // une pièce avec ses tenons
        tray(Rect(heap.left + pad, heap.top + pad, heap.right - pad, heap.bottom - pad), toys, big, big, 4f * dp)
        for (t in toys) if (t.placed) rest(t)
    }

    private fun DrawScope.photoIn(w: Float, h: Float) {
        val p = source
        drawRect(Color.White)
        if (p == null) { drawRect(Brush.linearGradient(listOf(WOOL[1], WOOL[4], WOOL[0]), Offset.Zero, Offset(w, h))); return }
        val k = maxOf(w / p.image.width, h / p.image.height); val o = p.place(w, h, k)
        drawImage(p.image, dstOffset = IntOffset(o.x.roundToInt(), o.y.roundToInt()), dstSize = IntSize((p.image.width * k).roundToInt(), (p.image.height * k).roundToInt()), filterQuality = FilterQuality.High)
    }

    private fun centre(i: Int) = Offset(at.x + s * (i % cols + 0.5f), at.y + s * (i / cols + 0.5f))
    private fun rest(t: Toy) { val c = centre(t.id); t.homeX = c.x; t.homeY = c.y; t.homeRot = 0f; t.homeScale = 1f }

    override fun step(dt: Float) {
        val h = toys.lastOrNull { it.held }
        overCell = if (h == null) -1 else placeUnder(h)
        over.step(dt, if (overCell >= 0) 1f else 0f)
        if (finished) shown = (shown + dt * 1.1f).coerceAtMost(1.6f)
    }

    override fun DrawScope.back(time: Float) {
        mat?.apply { draw(dp) }
        val pw = s * cols; val ph = s * rows; val f = 9f * dp
        // le cadre : un passe-partout de papier
        drawRoundRect(Color(0x453C2814), at - Offset(f, f - 5f * dp), Size(pw + 2 * f, ph + 2 * f), CornerRadius(15f * dp))
        drawRoundRect(QuizPaper, at - Offset(f, f), Size(pw + 2 * f, ph + 2 * f), CornerRadius(15f * dp))
        drawRect(Color(0xFFE6DDEE), at, Size(pw, ph))
        whole?.let { if (ghost > 0f) drawImage(it, at, alpha = 0.40f * ghost) }
        seams.forEachIndexed { i, p ->
            if (toys.none { it.id == i && it.placed && it.flight == null }) translate(at.x + s * (i % cols), at.y + s * (i / cols)) { drawPath(p, Color.White, style = Stroke(2.4f * dp), alpha = 0.9f); drawPath(p, Color(0xFF8F84A8), style = Stroke(1.1f * dp), alpha = 0.7f) }
        }
        if (overCell >= 0) seams.getOrNull(overCell)?.let { p -> translate(at.x + s * (overCell % cols), at.y + s * (overCell / cols)) { drawPath(p, Color.White, alpha = 0.45f * over.v.coerceIn(0f, 1f)) } }
    }

    override fun DrawScope.front(time: Float) {
        val img = whole ?: return
        if (shown <= 0f) return
        // les coutures s'effacent, puis un reflet balaie la photo
        drawImage(img, at, alpha = (shown * 1.6f).coerceAtMost(1f))
        val pw = s * cols; val ph = s * rows; val x = at.x - pw * 0.4f + (shown - 0.35f) * pw * 1.7f
        clipRect(at.x, at.y, at.x + pw, at.y + ph) {
            if (shown > 0.35f) drawPath(Path().apply { moveTo(x, at.y); lineTo(x + pw * 0.16f, at.y); lineTo(x - ph * 0.3f + pw * 0.16f, at.y + ph); lineTo(x - ph * 0.3f, at.y + ph); close() }, Color.White, alpha = 0.42f)
        }
    }

    /** La case libre la plus proche ; la bonne est plus aimantée que les autres. */
    override fun placeUnder(t: Toy): Int = (0 until cols * rows).filter { i -> toys.none { it.placed && it.id == i } }
        .map { val c = centre(it); it to hypot(t.x - c.x, t.y - c.y) / (if (it == t.id) 1.35f else 1f) }
        .minByOrNull { it.second }?.takeIf { it.second < s * 0.62f }?.first ?: -1

    override fun fits(t: Toy, place: Int) = place == t.id

    override fun land(t: Toy, place: Int) {
        rest(t); t.placed = true
        t.flight = Flight(t.x, t.y, t.homeX, t.homeY, 0.13f, 0f, scaleTo = 1f) {
            t.jump(); t.pop(2.6f)
            // clac : les voisines déjà posées tressaillent
            for (o in toys) if (o.placed && o !== t && hypot(o.x - t.x, o.y - t.y) < s * 1.1f) o.pop(-0.9f)
            table.knock(0.95f); table.ding(); table.burst(t.x, t.y, 0.8f)
            if (toys.all { it.placed && it.flight == null }) table.later(0.35f) { finished = true; table.later(1.0f) { onWhole() } }
        }.also { it.scaleFrom = t.scale }
    }

    override fun refuse(t: Toy, place: Int) { t.spin(260f); table.rubber(0.75f, 0.45f) }
    override fun goal(t: Toy) = centre(t.id)
    override fun poke(x: Float, y: Float): Boolean = toys.firstOrNull { it.placed && hypot(it.x - x, it.y - y) < s * 0.5f }?.let { it.pop(1.6f); true } ?: false
    override val party = 3.6f
    override fun partyStarts() { toys.sortedBy { it.id }.forEachIndexed { i, t -> table.later(0.05f * i) { t.pop(1.8f) } } }
}
