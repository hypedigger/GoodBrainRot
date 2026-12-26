package com.goodbrainrot.app.ui

import android.content.Context
import android.media.AudioManager
import androidx.compose.ui.graphics.Color
import com.goodbrainrot.app.QuizType
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.AgeRules
import com.goodbrainrot.app.data.Alphabets
import com.goodbrainrot.app.data.Animal
import com.goodbrainrot.app.data.AnimalSoundPlayer
import com.goodbrainrot.app.data.Animals
import com.goodbrainrot.app.data.ContentCategory
import com.goodbrainrot.app.data.ContentItem
import com.goodbrainrot.app.data.ContentRepository
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.QuizRules
import com.goodbrainrot.app.data.Stats
import com.goodbrainrot.app.data.animalsWithSound
import com.goodbrainrot.app.ui.theme.DeepRainbow

// ===========================================================================
// Le contenu des quiz : items, questions, consignes. Aucun dessin ici (voir QuizScreen).
// ===========================================================================

enum class ShapeKind { CIRCLE, SQUARE, TRIANGLE, STAR, HEART, MOON, RECTANGLE, HEXAGON, OVAL }

internal sealed class QuizDisplay {
    data class AnimalImage(val animal: Animal) : QuizDisplay()
    data class BigText(val text: String, val color: Color) : QuizDisplay()
    data class IconImage(val res: Int) : QuizDisplay()   // lettre/chiffre en image IA
    data class IconRow(val res: List<Int>) : QuizDisplay()   // nombre à plusieurs chiffres (images IA côte à côte)
    data class ColorTile(val color: Color) : QuizDisplay()
    data class ShapeIcon(val kind: ShapeKind) : QuizDisplay()
    data class Content(val item: ContentItem) : QuizDisplay()
    data class Flag(val code: String) : QuizDisplay()
    class Drawn(val draw: @androidx.compose.runtime.Composable (androidx.compose.ui.Modifier) -> Unit) : QuizDisplay()   // dessiné par l'activité (lettre tracée, horloge)
    data class AssetImage(val folder: String, val key: String) : QuizDisplay()   // image d'assets (métiers)
}

private fun drawableId(context: Context, name: String): Int =
    context.resources.getIdentifier(name, "drawable", context.packageName)

private fun numberDisplay(context: Context, n: Int): QuizDisplay {
    // nombres à plusieurs chiffres (10) : on juxtapose les chiffres générés, jamais la police de l'appli
    val digits = "$n".map { drawableId(context, "num_$it") }
    return when {
        digits.size == 1 && digits[0] != 0 -> QuizDisplay.IconImage(digits[0])
        digits.isNotEmpty() && digits.all { it != 0 } -> QuizDisplay.IconRow(digits)
        else -> QuizDisplay.BigText("$n", DeepRainbow[n % DeepRainbow.size])
    }
}

private fun letterDisplay(context: Context, letter: String, index: Int): QuizDisplay {
    val res = if (letter.length == 1 && letter[0] in 'A'..'Z') drawableId(context, "let_" + letter.lowercase()) else 0
    return if (res != 0) QuizDisplay.IconImage(res) else QuizDisplay.BigText(letter, DeepRainbow[index % DeepRainbow.size])
}

/** Une réponse possible ; [spoken] est dit tel quel (un enregistrement existe pour chacun, voir scripts/make_voice_list.py). */
internal data class QuizItem(
    val id: String,
    val spoken: String,
    val display: QuizDisplay,
    val animal: Animal? = null
) {
    /** Une photo d'animal, quel que soit le jeu qui la montre. */
    val isAnimal: Boolean get() = animal != null || (display as? QuizDisplay.Content)?.item?.folder == ContentCategory.ANIMAL.folder
    /** L'animal lui-même, s'il est de ceux qui peuvent avoir un cri. */
    val beast: Animal? get() = animal ?: if (isAnimal) Animals.byKey(id) else null
}

internal data class QuizRound(
    val target: QuizItem,
    val choices: List<QuizItem>,
    val count: CountSubject? = null,        // « Compte » : l'objet répété
    val countPhraseRes: Int = 0,            // « Compte » : consigne complète, déjà accordée au sujet
    val babyNameRes: Int = 0                // « Maman et bébé » : nom du petit
)

internal val QUIZ_COLOR_ITEMS = listOf(
    Triple("red", R.string.color_red, Color(0xFFE53935)),
    Triple("blue", R.string.color_blue, Color(0xFF1E88E5)),
    Triple("yellow", R.string.color_yellow, Color(0xFFFDD835)),
    Triple("green", R.string.color_green, Color(0xFF43A047)),
    Triple("orange", R.string.color_orange, Color(0xFFFB8C00)),
    Triple("purple", R.string.color_purple, Color(0xFF8E24AA)),
    Triple("pink", R.string.color_pink, Color(0xFFEC407A)),
    Triple("brown", R.string.color_brown, Color(0xFF6D4C41))
)

