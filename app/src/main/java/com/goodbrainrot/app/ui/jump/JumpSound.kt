package com.goodbrainrot.app.ui.jump

import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.random.Random

/** Les sons propres à la grenouille sauteuse (scripts/make_jump_sounds.py). Faux tant qu'ils n'ont pas été écoutés et acceptés : le jeu garde les anciens. */
internal const val JUMP_SOUNDS_NEW = false

/** Ce que le son a besoin de savoir à chaque image ; écrit par le fil du dessin, lu par celui de l'interface. */
internal class JumpAir {
    @Volatile var phase = JumpPhase.READY
    @Volatile var vy = 0f
    /** Hauteur, en nuages. */
    @Volatile var height = 0f
    /** De combien la grenouille est passée sous le dernier nuage atteint (négatif : au-dessus). */
    @Volatile var under = 0f
}

/** Là où sortent les sons ; [play] rend 0 si rien n'a pu jouer. */
internal interface JumpDesk {
    fun play(key: String, volume: Float, rate: Float, priority: Int, loop: Boolean): Int
    fun volume(id: Int, volume: Float)
    fun rate(id: Int, rate: Float)
    fun stop(id: Int)
}

/**
 * Quel son, quand, à quelle force : tout est décidé ici, sans Android (vérifié par JumpSoundTest). Le temps est en secondes.
 * Un saut ordinaire, c'est un coussin (« land ») puis un élan (« push »), six prises chacun, plus ou moins forts selon la chute.
 * Chaque nuage gagné ajoute une note de la gamme de la musique ; la série la fait monter, un appui bien au centre l'harmonise,
 * et tous les quatre nuages les cordes s'ouvrent.
 */
internal class JumpEar(private val desk: JumpDesk, private val rnd: Random = Random.Default) {
    private class Later(val at: Float, val key: String, val volume: Float, val rate: Float, val priority: Int)
    /** Un son tenu, dont le volume rejoint [want] sans à-coup. */
    private inner class Held(val key: String, val priority: Int, val pace: Float) {
        var id = 0; var volume = 0f; var want = 0f; private var told = 0f; private var tone = 1f; private var tried = -9f
        fun follow(now: Float, dt: Float) {
            volume += (want - volume) * min(1f, dt * pace)
            if (want <= 0f && volume < 0.012f) { if (id != 0) { desk.volume(id, 0f); dying.add(id); id = 0 }; volume = 0f; return }
            if (id == 0) { if (now - tried < 0.25f) return; tried = now; told = volume; id = desk.play(key, volume, tone, priority, true); return }
            // (le mélangeur n'est dérangé que si l'oreille peut entendre la différence)
            if (abs(volume - told) > 0.065f * max(volume, told)) { told = volume; desk.volume(id, volume) }
        }
        fun tone(r: Float) { if (abs(r - tone) > 0.015f) { tone = r; if (id != 0) desk.rate(id, r) } }
        fun drop() { if (id != 0) { desk.volume(id, 0f); dying.add(id) }; id = 0; volume = 0f; want = 0f }
    }
    private val dying = ArrayList<Int>(); private val later = ArrayList<Later>(); private val ringing = ArrayDeque<Pair<Int, Float>>(); private val last = HashMap<String, Int>()
    private val meadow = Held("meadow", 2, 1.6f); private val wind = Held("wind", 2, 5f); private val shimmer = Held("shimmer", 2, 0.8f); private val rush = Held("rush", 3, 9f)
    private val held = listOf(meadow, wind, shimmer, rush)
    private var clock = 0f; private var phase = JumpPhase.READY; private var best = 0; private var fuel = 0; private var flown = 0; private var idle = 0
    private var falling = 0; private var fallen = 1f; private var finale = 0; private var croaked = -99f; private var gulped = -9f
    /** Nuages gagnés à la suite, sans rebondir deux fois sur place ni tomber. */
    var series = 0; private set

