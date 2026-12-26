package com.goodbrainrot.app.ui

import android.content.Context
import com.goodbrainrot.app.QuizType
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.AgeRules
import com.goodbrainrot.app.data.MamaPairs
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.Stats
import com.goodbrainrot.app.data.shows
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

// ===========================================================================
// Le contenu de l'album d'autocollants (l'écran est dans StickerAlbumScreen).
//  - Quiz : un mot ACQUIS (trouvé deux fois du premier coup, voir Stats) donne son autocollant. Rien de plus n'est
//    enregistré : tout ce que l'enfant savait déjà est dans l'album dès la première ouverture.
//  - Leçons : un autocollant par morceau joué jusqu'au bout.
//  - Vroum : les autocollants de toujours (cartes postales, trophées, surprises).
// Un quiz masqué à l'âge de l'enfant n'a pas de page.
// ===========================================================================

/** [item] : son dessin et son nom ; [drawable] : image de Vroum à la place ; [crop] : elle remplit la vignette. */
internal class Sticker(val owned: Boolean, val item: QuizItem? = null, val drawable: String? = null, val crop: Boolean = false, val song: LearnSong? = null)

/** Une page : [route] = où gagner ce qui manque ; [howRes] = comment. */
internal class AlbumPage(
    val id: String, val titleRes: Int, val iconRes: Int, val tint: Color, val route: String, val howRes: Int, val stickers: List<Sticker>,
    val type: QuizType? = null, val inst: LearnInstrument? = null
) {
    val owned = stickers.count { it.owned }
}

private fun keys(s: String) = s.split(' ')

/** Les animaux qui ont un dessin (sa silhouette se reconnaît), du plus familier au plus rare. */
private val ANIMAL_STICKERS = keys("cat dog cow pig sheep hen rooster duck rabbit mouse bird goat lion elephant monkey bear tiger frog snake wolf")
private val VEHICLE_ART = mapOf(
    "car" to "ic_car", "bus" to "ic_bus", "plane" to "ic_plane", "boat" to "ic_motorboat", "bike" to "ic_bike", "tractor" to "vf_tractor",
    "fire_truck" to "ic_fire_truck", "police" to "ic_police", "ambulance" to "ic_ambulance", "helicopter" to "ic_helicopter",
    "motorcycle" to "vf_moto", "rocket" to "ic_rocket"
)
/** Dinosaures dessinés sur fond blanc : leur silhouette se découpe toute seule. */
private val DINO_STICKERS = keys(
    "trex triceratops stegosaurus brachiosaurus velociraptor ankylosaurus spinosaurus parasaurolophus iguanodon allosaurus pachycephalosaurus compsognathus"
)
private val CRY_STICKERS = keys("cat dog duck pig frog lion elephant monkey bear wolf owl snake")
private const val FLOWER_STICKERS = 12
private const val TREE_STICKERS = 12
private const val FLAG_STICKERS = 16
private const val JOB_STICKERS = 12
/** Une page de surprises de Vroum n'en porte jamais plus. */
private const val PER_PAGE = 20

private val IMAGE_QUIZZES = listOf(QuizType.IMG_ANIMAL, QuizType.IMG_VEHICLE, QuizType.IMG_DINO, QuizType.IMG_FLOWER, QuizType.IMG_TREE)

private val TINTS = listOf(
    Color(0xFFFFC9D4), Color(0xFFFFDAB0), Color(0xFFFFEE9E), Color(0xFFBFEFCD), Color(0xFFB9EAE8), Color(0xFFC3DBFF), Color(0xFFDCCBFA)
)

/** L'image d'un morceau : la lune, l'étoile, l'agneau de la chanson… */
internal fun songSticker(song: LearnSong): QuizItem = QuizItem(
    song.id, "", when (song.id) {
        "au_clair" -> QuizDisplay.ShapeIcon(ShapeKind.MOON)
        "twinkle" -> QuizDisplay.ShapeIcon(ShapeKind.STAR)
        "elise" -> QuizDisplay.ShapeIcon(ShapeKind.HEART)
        "mary" -> QuizDisplay.IconImage(R.drawable.ic_sheep)
        "frere" -> QuizDisplay.IconImage(R.drawable.ic_rooster)
        "old_mac" -> QuizDisplay.IconImage(R.drawable.ic_cow)
        "london" -> QuizDisplay.IconImage(R.drawable.ic_bus)
        "jingle" -> QuizDisplay.IconImage(R.drawable.ic_sparkles)
        "row" -> QuizDisplay.IconImage(R.drawable.ic_motorboat)
        "brahms" -> QuizDisplay.IconImage(R.drawable.ic_bear)
        "birthday" -> QuizDisplay.IconImage(R.drawable.ic_party)
        else -> QuizDisplay.IconImage(R.drawable.ic_hub_music)
    }
)

