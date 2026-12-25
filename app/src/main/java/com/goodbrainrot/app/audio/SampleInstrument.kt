package com.goodbrainrot.app.audio

import android.content.Context
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow

/**
 * Échantillons dont le nom de fichier ne correspond pas à la note réellement jouée
 * ("dossier/midi du nom" → midi réel, mesuré). nylon/74.ogg sonne un Ré#5 (75) et non
 * un Ré5 : sans cette correction, la corde aiguë du ukulélé jouait un demi-ton trop haut.
 */
private val PITCH_FIX = mapOf("nylon/74" to 75)

/** Fréquence réelle du fichier [named] (sa note MIDI) de l'instrument [folder]. */
internal fun instrumentFrequency(folder: String, named: Int): Double =
    440.0 * 2.0.pow(((PITCH_FIX["$folder/$named"] ?: named) - 69) / 12.0)

/**
 * Instrument joué à partir d'échantillons accordés (piano/guitare/xylophone).
 * Les fichiers d'assets sont nommés par leur note MIDI : assets/instruments/<inst>/<midi>.(mp3|ogg|wav).
 * Pour jouer une fréquence quelconque, on prend l'échantillon le plus proche et on
 * ajuste la hauteur (rate de SoundPool, ±1 octave max).
 *
 * Optionnel : si aucun échantillon n'est présent, [play] renvoie false et
 * l'appelant se rabat sur la synthèse ([SoundEngine]).
 */
class SampleInstrument(private val folder: String) {
    private data class Sample(val midi: Int, val freq: Double, val soundId: Int)

    // Liste publiée d'un bloc à la fin de preload (qui peut tourner hors du thread principal).
    @Volatile private var samples: List<Sample> = emptyList()
    @Volatile private var scanned = false
    private val exts = listOf("ogg", "mp3", "wav", "m4a", "flac")

    private fun midiToFreq(m: Int) = 440.0 * 2.0.pow((m - 69) / 12.0)

    /** Peut être appelé hors du thread principal (liste des assets + ouverture des fichiers). */
    @Synchronized
    fun preload(context: Context): Int {
        if (scanned) return samples.size
        val files = try {
            context.assets.list("instruments/$folder") ?: emptyArray()
        } catch (_: Exception) { emptyArray() }
        val found = ArrayList<Sample>()
        for (f in files) {
            val name = f.substringBeforeLast('.')
            val ext = f.substringAfterLast('.', "")
            val named = name.toIntOrNull() ?: continue
            if (ext.lowercase() !in exts) continue
            val id = SamplePool.load(context, "instruments/$folder/$f")
            val midi = PITCH_FIX["$folder/$named"] ?: named
            if (id >= 0) found.add(Sample(midi, midiToFreq(midi), id))
        }
        found.sortBy { it.midi }
        samples = found
        scanned = true
        return found.size
    }

    val isAvailable: Boolean get() = samples.isNotEmpty()

    /**
     * Vrai quand [preload] est passé et que tous les échantillons ont fini de se décoder
     * (ou qu'il n'y en a aucun) : la première note aura déjà son timbre définitif.
     */
    val isReady: Boolean get() = scanned && samples.all { SamplePool.isSettled(it.soundId) }

    /** Joue la fréquence [freq] ; renvoie false si indisponible (→ repli synthèse). */
    fun play(freq: Double, volume: Float = 1f): Boolean {
        val all = samples
        if (all.isEmpty() || freq <= 0.0) return false
        // échantillon déjà chargé le plus proche EN DEMI-TONS (écart logarithmique) :
        // l'écart en Hz favorisait à tort l'échantillon du dessous, décalé de plus loin
        val s = all.filter { SamplePool.isLoaded(it.soundId) }
            .minByOrNull { abs(ln(it.freq / freq)) } ?: return false
        val rate = (freq / s.freq).toFloat()
        // SoundPool couvre ±1 octave : on l'utilise en entier plutôt que de changer de
        // timbre en plein manche ; au-delà seulement → repli synthèse (petite marge d'arrondi)
        if (rate > 2.005f || rate < 0.4985f) return false
        return SamplePool.play(s.soundId, rate, volume)
    }
}

/** Registre partagé des instruments à échantillons (chargés une seule fois). */
object Instruments {
    val piano = SampleInstrument("piano")
    val xylophone = SampleInstrument("xylophone")
    private val sets = java.util.concurrent.ConcurrentHashMap<String, SampleInstrument>()      // (l'écran, le quiz et leurs chargements y puisent de plusieurs fils)

    /** Set de guitare/basse (acoustic, electric, nylon, bass). */
    fun guitarSet(set: String): SampleInstrument =
        sets.getOrPut(set) { SampleInstrument(set) }
}
