package com.goodbrainrot.app.ui.lab

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.tan

/** Les expériences, dans l'ordre de l'étagère. */
internal enum class Lab { VOLCANO, MAGNET, RAINBOW, TANK }

/** Une découverte à raconter. Chacune ne rapporte ses pièces qu'une fois. */
internal enum class Find(val lab: Lab) { BURP(Lab.VOLCANO), VOLCANO(Lab.VOLCANO), FLOOD(Lab.VOLCANO), FIZZ(Lab.VOLCANO), IRON(Lab.MAGNET), CHAIN(Lab.MAGNET), ALL_IRON(Lab.MAGNET), FIELD(Lab.MAGNET), RAINBOW(Lab.RAINBOW), WATER(Lab.RAINBOW), MIX(Lab.RAINBOW), WHITE(Lab.RAINBOW), CLAY_BOAT(Lab.TANK), OVERLOAD(Lab.TANK), ALL_WET(Lab.TANK) }

/** Un nom, ou une petite remarque, à dire tout de suite ; cela ne rapporte rien. */
internal enum class Word { CLIP, KEY, NAIL, NUT, TOP, CAP, FOIL, MARBLE, NO_WOOD, NO_PLASTIC, NO_FOIL, NO_GLASS, CORK, APPLE, BLOCK, PEBBLE, IRON_KEY, BALL, LUMP }

/** Les petits bruits de l'établi. */
internal enum class Cue { GRAB, CLINK, POWDER, STREAM, DROP, CORK, FIZZ, POP, BURP, GUSH, SPLASH, TICK, SNAP, SLIDE, PLOP, SQUISH, TINK }

/** Un regard : le point visé, l'inclinaison, et ce qui doit tenir dans l'image (demi-largeur, demi-hauteur). */
internal class Look(val x: Float, val y: Float, val z: Float, val pitch: Float, val halfW: Float, val halfH: Float, val fov: Float, val free: Float = 1.6f)

/** Une expérience posée sur l'établi. Tout se passe sur le fil de l'image ; le doigt arrive en fractions d'écran. */
internal abstract class Play(val st: LabStage) {
    abstract val lab: Lab
    /** Pour le banc d'essai : où en est l'expérience. */
    open fun state() = ""
    abstract fun look(tall: Boolean): Look
    abstract fun reset()
    abstract fun step(dt: Float)
    abstract fun draw(s: Shot)
    /** Vrai si le doigt a attrapé quelque chose. */
    abstract fun down(x: Float, y: Float): Boolean
    open fun move(x: Float, y: Float) {}
    open fun up(tap: Boolean) {}
    /** Sa miniature sur l'étagère. */
    abstract fun mini(s: Shot, x: Float, y: Float, z: Float, k: Float)
    /** Quelque chose à nettoyer ? */
    open val messy: Boolean get() = false
}

/** Ce que [LabRenderer] sait filmer : une scène qui avance et dit quoi dessiner. */
internal interface Filmed { val shot: Shot; var aspect: Float; val top: Float; val bottom: Float; val label: String; fun update(dt: Float) }

/** L'établi, le regard, l'étagère des expériences ; confie le reste à l'expérience en cours. */
internal class LabStage(start: Lab = Lab.VOLCANO) : Filmed {
    override val shot = Shot(); @Volatile override var aspect = 1f; override val label get() = lab.name; var time = 0f; private set
    /** Un dp, en fraction de la largeur : pour des cibles assez grandes sous le doigt. */
    @Volatile var dp = 1f / 400f
    val tall: Boolean get() = aspect < 1f
    val edge: Float get() = if (tall) Props.EDGE_TALL else Props.EDGE_LOW
    private val plays = HashMap<Lab, Play>(); private var wasTall: Boolean? = null
    @Volatile var lab = start; private set
    private var next: Lab? = null; private var veil = 1f; private var hold = 0.15f
    private fun of(l: Lab): Play = plays.getOrPut(l) { when (l) { Lab.VOLCANO -> VolcanoPlay(this); Lab.MAGNET -> MagnetPlay(this); Lab.RAINBOW -> RainbowPlay(this); Lab.TANK -> TankPlay(this) } }
    val play: Play get() = of(lab)
    private val finds = ArrayDeque<Find>(); private val cues = ArrayDeque<Pair<Cue, Float>>()
    fun find(f: Find) { synchronized(finds) { finds.addLast(f) } }
    fun cue(c: Cue, v: Float = 1f) { synchronized(cues) { if (cues.size < 24) cues.addLast(c to v) } }
    private val words = ArrayDeque<Word>()
    fun say(w: Word) { synchronized(words) { words.clear(); words.addLast(w) } }
    fun takeWord(): Word? = synchronized(words) { words.removeFirstOrNull() }
    fun takeFind(): Find? = synchronized(finds) { finds.removeFirstOrNull() }
    fun takeCue(): Pair<Cue, Float>? = synchronized(cues) { cues.removeFirstOrNull() }
    @Volatile var messy = false; private set
    /** Sans rien faire depuis (secondes). */
    var idle = 0f
    /** Part du haut de l'écran à laisser libre : barre du système (elle avale les touchers) et boutons. */
    @Volatile override var top = 0f
    /** Et du bas : la barre de navigation, et la phrase quand l'écran est debout (elle se pose sur le tiroir). */
    @Volatile override var bottom = 0f