internal val QUIZ_SHAPE_ITEMS = listOf(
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
 * Sujets « comptables » : l'image répétée + ses consignes. Chaque consigne est une phrase ENTIÈRE par sujet
 * (« Combien de pommes ? », « Compte les étoiles ») : pluriel, genre, élision et cas (russe) sont ainsi justes
 * dans les 5 langues. Les objets n'ont pas de visage (seuls les animaux en ont un).
 */
internal class CountSubject(val iconRes: Int, val phrases: List<Int>)

internal val COUNT_SUBJECTS = listOf(
    CountSubject(R.drawable.ic_chick, listOf(R.string.count_how_many_chicks, R.string.count_the_chicks)),
    CountSubject(R.drawable.ic_rabbit, listOf(R.string.count_how_many_rabbits, R.string.count_the_rabbits)),
    CountSubject(R.drawable.ic_cat, listOf(R.string.count_how_many_cats, R.string.count_the_cats)),
    CountSubject(R.drawable.ic_dog, listOf(R.string.count_how_many_dogs, R.string.count_the_dogs)),
    CountSubject(R.drawable.ic_dolphin, listOf(R.string.count_how_many_dolphins, R.string.count_the_dolphins)),
    CountSubject(R.drawable.ic_car, listOf(R.string.count_how_many_cars, R.string.count_the_cars)),
    CountSubject(R.drawable.ic_bus, listOf(R.string.count_how_many_buses, R.string.count_the_buses)),
    CountSubject(R.drawable.ic_rocket, listOf(R.string.count_how_many_rockets, R.string.count_the_rockets)),
    CountSubject(R.drawable.quiz_star, listOf(R.string.count_how_many_stars, R.string.count_the_stars)),
    CountSubject(R.drawable.quiz_apple, listOf(R.string.count_how_many_apples, R.string.count_the_apples))
)

/** Petits des paires maman/bébé : key d'animal -> nom localisé du bébé. */
internal val BABY_NAME_RES: Map<String, Int> = mapOf(
    "cat" to R.string.baby_cat, "dog" to R.string.baby_dog, "hen" to R.string.baby_hen,
    "cow" to R.string.baby_cow, "horse" to R.string.baby_horse, "sheep" to R.string.baby_sheep,
    "duck" to R.string.baby_duck, "frog" to R.string.baby_frog, "pig" to R.string.baby_pig,
    "goat" to R.string.baby_goat, "bear" to R.string.baby_bear, "elephant" to R.string.baby_elephant
)

internal fun buildPool(context: Context, type: QuizType): List<QuizItem> =
    when (type) {
        QuizType.ANIMAL, QuizType.MAMA -> Animals.ALL.map { animal ->
            QuizItem(animal.key, context.getString(animal.nameRes), QuizDisplay.AnimalImage(animal), animal)
        }
        QuizType.SOUND -> {
            val withSound = animalsWithSound(context)
            Animals.ALL.filter { it.key in withSound }.map { animal ->
                QuizItem(animal.key, context.getString(animal.nameRes), QuizDisplay.AnimalImage(animal), animal)
            }
        }
        QuizType.NUMBER -> (0..9).map { n -> QuizItem("n$n", "$n", numberDisplay(context, n)) }
        QuizType.COUNT -> (1..10).map { n -> QuizItem("c$n", "$n", numberDisplay(context, n)) }
        QuizType.LETTER -> Alphabets.forLanguage(Tts.currentLocale().language).mapIndexed { index, letter ->
            QuizItem("l$letter", letter, letterDisplay(context, letter, index))
        }
        QuizType.COLOR -> QUIZ_COLOR_ITEMS.map { (key, nameRes, color) ->
            QuizItem("col_$key", context.getString(nameRes), QuizDisplay.ColorTile(color))
        }
        QuizType.SHAPE -> QUIZ_SHAPE_ITEMS.map { (kind, nameRes) ->
            QuizItem("sh_$kind", context.getString(nameRes), QuizDisplay.ShapeIcon(kind))
        }
        QuizType.IMG_ANIMAL, QuizType.IMG_VEHICLE, QuizType.IMG_DINO, QuizType.IMG_FLOWER, QuizType.IMG_TREE, QuizType.IMG_MIXED -> {
            val categories = when (type) {
                QuizType.IMG_ANIMAL -> listOf(ContentCategory.ANIMAL)
                QuizType.IMG_VEHICLE -> listOf(ContentCategory.VEHICLE)
                QuizType.IMG_DINO -> listOf(ContentCategory.DINO)
                QuizType.IMG_FLOWER -> listOf(ContentCategory.FLOWER)
                QuizType.IMG_TREE -> listOf(ContentCategory.TREE)
                else -> listOf(ContentCategory.ANIMAL, ContentCategory.VEHICLE, ContentCategory.DINO, ContentCategory.FLOWER, ContentCategory.TREE)
            }
            // Trié du plus classique au plus exotique (fenêtre gérée à l'appel)
            ContentRepository.rankedGuessPool(context, categories).map { item ->
                QuizItem(item.key, item.displayName(context), QuizDisplay.Content(item))
            }
        }
        QuizType.FLAG -> loadFlagPool(context).map { (code, name) -> QuizItem("fl_$code", name, QuizDisplay.Flag(code)) }
        QuizType.JOB -> JOBS.map { (key, nameRes) -> QuizItem("job_$key", context.getString(nameRes), QuizDisplay.AssetImage("jobs", key)) }
        QuizType.INSTRUMENT -> EAR_INSTRUMENTS.map { QuizItem("in_${it.key}", context.getString(it.nameRes), QuizDisplay.IconImage(it.iconRes)) }
    }

/** Propositions par palier (1 Facile, 2 Moyen, 3 Difficile) ; les drapeaux vont jusqu'à 3 colonnes × 5 lignes. */
internal val QUIZ_TIER_CHOICES = listOf(4, 6, 8)
private val FLAG_TIER_CHOICES = listOf(4, 9, 15)
internal fun quizTierOf(choices: Int): Int = when { choices <= 4 -> 1; choices <= 6 -> 2; else -> 3 }

/** Réponses proposées : palier choisi dans les options, ou (mode auto) selon l'âge et le niveau du profil ([AgeRules]). */
internal fun choicesFor(type: QuizType): Int =
    if (Settings.quizAutoDifficulty.value) {
        val p = Profiles.current()
        AgeRules.answers(p.age, type, Profiles.level(p.xp))
    } else (if (type == QuizType.FLAG) FLAG_TIER_CHOICES else QUIZ_TIER_CHOICES)[quizTierOf(Settings.quizChoices.intValue) - 1]

/** Catégorie utilisée pour les stats / la maîtrise. */
internal fun categoryKey(type: QuizType): String = when (type) {
    QuizType.IMG_ANIMAL -> "animals"
    QuizType.IMG_VEHICLE -> "vehicles"
    QuizType.IMG_DINO -> "dinos"
    QuizType.IMG_FLOWER -> "flowers"
    QuizType.IMG_TREE -> "trees"
    QuizType.IMG_MIXED -> "mixed"
    else -> type.name.lowercase()
}

/**
 * Compose une question. [pool] : tout le contenu, du plus familier au plus rare ; [window] : combien de ces items le
 * quiz met en jeu pour l'instant.
 */
internal fun buildRound(
    type: QuizType,
    pool: List<QuizItem>,
    window: Int,
    choiceCount: Int,
    usedIds: Set<String>,
    catKey: String,
    focus: Set<String> = emptySet(),   // mode révision : cibles prises parmi ces items
    mamaKeys: List<String> = emptyList(),   // « Maman et bébé » : paires dont la photo du bébé existe
    previousId: String? = null,   // cible de la question précédente : jamais deux fois de suite
    known: List<QuizItem> = emptyList()   // ce qui a sa médaille : plus demandé, seulement mauvaise réponse s'il en manque
): QuizRound {
    val near = pool.take(window)

    // Cible jamais répétée dans la série, pondérée par la répétition espacée (boîtes de Leitner) : un item mal
    // maîtrisé (boîte basse) a beaucoup plus de chances de ressortir qu'un item déjà acquis (boîte haute).
    // Le pool n'est jamais vide ici (QuizScreen quitte avant quand le contenu manque).
    fun pickTarget(): QuizItem {
        val base = if (focus.isEmpty()) near else near.filter { it.id in focus }.ifEmpty { near }
        val candidates = base.filter { it.id !in usedIds }
            .ifEmpty { base.filter { it.id != previousId } }   // petit pool épuisé : au moins pas la même qu'à l'instant
            .ifEmpty { base }
        val weights = candidates.map { (Stats.MAX_BOX + 1 - Stats.box(catKey, it.id)).coerceAtLeast(1) }
        var r = (0 until weights.sum()).random()
        for (i in candidates.indices) {
            r -= weights[i]
            if (r < 0) return candidates[i]
        }
        return candidates.last()
    }

    fun choices(target: QuizItem): List<QuizItem> {
        val byId = (pool + known).associateBy { it.id }
        val others = QuizRules.distractors(
            type, target.id, near = near.map { it.id }, far = pool.drop(window).map { it.id } + known.map { it.id },
            count = choiceCount - 1, met = Stats.metKeys(catKey), band = Profiles.current().age
        )
        return (others.mapNotNull { byId[it] } + target).shuffled()
    }

    return when (type) {
        QuizType.COUNT -> {
            val target = pickTarget()
            val subject = COUNT_SUBJECTS.random()
            QuizRound(target, choices(target), count = subject, countPhraseRes = subject.phrases.random())
        }
        QuizType.MAMA -> {
            // Seulement les mamans réellement présentes dans le pool ; à défaut, une cible quelconque.
            val playable = mamaKeys.filter { key -> near.any { it.id == key } }
            val fresh = playable.filter { it !in usedIds }
                .ifEmpty { playable.filter { it != previousId } }
                .ifEmpty { playable }
            val targetKey = fresh.randomOrNull()
            val target = near.firstOrNull { it.id == targetKey } ?: pickTarget()
            QuizRound(target, choices(target), babyNameRes = BABY_NAME_RES[target.id] ?: 0)
        }
        else -> pickTarget().let { QuizRound(it, choices(it)) }
    }
}

/** Quiz dont la question est un SON (cri, instrument) ou un mot qu'on ne peut pas montrer sans donner la réponse. */
internal fun asksByEar(type: QuizType) =
    type == QuizType.SOUND || type == QuizType.INSTRUMENT || type == QuizType.LETTER || type == QuizType.NUMBER

/** Le son du téléphone est-il audible pour ce quiz ? Sinon, la question doit se VOIR. */
internal fun quizAudible(context: Context, type: QuizType): Boolean {
    if (SoundEngine.muted) return false
    if (type != QuizType.SOUND && type != QuizType.INSTRUMENT && !Tts.canSpeak.value) return false
    val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return true
    return am.getStreamVolume(AudioManager.STREAM_MUSIC) > 0
}

/** La question en toutes lettres : pour les parents, et pour les enfants qui commencent à lire. */
internal fun questionText(context: Context, type: QuizType, round: QuizRound, audible: Boolean): String {
    val name = round.target.spoken
    return when (type) {
        // en minuscule : l'enfant qui la lit doit encore retrouver la majuscule
        QuizType.LETTER -> context.getString(R.string.quiz_find_letter, name.lowercase(Tts.currentLocale()))
        // en toutes lettres : « sept », pas « 7 » (ce serait la réponse)
        QuizType.NUMBER -> context.getString(
            R.string.quiz_find_number, context.resources.getStringArray(R.array.quiz_number_words)[name.toIntOrNull() ?: 0]
        )
        QuizType.SOUND -> if (audible) context.getString(R.string.quiz_whose_sound) else name
        QuizType.INSTRUMENT -> if (audible) context.getString(R.string.quiz_which_instrument) else name
        QuizType.COUNT -> if (round.countPhraseRes != 0) context.getString(round.countPhraseRes) else name
        QuizType.MAMA -> mamaPrompt(context, round)
        else -> name
    }
}

/** Consigne « Maman et bébé » : phrase avec le nom du petit, ou consigne générique s'il n'en a pas. */
private fun mamaPrompt(context: Context, round: QuizRound): String =
    if (round.babyNameRes != 0) context.getString(R.string.find_mama_named, context.getString(round.babyNameRes))
    else context.getString(R.string.find_mama)

/** Pose la question à voix haute (ou en musique). */
internal fun askQuestion(context: Context, type: QuizType, round: QuizRound) {
    AnimalSoundPlayer.stop(); EarInstrumentPlayer.stop()
    when (type) {
        QuizType.SOUND -> round.target.animal?.let {
            AnimalSoundPlayer.play(context, it, sayNameAfter = false, speakIfMissing = false)
        }
        // instrument à l'oreille : on joue une petite phrase, sans dire le nom (c'est la réponse)
        QuizType.INSTRUMENT -> { Tts.stop(); EarInstrumentPlayer.play(context, round.target.id.removePrefix("in_")) }
        QuizType.COUNT -> if (round.countPhraseRes != 0) Tts.speak(context.getString(round.countPhraseRes))
        QuizType.MAMA -> Tts.speak(mamaPrompt(context, round))
        QuizType.LETTER, QuizType.NUMBER, QuizType.COLOR -> Tts.speakIn(round.target.spoken, Tts.Voice.ASK)
        else -> Tts.speak(round.target.spoken)
    }
}

/** Dit le nom d'une réponse ; coupe d'abord le cri ou la phrase musicale en cours. */
internal fun sayItem(item: QuizItem) {
    AnimalSoundPlayer.stop(); EarInstrumentPlayer.stop()
    if (item.display is QuizDisplay.ColorTile || item.id.length == 2 && item.id[0] in "ln") Tts.speakIn(item.spoken, Tts.Voice.CARD) else Tts.speak(item.spoken)
}
