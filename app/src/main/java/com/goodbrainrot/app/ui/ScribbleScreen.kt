package com.goodbrainrot.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.applyImmersive
import com.goodbrainrot.app.audio.MenuSfx
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.findActivity
import com.goodbrainrot.app.forceImmersive
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

// ===========================================================================
// Gribouillis : le dessin des tout-petits (dès un an et demi). Aucun outil : on pose un doigt, ça dessine, et chaque
// doigt posé a sa couleur. Deux gros boutons : enlever le dernier trait, le remettre (appui long : ils défilent).
// Le grand atelier de dessin (DrawingScreen) reste à côté, pour les plus grands.
// ===========================================================================

/** Les couleurs, dans l'ordre où elles viennent, et la note de chacune (une gamme qui monte puis redescend). */
private val SCRIBBLE_COLORS = longArrayOf(0xFFEF3E4A, 0xFFFF8A1F, 0xFFFFC814, 0xFF45B649, 0xFF14B8B0, 0xFF2C7BE5, 0xFF8347D9, 0xFFF0479B).map { it.toInt() }.toIntArray()
private val SCRIBBLE_NOTES = doubleArrayOf(523.25, 587.33, 659.25, 783.99, 880.0, 1046.5, 880.0, 783.99)

/** Au-delà, un trait continue dans un second morceau : le dessin de chaque image reste léger. */
private const val MAX_POINTS = 1200

/** Un trait de gouache. Les morceaux d'un même geste ont le même [gesture]. */
internal class ScribbleStroke(val color: Int, val width: Float, val gesture: Int, x: Float, y: Float) {
    private val path = Path().apply { moveTo(x, y); lineTo(x + 0.1f, y) }
    private val bounds = RectF(x, y, x, y)
    var lastX = x; private set
    var lastY = y; private set
    var points = 1; private set

    /** Vrai si le point compte (assez loin du précédent). */
    fun add(x: Float, y: Float): Boolean {
        if (hypot(x - lastX, y - lastY) < width * 0.12f) return false
        // la courbe passe par les milieux : aucun angle, même quand le doigt va vite
        path.quadTo(lastX, lastY, (lastX + x) / 2f, (lastY + y) / 2f)
        lastX = x; lastY = y; points++
        bounds.union(x, y)
        return true
    }

    fun end() { path.lineTo(lastX, lastY) }

    fun box() = RectF(bounds).apply { inset(-width, -width) }

    /** Un bord plus foncé, la couleur, puis un reflet : de la peinture épaisse. */
    fun draw(c: Canvas, p: Paint) {
        val base = Color(color)
        p.color = lerp(base, Color(0xFF2A1B4D), 0.26f).toArgb(); p.strokeWidth = width
        c.drawPath(path, p)
        c.save(); c.translate(-width * 0.045f, -width * 0.06f)
        p.color = color; p.strokeWidth = width * 0.84f
        c.drawPath(path, p)
        c.translate(-width * 0.13f, -width * 0.16f)
        p.color = lerp(base, Color.White, 0.52f).toArgb(); p.strokeWidth = width * 0.15f
        c.drawPath(path, p)
        c.restore()
    }
}

/** Les traits finis, dans l'ordre, et ceux qu'on a enlevés. Sans Android : voir ScribbleTest. */
internal class History<T>(private val gesture: (T) -> Int) {
    val done = ArrayList<T>()
    private val undone = ArrayDeque<List<T>>()
    val canUndo get() = done.isNotEmpty()
    val canRedo get() = undone.isNotEmpty()
    fun add(t: T) { done.add(t); undone.clear() }
    /** Enlève le dernier geste, avec tous ses morceaux. */
    fun undo(): List<T> {
        val g = gesture(done.lastOrNull() ?: return emptyList())
        val out = done.filter { gesture(it) == g }
        done.removeAll { gesture(it) == g }
        undone.addLast(out)
        return out
    }
    fun redo(): List<T> = undone.removeLastOrNull().orEmpty().also { done.addAll(it) }
    fun clear() { done.clear(); undone.clear() }
}

/** Par enfant : il a déjà gribouillé (étape de l'aventure). */
internal const val SCRIBBLED = "scribbled"

/**
 * La feuille, gardée tant que l'appli tourne : on la retrouve en revenant. Tout est noté dans le sens naturel de
 * l'appareil : quand on le tourne, le dessin reste collé à la vitre au lieu de sauter.
 */
