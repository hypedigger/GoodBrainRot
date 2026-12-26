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
// bille à la tour. Chaque ville garde son allure, mais ses rues et ses quartiers changent à chaque partie (voir ToyGen).
// ===========================================================================

internal enum class BallFinale { PLANET, SNOWMAN, FIREWORKS }

/** Lumière et couleurs d'une ville ; couleurs en 0xRRGGBB. */
internal class BallMood(
    val sunDir: FloatArray, val sun: Int, val sunK: Float, val sky: Int, val skyK: Float, val gnd: Int, val zenith: Int, val horizon: Int, val glow: Int,
    val grass0: Int, val grass1: Int, val pave0: Int, val pave1: Int, val road: Int, val mark: Int, val curb: Int, val spot0: Int, val spot1: Int,
    val expo: Float, val night: Float, val sparkle: Float, val hill: Int, val ball0: Int, val ball1: Int, val snow: Boolean = false
)

/**
 * Le plan d'un lieu en miniature : ses rues, ses places, et ce qui y est posé (objets tirés de [book]). La graine [seed] décide
 * de tout : même graine, même lieu ; le jeu en tire une nouvelle à chaque partie.
 */
internal abstract class ToyPlan(val radius: Float, val mood: BallMood, val seed: Int, val book: KindBook = BallKinds) {
    /** Le hasard du tracé (celui des objets est dans [Placer]). */
    private val dice = Random(seed * 7919 + 17)
    protected fun g(a: Float, b: Float) = a + (b - a) * dice.nextFloat()
    protected fun gi(a: Int, b: Int) = a + dice.nextInt(b - a + 1)
    protected fun side() = if (dice.nextBoolean()) 1f else -1f
    var startX = 0f; var startZ = 0f; var startYaw = 0f
    /** Où commence la démonstration, derrière le menu. */
    var showX = 0f; var showZ = 0f
    /** Rayon du jardin du départ : ni maison ni quartier dedans. */
    var home = 10f; protected set
    /** Centre de la ronde des voitures. */
    open val lapX get() = 0f; open val lapZ get() = 0f
    /** Les trouvailles de la partie (voir [Placer.rares]). */
    var rares = intArrayOf(-1, -1, -1); private set

    /** Distance au bord de la rue (négative dans la rue). */
    abstract fun road(x: Float, z: Float): Float
    /** Distance au bord du dallage (positive dessus). */
    abstract fun pave(x: Float, z: Float): Float
    /** Endroit spécial (bac à sable, étang gelé, piste) : positif dedans. */
    abstract fun spot(x: Float, z: Float): Float
    /** Quatrième matière, pour les jeux qui en ont une (labour, massif) : positif dedans. */
    open fun soil(x: Float, z: Float): Float = -4f
    open fun height(x: Float, z: Float): Float = hillHeight(radius, x, z)
    /** Herbe et arbres du décor peuvent pousser là. */
    open fun wild(x: Float, z: Float) = true
    /** Où l'on pose un objet ordinaire, une maison ; et la place libre autour d'un point, pour un quartier. */
    open fun land(x: Float, z: Float) = road(x, z) > 0.35f && soil(x, z) < -0.15f
    open fun plot(x: Float, z: Float) = road(x, z) > 0.7f && walk(x, z) < -0.2f && spot(x, z) < -0.3f && soil(x, z) < -0.3f && !near(x, z)
    open fun lawn(x: Float, z: Float) = road(x, z) > 1.6f && pave(x, z) < -0.1f && spot(x, z) < -0.3f && soil(x, z) < -0.3f
    open fun clear(x: Float, z: Float) = min(-pave(x, z), min(-spot(x, z), -soil(x, z))) - 0.3f
    /** Les allées et les places seules, sans les trottoirs. */
    protected open fun walk(x: Float, z: Float) = -4f
    protected fun near(x: Float, z: Float) = (x - startX) * (x - startX) + (z - startZ) * (z - startZ) < home * home
    abstract fun Placer.fill()

    fun objects(): BallObjects { val p = Placer(this); p.fill(); p.backdrop(); rares = p.rares.copyOf(); return p.o }

