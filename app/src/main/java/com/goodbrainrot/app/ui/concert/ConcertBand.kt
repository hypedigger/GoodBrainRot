package com.goodbrainrot.app.ui.concert

import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Les sons du concert, tous déjà dans l'appli : instruments accordés (nom du fichier = note), batterie, public. */
class ConcertSounds(
    val melody: Map<Int, Pcm>, val double: Map<Int, Pcm>, val bass: Map<Int, Pcm>, val guitar: Map<Int, Pcm>,
    val drums: Map<Drum, Pcm>,
    /** Peut arriver après les autres : il ne sert qu'au salut. */
    @Volatile var applause: Pcm?
)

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
        const val BASS = 9; const val GUITAR = 10; const val MELODY = 11; const val COUNT = 12
    }
}

/**
 * Tout le son d'un concert : reçoit les touches de l'enfant, fait avancer l'orchestre et mélange. Aucune dépendance à
 * Android : le même code joue sur la scène et dans l'essai qui fabrique l'extrait audio.
 */
class ConcertBand(val score: ConcertScore, private val snd: ConcertSounds, rate: Int, private val xylophone: Boolean) {
    val pulse = BandPulse()
    val mixer = ConcertMixer(rate)
    private val clock = ConcertClock(score)
    private val sr = rate.toDouble()
    private class Cue(val kind: Int, val midi: Int)
    private val cues = ConcurrentLinkedQueue<Cue>()
    private var counting = -1          // baguettes du départ : prochain coup
    private var countIn = 0.0
    private var clapped = false
    private var rnd = 987654321
    /** Volume du groupe : il s'efface un peu quand l'enfant cherche, pour lui laisser la place. */
    private var lead = 1f
    /** Une lame de xylophone s'éteint vite : derrière elle, l'orchestre joue un peu moins fort que derrière le piano. */
    private val room = if (xylophone) 0.78f else 1f

    val next: Int get() = clock.next
    val tempo: Double get() = clock.bps

    // ---- appelés par l'écran
    /** Quatre coups de baguettes, puis c'est à l'enfant. */
    fun countIn() { cues.add(Cue(COUNT, 0)) }
    /** La bonne note : l'orchestre part avec elle. */
    fun right(midi: Int) { cues.add(Cue(RIGHT, midi)) }
    /** Une autre touche : un petit son de bois, sans hauteur ; l'orchestre continue d'attendre. */
    fun wrong() { cues.add(Cue(WRONG, 0)) }

    private fun random(): Float { rnd = rnd * 1103515245 + 12345; return ((rnd ushr 8) and 0xFFFF) / 65535f }

    fun render(out: FloatArray, n: Int) {
        while (true) {
            val c = cues.poll() ?: break
            when (c.kind) {
                COUNT -> { counting = 0; countIn = 0.0 }
                RIGHT -> { counting = -1; melody(c.midi); clock.press(::cue) }
                else -> snd.drums[Drum.RIM]?.let { mixer.play(it, 0.62, 0.16f, 0f, 0.1f) }
            }
        }
        val dt = n / sr
        if (counting in 0..3) {
            if (countIn <= 0.0) { snd.drums[Drum.RIM]?.let { mixer.play(it, 1.25, if (counting == 0) 0.5f else 0.42f, -0.1f, 0.3f) }; pulse.hit(Drum.RIM.ordinal, 0.8f); counting++; countIn += 1.0 / clock.bps }
            countIn -= dt
        } else {
            if (counting == 4) { countIn -= dt; if (countIn <= 0.0) counting = -1 }
            else clock.advance(dt, ::cue)
        }
        lead += ((if (clock.waited > 1.0) 0.75f else 1f) * room - lead) * min(1f, (dt * 3).toFloat())
        pulse.beat = (clock.pos + clock.waited).toFloat(); pulse.tempo = clock.bps.toFloat(); pulse.waiting = clock.waiting
        pulse.level = score.levelOf(score.phraseOf(min(max(0, clock.next - 1), score.notes.size - 1)))
        pulse.ended = clock.allPlayed; pulse.finished = clock.finished
        // l'accord final posé, la salle applaudit
        if (clock.allPlayed && !clapped && clock.pos >= score.total + 0.8) { clapped = true; applaud() }
        mixer.render(out, n)
    }

    private fun nearest(m: Map<Int, Pcm>, midi: Int): Map.Entry<Int, Pcm>? = m.entries.minByOrNull { abs(it.key - midi) }

    private fun melody(midi: Int) {
        val written = midi + (if (xylophone) 12 else 0)
        nearest(snd.melody, written)?.let { (k, p) ->
            // la note précédente s'éteint sous la nouvelle : la mélodie chante sans se brouiller
            mixer.choke(G_MELODY, if (xylophone) 0.9f else 0.55f)
            mixer.play(p, ConcertMixer.ratio(k, written), if (xylophone) 1.0f else 0.78f, 0f, 0.32f, group = G_MELODY, release = 0.5f)
        }
        // doublée tout bas à l'octave par un second instrument : trois notes sonnent déjà comme un concert
        val dbl = if (xylophone) midi else midi + 12
        nearest(snd.double, dbl)?.let { (k, p) ->
            mixer.choke(G_DOUBLE, 0.5f)
            mixer.play(p, ConcertMixer.ratio(k, dbl), if (xylophone) 0.24f else 0.17f, 0.15f, 0.5f, group = G_DOUBLE, release = 0.5f)
        }
        pulse.hit(BandPulse.MELODY, 1f)
    }

