package com.goodbrainrot.app.ui.concert

import com.goodbrainrot.app.ui.LearnSong
import kotlin.math.abs

// ===========================================================================
// Le concert — la partition de l'orchestre (du calcul pur, vérifié par ConcertScoreTest).
//
// L'enfant joue la mélodie ; tout le reste est écrit ici, morceau par morceau : une grille d'accords choisie à la main,
// puis un accompagnement (basse, guitare, batterie, mains du public) tiré de cette grille et du caractère du morceau.
// L'orchestre s'étoffe phrase après phrase : basse et guitare d'abord, puis la batterie, puis tout le monde.
// ===========================================================================

enum class Part { BASS, GUITAR, DRUMS, CROWD }

/** Instruments de la batterie (et du public) ; [BandEvent.note] porte le rang pour ces pupitres. */
enum class Drum { KICK, SNARE, HAT, OPEN_HAT, RIM, SHAKER, CRASH, RIDE, CLAP }

/**
 * Un son de l'orchestre au temps [beat]. [note] : hauteur MIDI (basse, guitare) ou rang dans [Drum]. [spread] :
 * retard en secondes (les cordes d'un accord gratté ne partent pas ensemble). [len] : durée en temps avant l'étouffoir.
 */
class BandEvent(val beat: Float, val part: Part, val note: Int, val vel: Float, val len: Float = 4f, val spread: Float = 0f)

/** Un accord : fondamentale (0 = do), notes au-dessus d'elle. */
class Chord(val name: String, val root: Int, val tones: IntArray) {
    fun has(midi: Int): Boolean = tones.any { (root + it) % 12 == midi % 12 }

    companion object {
        private val PC = mapOf('C' to 0, 'D' to 2, 'E' to 4, 'F' to 5, 'G' to 7, 'A' to 9, 'B' to 11)
        /** « C », « Am », « G7 », « Bb » ; « - » : silence. */
        fun parse(s: String): Chord? {
            if (s == "-") return null
            var r = PC[s[0]] ?: error("accord inconnu : $s")
            var rest = s.substring(1)
            if (rest.startsWith("b")) { r = (r + 11) % 12; rest = rest.substring(1) }
            val t = when (rest) {
                "" -> intArrayOf(0, 4, 7)
                "m" -> intArrayOf(0, 3, 7)
                "7" -> intArrayOf(0, 4, 7, 10)
                else -> error("accord inconnu : $s")
            }
            return Chord(s, r, t)
        }
    }
}

/** Caractère de l'accompagnement. */
enum class Groove { POP, LULLABY, WALTZ, CRADLE, SIX_EIGHT, ELISE }

/** Un accord de la grille : du temps [start] au temps [end]. */
class ChordSpan(val start: Float, val end: Float, val chord: Chord?)

/** Une mesure : de [start] à [start] + [len]. */
class Bar(val start: Float, val len: Float)

/** Grille d'un morceau : « | » sépare les mesures, chaque accord dit sa durée en temps ; [passes] : fois jouées. */
private class Chart(val groove: Groove, val passes: List<String>)