/** Identifiants des autocollants d'un quiz ; aucun pour « Tout mélangé », qui remplit les pages des autres. */
private fun stickerIds(context: Context, type: QuizType): List<String> = when (type) {
    QuizType.IMG_ANIMAL, QuizType.ANIMAL -> ANIMAL_STICKERS
    QuizType.IMG_VEHICLE -> VEHICLE_ART.keys.toList()
    QuizType.IMG_DINO -> DINO_STICKERS
    QuizType.IMG_FLOWER -> buildPool(context, type).take(FLOWER_STICKERS).map { it.id }
    QuizType.IMG_TREE -> buildPool(context, type).take(TREE_STICKERS).map { it.id }
    QuizType.SOUND -> buildPool(context, type).map { it.id }.toSet().let { pool -> CRY_STICKERS.filter { it in pool } }
    QuizType.MAMA -> MamaPairs.playable(context)
    QuizType.FLAG -> buildPool(context, type).take(FLAG_STICKERS).map { it.id }
    QuizType.JOB -> buildPool(context, type).take(JOB_STICKERS).map { it.id }
    QuizType.LETTER, QuizType.NUMBER, QuizType.COUNT, QuizType.COLOR, QuizType.SHAPE, QuizType.INSTRUMENT -> buildPool(context, type).map { it.id }
    QuizType.IMG_MIXED -> emptyList()
}

/** Les mots de [ids], acquis au quiz [type], qui ont un autocollant. */
internal fun withSticker(context: Context, type: QuizType, ids: List<String>): Set<String> {
    if (ids.isEmpty()) return emptySet()
    val all = if (type == QuizType.IMG_MIXED) IMAGE_QUIZZES.flatMap { stickerIds(context, it) } else stickerIds(context, type)
    return ids.filter { it in all }.toSet()
}

internal fun albumPageOf(type: QuizType): String = if (type == QuizType.IMG_MIXED || type == QuizType.ANIMAL) QuizType.IMG_ANIMAL.name else type.name
internal fun albumPageOf(inst: LearnInstrument): String = "song_${inst.key}"

/** L'autocollant d'un mot : le dessin plutôt que la photo pour les animaux et les véhicules, sinon l'image du quiz. */
private fun art(context: Context, type: QuizType, item: QuizItem): QuizItem {
    fun icon(name: String?): QuizItem {
        val res = if (name == null) 0 else context.resources.getIdentifier(name, "drawable", context.packageName)
        return if (res != 0) item.copy(display = QuizDisplay.IconImage(res)) else item
    }
    return when (type) {
        QuizType.IMG_ANIMAL, QuizType.SOUND -> icon("ic_${item.id}")
        QuizType.IMG_VEHICLE -> icon(VEHICLE_ART[item.id])
        QuizType.MAMA -> item.copy(display = QuizDisplay.AssetImage("babies", item.id))
        else -> item
    }
}

/** Les quiz, dans l'ordre de l'album et des trophées. [iconRes] 0 : pas d'icône sans visage, on montre un de ses items. */
internal class QuizPageDef(val type: QuizType, val route: String, val titleRes: Int, val iconRes: Int)
internal val QUIZ_PAGES = listOf(
    QuizPageDef(QuizType.IMG_ANIMAL, Routes.QUIZ_IMG_ANIMAL, R.string.album_animals, R.drawable.ic_lion),
    QuizPageDef(QuizType.IMG_VEHICLE, Routes.QUIZ_IMG_VEHICLE, R.string.activity_vehicles, R.drawable.ic_car),
    QuizPageDef(QuizType.IMG_DINO, Routes.QUIZ_IMG_DINO, R.string.album_dinos, R.drawable.ic_dino),
    QuizPageDef(QuizType.IMG_FLOWER, Routes.QUIZ_IMG_FLOWER, R.string.album_flowers, 0),
    QuizPageDef(QuizType.IMG_TREE, Routes.QUIZ_IMG_TREE, R.string.album_trees, 0),
    QuizPageDef(QuizType.LETTER, Routes.QUIZ_LETTER, R.string.album_letters, R.drawable.ic_hub_guess),
    QuizPageDef(QuizType.NUMBER, Routes.QUIZ_NUMBER, R.string.album_numbers, R.drawable.ic_numbers),
    QuizPageDef(QuizType.COUNT, Routes.QUIZ_COUNT, R.string.activity_count, 0),
    QuizPageDef(QuizType.COLOR, Routes.QUIZ_COLOR, R.string.activity_color, R.drawable.ic_palette),
    QuizPageDef(QuizType.SHAPE, Routes.QUIZ_SHAPE, R.string.activity_shape, 0),
    QuizPageDef(QuizType.SOUND, Routes.QUIZ_SOUND, R.string.activity_sound_quiz, R.drawable.ic_hub_listen),
    QuizPageDef(QuizType.MAMA, Routes.QUIZ_MAMA, R.string.activity_mama, R.drawable.ic_chick),
    QuizPageDef(QuizType.JOB, Routes.QUIZ_JOB, R.string.activity_jobs, 0),
    QuizPageDef(QuizType.FLAG, Routes.QUIZ_FLAG, R.string.activity_flags, 0),
    QuizPageDef(QuizType.INSTRUMENT, Routes.QUIZ_INSTRUMENT, R.string.activity_instruments, R.drawable.ic_drum)
)

