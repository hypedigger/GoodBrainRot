package com.goodbrainrot.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.data.ContentCategory
import com.goodbrainrot.app.data.ContentRepository
import com.goodbrainrot.app.ui.theme.InkColor
import com.goodbrainrot.app.ui.theme.PastelRainbow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator
import java.text.Normalizer
import java.util.Locale

/**
 * Crédits et licences (accès : Options). Les données viennent de assets/credits/credits.tsv, fabriqué à CHAQUE build à
 * partir de CREDITS-ASSETS.md et CREDITS.md (buildSrc, CreditsTask) : ne rien écrire en dur ici.
 * Un lien s'ouvre toujours par un appui de 3 secondes, mode bébé ou non.
 */
private class Credit(
    val group: String, val section: String,
    /** Sujet dans la langue de l'appli (« Abeille »), ou vide. */
    val label: String,
    val title: String, val author: String, val license: String, val licenseUrl: String, val url: String, val changes: String
) {
    val search: String = plain("$label $title $author $license")
}

private class CreditGroup(val key: String, @StringRes val title: Int, @StringRes val intro: Int)

private val GROUPS = listOf(
    CreditGroup("animals", R.string.credits_animals, R.string.credits_photos_intro),
    CreditGroup("flowers", R.string.credits_flowers, R.string.credits_photos_intro),
    CreditGroup("trees", R.string.credits_trees, R.string.credits_photos_intro),
    CreditGroup("vehicles", R.string.credits_vehicles, R.string.credits_photos_intro),
    CreditGroup("dinos", R.string.credits_dinos, R.string.credits_dinos_intro),
    CreditGroup("flags", R.string.credits_flags, R.string.credits_flags_intro),
    CreditGroup("jobs", R.string.credits_jobs, R.string.credits_jobs_intro),
    CreditGroup("sounds", R.string.credits_sounds, R.string.credits_sounds_intro),
    CreditGroup("music", R.string.credits_music, R.string.credits_music_intro),
    CreditGroup("sprites", R.string.credits_sprites, R.string.credits_sprites_intro),
    CreditGroup("fonts", R.string.credits_fonts, R.string.credits_fonts_intro),
    CreditGroup("words", R.string.credits_words, R.string.credits_words_intro),
    CreditGroup("ai", R.string.credits_ai, R.string.credits_ai_intro),
    CreditGroup("software", R.string.credits_software, R.string.credits_software_intro)
)
private const val LICENSES = "licenses"

/** Sous-titres du groupe « sons », dans l'ordre d'affichage. */
private val SECTIONS = listOf(
    "cries" to R.string.credits_sec_cries, "vehicles" to R.string.credits_sec_vehicles,
    "instruments" to R.string.credits_sec_instruments, "pads" to R.string.credits_sec_pads,
    "arcade" to R.string.credits_sec_arcade, "boat" to R.string.credits_sec_boat, "garden" to R.string.credits_sec_garden, "house" to R.string.credits_sec_house,
    "menus" to R.string.credits_sec_menus, "brain" to R.string.credits_sec_brain, "body" to R.string.activity_body, "run" to R.string.activity_run, "boa" to R.string.activity_boa, "words" to R.string.activity_goulu
)

private val CHANGES = mapOf(
    "resized" to R.string.credits_ch_resized, "cropped" to R.string.credits_ch_cropped, "audio" to R.string.credits_ch_audio,
    "layered" to R.string.credits_ch_layered, "reencoded" to R.string.credits_ch_reencoded, "mixed" to R.string.credits_ch_mixed, "edited" to R.string.credits_ch_edited
)

/** Textes de licence livrés avec l'appli (GFDL : seulement tant qu'une image est sous cette licence). */
private val TEXTS = listOf(
    "OFL-1.1.txt" to "SIL Open Font License 1.1", "Apache-2.0.txt" to "Apache License 2.0",
    "MIT.txt" to "MIT License (GoodBrainRot)", "GFDL-1.2.txt" to "GNU Free Documentation License 1.2"
)

private val LinkColor = Color(0xFF3A6FB5)
private val SoftInk = Color(0xFF7A6B8A)
private val ACCENTS = Regex("\\p{Mn}+")

