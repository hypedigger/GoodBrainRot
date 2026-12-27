package com.goodbrainrot.app.ui.words

import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Un biscuit à l'écran. Il suit une [Tile] par son [id], de sa chute jusqu'à la bouche de BrainRot. Unités du plateau. */
internal class Bit(val id: Int, val letter: Int, var flavour: Flavour) {
    enum class State { REST, FLY, BURN }
    @JvmField var state = State.REST
    @JvmField var x = 0f; @JvmField var y = 0f; @JvmField var tx = 0f; @JvmField var ty = 0f
    @JvmField var vy = 0f; @JvmField var wait = 0f; @JvmField var moving = false
    /** Glisse en courbe au lieu de tomber (plateau secoué) : départ, avancement. */
    @JvmField var sliding = false; @JvmField var slide = 0f; @JvmField var fx = 0f; @JvmField var fy = 0f
    @JvmField val lean = ((id * 7919) % 100 / 100f - 0.5f) * 0.07f
    @JvmField val look = (id * 31 and 0x7fffffff) % 4
    @JvmField var rot = 0f; @JvmField var spin = 0f; @JvmField var size = 1f
    /** Écrasement à l'atterrissage (ressort), soulèvement sous le doigt, braise (0 à 1), temps dans l'état. */
    @JvmField var squash = 0f; @JvmField var squashV = 0f; @JvmField var lift = 0f; @JvmField var picked = false; @JvmField var heat = if (flavour == Flavour.EMBER) 1f else 0f
    @JvmField var t = 0f; @JvmField var order = 0; @JvmField var hintAt = WordsStage.NONE
}

/** Un morceau de biscuit cassé : le [part]-ième éclat, encore marqué de sa lettre. */
internal class Shard(@JvmField val letter: Int, @JvmField val flavour: Flavour, @JvmField val look: Int, @JvmField val part: Int, @JvmField var x: Float, @JvmField var y: Float, @JvmField var size: Float) {
    @JvmField var vx = 0f; @JvmField var vy = 0f; @JvmField var rot = 0f; @JvmField var spin = 0f; @JvmField var life = 1f
}

/**
 * Ce qui bouge : le plateau raconté image par image. L'écran donne les coups ([play]), le dessin fait avancer le temps ([step]) ;
 * tout passe par le même verrou. Ce qui doit s'entendre sort par [news].
 */
internal class WordsStage {
    enum class Cue { BITE, SWALLOW, LAND, EMBER, BURN, ICE, FROST, BURST, SETTLED }
    class News(val cue: Cue, val n: Int = 0)

    val news = ConcurrentLinkedQueue<News>()
    val bits = ArrayList<Bit>(); val shards = ArrayList<Shard>(); val dust = Dust(260)
    /** La glace de chaque colonne : ce qu'il en reste (0 à 1), et ce qu'il doit en rester. */
    val ice = FloatArray(WordBoard.COLS) { 1f }; private val iceGoal = FloatArray(WordBoard.COLS) { 1f }; private val iceWait = FloatArray(WordBoard.COLS)
    /** Les biscuits choisis, dans l'ordre. */
    val path = ArrayList<Bit>(); @JvmField var right = false
    /** La bouche de BrainRot, dans les unités du plateau ; ouverte de 0 à 1. */
    @Volatile var mouthX = 0f; @Volatile var mouthY = 9f; @JvmField var mouth = 0f; private var gape = 0f; private var chew = 0f
    /** Secousse de l'image, refus d'un mot, éclat du four. */
    @JvmField var shake = 0f; @JvmField var no = 0f; @JvmField var warm = 0f; @JvmField var time = 0f
    /** BrainRot : sa taille grandit avec ce qu'il a mangé. */
    @Volatile var grown = 0f; @JvmField var girth = 0f
    private val rnd = Random(7); private var eaten = 0; private var falling = 0; private var landed = false
    @Volatile var quiet = true; private set
    /** L'heure du jeu, en secondes : elle suit les images dessinées, donc s'arrête avec elles. */
    @Volatile var clock = 0.0; private set
    var motes = 14

