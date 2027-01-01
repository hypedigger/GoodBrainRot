package com.goodbrainrot.app.ui.marble

import com.goodbrainrot.app.audio.Mixer
import com.goodbrainrot.app.audio.Voices
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random

/** Ce que l'oreille retient d'une image de la course : chaque bille, ce qu'elle touche et sa vitesse. */
internal class MarbleEar {
    /** Ce sur quoi une bille roule. */
    enum class Track(val key: String) { WOOD("roll_wood"), TABLE("roll_table"), METAL("roll_metal"), GLASS("roll_glass"), LIFT("lift") }
    var count = 0; private set
    val track = arrayOfNulls<Track>(MAX); val speed = FloatArray(MAX); val turn = FloatArray(MAX); val piece = IntArray(MAX); val id = IntArray(MAX)
    fun clear() { count = 0 }
    /** [turn] : tours par seconde dans l'entonnoir (0 ailleurs). [piece] : la pièce de bois sous la bille (-1 : aucune). */
    fun add(id: Int, track: Track?, speed: Float, turn: Float, piece: Int) { if (count == MAX) return; this.id[count] = id; this.track[count] = track; this.speed[count] = speed; this.turn[count] = turn; this.piece[count] = piece; count++ }
    fun read(sim: MarbleSim) {
        clear()
        for (m in sim.balls) if (m.moving) {
            val p = if (m.piece >= 0) sim.pieces[m.piece].part else null
            when (m.mode) {
                Marble.Mode.FUNNEL -> add(m.id, Track.GLASS, m.speed, m.speed / (6.28f * max(0.12f, m.rho)), -1)
                Marble.Mode.GUIDE -> add(m.id, when (p) { Part.TUBE -> Track.GLASS; Part.LIFT -> Track.LIFT; else -> Track.WOOD }, if (p == Part.LIFT) max(1f, m.speed) else m.speed, 0f, m.piece)
                else -> if (m.air < 0.05f) { val q = if (m.onPiece >= 0) sim.pieces[m.onPiece].part else null; add(m.id, when (matter(m.on, q)) { Stuff.METAL -> Track.METAL; Stuff.GLASS -> Track.GLASS; Stuff.TABLE -> Track.TABLE; Stuff.RUBBER -> null; else -> Track.WOOD }, m.speed, 0f, if (q?.rail == true) m.onPiece else -1) }
                    else add(m.id, null, 0f, 0f, -1)
            }
        }
    }
    fun copyFrom(o: MarbleEar) { clear(); for (i in 0 until o.count) add(o.id[i], o.track[i], o.speed[i], o.turn[i], o.piece[i]) }
    companion object {
        const val MAX = 64
        /** Ce que l'œil voit : l'entonnoir et le seau sont de verre soufflé, le looping de bois peint, même si le jeu les compte comme du métal. */
        fun matter(s: Stuff, p: Part?) = if (s != Stuff.METAL) s else when (p) { Part.FUNNEL, Part.BUCKET -> Stuff.GLASS; Part.LOOP -> Stuff.WOOD; else -> s }
    }
}

/**
 * Qui sonne dans la machine à billes. Une boucle par MATIÈRE, jamais par bille : dix billes sur le bois font un roulement plus
 * plein, pas dix roulements, et l'ensemble garde le même niveau. La vitesse règle la hauteur et la force ; les chocs se font plus
 * légers quand ils se bousculent, pour que chaque lame et chaque cloche reste claire. Sons : scripts/make_marble_sounds.py (« ma_… »).
 */
