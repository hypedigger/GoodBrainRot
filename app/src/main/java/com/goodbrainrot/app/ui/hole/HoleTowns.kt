package com.goodbrainrot.app.ui.hole

import com.goodbrainrot.app.ui.ball.BallMood
import com.goodbrainrot.app.ui.ball.BallObjects
import com.goodbrainrot.app.ui.ball.PI_F
import com.goodbrainrot.app.ui.ball.Placer
import com.goodbrainrot.app.ui.ball.TWO_PI
import com.goodbrainrot.app.ui.ball.ToyPlan
import com.goodbrainrot.app.ui.ball.dir
import com.goodbrainrot.app.ui.ball.hillHeight
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// « Le trou gourmand » — les trois lieux : un bourg au pied de son château, une plage et son phare, une ferme et son moulin.
// Le nord (-z) est en haut de l'image et n'en bouge jamais. Autour du départ, le plus petit ; au loin, le monument.
// ===========================================================================

/**
 * [stepIds] : l'échelle des tailles, du premier palier au monument. [radii] : rayon du trou à chaque palier ; au palier i + 1,
 * il avale l'objet i de l'échelle. Dans [BallMood], ball0 est la pierre du bord et ball1 la quatrième matière du sol.
 * [ground] : cette matière (0 : massif de terre, 1 : mer, 2 : labour).
 */
internal abstract class HoleTown(val id: String, val index: Int, radius: Float, mood: BallMood, val ground: Int, val radii: FloatArray, stepIds: List<String>) : ToyPlan(radius, mood, 4321 + index * 91, HoleKinds) {
    val steps: IntArray = stepIds.map { HoleKinds[it].index }.toIntArray()
    /** Centre de la ronde des voitures. */
    open val lapX = 0f; open val lapZ = 0f
    private val at = FloatArray(2)
    /** Garde le trou de rayon [r] dans le lieu ; le résultat sert jusqu'au prochain appel. */
    open fun keep(x: Float, z: Float, r: Float): FloatArray {
        val d = sqrt(x * x + z * z); val lim = radius - r * 0.75f; val k = if (d > lim) lim / d else 1f; at[0] = x * k; at[1] = z * k; return at
    }
    protected fun rect(x: Float, z: Float, x0: Float, z0: Float, x1: Float, z1: Float) = min(min(x - x0, x1 - x), min(z - z0, z1 - z))

    companion object {
        const val COUNT = 3
        fun of(i: Int): HoleTown { HoleKinds.build(); return when (i) { 0 -> CastleTown(); 1 -> BeachTown(); else -> FarmTown() } }
    }
}

private fun put2(p: Placer, id: String, x: Float, z: Float, yaw: Float, s: Float = 1f) { if (p.free(HoleKinds[id], x, z, s, 0.86f)) p.put(id, x, z, yaw, s) }

