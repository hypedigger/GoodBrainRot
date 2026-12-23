package com.goodbrainrot.app.ui.fx

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import com.goodbrainrot.app.ui.QuizItem

// ===========================================================================
// La fête des récompenses, la même partout : environ deux secondes, posées par-dessus l'écran en cours.
//  - avec un coffre (fin d'un quiz, d'une leçon) : il tombe, tremble, s'ouvre ; les pièces jaillissent, rebondissent,
//    puis filent dans la bourse, dont le total monte à mesure ;
//  - sans coffre (record, achat) : une gerbe d'étoiles et de papiers autour de ce qui vient d'être gagné.
// Elle ne prend jamais le toucher : un doigt posé n'importe où l'écourte ET fait ce qu'il aurait fait sans elle. Les
// boutons ([partyKeep]) restent toujours visibles : tout passe derrière eux. Dessin et mouvement : PartyLayer.kt.
// ===========================================================================

/** Taille de la fête : largeur du coffre (dp), pièces, papiers, étincelles, force du jet, durée (s). */
internal enum class Party(val chest: Float, val coins: Int, val slips: Int, val sparks: Int, val push: Float, val secs: Float) {
    SMALL(120f, 8, 0, 16, 0.66f, 1.7f),
    MEDIUM(160f, 15, 34, 26, 0.82f, 2.0f),
    BIG(212f, 25, 74, 40, 1f, 2.2f),
    HUGE(262f, 38, 130, 60, 1.18f, 2.5f);

    /** Un cran de plus quand il y a, en prime, un autocollant ou quelque chose de nouveau à s'offrir. */
    fun plus(more: Boolean): Party = if (more) entries[(ordinal + 1).coerceAtMost(entries.size - 1)] else this
}

/** Une fête en cours. [coins] : ce sont des pièces, qui vont dans la bourse ; sinon des étoiles, qui s'éteignent. */
internal class Show(val size: Party, val chest: Boolean, val coins: Boolean, val stickers: List<QuizItem>, val seed: Int) {
    /** Part des pièces déjà dans la bourse, de 0 à 1 ; 1 aussi quand la fête est écourtée. */
    val landed = mutableFloatStateOf(0f)
    /** La fête est finie, ou écourtée. */
    var over by mutableStateOf(false)
    internal var skipped by mutableStateOf(false)
}

internal object Celebration {
    var show by mutableStateOf<Show?>(null)
        private set
    /** Là où vont les pièces, et la carte de ce qu'on vient de gagner (coordonnées de la racine). */
    @Volatile var purse: Offset? = null
    @Volatile var card: Offset? = null
    /** La place libre où poser le coffre. */
    @Volatile var stage: Rect? = null
    internal val keeps = HashMap<Any, Rect>()
    private var count = 0

    fun chest(size: Party, stickers: List<QuizItem> = emptyList()): Show = start(Show(size, true, true, stickers, ++count))

    /** Record, achat : une gerbe d'étoiles, autour de ce qu'on vient d'acheter ([partyStage]) ou du milieu de l'écran. */
    fun burst(size: Party): Show = start(Show(size, false, false, emptyList(), ++count))

    private fun start(s: Show): Show { show?.let { finish(it) }; show = s; return s }

    /** Un toucher : tout est gagné tout de suite, la fête s'efface. */
    fun skip() { show?.let { if (!it.skipped) { it.skipped = true; it.landed.floatValue = 1f } } }

    fun finish(s: Show) { s.landed.floatValue = 1f; s.over = true; if (show === s) show = null }
}

/** Un bouton que la fête ne doit pas cacher : elle passe derrière. */
@Composable
internal fun Modifier.partyKeep(): Modifier {
    val key = remember { Any() }
    DisposableEffect(key) { onDispose { Celebration.keeps.remove(key) } }
    return this.onGloballyPositioned { Celebration.keeps[key] = it.boundsInRoot() }
}

/** L'endroit de l'écran où le coffre peut se poser, ou l'objet que la gerbe entoure. */
@Composable
internal fun Modifier.partyStage(): Modifier {
    val mine = remember { arrayOfNulls<Rect>(1) }     // (un écran qui part n'efface pas la place de celui qui arrive)
    DisposableEffect(Unit) { onDispose { if (Celebration.stage === mine[0]) Celebration.stage = null } }
    return this.onGloballyPositioned { val b = it.boundsInRoot(); mine[0] = b; Celebration.stage = b }
}

/** Toute l'appli, et la fête par-dessus. Un doigt posé pendant la fête l'écourte, sans rien enlever à ce qu'il touche. */
@Composable
internal fun CelebrationHost(content: @Composable () -> Unit) {
    Box(Modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                if (Celebration.show != null && e.changes.any { it.changedToDownIgnoreConsumed() }) Celebration.skip()
            }
        }
    }) {
        content()
        Celebration.show?.let { s -> androidx.compose.runtime.key(s) { PartyLayer(s) } }
    }
}
