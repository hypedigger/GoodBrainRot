package com.goodbrainrot.app.ui.ball

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// ===========================================================================
// La boule qui ramasse tout — les trois villes : leur plan (rues, places, allées), leur lumière, et où tout est posé.
// Le plan est une distance signée aux bords (en mètres de jouet) : le sol la dessine nette à toutes les échelles, de la
// bille à la tour. Même ville à chaque partie : on apprend à la connaître.
// ===========================================================================

internal enum class BallFinale { PLANET, SNOWMAN, FIREWORKS }

/** Lumière et couleurs d'une ville ; couleurs en 0xRRGGBB. */
internal class BallMood(
    val sunDir: FloatArray, val sun: Int, val sunK: Float, val sky: Int, val skyK: Float, val gnd: Int, val zenith: Int, val horizon: Int, val glow: Int,
    val grass0: Int, val grass1: Int, val pave0: Int, val pave1: Int, val road: Int, val mark: Int, val curb: Int, val spot0: Int, val spot1: Int,
    val expo: Float, val night: Float, val sparkle: Float, val hill: Int, val ball0: Int, val ball1: Int, val snow: Boolean = false
)

/** Le plan d'un lieu en miniature : ses rues, ses places, et ce qui y est posé (objets tirés de [book]). */
internal abstract class ToyPlan(val radius: Float, val mood: BallMood, val seed: Int, val book: KindBook = BallKinds) {
    var startX = 0f; var startZ = 0f; var startYaw = 0f
    /** Où commence la démonstration, derrière le menu. */
    var showX = 0f; var showZ = 0f

    /** Distance au bord de la rue (négative dans la rue). */
    abstract fun road(x: Float, z: Float): Float
    /** Distance au bord du dallage (positive dessus). */
    abstract fun pave(x: Float, z: Float): Float
    /** Endroit spécial (bac à sable, étang gelé, piste) : positif dedans. */
    abstract fun spot(x: Float, z: Float): Float
    /** Quatrième matière, pour les jeux qui en ont une (labour, massif) : positif dedans. */
    open fun soil(x: Float, z: Float): Float = 4f
    open fun height(x: Float, z: Float): Float = hillHeight(radius, x, z)
    /** Herbe et arbres du décor peuvent pousser là. */
    open fun wild(x: Float, z: Float) = true
    abstract fun Placer.fill()

    fun objects(): BallObjects { val p = Placer(this); p.fill(); p.backdrop(); return p.o }

    protected fun disc(x: Float, z: Float, cx: Float, cz: Float, r: Float) = r - sqrt((x - cx) * (x - cx) + (z - cz) * (z - cz))
    protected fun strip(x: Float, z: Float, ax: Float, az: Float, bx: Float, bz: Float, w: Float): Float {
        val ux = bx - ax; val uz = bz - az; val t = (((x - ax) * ux + (z - az) * uz) / (ux * ux + uz * uz)).coerceIn(0f, 1f)
        val dx = x - ax - ux * t; val dz = z - az - uz * t; return w - sqrt(dx * dx + dz * dz)
    }
}

internal abstract class BallTown(
    val id: String, val index: Int, val finalKind: String, val finale: BallFinale, radius: Float, val endR: Float, val gain: Float, mood: BallMood, stepIds: List<String>
) : ToyPlan(radius, mood, 1234 + index * 77) {
    /** L'échelle des tailles montrée à l'enfant : du plus petit au monument. */
    val steps: IntArray = stepIds.map { BallKinds[it].index }.toIntArray()

    companion object {
        fun of(i: Int): BallTown { BallKinds.build(); return when (i) { 0 -> SunnyTown(); 1 -> SnowTown(); else -> FairTown() } }
        const val COUNT = 3
    }
}

/** Pose les objets sans qu'ils se chevauchent. */
internal class Placer(val town: ToyPlan) {
    val o = BallObjects(1400)
    private val rnd = Random(town.seed)
    fun f() = rnd.nextFloat()
    private fun tint(k: BallKind) = k.tints[rnd.nextInt(k.tints.size)]

