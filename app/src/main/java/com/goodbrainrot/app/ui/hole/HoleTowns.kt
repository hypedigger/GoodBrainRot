package com.goodbrainrot.app.ui.hole

import com.goodbrainrot.app.ui.ball.BallMood
import com.goodbrainrot.app.ui.ball.BallObjects
import com.goodbrainrot.app.ui.ball.Ground
import com.goodbrainrot.app.ui.ball.PI_F
import com.goodbrainrot.app.ui.ball.Placer
import com.goodbrainrot.app.ui.ball.TWO_PI
import com.goodbrainrot.app.ui.ball.ToyPlan
import com.goodbrainrot.app.ui.ball.Zone
import com.goodbrainrot.app.ui.ball.dir
import com.goodbrainrot.app.ui.ball.hillHeight
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// « Le trou gourmand » — les trois lieux : un bourg au pied de son château, une plage et son phare, une ferme et son moulin.
// Le nord (-z) est en haut de l'image et n'en bouge jamais. Autour du départ, le plus petit ; au loin, le monument.
// Rues, champs et quartiers changent à chaque partie (voir ToyGen).
// ===========================================================================

/**
 * [stepIds] : l'échelle des tailles, du premier palier au monument. [radii] : rayon du trou à chaque palier ; au palier i + 1,
 * il avale l'objet i de l'échelle. Dans [BallMood], ball0 est la pierre du bord et ball1 la quatrième matière du sol.
 * [ground] : cette matière (0 : massif de terre, 1 : mer, 2 : labour).
 */
internal abstract class HoleTown(val id: String, val index: Int, radius: Float, mood: BallMood, val ground: Int, val radii: FloatArray, stepIds: List<String>, seed: Int) : ToyPlan(radius, mood, seed, HoleKinds) {
    /** Les petits jardins des rivaux (x, z) : loin du départ et les uns des autres, avec de quoi grandir comme l'enfant chez lui. */
    val nests = ArrayList<FloatArray>()
    protected fun Placer.nests(tiny: String, small: String, medium: String, ok: Ground) {
        nests.clear(); val probe = book["apple"]
        for (n in 0 until 3) {
            var best = 0; var bx = 0f; var bz = 0f
            for (t in 0 until 320) {
                val a = f() * TWO_PI; val d = (radius - 5f) * sqrt(f()); val x = cos(a) * d; val z = sin(a) * d; val off = sqrt((x - startX) * (x - startX) + (z - startZ) * (z - startZ))
                if (off < HoleRivals.AWAY + 2f || off > HoleRivals.FAR - 2f || nests.any { (it[0] - x) * (it[0] - x) + (it[1] - z) * (it[1] - z) < (HoleRivals.SPREAD + 3f) * (HoleRivals.SPREAD + 3f) } || !ok(x, z) || !free(probe, x, z, 0f, 1f, 0.5f)) continue
                var room = 0; for (r in 1..3) for (k in 0 until 10) { val b = k * TWO_PI / 10f; val px = x + cos(b) * r * 1.1f; val pz = z + sin(b) * r * 1.1f; if (ok(px, pz) && free(probe, px, pz, 0f, 1f, 0.15f)) room++ }
                if (room > best) { best = room; bx = x; bz = z }
            }
            if (best == 0) continue
            nests.add(floatArrayOf(bx, bz)); sow(16, some(tiny, 2), bx, bz, 0.55f, 2.2f, 0.05f, ok = ok); sow(12, some(small, 3), bx, bz, 0.9f, 3.4f, 0.06f, ok = ok); sow(6, some(medium, 2), bx, bz, 1.8f, 4.4f, 0.08f, ok = ok)
        }
    }
    val steps: IntArray = stepIds.map { HoleKinds[it].index }.toIntArray()
    private val at = FloatArray(2)
    /** Garde le trou de rayon [r] dans le lieu ; le résultat sert jusqu'au prochain appel. */
    open fun keep(x: Float, z: Float, r: Float): FloatArray {
        val d = sqrt(x * x + z * z); val lim = radius - r * 0.75f; val k = if (d > lim) lim / d else 1f; at[0] = x * k; at[1] = z * k; return at
    }
    protected fun rect(x: Float, z: Float, x0: Float, z0: Float, x1: Float, z1: Float) = min(min(x - x0, x1 - x), min(z - z0, z1 - z))

    companion object {
        const val COUNT = 3
        fun of(i: Int, seed: Int = 1): HoleTown { HoleKinds.build(); return when (i) { 0 -> CastleTown(seed); 1 -> BeachTown(seed); else -> FarmTown(seed) } }
    }
}

