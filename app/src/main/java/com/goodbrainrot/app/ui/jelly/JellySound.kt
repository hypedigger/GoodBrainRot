package com.goodbrainrot.app.ui.jelly

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.SystemClock
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.Animals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

/** Clé (cri, nom) de chaque animal en gelée, dans l'ordre de [JKind]. */
internal val JELLY_KEYS = listOf("duck", "frog", "elephant", "pig", "lion", "owl", "bear")
private val SAY = listOf(R.string.jelly_say_duck, R.string.jelly_say_frog, R.string.jelly_say_elephant, R.string.jelly_say_pig, R.string.jelly_say_lion, R.string.jelly_say_owl, R.string.jelly_say_bear)

/** La phrase d'un but, à lire et à écouter. */
internal fun goalText(g: JGoal): Int = when (g.type) {
    JGoalType.ANIMAL -> SAY[g.kind]; JGoalType.ICE -> R.string.jelly_say_ice; JGoalType.HONEY -> R.string.jelly_say_honey
    JGoalType.BALLOON -> R.string.jelly_say_balloon; JGoalType.EGG -> R.string.jelly_say_egg; JGoalType.POWER -> R.string.jelly_say_power
}

/**
 * Les sons du jeu, tous déjà dans l'appli : bulles et gouttes pour la gelée, clochettes pour les récompenses, et les
 * vrais cris des animaux, coupés court pour rester agréables quand ils reviennent souvent.
 */
internal class JellySound(private val context: Context, private val scope: CoroutineScope) {
    private val pool = SoundPool.Builder().setMaxStreams(2).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
    private val ready = HashSet<Int>()
    private val cries: List<Int>
    private var lastCry = 0L; private var lastBurst = 0L; private var lastLand = 0L; private var burstsNow = 0
    private var speech: Job? = null

    init {
        pool.setOnLoadCompleteListener { _, id, status -> if (status == 0) synchronized(ready) { ready.add(id) } }
        cries = JELLY_KEYS.map { k -> try { context.assets.openFd("sounds/$k.ogg").use { pool.load(it, 1) } } catch (_: Exception) { 0 } }
        if (JELLY_SOUNDS_NEW) Sfx.prefer(JellySfx.PREFIX) else Sfx.prefer("mn_create", "mn_home", "gz_combo", "gz_splat", "gz_done", "gz_gold", "mn_boom_games", "mn_recog")
    }

    /** Le cri de l'animal, 1,2 s au plus, en s'éteignant doucement. */
    fun cry(kind: Int, volume: Float = 0.7f, gap: Long = 900L) {
        if (kind !in cries.indices || SoundEngine.muted || SoundEngine.appPaused) return
        val now = SystemClock.uptimeMillis(); if (now - lastCry < gap) return
        val id = cries[kind]; if (id == 0 || synchronized(ready) { id !in ready }) return
        lastCry = now
        val v = if (Tts.isSpeaking) volume * 0.35f else volume
        val s = pool.play(id, v, v, 1, 0, 1f); if (s == 0) return
        scope.launch { delay(850); for (i in 7 downTo 0) { pool.setVolume(s, v * i / 8f, v * i / 8f); delay(45) }; pool.stop(s) }
    }
    fun name(kind: Int) { if (kind in JELLY_KEYS.indices) Animals.byKey(JELLY_KEYS[kind])?.let { Tts.speak(context.getString(it.nameRes)) } }

    private fun bloup(rate: Float, vol: Float) { Sfx.play("mn_create_${1 + Random.nextInt(4)}", vol, rate * (0.96f + Random.nextFloat() * 0.08f)) }

    private val ear = JellyEar { key, volume, rate, priority -> JellySfx.play(key, volume, rate, priority) }
    private val born = SystemClock.uptimeMillis()

