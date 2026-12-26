package com.goodbrainrot.app.audio

import android.app.Activity
import android.app.Application
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.mutableStateOf
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale

/**
 * La voix de l'appli, alignée sur la langue choisie (per-app locales via AppCompatDelegate).
 *
 * Tout ce que l'appli dit est connu à l'avance : chaque texte a son enregistrement dans
 * assets/voice/<langue>/ (voix clonée par un moteur neuronal, générée une fois pour toutes par
 * scripts/make_voice_clips.py). [speak] joue cet enregistrement ; s'il n'existe pas pour ce texte,
 * la synthèse vocale du téléphone prend le relais comme avant.
 *
 * Sans enregistrement ET sans voix système pour la langue, rien ne peut être dit : [canSpeak]
 * le signale et [speak] renvoie false. Les écrans qui en dépendent (lettres, chiffres…) affichent
 * alors la consigne au lieu de rester muets.
 */
object Tts {
    /**
     * Les voix enregistrées : la voix douce de toute l'appli ; pour les acclamations de la course, l'annonceur
     * d'arcade, ou le pasteur gospel en anglais ; pour les phrases du gâteau d'anniversaire, la voix de papa.
     * ASK et CARD : la voix douce encore, pour une lettre, un chiffre ou une couleur dits dans une petite phrase (voir [speakIn]).
     */
    enum class Voice(internal val prefix: String) { SOFT("s"), ARCADE("a"), GOSPEL("g"), PAPA("p"), ASK("q"), CARD("k") }

    private const val CLIP_ROOT = "voice"
    private const val FALLBACK_LANG = "en"   // langue des textes quand la langue du téléphone n'est pas traduite
    private const val SPACES = "\t\n\r \u00a0\u2009\u202f"

    private var tts: TextToSpeech? = null
    private var ready = false
    /** La voix du téléphone a reçu une phrase depuis le dernier [stop]. Sinon on ne lui demande rien : pendant qu'elle se branche, tout appel attend, et l'appli se figeait si on la quittait à ce moment-là. */
    @Volatile private var voiced = false
    @Volatile private var utterance = ""
    private var said = 0
    private var appContext: Context? = null
    private var lifecycleHooked = false

    // enregistrements : langue -> noms de fichiers (sans extension) réellement présents
    private val clipIndex = HashMap<String, Set<String>>()
    private var player: MediaPlayer? = null

    /** Vrai quand quelque chose peut être dit dans la langue de l'app : enregistrements, ou voix système (état Compose observable). */
    val canSpeak = mutableStateOf(false)

