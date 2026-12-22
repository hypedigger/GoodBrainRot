@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.goodbrainrot.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.QuizType
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.Alphabets
import com.goodbrainrot.app.data.Animal
import com.goodbrainrot.app.data.AnimalSoundPlayer
import com.goodbrainrot.app.data.Animals
import com.goodbrainrot.app.data.ContentCategory
import com.goodbrainrot.app.data.ContentItem
import com.goodbrainrot.app.data.ContentRepository
import com.goodbrainrot.app.data.MamaPairs
import com.goodbrainrot.app.data.Stats
import com.goodbrainrot.app.data.animalsWithSound
import com.goodbrainrot.app.data.loadBabyImage
import com.goodbrainrot.app.ui.theme.DeepRainbow
import com.goodbrainrot.app.ui.theme.InkColor
import com.goodbrainrot.app.ui.theme.PastelRainbow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

// ---------------------------------------------------------------------------
// Modèle
// ---------------------------------------------------------------------------

enum class ShapeKind { CIRCLE, SQUARE, TRIANGLE, STAR, HEART, MOON, RECTANGLE, HEXAGON, OVAL }

private sealed class QuizDisplay {
    data class AnimalImage(val animal: Animal) : QuizDisplay()
    data class BigText(val text: String, val color: Color) : QuizDisplay()
    data class IconImage(val res: Int) : QuizDisplay()   // lettre/chiffre en image IA
    data class IconRow(val res: List<Int>) : QuizDisplay()   // nombre à plusieurs chiffres (images IA côte à côte)
    data class ColorTile(val color: Color) : QuizDisplay()
    data class ShapeIcon(val kind: ShapeKind, val color: Color) : QuizDisplay()
    data class Content(val item: ContentItem) : QuizDisplay()
    data class Flag(val code: String) : QuizDisplay()
    data class AssetImage(val path: String) : QuizDisplay()   // image d'assets (métiers)
}

private fun drawableId(context: android.content.Context, name: String): Int =
    context.resources.getIdentifier(name, "drawable", context.packageName)

private fun numberDisplay(context: android.content.Context, n: Int): QuizDisplay {
    // nombres à plusieurs chiffres (10) : on juxtapose les chiffres générés, jamais la police de l'appli
    val digits = "$n".map { drawableId(context, "num_$it") }
    return when {
        digits.size == 1 && digits[0] != 0 -> QuizDisplay.IconImage(digits[0])
        digits.isNotEmpty() && digits.all { it != 0 } -> QuizDisplay.IconRow(digits)
        else -> QuizDisplay.BigText("$n", DeepRainbow[n % DeepRainbow.size])
    }
}

private fun letterDisplay(context: android.content.Context, letter: String, index: Int): QuizDisplay {
    val res = if (letter.length == 1 && letter[0] in 'A'..'Z') drawableId(context, "let_" + letter.lowercase()) else 0
    return if (res != 0) QuizDisplay.IconImage(res) else QuizDisplay.BigText(letter, DeepRainbow[index % DeepRainbow.size])
}

private data class QuizItem(
    val id: String,
    val spoken: String,
    val display: QuizDisplay,
    val animal: Animal? = null
)

private data class Round(
    val target: QuizItem,
    val choices: List<QuizItem>,
    val promptCount: Int = 0,
    val promptIconRes: Int = 0,     // « Compte » : icône IA répétée
    val promptPhraseRes: Int = 0,   // « Compte » : consigne complète, déjà accordée au sujet
    val promptBabyKey: String? = null,
    val promptBabyNameRes: Int = 0
)

private val QUIZ_COLOR_ITEMS = listOf(
    Triple("red", R.string.color_red, Color(0xFFE53935)),
    Triple("blue", R.string.color_blue, Color(0xFF1E88E5)),
    Triple("yellow", R.string.color_yellow, Color(0xFFFDD835)),
    Triple("green", R.string.color_green, Color(0xFF43A047)),
    Triple("orange", R.string.color_orange, Color(0xFFFB8C00)),
    Triple("purple", R.string.color_purple, Color(0xFF8E24AA)),
    Triple("pink", R.string.color_pink, Color(0xFFEC407A)),
    Triple("brown", R.string.color_brown, Color(0xFF6D4C41))
)

private val QUIZ_SHAPE_ITEMS = listOf(
    ShapeKind.CIRCLE to R.string.shape_circle,
    ShapeKind.SQUARE to R.string.shape_square,
    ShapeKind.TRIANGLE to R.string.shape_triangle,
    ShapeKind.STAR to R.string.shape_star,
    ShapeKind.HEART to R.string.shape_heart,
    ShapeKind.MOON to R.string.shape_moon,
    ShapeKind.RECTANGLE to R.string.shape_rectangle,
    ShapeKind.HEXAGON to R.string.shape_hexagon,
    ShapeKind.OVAL to R.string.shape_oval
)

/**
 * Sujets « comptables » : l'icône IA répétée + ses consignes. Chaque consigne est une phrase ENTIÈRE par sujet
 * (« Combien de pommes ? », « Compte les étoiles ») : pluriel, genre, élision et cas (russe) sont ainsi justes
 * dans les 5 langues, ce qu'un gabarit « Combien de %s ? » + nom au singulier ne permettait pas
 * (« Combien de Rouge ? » pour des pommes, « Poule » pour le poussin…).
 */
private data class CountSubject(val iconRes: Int, val phrases: List<Int>)

private val COUNT_SUBJECTS = listOf(
    CountSubject(R.drawable.ic_chick, listOf(R.string.count_how_many_chicks, R.string.count_the_chicks)),
    CountSubject(R.drawable.ic_rabbit, listOf(R.string.count_how_many_rabbits, R.string.count_the_rabbits)),
    CountSubject(R.drawable.ic_cat, listOf(R.string.count_how_many_cats, R.string.count_the_cats)),
    CountSubject(R.drawable.ic_dog, listOf(R.string.count_how_many_dogs, R.string.count_the_dogs)),
    CountSubject(R.drawable.ic_dolphin, listOf(R.string.count_how_many_dolphins, R.string.count_the_dolphins)),
    CountSubject(R.drawable.ic_car, listOf(R.string.count_how_many_cars, R.string.count_the_cars)),
    CountSubject(R.drawable.ic_bus, listOf(R.string.count_how_many_buses, R.string.count_the_buses)),
    CountSubject(R.drawable.ic_rocket, listOf(R.string.count_how_many_rockets, R.string.count_the_rockets)),
    CountSubject(R.drawable.ic_star, listOf(R.string.count_how_many_stars, R.string.count_the_stars)),
    CountSubject(R.drawable.ic_apple, listOf(R.string.count_how_many_apples, R.string.count_the_apples))
)

