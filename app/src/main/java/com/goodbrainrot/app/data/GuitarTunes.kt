package com.goodbrainrot.app.data

import com.goodbrainrot.app.R
import com.goodbrainrot.app.ui.noteToMidi
import kotlin.math.abs

/** Une note d'un air : départ et durée en temps, hauteur MIDI, force. */
class TuneNote(val beat: Double, val beats: Double, val midi: Int, val gain: Float)

/**
 * Un air de guitare, écrit en clair, une ligne par voix : « note[+note…][:durée] », durée en temps (« 1/3 » accepté), celle
 * d'avant si elle n'est pas écrite ; « r » = silence. La première voix est le chant, les autres l'accompagnent.
 * Tous ces airs sont du domaine public (traditionnels, Bach, Pachelbel, Beethoven, Rossini, Satie, Grieg, R. Strauss…).
 */
class GuitarTune(val id: String, val titleRes: Int, val bpm: Double, private val ring: Double, vararg voices: String) {
    val notes: List<TuneNote>
    val length: Double

    init {
        val all = ArrayList<TuneNote>()
        var end = 0.0
        voices.forEachIndexed { v, line ->
            var at = 0.0; var d = 1.0
            for (t in line.trim().split(Regex("\\s+"))) {
                if (t == "|") continue
                val p = t.split(':')
                if (p.size > 1) d = p[1].split('/').let { if (it.size > 1) it[0].toDouble() / it[1].toDouble() else it[0].toDouble() }
                if (p[0] != "r") for (n in p[0].split('+')) all.add(TuneNote(at, d * ring, noteToMidi(n), if (v == 0) 1f else 0.55f))
                at += d
            }
            if (at > end) end = at
        }
        // à départ égal, le chant d'abord (il choisit sa corde), puis du grave à l'aigu
        notes = all.sortedWith(compareBy<TuneNote> { it.beat }.thenByDescending { it.gain }.thenBy { it.midi })
        length = end
    }

    fun seconds(beats: Double): Double = beats * 60.0 / bpm
}

/** Où poser le doigt pour chaque note : corde, et case (0 = à vide ; -1 = trop haut ou trop bas pour ce manche). */
class TuneFingering(tune: GuitarTune, open: IntArray, frets: Int) {
    val string = IntArray(tune.notes.size)
    val fret = IntArray(tune.notes.size)

    init {
        val notes = tune.notes
        val busy = DoubleArray(open.size) { -1.0 }
        val lead = BooleanArray(open.size)
        var hand = 0.0
        fun cost(i: Int, s: Int): Double {
            val f = notes[i].midi - open[s]
            // hors du manche : la corde la plus proche sonne quand même à la bonne hauteur
            var c = if (f < 0) 400.0 - f else if (f > frets) 300.0 + f - frets else if (f > 0) abs(f - hand) + f * 0.25 else 0.0
            if (busy[s] > notes[i].beat + 1e-6) c += if (lead[s]) 120.0 else 30.0
            return c
        }
        var from = 0
        while (from < notes.size) {
            var to = from
            while (to < notes.size && notes[to].beat == notes[from].beat) to++
            // les notes frappées ensemble se partagent les cordes : on cherche la meilleure répartition
            val pick = IntArray(to - from); val best = IntArray(to - from); var least = Double.MAX_VALUE
            fun share(k: Int, taken: Int, sum: Double) {
                if (sum >= least) return
                if (k == pick.size) { least = sum; pick.copyInto(best); return }
                for (s in open.indices) {
                    val again = taken and (1 shl s) != 0
                    if (again && pick.size <= open.size) continue
                    pick[k] = s
                    share(k + 1, taken or (1 shl s), sum + cost(from + k, s) + if (again) 800.0 else 0.0)
                }
            }
            share(0, 0, 0.0)
            for (i in from until to) {
                val s = best[i - from]; val f = notes[i].midi - open[s]
                string[i] = s
                fret[i] = if (f in 0..frets) f else -1
                if (f in 1..frets) hand += (f - hand) * 0.3
                busy[s] = notes[i].beat + notes[i].beats; lead[s] = notes[i].gain >= 1f
            }
            from = to
        }
    }
}

object GuitarTunes {
    private fun times(n: Int, s: String) = List(n) { s }.joinToString(" ")

