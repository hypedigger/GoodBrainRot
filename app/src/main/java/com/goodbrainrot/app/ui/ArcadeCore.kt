package com.goodbrainrot.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.HighScores

enum class ArcadePhase { LEVEL_SELECT, PLAYING, NAME_ENTRY, GAME_OVER }
enum class ArcadeLevel { BABY, CHILD, EXPERT }

/** Durée par défaut d'une partie (valeur d'usine des Options) : son classement est le classement « officiel ». */
const val ARCADE_DEFAULT_DURATION = 30

/**
 * Clé du tableau des scores d'un jeu à niveaux : une par niveau ET par durée, pour ne pas mélanger des parties
 * qui ne se comparent pas. Niveau enfant + durée par défaut = clé historique du jeu (records existants conservés).
 */
fun arcadeScoreKey(gameKey: String, level: ArcadeLevel, durationSec: Int): String =
    gameKey + (if (level == ArcadeLevel.EXPERT) "_expert" else "") +
        (if (durationSec != ARCADE_DEFAULT_DURATION) "_${durationSec}s" else "")

/** État d'une partie arcade (timer, score, record, niveau). */
@Stable
class ArcadeController(
    val gameKey: String,
    val durationSec: Int,
    val withLevels: Boolean,
    val speedRamp: Boolean
) {
    var phase by mutableStateOf(if (withLevels) ArcadePhase.LEVEL_SELECT else ArcadePhase.PLAYING)
    var level by mutableStateOf(ArcadeLevel.CHILD)
    var score by mutableIntStateOf(0)
    var pops by mutableIntStateOf(0)          // bulles / étoiles éclatées (affiché à côté du score)
    var timeLeftMs by mutableLongStateOf(durationSec * 1000L)
    var flashing by mutableStateOf(false)
    var startToken by mutableIntStateOf(0)
    /** Centre du score à l'écran (px, repère de la fenêtre) : cible des effets qui « volent » vers lui. */
    var scoreAnchor by mutableStateOf(androidx.compose.ui.geometry.Offset.Unspecified)
    var away by mutableStateOf(false)         // app en arrière-plan
    var held by mutableStateOf(false)         // menu pause ouvert (GamePause)
    /** Chrono et objets figés. */
    val paused: Boolean get() = away || held

    /** Tableau des scores de la partie en cours (par niveau et par durée pour les jeux à niveaux). */
    val scoreKey: String
        get() = if (withLevels) arcadeScoreKey(gameKey, level, durationSec) else gameKey

    var bestAtStart = HighScores.best(scoreKey)
    var beatRecordPlayed = false
    var alertPlayed = false
    var isNewTopScore = false

    val scored: Boolean get() = !(withLevels && level == ArcadeLevel.BABY)

    val elapsedFraction: Float
        get() = (1f - timeLeftMs / (durationSec * 1000f)).coerceIn(0f, 1f)

    fun speedFactor(): Float {
        // sans accélération (bulles) : vitesse constante pendant la partie, mais le niveau compte quand même
        val f = if (speedRamp) elapsedFraction else 0f
        return when (level) {
            ArcadeLevel.BABY -> 0.8f                 // un peu plus lent
            ArcadeLevel.CHILD -> 1f + f * 1.0f
            ArcadeLevel.EXPERT -> 1.7f + f * 2.4f
        }
    }

    fun startGame(lvl: ArcadeLevel) {
        level = lvl
        score = 0; pops = 0
        timeLeftMs = durationSec * 1000L
        flashing = false
        beatRecordPlayed = false
        alertPlayed = false
        isNewTopScore = false
        bestAtStart = HighScores.best(scoreKey)
        startToken++
        phase = ArcadePhase.PLAYING
    }

    fun addPoints(n: Int) {
        if (!scored) return
        score += n
        if (!beatRecordPlayed && bestAtStart > 0 && score > bestAtStart) {
            beatRecordPlayed = true
            SoundEngine.playNewHighScore()
        }
    }

    fun finish() {
        // plus de saisie de nom : le score est enregistré avec la date du jour, direct à l'écran de fin
        if (scored) isNewTopScore = HighScores.record(scoreKey, score)
        phase = ArcadePhase.GAME_OVER
    }
}

@Composable
fun rememberArcadeController(
    gameKey: String,
    durationSec: Int,
    withLevels: Boolean,
    speedRamp: Boolean
): ArcadeController = remember(gameKey, durationSec, withLevels, speedRamp) {
    ArcadeController(gameKey, durationSec, withLevels, speedRamp)
}

/** Boucle de temps : décompte, alerte + clignotement à 5 s, fin à 0. En pause quand l'app est en arrière-plan. */
@Composable
fun ArcadeTimer(controller: ArcadeController) {
    // pause du jeu (chrono + objets) quand l'app passe en arrière-plan, reprise propre au retour
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, controller) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            when (e) {
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> { controller.away = true }
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> { controller.away = false }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs); controller.away = false }
    }
    LaunchedEffect(controller.startToken, controller.phase) {
        if (controller.phase != ArcadePhase.PLAYING) return@LaunchedEffect
        // Mode bébé (non scoré) : jeu libre, aucun chrono.
        if (!controller.scored) {
            controller.timeLeftMs = controller.durationSec * 1000L
            return@LaunchedEffect
        }
        var left = controller.durationSec * 1000L
        var last = android.os.SystemClock.elapsedRealtime()
        while (true) {
            // temps de JEU : dt borné, et rien ne s'écoule en pause (un passage en arrière-plan ne mange plus la partie)
            val now = android.os.SystemClock.elapsedRealtime()
            val dt = (now - last).coerceIn(0L, 250L)
            last = now
            if (controller.paused) { kotlinx.coroutines.delay(40); continue }
            left = (left - dt).coerceAtLeast(0L)
            controller.timeLeftMs = left
            if (left in 1..5000) {
                if (!controller.alertPlayed) {
                    controller.alertPlayed = true
                    SoundEngine.playAlert()
                }
                controller.flashing = ((System.currentTimeMillis() / 250) % 2L) == 0L
            } else {
                controller.flashing = false
            }
            if (left <= 0L) {
                controller.flashing = false
                controller.finish()
                break
            }
            kotlinx.coroutines.delay(40)
        }
    }
}

/** Durée des parties d'arcade réglable au choix du niveau : de 10 s à 3 min, par pas de 10 s. */
const val ARCADE_DURATION_MIN = 10
const val ARCADE_DURATION_MAX = 180
const val ARCADE_DURATION_STEP = 10
