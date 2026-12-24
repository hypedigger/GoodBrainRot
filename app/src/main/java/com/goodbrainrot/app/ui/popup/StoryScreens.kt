package com.goodbrainrot.app.ui.popup

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.ui.KeepFullFrameRate
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.RewardStrip
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.unbleed
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import kotlin.math.abs
import kotlinx.coroutines.delay

// ===========================================================================
// Les livres animés : l'étagère (choisir un livre, se dessiner en héros), puis la lecture.
// ===========================================================================

/** Prépare les pages voisines hors du fil de rendu, et garde peu de pages en mémoire. */
internal class PageLoader(val book: PopBook, private val count: Int, private val make: (page: Int, variant: Int) -> Spread) {
    private val exec = Executors.newSingleThreadExecutor { Thread(it, "story-pages").apply { priority = Thread.NORM_PRIORITY - 1 } }
    private val want = IntArray(count + 2) { -1 }; private val have = IntArray(count + 2) { -1 }
    @Volatile private var closed = false; @Volatile private var here = 1
    /** Autour de la position [at] (1 = première double page) ; [variant] : version de chaque page. */
    fun around(at: Int, variant: (Int) -> Int) {
        here = at; val order = listOf(at, at + 1, at - 1).filter { it in 1..count }
        for (k in 1..count) want[k] = if (k in order) variant(k - 1) else if (abs(k - at) > 2) -1 else want[k]
        for (k in 1..count) if (want[k] < 0 && have[k] >= 0) { have[k] = -1; book.put(k, null) }
        for (k in order) exec.execute { prepare(k) }
    }
    private fun prepare(k: Int) {
        val v = want[k]; if (closed || v < 0 || have[k] == v) return
        try {
            val s = make(k - 1, v); s.pages = Paper.render(k * 7 + v, s.paint)
            if (!closed && want[k] == v) { have[k] = v; book.put(k, s) }
        } catch (e: OutOfMemoryError) {
            // plus de mémoire : on rend les pages les plus lointaines, et celle-ci est retentée un peu plus tard (le livre reste ouvert)
            android.util.Log.w("Stories", "page $k: out of memory, trying again")
            for (j in 1..count) if (abs(j - here) > 1 && have[j] >= 0) { have[j] = -1; book.put(j, null) }
            Thread.sleep(RETRY_MS)
            if (!closed && abs(k - here) <= 1) try { exec.execute { prepare(k) } } catch (_: RejectedExecutionException) { }      // (livre refermé entre-temps)
        }
    }
    /** La page doit être refaite (le héros a changé). */
    fun redo(k: Int) { have[k] = -1 }
    fun close() { closed = true; exec.shutdown() }
    private companion object { const val RETRY_MS = 700L }
}

/** Deux « retour » plus rapprochés que cela n'en font qu'un. */
private const val DOUBLE_BACK_MS = 500L

@Composable
fun StoriesScreen(onBack: () -> Unit, onAlbum: () -> Unit = {}, onGoal: (String) -> Unit = {}) {
    var open by rememberSaveable { mutableStateOf("") }; var editing by rememberSaveable { mutableStateOf(false) }
    val def = StoryBooks.all.firstOrNull { it.id == open }
    // un double « retour » referme le livre, sans quitter aussi les histoires
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(closing) { if (closing) { delay(DOUBLE_BACK_MS); closing = false } }
    val back = { if (def != null) { open = ""; closing = true } else if (editing) { editing = false; closing = true } else if (!closing) onBack() }
    androidx.activity.compose.BackHandler(enabled = def != null || editing || closing) { back() }
    val words = rememberStoryWords()
    if (words == null) Box(Modifier.bleed().fillMaxSize().drawBehind { shelfWall() }) { BackButton(back, Modifier.unbleed()) }
    else if (def != null) key(def.id) { ReadingScreen(def, words, back, onAlbum, onGoal) } else if (editing) HeroScreen(back) else Shelf(words, { open = it }, { editing = true }, back)
}

// ------------------------------------------------------------------------------------------ l'étagère

