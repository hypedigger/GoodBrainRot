package com.goodbrainrot.app.ui.boat

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.HandlerThread
import com.goodbrainrot.app.audio.SoundEngine
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

// ===========================================================================
// « Turbo Glisse » (démo) — les sons, tous synthétisés (aucun fichier), dans l'esprit de SoundEngine.
//
// Deux boucles (ronron du hors-bord, chuintement de la glissade) dont le volume et la hauteur suivent
// le bateau, et des sons brefs : saut, retombée, paliers de charge, turbo, bouée, tour bouclé.
// Le fil de rendu ne fait que poser des drapeaux : un fil audio à part les applique (aucune
// allocation ni appel système audio pendant le dessin). Respecte la coupure du son de l'appli.
// ===========================================================================
internal object BoatSound {
    private const val SR = 44100
    private const val HOP = 0; private const val LAND = 1; private const val LV1 = 2; private const val LV2 = 3; private const val LV3 = 4
    private const val BOOST = 5; private const val BUMP = 6; private const val LAP = 7; private const val BEST = 8
    private const val N = 9
    private val VOL = floatArrayOf(0.50f, 0.55f, 0.55f, 0.58f, 0.62f, 0.60f, 0.50f, 0.55f, 0.60f)

    private val pending = AtomicInteger(0)
    // ramassages : sons échantillonnés de l'appli (Sfx, Kenney CC0 — les mêmes que les glands de Vroum) + vibration
    private const val X_STAR = 1; private const val X_BUBBLE = 2
    private val extra = AtomicInteger(0)
    @Volatile private var starChain = 0
    @Volatile private var tSpeed = 0f
    @Volatile private var tDrift = 0f
    @Volatile private var tBoost = 0f
    @Volatile private var tLevel = 0
    @Volatile private var boostLv = 1

    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private val shots = arrayOfNulls<AudioTrack>(N)
    private var engine: AudioTrack? = null
    private var hiss: AudioTrack? = null
    private var pcm: Array<ShortArray>? = null
    private var engineVol = 0f; private var hissVol = 0f; private var engineRate = 1f; private var hissRate = 1f
    private var running = false

    // ------------------------------------------------------------------ appels du jeu (fil de rendu)
    fun hop() { post(HOP) }
    fun land() { post(LAND) }
    fun level(lv: Int) { tLevel = lv; post(LV1 + (lv - 1).coerceIn(0, 2)) }
    fun boost(lv: Int) { boostLv = lv; post(BOOST) }
    fun bump() { post(BUMP) }
    fun lap(best: Boolean) { post(if (best) BEST else LAP) }
    /** Étoile de mer ramassée ; [chain] : rang dans une série rapprochée (la note monte). */
    fun star(chain: Int) { starChain = chain; extra.getAndUpdate { it or X_STAR } }
    /** Bulle turbo éclatée : « pop » + le son du turbo de palier 3. */
    fun bubble() { extra.getAndUpdate { it or X_BUBBLE }; boost(3) }
    fun update(speedFrac: Float, drift: Float, boost: Float) {
        tSpeed = speedFrac; tDrift = drift; tBoost = boost
        if (drift < 0.5f) tLevel = 0
    }

    private fun post(i: Int) {
        while (true) { val p = pending.get(); if (pending.compareAndSet(p, p or (1 shl i))) return }
    }

    // ------------------------------------------------------------------ cycle de vie (écran)
    @Synchronized fun start() {
        if (running) return
        running = true
        pending.set(0); tSpeed = 0f; tDrift = 0f; tBoost = 0f
        val t = HandlerThread("boat-audio").also { it.start() }
        thread = t
        val h = Handler(t.looper); handler = h
        h.post {
            try { build() } catch (_: Throwable) {}
            h.post(tick)
        }
    }

    @Synchronized fun stop() {
        if (!running) return
        running = false
        val h = handler; val t = thread
        handler = null; thread = null
        h?.post {
            h.removeCallbacks(tick)
            release()
            t?.quitSafely()
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            val h = handler ?: return
            try { apply() } catch (_: Throwable) {}
            h.postDelayed(this, 16L)
        }
    }

