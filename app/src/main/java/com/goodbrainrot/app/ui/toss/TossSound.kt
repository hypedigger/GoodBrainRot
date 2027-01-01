package com.goodbrainrot.app.ui.toss

import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random

/** Les sons propres au lancer du yéti (scripts/make_yeti_jelly_sounds.py). Faux tant qu'ils n'ont pas été écoutés et acceptés : le jeu garde les anciens. */
internal const val YETI_SOUNDS_NEW = true

/** Ce que le son a besoin de savoir à chaque image ; écrit par le fil du dessin, lu par celui de l'interface. */
internal class TossAir {
    @Volatile var phase = TossPhase.READY
    /** Combien de fois la boule a jailli de son tremplin. */
    @Volatile var pops = 0
    @Volatile var speed = 0f
    /** Elle roule (0 non, 1 sur la neige, 2 sur la glace), et sa taille. */
    @Volatile var roll = 0
    @Volatile var radius = TossWorld.R0
    /** Personne ne l'a frappée : elle est retombée sur le tremplin ; [missed] : le yéti a frappé dans le vide. */
    @Volatile var down = false
    @Volatile var missed = false
    /** L'étoile du record vient d'être dépassée. */
    @Volatile var star = false
}

/** Là où sortent les sons ; [play] rend 0 si rien n'a pu jouer. */
internal interface TossOut {
    fun play(key: String, volume: Float, rate: Float, priority: Int, loop: Boolean): Int
    fun volume(id: Int, volume: Float)
    fun rate(id: Int, rate: Float)
    fun stop(id: Int)
}

/**
 * Quel son, quand, à quelle force : tout est décidé ici, sans Android (vérifié par TossSoundTest). Le temps est en secondes.
 * Le tremplin fait jaillir la boule, la massue fend l'air (son plus fort tombe pile sur le choc), la neige claque ; puis l'air siffle
 * selon la vitesse, chaque rebond pèse son poids, et la boule crisse en roulant jusqu'au fanion planté.
 */
internal class TossEar(private val out: TossOut, private val rnd: Random = Random.Default) {
    private class Later(val at: Float, val key: String, val volume: Float, val rate: Float, val priority: Int)
    /** Un son tenu, dont le volume rejoint [want] sans à-coup. */
    private inner class Held(var key: String, val pace: Float) {
        var id = 0; var volume = 0f; var want = 0f; private var told = 0f; private var tone = 1f; private var toned = 1f; private var tried = -9f; private var sent = -9f
        fun follow(now: Float, dt: Float) {
            volume += (want - volume) * min(1f, dt * pace)
            if (want <= 0f && volume < 0.012f) { drop(); return }
            if (id == 0) { if (now - tried < 0.25f) return; tried = now; told = volume; toned = tone; id = out.play(key, volume, tone, 2, true); return }
            // (le mélangeur n'est dérangé que si l'oreille peut entendre la différence, et pas à chaque image)
            if (now - sent < 0.045f) return
            if (abs(volume - told) > 0.07f * max(volume, told)) { told = volume; sent = now; out.volume(id, volume) }
            if (abs(tone - toned) > 0.02f) { toned = tone; sent = now; out.rate(id, tone) }
        }
        fun tone(r: Float) { tone = r }
        // muet d'abord, arrêté à l'image suivante : aucun clic
        fun drop() { if (id != 0) { out.volume(id, 0f); dying.add(id) }; id = 0; volume = 0f }
    }
    private val dying = ArrayList<Int>(); private val later = ArrayList<Later>(); private val last = HashMap<String, Int>()
    private val air = Held("air", 1.2f); private val rush = Held("rush", 7f); private val roll = Held("roll", 9f); private val glide = Held("glide", 9f)
    private val held = listOf(air, rush, roll, glide)
    private var clock = 0f; private var phase = TossPhase.READY; private var pops = 0; private var waits = 0; private var drums = 0; private var star = false; private var down = false; private var landed = -9f

    private fun near(by: Float = 0.03f) = 1f - by + 2f * by * rnd.nextFloat()
    private fun play(key: String, volume: Float, rate: Float = 1f, priority: Int = 1) = out.play(key, volume.coerceIn(0f, 1f), rate, priority, false)
    private fun soon(wait: Float, key: String, volume: Float, rate: Float = 1f, priority: Int = 1) { later.add(Later(clock + wait, key, volume, rate, priority)) }
    /** Une prise parmi [n], jamais deux fois de suite la même. */
    private fun take(family: String, n: Int): String { var k = 1 + rnd.nextInt(n); if (k == last[family]) k = k % n + 1; last[family] = k; return "${family}_$k" }

