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
import kotlin.math.min
import kotlin.math.sin

/** Le mélange : une voix démarre à l'échantillon près, rien ne sature. Et la fabrique des extraits à écouter. */
class ConcertBandTest {
    private val rate = 48000
    private fun tone(f: Double, s: Double = 1.0) = Pcm(ShortArray((44100 * s).toInt()) { (sin(it * f * 6.2831853 / 44100) * 24000 * Math.exp(-it / 20000.0)).toInt().toShort() }, 44100)
    private fun hz(n: Int) = 440.0 * Math.pow(2.0, (n - 69) / 12.0)
    private fun fake() = ConcertSounds(
        Inst.entries.associateWith { Bank((28..100 step 3).flatMap { n -> listOf(Zone(n, 1, 1, tone(hz(n))), Zone(n, 1, 2, tone(hz(n) * 1.0001)), Zone(n, 2, 1, tone(hz(n)))) }) },
        (Drum.entries.map { it.file } + "knock").withIndex().associate { (i, f) -> f to Bank(listOf(Zone(0, 1, 1, tone(200.0 + 90 * i, 0.2)))) }, tone(900.0, 2.0))

    @Test
    fun a_voice_starts_on_its_sample() {
        val m = ConcertMixer(rate)
        val click = Pcm(ShortArray(2000) { 20000 }, rate)
        m.play(click, 1.0, 0.5f, 0f, 0f, delay = 0.01)
        val out = FloatArray(1024 * 2); m.render(out, 1024)
        val first = (0 until 1024).first { abs(out[it * 2]) > 1e-4f }
        assertEquals(480 + m.latency, first)
    }

    /** Un son stéréo garde ses deux côtés, et le limiteur ne laisse rien dépasser, même quand tout sonne à la fois. */
    @Test
    fun stereo_is_kept_and_peaks_are_caught() {
        val m = ConcertMixer(rate)
        val left = Pcm(ShortArray(40000) { if (it % 2 == 0) (sin(it * 0.02) * 20000).toInt().toShort() else 0 }, rate, 2)
        m.play(left, 1.0, 0.3f, 0f, 0f)
        val out = FloatArray(4096 * 2); m.render(out, 4096)
        assertTrue((0 until 4096).maxOf { abs(out[it * 2]) } > 0.1f); assertTrue((0 until 4096).all { abs(out[it * 2 + 1]) < 1e-4f })
        for (k in 0 until 12) m.play(left, 1.0 + k * 0.1, 3f, 0f, 0.3f, delay = k * 0.004)
        m.render(out, 4096)
        assertTrue(out.maxOf { abs(it) } < 0.90f)
    }

    /** La salle : elle s'éteint en une seconde environ, différente à gauche et à droite, sans jamais s'emballer. */
    @Test
    fun the_hall_dies_away() {
        val m = ConcertMixer(rate); val click = Pcm(ShortArray(3000) { if (it in 200 until 240) 30000 else 0 }, rate)
        m.play(click, 1.0, 0.2f, 0f, 1f)
        val out = FloatArray(rate * 3 * 2); m.render(out, rate * 3)
        fun level(a: Double, b: Double): Double { var e = 0.0; for (i in (a * rate).toInt() * 2 until (b * rate).toInt() * 2) e += out[i] * out[i]; return 10 * kotlin.math.log10(e / ((b - a) * rate) + 1e-20) }
        val early = level(0.1, 0.2); val late = level(0.9, 1.0)
        println("salle : ${level(0.02, 0.1)} $early ${level(0.3, 0.4)} $late ${level(1.9, 2.0)}")
        assertTrue("$early $late", early - late in 28.0..60.0)
        var lr = 0.0; var ll = 0.0; var rr = 0.0; for (i in rate / 10 until rate) { val l = out[i * 2]; val r = out[i * 2 + 1]; lr += l * r; ll += l * l; rr += r * r }
        assertTrue(abs(lr / kotlin.math.sqrt(ll * rr)) < 0.4)
    }

    /** Jamais deux fois de suite le même enregistrement ; plus de force, une autre couche. */
    @Test
    fun recordings_take_turns() {
        val b = Bank((1..2).flatMap { l -> (1..3).map { Zone(60, l, it, tone(262.0, 0.1)) } })
        var last: Zone? = null
        repeat(12) { val z = b.pick(61, 0.4f)!!; assertTrue(z !== last); assertEquals(1, z.layer); last = z }
        assertEquals(2, b.pick(60, 0.9f)!!.layer)
        // au lever de rideau, une seule prise par note ; les autres la rejoignent en cours de route
        val c = Bank(listOf(Zone(60, 2, 1, tone(262.0, 0.1))))
        assertEquals(2, c.pick(60, 0.4f)!!.layer)
        c.fill((1..2).flatMap { l -> (1..2).map { Zone(60, l, it, tone(262.0, 0.1)) } })
        assertEquals(1, c.pick(60, 0.4f)!!.layer); assertEquals(2, (1..2).map { c.pick(60, 0.9f)!!.turn }.toSet().size)
    }

