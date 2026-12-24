package com.goodbrainrot.app.ui

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.QuizType
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.AnimalSoundPlayer
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.Stats
import com.goodbrainrot.app.ui.fx.Tilt
import com.goodbrainrot.app.ui.fx.hologram
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** L'album à feuilleter (contenu : StickerAlbum, dessins : StickerArt). [page] : la page à ouvrir, ou « ». */
@Composable
internal fun StickerAlbumScreen(page: String, onOpenActivity: (String) -> Unit, onBack: () -> Unit) {
    val profile by Profiles.version
    val album = rememberAlbum(profile, Stats.version.intValue)
    PaperScenery(MenuTheme.CREATE, deep = true) {
        // (le tout premier instant : le décor et le bouton retour, puis l'album entier d'un coup)
        if (album == null) BackButton(onBack = onBack) else AlbumBook(album, page, onOpenActivity, onBack)
    }
}

@Composable
private fun AlbumBook(album: List<AlbumPage>, page: String, onOpenActivity: (String) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val owned = album.sumOf { it.owned }
    // sans page demandée : la première qui a déjà un autocollant
    val start = remember { album.indexOfFirst { it.id == page }.takeIf { it >= 0 } ?: album.indexOfFirst { it.owned > 0 }.coerceAtLeast(0) }
    val pager = rememberPagerState(initialPage = start) { album.size }
    val tabs = rememberLazyListState(initialFirstVisibleItemIndex = (start - 2).coerceAtLeast(0))
    LaunchedEffect(pager.currentPage) { tabs.animateScrollToItem((pager.currentPage - 2).coerceAtLeast(0)) }

    // toucher un autocollant : son cri, sa musique ou son nom
    val melody = remember { arrayOfNulls<Job>(1) }
    fun hush() { melody[0]?.cancel(); AnimalSoundPlayer.stop(); EarInstrumentPlayer.stop(); Tts.stop() }
    DisposableEffect(Unit) { onDispose { hush() } }
    LaunchedEffect(pager.settledPage) { hush() }
    fun hear(p: AlbumPage, s: Sticker) {
        hush()
        val item = s.item
        when {
            s.song != null && p.inst != null -> melody[0] = scope.launch {
                // la première phrase du morceau
                LearnSound.prepare(context, p.inst)
                for (i in 0 until s.song.phraseEnds[0]) { LearnSound.play(p.inst, s.song.notes[i]); delay(s.song.noteMs(i)) }
            }
            item == null -> if (s.owned) Sfx.play("mn_games_1", 0.7f) else SoundEngine.playXylo(784.0, 160, 0.4f)
            (p.type == QuizType.SOUND || p.type == QuizType.MAMA) && item.animal != null -> AnimalSoundPlayer.play(context, item.animal, sayNameAfter = true)
            p.type == QuizType.INSTRUMENT -> melody[0] = scope.launch {
                EarInstrumentPlayer.play(context, item.id.removePrefix("in_")); delay(1900); Tts.speak(item.spoken)
            }
            else -> Tts.speak(item.spoken)
        }
    }

    Box(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // téléphone en paysage : les onglets rejoignent l'en-tête, toute la hauteur est pour la page
            val low = maxHeight < 500.dp
            val room = maxWidth / LocalDensity.current.fontScale
            val total: @Composable (Boolean) -> Unit = { named ->
                Row(
                    Modifier.menuGlass(14.dp).height(40.dp).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Canvas(Modifier.size(24.dp)) { albumBook() }
                    if (named) QuizText(stringResource(R.string.album_title), maxSp = 19f, modifier = Modifier.weight(1f, fill = false))
                    QuizText("$owned / ${album.sumOf { it.stickers.size }}", maxSp = 17f, weight = FontWeight.Bold, color = CoinInk, modifier = Modifier.widthIn(max = 96.dp))
                }
            }
            val marks: @Composable (Modifier) -> Unit = { m ->
                LazyRow(
                    m, state = tabs, contentPadding = PaddingValues(horizontal = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically
                ) {
                    itemsIndexed(album) { i, p -> PageTab(p, i == pager.currentPage) { scope.launch { pager.animateScrollToPage(i) } } }
                }
            }
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    Modifier.fillMaxWidth().padding(end = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BackButton(onBack = onBack)
                    if (low) { total(false); marks(Modifier.weight(1f).height(56.dp)) }
                    else Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { total(room >= 380.dp) }
                    PurseChip(height = 44.dp, onClick = null)
                }
                HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { i ->
                    val p = album[i]
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        AlbumSheet(
                            p, i,
                            Modifier.widthIn(max = if (low) 1000.dp else 860.dp).fillMaxSize().padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 10.dp)
                                .graphicsLayer {
                                    // la page tourne autour de sa reliure
                                    val off = ((pager.currentPage - i) + pager.currentPageOffsetFraction).coerceIn(0f, 1f)
                                    transformOrigin = TransformOrigin(0f, 0.5f); cameraDistance = 18f * density
                                    rotationY = -58f * off; alpha = 1f - 0.55f * off
                                },
                            onPlay = { onOpenActivity(p.route) }, onHear = { hear(p, it) }
                        )
                    }
                }
                if (!low) marks(Modifier.widthIn(max = 1000.dp).fillMaxWidth().padding(bottom = 10.dp).height(58.dp))
            }
        }
    }
}

