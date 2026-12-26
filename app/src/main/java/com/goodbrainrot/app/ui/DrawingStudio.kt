package com.goodbrainrot.app.ui

import android.graphics.Paint
import android.graphics.Rect
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.ui.alive.aliveIcon
import com.goodbrainrot.app.audio.MenuSfx
import com.goodbrainrot.app.audio.SoundEngine
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

// ===========================================================================
// La feuille et ses outils. La feuille garde ses proportions (3 x 4) ; les outils se rangent dessous ou à côté, là où
// ils lui laissent le plus de place.
// ===========================================================================

/** Où vont les outils : dessous, dessous avec les tailles sur le côté, à côté, à côté avec les boutons en colonne. */
private enum class Place { UNDER, UNDER_SIZES_SIDE, SIDE, SIDE_BAR_COLUMN }

/** Mesures en dp. */
private class Plan(val place: Place, val page: Size, val tool: Float, val swatch: Float, val sizes: Float, val rows: Int)

private const val BAR = 60f
private const val GAP = 8f
/** Marge de papier autour du dessin. */
private const val RIM = 7f

private fun plan(w: Float, h: Float, ratio: Float): Plan {
    val big = minOf(w, h) >= 600f
    val rows = if (h >= 700f) 2 else 1
    val swatch = if (big) 54f else 42f
    val sizes = if (big) 58f else 44f
    val row = minOf(if (big) 72f else 52f, (w - 2 * GAP - 12f) / 7f)
    val col = if (big) 66f else 46f
    fun fit(pw: Float, ph: Float): Size { val fw = pw - 2 * RIM; val fh = ph - 2 * RIM; val k = minOf(fw, fh * ratio).coerceAtLeast(40f); return Size(k, k / ratio) }
    val tray = row + rows * swatch + 16f + 2 * GAP
    val panel = 4 * col + 16f + 3 * GAP
    return listOf(
        Plan(Place.UNDER, fit(w - 2 * GAP, h - BAR - tray - sizes), row, swatch, sizes, rows),
        Plan(Place.UNDER_SIZES_SIDE, fit(w - 3 * GAP - sizes, h - BAR - tray), row, swatch, sizes, rows),
        Plan(Place.SIDE, fit(w - panel, h - BAR - GAP), col, swatch, sizes, 1),
        Plan(Place.SIDE_BAR_COLUMN, fit(w - panel - BAR, h - 2 * GAP), col, swatch, sizes, 1)
    ).maxBy { it.page.width }
}