    /** Arpège de la Romance : sur chaque temps, la mélodie, puis deux cordes ; [bars] = « trois notes ; deux cordes ; basse ». */
    private fun romance(vararg bars: String): Array<String> {
        val a = StringBuilder(); val b = StringBuilder(); val c = StringBuilder()
        for (bar in bars) {
            val (m, h, bass) = bar.split(';').map { it.trim() }
            val (x, y) = h.split(' ')
            for (n in m.split(' ')) { a.append("$n:1 "); b.append("r:1/3 $x $y ") }
            c.append("$bass:3 ")
        }
        return arrayOf("$a E4+B3+G3+E2:3", "$b", "$c")
    }

    private val BOOGIE = run {
        fun bar(r: String, a: String, b: String, c: String) = listOf(a, b, c, b).joinToString(" ") { "$r+$it:2/3 $r+$it:1/3" }
        val e = bar("E2", "B2", "C#3", "D3"); val a = bar("A2", "E3", "F#3", "G3"); val b = bar("B2", "F#3", "G#3", "A3")
        "$e $a $e $e $a $a $e $e $b $a"
    }

    private val WALK = run {
        fun bar(vararg n: String) = n.joinToString(" ") { "$it:1/2" }
        val a = bar("A1", "C#2", "E2", "F#2", "G2", "F#2", "E2", "C#2"); val d = bar("D2", "F#2", "A2", "B2", "C3", "B2", "A2", "F#2")
        val e = bar("E2", "G#2", "B2", "C#3", "D3", "C#3", "B2", "G#2")
        "$a $a $d $a $e $d $a A1:2"
    }

    private const val HALL =
        "B1:1/2 C#2 D2 E2 F#2 D2 F#2:1 | F2:1/2 C#2 F2:1 E2:1/2 C2 E2:1 | B1:1/2 C#2 D2 E2 F#2 D2 F#2 B2 | A2 F#2 D2 F#2 A2:2 | " +
            "F#2:1/2 G#2 A#2 B2 C#3 A#2 C#3:1 | D3:1/2 A#2 D3:1 C#3:1/2 A#2 C#3:1 | F#2:1/2 G#2 A#2 B2 C#3 A#2 C#3:1 | D3:1/2 A#2 D3:1 C#3:2 | " +
            "B2:1/2 C#3 D3 E3 F#3 D3 F#3:1 | F3:1/2 C#3 F3:1 E3:1/2 C3 E3:1 | B2:1/2 C#3 D3 E3 F#3 D3 F#3 B3 | A3 F#3 D3 F#3 B1+B2:2"

    // (en ré mineur : tout tient sur le manche de la guitare métal, accordée plus grave)
    private const val ELISE = "A4:1/4 G#4 A4 E4 G4 F4 | D4:1/2 r:1/4 F3 A3 D4 | E4:1/2 r:1/4 A3 C#4 E4 | F4:1/2 r:1/4 A3 A4 G#4 | " +
        "A4 G#4 A4 E4 G4 F4 | D4:1/2 r:1/4 F3 A3 D4 | E4:1/2 r:1/4 A3 F4 E4 | D4:1/2 r:1/4"
    private const val ELISE_LOW = "r:3/2 D2:1/4 A2 D3 r:3/4 A2:1/4 E3 A3 r:3/4 D2:1/4 A2 D3 r:3/4 r:3/2 D2:1/4 A2 D3 r:3/4 A2:1/4 E3 A3 r:3/4 D2:1/4 A2 D3 r:3/4"