private val CHARTS: Map<String, Chart> = mapOf(
    "au_clair" to Chart(Groove.LULLABY, listOf("C:3 G:1 | C:2 G:2 | C:2 G7:2 | C:4 | C:4 | Am:2 G:2 | C:2 G7:2 | C:4")),
    // une seule phrase chantée : le groupe la fait jouer deux fois, la seconde avec tout l'orchestre
    "twinkle" to Chart(Groove.LULLABY, listOf("C:4 | F:2 C:2 | F:2 C:2 | G7:2 C:2", "C:4 | F:2 C:2 | F:2 Am:2 | G7:2 C:2")),
    "mary" to Chart(Groove.POP, listOf("C:4 | C:4 | G7:4 | C:4 | C:4 | Am:4 | G7:4 | C:4")),
    "frere" to Chart(Groove.POP, listOf("C:4 | Am:4 | C:4 | C:2 G:2 | C:4 | C:2 Am:2 | C:1 G:1 C:2 | C:1 G:1 C:2")),
    "ode" to Chart(Groove.POP, listOf("C:4 | G7:4 | Am:4 | C:2 G:2 | C:4 | G7:4 | Am:4 | G7:2 C:2")),
    "old_mac" to Chart(Groove.POP, listOf("F:4 | Bb:2 F:2 | F:2 C7:2 | F:4 | F:4 | Bb:2 F:2 | F:2 C7:2 | F:3")),
    "london" to Chart(Groove.POP, listOf("C:4 | C:4 | G7:4 | C:4 | C:4 | C:4 | G7:4 | C:4")),
    "jingle" to Chart(Groove.POP, listOf("C:4 | C:4 | C:4 | C:2 C7:2 | F:4 | F:1 C:3 | G7:4 | C:4")),
    "row" to Chart(Groove.SIX_EIGHT, listOf("C:3 | C:3 | C:3 | C:3 | C:3 | Am:3 | G7:3 | C:3")),
    "brahms" to Chart(Groove.CRADLE, listOf("-:1 | C:3 | C:3 | C:1 G:2 | F:1 C:2 | G7:3 | G7:3 | G7:3 | C:3")),
    // la sixième mesure a quatre temps : on tient la note sur le prénom, comme tout le monde
    "birthday" to Chart(Groove.WALTZ, listOf("-:1 | C:3 | G7:3 | G7:3 | C:3 | C:3 | G:1 F:3 | C:2 G7:1 | C:2")),
    "elise" to Chart(Groove.ELISE, listOf("-:1 | -:3 | Am:3 | E:3 | Am:3 | -:3 | Am:3 | E:3 | Am:3"))
)

/** Morceau prêt pour la scène : la mélodie de l'enfant (répétée s'il le faut) et tout ce que joue l'orchestre. */
class ConcertScore(val song: LearnSong) {
    private val chart = CHARTS[song.id] ?: Chart(Groove.POP, listOf(defaultChart(song)))
    val groove = chart.groove
    val passes = chart.passes.size

    /** Notes de l'enfant, dans l'ordre, et le temps où chacune tombe. */
    val notes = IntArray(song.size * passes) { song.notes[it % song.size] }
    val at = FloatArray(notes.size)
    /** Durée du morceau, en temps ; l'accord final sonne juste après. */
    val total: Float

    val spans: List<ChordSpan>
    val bars: List<Bar>
    val events: List<BandEvent>
    /** Temps d'une mesure ordinaire. */
    val meter: Int = when (groove) { Groove.POP, Groove.LULLABY -> 4; else -> 3 }

    // (avant l'arrangement, qui s'en sert) : dernière note haute de la guitare, positions déjà choisies
    private var lastTop = 60
    private val voicings = HashMap<Int, IntArray>()

    init {
        var t = 0f
        for (i in notes.indices) { at[i] = t; t += song.beats[i % song.size] }
        total = t
        val sp = ArrayList<ChordSpan>(); val br = ArrayList<Bar>()
        var b = 0f
        for (pass in chart.passes) for (bar in pass.split('|')) {
            val s = b
            for (tok in bar.trim().split(Regex("\\s+"))) {
                val (n, d) = tok.split(':')
                val e = b + d.toFloat()
                sp.add(ChordSpan(b, e, Chord.parse(n))); b = e
            }
            br.add(Bar(s, b - s))
        }
        check(abs(b - total) < 1e-3f) { "${song.id} : grille de $b temps pour une mélodie de $total" }
        spans = sp; bars = br
        events = arrange()
    }

    val phrases: Int get() = song.phraseEnds.size * passes
    /** Phrase (toutes reprises comprises) de la note [i]. */
    fun phraseOf(i: Int): Int = (i / song.size) * song.phraseEnds.size + song.phraseOf(i % song.size)

    fun chordAt(beat: Float): Chord? = spans.firstOrNull { beat >= it.start - 1e-3f && beat < it.end - 1e-3f }?.chord
    /** L'accord qui sonne au temps [beat], ou le premier qui viendra (pendant une levée). */
    fun chordNear(beat: Float): Chord = chordAt(beat) ?: spans.lastOrNull { it.end <= beat + 1e-3f && it.chord != null }?.chord
        ?: spans.first { it.chord != null }.chord!!