@Composable private fun Shelf(words: StoryWords, onBook: (String) -> Unit, onHero: () -> Unit, onBack: () -> Unit) {
    val hero = remember { StoryBooks.hero() }; val read = remember { StoryBooks.read() }
    Box(Modifier.bleed().fillMaxSize().drawBehind { shelfWall() }) {
        BoxWithConstraints(Modifier.fillMaxSize().unbleed()) {
            val wide = maxWidth > maxHeight; val big = minOf(maxWidth, maxHeight) > 560.dp
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 62.dp), contentAlignment = Alignment.Center) { QuizText(stringResource(R.string.stories_title), maxSp = if (big) 34f else 26f, color = Color(0xFFFFF6E3)) }
                if (wide) Row(Modifier.fillMaxSize().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                    val h = minOf(this@BoxWithConstraints.maxHeight - 90.dp, (this@BoxWithConstraints.maxWidth - 120.dp) / 4 / 0.78f, 420.dp)
                    HeroCard(hero, Modifier.width(h * 0.70f).height(h * 0.94f), true, onHero)
                    for (b in StoryBooks.all) Cover(b, words, h, b.id in read) { onBook(b.id) }
                } else {
                    HeroCard(hero, Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(horizontal = 18.dp).height(if (big) 170.dp else 112.dp), false, onHero)
                    // deux livres, puis un : aussi grands que la place le permet
                    BoxWithConstraints(Modifier.fillMaxSize().padding(vertical = 8.dp)) {
                        val h = minOf((maxHeight - 20.dp) / 2, (maxWidth - 56.dp) / 2 / 0.78f)
                        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceEvenly, horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) { for (b in StoryBooks.all.take(2)) Cover(b, words, h, b.id in read) { onBook(b.id) } }
                            for (b in StoryBooks.all.drop(2)) Cover(b, words, h, b.id in read) { onBook(b.id) }
                        }
                    }
                }
            }
        }
        BackButton(onBack, Modifier.unbleed())
    }
}

