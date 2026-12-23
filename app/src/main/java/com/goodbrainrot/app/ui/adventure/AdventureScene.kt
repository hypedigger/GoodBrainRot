package com.goodbrainrot.app.ui.adventure

import android.opengl.GLES20
import android.opengl.Matrix
import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.garden.sstep
import com.goodbrainrot.app.ui.toy.AnimalLook
import com.goodbrainrot.app.ui.toy.Ears
import com.goodbrainrot.app.ui.toy.Mark
import com.goodbrainrot.app.ui.toy.Pose
import com.goodbrainrot.app.ui.toy.ToyAnimal
import com.goodbrainrot.app.ui.toy.ToyProg
import com.goodbrainrot.app.ui.toy.ToyScene
import com.goodbrainrot.app.ui.toy.brick
import com.goodbrainrot.app.ui.toy.drum
import com.goodbrainrot.app.ui.toy.mat
import com.goodbrainrot.app.ui.toy.paint
import com.goodbrainrot.app.ui.toy.pebble
import com.goodbrainrot.app.ui.toy.rgb
import com.goodbrainrot.app.ui.toy.turned
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Une île de la carte : une étape ([step] = son rang dans le chemin), ou le cadeau au bout d'un monde ([step] = -1). */
internal class Spot(val world: World, val leg: Int, val step: Int, val look: Int)

/** Les îles dans l'ordre : les étapes de chaque monde, puis son cadeau. */
internal fun spotsOf(legs: List<Leg>): List<Spot> {
    var n = 0; val out = ArrayList<Spot>()
    legs.forEachIndexed { w, l -> l.steps.forEachIndexed { k, _ -> out.add(Spot(l.world, w, n++, k)) }; out.add(Spot(l.world, w, -1, 0)) }
    return out
}

/**
 * La carte en 3D : des îles-jouets sur une mer claire, reliées par des ponts de bois. Le lapin se tient là où l'enfant en
 * est ; quand une étape est franchie, le pont se construit planche à planche et il le traverse en sautillant.
 */
internal class AdventureScene(private val spots: List<Spot>) : ToyScene("Adventure") {
    // ---- écrit par l'écran
    /** Île où l'enfant se tient (rang dans [spots]). */
    @Volatile var goal = 0
    /** Cadeaux déjà ouverts, par monde (un bit chacun). */
    @Volatile var gifts = 0
    /** Glissement du doigt, en fraction d'écran ; il s'ajoute à la position suivie. */
    @Volatile var drag = 0f
    @Volatile var held = false
    private val inbox = ConcurrentLinkedQueue<Int>()
    /** Ouvre le cadeau du monde [w] : le couvercle saute, un ami en sort. */
    fun openGift(w: Int) { inbox.add(w) }
    /** Pose le lapin sur l'île [i] sans marcher (à l'ouverture de la carte). */
    fun place(i: Int) { goal = i; isle = i; at = i.toFloat(); cam = i.toFloat() }

    // ---- lu par l'écran, à chaque image : place de chaque île (x, y en fraction, échelle ; échelle 0 = hors du cadre)
    val labels = FloatArray(spots.size * 3)
    @Volatile var walking = false; private set
    /** L'île où il est arrivé (rang dans [spots]). */
    @Volatile var isle = 0; private set
    /** Planches posées depuis l'ouverture de la carte : l'écran fait sonner chacune. */
    @Volatile var planks = 0; private set
    /** Écart entre la caméra et le lapin, en îles : au-delà, l'écran propose d'y revenir. */
    @Volatile var away = 0f; private set

    private var at = 0f; private var cam = 0f; private var hopH = 0f

    private lateinit var isles: List<SMesh>; private lateinit var decor: List<List<SMesh>>; private lateinit var seaM: SMesh
    private lateinit var plankM: SMesh; private lateinit var buoyM: SMesh; private lateinit var boxM: SMesh; private lateinit var lidM: SMesh; private lateinit var ringM: SMesh; private lateinit var flagM: SMesh; private lateinit var cloudM: SMesh; private lateinit var boatM: SMesh; private lateinit var sailM: SMesh
    private lateinit var hero: ToyAnimal; private lateinit var friends: List<ToyAnimal>
    private val pose = Pose(); private val pals = List(World.entries.size) { Pose() }

    init { load() }

    // ================================================================== maillages
    private val b = MB()
    private fun take(block: () -> Unit): SMesh { b.clear(); block(); return b.build() }
    private val gold = rgb(0xF6BE4F); private val cream = rgb(0xFFF1D6); private val wood = rgb(0xC98B52); private val leaf = rgb(0x5DB85A)

