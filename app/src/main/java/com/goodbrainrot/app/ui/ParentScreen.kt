package com.goodbrainrot.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.Alphabets
import com.goodbrainrot.app.data.ContentCategory
import com.goodbrainrot.app.data.ContentRepository
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.Stats
import com.goodbrainrot.app.data.shows
import com.goodbrainrot.app.ui.theme.InkColor
import com.goodbrainrot.app.ui.theme.PastelRainbow

private data class ParentCat(val labelRes: Int, val key: String, val route: String, val total: (android.content.Context) -> Int)

private val PARENT_CATS = listOf(
    ParentCat(R.string.activity_guess_animal, "animals", Routes.QUIZ_IMG_ANIMAL) {
        ContentRepository.guessPool(it, listOf(ContentCategory.ANIMAL)).size
    },
    ParentCat(R.string.activity_guess_vehicle, "vehicles", Routes.QUIZ_IMG_VEHICLE) {
        ContentRepository.guessPool(it, listOf(ContentCategory.VEHICLE)).size
    },
    ParentCat(R.string.activity_guess_dino, "dinos", Routes.QUIZ_IMG_DINO) {
        ContentRepository.guessPool(it, listOf(ContentCategory.DINO)).size
    },
    ParentCat(R.string.activity_guess_flower, "flowers", Routes.QUIZ_IMG_FLOWER) {
        ContentRepository.guessPool(it, listOf(ContentCategory.FLOWER)).size
    },
    ParentCat(R.string.activity_guess_tree, "trees", Routes.QUIZ_IMG_TREE) {
        ContentRepository.guessPool(it, listOf(ContentCategory.TREE)).size
    },
    // Totaux = taille réelle des séries du quiz (buildPool de QuizScreen) : chiffres 0..9, 8 couleurs,
    // toutes les formes de ShapeKind, « Compte » de 1 à 10.
    ParentCat(R.string.activity_guess_number, "number", Routes.QUIZ_NUMBER) { 10 },
    ParentCat(R.string.activity_guess_letter, "letter", Routes.QUIZ_LETTER) {
        Alphabets.forLanguage(Tts.currentLocale().language).size
    },
    ParentCat(R.string.activity_first_sound, "first_sound", Routes.FIRST_SOUND) { com.goodbrainrot.app.ui.school.heardLetters(it).size },
    ParentCat(R.string.activity_words, "words", Routes.FIRST_WORDS) {
        com.goodbrainrot.app.ui.school.LetterWords.toSpell(it, Tts.currentLocale().language).size
    },
    ParentCat(R.string.activity_color, "color", Routes.QUIZ_COLOR) { 8 },
    ParentCat(R.string.activity_shape, "shape", Routes.QUIZ_SHAPE) { ShapeKind.values().size },
    ParentCat(R.string.activity_count, "count", Routes.QUIZ_COUNT) { 10 },
    ParentCat(R.string.activity_flags, "flag", Routes.QUIZ_FLAG) { loadFlagPool(it).size },
    ParentCat(R.string.activity_jobs, "job", Routes.QUIZ_JOB) { JOBS.size },
    ParentCat(R.string.activity_instruments, "instrument", Routes.QUIZ_INSTRUMENT) { EAR_INSTRUMENTS.size }
)

/** Activités qu'on n'atteint que par la page « Lettres » : masquées avec elle. */
private val LETTER_GAMES = setOf(Routes.FIRST_SOUND, Routes.FIRST_WORDS)

private fun fmtDuration(context: android.content.Context, seconds: Long): String {
    val m = (seconds / 60).toInt()
    val h = m / 60
    return if (h > 0) context.getString(R.string.parents_duration_h_min, h, m % 60)
    else context.getString(R.string.parents_duration_min, m)
}

/** Résumé d'apprentissage d'une catégorie, pour la synthèse forts / à retravailler. */
private data class CatSummary(
    val labelRes: Int,
    val colorIndex: Int,
    val route: String,
    val learned: Int,
    val total: Int,
    val correct: Int,
    val wrong: Int
) {
    val answered: Int get() = correct + wrong
    val accuracy: Int get() = if (answered > 0) correct * 100 / answered else 0
    val masteryRatio: Float get() = if (total > 0) learned.toFloat() / total else 0f
}

/**
 * Espace parents : suivi du temps d'écran et de la progression (items maîtrisés
 * par catégorie). Chaque ligne lance l'activité correspondante.
 */
