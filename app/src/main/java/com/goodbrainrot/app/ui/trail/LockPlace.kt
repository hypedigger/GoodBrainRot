package com.goodbrainrot.app.ui.trail

import com.goodbrainrot.app.ui.lab.Look
import com.goodbrainrot.app.ui.lab.M4
import com.goodbrainrot.app.ui.lab.Shot
import com.goodbrainrot.app.ui.lab.sn
import com.goodbrainrot.app.ui.lab.ss
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.roundToInt

/** Le coffre : chaque roue porte une forme ; son chiffre est caché dans le jardin, à côté de la même forme. */
internal class LockPlace(st: TrailStage, i: Int) : Mech<Puzzle.Padlock>(st, i) {
    private val p = z; private val n = p.shapes.size; private val count = p.top + 1; private val misses = List(n) { Misses(st) }
    private val turn = FloatArray(n) { ((p.digits[it] + 2) % count).toFloat() }; private val goal = FloatArray(n) { turn[it] }; private var wheel = -1; private var fromY = 0f; private var fromT = 0f; private var moved = false; private var still = -1f; private var shake = 9f
    private val seen = FloatArray(TrailMaker.SPOTS) { -1f }; private val lk = FloatArray(16); private val who = (st.plan.seed % 3 + 3).toInt()
    private class At(val x: Float, val y: Float, val z: Float, val k: Float, val yaw: Float)
    private val tallAt = arrayOf(At(-1.55f, 0f, 2.35f, 1.05f, 0.2f), At(1.55f, 0f, 2.75f, 1.0f, -0.2f), At(-1.42f, 0f, -1.95f, 1.0f, 0.15f), At(1.30f, 0f, -1.85f, 1.0f, 0f), At(-0.02f, 0f, -3.25f, 1.1f, 0f), At(0.0f, 0f, 3.22f, 1.0f, 0f))
    private val wideAt = arrayOf(At(-1.92f, 0f, 1.38f, 0.92f, 0.2f), At(1.73f, 0f, 1.34f, 0.92f, -0.2f), At(-2.34f, 0f, -2.33f, 0.95f, 0.2f), At(2.17f, 0f, -2.14f, 0.95f, 0f), At(-3.07f, 0f, 0.35f, 0.95f, 0.2f), At(3.18f, 0f, 0.60f, 0.95f, -0.2f))
    private fun at(i: Int) = (if (st.tall) tallAt else wideAt)[i]
    private val lockZ get() = TrailProps.CHEST_D / 2 + 0.42f; private val lockY = 0.80f; private val lockK get() = if (n > 2) 0.96f else 1.16f
    private fun wx(i: Int) = (i - (n - 1) / 2f) * TrailProps.PITCH * lockK
    override fun look(tall: Boolean) = if (tall) Look(0f, 0.75f, 0.35f, 35f, 2.32f, 2.95f, 34f, 3.2f) else Look(0f, 0.95f, 0.2f, 21f, 4.24f, 1.76f, 32f, 3.0f)
    override fun enter() { st.say(Line.CHEST) }
    private fun shown(i: Int) = p.spots.indexOf(i)
    override fun down(x: Float, y: Float): Boolean {
        if (won >= 0f) return false
        for (i in 0 until n) { val q = st.onWall(x, y, lockZ + 0.3f); if (abs(q[0] - wx(i)) < TrailProps.PITCH * lockK / 2 && q[1] in lockY - 0.95f..lockY + 0.85f) { wheel = i; fromY = q[1]; fromT = goal[i]; return true } }
        var b = -1; var g = 66f; for (i in 0 until TrailMaker.SPOTS) { val a = at(i); val h = Hides.all[i]; val d = minOf(st.gap(x, y, a.x, 0.35f, a.z), st.gap(x, y, a.x, h.outY, a.z + 0.3f)); if (d < g) { g = d; b = i } }
        if (b >= 0) { val k = shown(b); if (seen[b] < 0f) { seen[b] = 0f; st.cue(Noise.LIFT); if (k < 0) st.cue(Noise.PEEP) }; if (k >= 0) st.name("${p.digits[k]}") }
        return false
    }
    override fun move(x: Float, y: Float) { if (wheel < 0) return; goal[wheel] = fromT + (st.onWall(x, y, lockZ + 0.3f)[1] - fromY) / (TrailProps.WHEEL * lockK * 0.95f) }
    override fun up(tap: Boolean) { val i = wheel; if (i < 0) return; wheel = -1; goal[i] = if (tap) floor(fromT + 0.5f) + 1f else floor(goal[i] + 0.5f); st.cue(Noise.CLICK); st.name("${digit(goal[i])}"); moved = true; still = 0f }
    override fun next(): Gesture? { if (won >= 0f) return null; val b = p.spots.firstOrNull { seen[it] < 0f }; if (b != null) return st.tap(at(b).x, 0.35f, at(b).z); val i = (0 until n).firstOrNull { !right(it) } ?: return null; return st.tap(wx(i), lockY, lockZ + 0.3f) }
    private fun box(x: Float, y: Float, z: Float, w: Float, h: Float): FloatArray { val a = st.tap(x - w, y + h, z); val b = st.tap(x + w, y - h, z); return floatArrayOf(a.x, a.y, b.x, b.y) }
    /** La place à l'écran de l'étiquette cachée en [i], et celle du cadenas : gauche, haut, droite, bas. */
    fun card(i: Int): FloatArray = box(cardX(i), cardY(i), cardZ(i), TAG_W, TAG_H)
    fun lockBox(): FloatArray = box(0f, lockY, lockZ, (n * TrailProps.PITCH / 2 + 0.05f) * lockK, TrailProps.LOCK_H / 2 * lockK)
    /** L'étiquette du nichoir passe devant sa porte ouverte. */
    private fun cardZ(i: Int) = at(i).z + (if (i == 2) 1.10f else 0.50f)
    /** Debout, celles du nichoir et de l'arrosoir montent plus haut que le coffre, qui les cacherait. */
    private fun cardY(i: Int) = Hides.all[i].outY * at(i).k + (if (!st.tall) 0.14f else if (i == 3) 1.29f else if (i == 2) 0.44f else 0.14f)
    /** Le coffre et son couvercle, vus de l'écran. */
    fun chestBox(): FloatArray { val a = st.tap(-1.27f, 1.80f, -0.45f); val b = st.tap(1.27f, 0f, 0.68f); return floatArrayOf(a.x, a.y, b.x, b.y) }
    private fun cardX(i: Int) = at(i).x.let { if (st.tall) it.coerceIn(-1.20f, 1.20f) else if (i == 3) it + 0.22f else it }
    private fun digit(t: Float): Int = ((t.roundToInt() % count) + count) % count
    private fun right(i: Int) = digit(goal[i]) == p.digits[i]
    override fun step(dt: Float) {
        for (i in 0 until n) turn[i] += (goal[i] - turn[i]) * (1f - exp(-(if (wheel == i) 26f else 13f) * dt)); for (i in seen.indices) if (seen[i] >= 0f) seen[i] += dt; shake += dt
        if (won < 0f && wheel < 0 && (0 until n).all { right(it) } && moved) { win(); st.cue(Noise.UNLOCK) }
        // on a tourné, puis on attend : le coffre tremble, et la première roue à revoir compte une erreur
        if (won < 0f && still >= 0f && wheel < 0) { still += dt; if (still > 2.6f) { still = -1f; if (p.spots.all { seen[it] >= 0f }) { val i = (0 until n).first { !right(it) }; shake = 0f; st.cue(Noise.RATTLE); misses[i].miss("${p.digits[i]}") } } }
        after(dt, 1.9f)
    }
    override fun draw(s: Shot) {
        st.land { x, z -> abs(x) < 1.6f && abs(z) < 1.25f || (0 until TrailMaker.SPOTS).any { val a = at(it); abs(x - a.x) < 0.62f && z > a.z - 0.55f && z < a.z + 0.75f } }
        val sh = 0.02f * TrailStage.wobble(shake); val op = TrailStage.back(ss(0.7f, 1.7f, won)) * (if (won < 0f) 0f else 1f); st.put(TrailProps.chest, sh, 0f, 0f); st.put(TrailProps.lid, sh, TrailProps.CHEST_H, -TrailProps.CHEST_D / 2, 1f, 0f, -1.9f * op)
        // le cadenas et ses roues ; une fois ouvert, il tombe doucement
        val drop = if (won < 0f) 0f else ss(0.25f, 0.75f, won); M4.set(lk, sh * 1.6f, lockY - 0.62f * drop * drop, lockZ + 0.55f * drop, lockK, 0f, (if (st.tall) -0.60f else -0.36f) - 0.8f * drop, 0.02f * TrailStage.wobble(shake)); st.on(lk, if (n > 2) TrailProps.lock3 else TrailProps.lock2, 0f, 0f, 0.05f)
        val sk = st.on(lk, TrailProps.shackle, 0f, TrailProps.LOCK_H / 2 + 0.01f + (if (won < 0f) 0f else 0.24f * ss(0f, 0.2f, won)), -0.06f, 1f, if (won < 0f) 0f else 0.7f * ss(0.1f, 0.35f, won)); sk.cast = 0.95f
        for (i in 0 until n) { val x = (i - (n - 1) / 2f) * TrailProps.PITCH; st.on(lk, TrailProps.drum, x, -0.11f, 0f, 1f, 0f, -turn[i] * STEP)
            val base = floor(turn[i] + 0.5f).toInt(); for (d in -1..1) { val v = base + d; val a = (v - turn[i]) * STEP; M4.set(m, 0f, 0f, 0f); val c = digit(v.toFloat()); val t = st.on(lk, TrailStage.bold("$c"), x, -0.11f - TrailProps.WHEEL * sn(a), TrailProps.WHEEL * kotlin.math.cos(a), 0.47f, 0f, a, 0f, tint = 0x26304A, cast = 0f); if (misses[i].glow && c == p.digits[i] && won < 0f) { val g = 0.4f + 0.3f * sn(st.time * 4f); t.glow[0] = 1f; t.glow[1] = 0.6f; t.glow[2] = 0.2f; t.glow[3] = g } }
            val f = st.on(lk, TrailProps.shapes.getValue(p.shapes[i]), x, TrailProps.LOCK_H / 2 - 0.20f, 0.20f, 0.27f, tint = COL[p.shapes[i].ordinal], cast = 0f); if (right(i) && moved && won < 0f) { f.glow[0] = 0.9f; f.glow[1] = 0.8f; f.glow[2] = 0.5f; f.glow[3] = 0.25f } }
        for (i in 0 until TrailMaker.SPOTS) hide(s, i)
        if (won > 0.8f) { val a = ss(0.9f, 2.3f, won); gift(s, 0f, 0.9f, 0f, 0.9f); s.lamp(1, 0f, 1.1f, 0.2f, 2.4f, 4.2f * a, 2.9f * a, 1.3f * a); s.bit(Shot.HALO, 0f, 1.25f, -0.1f, 1.6f, 0xFFC16A, 0.30f * a) }
        s.lamp(0, 0f, 2.6f, 2.6f, 3.6f, 1.5f, 1.15f, 0.75f)
    }
    private fun hide(s: Shot, i: Int) {
        val a = at(i); val h = Hides.all[i]; val k = shown(i); val t = seen[i]; val stay = k >= 0; val o = if (t < 0f) 0f else if (stay) TrailStage.back(t / 0.55f) else TrailStage.back(t / 0.5f) * ss(2.4f, 1.9f, t); if (!stay && t > 2.6f) seen[i] = -1f
        M4.set(m, a.x, 0f, a.z, a.k, a.yaw); h.base?.let { st.on(m, it, 0f, 0f, 0f) }; val nud = if (t < 0f) 0.012f * TrailStage.wobble((st.time + i * 1.3f) % 8f) else 0f
        // la charnière : on tourne autour de (px, py, pz)
        val tl = h.tilt * o + nud; val lid = h.lid; if (h.turn != 0f && h.tilt == 0f) st.on(m, lid, h.px, h.py, h.pz, 1f, h.turn * o) else st.on(m, lid, h.px, h.py + h.rise * o, h.pz, 1f, h.turn * o, tl)
        if (t < 0f) return; val up = TrailStage.back((t - 0.12f) / 0.6f)
        if (stay) { val w = 1.08f * up; val y = cardY(i); M4.set(m, cardX(i), y, cardZ(i), w.coerceAtLeast(0.01f), 0f, if (st.tall) -0.50f else -0.30f, 0.04f * sn(st.time * 1.3f + i)); st.on(m, Hides.tag, 0f, 0f, 0f); st.on(m, TrailProps.shapes.getValue(p.shapes[k]), -0.28f, 0f, 0.04f, 0.36f, tint = COL[p.shapes[k].ordinal], cast = 0f); val g = if (misses[k].glow && won < 0f) 0.35f + 0.3f * sn(st.time * 4f) else 0f; st.sign(m, "${p.digits[k]}", 0.28f, 0f, 0.045f, 0.56f, 0x26304A, g); if (g > 0f) s.lamp(2, a.x, y + 0.5f, a.z + 1f, 1.4f, 3f * g, 2f * g, 0.9f * g) }
        else { val e = up * ss(2.4f, 1.9f, t); st.put(Hides.guests[(i + who) % 3], a.x, (h.outY - 0.20f) * e + 0.05f * abs(sn(t * 7f)), a.z + 0.05f + 0.12f * e, (1.15f * e).coerceAtLeast(0.01f), 0.2f, 0f, 0.10f * sn(t * 5f)) }
    }
    private companion object { const val TAG_W = 0.58f * 1.08f; const val TAG_H = 0.36f * 1.08f; const val STEP = (PI / 2.7).toFloat(); val COL = intArrayOf(0xB8402F, 0x2F6C9E, 0x4C8A4A) }
}
