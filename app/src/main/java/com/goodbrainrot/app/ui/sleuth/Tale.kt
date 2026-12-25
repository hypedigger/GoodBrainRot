package com.goodbrainrot.app.ui.sleuth

import android.opengl.Matrix
import com.goodbrainrot.app.ui.forest.BARK
import com.goodbrainrot.app.ui.forest.CLOTH
import com.goodbrainrot.app.ui.forest.ForestLight
import com.goodbrainrot.app.ui.forest.LEAF
import com.goodbrainrot.app.ui.forest.MOSS
import com.goodbrainrot.app.ui.forest.SMOOTH
import com.goodbrainrot.app.ui.forest.STONE
import com.goodbrainrot.app.ui.forest.WOOD
import com.goodbrainrot.app.ui.forest.frond
import com.goodbrainrot.app.ui.forest.leaflet
import com.goodbrainrot.app.ui.forest.rope
import com.goodbrainrot.app.ui.forest.sheet
import com.goodbrainrot.app.ui.forest.shroom
import com.goodbrainrot.app.ui.forest.wild
import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.garden.SN
import com.goodbrainrot.app.ui.garden.sstep
import com.goodbrainrot.app.ui.toy.ToyScene
import com.goodbrainrot.app.ui.toy.brick
import com.goodbrainrot.app.ui.toy.drum
import com.goodbrainrot.app.ui.toy.paint
import com.goodbrainrot.app.ui.toy.paintMix
import com.goodbrainrot.app.ui.toy.pebble
import com.goodbrainrot.app.ui.toy.rgb
import com.goodbrainrot.app.ui.toy.turned
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

import com.goodbrainrot.app.ui.forest.Actor
import com.goodbrainrot.app.ui.forest.Bone
import com.goodbrainrot.app.ui.forest.Rig

private const val TAU = 6.2831853f

/** Où en est la chose de l'affaire : là, pendant la première scène ; partie ; ou revenue, à la fête. */
internal enum class Phase { BEFORE, GONE, HOME }

/**
 * Une affaire mise en scène dans son lieu : ce qui se passe au début, ce qui manque ensuite, et comment tout finit. Tout se calcule de
 * l'heure [t] de la phase ; seuls les bruits et les poussières se déclenchent, une fois, en franchissant un instant ([hit]).
 */
internal abstract class Tale(b: MB, protected val p: Place) : Props(b, 17) {
    abstract val all: List<SMesh>
    /** Ce que la première scène regarde : centre, largeur, hauteur. */
    open val look = floatArrayOf(-0.35f, 0.95f, -0.3f, 2.9f, 2.0f)
    /** La première scène dure jusque-là ; [shock] : l'instant où les deux amis sursautent. */
    open val span = 4.7f; open val shock = 1.7f
    /** Où chacun se tient ; une histoire peut placer les siens autrement. */
    open val marks: Marks get() = p.marks
    /** À la fête, un moment qui se regarde de plus près : centre, largeur, hauteur ; null : tout le lieu. */
    open fun view(t: Float): FloatArray? = null
    /** Tous les suspects doivent être là dès la première scène. */
    open val crowded = false
    protected val hx get() = p.hero[0]; protected val hy get() = p.hero[1]; protected val hz get() = p.hero[2]
    protected fun hit(was: Float, t: Float, x: Float) = was < x && t >= x
    /** Les lampes du lieu (0..1). */
    open fun lamp(ph: Phase, t: Float) = 1f
    /** La première scène ; [friends] : les deux amis, puis les suspects si [crowded]. */
    abstract fun intro(g: SleuthScene, t: Float, was: Float, friends: List<Actor>)
    /** Ce qui se voit, à chaque image ; [from] : d'où revient la chose, à la fête. */
    abstract fun draw(g: SleuthScene, ph: Phase, t: Float, from: FloatArray?)
    /** Le farceur se montre. */
    open fun reveal(g: SleuthScene, t: Float, was: Float, bad: Actor) {}
    /** La fête ; [guests] : tout le monde, le farceur en premier. */
    open fun party(g: SleuthScene, t: Float, was: Float, guests: List<Actor>) {}
    /** À la fête, une posture particulière pour l'invité [i] (le farceur en 0), juste avant le squelette ; renvoie vrai s'il ne fait plus que cela. */
    open fun pose(g: SleuthScene, a: Actor, i: Int, r: Rig, t: Float) {}
    /** À partir de là, les invités ne sautent plus : ils suivent [pose]. */
    open val show = 1e9f
    /** Le petit reste que le farceur a laissé près de son mot ; null : rien. */
    open val trace: SMesh? = null

