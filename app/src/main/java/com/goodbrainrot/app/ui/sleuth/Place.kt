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

import com.goodbrainrot.app.ui.toy.ToyLight

private const val TAU = 6.2831853f
private const val PIF = 3.1415927f

/** L'établi : les bois, les vanneries, la vaisselle et les gestes communs à tous les lieux des enquêtes. */
internal abstract class Props(protected val b: MB, seed: Int) {
    protected val rnd = Random(seed)
    protected fun take(block: MB.() -> Unit): SMesh { b.clear(); b.block(); return b.build() }
    /** Maillage fabriqué [k] fois plus grand, dessiné d'autant plus petit : le grain de sa matière est plus fin. */

    protected fun grown(k: Float, block: MB.() -> Unit): SMesh { b.clear(); b.block(); for (i in 0 until b.nv) for (e in 0..2) b.v[i * 12 + e] *= k; return b.build() }
    protected val honey = rgb(0xB98452); protected val oak = rgb(0x9A6A40); protected val walnut = rgb(0x6E4A30); protected val pale = rgb(0xD9B384); protected val cream = rgb(0xF0E2C6); protected val brass = rgb(0xC79A4A)
    protected inline fun MB.at(x: Float, y: Float, z: Float, turn: Float = 0f, block: MB.() -> Unit) { push(); translate(x, y, z); if (turn != 0f) rotate(turn, 0f, 1f, 0f); block(); pop() }
    protected fun MB.spun(ys: FloatArray, rs: FloatArray, seg: Int, disp: ((Float, Float) -> Float)? = null, color: ((Float, Float) -> Unit)? = null) = lathe(ys, rs, seg, disp, color)
    protected fun MB.board(cx: Float, cy: Float, cz: Float, hx: Float, hy: Float, hz: Float, c: FloatArray, r: Float = 0.012f, gloss: Float = 0.10f) = wild(WOOD, gloss) { paint(c, 0.90f + 0.16f * rnd.nextFloat()); brick(cx, cy, cz, hx, hy, hz, r) }
    /** Un disque épais et bombé, plat dans le plan xy, un peu plus haut que large vers le haut ([rise]). */
    protected fun MB.disc(r: Float, rise: Float, thick: Float = 0.012f) { val n = 40; val rr = floatArrayOf(0f, 0.5f, 0.9f, 0.98f, 1f, 1f); val zz = floatArrayOf(1f, 1f, 1f, 0.8f, 0.3f, -0.5f); val p = FloatArray(rr.size * (n + 1) * 3); val ref = FloatArray(p.size); for (i in rr.indices) for (j in 0..n) { val a = (j % n) * TAU / n; val k = (i * (n + 1) + j) * 3; p[k] = sin(a) * r * rr[i]; p[k + 1] = cos(a) * r * rr[i] * (if (cos(a) < 0f) 0.55f + rise else 1f); p[k + 2] = thick * zz[i]; ref[k] = sin(a) * (if (i > 3) 1f else 0f); ref[k + 1] = cos(a) * (if (i > 3) 1f else 0f); ref[k + 2] = 1f }; grid(rr.size, n + 1, p, FloatArray(rr.size * (n + 1) * 2), ref, null, true) }
    /** Un creux sombre, dans le plan xy. */
    protected fun MB.hole(x: Float, y: Float, z: Float, w: Float, h: Float) = wild(SMOOTH, 0f) { paint(rgb(0x2A1A10)); brick(x, y, z, w, h, 0.004f, 0.003f) }
    protected fun MB.carve(x: Float, y: Float, z: Float, s: Float) = wild(LEAF, 0.10f) { for (i in 0 until 5) { push(); translate(x, y - s * 0.45f, z); rotate((i - 2) * 42f, 0f, 0f, 1f); paint(rgb(0x7E9150), 0.95f); leaf(s * (1.15f - 0.16f * abs(i - 2)), s * 0.24f, 0.25f, 0.05f); pop() } }
    protected fun MB.jar(x: Float, y: Float, z: Float, r: Float, h: Float, jam: FloatArray, cap: FloatArray) = at(x, y, z) { wild(SMOOTH, 0.55f, 0.02f) { turned(floatArrayOf(0f, 0.004f, h * 0.1f, h * 0.7f, h * 0.86f, h * 0.90f), floatArrayOf(0f, r * 0.88f, r, r, r * 0.80f, r * 0.76f), 26, 18) { _, v -> if (v > 0.80f) paint(rgb(0xE6E2D4)) else paint(jam, 0.85f + 0.3f * v) } }
        wild(CLOTH, 0f) { spun(floatArrayOf(h * 0.74f, h * 0.90f, h * 1.02f, h * 1.05f), floatArrayOf(r * 1.12f, r * 0.90f, r * 0.78f, 0f), 30, { u, v -> 1f + 0.10f * sin(u * TAU * 10f) * (1f - v) }) { u, _ -> paint(cap, 0.86f + 0.14f * sin(u * TAU * 10f)) } }; wild(CLOTH, 0f) { paint(rgb(0xB8443A)); drum(0f, h * 0.87f, 0f, r * 0.94f, h * 0.05f, 0.004f, 24) }
        wild(SMOOTH, 0.02f) { paint(cream); brick(0f, h * 0.42f, r * 0.985f, r * 0.42f, h * 0.15f, 0.006f, 0.004f) } }
    protected fun MB.plate(x: Float, y: Float, z: Float, r: Float, c: FloatArray) = at(x, y + r, z) { push(); rotate(78f, 1f, 0f, 0f); wild(SMOOTH, 0.40f) { spun(floatArrayOf(-0.014f, 0.004f, 0.012f, 0.002f, -0.002f), floatArrayOf(r * 0.6f, r, r * 0.98f, r * 0.62f, 0f), 40, null) { _, v -> if (v in 0.2f..0.62f) paint(c) else paint(rgb(0xF2EADA)) } }; pop() }
    protected fun MB.mug(x: Float, y: Float, z: Float, c: FloatArray) = at(x, y, z) { wild(SMOOTH, 0.40f) { paint(c); turned(floatArrayOf(0f, 0.004f, 0.05f, 0.10f, 0.104f, 0.098f), floatArrayOf(0f, 0.044f, 0.050f, 0.048f, 0.045f, 0.040f), 24, 16); rope(floatArrayOf(0.046f, 0.078f, 0f, 0.078f, 0.072f, 0f, 0.078f, 0.036f, 0f, 0.046f, 0.026f, 0f), 0.008f, 0.008f, 8, 5) } }
    protected fun MB.stool() { wild(WOOD, 0.16f) { for (i in 0..2) { val a = i * TAU / 3f; paint(walnut); rope(floatArrayOf(sin(a) * 0.17f, 0f, cos(a) * 0.17f, sin(a) * 0.12f, 0.18f, cos(a) * 0.12f, sin(a) * 0.09f, 0.34f, cos(a) * 0.09f), 0.022f, 0.026f, 10, 3) }; paint(honey); drum(0f, 0.33f, 0f, 0.21f, 0.05f, 0.018f, 40) { _, _ -> paint(honey) } }; wild(CLOTH, 0f) { pebble(0f, 0.395f, 0f, 0.19f, 0.035f, 0.19f, 12, 26, 2.6f) { x, _, z -> paint(if (sin(atan2(x, z) * 6f) > 0f) rgb(0xB8493C) else rgb(0xE3CFA6)) } } }
    protected fun MB.berry(x: Float, y: Float, z: Float, r: Float, k: Int) { wild(SMOOTH, 0.45f) { pebble(x, y, z, r, r * 1.15f, r, 14, 18, 2f, 0f) { a, c, d -> val seed = SN.vn(atan2(a, d) * 6f + k, c * 7f, 5); paint(rgb(0xC62A2C), if (seed > 0.72f) 1.35f else 0.95f) } }; wild(LEAF, 0.1f) { for (i in 0 until 5) { push(); translate(x, y + r * 0.95f, z); rotate(i * 72f + k * 20f, 0f, 1f, 0f); rotate(68f, 1f, 0f, 0f); paint(rgb(0x6E9A3C)); leaflet(r * 0.8f, r * 0.2f, 0.3f, 0.3f); pop() } } }
    /** Vannerie : brins croisés autour d'un panier rond ; [lid] : le couvercle. */
    protected fun MB.wicker(r: Float, lid: Boolean) { val straw = rgb(0xC99A58); val dark = rgb(0x9A6E3A)
        if (lid) { for (i in 0 until 9) { val q = r * 1.04f * (i + 0.6f) / 9f; val h = 0.075f * (1f - (q / r / 1.04f).pow(2)); val m = max(10, 6 * i + 8); val p = FloatArray((m + 1) * 3); for (j in 0..m) { val a = j * TAU / m; p[j * 3] = sin(a) * q; p[j * 3 + 1] = h + 0.005f * sin(a * m / 2f); p[j * 3 + 2] = cos(a) * q + r }; wild(CLOTH, 0.05f) { paint(if (i % 2 == 0) straw else dark, 0.95f); rope(p, 0.019f, 0.019f, 6, 1) } }; wild(CLOTH, 0.05f) { paint(dark); pebble(0f, 0.095f, r, 0.034f, 0.026f, 0.034f, 8, 12) } }
        else { for (i in 0 until 11) { val y = 0.015f + i * 0.029f; val q = r * (0.80f + 0.24f * sin((i / 10f) * 1.9f)); val m = 40; val p = FloatArray((m + 1) * 3); for (j in 0..m) { val a = j * TAU / m; val e = q + 0.013f * (if ((i + j) % 2 == 0) 1f else -1f) * (if (i == 10) 0f else 1f); p[j * 3] = sin(a) * e; p[j * 3 + 1] = y; p[j * 3 + 2] = cos(a) * e }; wild(CLOTH, 0.05f) { val s = nv; paint(if (i == 10) dark else straw); rope(p, if (i == 10) 0.024f else 0.0165f, if (i == 10) 0.024f else 0.0165f, 6, 1); for (k in s until nv) v[k * 12 + 11] = 0.55f + 0.45f * sstep(0f, 0.2f, v[k * 12 + 1]) } }
            wild(SMOOTH, 0f) { paint(rgb(0x3A2616)); drum(0f, 0.01f, 0f, r * 0.84f, 0.20f, 0.02f, 28) } } }
    protected val m = FloatArray(16)
    protected inline fun set(block: () -> Unit): FloatArray { Matrix.setIdentityM(m, 0); block(); return m }
    protected fun mv(x: Float, y: Float, z: Float) = Matrix.translateM(m, 0, x, y, z)
    protected fun turn(a: Float, x: Float, y: Float, z: Float) = Matrix.rotateM(m, 0, a, x, y, z)
    protected fun scl(x: Float, y: Float = x, z: Float = x) = Matrix.scaleM(m, 0, x, y, z)
    /** Couleur prise dans une liste, pour les séries. */
    protected fun hue(vararg c: Long) = List(c.size) { rgb(c[it]) }
    /** Un jeune arbre : le tronc et deux branches ; son houppier ; un buisson de fougère. */
    protected fun MB.sapling() {  wild(BARK, 0.02f) { val n = 16; spun(FloatArray(n) { 3.6f * (it / (n - 1f)).pow(1.3f) }, FloatArray(n) { val y = 3.6f * (it / (n - 1f)).pow(1.3f); 0.150f * (1f + 0.75f * exp(-y / 0.14f) - 0.10f * y) }, 40, { u, v -> 1f + 0.10f * (SN.fbm(u * 7f, v * 6f, 3, 8, 7, 0) - 0.5f) * 2f + exp(-v * 14f) * 0.25f * sin(u * TAU * 4f) }) { _, _ -> paint(rgb(0xAF8A70)) } }
            wild(BARK, 0.02f) { paint(rgb(0xAF8A70)); rope(floatArrayOf(0f, 1.75f, 0f, 0.28f, 2.10f, 0.08f, 0.62f, 2.34f, 0.12f), 0.055f, 0.022f, 10, 4); rope(floatArrayOf(0f, 2.05f, 0f, -0.22f, 2.36f, 0.12f, -0.42f, 2.70f, 0.18f), 0.048f, 0.022f, 10, 4) } }
    protected fun MB.foliage(lite: FloatArray, deep: FloatArray, n: Int = 420) {  wild(LEAF, 0.12f) { for (i in 0 until n) { val k = i % 5; val c = listOf(floatArrayOf(0.62f, 2.46f, 0.14f, 0.40f), floatArrayOf(-0.42f, 2.78f, 0.18f, 0.44f), floatArrayOf(0.12f, 2.95f, 0.05f, 0.52f), floatArrayOf(0.95f, 2.72f, 0.0f, 0.38f), floatArrayOf(-0.05f, 2.62f, 0.28f, 0.34f))[k]; val h = 1f - 2f * rnd.nextFloat(); val a = rnd.nextFloat() * TAU; val q = sqrt(1f - h * h); val r = c[3] * (0.72f + 0.28f * rnd.nextFloat())
                push(); translate(c[0] + q * sin(a) * r, c[1] + h * r * 0.72f, c[2] + q * cos(a) * r); rotate(a * 57.3f, 0f, 1f, 0f); rotate(100f + 60f * rnd.nextFloat(), 1f, 0f, 0f); paintMix(deep, lite, (0.45f + 0.4f * h + 0.35f * rnd.nextFloat()).coerceIn(0f, 1f)); leaflet(0.13f + 0.05f * rnd.nextFloat(), 0.050f, 0.3f, 0.4f); pop() } } }
    protected fun MB.thicket(lf: FloatArray, df: FloatArray) {  for (i in 0 until 13) { push(); rotate(i * 47f, 0f, 1f, 0f); rotate(18f + 34f * SN.hash(i, 2, 7), 1f, 0f, 0f); frond(0.46f + 0.20f * SN.hash(i, 3, 7), 0.15f, 12, 2, 0.40f, 0.05f, lf, df, 0.12f, 0.007f, i); pop() } }
    /** Anneau de corde dans le plan (x, z), à la hauteur [y]. */
    protected fun MB.hoop(r: Float, y: Float, w: Float, seg: Int = 8, n: Int = 40) { val p = FloatArray((n + 1) * 3); for (i in 0..n) { val a = i * TAU / n; p[i * 3] = sin(a) * r; p[i * 3 + 1] = y; p[i * 3 + 2] = cos(a) * r }; rope(p, w, w, seg, 1) }
    /** Un tas aplati (neige, mousse, étoffe jetée) : le dessus de [h], les bords mêlés au sol. */
    protected fun MB.heap(x: Float, y: Float, z: Float, w: Float, h: Float, d: Float, c: FloatArray, lat: Int = 10, lon: Int = 20) = pebble(x, y, z, w, h, d, lat, lon, 2.3f) { _, q, _ -> paint(c, 0.92f + 0.08f * q, 0.62f + 0.38f * sstep(-0.35f, 0.35f, q)) }
}