private fun plain(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFD).replace(ACCENTS, "").lowercase(Locale.ROOT)

@Composable
fun CreditsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val data by produceState<Pair<List<Credit>, Map<String, List<String>>>?>(null) {
        val labels = creditLabels(context)
        value = withContext(Dispatchers.IO) { loadCredits(context, labels) to loadTexts(context) }
    }
    var query by rememberSaveable { mutableStateOf("") }
    // groupes et textes ouverts, sous forme de chaîne « |animals|MIT.txt| » (survit à la rotation)
    var open by rememberSaveable { mutableStateOf("|") }
    val toggle: (String) -> Unit = { k -> open = if ("|$k|" in open) open.replace("|$k|", "|") else "$open$k|" }

    PaperScenery(MenuTheme.HOME) { Column(modifier = Modifier.fillMaxSize().background(Color(0xE6FFFDF6))) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val oneLine = maxWidth >= 600.dp   // paysage : la recherche tient à côté du titre
            Column {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                    BackButton(onBack = onBack)
                    Text(
                        text = stringResource(R.string.credits_title), fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f).semantics { heading() }
                    )
                    if (oneLine) SearchField(query, { query = it }, Modifier.weight(1f).padding(end = 12.dp, top = 4.dp, bottom = 4.dp))
                }
                if (!oneLine) SearchField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp))
            }
        }

        val loaded = data
        if (loaded != null) {
            val words = remember(query) { plain(query).split(' ').filter { it.isNotBlank() } }
            val shown = remember(loaded, words) {
                val list = if (words.isEmpty()) loaded.first else loaded.first.filter { c -> words.all { it in c.search } }
                list.groupBy { it.group }
            }
            val licenses = remember(loaded) {
                loaded.first.filter { it.licenseUrl.isNotEmpty() }.map { it.license to it.licenseUrl }.distinctBy { it.first }.sortedBy { it.first }
            }
            LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
                if (words.isEmpty()) item("intro") {
                    Text(stringResource(R.string.credits_intro), fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp))
                }
                if (words.isNotEmpty() && shown.isEmpty()) item("none") {
                    Text(stringResource(R.string.credits_no_result), fontSize = 15.sp, modifier = Modifier.padding(vertical = 16.dp, horizontal = 4.dp))
                }
                GROUPS.forEachIndexed { i, g ->
                    val list = shown[g.key].orEmpty()
                    if (list.isEmpty()) return@forEachIndexed
                    val expanded = words.isNotEmpty() || "|${g.key}|" in open
                    item("g_" + g.key, "group") {
                        GroupHeader(stringResource(g.title), if (g.key == "jobs") JOBS.size else list.size, PastelRainbow[i % PastelRainbow.size], expanded) {
                            if (words.isEmpty()) toggle(g.key)
                        }
                    }
                    if (expanded) {
                        item("i_" + g.key, "note") { Note(stringResource(g.intro)) }
                        creditItems(g.key, list)
                    }
                }
                if (words.isEmpty()) licenseItems(licenses, loaded.second, open, toggle)
            }
        }
    } }
}

private fun LazyListScope.creditItems(group: String, list: List<Credit>) {
    if (group != "sounds") {
        itemsIndexed(list, key = { i, _ -> "$group#$i" }, contentType = { _, _ -> "credit" }) { _, c -> CreditRow(c) }
        return
    }
    val bySection = list.groupBy { it.section }
    SECTIONS.forEach { (key, title) ->
        val part = bySection[key] ?: return@forEach
        item("s_$key", "section") {
            Text(
                stringResource(title), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = InkColor,
                modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 2.dp).semantics { heading() }
            )
        }
        itemsIndexed(part, key = { i, _ -> "$group#$key#$i" }, contentType = { _, _ -> "credit" }) { _, c -> CreditRow(c) }
    }
}

