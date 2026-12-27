package com.goodbrainrot.app.ui.trail

import com.goodbrainrot.app.ui.lab.Filmed
import com.goodbrainrot.app.ui.lab.How
import com.goodbrainrot.app.ui.lab.Look
import com.goodbrainrot.app.ui.lab.M4
import com.goodbrainrot.app.ui.lab.Mesh
import com.goodbrainrot.app.ui.lab.Shot
import com.goodbrainrot.app.ui.lab.Thing
import com.goodbrainrot.app.ui.lab.blend
import com.goodbrainrot.app.ui.lab.cs
import com.goodbrainrot.app.ui.lab.rnd
import com.goodbrainrot.app.ui.lab.sn
import com.goodbrainrot.app.ui.lab.ss
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.tan

/** Ce que dit la voix ; jamais écrit à l'écran. */
internal enum class Line { RIDDLE, CLUE, LAMP, DOOR, BOX, WOOL, CHEST, STEPS, BACK, TORN, COUNT, LIFT, FLOOR, MAP, SHELF, CODE, WORD, FOUND, HANKY, WRONG, WHY, SOLVED }
/** Les petits bruits, muets tant qu'ils n'ont pas été écoutés. */
internal enum class Noise { ROPE, THUD, PAPER, INK, DOOR, DRAWER, RATTLE, CLICK, UNLOCK, LIFT, PEEP, ROLL, BELL, WINCH, PAD, DIG, BOOKS, WORD, CHEST }

/** Le prochain geste juste, en fractions d'écran : de (x, y) à (x2, y2), en [secs] secondes. */
internal class Gesture(val x: Float, val y: Float, val x2: Float = x, val y2: Float = y, val secs: Float = 0.1f)

/** Un endroit de la piste. Le doigt arrive en fractions d'écran, tout se passe sur le fil de l'image. */
internal abstract class Place(val st: TrailStage) {
    abstract fun look(tall: Boolean): Look
    abstract fun step(dt: Float)
    abstract fun draw(s: Shot)
    abstract fun down(x: Float, y: Float): Boolean
    open fun move(x: Float, y: Float) {}
    open fun up(tap: Boolean) {}
    /** Ce qu'il reste à faire ici, tout de suite ; null : rien à toucher. Les essais jouent avec. */
    open fun next(): Gesture? = null
    /** On arrive ici. */
    open fun enter() {}
    /** On a demandé à réentendre : redire aussi le signe qui va avec la phrase. */
    open fun repeat() {}
    /** Demande d'avance les objets qui ne se montrent que plus tard. */
    open fun warm() {}
    var age = 0f
}

/** Les fautes sur un même signe : une surprise, puis une lueur, puis son nom. */
internal class Misses(private val st: TrailStage) {
    var n = 0; private set
    fun miss(sign: String): Help { n++; val h = Help.of(n); if (h == Help.NAME) { st.name(sign); st.named++ }; return h }
    val glow get() = n >= 2
}

/** L'affaire en cours : ses endroits l'un après l'autre, l'œil, le doigt, et ce qu'il faut dire. */
internal class TrailStage(val plan: Plan, start: Int = 0) : Filmed {
    override val shot = Shot(); @Volatile override var aspect = 1f; @Volatile var dp = 1f / 400f; @Volatile override var top = 0f; @Volatile override var bottom = 0f
    /** Ce que les boutons du téléphone couché prennent à gauche et à droite : la scène se cadre entre les deux. */
    @Volatile var left = 0f; @Volatile var right = 0f
    override val label get() = "${plan.case} $at" + (if (next < 0 && !over) place.next()?.let { " -> ${it.x} ${it.y} ${it.x2} ${it.y2} ${it.secs}" } ?: "" else ""); var time = 0f; private set
    val tall get() = aspect < 1f
    /** L'œil plonge : le fond du décor sort du cadre, une haie le remplace. */
    var steep = false; private set
    /** Les suspects ont leur scène à eux : ici, leur endroit reste sous le voile jusqu'à [go]. */
    @Volatile var forest = false
    /** Combien de fois la voix a dû nommer un signe cherché : le palier suivant en dépend. */
    @Volatile var named = 0
    /** Le numéro de l'endroit des suspects ; après lui, la fête. */
    val lineup = plan.case.lineup; private val count = lineup + 2
    @Volatile var at = start.coerceIn(0, count - 1); private set
    var place: Place = make(at); private set
    private fun make(n: Int): Place = when { n == 0 || n > lineup -> first(n > lineup); n == lineup -> LineupPlace(this); else -> (n - 1).let { i -> when (plan.puzzles[i].kind) { Kind.INK -> InkPlace(this, i); Kind.DOORS -> DoorsPlace(this, i); Kind.PADLOCK -> LockPlace(this, i); Kind.STEPS -> StepsPlace(this, i); Kind.TORN -> TornPlace(this, i); Kind.COUNT -> CountPlace(this, i); Kind.LIFT -> LiftPlace(this, i); Kind.MAP -> MapPlace(this, i); Kind.CODE -> CodePlace(this, i); Kind.HANKY -> LineupPlace(this) } } }
    /** La scène d'ouverture, ou la même en fête. */
    private fun first(party: Boolean): Place = when (plan.case) { Case.BELL -> BellPlace(this, party); Case.SNOWMAN -> SnowmanOpening(this, party); Case.MOON -> WellOpening(this, party); Case.POSTMAN -> PostOpening(this, party); Case.SOCKS -> SocksOpening(this, party); Case.GIGGLE -> GiggleOpening(this, party); Case.FROGS -> FrogsOpening(this, party); Case.OAK -> OakOpening(this, party); Case.MUSEUM -> StatueOpening(this, party); Case.SHADOWS -> ShadowOpening(this, party) }
    /** Façonne à l'avance tout ce que l'affaire va montrer. */
    fun warm() { for (n in 0 until count) { val p = make(n); aim(p.look(tall)); shot.clear(); p.draw(shot); p.warm() }; shot.clear() }
    private var next = -1; private var veil = 1f; private var hold = 0.15f; private var begun = false
    /** L'affaire est résolue et fêtée. */
    @Volatile var over = false; private set
    fun go(n: Int = at + 1) { if (n >= count) over = true else if (next < 0) next = n }