    // ------------------------------------------------------------------ ce que l'écran demande
    /** Pose un plateau : tout tombe d'en haut, colonne après colonne. */
    @Synchronized fun lay(g: WordGame) {
        bits.clear(); shards.clear(); path.clear(); dust.clear(); eaten = 0
        for (i in 0 until g.board.size) { val t = g.board[i]!!; val c = g.board.col(i); val r = g.board.row(i); add(t, c, r, WordsLayout.INNER_TOP + 1.4f + r * 1.95f, 0.10f + c * 0.05f + r * 0.035f) }
        for (c in ice.indices) { ice[c] = if (g.ice[c]) 1f else 0f; iceGoal[c] = ice[c]; iceWait[c] = 0f }
        falling = bits.size; landed = false; quiet = false
    }
    private fun add(t: Tile, c: Int, r: Int, from: Float, wait: Float): Bit {
        val b = Bit(t.id, t.letter, t.flavour); b.x = WordsLayout.cx(c) + ((t.id * 37) % 21 - 10) * 0.0012f; b.tx = b.x; b.ty = WordsLayout.cy(c, r); b.y = from; b.wait = wait; b.moving = true; b.rot = b.lean * 2.4f; bits += b; return b
    }

    @Synchronized fun pick(ids: List<Int>, ok: Boolean) {
        for (b in path) b.picked = false
        path.clear(); for (id in ids) bits.firstOrNull { it.id == id && it.state == Bit.State.REST }?.let { it.picked = true; path += it }
        right = ok
    }
    /** Ce n'est pas un mot : le chemin tremble. */
    @Synchronized fun refuse() { no = 1f }
    /** Montre un mot, lettre après lettre, d'un éclat discret. */
    @Synchronized fun hint(ids: List<Int>) { for (b in bits) { val k = ids.indexOf(b.id); b.hintAt = if (k < 0) NONE else -0.16f * k } }
    @Synchronized fun unhint() { for (b in bits) b.hintAt = NONE }
    /** Le biscuit [id] est posé : on peut le choisir. */
    @Synchronized fun still(id: Int): Boolean = bits.any { it.id == id && it.state == Bit.State.REST && !it.moving }

    /** Joue un coup. [g] est déjà dans l'état d'après. */
    @Synchronized fun play(m: WordGame.Meal, g: WordGame) {
        path.clear(); for (b in bits) { b.picked = false; b.hintAt = NONE }
        val byId = HashMap<Int, Bit>(); for (b in bits) byId[b.id] = b
        eaten = m.eaten.size
        for ((k, id) in m.eaten.withIndex()) byId[id]?.let { it.state = Bit.State.FLY; it.t = -k * STEP; it.order = k; it.fx = it.x; it.fy = it.y; it.spin = (rnd.nextFloat() - 0.5f) * 2.4f }
        for (id in m.burst) byId[id]?.let { b -> smash(b, b.x, b.y, 5.5f, 1f); bits.remove(b); news.add(News(Cue.BURST)) }
        for (id in m.burnt) byId[id]?.let { it.state = Bit.State.BURN; it.t = -BURN_AT }
        for (c in m.melted) { iceGoal[c] = 0f; iceWait[c] = BURN_AT + 0.30f }
        for (c in m.frozen) { iceGoal[c] = 1f; iceWait[c] = if (m.levelUp) 0.9f + c * 0.09f else 0.8f }
        val fresh = m.fresh.toHashSet(); val swap = m.mixed || m.eaten.isEmpty() && m.fresh.isEmpty() && m.burnt.isEmpty()
        val high = IntArray(g.board.cols); val burntIn = BooleanArray(g.board.cols); for (id in m.burnt) byId[id]?.let { burntIn[column(it.tx)] = true }
        falling = 0; landed = false
        for (i in 0 until g.board.size) {
            val t = g.board[i] ?: continue; val c = g.board.col(i); val r = g.board.row(i); val b = byId[t.id]
            if (b == null) {
                val n = high[c]++; add(t, c, r, WordsLayout.INNER_TOP + 1.4f + n * 1.95f, (if (burntIn[c]) BURN_AT + 0.30f else 0.24f) + c * 0.030f + n * 0.045f); if (t.id in fresh || swap) falling++
                continue
            }
            if (b.flavour != t.flavour) { if (b.flavour == Flavour.EMBER) for (k in 0..9) dust.steam(b.x, b.y + 0.3f, rnd); b.flavour = t.flavour }
            val y = WordsLayout.cy(c, r); val x = WordsLayout.cx(c) + ((t.id * 37) % 21 - 10) * 0.0012f
            if (abs(x - b.tx) > 0.5f || swap && abs(y - b.ty) > 0.1f) { b.tx = x; b.ty = y; b.fx = b.x; b.fy = b.y; b.sliding = true; b.slide = -rnd.nextFloat() * 0.26f; b.moving = true }
            else if (abs(y - b.ty) > 0.01f) { b.ty = y; b.moving = true; b.vy = 0f; b.wait = (if (burntIn[c]) BURN_AT + 0.24f else 0.06f) + r * 0.018f; falling++ }
        }
        if (swap) shake = 1f
        quiet = false
    }
    private fun column(x: Float) = ((x / 1.5f) + (WordBoard.COLS - 1) / 2f + 0.5f).toInt().coerceIn(0, WordBoard.COLS - 1)

