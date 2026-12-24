package com.goodbrainrot.app.ui.popup

import android.content.Context
import com.goodbrainrot.app.audio.Tts
import kotlin.random.Random

// ===========================================================================
// Les textes des histoires (assets/content/stories/<langue>.json), et la composition de l'histoire du soir. Aucune phrase n'est
// fabriquée à partir de morceaux de mots : chaque phrase du fichier est entière, écrite pour son héros, son lieu et son objet.
// Tout est vérifié par StoryTextTest, pour toutes les combinaisons et toutes les langues.
// ===========================================================================

/** Lecteur JSON minimal (objets, tableaux, textes), pour que les tests lisent les mêmes fichiers sans Android. */
internal class StoryJson(private val s: String) {
    private var i = 0
    fun read(): Any { val v = value(); skip(); require(i == s.length) { "text after the end, at $i" }; return v }
    private fun skip() { while (i < s.length && s[i].isWhitespace()) i++ }
    private fun eat(c: Char) { skip(); require(i < s.length && s[i] == c) { "expected $c at $i" }; i++ }
    private fun value(): Any { skip(); return when (s[i]) { '{' -> obj(); '[' -> arr(); '"' -> str(); else -> throw IllegalArgumentException("unexpected ${s[i]} at $i") } }
    private fun obj(): Map<String, Any> { val m = LinkedHashMap<String, Any>(); eat('{'); skip(); if (s[i] == '}') { i++; return m }
        while (true) { skip(); val k = str(); eat(':'); require(m.put(k, value()) == null) { "twice: $k" }; skip(); if (s[i] == ',') { i++; continue }; eat('}'); return m } }
    private fun arr(): List<Any> { val l = ArrayList<Any>(); eat('['); skip(); if (s[i] == ']') { i++; return l }
        while (true) { l.add(value()); skip(); if (s[i] == ',') { i++; continue }; eat(']'); return l } }
    private fun str(): String { eat('"'); val b = StringBuilder()
        while (s[i] != '"') { if (s[i] == '\\') { i++; when (s[i]) { 'n' -> b.append('\n'); 'u' -> { b.append(s.substring(i + 1, i + 5).toInt(16).toChar()); i += 4 }; else -> b.append(s[i]) } } else b.append(s[i]); i++ }
        i++; return b.toString() }
}

/** Les textes d'une langue. */
internal class StoryWords(private val root: Map<String, Any>) {
    @Suppress("UNCHECKED_CAST") private fun at(path: String): Any? { var o: Any? = root; for (k in path.split('/')) o = (o as? Map<String, Any>)?.get(k); return o }
    fun title(book: String): String = at("books/$book/title") as String
    /** Phrases de la double page [page] (à partir de 0), dans la version [variant] quand la page dépend d'un choix. */
    @Suppress("UNCHECKED_CAST") fun page(book: String, page: Int, variant: Int): List<String> { val v = (at("books/$book/pages") as List<List<List<String>>>)[page]; return v[variant.coerceIn(v.indices)] }
    @Suppress("UNCHECKED_CAST") fun pages(book: String): List<List<List<String>>> = at("books/$book/pages") as List<List<List<String>>>
    fun evening(path: String): List<String> = when (val v = at("evening/$path")) { is String -> listOf(v); is List<*> -> v.map { it as String }; else -> throw IllegalArgumentException("no text for evening/$path") }

    companion object {
        val LANGS = listOf("en", "fr", "it", "es", "ru")
        fun parse(json: String): StoryWords { @Suppress("UNCHECKED_CAST") return StoryWords(StoryJson(json).read() as Map<String, Any>) }
        @Volatile private var kept: Pair<String, StoryWords>? = null
        /** La langue de l'appli ; l'anglais pour les langues non traduites, comme partout ailleurs. */
        private fun lang() = Tts.currentLocale().language.takeIf { it in LANGS } ?: "en"
        /** Les textes s'ils sont déjà lus, sans attendre ; sinon null. */
        fun ready(): StoryWords? = kept?.takeIf { it.first == lang() }?.second
        /** Les textes, lus la première fois : hors du fil de l'interface (voir [rememberStoryWords]). */
        @Synchronized fun get(ctx: Context): StoryWords {
            ready()?.let { return it }
            val l = lang()
            return parse(ctx.assets.open("content/stories/$l.json").bufferedReader().use { it.readText() }).also { kept = l to it }
        }
    }
}

internal enum class TaleHero(val key: String) { CHILD("child"), BEAR("bear"), FOX("fox"), RABBIT("rabbit"), MOUSE("mouse") }
internal enum class TalePlace(val key: String) { FOREST("forest"), SHORE("shore"), MOUNTAIN("mountain"), CLOUDS("clouds") }
internal enum class TaleThing(val key: String) { LANTERN("lantern"), BLANKET("blanket"), MUSICBOX("musicbox"), FEATHER("feather") }

internal object EveningTale {
    /** Les sept doubles pages, chacune avec les textes où puiser. */
    fun plan(h: TaleHero, p: TalePlace, t: TaleThing): List<List<String>> = listOf(
        listOf("hero/${h.key}/open", "hero/${h.key}/mood"),
        listOf("find/${h.key}.${t.key}", "thing/${t.key}/look"),
        listOf("arrive/${h.key}.${p.key}", "place/${p.key}/look", "place/${p.key}/hear"),
        listOf("trouble/${p.key}.${t.key}", "hero/${h.key}/care"),
        listOf("help/${p.key}.${t.key}", "place/${p.key}/settle"),
        listOf("place/${p.key}/hush", "hero/${h.key}/home"),
        listOf("hero/${h.key}/bed", "thing/${t.key}/rest", "night")
    )

    /** Compose l'histoire ; [choose] (texte, nombre de versions) donne la version à dire. */
    fun compose(w: StoryWords, h: TaleHero, p: TalePlace, t: TaleThing, choose: (String, Int) -> Int): List<List<String>> =
        plan(h, p, t).map { page -> page.map { k -> val v = w.evening(k); v[choose(k, v.size).coerceIn(v.indices)] } }

    /** Jamais la même version que la fois d'avant ; [last] retient les dernières. */
    fun chooser(last: MutableMap<String, String>, rnd: Random = Random.Default): (String, Int) -> Int = { k, n ->
        if (n < 2) 0 else { val old = last[k]?.toIntOrNull(); var i = rnd.nextInt(if (old == null) n else n - 1); if (old != null && i >= old) i++; last[k] = "$i"; i }
    }

    /** Vitesse, volume et silence après la phrase, selon l'avancée dans l'histoire (0 au début, 1 à la fin). */
    fun rate(f: Float) = lerp(1.02f, 0.84f, f)
    fun volume(f: Float) = lerp(1f, 0.5f, f)
    fun rest(f: Float) = lerp(1.0f, 2.7f, f)
    /** Lumière qui baisse. */
    fun dusk(f: Float) = smooth(0.1f, 1f, f)
}
