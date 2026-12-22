package com.goodbrainrot.app.ui

import com.goodbrainrot.app.R
import kotlin.math.pow

/**
 * Musique › Apprentissage : les morceaux à apprendre note à note.
 *
 * Chaque mélodie est écrite en clair, note par note : « nom+octave[:durée en temps] » (durée 1 par défaut),
 * do4 = do du milieu du piano. « | » sépare les phrases chantées : la leçon les apprend une à une.
 * Le xylophone de l'appli a 8 lames (do → do, sans dièses) : ses morceaux restent
 * entre do4 et do5 et sonnent une octave plus haut, sur ses lames do5 → do6. Les morceaux du piano utilisent au
 * plus 10 touches différentes, et le clavier de la leçon n'en montre jamais plus de 20.
 *
 * Toutes ces mélodies sont du domaine public (airs traditionnels, Beethoven, Brahms, Hill, Pierpont…).
 * Le script .tmp/apercu (rendu audio de contrôle) relit ces chaînes : garder le format « ID = "…" ».
 */
enum class LearnInstrument(val key: String, val titleRes: Int, val iconRes: Int) {
    PIANO("piano", R.string.activity_piano, R.drawable.ic_piano),
    XYLOPHONE("xylophone", R.string.activity_xylophone, R.drawable.ic_xylophone);

    companion object {
        fun of(key: String?): LearnInstrument = entries.firstOrNull { it.key == key } ?: XYLOPHONE
    }
}

/**
 * Un morceau : identifiant stable (progression enregistrée), titre, notes MIDI et durées en temps, tempo, et
 * [level] de difficulté : 1 facile, 2 moyen, 3 difficile (nombre de notes, de touches différentes, taille des
 * sauts, répétitions, régularité du rythme).
 */
class LearnSong(val id: String, val titleRes: Int, score: String, val bpm: Int, val level: Int) {
    val notes: IntArray
    val beats: FloatArray

    /** Fin (exclue) de chaque phrase chantée, marquée « | » dans la partition ; la dernière vaut [size]. */
    val phraseEnds: IntArray

    init {
        val all = score.trim().split(Regex("\\s+"))
        val tokens = all.filter { it != "|" }
        notes = IntArray(tokens.size)
        beats = FloatArray(tokens.size)
        tokens.forEachIndexed { i, t ->
            val parts = t.split(':')
            notes[i] = noteToMidi(parts[0])
            beats[i] = if (parts.size > 1) parts[1].toFloat() else 1f
        }
        val ends = ArrayList<Int>()
        var k = 0
        for (t in all) { if (t == "|") { if (k > 0 && (ends.isEmpty() || ends.last() != k)) ends.add(k) } else k++ }
        if (ends.isEmpty() || ends.last() != tokens.size) ends.add(tokens.size)
        phraseEnds = ends.toIntArray()
    }

    val size: Int get() = notes.size

    /** Début de la phrase [k]. */
    fun phraseStart(k: Int): Int = if (k <= 0) 0 else phraseEnds[k - 1]

    /** Numéro de la phrase qui contient la note [i]. */
    fun phraseOf(i: Int): Int = phraseEnds.indexOfFirst { i < it }.let { if (it < 0) phraseEnds.size - 1 else it }

    /** Durée d'une note en millisecondes, au tempo du morceau. */
    fun noteMs(i: Int): Long = (beats[i] * 60000f / bpm).toLong()
}

private val NOTE_PC = mapOf('C' to 0, 'D' to 2, 'E' to 4, 'F' to 5, 'G' to 7, 'A' to 9, 'B' to 11)

/** « C4 » → 60, « D#5 » → 75. */
internal fun noteToMidi(name: String): Int {
    val pc = NOTE_PC[name[0]] ?: error("note inconnue : $name")
    val sharp = name.length > 2 && name[1] == '#'
    val octave = name.substring(if (sharp) 2 else 1).toInt()
    return (octave + 1) * 12 + pc + (if (sharp) 1 else 0)
}

internal fun learnMidiToFreq(midi: Int): Double = 440.0 * 2.0.pow((midi - 69) / 12.0)

private val WHITE_PCS = intArrayOf(0, 2, 4, 5, 7, 9, 11)

/** Rang d'une touche blanche depuis do-1 (−1 si la note est une touche noire). */
internal fun whiteIndex(midi: Int): Int {
    val i = WHITE_PCS.indexOf(midi % 12)
    return if (i < 0) -1 else (midi / 12) * 7 + i
}

/** Note MIDI de la touche blanche de rang [w] (inverse de [whiteIndex]). */
internal fun whiteIndexToMidi(w: Int): Int = (w / 7) * 12 + WHITE_PCS[w % 7]

// ---------------------------------------------------------------------------------------------
// Partitions (vérifiées note à note ; voir .tmp/apercu/apprentissage_melodies.txt)
// ---------------------------------------------------------------------------------------------

