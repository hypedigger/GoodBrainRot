package com.goodbrainrot.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.QuizType
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.data.HighScores
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.ScoreEntry
import com.goodbrainrot.app.data.Stats
import com.goodbrainrot.app.data.shows
import com.goodbrainrot.app.ui.ball.ToyScore
import com.goodbrainrot.app.ui.sling.blockIcon
import com.goodbrainrot.app.ui.sling.slingTrophies
import com.goodbrainrot.app.ui.dragon.WingBook
import com.goodbrainrot.app.ui.theme.InkColor
import java.util.Locale

// ===========================================================================
// La salle des trophées de l'enfant qui joue : son album, puis une carte par activité où il a déjà gagné quelque
// chose (quiz, morceaux, Vroum, bulles, étoiles, jardin, bateau, Crimson Sky). Ce qu'il n'a pas encore essayé n'est
// pas un mur de cases vides mais une invitation : une rangée de tuiles qui y mènent.
// ===========================================================================

private val T_GOLD = Color(0xFFFFB300)
private val T_CARD = Color(0xF2FFFFFF)

/** Un record daté ; [route] : le jeu d'où il vient. */
private class GameRecord(val route: String, val name: String, val icon: Int, val best: ScoreEntry)

@Composable
fun TrophiesScreen(onOpenActivity: (String) -> Unit, onBack: () -> Unit) {
    val profile by Profiles.version
    val stats = Stats.version.intValue
    val scores = HighScores.version.value
    val child = remember(profile) { Profiles.current() }
    val album = rememberAlbum(profile, stats)?.let { albumCount(it) }
    val quizStars by Settings.quizStars
    val circuits by Settings.vroumStars
    val precision by Settings.gardenPrecision
    val songs = Settings.learnedSongs()
    val records = gameRecords(all = false).groupBy { it.route }
    val boat = remember(scores, profile) { HighScores.boatLap to HighScores.boatStars }
    val jelly = remember(scores, profile) { com.goodbrainrot.app.ui.jelly.JellyProgress.total() }
    val sling = remember(scores, profile) { slingTrophies() }
    val wings = remember(scores, profile) { WingBook.total() to WingBook.medals() }
    val sleuth = remember(scores, profile) { com.goodbrainrot.app.ui.sleuth.SleuthProgress.trophies() }
    // un quiz compte dès qu'un mot y est acquis ou qu'une série est finie
    val quizzes = QUIZ_PAGES.filter { child.shows(it.route) && ((quizStars[it.type.name] ?: 0) > 0 || Stats.learnedCount(categoryKey(it.type)) > 0) }

    // les activités de jeu sans aucun trophée, dans l'ordre de l'île
    val empty = listOf(
        Triple(Routes.VROUM, R.string.activity_vroum, R.drawable.ic_vroum) to (circuits.isEmpty() && Routes.VROUM !in records),
        Triple(Routes.GARDEN, R.string.activity_garden, R.drawable.ic_garden) to (precision.isEmpty() && Routes.GARDEN !in records),
        Triple(Routes.BUBBLES, R.string.activity_bubbles, 0) to (Routes.BUBBLES !in records),
        Triple(Routes.ARENA, R.string.activity_arena, R.drawable.ic_arena) to (Routes.ARENA !in records),
        Triple(Routes.STARS, R.string.activity_stars, 0) to (Routes.STARS !in records),
        Triple(Routes.JUMP, R.string.activity_jump, R.drawable.ic_jump) to (Routes.JUMP !in records),
        Triple(Routes.TOSS, R.string.activity_toss, R.drawable.ic_toss) to (Routes.TOSS !in records),
        Triple(Routes.BROOM, R.string.activity_broom, R.drawable.ic_broom) to (Routes.BROOM !in records),
        Triple(Routes.RUN, R.string.activity_run, R.drawable.ic_run) to (Routes.RUN !in records),
        Triple(Routes.BOA, R.string.activity_boa, R.drawable.ic_boa) to (Routes.BOA !in records),
        Triple(Routes.BALL, R.string.activity_ball, R.drawable.ic_ball) to (Routes.BALL !in records),
        Triple(Routes.HOLE, R.string.activity_hole, R.drawable.ic_hole) to (Routes.HOLE !in records),
        Triple(Routes.MINE, R.string.activity_mine, R.drawable.ic_mine) to (Routes.MINE !in records),
        Triple(Routes.WORDS, R.string.activity_goulu, R.drawable.ic_goulu) to (Routes.WORDS !in records),
        Triple(Routes.PEGS, R.string.activity_pegs, R.drawable.ic_pegs) to (Routes.PEGS !in records),
        Triple(Routes.VILLAGE, R.string.activity_village, R.drawable.ic_village) to (Routes.VILLAGE !in records),
        Triple(Routes.JELLY, R.string.activity_jelly, R.drawable.ic_jelly) to (jelly == 0 && Routes.JELLY !in records),
        Triple(Routes.BOAT, R.string.activity_boat, R.drawable.ic_motorboat) to (boat.first == 0),
        Triple(Routes.SLING, R.string.activity_sling, R.drawable.ic_sling) to (sling.first == 0),
        Triple(Routes.DRAGON, R.string.activity_dragon, R.drawable.ic_dragon) to (wings.first == 0 && Routes.DRAGON !in records),
        Triple(Routes.SHMUP, R.string.activity_shmup, R.drawable.ic_shmup) to (Routes.SHMUP !in records),
        Triple(Routes.LEARN, R.string.activity_learn, R.drawable.ic_learn) to songs.isEmpty(),
        Triple(Routes.SLEUTH, R.string.activity_sleuth, R.drawable.ic_sleuth) to (sleuth.first == 0 && sleuthOpen() && child.shows(Routes.HUB_LETTERS)),
        Triple(Routes.HUB_GUESS, R.string.tab_quiz, R.drawable.ic_hub_recognize) to quizzes.isEmpty()
    ).filter { it.second && child.shows(it.first.first) }.map { it.first }

    PaperScenery(MenuTheme.HOME) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BackButton(onBack = onBack)
                Box(Modifier.weight(1f)) {
                    Row(Modifier.menuGlass(14.dp).height(42.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Canvas(Modifier.size(28.dp)) { trophyCup() }
                        QuizText(stringResource(R.string.trophies_title), maxSp = 21f, modifier = Modifier.weight(1f, fill = false))
                    }
                }
                PurseChip(height = 44.dp) { onOpenActivity(Routes.album()) }
            }
            LazyVerticalStaggeredGrid(
                StaggeredGridCells.Adaptive(300.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalItemSpacing = 12.dp
            ) {
                item(span = StaggeredGridItemSpan.FullLine) { AlbumBanner(album) { onOpenActivity(Routes.album()) } }
                if (quizzes.isNotEmpty()) item {
                    Shelf(3, stringResource(R.string.tab_quiz), { TrophyIcon(R.drawable.ic_hub_recognize) }) {
                        for (q in quizzes) QuizRow(q, quizStars[q.type.name] ?: 0) { onOpenActivity(q.route) }
                    }
                }
                if (songs.isNotEmpty()) item {
                    Shelf(5, stringResource(R.string.activity_learn), { TrophyIcon(R.drawable.ic_learn) }, onPlay = { onOpenActivity(Routes.LEARN) }) {
                        for (inst in LearnInstrument.entries) {
                            val known = learnSongs(inst).filter { "${inst.key}:${it.id}" in songs }
                            if (known.isNotEmpty()) SongRow(inst, known)
                        }
                    }
                }
                if (circuits.isNotEmpty() || Routes.VROUM in records) item {
                    Shelf(7, stringResource(R.string.activity_vroum), { TrophyIcon(R.drawable.ic_vroum) }, onPlay = { onOpenActivity(Routes.VROUM) }) {
                        CircuitStars(circuits)
                        for (r in records[Routes.VROUM].orEmpty()) RecordRow(r)
                    }
                }
                if (precision.isNotEmpty() || Routes.GARDEN in records) item {
                    Shelf(11, stringResource(R.string.activity_garden), { TrophyIcon(R.drawable.ic_garden) }, onPlay = { onOpenActivity(Routes.GARDEN) }) {
                        if (precision.isNotEmpty()) TopiaryMedals(precision)
                        for (r in records[Routes.GARDEN].orEmpty()) RecordRow(r)
                    }
                }
                for ((route, name) in listOf(Routes.BUBBLES to R.string.activity_bubbles, Routes.STARS to R.string.activity_stars, Routes.JUMP to R.string.activity_jump, Routes.TOSS to R.string.activity_toss, Routes.BROOM to R.string.activity_broom, Routes.RUN to R.string.activity_run, Routes.BOA to R.string.activity_boa, Routes.BALL to R.string.activity_ball, Routes.HOLE to R.string.activity_hole, Routes.MINE to R.string.activity_mine, Routes.VILLAGE to R.string.activity_village, Routes.PEGS to R.string.activity_pegs, Routes.WORDS to R.string.activity_goulu, Routes.HOUSE to R.string.house_title, Routes.SHMUP to R.string.activity_shmup)) {
                    val list = records[route] ?: continue
                    item(key = route) {
                        Shelf(route.length * 3, stringResource(name), { GameIcon(route, 34) }, onPlay = { onOpenActivity(route) }) { for (r in list) RecordRow(r) }
                    }
                }
                if (Routes.ARENA in records) item {
                    Shelf(29, stringResource(R.string.activity_arena), { TrophyIcon(R.drawable.ic_arena) }, onPlay = { onOpenActivity(Routes.ARENA) }) { for (r in records[Routes.ARENA].orEmpty()) RecordRow(r) }
                }
                if (jelly > 0 || Routes.JELLY in records) item {
                    Shelf(23, stringResource(R.string.activity_jelly), { TrophyIcon(R.drawable.ic_jelly) }, onPlay = { onOpenActivity(Routes.JELLY) }) {
                        if (jelly > 0) ValueRow(stringResource(R.string.jelly_path), "$jelly / ${3 * com.goodbrainrot.app.ui.jelly.JellyLevels.COUNT}") { quizStar(center, size.width * 0.42f, true) }
                        for (r in records[Routes.JELLY].orEmpty()) RecordRow(r)
                    }
                }
                if (boat.first > 0) item {
                    Shelf(19, stringResource(R.string.activity_boat), { TrophyIcon(R.drawable.ic_motorboat) }, onPlay = { onOpenActivity(Routes.BOAT) }) {
                        ValueRow(stringResource(R.string.trophies_best_lap), lapTime(boat.first)) { stopwatch() }
                        if (boat.second > 0) ValueRow(stringResource(R.string.trophies_starfish), "${boat.second}") { quizStar(center, size.width * 0.42f, true) }
                    }
                }
                if (wings.first > 0 || Routes.DRAGON in records) item {
                    Shelf(31, stringResource(R.string.activity_dragon), { TrophyIcon(R.drawable.ic_dragon) }, onPlay = { onOpenActivity(Routes.DRAGON) }) {
                        ValueRow(stringResource(R.string.sling_stars), "${wings.first} / ${3 * WingBook.LEVELS}") { quizStar(center, size.width * 0.42f, true) }
                        if (wings.second > 0) ValueRow(stringResource(R.string.wing_medals), "${wings.second} / ${2 * WingBook.LEVELS}") { trophyCup() }
                        for (r in records[Routes.DRAGON].orEmpty()) RecordRow(r)
                    }
                }
                if (sleuth.first > 0 && sleuthOpen()) item {
                    Shelf(37, stringResource(R.string.activity_sleuth), { TrophyIcon(R.drawable.ic_sleuth) }, onPlay = { onOpenActivity(Routes.SLEUTH) }) {
                        ValueRow(stringResource(R.string.sleuth_cases), "${sleuth.first} / ${com.goodbrainrot.app.ui.sleuth.Affair.entries.size}") { trophyCup() }
                        ValueRow(stringResource(R.string.sling_stars), "${sleuth.second} / ${3 * com.goodbrainrot.app.ui.sleuth.Affair.entries.size}") { quizStar(center, size.width * 0.42f, true) }
                        for (r in records[Routes.SLEUTH].orEmpty()) RecordRow(r)
                    }
                }
                if (sling.first > 0) item {
                    Shelf(23, stringResource(R.string.activity_sling), { TrophyIcon(R.drawable.ic_sling) }, onPlay = { onOpenActivity(Routes.SLING) }) {
                        ValueRow(stringResource(R.string.sling_stars), "${sling.first} / ${sling.second}") { quizStar(center, size.width * 0.42f, true) }
                        if (sling.third > 0) ValueRow(stringResource(R.string.sling_best_label), "${sling.third}") { blockIcon() }
                    }
                }
                if (empty.isNotEmpty()) item(span = StaggeredGridItemSpan.FullLine) { Discover(empty, onOpenActivity) }
            }
        }
    }
}

