package com.goodbrainrot.app.ui.little

import android.content.Context
import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.ui.QuizGold
import com.goodbrainrot.app.ui.ShapeCandy
import com.goodbrainrot.app.ui.drawSparkle
import com.goodbrainrot.app.ui.fitGrid
import com.goodbrainrot.app.ui.goldStar
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

// ===========================================================================
// La table des « Petites mains » : on attrape une chose, elle se soulève et se balance au bout du doigt ; lâchée au
// bon endroit elle s'y pose toute seule, ailleurs elle revient chez elle en rebondissant. Plusieurs doigts à la fois.
//
// Un jeu ([LittleGame]) dit où sont les places et qui va où ; la table s'occupe du reste (doigts, ressorts, ombres,
// étincelles, main qui montre quand l'enfant hésite). Aucun chronomètre ne se voit, aucune erreur n'est comptée.
// ===========================================================================

/** Rayon minimal pour attraper une chose, même petite (dp). */
private const val GRAB = 40f
/** Sans rien toucher pendant ce temps, une main montre le geste (s) ; plus tôt au tout début. */
private const val SHOW_FIRST = 3.2f
private const val SHOW_NEXT = 9f
private const val SHOW_TIME = 2.3f
/** Après ces essais ratés, la bonne place s'illumine. */
private const val HELP_AFTER = 2

/** Valeur tirée par un ressort. */
internal class Bounce(var v: Float = 0f, private val k: Float = 260f, private val c: Float = 9f) {
    private var speed = 0f
    fun kick(s: Float) { speed += s }
    fun step(dt: Float, target: Float = 0f) { speed += ((target - v) * k - speed * c) * dt; v += speed * dt }
}

/** Vol d'un point à un autre, en cloche de [arc] pixels, avec [turns] tours. */
internal class Flight(val fromX: Float, val fromY: Float, val toX: Float, val toY: Float, val time: Float, val arc: Float, val turns: Float = 0f, val scaleTo: Float, val then: () -> Unit) {
    var t = 0f
    var scaleFrom = 1f
}

/** Une chose à prendre. [name] sert au journal, [say] est dit quand elle est bien placée. */
internal class Toy(val id: Int, val name: String, val say: String = "") {
    lateinit var sprite: Sprite
    var x = 0f; var y = 0f; var vx = 0f; var vy = 0f
    /** Sa place dans le tas ; puis, une fois posée, sa place définitive. */
    var homeX = 0f; var homeY = 0f; var homeRot = 0f; var homeScale = 1f
    var rot = 0f; private var vrot = 0f
    var scale = 0f; private var vscale = 0f
    val squash = Bounce()
    var lift = 0f
    /** Point autour duquel elle se balance, en fraction de sa hauteur (-0.5 : accrochée par le haut). */
    var pivot = 0f
    /** Ressort du balancement : une chose accrochée se balance longtemps. */
    var swing = 14f
    var finger = -1L
    var fx = 0f; var fy = 0f; var gx = 0f; var gy = 0f; var downX = 0f; var downY = 0f; var heldFor = 0f; var travelled = false
    var placed = false
    var misses = 0
    var flight: Flight? = null
    var wait = 0f
    val held get() = finger >= 0

    fun spin(v: Float) { vrot += v }
    fun pop(v: Float) { vscale += v }
    fun jump() { x = homeX; y = homeY; rot = homeRot; scale = homeScale; vx = 0f; vy = 0f; vrot = 0f; vscale = 0f }