    // ------------------------------------------------------------------ le temps
    @Synchronized fun step(dt: Float) {
        clock += dt; time += dt; if (time > 4096f) time -= 4096f
        shake = max(0f, shake - dt * 2.6f); no = max(0f, no - dt * 2.8f); warm = max(0f, warm - dt * 1.4f); girth += (grown - girth) * min(1f, dt * 1.6f)
        var busy = false; var open = 0f; var i = 0
        while (i < bits.size) {
            val b = bits[i]; var gone = false
            b.heat = toward(b.heat, if (b.flavour == Flavour.EMBER) 1f else 0f, dt * 2.6f)
            b.lift = toward(b.lift, if (b.picked) 1f else 0f, dt * 8f)
            if (b.hintAt > NONE) { b.hintAt += dt; if (b.hintAt > 1.5f) b.hintAt = NONE }
            when (b.state) {
                Bit.State.FLY -> {
                    busy = true; b.t += dt; val q = b.t / FLY
                    if (q > 0f) {
                        // le biscuit s'élève, prend son élan, puis file droit dans la bouche
                        val e = q * q * (2.2f - 1.2f * q); val side = if (b.fx < mouthX) -1f else 1f; val mx = (b.fx + mouthX) / 2 + side * 0.9f; val my = max(b.fy, mouthY) + 1.1f; val o = 1f - e
                        b.x = o * o * b.fx + 2 * o * e * mx + e * e * mouthX; b.y = o * o * b.fy + 2 * o * e * my + e * e * mouthY; b.rot = b.lean + b.spin * e; b.size = 1.06f - 0.46f * e * e
                        if (q > 0.55f) open = max(open, (q - 0.55f) / 0.30f)
                    }
                    if (q >= 1f) { smash(b, mouthX, mouthY, 4.2f, b.size); chew = 1.25f; gape = 0f; news.add(News(Cue.BITE, b.order)); if (b.order == eaten - 1) news.add(News(Cue.SWALLOW, eaten)); gone = true }
                }
                Bit.State.BURN -> {
                    busy = true; val before = b.t; b.t += dt; if (before < 0f && b.t >= 0f) news.add(News(Cue.BURN))
                    if (b.t > 0f && rnd.nextFloat() < dt * 60f) dust.spark(b.x + (rnd.nextFloat() - 0.5f) * 1.2f, b.y + (rnd.nextFloat() - 0.3f) * 1.0f, rnd)
                    if (b.t > BURN) gone = true
                }
                Bit.State.REST -> if (b.moving) { busy = true; move(b, dt) }
            }
            // ressort de l'atterrissage
            b.squashV += (-b.squash * 520f - b.squashV * 19f) * dt; b.squash += b.squashV * dt
            if (b.heat > 0.6f && rnd.nextFloat() < dt * 1.6f) dust.spark(b.x + (rnd.nextFloat() - 0.5f) * 1.1f, b.y + 0.7f, rnd)
            if (gone) bits.removeAt(i) else i++
        }
        for (c in ice.indices) if (ice[c] != iceGoal[c]) {
            busy = true; iceWait[c] -= dt; if (iceWait[c] > 0f) continue
            val first = ice[c] == 1f || ice[c] == 0f; val melt = iceGoal[c] < ice[c]; val top = WordsLayout.iceHigh(c); val low = WordsLayout.iceLow()
            if (first) { news.add(News(if (melt) Cue.ICE else Cue.FROST, c)); repeat(if (melt) 14 else 8) { dust.snow(WordsLayout.cx(c) + (rnd.nextFloat() - 0.5f) * 1.2f, low + rnd.nextFloat() * (top - low), rnd) }; if (melt) repeat(12) { dust.steam(WordsLayout.cx(c) + (rnd.nextFloat() - 0.5f), top, rnd) } }
            ice[c] = toward(ice[c], iceGoal[c], dt * (if (melt) 1.5f else 3.2f))
        }
        var k = 0
        while (k < shards.size) { val s = shards[k]; s.vy -= G * 0.62f * dt; s.x += s.vx * dt; s.y += s.vy * dt; s.rot += s.spin * dt; s.life -= dt * 1.5f; if (s.life <= 0f) { shards[k] = shards[shards.size - 1]; shards.removeAt(shards.size - 1) } else k++ }
        dust.step(dt); dust.motes(motes, dt, rnd)
        // la bouche : grande ouverte quand un biscuit arrive, puis elle mâche
        gape = max(gape - dt * 5f, open.coerceAtMost(1f)); chew = max(0f, chew - dt); val munch = if (chew > 0f) (0.5f + 0.5f * sin(chew * 23f)) * 0.55f * min(1f, chew * 2.5f) else 0f
        mouth = max(gape, munch)
        if (busy) quiet = false else if (!quiet) { quiet = true; news.add(News(Cue.SETTLED)) }
    }