// ---------------------------------------------------------------------------- 1. Le bourg du château, en fin d'après-midi
internal class CastleTown(seed: Int) : HoleTown(
    "castle", 0, 45f,
    BallMood(
        dir(-0.62f, 0.66f, 0.42f), 0xFFE3B4, 2.35f, 0xA9C4F2, 0.80f, 0xC79E72, 0x6FA9E2, 0xF6E6CC, 0xFFE2A6,
        0x8CB65A, 0x6F9F4A, 0xD9BE98, 0xC7A67F, 0xA89A8C, 0xD9CDBB, 0xEFE3CE, 0xE6CF9C, 0xD6B87E, 1.0f, 0f, 0f, 0x86AE58, 0xD8CBB6, 0x8A6244
    ), 0, floatArrayOf(0.24f, 0.39f, 0.60f, 0.95f, 1.68f, 2.5f, 4.7f, 6.7f), listOf("cat", "sheep", "horse", "car", "fountain", "shop", "castle"), seed
) {
    private val ring = g(23.8f, 26f); private val a = PI_F / 2f + g(-0.85f, 0.85f)
    /** Les routes qui sortent du bourg. */
    private val spokes: FloatArray
    private val castleX: Float; private val castleZ: Float; private val marketX: Float; private val marketZ: Float
    /** Les massifs de fleurs : x, z, demi-côtés (le second à 0 : un rond). */
    private val beds = ArrayList<FloatArray>()
    init {
        startAt(a, ring + g(8f, 9.4f)); home = 7.6f; showX = cos(a) * 14f; showZ = sin(a) * 14f
        castleX = -cos(a) * g(7.4f, 9.4f) + g(-1.5f, 1.5f); castleZ = -sin(a) * 9f + g(-1f, 1f); val m = a + g(-0.35f, 0.35f); marketX = cos(m) * 12f; marketZ = sin(m) * 12f
        val n = gi(2, 4); spokes = FloatArray(n) { a + 0.95f + (TWO_PI - 1.9f) * (it + 0.5f + g(-0.25f, 0.25f)) / n }
        val b0 = g(0f, TWO_PI); for (i in 0 until 3) { val b = b0 + i * TWO_PI / 3 + g(-0.3f, 0.3f); val d = g(6.4f, 7.6f); val x = startX + cos(b) * d; val z = startZ + sin(b) * d; val bed = if (i == 2) floatArrayOf(x, z, g(1.3f, 1.7f), 0f) else floatArrayOf(x, z, g(1.7f, 2.3f), g(1.0f, 1.4f)); if (road(x, z) > 3.4f && sqrt(x * x + z * z) < 42f && turn(b, a + PI_F) > 0.5f) beds.add(bed) }
    }
    override fun road(x: Float, z: Float): Float {
        val r = sqrt(x * x + z * z); var d = abs(r - ring) - 2.7f
        for (s in spokes) { val c = cos(s); val e = sin(s); if (x * c + z * e > 0f) d = min(d, max(abs(z * c - x * e) - 2.1f, ring - r)) }
        return d
    }
    override fun walk(x: Float, z: Float): Float {
        val c = cos(a); val e = sin(a); var p = max(disc(x, z, castleX, castleZ, 10.6f), disc(x, z, marketX, marketZ, 7.6f)); p = max(p, strip(x, z, castleX, castleZ, marketX, marketZ, 1.9f)); p = max(p, strip(x, z, marketX, marketZ, c * (ring - 2f), e * (ring - 2f), 1.5f))
        p = max(p, strip(x, z, c * (ring + 2f), e * (ring + 2f), startX, startZ, 1.2f)); return max(p, disc(x, z, startX, startZ, 3.4f))
    }
    override fun pave(x: Float, z: Float) = max(1.2f - road(x, z), walk(x, z))
    override fun spot(x: Float, z: Float) = -4f
    override fun soil(x: Float, z: Float): Float { var p = -4f; for (b in beds) p = max(p, if (b[3] == 0f) disc(x, z, b[0], b[1], b[2]) else rect(x, z, b[0] - b[2], b[1] - b[3], b[0] + b[2], b[1] + b[3])); return p }

    override fun Placer.fill() {
        lane(ring); for ((i, k) in "car truck car bus car police car car firetruck".split(' ').shuffled(rnd).withIndex()) lap(k, ring, i * TWO_PI / 9, 3f)
        force("castle", castleX, castleZ, 0f)
        // la place du marché
        put("fountain", marketX, marketZ, 0f); val turned = f() * TWO_PI
        when (n(0, 2)) { 0 -> ring("stand", marketX, marketZ, 5.5f, 8, -1, 0.95f, turned); 1 -> { ring("stand", marketX, marketZ, 5.4f, 5, 1, 0.95f, turned); ring("bench", marketX, marketZ, 3.4f, 5, -1) }; else -> { ring("stand bench", marketX, marketZ, 5.2f, 10, 1, 0.95f, turned); ring("lantern", marketX, marketZ, 3.2f, 8) } }
        rare(2, "carousel windmill bigtop", 14f, 34f, 0.9f); rare(1, "helicopter rocket fir", 9f, 22f)
        for (i in 0 until 2) { val b = a + PI_F + (if (i == 0) 0.6f else -0.6f) + f(-0.2f, 0.2f); put("tent", castleX + cos(b) * 9.4f, castleZ + sin(b) * 9.4f, 0f, 0.8f, 0.3f) }
        houses(3, "church", 1.1f, 0.72f, 1); houses(5, "shop", 1.0f, 0.93f, 2); houses(28, "shop bighouse house shop", 1.0f, 0.93f, 5)      // (cinq boutiques d'abord : il en faut toujours)
        for (i in 0 until 2) { val b = f() * TWO_PI; put("fountain", castleX + cos(b) * 12.8f, castleZ + sin(b) * 12.8f, 0f, 0.85f, 0.3f) }
        val clear: Ground = { x, z -> lawn(x, z) && soil(x, z) < -1.6f }; atLeast("fountain", 4, 0.85f, clear)      // (tôt, tant qu'il y a la place)
        // les fleurs du départ, en rangs dans leur terre
        val earth: Ground = { x, z -> soil(x, z) > 0.12f }; val kinds = "tulip daisy sunflower".split(' ').shuffled(rnd)
        for ((i, b) in beds.withIndex()) if (b[3] == 0f) { for (j in 0..1) ring(kinds[i % 3], b[0], b[1], 0.45f + 0.62f * j, 4 + 5 * j, ok = earth) } else for (j in 0..2) for (k in 0..3) put(kinds[i % 3], b[0] + (k - 1.5f) * b[2] * 0.52f, b[1] + (j - 1) * b[3] * 0.62f, 0f, ok = earth)
        val z = zones(12, 2.6f, 6.4f); val always = listOf<(Zone) -> Unit>({ meadow(it, "horse", 8, "roundtree") }, { meadow(it, "sheep", 11, "roundtree tree") }, { meadow(it, "cow", 8, "tree") }, { meadow(it, "horse", 6, "tree") }, { meadow(it, pick("goat pig"), 9, "roundtree") })
        val some = listOf<(Zone) -> Unit>({ parking(it, "car car police", "truck bus") }, { market(it, "watermelon flowerpot crate") }, { orchard(it, "roundtree", "apple") }, { wood(it, "tree fir roundtree", "mushroom hedgehog") }, { flowers(it, "tulip daisy sunflower") }, { camp(it, 0.78f) }, { concert(it, "clown firefighter") }, { depot(it, "truck firetruck") }, { playground(it) }, { party(it) }).shuffled(rnd)
        val order = always.shuffled(rnd).zip(some).flatMap { listOf(it.first, it.second) } + some.drop(5); for ((i, q) in z.withIndex()) order[i % order.size](q)
        ring("bench", startX, startZ, 4.3f, 5, 1); sow(8, "roundtree", startX, startZ, 6.4f, 13f, 0.1f, 0.6f, 0.8f, lawn)
        garden("marble button candy ladybug die star", 72, "apple block duckling cup strawberry mushroom snail butterfly cherry mouse pencil heart", 60, "football gift drum flowerpot hedgehog teddy lantern book xylophone watermelon", 46, "cat hen dog rabbit barrel lantern drum cone teddy", 9, 0.78f)
        rare(0, "piano balloons penguin", 7f, 13f, ok = land); nests("marble button candy ladybug star", "apple block duckling cup strawberry mushroom snail cherry", "football gift drum flowerpot hedgehog teddy", land)
        along("lamp", 18, 0.8f, 6f, 0.8f); sow(28, "roundtree tree roundtree fir", 0f, 0f, 12f, 44f, 0.05f, 0.8f, 1.1f, lawn); sow(12, "car motorbike car police", 0f, 0f, 9f, 43f, 0.2f)
        sow(66, "barrel crate bench bush barrel crate mailbox hydrant bicycle clown firefighter bush", 0f, 0f, 8f, 43f, 0.15f); sow(100, "football hen cat flowerpot dog lantern cone gift", 0f, 0f, 8f, 43f, 0.15f, 1f, 1.35f)
        atLeast("fountain", 4, 0.85f, lawn); atLeast("cat", 8); atLeast("sheep", 10); atLeast("horse", 8); atLeast("barrel", 12); atLeast("apple", 8); atLeast("roundtree", 14, 0.9f, lawn); houses(4, "shop", 0.9f, 0.92f, 2); sow(40, "apple flowerpot duckling lantern hen cup", 0f, 0f, 8f, 43f, 0.08f, 1f, 1.3f)
    }
}