/** Ce que l'album lit dans les fichiers de l'appli, dans la langue [lang] : les images et les noms de chaque page. Rien de l'enfant. */
internal class AlbumFiles(val lang: String, val quizzes: Map<QuizType, List<QuizItem>>, val names: Map<String, String>, val words: List<QuizItem>) {
    companion object {
        @Volatile private var kept: AlbumFiles? = null
        private val reading = Mutex()
        private fun lang(context: Context) = "${Tts.currentLocale().language}/${context.resources.configuration.locales[0].language}"

        /** Déjà lus, ou null. */
        fun ready(context: Context): AlbumFiles? = kept?.takeIf { it.lang == lang(context) }
        /** Lus une fois par langue, hors du fil de l'interface. */
        suspend fun load(context: Context): AlbumFiles = ready(context) ?: withContext(Dispatchers.Default) {
            reading.withLock { ready(context) ?: read(context).also { kept = it } }
        }
        private fun read(context: Context): AlbumFiles {
            val lang = lang(context)
            val quizzes = QUIZ_PAGES.associate { d ->
                val pool = buildPool(context, d.type).associateBy { it.id }
                d.type to stickerIds(context, d.type).mapNotNull { pool[it] }.map { art(context, d.type, it) }
            }
            return AlbumFiles(lang, quizzes, com.goodbrainrot.app.ui.little.littleNames(context), com.goodbrainrot.app.ui.school.LetterWords.toSpell(context, Tts.currentLocale().language))
        }
    }
}

/** L'album de l'enfant actif, tenu à jour ; null le temps, à la toute première ouverture, que ses fichiers soient lus. */
@Composable
internal fun rememberAlbum(profile: Int, stats: Int): List<AlbumPage>? {
    val context = LocalContext.current
    val files by produceState(AlbumFiles.ready(context)) { if (value == null) value = AlbumFiles.load(context) }
    return remember(profile, stats, files) { files?.let { buildAlbum(context, it) } }
}

/** Tout l'album de l'enfant actif. */
internal fun buildAlbum(context: Context, files: AlbumFiles): List<AlbumPage> {
    val child = Profiles.current()
    val pages = ArrayList<AlbumPage>()
    fun tint() = TINTS[pages.size % TINTS.size]
    val mixed = Stats.learnedKeys(categoryKey(QuizType.IMG_MIXED))
    for (d in QUIZ_PAGES) {
        if (!child.shows(d.route)) continue
        val known = Stats.learnedKeys(categoryKey(d.type)) + (if (d.type in IMAGE_QUIZZES) mixed else emptySet())
        val items = files.quizzes[d.type].orEmpty()
        if (items.isEmpty()) continue
        pages.add(AlbumPage(d.type.name, d.titleRes, d.iconRes, tint(), d.route, R.string.album_how_quiz, items.map { Sticker(it.id in known, it) }, type = d.type))
    }
    pages.addAll(com.goodbrainrot.app.ui.little.littlePages(context, files.names) { k -> TINTS[(pages.size + k) % TINTS.size] })
    pages.addAll(com.goodbrainrot.app.ui.school.schoolPages(files.words, child) { TINTS[(pages.size + it) % TINTS.size] })
    val songs = Settings.learnedSongs()
    val maxLevel = AgeRules.maxSongLevel(child.age, child.allowed)
    for (inst in LearnInstrument.entries) {
        // mêmes morceaux que la liste des leçons : ceux de son âge, et tous ceux déjà appris
        val stickers = learnSongs(inst).filter { it.level <= maxLevel || "${inst.key}:${it.id}" in songs }
            .map { Sticker("${inst.key}:${it.id}" in songs, songSticker(it), song = it) }
        pages.add(AlbumPage(albumPageOf(inst), inst.titleRes, inst.iconRes, tint(), Routes.learnList(inst.key), R.string.album_how_song, stickers, inst = inst))
    }
    if (child.shows(Routes.VROUM)) {
        val have = Settings.vroumStickers.value
        fun page(id: String, title: Int, how: Int, icon: Int, list: List<Sticker>) = pages.add(AlbumPage(id, title, icon, tint(), Routes.VROUM, how, list))
        page("vroum_circuits", R.string.vroum_album_circuits, R.string.vroum_album_circuits_how, R.drawable.ic_vroum,
            THEMES.map { Sticker("c_${it.key}" in have, drawable = it.card, crop = true) })
        page("vroum_cups", R.string.vroum_album_cups, R.string.vroum_album_cups_how, 0, CUPS.map { Sticker("t_${it.key}" in have, drawable = "vv_cup_${it.key}") })
        val pool = vroumStickerPool()
        val n = (pool.size + PER_PAGE - 1) / PER_PAGE
        pool.chunked((pool.size + n - 1) / n).forEachIndexed { i, part ->
            page("vroum_surprise$i", R.string.vroum_album_surprise, R.string.vroum_album_surprise_how, 0, part.map { Sticker("s_$it" in have, drawable = it) })
        }
    }
    return pages
}

/** (autocollants gagnés, autocollants en tout) : trophées, espace parents. */
internal fun albumCount(album: List<AlbumPage>): Pair<Int, Int> = album.sumOf { it.owned } to album.sumOf { it.stickers.size }
