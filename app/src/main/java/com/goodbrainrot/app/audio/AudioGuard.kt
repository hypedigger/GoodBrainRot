package com.goodbrainrot.app.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper

/**
 * Quand l'appli a-t-elle le droit de faire du bruit ? Au premier plan seulement, avec le « focus » audio d'Android :
 * un appel, une vidéo d'une autre appli ou un casque débranché la font taire. Le son revient avec le focus, ou au
 * premier toucher si Android ne le rend pas de lui-même (casque débranché, autre lecture lancée puis abandonnée).
 */
object AudioGuard {
    private val main = Handler(Looper.getMainLooper())
    private var manager: AudioManager? = null
    private var foreground = false
    private var silenced = false          // au premier plan, mais prié de se taire

    private val onFocus = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> if (foreground && silenced) speakAgain()
            AudioManager.AUDIOFOCUS_LOSS, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> hush()
            // baisse passagère (GPS, notification) : Android baisse lui-même le volume
        }
    }

    private val request: AudioFocusRequest by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
            )
            .setOnAudioFocusChangeListener(onFocus, main)
            .build()
    }

    private val unplugged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            // le son ne saute jamais tout seul sur le haut-parleur : il attend le prochain toucher
            if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) hush()
        }
    }

    fun onResume(context: Context) {
        val app = context.applicationContext
        if (manager == null) manager = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (!foreground) app.registerReceiver(unplugged, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        foreground = true
        if (ask()) speakAgain() else { silenced = false; hush() }
    }

    fun onPause(context: Context) {
        if (foreground) try { context.applicationContext.unregisterReceiver(unplugged) } catch (_: IllegalArgumentException) {}
        foreground = false
        hush()
        silenced = false
        manager?.abandonAudioFocusRequest(request)
    }

    /** L'utilisateur touche l'écran : s'il n'y avait plus de son, on redemande le droit d'en faire. */
    fun onTouch() { if (foreground && silenced && ask()) speakAgain() }

    private fun ask(): Boolean = manager?.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_FAILED

    private fun speakAgain() {
        silenced = false
        SoundEngine.appPaused = false
        GameMusic.resume()
    }

    /** Coupe tout ce qui joue et bloque les sons suivants (un quiz repose sa question même sans toucher). */
    private fun hush() {
        if (silenced) return
        silenced = true
        SoundEngine.appPaused = true
        GameMusic.pause()
        SoundEngine.stopAll()
    }
}