    /** Le départ, à [r] mètres du milieu dans la direction [a], tourné vers le milieu. */
    protected fun startAt(a: Float, r: Float) { startX = cos(a) * r; startZ = sin(a) * r; startYaw = atan2(-cos(a), sin(a)) }
    protected fun disc(x: Float, z: Float, cx: Float, cz: Float, r: Float) = r - sqrt((x - cx) * (x - cx) + (z - cz) * (z - cz))
    protected fun strip(x: Float, z: Float, ax: Float, az: Float, bx: Float, bz: Float, w: Float): Float {
        val ux = bx - ax; val uz = bz - az; val t = (((x - ax) * ux + (z - az) * uz) / (ux * ux + uz * uz)).coerceIn(0f, 1f)
        val dx = x - ax - ux * t; val dz = z - az - uz * t; return w - sqrt(dx * dx + dz * dz)
    }
    /** Écart entre deux directions, de 0 à π. */
    protected fun turn(a: Float, b: Float): Float { var d = abs(a - b) % TWO_PI; if (d > PI_F) d = TWO_PI - d; return d }
}

internal abstract class BallTown(
    val id: String, val index: Int, val finalKind: String, val finale: BallFinale, radius: Float, val endR: Float, val gain: Float, mood: BallMood, stepIds: List<String>, seed: Int
) : ToyPlan(radius, mood, seed) {
    /** L'échelle des tailles montrée à l'enfant : du plus petit au monument. */
    val steps: IntArray = stepIds.map { BallKinds[it].index }.toIntArray()

    companion object {
        fun of(i: Int, seed: Int = 1): BallTown { BallKinds.build(); return when (i) { 0 -> SunnyTown(seed); 1 -> SnowTown(seed); else -> FairTown(seed) } }
        const val COUNT = 3
    }
}

/** Relief : plat dans la ville, collines rondes tout autour. */
internal fun hillHeight(radius: Float, x: Float, z: Float): Float {
    val d = sqrt(x * x + z * z) - radius - 1f; if (d <= 0f) return 0f
    val a = atan2(z, x); val t = min(1f, d / 46f); val s = t * t * (3f - 2f * t)
    return s * (13f + 6.5f * sin(a * 5f + 1.3f) + 4f * sin(a * 9f) + 2f * sin(d * 0.11f + a * 3f))
}