    // ---- le doigt : posé par le fil de l'écran, lu par celui de l'image
    private class Touch(val kind: Int, val x: Float, val y: Float); private val touches = ArrayDeque<Touch>()
    fun down(x: Float, y: Float) = synchronized(touches) { touches.addLast(Touch(0, x, y)) }
    fun move(x: Float, y: Float) = synchronized(touches) { if (touches.lastOrNull()?.kind == 1) touches.removeLast(); touches.addLast(Touch(1, x, y)) }
    fun up() = synchronized(touches) { touches.addLast(Touch(2, 0f, 0f)) }
    @Volatile private var wipe = false
    fun restart() { wipe = true }
    private var held = false; private var pressed = false; private var tx = 0f; private var ty = 0f; private var far = 0f; private var since = 0f

    // ---- l'œil
    private val vp = FloatArray(16); private val pr = FloatArray(16); private val vw = FloatArray(16); private val at = FloatArray(3)
    val ray = FloatArray(6)
    /** Rayon du doigt : départ (0..2) et direction (3..5). */
    fun aim(x: Float, y: Float): FloatArray {
        val s = shot; val t = tan(s.fov * PI.toFloat() / 360f); val a = (x * 2 - 1) * t * aspect; val b = (1 - y * 2) * t
        for (k in 0..2) { ray[k] = s.eye[k]; ray[3 + k] = vw[4 * k] * a + vw[1 + 4 * k] * b - vw[2 + 4 * k] }; return ray
    }
    /** Place à l'écran (0 à 1) d'un point ; éloignement en 3e. */
    fun project(x: Float, y: Float, z: Float, o: FloatArray = at): FloatArray { val w = vp[3] * x + vp[7] * y + vp[11] * z + vp[15]; o[0] = ((vp[0] * x + vp[4] * y + vp[8] * z + vp[12]) / w + 1) / 2; o[1] = (1 - (vp[1] * x + vp[5] * y + vp[9] * z + vp[13]) / w) / 2; o[2] = w; return o }
    /** Écart à l'écran entre le doigt et un point, en dp. */
    fun gap(px: Float, py: Float, x: Float, y: Float, z: Float): Float { project(x, y, z); return hypot(px - at[0], (py - at[1]) / aspect) / dp }

    private var lift = 0f
    /**
     * Le recul de l'œil : l'expérience tient en largeur, l'étagère entière passe sous [top] et le premier rang au-dessus de [bottom].
     * L'œil monte d'abord ([lift]) s'il reste de la place, et ne recule que s'il le faut.
     */
    private fun room(l: Look, t: Float, a: Float): Float {
        var d = max(l.halfW / (aspect * t), l.halfH / t); val z1 = if (tall) 3.50f else 2.30f; val sy = shelfY + 0.60f - l.y; val sz = SHELF_Z - l.z; val fz = z1 - l.z
        for (k in 0 until 60) {
            val least = sy * cs(a) - sz * sn(a) - (1f - 2f * top) * (d - sy * sn(a) - sz * cs(a)) * t; val most = -l.y * cs(a) - fz * sn(a) + (1f - 2f * bottom) * (d + l.y * sn(a) - fz * cs(a)) * t
            if (least <= most || !tall && least <= 0f) { lift = if (tall) min(max(0f, least), most) else max(0f, least); return d }; lift = max(0f, (least + most) / 2); d *= 1.015f
        }
        return d
    }

