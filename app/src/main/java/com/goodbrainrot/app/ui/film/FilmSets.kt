package com.goodbrainrot.app.ui.film

import com.goodbrainrot.app.ui.clay.Toy
import com.goodbrainrot.app.ui.clay.ToySink
import com.goodbrainrot.app.ui.clay.ToySprites
import com.goodbrainrot.app.ui.clay.palette
import com.goodbrainrot.app.ui.house.HouseToys
import com.goodbrainrot.app.ui.mascot.Mascot
import com.goodbrainrot.app.ui.mascot.MascotGeo.smooth
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private val TREE_PAL = palette(0x62C065 to 0.35f, 0xFF7A6A to 0.8f, 0xFFFFFF to 0.5f, 0xB07A4E to 0.35f)
private val BUSH_PALS = arrayOf(palette(0x55B65C to 0.35f, 0xFFD24A to 0.7f, 0xFFFFFF to 0.7f), palette(0x79CC6E to 0.35f, 0xFF8FB0 to 0.7f, 0xFFFFFF to 0.7f))
private val COIN_PAL = palette(0xFFC93A to 1.5f, 0xFFE68A to 1.5f)

/** Le jardin : elle fait coucou, puis s'envole. */
internal class GardenSet(f: FilmScene) : FilmSet(f) {
    override val seconds = 4.4f; override val follow get() = 0.4f; override val rest = 0.80f
    override val toys = listOf(FilmToys.ROCKET, FilmToys.FLAME, FilmToys.LAWN, FilmToys.HEDGE, FilmToys.FLOWER, HouseToys.TREE, HouseToys.BUSH, FilmToys.MUSHROOM, FilmToys.CLOUD, FilmToys.WING)
    private val way = Track(0f, -0.25f, 1.02f, 0f, 1.55f, -0.25f, 1.02f, 0f, 1.95f, -0.62f, 0.86f, -0.25f, 2.40f, 0.90f, 1.35f, 0.9f, 2.90f, 3.0f, 2.6f, 0.8f, 3.45f, 2.9f, 4.7f, -3.0f, 4.1f, -0.8f, 6.9f, -7f, 4.8f, -5f, 9.6f, -11f)
    private val eye = Track(0f, 1.25f, 1.75f, 6.9f, 1.6f, 0.75f, 1.65f, 5.9f, 2.9f, -0.5f, 1.35f, 7.0f, 4.8f, -0.8f, 1.25f, 7.8f)
    private val aim = Track(0f, 0f, 1.45f, 0f, 1.7f, 0f, 1.45f, 0f, 2.4f, 0.55f, 1.55f, 0.2f, 2.9f, 2.5f, 2.4f, 0f, 3.45f, 2.4f, 4.2f, -2.6f, 4.1f, -0.6f, 6.0f, -7f, 4.8f, -3.5f, 8f, -11f)
    private class Bloom(val x: Float, val z: Float, val s: Float, val p: Int, val yaw: Float)
    private val blooms = ArrayList<Bloom>().apply { var k = 0
        while (size < 34 && k < 400) { k++; val x = (rand(k) - 0.5f) * 13f; val z = 3.6f - rand(k + 500) * 9f; if (abs(x + 0.2f) < 1.9f && z > -1.4f && z < 1.7f) continue; if (z > 1.7f && abs(x - 0.6f) < 1.0f) continue; if (z < -1.6f && abs(x + 3.1f) < 1.3f) continue
            if (any { (it.x - x) * (it.x - x) + (it.z - z) * (it.z - z) < 0.42f }) continue; add(Bloom(x, z, 0.62f + 0.5f * rand(k + 90), k % FilmToys.FLOWER_PALS.size, rand(k + 7) * 1.2f - 0.6f)) } }
    override fun enter() { f.fire = 0f; f.aboard = true; f.parked = false }
    override fun rocket(u: Float, o: FloatArray) { way.at(u, o); if (u < 1.9f) o[1] += 0.045f * sin(u * 3.2f) * (1f - smooth((u - 1.4f) / 0.5f)) }
    override fun view(u: Float, eye: FloatArray, aim: FloatArray) { this.eye.at(u, eye); this.aim.at(u, aim); val q = 0.03f * smooth((u - 1.5f) / 0.4f) * smooth((2.9f - u) / 0.5f); eye[0] += q * sin(u * 61f); eye[1] += q * sin(u * 73f) }
    override fun beat(a: Float, b: Float) {
        f.fire = smooth((b - 1.55f) / 0.35f)
        if (passed(0.25f, a, b)) { f.mascot.act(Mascot.Act.WAVE); f.cue(FilmScene.Cue.WAVE) }
        if (passed(1.55f, a, b)) { f.cue(FilmScene.Cue.IGNITE); f.mascot.mood = Mascot.Mood.SURPRISED }
        if (passed(2.05f, a, b)) { f.cue(FilmScene.Cue.TAKE_OFF); f.mascot.mood = Mascot.Mood.HAPPY; f.mascot.act(Mascot.Act.CHEER) }
        if (b in 1.6f..2.3f) repeat(2) { f.bit(ToySprites.SMOKE, -1.2f + f.r1() * 0.3f, 0.25f, -1.1f + f.r1() * 0.3f, f.r1() * 2.4f - 0.8f, 0.3f, f.r1() * 2.2f - 0.4f, 1.2f, 0.34f, 0xFFFFFF, 0.6f, grow = 1.9f) }
        if (passed(seconds - 0.3f, a, b)) f.cue(FilmScene.Cue.CLOUD)
    }
    override fun draw(s: ToySink, u: Float) {
        sky(s, 0x55B4F5, 0xD6F1FF, 0xBFE8A8, 0x86D06C, 0f, 0.04f, 3f, 9f, -20f, 0.9f, 0.10f)
        g.begin(s, ToySink.TOY); s.vec("uTint", 1.10f, 1.10f, 1.02f, 1f)
        for (k in 0 until 7) put(s, FilmToys.CLOUD, FilmToys.CLOUD_PAL, -15f + k * 5.1f + f.time * 0.12f, 6.2f + 3.6f * rand(k + 3), -21f - 4f * rand(k), 0.3f * k, 1.2f + 0.9f * rand(k + 8))
        put(s, FilmToys.LAWN, FilmToys.LAWN_PAL, 0f, 0f, 0f)
        ground(s, u)
        g.begin(s, ToySink.TOY); s.vec("uTint", 1.10f, 1.10f, 1.02f, 1f)
        fun y(x: Float, z: Float) = FilmToys.lawn(x, z)
        put(s, FilmToys.HEDGE, FilmToys.HEDGE_PAL, -3.1f, y(-3.1f, -2.9f), -2.9f, 0.42f, 0.92f, squash = 1f + 0.012f * sin(f.time * 2.4f))
        put(s, HouseToys.TREE, TREE_PAL, 4.4f, y(4.4f, -3.6f) - 0.05f, -3.6f, 0.2f, 1.55f, roll = 0.015f * sin(f.time * 1.3f)); put(s, HouseToys.TREE, TREE_PAL, -7.6f, y(-7.6f, -7f) - 0.05f, -7f, 1f, 1.8f); put(s, HouseToys.TREE, TREE_PAL, 8.8f, y(8.8f, -9f) - 0.05f, -9f, 2f, 2f); put(s, HouseToys.TREE, TREE_PAL, 1.6f, y(1.6f, -11f) - 0.05f, -11f, 1f, 1.7f)
        for ((k, b) in BUSHES.withIndex()) put(s, HouseToys.BUSH, BUSH_PALS[k % 2], b[0], y(b[0], b[1]) - 0.08f, b[1], k * 0.9f, b[2])
        put(s, FilmToys.MUSHROOM, FilmToys.MUSHROOM_PAL, 1.9f, y(1.9f, 0.4f), 0.4f, 0.3f, 1.05f); put(s, FilmToys.MUSHROOM, FilmToys.MUSHROOM_PAL, 2.45f, y(2.45f, 0.15f), 0.15f, 1f, 0.70f); put(s, FilmToys.MUSHROOM, FilmToys.MUSHROOM_PAL, -2.2f, y(-2.2f, 1.3f), 1.3f, 1f, 0.62f)
        val gust = smooth((u - 1.6f) / 0.4f) * smooth((3.2f - u) / 0.8f)
        for (b in blooms) put(s, FilmToys.FLOWER, FilmToys.FLOWER_PALS[b.p], b.x, y(b.x, b.z) - 0.02f, b.z, b.yaw, b.s, roll = 0.07f * sin(f.time * 1.6f + b.x) + gust * 0.30f * (if (b.x < 0f) 1f else -1f) + gust * 0.08f * sin(f.time * 21f + b.x * 3f))
        for (k in 0..2) { val t = f.time * (0.55f + 0.12f * k) + k * 2.1f; val x = (if (k == 1) 2.3f else -1.9f - 0.6f * k) + 0.8f * sin(t); val z = 0.9f - 0.8f * k + 0.7f * cos(t * 1.3f); val h = 1.7f + 0.45f * k + 0.25f * sin(t * 2.3f); val flap = 0.25f + 0.75f * abs(sin(f.time * 11f + k)); val yaw = t
            put(s, FilmToys.WING, FilmToys.WING_PALS[k], x, h, z, yaw, 0.95f, roll = flap); put(s, FilmToys.WING, FilmToys.WING_PALS[k], x, h, z, yaw + PI.toFloat(), 0.95f, roll = flap) }
    }
    private fun ground(s: ToySink, u: Float) {
        decals(s); val h = max(0f, f.pos[1] - 1f); g.decal(s, f.pos[0], FilmToys.lawn(f.pos[0], f.pos[2]) + 0.02f, f.pos[2], 0.55f, 1.15f, 0.40f, 0.55f, 0x1F5A32, 0.46f / (1f + 1.6f * h), yaw = f.yaw)
        g.decal(s, -3.1f, FilmToys.lawn(-3.1f, -2.8f) + 0.03f, -2.8f, 1.0f, 0.9f, 0.35f, 0.3f, 0x1F5A32, 0.40f, yaw = 0.42f); g.decal(s, 4.4f, FilmToys.lawn(4.4f, -3.5f) + 0.04f, -3.5f, 0.75f, 0.6f, 0.6f, 0.6f, 0x1F5A32, 0.38f)
        for (b in blooms) if (b.z > -3f) g.decal(s, b.x, FilmToys.lawn(b.x, b.z) + 0.015f, b.z + 0.03f, 0.10f * b.s, 0.08f * b.s, 0.14f, 0.08f, 0x1F5A32, 0.34f)
        g.decal(s, 1.9f, FilmToys.lawn(1.9f, 0.4f) + 0.02f, 0.43f, 0.22f, 0.2f, 0.16f, 0.2f, 0x1F5A32, 0.42f); g.decal(s, 2.45f, FilmToys.lawn(2.45f, 0.15f) + 0.02f, 0.17f, 0.15f, 0.14f, 0.12f, 0.14f, 0x1F5A32, 0.42f)
    }
    private companion object { val BUSHES = arrayOf(floatArrayOf(-5.4f, -1.2f, 1.2f), floatArrayOf(5.9f, -1.6f, 1.25f), floatArrayOf(2.2f, -4.6f, 1.3f), floatArrayOf(-1.0f, -6.0f, 1.4f), floatArrayOf(-9.4f, -3.4f, 1.6f), floatArrayOf(9.2f, -4.4f, 1.7f), floatArrayOf(6.6f, -9f, 2f)) }
}