private fun lapTime(centis: Int): String = String.format(Locale.US, "%d:%05.2f", centis / 6000, (centis % 6000) / 100f)

// ---------------------------------------------------------------------------
// Cartes
// ---------------------------------------------------------------------------

/** Une étagère : une activité et ce que l'enfant y a gagné. */
@Composable
private fun Shelf(seed: Int, title: String, icon: @Composable () -> Unit, onPlay: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().quizPaper(seed, 24.dp, lift = 4.dp).padding(horizontal = 14.dp, vertical = 11.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            icon()
            QuizText(title, maxSp = 20f, align = TextAlign.Start, modifier = Modifier.weight(1f))
            if (onPlay != null) PlayPill(onClick = onPlay)
        }
        content()
    }
}

/** [count] null : pas encore compté (le tout premier instant), les chiffres et la jauge arrivent ensuite sans rien déplacer. */
@Composable
private fun AlbumBanner(count: Pair<Int, Int>?, onClick: () -> Unit) {
    val title = stringResource(R.string.album_title)
    Row(
        Modifier.fillMaxWidth().quizPaper(2, 26.dp, color = Color(0xFFFFE3EC), lift = 6.dp)
            .clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClickLabel = title, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Canvas(Modifier.size(62.dp)) { albumBook() }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuizText(title, maxSp = 22f, modifier = Modifier.weight(1f, fill = false))
                if (count != null) QuizText("${count.first} / ${count.second}", maxSp = 17f, weight = FontWeight.Bold, color = CoinInk)
            }
            Gauge(if (count == null) 0f else count.first.toFloat() / count.second.coerceAtLeast(1), Color(0xFFE2659A), Modifier.fillMaxWidth().height(10.dp))
        }
    }
}