    fun step(dt: Float, dp: Float, time: Float, tall: Float) {
        if (wait > 0f) { wait -= dt; return }
        squash.step(dt)
        lift += ((if (held) 1f else if (flight != null) 0.8f else 0f) - lift) * (1f - exp(-dt * 13f))
        var wantRot = homeRot; var wantScale = homeScale
        val f = flight
        if (held) {
            heldFor += dt
            // le décalage pris au premier contact s'efface : la chose vient se tenir juste au-dessus du doigt
            val e = exp(-dt * 9f); gx *= e; gy = gy * e + -tall * (1f - e)
            val px = x; val k = 1f - exp(-dt * 30f)
            x += (fx + gx - x) * k; y += (fy + gy - y) * k
            vx += ((x - px) / dt - vx) * 0.35f
            vy = 0f
            wantRot = (vx / dp * 0.045f).coerceIn(-26f, 26f)
            wantScale = 1.12f
        } else if (f != null) {
            f.t = (f.t + dt / f.time).coerceAtMost(1f)
            val u = f.t
            x = f.fromX + (f.toX - f.fromX) * u
            y = f.fromY + (f.toY - f.fromY) * u - 4f * f.arc * u * (1f - u)
            if (f.turns != 0f) rot = homeRot + f.turns * 360f * u
            wantScale = f.scaleFrom + (f.scaleTo - f.scaleFrom) * u
            if (u >= 1f) { flight = null; vx = 0f; vy = 0f; f.then() }
        } else {
            val bob = if (placed) 0f else sin(time * 1.9f + id * 1.7f) * 2.2f * dp
            vx += ((homeX - x) * 150f - vx * 15f) * dt; vy += ((homeY + bob - y) * 150f - vy * 15f) * dt
            x += vx * dt; y += vy * dt
            if (!placed) wantRot += sin(time * 1.3f + id * 2.1f) * 1.8f
        }
        vrot += ((wantRot - rot) * 130f - vrot * (if (placed) swing * 0.32f else swing)) * dt; rot += vrot * dt
        vscale += ((wantScale - scale) * 300f - vscale * 19f) * dt; scale += vscale * dt
    }
}

/** [box] : la place libre pour jouer, sous (ou à côté de) l'en-tête. */
internal class Area(val w: Float, val h: Float, val dp: Float, val box: Rect) { val land = w > h }

internal abstract class LittleGame {
    val toys = ArrayList<Toy>()
    lateinit var area: Area
    lateinit var table: TableFx
    val dp get() = area.dp
    fun isLaidOut() = ::area.isInitialized

    /** Lit les images, hors du fil d'affichage. */
    open suspend fun load(context: Context) {}
    /** Place tout ; rappelé quand l'écran tourne (les choses déjà posées restent posées). */
    protected abstract fun arrange()
    fun layout(a: Area) { area = a; arrange(); for (t in toys) t.jump() }

    open fun DrawScope.back(time: Float) {}
    /** Une chose déjà posée. */
    open fun DrawScope.settled(t: Toy) = toy(t, dp)
    open fun DrawScope.front(time: Float) {}
    open fun step(dt: Float) {}

    /** La place sous [t], ou -1. */
    abstract fun placeUnder(t: Toy): Int
    abstract fun fits(t: Toy, place: Int): Boolean
    /** [t] est lâchée à sa bonne place [place]. */
    abstract fun land(t: Toy, place: Int)
    /** Mauvaise place : la place dit non, [t] repart chez elle. */
    open fun refuse(t: Toy, place: Int) {}
    /** Où [t] doit aller (pour la main qui montre et les lueurs). */
    abstract fun goal(t: Toy): Offset
    /** On a touché le décor : une place, une chose déjà posée. */
    open fun poke(x: Float, y: Float): Boolean = toys.lastOrNull { it.placed && it.flight == null && hypot(it.x - x, it.y - y) < maxOf(it.sprite.w, it.sprite.h) * 0.5f * it.scale }?.let { it.squash.kick(3.2f); it.spin(160f); true } ?: false
    /** Durée de la fête quand tout est en place (s). */
    open val party = 1.9f
    open fun partyStarts() { toys.forEachIndexed { i, t -> table.later(0.07f * i) { t.squash.kick(4.5f); t.spin(if (i % 2 == 0) 170f else -170f) } } }