    // ---- ce que l'écran doit dire ou faire entendre
    private val lines = ArrayDeque<Line>(); private val names = ArrayDeque<String>(); private val noises = ArrayDeque<Pair<Noise, Float>>()
    fun say(l: Line) { synchronized(lines) { lines.addLast(l) } }
    fun takeLine(): Line? = synchronized(lines) { lines.removeFirstOrNull() }
    /** Nomme un signe tout de suite, ou plusieurs l'un après l'autre. */
    fun name(vararg sign: String) { synchronized(names) { names.clear(); names.addAll(sign); rush = true } }
    private var rush = false
    /** Le prochain signe à nommer ; [ready] : le précédent a eu le temps d'être dit. */
    fun takeName(ready: Boolean = true): String? = synchronized(names) { if (ready || rush) { rush = false; names.removeFirstOrNull() } else null }
    fun cue(n: Noise, v: Float = 1f) { synchronized(noises) { if (noises.size < 24) noises.addLast(n to v) } }
    @Volatile private var asked = false
    /** Le haut-parleur : redire la phrase en cours, et son signe. */
    fun repeat() { asked = true }
    fun takeNoise(): Pair<Noise, Float>? = synchronized(noises) { noises.removeFirstOrNull() }

    // ---- le doigt
    private class Touch(val kind: Int, val x: Float, val y: Float); private val touches = ArrayDeque<Touch>()
    fun down(x: Float, y: Float) = synchronized(touches) { touches.addLast(Touch(0, x, y)) }
    fun move(x: Float, y: Float) = synchronized(touches) { if (touches.lastOrNull()?.kind == 1) touches.removeLast(); touches.addLast(Touch(1, x, y)) }
    fun up() = synchronized(touches) { touches.addLast(Touch(2, 0f, 0f)) }
    private var pressed = false; private var held = false; private var tx = 0f; private var ty = 0f; private var far = 0f; private var since = 0f

    // ---- l'œil
    private val vp = FloatArray(16); private val vw = FloatArray(16); private val o = FloatArray(3)
    /** Place à l'écran (0 à 1) d'un point ; éloignement en 3e. */
    fun project(x: Float, y: Float, z: Float): FloatArray { val w = vp[3] * x + vp[7] * y + vp[11] * z + vp[15]; o[0] = ((vp[0] * x + vp[4] * y + vp[8] * z + vp[12]) / w + 1) / 2; o[1] = (1 - (vp[1] * x + vp[5] * y + vp[9] * z + vp[13]) / w) / 2; o[2] = w; return o }
    fun tap(x: Float, y: Float, z: Float): Gesture { project(x, y, z); return Gesture(o[0], o[1]) }
    /** Écart à l'écran entre le doigt et un point, en dp. */
    fun gap(px: Float, py: Float, x: Float, y: Float, z: Float): Float { project(x, y, z); return hypot(px - o[0], (py - o[1]) / aspect) / dp }
    /** Où le doigt touche le plan z = [z] : x et y. */
    fun onWall(px: Float, py: Float, z: Float): FloatArray { val s = shot; val t = tan(s.fov * PIF / 360f); val a = (px * 2 - 1) * t * aspect; val b = (1 - py * 2) * t; val dz = vw[8] * a + vw[9] * b - vw[10]; val k = (z - s.eye[2]) / dz; o[0] = s.eye[0] + (vw[0] * a + vw[1] * b - vw[2]) * k; o[1] = s.eye[1] + (vw[4] * a + vw[5] * b - vw[6]) * k; return o }
    /** Un dp, en unités de la scène, à la distance de [z]. */
    fun unit(x: Float, y: Float, z: Float): Float { project(x, y, z); return dp * 2f * aspect * tan(shot.fov * PIF / 360f) * o[2] }