@Composable
private fun Gauge(share: Float, color: Color, modifier: Modifier) = Canvas(modifier) {
    val r = CornerRadius(size.height / 2f)
    drawRoundRect(Color(0x1F3D3550), size = size, cornerRadius = r)
    if (share > 0f) drawRoundRect(color, size = Size((size.width * share.coerceAtMost(1f)).coerceAtLeast(size.height), size.height), cornerRadius = r)
}

@Composable
private fun Stars3(n: Int, side: Int) = Canvas(Modifier.size((side * 3.2f).dp, side.dp).clearAndSetSemantics { contentDescription = "$n / 3" }) {
    for (k in 0 until 3) quizStar(Offset(size.width * (k + 0.5f) / 3f, center.y), size.height * 0.42f, k < n)
}

@Composable
private fun TrophyIcon(res: Int) = Image(painterResource(res), null, Modifier.size(38.dp))

/** L'image d'un quiz : son icône, ou un de ses items quand l'icône du menu a un visage. */
@Composable
private fun QuizIcon(q: QuizPageDef) {
    val context = LocalContext.current
    if (q.iconRes != 0) Image(painterResource(q.iconRes), null, Modifier.size(32.dp))
    else remember(q) { buildPool(context, q.type).firstOrNull() }?.let { Box(Modifier.size(32.dp).clip(RoundedCornerShape(8.dp))) { QuizTileContent(it, Modifier.fillMaxSize()) } }
}

