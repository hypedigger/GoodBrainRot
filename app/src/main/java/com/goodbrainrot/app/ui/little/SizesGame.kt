package com.goodbrainrot.app.ui.little

import android.content.Context
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import com.goodbrainrot.app.ui.Trimmed
import com.goodbrainrot.app.ui.quizStar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Petit, moyen, grand : le même animal en plusieurs tailles, à coucher sur le coussin qui lui va. Le grand s'enfonce
 * avec un gros « pouf », le petit rebondit à peine. [say] : « Petit », « Moyen », « Grand » quand il y en a trois.
 */
internal class CushionsGame(private val round: SizeRound, say: List<String>) : LittleGame() {
    private class Cushion { var x = 0f; var y = 0f; val squash = Bounce(k = 200f, c = 7f); val glow = Bounce() }
    private val n = round.sizes.size
    private val cushions = List(n) { Cushion() }          // dans l'ordre des places, de gauche à droite
    private var sprites = emptyList<Sprite>()
    private var art: Trimmed? = null
    private var unit = 0f; private var ch = 0f; private var aspect = 1f
    private var mat: Mat? = null

    init { for (s in round.tray) toys.add(Toy(s, "size$s", say.getOrElse(s) { "" })) }

    override suspend fun load(context: Context) = withContext(Dispatchers.IO) { art = loadArt(context, round.art) }

    /** Les places n'ont pas la même largeur : chacune est à la taille de son animal. */
    private fun row(r: Rect, order: List<Int>, gap: Float): List<Float> {
        val w = order.map { round.sizes[it] * unit * SPREAD }
        val air = minOf((r.width - w.sum()) / (n + 1), gap)
        var x = r.center.x - (w.sum() + air * (n - 1)) / 2f
        return w.map { v -> (x + v / 2f).also { x += v + air } }
    }

    override fun arrange() {
        val b = area.box; val total = round.sizes.sum() * SPREAD
        aspect = art?.let { it.size.width / it.size.height.toFloat() } ?: 1f
        val gap = 8f * dp
        val pad = 10f * dp
        fun split(side: Boolean): Pair<Rect, Rect> {
            val up = if (side) Rect(b.left, b.top, b.left + b.width * 0.52f, b.bottom) else Rect(b.left, b.top, b.right, b.top + b.height * 0.56f)
            return up to (if (side) Rect(up.right + 12f * dp, b.top, b.right, b.bottom) else Rect(b.left, up.bottom + 12f * dp, b.right, b.bottom))
        }
        fun unitOf(r: Pair<Rect, Rect>) = minOf((minOf(r.first.width, r.second.width - 2 * pad) - gap * (n + 1)) / total, (r.first.height - 8f * dp) / 1.50f, r.second.height - 2 * pad, 260f * dp)
        // les animaux sous les coussins, ou à côté : la disposition où ils sont les plus grands
        val (up, heap) = listOf(split(false), split(true)).maxBy(::unitOf)
        unit = unitOf(up to heap)
        ch = unit * 0.38f
        val floor = up.center.y + (unit + ch) * 0.5f
        val xs = row(up, round.places, 26f * dp)
        cushions.forEachIndexed { i, c -> c.x = xs[i]; c.y = floor - ch / 2f }
        sprites = round.places.mapIndexed { i, s -> cushionSprite(round.sizes[s] * unit * SPREAD, ch * (0.62f + 0.38f * round.sizes[s]), WOOL[(i * 2 + 1 + i / 3) % WOOLS], dp) }
        val a = art
        for (t in toys) {
            val s = round.sizes[t.id] * unit
            t.sprite = if (a != null) artSprite(a, s, dp) else toySprite(ToyShape.BALL, WOOL[1], s, dp)
        }
        mat = Mat(heap, dp, seed = 71)
        val hx = row(Rect(heap.left + pad, heap.top, heap.right - pad, heap.bottom), round.tray, 26f * dp)
        for (t in toys) if (t.placed) rest(t) else {
            t.homeX = hx[round.tray.indexOf(t.id)]; t.homeY = heap.center.y + (unit - round.sizes[t.id] * unit) * 0.5f; t.homeRot = 0f; t.homeScale = 1f
        }
    }

