package com.goodbrainrot.app.ui.concert

import com.goodbrainrot.app.ui.PIANO_SONGS
import com.goodbrainrot.app.ui.XYLOPHONE_SONGS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sin

/** Le mélange : une voix démarre à l'échantillon près, rien ne sature. Et la fabrique des extraits à écouter. */
class ConcertBandTest {
    private val rate = 48000
    private fun tone(f: Double, s: Double = 1.0) = Pcm(ShortArray((44100 * s).toInt()) { (sin(it * f * 6.2831853 / 44100) * 24000 * Math.exp(-it / 20000.0)).toInt().toShort() }, 44100)
    private fun fake() = ConcertSounds(
        (48..96 step 3).associateWith { tone(440.0 * Math.pow(2.0, (it - 69) / 12.0)) }, (48..96 step 3).associateWith { tone(440.0 * Math.pow(2.0, (it - 69) / 12.0)) },
        (28..52 step 6).associateWith { tone(440.0 * Math.pow(2.0, (it - 69) / 12.0)) }, (40..76 step 2).associateWith { tone(440.0 * Math.pow(2.0, (it - 69) / 12.0)) },
        Drum.entries.associateWith { tone(200.0 + 90 * it.ordinal, 0.2) }, tone(900.0, 2.0))

    @Test
    fun a_voice_starts_on_its_sample() {
        val m = ConcertMixer(rate)
        val click = Pcm(ShortArray(2000) { 20000 }, rate)
        m.play(click, 1.0, 0.5f, 0f, 0f, delay = 0.01)
        val out = FloatArray(1024 * 2); m.render(out, 1024)
        val first = (0 until 1024).first { abs(out[it * 2]) > 1e-4f }
        assertEquals(480, first)
    }

    @Test
    fun a_whole_concert_never_clips_and_ends() {
        for ((song, xylo) in listOf(PIANO_SONGS[4] to false, XYLOPHONE_SONGS[7] to true)) {
            val score = ConcertScore(song); val band = ConcertBand(score, fake(), rate, xylo)
            val r = perform(band, score, 7)
            assertTrue(r.max() <= 1f && r.min() >= -1f)
            assertTrue(band.pulse.finished)
            assertTrue(band.pulse.hits.withIndex().all { it.index == Drum.OPEN_HAT.ordinal || it.index == Drum.RIDE.ordinal || it.value > 0 })
        }
    }

    /** Un enfant : à peu près en rythme, une vraie hésitation, une fausse note. */
    private fun perform(band: ConcertBand, score: ConcertScore, seed: Int): FloatArray {
        val rnd = java.util.Random(seed.toLong()); val block = 192
        val out = ArrayList<FloatArray>(); val b = FloatArray(block * 2)
        fun run(sec: Double) { var n = (sec * rate).toInt(); while (n > 0) { band.render(b, block); out.add(b.copyOf()); n -= block } }
        run(0.4); band.countIn()
        val spb = 60.0 / score.song.bpm / 0.92
        run(4 * 60.0 / score.song.bpm / ConcertClock.START_PACE)
        val stop = score.phraseOf(score.notes.size - 1) / 2
        for (i in score.notes.indices) {
            if (i > 0) {
                val beats = (score.at[i] - score.at[i - 1]).toDouble()
                run(beats * spb * (1 + rnd.nextGaussian() * 0.035))
                if (score.phraseOf(i) == stop && score.phraseOf(i - 1) != stop) { run(1.2); band.wrong(); run(1.6) }
            }
            band.right(score.notes[i])
        }
        var guard = 0
        while (!band.pulse.finished && guard++ < 60) run(0.25)
        run(3.6)
        val all = FloatArray(out.size * block * 2); out.forEachIndexed { k, a -> a.copyInto(all, k * block * 2) }
        return all
    }

    /**
     * Fabrique les extraits (scripts/render_concert.py la lance) : GBR_CONCERT_PCM = dossier des sons décodés
     * (« instruments/piano/60.raw », mono 16 bits 44,1 kHz) ; les WAV sont écrits à côté.
     */
    @Test
    fun render_previews() {
        val dir = System.getenv("GBR_CONCERT_PCM")?.let(::File)
        assumeTrue(dir != null && dir.isDirectory)
        fun pcm(f: File): Pcm { val by = f.readBytes(); val s = ShortArray(by.size / 2); ByteBuffer.wrap(by).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(s); return Pcm(s, 44100) }
        fun inst(n: String) = File(dir, "instruments/$n").listFiles()!!.associate { f -> f.nameWithoutExtension.toInt().let { if (n == "nylon" && it == 74) 75 else it } to pcm(f) }
        val piano = inst("piano"); val xylo = inst("xylophone")
        val drums = ConcertBand.DRUM_FILES.mapValues { pcm(File(dir, it.value.replace(".ogg", ".raw"))) }
        val want = (System.getenv("GBR_CONCERT_SONGS") ?: "piano:ode,xylophone:jingle").split(',')
        for (w in want) {
            val (i, id) = w.split(':'); val x = i == "xylophone"
            val score = ConcertScore((if (x) XYLOPHONE_SONGS else PIANO_SONGS).first { it.id == id })
            fun wav(name: String, sounds: ConcertSounds) {
                val r = perform(ConcertBand(score, sounds, rate, x), score, 3)
                val bb = ByteBuffer.allocate(44 + r.size * 2).order(ByteOrder.LITTLE_ENDIAN)
                bb.put("RIFF".toByteArray()).putInt(36 + r.size * 2).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(2).putInt(rate).putInt(rate * 4).putShort(4).putShort(16).put("data".toByteArray()).putInt(r.size * 2)
                for (v in r) bb.putShort((v * 32767).toInt().toShort())
                File(dir, "$name.wav").writeBytes(bb.array())
            }
            val lead = if (x) xylo else piano
            wav("${i}_$id", ConcertSounds(lead, piano, inst("bass"), inst("nylon"), drums, pcm(File(dir, "applause.raw"))))
            // la mélodie seule : pour mesurer si elle reste devant l'orchestre
            if (System.getenv("GBR_CONCERT_STEM") == "1") wav("${i}_${id}_melody", ConcertSounds(lead, piano, emptyMap(), emptyMap(), emptyMap(), null))
        }
    }
}