    private fun apply() {
        val silent = SoundEngine.muted || SoundEngine.appPaused
        val p = pending.getAndSet(0)
        if (p != 0 && !silent) for (i in 0 until N) if (p and (1 shl i) != 0) {
            val tr = shots[i] ?: continue
            try {
                if (tr.playState == AudioTrack.PLAYSTATE_PLAYING) tr.stop()
                tr.reloadStaticData()
                if (i == BOOST) tr.playbackRate = (SR * (0.86f + 0.10f * boostLv)).toInt()
                tr.setVolume(VOL[i])
                tr.play()
            } catch (_: Throwable) {}
        }
        val x = extra.getAndSet(0)
        if (x and X_STAR != 0) {
            if (!silent && !com.goodbrainrot.app.audio.Sfx.play("vv_pick2", 0.75f, 1f + 0.06f * starChain)) SoundEngine.playCoin(1)
            com.goodbrainrot.app.audio.Haptics.light()
        }
        if (x and X_BUBBLE != 0) {
            if (!silent) SoundEngine.playBubblePop()
            com.goodbrainrot.app.audio.Haptics.medium()
        }
        // boucles : volume et hauteur lissés vers leur cible
        val ev = if (silent) 0f else 0.10f + 0.10f * min(tSpeed, 1.4f) + 0.06f * tBoost
        val er = 0.72f + 0.42f * min(tSpeed, 1.6f) + 0.22f * tBoost - 0.08f * tDrift
        val hv = if (silent) 0f else tDrift * (0.26f + 0.05f * tLevel)
        val hr = 0.92f + 0.14f * tLevel
        engineVol += (ev - engineVol) * 0.14f; hissVol += (hv - hissVol) * 0.20f
        engineRate += (er - engineRate) * 0.10f; hissRate += (hr - hissRate) * 0.10f
        engine?.let { it.setVolume(engineVol); it.playbackRate = (SR * engineRate).toInt() }
        hiss?.let { it.setVolume(hissVol); it.playbackRate = (SR * hissRate).toInt() }
    }

    private fun track(data: ShortArray, loop: Boolean): AudioTrack? = try {
        val t = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(SR).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(data.size * 2)
            .build()
        t.write(data, 0, data.size)
        if (loop) t.setLoopPoints(0, data.size, -1)
        t
    } catch (_: Throwable) { null }

    private fun build() {
        val data = pcm ?: synth().also { pcm = it }
        for (i in 0 until N) shots[i] = track(data[i], false)
        engineVol = 0f; hissVol = 0f; engineRate = 0.8f; hissRate = 1f
        engine = track(data[N], true)?.also { it.setVolume(0f); it.play() }
        hiss = track(data[N + 1], true)?.also { it.setVolume(0f); it.play() }
    }

    private fun release() {
        for (i in 0 until N) { try { shots[i]?.release() } catch (_: Throwable) {}; shots[i] = null }
        try { engine?.release() } catch (_: Throwable) {}; engine = null
        try { hiss?.release() } catch (_: Throwable) {}; hiss = null
    }

    // ------------------------------------------------------------------ synthèse
    private fun toPcm(b: FloatArray, peak: Float): ShortArray {
        var m = 1e-6f
        for (v in b) m = max(m, abs(v))
        val g = peak / m
        return ShortArray(b.size) { (b[it] * g * 32767f).toInt().coerceIn(-32767, 32767).toShort() }
    }

    /** Bruit blanc filtré passe-bande (deux filtres à un pôle), fréquences de coupure variables. */
    private fun noise(n: Int, seed: Long, lo: (Float) -> Float, hi: (Float) -> Float): FloatArray {
        val r = java.util.Random(seed)
        val out = FloatArray(n)
        var lp = 0f; var hp = 0f
        for (i in 0 until n) {
            val u = i.toFloat() / n
            val w = r.nextFloat() * 2f - 1f
            val kl = 1f - exp(-2f * PI.toFloat() * hi(u) / SR)
            val kh = 1f - exp(-2f * PI.toFloat() * lo(u) / SR)
            lp += (w - lp) * kl
            hp += (lp - hp) * kh
            out[i] = lp - hp
        }
        return out
    }

    private fun env(u: Float, attack: Float, power: Float): Float = min(u / attack, 1f) * (1f - u).pow(power)

    private fun tone(out: FloatArray, from: Int, len: Int, f0: Float, f1: Float, amp: Float, decay: Float, bright: Float) {
        var ph = 0f
        for (i in 0 until len) {
            val k = from + i
            if (k >= out.size) break
            val u = i.toFloat() / len
            val f = f0 + (f1 - f0) * u
            ph += 2f * PI.toFloat() * f / SR
            val e = min(i / (SR * 0.004f), 1f) * exp(-decay * u) * min((len - i) / (SR * 0.01f), 1f)
            out[k] += (sin(ph) + bright * sin(2f * ph) * 0.5f + bright * sin(3f * ph) * 0.25f) * e * amp
        }
    }