/** Où chacun se tient : (x, z, cap), à l'écran couché puis debout. Les trois invités n'arrivent qu'à la fête. */
/**
 * Le cadrage d'où toutes les cachettes se voient, quelle que soit la forme de l'écran : où viser (x) et quelle largeur montrer, au
 * moins [wide]. [spots] : x, y, z, rayon ; [asp] : largeur sur hauteur ; [fw], [fh] : la part de l'écran que rien ne couvre.
 */
internal fun fitAll(spots: List<FloatArray>, asp: Float, wide: Float, high: Float, fw: Float, fh: Float, az: Float, el: Float, fov: Float = 30f): FloatArray {
    val th = kotlin.math.tan(Math.toRadians(fov / 2.0)).toFloat(); val c = kotlin.math.cos(Math.toRadians(el.toDouble())).toFloat(); var w = wide
    while (true) {
        val d = max(high / (2f * th * fh), w / (2f * th * asp * fw)); var least = -9f; var most = 9f
        for (s in spots) { val half = th * asp * fw * (d - (s[2] - az) * c); val m = 0.16f + 0.30f * s[3]; least = max(least, s[0] + m - half); most = min(most, s[0] - m + half) }
        if (least <= most || w > 7f) return floatArrayOf(if (least > most) (least + most) / 2f else 0f.coerceIn(least, most), w)
        w += 0.04f
    }
}

