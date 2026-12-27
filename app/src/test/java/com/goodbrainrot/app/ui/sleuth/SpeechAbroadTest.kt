package com.goodbrainrot.app.ui.sleuth

import com.goodbrainrot.app.ui.forest.Foam
import com.goodbrainrot.app.ui.forest.Hat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les enquêtes en anglais, italien, espagnol et russe : les mêmes exigences que pour le français. */
class SpeechAbroadTest {
    private val each = sequence { for (a in Affair.entries) for (l in 1..Case.LEVELS) for (s in 0L until 120L) yield(Case.of(l, s, a)) }
    private val all = listOf(English, Italian, Spanish, Russian)

    /** Ce que dit un indice, sans son décor : mot de couleur, début de mot de chaque objet, façons de dire non. */
    private class Tongue(val open: List<String>, val and: String, val no: List<String>, val but: List<String>, val hat: String, val scarf: String, val crown: String, val flower: String, val glasses: String, val mushroom: String, val leaf: String, val stick: String, val tints: Map<String, Tint>)
    private val tongues = mapOf(
        English to Tongue(listOf("the joker holds ", "the joker has ", "the joker's "), " and ", listOf("no "), listOf(" is not "), "hat", "scarf", "a crown", "a flower", "glasses", "a mushroom", "a leaf", "a stick", mapOf("red" to Tint.RED, "blue" to Tint.BLUE, "green" to Tint.GREEN, "yellow" to Tint.YELLOW)),
        Italian to Tongue(listOf("tiene ", "porta ", "ha "), " e ", listOf("niente ", "non ha il ", "non ha la ", "non ha gli "), listOf(", ma non è "), "cappello", "sciarpa", "una corona", "un fiore", "gli occhiali", "un fungo", "una foglia", "un bastone", mapOf("rosso" to Tint.RED, "rossa" to Tint.RED, "blu" to Tint.BLUE, "verde" to Tint.GREEN, "giallo" to Tint.YELLOW, "gialla" to Tint.YELLOW)),
        Spanish to Tongue(listOf("en la mano tiene ", "lleva "), " y ", listOf("no lleva "), listOf(", pero no es "), "sombrero", "bufanda", "una corona", "una flor", "unas gafas", "una seta", "una hoja", "un palo", mapOf("rojo" to Tint.RED, "roja" to Tint.RED, "azul" to Tint.BLUE, "verde" to Tint.GREEN, "amarillo" to Tint.YELLOW, "amarilla" to Tint.YELLOW)),
        Russian to Tongue(listOf("у шутника в лапе ", "у шутника "), ", а ", listOf("нет "), listOf(", но не "), "шляп", "шарф", "корона", "цветок", "очки", "гриб", "лист", "палка", mapOf("красная" to Tint.RED, "красный" to Tint.RED, "синяя" to Tint.BLUE, "синий" to Tint.BLUE, "зелёная" to Tint.GREEN, "зелёный" to Tint.GREEN, "жёлтая" to Tint.YELLOW, "жёлтый" to Tint.YELLOW)))

    @Test fun sentencesAreTrueOfTheAnimalOnScreen() {
        for ((talk, g) in tongues) for (c in each) for (q in c.clues) for (s in c.suspects) {
            val a = s.actor(); val hat = a.look.hat; val d = a.dress; val worn = hat == Hat.COOK || hat == Hat.WIZARD
            fun one(p0: String): Boolean {
                val not = g.no.firstOrNull { p0.startsWith(it) || (talk == Russian && p0.contains(" нет")) || (talk == Russian && p0.startsWith("нет ")) }
                val p = p0; val tint = p.split(" ").mapNotNull { g.tints[it] }.also { assertTrue(p, it.size <= 1) }.firstOrNull(); val but = g.but.any { it in p }
                if (not != null) return when { g.hat in p -> !worn; g.scarf in p -> d.scarfless; else -> { assertTrue("phrase inconnue : $p", listOf("glasses", "occhiali", "gafas", "очков").any { it in p }); hat != Hat.GLASSES } }
                return when { p == g.crown -> hat == Hat.CROWN; p == g.flower -> hat == Hat.FLOWER; p == g.glasses -> hat == Hat.GLASSES
                    p == g.mushroom -> a.holds && a.look.foam == Foam.MALLET; p == g.leaf -> a.holds && a.look.foam == Foam.HAND; p == g.stick -> a.holds && a.look.foam == Foam.FISH
                    g.hat in p -> worn && (tint == null || (d.hat == tint.hat) != but)
                    g.scarf in p -> !d.scarfless && (tint == null || (d.scarf == tint.scarf) != but)
                    else -> error("phrase inconnue : $p") }
            }
            var t = talk.clue(c.level, q).lowercase().trimEnd('.'); g.open.firstOrNull { t.startsWith(it) }?.let { t = t.removePrefix(it) }
            assertEquals("« $t » pour $s", q.fits(s), t.split(g.and).all { one(it) })
        }
    }