    private fun placeOf(size: Int) = round.places.indexOf(size)
    /** Le dessus du coussin [i], quand personne n'est dessus. */
    private fun top(i: Int) = cushions[i].y + ch / 2f - sprites[i].h
    private fun rest(t: Toy) { val i = placeOf(t.id); t.homeX = cushions[i].x; t.homeY = top(i) + sprites[i].h * 0.30f - t.sprite.h / 2f; t.homeRot = 0f; t.homeScale = 1f }

    override fun step(dt: Float) {
        cushions.forEachIndexed { i, c ->
            c.glow.step(dt, if (toys.any { it.held && placeUnder(it) == i }) 1f else 0f)
            val sitter = toys.firstOrNull { it.placed && it.flight == null && placeOf(it.id) == i }
            c.squash.step(dt, if (sitter != null) 0.14f else 0f)
            // celui qui est assis suit le coussin
            if (sitter != null) { rest(sitter); sitter.homeY += sprites[i].h * c.squash.v; sitter.y = sitter.homeY }
        }
    }

    override fun DrawScope.back(time: Float) {
        mat?.apply { draw(dp) }
        cushions.forEachIndexed { i, c ->
            val s = sprites[i]; val q = c.squash.v.coerceIn(-0.3f, 0.45f) - 0.10f * c.glow.v
            withTransform({ translate(c.x, c.y + ch / 2f); scale(1f + q * 0.22f, 1f - q, Offset.Zero) }) {
                drawImage(s.shadow, Offset(-s.w / 2f, -s.h) + s.shadowAt + Offset(0f, 4f * dp), alpha = 0.32f)
                drawImage(s.image, Offset(-s.w / 2f - s.pad, -s.h - s.pad))
            }
            // chez les petits, la silhouette attend sur son coussin
            val t = toys.first { it.id == round.places[i] }
            if (round.outline && (!t.placed || t.flight != null)) {
                val p = t.sprite; val y = top(i) + s.h * 0.30f - p.h
                drawImage(p.image, Offset(c.x - p.w / 2f - p.pad, y - p.pad), alpha = 0.34f + 0.25f * c.glow.v.coerceIn(0f, 1f), colorFilter = ColorFilter.tint(Color(0xFF7A6E96)))
            }
        }
    }

    override fun placeUnder(t: Toy): Int = cushions.indices
        .filter { i -> toys.none { it.placed && placeOf(it.id) == i } && abs(t.x - cushions[i].x) < maxOf(sprites[i].w * 0.62f, 34f * dp) && t.y + t.sprite.h * 0.5f > top(i) - unit * 0.75f && t.y < cushions[i].y + ch }
        .minByOrNull { abs(t.x - cushions[it].x) } ?: -1

    override fun fits(t: Toy, place: Int) = round.places[place] == t.id

    override fun land(t: Toy, place: Int) {
        val size = round.sizes[t.id]; rest(t)
        t.flight = Flight(t.x, t.y, t.homeX, t.homeY, 0.26f, 40f * dp, scaleTo = 1f) {
            t.x = t.homeX; t.y = t.homeY
            cushions[place].squash.kick(2.5f + 5f * size); t.squash.kick(2f + 3f * size)
            // le grand pèse lourd : un son grave, et ses voisins sursautent
            table.plop(1.55f - 0.75f * size, 0.5f + 0.4f * size); if (size > 0.8f) { table.thud(0.8f, 0.4f); for (o in toys) if (o !== t) { o.squash.kick(1.6f); if (!o.placed) o.vy -= 220f * dp } }
            table.ding(); table.burst(t.x, t.y, 0.7f + 0.5f * size)
        }.also { it.scaleFrom = t.scale }
        t.placed = true
    }

    override fun refuse(t: Toy, place: Int) {
        cushions[place].squash.kick(5f); table.rubber(0.7f)
        t.flight = Flight(t.x, t.y, t.homeX, t.homeY, 0.5f, 70f * dp, scaleTo = 1f) { t.squash.kick(3f); table.knock(0.7f, 0.35f) }.also { it.scaleFrom = t.scale }
    }

    override fun goal(t: Toy) = placeOf(t.id).let { Offset(cushions[it].x, top(it) + sprites[it].h * 0.30f - t.sprite.h / 2f) }

    override fun poke(x: Float, y: Float): Boolean {
        val i = cushions.indices.firstOrNull { abs(cushions[it].x - x) < sprites[it].w / 2f && y in top(it) - unit * round.sizes[round.places[it]]..cushions[it].y + ch / 2f } ?: return false
        cushions[i].squash.kick(6f); return true
    }