    private val way = FloatArray(5)
    /** De la cachette à sa place, par un arc : x, y, z, avancée (0..1), taille. */
    protected fun fly(t: Float, from: FloatArray?, x: Float, y: Float, z: Float, lift: Float = 0.52f, late: Float = 0.75f, long: Float = 0.75f): FloatArray { val f = from ?: p.mouth(p.site.spots[0]); val u = ((t - late) / long).coerceIn(0f, 1f); val e = u * u * (3f - 2f * u)
        way[0] = f[0] + (x - f[0]) * e; way[1] = (f[1] - 0.05f) * (1f - e) + y * e + lift * 4f * e * (1f - e); way[2] = f[2] + (z - f[2]) * e; way[3] = e; way[4] = (if (u <= 0f) 0.72f else 0.72f + 0.28f * e) * min(1f, max(0f, t - late + 0.5f) * 5f); return way }
    // ---- ce qui se pose sur un animal : dans le repère de sa tête, au ras de la gueule
    private val on = FloatArray(16)
    /** Le repère de la gueule, tourné comme la tête ; [y], [z] : décalage depuis le museau, à la taille de l'animal. */
    protected fun face(a: Actor, x: Float = 0f, y: Float = 0f, z: Float = 0f): FloatArray { val n = a.beast?.a?.nose ?: return on.also { Matrix.setIdentityM(it, 0) }; System.arraycopy(a.rig.bones, Bone.HEAD * 16, on, 0, 16); Matrix.translateM(on, 0, x, n[0] + y, n[1] + z); return on }
    protected fun ease(t: Float, a: Float, b: Float): Float { val u = ((t - a) / (b - a)).coerceIn(0f, 1f); return u * u * (3f - 2f * u) }
    /** Un petit rebond d'arrivée : 0, dépasse 1, puis 1. */
    protected fun pop(t: Float, a: Float, d: Float = 0.45f): Float { val u = ((t - a) / d).coerceIn(0f, 1f); return if (u <= 0f) 0f else 1f + 2.4f * (u - 1f).pow(3) + 1.4f * (u - 1f).pow(2) }
    protected fun SMesh.show(g: SleuthScene, m: FloatArray, shade: Boolean = true) = g.put(this, m, 0f, shade, p.mirror == p.mirror).also { it.twoSided = true }
    /** L'air [song] : hauteur (Hz) et durée de chaque note, à partir de [at]. */
    protected fun play(g: SleuthScene, was: Float, t: Float, at: Float, beat: Float, song: IntArray, each: (Int) -> Unit) { var x = at; var i = 0; while (i < song.size) { if (song[i] > 0 && hit(was, t, x)) { g.snd("note", 0.55f, 440f * 2f.pow((song[i] - 69) / 12f)); each(i / 2) }; x += beat * song[i + 1]; i += 2 } }
    companion object { /** « Au clair de la lune », air traditionnel. */ val MOON = intArrayOf(72, 1, 72, 1, 72, 1, 74, 1, 76, 2, 74, 2, 72, 1, 76, 1, 74, 1, 74, 1, 72, 4)
        /** La chose est revenue à sa place, à la fête. */ const val HOME = 1.5f }
}