/** Mur du soir au crayon gras, planches de bois. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.shelfWall() {
    drawRect(Brush.verticalGradient(listOf(Color(0xFF3E4A86), Color(0xFF7D6AA6), Color(0xFFD99A86))))
    val rnd = java.util.Random(5); val u = size.minDimension
    for (i in 0 until 240) { val x = rnd.nextFloat() * size.width; val y = rnd.nextFloat() * size.height; val l = u * (0.03f + rnd.nextFloat() * 0.07f); drawLine(Color.White.copy(alpha = 0.02f + rnd.nextFloat() * 0.035f), Offset(x, y), Offset(x + l, y - l * 0.35f), u * 0.008f, androidx.compose.ui.graphics.StrokeCap.Round) }
    for (i in 0 until 26) drawCircle(Color(0xFFFFE6A6).copy(alpha = 0.10f + rnd.nextFloat() * 0.16f), u * (0.006f + rnd.nextFloat() * 0.022f), Offset(rnd.nextFloat() * size.width, rnd.nextFloat() * size.height * 0.7f))
}

@Composable private fun Cover(b: BookDef, words: StoryWords, h: Dp, read: Boolean, onClick: () -> Unit) {
    val ctx = LocalContext.current; val title = remember(b, words) { words.title(b.id) }
    val pic by produceState<Bitmap?>(null, b.id) { value = StoryBooks.cover(ctx, b, title) }
    val src = remember { MutableInteractionSource() }; val shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 5.dp, bottomStart = 5.dp, topEnd = h * 0.045f, bottomEnd = h * 0.045f)
    Box(Modifier.width(h * 0.80f).height(h).clickable(src, null, role = Role.Button, onClick = onClick).semantics { contentDescription = title }) {
        // tranche des pages, puis la couverture
        Box(Modifier.fillMaxSize().padding(start = h * 0.02f, top = h * 0.015f).shadow(10.dp, shape).background(Brush.horizontalGradient(listOf(Color(0xFFE9DDC6), Color(0xFFFFF9EC), Color(0xFFD9C9AC))), shape))
        Box(Modifier.width(h * 0.775f).fillMaxHeight().padding(bottom = h * 0.018f).shadow(3.dp, shape).clip(shape).background(Color(0xFF000000 or b.cloth.toLong()))) {
            pic?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color(0x55000000), 0.035f to Color(0x11000000), 0.055f to Color(0x44000000), 0.075f to Color(0x00000000), 0.5f to Color(0x14FFFFFF), 1f to Color(0x00000000))))
        }
        // étoile : déjà lu en entier
        if (read) Canvas(Modifier.align(Alignment.TopEnd).size(h * 0.15f)) { drawPath(starPath(center, size.width * 0.46f), Color(0xFFE79A1C)); drawPath(starPath(center, size.width * 0.38f), Color(0xFFFFD65C)) }
    }
}
internal fun starPath(c: Offset, r: Float) = androidx.compose.ui.graphics.Path().apply { val s = Cut.star(0f, 0f, r); moveTo(c.x + s[0], c.y - s[1]); for (i in 1 until s.size / 2) lineTo(c.x + s[i * 2], c.y - s[i * 2 + 1]); close() }

internal fun heroShot(h: Hero) = PopSnap.Shot(0.52f, 0.62f, turn = -14f, px = 420) { child(h, 0f, 0f, 0f, 1f) }

/** « C'est toi ! » : l'enfant tel qu'il sera dans les histoires ; toucher pour changer. */
@Composable private fun HeroCard(h: Hero, modifier: Modifier, tall: Boolean, onClick: () -> Unit) {
    val pic = rememberFigure("hero/${h.encode()}") { heroShot(h) }; val label = stringResource(R.string.story_you)
    val art: @Composable (Modifier) -> Unit = { m -> Box(m, contentAlignment = Alignment.BottomCenter) { pic?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } } }
    val brush: @Composable () -> Unit = { Canvas(Modifier.size(if (tall) 38.dp else 46.dp).shadow(4.dp, CircleShape).background(Color(0xFFFFC145), CircleShape)) { pencil() } }
    Box(modifier.quizPaper(29, 24.dp, color = Color(0xFFFFF7E4)).clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick)) {
        if (tall) Column(Modifier.fillMaxSize().padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) { Box(Modifier.weight(1f).fillMaxWidth()) { art(Modifier.fillMaxSize()); Box(Modifier.align(Alignment.TopEnd)) { brush() } }; QuizText(label, maxSp = 22f, modifier = Modifier.fillMaxWidth(), maxLines = 2) }
        else Row(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { art(Modifier.fillMaxHeight().width(100.dp)); QuizText(label, maxSp = 26f, modifier = Modifier.weight(1f), maxLines = 2); brush() }
    }
}
private fun androidx.compose.ui.graphics.drawscope.DrawScope.pencil() { val w = size.width; val c = StoryInk; fun p(x: Float, y: Float) = Offset(w * x, w * y)
    drawLine(c, p(0.36f, 0.64f), p(0.66f, 0.34f), w * 0.15f); drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(w * 0.27f, w * 0.73f); lineTo(w * 0.305f, w * 0.585f); lineTo(w * 0.415f, w * 0.695f); close() }, c) }

// ------------------------------------------------------------------------------------------ le héros

