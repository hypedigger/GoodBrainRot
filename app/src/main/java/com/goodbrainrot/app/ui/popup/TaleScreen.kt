package com.goodbrainrot.app.ui.popup

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.KeepFullFrameRate
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.unbleed
import kotlinx.coroutines.delay

// ===========================================================================
// L'histoire du soir : l'enfant choisit qui, où et avec quoi ; le livre raconte tout seul, de plus en plus lentement, bas et sombre.
// À la fin on se dit bonne nuit et l'écran s'éteint doucement : ni pièces, ni bouton pour recommencer.
// ===========================================================================

private val NightTop = Color(0xFF1D2358); private val NightLow = Color(0xFF5A4B8E)
private val NIGHT_COVER by lazy { BookDef("bedtime", 0x34408C, 0x232C6E, 0x6A5FAE, emptyList(), PopSnap.Shot(0.40f, 0.52f, turn = -14f, look = Looks.DUSK, px = 640) {
    art { house(0f, 0f, 0.56f, 0.34f, 0.28f, 0xF0DEC4, 0xC9573F); moonCut(0.36f, 0.76f, -0.1f, 0.10f); for (i in 0..4) starCut(-0.44f + i * 0.17f, 0.72f + (i * 3 % 4) * 0.05f, -0.1f, 0.022f); fir(-0.42f, -0.05f, 0.42f, 0x4B8F84); bush(0.40f, 0.06f, 0.09f, 0x4F9A78) } }) }

@Composable
fun BedtimeScreen(onBack: () -> Unit) {
    var told by rememberSaveable { mutableStateOf("") }
    val words = rememberStoryWords()      // (lus pendant que l'enfant choisit)
    if (told.isEmpty()) TalePicker(onBack) { h, p, t -> told = "${h.ordinal},${p.ordinal},${t.ordinal}" }
    else if (words == null) Box(Modifier.bleed().fillMaxSize().background(Color(0xFF14173C))) { BackButton(onBack, Modifier.unbleed().graphicsLayer { alpha = 0.9f }) }
    else { val c = remember(told) { told.split(',').map { it.toInt() } }; TellScreen(TaleHero.values()[c[0]], TalePlace.values()[c[1]], TaleThing.values()[c[2]], words, onBack) }
}

private fun DrawScope.nightWall() {
    drawRect(Brush.verticalGradient(listOf(NightTop, Color(0xFF38408A), NightLow))); val rnd = java.util.Random(9); val u = size.minDimension
    for (i in 0 until 240) { val x = rnd.nextFloat() * size.width; val y = rnd.nextFloat() * size.height; val l = u * (0.03f + rnd.nextFloat() * 0.07f); drawLine(Color.White.copy(alpha = 0.015f + rnd.nextFloat() * 0.03f), Offset(x, y), Offset(x + l, y - l * 0.35f), u * 0.008f, androidx.compose.ui.graphics.StrokeCap.Round) }
    for (i in 0 until 22) drawPath(starPath(Offset(rnd.nextFloat() * size.width, rnd.nextFloat() * size.height), u * (0.005f + rnd.nextFloat() * 0.010f)), Color(0xFFFFE6A6).copy(alpha = 0.25f + rnd.nextFloat() * 0.35f))
}

internal fun taleShot(h: TaleHero, me: Hero) = PopSnap.Shot(0.50f, 0.58f, turn = -12f, look = Looks.DAY) { taleHero(h, me, 1f) }
internal fun taleShot(t: TaleThing) = PopSnap.Shot(0.15f, 0.22f, turn = -16f, look = Looks.DAY) { taleThing(t, 1f) }
internal fun taleShot(p: TalePlace) = PopSnap.Shot(0.27f, 0.36f, turn = -10f, look = Looks.DAY) { art { when (p) {
    TalePlace.FOREST -> { hill(-0.42f, 0.42f, 0.10f, -0.06f, 0x5F9F84, 3); fir(-0.22f, -0.02f, 0.44f, 0x3F8A78); tree(0.14f, 0f, 0.52f, 0x5DAE6B); mushroom(-0.06f, 0.10f, 0.13f, 0xE2607A) }
    TalePlace.SHORE -> { wave(-0.40f, 0.40f, 0.16f, -0.06f, 0x3C7FB8, 2.2f, 0.3f); at(0f, 0.04f, 0f) { boat(0.52f, 0xE2473F, 0xFFF3DC) }; wave(-0.40f, 0.40f, 0.13f, 0.10f, 0x5AB0DC, 2.5f) }
    TalePlace.MOUNTAIN -> { mountain(-0.14f, 0.52f, 0.50f, -0.08f, 0x7F93D0); mountain(0.18f, 0.44f, 0.36f, -0.02f, 0x93A6DE); fir(-0.24f, 0.08f, 0.24f, 0x3F8A88, true) }
    TalePlace.CLOUDS -> { moonCut(0.16f, 0.42f, -0.06f, 0.13f); starCut(-0.24f, 0.46f, -0.06f, 0.04f); starCut(-0.08f, 0.56f, -0.06f, 0.025f); cloudCut(-0.05f, 0.15f, 0f, 0.26f, 0.17f, 0xC3C8FA, 4); cloudCut(0.06f, 0.05f, 0.06f, 0.24f, 0.13f, 0xFFFFFF, 7) }
} } }