/** Un quiz : ses mots acquis et sa meilleure série ; le toucher y ramène. */
@Composable
private fun QuizRow(q: QuizPageDef, stars: Int, onClick: () -> Unit) {
    val context = LocalContext.current
    val learned = Stats.learnedCount(categoryKey(q.type))
    val total = remember(q) { if (q.type == QuizType.MAMA) com.goodbrainrot.app.data.MamaPairs.playable(context).size else buildPool(context, q.type).size }
    Row(
        Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        QuizIcon(q)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            QuizText(stringResource(q.titleRes), maxSp = 15f, weight = FontWeight.Bold, align = TextAlign.Start)
            Gauge(learned.toFloat() / total.coerceAtLeast(1), Color(0xFF45C07A), Modifier.fillMaxWidth().height(7.dp))
        }
        QuizText("$learned", maxSp = 15f, color = Color(0xFF1E7A3C), modifier = Modifier.widthIn(min = 22.dp))
        Stars3(stars, 22)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SongRow(inst: LearnInstrument, known: List<LearnSong>) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Image(painterResource(inst.iconRes), stringResource(inst.titleRes), Modifier.size(34.dp))
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            known.forEachIndexed { i, s ->
                val title = stringResource(s.titleRes)
                Box(Modifier.size(42.dp).quizPaper(i * 5 + 2, 10.dp, color = Color.White, lift = 2.dp).padding(4.dp).clearAndSetSemantics { contentDescription = title }) {
                    QuizTileContent(remember(s.id) { songSticker(s) }, Modifier.fillMaxSize())
                }
            }
        }
        QuizText("${known.size} / ${learnSongs(inst).size}", maxSp = 14f, weight = FontWeight.Bold, color = CoinInk)
    }
}

/** Les circuits où il y a des étoiles : la carte, le nom, et le total de la Course, du chrono et de l'Arcade. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CircuitStars(stars: Map<String, Int>) {
    val won = THEMES.mapNotNull { t ->
        val sum = stars.entries.sumOf { (k, v) -> if (k.substringBeforeLast('_') == t.key) v else 0 }
        if (sum > 0) t to sum else null
    }
    if (won.isEmpty()) return
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((t, sum) in won) {
            val name = stringResource(t.nameRes)
            Column(Modifier.width(76.dp).clearAndSetSemantics { contentDescription = "$name $sum" }, horizontalAlignment = Alignment.CenterHorizontally) {
                DrawableSticker(t.card, Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(12.dp)), crop = true)
                QuizText(name, maxSp = 12f, minSp = 7f, weight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Canvas(Modifier.size(16.dp)) { quizStar(center, size.width * 0.42f, true) }
                    QuizText("$sum", maxSp = 14f, color = CoinInk)
                }
            }
        }
    }
}

private val MEDALS = listOf(Color(0xFFFFC93D), Color(0xFFC3CBD8), Color(0xFFD99A62))

/** Topiaire : une médaille par forme déjà taillée (or dès 95 %, argent dès 80 %). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TopiaryMedals(precision: Map<Int, Int>) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for ((shape, p) in precision.toSortedMap()) if (p > 0) Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(46.dp)) {
                val r = size.width / 2f
                drawCircle(MEDALS[if (p >= 95) 0 else if (p >= 80) 1 else 2], r)
                drawCircle(Color.White.copy(alpha = 0.55f), r * 0.80f, style = Stroke(r * 0.09f))
                topiary(shape, r * 0.62f)
            }
            QuizText("$p %", maxSp = 13f, weight = FontWeight.Bold)
        }
    }
}

/** Les sept formes de la Topiaire, en buis : boule, cube, cône, lapin, étoile, cœur, canard. */
private fun DrawScope.topiary(shape: Int, r: Float) {
    val c = center; val leaf = Color(0xFF2F8F4E)
    fun at(x: Float, y: Float) = Offset(c.x + x * r, c.y + y * r)
    when (shape) {
        0 -> drawCircle(leaf, r * 0.85f, c)
        1 -> drawRoundRect(leaf, at(-0.75f, -0.75f), Size(r * 1.5f, r * 1.5f), CornerRadius(r * 0.18f))
        2 -> Path().apply { at(0f, -0.95f).let { moveTo(it.x, it.y) }; at(0.8f, 0.8f).let { lineTo(it.x, it.y) }; at(-0.8f, 0.8f).let { lineTo(it.x, it.y) }; close() }
            .let { drawPath(it, leaf); drawPath(it, leaf, style = Stroke(r * 0.16f, join = StrokeJoin.Round)) }
        3 -> {
            for (s in listOf(-1f, 1f)) drawOval(leaf, at(s * 0.36f - 0.2f, -1.05f), Size(r * 0.4f, r * 1.0f))
            drawCircle(leaf, r * 0.62f, at(0f, 0.32f))
        }
        4 -> drawPath(goldStar(c, r), leaf)
        5 -> Path().apply {
            at(0f, 0.85f).let { moveTo(it.x, it.y) }
            fun cu(x1: Float, y1: Float, x2: Float, y2: Float, x: Float, y: Float) { val a = at(x1, y1); val b = at(x2, y2); val e = at(x, y); cubicTo(a.x, a.y, b.x, b.y, e.x, e.y) }
            cu(-1.4f, -0.15f, -0.7f, -1.2f, 0f, -0.4f); cu(0.7f, -1.2f, 1.4f, -0.15f, 0f, 0.85f); close()
        }.let { drawPath(it, leaf) }
        else -> {
            drawOval(leaf, at(-0.9f, -0.05f), Size(r * 1.7f, r * 0.9f)); drawCircle(leaf, r * 0.42f, at(0.42f, -0.42f))
            drawOval(leaf, at(0.68f, -0.48f), Size(r * 0.5f, r * 0.24f))
        }
    }
}