    private fun cue(e: BandEvent, late: Double) {
        val human = random() * 0.006
        val hold = e.len / clock.bps
        when (e.part) {
            Part.BASS -> nearest(snd.bass, e.note)?.let { (k, p) ->
                mixer.choke(G_BASS, 0.06f)
                mixer.play(p, ConcertMixer.ratio(k, e.note), 0.62f * e.vel * lead, 0.12f, 0.03f, late, hold, G_BASS, 0.14f)
                pulse.hit(BandPulse.BASS, e.vel)
            }
            Part.GUITAR -> nearest(snd.guitar, e.note)?.let { (k, p) ->
                // chaque corde n'a qu'une voix : un nouvel accord étouffe l'ancien au lieu de s'y mélanger
                if (e.spread == 0f) for (g in 0 until 6) if (e.len < 1.2f || e.vel > 0.6f) mixer.choke(G_GUITAR + g, 0.16f)
                mixer.play(p, ConcertMixer.ratio(k, e.note), 0.34f * e.vel * lead, -0.38f, 0.22f, late + e.spread + human, hold, G_GUITAR + (e.spread / 0.011f).toInt().coerceIn(0, 5), 0.16f)
                pulse.hit(BandPulse.GUITAR, e.vel)
            }
            Part.DRUMS -> {
                val d = Drum.entries[e.note]
                snd.drums[d]?.let { p -> mixer.play(p, 1.0 + (random() - 0.5) * 0.03, LEVEL[d.ordinal] * e.vel * lead, PAN[d.ordinal], SEND[d.ordinal], late + human * 0.5) }
                pulse.hit(d.ordinal, e.vel)
            }
            Part.CROWD -> {
                // une salle qui tape des mains : six paires de mains, jamais tout à fait ensemble
                snd.drums[Drum.CLAP]?.let { p ->
                    for (k in 0 until 6) mixer.play(p, 0.82 + random() * 0.4, 0.075f * e.vel * (0.7f + random() * 0.5f), random() * 1.8f - 0.9f, 0.55f, late + random() * 0.028)
                }
                pulse.hit(Drum.CLAP.ordinal, e.vel)
            }
        }
    }

    private fun applaud() {
        val a = snd.applause
        if (a != null) {
            mixer.play(a, 0.94, 0.5f, -0.5f, 0.3f); mixer.play(a, 1.06, 0.5f, 0.5f, 0.3f, 0.09)
            mixer.play(a, 0.9, 0.42f, 0.3f, 0.3f, 1.5); mixer.play(a, 1.02, 0.34f, -0.3f, 0.3f, 2.7)
        }
        snd.drums[Drum.CLAP]?.let { p -> for (k in 0 until 40) { val t = k * 0.1 + random() * 0.08; mixer.play(p, 0.8 + random() * 0.45, 0.05f * (1f - k / 50f), random() * 1.8f - 0.9f, 0.5f, t) } }
    }

    companion object {
        private const val COUNT = 0; private const val RIGHT = 1; private const val WRONG = 2
        private const val G_BASS = 1; private const val G_MELODY = 2; private const val G_DOUBLE = 3; private const val G_GUITAR = 10
        //                                  caisse, caisse claire, charleston, ouvert, cercle, shaker, crash, ride, mains
        private val LEVEL = floatArrayOf(0.72f, 0.40f, 0.20f, 0.2f, 0.30f, 0.26f, 0.36f, 0.24f, 0f)
        private val PAN = floatArrayOf(0f, 0.05f, 0.3f, 0.3f, -0.1f, -0.25f, -0.35f, 0.4f, 0f)
        private val SEND = floatArrayOf(0.02f, 0.18f, 0.08f, 0.1f, 0.2f, 0.12f, 0.25f, 0.2f, 0.5f)

        /** Fichiers de chaque son, dans les assets (les kits et instruments existants). */
        val DRUM_FILES = mapOf(
            Drum.KICK to "kits/electro/kick.ogg", Drum.SNARE to "kits/hiphop/snare.ogg", Drum.HAT to "kits/electro/hat.ogg",
            Drum.OPEN_HAT to "kits/electro/openhat.ogg", Drum.RIM to "kits/hiphop/rim.ogg", Drum.SHAKER to "kits/hiphop/shaker.ogg",
            Drum.CRASH to "kits/hiphop/crash.ogg", Drum.RIDE to "kits/electro/ride.ogg", Drum.CLAP to "kits/hiphop/clap.ogg"
        )
        /** Échantillons (notes) à charger pour couvrir [wanted] à partir de ceux qui existent [have]. */
        fun needed(have: List<Int>, wanted: Collection<Int>): Set<Int> = wanted.map { w -> have.minByOrNull { abs(it - w) }!! }.toSet()
    }
}