    override fun build() {
        hero = ToyAnimal(AnimalLook(0xFFF0DA, 0xFFFFFF, Ears.LONG, shirt = 0xFF6F91, bow = 0x4FB6E8))
        friends = listOf(
            ToyAnimal(AnimalLook(0xB9763F, 0xF3D9B0, Ears.ROUND, shirt = 0xFFC23D)), ToyAnimal(AnimalLook(0x7CC65A, 0xE4F2B0, Ears.FROG, shirt = 0x8E6FE0)),
            ToyAnimal(AnimalLook(0xF2793A, 0xFFF3E2, Ears.POINTY, Mark.MASK, shirt = 0x3FA796, tail = true, tailTip = 0xFFF3E2, inner = 0xFFD9C2)),
            ToyAnimal(AnimalLook(0xF7F3EE, 0xFFFFFF, Ears.ROUND, Mark.PATCHES, shirt = 0x57B894)), ToyAnimal(AnimalLook(0x9FB4C9, 0xFFFFFF, Ears.SMALL, shirt = 0xF05D5E))
        )
        isles = World.entries.map { w -> take { isle(w) } }
        decor = World.entries.map { w -> List(5) { k -> take { props(w, k) } } + take { trim(w, 7, true); landmark(w) } }
        seaM = take { val n = 48; val s = 26f; b.mat(0f) { for (i in 0..n) for (j in 0..n) b.vtx((j * 2f / n - 1f) * s, 0f, (i * 2f / n - 1f) * s, 0f, 1f, 0f, 0f, 0f) }; for (i in 0 until n) for (j in 0 until n) { val a = i * (n + 1) + j; b.tri(a, a + 1, a + n + 2); b.tri(a, a + n + 2, a + n + 1) } }
        plankM = take { b.mat(0.5f) { b.paint(wood); b.brick(0f, 0f, 0f, 0.30f, 0.028f, 0.078f, 0.018f) } }
        buoyM = take { b.mat(0.9f) { b.paint(floatArrayOf(1f, 1f, 1f)); b.pebble(0f, 0.02f, 0f, 0.10f, 0.085f, 0.10f, 14, 20); b.paint(rgb(0xFF6B6B)); b.drum(0f, 0.005f, 0f, 0.104f, 0.035f, 0.012f, 24) } }
        boxM = take { b.mat(0.8f) { b.paint(rgb(0xFF6F91)); b.brick(0f, 0.24f, 0f, 0.30f, 0.24f, 0.30f, 0.035f); b.paint(rgb(0xFFE27A)); b.brick(0f, 0.24f, 0f, 0.065f, 0.243f, 0.306f, 0.012f); b.brick(0f, 0.24f, 0f, 0.306f, 0.243f, 0.065f, 0.012f) } }
        lidM = take { b.mat(0.8f) { b.paint(rgb(0xFF8FA8)); b.brick(0f, 0.05f, 0f, 0.335f, 0.055f, 0.335f, 0.03f); b.paint(rgb(0xFFE27A)); b.brick(0f, 0.052f, 0f, 0.067f, 0.058f, 0.34f, 0.012f); b.brick(0f, 0.052f, 0f, 0.34f, 0.058f, 0.067f, 0.012f)
            for (s in intArrayOf(-1, 1)) { b.push(); b.translate(s * 0.10f, 0.17f, 0f); b.rotate(s * 32f, 0f, 0f, 1f); b.pebble(0f, 0f, 0f, 0.115f, 0.062f, 0.06f, 12, 18); b.pop() }; b.pebble(0f, 0.135f, 0f, 0.045f, 0.045f, 0.05f, 10, 14) } }
        ringM = take { b.mat(0.6f, 0.9f) { b.paint(rgb(0xFFE27A)); b.turned(floatArrayOf(0f, 0.012f, 0.02f, 0.012f, 0f), floatArrayOf(0.50f, 0.49f, 0.455f, 0.42f, 0.41f), 56, 12) } }
        boatM = take { b.mat(0.9f) { b.paint(rgb(0xF2504B)); b.pebble(0f, 0.05f, 0f, 0.30f, 0.12f, 0.15f, 14, 24, 2.4f); b.paint(cream); b.brick(0f, 0.135f, 0f, 0.20f, 0.02f, 0.09f, 0.015f); b.paint(rgb(0xC98B52)); b.tube(0f, 0.13f, 0f, 0f, 0.72f, 0f, 0.016f, 0.012f, 8) } }
        sailM = take { b.mat(0.4f) { val n = 10; for (s in intArrayOf(-1, 1)) { b.paint(if (s < 0) floatArrayOf(1f, 1f, 1f) else rgb(0xFFD25E)); val o = IntArray(1); val base = (if (s < 0) 0 else (n + 1) * 2); o[0] = base
            for (i in 0..n) { val v = i.toFloat() / n; val y = 0.20f + 0.48f * v; val x = (if (s < 0) 0.27f else 0.19f) * (1f - v); b.vtx(s * 0.02f, y, 0f, 0f, 0f, 1f, 0f, 0f); b.vtx(s * (0.02f + x), y, 0.07f * sin(v * 2.6f + 0.3f), 0f, 0f, 1f, 0f, 0f) }
            for (i in 0 until n) { val a = base + i * 2; b.tri(a, a + 1, a + 3); b.tri(a, a + 3, a + 2) } } } }
        flagM = take { val n = 14; b.mat(0.35f) { b.paint(floatArrayOf(1f, 1f, 1f)); for (i in 0..n) { val x = 0.42f * i / n; b.ca = i.toFloat() / n; val h = 0.13f * (1f - 0.35f * i / n); b.vtx(x, h, 0f, 0f, 0f, 1f, 0f, 0f); b.vtx(x, -h, 0f, 0f, 0f, 1f, 0f, 0f) } }; for (i in 0 until n) { val a = i * 2; b.tri(a, a + 1, a + 3); b.tri(a, a + 3, a + 2) } }
        cloudM = take { b.mat(0.12f) { b.paint(floatArrayOf(1f, 1f, 1f)); for ((x, y, r) in listOf(Triple(-0.52f, 0f, 0.30f), Triple(-0.15f, 0.13f, 0.42f), Triple(0.30f, 0.07f, 0.36f), Triple(0.64f, -0.02f, 0.24f))) b.pebble(x, y, 0f, r, r * 0.80f, r * 0.8f, 16, 22) } }
    }

    private fun top(w: World) = when (w) { World.MEADOW -> rgb(0x7CCB57); World.BEACH -> rgb(0xF7DC9B); World.FOREST -> rgb(0x4FA768); World.VOLCANO -> rgb(0xA6C653); World.CASTLE -> rgb(0xC9A2F0) }
    private fun shore(w: World) = when (w) { World.VOLCANO -> rgb(0xD9B98C); World.CASTLE -> rgb(0xF6E3C8); World.BEACH -> rgb(0xF0C878); else -> rgb(0xF6D592) }

    /** Socle : plage arrondie qui plonge dans l'eau, puis un coussin d'herbe (ou de sable, de roche, de dalles). */
    private fun isle(w: World) {
        val s = shore(w); val g = top(w)
        b.mat(0.22f) { b.turned(floatArrayOf(-0.40f, -0.22f, -0.04f, 0.07f, 0.115f, 0.12f), floatArrayOf(1.20f, 1.26f, 1.21f, 1.08f, 0.85f, 0f), 56, 26) { u, v -> b.paint(s, 0.86f + 0.14f * sstep(0.2f, 0.55f, v) + 0.03f * sin(u * 44f)) } }
        b.mat(0.18f) { b.turned(floatArrayOf(0.05f, 0.10f, 0.17f, 0.215f, 0.232f, 0.235f), floatArrayOf(0.96f, 1.015f, 0.985f, 0.86f, 0.5f, 0f), 56, 24) { u, v -> val p = 0.5f + 0.5f * sin(u * 6.2831853f * 7f + v * 9f); b.paint(g, 0.80f + 0.20f * sstep(0f, 0.35f, v) + 0.05f * p) } }
        if (w == World.CASTLE) b.mat(0.5f) { b.paint(cream); for (k in 0 until 14) { val a = k * 6.2831853f / 14; b.brick(cos(a) * 0.93f, 0.225f, sin(a) * 0.93f, 0.085f, 0.07f, 0.085f, 0.03f) } }
    }
    private fun at(x: Float, z: Float, rot: Float = 0f, s: Float = 1f, block: () -> Unit) { b.push(); b.translate(x, H, z); b.rotate(rot, 0f, 1f, 0f); b.scale(s); block(); b.pop() }

