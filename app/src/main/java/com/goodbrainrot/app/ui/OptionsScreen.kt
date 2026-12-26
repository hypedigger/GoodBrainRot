package com.goodbrainrot.app.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.RadioButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.clickable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.goodbrainrot.app.findActivity
import com.goodbrainrot.app.applyBabyMode
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.data.HighScores
import com.goodbrainrot.app.data.Stats
import com.goodbrainrot.app.ui.theme.InkColor
import com.goodbrainrot.app.ui.theme.PastelRainbow
import java.util.Locale

private data class TabSpec(val key: String, val labelRes: Int)

private val TABS = listOf(
    TabSpec(OptionsTab.GENERAL, R.string.tab_general),
    TabSpec(OptionsTab.QUIZ, R.string.tab_quiz),
    TabSpec(OptionsTab.ARCADE, R.string.tab_arcade)
)

private val LANGUAGES = listOf(
    "fr" to R.string.lang_fr,
    "en" to R.string.lang_en,
    "it" to R.string.lang_it,
    "es" to R.string.lang_es,
    "ru" to R.string.lang_ru
)

@Composable
fun OptionsScreen(initialTab: String, onOpenCredits: () -> Unit, onOpenParents: () -> Unit, onBack: () -> Unit) {
    var selectedTab by rememberSaveable {
        mutableIntStateOf(TABS.indexOfFirst { it.key == initialTab }.coerceAtLeast(0))
    }

    val tab = TABS[selectedTab].key
    SettingsPage(
        title = stringResource(R.string.options), onBack = onBack, iconRes = R.drawable.ic_gear, scrollKey = tab, left = 1,
        header = { SettingsTabs(TABS.map { stringResource(it.labelRes) }, selectedTab) { selectedTab = it } },
        cards = when (tab) {
            OptionsTab.GENERAL -> listOf({ BabySheet() }, { ParentsSheet(onOpenParents) }, { ImageSheet() }, { LanguageSheet() }, { AboutSheet(onOpenCredits) })
            OptionsTab.QUIZ -> listOf({ QuizLevelSheet() }, { QuizDisplaySheet() }, { QuizCountSheet() })
            else -> listOf({ SheetTitle(stringResource(R.string.trophies_title), R.drawable.ic_trophy); GameRecords() }, { ResetSheet() })
        }
    )
}

@Composable
private fun LanguageSheet() {
    val currentLang = remember {
        val locales = AppCompatDelegate.getApplicationLocales()
        (if (!locales.isEmpty) locales[0]?.language else null)
            ?: Locale.getDefault().language
    }
    SheetTitle(stringResource(R.string.language_label))
    LANGUAGES.forEach { (tag, labelRes) ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .selectable(
                    selected = currentLang == tag,
                    onClick = {
                        // Recrée l'activité avec la nouvelle langue (persistée automatiquement)
                        AppCompatDelegate.setApplicationLocales(
                            LocaleListCompat.forLanguageTags(tag)
                        )
                    }
                )
                .padding(vertical = 4.dp)
        ) {
            RadioButton(
                selected = currentLang == tag,
                onClick = {
                    AppCompatDelegate.setApplicationLocales(
                        LocaleListCompat.forLanguageTags(tag)
                    )
                }
            )
            LanguageFlag(tag, modifier = Modifier.padding(end = 10.dp))
            Text(text = stringResource(labelRes), fontSize = 18.sp)
        }
    }

}

/** La finesse de l'image des jeux en 3D. */
@Composable
private fun ImageSheet() {
    SheetTitle(stringResource(R.string.image_title))
    val now = Settings.imageQuality.intValue
    listOf(Triple(Quality.LIGHT, R.string.image_light, R.string.image_light_hint), Triple(Quality.NORMAL, R.string.image_normal, R.string.image_normal_hint), Triple(Quality.FINE, R.string.image_fine, R.string.image_fine_hint)).forEach { (q, name, hint) ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected = now == q, role = androidx.compose.ui.semantics.Role.RadioButton, onClick = { Settings.setImageQuality(q) }).padding(vertical = 4.dp)
        ) {
            RadioButton(selected = now == q, onClick = null)
            Column(Modifier.padding(start = 8.dp)) {
                Text(stringResource(name), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(hint), fontSize = 13.sp, lineHeight = 17.sp)
            }
        }
    }
}