private object Scribble {
    val history = History<ScribbleStroke> { it.gesture }
    val live = LinkedHashMap<PointerId, ScribbleStroke>()
    var sheet: Bitmap? = null; private set
    /** Lu au dessin : sa hausse redessine la feuille. */
    var frame by mutableIntStateOf(0)
    var canUndo by mutableStateOf(false); private set
    var canRedo by mutableStateOf(false); private set
    private var canvas: Canvas? = null
    private var owner = ""
    private var gestures = 0
    private var firstGesture = 0; private var noted = false
    private var next = 0
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val wipe = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }

    /** La feuille de l'enfant qui joue, à la taille de l'écran (sens naturel). */
    fun open(w: Int, h: Int) {
        val child = Profiles.current().id
        if (child != owner) { owner = child; history.clear(); sheet = null }
        noted = false; firstGesture = gestures
        val s = sheet
        if (s == null || s.width != w || s.height != h) {
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            canvas = Canvas(b).also { c -> history.done.forEach { it.draw(c, paint) } }
            sheet = b
        }
        changed()
    }

    fun close() { finishAll(); sheet = null; canvas = null }

    fun start(id: PointerId, x: Float, y: Float, unit: Float): Int {
        val k = next++ % SCRIBBLE_COLORS.size
        live[id] = ScribbleStroke(SCRIBBLE_COLORS[k], unit * (20f + 7f * Random.nextFloat()), gestures++, x, y)
        frame++
        return k
    }

    fun move(id: PointerId, x: Float, y: Float) {
        val s = live[id] ?: return
        if (!s.add(x, y)) return
        if (s.points >= MAX_POINTS) { keep(s); live[id] = ScribbleStroke(s.color, s.width, s.gesture, s.lastX, s.lastY) }
        frame++
    }

    fun end(id: PointerId) { live.remove(id)?.let { keep(it) } }
    fun finishAll() { live.keys.toList().forEach { end(it) } }

    private fun keep(s: ScribbleStroke) {
        s.end()
        canvas?.let { s.draw(it, paint) }
        history.add(s)
        // l'aventure le sait dès le troisième geste (noté tout de suite : la carte se relit avant que cet écran soit parti)
        if (s.gesture >= firstGesture + 2 && !noted) { noted = true; if (!ChildData.flag(SCRIBBLED)) ChildData.put(SCRIBBLED to true) }
        changed()
    }

    fun drawLive(c: Canvas) = live.values.forEach { it.draw(c, paint) }

    fun undo() {
        val out = history.undo()
        // seul l'endroit du trait enlevé est repeint, avec les traits qui y passent
        for (s in out) canvas?.let { c ->
            val hole = s.box()
            c.save(); c.clipRect(hole); c.drawPaint(wipe)
            for (o in history.done) if (RectF.intersects(o.box(), hole)) o.draw(c, paint)
            c.restore()
        }
        if (out.isNotEmpty()) changed()
    }

    fun redo() {
        val back = history.redo()
        for (s in back) canvas?.let { s.draw(it, paint) }
        if (back.isNotEmpty()) changed()
    }

    private fun changed() { canUndo = history.canUndo; canRedo = history.canRedo; frame++ }
}

/** Sens naturel de l'appareil → écran, pour un écran de [w] x [h] tourné de [turn] quarts de tour. */
internal fun scribblePoint(x: Float, y: Float, w: Float, h: Float, turn: Int): Pair<Float, Float> = when (turn) {
    // l'inverse : un point de l'écran, dans le sens naturel
    1 -> (h - y) to x
    2 -> (w - x) to (h - y)
    3 -> y to (w - x)
    else -> x to y
}

private fun toScreen(m: Matrix, w: Float, h: Float, turn: Int) {
    m.reset()
    when (turn) {
        1 -> { m.setRotate(-90f); m.postTranslate(0f, h) }
        2 -> { m.setRotate(180f); m.postTranslate(w, h) }
        3 -> { m.setRotate(90f); m.postTranslate(w, 0f) }
    }
}

/** Une goutte de peinture qui saute quand le doigt se pose. */
private class Drop(val x: Float, val y: Float, val vx: Float, val vy: Float, val r: Float, val color: Color, val born: Long)
private const val DROP_MS = 520f

/** Le papier : crème, un peu plus clair au milieu. */
private val SHEET_LIGHT = Color(0xFFFFFDF6)
private val SHEET_EDGE = Color(0xFFF6EBD6)

@Composable
fun ScribbleScreen(onBack: () -> Unit) {
    val view = LocalView.current
    // plein écran : une main posée au bord ne fait pas sortir du jeu
    val activity = LocalContext.current.findActivity()
    DisposableEffect(Unit) {
        forceImmersive = true
        activity?.applyImmersive(true)
        onDispose {
            forceImmersive = false
            activity?.applyImmersive(Settings.babyMode.value)
            Scribble.close()
        }
    }
    Box(Modifier.bleed().fillMaxSize()) {
        ScribbleSheet { view.display?.rotation ?: 0 }
        Row(Modifier.fillMaxWidth().unbleed().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            BackButton(onBack = onBack)
            Spacer(Modifier.weight(1f))
            TurnKey(true, Scribble.canUndo) { SoundEngine.playUndo(); Scribble.undo() }
            TurnKey(false, Scribble.canRedo) { MenuSfx.tap("create"); Scribble.redo() }
        }
    }
}