    @Test fun everyWordIsInTheVocabulary() {
        for (talk in all) { val said = talk.everything(); val used = HashSet<String>()
            for (t in said) for (b in talk.words.read(t)) if (b.word) { val p = talk.words.parts(b.text); assertNotNull("mot inconnu « ${b.text} » dans « $t »", p); assertEquals(b.text, p!!.joinToString("") { it.text }); assertTrue(p.all { s -> s.mute.any { !it } }); used.add(b.text.lowercase()) }
            assertTrue("vocabulaire de ${talk.words.size} mots", talk.words.size <= 260)
            assertTrue("mots inutiles : ${talk.words.words.filter { w -> used.none { it == w || (it.length > 2 && it[1] == '\'' && it.substring(2) == w) } }}", talk.words.words.all { w -> used.any { it == w || (it.length > 2 && it[1] == '\'' && it.substring(2) == w) } })
            for (c in each) { for (q in c.clues) { val t = talk.clue(c.level, q); assertTrue(t, t in said); val bits = talk.words.read(t).filter { it.word }.map { it.text.lowercase() }; assertTrue("rien ne s'allume dans « $t »", talk.keys(q).any { it.lowercase() in bits }) }
                c.steps.forEachIndexed { i, s -> if (s == Step.SEARCH) { val t = talk.hint(c.level, c.spots[i]!!, c.away[i]); assertTrue(t, t in said); val end = talk.last(t).single(); assertTrue("$end dans « $t »", talk.words.read(t).any { it.word && it.text.substringAfterLast('\'') == end }) } } } }
    }

    @Test fun sentencesStayShort() { for (talk in all) for (t in talk.everything()) for (part in t.split(". ", "! ")) assertTrue("trop long : $part", talk.words.read(part).count { it.word } <= 9) }

    @Test fun everyStoryIsTold() {
        for (talk in all) { val said = talk.everything(); assertEquals(12, Affair.entries.map { talk.title(it) }.distinct().size); assertEquals(Folk.entries.size, Folk.entries.map { talk.folk(it) }.distinct().size); assertEquals(Joke.entries.size, Joke.entries.map { talk.joke(it) }.distinct().size)
            for (site in Site.entries) assertEquals("$site", site.spots.size, site.spots.map { talk.place(it) }.distinct().size)
            for (a in Affair.entries) { val x = talk.answers(a); assertTrue(x.isEmpty() || x.distinct().size == 3); assertTrue(talk.title(a) in said)
                for (l in 1..Case.LEVELS) for (g in Speech.goals(a)) { val letter = talk.letter(l, a, g); assertTrue(letter.size in 2..3); assertTrue("$a : ${talk.task(l, a, g)}", talk.task(l, a, g) in letter); if (g != null && a.home == null) assertTrue(talk.place(g) in talk.task(l, a, g)) } } }
    }

    /** Avant la fin, rien ne dit si le farceur est un garçon ou une fille : l'accord donnerait un indice qui n'a pas été écrit. */
    @Test fun noAgreementGivesTheJokerAway() {
        val gendered = mapOf(English to Regex("\\b(he|she|his|her|him)\\b"), Italian to Regex("\\b(lui|lei|sono (stato|stata|caduto|caduta))\\b"), Spanish to Regex("\\b(él|ella|tímido|tímida)\\b"), Russian to Regex("(^| )(она|рад|рада|хотел|хотела|спал\\.|спала|забыл|забыла|спрятал|спрятала)( |$)"))
        for ((talk, r) in gendered) for (t in talk.everything()) assertFalse(t, r.containsMatchIn(t.lowercase()))
    }

    /** Le jeu ne parle pas du coucher de l'enfant. */
    @Test fun noBedtimeForTheChild() { for (talk in all) for (t in talk.everything()) assertFalse(t, Regex("bedtime|go to bed|good night|buonanotte|a letto|buenas noches|a la cama|a dormir|спокойной ночи|пора спать|ложись", RegexOption.IGNORE_CASE).containsMatchIn(t)) }

    @Test fun eachLanguageHasItsOwnWords() { for ((l, t) in mapOf("fr" to French, "en" to English, "it" to Italian, "es" to Spanish, "ru" to Russian)) assertEquals(l, t, Speech.of(l)) }
}
