package com.goodbrainrot.app.ui.boat

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.HandlerThread
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.Haptics
import com.goodbrainrot.app.audio.PcmDecoder
import com.goodbrainrot.app.audio.SoundEngine
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.min

// ===========================================================================
// « Turbo Glisse » — les sons : enregistrements libres CC0 (Freesound, OpenGameArt, Kenney ; voir CREDITS-ASSETS.md)
// dans res/raw/sfx_bt_*.ogg, décodés UNE fois en PCM puis joués par des AudioTrack statiques (latence faible,
// hauteur réglable à la volée).
//
// Deux boucles (ronron du hors-bord, vague d'étrave) dont le volume et la hauteur suivent le bateau, et des sons
// brefs : départ, saut, retombée, paliers de charge, turbo, bouée, étoile de mer, bulle, tour bouclé.
// Plongée (aucun fichier en plus) : entrée = l'éclaboussure jouée grave, sortie = l'éclaboussure aiguë, passage sous
// une barrière = la bulle grave et douce, perle = l'étoile de mer une quinte au-dessus ; sous l'eau le moteur s'étouffe.
// Le fil de rendu ne fait que poser des drapeaux : un fil audio à part les applique (aucune allocation ni appel
// système audio pendant le dessin). Respecte la coupure du son de l'appli.
// ===========================================================================
internal object BoatSound {
    // sons brefs (un bit de [pending] chacun)
    private const val HOP = 0; private const val LAND = 1; private const val LV1 = 2; private const val LV2 = 3; private const val LV3 = 4
    private const val BOOST = 5; private const val BUMP = 6; private const val LAP = 7; private const val BEST = 8
    private const val STAR = 9; private const val BUBBLE = 10; private const val GO = 11
    private const val DIVE_IN = 12; private const val DIVE_OUT = 13; private const val UNDER = 14; private const val PEARL = 15
    private const val N = 16
    private val RES = intArrayOf(
        R.raw.sfx_bt_hop, R.raw.sfx_bt_splash, R.raw.sfx_bt_levelup, R.raw.sfx_bt_levelup, R.raw.sfx_bt_levelup,
        R.raw.sfx_bt_turbo, R.raw.sfx_bt_bump, R.raw.sfx_bt_lap, R.raw.sfx_bt_best,
        R.raw.sfx_bt_starfish, R.raw.sfx_bt_bubble, R.raw.sfx_bt_start,
        R.raw.sfx_bt_splash, R.raw.sfx_bt_splash, R.raw.sfx_bt_bubble, R.raw.sfx_bt_starfish,
    )
    // fichiers sons brefs à −18 LUFS, boucles à −22 LUFS : gains de lecture
    private val VOL = floatArrayOf(0.55f, 0.62f, 0.55f, 0.58f, 0.62f, 0.62f, 0.72f, 0.62f, 0.66f, 0.50f, 0.62f, 0.55f, 0.70f, 0.66f, 0.42f, 0.56f)
    /** Hauteur fixe de chaque son bref (les paliers : la même note de plus en plus haut, quinte au palier 3). */
    private val RATE = floatArrayOf(1f, 1f, 1.0f, 1.26f, 1.50f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 0.72f, 1.18f, 0.70f, 1.50f)

    private val pending = AtomicInteger(0)
    @Volatile private var starChain = 0
    @Volatile private var pearlChain = 0
    @Volatile private var tUnder = 0f
    @Volatile private var tSpeed = 0f
    @Volatile private var tDrift = 0f
    @Volatile private var tBoost = 0f
    @Volatile private var tLevel = 0
    @Volatile private var boostLv = 1

    /** PCM décodé (mono) : sons brefs 0..N-1, puis moteur et vague d'étrave ; gardé d'une partie à l'autre. */
    private var pcm: Array<PcmDecoder.Pcm>? = null
    private val pcmLock = Any()
    private var session: Session? = null