    /** Les choses à prendre, rangées dans [r] à la plus grande taille possible (jamais plus que leur vraie taille). */
    protected fun tray(r: Rect, items: List<Toy>, cellW: Float, cellH: Float, gap: Float = 10f * dp, minCols: Int = if (items.size > 3) 2 else 1) {
        if (items.isEmpty()) return
        val f = fitGrid(items.size, r.width, r.height, gap, cellW / cellH, cellW, minCols)
        val rows = items.chunked(f.cols)
        val h = rows.size * f.h + (rows.size - 1) * gap
        // les choses s'étalent dans la largeur : plus faciles à attraper une par une
        rows.forEachIndexed { i, row ->
            val air = minOf((r.width - row.size * f.w) / (row.size + 1), 34f * dp)
            val w = row.size * f.w + (row.size - 1) * air
            row.forEachIndexed { k, t ->
                if (!t.placed) {
                    t.homeX = r.center.x - w / 2f + k * (f.w + air) + f.w / 2f; t.homeY = r.center.y - h / 2f + i * (f.h + gap) + f.h / 2f
                    t.homeScale = f.w / cellW; t.homeRot = ((t.id * 37) % 9 - 4) * 1.7f
                }
            }
        }
    }
}

/** Pose [t] sur le dessin : son ombre s'éloigne quand elle se soulève. */
internal fun DrawScope.toy(t: Toy, dp: Float, alpha: Float = 1f) {
    if (t.wait > 0f || t.scale < 0.02f) return
    val s = t.sprite; val q = t.squash.v.coerceIn(-0.4f, 0.4f)
    val fall = (2.5f + 15f * t.lift) * dp
    fun DrawScope.at(dx: Float, dy: Float, k: Float, draw: DrawScope.() -> Unit) = withTransform({
        translate(t.x + dx, t.y + dy); rotate(t.rot, Offset(0f, t.pivot * s.h * t.scale))
        scale(t.scale * k * (1f + q * 0.6f), t.scale * k * (1f - q), Offset(0f, s.h * t.scale * (if (t.pivot < 0f) -0.5f else 0.5f)))
    }, draw)
    at(fall * 0.3f, fall, 1f) { drawImage(s.shadow, Offset(-s.w / 2f, -s.h / 2f) + s.shadowAt, alpha = (0.40f - 0.16f * t.lift) * alpha) }
    at(0f, 0f, 1f) { drawImage(s.image, Offset(-s.w / 2f - s.pad, -s.h / 2f - s.pad), alpha = alpha) }
}

private enum class BitKind { SPARK, PAPER, HEART, STAR }
private class Bit(var x: Float, var y: Float, var vx: Float, var vy: Float, val life: Float, val size: Float, val color: Color, val kind: BitKind) { var t = 0f }

/** Ce que les jeux demandent à la table : étincelles, sons, gestes différés. */
internal class TableFx {
    private val bits = ArrayList<Bit>()
    private val timers = ArrayList<Pair<Float, () -> Unit>>()
    var dp = 1f
    var time = 0f
    private var note = 0

    fun later(s: Float, what: () -> Unit) { timers.add(time + s to what) }

    /** Une gerbe à la bonne place : étincelles et petits cœurs. */
    fun burst(x: Float, y: Float, big: Float = 1f) {
        repeat((12 * big).toInt()) {
            val o = around(Offset.Zero, (90f + Random.nextFloat() * 150f) * dp * big, it, (12 * big).toInt(), Random.nextFloat())
            bits.add(Bit(x, y, o.x, o.y - 70f * dp, 0.5f + Random.nextFloat() * 0.4f, (6f + Random.nextFloat() * 7f) * dp, if (it % 3 == 0) Color.White else QuizGold, if (it % 4 == 1) BitKind.STAR else BitKind.SPARK))
        }
    }
    fun hearts(x: Float, y: Float) = repeat(5) {
        bits.add(Bit(x + (it - 2) * 9f * dp, y, (it - 2) * 26f * dp, -(120f + Random.nextFloat() * 70f) * dp, 1.1f, (15f + Random.nextFloat() * 9f) * dp, Color(0xFFFF6B8B), BitKind.HEART))
    }
    /** Tout est en place : des papiers de couleur jaillissent des deux côtés. */
    fun confetti(a: Area) = repeat(64) {
        val left = it % 2 == 0
        bits.add(Bit(if (left) 0f else a.w, a.h * (0.55f + Random.nextFloat() * 0.25f), (if (left) 1 else -1) * (0.15f + Random.nextFloat() * 0.75f) * a.w, -(0.75f + Random.nextFloat() * 0.9f) * a.h,
            1.6f + Random.nextFloat() * 0.8f, (5f + Random.nextFloat() * 5f) * dp, ShapeCandy[it % ShapeCandy.size], BitKind.PAPER))
    }