@Composable
private fun RecordRow(r: GameRecord) = ValueRow(r.name.substringAfter(" · ", stringResource(R.string.vroum_best)), "${r.best.score}", sub = r.best.name) { trophyCup() }

@Composable
private fun ValueRow(name: String, value: String, sub: String? = null, icon: DrawScope.() -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Canvas(Modifier.size(26.dp), icon)
        Column(Modifier.weight(1f)) {
            QuizText(name, maxSp = 15f, weight = FontWeight.Bold, align = TextAlign.Start)
            if (sub != null) QuizText(sub, maxSp = 12f, weight = FontWeight.Medium, color = QuizInk.copy(alpha = 0.7f), align = TextAlign.Start)
        }
        QuizText(value, maxSp = 20f, color = CoinInk)
    }
}

/** Coupe dorée à deux anses. */
internal fun DrawScope.trophyCup() {
    val w = size.minDimension; val o = Offset(center.x - w / 2f, center.y - w / 2f)
    fun p(x: Float, y: Float) = Offset(o.x + x * w, o.y + y * w)
    val edge = Color(0xFFB97300); val gold = Color(0xFFFFC93D)
    for (k in 0..1) for (s in listOf(0.10f, 0.62f)) drawArc(if (k == 0) edge else gold, 0f, 360f, false, p(s, 0.16f), Size(w * 0.28f, w * 0.30f), style = Stroke(w * (if (k == 0) 0.12f else 0.055f)))
    val cup = Path().apply {
        p(0.24f, 0.08f).let { moveTo(it.x, it.y) }; p(0.76f, 0.08f).let { lineTo(it.x, it.y) }
        val a = p(0.76f, 0.52f); val b = p(0.60f, 0.62f); val e = p(0.50f, 0.62f); cubicTo(a.x, a.y, b.x, b.y, e.x, e.y)
        val a2 = p(0.40f, 0.62f); val b2 = p(0.24f, 0.52f); val e2 = p(0.24f, 0.08f); cubicTo(a2.x, a2.y, b2.x, b2.y, e2.x, e2.y); close()
    }
    val line = Stroke(w * 0.075f, join = StrokeJoin.Round)
    drawLine(edge, p(0.5f, 0.60f), p(0.5f, 0.84f), w * 0.17f); drawLine(gold, p(0.5f, 0.60f), p(0.5f, 0.84f), w * 0.09f)
    drawPath(cup, edge, style = line); drawPath(cup, gold)
    drawRoundRect(edge, p(0.24f, 0.78f), Size(w * 0.52f, w * 0.17f), CornerRadius(w * 0.05f)); drawRoundRect(Color(0xFF9C5B3B), p(0.28f, 0.815f), Size(w * 0.44f, w * 0.10f), CornerRadius(w * 0.03f))
    drawPath(goldStar(p(0.5f, 0.31f), w * 0.13f), Color(0xFFFFF3C0))
}

private fun DrawScope.stopwatch() {
    val r = size.minDimension * 0.38f; val c = Offset(center.x, center.y + r * 0.18f)
    drawLine(Color(0xFF21506A), Offset(c.x, c.y - r * 1.35f), Offset(c.x, c.y - r), r * 0.34f, StrokeCap.Round)
    drawCircle(Color(0xFF21506A), r, c); drawCircle(Color(0xFFD9F4F2), r * 0.76f, c)
    drawLine(Color(0xFFFA7566), c, Offset(c.x + r * 0.34f, c.y - r * 0.42f), r * 0.17f, StrokeCap.Round)
}

