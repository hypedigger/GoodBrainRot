package com.goodbrainrot.app.ui.mine

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.DarkEdges
import com.goodbrainrot.app.ui.ball.BallGlView
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.unbleed
import kotlinx.coroutines.delay

internal fun devProp(): String = try { Runtime.getRuntime().exec(arrayOf("getprop", "debug.mine")).inputStream.bufferedReader().readText().trim() } catch (_: Throwable) { "" }

@Composable
fun MineScreen(onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current
    val stage = remember { MineStage() }
    val renderer = remember { MineRenderer.prewarm(); MineRenderer(stage) }
    val view = remember { BallGlView(context, renderer) }
    LaunchedEffect(Unit) {
        val prop = devProp(); val o = prop.split(",").mapNotNull { val k = it.split("="); if (k.size == 2) k[0] to k[1].toInt() else null }.toMap(); val depth = o["depth"] ?: 0
        if (o.containsKey("hall")) { stage.bones = IntArray(4) { 127 }; stage.fossils = 31; stage.dino = o["hall"]!!; stage.open { MineScene(null, MineLook.ALL[0], it) } }
        else stage.open { MineScene(MineSim(MinePlan(depth, o["seed"] ?: 1, intArrayOf(0, 1), intArrayOf(0)), o["tool"] ?: minOf(depth, 4)), MineLook.of(depth), it, depth) }
        while (true) { delay(120); stage.scene?.sim?.let { s -> if (o["auto"] == 1 && !s.opened) s.closest()?.let { b -> val w = s.way(s.x, s.z, b.spot.j * s.plan.w + b.spot.i); if (kotlin.math.hypot(b.x - s.x, b.z - s.z) < 1.9f) s.goTo(b.x, b.z) else s.goTo(w.first, w.second) } } }
    }
    DarkEdges(false)
    Box(Modifier.bleed().fillMaxSize().background(Color(0xFF0B0806))) {
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) { val p = awaitPointerEvent().changes.firstOrNull { it.pressed }; if (p == null) stage.release() else { stage.touch(p.position.x, p.position.y); p.consume() } } } })
        Box(Modifier.fillMaxSize().unbleed()) { BackButton(onBack = onBack) }
    }
}