internal data class Marks(
    val friend: FloatArray = floatArrayOf(-1.55f, 0.50f, 28f), val friendTall: FloatArray = floatArrayOf(-1.26f, 0.66f, 28f), val other: FloatArray = floatArrayOf(0.26f, -1.10f, -14f), val otherTall: FloatArray = other,
    val joker: FloatArray = floatArrayOf(0.62f, 0.75f), val feast: FloatArray = floatArrayOf(0.62f, 0.40f), val feastTall: FloatArray = floatArrayOf(0.38f, 0.40f), val sorry: FloatArray = floatArrayOf(0.16f, 0.72f),
    val otherFeast: FloatArray = floatArrayOf(1.10f, -0.42f), val otherFeastTall: FloatArray = floatArrayOf(0.92f, -0.62f),
    val guests: List<FloatArray> = listOf(floatArrayOf(-1.16f, -1.00f), floatArrayOf(1.50f, 0.62f), floatArrayOf(0.22f, -1.15f)), val guestsTall: List<FloatArray> = listOf(floatArrayOf(-1.02f, -1.00f), floatArrayOf(1.22f, 0.62f), floatArrayOf(0.10f, -1.15f)),
    /** Le témoin s'écarte quand on ouvre ce qu'il cache. */
    val aside: Map<Spot, FloatArray> = emptyMap())