// ---------------------------------------------------------------------------- 1. La place au soleil
internal class SunnyTown(seed: Int) : BallTown(
    "sunny", 0, "tower", BallFinale.PLANET, 63f, 9.2f, 0.050f,
    BallMood(
        dir(-0.55f, 0.78f, 0.50f), 0xFFF1D2, 2.35f, 0xA9D4FF, 0.86f, 0xD9B98C, 0x4BA6F2, 0xCDEBFB, 0xFFF0C8,
        0x7CC850, 0x5FB445, 0xF2CFA4, 0xE3B384, 0x707684, 0xFFF6E0, 0xF6EBDD, 0xF6DFA2, 0xE7C67F, 1.0f, 0f, 0f, 0x74C04E, 0xFF5A4F, 0xFFA25C
    ), listOf("apple", "hen", "sheep", "car", "tree", "house", "tower"), seed
) {
    private val inner = g(17.6f, 19.6f); private val outer = g(47f, 49.6f)
    /** Les rues droites, du petit anneau au grand, et la place du départ au milieu d'un des quartiers. */
    private val spokes: FloatArray; private val a: Float; private val park = g(4.9f, 6.3f)
    private val sandA = g(0f, TWO_PI); private val sandR = g(2.2f, 2.9f); private val sandX: Float; private val sandZ: Float
    init {
        val n = gi(3, 5); val a0 = g(0f, TWO_PI); spokes = FloatArray(n) { a0 + (it + g(-0.09f, 0.09f)) * TWO_PI / n }
        a = (0 until n).map { spokes[it] + turn(spokes[it], spokes[(it + 1) % n]) / 2f }.minBy { turn(it, PI_F / 2f) }
        startAt(a, (inner + outer) / 2f + g(2f, 4f)); home = 10.5f; showX = cos(a) * inner; showZ = sin(a) * inner
        sandX = startX + cos(sandA) * (park + 2.2f + sandR); sandZ = startZ + sin(sandA) * (park + 2.2f + sandR)
    }
    override fun road(x: Float, z: Float): Float {
        val r = sqrt(x * x + z * z); var d = min(abs(r - inner), abs(r - outer)) - 3f
        for (s in spokes) { val c = cos(s); val e = sin(s); if (x * c + z * e > 0f) d = min(d, max(abs(z * c - x * e) - 2.7f, max(inner - r, r - outer))) }
        return d
    }
    override fun walk(x: Float, z: Float): Float {
        val r = sqrt(x * x + z * z); val c = cos(a); val e = sin(a); val s = sqrt(startX * startX + startZ * startZ)
        var p = max(inner - 2.9f - r, strip(x, z, c * (inner + 3.5f), e * (inner + 3.5f), c * (s - park), e * (s - park), 1.1f))
        p = max(p, 1.0f - abs(sqrt((x - startX) * (x - startX) + (z - startZ) * (z - startZ)) - park))
        for (k in intArrayOf(-1, 1)) p = max(p, strip(x, z, startX - e * k * park, startZ + c * k * park, startX - e * k * (park + 9f) + c * 2f, startZ + c * k * (park + 9f) + e * 2f, 0.9f))
        return p
    }
    override fun pave(x: Float, z: Float) = max(1.5f - road(x, z), walk(x, z))
    override fun spot(x: Float, z: Float) = disc(x, z, sandX, sandZ, sandR)

    override fun Placer.fill() {
        // la circulation
        val near = inner - 1.35f; val go = outer - 1.4f; val back = outer + 1.4f; lane(near); lane(go); lane(back)
        val big = "bus truck ambulance police firetruck".split(' ').shuffled(rnd)
        val cars = listOf("car", big[0], "car", big[1], "car", big[2], "car", big[3]); for ((i, c) in cars.withIndex()) lap(c, go, i * TWO_PI / cars.size, 3.6f)
        for (i in 0 until 6) lap(if (i == 2) big[4] else if (i == 4) "bus" else "car", back, 0.3f + i * TWO_PI / 6, -3.4f)
        for ((i, c) in arrayOf("car", "car", "police", "motorbike").withIndex()) lap(c, near, i * 1.57f, 2.8f)
        // la place de la tour
        force("tower", 0f, 0f, atan2(cos(a), sin(a))); val mid = inner - 7.4f
        when (n(0, 2)) {
            0 -> { ring("stand", 0f, 0f, mid, n(5, 7), 1); flock("clown", 5, cos(a) * mid, sin(a) * mid, 2.6f) }
            1 -> { ring("fountain", 0f, 0f, mid, 3, 0, 0.85f); ring("bench", 0f, 0f, mid + 2.6f, 9, 1); flock("firefighter", 5, -cos(a) * mid, -sin(a) * mid, 3f) }
            else -> { ring("stand fountain", 0f, 0f, mid, 4, 1, 0.9f); ring("clown balloons", 0f, 0f, mid + 2.4f, 10, 1) }
        }
        rare(2, "carousel bigtop church", 19f, 40f); rare(1, "rocket helicopter", 14f, 30f)
        put("fountain", cos(a) * (inner + 8.4f), sin(a) * (inner + 8.4f), 0f, 0.8f, ok = land)
        // les maisons, tournées vers la rue ; un moulin ou deux à la sortie de la ville
        for (i in 0 until n(1, 2)) for (t in 0 until 40) { val b = f() * TWO_PI; val r = radius - 4.2f; if (put("windmill", cos(b) * r, sin(b) * r, atan2(-cos(b), -sin(b)), 0.95f, 0.4f, ok = plot) >= 0) break }
        houses(31, "house bighouse shop house bighouse", 1.5f)
        for (s in spokes) for (k in 0..2) { val r = inner + 7f + k * 6.8f; val w = if (k % 2 == 0) 1.35f else -1.35f; put(if (n(0, 5) == 0) "truck" else "car", cos(s) * r - sin(s) * w, sin(s) * r + cos(s) * w, atan2(cos(s), sin(s)) + (if (w > 0f) 0f else PI_F), ok = { _, _ -> true }) }
        // les quartiers
        val z = zones(13, 2.9f, 7.6f); val herds = "cow sheep horse sheep pig goat cow".split(' ').shuffled(rnd)
        val plans = listOf<(Zone) -> Unit>(
            { meadow(it, "cow", 9, "tree roundtree", "tractor") }, { meadow(it, "sheep", 11, "roundtree") }, { meadow(it, herds[0], 8, "tree", "tractor") }, { meadow(it, herds[1], 9, "roundtree") }, { meadow(it, herds[2], 8, "tree") }
        ).plus(listOf<(Zone) -> Unit>(
            { parking(it, "car car car police", "bus truck") }, { playground(it) }, { market(it, "watermelon flowerpot crate") }, { orchard(it, "roundtree", "apple") }, { wood(it, "tree roundtree", "mushroom hedgehog") },
            { flowers(it, "tulip daisy sunflower") }, { camp(it) }, { concert(it, "clown firefighter") }, { depot(it, "firetruck truck ambulance") }, { party(it) }
        ).shuffled(rnd))
        val order = plans.take(5).shuffled(rnd).zip(plans.drop(5)).flatMap { listOf(it.first, it.second) } + plans.drop(10); for ((i, q) in z.withIndex()) order[i % order.size](q)
        // autour du départ
        ring("bench", startX, startZ, park + 1.7f, 8, 1)
        sow(14, "roundtree tree", startX, startZ, home - 1f, 17f, 0.1f, 0.65f, 0.9f, lawn)
        garden("marble button candy ladybug die eraser star", 120, "apple block duckling cup strawberry mushroom snail butterfly cherry mouse pencil heart icecream", 56, "football book drum flowerpot hedgehog gift xylophone guitar watermelon", 44, "hen cone dog rabbit cat teddy tulip sunflower daisy watermelon", 9)
        rare(0, "piano balloons penguin", 9f, 17f, ok = land)
        // un peu de tout partout : la ville vit
        along("lamp", 22, 0.75f, 6.2f); sow(16, "tree roundtree", 0f, 0f, 21f, 62f, 0.1f, 0.8f, 1.15f, lawn); sow(26, "barrel crate mailbox hydrant bicycle bush motorbike bush bench crate", 0f, 0f, 9f, 60f, 0.2f)
        sow(42, "football hen cat apple flowerpot dog tulip cone rabbit gift", 0f, 0f, 9f, 60f, 0.2f, 1f, 1.3f); sow(14, "tulip daisy sunflower", 0f, 0f, 21f, 61f, 0.2f, 1f, 1.4f, lawn)
        atLeast("sheep", 14); atLeast("cow", 8); atLeast("hen", 8); atLeast("apple", 8); atLeast("tree", 8, 0.9f, lawn); houses(4, "house", 1.3f, 0.94f, 2)
    }
}