/**
 * Drapeaux qu'un enfant ne peut pas distinguer (mêmes bandes : seules la nuance, les proportions ou une minuscule
 * étoile changent) : jamais deux drapeaux d'un même groupe dans la même question.
 */
private val FLAG_LOOKALIKES = listOf(
    setOf("fl_id", "fl_mc"),   // Indonésie / Monaco
    setOf("fl_ro", "fl_td"),   // Roumanie / Tchad
    setOf("fl_nl", "fl_lu"),   // Pays-Bas / Luxembourg
    setOf("fl_jo", "fl_ps")    // Jordanie / Palestine
)

/**
 * Fleurs qu'un enfant confond facilement (même forme, même couleur sur la photo) : jamais ensemble dans une
 * même question, ni dans « Devine la fleur » ni dans « Tout mélangé ».
 */
private val FLOWER_LOOKALIKES = listOf(
    setOf("oxeye_daisy", "daisy"),                        // marguerite / pâquerette
    setOf("rose", "peony", "camellia", "carnation"),      // fleurs rondes à pétales serrés
    setOf("pansy", "violet"),                             // pensée / violette
    setOf("lily", "amaryllis", "hibiscus"),               // grandes trompettes
    setOf("camellia", "hibiscus"),                        // grandes fleurs roses sur feuillage sombre
    setOf("lilac", "wisteria", "rhododendron"),           // grappes mauves
    setOf("hydrangea", "rhododendron"),                   // grosses boules de fleurs
    setOf("lavender", "heather"),                         // petits épis violets
    setOf("lupin", "foxglove", "hyacinth", "snapdragon"), // épis dressés
    setOf("lily_of_the_valley", "snowdrop"),              // clochettes blanches penchées
    setOf("dahlia", "chrysanthemum"),                     // pompons
    setOf("cyclamen", "fuchsia"),                         // pétales retroussés roses
    setOf("geranium", "begonia"),                         // fleurs de balcon rouges
    setOf("dandelion", "marigold", "buttercup", "primrose"), // petites fleurs jaunes / orangées
    setOf("daffodil", "primrose"),                        // jaunes de printemps
    setOf("crocus", "tulip", "magnolia"),                 // coupes dressées
    setOf("gerbera", "marigold", "oxeye_daisy")           // marguerites colorées
)

/** Véhicules qu'un enfant appelle pareil (et dont les noms se ressemblent selon la langue) : jamais ensemble. */
private val VEHICLE_LOOKALIKES = listOf(setOf("boat", "ship"))

private fun lookalikesOf(type: QuizType, id: String): Set<String> {
    val groups = when (type) {
        QuizType.FLAG -> FLAG_LOOKALIKES
        QuizType.IMG_FLOWER -> FLOWER_LOOKALIKES
        QuizType.IMG_VEHICLE -> VEHICLE_LOOKALIKES
        QuizType.IMG_MIXED -> FLOWER_LOOKALIKES + VEHICLE_LOOKALIKES
        else -> return emptySet()
    }
    return groups.filter { id in it }.flatten().toSet() - id
}

/** Petits des paires maman/bébé : key d'animal -> nom localisé du bébé. */
private val BABY_NAME_RES: Map<String, Int> = mapOf(
    "cat" to R.string.baby_cat, "dog" to R.string.baby_dog, "hen" to R.string.baby_hen,
    "cow" to R.string.baby_cow, "horse" to R.string.baby_horse, "sheep" to R.string.baby_sheep,
    "duck" to R.string.baby_duck, "frog" to R.string.baby_frog
)

private fun buildPool(context: android.content.Context, type: QuizType): List<QuizItem> =
    when (type) {
        QuizType.ANIMAL, QuizType.MAMA -> Animals.ALL.map { animal ->
            QuizItem(animal.key, context.getString(animal.nameRes),
                QuizDisplay.AnimalImage(animal), animal)
        }
        QuizType.SOUND -> {
            val withSound = animalsWithSound(context)
            Animals.ALL.filter { it.key in withSound }.map { animal ->
                QuizItem(animal.key, context.getString(animal.nameRes),
                    QuizDisplay.AnimalImage(animal), animal)
            }
        }
        QuizType.NUMBER -> (0..9).map { n ->
            QuizItem("n$n", "$n", numberDisplay(context, n))
        }
        QuizType.COUNT -> (1..10).map { n ->
            QuizItem("c$n", "$n", numberDisplay(context, n))
        }
        QuizType.LETTER -> {
            val lang = Tts.currentLocale().language
            Alphabets.forLanguage(lang).mapIndexed { index, letter ->
                QuizItem("l$letter", letter, letterDisplay(context, letter, index))
            }
        }
        QuizType.COLOR -> QUIZ_COLOR_ITEMS.map { (key, nameRes, color) ->
            QuizItem("col_$key", context.getString(nameRes), QuizDisplay.ColorTile(color))
        }
        QuizType.SHAPE -> QUIZ_SHAPE_ITEMS.mapIndexed { index, (kind, nameRes) ->
            QuizItem("sh_$kind", context.getString(nameRes),
                QuizDisplay.ShapeIcon(kind, ShapeCandy[index % ShapeCandy.size]))
        }
        QuizType.IMG_ANIMAL, QuizType.IMG_VEHICLE, QuizType.IMG_DINO, QuizType.IMG_FLOWER, QuizType.IMG_MIXED -> {
            val categories = when (type) {
                QuizType.IMG_ANIMAL -> listOf(ContentCategory.ANIMAL)
                QuizType.IMG_VEHICLE -> listOf(ContentCategory.VEHICLE)
                QuizType.IMG_DINO -> listOf(ContentCategory.DINO)
                QuizType.IMG_FLOWER -> listOf(ContentCategory.FLOWER)
                else -> listOf(ContentCategory.ANIMAL, ContentCategory.VEHICLE, ContentCategory.DINO, ContentCategory.FLOWER)
            }
            // Trié du plus classique au plus exotique (fenêtre gérée à l'appel)
            ContentRepository.rankedGuessPool(context, categories).map { item ->
                QuizItem(item.key, item.displayName(context), QuizDisplay.Content(item))
            }
        }
        QuizType.FLAG -> loadFlagPool(context).map { (code, name) -> QuizItem("fl_$code", name, QuizDisplay.Flag(code)) }
        QuizType.JOB -> JOBS.map { (key, nameRes) -> QuizItem("job_$key", context.getString(nameRes), QuizDisplay.AssetImage("jobs/$key.jpg")) }
        QuizType.INSTRUMENT -> EAR_INSTRUMENTS.map { QuizItem("in_${it.key}", context.getString(it.nameRes), QuizDisplay.IconImage(it.iconRes)) }
    }