// ------------------------------------------------------------------------------------------ choisir

@Composable private fun TalePicker(onBack: () -> Unit, onTell: (TaleHero, TalePlace, TaleThing) -> Unit) {
    var h by rememberSaveable { mutableStateOf(TaleHero.CHILD) }; var p by rememberSaveable { mutableStateOf(TalePlace.FOREST) }; var t by rememberSaveable { mutableStateOf(TaleThing.LANTERN) }
    val me = remember { StoryBooks.hero() }; val ctx = LocalContext.current; var going by remember { mutableStateOf(false) }
    val say = { s: String -> StorySounds.play(Snd.POP, 0.7f, 1f, true); Tts.speak(s); Haptics.tap(ctx) }
    // le hasard montre d'abord ce qu'il a choisi, puis l'histoire commence
    LaunchedEffect(going) { if (going) { delay(1100L); onTell(h, p, t) } }
    Box(Modifier.bleed().fillMaxSize().drawBehind { nightWall() }) {
        BoxWithConstraints(Modifier.fillMaxSize().unbleed()) {
            val wide = maxWidth > maxHeight; val big = minOf(maxWidth, maxHeight) > 560.dp
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(if (wide && !big) 48.dp else 60.dp).padding(horizontal = 62.dp), contentAlignment = Alignment.Center) { QuizText(stringResource(R.string.bedtime_title), maxSp = if (big) 34f else 26f, color = Color(0xFFFFF6E3)) }
                val who: @Composable (Modifier, Int) -> Unit = { m, rows -> TaleRow(stringResource(R.string.story_who), TaleHero.values().toList(), rows, m, { stringResource(heroName(it)) }, { rememberFigure(if (it == TaleHero.CHILD) "tale/${me.encode()}" else "tale/${it.key}") { taleShot(it, me) } }, h) { v, s -> h = v; say(s) } }
                val where: @Composable (Modifier, Int) -> Unit = { m, rows -> TaleRow(stringResource(R.string.story_where), TalePlace.values().toList(), rows, m, { stringResource(placeName(it)) }, { rememberFigure("tale/${it.key}") { taleShot(it) } }, p) { v, s -> p = v; say(s) } }
                val what: @Composable (Modifier, Int) -> Unit = { m, rows -> TaleRow(stringResource(R.string.story_what), TaleThing.values().toList(), rows, m, { stringResource(thingName(it)) }, { rememberFigure("tale/${it.key}") { taleShot(it) } }, t) { v, s -> t = v; say(s) } }
                if (wide) Row(Modifier.weight(1f).widthIn(max = 1180.dp).fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { who(Modifier.weight(1.32f), 2); where(Modifier.weight(1f), 2); what(Modifier.weight(1f), 2) }
                else Column(Modifier.weight(1f).widthIn(max = 760.dp).fillMaxWidth().padding(horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { who(Modifier.weight(1f), if (big) 1 else 2); where(Modifier.weight(if (big) 1f else 0.62f), 1); what(Modifier.weight(if (big) 1f else 0.62f), 1) }
                Row(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 12.dp, vertical = if (wide && !big) 5.dp else 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Choice(stringResource(R.string.story_surprise), Color(0xFFD5CCFA), Modifier.weight(0.8f)) { if (!going) { h = TaleHero.values().filter { it != h }.random(); p = TalePlace.values().filter { it != p }.random(); t = TaleThing.values().filter { it != t }.random(); StorySounds.play(Snd.CHIME, 1f, 1f, true); Haptics.tap(ctx); going = true } }
                    Choice(stringResource(R.string.story_tell), Color(0xFFFFCB57), Modifier.weight(1.2f)) { if (!going) { Haptics.tap(ctx); Tts.stop(); onTell(h, p, t) } }
                }
            }
        }
        BackButton(onBack, Modifier.unbleed())
    }
}
private fun heroName(h: TaleHero) = when (h) { TaleHero.CHILD -> R.string.tale_hero_child; TaleHero.BEAR -> R.string.tale_hero_bear; TaleHero.FOX -> R.string.tale_hero_fox; TaleHero.RABBIT -> R.string.tale_hero_rabbit; TaleHero.MOUSE -> R.string.tale_hero_mouse }
private fun placeName(p: TalePlace) = when (p) { TalePlace.FOREST -> R.string.tale_place_forest; TalePlace.SHORE -> R.string.tale_place_shore; TalePlace.MOUNTAIN -> R.string.tale_place_mountain; TalePlace.CLOUDS -> R.string.tale_place_clouds }
private fun thingName(t: TaleThing) = when (t) { TaleThing.LANTERN -> R.string.tale_thing_lantern; TaleThing.BLANKET -> R.string.tale_thing_blanket; TaleThing.MUSICBOX -> R.string.tale_thing_musicbox; TaleThing.FEATHER -> R.string.tale_thing_feather }

/** Une question et ses images, sur [rows] rangs. */
@Composable private fun <T> TaleRow(title: String, all: List<T>, rows: Int, modifier: Modifier, name: @Composable (T) -> String, picture: @Composable (T) -> androidx.compose.ui.graphics.ImageBitmap?, sel: T, onPick: (T, String) -> Unit) {
    Column(modifier.quizPaper(title.length + 3, 22.dp, color = Color(0xFFF6EEDC)).padding(horizontal = 8.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val large = androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600
        // téléphone couché : peu de hauteur, elle va d'abord aux images
        val conf = androidx.compose.ui.platform.LocalConfiguration.current; val low = !large && (conf.screenWidthDp > conf.screenHeightDp || conf.screenHeightDp < 700)
        QuizText(title, maxSp = if (large) 27f else if (low) 15f else 19f, modifier = Modifier.height(if (large) 36.dp else if (low) 19.dp else 24.dp))
        val per = (all.size + rows - 1) / rows
        for (r in 0 until rows) Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)) {
            for (v in all.drop(r * per).take(per)) { val on = v == sel; val label = name(v); val s by animateFloatAsState(if (on) 1.05f else 0.95f, spring(0.45f, 420f), label = "tile")
                Column(Modifier.weight(1f, fill = true).widthIn(max = 190.dp).graphicsLayer { scaleX = s; scaleY = s }.drawBehind { val c = CornerRadius(16.dp.toPx()); if (on) { drawRoundRect(Color(0xFFFFC145), cornerRadius = c); val b = 3.dp.toPx(); drawRoundRect(Color(0xFFFFFBEF), Offset(b, b), Size(size.width - 2 * b, size.height - 2 * b), CornerRadius(13.dp.toPx())) } else drawRoundRect(Color(0x14402A60), cornerRadius = c) }
                    .clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { onPick(v, label) }.semantics { contentDescription = label; selected = on }.padding(horizontal = 4.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { picture(v)?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } }
                    QuizText(label, maxSp = if (large) 22f else if (low) (if (label.length > 11) 10.5f else 12f) else 15f, maxLines = if (' ' !in label) 1 else 2, minSp = 7f, modifier = Modifier.fillMaxWidth().height(if (low) (if (label.length > 11) 25.dp else 16.dp) else (if (label.length > 12) 32.dp else 22.dp) * (if (large) 1.5f else 1f))) } }
        }
    }
}