@Composable private fun HeroScreen(onBack: () -> Unit) {
    var h by remember { mutableStateOf(StoryBooks.hero()) }; val ctx = LocalContext.current
    val book = remember { val c = Paper.card(8, 8) { it.drawColor(0xFF6A5BB0.toInt()) }; PopBook(1, 0x6A5BB0, c, c, quietEvents(false), startAt = 1).also { it.still = true; it.frame = 0.5f } }
    val loader = remember { PageLoader(book, 1) { _, _ -> mirror(h) } }
    DisposableEffect(Unit) { onDispose { loader.close() } }
    LaunchedEffect(h) { loader.redo(1); loader.around(1) { 0 }; StoryBooks.keepHero(h) }
    KeepFullFrameRate()
    Box(Modifier.bleed().fillMaxSize().background(Color(0xFFF9E3C0))) {
        PopStage(book, Modifier.fillMaxSize())
        var ready by remember { mutableStateOf(false) }; EachFrame { if (!ready && book.has(1)) ready = true }; Curtain(!ready, Color(0xFFF9E3C0))
        BoxWithConstraints(Modifier.fillMaxSize().unbleed()) {
            val wide = maxWidth > maxHeight; val dot = if (minOf(maxWidth, maxHeight) > 560.dp) 58.dp else if (maxHeight < 360.dp) 40.dp else 48.dp
            fun pick(n: Hero) { h = n; Haptics.tap(ctx); StorySounds.play(Snd.POP, 1f, 1f) }
            Column((if (wide) Modifier.align(Alignment.CenterEnd).width(minOf(maxWidth * 0.5f, dot * 6 + 70.dp)).heightIn(max = maxHeight).padding(10.dp) else Modifier.align(Alignment.BottomCenter).widthIn(max = 560.dp).fillMaxWidth().padding(10.dp))
                .onGloballyPositioned { val p = it.positionInRoot(); book.freeTop = 0f; book.freeRight = if (wide) p.x else 0f; book.freeBottom = if (wide) 0f else p.y }.quizPaper(31, 24.dp).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val skin = stringResource(R.string.story_skin); val hair = stringResource(R.string.story_hair); val color = stringResource(R.string.story_hair_color); val wear = stringResource(R.string.story_wear); val gl = stringResource(R.string.story_glasses)
                Picks(6, h.skin, dot, skin, { pick(h.with(skin = it)) }) { i -> swatch(Hero.SKINS[i]) }
                Picks(Hero.STYLES, h.hair, dot, hair, { pick(h.with(hair = it)) }) { i -> hairIcon(i, Hero.HAIRS[h.hairColor], Hero.SKINS[h.skin]) }
                Picks(6, h.hairColor, dot, color, { pick(h.with(hairColor = it)) }) { i -> swatch(Hero.HAIRS[i]) }
                Picks(6, h.wear, dot, wear, { if (it < 5) pick(h.with(wear = it)) else pick(h.with(glasses = !h.glasses)) }, last = h.glasses, lastLabel = gl) { i -> if (i < 5) shirt(Hero.WEARS[i]) else glasses() }
            }
        }
        BackButton(onBack, Modifier.unbleed())
    }
}
@Composable private fun Picks(n: Int, sel: Int, dot: Dp, label: String, onPick: (Int) -> Unit, last: Boolean? = null, lastLabel: String = "", icon: androidx.compose.ui.graphics.drawscope.DrawScope.(Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) { for (i in 0 until n) { val on = if (last != null && i == n - 1) last else i == sel
        Canvas(Modifier.size(dot).clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { onPick(i) }.semantics { contentDescription = if (last != null && i == n - 1) lastLabel else "$label ${i + 1}"; selected = on }) {
            if (on) { drawCircle(Color(0xFFFFC145), size.width * 0.5f); drawCircle(Color(0xFFFFFDF6), size.width * 0.43f) }; icon(i) } } }
}
private fun rgb(c: Int) = Color(0xFF000000 or c.toLong())
private fun androidx.compose.ui.graphics.drawscope.DrawScope.swatch(c: Int) { val r = size.width * 0.35f; drawCircle(rgb(c), r); drawCircle(Color.White.copy(alpha = 0.35f), r * 0.28f, center + Offset(-r * 0.35f, -r * 0.4f)); drawCircle(Color(0x33000000), r, style = Stroke(size.width * 0.02f)) }
private fun androidx.compose.ui.graphics.drawscope.DrawScope.shirt(c: Int) { val w = size.width; val p = androidx.compose.ui.graphics.Path(); val q = floatArrayOf(0.36f, 0.24f, 0.5f, 0.31f, 0.64f, 0.24f, 0.85f, 0.38f, 0.76f, 0.52f, 0.68f, 0.47f, 0.68f, 0.78f, 0.32f, 0.78f, 0.32f, 0.47f, 0.24f, 0.52f, 0.15f, 0.38f)
    for (i in 0 until q.size / 2) if (i == 0) p.moveTo(q[0] * w, q[1] * w) else p.lineTo(q[i * 2] * w, q[i * 2 + 1] * w); p.close(); drawPath(p, rgb(c)); drawPath(p, rgb(c), style = Stroke(w * 0.05f, join = androidx.compose.ui.graphics.StrokeJoin.Round)); drawPath(starPath(Offset(w * 0.5f, w * 0.55f), w * 0.09f), Color(0xFFFFF6E8)) }
