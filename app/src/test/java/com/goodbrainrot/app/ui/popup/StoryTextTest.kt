package com.goodbrainrot.app.ui.popup

import java.io.File
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les textes des livres et de l'histoire du soir : complets, sans trou, dans les cinq langues, pour toutes les combinaisons. */
class StoryTextTest {
    private val dir = listOf(File("src/main/assets/content/stories"), File("app/src/main/assets/content/stories")).first { it.isDirectory }
    private val raw = StoryWords.LANGS.associateWith { StoryJson(File(dir, "$it.json").readText()).read() }
    private val words = StoryWords.LANGS.associateWith { StoryWords.parse(File(dir, "$it.json").readText()) }

    private fun flat(o: Any?, path: String, out: MutableMap<String, String>) { when (o) {
        is String -> out[path] = o
        is Map<*, *> -> o.forEach { (k, v) -> flat(v, "$path/$k", out) }
        is List<*> -> o.forEachIndexed { i, v -> flat(v, "$path/$i", out) }
    } }
    private fun lines(l: String) = LinkedHashMap<String, String>().also { flat(raw[l], "", it) }

    private fun checkSentence(l: String, where: String, s: String) {
        assertTrue("$l $where: empty", s.isNotBlank())
        assertEquals("$l $where: spaces", s.trim(), s)
        assertFalse("$l $where: double space", s.contains("  "))
        assertTrue("$l $where: a sentence must end: $s", s.last() in ".!?»”")
        assertTrue("$l $where: a sentence must start with a capital: $s", s.first { it.isLetter() }.isUpperCase())
        assertFalse("$l $where: something was not filled in: $s", Regex("[{}%_<>\\[\\]#|]|null|TODO").containsMatchIn(s))
        val cyr = s.count { it in 'А'..'я' || it == 'ё' || it == 'Ё' }; val lat = s.count { it.isLetter() } - cyr
        if (l == "ru") assertEquals("$where: Latin letters in Russian: $s", 0, lat) else assertEquals("$l $where: Cyrillic letters: $s", 0, cyr)
        val open = s.count { it == '«' || it == '“' }; assertEquals("$l $where: quotation marks: $s", open, s.count { it == '»' || it == '”' })
        // une phrase affichée tient dans la bande de texte
        assertTrue("$l $where: too long (${s.length}): $s", s.length <= 125)
    }

    @Test fun everyLanguageHasExactlyTheSameTexts() {
        val en = lines("en").keys
        for (l in StoryWords.LANGS) assertEquals("texts of $l", en, lines(l).keys)
    }

    @Test fun everySentenceIsWhole() { for (l in StoryWords.LANGS) lines(l).forEach { (k, v) -> if (!k.endsWith("/title")) checkSentence(l, k, v) else assertTrue(v.isNotBlank()) } }

    @Test fun threeBooksOfSixToEightPagesWithOneChoice() {
        for (l in StoryWords.LANGS) for (b in listOf("castle", "sea", "star")) {
            val p = words.getValue(l).pages(b)
            assertTrue("$l $b: ${p.size} pages", p.size in 6..8)
            assertEquals("$l $b: pages after a choice", 1, p.count { it.size == 2 })
            assertTrue(p.all { v -> v.all { it.size == 2 } })
            // la page juste avant pose la question
            val at = p.indexOfFirst { it.size == 2 }; assertTrue("$l $b: a question before the choice", p[at - 1][0][1].trim().endsWith("?"))
        }
    }

