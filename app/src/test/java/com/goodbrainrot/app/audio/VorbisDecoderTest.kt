package com.goodbrainrot.app.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** Le décodeur maison rend le même son que celui de référence (libvorbis), et vite. */
class VorbisDecoderTest {
    private val root = listOf(File("src/main/assets/concert"), File("app/src/main/assets/concert")).first { it.isDirectory }

    /** Longueur exacte, puis niveau de chaque quart du son, mesurés avec libvorbis. */
    private val reference = mapOf(
        "piano/60_2_1" to doubleArrayOf(167580.0, 1225.94, 245.52, 136.02, 44.61),
        "archtop/57_2_1" to doubleArrayOf(114660.0, 1570.81, 828.89, 543.08, 285.43),
        "bass/38_1_2" to doubleArrayOf(114660.0, 1705.05, 643.10, 499.42, 321.65),
        "clarinet/65_1_1" to doubleArrayOf(202859.0, 2041.04, 2120.36, 1957.85, 1431.51),
        "accordion/64_1_1" to doubleArrayOf(82546.0, 1780.55, 1816.35, 1887.52, 1621.61),
        "vibes/77_1_1" to doubleArrayOf(158760.0, 1753.01, 970.77, 528.79, 187.31),
        "drums/snare_3_2" to doubleArrayOf(19845.0, 1965.78, 149.69, 42.14, 16.96),
        "drums/applause_1_1" to doubleArrayOf(330750.0, 1992.81, 2032.17, 1071.33, 279.43),
    )

    @Test
    fun it_agrees_with_the_reference_decoder() {
        for ((name, want) in reference) {
            val p = VorbisDecoder.decode(File(root, "$name.ogg").readBytes()); val n = p.data.size / p.ch
            assertEquals(name, want[0].toInt(), n); assertEquals(44100, p.sr)
            for (q in 0..3) {
                var e = 0.0; val a = q * n / 4; val b = (q + 1) * n / 4
                for (i in a * p.ch until b * p.ch) e += p.data[i].toDouble() * p.data[i]
                assertEquals("$name $q", want[q + 1], sqrt(e / ((b - a) * p.ch)), 0.35 + want[q + 1] * 0.002)
            }
        }
    }

    @Test
    fun every_concert_sound_decodes() {
        val all = root.walk().filter { it.extension == "ogg" }.toList(); assertTrue(all.size > 200)
        val t0 = System.nanoTime(); var s = 0.0
        for (f in all) { val p = VorbisDecoder.decode(f.readBytes()); s += p.data.size.toDouble() / p.ch / p.sr; assertTrue(f.name, p.data.any { abs(it.toInt()) > 500 }) }
        println("VORBIS ${all.size} files, ${s.toInt()} s of sound in ${(System.nanoTime() - t0) / 1_000_000} ms")
    }

    /** Échantillon par échantillon, contre des WAV décodés par ffmpeg (GBR_CONCERT_WAV, voir scripts/render_concert.py). */
    @Test
    fun sample_by_sample() {
        val dir = System.getenv("GBR_CONCERT_WAV")?.let(::File); assumeTrue(dir != null && dir.isDirectory)
        var worst = 0; var where = ""
        for (f in root.walk().filter { it.extension == "ogg" }) {
            val w = File(dir, f.relativeTo(root).path.removeSuffix("ogg") + "wav"); val b = ByteBuffer.wrap(w.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
            var p = 12; while (b.getInt(p) != 0x61746164) p += 8 + b.getInt(p + 4); p += 8
            val d = VorbisDecoder.decode(f.readBytes()).data; val n = (b.capacity() - p) / 2; var m = 0
            for (i in 0 until minOf(n, d.size)) m = max(m, abs(b.getShort(p + i * 2) - d[i]))
            if (n != d.size) println("VORBIS length ${f.name} $n ${d.size}")
            if (m > worst) { worst = m; where = "${f.parentFile.name}/${f.name}" }
        }
        println("VORBIS worst difference $worst / 32768 in $where"); assertTrue(where, worst <= 3)
    }
}
