package com.goodbrainrot.app.ui

import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.MenuSfx
import com.goodbrainrot.app.audio.SoundEngine
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

private val TILTS = floatArrayOf(-1.6f, 1.2f, -0.8f, 1.8f, 0.7f, -1.3f)
/** Durée d'appui pour jeter un dessin : la même que les autres gestes réservés aux parents. */
private const val HOLD_MS = 3000

/** La galerie de l'enfant : une feuille neuve, un coloriage, puis tous ses dessins. */
@Composable
internal fun DrawingGallery(onBack: () -> Unit) {
    val version = DrawingStore.version.intValue
    val drawings by produceState<List<SavedDrawing>?>(null, version) { value = DrawingStore.list() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight
        val big = minOf(maxWidth, maxHeight) > 600.dp
        val under = WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()     // la liste passe sous la barre du bas
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Header(stringResource(R.string.draw_gallery), onBack)
            LazyVerticalGrid(
                GridCells.Adaptive(if (big) 210.dp else 146.dp), Modifier.bleed(bottomOnly = true).widthIn(max = 1200.dp).fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp + under),
                horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item(key = "new") { StartCard(stringResource(R.string.draw_new), 3, Color(0xFFFFE9A8), { Atelier.newSheet(null, land) }) { BlankSheet() } }
                item(key = "page") { StartCard(stringResource(R.string.draw_colour), 8, Color(0xFFCDE9FF), { Atelier.choosePage() }) { PageLines(COLOURING_PAGES[5], false, Modifier.fillMaxSize()) } }
                val all = drawings
                if (all != null && all.isEmpty()) item(key = "none", span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                        QuizText(
                            stringResource(R.string.draw_empty), maxSp = 17f, maxLines = 3, weight = FontWeight.Bold,
                            modifier = Modifier.widthIn(max = 420.dp).menuGlass(18.dp).padding(horizontal = 18.dp, vertical = 12.dp)
                        )
                    }
                }
                itemsIndexed(all ?: emptyList(), key = { _, d -> d.id }) { i, d -> DrawingCard(d, i) }
            }
        }
    }
}

@Composable
private fun Header(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        BackButton(onBack = onBack)
        Box(Modifier.menuGlass(14.dp).height(40.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) { QuizText(title, maxSp = 20f) }
    }
}

/** Les deux façons de commencer, en grand. */
@Composable
private fun StartCard(label: String, seed: Int, color: Color, onClick: () -> Unit, picture: @Composable BoxScope.() -> Unit) {
    Column(
        Modifier.aspectRatio(0.86f).quizPaper(seed, 22.dp, color = color, lift = 5.dp)
            .clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { MenuSfx.tap("create"); onClick() }
            .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.weight(1f).aspectRatio(0.75f).quizPaper(seed + 1, 6.dp, lift = 2.dp), contentAlignment = Alignment.Center, content = picture)
        Box(Modifier.fillMaxWidth().height(40.dp), contentAlignment = Alignment.Center) { QuizText(label, maxSp = 19f, maxLines = 2) }
    }
}

/** La feuille blanche : un gribouillis et son crayon. */
@Composable
private fun BoxScope.BlankSheet() {
    Canvas(Modifier.fillMaxSize().padding(8.dp)) {
        val w = size.width; val h = size.height
        val p = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.12f, h * 0.70f)
            cubicTo(w * 0.10f, h * 0.35f, w * 0.40f, h * 0.35f, w * 0.34f, h * 0.62f)
            cubicTo(w * 0.28f, h * 0.88f, w * 0.62f, h * 0.88f, w * 0.60f, h * 0.60f)
        }
        drawPath(p, Color(0xFF2273E6), style = Stroke(w * 0.075f, cap = StrokeCap.Round))
    }
    Canvas(Modifier.align(Alignment.TopEnd).fillMaxSize(0.62f).padding(4.dp).graphicsLayer { rotationZ = 178f }) { toolIcon(DrawTool.CRAYON, DRAW_COLORS[14]) }
}

/** Le trait d'un coloriage, en petit. */
@Composable
private fun PageLines(page: ColouringPage, land: Boolean, modifier: Modifier) {
    val img by produceState(DrawingStore.cachedPage(page, land), page, land) { value = DrawingStore.pageThumb(page, land) }
    img?.let { Image(it, null, modifier, contentScale = ContentScale.Fit, colorFilter = ColorFilter.tint(QuizInk)) }
}

