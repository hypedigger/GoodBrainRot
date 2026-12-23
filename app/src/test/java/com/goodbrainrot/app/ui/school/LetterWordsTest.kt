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

    /** Toutes les lettres ne donnent pas la vie, mais presque ; la liste de celles qui restent est voulue. */
    @Test
    fun almost_every_letter_comes_alive_in_every_language() {
        val none = mapOf("en" to "QV", "fr" to "WX", "it" to "", "es" to "QUWX", "ru" to "ЙШЭЮ")
        for (l in langs) {
            val missing = Alphabets.forLanguage(l).filter { letter -> Alive.of(l, letter) { name(it, l) }.isEmpty() }
            assertEquals(l, none[l], missing.joinToString(""))
            for (letter in Alphabets.forLanguage(l)) for (b in Alive.of(l, letter) { name(it, l) }) assertTrue("$l $letter ${b.key}", LetterWords.indexIn(name(b.key, l), letter) >= 0)
        }
        assertEquals(listOf("snake"), Alive.of("fr", "S") { name(it, "fr") }.map { it.key })
        assertEquals(listOf("snake"), Alive.of("ru", "З") { name(it, "ru") }.map { it.key })
        for (b in Alive.ALL) if (b.art.isNotEmpty()) assertTrue(b.art, File(main, "res/drawable-nodpi/${b.art}.webp").exists())
    }

    @Test
    fun the_outline_goes_once_around_the_shape() {
        // un disque et une petite tache à ignorer
        val (x, y) = Contours.trace(120) { a, b -> (a - 60) * (a - 60) + (b - 60) * (b - 60) < 40 * 40 || a in 2..6 && b in 2..6 }!!
        assertEquals(Contours.POINTS, x.size)
        for (i in x.indices) assertEquals(40f / 120f, kotlin.math.hypot(x[i], y[i]), 0.03f)
        var turn = 0.0
        for (i in x.indices) { val j = (i + 1) % x.size; turn += kotlin.math.atan2((x[i] * y[j] - y[i] * x[j]).toDouble(), (x[i] * x[j] + y[i] * y[j]).toDouble()) }
        assertEquals(2 * Math.PI, kotlin.math.abs(turn), 0.2)
    }

    @Test
    fun the_snake_starts_on_the_letter_and_leaves_by_the_right() {
        val s = Glyphs.of("S")!!.strokes[0]
        val c = Crawl(s.x, s.y, 330f)
        for (i in 0 until c.size step 10) { assertEquals(s.x[i], c.at(i, 0f).x, 0.6f); assertEquals(s.y[i], c.at(i, 0f).y, 0.6f) }
        for (i in 0 until c.size) assertTrue(c.at(i, c.total).x > s.x.max() + 20f)
        // le corps ne s'étire pas en route
        for (k in 0..20) for (i in 1 until c.size) assertTrue((c.at(i, c.total * k / 20f) - c.at(i - 1, c.total * k / 20f)).getDistance() < 3.2f)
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
