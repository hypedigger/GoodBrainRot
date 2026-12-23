package com.goodbrainrot.app.ui.matter

import com.goodbrainrot.app.audio.Haptics
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import kotlin.random.Random

/** Les bruits de la boîte, tous repris de l'appli. Un même bruit ne se répète pas coup sur coup. */
internal class MatterSfx {
    private val last = LongArray(20)
    private var water = 0; private var level = 0f; private var nextGrain = 0L

    private fun free(k: Int, now: Long, gap: Int): Boolean { if (now - last[k] < gap) return false; last[k] = now; return true }
    private fun rate(a: Float, b: Float) = a + Random.nextFloat() * (b - a)

    fun event(k: Int, now: Long) {
        when (k) {
            MatterSim.SPLASH -> if (free(k, now, 220)) Sfx.play("vv_splash", 0.35f, rate(1.1f, 1.5f))
            MatterSim.PLOP -> if (free(k, now, 110)) Sfx.play("mn_create_${1 + Random.nextInt(4)}", 0.5f, rate(0.85f, 1.2f))
            MatterSim.HISS -> if (free(k, now, 420)) Sfx.play("gt_flame_cut", 0.35f, rate(0.7f, 0.85f))
            MatterSim.STEAM -> if (free(k, now, 900)) Sfx.play("gz_watered", 0.16f, rate(1.2f, 1.5f))
            MatterSim.DOUSE -> { Sfx.play("gt_flame_cut", 0.5f, 0.75f) }
            MatterSim.IGNITE -> if (free(k, now, 300)) Sfx.play("gt_flame_ignite", 0.5f, rate(0.95f, 1.1f))
            MatterSim.CRACK -> if (free(k, now, 130)) Sfx.play("mn_recog_${1 + Random.nextInt(4)}", 0.4f, rate(1.5f, 1.9f))
            MatterSim.STONE -> if (free(k, now, 700)) Sfx.play("mn_devine_${1 + Random.nextInt(4)}", 0.5f, 0.6f)
            MatterSim.GLASS -> if (free(k, now, 1200)) SoundEngine.playChime()
            MatterSim.BLOOM, MatterSim.LILY -> if (free(k, now, 150)) Sfx.play("mn_music_${1 + Random.nextInt(7)}", 0.7f)
            MatterSim.PETALS -> if (free(k, now, 120)) Sfx.play("gt_leaf_${2 + Random.nextInt(4)}", 0.5f, rate(0.95f, 1.15f))
            MatterSim.HOP -> if (free(k, now, 250)) { Sfx.play("mn_home_${1 + Random.nextInt(4)}", 0.5f, rate(1.1f, 1.4f)); Haptics.light() }
            MatterSim.RAIN -> Sfx.play("gz_watered", 0.5f, 0.85f)
        }
    }

    /** [flowing] : matières qui coulent, un bit chacune. À appeler une fois par image. */
    fun flow(flowing: Int, now: Long) {
        fun on(m: Matter) = flowing and (1 shl m.ordinal) != 0
        val want = if (on(Matter.WATER)) 0.30f else 0f
        level += (want - level) * 0.18f
        if (want > 0f && water == 0) water = Sfx.loop("bt_spray", 0.02f, 0.72f)
        if (water != 0) { if (want == 0f && level < 0.01f) { Sfx.stopStream(water); water = 0 } else Sfx.setStreamVolume(water, level) }
        if (now >= nextGrain) {
            // le sable chuinte, la neige à peine, le givre tinte
            if (on(Matter.SAND) || on(Matter.RAINBOW) || on(Matter.SPOON)) { Sfx.play("gt_leaf_${2 + Random.nextInt(4)}", 0.13f, rate(1.4f, 1.9f)); nextGrain = now + 85 }
            else if (on(Matter.SNOW)) { Sfx.play("gt_leaf_${2 + Random.nextInt(4)}", 0.05f, rate(0.6f, 0.8f)); nextGrain = now + 150 }
            else if (on(Matter.FROST)) { Sfx.play("mn_games_${1 + Random.nextInt(4)}", 0.16f, rate(1.3f, 1.8f)); nextGrain = now + 210 }
            else if (on(Matter.LAVA)) { Sfx.play("mn_create_${1 + Random.nextInt(4)}", 0.20f, rate(0.5f, 0.65f)); nextGrain = now + 190 }
            else if (on(Matter.SEEDS)) { Sfx.play("gt_leaf_${2 + Random.nextInt(4)}", 0.16f, rate(1.7f, 2f)); nextGrain = now + 120 }
        }
    }
    fun drain() { Sfx.play("gz_watered", 0.6f, 0.6f) }
    fun stop() { Sfx.stopStream(water); water = 0; level = 0f }
}