    // ------------------------------------------------------------------ appels du jeu (fil de rendu)
    fun hop() { post(HOP) }
    fun land() { post(LAND) }
    fun level(lv: Int) { tLevel = lv; post(LV1 + (lv - 1).coerceIn(0, 2)) }
    fun boost(lv: Int) { boostLv = lv; post(BOOST) }
    fun bump() { post(BUMP) }
    fun lap(best: Boolean) { post(if (best) BEST else LAP) }
    /** Coup de corne du départ (le bateau est lâché). */
    fun go() { post(GO) }
    /** Étoile de mer ramassée ; [chain] : rang dans une série rapprochée (la note monte). */
    fun star(chain: Int) { starChain = chain; post(STAR) }
    /** Bulle turbo éclatée : « pop » + le son du turbo de palier 3. */
    fun bubble() { post(BUBBLE); boost(3) }
    /** Le bateau plonge / refait surface / passe sous une barrière. */
    fun diveIn() { post(DIVE_IN) }
    fun diveOut() { post(DIVE_OUT) }
    fun under() { post(UNDER) }
    /** Perle ramassée ; [chain] : rang dans une série rapprochée (la note monte). */
    fun pearl(chain: Int) { pearlChain = chain; post(PEARL) }
    fun update(speedFrac: Float, drift: Float, boost: Float, under: Float) {
        tSpeed = speedFrac; tDrift = drift; tBoost = boost; tUnder = under
        if (drift < 0.5f) tLevel = 0
    }

    private fun post(i: Int) {
        while (true) { val p = pending.get(); if (pending.compareAndSet(p, p or (1 shl i))) return }
    }

    // ------------------------------------------------------------------ cycle de vie (écran)
    @Synchronized fun start(ctx: Context) {
        if (session != null) return
        pending.set(0); tSpeed = 0f; tDrift = 0f; tBoost = 0f; tLevel = 0
        session = Session(ctx.applicationContext)
    }

    @Synchronized fun stop() {
        session?.close(); session = null
        pending.set(0)
    }

    private fun load(ctx: Context): Array<PcmDecoder.Pcm> = synchronized(pcmLock) {
        pcm ?: run {
            val ids = RES + intArrayOf(R.raw.sfx_bt_engine, R.raw.sfx_bt_spray)
            val cache = HashMap<Int, PcmDecoder.Pcm>()
            Array(ids.size) { k -> cache.getOrPut(ids[k]) { PcmDecoder.decode(ctx, ids[k]).mono() } }.also { pcm = it }
        }
    }

    /**
     * Une partie : son propre fil audio et ses propres pistes. Chaque session libère SES pistes, sur SON fil :
     * un retour rapide au premier plan (stop puis start) ne peut pas libérer les pistes de la suivante.
     */
    private class Session(private val ctx: Context) {
        private val thread = HandlerThread("boat-audio").also { it.start() }
        private val handler = Handler(thread.looper)
        @Volatile private var alive = true
        private val shots = arrayOfNulls<AudioTrack>(N)
        private val starAlt = arrayOfNulls<AudioTrack>(1)   // 2e voix de l'étoile : une série rapide ne se coupe pas
        private var starFlip = false
        private val baseSr = IntArray(N + 2)
        private var engine: AudioTrack? = null
        private var spray: AudioTrack? = null
        private var engineVol = 0f; private var sprayVol = 0f; private var engineRate = 0.8f; private var sprayRate = 1f

        private val tick = object : Runnable {
            override fun run() {
                if (!alive) return
                try { apply() } catch (_: Throwable) {}
                handler.postDelayed(this, 16L)
            }
        }

        init {
            handler.post {
                if (!alive) return@post
                try { build() } catch (t: Throwable) { android.util.Log.w("BoatSound", "build failed", t) }
                if (alive) handler.post(tick)
            }
        }

        fun close() {
            alive = false
            handler.post {
                handler.removeCallbacks(tick)
                release()
                thread.quitSafely()
            }
        }