@Composable
fun ParentScreen(onBack: () -> Unit, onOpenActivity: (String) -> Unit) {
    val context = LocalContext.current
    val v = Stats.version.intValue
    @Suppress("UNUSED_EXPRESSION") v

    // Le temps d'écran n'est écrit qu'une fois par minute et à la mise en arrière-plan : on verse ici la session EN COURS
    // pour qu'elle compte dans les chiffres affichés (Stats.version change, l'écran se recompose).
    LaunchedEffect(Unit) { Stats.flushSession() }

    val last7 = remember(v) { Stats.timeLastDays(7) }
    val total = remember(v) { Stats.totalTimeSeconds() }
    val todaySec = last7.lastOrNull()?.second ?: 0L
    val progress14 = remember(v) { Stats.learnedTotalLastDays(14) }

    // Rapport de plantage local (s'il y en a eu un) : visible seulement ici, partageable.
    var crash by remember { mutableStateOf(com.goodbrainrot.app.CrashLog.read(context)) }
    val pv = Profiles.version.value
    @Suppress("UNUSED_EXPRESSION") pv
    val child = remember(pv) { Profiles.current() }
    val summaries = PARENT_CATS.mapIndexed { i, cat ->
        val learned = Stats.learnedCount(cat.key)
        CatSummary(
            labelRes = cat.labelRes,
            colorIndex = i,
            route = cat.route,
            learned = learned,
            // jamais « 9 / 6 » : d'anciens items appris peuvent ne plus être dans la série actuelle
            total = remember(cat.key) { cat.total(context) }.coerceAtLeast(learned),
            correct = Stats.correctCount(cat.key),
            wrong = Stats.wrongCount(cat.key)
        )
    }


    val sheets = ArrayList<@Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit>()
    if (crash != null) sheets.add {
            // Rapport de plantage local (s'il y en a eu un) : visible seulement ici, partageable.
            crash?.let { report ->
                Column(
                    Modifier.fillMaxWidth().padding(bottom = 14.dp)
                        .clip(RoundedCornerShape(16.dp)).background(Color(0xFFFBE7E7)).padding(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.foundation.Image(
                            painter = androidx.compose.ui.res.painterResource(R.drawable.ic_warning),
                            contentDescription = null, modifier = Modifier.padding(end = 6.dp).size(20.dp)
                        )
                        Text(stringResource(R.string.crash_title), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFB03030))
                    }
                    Text(report.lineSequence().firstOrNull() ?: "", fontSize = 12.sp, color = InkColor, modifier = Modifier.padding(top = 4.dp))
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xFFB03030)).clickableNoRipple {
                            val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "text/plain"; putExtra(android.content.Intent.EXTRA_TEXT, report)
                            }
                            context.startActivity(android.content.Intent.createChooser(send, null))
                        }.padding(horizontal = 14.dp, vertical = 7.dp)) { Text(stringResource(R.string.crash_share), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                        Box(Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0x22000000)).clickableNoRipple {
                            com.goodbrainrot.app.CrashLog.clear(context); crash = null
                        }.padding(horizontal = 14.dp, vertical = 7.dp)) { Text(stringResource(R.string.crash_clear), color = InkColor, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                    }
                }
            }
    }
    val left = sheets.size + 4
    sheets.addAll(listOf(
        {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp)
            ) {
                AvatarIcon(child.avatar, size = 44.dp)
                Column(modifier = Modifier.padding(start = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            child.name, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = InkColor,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                        )
                        AgeBadge(child.age, Modifier.padding(start = 8.dp))
                    }
                    Text(
                        text = stringResource(R.string.profile_level_short) + " " + Profiles.level(child.xp) +
                            "   ·   " + Profiles.xpInLevel(child.xp) + " / " + Profiles.xpPerLevel() + " XP",
                        fontSize = 14.sp, color = InkColor
                    )
                }
            }
            // Âge : ce qu'il change, et le bouton (3 secondes) pour le choisir ou réafficher une activité masquée
            var editAge by remember { mutableStateOf(false) }
            if (editAge) AgeSettingsDialog(child.id) { editAge = false }
            AgeCard(child, offer = false, onEdit = { editAge = true }, modifier = Modifier.padding(bottom = 14.dp))
        },
        { com.goodbrainrot.app.ui.party.BirthdayCard { com.goodbrainrot.app.ui.party.Birthday.rehearse(); onBack() } },
        { com.goodbrainrot.app.ui.film.FilmCard { onOpenActivity(Routes.FILM) } },
        { com.goodbrainrot.app.ui.hunt.HuntCard(child.name) },
        {
            Text(stringResource(R.string.parents_screen_time), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(
                text = stringResource(R.string.parents_today_value, fmtDuration(context, todaySec)) +
                    "   ·   " + stringResource(R.string.parents_total_value, fmtDuration(context, total)),
                fontSize = 15.sp,
                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
            )
            // légende de l'histogramme : unité (minutes) et période
            Text(
                text = stringResource(R.string.parents_chart_minutes),
                fontSize = 12.sp, color = InkColor
            )
            WeekBars(last7)
            Text(stringResource(R.string.warning_text), fontSize = 13.sp, lineHeight = 18.sp, color = InkColor, modifier = Modifier.padding(top = 10.dp))
        },
        {
            val learnedNow = progress14.lastOrNull()?.second ?: 0
            Text(stringResource(R.string.parents_progress_curve), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(
                text = stringResource(R.string.parents_mastered_count, learnedNow),
                fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
            )
            ProgressCurve(progress14.map { it.second })
        },
        {
            Synthesis(summaries)
        },
        {
            Text(stringResource(R.string.parents_progress), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(
                text = stringResource(R.string.parents_tap_hint),
                fontSize = 12.sp, color = InkColor, modifier = Modifier.padding(bottom = 4.dp)
            )
            summaries.forEach { s ->
                // quiz masqué à l'âge du profil : ses résultats restent lisibles s'il y en a, mais on ne l'ouvre pas d'ici
                val open = child.shows(s.route) && (s.route !in LETTER_GAMES || child.shows(Routes.HUB_LETTERS))
                if (!open && s.answered == 0 && s.learned == 0) return@forEach
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = open) { onOpenActivity(s.route) }
                        .padding(vertical = 8.dp, horizontal = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(PastelRainbow[s.colorIndex % PastelRainbow.size])
                    )
                    Text(
                        text = stringResource(s.labelRes),
                        fontSize = 15.sp, fontWeight = FontWeight.Bold, color = InkColor,
                        modifier = Modifier.padding(start = 8.dp).weight(1f)
                    )
                    Text(
                        text = "${s.learned} / ${s.total}" + if (s.answered > 0) "   ·   ${s.accuracy}%" else "",
                        fontSize = 14.sp, color = InkColor
                    )
                    if (open) PlayGlyph(Modifier.padding(start = 6.dp)) else Spacer(Modifier.size(width = 16.dp, height = 10.dp))
                }
            }
        },
        {
            Text(stringResource(R.string.parents_games), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            val starsMap by com.goodbrainrot.app.Settings.vroumStars
            val precMap by com.goodbrainrot.app.Settings.gardenPrecision
            Text(
                text = "Vroum ★ ${starsMap.values.sum()} / ${THEMES.size * 18}" +
                    (if (precMap.isNotEmpty()) "   ·   " + stringResource(R.string.gz_precision) + " ${precMap.values.sum() / precMap.size} %" else ""),
                fontSize = 14.sp, color = InkColor, modifier = Modifier.padding(top = 4.dp)
            )
            val purse by com.goodbrainrot.app.Settings.coins
            val stickers = rememberAlbum(pv, v)?.let { albumCount(it) }
            Text(
                text = stringResource(R.string.parents_purse, purse, stickers?.first ?: 0, stickers?.second ?: 0),
                // (pas encore compté, le tout premier instant : la ligne garde sa place)
                fontSize = 14.sp, color = if (stickers == null) Color.Transparent else InkColor, modifier = Modifier.padding(top = 2.dp, bottom = 6.dp)
            )
            GameRecords()
            Box(
                modifier = Modifier.padding(top = 8.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFFFFE08A))
                    .clickable { onOpenActivity(Routes.TROPHIES) }.padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.foundation.Image(
                        painter = androidx.compose.ui.res.painterResource(R.drawable.ic_trophy),
                        contentDescription = null, modifier = Modifier.padding(end = 6.dp).size(20.dp)
                    )
                    Text(stringResource(R.string.trophies_title), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = InkColor)
                    PlayGlyph(Modifier.padding(start = 8.dp))
                }
            }
        },
        {
            Text(stringResource(R.string.seasons_title), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.seasons_desc), fontSize = 13.sp, lineHeight = 18.sp, color = InkColor, modifier = Modifier.padding(top = 4.dp))
            val seasons by com.goodbrainrot.app.Settings.seasons
            val parties by com.goodbrainrot.app.Settings.parties
            SwitchRow(stringResource(R.string.seasons_switch), seasons) { com.goodbrainrot.app.Settings.setSeasons(it) }
            SwitchRow(stringResource(R.string.parties_switch), parties) { com.goodbrainrot.app.Settings.setParties(it) }
            Text(stringResource(R.string.parties_desc), fontSize = 13.sp, lineHeight = 18.sp, color = InkColor, modifier = Modifier.padding(top = 4.dp))
        },
        {
            // Remise à zéro : irréversible, donc jamais sur un simple tap.
            var confirmReset by remember { mutableStateOf(false) }
            if (confirmReset) {
                AlertDialog(
                    onDismissRequest = { confirmReset = false },
                    title = { Text(stringResource(R.string.parents_reset, child.name)) },
                    text = { Text(stringResource(R.string.parents_reset_text, child.name)) },
                    confirmButton = {
                        TextButton(onClick = { confirmReset = false; Stats.resetAll(); com.goodbrainrot.app.Settings.clearQuizStars() }) {
                            Text(stringResource(R.string.scores_reset_yes), color = Color(0xFFB23A4A), fontWeight = FontWeight.Bold)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { confirmReset = false }) { Text(stringResource(R.string.shell_cancel)) }
                    }
                )
            }
            SolidButton(stringResource(R.string.parents_reset, child.name), DangerRed, iconRes = R.drawable.ic_trash) { confirmReset = true }
        }
    ))
    SettingsPage(title = stringResource(R.string.parents_title), onBack = onBack, iconRes = R.drawable.ic_chart, left = left, cards = sheets)
}