internal class MarbleMix(out: Voices, rnd: Random = Random.Default) : Mixer(PREFIX, out, rnd, 0.95f) {
    companion object {
        const val PREFIX = "ma_"
        /** Gamme de do majeur (demi-tons), et les quatre hauteurs enregistrées. */
        private val SEMI = intArrayOf(0, 2, 4, 5, 7, 9, 11, 12); private val ZONE = intArrayOf(0, 4, 7, 12)
        /** La prise (0..3) et la vitesse de lecture qui donnent la note [a] (0..7). */
        fun zone(a: Int): Pair<Int, Float> { val s = SEMI[a.coerceIn(0, 7)]; val z = ZONE.indices.minByOrNull { abs(ZONE[it] - s) }!!; return z to 2f.pow((s - ZONE[z]) / 12f) }
        /** Force d'un choc (0..1) selon la vitesse d'arrivée. */
        fun force(v: Float) = min(1f, max(0f, v - 0.5f) / 7.5f).pow(0.7f)
        /** Niveau du roulement d'une bille (0..1) : rien à l'arrêt, plein vers 7. */
        fun rolling(v: Float) = min(1f, max(0f, v - 0.25f) / 6.5f).pow(0.62f)
        /** Tout ce qui roule ne dépasse jamais ce niveau. */
        const val ROLL = 0.92f
    }
    private val loops = MarbleEar.Track.entries.associateWith { Follow(0.045f, 0.09f) }
    private val sum = FloatArray(MarbleEar.Track.entries.size); private val pitch = FloatArray(sum.size)
    /** La pluie de billes : un crépitement, pas un vacarme. Peu de sons à la fois, plus légers, de hauteurs plus variées. */
    var rain = false; private var drops = 0f; private var dropAt = 0L
    private fun thin(now: Long, e: Event): Boolean {
        drops = min(2f, drops + (now - dropAt).coerceIn(0L, 1000L) * 0.0095f); dropAt = now
        val key = when (e.ev) { Ev.NOTE -> "note"; Ev.DOMINO, Ev.DOMINO_END -> return true; Ev.BUCKET -> "bucket"; Ev.ROLL_HIT -> if (e.a == 2) "clink" else if (e.a == 1) "pile" else "hit"; Ev.GUIDE_IN, Ev.SPLIT, Ev.CLICK -> "in"; else -> "big" }
        val ms = when (key) { "note" -> 85L; "bucket" -> 260L; "clink" -> 150L; "pile" -> 200L; "hit" -> 95L; "in" -> 170L; else -> 220L }
        if (drops < 1f || !gap("rain$key", now, ms + rnd.nextInt(40))) return false; drops -= 1f; return true
    }
    private val under = HashMap<Int, Int>(); private var busy = 0f; private var side = false

    fun frame(now: Long, s: MarbleEar) {
        val dt = tick(now); busy *= 1f - min(1f, dt * 3.2f); sum.fill(0f); pitch.fill(0f); var lead = -1; var most = 0f
        for (i in 0 until s.count) {
            val t = s.track[i]
            if (t != null) { val k = if (t == MarbleEar.Track.LIFT) 0.55f else rolling(s.speed[i]); val e = k * k; sum[t.ordinal] += e; pitch[t.ordinal] += e * rate(t, s.speed[i], s.turn[i]); if (k > most) { most = k; lead = t.ordinal } }
            // d'une planche à l'autre : le petit joint
            val was = under[s.id[i]]; val on = s.piece[i]; if (on >= 0) { if (was != null && was != on && s.speed[i] > 0.9f && gap("joint", now, if (rain) 280 else 55)) shot(now, pick("joint", 4), 0.30f + 0.45f * rolling(s.speed[i]), (0.92f + 0.03f * min(8f, s.speed[i])) * near(), P_DUST); under[s.id[i]] = on }
        }
        // l'énergie s'ajoute (racine de la somme des carrés) puis se borne ; la matière la plus présente reste devant
        var all = 0f; for (i in sum.indices) { if (sum[i] > 0f) pitch[i] /= sum[i]; sum[i] = min(1f, sqrt(sum[i])) * (if (i == lead) 1f else 0.72f); all += sum[i] * sum[i] }
        val fit = ROLL / max(1f, sqrt(all))
        for (t in MarbleEar.Track.entries) loops.getValue(t).to(t.key, sum[t.ordinal] * fit, if (pitch[t.ordinal] > 0f) pitch[t.ordinal] else 1f, dt)
    }
    /** Plus vite, plus aigu ; dans l'entonnoir, ce sont les tours qui comptent : ils se resserrent et montent. */
    private fun rate(t: MarbleEar.Track, v: Float, turn: Float) = when {
        t == MarbleEar.Track.LIFT -> 1f
        turn > 0f -> 0.72f + 0.11f * min(8f, turn)
        else -> 0.74f + 0.075f * min(9f, v)
    }

    /** Un choc : plus il y en a déjà, plus il est léger. */
    private fun knock(now: Long, key: String, v: Float, r: Float = 1f, p: Int = P_LOW) { shot(now, key, v * (if (rain) 0.72f else 1f) / (1f + 0.16f * busy), r * near(if (rain) 0.11f else 0.04f), p); busy += 1f }

