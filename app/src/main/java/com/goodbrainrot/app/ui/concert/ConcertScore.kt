package com.goodbrainrot.app.ui.concert

import com.goodbrainrot.app.ui.LearnSong
import com.goodbrainrot.app.ui.noteToMidi
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

// ===========================================================================
// Le concert — la partition de l'orchestre (du calcul pur, vérifié par ConcertScoreTest).
//
// L'enfant joue la mélodie ; tout le reste est écrit ici, morceau par morceau : une grille d'accords et un contre-chant
// choisis à la main, puis la basse, les cordes et les balais tirés de cette grille et du caractère du morceau.
// Le groupe joue une courte introduction (la dernière phrase), s'étoffe phrase après phrase, et finit par une vraie coda.
// ===========================================================================

/** WIND : la clarinette ou l'accordéon ; CHIME : quelques notes de glockenspiel ; CROWD : le public. */
enum class Part { BASS, GUITAR, DRUMS, CROWD, WIND, CHIME }

/**
 * Batterie, petites percussions et public ; [BandEvent.note] porte le rang pour ces pupitres. [file] : nom des
 * enregistrements ; [shows] : le geste que l'on voit sur scène.
 */
enum class Drum(val file: String, shows: Drum? = null) {
    KICK("kick"), SNARE("snare"), HAT("hatfoot"), RIM("stick"), SHAKER("shaker"), CRASH("crash"), CLAP("claps"),
    STIR("stir", SHAKER), BRUSH_HAT("hat", SHAKER), TAMBOURINE("tambourine", SHAKER), BELLS("sleigh", SHAKER), TRIANGLE("triangle", SHAKER), SNAP("snap", CLAP);
    val shows: Drum = shows ?: this
}

/** Les instruments enregistrés (assets/concert/<dossier>). */
enum class Inst(val folder: String) {
    PIANO("piano"), XYLOPHONE("xylophone"), VIBES("vibes"), GLOCK("glock"), BASS("bass"),
    ARCHTOP("archtop"), NYLON("nylon"), UKULELE("ukulele"), ACCORDION("accordion"), CLARINET("clarinet")
}

/** Couleur du groupe : trio de balais et clarinette, pique-nique au ukulélé et à l'accordéon, ou berceuse à la guitare nylon. */
enum class Colour(val strings: Inst, val wind: Inst) { BRUSHES(Inst.ARCHTOP, Inst.CLARINET), PICNIC(Inst.UKULELE, Inst.ACCORDION), NIGHT(Inst.NYLON, Inst.CLARINET) }

/**
 * Un son de l'orchestre au temps [beat]. [note] : hauteur MIDI ou rang dans [Drum]. [spread] : retard en secondes (les
 * cordes d'un accord gratté ne partent pas ensemble). [len] : durée en temps avant l'étouffoir. [string] : corde jouée.
 */
class BandEvent(val beat: Float, val part: Part, val note: Int, val vel: Float, val len: Float = 4f, val spread: Float = 0f, val string: Int = 0)

/** Un accord : fondamentale (0 = do), notes au-dessus d'elle. */
class Chord(val name: String, val root: Int, val tones: IntArray) {
    fun has(midi: Int): Boolean = tones.any { (root + it) % 12 == midi % 12 }
    val minor: Boolean get() = tones[1] == 3

    companion object {
        private val PC = mapOf('C' to 0, 'D' to 2, 'E' to 4, 'F' to 5, 'G' to 7, 'A' to 9, 'B' to 11)
        private val NAMES = "C Db D Eb E F Gb G Ab A Bb B".split(' ')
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
        fun of(root: Int, kind: String): Chord = parse(NAMES[(root + 24) % 12] + kind)!!
    }
}

/** Caractère de l'accompagnement. */
enum class Groove { POP, LULLABY, WALTZ, CRADLE, SIX_EIGHT, ELISE }

/** Un accord de la grille : du temps [start] au temps [end]. */
class ChordSpan(val start: Float, val end: Float, val chord: Chord?)

/** Une mesure : de [start] à [start] + [len]. */
class Bar(val start: Float, val len: Float)

/**
 * Grille d'un morceau : « | » sépare les mesures, chaque accord dit sa durée en temps ; [passes] : fois jouées.
 * [answer] : le contre-chant, écrit sous la mélodie du piano (une octave plus haut derrière le xylophone, sauf [fixed]).
 */
private class Chart(val groove: Groove, val colour: Colour, val passes: List<String>, val answer: String, val fixed: Boolean = false)

