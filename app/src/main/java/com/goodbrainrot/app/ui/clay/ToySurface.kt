package com.goodbrainrot.app.ui.clay

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/** Une scène de jouets dans l'écran : elle s'arrête avec lui. */
@Composable
internal fun ToySurface(scene: ToyScene, modifier: Modifier) {
    val owner = LocalLifecycleOwner.current; val context = LocalContext.current
    val view = remember(scene) { ToyView(context, scene) }
    DisposableEffect(view, owner) {
        val watch = LifecycleEventObserver { _, e -> when (e) { Lifecycle.Event.ON_START -> view.onResume(); Lifecycle.Event.ON_STOP -> view.onPause(); else -> Unit } }
        owner.lifecycle.addObserver(watch)
        onDispose { owner.lifecycle.removeObserver(watch); view.onPause() }
    }
    AndroidView(factory = { view }, modifier = modifier)
}