@Composable
private fun PageIcon(p: AlbumPage, modifier: Modifier) {
    val first = p.stickers.first()
    when {
        p.iconRes != 0 -> Image(painterResource(p.iconRes), null, modifier, contentScale = ContentScale.Fit)
        // pas d'icône sans visage pour ce thème : le premier autocollant de la page en tient lieu
        first.drawable != null -> DrawableSticker(first.drawable, modifier)
        first.item != null -> Box(modifier.clip(RoundedCornerShape(8.dp))) { QuizTileContent(first.item, Modifier.fillMaxSize()) }
    }
}

/** L'onglet d'une page ; une étoile quand elle est complète. */
@Composable
private fun PageTab(p: AlbumPage, on: Boolean, onClick: () -> Unit) {
    val title = stringResource(p.titleRes)
    val lift = remember { Animatable(if (on) 1f else 0f) }
    LaunchedEffect(on) { lift.animateTo(if (on) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 420f)) }
    Box(
        Modifier.size(48.dp)
            .graphicsLayer { val s = 0.90f + 0.14f * lift.value; scaleX = s; scaleY = s; translationY = -3f * density * lift.value }
            .quizPaper(p.id.hashCode() and 0xFFF, 14.dp, color = if (on) lerp(p.tint, Color.White, 0.25f) else Color(0xE6FFFDF6), lift = if (on) 5.dp else 2.dp)
            .clickable(remember { MutableInteractionSource() }, null, role = Role.Tab, onClick = onClick)
            .semantics { contentDescription = title },
        contentAlignment = Alignment.Center
    ) {
        PageIcon(p, Modifier.size(34.dp))
        if (p.owned == p.stickers.size) Canvas(Modifier.align(Alignment.TopEnd).offset(4.dp, (-4).dp).size(20.dp)) { quizStar(center, size.width * 0.42f, true) }
    }
}

/** Une feuille de l'album : la reliure, le titre, les autocollants, et le chemin pour gagner ceux qui manquent. */
@Composable
private fun AlbumSheet(p: AlbumPage, index: Int, modifier: Modifier, onPlay: () -> Unit, onHear: (Sticker) -> Unit) {
    val done = p.owned == p.stickers.size; val title = stringResource(p.titleRes)
    BoxWithConstraints(modifier) {
        val low = maxHeight < 330.dp
        val narrow = maxWidth / LocalDensity.current.fontScale < 340.dp
        val edge = if (low) 7.dp else 12.dp
        val howTo: @Composable () -> Unit = {
            if (!done) QuizText(
                stringResource(p.howRes), maxSp = 13f, minSp = 7f, maxLines = if (low) 3 else 2, weight = FontWeight.Medium,
                color = QuizInk.copy(alpha = 0.75f), align = TextAlign.Start
            )
        }
        val go: @Composable () -> Unit = {
            if (done) Canvas(Modifier.size(34.dp)) { quizStar(center, size.width * 0.44f, true) } else PlayPill(named = !narrow, onPlay)
        }
        val slots: @Composable (Modifier) -> Unit = { m ->
            BoxWithConstraints(m, contentAlignment = Alignment.Center) {
                val gap = if (p.stickers.size > 20 || low) 6.dp else 10.dp
                val fit = remember(p.stickers.size, maxWidth, maxHeight) { fitGrid(p.stickers.size, maxWidth.value, maxHeight.value, gap.value, 1f, 200f, 2) }
                Column(verticalArrangement = Arrangement.spacedBy(gap), horizontalAlignment = Alignment.CenterHorizontally) {
                    p.stickers.chunked(fit.cols).forEachIndexed { r, row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            row.forEachIndexed { c, s -> StickerSlot(s, title, r * fit.cols + c, fit.w.dp) { onHear(s) } }
                        }
                    }
                }
            }
        }
        val sheet = Modifier.fillMaxSize().padding(start = 12.dp).quizPaper(40 + index, 26.dp, color = lerp(p.tint, QuizPaper, 0.5f), lift = 7.dp)
            .padding(start = 26.dp, end = 14.dp, top = edge, bottom = edge)
        // téléphone couché : le titre et « Jouer » à gauche, les autocollants sur toute la hauteur de la page
        if (low) Row(sheet, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.width(128.dp), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                PageIcon(p, Modifier.size(48.dp))
                QuizText(stringResource(p.titleRes), maxSp = 18f, maxLines = 2)
                QuizText("${p.owned} / ${p.stickers.size}", maxSp = 15f, weight = FontWeight.Bold, color = CoinInk)
                howTo()
                go()
            }
            slots(Modifier.weight(1f).fillMaxHeight())
        } else Column(sheet, horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                PageIcon(p, Modifier.size(44.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        QuizText(stringResource(p.titleRes), maxSp = 23f, modifier = Modifier.weight(1f, fill = false))
                        QuizText("${p.owned} / ${p.stickers.size}", maxSp = 16f, weight = FontWeight.Bold, color = CoinInk)
                    }
                    howTo()
                }
                go()
            }
            slots(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp))
        }
        // la reliure : des anneaux de métal qui entrent dans la feuille
        Canvas(Modifier.fillMaxSize()) {
            val n = (size.height / 46.dp.toPx()).toInt().coerceAtLeast(3)
            val x = 26.dp.toPx(); val ring = Size(22.dp.toPx(), 14.dp.toPx())
            for (k in 0 until n) {
                val y = size.height * (k + 0.5f) / n
                val at = Offset(x - 21.dp.toPx(), y - 8.dp.toPx())
                drawCircle(Color(0x66503A6A), 4.5.dp.toPx(), Offset(x, y))
                drawArc(Color(0xFF8C7FA6), 70f, 260f, false, at, ring, style = Stroke(3.6.dp.toPx(), cap = StrokeCap.Round))
                drawArc(Color(0xFFD9D0EA), 180f, 120f, false, at, ring, style = Stroke(1.4.dp.toPx(), cap = StrokeCap.Round))
            }
        }
    }
}