/** L'espace parents : temps de jeu, suivi, limites. */
@Composable
private fun ParentsSheet(onOpen: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFFD9F2DF)).clickable(onClick = onOpen).padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.ic_chart), null, Modifier.size(44.dp))
        Text(stringResource(R.string.parents_title), color = InkColor, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(start = 14.dp))
    }
}

/** Le mode bébé : son interrupteur, et ce qu'il fait. On n'arrive ici en mode bébé qu'en tenant le rouage 3 secondes. */
@Composable
private fun BabySheet() {
    SheetTitle(stringResource(R.string.baby_mode_label), R.drawable.ic_baby)
    val on by Settings.babyMode; val activity = LocalContext.current.findActivity()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp).heightIn(min = 48.dp)
            .toggleable(value = on, role = androidx.compose.ui.semantics.Role.Switch, onValueChange = { v ->
                // l'activité suit l'épinglage réel et prévient si la demande n'aboutit pas
                val main = activity as? com.goodbrainrot.app.MainActivity
                if (main != null) main.setBabyModeFromUi(v) else { Settings.setBabyMode(v); activity?.applyBabyMode(v) }
            })
    ) {
        Switch(checked = on, onCheckedChange = null)
        Text(stringResource(R.string.baby_mode_label), fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp))
    }
    Text(text = stringResource(R.string.baby_mode_desc), fontSize = 15.sp, lineHeight = 21.sp, color = InkColor)
    val talks by Settings.mascotTalksToBaby
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
            .toggleable(value = talks, role = androidx.compose.ui.semantics.Role.Switch, onValueChange = { Settings.setMascotTalksToBaby(it) })
    ) {
        Switch(checked = talks, onCheckedChange = null)
        Text(stringResource(R.string.mascot_talks), fontSize = 17.sp, lineHeight = 21.sp, modifier = Modifier.padding(start = 12.dp))
    }
    Text(stringResource(R.string.mascot_talks_hint), fontSize = 13.sp, lineHeight = 17.sp, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
}

/** Soutien (Ko-fi), auteurs et licences, version. */
@Composable
private fun AboutSheet(onOpenCredits: () -> Unit) {
    BrainHeader(Modifier.padding(bottom = 10.dp))
    SupportButton()
    Column(
        modifier = Modifier
            .padding(top = 16.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFFB3D9FF))
            .clickable(onClick = onOpenCredits)
            .padding(horizontal = 24.dp, vertical = 12.dp)
    ) {
        Text(stringResource(R.string.credits_title), color = InkColor, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text(stringResource(R.string.credits_options_hint), color = InkColor, fontSize = 13.sp, lineHeight = 17.sp)
    }

    val ctx = LocalContext.current
    val versionName = remember {
        try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName } catch (_: Exception) { "" }
    }
    Text(
        text = "GoodBrainRot — " + stringResource(R.string.options_version, versionName.orEmpty(), com.goodbrainrot.app.BuildConfig.BUILD_TIME),
        fontSize = 13.sp,
        color = androidx.compose.ui.graphics.Color(0xFF75668A),
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
        textAlign = androidx.compose.ui.text.style.TextAlign.Center
    )
}

/** Réglages communs à tous les quiz : nombre de propositions, affichage, longueur de série, points. */
@Composable
private fun QuizLevelSheet() {
    // Nombre de propositions : auto (suit le niveau de l'enfant) ou Facile 4 / Moyen 6 / Difficile 8
    // (drapeaux : 4 / 8 / 12). Tout tient toujours à l'écran, sans défilement.
    val autoDiff by Settings.quizAutoDifficulty
    val tier = quizTierOf(Settings.quizChoices.intValue)
    SheetTitle(stringResource(R.string.quiz_level_title))
    val levelOptions = listOf(0 to R.string.quiz_level_auto, 1 to R.string.quiz_level_easy, 2 to R.string.quiz_level_medium, 3 to R.string.quiz_level_hard)
    for ((t, labelRes) in levelOptions) {
        val selected = if (t == 0) autoDiff else !autoDiff && tier == t
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().clickable {
                if (t == 0) Settings.setQuizAutoDifficulty(true)
                else { Settings.setQuizAutoDifficulty(false); Settings.setQuizChoices(QUIZ_TIER_CHOICES[t - 1]) }
            }.padding(vertical = 2.dp)
        ) {
            androidx.compose.material3.RadioButton(selected = selected, onClick = null)
            Text(stringResource(labelRes), fontSize = 17.sp, modifier = Modifier.padding(start = 8.dp))
        }
    }
    Text(stringResource(R.string.quiz_level_flags_hint), fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
}