private val CHARTS: Map<String, Chart> = mapOf(
    "au_clair" to Chart(Groove.LULLABY, Colour.NIGHT, listOf("C:3 G:1 | C:2 G:2 | C:2 G7:2 | C:4 | C:4 | Am:2 G:2 | C:2 G7:2 | C:4"),
        "-:8 | E3:2 F3:2 E3:2 G3:2 | G3:3 B3 C4:2 B3:2 | G3:2 F3:2 E3:4"),
    // une seule phrase chantée : le groupe la fait jouer deux fois, la seconde avec tout l'orchestre
    "twinkle" to Chart(Groove.LULLABY, Colour.NIGHT, listOf("C:4 | F:2 C:2 | F:2 C:2 | G7:2 C:2", "C:4 | F:2 C:2 | F:2 Am:2 | G7:2 C:2"),
        "-:8 | A3:2 G3:2 F3:2 E3:2 | E3:2 G3:2 C4 A3 G3:2 | A3:2 C4:2 B3:2 G3:2"),
    "mary" to Chart(Groove.POP, Colour.PICNIC, listOf("C:4 | C:4 | G7:4 | C:4 | C:4 | Am:4 | G7:4 | C:4"),
        "-:6 G3 A3 | B3:2 G3:2 E3:2 G3:2 | G3:2 E3:2 C4:2 A3:2 | B3:2 G3:2 E3:2 G3 E3"),
    // un canon : la clarinette entre deux mesures après l'enfant, avec le même air
    "frere" to Chart(Groove.POP, Colour.BRUSHES, listOf("C:1 G:1 C:2 | C:1 G:1 Am:2 | C:1 G7:1 C:2 | C:1 G7:1 C:2 | C:1 G7:1 C:2 | C:1 G7:1 C:2 | C:1 G:1 C:2 | C:1 G:1 C:2"),
        "-:8 | C4 D4 E4 C4 C4 D4 E4 C4 | E4 F4 G4:2 E4 F4 G4:2 | G4:.5 A4:.5 G4:.5 F4:.5 E4 C4 G4:.5 A4:.5 G4:.5 F4:.5 E4 C4", fixed = true),
    "ode" to Chart(Groove.POP, Colour.BRUSHES, listOf("C:4 | G7:4 | Am:4 | C:2 G:2 | C:4 | G7:4 | F:2 G:1 C:1 | G7:2 C:2"),
        "-:8 | A3:2 B3 C4 C4:2 B3:2 | G3:2 A3 C4 B3:2 C4 B3 | A3:2 B3 G3 F3:2 E3:2"),
    "old_mac" to Chart(Groove.POP, Colour.PICNIC, listOf("F:4 | Bb:2 F:2 | F:2 C7:2 | F:4 | F:4 | Bb:2 F:2 | F:2 C7:2 | F:3"),
        "-:6 F3 A3 | C4:2 A#3:2 A3:2 F3 - | A3:4 A#3:2 A3:2 | C4:2 A#3:2 A3:3"),
    "london" to Chart(Groove.POP, Colour.PICNIC, listOf("C:4 | C:4 | G7:4 | C:4 | C:4 | C:4 | G7:4 | C:4"),
        "-:6 E3 G3 | G3:2 B3:2 C4:2 G3:2 | C4:4 G3:2 E3:2 | F3:2 B3:2 C4 G3 E3:2"),
    "jingle" to Chart(Groove.POP, Colour.PICNIC, listOf("C:4 | C:4 | C:4 | C:2 C7:2 | F:4 | F:1 C:3 | G7:4 | C:4"),
        "-:6 G3 C4 | G3:2 E3:2 G3:2 A#3:2 | A3:2 C4:2 A3 G3:3 | B3:2 G3:2 E3:2 G3 E3"),
    // un canon, lui aussi
    "row" to Chart(Groove.SIX_EIGHT, Colour.PICNIC, listOf("C:3 | C:3 | C:3 | C:3 | C:3 | C:3 | G7:3 | C:3"),
        "-:6 | C4:1.5 C4:1.5 C4 D4:.5 E4:1.5 | E4 D4:.5 E4 F4:.5 G4:3 | B3:1.5 G3:1.5 E3:3", fixed = true),
    "brahms" to Chart(Groove.CRADLE, Colour.NIGHT, listOf("-:1 | C:3 | C:3 | C:1 G:2 | F:1 C:2 | G7:3 | G7:3 | G7:3 | C:3"),
        "-:7 | E4 D4:2 C4:3 | B3:3 D4:3 | D4:2 F4 E4:3"),
    // la sixième mesure a quatre temps : on tient la note sur le prénom, comme tout le monde
    "birthday" to Chart(Groove.WALTZ, Colour.PICNIC, listOf("-:1 | C:3 | G7:3 | G7:3 | C:3 | C:3 | G:1 F:3 | C:2 G7:1 | C:2"),
        "-:7 | F4:3 E4:2 - | E4 G3:2 D4 C4:3 | G3:2 F3 E3:2"),
    "elise" to Chart(Groove.ELISE, Colour.NIGHT, listOf("-:1 | -:3 | Am:3 | E:3 | Am:3 | -:3 | Am:3 | E:3 | Am:3"),
        "-:16 | A3:3 G#3:3 A3:3")
)