@Composable
internal fun DrawingStudio(doc: DrawDoc) {
    var asking by remember(doc) { mutableStateOf(false) }
    BackHandler(asking) { asking = false }
    val leave = { SoundEngine.playUi(); Atelier.leaveSheet() }
    val wipe = { if (doc.canUndo || !doc.isBlank) asking = true }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val p = remember(maxWidth, maxHeight, doc) { plan(maxWidth.value, maxHeight.value, doc.w / doc.h.toFloat()) }
        val sheet: @Composable () -> Unit = {
            Box(contentAlignment = Alignment.Center) {
                Box(Modifier.quizPaper(11, 9.dp, lift = 6.dp).padding(RIM.dp)) { Sheet(doc, Modifier.size(p.page.width.dp, p.page.height.dp)) }
                if (DrawingStore.full.value) QuizText(
                    stringResource(R.string.draw_full), maxSp = 15f, maxLines = 4, weight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp).widthIn(max = 340.dp).menuGlass(16.dp).padding(horizontal = 14.dp, vertical = 8.dp)
                )
                // (toucher à côté de la question, c'est garder)
                if (asking) Box(Modifier.matchParentSize().clip(RoundedCornerShape(9.dp)).background(Color(0x40503A6A)).clickable(remember { MutableInteractionSource() }, null) { asking = false })
                if (asking) EraseCard(Modifier.widthIn(max = minOf(p.page.width, 340f).dp), onKeep = { asking = false }) { asking = false; SoundEngine.playErase(); doc.clear(); DrawingStore.saveSoon(doc) }
            }
        }
        when (p.place) {
            Place.UNDER, Place.UNDER_SIZES_SIDE -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().height(BAR.dp).padding(end = GAP.dp), verticalAlignment = Alignment.CenterVertically) {
                    BackButton(onBack = leave); Spacer(Modifier.weight(1f)); Actions(doc, wipe)
                }
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(GAP.dp)) {
                    sheet()
                    if (p.place == Place.UNDER_SIZES_SIDE) Column(Modifier.menuGlass(18.dp).width(p.sizes.dp)) {
                        // un tampon se tire par sa poignée : faute de place dessous, les couleurs prennent celle des tailles
                        if (Atelier.tool == DrawTool.STAMP && p.rows == 1) LazyVerticalGrid(GridCells.Fixed(1), Modifier.height((p.page.height * 0.8f).dp)) {
                            items(DRAW_COLORS.indices.sortedBy { it % 2 }) { Swatch(it, p.sizes.dp) }
                        } else Sizes(doc, p.sizes.dp)
                    }
                }
                Column(Modifier.padding(GAP.dp).menuGlass(22.dp).padding(horizontal = 6.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    val stamps = Atelier.tool == DrawTool.STAMP
                    Row { for (t in DrawTool.entries) ToolButton(t, p.tool.dp) }
                    val width = Modifier.widthIn(max = (p.swatch * 15.4f).dp)
                    if (p.place == Place.UNDER) {
                        if (stamps && p.rows == 1) Swatches(1, p.swatch.dp, width.height(p.sizes.dp))
                        else Row(Modifier.height(p.sizes.dp)) { Sizes(doc, p.sizes.dp) }
                    }
                    if (stamps) StampStrip(p.swatch.dp, width)
                    if (!stamps || p.rows > 1) Swatches(if (stamps) 1 else p.rows, p.swatch.dp, width)
                }
            }
            Place.SIDE, Place.SIDE_BAR_COLUMN -> Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                if (p.place == Place.SIDE_BAR_COLUMN) Column(Modifier.width(BAR.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    BackButton(onBack = leave); Spacer(Modifier.weight(1f)); Actions(doc, wipe); Spacer(Modifier.height(GAP.dp))
                }
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (p.place == Place.SIDE) Row(Modifier.fillMaxWidth().height(BAR.dp), verticalAlignment = Alignment.CenterVertically) {
                        BackButton(onBack = leave); Spacer(Modifier.weight(1f)); Actions(doc, wipe)
                    }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { sheet() }
                }
                Column(
                    Modifier.padding(GAP.dp).fillMaxHeight().menuGlass(22.dp).padding(8.dp).width((p.tool * 4).dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    DrawTool.entries.chunked(4).forEach { row ->
                        Row(Modifier.fillMaxWidth()) { row.forEach { ToolButton(it, p.tool.dp) }; if (row.size < 4 && doc.page != null) InsideButton(p.tool.dp) }
                    }
                    Row(Modifier.height(p.sizes.dp)) { Sizes(doc, p.sizes.dp, inside = false) }
                    if (Atelier.tool == DrawTool.STAMP) {
                        StampGrid(p.tool.dp, Modifier.weight(1f))
                        Swatches(1, p.swatch.dp, Modifier.fillMaxWidth())
                    } else SwatchGrid(p.swatch.dp, Modifier.weight(1f))
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// La feuille
// ---------------------------------------------------------------------------

private val PENTATONIC = doubleArrayOf(523.25, 587.33, 659.25, 783.99, 880.0)
/** Rayon de prise de la poignée d'un tampon, en dp. */
private const val GRIP = 30f

@Composable
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
private fun Sheet(doc: DrawDoc, modifier: Modifier) {
    val context = LocalContext.current
    val spread = remember { Animatable(1f) }
    val reveal = doc.reveal
    LaunchedEffect(reveal) {
        if (reveal != null) { spread.snapTo(0f); spread.animateTo(1f, tween(380, easing = FastOutSlowInEasing)); doc.reveal = null }
    }
    val hint = stringResource(R.string.activity_drawing)
    Canvas(
        modifier.clipToBounds().systemGestureExclusion().semantics { contentDescription = hint }.pointerInput(doc) {
            awaitPointerEventScope {
                val strokes = HashMap<PointerId, InkStroke>()
                var grip = false      // le doigt tient la poignée du tampon
                var stamping = false
                try {
                    while (true) {
                        val e = awaitPointerEvent()
                        val k = doc.w / size.width.toFloat()
                        val downs = e.changes.count { it.pressed }
                        for (c in e.changes) {
                            val x = c.position.x * k; val y = c.position.y * k
                            if (c.changedToDownIgnoreConsumed()) {
                                if (!doc.ready) { c.consume(); continue }
                                when (val tool = Atelier.tool) {
                                    DrawTool.FILL -> if (downs == 1) { MenuSfx.tap("create"); doc.fill(x, y, Atelier.argb); DrawingStore.saveSoon(doc) }
                                    DrawTool.STAMP -> if (downs == 1) {
                                        stamping = true
                                        val f = doc.floating
                                        val h = f?.handle()
                                        grip = h != null && hypot(h.first - x, h.second - y) < GRIP * density * k
                                        if (!grip && (f == null || !f.contains(x, y))) {
                                            doc.bake()
                                            stampImage(context, Atelier.stamp, Atelier.argb)?.let {
                                                SoundEngine.playZenPop()
                                                doc.float(FloatingStamp(Atelier.stamp, Atelier.argb, it, x, y, STAMP_SIZES[Atelier.size], 0f))
                                            }
                                        }
                                    }
                                    else -> doc.startStroke(tool, Atelier.argb, DRAW_SIZES[Atelier.size], Atelier.inside && doc.page != null, x, y, c.uptimeMillis)?.let {
                                        strokes[c.id] = it
                                        if (tool != DrawTool.ERASER) SoundEngine.playXylo(PENTATONIC.random(), 400, 0.35f)
                                    }
                                }
                            } else if (c.pressed) strokes[c.id]?.let { s ->
                                // tous les points relevés entre deux images : un trait rapide reste rond
                                for (p in c.historical) s.add(p.position.x * k, p.position.y * k, p.uptimeMillis)
                                s.add(x, y, c.uptimeMillis)
                            } else strokes.remove(c.id)?.let {
                                // le trait va jusqu'où le doigt se lève (sur un appareil lent, le dernier point peut être loin)
                                it.add(x, y, c.uptimeMillis); it.end(); if (strokes.isEmpty()) { doc.commit(); DrawingStore.saveSoon(doc) } }
                        }
                        if (stamping) {
                            val f = doc.floating
                            if (f != null && downs > 0) {
                                val c = e.changes.first { it.pressed }.position
                                if (grip && downs == 1) {
                                    val vx = c.x * k - f.x; val vy = c.y * k - f.y
                                    doc.float(f.copy(size = (hypot(vx, vy) * sqrt(2f)).coerceIn(70f, 1100f), angle = Math.toDegrees(atan2(vy, vx).toDouble()).toFloat() - 45f))
                                } else {
                                    val pan = e.calculatePan()
                                    doc.float(f.copy(
                                        x = (f.x + pan.x * k).coerceIn(0f, doc.w.toFloat()), y = (f.y + pan.y * k).coerceIn(0f, doc.h.toFloat()),
                                        size = (f.size * e.calculateZoom()).coerceIn(70f, 1100f), angle = f.angle + e.calculateRotation()
                                    ))
                                }
                            }
                            if (downs == 0) { stamping = false; DrawingStore.saveSoon(doc) }
                        }
                        doc.flush()
                        e.changes.forEach { it.consume() }
                    }
                } finally { doc.commit() }      // (l'écran s'en va sous le doigt)
            }
        }
    ) {
        doc.frame   // (lu ici : seul le dessin est refait, pas la composition)
        val k = size.width / doc.w
        fun at(v: Int) = (v * k).roundToInt()
        drawIntoCanvas { cv ->
            val c = cv.nativeCanvas
            val r = Rect()
            fun tile(i: Int, b: android.graphics.Bitmap?) {
                if (b == null) return
                val x = i % doc.cols * TILE; val y = i / doc.cols * TILE
                r.set(at(x), at(y), at(x + TILE), at(y + TILE))
                c.drawBitmap(b, null, r, Smooth)
            }
            val v = doc.reveal
            for (l in doc.layers.indices) {
                val layer = doc.layers[l]
                if (v == null || spread.value >= 1f) for (i in layer.indices) tile(i, layer[i])
                else {
                    // la couleur s'étend depuis le doigt, par-dessus ce qu'il y avait
                    for (i in layer.indices) { val key = l * doc.count + i; tile(i, if (key in v.before) v.before[key] else layer[i]) }
                    c.save()
                    c.clipPath(android.graphics.Path().apply { addCircle(v.x * k, v.y * k, 1f + hypot(size.width, size.height) * spread.value, android.graphics.Path.Direction.CW) })
                    for (i in layer.indices) if (l * doc.count + i in v.before) tile(i, layer[i])
                    c.restore()
                }
            }
            doc.lines?.let { r.set(0, 0, size.width.roundToInt(), size.height.roundToInt()); c.drawBitmap(it, null, r, LineInk) }
            doc.floating?.let { f ->
                c.save(); c.scale(k, k); c.drawBitmap(f.image, f.matrix(), Smooth); c.restore()
            }
        }
        doc.floating?.let { frame(it, k) }
    }
}

private val Smooth = Paint(Paint.FILTER_BITMAP_FLAG)
private val LineInk = Paint(Paint.FILTER_BITMAP_FLAG).apply { color = INK_ARGB }

/** Le cadre d'un tampon en attente, et sa poignée. */
private fun DrawScope.frame(f: FloatingStamp, k: Float) {
    val c = Offset(f.x * k, f.y * k); val s = f.size * k * 1.04f
    val w = 2.dp.toPx()
    rotate(f.angle, c) {
        drawRect(Color.White.copy(alpha = 0.8f), Offset(c.x - s / 2, c.y - s / 2), Size(s, s), style = Stroke(w * 2f))
        drawRect(Color(0xFF3E8DEB), Offset(c.x - s / 2, c.y - s / 2), Size(s, s), style = Stroke(w, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(w * 3.5f, w * 3f))))
        val h = Offset(c.x + s / 2, c.y + s / 2); val r = 14.dp.toPx()
        drawCircle(Color.White, r * 1.16f, h); drawCircle(Color(0xFF3E8DEB), r, h)
        // deux flèches opposées : « tire-moi »
        for (d in floatArrayOf(-1f, 1f)) {
            val tip = Offset(h.x + d * r * 0.50f, h.y + d * r * 0.50f)
            drawLine(Color.White, h, tip, w * 1.3f, StrokeCap.Round)
            drawLine(Color.White, tip, Offset(tip.x - d * r * 0.42f, tip.y), w * 1.3f, StrokeCap.Round)
            drawLine(Color.White, tip, Offset(tip.x, tip.y - d * r * 0.42f), w * 1.3f, StrokeCap.Round)
        }
    }
}

/** « Tout effacer ? » : la réponse prudente est la grande, et l'on peut encore annuler après. */
@Composable
private fun EraseCard(modifier: Modifier, onKeep: () -> Unit, onErase: () -> Unit) {
    Column(
        modifier.padding(8.dp).quizPaper(23, 24.dp, lift = 12.dp).clickable(remember { MutableInteractionSource() }, null) { }.padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        QuizText(stringResource(R.string.draw_clear_confirm), maxSp = 21f, maxLines = 2)
        Box(
            Modifier.fillMaxWidth().height(52.dp).quizPaper(24, 18.dp, color = Color(0xFF3FB673), lift = 3.dp).clickable(role = Role.Button, onClick = onKeep).padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) { QuizText(stringResource(R.string.draw_keep), maxSp = 18f, color = Color.White) }
        Row(
            Modifier.clip(RoundedCornerShape(16.dp)).background(Color(0x1FE5484D)).clickable(role = Role.Button, onClick = onErase).height(44.dp).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Image(painterResource(R.drawable.ic_trash), null, Modifier.size(20.dp))
            QuizText(stringResource(R.string.draw_erase), maxSp = 15f, weight = FontWeight.Bold, color = Color(0xFFB3363B))
        }
    }
}

// ---------------------------------------------------------------------------
// Les outils
// ---------------------------------------------------------------------------

@Composable
private fun GlassKey(label: String, enabled: Boolean, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Box(
        Modifier.padding(4.dp).size(44.dp).graphicsLayer { alpha = if (enabled) 1f else 0.45f }.menuGlass(14.dp)
            .clickable(remember { MutableInteractionSource() }, null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) { icon() }
}

/** Annuler, refaire, tout effacer (en ligne ou en colonne, selon l'endroit). */
@Composable
private fun Actions(doc: DrawDoc, onWipe: () -> Unit) {
    // (il s'allume au premier trait, sans recomposer à chaque point)
    val some by remember(doc) { androidx.compose.runtime.derivedStateOf { doc.frame; doc.ready && (doc.page != null || !doc.isBlank) } }
    GlassKey(stringResource(R.string.alive_wake), some, { MenuSfx.tap("create"); Atelier.wake() }) { Canvas(Modifier.size(30.dp)) { aliveIcon(QuizInk) } }
    GlassKey(stringResource(R.string.draw_undo), doc.canUndo, { SoundEngine.playUndo(); doc.undo(); DrawingStore.saveSoon(doc) }) { Canvas(Modifier.size(24.dp)) { turnIcon(true, QuizInk) } }
    GlassKey(stringResource(R.string.draw_redo), doc.canRedo, { MenuSfx.tap("create"); doc.redo(); DrawingStore.saveSoon(doc) }) { Canvas(Modifier.size(24.dp)) { turnIcon(false, QuizInk) } }
    GlassKey(stringResource(R.string.draw_erase), true, onWipe) { Image(painterResource(R.drawable.ic_trash), null, Modifier.size(24.dp)) }
}

private fun toolName(t: DrawTool) = when (t) {
    DrawTool.CRAYON -> R.string.draw_tool_crayon
    DrawTool.FELT -> R.string.draw_tool_felt
    DrawTool.PAINT -> R.string.draw_tool_paint
    DrawTool.GLITTER -> R.string.draw_tool_glitter
    DrawTool.FILL -> R.string.draw_tool_fill
    DrawTool.STAMP -> R.string.draw_tool_stamp
    DrawTool.ERASER -> R.string.draw_tool_eraser
}

/** Une case qu'on choisit : posée, ou soulevée sur sa feuille blanche quand elle est choisie. */
@Composable
private fun Pick(label: String, on: Boolean, side: Dp, onClick: () -> Unit, draw: DrawScope.() -> Unit) {
    val up by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 420f), label = "pick")
    Box(
        Modifier.size(side)
            .clickable(remember { MutableInteractionSource() }, null, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = label; selected = on }
            .padding(2.dp),
        contentAlignment = Alignment.Center
    ) {
        if (on) Box(Modifier.fillMaxSize().quizPaper(label.hashCode() and 255, 13.dp, lift = 3.dp))
        Canvas(Modifier.fillMaxSize(0.76f).graphicsLayer { val s = 0.90f + 0.16f * up; scaleX = s; scaleY = s }, draw)
    }
}