/** L'île aux jeux, vue du ciel. */
internal class IslandSet(f: FilmScene) : FilmSet(f) {
    override val seconds = 3.3f
    override val toys = listOf(FilmToys.SEA, FilmToys.ISLE, FilmToys.FOAM, FilmToys.HUT, FilmToys.LIGHTHOUSE, FilmToys.PALM, FilmToys.BOAT, FilmToys.AIRSHIP, HouseToys.TREE, FilmToys.CLOUD)
    private val way = Track(0f, -8.5f, 8.2f, -5f, 0.75f, -4.6f, 5.6f, 3.6f, 1.45f, -0.6f, 4.4f, 7.0f, 2.15f, 3.7f, 5.0f, 5.6f, 2.8f, 6.0f, 7.4f, 0.4f, 3.6f, 5.0f, 11f, -7f)
    private val eye = Track(0f, -2.4f, 8.6f, 17.2f, 1.6f, 0f, 7.6f, 16.2f, 3.6f, 2.6f, 6.6f, 17.0f)
    private val aim = Track(0f, -1.2f, 2.8f, 0f, 1.5f, 0f, 2.7f, 0f, 2.6f, 1.0f, 3.6f, 0f, 3.6f, 1.6f, 5.4f, 0f)
    override fun enter() { f.fire = 1f; f.cue(FilmScene.Cue.ISLAND) }
    override fun rocket(u: Float, o: FloatArray) = way.at(u, o)
    override fun view(u: Float, eye: FloatArray, aim: FloatArray) { this.eye.at(u, eye); this.aim.at(u, aim) }
    override fun beat(a: Float, b: Float) { if (passed(0.9f, a, b)) f.mascot.act(Mascot.Act.WAVE); if (passed(seconds - 0.3f, a, b)) f.cue(FilmScene.Cue.CLOUD) }
    override fun draw(s: ToySink, u: Float) {
        sky(s, 0x4FAEF2, 0xDDF5FF, 0x74D5E4, 0x43C1D3, 0f, 0.03f, -6f, 14f, -40f, 0.9f, 0.10f)
        g.begin(s, ToySink.TOY); s.vec("uTint", 1.10f, 1.09f, 1.02f, 1f); val t = f.time
        put(s, FilmToys.SEA, FilmToys.SEA_PAL, 0f, 0.03f * sin(t * 1.3f) - 0.02f, 0f, t * 0.03f); put(s, FilmToys.ISLE, FilmToys.ISLE_PAL, 0f, 0f, 0f); val w = 1.012f + 0.014f * sin(t * 1.6f); put(s, FilmToys.FOAM, FilmToys.FOAM_PAL, 0f, 0.02f, 0f, scale = w)
        fun y(x: Float, z: Float) = FilmToys.isle(x, z)
        decals(s); for (h in HUTS) g.decal(s, h[0], y(h[0], h[1]) + 0.03f, h[1] + 0.06f, 0.42f * h[3], 0.36f * h[3], 0.22f, 0.08f, 0x2B5A34, 0.42f, yaw = h[2]); for (p in TREES) g.decal(s, p[0], y(p[0], p[1]) + 0.03f, p[1] + 0.05f, 0.40f * p[2], 0.32f * p[2], 0.25f, 0.3f, 0x2B5A34, 0.36f)
        g.decal(s, f.pos[0] * 0.9f, max(0.06f, y(f.pos[0] * 0.9f, f.pos[2] - 1f) + 0.05f), f.pos[2] - 1f, 0.5f, 1.0f, 0.5f, 0.5f, 0x1C6478, 0.26f, yaw = f.yaw)
        g.begin(s, ToySink.TOY); s.vec("uTint", 1.10f, 1.09f, 1.02f, 1f)
        for ((k, h) in HUTS.withIndex()) put(s, FilmToys.HUT, FilmToys.HUT_PALS[k % 3], h[0], y(h[0], h[1]) - 0.03f, h[1], h[2], h[3])
        for ((k, p) in TREES.withIndex()) put(s, HouseToys.TREE, TREE_PAL, p[0], y(p[0], p[1]) - 0.05f, p[1], k * 1.1f, p[2], roll = 0.02f * sin(t * 1.4f + k))
        for ((k, p) in PALMS.withIndex()) put(s, FilmToys.PALM, FilmToys.PALM_PAL, p[0], y(p[0], p[1]) - 0.04f, p[1], k * 1.9f, p[2], roll = 0.04f * sin(t * 1.5f + k * 2f))
        put(s, FilmToys.LIGHTHOUSE, FilmToys.LIGHTHOUSE_PAL, 4.35f, y(4.35f, 1.6f) - 0.05f, 1.6f, 0f, 0.86f)
        for (k in 0..1) { val a = t * 0.22f + k * 2.9f + 0.6f; val r = 7.7f + k; put(s, FilmToys.BOAT, FilmToys.BOAT_PAL, r * cos(a), 0.05f * sin(t * 2f + k), r * sin(a) * 0.86f + 0.5f, -a, 1.0f, roll = 0.07f * sin(t * 1.7f + k), pitch = 0.04f * sin(t * 2.1f)) }
        put(s, FilmToys.AIRSHIP, FilmToys.AIRSHIP_PAL, -4.6f + 0.2f * sin(t * 0.5f), 5.2f + 0.15f * sin(t * 0.9f), -2.4f, t * 0.12f, 1.05f, roll = 0.03f * sin(t)); put(s, FilmToys.AIRSHIP, AIR2, 5.6f, 6.3f + 0.15f * sin(t * 0.8f + 1f), -6f, -t * 0.1f, 0.95f)
        for (k in 0 until 9) put(s, FilmToys.CLOUD, FilmToys.CLOUD_PAL, -26f + k * 6.6f + t * 0.25f, 5.5f + 7f * rand(k + 2), -30f - 6f * rand(k), 0.4f * k, 1.7f + 1.3f * rand(k + 8))
    }
    override fun shine(u: Float) {
        for (k in 0 until 44) { val b = 0.5f + 0.5f * sin(f.time * (2f + rand(k) * 3f) + k * 1.7f); val a = rand(k + 40) * 6.283f; val r = 6.9f + 11f * rand(k + 80); f.sprites.add(ToySprites.SPARK, r * cos(a), 0.09f, r * sin(a), 0.26f, 0.20f, 0xFFFFFF, 0.75f * b * b * b) }
        f.sprites.add(ToySprites.GLOW, 4.35f, y0 + 2.27f, 1.6f, 0.9f, 0.9f, 0xFFE28A, 0.5f)
    }
    private val y0 = FilmToys.isle(4.35f, 1.6f) - 0.05f
    private companion object {
        val HUTS = arrayOf(floatArrayOf(0.2f, 1.5f, 0.2f, 0.80f), floatArrayOf(1.45f, 0.8f, -0.5f, 0.72f), floatArrayOf(-1.35f, 1.8f, 0.6f, 0.76f), floatArrayOf(1.35f, 2.55f, -0.25f, 0.68f), floatArrayOf(-0.35f, 2.95f, 0.1f, 0.62f), floatArrayOf(3.0f, 0.1f, -0.7f, 0.66f))
        val TREES = arrayOf(floatArrayOf(-3.2f, 0.9f, 0.62f), floatArrayOf(-2.6f, 0.1f, 0.70f), floatArrayOf(-3.6f, -0.6f, 0.66f), floatArrayOf(2.4f, 1.9f, 0.50f), floatArrayOf(-2.4f, 2.7f, 0.52f), floatArrayOf(0.6f, 0.1f, 0.55f), floatArrayOf(2.2f, -0.7f, 0.6f), floatArrayOf(-3.0f, -1.9f, 0.6f))
        val PALMS = arrayOf(floatArrayOf(-4.3f, 2.2f, 1.0f), floatArrayOf(-1.3f, 4.3f, 1.05f), floatArrayOf(2.7f, 3.5f, 1.0f), floatArrayOf(0.7f, 4.55f, 0.85f), floatArrayOf(-4.9f, 0.4f, 0.9f))
        val AIR2 = palette(0x58B4FF to 1.1f, 0xFFF3E0 to 0.9f, 0xC58A50 to 0.4f, 0x8A5A38 to 0.3f)
    }
}