    /** Les 5 x 4 x 4 histoires, avec toutes les versions de chaque phrase : jamais un trou. */
    @Test fun noCombinationLeavesAGap() {
        var stories = 0
        for (l in StoryWords.LANGS) for (h in TaleHero.values()) for (p in TalePlace.values()) for (t in TaleThing.values()) for (v in 0..2) {
            val w = words.getValue(l); val tale = EveningTale.compose(w, h, p, t) { _, n -> v % n }
            assertEquals("double pages", 7, tale.size); assertEquals("sentences", 16, tale.sumOf { it.size })
            tale.forEachIndexed { i, page -> page.forEach { checkSentence(l, "$h $p $t page $i", it) } }
            assertEquals("$l $h $p $t: the same sentence twice", 16, tale.flatten().toSet().size)
            stories++
        }
        assertEquals(5 * 80 * 3, stories)
        // et chaque texte écrit sert dans au moins une histoire
        val used = HashSet<String>(); for (h in TaleHero.values()) for (p in TalePlace.values()) for (t in TaleThing.values()) used += EveningTale.plan(h, p, t).flatten().map { it.substringBefore('.').let { a -> if (a == it) it else it } }
        val written = lines("en").keys.filter { it.startsWith("/evening/") }.map { it.removePrefix("/evening/").replace(Regex("/\\d+$"), "") }.toSet()
        assertEquals(written, used)
    }

    /** Le bon héros, le bon objet et le bon petit habitant sont nommés, et pas un autre. */
    @Test fun eachStoryNamesItsOwnHeroPlaceAndObject() {
        val hero = mapOf("en" to listOf("you", "little bear", "little fox", "little rabbit", "little mouse"), "fr" to listOf("tu ", "petit ours", "petite renarde", "petit lapin", "petite souris"),
            "it" to listOf("tu", "orsetto", "volpina", "coniglietto", "topolina"), "es" to listOf("tu", "osito", "zorrita", "conejito", "ratoncita"), "ru" to listOf("ты", "медвеж", "лисичк", "зайчик", "мышк"))
        val small = mapOf("en" to listOf("hedgehog", "duckling", "marmot", "lamb"), "fr" to listOf("hérisson", "caneton", "marmotte", "agneau"), "it" to listOf("riccio", "anatroccolo", "marmotta", "agnellino"), "es" to listOf("erizo", "patito", "marmota", "corderito"), "ru" to listOf("ёжик", "утён", "сурок", "бараш"))
        val thing = mapOf("en" to listOf("lantern", "blanket", "music box", "feather"), "fr" to listOf("lanterne", "couverture", "boîte à musique", "plume"), "it" to listOf("lanterna", "coperta", "carillon", "piuma"), "es" to listOf("farolillo", "manta", "cajita de música", "pluma"), "ru" to listOf("фонарик", "одеяло", "шкатулк", "пёрышко"))
        for (l in StoryWords.LANGS) for (h in TaleHero.values()) for (p in TalePlace.values()) for (t in TaleThing.values()) for (v in 0..1) {
            val tale = EveningTale.compose(words.getValue(l), h, p, t) { _, n -> v % n }; val all = tale.flatten().joinToString(" ").lowercase()
            for ((i, n) in hero.getValue(l).withIndex()) if (i > 0) assertEquals("$l $h $p $t: hero $n", i == h.ordinal, all.contains(n))
            for ((i, n) in small.getValue(l).withIndex()) if (!(l == "fr" && n == "agneau")) assertEquals("$l $h $p $t: inhabitant $n", i == p.ordinal, all.contains(n))
            // l'objet : trouvé à la page 2, utile à la page 5
            for (page in intArrayOf(1, 4)) assertTrue("$l $h $p $t: object missing on page ${page + 1}", tale[page].joinToString(" ").lowercase().let { s -> s.contains(thing.getValue(l)[t.ordinal]) || (l == "ru" && s.contains("пёрышк")) })
        }
    }