    fun init(context: Context) {
        val app = context.applicationContext
        appContext = app
        if (!lifecycleHooked && app is Application) {
            lifecycleHooked = true
            // l'app passe en arrière-plan : la phrase en cours se tait, comme le reste de l'audio
            app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
                override fun onActivityPaused(activity: Activity) { stop() }
                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
                override fun onActivityStarted(activity: Activity) {}
                override fun onActivityResumed(activity: Activity) {}
                override fun onActivityStopped(activity: Activity) {}
                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
                override fun onActivityDestroyed(activity: Activity) {}
            })
        }
        applyLocale()   // les enregistrements sont disponibles tout de suite, sans attendre le moteur système
        if (tts != null) return
        tts = TextToSpeech(app) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) tts?.setOnUtteranceProgressListener(meter)
            applyLocale()
        }
    }

    /** La voix du téléphone, écoutée pendant qu'elle se fabrique : c'est elle qui bouge les lèvres de la mascotte. */
    private val meter = object : UtteranceProgressListener() {
        override fun onBeginSynthesis(id: String?, rate: Int, format: Int, channels: Int) { if (id == utterance) VoiceMeter.synthBegins(rate, format, channels) }
        override fun onAudioAvailable(id: String?, audio: ByteArray?) { if (audio != null && id == utterance) VoiceMeter.synthAudio(audio) }
        override fun onStart(id: String?) { if (id == utterance) VoiceMeter.synthStarted() }
        override fun onRangeStart(id: String?, start: Int, end: Int, frame: Int) { if (id == utterance) VoiceMeter.synthWord(end - start) }
        override fun onDone(id: String?) { if (id == utterance) VoiceMeter.synthDone() }
        override fun onStop(id: String?, interrupted: Boolean) { if (id == utterance) VoiceMeter.synthDone() }
        @Deprecated("Deprecated in Java") override fun onError(id: String?) { if (id == utterance) VoiceMeter.synthDone() }
    }

    fun currentLocale(): Locale {
        val locales = AppCompatDelegate.getApplicationLocales()
        return if (!locales.isEmpty) locales[0]!! else Locale.getDefault()
    }

    private fun supported(result: Int) =
        result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED

    /** Règle la voix système sur la langue de l'app ; renvoie vrai si elle peut la parler. */
    private fun applySystemLocale(): Boolean {
        val engine = tts
        if (!ready || engine == null) return false
        return try {
            val locale = currentLocale()
            // voix du pays demandé, sinon n'importe quelle voix de la même langue
            supported(engine.setLanguage(locale)) || supported(engine.setLanguage(Locale(locale.language)))
        } catch (_: Exception) {
            false
        }
    }

    private fun applyLocale(): Boolean {
        val system = applySystemLocale()
        canSpeak.value = system || clips(clipLang()).isNotEmpty()
        return system
    }

    // ---------------------------------------------------------------------------------------------
    // Enregistrements
    // ---------------------------------------------------------------------------------------------

    /** Forme canonique d'un texte prononcé (doit rester identique à `normalize` de scripts/make_voice_list.py). */
    internal fun normalize(text: String): String {
        val t = Normalizer.normalize(text, Normalizer.Form.NFC)
        val sb = StringBuilder(t.length)
        var blank = false
        for (ch in t) {
            if (SPACES.indexOf(ch) >= 0) { blank = true; continue }
            if (blank && sb.isNotEmpty()) sb.append(' ')
            blank = false
            sb.append(ch)
        }
        return sb.toString()
    }

    /** Clé du fichier d'un texte : MD5 du texte normalisé en minuscules, 16 premiers caractères hexadécimaux. */
    internal fun clipKey(text: String): String {
        val digest = MessageDigest.getInstance("MD5")
            .digest(normalize(text).lowercase(Locale.ROOT).toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(16)
        for (i in 0 until 8) {
            val b = digest[i].toInt() and 0xFF
            sb.append("0123456789abcdef"[b ushr 4]).append("0123456789abcdef"[b and 0x0F])
        }
        return sb.toString()
    }

    /** Noms des enregistrements d'une langue (lus une fois dans assets/voice/<langue>/index.txt). */
    private fun clips(lang: String): Set<String> = synchronized(clipIndex) {
        clipIndex[lang]?.let { return it }
        val ctx = appContext ?: return emptySet()
        val names = try {
            ctx.assets.open("$CLIP_ROOT/$lang/index.txt").bufferedReader().useLines { lines ->
                lines.map { it.trim() }.filter { it.isNotEmpty() }.toHashSet()
            }
        } catch (_: Exception) {
            emptySet()
        }
        clipIndex[lang] = names
        names
    }

    /**
     * Langue des enregistrements à utiliser : celle de l'app si elle en a ; sinon l'anglais, puisque les
     * textes d'une langue non traduite sont eux-mêmes en anglais (repli des ressources Android).
     */
    private fun clipLang(): String {
        val lang = currentLocale().language
        return if (clips(lang).isNotEmpty()) lang else FALLBACK_LANG
    }

    private fun releasePlayer(mp: MediaPlayer?) {
        if (mp == null) return
        VoiceMeter.finished(mp)
        synchronized(this) { if (player === mp) player = null }
        try { mp.setOnCompletionListener(null); mp.setOnPreparedListener(null); mp.setOnErrorListener(null) } catch (_: Exception) { }
        try { mp.release() } catch (_: Exception) { }
    }

    /** Le fichier (dans assets/) où [text] est dit par la voix douce, dans la langue de l'appli ; null s'il n'existe pas. */
    internal fun softClip(text: String): String? {
        val lang = clipLang(); val name = "${Voice.SOFT.prefix}_${clipKey(text)}"
        return if (name in clips(lang)) "$CLIP_ROOT/$lang/$name.ogg" else null
    }

    /** [text] existe-t-il dans nos voix enregistrées ? Sinon c'est la voix de l'appareil qui le dirait. */
    fun recorded(text: String): Boolean { val names = clips(clipLang()); val key = clipKey(text); return Voice.values().any { "${it.prefix}_$key" in names } }

    /** Joue l'enregistrement de [text] s'il existe ; renvoie false sinon (ou si la lecture ne démarre pas). */
    private fun playClip(text: String, voice: Voice?, story: Narration? = null): Boolean {
        val ctx = appContext ?: return false
        val lang = clipLang()
        val names = clips(lang)
        if (names.isEmpty()) return false
        val key = clipKey(text)
        // sans voix imposée : la voix douce d'abord ; les acclamations n'existent que dans leur propre voix
        val name = if (voice != null) "${voice.prefix}_$key".takeIf { it in names }
        else Voice.values().map { "${it.prefix}_$key" }.firstOrNull { it in names }
        if (name == null) return false
        var mp: MediaPlayer? = null
        return try {
            val afd = ctx.assets.openFd("$CLIP_ROOT/$lang/$name.ogg")
            mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            afd.close()
            val current = mp
            mp.setOnPreparedListener { p ->
                // arrêté ou remplacé entre-temps : on ne dit rien
                if (synchronized(this) { player === p }) { try { p.start(); VoiceMeter.started(p); story?.begins(p) } catch (_: Exception) { releasePlayer(p); story?.done = true } }
            }
            mp.setOnCompletionListener { story?.done = true; releasePlayer(it) }
            mp.setOnErrorListener { p, _, _ -> story?.done = true; releasePlayer(p); true }
            synchronized(this) { player = current }
            VoiceMeter.prepare(ctx, "$CLIP_ROOT/$lang/$name.ogg", current)
            mp.prepareAsync()   // pas d'attente sur le fil de l'interface (les acclamations partent en pleine course)
            true
        } catch (_: Exception) {
            releasePlayer(mp)
            false
        }
    }

    // ---------------------------------------------------------------------------------------------

    /**
     * Dit [text] ; ce qui se disait déjà est interrompu. [voice] impose une voix enregistrée (utile seulement
     * si un même texte existait dans plusieurs) ; sinon la voix douce, à défaut celle des acclamations.
     * Renvoie false si rien ne sera prononcé (sons coupés, ni enregistrement ni voix système pour la langue).
     */
    fun speak(text: String, voice: Voice? = null): Boolean {
        stop()
        if (SoundEngine.muted || SoundEngine.appPaused) return false
        if (playClip(text, voice)) return true
        if (!applyLocale()) return false
        val engine = tts ?: return false
        engine.setSpeechRate(0.85f)
        engine.setOnUtteranceProgressListener(meter)      // (une histoire a pu prendre la place)
        utterance = "goodbrainrot${++said}"      // (un nom par phrase : la fin de la précédente ne ferme pas la bouche de celle-ci)
        voiced = true
        return engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utterance) == TextToSpeech.SUCCESS
    }

    /** Dit [text] avec notre voix douce, ou se tait : jamais la voix du téléphone. */
    fun speakRecorded(text: String): Boolean { stop(); return !SoundEngine.muted && !SoundEngine.appPaused && playClip(text, Voice.SOFT) }

    /**
     * Dit [word] (lettre, chiffre, couleur) dans une petite phrase : la question du quiz ([Voice.ASK], « Trouve la lettre X ! »)
     * ou la réponse ([Voice.CARD], « Voilà la lettre X ! »). Un mot aussi court, dit tout seul, sonne faux. Sans phrase
     * enregistrée, le mot seul.
     */
    fun speakIn(word: String, voice: Voice): Boolean =
        if ("${voice.prefix}_${clipKey(word)}" in clips(clipLang())) speak(word, voice) else speak(word)

    // ---------------------------------------------------------------------------------------------
    // Histoires racontées : la même voix, plus ou moins vite et fort, et l'endroit où elle en est
    // ---------------------------------------------------------------------------------------------

    /** Une phrase d'histoire en train d'être dite ; à lire à chaque image pour éclairer le mot prononcé. */
    class Narration internal constructor(internal val id: String, internal val rate: Float, internal val volume: Float) {
        @Volatile var started = false; internal set
        @Volatile var done = false; internal set
        /** Coupée avant la fin (une autre phrase, l'écran quitté, le son retiré à l'appli) ; [done] est vrai aussi. */
        @Volatile var cut = false; internal set
        /** Première lettre du mot que dit la voix du téléphone ; -1 si elle ne le dit pas. */
        @Volatile var at = -1; internal set
        @Volatile private var mp: MediaPlayer? = null
        internal fun begins(p: MediaPlayer) {
            mp = p; started = true
            // les enregistrements sont dits au bon rythme : la vitesse demandée s'applique telle quelle
            try { p.setVolume(volume, volume); if (rate != 1f) p.playbackParams = p.playbackParams.setSpeed(rate) } catch (_: Exception) { }
        }
        /** Part de l'enregistrement déjà jouée (0 à 1), ou -1 quand c'est la voix du téléphone qui parle. */
        fun played(): Float { val p = mp ?: return -1f; if (done) return 1f; return try { p.currentPosition / p.duration.coerceAtLeast(1).toFloat() } catch (_: Exception) { -1f } }
    }

    @Volatile private var narration: Narration? = null
    private var stories = 0
    private val follow = object : UtteranceProgressListener() {
        private fun mine(id: String?) = narration?.takeIf { it.id == id }
        override fun onStart(id: String?) { mine(id)?.started = true }
        override fun onRangeStart(id: String?, start: Int, end: Int, frame: Int) { mine(id)?.at = start }
        override fun onDone(id: String?) { mine(id)?.done = true }
        override fun onStop(id: String?, interrupted: Boolean) { mine(id)?.done = true }
        @Deprecated("Deprecated in Java") override fun onError(id: String?) { mine(id)?.done = true }
    }

    /** Raconte [text], à la vitesse [rate] et au volume [volume] ; nul si rien ne peut être dit (l'histoire s'affiche alors en silence). */
    fun narrate(text: String, rate: Float = 1f, volume: Float = 1f): Narration? {
        stop()
        if (SoundEngine.muted || SoundEngine.appPaused) return null
        val n = Narration("story${++stories}", rate, volume); narration = n
        if (playClip(text, Voice.SOFT, n)) return n
        if (!applyLocale()) return null
        val engine = tts ?: return null
        engine.setSpeechRate(0.85f * rate)
        engine.setOnUtteranceProgressListener(follow)
        val extra = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume) }
        voiced = true
        return if (engine.speak(text, TextToSpeech.QUEUE_FLUSH, extra, n.id) == TextToSpeech.SUCCESS) n else null
    }

    /** Une phrase est-elle en train d'être dite (enregistrement ou voix système) ? */
    val isSpeaking: Boolean
        get() = synchronized(this) { player != null } || try { voiced && tts?.isSpeaking == true } catch (_: Exception) { false }

    fun stop() {
        narration?.let { if (!it.done) { it.cut = true; it.done = true } }; narration = null
        releasePlayer(synchronized(this) { player })
        if (voiced) { voiced = false; try { tts?.stop() } catch (_: Exception) { } }
    }

    fun shutdown() {
        releasePlayer(synchronized(this) { player })
        tts?.shutdown()
        tts = null
        ready = false; voiced = false
        canSpeak.value = clips(clipLang()).isNotEmpty()
    }
}