    /** Le lieu : le sable et la poussière de Lune ont leurs propres bruits (scripts/make_yeti_place_sounds.py). Sur la Lune il n'y a pas d'air : rien ne siffle. */
    var place = TossPlace.SNOW
    private val sand get() = place == TossPlace.BEACH; private val moon get() = place == TossPlace.MOON

    fun start(now: Float) { hush(); clock = now; pops = 0; waits = 0; star = false; down = false; phase = TossPhase.READY; play("start", 0.85f, 1f, 2) }

    /** [step] : le rang du panneau dépassé, 0 pour le premier. */
    fun hear(e: TossEvent, step: Int, now: Float) {
        clock = now
        when (e) {
            is TossEvent.Hit -> {
                waits = 0; drums = 0; star = false
                if (e.quality > PERFECT) { play(take("perfect", 2), 1f, near(), 3); soon(0.22f, take("joy", 2), 0.80f, near(), 2) }
                else play(take("hit", 4), 0.78f + 0.20f * e.quality, (0.92f + 0.08f * e.quality) * near(0.02f), 3)
            }
            TossEvent.Whiff -> { play(take("swing", 3), 0.85f, 0.94f, 2); soon(0.42f, take("oops", 2), 0.75f, near(), 2) }
            // plus la boule a grossi, plus elle est grave et lourde ; les rebonds serrés de la fin se font petits
            is TossEvent.Bounce -> { val f = e.force; val close = if (now - landed < 0.28f) 0.7f else 1f; landed = now; play(take(if (sand) "yb_bounce" else if (moon) "ym_bounce" else "bounce", 5), (0.34f + 0.66f * sqrt(f)) * close, (1.16f - 0.18f * grown - 0.06f * f) * near(0.02f), 2) }
            is TossEvent.Drum -> { drums = min(3, drums + 1); if (moon) play(take("ym_crater", 2), 1f, near(), 3) else play("drum_$drums", 0.95f, 1f, 3) }
            is TossEvent.Drift -> play(take(if (sand) "yb_castle" else if (moon) "ym_crater" else "drift", 2), if (moon) 0.70f else 0.95f, near(), 2)
            TossEvent.Puff -> play(take("puff", 2), 0.90f, near(), 2)
            is TossEvent.Post -> { val half = climb(step); val k = ROOTS.indices.minByOrNull { abs(ROOTS[it] - half) }!!; play("post_${k + 1}", 0.62f, 2f.pow((half - ROOTS[k]) / 12f)) }
            is TossEvent.Stop -> { roll.want = 0f; glide.want = 0f; play(if (e.farthest) "stop_2" else if (first) "stop_1" else "stop_3", 0.90f, 1f, 3); first = false }
            TossEvent.Done -> {}
        }
    }
    private var grown = 0f; private var first = true

    /** Une image de jeu ; [on] : on a le droit de faire du bruit (ni pause, ni bilan, ni appli en arrière-plan). */
    fun frame(now: Float, a: TossAir, on: Boolean) {
        val dt = (now - clock).coerceIn(0f, 0.1f); clock = now
        if (dying.isNotEmpty()) { for (id in dying) out.stop(id); dying.clear() }
        val was = phase; phase = a.phase
        grown = ((a.radius - TossWorld.R0) / (TossWorld.R1 - TossWorld.R0)).coerceIn(0f, 1f)
        if (!on) { for (h in held) h.drop(); later.clear(); pops = a.pops; return }
        if (later.isNotEmpty()) { val due = later.filter { it.at <= now }; later.removeAll(due.toSet()); for (l in due) play(l.key, l.volume, l.rate, l.priority) }
        // la boule jaillit encore et encore tant qu'on ne touche pas : de plus en plus discrète
        if (a.pops != pops) { pops = a.pops; if (phase == TossPhase.WIND) { play(take("spring", 3), max(0.42f, 0.90f - 0.14f * waits), near(0.02f)); waits++ } }
        if (a.down && !down) play(take("plop", 2), if (a.missed) 0.85f else max(0.25f, 0.55f - 0.10f * waits), near())
        down = a.down
        if (phase == TossPhase.SWING && was != TossPhase.SWING) { play(take("swing", 3), 0.80f, near(0.02f), 2); play(take("heave", 3), 0.62f, near(), 2) }
        if (a.star && !star) play("star", 0.85f, 1f, 3)
        star = a.star
        roll.key = if (sand) "yb_roll" else if (moon) "ym_roll" else "roll"
        val flying = phase == TossPhase.FLY; val v = (a.speed / TossWorld.SPEED).coerceIn(0f, 1.2f)
        air.want = if (phase == TossPhase.DONE || moon) 0f else 0.30f
        rush.want = if (flying && a.roll == 0 && !moon) 0.62f * v * v else 0f; if (flying) rush.tone(0.80f + 0.40f * v)
        val rub = min(1f, a.speed / 8f)
        roll.want = if (flying && (a.roll == 1 || (a.roll == 2 && (sand || moon)))) 0.20f + 0.62f * rub else 0f; roll.tone((0.92f + 0.24f * rub) * (1.10f - 0.24f * grown))
        glide.want = if (flying && a.roll == 2 && !sand && !moon) 0.25f + 0.60f * rub else 0f; glide.tone(0.88f + 0.26f * rub)
        for (h in held) h.follow(now, dt)
    }