    fun put(id: String, x: Float, z: Float, yaw: Float = f() * TWO_PI, s: Float = 1f, tint: Int = -1): Int { val k = town.book[id]; return o.add(k, x, z, yaw, s, if (tint >= 0) tint else tint(k)) }

    fun free(k: BallKind, x: Float, z: Float, s: Float, gap: Float): Boolean {
        val a = max(k.hx, k.hz) * s
        for (i in 0 until o.n) {
            if (o.state[i] != BallObjects.WORLD || o.lapR[i] > 0f) continue
            val e = town.book.ALL[o.kind[i]]; val b = (if (e.boxy) sqrt(e.hx * e.hx + e.hz * e.hz) * 0.88f else max(e.hx, e.hz)) * o.scale[i]; val d = (a + b) * gap
            val dx = o.x[i] - x; val dz = o.z[i] - z; if (dx * dx + dz * dz < d * d) return false
        }
        return true
    }

    /** Sème [n] objets tirés dans [ids], entre [r0] et [r1] mètres de ([cx], [cz]), plus serrés près du centre ; [ok] : endroit permis. */
    fun sow(n: Int, ids: String, cx: Float, cz: Float, r0: Float, r1: Float, gap: Float = 1.15f, s0: Float = 0.92f, s1: Float = 1.1f, ok: (Float, Float) -> Boolean = { _, _ -> true }) {
        val list = ids.split(' ').map { town.book[it] }
        for (i in 0 until n) {
            val k = list[i % list.size]
            for (t in 0 until 40) {
                val a = f() * TWO_PI; val d = r0 + (r1 - r0) * f(); val x = cx + cos(a) * d; val z = cz + sin(a) * d; val s = s0 + (s1 - s0) * f()
                if (x * x + z * z > (town.radius - 1f) * (town.radius - 1f) || !ok(x, z) || !free(k, x, z, s, gap)) continue
                o.add(k, x, z, f() * TWO_PI, s, tint(k)); break
            }
        }
    }
    /** Une famille d'objets semblables regroupés (un troupeau, une rangée de quilles) : de quoi compter. */
    fun flock(id: String, n: Int, cx: Float, cz: Float, r: Float, s: Float = 1f) = sow(n, id, cx, cz, 0f, r, 1.2f, 0.92f * s, 1.08f * s)

    /** Voiture ou train qui tourne en rond ; [v] > 0 : sens des aiguilles vu d'en haut (x vers z). */
    fun lap(id: String, r: Float, a: Float, v: Float, tint: Int = -1) { val i = put(id, cos(a) * r, sin(a) * r, 0f, 1f, tint); if (i >= 0) { o.lapR[i] = r; o.lapV[i] = v; o.lapA[i] = a; o.lapS[i] = abs(v) } }

    /** Touffes d'herbe et collines boisées tout autour, nuages : jamais ramassés. */
    fun backdrop() {
        if (!town.mood.snow) for (i in 0 until 240) {
            val a = f() * TWO_PI; val d = 0.3f + 13f * f() * f(); val x = town.startX + cos(a) * d; val z = town.startZ + sin(a) * d
            if (town.road(x, z) > 0.4f && town.pave(x, z) < -0.1f && town.spot(x, z) < -0.1f && town.wild(x, z)) put("grass", x, z, s = 0.8f + 0.9f * f())
        }
        val tree = if (town.mood.snow) "hillfir" else "hilltree"
        for (i in 0 until 120) { val a = f() * TWO_PI; val d = town.radius + 8f + 46f * f(); val x = cos(a) * d; val z = sin(a) * d; val k = town.book[tree]; val s = 1.1f + 1.1f * f(); val yaw = f() * TWO_PI; val c = tint(k); if (town.wild(x, z)) o.add(k, x, z, yaw, s, c, town.height(x, z) - 0.3f) }
        for (i in 0 until 13) { val a = (i + 0.6f * f()) * TWO_PI / 13; val d = 170f + 60f * f(); val k = town.book["cloud"]; o.add(k, cos(a) * d, sin(a) * d, -a + PI_F / 2f, 11f + 9f * f(), 0xFFFFFF, 34f + 42f * f()) }
    }
}