/** Propositions par palier (1 Facile, 2 Moyen, 3 Difficile) ; les drapeaux vont jusqu'à 3 colonnes × 5 lignes. */
internal val QUIZ_TIER_CHOICES = listOf(4, 6, 8)
private val FLAG_TIER_CHOICES = listOf(4, 9, 15)
internal fun quizTierOf(choices: Int): Int = when { choices <= 4 -> 1; choices <= 6 -> 2; else -> 3 }
private fun currentQuizTier(): Int =
    if (Settings.quizAutoDifficulty.value) {
        val level = com.goodbrainrot.app.data.Profiles.level(com.goodbrainrot.app.data.Profiles.current().xp)
        when { level <= 2 -> 1; level <= 5 -> 2; else -> 3 }
    } else quizTierOf(Settings.quizChoices.intValue)
private fun choicesFor(type: QuizType, tier: Int): Int =
    (if (type == QuizType.FLAG) FLAG_TIER_CHOICES else QUIZ_TIER_CHOICES)[(tier - 1).coerceIn(0, 2)]

private fun isImageType(type: QuizType) = type in listOf(
    QuizType.IMG_ANIMAL, QuizType.IMG_VEHICLE, QuizType.IMG_DINO, QuizType.IMG_FLOWER, QuizType.IMG_MIXED
)

/** Catégorie utilisée pour les stats / la maîtrise. */
private fun categoryKey(type: QuizType): String = when (type) {
    QuizType.IMG_ANIMAL -> "animals"
    QuizType.IMG_VEHICLE -> "vehicles"
    QuizType.IMG_DINO -> "dinos"
    QuizType.IMG_FLOWER -> "flowers"
    QuizType.IMG_MIXED -> "mixed"
    else -> type.name.lowercase()
}

private fun buildRound(
    type: QuizType,
    pool: List<QuizItem>,
    choiceCount: Int,
    usedIds: Set<String>,
    catKey: String,
    focus: Set<String> = emptySet(),   // mode révision : cibles prises parmi ces items
    mamaKeys: List<String> = emptyList(),   // « Maman et bébé » : paires dont la photo du bébé existe
    previousId: String? = null   // cible de la question précédente : jamais deux fois de suite
): Round {
    // Cible jamais répétée dans la série, pondérée par la répétition espacée
    // (boîtes de Leitner) : un item mal maîtrisé (boîte basse) a beaucoup plus
    // de chances de ressortir qu'un item déjà acquis (boîte haute).
    // Le pool n'est jamais vide ici (QuizScreen quitte avant quand le contenu manque).
    fun pickTarget(): QuizItem {
        val base = if (focus.isEmpty()) pool else pool.filter { it.id in focus }.ifEmpty { pool }
        val candidates = base.filter { it.id !in usedIds }
            .ifEmpty { base.filter { it.id != previousId } }   // petit pool épuisé : au moins pas la même qu'à l'instant
            .ifEmpty { base }
        val weights = candidates.map { (Stats.MAX_BOX + 1 - Stats.box(catKey, it.id)).coerceAtLeast(1) }
        val total = weights.sum()
        var r = (0 until total).random()
        for (i in candidates.indices) {
            r -= weights[i]
            if (r < 0) return candidates[i]
        }
        return candidates.last()
    }

    // Autres propositions, tirées au hasard ; drapeaux, fleurs et véhicules : jamais deux sosies dans la même question
    // (pool trop juste pour les écarter tous : une case de moins plutôt qu'un sosie).
    fun pickOthers(target: QuizItem): List<QuizItem> {
        val shuffled = pool.filter { it.id != target.id }.shuffled()
        val count = (choiceCount - 1).coerceAtLeast(0)
        if (type !in setOf(QuizType.FLAG, QuizType.IMG_FLOWER, QuizType.IMG_VEHICLE, QuizType.IMG_MIXED)) return shuffled.take(count)
        val banned = lookalikesOf(type, target.id).toMutableSet()
        val picked = ArrayList<QuizItem>()
        for (candidate in shuffled) {
            if (picked.size >= count) break
            if (candidate.id in banned) continue
            picked.add(candidate)
            banned.addAll(lookalikesOf(type, candidate.id))
        }
        return picked
    }

    return when (type) {
        QuizType.COUNT -> {
            val target = pickTarget()
            val subject = COUNT_SUBJECTS.random()
            Round(
                target = target,
                choices = (pickOthers(target) + target).shuffled(),
                promptCount = target.spoken.toIntOrNull() ?: 1,
                promptIconRes = subject.iconRes,
                promptPhraseRes = subject.phrases.random()
            )
        }
        QuizType.MAMA -> {
            // Seulement les mamans réellement présentes dans le pool ; à défaut, une cible quelconque.
            val playable = mamaKeys.filter { key -> pool.any { it.id == key } }
            val fresh = playable.filter { it !in usedIds }
                .ifEmpty { playable.filter { it != previousId } }
                .ifEmpty { playable }
            val targetKey = fresh.randomOrNull()
            val target = pool.firstOrNull { it.id == targetKey } ?: pickTarget()
            Round(
                target = target,
                choices = (pickOthers(target) + target).shuffled(),
                promptBabyKey = target.id,
                promptBabyNameRes = BABY_NAME_RES[target.id] ?: 0
            )
        }
        QuizType.SHAPE -> {
            val target = pickTarget()
            // Couleurs retirées au hasard à chaque question : une forme ne se reconnaît plus à « sa » couleur.
            val palette = ShapeCandy.shuffled()
            val choices = (pickOthers(target) + target).shuffled().mapIndexed { index, choice ->
                val display = choice.display
                if (display is QuizDisplay.ShapeIcon) choice.copy(display = display.copy(color = palette[index % palette.size]))
                else choice
            }
            Round(target = target, choices = choices)
        }
        else -> {
            val target = pickTarget()
            Round(target = target, choices = (pickOthers(target) + target).shuffled())
        }
    }
}

/** Consigne « Maman et bébé » : phrase avec le nom du petit, ou consigne générique s'il n'en a pas. */
private fun mamaPrompt(context: android.content.Context, round: Round): String =
    if (round.promptBabyNameRes != 0)
        context.getString(R.string.find_mama_named, context.getString(round.promptBabyNameRes))
    else context.getString(R.string.find_mama)

private fun speakTarget(context: android.content.Context, type: QuizType, round: Round) {
    when (type) {
        QuizType.SOUND -> round.target.animal?.let {
            AnimalSoundPlayer.play(context, it, sayNameAfter = false, speakIfMissing = false)
        }
        // instrument à l'oreille : on joue une petite phrase, sans dire le nom (c'est la réponse)
        QuizType.INSTRUMENT -> EarInstrumentPlayer.play(context, round.target.id.removePrefix("in_"))
        QuizType.COUNT -> {
            if (round.promptPhraseRes != 0) Tts.speak(context.getString(round.promptPhraseRes))
        }
        QuizType.MAMA -> Tts.speak(mamaPrompt(context, round))
        else -> Tts.speak(round.target.spoken)
    }
}

