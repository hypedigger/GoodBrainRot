package com.goodbrainrot.app.ui.mine

import com.goodbrainrot.app.data.ChildData
import kotlinx.coroutines.delay
import kotlin.math.hypot

// TEMP-MINE : essais sur l'émulateur, à retirer
internal fun devProp(): String = try { Runtime.getRuntime().exec(arrayOf("getprop", "debug.mine")).inputStream.bufferedReader().readText().trim() } catch (_: Throwable) { "" }
private fun props() = devProp().split(",").mapNotNull { val k = it.split("="); if (k.size == 2) k[0] to k[1].toInt() else null }.toMap()
internal fun devBook() { val o = props(); o["bones"]?.let { n -> val b = IntArray(4); for (i in 0 until n) b[i / 7] = b[i / 7] or (1 shl i % 7); ChildData.put("mine_bones" to b.joinToString(",")); ChildData.put("mine_fossils" to (if (n > 6) 31 else if (n > 0) 5 else 0)) }; o["depth"]?.let { ChildData.put("mine_depth" to it) } }
internal suspend fun devPlay(stage: MineStage, play: (Int) -> Unit, quit: () -> Unit) {
    val o = props(); if (o["auto"] == null) return; delay(o["wait"]?.toLong() ?: 4500L); play(o["from"] ?: o["depth"] ?: 0); val t0 = System.nanoTime(); val end = o["quit"] ?: 100000; var over = false
    while (true) { delay(100); if (!over && (System.nanoTime() - t0) / 1e9 > end) { over = true; quit() }; if (over) continue; val s = stage.scene?.sim ?: continue; if (s.opened) continue; val b = s.closest() ?: continue; val w = s.way(s.x, s.z, b.spot.j * s.plan.w + b.spot.i); if (hypot(b.x - s.x, b.z - s.z) < 1.9f) s.goTo(b.x, b.z) else s.goTo(w.first, w.second) }
}