    /** Les accords : aucune phrase d'un héros masculin ne le met au féminin, et l'inverse. */
    @Test fun heroSentencesAgreeWithTheHero() {
        val male = mapOf("en" to Regex("\\b(he|his|him)\\b", RegexOption.IGNORE_CASE), "fr" to Regex("\\bIl (n'a|respire|a|la) |\\b(de|contre|sur|pour) lui\\b"), "it" to Regex("\\blui\\b|L'orsetto|Il coniglietto"), "es" to Regex("calentito\\b|\\bEl (osito|conejito)"), "ru" to Regex("(^|[^а-яё])(ему|он|него|его)([^а-яё]|$)", RegexOption.IGNORE_CASE))
        val female = mapOf("en" to Regex("\\b(she|her|hers)\\b", RegexOption.IGNORE_CASE), "fr" to Regex("\\b[Ee]lle\\b(?! s'allume)"), "it" to Regex("\\blei\\b|\\bLa (volpina|topolina)"), "es" to Regex("calentita\\b|\\bLa (zorrita|ratoncita)"), "ru" to Regex("(^|[^а-яё])(ей|она|неё|её)([^а-яё]|$)", RegexOption.IGNORE_CASE))
        for (l in StoryWords.LANGS) for (h in TaleHero.values()) {
            val own = lines(l).filterKeys { it.startsWith("/evening/hero/${h.key}/") }.values
            val girl = h == TaleHero.FOX || h == TaleHero.MOUSE; val boy = h == TaleHero.BEAR || h == TaleHero.RABBIT
            for (s in own) {
                if (!boy) assertFalse("$l $h: $s", male.getValue(l).containsMatchIn(s))
                if (!girl) assertFalse("$l $h: $s", female.getValue(l).containsMatchIn(s))
            }
        }
    }

    /** L'enfant héros : rien qui dise s'il est un garçon ou une fille. */
    @Test fun theChildIsNeverGendered() {
        // « seul » y parle du chemin ou de la lanterne, pas de l'enfant
        val things = listOf("Le chemin te ramène, tout seul", "Elle s'allume toute seule", "Il sentiero ti riporta, da solo", "Si accende da sola", "Se enciende él solo")
        val bad = mapOf("fr" to Regex("\\b(prêt|prête|seul|seule|fatigué|fatiguée|endormi|endormie|content|contente|arrivé|arrivée)\\b"), "it" to Regex("\\b(pronto|pronta|solo|sola|stanco|stanca|contento|contenta|arrivato|arrivata|tranquillo e|bello caldo)\\b"),
            "es" to Regex("\\b(listo|lista|solo|sola|cansado|cansada|contento|contenta|calentito|calentita|dormido|dormida)\\b"), "ru" to Regex("(^|[^а-яё])(ты|тебя|тебе) [а-яё]*(ал|ала|ил|ила|ел|ела|рад|рада|готов|готова)([^а-яё]|$)"))
        for ((l, r) in bad) for ((k, s) in lines(l)) if (k.startsWith("/evening/hero/child") || k.startsWith("/evening/find/child") || k.startsWith("/evening/arrive/child")) assertFalse("$l $k: $s", r.containsMatchIn(things.fold(s) { a, b -> a.replace(b, "") }))
    }

    /** L'heure du coucher appartient aux parents : aucune phrase n'envoie l'enfant au lit, ni le héros « tu », ni la fin, ni un ordre. */
    @Test fun nothingTellsTheChildToSleep() {
        val you = mapOf("fr" to "dor[ms]|sommeil|endor|\\blit\\b|couch|paupi|bonne nuit|ferme|oreiller|rêve", "en" to "sleep|\\bbed\\b|eyelid|good ?night|close your|pillow|dream", "it" to "dorm|sonno|\\bletto\\b|palpebr|buonanotte|chiudi|cuscino|sogn",
            "es" to "duerm|dorm|sueño|\\bcama\\b|párpad|buenas noches|cierra|almohada|soñ", "ru" to "(^|[^а-яё])(спи|спать|сон|сны|снов|усни|засып)|кроват|веки|спокойной ночи|закрывай|закрываешь|подуш")
        val order = Regex("il est temps|c'est l'heure|it is time|è ora di|es hora de|(^|[^а-яё])пора([^а-яё]|$)", RegexOption.IGNORE_CASE)
        for ((l, r) in you) for ((k, s) in lines(l)) {
            assertFalse("$l $k: $s", order.containsMatchIn(s))
            if (k.startsWith("/evening/hero/child") || k.startsWith("/evening/night")) assertFalse("$l $k: $s", Regex(r, RegexOption.IGNORE_CASE).containsMatchIn(s))
        }
    }