    private fun roundTree(c: FloatArray) { b.mat(0.3f) { b.paint(rgb(0x9A6238)); b.tube(0f, 0f, 0f, 0f, 0.42f, 0f, 0.062f, 0.045f, 12) }
        b.mat(0.26f) { b.pebble(0f, 0.66f, 0f, 0.30f, 0.31f, 0.30f, 18, 24, 2.2f) { x, y, z -> b.paint(c, 0.78f + 0.26f * (y * 0.5f + 0.5f) + 0.05f * sin(x * 9f + z * 7f), 0.6f + 0.4f * sstep(-0.9f, 0.1f, y)) }; b.pebble(0.17f, 0.52f, 0.13f, 0.17f, 0.16f, 0.17f, 12, 16) { _, y, _ -> b.paint(c, 0.86f + 0.2f * (y * 0.5f + 0.5f)) } } }
    private fun pine(c: FloatArray) { b.mat(0.3f) { b.paint(rgb(0x8A5732)); b.tube(0f, 0f, 0f, 0f, 0.22f, 0f, 0.06f, 0.05f, 12) }
        b.mat(0.24f) { for (k in 0..2) { val y = 0.16f + 0.23f * k; val r = 0.33f - 0.085f * k; b.push(); b.translate(0f, y, 0f); b.turned(floatArrayOf(0f, 0.03f, 0.16f, 0.32f, 0.36f), floatArrayOf(r * 0.5f, r, r * 0.62f, 0.05f, 0f), 26, 18) { _, v -> b.paint(c, 0.72f + 0.36f * v, 0.65f + 0.35f * v) }; b.pop() } } }
    private fun palm() { b.mat(0.35f) { b.paint(rgb(0xC08A52)); for (k in 0 until 7) { val y = k * 0.105f; val x = 0.022f * k * k * 0.5f; b.push(); b.translate(x, y, 0f); b.drum(0f, 0f, 0f, 0.066f - 0.004f * k, 0.115f, 0.03f, 16); b.pop() } }
        b.mat(0.42f) { for (k in 0 until 7) { b.push(); b.translate(0.40f, 0.75f, 0f); b.rotate(k * 360f / 7f + 12f, 0f, 1f, 0f); b.rotate(-14f, 0f, 0f, 1f); b.pebble(0.25f, 0f, 0f, 0.27f, 0.020f, 0.085f, 12, 18, 2f) { x, _, _ -> b.paint(leaf, 0.82f + 0.24f * (x * 0.5f + 0.5f)) }; b.pop() }; b.paint(rgb(0x8A5732)); b.pebble(0.36f, 0.69f, 0.07f, 0.06f, 0.06f, 0.06f, 10, 12); b.pebble(0.44f, 0.68f, 0.05f, 0.055f, 0.055f, 0.055f, 10, 12) } }
    private fun flower(c: Long) { b.mat(0.4f) { b.paint(leaf); b.tube(0f, 0f, 0f, 0f, 0.15f, 0f, 0.012f, 0.010f, 6); b.paint(rgb(c)); for (k in 0 until 5) { val a = k * 1.2566f; b.pebble(cos(a) * 0.048f, 0.165f, sin(a) * 0.048f, 0.036f, 0.018f, 0.036f, 6, 10) }; b.paint(rgb(0xFFD95A)); b.pebble(0f, 0.176f, 0f, 0.028f, 0.020f, 0.028f, 6, 10) } }
    private fun shroom(c: Long) { b.mat(0.55f) { b.paint(cream); b.turned(floatArrayOf(0f, 0.06f, 0.18f, 0.24f), floatArrayOf(0.085f, 0.075f, 0.055f, 0.06f), 18, 10); b.push(); b.translate(0f, 0.19f, 0f); b.turned(floatArrayOf(0f, 0.01f, 0.07f, 0.15f, 0.185f), floatArrayOf(0.05f, 0.18f, 0.185f, 0.10f, 0f), 28, 18) { _, _ -> b.paint(rgb(c)) }; b.paint(cream); for (k in 0 until 6) { val a = k * 1.05f; b.pebble(cos(a) * 0.125f, 0.095f, sin(a) * 0.125f, 0.030f, 0.028f, 0.030f, 6, 10) }; b.pop() } }
    private fun rock(s: Float, c: Long) { b.mat(0.3f) { b.paint(rgb(c)); b.pebble(0f, s * 0.45f, 0f, s, s * 0.72f, s * 0.85f, 10, 14, 2.8f) } }
    private fun crystal(c: Long, h: Float) { b.mat(1f, 0.18f) { b.paint(rgb(c)); b.lathe(floatArrayOf(0f, h * 0.7f, h), floatArrayOf(h * 0.20f, h * 0.17f, 0f), 6) } }
    private fun tower(r: Float, h: Float, roof: Long) { b.mat(0.4f) { b.paint(rgb(0xF7EBDD)); b.drum(0f, 0f, 0f, r, h, 0.02f, 28); b.paint(rgb(0xE7D3C2)); b.drum(0f, h - 0.02f, 0f, r * 1.14f, 0.07f, 0.02f, 28); b.paint(rgb(0x6A5A8C)); b.pebble(0f, h * 0.62f, r * 0.97f, r * 0.26f, r * 0.40f, 0.02f, 8, 14) }
        b.mat(0.65f) { b.push(); b.translate(0f, h + 0.05f, 0f); b.turned(floatArrayOf(0f, 0.02f, r * 1.1f, r * 2.1f), floatArrayOf(r * 1.22f, r * 1.24f, r * 0.56f, 0f), 28, 18) { _, v -> b.paint(rgb(roof), 0.85f + 0.2f * v) }; b.paint(gold); b.pebble(0f, r * 2.12f, 0f, 0.028f, 0.028f, 0.028f, 6, 10); b.pop() } }