        private fun build() {
            val data = load(ctx)
            for (i in 0 until N + 2) baseSr[i] = data[i].sr
            for (i in 0 until N) shots[i] = track(data[i], false)
            starAlt[0] = track(data[STAR], false)
            engine = track(data[N], true)?.also { it.setVolume(0f); it.playbackRate = (baseSr[N] * engineRate).toInt(); it.play() }
            spray = track(data[N + 1], true)?.also { it.setVolume(0f); it.play() }
            android.util.Log.i("BoatSound", "ready: ${N} shots, engine ${data[N].data.size} smp, spray ${data[N + 1].data.size} smp")
        }

        private fun release() {
            for (i in 0 until N) { try { shots[i]?.release() } catch (_: Throwable) {}; shots[i] = null }
            try { starAlt[0]?.release() } catch (_: Throwable) {}; starAlt[0] = null
            try { engine?.release() } catch (_: Throwable) {}; engine = null
            try { spray?.release() } catch (_: Throwable) {}; spray = null
        }

        private fun fire(tr: AudioTrack, sr: Int, vol: Float, rate: Float) {
            try {
                if (tr.playState == AudioTrack.PLAYSTATE_PLAYING) tr.stop()
                tr.reloadStaticData()
                tr.playbackRate = (sr * rate).toInt()
                tr.setVolume(vol)
                tr.play()
            } catch (_: Throwable) {}
        }

        private fun apply() {
            val silent = SoundEngine.muted || SoundEngine.appPaused
            val p = pending.getAndSet(0)
            if (p != 0) for (i in 0 until N) if (p and (1 shl i) != 0) {
                if (i == STAR || i == UNDER) Haptics.light()
                if (i == BUBBLE || i == PEARL || i == BUMP) Haptics.medium()   // (plongée : le bouton vibre déjà à l'appui)
                if (silent) continue
                var tr = shots[i] ?: continue
                var rate = RATE[i]
                when (i) {
                    BOOST -> rate = 0.86f + 0.10f * boostLv
                    STAR -> {
                        rate = 1f + 0.06f * starChain
                        starFlip = !starFlip
                        if (starFlip) starAlt[0]?.let { tr = it }
                    }
                    PEARL -> rate = 1.5f + 0.08f * pearlChain
                }
                fire(tr, baseSr[i], VOL[i], rate)
            }
            // boucles : volume et hauteur lissés vers leur cible (moteur ~0,72× au ralenti → ~1,6× à fond en turbo)
            // (sous l'eau : moteur étouffé, plus grave ; plus de bruit d'étrave)
            val ev = if (silent) 0f else (0.20f + 0.16f * min(tSpeed, 1.4f) + 0.08f * tBoost) * (1f - 0.55f * tUnder)
            val er = (0.72f + 0.42f * min(tSpeed, 1.6f) + 0.22f * tBoost - 0.08f * tDrift) * (1f - 0.22f * tUnder)
            val sv = if (silent) 0f else (0.06f * min(tSpeed, 1.2f) + tDrift * (0.30f + 0.05f * tLevel)) * (1f - tUnder)
            val sr = 0.90f + 0.10f * min(tSpeed, 1.2f) + 0.06f * tLevel
            engineVol += (ev - engineVol) * 0.14f; sprayVol += (sv - sprayVol) * 0.20f
            engineRate += (er - engineRate) * 0.10f; sprayRate += (sr - sprayRate) * 0.10f
            engine?.let { it.setVolume(engineVol); it.playbackRate = (baseSr[N] * engineRate).toInt() }
            spray?.let { it.setVolume(sprayVol); it.playbackRate = (baseSr[N + 1] * sprayRate).toInt() }
        }

        private fun track(p: PcmDecoder.Pcm, loop: Boolean): AudioTrack? = try {
            val data = p.data
            val t = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(p.sr).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(data.size * 2)
                .build()
            t.write(data, 0, data.size)
            if (loop) t.setLoopPoints(0, data.size, -1)
            t
        } catch (_: Throwable) { null }
    }
}