// ---------------------------------------------------------------------------- 1. Le bourg du château, en fin d'après-midi
internal class CastleTown : HoleTown(
    "castle", 0, 45f,
    BallMood(
        dir(-0.62f, 0.66f, 0.42f), 0xFFE3B4, 2.35f, 0xA9C4F2, 0.80f, 0xC79E72, 0x6FA9E2, 0xF6E6CC, 0xFFE2A6,
        0x8CB65A, 0x6F9F4A, 0xD9BE98, 0xC7A67F, 0xA89A8C, 0xD9CDBB, 0xEFE3CE, 0xE6CF9C, 0xD6B87E, 1.0f, 0f, 0f, 0x86AE58, 0xD8CBB6, 0x8A6244
    ), 0, floatArrayOf(0.24f, 0.39f, 0.60f, 0.95f, 1.68f, 2.5f, 4.7f, 6.7f), listOf("cat", "sheep", "horse", "car", "fountain", "shop", "castle")
) {
    init { startX = 0f; startZ = 33.6f; showX = 0f; showZ = 14f }
    private val ring = 25f
    override fun road(x: Float, z: Float): Float {
        val r = sqrt(x * x + z * z); var d = abs(r - ring) - 2.7f
        if (r > ring) d = min(d, abs(x * 0.94f + z * 0.34f) - 2.1f).let { if (z < 12f) it else d }
        return d
    }
    override fun pave(x: Float, z: Float): Float {
        var p = max(1.2f - road(x, z), disc(x, z, 0f, -9f, 10.6f)); p = max(p, disc(x, z, 0f, 12f, 7.6f)); p = max(p, strip(x, z, 0f, 0f, 0f, 24f, 1.9f))
        p = max(p, strip(x, z, 0f, 26f, 0f, 34f, 1.2f)); p = max(p, disc(x, z, 0f, 33.6f, 3.4f)); return max(p, max(strip(x, z, 0f, 12f, 20f, 8f, 1.1f), strip(x, z, 0f, 12f, -20f, 8f, 1.1f)))
    }
    override fun spot(x: Float, z: Float) = -4f
    override fun soil(x: Float, z: Float): Float = max(max(rect(x, z, 5.4f, 30.6f, 9.4f, 33.0f), rect(x, z, 5.4f, 34.2f, 9.4f, 36.6f)), max(disc(x, z, -7.2f, 31.4f, 1.5f), max(disc(x, z, -12.5f, -15f, 1.7f), disc(x, z, 12.5f, -15f, 1.7f))))

    override fun Placer.fill() {
        put("castle", 0f, -9f, 0f)
        // le bourg : deux couronnes de maisons autour de la rue
        val near = arrayOf("shop", "bighouse", "house"); for (a in intArrayOf(-62, -20, 4, 28, 152, 176, 200, 242)) { val b = a * PI_F / 180f; val i = abs(a / 4) % 3; put2(this, near[i], cos(b) * 17.6f, sin(b) * 17.6f, PI_F * 1.5f - b + PI_F, 0.92f) }
        for (i in 0..17) { val a = (i * 20f + 10f) * PI_F / 180f; val x = cos(a) * 33f; val z = sin(a) * 33f; if (road(x, z) > 3.4f && abs(a - PI_F / 2f) > 0.5f) put2(this, near[(i * 2) % 3], x, z, PI_F * 1.5f - a, 0.96f) }
        for (i in 0..13) { val a = (i * 25.7f + 4f) * PI_F / 180f; val x = cos(a) * 41f; val z = sin(a) * 41f; if (road(x, z) > 3.4f && abs(a - PI_F / 2f) > 0.42f) put2(this, if (i % 5 == 2) "church" else near[i % 3], x, z, PI_F * 1.5f - a, if (i % 5 == 2) 0.72f else 0.9f) }
        // la place du marché
        put("fountain", 0f, 12f, 0f, 1f); for (i in 0..7) { val a = (i + 0.5f) * TWO_PI / 8; put("stand", cos(a) * 5.7f, 12f + sin(a) * 5.7f, -PI_F / 2f - a, 0.95f) }
        put2(this, "fountain", 12f, -1.5f, 0f, 0.85f); put2(this, "fountain", -12f, -1.5f, 0f, 0.85f); for (s in intArrayOf(-1, 1)) { put("tent", s * 9.2f, 1.4f, 0f, 0.8f); put("tent", s * 7f, -19.6f, 0f, 0.8f); put("piano", s * 3.4f, 7.6f, s * 0.5f) }
        for ((i, k) in arrayOf("car", "truck", "car", "bus", "car", "police", "car", "car", "firetruck").withIndex()) lap(k, ring, i * TWO_PI / 9, 3f)
        val land = { x: Float, z: Float -> road(x, z) > 0.7f && soil(x, z) < -0.2f }; val lawn = { x: Float, z: Float -> road(x, z) > 1.6f && pave(x, z) < -0.3f && soil(x, z) < -0.4f }
        for (i in 0..15) { val a = i * TWO_PI / 16 + 0.1f; put2(this, "lamp", cos(a) * 21.4f, sin(a) * 21.4f, 0f, 0.8f) }
        sow(34, "roundtree tree roundtree fir", 0f, 0f, 12f, 44f, 0.98f, 0.8f, 1.1f, lawn); sow(9, "roundtree", 0f, 34f, 6f, 13f, 1f, 0.6f, 0.8f, lawn)
        flock("horse", 6, -13f, 30.8f, 3.4f); flock("horse", 5, 8.5f, -2f, 3f); flock("cow", 6, 15f, 31f, 4f); flock("goat", 6, 11.6f, 38f, 3f); flock("sheep", 9, -9f, 37.5f, 3.6f); flock("pig", 5, 14f, 17f, 2.6f); flock("sheep", 6, -14f, 16f, 2.6f)
        sow(20, "car motorbike car police", 0f, 0f, 9f, 43f, 1.1f, ok = { x, z -> land(x, z) && pave(x, z) < 0.5f })
        sow(66, "barrel crate bench bush barrel crate mailbox hydrant bicycle clown firefighter bush", 0f, 0f, 8f, 43f, 1.15f, ok = land)
        for (i in 0..5) { val a = i * TWO_PI / 6 + 0.5f; if (abs(sin(a)) < 0.95f) put2(this, "bench", cos(a) * 4.3f, 33.6f + sin(a) * 4.3f, -PI_F / 2f - a) }
        // le jardin du départ
        for (i in 0..11) for (j in 0..1) put(if (j == 0) "tulip" else "daisy", 5.8f + (i % 4) * 1.07f, (if (j == 0) 31f else 34.6f) + (i / 4) * 0.8f, 0f)
        flock("sunflower", 5, -7.2f, 31.4f, 1.2f)
        flock("cat", 7, 3.4f, 37.2f, 2f); flock("hen", 9, -4.6f, 34.4f, 1.9f); flock("dog", 6, -3.4f, 29.8f, 1.8f); flock("rabbit", 7, 4.2f, 29.6f, 1.6f); flock("barrel", 5, 8.4f, 28.9f, 1.6f); flock("lantern", 6, 0f, 38.2f, 1.6f); flock("drum", 5, -7.4f, 28.8f, 1.4f)
        sow(46, "football gift drum flowerpot hedgehog teddy lantern book xylophone watermelon", 0f, 33.6f, 2.2f, 12f, 1.25f, ok = land)
        sow(60, "apple block duckling cup strawberry mushroom snail butterfly cherry mouse pencil heart", 0f, 33.6f, 0.7f, 5.6f, 1.25f, ok = land)
        flock("apple", 9, -1.6f, 32.4f, 0.8f); flock("duckling", 8, 1.7f, 34.9f, 0.9f); flock("strawberry", 8, 1.5f, 32.2f, 0.7f)
        sow(70, "marble button candy ladybug die star", 0f, 33.6f, 0.3f, 2.6f, 1.3f)
        sow(46, "football hen cat flowerpot dog lantern cone gift", 0f, 0f, 8f, 43f, 1.4f, 1f, 1.35f, land)
    }
}