    /** Le bord vivant de chaque île : touffes d'herbe, buissons, galets, un jouet oublié. Rien devant ni au milieu. */
    private fun trim(w: World, k: Int, front: Boolean) {
        val g = top(w); val r = java.util.Random(31L * w.ordinal + k); fun f(a: Float, z: Float) = a + (z - a) * r.nextFloat()
        val dry = w == World.BEACH
        for (q in 0 until 26) { val a = q * 0.2417f + f(-0.08f, 0.08f); val d = f(0.74f, 0.93f); val h = f(0.05f, 0.10f)
            at(cos(a) * d, sin(a) * d, f(0f, 360f)) { b.mat(0.2f) { b.paint(if (dry) rgb(0x8DBB55) else g, f(0.78f, 1.12f)); for (s in -1..1) b.tube(s * 0.014f, -0.01f, 0f, s * 0.040f, h * (1f - 0.25f * abs(s)), 0.01f * s, 0.011f, 0.002f, 5) } } }
        for (q in 0 until 4) { val a = 3.5f + q * 0.82f + f(-0.2f, 0.2f); val d = f(0.70f, 0.80f); val s = f(0.09f, 0.15f); val c = if (dry) rgb(0x9CC25E) else rgb(longArrayOf(0x4FAF57, 0x72C24E, 0x3E9E68)[q % 3])
            at(cos(a) * d, sin(a) * d) { b.mat(0.3f) { b.pebble(0f, s * 0.55f, 0f, s, s * 0.85f, s, 12, 16, 2.1f) { _, y, _ -> b.paint(c, 0.74f + 0.32f * (y * 0.5f + 0.5f)) }; b.pebble(s * 0.8f, s * 0.35f, s * 0.2f, s * 0.6f, s * 0.55f, s * 0.6f, 10, 14) { _, y, _ -> b.paint(c, 0.80f + 0.30f * (y * 0.5f + 0.5f)) } } } }
        for (q in 0 until 5) { val a = f(0f, 6.28f); at(cos(a) * 0.90f, sin(a) * 0.90f) { rock(f(0.03f, 0.06f), 0xC9C3B8) } }
        val toys = longArrayOf(0xF2504B, 0x4C8FE8, 0xFFC23D, 0x9B6BE0, 0x35B58A)
        for (q in 0 until 3) { val a = if (front) f(2.4f, 3.0f) + q * 0.16f else (if (q == 1) f(0.15f, 0.5f) else f(2.5f, 3.0f) + 0.14f * q); val s = f(0.055f, 0.085f)
            at(cos(a) * 0.72f, sin(a) * 0.72f) { b.mat(1f) { b.paint(rgb(toys[(k + q + w.ordinal) % 5])); b.pebble(0f, s, 0f, s, s, s, 12, 16) } } }
    }

    /** Petit décor d'une étape : tout au bord, le milieu reste libre pour le lapin et la pastille. */
    private fun props(w: World, k: Int) {
        trim(w, k, false)
        b.push(); b.rotate((k % 3 - 1) * 13f, 0f, 1f, 0f)
        when (w) {
            World.MEADOW -> { at(-0.52f, -0.50f, 20f * k, 0.95f) { roundTree(if (k % 2 == 0) leaf else rgb(0x8BCB4C)) }; if (k != 1) at(0.62f, -0.36f, 50f, 0.68f) { roundTree(rgb(0xF29AB2)) }
                for (q in 0 until 5) at(cos(q * 1.4f + k) * 0.74f, 0.25f + 0.40f * abs(sin(q * 1.4f + k)), q * 40f, 0.9f) { flower(longArrayOf(0xFF7F9E, 0xFFFFFF, 0xFFC547, 0xA98BEF, 0xFF9B5E)[q]) } }
            World.BEACH -> { at(-0.55f, -0.42f, 200f + 30f * k, 0.95f) { palm() }
                if (k % 2 == 0) at(0.56f, -0.38f) { b.mat(0.5f) { b.paint(cream); b.tube(0f, 0f, 0f, 0f, 0.56f, 0f, 0.018f, 0.018f, 8); b.push(); b.translate(0f, 0.46f, 0f); b.turned(floatArrayOf(0f, 0.09f, 0.17f, 0.20f), floatArrayOf(0.35f, 0.27f, 0.12f, 0f), 32, 14) { u, _ -> b.paint(if ((u * 8f).toInt() % 2 == 0) rgb(0xFF6B6B) else cream) }; b.pop() } }
                else at(0.60f, -0.30f) { b.mat(0.9f) { b.pebble(0f, 0.17f, 0f, 0.17f, 0.17f, 0.17f, 18, 30, 2f) { x, _, z -> val a = (atan2(z, x) / 6.2831853f + 0.5f) * 6f; b.paint(when (a.toInt() % 3) { 0 -> rgb(0xFF6B6B); 1 -> cream; else -> rgb(0x4C9BE8) }) } } }
                at(0.66f, 0.42f, 30f) { b.mat(0.4f) { b.paint(rgb(0xFF9E7A)); for (q in 0 until 5) { val a = q * 1.2566f; b.pebble(cos(a) * 0.055f, 0.022f, sin(a) * 0.055f, 0.055f, 0.022f, 0.035f, 6, 10) } } } }
            World.FOREST -> { at(-0.54f, -0.48f, 0f, 1.05f) { pine(rgb(0x2F8F5B)) }; at(0.55f, -0.50f, 40f, 0.85f) { pine(rgb(0x3FA66A)) }; if (k % 2 == 1) at(-0.80f, -0.02f, 0f, 0.6f) { pine(rgb(0x57B87A)) }
                at(0.70f, 0.22f, 0f, 1f) { shroom(if (k % 2 == 0) 0xE94F4F else 0xF2963C) }; at(0.52f, 0.52f, 0f, 0.6f) { shroom(0xE94F4F) }; at(-0.66f, 0.40f, 0f, 1f) { rock(0.12f, 0x9AA5A0) } }
            World.VOLCANO -> { at(-0.56f, -0.46f, 30f * k) { rock(0.27f, 0x9A93A6) }; at(-0.70f, -0.12f) { rock(0.15f, 0xB4ACBE) }; at(0.58f, -0.40f, 20f) { b.push(); b.rotate(12f, 0f, 0f, 1f); crystal(0x5ED3E8, 0.44f); b.pop(); b.push(); b.translate(0.14f, 0f, 0.08f); b.rotate(-18f, 0f, 0f, 1f); crystal(0xB48CFF, 0.30f); b.pop() }
                if (k % 2 == 0) at(0.62f, 0.38f) { b.mat(0.6f) { b.pebble(0f, 0.13f, 0f, 0.105f, 0.14f, 0.105f, 16, 20, 2f, 0.15f) { x, y, z -> b.paint(if (sin(x * 11f + 1f) * sin(y * 9f) * cos(z * 10f) > 0.28f) rgb(0x7CC65A) else cream) } } } else at(0.66f, 0.34f, 0f, 0.8f) { rock(0.14f, 0x8C8599) } }
            World.CASTLE -> { at(-0.56f, -0.46f) { tower(0.17f, 0.52f, if (k % 2 == 0) 0xE8556D else 0x5B7FE0) }; if (k % 2 == 0) at(0.58f, -0.44f) { tower(0.13f, 0.34f, 0xF2A93B) } else at(0.58f, -0.44f, 0f, 0.8f) { roundTree(rgb(0xC79BF2)) }; at(0.70f, 0.30f, 0f, 0.9f) { flower(0xFFFFFF) }; at(-0.72f, 0.28f, 0f, 0.9f) { flower(0xFF7F9E) } }
        }
        b.pop()
    }