    private fun near() = 0.97f + 0.06f * rnd.nextFloat()
    private fun play(key: String, volume: Float, rate: Float = 1f, priority: Int = 1): Int {
        val id = desk.play(key, volume.coerceIn(0f, 1f), rate, priority, false)
        // dans la fusée les notes se bousculent : la plus ancienne, presque éteinte, laisse sa place
        if (id != 0 && key.startsWith("note_")) {
            while (ringing.isNotEmpty() && clock - ringing.first().second > NOTE) ringing.removeFirst()
            ringing.addLast(id to clock); if (ringing.size > RINGING) { val old = ringing.removeFirst().first; desk.volume(old, 0f); dying.add(old) }
        }
        return id
    }
    private fun soon(wait: Float, key: String, volume: Float, rate: Float = 1f, priority: Int = 1) { later.add(Later(clock + wait, key, volume, rate, priority)) }
    /** Une prise parmi [n], jamais deux fois de suite la même. */
    private fun take(family: String, n: Int): String { var k = 1 + rnd.nextInt(n); if (k == last[family]) k = k % n + 1; last[family] = k; return "${family}_$k" }
    /** Le degré [d] de la gamme : la note enregistrée la plus proche, à peine transposée. */
    private fun note(d: Int, volume: Float, wait: Float = 0f) {
        val half = degree(d); val k = ROOTS.indices.minByOrNull { abs(ROOTS[it] - half) }!!; val r = 2f.pow((half - ROOTS[k]) / 12f)
        if (wait > 0f) soon(wait, "note_${k + 1}", volume, r) else play("note_${k + 1}", volume, r)
    }
    /** La grenouille parle peu : jamais deux fois en [CROAK] secondes, sauf si [must]. */
    private fun croak(k: Int, volume: Float, wait: Float, must: Boolean = false) { if (!must && clock + wait - croaked < CROAK) return; croaked = clock + wait; soon(wait, "frog_$k", volume, near(), 2) }

    fun start(now: Float) {
        hush(); clock = now; croaked = -99f; gulped = -9f; series = 0; best = 0; fuel = 0; flown = 0; idle = 0; phase = JumpPhase.READY
        play(take("push", 6), 0.9f); for (k in 0..2) note(k, 0.55f, 0.02f + 0.10f * k); croak(1 + rnd.nextInt(2), 0.55f, 0.42f, true)
    }

    fun hear(e: JumpEvent, now: Float) {
        clock = now
        when (e) {
            is JumpEvent.Land -> land(e)
            JumpEvent.Blast -> { hold(); fuel = 0; flown = 0; play("blast", 0.76f, 1f, 3); croak(5, 0.60f, 0.22f, true) }
            is JumpEvent.Zoom -> { best = e.step; if (flown % 2 == 0) play(take("puff", 2), 0.55f, 0.92f + 0.05f * flown, 0); note(1 + flown, 0.62f + 0.03f * flown); flown++ }
            is JumpEvent.Star -> if (phase == JumpPhase.ZOOM) { if (now - gulped > 0.4f) { gulped = now; play("star_${1 + rnd.nextInt(4)}", 0.42f) } } else { if (fuel < JumpWorld.FUEL) fuel++; play(take("lick", 3), 0.70f, near()); play("star_$fuel", 0.66f + 0.02f * fuel, 1f, 2) }
            is JumpEvent.Spring -> { play(take("spring", 2), 0.86f, 1f, 3); croak(1 + rnd.nextInt(2), 0.60f, 0.40f) }
            is JumpEvent.Station -> play("station", 0.80f, 1f, 3)
            is JumpEvent.Caught -> { hold(); series = 0; idle = 0; play("caught", 0.95f, 1f, 3); croak(5, 0.62f, 0.05f, true) }
            is JumpEvent.Over -> { hold(); finale = play(if (e.moon) "moon" else "chute", if (e.moon) 0.95f else 0.85f, 1f, 3); if (e.moon) croak(2, 0.42f, 4.3f, true) }
        }
    }

    private fun land(e: JumpEvent.Land) {
        hold(); val hard = (e.speed / FASTEST).coerceIn(0.3f, 1f); val missed = e.cloud.step < best; val springs = e.fresh && e.cloud.kind == CloudKind.SPRING
        if (e.fresh) { best = e.cloud.step; series++; idle = 0 } else if (++idle > 1 || missed) series = 0
        // rebondir sur place, longtemps : de plus en plus discret
        val calm = max(0.72f, 1f - 0.05f * idle)
        if (!springs) {
            play(take("land", 6), (0.66f + 0.34f * hard) * calm, (1.10f - 0.16f * hard) * near())
            if (e.cloud.kind != CloudKind.MOON) play(take("push", 6), (0.62f + 0.03f * min(series, 6)) * calm, (0.98f + 0.012f * min(series, 8)) * near())
        }
        if (e.cloud.kind == CloudKind.MELTING && missed) play("melt", 0.80f, near())
        if (missed) croak(6, 0.60f, 0.16f)
        if (!e.fresh) return
        if (e.cloud.kind == CloudKind.MOVING) play("drift", 0.70f, near(), 0)
        val d = climb(series); note(d, 0.62f + 0.03f * min(series, 6))
        if (e.off < CENTRED) note(d + 2, 0.40f, 0.075f)
        if (series % BLOOM == 0 && !springs) play("glow_${min(series / BLOOM, 3)}", 0.66f, 1f, 2)
    }

