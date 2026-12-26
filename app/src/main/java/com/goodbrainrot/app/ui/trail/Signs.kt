package com.goodbrainrot.app.ui.trail

import com.goodbrainrot.app.ui.school.LetterWords

// ===========================================================================
// Les signes de la piste : quelles lettres et quels chiffres montrer à quel palier, qui ressemble à qui, et les prénoms des étiquettes.
// Du calcul pur, vérifié par TrailTest dans les cinq langues.
// ===========================================================================
internal object Signs {
    val LANGS = listOf("fr", "en", "it", "es", "ru")
    /** Un prénom court par lettre, sans accent, dont on entend bien le début ; la lettre d'un suspect vient toujours d'ici. */
    private val NAMES = mapOf(
        "fr" to "Achille Basile Colin Diego Edgar Fanny Gaston Iris Jules Kali Lola Mila Nino Oscar Paco Rosa Sacha Tom Ulysse Victor Zita",
        "en" to "Archie Bella Cody Daisy Eddie Finn Gus Harry Izzy Jack Kit Lily Max Nina Oscar Poppy Ruby Sam Toby Vic Wendy Ziggy",
        "it" to "Anna Bruno Carlo Dino Elio Furio Gaia Ida Lucio Mina Nino Otto Pippo Rita Sara Tino Ugo Vito Zeno",
        "es" to "Ana Bruno Coco Dora Elsa Fito Gala Iris Julia Kiko Lola Mila Nico Olga Paco Rosa Sara Tito Vera Zoe",
        "ru" to "Аня Боря Вова Гоша Даша Ева Женя Зоя Ирина Коля Лида Миша Нина Оля Паша Рита Соня Тима Уля Федя Эмма Юля Яша"
    )
    /** Le premier palier : des lettres franches, qu'on apprend tôt. */
    private val EASY = mapOf("fr" to "ABISTLMO", "en" to "ABISTLMO", "it" to "ABISTLMO", "es" to "ABISTLMO", "ru" to "АБМСТЛОУ")
    /** Celles qui se ressemblent à l'œil, une famille par mot. */
    private val TWINS = "OQCGD0 EFЕЁ MNWИЙМНШЩ VAYЛАДУ PRBРЯВЬ SZ25 IJLTТГ1 UVЦ KXЖКХ BDPR ЗВЭ38Б ГТ ШЩЦ ЕЁЭ 17 69 25 38 bdpqg nmuh il1 ae бв ил шщ пнл".split(' ')
    private val pools = HashMap<String, List<String>>()

    fun lang(l: String) = if (l in NAMES) l else "en"
    fun name(lang: String, letter: String): String = NAMES.getValue(lang(lang)).split(' ').first { it.startsWith(letter) }
    fun letters(lang: String, level: Int): List<String> = synchronized(pools) { pools.getOrPut("$lang$level") { val all = NAMES.getValue(lang(lang)).split(' ').map { it.substring(0, 1) }; if (level <= 1) all.filter { it[0] in EASY.getValue(lang(lang)) } else all } }
    /** Deux signes qu'un enfant de cinq ans confond à l'œil. */
    fun alike(a: String, b: String): Boolean = a == b || TWINS.any { a[0] in it && b[0] in it }
    /** Deux signes à ne jamais mettre côte à côte à ce palier. */
    fun clash(lang: String, a: String, b: String, level: Int): Boolean = if (level >= 4) a == b else alike(a, b) || LetterWords.sameSound(lang, a, b)
    fun small(letter: String): String = letter.lowercase()
    /** Le plus grand chiffre d'une roue, le plus grand nombre à compter. */
    fun digitTop(level: Int) = if (level <= 1) 5 else 9
    fun countTop(level: Int) = when { level <= 1 -> 5; level == 2 -> 10; else -> 20 }
}