    /** Grand décor de l'île au cadeau. */
    private fun landmark(w: World) = when (w) {
        World.MEADOW -> { at(0f, -0.42f, 0f, 1.9f) { roundTree(rgb(0x6CC04F)); b.mat(1f) { b.paint(rgb(0xF2504B)); for (q in 0 until 9) { val a = q * 2.4f; val y = -0.55f + 0.16f * q; val s = sqrt(1f - y * y); b.pebble(cos(a) * 0.285f * s, 0.66f + 0.29f * y, sin(a) * 0.285f * s, 0.042f, 0.042f, 0.042f, 8, 12) } } }; for (q in 0 until 9) at(cos(q * 0.7f) * 0.82f, sin(q * 0.7f) * 0.5f + 0.12f, 0f, 1f) { flower(longArrayOf(0xFF7F9E, 0xFFFFFF, 0xFFC547)[q % 3]) } }
        World.BEACH -> at(-0.05f, -0.45f) { b.mat(0.6f) { for (k in 0..4) { val y = 0.24f * k; val r = 0.27f - 0.028f * k; b.paint(if (k % 2 == 0) rgb(0xF25F5C) else cream); b.lathe(floatArrayOf(y, y + 0.24f), floatArrayOf(r, r - 0.028f), 32) }; b.paint(rgb(0x4A4466)); b.drum(0f, 1.20f, 0f, 0.20f, 0.04f, 0.015f, 32); b.paint(rgb(0xF25F5C)); b.push(); b.translate(0f, 1.42f, 0f); b.turned(floatArrayOf(0f, 0.02f, 0.12f, 0.17f), floatArrayOf(0.17f, 0.175f, 0.08f, 0f), 28, 14); b.pop() }; b.mat(1f, 1.4f) { b.paint(rgb(0xFFE48A)); b.drum(0f, 1.24f, 0f, 0.115f, 0.18f, 0.02f, 24) } }
        World.FOREST -> { at(0f, -0.42f, 0f, 3.6f) { shroom(0xE94F4F) }; at(0f, -0.42f) { b.mat(0.5f) { b.paint(rgb(0x8A5732)); b.pebble(0f, 0.17f, 0.275f, 0.10f, 0.17f, 0.03f, 10, 16, 2.6f); b.paint(gold); b.pebble(0.055f, 0.17f, 0.305f, 0.014f, 0.014f, 0.014f, 6, 8) } }; at(-0.76f, -0.12f, 0f, 0.9f) { pine(rgb(0x2F8F5B)) }; at(0.76f, -0.16f, 0f, 0.8f) { pine(rgb(0x3FA66A)) } }
        World.VOLCANO -> at(0f, -0.38f) { b.mat(0.25f) { b.turned(floatArrayOf(0f, 0.12f, 0.45f, 0.86f, 0.98f, 0.94f, 0.84f), floatArrayOf(0.66f, 0.60f, 0.38f, 0.215f, 0.19f, 0.14f, 0f), 40, 34) { u, v -> val run = sstep(0.55f, 0.75f, sin(u * 6.2831853f * 4f + 1.6f)) * sstep(0.42f, 0.62f, v); if (run > 0.5f || v > 0.80f) b.paint(rgb(0xFF5A2A)) else b.paint(rgb(0x9088A0), 0.80f + 0.30f * v) } }
            // la lave déborde : trois langues brillantes et le bourrelet du cratère
            b.mat(1f, 0.35f) { b.paint(rgb(0xFF5A2A)); b.push(); b.translate(0f, 0.93f, 0f); b.turned(floatArrayOf(-0.07f, 0f, 0.07f, 0.05f), floatArrayOf(0.20f, 0.265f, 0.20f, 0.10f), 36, 14); b.pop()
                for ((a, y) in listOf(1.35f to 0.40f, 2.15f to 0.58f, 0.55f to 0.55f, 3.4f to 0.5f)) { val r0 = 0.225f; val r1 = 0.20f + (0.93f - y) * 0.42f; b.tube(cos(a) * r0, 0.92f, sin(a) * r0, cos(a) * r1, y, sin(a) * r1, 0.075f, 0.065f, 14); b.pebble(cos(a) * r1, y, sin(a) * r1, 0.078f, 0.10f, 0.078f, 12, 16) } }; b.mat(0.5f, 1.6f) { b.paint(rgb(0xFF8A30)); b.pebble(0f, 0.90f, 0f, 0.13f, 0.05f, 0.13f, 8, 18) } }
        World.CASTLE -> { at(0f, -0.46f) { tower(0.24f, 0.98f, 0xE8556D) }; at(-0.46f, -0.32f) { tower(0.17f, 0.62f, 0x5B7FE0) }; at(0.46f, -0.32f) { tower(0.17f, 0.62f, 0x5B7FE0) }; at(0f, -0.24f) { b.mat(0.4f) { b.paint(rgb(0xF7EBDD)); b.brick(0f, 0.20f, 0f, 0.42f, 0.20f, 0.10f, 0.03f); b.paint(rgb(0x8A5732)); b.pebble(0f, 0.13f, 0.10f, 0.12f, 0.17f, 0.02f, 10, 18, 2.6f) } } }
    }

    // ================================================================== animation
    private val built = FloatArray(max(1, spots.size)) { -1f }        // chantier de chaque pont : 0 rien … 1 fini
    private val px = FloatArray(spots.size); private val pz = FloatArray(spots.size)
    private val lid = FloatArray(World.entries.size) { -1f }          // secondes depuis l'ouverture du cadeau
    private val m = FloatArray(16); private val t = FloatArray(16); private val o = FloatArray(3); private val shores = FloatArray(96)
    private val rnd = java.util.Random(4)
    private class Bit(var x: Float, var y: Float, var z: Float, var vx: Float, var vy: Float, var vz: Float, val c: FloatArray, var life: Float, val s: Float, val kind: Int, var a: Float)
    private val bits = ArrayList<Bit>()
    private var face = 0f; private var wide = false; private var first = true

    /** Le chemin serpente : vers le haut sur un écran debout, vers la droite sur un écran couché. */
    private fun layout() {
        val land = viewW > viewH * 1.15f; if (!first && land == wide) return
        wide = land
        for (i in spots.indices) { val u = i * GAP; val v = SIDE * sin(i * 1.18f + 0.4f)
            if (land) { px[i] = u; pz[i] = v * 0.62f } else { px[i] = v; pz[i] = -u } }
    }