/** Positions de vraies mains, de la corde grave à la corde aiguë. */
private val GUITAR = mapOf(
    "C" to intArrayOf(48, 52, 55, 60, 64), "G" to intArrayOf(43, 47, 50, 55, 59, 67), "G7" to intArrayOf(43, 47, 50, 55, 59, 65), "Am" to intArrayOf(45, 52, 57, 60, 64),
    "F" to intArrayOf(41, 48, 53, 57, 60, 65), "Fm" to intArrayOf(41, 48, 53, 56, 60, 65), "Bb" to intArrayOf(46, 53, 58, 62, 65), "Bbm" to intArrayOf(46, 53, 58, 61, 65),
    "C7" to intArrayOf(48, 52, 58, 60, 64), "E" to intArrayOf(40, 47, 52, 56, 59, 64), "E7" to intArrayOf(40, 47, 50, 56, 59, 64), "Dm" to intArrayOf(50, 57, 62, 65))
private val UKULELE = mapOf(
    "C" to intArrayOf(67, 60, 64, 72), "G" to intArrayOf(67, 62, 67, 71), "G7" to intArrayOf(67, 62, 65, 71), "Am" to intArrayOf(69, 60, 64, 69),
    "F" to intArrayOf(69, 60, 65, 69), "Fm" to intArrayOf(68, 60, 65, 68), "Bb" to intArrayOf(70, 62, 65, 70), "Bbm" to intArrayOf(70, 61, 65, 70),
    "C7" to intArrayOf(67, 60, 64, 70), "E" to intArrayOf(68, 64, 68, 71), "E7" to intArrayOf(68, 62, 64, 71), "Dm" to intArrayOf(69, 62, 65, 69))

/**
 * Morceau prêt pour la scène : la mélodie de l'enfant (répétée s'il le faut) et tout ce que joue l'orchestre.
 * [xylophone] : les lames sonnent une octave au-dessus du piano, le contre-chant monte avec elles.
 */
class ConcertScore(val song: LearnSong, val xylophone: Boolean = false, colour: Colour? = null) {
    private val chart = CHARTS[song.id] ?: Chart(Groove.POP, Colour.BRUSHES, listOf(defaultChart(song)), "-:${song.beats.sum()}")
    val groove = chart.groove
    val colour = colour ?: chart.colour
    val passes = chart.passes.size

    /** Notes de l'enfant, dans l'ordre, et le temps où chacune tombe. */
    val notes = IntArray(song.size * passes) { song.notes[it % song.size] }
    val at = FloatArray(notes.size)
    /** Durée de la mélodie, en temps ; la coda commence là. */
    val total: Float

    val spans: List<ChordSpan>
    val bars: List<Bar>
    val events: List<BandEvent>
    /** Ce que le groupe joue avant l'enfant, de 0 à [introBeats]. */
    val intro: List<BandEvent>
    val introBeats: Float
    /** Temps du dernier accord. */
    val end: Float
    /** Temps d'une mesure ordinaire. */
    val meter: Int = when (groove) { Groove.POP, Groove.LULLABY -> 4; else -> 3 }
    /** La tonique : le morceau finit chez lui. */
    val home: Chord

    private val rnd = java.util.Random(song.id.hashCode().toLong())
    private val shapes = if (this.colour == Colour.PICNIC) UKULELE else GUITAR
    /** Un rien de balancement : la croche faible tombe un peu tard. */
    private val swing = if (groove == Groove.POP) 0.055f else 0f