private fun androidx.compose.ui.graphics.drawscope.DrawScope.glasses() { val w = size.width; for (s in listOf(-1f, 1f)) drawCircle(Color(0xFF3B4A8C), w * 0.14f, Offset(w * (0.5f + s * 0.18f), w * 0.5f), style = Stroke(w * 0.06f)); drawLine(Color(0xFF3B4A8C), Offset(w * 0.46f, w * 0.48f), Offset(w * 0.54f, w * 0.48f), w * 0.05f) }
private fun androidx.compose.ui.graphics.drawscope.DrawScope.hairIcon(i: Int, hair: Int, skin: Int) { val w = size.width; val c = Offset(w * 0.5f, w * 0.54f); val r = w * 0.24f; val col = rgb(hair); fun o(x: Float, y: Float, k: Float) = drawCircle(col, r * k, c + Offset(r * x, r * y))
    when (i) { 1 -> drawRoundRect(col, c + Offset(-r * 1.25f, -r * 0.6f), Size(r * 2.5f, r * 2.2f), CornerRadius(r * 0.7f)); 5 -> { o(-1.25f, 0.35f, 0.5f); o(1.25f, 0.35f, 0.5f) }; 4 -> o(0f, -1.45f, 0.48f); 2 -> for (k in 0..6) { val a = 3.4f + k * 0.42f; o(kotlin.math.cos(a) * 0.95f, kotlin.math.sin(a) * 0.95f, 0.42f) } }
    drawCircle(rgb(skin), r, c)
    val cap = androidx.compose.ui.graphics.Path().apply { val k = if (i == 3) 0.55f else 0.2f; addArc(androidx.compose.ui.geometry.Rect(c - Offset(r * 1.1f, r * 1.12f), c + Offset(r * 1.1f, r * 1.12f)), 180f + 25f * k, 180f - 50f * k); close() }; drawPath(cap, col)
    if (i == 0) for (k in -1..1) drawCircle(col, r * 0.3f, c + Offset(r * k * 0.45f, -r * 1.05f)) }

internal fun quietEvents(soft: Boolean) = object : PopEvents { override fun sound(id: Int, volume: Float, pitch: Float) = StorySounds.play(id, volume, pitch, soft); override fun touched() {}; override fun picked(choice: Int) {} }

/** La page où l'on se regarde : une petite scène de théâtre. */
private fun mirror(h: Hero) = spread(Looks.DAY) {
    paint { wash(0xBFE3C4, 0x9ACB8C); hatch(0xFFFFFF, 0.2f, 260); oval(0f, 0.12f, 0.36f, 0.24f, 0xF6E1B0); flowers(40, intArrayOf(0xFF8FA8, 0xFFFFFF, 0xFFD94F), -0.95f, 0.95f, -0.2f, 0.6f) }
    stand(0f, -0.40f, spine = true) { art { hill(-0.8f, 0.8f, 0.36f, -0.02f, 0x8FD0B4, 3, 1.1f); hill(-0.8f, 0.8f, 0.24f, 0.02f, 0xA9DB7C, 9, 1.3f) } }
    stand(-0.46f, -0.18f) { art { tree(0f, 0f, 0.42f, 0x7CC35A) } }; stand(0.46f, -0.18f) { art { tree(0f, 0f, 0.40f, 0x5DAE6B) } }
    stand(0f, 0.10f, spine = true, back = true) { child(h, 0f, 0f, 0f, 0.62f) }
}

// ------------------------------------------------------------------------------------------ la lecture

