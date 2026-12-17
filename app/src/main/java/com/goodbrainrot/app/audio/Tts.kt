package com.goodbrainrot.app.audio

import android.content.Context
import android.speech.tts.TextToSpeech
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.mutableStateOf
import java.util.Locale

/**
 * Synthèse vocale Android, alignée sur la langue choisie dans l'app
 * (per-app locales via AppCompatDelegate).
 *
 * Elle peut être indisponible (aucun moteur, ou pas de voix pour la langue) : [canSpeak]
 * le dit, et [speak] renvoie false. Les écrans qui en dépendent (lettres, chiffres…)
 * doivent alors afficher la consigne au lieu de rester muets.
 */
object Tts {
    private var tts: TextToSpeech? = null
    private var ready = false

    /** Vrai quand le moteur est prêt ET qu'une voix existe pour la langue de l'app (état Compose observable). */
    val canSpeak = mutableStateOf(false)

    fun init(context: Context) {
        if (tts != null) return
        tts = TextToSpeech(context.applicationContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            applyLocale()
        }
    }

    fun currentLocale(): Locale {
        val locales = AppCompatDelegate.getApplicationLocales()
        return if (!locales.isEmpty) locales[0]!! else Locale.getDefault()
    }

    private fun supported(result: Int) =
        result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED

    private fun applyLocale() {
        val engine = tts
        if (!ready || engine == null) {
            canSpeak.value = false
            return
        }
        canSpeak.value = try {
            val locale = currentLocale()
            // voix du pays demandé, sinon n'importe quelle voix de la même langue
            supported(engine.setLanguage(locale)) || supported(engine.setLanguage(Locale(locale.language)))
        } catch (_: Exception) {
            false
        }
    }

    /** Dit [text]. Renvoie false si rien ne sera prononcé (moteur absent ou langue sans voix). */
    fun speak(text: String): Boolean {
        if (!ready) return false
        applyLocale()
        if (!canSpeak.value) return false
        val engine = tts ?: return false
        engine.setSpeechRate(0.85f)
        return engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "goodbrainrot") == TextToSpeech.SUCCESS
    }

    fun stop() {
        try { tts?.stop() } catch (_: Exception) { }
    }

    fun shutdown() {
        tts?.shutdown()
        tts = null
        ready = false
        canSpeak.value = false
    }
}