    /** Deux à trois minutes, quelle que soit l'histoire ; et de plus en plus lentement. */
    @Test fun theStoryLastsTwoToThreeMinutes() {
        var lo = 1e9f; var hi = 0f
        for (l in StoryWords.LANGS) for (h in TaleHero.values()) for (p in TalePlace.values()) for (t in TaleThing.values()) for (v in 0..1) {
            val all = EveningTale.compose(words.getValue(l), h, p, t) { _, n -> v % n }.flatten()
            var s = 7 * 1.6f; all.forEachIndexed { i, x -> val f = i / 15f; s += WordClock(x).seconds / (0.92f * EveningTale.rate(f)) + EveningTale.rest(f) }
            lo = minOf(lo, s); hi = maxOf(hi, s)
        }
        assertTrue("between $lo and $hi seconds", lo >= 120f && hi <= 195f)
        assertTrue(EveningTale.rate(1f) < EveningTale.rate(0f) && EveningTale.volume(1f) < EveningTale.volume(0f) && EveningTale.rest(1f) > EveningTale.rest(0f) && EveningTale.dusk(1f) > EveningTale.dusk(0.3f))
    }

    @Test fun twoEveningsInARowNeverTellTheSameStory() {
        val last = HashMap<String, String>(); val w = words.getValue("fr"); var before = emptyList<String>()
        repeat(60) { val now = EveningTale.compose(w, TaleHero.BEAR, TalePlace.FOREST, TaleThing.LANTERN, EveningTale.chooser(last, Random(it))).flatten()
            assertNotEquals(before, now); if (it > 0) assertTrue("too close to the evening before", now.zip(before).count { (a, b) -> a != b } >= 10); before = now }
    }

    /** La liste des phrases à enregistrer contient tout ce que les histoires disent. */
    @Test fun theVoiceListIsComplete() {
        val f = listOf(File("../scripts/story_voice_lines.json"), File("scripts/story_voice_lines.json")).first { it.isFile }
        @Suppress("UNCHECKED_CAST") val list = StoryJson(f.readText()).read() as Map<String, List<String>>
        for (l in StoryWords.LANGS) { val said = lines(l).values.map { it.replace('\u00a0', ' ') }.toSet(); val all = list.getValue(l).toSet()
            assertEquals("run scripts/make_story_voice_list.py ($l)", emptySet<String>(), said - all); assertTrue("$l: only the names to choose come on top", (all - said).size <= 13) }
    }

    /** Aucune phrase d'un livre ou de l'histoire du soir n'est laissée à la voix du téléphone : toutes sont enregistrées. */
    @Test fun everySentenceIsRecorded() {
        val voice = File(dir.parentFile!!.parentFile, "voice")
        val f = listOf(File("../scripts/story_voice_lines.json"), File("scripts/story_voice_lines.json")).first { it.isFile }
        @Suppress("UNCHECKED_CAST") val list = StoryJson(f.readText()).read() as Map<String, List<String>>
        for (l in StoryWords.LANGS) {
            val clips = File(voice, "$l/index.txt").readLines().toSet()
            assertEquals(l, emptyList<String>(), (lines(l).values + list.getValue(l)).filter { "s_" + com.goodbrainrot.app.audio.Tts.clipKey(it) !in clips })
        }
    }

    @Test fun wordsAreLitInOrder() {
        val c = WordClock("Toc, toc, toc\u00a0! Il fait beau."); assertEquals(6, c.count); assertEquals(0, c.wordAtPart(0f)); assertEquals(5, c.wordAtPart(1f)); assertEquals(3, c.wordAt(16))
        var w = 0; for (i in 0..100) { val n = c.wordAtPart(i / 100f); assertTrue(n >= w && n - w <= 1); w = n }
    }
}