@Composable
private fun QuizDisplaySheet() {
    // Photo vs emoji/dessin pour les animaux/véhicules/dinos
    val usePhotos by Settings.useContentPhotos
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Switch(checked = usePhotos, onCheckedChange = { Settings.setUseContentPhotos(it) })
        Text(
            text = stringResource(
                if (usePhotos) R.string.display_photo else R.string.display_emoji
            ),
            fontSize = 18.sp,
            modifier = Modifier.padding(start = 12.dp)
        )
    }
    Text(
        text = stringResource(R.string.display_hint),
        fontSize = 13.sp,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
    )
}

@Composable
private fun QuizCountSheet() {
    Stepper(
        label = stringResource(R.string.quiz_questions_label),
        value = Settings.quizQuestions.intValue,
        range = 3..20,
        onChange = { Settings.setQuizQuestions(it) }
    )
    Stepper(
        label = stringResource(R.string.quiz_points_correct_label),
        value = Settings.quizPointsCorrect.intValue,
        range = 1..10,
        onChange = { Settings.setQuizPointsCorrect(it) }
    )
    Stepper(
        label = stringResource(R.string.quiz_points_wrong_label),
        value = Settings.quizPointsWrong.intValue,
        range = 0..5,
        onChange = { Settings.setQuizPointsWrong(it) }
    )
}

/** Jeux d'arcade : remise à zéro des scores (la durée des parties se règle dans chaque jeu, au choix du niveau). */
@Composable
private fun ResetSheet() {
    @Suppress("UNUSED_VARIABLE") val v = HighScores.version.value // recomposition après reset
    val profileVersion by com.goodbrainrot.app.data.Profiles.version
    val child = remember(profileVersion) { com.goodbrainrot.app.data.Profiles.current().name }
    // Effacer tous les records demande une confirmation : un tap de travers ne doit rien détruire
    var confirmReset by remember { mutableStateOf(false) }
    if (confirmReset) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(stringResource(R.string.reset_scores, child)) },
            text = { Text(stringResource(R.string.scores_reset_text, child)) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { HighScores.resetAll(); confirmReset = false }) {
                    Text(stringResource(R.string.scores_reset_yes), color = Color(0xFFD04A5A), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { confirmReset = false }) { Text(stringResource(R.string.shell_cancel)) }
            }
        )
    }
    SolidButton(stringResource(R.string.reset_scores, child), DangerRed, iconRes = R.drawable.ic_trash) { confirmReset = true }
}

/** Petit drapeau pastel dessiné pour chaque langue. */
@Composable
private fun LanguageFlag(tag: String, modifier: Modifier = Modifier) {
    val blue = Color(0xFF8AB0DE)
    val red = Color(0xFFE8989E)
    val white = Color(0xFFFBF7FA)
    val green = Color(0xFF9BD3A0)
    val yellow = Color(0xFFF5E08C)
    Box(
        modifier = modifier
            .size(width = 34.dp, height = 24.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(white)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            fun vBand(i: Int, c: Color) = drawRect(c, Offset(w / 3 * i, 0f), Size(w / 3, h))
            fun hBand(top: Float, bot: Float, c: Color) =
                drawRect(c, Offset(0f, h * top), Size(w, h * (bot - top)))
            when (tag) {
                "fr" -> { vBand(0, blue); vBand(1, white); vBand(2, red) }
                "it" -> { vBand(0, green); vBand(1, white); vBand(2, red) }
                "ru" -> { hBand(0f, 1f / 3, white); hBand(1f / 3, 2f / 3, blue); hBand(2f / 3, 1f, red) }
                "es" -> { hBand(0f, 0.28f, red); hBand(0.28f, 0.72f, yellow); hBand(0.72f, 1f, red) }
                "en" -> {
                    // Croix de Saint-Georges (rouge sur blanc)
                    drawRect(red, Offset(w * 0.42f, 0f), Size(w * 0.16f, h))
                    drawRect(red, Offset(0f, h * 0.38f), Size(w, h * 0.24f))
                }
            }
        }
    }
}