    override fun partyStarts() { for (r in 0..1) for (s in 0 until n) table.later(0.13f * s + 0.8f * r) { cushions[placeOf(s)].squash.kick(-7f); toys.first { it.id == s }.squash.kick(-4f); table.plop(1.55f - 0.75f * round.sizes[s], 0.4f) } }

    private companion object { const val SPREAD = 1.06f }
}

/**
 * La tour : des anneaux à enfiler du plus grand au plus petit. Un anneau qui arrive trop tôt se pose de travers en haut
 * du mât, puis ressort en sautant. À la fin, une étoile vient coiffer la tour.
 */
internal class TowerGame(private val round: SizeRound) : LittleGame() {
    private val n = round.sizes.size
    private var x = 0f; private var foot = 0f; private var rh = 0f; private var rw = 0f; private var mast = 0f
    private val sway = Bounce(k = 90f, c = 3.2f); private val glow = Bounce()
    private var star = 0f
    private var mat: Mat? = null

    init { for (s in round.tray) toys.add(Toy(s, "ring$s")) }

    override fun arrange() {
        val b = area.box
        val up = if (area.land) Rect(b.left, b.top, b.left + b.width * 0.46f, b.bottom) else Rect(b.left, b.top, b.right, b.top + b.height * 0.56f)
        val heap = if (area.land) Rect(up.right + 12f * dp, b.top + b.height * 0.04f, b.right, b.bottom) else Rect(b.left, up.bottom + 12f * dp, b.right, b.bottom)
        rh = minOf(up.height / (n + 2.1f), 74f * dp); rw = minOf(up.width * 0.80f, rh * 4.6f, 330f * dp)
        mast = rh * (n + 0.75f)
        x = up.center.x; foot = up.center.y + (mast + rh * 1.2f) / 2f - rh * 0.35f
        mat = Mat(heap, dp, seed = 91)
        for (t in toys) t.sprite = ringSprite(rw * round.sizes[t.id], rh, WOOL[t.id % WOOLS], dp)
        val pad = 12f * dp
        val r = Rect(heap.left + pad, heap.top + pad, heap.right - pad, heap.bottom - pad)
        tray(r, toys, rw, rh, minOf(18f * dp, r.height * 0.05f), minCols = 1)
        // rangés un par ligne quand c'est possible, les anneaux n'ont pas besoin d'être tous à la même échelle : on garde celle du tapis
        for (t in toys) { if (!t.placed) t.homeRot *= 0.5f else rest(t) }
    }

    /** Rang dans la pile, en partant du bas. */
    private fun level(t: Toy) = n - 1 - t.id
    private fun rest(t: Toy) { t.homeX = x; t.homeY = foot - rh * (level(t) + 0.5f); t.homeRot = 0f; t.homeScale = 1f }
    private val next get() = toys.filter { !it.placed }.maxOfOrNull { it.id } ?: -1

    override fun step(dt: Float) {
        sway.step(dt); glow.step(dt, if (toys.any { it.held && placeUnder(it) == 0 }) 1f else 0f)
        if (star > 0f) star = (star + dt * 3.2f).coerceAtMost(1f)
    }

    /** Toute la tour se penche ensemble, le haut plus que le bas. */
    private inline fun DrawScope.leaning(draw: DrawScope.() -> Unit) = withTransform({ rotate(sway.v, Offset(x, foot + rh * 0.35f)) }) { draw() }