    private fun aim(l: Look) {
        val s = shot; steep = l.pitch > 28f; val t = tan(l.fov * PIF / 360f); val a = l.pitch * PIF / 180f; val d = max(l.halfW / (aspect * t * (1f - left - right)), l.halfH / (t * (1f - top - bottom))); val lift = (top - bottom) * d * t; val x = l.x + (right - left) * d * t * aspect; val sway = 0.010f * sn(time * 0.31f)
        s.fov = l.fov; s.look[0] = x; s.look[1] = l.y + lift * cs(a); s.look[2] = l.z - lift * sn(a); s.eye[0] = x + sway * d; s.eye[1] = s.look[1] + d * sn(a); s.eye[2] = s.look[2] + d * cs(a); s.focus = d; s.free = l.free
        lens()
    }
    /** La même vue que le moteur, calculée ici : elle sert à viser. */
    private fun lens() {
        val s = shot; val fx = s.look[0] - s.eye[0]; val fy = s.look[1] - s.eye[1]; val fz = s.look[2] - s.eye[2]; val n = 1f / kotlin.math.sqrt(fx * fx + fy * fy + fz * fz); val a = fx * n; val b = fy * n; val c = fz * n; val h = 1f / hypot(a, c); val rx = -c * h; val rz = a * h
        vw[0] = rx; vw[4] = 0f; vw[8] = rz; vw[1] = -rz * b; vw[5] = rz * a - rx * c; vw[9] = rx * b; vw[2] = -a; vw[6] = -b; vw[10] = -c; for (r in 0..2) vw[12 + r] = -(vw[r] * s.eye[0] + vw[4 + r] * s.eye[1] + vw[8 + r] * s.eye[2])
        val k = 1f / tan(s.fov * PIF / 360f); for (q in 0..3) { vp[q * 4] = vw[q * 4] * k / aspect; vp[q * 4 + 1] = vw[q * 4 + 1] * k; vp[q * 4 + 3] = -vw[q * 4 + 2] }
    }
    override fun update(dt: Float) {
        if (asked) { asked = false; place.repeat() }
        time += dt; val s = shot; s.time = time; if (next < 0) place.age += dt; aim(place.look(tall)); s.shAt[0] = 0f; s.shAt[1] = 1.2f; s.shAt[2] = 0.2f; s.shR = 4.2f
        while (true) { val e = synchronized(touches) { touches.removeFirstOrNull() } ?: break; if (next >= 0 || veil > 0.5f) { if (e.kind == 2) pressed = false; continue }
            when (e.kind) { 0 -> { pressed = true; tx = e.x; ty = e.y; far = 0f; since = time; held = place.down(e.x, e.y) }; 1 -> if (pressed) { far = max(far, hypot(e.x - tx, (e.y - ty) / aspect) / dp); if (held) place.move(e.x, e.y) }; else -> if (pressed) { pressed = false; if (held) place.up(far <= 10f && time - since < 0.6f); held = false } } }
        place.step(dt)
        if (next >= 0) { veil = if (forest && at == lineup) 1f else min(1f, veil + dt * 3.4f); if (veil >= 1f) { at = next; next = -1; begun = true; place = make(at); hold = 0.12f; aim(place.look(tall)); place.enter() } } else if (hold > 0f) { hold -= dt; if (hold <= 0f && !begun) { begun = true; place.enter() } } else veil = max(0f, veil - dt * 2.2f)
        s.clear(); s.farBlur = 0.09f; s.nearBlur = 0.12f; s.veil = ss(0f, 1f, veil); s.key[0] = -0.58f; s.key[1] = 0.66f; s.key[2] = 0.48f; val d = plan.case.decor; for (c in 0..2) s.keyC[c] = d.sun * (((d.key shr (16 - 8 * c)) and 255) / 255f).let { it * it }; place.draw(s)
    }

