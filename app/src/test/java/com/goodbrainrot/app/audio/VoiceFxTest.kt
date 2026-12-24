package com.goodbrainrot.app.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/** Le perroquet farceur : la chaîne du son, sans téléphone ni micro. */
class VoiceFxTest {
    private val rate = 44_100

    /** Une voyelle chantée : des battements qui résonnent dans la gorge (trois résonances). */
    private fun vowel(hz: Float, seconds: Float, gain: Float = 0.3f): FloatArray {
        val x = FloatArray((rate * seconds).toInt()); val f = floatArrayOf(800f, 1300f, 2700f); val a = floatArrayOf(1f, 0.6f, 0.3f)
        var t = 0f
        while (t < x.size) { for (k in 0..2) for (j in 0 until 1200) { val i = t.toInt() + j; if (i < x.size) x[i] += gain * a[k] * exp(-j / 260f) * sin(2 * PI.toFloat() * f[k] * j / rate) }; t += rate / hz }
        val mean = x.average().toFloat(); for (i in x.indices) x[i] -= mean     // (un micro n'a pas de composante continue)
        return x
    }
    private fun dot(a: FloatArray, b: FloatArray, shift: Int): Double { var s = 0.0; for (i in a.indices) { val k = i + shift; if (k in b.indices) s += a[i] * b[k] }; return s }
    /** Ressemblance entre deux sons, au meilleur décalage : 1, c'est la même onde. */
    private fun same(a: FloatArray, b: FloatArray): Double { val e = kotlin.math.sqrt(dot(a, a, 0) * dot(b, b, 0)); return (0..rate / 5 step 1).maxOf { dot(a, b, it) } / e }

    @Test fun itIsTheChildsOwnVoice() {
        for (hz in floatArrayOf(220f, 310f, 440f)) { val x = vowel(hz, 0.4f, 0.15f); val y = VoiceFx.speak(x, rate).pcm; val k = same(y, x); assertTrue("$hz $k", k > 0.97) }
    }

    @Test fun aScreamNeverComesBackAsAScreamNorAWhisperAsAWhisper() {
        val scream = VoiceFx.speak(vowel(420f, 1f, 0.95f), rate); val whisper = VoiceFx.speak(vowel(300f, 1f, 0.03f), rate)
        for (l in listOf(scream, whisper)) for (s in l.pcm) assertTrue("$s", s.isFinite() && abs(s) <= VoiceFx.CEILING)
        val a = VoiceFx.loudness(scream.pcm, rate); val b = VoiceFx.loudness(whisper.pcm, rate)
        assertTrue("$a $b", a in 0.06f..0.20f && b in 0.06f..0.20f)
    }

    @Test fun silenceAndTinySoundsDoNotBreakIt() {
        for (mic in listOf(true, false)) for (n in intArrayOf(1, 50, 900, 20_000)) { val l = VoiceFx.speak(FloatArray(n), rate, mic); for (s in l.pcm) assertTrue(s.isFinite()) }
    }

    @Test fun theSilencesAroundThePhraseAreCutButNotTheWords() {
        val x = room(0.4f) + vowel(250f, 0.5f) + room(0.3f) + vowel(280f, 0.5f) + room(0.6f); val l = VoiceFx.speak(x, rate)
        assertTrue("${l.ms}", l.ms in 1_300f..1_650f); assertEquals(l.ms, l.lips.count * VoiceShape.HOP_MS.toFloat(), 40f)
        assertTrue(l.lips.openAt(300f) > 0.5f); assertTrue(l.lips.openAt(720f) < 0.2f)
    }

    // ------------------------------------------------------------------ attraper une phrase
    private fun SpeechCatcher.hear(x: FloatArray): List<FloatArray> { val out = ArrayList<FloatArray>(); for (i in 0..x.size - block step block) push(x.copyOfRange(i, i + block))?.let { out.add(it) }; return out }
    private fun room(seconds: Float, level: Float = 0.002f): FloatArray { val r = java.util.Random(1); return FloatArray((rate * seconds).toInt()) { (r.nextGaussian() * level).toFloat() } }

    @Test fun aPhraseIsCaughtWholeAndAlone() {
        val c = SpeechCatcher(rate); val said = c.hear(room(1f) + vowel(280f, 0.9f, 0.2f) + room(1.2f))
        assertEquals(1, said.size); val ms = said[0].size * 1000f / rate
        assertTrue("$ms", ms in 1_000f..1_500f)
    }
    @Test fun aShortPauseDoesNotCutThePhrase() = assertEquals(1, SpeechCatcher(rate).hear(room(1f) + vowel(280f, 0.5f, 0.2f) + room(0.35f) + vowel(300f, 0.5f, 0.2f) + room(1.2f)).size)
    @Test fun aQuietRoomAndABlowerSayNothing() {
        assertEquals(0, SpeechCatcher(rate).hear(room(6f)).size)
        assertEquals(0, SpeechCatcher(rate).hear(room(1f) + room(20f, 0.05f)).size)
    }
    @Test fun aNonStopTalkerIsAnsweredAnyway() {
        val x = room(0.5f); var all = x; repeat(12) { all = all + vowel(260f + it * 8, 0.45f, 0.25f) + room(0.25f) }
        val c = SpeechCatcher(rate); val said = c.hear(all)
        assertTrue(said.isNotEmpty()); assertTrue(said[0].size <= rate * 8)
    }
    @Test fun whatIsHeardWhileItTalksIsForgotten() {
        val c = SpeechCatcher(rate); c.hear(room(1f) + vowel(280f, 0.5f, 0.2f)); assertTrue(c.speaking)
        c.drop(); assertTrue(!c.speaking); assertNull(c.push(FloatArray(c.block))); assertNotNull(c)
    }

    // ------------------------------------------------------------------ extraits à écouter (seulement si les fichiers sont là)
    /** Dossier local (jamais commité) : des .wav 16 bits mono en entrée, ce que la mascotte répète en sortie. */
    @Test fun writesExtractsToListenTo() {
        val dir = listOf(File(".tmp/voix"), File("../.tmp/voix")).firstOrNull { it.isDirectory }; assumeTrue(dir != null)
        val out = File(dir, "out").also { it.mkdirs() }; val report = StringBuilder()
        for (f in dir!!.listFiles { x -> x.extension == "wav" }!!.sorted()) {
            val b = ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN); val r = b.getInt(24); var at = 12
            while (b.getInt(at) != 0x61746164) at += 8 + b.getInt(at + 4)
            val x = FloatArray((b.capacity() - at - 8) / 2) { b.getShort(at + 8 + it * 2) / 32768f }
            val t0 = System.nanoTime(); val l = VoiceFx.speak(x, r); val ms = (System.nanoTime() - t0) / 1e6
            report.append("${f.name} rate=$r force=${VoiceFx.loudness(x, r)} ${x.size * 1000L / r} ms -> ${l.ms.toInt()} ms, calcul ${"%.0f".format(ms)} ms, force ${"%.3f".format(VoiceFx.loudness(l.pcm, r))} pic ${"%.2f".format(l.pcm.maxOf { abs(it) })}\n")
            val w = ByteBuffer.allocate(44 + l.pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            w.put("RIFF".toByteArray()).putInt(36 + l.pcm.size * 2).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(r).putInt(r * 2).putShort(2).putShort(16).put("data".toByteArray()).putInt(l.pcm.size * 2)
            for (s in l.pcm) w.putShort((s * 32767f).toInt().toShort())
            File(out, f.name).writeBytes(w.array())
        }
        File(out, "mesures.txt").writeText(report.toString())
    }
}