/** Un gros bouton de verre ; tenu appuyé, il recommence tout seul. */
@Composable
private fun TurnKey(back: Boolean, enabled: Boolean, act: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val label = stringResource(if (back) R.string.draw_undo else R.string.draw_redo)
    LaunchedEffect(pressed) {
        if (!pressed) return@LaunchedEffect
        delay(550)
        while (if (back) Scribble.canUndo else Scribble.canRedo) { act(); delay(130) }
    }
    // (toujours touchable, même vide : sinon le doigt dessinerait dessous)
    Box(
        Modifier.padding(5.dp).size(62.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f; val s = if (pressed && enabled) 0.9f else 1f; scaleX = s; scaleY = s }
            .menuGlass(20.dp)
            .clickable(touch, null, role = Role.Button) { if (enabled) act() }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) { androidx.compose.foundation.Canvas(Modifier.size(34.dp)) { turnIcon(back, QuizInk) } }
}

@Composable
@OptIn(ExperimentalComposeUiApi::class)
private fun ScribbleSheet(rotation: () -> Int) {
    val density = LocalDensity.current.density
    val label = stringResource(R.string.activity_scribble)
    val drops = remember { ArrayList<Drop>() }
    var clock by remember { mutableStateOf(0L) }
    var splash by remember { mutableIntStateOf(0) }
    val matrix = remember { Matrix() }
    // l'horloge ne tourne que tant qu'une goutte vole
    LaunchedEffect(Unit) {
        snapshotFlow { splash }.collect {
            while (drops.isNotEmpty()) withFrameNanos { clock = System.nanoTime() / 1_000_000; drops.removeAll { d -> clock - d.born > DROP_MS } }
        }
    }
    androidx.compose.foundation.Canvas(
        Modifier.fillMaxSize().systemGestureExclusion().semantics { contentDescription = label }.pointerInput(Unit) {
            awaitPointerEventScope {
                try {
                    while (true) {
                        val e = awaitPointerEvent()
                        val turn = rotation()
                        val w = size.width.toFloat(); val h = size.height.toFloat()
                        for (c in e.changes) {
                            fun at(o: Offset) = scribblePoint(o.x, o.y, w, h, turn)
                            if (c.changedToDownIgnoreConsumed()) {
                                val (x, y) = at(c.position)
                                val k = Scribble.start(c.id, x, y, density)
                                SoundEngine.playXylo(SCRIBBLE_NOTES[k], 420, 0.35f)
                                val now = System.nanoTime() / 1_000_000
                                val a0 = Random.nextFloat() * 6.28f
                                repeat(9) { i ->
                                    val a = a0 + i * 2f * PI.toFloat() / 9f; val v = density * (34f + 34f * Random.nextFloat())
                                    drops.add(Drop(c.position.x, c.position.y, v * cos(a), v * sin(a), density * (3f + 3.5f * Random.nextFloat()), Color(SCRIBBLE_COLORS[k]), now))
                                }
                                splash++
                            } else {
                                // tous les points relevés entre deux images : un geste rapide reste rond
                                for (p in c.historical) at(p.position).let { Scribble.move(c.id, it.first, it.second) }
                                at(c.position).let { Scribble.move(c.id, it.first, it.second) }
                                if (!c.pressed) Scribble.end(c.id)
                            }
                            c.consume()
                        }
                    }
                } finally { Scribble.finishAll() }      // (l'écran s'en va sous le doigt)
            }
        }
    ) {
        Scribble.frame
        val turn = rotation()
        val across = turn % 2 == 1
        val nw = (if (across) size.height else size.width).toInt(); val nh = (if (across) size.width else size.height).toInt()
        if (Scribble.sheet.let { it == null || it.width != nw || it.height != nh }) androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { Scribble.open(nw, nh) }
        drawRect(Brush.radialGradient(listOf(SHEET_LIGHT, SHEET_EDGE), center, size.maxDimension * 0.72f))
        toScreen(matrix, size.width, size.height, turn)
        drawIntoCanvas { cv ->
            val c = cv.nativeCanvas
            c.save(); c.concat(matrix)
            Scribble.sheet?.let { c.drawBitmap(it, 0f, 0f, null) }
            Scribble.drawLive(c)
            c.restore()
        }
        drawDrops(drops, clock)
    }
}

private fun DrawScope.drawDrops(drops: List<Drop>, clock: Long) {
    for (d in drops) {
        val t = ((clock - d.born) / DROP_MS).coerceIn(0f, 1f)
        val out = 1f - (1f - t) * (1f - t)
        drawCircle(d.color.copy(alpha = 1f - t * t), d.r * (1f - 0.55f * t), Offset(d.x + d.vx * out, d.y + d.vy * out + 26f * density * t * t))
    }
}