    /** Chaque chose posée ajoute une note : la gamme monte jusqu'à la fin de la manche. */
    fun ding() { SoundEngine.playXylo(SCALE[note.coerceAtMost(SCALE.size - 1)], 700, 0.7f); note++ }
    fun knock(rate: Float = 1f, volume: Float = 0.8f) { Sfx.play("mn_devine_${1 + Random.nextInt(4)}", volume, rate) }
    fun plop(rate: Float = 1f, volume: Float = 0.8f) { Sfx.play("mn_create_${1 + Random.nextInt(4)}", volume, rate) }
    fun rubber(rate: Float = 1f, volume: Float = 0.55f) { Sfx.play("mn_home_${1 + Random.nextInt(4)}", volume, rate) }
    fun thud(rate: Float = 1f, volume: Float = 0.5f) { Sfx.play("vv_thud", volume, rate) }

    fun step(dt: Float) {
        time += dt
        val due = timers.filter { it.first <= time }
        if (due.isNotEmpty()) { timers.removeAll(due); due.forEach { it.second() } }
        val drag = exp(-dt * 1.9f)
        for (b in bits) { b.t += dt; b.vx *= drag; b.vy = b.vy * drag + (if (b.kind == BitKind.HEART) 0f else 520f * dp) * dt; b.x += b.vx * dt; b.y += b.vy * dt }
        bits.removeAll { it.t >= it.life }
    }

    fun DrawScope.draw() {
        for (b in bits) {
            val u = b.t / b.life; val a = ((1f - u) * 2.2f).coerceAtMost(1f); val c = Offset(b.x, b.y)
            when (b.kind) {
                BitKind.SPARK -> drawSparkle(c, b.size * (1f - u * u), b.color)
                BitKind.STAR -> drawPath(goldStar(c, b.size * (1f - u * u)), b.color)
                BitKind.HEART -> drawPath(heartPath(c, b.size * (0.7f + 0.5f * u)), b.color, alpha = a)
                BitKind.PAPER -> withTransform({ translate(b.x, b.y); rotate(b.t * 260f + b.size * 40f, Offset.Zero); scale(1f, abs(sin(b.t * 7f + b.size)).coerceAtLeast(0.2f), Offset.Zero) }) {
                    drawRoundRect(b.color, Offset(-b.size, -b.size * 0.6f), Size(b.size * 2f, b.size * 1.2f), CornerRadius(b.size * 0.25f), alpha = a)
                }
            }
        }
    }

    private companion object { val SCALE = listOf(523.25, 587.33, 659.26, 783.99, 880.0, 1046.5, 1174.66, 1318.51, 1567.98, 1760.0, 2093.0) }
}

private class Table(val game: LittleGame, val firstEver: Boolean, private val context: Context) {
    val fx = TableFx().also { game.table = it }
    private val a get() = game.area
    private var idle = 0f
    private var touched = false
    private var showing: Toy? = null
    private var showT = 0f
    var done = false; private set
    private var stillFor = 0f

    fun arrive() { game.toys.forEachIndexed { i, t -> t.scale = 0f; t.wait = 0.25f + 0.09f * i; if (!t.placed) t.y -= 40f * a.dp } }