@Composable
private fun ToolButton(t: DrawTool, side: Dp) {
    val argb = Atelier.argb
    Pick(stringResource(toolName(t)), Atelier.tool == t, side, { MenuSfx.tap("create"); Atelier.pick(tool = t) }) { toolIcon(t, argb) }
}

@Composable
private fun InsideButton(side: Dp) {
    val on = Atelier.inside
    Pick(stringResource(R.string.draw_inside), on, side, { MenuSfx.tap("create"); Atelier.pick(inside = !on) }) { insideIcon(on) }
}

/** Les quatre points, et « sans dépasser » pour un coloriage. À poser dans une ligne ou une colonne. */
@Composable
private fun Sizes(doc: DrawDoc, side: Dp, inside: Boolean = true) {
    val argb = Atelier.argb
    for (i in DRAW_SIZES.indices) Pick(stringResource(R.string.draw_size_cd, i + 1), Atelier.size == i, side, {
        SoundEngine.playTick(); Atelier.pick(size = i)
        doc.floating?.let { doc.float(it.copy(size = STAMP_SIZES[i])) }
    }) {
        val r = size.minDimension * floatArrayOf(0.11f, 0.20f, 0.32f, 0.47f)[i]
        when (argb) {
            RAINBOW_INK -> drawCircle(rainbowRing(center), r)
            -1 -> { drawCircle(Color.White, r); drawCircle(QuizInk, r, style = Stroke(1.5.dp.toPx())) }
            else -> drawCircle(Color(argb), r)
        }
    }
    if (inside && doc.page != null) InsideButton(side)
}