/**
 * Un lieu d'enquête, en volume. Tout ce qui s'ouvre est un maillage à part. Repère : le sol à 0, le fond vers -z, nous vers +z ; un animal
 * mesure un peu moins de 1. La chose dont on parle est en [hero].
 */
internal abstract class Place(b: MB, seed: Int, val site: Site) : Props(b, seed) {
    abstract val all: List<SMesh>
    /** Où est posée la chose qui disparaît. */
    open val hero = floatArrayOf(-0.42f, 0.664f, -0.42f)
    open val marks = Marks()
    /** Cadrage de tout le lieu : centre y, z, largeur, hauteur ; couché puis debout. */
    open val frame = floatArrayOf(1.02f, -0.6f, 4.4f, 3.3f); open val frameTall = floatArrayOf(1.20f, -0.6f, 3.55f, 3.4f)
    /** La forêt peinte derrière, sa ligne d'horizon (image debout, couchée), et sa teinte. */
    open val painting = "arena_clairiere"; open val horizon = floatArrayOf(0.74f, 0.70f); open val tone = floatArrayOf(1f, 1f, 1f)
    /** Part de soleil tamisé par les feuilles. */
    open val dapple = 0f
    /** Hauteur d'un plan d'eau qui reflète, ou NaN. */
    open val mirror = Float.NaN
    /** Où regarder pour trouver cette cachette (x, y, z), et sa taille. */
    abstract fun spot(s: Spot): FloatArray
    /** D'où sort ce qui était caché là ; tout près du sol, la surprise reste par terre. */
    abstract fun mouth(s: Spot): FloatArray
    /** De combien le petit mot avance en sortant. */
    open fun out(s: Spot) = 0.12f
    /** [away] : recul de la caméra ; [lit] : les lampes (0..1). */
    abstract fun light(l: ToyLight, away: Float, lit: Float, t: Float)
    /** [open] : ouverture de chaque cachette (0..1), dans l'ordre de [Spot]. */
    abstract fun draw(g: ToyScene, t: Float, open: FloatArray, lit: Float, wide: Boolean)
    /** Poussières, flocons, lucioles : ce qui vit dans l'air. */
    open fun air(g: SleuthScene, dt: Float, lit: Float) { if (lit > 0.5f && g.rf(0f, 1f) < dt * 2.5f) g.glow(g.rf(-1.6f, 1.6f), g.rf(0.4f, 2.4f), g.rf(-1.6f, 0.6f), g.rf(0.010f, 0.022f), 1f, 0.82f, 0.45f, g.rf(-0.05f, 0.05f), g.rf(0.02f, 0.10f), 0f, 3.5f) }
}