/** Un dessin accroché : le toucher le rouvre ; la corbeille se maintient. */
@Composable
private fun DrawingCard(d: SavedDrawing, i: Int) {
    val img by produceState(DrawingStore.cached(d), d.id, d.at) { value = DrawingStore.thumb(d) }
    val day = remember(d.at) { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(d.at)) }
    val label = stringResource(R.string.draw_open, day)
    Box(Modifier.aspectRatio(0.86f).graphicsLayer { rotationZ = TILTS[i % TILTS.size] }, contentAlignment = Alignment.Center) {
        // la feuille garde son sens, haute ou large
        val land = d.id.endsWith("_l")
        Box(
            (if (land) Modifier.fillMaxWidth().aspectRatio(4f / 3f) else Modifier.fillMaxSize().padding(horizontal = 4.dp).aspectRatio(0.75f))
                .quizPaper(20 + i, 6.dp, lift = 5.dp)
                .clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { MenuSfx.tap("create"); Atelier.openSheet(d.id) }
                .semantics { contentDescription = label }
                .padding(7.dp)
        ) { img?.let { Image(it, null, Modifier.fillMaxSize()) } }
        HoldTrash(Modifier.align(Alignment.BottomEnd)) { SoundEngine.playErase(); DrawingStore.delete(d.id) }
    }
}

/** La corbeille d'un dessin : un cercle se remplit tant qu'on appuie ; relâchée trop tôt, elle explique le geste. */
@Composable
private fun HoldTrash(modifier: Modifier, onDone: () -> Unit) {
    val context = LocalContext.current
    val hint = stringResource(R.string.draw_delete_hint)
    val scope = rememberCoroutineScope()
    val held = remember { Animatable(0f) }
    Box(
        modifier.size(48.dp)
            .semantics { contentDescription = hint; role = Role.Button }
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    val run = scope.launch { held.snapTo(0f); held.animateTo(1f, tween(HOLD_MS, easing = LinearEasing)); onDone() }
                    val released = tryAwaitRelease()
                    if (run.isActive) {
                        run.cancel()
                        if (released) Toast.makeText(context, hint, Toast.LENGTH_SHORT).show()
                    }
                    scope.launch { held.animateTo(0f, tween(160)) }
                })
            }
            .padding(4.dp).clip(CircleShape).background(Color(0xF2FFFFFF)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val s = 4.dp.toPx()
            drawCircle(Color(0x338F84A8), size.width / 2f - s / 2f, style = Stroke(1.dp.toPx()))
            if (held.value > 0f) drawArc(Color(0xFFE5484D), -90f, 360f * held.value, false, Offset(s / 2, s / 2), Size(size.width - s, size.height - s), style = Stroke(s, cap = StrokeCap.Round))
        }
        Image(painterResource(R.drawable.ic_trash), null, Modifier.size(21.dp))
    }
}

/** Le choix d'un coloriage. */
@Composable
internal fun ColouringPicker() {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = maxWidth > maxHeight
        val big = minOf(maxWidth, maxHeight) > 600.dp
        val under = WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()     // la liste passe sous la barre du bas
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Header(stringResource(R.string.draw_choose)) { Atelier.leaveSheet() }
            LazyVerticalGrid(
                GridCells.Adaptive(if (big) 200.dp else if (land) 150.dp else 98.dp), Modifier.bleed(bottomOnly = true).widthIn(max = 1200.dp).fillMaxSize(),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 24.dp + under),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(COLOURING_PAGES, key = { _, p -> p.key }) { i, p ->
                    val label = stringResource(R.string.draw_page_cd, i + 1)
                    Box(
                        Modifier.aspectRatio(if (land) 4f / 3f else 0.75f).graphicsLayer { rotationZ = TILTS[i % TILTS.size] * 0.7f }.quizPaper(60 + i, 8.dp, lift = 4.dp)
                            .clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { MenuSfx.tap("create"); Atelier.newSheet(p, land) }
                            .semantics { contentDescription = label }
                            .padding(5.dp)
                    ) { PageLines(p, land, Modifier.fillMaxSize()) }
                }
            }
        }
    }
}