/** Un réglage oui / non : toute la ligne se touche. */
@Composable
private fun SwitchRow(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 48.dp)
            .toggleable(value = on, role = androidx.compose.ui.semantics.Role.Switch, onValueChange = onChange)
    ) {
        androidx.compose.material3.Switch(checked = on, onCheckedChange = null)
        Text(label, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp))
    }
}

/** Petit triangle « ouvrir », dessiné. */
@Composable
private fun PlayGlyph(modifier: Modifier = Modifier) {
    Canvas(modifier.size(10.dp)) {
        val p = androidx.compose.ui.graphics.Path()
        p.moveTo(size.width * 0.1f, 0f); p.lineTo(size.width, size.height / 2f); p.lineTo(size.width * 0.1f, size.height); p.close()
        drawPath(p, InkColor)
    }
}

/**
 * Courbe de progression : total cumulé d'items maîtrisés sur la période.
 * Ligne lissée par segments avec petits points aux relevés quotidiens.
 */
@Composable
private fun ProgressCurve(values: List<Int>) {
    val lineColor = Color(0xFF7FBF7F)
    val dotColor = Color(0xFF4E944F)
    val axis = Color(0xFFBFAFD0)
    val maxV = (values.maxOrNull() ?: 0).coerceAtLeast(1)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
            .padding(top = 8.dp)
    ) {
        val n = values.size
        if (n == 0) return@Canvas
        val baseY = size.height - 14f
        val topPad = 8f
        val usableH = baseY - topPad
        val stepX = if (n > 1) size.width / (n - 1) else 0f
        fun px(i: Int) = if (n > 1) i * stepX else size.width / 2f
        fun py(value: Int) = baseY - (value.toFloat() / maxV) * usableH

        drawRect(axis, Offset(0f, baseY), Size(size.width, 2f))
        for (i in 0 until n - 1) {
            drawLine(
                color = lineColor,
                start = Offset(px(i), py(values[i])),
                end = Offset(px(i + 1), py(values[i + 1])),
                strokeWidth = 6f,
                cap = StrokeCap.Round
            )
        }
        for (i in 0 until n) {
            drawCircle(dotColor, radius = 5f, center = Offset(px(i), py(values[i])))
        }
    }
}