    // ---- poser un objet
    fun put(m: Mesh, x: Float, y: Float, z: Float, k: Float = 1f, yaw: Float = 0f, pitch: Float = 0f, roll: Float = 0f, how: How = How.SOLID, tint: Int = 0xFFFFFF, cast: Float = 1f): Thing { val t = shot.put(m, how, tint, cast); if (how == How.SOLID) for (c in 0..2) t.tint[c] *= t.tint[c]; M4.set(t.m, x, y, z, k, yaw, pitch, roll); return t }
    private val tmp = FloatArray(16)
    /** Pose un objet dans le repère d'un autre. */
    fun on(base: FloatArray, m: Mesh, x: Float, y: Float, z: Float, k: Float = 1f, yaw: Float = 0f, pitch: Float = 0f, roll: Float = 0f, how: How = How.SOLID, tint: Int = 0xFFFFFF, cast: Float = 1f): Thing { val t = shot.put(m, how, tint, cast); if (how == How.SOLID) for (c in 0..2) t.tint[c] *= t.tint[c]; M4.set(tmp, x, y, z, k, yaw, pitch, roll); M4.mul(t.m, base, tmp); return t }
    /** Étire un objet déjà posé, dans son propre repère. */
    fun stretch(t: Thing, x: Float, y: Float, z: Float) { for (r in 0..2) { t.m[r] *= x; t.m[4 + r] *= y; t.m[8 + r] *= z } }
    /** Le sol du jardin : terre moussue, herbes et fleurs, sauf là où [free] le refuse. */
    fun land(free: (Float, Float) -> Boolean) = Land.draw(this, plan.case.decor, free)
    fun grass(tint: Int, free: (Float, Float) -> Boolean) {
        put(Garden.ground, 0f, 0f, 0f, tint = tint, cast = 0f)
        for (i in 0 until 170) { val x = -5.6f + 11.2f * rnd(i, 21); val z = -5.2f + 9.4f * rnd(i, 22); if (free(x, z) || onPath(x, z)) continue; if (i % 3 != 0) { st0(Garden.patch, x, Garden.high(x, z) - 0.01f, z, 0.9f + 0.6f * rnd(i, 23), rnd(i, 24) * 6f, rnd(i, 25), tint); continue }; val w = 0.10f * sn(time * 1.3f + x * 1.7f + z); val y = Garden.high(x, z) - 0.01f; if (i % 9 == 0) put(Garden.daisy, x, y, z, 0.9f + 0.5f * rnd(i, 23), rnd(i, 24) * 6f, w * 0.6f, 0f, cast = 0.5f) else put(Garden.tuft, x, y, z, 0.7f + 0.75f * rnd(i, 23), rnd(i, 24) * 6f, w, 0f, tint = blend(0xD8DCB4, 0xFFFFFF, rnd(i, 25)), cast = 0.5f) }
    }
    private fun st0(m: Mesh, x: Float, y: Float, z: Float, k: Float, yaw: Float, c: Float, tint: Int) { put(m, x, y, z, k, yaw, tint = if (tint == 0xFFFFFF) blend(0xDDE0BE, 0xFFFFFF, c) else tint, cast = 0.4f) }
    private fun onPath(x: Float, z: Float) = abs(x - 0.5f * sn(z * 0.8f)) < 0.55f
    /** Un signe en relief, de hauteur [h], posé dans le repère [base]. */
    fun sign(base: FloatArray, sign: String, x: Float, y: Float, z: Float, h: Float, rgb: Int, glow: Float = 0f): Thing { val t = on(base, bold(sign), x, y, z, h, tint = rgb); if (glow > 0f) { t.glow[0] = 1f; t.glow[1] = 0.62f; t.glow[2] = 0.20f; t.glow[3] = glow }; return t }
    companion object {
        /** Le trait épais des plaques, des roues et des étiquettes, hauteur 1. */
        fun bold(sign: String): Mesh = Relief.mesh(sign, "b") { look(0xFFFFFF, com.goodbrainrot.app.ui.lab.Mat.DUST, 0.45f, bump = 0.1f); with(Relief) { sign(sign, 0.86f, if (sign.length > 1) 0.078f else 0.072f) } }
        /** Une impulsion qui monte puis retombe, de durée [d]. */
        fun pulse(t: Float, d: Float): Float = if (t < 0f || t > d) 0f else sn(PIF * t / d)
        /** Un petit rebond en arrivant à 1. */
        fun back(t: Float): Float { val x = t.coerceIn(0f, 1f) - 1f; return 1f + 2.4f * x * x * x + 1.4f * x * x }
        fun wobble(t: Float) = if (t < 0f) 0f else sn(t * 26f) * kotlin.math.exp(-t * 5f)
        fun near(a: Float, b: Float, e: Float) = abs(a - b) < e
    }
}
