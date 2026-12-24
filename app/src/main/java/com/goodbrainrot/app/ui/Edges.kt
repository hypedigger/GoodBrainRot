package com.goodbrainrot.app.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsControllerCompat
import com.goodbrainrot.app.findActivity

// Les écrans s'arrêtent aux barres du système (voir safeDrawingPadding dans MainActivity) : rien d'utile n'est caché.
// Les DÉCORS, eux, vont jusqu'aux bords du téléphone : pas de bandes claires autour de l'image.

/** Étend ce qui suit derrière les barres du système (à mettre en premier, avant fillMaxSize). */
@Composable
internal fun Modifier.bleed(bottomOnly: Boolean = false): Modifier {
    val safe = WindowInsets.safeDrawing
    return this.layout { measurable, constraints ->
        val on = if (bottomOnly) 0 else 1      // [bottomOnly] : une liste qui défile passe sous la barre du bas
        val t = safe.getTop(this) * on; val b = safe.getBottom(this)
        val l = safe.getLeft(this, layoutDirection) * on; val r = safe.getRight(this, layoutDirection) * on
        val p = measurable.measure(Constraints.fixed(constraints.maxWidth + l + r, constraints.maxHeight + t + b))
        layout(constraints.maxWidth, constraints.maxHeight) { p.place(-l, -t) }
    }
}

/** Dans un parent étendu par [bleed] : ramène le contenu à l'écart des barres. */
@Composable
internal fun Modifier.unbleed(top: Boolean = true): Modifier {
    val p = WindowInsets.safeDrawing.asPaddingValues(); val d = LocalLayoutDirection.current
    return this.padding(p.calculateStartPadding(d), if (top) p.calculateTopPadding() else 0.dp, p.calculateEndPadding(d), p.calculateBottomPadding())
}

private var darkEdges = 0

/** Écran sombre : l'heure et la batterie passent en blanc tant qu'il est affiché. */
@Composable
internal fun DarkEdges(dark: Boolean = true) {
    val context = LocalContext.current
    if (dark) DisposableEffect(Unit) {
        val window = context.findActivity()?.window
        fun apply() {
            window?.let { WindowInsetsControllerCompat(it, it.decorView) }?.run {
                isAppearanceLightStatusBars = darkEdges == 0
                isAppearanceLightNavigationBars = darkEdges == 0
            }
        }
        darkEdges++; apply()
        // (en changeant d'écran, le nouveau arrive avant que l'ancien parte : on compte)
        onDispose { darkEdges--; apply() }
    }
}