/** Bulles et Pluie d'étoiles : dessinées (leurs icônes ont un visage) ; les autres jeux, leur icône. */
@Composable
private fun GameIcon(route: String, side: Int, icon: Int = R.drawable.ic_shmup) = when (route) {
    Routes.BUBBLES -> Canvas(Modifier.size(side.dp)) {
        val w = size.width
        for ((x, y, r) in listOf(Triple(0.36f, 0.62f, 0.28f), Triple(0.70f, 0.36f, 0.21f), Triple(0.74f, 0.80f, 0.13f))) {
            val c = Offset(x * w, y * w)
            drawCircle(Color(0xFF8FD3FF), r * w, c); drawCircle(Color(0xFF3E8DEB), r * w, c, style = Stroke(w * 0.045f))
            drawArc(Color.White, 200f, 70f, false, Offset(c.x - r * w * 0.62f, c.y - r * w * 0.62f), Size(r * w * 1.24f, r * w * 1.24f), style = Stroke(w * 0.05f, cap = StrokeCap.Round))
        }
    }
    Routes.STARS -> Canvas(Modifier.size(side.dp)) {
        quizStar(Offset(size.width * 0.42f, size.height * 0.56f), size.width * 0.34f, true)
        quizStar(Offset(size.width * 0.80f, size.height * 0.26f), size.width * 0.16f, true)
    }
    Routes.JUMP -> Image(painterResource(R.drawable.ic_jump), null, Modifier.size(side.dp))
    Routes.TOSS -> Image(painterResource(R.drawable.ic_toss), null, Modifier.size(side.dp))
    Routes.BROOM -> Image(painterResource(R.drawable.ic_broom), null, Modifier.size(side.dp))
    Routes.RUN -> Image(painterResource(R.drawable.ic_run), null, Modifier.size(side.dp))
    Routes.BOA -> Image(painterResource(R.drawable.ic_boa), null, Modifier.size(side.dp))
    else -> Image(painterResource(if (route == Routes.BALL) R.drawable.ic_ball else if (route == Routes.HOLE) R.drawable.ic_hole else if (route == Routes.MINE) R.drawable.ic_mine else if (route == Routes.WORDS) R.drawable.ic_goulu else if (route == Routes.HOUSE) R.drawable.ic_house else if (route == Routes.VILLAGE) R.drawable.ic_village else if (route == Routes.PEGS) R.drawable.ic_pegs else icon), null, Modifier.size(side.dp))
}