    fun event(now: Long, e: Event, p: Part?) {
        if (rain && !thin(now, e)) return
        val f = force(e.force); val r = 1.07f - 0.13f * f                                 // une frappe légère sonne plus petit, donc un peu plus haut
        when (e.ev) {
            Ev.NOTE -> if (e.a in 0..7) note(now, p == Part.BELL, e.a, if (p == Part.CHIMES) 0.74f + 0.24f * f else 0.80f + 0.20f * f)
            Ev.ROLL_HIT -> when {
                e.a == 2 -> if (gap("clink", now, 45, f)) knock(now, pick("clink", 5), 0.24f + 0.62f * f, r)
                e.a == 1 -> if (gap("pile", now, 80, f)) knock(now, pick("pile", 4), 0.22f + 0.40f * f, r)
                e.force > 0.9f && gap("hit${e.stuff}", now, 55, f) -> when (MarbleEar.matter(e.stuff, p)) {
                    Stuff.METAL -> knock(now, pick("metal", 4), 0.20f + 0.62f * f, r); Stuff.GLASS -> knock(now, if (e.stuff == Stuff.METAL) pick("bowl", 3) else pick("tube", 3), 0.22f + 0.55f * f, r)
                    Stuff.RUBBER -> knock(now, pick("peg", 3), 0.30f + 0.60f * f, r); Stuff.TABLE -> knock(now, pick("table", 3), 0.30f + 0.65f * f, r, P_MID)
                    else -> knock(now, pick("wood", 6), 0.20f + 0.72f * f, r)
                }
            }
            Ev.CLICK -> if (gap("click${e.a}", now, 70, f)) { if (e.a == 0) knock(now, pick("saw", 3), 0.30f + 0.45f * f, 1f) else knock(now, pick("mill", 3), 0.28f + 0.50f * f, 1f) }
            // la rangée tombe : chaque tuile un rien plus haute que la précédente
            Ev.DOMINO -> if (gap("domino", now, 26)) shot(now, pick("domino", 6), 0.52f + 0.02f * e.a, (0.90f + 0.030f * e.a) * near(0.015f), P_MID)
            Ev.DOMINO_END -> shot(now, "domino_end", 0.72f, 1f, P_MID)
            Ev.TRAMP -> knock(now, pick("spring", 3), 0.70f + 0.25f * f, 0.94f + 0.12f * f, P_MID)
            Ev.SPLIT -> knock(now, pick("flap", 3), 0.55f, if (e.a == 0) 0.95f else 1.06f)
            Ev.FUNNEL_IN -> knock(now, pick("bowl", 3), 0.55f)
            Ev.FUNNEL_OUT -> knock(now, pick("hole", 2), 0.62f, 1f, P_MID)
            Ev.GUIDE_IN -> if (p == Part.TUBE && gap("in", now, 90)) knock(now, pick("tube", 3), 0.55f, 1f) else if (p != Part.TUBE && gap("rail", now, 70)) knock(now, pick("joint", 4), 0.55f, 0.95f)
            Ev.RELEASE -> shot(now, pick("latch", 3), 0.72f, near(), P_MID)
            Ev.WAKE -> shot(now, "wake", 0.70f, 1f, P_MID)
            Ev.LOOP_OK -> shot(now, "loop", 0.70f, near(0.02f), P_MID)
            // le seau : la tôle pour la première, les billes entassées ensuite, et une petite note qui monte
            Ev.BUCKET -> { val first = e.a == 0; knock(now, pick("bucket", 4), (if (first) 0.62f else 0.40f) + 0.28f * f, 1f + 0.02f * min(4, e.a), P_BIG); if (!first && !rain) shot(now, pick("pile", 4), 0.50f, near(), P_MID); val (z, q) = zone(intArrayOf(0, 2, 4, 7)[e.a % 4]); after(now, 90, "bell_${z + 1}a", 0.30f, q, P_MID) }
            Ev.HOP -> shot(now, pick("hop", 2), 0.60f, near(), P_LOW)
            else -> {}
        }
    }
    private fun note(now: Long, bell: Boolean, a: Int, v: Float) { val (z, r) = zone(a); side = !side; shot(now, "${if (bell) "bell" else "bar"}_${z + 1}${if (side) 'a' else 'b'}", v * (if (rain) 0.55f + 0.25f * rnd.nextFloat() else 1f) / (1f + 0.10f * busy), r, P_BIG); busy += 0.7f }

    // ------------------------------------------------------------------ construire
    fun pick(now: Long) { shot(now, pick("pick", 3), 0.62f, near()) }
    fun snap(now: Long) { if (gap("snap", now, 80)) shot(now, pick("snap", 3), 0.62f, near()) }
    fun drop(now: Long, joined: Boolean) { shot(now, pick(if (joined) "join" else "drop", if (joined) 2 else 3), 0.80f, near(0.02f), P_MID) }
    fun gone(now: Long) { shot(now, "gone", 0.70f, near()) }
    fun turn(now: Long) { shot(now, pick("turn", 2), 0.66f, near()) }
    /** La cloche dit sa nouvelle note. */
    fun dial(now: Long, p: Part?, a: Int) { if (p == Part.BELL || p == Part.BAR) note(now, p == Part.BELL, a, 0.72f) else turn(now) }
    fun undo(now: Long) { if (gap("undo", now, 45)) shot(now, "undo", 0.62f, near()) }
    fun ui(now: Long) { shot(now, "ui", 0.62f, near(0.02f)) }
    fun good(now: Long) { shot(now, "good", 0.80f, 1f, P_BIG) }
    fun win(now: Long) { shot(now, "win", 0.92f, 1f, P_BIG, true) }

    /** Plus rien ne roule (fin de course, pause, sortie). */
    fun quiet() { for (l in loops.values) l.hush(); under.clear(); busy = 0f; rain = false; forget() }
}
