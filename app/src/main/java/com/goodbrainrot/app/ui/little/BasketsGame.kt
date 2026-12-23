package com.goodbrainrot.app.ui.little

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import com.goodbrainrot.app.ui.QuizPaper
import com.goodbrainrot.app.ui.ShapeKind
import com.goodbrainrot.app.ui.Trimmed
import com.goodbrainrot.app.ui.shapePath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Les paniers : chaque chose dans le sien. Elle tombe derrière le bord tressé, le panier s'écrase et rebondit ; dans le
 * mauvais, il fait « non » et la renvoie doucement chez elle. [sayOf] : ce qui est dit d'un jouet bien rangé.
 */
internal class BasketsGame(private val round: SortRound, sayOf: (SortToy) -> String) : LittleGame() {
    private class Basket { var x = 0f; var y = 0f; val squash = Bounce(k = 330f, c = 9f); val shake = Bounce(k = 420f, c = 8f); val glow = Bounce(); var count = 0 }

    private val baskets = round.baskets.map { Basket() }
    private val art = HashMap<String, Trimmed>()
    private var bw = 0f; private var bh = 0f; private var side = 0f
    private var backs = emptyList<Sprite>(); private var fronts = emptyList<Sprite>()
    private var mat: Mat? = null
    private val slots = HashMap<Int, Int>()      // jouet rangé -> son rang dans le panier

    init { round.toys.forEachIndexed { i, t -> toys.add(Toy(i, "${t.art}>${round.baskets[t.basket]}", sayOf(t))) } }

    override suspend fun load(context: Context) = withContext(Dispatchers.IO) {
        if (round.by == SortBy.FAMILY) for (n in round.toys.map { it.art } + FAMILIES.map { it.sign }) loadArt(context, n)?.let { art[n] = it }
    }

    override fun arrange() {
        val b = area.box; val n = baskets.size
        bh = minOf(b.height * (if (area.land) 0.44f else 0.33f), b.width / n * 0.92f / 1.12f, 250f * dp); bw = bh * 1.12f
        val cell = minOf(b.width / n, bw * 1.75f)
        baskets.forEachIndexed { i, k -> k.x = b.center.x + cell * (i - (n - 1) / 2f); k.y = b.bottom - bh * 0.5f }
        val heap = Rect(b.left, b.top, b.right, b.bottom - bh - 16f * dp)
        mat = Mat(heap, dp, seed = 51)
        val inner = Rect(heap.left + 14f * dp, heap.top + 14f * dp, heap.right - 14f * dp, heap.bottom - 14f * dp)
        side = minOf(190f * dp, bw * 0.84f)
        // la taille d'affichage : celle qui tient sur le tapis (inutile de dessiner plus grand)
        val fit = com.goodbrainrot.app.ui.fitGrid(toys.size, inner.width, inner.height, 12f * dp, 1f, side, 2)
        side = minOf(side, fit.w)
        for (t in toys) t.sprite = spriteOf(round.toys[t.id])
        val line = bh * 0.013f
        backs = round.baskets.map { key -> bake(bw, bh, dp) { basketBack(bw, bh, wicker(key), line) } }
        fronts = round.baskets.map { key -> bake(bw, bh, dp) { basketFront(bw, bh, wicker(key), line); sign(key) } }
        tray(inner, toys, side, side, 12f * dp)
        for (t in toys) if (t.placed) rest(t)
    }

    /** Tri par couleur : le panier est de la couleur à y ranger. Sinon, tous en osier, avec une étiquette. */
    private fun wicker(key: String) = SORT_INK[key] ?: Color(0xFFD9A05F)

    private fun spriteOf(t: SortToy): Sprite = when (round.by) {
        SortBy.COLOR -> toySprite(ToyShape.valueOf(t.art), SORT_INK.getValue(round.baskets[t.basket]), side, dp)
        SortBy.SHAPE -> shapeSprite(ShapeKind.valueOf(t.art), WOOL[t.color], side, dp)
        SortBy.FAMILY -> art[t.art]?.let { artSprite(it, side, dp) } ?: toySprite(ToyShape.BALL, WOOL[0], side, dp)
    }

    private fun DrawScope.sign(key: String) {
        if (round.by == SortBy.COLOR) return
        val c = Offset(bw / 2f, bh * 0.66f); val r = bh * 0.245f
        drawCircle(Color(0x443C2814), r, c + Offset(0f, 2.5f * dp)); drawCircle(QuizPaper, r, c)
        drawCircle(Color(0xFF9A6538), r * 0.93f, c, style = Stroke(1.6f * dp))
        if (round.by == SortBy.SHAPE) drawPath(shapePath(ShapeKind.valueOf(key), c + Offset(0f, if (key == "TRIANGLE") r * 0.06f else 0f), r * 1.42f), Color(0xFF5A4A70))
        else art[FAMILIES.first { it.key == key }.sign]?.let { a ->
            val s = r * 1.42f / maxOf(a.size.width, a.size.height); artIn(a, c.x - a.size.width * s / 2f, c.y - a.size.height * s / 2f, a.size.width * s, a.size.height * s)
        }
    }