    @Test
    fun a_whole_concert_never_clips_and_ends() {
        for (score in listOf(ConcertScore(PIANO_SONGS[4]), ConcertScore(XYLOPHONE_SONGS[7], true))) {
            val band = ConcertBand(score, fake(), rate)
            val r = perform(band, score, 7, true)
            assertTrue(r.max() <= 1f && r.min() >= -1f)
            assertTrue(band.pulse.finished)
            for (i in listOf(Drum.KICK.ordinal, Drum.SNARE.ordinal, Drum.SHAKER.ordinal, Drum.CLAP.ordinal, Drum.CRASH.ordinal, BandPulse.BASS, BandPulse.GUITAR, BandPulse.MELODY)) assertTrue("$i", band.pulse.hits[i] > 0)
        }
    }

    private val root = listOf(File("src/main/assets/concert"), File("app/src/main/assets/concert")).first { it.isDirectory }
    private fun stock(folder: String) = File(root, folder).list()!!.sorted()
    private fun everyScore() = Colour.entries.flatMap { c -> PIANO_SONGS.map { ConcertScore(it, false, c) } + XYLOPHONE_SONGS.map { ConcertScore(it, true, c) } }

    /** Chaque note voulue a un enregistrement à trois demi-tons au plus : rien n'est étiré au point de sonner faux. */
    @Test
    fun every_note_has_a_recording_close_by() {
        val heard = HashSet<String>(); val notes = Inst.entries.associate { i -> i.folder to stock(i.folder).map { it.substringBefore('_').toInt() }.distinct().sorted().toIntArray() }
        for (score in everyScore()) {
            for (w in ConcertBand.wants(score)) {
                if (w.key.isEmpty()) { val k = Bank.nearest(notes.getValue(w.folder), w.note); assertTrue("${score.song.id} ${w.folder} ${w.note} <- $k", abs(k - w.note) <= 3) }
                else assertTrue(w.key, File(root, "drums/${w.key}_1_1.ogg").exists())
            }
            heard += ConcertBand.takes(score) { stock(it) }.map { if (it.folder == "drums") "drums/${it.key}" else it.folder }
        }
        // et rien d'embarqué pour rien : chaque instrument et chaque percussion sert dans au moins un morceau
        val idle = root.list()!!.flatMap { f -> if (f == "drums") stock(f).map { "drums/${it.substringBefore('_')}" }.distinct() else listOf(f) } - heard - "drums/applause"
        assertTrue("jamais joués : $idle", idle.isEmpty())
    }

    /** Le téléphone ne charge que les sons du morceau : le concert doit être le même, à l'échantillon près, qu'avec toute la banque. */
    @Test
    fun the_few_sounds_loaded_play_the_same_concert() {
        fun zone(t: Take): Zone { val h = "${t.folder}/${t.name}".hashCode(); return Zone(t.note, t.layer, t.turn, tone(150.0 + (h and 0x3FF), 0.12)) }
        fun all(folder: String) = stock(folder).map { n -> val k = n.substringBeforeLast('.').split('_'); Take(folder, k[0], k[1].toInt(), k[2].toInt(), n) }
        val whole = ConcertSoundsMaker { all(it) }
        for (score in everyScore().filterIndexed { i, _ -> i % 7 == 0 }) {
            val few = ConcertBand.takes(score) { stock(it) }
            val a = perform(ConcertBand(score, whole.make(::zone), rate), score, 5, true)
            val b = perform(ConcertBand(score, ConcertSounds.of(few.map { it to zone(it) }, null), rate), score, 5, true)
            assertTrue("${score.song.id} ${score.colour}", a.contentEquals(b))
        }
    }
    private class ConcertSoundsMaker(val all: (String) -> List<Take>) {
        fun make(zone: (Take) -> Zone) = ConcertSounds(Inst.entries.associateWith { Bank(all(it.folder).map(zone)) }, all("drums").filter { it.key != "applause" }.groupBy { it.key }.mapValues { (_, t) -> Bank(t.map(zone)) }, null)
    }

    /** Combien de sons, de secondes et de mémoire par morceau (GBR_CONCERT_COUNT = liste « fichier secondes voies »). */
    @Test
    fun a_song_stays_small() {
        val len = System.getenv("GBR_CONCERT_COUNT")?.let(::File); assumeTrue(len != null)
        val s = len!!.readLines().map { it.split(' ') }.associate { it[0] to (it[1].toDouble() to it[2].toInt()) }
        for (score in everyScore()) { val t = ConcertBand.takes(score) { stock(it) }.map { s.getValue("${it.folder}/${it.name}") }; println("COUNT ${score.song.id} ${score.colour} ${score.colour == ConcertScore(score.song, score.xylophone).colour} files ${t.size} seconds ${t.sumOf { it.first }.toInt()} MB ${(t.sumOf { it.first * it.second } * 88.2 / 1000).toInt()}") }
    }