    override fun frame(dt: Float) {
        layout()
        if (first) { first = false; for (i in spots.indices) built[i] = if (i < goal) 1f else 0f; for (w in lid.indices) if (gifts shr w and 1 == 1) lid[w] = 60f }
        while (true) { val w = inbox.poll() ?: break; if (w in lid.indices && lid[w] < 0f) { lid[w] = 0f; burst(w) } }
        // ---- chantier et marche : le pont devant le lapin se construit, puis il le traverse
        val next = min(goal, spots.size - 1); val here = at.toInt()
        walking = at < next - 1e-3f
        if (walking) { val fast = 1f + 0.8f * max(0f, next - at - 2f); if (built[here] < 1f) { val was = laid(built[here]); built[here] = min(1f, built[here] + dt * 0.95f * fast); planks += laid(built[here]) - was } else at = min(next.toFloat(), at + dt * 0.52f * fast) }
        else if (at > next) at = next.toFloat()
        isle = at.toInt()
        hopH = if (walking && built[here] >= 1f) 0.20f * abs(sin(clock * 9f)) else 0f
        // ---- caméra : suit le lapin, ou le doigt
        if (!held) drag *= exp(-dt * (if (walking) 5f else 0.0f))
        cam += (at - cam) * min(1f, dt * 3.2f)
        val c = (cam + drag).coerceIn(-0.2f, spots.size - 0.8f); drag = c - cam; away = c - at
        view(c); lighting(); sea(c)
        val lo = max(0, (c - REACH).toInt()); val hi = min(spots.size - 1, (c + REACH + 1f).toInt())
        labels.fill(0f)
        for (i in lo..hi) spot(i)
        for (i in lo..min(hi, spots.size - 2)) bridge(i)
        bunny(dt); boats(c); clouds(c); step(dt)
    }

    private fun laid(k: Float): Int = if (k <= 0f) 0 else (0 until PLANKS).count { k * 1.35f - (it + 0.5f) / PLANKS > 0.17f }
    private fun along(f: Float, out: FloatArray) {
        val i = f.toInt().coerceIn(0, spots.size - 1); val j = min(i + 1, spots.size - 1); val k = f - i
        out[0] = px[i] + (px[j] - px[i]) * k; out[2] = pz[i] + (pz[j] - pz[i]) * k
        // sur l'île : sa hauteur ; entre deux : le dos d'âne du pont
        val d = GAP; val edge = 0.98f / d; out[1] = H + (if (i == j) 0f else ARC * (sin(((k - edge) / (1f - 2f * edge)).coerceIn(0f, 1f) * PI.toFloat())))
    }

    private fun view(c: Float) {
        along(c, o); val asp = viewW.toFloat() / max(1, viewH)
        val smooth = 0.55f; val tx = if (wide) o[0] else o[0] * smooth; val tz = if (wide) o[2] * smooth else o[2]
        val d = 11.5f; val half = if (wide) max(2.25f, 3.9f / asp) else max(3.3f, 2.35f / asp)
        val tilt = if (wide) 0.80f else 0.88f
        camera(tx + 0.12f * sin(clock * 0.2f), 0.4f + d * sin(tilt), tz + d * cos(tilt), tx, 0.25f, tz, 2f * atan(half / d) * 57.29578f, 0.5f, 60f)
        val l = light; l.focusNear = d - 2.6f; l.blurNear = 0.30f; l.focusFar = d + 2.8f; l.blurFar = 0.24f      // effet maquette
    }
    private fun lighting() {
        val l = light
        l.set(l.keyDir, -0.50f, 0.80f, 0.34f); l.set(l.keyCol, 2.05f, 1.84f, 1.50f); l.set(l.sky, 0.38f, 0.48f, 0.64f); l.set(l.ground, 0.26f, 0.32f, 0.32f); l.set(l.rim, 0.20f, 0.24f, 0.30f)
        l.set(l.fog, 0.36f, 0.66f, 0.82f); l.fogK = 0.022f; l.fogStart = 14f; l.expo = 0.62f
        l.grade[0] = 0.8f; l.grade[1] = 0.20f; l.grade[2] = 1.16f; l.grade[3] = 0f; l.set(l.fade, 0.36f, 0.76f, 0.84f); l.balls.fill(0f)
        shadowBox(eye[0], 0f, eye[2] - 8f, 6.6f)
    }