    /** La gamme du morceau. */
    private val scale: Set<Int> by lazy { (if (home.minor) intArrayOf(0, 2, 3, 5, 7, 8, 11) else intArrayOf(0, 2, 4, 5, 7, 9, 11)).map { (it + home.root) % 12 }.toSet() }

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
        home = spans.last { it.chord != null }.chord!!
        // l'introduction : les deux dernières mesures, moins la place de la levée
        val two = bars.takeLast(2); val lift = if (bars.first().len < meter) bars.first().len else 0f
        var n = two[0].len + two[1].len
        val over = (n + lift) % meter
        if (over > 1e-3f) n += if (over > lift + 1e-3f) meter - over else -over
        introBeats = n
        end = total + if (meter == 4 && groove == Groove.POP) 2f else 3f
        intro = introduction(two)
        events = arrange()
    }

    val phrases: Int get() = song.phraseEnds.size * passes
    /** Phrase (toutes reprises comprises) de la note [i]. */
    fun phraseOf(i: Int): Int = (i / song.size) * song.phraseEnds.size + song.phraseOf(i % song.size)

    fun chordAt(beat: Float): Chord? = spans.firstOrNull { beat >= it.start - 1e-3f && beat < it.end - 1e-3f }?.chord
    /** L'accord qui sonne au temps [beat], ou le premier qui viendra (pendant une levée). */
    fun chordNear(beat: Float): Chord = chordAt(beat) ?: spans.lastOrNull { it.end <= beat + 1e-3f && it.chord != null }?.chord
        ?: spans.first { it.chord != null }.chord!!

    /** Étoffe de l'orchestre à la phrase [k] : 0 basse et cordes, 1 percussions légères, 2 tout le monde. */
    fun levelOf(k: Int): Int {
        val f = if (phrases <= 1) 1f else k.toFloat() / (phrases - 1)
        return when { f < 0.2f -> 0; f < 0.5f -> 1; else -> 2 }
    }
    private fun levelAt(beat: Float): Int = levelOf(phraseAt(beat))
    private fun phraseAt(beat: Float): Int { val i = at.indexOfFirst { it >= beat - 1e-3f }; return phraseOf(if (i < 0) notes.size - 1 else i) }

    /** Force de la note [i] de l'enfant : une touche d'écran n'en a pas, le chant oui (temps forts, notes tenues, élan de la phrase). */
    fun melodyForce(i: Int): Float {
        val b = at[i]; val bar = bars.lastOrNull { it.start <= b + 1e-3f } ?: bars.first()
        val p = b - bar.start
        val beat = when { p < 1e-3f -> 0.10f; meter == 4 && abs(p - 2f) < 1e-3f -> 0.05f; p % 1f > 1e-3f -> -0.08f; else -> 0f }
        val long = if (song.beats[i % song.size] >= 2f) 0.05f else 0f
        return (0.60f + beat + long + arc(b) + 0.05f * levelAt(b)).coerceIn(0.4f, 0.95f)
    }
    /** L'élan d'une phrase : elle monte vers son milieu et retombe. */
    private fun arc(beat: Float): Float {
        val k = phraseAt(beat); val pass = k / song.phraseEnds.size; val q = k % song.phraseEnds.size
        val a = at[pass * song.size + song.phraseStart(q)]; val endI = pass * song.size + song.phraseEnds[q]
        val b = if (endI < at.size) at[endI] else total
        return 0.09f * sin(PI.toFloat() * ((beat - a) / (b - a)).coerceIn(0f, 1f))
    }

    // ------------------------------------------------------------------ l'accompagnement
    /** Fondamentale à la contrebasse, entre mi et ré (28 à 38 la feraient disparaître d'un haut-parleur de téléphone). */
    private fun bassNote(pc: Int): Int { var m = 24 + pc % 12; while (m < 31) m += 12; return m }
    /** Le pas qui mène à la basse suivante : le degré voisin, du côté d'où l'on vient. */
    private fun approach(from: Int, to: Int): Int = (listOf(to - 1, to - 2, to + 1, to + 2)).filter { it % 12 in scale && it != from && it in 28..48 }.minByOrNull { abs(it - from) * 10 + (if (it < to) 0 else 3) } ?: to
    /** Une note de l'accord autour de [root], à [semis] demi-tons, sans jamais quitter le bon registre. */
    private fun around(root: Int, semis: Int): Int { val m = root + semis; return if (m > 46) m - 12 else m }

    private inner class Writer(val out: ArrayList<BandEvent>, val shift: Float) {
        private fun human(v: Float, by: Float = 0.05f) = (v * (1f + rnd.nextGaussian().toFloat().coerceIn(-2f, 2f) * by)).coerceIn(0.05f, 1f)
        fun add(b: Float, part: Part, note: Int, v: Float, len: Float = 4f, spread: Float = 0f, string: Int = 0) { out.add(BandEvent(b + shift, part, note, human(v), len, spread, string)) }
        fun drum(b: Float, d: Drum, v: Float) = add(b, if (d == Drum.CLAP || d == Drum.SNAP) Part.CROWD else Part.DRUMS, d.ordinal, v)
        private fun shape(ch: Chord): IntArray = shapes[ch.name] ?: (43..64).filter { ch.has(it) }.let { l -> intArrayOf(l[0], l[l.size / 2 - 1], l[l.size / 2], l.last()) }

        /** Un accord gratté. [low]..[high] : étendue des notes gardées ; vers le haut, la main n'attrape que les cordes aiguës. */
        fun strum(b: Float, ch: Chord, v: Float, up: Boolean = false, len: Float = 4f, low: Int = 0, high: Int = 99, speed: Float = 0.011f) {
            val all = shape(ch); var strings = all.indices.filter { all[it] in low..high }
            if (up) strings = strings.takeLast(3).reversed()
            var t = 0f
            for ((k, q) in strings.withIndex()) {
                add(b, Part.GUITAR, all[q], v * (if (up) 0.78f else 1f) * (1f - 0.05f * k), len, t, q)
                t += speed * (0.8f + rnd.nextFloat() * 0.45f)
            }
        }
        /** Une corde pincée : la [k]ième de la position (0 : la basse). */
        fun pick(b: Float, ch: Chord, k: Int, v: Float, len: Float = 3f, from: Int = 50) {
            val all = shape(ch); val upper = all.indices.filter { it > 0 && all[it] >= from }
            val q = if (k == 0) 0 else upper[(k - 1).coerceAtMost(upper.size - 1)]
            add(b, Part.GUITAR, all[q], v, len, 0f, q)
        }

        /** Une mesure de tout le groupe, de [s] sur [len] temps, à l'étoffe [lv] ; [next] : l'accord d'après. */
        fun bar(s: Float, len: Float, lv: Int, inBar: List<ChordSpan>, next: Chord?) {
            fun at(b: Float) = inBar.firstOrNull { b >= it.start - 1e-3f && b < it.end - 1e-3f }?.chord
            for ((i, sp) in inBar.withIndex()) bass(sp, lv, if (i + 1 < inBar.size) inBar[i + 1].chord else next)
            if (inBar.isEmpty()) return
            val off = 0.5f + swing
            when (groove) {
                Groove.POP -> if (colour == Colour.PICNIC) {
                    // ukulélé : bas, bas-haut, haut-bas-haut
                    val pat = if (lv == 0) floatArrayOf(0f, 2f, 3.5f) else floatArrayOf(0f, 1f, 1.5f, 2.5f, 3f, 3.5f)
                    for (p in pat) if (p < len) at(s + p)?.let { ch ->
                        val up = p % 1f != 0f
                        strum(s + (if (up) p - 0.5f + off else p), ch, when { p == 0f -> 0.72f; up -> 0.50f; p == 1f || p == 3f -> 0.78f; else -> 0.62f }, up, if (lv == 0) 2f else if (p == 1f || p == 3f) 0.42f else 0.9f, speed = 0.009f)
                    }
                    val sh = if (song.id == "jingle") Drum.BELLS else Drum.SHAKER
                    for (q in 0 until len.toInt()) {
                        drum(s + q, sh, if (q % 2 == 1) 0.62f else 0.44f); if (lv >= 1) drum(s + q + off, sh, 0.32f)
                        if (q % 2 == 0) { if (lv >= 1) drum(s + q, Drum.KICK, if (q == 0) 0.74f else 0.6f) }
                        else { if (lv >= 1) drum(s + q, Drum.TAMBOURINE, 0.5f); if (lv == 2) { drum(s + q, Drum.CLAP, 0.7f); drum(s + q, Drum.SNARE, 0.45f) } }
                    }
                    if (lv == 2 && len > 2.5f) drum(s + 1f + off, Drum.KICK, 0.42f)
                } else {
                    // guitare jazz : l'accord respire, puis la « pompe », puis quatre temps feutrés
                    when (lv) {
                        0 -> for (p in floatArrayOf(0f, 2f)) if (p < len) at(s + p)?.let { strum(s + p, it, if (p == 0f) 0.58f else 0.5f, len = 1.95f, low = 45, high = 64, speed = 0.016f) }
                        1 -> for (q in 0 until len.toInt()) at(s + q)?.let { if (q % 2 == 0) pick(s + q, it, if (q == 0) 0 else 1, 0.5f, 0.95f) else strum(s + q, it, 0.6f, len = 0.38f, low = 50, high = 64) }
                        else -> {
                            for (q in 0 until len.toInt()) at(s + q)?.let { strum(s + q, it, if (q % 2 == 1) 0.68f else 0.5f, len = if (q % 2 == 1) 0.42f else 0.7f, low = 50, high = 65) }
                            if (len >= 4f) at(s + 3f)?.let { strum(s + 3f + off, it, 0.42f, up = true, len = 0.4f, low = 50, high = 65) }
                        }
                    }
                    for (q in 0 until len.toInt()) {
                        if (lv >= 1 || q % 2 == 1) drum(s + q, Drum.STIR, if (q % 2 == 1) 0.6f else 0.42f)
                        if (q % 2 == 1) { drum(s + q, Drum.HAT, 0.3f + 0.08f * lv); if (lv >= 1) drum(s + q, Drum.SNARE, 0.34f + 0.16f * (lv - 1)); if (lv == 2) drum(s + q, Drum.CLAP, 0.55f) }
                        else if (lv >= 1) drum(s + q, Drum.KICK, if (q == 0) 0.52f + 0.1f * lv else 0.44f + 0.1f * lv)
                        if (lv == 2) { drum(s + q, Drum.BRUSH_HAT, if (q % 2 == 1) 0.5f else 0.36f); if (q % 2 == 1) { drum(s + q + off, Drum.BRUSH_HAT, 0.3f); drum(s + q + off, Drum.SNARE, 0.22f) } }
                    }
                }
                Groove.LULLABY -> {
                    // arpège régulier de la main droite : pouce, index, majeur, annulaire et retour
                    val order = intArrayOf(0, 1, 2, 3, 2, 1, 2, 1)
                    for (k in 0 until (len * 2).toInt()) { if (lv == 0 && k % 2 == 1) continue
                        at(s + k * 0.5f)?.let { ch ->
                            val fresh = inBar.any { abs(it.start - s - k * 0.5f) < 1e-3f }
                            if (colour == Colour.PICNIC) { if (k % 2 == 0) strum(s + k * 0.5f, ch, if (k % 4 == 0) 0.55f else 0.42f, len = 1f, speed = 0.018f) }
                            else pick(s + k * 0.5f, ch, if (fresh) 0 else if (lv == 0) order[k].coerceAtLeast(1) else order[k], if (k % 4 == 0) 0.62f else 0.46f, 2.2f)
                        } }
                    if (lv >= 1) for (q in 0 until len.toInt()) drum(s + q, Drum.STIR, if (q % 2 == 1) 0.42f else 0.3f)
                    if (lv == 2) for (q in 0 until len.toInt()) { if (q % 2 == 1) { drum(s + q, Drum.SNAP, 0.5f); drum(s + q, Drum.HAT, 0.3f) } else drum(s + q, Drum.KICK, 0.42f) }
                }
                Groove.WALTZ -> {
                    for (q in 1..2) if (q < len) at(s + q)?.let { strum(s + q, it, if (q == 1) 0.62f else 0.54f, len = 0.5f, low = 50, high = 72) }
                    if (lv == 0) at(s)?.let { strum(s, it, 0.5f, len = 0.95f, low = 45, high = 72) }
                    for (q in 1..2) if (q < len) drum(s + q, Drum.SHAKER, if (q == 1) 0.5f else 0.4f)
                    if (lv >= 1) { drum(s, Drum.KICK, 0.66f); for (q in 1..2) if (q < len) drum(s + q, Drum.TAMBOURINE, 0.4f) }
                    if (lv == 2) for (q in 1..2) if (q < len) { drum(s + q, Drum.CLAP, if (q == 1) 0.6f else 0.5f); drum(s + q, Drum.SNARE, 0.34f) }
                    // la mesure tenue (« joyeux anniversaire, cher… ») : un roulement doux qui relance
                    if (len > 3f) for (q in 0 until 4) drum(s + len - 1f + q * 0.25f, Drum.SNARE, 0.22f + q * 0.1f)
                }
                Groove.CRADLE -> {
                    for (k in 0 until (len * 2).toInt()) { if (lv == 0 && k % 2 == 1) continue
                        at(s + k * 0.5f)?.let { ch -> if (inBar.any { abs(it.start - s - k * 0.5f) < 1e-3f }) pick(s + k * 0.5f, ch, 0, 0.55f, 2.5f) else pick(s + k * 0.5f, ch, intArrayOf(1, 1, 2, 3, 2, 1)[k % 6], 0.42f, 2f) } }
                    if (lv >= 1) for (q in 1..2) if (q < len) drum(s + q, Drum.STIR, 0.32f)
                    if (lv == 2) { drum(s, Drum.KICK, 0.36f); if (len > 2f) drum(s + 2f, Drum.SNAP, 0.4f) }
                }
                Groove.SIX_EIGHT -> {
                    for (k in 0 until 6) { val p = k * 0.5f; if (p < len) at(s + p)?.let { ch ->
                        if (colour == Colour.PICNIC) { if (k % 3 != 1) strum(s + p, ch, if (k % 3 == 0) 0.7f else 0.48f, up = k % 3 == 2, len = if (k % 3 == 0) 0.9f else 0.45f) }
                        else pick(s + p, ch, intArrayOf(0, 1, 2, 1, 3, 2)[k], if (k % 3 == 0) 0.62f else 0.45f, 1.5f) } }
                    for (k in 0 until 6) if (k * 0.5f < len && (lv >= 1 || k % 3 == 0)) drum(s + k * 0.5f, Drum.SHAKER, if (k % 3 == 0) 0.55f else 0.3f)
                    if (lv >= 1) { drum(s, Drum.KICK, 0.66f); drum(s + 1.5f, Drum.TAMBOURINE, 0.5f) }
                    if (lv == 2) { drum(s + 1.5f, Drum.CLAP, 0.62f); drum(s + 1.5f, Drum.SNARE, 0.4f); drum(s + 2.5f, Drum.KICK, 0.4f) }
                }
                Groove.ELISE -> {
                    // la main gauche de Beethoven : grave, quinte, octave
                    for (sp in inBar) { val r = 36 + sp.chord!!.root; val root = if (r < 40) r + 12 else r
                        for ((k, st) in intArrayOf(0, 7, 12).withIndex()) add(sp.start + k * 0.5f, Part.GUITAR, root + st + (if (colour != Colour.PICNIC) 0 else if (root <= 40) 24 else 12), 0.62f - 0.06f * k, 3f, 0f, k) }
                    if (lv >= 1) { drum(s + 1f, Drum.STIR, 0.3f); drum(s + 2f, Drum.STIR, 0.3f) }
                    if (lv == 2) { drum(s, Drum.KICK, 0.36f); drum(s + 2f, Drum.SNAP, 0.36f) }
                }
            }
        }

        private fun bass(sp: ChordSpan, lv: Int, next: Chord?) {
            val ch = sp.chord ?: return; val d = sp.end - sp.start; val r = bassNote(ch.root)
            val third = if (ch.minor) 3 else 4
            val to = if (next == null) r else bassNote(next.root)
            fun put(p: Float, n: Int, v: Float, l: Float) = add(sp.start + p, Part.BASS, n, v, l)
            val fifth = if (r + 7 > 43) r - 5 else r + 7
            when {
                groove == Groove.SIX_EIGHT -> { put(0f, r, 0.74f, 1.35f); if (d >= 3f) put(1.5f, fifth, 0.6f, 1.35f) }
                meter == 3 -> { val long = groove == Groove.CRADLE || groove == Groove.ELISE
                    put(0f, if (sp.start.roundToInt() / 3 % 2 == 1 && lv > 0 && !long && spans.any { it.end == sp.start && it.chord?.root == ch.root }) fifth else r, if (d < 2f) 0.62f else 0.72f, d * (if (long) 0.95f else 0.6f)) }
                d < 2f -> put(0f, r, 0.68f, d * 0.92f)
                lv == 0 || groove == Groove.LULLABY -> { put(0f, r, 0.7f, if (d >= 4f) 1.9f else d * 0.95f); if (d >= 4f) put(2f, fifth, 0.58f, 1.7f) }
                d < 3f -> { put(0f, r, 0.76f, 0.94f); put(1f, if (to == r) fifth else approach(r, to), 0.6f, 0.9f) }
                lv == 1 -> { put(0f, r, 0.76f, 1.8f); put(2f, fifth, 0.66f, if (d >= 4f) 0.95f else 0.9f); if (d >= 4f) put(3f, if (to == r) around(r, third) else approach(fifth, to), 0.55f, 0.9f) }
                else -> {
                    // la basse marche : une note par temps, et la dernière mène à l'accord suivant
                    val a = around(r, third); val b = if (a < r) r - 5 else fifth
                    put(0f, r, 0.8f, 0.94f); put(1f, a, 0.64f, 0.92f); put(2f, b, 0.72f, 0.94f)
                    if (d >= 4f) put(3f, if (to == r) a else approach(b, to), 0.62f, 0.9f)
                }
            }
        }

        /** Le contre-chant ou un air, lié, depuis le temps [b] ; [gain] par rapport au jeu ordinaire. */
        fun line(b: Float, notes: List<Pair<Int, Float>>, up: Int, v: Float) {
            var t = b
            for ((k, n) in notes.withIndex()) {
                val last = k + 1 == notes.size || notes[k + 1].first < 0
                if (n.first >= 0) add(t, Part.WIND, n.first + up, v + (if ((t % meter) < 1e-3f) 0.05f else 0f), n.second * (if (last) 0.86f else 0.985f))
                t += n.second
            }
        }
        fun chimes(b: Float, ch: Chord, count: Int, step: Float, v: Float) { val up = (79..100).filter { ch.has(it) }; for (k in 0 until count) add(b + k * step, Part.CHIME, up[k.coerceAtMost(up.size - 1)], v * (1f - 0.08f * k)) }
    }

    private fun parseLine(s: String): List<Pair<Int, Float>> = s.trim().split(Regex("[\\s|]+")).map { t -> val p = t.split(':'); (if (p[0] == "-") -1 else noteToMidi(p[0])) to (if (p.size > 1) p[1].toFloat() else 1f) }

    private fun introduction(two: List<Bar>): List<BandEvent> {
        val ev = ArrayList<BandEvent>(); val from = two[0].start; val w = Writer(ev, -from)
        val lv = if (groove == Groove.POP || groove == Groove.SIX_EIGHT || groove == Groove.WALTZ) 1 else 0
        for ((k, bar) in two.withIndex()) w.bar(bar.start, bar.len, lv, spans.filter { it.start < bar.start + bar.len - 1e-3f && it.end > bar.start + 1e-3f && it.chord != null }, if (k == 0) chordAt(two[1].start) else home)
        // l'air des deux dernières mesures : l'enfant entend où l'on va
        val tune = notes.indices.filter { at[it] >= from - 1e-3f }.map { notes[it] to song.beats[it % song.size] }
        val lead = at[notes.indices.first { at[it] >= from - 1e-3f }] - from
        w.line(from + lead, tune, 0, 0.72f)
        // les baguettes comptent la dernière mesure
        val n = introBeats.toInt(); val count = minOf(meter, n)
        for (q in 0 until count) w.drum(from + n - count + q, Drum.RIM, if (q == 0) 0.6f else 0.5f)
        return reachable(ev).filter { it.beat < introBeats - 1e-3f }.sortedWith(ORDER)
    }

    /** Une ligne trop aiguë pour l'instrument à vent descend d'une octave, en entier : son dessin ne se casse pas. */
    private fun reachable(ev: List<BandEvent>): List<BandEvent> {
        val top = if (colour.wind == Inst.ACCORDION) 74 else 80
        return if (ev.none { it.part == Part.WIND && it.note > top }) ev else ev.map { if (it.part == Part.WIND) BandEvent(it.beat, it.part, it.note - 12, it.vel, it.len, it.spread, it.string) else it }
    }

    private fun arrange(): List<BandEvent> {
        val ev = ArrayList<BandEvent>(); val w = Writer(ev, 0f)
        var last = -1
        for ((k, bar) in bars.withIndex()) {
            val s = bar.start; val e = s + bar.len
            val inBar = spans.filter { it.start < e - 1e-3f && it.end > s + 1e-3f && it.chord != null }
            val lv = levelAt(s); val phrase = phraseAt(s)
            if (phrase != last && inBar.isNotEmpty() && last >= 0) {
                // une phrase qui s'ouvre : cymbale aux balais quand tout le monde entre, triangle pour les berceuses
                if (colour == Colour.NIGHT) w.drum(s, Drum.TRIANGLE, 0.4f) else if (lv == 2) w.drum(s, Drum.CRASH, if (levelOf(last) < 2) 0.62f else 0.4f)
            }
            last = phrase
            w.bar(s, bar.len, lv, inBar, if (k + 1 < bars.size) chordNear(bars[k + 1].start) else null)
            // relance avant une nouvelle phrase
            if (groove == Groove.POP && lv >= 1 && phraseAt(e) != phrase && e < total - 1e-3f && bar.len >= 4f) for (q in 1 until 4) w.drum(e - 1f + q * 0.25f, Drum.SNARE, 0.24f + q * 0.09f)
        }
        // le contre-chant, à partir de la deuxième phrase
        val answer = parseLine(chart.answer)
        check(abs(answer.sumOf { it.second.toDouble() } - total) < 1e-3) { "${song.id} : contre-chant de ${answer.sumOf { it.second.toDouble() }} temps pour $total" }
        w.line(0f, answer, if (xylophone && !chart.fixed) 12 else 0, 0.6f)
        // les notes tenues des berceuses scintillent
        if (colour == Colour.NIGHT) for (i in notes.indices) if (song.beats[i % song.size] >= 2f && levelAt(at[i]) >= 1) chordAt(at[i])?.let { w.chimes(at[i] + 1f, it, 2, 0.5f, 0.32f) }
        val tail = ArrayList<BandEvent>(); coda(Writer(tail, 0f)); val sung = reachable(ev) + reachable(tail)
        return sung.sortedWith(ORDER)
    }

    /** La coda : deux accords qui ramènent à la maison, puis le dernier, tous ensemble, qu'on laisse sonner. */
    private fun coda(w: Writer) {
        val r = home.root; val four = Chord.of(r + 5, if (home.minor) "m" else ""); val five = Chord.of(r + 7, if (home.minor) "" else "7")
        val steps = when (groove) {
            Groove.POP -> listOf(four to 1f, five to 1f)
            Groove.WALTZ -> listOf(five to 3f)
            Groove.LULLABY, Groove.CRADLE -> listOf(four to 1.5f, Chord.of(r + 5, "m") to 1.5f)
            else -> listOf(four to 1.5f, five to 1.5f)
        }
        var t = total; var lead = 59
        val soft = colour == Colour.NIGHT; val up = if (xylophone && !chart.fixed) 12 else 0
        for ((ch, d) in steps) {
            w.add(t, Part.BASS, bassNote(ch.root), 0.74f, d * 0.92f)
            if (soft) { w.pick(t, ch, 0, 0.55f, d); w.pick(t + 0.5f, ch, 1, 0.45f, d); w.pick(t + 1f, ch, 2, 0.45f, d) }
            else if (groove == Groove.WALTZ) { w.strum(t + 1f, ch, 0.62f, len = 0.5f, low = 50, high = 72); w.strum(t + 2f, ch, 0.6f, len = 0.5f, low = 50, high = 72) }
            else w.strum(t, ch, 0.7f, len = d * 0.9f, low = 45, high = 72)
            w.drum(t, if (soft) Drum.STIR else Drum.KICK, if (soft) 0.3f else 0.6f)
            // le contre-chant descend vers la tonique par la tierce de chaque accord
            lead = (53..67).filter { it % 12 == (ch.root + ch.tones[1]) % 12 }.minByOrNull { abs(it - lead) }!!
            w.add(t, Part.WIND, lead + up, 0.6f, d * 0.98f)
            t += d
        }
        if (!soft) for (q in 1 until 4) w.drum(end - 1f + q * 0.25f, Drum.SNARE, 0.26f + q * 0.09f)
        w.add(end, Part.BASS, bassNote(home.root), 0.84f, 8f)
        w.strum(end, home, if (soft) 0.56f else 0.76f, len = 8f, speed = if (soft) 0.05f else 0.028f)
        w.add(end, Part.WIND, (53..67).filter { it % 12 == (r + if (meter == 4 && groove == Groove.LULLABY || groove == Groove.CRADLE) 7 else 0) % 12 }.minByOrNull { abs(it - lead) }!! + up, 0.62f, 3f)
        w.chimes(end + 0.25f, home, if (soft) 3 else 4, 0.25f, 0.42f)
        w.drum(end, Drum.KICK, if (soft) 0.4f else 0.8f); w.drum(end, if (soft) Drum.TRIANGLE else Drum.CRASH, if (soft) 0.4f else 0.6f)
        if (!soft) w.drum(end, Drum.CLAP, 0.6f)
    }

    /** Notes de l'accord [ch] à pincer pendant une attente. */
    fun waitingNotes(ch: Chord): List<Int> { val low = if (colour == Colour.PICNIC) 60 else 48; return (low..low + 14).filter { ch.has(it) } }

    companion object {
        private val ORDER = compareBy<BandEvent>({ it.beat }, { it.part.ordinal })
        /** Morceau sans grille écrite : un accord de tonique tenu (jamais de fausse note, jamais de plantage). */
        private fun defaultChart(song: LearnSong): String {
            val root = "C C D D E F F G G A Bb B".split(' ')[song.notes.last() % 12]
            return "$root:${song.beats.sum()}"
        }
        fun hasChart(id: String): Boolean = id in CHARTS
    }
}
