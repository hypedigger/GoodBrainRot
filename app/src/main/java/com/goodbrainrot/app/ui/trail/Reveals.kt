package com.goodbrainrot.app.ui.trail

import com.goodbrainrot.app.ui.forest.CLOTH
import com.goodbrainrot.app.ui.forest.SMOOTH
import com.goodbrainrot.app.ui.forest.WOOD
import com.goodbrainrot.app.ui.forest.rope
import com.goodbrainrot.app.ui.forest.wild
import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.sstep
import com.goodbrainrot.app.ui.toy.brick
import com.goodbrainrot.app.ui.toy.paint
import com.goodbrainrot.app.ui.toy.paintMix
import com.goodbrainrot.app.ui.toy.pebble
import com.goodbrainrot.app.ui.toy.rgb
import com.goodbrainrot.app.ui.toy.turned
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Ce que le farceur sort de derrière lui, une chose par affaire : elle explique tout. Son bas est à -0.12, elle tient dans la main. */
internal object Reveals {
    fun of(b: MB, case: Case) = when (case) {
        Case.BELL -> chick(b, 0xE9B23E, 0xF8E3A4, 0xE0A636, 0xDE7F28); Case.SNOWMAN -> snowman(b); Case.MOON -> fish(b); Case.POSTMAN -> letters(b); Case.SOCKS -> crawler(b); Case.GIGGLE -> frog(b, false); Case.FROGS -> frog(b, true); Case.OAK -> tart(b)
        Case.MUSEUM -> { chick(b, 0xC9C0B0, 0xEDE6DA, 0xD6CDBE, 0xCFC6B6); b.wild(SMOOTH, 0.3f) { b.paint(rgb(0xC99A45)); b.rope(floatArrayOf(-0.075f, 0.075f, 0.092f, -0.030f, 0.055f, 0.114f, 0.005f, 0.075f, 0.108f, 0.045f, 0.052f, 0.109f, 0.090f, 0.066f, 0.080f), 0.0045f, 0.0045f, 6, 5) } }
        Case.SHADOWS -> bug(b)
    }
    private fun eyes(b: MB, x: Float, y: Float, z: Float, r: Float) = b.wild(SMOOTH, 0.85f) { b.paint(rgb(0x17110D)); for (s in intArrayOf(-1, 1)) b.pebble(s * x, y, z, r, r * 1.12f, r * 0.62f, 10, 12) }
    private fun chick(b: MB, low: Long, high: Long, wing: Long, beak: Long) {
        b.wild(CLOTH, 0.05f) { b.pebble(0f, 0f, 0f, 0.125f, 0.118f, 0.118f, 18, 26) { _, dy, _ -> b.paintMix(rgb(low), rgb(high), sstep(0.1f, -0.8f, dy)) }; b.paint(rgb(wing)); for (s in intArrayOf(-1, 1)) b.pebble(s * 0.115f, -0.012f, -0.01f, 0.024f, 0.058f, 0.058f, 10, 14); for (k in 0..2) b.rope(floatArrayOf((k - 1) * 0.01f, 0.105f, 0f, (k - 1) * 0.022f, 0.15f, -0.005f, (k - 1) * 0.045f, 0.17f, -0.015f), 0.007f, 0.003f, 6, 3) }
        b.wild(SMOOTH, 0.3f) { b.paint(rgb(beak)); b.pebble(0f, 0f, 0.128f, 0.024f, 0.017f, 0.028f, 10, 12) }; eyes(b, 0.050f, 0.034f, 0.101f, 0.016f)
    }
    private fun snowman(b: MB) {
        b.wild(CLOTH, 0.10f) { for ((y, r) in listOf(-0.03f to 0.105f, 0.115f to 0.076f)) b.pebble(0f, y, 0f, r, r * 0.95f, r, 18, 26) { _, dy, _ -> b.paintMix(rgb(0xBFCBE0), rgb(0xF6F5F2), sstep(-0.9f, 0.1f, dy)) }; b.paint(rgb(0xB8402F)); b.rope(FloatArray(51) { i -> val a = (i / 3) * 6.2831853f / 16f; when (i % 3) { 0 -> cos(a) * 0.066f; 1 -> 0.056f; else -> sin(a) * 0.066f } }, 0.017f, 0.017f, 8, 2); b.rope(floatArrayOf(0.035f, 0.055f, 0.062f, 0.050f, 0.005f, 0.098f, 0.055f, -0.050f, 0.110f), 0.015f, 0.013f, 8, 5)
            b.paint(rgb(0x3B4256)); b.push(); b.translate(0f, 0.178f, 0f); b.turned(floatArrayOf(0f, 0.010f, 0.012f, 0.075f, 0.080f), floatArrayOf(0.082f, 0.080f, 0.054f, 0.050f, 0.001f), 28, 16); b.pop() }
        b.wild(WOOD, 0.1f) { b.paint(rgb(0x5E4230)); for (s in intArrayOf(-1, 1)) b.rope(floatArrayOf(s * 0.09f, 0.01f, 0f, s * 0.15f, 0.05f, 0.01f, s * 0.19f, 0.11f, 0.01f), 0.008f, 0.005f, 7, 5) }; b.wild(SMOOTH, 0.3f) { b.paint(rgb(0xDD7A2C)); b.rope(floatArrayOf(0f, 0.112f, 0.070f, 0f, 0.108f, 0.105f, 0f, 0.106f, 0.140f), 0.014f, 0.002f, 9, 3) }; eyes(b, 0.026f, 0.135f, 0.068f, 0.010f)
    }
    private fun fish(b: MB) {
        b.wild(SMOOTH, 0.45f) { b.pebble(0f, 0f, 0f, 0.150f, 0.098f, 0.066f, 18, 28) { dx, dy, _ -> if (dx in -0.15f..0.02f) b.paint(rgb(0xF6EBD6)) else b.paintMix(rgb(0xF0B04A), rgb(0xDB6E24), sstep(-0.7f, 0.6f, dy)) }; b.paint(rgb(0xE88A32)); for (s in intArrayOf(-1, 1)) b.pebble(-0.175f, s * 0.045f, 0f, 0.058f, 0.036f, 0.012f, 10, 14); b.pebble(-0.02f, 0.105f, 0f, 0.060f, 0.032f, 0.010f, 10, 14); b.pebble(0.02f, -0.02f, 0.068f, 0.034f, 0.020f, 0.008f, 8, 12) }
        b.wild(SMOOTH, 0.6f) { b.paint(rgb(0xF8F4EA)); for (s in intArrayOf(-1, 1)) b.pebble(0.090f, 0.025f, s * 0.046f, 0.026f, 0.026f, 0.013f, 12, 14) }; b.wild(SMOOTH, 0.85f) { b.paint(rgb(0x17110D)); for (s in intArrayOf(-1, 1)) b.pebble(0.095f, 0.026f, s * 0.056f, 0.014f, 0.015f, 0.007f, 10, 12) }
    }
    private fun letters(b: MB) {
        for (k in 0..2) { b.push(); b.translate((k - 1) * 0.055f, (if (k == 1) 0.03f else 0f) + 0.01f, (1 - k) * 0.026f - 0.02f); b.rotate((1 - k) * 17f, 0f, 0f, 1f); b.wild(CLOTH, 0.05f) { b.paint(rgb(if (k == 1) 0xF3E8D0 else 0xE6D6B6)); b.brick(0f, 0f, 0f, 0.150f, 0.100f, 0.008f, 0.006f); b.paint(rgb(0xB89B6C)); for (s in intArrayOf(-1, 1)) b.rope(floatArrayOf(s * 0.144f, 0.094f, 0.009f, s * 0.07f, 0.034f, 0.010f, 0f, -0.018f, 0.010f), 0.003f, 0.003f, 6, 3) }; b.wild(SMOOTH, 0.4f) { b.paint(rgb(listOf(0xB8402F, 0x3F7288, 0x4C8A4A)[k].toLong())); b.pebble(0f, -0.018f, 0.012f, 0.026f, 0.026f, 0.008f, 10, 16) }; b.pop() }
    }
    private fun crawler(b: MB) {
        val p = floatArrayOf(-0.20f, -0.05f, -0.13f, 0.005f, -0.05f, 0.025f, 0.03f, 0.005f, 0.105f, -0.02f); val sock = longArrayOf(0xB8564A, 0x3F7A8C, 0xD9A02E, 0x7D5E8E, 0xE0E0D6)
        for (k in 0..4) { b.wild(CLOTH, 0.06f) { b.paint(rgb(if (k % 2 == 0) 0x8FAE4C else 0xA3BE58)); b.pebble(p[k * 2], p[k * 2 + 1], 0f, 0.056f, 0.060f, 0.060f, 14, 18); b.paint(rgb(sock[k])); for (s in intArrayOf(-1, 1)) { b.rope(floatArrayOf(p[k * 2], p[k * 2 + 1] - 0.04f, s * 0.038f, p[k * 2], p[k * 2 + 1] - 0.085f, s * 0.045f, p[k * 2] + 0.025f, p[k * 2 + 1] - 0.095f, s * 0.045f), 0.017f, 0.016f, 9, 4) } } }
        b.wild(CLOTH, 0.08f) { b.paint(rgb(0xE0A63E)); b.pebble(0.175f, 0.040f, 0f, 0.076f, 0.076f, 0.076f, 16, 22) }; b.wild(SMOOTH, 0.3f) { b.paint(rgb(0x6E4A20)); for (s in intArrayOf(-1, 1)) { b.rope(floatArrayOf(0.175f, 0.105f, s * 0.025f, 0.170f, 0.145f, s * 0.035f, 0.185f, 0.170f, s * 0.045f), 0.005f, 0.005f, 7, 4); b.pebble(0.185f, 0.172f, s * 0.045f, 0.012f, 0.012f, 0.012f, 8, 10) } }
        b.wild(SMOOTH, 0.85f) { b.paint(rgb(0x17110D)); for (s in intArrayOf(-1, 1)) b.pebble(0.205f, 0.055f, s * 0.066f, 0.013f, 0.015f, 0.010f, 10, 12) }
    }
    private fun frog(b: MB, song: Boolean) {
        b.wild(CLOTH, 0.12f) { b.pebble(0f, -0.01f, 0f, 0.140f, 0.105f, 0.115f, 18, 28) { _, dy, dz -> b.paintMix(rgb(0x7FA83E), rgb(0xD9DFA0), sstep(-0.1f, -0.75f, dy) * sstep(-0.2f, 0.5f, dz)) }; b.paint(rgb(0x7FA83E)); for (s in intArrayOf(-1, 1)) { b.pebble(s * 0.068f, 0.090f, 0.030f, 0.042f, 0.042f, 0.040f, 12, 16); b.pebble(s * 0.115f, -0.095f, 0.070f, 0.040f, 0.022f, 0.036f, 10, 14) } }
        b.wild(SMOOTH, 0.7f) { b.paint(rgb(0xE8B93E)); for (s in intArrayOf(-1, 1)) b.pebble(s * 0.068f, 0.093f, 0.052f, 0.028f, 0.029f, 0.021f, 12, 14) }; eyes(b, 0.068f, 0.094f, 0.070f, 0.013f); b.wild(CLOTH, 0.05f) { b.paint(rgb(0x4E6B22)); b.rope(FloatArray(21) { i -> val u = (i / 3) / 3f - 1f; when (i % 3) { 0 -> u * 0.080f; 1 -> -0.022f + 0.022f * u * u; else -> 0.112f - 0.034f * u * u } }, 0.005f, 0.005f, 6, 3) }
        if (song) { b.wild(SMOOTH, 0.5f) { b.paint(rgb(0xB8402F)); b.rope(floatArrayOf(0.0f, -0.030f, 0.105f, 0.045f, -0.045f, 0.180f, 0.090f, -0.060f, 0.255f), 0.019f, 0.030f, 14, 5) }; b.wild(SMOOTH, 0.6f) { b.paint(rgb(0xD0A24A)); b.pebble(0.045f, -0.018f, 0.180f, 0.018f, 0.014f, 0.018f, 10, 14) } }
    }
    private fun tart(b: MB) {
        b.wild(CLOTH, 0.06f) { b.push(); b.translate(0f, -0.10f, 0f); b.turned(floatArrayOf(0f, 0.01f, 0.075f, 0.085f, 0.072f, 0.060f), floatArrayOf(0.115f, 0.120f, 0.165f, 0.160f, 0.148f, 0.001f), 40, 20) { u, _ -> b.paintMix(rgb(0xC98A45), rgb(0xE6B870), 0.5f + 0.5f * sin(u * 6.2831853f * 18f)) }; b.pop() }
        b.wild(SMOOTH, 0.6f) { for (k in 0..11) { val a = k * 2.4f; val r = 0.036f * kotlin.math.sqrt(k.toFloat()); b.paint(rgb(if (k % 3 == 0) 0x8E2233 else 0xB52F3C)); b.pebble(cos(a) * r, -0.010f + 0.012f * (1f - r / 0.13f), sin(a) * r, 0.031f, 0.029f, 0.031f, 12, 14) } }
        b.wild(CLOTH, 0.1f) { b.paint(rgb(0x6E8A3A)); for (s in intArrayOf(-1, 1)) { b.push(); b.translate(s * 0.028f, 0.040f, 0.02f); b.rotate(s * -28f, 0f, 0f, 1f); b.pebble(0f, 0f, 0f, 0.036f, 0.007f, 0.020f, 8, 14); b.pop() } }
    }
    private fun bug(b: MB) {
        b.wild(SMOOTH, 0.45f) { b.pebble(0f, -0.03f, -0.01f, 0.135f, 0.100f, 0.130f, 22, 36) { dx, dy, dz -> val spot = listOf(0.45f to 0.35f, 0.55f to -0.35f, 0.30f to -0.75f).any { (x, z) -> val u = abs(dx) - x; val v = dz - z; u * u + v * v < 0.030f }; if (dy < -0.35f || abs(dx) < 0.035f || spot) b.paint(rgb(0x2A1C18)) else b.paintMix(rgb(0x9E2A22), rgb(0xC8402E), sstep(-0.2f, 0.8f, dy)) }; b.paint(rgb(0x2A1C18)); b.pebble(0f, -0.015f, 0.120f, 0.072f, 0.066f, 0.055f, 14, 20); for (s in intArrayOf(-1, 1)) { b.rope(floatArrayOf(s * 0.025f, 0.035f, 0.130f, s * 0.045f, 0.085f, 0.140f, s * 0.070f, 0.105f, 0.150f), 0.005f, 0.004f, 7, 4); b.pebble(s * 0.070f, 0.106f, 0.150f, 0.011f, 0.011f, 0.011f, 8, 10) } }
        b.wild(SMOOTH, 0.6f) { b.paint(rgb(0xF8F4EA)); for (s in intArrayOf(-1, 1)) b.pebble(s * 0.030f, 0.004f, 0.166f, 0.019f, 0.021f, 0.010f, 10, 14) }; eyes(b, 0.029f, 0.003f, 0.176f, 0.010f)
    }
}
