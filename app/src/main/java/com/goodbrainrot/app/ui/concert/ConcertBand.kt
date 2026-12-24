package com.goodbrainrot.app.ui.concert

import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Un enregistrement : sa note (0 pour les percussions), sa force ([layer], de 1 au plus fort) et son tour ([turn]). */
class Zone(val note: Int, val layer: Int, val turn: Int, val pcm: Pcm)

/** Un instrument enregistré note par note, à plusieurs forces, plusieurs fois : jamais deux fois de suite le même son. */
class Bank(zones: List<Zone>) {
    private class Shelf(zones: List<Zone>) {
        val notes = zones.map { it.note }.distinct().sorted().toIntArray()
        val layers = zones.maxOfOrNull { it.layer } ?: 0
        val table = zones.groupBy { it.note }.mapValues { (_, z) -> z.groupBy { it.layer }.mapValues { (_, l) -> l.sortedBy { it.turn }.toTypedArray() } }
    }
    @Volatile private var shelf = Shelf(zones)
    private var turn = 0

    /** Les autres prises arrivent, pendant que la musique joue déjà. */
    fun fill(zones: List<Zone>) { shelf = Shelf(zones) }

    fun pick(note: Int, force: Float): Zone? {
        val s = shelf
        if (s.notes.isEmpty()) return null
        val at = s.table.getValue(s.notes.minByOrNull { abs(it - note) * 2 + (if (it > note) 0 else 1) }!!)
        val want = 1 + ((force - 0.3f) / 0.55f * s.layers).toInt().coerceIn(0, s.layers - 1)
        val z = at[want] ?: at.minByOrNull { abs(it.key - want) }!!.value
        turn = (turn + 1) and 0xFFFF
        return z[turn % z.size]
    }
}

/** Les sons d'un morceau ; les applaudissements peuvent arriver après les autres, ils ne servent qu'au salut. */
class ConcertSounds(val banks: Map<Inst, Bank>, val drums: Map<String, Bank>, @Volatile var applause: Pcm?)

/** Le dernier geste de chacun, pour que les personnages bougent avec ce qu'on entend. Écrit par le son, lu par l'image. */
class BandPulse {
    /** Compteur de coups par musicien et par fût : l'image lance son geste quand il change. */
    val hits = IntArray(COUNT); val vel = FloatArray(COUNT)
    @Volatile var beat = 0f          // temps du morceau, attente comprise : il ne s'arrête jamais
    @Volatile var tempo = 1.4f       // temps par seconde
    @Volatile var waiting = true
    @Volatile var level = 0
    @Volatile var finished = false
    @Volatile var ended = false      // la dernière note de l'enfant est jouée
    @Volatile private var stamp = 0
    fun hit(i: Int, v: Float) { vel[i] = v; hits[i]++; stamp++ }

    companion object {
        val BASS = Drum.entries.size; val GUITAR = BASS + 1; val MELODY = BASS + 2; val COUNT = BASS + 3
    }
}

/**
 * Tout le son d'un concert : reçoit les touches de l'enfant, fait avancer l'orchestre et mélange. Aucune dépendance à
 * Android : le même code joue sur la scène et dans l'essai qui fabrique l'extrait audio.
 */
class ConcertBand(val score: ConcertScore, private val snd: ConcertSounds, rate: Int) {
    val pulse = BandPulse()
    val mixer = ConcertMixer(rate)
    private val xylophone = score.xylophone
    private val clock = ConcertClock(score)
    private val sr = rate.toDouble()
    private class Cue(val kind: Int, val midi: Int)
    private val cues = ConcurrentLinkedQueue<Cue>()
    private var clapped = false
    private var rnd = 987654321
    /** Volume du groupe : il s'efface un peu quand l'enfant cherche, pour lui laisser la place. */
    private var lead = 1f

    val next: Int get() = clock.next
    val tempo: Double get() = clock.bps
    /** Durée de l'introduction, en secondes : ensuite, c'est à l'enfant. */
    val introSeconds: Double get() = score.introBeats / clock.bps

    // ---- appelés par l'écran
    /** Le groupe joue l'introduction, puis c'est à l'enfant. */
    fun begin() { cues.add(Cue(BEGIN, 0)) }
    /** La bonne note : l'orchestre part avec elle. */
    fun right(midi: Int) { cues.add(Cue(RIGHT, midi)) }
    /** Une autre touche : un petit son de bois, sans hauteur ; l'orchestre continue d'attendre. */
    fun wrong() { cues.add(Cue(WRONG, 0)) }

    private fun random(): Float { rnd = rnd * 1103515245 + 12345; return ((rnd ushr 8) and 0xFFFF) / 65535f }
    /** Un retard de musicien, en secondes : [ms] en moyenne, serré autour. */
    private fun late(ms: Float): Double = ms * 0.001 * (0.4 + 0.4 * random() + 0.8 * random())