/** La route arc-en-ciel : les bolides la poursuivent. */
internal class RoadSet(f: FilmScene) : FilmSet(f) {
    override val seconds = 3.4f; override val follow get() = 0f
    override val toys = listOf(FilmToys.ROAD, FilmToys.KART, FilmToys.WHEEL, FilmToys.RABBIT, FilmToys.BEAR, FilmToys.HOOP, FilmToys.ISLET, FilmToys.CLOUD, HouseToys.COIN)
    private val c = FloatArray(3); private val q = FloatArray(6); private val c2 = FloatArray(3)
    private fun s(u: Float) = 0.8f + 1.72f * u
    private fun spot(s: Float, x: Float, y: Float, o: FloatArray) { FilmToys.way(s.coerceIn(0f, 8.99f), c); FilmToys.frame(s.coerceIn(0f, 8.99f), q); for (k in 0..2) o[k] = c[k] + q[k] * x + q[3 + k] * y }
    override fun enter() { f.fire = 1f; f.cue(FilmScene.Cue.ROAD) }
    override fun rocket(u: Float, o: FloatArray) = spot(s(u), 1.15f * sin(u * 2.5f + 0.4f), 1.12f + 0.12f * sin(u * 5f), o)
    override fun view(u: Float, eye: FloatArray, aim: FloatArray) {
        // devant elle, à reculons, d'un côté puis de l'autre
        val side = 2.0f * cos(u * 1.35f); spot(s(u) + 0.66f, side, 2.35f, eye); spot(s(u) - 0.10f, 0.25f * side * -0.2f, 1.25f, aim)
    }
    override fun beat(a: Float, b: Float) { if (passed(1.2f, a, b)) f.mascot.act(Mascot.Act.CHEER); if (passed(seconds - 0.3f, a, b)) f.cue(FilmScene.Cue.CLOUD)
        for (k in 0 until 14) { val at = coin(k); if (s(a) < at && s(b) >= at) { spot(at, COINX * sin(k * 0.9f), 1.1f, c2); f.sparkle(c2[0], c2[1], c2[2], 5, 2.2f); if (k % 2 == 0) f.cue(FilmScene.Cue.COIN) } } }
    private fun coin(k: Int) = 1.6f + 0.36f * k
    override fun draw(s: ToySink, u: Float) {
        sky(s, 0x4B4FC4, 0xC79DF5, 0xFFC9E2, 0xFFA5CC, -6f, 0.35f, 0f, 6f, -60f, 1.1f, 0.12f); val t = f.time
        f.sprites.clear(g.vp); for (k in 0 until 46) { val a = rand(k) * 6.283f; val h = 10f + 42f * rand(k + 60); f.sprites.add(ToySprites.SPARK, f.cam[0] + 70f * sin(a), h, f.cam[2] + 70f * cos(a), 1.1f, 1.1f, 0xFFF4D0, 0.45f + 0.4f * sin(t * 2f + k)) }; f.flush(s)
        g.begin(s, ToySink.TOY); s.vec("uTint", 1.10f, 1.05f, 1.12f, 1f)
        for (k in 0 until 22) { val a = rand(k + 11); put(s, FilmToys.CLOUD, if (k % 2 == 0) FilmToys.CLOUD_PINK else FilmToys.CLOUD_PAL, (if (k % 2 == 0) -1f else 1f) * (7f + 15f * a), -4.5f + 5f * rand(k + 31), 14f - k * 4.6f, k * 0.7f, 1.7f + 1.4f * rand(k + 5)) }
        for (k in 0 until 7) put(s, FilmToys.ISLET, FilmToys.ISLET_PAL, (if (k % 2 == 0) 9.5f else -9f) + 3f * rand(k), 0.8f + 2.6f * rand(k + 3) + 0.25f * sin(t + k), 2f - k * 11f, k * 1.1f, 1.7f)
        put(s, FilmToys.ROAD, FilmToys.ROAD_PAL, 0f, 0f, 0f)
        for (k in 0..3) { val at = 0.45f + 1.9f * k; spot(at, 0f, 0.6f, c2); val yaw = head(at); put(s, FilmToys.HOOP, FilmToys.HOOP_PAL, c2[0], c2[1], c2[2], yaw, 1f, roll = t * 0.5f) }
        for (k in 0 until 14) if (s(u) < coin(k)) { spot(coin(k), COINX * sin(k * 0.9f), 1.1f, c2); put(s, HouseToys.COIN, COIN_PAL, c2[0], c2[1], c2[2], t * 3f + k * 0.4f, 3.4f) }
        // les ombres, puis les bolides
        for (k in 0..2) kart(s, k, u)
        spot(s(u), 0f, 0f, c2); decals(s); g.decal(s, f.pos[0], c2[1] + 0.12f + (f.pos[0] - c2[0]) * q[1] * 0.9f, f.pos[2], 0.5f, 1.05f, 0.35f, 0.5f, 0x3A1E5A, 0.42f, yaw = f.yaw)
    }
    private fun head(s: Float): Float { FilmToys.way(max(0f, s - 0.05f), c); val x = c[0]; val z = c[2]; FilmToys.way(s + 0.05f, c); return atan2(c[0] - x, c[2] - z) }
    private fun kart(s: ToySink, k: Int, u: Float) {
        val at = s(u) - 0.40f - 0.30f * k + 0.09f * sin(u * 1.7f + k * 2f); if (at < 0.05f) return
        val x = floatArrayOf(-1.35f, 1.25f, -0.3f)[k] + 0.4f * sin(u * 2.2f + k); spot(at, x, 0.06f, c2); val yaw = head(at); val bank = -atan2(q[1], q[4]); val sz = 1.05f; val hop = 0.03f * abs(sin(u * 19f + k)); val kx = c2[0]; val ky = c2[1] + hop; val kz = c2[2]
        decals(s); g.decal(s, kx, ky + 0.03f, kz, 0.55f, 0.95f, 0.22f, 0.2f, 0x3A1E5A, 0.5f, yaw = yaw); g.begin(s, ToySink.TOY); s.vec("uTint", 1.10f, 1.05f, 1.12f, 1f)
        put(s, FilmToys.KART, if (k == 1) FilmToys.KART_PALS[1] else if (k == 0) FilmToys.KART_PALS[0] else KART3, kx, ky, kz, yaw, sz, roll = bank); val co = cos(yaw); val si = sin(yaw)
        for (a in intArrayOf(-1, 1)) for (b in intArrayOf(-1, 1)) { val lx = a * 0.70f * sz; val lz = b * 0.66f * sz; g.at(kx + co * lx + si * lz, ky + 0.30f * sz, kz - si * lx + co * lz, yaw, sz, roll = PI.toFloat() / 2f); com.goodbrainrot.app.ui.mascot.MascotDraw.rotY(g.m, u * 24f); g.toy(s, FilmToys.WHEEL, FilmToys.WHEEL_PAL) }
        put(s, if (k == 1) FilmToys.BEAR else FilmToys.RABBIT, FilmToys.PLUSH_PALS[if (k == 0) 0 else if (k == 1) 3 else 4], kx - si * 0.14f, ky + 0.36f, kz - co * 0.14f, yaw + 0.10f * sin(u * 7f + k), 0.82f, roll = 0.06f * sin(u * 9f + k))
    }
    private companion object { const val COINX = 1.3f; val KART3 = palette(0xF2598C to 1.4f, 0xFFF3E0 to 1.2f, 0x3E4664 to 0.8f, 0x4A3A55 to 0.4f, 0xFFF3B8 to 1.6f, 0xB8C0D4 to 1.6f) }
}

