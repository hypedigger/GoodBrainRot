package com.goodbrainrot.app.ui.dragon
import kotlin.math.abs
internal object WingDev {
    fun prop(k: String): String = try { Runtime.getRuntime().exec(arrayOf("getprop", "debug.wing." + k)).inputStream.bufferedReader().readText().trim() } catch (_: Exception) { "" }
    var auto = ""; var side = 0f
    fun begin(s: WingSim): Boolean { auto = prop("auto"); side = prop("side").toFloatOrNull() ?: 0f; val a = prop("start"); if (a.isEmpty() || a == "0") return false; s.r = if (a == "duel") s.stopAt - 60f else a.toFloat(); return true }
    fun play(s: WingSim) {
        if (auto != "1" || s.show) return; if (s.state != WingSim.State.FLY) { if (s.state == WingSim.State.WAIT) s.tap(); return }
        val q = if (side == 0f) null else s.prizes.firstOrNull { it.state == 0 && it.t > s.r && it.t < s.r + 75f && it.x * side > 0f }; val h = s.hoops.firstOrNull { it.state == 0 && it.t > s.r && it.t < s.r + 75f && !it.hard }; val o = s.orbs.firstOrNull { it.got == 0f && !it.side && it.t > s.r + 6f }
        val tx = q?.x ?: h?.x ?: o?.x ?: 0f; val ty = q?.y ?: h?.y ?: o?.y ?: 0f; val ex = tx - (s.ox + s.vx * 0.25f); if (abs(ex) > 0.8f) s.drag((ex * 0.012f).coerceIn(-0.03f, 0.03f)); s.holding = s.oy + s.vy * 0.25f < ty; s.fireHeld = s.aim != null
    }
}