/** Relief : plat dans la ville, collines rondes tout autour. */
internal fun hillHeight(radius: Float, x: Float, z: Float): Float {
    val d = sqrt(x * x + z * z) - radius - 1f; if (d <= 0f) return 0f
    val a = atan2(z, x); val t = min(1f, d / 46f); val s = t * t * (3f - 2f * t)
    return s * (13f + 6.5f * sin(a * 5f + 1.3f) + 4f * sin(a * 9f) + 2f * sin(d * 0.11f + a * 3f))
}

// ---------------------------------------------------------------------------- 1. La place au soleil
internal class SunnyTown : BallTown(
    "sunny", 0, "tower", BallFinale.PLANET, 63f, 9.2f, 0.050f,
    BallMood(
        dir(-0.55f, 0.78f, 0.50f), 0xFFF1D2, 2.35f, 0xA9D4FF, 0.86f, 0xD9B98C, 0x4BA6F2, 0xCDEBFB, 0xFFF0C8,
        0x7CC850, 0x5FB445, 0xF2CFA4, 0xE3B384, 0x707684, 0xFFF6E0, 0xF6EBDD, 0xF6DFA2, 0xE7C67F, 1.0f, 0f, 0f, 0x74C04E, 0xFF5A4F, 0xFFA25C
    ), listOf("apple", "hen", "sheep", "car", "tree", "house", "tower")
) {
    init { startX = 0f; startZ = 37f; startYaw = 0f; showX = 0f; showZ = 18.5f }
    override fun road(x: Float, z: Float): Float {
        val r = sqrt(x * x + z * z); var d = min(abs(r - 18.5f), abs(r - 49f)) - 3f
        if (r in 16f..52f) d = min(d, min(abs(x - z), abs(x + z)) * 0.7071f - 2.7f)
        return d
    }
    override fun pave(x: Float, z: Float): Float {
        val r = sqrt(x * x + z * z); val w = 1.5f - road(x, z)
        var p = max(w, 15.6f - r)
        p = max(p, strip(x, z, 0f, 22f, 0f, 32.5f, 1.1f)); p = max(p, 1.0f - abs(sqrt(x * x + (z - 37f) * (z - 37f)) - 5.6f))
        p = max(p, strip(x, z, 6f, 37f, 17f, 39f, 0.9f)); return max(p, strip(x, z, -6f, 37f, -17f, 39f, 0.9f))
    }
    override fun spot(x: Float, z: Float) = disc(x, z, 9.6f, 32.6f, 2.5f)

    override fun Placer.fill() {
        put("tower", 0f, 0f, 0f)
        // rangées de maisons qui regardent la rue
        fun row(a0: Float, r: Float, vararg ids: String) { for ((i, id) in ids.withIndex()) { val a = (a0 + (i - (ids.size - 1) / 2f) * (if (r < 35f) 17.5f else 10.8f)) * PI_F / 180f; val inward = if (r < 35f) PI_F else 0f; put(id, cos(a) * r, sin(a) * r, PI_F / 2f - a + inward) } }
        for (side in intArrayOf(0, 180, 270)) { row(side.toFloat(), 27.2f, "shop", "bighouse", "house"); row(side.toFloat(), 40.4f, "house", "shop", "house", "bighouse", "house") }
        put("windmill", 42f, 42f, PI_F * 1.25f); put("windmill", -42f, 42f, PI_F * 0.75f, 0.9f)
        for (a in intArrayOf(12, 62, 118, 168, 205, 250, 290, 335)) { val b = a * PI_F / 180f; put(if (a % 4 == 0) "house" else "bighouse", cos(b) * 58.2f, sin(b) * 58.2f, -PI_F / 2f - b) }
        put("fountain", 0f, 27.5f, 0f, 0.8f); put("fountain", 0f, -11f, 0f); put("stand", 9.5f, 9f, 0.8f); put("stand", -9.5f, 9f, -0.8f); put("stand", 12f, -4f, 1.6f); put("stand", -12f, -4f, -1.6f)
        put("helicopter", 9f, 57f, 0.5f); put("rocket", -8f, 57.5f); put("piano", -3.8f, 12.3f, 0.3f)
        // la circulation
        val cars = arrayOf("car", "bus", "car", "police", "car", "truck", "car", "ambulance"); for ((i, c) in cars.withIndex()) lap(c, 47.6f, i * TWO_PI / cars.size, 3.6f)
        val back = arrayOf("car", "car", "firetruck", "car", "bus", "car"); for ((i, c) in back.withIndex()) lap(c, 50.4f, 0.3f + i * TWO_PI / back.size, -3.4f)
        for ((i, c) in arrayOf("car", "car", "police", "motorbike").withIndex()) lap(c, 17.2f, i * 1.57f, 2.8f)
        for (i in 0..3) { val a = (45f + 90f * i) * PI_F / 180f; for (k in 0..2) { val r = 26f + k * 6.5f; val s = if (k % 2 == 0) 1 else -1; put(if ((i + k) % 5 == 4) "truck" else "car", cos(a) * r - sin(a) * 1.7f * s, sin(a) * r + cos(a) * 1.7f * s, PI_F / 2f - a) } }
        val block = { x: Float, z: Float -> road(x, z) > 0.7f }; val lawn = { x: Float, z: Float -> road(x, z) > 1.6f && pave(x, z) < -0.1f }
        for (i in 0 until 22) { val a = i * TWO_PI / 22 + 0.14f; for (r in floatArrayOf(22.2f, 45.1f)) { val x = cos(a) * r; val z = sin(a) * r; if (road(x, z) > 0.4f && (r > 30f || i % 2 == 0)) put("lamp", x, z) } }
        sow(26, "tree roundtree", 0f, 0f, 21f, 62f, 1.05f, 0.8f, 1.15f, lawn); sow(16, "roundtree tree", 0f, 40f, 9f, 17f, 1.0f, 0.65f, 0.9f, lawn)
        // la ferme et ses troupeaux
        flock("cow", 8, -17f, 56f, 5f); flock("sheep", 10, 21f, 55f, 5f); flock("sheep", 8, -11f, 31f, 3.5f); flock("horse", 6, 30f, 53f, 5f); flock("pig", 7, -29f, 51.5f, 4f); flock("goat", 5, 12f, 42.5f, 2.6f)
        put("tractor", -25f, 56f, 1f); put("tractor", 25f, 58f, 4f); put("boat", 15f, 30f, 0.8f)
        for (i in 0..7) { val a = i * TWO_PI / 8 + 0.4f; put("bench", cos(a) * 7.2f, 37f + sin(a) * 7.2f, -PI_F / 2f - a) }
        sow(34, "barrel crate mailbox hydrant bicycle bush motorbike bush bench crate", 0f, 0f, 9f, 60f, 1.25f, ok = block)
        flock("firefighter", 5, 22.5f, 24.5f, 2.6f); flock("clown", 4, -5f, 10.5f, 2.4f)
        // autour du départ : du plus grand au plus petit
        flock("hen", 8, -5.8f, 33.2f, 1.9f); flock("cone", 6, 3.6f, 42.8f, 1.5f); flock("dog", 5, 6.6f, 43f, 1.6f); flock("rabbit", 7, 4.2f, 31.6f, 1.6f); flock("cat", 6, -8f, 40.6f, 1.8f); flock("teddy", 5, -3.4f, 43.4f, 1.4f)
        flock("tulip", 12, -4.2f, 38.6f, 1.5f); flock("sunflower", 6, 10.5f, 37.2f, 1.5f); flock("daisy", 9, 3.7f, 39.4f, 1.2f); flock("watermelon", 6, 8.7f, 33f, 1.6f)
        sow(44, "football book drum flowerpot hedgehog gift xylophone guitar", 0f, 37f, 2.4f, 15f, 1.3f, ok = block)
        sow(56, "apple block duckling cup strawberry mushroom snail butterfly cherry mouse pencil heart icecream", 0f, 37f, 0.8f, 7.5f, 1.3f, ok = block)
        flock("duckling", 7, 1.5f, 34.6f, 0.8f); flock("apple", 8, -2.1f, 36.3f, 0.8f); flock("ladybug", 9, 0.9f, 37.8f, 0.6f)
        sow(120, "marble button candy ladybug die eraser star pencil", 0f, 37f, 0.32f, 3.6f, 1.3f)
        // un peu de tout partout : la ville vit
        sow(60, "football hen cat apple flowerpot dog tulip cone rabbit gift", 0f, 0f, 9f, 60f, 1.4f, 1f, 1.3f, block); sow(26, "tulip daisy sunflower", 0f, 0f, 21f, 61f, 1.4f, 1f, 1.4f, lawn)
    }
}