    /** Étoffe de l'orchestre à la phrase [k] : 0 basse et guitare, 1 batterie légère, 2 tout le monde. */
    fun levelOf(k: Int): Int {
        val f = if (phrases <= 1) 1f else k.toFloat() / (phrases - 1)
        return when { f < 0.2f -> 0; f < 0.5f -> 1; else -> 2 }
    }
    private fun levelAt(beat: Float): Int {
        val i = at.indexOfFirst { it >= beat - 1e-3f }
        return levelOf(phraseOf(if (i < 0) notes.size - 1 else i))
    }

    // ------------------------------------------------------------------ l'accompagnement
    private fun bassNote(ch: Chord, fifth: Boolean = false): Int {
        var m = 24 + ch.root + (if (fifth) 7 else 0)
        while (m < 31) m += 12
        while (m > 43) m -= 12
        return m
    }

    /** Position de guitare : quatre notes serrées entre fa2 et ré4, le plus près possible de la précédente. */
    private fun voicing(span: ChordSpan): IntArray {
        val key = spans.indexOf(span)
        return voicings.getOrPut(key) {
            val ch = span.chord!!
            val best = (52..62).filter { ch.has(it) }.minByOrNull { abs(it - lastTop) } ?: 60
            lastTop = best
            val out = ArrayList<Int>(); var m = best
            while (out.size < 4 && m > 40) { if (ch.has(m)) out.add(m); m-- }
            out.reversed().toIntArray()
        }
    }