/** L'arène en fête. */
internal class ArenaSet(f: FilmScene) : FilmSet(f) {
    override val seconds = 2.9f
    override val toys = listOf(FilmToys.RINGSIDE, FilmToys.STANDS, FilmToys.FAN, FilmToys.FAN2, FilmToys.BEAR, FilmToys.RABBIT, FilmToys.CLUB, FilmToys.ARCHWAY)
    private val way = Track(0f, -8.5f, 5.6f, -3.4f, 0.65f, -4.0f, 4.4f, 1.4f, 1.25f, -0.2f, 3.7f, 3.4f, 1.85f, 3.5f, 4.3f, 1.8f, 2.4f, 3.2f, 6.0f, -2.6f, 3.2f, -2.5f, 8.8f, -4.5f)
    private val eye = Track(0f, -1.6f, 3.3f, 11.6f, 3.2f, 1.4f, 2.7f, 10.4f); private val aim = Track(0f, -0.6f, 2.7f, 0f, 1.4f, 0f, 2.6f, 0f, 3.2f, 0.4f, 3.7f, 0f)
    override fun enter() { f.fire = 1f; f.cue(FilmScene.Cue.ARENA) }
    override fun rocket(u: Float, o: FloatArray) = way.at(u, o)
    override fun view(u: Float, eye: FloatArray, aim: FloatArray) { this.eye.at(u, eye); this.aim.at(u, aim) }
    override fun beat(a: Float, b: Float) {
        for (k in 0..4) if (passed(0.35f + 0.42f * k, a, b)) f.confetti(-5f + 2.5f * k, 6.6f, -2.5f, 16, 2.6f)
        if (passed(0.8f, a, b)) f.mascot.act(Mascot.Act.CLAP); if (passed(seconds - 0.3f, a, b)) f.cue(FilmScene.Cue.CLOUD)
    }
    override fun draw(s: ToySink, u: Float) {
        sky(s, 0xCDB6F5, 0xFFE9D6, 0xF7C6DA, 0xE9A6C8, 0f, 0.10f, 0f, 5f, -9f, 1.0f, 0.08f); val t = f.time
        g.begin(s, ToySink.TOY); s.vec("uTint", 1.10f, 1.07f, 1.04f, 1f)
        put(s, FilmToys.STANDS, FilmToys.STANDS_PAL, 0f, 0f, 0f)
        for (k in 0 until 9) { val a = PI.toFloat() * (1.06f + 0.11f * k); put(s, FilmToys.ARCHWAY, FilmToys.ARCHWAY_PALS[k % 2], 9.42f * cos(a), 4.35f, 9.42f * sin(a), atan2(-cos(a), -sin(a)), 1.15f) }
        put(s, FilmToys.RINGSIDE, FilmToys.RINGSIDE_PAL, 0f, 0f, 0f)
        for (row in 0..2) { val n = 13 + 3 * row; val r = 5.72f + 1.44f * row
            for (k in 0 until n) { val a = PI.toFloat() * (0.98f + 1.04f * (k + 0.5f) / n); val j = row * 31 + k; val hop = max(0f, sin(t * (6.2f + 1.6f * rand(j)) + j * 1.9f)); val pal = FilmToys.PLUSH_PALS[(j * 5 + row) % 7]
                put(s, if (j % 2 == 0) FilmToys.FAN else FilmToys.FAN2, pal, r * cos(a), 0.92f + row + 0.34f * hop, r * sin(a), atan2(-cos(a), -sin(a) + 0.5f), 0.92f, roll = 0.14f * sin(t * 3f + j), squash = 1f + 0.10f * hop) } }
        decals(s); val h = 0.41f; for (k in 0..1) { val x = fx(k, t); g.decal(s, x, h, 0.65f, 0.5f, 0.42f, 0.30f, 0.4f, 0x8A4A1E, 0.42f) }; g.decal(s, f.pos[0], h, min(3.4f, f.pos[2]), 0.5f, 1f, 0.55f, 0.5f, 0x8A4A1E, 0.26f, yaw = f.yaw)
        g.begin(s, ToySink.TOY); s.vec("uTint", 1.10f, 1.07f, 1.04f, 1f)
        for (k in 0..1) { val x = fx(k, t); val side = if (k == 0) 1f else -1f; val b = abs(sin(t * 5.4f + k * 0.4f)); val y = 0.40f + 0.42f * b; val yaw = side * 0.85f; put(s, if (k == 0) FilmToys.BEAR else FilmToys.RABBIT, FilmToys.PLUSH_PALS[if (k == 0) 1 else 2], x, y, 0.65f, yaw, 1.42f, roll = 0.10f * sin(t * 5.4f + k), squash = 0.94f + 0.12f * b)
            put(s, FilmToys.CLUB, if (k == 0) FilmToys.CLUB_PAL else CLUB2, x + side * 0.55f, y + 0.95f, 1.05f, 0f, 1.25f, roll = -side * (0.35f + 0.55f * sin(t * 5.4f + k))) }
        front(s, t)
    }
    /** Au premier rang, de dos : on les voit quand l'écran est haut. */
    private fun front(s: ToySink, t: Float) { for (k in 0..4) { val hop = max(0f, sin(t * 6.5f + k * 1.9f)); put(s, if (k % 2 == 0) FilmToys.FAN2 else FilmToys.FAN, FilmToys.PLUSH_PALS[(k * 3 + 5) % 7], -2.9f + 1.45f * k, -2.0f + 0.30f * hop, 5.6f + 0.3f * (k % 2), PI.toFloat() + 0.12f * (k - 2), 1.5f, roll = 0.10f * sin(t * 3f + k)) } }
    private fun fx(k: Int, t: Float) = (if (k == 0) -1.15f else 1.15f) + 0.12f * sin(t * 2.7f + k * 3f)
    override fun shine(u: Float) { for (k in 0 until 10) f.sprites.add(ToySprites.BLUR, -9f + 2f * k, 7.6f + 0.7f * sin(k * 2.1f), -7.6f, 0.5f, 0.5f, 0xFFF3C4, 0.26f + 0.12f * sin(f.time * 4f + k)) }
    private companion object { val CLUB2 = palette(0xFFC23A to 1.1f, 0xFFF3E0 to 0.8f, 0xFFFFFF to 1f) }
}