@Composable
private fun Swatch(i: Int, side: Dp) {
    val context = LocalContext.current
    val label = stringResource(R.string.draw_colour_cd, i + 1)
    val on = Atelier.color == i
    Canvas(
        Modifier.size(side).clickable(remember { MutableInteractionSource() }, null, role = Role.RadioButton) {
            SoundEngine.playTick(); Atelier.pick(tool = if (Atelier.tool == DrawTool.ERASER) DrawTool.CRAYON else Atelier.tool, color = i)
            // le tampon en attente prend la couleur
            Atelier.doc?.let { d -> d.floating?.takeIf { stampTakesColour(it.key) }?.let { f -> stampImage(context, f.key, DRAW_COLORS[i])?.let { d.float(f.copy(color = DRAW_COLORS[i], image = it)) } } }
        }.semantics { contentDescription = label; selected = on }
    ) { waxBlob(DRAW_COLORS[i], on) }
}

/** Couleurs en une ou deux rangées qui défilent. Sur une seule rangée : les vives d'abord, les douces ensuite. */
@Composable
private fun Swatches(rows: Int, side: Dp, modifier: Modifier) = key(rows) {
    val order = remember(rows) { DRAW_COLORS.indices.toList().let { if (rows == 1) it.sortedBy { i -> i % 2 } else it } }
    val state = rememberLazyGridState(initialFirstVisibleItemIndex = (order.indexOf(Atelier.color) - 3 * rows).coerceAtLeast(0) / rows * rows)
    LazyHorizontalGrid(GridCells.Fixed(rows), modifier.height(side * rows), state = state, contentPadding = PaddingValues(horizontal = 4.dp)) {
        items(order) { Swatch(it, side) }
    }
}