// ------------------------------------------------------------------------------------------ raconter

private const val PAGES = 7

@Composable private fun TellScreen(h: TaleHero, p: TalePlace, t: TaleThing, words: StoryWords, onBack: () -> Unit) {
    val ctx = LocalContext.current; val title = stringResource(R.string.bedtime_title); val me = remember { StoryBooks.hero() }
    val tale = remember { val last = ChildData.map("tale_last").toMutableMap(); EveningTale.compose(words, h, p, t, EveningTale.chooser(last)).also { ChildData.put("tale_last" to last) } }
    val count = remember { tale.sumOf { it.size } }; val first = remember { IntArray(PAGES + 1).also { a -> for (i in 0 until PAGES) a[i + 1] = a[i] + tale[i].size } }
    fun part(page: Int, line: Int) = (first[page] + line).toFloat() / (count - 1)
    val cover by produceState<Bitmap?>(null) { value = StoryBooks.cover(ctx, NIGHT_COVER, title) }
    Box(Modifier.bleed().fillMaxSize().background(Color(0xFF14173C))) {
        val front = cover
        if (front != null) {
            val book = remember { PopBook(PAGES, NIGHT_COVER.cloth, PageTex(front), PageTex(StoryBooks.back(NIGHT_COVER)), quietEvents(true)).also { it.leaves = 0 until PAGES } }
            val loader = remember { PageLoader(book, PAGES) { k, _ -> taleScene(k, h, p, t, me) } }; DisposableEffect(Unit) { onDispose { loader.close() } }
            val teller = remember { Teller() }; DisposableEffect(Unit) { onDispose { teller.stop() } }
            var page by remember { mutableIntStateOf(0) }; var ready by remember { mutableStateOf(false) }; var wait by remember { mutableFloatStateOf(1.6f) }
            var asleep by remember { mutableFloatStateOf(0f) }; var night by remember { mutableFloatStateOf(0f) }
            LaunchedEffect(page) { loader.around(page.coerceIn(1, PAGES)) { 0 }
                if (page in 1..PAGES) { book.leaves = 1 until PAGES; val k = page - 1; teller.read(tale[k], lerp(1.0f, 2.2f, k / 6f), { EveningTale.rate(part(k, it)) }, { EveningTale.volume(part(k, it)) }, { EveningTale.rest(part(k, it)) }) } }
            KeepFullFrameRate(asleep < 1f)
            EachFrame { dt ->
                if (!ready && book.ready && book.has(1)) ready = true
                if (book.page != page) { page = book.page; wait = 0f }
                if (book.turning && teller.line >= 0) teller.stop()
                teller.step(dt)
                val f = if (page == 0) 0f else part((page - 1).coerceIn(0, PAGES - 1), teller.line.coerceAtLeast(0)); val dusk = EveningTale.dusk(f)
                night += (dusk - night) * minOf(1f, dt * 0.5f); book.dusk = night; book.pace = lerp(0.9f, 0.55f, f)
                // la page se tourne quand elle est lue ; la couverture, dès que le livre est prêt
                if (page == 0) { if (ready && !book.turning) { wait -= dt; if (wait <= 0f) { wait = 3f; book.turn(true) } } }
                else if (teller.over && page < PAGES && !book.turning) { wait += dt; if (wait > EveningTale.rest(f)) { wait = -2f; book.turn(true) } }
                else if (teller.over && page == PAGES) { asleep = (asleep + dt / 16f).coerceAtMost(1f); if (asleep > 0.25f) book.locked = true }
                book.dark = 0.22f * night * night + 0.66f * smooth(0f, 1f, asleep)
            }
            PopStage(book, Modifier.fillMaxSize()); Curtain(!ready, Color(0xFF14173C))
            BoxWithConstraints(Modifier.fillMaxSize().unbleed()) {
                val wide = maxWidth > maxHeight; val big = minOf(maxWidth, maxHeight) > 560.dp; val seen by animateFloatAsState(if (page in 1..PAGES && asleep < 0.2f) 1f else 0f, tween(if (asleep > 0f) 4000 else 700), label = "words")
                val lines = if (page in 1..PAGES) tale[page - 1] else listOf(title)
                Row(Modifier.align(Alignment.BottomCenter).widthIn(max = if (wide) 940.dp else 720.dp).fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp).onGloballyPositioned { book.freeBottom = it.positionInRoot().y }.graphicsLayer { alpha = seen }, verticalAlignment = Alignment.CenterVertically) {
                    StoryNarrator.view?.invoke(if (big) 110.dp else 80.dp, asleep > 0f)
                    WordCard(lines, teller.line, teller.word, Modifier.weight(1f).height(if (wide) (if (big) 130.dp else (this@BoxWithConstraints.maxHeight * 0.26f).coerceIn(80.dp, 112.dp)) else (this@BoxWithConstraints.maxHeight * 0.30f).coerceIn(150.dp, 300.dp)), maxSp = if (big) 34f else if (wide) 22f else 25f, night = 0.01f + 0.99f * night)
                }
            }
        }
        BackButton(onBack, Modifier.unbleed().graphicsLayer { alpha = 0.9f })
    }
}
