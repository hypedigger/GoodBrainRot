package com.goodbrainrot.app.audio

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.random.Random

/** Ce qui joue vraiment les sons : le SoundPool dans l'appli ([SfxVoices]), un carnet dans les tests. [play] rend 0 si rien n'a été joué. */
internal interface Voices {
    fun play(key: String, volume: Float, rate: Float, priority: Int, loop: Boolean): Int
    fun set(id: Int, volume: Float, rate: Float)
    fun stop(id: Int)
}

internal object SfxVoices : Voices {
    override fun play(key: String, volume: Float, rate: Float, priority: Int, loop: Boolean) = Sfx.playEx(key, volume, rate, priority, loop)
    override fun set(id: Int, volume: Float, rate: Float) { Sfx.setStreamVolume(id, volume); Sfx.setStreamRate(id, rate) }
    override fun stop(id: Int) = Sfx.stopStream(id)
}

/**
 * Le mélangeur d'un jeu : jamais deux fois la même prise de suite, un écart minimal par famille de sons, des boucles qui suivent
 * une valeur, et un creux autour des très gros coups. Aucun appel Android, l'heure est donnée : tout se teste.
 * [prefix] : début des clés de la banque du jeu ; [master] : la place laissée aux couches qui s'additionnent.
 */
internal open class Mixer(private val prefix: String, private val out: Voices, protected val rnd: Random, private val master: Float) {
    companion object {
        /** Priorités du SoundPool (20 flux) : une boucle volée laisserait un trou, un gros coup ne doit jamais manquer. */
        const val P_DUST = 0; const val P_LOW = 1; const val P_MID = 2; const val P_BIG = 3; const val P_LOOP = 4
        const val DUCK = 0.45f; const val DUCK_HOLD = 80L; const val DUCK_BACK = 0.28f
    }

    private val last = HashMap<String, Long>(); private val lastK = HashMap<String, Float>(); private val take = HashMap<String, Int>()

    /** Vrai si [key] peut sonner : pas plus d'un tous les [ms], sauf un coup nettement plus fort que le précédent. */
    protected fun gap(key: String, now: Long, ms: Long, k: Float = 0f): Boolean {
        val l = last[key]; if (l != null && now - l < ms && k < (lastK[key] ?: 0f) + 0.35f) return false
        last[key] = now; lastK[key] = k; return true
    }

    /** Une prise parmi [n], jamais deux fois la même de suite. */
    protected fun pick(family: String, n: Int): String { var v = 1 + rnd.nextInt(n); if (v == take[family]) v = v % n + 1; take[family] = v; return "${family}_$v" }
    protected fun near(d: Float = 0.04f) = 1f + d * (2f * rnd.nextFloat() - 1f)

    private class Shot { var id = 0; var volume = 0f; var rate = 1f; var at = 0L; var over = false }
    private val shots = Array(14) { Shot() }; private var shotI = 0
    private var hold = 0L; private var duck = 1f; private var lastNow = 0L; private var ducked = false
    private class Later(val at: Long, val key: String, val volume: Float, val rate: Float, val priority: Int, val over: Boolean)
    private val later = ArrayList<Later>()

    /** [over] : ce son fait le creux, il n'y tombe pas. */
    protected fun shot(now: Long, key: String, volume: Float, rate: Float = 1f, priority: Int = P_LOW, over: Boolean = false): Int {
        val v = (volume * master).coerceIn(0f, 1f); if (v < 0.012f) return 0
        val r = rate.coerceIn(0.5f, 2f); val id = out.play(prefix + key, if (over) v else v * duck, r, priority, false)
        if (id != 0) { val s = shots[shotI]; shotI = (shotI + 1) % shots.size; s.id = id; s.volume = v; s.rate = r; s.at = now; s.over = over }
        return id
    }
    /** Le même, dans [ms] millisecondes. */
    protected fun after(now: Long, ms: Long, key: String, volume: Float, rate: Float = 1f, priority: Int = P_LOW, over: Boolean = false) { if (later.size < 24) later += Later(now + ms, key, volume, rate, priority, over) }

    /** Un très gros coup : le reste s'efface un instant. */
    protected fun duck(now: Long) { duck = DUCK; hold = now + DUCK_HOLD; ducked = true; for (s in shots) if (s.id != 0 && !s.over && now - s.at in 0..1500) out.set(s.id, s.volume * duck, s.rate) }

    /** À chaque image, avant tout : les sons promis, le creux qui se referme. Rend la durée écoulée, en secondes. */
    protected fun tick(now: Long): Float {
        val dt = ((now - lastNow) / 1000f).coerceIn(0f, 0.1f); lastNow = now
        if (ducked && now >= hold) {
            duck = min(1f, duck + (1f - DUCK) * dt / DUCK_BACK); for (x in shots) if (x.id != 0 && !x.over && now - x.at in 0..1500) out.set(x.id, x.volume * duck, x.rate)
            if (duck >= 1f) ducked = false
        }
        var i = 0; while (i < later.size) { val l = later[i]; if (now >= l.at) { later.removeAt(i); if (now - l.at < 250) shot(now, l.key, l.volume, l.rate, l.priority, l.over) } else i++ }
        return dt
    }

    /** Une boucle qui suit une valeur : montée et descente douces (secondes), flux rendu quand elle s'éteint. */
    protected inner class Follow(private val up: Float, private val down: Float) {
        private var key = ""; private var id = 0; private var volume = 0f; private var sent = -1f; private var sentR = -1f
        fun to(name: String, level: Float, rate: Float, dt: Float) {
            val want = level * master; val r = rate.coerceIn(0.5f, 2f)
            if (id != 0 && name != key && want > 0f) { out.stop(id); id = 0; volume = 0f }
            volume += (want - volume) * (1f - exp(-dt / (if (want > volume) up else down)))
            if (want <= 0f && volume < 0.010f) { hush(); return }
            if (id == 0) { if (want <= 0f) { volume = 0f; return }; key = name; id = out.play(prefix + name, volume * duck, r, P_LOOP, true); sent = volume * duck; sentR = r }
            else { val v = volume * duck; if (abs(v - sent) > 0.004f || abs(r - sentR) > 0.004f) { out.set(id, v, r); sent = v; sentR = r } }
        }
        fun hush() { if (id != 0) out.stop(id); id = 0; volume = 0f }
    }
    /** Oublie les sons promis (pause, sortie). */
    protected fun forget() { later.clear(); duck = 1f; ducked = false }
}