// ---------------------------------------------------------------------------- 2. La plage du phare, en plein été
internal class BeachTown : HoleTown(
    "beach", 1, 45f,
    BallMood(
        dir(0.52f, 0.74f, 0.40f), 0xFFF0D0, 2.4f, 0xA6D6F4, 0.84f, 0xE0C49A, 0x57B0E6, 0xDDF1F4, 0xFFF3CC,
        0x9CC06A, 0x7FAE55, 0xE9D3B4, 0xD8BC98, 0x9AA0A6, 0xF4EBD8, 0xF6ECDC, 0xE6CB98, 0xD6B67C, 0.93f, 0f, 0f, 0x8FB960, 0xC9B596, 0x2F9EAE
    ), 1, floatArrayOf(0.24f, 0.36f, 0.60f, 0.95f, 1.76f, 2.6f, 4.7f, 5.7f), listOf("bucket", "sandcastle", "bicycle", "parasol", "bus", "shop", "lighthouse")
) {
    override val lapZ = 25f
    init { startX = 4f; startZ = -5f; showX = 10f; showZ = -3f }
    private fun shore(x: Float) = -17f + 2.0f * sin(x * 0.10f) + 0.8f * sin(x * 0.27f + 1f)
    private fun dune(x: Float) = 3.4f + 0.7f * sin(x * 0.16f)
    override fun road(x: Float, z: Float): Float = min(abs(z - 11.4f) - 2.6f, abs(sqrt(x * x + (z - lapZ) * (z - lapZ)) - 11f) - 2.4f)
    override fun pave(x: Float, z: Float): Float = max(rect(x, z, -80f, 4.6f, 80f, 8.0f), max(1.2f - road(x, z), disc(x, z, 0f, lapZ, 5.6f)))
    override fun spot(x: Float, z: Float): Float = min(dune(x) - z, z - shore(x) + 6f)
    override fun soil(x: Float, z: Float): Float = shore(x) - z
    override fun height(x: Float, z: Float): Float { val k = ((z + 6f) / 26f).coerceIn(0f, 1f); return if (k <= 0f) 0f else hillHeight(radius, x, z) * k * k * (3f - 2f * k) }
    override fun wild(x: Float, z: Float) = z > 4f && (z > 15f || x * x + z * z < radius * radius)
    private val at = FloatArray(2)
    override fun keep(x: Float, z: Float, r: Float): FloatArray {
        val p = super.keep(x, z, r); at[0] = p[0]; at[1] = max(p[1], shore(p[0]) + min(0.75f * r + 0.5f, 3.4f)); return at
    }

    override fun Placer.fill() {
        val sand = { x: Float, z: Float -> z > shore(x) + 1.1f && z < dune(x) - 0.4f }; val town = { x: Float, z: Float -> road(x, z) > 0.8f && z > 13f }; val lawn = { x: Float, z: Float -> road(x, z) > 1.7f && pave(x, z) < -0.3f && z > 13f }
        put("lighthouse", -25f, -10f, 0.5f, 1.45f)
        // au large : des bateaux, jamais à portée
        for ((x, z, a) in listOf(Triple(-8f, -26f, 1.2f), Triple(14f, -31f, 2.1f), Triple(30f, -25f, 0.7f), Triple(-34f, -30f, 1.9f), Triple(3f, -41f, 1.5f))) { val i = put("boat", x, z, a, 1.15f); o.state[i] = BallObjects.DECO; o.y[i] = -0.18f }
        for ((x, a) in listOf(Pair(20f, 0.6f), Pair(23.4f, 0.8f), Pair(34f, 0.4f))) put("boat", x, shore(x) + 3f, a, 0.95f)
        // les magasins de la promenade, puis le bourg autour de la place
        val ids = arrayOf("shop", "house", "shop", "bighouse"); for (i in -5..5) { val x = i * 8.3f; if (abs(x) > 14f) put2(this, ids[abs(i) % 4], x, 18.6f, PI_F, 0.94f) }
        for (i in 0..12) { val a = (i * 15f) * PI_F / 180f; val x = cos(a) * 18.6f; val z = lapZ + sin(a) * 18.6f; if (x * x + z * z < 41f * 41f) put2(this, ids[i % 4], x, z, PI_F * 1.5f - a, 0.9f) }
        for (x in floatArrayOf(-30f, -36f, 30f, 36f)) put2(this, "house", x, 27f, PI_F, 0.92f)
        put("fountain", 0f, lapZ, 0f, 1.1f); for (i in 0..5) { val a = i * TWO_PI / 6; put("bench", cos(a) * 4.2f, lapZ + sin(a) * 4.2f, PI_F * 1.5f - a) }
        for ((i, k) in arrayOf("car", "bus", "car", "ambulance").withIndex()) lap(k, 11f, i * TWO_PI / 4, 2.6f)
        for ((i, k) in arrayOf("car", "bus", "car", "truck", "motorbike", "bus", "car", "police", "bus", "car").withIndex()) { val x = -38f + i * 8.4f; if (x * x + 130f < 41f * 41f) put2(this, k, x, 11.4f + (if (i % 2 == 0) -1.2f else 1.2f), if (i % 2 == 0) PI_F / 2f else -PI_F / 2f) }
        // la promenade : palmiers, glaciers, bancs, vélos
        for (i in -6..6) { put2(this, "palm", i * 6.4f + 1f, 4.4f + 0.3f * (i % 2), i * 1.3f, 0.92f); if (i % 2 != 0) put2(this, "stand", i * 6.4f - 2.2f, 7f, PI_F, 0.95f) else put2(this, "bench", i * 6.4f - 2.2f, 7.3f, PI_F); if (abs(i) < 6) put2(this, "bicycle", i * 6.4f + 3.4f, 6.8f, 1.2f + i) }
        sow(10, "palm", 0f, 0f, 8f, 40f, 1f, 0.7f, 0.95f, sand); sow(20, "roundtree tree palm", 0f, 26f, 5f, 24f, 1f, 0.8f, 1.05f, lawn)
        sow(26, "parasol", 4f, -5f, 4.5f, 34f, 1.02f, 0.85f, 1f, sand); sow(34, "deckchair", 4f, -5f, 3.6f, 32f, 1.05f, 0.9f, 1.05f, sand); sow(26, "sandcastle", 4f, -5f, 2.8f, 26f, 1.1f, 0.85f, 1.15f, sand)
        sow(16, "motorbike bicycle barrel boat crate", 4f, -4f, 9f, 38f, 1.1f, ok = sand)
        sow(38, "barrel crate mailbox hydrant bush bicycle motorbike flowerpot clown dog", 0f, 24f, 4f, 22f, 1.15f, ok = town)
        flock("bucket", 9, 6.4f, -7.2f, 1.9f); flock("football", 8, 1f, -7.4f, 1.8f); flock("duckling", 9, 3f, -3.2f, 1.2f, 1.1f); flock("dog", 5, 9.6f, -3f, 1.8f); flock("teddy", 6, -1.2f, -3.4f, 1.7f); flock("icecream", 8, 5.6f, -3.3f, 1f)
        flock("penguin", 6, 12f, -10f, 1.8f); flock("drum", 5, -4.6f, -7f, 1.5f); flock("watermelon", 7, 9f, -6.4f, 1.6f); flock("sandcastle", 5, 7f, -0.6f, 1.9f)
        sow(44, "bucket football watermelon gift guitar bucket cone lantern", 4f, -5f, 2.2f, 13f, 1.2f, ok = sand)
        sow(64, "shell duckling icecream cup shell block star butterfly shell cherry", 4f, -5f, 0.6f, 5.5f, 1.25f, 0.95f, 1.25f, sand)
        flock("shell", 11, 2.9f, -5.9f, 0.9f, 1.15f); flock("star", 9, 4.9f, -4.4f, 0.8f, 1.2f)
        sow(70, "shell star marble candy button star", 4f, -5f, 0.3f, 2.6f, 1.3f)
        sow(48, "bucket football watermelon penguin teddy dog cone", 0f, -4f, 8f, 38f, 1.3f, 1f, 1.35f, sand); sow(26, "flowerpot football dog cat cone gift", 0f, 24f, 4f, 22f, 1.3f, 1f, 1.35f, town)
    }
}

