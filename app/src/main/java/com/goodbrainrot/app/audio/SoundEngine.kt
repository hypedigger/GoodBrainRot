package com.goodbrainrot.app.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Tous les sons de l'app (piano, xylophone, victoire, erreur, véhicules…)
 * sont synthétisés programmatiquement : aucun fichier audio à embarquer.
 */
object SoundEngine {
    private const val SAMPLE_RATE = 44100
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val pcmCache = PcmCache(8_000_000)   // 16 Mo

    // Volumes par catégorie pour le shmup (0..1), réglables dans les options.
    @Volatile var shotVolume = 0.85f      // tirs du vaisseau
    @Volatile var explosionVolume = 0.85f // explosions (ennemis, boss)
    @Volatile var pickupVolume = 0.55f    // bruits des objets ramassés (masquaient la musique)

    /**
     * Génère les fréquences de `count` touches blanches consécutives.
     * L'octave de départ descend quand il y a beaucoup de touches, pour
     * garder un registre agréable (15 touches = Do4→Do6 comme un vrai piano).
     */
    fun whiteKeyFrequencies(count: Int): List<Double> {
        val pattern = listOf(0, 2, 4, 5, 7, 9, 11) // touches blanches en demi-tons depuis Do
        val startMidi = when {
            count <= 15 -> 60 // Do4
            count <= 29 -> 48 // Do3
            else -> 36        // Do2
        }
        return (0 until count).map { i ->
            val midi = startMidi + (i / 7) * 12 + pattern[i % 7]
            440.0 * 2.0.pow((midi - 69) / 12.0)
        }
    }

    // ------------------------------------------------------------------
    // Synthèse de base
    // ------------------------------------------------------------------

    /**
     * Timbre piano plus réaliste : partiels légèrement inharmoniques, chacun avec
     * sa propre décroissance (les aigus s'éteignent plus vite), + un court bruit
     * d'attaque (le « marteau ») et une longue résonance de la fondamentale.
     */
    private val pianoAmp = doubleArrayOf(1.0, 0.62, 0.40, 0.26, 0.16, 0.10, 0.06)
    private val pianoDecay = doubleArrayOf(1.6, 2.4, 3.2, 4.2, 5.6, 7.2, 9.0)