    fun step(dt: Float) {
        fx.dp = a.dp
        fx.step(dt); game.step(dt)
        for (t in game.toys) t.step(dt, a.dp, fx.time, minOf(t.sprite.h * 0.30f, 34f * a.dp))
        if (game.toys.any { it.held }) { idle = 0f; showing = null } else idle += dt
        // une hésitation : la main prend une chose et montre où elle va
        val s = showing
        if (s != null) { showT += dt; if (showT > SHOW_TIME || s.placed) { showing = null; idle = 0f } }
        else if (!done && idle > (if (firstEver && !touched) SHOW_FIRST else SHOW_NEXT)) {
            showing = game.toys.filter { !it.placed && it.flight == null }.let { l -> l.maxByOrNull { it.misses * 10 - it.id } }; showT = 0f
            if (showing == null) idle = 0f
        }
        stillFor = if (game.toys.all { it.placed && it.flight == null }) stillFor + dt else 0f
        if (!done && stillFor > 0.45f) {
            done = true
            fx.confetti(a); game.partyStarts(); SoundEngine.playVictory(); Haptics.success(context)
        }
    }

    fun down(id: Long, x: Float, y: Float) {
        touched = true; idle = 0f; showing = null
        if (done) { game.poke(x, y); return }
        val t = game.toys.filter { !it.placed && !it.held && it.flight == null && it.wait <= 0f }
            .map { it to hypot(it.x - x, it.y - y) - maxOf(it.sprite.w, it.sprite.h) * 0.5f * it.scale }
            .filter { it.second < maxOf(6f * a.dp, GRAB * a.dp - maxOf(it.first.sprite.w, it.first.sprite.h) * 0.5f * it.first.scale) }
            .minByOrNull { it.second }?.first
        if (t == null) { if (game.poke(x, y)) { fx.rubber(1.1f); Haptics.tap(context) }; return }
        t.finger = id; t.fx = x; t.fy = y; t.downX = x; t.downY = y; t.gx = t.x - x; t.gy = t.y - y; t.heldFor = 0f; t.travelled = false
        t.pop(3.5f); t.squash.kick(-3f)
        game.toys.remove(t); game.toys.add(t)      // elle passe au-dessus des autres
        fx.rubber(1.15f + Random.nextFloat() * 0.15f); Haptics.tap(context)
    }

    fun move(id: Long, x: Float, y: Float) {
        val t = game.toys.firstOrNull { it.finger == id } ?: return
        t.fx = x; t.fy = y
        if (hypot(x - t.downX, y - t.downY) > 12f * a.dp) t.travelled = true
    }

    fun up(id: Long, cancelled: Boolean) {
        val t = game.toys.firstOrNull { it.finger == id } ?: return
        t.finger = -1L
        // un toucher sans glisser : la main montre tout de suite où va cette chose
        if (!t.travelled && !cancelled) { t.spin(190f); t.squash.kick(3f); showing = t; showT = 0f; return }
        // le doigt va plus vite que la chose : on juge là où il s'est levé
        t.x = t.fx + t.gx; t.y = t.fy + t.gy
        val place = if (cancelled) -1 else game.placeUnder(t)
        if (place >= 0 && game.fits(t, place)) {
            game.land(t, place)
            if (t.say.isNotEmpty()) fx.later(0.45f) { Tts.speak(t.say) }
        }
        else if (place >= 0) { t.misses++; game.refuse(t, place) }
        else fx.rubber(0.8f, 0.3f)
    }

    fun DrawScope.draw() {
        with(game) { back(fx.time) }
        for (t in game.toys) if (t.placed && t.flight == null) with(game) { settled(t) }
        with(game) { front(fx.time) }
        // la bonne place s'illumine pour une chose tenue après plusieurs essais
        for (t in game.toys) if (t.held && t.misses >= HELP_AFTER) glow(game.goal(t), 1f)
        for (t in game.toys) if (!t.placed && !t.held && t.flight == null) toy(t, a.dp)
        for (t in game.toys) if (t.flight != null) toy(t, a.dp)
        for (t in game.toys) if (t.held) toy(t, a.dp)
        showing?.let { show(it) }
        with(fx) { draw() }
    }

    private fun DrawScope.glow(c: Offset, k: Float) {
        val p = 0.5f + 0.5f * sin(fx.time * 6f)
        for (i in 0 until 8) drawSparkle(around(c, (34f + 10f * p) * a.dp, i, 8, fx.time * 0.9f), (7f + 4f * p) * a.dp * k, if (i % 2 == 0) Color.White else QuizGold)
    }