// ---------------------------------------------------------------------------- 3. La ferme du moulin, un matin d'automne
internal class FarmTown : HoleTown(
    "farm", 2, 45f,
    BallMood(
        dir(-0.50f, 0.60f, 0.62f), 0xFFDDB0, 2.35f, 0xB4C8EE, 0.80f, 0xC4A070, 0x86B4DE, 0xF8E8D0, 0xFFE0A8,
        0xA8B85A, 0x8BA64A, 0xD0B48C, 0xBC9C74, 0xC09A6C, 0xCBA87A, 0xD9BC8E, 0xE8D49A, 0xD9BE78, 1.0f, 0f, 0f, 0xB2A650, 0xD2C3AA, 0x8E6040
    ), 2, floatArrayOf(0.24f, 0.37f, 0.58f, 0.95f, 1.55f, 2.4f, 5.0f, 6.3f), listOf("pumpkin", "pig", "cow", "tractor", "tree", "barn", "windmill")
) {
    init { startX = 0f; startZ = 15f; showX = 6f; showZ = 4f }
    override fun road(x: Float, z: Float): Float {
        var d = -strip(x, z, -60f, 6f, -10f, 8f, 1.7f); d = min(d, -strip(x, z, -10f, 8f, 10f, 5f, 1.7f)); d = min(d, -strip(x, z, 10f, 5f, 60f, 9f, 1.7f)); d = min(d, -strip(x, z, 1f, 6.5f, 3f, -18f, 1.6f)); return min(d, -strip(x, z, 0f, 6.5f, 0f, 60f, 1.5f)).let { if (z > 10f && z < 20f && abs(x) < 6f) max(it, 0.6f) else it }
    }
    override fun pave(x: Float, z: Float): Float = max(disc(x, z, 0f, 15f, 5.2f), max(disc(x, z, 4f, -24f, 7f), disc(x, z, -13f, 0f, 1f)))
    override fun spot(x: Float, z: Float): Float = max(rect(x, z, -34f, -27f, -7f, -9f), rect(x, z, 13f, 26f, 27f, 36f))
    override fun soil(x: Float, z: Float): Float = max(rect(x, z, 12f, -25f, 34f, -4f), rect(x, z, -33f, 13f, -11f, 30f))

    override fun Placer.fill() {
        put("windmill", 4f, -25f, 0f, 2.05f)
        put("barn", -16f, -2f, 0.25f); put("barn", 20f, 17.5f, PI_F - 0.3f, 0.95f); put("barn", -26.5f, 35f, 2.6f, 0.9f); put("barn", 37f, -10f, -1.2f, 0.95f); put("barn", -39f, -8f, 1.3f, 0.9f)
        put2(this, "house", -27f, -2f, 0.1f); put2(this, "bighouse", 11f, 35.5f, PI_F + 0.2f, 0.95f); put2(this, "house", 27f, 14f, PI_F, 0.95f); put2(this, "house", 36f, 1f, -1.3f, 0.9f); put2(this, "house", -9f, 38f, PI_F, 0.9f); put2(this, "chalet", -38f, 9.6f, PI_F, 0.9f); put2(this, "house", -7f, -36f, 0f, 0.95f); put2(this, "bighouse", 18f, -34f, 0f, 0.95f)
        // les champs, en rangs
        for (j in 0..9) for (i in 0..13) { val x = 13.4f + i * 1.48f; val z = -23.6f + j * 2.0f; if (free(HoleKinds["corn"], x, z, 1f, 0.9f) && (i + j * 3) % 11 != 0) put("corn", x + 0.2f * f(), z + 0.2f * f(), s = 0.95f + 0.3f * f()) }
        for (j in 0..6) for (i in 0..10) { val x = -31.4f + i * 1.94f; val z = 14.6f + j * 2.2f; if ((i * 5 + j * 3) % 7 != 0) put("pumpkin", x + 0.5f * f(), z + 0.3f * f(), s = 1.0f + 0.65f * f()) }
        for (j in 0..3) for (i in 0..6) put2(this, "hay", -31f + i * 3.7f + (j % 2) * 1.4f, -24.8f + j * 4.3f, 0.2f * (i % 3) + (if (j == 2) 1.4f else 0f), 1f + 0.2f * f())
        val land = { x: Float, z: Float -> road(x, z) > 0.6f && soil(x, z) < -0.5f }; val lawn = { x: Float, z: Float -> road(x, z) > 1.7f && pave(x, z) < -0.4f && soil(x, z) < -1.2f && spot(x, z) < -0.8f }
        // les barrières le long des chemins et des champs
        for (i in 0..11) { put2(this, "fence", -33f + i * 1.95f, 12f, 0f); put2(this, "fence", 12.8f + i * 1.95f, -2.9f, 0f); put2(this, "fence", -34f + i * 1.95f, -8f, 0f) }; for (i in 0..6) { put2(this, "fence", -10f, 14.4f + i * 1.95f, PI_F / 2f); put2(this, "fence", 11f, -22f + i * 1.95f, PI_F / 2f) }
        // le verger, les engins
        for (j in 0..2) for (i in 0..2) put2(this, "roundtree", 9.5f + i * 3.4f, 22f + j * 3.8f, i + j * 2f, 0.86f); sow(34, "tree roundtree tree", 0f, 0f, 9f, 44f, 1f, 0.8f, 1.12f, lawn); sow(7, "bush roundtree", 0f, 15f, 6f, 9f, 1f, 0.6f, 0.75f, lawn)
        for ((x, z, a) in listOf(Triple(-8f, 7.6f, 1.6f), Triple(12.5f, 5.4f, -1.6f), Triple(-21f, 21f, 0.4f), Triple(23f, -13f, 2.2f), Triple(-20f, -12f, 1f), Triple(2.6f, -9f, 0f), Triple(28f, 8f, 1.6f), Triple(-30f, 6.6f, -1.5f), Triple(1f, 30f, 3f))) put2(this, "tractor", x, z, a)
        for ((x, z, a) in listOf(Triple(18f, 6.6f, 1.5f), Triple(-17f, 7f, -1.6f), Triple(-34f, 6.4f, 1.6f), Triple(35f, 8f, 1.5f))) put2(this, "truck", x, z, a)
        flock("cow", 9, 6.5f, -3f, 4.2f); flock("cow", 7, -6f, -4.4f, 3.4f); flock("horse", 7, 19f, 31f, 4.4f); flock("sheep", 10, -5.4f, 24.5f, 3.6f); flock("sheep", 8, 33f, 24f, 4f); flock("goat", 6, 10f, 11.6f, 2.4f); flock("pig", 8, 7.4f, 17f, 2.6f); flock("pig", 6, -7.6f, 12f, 2.2f)
        sow(40, "barrel crate bush barrel bicycle bench crate", 0f, 2f, 7f, 42f, 1.15f, ok = land)
        flock("hen", 10, 3f, 18.6f, 1.9f); flock("rabbit", 7, -3.6f, 18.4f, 1.7f); flock("cat", 5, -4.6f, 13.6f, 1.4f); flock("dog", 5, 4.6f, 12.4f, 1.6f); flock("watermelon", 7, 0f, 20.6f, 1.6f); flock("sunflower", 7, -6.6f, 17f, 1.7f); flock("pumpkin", 7, 3.9f, 15.4f, 1.5f)
        sow(38, "pumpkin hen flowerpot watermelon hedgehog pumpkin lantern football rabbit", 0f, 15f, 2.2f, 11f, 1.2f, ok = land)
        sow(60, "apple mushroom duckling snail strawberry mouse apple butterfly daisy cherry tulip", 0f, 15f, 0.7f, 5.4f, 1.25f, ok = land)
        flock("apple", 10, -1.7f, 14.2f, 0.9f); flock("duckling", 8, 1.6f, 13.6f, 0.9f); flock("mushroom", 8, 1.4f, 16.6f, 0.8f)
        sow(70, "ladybug marble button candy ladybug star", 0f, 15f, 0.3f, 2.6f, 1.3f)
        sow(44, "hen pumpkin dog cat watermelon rabbit flowerpot", 0f, 0f, 9f, 42f, 1.4f, 1f, 1.35f, land)
    }
}
