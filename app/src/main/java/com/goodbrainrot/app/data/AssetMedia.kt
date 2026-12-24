package com.goodbrainrot.app.data

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.goodbrainrot.app.audio.Tts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val IMAGE_EXTENSIONS = listOf("webp", "jpg", "jpeg", "png")
private val SOUND_EXTENSIONS = listOf("ogg", "mp3", "wav", "m4a")

/** Charge l'image d'un animal depuis assets/animals/, ou null (→ fallback emoji). */
fun loadAnimalImage(context: Context, key: String): ImageBitmap? =
    loadAssetImage(context, "animals", key)

/** Photo du bébé animal (jeu « Maman et bébé ») depuis assets/babies/. */
fun loadBabyImage(context: Context, key: String): ImageBitmap? =
    loadAssetImage(context, "babies", key)

/** Image de contenu générique (animaux/véhicules/dinos) depuis assets/<folder>/. */
fun loadContentImage(context: Context, folder: String, key: String): ImageBitmap? =
    loadAssetImage(context, folder, key)

private val folderListing = HashMap<String, List<String>>()

/**
 * Fichiers image d'une clé : `<key>.<ext>` plus d'éventuelles variantes `<key>__2.<ext>`, `<key>__3.<ext>`…
 * (plusieurs photos d'un même mot, tirées au hasard à chaque affichage).
 */
private fun imageVariants(context: Context, folder: String, key: String): List<String> {
    val files = synchronized(folderListing) {
        folderListing.getOrPut(folder) {
            try { (context.assets.list(folder) ?: emptyArray()).toList() } catch (_: Exception) { emptyList() }
        }
    }
    return files.filter { f ->
        val base = f.substringBeforeLast('.')
        f.substringAfterLast('.').lowercase() in IMAGE_EXTENSIONS && (base == key || base.startsWith("${key}__"))
    }
}

private fun loadAssetImage(context: Context, folder: String, key: String): ImageBitmap? {
    for (f in imageVariants(context, folder, key).shuffled()) {
        try {
            context.assets.open("$folder/$f").use { input ->
                BitmapFactory.decodeStream(input)?.let { return it.asImageBitmap() }
            }
        } catch (_: Exception) {
        }
    }
    return null
}

@Volatile private var recorded: Set<String>? = null

/** Liste des clés d'animaux qui ont un vrai enregistrement (lisible, non vide) dans les assets ; les fichiers ne sont ouverts qu'une fois. */
fun animalsWithSound(context: Context): Set<String> = recorded ?: try {
    (context.assets.list("sounds") ?: emptyArray())
        .filter { it.substringAfterLast('.', "").lowercase() in SOUND_EXTENSIONS }
        .filter { f -> try { context.assets.openFd("sounds/$f").use { it.length > 2_000 } } catch (_: Exception) { false } }
        .map { it.substringBeforeLast('.') }
        .toSet().also { recorded = it }
} catch (_: Exception) {
    emptySet()
}

/**
 * Joue l'enregistrement de l'animal depuis assets/sounds/ ; si absent,
 * fallback : la synthèse vocale dit le nom de l'animal.
 */
object AnimalSoundPlayer {
    private const val MAX_DURATION_MS = 6000L
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var current: MediaPlayer? = null
    private var stopJob: Job? = null

    /**
     * [speakIfMissing] = false dans le quiz des sons : dire le nom donnerait la réponse.
     * [onDone] est appelé quand le cri est terminé (pas s'il est interrompu par un autre) ;
     * le nom, s'il est demandé, n'est prononcé qu'à ce moment-là.
     */
    fun play(
        context: Context,
        animal: Animal,
        sayNameAfter: Boolean,
        speakIfMissing: Boolean = true,
        onDone: (() -> Unit)? = null
    ) {
        stop()
        Tts.stop() // le nom de l'animal précédent ne doit pas parler par-dessus ce cri
        val name = context.getString(animal.nameRes)
        if (com.goodbrainrot.app.audio.SoundEngine.appPaused) { onDone?.invoke(); return }
        for (ext in SOUND_EXTENSIONS) {
            try {
                val afd = context.assets.openFd("sounds/${animal.key}.$ext")
                val mp = MediaPlayer()
                mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                afd.close()
                val finish = { say: Boolean ->
                    if (current === mp) {
                        stop()
                        if (say) Tts.speak(name)
                        onDone?.invoke()
                    }
                }
                mp.setOnCompletionListener { finish(sayNameAfter) }
                mp.setOnErrorListener { _, _, _ -> finish(speakIfMissing); true }
                mp.prepare()
                mp.start()
                current = mp
                stopJob = scope.launch {
                    delay(MAX_DURATION_MS)
                    finish(sayNameAfter)
                }
                return
            } catch (_: Exception) {
            }
        }
        if (speakIfMissing) Tts.speak(name)
        onDone?.invoke()
    }

    /** Un cri est-il en train de se jouer ? */
    val isPlaying: Boolean get() = current != null

    fun stop() {
        stopJob?.cancel()
        stopJob = null
        val mp = current ?: return
        current = null
        try { mp.stop() } catch (_: Exception) { }
        try { mp.release() } catch (_: Exception) { }
    }
}