    /** Un enfant : à peu près en rythme, une vraie hésitation, une fausse note. */
    private fun perform(band: ConcertBand, score: ConcertScore, seed: Int, slip: Boolean): FloatArray {
        val rnd = java.util.Random(seed.toLong()); val block = 192
        val out = ArrayList<FloatArray>(); val b = FloatArray(block * 2)
        fun run(sec: Double) { var n = (sec * rate).toInt(); while (n > 0) { band.render(b, block); out.add(b.copyOf()); n -= block } }
        run(0.3); band.begin()
        val spb = 60.0 / score.song.bpm / 0.92
        run(band.introSeconds)
        val stop = score.phraseOf(score.notes.size - 1) / 2
        for (i in score.notes.indices) {
            if (i > 0) {
                val beats = (score.at[i] - score.at[i - 1]).toDouble()
                run(beats * spb * (1 + rnd.nextGaussian() * 0.02))
                if (slip && score.phraseOf(i) == stop && score.phraseOf(i - 1) != stop) { run(1.2); band.wrong(); run(1.6) }
            }
            band.right(score.notes[i])
        }
        var guard = 0
        while (!band.pulse.finished && guard++ < 60) run(0.25)
        run(5.5)
        println("${score.song.id} ${score.colour}: limiteur ${"%.1f".format(20 * kotlin.math.log10(band.mixer.hardestCut))} dB")
        val all = FloatArray(out.size * block * 2); out.forEachIndexed { k, a -> a.copyInto(all, k * block * 2) }
        return all
    }

    /**
     * Fabrique les extraits (scripts/render_concert.py la lance) : GBR_CONCERT_WAV = dossier des sons décodés, rangés
     * comme dans les assets ; GBR_CONCERT_SONGS = « piano:ode:BRUSHES » (la couleur est facultative). Les WAV sont écrits à côté.
     */
    @Test
    fun render_previews() {
        val dir = System.getenv("GBR_CONCERT_WAV")?.let(::File)
        assumeTrue(dir != null && dir.isDirectory)
        fun pcm(f: File): Pcm {
            val b = ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN); val ch = b.getShort(22).toInt(); val sr = b.getInt(24)
            var p = 12; while (b.getInt(p) != 0x61746164) p += 8 + b.getInt(p + 4)
            val s = ShortArray(min(b.getInt(p + 4), b.capacity() - p - 8) / 2); b.position(p + 8); b.slice().order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(s); return Pcm(s, sr, ch)
        }
        fun bank(folder: String) = File(dir, folder).listFiles()!!.map { it.nameWithoutExtension.split('_') to it }.groupBy({ it.first[0] }, { (n, f) -> Zone(n[0].toIntOrNull() ?: 0, n[1].toInt(), n[2].toInt(), pcm(f)) })
        val inst = Inst.entries.associateWith { Bank(bank(it.folder).values.flatten()) }; val drums = bank("drums").mapValues { Bank(it.value) }
        val slip = System.getenv("GBR_CONCERT_SLIP") == "1"; val stems = System.getenv("GBR_CONCERT_STEMS") == "1"
        for (w in (System.getenv("GBR_CONCERT_SONGS") ?: "piano:ode").split(',')) {
            val a = w.split(':'); val x = a[0] == "xylophone"
            val song = (if (x) XYLOPHONE_SONGS else PIANO_SONGS).first { it.id == a[1] }
            fun wav(name: String, keep: (Inst) -> Boolean, kit: Boolean) {
                val score = ConcertScore(song, x, a.getOrNull(2)?.let { Colour.valueOf(it) })
                val r = perform(ConcertBand(score, ConcertSounds(inst.filterKeys(keep), if (kit) drums else emptyMap(), if (kit) drums.getValue("applause").pick(0, 1f)!!.pcm else null), rate), score, 3, slip)
                val bb = ByteBuffer.allocate(44 + r.size * 2).order(ByteOrder.LITTLE_ENDIAN)
                bb.put("RIFF".toByteArray()).putInt(36 + r.size * 2).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(2).putInt(rate).putInt(rate * 4).putShort(4).putShort(16).put("data".toByteArray()).putInt(r.size * 2)
                for (v in r) bb.putShort((v * 32767).toInt().toShort())
                File(dir!!.parentFile, "$name.wav").writeBytes(bb.array())
            }
            val name = a.joinToString("_").lowercase(); val own = setOf(Inst.PIANO, Inst.XYLOPHONE, Inst.VIBES)
            wav(name, { true }, true)
            if (stems) {
                wav("${name}__melody", { it in own }, false); wav("${name}__bass", { it == Inst.BASS }, false); wav("${name}__drums", { false }, true)
                wav("${name}__strings", { it in setOf(Inst.ARCHTOP, Inst.NYLON, Inst.UKULELE) }, false); wav("${name}__wind", { it == Inst.CLARINET || it == Inst.ACCORDION }, false)
            }
        }
    }
}