private fun LazyListScope.licenseItems(licenses: List<Pair<String, String>>, texts: Map<String, List<String>>, open: String, toggle: (String) -> Unit) {
    val expanded = "|$LICENSES|" in open
    item("g_$LICENSES", "group") {
        GroupHeader(stringResource(R.string.credits_licenses), licenses.size, PastelRainbow[GROUPS.size % PastelRainbow.size], expanded) { toggle(LICENSES) }
    }
    if (!expanded) return
    item("i_$LICENSES", "note") { Note(stringResource(R.string.credits_licenses_intro)) }
    TEXTS.forEach { (file, name) ->
        val paragraphs = texts[file] ?: return@forEach
        val textOpen = "|$file|" in open
        item("t_$file", "text") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { toggle(file) }
                    .heightIn(min = 48.dp).padding(horizontal = 4.dp, vertical = 8.dp)
            ) {
                Text(name, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = InkColor, modifier = Modifier.weight(1f))
                Chevron(textOpen)
            }
        }
        // un paragraphe par élément : un texte de licence entier est trop long pour un seul bloc
        if (textOpen) items(paragraphs.size, key = { "p_$file#$it" }, contentType = { "paragraph" }) {
            Text(paragraphs[it], fontSize = 12.sp, lineHeight = 17.sp, color = InkColor, modifier = Modifier.padding(start = 12.dp, end = 4.dp, bottom = 8.dp))
        }
    }
    items(licenses, key = { "l_" + it.first }, contentType = { "license" }) { (name, url) ->
        Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            Text(name, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = InkColor, modifier = Modifier.padding(top = 8.dp))
            LinkText(url)
            HorizontalDivider(color = InkColor.copy(alpha = 0.12f))
        }
    }
}

@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit, modifier: Modifier) {
    val focus = LocalFocusManager.current
    OutlinedTextField(
        value = query, onValueChange = onQuery, singleLine = true, modifier = modifier, shape = RoundedCornerShape(16.dp),
        placeholder = { Text(stringResource(R.string.credits_search), fontSize = 15.sp, maxLines = 1) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() })
    )
}

@Composable
private fun GroupHeader(title: String, count: Int, color: Color, expanded: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(color.copy(alpha = 0.55f))
            .clickable(onClick = onClick).heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(title, fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, color = InkColor, modifier = Modifier.weight(1f).semantics { heading() })
        Text("$count", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = SoftInk)
        Chevron(expanded)
    }
}

@Composable
private fun Chevron(expanded: Boolean) {
    Canvas(Modifier.size(16.dp).rotate(if (expanded) 180f else 0f)) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.16f
        drawLine(InkColor, Offset(w * 0.12f, h * 0.32f), Offset(w * 0.5f, h * 0.70f), stroke, StrokeCap.Round)
        drawLine(InkColor, Offset(w * 0.5f, h * 0.70f), Offset(w * 0.88f, h * 0.32f), stroke, StrokeCap.Round)
    }
}

@Composable
private fun Note(text: String) =
    Text(text, fontSize = 14.sp, lineHeight = 20.sp, color = InkColor, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp))

@Composable
private fun CreditRow(c: Credit) {
    val change = CHANGES[c.changes]?.let { stringResource(it) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Text(c.label.ifEmpty { c.title }, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, color = InkColor, modifier = Modifier.padding(top = 8.dp))
        if (c.label.isNotEmpty()) Text(c.title, fontSize = 13.sp, lineHeight = 18.sp, color = InkColor)
        Text(
            text = stringResource(R.string.credits_author, if (c.author.equals("unknown", ignoreCase = true)) stringResource(R.string.credits_unknown) else c.author) +
                "\n" + stringResource(R.string.credits_license, licenseName(c.license)) + (if (change != null) "\n$change" else ""),
            fontSize = 13.sp, lineHeight = 18.sp, color = SoftInk
        )
        LinkText(c.url)
        HorizontalDivider(color = InkColor.copy(alpha = 0.12f))
    }
}

@Composable
private fun licenseName(license: String): String = when {
    license == "Public domain" -> stringResource(R.string.credits_public_domain)
    license == "Not redistributable" -> stringResource(R.string.credits_no_redistribution)
    license.startsWith("Model") -> stringResource(R.string.credits_model, license.substringAfter(": "))
    else -> license
}