    /** Le bilan s'affiche : une cadence tranquille, ou le cor et tout l'orchestre pour un record. */
    fun result(record: Boolean) { first = true; play(if (record) "record" else "end", if (record) 1f else 0.90f, 1f, 3) }

    /** Silence : pause, sortie, nouvelle partie. */
    fun hush() { first = true; later.clear(); for (h in held) { if (h.id != 0) out.stop(h.id); h.id = 0; h.volume = 0f; h.want = 0f }; for (id in dying) out.stop(id); dying.clear() }

    companion object {
        /** Le même seuil que l'ancien cri de joie. */
        const val PERFECT = 0.85f
        /** Sol, la, si, ré, mi : la musique du jeu est en sol majeur. Demi-tons des quatre lames enregistrées, au-dessus de sol 4. */
        private val SCALE = intArrayOf(0, 2, 4, 7, 9); private val ROOTS = intArrayOf(0, 7, 14, 21)
        /** La gamme monte de panneau en panneau, puis danse en haut sans rester bloquée. */
        fun climb(n: Int): Int { val d = if (n <= 0) 0 else if (n <= 9) n else 9 - TOP[(n - 10) % TOP.size]; return SCALE[d % 5] + 12 * (d / 5) }
        private val TOP = intArrayOf(1, 3, 2, 0, 1, 4, 2, 0)
    }
}