/** Le livre animé : le château se déplie sous elle. */
internal class BookSet(f: FilmScene) : FilmSet(f) {
    override val seconds = 3.3f
    override val toys = listOf(HouseToys.FLOOR, FilmToys.COVER, FilmToys.BOOK, FilmToys.CASTLE, FilmToys.HILLS, FilmToys.GROVE, FilmToys.SUN, FilmToys.CLOUD)
    private val way = Track(0f, 7.6f, 5.2f, 3.2f, 0.8f, 3.6f, 3.5f, 3.3f, 1.5f, -1.2f, 3.0f, 3.1f, 2.1f, -4.3f, 4.3f, 0.6f, 2.7f, -2.2f, 6.0f, -2.6f, 3.6f, 4f, 9.5f, -5f)
    private val eye = Track(0f, 1.8f, 5.6f, 10.6f, 3.6f, -1.2f, 4.7f, 10.0f); private val aim = Track(0f, 0.4f, 2.0f, 0f, 1.8f, 0f, 2.1f, 0f, 3.6f, 0f, 3.5f, 0f)
    override fun enter() { f.fire = 1f; f.cue(FilmScene.Cue.BOOK) }
    override fun rocket(u: Float, o: FloatArray) = way.at(u, o)
    override fun view(u: Float, eye: FloatArray, aim: FloatArray) { this.eye.at(u, eye); this.aim.at(u, aim) }
    override fun beat(a: Float, b: Float) { if (passed(0.9f, a, b)) { f.mascot.mood = Mascot.Mood.SURPRISED; f.sparkle(0f, 2.4f, 0.4f, 26, 3.2f) }; if (passed(1.9f, a, b)) { f.mascot.mood = Mascot.Mood.HAPPY; f.mascot.act(Mascot.Act.CLAP) }; if (passed(seconds - 0.3f, a, b)) f.cue(FilmScene.Cue.CLOUD) }
    /** Le papier se redresse, dépasse un peu, revient. */
    private fun fold(u: Float, at: Float): Float { val t = u - at; return if (t <= 0f) -1.50f else -1.50f * exp(-t * 5.2f) * cos(t * 9.5f) }
    override fun draw(s: ToySink, u: Float) {
        sky(s, 0xE9BE8E, 0xF6DDB6, 0xDDA876, 0xC98E5E, -0.1f, 0.5f, 0f, 1.5f, 0f, 1.0f, 0.16f); val t = f.time
        // la table de bois
        g.begin(s, ToySink.TOY); s.vec("uTint", 1.10f, 1.04f, 0.98f, 1f); s.vec("uPat", 1f, 0.19f, 0f); rgb(s, "uPatC", 0xC29468, 0.45f); put(s, HouseToys.FLOOR, TABLE, 0f, -0.12f, -6f, 0f, 11f); s.vec("uPat", 0f)
        decals(s); g.decal(s, 0.1f, -0.10f, 0.25f, 4.4f, 2.95f, 0.55f, 0.2f, 0x5A2E16, 0.55f)
        g.begin(s, ToySink.TOY); s.vec("uTint", 1.10f, 1.06f, 1.0f, 1f); put(s, FilmToys.COVER, FilmToys.COVER_PAL, 0f, 0f, 0f); put(s, FilmToys.BOOK, FilmToys.BOOK_PAL, 0f, 0f, 0f)
        decals(s); shade(s, 0f, -0.1f, 1.9f, fold(u, 0.45f)); shade(s, -2.85f, 0.95f, 0.8f, fold(u, 0.75f)); shade(s, 2.95f, 0.85f, 0.8f, fold(u, 0.85f)); shade(s, 0f, -1.7f, 3.4f, fold(u, 0.25f)); g.decal(s, f.pos[0], 0.50f, f.pos[2] - 0.6f, 0.45f, 0.95f, 0.5f, 0.45f, 0x4A3A1E, 0.24f, yaw = f.yaw)
        g.begin(s, ToySink.TOY); s.vec("uTint", 1.10f, 1.06f, 1.0f, 1f)
        fun stand(toy: Toy, p: FloatArray, x: Float, z: Float, at: Float, k: Float = 1f, yaw: Float = 0f) = put(s, toy, p, x, FilmToys.page(x) - 0.03f, z, yaw, k, pitch = fold(u, at) + 0.012f * sin(t * 1.4f + x))
        stand(FilmToys.HILLS, FilmToys.HILLS_PAL, 0f, -1.85f, 0.25f); val up = 1f - fold(u, 0.35f) / -1.5f; if (up > 0.05f) put(s, FilmToys.SUN, FilmToys.SUN_PAL, 2.5f, 1.1f + 1.9f * up, -2.1f, 0f, 1.05f, roll = 0.10f * sin(t))
        stand(FilmToys.CASTLE, FilmToys.CASTLE_PAL, 0f, -0.25f, 0.45f, 1.0f); stand(FilmToys.GROVE, FilmToys.GROVE_PAL, -2.85f, 0.85f, 0.75f, 1.05f, 0.18f); stand(FilmToys.GROVE, GROVE2, 2.95f, 0.75f, 0.85f, 1.15f, -0.2f); stand(FilmToys.GROVE, FilmToys.GROVE_PAL, 1.65f, 1.7f, 1.0f, 0.62f, -0.1f); stand(FilmToys.GROVE, GROVE2, -1.5f, 1.85f, 1.1f, 0.55f, 0.1f)
        for (k in 0..2) { val q = 1f - fold(u, 0.6f + 0.1f * k) / -1.5f; if (q > 0.05f) put(s, FilmToys.CLOUD, FilmToys.CLOUD_PAL, -3.1f + 2.9f * k + 0.12f * sin(t + k), 0.5f + (3.2f + 0.4f * (k % 2)) * q, -1.0f - 0.3f * k, 0f, 0.42f) }
    }
    private fun shade(s: ToySink, x: Float, z: Float, w: Float, a: Float) = g.decal(s, x, FilmToys.page(x) + 0.03f, z + 0.10f - 0.9f * abs(sin(a)), w, 0.12f + 0.9f * abs(sin(a)), 0.24f, 0.05f, 0x2E4A22, 0.34f)
    override fun shine(u: Float) { for (k in 0 until 20) { val a = rand(k) * 6.283f; val v = (f.time * 0.35f + rand(k + 9)) % 1f; f.sprites.add(ToySprites.SPARK, 3.9f * cos(a), 0.6f + 4.2f * v, 1.8f * sin(a), 0.17f, 0.17f, 0xFFF0B8, 0.8f * sin(v * 3.14f)) } }
    private companion object { val TABLE = palette(0xE6C6A0 to 0.35f); val GROVE2 = palette(0xFFFFFF to 0.25f, 0x8AD06A to 0.2f, 0xA9744A to 0.2f, 0x5DBB62 to 0.2f) }
}