/** Bouton vert « Jouer » : là où se gagne ce qui manque. [named] = false : le triangle seul, faute de place. */
@Composable
internal fun PlayPill(named: Boolean = true, onClick: () -> Unit) {
    val label = stringResource(R.string.gz_menu_play)
    Row(
        Modifier.height(44.dp).quizPaper(9, 20.dp, color = Color(0xFF3FB673), lift = 3.dp)
            .clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .padding(start = 11.dp, end = 13.dp).widthIn(min = 22.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
    ) {
        Canvas(Modifier.size(if (named) 13.dp else 18.dp)) {
            val t = Path().apply { moveTo(size.width * 0.15f, size.height * 0.05f); lineTo(size.width * 0.95f, size.height * 0.5f); lineTo(size.width * 0.15f, size.height * 0.95f); close() }
            drawPath(t, Color.White); drawPath(t, Color.White, style = Stroke(size.width * 0.14f, join = StrokeJoin.Round))
        }
        if (named) QuizText(label, maxSp = 16f, color = Color.White, modifier = Modifier.widthIn(max = 84.dp))
    }
}

/** Un autocollant collé un peu de travers, ou sa place en pointillés. Toucher : il saute et se fait entendre. */
@Composable
private fun StickerSlot(s: Sticker, page: String, index: Int, side: Dp, onTap: () -> Unit) {
    val scope = rememberCoroutineScope()
    val hop = remember { Animatable(0f) }
    var poke by remember { mutableIntStateOf(0) }
    val corner = side * 0.20f
    Box(
        Modifier.size(side)
            .graphicsLayer {
                val k = 1f + 0.12f * hop.value; scaleX = k; scaleY = k
                rotationZ = (if (s.owned) TILTS[index % TILTS.size] else 0f) + 8f * hop.value * (if (index % 2 == 0) 1f else -1f)
            }
            .clickable(remember { MutableInteractionSource() }, null, role = Role.Button) {
                poke++
                scope.launch { hop.animateTo(1f, tween(110)); hop.animateTo(0f, spring(dampingRatio = 0.35f, stiffness = 420f)) }
                onTap()
            }
            .semantics { contentDescription = s.item?.spoken?.ifBlank { null } ?: page },
        contentAlignment = Alignment.Center
    ) {
        if (s.owned) Box(
            Modifier.fillMaxSize().graphicsLayer {
                // en relief : l'autocollant pivote sur place (sa zone de toucher, elle, ne bouge pas)
                rotationY = Tilt.x.floatValue * 17f; rotationX = -Tilt.y.floatValue * 14f; cameraDistance = 10f * density
            }.quizPaper(index * 5 + 2, corner, color = Color.White, lift = 3.dp).padding(side * 0.055f).clip(RoundedCornerShape(corner * 0.75f)).hologram(index)
        ) {
            if (s.drawable != null) DrawableSticker(s.drawable, Modifier.fillMaxSize().padding(if (s.crop) 0.dp else side * 0.05f), crop = s.crop)
            else if (s.item != null) {
                if (s.item.display is QuizDisplay.ColorTile) Box(Modifier.fillMaxSize().background(tileTint(s.item, index)))
                QuizTileContent(s.item, Modifier.fillMaxSize(), poke = poke)
            }
        } else {
            Canvas(Modifier.fillMaxSize()) {
                val m = 2.dp.toPx(); val r = CornerRadius(corner.toPx()); val box = Size(size.width - 2 * m, size.height - 2 * m)
                drawRoundRect(Color(0x59FFFFFF), Offset(m, m), box, r)
                drawRoundRect(StickerShade, Offset(m, m), box, r, style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()))))
            }
            MissingSticker(s, Modifier.fillMaxSize(0.76f))
        }
    }
}
private val TILTS = listOf(-3f, 2f, -1.5f, 3f, 1f)
