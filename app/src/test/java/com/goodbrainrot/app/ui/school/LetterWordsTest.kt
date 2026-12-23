package com.goodbrainrot.app.ui.school

import com.goodbrainrot.app.data.Alphabets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Les mots des lettres existent (photo ET nom), contiennent bien leur lettre, et s'écrivent avec l'alphabet de la langue. */
class LetterWordsTest {
    private val langs = listOf("en", "fr", "it", "es", "ru")
    private val main = File("src/main").takeIf { it.exists() } ?: File("app/src/main")

    /** clé -> nom dans chaque langue, lus comme le fait ContentRepository (sans Android : une lecture à la main suffit). */
    private val names: Map<String, Map<String, String>> by lazy {
        val strings = langs.associateWith { l ->
            File(main, if (l == "en") "res/values" else "res/values-$l").listFiles()!!.filter { it.name.startsWith("strings") }
                .flatMap { f -> Regex("<string name=\"(\\w+)\"[^>]*>(.*?)</string>").findAll(f.readText()).map { it.groupValues[1] to it.groupValues[2].replace("\\'", "'") } }.toMap()
        }
        val out = HashMap<String, Map<String, String>>()
        for (cat in listOf("animals", "vehicles", "flowers")) {
            val photos = File(main, "assets/$cat").list()!!.map { it.substringBeforeLast('.') }.toSet()
            for (o in Regex("\"key\"\\s*:").split(File(main, "assets/content/$cat.json").readText()).drop(1)) {
                val key = Regex("^\\s*\"([^\"]+)\"").find(o)!!.groupValues[1]
                if (key !in photos || key in out) continue
                val nameKey = Regex("\"nameKey\"\\s*:\\s*\"([^\"]+)\"").find(o)?.groupValues?.get(1)
                out[key] = langs.associateWith { l -> Regex("\"$l\"\\s*:\\s*\"([^\"]+)\"").find(o)?.groupValues?.get(1) ?: strings[l]!![nameKey] ?: "" }
            }
        }
        out
    }

    private fun name(key: String, lang: String): String {
        assertNotNull("$key n'a pas de photo", names[key])
        return names[key]!![lang]!!.also { assertTrue("$key n'a pas de nom en $lang", it.isNotEmpty()) }
    }

    @Test
    fun each_word_contains_its_letter() {
        for (l in langs) for ((letter, keys) in LetterWords.keys(l)) {
            assertTrue("$l $letter", letter in Alphabets.forLanguage(l))
            for (k in keys) assertTrue("$l $letter $k = ${name(k, l)}", LetterWords.indexIn(name(k, l), letter) >= 0)
        }
    }

    @Test
    fun the_sound_game_has_enough_different_sounds() {
        for (l in langs) {
            val heard = LetterWords.keys(l).filter { (letter, keys) -> LetterWords.heard(l, letter) && keys.any { LetterWords.indexIn(name(it, l), letter) == 0 } }.keys
            assertTrue("$l ${heard.size}", heard.size >= 14)
            // six réponses pour les grands : il reste toujours cinq lettres qui se distinguent à l'oreille
            for (t in heard) {
                val others = heard.filter { it != t && !LetterWords.sameSound(l, it, t) }
                assertTrue("$l $t", others.size >= 5)
            }
        }
    }

    @Test
    fun words_to_spell_use_known_letters_and_get_longer() {
        for (l in langs) {
            val words = LetterWords.spellKeys(l).map { name(it, l) }
            assertEquals("$l en double", words.size, words.distinct().size)
            assertTrue("$l ${words.size}", words.size >= 22)
            for (w in words) {
                assertTrue("$l $w", w.length in 3..6)
                assertTrue("$l $w", w.all { "${it.uppercaseChar()}" in Alphabets.forLanguage(l) })     // ni accent, ni signe dur ou mou
            }
            assertTrue(l, words.take(8).all { it.length <= 4 })
        }
    }
}