/** Au clair de la lune — les deux premières phrases (« …pour écrire un mot »). Do Ré Mi seulement. */
private const val AU_CLAIR =
    "C4 C4 C4 D4 E4:2 D4:2 | C4 E4 D4 D4 C4:4 | " +
    "C4 C4 C4 D4 E4:2 D4:2 | C4 E4 D4 D4 C4:4"

/** Ah ! vous dirai-je, maman / Twinkle Twinkle — première phrase. */
private const val TWINKLE =
    "C4 C4 G4 G4 A4 A4 G4:2 | F4 F4 E4 E4 D4 D4 C4:2"

/** Mary Had a Little Lamb — le couplet entier. */
private const val MARY =
    "E4 D4 C4 D4 E4 E4 E4:2 | D4 D4 D4:2 | E4 G4 G4:2 | " +
    "E4 D4 C4 D4 E4 E4 E4 | E4 D4 D4 E4 D4 C4:4"

/** Frère Jacques — sur le xylophone : « din, dan, don » monte au sol au lieu d'y descendre (le sol grave est hors des 8 lames). */
private const val FRERE_XYLO =
    "C4 D4 E4 C4 | C4 D4 E4 C4 | E4 F4 G4:2 | E4 F4 G4:2 | " +
    "G4:.5 A4:.5 G4:.5 F4:.5 E4 C4 | G4:.5 A4:.5 G4:.5 F4:.5 E4 C4 | " +
    "C4 G4 C4:2 | C4 G4 C4:2"

/** Frère Jacques — en entier sur le piano, avec « din, dan, don » (sol grave). */
private const val FRERE_FULL =
    "C4 D4 E4 C4 | C4 D4 E4 C4 | E4 F4 G4:2 | E4 F4 G4:2 | " +
    "G4:.5 A4:.5 G4:.5 F4:.5 E4 C4 | G4:.5 A4:.5 G4:.5 F4:.5 E4 C4 | " +
    "C4 G3 C4:2 | C4 G3 C4:2"

/** Ode à la joie (Beethoven, 9e symphonie) — les deux premières phrases. */
private const val ODE =
    "E4 E4 F4 G4 | G4 F4 E4 D4 | C4 C4 D4 E4 | E4:1.5 D4:.5 D4:2 | " +
    "E4 E4 F4 G4 | G4 F4 E4 D4 | C4 C4 D4 E4 | D4:1.5 C4:.5 C4:2"

/** Old MacDonald / Dans la ferme de Mathurin — en fa majeur (fa sol la, do grave : toutes sur les lames). */
private const val OLD_MAC =
    "F4 F4 F4 C4 D4 D4 C4:2 | A4 A4 G4 G4 F4:3 | " +
    "C4 F4 F4 F4 C4 D4 D4 C4:2 | A4 A4 G4 G4 F4:3"

/** London Bridge Is Falling Down — le couplet. */
private const val LONDON =
    "G4:1.5 A4:.5 G4 F4 E4 F4 G4:2 | D4 E4 F4:2 | E4 F4 G4:2 | " +
    "G4:1.5 A4:.5 G4 F4 E4 F4 G4:2 | D4:2 G4:2 E4 C4:3"

/** Jingle Bells / Vive le vent — le refrain (« …un traîneau », fin sur do). */
private const val JINGLE =
    "E4 E4 E4:2 E4 E4 E4:2 | E4 G4 C4:1.5 D4:.5 E4:4 | " +
    "F4 F4 F4:1.5 F4:.5 F4 E4 E4 | E4:.5 E4:.5 G4 G4 F4 D4 C4:4"

/** Row, Row, Row Your Boat — en 6/8 (une croche = un demi-temps). */
private const val ROW =
    "C4:1.5 C4:1.5 C4 D4:.5 E4:1.5 | E4 D4:.5 E4 F4:.5 G4:3 | " +
    "C5:.5 C5:.5 C5:.5 G4:.5 G4:.5 G4:.5 | E4:.5 E4:.5 E4:.5 C4:.5 C4:.5 C4:.5 | " +
    "G4 F4:.5 E4 D4:.5 C4:3"

/** Berceuse de Brahms (Wiegenlied, op. 49 n° 4) — première phrase, transposée en do. */
private const val BRAHMS =
    "E4:.5 E4:.5 G4:2 E4:.5 E4:.5 G4:2 | E4:.5 G4:.5 C5 B4:1.5 A4:.5 A4 G4 | D4:.5 E4:.5 " +
    "F4 D4 D4:.5 E4:.5 F4:2 | D4:.5 F4:.5 B4:.5 A4:.5 G4 B4 C5:3"

/** Joyeux anniversaire (Hill, « Good Morning to All », 1893) — en do : du sol grave au sol, sans touche noire. */
private const val BIRTHDAY =
    "G3:.75 G3:.25 A3 G3 C4 B3:2 | G3:.75 G3:.25 A3 G3 D4 C4:2 | " +
    "G3:.75 G3:.25 G4 E4 C4 B3 A3:2 | F4:.75 F4:.25 E4 C4 D4 C4:2"

