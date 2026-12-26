package com.goodbrainrot.app.ui.concert

import kotlin.math.floor
import kotlin.math.max

/**
 * Le chef d'orchestre : il suit l'enfant (du calcul pur, vérifié par ConcertClockTest).
 *
 *  - Le temps du morceau avance tout seul entre deux notes, au tempo de l'enfant, mais s'arrête DEVANT la note suivante :
 *    rien de ce qui est écrit à partir d'elle ne sonne avant que l'enfant ne la joue. L'orchestre attend, il ne presse pas.
 *  - La bonne note jouée, l'orchestre part au même instant qu'elle.
 *  - Le tempo se règle sur l'enfant : ses écarts entre deux notes, lissés. Une hésitation (il cherche sa touche) ne compte
 *    pas ; s'il est simplement lent, l'orchestre devient lent avec lui.
 *  - Avant l'enfant, le groupe joue seul l'introduction ([begin]) ; une touche pressée plus tôt l'interrompt.
 *  - Pendant une longue attente, un accompagnement tout doux tient l'accord en cours : le silence ne tombe jamais.
 */
class ConcertClock(private val score: ConcertScore, songBpm: Int = score.song.bpm) {
    private val songBps = songBpm / 60.0
    /** Temps par seconde ; on démarre un peu en dessous du tempo du morceau. */
    var bps = songBps * START_PACE; private set
    /** Temps du morceau, en temps. */
    var pos = 0.0; private set
    /** Prochaine note attendue. */
    var next = 0; private set
    /** Temps écoulés depuis que l'orchestre attend devant la note suivante (0 : il joue). */
    var waited = 0.0; private set
    val waiting: Boolean get() = waited > 0.0
    val allPlayed: Boolean get() = next >= score.notes.size
    /** L'accord final a fini de sonner. */
    val finished: Boolean get() = allPlayed && pos >= score.end + TAIL_BEATS

    /** Temps de l'introduction, ou -1 quand elle est finie. */
    var intro = -1.0; private set
    private var introEv = 0

    private var ev = 0
    private var sincePress = 0.0
    private var slowInRow = 0
    private var vampAt = 0

    /** Le groupe commence, seul. */
    fun begin() { if (next == 0) { intro = 0.0; introEv = 0 } }

    /** L'enfant vient de jouer la bonne note. [emit] reçoit ce qui sonne avec elle. */
    fun press(emit: (BandEvent, Double) -> Unit) {
        if (allPlayed) return
        intro = -1.0
        val target = score.at[next].toDouble()
        if (next > 0) follow(target - score.at[next - 1])
        // l'enfant est en avance : ce qui restait à jouer avant sa note est sauté, on ne le rattrape pas en vitesse
        while (ev < score.events.size && score.events[ev].beat < target - EPS) ev++
        pos = target; waited = 0.0; sincePress = 0.0; vampAt = 0
        next++
        while (ev < score.events.size && score.events[ev].beat < target + EPS) emit(score.events[ev++], 0.0)
    }

    private fun follow(beats: Double) {
        if (sincePress <= 0.0 || beats <= 0.0) return
        val pace = beats / sincePress
        if (pace < bps * HESITATION && ++slowInRow < 2) return
        slowInRow = 0
        bps += (pace.coerceIn(songBps * SLOWEST, songBps * FASTEST) - bps) * FOLLOW
    }

    /** Avance de [dt] secondes ; [emit](événement, retard en secondes depuis le début du pas). */
    fun advance(dt: Double, emit: (BandEvent, Double) -> Unit) {
        if (intro >= 0.0) {
            val to = intro + dt * bps
            while (introEv < score.intro.size && score.intro[introEv].beat < to) { val e = score.intro[introEv++]; emit(e, max(0.0, (e.beat - intro) / bps)) }
            intro = if (to >= score.introBeats) -1.0 else to
            return
        }
        sincePress += dt
        // dernière note jouée : la coda ralentit jusqu'au dernier accord
        val rate = if (allPlayed) bps * (1.0 - RITARD * ((pos - score.total) / (score.end - score.total)).coerceIn(0.0, 1.0)) else bps
        val limit = if (allPlayed) score.end + TAIL_BEATS + 1.0 else score.at[next].toDouble()
        val from = pos
        val to = pos + dt * rate
        while (ev < score.events.size) {
            val e = score.events[ev]
            if (e.beat >= limit - EPS || e.beat >= to) break
            ev++
            emit(e, max(0.0, (e.beat - from) / rate))
        }
        if (to < limit) { pos = to; return }
        pos = limit
        waited += dt * rate - (limit - from)
        if (!allPlayed) vamp(emit)
    }

    /** Attente : un battement léger à chaque temps, quelques notes de l'accord de temps en temps. */
    private fun vamp(emit: (BandEvent, Double) -> Unit) {
        val k = floor(waited).toInt()
        if (k <= vampAt || k < 1) return
        vampAt = k
        val long = k > 6 * score.meter
        if (long && k % 2 == 1) return
        emit(BandEvent(0f, Part.DRUMS, (if (score.colour == Colour.PICNIC) Drum.SHAKER else Drum.STIR).ordinal, if (long) 0.18f else 0.3f), 0.0)
        val ch = score.chordNear(pos.toFloat() - 0.01f)
        val m = k % score.meter
        if (long && k % (score.meter * 2) != 0) return
        val tones = score.waitingNotes(ch)
        if (m == 1 || m == score.meter - 1) emit(BandEvent(0f, Part.GUITAR, tones[(k / 2) % tones.size], 0.34f, 3f), 0.0)
    }

    companion object {
        const val START_PACE = 0.92
        /** Bornes du tempo suivi, par rapport à celui du morceau. */
        const val SLOWEST = 0.35
        const val FASTEST = 1.2
        /** En dessous de cette part du tempo, une note tardive est une hésitation, pas un nouveau tempo. */
        const val HESITATION = 0.45
        const val FOLLOW = 0.35
        const val RITARD = 0.3
        const val TAIL_BEATS = 3.0
        const val EPS = 1e-3
    }
}