// ---------------------------------------------------------------------------- 2. La plage du phare, en plein été
internal class BeachTown(seed: Int) : HoleTown(
    "beach", 1, 45f,
    BallMood(
        dir(0.52f, 0.74f, 0.40f), 0xFFF0D0, 2.4f, 0xA6D6F4, 0.84f, 0xE0C49A, 0x57B0E6, 0xDDF1F4, 0xFFF3CC,
        0x9CC06A, 0x7FAE55, 0xE9D3B4, 0xD8BC98, 0x9AA0A6, 0xF4EBD8, 0xF6ECDC, 0xE6CB98, 0xD6B67C, 0.93f, 0f, 0f, 0x8FB960, 0xC9B596, 0x2F9EAE
    ), 1, floatArrayOf(0.24f, 0.36f, 0.60f, 0.95f, 1.76f, 2.6f, 4.7f, 5.7f), listOf("bucket", "sandcastle", "bicycle", "parasol", "bus", "shop", "lighthouse"), seed
) {
    /** De quel côté est le phare, où est le rond-point, comment ondule le rivage. */
    private val hand = side(); private val ring = g(10.4f, 12f); override val lapX = g(3f, 13f) * -hand * side(); override val lapZ = 14f + ring
    private val s0 = g(-18.4f, -16.2f); private val s1 = g(1.2f, 2.4f); private val s2 = g(0.085f, 0.12f); private val s3 = g(0f, TWO_PI); private val s4 = g(0f, TWO_PI); private val lightX = hand * g(22f, 28f); private val lightZ: Float
    init { startX = -hand * g(-3f, 13f); startZ = g(-6f, -4.6f); home = 7f; showX = startX * 0.5f; showZ = -3f; lightZ = shore(lightX) + 7.2f }
    private fun shore(x: Float) = s0 + s1 * sin(x * s2 + s3) + 0.8f * sin(x * 0.27f + s4)
    private fun dune(x: Float) = 3.4f + 0.7f * sin(x * 0.16f + s4)
    override fun road(x: Float, z: Float): Float = min(abs(z - 11.4f) - 2.6f, abs(sqrt((x - lapX) * (x - lapX) + (z - lapZ) * (z - lapZ)) - ring) - 2.4f)
    override fun walk(x: Float, z: Float) = max(rect(x, z, -80f, 4.6f, 80f, 8.0f), disc(x, z, lapX, lapZ, ring - 5.4f))
    override fun pave(x: Float, z: Float): Float = max(walk(x, z), 1.2f - road(x, z))
    override fun spot(x: Float, z: Float): Float = min(dune(x) - z, z - shore(x) + 6f)
    override fun soil(x: Float, z: Float): Float = shore(x) - z
    override fun height(x: Float, z: Float): Float { val k = ((z + 6f) / 26f).coerceIn(0f, 1f); return if (k <= 0f) 0f else hillHeight(radius, x, z) * k * k * (3f - 2f * k) }
    override fun wild(x: Float, z: Float) = z > 4f && (z > 15f || x * x + z * z < radius * radius)
    private val at = FloatArray(2)
    override fun keep(x: Float, z: Float, r: Float): FloatArray {
        val p = super.keep(x, z, r); at[0] = p[0]; at[1] = max(p[1], shore(p[0]) + min(0.75f * r + 0.5f, 3.4f)); return at
    }
    /** Sur le sable sec ; dans le bourg, derrière la route. */
    private fun sand(x: Float, z: Float) = z > shore(x) + 1.1f && z < dune(x) - 0.4f
    override fun land(x: Float, z: Float) = road(x, z) > 0.35f && z > 13f
    override fun plot(x: Float, z: Float) = road(x, z) > 0.7f && walk(x, z) < -0.2f && z > 13f
    override fun lawn(x: Float, z: Float) = road(x, z) > 1.6f && pave(x, z) < -0.2f && z > 13f

    override fun Placer.fill() {
        val sand: Ground = this@BeachTown::sand; val dry: Ground = { x, z -> sand(x, z) && !near(x, z) }; val open: Ground = { x, z -> road(x, z) > 0.35f && z > 4.2f }
        lane(ring); for ((i, k) in "car bus car ambulance".split(' ').shuffled(rnd).withIndex()) lap(k, ring, i * TWO_PI / 4, 2.6f)
        force("lighthouse", lightX, lightZ, 0.5f, 1.45f)
        // au large, des bateaux, jamais à portée ; quelques-uns tirés sur le sable
        val sea = ArrayList<FloatArray>(); for (t in 0 until 90) { if (sea.size >= 6) break; val x = f(-40f, 40f); val z = f(-43f, -22f); if (z < shore(x) - 5.4f && x * x + z * z < 46f * 46f && sea.none { (it[0] - x) * (it[0] - x) + (it[1] - z) * (it[1] - z) < 64f }) { sea.add(floatArrayOf(x, z)); val i = force("boat", x, z, s = 1.15f); o.state[i] = BallObjects.DECO; o.y[i] = -0.18f } }
        rare(2, "carousel bigtop windmill", 14f, 38f, 0.86f); rare(1, "helicopter rocket tent", 9f, 24f, ok = dry)
        val bx = -hand * f(18f, 32f); for (i in 0 until n(3, 4)) { val x = bx + (i - 1) * 3.4f; put("boat", x, shore(x) + 3.1f + 0.3f * f(), f(0.3f, 0.9f), 0.95f, ok = sand) }
        // les magasins le long de la route, puis le bourg autour de la place
        for (t in 0 until 80) if (count("shop") < 5) street(listOf("shop"), f(-38f, 38f), f(17f, 30f), 2, 1.0f, 0.9f, 0.93f)
        for (t in 0 until 8) street(listOf(pick("shop bighouse"), pick("shop house")), f(-38f, 38f), 19f, n(2, 5), 1.0f, f(0.9f, 1.8f), 0.93f); houses(24, "shop house shop bighouse", 1.0f, 0.92f)
        put("fountain", lapX, lapZ, 0f, 1.1f, ok = open); ring("bench", lapX, lapZ, 4.2f, 6, 1, ok = open)
        for ((i, k) in "car bus car truck motorbike bus car police bus car".split(' ').shuffled(rnd).withIndex()) { val x = -38f + i * 8.4f + f(-1f, 1f); put(k, x, 11.4f + (if (i % 2 == 0) -1.25f else 1.25f), if (i % 2 == 0) PI_F / 2f else -PI_F / 2f, ok = { _, _ -> true }) }
        // la promenade : palmiers, glaciers, bancs, vélos
        val slide = f(-2f, 2f); for (i in -6..6) { val x = i * 6.4f + slide; put("palm", x + 1f, 4.5f + 0.3f * (i and 1), i * 1.3f, 0.92f, ok = open); if (f() < 0.5f) put("stand", x - 2.2f, 7f, PI_F, 0.95f, ok = open) else put("bench", x - 2.2f, 7.3f, PI_F, ok = open); if (f() < 0.75f) line("bicycle", x + 3.0f, 6.6f, 0f, 1.0f, n(1, 3), 1f, 0.3f, open) }
        // la plage : parasols en rangs ou à deux, châteaux de sable, jeux
        val sandy = zones(9, 2.4f, 6f) { x, z -> min(z - shore(x) - 1.3f, dune(x) - z - 0.5f) }
        val beach = listOf<(Zone) -> Unit>(
            { val c = max(2, (it.r * 1.5f / 2.7f).toInt()); rows("parasol", it, c, 2, 2.8f, 3.4f, s = 0.92f, ok = sand); rows("deckchair", it, c, 2, 2.8f, 3.4f, s = 0.95f, v0 = 1.5f, ok = sand) },
            { flock("sandcastle", n(6, 8), it.x, it.z, it.r * 0.7f, ok = sand); flock("bucket", 7, it.x, it.z, it.r * 0.9f, ok = sand) },
            { line("cone", it.px(-it.r * 0.7f, 0f), it.pz(-it.r * 0.7f, 0f), -it.yaw, it.r * 1.4f / 7f, 8, ok = sand); flock("football", 8, it.x, it.z, it.r * 0.8f, ok = sand); put("bench", it.px(0f, it.r * 0.8f), it.pz(0f, it.r * 0.8f), it.yaw + PI_F, ok = sand) },
            { for (i in 0 until 5) { val b = f() * TWO_PI; val d = it.r * 0.8f * f(); val x = it.x + cos(b) * d; val z = it.z + sin(b) * d; if (put("parasol", x, z, s = 0.95f, ok = sand) >= 0) { put("deckchair", x + 1.55f, z + 0.5f, f(-0.4f, 0.4f), 0.95f, ok = sand); put(pick("bucket icecream watermelon"), x + 0.4f, z + 1.7f, ok = sand) } } },
            { ring("palm", it.x, it.z, it.r * 0.6f, 4, s = 0.85f, ok = sand); ring("deckchair", it.x, it.z, it.r * 0.95f, 6, 1, ok = sand); flock("watermelon", 5, it.x, it.z, 1.4f, ok = sand) },
            { flock("penguin", 9, it.x, it.z, it.r * 0.7f, ok = sand) }, { ring("sandcastle", it.x, it.z, it.r * 0.6f, 6, s = 1.05f, ok = sand); put("parasol", it.x, it.z, ok = sand) }
        ).shuffled(rnd); for ((i, q) in sandy.withIndex()) beach[i % beach.size](q)
        // le bourg
        val z = zones(7, 2.5f, 5.6f) { x, z -> min(min(road(x, z) - 1.5f, -walk(x, z)), z - 14f) }
        val some = listOf<(Zone) -> Unit>({ parking(it, "car motorbike car", "bus truck") }, { market(it, "watermelon icecream flowerpot") }, { playground(it) }, { flowers(it, "tulip daisy sunflower") }, { wood(it, "roundtree palm tree", "mushroom hedgehog") }, { depot(it, "truck") }, { concert(it, "clown") }, { party(it) }, { camp(it, 0.75f) }).shuffled(rnd); for ((i, q) in z.withIndex()) some[i % some.size](q)
        sow(9, "palm", 0f, 0f, 8f, 40f, 0.3f, 0.7f, 0.95f, dry); sow(18, "parasol", startX, startZ, 5f, 34f, 0.1f, 0.85f, 1f, sand); sow(26, "deckchair", startX, startZ, 4f, 32f, 0.1f, 0.9f, 1.05f, sand); sow(18, "sandcastle", startX, startZ, 3f, 26f, 0.1f, 0.86f, 1.15f, sand)
        garden("shell star marble candy button star", 72, "shell duckling icecream cup block butterfly cherry strawberry snail", 62, "bucket football watermelon gift guitar cone lantern drum", 44, "bucket football duckling dog teddy penguin drum watermelon sandcastle", 9, 0.78f, sand)
        rare(0, "piano balloons", 7f, 14f, ok = sand); nests("shell star marble candy button", "shell duckling icecream cup block cherry snail", "bucket football watermelon gift drum", land)
        sow(16, "motorbike bicycle barrel crate bicycle", startX, startZ, 8f, 38f, 0.2f, ok = sand); sow(16, "roundtree tree palm", 0f, 26f, 5f, 24f, 0.1f, 0.8f, 1.05f, lawn); sow(60, "barrel crate mailbox hydrant bush bicycle motorbike flowerpot clown dog", 0f, 24f, 4f, 24f, 0.2f)
        sow(70, "bucket football watermelon penguin teddy dog cone", 0f, -4f, 8f, 40f, 0.12f, 1f, 1.35f, sand); sow(40, "shell duckling shell icecream star shell cup", 0f, -4f, 8f, 41f, 0.1f, 1.1f, 1.8f, sand); sow(50, "flowerpot football dog cat cone gift", 0f, 24f, 4f, 24f, 0.15f, 1f, 1.35f)
        for ((id, c) in listOf("bucket" to 16, "sandcastle" to 22, "parasol" to 22, "deckchair" to 22)) atLeast(id, c, 1f, sand); atLeast("bicycle", 12, 1f, open)
        for (t in 0 until 30) if (count("bus") < 4) put("bus", f(-38f, 38f), 11.4f + 1.25f * (if (t % 2 == 0) 1 else -1), if (t % 2 == 0) -PI_F / 2f else PI_F / 2f, ok = { _, _ -> true }); houses(3, "shop", 0.9f, 0.9f, 2)
    }
}