// ---------------------------------------------------------------------------- 2. Le village de neige, au coucher du soleil
internal class SnowTown(seed: Int) : BallTown(
    "snow", 1, "bigfir", BallFinale.SNOWMAN, 60f, 9.0f, 0.050f,
    BallMood(
        dir(0.80f, 0.40f, 0.30f), 0xFFC79A, 2.3f, 0x9FB4FF, 0.92f, 0xC9C4F0, 0x6E8FE6, 0xFFD3C4, 0xFFB08A,
        0xF4F8FF, 0xDCE8FC, 0xD9CFC9, 0xC2B4B4, 0xC4D3EE, 0xFFFFFF, 0xFFFFFF, 0xAFE3F7, 0x8CCDF0, 1.0f, 0.35f, 1f, 0xEEF4FF, 0x3E9BF0, 0xF3FAFF, snow = true
    ), listOf("bauble", "penguin", "reindeer", "sled", "fir", "chalet", "bigfir"), seed
) {
    private val ring = g(43.5f, 46f)
    /** La grand-rue serpente : son amplitude, ses virages, sa direction. */
    private val wave = g(8.5f, 13f) * side(); private val bend = g(0.058f, 0.080f); private val dirA = g(-0.6f, 0.6f); private val dc = cos(dirA); private val ds = sin(dirA)
    private val a: Float; private val pondX: Float; private val pondZ: Float; private val pond2X: Float; private val pond2Z: Float; private val pondR = g(5.2f, 6.4f)
    init {
        home = 10.5f
        // le départ : loin de la rue, à l'ouest (la lumière du soir vient de l'est)
        var best = -1f; var ba = 2.5f; var br = 36f; for (t in 0 until 60) { val b = g(1.65f, 3.45f); val r = g(29f, 34.5f); val m = road(cos(b) * r, sin(b) * r); if (m > best) { best = m; ba = b; br = r } }
        a = ba; startAt(ba, br); showX = ring; showZ = 0f
        // l'étang gelé, tout près
        var px = startX; var pz = startZ; best = -9f
        for (t in 0 until 80) { val b = g(0f, TWO_PI); val x = startX + cos(b) * (pondR + 3f); val z = startZ + sin(b) * (pondR + 3f); val m = min(road(x, z) - pondR, 1.5f) + g(0f, 0.4f); if (m > best) { best = m; px = x; pz = z } }
        pondX = px; pondZ = pz; val b = g(0f, TWO_PI); pond2X = px + cos(b) * pondR * 0.75f; pond2Z = pz + sin(b) * pondR * 0.75f
    }
    override fun road(x: Float, z: Float): Float {
        val r = sqrt(x * x + z * z); val u = x * dc + z * ds; val v = z * dc - x * ds; val slope = wave * bend * cos(u * bend)
        var d = abs(v - wave * sin(u * bend)) / sqrt(1f + slope * slope) - 2.6f; if (r > ring + 6f) d = max(d, r - ring - 7f)
        d = min(d, abs(r - ring) - 2.4f); return max(d, 13.4f - r)
    }
    override fun walk(x: Float, z: Float) = max(12.6f - sqrt(x * x + z * z), strip(x, z, startX, startZ, cos(a) * 11f, sin(a) * 11f, 1.2f))
    override fun pave(x: Float, z: Float) = max(walk(x, z), 1.2f - road(x, z))
    override fun spot(x: Float, z: Float) = min(max(disc(x, z, pondX, pondZ, pondR), disc(x, z, pond2X, pond2Z, pondR * 0.72f)), road(x, z) - 1.6f)
    override fun land(x: Float, z: Float) = road(x, z) > 0.35f && spot(x, z) < -0.3f

    override fun Placer.fill() {
        val ice = { x: Float, z: Float -> spot(x, z) > 0.2f }; val start = { x: Float, z: Float -> road(x, z) > 0.35f }
        lane(ring); lap("train", ring, 0f, 3.4f); for (i in 1..3) lap("truck", ring, -i * 7.2f / ring, 3.4f); for ((i, c) in "car bus car firetruck car".split(' ').shuffled(rnd).withIndex()) lap(c, ring, 1.1f + i * 0.95f, 3.4f)
        // le grand sapin et son marché de Noël
        force("bigfir", 0f, 0f, 0f); ring("lamp", 0f, 0f, 12.1f, 14)
        when (n(0, 2)) {
            0 -> { ring("stand", 0f, 0f, 9.4f, n(5, 7), 1); flock("firefighter", 4, cos(a) * 9f, sin(a) * 9f, 2f) }
            1 -> { ring("snowman", 0f, 0f, 9.2f, n(9, 11), 1); ring("lantern", 0f, 0f, 7.2f, 12) }
            else -> { ring("stand snowman", 0f, 0f, 9.4f, 10, 1); ring("gift", 0f, 0f, 7f, 14) }
        }
        rare(2, "carousel bigtop windmill", 17f, 40f); rare(1, "helicopter rocket tent", 13f, 28f)
        for (i in 0 until 2) for (t in 0 until 60) { val b = f() * TWO_PI; val r = f(20f, 36f); val x = cos(b) * r; val z = sin(b) * r; if (put("church", x, z, toRoad(x, z), f(0.86f, 1f), 0.8f, ok = plot) >= 0) break }
        houses(33, "chalet", 1.2f, 1f, 5)
        // les quartiers
        val z = zones(13, 2.9f, 7.4f)
        val always = listOf<(Zone) -> Unit>({ meadow(it, "reindeer", 9, "fir") }, { wood(it, "fir fir roundtree", "gift rabbit") }, { meadow(it, "sheep", 10, "fir") }, { meadow(it, "reindeer", 7, "fir", "sled") }, { meadow(it, "horse", 7, "fir", "tractor") })
        val some = listOf<(Zone) -> Unit>(
            { ring("snowman", it.x, it.z, min(it.r * 0.7f, 3.4f), n(6, 8), 1); flock("lantern", 6, it.x, it.z, 1.4f) }, { rows("sled", it, max(3, (it.r * 1.2f / 1.2f).toInt()), 2, 1.25f, 2.2f); flock("teddy", 5, it.px(0f, it.r * 0.7f), it.pz(0f, it.r * 0.7f), 1.2f) },
            { market(it, "gift lantern crate") }, { camp(it, 0.78f) }, { parking(it, "car car motorbike car", "bus truck") }, { depot(it, "truck firetruck") }, { playground(it) }, { concert(it, "snowman") }, { party(it) }, { wood(it, "fir", "penguin gift", 0.9f) }
        ).shuffled(rnd)
        val order = always.shuffled(rnd).zip(some).flatMap { listOf(it.first, it.second) } + some.drop(5); for ((i, q) in z.withIndex()) order[i % order.size](q)
        // les manchots patinent
        sow(15, "penguin", pondX, pondZ, 0f, pondR + 4f, 0.25f, ok = ice); sow(4, "sled", pondX, pondZ, 0f, pondR + 4f, 0.3f, ok = ice)
        sow(12, "fir", startX, startZ, home - 1.5f, 17f, 0.1f, 0.55f, 0.8f, lawn)
        garden("marble candy star button die candy eraser", 120, "bauble snowflake cup block heart mouse duckling mushroom pencil apple icecream", 56, "gift drum book football teddy lantern hedgehog cat xylophone", 44, "penguin lantern gift rabbit teddy dog cat drum", 9, ok = start)
        rare(0, "piano balloons clown", 9f, 17f, ok = land)
        along("lamp", 14, 0.8f, 7f); sow(34, "fir fir roundtree fir", 0f, 0f, 16f, 59f, 0.1f, 0.75f, 1.2f, lawn); sow(40, "barrel crate bench bush motorbike mailbox hydrant snowman bicycle", 0f, 0f, 12f, 57f, 0.2f)
        sow(62, "gift lantern cat football dog teddy rabbit penguin", 0f, 0f, 9f, 57f, 0.2f, 1f, 1.3f)
        atLeast("reindeer", 13); atLeast("sled", 9); atLeast("snowman", 9); atLeast("sheep", 8); atLeast("bauble", 8); atLeast("fir", 40, 0.9f, lawn); houses(4, "chalet", 1f, 0.94f, 2)
    }
}