/**
 * Synthèse « points forts / à retravailler » déduite des réussites par
 * catégorie. Une catégorie est un point fort si la précision est élevée et le
 * jeu suffisamment pratiqué ; à retravailler si la précision reste basse.
 */
@Composable
private fun Synthesis(summaries: List<CatSummary>) {
    val played = summaries.filter { it.answered > 0 }

    Text(stringResource(R.string.parents_synthesis), fontSize = 18.sp, fontWeight = FontWeight.Bold)
    if (played.isEmpty()) {
        Text(
            text = stringResource(R.string.parents_no_data),
            fontSize = 14.sp, color = InkColor, modifier = Modifier.padding(top = 4.dp)
        )
        return
    }

    val strengths = played
        .filter { it.answered >= 3 && (it.accuracy >= 75 || it.masteryRatio >= 0.6f) }
        .sortedWith(compareByDescending<CatSummary> { it.accuracy }.thenByDescending { it.masteryRatio })
        .take(3)
    val toWork = played
        .filter { it.answered >= 3 && it.accuracy < 60 }
        .sortedBy { it.accuracy }
        .take(3)

    SynthesisBlock(R.drawable.ic_muscle, R.string.parents_strengths, strengths, Color(0xFF4E944F))
    SynthesisBlock(R.drawable.ic_target, R.string.parents_to_work, toWork, Color(0xFFCC7A2B))
}