/** Ce qui reste à essayer : des tuiles qui invitent, jamais une liste de cases vides. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Discover(entries: List<Triple<String, Int, Int>>, onOpen: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.menuGlass(14.dp).padding(horizontal = 16.dp, vertical = 5.dp)) { QuizText(stringResource(R.string.trophies_discover), maxSp = 17f) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            entries.forEachIndexed { i, (route, name, icon) ->
                Column(
                    Modifier.size(104.dp, 112.dp).quizPaper(50 + i, 22.dp, color = Color(0xFFFFFBEC), lift = 4.dp)
                        .clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { onOpen(route) }.padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween
                ) {
                    GameIcon(route, 56, icon)
                    QuizText(stringResource(name), maxSp = 13f, minSp = 7f, maxLines = 2, weight = FontWeight.Bold, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Records datés
// ---------------------------------------------------------------------------

/** Meilleur score de chaque jeu et mode de l'enfant actif. [all] = false (côté enfant) : pas ceux d'un jeu masqué à son âge. */
@Composable
private fun gameRecords(all: Boolean): List<GameRecord> {
    @Suppress("UNUSED_EXPRESSION") HighScores.version.value
    val vroum = stringResource(R.string.activity_vroum); val garden = stringResource(R.string.activity_garden); val sky = stringResource(R.string.activity_shmup)
    val bubbles = stringResource(R.string.activity_bubbles); val starRain = stringResource(R.string.activity_stars)
    val expert = stringResource(R.string.arcade_lv_expert); val starStorm = stringResource(R.string.stars_lv_expert)
    val profileVersion by Profiles.version
    val child = remember(profileVersion) { Profiles.current() }
    val hard = stringResource(R.string.shmup_mode_hard).lowercase().replaceFirstChar { it.uppercase() }
    class Board(val key: String, val route: String, val name: String, val icon: Int)
    val bubblesHands = bubbles + " · " + stringResource(R.string.bubbles_hands)
    // une autre durée de partie que celle par défaut (choisie, ou celle de son âge) a ses propres tableaux
    val timed = listOf(
        Board(HighScores.Games.BUBBLES, Routes.BUBBLES, bubbles, R.drawable.ic_bubbles) to Settings.bubblesDurationNow(),
        Board(HighScores.Games.BUBBLES_HANDS, Routes.BUBBLES, bubblesHands, R.drawable.ic_bubbles) to Settings.bubblesDurationNow(),
        Board(HighScores.Games.STARS, Routes.STARS, starRain, R.drawable.ic_star) to Settings.starsDurationNow()
    ).filter { it.second != ARCADE_DEFAULT_DURATION }.flatMap { (g, sec) ->
        val len = "%d:%02d".format(sec / 60, sec % 60)
        listOf(ArcadeLevel.CHILD to "", ArcadeLevel.EXPERT to (if (g.route == Routes.STARS) starStorm else expert) + " ").map { (lv, suffix) ->
            Board(arcadeScoreKey(g.key, lv, sec), g.route, "${g.name} · $suffix$len", g.icon)
        }
    }
    val boards = listOf(
        Board(HighScores.Games.SHMUP, Routes.SHMUP, sky, R.drawable.ic_shmup),
        Board(HighScores.Games.SHMUP_HARD, Routes.SHMUP, "$sky · $hard", R.drawable.ic_shmup),
        Board(HighScores.Games.SHMUP_TIMED, Routes.SHMUP, sky + " · " + stringResource(R.string.trophies_mode_score_attack), R.drawable.ic_shmup),
        Board(HighScores.Games.SHMUP_BOSSRUSH, Routes.SHMUP, sky + " · " + stringResource(R.string.trophies_mode_boss_rush), R.drawable.ic_shmup),
        Board(HighScores.Games.VROUM, Routes.VROUM, vroum + " · " + stringResource(R.string.vroum_race), R.drawable.ic_vroum),
        Board(HighScores.Games.VROUM_ENDLESS, Routes.VROUM, vroum + " · " + stringResource(R.string.vroum_endless), R.drawable.ic_vroum),
        Board(HighScores.Games.GARDEN_ZEN, Routes.GARDEN, garden + " · " + stringResource(R.string.gz_mode_zen), R.drawable.ic_garden),
        Board(HighScores.Games.GARDEN_RUSH, Routes.GARDEN, garden + " · " + stringResource(R.string.gz_mode_rush), R.drawable.ic_garden),
        Board(HighScores.Games.GARDEN_SLICE, Routes.GARDEN, garden + " · " + stringResource(R.string.gz_mode_slice), R.drawable.ic_garden),
        Board(HighScores.Games.ARENA, Routes.ARENA, stringResource(R.string.activity_arena) + " · " + stringResource(R.string.arena_bravos), R.drawable.ic_arena),
        Board(HighScores.Games.JELLY_CALM, Routes.JELLY, stringResource(R.string.activity_jelly) + " · " + stringResource(R.string.jelly_calm), R.drawable.ic_jelly),
        // bulles / étoiles : un tableau par niveau (clé historique = niveau enfant, durée par défaut)
        Board(HighScores.Games.BUBBLES, Routes.BUBBLES, bubbles, R.drawable.ic_bubbles),
        Board(arcadeScoreKey(HighScores.Games.BUBBLES, ArcadeLevel.EXPERT, ARCADE_DEFAULT_DURATION), Routes.BUBBLES, "$bubbles · $expert", R.drawable.ic_bubbles),
        Board(HighScores.Games.BUBBLES_HANDS, Routes.BUBBLES, bubblesHands, R.drawable.ic_bubbles),
        Board(arcadeScoreKey(HighScores.Games.BUBBLES_HANDS, ArcadeLevel.EXPERT, ARCADE_DEFAULT_DURATION), Routes.BUBBLES, "$bubblesHands · $expert", R.drawable.ic_bubbles),
        Board(HighScores.Games.STARS, Routes.STARS, starRain, R.drawable.ic_star),
        Board(arcadeScoreKey(HighScores.Games.STARS, ArcadeLevel.EXPERT, ARCADE_DEFAULT_DURATION), Routes.STARS, "$starRain · $starStorm", R.drawable.ic_star),
        Board(HighScores.Games.PINBALL + "lagoon", Routes.HOUSE, stringResource(R.string.house_w_pinball) + " · " + stringResource(R.string.pin_lagoon), R.drawable.ic_house),
        Board(HighScores.Games.PINBALL + "greenhouse", Routes.HOUSE, stringResource(R.string.house_w_pinball) + " · " + stringResource(R.string.pin_greenhouse), R.drawable.ic_house),
        Board(HighScores.Games.PINBALL + "workshop", Routes.HOUSE, stringResource(R.string.house_w_pinball) + " · " + stringResource(R.string.pin_workshop), R.drawable.ic_house),
        Board(HighScores.Games.PUFFER, Routes.HOUSE, stringResource(R.string.house_game_puffer), R.drawable.ic_house),
        Board(HighScores.Games.MINE, Routes.MINE, stringResource(R.string.activity_mine), R.drawable.ic_mine),
        Board(HighScores.Games.WORDS, Routes.WORDS, stringResource(R.string.activity_goulu), R.drawable.ic_goulu),
        Board(HighScores.Games.WORDS_HUNGRY, Routes.WORDS, stringResource(R.string.activity_goulu) + " · " + stringResource(R.string.words_hungry), R.drawable.ic_goulu),
        Board(HighScores.Games.SLEUTH, Routes.SLEUTH, stringResource(R.string.activity_sleuth) + " · " + stringResource(R.string.sleuth_alone), R.drawable.ic_sleuth),
        Board(HighScores.Games.ALIVE, Routes.DRAWING, stringResource(R.string.alive_name), R.drawable.ic_hub_create),
        Board(HighScores.Games.VILLAGE + 5, Routes.VILLAGE, stringResource(R.string.activity_village) + " · " + stringResource(R.string.village_small), R.drawable.ic_village),
        Board(HighScores.Games.VILLAGE + 6, Routes.VILLAGE, stringResource(R.string.activity_village) + " · " + stringResource(R.string.village_large), R.drawable.ic_village),
        Board(HighScores.Games.PEGS + 0, Routes.PEGS, stringResource(R.string.activity_pegs) + " · 1 2 3", R.drawable.ic_pegs),
        Board(HighScores.Games.PEGS + 1, Routes.PEGS, stringResource(R.string.activity_pegs) + " · " + stringResource(R.string.vroum_diff_easy), R.drawable.ic_pegs),
        Board(HighScores.Games.PEGS + 2, Routes.PEGS, stringResource(R.string.activity_pegs) + " · " + stringResource(R.string.vroum_diff_medium), R.drawable.ic_pegs),
        Board(HighScores.Games.PEGS + 3, Routes.PEGS, stringResource(R.string.activity_pegs) + " · " + stringResource(R.string.vroum_diff_hard), R.drawable.ic_pegs),
        Board(HighScores.Games.JUMP, Routes.JUMP, stringResource(R.string.activity_jump), R.drawable.ic_jump),
    ) + com.goodbrainrot.app.ui.toss.TossPlace.entries.flatMap { p -> val name = stringResource(R.string.activity_toss) + " · " + stringResource(p.label); listOf(Board(p.board(false), Routes.TOSS, name, R.drawable.ic_toss), Board(p.board(true), Routes.TOSS, "$name · 1 2 3", R.drawable.ic_toss)) } + timed + listOf("tour" to R.string.vroum_diff_easy, "1" to R.string.vroum_diff_medium, "2" to R.string.vroum_diff_hard).map { (m, name) -> Board(HighScores.Games.BROOM + m, Routes.BROOM, stringResource(R.string.activity_broom) + " · " + stringResource(name), R.drawable.ic_broom) } + listOf(1 to "", 0 to " · 1 2 3", 2 to " · $hard").map { (m, suffix) -> Board(HighScores.Games.RUN + m, Routes.RUN, stringResource(R.string.activity_run) + suffix, R.drawable.ic_run) } + listOf(1 to "", 0 to " · 1 2 3", 2 to " · $hard").map { (m, suffix) -> Board(HighScores.Games.BOA + m, Routes.BOA, stringResource(R.string.activity_boa) + suffix, R.drawable.ic_boa) } + com.goodbrainrot.app.ui.dragon.WING_NAMES.mapIndexed { i, n ->
        Board(HighScores.Games.WINGS + i, Routes.DRAGON, stringResource(R.string.activity_dragon) + " · " + stringResource(n), R.drawable.ic_dragon)
    } + listOf(
        // un tableau par lieu et par mode ; l'ancien (le nombre d'objets) reste, sous son nom
        Triple(HighScores.Games.BALL, Routes.BALL, com.goodbrainrot.app.ui.ball.TOWN_KEYS to com.goodbrainrot.app.ui.ball.TOWN_NAMES), Triple(HighScores.Games.HOLE, Routes.HOLE, com.goodbrainrot.app.ui.hole.PLACE_KEYS to com.goodbrainrot.app.ui.hole.PLACE_NAMES)
    ).flatMap { (game, route, places) ->
        val title = stringResource(if (route == Routes.BALL) R.string.activity_ball else R.string.activity_hole); val icon = if (route == Routes.BALL) R.drawable.ic_ball else R.drawable.ic_hole
        places.first.indices.flatMap { i ->
            val name = "$title · " + stringResource(places.second[i]); val key = game + places.first[i]
            listOf(ToyScore.key(key, false) to R.string.ball_mode_calm, ToyScore.key(key, true) to R.string.ball_mode_race, key to R.string.ball_old_record).map { (k, mode) -> Board(k, route, name + " · " + stringResource(mode), icon) } +
                (if (route == Routes.HOLE) com.goodbrainrot.app.ui.hole.placeKey(places.first[i], true).let { solo -> val who = stringResource(R.string.hole_solo); listOf(ToyScore.key(solo, false) to R.string.ball_mode_calm, ToyScore.key(solo, true) to R.string.ball_mode_race).map { (k, mode) -> Board(k, route, "$name · $who · " + stringResource(mode), icon) } } else emptyList())
        }
    }
    return boards.filter { (all || child.shows(it.route)) && (it.route != Routes.SLEUTH || sleuthOpen()) }
        .mapNotNull { b -> HighScores.top(b.key).firstOrNull()?.takeIf { it.score > 0 }?.let { GameRecord(b.route, b.name, b.icon, it) } }
}

/** Les records de l'enfant actif, en liste serrée, pour l'espace parents (tous les jeux, même masqués à son âge). */
@Composable
internal fun GameRecords() {
    val records = gameRecords(all = true)
    Column {
        if (records.isEmpty()) Text(stringResource(R.string.trophies_none), color = InkColor.copy(alpha = 0.7f), fontSize = 15.sp, modifier = Modifier.padding(8.dp))
        for (r in records) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(18.dp)).background(T_CARD).padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GameIcon(r.route, 26, r.icon)
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(r.name, color = InkColor, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(r.best.name, color = InkColor.copy(alpha = 0.7f), fontSize = 12.sp, maxLines = 1)
                }
                Text("${r.best.score}", color = T_GOLD, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            }
        }
    }
}