    private fun synth(): Array<ShortArray> {
        val a = arrayOfNulls<ShortArray>(N + 2)
        // saut : un « hop » qui monte + un souffle d'eau
        run {
            val n = (SR * 0.16f).toInt(); val b = noise(n, 3, { 900f }, { 3000f + 4000f * it })
            for (i in 0 until n) b[i] *= env(i.toFloat() / n, 0.08f, 1.6f) * 0.5f
            tone(b, 0, n, 330f, 760f, 0.8f, 2.2f, 0.25f)
            a[HOP] = toPcm(b, 0.8f)
        }
        // retombée : « plouf »
        run {
            val n = (SR * 0.34f).toInt(); val b = noise(n, 5, { 250f }, { 5200f * (1f - it).pow(1.8f) + 500f })
            for (i in 0 until n) b[i] *= env(i.toFloat() / n, 0.02f, 2.2f)
            tone(b, 0, (SR * 0.12f).toInt(), 170f, 80f, 0.5f, 3f, 0f)
            a[LAND] = toPcm(b, 0.85f)
        }
        // paliers de charge : deux notes qui montent, de plus en plus haut et brillant
        val notes = floatArrayOf(659.3f, 880f, 784f, 1046.5f, 987.8f, 1318.5f)
        for (lv in 0 until 3) {
            val n = (SR * (0.30f + 0.05f * lv)).toInt(); val b = FloatArray(n)
            val half = (SR * 0.07f).toInt()
            tone(b, 0, half * 2, notes[lv * 2], notes[lv * 2], 0.8f, 4f, 0.5f)
            tone(b, half, n - half, notes[lv * 2 + 1], notes[lv * 2 + 1], 1f, 3.2f, 0.5f)
            if (lv >= 1) tone(b, half, n - half, notes[lv * 2 + 1] * 2f, notes[lv * 2 + 1] * 2f, 0.3f, 4f, 0f)
            if (lv == 2) tone(b, half * 2, n - half * 2, notes[5] * 1.5f, notes[5] * 1.5f, 0.35f, 4f, 0f)
            a[LV1 + lv] = toPcm(b, 0.8f)
        }
        // turbo : souffle qui s'ouvre + note qui s'envole
        run {
            val n = (SR * 0.62f).toInt(); val b = noise(n, 9, { 300f + 900f * it }, { 1500f + 7000f * it })
            for (i in 0 until n) b[i] *= env(i.toFloat() / n, 0.12f, 1.3f) * 0.9f
            tone(b, 0, n, 220f, 700f, 0.55f, 1.6f, 0.7f)
            tone(b, 0, (SR * 0.2f).toInt(), 523f, 1046f, 0.35f, 3f, 0.3f)
            a[BOOST] = toPcm(b, 0.85f)
        }
        // bouée : « boïng » mou
        run {
            val n = (SR * 0.24f).toInt(); val b = FloatArray(n)
            tone(b, 0, n, 250f, 135f, 1f, 3.4f, 0.3f)
            tone(b, 0, n, 380f, 300f, 0.3f, 5f, 0f)
            a[BUMP] = toPcm(b, 0.8f)
        }
        // tour bouclé : carillon ; meilleur tour : carillon plus long qui monte d'une octave
        for (best in 0 until 2) {
            val seq = if (best == 0) floatArrayOf(784f, 1046.5f, 1318.5f) else floatArrayOf(784f, 1046.5f, 1318.5f, 1568f, 2093f)
            val step = (SR * 0.085f).toInt()
            val n = step * seq.size + (SR * 0.45f).toInt(); val b = FloatArray(n)
            for (k in seq.indices) {
                tone(b, k * step, n - k * step, seq[k], seq[k], 0.8f, 5f, 0.35f)
                tone(b, k * step, n - k * step, seq[k] * 2.005f, seq[k] * 2.005f, 0.18f, 7f, 0f)
            }
            a[LAP + best] = toPcm(b, 0.8f)
        }
        // ronron du hors-bord : harmoniques d'un petit moteur (56 explosions par seconde), boucle d'une seconde
        run {
            val n = SR; val b = FloatArray(n)
            val f0 = 56f
            for (i in 0 until n) {
                val t = i.toFloat() / SR
                var s = 0f
                for (h in 1..14) {
                    val body = if (h in 3..8) 1.25f else 0.8f           // caisse du capot
                    s += sin(2f * PI.toFloat() * f0 * h * t + h * 1.7f) * body / h.toFloat().pow(0.85f)
                }
                val put = 0.72f + 0.28f * sin(2f * PI.toFloat() * 7f * t)      // petit « teuf-teuf »
                b[i] = s * put
            }
            val fade = SR / 20
            val w = noise(n + fade, 13, { 500f }, { 2600f })
            for (i in 0 until n) {
                var v = w[i]
                if (i < fade) { val k = i.toFloat() / fade; v = v * k + w[n + i] * (1f - k) }
                b[i] += v * 1.6f
            }
            a[N] = toPcm(b, 0.55f)
        }
        // chuintement de la glissade : eau qui fuse, bouillonnante ; boucle d'une seconde et demie raccordée
        run {
            val n = SR * 3 / 2; val fade = SR / 8
            val w = noise(n + fade, 17, { 1400f }, { 9000f })
            val b = FloatArray(n)
            for (i in 0 until n) {
                val t = i.toFloat() / SR
                val bub = 0.74f + 0.16f * sin(2f * PI.toFloat() * 6f * t) + 0.10f * sin(2f * PI.toFloat() * 14f * t + 1f)
                var v = w[i]
                if (i < fade) { val k = i.toFloat() / fade; v = v * k + w[n + i] * (1f - k) }
                b[i] = v * bub
            }
            a[N + 1] = toPcm(b, 0.7f)
        }
        @Suppress("UNCHECKED_CAST")
        return a as Array<ShortArray>
    }
}