    /** L'air de la chute s'arrête : on l'éteint en quelques images. */
    private fun hold() { if (falling != 0) { desk.volume(falling, 0f); dying.add(falling); falling = 0 } }

    /** Une image de jeu ; [on] : on a le droit de faire du bruit (ni pause, ni bilan, ni appli en arrière-plan). */
    fun frame(now: Float, a: JumpAir, on: Boolean) {
        val dt = (now - clock).coerceIn(0f, 0.1f); clock = now
        if (dying.isNotEmpty()) { for (id in dying) desk.stop(id); dying.clear() }
        val was = phase; phase = a.phase
        if (!on) { for (h in held) if (h.id != 0) h.drop(); hold(); later.clear(); return }
        if (later.isNotEmpty()) { val due = later.filter { it.at <= now }; later.removeAll(due.toSet()); for (l in due) play(l.key, l.volume, l.rate, l.priority) }
        val h = a.height; val speed = (abs(a.vy) / FASTEST).coerceIn(0f, 1.6f); val flying = phase == JumpPhase.ZOOM; val rest = phase == JumpPhase.OVER || phase == JumpPhase.READY
        // la prairie s'éloigne, le vent suit la vitesse puis s'éteint, les étoiles scintillent
        meadow.want = 0.17f * (1f - h / 9f).coerceIn(0f, 1f)
        wind.want = if (rest) 0f else (0.05f + 0.13f * min(1f, speed)) * (0.7f + 0.05f * h.coerceIn(0f, 8f)) * (1f - 0.65f * ((h - 12f) / 10f).coerceIn(0f, 1f))
        shimmer.want = 0.22f * ((h - 9f) / 9f).coerceIn(0f, 1f)
        val thrust = (a.vy / ROCKET).coerceIn(0f, 1f); rush.want = if (flying) 0.40f + 0.55f * thrust else 0f; if (flying) rush.tone(0.86f + 0.34f * thrust)
        for (x in held) x.follow(now, dt)
        if (was == JumpPhase.ZOOM && !flying) { play("spent", 0.72f, 1f, 2); croak(1, 0.55f, 0.55f) }
        // elle a manqué son nuage : l'air siffle doucement, de plus en plus fort
        if (phase == JumpPhase.PLAY && a.under > 0.45f && a.vy < -2f) { if (falling == 0) { fallen = 0.45f; falling = play("fall", fallen, near(), 2) } else { val v = min(0.95f, 0.45f + 0.18f * a.under); if (v - fallen > 0.04f) { fallen = v; desk.volume(falling, v) } } }
        else if (falling != 0 && phase == JumpPhase.PLAY && a.vy > 0f) hold()
    }

    /** Le bilan s'affiche : [record] ou non, la fin en cours s'efface derrière lui. */
    fun result(record: Boolean) { if (finale != 0) desk.volume(finale, 0.30f); finale = 0; play(if (record) "record" else "glow_2", if (record) 0.90f else 0.72f, 1f, 3) }

    /** Silence : pause, sortie, nouvelle partie. */
    fun hush() { later.clear(); ringing.clear(); for (h in held) { if (h.id != 0) desk.stop(h.id); h.id = 0; h.volume = 0f; h.want = 0f }; if (falling != 0) desk.stop(falling); if (finale != 0) desk.stop(finale); falling = 0; finale = 0; for (id in dying) desk.stop(id); dying.clear() }

    companion object {
        /** Mi bémol, fa, sol, si bémol, do : la musique du jeu est en mi bémol majeur. */
        private val SCALE = intArrayOf(0, 2, 4, 7, 9)
        /** Demi-tons, au-dessus de mi bémol 4, des cinq notes enregistrées. */
        private val ROOTS = intArrayOf(0, 4, 9, 14, 19)
        fun degree(d: Int): Int { val k = d.coerceIn(0, 11); return SCALE[k % 5] + 12 * (k / 5) }
        /** La série monte la gamme, puis danse en haut sans jamais y rester bloquée. */
        fun climb(n: Int): Int = if (n <= 0) 0 else if (n <= 9) n - 1 else 8 - TOP[(n - 10) % TOP.size]
        private val TOP = intArrayOf(1, 3, 2, 0, 1, 4, 2, 0)
        const val RINGING = 5; /** Durée d'une note, en secondes. */ const val NOTE = 1.35f; const val BLOOM = 4; const val CENTRED = 0.34f; const val CROAK = 7f
        /** Vitesse de chute d'un rebond entier, et de la fusée au plus fort. */
        const val FASTEST = 9.5f; const val ROCKET = 12f
    }
}