    fun render(out: FloatArray, n: Int) {
        while (true) {
            val c = cues.poll() ?: break
            when (c.kind) {
                BEGIN -> clock.begin()
                RIGHT -> { val i = clock.next; clock.press(::cue); melody(c.midi, min(i, score.notes.size - 1)) }
                else -> snd.drums["knock"]?.pick(0, 0.5f)?.let { mixer.play(it.pcm, 1.0, 0.34f, 0f, 0.12f, tone = 0.7f) }
            }
        }
        val dt = n / sr
        clock.advance(dt, ::cue)
        val alone = clock.intro >= 0.0
        lead += ((if (clock.waited > 1.0 && clock.next > 0) 0.78f else 1f) - lead) * min(1f, (dt * 3).toFloat())
        pulse.beat = (if (alone) clock.intro - score.introBeats else clock.pos + clock.waited).toFloat(); pulse.tempo = clock.bps.toFloat(); pulse.waiting = clock.waiting && !alone
        pulse.level = score.levelOf(score.phraseOf(min(max(0, clock.next - 1), score.notes.size - 1)))
        pulse.ended = clock.allPlayed; pulse.finished = clock.finished
        // l'accord final posé, la salle applaudit
        if (clock.allPlayed && !clapped && clock.pos >= score.end + 1.6) { clapped = true; snd.applause?.let { mixer.play(it, 1.0, 0.72f, 0f, 0.05f) } }
        mixer.render(out, n)
    }

    private fun play(z: Zone?, note: Int, gain: Float, pan: Float, send: Float, delay: Double = 0.0, hold: Double = -1.0, group: Int = 0, release: Float = 0.12f, tone: Float = 1f) {
        if (z != null) mixer.play(z.pcm, ConcertMixer.ratio(z.note, note), gain, pan, send, delay, hold, group, release, tone)
    }
    private fun force(v: Float) = v.pow(1.35f)

    /** La note de l'enfant : devant, au centre, avec l'accent que la phrase lui donne. */
    private fun melody(midi: Int, i: Int) {
        val v = score.melodyForce(i); val level = score.levelOf(score.phraseOf(i))
        if (xylophone) {
            val written = midi + 12
            play(snd.banks[Inst.XYLOPHONE]?.pick(written, v), written, 3.3f * force(v), 0.05f, 0.22f, tone = 0.72f + 0.3f * v)
            // le vibraphone, tout bas à l'unisson : la lame sèche se prolonge et chante
            mixer.choke(G_DOUBLE, 0.45f)
            play(snd.banks[Inst.VIBES]?.pick(written, v), written, 0.70f * force(v), -0.12f, 0.34f, group = G_DOUBLE, release = 0.6f)
        } else {
            // la note précédente s'éteint sous la nouvelle : la mélodie chante sans se brouiller
            mixer.choke(G_MELODY, 0.5f)
            play(snd.banks[Inst.PIANO]?.pick(midi, v), midi, 2.9f * force(v), 0f, 0.20f, group = G_MELODY, release = 0.5f)
            // tout le monde joue : la main de l'enfant s'enrichit d'une note de l'accord, sous la mélodie, et de clochettes
            if (level == 2 && score.song.beats[i % score.song.size] >= 1f) {
                mixer.choke(G_DOUBLE, 0.4f)
                val ch = score.chordNear(score.at[i])
                (midi - 3 downTo max(48, midi - 9)).firstOrNull { ch.has(it) }?.let { play(snd.banks[Inst.PIANO]?.pick(it, v - 0.2f), it, 1.15f * force(v), -0.05f, 0.22f, 0.004, group = G_DOUBLE, release = 0.4f) }
                play(snd.banks[Inst.GLOCK]?.pick(bell(midi), v), bell(midi), 0.20f * force(v), 0.3f, 0.4f, 0.003)
            }
        }
        pulse.hit(BandPulse.MELODY, 1f)
    }