// ---------------------------------------------------------------------------- 2. Le village de neige, au coucher du soleil
internal class SnowTown : BallTown(
    "snow", 1, "bigfir", BallFinale.SNOWMAN, 60f, 9.0f, 0.050f,
    BallMood(
        dir(0.80f, 0.40f, 0.30f), 0xFFC79A, 2.3f, 0x9FB4FF, 0.92f, 0xC9C4F0, 0x6E8FE6, 0xFFD3C4, 0xFFB08A,
        0xF4F8FF, 0xDCE8FC, 0xD9CFC9, 0xC2B4B4, 0xC4D3EE, 0xFFFFFF, 0xFFFFFF, 0xAFE3F7, 0x8CCDF0, 1.0f, 0.35f, 1f, 0xEEF4FF, 0x3E9BF0, 0xF3FAFF, snow = true
    ), listOf("bauble", "penguin", "reindeer", "sled", "fir", "chalet", "bigfir")
) {
    init { startX = -30f; startZ = 22f; startYaw = 0.93f; showX = 45f; showZ = 0f }
    private fun way(x: Float) = 12f * sin(x * 0.075f)                                         // la grand-rue serpente
    override fun road(x: Float, z: Float): Float {
        val r = sqrt(x * x + z * z); val slope = 0.9f * cos(x * 0.075f)
        var d = abs(z - way(x)) / sqrt(1f + slope * slope) - 2.6f; if (r > 52f) d = max(d, r - 53f)
        d = min(d, abs(r - 45f) - 2.4f)
        return max(d, 13.4f - r)
    }
    override fun pave(x: Float, z: Float) = max(max(12.6f - sqrt(x * x + z * z), 1.2f - road(x, z)), strip(x, z, -30f, 22f, -8f, 8f, 1.2f))
    override fun spot(x: Float, z: Float) = max(disc(x, z, -31f, 29.5f, 6f), disc(x, z, -26.5f, 32f, 4.4f))

    override fun Placer.fill() {
        put("bigfir", 0f, 0f, 0f); put("church", 17f, -23f, -0.65f); put("church", -35.5f, -31f, 0.85f, 0.85f)
        val land = { x: Float, z: Float -> road(x, z) > 0.8f && spot(x, z) < -0.4f }; val yard = { x: Float, z: Float -> road(x, z) > 1.5f && spot(x, z) < -0.5f && pave(x, z) < -0.2f }
        // chalets le long de la rue et de l'anneau
        for (i in 0..11) { val x = -48f + i * 8.7f; for (s in intArrayOf(-1, 1)) { val z = way(x) + s * 8.8f; val r = sqrt(x * x + z * z); if (r > 17f && r < 57f && abs(r - 45f) > 6.6f && spot(x, z) < -4f && sqrt((x + 30f) * (x + 30f) + (z - 22f) * (z - 22f)) > 11f && free(BallKinds["chalet"], x, z, 1f, 0.86f)) put("chalet", x, z, if (s > 0) PI_F else 0f) } }
        for (i in 0..17) { val a = i * TWO_PI / 18 + 0.1f; val x = cos(a) * 38.2f; val z = sin(a) * 38.2f; if (road(x, z) > 4.2f && spot(x, z) < -4f && sqrt((x + 30f) * (x + 30f) + (z - 22f) * (z - 22f)) > 11f && free(BallKinds["chalet"], x, z, 1f, 0.86f)) put("chalet", x, z, PI_F / 2f - a) }
        for (i in 0..8) { val a = i * TWO_PI / 9 + 0.5f; val x = cos(a) * 54.5f; val z = sin(a) * 54.5f; if (road(x, z) > 3.4f && free(BallKinds["chalet"], x, z, 1f, 0.86f)) put("chalet", x, z, -PI_F / 2f - a) }
        lap("train", 45f, 0f, 3.4f); for (i in 1..3) lap("truck", 45f, -i * 7.2f / 45f, 3.4f); for ((i, c) in arrayOf("car", "bus", "car", "firetruck", "car").withIndex()) lap(c, 45f, 1.1f + i * 0.95f, 3.4f)
        for (i in 0..15) { val a = i * TWO_PI / 16; put("lamp", cos(a) * 12.2f, sin(a) * 12.2f) }
        for (i in 0..13) { val x = -46f + i * 7.1f; val z = way(x) + 3.6f * (if (i % 2 == 0) 1 else -1); if (x * x + z * z > 200f && road(x, z) > 0.3f) put("lamp", x, z) }
        for (i in 0..5) { val a = i * TWO_PI / 6 + 0.3f; put("stand", cos(a) * 9.6f, sin(a) * 9.6f, PI_F / 2f - a) }
        put("helicopter", -47f, 27f, 1f); put("tractor", 30f, 26f, 2f); put("piano", 6.4f, 4.6f, 1f); put("boat", -24.6f, 34.5f, 0.6f, 0.9f)
        sow(52, "fir fir roundtree fir", 0f, 0f, 16f, 59f, 1.0f, 0.75f, 1.2f, yard); sow(14, "fir", -30f, 26f, 9f, 16f, 1.0f, 0.55f, 0.8f, yard)
        flock("reindeer", 8, -19f, 34f, 3.4f); flock("reindeer", 6, 24f, 34f, 5f); flock("snowman", 7, -37.5f, 16f, 3.4f); flock("snowman", 6, 8f, 24f, 4f); flock("sled", 7, -23.5f, 25f, 2.8f); flock("sled", 5, 33f, -8f, 4f); flock("sheep", 8, 27f, 14f, 4f); flock("horse", 5, -8f, -30f, 4f)
        sow(40, "barrel crate bench bush motorbike mailbox hydrant snowman bicycle", 0f, 0f, 12f, 57f, 1.25f, ok = land); flock("firefighter", 4, 5f, 16f, 2f)
        flock("penguin", 12, -31f, 29f, 3.6f); flock("penguin", 6, -26.5f, 22f, 2f); flock("lantern", 9, -33.6f, 20.5f, 2.2f); flock("gift", 10, -27.5f, 18.6f, 2f); flock("rabbit", 7, -34f, 24.6f, 1.6f); flock("teddy", 5, -29.5f, 16.4f, 1.6f); flock("dog", 5, -36.5f, 21f, 1.6f)
        sow(44, "gift drum book football teddy lantern hedgehog cat xylophone", -30f, 22f, 2.4f, 14f, 1.3f, ok = { x, z -> road(x, z) > 0.4f })
        sow(56, "bauble snowflake cup block heart mouse duckling mushroom pencil bauble apple icecream", -30f, 22f, 0.8f, 7f, 1.3f, ok = { x, z -> road(x, z) > 0.3f })
        flock("bauble", 9, -28.9f, 20.6f, 0.8f); flock("snowflake", 8, -31.6f, 22.8f, 0.8f)
        sow(120, "marble candy star button die candy eraser star", -30f, 22f, 0.32f, 3.5f, 1.3f)
        sow(60, "gift lantern cat football dog teddy rabbit penguin", 0f, 0f, 9f, 57f, 1.4f, 1f, 1.3f, land)
    }
}