// ---------------------------------------------------------------------------- 3. La ferme du moulin, un matin d'automne
internal class FarmTown(seed: Int) : HoleTown(
    "farm", 2, 45f,
    BallMood(
        dir(-0.50f, 0.60f, 0.62f), 0xFFDDB0, 2.35f, 0xB4C8EE, 0.80f, 0xC4A070, 0x86B4DE, 0xF8E8D0, 0xFFE0A8,
        0xA8B85A, 0x8BA64A, 0xD0B48C, 0xBC9C74, 0xC09A6C, 0xCBA87A, 0xD9BC8E, 0xE8D49A, 0xD9BE78, 1.0f, 0f, 0f, 0xB2A650, 0xD2C3AA, 0x8E6040
    ), 2, floatArrayOf(0.24f, 0.37f, 0.58f, 0.95f, 1.55f, 2.4f, 5.0f, 6.3f), listOf("pumpkin", "pig", "cow", "tractor", "tree", "barn", "windmill"), seed
) {
    /** Les chemins : leurs coudes, d'ouest en est ; le moulin au bout de celui du nord. */
    private val way = FloatArray(4) { g(4.4f, 8.4f) }; private val millX = g(-13f, 13f); private val laneX = g(-3f, 3f); private val southX: Float
    /** Les champs (x0, z0, x1, z1) et ce qui y pousse : 0 maïs, 1 citrouilles, 2 foin, 3 pré ou verger. */
    private val fields: List<FloatArray>; private val crops: List<Int>
    init {
        startX = g(-4f, 4f); startZ = 15f; home = 7.4f; southX = startX; showX = startX + 5f; showZ = 5f; val m0 = min(millX, laneX); val m1 = max(millX, laneX)
        fields = listOf(floatArrayOf(-34f, -g(25f, 27f), m0 - g(6f, 9f), -g(4.6f, 7f)), floatArrayOf(m1 + g(7f, 9.5f), -g(24f, 27f), 34f, -g(4f, 6.5f)), floatArrayOf(-33f, 13.4f, startX - g(8.4f, 11f), g(27f, 30f)), floatArrayOf(startX + g(8.4f, 11f), 13.4f, 33f, g(26f, 30f)))
        crops = (0..3).map { it to g(0f, 1f) }.sortedBy { it.second }.map { it.first }
    }
    override fun road(x: Float, z: Float): Float {
        var d = -strip(x, z, -60f, way[0], -12f, way[1], 1.7f); d = min(d, -strip(x, z, -12f, way[1], 12f, way[2], 1.7f)); d = min(d, -strip(x, z, 12f, way[2], 60f, way[3], 1.7f)); val mid = way[1] + (way[2] - way[1]) * (laneX + 12f) / 24f
        d = min(d, -strip(x, z, laneX, mid, millX, -18f, 1.6f)); return min(d, max(-strip(x, z, southX, 6.5f, southX, 60f, 1.5f), 6.2f - sqrt((x - startX) * (x - startX) + (z - startZ) * (z - startZ))))
    }
    override fun walk(x: Float, z: Float): Float = max(disc(x, z, startX, startZ, 5.2f), disc(x, z, millX, -24f, 7f))
    override fun pave(x: Float, z: Float): Float = walk(x, z)
    private fun sown(x: Float, z: Float, hay: Boolean): Float { var p = -4f; for (i in 0..3) if (if (hay) crops[i] == 2 else crops[i] < 2) { val f = fields[i]; p = max(p, rect(x, z, f[0], f[1], f[2], f[3])) }; return p }
    override fun spot(x: Float, z: Float): Float = sown(x, z, true)
    override fun soil(x: Float, z: Float): Float = sown(x, z, false)
    override fun clear(x: Float, z: Float) = min(road(x, z) - 0.8f, min(-pave(x, z), min(-spot(x, z), -soil(x, z)))) - 0.3f
    override fun lawn(x: Float, z: Float) = road(x, z) > 1.7f && pave(x, z) < -0.4f && soil(x, z) < -1.2f && spot(x, z) < -0.8f

    override fun Placer.fill() {
        force("windmill", millX, -25f, 0f, 2.05f); rare(2, "carousel church bigtop", 14f, 36f, 0.86f); rare(1, "helicopter rocket bus", 9f, 24f)
        // les granges et les fermes au bord des chemins
        houses(5, "barn", 1.4f, 0.92f, 1); houses(9, "house bighouse chalet", 1.2f, 0.92f, 2); houses(1, "barn", 0.9f, 0.86f, 1)
        val dirt: Ground = { x, z -> soil(x, z) > 0.25f }; val hayfield: Ground = { x, z -> spot(x, z) > 0.2f }; val grass: Ground = { x, z -> road(x, z) > 0.4f && !near(x, z) }
        for (i in 0..3) {
            val b = fields[i]; val w = b[2] - b[0]; val h = b[3] - b[1]; val edge = if (i < 2) b[3] + 0.9f else b[1] - 0.9f; val skew = f(0f, 9f).toInt()
            when (crops[i]) {
                0 -> { put("tractor", b[0] + w * f(0.3f, 0.7f), b[1] + h * f(0.3f, 0.7f), f() * TWO_PI, ok = dirt); val c = (w / 1.5f).toInt(); val l = (h / 2.0f).toInt(); for (r in 0 until l) for (u in 0 until c) if (count("corn") < 135 && (u + r * 3 + skew) % 11 != 0) put("corn", b[0] + (u + 0.5f) * w / c + f(-0.1f, 0.1f), b[1] + (r + 0.5f) * h / l + f(-0.1f, 0.1f), s = f(0.95f, 1.25f), ok = dirt) }
                1 -> { put("tractor", b[0] + w * f(0.3f, 0.7f), b[1] + h * f(0.3f, 0.7f), f() * TWO_PI, ok = dirt); val c = (w / 1.95f).toInt(); val l = (h / 2.2f).toInt(); for (r in 0 until l) for (u in 0 until c) if ((u * 5 + r * 3 + skew) % 7 != 0) put("pumpkin", b[0] + (u + 0.5f) * w / c + f(-0.25f, 0.25f), b[1] + (r + 0.5f) * h / l + f(-0.15f, 0.15f), s = f(1f, 1.6f), ok = dirt) }
                2 -> { put("tractor", b[0] + w * f(0.3f, 0.7f), b[1] + h * f(0.3f, 0.7f), f() * TWO_PI, ok = hayfield); val c = (w / 3.8f).toInt(); val l = (h / 4.3f).toInt(); for (r in 0 until l) for (u in 0 until c) put("hay", b[0] + (u + 0.5f) * w / c + (r % 2) * 0.7f, b[1] + (r + 0.5f) * h / l, 0.2f * (u % 3) + (if ((r + skew) % 3 == 2) 1.4f else 0f), f(1f, 1.2f), ok = hayfield) }
                else -> { val q = Zone((b[0] + b[2]) / 2f, (b[1] + b[3]) / 2f, min(w, h) / 2f, 0f); if (f() < 0.5f) orchard(q, "roundtree", "apple") else wood(q, "tree roundtree", "mushroom apple"); flock("cow", 6, q.x + w * 0.36f, q.z, 3f); flock("horse", 5, q.x - w * 0.36f, q.z, 3f) }
            }
            // la barrière, du côté du chemin
            for (u in 0 until (w / 1.95f).toInt()) put("fence", b[0] + 1f + u * 1.95f, edge, 0f, ok = grass)
        }
        val z = zones(11, 2.5f, 6f)
        val always = listOf<(Zone) -> Unit>({ meadow(it, "cow", 9, "tree", "tractor") }, { meadow(it, "sheep", 11, "roundtree") }, { meadow(it, "pig", 9, "") }, { meadow(it, "cow", 7, "tree") }, { meadow(it, "horse", 8, "tree roundtree", "tractor") })
        val some = listOf<(Zone) -> Unit>({ orchard(it, "roundtree", "apple") }, { depot(it, "truck") }, { market(it, "pumpkin watermelon") }, { flowers(it, "sunflower tulip daisy") }, { wood(it, "tree roundtree", "mushroom hedgehog") }, { meadow(it, "goat", 8, "roundtree") }, { flock("hen", 12, it.x, it.z, it.r * 0.8f) }, { camp(it, 0.76f) }, { party(it) }).shuffled(rnd)
        val order = always.shuffled(rnd).zip(some).flatMap { listOf(it.first, it.second) } + some.drop(5); for ((i, q) in z.withIndex()) order[i % order.size](q)
        for (i in 0 until 5) { val x = f(-38f, 38f); val k = if (x < -12f) (x + 60f) / 48f else if (x < 12f) (x + 12f) / 24f else (x - 12f) / 48f; val j = if (x < -12f) 0 else if (x < 12f) 1 else 2; put(if (i % 2 == 0) "tractor" else "truck", x, way[j] + (way[j + 1] - way[j]) * k, (if (i % 2 == 0) 1 else -1) * PI_F / 2f, 1f, 0.2f, ok = { _, _ -> true }) }
        sow(6, "bush roundtree", startX, startZ, 6.4f, 10f, 0.1f, 0.6f, 0.75f, lawn)
        garden("ladybug marble button candy star", 72, "apple mushroom duckling snail strawberry mouse butterfly daisy cherry tulip", 60, "pumpkin hen flowerpot watermelon hedgehog lantern football rabbit", 40, "hen rabbit cat dog watermelon sunflower pumpkin lantern", 9, 0.78f)
        rare(0, "piano balloons clown", 7f, 13f, ok = land); nests("ladybug marble button candy star", "apple mushroom duckling snail strawberry mouse cherry", "pumpkin hen flowerpot hedgehog lantern football", land)
        sow(22, "tree roundtree tree", 0f, 0f, 9f, 44f, 0.1f, 0.8f, 1.12f, lawn); sow(28, "barrel crate bush barrel bicycle bench crate", 0f, 2f, 7f, 42f, 0.15f); sow(30, "hen pumpkin dog cat watermelon rabbit flowerpot", 0f, 0f, 9f, 42f, 0.15f, 1f, 1.35f)
        atLeast("pig", 10); atLeast("cow", 12); atLeast("tractor", 6); atLeast("tree", 14, 0.95f, lawn); atLeast("pumpkin", 14); atLeast("hay", 8, 1.05f, lawn)
    }
}