    private fun move(b: Bit, dt: Float) {
        if (b.sliding) {
            b.slide += dt / 0.46f; val q = b.slide.coerceIn(0f, 1f); val e = q * q * (3 - 2 * q); val dx = b.tx - b.fx; val dy = b.ty - b.fy; val a = sin(q * PI.toFloat()) * 0.24f
            b.x = b.fx + dx * e - dy * a; b.y = b.fy + dy * e + dx * a; b.rot = b.lean + sin(q * 2 * PI.toFloat()) * 0.35f
            if (q >= 1f) { b.sliding = false; b.x = b.tx; b.y = b.ty; b.moving = false; land(b, 4f) }
            return
        }
        if (b.wait > 0f) { b.wait -= dt; return }
        b.vy -= G * dt; b.y += b.vy * dt
        if (b.y <= b.ty) {
            b.y = b.ty; val v = -b.vy
            if (v > 7f) { b.vy = v * 0.17f; land(b, v) } else { if (b.vy != 0f && v > 2.6f && v < 7f && b.squash == 0f) land(b, v); b.vy = 0f; b.moving = false; b.rot = b.lean }
        } else b.rot = b.lean + (b.rot - b.lean) * exp(-dt * 5f)
    }
    private fun land(b: Bit, v: Float) {
        b.squashV = -min(v, 24f) * 0.105f - 0.3f
        if (!landed) { landed = true; news.add(News(Cue.LAND, falling)) }
        if (b.flavour == Flavour.EMBER && b.order != -1) { b.order = -1; news.add(News(Cue.EMBER)); repeat(9) { dust.spark(b.x + (rnd.nextFloat() - 0.5f), b.y, rnd) } }
        if (v > 9f) repeat(2) { dust.crumb(b.x + (rnd.nextFloat() - 0.5f) * 1.3f, b.y - 0.80f, 1.5f, 0.07f, rnd, Dust.CRUMB) }
    }

    /** Casse un biscuit : six éclats, et des miettes de la matière qu'il portait. */
    private fun smash(b: Bit, x: Float, y: Float, force: Float, size: Float) {
        for (p in 0 until PARTS) {
            val a = b.rot + (p + 0.5f) * 2f * PI.toFloat() / PARTS; val s = Shard(b.letter, b.flavour, b.look, p, x, y, size * 0.92f); val v = force * (0.55f + rnd.nextFloat() * 0.7f)
            s.vx = cos(a) * v; s.vy = sin(a) * v + force * 0.75f; s.rot = b.rot; s.spin = (rnd.nextFloat() - 0.5f) * 14f; s.life = 0.75f + rnd.nextFloat() * 0.35f; shards += s
        }
        repeat(9) { dust.crumb(x, y, force * 1.25f, 0.10f + rnd.nextFloat() * 0.09f, rnd, Dust.CRUMB) }; repeat(3) { dust.crumb(x, y, force * 1.2f, 0.12f, rnd, Dust.CHIP) }
        if (b.flavour == Flavour.EMBER) repeat(8) { dust.spark(x, y, rnd) }
        if (b.flavour == Flavour.MINT) repeat(6) { dust.snow(x, y, rnd) }
    }
    /** Pluie de miettes dorées : un lieu passé, un mot énorme. */
    @Synchronized fun feast(n: Int) { warm = 1f; repeat(n) { dust.glint(mouthX + (rnd.nextFloat() - 0.5f) * 5f, mouthY + (rnd.nextFloat() - 0.3f) * 3f, rnd) } }

    companion object {
        const val NONE = -99f
        const val PARTS = 6
        private const val G = 58f; private const val FLY = 0.40f; private const val STEP = 0.085f
        const val BURN = 0.62f; private const val BURN_AT = 0.34f
        /** Temps que met un mot de [n] lettres pour être avalé, en millisecondes. */
        fun mealMs(n: Int) = ((n - 1) * STEP + FLY) * 1000f
        private fun toward(v: Float, to: Float, by: Float) = if (v < to) min(to, v + by) else max(to, v - by)
        /** Le bord d'un éclat : l'angle de la coupure et sa cassure à mi-chemin, toujours les mêmes. */
        val CUT = floatArrayOf(0.10f, -0.16f, 0.13f, -0.08f, 0.17f, -0.12f)
        val HALF = sqrt(0.75f)
    }
}