    private fun synthPiano(freq: Double, durationMs: Int): ShortArray {
        val n = SAMPLE_RATE * durationMs / 1000
        val data = ShortArray(n)
        val rnd = java.util.Random(1234)
        val twoPi = 2 * PI
        for (i in 0 until n) {
            val t = i.toDouble() / SAMPLE_RATE
            var s = 0.0
            for (p in 1..pianoAmp.size) {
                // inharmonicité : les partiels montent un peu plus haut que les multiples exacts
                val fp = freq * p * (1.0 + 0.0007 * p * p)
                if (fp > SAMPLE_RATE / 2) break
                s += pianoAmp[p - 1] * exp(-pianoDecay[p - 1] * t) * sin(twoPi * fp * t)
            }
            // marteau : petit bruit sur les 8 premières ms
            if (t < 0.008) s += (rnd.nextDouble() * 2 - 1) * 0.6 * (1.0 - t / 0.008)
            val attack = min(1.0, t / 0.003)
            s *= attack * 0.30
            data[i] = (s * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
        }
        return data
    }

    /**
     * Piano jouet (lames de métal frappées, petite caisse) : harmoniques qui s'éteignent vite,
     * un bref « plink » métallique à l'attaque, AUCUN bruit de marteau. La caisse ([toyBody])
     * laisse peu passer le grave : dans le bas du clavier ce sont les harmoniques qui portent
     * la note, elle reste donc audible sur le petit haut-parleur d'un téléphone.
     */
    private val toyAmp = doubleArrayOf(1.0, 0.42, 0.20, 0.11, 0.07, 0.045, 0.03, 0.02)
    private val toyTau = doubleArrayOf(1.0, 0.62, 0.45, 0.34, 0.27, 0.22, 0.18, 0.15)

    private fun toyBody(f: Double): Double = when {
        f < 700.0 -> max(0.05, (f / 700.0).pow(1.6))
        f > 2500.0 -> (2500.0 / f).pow(1.2)
        else -> 1.0
    }

    private fun synthToyPiano(freq: Double, durationMs: Int): ShortArray {
        val n = SAMPLE_RATE * durationMs / 1000
        val buf = DoubleArray(n)
        fun partial(f: Double, amp: Double, tau: Double) {
            if (f > 14000.0 || amp <= 0.0) return
            val step = 2 * PI * f / SAMPLE_RATE
            val k = exp(-1.0 / (tau * SAMPLE_RATE))
            var env = amp
            for (i in 0 until n) {
                buf[i] += env * sin(step * i)
                env *= k
            }
        }
        // les notes graves résonnent plus longtemps que les aiguës
        val tau = (0.55 * (261.63 / freq).pow(0.35)).coerceIn(0.16, 0.85)
        for (h in toyAmp.indices) {
            val f = freq * (h + 1) * (1.0 + 0.0004 * (h + 1) * (h + 1))
            partial(f, toyAmp[h] * toyBody(f), tau * toyTau[h])
        }
        // le « plink » de la lame : un partiel inharmonique très bref
        val tine = freq * 6.27
        if (tine < 12000.0) partial(tine, 0.16 * toyBody(tine), 0.045)

        var peak = 1e-9
        val attack = SAMPLE_RATE * 0.004
        val release = SAMPLE_RATE * 0.04
        for (i in 0 until n) {
            // montée et extinction en cosinus : ni clic au début, ni coupure sèche à la fin
            val a = 0.5 - 0.5 * cos(PI * min(1.0, i / attack))
            val r = 0.5 - 0.5 * cos(PI * min(1.0, (n - 1 - i) / release))
            buf[i] *= a * r
            peak = max(peak, abs(buf[i]))
        }
        // volume : même crête partout, un peu plus pour le grave, aigus retenus (l'oreille y est plus sensible)
        var gain = (0.5 + 0.12 * ((523.25 - freq) / 261.62).coerceIn(0.0, 1.0)) / peak
        if (freq > 880.0) gain *= (880.0 / freq).pow(0.45)
        return ShortArray(n) { (buf[it] * gain * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort() }
    }

    /** Timbre « xylophone » : brillant, métallique, décroissance rapide. */
    private fun synthXylo(freq: Double, durationMs: Int): ShortArray {
        val n = SAMPLE_RATE * durationMs / 1000
        val data = ShortArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / SAMPLE_RATE
            var s = sin(2 * PI * freq * t) +
                    0.50 * sin(2 * PI * freq * 3.0 * t) +
                    0.25 * sin(2 * PI * freq * 6.3 * t) // partiel inharmonique métallique
            val attack = min(1.0, t / 0.003)
            val release = exp(-9.0 * t)
            s = s * attack * release / 1.75
            data[i] = (s * 0.8 * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
        }
        return data
    }

    /** Balayage de fréquence (sirènes, avion, fusée…). */
    private fun synthSweep(fromHz: Double, toHz: Double, durationMs: Int): ShortArray {
        val n = SAMPLE_RATE * durationMs / 1000
        val data = ShortArray(n)
        var phase = 0.0
        for (i in 0 until n) {
            val t = i.toDouble() / SAMPLE_RATE
            val progress = i.toDouble() / n
            val f = fromHz + (toHz - fromHz) * progress
            phase += 2 * PI * f / SAMPLE_RATE
            var s = sin(phase) + 0.3 * sin(phase * 2)
            val attack = min(1.0, t / 0.01)
            val fadeOut = min(1.0, (n - i).toDouble() / (SAMPLE_RATE * 0.05))
            s = s * attack * fadeOut / 1.3
            data[i] = (s * 0.75 * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
        }
        return data
    }

    /**
     * Klaxon d'alarme d'arcade : onde carrée (harsh) + léger vibrato, enveloppe attaque/relâche.
     * Utilisé pour les alarmes WARNING / CAUTION.
     */
    private fun synthBuzzer(freqHz: Double, durationMs: Int, vibHz: Double, harsh: Double): ShortArray {
        val n = SAMPLE_RATE * durationMs / 1000
        val data = ShortArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / SAMPLE_RATE
            val f = freqHz * (1.0 + 0.02 * sin(2 * PI * vibHz * t))
            val ph = (t * f) % 1.0
            val square = if (ph < 0.5) 1.0 else -1.0
            var s = square * harsh + sin(2 * PI * f * t) * (1.0 - harsh)
            val attack = min(1.0, t / 0.006)
            val fadeOut = min(1.0, (n - i).toDouble() / (SAMPLE_RATE * 0.03))
            s *= attack * fadeOut
            data[i] = (s * 0.5 * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
        }
        return data
    }

    /** Plafond de voix synthétisées simultanées : au-delà, la plus ancienne est coupée. */
    private const val MAX_SYNTH_VOICES = 24

    // Pistes en cours, de la plus ancienne à la plus récente (ordre d'insertion), avec la
    // coroutine qui les porte : l'annuler libère la piste tout de suite. Accès sous verrou.
    private val activeTracks = LinkedHashMap<AudioTrack, Job?>()

    // Incrémenté à chaque stopAll : les sons différés (écho, strum) lancés avant ne partent plus.
    @Volatile private var stopGeneration = 0

    /**
     * Coupe TOUS les sons en cours : synthèse, SFX et échantillons d'instruments / de kits
     * (sortie d'un écran d'instrument, app en arrière-plan).
     */
    fun stopAll() {
        stopGeneration++
        synchronized(activeTracks) {
            for (t in activeTracks.keys.toList()) {
                try { t.pause() } catch (_: Exception) {}
                try { t.flush() } catch (_: Exception) {}
            }
        }
        try { Sfx.stopAll() } catch (_: Exception) {}
        try { SamplePool.stopAll() } catch (_: Exception) {}
    }

    /** Coupe tous les SFX synthétisés (ex. démo d'attract-mode derrière le tableau des scores). */
    @Volatile var muted = false
    /** App en arrière-plan : coupe TOUT SFX (le directeur du jeu tourne encore en coroutine). */
    @Volatile var appPaused = false

    private fun play(pcm: ShortArray, durationMs: Int, volume: Float) {
        if (muted || appPaused) return
        scope.launch {
            val track = try {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(SAMPLE_RATE)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(pcm.size * 2)
                    .build()
            } catch (e: Exception) {
                return@launch
            }
            val self = coroutineContext[Job]
            synchronized(activeTracks) {
                // plafond de voix : la plus ancienne est libérée (taper très vite n'épuise plus
                // les pistes audio et ne sature plus le mixeur)
                while (activeTracks.size >= MAX_SYNTH_VOICES) {
                    val oldest = activeTracks.keys.first()
                    val oldestJob = activeTracks.remove(oldest)
                    try { oldest.pause() } catch (_: Exception) {}
                    oldestJob?.cancel()   // → son bloc finally relâche la piste
                }
                activeTracks[track] = self
            }
            try {
                track.write(pcm, 0, pcm.size)
                track.setVolume(volume)
                track.play()
                delay(durationMs.toLong() + 100)
            } catch (_: IllegalStateException) {
                // piste perdue (service audio redémarré) : ce son est simplement sauté
            } finally {
                synchronized(activeTracks) { activeTracks.remove(track) }
                try { track.release() } catch (_: Exception) {}
            }
        }
    }

    private fun cached(key: String, builder: () -> ShortArray): ShortArray =
        pcmCache.getOrPut(key, builder)

    /**
     * Comme [play] avec un son mis en cache, mais la première synthèse (jusqu'à ~20 ms pour
     * une note de piano) se fait hors du thread appelant : plus d'à-coup de l'écran.
     */
    private fun playCached(key: String, durationMs: Int, volume: Float, builder: () -> ShortArray) {
        if (muted || appPaused) return
        val ready = pcmCache[key]
        if (ready != null) play(ready, durationMs, volume)
        else scope.launch { play(cached(key, builder), durationMs, volume) }
    }

    // ------------------------------------------------------------------
    // API publique
    // ------------------------------------------------------------------

    fun playTone(freq: Double, durationMs: Int = 700, volume: Float = 1f) {
        playCached("p:$freq:$durationMs", durationMs, volume) { synthPiano(freq, durationMs) }
    }

    /** Note de piano jouet (voir [synthToyPiano]). */
    fun playToyPiano(freq: Double, volume: Float = 1f) {
        playCached("toy:$freq", TOY_MS, volume) { synthToyPiano(freq, TOY_MS) }
    }

    /** Prépare d'avance les notes du piano jouet (à appeler hors du thread principal). */
    fun prepareToyPiano(freqs: List<Double>) {
        for (f in freqs) cached("toy:$f") { synthToyPiano(f, TOY_MS) }
    }

    private const val TOY_MS = 1000

    fun playXylo(freq: Double, durationMs: Int = 600, volume: Float = 1f) {
        playCached("x:$freq:$durationMs", durationMs, volume) { synthXylo(freq, durationMs) }
    }

    fun playBuzzer(freqHz: Double, durationMs: Int, vibHz: Double, harsh: Double, volume: Float) {
        val pcm = cached("bz:$freqHz:$durationMs:$vibHz:$harsh") { synthBuzzer(freqHz, durationMs, vibHz, harsh) }
        play(pcm, durationMs, volume)
    }

    fun playSweep(fromHz: Double, toHz: Double, durationMs: Int, volume: Float = 0.8f) {
        val pcm = cached("s:$fromHz:$toHz:$durationMs") { synthSweep(fromHz, toHz, durationMs) }
        play(pcm, durationMs, volume)
    }

    /** Éclatement zen : petit « plop » doux d'eau, descente sinusoïdale courte. */
    fun playZenPop() {
        val start = 560.0 + Random.nextDouble(-70.0, 90.0)
        playSweep(start, start * 0.55, 170, 0.4f)
    }

    /**
     * Pop de bulle agréable (« bloup » d'eau) : la hauteur monte vite puis
     * s'éteint en cloche douce. Hauteur aléatoire → varié et plaisant à répéter.
     */
    /**
     * Toucher sur une grosse bulle qui tient encore : « bloup » élastique et rond, un cran plus aigu à
     * chaque toucher ([step] = 1 à 4), pour qu'on entende la bulle se tendre avant d'éclater.
     */
    fun playBubbleHit(step: Int) {
        val durMs = 170
        val n = SAMPLE_RATE * durMs / 1000
        val base = 240.0 * Math.pow(1.122, (step - 1).coerceIn(0, 6).toDouble())   // un ton de plus à chaque cran
        val data = ShortArray(n)
        var phase = 0.0
        for (i in 0 until n) {
            val t = i.toDouble() / SAMPLE_RATE
            val prog = i.toDouble() / n
            // la note plonge un peu puis remonte : effet de membrane qui s'enfonce et rebondit
            val f = base * (1.0 - 0.18 * sin(PI * min(1.0, prog * 1.6)) + 0.55 * prog * prog)
            phase += 2 * PI * f / SAMPLE_RATE
            var s = sin(phase) + 0.30 * sin(phase * 2) * exp(-t / 0.03) + 0.10 * sin(phase * 3) * exp(-t / 0.015)
            val attack = min(1.0, t / 0.004)
            s *= attack * exp(-t / 0.075)
            data[i] = (s * 0.55 * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
        }
        play(data, durMs, 0.7f)
    }

    /** Gamme de do sur neuf degrés : un par toucher de la bulle surprise, le dixième est la fête. */
    private val TREASURE_SCALE = doubleArrayOf(523.25, 587.33, 659.25, 698.46, 783.99, 880.0, 987.77, 1046.5, 1174.66)

    /**
     * Toucher sur la bulle surprise (celle du canard de bain) : un « couic » de jouet en caoutchouc doublé d'une
     * note de xylophone qui monte la gamme d'un degré à chaque toucher ([step] = 1 à 9). On entend qu'on approche.
     */
    fun playTreasureHit(step: Int) {
        val k = (step - 1).coerceIn(0, TREASURE_SCALE.size - 1)
        val f = TREASURE_SCALE[k]
        playXylo(f, 420, 0.40f)
        playCached("couic:$k", SQUEAK_MS, 0.50f) { synthSqueak(f * 2.0) }
    }

    /** La bulle surprise éclate : gros « pop », montée de xylophone jusqu'à l'accord, et deux couics ravis du canard. */
    fun playTreasureBurst() {
        scope.launch {
            playSweep(280.0, 1250.0, 150, 0.75f)
            for (f in listOf(523.25, 659.25, 783.99, 1046.5, 1318.5, 1567.98)) {
                playXylo(f, 500, 0.55f)
                delay(46)
            }
            playXylo(2093.0, 1100, 0.70f); playXylo(1567.98, 1100, 0.45f); playXylo(1318.5, 1100, 0.45f)
            delay(190)
            playCached("couic:hi1", SQUEAK_MS, 0.55f) { synthSqueak(2093.0) }
            delay(160)
            playCached("couic:hi2", SQUEAK_MS, 0.55f) { synthSqueak(2637.0) }
        }
    }

    private const val SQUEAK_MS = 150

    /** Couic de canard en caoutchouc : note nasillarde qui grimpe d'un coup puis retombe. */
    private fun synthSqueak(freq: Double): ShortArray {
        val n = SAMPLE_RATE * SQUEAK_MS / 1000
        val data = ShortArray(n)
        var phase = 0.0
        for (i in 0 until n) {
            val t = i.toDouble() / SAMPLE_RATE
            val prog = i.toDouble() / n
            val bend = sin(PI * min(1.0, prog * 1.35))
            val f = freq * (0.70 + 0.34 * bend) * (1.0 + 0.012 * sin(2 * PI * 55.0 * t))
            phase += 2 * PI * f / SAMPLE_RATE
            var s = sin(phase) + 0.42 * sin(phase * 2) + 0.16 * sin(phase * 3)
            val attack = min(1.0, t / 0.006)
            s *= attack * Math.pow(sin(PI * min(1.0, prog * 0.96 + 0.04)), 0.7)
            data[i] = (s * 0.34 * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
        }
        return data
    }

    fun playBubblePop() = playBubblePopAt(430.0 + Random.nextDouble(0.0, 360.0), 0.6f)

    /**
     * Jackpot du canard : les bulles soufflées par l'onde éclatent chacune un cran plus haut ([step] = 0, 1, 2…),
     * le même « bloup » que d'habitude.
     */
    fun playBubblePopRising(step: Int) = playBubblePopAt(460.0 * Math.pow(1.0905, step.coerceIn(0, 12).toDouble()), 0.5f)

    /** Les deux couics ravis du canard libéré (ceux de la fin de [playTreasureBurst]). */
    fun playDuckCheer() {
        scope.launch {
            playCached("couic:hi1", SQUEAK_MS, 0.55f) { synthSqueak(2093.0) }
            delay(160)
            playCached("couic:hi2", SQUEAK_MS, 0.55f) { synthSqueak(2637.0) }
        }
    }

    private fun playBubblePopAt(base: Double, volume: Float) {
        val durMs = 130
        val n = SAMPLE_RATE * durMs / 1000
        val data = ShortArray(n)
        var phase = 0.0
        for (i in 0 until n) {
            val prog = i.toDouble() / n
            val f = base * (1.0 + 1.5 * prog) // glisse vers l'aigu
            phase += 2 * PI * f / SAMPLE_RATE
            var s = sin(phase) + 0.22 * sin(phase * 2)
            s *= sin(PI * prog) // enveloppe en cloche (attaque + extinction douces)
            data[i] = (s * 0.5 * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
        }
        play(data, durMs, volume)
    }

    /** Fracas : grosse branche / guitare qui se casse (bois sec + esquilles + cordes qui cèdent). */
    fun playSmash() {
        scope.launch {
            // Gros craquement de bois (sec, sourd) + thud grave
            play(synthNoiseBurst(95, 34.0, 0.22, Random.nextInt(9999)), 95, 1f)
            playSweep(125.0, 45.0, 230, 0.9f)
            // Esquilles / éclats de bois
            repeat(4) {
                delay(Random.nextLong(35, 95))
                val dur = Random.nextInt(40, 85)
                play(synthNoiseBurst(dur, 26.0, 0.28 + Random.nextDouble(0.0, 0.3), Random.nextInt(9999)), dur, 0.7f)
            }
            // Cordes qui cèdent : cluster grave dissonant, timbre métal
            for (f in listOf(82.41, 116.5, 155.0)) {
                playGuitar(f * (0.58 + Random.nextDouble(0.0, 0.12)), GuitarTimbre.METAL, 500, 0.55f)
            }
        }
    }

    /** Petit son « annuler » (dessin) : blip descendant doux. */
    fun playUndo() = playSweep(720.0, 340.0, 150, 0.4f)

    /** Son « effacer tout » (dessin) : balayage feutré. */
    fun playErase() {
        play(synthNoiseBurst(300, 7.0, 0.55, Random.nextInt(10000)), 300, 0.4f)
    }

    /** Shimmer magique (grosse bulle arc-en-ciel + licornes) : arpège cristallin. */
    fun playMagic() {
        scope.launch {
            for (f in listOf(659.25, 783.99, 987.77, 1318.5, 1567.98, 2093.0)) {
                playXylo(f, 600, 0.7f)
                delay(70)
            }
        }
    }

    /** Carillon : note cristalline aléatoire (pentatonique aiguë). */
    fun playChime() {
        val notes = listOf(1046.5, 1174.7, 1318.5, 1568.0, 1760.0, 2093.0)
        playXylo(notes.random(), 900, 0.8f)
    }

    /** Bonne réponse (un peu sous le niveau de la voix, qui parle juste après) : arpège de célesta do-mi-sol-do, rendu d'un seul tenant avec sa réverbération. */
    fun playVictory() = playCached("success", SUCCESS_MS, 0.45f) { synthSuccess() }

    private const val SUCCESS_MS = 1600

    /**
     * Carillon de réussite. Quatre notes de célesta (deux voix à peine désaccordées, partiels qui
     * s'éteignent d'autant plus vite qu'ils sont aigus), une nappe do-sol très douce qui donne du corps
     * sur un haut-parleur de téléphone, puis une réverbération de Schroeder (4 peignes, 2 passe-tout).
     */
    private fun synthSuccess(): ShortArray {
        val total = SAMPLE_RATE * SUCCESS_MS / 1000
        val dry = DoubleArray(total)
        // fréquence, départ (s), décroissance (s), niveau
        val notes = arrayOf(
            doubleArrayOf(1046.50, 0.000, 0.26, 0.80), doubleArrayOf(1318.51, 0.075, 0.28, 0.85),
            doubleArrayOf(1567.98, 0.150, 0.30, 0.90), doubleArrayOf(2093.00, 0.235, 0.50, 1.00)
        )
        for (note in notes) {
            val start = (note[1] * SAMPLE_RATE).toInt()
            val tau = note[2]
            for (i in start until total) {
                val t = (i - start).toDouble() / SAMPLE_RATE
                var s = 0.0
                for (det in doubleArrayOf(-0.0017, 0.0017)) {
                    val w = 2 * PI * note[0] * (1 + det) * t
                    s += sin(w) * exp(-t / tau) +
                        0.32 * sin(2 * w) * exp(-t / (tau * 0.55)) +
                        0.10 * sin(3 * w) * exp(-t / (tau * 0.35)) +
                        0.07 * sin(4.2 * w) * exp(-t / (tau * 0.12))
                }
                val attack = 0.5 - 0.5 * cos(PI * min(1.0, t / 0.002))
                dry[i] += s * attack * note[3] / 2
            }
        }
        for (i in 0 until total) {
            val t = i.toDouble() / SAMPLE_RATE
            dry[i] += (sin(2 * PI * 523.25 * t) + 0.6 * sin(2 * PI * 783.99 * t)) * min(1.0, t / 0.12) * exp(-t / 0.45) * 0.16
        }
        var wet = DoubleArray(total)
        val combs = arrayOf(doubleArrayOf(0.0297, 0.74), doubleArrayOf(0.0371, 0.72), doubleArrayOf(0.0411, 0.70), doubleArrayOf(0.0437, 0.68))
        val comb = DoubleArray(total)
        for (c in combs) {
            val k = (c[0] * SAMPLE_RATE).toInt()
            for (i in 0 until total) {
                comb[i] = dry[i] + if (i >= k) c[1] * comb[i - k] else 0.0
                wet[i] += comb[i] / combs.size
            }
        }
        for (d in doubleArrayOf(0.005, 0.0017)) {
            val k = (d * SAMPLE_RATE).toInt()
            val y = DoubleArray(total)
            for (i in 0 until total) {
                y[i] = -0.7 * wet[i] + (if (i >= k) wet[i - k] + 0.7 * y[i - k] else 0.0)
            }
            wet = y
        }
        val fade = (0.12 * SAMPLE_RATE).toInt()
        var peak = 1e-9
        for (i in 0 until total) {
            var s = dry[i] + 0.22 * wet[i]
            val left = total - 1 - i
            if (left < fade) s *= 0.5 - 0.5 * cos(PI * left / fade)
            dry[i] = s
            if (abs(s) > peak) peak = abs(s)
        }
        val gain = 0.72 / peak
        return ShortArray(total) { (dry[it] * gain * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort() }
    }

    // ------------------------------------------------------------------
    // Jingles « orchestre » : cuivres, glockenspiel, cymbale, réverbération — rendus d'un seul tenant
    // ------------------------------------------------------------------

    /**
     * Note de cuivre : deux voix à peine désaccordées, harmoniques en 1/n filtrées par un passe-bas qui
     * s'ouvre avec l'attaque (le son « éclate » puis s'arrondit), vibrato qui n'arrive qu'après un quart de
     * seconde. [hold] = durée tenue avant le relâchement.
     */
    private fun addBrass(buf: DoubleArray, freq: Double, start: Double, hold: Double, level: Double, release: Double = 0.14) {
        val first = (start * SAMPLE_RATE).toInt()
        val last = min(buf.size, ((start + hold + release * 6) * SAMPLE_RATE).toInt())
        val partials = min(12, (9000.0 / freq).toInt()).coerceAtLeast(1)
        val phase = doubleArrayOf(0.0, 0.0)
        val detune = doubleArrayOf(1 - 0.0028, 1 + 0.0028)
        for (i in first until last) {
            val t = (i - first).toDouble() / SAMPLE_RATE
            val attack = 0.5 - 0.5 * cos(PI * min(1.0, t / 0.028))
            val env = attack * exp(-t / 3.0) * (if (t > hold) exp(-(t - hold) / release) else 1.0)
            val cutoff = 700.0 + 5200.0 * env * (0.45 + 0.55 * exp(-t / 0.35))
            val vibrato = 1 + 0.0045 * sin(2 * PI * 5.6 * t) * ((t - 0.25) / 0.3).coerceIn(0.0, 1.0)
            var s = 0.0
            for (v in 0..1) {
                phase[v] += 2 * PI * freq * detune[v] * vibrato / SAMPLE_RATE
                for (n in 1..partials) {
                    val ratio = n * freq / cutoff
                    s += sin(n * phase[v]) / (n * (1 + ratio * ratio))
                }
            }
            buf[i] += s * env * level * 0.5
        }
    }

    /** Note de glockenspiel : fondamentale pure + partiels inharmoniques très brefs (le « ting » du métal). */
    private fun addGlock(buf: DoubleArray, freq: Double, start: Double, level: Double, tau: Double = 0.45) {
        val first = (start * SAMPLE_RATE).toInt()
        val last = min(buf.size, ((start + tau * 6) * SAMPLE_RATE).toInt())
        for (i in first until last) {
            val t = (i - first).toDouble() / SAMPLE_RATE
            val w = 2 * PI * freq * t
            val attack = 0.5 - 0.5 * cos(PI * min(1.0, t / 0.0015))
            buf[i] += attack * level * (
                sin(w) * exp(-t / tau) +
                    0.38 * sin(2.76 * w) * exp(-t / (tau * 0.30)) +
                    0.16 * sin(5.40 * w) * exp(-t / (tau * 0.12))
                )
        }
    }

    /** Souffle de cymbale : bruit blanc débarrassé de ses graves, qui s'éteint en [tau] secondes. */
    private fun addShimmer(buf: DoubleArray, start: Double, tau: Double, level: Double, seed: Int) {
        val rnd = Random(seed)
        val first = (start * SAMPLE_RATE).toInt()
        val last = min(buf.size, ((start + tau * 6) * SAMPLE_RATE).toInt())
        var prev = 0.0
        var smooth = 0.0
        for (i in first until last) {
            val t = (i - first).toDouble() / SAMPLE_RATE
            val white = rnd.nextDouble() * 2 - 1
            val high = white - prev            // passe-haut : ne garde que le brillant
            prev = white
            smooth += 0.55 * (high - smooth)   // adoucit l'extrême aigu, agressif sur un petit haut-parleur
            buf[i] += smooth * min(1.0, t / 0.012) * exp(-t / tau) * level
        }
    }

    /** Réverbération de Schroeder (4 peignes, 2 passe-tout), fondu de fin, puis mise à niveau. */
    private fun reverbMaster(dry: DoubleArray, wetMix: Double, level: Double = 0.78): ShortArray {
        val total = dry.size
        var wet = DoubleArray(total)
        val combs = arrayOf(doubleArrayOf(0.0297, 0.80), doubleArrayOf(0.0371, 0.78), doubleArrayOf(0.0411, 0.76), doubleArrayOf(0.0437, 0.74))
        val comb = DoubleArray(total)
        for (c in combs) {
            val k = (c[0] * SAMPLE_RATE).toInt()
            for (i in 0 until total) {
                comb[i] = dry[i] + if (i >= k) c[1] * comb[i - k] else 0.0
                wet[i] += comb[i] / combs.size
            }
        }
        for (d in doubleArrayOf(0.005, 0.0017)) {
            val k = (d * SAMPLE_RATE).toInt()
            val y = DoubleArray(total)
            for (i in 0 until total) {
                y[i] = -0.7 * wet[i] + (if (i >= k) wet[i - k] + 0.7 * y[i - k] else 0.0)
            }
            wet = y
        }
        val fade = (0.15 * SAMPLE_RATE).toInt()
        var peak = 1e-9
        for (i in 0 until total) {
            var s = dry[i] + wetMix * wet[i]
            // saturation douce : les crêtes de l'accord s'arrondissent au lieu d'écrêter
            s = s / (1 + 0.35 * abs(s))
            val left = total - 1 - i
            if (left < fade) s *= 0.5 - 0.5 * cos(PI * left / fade)
            dry[i] = s
            if (abs(s) > peak) peak = abs(s)
        }
        val gain = level / peak
        return ShortArray(total) { (dry[it] * gain * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort() }
    }

    private const val LEVEL_UP_MS = 2300
    private const val FANFARE_MS = 2900

    /**
     * Montée de niveau : trois notes de cuivres qui grimpent (sol-do-mi) vers un grand accord de do majeur
     * tenu, coiffé d'une cascade de glockenspiel et d'un souffle de cymbale, sur une basse qui donne du poids.
     */
    private fun synthLevelUp(): ShortArray {
        val dry = DoubleArray(SAMPLE_RATE * LEVEL_UP_MS / 1000)
        // levée
        addBrass(dry, 392.00, 0.00, 0.085, 0.55, release = 0.05)
        addBrass(dry, 523.25, 0.11, 0.085, 0.60, release = 0.05)
        addBrass(dry, 659.25, 0.22, 0.085, 0.66, release = 0.05)
        // accord tenu
        val hit = 0.34
        addBrass(dry, 261.63, hit, 0.95, 0.42, release = 0.20)
        addBrass(dry, 523.25, hit, 0.95, 0.50, release = 0.20)
        addBrass(dry, 659.25, hit, 0.95, 0.46, release = 0.20)
        addBrass(dry, 783.99, hit, 0.95, 0.50, release = 0.20)
        addBrass(dry, 1046.50, hit, 0.95, 0.42, release = 0.20)
        // basse ronde
        val first = (hit * SAMPLE_RATE).toInt()
        for (i in first until dry.size) {
            val t = (i - first).toDouble() / SAMPLE_RATE
            dry[i] += (sin(2 * PI * 130.81 * t) + 0.5 * sin(2 * PI * 261.63 * t)) * min(1.0, t / 0.01) * exp(-t / 0.55) * 0.30
        }
        // cascade de glockenspiel + cymbale
        val run = doubleArrayOf(1046.50, 1318.51, 1567.98, 2093.00, 2637.02, 3135.96)
        for ((k, f) in run.withIndex()) addGlock(dry, f, hit + 0.02 + k * 0.058, 0.20 + 0.03 * k, tau = 0.40 + 0.06 * k)
        addShimmer(dry, hit, 0.42, 0.20, seed = 71)
        return reverbMaster(dry, wetMix = 0.30)
    }

    /**
     * Fanfare de fin de série : la même mélodie qu'avant (do do ré mi, mi ré mi sol), jouée par les cuivres
     * doublés au glockenspiel, avec un accord final tenu et sa cymbale.
     */
    private fun synthFanfare(): ShortArray {
        val dry = DoubleArray(SAMPLE_RATE * FANFARE_MS / 1000)
        val melody = arrayOf(
            523.25 to 160, 523.25 to 160, 587.33 to 160, 659.25 to 320,
            659.25 to 160, 587.33 to 160, 659.25 to 160, 783.99 to 480
        )
        var at = 0.0
        for ((index, note) in melody.withIndex()) {
            val (freq, ms) = note
            val lastNote = index == melody.lastIndex
            val hold = if (lastNote) 0.85 else ms / 1000.0 * 0.78
            addBrass(dry, freq, at, hold, 0.62, release = if (lastNote) 0.22 else 0.06)
            addGlock(dry, freq * 2, at, 0.16, tau = if (lastNote) 0.6 else 0.25)
            if (lastNote) {
                // accord final sous la dernière note
                addBrass(dry, 261.63, at, hold, 0.40, release = 0.22)
                addBrass(dry, 392.00, at, hold, 0.40, release = 0.22)
                addBrass(dry, 523.25, at, hold, 0.44, release = 0.22)
                addBrass(dry, 659.25, at, hold, 0.40, release = 0.22)
                addShimmer(dry, at, 0.45, 0.20, seed = 73)
                val first = (at * SAMPLE_RATE).toInt()
                for (i in first until dry.size) {
                    val t = (i - first).toDouble() / SAMPLE_RATE
                    dry[i] += (sin(2 * PI * 130.81 * t) + 0.5 * sin(2 * PI * 261.63 * t)) * min(1.0, t / 0.01) * exp(-t / 0.6) * 0.30
                }
                for ((k, f) in doubleArrayOf(1567.98, 2093.00, 2637.02, 3135.96).withIndex()) {
                    addGlock(dry, f, at + 0.03 + k * 0.06, 0.20, tau = 0.5)
                }
            }
            at += ms / 1000.0
        }
        return reverbMaster(dry, wetMix = 0.28)
    }

    /** Montée de niveau. */
    fun playLevelUp() = playCached("levelup", LEVEL_UP_MS, 0.95f) { synthLevelUp() }

    /** Fanfare plus longue pour l'écran de notation de fin de série. */
    fun playFanfare() = playCached("fanfare", FANFARE_MS, 0.95f) { synthFanfare() }

    /** Prépare en tâche de fond les jingles du quiz : le premier joué part alors sans retard. */
    fun warmJingles() {
        scope.launch {
            cached("success") { synthSuccess() }
            cached("levelup") { synthLevelUp() }
            cached("fanfare") { synthFanfare() }
        }
    }

    /** Deux notes douces descendantes : son d'erreur non effrayant. */
    fun playError() {
        scope.launch {
            playTone(311.13, 400, 0.45f)
            delay(200)
            playTone(261.63, 500, 0.45f)
        }
    }

    /** Lance une séquence arbitraire de sons (utilisé par les véhicules). */
    fun sequence(block: suspend () -> Unit) {
        scope.launch { block() }
    }

    // ------------------------------------------------------------------
    // Sons arcade / fun (bruit blanc + enveloppes)
    // ------------------------------------------------------------------

    private fun synthNoiseBurst(durationMs: Int, decay: Double, lowpass: Double, seed: Int): ShortArray {
        val n = SAMPLE_RATE * durationMs / 1000
        val data = ShortArray(n)
        val rnd = java.util.Random(seed.toLong())
        var last = 0.0
        for (i in 0 until n) {
            val t = i.toDouble() / SAMPLE_RATE
            val white = rnd.nextDouble() * 2 - 1
            last += (white - last) * lowpass // filtre passe-bas simple
            val env = exp(-decay * t)
            val s = last * env
            data[i] = (s * 0.9 * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
        }
        return data
    }

    /** Pétard / explosion de jeu d'enfant : claquement bruité. */
    fun playFirecracker() {
        scope.launch {
            val pcm = cached("fc") { synthNoiseBurst(450, 11.0, 0.5, 7) }
            play(pcm, 450, 1f)
            delay(40)
            // petits crépitements
            repeat(3) {
                val p = cached("crk$it") { synthNoiseBurst(120, 30.0, 0.7, 11 + it) }
                play(p, 120, 0.6f)
                delay(70)
            }
        }
    }

    /** Alerte « il reste 5 secondes » : bips urgents aigus. */
    fun playAlert() {
        scope.launch {
            repeat(2) {
                playTone(1318.5, 140, 0.7f)
                delay(170)
            }
        }
    }

    /** Coup sec (taper sur l'icône d'accueil). */
    fun playHit() {
        val pcm = cached("hit") { synthNoiseBurst(110, 40.0, 0.35, 3) }
        play(pcm, 110, 1f)
        playTone(110.0, 90, 0.5f)
    }

    /** Arpège épique gaming pour l'étoile spéciale (efface tout + bonus). */
    fun playSuperStar() {
        scope.launch {
            for ((freq, ms) in listOf(
                523.25 to 55, 659.25 to 55, 783.99 to 55, 1046.5 to 55, 1318.5 to 55
            )) {
                playXylo(freq, ms + 350, 0.95f)
                delay(ms.toLong())
            }
            delay(60)
            playXylo(2093.0, 700, 1f)
            playSweep(350.0, 3200.0, 350, 0.55f)
            delay(250)
            for (f in listOf(1046.5, 1318.5, 1568.0, 2093.0)) {
                playXylo(f, 350, 0.9f)
                delay(70)
            }
        }
    }

    /** Jingle « nouveau record battu » pendant la partie. */
    fun playNewHighScore() {
        scope.launch {
            playXylo(1046.5, 200, 0.9f)
            delay(120)
            playXylo(1318.5, 200, 0.9f)
            delay(120)
            playXylo(1568.0, 350, 0.9f)
        }
    }

    // ------------------------------------------------------------------
    // Shmup (Crimson Sky) : tirs, explosions, alarmes
    // ------------------------------------------------------------------

    /** Tir du vaisseau : échantillon laser doux (CC0 Kenney), sinon repli synthé. */
    fun playShoot() {
        if (Sfx.play("shoot", 0.28f * shotVolume, 0.95f + Random.nextFloat() * 0.12f)) return
        val pcm = cached("sh_laser") { synthSweepPcm(1750.0, 1120.0, 42) }
        play(pcm, 42, 0.2f * shotVolume)
    }

    /** Explosion. [big] = boss / mini-boss (boom sourd + souffle qui traîne). */
    fun playExplosion(big: Boolean = false) {
        val ev = explosionVolume
        if (big) {
            // boss : on SUPERPOSE plusieurs samples (grave + crunch + débris) décalés
            // → un boom riche et cinématique au lieu d'un « pouf » unique.
            if (Sfx.play("explosion_big", 1f * ev, 0.72f)) {
                Sfx.play("rumble", 0.9f * ev, 0.85f)
                scope.launch { delay(70); Sfx.play("explosion2", 0.8f * ev, 0.9f) }
                scope.launch { delay(180); Sfx.play("debris", 0.6f * ev, 1.0f) }
                scope.launch { delay(300); Sfx.play("explosion", 0.5f * ev, 0.8f) }
                return
            }
        } else {
            if (Sfx.play("explosion", 0.55f * ev, 0.9f + Random.nextFloat() * 0.2f)) return
        }
        scope.launch {
            if (big) {
                play(synthBoom(120.0, 40.0, 260), 260, 1f * ev)          // boom grave
                play(synthNoiseBurst(650, 4.5, 0.42, Random.nextInt(99999)), 650, 0.85f * ev) // souffle
                repeat(5) {
                    delay(Random.nextLong(45, 120))
                    val d = Random.nextInt(80, 170)
                    play(synthNoiseBurst(d, 13.0, 0.45, Random.nextInt(99999)), d, 0.6f * ev)
                }
            } else {
                play(synthBoom(220.0, 90.0, 130), 130, 0.6f * ev)
                play(synthNoiseBurst(180, 15.0, 0.45, Random.nextInt(99999)), 180, 0.55f * ev)
            }
        }
    }

    /** Petit « tic » cristallin (comptage du récap de fin de stage). */
    fun playTick() = playXylo(1568.0, 55, 0.35f * pickupVolume)

    /** Impulsion sinus grave descendante (corps d'une explosion). */
    private fun synthBoom(startHz: Double, endHz: Double, durMs: Int): ShortArray {
        val n = SAMPLE_RATE * durMs / 1000
        val data = ShortArray(n)
        var phase = 0.0
        for (i in 0 until n) {
            val t = i.toDouble() / SAMPLE_RATE
            val f = endHz + (startHz - endHz) * exp(-16.0 * t)
            phase += 2 * PI * f / SAMPLE_RATE
            val s = kotlin.math.tanh(sin(phase) * 1.6) * exp(-9.0 * t)
            data[i] = (s * 0.9 * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
        }
        return data
    }

    /** Le vaisseau du joueur encaisse un coup. */
    fun playPlayerHit() {
        if (Sfx.play("hit", 0.85f, 0.9f + Random.nextFloat() * 0.14f)) return
        scope.launch {
            play(synthNoiseBurst(260, 11.0, 0.4, Random.nextInt(99999)), 260, 0.9f)
            playSweep(320.0, 80.0, 320, 0.7f)
        }
    }

    /** Envol du vaisseau (fin de niveau) : whoosh ascendant. */
    fun playWhoosh() {
        scope.launch {
            playSweep(300.0, 2600.0, 650, 0.5f)
            play(synthNoiseBurst(650, 4.0, 0.35, Random.nextInt(99999)), 650, 0.35f)
        }
    }

    /** Bombe / smash d'écran : gros boom sub + souffle montant. */
    fun playBomb() {
        if (Sfx.play("bomb", 1f, 0.85f)) return
        scope.launch {
            playSweep(140.0, 38.0, 520, 0.95f)
            play(synthNoiseBurst(520, 4.5, 0.5, Random.nextInt(99999)), 520, 0.85f)
            delay(40)
            playSweep(2000.0, 260.0, 340, 0.55f)
        }
    }

    /**
     * Alarme du bandeau DANGER (vrai boss) : trois gros coups de corne grave (quinte + octave, filtre qui
     * s'ouvre) avec un « ping » aigu sur chaque clignotement du bandeau (1,3 s). Son produit pour le jeu
     * (scripts/make_shmup_alarms.py) ; l'ancienne sirène en sinus ne sert plus que de secours si
     * l'échantillon n'est pas encore chargé.
     */
    fun playBossWarning() {
        if (Sfx.play("sh_danger", 0.72f)) return
        scope.launch {
            Sfx.play("rumble", 0.6f, 0.6f)
            repeat(4) {
                playSweep(520.0, 1040.0, 300, 0.5f)   // montée douce
                delay(300)
                playSweep(1040.0, 520.0, 300, 0.5f)   // descente
                delay(300)
            }
        }
    }

    /**
     * Alarme du bandeau WARNING (mini-boss) : cinq « stabs » de radar en quinte à vide avec un tintement de
     * cloche, un écho et une chute d'octave finale, moins pressants que le DANGER du boss (même fabrication,
     * même secours).
     */
    fun playCaution() {
        if (Sfx.play("sh_warning", 0.62f)) return
        scope.launch {
            repeat(3) {
                playSweep(680.0, 980.0, 230, 0.42f)
                delay(240)
            }
        }
    }

    /** Pièce ramassée. [tier] 0..3 (valeurs 1/5/10/100) → son différent. */
    fun playCoin(tier: Int) {
        when (tier) {
            0 -> playXylo(784.0, 120, 0.40f * pickupVolume)     // 1 : grave
            1 -> playXylo(1046.5, 120, 0.45f * pickupVolume)    // 5
            2 -> playXylo(1396.9, 130, 0.50f * pickupVolume)    // 10 : brillant
            else -> scope.launch {               // 100 : rare, petite fanfare cristalline
                for (f in listOf(1046.5, 1318.5, 1568.0, 2093.0)) { playXylo(f, 220, 0.6f * pickupVolume); delay(55) }
            }
        }
    }

    /** Clic d'interface (menus, sélection) : petit blip cristallin à deux notes. */
    fun playUi() {
        scope.launch {
            playXylo(880.0, 80, 0.5f)
            delay(38)
            playXylo(1318.5, 110, 0.5f)
        }
    }

    /** Bonus ramassé (arme améliorée, etc.). */
    fun playPowerUp() {
        if (Sfx.play("powerup", 0.7f * pickupVolume)) return
        scope.launch {
            for (f in listOf(523.25, 659.25, 783.99, 1046.5)) {
                playXylo(f, 200, 0.7f * pickupVolume)
                delay(52)
            }
        }
    }

    /** Déclenchement du mode « BREAK » (multiplicateur max) : éclat épique. */
    fun playBreak() = playSuperStar()

    /** Variante non cachée de [synthSweep] (les sons de tir doivent rester identiques). */
    private fun synthSweepPcm(fromHz: Double, toHz: Double, durationMs: Int): ShortArray =
        cached("sweepraw:$fromHz:$toHz:$durationMs") { synthSweep(fromHz, toHz, durationMs) }

    // ------------------------------------------------------------------
    // Vroum Vrouuuuuuum (jeu de voiture) : klaxons, écrasement, flaques, saut…
    // ------------------------------------------------------------------

    /** Klaxon propre à chaque véhicule (0..9 = ordre de la liste des bolides). */
    fun playHorn(variant: Int) {
        scope.launch {
            when (variant) {
                0 -> { playBuzzer(440.0, 160, 0.0, 0.5, 0.6f); delay(150); playBuzzer(554.0, 220, 0.0, 0.5, 0.6f) }   // voiture : pouet-pouet
                1 -> { playBuzzer(110.0, 420, 6.0, 0.8, 0.8f); playBuzzer(165.0, 420, 6.0, 0.6, 0.5f) }              // monster truck : grondement
                2 -> { repeat(2) { playSweep(620.0, 980.0, 260, 0.5f); delay(260); playSweep(980.0, 620.0, 260, 0.5f); delay(260) } } // pompiers : sirène
                3 -> { playBuzzer(180.0, 120, 0.0, 0.9, 0.5f); delay(90); playSweep(200.0, 900.0, 380, 0.55f) }      // moto : coup de gaz
                4 -> { play(synthBoom(90.0, 45.0, 380), 380, 0.9f); playBuzzer(98.0, 380, 0.0, 0.7, 0.6f) }          // char : corne grave
                5 -> { play(cached("roar1") { synthNoiseBurst(520, 5.0, 0.25, 41) }, 520, 0.8f); playSweep(260.0, 90.0, 520, 0.7f) } // dragon : rugissement
                6 -> { playSweep(700.0, 1400.0, 180, 0.45f); delay(160); playSweep(1400.0, 800.0, 260, 0.45f); delay(120)
                       for (f in listOf(1568.0, 2093.0, 2637.0)) { playXylo(f, 140, 0.4f); delay(45) } }             // licorne : hennissement + paillettes
                7 -> { play(cached("roar2") { synthNoiseBurst(650, 4.0, 0.18, 43) }, 650, 0.9f); playSweep(180.0, 60.0, 650, 0.8f) } // t-rex : gros rugissement
                8 -> { playSweep(220.0, 2400.0, 520, 0.5f); play(cached("rk") { synthNoiseBurst(520, 5.0, 0.4, 47) }, 520, 0.35f) } // fusée : whoosh
                else -> { playBuzzer(130.0, 150, 0.0, 0.8, 0.6f); delay(210); playBuzzer(130.0, 150, 0.0, 0.8, 0.6f) } // tracteur : pan-pan
            }
        }
    }

    /** Coup contre un véhicule ennemi : « bonk » de tôle, puis le coup de klaxon de celui qu'on a touché. */
    fun playBump() {
        if (Sfx.play("vv_bump", 0.9f, 0.9f + Random.nextFloat() * 0.2f)) {
            scope.launch { delay(90); Sfx.play("vv_horn", 0.6f, 0.8f) }
            return
        }
        scope.launch {
            play(cached("bump") { synthNoiseBurst(140, 30.0, 0.35, 51) }, 140, 0.7f)
            playBuzzer(330.0, 260, 0.0, 0.6, 0.55f)
        }
    }

    /** Véhicule écrasé en mode géant : craquement qui s'aplatit, puis un cognement sourd. */
    fun playCrush() {
        if (Sfx.play("vv_crush", 1f, 0.85f + Random.nextFloat() * 0.2f)) {
            scope.launch { delay(60); Sfx.play("vv_thud", 0.6f, 0.9f) }
            return
        }
        scope.launch {
            play(cached("crush") { synthNoiseBurst(220, 14.0, 0.5, 53) }, 220, 0.8f)
            playSweep(520.0, 140.0, 240, 0.6f)
        }
    }

    /** Flaque : « plouf », gerbe et gouttelettes. */
    fun playSplash() {
        if (Sfx.play("vv_splash", 0.9f, 0.95f + Random.nextFloat() * 0.1f)) return
        scope.launch {
            play(cached("splash") { synthNoiseBurst(260, 12.0, 0.8, 57) }, 260, 0.6f)
            delay(60); playBubblePop()
        }
    }

    fun playJump() { if (!Sfx.play("vv_jump", 0.7f, 0.96f + Random.nextFloat() * 0.1f)) playSweep(320.0, 980.0, 160, 0.5f) }
    fun playLand() { if (!Sfx.play("vv_land", 0.8f, 0.94f + Random.nextFloat() * 0.12f)) play(cached("land") { synthNoiseBurst(90, 45.0, 0.3, 59) }, 90, 0.6f) }
    fun playLaneTick() { if (!Sfx.play("vv_lane", 0.5f, 1f)) playSweep(500.0, 700.0, 60, 0.25f) }
    /** Glands / champignons / baies : petits sons de confirmation (Kenney). [rate] : hauteur, qui monte quand on en enchaîne. */
    fun playPick(tier: Int, rate: Float = 1f) { if (!Sfx.play("vv_pick${tier.coerceIn(1, 3)}", 0.7f, rate)) playCoin(tier - 1) }
    fun playStarPick() { if (!Sfx.play("vv_star", 0.9f, 1f)) playSuperStar() }
    // ---- Menus de Vroum (jamais pendant la course) : un son par rôle, calés à -20 LUFS, donc joués à plein volume.
    /** Écran titre « Touche pour jouer ». */
    fun playVvUiStart() { if (!Sfx.play("vv_ui_start", 1f, 1f)) playUi() }
    private var vvSelectAt = 0L
    /** Sélection : carte de mode, bolide, circuit, coupe, couleur. Un carrousel qui saute plusieurs pages d'un coup
     *  fait tourner le cliquet (un cran par page), sans empiler plus d'un cran toutes les 45 ms. */
    fun playVvUiSelect() {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - vvSelectAt < 45L) return
        vvSelectAt = now
        if (!Sfx.play("vv_ui_select", 1f, 1f)) playUi()
    }
    /** Interrupteur : 1 / 2 joueurs, difficulté, variantes (miroir, turbo, contre-la-montre). */
    fun playVvUiToggle() { if (!Sfx.play("vv_ui_toggle", 1f, 1f)) playUi() }
    /** Valider : SUIVANT, GO, rejouer, acheter. */
    fun playVvUiConfirm() { if (!Sfx.play("vv_ui_confirm", 1f, 1f)) playUi() }
    /** Retour (bouton à l'écran, retour du téléphone, fermeture du volet des couleurs). */
    fun playVvUiBack() { if (!Sfx.play("vv_ui_back", 1f, 1f)) playUi() }
    /** Verrouillé / refusé : carte verrouillée, bouton éteint, pièces qui manquent. */
    fun playVvUiLocked() { if (!Sfx.play("vv_ui_locked", 1f, 1f)) playXylo(440.0, 120, 0.6f) }
    /** Klaxon générique réel (voiture) — repli quand le véhicule n'a pas de son propre. */
    fun playRealHorn(rate: Float = 1f): Boolean = Sfx.play("vv_horn", 0.9f, rate)
    // Jingles Kenney et sons OpenGameArt (CC0) : pièce, étoile, tir, fanfares ; le reste vient de scripts/make_vroum_sfx.py
    fun playRoar(): Boolean = Sfx.play("vv_roar", 1f, 0.9f + Random.nextFloat() * 0.2f)
    fun playBoom() { if (!Sfx.play("vv_boom", 1f, 0.95f + Random.nextFloat() * 0.1f)) playExplosion(true) }
    fun playShot() { if (!Sfx.play("vv_shot", 0.5f, 1.1f + Random.nextFloat() * 0.3f)) playShoot() }
    fun playVvCoin() { if (!Sfx.play("vv_coin2", 0.8f, 1f)) playCoin(2) }
    fun playVvSuccess() { if (!Sfx.play("vv_success", 0.9f, 1f)) playPowerUp() }
    /** Bip du décompte 3-2-1 : la même note trois fois, le GO la reprend une octave au-dessus. */
    fun playVvCount() { if (!Sfx.play("vv_count", 0.9f, 1f)) playXylo(659.26, 160, 0.6f) }
    fun playVvGo() { if (!Sfx.play("vv_go", 1f, 1f)) playFanfare() }
    fun playVvFanfare() { if (!Sfx.play("vv_fanfare", 1f, 1f)) playFanfare() }
    fun playVvVictory() { if (!Sfx.play("vv_victory", 1f, 1f)) playVictory() }
    fun playVvYahoo() { if (!Sfx.play("vv_yahoo", 1f, 1f)) playMagic() }
    fun playVvGameOver() { if (!Sfx.play("vv_gameover", 1f, 1f)) playError() }
    fun playVvTick(pitch: Float = 1f) { if (!Sfx.play("vv_tick", 0.8f, pitch)) playXylo(880.0 * pitch, 120, 0.6f) }
    fun playStall() { if (!Sfx.play("vv_stall", 0.9f, 1f)) playSputter() }
    /** Ronronnement moteur en boucle ; renvoie l'id de flux à ajuster avec [Sfx.setStreamRate] (voir [engineRate]). */
    fun startEngine(): Int = Sfx.loop("vv_engine", 0.30f, 1f)

    /**
     * Hauteur de la boucle moteur selon la vitesse (m/s) : 1,0 à l'allure lente du mode facile, ~1,75 à fond, et la
     * dernière marche (jusqu'à 2,0, le plafond du SoundPool) reste pour le turbo et le boost — avant, tout était déjà
     * en butée à 2,0 dès 43 m/s et le boost ne s'entendait plus.
     */
    fun engineRate(mps: Float, turbo: Boolean, boosting: Boolean): Float =
        (0.62f + mps / 40f + (if (turbo) 0.10f else 0f) + (if (boosting) 0.25f else 0f)).coerceIn(0.6f, 2f)

    /** Plus d'essence : le moteur toussote et s'éteint. */
    fun playSputter() {
        scope.launch {
            for (i in 0 until 4) {
                playBuzzer(150.0 - i * 22.0, 120, 0.0, 0.9, 0.55f)
                delay(230L + i * 70L)
            }
            playSweep(160.0, 50.0, 500, 0.4f)
        }
    }

    /** Flèche turbo : accélération. */
    fun playTurbo() {
        if (Sfx.play("vv_turbo", 0.9f, 1f)) return
        scope.launch {
            playSweep(200.0, 1600.0, 420, 0.55f)
            play(cached("turbo") { synthNoiseBurst(420, 6.0, 0.4, 61) }, 420, 0.4f)
        }
    }

    /** Bidon d'essence : glouglou qui remplit puis deux tintements (l'échantillon contient tout le geste). */
    fun playFuel() {
        if (Sfx.play("vv_fuel", 0.9f, 1f)) return
        scope.launch {
            for (i in 0 until 3) { playSweep(300.0 + i * 90.0, 620.0 + i * 90.0, 110, 0.5f); delay(120) }
            playXylo(1318.5, 200, 0.5f)
        }
    }

    // ------------------------------------------------------------------
    // Guitare (synthèse Karplus-Strong : corde pincée)
    // ------------------------------------------------------------------

    /** Accordage standard d'une guitare (mi-la-ré-sol-si-mi), grave -> aigu. */
    val GUITAR_STRINGS = listOf(82.41, 110.0, 146.83, 196.0, 246.94, 329.63)

    /**
     * Corde pincée (Karplus-Strong) paramétrée par un [GuitarTimbre] :
     * - damping : longueur du sustain (proche de 1 = long)
     * - brightenPasses : lissages initiaux (plus = plus doux/feutré)
     * - distortion : saturation de sortie (1 = clean, >1 = crunch/métal)
     */
    private fun synthGuitar(freq: Double, durationMs: Int, timbre: GuitarTimbre): ShortArray {
        val n = SAMPLE_RATE * durationMs / 1000
        // La boucle ci-dessous sonne à SAMPLE_RATE / (p - 0,5) avec p ENTIER (le filtre moyenneur
        // retire un demi-échantillon à la période). Avec p = partie entière, la note était trop
        // haute : +17 cents au Mi4, +40 cents vers 1500 Hz, plus d'un demi-ton tout en haut du
        // manche. On prend p au plus près, puis on relit la sortie au pas « ratio » (≈ 1) pour
        // tomber pile sur [freq].
        val p = (SAMPLE_RATE / freq + 0.5).roundToInt().coerceAtLeast(2)
        val ratio = freq * (p - 0.5) / SAMPLE_RATE
        val rawLen = (n * ratio).toInt() + 2
        val raw = DoubleArray(rawLen)
        val buf = DoubleArray(p) { Random.nextDouble(-1.0, 1.0) }
        var idx = 0
        repeat(timbre.brightenPasses) {
            for (k in 0 until p) buf[k] = (buf[k] + buf[(k + 1) % p]) * 0.5
        }
        val dist = timbre.distortion
        val norm = if (dist > 1.0) kotlin.math.tanh(dist) else 1.0
        for (i in 0 until rawLen) {
            val cur = buf[idx]
            var s = cur
            if (dist > 1.0) s = kotlin.math.tanh(s * dist) / norm
            raw[i] = s
            val nextIdx = (idx + 1) % p
            buf[idx] = (cur + buf[nextIdx]) * 0.5 * timbre.damping
            idx = nextIdx
        }
        val out = ShortArray(n)
        for (i in 0 until n) {
            val pos = i * ratio
            val i0 = pos.toInt()
            val s = raw[i0] + (raw[i0 + 1] - raw[i0]) * (pos - i0)   // interpolation linéaire
            out[i] = (s * 0.5 * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    fun playGuitar(
        freq: Double,
        timbre: GuitarTimbre = GuitarTimbre.FOLK,
        durationMs: Int = 1300,
        volume: Float = 1f
    ) {
        if (muted || appPaused) return
        val key = "g:$freq:$durationMs:${timbre.id}"
        val ready = pcmCache[key]
        if (ready != null && !timbre.echo) {
            play(ready, durationMs, volume)
            return
        }
        val gen = stopGeneration
        scope.launch {
            // première synthèse de la note hors du thread appelant, puis écho éventuel
            val pcm = ready ?: cached(key) { synthGuitar(freq, durationMs, timbre) }
            play(pcm, durationMs, volume)
            if (timbre.echo) {
                delay(190); if (gen == stopGeneration) play(pcm, durationMs, volume * 0.5f)
                delay(190); if (gen == stopGeneration) play(pcm, durationMs, volume * 0.28f)
            }
        }
    }

    /** Strum de guitare : joue les fréquences en séquence rapide (grave→aigu ou inverse). */
    fun playStrum(freqs: List<Double>, timbre: GuitarTimbre, goingDown: Boolean = true) {
        val gen = stopGeneration
        scope.launch {
            val ordered = if (goingDown) freqs else freqs.reversed()
            for (freq in ordered) {
                if (gen != stopGeneration) break
                playGuitar(freq, timbre, 1200)
                delay(28)
            }
        }
    }

    // ------------------------------------------------------------------
    // Batterie 808/909 synthétisée pour les MPC
    // ------------------------------------------------------------------

    /** Kick 808 : sinus avec enveloppe de hauteur descendante + click d'attaque. */
    private fun synthKick(durMs: Int, startHz: Double, endHz: Double, decay: Double): ShortArray {
        val n = SAMPLE_RATE * durMs / 1000
        val data = ShortArray(n)
        var phase = 0.0
        for (i in 0 until n) {
            val t = i.toDouble() / SAMPLE_RATE
            val f = endHz + (startHz - endHz) * exp(-40.0 * t)
            phase += 2 * PI * f / SAMPLE_RATE
            var s = sin(phase) * exp(-decay * t)
            if (t < 0.006) s += sin(2 * PI * 1100 * t) * (1.0 - t / 0.006) * 0.5 // click
            data[i] = (s * 0.95 * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
        }
        return data
    }

    /** Bruit filtré + décroissance (charley, snare, cymbales). highpass : brillance. */
    private fun synthNoise(durMs: Int, decay: Double, highpass: Boolean, seed: Int): ShortArray {
        val n = SAMPLE_RATE * durMs / 1000
        val data = ShortArray(n)
        val rnd = java.util.Random(seed.toLong())
        var lp = 0.0
        for (i in 0 until n) {
            val t = i.toDouble() / SAMPLE_RATE
            val white = rnd.nextDouble() * 2 - 1
            lp += (white - lp) * 0.45
            val v = if (highpass) white - lp else lp
            data[i] = (v * exp(-decay * t) * 0.9 * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
        }
        return data
    }

    /** Snare 909 : corps tonal + souffle brillant. */
    private fun synthSnare(): ShortArray {
        val durMs = 200
        val n = SAMPLE_RATE * durMs / 1000
        val data = ShortArray(n)
        val rnd = java.util.Random(77)
        var lp = 0.0
        for (i in 0 until n) {
            val t = i.toDouble() / SAMPLE_RATE
            val tone = (sin(2 * PI * 175 * t) + 0.5 * sin(2 * PI * 330 * t)) * exp(-24.0 * t)
            val white = rnd.nextDouble() * 2 - 1
            lp += (white - lp) * 0.5
            val noise = (white - lp) * exp(-16.0 * t)
            val s = tone * 0.5 + noise * 0.7
            data[i] = (s * 0.85 * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
        }
        return data
    }

    /** Clap : 3 rebonds rapides + traîne diffuse. */
    private fun synthClap(): ShortArray {
        val durMs = 320
        val n = SAMPLE_RATE * durMs / 1000
        val data = ShortArray(n)
        val rnd = java.util.Random(91)
        var lp = 0.0
        for (i in 0 until n) {
            val t = i.toDouble() / SAMPLE_RATE
            val white = rnd.nextDouble() * 2 - 1
            lp += (white - lp) * 0.5
            val hp = white - lp
            // enveloppe : 3 impulsions puis traîne
            val env = when {
                t < 0.01 -> 1.0
                t < 0.02 -> if ((t - 0.01) < 0.004) 1.0 else 0.3
                t < 0.035 -> if ((t - 0.02) < 0.004) 1.0 else 0.3
                else -> exp(-22.0 * (t - 0.035))
            }
            data[i] = (hp * env * 0.8 * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
        }
        return data
    }

    /** Cowbell 808 : deux carrés métalliques. */
    private fun synthCowbell(): ShortArray {
        val durMs = 220
        val n = SAMPLE_RATE * durMs / 1000
        val data = ShortArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / SAMPLE_RATE
            fun sq(f: Double) = if (sin(2 * PI * f * t) >= 0) 1.0 else -1.0
            val s = (sq(540.0) * 0.5 + sq(845.0) * 0.5) * exp(-10.0 * t)
            data[i] = (s * 0.55 * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
        }
        return data
    }

    fun playDrum(kind: DrumKind) {
        when (kind) {
            DrumKind.KICK -> play(cached("d_kick") { synthKick(500, 115.0, 48.0, 6.0) }, 500, 1f)
            DrumKind.BASS -> play(cached("d_808") { synthKick(700, 90.0, 42.0, 3.2) }, 700, 1f) // 808 sub long
            DrumKind.SNARE -> play(cached("d_snare") { synthSnare() }, 200, 0.9f)
            DrumKind.RIM -> play(cached("d_rim") { synthNoise(45, 70.0, true, 31) }, 45, 0.8f)
            DrumKind.HAT -> play(cached("d_hat") { synthNoise(55, 55.0, true, 9) }, 55, 0.55f)
            DrumKind.OPENHAT -> play(cached("d_ohat") { synthNoise(320, 9.0, true, 13) }, 320, 0.5f)
            DrumKind.CLAP -> play(cached("d_clap") { synthClap() }, 320, 0.85f)
            DrumKind.TOM -> play(cached("d_tom") { synthKick(300, 180.0, 95.0, 9.0) }, 300, 0.85f)
            DrumKind.COWBELL -> play(cached("d_cow") { synthCowbell() }, 220, 0.6f)
            DrumKind.RIDE -> play(cached("d_ride") { synthNoise(500, 5.0, true, 41) }, 500, 0.4f)
            DrumKind.CRASH -> play(cached("d_crash") { synthNoise(800, 3.2, true, 43) }, 800, 0.5f)
            DrumKind.ZAP -> playSweep(1400.0, 200.0, 160, 0.7f)
            DrumKind.STAB -> { playTone(261.63, 220, 0.5f); playTone(311.13, 220, 0.5f); playTone(392.0, 220, 0.5f) }
            DrumKind.SWEEP -> playSweep(200.0, 2000.0, 420, 0.5f)
            DrumKind.LASER -> playSweep(2200.0, 300.0, 200, 0.6f)
            DrumKind.BLIP -> playXylo(880.0, 160, 0.7f)
            DrumKind.SHAKER -> play(cached("d_shaker") { synthNoiseBurst(70, 32.0, 0.55, 71) }, 70, 0.45f)
            DrumKind.WOODBLOCK -> play(
                cached("d_woodblock") {
                    val n = SAMPLE_RATE * 55 / 1000
                    ShortArray(n) { i ->
                        val t = i.toDouble() / SAMPLE_RATE
                        (sin(2 * PI * 2050 * t) * exp(-85.0 * t) * 0.8 * Short.MAX_VALUE)
                            .toInt().coerceIn(-32767, 32767).toShort()
                    }
                }, 55, 0.85f
            )
            DrumKind.CLAVES -> {
                playXylo(2090.0, 60, 0.8f)
                scope.launch { delay(18); playXylo(2350.0, 45, 0.5f) }
            }
            DrumKind.VINYL -> scope.launch {
                playSweep(700.0, 1500.0, 55, 0.75f)
                delay(28)
                playSweep(1500.0, 200.0, 110, 0.55f)
            }
        }
    }
}

/**
 * Sons synthétisés gardés en mémoire, [maxSamples] échantillons au plus : les moins récemment joués s'en vont.
 * Sans plafond, chaque hauteur tirée au hasard (glace de la fronde, « plop » zen…) restait là pour toujours.
 */
internal class PcmCache(private val maxSamples: Int) {
    private val sounds = LinkedHashMap<String, ShortArray>(64, 0.75f, true)
    private var held = 0

    @Synchronized operator fun get(key: String): ShortArray? = sounds[key]

    /** [builder] tourne hors du verrou : une synthèse longue ne retient pas les autres sons. */
    fun getOrPut(key: String, builder: () -> ShortArray): ShortArray = get(key) ?: put(key, builder())

    @Synchronized private fun put(key: String, pcm: ShortArray): ShortArray {
        sounds[key]?.let { return it }
        sounds[key] = pcm; held += pcm.size
        val old = sounds.entries.iterator()
        while (held > maxSamples && sounds.size > 1) { held -= old.next().value.size; old.remove() }
        return pcm
    }

    val samples: Int @Synchronized get() = held
}

enum class DrumKind {
    KICK, SNARE, HAT, OPENHAT, CLAP, TOM, RIM, COWBELL, ZAP, STAB, BASS, SWEEP, LASER, BLIP, RIDE, CRASH,
    SHAKER, WOODBLOCK, CLAVES, VINYL
}

/** Timbre de guitare (preset de synthèse). */
data class GuitarTimbre(
    val id: String,
    val damping: Double,
    val brightenPasses: Int,
    val distortion: Double,
    val echo: Boolean
) {
    companion object {
        val FOLK = GuitarTimbre("folk", 0.997, 2, 1.0, false)
        val POP = GuitarTimbre("pop", 0.996, 1, 1.0, false)
        val BLUES = GuitarTimbre("blues", 0.9965, 2, 1.8, false)
        val ROCK = GuitarTimbre("rock", 0.995, 1, 3.0, false)
        val METAL = GuitarTimbre("metal", 0.991, 0, 4.5, false)
        val PSYCHE = GuitarTimbre("psyche", 0.997, 1, 1.8, true)
        val UKULELE = GuitarTimbre("ukulele", 0.9935, 3, 1.0, false)
        val BASS = GuitarTimbre("bass", 0.9985, 3, 1.2, false)
    }
}