    /** Un ou deux airs par guitare, joués avec le son que l'enfant a réglé. */
    private val ALL: Map<String, List<GuitarTune>> = mapOf(
        "folk" to listOf(
            GuitarTune("romance", R.string.tune_romance, 92.0, 1.6, *romance(
                "B4 B4 B4;B3 G3;E2", "B4 A4 G4;B3 G3;E2", "G4 F#4 E4;B3 G3;E2", "E4 G4 B4;B3 G3;E2",
                "E5 E5 E5;B3 G3;E2", "E5 D5 C5;B3 G3;E2", "C5 B4 A4;E4 C4;A2", "A4 B4 C5;E4 C4;A2",
                "B4 C5 B4;F#4 D#4;B2", "D#5 C5 B4;F#4 D#4;B2", "B4 A4 G4;B3 G3;E2", "G4 F#4 E4;B3 G3;E2",
                "F#4 F#4 F#4;B3 A3;B2", "F#4 G4 F#4;B3 A3;B2", "E4 E4 E4;B3 G3;E2")),
            GuitarTune("susanna", R.string.tune_susanna, 116.0, 1.1,
                "C4:1/4 D4 | E4:1/2 G4 G4:3/4 A4:1/4 | G4:1/2 E4 C4:3/4 D4:1/4 | E4:1/2 E4 D4 C4 | D4:3/2 C4:1/4 D4 | E4:1/2 G4 G4:3/4 A4:1/4 | G4:1/2 E4 C4:3/4 D4:1/4 | E4:1/2 E4 D4 D4 | C4:2 | " +
                    "F4:1 F4 | A4:1/2 A4:1 A4:1/2 | G4 G4 E4 C4 | D4:3/2 C4:1/4 D4 | E4:1/2 G4 G4:3/4 A4:1/4 | G4:1/2 E4 C4:3/4 D4:1/4 | E4:1/2 E4 D4 D4 | C4:2",
                "r:1/2 " + listOf("C", "C", "C", "G", "C", "C", "G", "C", "F", "F", "C", "G", "C", "C", "G", "C").joinToString(" ") {
                    when (it) { "C" -> "C3:1/2 E3+G3 G2 E3+G3"; "G" -> "G2:1/2 D3+G3 D3 F3+G3"; else -> "F2:1/2 C3+F3 C3 C3+F3" } })
        ),
        "pop" to listOf(
            GuitarTune("canon", R.string.tune_canon, 132.0, 1.5,
                "F#4:2 E4 D4 C#4 B3 A3 B3 C#4 | " +
                    "A4:1 F#4:1/2 G4 A4:1 F#4:1/2 G4 A4 A3 B3 C#4 D4 E4 F#4 G4 | F#4:1 D4:1/2 E4 F#4:1 F#3:1/2 G3 A3 B3 A3 G3 A3 F#3 G3 A3 | " +
                    "G3:1 B3:1/2 A3 G3:1 F#3:1/2 E3 F#3 E3 D3 E3 F#3 G3 A3 B3 | G3:1 B3:1/2 A3 B3:1 C#4:1/2 D4 A3 B3 C#4 D4 E4 F#4 G4 A4 | D4+F#4+A4:4",
                times(2, "D3:1/2 A3 D4 A3 A2 E3 A3 E3 B2 F#3 B3 F#3 F#2 C#3 F#3 C#3 G2 D3 G3 D3 D3 A3 D4 A3 G2 D3 G3 D3 A2 E3 A3 E3") + " D3:2 A2 B2 F#2 G2 D3 G2 A2 D3:4"),
            GuitarTune("joy", R.string.tune_joy, 126.0, 1.1,
                "F#4:1 F#4 G4 A4 | A4 G4 F#4 E4 | D4 D4 E4 F#4 | F#4:3/2 E4:1/2 E4:2 | F#4:1 F#4 G4 A4 | A4 G4 F#4 E4 | D4 D4 E4 F#4 | E4:3/2 D4:1/2 D4:2 | " +
                    "E4:1 E4 F#4 D4 | E4 F#4:1/2 G4 F#4:1 D4 | E4 F#4:1/2 G4 F#4:1 E4 | D4 E4 A3:2 | F#4:1 F#4 G4 A4 | A4 G4 F#4 E4 | D4 D4 E4 F#4 | E4:3/2 D4:1/2 D4:2",
                listOf("D", "A", "D", "A", "D", "A", "D", "D", "A", "A", "A", "A", "D", "A", "D", "D").joinToString(" ") {
                    if (it == "D") "D3:1 A3+D3:1/2 A3 D3:1 A3+D3:1" else "A2:1 E3+A3:1/2 E3 A2:1 E3+A3:1" })
        ),
        "blues" to listOf(
            GuitarTune("boogie", R.string.tune_boogie, 128.0, 0.95,
                "$BOOGIE E4:1/3 r D4 r C#4 r C4 r B3 r:1/3 E3 r | B2+D#3+A3:3/2 r:1/2 B2+D#3+A3:2 | E2+B2+E3+G#3+D4:4"),
            GuitarTune("saints", R.string.tune_saints, 168.0, 1.0,
                "r:1 C4 E4 F4 | G4:4 | r:1 C4 E4 F4 | G4:4 | r:1 C4 E4 F4 | G4:2 E4 | C4 E4 | D4:4 | r:1 E4 E4 D4 | C4:3 C4:1 | E4:2 G4:1 G4 | F4:4 | r:2 E4:1 F4 | G4:2 E4 | C4 D4 | C4:4",
                "r:4 " + listOf("C", "C", "C", "C", "C", "C", "G", "G", "C", "C", "F", "F", "C", "G", "C").joinToString(" ") {
                    when (it) { "C" -> "C3:2/3 r:1/3 E3+G3+A#3:2/3 C3:1/3 G2:2/3 r:1/3 E3+G3+A#3:2/3 r:1/3"; "G" -> "G2:2/3 r:1/3 F3+B3:2/3 G2:1/3 D3:2/3 r:1/3 F3+B3:2/3 r:1/3"; else -> "F2:2/3 r:1/3 D#3+A3:2/3 F2:1/3 C3:2/3 r:1/3 D#3+A3:2/3 r:1/3" } })
        ),
        "rock" to listOf(
            GuitarTune("fifth", R.string.tune_fifth, 208.0, 1.0,
                "r:1/2 G3+G2 G3+G2 G3+G2 | D#3+G2:5 | r:1/2 F3+F2 F3+F2 F3+F2 | D3+G2:5 | " +
                    "r:1/2 G3 G3 G3 | D#3 G#3 G#3 G#3 | G3 D#4 D#4 D#4 | C4+G3:4 | r:1/2 G3 G3 G3 | D3 G#3 G#3 G#3 | G3 F4 F4 F4 | D4+G3:4 | " +
                    "r:1/2 G4 G4 F4 | D#4+C4:2 | r:1/2 G4 G4 F4 | D#4+C4:2 | r:1/2 G4 G4 F4 | C4+G3+C3:2 | G3+D3+G2:2 | G4+D4+G3+G2:5"),
            GuitarTune("tell", R.string.tune_tell, 144.0, 0.9,
                times(2, "B3:1/4 B3 B3:1/2 B3:1/4 B3 B3:1/2 B3:1/4 B3 E4:1/2 F#4 G#4 | B3:1/4 B3 B3:1/2 B3:1/4 B3 B3:1/2 E4:1/4 G#4 F#4:1/2 D#4 B3 | " +
                    "B3:1/4 B3 B3:1/2 B3:1/4 B3 B3:1/2 B3:1/4 B3 E4:1/2 F#4 G#4 | E4:1/4 G#4 B4:3/4 A4:1/4 G#4 F#4 E4:1/2 G#4 E4 r |") + " E2+B2+E3+G#3+B3+E4:3",
                times(2, times(3, "E2+B2:1/2") + " r " + times(4, "E2+B2:1/2") + " " + times(3, "E2+B2:1/2") + " r " + times(4, "B2+F#3:1/2") + " " +
                    times(3, "E2+B2:1/2") + " r " + times(4, "E2+B2:1/2") + " E2+B2:1 E2+B2 B2+F#3 E2+B2"))
        ),
        "metal" to listOf(
            GuitarTune("toccata", R.string.tune_toccata, 92.0, 1.0,
                "A4+A3:1/4 G4+G3 A4+A3:2 r:1/2 G4+G3:1/4 F4+F3 E4+E3 D4+D3 C#4+C#3:1/2 D4+D3:2 r:3/4 | " +
                    "A3+A2:1/4 G3+G2 A3+A2:3/2 r:1/2 E3+E2:1/2 F3+F2 C#3+C#2 D3+D2:2 r:3/4 | " +
                    "A2:1/4 G2 A2:2 r:1/2 G2:1/4 F2 E2 D2 C#2:1/2 D2:3 | C#3:1/2 E3 G3 A#3 C#4 E4:3/2 r:1/2 | D2+A2+D3+F#3+A3+D4:4",
                "r:21 r:1/2 D2:9/2"),
            GuitarTune("elise", R.string.tune_elise, 88.0, 1.3,
                "A4:1/4 G#4 | $ELISE r A4 G#4 | $ELISE r r | D2+A2+D3+A3+D4+F4:3",
                "r:1/2 $ELISE_LOW $ELISE_LOW")
        ),
        "psyche" to listOf(
            GuitarTune("zarathustra", R.string.tune_zarathustra, 84.0, 1.1,
                "C3:2 G3 C4:3 E4+C4+G3:1/4 D#4+C4+G3:15/4 r:4 | C3:2 G3 C4:3 D#4+C4+G3:1/4 E4+C4+G3:15/4 r:4 | C3:2 G3 C4:3 E4+C4+G3:1/4 F4+C4+A3:7/4 G4+C4:1 A4+F4:1 B4+G4:1 C5+G4+E4+C4:6",
                times(2, "r:11 C3:1/2 G2 C3 G2 C3 G2 C3 G2")),
            GuitarTune("gymnopedie", R.string.tune_gymnopedie, 88.0, 2.0,
                "r:6 | r:1 F#4 A4 | G4 F#4 C#4 | B3 C#4 D4 | A3:3 | F#3:6 | r:1 F#4 A4 | G4 F#4 C#4 | B3 C#4 D4 | A3:3 | F#4+D4+A3+D3:6",
                times(6, "G2:1 B3+D4+F#4:2 D3:1 A3+C#4+F#4:2"))
        ),
        "ukulele" to listOf(
            GuitarTune("aloha", R.string.tune_aloha, 104.0, 1.2,
                "E4:1 G4 C5:1/2 E4 E4 E4 | D4:1 G4 B4 G4:1/2 G4 | F#4 F#4 F#4 G4 A4 G#4 A4 C5 | B4:2 G4:1 r:1/2 F#4 | E4:1 G4 C5:3/2 E4:1/2 | D4 D4 G4 G4 B4:3/2 G4:1/2 | F#4:3/2 G4:1/2 B4 A4:1 F#4:1/2 | D4+G4+B4+G5:4",
                listOf("E4+G4+C5", "G4+B4+D5", "F#4+A4+C5", "G4+B4+D5", "E4+G4+C5", "G4+B4+D5", "F#4+A4+C5").joinToString(" ") { "$it:1 r:1/2 $it:1/2 r:1/2 $it:1/2 $it:1" }),
            GuitarTune("cucaracha", R.string.tune_cucaracha, 176.0, 1.0,
                "C4:1/2 C4 C4 | F4:3/2 A4:1/2 r C4 C4 C4 | F4:3/2 A4:3/2 r:1 | r:1/2 F4:1 F4:1/2 E4 E4 D4 D4 | C4:2 r:1/2 C4 C4 C4 | E4:3/2 G4:1/2 r C4 C4 C4 | E4:3/2 G4:3/2 r:1 | r:1/2 C5:1 D5:1/2 C5 A#4 A4 G4 | F4:2 r | " +
                    "r:1/2 C4:1 C4:1/2 F4 F4 A4 A4 | C5:3/2 A4:3/2 r:1 | r:1/2 C5:1 D5:1/2 C5 A#4 A4 C5 | A#4:3/2 G4:3/2 r:1 | r:1/2 C4:1 C4:1/2 E4 E4 G4 G4 | A#4:3/2 G4:3/2 r:1 | r:1/2 C5:1 D5:1/2 C5 A#4 A4 G4 | F4:1 C5 F4+A4+C5:2",
                "r:3/2 " + "FFFCCCCFFFFCCCCF".map { if (it == 'F') "F4+A4+C5:1 r:1/2 F4+A4+C5:1/2 r:1/2 F4+A4+C5:1/2 F4+A4+C5:1" else "E4+G4+C5:1 r:1/2 E4+G4+C5:1/2 r:1/2 E4+G4+C5:1/2 E4+G4+C5:1" }.joinToString(" "))
        ),
        "bass" to listOf(
            GuitarTune("hall", R.string.tune_hall, 138.0, 0.8, HALL),
            GuitarTune("walk", R.string.tune_walk, 150.0, 0.95, WALK)
        )
    )

    fun of(typeId: String): List<GuitarTune> = ALL[typeId].orEmpty()
}
