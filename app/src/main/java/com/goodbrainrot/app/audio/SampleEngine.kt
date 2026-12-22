package com.goodbrainrot.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import java.util.concurrent.ConcurrentHashMap

/**
 * SoundPool **unique et partagé** par tous les samples (kits MPC, instruments).
 * Avant, chaque instrument créait son propre SoundPool : en changeant de guitare
 * on en empilait plusieurs et les ressources audio finissaient par s'épuiser
 * (les notes ne sortaient plus). Un seul pool de 32 voix règle ça.
 */
object SamplePool {
    /**
     * Plafond de voix simultanées : au-delà, la plus ancienne est coupée. Les notes
     * de guitare durent 5 à 18 s ; sans plafond elles s'empilent et saturent le mixeur.
     */
    private const val MAX_VOICES = 24

    @Volatile private var pool: SoundPool? = null
    // Remplis depuis le thread de rappel du SoundPool, lus depuis l'UI → ensembles concurrents.
    private val loaded: MutableSet<Int> = ConcurrentHashMap.newKeySet<Int>()
    private val failed: MutableSet<Int> = ConcurrentHashMap.newKeySet<Int>()
    // Flux lancés, du plus ancien au plus récent (pour le plafond de voix et stopAll).
    private val voices = java.util.ArrayDeque<Int>()

    @Synchronized
    private fun get(): SoundPool {
        pool?.let { return it }
        val p = SoundPool.Builder()
            .setMaxStreams(32)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .build()
        p.setOnLoadCompleteListener { _, id, status -> if (status == 0) loaded.add(id) else failed.add(id) }
        pool = p
        return p
    }

    fun isLoaded(id: Int): Boolean = id in loaded

    /** Vrai quand le décodage de [id] est terminé (réussi ou raté) : plus rien à attendre. */
    fun isSettled(id: Int): Boolean = id < 0 || id in loaded || id in failed

    /** Charge un asset audio, renvoie son soundId (ou -1 en cas d'échec). */
    fun load(context: Context, assetPath: String): Int = try {
        val afd = context.assets.openFd(assetPath)
        val id = get().load(afd, 1)
        afd.close()
        id
    } catch (_: Exception) {
        -1
    }

    /** Joue un sample. Renvoie false si non chargé ou si aucune voix dispo. */
    fun play(id: Int, rate: Float = 1f, volume: Float = 1f): Boolean {
        if (id < 0 || id !in loaded || SoundEngine.appPaused) return false
        val p = pool ?: return false
        val stream = p.play(id, volume, volume, 1, 0, rate.coerceIn(0.5f, 2.0f))
        if (stream == 0) return false
        synchronized(voices) {
            voices.addLast(stream)
            // plafond : on coupe les voix les plus anciennes (sans effet si elles sont déjà finies)
            while (voices.size > MAX_VOICES) {
                val oldest = voices.pollFirst() ?: break
                try { p.stop(oldest) } catch (_: Exception) {}
            }
        }
        return true
    }

    /** Coupe toutes les voix d'échantillons en cours (sortie d'écran, app en arrière-plan). */
    fun stopAll() {
        val p = pool ?: return
        synchronized(voices) {
            for (stream in voices) {
                try { p.stop(stream) } catch (_: Exception) {}
            }
            voices.clear()
        }
    }
}

/**
 * Joue de courts samples (kits MPC) depuis assets/kits/<kit>/<name>.*.
 * Si un sample manque ou n'est pas (encore) prêt, [play] renvoie false →
 * l'appelant se rabat sur la synthèse.
 */
object SampleEngine {
    private val ids = ConcurrentHashMap<String, Int>()      // "folder/name" -> soundId
    private val scanned = HashSet<String>()
    private val exts = listOf("ogg", "wav", "mp3", "m4a", "flac")

    /** Peut être appelé hors du thread principal (liste des assets + ouverture des fichiers). */
    @Synchronized
    fun preload(context: Context, folder: String): Int {
        if (folder in scanned) return ids.keys.count { it.startsWith("$folder/") }
        scanned.add(folder)
        val files = try { context.assets.list(folder) ?: emptyArray() } catch (_: Exception) { emptyArray() }
        var count = 0
        // Un seul fichier par nom, dans l'ordre de préférence de [exts] : un vieux kick.wav resté
        // dans une copie de travail ne doit pas remplacer le kick.ogg du kit.
        val sorted = files.filter { it.substringAfterLast('.', "").lowercase() in exts }
            .sortedBy { exts.indexOf(it.substringAfterLast('.').lowercase()) }
        for (f in sorted) {
            val name = f.substringBeforeLast('.')
            if (ids.containsKey("$folder/$name")) continue
            val id = SamplePool.load(context, "$folder/$f")
            if (id >= 0) { ids["$folder/$name"] = id; count++ }
        }
        return count
    }

    fun has(folder: String, name: String): Boolean = ids.containsKey("$folder/$name")

    /**
     * Vrai quand [preload] a été fait pour [folder] et que tous ses samples ont fini de
     * se décoder (ou qu'il n'y en a aucun) : le premier coup utilisera déjà le bon son.
     */
    fun isReady(folder: String): Boolean {
        synchronized(this) { if (folder !in scanned) return false }
        return ids.entries.none { it.key.startsWith("$folder/") && !SamplePool.isSettled(it.value) }
    }

    /** Joue un sample ; false si absent ou pas prêt (→ repli synthèse). */
    fun play(folder: String, name: String): Boolean {
        val id = ids["$folder/$name"] ?: return false
        return SamplePool.play(id, 1f, 1f)
    }

    /** Coupe toutes les voix d'échantillons en cours (kits ET instruments : le pool est partagé). */
    fun stopAll() = SamplePool.stopAll()
}