    override fun update(dt: Float) {
        time += dt; idle += dt; val s = shot; s.time = time; if (wasTall != tall) { wasTall = tall; plays.clear() }
        val p = play; val l = p.look(tall); val t = tan(l.fov * PI.toFloat() / 360f); val a = l.pitch * PI.toFloat() / 180f; val d = room(l, t, a); val sway = 0.012f * sn(time * 0.31f)
        s.fov = l.fov; s.look[0] = l.x; s.look[1] = l.y + lift * cs(a); s.look[2] = l.z - lift * sn(a); s.eye[0] = l.x + sway * d; s.eye[1] = s.look[1] + d * sn(a); s.eye[2] = s.look[2] + d * cs(a); s.focus = d; s.free = l.free
        s.shAt[0] = 0f; s.shAt[1] = 0.5f; s.shAt[2] = if (tall) 0.7f else 0.3f; s.shR = if (tall) 4f else 3.9f; LabEngine.camera(s, aspect, pr, vw, vp)
        while (true) { val e = synchronized(touches) { touches.removeFirstOrNull() } ?: break; if (next != null || veil > 0.6f) { if (e.kind == 2) pressed = false; continue }
            when (e.kind) {
                0 -> { idle = 0f; pressed = true; tx = e.x; ty = e.y; far = 0f; since = time; held = p.down(e.x, e.y) }
                1 -> if (pressed) { idle = 0f; far = max(far, hypot(e.x - tx, (e.y - ty) / aspect) / dp); if (held && far > 9f) p.move(e.x, e.y) }
                2 -> if (pressed) { pressed = false; idle = 0f; val tap = far <= 9f && time - since < 0.6f; if (held) p.up(tap) else if (tap) shelfTap(tx, ty); held = false } } }
        if (wipe) { wipe = false; p.reset(); cue(Cue.SLIDE) }
        p.step(dt); messy = p.messy
        // le voile : on change d'expérience
        if (next != null) { veil = min(1f, veil + dt * 4.5f); if (veil >= 1f) { lab = next!!; next = null; hold = 0.12f; play.reset() } } else if (hold > 0f) hold -= dt else veil = max(0f, veil - dt * 2.6f)
        s.clear(); s.veil = ss(0f, 1f, veil); put(if (tall) Props.benchTall else Props.benchLow, How.BENCH, 0f, 0f, 0f); if (tall) { put(Props.front, How.SOLID, 0f, 0f, 0f, cast = 0.95f); s.lamp(1, -0.4f, 0.1f, edge + 2.0f, 4.2f, 5.2f, 3.7f, 2.3f) }; shelf(s); play.draw(s)
    }
    fun put(m: Mesh, how: How, x: Float, y: Float, z: Float, k: Float = 1f, yaw: Float = 0f, tint: Int = 0xFFFFFF, cast: Float = 1f): Thing { val t = shot.put(m, how, tint, cast); M4.set(t.m, x, y, z, k, yaw); return t }

    // ---- l'étagère : une miniature par expérience ; celle qu'on fait est éclairée
    private fun spotX(i: Int): Float { val n = Lab.entries.size; return if (tall) (i - (n - 1) / 2f) * min(1.15f, 4.3f / max(1, n)) else { val half = (n + 1) / 2; if (i < half) -SIDE - (half - 1 - i) * 1.3f else SIDE + (i - half) * 1.3f } }
    private val shelfY: Float get() = if (tall) Props.SHELF_TALL else Props.SHELF_LOW
    private fun shelf(s: Shot) {
        put(if (tall) Props.shelfTall else Props.shelfLow, How.SOLID, 0f, 0f, 0f, cast = 0.95f); s.lamp(0, spotX(lab.ordinal) - 0.15f, shelfY + 1.25f, SHELF_Z + 0.75f, 2.1f, 3.4f, 2.4f, 1.4f)
        for (l in Lab.entries) of(l).mini(s, spotX(l.ordinal), shelfY, SHELF_Z + 0.02f, if (l == lab) 1.06f else 0.95f)
    }
    private fun shelfTap(x: Float, y: Float) { var best: Lab? = null; var g = 52f; for (l in Lab.entries) { val q = gap(x, y, spotX(l.ordinal), shelfY + 0.35f, SHELF_Z); if (q < g) { g = q; best = l } }; best?.let { if (it != lab) { next = it; cue(Cue.GRAB) } } }
    companion object { const val SHELF_Z = -2.02f; private const val SIDE = 2.45f }
}

/** Avance en douceur vers un but. */
internal fun ease(a: Float, b: Float, rate: Float, dt: Float) = a + (b - a) * (1f - Math.exp((-rate * dt).toDouble()).toFloat())
internal fun easeAngle(a: Float, b: Float, rate: Float, dt: Float): Float { var d = (b - a) % TAU; if (d > PI) d -= TAU; if (d < -PI) d += TAU; return a + d * (1f - Math.exp((-rate * dt).toDouble()).toFloat()) }
internal fun near(a: Float, b: Float, e: Float) = abs(a - b) < e
