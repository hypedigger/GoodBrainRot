package com.goodbrainrot.app

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import com.goodbrainrot.app.audio.AudioGuard
import com.goodbrainrot.app.audio.Haptics
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.Stats
import com.goodbrainrot.app.ui.AppNavHost
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.theme.GoodBrainRotTheme

/** Période de vérification de l'épinglage d'écran quand l'app est au premier plan. */
private const val PIN_WATCH_MS = 1000L
/**
 * Délai laissé au parent pour accepter la confirmation système d'épinglage. Cette confirmation ne prend
 * pas le focus de la fenêtre sur tous les Android (vérifié sur émulateur) : on ne peut donc pas savoir
 * qu'elle est encore affichée, et un délai court coupait le baby mode sous les yeux du parent.
 */
private const val PIN_GRACE_MS = 20_000L
/** Fenêtre pendant laquelle un épinglage arrivé après coup rétablit le baby mode. */
private const val PIN_LATE_MS = 60_000L
/** Écran gardé allumé après le dernier toucher : le temps d'écouter une leçon ou de réfléchir longtemps. */
private const val AWAKE_MS = 5 * 60_000L
/** Période d'enregistrement du temps d'écran. */
private const val SAVE_TIME_MS = 60_000L

class MainActivity : AppCompatActivity() {

    // ---- Baby mode : l'état affiché suit l'épinglage RÉEL (ActivityManager.lockTaskModeState) ----
    /** Épinglage constaté depuis la dernière demande : s'il disparaît ensuite, c'est une sortie par le geste système. */
    private var pinSeen = false
    /** Heure (elapsedRealtime) de la demande d'épinglage en attente de confirmation ; 0 = aucune. */
    private var pinRequestedAt = 0L
    /** Heure du dernier retour du focus sur la fenêtre (la demande système d'épinglage le prend). */
    private var focusGainedAt = 0L
    /** Baby mode coupé faute d'épinglage : si l'épinglage arrive quand même juste après, on le rétablit. */
    private var pinGivenUpAt = 0L
    private val pinHandler = Handler(Looper.getMainLooper())
    private val pinWatch = object : Runnable {
        override fun run() {
            syncBabyModeWithPin()
            pinHandler.postDelayed(this, PIN_WATCH_MS)
        }
    }

