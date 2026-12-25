package com.goodbrainrot.app.ui.mine

import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import kotlin.math.pow
import kotlin.random.Random

/**
 * Ce qu'on entend dans la mine : pour l'instant, des sons que l'appli a déjà (matières de Roulacolle, éboulis, carillons). Les bruits
 * faits exprès attendent d'être écoutés. Une suite de casses monte une gamme, si bien qu'en creusant on joue un air.
 */
internal object MineSounds {
    private val RISE = intArrayOf(0, 2, 4, 7, 9, 12, 9, 7, 12, 4, 7, 9)
    private val SCALE = doubleArrayOf(523.25, 587.33, 659.26, 783.99, 880.0, 1046.5, 1174.66, 1318.51, 1567.98, 1760.0)
    /** Durée d'un coup de chaque outil (ms). */
    private val BEAT = longArrayOf(118, 92, 128, 84, 100)
    private var lastBeat = 0L; private var lastLoad = 0L; private var lastBreak = 0L; private var loads = 0; private val last = HashMap<String, Int>()

    fun load() = Sfx.prefer("rl_", "debris", "vv_land")
    private fun rate(half: Int) = 2f.pow(half / 12f)
    private fun some(family: String, volume: Float, rate: Float) { var n = 1 + Random.nextInt(3); if (n == last[family]) n = n % 3 + 1; last[family] = n; Sfx.playEx("rl_${family}_$n", volume, rate.coerceIn(0.5f, 2f)) }
    fun note(k: Int, volume: Float = 0.4f, ms: Int = 260) = SoundEngine.playXylo(SCALE[k.coerceIn(0, SCALE.size - 1)], ms, volume)

    /** L'outil martèle la roche. */
    fun work(now: Long, tool: Int) { if (now - lastBeat < BEAT[tool]) return; lastBeat = now; Sfx.playEx("vv_land", 0.16f + 0.02f * tool, 1.55f - 0.10f * tool + 0.18f * Random.nextFloat(), priority = 0) }
    fun crack() { some("wood", 0.30f, 0.62f + 0.12f * Random.nextFloat()) }
    fun burst(now: Long, rock: Rock, streak: Int, times: Int) {
        val quick = now - lastBreak < 90; lastBreak = now; if (!quick) Sfx.playEx("debris", 0.34f + 0.05f * times, (if (rock == Rock.HARD) 0.82f else 1.05f) + 0.14f * Random.nextFloat())
        some("wood", if (quick) 0.25f else 0.50f, (if (rock == Rock.HARD) 0.55f else 0.72f) * rate(RISE[streak % RISE.size]) * 0.8f)
        if (rock == Rock.VEIN) some("glass", 0.62f, rate(RISE[streak % RISE.size])) else if (rock == Rock.ORE) some("metal", 0.55f, rate(RISE[streak % RISE.size]))
    }
    fun load(now: Long, kind: Int) { if (now - lastLoad < 55) return; if (now - lastLoad > 900) loads = 0; lastLoad = now; val r = rate(RISE[loads++ % RISE.size]); if (kind == Piece.STONE) some("wood", 0.20f, r * 0.9f) else if (kind == Piece.GOLD) some("metal", 0.30f, r) else some("pearl", 0.36f, r) }
    fun streak(times: Int) { SoundEngine.playSweep(300.0 + 60 * times, 900.0 + 160 * times, 260, 0.24f); note(times + 2, 0.42f, 320); note(times + 4, 0.34f, 420) }
}