@Composable
private fun SynthesisBlock(iconRes: Int, titleRes: Int, items: List<CatSummary>, accent: Color) {
    Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.foundation.Image(
            painter = androidx.compose.ui.res.painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = stringResource(titleRes),
            fontSize = 15.sp, fontWeight = FontWeight.Bold, color = accent,
            modifier = Modifier.padding(start = 6.dp)
        )
    }
    if (items.isEmpty()) {
        Text(
            text = "—",
            fontSize = 14.sp, color = InkColor, modifier = Modifier.padding(start = 22.dp, top = 2.dp)
        )
    } else {
        items.forEach { s ->
            Text(
                text = "• " + stringResource(s.labelRes) + "  (" + s.accuracy + "%)",
                fontSize = 14.sp, color = InkColor,
                modifier = Modifier.padding(start = 22.dp, top = 2.dp)
            )
        }
    }
}

/**
 * Histogramme du temps des 7 derniers jours : minutes au-dessus de chaque barre,
 * jour de la semaine (abrégé, dans la langue de l'app) sous l'axe.
 */
@Composable
private fun WeekBars(days: List<Pair<String, Long>>) {
    val maxSec = (days.maxOfOrNull { it.second } ?: 0L).coerceAtLeast(1L)
    val barColor = Color(0xFFB3D9FF)
    val axis = Color(0xFFBFAFD0)
    val locale = LocalConfiguration.current.locales[0]
    val dayLabels = remember(days, locale) {
        days.map { (date, _) ->
            try {
                java.time.LocalDate.parse(date).dayOfWeek
                    .getDisplayName(java.time.format.TextStyle.SHORT, locale)
            } catch (_: Exception) {
                ""
            }
        }
    }
    val labelPx = with(LocalDensity.current) { 11.sp.toPx() }
    val labelPaint = remember(labelPx) {
        android.graphics.Paint().apply {
            isAntiAlias = true
            textAlign = android.graphics.Paint.Align.CENTER
            textSize = labelPx
            color = InkColor.toArgb()
        }
    }
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(140.dp)
            .padding(top = 8.dp)
    ) {
        val n = days.size
        if (n == 0) return@Canvas
        val gap = size.width * 0.03f
        val bw = (size.width - gap * (n + 1)) / n
        val baseY = size.height - labelPx * 1.7f   // place pour les jours sous l'axe
        val topPad = labelPx * 1.5f                 // place pour la valeur au-dessus de la plus haute barre
        val canvas = drawContext.canvas.nativeCanvas
        days.forEachIndexed { i, (_, sec) ->
            val h = (sec.toFloat() / maxSec) * (baseY - topPad)
            val x = gap + i * (bw + gap)
            val cx = x + bw / 2f
            drawRect(color = barColor, topLeft = Offset(x, baseY - h), size = Size(bw, h))
            if (sec > 0L) {
                val minutes = sec / 60
                canvas.drawText(if (minutes > 0L) minutes.toString() else "<1", cx, baseY - h - labelPx * 0.4f, labelPaint)
            }
            canvas.drawText(dayLabels.getOrElse(i) { "" }, cx, baseY + labelPx * 1.3f, labelPaint)
        }
        drawRect(axis, Offset(0f, baseY), Size(size.width, 2f))
    }
}
