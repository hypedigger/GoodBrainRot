package com.goodbrainrot.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.goodbrainrot.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Musique de fond adaptative du shmup « Crimson Sky ».
 *
 * Chaque stage a son propre thème métal (généré hors-ligne, style Guilty Gear XX)
 * embarqué en OGG dans res/raw, et un thème de boss commun prend le relais pendant
 * les affrontements. Les OGG sont décodés une fois en PCM puis joués en boucle
 * matérielle (AudioTrack MODE_STATIC + loop points) → boucle sans couture, coût CPU
 * nul une fois lancée. Les transitions stage <-> boss se font en fondu enchaîné.
 */
object GameMusic {

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    private class Loop(val pcm: ShortArray, val sr: Int, val ch: Int)

    private var appCtx: Context? = null

    /**
     * Morceaux décodés, du moins récent au plus récent : [KEEP] au plus (un morceau pèse 2 à 4 Mo, autant dans la piste qui joue). Une course de Vroum en
     * alterne trois (circuit, boost, folie), un stage de Crimson Sky trois aussi (stage, boss, menus) : ils s'enchaînent
     * sans rien redécoder. Un morceau rejeté plus tôt est redécodé pendant que le précédent joue encore : pas de trou.
     * (Toujours sous verrou : l'écran, le fondu et le préchargement s'en servent depuis plusieurs fils.)
     */
    private val cache = LinkedHashMap<Int, Deferred<Loop>>(8, 0.75f, true)
    private const val KEEP = 3

    /** Le morceau [resId], décodé une seule fois même s'il est demandé de plusieurs endroits à la fois. */
    private fun loopOf(resId: Int): Deferred<Loop> = synchronized(cache) {
        val d = cache.getOrPut(resId) { scope.async { decode(appCtx!!, resId) } }
        val it = cache.entries.iterator()
        while (cache.size > KEEP && it.hasNext()) {
            val res = it.next().key
            if (res != resId && res != wantRes && res != currentRes) it.remove()
        }
        // (décodage raté : on réessaiera la prochaine fois)
        d.invokeOnCompletion { e -> if (e != null) synchronized(cache) { if (cache[resId] === d) cache.remove(resId) } }
        d
    }

    @Volatile private var track: AudioTrack? = null
    @Volatile private var currentRes = 0
    @Volatile private var wantRes = 0
    private var swapJob: kotlinx.coroutines.Job? = null
    private val swap = Any()              // la piste et le morceau voulu changent ensemble

    private const val VOL = 0.6f
    @Volatile var musicVolume = 0.85f     // réglable dans les options (0..1)
    private val vol: Float get() = VOL * musicVolume

    private fun stageRes(level: Int): Int = when (level) {
        1 -> R.raw.cs_stage1
        2 -> R.raw.cs_stage2
        3 -> R.raw.cs_stage3
        4 -> R.raw.cs_stage4
        5 -> R.raw.cs_stage5
        else -> R.raw.cs_stage6   // niveau 6 caché
    }

    fun init(ctx: Context) { if (appCtx == null) appCtx = ctx.applicationContext }

    /** Applique immédiatement le volume musique courant à la piste en cours. */
    fun applyVolume() { try { track?.setVolume(vol) } catch (_: Exception) {} }

    /** Démarre / bascule sur le thème du stage donné. */
    fun playStage(ctx: Context, level: Int) { init(ctx); switchTo(stageRes(level)) }

    /** Bascule sur le thème de boss (relais pendant les affrontements). */
    fun playBoss(ctx: Context) { init(ctx); switchTo(R.raw.cs_boss) }

    /** Thème des menus / intro (hangar, sélection). */
    fun playMenu(ctx: Context) { init(ctx); switchTo(R.raw.cs_stage6) }

    /** Piste quelconque de res/raw (autres jeux : Vroum Vrouuuuuuum). */
    fun playRes(ctx: Context, resId: Int) { init(ctx); switchTo(resId) }

    /** Décode [resId] d'avance (en tâche de fond) pour qu'il démarre sans délai au prochain playRes. */
    fun preload(ctx: Context, resId: Int) {
        init(ctx)
        loopOf(resId)
    }

    /** Position de lecture (s) du morceau [resId] s'il est celui qui joue, sinon -1 : le générique de Vroum cale ses
     *  plans sur sa bande-son (montage au temps près, même si le décodage a tardé à démarrer la piste). */
    fun positionOf(resId: Int): Float {
        val t = track ?: return -1f
        if (currentRes != resId) return -1f
        return try { val sr = t.sampleRate; if (sr > 0) t.playbackHeadPosition.toFloat() / sr else -1f } catch (_: Exception) { -1f }
    }

    @Volatile private var pausedRes = 0
    @Volatile private var suspended = false   // app en arrière-plan : interdit tout démarrage