private const val AFTER_CHOICE = 1.6f

@Composable private fun ReadingScreen(def: BookDef, words: StoryWords, onBack: () -> Unit, onAlbum: () -> Unit, onGoal: (String) -> Unit) {
    val ctx = LocalContext.current; val title = words.title(def.id); val hero = remember { StoryBooks.hero() }
    val n = def.pages.size
    var choice by remember { mutableIntStateOf(-1) }
    val cover by produceState<Bitmap?>(null) { value = StoryBooks.cover(ctx, def, title) }
    Box(Modifier.bleed().fillMaxSize().background(Color(0xFFF9E3C0))) {
        val front = cover
        if (front != null) {
            var chosenNow by remember { mutableStateOf(false) }
            val book = remember { PopBook(n, def.cloth, PageTex(front), PageTex(StoryBooks.back(def)), object : PopEvents {
                override fun sound(id: Int, volume: Float, pitch: Float) = StorySounds.play(id, volume, pitch)
                override fun touched() {}
                override fun picked(c: Int) { choice = c; chosenNow = true }
            }) }
            val loader = remember { PageLoader(book, n) { p, v -> def.pages[p][v.coerceIn(def.pages[p].indices)](hero) } }
            DisposableEffect(Unit) { onDispose { loader.close() } }
            val teller = remember { Teller() }; DisposableEffect(Unit) { onDispose { teller.stop() } }
            fun variant(p: Int) = if (p == def.choiceAt + 1) choice.coerceAtLeast(0) else 0
            var page by remember { mutableIntStateOf(0) }; var ready by remember { mutableStateOf(false) }; var turning by remember { mutableStateOf(false) }
            val heard = remember { java.util.BitSet() }; var earned by remember { mutableIntStateOf(-1) }
            LaunchedEffect(page, choice) { loader.around(page.coerceIn(1, n), ::variant) }
            // la page est posée : on la lit
            LaunchedEffect(page) {
                if (page in 1..n) teller.read(words.page(def.id, page - 1, variant(page - 1)), 0.55f)
                else if (page == 0) teller.read(listOf(title), 0.9f)
                else { teller.stop(); if (earned < 0) { earned = Rewards.story(heard.cardinality()); Settings.addCoins(earned); if (heard.cardinality() >= n - 1) StoryBooks.markRead(def.id) } }
            }
            var pickedFor by remember { mutableStateOf(-1f) }
            LaunchedEffect(chosenNow) { if (chosenNow) { pickedFor = AFTER_CHOICE; chosenNow = false } }
            KeepFullFrameRate(page <= n)
            EachFrame { dt ->
                if (!ready && book.ready && book.has(1)) ready = true
                if (book.page != page) { page = book.page; teller.stop() }      // (la page d'avant était lue ; celle-ci, pas encore)
                turning = book.turning
                if (turning && teller.line >= 0) teller.stop()
                teller.step(dt)
                if (teller.over && page in 1..n) heard.set(page)
                // un choix vient d'être fait : la page se tourne d'elle-même dès que la suite est prête
                if (pickedFor > 0f) { pickedFor -= dt; if (pickedFor <= 0f && page == def.choiceAt + 1) book.turn(true) }
            }
            PopStage(book, Modifier.fillMaxSize())
            Curtain(!ready, Color(0xFFF9E3C0))
            BoxWithConstraints(Modifier.fillMaxSize().unbleed()) {
                val wide = maxWidth > maxHeight; val big = minOf(maxWidth, maxHeight) > 560.dp; val round = if (big) 72.dp else 56.dp
                val lines = if (page in 1..n) words.page(def.id, page - 1, variant(page - 1)) else listOf(title)
                val next = stringResource(R.string.story_next); val prev = stringResource(R.string.story_prev)
                val left: @Composable () -> Unit = { RoundGlass(prev, round, enabled = page > 0, onClick = { book.turn(false) }) { arrowIcon(false) } }
                val right: @Composable () -> Unit = { RoundGlass(next, round, enabled = page <= n, beat = (teller.over || page == 0) && !turning && page <= n, onClick = { Haptics.tap(ctx); book.turn(true) }) { arrowIcon(true) } }
                if (page <= n) Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).onGloballyPositioned { book.freeBottom = it.positionInRoot().y; book.freeTop = 0f }, horizontalAlignment = Alignment.CenterHorizontally) {
                    val again = { if (!turning) teller.read(lines, 0f) }
                    if (wide) Row(Modifier.widthIn(max = 980.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        left(); Narrator(if (big) 110.dp else 76.dp); WordCard(lines, teller.line, teller.word, Modifier.weight(1f).height(if (big) 120.dp else (this@BoxWithConstraints.maxHeight * 0.26f).coerceIn(78.dp, 112.dp)), maxSp = if (big) 32f else 22f, onClick = again); right()
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) { Narrator(84.dp); WordCard(lines, teller.line, teller.word, Modifier.weight(1f, fill = false).widthIn(max = 720.dp).fillMaxWidth().height((this@BoxWithConstraints.maxHeight * 0.24f).coerceIn(128.dp, 260.dp)), maxSp = if (big) 38f else 28f, onClick = again) }
                        Row(Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) { left(); Steps(n, page); right() }
                    }
                } else TheEnd(earned.coerceAtLeast(0), Modifier.align(Alignment.BottomCenter).onGloballyPositioned { book.freeBottom = it.positionInRoot().y }, wide, { choice = -1; heard.clear(); earned = -1; book.post { }; book.rewind() }, onBack, onAlbum, onGoal)
            }
        }
        BackButton(onBack, Modifier.unbleed())
    }
}
@Composable private fun Narrator(size: Dp) { StoryNarrator.view?.invoke(size, false) }