/** Les petits mots du farceur, et ce qui sort des mauvaises cachettes. */
internal class Trifles(b: MB) : Props(b, 9) {
    private val note: SMesh; private val noteOpen: SMesh; private val jokes: Map<Joke, SMesh>; private val wing: SMesh
    val all: List<SMesh>
    init {
        // ---- le petit mot du farceur : plié en deux, puis ouvert
        fun paper(open: Float) = take { for (side in intArrayOf(-1, 1)) for (f in intArrayOf(-1, 1)) wild(SMOOTH, 0.02f) { sheet(7, 7, floatArrayOf(0f, f.toFloat(), 0.2f), { u, v, r -> val w = (v + 1f) / 2f; val x = side * w * 0.105f; r[0] = x * open; r[1] = w * 0.105f * sqrt(max(0f, 1f - open * open)) + 0.002f * f + 0.004f * sin(u * 5f + w * 4f); r[2] = (u - 0.5f) * 0.15f }) { u, _ -> paint(rgb(0xF7EDD6), if (abs((u * 7f) % 1f - 0.5f) < 0.10f && f > 0) 0.70f else 1f, 0.9f) } }; wild(SMOOTH, 0.05f, 0.1f) { paint(rgb(0xB8443A)); pebble(0.03f, 0.055f, 0.03f, 0.016f, 0.006f, 0.016f, 6, 12) } }
        note = paper(0.55f); noteOpen = paper(0.98f)
        // ---- ce qui sort des mauvaises cachettes
        jokes = mapOf(Joke.FROG to take { frog() }, Joke.SOCK to take { sock() }, Joke.SNAIL to take { snail() }, Joke.SPOON to take { wild(SMOOTH, 0.6f) { paint(rgb(0xC9CDD2)); rope(floatArrayOf(0f, -0.20f, 0f, 0f, -0.05f, 0.01f, 0f, 0.10f, 0f), 0.013f, 0.010f, 8, 4); pebble(0f, 0.165f, 0.006f, 0.052f, 0.075f, 0.016f, 12, 18) { _, _, z -> paint(rgb(0xC9CDD2), if (z > 0.2f) 0.78f else 1f) } } },
            Joke.MOUSE to take { mouse() }, Joke.FISH to take { fish() }, Joke.DUCK to take { duck() }, Joke.BUTTERFLY to take { wild(SMOOTH, 0.1f) { paint(rgb(0x3A2A24)); rope(floatArrayOf(0f, 0f, -0.075f, 0f, 0.006f, 0f, 0f, 0.004f, 0.06f), 0.012f, 0.016f, 9, 4); for (e in intArrayOf(-1, 1)) rope(floatArrayOf(0f, 0.01f, 0.07f, e * 0.022f, 0.045f, 0.10f, e * 0.040f, 0.060f, 0.115f), 0.003f, 0.004f, 5, 3) } })
        // une aile de papillon : deux lobes, un bord sombre, trois taches
        wing = take { wild(LEAF, 0.10f) { sheet(16, 11, floatArrayOf(0f, 1f, 0f), { u, v, r -> val a = u * 2.9f - 0.55f; val rr = 0.155f * (0.62f + 0.38f * abs(sin(a * 1.75f + 0.55f))) * (v + 1f) / 2f; r[0] = 0.010f + sin(a) * rr; r[1] = 0.012f * sin(v * 3f); r[2] = cos(a) * rr }) { u, v -> val rim = sstep(0.62f, 0.80f, v); val dot = sstep(0.20f, 0.10f, sqrt((u - 0.25f).pow(2) * 5f + (v - 0.25f).pow(2))) + sstep(0.16f, 0.08f, sqrt((u - 0.75f).pow(2) * 5f + (v - 0.2f).pow(2))); if (dot > 0.5f) paint(rgb(0xF6E7B8)) else paintMix(rgb(0xE08A2E), rgb(0x4A2A1E), rim) } } }
        all = listOf(note, noteOpen, wing) + jokes.values
    }
    private fun MB.frog() { val g = rgb(0x6FA03E); val l = rgb(0xDDE4A8); wild(SMOOTH, 0.40f) { pebble(0f, 0.075f, 0f, 0.105f, 0.080f, 0.110f, 16, 22) { _, y, z -> paintMix(g, l, sstep(0.1f, -0.5f, y - z * 0.4f)) }; pebble(0f, 0.135f, 0.055f, 0.085f, 0.058f, 0.075f, 14, 20) { _, y, _ -> paintMix(g, l, sstep(-0.1f, -0.6f, y)) }
            for (e in intArrayOf(-1, 1)) { paint(g); pebble(e * 0.050f, 0.185f, 0.060f, 0.031f, 0.031f, 0.030f, 10, 14); pebble(e * 0.115f, 0.045f, -0.02f, 0.045f, 0.045f, 0.075f, 10, 14); pebble(e * 0.115f, 0.010f, 0.060f, 0.045f, 0.011f, 0.040f, 6, 12); rope(floatArrayOf(e * 0.075f, 0.075f, 0.075f, e * 0.085f, 0.035f, 0.105f, e * 0.075f, 0.010f, 0.120f), 0.016f, 0.014f, 8, 3); paint(rgb(0xF6F0DC)); pebble(e * 0.052f, 0.190f, 0.078f, 0.022f, 0.022f, 0.016f, 10, 12); paint(rgb(0x1A1814)); pebble(e * 0.052f, 0.190f, 0.090f, 0.012f, 0.013f, 0.007f, 8, 10) }; paint(rgb(0x4E6E2C)); rope(floatArrayOf(-0.055f, 0.128f, 0.118f, 0f, 0.112f, 0.134f, 0.055f, 0.128f, 0.118f), 0.0035f, 0.0035f, 5, 4) } }
    private fun MB.sock() { val c = rgb(0xE0B04A); val s = rgb(0xB8493C); wild(CLOTH, 0f) { val k = nv; rope(floatArrayOf(0f, 0.20f, 0f, 0f, 0.10f, 0f, 0.004f, 0.02f, 0.006f, 0.035f, -0.045f, 0.014f, 0.12f, -0.060f, 0.02f), 0.050f, 0.046f, 18, 7); for (i in k until nv) { val y = v[i * 12 + 1]; val x = v[i * 12]; val z = v[i * 12 + 2]; val band = ((y - x * 0.4f + 1f) * 14f).toInt() % 2 == 0; val q = if (y > 0.165f || x > 0.125f) s else if (band) c else rgb(0xF0E2C6); v[i * 12 + 8] = q[0]; v[i * 12 + 9] = q[1]; v[i * 12 + 10] = q[2]; if (z > 9f) v[i * 12 + 11] = 1f } } }
    private fun MB.snail() { val body = rgb(0xD8B48C); val sh = rgb(0xB06A44); wild(SMOOTH, 0.35f) { paint(body); rope(floatArrayOf(-0.13f, 0.014f, 0f, -0.04f, 0.024f, 0f, 0.06f, 0.026f, 0f, 0.12f, 0.055f, 0f, 0.135f, 0.105f, 0f), 0.012f, 0.028f, 12, 5); for (e in intArrayOf(-1, 1)) { rope(floatArrayOf(0.14f, 0.12f, e * 0.010f, 0.155f, 0.155f, e * 0.020f, 0.165f, 0.180f, e * 0.026f), 0.005f, 0.004f, 6, 3); paint(rgb(0x2A221C)); pebble(0.166f, 0.186f, e * 0.027f, 0.009f, 0.009f, 0.009f, 6, 8); paint(body) } }
        wild(SMOOTH, 0.30f) { val n = 60; val p = FloatArray((n + 1) * 3); for (i in 0..n) { val t = i / n.toFloat(); val a = t * TAU * 2.4f; val r = 0.078f * (1f - 0.86f * t); p[i * 3] = -0.02f + cos(a) * r; p[i * 3 + 1] = 0.100f + sin(a) * r; p[i * 3 + 2] = 0.012f * t }; val k = nv; paint(sh); rope(p, 0.036f, 0.020f, 12, 1); for (i in k until nv) { val f = 0.82f + 0.3f * sstep(0f, 0.03f, abs(v[i * 12 + 2])); for (e in 8..10) v[i * 12 + e] *= f } } }
    private fun MB.mouse() { val f = rgb(0x9C8F86); val p = rgb(0xE0A9A0); wild(CLOTH, 0f) { pebble(0f, 0.070f, -0.02f, 0.072f, 0.068f, 0.100f, 14, 20) { _, y, _ -> paintMix(f, rgb(0xD8CEC2), sstep(0f, -0.7f, y)) }; pebble(0f, 0.105f, 0.085f, 0.050f, 0.048f, 0.060f, 12, 18, 2.1f) { _, y, z -> paintMix(f, rgb(0xD8CEC2), sstep(0.1f, -0.6f, y - z * 0.3f)) } }
        wild(SMOOTH, 0.1f) { for (e in intArrayOf(-1, 1)) { paint(f, 0.95f); pebble(e * 0.048f, 0.160f, 0.060f, 0.036f, 0.038f, 0.010f, 10, 16); paint(p); pebble(e * 0.048f, 0.160f, 0.068f, 0.025f, 0.027f, 0.006f, 8, 14); pebble(e * 0.036f, 0.010f, 0.060f, 0.016f, 0.010f, 0.026f, 6, 10); paint(rgb(0x1A1614)); pebble(e * 0.026f, 0.122f, 0.130f, 0.0095f, 0.011f, 0.007f, 8, 10) }; paint(p); pebble(0f, 0.100f, 0.150f, 0.011f, 0.010f, 0.009f, 8, 10); rope(floatArrayOf(0f, 0.045f, -0.11f, 0.03f, 0.020f, -0.17f, 0.09f, 0.014f, -0.20f, 0.13f, 0.040f, -0.19f), 0.010f, 0.004f, 8, 5) }
        wild(SMOOTH, 0.1f) { paint(rgb(0xF2E8D8)); for (e in intArrayOf(-1, 1)) for (k in -1..1) rope(floatArrayOf(e * 0.016f, 0.098f, 0.138f, e * 0.070f, 0.098f + k * 0.014f, 0.130f), 0.0016f, 0.0010f, 4, 1) } }
    private fun MB.fish() { val c = rgb(0xE0803A); val w = rgb(0xF6EBD6); push(); translate(0f, 0.11f, 0f); wild(SMOOTH, 0.42f) { pebble(0f, 0f, 0f, 0.130f, 0.078f, 0.046f, 16, 26, 2f) { x, y, _ -> val sc = 0.90f + 0.16f * abs(sin(x * 15f) * sin(y * 13f)); if (abs(x - 0.18f) < 0.11f) paint(w, sc) else paintMix(c, w, sstep(-0.2f, -0.9f, y)) } }
        wild(LEAF, 0.2f) { paint(c, 0.85f); for (s in intArrayOf(-1, 1)) { push(); translate(-0.115f, 0f, 0f); rotate(90f - s * 32f, 0f, 0f, 1f); leaf(0.105f, 0.034f, 0.15f, 0.05f); pop() }; push(); translate(0.0f, 0.062f, 0f); rotate(38f, 0f, 0f, 1f); leaf(0.085f, 0.030f, 0.1f, 0.05f); pop(); for (s in intArrayOf(-1, 1)) { push(); translate(0.03f, -0.020f, s * 0.040f); rotate(118f, 0f, 0f, 1f); rotate(s * 30f, 0f, 1f, 0f); leaf(0.060f, 0.020f, 0.1f, 0.1f); pop() } }
        wild(SMOOTH, 0.4f) { for (s in intArrayOf(-1, 1)) { paint(rgb(0xFFFFFF)); pebble(0.082f, 0.022f, s * 0.034f, 0.018f, 0.018f, 0.010f, 10, 12); paint(rgb(0x16181C)); pebble(0.086f, 0.022f, s * 0.042f, 0.010f, 0.011f, 0.006f, 8, 10) }; paint(rgb(0xB85A26)); pebble(0.128f, -0.012f, 0f, 0.012f, 0.014f, 0.014f, 8, 10) }; pop() }
    private fun MB.duck() { val y = rgb(0xF0C24A); val o = rgb(0xE0812E); wild(CLOTH, 0f) { pebble(0f, 0.080f, -0.01f, 0.082f, 0.075f, 0.110f, 14, 20, 2.2f) { _, q, _ -> paint(y, 0.90f + 0.10f * q) }; pebble(0f, 0.185f, 0.055f, 0.062f, 0.060f, 0.060f, 14, 18) { _, _, _ -> paint(y) }; for (e in intArrayOf(-1, 1)) pebble(e * 0.080f, 0.090f, -0.015f, 0.018f, 0.042f, 0.068f, 10, 14, 2.1f) { _, _, _ -> paint(y, 0.86f) }; pebble(0f, 0.125f, -0.115f, 0.030f, 0.022f, 0.038f, 8, 12) { _, _, _ -> paint(y, 0.9f) } }
        wild(SMOOTH, 0.25f) { paint(o); pebble(0f, 0.176f, 0.122f, 0.032f, 0.011f, 0.032f, 8, 14); paint(o, 0.8f); pebble(0f, 0.166f, 0.116f, 0.026f, 0.008f, 0.026f, 6, 12); paint(o); for (e in intArrayOf(-1, 1)) pebble(e * 0.036f, 0.006f, 0.030f, 0.026f, 0.007f, 0.036f, 6, 12); for (e in intArrayOf(-1, 1)) { paint(rgb(0x1C1814)); pebble(e * 0.036f, 0.200f, 0.101f, 0.010f, 0.012f, 0.007f, 8, 10) } } }
    /** [t] : l'heure, pour ce qui bat des ailes ou frétille. */
    fun drawJoke(g: ToyScene, j: Joke, x: Float, y: Float, z: Float, yaw: Float, tilt: Float, size: Float, t: Float) { val q = jokes[j] ?: return
        val up = if (j == Joke.BUTTERFLY) 0.42f + 0.06f * sin(t * 3f) else 0f; val wig = if (j == Joke.FISH) 14f * sin(t * 13f) else 0f; val lean = if (j == Joke.BUTTERFLY) 34f else 0f
        g.put(q, set { mv(x, y + up, z); turn(yaw, 0f, 1f, 0f); turn(lean, 1f, 0f, 0f); turn(tilt + wig, 0f, 0f, 1f); scl(size) }, 0f, true, false).twoSided = true
        if (j == Joke.BUTTERFLY) for (e in intArrayOf(-1, 1)) g.put(wing, set { mv(x, y + up, z); turn(yaw, 0f, 1f, 0f); turn(lean, 1f, 0f, 0f); turn(tilt, 0f, 0f, 1f); turn(e * (28f + 46f * sin(t * 15f)), 0f, 0f, 1f); scl(e * size, size, size) }, 0f, true, false).twoSided = true }
    fun drawNote(g: ToyScene, x: Float, y: Float, z: Float, yaw: Float, tilt: Float, open: Boolean, size: Float) { g.put(if (open) noteOpen else note, set { mv(x, y, z); turn(yaw, 0f, 1f, 0f); turn(tilt, 1f, 0f, 0f); scl(size) }, 0f, true, false).twoSided = true }
}