/** Lettre à Élise (Beethoven) — le thème, main droite (9 touches, dont sol# et ré#). Double croche = un demi-temps. */
private const val ELISE =
    "E5:.5 D#5:.5 E5:.5 D#5:.5 E5:.5 B4:.5 D5:.5 C5:.5 A4:1.5 | C4:.5 E4:.5 A4:.5 " +
    "B4:1.5 | E4:.5 G#4:.5 B4:.5 C5:1.5 | E4:.5 E5:.5 D#5:.5 " +
    "E5:.5 D#5:.5 E5:.5 B4:.5 D5:.5 C5:.5 A4:1.5 | C4:.5 E4:.5 A4:.5 B4:1.5 | E4:.5 C5:.5 B4:.5 A4:3"

/**
 * Morceaux du xylophone, du plus facile au plus difficile. Faciles : 3 à 6 lames, pas par pas, phrases répétées ;
 * moyens : 25-30 notes, sauts de quarte/quinte ou rythme plus vif ; difficiles : sauts d'octave/de sixte, rythme
 * irrégulier (6/8, berceuse).
 */
val XYLOPHONE_SONGS: List<LearnSong> by lazy {
    listOf(
        LearnSong("au_clair", R.string.song_au_clair, AU_CLAIR, 100, 1),
        LearnSong("twinkle", R.string.song_twinkle, TWINKLE, 100, 1),
        LearnSong("mary", R.string.song_mary, MARY, 108, 1),
        LearnSong("frere", R.string.song_frere, FRERE_XYLO, 100, 2),
        LearnSong("ode", R.string.song_ode, ODE, 108, 2),
        LearnSong("old_mac", R.string.song_old_mac, OLD_MAC, 112, 2),
        LearnSong("london", R.string.song_london, LONDON, 104, 2),
        LearnSong("jingle", R.string.song_jingle, JINGLE, 116, 2),
        LearnSong("row", R.string.song_row, ROW, 92, 3),
        LearnSong("brahms", R.string.song_brahms, BRAHMS, 84, 3)
    )
}

/** Morceaux du piano, du plus facile au plus difficile (mêmes critères ; « difficile » = 7 à 9 touches, saut d'octave, touches noires). */
val PIANO_SONGS: List<LearnSong> by lazy {
    listOf(
        LearnSong("au_clair", R.string.song_au_clair, AU_CLAIR, 100, 1),
        LearnSong("twinkle", R.string.song_twinkle, TWINKLE, 100, 1),
        LearnSong("mary", R.string.song_mary, MARY, 108, 1),
        LearnSong("frere", R.string.song_frere, FRERE_FULL, 100, 2),
        LearnSong("ode", R.string.song_ode, ODE, 108, 2),
        LearnSong("old_mac", R.string.song_old_mac, OLD_MAC, 112, 2),
        LearnSong("jingle", R.string.song_jingle, JINGLE, 116, 2),
        LearnSong("birthday", R.string.song_birthday, BIRTHDAY, 96, 3),
        LearnSong("brahms", R.string.song_brahms, BRAHMS, 84, 3),
        LearnSong("elise", R.string.song_elise, ELISE, 84, 3)
    )
}

fun learnSongs(inst: LearnInstrument): List<LearnSong> =
    if (inst == LearnInstrument.PIANO) PIANO_SONGS else XYLOPHONE_SONGS

/** Lame du xylophone (0 = do5 … 7 = do6) pour une note écrite entre do4 et do5. */
internal fun xyloBar(midi: Int): Int = whiteIndex(midi) - whiteIndex(60)

/** Fréquence réellement jouée : le xylophone sonne une octave au-dessus de l'écrit (lames do5 → do6). */
internal fun learnFreq(inst: LearnInstrument, midi: Int): Double =
    learnMidiToFreq(if (inst == LearnInstrument.XYLOPHONE) midi + 12 else midi)

/**
 * Touches blanches affichées pour un morceau de piano (rangs [whiteIndex], bornes comprises) : de la plus
 * grave à la plus aiguë du morceau, en partant du do au-dessous quand ça tient en 10 blanches, et au moins une
 * octave (8 blanches). Au plus 12 blanches → jamais plus de 20 touches avec les noires.
 */
internal fun pianoWhiteRange(song: LearnSong): IntRange {
    fun whiteOf(m: Int) = if (whiteIndex(m) >= 0) whiteIndex(m) else whiteIndex(m - 1)
    var lo = song.notes.minOf { whiteOf(it) }
    val hiNote = song.notes.max()
    var hi = if (whiteIndex(hiNote) >= 0) whiteIndex(hiNote) else whiteIndex(hiNote + 1)
    val c = lo - lo % 7
    if (hi - c + 1 <= 10) lo = c
    if (hi - lo + 1 < 8) hi = lo + 7
    return lo..hi
}