/** La sortie réelle : les échantillons « jp_ » de [Sfx]. */
internal object JumpSound {
    const val PREFIX = "jp_"
    /** Dans l'ordre où l'on en a besoin : le premier saut, la première étoile, l'air, puis les grands moments. */
    val KEYS: Map<String, Int> get() = linkedMapOf(
        "jp_push_1" to R.raw.sfx_jp_push_1, "jp_land_1" to R.raw.sfx_jp_land_1, "jp_land_2" to R.raw.sfx_jp_land_2, "jp_note_1" to R.raw.sfx_jp_note_1, "jp_push_2" to R.raw.sfx_jp_push_2, "jp_note_2" to R.raw.sfx_jp_note_2,
        "jp_land_3" to R.raw.sfx_jp_land_3, "jp_push_3" to R.raw.sfx_jp_push_3, "jp_land_4" to R.raw.sfx_jp_land_4, "jp_push_4" to R.raw.sfx_jp_push_4, "jp_land_5" to R.raw.sfx_jp_land_5, "jp_push_5" to R.raw.sfx_jp_push_5,
        "jp_land_6" to R.raw.sfx_jp_land_6, "jp_push_6" to R.raw.sfx_jp_push_6, "jp_frog_1" to R.raw.sfx_jp_frog_1, "jp_frog_2" to R.raw.sfx_jp_frog_2, "jp_lick_1" to R.raw.sfx_jp_lick_1, "jp_star_1" to R.raw.sfx_jp_star_1,
        "jp_note_3" to R.raw.sfx_jp_note_3, "jp_lick_2" to R.raw.sfx_jp_lick_2, "jp_lick_3" to R.raw.sfx_jp_lick_3, "jp_fall" to R.raw.sfx_jp_fall, "jp_caught" to R.raw.sfx_jp_caught, "jp_frog_5" to R.raw.sfx_jp_frog_5,
        "jp_wind" to R.raw.sfx_jp_wind, "jp_meadow" to R.raw.sfx_jp_meadow, "jp_star_2" to R.raw.sfx_jp_star_2, "jp_glow_1" to R.raw.sfx_jp_glow_1, "jp_note_4" to R.raw.sfx_jp_note_4, "jp_note_5" to R.raw.sfx_jp_note_5,
        "jp_star_3" to R.raw.sfx_jp_star_3, "jp_star_4" to R.raw.sfx_jp_star_4, "jp_star_5" to R.raw.sfx_jp_star_5, "jp_frog_6" to R.raw.sfx_jp_frog_6, "jp_blast" to R.raw.sfx_jp_blast, "jp_rush" to R.raw.sfx_jp_rush,
        "jp_puff_1" to R.raw.sfx_jp_puff_1, "jp_puff_2" to R.raw.sfx_jp_puff_2, "jp_spent" to R.raw.sfx_jp_spent, "jp_spring_1" to R.raw.sfx_jp_spring_1, "jp_spring_2" to R.raw.sfx_jp_spring_2, "jp_glow_2" to R.raw.sfx_jp_glow_2,
        "jp_drift" to R.raw.sfx_jp_drift, "jp_melt" to R.raw.sfx_jp_melt, "jp_station" to R.raw.sfx_jp_station, "jp_glow_3" to R.raw.sfx_jp_glow_3, "jp_shimmer" to R.raw.sfx_jp_shimmer, "jp_chute" to R.raw.sfx_jp_chute,
        "jp_moon" to R.raw.sfx_jp_moon, "jp_record" to R.raw.sfx_jp_record
    )
    private val ear = JumpEar(object : JumpDesk {
        override fun play(key: String, volume: Float, rate: Float, priority: Int, loop: Boolean) = Sfx.playEx(PREFIX + key, volume, rate, priority, loop)
        override fun volume(id: Int, volume: Float) = Sfx.setStreamVolume(id, volume)
        override fun rate(id: Int, rate: Float) = Sfx.setStreamRate(id, rate)
        override fun stop(id: Int) = Sfx.stopStream(id)
    })
    private fun now() = System.nanoTime().let { if (t0 == 0L) t0 = it; (it - t0) / 1e9f }
    private var t0 = 0L

    fun load() = Sfx.prefer(PREFIX)
    fun start() = ear.start(now())
    fun hear(e: JumpEvent) = ear.hear(e, now())
    fun frame(a: JumpAir, on: Boolean) = ear.frame(now(), a, on && !SoundEngine.muted && !SoundEngine.appPaused)
    fun result(record: Boolean) = ear.result(record)
    fun hush() = ear.hush()
}