    /** Où se tient un jouet rangé : le haut dépasse du bord, chacun à sa place. */
    private fun rest(t: Toy) {
        val k = baskets[round.toys[t.id].basket]; val i = slots.getValue(t.id); val each = round.toys.count { it.basket == round.toys[t.id].basket }
        val spread = if (each == 1) 0f else (i % 3 - (minOf(each, 3) - 1) / 2f) * bw * 0.25f
        t.homeScale = 0.74f * minOf(1f, bw * 0.62f / side)
        t.homeX = k.x + spread; t.homeY = k.y - bh * (if (i < 3) 0.27f else 0.36f) + (if (i % 2 == 0) 0f else bh * 0.03f)
        t.homeRot = ((t.id * 53) % 7 - 3) * 5f
    }

    override fun step(dt: Float) {
        baskets.forEachIndexed { i, k ->
            k.squash.step(dt); k.shake.step(dt); k.glow.step(dt, if (toys.any { it.held && placeUnder(it) == i }) 1f else 0f)
        }
    }

    private fun DrawScope.part(i: Int, s: Sprite, shadow: Boolean) {
        val k = baskets[i]; val q = k.squash.v.coerceIn(-0.25f, 0.25f) - 0.05f * k.glow.v
        withTransform({ translate(k.x + k.shake.v * dp, k.y); rotate(k.shake.v * 0.35f, Offset(0f, bh / 2f)); scale(1f + q * 0.7f, 1f - q, Offset(0f, bh / 2f)) }) {
            if (shadow) drawImage(s.shadow, Offset(-bw / 2f, -bh / 2f) + s.shadowAt + Offset(0f, 4f * dp), alpha = 0.32f)
            drawImage(s.image, Offset(-bw / 2f - s.pad, -bh / 2f - s.pad))
        }
    }

    override fun DrawScope.back(time: Float) {
        mat?.apply { draw(dp) }
        for (i in baskets.indices) { part(i, fronts[i], true); part(i, backs[i], false) }
    }
    override fun DrawScope.settled(t: Toy) {
        // le contenu suit le panier qui s'écrase et qui tremble
        val k = baskets[round.toys[t.id].basket]
        withTransform({ translate(k.shake.v * dp, 0f); scale(1f, 1f - k.squash.v.coerceIn(-0.25f, 0.25f), Offset(k.x, k.y + bh / 2f)) }) { toy(t, dp) }
    }
    override fun DrawScope.front(time: Float) { for (i in baskets.indices) part(i, fronts[i], false) }

    override fun placeUnder(t: Toy): Int = baskets.indices.filter { i ->
        abs(t.x - baskets[i].x) < bw * 0.56f && t.y > baskets[i].y - bh * 0.95f
    }.minByOrNull { abs(t.x - baskets[it].x) } ?: -1

    override fun fits(t: Toy, place: Int) = round.toys[t.id].basket == place

    override fun land(t: Toy, place: Int) {
        val k = baskets[place]
        slots[t.id] = k.count++
        rest(t)
        val up = minOf(t.y, k.y - bh * 0.95f)
        // un petit saut au-dessus du bord, puis la chute derrière l'osier
        t.flight = Flight(t.x, t.y, t.homeX, up, 0.20f, 16f * dp, scaleTo = t.homeScale) {
            t.x = t.homeX; t.y = up; t.vy = 260f * dp
            table.later(0.13f) {
                k.squash.kick(4.6f); t.squash.kick(3.5f); table.plop(0.95f + 0.1f * k.count); table.ding(); table.burst(k.x, k.y - bh * 0.4f)
            }
        }.also { it.scaleFrom = t.scale }
        t.placed = true
    }

    override fun refuse(t: Toy, place: Int) {
        val k = baskets[place]
        k.shake.kick(330f); table.rubber(0.65f)
        t.flight = Flight(t.x, t.y, t.homeX, t.homeY, 0.55f, 90f * dp, turns = if (t.homeX < t.x) -1f else 1f, scaleTo = t.homeScale) { t.squash.kick(3f); table.knock(0.7f, 0.35f) }.also { it.scaleFrom = t.scale }
    }

    override fun goal(t: Toy) = baskets[round.toys[t.id].basket].let { Offset(it.x, it.y - bh * 0.42f) }

    override fun poke(x: Float, y: Float): Boolean {
        val i = baskets.indexOfFirst { abs(it.x - x) < bw / 2f && abs(it.y - y) < bh / 2f }
        if (i < 0) return false
        baskets[i].squash.kick(3.6f); for (t in toys) if (t.placed && round.toys[t.id].basket == i) { t.vy -= 420f * dp; t.spin(140f) }
        return true
    }

    override fun partyStarts() { for (r in 0..1) baskets.forEachIndexed { i, _ -> table.later(0.14f * i + 0.75f * r) { poke(baskets[i].x, baskets[i].y) } } }
}