// ---------------------------------------------------------------------------
// Écran
// ---------------------------------------------------------------------------

/**
 * Moteur de quiz générique. Une série dure N questions (configurable) avec un
 * score : +X par bonne réponse, −Y par mauvaise. À la fin : 1 à 3 étoiles, le score
 * et un bouton Rejouer pour lancer une nouvelle série.
 */
@Composable
fun QuizScreen(type: QuizType, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pool = remember(type) { buildPool(context, type) }
    // Pas assez de contenu pour poser une question (assets absents…) : on ressort proprement
    // au lieu de planter sur un pool vide.
    if (pool.size < 2) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    // Nombre de propositions : palier Facile / Moyen / Difficile, choisi dans les options
    // ou (mode auto) déduit du niveau global de l'enfant ; jamais plus que le pool.
    val choiceCount = choicesFor(type, currentQuizTier()).coerceAtMost(pool.size).coerceAtLeast(2)
    // « Maman et bébé » : uniquement les paires dont la photo du bébé est embarquée
    val mamaKeys = remember(type) { if (type == QuizType.MAMA) MamaPairs.playable(context) else emptyList() }
    val totalQuestions = Settings.quizQuestions.intValue
    val pointsCorrect = Settings.quizPointsCorrect.intValue
    val pointsWrong = Settings.quizPointsWrong.intValue

    var roundId by remember { mutableIntStateOf(0) }
    var questionNumber by remember { mutableIntStateOf(1) }
    var score by remember { mutableIntStateOf(0) }
    var sessionDone by remember { mutableStateOf(false) }
    var confettiTrigger by remember { mutableIntStateOf(0) }
    // Niveau atteint à afficher en grand quand l'enfant vient de monter (0 = rien)
    var levelUpTo by remember { mutableIntStateOf(0) }
    var sessionToken by remember { mutableIntStateOf(0) }

    val catKey = remember(type) { categoryKey(type) }
    // Mode révision : la série ne porte que sur les items déjà vus mais encore fragiles
    var review by remember { mutableStateOf(false) }
    val reviewIds = remember(sessionToken) { Stats.reviewKeys(catKey).filter { id -> pool.any { it.id == id } }.toSet() }
    // Items déjà demandés dans la série en cours (remis à zéro à chaque nouvelle série)
    val usedTargets = remember(sessionToken) { mutableStateListOf<String>() }
    val round = remember(roundId) {
        // Pour les jeux d'images : fenêtre qui s'élargit du classique vers l'exotique
        // à mesure que l'enfant maîtrise des items (en révision : tout le contenu).
        // Drapeaux : même principe sur 196 pays, en partant des plus connus.
        val effectivePool = if ((isImageType(type) || type == QuizType.FLAG) && pool.isNotEmpty() && !review) {
            val base = if (type == QuizType.FLAG) 16 else 8
            val n = (base + 2 * Stats.learnedCount(catKey)).coerceIn(choiceCount, pool.size)
            pool.take(n)
        } else pool
        val r = buildRound(
            type, effectivePool, choiceCount, usedTargets.toSet(), catKey,
            focus = if (review) reviewIds else emptySet(),
            mamaKeys = mamaKeys,
            previousId = usedTargets.lastOrNull()
        )
        usedTargets.add(r.target.id)
        r
    }
    val hiddenIds = remember(roundId) { mutableStateListOf<String>() }
    var solved by remember(roundId) { mutableStateOf(false) }
    // bonne réponse : où se trouvent la case gagnante et le score (pixels, racine de la fenêtre)
    var targetRect by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    var scoreAt by remember { mutableStateOf(Offset.Zero) }
    // le score affiché monte quand les étoiles de la bonne réponse arrivent dessus, puis rebondit
    var shownScore by remember { mutableIntStateOf(score) }
    val scoreBump = remember { Animatable(1f) }
    LaunchedEffect(score) {
        if (score > shownScore) {
            delay(1000)
            shownScore = score
            scoreBump.snapTo(1.32f)
            scoreBump.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 420f))
        } else {
            shownScore = score
            scoreBump.snapTo(1f)
        }
    }

    DisposableEffect(Unit) {
        if (type == QuizType.INSTRUMENT) EarInstrumentPlayer.preload(context)
        SoundEngine.warmJingles()
        // en quittant : plus aucun son ni consigne parlée du quiz
        onDispose { AnimalSoundPlayer.stop(); EarInstrumentPlayer.stop(); Tts.stop() }
    }

    LaunchedEffect(roundId, sessionDone) {
        if (sessionDone) return@LaunchedEffect
        delay(500)
        speakTarget(context, type, round)
        delay(8000)
        if (!solved) speakTarget(context, type, round) // dernier rappel
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BackButton(onBack = onBack)
                // bouton Révision : visible dès qu'il y a au moins 2 items fragiles à retravailler
                if ((reviewIds.size >= 2 || review) && type != QuizType.MAMA) {
                    // weight(fill = false) : le bouton prend la place restante entre retour et score, et son
                    // texte rétrécit au besoin (360 dp, langues longues) au lieu de repousser ou couper le score
                    Box(
                        Modifier.weight(1f, fill = false)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (review) Color(0xFFFFC93D) else Color(0x22000000))
                            .clickable {
                                review = !review
                                score = 0; questionNumber = 1; sessionDone = false
                                sessionToken++; roundId++
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        ShrinkText("🔁 " + stringResource(R.string.quiz_review) + if (review) "" else " (${reviewIds.size})",
                            maxSp = 14f, weight = FontWeight.Bold)
                    }
                }
                Text(
                    text = "⭐ $shownScore    $questionNumber/$totalQuestions",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = InkColor,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .padding(start = 8.dp, end = 12.dp)
                        .onGloballyPositioned {
                            val b = it.boundsInRoot()
                            scoreAt = Offset(b.left + b.height * 0.55f, b.center.y)   // sur l'étoile du score
                        }
                        .graphicsLayer {
                            scaleX = scoreBump.value; scaleY = scoreBump.value
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.15f, 0.5f)
                        }
                )
            }

            if (review) Text(stringResource(R.string.quiz_review_hint), fontSize = 13.sp, color = InkColor.copy(alpha = 0.7f),
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 4.dp))
            QuizPrompt(type, round, solved, modifier = Modifier.fillMaxWidth())

            // Grille qui TIENT dans l'écran, centrée : on choisit le nombre de colonnes qui donne
            // les plus grandes cases possible pour le nombre de propositions (jamais de défilement).
            androidx.compose.foundation.layout.BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                val gap = 12.dp
                val tileAspect = if (type == QuizType.FLAG) 1.25f else 1f   // largeur / hauteur d'une case
                val n = round.choices.size
                var cols = 2; var tileW = 0.dp
                // au moins 2 colonnes dès 3 propositions : une seule colonne ressemble à une liste, pas à une grille de jeu
                // drapeaux à 9+ propositions : 3 colonnes (3 × 3, 3 × 5), format demandé
                val minCols = when { type == QuizType.FLAG && n >= 9 -> 3; n >= 3 -> 2; else -> 1 }
                for (c in minCols..4) {
                    val rows = (n + c - 1) / c
                    val byW = (maxWidth - gap * (c - 1)) / c
                    val byH = (maxHeight - gap * (rows - 1)) / rows * tileAspect
                    val w = minOf(byW, byH)
                    if (w > tileW + 1.dp) { tileW = w; cols = c }
                }
                val tileH = tileW / tileAspect
                Column(verticalArrangement = Arrangement.spacedBy(gap), horizontalAlignment = Alignment.CenterHorizontally) {
                    round.choices.chunked(cols).forEach { rowItems ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(gap),
                            // la case gagnante grossit : sa rangée passe devant les autres
                            modifier = Modifier.zIndex(if (solved && rowItems.any { it.id == round.target.id }) 1f else 0f)
                        ) {
                            rowItems.forEach { item -> androidx.compose.runtime.key(item.id) { Box(
                                Modifier
                                    .size(tileW, tileH)
                                    .zIndex(if (solved && item.id == round.target.id) 1f else 0f)
                                    .then(
                                        if (item.id == round.target.id) Modifier.onGloballyPositioned { targetRect = it.boundsInRoot() }
                                        else Modifier
                                    )
                            ) {
                    val isTarget = item.id == round.target.id
                    val hidden = item.id in hiddenIds
                    val tileColor = when (type) {
                        // couleurs : case teintée de la couleur, la tache de peinture en couleur franche par-dessus
                        QuizType.COLOR -> lerp((item.display as QuizDisplay.ColorTile).color, Color.White, 0.74f)
                        QuizType.FLAG, QuizType.JOB, QuizType.IMG_DINO -> Color.White
                        else -> PastelRainbow[round.choices.indexOf(item) % PastelRainbow.size]
                    }
                    // bonne réponse : la case gagnante bondit, les autres s'effacent à moitié et reculent
                    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    val pressed by interaction.collectIsPressedAsState()
                    val scale by animateFloatAsState(
                        targetValue = when { solved -> if (isTarget) 1.10f else 0.95f; pressed -> 0.95f; else -> 1f },
                        animationSpec = if (solved && isTarget) spring(dampingRatio = 0.36f, stiffness = 380f) else spring(),
                        label = "winScale"
                    )
                    val itemAlpha by animateFloatAsState(
                        targetValue = when { hidden -> 0f; solved && !isTarget -> 0.38f; else -> 1f }, label = "hideAlpha"
                    )
                    var poke by remember { mutableIntStateOf(0) }
                    // Rotation « flip » déclenchée au clic (surtout pour les lettres)
                    val spin = remember(item.id, roundId) { Animatable(0f) }

                    fun onChoice() {
                        if (solved || hidden || sessionDone) return
                        poke++
                        if (type == QuizType.LETTER) {
                            scope.launch { spin.snapTo(0f); spin.animateTo(360f, tween(450)) }
                        }
                        if (item.animal != null && (type == QuizType.ANIMAL || type == QuizType.MAMA)) {
                            AnimalSoundPlayer.play(context, item.animal, sayNameAfter = false)
                        }
                        if (isTarget) {
                            // Réussite seulement « du premier coup » : les mauvaises cases disparaissant, taper au
                            // hasard finit toujours sur la bonne. Trouvée après une erreur, la question reste un
                            // échec (enregistré à la première erreur) : ni maîtrise, ni XP ; l'enfant continue normalement.
                            val firstTry = hiddenIds.isEmpty()
                            solved = true
                            score += pointsCorrect
                            if (firstTry) {
                                Stats.recordAnswer(catKey, round.target.id, true)
                                val profiles = com.goodbrainrot.app.data.Profiles
                                val levelBefore = profiles.level(profiles.current().xp)
                                profiles.addXp(pointsCorrect)
                                val levelAfter = profiles.level(profiles.current().xp)
                                if (levelAfter > levelBefore) levelUpTo = levelAfter
                            }
                            confettiTrigger++
                            Haptics.success(context)
                            SoundEngine.playVictory()
                            val token = sessionToken
                            scope.launch {
                                delay(1600)
                                // série relancée entre-temps (bouton Révision) : ne pas avancer la nouvelle série
                                if (token != sessionToken) return@launch
                                if (questionNumber >= totalQuestions) {
                                    sessionDone = true
                                    SoundEngine.playFanfare()
                                } else {
                                    questionNumber++; roundId++
                                }
                            }
                        } else {
                            score = max(0, score - pointsWrong)
                            // un seul échec enregistré par question, à la première erreur
                            if (hiddenIds.isEmpty()) Stats.recordAnswer(catKey, round.target.id, false)
                            SoundEngine.playError()
                            hiddenIds.add(item.id)
                            scope.launch {
                                delay(800)
                                if (!solved) speakTarget(context, type, round)
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = scale; scaleY = scale
                                rotationY = spin.value
                                cameraDistance = 14f * density
                            }
                            .alpha(itemAlpha)
                    ) {
                        // pas de voile gris au toucher (il ternissait la case gagnante pendant la fête) :
                        // la case s'enfonce légèrement sous le doigt à la place
                        androidx.compose.runtime.CompositionLocalProvider(
                            androidx.compose.material3.LocalRippleConfiguration provides null
                        ) {
                        Card(
                            onClick = { onChoice() },
                            modifier = Modifier.fillMaxSize(),
                            shape = RoundedCornerShape(20.dp),
                            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                            colors = CardDefaults.cardColors(containerColor = tileColor),
                            interactionSource = interaction
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                QuizTileContent(type, item.display, tileColor, pressed = pressed, poke = poke, seed = item.id.hashCode() and 0xFFFF)
                            }
                        }
                        }
                        // cadre doré + pastille « coché », par-dessus la case
                        if (solved && isTarget) WinFrame(Modifier.fillMaxSize())
                    }
                            } } }
                        }
                    }
                }
            }

            QuizBottomBar(type, round, onSpeak = { speakTarget(context, type, round) })
        }

        CorrectCelebration(trigger = confettiTrigger, tile = targetRect, scoreAt = scoreAt, modifier = Modifier.fillMaxSize())

        if (levelUpTo > 0) {
            LevelUpOverlay(level = levelUpTo, onDone = { levelUpTo = 0 })
        }

        if (sessionDone) {
            SessionEndOverlay(
                score = score,
                maxScore = totalQuestions * pointsCorrect,
                onRestart = {
                    score = 0; questionNumber = 1; sessionDone = false
                    sessionToken++; roundId++
                },
                onBack = onBack
            )
        }
    }
}