    @OptIn(ExperimentalComposeUiApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLog.install(this)
        // essais seulement : « --ef hour 21.5 » impose l'heure de l'île aux jeux, « --ef hour_speed 0.5 » la fait défiler
        if (BuildConfig.DEBUG) com.goodbrainrot.app.ui.island.IslandDay.run { forced = intent?.getFloatExtra("hour", -1f) ?: -1f; speed = intent?.getFloatExtra("hour_speed", 0f) ?: 0f }
        // … et « --es date 2027-10-31 » impose le jour (saisons et fêtes)
        if (BuildConfig.DEBUG) com.goodbrainrot.app.ui.fx.Seasons.forced = intent?.getStringExtra("date")?.let { java.time.LocalDate.parse(it) }
        Settings.init(this)
        // Un lancement = une création « à neuf » de l'activité (pas une recréation : changement de langue, retour après arrêt du process).
        if (savedInstanceState == null) Settings.countLaunch()
        Profiles.init(this)
        ChildData.init(this)
        Stats.init(this)
        Tts.init(this)
        Haptics.init(this)
        Sfx.init(this)
        // Toute l'interface suit l'horloge d'image de FramePacer : 60 images/s au plus, 30 quand rien ne se passe.
        FramePacer.attach(this)
        // barres du système transparentes : le décor de chaque écran passe dessous (voir Edges.kt)
        @Suppress("DEPRECATION")
        window.run { statusBarColor = 0; navigationBarColor = 0 }
        if (android.os.Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        setContent(parent = window.decorView.createLifecycleAwareWindowRecomposer(FramePacer.ComposeClock, lifecycle)) {
            GoodBrainRotTheme {
                // safeDrawingPadding : le contenu ne chevauche jamais les barres
                // système quand elles sont visibles (hors baby mode), et occupe
                // tout l'écran quand elles sont masquées (baby mode).
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .safeDrawingPadding()
                ) {
                    com.goodbrainrot.app.ui.fx.TiltHost()
                    com.goodbrainrot.app.ui.fx.CelebrationHost { AppNavHost() }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // onPause() bloque tous les sons : AudioGuard les débloque au retour (si Android nous laisse la parole)
        AudioGuard.onResume(this)
        com.goodbrainrot.app.ui.fx.Seasons.refresh()   // (le jour a pu changer entre-temps)
        keepAwake()
        Stats.startSession()
        val baby = Settings.babyMode.value
        when {
            // Épinglage quitté par le geste système pendant que l'app était en arrière-plan.
            baby && pinSeen && !isScreenPinned() -> turnOffBabyMode(notify = false)
            // Baby mode voulu mais écran pas (encore) épinglé : on (re)demande l'épinglage, puis on vérifie.
            baby && !isScreenPinned() -> requestPin()
            // Baby mode coupé mais écran épinglé : c'est un parent qui l'a fait à la main, on n'y touche pas.
            else -> applyImmersive(baby)
        }
        pinHandler.removeCallbacks(pinWatch)
        pinHandler.postDelayed(pinWatch, PIN_WATCH_MS)
        pinHandler.removeCallbacks(saveTime)
        pinHandler.postDelayed(saveTime, SAVE_TIME_MS)
    }

    /** Le téléphone manque de mémoire : on rend tout ce qui peut se refaire. */
    override fun onTrimMemory(level: Int) { super.onTrimMemory(level); com.goodbrainrot.app.ui.SpareMemory.trim(level) }

    override fun onPause() {
        super.onPause()
        pinHandler.removeCallbacks(pinWatch)
        pinHandler.removeCallbacks(saveTime)
        // Coupe TOUT l'audio quand l'app passe en arrière-plan (musique + sons), et bloque les sons suivants.
        AudioGuard.onPause(this)
        pinHandler.removeCallbacks(letSleep)
        Stats.endSession()
    }

    /** Le temps d'écran s'enregistre au fil du jeu : un plantage ou une batterie vide n'en perd qu'une minute. */
    private val saveTime = object : Runnable {
        override fun run() {
            Stats.saveSession()
            pinHandler.postDelayed(this, SAVE_TIME_MS)
        }
    }

    // ---- Écran allumé tant qu'on joue ----
    private val letSleep = Runnable { window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }

    /** Garde l'écran allumé pendant [AWAKE_MS] après le dernier toucher ; ensuite, la veille normale du téléphone reprend. */
    private fun keepAwake() {
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        pinHandler.removeCallbacks(letSleep)
        pinHandler.postDelayed(letSleep, AWAKE_MS)
    }

    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        FramePacer.onTouch(ev)
        com.goodbrainrot.app.ui.fx.PaperFold.onTouch(this, ev)
        com.goodbrainrot.app.ui.mascot.MascotFinger.onTouch(ev)
        return super.dispatchTouchEvent(ev)
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        AudioGuard.onTouch()
        keepAwake()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        FramePacer.wake()   // (une boîte de dialogue s'ouvre ou se ferme : elle s'anime en pleine cadence)
        if (hasFocus) {
            focusGainedAt = SystemClock.elapsedRealtime()
            applyImmersive(forceImmersive || Settings.babyMode.value)
        }
    }

    /** Interrupteur baby mode de l'accueil : mémorise le choix et lance (ou arrête) l'épinglage d'écran. */
    fun setBabyModeFromUi(enabled: Boolean) {
        Settings.setBabyMode(enabled)
        pinGivenUpAt = 0L
        if (enabled) {
            requestPin()
        } else {
            pinSeen = false
            pinRequestedAt = 0L
            applyBabyMode(false)
        }
    }

    /** Demande l'épinglage ; le système affiche sa confirmation, le résultat est constaté par [syncBabyModeWithPin]. */
    private fun requestPin() {
        pinSeen = isScreenPinned()
        pinRequestedAt = SystemClock.elapsedRealtime()
        applyBabyMode(true)
    }

    /** Coupe le baby mode parce que l'écran n'est pas épinglé ; [notify] = prévenir le parent (épinglage jamais démarré). */
    private fun turnOffBabyMode(notify: Boolean) {
        pinSeen = false
        pinRequestedAt = 0L
        pinGivenUpAt = if (notify) SystemClock.elapsedRealtime() else 0L
        Settings.setBabyMode(false)
        applyImmersive(forceImmersive)
        if (notify) Toast.makeText(this, R.string.baby_mode_pin_failed, Toast.LENGTH_LONG).show()
    }

    /**
     * Aligne le baby mode affiché sur l'état réel de l'épinglage (appelé chaque seconde au premier plan) :
     *  - épinglé : rien à faire ;
     *  - épinglage constaté puis disparu : sortie par le geste système, le baby mode se coupe ;
     *  - demande restée sans effet (refusée, ou épinglage indisponible) : le baby mode se coupe et le parent est prévenu.
     */
    private fun syncBabyModeWithPin() {
        val now = SystemClock.elapsedRealtime()
        if (!Settings.babyMode.value) {
            // Confirmation système acceptée juste après qu'on a renoncé : l'écran EST épinglé, le baby mode revient.
            if (pinGivenUpAt > 0L) {
                if (now - pinGivenUpAt > PIN_LATE_MS) {
                    pinGivenUpAt = 0L
                } else if (isScreenPinned()) {
                    pinGivenUpAt = 0L
                    pinSeen = true
                    Settings.setBabyMode(true)
                    applyImmersive(true)
                }
            }
            return
        }
        if (isScreenPinned()) {
            pinSeen = true
            pinRequestedAt = 0L
            return
        }
        if (pinSeen) {
            turnOffBabyMode(notify = false)
            return
        }
        // Baby mode activé sans demande suivie ici : le délai de grâce part de maintenant.
        if (pinRequestedAt == 0L) pinRequestedAt = now
        // Tant que la confirmation système est à l'écran, la fenêtre n'a pas le focus : on attend la réponse.
        if (hasWindowFocus() && now - maxOf(pinRequestedAt, focusGainedAt) > PIN_GRACE_MS) {
            turnOffBabyMode(notify = true)
        }
    }

    override fun onDestroy() {
        if (isFinishing) Tts.shutdown()
        FramePacer.detach(this)
        super.onDestroy()
    }
}
