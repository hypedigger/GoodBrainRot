package com.goodbrainrot.app.ui.sleuth

import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.ui.popup.StoryJson
import com.goodbrainrot.app.ui.sleuthOpen
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tout ce que « Drôles d'enquêtes » peut dire existe dans notre voix ; le téléphone n'y parle jamais. */
class SleuthVoiceTest {
    private fun root(p: String) = listOf(File(p), File("app/$p"), File("../$p")).first { it.exists() }
    private val folder = root("src/main/assets/voice/fr"); private val talk = French
    private val lines = talk.everything().flatMap(::pieces).toSet()
    // le mot touché : en entier tel qu'il est écrit dans la phrase, et ses syllabes quand il en a plusieurs
    private val bits = talk.everything().flatMap { talk.words.read(it) }.filter { it.word }
    private val words = bits.map { it.text.lowercase() }.toSet()
    private val syllables = bits.filter { it.parts.size > 1 }.flatMap { b -> b.parts.map(::heard) }.toSet()

    @Test fun everySpokenLineHasItsClip() {
        assertTrue(lines.size > 400 && words.size > 200 && syllables.size > 100)
        val index = File(folder, "index.txt").readLines().filter { it.isNotBlank() }; val files = folder.list()!!.filter { it.endsWith(".ogg") }.map { it.removeSuffix(".ogg") }
        assertEquals("index trié", index.sorted(), index); assertEquals("index = fichiers", files.toSet(), index.toSet()); val known = index.toSet()
        val missing = (lines + words + syllables).filter { "s_" + Tts.clipKey(it) !in known }
        assertTrue("sans enregistrement : $missing", missing.isEmpty())
        for (t in lines + words + syllables) assertTrue("clip vide : $t", File(folder, "s_" + Tts.clipKey(t) + ".ogg").length() > 1500)
    }

    /** La liste qui sert à fabriquer les voix (scripts/make_voice_list.py) est celle du jeu. */
    @Test fun theVoiceListIsTheGame() {
        val all = StoryJson(root("scripts/sleuth_voice_lines.json").readText()).read() as Map<*, *>
        val listed = all.values.flatMap { l -> (l as List<*>).map { Tts.clipKey(it as String) } }.toSet()
        assertEquals((lines + words + syllables).map { Tts.clipKey(it) }.toSet(), listed)
    }

    /** Dans le jeu, une seule porte vers la voix, et elle ne connaît que les enregistrements. */
    @Test fun thePhoneNeverSpeaks() {
        val code = root("src/main/java/com/goodbrainrot/app/ui/sleuth").listFiles()!!.filter { it.extension == "kt" }
        assertTrue(code.size > 15)
        val used = code.flatMap { f -> Regex("Tts\\.(\\w+)").findAll(f.readText()).map { it.groupValues[1] } }.toSet()
        assertEquals(setOf("Tts", "speakRecorded", "softClip", "isSpeaking", "stop", "currentLocale"), used + "Tts")
        assertFalse(code.any { "TextToSpeech" in it.readText() })
    }

    @Test fun onlyWhereItIsWritten() { assertTrue(sleuthOpen("fr")); for (l in listOf("en", "it", "es", "ru", "de", "")) assertFalse(sleuthOpen(l)) }

    /** Le jeu ne parle pas du coucher de l'enfant : ces mots n'y sont pas. */
    @Test fun noBedtimeForTheChild() { for (t in talk.everything()) assertFalse(t, Regex("dodo|au lit|coucher|dors |sommeil|bonne nuit", RegexOption.IGNORE_CASE).containsMatchIn(t)) }
}