// ---------------------------------------------------------------------------- 3. La fête foraine, la nuit
internal class FairTown : BallTown(
    "fair", 2, "wheel", BallFinale.FIREWORKS, 58f, 9.0f, 0.050f,
    BallMood(
        dir(-0.40f, 0.72f, 0.55f), 0xA9B8FF, 1.15f, 0x6E6CD8, 0.80f, 0x8A5AA0, 0x1B1C58, 0x7A4AA8, 0xD9C8FF,
        0x3E8A6A, 0x2F7560, 0xC98BA0, 0xA86E92, 0x5C5078, 0xFFE3A0, 0xF3C9D8, 0xE9B96A, 0xD79C58, 1.15f, 1f, 0f, 0x2E6E66, 0x7A5CFF, 0x35D6E8
    ), listOf("popcorn", "gift", "balloons", "clown", "car", "tent", "wheel")
) {
    init { startX = 0f; startZ = 40f; startYaw = 0f; showX = 0f; showZ = 24f }
    override fun road(x: Float, z: Float): Float { val r = sqrt(x * x + z * z); return abs(r - 50.5f) - 2f }
    override fun pave(x: Float, z: Float): Float {
        var p = max(disc(x, z, 0f, 40f, 7f), disc(x, z, 0f, 8f, 11f)); p = max(p, strip(x, z, 0f, 48f, 0f, -14f, 3f)); p = max(p, strip(x, z, -38f, 8f, 38f, 8f, 2.6f)); p = max(p, disc(x, z, 0f, -20f, 9f))
        p = max(p, disc(x, z, -32f, 8f, 7.5f)); p = max(p, disc(x, z, 32f, 8f, 7.5f)); p = max(p, strip(x, z, 0f, 40f, -32f, 8f, 1.8f)); return max(p, strip(x, z, 0f, 40f, 32f, 8f, 1.8f))
    }
    override fun spot(x: Float, z: Float) = max(disc(x, z, -20f, -22f, 7.5f), disc(x, z, 22f, -20f, 7.5f))

    override fun Placer.fill() {
        put("wheel", 0f, -24f, 0f); put("bigtop", -32f, -4f, 1.1f); put("bigtop", 33f, -4f, -1.1f); put("bigtop", -21f, -38f, 0.5f, 0.85f); put("bigtop", 22f, -38f, -0.5f, 0.85f)
        put("carousel", 0f, 8f, 0f); put("carousel", -20f, -22f, 0f, 0.9f); put("carousel", 22f, -20f, 0f, 0.9f)
        val open = { x: Float, z: Float -> road(x, z) > 0.8f }; val lawn = { x: Float, z: Float -> road(x, z) > 1.2f && pave(x, z) < -0.4f && spot(x, z) < -0.3f }
        lap("train", 50.5f, 1.4f, 3.8f); for (i in 1..4) lap("truck", 50.5f, 1.4f - i * 7.2f / 50.5f, 3.8f, intArrayOf(0xF23D3D, 0xFFD52E, 0x2F9BFF, 0x3CC46A)[i - 1]); lap("train", 50.5f, 4.5f, 3.8f); for (i in 1..3) lap("bus", 50.5f, 4.5f - i * 7.4f / 50.5f, 3.8f)
        // allée des baraques
        for (i in 0..5) for (s in intArrayOf(-1, 1)) { val z = 32.5f - i * 4.4f; if (abs(z - 8f) > 11f || i < 3) put(if (i % 2 == 0) "stand" else "tent", s * 5.6f, z, if (s > 0) -PI_F / 2f else PI_F / 2f, if (i % 2 == 0) 1f else 0.72f) }
        for (i in 0..11) { val a = i * TWO_PI / 12 + 0.26f; put("tent", cos(a) * 43f, sin(a) * 43f, -PI_F / 2f - a, 0.95f + 0.25f * f()) }
        for (s in intArrayOf(-1, 1)) for (i in 0..5) put("lamp", s * 3.5f, 45f - i * 5.2f); for (s in intArrayOf(-1, 1)) for (i in 0..4) { put("lamp", s * (12f + i * 5f), 11.2f); put("lamp", s * (12f + i * 5f), 4.8f) }; for (i in 0..7) { val a = i * TWO_PI / 8 + 0.4f; put("lamp", cos(a) * 9.4f, 8f + sin(a) * 9.4f) }
        // autos tamponneuses et engins
        flock("car", 9, -21f, 27f, 6f, 0.85f); flock("car", 8, 21f, 27f, 6f, 0.85f); put("rocket", 13.5f, -8f); put("rocket", -13.5f, -8f); put("helicopter", 27f, 21f, 2f); put("firetruck", -27f, 19f, 1f); put("police", 9f, 46.5f, 1.2f); put("ambulance", -10f, 46.4f, -1f); put("boat", 14f, -30f, 1f); put("boat", -14f, -31f, 2f); put("piano", 5.4f, 14f, 3.6f); put("fountain", -32f, 11f, 0f, 0.7f); put("fountain", 32f, 11f, 0f, 0.7f); put("helicopter", -30f, 24f, 1f); put("police", 26f, 32f, 2f)
        sow(34, "roundtree tree", 0f, 0f, 14f, 57f, 1.0f, 0.75f, 1.05f, lawn)
        flock("clown", 7, 9.5f, 36f, 3f); flock("clown", 6, 0f, -11f, 3f); flock("balloons", 8, -8.2f, 35.4f, 2.6f); flock("balloons", 6, 13f, 13f, 3f); flock("balloons", 6, -13f, 13f, 3f); flock("horse", 6, -11f, 20f, 3f); flock("pig", 6, 11.5f, 21f, 2.6f); flock("firefighter", 5, -26f, 14f, 2.4f)
        sow(46, "barrel crate bench drum bicycle motorbike hydrant bush balloons", 0f, 0f, 9f, 56f, 1.25f, ok = open)
        flock("gift", 9, 4.8f, 42.6f, 1.8f); flock("teddy", 8, -4.6f, 42.4f, 1.7f); flock("lantern", 8, -3.4f, 36.4f, 1.6f); flock("football", 8, 3.6f, 36f, 1.6f); flock("dog", 5, 7.6f, 41f, 1.7f); flock("rabbit", 6, -7.4f, 40f, 1.6f); flock("drum", 5, 0f, 45.2f, 1.6f)
        sow(44, "drum guitar xylophone football teddy gift lantern cone cat", 0f, 40f, 2.4f, 14f, 1.3f, ok = open)
        sow(56, "popcorn icecream duckling block cup heart cherry popcorn strawberry pencil apple icecream", 0f, 40f, 0.8f, 7f, 1.3f, ok = open)
        flock("popcorn", 9, 1.6f, 38.2f, 0.9f); flock("duckling", 8, -1.7f, 41.4f, 0.8f); flock("star", 9, 0.6f, 40.9f, 0.6f)
        sow(120, "candy marble star die button candy star marble", 0f, 40f, 0.32f, 3.5f, 1.3f)
        sow(64, "gift lantern football teddy dog cone cat drum", 0f, 0f, 9f, 56f, 1.4f, 1f, 1.3f, open)
    }
}

internal fun dir(x: Float, y: Float, z: Float): FloatArray { val l = sqrt(x * x + y * y + z * z); return floatArrayOf(x / l, y / l, z / l) }
