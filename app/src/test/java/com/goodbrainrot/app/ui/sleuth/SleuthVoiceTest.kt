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
    private val tongues = listOf("fr", "en", "it", "es", "ru").map { Said(it, Speech.of(it)) }
    private class Said(val language: String, val talk: Speech) {
    val lines = talk.everything().flatMap(::pieces).toSet()
    // le mot touché : en entier tel qu'il est écrit dans la phrase, et ses syllabes quand il en a plusieurs
    private val bits = talk.everything().flatMap { talk.words.read(it) }.filter { it.word }
    val words = bits.map { it.text.lowercase() }.toSet()
    val syllables = if (!talk.words.chant) emptySet() else bits.filter { it.parts.size > 1 }.flatMap { b -> b.parts.map(::heard) }.toSet()
    val all get() = lines + words + syllables }

    @Test fun everySpokenLineHasItsClip() {
        for (s in tongues) { val folder = root("src/main/assets/voice/${s.language}")
        assertTrue(s.lines.size > 400 && s.words.size > 200 && (s.syllables.size > 100 || !s.talk.words.chant))
        val index = File(folder, "index.txt").readLines().filter { it.isNotBlank() }; val files = folder.list()!!.filter { it.endsWith(".ogg") }.map { it.removeSuffix(".ogg") }
        assertEquals("index trié", index.sorted(), index); assertEquals("index = fichiers", files.toSet(), index.toSet()); val known = index.toSet()
        val missing = s.all.filter { "s_" + Tts.clipKey(it) !in known }
        assertTrue("${s.language}, sans enregistrement : $missing", missing.isEmpty())
        for (t in s.all) assertTrue("clip vide : $t", File(folder, "s_" + Tts.clipKey(t) + ".ogg").length() > 1500) }
    }

    /** La liste qui sert à fabriquer les voix (scripts/make_voice_list.py) est celle du jeu. */
    @Test fun theVoiceListIsTheGame() {
        val all = StoryJson(root("scripts/sleuth_voice_lines.json").readText()).read() as Map<*, *>
        for (s in tongues) { val listed = (all[s.language] as Map<*, *>).values.flatMap { l -> (l as List<*>).map { Tts.clipKey(it as String) } }.toSet()
            assertEquals(s.language, s.all.map { Tts.clipKey(it) }.toSet(), listed) }
    }

    /** Dans le jeu, une seule porte vers la voix, et elle ne connaît que les enregistrements. */
    @Test fun thePhoneNeverSpeaks() {
        val code = root("src/main/java/com/goodbrainrot/app/ui/sleuth").listFiles()!!.filter { it.extension == "kt" }
        assertTrue(code.size > 15)
        val used = code.flatMap { f -> Regex("Tts\\.(\\w+)").findAll(f.readText()).map { it.groupValues[1] } }.toSet()
        assertEquals(setOf("Tts", "speakRecorded", "softClip", "isSpeaking", "stop", "currentLocale"), used + "Tts")
        assertFalse(code.any { "TextToSpeech" in it.readText() })
    }

    @Test fun onlyWhereItIsWritten() { for (l in listOf("fr", "en", "it", "es", "ru")) assertTrue(sleuthOpen(l)); for (l in listOf("de", "")) assertFalse(sleuthOpen(l)) }

    /** Le jeu ne parle pas du coucher de l'enfant : ces mots n'y sont pas. */
    @Test fun noBedtimeForTheChild() { for (t in French.everything()) assertFalse(t, Regex("dodo|au lit|coucher|dors |sommeil|bonne nuit", RegexOption.IGNORE_CASE).containsMatchIn(t)) }
}