/** Adresse en toutes lettres ; appui de 3 secondes pour l'ouvrir, comme les accès réservés aux parents. */
@Composable
private fun LinkText(url: String) {
    val context = LocalContext.current
    HoldGate(
        requireHold = true, hint = stringResource(R.string.credits_hold_hint), hintOnCancel = false,
        onActivate = { openLink(context, url) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    ) {
        Text(
            remember(url) { Uri.decode(url).substringAfter("://") }, fontSize = 12.sp, lineHeight = 16.sp, color = LinkColor,
            textDecoration = TextDecoration.Underline, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
        )
    }
}

private fun openLink(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
        Toast.makeText(context, R.string.credits_no_browser, Toast.LENGTH_LONG).show()
    }
}

// ------------------------------------------------------------------------------------------- données

/** « animals/bee » -> « Abeille » : les noms des quiz, dans la langue de l'appli. */
private fun creditLabels(context: Context): (String) -> String {
    val locale = context.resources.configuration.locales[0]
    val names = HashMap<String, String>()
    for (cat in ContentCategory.entries) for (item in ContentRepository.items(context, cat)) {
        val name = item.names[locale.language] ?: item.names["en"] ?: item.nameKey?.let { k ->
            context.resources.getIdentifier(k, "string", context.packageName).takeIf { it != 0 }?.let(context::getString)
        } ?: continue
        names[cat.folder + "/" + item.key] = name.replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
    }
    loadFlagPool(context).forEach { (code, name) -> names["flags/$code"] = name }
    val baby = context.getString(R.string.credits_baby)
    return { key ->
        val item = key.substringAfter('/')
        when (key.substringBefore('/')) {
            "" -> ""
            "sounds" -> names["animals/$item"]
            "vehicle_sounds" -> names["vehicles/$item"]
            "babies" -> names["animals/$item"]?.let { "$it ($baby)" }
            else -> names[key]
        } ?: item.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }
}

private fun loadCredits(context: Context, label: (String) -> String): List<Credit> = try {
    val all = context.assets.open("credits/credits.tsv").bufferedReader().useLines { lines ->
        lines.map { it.split('\t') }.filter { it.size >= 9 }.filter { f ->
            // cris absents de certaines versions (non redistribuables) : pas de crédit pour un son qui n'est pas là
            val file = f.getOrElse(9) { "" }
            file.isEmpty() || try { context.assets.open(file).close(); true } catch (_: Exception) { false }
        }.map { f -> Credit(f[0], f[1], label(f[2]), f[3], f[4], f[5], f[6], f[7], f[8]) }.toList()
    }
    // les images des métiers viennent du même générateur que les dessins : rappelées dans leur propre groupe
    val jobs = all.filter { it.group == "ai" && "Z-Image" in it.title }
        .map { Credit("jobs", "", "", it.title, it.author, it.license, it.licenseUrl, it.url, it.changes) }
    val collator = Collator.getInstance(context.resources.configuration.locales[0])
    (all + jobs).sortedWith(compareBy<Credit> { it.group }.thenBy { it.section }.thenComparing({ it.label }, collator::compare))
} catch (_: Exception) {
    emptyList()
}

/** Textes de licence découpés en paragraphes ; les lignes coupées à 80 colonnes sont recollées pour l'écran. */
private fun loadTexts(context: Context): Map<String, List<String>> = TEXTS.mapNotNull { (file, _) ->
    try {
        val text = context.assets.open("credits/$file").bufferedReader().use { it.readText() }
        file to text.split(Regex("\\r?\\n\\s*\\n")).map(::reflow).filter { it.isNotEmpty() }
    } catch (_: Exception) {
        null
    }
}.toMap()

/** Recolle les lignes d'un paragraphe, sans les traits de séparation ; un titre en capitales garde sa ligne. */
private fun reflow(paragraph: String): String = buildString {
    for (line in paragraph.lines().map { it.trim() }) {
        if (line.isEmpty() || line.all { it == '-' }) continue
        append(line).append(if (line.length < 60 && line.none { it.isLowerCase() }) '\n' else ' ')
    }
}.trim()
