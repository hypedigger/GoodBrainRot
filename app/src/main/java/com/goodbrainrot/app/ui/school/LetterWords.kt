package com.goodbrainrot.app.ui.school

import android.content.Context
import com.goodbrainrot.app.data.ContentCategory
import com.goodbrainrot.app.data.ContentRepository
import com.goodbrainrot.app.ui.QuizDisplay
import com.goodbrainrot.app.ui.QuizItem
import java.text.Normalizer
import java.util.Locale

// ===========================================================================
// Les mots des lettres, choisis à la main langue par langue parmi ceux que l'appli sait déjà montrer ET dire (photos et
// enregistrements des quiz) :
//  - [forLetter] : un mot où l'on ENTEND la lettre au début. Une lettre qui ne commence aucun mot connu en prend un qui la
//    contient (« leXique » : lynx) ; elle est alors mise en couleur dans le mot, mais ne sert pas au jeu des sons ;
//  - [SILENT] : lettres qu'on n'entend pas comme elles s'écrivent au début d'un mot (h de « hibou », о de « овца ») ;
//  - [SPELL] : les premiers mots à écrire, du plus court au plus long, sans accent ni piège.
// LetterWordsTest vérifie tout cela dans les cinq langues.
// ===========================================================================

internal object LetterWords {
    private val LETTERS = mapOf(
        "en" to "A:ant,ambulance B:bear,bus,bee C:cat,cow,car D:dog,duck,dolphin E:elephant F:fox,frog,flamingo G:goat,gorilla,goose H:horse,hen,hedgehog " +
            "I:iguana J:jaguar,jellyfish K:koala,kangaroo L:lion,lizard,llama M:mouse,monkey,mosquito N:newt,nightingale O:octopus,otter,ostrich P:pig,panda,penguin Q:squirrel " +
            "R:rabbit,rocket,rat S:snake,seal,spider T:tiger,turtle,tractor U:duck V:vulture W:wolf,whale X:fox Y:yak Z:zebra",
        "fr" to "A:plane,spider,bee B:boat,bus,whale C:duck,rooster,pig D:dolphin,turkey_bird E:snail F:rocket,ant,flamingo G:gorilla,cricket_insect H:owl,helicopter " +
            "I:iguana J:jaguar K:kangaroo,koala L:lion,rabbit,wolf M:sheep,motorcycle,fly N:water_lily,narwhal O:orca,okapi P:hen,butterfly,panda Q:shark " +
            "R:fox,shark,rat S:monkey,snake,mouse T:tiger,turtle,train U:bus V:cow,bike,car W:wombat,elk X:lynx Y:yak Z:zebra",
        "it" to "A:bee,duck,plane B:whale,boat C:dog,horse,crocodile D:dolphin,camel E:elephant,helicopter F:butterfly,seal,ant G:cat,rooster,owl H:snail " +
            "I:iguana,hippopotamus L:lion,wolf,slug M:cow,pig,motorcycle N:ship,narwhal O:bear,goose P:panda,penguin,sheep Q:shark,eagle R:frog,spider,hedgehog " +
            "S:snake,shark,submarine T:tiger,mouse,train U:bird,nightingale V:fox,wasp Z:zebra,mosquito",
        "es" to "A:plane,bee,spider B:whale,donkey,boat C:horse,rabbit,car D:dolphin,camel E:elephant,hedgehog,starfish F:seal,flamingo G:cat,rooster,gorilla H:hippopotamus,ant " +
            "I:iguana J:giraffe,jaguar K:koala,kiwi_bird L:lion,wolf,parrot M:monkey,butterfly,motorcycle N:otter,narwhal Ñ:spider O:bear,sheep,caterpillar P:dog,duck,panda Q:mosquito " +
            "R:frog,mouse,rat S:snake,toad,grasshopper T:tiger,turtle,train U:magpie V:cow W:wombat Y:yak Z:fox",
        "ru" to "А:bus,shark,stork Б:squirrel,butterfly,beaver В:wolf,camel,bike Г:goose,gorilla,truck Д:dolphin,woodpecker Е:raccoon Ё:hedgehog Ж:giraffe,beetle,toad " +
            "З:zebra,hare,snake И:iguana,turkey_bird Й:seagull К:cat,whale,cow Л:lion,horse,fox М:mouse,bear,car Н:rhinoceros О:octopus,donkey П:rooster,penguin,panda " +
            "Р:lynx,rocket,rose С:elephant,dog,owl Т:tiger,tractor,seal У:duck,snail Ф:flamingo Х:hamster,chameleon Ц:heron Ч:turtle,seagull Ш:chimpanzee Щ:lizard " +
            "Ы:mouse Э:excavator,emu Ю:turkey_bird Я:lizard,jaguar"
    )
    /** Pas entendues, ou pas comme elles s'écrivent : absentes du jeu des sons. */
    private val SILENT = mapOf("en" to "", "fr" to "HUW", "it" to "H", "es" to "HW", "ru" to "О")
    /** Lettres qui font le même son au début d'un mot : jamais proposées ensemble. */
    private val SAME_SOUND = mapOf(
        "en" to listOf("CKQ", "CS", "GJ", "SZ", "EI", "XZ"), "fr" to listOf("CKQ", "CS", "GJ", "SZ", "IY", "VW", "EA"), "it" to listOf("CKQ", "SZ"),
        "es" to listOf("CKQ", "CSZ", "BV", "GJ", "IY", "NÑ", "GW", "UW"), "ru" to listOf("ЕЁЭ", "ИЙЫ", "ШЩЧ", "ЖШ", "УЮ", "АЯ", "СЦЗ", "ФВ", "ТД", "ПБ", "ГК")
    )
    private val SPELL = mapOf(
        "en" to "cat dog pig bus cow hen bee fox ant owl duck lion frog bear goat wolf ship boat crab swan horse tiger zebra panda",
        "fr" to "bus rooster rat goose cat lion bear wolf motorcycle llama cougar tuna cow rabbit dog tiger monkey hen plane crab sheep pig fox duck",
        "it" to "goose bee car bear wolf owl mouse seal frog motorcycle ship llama cat lion tiger train fox spider cow zebra panda boat wasp swan",
        "es" to "bear cat duck cow monkey wolf frog train seal parrot toad motorcycle dog tiger fox rooster zebra sheep donkey bee panda pig car boat",
        "ru" to "whale lion beetle wasp wolf elephant owl goat fox tiger hare crab spider fly toad raccoon cat squirrel zebra shark sheep panda boat bird"
    )

