package com.goodbrainrot.app.ui.popup

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.unbleed

@Composable
fun StoriesScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val den = LocalDensity.current.density
    val book = remember {
        val c = Paper.card(700, 900) { it.drawColor(0xFF5B6FD8.toInt()) }
        PopBook(castleTest.size, 0x4B5FC8, c, c, object : PopEvents { override fun sound(id: Int, volume: Float, pitch: Float) {}; override fun touched() {}; override fun picked(choice: Int) {} }).also { b ->
            b.density = den
            Thread { castleTest.forEachIndexed { i, f -> val t0 = System.nanoTime(); val s = f(Hero()); s.pages = Paper.render(i, s.paint); b.put(i + 1, s); android.util.Log.i("PopBook", "spread $i ${(System.nanoTime() - t0) / 1000000} ms") } }.start()
        }
    }
    val v = remember { PopView(ctx, book) }
    DisposableEffect(v) { onDispose { v.onPause() } }
    Box(Modifier.bleed().fillMaxSize()) { AndroidView({ v }, Modifier.fillMaxSize()); BackButton(onBack, Modifier.unbleed()) }
}