    private fun cue(e: BandEvent, late: Double) {
        val hold = e.len / clock.bps
        when (e.part) {
            Part.BASS -> {
                val d = late + late(3f)
                mixer.choke(G_BASS, 0.07f, d)
                play(snd.banks[Inst.BASS]?.pick(e.note, e.vel), e.note, 1.40f * force(e.vel) * lead, -0.06f, 0.05f, d, hold, G_BASS, 0.16f)
                pulse.hit(BandPulse.BASS, e.vel)
            }
            Part.GUITAR -> {
                // chaque corde n'a qu'une voix : un nouvel accord étouffe l'ancien au lieu de s'y mélanger
                val d = late + late(5f) * (if (e.spread == 0f) 1.0 else 0.3) + e.spread; val g = G_GUITAR + e.string
                mixer.choke(g, 0.09f, d)
                val gain = when (score.colour) { Colour.BRUSHES -> 0.92f; Colour.PICNIC -> 0.70f; Colour.NIGHT -> 1.35f }
                play(snd.banks[score.colour.strings]?.pick(e.note, e.vel), e.note, gain * force(e.vel) * lead, -0.42f, 0.16f, d, hold, g, 0.14f, tone = 0.62f + 0.5f * e.vel)
                pulse.hit(BandPulse.GUITAR, e.vel)
            }
            Part.WIND -> {
                val d = late + late(6f); val acc = score.colour.wind == Inst.ACCORDION
                mixer.choke(G_WIND, 0.10f, d + 0.02)
                play(snd.banks[score.colour.wind]?.pick(e.note, e.vel), e.note, (if (acc) 0.98f else 0.95f) * force(e.vel) * lead, 0.40f, 0.26f, d, hold, G_WIND, if (acc) 0.12f else 0.18f)
            }
            Part.CHIME -> play(snd.banks[Inst.GLOCK]?.pick(e.note, e.vel), e.note, 0.62f * force(e.vel) * lead, 0.28f, 0.42f, late + late(4f))
            Part.DRUMS, Part.CROWD -> {
                val d = Drum.entries[e.note]; val m = MIX.getValue(d)
                snd.drums[d.file]?.pick(0, e.vel)?.let { mixer.play(it.pcm, 1.0 + (random() - 0.5) * 0.02, m[0] * force(e.vel) * lead * (0.94f + 0.12f * random()), m[1], m[2], late + late(3f)) }
                pulse.hit(d.shows.ordinal, e.vel)
            }
        }
    }

    companion object {
        private const val BEGIN = 0; private const val RIGHT = 1; private const val WRONG = 2
        private const val G_BASS = 1; private const val G_MELODY = 2; private const val G_DOUBLE = 3; private const val G_WIND = 4; private const val G_GUITAR = 10
        /** Pour chaque percussion : volume, place, part de salle. */
        private val MIX = mapOf(
            Drum.KICK to floatArrayOf(0.95f, 0f, 0.05f), Drum.SNARE to floatArrayOf(0.72f, 0.14f, 0.20f), Drum.HAT to floatArrayOf(0.34f, 0.28f, 0.14f), Drum.RIM to floatArrayOf(0.85f, 0.1f, 0.28f),
            Drum.SHAKER to floatArrayOf(0.52f, 0.45f, 0.14f), Drum.CRASH to floatArrayOf(0.62f, 0.32f, 0.22f), Drum.CLAP to floatArrayOf(0.62f, 0f, 0.30f),
            Drum.STIR to floatArrayOf(0.68f, 0.16f, 0.16f), Drum.BRUSH_HAT to floatArrayOf(0.46f, 0.34f, 0.14f), Drum.TAMBOURINE to floatArrayOf(0.50f, -0.25f, 0.22f), Drum.BELLS to floatArrayOf(0.55f, 0.42f, 0.24f),
            Drum.TRIANGLE to floatArrayOf(0.42f, 0.38f, 0.34f), Drum.SNAP to floatArrayOf(0.75f, 0.05f, 0.34f))

        /** La clochette qui double la note [midi] du piano. */
        private fun bell(midi: Int) = if (midi + 24 > 98) midi + 12 else midi + 24

        /** Tout ce que le morceau fera sonner, instrument par instrument. */
        fun needed(score: ConcertScore): Map<Inst, Set<Int>> {
            val out = HashMap<Inst, MutableSet<Int>>()
            fun want(i: Inst, n: Int) { out.getOrPut(i) { HashSet() }.add(n) }
            for (n in score.notes) if (score.xylophone) { want(Inst.XYLOPHONE, n + 12); want(Inst.VIBES, n + 12) } else { for (k in listOf(0, 3, 4, 5, 6, 7, 8, 9)) if (n - k >= 48) want(Inst.PIANO, n - k); want(Inst.GLOCK, bell(n)) }
            for (e in score.intro + score.events) when (e.part) {
                Part.BASS -> want(Inst.BASS, e.note); Part.GUITAR -> want(score.colour.strings, e.note); Part.WIND -> want(score.colour.wind, e.note); Part.CHIME -> want(Inst.GLOCK, e.note); else -> {}
            }
            for (s in score.spans) s.chord?.let { c -> for (n in score.waitingNotes(c)) want(score.colour.strings, n) }
            return out
        }
        /** Les percussions du morceau, avec le petit bruit de bois des fausses notes. */
        fun drumsOf(score: ConcertScore): Set<String> = (score.intro + score.events).filter { it.part == Part.DRUMS || it.part == Part.CROWD }.map { Drum.entries[it.note].file }.toSet() + "knock" + "shaker" + "stir"
        /** Parmi les notes enregistrées [have], celles qui servent à jouer [wanted] (même choix que [Bank.pick]). */
        fun nearest(have: Collection<Int>, wanted: Collection<Int>): Set<Int> = if (have.isEmpty()) emptySet() else wanted.map { w -> have.minByOrNull { abs(it - w) * 2 + (if (it > w) 0 else 1) }!! }.toSet()
    }
}