// ---------------------------------------------------------------------------- 3. La fête foraine, la nuit
internal class FairTown(seed: Int) : BallTown(
    "fair", 2, "wheel", BallFinale.FIREWORKS, 58f, 9.0f, 0.050f,
    BallMood(
        dir(-0.40f, 0.72f, 0.55f), 0xA9B8FF, 1.15f, 0x6E6CD8, 0.80f, 0x8A5AA0, 0x1B1C58, 0x7A4AA8, 0xD9C8FF,
        0x3E8A6A, 0x2F7560, 0xC98BA0, 0xA86E92, 0x5C5078, 0xFFE3A0, 0xF3C9D8, 0xE9B96A, 0xD79C58, 1.15f, 1f, 0f, 0x2E6E66, 0x7A5CFF, 0x35D6E8
    ), listOf("popcorn", "gift", "balloons", "clown", "car", "tent", "wheel"), seed
) {
    private val ring = g(49.4f, 51f); private val a = PI_F / 2f + g(-0.95f, 0.95f)
    /** Les places de la fête (x, z, rayon) : le manège, la grande roue, puis les autres tout autour ; les pistes rondes sont à part. */
    private val hub = floatArrayOf(g(-4f, 4f), g(-2f, 6f), g(9.5f, 11f)); private val wheel: FloatArray; private val sides = ArrayList<FloatArray>(); private val rinks = ArrayList<FloatArray>()
    init {
        startAt(a, g(37.5f, 39.5f)); home = 10f; showX = cos(a) * 24f; showZ = sin(a) * 24f; val w = a + PI_F + g(-0.55f, 0.55f); val far = g(24f, 30f); wheel = floatArrayOf(cos(w) * far, sin(w) * far, 9f)
        val n = gi(5, 6); val from = g(0f, 0.5f)
        for (i in 0 until n) { val b = a + 0.72f + from * 0.3f + (TWO_PI - 1.44f) * i / (n - 1f) + g(-0.06f, 0.06f); val r = g(29f, 34f); val p = floatArrayOf(cos(b) * r, sin(b) * r, g(6.6f, 7.8f)); if (sqrt((p[0] - wheel[0]) * (p[0] - wheel[0]) + (p[1] - wheel[1]) * (p[1] - wheel[1])) > 15.5f) (if (rinks.size < 2 && (i + seed) % 2 == 0) rinks else sides).add(p) }
    }
    override fun road(x: Float, z: Float) = abs(sqrt(x * x + z * z) - ring) - 2f
    override fun walk(x: Float, z: Float): Float {
        val c = cos(a); val e = sin(a); var p = max(disc(x, z, startX, startZ, 7f), max(disc(x, z, hub[0], hub[1], hub[2]), disc(x, z, wheel[0], wheel[1], wheel[2])))
        p = max(p, strip(x, z, c * (ring - 2.2f), e * (ring - 2.2f), startX, startZ, 2.6f)); p = max(p, max(strip(x, z, startX, startZ, hub[0], hub[1], 3f), strip(x, z, hub[0], hub[1], wheel[0], wheel[1], 2.8f)))
        for (s in sides) p = max(p, max(disc(x, z, s[0], s[1], s[2]), strip(x, z, hub[0], hub[1], s[0], s[1], 1.9f))); for (s in rinks) p = max(p, strip(x, z, hub[0], hub[1], s[0], s[1], 1.6f)); return p
    }
    override fun pave(x: Float, z: Float) = walk(x, z)
    override fun spot(x: Float, z: Float): Float { var p = -4f; for (s in rinks) p = max(p, disc(x, z, s[0], s[1], s[2])); return p }

    override fun Placer.fill() {
        val any = { x: Float, z: Float -> road(x, z) > 0.5f }; val lawn: Ground = { x, z -> road(x, z) > 1.2f && pave(x, z) < -0.4f && spot(x, z) < -0.3f }
        lane(ring); lap("train", ring, 1.4f, 3.8f); for (i in 1..4) lap("truck", ring, 1.4f - i * 7.2f / ring, 3.8f, intArrayOf(0xF23D3D, 0xFFD52E, 0x2F9BFF, 0x3CC46A)[i - 1]); lap("train", ring, 4.5f, 3.8f); for (i in 1..3) lap("bus", ring, 4.5f - i * 7.4f / ring, 3.8f)
        // la grande roue regarde le départ ; le manège au milieu
        force("wheel", wheel[0], wheel[1], atan2(startX - wheel[0], startZ - wheel[1])); put("carousel", hub[0], hub[1], 0f, ok = any)
        // sur chaque place, un chapiteau ou un manège ; sur les pistes, les autos tamponneuses
        val tops = listOf("bigtop", "bigtop", "carousel", "bigtop", "carousel", "bigtop"); for ((i, s) in sides.withIndex()) put(tops[i], s[0], s[1], atan2(hub[0] - s[0], hub[1] - s[1]), if (i == 0) 0.96f else 0.88f, ok = any)
        for ((i, s) in rinks.withIndex()) { if (i == 1) put("carousel", s[0], s[1], 0f, 0.8f, ok = any); sow(if (i == 1) 7 else 11, "car", s[0], s[1], if (i == 1) 4.4f else 0f, s[2] - 1.6f, 0.15f, 0.76f, 0.84f) { x, z -> spot(x, z) > 0.2f } }
        rare(2, "church chalet windmill", 18f, 40f); rare(1, "helicopter rocket fir", 13f, 28f)
        // les baraques bordent la grande allée
        val dx = hub[0] - startX; val dz = hub[1] - startZ; val l = sqrt(dx * dx + dz * dz); val ux = dx / l; val uz = dz / l; val pair = listOf("stand" to 1f, "tent" to 0.72f).shuffled(rnd)
        for (i in 0..7) for (s in intArrayOf(-1, 1)) { val d = 7.6f + i * 4.3f; val (id, k) = pair[(i + (if (s > 0) 1 else 0)) % 2]; if (d < l - hub[2]) put(id, startX + ux * d - uz * s * 5.2f, startZ + uz * d + ux * s * 5.2f, atan2(uz * s, -ux * s), k, ok = any) }
        for (i in 0..5) for (s in intArrayOf(-1, 1)) { val d = 5f + i * 5f; if (d < l - hub[2] + 2f) put("lamp", startX + ux * d - uz * s * 3.4f, startZ + uz * d + ux * s * 3.4f, ok = any) }
        ring("lamp", hub[0], hub[1], hub[2] - 1.2f, 8); ring("lamp", wheel[0], wheel[1], wheel[2] - 0.8f, 6); for (s in sides) ring("lamp", s[0], s[1], s[2] - 0.4f, 4, ok = any)
        flock("clown", 7, wheel[0] + (hub[0] - wheel[0]) * 0.32f, wheel[1] + (hub[1] - wheel[1]) * 0.32f, 2.6f, ok = any); ring("balloons bench", hub[0], hub[1], hub[2] - 3f, 9, 1, ok = any)
        // les tentes en cercle, tout près de la ronde du train
        val t0 = f(); val nt = n(12, 15); for (i in 0 until nt) { val b = (i + t0) * TWO_PI / nt; val r = ring - 6.4f + f(-1.2f, 0.4f); if (turn(b, a) > 0.3f) put("tent", cos(b) * r, sin(b) * r, atan2(-cos(b), -sin(b)), f(0.95f, 1.12f), 0.3f, ok = lawn) }
        val z = zones(13, 2.8f, 7.2f)
        val always = listOf<(Zone) -> Unit>({ parking(it, "car", "firetruck bus") }, { meadow(it, "horse", 9, "roundtree") }, { party(it) }, { parking(it, "car car police", "ambulance truck") }, { flock("clown", 7, it.x, it.z, it.r * 0.6f); ring("balloons", it.x, it.z, it.r * 0.8f, 6) })
        val some = listOf<(Zone) -> Unit>(
            { meadow(it, "pig", 9, "roundtree") }, { market(it, "popcorn gift teddy") }, { camp(it) }, { concert(it, "clown") }, { playground(it) }, { depot(it, "truck firetruck") }, { wood(it, "roundtree tree", "lantern hedgehog") },
            { ring("tent", it.x, it.z, it.r * 0.72f, if (it.r > 5.6f) 5 else 3, 1, 0.85f); flock("firefighter", 6, it.x, it.z, 1.8f) }, { rows("football cone", it, max(4, (it.r * 1.4f).toInt()), 3, 0.95f, 1.1f); ring("bench", it.x, it.z, it.r * 0.8f, 3, 1) }
        ).shuffled(rnd)
        val order = always.shuffled(rnd).zip(some).flatMap { listOf(it.first, it.second) } + some.drop(5); for ((i, q) in z.withIndex()) order[i % order.size](q)
        garden("candy marble star die button star", 120, "popcorn icecream duckling block cup heart cherry strawberry pencil apple", 56, "drum guitar xylophone football teddy gift lantern cone cat", 44, "gift teddy lantern football dog rabbit drum balloons", 9, ok = any)
        rare(0, "piano penguin reindeer", 9f, 17f, ok = land)
        sow(34, "roundtree tree", 0f, 0f, 12f, 57f, 0.15f, 0.75f, 1.05f, lawn); sow(46, "barrel crate bench drum bicycle motorbike hydrant bush balloons", 0f, 0f, 9f, 56f, 0.2f)
        sow(130, "gift lantern football teddy dog cone cat drum", 0f, 0f, 9f, 56f, 0.2f, 1f, 1.3f)
        atLeast("popcorn", 9); atLeast("clown", 13); atLeast("balloons", 14); atLeast("car", 16, 0.95f, lawn); atLeast("tent", 14, 1f, lawn); atLeast("horse", 6); atLeast("pig", 5)
        for (t in 0 until 40) if (count("bigtop") < 3) { val b = f() * TWO_PI; val r = f(18f, 42f); put("bigtop", cos(b) * r, sin(b) * r, 0f, 0.82f, 0.4f, ok = plot) }
    }
}

internal fun dir(x: Float, y: Float, z: Float): FloatArray { val l = sqrt(x * x + y * y + z * z); return floatArrayOf(x / l, y / l, z / l) }
