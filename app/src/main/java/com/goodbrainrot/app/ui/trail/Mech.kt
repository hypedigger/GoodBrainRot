package com.goodbrainrot.app.ui.trail

import com.goodbrainrot.app.ui.lab.M4
import com.goodbrainrot.app.ui.lab.Mesh
import com.goodbrainrot.app.ui.lab.Shot
import com.goodbrainrot.app.ui.lab.rnd
import com.goodbrainrot.app.ui.lab.sn
import com.goodbrainrot.app.ui.lab.ss
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.random.Random

/** Un mécanisme de la piste, le [i]e : son énigme [z], ce qu'il donne une fois ouvert ([prize]), et le passage au suivant. */
internal abstract class Mech<P : Puzzle>(st: TrailStage, i: Int) : Place(st) {
    @Suppress("UNCHECKED_CAST") protected val z = st.plan.puzzles[i] as P
    protected val case = st.plan.case; protected val prize = case.prize(i); protected val r = Random(st.plan.seed * 131 + i); protected val m = FloatArray(16); private val hand = FloatArray(16)
    /** Temps depuis l'ouverture ; négatif : pas encore. */
    protected var won = -1f; private set
    protected val opened get() = won >= 0f
    /** Ce qui ne se montre qu'une fois le mécanisme ouvert, ou qu'après une erreur. */
    override fun warm() { when (prize) { Prize.WOOL -> TrailProps.yarn; Prize.FOUND -> { Things.found(case); TrailProps.hanky }; Prize.NONE -> Unit }; Hides.guests.size; if (z is Puzzle.Padlock) Hides.tag; if (z is Puzzle.Steps) (if (case.decor == Decor.POND) Gear.ring else Gear.paw); (z as? Puzzle.Code)?.let { Things.word(it.what) } }
    protected fun win() { if (won < 0f) won = 0f }
    /** On montre ce qui vient de sortir, on le dit, et on repart. */
    protected fun after(dt: Float, at: Float = 1.2f) {
        if (won < 0f) return; val a = won; won += dt
        if (a < at && won >= at) when (prize) { Prize.WOOL -> { st.say(Line.WOOL); st.cue(Noise.ROLL) }; Prize.FOUND -> st.say(Line.FOUND); Prize.NONE -> Unit }
        if (won > at + (if (prize == Prize.NONE) 1.4f else 3.9f)) st.go()
    }
    /** La trouvaille sort de (x, y, z) et vient se montrer tout près, face à nous, à partir du temps [at]. */
    protected fun gift(s: Shot, x: Float, y: Float, z: Float, at: Float = 0.5f) {
        if (won < at || prize == Prize.NONE) return; val a = ss(at, at + 1.3f, won); val f = 0.46f; val dx = s.eye[0] - s.look[0]; val dy = s.eye[1] - s.look[1]; val dz = s.eye[2] - s.look[2]; val d = sqrt(dx * dx + dy * dy + dz * dz)
        val half = d * (1f - f) * tan(s.fov * PIF / 360f) * min(1f, st.aspect * 1.15f); val px = s.look[0] + dx * f; val py = s.look[1] + dy * f; val pz = s.look[2] + dz * f; val hop = 0.35f * half * sn(PIF * a)
        val k = half * (0.18f + 0.40f * TrailStage.back(a)); M4.set(hand, x + (px - x) * a, y + (py - y) * a + hop, z + (pz - z) * a, k, 0f, -asin(dy / d) * a, 0f)
        if (prize == Prize.WOOL) st.on(hand, TrailProps.yarn, 0f, 0f, 0f, 2.1f, 0.3f + (1f - a) * 5f, 0f, 0.06f * sn(st.time * 1.4f), tint = st.plan.clue.rgb)
        else { val h = ss(at + 0.9f, at + 1.7f, won); st.on(hand, Things.found(case), -0.30f * h, 0.04f * sn(st.time * 1.6f), 0f, 1f, 0.35f * sn(st.time * 0.9f)); if (h > 0f) st.on(hand, TrailProps.hanky, 0.80f, 0.40f, -0.05f, 0.50f * h, -0.15f, 0f, 0.05f * sn(st.time * 1.7f)) }
        s.nearBlur = 0.12f * (1f - a); s.bit(Shot.HALO, hand[12], hand[13], hand[14] - 0.1f * half, 1.5f * half * a, 0xFFC981, 0.20f * a); s.lamp(2, hand[12] - 0.5f * half, hand[13] + 0.7f * half, hand[14] + 1.0f * half, 2.2f * half, 2.6f * a, 2.0f * a, 1.2f * a)
    }
    /** Une lueur qui bat sur ce qu'il faut regarder. */
    protected fun beat() = 0.38f + 0.30f * sn(st.time * 4f)
    /** Quelqu'un sort la tête de (x, y, z), se balance, et rentre ; [t] : temps depuis qu'on l'a dérangé. */
    protected fun peep(t: Float, i: Int, x: Float, y: Float, z: Float, k: Float = 1.2f, up: Float = 0.45f) { if (t < 0.12f || t > 2.3f) return; val e = TrailStage.back((t - 0.12f) / 0.45f) * ss(2.3f, 1.8f, t); st.put(Hides.guests[(i + (st.plan.seed % 3 + 3).toInt()) % 3], x, y + up * e + 0.05f * abs(sn(t * 7f)), z, (k * e).coerceAtLeast(0.01f), 0.2f, 0f, 0.12f * sn(t * 5f)) }
    protected fun Mesh.lit(base: FloatArray, x: Float, y: Float, z: Float, k: Float, g: Float, tint: Int = 0xFFFFFF) { val t = st.on(base, this, x, y, z, k, tint = tint); if (g > 0f) { t.glow[0] = 1f; t.glow[1] = 0.62f; t.glow[2] = 0.2f; t.glow[3] = g } }
}