/**
 * Petite célébration de montée de niveau : badge « Niveau N ! » qui rebondit
 * au centre de l'écran puis disparaît tout seul (~2 s), sans bloquer le jeu.
 */
@Composable
private fun LevelUpOverlay(level: Int, onDone: () -> Unit) {
    val scale = remember { Animatable(0f) }
    val alpha = remember { Animatable(1f) }
    LaunchedEffect(level) {
        SoundEngine.playLevelUp()
        scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
        delay(1400)
        alpha.animateTo(0f, tween(350))
        onDone()
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .alpha(alpha.value),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xEEFFF3C2))
                .border(4.dp, Color(0xFFFFC93D), RoundedCornerShape(28.dp))
                .padding(horizontal = 36.dp, vertical = 24.dp)
        ) {
            Text(text = "🎉⭐🎉", fontSize = 40.sp)
            Text(
                text = stringResource(R.string.level_up_label, level),
                fontSize = 34.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF8A6D00)
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Invite (au-dessus de la grille) et bandeau bas (texte de la consigne)
// ---------------------------------------------------------------------------

@Composable
private fun QuizPrompt(type: QuizType, round: Round, solved: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    when (type) {
        QuizType.COUNT -> Box(modifier = modifier.height(96.dp), contentAlignment = Alignment.Center) {
            val iconRes = round.promptIconRes
            if (iconRes != 0) {
                // Rangées d'icônes IA (max 5 par ligne)
                // Bonne réponse : les icônes sautent une à une, comme si on les comptait du doigt,
                // puis toutes ensemble pour fêter ça.
                val n = round.promptCount
                val hop = remember(round) { List(n) { Animatable(0f) } }
                LaunchedEffect(round, solved) {
                    if (!solved) return@LaunchedEffect
                    val stepMs = (900L / n.coerceAtLeast(1)).coerceAtMost(140L)
                    for (i in 0 until n) {
                        launch {
                            delay(stepMs * i)
                            hop[i].snapTo(0f)
                            hop[i].animateTo(1f, tween(170, easing = FastOutSlowInEasing))
                            hop[i].animateTo(0f, spring(dampingRatio = 0.35f, stiffness = 420f))
                        }
                    }
                    delay(stepMs * n + 260)
                    for (i in 0 until n) launch {
                        hop[i].animateTo(0.55f, tween(120))
                        hop[i].animateTo(0f, spring(dampingRatio = 0.3f, stiffness = 380f))
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    (0 until n).chunked(5).forEach { chunk ->
                        Row {
                            chunk.forEach { i ->
                                androidx.compose.foundation.Image(
                                    painter = androidx.compose.ui.res.painterResource(iconRes),
                                    contentDescription = null,
                                    modifier = Modifier.padding(2.dp).size(40.dp).graphicsLayer {
                                        val h = hop[i].value
                                        translationY = -16.dp.toPx() * h
                                        val sc = 1f + 0.28f * h
                                        scaleX = sc; scaleY = sc
                                        rotationZ = (if (i % 2 == 0) 10f else -10f) * h
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
        QuizType.MAMA -> Box(modifier = modifier.height(110.dp), contentAlignment = Alignment.Center) {
            val babyKey = round.promptBabyKey
            val bitmap = remember(babyKey) { babyKey?.let { loadBabyImage(context, it) } }
            if (bitmap != null) {
                androidx.compose.foundation.Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    modifier = Modifier.size(100.dp).clip(CircleShape),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                )
            } else {
                val animal = babyKey?.let { k -> Animals.byKey(k) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (animal != null) {
                        AnimalVisual(animal, modifier = Modifier.size(72.dp), emojiSize = 48)
                    } else {
                        Text(text = "🐣", fontSize = 48.sp)
                    }
                    androidx.compose.foundation.Image(
                        painter = androidx.compose.ui.res.painterResource(R.drawable.ic_bottle),
                        contentDescription = null,
                        modifier = Modifier.padding(start = 6.dp).size(44.dp)
                    )
                }
            }
        }
        else -> {}
    }
}

@Composable
private fun QuizBottomBar(type: QuizType, round: Round, onSpeak: () -> Unit) {
    val context = LocalContext.current
    // Lettres / chiffres / compte : la consigne n'existe qu'à l'oral. Même bouton « réécouter » que les quiz
    // sonores ; et sans voix disponible (Tts.canSpeak faux) la consigne s'affiche en toutes lettres,
    // sinon le quiz serait injouable.
    val spokenOnly = type == QuizType.LETTER || type == QuizType.NUMBER || type == QuizType.COUNT
    if (type == QuizType.SOUND || type == QuizType.INSTRUMENT || (spokenOnly && Tts.canSpeak.value)) {
        ReplaySoundButton(onSpeak)
    } else {
        val label: String? = when (type) {
            QuizType.SOUND, QuizType.INSTRUMENT -> null
            QuizType.COUNT -> if (round.promptPhraseRes != 0) context.getString(round.promptPhraseRes) else null
            QuizType.MAMA -> mamaPrompt(context, round)
            else -> round.target.spoken   // nom à trouver (ou lettre / chiffre quand la voix manque)
        }
        if (label != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
                    .clickable { onSpeak() },
                contentAlignment = Alignment.Center
            ) {
                // une seule ligne qui rétrécit : les noms longs (pays…) ne débordent plus et ne sont jamais coupés
                ShrinkText(text = label, maxSp = 30f)
            }
        }
    }
}

/** Bouton « réécouter la consigne » (haut-parleur), commun à tous les quiz dont la consigne est sonore. */
@Composable
private fun ReplaySoundButton(onSpeak: () -> Unit) {
    val label = stringResource(R.string.replay_sound)
    Box(modifier = Modifier.fillMaxWidth().padding(10.dp), contentAlignment = Alignment.Center) {
        // gros bouton rond dessiné (pas d'émoji : son rendu change d'un téléphone à l'autre)
        Canvas(
            modifier = Modifier
                .size(76.dp)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(Color(0xFF7FB8F0))
                .clickable(onClickLabel = label) { onSpeak() }
        ) {
            val w = size.width
            val body = Path().apply {
                moveTo(w * 0.24f, w * 0.42f); lineTo(w * 0.36f, w * 0.42f); lineTo(w * 0.52f, w * 0.28f)
                lineTo(w * 0.52f, w * 0.72f); lineTo(w * 0.36f, w * 0.58f); lineTo(w * 0.24f, w * 0.58f); close()
            }
            drawPath(body, Color.White)
            val stroke = androidx.compose.ui.graphics.drawscope.Stroke(width = w * 0.055f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            for ((i, r) in listOf(0.13f, 0.23f).withIndex()) {
                drawArc(
                    color = Color.White.copy(alpha = if (i == 0) 1f else 0.85f),
                    startAngle = -42f, sweepAngle = 84f, useCenter = false,
                    topLeft = Offset(w * (0.52f - r), w * (0.5f - r)),
                    size = androidx.compose.ui.geometry.Size(w * r * 2f, w * r * 2f),
                    style = stroke
                )
            }
        }
    }
}

/**
 * Texte sur UNE ligne, jamais coupé : la taille part de [maxSp] et rétrécit tant que le texte déborde de la
 * largeur disponible (« Saint-Vincent-et-les-Grenadines », « Объединённые Арабские Эмираты »…).
 */
@Composable
private fun ShrinkText(
    text: String,
    maxSp: Float,
    modifier: Modifier = Modifier,
    minSp: Float = 11f,
    weight: FontWeight = FontWeight.ExtraBold
) {
    var fontSp by remember(text, maxSp) { mutableStateOf(maxSp) }
    var fits by remember(text, maxSp) { mutableStateOf(false) }
    Text(
        text = text,
        fontSize = fontSp.sp,
        fontWeight = weight,
        color = InkColor,
        maxLines = 1,
        softWrap = false,
        // invisible le temps de trouver la bonne taille (une ou deux passes de mise en page)
        modifier = modifier.alpha(if (fits) 1f else 0f),
        onTextLayout = { layout ->
            if (layout.hasVisualOverflow && fontSp > minSp) fontSp = (fontSp * 0.93f).coerceAtLeast(minSp) else fits = true
        }
    )
}

// ---------------------------------------------------------------------------
// Contenu des cases
// ---------------------------------------------------------------------------

@Composable
private fun QuizTileContent(type: QuizType, display: QuizDisplay, tileColor: Color, pressed: Boolean = false, poke: Int = 0, seed: Int = 0) {
    when (display) {
        is QuizDisplay.AnimalImage -> AnimalVisual(
            animal = display.animal, modifier = Modifier.fillMaxSize(), emojiSize = 64,
            photoScale = androidx.compose.ui.layout.ContentScale.Crop
        )
        is QuizDisplay.BigText -> androidx.compose.foundation.layout.BoxWithConstraints(
            modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center
        ) {
            // Taille tirée de la case, 72 sp au plus : la taille fixe débordait des petites cases
            // (8 propositions, alphabet russe sans image de lettre).
            val fitted = with(androidx.compose.ui.platform.LocalDensity.current) { (minOf(maxWidth, maxHeight) * 0.6f).toSp() }
            Text(
                text = display.text, fontSize = if (fitted.value < 72f) fitted else 72.sp,
                fontWeight = FontWeight.ExtraBold, color = display.color, maxLines = 1
            )
        }
        is QuizDisplay.IconImage -> androidx.compose.foundation.Image(
            painter = androidx.compose.ui.res.painterResource(display.res),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(0.82f)
        )
        is QuizDisplay.ColorTile -> ColorBlobToy(
            color = display.color, seed = seed,
            pressed = pressed, poke = poke, modifier = Modifier.fillMaxSize(0.80f)
        )
        is QuizDisplay.ShapeIcon -> ShapeToy(
            kind = display.kind, color = display.color,
            pressed = pressed, poke = poke, modifier = Modifier.fillMaxSize(0.76f)
        )
        is QuizDisplay.Content -> ContentVisual(
            item = display.item, modifier = Modifier.fillMaxSize(), emojiSize = 64,
            photoScale = androidx.compose.ui.layout.ContentScale.Crop
        )
        is QuizDisplay.IconRow -> DigitRow(display.res)
        is QuizDisplay.Flag -> FlagView(display.code, modifier = Modifier.fillMaxSize(0.88f))
        is QuizDisplay.AssetImage -> {
            val context = LocalContext.current
            val bmp = remember(display.path) {
                try { context.assets.open(display.path).use { android.graphics.BitmapFactory.decodeStream(it) }?.asImageBitmap() } catch (_: Exception) { null }
            }
            if (bmp != null) androidx.compose.foundation.Image(bitmap = bmp, contentDescription = null, modifier = Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        }
    }
}

/**
 * Nombre à plusieurs chiffres (10) avec les chiffres générés : chaque image est rognée à son contour visible
 * (les PNG ont de larges marges transparentes), les chiffres sont accolés, à la MÊME hauteur qu'un chiffre seul ;
 * on ne réduit que si l'ensemble ne tient pas dans la case avec une petite marge.
 */
@Composable
private fun DigitRow(res: List<Int>) {
    val context = LocalContext.current
    val digits = remember(res) {
        res.map { id ->
            val bmp = android.graphics.BitmapFactory.decodeResource(context.resources, id)
            var x0 = bmp.width; var y0 = bmp.height; var x1 = 0; var y1 = 0
            val px = IntArray(bmp.width * bmp.height); bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
            for (y in 0 until bmp.height) for (x in 0 until bmp.width) if ((px[y * bmp.width + x] ushr 24) > 24) {
                if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y
            }
            Triple(bmp.asImageBitmap(), androidx.compose.ui.unit.IntOffset(x0, y0), androidx.compose.ui.unit.IntSize(x1 - x0 + 1, y1 - y0 + 1))
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        val (img0, _, sz0) = digits.first()
        // hauteur visible d'un chiffre seul affiché à 82 % de la case (comme les autres réponses)
        val single = size.minDimension * 0.82f
        var h = single * sz0.height / img0.height
        val gap = h * 0.04f
        var totalW = digits.sumOf { (_, _, s) -> (s.width * h / s.height).toDouble() }.toFloat() + gap * (digits.size - 1)
        val maxW = size.width * 0.9f
        if (totalW > maxW) { val k = maxW / totalW; h *= k; totalW = maxW }
        var x = (size.width - totalW) / 2f
        val y = (size.height - h) / 2f
        for ((img, off, s) in digits) {
            val w = s.width * h / s.height
            drawImage(img, srcOffset = off, srcSize = s,
                dstOffset = androidx.compose.ui.unit.IntOffset(x.toInt(), y.toInt()),
                dstSize = androidx.compose.ui.unit.IntSize(w.toInt(), h.toInt()))
            x += w + gap
        }
    }
}

/** Dessin vectoriel des formes du quiz. */
@Composable
fun ShapeView(kind: ShapeKind, color: Color, backgroundColor: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.minDimension
        val c = center
        when (kind) {
            ShapeKind.CIRCLE -> drawCircle(color, w * 0.42f, c)
            ShapeKind.SQUARE -> drawRect(
                color,
                topLeft = Offset(c.x - w * 0.38f, c.y - w * 0.38f),
                size = Size(w * 0.76f, w * 0.76f)
            )
            ShapeKind.TRIANGLE -> {
                val path = Path().apply {
                    moveTo(c.x, c.y - w * 0.42f)
                    lineTo(c.x - w * 0.44f, c.y + w * 0.34f)
                    lineTo(c.x + w * 0.44f, c.y + w * 0.34f)
                    close()
                }
                drawPath(path, color)
            }
            ShapeKind.STAR -> {
                val path = Path()
                for (k in 0 until 10) {
                    val r = if (k % 2 == 0) w * 0.45f else w * 0.19f
                    val angle = -Math.PI / 2 + k * Math.PI / 5
                    val x = c.x + (r * cos(angle)).toFloat()
                    val y = c.y + (r * sin(angle)).toFloat()
                    if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                drawPath(path, color)
            }
            ShapeKind.HEART -> {
                val s = w * 0.85f
                val path = Path().apply {
                    moveTo(c.x, c.y + s * 0.36f)
                    cubicTo(c.x - s * 0.62f, c.y - s * 0.08f, c.x - s * 0.32f, c.y - s * 0.55f, c.x, c.y - s * 0.18f)
                    cubicTo(c.x + s * 0.32f, c.y - s * 0.55f, c.x + s * 0.62f, c.y - s * 0.08f, c.x, c.y + s * 0.36f)
                    close()
                }
                drawPath(path, color)
            }
            ShapeKind.MOON -> {
                drawCircle(color, w * 0.42f, c)
                drawCircle(backgroundColor, w * 0.36f, Offset(c.x + w * 0.2f, c.y - w * 0.12f))
            }
            ShapeKind.RECTANGLE -> drawRect(
                color,
                topLeft = Offset(c.x - w * 0.44f, c.y - w * 0.27f),
                size = Size(w * 0.88f, w * 0.54f)
            )
            ShapeKind.HEXAGON -> {
                val path = Path()
                for (k in 0 until 6) {
                    val angle = -Math.PI / 2 + k * Math.PI / 3
                    val x = c.x + (w * 0.43f * cos(angle)).toFloat()
                    val y = c.y + (w * 0.43f * sin(angle)).toFloat()
                    if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                drawPath(path, color)
            }
            ShapeKind.OVAL -> drawOval(
                color,
                topLeft = Offset(c.x - w * 0.44f, c.y - w * 0.27f),
                size = Size(w * 0.88f, w * 0.54f)
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Confettis + écran de notation
// ---------------------------------------------------------------------------

private data class ConfettiParticle(val emoji: String, val vx: Float, val vy: Float, val size: Int)

@Composable
fun ConfettiBurst(trigger: Int, modifier: Modifier = Modifier) {
    if (trigger == 0) return
    val particles = remember(trigger) {
        List(16) {
            val angle = Random.nextDouble(0.0, 2 * Math.PI)
            val speed = Random.nextDouble(0.5, 1.0)
            ConfettiParticle(
                emoji = listOf("🎉", "⭐", "✨", "💛", "💙", "💚").random(),
                vx = (cos(angle) * speed).toFloat(),
                vy = (sin(angle) * speed - 0.7).toFloat(),
                size = Random.nextInt(18, 34)
            )
        }
    }
    val progress = remember(trigger) { Animatable(0f) }
    LaunchedEffect(trigger) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(durationMillis = 1000, easing = LinearEasing))
    }
    if (progress.value < 1f) {
        Box(modifier = modifier) {
            particles.forEach { p ->
                val t = progress.value
                val x = p.vx * t * 320
                val y = p.vy * t * 320 + 380 * t * t
                Text(
                    text = p.emoji, fontSize = p.size.sp,
                    modifier = Modifier.offset(x.dp, y.dp).alpha(1f - t * t)
                )
            }
        }
    }
}

/** Étoiles de fin de série (1 à 3) selon la part du score maximal obtenue : langage universel, rien à traduire. */
private fun starsFor(score: Int, maxScore: Int): Int {
    val ratio = if (maxScore <= 0) 0f else score.toFloat() / maxScore
    return when {
        ratio >= 0.90f -> 3
        ratio >= 0.60f -> 2
        else -> 1
    }
}

/**
 * Fin de série : étoiles dessinées, carte du score, gros bouton Rejouer pleine largeur.
 * Le voile absorbe les touchers (on ne relance QUE par le bouton) et le bouton retour reste accessible.
 */
@Composable
private fun SessionEndOverlay(score: Int, maxScore: Int, onRestart: () -> Unit, onBack: () -> Unit) {
    val stars = remember(score, maxScore) { starsFor(score, maxScore) }
    val scale = remember { Animatable(0f) }
    var burst by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
        repeat(3) { burst++; delay(700) }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x99000000))
            .clickableNoRipple { },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
        ) {
            // étoiles : même tracé vectoriel que la forme « étoile » du quiz, celle du milieu un peu plus grande
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier.graphicsLayer {
                    scaleX = scale.value; scaleY = scale.value
                    rotationZ = (1f - scale.value) * -20f
                }
            ) {
                for (k in 0 until 3) {
                    ShapeView(
                        kind = ShapeKind.STAR,
                        color = if (k < stars) Color(0xFFFFC93D) else Color(0x59FFFFFF),
                        backgroundColor = Color.Transparent,
                        modifier = Modifier.size(if (k == 1) 104.dp else 84.dp)
                    )
                }
            }
            // carte du score
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .padding(top = 16.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.White)
                    .padding(horizontal = 36.dp, vertical = 12.dp)
            ) {
                Text(
                    text = stringResource(R.string.score_label), fontSize = 16.sp,
                    fontWeight = FontWeight.Bold, color = InkColor.copy(alpha = 0.7f), maxLines = 1
                )
                Text(
                    text = "$score / $maxScore", fontSize = 34.sp,
                    fontWeight = FontWeight.ExtraBold, color = InkColor, maxLines = 1
                )
            }
            // gros bouton Rejouer, pleine largeur
            Box(
                modifier = Modifier
                    .padding(top = 24.dp)
                    .fillMaxWidth()
                    .height(64.dp)
                    .clip(RoundedCornerShape(32.dp))
                    .background(Color(0xFF43A047))
                    .clickable { onRestart() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.replay), fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 1
                )
            }
        }
        ConfettiBurst(trigger = burst, modifier = Modifier.align(Alignment.Center))
        // même place que le bouton retour de l'écran, qui se trouve sous le voile
        BackButton(onBack = onBack, modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp))
    }
}