    /** La main prend l'image de [t], la porte jusqu'à sa place et s'efface. */
    private fun DrawScope.show(t: Toy) {
        val u = showT / SHOW_TIME; val to = game.goal(t)
        val go = ((u - 0.18f) / 0.55f).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
        val x = t.homeX + (to.x - t.homeX) * go; val y = t.homeY + (to.y - t.homeY) * go - sin(go * PI.toFloat()) * 26f * a.dp
        val alpha = minOf(u / 0.1f, (1f - u) / 0.15f, 1f).coerceAtLeast(0f)
        val s = t.sprite; val k = t.homeScale + (1f - t.homeScale) * go
        withTransform({ translate(x, y); scale(k, k, Offset.Zero) }) { drawImage(s.image, Offset(-s.w / 2f - s.pad, -s.h / 2f - s.pad), alpha = alpha * 0.55f) }
        if (go >= 1f) glow(to, alpha)
        paperHand(Offset(x, y + s.h * k * 0.12f), 62f * a.dp, alpha)
    }

    /** Pour les essais automatiques : adb shell setprop log.tag.LittleTable DEBUG */
    fun journal() {
        if (Log.isLoggable("LittleTable", Log.DEBUG)) for (t in game.toys.sortedBy { it.id }) if (!t.placed) game.goal(t).let { Log.d("LittleTable", "${t.id} ${t.name} ${t.homeX.toInt()} ${t.homeY.toInt()} ${it.x.toInt()} ${it.y.toInt()}") }
    }
}

/**
 * La table de jeu. [boxOf] : la place libre selon la taille de l'écran (l'en-tête est posé par-dessus). [firstEver] : la
 * main montre le geste plus tôt. [onDone] : tout est en place et la fête est finie.
 */
@Composable
internal fun LittleTable(game: LittleGame, firstEver: Boolean, modifier: Modifier, boxOf: (Float, Float, Float) -> Rect, onDone: () -> Unit) {
    val context = LocalContext.current
    val table = remember(game) { Table(game, firstEver, context) }
    var ready by remember(game) { mutableStateOf(false) }
    val finish by rememberUpdatedState(onDone)
    BoxWithConstraints(modifier) {
        val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat(); val dp = LocalDensity.current.density
        LaunchedEffect(game) { game.load(context); ready = true }
        if (!ready) return@BoxWithConstraints
        remember(game, w, h, dp) {
            val first = !game.isLaidOut()
            // l'écran tourne en plein vol : tout arrive d'un coup à destination
            for (t in game.toys) { t.finger = -1L; while (true) { val f = t.flight ?: break; t.flight = null; f.then() } }
            game.layout(Area(w, h, dp, boxOf(w, h, dp)))
            if (first) table.arrive()
            table.journal()
        }
        var tick by remember(game) { mutableLongStateOf(0L) }
        LaunchedEffect(game) {
            var last = 0L
            while (true) withFrameNanos { t ->
                val dt = if (last == 0L) 0.016f else ((t - last) / 1e9f).coerceIn(0.001f, 0.05f)
                last = t
                // deux petits pas plutôt qu'un grand : les ressorts restent stables à 30 images par seconde
                table.step(dt / 2f); table.step(dt / 2f)
                tick = t
            }
        }
        LaunchedEffect(game) {
            while (!table.done) delay(60)
            delay((game.party * 1000f).toLong())
            finish()
        }
        Canvas(Modifier.fillMaxSize().pointerInput(game) {
            awaitPointerEventScope {
                try {
                    while (true) for (c in awaitPointerEvent().changes) {
                        val p = c.position
                        if (c.changedToDown()) table.down(c.id.value, p.x, p.y)
                        else if (c.changedToUp()) { table.move(c.id.value, p.x, p.y); table.up(c.id.value, false) }
                        else if (c.pressed) table.move(c.id.value, p.x, p.y)
                        c.consume()
                    }
                } finally { for (t in game.toys.toList()) if (t.held) table.up(t.finger, true) }
            }
        }) {
            tick       // seul le dessin est rejoué à chaque image
            with(table) { draw() }
        }
    }
}