/**
 * La maison, puis la sortie : la caméra recule, et la maison n'était que l'image d'un téléphone. BrainRot en sort pour de
 * bon. Le téléphone a la forme de l'écran où passe le film ; la maison est vraiment derrière sa vitre, dans la même scène.
 */
internal class HomeSet(f: FilmScene) : FilmSet(f) {
    override val seconds = 8.0f; override val follow get() = 0f; override val pace get() = 1.08f; override val rest = -0.75f
    override fun settle(u: Float) = smooth((u - 3.65f) / 0.6f)
    var w = 4.6f; private set
    var h = 9f; private set
    var ground = -5f; private set
    private var phone = FilmToys.phone(4.6f, 9f); private var floor = -5f
    override val toys get() = listOf(phone, FilmToys.LAWN, FilmToys.PLANET, FilmToys.CLOUD, HouseToys.FLOOR, HouseToys.WALL, HouseToys.SIDE, HouseToys.ARCH, HouseToys.ROOF, HouseToys.TILES, HouseToys.WINDOW, HouseToys.TREE, HouseToys.BUSH)
    private var way = Track(0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f); private var hop = Track(0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f)
    fun fit(aspect: Float) {
        if (aspect < 1f) { w = 4.6f; h = 4.6f / aspect } else { h = 4.6f; w = 4.6f * aspect }
        phone = FilmToys.phone(w, h); com.goodbrainrot.app.ui.clay.ToyMeshes.has(phone); ground = -(h / 2f + 0.42f); floor = -3.3f
        val gx = min(3.1f, 1.85f + 0.62f * aspect)
        way = Track(0f, 6.6f, 4.4f, -11f, 0.5f, 4.2f, 2.9f, -7.0f, 1.2f, -0.6f, 0.7f, -4.6f, 1.75f, -2.5f, 0.3f, -4.8f, 2.35f, -0.9f, -0.2f, -3.4f, 2.95f, 0f, 0f, 0f, 3.40f, gx * 0.35f, 0.7f, 2.0f, 3.90f, gx * 0.92f, min(0.6f, ground + 2.6f), 2.9f, 4.45f, gx, ground + 0.70f, 2.7f)
        hop = Track(0f, gx, ground + 0.8f, 2.7f, 0.32f, gx * 0.55f, ground + 2.7f, 3.6f, 0.64f, -0.55f, ground, 4.6f)
    }
    override fun enter() { f.fire = 1f; f.aboard = true; f.parked = false; f.cue(FilmScene.Cue.HOUSE) }
    override fun rocket(u: Float, o: FloatArray) = way.at(u, o)
    private fun back(u: Float) = smooth((u - 1.85f) / 1.75f)
    override fun view(u: Float, eye: FloatArray, aim: FloatArray) {
        // toujours à l'horizontale : le téléphone reste un rectangle, la maison reste derrière lui
        val d0 = 2.3f / FilmScene.FIELD; val k = back(u); val near = smooth((u - 4.9f) / 1.6f); val low = min(0f, ground + 2.9f)
        eye[0] = -0.35f * near; eye[1] = low * (0.55f * k + 0.35f * near); eye[2] = d0 * (1f + 1.22f * k - 0.30f * near); aim[0] = eye[0]; aim[1] = eye[1]; aim[2] = eye[2] - 10f
    }
    override fun beat(a: Float, b: Float) {
        f.fire = 1f - smooth((b - 4.1f) / 0.3f)
        if (passed(1.0f, a, b)) f.mascot.act(Mascot.Act.WAVE)
        if (passed(2.85f, a, b)) { f.cue(FilmScene.Cue.OUT); f.mascot.act(Mascot.Act.CHEER); repeat(26) { f.bit(ToySprites.BLUR, f.r1() * 1.2f, f.r1() * 1.2f, 0.1f, f.r1() * 3.4f, f.r1() * 3.4f, 1.5f + 2f * f.r1(), 0.9f, 0.16f + 0.10f * abs(f.r1()), 0xBFEAFF, 0.8f) }; f.sparkle(0f, 0f, 0.3f, 30, 4.5f) }
        if (passed(4.40f, a, b)) { f.parked = true; f.cue(FilmScene.Cue.LAND); repeat(16) { f.bit(ToySprites.SMOKE, f.pos[0] + f.r1(), ground + 0.15f, f.pos[2] + f.r1() * 0.6f, f.r1() * 2.6f, 0.4f, f.r1() * 1.6f, 1.0f, 0.30f, 0xFFE3D6, 0.6f, grow = 1.6f) } }
        if (passed(JUMP, a, b)) { f.aboard = false; f.mascot.act(Mascot.Act.STRETCH) }
        if (passed(JUMP + 0.64f, a, b)) { f.cue(FilmScene.Cue.HELLO); f.mascot.act(Mascot.Act.WAVE); f.confetti(-2.6f, ground + 0.5f, 3f, 34, 6.5f); f.confetti(2.6f, ground + 0.5f, 3f, 34, 6.5f) }
        if (passed(JUMP + 2.6f, a, b)) f.mascot.act(Mascot.Act.CHEER)
    }
    private val p3 = FloatArray(3)
    override fun draw(s: ToySink, u: Float) {
        val out = u > 1.86f; val z = f.pos[2]; val crossed = z > -1.4f
        if (out) { outside(s); g.project(-w / 2f, h / 2f, 0f, o); val l = o[0]; val t = o[1]; g.project(w / 2f, -h / 2f, 0f, o); s.window(l, t, o[0], o[1]) }
        inside(s, u); if (!crossed) f.craft(s)
        f.glitter(s) { it < 0f || !out }
        if (!out) return
        s.window(0f, 0f, 1f, 1f)
        g.begin(s, ToySink.TOY); warm(s); put(s, phone, FilmToys.PHONE_PAL, 0f, 0f, 0f)
        decals(s)
        if (z > 0f) g.decal(s, f.pos[0], ground + 0.02f, f.pos[2], 0.5f, 1.1f, 0.4f, 0.5f, 0x8A3A4A, 0.40f / (1f + 0.6f * max(0f, f.pos[1] - ground - 0.7f)), yaw = f.yaw)
        val j = u - JUMP; if (j > 0f) { hop.at(j, p3); g.decal(s, p3[0], ground + 0.025f, p3[2] + 0.05f, 0.62f, 0.45f, 0.35f, 0.45f, 0x8A3A4A, 0.46f / (1f + 0.9f * (p3[1] - ground))) }
        if (crossed) f.craft(s)
        if (j > 0f) { val k = smooth(j / 0.64f); g.mascot(s, f.mascot, p3[0], p3[1] + 0.02f, p3[2], f.yaw * (1f - k), FilmScene.RIDER + (BIG - FilmScene.RIDER) * k, true) }
        f.glitter(s) { it >= 0f }
    }
    private fun warm(s: ToySink) = s.vec("uTint", 1.10f, 1.05f, 1.05f, 1f)
    /** Dehors : le sable rose, des nuages, des planètes pêche. */
    private fun outside(s: ToySink) {
        sky(s, 0x7DBDF3, 0xFFDCE6, 0xFFC4B4, 0xF7AE9E, ground, 0.10f, 0f, 2f, -30f, 1.2f, 0.10f); val t = f.time
        g.begin(s, ToySink.TOY); warm(s)
        for (k in 0 until 11) put(s, FilmToys.CLOUD, if (k % 3 == 0) FilmToys.CLOUD_PAL else FilmToys.CLOUD_PINK, -24f + 4.8f * k + 0.2f * sin(t * 0.4f + k), ground + 4.5f + 15f * rand(k + 4), -20f - 5f * rand(k), k * 0.5f, 1.5f + 1.3f * rand(k + 6))
        put(s, FilmToys.PLANET, FilmToys.PLANET_PAL, -min(5.6f, w * 0.5f + 2.0f), max(3.6f, h * 0.30f), -5f, t * 0.3f, 1.25f, roll = 0.2f); put(s, FilmToys.PLANET, FilmToys.PLANET_PAL2, min(6.4f, w * 0.5f + 2.6f), max(4.8f, h * 0.44f), -8f, -t * 0.25f, 1.55f, roll = -0.25f); put(s, FilmToys.PLANET, FilmToys.PLANET_PAL, w * 0.5f + 5.2f, max(1.2f, h * 0.1f), -13f, t * 0.2f, 1.1f, roll = -0.3f)
        put(s, FilmToys.LAWN, SAND, 0f, ground, -0.6f, scale = 1.15f)
        decals(s); g.decal(s, 0f, ground + 0.03f, 0.30f, w / 2f + 0.5f, 0.35f, 0.75f, 0.3f, 0x9A4456, 0.42f)
    }
    /** Dedans : la maison de BrainRot, grande ouverte. */
    private fun inside(s: ToySink, u: Float) {
        sky(s, 0x63BCF7, 0xDDF3FF, 0xB4E497, 0x7FCB68, floor, 0.05f, 2f, 7f, -20f, 0.9f, 0.10f); val t = f.time
        g.begin(s, ToySink.TOY); s.vec("uTint", 1.11f, 1.12f, 1.05f, 1f)
        for (k in 0 until 6) put(s, FilmToys.CLOUD, FilmToys.CLOUD_PAL, -13f + 5f * k + t * 0.2f, floor + 8.5f + 6f * rand(k + 9), -26f, 0.4f * k, 1.6f + rand(k))
        put(s, FilmToys.LAWN, FilmToys.LAWN_PAL, 0f, floor - 0.12f * K, HZ + 1f, 0f, 1f)
        decals(s); g.decal(s, 0f, floor - 0.02f, HZ, (2 * HouseToys.HW + 0.3f) * K, (HouseToys.HD + 0.25f) * K, 0.5f, 0.3f, 0x1F4A2A, 0.42f)
        g.begin(s, ToySink.TOY); s.vec("uTint", 1.11f, 1.12f, 1.05f, 1f); val hw = HouseToys.HW + HouseToys.GAP; val st = HouseToys.STOREY
        fun h(toy: Toy, p: FloatArray, x: Float, y: Float, z: Float, yaw: Float = 0f, k: Float = 1f, pitch: Float = 0f) = put(s, toy, p, x * K, floor + y * K, HZ + z * K, yaw, k * K, pitch = pitch)
        h(HouseToys.TREE, TREE_PAL, -5.7f, -0.15f, -1.7f, 0f, 1.5f); h(HouseToys.TREE, TREE_PAL, 5.8f, -0.15f, -2.2f, 1f, 1.75f); h(HouseToys.BUSH, BUSH_PALS[0], -5.0f, -0.17f, 0.9f, 0f, 0.95f); h(HouseToys.BUSH, BUSH_PALS[1], 5.1f, -0.17f, 0.8f, 0.4f, 1.0f); h(HouseToys.BUSH, BUSH_PALS[1], -6.5f, -0.17f, 0.2f, 0.4f, 1.2f)
        h(HouseToys.ROOF, ROOF, 0f, 2 * st - 0.02f, 0f); h(HouseToys.TILES, ROOF, 0f, 2 * st - 0.02f, 0f); h(HouseToys.ATTIC, ROOF, 0f, 2 * st + 0.78f, HouseToys.HD - 0.08f); h(HouseToys.CHIMNEY, CHIMNEY, 2.5f, 2 * st + 0.95f, 0.1f)
        for (c in intArrayOf(-1, 1)) { h(HouseToys.FLOOR, SIDE, c * hw, 2 * st, 0f); for (r in 0..1) h(HouseToys.SIDE, SIDE, c * (2 * HouseToys.HW + 0.15f), r * st, 0f) }
        for (r in 0..1) for (c in 0..1) { val x = (if (c == 0) -hw else hw); val y = r * st; val i = r * 2 + c
            s.vec("uRoom", x * K, floor + (y + HouseToys.HH / 2f) * K, HZ); s.vec("uRoomH", HouseToys.HW * K, HouseToys.HH / 2f * K, HouseToys.HD * K, 0.5f)
            val fl = FLOORS[i]; s.vec("uPat", fl[1].toFloat(), 0.01f * fl[2], 0f); rgb(s, "uPatC", fl[3], 0.6f); h(HouseToys.FLOOR, FLOOR_PALS[i], x, y, 0f)
            val wa = WALLS[i]; s.vec("uPat", wa[1].toFloat(), 0.01f * wa[2], 1f); rgb(s, "uPatC", wa[3], 0.75f); h(HouseToys.WALL, WALL_PALS[i], x, y, -HouseToys.HD); s.vec("uPat", 0f)
            if (c == 0) h(HouseToys.ARCH, SIDE, 0f, y, 0f); h(HouseToys.WINDOW, WINDOW, x + (if (c == 0) -0.55f else -1.0f), y + 1.62f, -HouseToys.HD + 0.06f, 0f, 0.86f)
            when (i) { 0 -> { h(HouseToys.FRIDGE, MINT, x - 1.55f, y, -0.75f); h(HouseToys.FRIDGE_DOOR, MINT, x - 1.91f, y, -0.46f); h(HouseToys.TABLE, WARM, x + 0.75f, y, -0.1f) }
                1 -> { h(HouseToys.SOFA, LILAC, x + 0.35f, y, -0.55f); h(HouseToys.LAMP, WARM, x + 1.7f, y, -0.6f); h(HouseToys.RUG, WARM, x + 0.3f, y, 0.45f) }
                2 -> { h(HouseToys.BED, WARM, x - 0.6f, y, -0.45f); h(HouseToys.CHEST, MINT, x + 1.2f, y, -0.6f) }
                else -> { h(HouseToys.TUB, LILAC, x + 0.75f, y, -0.5f); h(HouseToys.SINK, MINT, x - 0.95f, y, -0.75f) } } }
        s.vec("uRoomH", 0f)
    }
    private companion object {
        /** Quand elle saute de la fusée ; sa taille, une fois devant l'enfant. */
        const val JUMP = 4.75f; const val BIG = 1.22f; const val K = 0.86f; const val HZ = -10f
        val SAND = palette(0xFFC8B6 to 0.12f, 0xFBB7A8 to 0.12f)
        val ROOF = palette(0xF0705E to 0.65f, 0xFFF1DA to 0.45f, 0xFFFFFF to 0.8f, 0xD69A5E to 0.5f, 0x4B4460 to 0.7f, 0xDCE1EC to 1f, 0xFFE9A8 to 4.75f)
        val CHIMNEY = palette(0xE59A7A to 0.4f, 0xFFF1DA to 0.4f, 0xFFF6EA to 0.6f); val SIDE = palette(0xFFF1DA to 0.45f, 0xFFFFFF to 0.6f)
        val WINDOW = palette(0xFF9FB3 to 0.4f, 0xFFFFFF to 0.5f, 0xFFFFFF to 0.8f, 0xD69A5E to 0.6f, 0x4B4460 to 0.5f, 0xDCE1EC to 1f, 0x9ADBFF to 5f)
        // fond, motif, pas (centièmes), encre
        val FLOORS = arrayOf(intArrayOf(0xFFF6E6, 5, 42, 0xF7B8A0), intArrayOf(0xE0A868, 1, 20, 0xB97F45), intArrayOf(0xE8BC86, 1, 20, 0xC08A52), intArrayOf(0xEAF8FB, 4, 35, 0x8FD0DC))
        val WALLS = arrayOf(intArrayOf(0xCFC8F5, 3, 34, 0xFFFFFF), intArrayOf(0xBDE9D8, 3, 34, 0xFFFFFF), intArrayOf(0xFFC4D6, 2, 30, 0xFFE3EC), intArrayOf(0xBFE3FA, 6, 40, 0xFFFFFF))
        val FLOOR_PALS = Array(4) { palette(FLOORS[it][0] to 0.55f) }; val WALL_PALS = Array(4) { palette(WALLS[it][0] to 0.30f, 0xFFFFFF to 0.6f) }
        fun set(a: Int, b: Int, six: Int) = palette(a to 0.8f, b to 0.7f, 0xFFFFFF to 0.8f, 0xC98E58 to 0.5f, 0x4B4460 to 0.6f, 0xDCE1EC to 1.4f, six to 0.6f, 0xFFD33E to 0.8f)
        val MINT = set(0x6FD0B8, 0xCFF3E6, 0xCDEBFA); val WARM = set(0xFF9A86, 0xFFE0C8, 0xFFE9B0); val LILAC = set(0xA887F0, 0xDCCBFF, 0x9FDDF7)
    }
}