@Composable
private fun SwatchGrid(side: Dp, modifier: Modifier) {
    LazyVerticalGrid(GridCells.Adaptive(side), modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        items(DRAW_COLORS.size) { Box(contentAlignment = Alignment.Center) { Swatch(it, side) } }
    }
}

@Composable
private fun StampKey(key: String, side: Dp) {
    val context = LocalContext.current
    val argb = if (stampTakesColour(key)) Atelier.argb else 0
    val img = remember(key, argb) { stampImage(context, key, argb)?.asImageBitmap() } ?: return
    val n = STAMPS.indexOf(key) + 1
    val on = Atelier.stamp == key
    val label = stringResource(R.string.draw_stamp_cd, n)
    Box(
        Modifier.size(side).clickable(remember { MutableInteractionSource() }, null, role = Role.RadioButton) {
            MenuSfx.tap("create"); Atelier.pick(stamp = key)
            Atelier.doc?.let { d -> d.floating?.let { f -> stampImage(context, key, Atelier.argb)?.let { d.float(f.copy(key = key, color = Atelier.argb, image = it)) } } }
        }.semantics { contentDescription = label; selected = on }.padding(1.dp),
        contentAlignment = Alignment.Center
    ) {
        if (on) Box(Modifier.fillMaxSize().quizPaper(n, 12.dp, lift = 3.dp))
        Image(img, null, Modifier.fillMaxSize(if (on) 0.92f else 0.84f))
    }
}

@Composable
private fun StampStrip(side: Dp, modifier: Modifier) {
    val state = rememberLazyGridState(initialFirstVisibleItemIndex = (STAMPS.indexOf(Atelier.stamp) - 3).coerceAtLeast(0))
    LazyHorizontalGrid(GridCells.Fixed(1), modifier.height(side), state = state, contentPadding = PaddingValues(horizontal = 4.dp)) { items(STAMPS) { StampKey(it, side) } }
}

@Composable
private fun StampGrid(side: Dp, modifier: Modifier) {
    LazyVerticalGrid(GridCells.Adaptive(side), modifier.fillMaxWidth()) { items(STAMPS) { Box(contentAlignment = Alignment.Center) { StampKey(it, side) } } }
}