    /** App en arrière-plan : on ARRÊTE réellement la musique et on BLOQUE tout redémarrage
     *  (le directeur du jeu continue de tourner en tâche de fond et pourrait rappeler
     *  playStage/playBoss). */
    fun pause() {
        if (suspended) return          // déjà en pause : ne pas oublier le morceau à reprendre
        suspended = true
        pausedRes = if (wantRes != 0) wantRes else currentRes
        swapJob?.cancel()
        val t: AudioTrack?
        synchronized(swap) { t = track; track = null; wantRes = 0 }
        // où en était le morceau (le compteur de la piste part de là où elle a commencé)
        heardRes = if (t != null) currentRes else 0
        heardAt = try { if (t != null) startedAt + t.playbackHeadPosition else 0 } catch (_: Exception) { 0 }
        currentRes = 0
        try { t?.pause() } catch (_: Exception) {}
        try { t?.stop() } catch (_: Exception) {}
        try { t?.release() } catch (_: Exception) {}
    }

    // morceau arrêté par [pause], et l'image audio où il en était ; [startedAt] = départ de la piste qui joue
    @Volatile private var heardRes = 0
    @Volatile private var heardAt = 0
    @Volatile private var startedAt = 0

    /** Retour au premier plan : on relance le dernier morceau voulu, du début ou d'où il en était ([inPlace], menu pause). */
    fun resume(inPlace: Boolean = false) {
        if (!inPlace) heardRes = 0
        suspended = false
        val r = pausedRes
        pausedRes = 0
        if (r != 0) switchTo(r)
    }

    /** Vitesse de lecture (1 = normale) : la dernière ligne droite de Vroum accélère le morceau, la hauteur suit un peu. */
    @Volatile private var speed = 1f
    fun setSpeed(s: Float) { speed = s; track?.let { applySpeed(it) } }
    private fun applySpeed(t: AudioTrack) {
        try { t.playbackParams = t.playbackParams.setSpeed(speed).setPitch(1f + (speed - 1f) * 0.5f) } catch (_: Exception) {}
    }

    fun stop() {
        pausedRes = 0
        heardRes = 0          // jeu quitté depuis son menu pause : la prochaine partie reprend le morceau du début
        swapJob?.cancel()
        val t: AudioTrack?
        synchronized(swap) { t = track; track = null; wantRes = 0; currentRes = 0 }
        scope.launch {
            try { t?.let { fade(it, it.getVolumeSafe(), 0f, 180) } } catch (_: Exception) {}
            try { t?.stop() } catch (_: Exception) {}
            try { t?.release() } catch (_: Exception) {}
        }
    }

    // ------------------------------------------------------------------

    private fun switchTo(resId: Int) {
        // en arrière-plan : on mémorise seulement le morceau voulu, sans rien démarrer
        if (suspended) { pausedRes = resId; return }
        if (resId == wantRes && track != null) return
        wantRes = resId
        swapJob?.cancel()
        swapJob = scope.launch {
            val loop = try { loopOf(resId).await() } catch (_: Exception) { return@launch }
            if (wantRes != resId) return@launch
            val frames = loop.pcm.size / loop.ch
            val from = if (heardRes == resId && frames > 0) heardAt.mod(frames) else 0
            heardRes = 0
            val next = try { buildTrack(loop) } catch (_: Exception) { return@launch }
            val start = if (from > 0 && next.setPlaybackHeadPosition(from) == AudioTrack.SUCCESS) from else 0
            // la piste a mis quelques ms à se remplir : si le morceau a changé (ou s'est arrêté) entre-temps, elle ne
            // doit pas prendre la place de la bonne, ni continuer de tourner sans que plus personne ne l'arrête
            val prev: AudioTrack?
            synchronized(swap) {
                if (!isActive || wantRes != resId) { next.release(); return@launch }
                prev = track; track = next; currentRes = resId; startedAt = start
            }
            try {
                next.setVolume(0f)
                next.play()
                if (speed != 1f) applySpeed(next)
                // fondu enchaîné
                val steps = 12
                for (i in 1..steps) {
                    if (wantRes != resId) break
                    val k = i.toFloat() / steps
                    next.setVolume(vol * k)
                    prev?.setVolume(vol * (1f - k))
                    delay(22)
                }
                next.setVolume(if (wantRes == resId) vol else 0f)
            } catch (_: Exception) {}
            try { prev?.stop() } catch (_: Exception) {}
            try { prev?.release() } catch (_: Exception) {}
        }
    }

    private fun buildTrack(loop: Loop): AudioTrack {
        val mask = if (loop.ch >= 2) AudioFormat.CHANNEL_OUT_STEREO else AudioFormat.CHANNEL_OUT_MONO
        val t = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(loop.sr)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(mask)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(loop.pcm.size * 2)
            .build()
        t.write(loop.pcm, 0, loop.pcm.size)
        val frames = loop.pcm.size / loop.ch
        t.setLoopPoints(0, frames, -1) // -1 = boucle infinie
        return t
    }

    private suspend fun fade(t: AudioTrack, from: Float, to: Float, ms: Long) {
        val steps = 8
        for (i in 1..steps) {
            val k = i.toFloat() / steps
            t.setVolume(from + (to - from) * k)
            delay(ms / steps)
        }
    }

    private fun AudioTrack.getVolumeSafe(): Float = vol

    /** Décode un OGG de res/raw en PCM 16-bit entrelacé. */
    private fun decode(ctx: Context, resId: Int): Loop = PcmDecoder.decode(ctx, resId).let { Loop(it.data, it.sr, it.ch) }
}