    fun lang(language: String): String = if (language in LETTERS) language else "en"

    /** Photos des mots de chaque lettre (clés des catalogues). */
    fun keys(language: String): Map<String, List<String>> = LETTERS.getValue(lang(language)).split(' ').associate { it.substringBefore(':') to it.substringAfter(':').split(',') }
    fun spellKeys(language: String): List<String> = SPELL.getValue(lang(language)).split(' ')

    /** « É » → « E », mais ё, й et ñ sont des lettres à part entière. */
    fun base(c: Char): Char {
        val up = c.toString().uppercase(Locale.ROOT)[0]
        return if (up in "ЁЙÑ") up else Normalizer.normalize(up.toString(), Normalizer.Form.NFD)[0]
    }
    /** Où se trouve la lettre [letter] dans [word] (-1 : nulle part). */
    fun indexIn(word: String, letter: String): Int = word.indexOfFirst { base(it) == letter[0] }

    fun heard(language: String, letter: String): Boolean = letter[0] !in SILENT.getValue(lang(language))
    fun sameSound(language: String, a: String, b: String): Boolean = SAME_SOUND.getValue(lang(language)).any { a[0] in it && b[0] in it }

    // ---- avec les photos

    private val CATEGORIES = listOf(ContentCategory.ANIMAL, ContentCategory.VEHICLE, ContentCategory.FLOWER)

    fun item(context: Context, key: String): QuizItem? = CATEGORIES.firstNotNullOfOrNull { c -> ContentRepository.items(context, c).firstOrNull { it.key == key && ContentRepository.hasImage(context, it) } }
        ?.let { QuizItem(it.key, it.displayName(context), QuizDisplay.Content(it)) }

    /** Les mots de [letter] ; [atStart] : seulement ceux qui commencent par elle. */
    fun forLetter(context: Context, language: String, letter: String, atStart: Boolean = false): List<QuizItem> =
        keys(language)[letter].orEmpty().mapNotNull { item(context, it) }.filter { indexIn(it.spoken, letter).let { i -> i == 0 || !atStart && i > 0 } }

    fun toSpell(context: Context, language: String): List<QuizItem> = spellKeys(language).mapNotNull { item(context, it) }
}