    private fun sea(c: Float) {
        Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, eye[0], 0f, eye[2] - 9f); put(seaM, m, 0f, false, false).kind = WATER
        shores.fill(0f); var n = 0
        for (i in max(0, (c - REACH - 1f).toInt())..min(spots.size - 1, (c + REACH + 1f).toInt())) { if (n >= 24) break; shores[n * 4] = px[i]; shores[n * 4 + 1] = pz[i]; shores[n * 4 + 2] = 1.22f; shores[n * 4 + 3] = 1f; n++ }
    }
    override fun water(p: ToyProg) {
        GLES20.glUniform4fv(p.u("uIsle"), 24, shores, 0); GLES20.glUniform3f(p.u("uDeep"), 0.13f, 0.52f, 0.72f); GLES20.glUniform3f(p.u("uShallow"), 0.44f, 0.84f, 0.88f)
    }

    private fun spot(i: Int) {
        val s = spots[i]; val w = s.world.ordinal
        Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, px[i], 0f, pz[i]); put(isles[w], m, 0.3f).kind = if (s.world == World.MEADOW || s.world == World.FOREST) 2f else 0f
        put(decor[w][if (s.step < 0) 5 else s.look % 5], m, 0.4f)
        if (s.step < 0) gift(i, s.leg) else if (i == goal) { // l'étape en cours : un anneau de lumière respire autour du lapin
            System.arraycopy(m, 0, t, 0, 16); Matrix.translateM(t, 0, 0f, H + 0.01f, 0.18f); val k = 1f + 0.06f * sin(clock * 3.4f); Matrix.scaleM(t, 0, k, 1f, k); put(ringM, t, 0f, false).glow = 0.5f + 0.5f * sin(clock * 3.4f) }
        if (s.world == World.CASTLE || s.step < 0) { val hh = if (s.step < 0) floatArrayOf(1.95f, 1.62f, 1.45f, 0f, 1.62f)[w] else 0f; if (hh > 0f) flag(px[i] + (if (s.world == World.BEACH) -0.05f else 0f), H + hh, pz[i] - 0.44f, w) }
        if (project(vp, px[i] + (if (s.step < 0) GX else 0f), H + (if (s.step < 0) 0.80f else 0.10f), pz[i] + (if (s.step < 0) GZ else 0.30f), o)) {
            val sc = labelScale(px[i], pz[i]); labels[i * 3] = o[0]; labels[i * 3 + 1] = o[1]; labels[i * 3 + 2] = if (o[0] in -0.15f..1.15f && o[1] in -0.15f..1.15f) sc else 0f
        }
    }
    private fun labelScale(x: Float, z: Float): Float { val dx = eye[0] - x; val dy = eye[1] - 1f; val dz = eye[2] - z; return 11.5f / sqrt(dx * dx + dy * dy + dz * dz) }
    private fun flag(x: Float, y: Float, z: Float, w: Int) {
        hose(x, y - 0.12f, z, x, y + 0.12f, z, x, y + 0.42f, z, 0.014f, 0.012f, cream, 0.6f)
        Matrix.setIdentityM(t, 0); Matrix.translateM(t, 0, x + 0.01f, y + 0.29f, z); val c = FLAGS[w]; put(flagM, t, 0.4f).also { it.tint[0] = c[0]; it.tint[1] = c[1]; it.tint[2] = c[2]; it.twoSided = true; it.wave[0] = 0.07f; it.wave[1] = 13f; it.wave[2] = -clock * 6f; it.wave[3] = 1f }
    }

    /** Le cadeau : il frémit quand on peut l'ouvrir ; ouvert, son ami reste sur l'île. */
    private fun gift(i: Int, w: Int) {
        val k = lid[w]; val ready = i < goal || (i == goal && !walking); val shake = if (k < 0f && ready) sin(clock * 22f) * max(0f, sin(clock * 2.4f)) * 5f else 0f
        System.arraycopy(m, 0, t, 0, 16); Matrix.translateM(t, 0, GX, H, GZ); Matrix.rotateM(t, 0, 14f, 0f, 1f, 0f); Matrix.rotateM(t, 0, shake, 0f, 0f, 1f)
        val sq = if (k in 0f..0.5f) 1f - 0.22f * sin(k * 6.2831853f) else 1f; Matrix.scaleM(t, 0, 0.95f, 0.95f * sq, 0.95f); put(boxM, t, 0.4f)
        if (k < 0f) { Matrix.translateM(t, 0, 0f, 0.48f, 0f); put(lidM, t, 0.4f) }
        else { val f = min(1f, k / 0.8f); Matrix.setIdentityM(t, 0); Matrix.translateM(t, 0, px[i] + GX + 0.42f * f, H + 0.48f * (1f - f) + 1.1f * sin(f * PI.toFloat()) + 0.02f, pz[i] + GZ + 0.40f * f); Matrix.rotateM(t, 0, 380f * f + 14f, 0.4f, 0.2f, 1f); if (f < 1f) put(lidM, t, 0.4f) else { Matrix.setIdentityM(t, 0); Matrix.translateM(t, 0, px[i] + GX + 0.42f, H, pz[i] + GZ + 0.40f); Matrix.rotateM(t, 0, 34f, 0f, 1f, 0f); Matrix.scaleM(t, 0, 0.95f, 0.95f, 0.95f); put(lidM, t, 0.4f) }
            val p = pals[w]; val an = friends[w % friends.size]; val up = sstep(0.15f, 0.9f, k); idle(p, 3 + w); p.size = 0.40f; p.x = px[i] + GX; p.z = pz[i] + GZ; p.y = H + 0.30f * up + 0.05f - 0.25f * (1f - up); p.hop = 0.55f * sin(sstep(0.1f, 1.1f, k) * PI.toFloat()) + (if (k < 6f) 0.06f * abs(sin(clock * 7f)) else 0f); p.legs = false; p.happy = k < 7f; p.sing = if (k < 5f) 0.7f else 0f
            p.solve(an); hands(p, if (k < 6f) 1f else 0f, w * 1.3f); p.draw(this, an) }
    }

    private fun bridge(i: Int) {
        val k = built[i]; val n = PLANKS
        val ax = px[i]; val az = pz[i]; val dx = px[i + 1] - ax; val dz = pz[i + 1] - az; val d = sqrt(dx * dx + dz * dz); val ux = dx / d; val uz = dz / d; val e0 = 0.93f; val len = d - 2 * e0
        val yaw = atan2(ux, uz) * 57.29578f
        if (k <= 0f) { // pas encore de pont : trois bouées disent où il ira
            for (q in 0..2) { val f = e0 + 0.30f + (len - 0.60f) * q / 2f; Matrix.setIdentityM(t, 0); Matrix.translateM(t, 0, ax + ux * f, 0.02f + 0.03f * sin(clock * 1.7f + q + i), az + uz * f); Matrix.rotateM(t, 0, 7f * sin(clock * 1.3f + q * 2f + i), 0f, 0f, 1f); put(buoyM, t, 0.5f) }
            return
        }
        fun y(f: Float) = H - 0.03f + ARC * sin(f * PI.toFloat())
        for (q in 0 until n) {
            val f = (q + 0.5f) / n; val g = ((k * 1.35f - f) / 0.35f).coerceIn(0f, 1f); if (g <= 0f) break
            // chaque planche sort de l'eau, dépasse un peu, se pose
            val pop = 1f - (1f - g) * (1f - g) * cos(g * 7f); val s = e0 + len * f; val slope = ARC * PI.toFloat() * cos(f * PI.toFloat()) / len
            Matrix.setIdentityM(t, 0); Matrix.translateM(t, 0, ax + ux * s, -0.3f + (y(f) + 0.3f) * pop, az + uz * s); Matrix.rotateM(t, 0, yaw, 0f, 1f, 0f); Matrix.rotateM(t, 0, -atan(slope) * 57.29578f + (1f - g) * 70f, 1f, 0f, 0f)
            put(plankM, t, 0.3f).also { val v = 0.90f + 0.10f * ((q * 7 + i * 3) % 5) / 4f; it.tint[0] = v; it.tint[1] = v; it.tint[2] = v }
        }
        val r = sstep(0.75f, 1f, k); if (r <= 0f) return
        for (sd in intArrayOf(-1, 1)) { val nx = -uz * 0.27f * sd; val nz = ux * 0.27f * sd
            for (q in 0..4) { val f = 0.04f + 0.23f * q; val s = e0 + len * f; val yy = y(f); hose(ax + ux * s + nx, yy, az + uz * s + nz, ax + ux * s + nx, yy + 0.10f * r, az + uz * s + nz, ax + ux * s + nx, yy + 0.24f * r, az + uz * s + nz, 0.024f, 0.022f, POST, 0.5f) }
            val a = e0 + len * 0.02f; val z = e0 + len * 0.98f; val c = (a + z) / 2f; val top = 0.23f * r
            hose(ax + ux * a + nx, y(0.02f) + top, az + uz * a + nz, ax + ux * c + nx, y(0.5f) + top + ARC * 0.98f, az + uz * c + nz, ax + ux * z + nx, y(0.98f) + top, az + uz * z + nz, 0.020f, 0.020f, ROPE, 0.4f) }
    }

    private fun idle(p: Pose, i: Int) { val q = clock * 2.1f + i * 1.7f; p.squash = 1f + 0.02f * sin(q); p.hop = 0f; p.roll = 0f; p.lean = 2f; p.yaw = 0f; p.headYaw = 9f * sin(clock * 0.5f + i); p.headPitch = 2f * sin(q * 0.5f); p.headRoll = 3f * sin(clock * 0.8f + i); p.earSwing = 4f * sin(q); p.sing = 0f; p.happy = false; p.legs = true; p.tail = sin(q)
        val bl = (clock * 0.27f + i * 0.31f) % 1f; p.blink = if (bl < 0.035f) abs(bl / 0.0175f - 1f) else 1f }
    private fun hands(p: Pose, up: Float, ph: Float) { for (r in 0..1) { val sx = if (r == 1) 1f else -1f; p.point(p.body, sx * (0.33f + 0.12f * up), 0.30f + (0.80f + 0.08f * sin(clock * 9f + ph + r)) * up, 0.12f, if (r == 1) p.rh else p.lh) } }

    private fun bunny(dt: Float) {
        along(at, o); val p = pose; idle(p, 0); p.size = 0.56f; p.x = o[0]; p.y = o[1]; p.z = o[2] + 0.18f
        val i = at.toInt().coerceAtMost(spots.size - 2).coerceAtLeast(0); val go = walking && built[i] >= 1f
        val want = if (go && spots.size > 1) atan2(px[i + 1] - px[i], pz[i + 1] - pz[i]) * 57.29578f else 0f; face += ((want - face + 540f) % 360f - 180f) * min(1f, dt * 7f); p.yaw = face
        if (go) { p.hop = hopH; p.squash = 1f + 0.30f * (hopH - 0.08f); p.earSwing = 22f * cos(clock * 18f); p.happy = true } else if (walking) p.headPitch = 10f
        p.solve(hero); hands(p, if (go) 0.45f else 0f, 0f); p.draw(this, hero, light.balls, 0)
    }

    /** Petits voiliers de bois : ils croisent au large du chemin, sans jamais passer sous un pont. */
    private fun boats(c: Float) {
        for (k in max(0, (c - REACH).toInt())..min(spots.size - 1, (c + REACH).toInt())) { if (k % 2 == 1) continue
            val sd = if (sin(k * 1.18f + 0.4f) > 0f) -1f else 1f; val q = clock * 0.22f + k * 2.1f; val x = px[k] + (if (wide) 0.9f * cos(q) else sd * (2.25f + 0.25f * cos(q))); val z = pz[k] + (if (wide) sd * (2.0f + 0.2f * sin(q)) else 0.7f * sin(q))
            val dir = if (wide) atan2(-0.2f * sd * cos(q), -0.9f * sin(q)) else atan2(-0.7f * cos(q), -0.25f * sd * sin(q))
            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, x, 0.02f + 0.02f * sin(clock * 1.9f + k), z); Matrix.rotateM(m, 0, dir * 57.29578f, 0f, 1f, 0f); Matrix.rotateM(m, 0, 5f * sin(clock * 1.5f + k), 1f, 0f, 0f); Matrix.scaleM(m, 0, 0.95f, 0.95f, 0.95f)
            put(boatM, m, 0.4f); put(sailM, m, 0.5f).twoSided = true }
    }
    private fun clouds(c: Float) {
        for (k in 0 until 4) { val f = c + (k - 1.5f) * 1.9f + 0.3f * sin(clock * 0.05f + k); along(f.coerceIn(0f, spots.size - 1f), o); val sd = if (k % 2 == 0) -1f else 1f
            Matrix.setIdentityM(m, 0); if (wide) Matrix.translateM(m, 0, o[0], 1.2f, sd * 3.1f) else Matrix.translateM(m, 0, sd * 3.0f + 0.3f * sin(clock * 0.1f + k), 1.2f, o[2]); Matrix.scaleM(m, 0, 0.85f, 0.7f, 0.85f); put(cloudM, m, 0.9f, false, false) }
    }

    private fun burst(w: Int) {
        val i = spots.indexOfFirst { it.step < 0 && it.leg == w }; if (i < 0) return
        for (n in 0 until 90) { val a = rnd.nextFloat() * 6.28f; val v = 0.5f + 1.4f * rnd.nextFloat(); val c = FLAGS[rnd.nextInt(FLAGS.size)]
            bits.add(Bit(px[i] + GX, H + 0.5f, pz[i] + GZ, cos(a) * v, 2.6f + 2.2f * rnd.nextFloat(), sin(a) * v, c, 2.6f + rnd.nextFloat(), if (n % 5 == 0) 0.16f else 0.045f, if (n % 5 == 0) 3 else 0, a)) }
    }
    private fun step(dt: Float) {
        for (w in lid.indices) if (lid[w] >= 0f) lid[w] += dt
        val it = bits.iterator(); while (it.hasNext()) { val q = it.next(); q.life -= dt; q.vy -= 5.2f * dt; val dr = exp(-dt * 1.6f); q.vx *= dr; q.vz *= dr; if (q.vy < -1.1f) q.vy = -1.1f; q.x += q.vx * dt; q.y = max(0.03f, q.y + q.vy * dt); q.z += q.vz * dt; q.a += dt * 5f; if (q.life <= 0f) it.remove() }
        // fumée du volcan
        if (rnd.nextFloat() < dt * 5f) for (i in spots.indices) if (spots[i].world == World.VOLCANO && spots[i].step < 0 && abs(i - cam) < REACH) bits.add(Bit(px[i], H + 1.0f, pz[i] - 0.38f, 0.1f, 1.7f, 0f, SMOKE, 2.8f, 0.30f, 1, rnd.nextFloat() * 6f))
    }
    override fun glow() {
        for (q in bits) { val a = min(1f, q.life); when (q.kind) {
            1 -> { val g = 1f - q.life / 2.8f; sprite(q.x, H + 1.0f + 1.1f * g, q.z, q.s * (0.5f + 1.4f * g), 1f, 0.97f, 0.95f, 0.5f * min(1f, q.life) * min(1f, g * 5f), 1f, q.a * 0.1f) }
            3 -> sprite(q.x, q.y, q.z, q.s, 1f, 0.92f, 0.6f, a, 3f, q.a)
            else -> { val c = cos(q.a); val n = sin(q.a); solid.quad(q.x, q.y, q.z, q.s, 0f, 0f, 0f, q.s * c, q.s * n, 0f, -n, c, 0f, 0f, 1f, 1f, q.c[0], q.c[1], q.c[2], a, 0f) } } }
        drawFx()
    }

    private companion object {
        /** Écart entre deux îles, serpentement, dos d'âne des ponts, hauteur du dessus d'une île. */
        const val GAP = 3.25f; const val SIDE = 1.12f; const val ARC = 0.36f; const val H = 0.232f; const val REACH = 3.4f
        const val PLANKS = 11; const val GX = 0.42f; const val GZ = 0.46f
        val POST = floatArrayOf(0.72f, 0.46f, 0.26f); val ROPE = floatArrayOf(0.90f, 0.70f, 0.45f); val SMOKE = floatArrayOf(1f, 1f, 1f)
        val FLAGS = listOf(rgb(0xFF6F91), rgb(0xFFB73D), rgb(0x57B894), rgb(0xFF7A3D), rgb(0x6C7BF0))
    }
}