/** La sortie réelle : les échantillons « yt_ » de [Sfx]. */
internal object TossSound {
    const val PREFIX = "yt_"
    /** Dans l'ordre où l'on en a besoin : le premier lancer, le vol, puis les grands moments. */
    val KEYS: Map<String, Int> get() = linkedMapOf(
        "yt_start" to R.raw.sfx_yt_start, "yt_spring_1" to R.raw.sfx_yt_spring_1, "yt_swing_1" to R.raw.sfx_yt_swing_1, "yt_hit_1" to R.raw.sfx_yt_hit_1, "yt_perfect_1" to R.raw.sfx_yt_perfect_1, "yt_air" to R.raw.sfx_yt_air,
        "yt_spring_2" to R.raw.sfx_yt_spring_2, "yt_spring_3" to R.raw.sfx_yt_spring_3, "yt_swing_2" to R.raw.sfx_yt_swing_2, "yt_swing_3" to R.raw.sfx_yt_swing_3, "yt_hit_2" to R.raw.sfx_yt_hit_2, "yt_hit_3" to R.raw.sfx_yt_hit_3,
        "yt_hit_4" to R.raw.sfx_yt_hit_4, "yt_heave_1" to R.raw.sfx_yt_heave_1, "yt_heave_2" to R.raw.sfx_yt_heave_2, "yt_heave_3" to R.raw.sfx_yt_heave_3, "yt_rush" to R.raw.sfx_yt_rush, "yt_bounce_1" to R.raw.sfx_yt_bounce_1,
        "yt_bounce_2" to R.raw.sfx_yt_bounce_2, "yt_bounce_3" to R.raw.sfx_yt_bounce_3, "yt_bounce_4" to R.raw.sfx_yt_bounce_4, "yt_bounce_5" to R.raw.sfx_yt_bounce_5, "yt_drum_1" to R.raw.sfx_yt_drum_1, "yt_drum_2" to R.raw.sfx_yt_drum_2,
        "yt_drum_3" to R.raw.sfx_yt_drum_3, "yt_post_1" to R.raw.sfx_yt_post_1, "yt_post_2" to R.raw.sfx_yt_post_2, "yt_post_3" to R.raw.sfx_yt_post_3, "yt_post_4" to R.raw.sfx_yt_post_4, "yt_roll" to R.raw.sfx_yt_roll,
        "yt_glide" to R.raw.sfx_yt_glide, "yt_puff_1" to R.raw.sfx_yt_puff_1, "yt_puff_2" to R.raw.sfx_yt_puff_2, "yt_drift_1" to R.raw.sfx_yt_drift_1, "yt_drift_2" to R.raw.sfx_yt_drift_2, "yt_plop_1" to R.raw.sfx_yt_plop_1,
        "yt_plop_2" to R.raw.sfx_yt_plop_2, "yt_oops_1" to R.raw.sfx_yt_oops_1, "yt_oops_2" to R.raw.sfx_yt_oops_2, "yt_perfect_2" to R.raw.sfx_yt_perfect_2, "yt_joy_1" to R.raw.sfx_yt_joy_1, "yt_joy_2" to R.raw.sfx_yt_joy_2,
        "yt_stop_1" to R.raw.sfx_yt_stop_1, "yt_stop_2" to R.raw.sfx_yt_stop_2, "yt_stop_3" to R.raw.sfx_yt_stop_3, "yt_star" to R.raw.sfx_yt_star, "yt_end" to R.raw.sfx_yt_end, "yt_record" to R.raw.sfx_yt_record,
        "yb_bounce_1" to R.raw.sfx_yb_bounce_1, "yb_bounce_2" to R.raw.sfx_yb_bounce_2, "yb_bounce_3" to R.raw.sfx_yb_bounce_3, "yb_bounce_4" to R.raw.sfx_yb_bounce_4, "yb_bounce_5" to R.raw.sfx_yb_bounce_5, "yb_castle_1" to R.raw.sfx_yb_castle_1,
        "yb_castle_2" to R.raw.sfx_yb_castle_2, "yb_roll" to R.raw.sfx_yb_roll, "ym_bounce_1" to R.raw.sfx_ym_bounce_1, "ym_bounce_2" to R.raw.sfx_ym_bounce_2, "ym_bounce_3" to R.raw.sfx_ym_bounce_3, "ym_bounce_4" to R.raw.sfx_ym_bounce_4,
        "ym_bounce_5" to R.raw.sfx_ym_bounce_5, "ym_crater_1" to R.raw.sfx_ym_crater_1, "ym_crater_2" to R.raw.sfx_ym_crater_2, "ym_roll" to R.raw.sfx_ym_roll
    )
    /** Ce que [Sfx] doit charger : rien tant que les nouveaux sons ne servent pas. */
    fun entries(): Array<Pair<String, Int>> = if (YETI_SOUNDS_NEW) KEYS.toList().toTypedArray() else emptyArray()

    /** Une partie entière, musique comprise, tient à −16 LUFS et ne sature jamais. */
    private const val LEVEL = 0.86f
    private val ear = TossEar(object : TossOut {
        override fun play(key: String, volume: Float, rate: Float, priority: Int, loop: Boolean) = Sfx.playEx(if (key.startsWith("yb_") || key.startsWith("ym_")) key else PREFIX + key, volume * LEVEL, rate, priority, loop)
        override fun volume(id: Int, volume: Float) = Sfx.setStreamVolume(id, volume * LEVEL)
        override fun rate(id: Int, rate: Float) = Sfx.setStreamRate(id, rate)
        override fun stop(id: Int) = Sfx.stopStream(id)
    })
    private var t0 = 0L
    private fun now() = System.nanoTime().let { if (t0 == 0L) t0 = it; (it - t0) / 1e9f }

    fun load() = Sfx.prefer(PREFIX, "yb_", "ym_")
    fun start(place: TossPlace) { ear.start(now()); ear.place = place }
    fun hear(e: TossEvent, step: Int) = ear.hear(e, step, now())
    fun frame(a: TossAir, on: Boolean) = ear.frame(now(), a, on && !SoundEngine.muted && !SoundEngine.appPaused)
    fun result(record: Boolean) = ear.result(record)
    fun hush() = ear.hush()
}