// ------------------------------------------------------------------ 1. le gâteau disparu
internal class CakeTale(b: MB, p: Place) : Tale(b, p) {
    private val cake: SMesh; private val stand: SMesh; private val candle: SMesh; private val crumbs: SMesh
    override val trace: SMesh; override val all: List<SMesh>
    init {
        stand = take { wild(SMOOTH, 0.45f) { paint(rgb(0xF4EEE2)); turned(floatArrayOf(0f, 0.012f, 0.03f, 0.09f, 0.135f, 0.150f, 0.168f), floatArrayOf(0.125f, 0.120f, 0.045f, 0.030f, 0.060f, 0.275f, 0.290f), 48, 34); spun(floatArrayOf(0.168f, 0.158f, 0.156f), floatArrayOf(0.290f, 0.275f, 0f), 48, null) { _, _ -> paint(rgb(0xF4EEE2)) } }
            wild(SMOOTH, 0.3f) { paint(rgb(0x5E86A8)); val p = FloatArray(49 * 3); for (i in 0..48) { val a = i * TAU / 48; p[i * 3] = sin(a) * 0.288f; p[i * 3 + 1] = 0.168f; p[i * 3 + 2] = cos(a) * 0.288f }; rope(p, 0.006f, 0.006f, 6, 1) } }
        cake = take { val sponge = rgb(0xD9A25C); val icing = rgb(0xFBF1E2); val jam = rgb(0xB52F38)
            for (i in 0..1) { val y = i * 0.105f; wild(CLOTH, 0f) { drum(0f, y, 0f, 0.225f, 0.090f, 0.018f, 48) { u, _ -> paint(sponge, 0.90f + 0.16f * SN.vn(u * 40f, i.toFloat(), 3, 40)) } }; wild(SMOOTH, 0.35f) { paint(jam); drum(0f, y + 0.084f, 0f, 0.228f, 0.016f, 0.007f, 48) } }
            // le glaçage coule sur les bords
            wild(SMOOTH, 0.28f) { paint(icing); spun(floatArrayOf(0.176f, 0.186f, 0.204f, 0.222f, 0.228f, 0.228f), floatArrayOf(0.231f, 0.240f, 0.240f, 0.225f, 0.19f, 0f), 72, { u, v -> 1f + 0.012f * sin(u * TAU * 9f) * (1f - v) }) { _, _ -> paint(icing) }; for (i in 0 until 13) { val a = i * TAU / 13f + 0.1f; val l = 0.030f + 0.045f * SN.hash(i, 2, 2); pebble(sin(a) * 0.231f, 0.188f - l * 0.7f, cos(a) * 0.231f, 0.026f, l, 0.018f, 10, 10, 2.4f) } }
            wild(SMOOTH, 0.18f) { for (i in 0 until 9) { val a = i * TAU / 9f; paint(icing); for (q in 0..2) pebble(sin(a) * 0.165f, 0.236f + q * 0.016f, cos(a) * 0.165f, 0.034f - q * 0.010f, 0.013f, 0.034f - q * 0.010f, 8, 12) } }
            for (i in 0 until 9) { val a = i * TAU / 9f; berry(sin(a) * 0.165f, 0.292f, cos(a) * 0.165f, 0.030f, i) }; berry(0f, 0.262f, 0f, 0.045f, 11); for (i in 0..2) berry(sin(i * 2.1f) * 0.065f, 0.250f, cos(i * 2.1f) * 0.065f, 0.034f, 20 + i) }
        candle = take { wild(SMOOTH, 0.2f) { val p = nv; spun(floatArrayOf(0f, 0.11f, 0.115f), floatArrayOf(0.011f, 0.011f, 0f), 12, null) { u, v -> paint(if (((u + v * 3f) * 2f) % 1f < 0.5f) rgb(0xF6EFE2) else rgb(0xE07A5E)) }; if (p < 0) paint(cream); paint(rgb(0x4A3A30)); rope(floatArrayOf(0f, 0.11f, 0f, 0.002f, 0.13f, 0f), 0.002f, 0.002f, 5, 2) }; wild(SMOOTH, 0f, 1.6f) { paint(rgb(0xFFC04A)); pebble(0f, 0.156f, 0f, 0.013f, 0.026f, 0.013f, 10, 10, 2f, 0.5f) } }
        crumbs = take { wild(CLOTH, 0f) { for (i in 0 until 34) { val a = rnd.nextFloat() * TAU; val r = 0.20f * sqrt(rnd.nextFloat()); val s = 0.006f + 0.012f * rnd.nextFloat(); paint(if (i % 4 == 0) rgb(0xFBF1E2) else rgb(0xD9A25C)); pebble(sin(a) * r, s * 0.6f, cos(a) * r, s, s * 0.7f, s * 0.8f, 5, 7) } } }
        trace = take { wild(CLOTH, 0f) { for (i in 0 until 9) { val a = i * 2.4f; val r = 0.02f + 0.016f * i; paint(rgb(if (i % 4 == 0) 0xFBF1E2 else 0xD9A25C)); pebble(sin(a) * r, 0.010f, cos(a) * r, 0.016f, 0.010f, 0.013f, 5, 7) } } }
        all = listOf(cake, stand, candle, crumbs, trace)
    }
    override fun lamp(ph: Phase, t: Float) = if (ph == Phase.BEFORE && t > 1.7f && t < 3.6f) 0f else 1f
    override fun intro(g: SleuthScene, t: Float, was: Float, friends: List<Actor>) {
        if (hit(was, t, 1.7f)) { g.snd("gz_done", 0.5f, 0.6f); friends.forEach { it.startle() } }
        if (hit(was, t, 2.3f)) g.snd("gz_swish", 0.7f, 0.8f); if (hit(was, t, 2.8f)) g.snd("gz_swish", 0.5f, 1.3f)
        if (hit(was, t, 3.6f)) { g.snd("vv_pick2", 0.5f, 0.8f); friends.forEach { it.startle() }; g.puffs(hx, 0.85f, hz, 8, 0.8f) }
    }
    override fun draw(g: SleuthScene, ph: Phase, t: Float, from: FloatArray?) { val c = g.time()
        when (ph) {
            Phase.BEFORE -> { val shake = if (t > 2.3f && t < 2.8f) 0.012f * sin(c * 60f) else 0f; put(g, hx + shake, hy, hz, 20f, if (t < 2.8f) 1f else 0f, if (t < 2.3f) 4 else 0, true, c) }
            Phase.GONE -> put(g, hx, hy, hz, 0f, 0f, 0, true, c)
            Phase.HOME -> { put(g, hx, hy, hz, 0f, 0f, 0, true, c); val f = fly(t, from, hx, hy + 0.16f, hz); put(g, f[0], f[1], f[2], 160f * f[3], f[4], if (t >= HOME) 6 else 0, false, c) } }
    }
    override fun party(g: SleuthScene, t: Float, was: Float, guests: List<Actor>) { if (hit(was, t, HOME)) { g.snd("vv_land", 0.4f, 1.2f); g.snd("vv_star", 0.5f, 1f); g.puffs(hx, 0.85f, hz, 8, 0.7f) } }
    /** Le gâteau, son plat, les miettes : [size] du gâteau (0 : parti), [candles] allumées. */
    private fun put(g: ToyScene, x: Float, y: Float, z: Float, spin: Float, size: Float, candles: Int, plate: Boolean, t: Float) {
        if (plate) { g.put(stand, set { mv(x, y, z) }, 0f, true, false); if (size < 0.5f) g.put(crumbs, set { mv(x, y + 0.162f, z) }, 0f, false, false) }
        if (size > 0.02f) { val h = y + (if (plate) 0.160f else 0f); g.put(cake, set { mv(x, h, z); turn(spin, 0f, 1f, 0f); scl(size) }, 0f, true, false)
            for (i in 0 until candles) { val a = i * TAU / 6f + 0.35f; val c = g.put(candle, set { mv(x, h, z); turn(spin, 0f, 1f, 0f); scl(size); mv(sin(a) * 0.105f, 0.228f, cos(a) * 0.105f) }, 0f, false, false); c.glow = 0.12f * sin(t * 9f + i * 2f) } }
    }
}