/** Une aile du jeu où rien n'est encore arrivé : la scène vivante qui pose l'énigme, puis la même, réparée et en fête. */
internal abstract class Opening(st: TrailStage, protected val party: Boolean) : Place(st) {
    protected val case = st.plan.case; protected val m = FloatArray(16)
    /** Temps depuis le premier geste ; négatif : on n'a encore rien touché. */
    protected var done = -1f; private var told = false
    /** Durée de la surprise avant qu'on la commente, puis avant de partir. */
    protected open val wait = 1.6f; protected open val leave = 5.0f
    /** Où toucher, et jusqu'à quelle distance. */
    protected abstract fun spot(): FloatArray
    protected open val reach = 95f
    override fun enter() { if (!party) st.say(Line.RIDDLE) }
    override fun down(x: Float, y: Float): Boolean { if (party || done >= 0f) return false; val p = spot(); if (st.gap(x, y, p[0], p[1], p[2]) > reach) return false; done = 0f; act(); return false }
    protected open fun act() { st.cue(Noise.THUD) }
    override fun next(): Gesture? { if (party || done >= 0f) return null; val p = spot(); return st.tap(p[0], p[1], p[2]) }
    protected open fun live(dt: Float) {}
    override fun step(dt: Float) {
        live(dt); if (party) { if (!told && age > 1.4f) { told = true; st.say(Line.SOLVED); st.cue(Noise.PEEP) }; if (age > 8f) st.go(99); return }
        if (done >= 0f) { val a = done; done += dt; if (a < wait && done >= wait) st.say(Line.CLUE); if (done > leave) st.go() }
    }
    /** Des confettis de papier, doucement ; et une lueur sur ce qu'il faut toucher quand on hésite. */
    protected fun trim(s: Shot, wide: Float = 2.4f, high: Float = 5.2f) {
        if (party) for (i in 0 until 90) { val t = age - 1.4f - 0.9f * rnd(i, 1); if (t < 0f) continue; val y = high - t * (0.70f + 0.42f * rnd(i, 2)); s.bit(Shot.GRAIN, -wide + 2 * wide * rnd(i, 3) + 0.18f * sn(t * 2f + i), y, -0.8f + 2.2f * rnd(i, 4), 0.045f + 0.03f * rnd(i, 5), PAPERS[i % PAPERS.size], ss(0f, 0.2f, t) * ss(0.1f, 0.6f, y), t * 3f + i, 1.6f) }
        else if (done < 0f && age > 5f) { val p = spot(); val g = 0.25f + 0.25f * sn(st.time * 4f); s.lamp(1, p[0], p[1], p[2] + 0.6f, 1.2f, 5f * g, 3.4f * g, 1.4f * g) }
    }
    companion object { val PAPERS = intArrayOf(0xE8B33C, 0xD9654B, 0x5F94B8, 0x7FA653, 0xF3E6CB) }
}