/** Où l'on en est : une pastille par double page. */
@Composable private fun Steps(n: Int, page: Int) { Canvas(Modifier.width((n * 20).dp).height(20.dp)) { val s = size.width / n
    for (i in 1..n) { val c = Offset(s * (i - 0.5f), size.height / 2f); drawCircle(Color(0x33301840), size.height * 0.28f, c + Offset(0f, size.height * 0.05f)); if (i <= page) drawPath(starPath(c, size.height * 0.46f), Color(0xFFFFC93D)) else drawCircle(Color(0xCCFFFFFF), size.height * 0.24f, c) } } }

/** Le livre est refermé : les pièces, relire, ou un autre livre. */
@Composable private fun TheEnd(earned: Int, modifier: Modifier, wide: Boolean, onAgain: () -> Unit, onShelf: () -> Unit, onAlbum: () -> Unit, onGoal: (String) -> Unit) {
    val party = androidx.compose.runtime.remember(earned) { com.goodbrainrot.app.ui.RewardParty(earned, null, emptyList(), com.goodbrainrot.app.ui.fx.Party.MEDIUM) }
    if (earned > 0) com.goodbrainrot.app.ui.RunRewardParty(party, 700L)
    Column(modifier.widthIn(max = 560.dp).fillMaxWidth().padding(12.dp).quizPaper(37, 26.dp).padding(horizontal = 16.dp, vertical = if (wide) 8.dp else 14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (wide) 8.dp else 12.dp)) {
        QuizText(stringResource(R.string.story_end), maxSp = if (wide) 24f else 32f)
        if (earned > 0) RewardStrip(party, Modifier.widthIn(max = 340.dp).fillMaxWidth(), height = if (wide) 48.dp else 62.dp, onGoal = { onGoal(it.route) }, onAlbum = onAlbum)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) { Choice(stringResource(R.string.story_again), Color(0xFFFFE3A3), Modifier.weight(1f), onAgain); Choice(stringResource(R.string.story_other), Color(0xFFBFE6C4), Modifier.weight(1f), onShelf) }
    }
}
@Composable internal fun Choice(label: String, color: Color, modifier: Modifier, onClick: () -> Unit) { Box(modifier.height(56.dp).quizPaper(label.length, 20.dp, color = color, lift = 4.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp), contentAlignment = Alignment.Center) { QuizText(label, maxSp = 21f, maxLines = 2) } }