/** Tout ce qui vole en petit : miettes, éclats de chocolat, givre, étincelles, vapeur, poussière dans la lumière. Aucun objet créé en jeu. */
internal class Dust(val size: Int) {
    val kind = IntArray(size) { -1 }; val x = FloatArray(size); val y = FloatArray(size); val vx = FloatArray(size); val vy = FloatArray(size); val rot = FloatArray(size); val spin = FloatArray(size); val r = FloatArray(size); val life = FloatArray(size); val span = FloatArray(size); val look = IntArray(size)
    private var at = 0; private var afloat = 0
    fun clear() { kind.fill(-1); afloat = 0 }
    private fun put(k: Int, px: Float, py: Float, ux: Float, uy: Float, radius: Float, time: Float, rnd: Random): Int {
        for (n in 0 until size) { at = (at + 1) % size; if (kind[at] < 0) break }
        if (kind[at] == MOTE) afloat--
        kind[at] = k; x[at] = px; y[at] = py; vx[at] = ux; vy[at] = uy; r[at] = radius; life[at] = time; span[at] = time; rot[at] = rnd.nextFloat() * 6.28f; spin[at] = (rnd.nextFloat() - 0.5f) * 12f; look[at] = rnd.nextInt(4); return at
    }
    fun crumb(px: Float, py: Float, force: Float, radius: Float, rnd: Random, k: Int) { val a = rnd.nextFloat() * 6.28f; val v = force * (0.35f + rnd.nextFloat()); put(k, px, py, cos(a) * v, sin(a) * v * 0.8f + force * 0.6f, radius, 0.7f + rnd.nextFloat() * 0.5f, rnd) }
    fun snow(px: Float, py: Float, rnd: Random) { put(SNOW, px, py, (rnd.nextFloat() - 0.5f) * 5f, 1.5f + rnd.nextFloat() * 4f, 0.07f + rnd.nextFloat() * 0.09f, 0.6f + rnd.nextFloat() * 0.5f, rnd) }
    fun spark(px: Float, py: Float, rnd: Random) { put(SPARK, px, py, (rnd.nextFloat() - 0.5f) * 1.6f, 1.2f + rnd.nextFloat() * 2.2f, 0.035f + rnd.nextFloat() * 0.04f, 0.5f + rnd.nextFloat() * 0.7f, rnd) }
    fun steam(px: Float, py: Float, rnd: Random) { put(STEAM, px, py, (rnd.nextFloat() - 0.5f) * 1.2f, 1.0f + rnd.nextFloat() * 1.4f, 0.30f + rnd.nextFloat() * 0.35f, 0.8f + rnd.nextFloat() * 0.6f, rnd) }
    fun glint(px: Float, py: Float, rnd: Random) { put(GLINT, px, py, (rnd.nextFloat() - 0.5f) * 3f, 1f + rnd.nextFloat() * 4f, 0.05f + rnd.nextFloat() * 0.06f, 1.0f + rnd.nextFloat() * 1.1f, rnd) }
    /** Quelques grains de farine flottent toujours dans la lumière. */
    fun motes(n: Int, dt: Float, rnd: Random) { if (afloat < n && rnd.nextFloat() < dt * 3f) { afloat++; put(MOTE, (rnd.nextFloat() - 0.5f) * 13f, rnd.nextFloat() * 22f - 8f, 0.15f + rnd.nextFloat() * 0.25f, -0.10f - rnd.nextFloat() * 0.2f, 0.03f + rnd.nextFloat() * 0.05f, 7f + rnd.nextFloat() * 6f, rnd) } }
    fun step(dt: Float) {
        for (i in 0 until size) { val k = kind[i]; if (k < 0) continue
            life[i] -= dt; if (life[i] <= 0f) { if (k == MOTE) afloat--; kind[i] = -1; continue }
            when (k) { CRUMB, CHIP, SNOW -> vy[i] -= 30f * dt; GLINT -> { vy[i] -= 5f * dt; vx[i] *= 1f - dt }; SPARK -> vx[i] += sin(life[i] * 11f + i) * 3f * dt; STEAM -> { vy[i] *= 1f - dt; r[i] += dt * 0.45f } }
            x[i] += vx[i] * dt; y[i] += vy[i] * dt; rot[i] += spin[i] * dt }
    }
    companion object { const val CRUMB = 0; const val CHIP = 1; const val SNOW = 2; const val SPARK = 3; const val STEAM = 4; const val GLINT = 5; const val MOTE = 6 }
}