    override fun DrawScope.back(time: Float) {
        mat?.apply { draw(dp) }
        // le socle à bascule
        val w = rw * 1.02f; val h = rh * 0.62f
        drawRoundRect(Color(0x403C2814), Offset(x - w / 2f, foot + 5f * dp), Size(w, h), CornerRadius(h * 0.5f))
        drawRoundRect(Color.White, Offset(x - w / 2f - 3f * dp, foot - 3f * dp), Size(w + 6f * dp, h + 6f * dp), CornerRadius(h * 0.6f))
        leaning {
            val m = rh * 0.34f
            drawRoundRect(Color.White, Offset(x - m / 2f - 3f * dp, foot - mast - 3f * dp), Size(m + 6f * dp, mast + 6f * dp), CornerRadius(m))
            drawRoundRect(Brush.horizontalGradient(listOf(WoodLight.light(0.4f), WoodLight.dark(0.1f)), startX = x - m / 2f, endX = x + m / 2f), Offset(x - m / 2f, foot - mast), Size(m, mast + 4f * dp), CornerRadius(m / 2f))
            drawRoundRect(WoodDark, Offset(x - m / 2f, foot - mast), Size(m, mast + 4f * dp), CornerRadius(m / 2f), style = Stroke(1.6f * dp))
            // l'anneau attendu, en pointillés
            val k = next
            if (k >= 0) {
                val rwK = rw * round.sizes[k]; val y = foot - rh * (n - k)
                val p = androidx.compose.ui.graphics.Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(x - rwK / 2f, y + 1f * dp, x + rwK / 2f, y + rh - 1f * dp), CornerRadius(rh * 0.48f))) }
                if (round.outline || glow.v > 0.05f) waiting(p, dp, glow.v.coerceIn(0f, 1f))
            }
        }
        drawRoundRect(Brush.verticalGradient(listOf(WoodLight.light(0.2f), WoodLight.dark(0.12f)), startY = foot, endY = foot + h), Offset(x - w / 2f, foot), Size(w, h), CornerRadius(h * 0.5f))
        drawRoundRect(WoodDark, Offset(x - w / 2f, foot), Size(w, h), CornerRadius(h * 0.5f), style = Stroke(1.8f * dp))
    }
    override fun DrawScope.settled(t: Toy) = leaning { toy(t, dp) }
    override fun DrawScope.front(time: Float) {
        if (star > 0f) leaning {
            val u = star; val y = foot - rh * n - rh * 0.42f - (1f - u) * (1f - u) * 160f * dp
            rotate((1f - u) * 180f, Offset(x, y)) { quizStar(Offset(x, y), rh * 0.62f, true, alpha = (u * 3f).coerceAtMost(1f)) }
        }
    }

    override fun placeUnder(t: Toy): Int = if (abs(t.x - x) < rw * 0.5f && t.y > foot - mast - rh * 2.2f && t.y < foot + rh * 1.2f) 0 else -1
    override fun fits(t: Toy, place: Int) = t.id == next

    override fun land(t: Toy, place: Int) {
        rest(t); val y1 = t.homeY; val fall = (y1 - (foot - mast)).coerceAtLeast(1f)
        t.placed = true
        // au bout du mât, puis il glisse jusqu'à la pile, de plus en plus vite
        t.flight = Flight(t.x, t.y, x, foot - mast - rh * 0.3f, 0.18f, 10f * dp, scaleTo = 1f) {
            t.x = x; t.rot = 0f
            t.flight = Flight(x, foot - mast - rh * 0.3f, x, y1, 0.13f + 0.16f * fall / mast, 0f, scaleTo = 1f) {
                t.x = x; t.y = y1
                t.squash.kick(3.4f); for (o in toys) if (o.placed && o !== t) o.squash.kick(1.8f)
                sway.kick(if (t.id % 2 == 0) 26f else -26f)
                table.knock(0.75f + 0.12f * level(t)); table.ding(); table.burst(x, y1, 0.8f)
                if (toys.all { it.placed }) star = 0.001f
            }.also { f -> f.scaleFrom = 1f }
        }.also { it.scaleFrom = t.scale }
    }

    override fun refuse(t: Toy, place: Int) {
        sway.kick(34f); table.knock(0.6f, 0.5f)
        val topY = foot - mast - rh * 0.4f
        // il se pose de travers tout en haut, puis saute chez lui
        t.flight = Flight(t.x, t.y, x, topY, 0.18f, 8f * dp, scaleTo = 1f) {
            t.x = x; t.y = topY
            t.flight = Flight(x, topY, t.homeX, t.homeY, 0.55f, 70f * dp, turns = if (t.homeX < x) -1f else 1f, scaleTo = t.homeScale) { t.squash.kick(3f); table.rubber(0.8f, 0.4f) }.also { it.scaleFrom = 1f }
        }.also { it.scaleFrom = t.scale }
    }

    override fun goal(t: Toy) = Offset(x, foot - rh * (level(t) + 0.5f))
    override fun poke(x: Float, y: Float): Boolean = if (abs(x - this.x) < rw * 0.5f && y > foot - mast && y < foot + rh) { sway.kick(if (x < this.x) 40f else -40f); true } else false
    override val party = 2.1f
    override fun partyStarts() { sway.kick(60f); toys.sortedBy { -it.id }.forEachIndexed { i, t -> table.later(0.09f * i) { t.squash.kick(-4f) }; table.later(0.9f + 0.09f * i) { t.squash.kick(-4f) } } }
}