    fun play(e: JEvent) {
        if (JELLY_SOUNDS_NEW) {
            ear.hear(e, (SystemClock.uptimeMillis() - born) / 1000f)
            // (les vrais cris restent ceux d'avant, aux mêmes moments)
            when (e.type) { JEvent.BURST -> if (e.b in 0..6) cry(e.b, 0.42f, 1600L); JEvent.GOAL_DONE -> cry(e.b, 0.8f, 0L); JEvent.POKE -> cry(e.a, 0.6f, 500L) }
            return
        }
        when (e.type) {
            JEvent.GRAB -> bloup(1.25f, 0.45f)
            JEvent.SWAP -> Sfx.play("gz_swish_2", 0.30f, 1.3f)
            JEvent.REFUSE -> bloup(0.72f, 0.40f)
            JEvent.BURST -> {
                // la gelée qui éclate : une bulle de plus en plus aiguë au fil de la cascade, et un petit bruit mouillé
                val now = SystemClock.uptimeMillis(); if (now - lastBurst > 45L) { burstsNow = 0; lastBurst = now }
                if (burstsNow++ < 1) { SoundEngine.playBubblePopRising(minOf(e.a * 2, 12)); Sfx.play("gz_splat_${2 + Random.nextInt(4)}", 0.32f, 1.25f + 0.06f * minOf(e.a, 8)) }
                if (e.b in 0..6) cry(e.b, 0.42f, 1600L)
            }
            JEvent.COMBO -> Sfx.playEx("gz_combo${(e.a + 1).coerceIn(3, 8)}", 0.70f, 1f, 3)
            JEvent.BORN -> { Sfx.playEx("gz_gold", 0.75f, 1.05f, 2); if (e.a == JPower.STAR) SoundEngine.playMagic() }
            JEvent.BLAST -> when (e.a) { JPower.PUFF -> Sfx.playEx("mn_boom_games", 0.85f, 1.05f, 2); JPower.STAR -> SoundEngine.playSuperStar(); else -> SoundEngine.playWhoosh() }
            JEvent.ICE -> { Sfx.play("gz_bamboo_2", 0.45f, 1.8f); if (e.a == 0) Sfx.play("mn_recog_${1 + Random.nextInt(4)}", 0.8f, 1.15f) }
            JEvent.HONEY -> Sfx.play("gz_splat", 0.45f, 0.72f)
            JEvent.BALLOON -> Sfx.play("mn_home_${1 + Random.nextInt(4)}", 1f, 1f + Random.nextFloat() * 0.2f)
            JEvent.EGG -> { Sfx.play("vv_pick2", 0.7f, 1f); SoundEngine.playDuckCheer() }
            JEvent.GOAL_TICK -> SoundEngine.playXylo(SCALE[(e.a * SCALE.size / (e.b + 1)).coerceIn(0, SCALE.size - 1)], 160, 0.30f)
            JEvent.GOAL_DONE -> { Sfx.playEx("gz_done", 0.85f, 1f, 3); cry(e.b, 0.8f, 0L) }
            JEvent.PARTY -> SoundEngine.playVictory()
            JEvent.SHUFFLE -> Sfx.play("gz_swish_4", 0.6f, 0.8f)
            JEvent.POKE -> { bloup(1.1f, 0.4f); cry(e.a, 0.6f, 500L) }
            JEvent.NODE -> bloup(1.0f, 0.8f)
            JEvent.LOCKED -> bloup(0.6f, 0.5f)
            JEvent.LAND -> { val now = SystemClock.uptimeMillis(); if (now - lastLand > 60L) { lastLand = now; bloup(0.85f, 0.14f) } }
        }
    }

    /** Dit les phrases l'une après l'autre ; ce qui se disait déjà s'arrête. */
    fun say(texts: List<String>, wait: Long = 0L) {
        speech?.cancel()
        speech = scope.launch {
            delay(wait)
            for (t in texts) { if (!Tts.speak(t)) return@launch; delay(350); var n = 0; while (Tts.isSpeaking && n++ < 80) delay(50) }
        }
    }
    fun hush() { speech?.cancel(); Tts.stop() }
    /** Menu pause : la phrase et le cri en cours s'arrêtent. */
    fun quiet() { hush(); pool.autoPause() }
    val talking: Boolean get() = speech?.isActive == true
    fun close() { hush(); pool.release() }

    private companion object { val SCALE = doubleArrayOf(523.25, 587.33, 659.26, 783.99, 880.0, 1046.5, 1174.66, 1318.51, 1567.98) }
}