    private fun arrange(): List<BandEvent> {
        val ev = ArrayList<BandEvent>()
        fun drum(b: Float, d: Drum, v: Float) { ev.add(BandEvent(b, if (d == Drum.CLAP) Part.CROWD else Part.DRUMS, d.ordinal, v)) }
        fun strum(b: Float, span: ChordSpan, v: Float, up: Boolean = false, len: Float = 4f) {
            val vo = voicing(span)
            for (k in vo.indices) ev.add(BandEvent(b, Part.GUITAR, vo[if (up) vo.size - 1 - k else k], v * (if (up) 0.8f else 1f), len, k * 0.011f))
        }
        fun pick(b: Float, span: ChordSpan, k: Int, v: Float, len: Float = 3f) {
            val vo = voicing(span); ev.add(BandEvent(b, Part.GUITAR, vo[k.coerceIn(0, vo.size - 1)], v, len))
        }

        var lastPhrase = -1
        for (bar in bars) {
            val s = bar.start; val e = s + bar.len
            val inBar = spans.filter { it.start < e - 1e-3f && it.end > s + 1e-3f && it.chord != null }
            val firstNote = at.indexOfFirst { it >= s - 1e-3f }
            val phrase = if (firstNote < 0) phrases - 1 else phraseOf(firstNote)
            val lv = levelAt(s)
            fun spanAt(b: Float) = inBar.firstOrNull { b >= it.start - 1e-3f && b < it.end - 1e-3f }
            // une phrase qui commence avec tout l'orchestre : cymbale
            if (phrase != lastPhrase && lv == 2 && inBar.isNotEmpty()) drum(s, Drum.CRASH, if (groove == Groove.POP) 0.6f else 0.3f)
            lastPhrase = phrase

            // basse : la fondamentale à chaque accord, la quinte au milieu d'une mesure entière
            for (sp in inBar) {
                val ch = sp.chord!!; val d = sp.end - sp.start
                when (groove) {
                    Groove.POP, Groove.LULLABY -> {
                        ev.add(BandEvent(sp.start, Part.BASS, bassNote(ch), 0.9f, if (d >= 4f) 1.9f else d * 0.95f))
                        if (d >= 4f) ev.add(BandEvent(sp.start + 2f, Part.BASS, bassNote(ch, fifth = true), 0.75f, 1.4f))
                        if (lv == 2 && groove == Groove.POP && d >= 2f) ev.add(BandEvent(sp.end - 0.5f, Part.BASS, bassNote(ch), 0.6f, 0.45f))
                    }
                    Groove.SIX_EIGHT -> {
                        ev.add(BandEvent(sp.start, Part.BASS, bassNote(ch), 0.9f, 1.4f))
                        if (d >= 3f) ev.add(BandEvent(sp.start + 1.5f, Part.BASS, bassNote(ch, fifth = true), 0.7f, 1.4f))
                    }
                    else -> ev.add(BandEvent(sp.start, Part.BASS, bassNote(ch), if (d < 2f) 0.75f else 0.9f, d * 0.95f))
                }
            }

            when (groove) {
                Groove.POP -> {
                    val pat = when (lv) {
                        0 -> floatArrayOf(0f, 2f)
                        1 -> floatArrayOf(0f, 1f, 2f, 3f)
                        else -> floatArrayOf(0f, 1f, 1.5f, 2.5f, 3f, 3.5f)
                    }
                    for (p in pat) if (p < bar.len) spanAt(s + p)?.let { sp ->
                        val off = p % 1f != 0f
                        strum(s + p, sp, when { lv == 0 -> 0.62f; p == 1f || p == 3f -> 0.66f; off -> 0.44f; else -> 0.5f }, up = off, len = if (lv == 0) 2f else 0.9f)
                    }
                    if (lv == 0) for (p in 0 until bar.len.toInt()) drum(s + p, Drum.SHAKER, if (p % 2 == 1) 0.42f else 0.25f)
                    if (lv >= 1) {
                        var p = 0f
                        while (p < bar.len) { drum(s + p, Drum.HAT, if (p % 1f == 0f) 0.55f else 0.32f); p += 0.5f }
                        drum(s, Drum.KICK, 0.9f); if (bar.len > 2f) drum(s + 2f, Drum.KICK, 0.8f)
                        for (q in intArrayOf(1, 3)) if (q < bar.len) drum(s + q, if (lv == 1) Drum.RIM else Drum.SNARE, if (lv == 1) 0.6f else 0.75f)
                    }
                    if (lv == 2) {
                        if (bar.len > 2.5f) drum(s + 2.5f, Drum.KICK, 0.5f)
                        for (q in intArrayOf(1, 3)) if (q < bar.len) drum(s + q, Drum.CLAP, 0.8f)
                    }
                }
                Groove.LULLABY -> {
                    // arpège régulier : grave, médium, aigu, médium
                    val order = intArrayOf(0, 2, 3, 2, 1, 2, 3, 2)
                    var p = 0f; var k = 0
                    while (p < bar.len) { spanAt(s + p)?.let { sp -> pick(s + p, sp, order[k % 8], if (p % 2f == 0f) 0.8f else 0.58f) }; p += if (lv == 0) 1f else 0.5f; k += if (lv == 0) 2 else 1 }
                    if (lv >= 1) for (q in 0 until bar.len.toInt()) drum(s + q, Drum.SHAKER, if (q % 2 == 1) 0.6f else 0.35f)
                    if (lv == 2) {
                        drum(s, Drum.KICK, 0.65f); if (bar.len > 2f) drum(s + 2f, Drum.KICK, 0.5f)
                        for (q in intArrayOf(1, 3)) if (q < bar.len) { drum(s + q, Drum.RIM, 0.5f); drum(s + q, Drum.CLAP, 0.55f) }
                    }
                }
                Groove.WALTZ, Groove.CRADLE -> {
                    val soft = groove == Groove.CRADLE
                    if (inBar.isNotEmpty()) for (q in 1..2) if (q < bar.len) spanAt(s + q)?.let { sp ->
                        if (soft) { pick(s + q, sp, 2, 0.6f, 1.5f); pick(s + q, sp, 3, 0.6f, 1.5f); if (lv >= 1) pick(s + q + 0.5f, sp, 1, 0.42f, 1f) }
                        else strum(s + q, sp, if (q == 1) 0.6f else 0.5f, len = 0.9f)
                    }
                    if (inBar.isNotEmpty() && lv >= 1) {
                        drum(s, Drum.KICK, if (soft) 0.5f else 0.85f)
                        for (q in 1..2) if (q < bar.len) { drum(s + q, if (soft) Drum.SHAKER else Drum.HAT, if (soft) 0.5f else 0.6f); if (lv == 2) drum(s + q, Drum.CLAP, if (soft) 0.4f else 0.7f) }
                        if (lv == 2 && !soft) drum(s + 2f.coerceAtMost(bar.len - 1f), Drum.SNARE, 0.4f)
                        if (lv == 2) drum(s, Drum.RIDE, if (soft) 0.25f else 0.35f)
                    }
                    // la mesure tenue (« joyeux anniversaire, cher… ») : roulement doux qui relance
                    if (bar.len > 3f && !soft) for (q in 0 until 4) drum(e - 1f + q * 0.25f, Drum.SNARE, 0.18f + q * 0.09f)
                }
                Groove.SIX_EIGHT -> {
                    val order = intArrayOf(0, 2, 3, 1, 2, 3)
                    for (k in 0 until 6) { val p = k * 0.5f; if (p < bar.len) spanAt(s + p)?.let { sp -> pick(s + p, sp, order[k], if (k % 3 == 0) 0.78f else 0.5f, 1.5f) } }
                    if (lv >= 1) {
                        drum(s, Drum.KICK, 0.75f); drum(s + 1.5f, if (lv == 1) Drum.RIM else Drum.SNARE, 0.5f)
                        for (k in 0 until 6) drum(s + k * 0.5f, Drum.HAT, if (k % 3 == 0) 0.45f else 0.22f)
                    }
                    if (lv == 2) { drum(s, Drum.CLAP, 0.45f); drum(s + 1.5f, Drum.CLAP, 0.65f) }
                }
                Groove.ELISE -> {
                    // la main gauche de Beethoven : grave, quinte, octave — à la guitare
                    for (sp in inBar) {
                        val r = 36 + sp.chord!!.root
                        val root = if (r < 40) r + 12 else r
                        for ((k, st) in intArrayOf(0, 7, 12).withIndex()) ev.add(BandEvent(sp.start + k * 0.5f, Part.GUITAR, root + st, 0.75f - 0.06f * k, 3f))
                    }
                    if (lv >= 1 && inBar.isNotEmpty()) { drum(s, Drum.KICK, 0.45f); drum(s + 1f, Drum.SHAKER, 0.42f); drum(s + 2f, Drum.SHAKER, 0.42f) }
                    if (lv == 2) { if (inBar.isNotEmpty()) drum(s, Drum.RIDE, 0.3f); drum(s + 1f, Drum.CLAP, 0.35f); drum(s + 2f, Drum.CLAP, 0.35f) }
                }
            }
            // relance avant une nouvelle phrase
            val nextPhrase = at.indexOfFirst { it >= e - 1e-3f }.let { if (it < 0) phrase else phraseOf(it) }
            if (groove == Groove.POP && lv >= 1 && nextPhrase != phrase && bar.len >= 4f) for (q in 1 until 4) drum(e - 1f + q * 0.25f, Drum.SNARE, 0.2f + q * 0.1f)
        }

        // accord final, tous ensemble, sur la tonique
        val home = spans.last { it.chord != null }
        val ch = home.chord!!
        ev.add(BandEvent(total, Part.BASS, bassNote(ch), 1f, 8f))
        val vo = voicing(home)
        for (k in vo.indices) ev.add(BandEvent(total, Part.GUITAR, vo[k], 0.8f, 8f, k * 0.03f))
        ev.add(BandEvent(total, Part.GUITAR, vo.last() + ((1..12).first { ch.has(vo.last() + it) }), 0.75f, 8f, vo.size * 0.03f))
        drum(total, Drum.KICK, 0.95f); drum(total, Drum.CRASH, if (groove == Groove.POP || groove == Groove.WALTZ) 0.8f else 0.4f)
        return ev.sortedWith(compareBy({ it.beat }, { it.part.ordinal }))
    }

    companion object {
        /** Morceau sans grille écrite : un accord de tonique tenu (jamais de fausse note, jamais de plantage). */
        private fun defaultChart(song: LearnSong): String {
            val root = "C C D D E F F G G A Bb B".split(' ')[song.notes.last() % 12]
            return "$root:${song.beats.sum()}"
        }
        fun hasChart(id: String): Boolean = id in CHARTS
    }
}
